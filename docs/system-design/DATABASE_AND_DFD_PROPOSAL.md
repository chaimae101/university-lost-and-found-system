# Database and DFD Revision Proposal

**Status:** Approved database design; MySQL migrations verified on a clean MySQL 8.4.13 schema.
**Database choice:** MySQL/InnoDB, in line with the student's preference.
**Source diagrams:** The original diagrams in `software.zip` are preserved unchanged. The diagrams below are the updated design views for the affected flows.

## 1. MySQL decision

The teacher permits MySQL, PostgreSQL, or SQLite. MySQL and PostgreSQL both meet the relational SQL, foreign-key, 3NF, and Spring Boot requirements.

| Consideration | MySQL/InnoDB | PostgreSQL |
|---|---|---|
| Teacher-approved | Yes | Yes |
| Relational constraints and transactions | Yes | Yes |
| Spring Boot/JPA support | Yes | Yes |
| Requirement-specific advantage here | Familiar, suitable for the planned relational schema and supported by common cloud services | Convenient partial unique indexes and richer native indexing |
| Does the project require that advantage? | No; a generated nullable key plus a unique index can enforce the one-completed-handover rule | No |

There is no blocking feature that requires PostgreSQL. **Use MySQL 8.x with InnoDB**; keep application queries portable where practical. Validate the generated-column constraint and Flyway migrations against the exact MySQL version selected for local, test, and cloud environments.

## 2. State ownership and business rules

The word “status” was being used for several different concepts. Each state below has one owner; a state transition does not silently change a different state machine.

| Owner | State / data | Example values | What it controls |
|---|---|---|---|
| `item_reports.publication_status` | Report publication and moderation | `SUBMITTED`, `IN_REVIEW`, `PUBLISHED`, `REJECTED`, `WITHDRAWN`, `EXPIRED`, `ARCHIVED` | Whether the report is publicly visible and whether it is moderated or archived. |
| `lost_report_details.recovery_status` | Lost-item outcome | `OPEN`, `RECOVERED` | Whether the reporter has recovered their item. It is not a moderation state. |
| `found_report_details.found_item_status` | Found-item availability | `AWAITING_STORAGE`, `AVAILABLE`, `RESERVED_FOR_COLLECTION`, `RETURNED` | Whether the item can be claimed, is reserved after an approval, or has been returned. It is not a claim status. |
| `claims.status` | Ownership review | `PENDING`, `UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, `APPROVED`, `REJECTED`, `CANCELLED` | The review of one claimant's request. |
| `custody_events` | Physical custody history | `REPORTED`, `DEPOSITED`, `TRANSFERRED`, `RELEASED`, `COLLECTED` | Who held the item, under which arrangement, at which location, and when. |

Additional rules:

1. A published report may be withdrawn or archived without deleting its record or history.
2. A pending claim does not itself reserve an item. On approval, a transaction checks that the item remains available, approves the claim, sets the found-item state to `RESERVED_FOR_COLLECTION`, and records both histories and an audit entry.
3. Approval is not collection. Only a physical handover confirmation sets the found-item state to `RETURNED`.
4. A single completed handover and at most one non-cancelled handover are allowed per found report. MySQL enforces these with generated nullable keys and unique indexes; cancelled attempts free the active key. Validate transitions transactionally.
5. The latest `custody_events` row is the source of the current arrangement, custodian, and storage location. Do not copy a second “current custodian” value into another table. Safekeeping edits append custody events; availability transitions are separately recorded in `item_state_history`.
6. Safekeeping arrangement is distinct from the current physical location and custodian. The supported arrangement types are finder-held, unattended collection point, and designated office; locations and operating rules are configurable.
7. An active-claim unique generated key prevents one user from maintaining multiple pending/review/requested/approved claims for the same found item. Rejected and cancelled claims may be resubmitted. Claimant responses to requests for more information are append-only.
8. A report owner cannot claim their own found item. An administrator who is the claimant or the found-report owner cannot review that claim.
9. Safekeeping administration can move availability between `AWAITING_STORAGE` and `AVAILABLE` only. Claim approval owns `RESERVED_FOR_COLLECTION`; the physical handover workflow will own `RETURNED`.
10. Private claim files are content-validated and stored outside the public web root. MySQL holds only opaque keys and metadata; downloads are authorized by claim owner or administrator. The local filesystem provider is for development only.
11. Matching scores use public report facts and six explainable weighted factors: category, name, description, distinguishing characteristics, date, and location. Defaults are 30/20/20/20/5/5; `45` is the initial potential threshold and `75` is the initial strong threshold. Dates and locations are supporting signals and cannot match unrelated items alone. Scores below the potential threshold are not persisted or notified. Admin review state is separate from score tier, and neither a match nor its confirmation changes claim or item state.
12. Report edits create/reactivate an immutable score snapshot keyed by a fingerprint of public matching inputs. A generated nullable unique key (`current_pair_key`) guarantees at most one current snapshot per lost/found pair and algorithm version; older snapshots remain for traceability as non-current. Re-evaluation runs after commit in a fresh `READ_COMMITTED` transaction; legacy snapshots are retired in V10 and reconciled once at startup or via `POST /api/v1/admin/matching/settings/reconcile`.
13. Only one non-cancelled handover may exist per found item at once. Cancelling an appointment preserves the approved claim's reservation and allows a new appointment. Completion alone changes the item's state to `RETURNED` and appends a `COLLECTED` custody event.
14. In-app notifications are written in the same transaction as the workflow event and reference exactly one report, claim, or match suggestion. Initial events cover claim submission/decisions, report moderation, handover schedule/cancel/complete, and confirmed matches. Each notification has a per-recipient logical `dedupe_key` with a unique index, so retries and repeated recomputation cannot create duplicate records. Titles and bodies use public report facts only; private claim submissions, private identifiers, and evidence never enter a notification. An authenticated STOMP endpoint pushes newly created notifications to the recipient after commit; REST polling remains the fallback.
15. Administrator analytics are read-only aggregates over the operational tables; no separate reporting store or client-computed totals are authoritative. The activity series returns a continuous UTC date range with explicit zeroes. Audit history is append-only, admin-only, and filterable by action, resource, actor, and inclusive dates; audit summaries never contain confidential evidence or credentials.

## 3. Proposed normalized relational model

The model separates account, role, category, location, report, claim, match, custody, and notification facts. One-to-one detail tables hold fields specific to lost or found reports. Foreign keys prevent orphaned records; status histories and audit events retain changes.

| Table | Main purpose and key constraints |
|---|---|
| `users` | Account/profile data; unique normalized email; password hash only. |
| `roles`, `user_roles` | Extensible roles and a many-to-many user-role assignment. |
| `categories`, `campus_locations` | Configurable categories and campus places. |
| `item_reports` | Common report identity, kind, reporter, category, optional canonical event location, reporter-entered location description/date, public title/description, publication status, timestamps and optional expiry. |
| `lost_report_details`, `lost_recovery_history` | One-to-one lost-report details with confidential identifiers and current recovery status; append-only recovery transitions. Access to private details is restricted. |
| `found_report_details` | One-to-one with a found report; current found-item availability status and confidential identifying details. |
| `report_status_history`, `item_state_history`, `lost_recovery_history` | Append-only publication, found-item availability, and lost-item recovery transitions with actor, reason, and timestamp. |
| `storage_arrangements`, `storage_locations`, `custody_events` | Configurable arrangement types and locations, including whether the reporter may be temporary custodian; append-only custody, deposit, transfer, release, and collection events. |
| `item_images` | Public item image metadata and non-guessable object key; no image binary in SQL. |
| `match_suggestions` | Immutable score snapshot for a lost/found pair, public-input fingerprint, current-snapshot flag, generated `current_pair_key` unique for current rows, and separate administrator review state. Unique pair/version/fingerprint prevents duplicates while allowing re-evaluation after edits. |
| `match_factor_types`, `match_factors` | Reference names and one row per score factor (category, name, description, characteristics, date, location), contribution, and explanation. |
| `match_dismissals` | User-specific dismissal of a suggestion; unique `(suggestion_id, user_id)`. |
| `match_review_history` | Append-only administrator confirmation/dismissal history with actor, reason, and time. |
| `claims`, `claim_evidence`, `claim_status_history`, `claimant_responses` | Claim submissions, confidential evidence metadata, decision actor/reason/history, and append-only claimant replies. A generated nullable key enforces one active claim per claimant and item. |
| `handover_records`, `handover_status_history` | Scheduled/cancelled/completed collection attempts; generated unique keys enforce at most one non-cancelled handover per item. Status history records each transition and reason. |
| `notifications` | In-app notifications scoped to one recipient, with a per-recipient `dedupe_key` unique index preventing duplicate records. |
| `revoked_tokens` | JWT identifier (`jti`), owning user, and expiry for server-side logout/revocation. The JWT itself and signing secret are never stored. |
| `audit_logs` | Significant administrative and workflow actions; avoid storing confidential evidence content in logs. |
| `system_settings`, `admin_bootstrap_state` | Configurable matching weights/expiry rules and a singleton lock showing whether first-admin provisioning has completed. No secret or password is stored in the bootstrap row. |

### 3NF notes

- Role names, categories, arrangement types, and campus places are stored once and referenced by keys rather than copied into report rows.
- User identity is stored in `users`; roles are separate assignments, not repeated text fields on every report.
- Lost-only and found-only attributes live in one-to-one subtype tables rather than a wide table full of unrelated nullable columns.
- Multiple matching factors, status changes, custody events, evidence files, images, and notifications are child rows, not comma-separated lists or repeated columns.
- A score is an immutable result for a particular algorithm version; its individual factors are normalized into `match_factors`. A later algorithm run creates a new versioned result instead of rewriting history.
- Uploaded file bytes live in object storage. The relational tables hold metadata and opaque object keys.
- Logout stores only a random JWT identifier and expiry in `revoked_tokens`; it does not persist bearer tokens or signing keys.
- Histories are append-only for normal workflows. Archive is a retained state, not permanent deletion.

## 4. ER diagram proposal

```mermaid
erDiagram
    USERS {
        bigint user_id PK
        varchar email UK
        varchar password_hash
        varchar display_name
        varchar affiliation_status
        datetime created_at
    }
    ROLES {
        bigint role_id PK
        varchar role_code UK
    }
    USER_ROLES {
        bigint user_id PK, FK
        bigint role_id PK, FK
        bigint assigned_by FK
    }
    CATEGORIES {
        bigint category_id PK
        varchar name UK
        boolean active
    }
    CAMPUS_LOCATIONS {
        bigint location_id PK
        varchar name
        varchar building
        boolean active
    }
    ITEM_REPORTS {
        bigint report_id PK
        varchar report_kind
        bigint reporter_id FK
        bigint category_id FK
        bigint event_location_id FK
        varchar event_location_description
        varchar title
        text public_description
        varchar publication_status
        datetime occurred_at
        datetime expires_at
    }
    LOST_REPORT_DETAILS {
        bigint report_id PK, FK
        text private_identifiers
        varchar recovery_status
    }
    LOST_RECOVERY_HISTORY {
        bigint history_id PK
        bigint lost_report_id FK
        bigint changed_by FK
        varchar from_status
        varchar to_status
        datetime changed_at
    }
    FOUND_REPORT_DETAILS {
        bigint report_id PK, FK
        varchar found_item_status
        text private_identifiers
    }
    REPORT_STATUS_HISTORY {
        bigint history_id PK
        bigint report_id FK
        bigint changed_by FK
        varchar from_status
        varchar to_status
        datetime changed_at
    }
    ITEM_STATE_HISTORY {
        bigint history_id PK
        bigint found_report_id FK
        bigint changed_by FK
        varchar from_state
        varchar to_state
        datetime changed_at
    }
    STORAGE_ARRANGEMENTS {
        bigint arrangement_id PK
        varchar arrangement_code UK
        varchar display_name
        boolean requires_custodian
        boolean reporter_may_be_custodian
        boolean requires_storage_location
        boolean active
    }
    STORAGE_LOCATIONS {
        bigint storage_location_id PK
        varchar name
        bigint campus_location_id FK
        boolean active
    }
    STAFF_STORAGE_LOCATIONS {
        bigint user_id PK, FK
        bigint storage_location_id PK, FK
        bigint assigned_by FK
        datetime assigned_at
    }
    CUSTODY_EVENTS {
        bigint custody_event_id PK
        bigint found_report_id FK
        bigint arrangement_id FK
        bigint storage_location_id FK
        bigint custodian_user_id FK
        bigint recorded_by FK
        varchar event_type
        datetime occurred_at
    }
    MATCH_SUGGESTIONS {
        bigint suggestion_id PK
        bigint lost_report_id FK
        bigint found_report_id FK
        varchar algorithm_version
        char source_fingerprint "pair/version/fingerprint unique"
        boolean current_snapshot
        decimal score_snapshot
        varchar review_status
        bigint reviewed_by FK
        datetime created_at
    }
    MATCH_FACTORS {
        bigint suggestion_id PK, FK
        varchar factor_code PK
        decimal contribution
        varchar explanation_code
    }
    MATCH_FACTOR_TYPES {
        varchar factor_code PK
        varchar display_name
    }
    MATCH_DISMISSALS {
        bigint suggestion_id PK, FK
        bigint user_id PK, FK
        datetime dismissed_at
    }
    MATCH_REVIEW_HISTORY {
        bigint history_id PK
        bigint suggestion_id FK
        bigint changed_by FK
        varchar from_status
        varchar to_status
        text reason
        datetime changed_at
    }
    CLAIMS {
        bigint claim_id PK
        bigint found_report_id FK
        bigint claimant_id FK
        varchar status
        bigint active_claimant_id "generated nullable unique"
        text private_submission
        datetime created_at
    }
    CLAIM_EVIDENCE {
        bigint evidence_id PK
        bigint claim_id FK
        bigint uploaded_by FK
        varchar object_key
        varchar media_type
        datetime uploaded_at
    }
    CLAIM_STATUS_HISTORY {
        bigint history_id PK
        bigint claim_id FK
        bigint changed_by FK
        varchar from_status
        varchar to_status
        text decision_reason
        datetime changed_at
    }
    CLAIMANT_RESPONSES {
        bigint response_id PK
        bigint claim_id FK
        bigint claimant_id FK
        text response_text
        datetime created_at
    }
    ITEM_IMAGES {
        bigint image_id PK
        bigint report_id FK
        varchar object_key UK
        varchar media_type
        bigint size_bytes
    }
    HANDOVER_RECORDS {
        bigint handover_id PK
        bigint found_report_id FK
        bigint claim_id FK
        bigint recorded_by FK
        varchar outcome
        bigint completed_report_id "generated nullable unique"
        bigint active_or_completed_report_id "generated nullable unique"
        datetime completed_at
    }
    HANDOVER_STATUS_HISTORY {
        bigint history_id PK
        bigint handover_id FK
        bigint changed_by FK
        varchar from_outcome
        varchar to_outcome
        text reason
        datetime changed_at
    }
    NOTIFICATIONS {
        bigint notification_id PK
        bigint recipient_id FK
        varchar event_type
        varchar resource_type
        bigint resource_id
        datetime read_at
        datetime created_at
    }
    AUDIT_LOGS {
        bigint audit_id PK
        bigint actor_id FK
        varchar action
        varchar resource_type
        bigint resource_id
        datetime occurred_at
    }
    REVOKED_TOKENS {
        char jti PK
        bigint user_id FK
        datetime expires_at
        datetime revoked_at
    }
    SYSTEM_SETTINGS {
        varchar setting_key PK
        varchar setting_value
        bigint updated_by FK
        datetime updated_at
    }
    ADMIN_BOOTSTRAP_STATE {
        tinyint singleton_id PK
        datetime completed_at
        bigint completed_by FK
    }

    USERS ||--o{ USER_ROLES : assigned
    ROLES ||--o{ USER_ROLES : grants
    USERS ||--o{ ITEM_REPORTS : submits
    CATEGORIES ||--o{ ITEM_REPORTS : classifies
    CAMPUS_LOCATIONS ||--o{ ITEM_REPORTS : occurred_at
    ITEM_REPORTS ||--o| LOST_REPORT_DETAILS : lost_subtype
    ITEM_REPORTS ||--o| FOUND_REPORT_DETAILS : found_subtype
    ITEM_REPORTS ||--o{ REPORT_STATUS_HISTORY : has
    LOST_REPORT_DETAILS ||--o{ LOST_RECOVERY_HISTORY : has
    FOUND_REPORT_DETAILS ||--o{ ITEM_STATE_HISTORY : has
    STORAGE_ARRANGEMENTS ||--o{ CUSTODY_EVENTS : describes
    STORAGE_LOCATIONS ||--o{ CUSTODY_EVENTS : locates
    USERS ||--o{ STAFF_STORAGE_LOCATIONS : assigned
    STORAGE_LOCATIONS ||--o{ STAFF_STORAGE_LOCATIONS : staffed_by
    CAMPUS_LOCATIONS o|--o{ STORAGE_LOCATIONS : contains
    FOUND_REPORT_DETAILS ||--o{ CUSTODY_EVENTS : custody_history
    USERS ||--o{ CUSTODY_EVENTS : custodian_or_recorder
    ITEM_REPORTS ||--o{ ITEM_IMAGES : pictured_by
    ITEM_REPORTS ||--o{ MATCH_SUGGESTIONS : lost_match
    ITEM_REPORTS ||--o{ MATCH_SUGGESTIONS : found_match
    MATCH_SUGGESTIONS ||--o{ MATCH_FACTORS : explained_by
    MATCH_FACTOR_TYPES ||--o{ MATCH_FACTORS : defines
    MATCH_SUGGESTIONS ||--o{ MATCH_DISMISSALS : dismissed_by
    USERS ||--o{ MATCH_DISMISSALS : dismisses
    MATCH_SUGGESTIONS ||--o{ MATCH_REVIEW_HISTORY : reviewed
    USERS ||--o{ MATCH_REVIEW_HISTORY : reviews
    FOUND_REPORT_DETAILS ||--o{ CLAIMS : receives
    USERS ||--o{ CLAIMS : submits
    CLAIMS ||--o{ CLAIM_EVIDENCE : supported_by
    CLAIMS ||--o{ CLAIM_STATUS_HISTORY : has
    CLAIMS ||--o{ CLAIMANT_RESPONSES : receives
    FOUND_REPORT_DETAILS ||--o{ HANDOVER_RECORDS : handover_history
    CLAIMS o|--o{ HANDOVER_RECORDS : authorizes
    HANDOVER_RECORDS ||--o{ HANDOVER_STATUS_HISTORY : has
    USERS ||--o{ HANDOVER_STATUS_HISTORY : changes
    USERS ||--o{ NOTIFICATIONS : receives
    USERS ||--o{ AUDIT_LOGS : acts
    USERS ||--o{ REVOKED_TOKENS : revokes
    USERS o|--o{ SYSTEM_SETTINGS : updates
    USERS o|--o{ ADMIN_BOOTSTRAP_STATE : provisions
```

In the physical schema, enforce that each report has exactly one matching detail subtype consistent with `report_kind`; enforce referenced report kinds for lost/found foreign keys in matches, claims, and handovers through service validation and, where practical, database constraints/triggers tested on MySQL.

## 5. DFD revisions

The Level 0 context diagram has no internal stores, so its external actors and flows do not change. The following internal DFD views need to be updated in the project working copy:

- **Level 1:** Add D8 Match Suggestions Database. Change F09’s destination from D2 to D8; add F49 from D8 to Process 3.0 for stored suggestion retrieval. Clarify D2 as report/publication data and D3 as found-item operational state/custody history. Add F50 from Process 2.0 to Process 5.0 so every new found report initializes the proper storage workflow, including finder-held and unattended-table items. Add F52 from D3 to Process 3.0 for availability filtering.
- **Level 2B:** D2 contains report content and publication/moderation state, not custody or storage-transfer state. On a validated found report, Process 2.0 also sends F50 (report reference and reported arrangement) to Process 5.0 for operational registration.
- **Level 2C:** Replace the F09 write to D2 with a write to D8. Add F49 read from D8 to Process 3.0. D2 provides report candidates; D3 provides the found-item availability state needed for filtering; neither store contains generated match rows.
- **Level 2E:** Process 5.0 receives F50 from report management and F19 staff deposits/updates. D3 contains found-item availability, storage arrangement, custodian, custody events, and handover records. The latest custody event determines current location/custodian.
- **Level 2D:** D4 remains the claim/evidence store; claim status is separate from found-item state and physical handover.
- **Account/authentication views:** D1 includes password hashes, role assignments, and revoked JWT identifiers. Logout validates the presented token and records only its `jti`/expiry; protected requests reject revoked identifiers.

### Authentication/logout data flow

```mermaid
flowchart LR
    User[Guest / Registered User] -->|registration details or credentials| Auth[1.0 Account and Authentication]
    Auth -->|lookup/create account and role records| D1[(D1 User, Role and Revocation Records)]
    D1 -->|password hash, account status, assigned roles| Auth
    Auth -->|short-lived signed JWT in HttpOnly cookie| User
    User -->|logout request with JWT cookie| Logout[1.2 Validate and revoke token]
    Logout -->|store jti, user and expiry only| Revoked[(D1 Revoked Token Records)]
    Revoked -->|revocation state| Logout
    Logout -->|clear cookie and logout result| User
    Protected[Protected API request] -->|JWT cookie or bearer header| Validate[Validate JWT and roles]
    Validate -->|check jti revocation| Revoked
    Validate -->|authorized principal or 401/403| Protected
```

The cookie is `HttpOnly`, scoped to the API path, and short-lived. Since browsers attach cookies automatically, state-changing requests require a CSRF token. Local Compose disables TLS only on the isolated development network; deployed configuration must enable certificate/hostname verification.

### Revised Level 1 store and process view

```mermaid
flowchart LR
    U[Registered User] -->|F05 report details and updates| P2[2.0 Report Management]
    P2 -->|F06 validated report content and publication state| D2[(D2 Reports and Publication Data)]
    P2 -->|F07 new or updated report candidates| P3[3.0 Search and Matching]
    D2 -->|F08 existing report and public listing data| P3
    D3[(D3 Found Item and Custody Records)] -->|F52 availability state for filtering| P3
    P3 -->|F09 versioned match suggestions and factor results| D8[(D8 Match Suggestions)]
    D8 -->|F49 stored suggestions and dismissal state| P3
    P3 -->|F11 privacy-safe match notification| U
    P2 -->|F50 validated found report and reported arrangement| P5[5.0 Storage and Handover]
    P4[4.0 Claims and Verification] -->|F23 approved release authorization| P5[5.0 Storage and Handover]
    P5 -->|F29 item availability, arrangement, custody, handover history| D3[(D3 Found Item and Custody Records)]
    D3 -->|F30 found-item and custody details| P5
    P5 -->|F20 custody and handover updates| Staff[Designated Staff]
```

### Revised Level 2C matching data flow

```mermaid
flowchart LR
    Guest[Guest] -->|search criteria| Search[3.1 Search public listings]
    User[Registered User] -->|search criteria and match request| Search
    Search -->|public report query| Reports[(D2 Reports and Publication Data)]
    Reports -->|eligible report candidates| Compare[3.2 Compare and rank]
    FoundState[(D3 Found Item and Custody Records)] -->|availability state; no private custody details| Search
    Updates[2.0 Report Management] -->|new/updated report| Compare
    Rules[(D7 Categories and Matching Settings)] -->|configured weights| Compare
    Compare -->|versioned pair, score and factors| Matches[(D8 Match Suggestions)]
    Matches -->|saved suggestions and dismissal state| Suggest[3.3 Prepare suggestions]
    Suggest -->|privacy-filtered results| User
    Suggest -->|notification event| Notifications[(D5 Notifications)]
```

Search result reads can still use D2 directly through the search process. D8 contains only derived suggestion records and explanations; it is not the source of public item data or proof of ownership.

### Revised Level 2B report-registration flow

F50 is generated only for a valid found report. Lost reports do not enter storage/custody management.

```mermaid
flowchart LR
    User[Registered User] -->|lost report| Lost[2.1 Submit / edit lost report]
    User -->|found report and reported safekeeping arrangement| Found[2.2 Submit / edit found report]
    Lost --> Validate[2.3 Validate report]
    Found --> Validate
    Rules[(D7 Categories and Reporting Rules)] --> Validate
    Validate -->|validated report content and publication state| Store[2.4 Manage report records]
    Store -->|report and publication data| Reports[(D2 Reports and Publication Data)]
    Store -->|F07 new/updated report candidates| Matching[3.0 Search and Matching]
    Store -->|F50 validated found-report reference and reported arrangement only| Storage[5.0 Storage and Handover]
```

Process 5.0 records the initial found-item operational state and custody event in D3. The arrangement is a report input, not a claim that the item has already been accepted by an office. A later staff deposit or transfer is recorded as a separate custody event.

### Revised Level 2E custody and collection data flow

```mermaid
flowchart LR
    ReportManagement[2.0 Report Management] -->|F50 validated found report and reported arrangement| Register[5.1 Register found item]
    Staff[Designated Staff] -->|deposit or storage update| Register
    Register -->|initial availability state and custody event| Custody[(D3 Found Item and Custody Records)]
    Custody -->|latest arrangement, location and custodian| Manage[5.2 Maintain item availability and custody]
    Staff -->|transfer / location event| Manage
    Manage -->|append custody event and status history| Custody
    Claim[4.0 Approved claim authorization] -->|release authorization| Prepare[5.3 Prepare handover]
    Manage -->|availability and latest custody| Prepare
    Finder[Finder / Registered User] -->|finder-held release confirmation| Complete
    Prepare -->|collection instructions| Claimant[Claimant]
    Claimant -->|collection confirmation| Complete[5.4 Record physical handover]
    Staff -->|release confirmation| Complete
    Complete -->|completed handover and custody event| Custody
    Complete -->|found-item status becomes RETURNED| State[Found item state history]
    Complete -->|status / handover notification| Notifications[(D5 Notifications)]
```

The diagrams above are design artifacts, not implementation evidence. Before the final report, regenerate polished versions in the repository’s diagram format and cross-check each flow against the approved API and schema.

## 6. Initial administrator provisioning

The teacher's README requirement is retained as **initial administrator credentials and setup instructions**, not as a shared hardcoded username/password pair:

1. During first installation, an authorized operator runs a one-time bootstrap/setup process and chooses the administrator email and password.
2. A deployment-only bootstrap secret is supplied interactively or through the host's secret manager/environment; it is never committed, included in `.env.example`, or printed in logs.
3. The server validates the bootstrap secret, stores only a BCrypt password hash, and disables first-admin provisioning after success.
4. The README explains these steps and where the first credentials come from. It explicitly states that no default production password exists.
5. Tests verify that bootstrap cannot create a second initial administrator after setup is locked.

The exact command and deployment instructions will be written after the backend setup mechanism is implemented and tested.

## 7. Bonus and deployment commitments

All requested bonus work remains in scope:

- Secure item-photo and private-evidence uploads with validation and access controls.
- Database-backed analytics endpoints and responsive charts.
- Authenticated user-specific WebSocket notifications, reconnect handling, and polling fallback.
- Responsive layouts for desktop, tablet, and phone.
- Cloud deployment of frontend, API, persistent MySQL, and persistent object storage, ending with a **working public HTTPS URL**.

Deployment is complete only after external-browser verification of registration/login, report creation, search, photo persistence, claims, notifications, and the public URL. No deployment is claimed at this design stage.
