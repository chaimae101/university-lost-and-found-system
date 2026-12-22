# Reliability QA verification checklist

Date: 2026-12-22 (final)
Scope: reported matching, notification, navigation, homepage, imagery, moderation, security, upload,
and async-recomputation reliability issues. This sheet records how each issue was checked and what
was observed after the fixes. Automated coverage is summarised in [`TEST_REPORT.md`](TEST_REPORT.md).

## Final verification counts (23 Dec 2026)

| Layer | Final result |
|---|---|
| Backend suite (`docker compose --profile test run --rm backend-test`, freshly recreated `lost_found_test`, MySQL 8.4 / Java 21) | **127 passed, 0 failed, 0 errors, 0 skipped - BUILD SUCCESS** (84 integration across 16 `@SpringBootTest` classes + 43 unit across 5 classes; 9m26s) |
| Database migration/design checks (`python -m unittest database.test_migrations`) | **24 passed** |
| Schema structure (fresh snapshot; validated on a live clone) | 33 tables, 33 PKs, 59 FKs, 119 indexes, 21 unique, 33 CHECK, all InnoDB/utf8mb4, 0 orphan rows, Flyway V1–V17 |
| Frontend Vitest | **12 files, 56 tests pass** |
| Frontend type check / build | `npm run typecheck` passes; `npm run build` passes (Vite 8) |
| Live E2E (`docs/testing/e2e/live_e2e.py`, isolated fresh `lost_found_e2e`) | **72 passed, 0 failed** on 21 Dec 2026 (before the 22 Dec improvements; script updated) |
| Real browser (Chromium, 21 Dec 2026) | Guest home, admin login/logout, notifications mark-all-read (CSRF), analytics cards/charts/data tables, match drawer accessibility, user desk pages |
| Screenshots | 21 in `docs/testing/screenshots/final-2026-12-21/`; 9 older (pre-V12) in `docs/testing/screenshots/` |
| Production bundle | Local simulation passed on 21 Dec 2026 (Docker build, fresh volume, V1–V16, SPA/`/healthz`, API security, CSRF 403 without header, report/photo/publish, restart persistence); the current tree adds V17 |
| Public cloud deployment | **Verified on Railway (22 Dec 2026)** — https://app-production-5fd7a090.up.railway.app; 105/105 main + 14/14 after-restart checks plus real-browser login/CSRF, live `wss://` WebSocket notification, analytics (5 charts + data tables), item photo and admin claims checks; see [`evidence/railway-cloud-verification.md`](evidence/railway-cloud-verification.md) |

## 1. Environment and data

- **Automated suite database:** isolated `lost_found_test`, auto-created by the Compose
  `test-db-init` service on fresh or existing MySQL volumes; test storage directories
  `target/test-report-images` and `target/test-private-evidence`. Migrations Flyway V1–V17
  (post-audit backend run: fresh local MySQL 9.6 on port 3308 with `time_zone='+00:00'`, JVM
  `-Duser.timezone=UTC`, Maven 3.9.16/JDK 26; Docker Desktop was unavailable).
- **E2E database:** `lost_found_e2e`, freshly created for the 21 Dec 2026 run, migrated V1–V16
  (then-current schema; current migrations are V1–V17) and
  loaded with `database/demo_seed.sql`; isolated from both the test database and any working demo
  data.
- **Disposable demo database:** `lost_found`, reset with
  `docker compose --profile demo run --rm demo-seed`; demo accounts use `DemoPass!2026`
  (`demo.student`, `demo.student2`, `demo.staff`, `demo.admin` etc. at `@demo.lostfound.test`).
  Never load the demo seed into `lost_found_test` or a production database.
- **SPA origin:** Vite dev proxy on `http://localhost:5173` (also reached as `127.0.0.1:5173` in the
  E2E script) forwarding `/api` to the API on `http://localhost:8080`; production uses a single
  origin (single Docker image + Caddy).
- **Tooling:** MySQL 8.4 container and Maven/Java 21 in `maven:3.9.12-eclipse-temurin-21` for the
  21 Dec snapshot; post-audit backend rerun on local MySQL 9.6 with Maven 3.9.16 / JDK 26; Node 24 /
  Vite 8 / Vitest 5.1.2; Python 3.

## 2. Issue-by-issue verification

### Earlier reliability pass (15 Dec 2026, rows 1–8; retained from the V10-era check)

| # | Reported symptom | Check performed | Observed after fix | Result |
|---|---|---|---|---|
| 1 | Matches tab returned `409 MATCH_SUGGESTION_STALE` for demo student and hid real matches | Logged in via API as `demo.student` and `GET /api/v1/matches`; opened `/me/matches?suggestion=7001` in browser | `200` with 2 current suggestions (`7002` wallet; `7001` backpack); drawer auto-opened suggestion 7001 (STRONG · CONFIRMED); no stale error. (The 21 Dec E2E run independently confirms 0 stale-list failures after V12.) | Pass |
| 2 | Matching quality / word-form / characteristic gaps | Published calculus textbook (`OTHER`) vs textbook (`DOCUMENTS`); published unrelated `OTHER` items; unit + integration tests | Textbook scored STRONG with `CATEGORY_BROAD_MATCH` and `CHARACTERISTICS_MATCH`; unrelated textbook/water-bottle scored below 45 and created no suggestion or notification | Pass |
| 3 | Order/concurrency could miss valid matches | Concurrent publish test in `MatchingIntegrationTest`; found-first publish test; admin reconcile endpoint test | Exactly one current suggestion per pair; one notification per owner; found-first also creates suggestion; stale/recovered rows excluded without 409 | Pass |
| 4 | Duplicate notification records | Repeated claim/match events, duplicate SQL insert attempt, WebSocket duplicate-event test, demo seed checks | Unique `(recipient_id, dedupe_key)` rejects duplicate; repeated service calls return existing row; WebSocket pushes only first creation | Pass |
| 5 | "Open related record" did not open actual record | Browser `/me/notifications` as demo student | Links resolved to `/me/claims?claim=6004`, `/me/claims?claim=6002`, `/me/matches?suggestion=7001`; navigating to claim/match links auto-opened the specific drawer. (21 Dec E2E scenario 8 verifies every notification carries its related report/claim/match link.) | Pass |
| 6 | Eligible calculus textbook missing from homepage / search | Browser home and `/?keyword=handwriting`; API `/api/v1/items?keyword=handwriting&size=50`; public detail `GET /api/v1/items/8009` | Home card list included the textbook; `handwriting` returned textbook 8009 and glasses 8007 (word form matches `handwritten`); public response contains no `DEMO PRIVATE` identifier; expired notices excluded by test | Pass |
| 7 | Inappropriate/mock item images | Inspected new fallback mapping and browser card images; rebuilt frontend | Textbook card shows `item-textbook.webp`; glasses/wallet/umbrella/keys/earbuds/USB/card-holder/hoodie mappings use downloaded local Unsplash/Pexels photos; user uploads still preferred | Pass |
| 8 | Moderation decisions, staff permissions, claim separation, state consistency | Staff/admin HTTP tests; student 403 checks; rejection without/with reason; claim approval/rejection flow; archive/expire while pending/reserved; recovered lost edit/withdraw | Staff reject without reason `400 MODERATION_REASON_REQUIRED`; reason persisted in history/notification; audit row `REPORT_MODERATED` actor staff; pending claim blocks archive `409 REPORT_HAS_ACTIVE_CLAIM`; approved reservation blocks expiry `409 ITEM_STATE_LOCKED`; claim approval `200`, item `RESERVED_FOR_COLLECTION`, claimant sees decision/reason; student admin call `403`; recovered lost edit/withdraw `409 REPORT_RECOVERED_LOCKED` | Pass |

### Final pass (21 Dec 2026, rows 9–17)

| # | Issue / risk | Check performed | Observed after fix | Result |
|---|---|---|---|---|
| 9 | Threshold or weight changes left stale scores/visibility | `MatchingIntegrationTest.loweringTheThresholdCreatesNewlyEligibleMatchesAndRaisingItHidesThem`; `changingFactorWeightsRefreshesStaleScoresBeforeListingMatches`; E2E scenario 1–4 threshold behaviour | Settings signature reconciliation runs before match reads: lowering the threshold creates newly eligible matches, raising retires them, weight changes produce fresh snapshot scoring before listing | Pass |
| 10 | After-commit recompute reliability (failure, exhaustion, duplicate queueing, transaction scope) | `MatchingRecomputeSchedulerTest` (4 tests); async awaiting added across `MatchingIntegrationTest` including concurrent publish; E2E polls briefly for async results | Bounded worker (1 thread, queue 1000), 3 attempts with 1.5 s retry delay, exhausted/rejected work kept for 5-minute periodic repair and recovered, queued work deduped, runs immediately outside a transaction in its own `READ_COMMITTED` transaction | Pass |
| 11 | Oversized/corrupt images could exhaust memory; repeated scoring re-decoded photos | `ImageFeatureExtractorTest` (11 tests); `ImageFeatureServiceTest` (5 tests); `MatchingIntegrationTest.defaultPlaceholderImagesNeverEarnPhotoPointsWhileUploadsDo`; E2E scenario 1 duplicate cap | 36,000,000-pixel and 12,000 px side-length limits enforced before decode; corrupt/unreadable files skipped; LRU feature cache bounded at 512; failures not cached; `DEFAULT` placeholders skipped; byte-identical duplicate uploads capped at 0.50 (15/30 points, `IMAGE_DUPLICATE_UPLOAD`) | Pass |
| 12 | Concurrent photo uploads could exceed five photos per report | `ReportIntegrationTest.concurrentPhotoUploadsCannotExceedTheFivePhotoLimit`; Vitest `ReportImageManager.spec.ts` (five-photo limit) | Report row lock serializes uploads; the limit of five is never exceeded under concurrent requests | Pass |
| 13 | Spring Security 7 OAuth2 resource-server CSRF matcher exempted cookie-authenticated browser mutations (found in production smoke: logout without token 204, wrong token accepted) | `AuthIntegrationTest.authenticatedCookieMutationsAlsoRequireCsrfToken`; Browser (21 Dec) notifications "Mark all read" through Axios; production bundle smoke POST without header | `CookieCsrfGuardFilter` runs before `CsrfFilter`: unsafe requests without an `Authorization` header must send `X-XSRF-TOKEN` equal to the `XSRF-TOKEN` cookie (constant-time compare); missing/wrong header → 403; Axios `withXSRFToken: true` mutation → 200; production smoke without header → 403 | Pass |
| 14 | Report edit timezone corruption (H-1) | Vitest `format.spec.ts` (UTC, UTC+3 `Europe/Moscow`, UTC−5 `America/New_York`) and `ReportEditView.spec.ts` (unchanged exact instant incl. sub-seconds, edited local→UTC, load error) | `utcToLocalInput` / `localInputToUtc` round-trip the instant; `ReportEditView.vue` preserves the exact original UTC string when the field is untouched; typecheck and build pass | Pass |
| 15 | Admin detail-open errors hidden (M-1); verification prompt Cancel sent PATCH (M-2/M-3); 401 handling and bootstrap retry (M-4) | Vitest `AdminAccountsView.spec.ts` (3), `api.spec.ts` (8), `auth.spec.ts` (6), `ReportImageManager.spec.ts` (4); typecheck/build; Chromium admin pages rendered 21 Dec | Cancel sends no PATCH, confirm sends the note (blank → `null`); 401 clears session and redirects to login, network-failed bootstrap stays retryable; admin detail errors render on page (M-1 verified by build + 21 Dec admin page render; no dedicated component test for the banner) | Pass |
| 16 | Single-origin SPA serving, `/healthz`, and API security under SPA forwarding | `SpaServingIntegrationTest` (3 tests); production bundle smoke | Packaged SPA shell served for client routes without auth; `/healthz` 200 unauthenticated; API routes keep their security (e.g. `/api/v1/users/me` 401) instead of falling back to the SPA; `/`, SPA route, `/healthz` 200 in smoke | Pass |
| 17 | Current-tree end-to-end regressions (V12, CSRF rotation, async recompute) | `python docs/testing/e2e/live_e2e.py` against freshly created `lost_found_e2e` (V1–V16 + demo seed) through the Vite proxy; script refreshes `X-XSRF-TOKEN` from the rotated cookie per mutation and polls for async matching | `live_e2e_report.json`: `{"passed": 72, "failed": 0}` across 8 scenarios (matching with photo/duplicate/angle/synonym/no-photo/category/date/location/threshold cases, reconcile dedupe, admin confirm, claim → approval → handover → recovery, notification integrity/links) | Pass |

Note: an earlier 18 Dec 2026 E2E run also reported 72/72, but it predated V12 and the new CSRF/async
behaviour and is **not** used as evidence. The 21 Dec 2026 run on the current tree is the evidence.

## 3. Browser evidence notes (Chromium, 21 Dec 2026)

Verified against the running application with the isolated demo-seeded `lost_found_e2e` database:

- Guest home rendered without console errors; the only API error was the expected guest
  `/api/v1/users/me` 401 bootstrap probe.
- Login as the demo admin through the UI succeeded; logout worked.
- Notifications "Mark all read" issued `POST /api/v1/notifications/read-all` through Axios and
  returned 200 with the CSRF guard active.
- Admin analytics rendered 8 metric cards, 5 chart canvases, 5 `<details>` data tables, and 0 empty
  charts.
- Admin match review drawer exposed `role="dialog"`, `aria-modal="true"`, label "Match review
  details", moved focus inside, and closed on Escape.
- Login as the E2E user and the user desk pages rendered (desk, matches, match drawer and
  breakdown, report create and photo panel, claims).
- 21 fresh viewport screenshots saved in `docs/testing/screenshots/final-2026-12-21/`
  (`01-home-guest.png` … `21-user-claims.png`).
- `npm test` (56 tests including the found-report storage-location prefill test), `npm run typecheck`, and `npm run build` passed after all frontend edits (23 Dec 2026; previous 22 Dec run had 55 tests and covered CustodyPanel, ItemDetailView declaration, AdminModerationView publish-review and published-report re-moderation notice tests).

## 4. Residual QA risks

- Frontend tests are unit/component tests (Vitest + jsdom). No Playwright-style browser suite is
  configured; browser evidence comes from the API-level `live_e2e.py` script (through the Vite
  proxy) and manual Chromium checks.
- The E2E script is an API-level client through the website origin, not a browser automation; it does
  not exercise rendering, focus, or CSS.
- Matching remains a heuristic (`rules-v3`) and can produce edge false positives/negatives; results
  are advisory and require review.
- Duplicate-upload detection only catches byte-identical SHA-256 files, not re-encoded/resized
  copies.
- The public cloud deployment runs on Railway's Trial workspace with a Railway-provided
  `*.up.railway.app` domain (single app instance, one MySQL service, one `/data` volume); no custom
  domain, paid plan, SLA or multi-replica/HA is configured. The local API-level E2E script was not
  re-run in the cloud; the dedicated public verification script and real-browser checks were used.
- Demo data is intentionally illustrative; do not treat seeded scores or photos as evidence of a
  real report.

## Post-delivery functional improvements (22 December 2026)

| # | Area | Check | Result |
|---|---|---|---|
| 18 | Schema migrations V13–V16 on existing data | Applied V13–V16 to a clone of the live `lost_found` database containing user-created account/report/image rows | All migrations applied cleanly; user row counts preserved (users 8, reports 23, images 4, claims 7, custody 15); sample wording cleaned; sample claims (users 9004/9005) gained declarations; custody previous-state backfill verified |
| 19 | Unknown location | Backend integration + unit tests + frontend form/display | Unknown lost/found report stored with flag and null location; conflicting/incomplete choices return 400; public/owner views show flag and "Location not known"; matching gives 0 `LOCATION` points with `LOCATION_UNKNOWN`; known-location scoring unchanged |
| 20 | Claim declaration | Backend integration + frontend ItemDetailView tests | Unaccepted/wrong-signature claims rejected 400; accepted claim stores version/text/typed signature/claimant/time; shown in My claims, Admin claim review and Admin handovers; sample claims have declarations |
| 21 | Admin review context and publish validation | Backend integration + frontend typecheck/tests | Review-context endpoints return full report/photos/people/declaration/custody/matches/checks; staff can fetch unpublished report photos (regular users 404/403); incomplete found report cannot be published until custody is completed; missing required text blocks publishing; optional photo is a warning |
| 22 | Custody during active claim + availability | Backend integration + frontend CustodyPanel tests | Transfers succeed while claim pending and while reserved; report-owner edit remains blocked; previous arrangement/location/custodian and `recordedByName` recorded; availability suspension blocked with active claim; manual reserved/returned changes blocked; handover completes normally with `COLLECTED` previous state |
| 23 | Published-edit re-moderation | Backend integration (`ReportIntegrationTest`, `MatchingIntegrationTest`, `ReviewDeclarationAndCustodyIntegrationTest`) + Vitest | Public-field or photo edits on `PUBLISHED` reports move them to `IN_REVIEW` (hidden from public/matching), write status history + `REPORT_RESUBMITTED_FOR_REVIEW` audit, and require re-publish; private-only edits stay published; UI shows a notice and reflects `IN_REVIEW` |
| 24 | STAFF claim-review notifications | Backend integration (`NotificationIntegrationTest`) | Active STAFF and ADMIN each receive one deduped `CLAIM_SUBMITTED_REVIEW`; suspended staff receive none; private submission text never appears |
| 25 | Automatic expiry, warnings and safe archiving | Backend integration (`ReportIntegrationTest`) | Publish sets a 90-day `expires_at`; sweep warns once within 7 days (`REPORT_EXPIRING`), archives expired reports once (`ARCHIVED`, null-actor history, `REPORT_ARCHIVED_AUTOMATICALLY` audit, `REPORT_ARCHIVED` notification), skips active claim/scheduled handover/reserved item, and repeats are idempotent |
| 26 | Immediate JWT invalidation | Backend integration (`AdminAccountIntegrationTest`) | Pre-change tokens return `401` after STAFF grant/revoke and suspension/reactivation; the same browser can sign in again (stale cookie cleared, public auth entry points ignore stale tokens) |
| 27 | Reference-data audit | Backend integration (`ReportIntegrationTest`) | Category, campus-location and storage-location create/update/deactivate rows carry the acting `actor_id` and row `resource_id` |
| 28 | Enum/DTO consistency | Backend integration (`ClaimAndSafekeepingIntegrationTest`) + frontend typecheck | `CustodyEventType` matches the DB CHECK values; the manual custody endpoint rejects lifecycle values with `400 INVALID_CUSTODY_EVENT_TYPE`; `StorageArrangementOption.instructions` is typed nullable |
| 29 | Documentation corrections | Docs review | Route count 97, V1–V17/119 indexes/24 DB checks/127 backend/56 frontend counts, weights read-only, Railway MySQL 9.7 vs Compose MySQL 8.4, and local vs cloud status aligned across README/SRS/design/API/test/tracker/presentation docs |
| 30 | Global API error contract coverage | Backend integration (`ApiErrorContractIntegrationTest`) | Invalid query/path params → 400 `INVALID_PARAMETER`; malformed JSON → 400 `INVALID_REQUEST_BODY`; unsupported media type → 415 `UNSUPPORTED_MEDIA_TYPE`; all use the uniform error envelope |
| 31 | Deterministic clean test database | Compose `test-db-init` + full backend suite | `lost_found_test` is dropped/recreated on each Compose test run; 127/127 pass on a fresh schema (`DatabaseFoundationTest` no longer depends on global user-row count) |
| 32 | Found-report edit prefill + withdraw visibility | Backend integration (`ReportIntegrationTest`) + frontend `ReportEditView.spec.ts` | `OwnedReportResponse.storageLocationId` returns the current custody location; edit form prefills and saves it; Withdraw hidden for non-withdrawable states |
