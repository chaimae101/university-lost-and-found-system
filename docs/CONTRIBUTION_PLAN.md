# Contribution plan and responsibility mapping

Date: 2026-12-15

## Attribution and history rewrite status

The four-member attribution was explicitly approved by Chaima Abouhas (Team Leader) and the team.
Local Git history was rewritten on 2026-12-15 to update **author names and emails only** according to
the approved 56-commit mapping:

- Commit trees/contents, messages, ordering, parent relationships, author dates, and committer dates
  were preserved; only author name/email metadata changed.
- The total remains **56 commits**.
- The previous history is recoverable locally at backup branch
  `backup/pre-author-rewrite-20261215` (old HEAD `4385e62`) and the filter-branch backup ref
  `refs/original/refs/heads/main`.
- `origin/main` was not modified and nothing was pushed.
- Contribution-planning counts remain a **separate planning view by responsibility area**, not Git
  commit counts; actual Git authorship after the approved rewrite is shown below.

## Revised contribution-planning distribution

| Member | Contribution planning count | Responsibilities |
|---|---:|---|
| **Chaima Abouhas** | **20** | **Team Leader.** Leads team coordination, planning, integration, technical decision-making, and overall system reliability, while delivering substantial hands-on backend implementation across the matching engine, report lifecycle, claims, recovery workflows, notifications, and security. |
| **Bouchra Ouakili** | **13** | Leads requirements analysis, SRS authoring, system architecture, database design, ERD, and technical documentation, keeping design decisions and data contracts clear, traceable, and consistent. |
| **Ilyass Ougaaddi** | **12** | Leads frontend development, UI, responsive navigation, API integration, dashboards, and presentation assets, with a strong focus on usability and coherent end-to-end user journeys. |
| **Ghita Sadek** | **11** | Leads software testing and QA, functional/API/integration/regression coverage, defect investigation and tracking, and test documentation that protects release quality. |
| **Total** | **56** | |

**Planning check:** `20 + 13 + 12 + 11 = 56`; Chaima's planning count (20) is the highest among the
four members.

## Team Leader responsibilities (Chaima Abouhas)

As **Team Leader**, Chaima provides both leadership and substantial technical delivery:

- **Coordination and planning:** organises the work split, aligns milestones across analysis, database,
  backend, frontend, and QA, and keeps the team focused on reviewable deliverables.
- **Backend integration:** connects domain modules and services into a coherent Spring Boot API,
  coordinates cross-cutting changes, and resolves integration issues between reports, matching,
  claims, notifications, custody, and handovers.
- **Technical decisions:** guides architecture and implementation choices such as explainable
  rule-based matching, snapshot consistency, notification idempotency, moderation/auth safeguards,
  and transaction boundaries.
- **Overall system reliability:** owns reliability improvements including characteristic-aware
  scoring, threshold-only match persistence, post-commit recomputation, legacy snapshot
  reconciliation, duplicate-notification prevention, stale-safe listings, and state-consistency
  locks.
- **Hands-on implementation:** directly implements core backend areas — matching engine and
  reconciliation, report lifecycle and moderation consistency, claims and recovery workflows,
  notification delivery/deduplication, and security controls — rather than limiting the role to
  coordination.

## Agreed responsibilities and file mapping

| Member | Agreed responsibilities | Primary files/directories |
|---|---|---|
| **Chaima Abouhas** | Team leadership; backend integration; matching engine; report lifecycle; claims; recovery workflows; notifications; security; overall reliability | `backend/src/main/java/edu/university/lostfound/{matches,reports,claims,handovers,safekeeping,notifications,auth,security}/**`, backend integration wiring, `database/migrations/V10__*` coordination |
| **Bouchra Ouakili** | Requirements analysis, SRS, system architecture, database design, ERD, and technical documentation | `database/migrations/**`, `database/schema.sql`, `database/seed.sql`, `database/demo_seed.sql`, `database/test_migrations.py` design contract, `docs/SRS/**`, `docs/system-design/**`, `docs/api/**`, `docs/DEMO_DATA.md`, `database/README.md`, `README.md` |
| **Ilyass Ougaaddi** | Frontend development, UI, navigation, API integration, dashboards, and presentation | `frontend/src/**`, `frontend/src/views/**`, `frontend/src/lib/photos.ts`, `frontend/src/assets/photos/**`, `docs/design/**`, `docs/PHOTO_CREDITS.md`, `docs/presentation/**` |
| **Ghita Sadek** | Testing, QA, regression testing, bug tracking, and test documentation | `backend/src/test/**`, `database/test_migrations.py`, `docs/testing/**`, `docs/testing/screenshots/**`, QA regression evidence |

## New-work commit traceability index (31 reliability commits since `69a463a`)

This section indexes the 31 reliability follow-up commits already in Git history by technical area
for traceability only. The counts in these subsection headings are **new-work commit index counts**
(3 / 11 / 8 / 9), not the revised contribution-planning distribution above. Under the approved
history rewrite, each entry is authored by the member named in its section heading.

### Chaima — matching/lifecycle backend and team integration (3 new-work commits indexed)

| Hash | Message |
|---|---|
| `18528ad` | `feat(matching): score item characteristics and word-form overlaps` |
| `8517936` | `fix(backend): make matching, notifications, search, and moderation reliable` |
| `4385e62` | `docs(contribution): record agreed responsibility mapping and planning counts` |

### Bouchra — database design, analysis, requirements, architecture and docs (11 new-work commits indexed)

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

### Ilyass — frontend navigation, imagery and frontend documentation (8 new-work commits indexed)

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

### Ghita — tests, QA regression evidence and test documentation (9 new-work commits indexed)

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

## Contribution-planning verification

- **Total planning count:** 20 + 13 + 12 + 11 = **56**.
- **Highest planned contributor:** **Chaima Abouhas (20)**, reflecting the Team Leader role and
  substantial backend implementation responsibilities.
- **Separation from authorship:** planning counts describe intended responsibility contributions and
  do not alter, replace, or claim ownership of any Git commit.

## Actual Git authorship table (current rewritten history)

| Git author | Email | Commits authored |
|---|---|---:|
| Chaima Abouhas (Team Leader) | `chaimaabouhas@gmail.com` | **20** |
| Bouchra Ouakili | `ouakilibouchra@gmail.com` | **13** |
| Ilyass Ougaaddi | `ilyassougaaddi@gmail.com` | **12** |
| Ghita Sadek | `bouchrachra5@gmail.com` | **11** |
| **Total** | | **56** |

The rewrite updated author name/email metadata only; the committer field and dates were preserved
from the original history. The pre-rewrite history at `backup/pre-author-rewrite-20261215` had all 56
commits authored by `chaimae101 <chaimaabouhas@gmail.com>`.

## Verification snapshot

- Backend full suite: **74/74** passed on isolated `lost_found_test` (including 3 WebSocket tests).
- Migration/design checks: **17/17** passed.
- Frontend: `npm run build` passed; manual browser checks recorded in
  `docs/testing/RELIABILITY_QA.md`.
- Demo seed: applied with Compose; API verified for demo students (matches 200, no stale 409) and
  public search/private-data separation.
- Push: not performed; `origin/main` remains untouched at `9bf5ab9`. Local `main` contains the
  rewritten 56-commit history and has not been pushed.
