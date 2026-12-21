# University Lost and Found Management System — Project Tracker

**Status:** The full-stack Found Desk application is implemented: Vue SPA plus Spring Boot API for browse, reports with optional photos, matching, claims, safekeeping, handovers, live notifications, analytics, audit, university affiliation, staff accounts, and opt-in demo data. Flyway V1–V9 checks and the full 59-test Maven suite pass; the frontend production build passes and core journeys, including a live WebSocket push, were browser-verified.
**Audit source:** `C:\Users\chaim\OneDrive\Desktop\software.zip`
**Project root:** `university-lost-and-found-system/` (created for this audit; separate from the unrelated thesis files in the workspace root)
**Last reviewed:** 2026-12-11

This tracker records what the supplied course material actually requires, what the archive currently contains, and a proposed design for approval. “Not started” means there is no verified implementation yet; it does not mean a requirement has been waived.

## 1. Audit summary

### Supplied material reviewed

- The 11-slide teacher presentation, `software proj.pptx`.
- `Lost_and_Found_Project_Progress_Before_Diagrams.docx`.
- The provided use-case diagram and source.
- DFD Level 0, Level 1, and Level 2A–2E diagrams and their sources.
- The current workspace and Git/GitHub tooling status.

The progress report is explicitly a working baseline, not an approved SRS. The diagrams are useful analysis artifacts, not proof that the software or database exists.

### Current state

| Area | Finding |
|---|---|
| Requirements | A substantial preliminary scope exists in the progress report and this tracker. A final SRS is not present. |
| Diagrams | Use-case and DFD diagrams exist. No ERD, relational schema, architecture diagram, API specification, or UI wireframes were supplied. |
| Database | Flyway V1-V9 apply cleanly on MySQL 8.4. Fresh schema: 32 tables plus university/profile/staff additions. |
| Application | Authentication, reports, reference data, claims/evidence, safekeeping, matching, handover, notifications (REST + authenticated WebSocket), analytics, audit, and the Vue SPA are implemented. Archive/expiry, deployment, and final course documents remain. |
| Tests | 16 migration/design checks and the full Maven suite pass 59/59 (39 integration including WebSocket, 11 unit, 9 database foundation); `npm run build` passes and core SPA journeys plus a live push were browser-verified. Automated UI/E2E tests remain. |
| Git | The workspace root is unrelated and not a Git repo. The isolated project repository is on `main` with `origin`; matching/handover is `4ef6eed`, notifications `1535b99`, admin insights `a422220`, the CSRF fix `d668740`, the frontend `c030c33`, and WebSocket push `a37a91c`, with documentation in separate follow-up commits. |
| GitHub | `gh` is installed outside PATH and verified as `chaimae101` over HTTPS. The repository remains private under that account; the last completed implementation milestone is `a37a91c`. |
| Build/database tools | Node 24 and Docker CLI are installed. Active `JAVA_HOME` is Java 8, though JDK 26 is also installed. Maven is not installed. Docker Desktop is running. A separate local MySQL already occupied port 3306; the project container uses port 3307 and its own named volume. |
| Project files | The workspace root contains unrelated thesis and cloud-computing work. This tracker is placed in a new, separate project folder; those files were not moved or changed. |

### Existing design strengths

- The project is intended to be university-configurable; NUIST is described as a reference, not a hardcoded policy.
- Finder and claimant are user activities, not separate account types.
- The diagrams distinguish guests, registered users, designated staff, and administrators.
- The three distinct safekeeping paths are recognized: finder-held, unattended collection point, and designated office.
- Claims, private evidence, matching suggestions, decisions, and physical handover are treated as different concerns.
- Matching is advisory; approval and collection are not conflated.

### Items to resolve during design

1. **Match persistence — resolved in revised design:** a dedicated D8 Match Suggestions store, backed by `match_suggestions` and `match_factors`, keeps matches out of the report store. Revised DFDs are in `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`.
2. **Report versus custody status — resolved in revised design:** report publication/moderation status, lost-item recovery state, found-item availability state, claim state, and physical custody events have separate owners and histories. See the status matrix in the revised design document.
3. **Storage choices — resolved in revised design:** the most recent custody event defines the current arrangement, custodian, and location; append-only custody events preserve transfers. The distinct arrangements remain finder-held, unattended collection point, and designated office.
4. **Use-case diagram:** It covers the main actors and features, but is visually dense and should be checked for readable associations and correct `include`/`extend` direction before submission.
5. **Requirements coverage:** The archive lacks an ERD, 3-tier architecture, API table, at least five wireframes, test plan/results, SRS, design report, presentation, README, and source code.
6. **Diagram regeneration:** Several diagram scripts use absolute `/home/ubuntu/...` paths and cross-reference those paths. Make generation portable before relying on them as reproducible deliverables.
7. **Initial administrator — resolved in revised design:** preserve the README’s initial-admin requirement with per-install, one-time provisioning. Explain how the installer creates the first admin credentials, but never commit or publish a reusable default password.
8. **Course schedule wording:** Slide 1 says 16 sessions, slide 2 says 15 sessions, and slide 3 explains 15 teaching sessions plus one defense. This appears to be a presentation wording/counting inconsistency; it does not change the software scope.

### Decisions recorded from the student's approval

- **Approved:** Vue 3 + TypeScript frontend, Spring Boot + Java backend, “The Found Desk” visual direction, and phased development.
- **Database:** MySQL/InnoDB is approved and selected. The teacher allows MySQL and PostgreSQL; no required capability here depends on PostgreSQL.
- **Match persistence:** D8 is the dedicated match-suggestion store; F09 writes there and F49 reads stored suggestions.
- **Status ownership:** report publication, lost-item recovery, found-item availability, claim review, and physical custody each have separate state/history.
- **Initial administrator:** README documents the tested `/api/v1/admin/bootstrap` flow; setup uses a per-install secret and chosen password, not a reusable public credential.
- **Authentication:** browser clients use a short-lived JWT in an HttpOnly, SameSite cookie plus CSRF protection; logout revokes the token identifier in MySQL. Production must enable Secure cookies and verified TLS.
- **Bonus scope:** secure uploads, database-backed charts, authenticated WebSocket notifications, responsive layouts, and cloud deployment with an externally verified public URL all remain in scope.
- **GitHub:** the requested owner is `chaimae101`; the private repository is created and verified under that account. Foundation, authentication, report, profile/reference-data, and claims/safekeeping milestones are pushed after tests.

## 2. Teacher requirement traceability

Source is the teacher’s presentation unless marked “project baseline” (the supplied progress report) or “student brief” (the detailed requirements provided in this conversation). Status is **Not started** until implementation and evidence exist.

| ID | Requirement and category | Proposed implementation / module | Verification and evidence | Status |
|---|---|---|---|---|
| T-01 | **Mandatory:** separate frontend and backend; REST communication; no server-rendered templates (slides 2, 5) | Vue single-page frontend calling a versioned JSON REST API | Architecture diagram; browser network/API tests | Implemented as a separate Vue SPA calling `/api/v1`; core journeys browser-verified |
| T-02 | **Mandatory:** approved/recommended stack choices (slide 5) | Approved: Vue 3 Composition API + TypeScript; Spring Boot + Java; MySQL | Build/version checks; setup documentation | Approved |
| T-03 | **Mandatory:** registration, login, logout; JWT and BCrypt (slides 5–6) | Auth module; BCrypt password encoder; expiring JWT in HttpOnly cookie; CSRF; token revocation | Integration tests; no plaintext/hash/token in response body | Implemented and integration-tested |
| T-04 | **Mandatory:** at least two roles (slide 6) | Extensible user-role mapping: user, staff, admin | Role-protected API tests for allowed and denied actions | Implemented and integration-tested |
| T-05 | **Mandatory:** at least three business modules with full CRUD (slide 6) | Reports, categories, campus/storage locations, claims, and append-only safekeeping history | CRUD/workflow endpoint and UI tests per module | Report/claim/safekeeping/handover workflows and SPA screens implemented; API integration-tested and browser-checked |
| T-06 | **Mandatory:** at least 12 documented REST API endpoints (slides 6, 8) | OpenAPI plus method/path/request/response/auth table | OpenAPI validation and endpoint test output | 80 endpoint routes listed in README and tracker; full OpenAPI contract pending |
| T-07 | **Mandatory:** complete UI navigation, forms, and error handling (slides 6, 8) | Public browse, report/claim journeys, user area, staff/admin workflows | End-to-end test report and screenshots | SPA navigation, forms, and error handling implemented; core journeys browser-verified; automated E2E and screenshot pack pending |
| T-08 | **Mandatory:** SQL DB, 3NF, at least 5 related tables, enforced foreign keys (slides 5–6) | MySQL/InnoDB, normalized schema, migrations and referential constraints | DDL review, migration test, ERD/schema comparison | V1-V9 freshly applied; V9 adds university profiles, verified locations, valuable flag, and staff storage assignments |
| T-09 | **Mandatory:** search or filter in a module (slide 6) | Combined kind/keyword/category/location/date/status search | API filter and pagination tests | Combined API filters and pagination pass; SPA browse, filters, and pagination implemented |
| T-10 | **Mandatory:** JWT-protected routes, no plaintext passwords (slide 6) | Backend authorization, password hashing, safe errors, privacy controls | Security/authorization tests and code review | Auth routes and role restrictions tested |
| T-11 | **Mandatory:** meaningful names, no dead code, comments where useful (slide 6) | Small modules, linting, review, comments on non-obvious rules | Review checklist and lint/test output | Domain-oriented packages, descriptive names, and comments on non-obvious rules applied; formal lint/dead-code checklist pending |
| T-12 | **Mandatory:** correct 4xx/5xx error handling (slide 6) | Consistent API error format and centralized exception mapping | Invalid-input, forbidden, missing-resource, and server-error tests | Centralized API errors and 400/401/403/404/409/413 paths implemented and exercised; broader 5xx test matrix pending |
| T-13 | **Mandatory:** frontend loading states and graceful errors (slide 6) | Reusable loading, retry, empty, success, and error states | Browser workflow tests/screenshots | Reusable loading, empty, error, success, and toast states implemented and browser-checked |
| T-14 | **Mandatory:** usable responsive UI at 1280px minimum desktop width (slide 6) | Responsive layout tested at 1280px and smaller breakpoints | Browser checks at 1280, tablet, and phone widths | Responsive layout implemented; desktop browser check passed; tablet/phone manual checks pending |
| T-15 | **Mandatory:** at least 15 functional cases and 5 unit tests (slides 6, 8) | Traceable application tests and honest results | Actual test output and evidence | 34 backend integration (including WebSocket) + 11 unit tests pass; core SPA journeys manually browser-tested; automated UI/E2E remains |
| T-16 | **Mandatory:** at least 20 meaningful commits; both partners contribute (slides 5–6, 8) | Genuine milestone commits; both students’ real work represented | `git log`, contribution review, remote history | 20+ genuine implementation/docs commits exist; partner contribution evidence remains pending |
| T-17 | **Mandatory deliverable:** SRS, including overview, roles, functional/nonfunctional requirements, ≥3 use cases, glossary (slide 7) | `docs/SRS/` in English; refine supplied baseline and cite source diagrams | SRS review against rubric; final ZIP | Complete in `docs/SRS/SRS.md` with five use cases and glossary; final rubric review pending |
| T-18 | **Mandatory deliverable:** design report with 3-tier diagram, ERD, API table, ≥5 wireframes (slide 7) | `docs/system-design/`; diagrams must match implementation | Document/schema/API/UI consistency review | Complete in `docs/system-design/DESIGN_REPORT.md` with three-tier/ERD diagrams, API table, six wireframes; final consistency review pending |
| T-19 | **Mandatory deliverable:** test report with plan, ≥15 functional cases, unit results, bug severity/fix status (slide 7) | `docs/testing/` with unedited results and evidence | Compare report to executed tests and bug log | Complete in `docs/testing/TEST_REPORT.md` with 42 cases, 59/59 results, unit results, bug log, gaps, and a seven-image screenshot pack |
| T-20 | **Mandatory deliverable:** English presentation, demo screenshots, architecture, challenges, team contributions (slides 7, 9–10) | Presentation prepared after the application works; live 10-minute demo + Q&A | Rehearsal checklist; both students explain the full system | 15-slide English deck, demo outline, and screenshot pack complete; partner contributions and rehearsal pending |
| T-21 | **Mandatory deliverable:** README, full source, `frontend/`, `backend/`, `database/schema.sql`, setup and initial admin guidance (slide 7) | Root README, example environment file, setup/migration guide | Fresh-clone setup rehearsal; no secret/default password committed | README/source/setup complete; fresh-clone rehearsal and final ZIP pending |
| T-22 | **Mandatory process:** follow requirements → design → development → testing → presentation; build DB → backend → frontend (slides 3, 11) | Incremental phase gates; agree API contract before frontend integration | Phase approvals and milestone evidence | Followed through database → backend → frontend → tests → documentation; final submission gate pending |
| T-23 | **Mandatory academic practice:** topic uniqueness; English documents/defense; honest AI/open-source use; both students understand system (slides 4, 10–11) | Topic T-13 proposed; explainable implementation; cite reused code/assets; record genuine contributions | Instructor/topic confirmation; Q&A preparation; README citations | Awaiting confirmation |
| B-01 | **Bonus (+5):** public cloud deployment (slides 5, 8; student brief) | Deploy frontend, API, persistent MySQL and persistent object storage; HTTPS/configured CORS | Verify public URL and live signup/report/search/claim/upload flows | In scope; not started |
| B-02 | **Bonus feature:** secure image/file upload (slide 8) | Validated image types/size/content, safe generated names, private evidence access, cloud-compatible object storage | Valid/invalid upload tests; privacy and persistence checks | Private claim evidence upload/download implemented locally; item-photo upload and production object storage remain |
| B-03 | **Bonus feature:** charts (slide 8) | Responsive charts backed by analytics API and SQL aggregates | Compare chart values with API/database results | Analytics API and Chart.js SPA charts implemented; browser-rendered |
| B-04 | **Bonus feature:** WebSocket (slide 8) | Authenticated user-specific notifications; polling fallback; no sensitive payload broadcast | Connection/auth/authorization/reconnect tests | Authenticated STOMP push implemented; connected, after-commit, unauthorized, and browser live-push tests pass; REST polling remains the fallback |
| B-05 | **Bonus feature:** mobile-responsive UI (slide 8) | Responsive browsing, forms, cards, navigation, and charts | Verify desktop/tablet/mobile layouts | Responsive SPA implemented; desktop verified; tablet/phone verification pending |

The brief’s additional scope (claims/evidence privacy, rule-based matching, status history, notifications, safekeeping, handover, audit, analytics, expiry/archive) is captured in the proposed design below. These are project goals, not items claimed to have been explicitly listed in every teacher slide.

## 3. Outstanding coordination items

- Confirm T-13 topic availability and team/student ID details when available; these do not block implementation.
- Provide the partner's GitHub username before collaborator access is needed; do not invite anyone until then.
- Choose a cloud account/provider and review exposed resources before deployment. Cloud deployment remains in scope but is not authorized yet.
- Repository: `university-lost-and-found-system` at `C:\Users\chaim\OneDrive\Documents\Default Project\university-lost-and-found-system`; private remote `https://github.com/chaimae101/university-lost-and-found-system.git` is verified under `chaimae101`.

## 4. Proposed architecture and project layout

### Technology proposal

- **Frontend:** Vue 3, Composition API, TypeScript, Vite, Vue Router, Pinia, Axios (or Fetch), custom responsive CSS, Lucide icons, and Chart.js.
- **Backend:** Java 21, Spring Boot REST API, Spring Security, BCrypt, JWT, Bean Validation, Spring Data JPA, and OpenAPI/Swagger.
- **Database:** MySQL 8.x using InnoDB with versioned Flyway migrations.
- **Real time:** authenticated STOMP/WebSocket notifications with ordinary REST polling as fallback.
- **Files:** local-only storage for development; S3-compatible object storage for production. The database stores metadata, not image binaries.
- **Testing:** JUnit 5/Spring test support and a frontend test runner plus documented end-to-end/API scenarios.

The frontend, backend, visual direction, MySQL/InnoDB schema, and revised data-flow design are approved and implemented at the foundation level.

### PostgreSQL versus MySQL

The teacher explicitly permits both MySQL and PostgreSQL. Either meets the SQL, 3NF, foreign-key, and Spring Boot requirements. PostgreSQL has convenient partial unique indexes and richer native indexing; MySQL/InnoDB is a direct fit for ordinary relational transactions, foreign keys, and this project's query patterns. We do not need PostgreSQL-specific features. A single-successful-handover rule can be enforced in MySQL with a unique generated nullable key (and transaction-safe service logic), so this is not a blocking reason to prefer PostgreSQL. In line with the student's preference, **MySQL is recommended**. Use only portable SQL/JPA features where practical and test migrations against the chosen MySQL version.

### Three-tier architecture

`Browser (Vue UI) → HTTPS REST API (Spring controllers/services/security) → MySQL/InnoDB`

The API owns validation, state transitions, permissions, matching rules, and audit writes. The browser never decides access rights. WebSocket messages are sent only to the authenticated user’s private destination and contain no claim evidence. Object storage holds image files; the database stores opaque object keys and metadata.

### Proposed repository layout

```text
university-lost-and-found-system/
├── frontend/
├── backend/
├── database/
│   ├── schema.sql
│   ├── seed.sql
│   └── migrations/
├── docs/
│   ├── PROJECT_TRACKER.md
│   ├── SRS/
│   ├── diagrams/
│   ├── system-design/
│   └── testing/
├── deployment/
├── screenshots/
├── .gitignore
├── .env.example
├── README.md
└── LICENSE
```

## 5. Proposed database and API

### Relational design direction

Use MySQL/InnoDB, primary keys, foreign keys, `NOT NULL`/`UNIQUE` constraints where appropriate, indexes for search and foreign keys, timestamps, migrations, and soft archival. Avoid duplicated category/user/location labels in report rows when a foreign-key reference is appropriate.

Proposed entities (final columns and ERD require design approval):

| Entity | Purpose and key relationships |
|---|---|
| `users`, `roles`, `user_roles` | Accounts and extensible role assignments; unique normalized email; never return password hash. |
| `categories`, `campus_locations` | Configurable item categories and campus places; not tied to one institution’s policies. |
| `item_reports`, `report_status_history` | Shared report identity, kind (lost/found), reporter, category, public description, event date/place, publication/moderation state, and its history. |
| `lost_report_details`, `found_report_details`, `item_state_history` | One-to-one kind-specific data. Lost details own `recovery_status`; found details own `found_item_status`. Private identifiers remain restricted. State transitions have an audit history. |
| `storage_arrangements`, `storage_locations`, `custody_events` | Model the three distinct arrangements and append every deposit/transfer/release. Current custodian, arrangement, and location are read from the latest custody event, not copied into a second “current” record. |
| `item_images` | Image metadata and object-storage key; separate public item photos from restricted claim evidence. |
| `match_suggestions`, `match_factors`, `match_dismissals`, `match_review_history` | Persist immutable current/older score snapshots and factor explanations, administrator review history, and user-specific dismissal. |
| `claims`, `claim_evidence`, `claim_status_history`, `claimant_responses` | Claim submissions, private evidence metadata, decision history, append-only claimant responses, and one-active-claim-per-claimant/item uniqueness. |
| `handover_records`, `handover_status_history` | Scheduled/cancelled/completed collection attempts and append-only transition reasons. Generated unique keys prevent overlapping non-cancelled appointments and multiple completed handovers per item. |
| `notifications`, `audit_logs`, `system_settings` | User-specific notifications, significant-action audit trail, configurable matching/expiry rules. |

#### Separate state machines

| State owner | State values (initial proposal) | Meaning |
|---|---|---|
| `item_reports.publication_status` | `SUBMITTED`, `IN_REVIEW`, `PUBLISHED`, `REJECTED`, `WITHDRAWN`, `EXPIRED`, `ARCHIVED` | Moderation and listing visibility. Public search returns only eligible published reports. |
| `lost_report_details.recovery_status` | `OPEN`, `RECOVERED` | Whether the lost item has been recovered. This is not a moderation state. |
| `found_report_details.found_item_status` | `AWAITING_STORAGE`, `AVAILABLE`, `RESERVED_FOR_COLLECTION`, `RETURNED` | Operational availability of the found item. “Claim pending” is not an item state; claims have their own statuses. |
| `claims.status` | `PENDING`, `UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, `APPROVED`, `REJECTED`, `CANCELLED` | Ownership-review workflow. |
| `custody_events.event_type` | `REPORTED`, `DEPOSITED`, `TRANSFERRED`, `RELEASED`, `COLLECTED` | Physical custody history, with arrangement, location, actor/custodian, and time. |

Keep these state machines separate. A claim approval reserves an item but does not record collection. In a single transaction, validate the transition, update the found-item state, record status history, and write an audit entry. Enforce one completed handover in MySQL with a generated `completed_report_id = CASE WHEN outcome = 'COMPLETED' THEN found_report_id ELSE NULL END` column and a unique index; verify the exact migration against the chosen MySQL release. Preserve archived records.

### Implemented API endpoints

The current backend exposes these versioned REST/JSON endpoints. State-changing browser calls require the CSRF cookie/header pair; protected routes also require a valid JWT and backend role/ownership checks.

| Method and path | Purpose | Access |
|---|---|---|
| `GET /api/v1/auth/csrf` | Start browser CSRF flow and set the CSRF cookie | Public |
| `POST /api/v1/auth/register` | Validate input, BCrypt-hash password, assign USER role | Public + CSRF |
| `POST /api/v1/auth/login` | Verify credentials and set short-lived HttpOnly JWT cookie | Public + CSRF |
| `POST /api/v1/auth/logout` | Revoke JWT identifier and clear cookie | Authenticated + CSRF |
| `GET /api/v1/users/me` | Return current user's safe profile and roles | Authenticated |
| `PUT /api/v1/users/me` | Update the current user's display name | Authenticated + CSRF |
| `GET /api/v1/admin/me` | Return current admin's safe profile | ADMIN |
| `POST /api/v1/admin/bootstrap` | One-time first-admin provisioning | Bootstrap secret + CSRF |
| `GET /api/v1/admin/categories` | List active and inactive categories | ADMIN |
| `GET /api/v1/admin/categories/{id}` | Read a category | ADMIN |
| `POST /api/v1/admin/categories` | Create a category | ADMIN + CSRF |
| `PUT /api/v1/admin/categories/{id}` | Update category code, name, and active state | ADMIN + CSRF |
| `DELETE /api/v1/admin/categories/{id}` | Deactivate a category without deleting report references | ADMIN + CSRF |
| `GET /api/v1/admin/locations` | List active and inactive campus locations | ADMIN |
| `GET /api/v1/admin/locations/{id}` | Read a campus location | ADMIN |
| `POST /api/v1/admin/locations` | Create a campus location | ADMIN + CSRF |
| `PUT /api/v1/admin/locations/{id}` | Update location code, name, building, and active state | ADMIN + CSRF |
| `DELETE /api/v1/admin/locations/{id}` | Deactivate a campus location and preserve report references | ADMIN + CSRF |
| `POST /api/v1/reports/lost` | Create lost-item report | Authenticated |
| `POST /api/v1/reports/found` | Create found-item report and initial safekeeping event | Authenticated |
| `GET /api/v1/items` | Public combined search/filter/sort/pagination | Public |
| `GET /api/v1/items/{reportId}` | Read a published, privacy-filtered report | Public |
| `GET /api/v1/categories` | List active categories for report forms/filters | Public |
| `GET /api/v1/locations` | List configured campus locations | Public |
| `GET /api/v1/storage-arrangements` | List active, configured safekeeping policies | Public |
| `GET /api/v1/storage-locations` | List active storage locations | Public |
| `GET /api/v1/admin/storage-locations` | List active and inactive storage locations | ADMIN |
| `GET /api/v1/admin/storage-locations/{id}` | Read a storage location | ADMIN |
| `POST /api/v1/admin/storage-locations` | Add a storage location | ADMIN + CSRF |
| `PUT /api/v1/admin/storage-locations/{id}` | Update storage location details/active state | ADMIN + CSRF |
| `DELETE /api/v1/admin/storage-locations/{id}` | Deactivate storage location without deleting custody references | ADMIN + CSRF |
| `GET /api/v1/reports/mine` | List own reports with optional kind/status filter | Authenticated |
| `GET /api/v1/reports/{reportId}` | Read own report, including confidential details | Owner |
| `PUT /api/v1/reports/{reportId}` | Edit an eligible own report | Owner |
| `DELETE /api/v1/reports/{reportId}` | Soft-withdraw an eligible own report | Owner |
| `POST /api/v1/reports/{reportId}/recovery` | Mark own lost item recovered and record history | Owner |
| `GET /api/v1/admin/reports` | Paginated moderation queue with kind/status filters | ADMIN |
| `GET /api/v1/admin/reports/{reportId}` | View report details, including private identifiers, for moderation | ADMIN |
| `PATCH /api/v1/admin/reports/{reportId}/moderation` | Apply a validated moderation transition and reason | ADMIN |
| `POST /api/v1/claims` | Submit ownership details for a published available found item | Authenticated + CSRF |
| `GET /api/v1/claims` | Paginated list of own claims with optional status | Authenticated |
| `GET /api/v1/claims/{claimId}` | Read own claim, status history, responses, and evidence metadata | Claimant |
| `POST /api/v1/claims/{claimId}/cancel` | Cancel an eligible own claim | Claimant + CSRF |
| `POST /api/v1/claims/{claimId}/responses` | Respond to a request for additional information | Claimant + CSRF |
| `POST /api/v1/claims/{claimId}/evidence` | Upload validated private claim evidence | Claimant + CSRF |
| `GET /api/v1/claims/{claimId}/evidence/{evidenceId}` | Download own private evidence | Claimant |
| `GET /api/v1/admin/claims` | Paginated administrator review queue | ADMIN |
| `GET /api/v1/admin/claims/{claimId}` | Read claim details for review | ADMIN |
| `PATCH /api/v1/admin/claims/{claimId}/status` | Request information, start review, approve, or reject with transition checks | ADMIN + CSRF |
| `GET /api/v1/admin/claims/{claimId}/evidence/{evidenceId}` | Download private evidence for review | ADMIN |
| `GET /api/v1/admin/found-reports/{reportId}/safekeeping` | Read current safekeeping and custody/availability histories | ADMIN |
| `POST /api/v1/admin/found-reports/{reportId}/safekeeping/events` | Append a validated deposit or transfer custody event | ADMIN + CSRF |
| `PATCH /api/v1/admin/found-reports/{reportId}/safekeeping/availability` | Change between AWAITING_STORAGE and AVAILABLE with a reason | ADMIN + CSRF |
| `GET /api/v1/matches` | Paginated current matches involving the signed-in user's reports | Authenticated |
| `GET /api/v1/matches/{suggestionId}` | Read an own-report match and public-factor explanations | Report owner |
| `POST /api/v1/matches/{suggestionId}/dismiss` | Hide one suggestion for this user | Report owner + CSRF |
| `GET /api/v1/admin/matches` | Paginated match-review queue with strength/status filters | ADMIN |
| `GET /api/v1/admin/matches/{suggestionId}` | Read match snapshots and factor explanations | ADMIN |
| `PATCH /api/v1/admin/matches/{suggestionId}/review` | Confirm/dismiss a current suggestion with reason | ADMIN + CSRF |
| `GET /api/v1/admin/matching/settings` | Read score thresholds and matching weights | ADMIN |
| `PUT /api/v1/admin/matching/settings` | Update potential/strong score thresholds | ADMIN + CSRF |
| `GET /api/v1/handovers/mine` | Paginated list of the claimant's handovers | Authenticated |
| `GET /api/v1/handovers/{handoverId}` | Read a handover only for its claimant | Claimant |
| `POST /api/v1/admin/handovers` | Schedule collection for an approved claim | ADMIN + CSRF |
| `GET /api/v1/admin/handovers` | Paginated handover history with outcome filter | ADMIN |
| `GET /api/v1/admin/handovers/{handoverId}` | Read handover and transition history | ADMIN |
| `PATCH /api/v1/admin/handovers/{handoverId}/cancel` | Cancel a scheduled handover with reason | ADMIN + CSRF |
| `PATCH /api/v1/admin/handovers/{handoverId}/complete` | Confirm physical collection and update custody/item state | ADMIN + CSRF |
| `GET /api/v1/notifications` | Page the signed-in user's inbox with optional unread filter | Authenticated |
| `GET /api/v1/notifications/unread-count` | Count the signed-in user's unread notifications | Authenticated |
| `GET /api/v1/notifications/{notificationId}` | Read one notification owned by the signed-in user | Authenticated |
| `PATCH /api/v1/notifications/{notificationId}/read` | Mark one owned notification read | Authenticated + CSRF |
| `POST /api/v1/notifications/read-all` | Mark all of the signed-in user's unread notifications read | Authenticated + CSRF |
| `GET /api/v1/admin/analytics/overview` | Read workflow and item-state totals | ADMIN |
| `GET /api/v1/admin/analytics/reports-by-category` | Published report counts by category | ADMIN |
| `GET /api/v1/admin/analytics/reports-by-status` | Report counts by publication status | ADMIN |
| `GET /api/v1/admin/analytics/claims-by-status` | Claim counts by status | ADMIN |
| `GET /api/v1/admin/analytics/handovers-by-outcome` | Handover counts by outcome | ADMIN |
| `GET /api/v1/admin/analytics/activity` | Daily activity series for 7–90 days | ADMIN |
| `GET /api/v1/admin/audit-logs` | Paginated audit timeline with action/resource/actor/date filters | ADMIN |
This is 80 implemented REST endpoint routes, plus an authenticated STOMP endpoint at `/api/v1/ws` (JWT cookie or bearer handshake; subscribe to `/user/queue/notifications`). Additional planned REST endpoints include archive/expiry and remaining user administration. OpenAPI and the final design report will be expanded as those contracts are implemented.

## 6. Frontend direction and user journeys

### Approved visual direction (implementation deferred)

Working concept: **“The Found Desk”** — a campus property desk presented like a thoughtfully curated notice/archive board, not a generic admin template. Use warm off-white surfaces, deep ink/forest text, one restrained amber accent, clear typographic hierarchy, location/date labels, and strong item photography. Keep motion subtle and respect reduced-motion settings.

Proposed page layouts:

1. **Public home/browse:** prominent “Lost / Found” switch, search field, recent-item visual grid, category/location filters, clear privacy-safe summaries.
2. **Results:** responsive photo cards, filter chips and sort controls; mobile filter drawer; pagination and useful empty/loading/error states.
3. **Item detail:** image and report facts beside date/location/status; visible match context where authorized; claim action separated from private evidence form.
4. **Report flow:** short guided form with lost/found-specific fields, privacy explanation beside confidential details, image preview, validation, and confirmation.
5. **User space:** active reports, match suggestions, claim-progress timeline, notifications and quick actions; activity-focused rather than repetitive metric tiles.
6. **Staff/admin review:** prioritised claim/report queue, protected evidence panel, decision/request-more-information actions with reasons, custody/handover record.
7. **Analytics:** responsive charts backed by API results, date/category filters, and accessible text summaries.

At narrow widths, replace wide tables with cards, collapse navigation, keep touch targets comfortable, and make charts and forms usable without horizontal scrolling. Every control must have a real API-backed action.

### Main end-to-end workflow

Register → sign in → submit lost or found report → search or receive explainable match → submit private claim → authorized review/request/decision → coordinate collection → record physical handover → notify users → retain status/audit history and archive per configured policy.

For finder-held items, the finder may provide verification/release within the configured workflow. For unattended points and designated offices, route actions to the configured responsible staff. Never assume a police process is integrated.

## 7. Development and verification roadmap

The approved foundation is verified. Continue with the backend incrementally; do not begin frontend integration until backend contracts and feature tests are stable.

| Phase | Work and exit evidence | Status |
|---|---|---|
| 1 — Requirements | Confirm topic/team, finish SRS, use cases, requirements matrix, policy assumptions | SRS with five use cases complete; topic/team/student IDs still pending |
| 2 — Design | Approve MySQL/schema/DFDs/API; ERD, 3NF review, architecture, ≥5 wireframes, state transitions, threat/privacy review | Design report with 3-tier/ERD/state diagrams and six wireframes complete; final approval pending |
| 3 - Database | MySQL/InnoDB migrations, constraints, seed/config data, schema setup docs | V1-V9 freshly applied and verified on MySQL 8.4, including schema/seed metadata and history checks |
| 4 - Backend | Auth, CRUD/search, claims, storage/handover, notifications, analytics, audit, OpenAPI | Auth, reports, reference data, claims/evidence, matching, safekeeping, handover, REST/WebSocket notifications, analytics, and audit implemented and tested; OpenAPI remains |
| 5 — Frontend | Approved visual design, pages, API integration, responsive/accessibility/loading/error states | Found Desk SPA implemented; production build passes; core journeys browser-verified; formal mobile/accessibility audit pending |
| 6 — Integration | Run full user-to-handover workflow; verify authorization, privacy, DB history and real-time fallback | Backend claim-to-collection passes integration tests; SPA claim-to-collection with second-administrator approval and a live WebSocket toast were verified in the browser |
| 7 — Testing | ≥15 honest functional cases, ≥5 meaningful unit tests, integration tests, bug log and screenshots | Backend integration/unit suites pass 59/59; SPA manually browser-tested including live push, photos, university profile, and staff routes; screenshot pack added; automated UI/E2E remains |
| 8 — Bonus | Secure uploads, database-backed charts, authenticated WebSocket, mobile-responsive UI | Private evidence upload/download, charts, authenticated WebSocket, and responsive UI implemented; tablet/phone verification remains |
| 9 — Deployment | Persistent MySQL/files, secrets via environment, HTTPS/CORS, working public URL; externally test signup, reports, search, uploads, claims, and notifications | In scope; not started |
| 10 — Submission | SRS, design/test reports, presentation, README/source ZIP, rehearsal and live demo | SRS/design/test/API/presentation documents and screenshot pack complete; partner contributions, ZIP, and rehearsal pending |

### Implementation checklist (all unchecked until verified)

**Requirements and design**

- [ ] Confirm T-13 topic availability, team identities, student IDs, and real contribution split.
- [x] Approve the revised MySQL/InnoDB model and D8/F50/F52 DFD changes.
- [x] Complete the English SRS and at least three detailed use cases.
- [x] Complete the hand-maintained API reference, 3-tier architecture, ERD/3NF notes, and at least five wireframes.
- [ ] Generate an OpenAPI specification from the API reference/controllers.
- [x] Define configurable storage, matching, affiliation-verification, and administrator bootstrap settings; expiry policy/automation remains.

**Database and backend**

- [x] Apply and verify MySQL migrations, reference seeds, FKs, indexes, unique constraints, and generated handover uniqueness on a clean schema.
- [ ] Implement application-level archival/expiry transitions and retention workflow.
- [x] Implement registration/login/logout, BCrypt/JWT, secure one-time initial-admin provisioning, CSRF, token revocation, and role authorization.
- [x] Implement report CRUD, moderation, combined search/filter/pagination, and lost-recovery history.
- [x] Implement category/location admin CRUD with soft-deactivation and current-user display-name updates.
- [x] Implement explainable rule-based matching using D8, versioned factors, thresholds, review history, and user-specific dismissals.
- [x] Implement claim submission, private evidence, claimant responses, admin review/decisions, and claim/item state history.
- [x] Implement admin storage-location CRUD, safekeeping custody events, availability transitions, and preserved history.
- [x] Implement scheduled/cancelled/completed handovers, concurrent single-non-cancelled/single-completed enforcement, collection confirmation, and custody history.
- [x] Implement notifications and user-facing notification delivery/read APIs through REST polling.
- [x] Implement analytics queries and a filterable admin audit history.
- [x] Implement authenticated WebSocket notification destinations with the existing REST polling fallback.
- [x] Document and validate at least 12 REST endpoints with request/response/status/auth details.

**Frontend, testing, bonus, and delivery**

- [x] Build the approved Found Desk experience with working API-integrated public, user, staff, and admin screens.
- [x] Implement and test private claim-evidence upload/download; item-photo upload and production durable storage remain.
- [x] Connect responsive charts to real backend/database statistics.
- [ ] Verify tablet and phone layouts and complete a formal keyboard/accessibility audit (desktop 1280px browser check passed; loading/error/empty states implemented).
- [x] Complete ≥15 backend API functional integration cases and ≥5 unit tests; broader automated UI/E2E tests remain.
- [x] Add and run at least 5 meaningful unit tests (6 authentication unit tests pass).
- [ ] Deploy frontend, API, persistent MySQL, and persistent file storage; obtain and externally verify the public HTTPS URL.
- [ ] Finish README, SRS, design/test reports, screenshots, presentation, source ZIP, and live-demo rehearsal.
- [x] Create and verify the private repository under `chaimae101`; all completed milestones to date are pushed.
- [ ] Invite the partner only after the user provides their GitHub username.
- [x] Review intended files/diff and scan for `.env`, secrets, credentials, private evidence, and unintended data before the first push.
- [ ] Continue reviewing each milestone diff and scanning for secrets before pushes.
- [ ] Maintain 20+ authentic, tested milestone commits with genuine contributions from both students.

### Full-system functional-test plan (still in progress)

The eventual functional suite covers registration/duplicate email, valid/invalid login, logout, role denial, lost/found creation and edits, withdrawal/recovery, combined filters/pagination, public/private separation, report photos, matching, claims/evidence privacy, review/request/approve/reject, handover uniqueness, custody, notifications, analytics, audit, archival, and mobile layouts. The backend has 39 integration tests (including the WebSocket push and demo seed) and 11 unit tests, and the full suite passes 59/59. The SPA's core journeys were manually browser-verified through claim-to-collection with a second administrator, a live notification push, report photos, university profile, and staff/administrator route separation; automated UI/E2E tests, expiry, and formal accessibility checks remain.

Six authentication unit tests and five matching-scorer unit tests pass. Claim transition and report-lifecycle rules currently have integration coverage; additional isolated service unit tests remain useful.

### Tests executed for this milestone

- `python -m unittest database.test_migrations -v` - **15 passed**; migration tables match the ERD and schema snapshot through V8.
- `docker compose config --quiet` — **passed** with local validation-only environment values.
- Flyway fresh-schema verification - **8 migrations applied from empty schema** on MySQL 8.4.13 to `lost_found_v8_fresh_20261211`.
- `docker compose --profile test run --rm backend-test` - **59 passed, 0 failed, 0 errors** (3 admin insights, 2 account integration, 8 auth integration, 6 auth unit, 5 claims/safekeeping integration, 9 database foundation, 1 demo seed, 5 handover, 4 matching, 3 notification REST, 2 notification WebSocket, 5 scorer unit, 6 report integration).
- `docker compose --profile test run --rm backend-test mvn -Dtest=NotificationIntegrationTest test` - **3 passed, 0 failed, 0 errors**; claim submission/decision, handover schedule/cancel/complete, report moderation, and confirmed-match notifications, plus ownership, unread counts, read/read-all idempotence, pagination validation, and private-data separation.
- `docker compose --profile test run --rm backend-test mvn -Dtest=AdminInsightsIntegrationTest test` - **2 passed, 0 failed, 0 errors**; overview counters, category/status/outcome breakdowns, filled 7-day activity series, admin-only access, audit action/resource/actor/date filters, actor display names, and invalid-filter handling.
- `docker compose --profile test run --rm backend-test mvn -Dtest=NotificationWebSocketIntegrationTest test` - **2 passed, 0 failed, 0 errors**; authenticated STOMP connection, after-commit claim-decision push to the correct recipient, and rejection of a handshake without a token.
- Browser live-push verification - after the SPA connected to `/api/v1/ws` (HTTP 101), a moderation action triggered a toast and unread badge update within seconds without waiting for the 60-second polling fallback.
- `cd frontend && npm run build` - **passed** (`vue-tsc` type check plus Vite production build, 2,356 modules transformed).
- Browser verification against the real API on `http://localhost:5173` - registration/login, lost and found notice creation, moderation, public browse/detail, private claim submission, match explanation, notification read-all, second-administrator claim approval, collection scheduling/completion, safekeeping custody display, analytics charts, and audit filters. No uncaught page errors were observed after the CSRF fix.
- Fixed an integration defect found during browser testing: the CSRF cookie was scoped to `/api/v1` and could not be read by the SPA; it is now scoped to `/` and state-changing browser requests succeed. The backend suite was rerun after the change and passes 52/52 on a clean schema.
- The earlier Flyway runner logged MySQL RSA public-key retrieval retries. Local Docker JDBC URLs now allow public-key retrieval only on the isolated development network; the clean-schema migration run then completed successfully. Production must override this with TLS certificate/hostname verification.
- MySQL version 8.4.13. Fresh V1-V9 schema: 32 application tables plus Flyway history; V9 adds university affiliation fields, verification metadata, verified campus locations, a valuable flag, and staff storage assignments. Reference seeds include 3 roles, 6 categories, 3 arrangements, 10 demonstration locations, 3 storage locations, and matching thresholds 45/75, with no users, reports, matches, claims, or handovers.
- An earlier full Maven run found one regression in direct access after a user's personal match dismissal; the access check and test were corrected, and the final full-suite rerun passed 47/47.
- Local Compose smoke check - GET /api/v1/auth/csrf returned HTTP 204; GET /api/v1/categories and GET /api/v1/items returned HTTP 200 on loopback.
- Post-test cleanup query — **0** synthetic users/reports, matches/factors/dismissals/review histories, claims/responses/evidence, handovers/status histories, custody events, or private evidence files remain in the test database.
- First Spring/MySQL run had **1 test assertion failure** because Spring translated MySQL CHECK error 3819 to `UncategorizedSQLException`, not `DataIntegrityViolationException`. The assertion was corrected to verify MySQL error 3819; the complete suite was rerun and passed 7/7.
- Auth development had initial compile/context setup failures; imports, dependency configuration, and the explicit BCrypt encoder were corrected before the final 21/21 run.

## 8. Git, GitHub, and submission plan

- Git is installed; foundation commits b7a9c2c, 26db0dd, b333ad5, auth commit ba0243e, report milestone a78522b, profile/reference-data milestone 807e13c, claims/safekeeping implementation cb0abc4, matching/handover implementation 4ef6eed, notification implementation 1535b99, admin insights implementation a422220, CSRF fix d668740, frontend implementation c030c33, and WebSocket push a37a91c are pushed to origin/main.
- The requested owner is the user's personal account, [`chaimae101`](https://github.com/chaimae101). `gh` is installed at `C:\Program Files\GitHub CLI\gh.exe` (not on `PATH`); invoking it by full path confirmed the active account and HTTPS protocol.
- Created and verified the private repository https://github.com/chaimae101/university-lost-and-found-system under chaimae101; all implementation milestones through a37a91c are pushed, followed by this documentation update.
- The project directory and initial file list were reviewed before creation. Continue reviewing diffs and secret scans before every push. Never make the repository public or force-push without approval.
- Auth push ba0243e added token revocation, authentication, user/admin authorization, tests, and setup documentation.
- Previous milestone pushes passed staged-file secret/path review. `.env`, `backend/target/`, private evidence, dependencies, and build outputs are not tracked.
- Once the partner's GitHub username is provided, invite that account as a collaborator on the private repository; do not guess the username or grant access to another account.
- Before each milestone push, review the exact committed file list, clean Git status, and secret-scan result; push completed and tested work.
- Use `main` for stable releases and feature branches (optionally `develop` if both students can maintain it). Commit real, reviewed milestones only; push only completed, tested changes.
- Keep secrets and `.env` files out of Git; commit `.env.example`, migrations, tests, diagrams, and documentation.
- Build toward 20+ meaningful commits through actual work (requirements/design, schema, auth, report CRUD, search, uploads, matching, claims, custody/handover, notifications/WebSocket, analytics, UI, tests, docs, deployment). Do not manufacture history or student contributions.
- Final ZIP should follow the teacher’s requested naming pattern `StudentID1_StudentID2_T-13.zip` once topic and IDs are confirmed.
- Add open-source citations and a plain-language explanation of implementation choices. Both students should be able to explain schema, API permissions, matching, UI workflows, tests, and deployment.

## 9. Risks and dependencies

| Risk/dependency | Response |
|---|---|
| Topic T-13 may already be taken | Confirm topic uniqueness with the instructor. |
| Partner identity/contribution is unknown | Confirm partner and divide work transparently; both contribute genuine commits. |
| No approved university SSO/email verification mechanism | Keep verification optional/configurable; do not claim affiliation proof from an ID field alone. |
| Campus locations, storage rules, and expiry period are not confirmed | Make them configurable and document assumptions; do not hardcode police or office policy. |
| Private evidence and images are sensitive | Enforce per-resource authorization, separate public images from private evidence, and test direct-URL access. |
| Another local MySQL instance already listens on port 3306 | Leave that process untouched; use the isolated project container on port 3307 and its own named data volume. |
| Local MySQL connector initially could not retrieve the server RSA public key | Local Docker JDBC URLs now enable retrieval only for the isolated development network; production must use verified TLS and override the URL. |
| Java/Maven versions are not ready for host builds | Java 8 is the active `JAVA_HOME`, JDK 26 is also installed, and Maven is absent. The isolated verification runner uses a Maven/Java 21 container; add a reproducible local Maven Wrapper before backend development grows. |
| Partner's GitHub username is not yet provided | Do not invite a collaborator until the user supplies and confirms the username. |
| Cloud account/provider and budget are unknown | Decide before deployment; do not expose a public service until the user approves the deployment and reviews what will be exposed. |
| Teacher’s “default admin credentials” wording | README documents the tested one-time bootstrap endpoint. The operator chooses the first password; it is BCrypt-hashed, the bootstrap secret is never committed, and no reusable default password is published. |
| Existing diagrams had unresolved store/status boundaries | Revised D8 match-store, state ownership matrix, and Mermaid DFD/ERD proposals are in `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`; original supplied archive is preserved unchanged. |
| AI assistance is allowed only as help; students must understand the work | Keep scope explainable, review generated code together, cite external code/assets, rehearse Q&A. |

## 10. Current delivery status

The database, authentication, report/search, profile, and category/location administration APIs are implemented and tested. Next proceed to claims/evidence, storage/handover, notifications, and analytics. Frontend and all bonus features remain in scope. No public deployment has been made.

## 11. Reliability hardening follow-up (2026-12-15)

The earlier delivery note above is retained as historical context. The implemented full-stack
application now includes the following reliability work:

- **Dataset hygiene:** `database/demo_seed.sql` leaves `8009` (calculus textbook with handwritten
  notes) published and publicly searchable while keeping its private identifier private; historical
  match snapshots are marked non-current and notification links reference current eligible records.
- **Database:** V10 adds per-recipient notification dedupe keys, one-current-pair uniqueness, the
  characteristic matching factor/weight, calibrated `rules-v2` defaults, and a reconciliation setting;
  `schema.sql`/`seed.sql` snapshots and 17 migration/design checks are updated.
- **Backend:** characteristic/word-form scoring, threshold-only persistence, stale-safe lists,
  post-commit fresh-transaction recomputation, startup/admin reconciliation, idempotent notification
  creation, word-form/expiry-aware public search, row-locked moderation with required rejection reason
  and claim/reservation guards, and recovered-lost edit/withdraw locks.
- **Frontend:** event-aware notification deep links with query-driven auto-open for matches, claims,
  admin claims, and owned reports; updated specific local Unsplash/Pexels item fallback photography
  and credits.
- **Verification:** 74 backend tests pass on the isolated `lost_found_test` database (including a
  dedicated WebSocket duplicate-push test), 17 migration/design checks pass, the frontend production
  build passes, and browser checks confirmed homepage search/imagery and exact notification deep
  links. See `docs/testing/TEST_REPORT.md` and `docs/testing/RELIABILITY_QA.md`.
- **Contribution tracking:** all commits so far, including the new work, are authored under
  `chaimae101 <chaimaabouhas@gmail.com>`. The revised contribution-planning distribution is recorded
  in `docs/CONTRIBUTION_PLAN.md`: Chaima Abouhas (Team Leader, backend integration, matching engine,
  report lifecycle, claims, recovery workflows, notifications, security, and reliability
  improvements) 20; Bouchra Ouakili (requirements, SRS, architecture, database design, ERD, and
  technical documentation) 13; Ilyass Ougaaddi (frontend development, UI, navigation, API
  integration, dashboards, and presentation) 12; Ghita Sadek (testing, QA, regression testing, bug
  tracking, and test documentation) 11; total 56. These are planning counts only, kept separate from
  actual Git authorship; other members' Git identities are not to be used until explicitly
  authorized by the user.
- **Push status:** local only; the two earlier unpushed commits (`0a24e7b`, `69a463a`) and the new
  commits have not been pushed yet. GitHub connectivity must be rechecked and approval obtained
  before any push.
