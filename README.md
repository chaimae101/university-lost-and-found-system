# University Lost and Found Management System

A university-focused web application for reporting and finding items, suggesting possible matches, reviewing ownership claims, and recording safekeeping and handovers.

**Current stage:** verified database foundation and authentication endpoints. Report, search, claims, storage, analytics, notifications, and frontend modules are not implemented yet.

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
| `POST` | `/api/v1/admin/bootstrap` | Create the first administrator using the one-time bootstrap secret. |
| `GET` | `/api/v1/admin/me` | Administrator-only profile route used to verify role authorization. |

State-changing browser requests must send the `X-XSRF-TOKEN` header matching the CSRF cookie. The API also accepts a standard bearer token for non-browser clients. JWT signatures, issuer, expiration, and revocation are checked. The signing key is supplied through environment configuration and is not stored in SQL or returned by the API.

The original course materials and approved design decisions are tracked in [`docs/PROJECT_TRACKER.md`](docs/PROJECT_TRACKER.md). The revised relational model and diagrams are in [`docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`](docs/system-design/DATABASE_AND_DFD_PROPOSAL.md).

## Repository layout

```text
frontend/                 Vue application (planned)
backend/                  Spring Boot API (authentication and roles implemented)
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
- Flyway migrations V1–V3 are verified on a clean MySQL 8.4.13 schema. The Maven suite reports 21 passing tests (database foundation, authentication integration, and authentication unit tests); nine static migration/design checks also pass.
- Registration, login/logout, BCrypt, JWT revocation/expiry, CSRF, user/admin authorization, and one-time administrator setup are implemented. The Maven suite passes 21 tests (7 database integration, 8 authentication HTTP integration, 6 authentication unit); nine static migration/design checks also pass. Report workflows, frontend, and deployment remain in progress.
- No public deployment or public URL is claimed. The GitHub repository remains private under `chaimae101`.
