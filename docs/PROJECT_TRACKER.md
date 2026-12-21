# University Lost and Found Management System — Project Tracker (final)

**Project:** The Found Desk — University Lost & Found Management System
**Repository:** `university-lost-and-found-system/` (Spring Boot 4.2 / Java 21 + Vue 3 / TypeScript SPA + MySQL 8.4 + Docker deployment bundle)
**Last updated:** 2026-12-21
**Status:** Implementation, verification, and course documentation complete. Public cloud deployment, remote
Git alignment, and the final submission ZIP remain open (see §4).

This tracker is the concise final-state view. Detailed evidence lives in
[`docs/testing/TEST_REPORT.md`](testing/TEST_REPORT.md), [`docs/testing/RELIABILITY_QA.md`](testing/RELIABILITY_QA.md),
and [`docs/CONTRIBUTION_PLAN.md`](CONTRIBUTION_PLAN.md).

## 1. Final status at a glance

| Area | State | Evidence |
|---|---|---|
| Database | Flyway V1–V12, 32 tables, 3NF, InnoDB/utf8mb4; 33 PKs, 55 FKs, 113 indexes, 20 unique, 31 CHECK; 0 orphan rows | 19 migration/design checks pass; live structural verification |
| Backend | Spring Boot 4.2 / Java 21 REST API (94 routes under `/api/v1`; generated OpenAPI 3.1 + Swagger UI at `/swagger-ui/index.html`) + STOMP `/api/v1/ws`; auth, reports/photos, matching, claims/evidence, safekeeping, handovers, notifications, moderation, accounts/affiliation, reference data, analytics, audit, SPA serving + `/healthz` | **115 backend tests pass** (73 integration across 14 `@SpringBootTest` classes + 42 unit across 5 classes), BUILD SUCCESS on isolated `lost_found_test` |
| Matching | Seven-factor `rules-v3` (IMAGE 30, CATEGORY 15, NAME 15, DESCRIPTION 15, CHARACTERISTICS 15, DATE 5, LOCATION 5; thresholds 45/75), content-based photo similarity, duplicate cap 0.50, DEFAULT exclusion, snapshots, async recompute with retries + periodic repair, settings reconciliation | `MatchingIntegrationTest` (17), `RuleBasedMatchScorerTest` (16), `ImageFeatureExtractorTest` (11), `ImageFeatureServiceTest` (5), `MatchingRecomputeSchedulerTest` (4); E2E scenarios 1–6 |
| Frontend | Vue 3 + TypeScript SPA, **22 views / 24 routes**, 2026 editorial redesign, loading/empty/error states, accessible drawers, chart data tables, responsive layouts | Vitest **9 files / 45 tests pass**; `npm run typecheck` passes; `npm run build` passes (Vite 8) |
| Security | BCrypt, 15-minute HttpOnly JWT cookie + bearer for API clients, revocation, CSRF double-submit guard (incl. Spring Security 7 exemption fix), RBAC, conflict-of-interest checks, upload limits, decode limits, env-only secrets | `AuthIntegrationTest` (9), `CookieCsrfGuardFilter`, security checks in `TEST_REPORT.md` §12 |
| Live E2E | 72/72 checks on a freshly created isolated `lost_found_e2e` database (V1–V12 + demo seed) through the Vite proxy, 21 Dec 2026 | `docs/testing/e2e/live_e2e.py`, `live_e2e_report.json`, `live_e2e_output.txt` |
| Browser | Chromium checks 21 Dec 2026: guest home, admin login/logout, notifications mark-all-read (CSRF), analytics charts + data tables, match drawer accessibility, user desk pages | 21 screenshots in `docs/testing/screenshots/final-2026-12-21/` |
| Deployment bundle | Single Docker image (SPA + API), `compose.prod.yaml`, Caddy HTTPS profile, named volumes, `.env.production.example`, `/healthz`; locally verified incl. restart persistence | `Dockerfile`, `compose.prod.yaml`, `deploy/Caddyfile`, `SpaServingIntegrationTest` (3) |
| Demo data | Opt-in idempotent `database/demo_seed.sql` (`demo` Compose profile), six `@demo.lostfound.test` accounts, never production | `DemoSeedIntegrationTest`, [`docs/DEMO_DATA.md`](DEMO_DATA.md) |
| Documentation | SRS, design report, API reference, test report, reliability QA, demo data, photo credits + third-party notices, frontend redesign, contribution plan, 16-slide presentation outline, README | See §2 |

## 2. Completed deliverables and verification evidence

| Deliverable | Location | Verification evidence |
|---|---|---|
| SRS (roles, functional/non-functional requirements, use cases, glossary) | `docs/SRS/SRS.md` | Reviewed against implemented behaviour; traceability in §5 |
| Design report (3-tier architecture, ERD, API table, wireframes, state machines) | `docs/system-design/DESIGN_REPORT.md`; `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md` | Schema/ERD alignment checked by `database/test_migrations.py` (19 tests) |
| API reference (80 REST routes + STOMP) | `docs/api/API_REFERENCE.md`; route index in `README.md` | Exercised by backend integration tests and E2E script |
| Database migrations + snapshots | `database/migrations/V1__*` … `V12__*`, `schema.sql`, `seed.sql` | 19 migration/design checks; snapshots align with migrations; live MySQL 8.4 verification |
| Spring Boot backend | `backend/src/main/java/edu/university/lostfound/**` | 115 backend tests pass (`mvn --batch-mode test` in `backend-test`, `lost_found_test`) |
| Vue 3 SPA | `frontend/src/**` (22 views, 24 routes) | 45 Vitest tests; `vue-tsc --noEmit`; Vite 8 production build; Chromium checks 21 Dec 2026 |
| Automated tests + evidence | `backend/src/test/**`, `database/test_migrations.py`, `frontend/src/test/**`, `docs/testing/e2e/**` | Final results: 115 backend, 19 DB, 45 frontend, 72/72 E2E |
| Test report (strategy, per-class results, FT-01…FT-58, bug log, gaps) | `docs/testing/TEST_REPORT.md` | Counts and evidence paths verified against the repository |
| Reliability QA checklist | `docs/testing/RELIABILITY_QA.md` | Issue-by-issue status updated with final counts |
| Screenshots | `docs/testing/screenshots/` (9 older, pre-V12) and `docs/testing/screenshots/final-2026-12-21/` (21 fresh) | Described in `docs/testing/screenshots/README.md` |
| Demonstration data guide | `docs/DEMO_DATA.md`; `database/demo_seed.sql` | `DemoSeedIntegrationTest`; verified against seed/Compose |
| Photo credits and third-party notices | `docs/PHOTO_CREDITS.md`; `docs/THIRD_PARTY_NOTICES.md` | Local photography sources/licences; software/library attributions |
| Frontend redesign record | `docs/design/FRONTEND_REDESIGN.md` | Updated verification and known issues |
| Contribution plan (mapping, authorship, finalization, rewrite status) | `docs/CONTRIBUTION_PLAN.md` | Matches `git shortlog` / `git log` at 74 commits (56 team-phase + 18 finalization, including docs/deck/OpenAPI) |
| Presentation (16 slides, 16:9) and presenter outline | `docs/presentation/The_Found_Desk_Presentation.pptx`; `docs/presentation/PRESENTATION_OUTLINE.md` | Deck rebuilt to match the 16-slide outline; 10-minute timings and Q&A hints included |
| README and setup guide | `README.md`, `.env.example`, `database/README.md` | Compose profiles (`migration`, `demo`, `test`, `app`) documented; `test-db-init` auto-creates `lost_found_test` |
| Deployment bundle + guide | `Dockerfile`, `compose.prod.yaml`, `deploy/Caddyfile`, `.env.production.example`, `docs/DEPLOYMENT.md` | Local production-bundle smoke on 21 Dec 2026 (see `TEST_REPORT.md` §10); public cloud deployment pending provider credentials |

## 3. Verification snapshot (21 Dec 2026)

| Check | Result |
|---|---|
| Backend full suite (`mvn --batch-mode test`, `lost_found_test`) | **115 passed, 0 failed, 0 errors, 0 skipped - BUILD SUCCESS** (73 integration + 42 unit) |
| Database contract (`python -m unittest database.test_migrations`) | **19 passed** |
| Live DB structure | 32 tables, 33 PKs, 55 FKs, 113 indexes, 20 unique, 31 CHECK, InnoDB/utf8mb4, 0 orphan rows, Flyway V1–V12; `system_settings` 15 seeded + runtime `matching.applied_configuration` (16 after first app start); 7 orphan inserts rejected (MySQL 1452) |
| Frontend (`npm test`, `npm run typecheck`, `npm run build`) | **45 tests pass** (9 files); typecheck passes; build passes |
| Live E2E (`live_e2e.py`, isolated fresh `lost_found_e2e`) | **72 passed, 0 failed** (21 Dec 2026, current tree) |
| Real browser (Chromium, 21 Dec 2026) | Guest home clean; admin login/logout; mark-all-read 200 through Axios + CSRF guard; analytics 8 metric cards / 5 chart canvases / 5 `<details>` data tables / 0 empty charts; match review drawer `role="dialog"`, `aria-modal="true"`, label "Match review details", focus inside, Escape closes; user desk pages render |
| Production bundle (local simulation) | Docker build OK; fresh volume; V1–V12; `/`, SPA route, `/healthz` 200; `/api/v1/users/me` 401; bootstrap 201; login 200; POST without XSRF 403; report 201; photo 201; owner/public image 200; publish 204; restart persistence OK |
| Screenshots | 21 in `final-2026-12-21/` + 9 older (pre-V12) |

## 4. Open items

### Blocked / awaiting input

1. **Public cloud deployment** — **pending provider credentials/account**. The deployment bundle is
   built and locally verified; no public URL has been created and none may be claimed. Next step:
   provision a host with Docker (e.g. a VPS with a DNS name), fill `.env.production`, run
   `docker compose --env-file .env.production -f compose.prod.yaml --profile https up -d --build`,
   bootstrap the first admin, verify HTTPS/cookies/CSRF/WebSocket, and record the URL.
2. **Git remote alignment / main push** - **pending explicit authorization**. Local `main` has 74
   commits (56 rewritten team-phase commits + 18 finalization commits). The final tree was pushed
   non-destructively to `origin/final-submission`; `origin/main` is still the old 23-commit
   single-author history at `9bf5ab9`. Aligning `main` needs either a force-with-lease push (after
   saving `9bf5ab9` as a remote backup ref) or a `merge -s ours origin/main` fast-forward, both
   requiring explicit team authorization. No force-push has been performed. Backup refs exist:
   `backup/pre-author-rewrite-20261215` and `refs/original/refs/heads/main` at `4385e62`.
3. **Final ZIP submission package** - built as `The_Found_Desk_University_Lost_and_Found_System_2026-12-25.zip`
   (359 files, ~15.4 MB, clean 74-commit tree). **Naming/team-size confirmation needed:** the course
   convention uses a two-StudentID pattern (`StudentID1_StudentID2_<topic>.zip`), while this team
   has four members - **to confirm with the instructor** (together with any remaining team-ID/topic
   details); rename the ZIP once confirmed.

### Optional future enhancements

- Perceptual duplicate hashing so re-encoded/resized copies of the same photo are recognized
  (today only byte-identical SHA-256 uploads are capped).
- Heuristic tuning of `rules-v3` weights/thresholds from real usage; matching remains advisory and
  can produce edge false positives/negatives.
- Automated browser test suite (e.g. Playwright) to complement the 45 Vitest unit/component tests,
  the API-level `live_e2e.py` script, and manual Chromium checks.
- Perceptual/visual search beyond pairwise matching; email notification delivery (currently in-app +
  WebSocket push only).
- Object storage for report photos and claim evidence, STOMP broker relay/sticky sessions for
  multiple API instances, location-scoped staff permissions.
- Archive/expiry automation and a browser-driver suite in CI.
- Frontend aggregate endpoint for public "items returned / reunions" homepage stats.

## 5. Course requirements context (concise and honest)

The project maps to the course's mandatory themes: separate frontend/backend with REST (Vue SPA +
Spring Boot API), registration/login/logout with JWT + BCrypt, multiple roles (USER/STAFF/ADMIN),
CRUD business modules (reports, reference data, claims, safekeeping, handovers, accounts),
search/filter, SQL 3NF schema with enforced foreign keys, ≥15 functional test cases and ≥5 unit
tests, ≥20 meaningful commits, and the deliverables SRS, design report, test report, presentation,
README, source, and schema. Bonus themes covered: secure file uploads, database-backed charts,
authenticated WebSocket notifications, responsive UI. Public cloud deployment (bonus) is not done.

- **Topic availability, team-size/ZIP naming convention, and any instructor-side confirmations are
  to confirm with the instructor**; they are not asserted as completed here.
- The earlier working notes and proposal history that preceded implementation have been superseded
  by the final documents; see `docs/SRS/SRS.md` and `docs/system-design/DESIGN_REPORT.md`.

## 6. Git and contribution state

- **Team-phase history:** 56 commits after the approved 15 Dec 2026 author-metadata-only rewrite —
  Chaima Abouhas 20, Bouchra Ouakili 13, Ilyass Ougaaddi 12, Ghita Sadek 11. Trees, messages,
  ordering, author dates, and committer dates were preserved; only author name/email changed.
- **Finalization:** 10 commits by Chaima Abouhas under the local `chaimae101 <chaimaabouhas@gmail.com>`
  identity (`bb4447f` … `87882c2`), not part of the rewrite; plus the final documentation commits.
- **Remote:** `origin/main` = `9bf5ab9` (23 commits, old single-author history, up to 11 Dec 2026),
  untouched. Pushing/force-pushing the final history requires explicit authorization.
- **Backups:** `backup/pre-author-rewrite-20261215` and `refs/original/refs/heads/main` (both
  `4385e62`).
- Full mapping, commit index, and finalization table: [`docs/CONTRIBUTION_PLAN.md`](CONTRIBUTION_PLAN.md).

## 7. Architecture and module summary

- `frontend/` — Vue 3 + TypeScript + Vite 8 SPA; 22 views, 24 routes; Pinia auth store; Axios
  client (`withCredentials`, `withXSRFToken`); Chart.js; `@stomp/stompjs`; local fonts/photography;
  `npm test` (Vitest), `npm run typecheck`, `npm run build`.
- `backend/` — Spring Boot 4.2 / Java 21; package areas: `auth`, `security`, `users`, `reports`,
  `matches` (scorer, image features, recompute scheduler), `claims`, `safekeeping`, `handovers`,
  `notifications`, `analytics`, `moderation`, `web` (SPA forwarding + `/healthz`); Spring
  `JdbcTemplate`; Flyway migrations from `database/migrations`; tests under `backend/src/test`.
- `database/` — `migrations/V1`–`V12`, `schema.sql`, `seed.sql`, `demo_seed.sql`,
  `test_migrations.py`, `sync_snapshots.py`, `README.md`.
- `deploy/Caddyfile`, `Dockerfile`, `compose.yaml` (profiles `migration`, `demo`, `test`, `app`),
  `compose.prod.yaml`, `.env.example`, `.env.production.example`.
- `docs/` — SRS, system design, API reference, testing evidence, design, presentation,
  contribution plan, demo data, photo credits, third-party notices, this tracker.

## 8. Risks, limitations, and dependencies

| Item | Response / status |
|---|---|
| Public cloud deployment not performed | Bundle ready and locally verified; deployment pending provider credentials; no public URL claimed |
| Remote Git not aligned | Local history + backup refs preserved; push/force-push pending explicit authorization |
| Heuristic matching | Advisory only; admin/user review remains part of the workflow; tuning and perceptual hashing are future work |
| Duplicate-upload detection | Byte-identical SHA-256 only; re-encoded copies not detected; documented limitation |
| Frontend test scope | Unit/component tests via Vitest; browser evidence via API-level E2E script + manual Chromium checks; no npm browser suite |
| Local file stores / single-instance STOMP | Acceptable for course scope; production scaling needs object storage and a broker relay |
| No email delivery | In-app inbox + WebSocket push (polling fallback) only |
| Demo data | Local demonstration only; generic `UNVERIFIED` locations; never load `demo_seed.sql` in production |
| ZIP naming / team size | To confirm with the instructor; final ZIP built after documentation |

## 9. Evidence map

- `docs/testing/TEST_REPORT.md` — final test report (strategy, results, per-class backend table,
  DB verification, frontend, E2E, browser, production smoke, FT-01…FT-58, bug log, gaps).
- `docs/testing/RELIABILITY_QA.md` — reliability verification checklist and final counts.
- `docs/testing/e2e/live_e2e.py|live_e2e_report.json|live_e2e_output.txt` — 72/72 current-tree E2E.
- `docs/testing/screenshots/README.md` — old 9 + new `final-2026-12-21/` 21 screenshots.
- `docs/CONTRIBUTION_PLAN.md` — responsibility mapping, authorship, rewrite, finalization, remote status.
- `docs/DEMO_DATA.md` — demo accounts, seeded content, reset, test-vs-demo databases.
- `docs/PHOTO_CREDITS.md`, `docs/THIRD_PARTY_NOTICES.md` — asset and library attributions.
- `docs/DEPLOYMENT.md` — production deployment guide (single image, Caddy HTTPS, volumes, verification).
- `docs/design/FRONTEND_REDESIGN.md` — redesign system, verification, known issues.
- `docs/presentation/PRESENTATION_OUTLINE.md` — 16-slide outline, timings, Q&A hints.
- `docs/SRS/SRS.md`, `docs/system-design/DESIGN_REPORT.md`, `docs/api/API_REFERENCE.md` — requirements,
  architecture/ERD, API contracts.
