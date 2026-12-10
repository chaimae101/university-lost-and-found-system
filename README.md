# University Lost and Found Management System

A university-focused web application for reporting and finding items, suggesting possible matches, reviewing ownership claims, and recording safekeeping and handovers.

**Current stage:** verified database, authentication, report/search, profile, and category/location administration APIs. Claims, storage operations, remaining analytics/notifications, and frontend are still in progress.

## Planned stack

- Frontend: Vue 3, TypeScript, Vite.
- Backend: Spring Boot, Java, REST/JSON API.
- Database: MySQL 8.4 with InnoDB and Flyway migrations.
- Planned bonus features: secure file uploads, database-backed charts, authenticated WebSocket notifications, responsive layouts, and cloud deployment.

## Implemented authentication endpoints

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/auth/csrf` | Start a CSRF-protected browser request flow and set the CSRF cookie. |
| `POST` | `/api/v1/auth/register` | Validate account details, hash the password with BCrypt, and assign the regular-user role. |
| `POST` | `/api/v1/auth/login` | Verify credentials and set a short-lived HttpOnly JWT cookie. |
| `POST` | `/api/v1/auth/logout` | Revoke the current JWT identifier and clear the cookie. |
| `GET` | `/api/v1/users/me` | Return the authenticated user's safe profile and roles. |
| `PUT` | `/api/v1/users/me` | Update the authenticated user's display name. |
| `POST` | `/api/v1/admin/bootstrap` | Create the first administrator using the one-time bootstrap secret. |
| `GET` | `/api/v1/admin/me` | Administrator-only profile route used to verify role authorization. |

State-changing browser requests must send the `X-XSRF-TOKEN` header matching the CSRF cookie. The API also accepts a standard bearer token for non-browser clients. JWT signatures, issuer, expiration, and revocation are checked. The signing key is supplied through environment configuration and is not stored in SQL or returned by the API.

## Implemented report endpoints

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/reports/lost` | Create a lost report with separate private identifying details. |
| `POST` | `/api/v1/reports/found` | Create a found report and its configured initial safekeeping state. |
| `GET` | `/api/v1/items` | Public combined search with kind, keyword, category, location, date, sort, and pagination filters. |
| `GET` | `/api/v1/items/{reportId}` | Read a published report without confidential details. |
| `GET` | `/api/v1/reports/mine` | List the signed-in user's reports. |
| `GET` | `/api/v1/reports/{reportId}` | Read the owner's report, including their private details. |
| `PUT` | `/api/v1/reports/{reportId}` | Edit an eligible own report; active claims/handover block restricted edits. |
| `DELETE` | `/api/v1/reports/{reportId}` | Soft-withdraw an eligible own report and preserve history. |
| `POST` | `/api/v1/reports/{reportId}/recovery` | Mark an own lost item recovered and write recovery history. |
| `GET` | `/api/v1/admin/reports` | View the paginated moderation queue. |
| `GET` | `/api/v1/admin/reports/{reportId}` | View report details for moderation, including private identifiers. |
| `PATCH` | `/api/v1/admin/reports/{reportId}/moderation` | Apply an allowed moderation transition with a reason. |
| `GET` | `/api/v1/categories` | List active categories. |
| `GET` | `/api/v1/locations` | List configured campus locations. |

Public item responses do not include private identifiers. Public search returns published reports only and excludes lost reports marked recovered.

## Implemented category and location administration

The following routes require the `ADMIN` role. DELETE deactivates entries instead of removing records referenced by existing reports. Public `GET /api/v1/categories` and `GET /api/v1/locations` continue to show active entries only.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/categories` | List active and inactive categories. |
| `GET` | `/api/v1/admin/categories/{id}` | Read a category. |
| `POST` | `/api/v1/admin/categories` | Create a category. |
| `PUT` | `/api/v1/admin/categories/{id}` | Update a category and its active state. |
| `DELETE` | `/api/v1/admin/categories/{id}` | Deactivate a category. |
| `GET` | `/api/v1/admin/locations` | List active and inactive campus locations. |
| `GET` | `/api/v1/admin/locations/{id}` | Read a campus location. |
| `POST` | `/api/v1/admin/locations` | Create a campus location. |
| `PUT` | `/api/v1/admin/locations/{id}` | Update a campus location and its active state. |
| `DELETE` | `/api/v1/admin/locations/{id}` | Deactivate a campus location. |

The original course materials and approved design decisions are tracked in [`docs/PROJECT_TRACKER.md`](docs/PROJECT_TRACKER.md). The revised relational model and diagrams are in [`docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`](docs/system-design/DATABASE_AND_DFD_PROPOSAL.md).

## Repository layout

```text
frontend/                 Vue application (planned)
backend/                  Spring Boot API (auth, reports, and reference-data administration)
database/
  migrations/             Flyway SQL migrations; database source of truth
  schema.sql              Generated DDL snapshot from all schema migrations
  seed.sql                Generated reference-data snapshot
docs/
  PROJECT_TRACKER.md
  system-design/
compose.yaml              Local MySQL service
.env.example              Placeholder settings only
```

## Local database

Prerequisites: Docker Desktop with its engine running, Docker Compose, and PowerShell.

1. Copy `.env.example` to `.env`.
2. Replace the MySQL password placeholders with two different local-only secrets. Set `JWT_SECRET` to Base64 of at least 32 cryptographically random bytes and set a separate long `BOOTSTRAP_ADMIN_SECRET`.
3. From this directory, start MySQL:

   ```powershell
   docker compose up -d mysql
   docker compose ps
   ```

4. Apply the canonical Flyway migrations:

   ```powershell
   docker compose --profile migration run --rm migrate
   ```

   The initial migrations have been verified on a clean MySQL 8.4.13 schema. Re-running this command against the local development database validates migration history and applies pending migrations.

5. Run the backend database verification tests in a Maven/Java 21 container:

   ```powershell
   docker compose --profile test run --rm backend-test
   ```

   This uses the same MySQL service and migrations as the application. Test reports are written under the ignored `backend/target/` directory. Run the nine static schema/diagram checks with `python -m unittest database.test_migrations -v`.

6. Run the local API on loopback only:

   ```powershell
   docker compose --profile app up -d backend
   docker compose logs -f backend
   ```

   The API is available at `http://localhost:8080` by default. Change `API_PORT` in `.env` if that port is in use. This local development service is not a public deployment.

7. To stop local services without removing database data, run `docker compose down`. The MySQL named volume is persistent. Do not remove it unless you intentionally want to delete the local database.

Never commit `.env`, database dumps containing real data, credentials, uploads, or private claim evidence. `.env.example` contains placeholders, not working credentials.

The local Compose JDBC URLs enable public-key retrieval and disable TLS only for the isolated development container network. Production configuration must override `DB_URL` with TLS certificate/hostname verification; do not copy the local `sslMode=DISABLED` setting into deployment.

## Initial administrator

There are **no default administrator credentials**. For the first setup:

1. Set a unique `BOOTSTRAP_ADMIN_SECRET` in the local `.env` or deployment secret manager. Never commit or log it.
2. Request `GET /api/v1/auth/csrf` with a cookie jar and retain the returned `XSRF-TOKEN` cookie.
3. Send `POST /api/v1/admin/bootstrap` with that cookie and matching `X-XSRF-TOKEN` header, the `X-Admin-Bootstrap-Secret` header, and JSON fields `email`, `displayName`, and a privately chosen `password`.
4. The server stores only the BCrypt hash, grants `USER` and `ADMIN` roles, records the bootstrap event, and closes the bootstrap state in one transaction. A second provisioning attempt is rejected.

The secret and chosen password are operator-provided for each installation; neither is a published or hardcoded credential.

## Current verification status

- Requirements and revised database/DFD proposal reviewed and approved.
- Flyway migrations V1–V6 are applied and verified on MySQL 8.4.13. The latest full Maven run reports 26 passing tests across database, authentication, report, profile, and reference-data modules; 12 static migration/design checks pass.
- Registration, login/logout, BCrypt, JWT revocation/expiry, CSRF, user/admin authorization, one-time administrator setup, report CRUD/search/moderation, profile display-name updates, and admin category/location CRUD are implemented. Claims, frontend, and deployment remain in progress.
- No public deployment or public URL is claimed. The GitHub repository remains private under `chaimae101`.
