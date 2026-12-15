# Design Report

## University Lost and Found Management System — The Found Desk

| Item | Value |
|---|---|
| Version | 1.0 |
| Date | 2026-12-11 |
| Related SRS | `docs/SRS/SRS.md` |
| Data/DFD proposal | `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md` |
| API reference | `docs/api/API_REFERENCE.md` |
| Implementation | `frontend/`, `backend/`, `database/` |

## 1. Design goals

1. Keep public discovery, private ownership evidence, moderation, custody, and physical collection
   as separate concerns.
2. Make every workflow state transition explainable and auditable.
3. Enforce invariants in MySQL as well as in application code.
4. Present a calm, privacy-minded campus desk rather than a generic admin dashboard.
5. Keep the deliverable operable on a student laptop with Docker Compose.

## 2. Three-tier architecture

```mermaid
flowchart LR
  subgraph Browser["Presentation tier"]
    SPA["Vue 3 + TypeScript SPA<br/>The Found Desk"]
    WS["STOMP client<br/>/user/queue/notifications"]
  end

  subgraph API["Application tier — Spring Boot 4 / Java 21"]
    Security["Security filter chain<br/>JWT cookie · CSRF · roles · CORS"]
    REST["REST controllers<br/>/api/v1"]
    Services["Domain services<br/>reports · matching · claims<br/>safekeeping · handovers · notifications"]
    Analytics["Analytics & audit<br/>read-only queries"]
    Broker["Simple STOMP broker<br/>/api/v1/ws"]
    Files["Private evidence storage<br/>local development provider"]
  end

  subgraph Data["Data tier"]
    MySQL[("MySQL 8.4 / InnoDB<br/>Flyway V1-V10")]
  end

  SPA -->|"JSON + HttpOnly JWT cookie<br/>X-XSRF-TOKEN"| Security
  WS -->|"JWT handshake"| Broker
  Security --> REST
  REST --> Services
  REST --> Analytics
  Services --> MySQL
  Analytics --> MySQL
  Services --> Files
  Services -->|"after commit"| Broker
  Broker -->|"user destination"| WS
```

### 2.1 Presentation tier

- Vue 3 Composition API, TypeScript, Vite, Vue Router, Pinia, Axios, Chart.js, Lucide icons.
- Domain-oriented views under `frontend/src/views`; shared layout/components; typed API models in
  `frontend/src/types/api.ts`.
- Auth store boots CSRF and the current user; router guards enforce authentication/admin access.
- REST remains authoritative; the STOMP client adds live updates and reconnects while polling stays
  available as fallback.
- Visual system: warm paper, forest ink, amber accent, editorial serif display, restrained motion,
  responsive grids, reduced-motion support.

### 2.2 Application tier

| Module | Responsibility |
|---|---|
| `auth`, `security` | Registration/login/logout, BCrypt, JWT cookies, CSRF, revocation, roles, bootstrap, profile |
| `reports` | Public search/detail, owner CRUD/withdrawal/recovery, moderation, reference data |
| `matches` | Rule-based scoring, snapshot fingerprints, thresholds, user dismissals, admin review |
| `claims` | Private submissions, evidence storage/download, status transitions, claimant responses |
| `safekeeping` | Custody events, current custody projection, availability transitions |
| `handovers` | Scheduling, cancellation, completion, conflict-of-interest checks, custody/item state |
| `notifications` | Persistence, REST inbox, unread counts, after-commit STOMP push |
| `analytics` | Read-only SQL aggregates for overview/breakdowns/activity |
| `audit` | Filterable admin timeline over `audit_logs` |

Controllers validate transport concerns; services own transaction boundaries, state machines,
permissions, and audit writes; repositories use `JdbcTemplate` with explicit SQL.

### 2.3 Data tier

MySQL 8.4/InnoDB, UTC connection semantics. Flyway migrations are the schema source of truth.
`database/schema.sql` and `seed.sql` are generated snapshots for the course deliverable. Private
evidence bytes live outside MySQL and the public web root; the database stores opaque keys and
validated metadata.

## 3. Relational model

Fresh V1-V10 schema: **32 application tables**, with V9 adding university affiliation and
verification, campus-location verification metadata, the valuable-item flag, and staff storage
assignments, and V10 adding notification dedupe keys, one-current-snapshot uniqueness, the
characteristics matching factor, calibrated weights, and the reconciliation setting.

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : grants
    USERS ||--o{ ITEM_REPORTS : reports
    CATEGORIES ||--o{ ITEM_REPORTS : classifies
    CAMPUS_LOCATIONS ||--o{ ITEM_REPORTS : located_at
    ITEM_REPORTS ||--o| LOST_REPORT_DETAILS : lost_details
    ITEM_REPORTS ||--o| FOUND_REPORT_DETAILS : found_details
    ITEM_REPORTS ||--o{ REPORT_STATUS_HISTORY : publication_history
    FOUND_REPORT_DETAILS ||--o{ ITEM_STATE_HISTORY : availability_history
    ITEM_REPORTS ||--o{ MATCH_SUGGESTIONS : lost_side
    ITEM_REPORTS ||--o{ MATCH_SUGGESTIONS : found_side
    MATCH_SUGGESTIONS ||--o{ MATCH_FACTORS : explains
    MATCH_SUGGESTIONS ||--o{ MATCH_DISMISSALS : hidden_by
    MATCH_SUGGESTIONS ||--o{ MATCH_REVIEW_HISTORY : reviewed
    FOUND_REPORT_DETAILS ||--o{ CLAIMS : receives
    CLAIMS ||--o{ CLAIM_STATUS_HISTORY : status_history
    CLAIMS ||--o{ CLAIM_EVIDENCE : evidence
    CLAIMS ||--o{ CLAIMANT_RESPONSES : responses
    CLAIMS o|--o{ HANDOVER_RECORDS : authorizes
    HANDOVER_RECORDS ||--o{ HANDOVER_STATUS_HISTORY : history
    FOUND_REPORT_DETAILS ||--o{ CUSTODY_EVENTS : custody
    STORAGE_ARRANGEMENTS ||--o{ CUSTODY_EVENTS : arrangement
    STORAGE_LOCATIONS ||--o{ CUSTODY_EVENTS : location
    USERS ||--o{ NOTIFICATIONS : receives
    USERS ||--o{ AUDIT_LOGS : acts
    USERS ||--o{ REVOKED_TOKENS : revokes
    USERS ||--o{ SYSTEM_SETTINGS : updates
    USERS ||--o{ ADMIN_BOOTSTRAP_STATE : completes
```

### 3.1 Integrity choices

- **One active claim per claimant/item:** generated nullable active key + unique index; rejected and
  cancelled claims free the key.
- **At most one non-cancelled handover per item:** generated key populated for `SCHEDULED`/`COMPLETED`
  outcomes; cancellation frees it.
- **One completed handover per item:** generated key populated only for `COMPLETED`.
- **Immutable match snapshots:** pair + algorithm version + SHA-256 public-source fingerprint;
  `current_snapshot` marks the active display row.
- **Append-only histories:** report status, item state, lost recovery, custody, claim status,
  claimant responses, match review, handover status, and audit.
- **Exactly one notification resource:** CHECK constraint enforces one of report/claim/suggestion.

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
        PUBLISHED --> EXPIRED
        PUBLISHED --> ARCHIVED
        PUBLISHED --> WITHDRAWN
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
        SCHEDULED --> CANCELLED
        CANCELLED --> SCHEDULED : reschedule
        SCHEDULED --> COMPLETED
    }
```

Report publication, item availability, claim review, custody, and handover are separate. Approval
reserves but does not return; only completed handover sets `RETURNED`.

## 4. Matching design

- Inputs: category agreement (generic `OTHER` is only partial evidence), normalized title overlap
  (containment-weighted), normalized public-description overlap, distinguishing item characteristics
  (colour, material, condition, handwritten notes, etc.), and event-time/location proximity as
  supporting signals only. Text is normalized for case, accents, plurals, common synonyms, and word
  forms (`handwriting`/`handwritten`).
- Weights and thresholds are read from `system_settings`; defaults: category 30, name 20,
  description 20, characteristics 20, date 5, location 5; minimum 45, strong 75.
- Score = weighted factor contributions (0-100) across six factors with human-readable explanations.
  Category/date/location alone cannot reach the threshold, so unrelated `OTHER` items do not match.
  Only scores at or above the minimum threshold are persisted and notified.
- Eligibility requires published, non-expired reports with compatible kind/availability and
  different reporters.
- A source fingerprint of public inputs versions snapshots after edits; V10 enforces one current
  snapshot per pair/algorithm version and retires legacy snapshots. Re-evaluation runs after commit
  in a fresh `READ_COMMITTED` transaction, and legacy snapshots reconcile at startup or via the
  admin-only reconcile endpoint, so publish order/concurrency cannot hide valid matches.
- Strength (`POTENTIAL`/`STRONG`) is distinct from review (`PENDING`/`CONFIRMED`/`DISMISSED`).
- Confirmation notifies both owners but never changes claims, custody, or item state.
- Moderation and ownership locks keep states consistent: found reports with active claims or
  reserved/returned items cannot be archived/expired, and recovered lost reports cannot be edited or
  withdrawn.

## 5. API design summary

80 REST routes under `/api/v1` plus the STOMP endpoint. Full request/response details are in
`docs/api/API_REFERENCE.md`; the complete route list is in `README.md` and the tracker. Representative
contracts:

| Method | Path | Auth | Purpose |
|---|---|---|---|
| GET | `/api/v1/items` | Public | Combined search/filter/pagination |
| GET | `/api/v1/items/{id}` | Public | Public item facts only |
| POST | `/api/v1/reports/lost` | User + CSRF | Create lost notice |
| POST | `/api/v1/reports/found` | User + CSRF | Create found notice/custody arrangement |
| PATCH | `/api/v1/admin/reports/{id}/moderation` | Staff/Admin + CSRF | Reasoned publication transition |
| POST | `/api/v1/claims` | User + CSRF | Private ownership claim |
| PATCH | `/api/v1/admin/claims/{id}/status` | Staff/Admin + CSRF | Reasoned claim decision |
| GET | `/api/v1/matches` | User | Own current suggestions |
| PATCH | `/api/v1/admin/matches/{id}/review` | Staff/Admin + CSRF | Confirm/dismiss suggestion |
| POST | `/api/v1/admin/matching/settings/reconcile` | Admin + CSRF | Recompute eligible snapshots |
| POST | `/api/v1/admin/handovers` | Staff/Admin + CSRF | Schedule collection |
| PATCH | `/api/v1/admin/handovers/{id}/complete` | Staff/Admin + CSRF | Confirm physical return |
| GET | `/api/v1/notifications` | User | Private inbox |
| GET | `/api/v1/admin/analytics/overview` | Admin | Operational totals |
| GET | `/api/v1/admin/audit-logs` | Admin | Filterable audit timeline |
| STOMP | `/api/v1/ws` | JWT handshake | Live `/user/queue/notifications` |

Error format: `{ timestamp, status, code, message }`; no stack traces or confidential content.

## 6. Security and privacy design

- BCrypt(12) password hashes; JWT HS256 signed with ≥32-byte secret; 15-minute default lifetime.
- Browser JWT in HttpOnly, SameSite cookie; sign-out stores the JWT `jti` in `revoked_tokens`.
- CSRF cookie `XSRF-TOKEN` scoped to `/` so the SPA can read it; Axios sends `X-XSRF-TOKEN`.
- CORS restricted to `FRONTEND_ORIGIN`; headers allow the CSRF header only.
- Admin routes protected by role; claim review blocks claimant/report owner; handover actions block
  claimant/report owner; foreign resources are hidden with 404.
- Public responses exclude private identifiers, claim text, evidence, and reviewer notes.
- Evidence content is sniffed/validated; filenames and client media types are not trusted; downloads
  are authorised and marked `no-store`.
- Notification access is per recipient; the WebSocket handshake validates the same JWT.
- Audit summaries are generic and never include confidential evidence.

## 7. Notification design

1. Domain service writes the notification in the same transaction as the workflow change.
2. The repository inserts with a logical per-recipient `dedupe_key`; a database unique constraint on
   `(recipient_id, dedupe_key)` and an idempotent lookup return the existing row on replay, so only
   the first insert pushes or creates a notification record.
3. `NotificationPushService` registers an `afterCommit` callback for newly created rows only.
4. After commit, `SimpMessagingTemplate.convertAndSendToUser(userId, "/queue/notifications", payload)`.
5. The SPA receives the JSON frame, increments the unread badge, shows a toast, and dispatches a
   page event; the notifications page refreshes from REST.
6. If the socket is down, 60-second polling and normal inbox requests remain authoritative.
7. Notification links deep-link to the exact related suggestion (`/me/matches?suggestion=ID`), claim
   (`/me/claims?claim=ID` or `/admin/claims?claim=ID` for review alerts), owned report
   (`/me/reports?report=ID`), or public found notice (`/items/ID`) for handover alerts.

The WebSocket endpoint is authenticated by the JWT cookie or bearer handshake; user destinations use
the numeric user ID as the STOMP principal.

## 8. Analytics and audit design

- Analytics are read-only SQL aggregates over operational tables; no separate warehouse.
- Overview, category/status/outcome breakdowns, and a continuous UTC activity series (7–90 days).
- Activity fills missing dates with zeroes so charts do not imply gaps.
- Audit is append-only, admin-only, and filterable by action, resource type/id, actor, and inclusive
  dates; actor display names are joined for readability.

## 9. Frontend design

### 9.1 Routes

| Area | Routes |
|---|---|
| Public | `/`, `/items/:id`, `/login`, `/register` |
| Reports | `/reports/new`, `/me/reports` |
| User desk | `/me/matches`, `/me/claims`, `/me/handovers`, `/me/notifications` |
| Admin | `/admin/analytics`, `/admin/moderation`, `/admin/claims`, `/admin/matches`, `/admin/handovers`, `/admin/safekeeping`, `/admin/audit` |

### 9.2 Wireframes (textual)

**WF-01 Public home / browse**

```text
+--------------------------------------------------------------+
| FD  The Found Desk    Browse  How it works   Sign in  [Join] |
+--------------------------------------------------------------+
| CAMPUS PROPERTY DESK                                         |
| Lost something?                                              |
| Let the desk help.              +--------------------------+  |
| [ search a name, colour... ][Search] | Notice to campus    |  |
| [Report lost] [Report found]         | 01 post facts       |  |
|                                      | 02 review matches   |  |
| Browse recent notices     [Lost|Found|All] | 03 claim/collect|  |
| Category [All] Location [Any]  12 notices  +----------------+  |
| +-----------+ +-----------+ +-----------+                    |
| | LOST      | | FOUND     | | LOST      |                    |
| | title     | | title     | | title     |                    |
| | date/place| | date/place| | date/place|                    |
| +-----------+ +-----------+ +-----------+                    |
+--------------------------------------------------------------+
```

**WF-02 Item detail and private claim**

```text
+--------------------------------------------------------------+
| <- Back to ledger                                            |
| +-------------------------------+  +-----------------------+  |
| | FOUND        Notice no. 429  |  | IS THIS YOURS?        |  |
| | Bags                         |  | Make a private claim  |  |
| | Blue leather wallet...       |  | [private evidence]    |  |
| | public description           |  | [Submit claim]        |  |
| | Date/place/status facts      |  | privacy note          |  |
| | public-only privacy note     |  +-----------------------+  |
| +-------------------------------+  | At the desk            |  |
|                                    +-----------------------+  |
+--------------------------------------------------------------+
```

**WF-03 Lost/found report form**

```text
+--------------------------------------------------------------+
| Add a notice to the public ledger                            |
| [I lost something] [I found something]                       |
| +--------------------------------------+ +-----------------+ |
| | 01 THE PUBLIC FACTS                  | | BEFORE SUBMIT   | |
| | Title [............................] | | • public facts  | |
| | Description [.....................] | | • custody       | |
| | Category [....] Date/time [......]  | | • moderation    | |
| | Location [.......................]  | | [Submit notice] | |
| | 02 WHERE THE ITEM IS NOW (found)    | | privacy stamp   | |
| | Arrangement [Finder-held]           | +-----------------+ |
| | 03 PRIVATE IDENTIFIERS               |                     |
| | [private details.................]   |                     |
| +--------------------------------------+                     |
+--------------------------------------------------------------+
```

**WF-04 User desk — claims**

```text
+--------------------------------------------------------------+
| MY DESK  My claims                                           |
| [My reports] [Matches] [Claims] [Collections] [Notifications]|
| Status [Any]                                       4 claims   |
| +----------------------------------------------------------+ |
| | Claim #249  Blue leather wallet...            [Pending] | |
| | Updated 11 Dec 17:34                     [Open claim]   | |
| +----------------------------------------------------------+ |
| Drawer: private submission, decision timeline, evidence,     |
|         respond form, cancel action                          |
+--------------------------------------------------------------+
```

**WF-05 Admin moderation**

```text
+--------------------------------------------------------------+
| ADMIN WORKSPACE  Report moderation                           |
| [Analytics][Moderation][Claims][Matches][Handovers][Audit]   |
| Queue [Submitted] Type [All]                        2 notices |
| +----------------------------------------------------------+ |
| | LOST   Notice 428   Submitted  Blue wallet...           | |
| | public facts...                            [Review]     | |
| +----------------------------------------------------------+ |
| Drawer: public/private facts, new state, reason, [Apply]     |
+--------------------------------------------------------------+
```

**WF-06 Admin analytics**

```text
+--------------------------------------------------------------+
| Desk analytics                         Window [30 days]       |
| [6 metric cards: users, reports, claims, handovers, returns] |
| +-----------------------------+ +--------------------------+  |
| | Desk activity (line)        | | Reports by category      |  |
| +-----------------------------+ +--------------------------+  |
| +-----------------------------+ +--------------------------+  |
| | Claims by status (doughnut) | | Collections by outcome   |  |
| +-----------------------------+ +--------------------------+  |
+--------------------------------------------------------------+
```

### 9.3 UI states

- Loading: ledger spinner; disabled submit buttons.
- Empty: contextual explanation and next action.
- Error: inline notice with API message; forms preserve input.
- Success: confirmation panel or toast; notification badge updates live.
- Responsive: 3-column item grid → 2 → 1; stacked forms; horizontally scrollable tabs; drawer becomes
  a bottom sheet under 720 px.

## 10. Deployment design (target)

```mermaid
flowchart LR
  User[Browser] -->|HTTPS| Proxy[Reverse proxy / TLS]
  Proxy -->|static dist| SPA[Vue SPA]
  Proxy -->|/api| API[Spring Boot API]
  Proxy -->|/api/v1/ws| API
  API --> DB[(Managed MySQL 8.4)]
  API --> Obj[(Private S3-compatible storage)]
  API --> SMTP[Optional notification channels]
```

Local development uses Docker Compose (MySQL + API + Vite). Production must set `COOKIE_SECURE=true`,
a verified TLS certificate, a strong JWT secret, a per-install bootstrap secret, restricted CORS, and
durable private object storage. No public deployment is claimed.

## 11. Traceability and trade-offs

- Every mandatory teacher concern is traced in `docs/PROJECT_TRACKER.md`.
- Trade-off: JDBC + explicit SQL instead of JPA gives precise locking/unique-key control and keeps the
  course schema visible.
- Trade-off: simple in-memory STOMP broker is sufficient for one API instance; horizontal scaling
  would need a broker relay or sticky sessions.
- Trade-off: local evidence files are development-only; production needs object storage.
- Known gaps: automated frontend E2E, tablet/phone verification, archive/expiry automation, OpenAPI
  generation, deployment, and partner contribution evidence.
