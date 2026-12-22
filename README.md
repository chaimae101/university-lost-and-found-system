# The Found Desk — University Lost & Found Management System

A university-focused web application for reporting and finding lost items, suggesting possible
matches with explainable evidence (including content-based photo comparison), reviewing private
ownership claims with evidence, and recording safekeeping, custody, and physical handovers.

**Current stage (22 December 2026):** the full-stack system is implemented, documented, and tested.
The Vue 3 SPA and Spring Boot API cover public browse/search with photos and fallback illustrations,
lost/found reports with photo upload and image provenance, explainable `rules-v3` matching,
private claims with a signed claimant declaration and evidence, complete administrative review context (report, actual photos, people, declaration, custody, matches and publish checks), safekeeping/custody (including transfers during active claims), handovers, in-app notifications with live
WebSocket delivery, analytics, audit history, university-affiliation verification, staff accounts,
reference-data administration, matching and guidance settings, and an opt-in sample-data
set. The production bundle (single image, `compose.prod.yaml`, Caddy HTTPS profile) is prepared and
**locally verified**, and the application is **deployed publicly on Railway**:
**https://app-production-5fd7a090.up.railway.app** (22 December 2026; verified end-to-end against the
live URL, including persistence across an app-service restart — see
[`docs/testing/evidence/railway-cloud-verification.md`](docs/testing/evidence/railway-cloud-verification.md)).
The pre-submission audit improvements are included in the repository: re-moderation of
edited published reports, STAFF + ADMIN claim-review notifications, automatic expiry
warnings/archiving, immediate JWT invalidation on suspension/reactivation/role changes, audited
reference-data changes, and custody enum/DTO alignment. They have not yet been verified on Railway;
the last cloud verification remains commit `d25e245` (schema V16). The latest full local regression
run on a fresh Docker Compose test database passed: backend 127/127, database checks 24/24,
frontend 56/56 plus type-check and production build; the API-level E2E script was updated for
claimant declarations (the previous 72/72 run predates these changes).

## Features

- **Public discovery:** combined lost/found browse and search with word-form/prefix-tolerant keyword
  search over public fields only, kind/category/location/date filters, sorting and pagination;
  published report detail with image gallery. Reports with uploaded photos use them; reports
  without uploads receive server-derived default illustrations (`imageOrigin` `DEFAULT` /
  `NONE`, with `defaultImageKey`), which are never stored and excluded from matching. Reports with
  an unknown location are clearly labelled "Location not known".
- **Reports and photos:** create lost/found reports with separate private identifiers or an explicit
  "I don't know the location" option (stored as `event_location_unknown`, with no location fields);
  eligible owner editing and soft withdrawal; lost-item recovery history; found-item safekeeping
  arrangement and valuable-item hint. Moderation validates completeness before publishing
  (`409 REPORT_INCOMPLETE` blocks missing name/description/category/date/location or incomplete
  found custody; missing optional photos are warnings) and shows actual uploaded photos. Owners can upload (PNG/JPEG/WebP, ≤ 5 MiB, max 5 per report, row-locked
  limit check), replace, delete, and fetch photos; uploads are stored outside MySQL, validated by
  content, and served through authorized endpoints. Editing public details or photos on a
  `PUBLISHED` report returns it to `IN_REVIEW` (hidden from public pages and matching) until staff
  re-approve it; private-identifier-only edits keep it published. Publishing sets `expires_at` from
  `reports.default_expiry_days` (90 days); a scheduled sweep warns owners
  `reports.expiry_warning_days` (7) days ahead and archives expired reports only when no active
  claim, scheduled handover, or found item in `AWAITING_STORAGE` / `RESERVED_FOR_COLLECTION` /
  `RETURNED` blocks it (history, audit and owner notification).
- **Explainable matching (`rules-v3`):** seven weighted factors — photo similarity 30, category 15,
  report title 15, public description 15, characteristics 15, event time 5, location 5 — with
  default thresholds 45 (possible) / 75 (strong). Photos are compared by actual image content
  (grayscale layout, edges, color/brightness histograms, difference hashes, edge-orientation
  gradients), not URLs or file names; identical uploads on both reports are capped at 0.50
  (`IMAGE_DUPLICATE_UPLOAD`); `DEFAULT` placeholders never contribute (`IMAGE_NOT_PROVIDED` when a
  side has no upload) and the image weight is redistributed. A report marked with an unknown location
  never earns `LOCATION` points and is explained as `LOCATION_UNKNOWN`; known-location scoring is
  unchanged. After-commit recomputation is
  asynchronous with retries and repair; `PUT /api/v1/admin/matching/settings` reconciles
  immediately, threshold lowering reveals newly eligible matches, and operator-side weight changes
  in `system_settings` produce fresh snapshots (weights stay read-only through the API/UI). Users
  can dismiss a suggestion for themselves; staff/admin can confirm or dismiss with a reason.
- **Private claims and evidence:** claim submission on a published, available found item, one
  active claim per user/item, append-only claimant responses, and a versioned claimant declaration
  that must be accepted and signed by typing the claimant's full account name; the server stores
  the version, statement snapshot, typed signature, identity and timestamp, and displays it in
  My claims, Admin claim review and Admin handovers. Complete admin review context (full report and
  actual photos, reporter/claimant profiles, private submission, evidence previews, declaration,
  matching, custody/availability history and decision checks) supports a reasoned decision, atomic
  reservation on approval, and private evidence upload/download (PNG/JPEG/PDF, ≤ 5 MiB, max 5 per
  claim, `no-store` downloads) for claimants and authorized staff/admin.
- **Safekeeping and custody:** append-only custody events (`REPORTED`, `DEPOSITED`, `TRANSFERRED`,
  `RELEASED`, `COLLECTED`, aligned with the DB CHECK; the manual endpoint accepts `DEPOSITED` or
  `TRANSFERRED` and rejects lifecycle values with `400 INVALID_CUSTODY_EVENT_TYPE`) that record the
  previous arrangement/location/custodian as well as the new state, timestamp, recording
  administrator and notes; arrangement requirements, storage location and custodian validation;
  transfers remain possible while a claim is pending or approved (until the item is returned)
  without editing the report or invalidating the claim/handover. Availability stays `AWAITING_STORAGE`
  /`AVAILABLE`/`RESERVED_FOR_COLLECTION`/`RETURNED` with automatic claim/handover transitions, and
  the guided custody panel explains current custody, history, availability meaning, automatic
  transitions, why manual changes are unavailable, and how availability differs from custody.
  Admin-configurable valuable-item guidance is at `GET/PUT /api/v1/admin/safekeeping/settings`.
- **Handovers:** schedule collection for an approved claim, cancel with reason (reservation kept),
  complete with independent confirmation (sets item `RETURNED`, appends a `COLLECTED` custody
  event with previous state, custody/state history); claimant-facing collection details and admin
  handover drawer showing report/photos, signed declaration and live custody panel.
- **Notifications and live stream:** persisted, per-recipient-deduplicated in-app inbox; after-commit
  STOMP push over `/api/v1/ws` to `/user/queue/notifications` with REST polling fallback; deep links
  from each notification to the related report, claim, or match. New-claim review notifications go
  to every active `STAFF` and `ADMIN` account; report-lifecycle notifications include
  `REPORT_EXPIRING` and `REPORT_ARCHIVED`.
- **Analytics and audit:** admin overview, reports by category/location/status, claims by status,
  handovers by outcome, continuous daily activity series, recovery rate and average recovery days;
  filterable, paginated audit timeline.
- **Accounts, affiliation, and staff:** university ID/department/affiliation type with private
  verification state; account search, verification, staff grant/revoke, suspend/reactivate (last
  active admin protected); STAFF role changes and suspension/reactivation bump
  `users.auth_version`, immediately invalidating existing JWTs; one-time first-administrator
  bootstrap.
- **Reference data:** admin CRUD for categories, campus locations (with verification status/notes),
  and storage locations; soft deactivation preserves historical references; every create/update/
  deactivate is audited with the acting administrator.
- **Security:** HttpOnly `LF_ACCESS` JWT cookie (HS256, 15-minute default TTL, `Path=/api/v1`,
  `SameSite=Strict`, `Secure` when `COOKIE_SECURE=true`), token revocation on logout, JWT `ver`
  (= `users.auth_version`) plus active-account validation on every request (stale cookies are
  cleared on `401` and public auth entry points ignore stale tokens), BCrypt cost 12,
  `USER`/`STAFF`/`ADMIN` role separation, single allowed CORS origin, double-submit CSRF (`XSRF-TOKEN`
  cookie + `X-XSRF-TOKEN` header) enforced for browser mutations by `CsrfFilter` plus
  `CookieCsrfGuardFilter` (explicit `Authorization: Bearer` requests exempt), safe error envelopes,
  upload limits and content validation, and `no-store` private evidence.

## Tech stack

- **Frontend:** Vue 3 (`^3.5.47`) + TypeScript (`~6.0.3`) + Vite 8, Pinia, Vue Router, Axios 1.22
  (`withXSRFToken: true`), Chart.js 4, `@stomp/stompjs` 7, `@lucide/vue`; 22 views and 24 routes;
  Vitest 5.1.2 + `@vue/test-utils` 2.6 + jsdom 31 for tests. The SPA is **single-origin only**:
  there is no `VITE_API_BASE_URL`; it always calls `/api` on its own origin (Vite dev proxy in
  development, the bundled static files/reverse proxy in production).
- **Backend:** Spring Boot 4.2, Java 21, Maven, Spring Web MVC, Spring Security (OAuth2 resource
  server/JWT), Spring WebSocket/STOMP, Spring JDBC (`JdbcTemplate` — no JPA, no MyBatis), Flyway
  with bundled migrations, MySQL Connector/J, TwelveMonkeys ImageIO WebP (BSD-3-Clause) for WebP
  decoding, HikariCP.
- **Database:** MySQL 8.4-compatible (InnoDB, `utf8mb4`; Compose bundle MySQL 8.4, Railway MySQL
  9.7), Flyway V1–V17; 33 application tables, 59 foreign keys, 119 indexes, 21 unique constraints,
  33 CHECK constraints.
- **Storage:** MySQL stores metadata only; report photos and private claim evidence live on the
  private filesystem (`REPORT_IMAGE_DIRECTORY`, `CLAIM_EVIDENCE_DIRECTORY`; persistent volumes in
  production).

## Repository layout

```text
frontend/                 Vue 3 + TypeScript SPA (src/, tests in src/test/, README.md)
backend/                  Spring Boot API (src/main/java/..., src/test/..., pom.xml)
database/
  migrations/             Flyway SQL migrations V1–V17; database source of truth
  schema.sql              Generated DDL snapshot from all DDL migrations
  seed.sql                Generated reference-data snapshot (V2)
  sync_snapshots.py       Regenerates schema.sql and seed.sql
  demo_seed.sql           Opt-in, idempotent sample data (never production)
  test_migrations.py      24 database design/contract checks
docs/
  api/API_REFERENCE.md    REST contracts: all 97 /api/v1 routes, 7 factors, errors, CSRF
  DEPLOYMENT.md           Production deployment guide (Railway reference + local verification + HTTPS/Caddy + PaaS)
  THIRD_PARTY_NOTICES.md  Third-party software, fonts, photos, AI-assistance disclosure
  DEMO_DATA.md            Sample accounts, loading, reset, and safety notes
  PHOTO_CREDITS.md        Unsplash/Pexels photography and font credits
  PROJECT_TRACKER.md      Course tracker and design decisions
  SRS/                    Software Requirements Specification
  system-design/          DFD/database proposal and design report
  design/                 Frontend redesign report
  testing/                Test report, reliability QA notes, testing/e2e/ (script + 72/72 report),
                          testing/railway/ (cloud verification script + JSON results),
                          testing/evidence/railway-cloud-verification.md (cloud evidence report),
                          screenshots/ (before/after) and screenshots/final-2026-12-21/ (21 PNGs)
  presentation/           Deck, builder script, outline/demo script
Dockerfile                Single production image: SPA + API + bundled migrations
.dockerignore             Keeps secrets, build output, docs, tests, and uploads out of the image
compose.yaml              Local MySQL, migration, test (test-db-init + backend-test), demo, backend
compose.prod.yaml         Production-style stack (project found-desk-prod: mysql, app, optional caddy)
deploy/Caddyfile          Automatic HTTPS reverse proxy for APP_DOMAIN → app:8080
.env.example              Local development placeholders (no working credentials)
.env.production.example   Production placeholders and required settings
```

## Quick start for local development

### Prerequisites

- **Docker Desktop** (or Docker Engine) with **Compose** and a running engine.
- **PowerShell** or a POSIX shell for the commands below.
- **Node.js 20.19+ (or 22.12+) with npm** for the frontend.
- **Python 3** for the database checks.
- Optional: host **Java 21 + Maven** if you want to run backend tests without the Maven container.

### 1. Configure `.env`

Copy `.env.example` to `.env` and replace every placeholder. Generate three distinct secrets:

```powershell
# PowerShell
$b = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
[Convert]::ToBase64String($b)          # use for JWT_SECRET

$c = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($c)
[Convert]::ToBase64String($c)          # use separately for MYSQL_PASSWORD, MYSQL_ROOT_PASSWORD, BOOTSTRAP_ADMIN_SECRET
```

```bash
# OpenSSL
openssl rand -base64 32   # JWT_SECRET
openssl rand -base64 48   # MYSQL_PASSWORD / MYSQL_ROOT_PASSWORD / BOOTSTRAP_ADMIN_SECRET
```

`JWT_SECRET` **must** be standard Base64 that decodes to at least 32 random bytes
(`JWT_SECRET=replace-with-base64-of-at-least-32-random-bytes` is a documented placeholder, not a
working value). Set `MYSQL_PASSWORD` and `DB_PASSWORD` to the same local-only password (the MySQL
container and the API must agree), `MYSQL_ROOT_PASSWORD` to a different one, and
`BOOTSTRAP_ADMIN_SECRET` to a separate long random secret. Never commit `.env`.

### 2. Start MySQL and apply migrations

```powershell
docker compose up -d mysql
docker compose ps
docker compose --profile migration run --rm migrate
```

The `migrate` profile runs Flyway (`flyway/flyway:11`) against `database/migrations`; re-running it
validates history and applies pending migrations. MySQL is published on `MYSQL_PORT` (default
`3307`).

### 3. Run backend tests

```powershell
docker compose --profile test run --rm backend-test
```

- Compose starts a `test-db-init` service first (profile `test`) that drops and recreates
  `lost_found_test` (`CREATE DATABASE ...; GRANT ALL PRIVILEGES ON lost_found_test.* TO
  '<MYSQL_USER>'@'%'; FLUSH PRIVILEGES;`) against the MySQL service. Every Compose test run therefore
  starts from a clean test database, even if an earlier test run was interrupted.
- `backend-test` runs `mvn --batch-mode test` with
  `DB_URL=jdbc:mysql://mysql:3306/lost_found_test?...` and test-only storage directories
  `target/test-report-images` and `target/test-private-evidence`.
- **Never point the dev/test stack at the live `lost_found` database.** The suite uses the isolated
  `lost_found_test` database because demo rows can otherwise pollute test counts.

**Local Maven alternative** (Java 21 + Maven installed on the host). Create the test database once
through the running MySQL container, then run `mvn test` with the test environment:

```powershell
docker compose exec mysql mysql -uroot -p -e "DROP DATABASE IF EXISTS lost_found_test; CREATE DATABASE lost_found_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; GRANT ALL PRIVILEGES ON lost_found_test.* TO 'lost_found_app'@'%'; FLUSH PRIVILEGES;"

cd backend
$env:DB_URL = 'jdbc:mysql://localhost:3307/lost_found_test?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&sslMode=DISABLED'
$env:DB_USERNAME = 'lost_found_app'
$env:DB_PASSWORD = '<your MYSQL_PASSWORD>'
$env:JWT_SECRET = '<your Base64 JWT_SECRET>'
$env:BOOTSTRAP_ADMIN_SECRET = '<your BOOTSTRAP_ADMIN_SECRET>'
$env:REPORT_IMAGE_DIRECTORY = 'target/test-report-images'
$env:CLAIM_EVIDENCE_DIRECTORY = 'target/test-private-evidence'
mvn test
```

### 4. Run the database checks

```powershell
python -m unittest database.test_migrations
```

Runs 24 checks over `database/migrations`, `schema.sql`, and `seed.sql` (no Docker needed). See
[`database/README.md`](database/README.md).

### 5. Start the backend API

```powershell
docker compose --profile app up -d backend
docker compose logs -f backend
```

The API listens on `http://localhost:8080`, bound to `127.0.0.1` (loopback) only. `GET /healthz`
returns `{"status":"UP"}`. If `API_PORT` in `.env` is changed, also update the Vite dev proxy
target in `frontend/vite.config.ts` (`http://localhost:8080`).

### 6. Optional sample data (never production)

```powershell
docker compose --profile demo run --rm demo-seed
```

Applies migrations first, then idempotently replaces only the reserved sample rows
(accounts `@demo.lostfound.test`, password `DemoPass!2026`). See
[`docs/DEMO_DATA.md`](docs/DEMO_DATA.md) for accounts, reset commands, and safety notes. Never load
this seed into production.

### 7. Start the frontend

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173` (use `localhost`, not `127.0.0.1`, so the browser origin matches the
default `FRONTEND_ORIGIN=http://localhost:5173`). The Vite dev server proxies `/api` (including
WebSocket upgrades) to `http://localhost:8080`.

### Useful commands

| Task | Command |
|---|---|
| Frontend dev server | `npm run dev` (in `frontend/`) |
| Type-check | `npm run typecheck` |
| Frontend tests | `npm test` (or `npm run test:watch`) |
| Production build | `npm run build` (`vue-tsc --noEmit && vite build` → `frontend/dist/`) |
| Preview production build | `npm run preview` |
| Stop local services (keep data) | `docker compose down` (never `-v` unless you intend to delete the local DB) |

Never commit `.env`, `.env.production`, database dumps with real data, credentials, uploads, or
private claim evidence. The local Compose JDBC URLs use `sslMode=DISABLED` only for the isolated
development container network; production must configure TLS verification for any database that is
not on a private trusted network.

## Testing and latest verified results (23 December 2026)

| Suite | Command | Result |
|---|---|---|
| Backend | `docker compose --profile test run --rm backend-test` (fresh MySQL 8.4 test database recreated by `test-db-init`; Java 21 / Maven 3.9.12 container) | **127 tests, 0 failures/errors/skipped** - 84 integration across 16 `@SpringBootTest` classes + 43 unit across 5 classes (BUILD SUCCESS, 6m54s) |
| Database checks | `python -m unittest database.test_migrations` | **24/24 pass**; 7 orphan-FK probes rejected with MySQL 1452 |
| Frontend tests | `cd frontend; npm test` | **56 pass in 12 files** (Vitest 5.1.2) |
| Frontend type-check | `cd frontend; npm run typecheck` | Pass (`vue-tsc --noEmit`) |
| Frontend build | `cd frontend; npm run build` | Pass |
| API-level E2E | `docs/testing/e2e/live_e2e.py` (through Vite proxy against isolated freshly migrated + sample-seeded DB) | **72/72 pass** on the previous run (21 Dec); script updated for the claimant declaration fields, not re-run against the live development database |
| Browser screenshots | — | 21 fresh Chromium screenshots in `docs/testing/screenshots/final-2026-12-21/` |
| Production bundle | see [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md) | Image build and local single-origin smoke checks passed; deployed on Railway with restart persistence verified |
| Railway cloud verification (public HTTPS) | `docs/testing/railway/railway_cloud_verify.py` against https://app-production-5fd7a090.up.railway.app | **105/105 main + 14/14 after restart** (22 Dec 2026); real-browser login/CSRF, live `wss://` WebSocket notifications, public item photo, `/admin/analytics` and `/admin/claims` checks passed |

Backend integration classes (16): `AdminInsightsIntegrationTest` 3, `AdminAccountIntegrationTest` 2,
`ApiErrorContractIntegrationTest` 2, `AuthIntegrationTest` 9, `ClaimAndSafekeepingIntegrationTest` 5, `DatabaseFoundationTest` 9,
`DemoSeedIntegrationTest` 1, `ReviewDeclarationAndCustodyIntegrationTest` 4, `HandoverIntegrationTest` 5, `MatchingIntegrationTest` 17,
`ModerationWorkflowIntegrationTest` 2, `NotificationIntegrationTest` 5,
`NotificationWebSocketIntegrationTest` 3, `OpenApiDocumentationIntegrationTest` 2, `ReportIntegrationTest` 12,
`SpaServingIntegrationTest` 3. The integration total is 84 tests across 16 classes.
Unit classes (5): `UserAccountServiceTest` 6, `ImageFeatureExtractorTest` 11,
`ImageFeatureServiceTest` 5, `MatchingRecomputeSchedulerTest` 4, `RuleBasedMatchScorerTest` 17.

The full details — environment, per-class counts, functional cases, bug log and evidence index —
are in [`docs/testing/TEST_REPORT.md`](docs/testing/TEST_REPORT.md) (v1.6, 22 December 2026).

## Environment variables

`.env.example` (local development) and `.env.production.example` (deployment) document placeholders.

| Variable | Default / example | Used by | Purpose |
|---|---|---|---|
| `MYSQL_DATABASE` | `lost_found` | MySQL, migrate, app | Application database name. |
| `MYSQL_USER` | `lost_found_app` | MySQL, migrate, app | Application DB user. |
| `MYSQL_PASSWORD` | — (required) | MySQL, migrate, app, test | Application DB password. |
| `MYSQL_ROOT_PASSWORD` | — (required) | MySQL, `test-db-init` | MySQL root password (different from the app password). |
| `MYSQL_PORT` | `3307` | Local Compose only | Host port for MySQL. |
| `API_PORT` | `8080` | Local Compose backend | Loopback host port for the local API; if changed, update `frontend/vite.config.ts` proxy target. |
| `DB_URL` | `jdbc:mysql://localhost:3307/lost_found?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&sslMode=DISABLED` | Backend | JDBC URL. Test profile overrides it to `mysql:3306/lost_found_test`; production Compose uses `mysql:3306/lost_found`. |
| `DB_USERNAME`, `DB_PASSWORD` | `lost_found_app`, app password | Backend | JDBC credentials. |
| `JWT_SECRET` | Base64 of ≥ 32 random bytes | Backend | HS256 signing key; startup fails if invalid. |
| `JWT_ISSUER` | `https://lost-found.local` | Backend | JWT issuer validation. |
| `JWT_ACCESS_TTL` | `PT15M` | Backend | Access-token/cookie lifetime. |
| `BOOTSTRAP_ADMIN_SECRET` | long random secret | Backend | One-time `X-Admin-Bootstrap-Secret` for `POST /api/v1/admin/bootstrap`; blank disables bootstrap. Clear after use in production. |
| `COOKIE_SECURE` | `false` local, `true` production | Backend | Adds `Secure` to auth and CSRF cookies. |
| `COOKIE_SAME_SITE` | `Strict` | Backend | `SameSite` attribute for auth and CSRF cookies. |
| `CLAIM_EVIDENCE_DIRECTORY` | `./private-evidence` (`/data/private-evidence` in image) | Backend | Private claim evidence storage. |
| `REPORT_IMAGE_DIRECTORY` | `./report-images` (`/data/report-images` in image) | Backend | Uploaded report photo storage. |
| `FRONTEND_ORIGIN` | `http://localhost:5173` local, `https://your-public-host.example` prod | Backend | Single allowed CORS/browser origin; must match the origin users open. |
| `APP_DOMAIN` | `your-public-host.example` | `compose.prod.yaml` Caddy profile | Public hostname for automatic HTTPS. |
| `APP_PORT` | `8080` | `compose.prod.yaml` | Loopback host port for the production app container. |
| `JAVA_OPTS` | `-Xms128m -Xmx512m` | Production image | JVM options. |
| `PORT` | `8080` fallback | Container platforms | Honoured by the production entrypoint (`-Dserver.port=${PORT:-8080}`). |

## Initial administrator provisioning

There are **no default administrator credentials**. For the first setup (local or production):

1. Set a unique `BOOTSTRAP_ADMIN_SECRET` in `.env`/`.env.production` or the deployment secret
   manager. Never commit or log it.
2. Call `GET /api/v1/auth/csrf` with a cookie jar and keep the `XSRF-TOKEN` cookie.
3. Send `POST /api/v1/admin/bootstrap` with the cookie, a matching `X-XSRF-TOKEN` header, the
   `X-Admin-Bootstrap-Secret` header, and JSON `{ "email", "displayName", "password" }` (password
   12–72 characters).
4. The server stores only the BCrypt hash, grants `USER` and `ADMIN` roles, audits
   `ADMIN_BOOTSTRAPPED`, and closes bootstrap state in one transaction; a second attempt returns
   `409 ADMIN_ALREADY_PROVISIONED`.
5. Production: remove `BOOTSTRAP_ADMIN_SECRET` from the environment and restart the app. See
   [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md) section 6 for a ready-to-run `curl` example.

The secret and chosen password are operator-provided for each installation. The separate opt-in
`demo` profile is the only place with published accounts, and those are sample accounts
for local use only.

## API overview

Full request/response details, error codes, CSRF/cookie/provenance/matching rules, and examples
are in [`docs/api/API_REFERENCE.md`](docs/api/API_REFERENCE.md). The API has **97 REST endpoint
mappings under `/api/v1` across 20 controllers**, plus the infrastructure routes `GET /healthz`
(returns `{"status":"UP"}`) and SPA shell forwarding in `SpaForwardController` for `GET /`, `/login`,
`/register`, `/items/{id}`, `/reports/new`, `/reports/{id}/edit`, `/me`, `/me/{section}`, `/admin`,
`/admin/{section}` (all `permitAll`; `/api/**` rules unchanged).

**Live interactive API documentation (Swagger UI):** start the backend and open
`http://localhost:8080/swagger-ui/index.html` - a generated Swagger UI page (OpenAPI 3.1) listing
every operation with request/response schemas and a **Try it out** button. The raw document is at
`http://localhost:8080/v3/api-docs` (JSON) and `http://localhost:8080/v3/api-docs.yaml` (YAML). It
is generated from the real controller mappings and records (97 operations across 79 paths;
`/healthz` and the SPA shell are hidden). Swagger UI and the OpenAPI document are public `GET`
routes; the API itself keeps its normal authentication and CSRF rules. In a hardened production
deployment they can be switched off with `SPRINGDOC_API_DOCS_ENABLED=false` and
`SPRINGDOC_SWAGGER_UI_ENABLED=false`.

Swagger UI's request interceptor copies the `XSRF-TOKEN` cookie into the `X-XSRF-TOKEN` header,
so **Try it out** works for signed-in calls as well. To check protected endpoints from the page:

1. `GET /api/v1/auth/csrf` -> **Try it out** -> **Execute** (sets the `XSRF-TOKEN` cookie).
2. `POST /api/v1/auth/login` -> **Try it out** -> body `{"email":"demo.admin@demo.lostfound.test","password":"DemoPass!2026"}` -> **Execute** (sets the HttpOnly `LF_ACCESS` cookie).
3. `GET /api/v1/users/me` -> **Execute** -> returns the signed-in profile (200).
4. `POST /api/v1/auth/logout` -> **Execute**, then `GET /api/v1/users/me` again -> 401.

Public GET endpoints such as `/api/v1/items` or `/api/v1/categories` can be executed without login.

Conventions:

- Auth: browser `LF_ACCESS` HttpOnly cookie (`Path=/api/v1`, `SameSite=Strict`, `Secure` when
  `COOKIE_SECURE=true`, default 15-minute TTL) or `Authorization: Bearer <jwt>` for non-browser
  clients. Logout revokes the token (`revoked_tokens`); suspension/reactivation and STAFF role
  changes bump `users.auth_version`, so the `ver` claim in every JWT no longer matches and the token
  is rejected immediately (`401` clears the stale cookie). Roles: `USER`, `STAFF`, `ADMIN`.
- CSRF: double-submit cookie `XSRF-TOKEN` + header `X-XSRF-TOKEN`, enforced by Spring Security
  `CsrfFilter` plus `CookieCsrfGuardFilter`. Unsafe requests without an `Authorization` header must
  send a header matching the `XSRF-TOKEN` cookie or receive `403` JSON; explicit Bearer requests are
  exempt. The cookie can rotate after authenticated responses, so browser clients read the current
  cookie for each mutation (the SPA/Axios does this automatically). Call `GET /api/v1/auth/csrf`
  first.
- Errors: `{ "timestamp", "status", "code", "message" }`; common statuses `400` validation, `401`
  unauthenticated, `403` forbidden/CSRF, `404` not found, `409` conflict, `413` upload too large.
- Pagination: zero-based `page`, `size` 1–50 (default 20); response
  `{ content, page, size, totalItems, totalPages }`.
- Public routes: `GET /auth/csrf`, `POST /auth/register`, `POST /auth/login`,
  `POST /admin/bootstrap` (secret header + CSRF), `GET /categories`, `GET /locations`,
  `GET /storage-arrangements`, `GET /storage-locations`, `GET /items`, `GET /items/{reportId}`, and
  `GET /items/{reportId}/images/{imageId}` (public for published reports).
- Operational `/api/v1/admin/**` workflow routes: `STAFF` or `ADMIN`. Account management, reference
  data, analytics, audit logs, matching settings, and safekeeping guidance settings: `ADMIN`.
  `GET /api/v1/admin/me` is the profile/role check for `STAFF` or `ADMIN`. Other `/api/v1/**`
  routes require authentication.

### Authentication and account routes (8)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/auth/csrf` | Establish/refresh the `XSRF-TOKEN` cookie (204). |
| `POST` | `/api/v1/auth/register` | Validate details, hash password (BCrypt), store optional private affiliation, assign `USER`. |
| `POST` | `/api/v1/auth/login` | Verify credentials and set the HttpOnly `LF_ACCESS` JWT cookie. |
| `POST` | `/api/v1/auth/logout` | Revoke the JWT identifier and clear the cookie. |
| `GET` | `/api/v1/users/me` | Authenticated safe profile, private affiliation fields, verification state, roles. |
| `PUT` | `/api/v1/users/me` | Update display name and affiliation; changing ID or affiliation type resets verification. |
| `GET` | `/api/v1/admin/me` | `STAFF`/`ADMIN` profile/role check. |
| `POST` | `/api/v1/admin/bootstrap` | One-time first administrator using `X-Admin-Bootstrap-Secret` (password 12–72). |

### Public reference data (4)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/categories` | Active categories (`categoryId`, `code`, `displayName`). |
| `GET` | `/api/v1/locations` | Active campus locations. |
| `GET` | `/api/v1/storage-arrangements` | Active safekeeping arrangements and requirements. |
| `GET` | `/api/v1/storage-locations` | Active storage locations. |

### Public items, reports, moderation, and report photos (17)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/items` | Public search: `kind`, `keyword`, `categoryId`, `locationId`, `location`, `from`, `to`, `page`, `size`, `sort`, `direction`. |
| `GET` | `/api/v1/items/{reportId}` | Published report detail with images, `imageOrigin`, `defaultImageKey`; no private fields. |
| `GET` | `/api/v1/items/{reportId}/images/{imageId}` | Image for a published report, or for its owner/`STAFF`/`ADMIN` when unpublished. |
| `GET` | `/api/v1/reports/mine` | Signed-in user's reports (`kind`, `status`, pagination). |
| `POST` | `/api/v1/reports/lost` | Create a lost report with separate private identifiers. |
| `POST` | `/api/v1/reports/found` | Create a found report with arrangement, optional storage location, valuable flag. |
| `GET` | `/api/v1/reports/{reportId}` | Owner's report including private details, image metadata, `imageOrigin`, `defaultImageKey`. |
| `PUT` | `/api/v1/reports/{reportId}` | Edit an eligible own report; active claims/handover/recovery lock restricted edits. |
| `DELETE` | `/api/v1/reports/{reportId}` | Soft-withdraw an eligible own report, preserving history. |
| `POST` | `/api/v1/reports/{reportId}/recovery` | Mark an own lost item recovered and write recovery history. |
| `POST` | `/api/v1/reports/{reportId}/images` | Upload one PNG/JPEG/WebP photo (`multipart/form-data` part `file`, optional `altText`; ≤ 5 MiB; max 5, row-locked). |
| `GET` | `/api/v1/reports/{reportId}/images/{imageId}` | Owner/`STAFF`/`ADMIN` fetch of a stored photo; inline, `nosniff`, cache policy. |
| `PUT` | `/api/v1/reports/{reportId}/images/{imageId}` | Replace an owned report photo (same validation; image ID kept; old file removed after commit). |
| `DELETE` | `/api/v1/reports/{reportId}/images/{imageId}` | Remove an owned report photo while the report remains editable. |
| `GET` | `/api/v1/admin/reports` | `STAFF`/`ADMIN` moderation queue (`kind`, `status` default `SUBMITTED`, pagination). |
| `GET` | `/api/v1/admin/reports/{reportId}` | `STAFF`/`ADMIN` moderation detail including private identifiers. |
| `GET` | `/api/v1/admin/reports/{reportId}/review-context` | `STAFF`/`ADMIN` full review context: report, photos, reporter, history, claims, matches, safekeeping and publish checks/blockers. |
| `PATCH` | `/api/v1/admin/reports/{reportId}/moderation` | `STAFF`/`ADMIN` apply an allowed moderation transition; rejection requires a reason; audited, notified, triggers matching. |

Public item responses never include private identifiers, reporter university identity, or claim
evidence. Public search returns non-expired published reports only, hides recovered lost reports,
and matches keyword word forms (e.g. `handwriting` finds `handwritten`) using public fields only.
Images are limited to five per report, 5 MiB each, validated by content. Default placeholder
illustrations (`imageOrigin` `DEFAULT`/`NONE`, `defaultImageKey`) are derived, never stored, and
excluded from matching; `ReportImageResponse` carries `imageOrigin`.

### Claims and private evidence (11)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/claims/declaration` | Current versioned claimant declaration (title, paragraphs, text). |
| `POST` | `/api/v1/claims` | Submit private ownership details, accepted declaration and typed full-name signature for a published, available found item (not own report). |
| `GET` | `/api/v1/claims` | List the signed-in user's claims (`status`, pagination). |
| `GET` | `/api/v1/claims/{claimId}` | Read own claim, status history, responses, evidence metadata; foreign → 404. |
| `POST` | `/api/v1/claims/{claimId}/cancel` | Cancel an eligible own claim (`PENDING`/`ADDITIONAL_INFO_REQUESTED`). |
| `POST` | `/api/v1/claims/{claimId}/responses` | Append a response to an information request; returns claim to `PENDING`. |
| `POST` | `/api/v1/claims/{claimId}/evidence` | Upload one PNG/JPEG/PDF evidence file (`multipart/form-data` part `file`; ≤ 5 MiB; max 5). |
| `GET` | `/api/v1/claims/{claimId}/evidence/{evidenceId}` | Download own private evidence (`no-store`, attachment). |
| `GET` | `/api/v1/admin/claims` | `STAFF`/`ADMIN` list/filter claims (`status`, pagination). |
| `GET` | `/api/v1/admin/claims/{claimId}` | `STAFF`/`ADMIN` claim and private information for review (including declaration). |
| `GET` | `/api/v1/admin/claims/{claimId}/context` | `STAFF`/`ADMIN` complete claim context: declaration, report/photos, claimant/reporter, custody, matches, other claims, decision checks. |
| `PATCH` | `/api/v1/admin/claims/{claimId}/status` | `STAFF`/`ADMIN` apply a validated review transition; reason required for info request/approval/rejection; approval reserves the item. |
| `GET` | `/api/v1/admin/claims/{claimId}/evidence/{evidenceId}` | `STAFF`/`ADMIN` download private evidence (`no-store`, attachment). |

An active claim is `PENDING`, `UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, or `APPROVED`; MySQL
enforces one active claim per user/item; rejected/cancelled claims may be resubmitted. Evidence
bytes live under the ignored private-evidence directory, never MySQL or a public URL; only opaque
key + metadata are stored. Claimants/administrators download with `no-store`.

### Matching (9)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/matches` | List current `rules-v3` suggestions involving the signed-in user's reports (`strength`, pagination). |
| `GET` | `/api/v1/matches/{suggestionId}` | Read an own-report match with its seven factor explanations. |
| `POST` | `/api/v1/matches/{suggestionId}/dismiss` | Hide one suggestion for this user only. |
| `GET` | `/api/v1/admin/matches` | `STAFF`/`ADMIN` paginated review queue (`reviewStatus`, `strength`). |
| `GET` | `/api/v1/admin/matches/{suggestionId}` | `STAFF`/`ADMIN` public-data snapshot, factors, review history. |
| `PATCH` | `/api/v1/admin/matches/{suggestionId}/review` | `STAFF`/`ADMIN` confirm or dismiss a pending current match with a required reason. |
| `GET` | `/api/v1/admin/matching/settings` | `ADMIN` read `minimumScore`, `strongScore`, `weights` (7 factors), `algorithmVersion` (`rules-v3`). |
| `PUT` | `/api/v1/admin/matching/settings` | `ADMIN` update thresholds only (`strongScore > minimumScore`); reconciles immediately. Weights are read-only through the API/UI; operator-side weight changes are detected during reconciliation and produce fresh snapshots. |
| `POST` | `/api/v1/admin/matching/settings/reconcile` | `ADMIN` recompute current snapshots for all eligible reports; returns `{reportsRecomputed, algorithmVersion}`. |

Factor response fields: `factorCode`, `displayName`, `contributionPoints`, `explanationCode`,
`explanation`. Default weights: `IMAGE` 30, `CATEGORY` 15, `NAME` 15, `DESCRIPTION` 15,
`CHARACTERISTICS` 15, `DATE` 5, `LOCATION` 5; thresholds 45/75. Duplicate uploads (same file on both
reports) are capped at 0.50 similarity (`IMAGE_DUPLICATE_UPLOAD`). `DEFAULT` placeholders never
contribute; when a side has no usable upload the factor records `IMAGE_NOT_PROVIDED` (0 points) and
the image weight is redistributed. After-commit recomputation is asynchronous with retries and
periodic repair; only suggestions at or above `minimumScore` are persisted and notified; stale or
ineligible rows are skipped when listing. A match or confirmation never approves a claim, reserves
an item, or records a return.

### Safekeeping and guidance settings (5)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/found-reports/{reportId}/safekeeping` | `STAFF`/`ADMIN` current custody, previous-to-new custody history, availability history and active-claim flag. |
| `POST` | `/api/v1/admin/found-reports/{reportId}/safekeeping/events` | `STAFF`/`ADMIN` append a validated deposit/transfer with previous state, new arrangement/location/custodian, recorder, time and notes; allowed during active claims (transfers only when reserved). |
| `PATCH` | `/api/v1/admin/found-reports/{reportId}/safekeeping/availability` | `STAFF`/`ADMIN` move `AWAITING_STORAGE`↔`AVAILABLE` with a reason; active claims block. |
| `GET` | `/api/v1/admin/safekeeping/settings` | `ADMIN` read valuable-item guidance and contact instructions. |
| `PUT` | `/api/v1/admin/safekeeping/settings` | `ADMIN` replace guidance/contact (`valuableGuidance`, `contactInstructions`, both required, ≤ 1,000 chars); audited as `SAFEKEEPING_SETTINGS_UPDATED`. |

Custody updates are append-only; current custody is the latest event. Only claim approval sets
`RESERVED_FOR_COLLECTION`; only completed handover sets `RETURNED`. Guidance settings are
configurable guidance text; review it before relying on it for official university procedures.

### Handovers (7)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/handovers/mine` | List handovers for the authenticated claimant (`outcome`, pagination). |
| `GET` | `/api/v1/handovers/{handoverId}` | Read a handover only when it belongs to the authenticated claimant. |
| `POST` | `/api/v1/admin/handovers` | `STAFF`/`ADMIN` schedule collection for an approved claim (future `scheduledAt`). |
| `GET` | `/api/v1/admin/handovers` | `STAFF`/`ADMIN` paginated/filterable handover history. |
| `GET` | `/api/v1/admin/handovers/{handoverId}` | `STAFF`/`ADMIN` handover details and status history. |
| `PATCH` | `/api/v1/admin/handovers/{handoverId}/cancel` | `STAFF`/`ADMIN` cancel a scheduled attempt with a reason; reservation kept. |
| `PATCH` | `/api/v1/admin/handovers/{handoverId}/complete` | `STAFF`/`ADMIN` (not claimant/report owner) confirm collection; sets item `RETURNED`, appends custody/state history, notifies claimant. |

### Notifications (5)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/notifications` | Paginated inbox, newest first; optional `unreadOnly=true`. |
| `GET` | `/api/v1/notifications/unread-count` | Count unread notifications for the signed-in user. |
| `GET` | `/api/v1/notifications/{notificationId}` | Read one notification owned by the signed-in user. |
| `PATCH` | `/api/v1/notifications/{notificationId}/read` | Mark one owned notification read; idempotent. |
| `POST` | `/api/v1/notifications/read-all` | Mark all unread notifications read; returns the number updated. |

Notifications are written in the same transaction as the workflow event, deduplicated per
recipient by `dedupe_key`, and use public facts only. The authenticated STOMP endpoint
`/api/v1/ws` pushes the persisted notification to `/user/queue/notifications` after commit
(cookie or Bearer handshake); the REST inbox remains authoritative.

### Account administration (5, `ADMIN`)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/accounts` | Paginated search by name/email/university ID (`q`), role, status, affiliation. |
| `GET` | `/api/v1/admin/accounts/{userId}` | Read one account with private affiliation and verification details. |
| `PATCH` | `/api/v1/admin/accounts/{userId}/staff` | Grant or revoke the `STAFF` role. |
| `PATCH` | `/api/v1/admin/accounts/{userId}/status` | Suspend or reactivate with a required reason; self-suspension and the last active administrator are rejected. |
| `PATCH` | `/api/v1/admin/accounts/{userId}/verification` | Mark affiliation `UNVERIFIED`, `PENDING`, `VERIFIED`, or `REJECTED` with an optional note. |

Every account change writes an audit record. Staff receive operational workflow routes; accounts,
reference data, matching settings, analytics, audit logs, and safekeeping guidance settings remain
administrator-only.

### Analytics and audit (8, `ADMIN`)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/analytics/overview` | Users, published reports, claims, handovers, item-state totals, recovered lost reports, recovery rate, average recovery days. |
| `GET` | `/api/v1/admin/analytics/reports-by-category` | Published lost/found counts by category. |
| `GET` | `/api/v1/admin/analytics/reports-by-location` | Published report counts by configured campus location. |
| `GET` | `/api/v1/admin/analytics/reports-by-status` | Report counts by publication status. |
| `GET` | `/api/v1/admin/analytics/claims-by-status` | Claim counts by status. |
| `GET` | `/api/v1/admin/analytics/handovers-by-outcome` | Handover counts by outcome. |
| `GET` | `/api/v1/admin/analytics/activity` | Daily report/claim/handover/match activity for `days` 7–90 (default 30); missing UTC dates zero-filled. |
| `GET` | `/api/v1/admin/audit-logs` | Paginated audit timeline filtered by action, resource, actor, and inclusive ISO dates. |

### Reference-data administration (15, `ADMIN`; CSRF on writes)

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/categories` | List active and inactive categories. |
| `GET` | `/api/v1/admin/categories/{id}` | Read a category. |
| `POST` | `/api/v1/admin/categories` | Create a category. |
| `PUT` | `/api/v1/admin/categories/{id}` | Update a category and its active state. |
| `DELETE` | `/api/v1/admin/categories/{id}` | Deactivate a category. |
| `GET` | `/api/v1/admin/locations` | List active and inactive campus locations. |
| `GET` | `/api/v1/admin/locations/{id}` | Read a campus location. |
| `POST` | `/api/v1/admin/locations` | Create a campus location (verification status, notes). |
| `PUT` | `/api/v1/admin/locations/{id}` | Update a campus location and active state. |
| `DELETE` | `/api/v1/admin/locations/{id}` | Deactivate a campus location. |
| `GET` | `/api/v1/admin/storage-locations` | List active and inactive storage locations. |
| `GET` | `/api/v1/admin/storage-locations/{id}` | Read a storage location. |
| `POST` | `/api/v1/admin/storage-locations` | Create a storage location linked to an optional campus location. |
| `PUT` | `/api/v1/admin/storage-locations/{id}` | Update a storage location and active state. |
| `DELETE` | `/api/v1/admin/storage-locations/{id}` | Deactivate a storage location while preserving custody references. |

Locations carry `verificationStatus` (`VERIFIED`, `UNVERIFIED`, `PENDING`) and notes. V9 seeds ten
generic campus areas marked `UNVERIFIED`; confirm or rename them for the university's actual campus
before relying on them for official guidance.

### Infrastructure routes (outside the 97 API mappings)

- `GET /healthz` — public liveness check, returns `{"status":"UP"}`.
- `SpaForwardController` — `GET` `/`, `/login`, `/register`, `/items/{id}`, `/reports/new`,
  `/reports/{id}/edit`, `/me`, `/me/{section}`, `/admin`, `/admin/{section}` forward to
  `index.html` in the packaged single-origin build (all `permitAll` GET; API rules unchanged).

## Frontend

The `frontend/` directory is the Vue 3 + TypeScript + Vite SPA (22 views, 24 routes). Its 2026
visual identity uses deep navy, cobalt, cream, coral, lime, and lavender, Bricolage Grotesque
display type, locally stored documentary photography, collage compositions, sticker-like labels,
and restrained reduced-motion-aware animation. See the
[frontend redesign report](docs/design/FRONTEND_REDESIGN.md) and
[photography credits](docs/PHOTO_CREDITS.md).

| Area | Routes |
|---|---|
| Public | `/`, `/items/:id`, `/login`, `/register` |
| Reports | `/reports/new`, `/reports/:id/edit`, `/me/reports` |
| User desk | `/me` (redirect to `/me/reports`), `/me/matches`, `/me/claims`, `/me/handovers`, `/me/notifications`, `/me/profile` |
| Administration | `/admin` (redirect to `/admin/moderation`), `/admin/analytics`, `/admin/moderation`, `/admin/claims`, `/admin/matches`, `/admin/handovers`, `/admin/safekeeping`, `/admin/accounts`, `/admin/reference`, `/admin/audit` |
| Fallback | `/:pathMatch(.*)*` not-found |

The SPA covers public search/filter/pagination, report thumbnails and detail galleries with
category/item fallback illustrations, optional photo upload/replace/delete with previews, lost/found
notices, private claims with evidence upload/download, explainable match review and personal
dismissal, notification read/read-all with deep links to the exact suggestion, claim, admin claim
review, owned report, or notice, collection details, profile university-affiliation fields, admin
moderation, claim decisions, match review, handover scheduling/completion, custody events, Chart.js
analytics with recovery and location metrics, account administration, reference-data management,
guidance settings, and audit filtering. Staff navigation exposes only the operational workflow
screens; route guards mirror the backend role split, and backend authorization remains authoritative.

## Deployment

**Live public deployment:** **https://app-production-5fd7a090.up.railway.app** — Railway (Trial
workspace), branch `final-submission`, commit `d25e245`, root `Dockerfile`. One `app` service serves
the Vue SPA and Spring Boot API on the same origin; a separate private Railway MySQL service holds
the database, and a Railway volume is mounted at `/data` for report images and private claim
evidence. Verified on 22 December 2026 against the live URL: TLS/HSTS, SPA routes, `/healthz`,
authentication and cookie attributes, CSRF, reports and photos (including the 5-image limit and
private/public access rules), matching and settings, claims/declarations, roles, custody, handover,
notifications (real-browser `wss://` STOMP push), analytics charts/data tables, account
administration, and persistence across an app-service restart — **105/105 main checks + 14/14
after-restart checks**. Evidence: [`docs/testing/evidence/railway-cloud-verification.md`](docs/testing/evidence/railway-cloud-verification.md);
scripts and raw results: [`docs/testing/railway/`](docs/testing/railway/). The database holds only
purpose-created test accounts and synthetic test records; no demo seed was loaded.

**Railway procedure (summary of what was performed):**

1. Connect the private GitHub repo through the Railway GitHub App.
2. Create a Railway project with a **MySQL** service (private network only; volume at
   `/var/lib/mysql`).
3. Add an **app** service from `chaimae101/university-lost-and-found-system`, set the deploy trigger
   branch to **`final-submission`**, and use the root `Dockerfile` (`dockerfilePath: Dockerfile`).
4. Attach a volume to the app service mounted at **`/data`** (the image's `docker-entrypoint.sh`
   creates the upload directories and fixes ownership before dropping to user `app`).
5. Set app variables: `DB_URL=jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&sslMode=PREFERRED`,
   `DB_USERNAME=${{MySQL.MYSQLUSER}}`, `DB_PASSWORD=${{MySQL.MYSQLPASSWORD}}`, fresh `JWT_SECRET`,
   `JWT_ISSUER` and `FRONTEND_ORIGIN` equal to the generated public HTTPS origin,
   `JWT_ACCESS_TTL=PT15M`, `COOKIE_SECURE=true`, `COOKIE_SAME_SITE=Strict`, `JAVA_OPTS=-Xms128m -Xmx512m`,
   and a fresh one-time `BOOTSTRAP_ADMIN_SECRET`. (Reference the actual MySQL service name if it is
   not `MySQL`.)
6. Generate the Railway public domain targeting port `8080`, set `JWT_ISSUER`/`FRONTEND_ORIGIN` to
   it, and redeploy. Use healthcheck `/healthz` (timeout 120 s) and restart policy `ON_FAILURE` × 10.
7. Bootstrap the first administrator once (`POST /api/v1/admin/bootstrap` with the CSRF pair and
   `X-Admin-Bootstrap-Secret`), then blank `BOOTSTRAP_ADMIN_SECRET` and redeploy/restart; confirm
   the endpoint returns `503 ADMIN_BOOTSTRAP_DISABLED`.
8. Run `docs/testing/railway/railway_cloud_verify.py` in `main` and `after-restart` phases (the
   script reads credentials from a local JSON file; it never prints secrets).

The complete step-by-step Railway procedure, variable table, bootstrap commands, verification
checklist and Railway-specific notes (volume permissions, branch trigger, Flyway/MySQL advisory,
logs) are in [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md) section 2.

The provider-neutral production setup is a single Docker image containing the built SPA and the
Spring Boot API, served from one HTTPS origin (browser, `/api`, cookies, CSRF token, and `/api/v1/ws`
WebSocket all share the origin):

- `Dockerfile`: `node:24-alpine` builds the SPA → `maven:3.9.12-eclipse-temurin-21` packages the
  backend jar with migrations → `eclipse-temurin:21-jre` runtime. `docker-entrypoint.sh` starts as
  root only long enough to prepare `/data/report-images` and `/data/private-evidence` (needed for
  root-owned platform volumes such as Railway's), then drops privileges to the non-root user `app`
  and starts `java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar /app/app.jar`. The SPA is served from
  `/app/static` (`SPRING_WEB_RESOURCES_STATIC_LOCATIONS=file:/app/static/`), storage uses
  `/data/report-images` and `/data/private-evidence`, and `SERVER_FORWARD_HEADERS_STRATEGY=native`
  is set.
- `compose.prod.yaml` (project `found-desk-prod`): `mysql` 8.4 on a private network with volume
  `mysql_data`; `app` with volumes `report_images` and `private_evidence` and loopback port
  `127.0.0.1:${APP_PORT:-8080}:8080`; optional `caddy` service under profile `https`
  (`caddy:2.10-alpine`, ports 80/443, `deploy/Caddyfile` using `{$APP_DOMAIN}` with
  `reverse_proxy app:8080`, automatic HTTPS including WebSocket).
- **Direct/loopback or host reverse proxy:**
  `docker compose --env-file .env.production -f compose.prod.yaml up -d --build`
- **HTTPS with bundled Caddy** (DNS pointing at the host, ports 80/443 open):
  `docker compose --env-file .env.production -f compose.prod.yaml --profile https up -d --build`

**Status:** deployed on Railway on 22 December 2026 (public URL above; cloud checks 105/105 +
14/14 with restart persistence, see the evidence report). The provider-neutral bundle was also
verified locally on 21 December 2026 (image build, fresh volume → Flyway V1–V16, SPA routes and
`/healthz` 200, auth/CSRF checks, report + photo upload/public download, moderation publish,
restart persistence). The current local tree adds V17 and the audit improvements and has not yet
been redeployed to Railway. The Compose + Caddy HTTPS profile itself has not been run on a public VPS;
the public deployment uses Railway's managed TLS and domain. Full guide, secrets table, admin
bootstrap example, checklist, backups, hardening, and PaaS notes:
[`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md).

## Third-party attribution and AI assistance

Third-party software, fonts, photographs, container images, and tools with licence notes/links are
listed in [`docs/THIRD_PARTY_NOTICES.md`](docs/THIRD_PARTY_NOTICES.md). Photography and typeface
credits (Unsplash/Pexels licences; Bricolage Grotesque, DM Sans, Instrument Serif under SIL OFL) are
in [`docs/PHOTO_CREDITS.md`](docs/PHOTO_CREDITS.md).

**AI disclosure:** AI coding assistance (OpenCode) was used during final debugging, testing,
documentation, and deployment preparation on 21 December 2026, and for the Railway deployment and
public verification on 22 December 2026. Every AI-assisted change was reviewed and verified with
executed tests (backend 127/127, database 24/24, frontend 56/56 + type-check + build, E2E 72/72
(previous run), local production-bundle smoke checks, and 105/105 + 14/14 cloud checks against the
public URL). AI tools are not runtime dependencies of the application.

## Security notes and limitations

- Keep `.env`/`.env.production` out of Git; use distinct high-entropy secrets for the database,
  `JWT_SECRET` (Base64 ≥ 32 random bytes), and `BOOTSTRAP_ADMIN_SECRET`; clear the bootstrap secret
  after provisioning.
- Production: `COOKIE_SECURE=true`, HTTPS only, `FRONTEND_ORIGIN` set to the exact public HTTPS
  origin (single allowed origin), `JWT_ISSUER` on the public HTTPS host, app bound to loopback
  behind a TLS-terminating reverse proxy/platform. Do not copy the local Compose `sslMode=DISABLED`
  URL to a managed/remote database without TLS verification.
- Never load `demo_seed.sql`, the demo password, or demo accounts into production.
- Private identifiers, university affiliation fields, claim submissions, and evidence are never
  exposed in public item responses; evidence downloads are authorized and `no-store`.
- Locally stored uploads (report images/evidence) are on the private filesystem, not object
  storage; production relies on persistent private volumes/disks and backups that include the
  database and both storage volumes. There is no built-in multi-replica/HA mode.
- The matching result is always a suggestion, never proof of ownership; claims, reservations, and
  returns stay separate workflow steps.
- The public deployment runs on Railway's Trial workspace at
  https://app-production-5fd7a090.up.railway.app under the Railway-provided `*.up.railway.app`
  domain; no custom domain, paid plan, SLA or multi-replica/HA configuration is set up. Railway's
  MySQL reported 9.7 (Flyway logs an advisory that its latest verified version is 9.4); `/v3/api-docs`
  and Swagger UI stay enabled by default. See [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md) and the
  [cloud verification evidence](docs/testing/evidence/railway-cloud-verification.md).

## Current verification status (23 December 2026)

- Backend: **127 tests pass** (84 integration across 16 `@SpringBootTest` classes + 43 unit across
  5 classes), 0 failures/errors/skipped, against a freshly recreated isolated `lost_found_test`
  database with test-only storage. The 23 Dec full run used the Docker Compose MySQL 8.4 / Java 21
  profile (`docker compose --profile test run --rm backend-test`) and took 6m54s.
- Database: Flyway **V1–V17**; 33 application tables, 33 PK constraints, 59 FKs, 119 indexes, 21
  unique constraints, 33 CHECK constraints; `schema.sql`/`seed.sql` snapshots aligned; **24/24**
  database checks pass; 7 orphan-FK probes rejected with MySQL 1452; `system_settings` has 15 seeded
  rows (16 after the app writes `matching.applied_configuration`); 7 matching factor types.
- Frontend: **56/56** Vitest tests pass across 12 files, `npm run typecheck` and `npm run build`
  pass (23 Dec 2026).
- API error contract: `AuthExceptionHandler` now also maps binding/conversion errors, missing
  parameters/parts, unsupported methods/media types, missing resources and unexpected failures to
  the same safe `{timestamp,status,code,message}` envelope; covered by
  `ApiErrorContractIntegrationTest` (400 `INVALID_PARAMETER`, 400 `INVALID_REQUEST_BODY`, 415
  `UNSUPPORTED_MEDIA_TYPE`).
- Frontend edit flow: owner reports now include `storageLocationId` so editing a found report
  prefills its current storage location; the Withdraw action is hidden when the report state cannot
  be withdrawn.
- Frontend: **56 Vitest tests in 12 files**, `vue-tsc --noEmit` passes, production build passes.
- E2E: the previous run passed **72/72** API-level scenarios through the Vite proxy against an
  isolated freshly migrated + sample-seeded database; the script now sends the claimant declaration
  and typed-signature fields and checks the stored declaration. It was not re-run against the live
  development database to preserve existing user-created rows. 21 Chromium screenshots from
  21 December remain in `docs/testing/screenshots/final-2026-12-21/`.
- Railway cloud deployment verified against the public HTTPS URL
  **https://app-production-5fd7a090.up.railway.app**: **105/105 main checks** + **14/14
  after-restart checks** (22 December 2026), plus real-browser login/CSRF, live `wss://` WebSocket
  notifications, public item photo, `/admin/analytics` and `/admin/claims` checks; see
  [`docs/testing/evidence/railway-cloud-verification.md`](docs/testing/evidence/railway-cloud-verification.md).
- Not verified in the cloud: the local API-level E2E script (72 checks, Vite proxy + disposable DB)
  was not re-run against Railway — the equivalent dedicated public verification script was used
  instead; no custom domain or paid plan is configured (Trial workspace, Railway-provided domain).

## Course deliverables

- [Software Requirements Specification](docs/SRS/SRS.md) — roles, functional/non-functional
  requirements, use cases, acceptance criteria, glossary.
- [Design report](docs/system-design/DESIGN_REPORT.md) — three-tier architecture, ERD, state
  machines, matching/security/notification design, wireframes.
- [API reference](docs/api/API_REFERENCE.md) — detailed REST contracts for all 97 routes and the
  STOMP endpoint.
- [Deployment guide](docs/DEPLOYMENT.md) — live Railway deployment procedure and URL, production
  architecture, secrets, HTTPS/Caddy, admin bootstrap, verification checklist, backups, PaaS notes.
- [Railway cloud verification report](docs/testing/evidence/railway-cloud-verification.md) — public
  URL, deployed commit, service architecture, health/auth/CSRF/uploads/restart/matching/claims/
  analytics/WebSocket results, sanitized logs, unverified items; scripts and JSON results in
  `docs/testing/railway/`.
- [Test report](docs/testing/TEST_REPORT.md) - strategy, environments, per-class results, functional
  cases and bug log (v1.5, 22 December 2026).
- [Reliability QA notes](docs/testing/RELIABILITY_QA.md), [E2E report](docs/testing/e2e/live_e2e_report.json),
  and [final screenshots](docs/testing/screenshots/final-2026-12-21/).
- [Frontend redesign report](docs/design/FRONTEND_REDESIGN.md) — design direction, palette,
  components, photography, known issues.
- [Photography credits](docs/PHOTO_CREDITS.md) and
  [third-party notices](docs/THIRD_PARTY_NOTICES.md).
- [Sample data](docs/DEMO_DATA.md) and [database guide](database/README.md).
- [Presentation deck](docs/presentation/The_Found_Desk_Presentation.pptx) and
  [outline/demo script](docs/presentation/PRESENTATION_OUTLINE.md).
- [Project tracker](docs/PROJECT_TRACKER.md) and
  [revised relational model/DFD proposal](docs/system-design/DATABASE_AND_DFD_PROPOSAL.md).
