# Design Report

## University Lost and Found Management System — The Found Desk

| Item | Value |
|---|---|
| Version | 2.0 (final submission) |
| Date | 25 December 2026 |
| Related SRS | `docs/SRS/SRS.md` |
| Data/DFD proposal | `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md` |
| API reference | `docs/api/API_REFERENCE.md` |
| Implementation | `frontend/`, `backend/`, `database/`, `Dockerfile`, `compose.prod.yaml` |

## 1. Design goals

1. Keep public discovery, private ownership evidence, moderation, custody, and physical collection
   as separate concerns.
2. Make every workflow state transition and every match suggestion explainable and auditable.
3. Enforce invariants in MySQL as well as in application code.
4. Present a colourful, accessible campus editorial desk rather than a generic admin dashboard, with
   private evidence visibly separated from public content.
5. Keep the deliverable operable on a student laptop with Docker Compose and deployable as one
   single-origin image with MySQL.
6. Treat user-uploaded photos as untrusted input: validate content, bound decoding work, and keep
   matching derived from genuine evidence rather than placeholders.

## 2. Three-tier architecture

```mermaid
flowchart LR
  subgraph BrowserTier["Browser"]
    SPA["Vue 3 + TypeScript SPA<br/>22 views · 24 router entries"]
    STOMP["STOMP client<br/>@stomp/stompjs"]
  end

  subgraph Origin["Single HTTPS origin"]
    Static["Spring Boot serves built Vite SPA<br/>production static resources"]
    ViteProxy["Vite dev server :5173<br/>/api and WebSocket proxy in local development"]
  end

  subgraph AppTier["Spring Boot 4.2 / Java 21 application"]
    Security["Security filter chain<br/>CookieCsrfGuardFilter then CsrfFilter<br/>JWT cookie or bearer · CORS · RBAC"]
    REST["REST controllers<br/>97 mappings under /api/v1 → 20 controllers<br/>GET /healthz · SpaForwardController"]
    Services["Domain services<br/>reports · images · matching · claims<br/>safekeeping · handovers · notifications"]
    Analytics["Analytics and audit<br/>read-only SQL aggregates"]
    Broker["Simple STOMP broker<br/>/api/v1/ws"]
    Worker["Async matching worker<br/>after-commit recompute · retries · 5-minute repair<br/>startup and admin reconcile"]
    Pipeline["Image feature pipeline<br/>USER_UPLOAD rows only · bounded LRU cache"]
  end

  subgraph DataTier["Data and files"]
    MySQL[("MySQL 8.4-compatible / InnoDB<br/>Flyway V1–V17 · 33 tables")]
    ReportFiles[("Report image store<br/>opaque 32-hex keys")]
    EvidenceFiles[("Private claim evidence store<br/>separate directory · no-store downloads")]
  end

  SPA -->|"HTTPS JSON + HttpOnly LF_ACCESS cookie and X-XSRF-TOKEN header"| Static
  Static -->|"SPA routes"| SPA
  Static -->|"API routes"| Security
  ViteProxy -->|"/api proxy locally"| Security
  STOMP -->|"JWT handshake"| Broker
  Security --> REST
  REST --> Services
  REST --> Analytics
  Services --> MySQL
  Analytics --> MySQL
  Services --> ReportFiles
  Services --> EvidenceFiles
  Services -->|"after commit"| Broker
  Broker -->|"user destination"| STOMP
  Services -->|"schedule report recompute"| Worker
  Worker -->|"REQUIRES_NEW READ_COMMITTED"| Services
  Services -->|"compare photos"| Pipeline
  Pipeline -->|"read USER_UPLOAD files"| ReportFiles
  REST -->|"PUT settings or reconcile"| Worker
```

### 2.1 Presentation tier

- Vue 3 Composition API, TypeScript, Vite 8, Vue Router, Pinia, Axios, Chart.js,
  `@stomp/stompjs`, `@lucide/vue`.
- 22 view components under `frontend/src/views`; shared layout/components under
  `frontend/src/components` (header, footer, tabs, chart panel, pagination, report image manager,
  status badge, empty/error/loading states, toast host); typed API models in
  `frontend/src/types/api.ts`.
- Auth store boots CSRF and the current user, clears the session on 401, and retries a failed
  bootstrap on the next navigation; router guards enforce `requiresAuth`, `requiresStaff`, and
  `requiresAdmin`.
- Single-origin API only: no `VITE_API_BASE_URL`; Axios uses `withCredentials: true` and
  `withXSRFToken: true` with `XSRF-TOKEN` / `X-XSRF-TOKEN`. Locally the Vite dev server proxies
  `/api` (including WebSocket) to `http://localhost:8080`.
- REST remains authoritative; the STOMP client adds live updates and reconnects while polling stays
  available as fallback.
- 2026 editorial visual system: navy, cobalt, cream, coral, lime, and lavender palette
  (`#111936`, `#2457e6`, `#fff7e7`, `#ff6b4a`, `#c9f36b`, `#cbb8ff`); self-hosted Bricolage
  Grotesque, Instrument Serif, and DM Sans fonts; locally stored documentary photography; collage
  and sticker-label compositions; restrained motion with reduced-motion support; responsive
  breakpoints at 1180/1080/960/720/420 px.
- Date/time inputs convert with `utcToLocalInput` / `localInputToUtc` so editing a report without
  touching the date/time preserves the exact UTC instant.
- Accessibility: semantic landmarks, labelled controls, drawer dialogs with `role="dialog"`,
  `aria-modal`, Escape handling and focus trap, chart empty states, and `<details>` data tables for
  every chart.

### 2.2 Application tier

| Module | Responsibility |
|---|---|
| `auth`, `security` | Registration/login/logout, BCrypt(12), JWT cookie/bearer resolver with `ver` session-version validation, `CookieCsrfGuardFilter` + CSRF, CORS, revocation, roles, one-time bootstrap, profile and affiliation |
| `reports` | Public search/detail, owner CRUD/withdrawal/recovery, moderation, published-edit re-moderation, report image upload/replace/remove, default placeholder catalogue, audited reference data, scheduled expiry sweep (`ReportExpiryService`/`ReportExpiryScheduler`) |
| `matches` | `rules-v3` 7-factor scoring, content-based image features and bounded cache, snapshot fingerprints, thresholds/weights, reconciliation, async worker and periodic repair, user dismissals, staff/admin review |
| `claims` | Private submissions, evidence storage/download (`no-store`), status transitions, claimant responses |
| `safekeeping` | Custody events, current custody projection, availability transitions, valuable-item guidance settings |
| `handovers` | Scheduling, cancellation, completion, conflict-of-interest checks, custody/item state |
| `notifications` | Transactional persistence with dedupe keys, STAFF + ADMIN claim-review recipients, expiry/archive notifications, REST inbox, unread counts, after-commit STOMP push, JWT handshake interceptor |
| `analytics` | Seven read-only SQL aggregate endpoints for overview, breakdowns, and activity |
| `audit` | Filterable admin timeline over `audit_logs` |
| `web` | `GET /healthz` liveness endpoint and `SpaForwardController` SPA shell forwarding |

Controllers validate transport concerns and HTTP mappings (97 REST endpoint mappings under
`/api/v1` across 20 controllers); services own transaction boundaries, state machines, permissions,
and audit writes; repositories use Spring `JdbcTemplate` with explicit SQL and batched queries for
match lists/details. Flyway migrations bundled from `database/migrations` are the schema source of
truth.

### 2.3 Data tier

MySQL 8.4-compatible/InnoDB (Compose bundle MySQL 8.4; Railway MySQL 9.7), utf8mb4, UTC
connection semantics. Flyway migrations V1–V17 are the schema source of truth: 33 application
tables, 33 primary-key constraints, 59 foreign keys, 119 indexes, 21 unique constraints, and 33
CHECK constraints. `database/schema.sql` is a generated snapshot aligned with
the migrations; `database/seed.sql` is the V2 reference snapshot. Private evidence bytes live
outside MySQL and the public web root in a separate directory; report image bytes live in a separate
report-image store, and the database stores opaque keys, hashes, and validated metadata.
`system_settings` has 15 seeded rows across the migrations; the application writes
`matching.applied_configuration` at startup/first reconcile (16 rows after first app start).

## 3. Relational model

Fresh V1–V17 schema: **33 application tables**. V9 adds university affiliation/verification,
campus-location verification metadata, the valuable-item flag, and staff storage assignments; V10
adds notification dedupe keys, one-current-snapshot uniqueness, the characteristics factor, and the
reconciliation setting; V11 adds visual/contextual matching (`rules-v3`, `IMAGE` factor, new
weights); V12 adds `item_images.image_origin` provenance and `ix_item_images_report_origin`; V13 adds the explicit unknown-location flag/CHECK and nullable location description; V14 adds `claim_declarations`; V15 adds previous-state columns to `custody_events` and backfills them; V16 replaces artificial sample-data wording in reserved demo rows without touching user-created rows; V17 adds `users.auth_version` (JWT session invalidation), `item_reports.expiry_warning_sent_at`, and `ix_reports_expiry (publication_status, expires_at)`.

```mermaid
erDiagram
    ROLES {
        bigint role_id PK
        varchar role_code UK
        varchar display_name
    }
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
        datetime updated_at
    }
    USER_ROLES {
        bigint user_id PK, FK
        bigint role_id PK, FK
        bigint assigned_by FK
        datetime assigned_at
    }
    CATEGORIES {
        bigint category_id PK
        varchar category_code UK
        varchar display_name UK
        boolean active
        datetime created_at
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
    STORAGE_ARRANGEMENTS {
        bigint arrangement_id PK
        varchar arrangement_code UK
        varchar display_name
        text instructions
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
        datetime occurred_at
        varchar publication_status
        datetime expires_at
        datetime expiry_warning_sent_at "nullable"
        datetime created_at
        datetime updated_at
    }
    LOST_REPORT_DETAILS {
        bigint report_id PK, FK
        varchar recovery_status
        text private_identifiers
    }
    LOST_RECOVERY_HISTORY {
        bigint history_id PK
        bigint lost_report_id FK
        varchar from_status
        varchar to_status
        bigint changed_by FK
        varchar reason
        datetime changed_at
    }
    FOUND_REPORT_DETAILS {
        bigint report_id PK, FK
        varchar found_item_status
        boolean is_valuable
        text private_identifiers
    }
    ITEM_STATE_HISTORY {
        bigint history_id PK
        bigint found_report_id FK
        varchar from_state
        varchar to_state
        bigint changed_by FK
        varchar reason
        datetime changed_at
    }
    REPORT_STATUS_HISTORY {
        bigint history_id PK
        bigint report_id FK
        varchar from_status
        varchar to_status
        bigint changed_by FK
        varchar reason
        datetime changed_at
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
        varchar notes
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
    MATCH_FACTOR_TYPES {
        varchar factor_code PK
        varchar display_name
    }
    MATCH_FACTORS {
        bigint suggestion_id PK, FK
        varchar factor_code PK, FK
        decimal contribution_points
        varchar explanation_code
    }
    MATCH_DISMISSALS {
        bigint suggestion_id PK, FK
        bigint user_id PK, FK
        datetime dismissed_at
    }
    MATCH_REVIEW_HISTORY {
        bigint history_id PK
        bigint suggestion_id FK
        varchar from_status
        varchar to_status
        bigint changed_by FK
        varchar reason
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
        datetime updated_at
    }
    CLAIM_STATUS_HISTORY {
        bigint history_id PK
        bigint claim_id FK
        varchar from_status
        varchar to_status
        bigint changed_by FK
        varchar decision_reason
        datetime changed_at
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
        varchar collection_instructions
        varchar completion_notes
        bigint completed_report_id "generated nullable unique"
        bigint active_or_completed_report_id "generated nullable unique"
        datetime created_at
    }
    HANDOVER_STATUS_HISTORY {
        bigint history_id PK
        bigint handover_id FK
        varchar from_outcome
        varchar to_outcome
        bigint changed_by FK
        varchar reason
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
    SYSTEM_SETTINGS {
        varchar setting_key PK
        varchar setting_value
        bigint updated_by FK
        datetime updated_at
    }
    ADMIN_BOOTSTRAP_STATE {
        tinyint singleton_id PK
        bigint completed_by FK
        datetime completed_at
    }
    REVOKED_TOKENS {
        char jti PK
        bigint user_id FK
        datetime expires_at
        datetime revoked_at
    }

    USERS ||--o{ USER_ROLES : assigned
    ROLES ||--o{ USER_ROLES : grants
    USERS ||--o{ ITEM_REPORTS : reports
    CATEGORIES ||--o{ ITEM_REPORTS : classifies
    CAMPUS_LOCATIONS o|--o{ ITEM_REPORTS : located_at
    ITEM_REPORTS ||--o| LOST_REPORT_DETAILS : lost_details
    ITEM_REPORTS ||--o| FOUND_REPORT_DETAILS : found_details
    ITEM_REPORTS ||--o{ REPORT_STATUS_HISTORY : publication_history
    USERS ||--o{ REPORT_STATUS_HISTORY : changes
    LOST_REPORT_DETAILS ||--o{ LOST_RECOVERY_HISTORY : recovery_history
    USERS ||--o{ LOST_RECOVERY_HISTORY : changes
    FOUND_REPORT_DETAILS ||--o{ ITEM_STATE_HISTORY : availability_history
    USERS ||--o{ ITEM_STATE_HISTORY : changes
    FOUND_REPORT_DETAILS ||--o{ CUSTODY_EVENTS : custody
    STORAGE_ARRANGEMENTS ||--o{ CUSTODY_EVENTS : arrangement
    STORAGE_LOCATIONS o|--o{ CUSTODY_EVENTS : location
    USERS ||--o{ CUSTODY_EVENTS : custodian_or_recorder
    CAMPUS_LOCATIONS o|--o{ STORAGE_LOCATIONS : contains
    USERS ||--o{ STAFF_STORAGE_LOCATIONS : assigned
    STORAGE_LOCATIONS ||--o{ STAFF_STORAGE_LOCATIONS : staffed_by
    ITEM_REPORTS ||--o{ ITEM_IMAGES : pictured_by
    USERS ||--o{ ITEM_IMAGES : uploads
    ITEM_REPORTS ||--o{ MATCH_SUGGESTIONS : lost_side
    ITEM_REPORTS ||--o{ MATCH_SUGGESTIONS : found_side
    USERS o|--o{ MATCH_SUGGESTIONS : reviews
    MATCH_SUGGESTIONS ||--o{ MATCH_FACTORS : explains
    MATCH_FACTOR_TYPES ||--o{ MATCH_FACTORS : defines
    MATCH_SUGGESTIONS ||--o{ MATCH_DISMISSALS : hidden_by
    USERS ||--o{ MATCH_DISMISSALS : dismisses
    MATCH_SUGGESTIONS ||--o{ MATCH_REVIEW_HISTORY : reviewed
    USERS ||--o{ MATCH_REVIEW_HISTORY : acts
    FOUND_REPORT_DETAILS ||--o{ CLAIMS : receives
    USERS ||--o{ CLAIMS : submits
    CLAIMS ||--o{ CLAIM_STATUS_HISTORY : status_history
    USERS ||--o{ CLAIM_STATUS_HISTORY : changes
    CLAIMS ||--o{ CLAIM_EVIDENCE : evidence
    USERS ||--o{ CLAIM_EVIDENCE : uploads
    CLAIMS ||--o{ CLAIMANT_RESPONSES : responses
    CLAIMS ||--o| CLAIM_DECLARATIONS : signed_by_claimant
    USERS ||--o{ CLAIM_DECLARATIONS : signs
    STORAGE_ARRANGEMENTS o|--o{ CUSTODY_EVENTS : previous_arrangement
    STORAGE_LOCATIONS o|--o{ CUSTODY_EVENTS : previous_location
    USERS o|--o{ CUSTODY_EVENTS : previous_custodian
    CLAIMS ||--o{ HANDOVER_RECORDS : authorizes
    FOUND_REPORT_DETAILS ||--o{ HANDOVER_RECORDS : handovers
    USERS ||--o{ HANDOVER_RECORDS : records
    HANDOVER_RECORDS ||--o{ HANDOVER_STATUS_HISTORY : history
    USERS ||--o{ HANDOVER_STATUS_HISTORY : changes
    USERS ||--o{ NOTIFICATIONS : receives
    ITEM_REPORTS o|--o{ NOTIFICATIONS : about_report
    CLAIMS o|--o{ NOTIFICATIONS : about_claim
    MATCH_SUGGESTIONS o|--o{ NOTIFICATIONS : about_suggestion
    USERS o|--o{ AUDIT_LOGS : acts
    USERS ||--o{ REVOKED_TOKENS : revokes
    USERS o|--o{ SYSTEM_SETTINGS : updates
    USERS o|--o{ ADMIN_BOOTSTRAP_STATE : completes
```

### 3.1 Integrity choices

- **One active claim per claimant/item:** generated nullable active key + unique index; rejected and
  cancelled claims free the key.
- **At most one non-cancelled handover per item:** generated key populated for `SCHEDULED`/`COMPLETED`
  outcomes; cancellation frees it.
- **One completed handover per item:** generated key populated only for `COMPLETED`.
- **One current match snapshot per pair/version:** generated `current_pair_key`
  (`lost:found:algorithm_version` for current rows) with a unique index; older snapshots remain
  stored with `current_snapshot = FALSE`.
- **Immutable match snapshots:** pair + algorithm version + unique SHA-256 `source_fingerprint`
  covering public report fields, uploaded-photo metadata, and the scoring/weight signature;
  per-factor `contribution_points` and `explanation_code` rows in `match_factors`.
- **Review state separate from score:** `review_status` (`PENDING`/`CONFIRMED`/`DISMISSED`) with
  reviewer/time consistency CHECKs; strength (`POTENTIAL`/`STRONG`) is computed from thresholds.
- **Image provenance:** `item_images.image_origin` CHECK in (`USER_UPLOAD`, `DEFAULT`) defaulting to
  `USER_UPLOAD`; index `ix_item_images_report_origin (report_id, image_origin, uploaded_at)`;
  `size_bytes > 0` CHECK and unique `object_key`.
- **One notification resource:** CHECK constraint enforces exactly one of report/claim/suggestion,
  and unique `(recipient_id, dedupe_key)` prevents duplicate inbox rows.
- **Append-only histories:** report status, item state, lost recovery, custody, claim status,
  claimant responses, match review, handover status, and audit.
- **Schema breadth:** 33 tables, 33 primary-key constraints, 59 foreign keys, 119 indexes, 21 unique
  constraints, and 33 CHECK constraints, all InnoDB/utf8mb4.

### 3.2 Separate state machines

```mermaid
stateDiagram-v2
    state "Report publication" as Report {
        [*] --> SUBMITTED
        SUBMITTED --> IN_REVIEW
        IN_REVIEW --> SUBMITTED
        SUBMITTED --> PUBLISHED
        IN_REVIEW --> PUBLISHED
        SUBMITTED --> REJECTED
        IN_REVIEW --> REJECTED
        SUBMITTED --> WITHDRAWN : owner withdraws
        IN_REVIEW --> WITHDRAWN : owner withdraws
        PUBLISHED --> EXPIRED : staff expires
        PUBLISHED --> ARCHIVED : staff archives or automatic expiry sweep
        PUBLISHED --> WITHDRAWN : owner withdraws
        PUBLISHED --> IN_REVIEW : owner edits public details or photos
    }
    state "Found-item availability" as Item {
        [*] --> AWAITING_STORAGE
        AWAITING_STORAGE --> AVAILABLE
        AVAILABLE --> AWAITING_STORAGE
        AVAILABLE --> RESERVED_FOR_COLLECTION
        RESERVED_FOR_COLLECTION --> RETURNED
    }
    state "Claim" as Claim {
        [*] --> PENDING
        PENDING --> UNDER_REVIEW
        UNDER_REVIEW --> ADDITIONAL_INFO_REQUESTED
        ADDITIONAL_INFO_REQUESTED --> PENDING
        PENDING --> APPROVED
        UNDER_REVIEW --> APPROVED
        PENDING --> REJECTED
        UNDER_REVIEW --> REJECTED
        ADDITIONAL_INFO_REQUESTED --> APPROVED
        ADDITIONAL_INFO_REQUESTED --> REJECTED
        PENDING --> CANCELLED
        ADDITIONAL_INFO_REQUESTED --> CANCELLED
    }
    state "Handover" as Handover {
        [*] --> SCHEDULED
        SCHEDULED --> CANCELLED : cancel
        SCHEDULED --> COMPLETED : complete
    }
```

Report publication, item availability, claim review, custody, and handover are separate. Approval
reserves but does not return; only completed handover sets `RETURNED`. A cancelled handover row is
terminal: rescheduling creates a new `handover_records` row in `SCHEDULED` state, while the previous
cancelled attempt remains stored as `CANCELLED`.

### 3.3 Claim declaration, custody, publishing, and availability flows

**Activity: report publishing with validation.** The moderation drawer loads the review context
(report, uploaded photos, reporter, private identifiers, matching, custody and checks). Saving
`PUBLISHED` calls the same validator server-side; blocking issues return `409 REPORT_INCOMPLETE`.

```mermaid
flowchart TD
    Start([Administrator opens report review]) --> Load[Load review context with photos and custody]
    Load --> Checks[Evaluate publish checks]
    Checks --> Blockers{Any blocker?}
    Blockers -->|Yes: missing text/category/date/location or incomplete found custody| Hold[Show blockers; disable Publish; allow reject, review, or custody fix]
    Blockers -->|No| Warn{Photo missing or item awaiting storage?}
    Warn -->|Yes| ShowWarn[Show warning; Publish remains allowed]
    Warn -->|No| Decide[Select Publish or Reject and add reason]
    ShowWarn --> Decide
    Hold --> Custody[Record custody event / deposit if needed]
    Custody --> Load
    Decide --> Server{Server re-checks blockers for PUBLISHED?}
    Server -->|Blocked| Reject409[409 REPORT_INCOMPLETE; status unchanged]
    Server -->|Allowed or other target| History[Update publication status, history and audit; notify reporter]
    History --> Done([Queue refreshed])
```

**Activity / state: availability versus physical custody.** Availability and custody are separate
state machines; a custody move never changes availability, reserves, or returns an item.

```mermaid
flowchart LR
    subgraph Availability["Found-item availability (found_report_details)"]
      AS[Awaiting storage] -->|"first deposit event with complete custody details"| AV[Available]
      AV -->|"manual re-check with reason, no active claim"| AS
      AV -->|"claim approved"| RC[Reserved for handover]
      RC -->|"handover completed"| RT[Returned]
    end
    subgraph Custody["Physical custody (append-only custody_events)"]
      C1[Reported / held by finder] -->|"deposit at office"| C2[Stored at office location + custodian]
      C2 -->|"transfer to room or custodian (also allowed while pending/reserved)"| C3[New location + custodian, previous state recorded]
      C3 -->|"handover completed: COLLECTED"| C4[Released to claimant]
    end
    Custody -. "does not modify report details or availability" .-> Availability
```

**Sequence: claim declaration and administrative claim review.**

```mermaid
sequenceDiagram
    actor Claimant
    participant API as Claim API / ClaimService
    participant DB as MySQL
    actor Admin as Staff or Administrator
    Claimant->>API: GET /api/v1/claims/declaration
    API-->>Claimant: version, title, paragraphs, declaration text
    Claimant->>API: POST /api/v1/claims {foundReportId, privateSubmission, declarationAccepted: true, typedSignature}
    API->>API: Validate item is published+AVAILABLE, declaration accepted, signature matches claimant display name
    API->>DB: Insert claims (PENDING) + claim_declarations snapshot (text, version, signature, accepted_at) + history/audit
    API-->>Claimant: ClaimDetailsResponse including declaration
    Admin->>API: GET /api/v1/admin/claims/{id}/context
    API->>DB: Read claim, declaration, report+photos, reporter, claimant, custody/availability, matches, other claims
    API-->>Admin: Complete review context + decision checks
    Admin->>API: PATCH /api/v1/admin/claims/{id}/status {APPROVED, reason}
    API->>DB: Update claim + found item (RESERVED_FOR_COLLECTION) + histories + audit in one transaction
    API-->>Admin: Updated ClaimDetailsResponse
```

**Sequence: custody update while a claim exists and handover completion.**

```mermaid
sequenceDiagram
    actor Admin as Staff or Administrator
    participant CustodyAPI as Safekeeping API
    participant HandoverAPI as Handover API
    participant DB as MySQL
    Admin->>CustodyAPI: POST /admin/found-reports/{id}/safekeeping/events {TRANSFERRED, arrangement, location, custodian, notes, occurredAt}
    CustodyAPI->>DB: Lock found item; read latest custody as previous state
    CustodyAPI->>DB: Append custody_events with previous_* + new values + recorded_by; audit
    Note over CustodyAPI,DB: Report details, claim status and item availability are unchanged
    CustodyAPI-->>Admin: SafekeepingDetailsResponse with current custody and previous-to-new history
    Admin->>HandoverAPI: PATCH /admin/handovers/{id}/complete {completedAt, completionNotes}
    HandoverAPI->>DB: Validate claim APPROVED and item RESERVED; find latest custody
    HandoverAPI->>DB: Complete handover, set item RETURNED, append COLLECTED custody event (previous = latest custody), histories, audit
    HandoverAPI-->>Admin: HandoverDetailsResponse; item state history shows RESERVED -> RETURNED
```

**UML class view of the new and changed domain elements** (records/services in the backend packages;
existing entities such as reports, claims, handovers and users are summarized).

```mermaid
classDiagram
    class ReportService {
      +createLost(reporterId, LostReportRequest) OwnedReportResponse
      +createFound(reporterId, FoundReportRequest) OwnedReportResponse
      +moderate(reportId, moderatorId, ModerationRequest)
    }
    class ReportPublishValidator {
      +evaluate(reportId) ReportPublishEvaluation
    }
    class AdminReviewService {
      +reportContext(reportId) ReportReviewContextResponse
      +claimContext(claimId) ClaimReviewContextResponse
    }
    class ClaimService {
      +currentDeclaration() ClaimDeclarationTemplateResponse
      +submit(claimantId, ClaimSubmissionRequest) ClaimDetailsResponse
      +decide(claimId, reviewerId, ClaimDecisionRequest) ClaimDetailsResponse
    }
    class ClaimDeclarationCatalog {
      +VERSION = "2026-12-v1"
      +current() ClaimDeclarationTemplateResponse
      +text() String
    }
    class SafekeepingService {
      +get(reportId) SafekeepingDetailsResponse
      +recordCustodyEvent(reportId, actorId, CustodyEventRequest) SafekeepingDetailsResponse
      +updateAvailability(reportId, actorId, FoundAvailabilityRequest) SafekeepingDetailsResponse
    }
    class HandoverService {
      +create(adminId, CreateHandoverRequest) HandoverDetailsResponse
      +complete(handoverId, adminId, CompleteHandoverRequest) HandoverDetailsResponse
    }
    class ClaimDeclaration {
      <<record/table claim_declarations>>
      +declarationId: long
      +claimId: long
      +claimantId: long
      +declarationVersion: String
      +declarationText: String
      +typedSignature: String
      +acceptedAt: LocalDateTime
    }
    class CustodyEvent {
      <<record/table custody_events>>
      +custodyEventId: long
      +eventType: String
      +arrangementId: long
      +storageLocationId: Long
      +custodianUserId: Long
      +previousArrangementId: Long
      +previousStorageLocationId: Long
      +previousCustodianUserId: Long
      +recordedBy: long
      +notes: String
      +occurredAt: LocalDateTime
    }
    class ReviewContext {
      <<records review package>>
      +report: OwnedReportResponse
      +reporterOrClaimant: ReviewUserSummary
      +safekeeping: SafekeepingDetailsResponse
      +publishChecksOrDecisionChecks: List~ReportPublishCheck~
      +matches: List~ReviewMatchResponse~
    }
    ClaimService ..> ClaimDeclarationCatalog : reads versioned wording
    ClaimService ..> ClaimDeclaration : stores snapshot on submit
    ClaimDeclaration "1" --> "1" Claim : records acceptance for
    AdminReviewService ..> ReportPublishValidator : evaluates publish readiness
    AdminReviewService ..> ClaimService : loads claim + declaration
    AdminReviewService ..> SafekeepingService : assembles custody context
    ReportService ..> ReportPublishValidator : enforces before PUBLISHED
    SafekeepingService ..> CustodyEvent : appends previous-to-new events
    HandoverService ..> CustodyEvent : appends COLLECTED event
    ReviewContext ..> ClaimDeclaration : includes signed declaration
    ReviewContext ..> CustodyEvent : includes current and full history
```

## 4. Matching design

### 4.1 Algorithm `rules-v3` and factors

Matching compares one eligible lost report with one eligible found report using seven weighted
factors (all weights live in `system_settings`, default values shown):

| Factor | Default weight | Signal |
|---|---|---|
| `IMAGE` | 30 | Content-based similarity between uploaded report photos |
| `CATEGORY` | 15 | Same category (generic `OTHER` is partial evidence) |
| `NAME` | 15 | Normalized title terms (containment-weighted overlap) |
| `DESCRIPTION` | 15 | Normalized public-description terms |
| `CHARACTERISTICS` | 15 | Distinguishing item characteristics (colour, material, condition, handwritten notes, etc.) |
| `DATE` | 5 | Event-time proximity as a supporting signal |
| `LOCATION` | 5 | Same campus location or shared location terms; an explicit unknown location contributes 0 and is explained as `LOCATION_UNKNOWN` |

- Default thresholds are minimum 45 and strong 75, configurable by an administrator; validation
  requires strong to exceed minimum. Only pairs scoring at or above the minimum threshold are
  persisted and notified.
- Text is normalized for case, accents, plurals, common synonyms, and word forms
  (`handwriting`/`handwritten`); title and description use containment-weighted overlap. Conflicting
  title details and conflicting colour characteristics lower the text score. Date proximity and
  location are supporting signals (category/date/location alone cannot reach the threshold). The
  generic `OTHER` category is only partial evidence.
- Every factor produces `contribution_points` plus a human-readable `explanation_code`, for example
  `CATEGORY_SAME`, `NAME_CLOSE`, `IMAGE_SIMILAR`, `IMAGE_NOT_PROVIDED`,
  `IMAGE_DUPLICATE_UPLOAD`, `CHARACTERISTICS_CONFLICT`, `DATE_WITHIN_3_DAYS`, `LOCATION_SAME`, or
  `LOCATION_UNKNOWN`. Unknown locations are never treated as a place and do not change any other
  factor; known-location reports keep the same-location and shared-term scoring.

### 4.2 Content-based photo comparison

- Only `item_images` rows with `image_origin = 'USER_UPLOAD'` are read for matching. Default
  placeholder illustrations are derived from category/title at read time, are never stored, and
  `DEFAULT` rows never earn image points.
- Each usable uploaded photo is decoded and sampled to a 64×64 working image. Similarity combines
  five weighted components: structure/shape-grid 0.15, HOG-style shape/direction 0.35, colour 0.25,
  edge-distribution 0.20, and dHash 0.05. The comparison searches rotations of ±10°, ±20°, and ±30°
  and grid shifts of ±2; the best-matching pair across both reports' photos is used.
- If either report has no usable photo, `IMAGE` contributes 0 and the image weight is redistributed
  proportionally over the other factors (score is computed over the non-image weight total instead
  of the full total), with explanation `IMAGE_NOT_PROVIDED`. A text-only match can therefore still
  reach the full scale.
- If two reports carry byte-identical files (same SHA-256), that photo-pair similarity is capped at
  0.50 and explained as `IMAGE_DUPLICATE_UPLOAD`, so copying the same upload onto both reports is
  not treated as independent visual evidence.
- Decode safety limits of 36,000,000 pixels and 12,000 px per side are checked from the image header
  before decoding. The extracted-feature cache is a bounded access-ordered LRU map (default 512
  entries, `app.matching.image-cache-size`); files that fail to read or decode are not cached, so a
  transient failure is retried on the next comparison.

### 4.3 Eligibility, snapshots, and explainability

- Eligibility requires published, non-expired reports with compatible kind/availability and
  different reporters. Moderation and ownership locks keep states consistent: found reports with
  active claims or reserved/returned items cannot be archived/expired, and recovered lost reports
  cannot be edited or withdrawn.
- Every persisted suggestion is an immutable snapshot with a unique SHA-256 source fingerprint of
  the public report fields, uploaded-photo metadata, and the scoring/weight signature; per-factor
  contributions and explanations are stored in `match_factors`. Unique
  `(lost_report_id, found_report_id, algorithm_version, source_fingerprint)` allows a fresh snapshot
  after edits while preserving history.
- `current_pair_key` (unique) guarantees at most one current snapshot per lost/found pair and
  algorithm version; older snapshots stay stored with `current_snapshot = FALSE`.
- Strength (`POTENTIAL`/`STRONG`, derived from thresholds) is distinct from review
  (`PENDING`/`CONFIRMED`/`DISMISSED`, stored on the snapshot and in `match_review_history`).
- Confirmation notifies both owners but never changes claims, custody, or item state. Matches are
  advisory suggestions, not proof of ownership.

### 4.4 Asynchronous recomputation and settings reconciliation

- After a report, photo, moderation, recovery, claim, or handover transaction commits, recomputation
  is scheduled for the affected report on a bounded asynchronous worker: default one daemon thread
  (`matching-recompute`), queue capacity 1000, and work runs in a `REQUIRES_NEW` `READ_COMMITTED`
  transaction so concurrently published reports converge regardless of commit order.
- Failed runs are retried up to 3 attempts with a 1.5 s retry delay; exhausted or rejected work is
  kept in a repair set, and a periodic repair task runs every 5 minutes.
- A stored configuration signature (algorithm version + weights + thresholds) is checked on
  matching reads/writes. Threshold changes trigger reconciliation, and `PUT
  /api/v1/admin/matching/settings` also reconciles immediately: lowering the minimum shows newly
  eligible pairs and raising it retires pairs below the minimum. Factor weights are read-only in the
  API/UI; operator-side changes in `system_settings` change the configuration signature and produce
  fresh snapshots on reconciliation. Startup reconciliation runs when the stored version/signature differs
  (`matching.reconciled_version` / `matching.applied_configuration`), and administrators can call
  the reconcile endpoint on demand.
- Match list/detail and admin list use batched queries (suggestions, reports, factors, dismissals)
  rather than per-row lookups; stale or below-minimum rows are excluded from reads.

## 5. API design summary

97 REST endpoint mappings under `/api/v1` across 20 controllers, plus `GET /healthz` and SPA shell
forwarding (`SpaForwardController` in the `web` package) and the STOMP endpoint. Full
request/response details are in `docs/api/API_REFERENCE.md`; the complete route list is in `README.md`
and the tracker. Representative contracts:

| Method | Path | Auth | Purpose |
|---|---|---|---|
| GET | `/api/v1/items` | Public | Combined search/filter/pagination |
| GET | `/api/v1/items/{id}` | Public | Public item facts, photo metadata, placeholder origin |
| GET | `/api/v1/items/{id}/images/{imageId}` | Public/owner/staff | Serve a report image |
| POST | `/api/v1/reports/lost` | User + CSRF | Create lost notice |
| POST | `/api/v1/reports/found` | User + CSRF | Create found notice/custody arrangement |
| POST | `/api/v1/reports/{id}/images` | Owner + CSRF | Upload report photo (max 5, 5 MiB each) |
| DELETE | `/api/v1/reports/{id}/images/{imageId}` | Owner + CSRF | Remove a report photo |
| POST | `/api/v1/reports/{id}/recovery` | Owner + CSRF | Mark lost report recovered |
| PATCH | `/api/v1/admin/reports/{id}/moderation` | Staff/Admin + CSRF | Reasoned publication transition |
| GET | `/api/v1/matches` | User | Own current suggestions (batched) |
| GET | `/api/v1/matches/{id}` | User | Own suggestion with factor explanations |
| POST | `/api/v1/matches/{id}/dismiss` | User + CSRF | Private dismissal for one user |
| PATCH | `/api/v1/admin/matches/{id}/review` | Staff/Admin + CSRF | Confirm/dismiss current suggestion |
| GET | `/api/v1/admin/matching/settings` | Admin | Thresholds, weights, algorithm version |
| PUT | `/api/v1/admin/matching/settings` | Admin + CSRF | Update thresholds; reconciles immediately |
| POST | `/api/v1/admin/matching/settings/reconcile` | Admin + CSRF | Recompute eligible snapshots |
| GET | `/api/v1/claims/declaration` | User | Current versioned claimant declaration text |
| POST | `/api/v1/claims` | User + CSRF | Private ownership claim with accepted declaration + typed signature |
| POST | `/api/v1/claims/{id}/evidence` | Claimant + CSRF | Upload private evidence (max 5 files) |
| GET | `/api/v1/claims/{id}/evidence/{evidenceId}` | Claimant/Admin | Authorised `no-store` evidence download |
| PATCH | `/api/v1/admin/claims/{id}/status` | Staff/Admin + CSRF | Reasoned claim decision |
| GET | `/api/v1/admin/claims/{id}/context` | Staff/Admin | Complete review context (report, photos, people, declaration, custody, matches, checks) |
| GET | `/api/v1/admin/reports/{id}/review-context` | Staff/Admin | Complete moderation report context with photos, history, claims, matches and publish blockers |
| GET | `/api/v1/admin/found-reports/{id}/safekeeping` | Staff/Admin | Current custody, previous-to-new custody history, availability state/history |
| POST | `/api/v1/admin/found-reports/{id}/safekeeping/events` | Staff/Admin + CSRF | Record a custody deposit or transfer (including during an active claim) |
| PATCH | `/api/v1/admin/found-reports/{id}/safekeeping/availability` | Staff/Admin + CSRF | Reasoned Awaiting storage/Available change when no claim blocks it |
| POST | `/api/v1/admin/handovers` | Staff/Admin + CSRF | Schedule collection |
| PATCH | `/api/v1/admin/handovers/{id}/complete` | Staff/Admin + CSRF | Confirm physical return (not claimant/report owner) |
| GET | `/api/v1/notifications` | User | Private inbox |
| GET | `/api/v1/admin/analytics/overview` | Admin | Operational totals (1 of 7 analytics endpoints) |
| GET | `/api/v1/admin/audit-logs` | Admin | Filterable audit timeline |
| GET | `/healthz` | Public | Container liveness probe |
| STOMP | `/api/v1/ws` | JWT handshake | Live `/user/queue/notifications` |

Matching settings (thresholds, weights, algorithm version, reconcile) are exposed by the
administrator-only `/api/v1/admin/matching/settings` API; the SPA Admin Matches screen is the
review queue for current suggestions. Error format: `{ timestamp, status, code, message }`; no
stack traces or confidential content.

## 6. Security and privacy design

- BCrypt(12) password hashes; JWT HS256 signed with a ≥32-byte Base64 secret; 15-minute default
  lifetime; issuer, timestamp, revocation, active-account and `auth_version` validation. Every token
  carries `ver` = `users.auth_version`; each decode checks that the account is `ACTIVE` and the
  version matches, so suspension, reactivation and STAFF grant/revoke invalidate existing tokens
  immediately (`401`) instead of waiting for the TTL. A `401` clears the stale `LF_ACCESS` cookie,
  and the public auth entry points ignore stale cookies/tokens so signing in again works.
- Browser JWT in HttpOnly cookie `LF_ACCESS` scoped to `/api/v1`, `SameSite=Strict`, `Secure` when
  `COOKIE_SECURE=true`; the resolver also accepts an explicit `Authorization: Bearer` header for
  tools/tests. Sign-out stores only the JWT `jti` and expiry in `revoked_tokens`.
- CSRF: root-scoped `XSRF-TOKEN` cookie read by Axios and mirrored in `X-XSRF-TOKEN`. Spring
  Security's `CsrfFilter` enforces the token, and `CookieCsrfGuardFilter` runs before it to enforce
  cookie == header on unsafe requests without an explicit `Authorization` header. This closes the
  Spring Security 7 OAuth2 resource-server default that exempted any request its bearer resolver
  could authenticate, including our cookie JWT.
- CORS restricted to the single configured origin (`FRONTEND_ORIGIN`) with the CSRF header allowed;
  stateless sessions; no form login or HTTP Basic. Production serves SPA and API from one origin.
- RBAC: `USER`, `STAFF`, `ADMIN`. General `/api/v1/admin/**` workflow routes require `STAFF` or
  `ADMIN`; accounts, categories, locations, storage locations, analytics, audit, matching settings,
  and safekeeping settings require `ADMIN`. Claim review blocks claimant/report owner; handover
  actions block claimant/report owner; foreign resources are hidden with 404.
- One-time admin bootstrap requires `X-Admin-Bootstrap-Secret` plus a CSRF-protected request and
  cannot be replayed.
- Public responses exclude private identifiers, claim text, evidence, reviewer notes, and reporter
  university identity.
- Uploads: report photos are validated PNG/JPEG/WebP, max 5 MiB each, max 5 per report, stored
  outside MySQL under opaque 32-hex keys while the report row is locked (safe against concurrent
  uploads); claim evidence is validated PNG/JPEG/PDF, max 5 files, max 5 MiB each, stored in a
  separate private directory. Filenames and client media types are not trusted; hashes are stored;
  evidence downloads are authorised and marked `no-store`. Image decoding for matching enforces
  36,000,000-pixel and 12,000-px-per-side header limits.
- Notification access is per recipient; the WebSocket handshake validates the same JWT cookie or
  bearer token. Audit summaries are generic and never include confidential evidence.

## 7. Notification design

1. Domain service writes the notification in the same transaction as the workflow change. New
   claim submissions notify every active `STAFF` and `ADMIN` account with dedupe key
   `claim-review:{claimId}`; report-lifecycle events include `REPORT_MODERATED`, `REPORT_EXPIRING`
   and `REPORT_ARCHIVED`.
2. The repository inserts with a logical per-recipient `dedupe_key`; a database unique constraint on
   `(recipient_id, dedupe_key)` and an idempotent lookup return the existing row on replay, so only
   the first insert pushes or creates a notification record.
3. `NotificationPushService` registers an `afterCommit` callback for newly created rows only.
4. After commit, `SimpMessagingTemplate.convertAndSendToUser(userId, "/queue/notifications", payload)`.
5. The SPA receives the JSON frame over STOMP `/api/v1/ws`, increments the unread badge, shows a
   toast, and dispatches a page event; the notifications page refreshes from REST.
6. If the socket is down, 60-second polling and normal inbox requests remain authoritative.
7. Notification links deep-link to the exact related suggestion (`/me/matches?suggestion=ID`), claim
   (`/me/claims?claim=ID` or `/admin/claims?claim=ID` for review alerts), owned report
   (`/me/reports?report=ID`), or public found notice (`/items/ID`) for handover alerts.

The WebSocket endpoint `/api/v1/ws` is authenticated by the JWT cookie or bearer handshake; user
destinations use the numeric user ID as the STOMP principal.

## 8. Analytics and audit design

- Analytics are seven read-only SQL aggregate endpoints over operational tables; no separate
  warehouse or authoritative client-side totals.
- Endpoints: overview, reports by category, reports by location, reports by status, claims by
  status, handovers by outcome, and a continuous UTC activity series (7–90 days, default 30).
- Activity fills missing dates with zeroes so charts do not imply gaps.
- The SPA renders charts with Chart.js, accessible labels, readable empty states when data is
  absent, and a `<details>` data table for every chart.
- Audit is append-only, admin-only, and filterable by action, resource type/id, actor, and inclusive
  dates; actor display names are joined for readability. Reference-data mutations (categories,
  campus locations, storage locations) write `CATEGORY_*`, `CAMPUS_LOCATION_*` and
  `STORAGE_LOCATION_*` audit rows with the acting administrator; automatic expiry archive writes
  `REPORT_ARCHIVED_AUTOMATICALLY` with a null system actor.

## 9. Frontend design

### 9.1 Routes

The router has 24 entries: 22 view routes (including the catch-all 404) plus two redirects, with
per-route auth/staff/admin guards and a bootstrap guard:

| Area | Routes |
|---|---|
| Public | `/`, `/items/:id`, `/login`, `/register`, catch-all 404 |
| Reports | `/reports/new`, `/reports/:id/edit`, `/me/reports` |
| User desk | `/me` (redirect to reports), `/me/matches`, `/me/claims`, `/me/handovers`, `/me/notifications`, `/me/profile` |
| Admin / staff | `/admin` (redirect to moderation), `/admin/analytics`, `/admin/moderation`, `/admin/claims`, `/admin/matches`, `/admin/handovers`, `/admin/safekeeping`, `/admin/accounts`, `/admin/reference` (“Locations and data”), `/admin/audit` |

Staff are routed to the operational workflow screens; analytics, accounts, locations and data, and
audit are admin-only in both navigation and route guards (backend authorization remains
authoritative).

### 9.2 Wireframes (textual)

All wireframes below are low-fidelity layout sketches in text code blocks; the implemented screens
use the 2026 editorial palette, rounded panels, local photography, and accessible drawer dialogs.

**WF-01 Public home / browse**

```text
+------------------------------------------------------------------+
| FD The Found Desk   Browse   My desk   [bell] [+Report]  Sign out |
+------------------------------------------------------------------+
| CAMPUS LOST & FOUND, ALL IN ONE PLACE                             |
| Lost it?  Let's get it back.        +--------------------------+ |
| One place to report, post, and      | photo collage / sticker  | |
| get it back.                        | labels                   | |
| [Search wallet, keys, a place...]   +--------------------------+ |
| [I lost something] [I found something]                            |
| Private claims · Matches with reasons · Recorded handovers        |
+------------------------------------------------------------------+
| HOW IT WORKS: 01 post facts · 02 review matches · 03 collect     |
| RECENTLY REPORTED.                      [All | Lost | Found]      |
| Keyword [........] Category [All] Location [Any] Date [..] [Sort] |
| GET    LOST   Blue wallet        GET    FOUND  Silver keys       |
| [photo] Date/place               [photo] Date/place               |
| +------------+ +------------+ +------------+                      |
| | card       | | card       | | card       |   < 1 2 3 >          |
+------------------------------------------------------------------+
| live stats · category photography · public/private · returned     |
+------------------------------------------------------------------+
```

**WF-02 Item detail and private claim**

```text
+------------------------------------------------------------------+
| <- Back to the public board                                      |
| +-----------------------------------+  +-----------------------+  |
| | [photo gallery or placeholder]    |  | FOUND · AVAILABLE     |  |
| | uploaded image / illustrative     |  | Blue leather wallet   |  |
| | default placeholder              |  | public facts:         |  |
| | FOUND · Notice no. 429            |  | category, date/place  |  |
| +-----------------------------------+  | status, valuable hint |  |
|                                        +-----------------------+  |
| Make a private claim                   | Photos are illustrative|  |
| Private submission [20-4,000 chars]    | unless uploaded        |  |
| Evidence files [choose up to 5]        | posted by reporter     |  |
| [Submit claim]  only you + staff see   +-----------------------+  |
|                                        | Post a found report    |  |
+------------------------------------------------------------------+
```

**WF-03 Report create / edit with photo manager**

```text
+------------------------------------------------------------------+
| Report a lost item            [I lost something | I found ... ]  |
| progress: 1 Public facts > 2 Photos > 3 Where it is > 4 Private  |
| +-----------------------------------------+ +------------------+ |
| | 01 PUBLIC DETAILS                       | | BEFORE SUBMIT    | |
| | Title [..............................]  | | checklist        | |
| | Description [........................]  | | moderation note  | |
| | Category [..] Date/time [..] Location   | | [Submit notice]  | |
| +-----------------------------------------+ +------------------+ |
| | 02 PHOTOS (optional)                    |                      | |
| | [ + Add photo ]   [preview] [Replace] [x]|  up to 5 JPEG/PNG/  | |
| | [preview] [Replace] [x]                 |  WebP, 5 MiB each    | |
| +-----------------------------------------+                      | |
| | 03 WHERE THE ITEM IS NOW (found only)   |                      | |
| | Arrangement [Finder-held] Location [..] |                      | |
| | 04 PRIVATE IDENTIFIERS (never public)   |                      | |
| +-----------------------------------------+                      | |
+------------------------------------------------------------------+
```

**WF-04 My desk — matches (and claims/handovers tabs)**

```text
+------------------------------------------------------------------+
| MY DESK  Possible matches        (My reports: welcome + stats)   |
| [My reports][Matches][Claims][Handovers][Notifications][Profile] |
| Strength [Any | Potential | Strong]            possible matches  |
| +--------------------------------------------------------------+ |
| | STRONG · review PENDING · score 82.50                        | |
| | LOST Blue wallet  <->  FOUND Blue leather wallet             | |
| | [photo]  matched 12 Dec   [View breakdown]                   | |
| | factor chips: IMAGE 24.1 · CATEGORY 15 · NAME 11.3 ...       | |
| +--------------------------------------------------------------+ |
| Drawer (role=dialog aria-modal, Esc closes, focus trap)          |
|   other public report preview, score, 7 factor bars/reasons,     |
|   [Dismiss suggestion] (private to me)                           |
+------------------------------------------------------------------+
```

**WF-05 Admin workspace — moderation and matches**

```text
+------------------------------------------------------------------+
| ADMIN WORKSPACE   [dark navy header panel]                       |
| [Analytics][Moderation][Claims][Matches][Handovers][Safekeeping] |
| [Accounts][Locations and data][Audit]   (staff: workflow tabs)   |
| Moderation: Queue [Submitted] Type [All]           2 notices     |
| +--------------------------------------------------------------+ |
| | LOST  Notice 428  Submitted  Blue wallet...        [Review]  | |
| +--------------------------------------------------------------+ |
| Matches: Review status [Needs review] Strength [All]  12 rows    |
| +--------------------------------------------------------------+ |
| | STRONG  PENDING  score 84.20  LOST Blue wallet <-> FOUND ... | |
| | actions: [Review]                                            | |
| +--------------------------------------------------------------+ |
| Drawer: public previews, per-factor breakdown incl. IMAGE       |
|   explanation and review history, decision + reason [Apply]      |
+------------------------------------------------------------------+
```

**WF-06 Admin analytics**

```text
+------------------------------------------------------------------+
| ADMIN WORKSPACE  Analytics         Period [7 | 30 | 60 | 90 days] |
| [Analytics][Moderation][Claims][Matches][Handovers][Safekeeping] |
| [Accounts][Locations and data][Audit]                             |
| [metric cards: Accounts · Published reports · Open claims        |
|  Scheduled/Completed handovers · Found items returned ·          |
|  Lost item recovery rate · Average recovery days]                |
| +-----------------------------+ +------------------------------+  |
| | Desk activity (line/bar)    | | Reports by category (bars)   |  |
| | empty state when no data    | | [details: data table]        |  |
| +-----------------------------+ +------------------------------+  |
| +-----------------------------+ +------------------------------+  |
| | Reports by location         | | Claims by status (doughnut)  |  |
| +-----------------------------+ +------------------------------+  |
| +-----------------------------+ +------------------------------+  |
| | Handovers by outcome        | | Reports by status            |  |
| +-----------------------------+ +------------------------------+  |
+------------------------------------------------------------------+
```

**UI flow notes**

1. Discovery to submission: Guest browses `/` → opens `/items/:id` → signs in or registers → uses
   “I lost/found something” to open `/reports/new` with optional photos → after submit the notice
   waits in moderation and the owner tracks it under `/me/reports`.
2. Recovery loop: an owner reviews a suggestion in `/me/matches` (drawer shows the 7-factor
   breakdown) → claimant opens the found item and submits a private claim with evidence in the
   detail drawer → staff review in `/admin/claims` → staff schedule in `/admin/handovers` → a
   different staff member or administrator completes the handover; notifications deep-link to each
   record.

### 9.3 UI states

- Loading: skeleton/spinner blocks; disabled submit buttons; progress rail on report forms.
- Empty: contextual explanation and next action (`EmptyState`), plus chart empty messages.
- Error: inline notice with API message; forms preserve input; auth store clears session on 401
  and routes to login.
- Success: confirmation panel or toast; notification badge updates live; drawer timelines refresh.
- Charts: Chart.js canvas with role/label, empty state when no data, and a `<details>` data table.
- Accessibility: drawer dialogs use `role="dialog"`, `aria-modal`, Escape, and a focus trap;
  labelled controls, visible focus, status announcements, reduced-motion support.
- Responsive: breakpoints at 1180/1080/960/720/420 px; 3-column item grid → 2 → 1; stacked forms;
  horizontally scrollable tabs and admin tables with a swipe hint; drawer becomes a bottom sheet
  under 720 px.
- Date/time: untouched values round-trip through `utcToLocalInput` / `localInputToUtc` to preserve
  the exact UTC instant.
- Report forms offer an explicit "I don't know the location" checkbox that clears and disables the campus location and description fields; public cards show "Location not known".
- Claim forms show the versioned declaration, acceptance checkbox and typed-signature field; My claims, Admin claim review and Admin handovers display the accepted declaration snapshot, signature and timestamp.
- Admin claim, moderation and handover drawers show uploaded report photos inline (and private evidence image previews on claims), the complete report/reporter/claimant context, matching information, and the shared custody panel with previous-to-new custody history and plain-language availability/blocker explanations.

## 10. Deployment design

```mermaid
flowchart LR
  User["Browser"] -->|"HTTPS"| Caddy["Caddy 2.10 reverse proxy and TLS<br/>optional https profile · deploy/Caddyfile"]
  Caddy -->|"proxies all routes"| App["Single app image<br/>Spring Boot serves built SPA + /api/v1 + /api/v1/ws + /healthz"]
  App --> DB[("MySQL 8.4 container<br/>mysql_data volume")]
  App --> Images[("report_images volume<br/>/data/report-images")]
  App --> Evidence[("private_evidence volume<br/>/data/private-evidence")]
  DevVite["Local Vite dev server :5173"] -->|"/api and WebSocket proxy"| DevApi["Local Spring Boot API :8080"]
  DevApi --> DevDb[("MySQL 8.4 from compose.yaml")]
```

- Root `Dockerfile` builds the Vue SPA with Vite, builds the Spring Boot jar with migrations bundled
  from `database/migrations`, and copies the SPA build into `/app/static` of one non-root JRE 21
  image. The same process serves the SPA shell, `/api/v1`, `/api/v1/ws`, and `/healthz`, so cookies,
  CSRF, and WebSocket share one origin. Default ports come from `PORT` (8080 locally).
- `compose.prod.yaml` runs MySQL 8.4 with a healthcheck, the app container, and an optional Caddy
  2.10 HTTPS profile (`deploy/Caddyfile`, ports 80/443). Named volumes persist MySQL data
  (`mysql_data`), report images (`report_images`), private evidence (`private_evidence`), and Caddy
  state. `.env.production.example` is the environment template; the app port is bound to loopback
  for host-level checks.
- Local development uses `compose.yaml` for MySQL and the API plus the Vite dev server on port 5173
  proxying `/api` (WebSocket enabled) to the API; the SPA never needs an API base URL.
- The single-origin deployment is locally verified: fresh migrations, SPA route forwarding,
  `/healthz`, authentication, CSRF enforcement, uploads, and restart persistence.
- Public cloud deployment on Railway is verified (22 December 2026 at
  https://app-production-5fd7a090.up.railway.app): one `app` service (SPA + API on the same origin),
  a separate private Railway MySQL service, and a volume mounted at `/data`. The entrypoint
  `docker-entrypoint.sh` prepares the root-owned volume directories and drops privileges to the
  non-root user `app`. TLS terminates at Railway's edge (valid Let's Encrypt certificate, HSTS);
  `COOKIE_SECURE=true`, fresh per-install `JWT_SECRET` and `BOOTSTRAP_ADMIN_SECRET`,
  `FRONTEND_ORIGIN`/`JWT_ISSUER` match the public HTTPS origin, and the bootstrap secret was cleared
  after the first administrator (`503 ADMIN_BOOTSTRAP_DISABLED`). Report images and private evidence
  are persistent filesystem volumes; private object storage is not integrated. Details:
  `docs/testing/evidence/railway-cloud-verification.md`.

## 11. Traceability and trade-offs

- Every mandatory teacher concern is traced in `docs/PROJECT_TRACKER.md`.
- Trade-off: JDBC + explicit SQL instead of JPA gives precise locking/unique-key control and keeps the
  course schema visible.
- Trade-off: simple in-memory STOMP broker is sufficient for one API instance; horizontal scaling
  would need a broker relay or sticky sessions.
- Trade-off: the bounded in-process matching worker avoids request-latency and connection-pool
  bursts at the cost of eventual consistency; retries, periodic repair, startup reconcile, and
  settings-signature checks make convergence reliable for a single instance.
- Trade-off: local filesystem report-image and evidence stores are packaged as persistent Docker
  volumes; production-grade private object storage is not yet integrated.
- Known gaps: restoring/reopening archived reports, an expiry-settings UI, matching-weight editing
  (weights are read-only; thresholds are configurable), automated `revoked_tokens` cleanup,
  `staff_storage_locations` enforcement, private object storage integration, and browser-driven
  automated E2E suites; the public Railway deployment runs on a Trial workspace with a
  Railway-provided `*.up.railway.app` domain and a single app instance. The last cloud verification
  (`d25e245`, schema V16) predates the local V17/audit/Phase 3 improvements, which are not yet
  cloud-verified on Railway. The API also exposes a
  generated OpenAPI 3.1 document (`/v3/api-docs`) and Swagger UI (`/swagger-ui/index.html`).
