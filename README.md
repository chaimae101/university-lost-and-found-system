# University Lost and Found Management System

A university-focused web application for reporting and finding items, suggesting possible matches, reviewing ownership claims, and recording safekeeping and handovers.

**Current stage:** verified project foundation and database migrations. Business API/frontend features and deployment are not implemented yet.

## Planned stack

- Frontend: Vue 3, TypeScript, Vite.
- Backend: Spring Boot, Java, REST/JSON API.
- Database: MySQL 8.4 with InnoDB and Flyway migrations.
- Planned bonus features: secure file uploads, database-backed charts, authenticated WebSocket notifications, responsive layouts, and cloud deployment.

The original course materials and approved design decisions are tracked in [`docs/PROJECT_TRACKER.md`](docs/PROJECT_TRACKER.md). The revised relational model and diagrams are in [`docs/system-design/DATABASE_AND_DFD_PROPOSAL.md`](docs/system-design/DATABASE_AND_DFD_PROPOSAL.md).

## Repository layout

```text
frontend/                 Vue application (planned)
backend/                  Spring Boot JDBC/Flyway foundation (business API planned)
database/
  migrations/             Flyway SQL migrations; database source of truth
  schema.sql              Generated initial schema snapshot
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
2. Replace the MySQL password placeholders with two different local-only secrets.
3. From this directory, start MySQL:

   ```powershell
   docker compose up -d mysql
   docker compose ps
   ```

4. Apply the canonical Flyway migrations:

   ```powershell
   docker compose --profile migration run --rm migrate
   ```

   The initial migrations have been verified on a clean MySQL 8.4.13 schema. Re-running this command against the local development database validates the migration history and applies any new migrations.

5. Run the backend database verification tests in a Maven/Java 21 container:

   ```powershell
   docker compose --profile test run --rm backend-test
   ```

   This uses the same MySQL service and migrations as the application. Test reports are written under the ignored `backend/target/` directory.

6. To stop the local service without removing its data, run `docker compose down`. The named volume is persistent. Do not remove it unless you intentionally want to delete the local database.

Never commit `.env`, database dumps containing real data, credentials, uploads, or private claim evidence. `.env.example` contains placeholders, not working credentials.

The local Compose JDBC URLs enable public-key retrieval and disable TLS only for the isolated development container network. Production configuration must override `DB_URL` with TLS certificate/hostname verification; do not copy the local `sslMode=DISABLED` setting into deployment.

## Initial administrator

There are no default administrator credentials. Once the one-time setup command is implemented, the operator will use it to create the first administrator with a privately chosen password. The README will document the exact tested command. A bootstrap secret will be supplied locally or through the deployment secret manager, will not be committed, and the bootstrap path will be disabled after successful setup.

## Current verification status

- Requirements and revised database/DFD proposal reviewed and approved.
- Flyway migrations V1/V2 are applied to a clean MySQL 8.4.13 schema. It has 26 application tables, 42 foreign-key relationships, 85 indexes, and 20 CHECK constraints. Eight static contract tests and seven Spring/MySQL integration tests pass; these tests cover the database foundation, not lost-and-found feature workflows.
- No lost-and-found business workflow, public deployment, or public URL is claimed yet.
- A private, empty GitHub repository has been created under `chaimae101`. No files have been pushed; the first push is gated on reviewing the staged file list and secrets scan.
