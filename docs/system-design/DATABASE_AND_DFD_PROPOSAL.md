# Database and DFD Revision Proposal

**Status:** Approved database design; MySQL migrations V1–V17 verified on clean MySQL 8.4/9.6
schemas (33 application tables, 33 primary-key constraints, 59 foreign keys, 119 indexes, 21 unique
constraints, 33 CHECK constraints; 24/24 database checks passing; schema snapshot aligned; 7 orphan
foreign-key probes rejected with MySQL 1452).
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

There is no blocking feature that requires PostgreSQL. **Use MySQL 8.x with InnoDB**; keep application queries portable where practical. Validate the generated-column constraint and Flyway migrations against the exact MySQL version selected for local, test, and deployment environments.

## 2. State ownership and business rules

The word “status” was being used for several different concepts. Each state below has one owner; a state transition does not silently change a different state machine.

| Owner | State / data | Example values | What it controls |
|---|---|---|---|
| `item_reports.publication_status` | Report publication and moderation | `SUBMITTED`, `IN_REVIEW`, `PUBLISHED`, `REJECTED`, `WITHDRAWN`, `EXPIRED`, `ARCHIVED` | Whether the report is publicly visible and whether it is moderated or archived. |
| `lost_report_details.recovery_status` | Lost-item outcome | `OPEN`, `RECOVERED` | Whether the reporter has recovered their item. It is not a moderation state. |
| `found_report_details.found_item_status` | Found-item availability | `AWAITING_STORAGE`, `AVAILABLE`, `RESERVED_FOR_COLLECTION`, `RETURNED` | Whether the item can be claimed, is reserved after an approval, or has been returned. It is not a claim status. |
| `claims.status` | Ownership review | `PENDING`, `UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, `APPROVED`, `REJECTED`, `CANCELLED` | The review of one claimant's request. |
| `custody_events` | Physical custody history | `REPORTED`, `DEPOSITED`, `TRANSFERRED`, `RELEASED`, `COLLECTED` | Who held the item, under which arrangement, at which location, and when. |
| `match_suggestions.review_status` | Match review | `PENDING`, `CONFIRMED`, `DISMISSED` | Human review of a suggestion snapshot; score tier (`POTENTIAL`/`STRONG`) is derived from thresholds and is separate. |

Additional rules:

1. A published report may be withdrawn or archived without deleting its record or history.
2. A pending claim does not itself reserve an item. On approval, a transaction checks that the item remains available, approves the claim, sets the found-item state to `RESERVED_FOR_COLLECTION`, and records both histories and an audit entry.
3. Approval is not collection. Only a physical handover confirmation sets the found-item state to `RETURNED`.
4. A single completed handover and at most one non-cancelled handover are allowed per found report. MySQL enforces these with generated nullable keys and unique indexes; cancelled attempts free the active key. Validate transitions transactionally.
5. The latest `custody_events` row is the source of the current arrangement, custodian, and storage location. Do not copy a second “current custodian” value into another table. Safekeeping edits append custody events; availability transitions are separately recorded in `item_state_history`.
6. Safekeeping arrangement is distinct from the current physical location and custodian. The supported arrangement types are finder-held, unattended collection point, and designated office; locations and operating rules are configurable.
7. An active-claim unique generated key prevents one user from maintaining multiple pending/review/requested/approved claims for the same found item. Rejected and cancelled claims may be resubmitted. Claimant responses to requests for more information are append-only.
8. A report owner cannot claim their own found item. An administrator or staff member who is the claimant or the found-report owner cannot review that claim or complete that handover.
9. Safekeeping administration can move availability between `AWAITING_STORAGE` and `AVAILABLE` only. Claim approval owns `RESERVED_FOR_COLLECTION`; the physical handover workflow owns `RETURNED`.
10. **Report images and private claim files.** Report photos are optional PNG/JPEG/WebP files, content-validated, at most 5 MiB each and at most 5 per report; the report row is locked during upload so concurrent uploads cannot exceed the limit. Claim evidence is PNG/JPEG/PDF, at most 5 MiB each and at most 5 files per claim. Both are stored outside MySQL and the public web root with opaque 32-hex object keys and SHA-256 metadata; report images live in a report-image store and claim evidence in a separate private directory whose downloads are authorised for the claim owner or an administrator and marked `no-store`. The local filesystem providers are packaged as persistent volumes in the single-image deployment.
11. **Matching algorithm `rules-v3`.** Matching scores use public report facts and seven explainable weighted factors with these defaults: photo similarity (`IMAGE`) 30, category 15, name 15, public description 15, distinguishing characteristics 15, date 5, and location 5. Thresholds default to `45` (minimum/potential) and `75` (strong); administrators may change thresholds (strong must exceed minimum) and the stored weights. Dates and locations are supporting signals and cannot match unrelated items alone. Scores below the minimum threshold are not persisted or notified. Photo comparison is content-based: both photos are sampled at 64×64 and compared with weighted structure/shape-grid 0.15, HOG-style shape/direction 0.35, colour 0.25, edge-distribution 0.20, and dHash 0.05 components, searching rotations of ±10/20/30° and grid shifts of ±2. Only rows with `image_origin='USER_UPLOAD'` are read for matching; `DEFAULT` placeholder rows never earn image points. If either report has no usable photo, `IMAGE` contributes 0 and its weight is redistributed proportionally over the other factors (explanation `IMAGE_NOT_PROVIDED`). If two reports carry byte-identical files (same SHA-256), image similarity is capped at 0.50 and explained as `IMAGE_DUPLICATE_UPLOAD`. Decoding checks 36,000,000 pixels and 12,000 px per side from the image header before decoding; extracted features use a bounded LRU cache (default 512) and failures are not cached. Admin review state is separate from score tier, and neither a match nor its confirmation changes claim or item state.
12. **Immutable snapshots and async recomputation.** Every persisted suggestion carries an immutable source fingerprint (report public fields, uploaded-photo metadata, and the scoring/weight signature), per-factor contributions and explanations, and a separate review status. Unique `(lost_report_id, found_report_id, algorithm_version, source_fingerprint)` preserves history; a generated nullable unique key (`current_pair_key`) guarantees at most one current snapshot per lost/found pair and algorithm version, with older snapshots retained as non-current. Re-evaluation runs after commit on a bounded asynchronous worker (default one daemon thread, queue capacity 1000) in a `REQUIRES_NEW` `READ_COMMITTED` transaction with up to 3 attempts (1.5 s retry delay) and a periodic repair task every 5 minutes. A stored configuration signature (algorithm version + weights + thresholds) is checked on matching reads/writes; threshold or weight changes trigger reconciliation (the `PUT` settings endpoint reconciles immediately), so lowering the minimum shows newly eligible pairs, raising it retires pairs below the minimum, and weight changes produce fresh snapshots. Startup reconciliation runs when the stored version/signature differs, and administrators can trigger reconciliation on demand via `POST /api/v1/admin/matching/settings/reconcile`. V11 retires snapshots from the older text-only scorer and the application reconciles current reports on startup.
13. Only one non-cancelled handover may exist per found item at once. Cancelling an appointment preserves the approved claim's reservation and allows a new appointment. Completion alone changes the item's state to `RETURNED` and appends a `COLLECTED` custody event.
14. In-app notifications are written in the same transaction as the workflow event and reference exactly one report, claim, or match suggestion. Events cover claim submission/decisions, report moderation, handover schedule/cancel/complete, and confirmed matches. Each notification has a per-recipient logical `dedupe_key` with a unique index on `(recipient_id, dedupe_key)`, so retries and repeated recomputation cannot create duplicate records. Titles and bodies use public report facts only; private claim submissions, private identifiers, and evidence never enter a notification. An authenticated STOMP endpoint at `/api/v1/ws` pushes newly created notifications to `/user/queue/notifications` after commit; REST polling remains the fallback and the inbox row is authoritative.
15. Administrator analytics are read-only SQL aggregates over the operational tables (7 endpoints: overview, reports by category, reports by location, reports by status, claims by status, handovers by outcome, and activity); no separate reporting store or client-computed totals are authoritative. The activity series returns a continuous UTC date range with explicit zeroes, and the SPA renders charts with Chart.js, empty states, and `<details>` data tables. Audit history is append-only, admin-only, and filterable by action, resource, actor, and inclusive dates; audit summaries never contain confidential evidence or credentials.
16. **Image provenance.** `item_images.image_origin` is `VARCHAR(20) NOT NULL DEFAULT 'USER_UPLOAD'` with a CHECK limiting values to `USER_UPLOAD` and `DEFAULT`; index `ix_item_images_report_origin (report_id, image_origin, uploaded_at)` supports display and matching lookups. Only `USER_UPLOAD` rows are genuine photos eligible for matching. Default placeholder illustrations are derived from category/title at read time, never stored in SQL or the file store, and reported as origin `DEFAULT` (or `NONE` when no illustration applies); `DEFAULT` rows, if present, never earn matching points.
17. **Access tokens and CSRF.** Browser sessions use a 15-minute HS256 JWT in the HttpOnly cookie `LF_ACCESS` scoped to `/api/v1` (`SameSite=Strict`, `Secure` when `COOKIE_SECURE=true`), with revocation stored by `jti` in `revoked_tokens` and session versioning in `users.auth_version` (the token's `ver` claim must match an `ACTIVE` account on every decode; suspension/reactivation and STAFF role changes increment the version and invalidate existing tokens immediately). Because the bearer resolver also reads that cookie, `CookieCsrfGuardFilter` runs before Spring Security's `CsrfFilter` and enforces `XSRF-TOKEN` cookie == `X-XSRF-TOKEN` header on unsafe requests that lack an explicit `Authorization` header, closing the Spring Security 7 OAuth2 resource-server default exemption. CORS allows a single configured origin.

18. **Unknown event location.** `item_reports.event_location_unknown` is an explicit boolean flag. When it is `TRUE`, `event_location_id` and `event_location_description` must both be `NULL`; when it is `FALSE`, a non-blank location description is required. The CHECK constraint `chk_reports_event_location` enforces this in MySQL. Unknown locations are displayed as "Location not known", are valid for lost and found reports, and never earn `LOCATION` matching points (explanation `LOCATION_UNKNOWN`); known-location matching is unchanged.
19. **Claimant declaration.** Every new claim stores an accepted, versioned declaration in `claim_declarations` (one row per claim): claimant identity, declaration version and full text snapshot, typed signature (the claimant's full display name, matched case-insensitively after whitespace normalization), and acceptance timestamp. The declaration wording describes the university lost-and-found service conditions and is not presented as a legally binding contract. Administrators can read the signed declaration from the claim review context and the handover drawer. Claims created before V14 keep a null declaration and the review screen reports that explicitly.
20. **Custody during active claims.** Original report details remain locked for owners while a found item has an active claim, reservation, or completed handover, but administrators can always record a physical custody change until the item is `RETURNED`. Each `custody_events` row also stores `previous_arrangement_id`, `previous_storage_location_id`, `previous_custodian_user_id` (backfilled by V15 using the preceding event, and set on every new event), together with `recorded_by` and `notes`, so the audit history reads as previous state to new state. Transferring an item never changes its availability, claim status, or handover records; `RESERVED_FOR_COLLECTION` items accept transfers only.
21. **Availability rules and explanations.** Availability remains owned by the workflow: recording a deposit for an `AWAITING_STORAGE` item makes it `AVAILABLE`; approving a claim reserves it (`RESERVED_FOR_COLLECTION`); completing the handover returns it (`RETURNED`). Administrators may only toggle between `AWAITING_STORAGE` and `AVAILABLE` with a reason, and cannot suspend availability while any claim is active. The safekeeping screen explains the current state, why manual changes are unavailable, and how availability differs from physical custody.
22. **Administrative review context and publishing checks.** `GET /api/v1/admin/reports/{reportId}/review-context` and `GET /api/v1/admin/claims/{claimId}/context` assemble the complete report, uploaded-photo metadata, reporter/claimant profile, declaration, private identifiers, status history, claims, matches, custody/availability history, and publish/decision checks for staff and administrators. Publishing (`PUBLISHED`) is rejected with `409 REPORT_INCOMPLETE` when blocking checks fail (missing name/description/category/date/location, or a found item without a valid active arrangement, required storage location/custodian, or non-terminal availability). A missing photo is a warning, not a blocker, because photos remain optional. Publishing sets `expires_at` (when null or past) from `reports.default_expiry_days`.
23. **Published-edit re-moderation.** Public-field or photo edits on a `PUBLISHED` report return it to `IN_REVIEW` with a status-history row and audit `REPORT_RESUBMITTED_FOR_REVIEW`; private-identifier-only or safekeeping-field edits keep it published.
24. **Automatic expiry.** A scheduled sweep reads `reports.expiry_warning_days` and `reports.default_expiry_days`, sends one `REPORT_EXPIRING` warning per report, and archives expired `PUBLISHED` reports only when no open/approved claim, scheduled handover, or found item in `AWAITING_STORAGE`/`RESERVED_FOR_COLLECTION`/`RETURNED` blocks it; `item_reports.expiry_warning_sent_at` makes warnings idempotent and `ix_reports_expiry` serves the sweep.

## 3. Proposed normalized relational model

The model separates account, role, category, location, report, image, claim, match, custody, and notification facts. One-to-one detail tables hold fields specific to lost or found reports. Foreign keys prevent orphaned records; status histories and audit events retain changes. The migrated schema contains **33 application tables**, **33 primary-key constraints**, **59 foreign keys**, **119 indexes**, **21 unique constraints**, and **33 CHECK constraints**, all InnoDB/utf8mb4.

| Table | Main purpose and key constraints |
|---|---|
| `users` | Account/profile data; unique normalized email and nullable unique university ID; BCrypt password hash only; affiliation type/status, department, verification note/actor/time, account status (`ACTIVE`/`SUSPENDED`/`CLOSED`), `auth_version` (JWT session invalidation), CHECK constraints. |
| `roles`, `user_roles` | Extensible roles (`USER`, `STAFF`, `ADMIN`) and a many-to-many user-role assignment with assigner and timestamp. |
| `categories`, `campus_locations` | Configurable categories and campus places; campus locations carry verification status (`VERIFIED`/`UNVERIFIED`/`PENDING`) and notes. |
| `item_reports` | Common report identity, kind, reporter, category, optional canonical event location, explicit `event_location_unknown` flag, nullable reporter-entered location description/date, public title/description, publication status, timestamps, optional expiry and `expiry_warning_sent_at` (idempotent expiry warning; `ix_reports_expiry`); `chk_reports_event_location` enforces either an unknown location (no location fields) or a non-blank description; fulltext index over public text and location description. |
| `lost_report_details`, `lost_recovery_history` | Lost-report private identifiers and current recovery status; append-only recovery transitions with actor, reason, and timestamp. |
| `found_report_details` | Found-item availability status, valuable-item flag, and private identifying details. |
| `report_status_history`, `item_state_history`, `lost_recovery_history` | Append-only publication, found-item availability, and lost-item recovery transitions with actor, reason, and timestamp. |
| `storage_arrangements`, `storage_locations`, `staff_storage_locations`, `custody_events` | Configurable arrangement types and locations, staff storage assignments, and append-only custody, deposit, transfer, release, and collection events. Each event stores the new arrangement/location/custodian plus `previous_arrangement_id`, `previous_storage_location_id`, `previous_custodian_user_id`, `recorded_by`, `notes`, and timestamps; current custody derives from the latest event. |
| `item_images` | Report image metadata and provenance; columns `image_id`, `report_id`, `uploaded_by`, `image_origin` (`VARCHAR(20) NOT NULL DEFAULT 'USER_UPLOAD'`, CHECK in `USER_UPLOAD`/`DEFAULT`), unique `object_key` (opaque 32-hex key), `media_type`, `size_bytes` (CHECK > 0), `sha256_hex`, `alt_text`, `uploaded_at`; index `ix_item_images_report_origin (report_id, image_origin, uploaded_at)`. No image binary in SQL; default placeholders are derived, never stored, and `DEFAULT` rows are excluded from matching. |
| `match_suggestions` | Immutable score snapshot for a lost/found pair, `algorithm_version` (`rules-v3`), public-input `source_fingerprint`, current-snapshot flag, generated `current_pair_key` unique for current rows, score, and separate review status (`PENDING`/`CONFIRMED`/`DISMISSED`) with reviewer metadata. Unique pair/version/fingerprint prevents duplicates while allowing re-evaluation after edits. |
| `match_factor_types`, `match_factors` | Seven factor type names (`IMAGE`, `CATEGORY`, `NAME`, `DESCRIPTION`, `CHARACTERISTICS`, `DATE`, `LOCATION`) and one row per suggestion factor with `contribution_points` and `explanation_code`. |
| `match_dismissals` | User-specific dismissal of a suggestion; unique `(suggestion_id, user_id)`. |
| `match_review_history` | Append-only administrator/staff confirmation or dismissal history with actor, reason, and time. |
| `claims`, `claim_declarations`, `claim_evidence`, `claim_status_history`, `claimant_responses` | Claim submissions, one accepted declaration per claim (`claim_declarations`: version, full text snapshot, typed signature with non-blank CHECK, acceptance timestamp, claimant reference), private evidence metadata (`object_key`, media type, size, SHA-256), decision actor/reason/history, and append-only claimant replies. A generated nullable key enforces one active claim per claimant and item. |
| `handover_records`, `handover_status_history` | Scheduled/cancelled/completed collection attempts; generated unique keys enforce at most one non-cancelled and at most one completed handover per item. Status history records each transition and reason. |
| `notifications` | In-app notifications scoped to one recipient and exactly one report, claim, or suggestion, with a per-recipient `dedupe_key` unique index on `(recipient_id, dedupe_key)` preventing duplicate records. |
| `revoked_tokens` | JWT identifier (`jti`), owning user, and expiry for server-side logout/revocation. The JWT itself and signing secret are never stored. |
| `audit_logs` | Significant administrative and workflow actions (accounts/roles, moderation, claims, custody, handovers, matches, settings, reference-data CRUD, automatic expiry archiving); avoid storing confidential evidence content in logs. |
| `system_settings` | Configurable settings: 15 seeded rows across the migrations (algorithm version `rules-v3`, thresholds 45/75, weights including `matching.weight.image`, `matching.reconciled_version`, expiry defaults, safekeeping guidance); the application writes `matching.applied_configuration` at startup/first reconcile (16 rows after first app start). |
| `admin_bootstrap_state` | Singleton lock showing whether first-admin provisioning has completed, with one-time CHECK on `singleton_id = 1`. No secret or password is stored in the bootstrap row. |

### 3NF notes

- Role names, categories, arrangement types, and campus places are stored once and referenced by keys rather than copied into report rows.
- User identity is stored in `users`; roles are separate assignments, not repeated text fields on every report.
- Lost-only and found-only attributes live in one-to-one subtype tables rather than a wide table full of unrelated nullable columns.
- Multiple matching factors, status changes, custody events, evidence files, images, and notifications are child rows, not comma-separated lists or repeated columns.
- A score is an immutable result for a particular algorithm version; its individual factors are normalized into `match_factors`. A later algorithm run or settings change creates a new fingerprint-versioned result instead of rewriting history.
- Uploaded file bytes live outside MySQL in file stores. The relational tables hold metadata, hashes, provenance, and opaque object keys.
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
        varchar university_id UK "nullable"
        varchar affiliation_type
        varchar department
        varchar affiliation_status
        varchar account_status
        int auth_version "JWT session version"
        varchar verification_note
        bigint verified_by FK
        datetime verified_at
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
        varchar category_code UK
        varchar display_name UK
        boolean active
    }
    CAMPUS_LOCATIONS {
        bigint location_id PK
        varchar location_code UK
        varchar display_name
        varchar building_name
        varchar verification_status
        varchar notes
        boolean active
    }
    ITEM_REPORTS {
        bigint report_id PK
        varchar report_kind
        bigint reporter_id FK
        bigint category_id FK
        bigint event_location_id FK
        boolean event_location_unknown "explicit unknown flag"
        varchar event_location_description "nullable"
        varchar title
        text public_description
        varchar publication_status
        datetime occurred_at
        datetime expires_at
        datetime expiry_warning_sent_at "nullable"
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
        boolean is_valuable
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
        varchar location_code UK
        varchar display_name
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
        bigint previous_arrangement_id FK "nullable"
        bigint storage_location_id FK
        bigint previous_storage_location_id FK "nullable"
        bigint custodian_user_id FK
        bigint previous_custodian_user_id FK "nullable"
        bigint recorded_by FK
        varchar event_type
        text notes
        datetime occurred_at
        datetime recorded_at
    }
    ITEM_IMAGES {
        bigint image_id PK
        bigint report_id FK
        bigint uploaded_by FK
        varchar image_origin "USER_UPLOAD or DEFAULT"
        varchar object_key UK "opaque 32-hex key"
        varchar media_type
        bigint size_bytes "CHECK > 0"
        char sha256_hex
        varchar alt_text
        datetime uploaded_at
    }
    MATCH_SUGGESTIONS {
        bigint suggestion_id PK
        bigint lost_report_id FK
        bigint found_report_id FK
        varchar algorithm_version "rules-v3"
        char source_fingerprint "immutable SHA-256"
        varchar current_pair_key UK "generated for current rows"
        boolean current_snapshot
        decimal score_snapshot
        varchar review_status
        bigint reviewed_by FK
        datetime reviewed_at
        datetime created_at
    }
    MATCH_FACTORS {
        bigint suggestion_id PK, FK
        varchar factor_code PK, FK
        decimal contribution_points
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
        varchar object_key UK
        varchar media_type
        bigint size_bytes
        char sha256_hex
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
    CLAIM_DECLARATIONS {
        bigint declaration_id PK
        bigint claim_id FK, UK
        bigint claimant_id FK
        varchar declaration_version
        text declaration_text
        varchar typed_signature "CHECK non-blank"
        datetime accepted_at
    }
    HANDOVER_RECORDS {
        bigint handover_id PK
        bigint found_report_id FK
        bigint claim_id FK
        bigint recorded_by FK
        varchar outcome
        datetime scheduled_at
        datetime completed_at
        varchar completion_notes
        bigint completed_report_id "generated nullable unique"
        bigint active_or_completed_report_id "generated nullable unique"
        datetime created_at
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
        varchar title
        varchar body
        bigint report_id FK
        bigint claim_id FK
        bigint suggestion_id FK
        varchar dedupe_key "unique per recipient"
        datetime read_at
        datetime created_at
    }
    AUDIT_LOGS {
        bigint audit_id PK
        bigint actor_id FK
        varchar action_code
        varchar resource_type
        bigint resource_id
        varchar event_summary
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
    CAMPUS_LOCATIONS o|--o{ ITEM_REPORTS : occurred_at
    ITEM_REPORTS ||--o| LOST_REPORT_DETAILS : lost_subtype
    ITEM_REPORTS ||--o| FOUND_REPORT_DETAILS : found_subtype
    ITEM_REPORTS ||--o{ REPORT_STATUS_HISTORY : has
    LOST_REPORT_DETAILS ||--o{ LOST_RECOVERY_HISTORY : has
    FOUND_REPORT_DETAILS ||--o{ ITEM_STATE_HISTORY : has
    STORAGE_ARRANGEMENTS ||--o{ CUSTODY_EVENTS : describes
    STORAGE_LOCATIONS o|--o{ CUSTODY_EVENTS : locates
    USERS ||--o{ STAFF_STORAGE_LOCATIONS : assigned
    STORAGE_LOCATIONS ||--o{ STAFF_STORAGE_LOCATIONS : staffed_by
    CAMPUS_LOCATIONS o|--o{ STORAGE_LOCATIONS : contains
    FOUND_REPORT_DETAILS ||--o{ CUSTODY_EVENTS : custody_history
    USERS ||--o{ CUSTODY_EVENTS : custodian_or_recorder
    ITEM_REPORTS ||--o{ ITEM_IMAGES : pictured_by
    USERS ||--o{ ITEM_IMAGES : uploads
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
    CLAIMS ||--o| CLAIM_DECLARATIONS : signed_by_claimant
    USERS ||--o{ CLAIM_DECLARATIONS : signs
    STORAGE_ARRANGEMENTS o|--o{ CUSTODY_EVENTS : previous_arrangement
    STORAGE_LOCATIONS o|--o{ CUSTODY_EVENTS : previous_location
    USERS o|--o{ CUSTODY_EVENTS : previous_custodian
    FOUND_REPORT_DETAILS ||--o{ HANDOVER_RECORDS : handover_history
    CLAIMS ||--o{ HANDOVER_RECORDS : authorizes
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

The Level 0 context diagram has no internal stores, so its external actors and flows do not change. The following internal DFD views were updated for the implemented system:

- **Level 1:** D8 Match Suggestions Database stores versioned `rules-v3` snapshots. F09 writes suggestions to D8; F49 reads stored suggestions and dismissal state from D8 to Process 3.0. D2 holds report/publication data and image metadata (not raw image bytes), D3 holds found-item operational state and custody history, and D7 holds categories and matching settings. F50 passes every new found report to Process 5.0 so storage workflow is initialized (finder-held, unattended, or designated office). F52 supplies availability filtering to Process 3.0.
- **Level 2B:** D2 contains report content and publication/moderation state, not custody or storage-transfer state. On a validated found report, Process 2.0 also sends F50 (report reference and reported arrangement) to Process 5.0 for operational registration. Optional photo uploads validate the file signature, enforce the 5 MiB and 5-photo limits under a report row lock, store bytes in the report-image store, and record `USER_UPLOAD` metadata in D2.
- **Level 2C:** F09 writes to D8 and F49 reads from D8 to Process 3.0. D2 provides report candidates and image metadata; the report-image store provides only `USER_UPLOAD` files for content-based comparison; D3 provides found-item availability; D7 provides `rules-v3` weights and thresholds; none of D2/D3 contains generated match rows. After-commit work, retries, the 5-minute repair task, and configuration-signature reconciliation keep D8 current without duplicates.
- **Level 2E:** Process 5.0 receives F50 from report management and F19 staff deposits/updates/transfers, including transfers while a claim is pending or approved. D3 contains found-item availability, storage arrangement, custodian, custody events (with previous-to-new state for auditing), and handover records. The latest custody event determines current location/custodian, while availability transitions remain separate in `item_state_history`.
- **Level 2D:** D4 remains the claim/evidence store (metadata in SQL; private bytes in the separate evidence directory); claim status is separate from found-item state and physical handover. Each new claim stores its accepted claimant declaration (version, statement snapshot, typed signature, timestamp) and duplicates the claimant identity through the claim reference. Claim review context joins D2 report details, uploaded-photo metadata, D4 declaration/evidence, D3 custody history and D8 match suggestions for staff/administrator decisions.
- **Account/authentication views:** D1 includes password hashes, role assignments, and revoked JWT identifiers. Logout validates the presented token and records only its `jti`/expiry; protected requests reject revoked identifiers. Browser mutations also pass `CookieCsrfGuardFilter` and `CsrfFilter` before reaching protected endpoints.

### Authentication/logout data flow

```mermaid
flowchart LR
    User[Guest / Registered User] -->|"registration details or credentials"| Auth[1.0 Account and Authentication]
    Auth -->|"lookup/create account and role records"| D1[(D1 User, Role and Revocation Records)]
    D1 -->|"password hash, account status, assigned roles"| Auth
    Auth -->|"15-minute signed JWT in HttpOnly cookie LF_ACCESS"| User
    User -->|"logout request with JWT cookie"| Logout[1.2 Validate and revoke token]
    Logout -->|"store jti, user and expiry only"| Revoked[(D1 Revoked Token Records)]
    Revoked -->|"revocation state"| Logout
    Logout -->|"clear cookie and logout result"| User
    Browser[Browser mutation with XSRF-TOKEN cookie] -->|"X-XSRF-TOKEN header"| Guard[CookieCsrfGuardFilter then CsrfFilter]
    Guard -->|"matching token or 403"| Protected[Protected API request]
    Protected -->|"JWT cookie or bearer header"| Validate[Validate JWT and roles]
    Validate -->|"check jti revocation"| Revoked
    Validate -->|"check account_active and auth_version"| D1
    Validate -->|"authorized principal or 401/403"| Protected
```

The browser JWT cookie is `LF_ACCESS`, `HttpOnly`, scoped to `/api/v1`, `SameSite=Strict`, `Secure` when `COOKIE_SECURE=true`, and short-lived (15 minutes). Every JWT carries `ver` = `users.auth_version`; a decode is valid only when the account is `ACTIVE`, the version matches and the `jti` is not revoked, so suspension/reactivation and STAFF role changes invalidate old tokens immediately; a `401` clears the stale cookie. The D1 store note "Revoked Token Records" also covers the user's `auth_version` session counter. Because browsers attach cookies automatically, `CookieCsrfGuardFilter` runs before Spring Security's `CsrfFilter` and requires an `X-XSRF-TOKEN` header matching the `XSRF-TOKEN` cookie for unsafe requests that lack an explicit `Authorization` header; this closes the Spring Security 7 OAuth2 resource-server default that exempted requests authenticated by its bearer resolver, including the cookie JWT. Local Compose disables TLS only on the isolated development network; deployed configuration enables certificate/hostname verification through the HTTPS reverse proxy.

### Revised Level 1 store and process view

```mermaid
flowchart LR
    U[Registered User] -->|"F05 report details and updates"| P2[2.0 Report Management]
    P2 -->|"F06 validated report content and publication state"| D2[(D2 Reports and Publication Data)]
    P2 -->|"F07 new or updated report candidates"| P3[3.0 Search and Matching]
    D2 -->|"F08 existing report and public listing data"| P3
    D3[(D3 Found Item and Custody Records)] -->|"F52 availability state for filtering"| P3
    P3 -->|"F09 versioned match suggestions and factor results"| D8[(D8 Match Suggestions)]
    D8 -->|"F49 stored suggestions and dismissal state"| P3
    P3 -->|"F11 privacy-safe match notification"| U
    P2 -->|"F50 validated found report and reported arrangement"| P5[5.0 Storage and Handover]
    P4[4.0 Claims and Verification] -->|"F23 approved release authorization"| P5[5.0 Storage and Handover]
    P5 -->|"F29 item availability, arrangement, custody, handover history"| D3[(D3 Found Item and Custody Records)]
    D3 -->|"F30 found-item and custody details"| P5
    P5 -->|"F20 custody and handover updates"| Staff[Designated Staff]
```

### Revised Level 2C matching data flow

```mermaid
flowchart LR
    Guest[Guest] -->|"search criteria"| Search[3.1 Search public listings]
    User[Registered User] -->|"search criteria and match request"| Search
    Search -->|"public report query"| Reports[(D2 Reports and Publication Data)]
    Reports -->|"eligible report candidates"| Compare[3.2 Compare and rank]
    FoundState[(D3 Found Item and Custody Records)] -->|"availability state; no private custody details"| Search
    Updates[2.0 Report Management] -->|"new/updated report"| Compare
    Images[(Report image files: USER_UPLOAD only)] -->|"64x64 content features"| Compare
    Rules[(D7 Categories and Matching Settings)] -->|"rules-v3 weights and thresholds"| Compare
    Compare -->|"versioned pair, score and factors"| Matches[(D8 Match Suggestions)]
    Worker[3.4 Async recompute, retry and repair] -->|"after-commit READ_COMMITTED recomputation"| Compare
    Reconcile[3.5 Startup and admin reconciliation] -->|"configuration signature and threshold check"| Worker
    Admin[Administrator matching settings] -->|"threshold or weight change"| Reconcile
    Matches -->|"saved current suggestions and dismissal state"| Suggest[3.3 Prepare suggestions]
    Suggest -->|"privacy-filtered results"| User
    Suggest -->|"notification event"| Notifications[(D5 Notifications)]
```

Search result reads can still use D2 directly through the search process. D8 contains only derived suggestion records and explanations; it is not the source of public item data or proof of ownership. Only `item_images` rows with `image_origin='USER_UPLOAD'` are read from the report-image store; generated default placeholders (`DEFAULT`) are never stored and never earn image points. Reports marked `event_location_unknown = TRUE` provide no location signal, receive zero `LOCATION` points, and are explained as `LOCATION_UNKNOWN`; known locations keep the existing same-location and shared-term scoring. Byte-identical uploads (same SHA-256) are capped at 0.50 similarity with explanation `IMAGE_DUPLICATE_UPLOAD`, and a pair with no usable photo on either side redistributes the image weight over the other factors with explanation `IMAGE_NOT_PROVIDED`. The image feature cache is a bounded LRU map (default 512) and failures are not cached.

### Revised Level 2B report-registration flow

F50 is generated only for a valid found report. Lost reports do not enter storage/custody management.

```mermaid
flowchart LR
    User[Registered User] -->|"lost report"| Lost[2.1 Submit / edit lost report]
    User -->|"found report and reported safekeeping arrangement"| Found[2.2 Submit / edit found report]
    User -->|"optional PNG JPEG or WebP photo"| Photos[2.5 Validate and store report photo]
    Lost --> Validate[2.3 Validate report]
    Found --> Validate
    Photos -->|"content signature size and 5-photo limit"| PhotoStore[(Report image store: opaque 32-hex keys)]
    Photos -->|"USER_UPLOAD image metadata"| Store[2.4 Manage report records]
    Rules[(D7 Categories and Reporting Rules)] --> Validate
    Validate -->|"validated report content and publication state"| Store
    Store -->|"report and publication data"| Reports[(D2 Reports and Publication Data)]
    Store -->|"F07 new/updated report candidates"| Matching[3.0 Search and Matching]
    Store -->|"F50 validated found-report reference and reported arrangement only"| Storage[5.0 Storage and Handover]
```

Process 2.5 locks the report row while checking the five-photo limit, validates content, stores bytes outside MySQL, writes `image_origin='USER_UPLOAD'` metadata, and schedules after-commit match recomputation. Process 5.0 records the initial found-item operational state and custody event in D3. The arrangement is a report input, not a claim that the item has already been accepted by an office. A later staff deposit or transfer is recorded as a separate custody event. Default placeholder illustrations are derived from category/title for display and are never stored as rows or files.

### Revised Level 2E custody and collection data flow

```mermaid
flowchart LR
    ReportManagement[2.0 Report Management] -->|"F50 validated found report and reported arrangement"| Register[5.1 Register found item]
    Staff[Designated Staff] -->|"deposit or storage update"| Register
    Register -->|"initial availability state and custody event"| Custody[(D3 Found Item and Custody Records)]
    Custody -->|"latest arrangement, location and custodian"| Manage[5.2 Maintain item availability and custody]
    Staff -->|"transfer / location event"| Manage
    Manage -->|"append custody event and status history"| Custody
    Claim[4.0 Approved claim authorization] -->|"release authorization"| Prepare[5.3 Prepare handover]
    Manage -->|"availability and latest custody"| Prepare
    Prepare -->|"collection instructions"| Claimant[Claimant]
    Claimant -->|"collection confirmation"| Complete[5.4 Record physical handover]
    Staff -->|"completion by staff or administrator not claimant or report owner"| Complete
    Complete -->|"completed handover and custody event"| Custody
    Complete -->|"found-item status becomes RETURNED"| State[Found item state history]
    Complete -->|"status / handover notification"| Notifications[(D5 Notifications)]
```

The diagrams above reflect the implemented schema and API: migrations V1–V17 are the source of truth, `database/test_migrations.py` checks that every migration table appears in the ER diagram above, and the matching flows align with the `rules-v3` implementation, the asynchronous worker, and settings reconciliation.

## 6. Initial administrator provisioning

The teacher's README requirement is retained as **initial administrator credentials and setup instructions**, not as a shared hardcoded username/password pair:

1. During first installation, an authorized operator sets a unique per-install `BOOTSTRAP_ADMIN_SECRET` in the environment or deployment secret manager.
2. The operator first calls `GET /api/v1/auth/csrf` to obtain the `XSRF-TOKEN` cookie, then sends `POST /api/v1/admin/bootstrap` with the matching `X-XSRF-TOKEN` header, the `X-Admin-Bootstrap-Secret` header, and JSON fields `email`, `displayName`, and a privately chosen password.
3. The server validates the bootstrap secret, stores only a BCrypt password hash (cost 12), grants `USER` and `ADMIN`, records the bootstrap event in `admin_bootstrap_state`, and locks the singleton row in one transaction.
4. The README explains these steps and where the first credentials come from. It explicitly states that no default production password exists; only the opt-in demo profile publishes sample accounts.
5. Tests verify that bootstrap cannot create a second initial administrator after setup is locked, and the separate configuration/bootstrap secret is never committed, logged, or stored in SQL.

The secret and chosen password are operator-provided for each installation; neither is a published or hardcoded credential.

## 7. Bonus and deployment commitments

Implemented bonus work and its current status:

- Secure item-photo (PNG/JPEG/WebP, max 5 MiB each, max 5 per report, report-row lock, opaque 32-hex keys, `image_origin` provenance) and private claim evidence (PNG/JPEG/PDF, max 5 files, max 5 MiB each, separate private directory with authorised `no-store` downloads) uploads with validation and access controls.
- Seven database-backed analytics endpoints (overview, category, location, status, claim status, handover outcome, continuous activity series) rendered with Chart.js, chart empty states, and `<details>` data tables.
- Authenticated `/api/v1/ws` STOMP notifications with per-recipient dedupe keys, after-commit push to `/user/queue/notifications`, reconnect handling, and REST polling fallback.
- Responsive editorial SPA (22 view components, 24 routes, breakpoints 1180/1080/960/720/420 px, reduced-motion support, accessible drawer dialogs) and content-based `rules-v3` matching with asynchronous recompute, retry/repair, and settings reconciliation.
- A root `Dockerfile` builds one image serving the built Vue SPA and Spring Boot API on one origin; `compose.prod.yaml` runs MySQL 8.4 + app + optional Caddy 2.10 HTTPS (`deploy/Caddyfile`) with persistent volumes for MySQL, report images, and private evidence; `.env.production.example` is the template. Locally verified on 21 December 2026 (fresh V1–V16 migrations, SPA routes, health, auth, CSRF, uploads, restart persistence; the current tree adds V17, which has not yet been deployed to Railway), and **publicly deployed on Railway on 22 December 2026** at https://app-production-5fd7a090.up.railway.app (branch `final-submission`, commit `d25e245`, root `Dockerfile`: one `app` service serving the SPA and API, a private Railway MySQL service, and a volume mounted at `/data`). Public verification passed 105/105 main checks and 14/14 after-restart checks, plus real-browser login/CSRF, `wss://` STOMP notification, analytics and admin claims checks (`docs/testing/evidence/railway-cloud-verification.md`).

Not yet done: private object storage integration; report images and claim evidence use persistent filesystem volumes (the Railway deployment mounts one `/data` volume) rather than private object storage. The Railway deployment runs on a Trial workspace with a Railway-provided domain (no custom domain, paid plan, SLA or multi-replica/HA); `/v3/api-docs` and Swagger UI remain enabled by default.
