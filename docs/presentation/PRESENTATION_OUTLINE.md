# Presentation Outline and Presenter Guide

**Deck:** `The_Found_Desk_Presentation.pptx` — **16 slides, 16:9, speaker notes included**, rebuilt to
match this outline exactly.
**Talk length:** 10 minutes + Q&A (a short live demo can be offered during Q&A if time allows).
**Screenshot folder for every visual:** `docs/testing/screenshots/final-2026-12-21/` (21 Chromium
viewport screenshots captured 21 Dec 2026).

## How to present in 10 minutes

| # | Slide | Topic | Time | Duration | Cumulative |
|---:|---|---|---|---|---|
| 1 | Title | The Found Desk | 0:00–0:20 | 0:20 | 0:20 |
| 2 | Problem & Goals | Campus lost-and-found pain, privacy, goals | 0:20–0:50 | 0:30 | 0:50 |
| 3 | Users & Roles | Guest / Registered User / Staff / Administrator | 0:50–1:20 | 0:30 | 1:20 |
| 4 | System Architecture | Vue 3 SPA → Spring Boot 4.2 REST + STOMP → MySQL 8.4-compatible | 1:20–2:00 | 0:40 | 2:00 |
| 5 | Database Design | 33 tables, keys, constraints, Flyway V1–V17 | 2:00–2:35 | 0:35 | 2:35 |
| 6 | Reporting & Privacy | Reports, photos, provenance, public vs private, moderation | 2:35–3:10 | 0:35 | 3:10 |
| 7 | Seven-Factor Matching | `rules-v3` weights, thresholds, photo features, explanations | 3:10–4:05 | 0:55 | 4:05 |
| 8 | Matching Reliability | Snapshots, async worker, repair, settings reconciliation | 4:05–4:40 | 0:35 | 4:40 |
| 9 | Claims, Safekeeping & Handover | Evidence, claim states, reservation, custody, handover | 4:40–5:15 | 0:35 | 5:15 |
| 10 | Admin Workspace, Notifications & Analytics | Moderation, review queues, WebSocket, Chart.js | 5:15–5:55 | 0:40 | 5:55 |
| 11 | Security | JWT cookie, BCrypt, CSRF guard, RBAC, uploads, secrets | 5:55–6:40 | 0:45 | 6:40 |
| 12 | Frontend Experience | 22 views / 24 routes, redesign, states, accessibility | 6:40–7:20 | 0:40 | 7:20 |
| 13 | Testing & Verification | 127 backend, 24 DB, 56 Vitest, 72/72 E2E (21 Dec), 21 screenshots | 7:20–8:15 | 0:55 | 8:15 |
| 14 | Deployment | Single image, Railway HTTPS, optional Caddy HTTPS, volumes, health | 8:15–8:45 | 0:30 | 8:45 |
| 15 | Team Contributions & Challenges | 20/13/12/11 planning split, five real challenges & fixes | 8:45–9:30 | 0:45 | 9:30 |
| 16 | Conclusion & Roadmap | Outcomes, limitations, next steps, Q&A | 9:30–10:00 | 0:30 | 10:00 |

**Timing rules of thumb:** spend the most time on slides 7 and 13 (the two "how it works / how we
know" slides); if you fall behind, shorten slides 5, 9, and 14 to one sentence each rather than
skipping slide 11 or 13. The whole talk is about 1,350–1,450 spoken words.

---

## Slide 1 — Title

**On the slide:** *The Found Desk · University Lost & Found Management System* — Chaima Abouhas,
Bouchra Ouakili, Ilyass Ougaaddi, Ghita Sadek · Course project · Final presentation · 25 December
2026 · tagline **"Report it. Find it. Get it back."**

**Key points**
- Product name and one-line purpose: a privacy-minded campus lost-and-found desk.
- Team (4 members), course, defense date 25 December 2026.
- Tagline: "Report it. Find it. Get it back."

**Suggested visual:** `01-home-guest.png` (guest home hero) as a full-bleed or side panel.

**Speaker notes (0:20):** "Good morning. We are Team The Found Desk, and this is our University Lost
and Found Management System. Our tagline is simple: report it, find it, get it back. In the next ten
minutes we'll show how it works, how it is secured, and how we verified it."

**Demo / Q&A hint:** Have the running app open on a second tab already signed in as the demo admin;
do not demo on the title slide.

---

## Slide 2 — Problem & Goals

**Key points**
- **Campus pain:** lost-and-found notices are scattered across chat groups, posters, and paper
  logs; finders and owners cannot see each other's reports, and handovers are hard to track.
- **Privacy & trust:** ownership claims contain sensitive details (IDs, receipts, distinguishing
  marks) that must never appear on a public notice board; physical custody must be traceable.
- **Goals:**
  - one searchable desk for lost and found reports;
  - explainable possible-match suggestions, not automatic ownership decisions;
  - private claims with evidence and a reviewable decision;
  - recorded custody, scheduled handover, and completion;
  - staff/admin oversight, audit trail, and analytics;
  - configurable campus policy (categories, locations, storage, thresholds).

**Suggested visual:** `13-public-item-detail.png` (public item detail showing only privacy-safe
fields), with a small "scattered notices → one desk" callout.

**Speaker notes (0:30):** "Today lost-and-found at a university is scattered: chat groups, posters,
paper logs. Worse, the details that prove ownership are exactly the details you cannot post
publicly. So we built one desk with three goals: report and search items in one place, suggest
possible matches with a transparent explanation, and keep ownership evidence, custody, and handover
private and auditable. A match is never proof of ownership."

**Demo / Q&A hint:** If asked "why not just a group chat?", point to privacy, custody history, and
the review workflow.

---

## Slide 3 — Users & Roles

**Key points — capability matrix**

| Capability | Guest | Registered User | Staff | Administrator |
|---|---|---|---|---|
| Browse/search published items, view public detail | Yes | Yes | Yes | Yes |
| Create/edit/withdraw own reports, upload photos | — | Own only | Own only | Own only |
| Submit claims + private evidence; view own claims/handovers | — | Yes | Yes | Yes |
| See own possible matches; dismiss for self | — | Yes | Yes | Yes |
| Moderation queue and publish/reject notices | — | — | Yes | Yes |
| Review claims (not own/conflicted), matches, handovers, safekeeping | — | — | Yes | Yes |
| Accounts, verification, staff grant/revoke, suspension | — | — | — | Yes |
| Reference data, matching settings, analytics, audit logs | — | — | — | Yes |

- Finder and claimant are **activities**, not separate account types; a user can be both.
- Roles are stored in `users`/`roles`/`user_roles`; the backend is authoritative, the SPA route
  guard is only a convenience.

**Suggested visual:** `15-user-desk-welcome.png` (signed-in user desk) with the matrix simplified to
four columns on the slide.

**Speaker notes (0:30):** "Everyone can browse. A registered user reports items, uploads photos,
gets possible matches, and submits private claims with evidence. Staff handle the operational
queues: moderation, claims, matches, handovers, and safekeeping. Administrators add accounts,
verification, reference data, matching thresholds, analytics, and audit. A user who loses something
and later finds something is just one account doing two activities."

**Demo / Q&A hint:** Show the role badge / nav difference between student and admin if showing the role difference
later.

---

## Slide 4 — System Architecture

**Key points**
- **Frontend:** Vue 3 + TypeScript SPA, Vite 8, Pinia, Vue Router, Axios, Chart.js, `@stomp/stompjs`,
  served on the **same origin** as the API (Vite dev proxy locally, packaged into the app image in
  production).
- **Backend:** Spring Boot 4.2 on Java 21. REST API under `/api/v1` (97 routes) + STOMP WebSocket
  endpoint `/api/v1/ws`.
- **Data:** MySQL 8.4-compatible / InnoDB via Flyway (V1–V17) and Spring `JdbcTemplate`; private file stores
  for report photos (`report-images`) and claim evidence (`private-evidence`) with metadata/opaque
  keys in MySQL.
- **Request path:** browser → security filter chain (JWT cookie/bearer resolution, CSRF double-submit
  guard, role/ownership checks) → controllers/services → MySQL + file stores.
- **Async matching:** publishing/editing a report triggers a post-commit recompute on a bounded
  async worker in a fresh `READ_COMMITTED` transaction, with retries and periodic repair.

**Suggested visual:** slide-native architecture diagram (browser → SPA → API → MySQL/files); optional
screenshot `02-admin-analytics-top.png` to show the SPA served from the same app.

**Speaker notes (0:40):** "The SPA is a Vue 3 TypeScript app. It talks to a Spring Boot 4.2 REST API
on the same origin, so cookies and CSRF work without cross-origin tricks. The API also exposes a
STOMP WebSocket for notifications. MySQL (8.4 in the Compose bundle, 9.7 on Railway) stores
everything relational, versioned by Flyway migrations one through seventeen, while photos and claim evidence live in private file stores with
only metadata and opaque keys in the database. Matching recalculates asynchronously after each
commit, so publishing stays fast and a failure can be repaired."

**Demo / Q&A hint:** Emphasize single origin (not separately hosted SPA and API) — it is the root of
the CSRF discussion on slide 11.

---

## Slide 5 — Database Design

**Key points**
- **33 application tables**, normalized to **3NF**, in MySQL 8.4-compatible / InnoDB, utf8mb4.
- **59 foreign keys**, **21 unique constraints**, **33 CHECK constraints**, 33 primary keys,
  119 indexes; fresh check found **0 orphan rows** and rejected 7 orphan-child inserts (MySQL 1452).
- **Flyway V1–V17**; `schema.sql`/`seed.sql` snapshots are checked against migrations by the 24
  database contract tests.
- **ERD overview:** users/roles → reports (`item_reports` + kind-specific `lost_report_details` /
  `found_report_details`) → photos, status/recovery/state histories → claims + evidence + responses
  → custody events → handovers + history; matching (`match_suggestions`, `match_factors`,
  `match_dismissals`, `match_review_history`); notifications, audit logs, `system_settings`.
- Separate state owners: publication, lost recovery, found availability, claim status, custody,
  handover. Generated nullable unique keys enforce "one active handover per item" and "one current
  match snapshot per pair".

**Suggested visual:** slide-native ERD overview (grouped boxes); optional screenshot
`07-admin-match-breakdown.png` to show normalized seven-factor snapshot rows rendered in the UI.

**Speaker notes (0:35):** "The schema is 33 tables in third normal form. The key design idea is that
different concerns have different state owners: publication status, lost recovery, found
availability, claim status, custody events, and handovers are separate tables with their own
history. MySQL enforces the important invariants itself: 59 foreign keys, 21 unique constraints
including generated keys for one active handover and one current match snapshot, and 33 check
constraints. Flyway migrations one to seventeen build it from empty."

**Demo / Q&A hint:** Likely question: "How do you prevent two completed handovers?" Answer:
generated nullable unique key + row locks, tested under concurrency (FT-25).

---

## Slide 6 — Reporting & Privacy

**Key points**
- **Lost and found reports** share public fields (category, title, description, event date,
  location, optional photo) and keep private identifiers in separate detail tables.
- **Photos:** PNG / JPEG / WebP validated by file signature (not client MIME type); max **5 photos ×
  5 MiB** per report; row lock prevents concurrent uploads passing 5.
- **Image origin provenance (V12):** `image_origin` distinguishes `USER_UPLOAD` from `DEFAULT`
  placeholder; `DEFAULT` placeholders never earn photo-match points and user uploads always win.
- **Private vs public:** public responses never include private identifiers, reporter university
  identity, claim evidence, or internal notes; unpublished photos are visible only to owner/staff/
  admin.
- **Moderation:** staff/admin transitions lock the report row; rejection requires a reason; active
  claims/reservations block archive/expiry; every decision writes status history + audit.

**Suggested visual:** `19-report-create-top.png` (guided report form with privacy sections) with
`20-report-create-photos.png` (photo panel) as a secondary image.

**Speaker notes (0:35):** "A report separates what the campus may see from what only the owner and
administrators may see. Photos are validated by content, limited to five files of five megabytes,
and tagged with an origin so a built-in placeholder image is never treated as visual evidence.
Moderation is row-locked: rejecting a notice requires a reason, and the database refuses to archive
an item that is still under an active claim or reservation."

**Demo / Q&A hint:** Likely question: "What stops someone uploading a huge image?" Slide 8: decode
limits. Also mention content-signature validation and 5 MiB cap.

---

## Slide 7 — Seven-Factor Matching (`rules-v3`)

**Key points**
- **Weights (total 100):** IMAGE **30**, CATEGORY **15**, NAME **15**, DESCRIPTION **15**,
  CHARACTERISTICS **15**, DATE **5**, LOCATION **5**.
- **Thresholds:** potential **45**, strong **75** (configurable; admin settings).
- **Content-based photo features:** grayscale layout, edge structure, colour/brightness histograms,
  difference hashes, edge-orientation gradients with small rotation/shift tolerance — not URLs or
  file names.
- **Duplicate cap 0.50:** the same stored file (byte-identical SHA-256) on both reports gives at most
  0.50 similarity (15 of 30 points) with `IMAGE_DUPLICATE_UPLOAD`, so identical uploads cannot carry
  a match alone.
- **DEFAULT exclusion:** `DEFAULT` placeholder rows are skipped; no photo → `IMAGE_NOT_PROVIDED`
  with the image weight redistributed across the other factors.
- **Explanations:** every factor persists points, code, and plain-English text; matched pairs are
  symmetric, stored as immutable snapshots, and shown to users and admins. Advisory only.

**Suggested visual:** `16-user-matches-cards.png` (score dial, factor chips with decimals) and/or
`18-user-match-breakdown.png` (full seven-factor breakdown).

**Speaker notes (0:55):** "This is the heart of the system. Every lost and found pair is scored on
seven factors: photo similarity thirty, category fifteen, name fifteen, description fifteen,
distinguishing characteristics fifteen, date five, and location five. Photos are compared by actual
content — layout, edges, colour, brightness, hashes and gradients — not by file name. If both
reports upload the exact same file, similarity is capped at zero point five so the same upload
cannot score a match by itself. Placeholder images never count. Forty-five is a possible match,
seventy-five is strong. Every factor stores its points and a sentence explaining why, so users and
administrators can see exactly why a pair was suggested. And it is always a suggestion, never proof
of ownership."

**Demo / Q&A hint:** Likely questions: why these weights (hand-tuned heuristic, not ML,
configurable); why 45/75 (calibrated so text-strong pairs pass while different brands/colours
fail); what about re-encoded copies (limitation: byte-identical only, perceptual hashing is future
work).

---

## Slide 8 — Matching Reliability

**Key points**
- **Snapshots + fingerprint:** each suggestion is an immutable snapshot with algorithm version
  (`rules-v3`), settings fingerprint, score, strength, factor rows, and one-current-pair uniqueness.
- **Async bounded worker:** recompute runs after commit in a fresh `READ_COMMITTED` transaction, on
  a bounded pool (1 thread, queue 1000); **3 attempts** with **1.5 s** retry delay; exhausted or
  rejected work goes to a repair set retried by a **5-minute periodic repair**; queued work is
  deduped.
- **Settings signature reconciliation:** before match reads, the stored threshold/weight signature
  is compared with the applied configuration; a change triggers reconciliation — lowering the
  threshold creates newly eligible matches, raising it retires them, weight changes rescore.
- **Decode limits & cache:** reject images over **36,000,000 pixels** or **12,000 px** on a side
  before decode; corrupt files are skipped without failing the match; bounded LRU feature cache
  **(512)**, failures not cached.
- **Batched queries:** match list responses batch report/factor/dismissal lookups and include factor
  explanation text.

**Suggested visual:** `05-admin-matches-list.png` (admin match queue); optional
`06-admin-match-review-drawer.png` for the snapshot view.

**Speaker notes (0:35):** "Matching is easy to get wrong under real traffic. A suggestion is a
frozen snapshot with a fingerprint of the settings that produced it. Recompute happens asynchronously
after commit, with three retries, a five-minute repair sweep for failures, and de-duplication of
queued work. Before anyone reads matches, a settings signature check reconciles thresholds and
weights, so changing a threshold takes effect immediately. Image decoding is size-limited and
cached in a bounded LRU, and unreadable files never poison the cache."

**Demo / Q&A hint:** Likely question: "What if the worker fails?" Answer: repair set + periodic
retry, covered by `MatchingRecomputeSchedulerTest` (4 tests).

---

## Slide 9 — Claims, Safekeeping & Handover

**Key points**
- **Private claim + evidence:** claimant submits ownership details and up to five PNG/JPEG/PDF
  evidence files (5 MiB each, content-validated, private store, owner/admin downloads only,
  `no-store`).
- **Claim state machine:** `PENDING` → `UNDER_REVIEW` ↔ `ADDITIONAL_INFO_REQUESTED` → `APPROVED` /
  `REJECTED` / `CANCELLED`; one active claim per claimant per item (DB unique guard); conflicted
  reviewers (claimant or report owner) get 403.
- **Approval reserves, not returns:** approval atomically sets found item to
  `RESERVED_FOR_COLLECTION`; only completed handover sets `RETURNED`.
- **Custody events:** append-only `REPORTED`, `DEPOSITED`, `TRANSFERRED`, `RELEASED`, `COLLECTED`;
  latest event is current arrangement/custodian/location; availability moves only between
  `AWAITING_STORAGE` and `AVAILABLE`.
- **Handover:** schedule → cancel/reschedule → complete; one non-cancelled and one completed
  handover per item enforced by generated unique keys plus row locks; concurrency yields exactly one
  201/200 and one 409.

**Suggested visual:** `09-admin-claims.png`; alternates `10-admin-handovers.png`,
`11-admin-safekeeping.png`, `21-user-claims.png`.

**Speaker notes (0:35):** "A claim is private: submission text and evidence are visible only to the
claimant and administrators. Approving a claim does not mean the item went home — it only reserves
it. Custody is an append-only event log, so the latest event always tells us where the item is.
Handover is scheduled, can be cancelled or rescheduled, and is completed by a second administrator;
the database guarantees one active appointment and one completion per item even under concurrent
requests."

**Demo / Q&A hint:** Likely question: "Why a second administrator?" Separation of duties; plus
claimant/report-owner conflict-of-interest is blocked.

---

## Slide 10 — Admin Workspace, Notifications & Analytics

**Key points**
- **Admin workspace:** moderation, claims, matches (review + reconcile), handovers, safekeeping,
  accounts & affiliation verification, reference data (categories, campus/storage locations,
  matching settings), audit log.
- **Notifications:** in-app inbox with unread count, read / mark-all-read; dedupe key per
  recipient + event; created inside the same transaction as the workflow change and pushed
  **after commit** over authenticated STOMP `/api/v1/ws` to `/user/queue/notifications`; REST polling
  (60 s) remains the fallback.
- **Analytics:** Chart.js panels backed by SQL aggregates — overview metrics, reports by
  category/status, claims by status, handovers by outcome, daily activity (7–90 days); each chart
  has an accessible `<details>` data table and an empty state.
- **Audit:** filterable timeline (action, resource, actor, date) with actor display names.

**Suggested visual:** `03-admin-analytics-charts.png` (admin analytics charts); alternates
`08-admin-moderation.png`, `02-admin-analytics-top.png`.

**Speaker notes (0:40):** "Administrators get one workspace for every queue: moderation, claims,
matches, handovers, safekeeping, accounts, reference data, and audit. Notifications are written in
the same transaction as the workflow change and pushed after commit over an authenticated WebSocket,
with polling as a fallback, so a claimant sees an approval or a handover time immediately. Analytics
are real SQL aggregates rendered with Chart.js, and every chart has a data table behind a details
element for accessibility. In the browser check, the admin analytics page rendered eight metric
cards, five charts, five data tables, and zero empty charts."

**Demo / Q&A hint:** Likely question: "Does the WebSocket leak data?" No — authenticated handshake
with the same JWT, user-specific destination, no evidence payload; tested by
`NotificationWebSocketIntegrationTest`.

---

## Slide 11 — Security

**Key points**
- **Authentication:** BCrypt password hashes; short-lived JWT (**15 minutes**) in an **HttpOnly,
  SameSite=Strict** cookie (Secure in production); bearer token also accepted for API clients;
  logout revokes the token ID in MySQL (`revoked_tokens`); issuer/expiry/revocation validated.
  Every JWT carries `ver` = `users.auth_version`; each decode also checks that the account is
  `ACTIVE` and the version matches, so suspension/reactivation and STAFF grant/revoke invalidate
  existing tokens immediately (`401` clears the stale cookie and public auth entry points ignore it).
- **CSRF double-submit guard:** `CookieCsrfGuardFilter` runs before Spring's `CsrfFilter`; unsafe
  requests without an `Authorization` header must send `X-XSRF-TOKEN` equal to the `XSRF-TOKEN`
  cookie (constant-time compare). **Bug found in production smoke and fixed:** Spring Security 7's
  OAuth2 resource-server matcher exempted anything its bearer resolver could authenticate — and our
  resolver also read the JWT cookie, so authenticated browser mutations skipped CSRF. Regression
  test added.
- **Single origin:** Axios sends `withCredentials` + `withXSRFToken`; `VITE_API_BASE_URL` removed;
  cookie rotates per authenticated response, so clients read the latest cookie (Axios does).
- **RBAC + conflicts:** `USER`/`STAFF`/`ADMIN`; staff operational queues; admin-only accounts,
  reference data, analytics, audit, settings; claimant/report-owner cannot review own claim.
- **CORS, validation, errors:** explicit origin config; Bean Validation → consistent error envelope
  (`code`, `message`, status) with no stack traces; uploads limited (type, 5 MiB, 5 files, image
  pixel/side limits); secrets only via environment variables (`.env.example`,
  `.env.production.example` placeholders; JWT generation commands documented).

**Suggested visual:** `06-admin-match-review-drawer.png` (role-protected admin review drawer) or a
simple "defense in depth" diagram; mention `19-report-create-top.png` for private-field separation.

**Speaker notes (0:45):** "Security is layered. Passwords are BCrypt; the browser holds a
fifteen-minute JWT in an HttpOnly cookie and logout revokes it; suspension, reactivation and role changes bump a per-user session version checked on every request, so old tokens stop working immediately. CSRF uses a double-submit cookie,
but during production smoke testing we found a real bug: Spring Security 7's resource-server CSRF
matcher exempted any request its bearer resolver could authenticate, and ours also read the cookie
— so signed-in browser writes skipped CSRF. We added a filter that requires the header for every
unsafe cookie request and a regression test. On top of that: role checks on the server, conflict
checks on claim review, strict upload limits, and no secrets in the repository."

**Demo / Q&A hint:** High-value Q&A slide — see "Anticipated Q&A" below (JWT cookies vs
localStorage, CSRF, BCrypt).

---

## Slide 12 — Frontend Experience

**Key points**
- **Scale:** **22 views / 24 routes** covering public home and item detail, auth, report create/edit,
  user desk (reports, matches, claims, handovers, notifications, profile), and admin workspace.
- **2026 editorial redesign:** "The Found Desk" identity — navy/cobalt/cream/coral/lime/lavender
  palette, Bricolage Grotesque + DM Sans + Instrument Serif, oversized type, photo collages, sticker
  chips, reduced-motion support, local fonts and photography.
- **States:** consistent loading / empty / error / success states, retry on bootstrap network
  failure, 401 clears session and redirects to login; report edit preserves the exact UTC instant
  across timezones (H-1 fix).
- **Accessibility:** drawers use `role="dialog"`, `aria-modal="true"`, labels, focus moved inside,
  Escape closes and restores focus (verified in Chromium + Vitest); charts expose `<details>` data
  tables and empty states instead of blank canvases.
- **Display:** score format (integer when whole, one decimal otherwise), strongest factor chips
  first, photo provenance labels, responsive desktop/tablet/phone layouts.
- **Verification:** 56 Vitest tests, `vue-tsc --noEmit`, Vite production build, 21 fresh screenshots.

**Suggested visual:** `17-user-match-drawer.png` (accessible match drawer) plus a small strip of
`15-user-desk-welcome.png`, `19-report-create-top.png`, `03-admin-analytics-charts.png`.

**Speaker notes (0:40):** "The frontend is a 22-view, 24-route Vue 3 single-page app. We redesigned
it this cycle into an editorial identity — bold colour blocks, local photography, local fonts,
subtle motion with reduced-motion support. Under the visuals we fixed real UX bugs: the report edit
form now preserves the exact instant across timezones, cancelled admin prompts no longer send
requests, partial photo batches keep successes, and a 401 clears the session. Drawers are real
dialogs with focus management, charts always have a readable data table, and the whole thing is
covered by 56 Vitest tests plus type-check and production build."

**Demo / Q&A hint:** If showing the app, open the user Matches page and the admin match drawer;
press Escape to show focus behaviour.

---

## Slide 13 — Testing & Verification

**Key points**
- **Backend:** **127 tests, 0 failures, 0 errors, 0 skipped - BUILD SUCCESS** on a freshly recreated
  isolated `lost_found_test` (23 Dec Docker Compose MySQL 8.4 / Java 21 / Maven 3.9.12, 6m54s;
  `test-db-init` drops and recreates the test database each run):
  **84 integration across 16 `@SpringBootTest` classes + 43 unit across 5 classes**.
- **Database:** **24** migration/design checks; fresh structural verification — 33 tables, 33 PKs,
  59 FKs, 119 indexes, 21 unique, 33 CHECK, all InnoDB/utf8mb4, 0 orphan rows, Flyway V1–V17;
  7 orphan-child inserts rejected (1452).
- **Frontend:** **56 Vitest tests** in 12 files; `npm run typecheck` passes; `npm run build` passes.
- **API docs:** generated OpenAPI 3.1 (`/v3/api-docs`, 97 operations across 79 paths) and Swagger UI
  (`/swagger-ui/index.html`); `OpenApiDocumentationIntegrationTest` (2) verifies both and API security.
- **API error contract:** `ApiErrorContractIntegrationTest` (2) verifies 400 `INVALID_PARAMETER`,
  400 `INVALID_REQUEST_BODY`, and 415 `UNSUPPORTED_MEDIA_TYPE` all use the uniform
  `{timestamp,status,code,message}` envelope; `AuthExceptionHandler` covers unexpected 500s too.
- **Live E2E:** **72 passed, 0 failed** (21 Dec 2026) against a fresh isolated `lost_found_e2e`
  database (V1–V16 + demo seed at that run; current schema is V1–V17) through the Vite proxy;
  refreshes CSRF from the rotated cookie and polls for async matching.
- **Browser (Chromium, 21 Dec 2026):** guest home clean (only expected 401 `/users/me` probe); admin
  login/logout; mark-all-read 200 via Axios + CSRF guard; analytics 8 cards / 5 canvases / 5 data
  tables / 0 empty; match drawer dialog semantics + Escape; user desk pages; **21 screenshots**.
- **Production bundle (local simulation, 21 Dec run):** image build, fresh volume, Flyway V1–V16,
  `/`, SPA route, `/healthz` 200, `/users/me` 401, bootstrap 201, login 200, POST without XSRF 403,
  report 201, photo 201, image 200, publish 204, persistence across restart.
- **Pre-submission audit changes (22 Dec 2026) + Phase 3 finalization (23 Dec 2026):** V17 +
  published-edit re-moderation, STAFF claim-review notifications, automatic expiry warnings/archiving,
  immediate JWT invalidation, reference-data audit, custody enum alignment, global API error-contract
  coverage, clean test-database reset, `storageLocationId` edit prefill and withdraw-button guards;
  re-verified with 127 backend, 24 DB and 56 frontend tests. Not yet cloud-verified on Railway
  (last cloud verification remains `d25e245`, schema V16).

**Suggested visual:** a contact sheet of 4 screenshots (`03-admin-analytics-charts.png`,
`06-admin-match-review-drawer.png`, `16-user-matches-cards.png`, `21-user-claims.png`) plus a
results table; the full set is in `docs/testing/screenshots/final-2026-12-21/`.

**Speaker notes (0:55):** "We verified in layers. The backend has one hundred twenty-seven tests —
eighty-four integration against real MySQL and forty-three unit — all passing on a freshly recreated
isolated test database. The database contract adds twenty-four checks, and a fresh inspection confirmed thirty-three
tables, fifty-nine foreign keys, 119 indexes, and zero orphan rows. On the frontend, fifty-six Vitest tests,
type-check, and production build all pass. Our live end-to-end script ran seventy-two checks
against a fresh database through the website origin: seventy-two passed, zero failed. In a real
Chromium session we checked analytics, notifications with the CSRF guard, the accessible match
drawer, and captured twenty-one fresh screenshots. And the single-image Docker bundle passed a
local smoke test, including persistence across a container restart."

**Demo / Q&A hint:** Likely question: "Are the tests honest?" Point to the isolated DB, the
bug log with tests added after real bugs (CSRF guard, timezone, threshold refresh), and the stated
limitations (no browser automation suite, E2E is an API script).

---

## Slide 14 — Deployment

**Key points**
- **Single Docker image** (`Dockerfile`): Node 24 builds the SPA, Maven/Java 21 builds the Spring
  Boot jar, `eclipse-temurin:21-jre` runtime serves both from one origin (`/app/static` + API).
- **`compose.prod.yaml`:** MySQL 8.4 + app + optional Caddy HTTPS profile (`deploy/Caddyfile`,
  automatic TLS for `APP_DOMAIN`, proxies REST and `/api/v1/ws`).
- **Persistent volumes:** `mysql_data`, `report_images`, `private_evidence`, Caddy data/config.
- **Environment/secrets:** `.env.production.example` (DB passwords, `JWT_SECRET`,
  `BOOTSTRAP_ADMIN_SECRET`, `FRONTEND_ORIGIN`, `APP_DOMAIN`, `COOKIE_SECURE=true`); never commit
  real values; never load the demo seed.
- **Health check:** unauthenticated `GET /healthz`; app port bound to loopback unless Caddy fronts it.
- **Live on Railway (22 Dec 2026):** **https://app-production-5fd7a090.up.railway.app** — branch
  `final-submission`, commit `d25e245`, root `Dockerfile`; one `app` service (Spring Boot + Vue SPA),
  a separate private Railway MySQL service, a persistent volume at `/data`, and Railway's HTTPS edge
  (TLS 1.3, HSTS, `wss://`). `docker-entrypoint.sh` prepares the root-owned `/data` directories and
  drops to user `app`. Bootstrap secret cleared after the first admin (`503 ADMIN_BOOTSTRAP_DISABLED`).
  Verified against the public URL: **105/105 main + 14/14 after-restart** checks, plus real-browser
  login/CSRF, live WebSocket notification, item photo, `/admin/analytics` (5 charts + 5 data tables)
  and `/admin/claims`; see `docs/testing/evidence/railway-cloud-verification.md`. The live instance
  currently serves commit `d25e245` (schema V16); the local V17/audit changes await commit and redeploy.
- **Limits (honest):** Railway Trial workspace, Railway-provided `*.up.railway.app` domain, no custom
  domain/paid plan/SLA, single app instance + one MySQL + one `/data` volume, Flyway advisory for
  MySQL 9.7, Swagger/OpenAPI enabled by default; the self-hosted Compose + Caddy profile was verified
  locally only (not on a public VPS).

**Suggested visual:** `01-home-guest.png` (the app as served by the single image) or a deployment
diagram (Railway edge → app service → MySQL + `/data` volume).

**Speaker notes (0:30):** "Deployment is one Docker image that contains both the built Vue app and
the Spring Boot API, so browser, cookies, CSRF, and WebSocket all share one origin. The entrypoint
prepares the root-owned `/data` volume directories and drops to the non-root app user. The app is
live on Railway at https://app-production-5fd7a090.up.railway.app: one app service, a separate
private MySQL service, a persistent volume at `/data`, and Railway's HTTPS edge. We verified the live
URL end to end — 105 checks before restart and 14 after a service restart with no data loss — plus
real-browser login and CSRF, live WebSocket notifications, analytics charts and data tables, and
admin claims. The self-hosted Compose + Caddy bundle is also included and was verified locally."

**Demo / Q&A hint:** Likely question: "What are the cloud limits?" Honest answer: Railway Trial
workspace with a Railway-provided domain; single instance, one MySQL service, one `/data` volume;
Swagger/OpenAPI still enabled; the self-hosted Caddy profile was not run on a public VPS. Live URL:
https://app-production-5fd7a090.up.railway.app.

---

## Slide 15 — Team Contributions & Challenges

**Key points**
- **Contributions (56 team-phase commits, agreed responsibility mapping):** Chaima Abouhas **20**
  (team lead, backend integration, matching, reports/claims/handovers, notifications, security);
  Bouchra Ouakili **13** (requirements/SRS, architecture, database design/ERD, documentation);
  Ilyass Ougaaddi **12** (frontend, UI, API integration, dashboards, presentation assets);
  Ghita Sadek **11** (testing/QA, regression coverage, bug tracking, test documentation).
- **Finalization commits:** 18 follow-up commits by Chaima Abouhas under the local `chaimae101`
  identity (photo-similarity matching + provenance, reliability hardening, frontend fixes + Vitest,
  CSRF guard, single-image deployment, E2E evidence, rebuilt presentation, documentation alignment,
  OpenAPI/Swagger UI feature with CSRF-enabled Try it out, updated docs/evidence and final
  count/status commits; 74 commits on `main` at hand-off and 82 commits through `7002b1b`),
  documented transparently in `docs/CONTRIBUTION_PLAN.md`; a 15 Dec author-metadata history rewrite
  is backed up locally, the final tree including the V17/audit and Phase 3 finalization commits is
  delivered on `origin/final-submission`, and `origin/main` has not
  been force-pushed.
- **Key challenges & solutions:**
  1. **Spring Security 7 CSRF exemption** for cookie-authenticated requests → custom
     `CookieCsrfGuardFilter` + regression test.
  2. **Timezone corruption** on report edit → explicit UTC↔local helpers and preserving the original
     UTC string when untouched; UTC+3/UTC−5 tests.
  3. **Matching staleness** after threshold/weight changes → settings signature reconciliation
     before reads.
  4. **Async reliability** of after-commit recompute → bounded worker, 3 retries, 5-minute repair,
     dedupe, independent transaction.
  5. **Fresh-clone test database** missing → Compose `test-db-init` auto-creates `lost_found_test`;
     documented env/JWT generation.

**Suggested visual:** `06-admin-match-review-drawer.png` or `05-admin-matches-list.png` (the area
where several fixes landed); keep the challenge list as the main slide content.

**Speaker notes (0:45):** "The team split followed four responsibility areas: Chaima led backend
integration and security, Bouchra analysis and database design, Ilyass frontend, and Ghita testing —
twenty, thirteen, twelve, and eleven team-phase commits. Chaima also made the finalization commits
after that, mostly matching, security, deployment, frontend hardening and documentation, documented in our
contribution plan along with a December fifteenth author-metadata rewrite whose backup stays local.
Five challenges stood out: Spring Security 7 silently exempting cookie requests from CSRF — fixed
with our own guard; a timezone bug in report editing; stale matching after threshold changes; async
recompute reliability; and a missing fresh-clone test database."

**Demo / Q&A hint:** Be ready to explain the Git history rewrite honestly: author name/email
metadata only, backup refs `backup/pre-author-rewrite-20261215` and
`refs/original/refs/heads/main`, remote `origin/main` still at old history, push/alignment pending explicit
authorization; delivery branch `final-submission` is the shared updated branch.

---

## Slide 16 — Conclusion & Roadmap

**Key points**
- **Delivered:** full-stack Found Desk — 33-table MySQL schema (V1–V17), Spring Boot 4.2 API
  (97 REST routes + STOMP), Vue 3 SPA (22 views / 24 routes), explainable seven-factor matching
  with async reliability, published-edit re-moderation, automatic expiry warnings/archiving,
  private claims/custody/handover, STAFF+ADMIN notifications, analytics, audit including
  reference-data changes, immediate JWT invalidation, single-image HTTPS deployment, 127 backend +
  24 DB + 56 frontend tests, previous 72/72 live E2E (script updated), 21 screenshots.
- **Live cloud deployment:** Railway public HTTPS at **https://app-production-5fd7a090.up.railway.app**
  (branch `final-submission`, commit `d25e245`); **105/105 main + 14/14 after-restart** checks plus
  real-browser login/CSRF, live `wss://` WebSocket notification, item photo, analytics and admin
  claims checks (`docs/testing/evidence/railway-cloud-verification.md`).
- **Limitations (honest):** Railway Trial workspace + Railway-provided domain (no custom domain,
  paid plan, SLA or multi-replica/HA); duplicate detection is byte-identical SHA-256 only; matching
  is a heuristic (edge false positives/negatives); frontend tests are unit/component (no browser
  automation in npm); no email delivery; local file stores (`/data` volume); simple STOMP broker for
  a single API instance; matching weights read-only and archived reports cannot be restored; GitHub
  `origin/main` is not aligned, and the latest V17 changes are not yet cloud-verified on Railway.
- **Next steps:** Git remote alignment with explicit authorization, custom domain / paid plan for
  long-term hosting, perceptual duplicate hashing for re-encoded photos, heuristic tuning from real
  usage, automated browser test suite, object storage and broker relay for scale, restoring archived
  reports, a matching-weight settings UI, and a browser-driver suite in CI.
- **Thank you — Questions?** Tagline: "Report it. Find it. Get it back."

**Suggested visual:** `15-user-desk-welcome.png` or a closing card with the tagline and the verified
public URL **https://app-production-5fd7a090.up.railway.app**.

**Speaker notes (0:30):** "To conclude: The Found Desk delivers the full journey — report, explain,
claim, hand over — on a normalized MySQL schema, a secured Spring Boot API, and a redesigned Vue
frontend, verified by one hundred twenty-five backend tests, fifty-five frontend tests, twenty-four
database checks, and seventy-two live end-to-end checks (script updated after the 21 December run).
It is live on Railway at https://app-production-5fd7a090.up.railway.app, where 105 main checks and
14 after-restart checks passed, plus real-browser login, CSRF, WebSocket, analytics and admin-claims
checks. We are honest about what remains: Git remote alignment with explicit authorization, a custom
domain or paid plan for long-term hosting, perceptual duplicate detection, more heuristic tuning,
and a browser test suite. Thank you — we are happy to take questions."

**Demo / Q&A hint:** Offer a 2–3 minute live demo during Q&A: open home as guest → sign in as
`demo.admin@demo.lostfound.test` → Analytics → Matches review drawer → Notifications mark-all-read
→ sign in as `demo.student@demo.lostfound.test` → Matches. Keep a second browser profile ready.

---

## Anticipated Q&A topics

| Topic | Short answer to give | Evidence to point to |
|---|---|---|
| **Architecture** | Vue 3 SPA (same origin) → Spring Boot 4.2 REST `/api/v1` + STOMP `/api/v1/ws` → MySQL 8.4-compatible/InnoDB + private file stores; async matching worker after commit. | Slide 4; `docs/system-design/DESIGN_REPORT.md` |
| **Database keys & constraints** | 33 tables in 3NF; 33 PKs, 59 FKs, 21 unique constraints (incl. generated nullable keys: one active handover per item, one current match snapshot per pair, one active claim per claimant/item), 33 CHECKs, 119 indexes; 0 orphan rows; V1–V17. | Slide 5; §6 of `TEST_REPORT.md`; `database/migrations/` |
| **JWT in cookies vs localStorage** | HttpOnly, SameSite=Strict (Secure in production), 15-minute TTL: JavaScript cannot read it, so XSS cannot exfiltrate the token; logout revokes the token ID server-side; every token's `ver` claim is checked against `users.auth_version` and `ACTIVE` status, so suspension/reactivation/role changes invalidate tokens immediately (stale cookies cleared on 401). Bearer tokens remain for non-browser clients. CSRF is the trade-off, handled with the double-submit guard. | Slide 11; `SecurityConfiguration.java`, `AuthIntegrationTest` |
| **CSRF & the bug found** | Double-submit cookie (`XSRF-TOKEN` → `X-XSRF-TOKEN`, constant-time compare) enforced by `CookieCsrfGuardFilter` before Spring's `CsrfFilter`; found that Spring Security 7's resource-server matcher exempted cookie-authenticated requests via the bearer resolver, so authenticated browser writes skipped CSRF; fixed + regression test; cookie rotates per authenticated response (Axios reads the latest). | BUG-16/FT-52; `AuthIntegrationTest.authenticatedCookieMutationsAlsoRequireCsrfToken` |
| **BCrypt** | Passwords stored only as BCrypt hashes; generic login errors prevent account enumeration; no hash/token ever serialized. | `UserAccountServiceTest`, `AuthIntegrationTest` |
| **Seven-factor matching & image similarity** | Weights IMAGE 30, CATEGORY 15, NAME 15, DESCRIPTION 15, CHARACTERISTICS 15, DATE 5, LOCATION 5; thresholds 45/75; photo features compare content (layout, edges, colour/brightness histograms, dHashes, gradients with small rotation/shift tolerance); missing photo redistributes its weight; symmetric scoring. | Slide 7; `RuleBasedMatchScorerTest`, `ImageFeatureExtractorTest` |
| **DEFAULT exclusion** | V12 adds `image_origin` (`USER_UPLOAD`/`DEFAULT`); `DEFAULT` placeholder rows never earn photo points and user uploads always take precedence. | `ImageFeatureServiceTest`, `MatchingIntegrationTest.defaultPlaceholderImagesNeverEarnPhotoPointsWhileUploadsDo` |
| **Duplicate cap** | Byte-identical upload (same SHA-256) on both reports is capped at 0.50 similarity = 15 of 30 image points, explanation `IMAGE_DUPLICATE_UPLOAD`; limit: re-encoded/resized copies are not detected yet (perceptual hashing on roadmap). | `ImageFeatureServiceTest`, E2E scenario 1, `RuleBasedMatchScorerTest` |
| **Async recompute & reconciliation** | Post-commit work on a bounded worker in a fresh `READ_COMMITTED` transaction; max 3 attempts with 1.5 s delay; failures kept in a repair set retried every 5 minutes; queued work deduped; reading matches checks a settings signature and reconciles thresholds/weights before returning results. | `MatchingRecomputeSchedulerTest`, `MatchingIntegrationTest` threshold/weight tests, E2E polling |
| **Uploads & limits** | Report photos PNG/JPEG/WebP by content, 5 files × 5 MiB; claim evidence PNG/JPEG/PDF 5 × 5 MiB; private evidence store with owner/admin-only `no-store` downloads; images over 36M pixels or 12,000 px/side rejected before decode; corrupt files skipped; LRU cache of 512 without caching failures. | `ReportIntegrationTest`, `ClaimAndSafekeepingIntegrationTest`, `ImageFeatureExtractorTest`, `ImageFeatureServiceTest` |
| **Concurrency** | Report row lock for photo uploads, claim/handover row locks and generated unique keys for one active claim, one non-cancelled handover, one completed handover, one current match snapshot; concurrent publish tested for one suggestion and one notification per owner. | `ReportIntegrationTest.concurrentPhotoUploadsCannotExceedTheFivePhotoLimit`, `HandoverIntegrationTest`, `MatchingIntegrationTest` |
| **Tests & evidence** | 128 backend (85 integration + 43 unit), 24 DB checks, 57 Vitest, typecheck + build, 72/72 live E2E on a fresh `lost_found_e2e` DB (21 Dec; script updated), Chromium browser checks, 21 screenshots, production bundle local smoke, Railway cloud verification 105/105 main + 14/14 after restart (22 Dec, schema V16); final V17 + returned-image privacy fix at `50d27b1` deployed and live-checked 24 Dec 2026 (cloud script not re-run after `50d27b1`). | Slide 17; `docs/testing/TEST_REPORT.md`; `docs/testing/e2e/`; `docs/testing/evidence/railway-cloud-verification.md` |
| **Git contributions** | Team-phase history: 56 commits mapped 20/13/12/11 after a 15 Dec author-metadata rewrite (backup refs `backup/pre-author-rewrite-20261215` and `refs/original/refs/heads/main`); plus 29 finalization/fix commits by Chaima under local `chaimae101` (85 commits through `ca5d7b1`; `50d27b1` adds the final returned-image privacy fix and tests, with the final documentation/submission-record commit on top; delivered on `origin/final-submission`, the default branch). `origin/main` is the preserved old 23-commit history; no force-push was performed. The repository is public since 24 Dec 2026. | `docs/CONTRIBUTION_PLAN.md` |
| **Deployment status** | **Live on Railway: https://app-production-5fd7a090.up.railway.app** (branch `final-submission`, final fix commit `50d27b1`, root `Dockerfile`; one app service, private Railway MySQL, `/data` volume, Railway HTTPS edge). Verified 105/105 main + 14/14 after restart on 22 Dec (commit `d25e245`, schema V16), plus real-browser login/CSRF, live `wss://` WebSocket notification, analytics and admin-claims checks; final V17 + image-privacy deployment `50d27b1` health/API/frontend bundle live-checked 24 Dec 2026 (cloud script not re-run after `50d27b1`). Self-hosted `compose.prod.yaml` + Caddy bundle locally verified only. Limits: Trial workspace, Railway-provided domain, single instance, Swagger/OpenAPI enabled by default. | Slide 17/20; `docs/testing/evidence/railway-cloud-verification.md`; ?19 of `TEST_REPORT.md`; `docs/DEPLOYMENT.md` ?2 |

## Presenter honesty checklist

- Claim only the verified public deployment and URL: **https://app-production-5fd7a090.up.railway.app**
  (Railway Trial workspace, Railway-provided domain, single instance; no custom domain or paid plan).
  Do not claim the self-hosted Caddy profile was run on a public VPS.
- Use `final-submission` (the public default branch) for the final code; `origin/main` is preserved
  old history and no force-push was performed.
- Say "heuristic" for matching, "byte-identical" for duplicate detection, and "API-level script +
  manual Chromium checks" for browser/E2E evidence (the npm suite is unit/component).
- Quote the final numbers only: **128** backend tests (85 integration + 43 unit), **24** DB checks,
  **57** Vitest, **72/72** E2E (21 Dec), **105/105 + 14/14** cloud checks (22 Dec, commit `d25e245`,
  schema V16), **21** fresh screenshots; current schema is **V1?V17**. Final commit `50d27b1` was
  deployed and live-checked on 24 Dec 2026 (health/API/returned-image privacy/frontend bundle); the
  full cloud script was not re-run after `50d27b1`.
- The final ZIP is `Group20.zip` for the officially confirmed four-member Group 20 team: Chaima Abouhas
  (202353080182), Bouchra Ouakili (202353080134), Ilyass Ougaaddi (202353080183) and Ghita Sadek
  (202353080187).

## Post-delivery improvements (22 December 2026)

- New migrations V13–V16: explicit unknown event location (`event_location_unknown` + CHECK), `claim_declarations`, custody `previous_*` state columns with backfill, natural-wording cleanup for reserved sample rows.
- Admin review context endpoints (`/admin/reports/{id}/review-context`, `/admin/claims/{id}/context`) power richer moderation/claim/handover drawers: actual uploaded photos, reporter/claimant profiles, signed declaration, matching information, custody/availability history and publish/decision checks. Publishing blocks incomplete reports with `409 REPORT_INCOMPLETE`.
- Claimants accept a versioned declaration and sign by typing their full account name; the snapshot is stored with the claim. Reports can mark location as unknown (shown as "Location not known"; zero `LOCATION` match points, `LOCATION_UNKNOWN`). Custody can be updated during an active claim with previous-to-new audit history, without editing report details or breaking claims/handovers; the shared custody panel explains availability transitions and restrictions.
- Refreshed verification counts (pre-audit): backend 120/120 tests (77 integration + 43 unit), database checks 23/23, frontend 53/53 plus typecheck/build; V13–V16 validated on a clone of the development database with user rows preserved. Existing diagrams/docs (ERD, UML class, use case, state, activity, sequence, SRS, API, DB, test, tracker) updated accordingly.

## Pre-submission audit improvements (22 December 2026) and Phase 3 finalization (23 December 2026)

- V17 adds `users.auth_version`, `item_reports.expiry_warning_sent_at`, and `ix_reports_expiry`; published edits or photo changes on `PUBLISHED` reports return to `IN_REVIEW` with history/audit; new claims notify active `STAFF` + `ADMIN`; publishing sets a 90-day expiry and a scheduled sweep warns once (7 days) then safely archives expired reports when no active claim, scheduled handover or reserved/returned/awaiting-storage item blocks it; suspension/reactivation and STAFF role changes immediately invalidate existing JWTs (and stale cookies clear on 401); reference-data CRUD is audited; the custody enum matches the DB CHECK while the manual endpoint accepts only `DEPOSITED`/`TRANSFERRED`.
- Phase 3 finalization adds global API error-contract coverage (`INVALID_PARAMETER`, `INVALID_REQUEST_BODY`, `UNSUPPORTED_MEDIA_TYPE`, missing parts/resources, generic 500), deterministic clean test-DB reset, `storageLocationId` in `OwnedReportResponse` for found-report edit prefill, withdraw-button visibility guards, and documentation corrections.
- Refreshed verification (23 Dec 2026): backend **127/127** (84 integration across 16 classes + 43 unit across 5 classes) on a freshly recreated Docker Compose MySQL 8.4 / Java 21 test database, database checks **24/24**, frontend **56/56** in 12 files plus typecheck/build. Not yet cloud-verified on Railway (last cloud verification remains `d25e245`, schema V16).
