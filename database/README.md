# Database and migrations

MySQL 8.4/InnoDB is the relational database. Flyway migration scripts in `migrations/` are the
source of truth. They run in version order and must not be edited after they have been applied to a
shared database; follow-up changes belong in a new migration.

Current schema (Flyway **V1–V12**, verified 21 December 2026): **32 application tables**,
**33 primary-key constraints**, **55 foreign keys**, **113 indexes**, **20 unique constraints**, and
**31 CHECK constraints**, all InnoDB and `utf8mb4`. The reference seed includes 15
`system_settings` rows; the application writes `matching.applied_configuration` at startup/first
reconcile (16 settings rows after the first app start).

## Migrations

- `V1__initial_schema.sql`: tables, keys, constraints, and indexes.
- `V2__reference_data.sql`: role, category, safekeeping-arrangement, and matching-factor reference rows plus non-secret settings.
- `V3__token_revocation.sql`: revoked JWT identifier metadata, without storing bearer tokens or signing secrets.
- `V4__report_private_details_and_custody_policy.sql`: private found-item identifiers and configurable reporter custody permissions.
- `V5__reported_location_description.sql`: preserves reporter-entered locations when no canonical campus location exists.
- `V6__lost_recovery_history.sql`: records auditable lost-item recovery transitions.
- `V7__claim_workflow_constraints_and_responses.sql`: one-active-claim-per-claimant/item uniqueness and append-only claimant responses.
- `V8__matching_review_and_handover_workflows.sql`: immutable match snapshot fingerprints/review history, configurable match thresholds, one non-cancelled handover per item, and append-only handover status history.
- `V9__university_profiles_locations_and_staff.sql`: private university affiliation fields and verification metadata, verified campus-location status, the valuable-item flag, staff storage assignments, demonstration locations, and configurable valuable-item guidance.
- `V10__reliability_matching_and_notification_constraints.sql`: notification `dedupe_key` with a unique `(recipient_id, dedupe_key)` constraint, the `CHARACTERISTICS` matching factor and calibrated default weights, one-current-snapshot uniqueness via `current_pair_key`, retirement of legacy snapshots, and the `matching.reconciled_version` setting.
- `V11__visual_and_contextual_matching.sql`: adds the `IMAGE` matching factor (`Photo similarity`), sets the `rules-v3` algorithm version, recalibrates default weights to IMAGE 30 / CATEGORY 15 / NAME 15 / DESCRIPTION 15 / CHARACTERISTICS 15 / DATE 5 / LOCATION 5, adds `matching.weight.image`, and retires `rules-v3`-incompatible or below-threshold current snapshots for startup reconciliation.
- `V12__image_origin_and_default_provenance.sql`: adds `item_images.image_origin` (`USER_UPLOAD`/`DEFAULT`, default `USER_UPLOAD`) with a CHECK constraint and `(report_id, image_origin, uploaded_at)` index so genuine uploads are distinguished from system-created placeholders. Existing rows inherit `USER_UPLOAD`; `NONE` is represented by the absence of a display image row and derived in report responses.
- `schema.sql` and `seed.sql`: generated snapshots for the course deliverable. `schema.sql` combines all DDL migrations in numeric version order (V2 reference data excluded); `seed.sql` contains the V2 reference rows. Refresh both after editing migrations with:

  ```powershell
  python database/sync_snapshots.py
  ```

  (run from the repository root), then re-run the database checks.
- `demo_seed.sql`: opt-in, idempotent demonstration accounts and workflow data (`rules-v3` snapshots with seven factors, demo accounts under `@demo.lostfound.test`, user IDs 9001–9099). It is **not** a Flyway migration and must **never** be applied to production. See [`../docs/DEMO_DATA.md`](../docs/DEMO_DATA.md).

## Local database workflow

Run the local MySQL service with `docker compose up -d mysql`, then apply the canonical migrations
with `docker compose --profile migration run --rm migrate`. Load the optional demonstration data
with `docker compose --profile demo run --rm demo-seed` (disposable local/demo databases only).

### Database checks (no Docker required)

From the repository root:

```powershell
python -m unittest database.test_migrations
```

This runs **19 checks** covering migration ordering, `schema.sql`/`seed.sql` snapshot alignment,
V8–V12 additions (visual/contextual matching, image provenance, notification dedupe, claim/handover
uniqueness), required tables/foreign keys, state separation, the ERD/DFD alignment, and orphan-FK
rejection probes (7 probes rejected with MySQL error 1452 when run against MySQL). Verified 21
December 2026: 19/19 pass.

### Backend integration tests against MySQL

```powershell
docker compose --profile test run --rm backend-test
```

- The test profile includes a `test-db-init` service that runs before `backend-test` and executes
  `CREATE DATABASE IF NOT EXISTS lost_found_test ...; GRANT ALL PRIVILEGES ON lost_found_test.* TO
  '<MYSQL_USER>'@'%'; FLUSH PRIVILEGES;` against the MySQL service. This works on a fresh or
  existing MySQL volume without manual database creation.
- `backend-test` runs `mvn --batch-mode test` with
  `DB_URL=jdbc:mysql://mysql:3306/lost_found_test?...` and test-only storage directories
  `target/test-report-images` and `target/test-private-evidence`.
- The suite exercises schema/Flyway, seeded data, database connection, transaction rollback, claim
  uniqueness, handover uniqueness, report-image privacy and provenance, university verification,
  staff permissions, notification deduplication, current-match uniqueness, matching `rules-v3`, and
  demo-seed idempotency.
- **Never point tests at the live `lost_found` database.** The isolated `lost_found_test` database
  exists because demonstration rows intentionally include realistic match candidates that would
  pollute unfiltered integration-test results. Migrations are applied to the test database by the
  application/test configuration, not copied from development data.

For a non-Docker run (Java 21 + Maven on the host), create `lost_found_test` first through the
running MySQL container:

```powershell
docker compose exec mysql mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS lost_found_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; GRANT ALL PRIVILEGES ON lost_found_test.* TO 'lost_found_app'@'%'; FLUSH PRIVILEGES;"
```

then run `mvn test` in `backend/` with `DB_URL` pointing at the test database, `DB_USERNAME`,
`DB_PASSWORD`, `JWT_SECRET`, `BOOTSTRAP_ADMIN_SECRET`, `REPORT_IMAGE_DIRECTORY`, and
`CLAIM_EVIDENCE_DIRECTORY` set (see the root `README.md`).

## Accounts and seed data

The reference seed data does not create user accounts or passwords. The first administrator is
provisioned separately through the one-time `/api/v1/admin/bootstrap` endpoint; the operator
supplies the secret and chooses the password. The separate opt-in `demo_seed.sql` creates clearly
labelled demonstration accounts only.

## File storage and production notes

Claim evidence file bytes are stored outside MySQL in the application's private local evidence
directory (`CLAIM_EVIDENCE_DIRECTORY`, default `./private-evidence`; `/data/private-evidence` in
the production image). Report photos are stored outside MySQL in `REPORT_IMAGE_DIRECTORY` (default
`./report-images`; `/data/report-images` in the production image). The database stores only an
opaque generated key and validated metadata (SHA-256, media type, size, provenance). Default
placeholder illustrations are derived and never stored.

- Never serve either storage directory directly from a public web root. Evidence downloads always
  require the claimant or `ADMIN`/`STAFF` authorization and return `no-store`.
- Production must place both directories on persistent, private storage (named volumes in
  `compose.prod.yaml`, persistent disks on a PaaS, or private object storage) and back them up
  together with the MySQL database; database-only backups would leave image/evidence metadata
  pointing at missing files.
- Never load `demo_seed.sql` or demonstration accounts into production. See
  [`../docs/DEPLOYMENT.md`](../docs/DEPLOYMENT.md) for the production checklist and
  [`../docs/DEMO_DATA.md`](../docs/DEMO_DATA.md) for demonstration data.
