# Database and migrations

MySQL 8.4/InnoDB is the approved relational database. Flyway migration scripts in `migrations/` are the source of truth. They are intended to run in version order and must not be edited after they have been applied to a shared database; follow-up changes belong in a new migration.

- `V1__initial_schema.sql`: tables, keys, constraints, and indexes.
- `V2__reference_data.sql`: role, category, safekeeping-arrangement, and matching-factor reference rows plus non-secret settings.
- `schema.sql` and `seed.sql`: generated snapshots for the course deliverable. Refresh them with `python database/sync_snapshots.py` from the repository root.

Run the local MySQL service with `docker compose up -d mysql`, then apply the canonical migrations with `docker compose --profile migration run --rm migrate`. Run `docker compose --profile test run --rm backend-test` to exercise the schema, seeded data, database connection, transaction rollback, and handover uniqueness tests. These checks passed on MySQL 8.4.13 using the isolated `lost_found_clean_verification` schema.

The seed data does not create user accounts or passwords. The initial administrator is provisioned separately through a one-time setup flow after the backend is implemented.
