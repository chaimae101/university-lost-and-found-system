# The Found Desk — University Lost & Found Management System

**The Found Desk** is a full-stack lost-and-found platform for a university campus. Students and staff can report lost or found belongings, browse and search public notices, receive explainable possible-match suggestions, submit private ownership claims with evidence, and collect approved items through a recorded handover. Moderators and administrators review reports and claims, manage custody, and monitor activity through analytics and audit logs.

- **Course:** Software Project Training — CST 2026
- **University:** Nanjing University of Information Science & Technology (NUIST)
- **Group:** Group 20
- **Public deployment:** https://app-production-5fd7a090.up.railway.app
- **Repository:** https://github.com/chaimae101/university-lost-and-found-system
- **Branch:** `final-submission`

## Team

| Member | Student ID | Main responsibilities |
|---|---|---|
| Chaima Abouhas (Team Leader) | 202353080182 | Backend, matching engine, authentication/security, reports, claims, custody, handovers, notifications, deployment, integration |
| Ilyass Ougaaddi | 202353080183 | Vue frontend, visual redesign, routing/components, REST and WebSocket integration, presentation assets |
| Ghita Sadek | 202353080187 | Testing and QA, integration/regression tests, browser verification, reliability checklist, test report |
| Bouchra Ouakili | 202353080134 | Requirements and SRS, system architecture, database design/ERD, API reference, documentation |

Contributions are documented in more detail in `docs/CONTRIBUTION_PLAN.md` and the final course report.

## Features

- Public lost-and-found catalogue with keyword search, category/location/type filters, sorting and pagination.
- Email/password registration, login and logout with BCrypt password hashing and JWT sessions.
- Lost and found report submission, editing, withdrawal and lost-item recovery marking.
- Report photo uploads with `USER_UPLOAD` / `DEFAULT` provenance, optional category default illustrations and 5-photo limit.
- Rule-based, explainable matching (`rules-v3`) using seven weighted factors: image, category, name, description, characteristics, date and location.
- Content-based photo comparison (structure, colour, edges, gradients and dHash) with duplicate-upload similarity cap and missing-photo weight redistribution.
- Private ownership claims with a versioned claimant declaration, typed-name signature, private evidence uploads and staff/admin review.
- Safekeeping/custody history, found-item availability states, and physical handover scheduling/completion with custody events.
- In-app notifications with STOMP WebSocket push, unread counts and deep links to related records.
- Admin workspace: moderation, claim review, match review, handovers, safekeeping, accounts, reference data, matching thresholds, analytics and audit logs.
- Versioned error responses, OpenAPI/Swagger documentation, and hardened upload/auth controls.

## Technology

| Layer | Technology |
|---|---|
| Frontend | Vue 3.5, TypeScript, Vite 8, Vue Router, Pinia, Axios, Chart.js 4, `@stomp/stompjs`, Vitest |
| Backend | Spring Boot 4.2 (Spring Framework 7 / Security 7), Java 21, Spring JDBC (`JdbcTemplate` / `NamedParameterJdbcTemplate`), Springdoc OpenAPI 3.3 |
| Database | MySQL 8.4-compatible, InnoDB, utf8mb4, Flyway migrations V1–V17 |
| Storage | Local persistent directories for report images and private claim evidence (`/data/...` in the container) |
| Deployment | Single multi-stage Docker image; Railway HTTPS edge + private MySQL + volume; optional Docker Compose + Caddy HTTPS profile |

## Architecture

The system is a three-tier web application served from one origin in production:

```
Vue 3 SPA  ──REST/JSON + STOMP WebSocket──▶  Spring Boot 4.2 API  ──JDBC──▶  MySQL 8.4
   (browser)                                     │
                                                 ├──▶ ./report-images (validated photo files)
                                                 └──▶ ./private-evidence (owner/reviewer-only files)
```

- Public browser routes and API reads are read-only; authenticated writes carry a JWT in the HttpOnly `LF_ACCESS` cookie plus a double-submit CSRF token (`XSRF-TOKEN` cookie → `X-XSRF-TOKEN` header).
- The backend is organised by domain (`auth`, `reports`, `matches`, `claims`, `safekeeping`, `handovers`, `notifications`, `review`, `admin/analytics/audit`) with thin controllers, services and JDBC repositories.
- `ReportRepository`, `ClaimRepository`, `HandoverRepository` and related tables enforce state transitions plus DB checks, foreign keys and generated unique keys for invariants such as one active claim per claimant/item and one non-cancelled handover per item.
- Matching runs after report changes through a bounded asynchronous worker with retries, a periodic repair sweep and snapshot reconciliation; results are persisted with a settings/source fingerprint and factor explanations.

Detailed documentation:

- `docs/SRS/SRS.md` — Software Requirements Specification
- `docs/system-design/DESIGN_REPORT.md` — System Design Report
- `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md` — database/DFD notes
- `docs/api/API_REFERENCE.md` — REST contract (97 `/api/v1` operations)
- `docs/testing/TEST_REPORT.md` — final test report and evidence
- `docs/DEPLOYMENT.md` — production deployment and operations
- `docs/DEMO_DATA.md` — opt-in local demo accounts/data
- `docs/THIRD_PARTY_NOTICES.md` and `docs/PHOTO_CREDITS.md` — third-party credits

## Repository structure

```
backend/                 Spring Boot backend and tests
frontend/                Vue 3 + TypeScript SPA and tests
database/                Flyway V1–V17 migrations, schema snapshot, seed and demo seed
docs/                    SRS, design, API, testing, deployment, diagrams, presentation assets
deploy/Caddyfile         Optional Caddy HTTPS reverse-proxy profile
Dockerfile               Single production image (SPA + API + migrations)
docker-entrypoint.sh     Prepares /data directories and drops to non-root app user
compose.yaml             Local development MySQL, migration, test, demo, backend
compose.prod.yaml        Production-style Compose stack
.env.example             Local placeholders (contains no working secrets)
.env.production.example  Production placeholders (not a real env file)
```

## Prerequisites

- Docker Desktop / Docker Engine with Docker Compose v2
- Node.js 20.19+ or 22.12+ with npm (frontend)
- Python 3 (database tests)
- Optional: Java 21 + Maven 3.9 for host-side backend work

## Local setup

Create `.env` by copying `.env.example` and replace every placeholder. Generate long random values for `JWT_SECRET` (Base64 of at least 32 random bytes), `MYSQL_PASSWORD` / `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD`, and `BOOTSTRAP_ADMIN_SECRET`. Never commit `.env`.

PowerShell examples for secret generation:

```powershell
$b = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
[Convert]::ToBase64String($b)
```

Start MySQL and apply Flyway migrations:

```powershell
docker compose up -d mysql
docker compose --profile migration run --rm migrate
```

Start the backend API (bound to `127.0.0.1:8080`):

```powershell
docker compose --profile app up -d backend
Invoke-RestMethod http://localhost:8080/healthz
```

Start the frontend:

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Vite proxies `/api` and WebSocket upgrades to `http://localhost:8080`.

### Optional local demo data

Local demonstration accounts and sample data are opt-in only and must never be loaded into production:

```powershell
docker compose --profile demo run --rm demo-seed
```

Demo accounts use the `@demo.lostfound.test` domain and the sample-only password `DemoPass!2026`. See `docs/DEMO_DATA.md` for the six accounts and reset instructions.

Stop local services with `docker compose --profile app down` (data volume is kept). Never use `docker compose down -v` unless intentionally deleting the local database.

## API documentation

Start the backend and open:

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- OpenAPI YAML: `http://localhost:8080/v3/api-docs.yaml`
- Hand-written reference with examples: `docs/api/API_REFERENCE.md`

There are 97 REST operations under `/api/v1` across 20 API controllers (plus `/healthz`, SPA forwarding and STOMP `/api/v1/ws`). Browser clients first call `GET /api/v1/auth/csrf`, retain the `XSRF-TOKEN` cookie, and send `X-XSRF-TOKEN` on writes. Non-browser clients may use `Authorization: Bearer <JWT>`.

## Roles and access

| Role | Capabilities |
|---|---|
| Guest | Browse/search published reports, view public details and default/uploaded public images |
| Registered user (`USER`) | Manage own profile, reports, report photos, own matches, claims/evidence, own handovers and notifications |
| Staff (`STAFF`) | Review reports/claims/matches, record custody events and availability, schedule/cancel/complete handovers |
| Administrator (`ADMIN`) | All staff operations plus accounts, roles, reference data, matching thresholds, safekeeping guidance, analytics and audit logs |

Authorization is enforced server-side. Ownership checks restrict users to their own records. Claimants and report owners cannot review their own claims; handover actions block the claimant/report owner. All browser mutations require CSRF protection.

## Initial administrator provisioning

The public bootstrap endpoint creates the first administrator once:

```http
POST /api/v1/admin/bootstrap
X-XSRF-TOKEN: <XSRF-TOKEN cookie value>
X-Admin-Bootstrap-Secret: <BOOTSTRAP_ADMIN_SECRET>
Content-Type: application/json

{"email":"admin@example.edu","displayName":"Desk Administrator","password":"<12–72 character password>"}
```

Use a strong password (12–72 characters), a long random bootstrap secret, and a private network/HTTPS connection. After the first administrator is created, clear/remove `BOOTSTRAP_ADMIN_SECRET` from the environment; the endpoint then returns `503 ADMIN_BOOTSTRAP_DISABLED`. Never commit real credentials or reuse demo passwords.

## Database

- Flyway migrations live in `database/migrations/V1__…` through `V17__session_invalidation_and_report_expiry.sql` and run automatically at application startup (and via the Compose `migrate` profile).
- Current schema (`database/schema.sql`, V1–V17): **33 application tables**, **33 primary-key constraints**, **59 foreign keys**, **119 indexes**, **21 unique constraints**, **33 CHECK constraints**, InnoDB/utf8mb4.
- `database/schema.sql` and `database/seed.sql` are generated reference snapshots; `database/test_migrations.py` checks migration ordering and snapshot/contract alignment.
- State ownership is separated: `item_reports.publication_status`, `lost_report_details.recovery_status`, `found_report_details.found_item_status`, `claims.status` and `handover_records.outcome` are independent state machines with database constraints.

See `docs/system-design/DATABASE_AND_DFD_PROPOSAL.md` and `docs/SRS/SRS.md` for tables, state rules and data requirements.

## Tests and verification

Run from the project root:

```powershell
# Backend: 128 unit + integration tests (fresh lost_found_test DB recreated by test-db-init)
docker compose --profile test run --rm backend-test

# Database contract/migration checks: 24 checks
python -m unittest database.test_migrations

# Frontend unit/component tests, type check and production build
cd frontend
npm test -- --run
npm run typecheck
npm run build
```

Latest verified local result set (24 Dec 2026):

- Backend: **128/128 passed** (85 integration tests across 16 Spring Boot test classes + 43 unit tests across 5 classes); BUILD SUCCESS.
- Database: **24/24 passed**; schema verified at Flyway V1–V17.
- Frontend: **57/57 tests passed** across 12 files; `vue-tsc --noEmit` and `npm run build` passed.
- API-level E2E script (`docs/testing/e2e/live_e2e.py`): **72/72 passed** on its previous isolated run (21 Dec 2026).
- Railway cloud verification (`docs/testing/railway/railway_cloud_verify.py`): **105/105 main + 14/14 after-restart checks** (22 Dec 2026, schema V16); the final `ca5d7b1` deployment includes V17 and was live health/API checked on 23 Dec 2026.
- 21 live application screenshots (24 Dec 2026) are in `docs/testing/screenshots/final-2026-12-21/` and `found-desk-screenshots.zip`; final presentation/report visuals are derived from those.

## Deployment

### Railway (public HTTPS)

- Public URL: **https://app-production-5fd7a090.up.railway.app**
- One Railway `app` service built from the root `Dockerfile` (Node 24 build → Maven/Java 21 build → JRE 21 runtime), serving the built Vue SPA, `/api/v1/**`, `/api/v1/ws`, Swagger UI and `/healthz` from one origin.
- One private Railway MySQL service (no public TCP proxy) and one persistent `/data` volume mounted for report images and private evidence. Railway terminates TLS at its HTTPS edge.
- `docker-entrypoint.sh` prepares `/data/report-images` and `/data/private-evidence`, fixes ownership when started as root, and drops privileges to the non-root `app` user before launching Java.
- Environment values/secrets are configured in Railway; no real secrets are stored in this repository.

### Self-hosted Compose

`compose.prod.yaml` provides an optional single-host production-style stack (`mysql`, `app`, and optional `caddy` HTTPS profile). Caddy is optional and was verified locally; Railway uses its own edge instead.

Full deployment and backup/restore guidance is in `docs/DEPLOYMENT.md`.

## Security notes and limitations

- Passwords are BCrypt(12) hashes; raw passwords and hashes are never returned by APIs or written to logs.
- JWTs use HS256 with a ≥32-byte Base64 secret and 15-minute default TTL; logout revokes the token ID. `users.auth_version` is checked on every request so suspension, reactivation and role changes invalidate existing tokens immediately.
- CORS is restricted to the configured frontend origin; CSRF uses double-submit cookie verification (`CSRF` cookie + `X-XSRF-TOKEN` header) with a custom guard around Spring Security's filter.
- Uploads are type-checked by content (PNG/JPEG/WebP for report photos; PNG/JPEG/PDF for evidence), limited to 5 MiB per file and five files per report/claim; image decoding for matching rejects files above 36M pixels or 12,000 px per side.
- Public responses exclude private identifiers, evidence, reviewer notes, and uploaded photos for found items that have been marked `RETURNED` (the public page then shows the category illustration).
- Matching is a rule-based heuristic, not machine learning or proof of ownership. Duplicate-upload capping only detects identical SHA-256 files; perceptual hashing is a future improvement.
- The cloud deployment is a Railway Trial workspace with a Railway-provided domain, single app instance and local file storage; no custom domain, paid SLA, multi-replica HA or external object storage is configured.
- Notifications are in-app + WebSocket; no email delivery is implemented. Frontend tests are unit/component tests; browser checks are manual/API-level scripts rather than an automated Playwright suite.

## Third-party assets and licences

See `docs/THIRD_PARTY_NOTICES.md` and `docs/PHOTO_CREDITS.md` for photo credits (Unsplash/Pexels), bundled fonts and open-source licence notices. Spring Boot, Vue, Vite, Chart.js, MySQL and the remaining dependencies are used under their respective open-source licences.

## Course deliverables

Final SRS, System Design Report, Test Report, presentation slides, Final Course Report (full and print versions), source-code appendix and ZIP submission are generated under the Group 20 submission package. The public repository is on branch `final-submission`.
