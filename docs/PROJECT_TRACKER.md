# University Lost and Found Management System — Project Tracker

**Status:** Foundation database verification is complete on a clean MySQL 8.4 schema. The next proposed phase is backend feature implementation; no business workflows are implemented yet.
**Audit source:** `C:\Users\chaim\OneDrive\Desktop\software.zip`
**Project root:** `university-lost-and-found-system/` (created for this audit; separate from the unrelated thesis files in the workspace root)
**Last reviewed:** 2026-12-09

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
| Database | Flyway V1 and V2 applied successfully to fresh schema `lost_found_clean_verification` on MySQL 8.4.13. It contains 26 application tables, 42 foreign-key relationships, 85 indexes (14 non-primary unique), 20 CHECK constraints, Flyway history, and expected reference rows. |
| Application | Minimal Spring Boot JDBC/Flyway foundation connects to MySQL. No lost-and-found business API workflows or frontend are implemented. |
| Tests | Eight static migration-contract tests, Compose validation, and seven Spring/MySQL integration tests pass on the clean verification schema. |
| Git | The unrelated workspace root is not a Git repository. The isolated project repository is on `main` with `origin`; foundation commit `b7a9c2c` is local only. The nested Sokoban repository is unrelated and is not reused. |
| GitHub | `gh` is installed at `C:\Program Files\GitHub CLI\gh.exe` (not on `PATH`) and verified as `chaimae101`; HTTPS is active. The private repo is under that account. No files have been pushed. |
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
- **Initial administrator:** the README will meet the initial-admin setup requirement through secure, per-install, one-time credential provisioning, not a reusable public password.
- **Bonus scope:** secure uploads, database-backed charts, authenticated WebSocket notifications, responsive layouts, and cloud deployment with an externally verified public URL all remain in scope.
- **GitHub:** the requested owner is `chaimae101`; the private repository is created and verified under that account. First push remains gated on staged-file review and user approval.

## 2. Teacher requirement traceability

Source is the teacher’s presentation unless marked “project baseline” (the supplied progress report) or “student brief” (the detailed requirements provided in this conversation). Status is **Not started** until implementation and evidence exist.

| ID | Requirement and category | Proposed implementation / module | Verification and evidence | Status |
|---|---|---|---|---|
| T-01 | **Mandatory:** separate frontend and backend; REST communication; no server-rendered templates (slides 2, 5) | Vue single-page frontend calling a versioned JSON REST API | Architecture diagram; browser network/API tests | Not started |
| T-02 | **Mandatory:** approved/recommended stack choices (slide 5) | Approved: Vue 3 Composition API + TypeScript; Spring Boot + Java; MySQL | Build/version checks; setup documentation | Approved |
| T-03 | **Mandatory:** registration, login, logout; JWT and BCrypt (slides 5–6) | Auth module; BCrypt password encoder; expiring JWT in secure cookie; server-side logout/revocation strategy | Auth unit/API tests; no plaintext/hash in responses | Not started |
| T-04 | **Mandatory:** at least two roles (slide 6) | Extensible user-role mapping: user, staff, admin | Role-protected API tests for allowed and denied actions | Not started |
| T-05 | **Mandatory:** at least three business modules with full CRUD (slide 6) | Reports, user/profile administration, categories/configuration; scoped update/archive rules | CRUD endpoint and UI tests per module | Not started |
| T-06 | **Mandatory:** at least 12 documented REST endpoints (slides 6, 8) | OpenAPI plus API table; proposed API list in §5 | OpenAPI validation; endpoint test results | Not started |
| T-07 | **Mandatory:** complete UI navigation, forms, and error handling (slides 6, 8) | Public browse, report/claim journeys, user area, staff/admin workflows | End-to-end test report and screenshots | Not started |
| T-08 | **Mandatory:** SQL DB, 3NF, at least 5 related tables, enforced foreign keys (slides 5–6) | MySQL/InnoDB, normalized schema, migrations and referential constraints | DDL review, migration test, ERD/schema comparison | Verified on MySQL 8.4.13 |
| T-09 | **Mandatory:** search or filter in a module (slide 6) | Combined lost/found search with category, place, date, and status filters | API and UI tests including combined filters and pagination | Not started |
| T-10 | **Mandatory:** JWT-protected routes, no plaintext passwords (slide 6) | Backend authorization, password hashing, safe errors, privacy controls | Security/authorization tests and code review | Not started |
| T-11 | **Mandatory:** meaningful names, no dead code, comments where useful (slide 6) | Small modules, linting, review, comments on non-obvious rules | Review checklist and lint/test output | Not started |
| T-12 | **Mandatory:** correct 4xx/5xx error handling (slide 6) | Consistent API error format and centralized exception mapping | Invalid-input, forbidden, missing-resource, and server-error tests | Not started |
| T-13 | **Mandatory:** frontend loading states and graceful errors (slide 6) | Reusable loading, retry, empty, success, and error states | Browser workflow tests/screenshots | Not started |
| T-14 | **Mandatory:** usable responsive UI at 1280px minimum desktop width (slide 6) | Responsive layout tested at 1280px and smaller breakpoints | Browser checks at 1280, tablet, and phone widths | Not started |
| T-15 | **Mandatory:** at least 15 functional cases and 5 unit tests (slides 6, 8) | Traceable functional suite plus unit tests for business rules | Honest pass/fail report with actual output and evidence | Not started |
| T-16 | **Mandatory:** at least 20 meaningful commits; both partners contribute (slides 5–6, 8) | Genuine milestone commits; both students’ real work represented | `git log`, contribution review, remote history | Not started |
| T-17 | **Mandatory deliverable:** SRS, including overview, roles, functional/nonfunctional requirements, ≥3 use cases, glossary (slide 7) | `docs/SRS/` in English; refine supplied baseline and cite source diagrams | SRS review against rubric; final ZIP | Not started |
| T-18 | **Mandatory deliverable:** design report with 3-tier diagram, ERD, API table, ≥5 wireframes (slide 7) | `docs/system-design/`; diagrams must match implementation | Document/schema/API/UI consistency review | Not started |
| T-19 | **Mandatory deliverable:** test report with plan, ≥15 functional cases, unit results, bug severity/fix status (slide 7) | `docs/testing/` with unedited results and evidence | Compare report to executed tests and bug log | Not started |
| T-20 | **Mandatory deliverable:** English presentation, demo screenshots, architecture, challenges, team contributions (slides 7, 9–10) | Presentation prepared after the application works; live 10-minute demo + Q&A | Rehearsal checklist; both students explain the full system | Not started |
| T-21 | **Mandatory deliverable:** README, full source, `frontend/`, `backend/`, `database/schema.sql`, setup and initial admin guidance (slide 7) | Root README, example environment file, setup/migration guide | Fresh-clone setup rehearsal; no secret/default password committed | Not started |
| T-22 | **Mandatory process:** follow requirements → design → development → testing → presentation; build DB → backend → frontend (slides 3, 11) | Incremental phase gates; agree API contract before frontend integration | Phase approvals and milestone evidence | Not started |
| T-23 | **Mandatory academic practice:** topic uniqueness; English documents/defense; honest AI/open-source use; both students understand system (slides 4, 10–11) | Topic T-13 proposed; explainable implementation; cite reused code/assets; record genuine contributions | Instructor/topic confirmation; Q&A preparation; README citations | Awaiting confirmation |
| B-01 | **Bonus (+5):** public cloud deployment (slides 5, 8; student brief) | Deploy frontend, API, persistent MySQL and persistent object storage; HTTPS/configured CORS | Verify public URL and live signup/report/search/claim/upload flows | In scope; not started |
| B-02 | **Bonus feature:** secure image/file upload (slide 8) | Validated image types/size/content, safe generated names, private evidence access, cloud-compatible object storage | Valid/invalid upload tests; privacy and persistence checks | Not started |
| B-03 | **Bonus feature:** charts (slide 8) | Responsive charts backed by analytics API and SQL aggregates | Compare chart values with API/database results | Not started |
| B-04 | **Bonus feature:** WebSocket (slide 8) | Authenticated user-specific notifications; polling fallback; no sensitive payload broadcast | Connection/auth/authorization/reconnect tests | Not started |
| B-05 | **Bonus feature:** mobile-responsive UI (slide 8) | Responsive browsing, forms, cards, navigation, and charts | Verify desktop/tablet/mobile layouts | Not started |

The brief’s additional scope (claims/evidence privacy, rule-based matching, status history, notifications, safekeeping, handover, audit, analytics, expiry/archive) is captured in the proposed design below. These are project goals, not items claimed to have been explicitly listed in every teacher slide.

## 3. Decisions needed before implementation

1. Database verification is complete against the approved model on a clean MySQL 8.4.13 schema.
2. Confirm topic T-13 is available/approved and provide both student names/IDs and the partner’s role.
3. Repository name and local directory are confirmed: `university-lost-and-found-system` at `C:\Users\chaim\OneDrive\Documents\Default Project\university-lost-and-found-system`. The empty private remote is `https://github.com/chaimae101/university-lost-and-found-system.git`; ownership and visibility are verified. No files have been pushed.
4. Confirm the cloud account/provider and budget when deployment is planned. Cloud deployment and a verified public URL remain required project goals; neither is claimed yet.

## 4. Proposed architecture and project layout

### Technology proposal

- **Frontend:** Vue 3, Composition API, TypeScript, Vite, Vue Router, Pinia, Axios (or Fetch), custom responsive CSS, Lucide icons, and Chart.js.
- **Backend:** Java 21, Spring Boot REST API, Spring Security, BCrypt, JWT, Bean Validation, Spring Data JPA, and OpenAPI/Swagger.
- **Database:** MySQL 8.x using InnoDB with versioned Flyway migrations.
- **Real time:** authenticated STOMP/WebSocket notifications with ordinary REST polling as fallback.
- **Files:** local-only storage for development; S3-compatible object storage for production. The database stores metadata, not image binaries.
- **Testing:** JUnit 5/Spring test support and a frontend test runner plus documented end-to-end/API scenarios.

The frontend, backend, and visual direction are approved. MySQL is recommended in response to the student's preference; the revised database proposal awaits review.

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
| `match_suggestions`, `match_factors`, `match_dismissals` | Persist the lost/found report pair, versioned score snapshot, per-factor explanation, and user-specific dismissal. Resolves the DFD match-persistence ambiguity. |
| `claims`, `claim_evidence`, `claim_status_history` | Multiple claims per found item; private evidence; decision actor, reason, and status history. |
| `handover_records` | Each handover attempt and physical collection. A unique generated nullable key is populated only for completed handovers, enforcing at most one successful handover per found report while retaining cancelled/rescheduled attempts. |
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

### Proposed API outline

All endpoints use `/api/v1`, JSON, validation, consistent errors, pagination/filtering where relevant, and backend authorization. OpenAPI will be the authoritative detailed contract.

| Method and path | Purpose | Access |
|---|---|---|
| `POST /auth/register` | Register user | Public |
| `POST /auth/login` | Authenticate | Public |
| `POST /auth/logout` | End/revoke session | Authenticated |
| `GET /auth/me` | Current profile/roles | Authenticated |
| `PATCH /users/me` | Update own profile | Authenticated |
| `PATCH /users/me/password` | Change password | Authenticated |
| `GET /items` | Search public lost/found reports; combined filters/sort/page | Public |
| `GET /items/{id}` | View privacy-filtered report | Public or authorized |
| `POST /reports/lost` | Create lost report | User |
| `POST /reports/found` | Create found report | User/staff |
| `PATCH /reports/{id}` | Edit permitted own report | Owner/staff |
| `POST /reports/{id}/withdraw` | Withdraw/close report safely | Owner/staff |
| `POST /reports/{id}/images` | Upload public report image | Owner/staff |
| `GET /users/me/reports` | List own reports | User |
| `GET /users/me/matches` | View explainable match suggestions | User |
| `POST /items/{id}/claims` | Submit claim and private details | Authenticated claimant |
| `GET /users/me/claims` | Track own claims | Claimant |
| `GET /admin/claims` | Review queue | Staff/admin |
| `PATCH /admin/claims/{id}` | Request information/decide with reason | Authorized reviewer |
| `POST /claims/{id}/evidence` | Upload restricted evidence | Claimant, with policy checks |
| `GET /notifications` | List own notifications | Authenticated |
| `PATCH /notifications/{id}/read` | Mark own notification read | Authenticated |
| `PATCH /admin/items/{id}/storage` | Record arrangement/location/custody | Authorized staff |
| `POST /admin/items/{id}/transfers` | Record custody transfer | Authorized staff |
| `POST /admin/items/{id}/handovers` | Create the approved collection arrangement | Authorized staff/custodian |
| `POST /handovers/{id}/release-confirmation` | Record the finder/staff release | Authorized custodian |
| `POST /handovers/{id}/collection-confirmation` | Record claimant receipt; only then complete the handover | Approved claimant |
| `GET /admin/analytics` | Database-backed report and claim statistics | Staff/admin |
| `GET /admin/audit-logs` | Review significant actions | Admin |
| `GET /admin/users` and `PATCH /admin/users/{id}` | Manage/suspend accounts and roles | Admin |

This exceeds the 12-endpoint minimum as a design proposal; only implemented and tested endpoints will count in the final report.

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
| 1 — Requirements | Confirm topic/team, finish SRS, use cases, requirements matrix, policy assumptions | In progress: audit only |
| 2 — Design | Approve MySQL/schema/DFDs/API; ERD, 3NF review, architecture, ≥5 wireframes, state transitions, threat/privacy review | Revised design ready for approval |
| 3 — Database | MySQL/InnoDB migrations, constraints, seed/config data, schema setup docs | **Verified:** clean MySQL 8.4.13 migration, metadata/seed/constraint tests, handover uniqueness/concurrency and rollback tests |
| 4 — Backend | Auth/RBAC, reports/search, matching, claims/evidence, storage/handovers, notifications, analytics/audit, OpenAPI | Foundation JDBC/Flyway connection smoke passes; business API modules not started |
| 5 — Frontend | Approved visual design, pages, API integration, responsive/accessibility/loading/error states | Not started |
| 6 — Integration | Run full user-to-handover workflow; verify authorization, privacy, DB history and real-time fallback | Not started |
| 7 — Testing | ≥15 honest functional cases, ≥5 meaningful unit tests, integration tests, bug log and screenshots | Not started |
| 8 — Bonus | Secure uploads, database-backed charts, authenticated WebSocket, mobile-responsive UI | In scope; not started |
| 9 — Deployment | Persistent MySQL/files, secrets via environment, HTTPS/CORS, working public URL; externally test signup, reports, search, uploads, claims, and notifications | In scope; not started |
| 10 — Submission | SRS, design/test reports, presentation, README/source ZIP, rehearsal and live demo | Not started |

### Implementation checklist (all unchecked until verified)

**Requirements and design**

- [ ] Confirm T-13 topic availability, team identities, student IDs, and real contribution split.
- [ ] Approve the revised MySQL/InnoDB model and D8/F50/F52 DFD changes.
- [ ] Complete the English SRS and at least three detailed use cases.
- [ ] Complete the API contract/OpenAPI, 3-tier architecture, ERD/3NF notes, and at least five wireframes.
- [ ] Define configurable storage, matching, expiry, affiliation-verification, and administrator bootstrap settings.

**Database and backend**

- [x] Apply and verify MySQL migrations, reference seeds, FKs, indexes, unique constraints, and generated handover uniqueness on a clean schema.
- [ ] Implement application-level archival/expiry transitions and retention workflow.
- [ ] Implement registration/login/logout, BCrypt/JWT, secure one-time initial-admin provisioning, and role authorization.
- [ ] Implement report CRUD, moderation, combined search/filter/pagination, and state-transition histories.
- [ ] Implement explainable rule-based matching using D8, versioned factors, and user-specific dismissals.
- [ ] Implement claims, private evidence, review decisions, notifications, custody events, and single-completed-handover enforcement.
- [ ] Implement analytics queries, audit history, authenticated WebSocket destinations, and polling fallback.
- [ ] Document and validate at least 12 REST endpoints with request/response/status/auth details.

**Frontend, testing, bonus, and delivery**

- [ ] Build the approved Found Desk experience with working API-integrated public, user, staff, and admin screens.
- [ ] Validate file uploads and private-evidence access; use durable object storage in production.
- [ ] Connect responsive charts to real backend/database statistics.
- [ ] Verify desktop, 1280px, tablet, and phone layouts; test keyboard and error/loading/empty states.
- [ ] Run and record at least 15 functional tests and 5 meaningful unit tests; report real results and bugs.
- [ ] Deploy frontend, API, persistent MySQL, and persistent file storage; obtain and externally verify the public HTTPS URL.
- [ ] Finish README, SRS, design/test reports, screenshots, presentation, source ZIP, and live-demo rehearsal.
- [x] Create and verify the private repository under `chaimae101`; no source has been pushed.
- [ ] Invite the partner only after the user provides their GitHub username.
- [ ] Before each push, review intended files/diff and scan for `.env`, secrets, credentials, private evidence, and unintended data; obtain approval before the first push.
- [ ] Maintain 20+ authentic, tested milestone commits with genuine contributions from both students.

### Initial functional-test plan (not executed)

The eventual 15+ test cases should cover registration/duplicate email, valid/invalid login, logout, role denial, lost/found creation and edits, withdrawal, combined search filters, pagination, public/private data separation, valid/invalid image upload, matching explanation, claim submission, evidence privacy, review/request/approve/reject, handover uniqueness, custody history, notifications, analytics against database results, archival, and mobile layouts.

At least five unit tests should exercise password/validation rules, match score factors, claim transition rules, report lifecycle transitions, and permission checks. These are planned, not passed.

### Tests executed for this milestone

- `python -m unittest database.test_migrations -v` — **8 passed** on the latest run. Static checks also confirm ERD table names match DDL and revised DFD store/flow references are present.
- `docker compose config --quiet` — **passed** with local validation-only environment values.
- `docker compose --profile migration run --rm migrate` against fresh schema `lost_found_clean_verification` — **passed**. Flyway applied V1 and V2; output confirmed both migrations completed and schema version 2.
- The earlier Flyway runner logged MySQL RSA public-key retrieval retries. Local Docker JDBC URLs now allow public-key retrieval only on the isolated development network; the clean-schema migration run then completed successfully. Production must override this with TLS certificate/hostname verification.
- MySQL version — **8.4.13**. Clean schema contains 26 application tables, 42 foreign-key relationships, 85 indexes (14 non-primary unique), and 20 CHECK constraints, plus `flyway_schema_history`. Reference counts are roles 3, categories 6, storage arrangements 3, match factor types 5, settings 8, and no seeded user accounts.
- `docker compose --profile test run --rm -e DB_URL=<clean-schema JDBC URL> backend-test` — final run **7 passed, 0 failed, 0 errors**. It verified the Spring datasource/Flyway connection, migration history, table/index/FK metadata, reference data, FK/CHECK/unique rejection, one completed handover under duplicate and concurrent attempts, and transaction rollback.
- First Spring/MySQL run had **1 test assertion failure** because Spring translated MySQL CHECK error 3819 to `UncategorizedSQLException`, not `DataIntegrityViolationException`. The assertion was corrected to verify MySQL error 3819; the complete suite was rerun and passed 7/7.

## 8. Git, GitHub, and submission plan

- Git is installed; the verified foundation milestone is committed locally as `b7a9c2c` (`feat(database): add verified MySQL foundation and tests`) on `main`, with `origin` configured. No files have been pushed.
- The requested owner is the user's personal account, [`chaimae101`](https://github.com/chaimae101). `gh` is installed at `C:\Program Files\GitHub CLI\gh.exe` (not on `PATH`); invoking it by full path confirmed the active account and HTTPS protocol.
- Created and verified the **private** repository `https://github.com/chaimae101/university-lost-and-found-system`. It belongs to `chaimae101`; no source files have been pushed.
- The proposed project directory and initial file list were shown before creation. Keep all pushes behind the separate first-push file/diff/secrets review and user approval. Never make the repository public or force-push without approval.
- Candidate initial upload is limited to `.env.example`, `.gitattributes`, `.gitignore`, `README.md`, `compose.yaml`, `backend/pom.xml`, `backend/src/main/java/edu/university/lostfound/LostAndFoundApplication.java`, `backend/src/main/resources/application.yml`, `backend/src/test/java/edu/university/lostfound/DatabaseFoundationTest.java`, `database/README.md`, both `database/migrations/` SQL files, `database/schema.sql`, `database/seed.sql`, `database/sync_snapshots.py`, `database/test_migrations.py`, `docs/PROJECT_TRACKER.md`, and `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`. Reconfirm the staged list before pushing.
- The final staged-file scan found no `.env`, private evidence, dependencies/build output, common GitHub/cloud key, or private-key pattern. `.env` and `backend/target/` are excluded by `.gitignore`. Scan results and the exact file list must be shown again before the first push for user approval.
- Once the partner's GitHub username is provided, invite that account as a collaborator on the private repository; do not guess the username or grant access to another account.
- Before the first push, show the exact committed file list, clean Git status, and secret-scan result; push only after the user approves that review.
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
| Teacher’s “default admin credentials” wording | README will include explicit initial administrator creation/setup instructions and explain where the operator sets the first credentials. Provisioning is one-time, password is chosen privately and BCrypt-hashed, setup secret is not committed, and no reusable default password is published. |
| Existing diagrams had unresolved store/status boundaries | Revised D8 match-store, state ownership matrix, and Mermaid DFD/ERD proposals are in `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`; original supplied archive is preserved unchanged. |
| AI assistance is allowed only as help; students must understand the work | Keep scope explainable, review generated code together, cite external code/assets, rehearse Q&A. |

## 10. Approval gate

The database foundation is verified. No lost-and-found business workflows, frontend, cloud deployment, or public release have been implemented. The next proposed phase is backend feature work, beginning with secure account registration/authentication and role authorization, followed by report CRUD/search. The private remote remains empty until the user approves the reviewed first push.
