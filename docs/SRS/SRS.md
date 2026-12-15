# Software Requirements Specification

## University Lost and Found Management System

| Item | Value |
|---|---|
| Project | University Lost and Found Management System |
| Product name | The Found Desk |
| Version | 1.0 (course implementation baseline) |
| Date | 2026-12-11 |
| Team | Chaimae (implementation and documentation); partner contribution to be confirmed |
| Topic reference | T-13 (confirmation pending) |
| Repository | `https://github.com/chaimae101/university-lost-and-found-system` (private) |
| Stack | Vue 3 + TypeScript SPA; Spring Boot 4 / Java 21 REST API; MySQL 8.4 / InnoDB; Flyway |

## 1. Introduction

### 1.1 Purpose

This SRS defines the functional and non-functional requirements for a university-configurable lost
and found management system. It refines the supplied progress report and diagrams into a baseline
that matches the implemented software. It is intended for the course instructor, both project
students, and any maintainer who continues the project.

### 1.2 Scope

The system lets campus users publish lost and found notices, search public notices, receive
explainable match suggestions, submit private ownership claims with evidence, and collect approved
items through a documented physical handover. Designated staff moderate reports, review claims and
matches, manage custody, and inspect analytics and an audit trail. Private claim evidence and
private report identifiers are never exposed on public pages.

The current release implements the complete course workflow. It does **not** integrate university
single sign-on, police processes, payment, or cloud object storage, and no public deployment is
claimed.

### 1.3 Definitions and acronyms

| Term | Meaning |
|---|---|
| SPA | Single-page application |
| JWT | JSON Web Token, stored in an HttpOnly cookie for browser sessions |
| CSRF | Cross-Site Request Forgery protection token |
| Claim | A private request by a user asserting ownership of a found item |
| Custody event | Append-only record of deposit, transfer, release, or collection |
| Handover | Physical collection appointment and confirmation for an approved claim |
| Match suggestion | Advisory score and factor explanation linking a lost and a found report |
| Safekeeping arrangement | Finder-held, unattended collection point, or designated office/storage |
| D8 | Dedicated match-suggestion data store in the revised DFD |
| F50/F52 | Revised matching and handover processes in the design document |

### 1.4 References

- `docs/PROJECT_TRACKER.md` — requirements traceability, decisions, and evidence.
- `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md` — revised relational model and DFDs.
- `docs/system-design/DESIGN_REPORT.md` — architecture, ERD, API summary, wireframes.
- `docs/api/API_REFERENCE.md` — implemented REST contracts.
- `docs/testing/TEST_REPORT.md` — executed test evidence and bug log.
- `README.md` — setup, endpoint summary, and verification status.
- Teacher’s course presentation and supplied progress report (audit source recorded in the tracker).

### 1.5 Overview

Section 2 describes the product and user classes. Section 3 states functional requirements.
Section 4 covers external interfaces, Section 5 non-functional requirements, Section 6 data
requirements, Section 7 use cases, Section 8 acceptance criteria, and Section 9 the glossary and
assumptions.

## 2. Overall description

### 2.1 Product perspective

The product is a new, independent three-tier web application:

1. **Presentation tier:** Vue 3 SPA (“The Found Desk”) consuming a versioned REST API and an
   authenticated STOMP notification stream.
2. **Application tier:** Spring Boot REST API with Spring Security, BCrypt, JWT, CSRF, validation,
   JDBC repositories, matching, workflow, analytics, and audit services.
3. **Data tier:** MySQL/InnoDB with Flyway migrations, foreign keys, check constraints, generated
   uniqueness keys, and append-only history tables.

It is configurable for a university rather than hardcoded to one campus. NUIST is a reference
context only.

### 2.2 User classes

| Actor | Description | Main capabilities |
|---|---|---|
| Guest | Unauthenticated visitor | Browse/search published notices; view public item details; register/sign in |
| Registered user | Student or staff member | Create/update/withdraw lost or found notices; mark a lost item recovered; view own matches; submit claims and evidence; track claims, notifications, and collection appointments |
| Claimant | Registered user acting as a claimant | Submit private ownership evidence; respond to information requests; cancel eligible claims; view own collection appointment |
| Designated staff / administrator | Authorised reviewer | Moderate reports; review claims and evidence; request information; approve/reject; configure matching thresholds; review matches; manage custody/availability; schedule/cancel/complete handovers; view analytics and audit history |
| System | Scheduled/transactional behaviour | Enforce invariants; write history/audit rows; emit notifications after commit; compute analytics |

A user may be both a finder and a claimant over time; these are activities, not separate account
types. Administrators cannot review a claim they own or a handover in which they are claimant or
report owner.

### 2.3 Operating environment

- Modern desktop or mobile browser with JavaScript and cookies.
- Backend Java 21 runtime (containerised Maven build in development).
- MySQL 8.4-compatible server with InnoDB and UTC connection semantics.
- Docker Compose for local development; HTTPS termination and secure cookies required in
  production.

### 2.4 Constraints

- The frontend and backend are separate applications; no server-rendered page templates.
- The public API is versioned under `/api/v1`.
- The browser does not store bearer tokens; the JWT is an HttpOnly cookie and state-changing calls
  require CSRF.
- Private evidence uses a local filesystem provider for the course demonstration; production must
  replace it with durable private object storage.
- Evidence files are limited to PNG/JPEG/PDF, 5 MiB each, five files per claim.
- No claim, match, or moderation action may bypass the documented state machines.

### 2.5 Assumptions

- The university can configure categories, campus locations, storage locations, arrangements, and
  matching thresholds.
- The first administrator is provisioned once by an operator using a per-install secret and chosen
  password.
- Campus staff will verify ownership and physical identity at collection.
- Email verification, SSO, and external identity proof are not required for this release.

## 3. Functional requirements

Priority: **M** mandatory course scope, **S** supporting workflow, **B** bonus/extension.

### 3.1 Accounts and access

| ID | Priority | Requirement |
|---|---|---|
| FR-01 | M | A visitor can register with email, display name, and a password of at least 12 characters; passwords are stored only as BCrypt hashes. |
| FR-02 | M | A registered user can sign in and receive a short-lived JWT in an HttpOnly, SameSite cookie; sign-out revokes the token identifier. |
| FR-03 | M | The API supports at least the `USER` and `ADMIN` roles; all `/api/v1/admin/**` routes require `ADMIN`. |
| FR-04 | S | A signed-in user can read and update their display name/profile. |
| FR-05 | M | State-changing browser calls require a valid CSRF token; invalid tokens return 403. |
| FR-06 | S | The first administrator is provisioned once using a per-install secret; the setup cannot be replayed. |

### 3.2 Reports and moderation

| ID | Priority | Requirement |
|---|---|---|
| FR-07 | M | A user can create lost and found notices with title, public description, category, event time, location description, optional campus location, and private identifiers. |
| FR-08 | M | Found notices additionally record a storage arrangement and optional storage location; arrangements may require a location and/or custodian. |
| FR-09 | M | A user can list, read, update, and withdraw their own notices. |
| FR-10 | M | A lost notice can be marked recovered with an append-only recovery reason; recovered lost notices are locked against further edits or withdrawal. |
| FR-11 | M | The public can search non-expired published notices by kind, keyword (word-form and prefix tolerant), category, location, date range, pagination, and sort without seeing or searching private identifiers. |
| FR-12 | M | A staff member or administrator can move a notice through the publication states `SUBMITTED`, `IN_REVIEW`, `PUBLISHED`, `REJECTED`, `EXPIRED`, and `ARCHIVED`; rejection requires a reason; invalid transitions and moderation that would conflict with active claims/reserved/returned items return 409; the decision, actor, reason, audit record, and owner notification are persisted. |
| FR-13 | S | Public details show only public fields; an owner/admin sees private identifiers only through authorised routes. |

### 3.3 Matching

| ID | Priority | Requirement |
|---|---|---|
| FR-14 | S | The system computes explainable advisory matches using category, normalized title/description terms, distinguishing item characteristics, and supporting time/location signals, with configurable weights and thresholds; only matches at or above the potential threshold are persisted and notified. |
| FR-15 | S | Every suggestion exposes a score, strength (`POTENTIAL`/`STRONG`), immutable six-factor explanations (including characteristics), and a current-snapshot flag; at most one current snapshot exists per lost/found pair and algorithm version. |
| FR-16 | S | Report edits, moderation, recovery, and found-item eligibility changes re-evaluate matches after commit in a fresh transaction so concurrent or differently ordered publications converge; older snapshots remain stored but are not current, and legacy snapshots are reconciled automatically or on demand. |
| FR-17 | S | A user sees only suggestions involving their own reports and may dismiss a suggestion privately. |
| FR-18 | S | An administrator can filter, confirm, or globally dismiss a pending current suggestion with a reason; review history is append-only. |
| FR-19 | S | A match or confirmation never approves a claim, reserves an item, or records a return. |

### 3.4 Claims and evidence

| ID | Priority | Requirement |
|---|---|---|
| FR-20 | M | A signed-in user can claim a published, available found item they did not report, supplying a private submission of 20–4,000 characters. |
| FR-21 | M | One active claim per claimant/item is enforced in MySQL; rejected/cancelled claims may be resubmitted. |
| FR-22 | M | A claimant can list/read their claims, cancel only pending or information-requested claims, and respond to an information request. |
| FR-23 | M | A claimant can upload validated PNG/JPEG/PDF evidence and download only their own evidence; administrators can download for review. |
| FR-24 | M | A designated staff member or administrator can record a reasoned decision (`UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, `APPROVED`, `REJECTED`) with valid transitions and conflict-of-interest checks; student claim submissions remain separate from these staff decisions and do not alter item state. |
| FR-25 | M | Approval transactionally locks the claim/item, verifies the item is published and available, sets it to `RESERVED_FOR_COLLECTION`, and writes history/audit. |

### 3.5 Safekeeping and handover

| ID | Priority | Requirement |
|---|---|---|
| FR-26 | S | Custody changes are append-only events; current arrangement, location, and custodian derive from the latest event. |
| FR-27 | S | A complete deposit can move a found item from `AWAITING_STORAGE` to `AVAILABLE`; administrators may move between these two states only. |
| FR-28 | S | Only an approved claim whose item is published and reserved can be scheduled for collection; at most one non-cancelled handover exists per item. |
| FR-29 | S | Cancelling an appointment preserves the approved claim’s reservation and allows rescheduling. |
| FR-30 | S | Completion by an administrator who is not the claimant/report owner sets the item to `RETURNED`, appends state/custody history, and records the collection. |
| FR-31 | S | Claimants can list/read their handovers; only their own records are visible. |

### 3.6 Notifications, analytics, and audit

| ID | Priority | Requirement |
|---|---|---|
| FR-32 | S | The system persists a private in-app notification in the same transaction as claim submission/decisions, report moderation, handover schedule/cancel/complete, and confirmed matches; each logical event has a per-recipient dedupe key backed by a unique database constraint so duplicates are prevented at the root cause. |
| FR-33 | S | A user can page/filter their inbox, read one notification, mark one or all read, and see an unread count; foreign notifications return 404. |
| FR-34 | B | An authenticated STOMP connection pushes the saved notification to `/user/queue/notifications` after commit; REST polling remains a fallback. |
| FR-35 | S | An administrator can read overview totals, reports by category/status, claims by status, handovers by outcome, and a continuous 7–90 day activity series. |
| FR-36 | S | An administrator can browse the append-only audit trail filtered by action, resource, actor, and inclusive dates. |
| FR-37 | S | Notifications and audit summaries never contain private evidence, private identifiers, credentials, or tokens. |

### 3.7 Administration and future scope

| ID | Priority | Requirement |
|---|---|---|
| FR-38 | S | Administrators can CRUD categories, campus locations, and storage locations, with soft-deactivation. |
| FR-39 | S | Administrators can read/update matching thresholds and view factor weights/algorithm version (strong must exceed minimum), and can trigger reconciliation of current snapshots for eligible reports. |
| FR-40 | B | Archive/expiry automation and a retention workflow are planned but not implemented. |
| FR-41 | B | Cloud deployment of frontend, API, MySQL, and private object storage is planned but not performed. |

## 4. External interface requirements

### 4.1 User interfaces

- Public home/browse with kind switch, keyword search, category/location filters, pagination, and
  responsive cards.
- Item detail with public facts and a separate private claim action.
- Lost/found report form with public/private separation and found-specific custody fields.
- User desk: reports, matches, claims/evidence, collections, notifications.
- Admin workspace: analytics, moderation, claims, matches, handovers, safekeeping, audit.
- Loading, empty, error, success, and toast states; keyboard-focus styles; reduced-motion support.
- Minimum desktop check at 1280 px; responsive CSS for tablet/phone.

### 4.2 API

- JSON over HTTPS; version prefix `/api/v1`.
- Authentication by HttpOnly JWT cookie (browser) or bearer header (tools/tests).
- CSRF header `X-XSRF-TOKEN` for state-changing browser requests.
- Standard status codes: 200/201/204 success; 400 validation; 401 authentication; 403 authorisation;
  404 unknown/foreign resource; 409 transition/duplicate conflict; 413 upload too large.
- STOMP endpoint `/api/v1/ws`; user destination `/user/queue/notifications`.
- Detailed contracts: `docs/api/API_REFERENCE.md`.

### 4.3 Data and files

- MySQL 8.4/InnoDB, UTC, Flyway migrations.
- Public item metadata and private evidence metadata in SQL; evidence bytes outside the web root.
- No image binary in MySQL; item-photo upload remains future work.

### 4.4 Security interfaces

- BCrypt password hashing, JWT expiry/revocation, role checks, CSRF, CORS restricted to the configured
  frontend origin, secure headers, validation, safe error messages, and per-recipient notification
  access.

## 5. Non-functional requirements

| ID | Category | Requirement |
|---|---|---|
| NFR-01 | Security | No plaintext password, hash, bearer token, or private evidence in responses, logs, notifications, or audit summaries. |
| NFR-02 | Security | Every private record is authorised per request; foreign/unknown resources return 404 where appropriate. |
| NFR-03 | Privacy | Public report responses exclude private identifiers, evidence, claimant submission, and internal reviewer notes. |
| NFR-04 | Integrity | Claim approval, item reservation, handover completion, snapshots, and history writes are transactional; unique keys enforce concurrency invariants. |
| NFR-05 | Usability | A first-time user can complete the primary discover → claim → collect journey without documentation. |
| NFR-06 | Accessibility | Semantic landmarks, labelled controls, visible focus, status announcements, sufficient contrast, reduced-motion support. |
| NFR-07 | Responsiveness | Usable at 1280 px desktop and narrow tablet/phone widths without horizontal scrolling. |
| NFR-08 | Performance | Typical API reads return within a few seconds on the course dataset; pagination limits page size to 50. |
| NFR-09 | Reliability | Notifications are persisted before any push; a lost WebSocket connection does not lose inbox data. |
| NFR-10 | Maintainability | Domain-oriented packages, migrations as schema source of truth, typed frontend API models, repeatable tests, and documented setup. |
| NFR-11 | Auditability | Significant administrative/workflow actions append actor, action, resource, summary, and timestamp. |
| NFR-12 | Portability | Local Docker Compose workflow; configuration through environment variables; no committed secrets. |
| NFR-13 | Compatibility | MySQL 8.4/InnoDB; current evergreen browsers; Java 21. |
| NFR-14 | Testability | Backend integration tests run against real MySQL; unit tests cover scoring and account rules; frontend production build type-checks. |

## 6. Data requirements

Core entities: users/roles, categories, campus locations, item reports and kind-specific details,
report/item state histories, storage arrangements/locations, custody events, match suggestions and
factors, match dismissals and review history, claims/evidence/status history/claimant responses,
handover records/status history, notifications, audit logs, revoked tokens, settings, and
admin-bootstrap state.

- Fresh V1-V10 schema: 32 application tables with V9 affiliation/verification/valuable-item/staff additions and V10 notification dedupe, current-snapshot uniqueness, characteristic factor, and reconciliation settings.
- Referential integrity and check constraints are enforced in MySQL.
- Generated nullable unique keys enforce one active claim per claimant/item and at most one
  non-cancelled/single completed handover per found item.
- V10 adds a per-recipient notification dedupe key and a generated one-current-snapshot-per-pair
  key, preventing duplicate notification rows and duplicate current match rows in MySQL.
- History tables are append-only; operational current state is derived from authoritative rows.
- Retention/archive automation is not implemented; records are preserved.

## 7. Use cases

### UC-01 Submit a lost or found notice

**Actor:** Registered user. **Preconditions:** Signed in; reference data available.
**Main flow:** Open report form → choose Lost/Found → enter public facts → choose category/time/
location → for found choose arrangement (and storage location if required) → add optional private
identifiers → submit → API validates, persists, writes audit/status history, returns notice in
`SUBMITTED` → UI shows confirmation.
**Alternate:** Invalid fields return 400 and keep the form; unpublished notices are visible only to
the owner and moderators.
**Postcondition:** Notice is queued for moderation; no public visibility yet.

### UC-02 Claim a found item

**Actor:** Registered user (claimant). **Preconditions:** Found notice is published and `AVAILABLE`;
claimant is not the reporter.
**Main flow:** Open item detail → enter private ownership evidence (20–4,000 chars) → submit → API
locks the item, creates a pending claim and history/audit/notification → claimant tracks the claim.
**Alternates:** Duplicate active claim 409; unavailable/unpublished item 409; own report 409.
**Postcondition:** Claim is private and pending; item remains available until approval.

### UC-03 Review, approve, and collect an item

**Actors:** Administrator reviewer, claimant. **Preconditions:** Pending claim; reviewer is neither
claimant nor report owner.
**Main flow:** Reviewer opens claim/evidence → may request information, start review, approve, or
reject with a reason → approval reserves the item and notifies claimant → an administrator schedules
collection for the approved claim → claimant sees appointment → at the desk, a different authorised
administrator records completion time/notes → item becomes `RETURNED`, custody/state history and
notification are written.
**Alternates:** Invalid transition 409; self-review 403; future/invalid completion time 400/409;
cancel appointment preserves reservation.
**Postcondition:** Item is returned; claim remains approved; full history is retained.

### UC-04 Review a match suggestion

**Actor:** Administrator. **Preconditions:** Pending current suggestion, eligible reports.
**Main flow:** Open queue → inspect score, factors, and both public previews → confirm or dismiss with
reason → review history/audit written → on confirmation, both owners receive a notification.
**Alternates:** Already reviewed/changed suggestion 409; ineligible/stale snapshot not shown.
**Postcondition:** Suggestion is `CONFIRMED` or `DISMISSED`; no claim/item state changes.

### UC-05 Inspect analytics and audit history

**Actor:** Administrator. **Preconditions:** `ADMIN` role.
**Main flow:** Open analytics → view overview, category/status/outcome breakdowns, and activity chart
→ open audit → filter by action/resource/actor/date → page results.
**Alternates:** Invalid days/filter/page returns 400; non-admin returns 403.
**Postcondition:** Read-only view; no operational data changes.

## 8. Acceptance criteria

The release is acceptable for the course baseline when:

1. V1-V10 Flyway migrations apply cleanly to MySQL 8.4 and all 17 migration/design checks pass.
2. The full Maven suite passes 74/74 on a clean schema (59 integration including WebSocket, moderation,
   reconciliation, and demo seed; 15 unit; 9 database-foundation tests are included in the integration total).
3. `npm run build` completes the Vue type-check and production build.
4. The browser journeys in `docs/testing/TEST_REPORT.md` pass against the real API, including
   privacy checks and live notification delivery.
5. No secret, `.env`, evidence file, `target/`, `node_modules/`, or `dist/` is committed.
6. Known residual gaps are recorded honestly: automated frontend E2E, tablet/phone verification,
   archive/expiry automation, OpenAPI generation, public deployment, and partner contribution.

## 9. Glossary and assumptions

- **Public facts:** category, title, public description, approximate time/place, public status.
- **Private identifiers:** owner-only/reviewer-only facts supplied during report/claim.
- **Custody:** physical responsibility history, not a claim decision.
- **Reservation:** approval state that prevents other claims; not collection.
- **Current match snapshot:** latest fingerprint-versioned score for a report pair; older snapshots
  remain stored for traceability.
- Assumptions: campus policy for locations/storage/expiry will be configured; staff perform identity
  checks; production will use TLS, secure cookies, and private object storage.
