# Team Contributions by Work Area

- **Project:** The Found Desk — University Lost and Found Management System
- **Repository:** `chaimae101/university-lost-and-found-system`
- **Snapshot:** local `main` / `origin/final-submission` at `ca5d7b1` (85 commits across the project)
- **Purpose:** describe what each member actually contributed to the project using repository files, implementation, documentation, tests, and commit history. The report distinguishes individual work from shared team work and does not infer authorship from a job title alone.

## How to read this report

- The project has **85 commits** in the current line of history:
  - **56 team-phase commits** (9–15 December 2026) after the team-approved author-metadata rewrite: Chaima Abouhas **20**, Bouchra Ouakili **13**, Ilyass Ougaaddi **12**, Ghita Sadek **11**.
  - **29 finalization, post-delivery, audit, and Phase 3 commits** (21–23 December 2026) authored as `chaimae101 <chaimaabouhas@gmail.com>`, the local Git identity of Chaima Abouhas. Chaima's combined total is therefore **49 commits**.
  - `git shortlog -sne main` prints `chaimae101` (29) and `Chaima Abouhas` (20) as separate names because the display names differ; both use `chaimaabouhas@gmail.com` and are the same person.
- The individual sections below are anchored to commits authored by that member and to the actual files those commits created or changed. Where a document or module was later edited by another member, that later work is described in the shared-work section rather than credited twice.
- The 15 December 2026 rewrite changed only author names and emails for the 56 team-phase commits; commit contents, messages, ordering, dates, and parent relationships were preserved. No further author changes were made for this revision. Historical backup refs remain at `backup/pre-author-rewrite-20261215` and `refs/original/refs/heads/main` (`4385e62`).
- `origin/main` remains the old 23-commit single-author history at `9bf5ab9` and was not force-pushed. The shared delivery branch is `origin/final-submission` (`ca5d7b1`).

## Contribution at a glance

| Member | Authored commits | Main work areas evidenced by authored commits | Representative files / deliverables |
|---|---:|---|---|
| **Chaima Abouhas** | **49** (20 team-phase + 29 finalization) | Backend implementation and integration, authentication/security, reports/moderation, matching engine, claims/custody/handovers, notifications, analytics/audit, database migrations V3–V9 and V11–V17, deployment, OpenAPI, finalization documentation and verification | `backend/src/main/java/edu/university/lostfound/**`, `database/migrations/V3`–`V9` and `V11`–`V17`, `Dockerfile`, `compose.prod.yaml`, `docs/DEPLOYMENT.md`, `docs/testing/e2e/live_e2e.py` |
| **Bouchra Ouakili** | **13** | Database foundation and schema design, requirements/SRS, system design and ERD/DFD documentation, API reference, test-report and presentation deliverables, reliability constraints V10, demo/sample data alignment | `database/migrations/V1`, `V2`, `V10`, `database/schema.sql`, `docs/SRS/SRS.md`, `docs/system-design/DESIGN_REPORT.md`, `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`, `docs/api/API_REFERENCE.md` |
| **Ilyass Ougaaddi** | **12** | Vue 3 single-page application, routing/views/components/stores, API integration, authenticated WebSocket notification client/server wiring, visual redesign, photography and fallback-image catalogue, notification deep links, frontend documentation and presentation assets | `frontend/src/**`, `frontend/src/views/**`, `frontend/src/lib/photos.ts`, `frontend/src/assets/photos/**`, `docs/design/FRONTEND_REDESIGN.md`, `docs/PHOTO_CREDITS.md`, `docs/presentation/**` |
| **Ghita Sadek** | **11** | Backend integration/regression tests, database-foundation test updates, browser verification screenshots, reliability QA checklist, test-report updates and defect/evidence tracking | `backend/src/test/java/edu/university/lostfound/**`, `docs/testing/TEST_REPORT.md`, `docs/testing/RELIABILITY_QA.md`, `docs/testing/screenshots/**` |

---

## 1. Chaima Abouhas — backend, matching, database, integration and finalization

**Scope of authored work:** 20 team-phase commits (`Chaima Abouhas <chaimaabouhas@gmail.com>`) plus 29 later commits (`chaimae101 <chaimaabouhas@gmail.com>`), **49 commits total**. Her work spans the server-side application, matching and reliability logic, schema migrations, deployment/API tooling, and the final release/documentation pass. Later finalization commits also touch frontend, tests, and documents while integrating the other members' work; those commits are listed separately in §1.6 so the work areas are not overstated.

### 1.1 Authentication, accounts and security

- **Authentication foundation — `9a78077`:** implemented BCrypt password hashing, JWT registration/login/logout, first-administrator bootstrap, and token revocation support in `backend/src/main/java/edu/university/lostfound/auth/` and `security/`:
  - `AuthController.java`, `UserAccountService.java`, `UserRepository.java`, `AdminBootstrapService.java`, `AdminBootstrapController.java`, `TokenRevocationRepository.java`.
  - `JwtTokenService.java`, `AuthCookieFactory.java`, `JwtCookieBearerTokenResolver.java`, `SecurityConfiguration.java`.
  - Added `database/migrations/V3__token_revocation.sql`, the auth integration/unit tests (`AuthIntegrationTest.java`, `UserAccountServiceTest.java`), and the related `README.md` and compose/application configuration.
- **Profiles and administrative reference data — `67ef4e7`:** added profile editing and admin-managed categories, campus locations, and storage locations through `AdminReferenceDataController.java`, `ReferenceDataService.java`, `ReferenceDataRepository.java`, `CurrentUserController.java`, and `UpdateProfileRequest.java`, with integration coverage in `ReportIntegrationTest.java`.
- **University profiles, staff controls, and accounts — `895103c`:** added university/affiliation profile fields, staff role grant/revoke and account suspension/reactivation in `AdminAccountService.java`, `AdminAccountController.java`, `UserRepository.java`, and the V9 migration `V9__university_profiles_locations_and_staff.sql`.
- **CSRF and token hardening — `cb2f824`, `49b7f75`, `94b6382`:**
  - `cb2f824` scoped the CSRF cookie to the SPA origin in `SecurityConfiguration.java`.
  - `49b7f75` added `CookieCsrfGuardFilter.java` and regression coverage so unsafe cookie-authenticated browser requests must carry a matching `X-XSRF-TOKEN` header, closing Spring Security 7's bearer-resolver CSRF exemption; also added `SpaServingIntegrationTest.java` and SPA forwarding/health infrastructure.
  - `94b6382` added the V17 `users.auth_version` mechanism (`JwtTokenService`, `UserRepository`, `AdminAccountService`, `JwtCookieBearerTokenResolver`), invalidating existing JWTs immediately on suspension/reactivation/role changes and clearing stale cookies; added reference-data audit logging in `ReferenceDataService`/`ReferenceDataRepository`.

### 1.2 Reports, moderation, lifecycle and uploads

- **Report CRUD, moderation and search — `dad63dd`:** created the report domain and persistence layer:
  - `ReportController.java`, `ReportService.java`, `ReportRepository.java`, request/response DTOs (`LostReportRequest`, `FoundReportRequest`, `UpdateReportRequest`, `ModerationRequest`, `OwnedReportResponse`, `PublicItemResponse`, recovery/page records).
  - Migrations `V4__report_private_details_and_custody_policy.sql`, `V5__reported_location_description.sql`, `V6__lost_recovery_history.sql`.
  - `ReportIntegrationTest.java` and the report-facing documentation/schema updates.
- **Photos, staff controls and demo data — `895103c`:** added report photo upload/storage and response models (`ReportImageService.java`, `ReportImageStorage.java`, `ReportImageResponse.java`, `ReportController` image routes), staff/admin controls, and opt-in sample data (`database/demo_seed.sql` / `docs/DEMO_DATA.md`), with V9 schema changes.
- **Review context and publishing rules — `0e4546b` (22 Dec):** added `ReportPublishValidator.java`, `ReportPublishCheck.java`, `ReportPublishEvaluation.java`, and admin review endpoints in `backend/src/main/java/edu/university/lostfound/review/` (`AdminReviewController`, `AdminReviewService`, `ReviewRepository`, response DTOs). Publishing checks and review context cover report facts, photos, claims, matches, custody, and blockers.
- **Re-moderation, expiry and Phase 3 fixes — `94b6382` (23 Dec):**
  - Published-report public edits/photos return to moderation; `ReportService`/`ReportRepository`/`ReportImageService` handle the transition.
  - Added automatic expiry warning/archiving in `ReportExpiryService.java`, `ReportExpiryScheduler.java`, and `V17__session_invalidation_and_report_expiry.sql`.
  - `AuthExceptionHandler` and `ApiErrorContractIntegrationTest` add the uniform API error envelope for binding, missing-part/parameter, method/media-type, missing-resource, and unexpected errors; `compose.yaml` test-db initialization recreates `lost_found_test`.
  - Added `storageLocationId` to `OwnedReportResponse` for edit-form prefill.
- **Frontend release fixes in the finalization pass — `805a00f`, `c0e8d74`, `84025c7`, `ba208ed`:** Chaima's finalization commits also changed the SPA (photo provenance/factor presentation, timezone/CSRF/admin fixes, CustodyPanel/review drawers, re-moderation notices, edit prefill, Withdraw visibility). These are cross-area release fixes on top of Ilyass's frontend foundation, not separate team-phase ownership.

### 1.3 Matching engine and reliability

- **Initial matching and handover workflow — `f337eba`:** implemented `matches/` (`MatchingService.java`, `MatchingRepository.java`, `RuleBasedMatchScorer.java`, `MatchWeights.java`, controllers/DTOs) and handover support (`handovers/**`), plus `V8__matching_review_and_handover_workflows.sql` and matching/handover integration and scorer tests.
- **Characteristic-aware scoring — `4573d2f`:** extended `RuleBasedMatchScorer.java` and `MatchWeights.java` to score shared item characteristics and word-form overlaps, with `RuleBasedMatchScorerTest.java` coverage.
- **Reliability hardening — `7f5841a`:** added `MatchingRecomputeScheduler.java` and `MatchingReconciliationRunner.java`, post-commit recomputation/reconciliation, settings-signature refresh, threshold-only persistence, stale snapshot handling, notification dedupe and report/moderation consistency fixes across `matches/`, `reports/`, `notifications/`, `claims/`, `handovers/`, `safekeeping/` and the V10/ schema alignments.
- **Photo similarity and provenance — `bb4447f` (21 Dec):** introduced rules-v3 with the `IMAGE` factor, `ImageFeatureExtractor.java`, `ImageFeatureService.java`, `VisualComparison.java`, `MatchingImage.java`, `MatchWeights`/`RuleBasedMatchScorer` updates, `V11__visual_and_contextual_matching.sql`, `V12__image_origin_and_default_provenance.sql`, `ReportDefaultImageCatalog`, `ReportImageOrigin`, schema/demo/test updates and new tests (`ImageFeatureExtractorTest`, expanded `MatchingIntegrationTest`, `RuleBasedMatchScorerTest`).
- **Recomputation, caching and upload limits — `c56b19c` (21 Dec):** bounded daemon worker/retries/repair, settings reconciliation, pixel/dimension decode limits, bounded LRU feature cache, report-row locking for the five-photo limit, duplicate-key recovery, and new/updated tests (`ImageFeatureServiceTest`, `MatchingRecomputeSchedulerTest`, `ImageFeatureExtractorTest`, `MatchingIntegrationTest`, `ReportIntegrationTest`, etc.).
- **Explanation and location fixes — `d9f6779`, `4e2e1e1`, `0e4546b`:** filled factor explanation text in batched match lists; added explicit unknown-location matching (`eventLocationUnknown`/`LOCATION_UNKNOWN` handling in scorer, repository, service and V13 migration); added review/publish validation respectively.

### 1.4 Claims, custody, handovers, notifications, analytics and audit

- **Claims and safekeeping — `9f06c8c`:** created `claims/**` (`ClaimController`, `AdminClaimController`, `ClaimService`, `ClaimRepository`, `ClaimEvidenceStorage`, status/DTO records) and `safekeeping/**` (`SafekeepingController`, `SafekeepingService`, `SafekeepingRepository`, custody/availability DTOs), plus `V7__claim_workflow_constraints_and_responses.sql` and `ClaimAndSafekeepingIntegrationTest.java`. Implemented private submissions/evidence, claim status transitions, active-claim uniqueness, custody events, availability rules, and state/audit history.
- **Handovers — `f337eba` and later workflow updates:** `HandoverController`, `AdminHandoverController`, `HandoverService`, `HandoverRepository`, handover history/detail DTOs, scheduling/cancellation/completion, conflict-of-interest checks, item return and custody events; `0e4546b` extended handover/custody records for previous-state tracking.
- **Notifications — `87d9c09`:** implemented in-app notifications, persistence, unread counts, mark-read/mark-all, per-recipient dedupe and event hooks in `notifications/**` and calling services, with `NotificationIntegrationTest.java`. Ilyass's `2e4114c` (see §3.2) added the authenticated WebSocket push layer over this notification model; later `94b6382` added STAFF+ADMIN claim-review notifications and expiry notifications.
- **Analytics and audit — `f6b3166`:** implemented admin analytics and audit history in `analytics/**` (`AnalyticsController`, `AnalyticsService`, `AnalyticsRepository`, overview/category/status/activity DTOs) and `audit/**` (`AuditLogController`, `AuditLogService`, `AuditLogRepository`, `AuditLogResponse`), with `AdminInsightsIntegrationTest.java`.
- **Claim declarations and review context — `0e4546b`, `4e2e1e1`:** added `ClaimDeclarationCatalog`, `ClaimDeclarationTemplateResponse`, `ClaimDeclarationResponse`, `claim_declarations` schema/V14, claim declaration acceptance/typed-signature validation, admin claim review context (`ClaimReviewContextResponse`, `ReviewRepository`), and related integration/unit tests.

### 1.5 Database migrations, deployment, OpenAPI and operational verification

- **Schema/migrations:** authored migrations `V3`–`V9` and `V11`–`V17` (with Bouchra authoring `V1`, `V2`, and `V10`), plus compatible updates to `database/schema.sql`, `database/README.md`, and `database/test_migrations.py` where needed. Examples: `V3__token_revocation.sql`, `V4`–`V6` report lifecycle, `V7` claims, `V8` matching/handover, `V9` profiles/staff, `V11`–`V12` visual matching/image provenance, `V13`–`V16` unknown location/declarations/custody/sample wording, `V17` session invalidation/expiry.
- **Local and production packaging — `616a784`, `9232111`, `d25e245`:**
  - `616a784` added the Compose `test-db-init` service and updated `.env.example` for JWT/secret generation.
  - `9232111` added the single-image production build: root `Dockerfile`, `compose.prod.yaml`, `deploy/Caddyfile`, `.dockerignore`, `.env.production.example`, `HealthController.java`, `SpaForwardController.java`, and `SpaServingIntegrationTest.java`.
  - `d25e245` added `docker-entrypoint.sh` and root-owned volume preparation/drop-privilege handling for Railway.
- **OpenAPI/Swagger — `c828c0d`, `b1ba65d`:** added `springdoc-openapi`, `OpenApiConfig.java`, public `/v3/api-docs` and `/swagger-ui/**` routes, `OpenApiDocumentationIntegrationTest.java`, and the Swagger UI CSRF interceptor for authenticated Try-it-out requests.
- **End-to-end and browser evidence — `87882c2`:** added `docs/testing/e2e/live_e2e.py`, `live_e2e_report.json`, `live_e2e_output.txt` (72/72 API-level E2E scenarios on an isolated migrated/demo-seeded database), and 21 fresh screenshots under `docs/testing/screenshots/final-2026-12-21/`.
- **Cloud verification — `a6bfd6d`, `7002b1b`:** documented and verified the Railway deployment (`docs/DEPLOYMENT.md`, `docs/testing/evidence/railway-cloud-verification.md`, `docs/testing/railway/railway_cloud_verify.py` and JSON results; 105/105 main checks + 14/14 after restart).

### 1.6 Finalization, documentation and release pass (21–23 December 2026)

The 29 commits from `bb4447f` through `ca5d7b1` are authored as `chaimae101 <chaimaabouhas@gmail.com>` and cover the finalization, post-delivery improvements, pre-submission audit, and Phase 3 work. Major examples:

- **Release/code integration:** `bb4447f` (photo matching/provenance V11–V12), `c56b19c` (matching hardening), `49b7f75` (CSRF guard), `9232111` (single-image build), `c828c0d`/`b1ba65d` (OpenAPI/Swagger), `d25e245` (Railway entrypoint), `94b6382` (V17 + API error contract), `ba208ed` (frontend release fixes).
- **Tests and QA evidence:** `87882c2` (E2E script/report + 21 screenshots), `cd1c149` (fresh-ZIP verification), `0e4546b`/`94b6382` and `84025c7`/`ba208ed` test additions supporting new workflows, and updated `docs/testing/TEST_REPORT.md`/`RELIABILITY_QA.md`.
- **Documentation and presentation:** `41d30fd`, `4b7d760`, `bf02f4f`, `9d93550`, `bb94b75`, `cd1c149`, `4e2e1e1`, `34cbc0e`, `916ba06`, `a6bfd6d`, `7002b1b`, and `ca5d7b1` updated `README.md`, `docs/SRS/SRS.md`, `docs/system-design/DESIGN_REPORT.md`, `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`, `docs/api/API_REFERENCE.md`, `docs/DEMO_DATA.md`, `docs/DEPLOYMENT.md`, `docs/THIRD_PARTY_NOTICES.md`, `docs/PROJECT_TRACKER.md`, `docs/CONTRIBUTION_PLAN.md`, test docs, and the presentation outline/deck. `6afc7b7` rebuilt the 16-slide `docs/presentation/The_Found_Desk_Presentation.pptx` and its generator `docs/presentation/build_presentation.py` with real screenshots, architecture/ERD/matching diagrams, and speaker notes.
- **Shared-work boundary:** these later commits build on and modify artifacts originally created by Bouchra (database, SRS/design/API/test docs), Ilyass (frontend, presentation assets, photos), and Ghita (tests/QA docs). They are recorded under Chaima because the current commit history attributes them to `chaimae101`; they are not presented as evidence of backend-only work or as replacing the earlier individual contributions.

### Individual vs shared (Chaima)

- **Individual:** backend implementation and integration in `backend/src/main/java/edu/university/lostfound/**`, migrations/schema changes V3–V9/V11–V17, deployment/OpenAPI tooling, E2E/cloud verification scripts and the finalization/release commits listed above.
- **Shared:** the overall release combines Bouchra's requirements/design/database foundation, Ilyass's frontend/photo/presentation assets, and Ghita's tests/QA evidence; Chaima's finalization pass updates and verifies all of those areas. Chaima's 49-commit count includes those cross-area finalization commits under `chaimae101`.

---

## 2. Bouchra Ouakili — requirements, system design, documentation and database

**Scope of authored work:** **13 commits** (`Bouchra Ouakili <ouakilibouchra@gmail.com>`, 9–15 December 2026). Her authored commits establish the database foundation, the initial requirements/design/API/test-report/presentation deliverables, the V10 reliability constraints, and reliability-related documentation updates.

### 2.1 Database foundation and schema design

- **Verified MySQL foundation — `a97f095` (9 Dec, initial commit):** added 18 files (2,590 lines), including:
  - `database/migrations/V1__initial_schema.sql` (26 initial tables), `database/migrations/V2__reference_data.sql` (roles, categories, safekeeping arrangements, matching factors/settings), `database/schema.sql`, `database/seed.sql`, `database/sync_snapshots.py`, and `database/test_migrations.py`.
  - `backend/src/test/java/edu/university/lostfound/DatabaseFoundationTest.java` (initial database integration tests), `backend/pom.xml`, `backend/src/main/resources/application.yml`, `LostAndFoundApplication.java`.
  - Local environment and setup files: `.env.example`, `.gitignore`, `.gitattributes`, `compose.yaml`, `README.md`, `database/README.md`, `docs/PROJECT_TRACKER.md`, and the initial `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`.
  - The schema was subsequently extended by team migrations to the final 33-table Flyway V1–V17 model; Bouchra's V1/V2 remain the base tables and reference data.
- **V10 reliability constraints — `d0143d9` (15 Dec):** added `database/migrations/V10__reliability_matching_and_notification_constraints.sql`, updated `database/schema.sql`, `database/sync_snapshots.py`, and `database/test_migrations.py`. The migration adds notification `dedupe_key` with unique `(recipient_id, dedupe_key)` idempotency, the `CHARACTERISTICS` factor and rules-v2 default weights, generated `current_pair_key` uniqueness, legacy snapshot retirement/deduplication, and the `matching.reconciled_version` setting, so only one current snapshot exists per lost/found pair and algorithm version.
- **Demo data alignment — `e5b79e6` (15 Dec):** updated `database/demo_seed.sql` so demonstration reports, matches, factors, and notifications follow the reliable rules (including snapshot/notification consistency) instead of stale/demo-only assumptions.
- **Database documentation — `e348c1b`:** updated `database/README.md` with V10 constraints and clean/isolated test-database guidance.

### 2.2 Requirements, system design and ERD/DFD documentation

- **Initial deliverables — `ddfeda8` (11 Dec):** added/updated 11 files (2,030 insertions):
  - `docs/SRS/SRS.md` — initial software requirements specification.
  - `docs/system-design/DESIGN_REPORT.md` — initial system design report.
  - `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md` — updated database/ERD and DFD proposal.
  - `docs/api/API_REFERENCE.md` — initial REST API reference.
  - `docs/testing/TEST_REPORT.md` — initial test report.
  - `docs/presentation/PRESENTATION_OUTLINE.md`, `docs/presentation/The_Found_Desk_Presentation.pptx`, and `docs/presentation/build_presentation.py` — initial presentation outline, deck, and generator.
  - `docs/PROJECT_TRACKER.md`, `README.md`, and `frontend/README.md` updates.
- **SRS reliability requirements — `1060c60` (15 Dec):** updated `docs/SRS/SRS.md` for matching, moderation, notifications, and QA criteria.
- **Design/ERD/DFD updates — `6eee0c0` (15 Dec):** updated `docs/system-design/DESIGN_REPORT.md` and `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md` with V10 reliability, scoring, notification, and schema design details.
- **Final reliability traceability — `1bf6faf` (15 Dec):** updated `README.md`, `docs/PROJECT_TRACKER.md`, and `docs/SRS/SRS.md` with final reliability hardening results and verification counts.

### 2.3 API reference, README and demo/sample-data documentation

- **API contracts:** `d1779d1`, `75b5eb5`, and `ad5ec17` updated `docs/api/API_REFERENCE.md` for reconciliation, dedupe, moderation, search, match listing, moderation rejection, and stale direct-access responses.
- **README reliability description — `3a3d4c7`:** documented reliable matching, moderation, notifications, and search in `README.md`.
- **Demo-data notes — `60ea43f`:** updated `docs/DEMO_DATA.md` for demonstration content and notification consistency.
- **Shared documentation evolution:** these files were later revised during the 21–23 December finalization pass (`chaimae101`, e.g. `4b7d760`, `34cbc0e`, `a6bfd6d`, `ca5d7b1`) and earlier by Ilyass/Ghita in specific sections. Bouchra's authored commits above are the basis for her contribution; later edits to the same files are not attributed to her.

### Individual vs shared (Bouchra)

- **Individual:** V1/V2 database foundation and initial DB tests; V10 reliability constraints; initial SRS/design/API/test-report/presentation deliverables; reliability documentation updates.
- **Shared:** the database schema was extended by Chaima's V3–V9 and V11–V17 migrations; the SRS, design, API reference, test report, and presentation later received team/finalization updates. Her work established the requirements, design vocabulary, schema foundation, and documentation structure that the team then evolved.

---

## 3. Ilyass Ougaaddi — frontend, UI, integration and presentation assets

**Scope of authored work:** **12 commits** (`Ilyass Ougaaddi <ilyassougaaddi@gmail.com>`, 11–15 December 2026). His commits build the SPA, connect it to the backend, add WebSocket notification support, redesign the visual system, and correct fallback photography and deep-link navigation.

### 3.1 Vue single-page application foundation

- **Full SPA scaffold — `a5246ab` (11 Dec):** added 49 files (10,041 lines) forming the Vue 3 + TypeScript + Vite frontend:
  - `frontend/src/router/index.ts` (route table, guards, redirects), `frontend/src/App.vue`, `frontend/src/main.ts`, `frontend/src/style.css`, `frontend/index.html`, `frontend/package.json`, `frontend/vite.config.ts`.
  - Core libraries/stores/types: `frontend/src/lib/api.ts`, `frontend/src/lib/format.ts`, `frontend/src/stores/auth.ts`, `frontend/src/stores/reference.ts`, `frontend/src/stores/toast.ts`, `frontend/src/types/api.ts`.
  - Public/user views: `HomeView.vue`, `ItemDetailView.vue`, `LoginView.vue`, `RegisterView.vue`, `ReportCreateView.vue`, `MyReportsView.vue`, `MyMatchesView.vue`, `MyClaimsView.vue`, `MyHandoversView.vue`, `NotificationsView.vue`, `NotFoundView.vue`.
  - Admin views: `AdminAnalyticsView.vue`, `AdminAuditView.vue`, `AdminClaimsView.vue`, `AdminHandoversView.vue`, `AdminMatchesView.vue`, `AdminModerationView.vue`, `AdminSafekeepingView.vue`.
  - Shared components: `AppHeader.vue`, `AppFooter.vue`, `AccountTabs.vue`, `AdminTabs.vue`, `ItemCard.vue`, `ChartPanel.vue`, `PaginationBar.vue`, `StatusBadge.vue`, `ToastHost.vue`, `EmptyState.vue`, `ErrorNotice.vue`, `LoadingBlock.vue`, `PageHeader.vue`, and related component styles.
- **Frontend implementation record — `0347870`:** updated `README.md` and `docs/PROJECT_TRACKER.md` to record the full-stack implementation and verification.

### 3.2 Authenticated WebSocket notification integration

- **`2e4114c` (11 Dec) — “add authenticated WebSocket push”:** this cross-tier contribution added both backend and frontend pieces:
  - Backend: `backend/pom.xml` WebSocket/STOMP dependencies; `notifications/WebSocketConfiguration.java`, `JwtHandshakeInterceptor.java`, `NotificationPushService.java`; updates to `NotificationRepository.java`/`NotificationService.java`; and `NotificationWebSocketIntegrationTest.java`.
  - Frontend: `@stomp/stompjs` dependency, `frontend/src/lib/notificationStream.ts`, updates to `AppHeader.vue` (live connection/reconnect integration), `NotificationsView.vue`, and Vite WebSocket proxying (`frontend/vite.config.ts`).
  - This commit supplied the push delivery layer while Chaima's `87d9c09` supplied the persisted inbox/event model; both parts are required for the live notification feature.

### 3.3 Visual identity, photography and motion redesign

- **Redesign — `31fe01c` (14 Dec):** 59 files changed (5,833 insertions), including:
  - `frontend/src/redesign.css` (4,814 lines), `frontend/src/lib/photos.ts`, `frontend/src/directives/reveal.ts`, `frontend/src/components/CountUp.vue`, updated `AppHeader.vue`, `AppFooter.vue`, `ItemCard.vue`, `HomeView.vue`, `ItemDetailView.vue`, `LoginView.vue`, `RegisterView.vue`, `ReportCreateView.vue`, `MyReportsView.vue`, `MyMatchesView.vue`, `AdminAnalyticsView.vue`, and `NotFoundView.vue`.
  - Local typography and photography assets under `frontend/src/assets/fonts/` and `frontend/src/assets/photos/` (e.g. `hero-campus.webp`, `hero-library.webp`, `library-shelves.webp`, `storage-archive.webp`, item photos).
  - Documentation and visual evidence: new `docs/PHOTO_CREDITS.md`, new `docs/design/FRONTEND_REDESIGN.md`, updated `docs/testing/TEST_REPORT.md`, `docs/testing/screenshots/README.md`, `frontend/README.md`, `README.md`, and five redesign screenshots `docs/testing/screenshots/05-redesign-home.jpeg` through `09-redesign-responsive.jpeg`.
- **Fallback photography fixes — `be521d2`, `eaf4ccf`, `751cccf`, `f2b8aa4` (15 Dec):**
  - Replaced mismatched fallback images (`item-books.webp`, `item-glasses.webp`, `item-keys.webp`, `item-umbrella.webp`) and added `item-card-holder.webp`, `item-earbuds.webp`, `item-hoodie.webp`, `item-textbook.webp`, `item-usb.webp`, `item-wallet.webp`; removed the old wallet-keys image and updated category/fallback mapping in `frontend/src/lib/photos.ts`.
  - Updated `docs/PHOTO_CREDITS.md` and `docs/design/FRONTEND_REDESIGN.md` to match the corrected local photography.

### 3.4 Notification deep links and navigation

- **Notification action routing — `2cf6226` (15 Dec):** updated `frontend/src/views/NotificationsView.vue` so notification actions route by event type and ID: match events to `my-matches?suggestion=...`, staff claim-review events to `admin-claims?claim=...`, claimant claim events to `my-claims?claim=...`, handover events to the item detail, and other report events to `my-reports?report=...`.
- **Match deep link — `1bc231f` (15 Dec):** updated `frontend/src/views/MyMatchesView.vue` to parse the `suggestion` query parameter, open the requested match drawer, validate query IDs, clear the query when closing, and handle route/query changes.
- **Claim deep links — `bd96873` (15 Dec):** updated both `frontend/src/views/AdminClaimsView.vue` and `frontend/src/views/MyClaimsView.vue` to open the requested claim from `?claim=<id>`, handle errors/toasts, clear query parameters on close, and keep selection in sync with route changes.
- **Owned-report deep link — `7cc3428` (15 Dec):** updated `frontend/src/views/MyReportsView.vue` to open the requested owned report from `?report=<id>` with validation, error handling, query cleanup and route synchronization.

### Individual vs shared (Ilyass)

- **Individual:** Vue SPA architecture/views/stores/API client/routing, initial styling, WebSocket push server/client integration, 2026 visual redesign and local photography, fallback mapping/credits, and notification deep-link navigation.
- **Shared:** his SPA consumes the backend REST/WebSocket APIs implemented primarily by Chaima; the visual redesign and photo assets were later used in the rebuilt presentation; the initial presentation outline/deck was created by Bouchra and later rebuilt by Chaima's finalization. The later frontend commits `805a00f`, `c0e8d74`, `84025c7`, and `ba208ed` are authored under `chaimae101` and are recorded in §1.6, not attributed to Ilyass. The Vitest frontend suite (`frontend/src/test/`) was added in `c0e8d74` and expanded later under `chaimae101`.

---

## 4. Ghita Sadek — testing, QA, validation and test documentation

**Scope of authored work:** **11 commits** (`Ghita Sadek <bouchrachra5@gmail.com>`, 9–15 December 2026). Her commits add backend regression/integration coverage, browser verification evidence, a reliability QA checklist, and test-report updates.

### 4.1 Backend integration and regression tests

- **Matching coverage — `e63e12c` (15 Dec):** expanded `backend/src/test/java/edu/university/lostfound/matches/MatchingIntegrationTest.java` to cover item characteristics, thresholds, stale snapshot rows, and concurrent matching/persistence behavior.
- **Notification coverage — `2d2bd7e` (15 Dec):** expanded `backend/src/test/java/edu/university/lostfound/notifications/NotificationIntegrationTest.java` to verify idempotent notification creation and database-level dedupe enforcement.
- **Report/search/lifecycle coverage — `4b5ed79` (15 Dec):** expanded `backend/src/test/java/edu/university/lostfound/reports/ReportIntegrationTest.java` to cover characteristic word-form search, expiry filtering, and recovered-report edit/withdraw locks.
- **Moderation workflow coverage — `9405740` (15 Dec):** added/expanded `backend/src/test/java/edu/university/lostfound/moderation/ModerationWorkflowIntegrationTest.java` to verify staff moderation decisions, claim/report separation, and audit records.
- **Sample-data consistency — `614cbb2` (15 Dec):** expanded `backend/src/test/java/edu/university/lostfound/DemoSeedIntegrationTest.java` to verify seeded matches, factor rows, and notification dedupe consistency.
- **Database-foundation schema checks — `e44a8ee` (15 Dec):** updated `backend/src/test/java/edu/university/lostfound/DatabaseFoundationTest.java` for V10 dedupe, current-snapshot uniqueness, and factor schema coverage.
- **WebSocket duplicate-push coverage — `8fe41cf` (15 Dec):** expanded `backend/src/test/java/edu/university/lostfound/notifications/NotificationWebSocketIntegrationTest.java` to verify duplicate notification events are persisted and pushed only once over WebSocket.

These are authored commit contributions; the current test files also contain later additions/updates from the 21–23 December finalization pass (e.g. `ImageFeatureExtractorTest`, `ImageFeatureServiceTest`, `MatchingRecomputeSchedulerTest`, `ApiErrorContractIntegrationTest`, expanded assertions in the above classes), which are not attributed to Ghita.

### 4.2 Browser verification evidence

- **`ee1815f` (11 Dec) — browser verification screenshots:** added `docs/testing/screenshots/01-public-home.jpeg`, `02-private-claim.jpeg`, `03-match-suggestion.jpeg`, `04-admin-analytics.jpeg`, and `docs/testing/screenshots/README.md`; updated `README.md`, `docs/PROJECT_TRACKER.md`, and `docs/testing/TEST_REPORT.md` to record browser verification.
- Later screenshot evidence (`05-redesign-*.jpeg` by Ilyass; `final-2026-12-21/*.png` by Chaima's finalization commit `87882c2`) extends this visual evidence but is not attributed to Ghita.

### 4.3 Reliability QA and test documentation

- **`2eb9799` (15 Dec):** created `docs/testing/RELIABILITY_QA.md` — the reliability verification checklist covering reported matching, notification, navigation, homepage, imagery, moderation, security, upload, and async-recomputation issues, with checks and observed evidence. The file was later extended with additional final verification counts/notes in the 21–23 December pass.
- **`5e305d9` (15 Dec):** updated `docs/testing/TEST_REPORT.md` with the 74-test reliability results, bug resolutions, and related evidence.
- **`138fc6d` (9 Dec):** recorded the MySQL verification and connection fix in `docs/PROJECT_TRACKER.md`.
- `docs/testing/TEST_REPORT.md` itself was initially created by Bouchra in `ddfeda8` and was later updated by Ghita and by Chaima's finalization pass; Ghita's specific authored updates are `ee1815f` and `5e305d9` (plus the related tracker entry).

### Individual vs shared (Ghita)

- **Individual:** named integration/regression test additions and updates, initial browser screenshot/verification evidence, the initial `docs/testing/RELIABILITY_QA.md` checklist, and the 15 December test-report reliability update.
- **Shared:** the final released test suite also includes tests and QA changes authored during finalization by `chaimae101`, the database contract checks in `database/test_migrations.py` originally created by Bouchra, and the features under test implemented across the team. The final verification totals (127 backend / 24 database / 56 frontend tests, 72/72 E2E, 105/105 + 14/14 cloud checks) are shared release results, not all authored by one member.

---

## 5. Shared team work and integrated outcomes

The project is one integrated system; the individual contributions above overlap in the following explicitly shared areas:

1. **End-to-end product integration:** Chaima's backend/APIs and database changes, Bouchra's schema and specifications, Ilyass's SPA/client integration, and Ghita's tests/QA evidence all had to agree on the same data model, endpoints, state transitions, and UI behavior.
2. **Documentation evolution:** `README.md`, `docs/SRS/SRS.md`, `docs/system-design/DESIGN_REPORT.md`, `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`, `docs/api/API_REFERENCE.md`, `docs/testing/TEST_REPORT.md`, `docs/testing/RELIABILITY_QA.md`, `docs/presentation/PRESENTATION_OUTLINE.md`, `docs/PHOTO_CREDITS.md`, `docs/design/FRONTEND_REDESIGN.md`, and `docs/PROJECT_TRACKER.md` were created/updated by multiple members at different stages. The commit-level evidence above identifies who authored which updates; later editors are not erased or credited with earlier work.
3. **Presentation and visual assets:** Bouchra's `ddfeda8` created the initial outline/deck/generator; Ilyass created the redesigned frontend, local photography/fallback assets, photo credits, and frontend redesign documentation; Chaima's `6afc7b7` later rebuilt the 16-slide deck with real screenshots, diagrams and speaker notes. The final deck is therefore shared output.
4. **Testing and validation:** Ghita authored the named backend integration/regression tests and QA docs; Ilyass's `31fe01c` and `2e4114c` added/updated frontend/test coverage for redesign and WebSocket behavior; Bouchra's `test_migrations.py` checks the schema; Chaima's finalization commits expanded integration, frontend, E2E, and API-error tests and updated test evidence. The full test suite is a shared release asset.
5. **Finalization and release pass (21–23 December 2026):** the 29 commits `bb4447f`…`ca5d7b1` are attributed to Chaima under `chaimae101` and integrate/finish work across the stack (including frontend release fixes, documentation alignment, deployment, E2E/cloud evidence, and Phase 3). They are recorded transparently rather than redistributed to other members.

## 6. Authorship verification and evidence trail

- **Current Git authorship (85 commits on `main`/`origin/final-submission`):**

| Git author identity | Email | Team-phase 56 | 21–23 Dec 29 | Total |
|---|---|---:|---:|---:|
| Chaima Abouhas | `chaimaabouhas@gmail.com` | 20 | — | **20** |
| `chaimae101` (Chaima's local identity) | `chaimaabouhas@gmail.com` | — | 29 | **29** |
| Bouchra Ouakili | `ouakilibouchra@gmail.com` | 13 | 0 | **13** |
| Ilyass Ougaaddi | `ilyassougaaddi@gmail.com` | 12 | 0 | **12** |
| Ghita Sadek | `bouchrachra5@gmail.com` | 11 | 0 | **11** |
| **Total** | | **56** | **29** | **85** |

- **Combined per-member totals:** Chaima Abouhas **49** (20 + 29), Bouchra Ouakili **13**, Ilyass Ougaaddi **12**, Ghita Sadek **11**.
- **Evidence used for this revision:** authored commit history (`git log --author`, `git show --stat`), commit contents and file paths, existing repository implementation, SRS/design/API/test documentation, tests and verification evidence, and the previously recorded team-approved 56-commit mapping. No Git commit author metadata, commit contents, dates, ordering, or remote refs were changed by this documentation revision.
- **History preservation:** local backup refs remain `backup/pre-author-rewrite-20261215` and `refs/original/refs/heads/main` (`4385e62`); `origin/main` remains untouched at `9bf5ab9`; the updated delivery history is on `origin/final-submission` at `ca5d7b1`. No force-push was performed.
