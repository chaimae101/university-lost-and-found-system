# Sample data

The repository includes a deterministic, idempotent sample-data seed at
`database/demo_seed.sql`. It is **not** applied by Flyway and is never loaded by
the normal application startup. Use it only on a disposable local or test
database.

The seed does not contain real students, staff, faculty, campus card numbers, or
university records. Accounts use the reserved user ID range `9001-9099` and the
`@demo.lostfound.test` email domain so they are easy to identify and remove.

## Local database vs test database vs E2E database

| Database (default name) | Compose profile / how it is created | What it is for | Sample seed? |
|---|---|---|---|
| `lost_found` | `migration` applies Flyway V1–V17; `docker compose --profile demo run --rm demo-seed` loads the sample rows | Local development, manual testing and screenshots | Yes, explicitly |
| `lost_found_test` | `test` profile: Compose `test-db-init` service drops and recreates it on every test run | The automated backend suite (`backend-test`) and `DatabaseFoundationTest` / `DemoSeedIntegrationTest` (the seed is applied inside a rolled-back transaction) | **Never** load `demo_seed.sql` into it from outside the suite; the realistic match candidates would pollute test expectations |
| `lost_found_e2e` | Created fresh for the live E2E run (21 Dec 2026, then V1–V16; current migrations are V1–V17), then `demo_seed.sql` loaded | `docs/testing/e2e/live_e2e.py` | Yes, isolated from both the development and test databases |

`database/demo_seed.sql` must **never** be applied to the production database
(`compose.prod.yaml` / `.env.production`). The production bundle ships without it.

## Load the sample data

Start MySQL and apply the current migrations plus the sample seed:

```powershell
docker compose --profile demo run --rm demo-seed
```

The `demo-seed` service is in the opt-in `demo` profile and is not started by the
normal `app`, `test`, or `migration` commands. It depends on the `migrate` service
completing successfully (Flyway V1–V17) and on the MySQL health check, then pipes
`database/demo_seed.sql` into the configured `MYSQL_DATABASE` (default
`lost_found`). The `test-db-init` service is in the `test` profile only.

The seed only deletes and recreates rows in its reserved identifier ranges:

- users `9001-9099`
- reports `8001-8099`
- match suggestions `7001-7099`
- claims `6001-6099`
- handovers `5001-5099`
- notifications `3001-3099`

Non-sample accounts, reports and workflow rows are left untouched, except that
any user claim attached to a sample found report in `8001-8099` would be removed
with its parent row; on a database containing real work, prefer the V16 wording
migration and avoid re-running the sample seed.

## Sample accounts

All six accounts use the same sample-only password:

```text
DemoPass!2026
```

| Email | Roles | Affiliation | Account status | Purpose |
|---|---|---|---|---|
| `demo.admin@demo.lostfound.test` | USER, ADMIN | Staff | Active | Account administration, verification, reference data, analytics, audit |
| `demo.staff@demo.lostfound.test` | USER, STAFF | Staff | Active | Moderation, claims, matches, handovers, custody workflow |
| `demo.teacher@demo.lostfound.test` | USER | Teacher | Active | Reporter and claimant journeys |
| `demo.student@demo.lostfound.test` | USER | Student | Active | Reporter, claimant, match journeys |
| `demo.student2@demo.lostfound.test` | USER | Student | Active | Second reporter, pending affiliation review |
| `demo.suspended@demo.lostfound.test` | USER | Student | Suspended | Suspension/reactivation testing |

These credentials are public sample values. They are not production credentials
and must not be reused for any deployed environment. Change or remove the sample
accounts before exposing the application outside an isolated local environment.

## What the seed contains

- Published lost and found reports across categories and generic campus
  locations. The calculus textbook with handwritten notes (`8009`) is published
  and publicly searchable (including by the word form `handwriting`) without
  exposing its private identifier; one pending moderation item (`8010`) and one
  rejected report (`8011`) remain for testing.
- Lost recovery history, report status history, found-item state history, and
  append-only custody events.
- Six `rules-v3` match suggestions (`7001-7006`) with all seven factor
  explanations (including photo similarity): two current eligible suggestions —
  confirmed backpack `7001` (score 84.23) and pending wallet `7002` (score 89.94) —
  plus historical snapshots for already recovered/returned items and a dismissed
  weak pair. The seed marks `rules-v3` as already reconciled
  (`matching.reconciled_version`) so startup does not replace these curated
  snapshots. Notifications that reference suggestions always point at a current
  eligible suggestion, and every seeded notification has a unique per-recipient
  dedupe key.
- Pending, approved and rejected claims with private submission text, a stored
  accepted claimant declaration (version `2026-12-v1`, typed full-name signature
  and acceptance time) and claim status history. No claim evidence files or
  report photos are seeded because binary files are not stored in MySQL.
- Scheduled and completed handovers with status history and collection
  instructions.
- Read and unread notifications for both ordinary users and administrators.
- Audit records and dated workflow events so the analytics charts, recovery rate,
  average recovery time and location breakdown are populated immediately.

The ten sample campus locations are deliberately marked `UNVERIFIED` in the
administrative location screen. Confirm or rename them for the university's
actual campus before using the deployment for real campus guidance.

## Reset options

Re-run the seed to reset only the sample rows:

```powershell
docker compose --profile demo run --rm demo-seed
```

To destroy the entire local database and start again:

```powershell
docker compose down -v
docker compose up -d mysql
docker compose --profile demo run --rm demo-seed
```

`docker compose down -v` permanently deletes the named MySQL volume, including
all non-sample data and uploaded-file metadata. It does not delete files in the
local `private-evidence/` or `report-images/` directories; remove those
directories separately only when you intentionally want to discard local
uploads.

## Safety notes

- Do not run this seed against a production database, and do not point the `demo`
  profile at the production `.env.production` file.
- Do not load this seed into the automated test database (`lost_found_test`).
  `DemoSeedIntegrationTest` applies it inside a rolled-back transaction instead.
- Do not copy the sample password or the seeded bcrypt hashes into a deployment.
- The sample property desk, collection points and valuable-item guidance are
  configurable settings; review them before using the deployment for real campus
  procedures.
- The seed has no private evidence files, report image files or JWTs. Account
  sessions must be created by logging in normally.
