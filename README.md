# University Lost and Found Management System

A university-focused web application for reporting and finding items, suggesting possible matches, reviewing ownership claims, and recording safekeeping and handovers.

**Current stage:** the full-stack Found Desk application is implemented: the Vue SPA and Spring Boot API cover public browse, report submission, matching, private claims, safekeeping, handovers, live notifications, analytics, and audit. Deployment and the final course documents remain in progress.

## Planned stack

- Frontend: Vue 3, TypeScript, Vite.
- Backend: Spring Boot, Java, REST/JSON API.
- Database: MySQL 8.4 with InnoDB and Flyway migrations.
- Remaining bonus features: secure item-photo uploads and production object storage, database-backed charts, authenticated WebSocket notifications, responsive layouts, and cloud deployment.

## Implemented authentication endpoints

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/auth/csrf` | Start a CSRF-protected browser request flow and set the CSRF cookie. |
| `POST` | `/api/v1/auth/register` | Validate account details, hash the password with BCrypt, and assign the regular-user role. |
| `POST` | `/api/v1/auth/login` | Verify credentials and set a short-lived HttpOnly JWT cookie. |
| `POST` | `/api/v1/auth/logout` | Revoke the current JWT identifier and clear the cookie. |
| `GET` | `/api/v1/users/me` | Return the authenticated user's safe profile and roles. |
| `PUT` | `/api/v1/users/me` | Update the authenticated user's display name. |
| `POST` | `/api/v1/admin/bootstrap` | Create the first administrator using the one-time bootstrap secret. |
| `GET` | `/api/v1/admin/me` | Administrator-only profile route used to verify role authorization. |

State-changing browser requests must send the `X-XSRF-TOKEN` header matching the CSRF cookie. The API also accepts a standard bearer token for non-browser clients. JWT signatures, issuer, expiration, and revocation are checked. The signing key is supplied through environment configuration and is not stored in SQL or returned by the API.

## Implemented report endpoints

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/reports/lost` | Create a lost report with separate private identifying details. |
| `POST` | `/api/v1/reports/found` | Create a found report and its configured initial safekeeping state. |
| `GET` | `/api/v1/items` | Public combined search with kind, keyword, category, location, date, sort, and pagination filters. |
| `GET` | `/api/v1/items/{reportId}` | Read a published report without confidential details. |
| `GET` | `/api/v1/reports/mine` | List the signed-in user's reports. |
| `GET` | `/api/v1/reports/{reportId}` | Read the owner's report, including their private details. |
| `PUT` | `/api/v1/reports/{reportId}` | Edit an eligible own report; active claims/handover block restricted edits. |
| `DELETE` | `/api/v1/reports/{reportId}` | Soft-withdraw an eligible own report and preserve history. |
| `POST` | `/api/v1/reports/{reportId}/recovery` | Mark an own lost item recovered and write recovery history. |
| `GET` | `/api/v1/admin/reports` | View the paginated moderation queue. |
| `GET` | `/api/v1/admin/reports/{reportId}` | View report details for moderation, including private identifiers. |
| `PATCH` | `/api/v1/admin/reports/{reportId}/moderation` | Apply an allowed moderation transition with a reason. |
| `GET` | `/api/v1/categories` | List active categories. |
| `GET` | `/api/v1/locations` | List configured campus locations. |

Public item responses do not include private identifiers. Public search returns published reports only and excludes lost reports marked recovered.

## Implemented category and location administration

The following routes require the `ADMIN` role. DELETE deactivates entries instead of removing records referenced by existing reports. Public `GET /api/v1/categories` and `GET /api/v1/locations` continue to show active entries only.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/categories` | List active and inactive categories. |
| `GET` | `/api/v1/admin/categories/{id}` | Read a category. |
| `POST` | `/api/v1/admin/categories` | Create a category. |
| `PUT` | `/api/v1/admin/categories/{id}` | Update a category and its active state. |
| `DELETE` | `/api/v1/admin/categories/{id}` | Deactivate a category. |
| `GET` | `/api/v1/admin/locations` | List active and inactive campus locations. |
| `GET` | `/api/v1/admin/locations/{id}` | Read a campus location. |
| `POST` | `/api/v1/admin/locations` | Create a campus location. |
| `PUT` | `/api/v1/admin/locations/{id}` | Update a campus location and its active state. |
| `DELETE` | `/api/v1/admin/locations/{id}` | Deactivate a campus location. |
| `GET` | `/api/v1/storage-arrangements` | List active configured safekeeping arrangements. |
| `GET` | `/api/v1/storage-locations` | List active configured item-storage locations. |
| `GET` | `/api/v1/admin/storage-locations` | List active and inactive item-storage locations. |
| `GET` | `/api/v1/admin/storage-locations/{id}` | Read a storage location. |
| `POST` | `/api/v1/admin/storage-locations` | Create a storage location linked to an optional campus location. |
| `PUT` | `/api/v1/admin/storage-locations/{id}` | Update a storage location and active state. |
| `DELETE` | `/api/v1/admin/storage-locations/{id}` | Deactivate a storage location while preserving custody references. |

## Implemented claims and private evidence

Claimants submit private ownership information using `POST /api/v1/claims`. A claim can have up to five PNG, JPEG, or PDF evidence files (maximum 5 MiB each). The API detects file type from content, assigns an opaque key, stores files under the ignored private-evidence directory, and stores only metadata in MySQL. The original filename and file bytes are never exposed in a public URL. Evidence downloads require the claim owner or an administrator and return `no-store` responses.

An active claim means `PENDING`, `UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, or `APPROVED`. One active claim per user/item is enforced by MySQL; rejected and cancelled claims may be resubmitted. Approval atomically reserves an available, published found item. Claimant responses to requests for more information are appended, not substituted for the original submission. Rejection, cancellation, and approval have reasons in the private claim timeline.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/claims` | Submit ownership details for a published available found item. |
| `GET` | `/api/v1/claims` | List the signed-in user's claims with optional status and pagination. |
| `GET` | `/api/v1/claims/{claimId}` | Read own claim, status history, responses, and evidence metadata. |
| `POST` | `/api/v1/claims/{claimId}/cancel` | Cancel an eligible own claim. |
| `POST` | `/api/v1/claims/{claimId}/responses` | Respond to a request for additional information. |
| `POST` | `/api/v1/claims/{claimId}/evidence` | Upload one validated private evidence file (`multipart/form-data`, part `file`). |
| `GET` | `/api/v1/claims/{claimId}/evidence/{evidenceId}` | Download own private evidence. |
| `GET` | `/api/v1/admin/claims` | List and filter claims for administrator review. |
| `GET` | `/api/v1/admin/claims/{claimId}` | Read a claim and its private information for review. |
| `PATCH` | `/api/v1/admin/claims/{claimId}/status` | Move a claim through a validated review transition. |
| `GET` | `/api/v1/admin/claims/{claimId}/evidence/{evidenceId}` | Download private evidence as an administrator. |

## Implemented safekeeping administration

Custody updates are append-only events; the current arrangement, custodian, and location are taken from the latest event. A complete deposit can move `AWAITING_STORAGE` to `AVAILABLE`. Administrators may separately move `AVAILABLE` to `AWAITING_STORAGE` when no active claims exist. Only claim approval sets `RESERVED_FOR_COLLECTION`; only completed handover sets `RETURNED`.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/found-reports/{reportId}/safekeeping` | Read current safekeeping details and custody/availability histories. |
| `POST` | `/api/v1/admin/found-reports/{reportId}/safekeeping/events` | Append a validated deposit or transfer with arrangement, location, custodian, notes, and event time. |
| `PATCH` | `/api/v1/admin/found-reports/{reportId}/safekeeping/availability` | Change between `AWAITING_STORAGE` and `AVAILABLE` with a reason. |

## Implemented matching suggestions

The rule-based matcher uses public report data only: category, title keywords, public-description keywords, event time, and reported location. It reads the established factor weights from `system_settings`; administrators can configure the minimum potential score and strong score (`45` and `75` by default). Scores below the configured potential threshold are not shown. Strength (`POTENTIAL` or `STRONG`) is separate from administrator review (`PENDING`, `CONFIRMED`, `DISMISSED`); `DISMISSED` is the administrative rejection of a suggestion.

Suggestions are refreshed when eligible reports are published/edited and when found-item eligibility changes. Score snapshots are immutable and fingerprinted; earlier versions remain stored but are not shown as current. Users see only suggestions involving their own reports and only public fields for the other report. A match or its confirmation never approves a claim, reserves an item, or records a return.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/matches` | List current matches involving the signed-in user's reports. |
| `GET` | `/api/v1/matches/{suggestionId}` | Read an own-report match and its factor explanations. |
| `POST` | `/api/v1/matches/{suggestionId}/dismiss` | Hide one suggestion for this user only. |
| `GET` | `/api/v1/admin/matches` | Paginated/filterable administrator review queue. |
| `GET` | `/api/v1/admin/matches/{suggestionId}` | Read a public-data match snapshot and factor explanations. |
| `PATCH` | `/api/v1/admin/matches/{suggestionId}/review` | Confirm or globally dismiss a current match with a reason. |
| `GET` | `/api/v1/admin/matching/settings` | Read configurable thresholds and existing factor weights. |
| `PUT` | `/api/v1/admin/matching/settings` | Update potential/strong thresholds; strong must exceed potential. |

## Implemented physical handover and collection

Only an approved claim whose found item remains published and `RESERVED_FOR_COLLECTION` can be scheduled. One non-cancelled handover per item is enforced in MySQL. Cancelling an appointment preserves the approved claim's reservation and allows rescheduling. Completion must be confirmed by an administrator other than the claimant or report owner. It transactionally completes the handover, sets the item to `RETURNED`, records item-state history, and appends a `COLLECTED` custody event.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/handovers/mine` | List handovers for the authenticated claimant. |
| `GET` | `/api/v1/handovers/{handoverId}` | Read a handover only when it belongs to the authenticated claimant. |
| `POST` | `/api/v1/admin/handovers` | Schedule collection for an approved claim. |
| `GET` | `/api/v1/admin/handovers` | Paginated/filterable administrator handover history. |
| `GET` | `/api/v1/admin/handovers/{handoverId}` | Read handover details and status history. |
| `PATCH` | `/api/v1/admin/handovers/{handoverId}/cancel` | Cancel a scheduled attempt with a reason. |
| `PATCH` | `/api/v1/admin/handovers/{handoverId}/complete` | Confirm physical collection and mark the item returned. |

## Implemented notifications

Authenticated users have a private in-app inbox. Notifications are written in the same transaction as the workflow event and reference exactly one report, claim, or match suggestion. Claim submission and decisions notify the claimant; report moderation notifies the report owner; scheduling, cancellation, and completion of collection notify the claimant; confirming a match notifies both report owners. Titles and bodies use public report facts only and never include private claim submissions, private report identifiers, or evidence.

An authenticated STOMP endpoint at `/api/v1/ws` pushes the persisted notification to `/user/queue/notifications` after the database transaction commits. The handshake accepts the HttpOnly JWT cookie (or an `Authorization: Bearer` header), and the SPA keeps ordinary REST polling as a fallback. A push never bypasses the inbox: the notification row is authoritative.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/notifications` | Paginated inbox, newest first, with optional `unreadOnly=true`. |
| `GET` | `/api/v1/notifications/unread-count` | Count unread notifications for the signed-in user. |
| `GET` | `/api/v1/notifications/{notificationId}` | Read one notification owned by the signed-in user. |
| `PATCH` | `/api/v1/notifications/{notificationId}/read` | Mark one owned notification read; repeated calls are idempotent. |
| `POST` | `/api/v1/notifications/read-all` | Mark all unread notifications read and return the number updated. |

## Implemented administrator analytics and audit history

Administrator analytics are read-only SQL aggregates over the operational tables; no separate reporting database or client-computed counts are used. The overview and breakdown endpoints drive the planned charts. The activity series fills missing UTC dates with zeroes so the frontend receives a continuous range. All routes require the `ADMIN` role.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/analytics/overview` | Users, published reports, open/approved claims, handovers, and item-state totals. |
| `GET` | `/api/v1/admin/analytics/reports-by-category` | Published lost/found counts grouped by category. |
| `GET` | `/api/v1/admin/analytics/reports-by-status` | Report counts grouped by publication status. |
| `GET` | `/api/v1/admin/analytics/claims-by-status` | Claim counts grouped by status. |
| `GET` | `/api/v1/admin/analytics/handovers-by-outcome` | Handover counts grouped by outcome. |
| `GET` | `/api/v1/admin/analytics/activity` | Daily report/claim/handover/match activity for `days` between 7 and 90 (default 30). |
| `GET` | `/api/v1/admin/audit-logs` | Paginated audit timeline filtered by action, resource, actor, and inclusive ISO dates. |

## Implemented frontend

The `frontend/` directory contains the Vue 3 + TypeScript + Vite single-page application. It uses the “Found Desk” visual system: warm paper surfaces, deep forest ink, an amber accent, editorial typography, and responsive layouts. Authentication uses the backend’s HttpOnly JWT cookie; Axios supplies the root-scoped CSRF cookie on state-changing requests.

| Area | Routes |
|---|---|
| Public | `/`, `/items/:id`, `/login`, `/register` |
| Reports | `/reports/new`, `/me/reports` |
| User desk | `/me/matches`, `/me/claims`, `/me/handovers`, `/me/notifications` |
| Administration | `/admin/analytics`, `/admin/moderation`, `/admin/claims`, `/admin/matches`, `/admin/handovers`, `/admin/safekeeping`, `/admin/audit` |

The SPA implements public search/filter/pagination and item detail; lost/found notices; private claims with evidence upload/download; explainable match review and personal dismissal; notification read/read-all; collection details; admin moderation, claim decisions, match review, handover scheduling/completion, custody events, Chart.js analytics, and audit filtering.

Run it beside the API:

```bash
docker compose --profile app up -d backend
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173` (use `localhost`, not `127.0.0.1`, so the browser origin matches the configured `FRONTEND_ORIGIN`). `npm run build` type-checks with `vue-tsc` and writes the production bundle to `frontend/dist/`.

### Claim and safekeeping request and transition rules

- Claim submission JSON requires `foundReportId` and `privateSubmission` (20–4,000 characters). The referenced found report must be published and available; its reporter cannot claim it.
- Administrator status updates accept `UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, `APPROVED`, or `REJECTED` plus an optional `decisionReason` (maximum 1,000 characters). A reason is required for requests for more information, approval, and rejection. Valid paths start at `PENDING`, may pass through `UNDER_REVIEW` or `ADDITIONAL_INFO_REQUESTED`, and end at approval/rejection. Claimants may cancel only pending or information-requested claims; an information-request response is appended and returns the claim to `PENDING`.
- Approval locks the claim/item in one transaction, verifies the item remains published and available, records claim history, and moves item availability to `RESERVED_FOR_COLLECTION`. An admin who is the claimant or the found-report owner is forbidden from reviewing that claim.
- Evidence upload uses one `file` multipart part. Only PNG/JPEG/PDF content is accepted, maximum 5 MiB per file and five files per claim. The original filename and client-supplied media type are not trusted. Invalid submissions return `400`; duplicate active claims or invalid transitions return `409`; inaccessible/unknown claims return `404`; unauthorized admin routes return `403`; oversized uploads return `413`.
- Safekeeping event JSON requires `eventType` (`DEPOSITED` or `TRANSFERRED`), active `arrangementCode`, and `occurredAt`; optional fields are `storageLocationId`, `custodianUserId`, and `notes`. A configured arrangement can require a storage location and/or custodian. Custody event times cannot be future-dated or older than the latest event. Availability updates require `status` and a reason; administrators cannot directly set `RESERVED_FOR_COLLECTION` or `RETURNED`.
- Matching thresholds are decimal scores from 0 to 100; settings validation requires `strongScore > minimumScore`. A match review requires a reason and only a pending current snapshot may be confirmed or dismissed.
- Handover creation requires `claimId` for an approved claim and a future `scheduledAt`. Cancellation requires a reason. Completion requires `completedAt` and claimant confirmation notes; the recorded time cannot be in the future or before the handover was created.
- Notification access is strictly per recipient: another authenticated user receives `404` for an unknown or foreign notification. The inbox supports zero-based pagination with a maximum page size of 50.

All `/api/v1/admin/**` routes require the `ADMIN` role. State-changing browser calls require CSRF protection. This local filesystem evidence store is not a production object-storage solution; no public deployment is configured.

The original course materials and approved design decisions are tracked in [`docs/PROJECT_TRACKER.md`](docs/PROJECT_TRACKER.md). The revised relational model and diagrams are in [`docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`](docs/system-design/DATABASE_AND_DFD_PROPOSAL.md).

## Course deliverables

- [Software Requirements Specification](docs/SRS/SRS.md) — roles, functional/non-functional requirements, five use cases, acceptance criteria, glossary.
- [Design report](docs/system-design/DESIGN_REPORT.md) — three-tier architecture, ERD, state machines, matching/security/notification design, six wireframes.
- [API reference](docs/api/API_REFERENCE.md) — detailed REST contracts and the authenticated STOMP endpoint.
- [Test report](docs/testing/TEST_REPORT.md) — strategy, 32 functional cases, 54/54 results, bug log, coverage gaps.
- [Presentation deck](docs/presentation/The_Found_Desk_Presentation.pptx) and [outline/demo script](docs/presentation/PRESENTATION_OUTLINE.md).

## Repository layout

```text
frontend/                 Vue 3 + TypeScript SPA
backend/                  Spring Boot API (auth, reports, and reference-data administration)
database/
  migrations/             Flyway SQL migrations; database source of truth
  schema.sql              Generated DDL snapshot from all schema migrations
  seed.sql                Generated reference-data snapshot
docs/
  PROJECT_TRACKER.md
  SRS/                    Software Requirements Specification
  api/                    REST/STOMP reference
  system-design/          DFD/data proposal + design report
  testing/                Test report and evidence
  presentation/           Deck, generator, and demo outline
compose.yaml              Local MySQL service
.env.example              Placeholder settings only
```

## Local database

Prerequisites: Docker Desktop with its engine running, Docker Compose, and PowerShell.

1. Copy `.env.example` to `.env`.
2. Replace the MySQL password placeholders with two different local-only secrets. Set `JWT_SECRET` to Base64 of at least 32 cryptographically random bytes and set a separate long `BOOTSTRAP_ADMIN_SECRET`.
3. From this directory, start MySQL:

   ```powershell
   docker compose up -d mysql
   docker compose ps
   ```

4. Apply the canonical Flyway migrations:

   ```powershell
   docker compose --profile migration run --rm migrate
   ```

   The initial migrations have been verified on a clean MySQL 8.4.13 schema. Re-running this command against the local development database validates migration history and applies pending migrations.

5. Run the backend database verification tests in a Maven/Java 21 container:

   ```powershell
   docker compose --profile test run --rm backend-test
   ```

   This uses the same MySQL service and migrations as the application. Test reports are written under the ignored `backend/target/` directory. Run the nine static schema/diagram checks with `python -m unittest database.test_migrations -v`.

6. Run the local API on loopback only:

   ```powershell
   docker compose --profile app up -d backend
   docker compose logs -f backend
   ```

   The API is available at `http://localhost:8080` by default. Change `API_PORT` in `.env` if that port is in use. This local development service is not a public deployment.

7. To stop local services without removing database data, run `docker compose down`. The MySQL named volume is persistent. Do not remove it unless you intentionally want to delete the local database.

Never commit `.env`, database dumps containing real data, credentials, uploads, or private claim evidence. `.env.example` contains placeholders, not working credentials.

The local Compose JDBC URLs enable public-key retrieval and disable TLS only for the isolated development container network. Production configuration must override `DB_URL` with TLS certificate/hostname verification; do not copy the local `sslMode=DISABLED` setting into deployment.

## Initial administrator

There are **no default administrator credentials**. For the first setup:

1. Set a unique `BOOTSTRAP_ADMIN_SECRET` in the local `.env` or deployment secret manager. Never commit or log it.
2. Request `GET /api/v1/auth/csrf` with a cookie jar and retain the returned `XSRF-TOKEN` cookie.
3. Send `POST /api/v1/admin/bootstrap` with that cookie and matching `X-XSRF-TOKEN` header, the `X-Admin-Bootstrap-Secret` header, and JSON fields `email`, `displayName`, and a privately chosen `password`.
4. The server stores only the BCrypt hash, grants `USER` and `ADMIN` roles, records the bootstrap event, and closes the bootstrap state in one transaction. A second provisioning attempt is rejected.

The secret and chosen password are operator-provided for each installation; neither is a published or hardcoded credential.

## Current verification status

- Requirements and revised database/DFD proposal reviewed and approved.
- Flyway migrations V1–V8 were freshly applied and verified on MySQL 8.4.13. All 15 migration/design checks pass, and the full Maven suite passes 54/54 (34 integration, 11 unit, 9 database foundation).
- `npm run build` passes `vue-tsc` and the Vite production build. The core browser journeys were verified against the real API: registration/login, report submission and moderation, public browse, private claims, match explanations, notifications, second-administrator approval, collection scheduling/completion, safekeeping, analytics charts, audit filters, and a live WebSocket notification toast. A [four-image screenshot pack](docs/testing/screenshots/) is committed; an automated frontend unit/E2E suite is not included yet.
- Registration, login/logout, BCrypt, JWT revocation/expiry, CSRF, user/admin authorization, report CRUD/search/moderation, profile and reference-data CRUD, claims/private evidence, matching/review, safekeeping, physical handover, in-app notifications, authenticated WebSocket delivery, administrator analytics/audit, and the Vue SPA are implemented. Deployment and final course documents remain in progress.
- No public deployment or public URL is claimed. The GitHub repository remains private under `chaimae101`.
