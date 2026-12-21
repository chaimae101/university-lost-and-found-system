# Demonstration data

The repository includes a deterministic, idempotent demonstration seed at
`database/demo_seed.sql`. It is **not** applied by Flyway and is never loaded by
the normal application startup. Use it only on a disposable local or
demonstration database.

The seed does not contain real students, staff, faculty, campus card numbers, or
university records. Every account is labelled as a demonstration account and uses
the reserved user ID range `9001-9099`.

## Load the demonstration data

Start MySQL and apply the current migrations plus the demo seed:

```powershell
docker compose --profile demo run --rm demo-seed
```

The `demo-seed` service depends on the `migrate` service and the MySQL health
check, so Flyway runs first and the seed is applied to the current schema. The
service is in the opt-in `demo` profile and is not started by the normal `app`,
`test`, or `migration` commands.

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
- Six `rules-v3` match suggestions with all seven factor explanations (including
  photo similarity): two current eligible suggestions (confirmed backpack `7001`
  and pending wallet `7002`) plus historical snapshots for already
  recovered/returned items and a dismissed weak pair. The seed marks `rules-v3`
  as already reconciled so startup does not replace these curated snapshots.
  Notifications that reference suggestions always point at a current eligible
  suggestion, and every seeded notification has a unique per-recipient dedupe
  key.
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

- Do not run this seed against a production database.
- Do not copy the demonstration password or the seeded bcrypt hashes into a
  deployment.
- Do not describe the demonstration property desk, collection points, or
  valuable-item guidance as official university procedures. They are
  configurable placeholders.
- The seed has no private evidence files, report image files, or JWTs. Account
  sessions must be created by logging in normally.
