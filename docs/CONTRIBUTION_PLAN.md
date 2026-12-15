# Contribution plan and responsibility mapping

Date: 2026-12-15

## Attribution status (important)

The user confirmed the agreed team responsibilities and member identities, but instructed that **all
commits for now must use `chaimae101 <chaimaabouhas@gmail.com>`** and that no commits may be
attributed to the other members yet. Accordingly:

- Every commit in this repository is currently authored by `chaimae101 <chaimaabouhas@gmail.com>`.
- The counts below are a **contribution-planning view by responsibility area**, not Git authorship.
- Any later reassignment or co-authorship requires explicit per-member authorization/attestation;
  no commits are currently awaiting re-authoring automatically, but the non-Chaima planning counts
  remain unconfirmed authorship until the user authorizes identity use.

## Agreed responsibilities and file mapping

| Member | Agreed responsibilities | Primary files/directories |
|---|---|---|
| Chaima Abouhas | Team leader; Lost & Found management, item lifecycle, matching, ownership claims and recovery workflows | `backend/src/main/java/edu/university/lostfound/{matches,reports,claims,handovers,safekeeping,notifications,auth,security}/**`, backend integration wiring, `database/migrations/V10__*` coordination |
| Bouchra Ouakili | System analysis, requirements, SRS, architecture, database design, ERD, technical documentation | `database/migrations/**`, `database/schema.sql`, `database/seed.sql`, `database/demo_seed.sql`, `database/test_migrations.py` design contract, `docs/SRS/**`, `docs/system-design/**`, `docs/api/**`, `docs/DEMO_DATA.md`, `database/README.md`, `README.md` |
| Ilyass Ougaaddi | Frontend development, UI, dashboards, navigation, forms, API integration, presentation | `frontend/src/**`, `frontend/src/views/**`, `frontend/src/lib/photos.ts`, `frontend/src/assets/photos/**`, `docs/design/**`, `docs/PHOTO_CREDITS.md`, `docs/presentation/**` |
| Ghita Sadek | Software testing, QA, functional/API/integration/regression tests, bug tracking, test documentation | `backend/src/test/**`, `database/test_migrations.py`, `docs/testing/**`, `docs/testing/screenshots/**`, QA regression evidence |

## Reliability follow-up commit index (new work since `69a463a`)

All entries are authored by `chaimae101 <chaimaabouhas@gmail.com>`. Planning area is shown by the
section heading; it is not a Git-author attribution.

### Chaima — matching/lifecycle backend and team integration (3)

| Hash | Message |
|---|---|
| `18528ad` | `feat(matching): score item characteristics and word-form overlaps` |
| `8517936` | `fix(backend): make matching, notifications, search, and moderation reliable` |
| (this document) | `docs(contribution): record agreed responsibility mapping and planning counts` |

### Bouchra — database design, analysis, requirements, architecture and docs (11)

| Hash | Message |
|---|---|
| `0002cdc` | `feat(database): add matching, notification, and snapshot reliability constraints` |
| `81d4918` | `fix(demo): align demonstration reports, matches, and notifications with reliable rules` |
| `fe15769` | `docs(readme): describe reliable matching, moderation, notifications, and search` |
| `075d9c6` | `docs(demo): update demonstration content and notification consistency notes` |
| `e8749ba` | `docs(database): document V10 reliability constraints and clean test database guidance` |
| `389e7a0` | `docs(api): document reconciliation, dedupe, moderation, and search contracts` |
| `0fac34b` | `docs(api): finish moderation and match listing contract notes` |
| `5fc2979` | `docs(api): clarify moderation rejection and stale direct-access errors` |
| `da5995f` | `docs(requirements): update matching, moderation, notification, and QA criteria` |
| `bac8420` | `docs(design): document V10 reliability, scoring, and notification design` |
| `b79c4b8` | `docs(tracker): record final reliability hardening results and verification counts` |

### Ilyass — frontend navigation, imagery and frontend documentation (8)

| Hash | Message |
|---|---|
| `ebcd6e2` | `fix(frontend): point notification actions at exact related records` |
| `0a2dfc3` | `feat(frontend): open requested match suggestion from deep link` |
| `86d345c` | `feat(frontend): open requested claim from staff and claimant links` |
| `efcef23` | `feat(frontend): open requested owned report from notification links` |
| `d592eaf` | `chore(assets): replace mismatched book, glasses, key, and umbrella fallbacks` |
| `d5ee63b` | `feat(frontend): map item fallbacks to specific authentic photography` |
| `7aafd69` | `docs(photos): credit updated local item photography` |
| `107c930` | `docs(frontend): record deep-link navigation and updated item photography` |

### Ghita — tests, QA regression evidence and test documentation (9)

| Hash | Message |
|---|---|
| `a87af6d` | `test(matching): cover characteristics, thresholds, stale rows, and concurrency` |
| `96d4e0d` | `test(notifications): verify idempotent creation and database dedupe guard` |
| `a0cb9a7` | `test(reports): cover word-form search, expiry filtering, and recovered locks` |
| `54cb512` | `test(moderation): verify staff decisions, claim separation, and audit records` |
| `c512714` | `test(demo): verify seeded matches, factors, and notification dedupe consistency` |
| `1ca3b7b` | `test(database): verify V10 dedupe, current-snapshot, and factor schema` |
| `2586bab` | `test(notifications): verify duplicate events are not pushed twice over WebSocket` |
| `e4ad707` | `docs(qa): add reliability verification checklist and observed evidence` |
| `ead7399` | `docs(testing): update test report with 74-test reliability results and bug resolutions` |

## Contribution-planning counts across the whole repository (56 commits after this commit)

This table maps earlier and new commits to the agreed responsibility areas as a planning view. The
actual Git author for every commit is `chaimae101 <chaimaabouhas@gmail.com>`.

| Planning area / member | Prior commits (through `69a463a`) | New reliability commits | Total planning count | Target |
|---|---:|---:|---:|---:|
| Chaima Abouhas | 10 | 3 | **13** | >=10 |
| Bouchra Ouakili | 11 | 11 | **22** | >=10 |
| Ilyass Ougaaddi | 3 | 8 | **11** | >=10 |
| Ghita Sadek | 1 | 9 | **10** | >=10 |
| **Total** | **25** | **31** | **56** | **>=40** |

Earlier commit mapping examples: database/design foundations (`b7a9c2c`, tracker docs, `3301b5f`)
map to Bouchra; auth/report/matching/claims/notification/analytics backend foundations map to Chaima;
`c030c33`, `f5f80e0`, `69a463a` map to Ilyass; browser verification screenshots `9bf5ab9` and all new
test commits map to Ghita.

## Actual Git authorship table (as of this commit)

| Git author | Commits authored | Note |
|---|---:|---|
| `chaimae101 <chaimaabouhas@gmail.com>` | 56 | All commits, per explicit user instruction |
| Bouchra Ouakili | 0 | Identity not authorized for Git use yet |
| Ilyass Ougaaddi | 0 | Identity not authorized for Git use yet |
| Ghita Sadek | 0 | Identity not authorized for Git use yet |

## Verification snapshot

- Backend full suite: **74/74** passed on isolated `lost_found_test` (including 3 WebSocket tests).
- Migration/design checks: **17/17** passed.
- Frontend: `npm run build` passed; manual browser checks recorded in
  `docs/testing/RELIABILITY_QA.md`.
- Demo seed: applied with Compose; API verified for demo students (matches 200, no stale 409) and
  public search/private-data separation.
- Push: not performed; local branch remains ahead of `origin/main` pending final review/approval.
