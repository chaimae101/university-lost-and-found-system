# Software Requirements Specification

## University Lost and Found Management System

| Item | Value |
|---|---|
| Project | University Lost and Found Management System |
| Product name | The Found Desk |
| Version | 2.0 (final submission — Software Project Training, CST 2026) |
| Date | 25 December 2026 |
| Team | Group 20 — Chaima Abouhas (Team Leader), Ilyass Ougaaddi, Ghita Sadek, Bouchra Ouakili |
| Group | Group 20 |
| Repository | `https://github.com/chaimae101/university-lost-and-found-system` (private) |
| Stack | Vue 3 + TypeScript SPA (Vite 8); Spring Boot 4.2 / Java 21 REST API; MySQL 8.4-compatible / InnoDB; Flyway V1–V17 |

### Document control — team and student IDs

| Member | Student ID | Role in project |
|---|---|---|
| Chaima Abouhas | 202353080182 | Team Leader — backend, matching, security, integration, documentation |
| Ilyass Ougaaddi | 202353080183 | Frontend implementation, visual redesign, API/WebSocket integration, presentation assets |
| Ghita Sadek | 202353080187 | Testing and QA, regression coverage, browser evidence, test report |
| Bouchra Ouakili | 202353080134 | Requirements and SRS, architecture, database/ERD design, API reference |

## 1. Introduction

### 1.1 Purpose

This SRS defines the functional and non-functional requirements for a university-configurable lost
and found management system. It refines the supplied progress report and diagrams into a baseline
that matches the implemented software. It is intended for the course instructor, project
maintainers, and any developer who continues the project.

### 1.2 Scope

The system lets campus users publish lost and found notices with optional item photos, search
public notices, receive explainable match suggestions, submit private ownership claims with private
evidence, and collect approved items through a documented physical handover. Designated staff
moderate reports, review claims and matches, and manage custody; administrators additionally
manage accounts, reference data, matching settings, safekeeping guidance, analytics, and the
audit trail. Private claim evidence and private report identifiers are never exposed on public
pages.

The current release implements the complete course workflow, including content-based photo
matching, asynchronous match recomputation and reconciliation, live notification delivery with a
REST fallback, an accessible editorial SPA, and a single-origin production container image. It
does **not** integrate university single sign-on, police processes, payment, or cloud object
storage. The application is deployed publicly on Railway at
**https://app-production-5fd7a090.up.railway.app** (22 December 2026; evidence in
[`docs/testing/evidence/railway-cloud-verification.md`](../testing/evidence/railway-cloud-verification.md)).

### 1.3 Definitions and acronyms

| Term | Meaning |
|---|---|
| SPA | Single-page application |
| JWT | JSON Web Token, stored in an HttpOnly cookie named `LF_ACCESS` for browser sessions |
| CSRF | Cross-Site Request Forgery protection using the `XSRF-TOKEN` cookie and `X-XSRF-TOKEN` header |
| Double-submit guard | `CookieCsrfGuardFilter`, which runs before Spring Security's `CsrfFilter` and enforces cookie == header on unsafe requests without an explicit `Authorization` header |
| Claim | A private request by a user asserting ownership of a found item |
| Claim evidence | Private PNG/JPEG/PDF files attached to a claim in a separate evidence store |
| Custody event | Append-only record of deposit, transfer, release, or collection |
| Handover | Physical collection appointment and confirmation for an approved claim |
| Match suggestion | Advisory score and factor explanation linking a lost and a found report |
| rules-v3 | Current matching algorithm version with seven weighted factors, including photo similarity |
| Source fingerprint | Immutable SHA-256 digest of the public matching inputs, uploaded-photo metadata, and scoring/weight signature for a suggestion snapshot |
| Current snapshot | The single `current_snapshot = TRUE` row for a lost/found pair and algorithm version, enforced by the unique generated `current_pair_key` |
| Image origin | Provenance marker for report images: `USER_UPLOAD`, `DEFAULT` placeholder, or derived `NONE` |
| Safekeeping arrangement | Finder-held, unattended collection point, or designated office/storage |
| Dedupe key | Per-recipient logical key with a unique database constraint that prevents duplicate notifications |
| D8 | Dedicated match-suggestion data store in the revised DFD |
| F50/F52 | Revised matching and handover processes in the design document |

### 1.4 References

- `docs/PROJECT_TRACKER.md` — requirements traceability, decisions, and evidence.
- `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md` — revised relational model and DFDs.
- `docs/system-design/DESIGN_REPORT.md` — architecture, ERD, API summary, wireframes.
- `docs/api/API_REFERENCE.md` — implemented REST contracts.
- `docs/testing/TEST_REPORT.md` — test strategy and evidence summary.
- `docs/testing/e2e/live_e2e_report.json` and `live_e2e_output.txt` — 72-scenario API-level end-to-end run (21 December 2026).
- `docs/testing/screenshots/final-2026-12-21/` — current Chromium viewport screenshots.
- `docs/design/FRONTEND_REDESIGN.md` — 2026 editorial visual system.
- `README.md`, `Dockerfile`, `compose.prod.yaml`, `deploy/Caddyfile`, `.env.production.example` — setup, deployment, and verification status.
- Teacher’s course presentation and supplied progress report (audit source recorded in the tracker).

### 1.5 Overview

Section 2 describes the product and user classes. Section 3 states functional requirements.
Section 4 covers external interfaces, Section 5 non-functional requirements, Section 6 data
requirements, Section 7 use cases, Section 8 acceptance criteria, and Section 9 the glossary and
assumptions.

## 2. Overall description

### 2.1 Product perspective

The product is a new, independent three-tier web application plus two private/public file stores:

1. **Presentation tier:** Vue 3 + TypeScript SPA (“The Found Desk”, Vite 8, Pinia, Vue Router,
   Axios, Chart.js, `@stomp/stompjs`, `@lucide/vue`) consuming a versioned REST API and an
   authenticated STOMP notification stream. In production the built SPA is served by Spring Boot
   from the same origin as the API; locally Vite proxies `/api` (including WebSocket) to the API.
2. **Application tier:** Spring Boot 4.2 / Java 21 REST API with Spring Security, BCrypt, JWT,
   CSRF double-submit protection, validation, Spring JDBC (`JdbcTemplate`) repositories, a
   rule-based 7-factor matcher with an asynchronous recompute worker, workflow services,
   analytics, audit, and notification services.
3. **Data tier:** MySQL 8.4-compatible/InnoDB (utf8mb4; the Compose bundle uses MySQL 8.4 and
   Railway provisioned MySQL 9.7) with Flyway migrations V1–V17, 33 application tables, foreign
   keys, check constraints, generated uniqueness keys, and append-only history tables. Report images and private claim evidence are stored outside MySQL with opaque object
   keys recorded in SQL.

It is configurable for a university rather than hardcoded to one campus. NUIST is a reference
context only.

### 2.2 User classes

| Actor | Description | Main capabilities |
|---|---|---|
| Guest | Unauthenticated visitor | Browse/search published notices; view public item details, photos, and placeholder illustrations; register/sign in |
| Registered user | Student or staff member with the `USER` role | Create/update/withdraw lost or found notices with optional photos; mark a lost item recovered; view own matches; dismiss own suggestions; submit claims and private evidence; track claims, notifications, and collection appointments; maintain profile and university-affiliation details |
| Claimant | Registered user acting as a claimant | Submit private ownership evidence; upload up to five evidence files; respond to information requests; cancel eligible claims; view own collection appointment |
| Staff | User holding the `STAFF` role | Moderate reports; review claims and evidence; request information; approve/reject; review matches; manage custody/availability; schedule/cancel/complete handovers |
| Administrator | User holding the `ADMIN` role | All staff workflow actions plus account/role/affiliation management, reference-data management, matching settings and reconciliation, safekeeping guidance settings, analytics, audit history, and one-time bootstrap |
| System | Scheduled/transactional behaviour | Enforce invariants; write history/audit rows; emit deduplicated notifications after commit and push them over STOMP; recompute matches after commit with retries and periodic repair; reconcile matching settings; compute analytics; run the scheduled report expiry sweep (warnings and safe automatic archiving) |

A user may be both a finder and a claimant over time; these are activities, not separate account
types. Staff hold operational workflow routes; account management, reference data, matching
settings, safekeeping settings, analytics, and audit logs are administrator-only. Staff and
administrators cannot review a claim they own or complete a handover in which they are claimant or
report owner.

### 2.3 Operating environment

- Modern desktop or mobile browser with JavaScript, cookies, and WebSocket support.
- Backend Java 21 runtime (container images use Eclipse Temurin 21; Maven build).
- MySQL 8.4-compatible server with InnoDB, utf8mb4, and UTC connection semantics.
- Local development: Docker Compose for MySQL and the API, plus the Vite dev server on port 5173
  proxying `/api` and WebSocket traffic to the API on port 8080.
- Production: a single Docker image built from the root `Dockerfile` (Vue SPA + Spring Boot API on
  one origin), run with MySQL 8.4 via `compose.prod.yaml`, optionally behind Caddy 2.10 HTTPS.
- Fonts and documentary photography are bundled locally with the SPA; no external font CDN is
  required at runtime.

### 2.4 Constraints

- The frontend and backend remain separate source projects, but production serves the built SPA
  from Spring Boot on a single origin; the browser calls only same-origin `/api` paths (no
  `VITE_API_BASE_URL`).
- The public API is versioned under `/api/v1`; infrastructure routes are `GET /healthz` and the
  SPA shell forwarding routes.
- The browser does not store bearer tokens; the JWT is an HttpOnly cookie (`LF_ACCESS`, `Path=/api/v1`,
  `SameSite=Strict`, `Secure` when `COOKIE_SECURE=true`) and state-changing browser calls require
  the CSRF double-submit guard.
- Single allowed CORS origin (`FRONTEND_ORIGIN`); secure headers and stateless sessions.
- Report photos are limited to PNG/JPEG/WebP, 5 MiB each, and five per report; claim evidence is
  limited to PNG/JPEG/PDF, 5 MiB each, and five files per claim.
- Report images and private evidence use local filesystem stores with opaque 32-hex keys for this
  release; production packages them as persistent volumes, and replacement with private object
  storage is not implemented.
- Matching algorithm `rules-v3` uses seven weight-based factors; thresholds default to 45 (minimum)
  and 75 (strong), and strong must exceed minimum.
- No claim, match, or moderation action may bypass the documented state machines.
- The public deployment uses the single-origin production image, a private Railway MySQL service,
  and a persistent volume at `/data`, at https://app-production-5fd7a090.up.railway.app; it is
  verified against the public HTTPS URL (22 December 2026).

### 2.5 Assumptions

- The university can configure categories, campus locations, storage locations, arrangements,
  matching thresholds/weights, and safekeeping guidance.
- The first administrator is provisioned once by an operator using a per-install secret sent in
  `X-Admin-Bootstrap-Secret` and a chosen password.
- Campus staff will verify ownership and physical identity at collection.
- Email verification, SSO, and external identity proof are not required for this release.
- Uploaded report photos are genuine user uploads; default placeholder illustrations are
  illustrative only and are never treated as evidence for matching.

## 3. Functional requirements

Priority: **M** mandatory course scope, **S** supporting workflow, **B** bonus/extension.

### 3.1 Accounts and access

| ID | Priority | Requirement |
|---|---|---|
| FR-01 | M | A visitor can register with email, display name, and a password of at least 12 characters; passwords are stored only as BCrypt hashes with cost 12. |
| FR-02 | M | A registered user can sign in and receive a 15-minute JWT in an HttpOnly cookie `LF_ACCESS` scoped to `/api/v1` with `SameSite=Strict` and `Secure` when `COOKIE_SECURE=true`; non-browser clients may use a bearer header; sign-out revokes the token identifier (`jti`). |
| FR-03 | M | The API supports the `USER`, `STAFF`, and `ADMIN` roles; all `/api/v1/admin/**` routes require `STAFF` or `ADMIN`, and admin-only subsets (accounts, categories, locations, storage locations, analytics, audit logs, matching settings, safekeeping settings) require `ADMIN`. |
| FR-04 | S | A signed-in user can read and update their display name/profile and university-affiliation fields (university ID, affiliation type, department); changing identity or affiliation type resets manual verification. |
| FR-05 | M | State-changing browser calls require a valid CSRF double-submit token (`XSRF-TOKEN` cookie matching the `X-XSRF-TOKEN` header); this is enforced by Spring Security's `CsrfFilter` plus `CookieCsrfGuardFilter`, which runs before `CsrfFilter` and applies to unsafe requests without an explicit `Authorization` header, closing the Spring Security 7 OAuth2 resource-server default that would otherwise exempt cookie-authenticated requests; invalid tokens return 403. |
| FR-06 | S | The first administrator is provisioned once using a per-install `X-Admin-Bootstrap-Secret` header and a chosen password; the server stores only the BCrypt hash, grants `USER` and `ADMIN`, records the bootstrap event, and rejects replay. |

### 3.2 Reports and moderation

| ID | Priority | Requirement |
|---|---|---|
| FR-07 | M | A user can create lost and found notices with title, public description, category, event time, location description, optional campus location, or an explicit unknown-location option, plus private identifiers, and can attach optional photos (PNG/JPEG/WebP, content-validated, max 5 MiB each, max 5 per report, stored outside MySQL with opaque 32-hex keys; the report row is locked during upload so the concurrent limit is safe). Unknown location stores no location text/id (CHECK enforced) and is shown as "Location not known" without being treated as a real place. |
| FR-08 | M | Found notices additionally record a storage arrangement and optional storage location; arrangements may require a location and/or custodian, and a found notice may be flagged as potentially valuable. |
| FR-09 | M | A user can list, read, update, withdraw, and manage photos on their own notices; replacing or removing a photo or editing public facts triggers match re-evaluation. Editing public details or photos on a `PUBLISHED` notice returns it to `IN_REVIEW` with status history and audit `REPORT_RESUBMITTED_FOR_REVIEW`, hidden from public pages and matching until staff approve it again; private-identifier-only or safekeeping-field edits keep it `PUBLISHED`. |
| FR-10 | M | A lost notice can be marked recovered with an append-only recovery reason; recovered lost notices are locked against further edits or withdrawal. |
| FR-11 | M | The public can search non-expired published notices by kind, keyword (word-form and prefix tolerant), category, location, date range, pagination, and sort without seeing or searching private identifiers. |
| FR-12 | M | A staff member or administrator can move a notice through the publication states `SUBMITTED`, `IN_REVIEW`, `PUBLISHED`, `REJECTED`, `EXPIRED`, `ARCHIVED`, and `WITHDRAWN`; rejection requires a reason; invalid transitions and moderation that would conflict with active claims/reserved/returned items return 409; publishing is rejected with `409 REPORT_INCOMPLETE` when blocking completeness checks fail (name, description, active category, date, location/unknown flag, or found-item safekeeping arrangement/storage/custodian/terminal state), while a missing optional photo is a warning; the decision, actor, reason, audit record, and owner notification are persisted. Publishing sets `expires_at` (when null or past) from `reports.default_expiry_days` (default 90). |
| FR-13 | S | Public details show only public fields and image metadata; an owner/admin sees private identifiers only through authorised routes. Display image origin is `USER_UPLOAD`, `DEFAULT` (default illustration derived from category/title), or `NONE`; default illustrations are never stored and are labelled as not the actual item. Staff/administrators can view actual uploaded report images and private evidence images in the review screens before deciding or publishing. |

### 3.3 Matching

| ID | Priority | Requirement |
|---|---|---|
| FR-14 | S | The system computes explainable advisory matches with algorithm `rules-v3` using seven weighted factors: `IMAGE` 30, `CATEGORY` 15, `NAME` 15, `DESCRIPTION` 15, `CHARACTERISTICS` 15, `DATE` 5, `LOCATION` 5. Default thresholds are minimum 45 and strong 75 and are configurable by an administrator (strong must exceed minimum). Only matches at or above the minimum threshold are persisted and notified. A report whose location is explicitly unknown never earns `LOCATION` points and is explained as `LOCATION_UNKNOWN`; known-location scoring (same campus location or shared location terms) is unchanged. |
| FR-15 | S | Photo comparison is content-based: both photos are sampled at 64×64 and compared with weighted structure/shape-grid (0.15), HOG-style shape/direction (0.35), colour (0.25), edge-distribution (0.20), and dHash (0.05) components, with rotation search of ±10°, ±20°, and ±30° and grid shift of ±2. Only `image_origin='USER_UPLOAD'` rows are read for matching; `DEFAULT` placeholder rows never earn image points. If either report has no usable photo, `IMAGE` contributes 0 and its weight is redistributed proportionally over the other factors, explained as `IMAGE_NOT_PROVIDED`. If two reports carry byte-identical files (same SHA-256), image similarity is capped at 0.50 and explained as `IMAGE_DUPLICATE_UPLOAD`. |
| FR-16 | S | Image decode safety limits of 36,000,000 pixels and 12,000 pixels per side are checked from the image header before decoding; extracted features are held in a bounded LRU cache (default 512 entries) and failures are not cached. |
| FR-17 | S | Every persisted suggestion exposes a score, strength (`POTENTIAL`/`STRONG`), immutable per-factor contributions and explanations for all seven factors, an immutable source fingerprint (report public fields, uploaded-photo metadata, and scoring/weight signature), and a current-snapshot flag; at most one current snapshot exists per lost/found pair and algorithm version via the unique generated `current_pair_key`. Review status (`PENDING`/`CONFIRMED`/`DISMISSED`) is separate from strength. |
| FR-18 | S | Report edits, photo changes, moderation, recovery, and found-item eligibility changes re-evaluate matches after commit on a bounded asynchronous worker (default 1 daemon thread, queue capacity 1000) in a `REQUIRES_NEW` `READ_COMMITTED` transaction with up to 3 attempts (1.5 s retry delay) and a periodic repair task every 5 minutes, so concurrent or differently ordered publications converge; older snapshots remain stored but are not current. |
| FR-19 | S | A stored configuration signature (algorithm version + weights + thresholds) is checked on matching reads/writes. Threshold changes through `PUT /admin/matching/settings` trigger reconciliation immediately: lowering the minimum shows newly eligible pairs and raising it retires pairs below the minimum. Matching weights are read-only through the API/UI; if an operator changes a weight directly in `system_settings`, the stored configuration signature changes and reconciliation produces fresh snapshots. Startup reconciliation runs when the stored version/signature differs, and an administrator can trigger reconciliation on demand. Match list, detail, and admin list use batched queries. |
| FR-20 | S | A user sees only suggestions involving their own reports and may dismiss a suggestion privately. |
| FR-21 | S | An administrator can filter, confirm, or globally dismiss a pending current suggestion with a reason; review history is append-only. |
| FR-22 | S | A match or confirmation never approves a claim, reserves an item, or records a return. |

### 3.4 Claims and evidence

| ID | Priority | Requirement |
|---|---|---|
| FR-23 | M | A signed-in user can claim a published, available found item they did not report, supplying a private submission of 20–4,000 characters, accepting the current versioned claimant declaration via `GET /api/v1/claims/declaration`, and typing their full display name as an electronic signature. The server rejects an unaccepted declaration (`CLAIM_DECLARATION_REQUIRED`) or mismatched signature (`CLAIM_SIGNATURE_MISMATCH`) and stores the declaration version, full text snapshot, typed signature, claimant identity and acceptance timestamp with the claim. |
| FR-24 | M | One active claim per claimant/item is enforced in MySQL; rejected/cancelled claims may be resubmitted. |
| FR-25 | M | A claimant can list/read their claims, cancel only pending or information-requested claims, and respond to an information request; responses are appended. |
| FR-26 | M | A claimant can upload up to five validated PNG/JPEG/PDF evidence files (5 MiB each, content-validated) into a separate private directory, download only their own evidence with `no-store` responses, and administrators can download for review. |
| FR-27 | M | A designated staff member or administrator can review the complete context (full report, actual uploaded photos, reporter/claimant details, signed declaration, private evidence previews, matching information, custody/availability and decision checks) and record a reasoned decision (`UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, `APPROVED`, `REJECTED`) with valid transitions and conflict-of-interest checks; student claim submissions remain separate from these staff decisions and do not alter item state except through the defined approval transition. |
| FR-28 | M | Approval transactionally locks the claim/item, verifies the item is published and available, sets it to `RESERVED_FOR_COLLECTION`, and writes history/audit. |

### 3.5 Safekeeping and handover

| ID | Priority | Requirement |
|---|---|---|
| FR-29 | S | Custody changes are append-only events; each event records previous arrangement/storage location/custodian, new arrangement/storage location/custodian, event type, occurred timestamp, recording administrator, and notes; current custody derives from the latest event and the full previous-to-new history is shown for auditing. |
| FR-30 | S | A complete deposit can move a found item from `AWAITING_STORAGE` to `AVAILABLE`; administrators may move between these two states only with a reason, and cannot suspend availability while any claim is active. `RESERVED_FOR_COLLECTION` and `RETURNED` are controlled automatically by claim approval and handover completion. The UI explains each status, automatic transitions, why manual changes are unavailable, and how availability differs from physical custody. |
| FR-31 | S | Only an approved claim whose item is published and reserved can be scheduled for collection; at most one non-cancelled handover exists per item. |
| FR-32 | S | Cancelling an appointment preserves the approved claim’s reservation and allows rescheduling. |
| FR-33 | S | Completion by a staff member or administrator who is not the claimant/report owner sets the item to `RETURNED`, appends state history and a `COLLECTED` custody event carrying the previous custody state, and records the collection. The accepted claimant declaration remains linked to the claim for review from the handover screen. |
| FR-34 | S | Claimants can list/read their handovers; only their own records are visible. |

### 3.6 Notifications, analytics, and audit

| ID | Priority | Requirement |
|---|---|---|
| FR-35 | S | The system persists a private in-app notification in the same transaction as claim submission/decisions, report moderation, expiry warning/archiving, handover schedule/cancel/complete, and confirmed matches; each logical event has a per-recipient dedupe key backed by a unique database constraint so duplicates are prevented at the root cause. New-claim review notifications (`CLAIM_SUBMITTED_REVIEW`) go to every active `STAFF` and `ADMIN` account. |
| FR-36 | S | A user can page/filter their inbox, read one notification, mark one or all read, and see an unread count; foreign notifications return 404. |
| FR-37 | B | An authenticated STOMP connection at `/api/v1/ws` pushes the saved notification to `/user/queue/notifications` after commit; REST polling remains a fallback and the database inbox remains authoritative. |
| FR-38 | S | An administrator can read seven analytics endpoints: overview totals, reports by category, reports by location, reports by status, claims by status, handovers by outcome, and a continuous 7–90 day activity series; the SPA renders them with Chart.js, including chart empty states and accessible `<details>` data tables. |
| FR-39 | S | An administrator can browse the append-only audit trail filtered by action, resource, actor, and inclusive dates. |
| FR-40 | S | Notifications and audit summaries never contain private evidence, private identifiers, credentials, or tokens. |

### 3.7 Administration, deployment, and future scope

| ID | Priority | Requirement |
|---|---|---|
| FR-41 | S | Administrators can CRUD categories, campus locations, and storage locations, with soft-deactivation and campus-location verification metadata; every create/update/deactivate is audited with the acting administrator and affected row ID. |
| FR-42 | S | Administrators can view the algorithm version and factor weights (weights are read-only through the API/UI), update matching thresholds (strong must exceed minimum), and trigger reconciliation of current snapshots; settings changes reconcile immediately and the stored configuration signature is checked on matching reads/writes. |
| FR-43 | S | Administrators can search accounts, grant/revoke the `STAFF` role, suspend/reactivate accounts with a reason (the last active administrator cannot be suspended), and record manual affiliation verification (`UNVERIFIED`, `PENDING`, `VERIFIED`, `REJECTED`) with an optional note. Role grants/revocations and status changes increment `users.auth_version` and immediately invalidate existing JWTs. |
| FR-44 | S | Administrators can read and update safekeeping guidance shown to finders of potentially valuable items. |
| FR-45 | S | The repository provides a root `Dockerfile` that builds one image serving the SPA and API on one origin, `compose.prod.yaml` with MySQL 8.4, the app, and optional Caddy 2.10 HTTPS (`deploy/Caddyfile`), `.env.production.example`, and persistent volumes for MySQL, report images, and private evidence. |
| FR-46 | S | Automatic expiry is implemented: a scheduled sweep warns owners `reports.expiry_warning_days` (7) before `expires_at` (`REPORT_EXPIRING`) and archives expired `PUBLISHED` notices when no active/approved claim, scheduled handover, or found item in `AWAITING_STORAGE`/`RESERVED_FOR_COLLECTION`/`RETURNED` blocks it (system history row, `REPORT_ARCHIVED_AUTOMATICALLY` audit, `REPORT_ARCHIVED` notification). A general retention/deletion workflow and moderator restoration of archived notices remain future scope. |
| FR-47 | B | Public cloud deployment of the image, MySQL, and persistent file storage is performed and verified on Railway (https://app-production-5fd7a090.up.railway.app, 22 December 2026); private object storage is not integrated, so report images and claim evidence use the persistent `/data` volume. |
| FR-48 | M | Administrators can update physical custody during an active claim (until the item is returned) without editing the original report or invalidating the claim, reservation, or handover; report-owner editing restrictions remain in place for active claims and reservations. |
| FR-49 | M | Staff/administrator review endpoints (`GET /api/v1/admin/reports/{id}/review-context` and `GET /api/v1/admin/claims/{id}/context`) return the complete report, photo metadata, reporter/claimant profile, declaration, evidence metadata, status history, claims, matches, custody/availability history, publish/decision checks and blockers; regular users receive 403. |
| FR-50 | S | The interface and sample data use natural, professional wording: artificial phrases such as "not a real person" and repetitive demonstration instructions are removed while legitimate warnings, validation messages and realistic sample item descriptions are kept. |
| FR-51 | M | Every JWT carries the account's `auth_version` as a `ver` claim; each request validates signature, issuer, expiry, `jti` revocation, `ACTIVE` account status, and matching `auth_version`. Suspension, reactivation and STAFF grant/revoke invalidate previously issued tokens immediately (`401`), a `401` clears the stale `LF_ACCESS` cookie, and public auth entry points ignore stale tokens so the user can sign in again. |
| FR-52 | S | New-claim review notifications (`CLAIM_SUBMITTED_REVIEW`) are delivered once per logical event to every active `STAFF` and `ADMIN` account (one deduplicated notification per recipient); suspended accounts are excluded. |
| FR-53 | S | Editing public fields or photos on a `PUBLISHED` report returns it to `IN_REVIEW` with status history and audit, hides it from public pages and matching, and requires staff re-approval through the normal moderation flow; private-identifier-only edits stay published. |
| FR-54 | S | Publishing sets `expires_at` from `reports.default_expiry_days` when unset or past; a scheduled sweep (`app.reports.expiry-check-interval-ms`, default 1 hour) sends idempotent `REPORT_EXPIRING` warnings within `reports.expiry_warning_days` and idempotently archives expired `PUBLISHED` reports that are safe to archive, recomputing matching. |
| FR-55 | S | Reference-data create/update/deactivate actions for categories, campus locations and storage locations write audit rows with the acting administrator. |
| FR-56 | S | The custody event request enum matches the database CHECK values (`REPORTED`, `DEPOSITED`, `TRANSFERRED`, `RELEASED`, `COLLECTED`); the manual custody endpoint accepts only `DEPOSITED`/`TRANSFERRED` and rejects lifecycle values with `400 INVALID_CUSTODY_EVENT_TYPE`. |

## 4. External interface requirements

### 4.1 User interfaces

- 2026 editorial visual system: navy, cobalt, cream, coral, lime, and lavender palette; locally
  bundled Bricolage Grotesque, Instrument Serif, and DM Sans fonts; local documentary photography;
  collage compositions, sticker-like labels, and restrained motion.
- 22 view components and 24 router entries across the Vue 3 SPA.
- Public home/browse with kind switch, keyword search, category/location filters, pagination, live
  stats, process story, category photography, and responsive cards.
- Item detail with photo gallery or default placeholder, public facts, and a separate private claim
  panel with evidence upload.
- Lost/found report create/edit form with guided progress, photo manager (upload, replace, remove,
  previews), public/private separation, safekeeping fields, and exact UTC preservation for untouched
  date/time values.
- User desk (“My desk”): My reports, Matches, Claims, Handovers, Notifications, and Profile, with
  summary cards and drawer details.
- Admin workspace: Analytics, Moderation, Claims, Matches, Handovers, Safekeeping, Accounts,
  Locations and data, Audit (role-restricted tabs for staff vs administrator).
- Drawer dialogs use `role="dialog"`, `aria-modal`, Escape to close, and a focus trap; charts show
  readable empty states and a `<details>` data table; loading, empty, error, success, and toast
  states are implemented.
- Responsive breakpoints at 1180/1080/960/720/420 px; reduced-motion support; dense admin tables
  scroll horizontally on narrow screens with a visible hint.

### 4.2 API

- JSON over HTTPS (or local HTTP in development); version prefix `/api/v1`.
- 97 REST endpoint mappings under `/api/v1` across 20 controllers, plus `GET /healthz` and SPA shell
  forwarding routes (`SpaForwardController` in the `web` package).
- Authentication by HttpOnly JWT cookie `LF_ACCESS` (browser) or bearer header (tools/tests).
- CSRF cookie `XSRF-TOKEN` and header `X-XSRF-TOKEN` for state-changing browser requests.
- Standard status codes: 200/201/204 success; 400 validation; 401 authentication; 403 authorisation;
  404 unknown/foreign resource; 409 transition/duplicate conflict; 413 upload too large.
- Error envelope: `{ timestamp, status, code, message }` with no stack traces or confidential data.
- STOMP endpoint `/api/v1/ws`; user destination `/user/queue/notifications`.
- Detailed contracts: `docs/api/API_REFERENCE.md`.

### 4.3 Data and files

- MySQL 8.4-compatible/InnoDB, utf8mb4, UTC, Flyway migrations V1–V17 (V13–V17 are the latest:
  unknown event location, claim declarations, custody previous-state columns, sample-wording
  cleanup, and session invalidation + report expiry tracking).
- 33 application tables, 33 primary-key constraints, 59 foreign keys, 119 indexes, 21 unique
  constraints, and 33 CHECK constraints. V17 adds `users.auth_version`,
  `item_reports.expiry_warning_sent_at`, and `ix_reports_expiry (publication_status, expires_at)`.
- Report image metadata lives in `item_images` (including `image_origin` and index
  `ix_item_images_report_origin (report_id, image_origin, uploaded_at)`); image bytes live outside
  MySQL in the report-image store with opaque 32-hex keys.
- Private claim evidence metadata lives in `claim_evidence`; bytes live in a separate private
  evidence directory served only through authorised `no-store` downloads.
- Default placeholder illustrations are derived from category/title at read time and are never
  stored; `DEFAULT` rows, if present, are excluded from matching.

### 4.4 Security interfaces

- BCrypt (cost 12) password hashing, JWT HS256 with a ≥32-byte secret, 15-minute TTL, expiry and
  revocation checks, role checks, and one-time admin bootstrap with `X-Admin-Bootstrap-Secret`.
- CSRF double-submit cookie (`XSRF-TOKEN`, root path) plus `CookieCsrfGuardFilter` before
  `CsrfFilter`; CORS restricted to the single configured origin; stateless sessions; safe error
  envelopes.
- Upload validation by file content, size limits (5 MiB), count limits (5 per report/claim), opaque
  keys, and authorised downloads.
- Per-recipient notification access; WebSocket handshake validates the same JWT cookie or bearer
  header.
- Audit and notification content excludes private evidence, private identifiers, credentials, and
  tokens.

## 5. Non-functional requirements

| ID | Category | Requirement |
|---|---|---|
| NFR-01 | Security | No plaintext password, hash, bearer token, secret, or private evidence in public responses, logs, notifications, or audit summaries. |
| NFR-02 | Security | Every private record is authorised per request; foreign/unknown resources return 404 where appropriate. |
| NFR-03 | Privacy | Public report responses exclude private identifiers, evidence, claimant submission, reviewer notes, and reporter university identity. |
| NFR-04 | Integrity | Claim approval, item reservation, handover completion, snapshot writes, and history writes are transactional; unique keys and CHECK constraints enforce concurrency invariants. |
| NFR-05 | Usability | A first-time user can complete the primary discover → claim → collect journey without documentation. |
| NFR-06 | Accessibility | Semantic landmarks, labelled controls, visible focus, status announcements, sufficient contrast, reduced-motion support, drawer dialogs with `role="dialog"`/`aria-modal`/Escape/focus trap, and chart data tables. |
| NFR-07 | Responsiveness | Usable at desktop and narrow tablet/phone widths without page-level horizontal scrolling at breakpoints 1180/1080/960/720/420 px; dense admin tables scroll horizontally with a hint. |
| NFR-08 | Performance | Typical API reads return within a few seconds on the course dataset; pagination limits page size to 50; match list/detail and admin list use batched queries; image feature cache is bounded LRU (default 512) and failures are not cached. |
| NFR-09 | Reliability | Notifications are persisted before any push; a lost WebSocket connection does not lose inbox data; matching recomputation retries up to 3 attempts (1.5 s delay) and repairs pending reports every 5 minutes. |
| NFR-10 | Maintainability | Domain-oriented packages, migrations as schema source of truth, typed frontend API models, repeatable tests, and documented setup. |
| NFR-11 | Auditability | Significant administrative/workflow actions append actor, action, resource, summary, and timestamp. |
| NFR-12 | Portability | Local Docker Compose workflow and production Compose file; configuration through environment variables; no committed secrets. |
| NFR-13 | Compatibility | MySQL 8.4-compatible/InnoDB (Compose MySQL 8.4; Railway MySQL 9.7); current evergreen browsers; Java 21; Vite 8 build. |
| NFR-14 | Testability | Backend suite 128 tests (84 integration across 16 `@SpringBootTest` classes + 43 unit across 5 classes), database checks 24/24, frontend 57 Vitest tests in 12 files, `vue-tsc --noEmit`, Vite production build; the previous 72/72 API-level end-to-end run predates the 22 Dec changes and its script was updated for claimant declarations. |
| NFR-15 | Image safety | Report image decoding checks 36,000,000 pixels and 12,000 px per side from the header before decoding; only `USER_UPLOAD` photos are read for matching; byte-identical uploads are capped at 0.50 similarity. |
| NFR-16 | Deployability | Production serves the built SPA and API from one Spring Boot process on one origin; the SPA uses same-origin `/api` only (`withXSRFToken: true`, no `VITE_API_BASE_URL`); single image plus MySQL and optional Caddy HTTPS with persistent volumes. |

## 6. Data requirements

Core entities: users/roles, categories, campus locations, item reports and kind-specific details,
report/item state histories, lost recovery history, storage arrangements/locations, staff storage
assignments, custody events, match suggestions/factors/dismissals/review history, claims/evidence/
status history/claimant responses, report images, handover records/status history, notifications,
audit logs, revoked tokens, settings, and admin-bootstrap state.

- Fresh V1–V17 schema: 33 application tables, 33 primary-key constraints, 59 foreign keys, 119
  indexes, 21 unique constraints, and 33 CHECK constraints; all tables are InnoDB/utf8mb4.
- V9 adds university affiliation/verification, valuable-item and staff storage assignments; V10
  adds notification dedupe, one-current-snapshot uniqueness, the characteristics factor, and
  reconciliation settings; V11 adds visual/contextual matching (`rules-v3`, `IMAGE` factor and new
  weights); V12 adds `item_images.image_origin` provenance and `ix_item_images_report_origin`;
  V13 adds `item_reports.event_location_unknown` plus the nullable location description and
  `chk_reports_event_location`; V14 adds `claim_declarations` with one declaration per claim and a
  non-blank typed-signature CHECK; V15 adds `previous_arrangement_id`, `previous_storage_location_id`
  and `previous_custodian_user_id` to `custody_events` with backfill; V16 cleans artificial wording
  from reserved sample rows only; V17 adds `users.auth_version`, `item_reports.expiry_warning_sent_at`
  and `ix_reports_expiry (publication_status, expires_at)`.
- `system_settings` is seeded with 15 rows across the migrations (matching thresholds, weights
  including `matching.weight.image`, algorithm version `rules-v3`, reconciled version, expiry
  defaults, safekeeping guidance); the application writes `matching.applied_configuration` at
  startup/first reconcile, giving 16 rows after first app start.
- `match_factor_types` holds 7 factor types: `IMAGE`, `CATEGORY`, `NAME`, `DESCRIPTION`,
  `CHARACTERISTICS`, `DATE`, `LOCATION`.
- `item_images` columns: `image_id`, `report_id`, `uploaded_by`, `image_origin` (VARCHAR(20) NOT NULL
  DEFAULT `'USER_UPLOAD'`, CHECK in `('USER_UPLOAD','DEFAULT')`), `object_key` (unique), `media_type`,
  `size_bytes` (CHECK > 0), `sha256_hex`, `alt_text`, `uploaded_at`; index
  `ix_item_images_report_origin (report_id, image_origin, uploaded_at)`.
- Referential integrity and check constraints are enforced in MySQL; generated nullable unique keys
  enforce one active claim per claimant/item, at most one non-cancelled handover, one completed
  handover per item, one current match snapshot per pair/version (`current_pair_key`), and
  per-recipient notification dedupe. `claim_declarations` enforces one row per claim via
  `uq_claim_declarations_claim` and a composite FK to `claims (claim_id, claimant_id)`.
- `database/test_migrations.py` passes 24/24 checks; `database/schema.sql` aligns with the
  migrations; 7 orphan foreign-key probes are rejected with MySQL error 1452.
- History tables are append-only; operational current state is derived from authoritative rows.
- Automatic expiry warnings/archiving are implemented (FR-46/FR-54); records are retained (archive is a status, not deletion) and a general retention/deletion or restore workflow is not implemented.

## 7. Use cases

The diagram below summarizes the implemented use cases and the actors who initiate them. Staff
handle operational review and custody workflows; administrators additionally manage accounts,
reference data, matching settings, and analytics. The system actor covers after-commit matching,
notification push, audit/history writing, and the scheduled report-expiry sweep. The five textual scenarios that follow describe the
primary flows in more detail.

```mermaid
flowchart LR
  subgraph ActorsGuest["Guest"]
    Guest["Guest"]
  end
  subgraph ActorsUser["Registered User / Claimant"]
    User["Registered User"]
  end
  subgraph ActorsStaff["Staff"]
    Staff["Staff"]
  end
  subgraph ActorsAdmin["Administrator"]
    Admin["Administrator"]
  end
  subgraph ActorsSystem["System"]
    System["System"]
  end

  subgraph PublicUseCases["Public discovery and access"]
    Browse["Browse, search and view public item details"]
    Auth["Register, sign in and sign out"]
  end
  subgraph ReportUseCases["Reports and photos"]
    Submit["Submit lost or found report with optional photos or unknown location"]
    Manage["Manage own reports, withdraw or mark lost item recovered"]
  end
  subgraph MatchUseCases["Possible matches"]
    OwnMatches["Review and dismiss own possible matches"]
    AdminMatches["Filter, confirm or dismiss current matches"]
    Recompute["Recompute matches asynchronously and reconcile settings"]
  end
  subgraph ClaimUseCases["Claims and evidence"]
    SubmitClaim["Submit claim: declaration + typed signature + private evidence"]
    Respond["Respond to an information request"]
    ReviewClaim["Review full context; request information, approve or reject"]
  end
  subgraph HandoverUseCases["Safekeeping and handovers"]
    ViewHandovers["View own collection appointments"]
    ScheduleHandover["Schedule, cancel or complete handover"]
    Custody["Record custody events (incl. active claims); update availability"]
  end
  subgraph AdminUseCases["Administration and insight"]
    Moderate["Review report/photos and publish only complete reports"]
    Accounts["Manage accounts, roles and affiliation verification"]
    Reference["Manage categories, campus locations and storage locations"]
    Settings["Configure matching thresholds and reconcile matches"]
    Analytics["View analytics and audit history"]
    Bootstrap["Bootstrap the first administrator"]
  end
  subgraph ServiceUseCases["Platform services"]
    Notifications["Receive in-app notifications"]
    Audit["Write audit and history records"]
    Push["Push saved notifications after commit"]
  end

  Guest -->|"browses and searches"| Browse
  Guest -->|"registers or signs in"| Auth
  User -->|"signs in or out"| Auth
  User -->|"submits with optional photos"| Submit
  User -->|"edits or withdraws"| Manage
  User -->|"reviews own suggestions"| OwnMatches
  User -->|"accepts declaration, signs and claims"| SubmitClaim
  User -->|"answers staff request"| Respond
  User -->|"checks appointments"| ViewHandovers
  User -->|"reads inbox"| Notifications
  Staff -->|"moderates notices"| Moderate
  Staff -->|"reviews claims"| ReviewClaim
  Staff -->|"reviews matches"| AdminMatches
  Staff -->|"schedules or completes"| ScheduleHandover
  Staff -->|"records deposits and transfers, including during claims"| Custody
  Admin -->|"manages users and roles"| Accounts
  Admin -->|"maintains reference data"| Reference
  Admin -->|"tunes weights and thresholds"| Settings
  Admin -->|"reads analytics"| Analytics
  Admin -->|"bootstraps once with secret"| Bootstrap
  Admin -->|"moderates notices"| Moderate
  Admin -->|"reviews claims"| ReviewClaim
  Admin -->|"reviews matches"| AdminMatches
  Admin -->|"schedules or completes"| ScheduleHandover
  Admin -->|"records deposits and transfers"| Custody
  System -->|"recomputes after commit and on a timer"| Recompute
  System -->|"persists deduplicated notices"| Notifications
  System -->|"persists history and audit rows"| Audit
  System -->|"delivers saved notices"| Push
  OwnMatches -.->|"confirmed match notification"| Notifications
  SubmitClaim -.->|"claim notifications"| Notifications
  Moderate -.->|"owner notification"| Notifications
```

### UC-01 Submit a lost or found notice

**Actor:** Registered user. **Preconditions:** Signed in; reference data available.
**Main flow:** Open report form → choose Lost/Found → enter public facts → choose category/time/
location or check "I don't know the location" (unknown location stores no location fields) → for found choose arrangement (and storage location if required) → optionally upload up
to five PNG/JPEG/WebP photos (max 5 MiB each, preview before submit) → add optional private
identifiers → submit → API validates, persists, writes audit/status history, returns notice in
`SUBMITTED` → UI shows confirmation. Photo uploads lock the report row, validate content, store
bytes outside MySQL with opaque keys, and record `image_origin='USER_UPLOAD'`.
**Alternate:** Invalid fields or unsupported/oversized files return 400/413 and keep the form;
unpublished notices are visible only to the owner and moderators.
**Postcondition:** Notice is queued for moderation; no public visibility yet; after-commit match
re-evaluation is scheduled.

### UC-02 Claim a found item

**Actor:** Registered user (claimant). **Preconditions:** Found notice is published and `AVAILABLE`;
claimant is not the reporter.
**Main flow:** Open item detail → enter private ownership evidence (20–4,000 chars) → read and
accept the versioned claimant declaration and type your full display name to sign it → optionally
attach up to five PNG/JPEG/PDF files (max 5 MiB each) → submit → API locks the item,
validates the declaration and signature, creates a pending claim and history/audit/notification →
claimant tracks the claim and can respond to information requests with appended text.
**Alternates:** Declaration not accepted or signature mismatch 400; duplicate active claim 409;
unavailable/unpublished item 409; own report 409; foreign claim or evidence returns 404.
**Postcondition:** Claim is private and pending with its declaration snapshot, signed name and
acceptance time stored; item remains available until approval; evidence is downloadable only by the
claimant and administrators with `no-store` responses.

### UC-03 Review, approve, and collect an item

**Actors:** Staff member or administrator reviewer, claimant. **Preconditions:** Pending claim;
reviewer is neither claimant nor report owner.
**Main flow:** Reviewer opens the claim review context (full found report and actual photos,
reporter/claimant details, signed declaration, private evidence previews, other claims, matching
information, current custody/availability/history) → may request information, start review,
approve, or reject with a reason → approval reserves the item and notifies claimant; the reviewer
may record a custody transfer live from the same drawer without changing the claim → a staff member
or administrator schedules collection for the approved claim → claimant sees the appointment and
notification → at the desk, a different authorised staff member or administrator records completion
time and notes → item becomes `RETURNED`, state/custody history and notification are written.
**Alternates:** Invalid transition 409; self-review 403; future/invalid completion time 400/409;
cancel appointment preserves reservation; at most one non-cancelled handover per item is enforced in
MySQL.
**Postcondition:** Item is returned; claim remains approved; full history is retained.

### UC-04 Review a match suggestion

**Actor:** Staff member or administrator. **Preconditions:** Pending current `rules-v3` suggestion
at or above the configured minimum threshold; eligible reports.
**Main flow:** Open queue → inspect score, strength, per-factor breakdown (including photo
similarity with explanations such as `IMAGE_SIMILAR`, `IMAGE_NOT_PROVIDED`, or
`IMAGE_DUPLICATE_UPLOAD`), and both public previews → confirm or dismiss with a reason → review
history/audit written → on confirmation, both owners receive a notification.
**Alternates:** Already reviewed/changed suggestion 409; ineligible, stale, or below-minimum
snapshots are not shown; lowering or raising thresholds or changing weights reconciles snapshots
immediately through admin settings.
**Postcondition:** Suggestion is `CONFIRMED` or `DISMISSED`; no claim/item state changes.

### UC-05 Inspect analytics and audit history

**Actor:** Administrator. **Preconditions:** `ADMIN` role.
**Main flow:** Open analytics → view overview, category/location/status/outcome breakdowns, and
activity chart (Chart.js with empty states and `<details>` data tables) → open audit → filter by
action/resource/actor/date → page results.
**Alternates:** Invalid days/filter/page returns 400; non-admin returns 403.
**Postcondition:** Read-only view; no operational data changes.

### UC-06 Review custody and update availability / custody

**Actors:** Staff member or administrator, claimant (indirectly). **Preconditions:** Published found report; reviewer is not blocked by the item being `RETURNED`.
**Main flow:** Open the custody record or the custody panel inside a claim/handover drawer -> view current arrangement, storage location, custodian, latest change and full previous-to-new history -> record a deposit or transfer with arrangement, location, custodian, occurred time and notes -> the system stores the previous state and new state in an append-only event, audits it, and leaves report details, claims and handovers unchanged. Availability shows the current state, its meaning, automatic transitions and why manual selection is unavailable; where allowed, an administrator changes `AWAITING_STORAGE`/`AVAILABLE` with a reason.
**Alternates:** Reserved items accept transfers only; returned items are read-only; a deposit is required before availability becomes available; suspending availability with an active claim returns 409; incomplete arrangement/location/custodian returns 400.
**Postcondition:** Current custody and history reflect the change; availability follows the workflow rules and history is recorded.

### UC-07 Review and publish a report

**Actors:** Staff member or administrator. **Preconditions:** Report in `SUBMITTED` or `IN_REVIEW`.
**Main flow:** Open report moderation -> review the complete report, uploaded photos (actual images), reporter details, claims, matches, custody/availability and the publishing checklist -> resolve blockers if any (for found items, record a complete deposit) -> choose Publish or Reject with a reason -> the server re-runs validation; when no blockers remain it updates publication status, history, audit and notifies the reporter.
**Alternates:** Blocking issues (missing name/description/category/date/location or incomplete found custody) return 409 `REPORT_INCOMPLETE` and keep the report unpublished; a missing optional photo or awaiting-storage item is only a warning; destructive transitions on reserved/returned or actively claimed items remain blocked.
**Alternate — published edit:** when the owner changes public details or photos of a `PUBLISHED` report, the report returns to `IN_REVIEW` with `report_status_history` and audit `REPORT_RESUBMITTED_FOR_REVIEW`; it is hidden from public pages and matching until staff approve it again. Private-identifier-only edits keep it published.
**Postcondition:** Report status and history are updated consistently; the public board shows published reports only. Publishing sets a default `expires_at`; a scheduled sweep warns owners before expiry and archives expired reports only when no active claim, scheduled handover, or reserved/returned/awaiting-storage item blocks it.

## 8. Acceptance criteria

The release is acceptable for the course baseline when:

1. V1–V17 Flyway migrations apply cleanly to MySQL 8.4 (and MySQL 9.6/9.7); the schema snapshot
   aligns with the migrations; all 24 database/migration checks pass; 7 orphan foreign-key probes
   are rejected with MySQL 1452; the schema has 33 application tables, 33 primary-key constraints,
   59 foreign keys, 119 indexes, 21 unique constraints, and 33 CHECK constraints.
2. The full Maven suite passes 128/128 with 0 failures, errors, or skipped tests: 84 integration
   tests across 16 `@SpringBootTest` classes (`AdminInsightsIntegrationTest` 3,
   `AdminAccountIntegrationTest` 2, `ApiErrorContractIntegrationTest` 2, `AuthIntegrationTest` 9,
   `ClaimAndSafekeepingIntegrationTest` 5, `DatabaseFoundationTest` 9, `DemoSeedIntegrationTest` 1,
   `HandoverIntegrationTest` 5, `MatchingIntegrationTest` 17, `ModerationWorkflowIntegrationTest` 2,
   `NotificationIntegrationTest` 5, `NotificationWebSocketIntegrationTest` 3,
   `OpenApiDocumentationIntegrationTest` 2, `ReportIntegrationTest` 12, `SpaServingIntegrationTest` 3,
   `ReviewDeclarationAndCustodyIntegrationTest` 4) plus 43 unit tests across 5 classes
   (`UserAccountServiceTest` 6, `ImageFeatureExtractorTest` 11, `ImageFeatureServiceTest` 5,
   `MatchingRecomputeSchedulerTest` 4, `RuleBasedMatchScorerTest` 17). A generated OpenAPI 3.1
   document is served at `/v3/api-docs` and an interactive Swagger UI at
   `/swagger-ui/index.html` (97 operations across 79 paths).
3. Frontend verification passes: 57 Vitest tests in 12 files, `vue-tsc --noEmit`, and the Vite
   production build.
4. API-level end-to-end verification passed 72/72 scenarios on a freshly migrated sample-seeded
   database through the Vite proxy on 21 December 2026; the script was updated for the claimant
declaration payload on 22 December 2026 (script and report in `docs/testing/e2e/`);
   21 fresh Chromium viewport screenshots are in `docs/testing/screenshots/final-2026-12-21/`
   (the older 9 screenshots are pre-V12).
5. The single-origin production deployment is locally verified on 21 December 2026 (fresh
   migrations, SPA routes, health, auth, CSRF, uploads, restart persistence) and publicly deployed
   on Railway on 22 December 2026 at https://app-production-5fd7a090.up.railway.app (TLS/HSTS,
   auth/CSRF, reports/photos, matching, claims/roles/custody/handover, WebSocket notifications,
   analytics, restart persistence; evidence in `docs/testing/evidence/railway-cloud-verification.md`).
6. No secret, `.env`, evidence file, `target/`, `node_modules/`, or `dist/` is committed.
7. Known residual gaps are recorded honestly: archived reports cannot be restored/reopened through
   the API/UI, matching factor weights are read-only (thresholds are configurable), `revoked_tokens`
   cleanup is not automated, `staff_storage_locations` is not enforced, private object storage is
   not integrated, browser-driven automated end-to-end tests are absent, and cloud-plan limits apply
   (Railway Trial workspace, Railway-provided `*.up.railway.app` domain, single app instance).

## 9. Glossary and assumptions

- **Public facts:** category, title, public description, approximate time/place, public status,
  public photos or illustrative placeholder.
- **Private identifiers:** owner-only/reviewer-only facts supplied during report/claim.
- **Custody:** physical responsibility history, not a claim decision.
- **Unknown location:** explicit report state (`event_location_unknown = TRUE`) where the reporter does not remember where the item was lost or found; stored with no location id/description and excluded from location matching.
- **Claimant declaration:** versioned statement accepted (with a typed full-name signature, identity and timestamp) before a claim is submitted; stored with the claim and reviewable by administrators.
- **Reservation:** approval state that prevents other claims; not collection.
- **Current match snapshot:** latest fingerprint-versioned score for a report pair; older snapshots
  remain stored for traceability.
- **Strength vs review:** `POTENTIAL`/`STRONG` describes score tier; `PENDING`/`CONFIRMED`/`DISMISSED`
  describes human review status.
- **Image origin:** `USER_UPLOAD` photos are genuine uploads eligible for matching; `DEFAULT`
  placeholders are illustrative, derived from category/title, and never stored or scored; `NONE`
  means no display image.
- **Same-origin SPA:** the production Spring Boot process serves the built SPA and `/api` together;
  the Vite dev server proxies `/api` (including WebSocket) locally.
- **CSRF guard:** `CookieCsrfGuardFilter` plus Spring Security `CsrfFilter` verify the double-submit
  token for browser mutations that lack an explicit `Authorization` header.
- Assumptions: campus policy for locations/storage/expiry will be configured; staff perform identity
  checks; production will use TLS, secure cookies, strong per-install secrets, and persistent
  private file storage.
