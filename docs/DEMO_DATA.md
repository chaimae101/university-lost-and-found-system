# Demonstration data

The repository includes a deterministic, idempotent demonstration seed at
`database/demo_seed.sql`. It is **not** applied by Flyway and is never loaded by
the normal application startup. Use it only on a disposable local or
demonstration database.

The seed does not contain real students, staff, faculty, campus card numbers, or
university records. Every account is labelled as a demonstration account and uses
the reserved user ID range `9001-9099`.

## Demo database vs test database vs E2E database

| Database (default name) | Compose profile / how it is created | What it is for | Demo seed? |
|---|---|---|---|
| `lost_found` (demo database) | `migration` applies Flyway V1–V12; `docker compose --profile demo run --rm demo-seed` loads the demo rows | Local/manual demonstration and screenshots | Yes — explicitly |
| `lost_found_test` | `test` profile: Compose `test-db-init` service auto-creates it on a fresh or existing MySQL volume | The automated backend suite (`backend-test`) and `DatabaseFoundationTest` / `DemoSeedIntegrationTest` (the seed is applied inside a rolled-back transaction) | **Never** load `demo_seed.sql` into it from outside the suite — realistic demo candidates would pollute test expectations |
| `lost_found_e2e` | Created fresh for the live E2E run; Flyway V1–V12 applied, then `demo_seed.sql` loaded | `docs/testing/e2e/live_e2e.py` (72 checks, 21 Dec 2026) | Yes — isolated from both the demo and test databases |

`database/demo_seed.sql` must **never** be applied to the production database
(`compose.prod.yaml` / `.env.production`). The production bundle ships without it.

## Load the demonstration data

Start MySQL and apply the current migrations plus the demo seed:

```powershell
docker compose --profile demo run --rm demo-seed
```

The `demo-seed` service is in the opt-in `demo` profile and is not started by the
normal `app`, `test`, or `migration` commands. It depends on the `migrate` service
completing successfully (Flyway V1–V12) and on the MySQL health check, then pipes
`database/demo_seed.sql` into the configured `MYSQL_DATABASE` (default
`lost_found`). The `test-db-init` service is in the `test` profile only.

The seed only deletes and recreates rows in its reserved identifier ranges:

- users `9001-9099`
- reports `8001-8099`
- match suggestions `7001-7099`
- claims `6001-6099`
- handovers `5001-5099`
- notifications `3001-3099`

Non-demo accounts, reports, and workflow rows are left untouched. Re-running the
command is safe: the demo rows and their history are replaced with a fresh data
set.

## Demonstration accounts

All six accounts use the same demonstration-only password:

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
| `demo.suspended@demo.lostfound.test` | USER | Student | Suspended | Suspension/reactivation demonstration |

These credentials are public demonstration values. They are not production
credentials and must not be reused for any deployed environment. Change or remove
the demo accounts before exposing the application outside an isolated
demonstration environment.

## What the seed contains

- Published lost and found reports across categories and demonstration campus
  locations. The calculus textbook with handwritten notes (`8009`) is published
  and publicly searchable (including by the word form `handwriting`) without
  exposing its private identifier; one pending moderation item (`8010`) and one
  rejected report (`8011`) remain for demonstration.
- Lost recovery history, report status history, found-item state history, and
  append-only custody events.
- Six `rules-v3` match suggestions (`7001`–`7006`) with all seven factor
  explanations (including photo similarity): two current eligible suggestions —
  confirmed backpack `7001` (score 84.23) and pending wallet `7002` (score 89.94) —
  plus historical snapshots for already recovered/returned items and a dismissed
  weak pair. The seed marks `rules-v3` as already reconciled
  (`matching.reconciled_version`) so startup does not replace these curated
  snapshots. Notifications that reference suggestions always point at a current
  eligible suggestion, and every seeded notification has a unique per-recipient
  dedupe key.
- Pending, approved, and rejected claims with private submission text and
  claim status history. No claim evidence files or report photos are seeded
  because binary files are not stored in MySQL.
- Scheduled and completed handovers with status history and collection
  instructions.
- Read and unread notifications for both ordinary users and administrators.
- Audit records and dated workflow events so the analytics charts, recovery rate,
  average recovery time, and location breakdown are populated immediately.

The ten demonstration campus locations are deliberately marked `UNVERIFIED` in
the administrative location screen. Their names are generic NUIST-style
placeholders, not confirmed official campus names. An administrator should verify
or rename them before using the deployment for real campus guidance.

## Reset options

Re-run the seed to reset only the demonstration rows:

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
all non-demo data and uploaded-file metadata. It does not delete files in the
local `private-evidence/` or `report-images/` directories; remove those
directories separately only when you intentionally want to discard local
uploads.

## Safety notes

- Do not run this seed against a production database, and do not point the `demo`
  profile at the production `.env.production` file.
- Do not load this seed into the automated test database (`lost_found_test`).
  `DemoSeedIntegrationTest` applies it inside a rolled-back transaction instead.
- Do not copy the demonstration password or the seeded bcrypt hashes into a
  deployment.
- Do not describe the demonstration property desk, collection points, or
  valuable-item guidance as official university procedures. They are
  configurable placeholders.
- The seed has no private evidence files, report image files, or JWTs. Account
  sessions must be created by logging in normally.
