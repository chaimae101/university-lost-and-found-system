# Database and migrations

MySQL 8.4/InnoDB is the approved relational database. Flyway migration scripts in `migrations/` are the source of truth. They are intended to run in version order and must not be edited after they have been applied to a shared database; follow-up changes belong in a new migration.

- `V1__initial_schema.sql`: tables, keys, constraints, and indexes.
- `V2__reference_data.sql`: role, category, safekeeping-arrangement, and matching-factor reference rows plus non-secret settings.
- `V3__token_revocation.sql`: revoked JWT identifier metadata, without storing bearer tokens or signing secrets.
- `V4__report_private_details_and_custody_policy.sql`: private found-item identifiers and configurable reporter custody permissions.
- `V5__reported_location_description.sql`: preserves reporter-entered locations when no canonical campus location exists.
- `V6__lost_recovery_history.sql`: records auditable lost-item recovery transitions.
- `V7__claim_workflow_constraints_and_responses.sql`: one-active-claim-per-claimant/item uniqueness and append-only claimant responses.
- `V8__matching_review_and_handover_workflows.sql`: immutable match snapshot fingerprints/review history, configurable match thresholds, one non-cancelled handover per item, and append-only handover status history.
- `V9__university_profiles_locations_and_staff.sql`: private university affiliation fields and verification metadata, verified campus-location status, the valuable-item flag, staff storage assignments, demonstration locations, and configurable valuable-item guidance.
- `V10__reliability_matching_and_notification_constraints.sql`: notification `dedupe_key` with a unique `(recipient_id, dedupe_key)` constraint, the `CHARACTERISTICS` matching factor and calibrated default weights (`rules-v2`), one-current-snapshot uniqueness via `current_pair_key`, retirement of legacy snapshots, and the `matching.reconciled_version` setting.
- `schema.sql` and `seed.sql`: generated snapshots for the course deliverable. `schema.sql` combines DDL migrations in numeric version order; `seed.sql` contains V2 reference rows. Refresh them with `python database/sync_snapshots.py` from the repository root.
- `demo_seed.sql`: opt-in, idempotent demonstration accounts and workflow data. It is not a Flyway migration and must never be applied to production. See `docs/DEMO_DATA.md`.

Run the local MySQL service with `docker compose up -d mysql`, then apply the canonical migrations with `docker compose --profile migration run --rm migrate`. Load the optional demonstration data with `docker compose --profile demo run --rm demo-seed`. Run `docker compose --profile test run --rm backend-test` to exercise the schema, seeded data, database connection, transaction rollback, claim uniqueness, handover uniqueness, report-image privacy, university verification, staff permissions, notification deduplication, current-match uniqueness, and demo-seed idempotency. Use a clean test database (for example by overriding `MYSQL_DATABASE=lost_found_test` in the shell environment) because demonstration rows intentionally include realistic match candidates that can appear in unfiltered integration-test results.

The reference seed data does not create user accounts or passwords. The first administrator is provisioned separately through the tested one-time `/api/v1/admin/bootstrap` endpoint; the operator supplies the secret and chooses the password. The separate opt-in `demo_seed.sql` creates clearly labelled demonstration accounts only.

Claim evidence file bytes are stored in the application’s private local evidence directory, not in MySQL or a public web root. The database stores an opaque generated key and validated metadata. Production deployment must replace local storage with durable private object storage and retain authorization on downloads.
