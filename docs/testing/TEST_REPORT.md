# Test Report

## University Lost and Found Management System — The Found Desk

| Item | Value |
|---|---|
| Version | 1.5 (post-delivery functional improvements + Railway cloud verification) |
| Date | 2026-12-22 |
| Environment | Windows host; Docker Desktop; `maven:3.9.12-eclipse-temurin-21`; MySQL 8.4; Node 24 / Vite 8 / Vitest 5.1.2; Python 3 |
| Backend suite | **120 passed, 0 failed, 0 errors, 0 skipped - BUILD SUCCESS** on the isolated test database `lost_found_test` (77 integration across 15 `@SpringBootTest` classes + 43 unit across 5 classes) |
| Migration/design checks | **23 passed** (`python -m unittest database.test_migrations`) |
| Database structural verification | **33 application tables, 33 PK constraints, 59 FKs, 118 indexes, 21 unique constraints, 33 CHECK constraints**, all InnoDB/utf8mb4, 0 orphan rows, Flyway V1–V16 |
| Frontend | **53 Vitest tests pass** across 12 test files; `npm run typecheck` passes; `npm run build` passes |
| End-to-end (live API) | **72 passed, 0 failed** against a freshly created isolated `lost_found_e2e` database through the Vite dev proxy at `http://127.0.0.1:5173` (21 Dec 2026) |
| Real-browser verification | Chromium (in-app browser), 21 Dec 2026: guest home, admin login/logout, notifications mark-all-read through the CSRF guard, analytics charts/data tables, admin match-review drawer accessibility, user desk pages |
| Screenshots | 21 fresh viewport screenshots in `docs/testing/screenshots/final-2026-12-21/`; 9 older screenshots (Dec 2026, pre-V12) in `docs/testing/screenshots/` |
| Public cloud deployment | **Verified on Railway (public HTTPS)** — https://app-production-5fd7a090.up.railway.app, branch `final-submission`, commit `d25e245`; **105/105 main + 14/14 after-restart** checks plus real-browser checks (22 Dec 2026); see §10.1 and [`evidence/railway-cloud-verification.md`](evidence/railway-cloud-verification.md) |

## 1. Scope and test strategy

The verification layers below are separate on purpose. Each layer has its own environment and its
own evidence file, and no layer is presented as something it is not.

1. **Database contract tests** (`database/test_migrations.py`) verify numeric migration ordering,
   table/ERD alignment, schema and seed snapshots, constraints, generated keys, history tables, seeded
   settings, V9 affiliation/location/staff additions, V10 notification dedupe / current-pair
   uniqueness / characteristic factor, V11 visual and contextual matching, and V12 image-origin
   provenance (`USER_UPLOAD` vs `DEFAULT`).
2. **Backend integration tests** (14 `@SpringBootTest` classes) run against a real MySQL 8.4 schema
   and exercise HTTP auth, CSRF (including the cookie-authenticated CSRF guard), roles, university
   verification, staff permissions, workflow transitions, concurrency, order-independent matching,
   privacy, report images, notifications/deduplication, WebSocket delivery, moderation/audit,
   analytics, packaged-SPA serving/health, and the opt-in demo seed. The suite runs against an
   isolated test database (`lost_found_test`) with isolated test storage directories so sample
   candidates and manual UI fixtures never pollute test counts.
3. **Backend unit tests** (5 classes) isolate account rules, the explainable rule-based match scorer,
   image feature extraction limits, the bounded image-feature cache, and the asynchronous
   recomputation scheduler.
4. **Frontend unit/component tests** (Vitest + `@vue/test-utils` + jsdom) cover the API client and
   auth store, timezone conversion and display helpers, the chart panel, the matches view drawer,
   the report edit view, the report image manager, and the admin accounts verification prompt.
5. **Frontend type check and production build** (`vue-tsc --noEmit`, Vite 8 build).
6. **Live end-to-end verification** (`docs/testing/e2e/live_e2e.py`) drives the running application
   through the website origin (Vite dev proxy) using the real HTTP API, an isolated freshly migrated
   and demo-seeded database, and the same CSRF flow as the browser. It is an API-level script, not a
   browser automation suite.
7. **Real-browser verification** in Chromium on 21 Dec 2026 against the running application, with
   fresh viewport screenshots saved in `docs/testing/screenshots/final-2026-12-21/`.
8. **Production bundle smoke verification** (local simulation): Docker image build, fresh MySQL
   volume, Flyway V1–V16, SPA routes, `/healthz`, API security, bootstrap/login, CSRF rejection,
   report/photo/publish flow, and persistence across an app container restart.
9. **Railway public cloud verification** (22 Dec 2026, `docs/testing/railway/railway_cloud_verify.py`):
   the deployed public HTTPS URL is exercised with dedicated test accounts for availability/TLS/HSTS,
   auth, cookies, CSRF, reports/photos, matching, claims/declarations, roles, custody, handover,
   notifications, analytics and accounts (105 checks); the app service is then restarted without
   touching volumes and persistence is re-checked (14 checks); real-browser checks cover login/CSRF,
   live `wss://` STOMP notifications, the public item photo page, `/admin/analytics` and
   `/admin/claims`.
10. **Regression discipline:** the full Maven suite runs on a clean isolated database; demonstration
   data stays in a disposable demo/E2E database and is validated inside a rolled-back transaction by
   its own test.

## 2. Environments and isolation

| Purpose | Database | Storage / origin | Notes |
|---|---|---|---|
| Backend test suite | `lost_found_test` (auto-created by the Compose `test-db-init` service for fresh or existing MySQL volumes) | `target/test-report-images`, `target/test-private-evidence` inside the backend-test container | MySQL 8.4 container; Maven and Java 21 run inside `maven:3.9.12-eclipse-temurin-21`; `DB_URL` in `compose.yaml` points at `lost_found_test` |
| Demo / manual sample data | `lost_found` (disposable local database, `demo` Compose profile) | Local `report-images/` and `private-evidence/` | Seeded with `database/demo_seed.sql` via `docker compose --profile demo run --rm demo-seed`; never production; never the test database |
| Live E2E script | `lost_found_e2e` (freshly created isolated database, Flyway V1–V16 + `demo_seed.sql`) | Running API (port 8080) + Vite dev proxy at `http://127.0.0.1:5173` | 21 Dec 2026 run; isolated from both the test database and any working demo data |
| Production bundle smoke | Fresh MySQL named volume in `compose.prod.yaml` (local simulation) | Named volumes `mysql_data`, `report_images`, `private_evidence`; app image serves SPA + API on one origin | Local simulation only; no public host or TLS certificate was provisioned |
| Railway cloud deployment | Railway MySQL service (private network only, `railway` database, volume at `/var/lib/mysql`) | Railway `app` service volume at `/data` (`/data/report-images`, `/data/private-evidence`); public origin https://app-production-5fd7a090.up.railway.app | Different machine/cloud from local development; dedicated synthetic test accounts only; no demo seed; bootstrap secret cleared after first admin |

- The host `JAVA_HOME` is not used for backend verification: Java 21 and Maven run in the Docker
  image. Node/Vitest and Python 3 run on the host.
- MySQL is the project's Docker MySQL 8.4 container, not any pre-existing host MySQL instance.
- The demo seed is opt-in (`demo` profile) and is not applied by Flyway or by normal application
  startup.

## 3. Executed commands

Final pass (21 Dec 2026):

```powershell
python -m unittest database.test_migrations -v
docker compose config --quiet
docker compose --profile test run --rm backend-test mvn --batch-mode test

cd frontend
npm test
npm run typecheck
npm run build
cd ..

# Live E2E against a freshly created isolated database (migrated + demo-seeded),
# API running and Vite dev server on http://127.0.0.1:5173
python docs/testing/e2e/live_e2e.py
```

Targeted runs used during the final pass:

```powershell
docker compose --profile test run --rm backend-test mvn --batch-mode "-Dtest=AuthIntegrationTest" test
docker compose --profile test run --rm backend-test mvn --batch-mode "-Dtest=MatchingIntegrationTest,ImageFeatureExtractorTest,ImageFeatureServiceTest,MatchingRecomputeSchedulerTest,RuleBasedMatchScorerTest" test
docker compose --profile test run --rm backend-test mvn --batch-mode "-Dtest=ReportIntegrationTest,SpaServingIntegrationTest" test
docker compose --profile test run --rm backend-test mvn --batch-mode "-Dtest=NotificationIntegrationTest,NotificationWebSocketIntegrationTest,ModerationWorkflowIntegrationTest" test
```

Database demo reset (disposable demo database only):

```powershell
docker compose --profile demo run --rm demo-seed
```

Production bundle local simulation (using a filled `.env.production`; never the demo seed):

```powershell
docker compose --env-file .env.production -f compose.prod.yaml up -d --build
```

Railway public cloud verification (22 Dec 2026; credentials are read from a local JSON file and are
never printed):

```powershell
python docs/testing/railway/railway_cloud_verify.py `
  --base https://app-production-5fd7a090.up.railway.app `
  --secrets "$env:USERPROFILE/Desktop/found-desk-railway-access.json" `
  --state "$env:TEMP/fd-railway-state.json" `
  --results docs/testing/railway/railway_cloud_results_main.json --phase main

# restart/redeploy the app service (no volume deletion), wait for /healthz 200, then:
python docs/testing/railway/railway_cloud_verify.py `
  --base https://app-production-5fd7a090.up.railway.app `
  --secrets "$env:USERPROFILE/Desktop/found-desk-railway-access.json" `
  --state "$env:TEMP/fd-railway-state.json" `
  --results docs/testing/railway/railway_cloud_results_after_restart.json --phase after-restart
```

## 4. Final results summary

| Suite | Tests | Result |
|---|---:|---|
| Backend integration (`@SpringBootTest`, 15 classes) | 77 | Pass |
| Backend unit (5 classes) | 43 | Pass |
| **Backend total (20 classes)** | **120** | **Pass — 0 failures, 0 errors, 0 skipped, BUILD SUCCESS** |
| Database migration/design checks (`database.test_migrations`) | 23 | Pass |
| Frontend Vitest (12 files) | 53 | Pass |
| Frontend type check (`vue-tsc --noEmit`) | — | Pass |
| Frontend production build (Vite 8) | — | Pass |
| Live E2E (`docs/testing/e2e/live_e2e.py`, 21 Dec 2026) | 72 | Pass — 0 failed |
| Production bundle smoke (local simulation) | — | Pass (see §10) |
| Railway cloud verification — main phase | 105 | Pass — 0 failed (see §10.1) |
| Railway cloud verification — after restart | 14 | Pass — 0 failed (see §10.1) |

## 5. Backend automated suite

Per-class results from the final full run on `lost_found_test`:

| # | Test class | Kind | Tests | Result | Focus |
|---:|---|---|---:|---|---|
| 1 | `AdminInsightsIntegrationTest` | Integration | 3 | Pass | Analytics overview/breakdowns/activity, audit filters, admin-only access |
| 2 | `AdminAccountIntegrationTest` | Integration | 2 | Pass | Account search, staff grant/revoke, suspension/reactivation, affiliation verification |
| 3 | `AuthIntegrationTest` | Integration | 9 | Pass | BCrypt registration, duplicate/malformed input, CSRF (anonymous and cookie-authenticated), HttpOnly JWT cookie, logout revocation, generic login errors, admin route denial, one-time/concurrent bootstrap, expired JWT |
| 4 | `ClaimAndSafekeepingIntegrationTest` | Integration | 5 | Pass | Claim submission/ownership/privacy/evidence, approval conflict and reservation, custody events, availability transitions |
| 5 | `DatabaseFoundationTest` | Integration | 9 | Pass | Schema constraints, reference seeds, transaction rollback, claim/handover uniqueness, report-image privacy, university verification, staff permissions |
| 6 | `DemoSeedIntegrationTest` | Integration | 1 | Pass | Opt-in demo seed applied and validated inside a rolled-back transaction; idempotent counts |
| 7 | `HandoverIntegrationTest` | Integration | 5 | Pass | Scheduling, concurrent schedule (one 201 / one 409), cancel/reschedule, completion, concurrent completion |
| 8 | `MatchingIntegrationTest` | Integration | 17 | Pass | Current explainable matches, thresholds/weights refresh, DEFAULT vs USER_UPLOAD photos, concurrency/order independence, stale snapshots, reconciliation, photo recomputation |
| 9 | `ModerationWorkflowIntegrationTest` | Integration | 2 | Pass | Staff decisions, rejection reason, claim separation, audit, archive/expire locks |
| 10 | `NotificationIntegrationTest` | Integration | 4 | Pass | Inbox ownership, unread counts, read/read-all idempotence, dedupe, notification deep-link data |
| 11 | `NotificationWebSocketIntegrationTest` | Integration | 3 | Pass | Authenticated STOMP connection, after-commit push, unauthenticated handshake rejection, no duplicate push |
| 12 | `ReportIntegrationTest` | Integration | 8 | Pass | Report CRUD/moderation/search, privacy, photos, concurrent photo limit, combined filters, pagination |
| 13 | `SpaServingIntegrationTest` | Integration | 3 | Pass | Packaged SPA shell for client routes without auth, `/healthz`, API routes keep their security instead of falling back to the SPA |
| 14 | `OpenApiDocumentationIntegrationTest` | Integration | 2 | Pass | Generated OpenAPI 3.1 document at `/v3/api-docs` (79 paths / 97 operations, key API routes present, infrastructure routes hidden), Swagger UI at `/swagger-ui/index.html` and `/swagger-ui.html` redirect, API authentication unchanged (401) |
| 15 | `UserAccountServiceTest` | Unit | 6 | Pass | Registration/duplicate email, password hashing, login failures, role assignment, profile update, active-user rules |
| 16 | `ImageFeatureExtractorTest` | Unit | 11 | Pass | Identical/similar photo features, JPEG/resolution/rotation/brightness variation, WebP, PNG on disk, corrupt/unreadable files skipped, pixel/side-length limits, invalid dimensions |
| 17 | `ImageFeatureServiceTest` | Unit | 5 | Pass | Cache reuse, unreadable/corrupt files not cached, bounded LRU eviction, DEFAULT placeholders skipped, duplicate-upload cap |
| 18 | `MatchingRecomputeSchedulerTest` | Unit | 4 | Pass | Retry then success, exhausted failures kept for periodic repair and recovered, dedupe of queued work, runs outside a transaction immediately |
| 19 | `RuleBasedMatchScorerTest` | Unit | 17 | Pass | Full transparent seven-factor score, photo variation, category/location/date conflicts, synonyms, no-photo redistribution, no-description case, date bands, characteristics/word forms, containment name similarity, deterministic symmetry (swaps report order and kinds), invalid kinds/weights |
| 20 | `ReviewDeclarationAndCustodyIntegrationTest` | Integration | 4 | Pass | Unknown location storage/validation/publishing; claim declaration + typed signature + full admin review context with actual photos and matches; publish blockers resolved by custody and server-side `409 REPORT_INCOMPLETE`; custody update during pending/approved claim, previous-state fields, availability rules and handover completion |
| | **Total** | **15 integration + 5 unit** | **120** | **Pass** | 77 integration + 43 unit |

### 5.1 Unit test coverage

| Unit suite | Tests | Cases |
|---|---:|---|
| `UserAccountServiceTest` | 6 | Registration/duplicate email, password hashing, login failures, role assignment, profile update, active-user rules |
| `ImageFeatureExtractorTest` | 11 | Identical photos, JPEG compression/resolution, rotated/dimmer photo, brightness/background replacement, colour changes, WebP from disk, PNG on disk, unreadable/corrupt files, pixel limit, side-length limit, invalid dimensions |
| `ImageFeatureServiceTest` | 5 | Cache reuse, failures not cached (unreadable/corrupt), bounded LRU eviction, DEFAULT placeholders ignored, duplicate uploads capped |
| `MatchingRecomputeSchedulerTest` | 4 | Retry then success and repair-queue cleanup, exhausted failure kept for periodic repair and later recovered, dedupe of queued work, immediate execution outside a transaction |
| `RuleBasedMatchScorerTest` | 16 | Transparent weighted score, photo variations, category/location/date conflicts, synonyms, no-photo weight redistribution, no-description matching, date proximity bands, characteristics and word forms, name containment, deterministic symmetry across report order and kinds, invalid kinds/weights |

### 5.2 New and notable regression tests in the final pass

- `AuthIntegrationTest.authenticatedCookieMutationsAlsoRequireCsrfToken` — an authenticated browser
  (cookie) mutation without `X-XSRF-TOKEN` is rejected; proves the `CookieCsrfGuardFilter` fix for the
  Spring Security 7 resource-server CSRF exemption.
- `MatchingIntegrationTest` — `loweringTheThresholdCreatesNewlyEligibleMatchesAndRaisingItHidesThem`,
  `changingFactorWeightsRefreshesStaleScoresBeforeListingMatches`,
  `defaultPlaceholderImagesNeverEarnPhotoPointsWhileUploadsDo`, plus async awaiting in the
  publish/match assertions (including concurrent publish), so tests wait for the post-commit worker
  instead of racing it.
- `ReportIntegrationTest.concurrentPhotoUploadsCannotExceedTheFivePhotoLimit` — parallel uploads
  serialize on the report row lock and never store more than five photos.
- `SpaServingIntegrationTest` — packaged SPA shell, `/healthz`, and API security not broken by SPA
  forwarding.
- `ImageFeatureExtractorTest` — pixel limit (36,000,000) and side-length limit (12,000 px) rejections
  before decoding, alongside corrupt-file and WebP/PNG coverage.
- `ImageFeatureServiceTest` — cache reuse, no caching of unreadable/corrupt files, bounded LRU
  eviction (512), DEFAULT skipped, duplicate cap (0.50).
- `MatchingRecomputeSchedulerTest` — retry-then-success, exhausted failures retained for periodic
  repair and recovered later, queued-work dedupe, and execution outside the caller transaction.
- `RuleBasedMatchScorerTest.scoringIsDeterministicAndSymmetricAcrossReportOrder` — the symmetry test
  now actually swaps report order/kinds instead of comparing a score with itself.
- Frontend regression specs: `format.spec.ts` / `ReportEditView.spec.ts` (H-1 timezone),
  `api.spec.ts` / `auth.spec.ts` (M-4 401 handling and retry), `AdminAccountsView.spec.ts` (M-3),
  `ReportImageManager.spec.ts` (M-2), `MyMatchesView.spec.ts` (drawer accessibility, factor chips),
  `ChartPanel.spec.ts` (empty state, data table, destroy on empty).

## 6. Database verification

### 6.1 Migration and design contract tests

`python -m unittest database.test_migrations` → **19 tests OK** (2026-12-21). The suite covers:
schema snapshot = all DDL migrations, seed snapshot = V2 reference data, numeric migration ordering,
V12 image origin, V11 visual/contextual matching, V10 dedupe/current-pair/characteristic factor, V9
profiles/locations/staff, required related tables/FKs, reference storage workflows without accounts,
separate report/claim/handover states, token-revocation metadata, found private details/custody
policy, reporter location text, lost recovery history FK, active-claim duplicate guard and private
responses, match-review/handover versioning, V8 history FKs, ERD entities = migration tables, and
revised DFD routing.

### 6.2 Live DB structural verification (21 Dec 2026)

Verified against the migrated MySQL 8.4 database:

| Check | Observed |
|---|---|
| Application tables | 32 |
| Primary-key constraints | 33 |
| Foreign keys | 55 |
| Indexes | 113 |
| Unique constraints | 20 |
| CHECK constraints | 31 |
| Storage engine / charset | All InnoDB / utf8mb4 |
| Orphan rows | 0 |
| Flyway history | V1–V16 applied |
| Orphan-child inserts | 7 attempted, all rejected by MySQL with error 1452, no rows persisted |
| Schema snapshot | Aligns with migrations (`database/schema.sql`) |
| `system_settings` | 15 seeded rows; runtime adds `matching.applied_configuration` (16 after first application start) |

Reference seed data (non-demo): roles, categories, storage arrangements, match factor types (seven
after V11 adds `IMAGE`), 10 sample campus locations marked `UNVERIFIED`, 3 storage locations,
matching thresholds 45/75, and no users/reports/claims/handovers. The opt-in `database/demo_seed.sql`
is exercised inside a rolled-back transaction by `DemoSeedIntegrationTest` and is idempotent.

## 7. Frontend verification

Tooling: Vitest 5.1.2, `@vue/test-utils` 2.6, jsdom 31. `npm test` runs `vitest run`.

| Test file | Tests | Coverage |
|---|---:|---|
| `frontend/src/test/format.spec.ts` | 8 | UTC round-trips; `Europe/Moscow` (UTC+3) wall time and round-trip; seconds preserved across midnight; sub-second display truncation with second precision; `America/New_York` (UTC-5) negative offset without drift; `Z` suffix input; missing/invalid values; display helpers |
| `frontend/src/test/matches.spec.ts` | 4 | `formatScore` (whole scores as integers, fractional with one decimal), `topFactors` strongest-first without mutating the input, empty factors |
| `frontend/src/test/api.spec.ts` | 8 | Same-origin Axios config (`withCredentials`, `withXSRFToken`, XSRF cookie/header names), error normalization (ApiError, network, generic, non-Axios), 401 handler only for protected calls (not login/csrf/403/500), readable messages |
| `frontend/src/test/auth.spec.ts` | 6 | Bootstrap success and role flags, cached 401 as signed out, retry after network failure, shared in-flight bootstrap, `clearSession`, login and logout cleanup even when logout fails |
| `frontend/src/test/AdminAccountsView.spec.ts` | 3 | Verification prompt Cancel sends no PATCH; confirm sends the PATCH with the note; blank note sends `null` |
| `frontend/src/test/ReportImageManager.spec.ts` | 4 | Partial batch upload keeps successes, unsupported file type skipped and batch continues, all-success emission, five-photo limit blocks the batch |
| `frontend/src/test/MyMatchesView.spec.ts` | 5 | Top factor chips and fractional scores on cards, drawer `role="dialog"` / `aria-modal` / Escape / focus restore, empty, error and loading states |
| `frontend/src/test/ChartPanel.spec.ts` | 4 | Empty state instead of empty canvas, custom empty message, chart plus readable data table, chart destroyed when all values become zero |
| `frontend/src/test/ReportEditView.spec.ts` | 3 | Browser-local display with exact original UTC instant (including sub-seconds) preserved when unchanged, edited local time converted back to UTC, load error state |
| **Total** | **45** | **9 files, all passing** |

- `npm run typecheck` (`vue-tsc --noEmit`) — passes.
- `npm run build` (`vue-tsc --noEmit && vite build`, Vite 8 production build) — passes.
- The npm test suite is unit/component only. There is no browser test runner in `package.json`;
  browser evidence comes from the live E2E script and the manual Chromium verification below.

## 8. End-to-end verification (live API, 21 Dec 2026)

- **Result:** 72 passed, 0 failed (`"summary": {"passed": 72, "failed": 0}`).
- **Evidence files:** `docs/testing/e2e/live_e2e.py` (script),
  `docs/testing/e2e/live_e2e_report.json` (structured report), and
  `docs/testing/e2e/live_e2e_output.txt` (console output).
- **Database:** isolated, freshly created `lost_found_e2e` with Flyway V1–V16 and `demo_seed.sql`.
- **Origin:** the running application through the Vite dev proxy at `http://127.0.0.1:5173`, i.e. the
  same single-origin HTTP path the SPA uses.
- **CSRF and async handling:** the script refreshes its `X-XSRF-TOKEN` header from the rotated
  `XSRF-TOKEN` cookie before mutations and polls briefly for asynchronous matching results (the
  post-commit recompute worker is not instantaneous).
- **Run history:** an earlier 18 Dec 2026 run also reported 72/72, but it predated V12 and the new
  CSRF/async behaviour. It is **not** the evidence used here; the 21 Dec run on the current tree is.

| Scenario | Checks | What it exercises |
|---|---:|---|
| Setup | 2 | Admin login through the site proxy; two test accounts registered and logged in |
| 1 — identical photo (Lost published first, then Found) | 17 | Photo upload + moderation publish, async match visibility both ways, symmetric score 84.05, duplicate cap 15/30 with `IMAGE_DUPLICATE_UPLOAD` explanation, all seven factors persisted, one notification per reporter with suggestion link, admin match details `rules-v3` |
| 2 — Found published first, then Lost; angle/lighting variation + synonyms | 6 | Reverse-direction matching, pre-existing matches, angle/lighting photo similarity 28.22 (`IMAGE_VERY_SIMILAR`), synonym pair (Silver smartphone / Mobile phone) at 89.27, mirrored notification |
| 3 — no photos on either side (backpack / school bag synonyms) | 4 | `IMAGE_NOT_PROVIDED` 0 points with image weight redistributed (83.46, STRONG), backpack/school-bag synonyms in NAME |
| 4a — same item name in a different category | 3 | Category conflict but still a candidate from other signals (78.57) |
| 4b — different brands and colours | 1 | No suggestion persisted for conflicting brands/colours |
| 4c — same category, unrelated objects with photos | 1 | No suggestion persisted for unrelated objects in the same category |
| 4d — different location and date still match when other signals are strong | 4 | Supporting-signal behaviour (78.58) with location/date conflict explanations |
| 5 — duplicate prevention after reconcile | 4 | Reconcile does not duplicate current suggestions or notifications for an already-matched pair |
| 6 — admin confirms the L2↔F2 possible match | 4 | Admin review confirmation, review history, both owners notified, no claim/item state change |
| 7 — claim, admin review, handover, recovery | 19 | Claim submission → UNDER_REVIEW → APPROVED with reservation, notifications, handover scheduling/visibility/instructions, completion → item RETURNED, lost report RECOVERED, resolved pair leaves active matches |
| 8 — notification integrity and related links | 7 | No duplicate notifications per event/related item for each user, every notification has a related report/claim/match link, plain-English wording |
| **Total** | **72** | **All passed** |

Broader coverage exercised across the script includes admin login, report creation with photo upload,
public browse/detail, modulo handling, seven-factor matching (photo similarity, duplicate cap,
different angles, synonyms, no-photo redistribution, category/location/date conflict, thresholds),
claims with evidence and approval, handover scheduling/completion, safekeeping, notifications and
their links, moderation, audit and analytics checks, and multi-user flows.

## 9. Real-browser verification (21 Dec 2026)

Performed in Chromium (the in-app browser) against the same running application and isolated
demo-seeded E2E database. The following checks were actually performed:

1. **Guest home** rendered without console errors; the only API error was the expected guest
   `/api/v1/users/me` 401 bootstrap probe.
2. **Admin login through the UI** as the demo admin succeeded.
3. **Notifications "Mark all read"** sent `POST /api/v1/notifications/read-all` through Axios and
   received **200** with the new CSRF guard active.
4. **Admin analytics** rendered **8 metric cards**, **5 chart canvases**, **5 `<details>` data
   tables**, and **0 empty charts**.
5. **Admin match review drawer** exposed `role="dialog"`, `aria-modal="true"`, label
   `"Match review details"`, moved focus inside on open, and closed on **Escape**.
6. **Logout** worked.
7. **Login as the E2E user** and the user desk pages rendered (welcome/desk, matches, match drawer
   and breakdown, report create form and photo panel, claims).
8. **21 fresh viewport screenshots** saved in `docs/testing/screenshots/final-2026-12-21/`
   (`01-home-guest.png` … `21-user-claims.png`). The 9 older screenshots from Dec 2026 remain in
   `docs/testing/screenshots/` and predate V12.

Earlier manual browser checks from the 15 Dec 2026 reliability pass are recorded separately in
`docs/testing/RELIABILITY_QA.md`; they are historical evidence and are not relabelled as 21 Dec
checks here.

## 10. Production bundle smoke verification (local simulation, 21 Dec 2026)

Verified locally with the single-image `Dockerfile` and `compose.prod.yaml` (no public host):

- Docker image build — OK.
- Fresh MySQL named volume; Flyway V1–V16 applied on first start.
- `GET /` → 200; SPA client route → 200 (SPA shell); `GET /healthz` → 200.
- `GET /api/v1/users/me` without a session → 401.
- Admin bootstrap → 201; login → 200.
- `POST` without the `X-XSRF-TOKEN` header → 403.
- Report create → 201; photo upload → 201; owner image → 200; public image → 200 after publish;
  publish → 204.
- App container restart → report and image still served from the named volumes.

The public cloud deployment of the same image is verified separately on Railway in §10.1.

## 10.1 Railway public cloud verification (22 December 2026)

Deployed on Railway (project `mindful-elegance`, environment `production`, region `europe-west4` /
`ams`) using the root `Dockerfile` from branch `final-submission` at commit `d25e245`:

- **Public URL:** https://app-production-5fd7a090.up.railway.app (Railway-provided domain; valid
  Let's Encrypt `*.up.railway.app` certificate, TLS 1.3, HSTS `max-age=31536000; includeSubDomains`).
- **Architecture:** one `app` service (Spring Boot API + built Vue SPA on the same origin, Tomcat on
  the injected port, healthcheck `/healthz`), a separate private Railway MySQL service
  (`mysql.railway.internal`, no public networking), and a Railway volume mounted at `/data` for
  report images (`/data/report-images`) and private claim evidence (`/data/private-evidence`).
  `docker-entrypoint.sh` prepares those directories under the root-owned mount and drops privileges
  to user `app`.
- **Build and migrations:** build `89b8e0a2-b9b4-4976-98d0-ec50e0354c90` succeeded (Dockerfile
  stages + healthcheck). On first boot Flyway validated 16 migrations and applied 8 pending ones to
  reach schema version 16 (MySQL 9.7 via `mysql.railway.internal`); the application started in 10.68 s
  and the matching reconciliation runner completed. Flyway's advisory about MySQL 9.7 being newer than
  its latest verified version (9.4) is logged; no application errors/exceptions were logged.
- **Main verification phase — 105/105 checks** (`railway_cloud_results_main.json`): availability/SPA
  routes/`/healthz`/TLS/HSTS; registration, login, logout and revoked-token rejection; `LF_ACCESS`
  cookie `HttpOnly; Secure; SameSite=Strict; Path=/api/v1`; `XSRF-TOKEN` `Secure; SameSite=Strict;
  Path=/`; unauthenticated protected routes `401`; CSRF missing/mismatched token `403` and valid
  pair accepted; report creation, unknown-location report and validation, PNG photo upload, 5-image
  limit (`409 IMAGE_LIMIT_REACHED`), private/public image access rules, admin publish; matching
  suggestion with seven factors (sum equals score 79.65, `IMAGE_LOW_SIMILARITY` contributes 9.65),
  settings update/restore, reconcile idempotence (one snapshot per pair); claim declaration checks,
  signature mismatch, own-report conflict, claim creation and stored declaration snapshot, role
  restrictions (USER/STAFF/ADMIN), staff review context, approval → `RESERVED_FOR_COLLECTION`,
  custody transfer while reserved, manual availability override rejected, handover scheduling and
  completion → `RETURNED` with `COLLECTED` custody event, notification inbox events, analytics
  overview/breakdowns, audit log, account management/affiliation verification, reference data and
  settings, and preparation of a second published found item.
- **Persistence after restart — 14/14 checks** (`railway_cloud_results_after_restart.json`): the app
  service was redeployed with `BOOTSTRAP_ADMIN_SECRET` cleared (deployment
  `77c7f155-6195-4f17-9001-4920a283ddb8`, SUCCESS; schema already at v16, "No migration necessary";
  startup 4.097 s), without deleting or recreating either volume. Afterwards `/healthz` was `200`;
  accounts could log in; reports, uploaded images (served from `/data`), claims/declarations,
  completed handover, match suggestion snapshot, unknown-location report, analytics totals and admin
  claim context all remained; `POST /api/v1/admin/bootstrap` returned `503 ADMIN_BOOTSTRAP_DISABLED`.
- **Real-browser checks (Chromium on the public HTTPS origin):** login through the SPA-origin API
  with Secure cookies; admin SPA pages `/admin/analytics` (5 Chart.js canvases, 5 "View data table"
  `<details>`, expected headings/totals) and `/admin/claims` (claims #1 Approved, #2 Under review);
  public item page `/items/8` renders the uploaded photo (`/api/v1/items/8/images/9`); WebSocket
  `wss://…/api/v1/ws` STOMP `CONNECT` → `CONNECTED` and `SUBSCRIBE /user/queue/notifications`, and a
  live `MESSAGE` frame `CLAIM_STATUS_CHANGED` ("Claim under review") arrived when an administrator
  moved claim #2 to `UNDER_REVIEW` (a `CLAIM_SUBMITTED` notification was also pushed live).
- **Failed/unverified in the cloud:** no unresolved failures. Not re-run in the cloud: the local
  API-level E2E script (Vite proxy + disposable DB; equivalent cloud checks were run by the dedicated
  verification script). No custom domain/paid plan; Railway Trial workspace. Test accounts and test
  records remain in the cloud database (synthetic data only; the demo seed was not loaded).
- **Full evidence:** [`evidence/railway-cloud-verification.md`](evidence/railway-cloud-verification.md);
  scripts/results: `docs/testing/railway/`; deployment procedure: `docs/DEPLOYMENT.md` §2.

## 11. Functional test cases

Evidence labels used below:

- **Automated** — executed JUnit test in the named class (`backend/src/test/java/...`).
- **E2E** — executed check in `docs/testing/e2e/live_e2e.py` (21 Dec 2026 run, 72/72).
- **Vitest** — executed frontend spec in `frontend/src/test/`.
- **Browser (21 Dec)** — check actually performed in Chromium on 21 Dec 2026 (§9) and/or captured in
  `docs/testing/screenshots/final-2026-12-21/`.
- **Smoke (21 Dec)** — production bundle local smoke check (§10).

No result is invented; where a case was verified only by automated tests or the E2E script, only
that label is given.

| ID | Case | Preconditions / steps | Expected | Evidence | Result |
|---|---|---|---|---|---|
| FT-01 | Register a user | Submit name/email/password | 201, auto-login, user session | Automated — `AuthIntegrationTest`; E2E — setup (two test accounts registered and logged in) | Pass |
| FT-02 | Duplicate email rejection | Register same email again | 400 validation/duplicate | Automated — `AuthIntegrationTest.registrationStoresBcryptHashAndRejectsDuplicateEmail` | Pass |
| FT-03 | Login/logout and revocation | Login, access `/users/me`, logout, reuse token | Cookie session works; logout revokes token; old token rejected | Automated — `AuthIntegrationTest.loginUsesHttpOnlyJwtCookieAndLogoutRevokesTheToken`; E2E — admin login; Browser (21 Dec) — admin login/logout through the UI | Pass |
| FT-04 | Role denial | Signed-in non-admin calls admin API | 403; bootstrap one-time | Automated — `AuthIntegrationTest.regularUserCannotAccessAdminRoutesAndBootstrapIsOneTime`; `ModerationWorkflowIntegrationTest` (student 403) | Pass |
| FT-05 | CSRF enforcement | Unsafe request without/invalid CSRF token, anonymous and cookie-authenticated | 403 | Automated — `AuthIntegrationTest.stateChangingRequestsRequireCsrfToken`, `authenticatedCookieMutationsAlsoRequireCsrfToken`; Browser (21 Dec) — mark-all-read 200 through Axios with CSRF guard; Smoke (21 Dec) — POST without header 403 | Pass |
| FT-06 | Create lost report | Submit lost form with public/private fields | 201 `SUBMITTED`; owner can view; private identifiers hidden publicly | Automated — `ReportIntegrationTest`; E2E — scenarios 1–4 | Pass |
| FT-07 | Create found report | Submit found form with arrangement | 201 `SUBMITTED`; custody policy applied | Automated — `ReportIntegrationTest`, `ClaimAndSafekeepingIntegrationTest`; E2E — scenarios 1–4 | Pass |
| FT-08 | Moderation publish | Staff/admin publishes submitted notices | 204; public list/detail now include notices | Automated — `ModerationWorkflowIntegrationTest`; E2E — every scenario publishes through admin moderation; Smoke (21 Dec) — publish 204 | Pass |
| FT-09 | Public search/filter/pagination | Browse with kind/keyword/category/location/page | Matching page; no private fields | Automated — `ReportIntegrationTest.combinedFiltersAndPaginationReturnOnlyMatchingPublishedReports`; E2E — public browse/detail; Browser (21 Dec) — guest home rendered without errors | Pass |
| FT-10 | Private claim submission | Claim published/available found item | 201 pending claim; owner sees private submission; other user cannot | Automated — `ClaimAndSafekeepingIntegrationTest`; E2E — scenario 7 | Pass |
| FT-11 | Own report cannot be claimed | Claimant = found reporter | 409 | Automated — `ClaimAndSafekeepingIntegrationTest` | Pass |
| FT-12 | Duplicate active claim | Two active claims for same claimant/item | Second 409; rejected claim can be resubmitted | Automated — `ClaimAndSafekeepingIntegrationTest` | Pass |
| FT-13 | Claim approval conflict of interest | Claimant/report owner tries to review | 403 | Automated — `ClaimAndSafekeepingIntegrationTest` | Pass |
| FT-14 | Claim approval reserves item | Different staff/admin approves | 200 `APPROVED`; item `RESERVED_FOR_COLLECTION`; notification created | Automated — `ClaimAndSafekeepingIntegrationTest`; E2E — scenario 7 (UNDER_REVIEW → APPROVED, reserved, notification) | Pass |
| FT-15 | Evidence upload/download privacy | Upload PNG/JPEG/PDF; download as owner/admin; foreign user denied | Valid file stored; invalid/oversize rejected; foreign 404/403 | Automated — `ClaimAndSafekeepingIntegrationTest`; E2E — claim evidence flow | Pass |
| FT-16 | Match suggestion and explanation | Publish matching lost/found reports | Suggestion with score/factors; users see own only; private fields absent | Automated — `MatchingIntegrationTest`; E2E — scenarios 1–4; Browser (21 Dec) — user matches cards, drawer, breakdown captured | Pass |
| FT-17 | Match dismissal privacy | User dismisses own suggestion | Hidden for that user only; other owner still sees | Automated — `MatchingIntegrationTest.userDismissalIsPrivateAndAdminConfirmationOrDismissalIsSeparate` | Pass |
| FT-18 | Admin match review | Confirm pending suggestion with reason | `CONFIRMED`; review history; both owners notified; no claim/item change | Automated — `MatchingIntegrationTest`, `NotificationIntegrationTest`; E2E — scenario 6; Browser (21 Dec) — admin review drawer opened with dialog semantics and closed with Escape | Pass |
| FT-19 | Safekeeping custody | Record deposit/transfer; read current custody/history | Append-only events; latest is current; invalid arrangement/time rejected | Automated — `ClaimAndSafekeepingIntegrationTest`; E2E — safekeeping checks | Pass |
| FT-20 | Availability transition | Move `AWAITING_STORAGE`→`AVAILABLE`; attempt direct reserved/returned | Allowed only for the two states; claim/handover own others | Automated — `ClaimAndSafekeepingIntegrationTest` | Pass |
| FT-21 | Schedule collection | Approved claim, published/reserved item, future time | 201 `SCHEDULED`; claimant notified; one non-cancelled per item | Automated — `HandoverIntegrationTest`; E2E — scenario 7 | Pass |
| FT-22 | Concurrent scheduling | Two admins schedule same item simultaneously | Exactly one 201, one 409; one scheduled row | Automated — `HandoverIntegrationTest` | Pass |
| FT-23 | Cancel/reschedule | Cancel scheduled appointment with reason | `CANCELLED`; reservation retained; reschedule succeeds | Automated — `HandoverIntegrationTest` | Pass |
| FT-24 | Complete handover | Different admin, valid time/notes | `COMPLETED`, item `RETURNED`, custody `COLLECTED`, notification | Automated — `HandoverIntegrationTest`; E2E — scenario 7 (RETURNED + lost recovered + notification) | Pass |
| FT-25 | Concurrent completion | Two admins complete same handover | Exactly one 200, one 409 | Automated — `HandoverIntegrationTest` | Pass |
| FT-26 | Notification inbox and ownership | List, unread count, foreign read/404, mark read/read-all | Private per recipient; idempotent; counts update | Automated — `NotificationIntegrationTest`; Browser (21 Dec) — "Mark all read" POST returned 200 | Pass |
| FT-27 | Live WebSocket push | SPA connects; admin moderates report | HTTP 101; push to the correct recipient before polling | Automated — `NotificationWebSocketIntegrationTest` (authenticated STOMP, after-commit push, no duplicate push) | Pass |
| FT-28 | WebSocket auth rejection | Connect without token | Handshake rejected | Automated — `NotificationWebSocketIntegrationTest` | Pass |
| FT-29 | Analytics | Read overview/breakdowns/activity | Correct aggregates; activity continuous; admin only | Automated — `AdminInsightsIntegrationTest`; Browser (21 Dec) — 8 metric cards, 5 chart canvases, 5 `<details>` data tables, 0 empty charts | Pass |
| FT-30 | Audit filters | Filter by action/resource/actor/date/pagination | Matching audit rows with actor names; invalid filters 400 | Automated — `AdminInsightsIntegrationTest` | Pass |
| FT-31 | Malformed/invalid requests | Invalid JSON, missing fields, invalid page/days | 400 with safe error; no stack trace | Automated — validation assertions in `AuthIntegrationTest`, `ReportIntegrationTest`, `NotificationIntegrationTest`, `AdminInsightsIntegrationTest` | Pass |
| FT-32 | Database constraints | Invalid FK/check/duplicate generated keys | MySQL rejects; transaction rolls back | Automated — `DatabaseFoundationTest`; `database/test_migrations.py` (19); live DB check (7 orphan inserts rejected with MySQL 1452) | Pass |
| FT-33 | Report photo upload and preview | Owner uploads PNG/JPEG/WebP; preview before save and on detail | 201 metadata; image appears in owner/public JSON; invalid file rejected | Automated — `ReportIntegrationTest.reportImagesAreValidatedScopedAndShownOnlyOnEligibleReports`; E2E — photo uploads in scenarios 1–2; Smoke (21 Dec) — upload 201, owner/public image 200; Browser (21 Dec) — report create photo panel captured | Pass |
| FT-34 | Report photo access control | Anonymous requests unpublished image; stranger requests owner image; published image requested publicly | 404 before publication; owner/staff allowed; public image only after publication | Automated — `ReportIntegrationTest`, `DatabaseFoundationTest`; Smoke (21 Dec) — owner and public image 200 | Pass |
| FT-35 | Report photo limit and removal | Upload six images; delete one; upload concurrently | Sixth rejected 409; delete 204; remaining images listed; concurrent uploads never exceed five | Automated — `ReportIntegrationTest.reportImagesAreValidatedScopedAndShownOnlyOnEligibleReports`, `concurrentPhotoUploadsCannotExceedTheFivePhotoLimit`; Vitest — `ReportImageManager.spec.ts` (five-photo limit) | Pass |
| FT-36 | Valuable-item workflow | Submit found report flagged valuable; publish; read public detail | Flag stored/displayed; guidance shown; no invented police procedure | Automated — `ReportIntegrationTest` | Pass |
| FT-37 | University identity privacy | Register with private ID/department; publish report | Owner/admin responses include fields; public responses never include ID/department/note | Automated — `ReportIntegrationTest`, `AdminAccountIntegrationTest` | Pass |
| FT-38 | Affiliation verification | Register with ID; admin verifies; user changes ID | Starts `UNVERIFIED`; admin can verify; identity change resets to `UNVERIFIED` | Automated — `AdminAccountIntegrationTest`; Vitest — `AdminAccountsView.spec.ts` (verification prompt cancel/confirm/blank note) | Pass |
| FT-39 | Staff grant/revoke and route split | Admin grants STAFF; re-login; access workflow and sensitive routes | Workflow 200; accounts/analytics/audit/settings 403; revoke restores 403 | Automated — `AdminAccountIntegrationTest`, `ModerationWorkflowIntegrationTest`, `DatabaseFoundationTest` | Pass |
| FT-40 | Suspension/reactivation | Admin suspends with reason; user logs in; admin reactivates | Login 401 while suspended; 200 after reactivation; audit rows written | Automated — `AdminAccountIntegrationTest` | Pass |
| FT-41 | Sample seed | Run `demo-seed` twice on a clean schema | Fixed demo rows/relationships; bcrypt password matches; second run leaves same counts | Automated — `DemoSeedIntegrationTest`; `database/test_migrations.py` seed snapshot check | Pass |
| FT-42 | Recovery analytics | Complete recovery/handover workflow | Overview exposes recovered count/rate/avg days; location breakdown responds | Automated — `AdminInsightsIntegrationTest`; E2E — scenario 7 marks lost report RECOVERED | Pass |
| FT-43 | Characteristic and word-form matching | Publish calculus textbook (`OTHER`) against textbook (`DOCUMENTS`); publish unrelated `OTHER` items | Textbook is STRONG with `CHARACTERISTICS_MATCH` and `CATEGORY_BROAD_MATCH`; unrelated pair below threshold is neither persisted nor notified | Automated — `RuleBasedMatchScorerTest`, `MatchingIntegrationTest.characteristicRichTextbookMatchesDespiteBroadCategoryAndWordForms` | Pass |
| FT-44 | Order-independent and stale-safe matching | Publish matching reports concurrently and found-first; simulate legacy fingerprint; reconcile on demand | One current suggestion and one notification per owner; stale rows never cause list 409; admin reconcile restores current snapshots | Automated — `MatchingIntegrationTest` (concurrent publish awaits async worker, found-first, stale seed-style fingerprints, reconcile, threshold lowering/raising, weight refresh) | Pass |
| FT-45 | Notification deduplication | Repeat claim/match events; attempt duplicate insert; reseed demo data | One record per logical event; database unique constraint rejects duplicate key; demo notifications reference current eligible suggestions | Automated — `NotificationIntegrationTest`, `DemoSeedIntegrationTest`, `NotificationWebSocketIntegrationTest`; E2E — scenario 8 | Pass |
| FT-46 | Notification deep links | Notifications for match, claim, and staff claim review | Links target exact record query; related item present | Automated — `NotificationIntegrationTest`; E2E — scenario 8 (every notification has a related report/claim/match link) | Pass |
| FT-47 | Homepage visibility and private-data safety | Search characteristic words; check expired report and private keyword | Published textbook discoverable; private identifiers not exposed or searchable; expired notice excluded | Automated — `ReportIntegrationTest.publicSearchFindsCharacteristicWordFormsWithoutLeakingPrivateDataOrExpiredNotices`; E2E — public browse/detail; Browser (21 Dec) — guest home rendered | Pass |
| FT-48 | Item fallback photography | Browse cards/detail for items without uploads | Appropriate local photos shown; uploaded photos remain preferred; DEFAULT placeholders never earn photo points | Automated — `MatchingIntegrationTest.defaultPlaceholderImagesNeverEarnPhotoPointsWhileUploadsDo`, `ImageFeatureServiceTest` (DEFAULT skipped); Build — `npm run build`; Browser (21 Dec) — guest home captured | Pass |
| FT-49 | Staff moderation and claim separation | Staff rejects with/without reason; approves/rejects claims; student tries admin endpoints | Staff decisions persisted + status history + audit + notification; rejection reason required; students 403; submitting a claim does not change item state | Automated — `ModerationWorkflowIntegrationTest`, `ClaimAndSafekeepingIntegrationTest` | Pass |
| FT-50 | State consistency locks | Archive/expire found item with pending claim/approved reserved item; edit/withdraw recovered lost notice | 409 conflict; original statuses preserved | Automated — `ModerationWorkflowIntegrationTest`, `ReportIntegrationTest` | Pass |
| FT-51 | Report edit preserves the instant (H-1) | Open edit form in UTC+3 and UTC-5, save without touching time; edit the time | Untouched value round-trips the exact original UTC instant (incl. sub-seconds); edited local time converts to the right UTC | Vitest — `format.spec.ts`, `ReportEditView.spec.ts` | Pass |
| FT-52 | Cookie-authenticated CSRF guard | Authenticated browser-style POST with wrong/missing `X-XSRF-TOKEN`; then with matching header | 403 without a matching header; 200 with it; `Authorization`-header clients are unaffected | Automated — `AuthIntegrationTest.authenticatedCookieMutationsAlsoRequireCsrfToken`; Browser (21 Dec) — mark-all-read 200; Smoke (21 Dec) — POST without header 403 | Pass |
| FT-53 | Settings reconciliation | Lower threshold, raise threshold, change factor weights, then list matches | Lowering creates newly eligible matches; raising hides them; weight change produces fresh snapshot scoring before reads | Automated — `MatchingIntegrationTest.loweringTheThresholdCreatesNewlyEligibleMatchesAndRaisingItHidesThem`, `changingFactorWeightsRefreshesStaleScoresBeforeListingMatches` | Pass |
| FT-54 | Async recompute reliability | Fail a recomputation, exhaust attempts, enqueue duplicate work | Bounded worker retries (3 attempts, 1.5 s); exhausted failures kept for periodic repair (5 min) and recovered; queued work deduped; runs outside caller transaction | Automated — `MatchingRecomputeSchedulerTest` (4 tests) | Pass |
| FT-55 | Image decode limits and feature cache | Oversized-pixel/side-length images, corrupt files, cache eviction, duplicate uploads | 36M-pixel / 12,000 px images rejected before decode; LRU cache bounded at 512; failures not cached; DEFAULT skipped; duplicate similarity capped at 0.50 | Automated — `ImageFeatureExtractorTest` (11), `ImageFeatureServiceTest` (5) | Pass |
| FT-56 | Single-origin SPA serving and health | Request SPA routes, `/healthz`, and `/api/v1/**` from the packaged app | SPA shell for client routes; `/healthz` 200; API routes keep their security | Automated — `SpaServingIntegrationTest` (3); Smoke (21 Dec) — `/`, SPA route, `/healthz` 200; `/api/v1/users/me` 401 | Pass |
| FT-57 | 401 handling and admin flows (M-1…M-4) | Protected request returns 401; failed bootstrap; admin detail-open error; verification prompt cancel | Session cleared and redirected to login; failed bootstrap retryable; admin errors visible on page; Cancel sends no PATCH | Vitest — `api.spec.ts`, `auth.spec.ts`, `AdminAccountsView.spec.ts`; Build — typecheck/build; Browser (21 Dec) — admin pages rendered | Pass |
| FT-58 | Score/factor display and chart empty states | Matches cards, drawer, chart panel with no/zero values | Whole scores as integers, fractional with one decimal; strongest factor chips first; drawer dialog semantics + Escape + focus restore; empty chart shows state/message and data table | Vitest — `matches.spec.ts`, `MyMatchesView.spec.ts`, `ChartPanel.spec.ts`; Browser (21 Dec) — user matches/drawer/breakdown, analytics 5 canvases + 5 data tables, 0 empty charts | Pass |

## 12. Security and privacy checks

- Passwords are BCrypt hashes; no plaintext/hash/token appears in responses.
- JWT (15-minute access TTL) is stored in an HttpOnly cookie for browsers and is also accepted as a
  bearer token for non-browser clients; expiry, issuer, and revocation are validated.
- CSRF is enforced for every unsafe browser request. `CookieCsrfGuardFilter` runs before Spring's
  `CsrfFilter`: unsafe requests without an explicit `Authorization` header must send
  `X-XSRF-TOKEN` equal to the `XSRF-TOKEN` cookie (constant-time comparison). The cookie rotates on
  authenticated responses, so browser clients must read the latest cookie per mutation (Axios
  `withXSRFToken: true` does).
- The SPA is single-origin (`withCredentials: true`, `withXSRFToken: true`); `VITE_API_BASE_URL` was
  removed so the browser never sends API calls cross-origin in normal operation. Production serves
  SPA + API from one image behind Caddy HTTPS.
- Operational staff/admin workflow routes require `STAFF` or `ADMIN`; accounts, reference data,
  analytics, audit, matching settings, and safekeeping guidance remain `ADMIN`-only.
- Claim review and handover actions reject conflicted actors; student claim submission stays separate
  from staff decisions and cannot mutate item state.
- Moderation transitions lock the report row, require a rejection reason, write actor/reason status
  history and audit records, and cannot archive/expire items locked by active claims or reservation.
- Public item responses exclude private identifiers, reporter university identity, and evidence;
  public keyword search never searches private fields and applies expiry/recovered/returned visibility
  rules.
- Report images are public only for published reports; unpublished images require owner/staff/admin.
  Uploads are limited to five photos per report, 5 MiB each, PNG/JPEG/WebP by content validation;
  the report row lock serializes concurrent uploads. Claim evidence downloads require owner/admin
  authorisation and use `no-store`.
- Image decoding rejects files above 36,000,000 pixels or 12,000 px on a side before decoding.
- Uploaded-photo deduplication is based on SHA-256 of the stored bytes; a byte-identical upload on
  both reports is capped at a 0.50 similarity contribution (`IMAGE_DUPLICATE_UPLOAD`). Re-encoded or
  resized copies are not detected as duplicates.
- University IDs are unique, private, and never auto-verify an account; verification is an explicit
  administrator action and changing the ID/affiliation resets it.
- Notification access is per recipient; the WebSocket handshake validates the same JWT; per-recipient
  dedupe keys and the unique index prevent duplicate inbox records at the database root.
- Audit summaries are generic; private claim text/evidence is not written to notifications or audit.
- `.env`, `.env.production`, secrets, evidence, report images, `target/`, `node_modules/`, and
  `dist/` are excluded from Git; `.env.example` and `.env.production.example` carry placeholders only.
- Secrets (`JWT_SECRET`, `BOOTSTRAP_ADMIN_SECRET`, DB passwords) come from the environment; the
  first administrator is created through the one-time `/api/v1/admin/bootstrap` endpoint with an
  operator-chosen password.

## 13. Bug log and regression evidence

The earlier entries (BUG-01…) were found during implementation and the 15 Dec 2026 reliability
pass; entries from BUG-16 onward were found/fixed in the final verification pass. Status values are
`Fixed` (code changed and verified), `Verified` (covered by executed test evidence), `Expected
behaviour`, or `Resolved operationally`.

| ID | Severity | Description | Resolution | Test / verification evidence | Status |
|---|---|---|---|---|---|
| BUG-01 | High | Personal match dismissal could still allow direct access to the suggestion | Corrected access check; regression test added | `MatchingIntegrationTest.userDismissalIsPrivateAndAdminConfirmationOrDismissalIsSeparate` | Fixed / Verified |
| BUG-02 | High | CSRF cookie scoped to `/api/v1` was unreadable by the SPA at `/register`, causing 403 on register/login | Scoped `XSRF-TOKEN` to `/` | `AuthIntegrationTest` CSRF tests; E2E 72/72 | Fixed / Verified |
| BUG-03 | Medium | Handover completion rejected a future completion time | Expected validation; UI defaults to current time | `HandoverIntegrationTest` | Expected behaviour |
| BUG-04 | Medium | First admin could not review a claim on a report they owned | Expected conflict-of-interest rule | `ClaimAndSafekeepingIntegrationTest` | Expected behaviour |
| BUG-05 | Low | Test database pollution from manual UI fixtures broke clean-schema assumptions | Isolated test database (`lost_found_test`), auto-created by `test-db-init`, and isolated test storage | Final full Maven run on `lost_found_test` (120/120) | Resolved operationally |
| BUG-06 | Low | Deprecated icon package warning | Switched to `@lucide/vue` | `npm run build` | Fixed |
| BUG-07 | Low | TypeScript 7 conflicted with vue-tsc/Volar peer range | Pinned TypeScript 6.0.3 | `npm run typecheck`, `npm run build` | Fixed |
| BUG-08 | High | Demo seed confirmed suggestions pointed at recovered/returned reports and stale fingerprints; `GET /api/v1/matches` returned `409` for the whole Matches tab | V10 retires legacy snapshots and adds current-pair uniqueness; startup/admin reconciliation restores current snapshots; read validation no longer fails on legacy fingerprints; seed marks historical rows non-current and links notifications only to current eligible suggestions | `MatchingIntegrationTest`, `DemoSeedIntegrationTest`; E2E scenario 5 | Fixed / Verified |
| BUG-09 | High | Suggestions below the potential threshold were persisted and created `MATCH_SUGGESTED` notifications for invisible matches | Recompute persists/notifies only scores at or above the configured minimum threshold | `MatchingIntegrationTest.unrelatedItemsBelowTheThresholdAreNotPersistedOrNotified`; E2E scenarios 4b/4c (0 saved) | Fixed / Verified |
| BUG-10 | High | Concurrent or differently ordered report publication could miss valid matches; entire match list failed if one row was stale | Post-commit `READ_COMMITTED` recomputation, one-current-pair uniqueness, stale-row filtering, startup/manual reconciliation | `MatchingIntegrationTest` concurrent-publish and found-first tests; E2E scenario 2 | Fixed / Verified |
| BUG-11 | High | Notification rows had no uniqueness guard; retries or repeated events could insert duplicates | V10 `dedupe_key` + unique `(recipient_id, dedupe_key)`, idempotent repository insert, event-based keys, push only on first creation | `NotificationIntegrationTest`, `NotificationWebSocketIntegrationTest`, `DemoSeedIntegrationTest`; E2E scenario 8 | Fixed / Verified |
| BUG-12 | Medium | "Open related record" navigated to generic lists rather than the actual report/claim/suggestion | Event-aware deep links plus query-driven auto-open in matches, claims, admin claims, and my reports views | E2E scenario 8 (every notification carries its related link); `NotificationIntegrationTest` | Fixed / Verified |
| BUG-13 | Medium | Homepage/public browse missed word variants (`handwriting` vs `handwritten`) and did not filter expired notices | Token/prefix public search over public fields only; `expires_at` filter in search/detail | `ReportIntegrationTest.publicSearchFindsCharacteristicWordFormsWithoutLeakingPrivateDataOrExpiredNotices` | Fixed / Verified |
| BUG-14 | Medium | Fallback item images were mismatched or inappropriate (business books, sunglasses, price-tag key wall, memorial-hall umbrella, coin purse) | Replaced/added authentic local Unsplash/Pexels WebP photos and precise title/category mapping; credits updated | `docs/PHOTO_CREDITS.md`; V12 `image_origin` separates `DEFAULT` placeholders from uploads; screenshots 01/13/16 | Fixed |
| BUG-15 | Medium | Moderation transitions were not row-locked, rejection reason was optional server-side, and archiving/expiring could conflict with active claims; recovered lost notices stayed editable | Row lock, required rejection reason, claim/reservation guards, recovered locks, explicit audit summaries | `ModerationWorkflowIntegrationTest`, `ReportIntegrationTest`, `DatabaseFoundationTest` | Fixed / Verified |
| BUG-16 (SEC-01) | Critical | Spring Security 7 OAuth2 resource-server CSRF matcher exempted requests resolvable by the custom bearer resolver, which also read the HttpOnly JWT cookie — authenticated browser mutations skipped CSRF (`POST /api/v1/auth/logout` without a token returned 204; a wrong token was accepted). Found in production smoke. | Added `CookieCsrfGuardFilter` before `CsrfFilter`: unsafe requests without an `Authorization` header must send `X-XSRF-TOKEN` equal to the `XSRF-TOKEN` cookie | `AuthIntegrationTest.authenticatedCookieMutationsAlsoRequireCsrfToken`; Browser (21 Dec) mark-all-read 200 through Axios; Smoke (21 Dec) POST without header 403 | Fixed / Verified |
| BUG-17 (H-1) | High | Report edit timezone corruption: loading a UTC time into `datetime-local` and saving shifted the instant | `utcToLocalInput`/`localInputToUtc` in `frontend/src/lib/format.ts`; `ReportEditView.vue` preserves the exact original UTC string (incl. sub-seconds) when the field is untouched | Vitest — `format.spec.ts` (UTC, UTC+3, UTC-5), `ReportEditView.spec.ts`; `npm run typecheck`, `npm run build` | Fixed / Verified |
| BUG-18 (H-2) | High | Cross-origin CSRF mismatch could block or weaken browser mutations when the SPA called the API on another origin | SPA is single-origin with Axios `withXSRFToken: true`; `VITE_API_BASE_URL` removed; same-origin proxy deployment documented (Dockerfile + Caddy) | Vitest — `api.spec.ts` (same-origin config); `SpaServingIntegrationTest`; Smoke (21 Dec) | Fixed / Verified |
| BUG-19 (M-1) | Medium | Admin detail-open errors were not visible on the page (`AdminHandoversView`, `AdminModerationView`, `AdminMatchesView`) | Views render the load/error notice on page | `npm run typecheck`, `npm run build`; admin pages rendered in Browser (21 Dec). No dedicated component test for the banner | Fixed |
| BUG-20 (M-2) | Medium | Report image batch upload dropped successful uploads when another file failed | `ReportImageManager` emits partial upload successes; invalid type continues the batch; five-photo limit blocks | Vitest — `ReportImageManager.spec.ts` (4 tests) | Fixed / Verified |
| BUG-21 (M-3) | Medium | Admin accounts verification prompt sent a PATCH even when the admin pressed Cancel | Cancel exits without calling the API; blank note sends `null` | Vitest — `AdminAccountsView.spec.ts` (3 tests) | Fixed / Verified |
| BUG-22 (M-4) | Medium | A 401 did not fully clear the session/redirect; a failed bootstrap never retried | 401 handler clears the session and redirects to login; failed bootstrap (network) stays retryable; shared in-flight bootstrap; definitive 401 cached | Vitest — `api.spec.ts` (401 handler tests), `auth.spec.ts` (6 tests) | Fixed / Verified |
| BUG-23 | High | Changing thresholds or factor weights left stale scores/visibility in stored snapshots | Settings signature reconciliation runs before match reads: lowering the threshold creates newly eligible matches, raising retires them, weight changes create fresh snapshot scoring | `MatchingIntegrationTest.loweringTheThresholdCreatesNewlyEligibleMatchesAndRaisingItHidesThem`, `changingFactorWeightsRefreshesStaleScoresBeforeListingMatches` | Fixed / Verified |
| BUG-24 | High | After-commit recomputation ran synchronously on the request path and could lose work on failure | Bounded async worker with retries (3 attempts, 1.5 s) + periodic repair (5 min) + queued-work dedupe; runs in its own `READ_COMMITTED` transaction | `MatchingRecomputeSchedulerTest` (4 tests); async awaiting added across `MatchingIntegrationTest`; E2E polls for async results | Fixed / Verified |
| BUG-25 | High | Oversized/corrupt images could exhaust memory during feature extraction; repeated scoring re-decoded the same photos | 36M-pixel and 12,000 px side-length limits checked before decode; corrupt files skipped; bounded LRU feature cache (512), failures not cached; `DEFAULT` placeholders skipped; duplicate similarity capped at 0.50 | `ImageFeatureExtractorTest` (11), `ImageFeatureServiceTest` (5) | Fixed / Verified |
| BUG-26 | High | Concurrent photo uploads could exceed the five-photo limit | Report row lock serializes uploads | `ReportIntegrationTest.concurrentPhotoUploadsCannotExceedTheFivePhotoLimit` | Fixed / Verified |
| BUG-27 | Medium | Match list responses missed factor explanation text; per-row queries were chatty; duplicate-key snapshot race; symmetry unit test compared a score with itself | Batched match/report/factor/dismissal queries; factor explanation text populated in list responses; duplicate-key snapshot race handled; symmetry test now swaps report order and kinds | `MatchingIntegrationTest`, `RuleBasedMatchScorerTest.scoringIsDeterministicAndSymmetricAcrossReportOrder` | Fixed / Verified |
| BUG-28 | Low | Fresh clones did not have the isolated test database; env placeholder/JWT generation guidance was unclear | Compose `test-db-init` service auto-creates `lost_found_test`; `.env.example` documents JWT generation commands | `docker compose config --quiet`; full Maven run on a fresh MySQL volume | Fixed / Verified |
| BUG-29 | Low | Single-image deployment could return 404 for SPA client routes; no unauthenticated health check | SPA shell forwarding on the same origin; `/healthz` added | `SpaServingIntegrationTest` (3 tests); Smoke (21 Dec) `/`, SPA route, `/healthz` 200 | Fixed / Verified |

## 14. Coverage gaps and known limitations

- **Cloud deployment limits** — the public deployment is verified on Railway's Trial workspace via a
  Railway-provided `*.up.railway.app` domain (single app instance, one MySQL service, one `/data`
  volume). No custom domain, paid plan, SLA or multi-replica/HA is configured. `/v3/api-docs` and
  Swagger UI are enabled by default in this deployment, and Flyway logs an advisory that MySQL 9.7
  is newer than its latest verified version (9.4). The local API-level E2E script was not re-run in
  the cloud (a dedicated public verification script + real-browser checks were used instead).
- **Duplicate-upload detection is byte-identical only** — SHA-256 of stored bytes (duplicate
  similarity capped at 0.50). Re-encoded, resized, or screenshot copies are not flagged as
  duplicates; perceptual duplicate hashing is a future enhancement.
- **Matching is a heuristic, not machine learning** — the seven-factor `rules-v3` scorer and
  content-based photo features can still produce edge false positives and false negatives; matches
  are always advisory and admin/user review remains part of the workflow.
- **Frontend tests are unit/component tests** — there is no browser test suite in npm. Browser
  evidence comes from the API-level `live_e2e.py` script (through the Vite proxy) and manual Chromium
  verification on 21 Dec 2026.
- **No load/performance or 5xx fault-injection suite.**
- **Archive/expiry automation remains unimplemented** (expiry visibility rules exist; scheduled
  archival does not). The generated OpenAPI 3.1 document and Swagger UI are available at
  `/v3/api-docs` and `/swagger-ui/index.html`.
- **Real-time delivery** uses the simple STOMP broker, which targets one API instance; horizontal
  scaling would need a broker relay/sticky sessions.
- **File storage** for claim evidence and report photos is the local filesystem (Docker named
  volumes in the production bundle), not object storage; the database stores metadata and opaque
  keys only.
- **No email delivery** — notifications are in-app + WebSocket push only (with REST polling
  fallback).
- **Staff storage-location assignments** are modelled in `staff_storage_locations`, but enforcement
  is not location-scoped yet; staff receive general operational workflow access.
- **Sample data is for local use only** — seeded scores/photos are illustrative, the campus
  locations are generic `UNVERIFIED` placeholders, and demo credentials must never be reused in a
  deployed environment.
- **CSRF cookie rotation** — the cookie rotates on authenticated responses, so any browser client
  must read the latest cookie per mutation (Axios does this; the E2E script refreshes its header
  each mutation).
- **Git state** — the remote is not aligned with the final local history; see
  `docs/CONTRIBUTION_PLAN.md` for the authorship, rewrite backup refs, and push status.

## 15. Evidence index

- `docs/testing/e2e/live_e2e.py`, `live_e2e_report.json`, `live_e2e_output.txt` — 21 Dec 2026
  current-tree E2E evidence (72/72, isolated `lost_found_e2e`).
- `docs/testing/screenshots/final-2026-12-21/` — 21 fresh Chromium viewport screenshots (21 Dec
  2026); `docs/testing/screenshots/README.md` describes these and the 9 older screenshots.
- `docs/testing/RELIABILITY_QA.md` — issue-by-issue reliability verification and final counts.
- `docs/PROJECT_TRACKER.md` — final deliverables, verification snapshot, open items.
- `docs/CONTRIBUTION_PLAN.md` — agreed responsibility mapping, authorship, history rewrite and push
  status.
- `docs/DEMO_DATA.md` — sample accounts, seeded content, reset options, test-vs-demo database
  guidance.
- `docs/api/API_REFERENCE.md` — request/response/status contracts and route index.
- `docs/PHOTO_CREDITS.md` — local photography sources and licences; `docs/THIRD_PARTY_NOTICES.md` —
  software/library attributions.
- `docs/DEPLOYMENT.md` — production deployment guide for the single-image bundle.
- `docs/presentation/PRESENTATION_OUTLINE.md` — 16-slide deck outline, timings, and Q&A hints.

## 16. Post-delivery functional improvements (22 December 2026)

A follow-up change set added the following functionality on top of the v1.3 baseline. Existing V1-V12 migrations were not edited; V13-V16 are new.

- **Admin review context:** `AdminReviewService` + `AdminReviewController` expose `GET /api/v1/admin/reports/{reportId}/review-context` and `GET /api/v1/admin/claims/{claimId}/context`. The moderation, claim and handover drawers render the complete report, actual uploaded photos (owner/staff image endpoint; private claim evidence images via authorised blob preview), reporter/claimant profiles, declaration, private identifiers, status history, claims, matches, custody/availability history, and publish/decision checks. Staff/Admin access is enforced; regular users get 403.
- **Publishing validation:** `ReportPublishValidator` returns checks/warnings/blockers and both the moderation screen and `PATCH /admin/reports/{id}/moderation` enforce them. Missing required fields or incomplete found custody returns `409 REPORT_INCOMPLETE` and leaves status unchanged; missing optional photo or an awaiting-storage item is a warning only.
- **Natural wording cleanup:** `V16__clean_sample_data_wording.sql` cleans reserved sample rows on existing databases and `demo_seed.sql` now contains natural text (no "not a real person" / "DEMO PRIVATE" / demonstration instructions); user-created rows are untouched. Frontend labels and default illustration captions were also made natural.
- **Claimant declaration:** `claim_declarations` (V14) stores one accepted versioned declaration per claim (version `2026-12-v1`, text snapshot, typed full-name signature, claimant identity, timestamp). `GET /api/v1/claims/declaration` serves the wording; `POST /api/v1/claims` requires `declarationAccepted: true` and a matching `typedSignature` (`400 CLAIM_DECLARATION_REQUIRED|CLAIM_SIGNATURE_REQUIRED|CLAIM_SIGNATURE_MISMATCH`). The declaration is visible in My claims, Admin claim review and Admin handovers. Sample claims receive declarations via V16/seed.
- **Unknown location:** `item_reports.event_location_unknown` (V13) with CHECK constraint and nullable description. Lost/found/edit forms offer "I don't know the location"; public views show "Location not known". Matching gives zero `LOCATION` points and explanation `LOCATION_UNKNOWN` while known locations keep existing scoring (unit test in `RuleBasedMatchScorerTest`).
- **Custody during active claims and clearer custody/availability UI:** custody events now store `previous_arrangement_id`, `previous_storage_location_id`, `previous_custodian_user_id` (V15 backfilled and every new event populated), plus `recordedByName`; transfers remain allowed during pending/approved claims until returned without editing report details or changing claim/availability state, and handover completion records a `COLLECTED` event with previous state. The shared `CustodyPanel.vue` explains purpose, shows previous-to-new history, and explains availability states, automatic transitions and why manual changes are unavailable (`activeClaimExists` added to safekeeping details).
- **Tests added/updated:** new `ReviewDeclarationAndCustodyIntegrationTest` (4 integration tests), new unknown-location scorer unit test (RuleBasedMatchScorerTest 16 -> 17), new assertions in `DatabaseFoundationTest` (migrations 12 -> 16, tables 32 -> 33, new columns/indexes/CHECK probes) and `DemoSeedIntegrationTest` (6 declarations, clean sample wording), frontend `CustodyPanel.spec.ts` (4 tests), `ItemDetailView.spec.ts` (2 tests), `AdminModerationView.spec.ts` (2 tests) and format helper assertions (45 -> 53 tests). Existing tests were updated for claim declaration payloads and the new schema. The E2E script payload was updated for the declaration fields but the 72/72 E2E run was not re-executed on the development database to avoid modifying user-created rows.
- **Live development database check (22 Dec 2026):** restarting the dev backend applied Flyway V13-V16 to the existing `lost_found` database without data loss (users 8, reports 23, images 4, claims 7, handovers 4 preserved; user 9201 and reports 8104/8105 unchanged; sample wording cleaned; 6 sample declarations recorded; non-initial custody events backfilled with previous state). `/healthz` 200, `/v3/api-docs` 200 (79 paths / 97 operations), Swagger UI 200; demo admin login, `GET /claims/declaration`, `GET /admin/claims/6001/context` and `GET /admin/reports/8001/review-context` returned 200 with declaration, matches, checks and photo metadata.
- **Verified results (22 Dec 2026):** backend 120/120 pass (77 integration across 15 classes + 43 unit across 5 classes); `database.test_migrations` 23/23 pass; `schema.sql`/`seed.sql` regenerated; frontend 53/53 tests pass (12 files), `vue-tsc --noEmit` passes, `npm run build` passes; V13-V16 were validated on a clone of the development database with existing user-created account/report/image rows preserved.
