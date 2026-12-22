# Contribution plan and responsibility mapping

Date: 2026-12-21 (final state)

## Attribution and history rewrite status

The four-member attribution was explicitly approved by Chaima Abouhas (Team Leader) and the team.
Local Git history was rewritten on 2026-12-15 to update **author names and emails only** according to
the approved 56-commit mapping:

- Commit trees/contents, messages, ordering, parent relationships, author dates, and committer dates
  were preserved; only author name/email metadata changed.
- The total of the rewritten team-phase history remains **56 commits** (20 / 13 / 12 / 11).
- The previous history is recoverable locally at backup branch
  `backup/pre-author-rewrite-20261215` (old HEAD `4385e62`) and the filter-branch backup ref
  `refs/original/refs/heads/main` (also `4385e62`).
- `origin/main` was **not** modified and nothing has been pushed: it still points at `9bf5ab9`, the
  old 23-commit single-author history (up to 11 Dec 2026). No force-push has been performed.
- Contribution-planning counts remain a **separate planning view by responsibility area**, not Git
  commit counts; actual Git authorship of the team-phase history after the approved rewrite is shown
  below.

## Revised contribution-planning distribution

| Member | Contribution planning count | Responsibilities |
|---|---:|---|
| **Chaima Abouhas** | **20** | **Team Leader.** Leads team coordination, planning, integration, technical decision-making, and overall system reliability, while delivering substantial hands-on backend implementation across the matching engine, report lifecycle, claims, recovery workflows, notifications, and security. |
| **Bouchra Ouakili** | **13** | Leads requirements analysis, SRS authoring, system architecture, database design, ERD, and technical documentation, keeping design decisions and data contracts clear, traceable, and consistent. |
| **Ilyass Ougaaddi** | **12** | Leads frontend development, UI, responsive navigation, API integration, dashboards, and presentation assets, with a strong focus on usability and coherent end-to-end user journeys. |
| **Ghita Sadek** | **11** | Leads software testing and QA, functional/API/integration/regression coverage, defect investigation and tracking, and test documentation that protects release quality. |
| **Total** | **56** | |

**Planning check:** `20 + 13 + 12 + 11 = 56`; Chaima's planning count (20) is the highest among the
four members.

## Team Leader responsibilities (Chaima Abouhas)

As **Team Leader**, Chaima provides both leadership and substantial technical delivery:

- **Coordination and planning:** organises the work split, aligns milestones across analysis, database,
  backend, frontend, and QA, and keeps the team focused on reviewable deliverables.
- **Backend integration:** connects domain modules and services into a coherent Spring Boot API,
  coordinates cross-cutting changes, and resolves integration issues between reports, matching,
  claims, notifications, custody, and handovers.
- **Technical decisions:** guides architecture and implementation choices such as explainable
  rule-based matching, snapshot consistency, notification idempotency, moderation/auth safeguards,
  and transaction boundaries.
- **Overall system reliability:** owns reliability improvements including characteristic-aware
  scoring, threshold-only match persistence, post-commit recomputation, legacy snapshot
  reconciliation, duplicate-notification prevention, stale-safe listings, and state-consistency
  locks.
- **Hands-on implementation:** directly implements core backend areas — matching engine and
  reconciliation, report lifecycle and moderation consistency, claims and recovery workflows,
  notification delivery/deduplication, and security controls — rather than limiting the role to
  coordination.
- **Finalization pass:** after the 56-commit team phase, carried out the 18 finalization commits
  (10 before final documentation, plus the rebuilt presentation, documentation alignment, the
  OpenAPI/Swagger UI feature and its CSRF-enabled Try it out, updated documentation/test counts,
  extended evidence and final count/status commits; 74 commits on `main` at hand-off, 82 through
  `7002b1b`)
  described below (photo-similarity matching and provenance, matching reliability and security
  hardening, frontend repairs and the Vitest suite, single-image deployment, live E2E evidence).

## Agreed responsibilities and file mapping

| Member | Agreed responsibilities | Primary files/directories |
|---|---|---|
| **Chaima Abouhas** | Team leadership; backend integration; matching engine; report lifecycle; claims; recovery workflows; notifications; security; overall reliability | `backend/src/main/java/edu/university/lostfound/{matches,reports,claims,handovers,safekeeping,notifications,auth,security}/**`, backend integration wiring, `database/migrations/V10__*`–`V12__*` coordination, `Dockerfile`, `compose.prod.yaml`, `deploy/Caddyfile` |
| **Bouchra Ouakili** | Requirements analysis, SRS, system architecture, database design, ERD, and technical documentation | `database/migrations/**`, `database/schema.sql`, `database/seed.sql`, `database/demo_seed.sql`, `database/test_migrations.py` design contract, `docs/SRS/**`, `docs/system-design/**`, `docs/api/**`, `docs/DEMO_DATA.md`, `database/README.md`, `README.md` |
| **Ilyass Ougaaddi** | Frontend development, UI, navigation, API integration, dashboards, and presentation | `frontend/src/**`, `frontend/src/views/**`, `frontend/src/lib/photos.ts`, `frontend/src/assets/photos/**`, `docs/design/**`, `docs/PHOTO_CREDITS.md`, `docs/presentation/**` |
| **Ghita Sadek** | Testing, QA, regression testing, bug tracking, and test documentation | `backend/src/test/**`, `database/test_migrations.py`, `docs/testing/**`, `docs/testing/screenshots/**`, QA regression evidence |

## Team-phase commit traceability index (31 reliability commits in the rewritten 56-commit history)

This section indexes the 31 reliability follow-up commits inside the team-phase history by technical
area for traceability only. The counts in these subsection headings are **new-work commit index
counts** (3 / 11 / 8 / 9), not the contribution-planning distribution above. Hashes are from the
rewritten 56-commit history; each entry is authored by the member named in its section heading.

### Chaima — matching/lifecycle backend and team integration (3 indexed commits)

| Hash | Message |
|---|---|
| `4573d2f` | `feat(matching): score item characteristics and word-form overlaps` |
| `7f5841a` | `fix(backend): make matching, notifications, search, and moderation reliable` |
| `5f633c3` | `docs(contribution): record agreed responsibility mapping and planning counts` |

### Bouchra — database design, analysis, requirements, architecture and docs (11 indexed commits)

| Hash | Message |
|---|---|
| `d0143d9` | `feat(database): add matching, notification, and snapshot reliability constraints` |
| `e5b79e6` | `fix(demo): align demonstration reports, matches, and notifications with reliable rules` |
| `3a3d4c7` | `docs(readme): describe reliable matching, moderation, notifications, and search` |
| `60ea43f` | `docs(demo): update demonstration content and notification consistency notes` |
| `e348c1b` | `docs(database): document V10 reliability constraints and clean test database guidance` |
| `d1779d1` | `docs(api): document reconciliation, dedupe, moderation, and search contracts` |
| `75b5eb5` | `docs(api): finish moderation and match listing contract notes` |
| `ad5ec17` | `docs(api): clarify moderation rejection and stale direct-access errors` |
| `1060c60` | `docs(requirements): update matching, moderation, notification, and QA criteria` |
| `6eee0c0` | `docs(design): document V10 reliability, scoring, and notification design` |
| `1bf6faf` | `docs(tracker): record final reliability hardening results and verification counts` |

### Ilyass — frontend navigation, imagery and frontend documentation (8 indexed commits)

| Hash | Message |
|---|---|
| `2cf6226` | `fix(frontend): point notification actions at exact related records` |
| `1bc231f` | `feat(frontend): open requested match suggestion from deep link` |
| `bd96873` | `feat(frontend): open requested claim from staff and claimant links` |
| `7cc3428` | `feat(frontend): open requested owned report from notification links` |
| `be521d2` | `chore(assets): replace mismatched book, glasses, key, and umbrella fallbacks` |
| `eaf4ccf` | `feat(frontend): map item fallbacks to specific authentic photography` |
| `751cccf` | `docs(photos): credit updated local item photography` |
| `f2b8aa4` | `docs(frontend): record deep-link navigation and updated item photography` |

### Ghita — tests, QA regression evidence and test documentation (9 indexed commits)

| Hash | Message |
|---|---|
| `e63e12c` | `test(matching): cover characteristics, thresholds, stale rows, and concurrency` |
| `2d2bd7e` | `test(notifications): verify idempotent creation and database dedupe guard` |
| `4b5ed79` | `test(reports): cover word-form search, expiry filtering, and recovered locks` |
| `9405740` | `test(moderation): verify staff decisions, claim separation, and audit records` |
| `614cbb2` | `test(demo): verify seeded matches, factors, and notification dedupe consistency` |
| `e44a8ee` | `test(database): verify V10 dedupe, current-snapshot, and factor schema` |
| `8fe41cf` | `test(notifications): verify duplicate events are not pushed twice over WebSocket` |
| `2eb9799` | `docs(qa): add reliability verification checklist and observed evidence` |
| `5e305d9` | `docs(testing): update test report with 74-test reliability results and bug resolutions` |

## Finalization commits (18 after the 56-commit team phase; 74 commits on `main` on 21 December 2026)

At the start of final documentation (21 Dec 2026) local `main` had **66 commits**: the 56 rewritten
team-phase commits above plus **10 finalization commits** authored under the local
`chaimae101 <chaimaabouhas@gmail.com>` identity. The final documentation and API-docs pass added eight more
commits (the rebuilt presentation, the aligned documentation, the commit/ZIP status record, the
OpenAPI/Swagger UI feature, the updated documentation/test counts, the extended evidence, the
Swagger UI CSRF interceptor commit and this final count record), so local `main` ended at
**74 commits** (56 + 18). All finalization
commits are by the same person (Chaima Abouhas) and were **not** part of the 15 Dec
author-metadata rewrite; they are listed here transparently.

| Order | Hash | Author identity | Message | Area |
|---:|---|---|---|---|
| 1 | `bb4447f` | `chaimae101` | `feat(matching): add photo-similarity scoring and image-origin provenance` | V11/V12: IMAGE factor (rules-v3, 30/15/15/15/15/5/5), content-based photo features, `image_origin` `USER_UPLOAD`/`DEFAULT`, duplicate cap 0.50 |
| 2 | `805a00f` | `chaimae101` | `feat(frontend): show photo provenance, matching factors and polish desk views` | Photo provenance labels, factor chips with decimals, desk view polish |
| 3 | `41d30fd` | `chaimae101` | `docs: capture photo-matching overview, demo reset and contribution notes` | Documentation for photo matching, demo reset, contribution notes |
| 4 | `c0e8d74` | `chaimae101` | `fix(frontend): repair timezone, CSRF and admin flows; add Vitest suite` | H-1 timezone fix, H-2 single-origin CSRF client, M-1…M-4 admin/401 fixes, Vitest setup + specs |
| 5 | `616a784` | `chaimae101` | `fix(setup): auto-create the isolated test database and clarify env placeholders` | Compose `test-db-init`, `.env.example` JWT generation guidance |
| 6 | `c56b19c` | `chaimae101` | `fix(matching): harden recomputation, settings refresh, image limits and upload locking` | Async bounded worker + retries + periodic repair + dedupe, settings-signature reconciliation, 36M-pixel / 12,000 px decode limits, LRU cache (512), report row lock for 5-photo limit, batched queries, tests |
| 7 | `49b7f75` | `chaimae101` | `fix(security): enforce CSRF on cookie-authenticated browser mutations` | `CookieCsrfGuardFilter` + regression test for the Spring Security 7 exemption (BUG-16) |
| 8 | `9232111` | `chaimae101` | `feat(deploy): add single-image production build and deployment templates` | Single `Dockerfile` (SPA + API), `compose.prod.yaml`, Caddy HTTPS, `.env.production.example`, SPA shell forwarding, `/healthz`, `SpaServingIntegrationTest` |
| 9 | `d9f6779` | `chaimae101` | `fix(matching): fill factor explanations in batched user match lists` | Factor explanation text populated in list responses |
| 10 | `87882c2` | `chaimae101` | `test(e2e): add current-tree E2E evidence and fresh browser screenshots` | `docs/testing/e2e/live_e2e.py` + report/output (72/72), 21 fresh screenshots in `final-2026-12-21/` |
| 11 | `6afc7b7` | `chaimae101` | `docs(presentation): rebuild the 16-slide deck with real screenshots and speaker notes` | Rebuilt `The_Found_Desk_Presentation.pptx` (16 slides, 11 pictures, 16 note slides) and generator |
| 12 | `4b7d760` | `chaimae101` | `docs: align all required documents with the final verified system` | SRS use-case diagram, 32-table ERDs, rules-v3/API/README/TEST_REPORT v1.3/outline/tracker, new `DEPLOYMENT.md` and `THIRD_PARTY_NOTICES.md`, verification evidence |
| 13 | `bf02f4f` | `chaimae101` | `docs: record finalization commit count, pushed branch and ZIP status` | Finalization/ZIP/remote status updates after the first clean 69-commit tree |
| 14 | `9d93550` | `chaimae101` | `docs: correct finalization commit count to 70 (56 team-phase + 14 finalization)` | Final count correction for the pre-OpenAPI tree and rebuilt ZIP |
| 15 | `c828c0d` | `chaimae101` | `feat(api): add generated OpenAPI documentation and Swagger UI` | springdoc-openapi 3.3.0, `OpenApiConfig` (OpenAPI 3.1 metadata + bearer scheme), public `/swagger-ui/**` + `/v3/api-docs/**`, hidden infra routes, `OpenApiDocumentationIntegrationTest` (2 tests) |
| 16 | (docs commit) | `chaimae101` | `docs: document Swagger UI/OpenAPI and refresh verified counts` | README/API_REFERENCE/SRS/design/TEST_REPORT/TEST counts (120 tests), tracker, outline and deck updated; evidence regenerated |
| 17 | `cd1c149` | `chaimae101` | `docs(testing): record fresh-ZIP verification and final 73-commit evidence` | Clean-extraction verification results added to the evidence file |
| 18 | (this commit) | `chaimae101` | `feat(api): enable Swagger UI CSRF interceptor for authenticated Try it out` | `springdoc.swagger-ui.csrf.*` configuration, interceptor assertion in `OpenApiDocumentationIntegrationTest`, README/API_REFERENCE Try-it-out steps, evidence update; 74 commits on `main` (56 team-phase + 18 finalization) |

## Contribution-planning verification

- **Total planning count:** 20 + 13 + 12 + 11 = **56**.
- **Highest planned contributor:** **Chaima Abouhas (20)**, reflecting the Team Leader role and
  substantial backend implementation responsibilities.
- **Separation from authorship:** planning counts describe intended responsibility contributions and
  do not alter, replace, or claim ownership of any Git commit.

## Actual Git authorship table

Team-phase history (the rewritten 56 commits):

| Git author | Email | Commits authored |
|---|---|---:|
| Chaima Abouhas (Team Leader) | `chaimaabouhas@gmail.com` | **20** |
| Bouchra Ouakili | `ouakilibouchra@gmail.com` | **13** |
| Ilyass Ougaaddi | `ilyassougaaddi@gmail.com` | **12** |
| Ghita Sadek | `bouchrachra5@gmail.com` | **11** |
| **Total** | | **56** |

Finalization commits (18 in total on top of the 56: 10 before final documentation, plus the rebuilt presentation, documentation alignment, the OpenAPI/Swagger feature and its CSRF-enabled Try it out, updated docs/counts, extended evidence and final count/status commits):

| Git author | Email | Commits authored |
|---|---|---:|
| `chaimae101` (local identity of Chaima Abouhas) | `chaimaabouhas@gmail.com` | **18** (10 before final docs + 8 docs/deck/OpenAPI/evidence) |

`git shortlog -sn HEAD` at 74 commits therefore shows 20 / 13 / 12 / 11 / 18. The rewrite updated
author name/email metadata only; the committer field and dates were preserved from the original
history. The pre-rewrite history at `backup/pre-author-rewrite-20261215` had all 56 team-phase
commits authored by `chaimae101 <chaimaabouhas@gmail.com>`.

## Final verification snapshot (21 Dec 2026, pre-audit)

- **Backend:** **120 tests** passed on isolated `lost_found_test` - 77 integration across 15
  `@SpringBootTest` classes + 43 unit across 5 classes; 0 failures, 0 errors, 0 skipped; BUILD
  SUCCESS (MySQL 8.4, Maven/Java 21 in Docker).
- **Database:** `python -m unittest database.test_migrations` → **23 tests OK**; live structural
  verification (33 tables, 33 PKs, 59 FKs, 118 indexes, 21 unique, 33 CHECK, 0 orphan rows, Flyway
  V1–V16).
- **Frontend:** Vitest 5.1.2 — **12 files, 53 tests pass**; `npm run typecheck` passes; `npm run build`
  passes (Vite 8).
- **Live E2E:** **72 passed, 0 failed** on a freshly created isolated `lost_found_e2e` database
  (Flyway V1–V16 + `demo_seed.sql`) through the Vite proxy at `http://127.0.0.1:5173` (21 Dec 2026,
  current tree). The 18 Dec run is superseded and not used as evidence.
- **Browser:** Chromium (in-app browser) checks on 21 Dec 2026; 21 fresh screenshots in
  `docs/testing/screenshots/final-2026-12-21/`.
- **Production bundle:** local simulation on 21 Dec 2026 passed (Docker build, fresh volume, V1–V16,
  SPA routes + `/healthz` 200, API 401, bootstrap 201, login 200, CSRF 403 without header, report
  201, photo 201, image 200, publish 204, restart persistence).
- **Cloud deployment:** publicly deployed on Railway on 22 December 2026 at
  https://app-production-5fd7a090.up.railway.app (branch `final-submission`, commit `d25e245`, root
  `Dockerfile`; one app service + private MySQL + volume at `/data`). Verified against the public
  HTTPS URL: **105/105 main + 14/14 after-restart checks** plus real-browser login/CSRF, `wss://`
  STOMP notification, item photo and analytics/admin-claims checks; evidence in
  `docs/testing/evidence/railway-cloud-verification.md`. The deployment uses a Railway Trial
  workspace with a Railway-provided domain (no custom domain or paid plan).
- **Git / remote:** local `main` = **74 commits** (56 team-phase + 18 finalization). The final tree
  is pushed to `origin/final-submission` (non-destructive, no history rewritten on the remote).
  `origin/main` remains untouched at `9bf5ab9` (old 23-commit single-author history); aligning
  `main` requires explicit authorization (force-with-lease with a remote backup ref, or a
  `merge -s ours` fast-forward) and has not been done. Local backup refs:
  `backup/pre-author-rewrite-20261215` and `refs/original/refs/heads/main` (both `4385e62`).
- **Submission:** final ZIP built from the clean 74-commit tree as
  `The_Found_Desk_University_Lost_and_Found_System_2026-12-25.zip` (357 files, ~15.4 MB) after these
  documents; renaming to the instructor-confirmed `StudentID1_StudentID2_T-XX.zip` convention is
  pending student IDs/topic/team-size confirmation. Fresh extraction verification: see the final
  completion report / `docs/testing/evidence/`.
- **Earlier note (at the time of these documents):** the final ZIP had not yet been built; it is to be built after the
  documentation pass, named per the instructor's convention (team size 4 vs the two-StudentID naming
  pattern needs instructor confirmation).

## Post-delivery functional improvements (22 December 2026)

After the documented finalization commits, a follow-up commit (or commits) on local `main` implemented the requested improvements in a modular way: new migrations V13–V16 (unknown event location, `claim_declarations`, custody previous-state columns + backfill, sample wording cleanup); backend review context endpoints, publishing validator, claimant declaration + typed signature, unknown-location matching, custody previous-state/recorder fields and availability flag; shared frontend `CustodyPanel`, enriched admin claim/moderation/handover drawers with actual photos/declarations/context/checks, claim declaration form, unknown-location forms, natural wording; updated ERD, UML class, activity, sequence, use-case and state diagrams plus SRS/API/DB/test/tracker docs. Verified results (pre-audit, 22 Dec 2026): backend **120/120**, database checks **23/23**, frontend **53/53** plus typecheck and production build; V13–V16 validated on a clone of the development DB with user rows preserved. The earlier 72/72 E2E run predates these changes; its script was updated for the declaration fields. Eight further commits followed on `main` through `7002b1b` (82 commits total), pushed to `origin/final-submission`.

## Pre-submission audit improvements (22 December 2026)

On top of `7002b1b`, the pre-submission audit improvements add migration V17 (`users.auth_version`, `item_reports.expiry_warning_sent_at`, `ix_reports_expiry`), published-report re-moderation for public/photo edits, STAFF + ADMIN claim-review notifications, automatic expiry warnings and safe archiving (`ReportExpiryService`/`ReportExpiryScheduler`), immediate JWT invalidation on suspension/reactivation/role changes (with stale-cookie cleanup), reference-data audit logging, custody event enum alignment, frontend re-moderation notices and nullable DTO typing, plus documentation corrections. Updated verification on 22 December: backend **125/125** (82 integration + 43 unit) on a fresh local MySQL 9.6 instance (UTC session/JVM time zone; Maven 3.9.16/JDK 26 because Docker Desktop was unavailable), database checks **24/24**, frontend **55/55** in 12 files plus typecheck/build. The Railway deployment (commit `d25e245`, V16) was not modified.

## Phase 3 finalization (23 December 2026)

The Phase 3 completion pass added global API error-contract handling for binding/conversion errors, missing request parts/parameters, unsupported methods/media types, missing resources and unexpected failures (with `ApiErrorContractIntegrationTest`), made Compose `test-db-init` drop and recreate `lost_found_test` on every test run, added `storageLocationId` to `OwnedReportResponse` so the found-report edit form prefills the current custody location, hid the Withdraw action for non-withdrawable report states, and corrected API/SRS/design/test documentation (including the `409 INVALID_REPORT_TRANSITION` status, safekeeping error grouping, weights read-only wording, and handover rescheduling semantics). Fresh verification on 23 December: backend **127/127** (84 integration across 16 `@SpringBootTest` classes + 43 unit across 5 classes) on a freshly recreated Docker Compose MySQL 8.4 / Java 21 test database, database checks **24/24**, frontend **56/56** in 12 files plus typecheck and production build. V17 is still not verified live on Railway; the last cloud evidence remains `d25e245` (schema V16).
