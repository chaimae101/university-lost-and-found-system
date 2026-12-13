# Test Report

## University Lost and Found Management System — The Found Desk

| Item | Value |
|---|---|
| Version | 1.1 |
| Date | 2026-12-12 |
| Environment | Windows host; Docker Desktop; `maven:3.9.12-eclipse-temurin-21`; MySQL 8.4; Node 24 / Vite 8 |
| Backend suite | **59 passed, 0 failed, 0 errors** |
| Migration/design checks | **16 passed** |
| Frontend build | **passed** (`vue-tsc` + Vite production build) |
| Browser verification | Core full-stack journeys, including report photos, university identity, staff/administrator route separation, live WebSocket toast, and 390/834/1280 responsive checks |

## 1. Test strategy

1. **Database contract tests** (`database/test_migrations.py`) verify migration ordering, table/ERD
   alignment, constraints, generated keys, history tables, seeded settings, and the V9 affiliation/
   location/staff schema additions.
2. **Backend integration tests** run against a real MySQL 8.4 schema and exercise HTTP auth, CSRF,
   roles, university verification, staff permissions, workflow transitions, concurrency, privacy,
   report images, notifications, WebSocket delivery, and the opt-in demo seed.
3. **Backend unit tests** isolate account rules and the rule-based match scorer.
4. **Frontend production build** type-checks the SPA and bundles it.
5. **Manual browser verification** runs the SPA against the real API for the primary journeys,
   including public/private separation, report photos, university profile, staff routes, and the live
   notification path.
6. **Regression discipline:** the full Maven suite is run on a clean schema before milestone pushes;
   the local database is reset after manual UI data creation so test assumptions remain valid.

## 2. Executed commands

```bash
python -m unittest database.test_migrations -v
docker compose config --quiet
docker compose --profile test run --rm backend-test
cd frontend && npm run build
```

Targeted runs:

```bash
docker compose --profile test run --rm backend-test mvn -Dtest=NotificationIntegrationTest test
docker compose --profile test run --rm backend-test mvn -Dtest=AdminInsightsIntegrationTest test
docker compose --profile test run --rm backend-test mvn -Dtest=AdminAccountIntegrationTest test
docker compose --profile test run --rm backend-test mvn -Dtest=NotificationWebSocketIntegrationTest test
docker compose --profile demo run --rm demo-seed
```

## 3. Automated suite summary

| Suite | Tests | Result |
|---|---:|---|
| `AdminInsightsIntegrationTest` | 3 | Pass |
| `AdminAccountIntegrationTest` | 2 | Pass |
| `AuthIntegrationTest` | 8 | Pass |
| `UserAccountServiceTest` | 6 | Pass |
| `ClaimAndSafekeepingIntegrationTest` | 5 | Pass |
| `DatabaseFoundationTest` | 9 | Pass |
| `DemoSeedIntegrationTest` | 1 | Pass |
| `HandoverIntegrationTest` | 5 | Pass |
| `MatchingIntegrationTest` | 4 | Pass |
| `RuleBasedMatchScorerTest` | 5 | Pass |
| `NotificationIntegrationTest` | 3 | Pass |
| `NotificationWebSocketIntegrationTest` | 2 | Pass |
| `ReportIntegrationTest` | 6 | Pass |
| **Total** | **59** | **Pass** |
| Migration/design checks | 16 | Pass |

Fresh schema metadata: 32 application tables and the V9 university/profile/staff additions. Seed
reference data: 3 roles, 6 categories, 3 storage arrangements, 10 demonstration locations marked
`UNVERIFIED`, 3 storage locations, 12 settings, matching thresholds 45/75, no users/reports/claims/
handovers. The opt-in `database/demo_seed.sql` is exercised in a rolled-back transaction and is
idempotent.

## 4. Functional test cases

The cases below combine automated integration coverage and manual browser verification. “Automated”
means an actual executed test; “browser” means the SPA was exercised against the real API. No result
is invented.

| ID | Case | Preconditions / steps | Expected | Actual | Result |
|---|---|---|---|---|---|
| FT-01 | Register a user | Open `/register`; submit name/email/password | 201, auto-login, redirected to My reports | As expected; header shows user | Pass |
| FT-02 | Duplicate email rejection | Register same email again | 400 validation/duplicate | Automated auth test covers duplicate | Pass |
| FT-03 | Login/logout and revocation | Login, access `/users/me`, logout, reuse token | Cookie session works; logout revokes token; old token rejected | Automated auth tests | Pass |
| FT-04 | Role denial | Signed-in non-admin opens admin route/API | 403 and UI guard redirects | Automated + browser | Pass |
| FT-05 | CSRF enforcement | POST without/invalid CSRF token | 403 | Auth integration tests | Pass |
| FT-06 | Create lost report | Submit lost form with public/private fields | 201 `SUBMITTED`; owner can view; private identifiers hidden publicly | Browser: notice 428 created | Pass |
| FT-07 | Create found report | Submit found form with arrangement | 201 `SUBMITTED`; custody policy applied | Browser: notice 429 created | Pass |
| FT-08 | Moderation publish | Admin publishes submitted notices | 204; public list/detail now include notices | Browser: both published; browse showed 2 cards | Pass |
| FT-09 | Public search/filter/pagination | Browse with kind/keyword/category/location/page | Matching page; no private fields | Automated + browser | Pass |
| FT-10 | Private claim submission | Claim published/available found item | 201 pending claim; owner sees private submission; other user cannot | Browser: claim #249; foreign drawer 404 in tests | Pass |
| FT-11 | Own report cannot be claimed | Claimant = found reporter | 409 | Automated claims test | Pass |
| FT-12 | Duplicate active claim | Submit two active claims for same claimant/item | Second 409; rejected claim can be resubmitted | Automated claims test | Pass |
| FT-13 | Claim approval conflict of interest | Claimant/report owner tries to review | 403 | Automated + browser (admin owned report) | Pass |
| FT-14 | Claim approval reserves item | Different admin approves | 200 `APPROVED`; item `RESERVED_FOR_COLLECTION`; notification created | Browser: second admin approved; status approved | Pass |
| FT-15 | Evidence upload/download privacy | Upload PNG/JPEG/PDF; download as owner/admin; foreign user denied | Valid file stored; invalid/oversize rejected; foreign 404/403 | Automated claims test | Pass |
| FT-16 | Match suggestion and explanation | Publish matching lost/found reports | Suggestion with score/factors; users see own only; private fields absent | Browser: score 100, factor chips; automated matching tests | Pass |
| FT-17 | Match dismissal privacy | User dismisses own suggestion | Hidden for that user only; other owner still sees | Automated matching test | Pass |
| FT-18 | Admin match review | Confirm pending suggestion with reason | `CONFIRMED`; review history; both owners notified; no claim/item change | Automated + notification tests | Pass |
| FT-19 | Safekeeping custody | Record deposit/transfer; read current custody/history | Append-only events; latest is current; invalid arrangement/time rejected | Automated claims/safekeeping + browser | Pass |
| FT-20 | Availability transition | Move `AWAITING_STORAGE`↔`AVAILABLE`; attempt direct reserved/returned | Allowed only for the two states; claim/handover own others | Automated claims test | Pass |
| FT-21 | Schedule collection | Approved claim, published/reserved item, future time | 201 `SCHEDULED`; claimant notified; one non-cancelled per item | Browser + automated handover test | Pass |
| FT-22 | Concurrent scheduling | Two admins schedule same item simultaneously | Exactly one 201, one 409; one scheduled row | Automated handover test | Pass |
| FT-23 | Cancel/reschedule | Cancel scheduled appointment with reason | `CANCELLED`; reservation retained; reschedule succeeds | Automated + browser | Pass |
| FT-24 | Complete handover | Different admin, valid time/notes | `COMPLETED`, item `RETURNED`, custody `COLLECTED`, notification | Browser + automated handover test | Pass |
| FT-25 | Concurrent completion | Two admins complete same handover | Exactly one 200, one 409 | Automated handover test | Pass |
| FT-26 | Notification inbox and ownership | List, unread count, foreign read/404, mark read/read-all | Private per recipient; idempotent; counts update | Automated notification + browser | Pass |
| FT-27 | Live WebSocket push | SPA connects; admin moderates report | HTTP 101; toast + unread badge within seconds, before polling | Browser verified; automated STOMP test | Pass |
| FT-28 | WebSocket auth rejection | Connect without token | Handshake rejected | Automated WebSocket test | Pass |
| FT-29 | Analytics | Read overview/breakdowns/activity | Correct aggregates; activity continuous; admin only | Automated insights + browser charts | Pass |
| FT-30 | Audit filters | Filter by action/resource/actor/date/pagination | Matching audit rows with actor names; invalid filters 400 | Automated + browser | Pass |
| FT-31 | Malformed/invalid requests | Invalid JSON, missing fields, invalid page/days | 400 with safe error; no stack trace | Automated validation tests | Pass |
| FT-32 | Database constraints | Invalid FK/check/duplicate generated keys | MySQL rejects; transaction rolls back | 10 database foundation/demo-seed tests | Pass |
| FT-33 | Report photo upload and preview | Owner uploads PNG/JPEG/WebP; SPA previews before save and on detail | 201 metadata; image appears in owner/public JSON; invalid file rejected | Automated report-image test + browser | Pass |
| FT-34 | Report photo access control | Anonymous requests unpublished image; stranger requests owner image; published image requested publicly | 404 before publication; owner/staff allowed; public image only after publication | Automated report-image test | Pass |
| FT-35 | Report photo limit and removal | Upload six images; delete one | Sixth rejected 409; delete 204; remaining images listed | Automated report-image test | Pass |
| FT-36 | Valuable-item workflow | Submit found report flagged valuable; publish; read public detail | Flag stored/displayed; guidance shown; no invented police procedure | Automated report-image test + browser | Pass |
| FT-37 | University identity privacy | Register with private ID/department; publish report | Owner/admin responses include fields; public responses never include ID/department/note | Automated account/report tests | Pass |
| FT-38 | Affiliation verification | Register with ID; admin verifies; user changes ID | Starts `UNVERIFIED`; admin can verify; identity change resets to `UNVERIFIED` | Automated account test | Pass |
| FT-39 | Staff grant/revoke and route split | Admin grants STAFF; re-login; access workflow and sensitive routes | Workflow 200; accounts/analytics/audit/settings 403; revoke restores 403 | Automated account test | Pass |
| FT-40 | Suspension/reactivation | Admin suspends with reason; user logs in; admin reactivates | Login 401 while suspended; 200 after reactivation; audit rows written | Automated account test | Pass |
| FT-41 | Demonstration seed | Run `demo-seed` twice on a clean schema | Fixed demo rows/relationships; bcrypt password matches; second run leaves same counts | Automated demo-seed test + Compose run | Pass |
| FT-42 | Recovery analytics | Complete recovery/handover workflow | Overview exposes recovered count/rate/avg days; location breakdown responds | Automated insights test | Pass |

## 5. Unit test coverage

| Unit suite | Cases |
|---|---|
| `UserAccountServiceTest` (6) | Registration/duplicate email, password hashing, login failures, role assignment, profile update, active-user rules |
| `RuleBasedMatchScorerTest` (5) | Category/title/description/time/location factors, thresholds/strength, explanation/score bounds |

## 6. Security and privacy checks

- Passwords are BCrypt hashes; no plaintext/hash/token appears in responses.
- JWT expiry, issuer, and revocation are validated.
- CSRF is required for state changes; missing token returns 403.
- Admin routes reject non-admins; operational staff routes require STAFF/ADMIN, while accounts,
  reference data, analytics, audit, matching settings, and safekeeping guidance remain ADMIN-only.
- Claim review and handover actions reject conflicted actors.
- Public item responses exclude private identifiers, reporter university identity, and evidence.
- Report images are public only for published reports; unpublished images require owner/staff/admin.
  Claim evidence downloads require owner/admin authorisation and use `no-store`.
- University IDs are unique, private, and never auto-verify an account; verification is an explicit
  administrator action and changing the ID/affiliation resets it.
- Notification access is per recipient; live WebSocket handshakes validate the same JWT.
- Audit summaries are generic; private claim text/evidence is not written to notifications or audit.
- `.env`, secrets, evidence, report images, `target/`, `node_modules/`, and `dist/` are excluded from Git.

## 7. Browser verification notes

Verified against the real API on `http://localhost:5173`:

1. Registration, automatic login, header state, and My reports.
2. Lost notice form → queue → admin moderation → public card.
3. Found notice form with finder-held arrangement → moderation → public detail.
4. Public browse with two cards, search filters, and private-field absence.
5. Claim submission from item detail; pending claim drawer and decision timeline.
6. Match card with score 100 and factor explanations.
7. Notification inbox, unread count, and read-all.
8. Second-administrator approval (first admin was conflict-blocked as report owner).
9. Handover scheduling and completion; item returned; success toast.
10. Safekeeping current custody/history and analytics charts (4 canvases, no page errors).
11. Audit table with 9 rows and actor/resource details.
12. Live WebSocket toast after moderation (HTTP 101 connection observed).
13. Report-photo upload from the owner session; public home thumbnail and item-detail gallery render
    through the authenticated image endpoint.
14. Valuable-item friendly guidance appears on the public detail without asserting an official police
    procedure.
15. Private university profile fields, pending verification state, and the “entering an ID does not
    verify” explanation.
16. Administrator account search/filter, private university identity, verification/suspension actions,
    and the role-split workspace tabs.
17. Staff session sees only Moderation/Claims/Matches/Handovers/Safekeeping; `/admin/accounts`
    redirects away and the backend returns 403 for sensitive APIs.
18. Administrator analytics shows recovery-rate/average-recovery-day metrics, reports by location, and
    five Chart.js canvases with no console errors.
19. Responsive spot checks at 390 px, 834 px, and 1280 px viewport widths for the public home and
    account-administration screens; mobile navigation, stacked filters, and table overflow behave as
    intended.

### 2026 visual redesign verification

The redesign was reviewed against the real API in the browser:

1. Public home at desktop/tablet/phone widths: hero collage, ticker, process cards, live stats,
   category photography, safety section, returned notices, and final CTA.
2. Public item detail at 390/834/1200 px: image fallback, status/facts, valuable-item guidance, and
   private claim panel.
3. Login and registration split-screen layouts, including the private university-ID explanation.
4. Student desk with live summary cards and notice thumbnails; report form with progress rail,
   photo drop zone, and sticky submission panel.
5. Admin analytics, accounts, moderation, claims, and safekeeping pages at desktop width; navy admin
   header, metric cards, charts, tables, and drawers.
6. Mobile admin accounts table shows the horizontal-scroll hint and remains usable.
7. Console checked on the redesigned public, student, and admin pages; no new page errors beyond the
   known pre-existing demo match-suggestion conflict documented below.
8. `npm run build` passes `vue-tsc` and Vite after the redesign.

## 8. Bug log

| ID | Severity | Description | Resolution | Status |
|---|---|---|---|---|
| BUG-01 | High | Personal match dismissal could still allow direct access to the suggestion | Corrected access check; regression test added | Fixed |
| BUG-02 | High | CSRF cookie scoped to `/api/v1` was unreadable by the SPA at `/register`, causing 403 on register/login | Scoped `XSRF-TOKEN` to `/`; verified login/register and reran the full suite | Fixed |
| BUG-03 | Medium | Handover completion rejected a future completion time | Expected validation; UI now defaults to current local time; test notes documented | Resolved/expected |
| BUG-04 | Medium | First admin could not review a claim on a report they owned | Expected conflict-of-interest rule; verified with a second administrator | Expected behaviour |
| BUG-05 | Low | Test database pollution from manual UI fixtures broke clean-schema assumptions | Reset local schema before final suite; manual verification isolated from regression evidence | Resolved operationally |
| BUG-06 | Low | Deprecated icon package warning | Switched to `@lucide/vue` | Fixed |
| BUG-07 | Low | TypeScript 7 conflicted with vue-tsc/Volar peer range | Pinned TypeScript 6.0.3; build passes | Fixed |
| BUG-08 | Medium | Demo seed has confirmed match suggestions whose lost reports are already recovered; `GET /api/v1/matches` returns `409 MATCH_SUGGESTION_STALE` for that demo dataset | Redesigned matches view shows a calm refresh notice instead of a raw error; a future demo-seed/backend cleanup should deactivate stale suggestions | Open — backend/demo-data follow-up |

Earlier development failures retained for honesty: Spring translated a MySQL CHECK error to
`UncategorizedSQLException` (assertion corrected); initial auth/import/context errors were fixed before
the first passing suite; RSA public-key retrieval retries in the Flyway runner were resolved for the
isolated Docker network only.

## 9. Coverage gaps and residual risks

- No automated frontend component/E2E suite; browser journeys are manual.
- A formal keyboard/screen-reader audit remains; desktop/tablet/mobile layout was spot-checked for the
  redesigned public, student, and admin screens, including the 390/834/1280 comparison.
- The public homepage uses category photography as an illustrative fallback when a report has no
  uploaded photo; this is decorative, not evidence of the actual item.
- The demo match-suggestion conflict in BUG-08 needs a future demo-seed/backend cleanup.
- No load/performance or 5xx fault-injection suite.
- Archive/expiry automation, OpenAPI generation, and cloud deployment are not implemented.
- The simple STOMP broker targets one API instance; horizontal scaling needs a broker relay/sticky
  sessions.
- Private evidence and report photos use local filesystem storage in development, not production
  object storage.
- Staff storage-location assignments are modelled in `staff_storage_locations` but enforcement is not
  location-scoped yet; staff currently receive general operational workflow access.
- Partner contribution and topic confirmation remain administrative dependencies.

## 10. Evidence index

- `docs/PROJECT_TRACKER.md` — milestone evidence, commands, decisions, and known gaps.
- `docs/api/API_REFERENCE.md` — request/response/status contracts.
- `docs/DEMO_DATA.md` — opt-in demonstration accounts, loading, and reset instructions.
- `docs/design/FRONTEND_REDESIGN.md` — 2026 visual direction, design system, new components, and known issues.
- `docs/PHOTO_CREDITS.md` — Unsplash sources, photographers, and licensing.
- `frontend/README.md` — SPA setup and verification notes.
- `docs/testing/screenshots/` — nine committed browser screenshots: four “before” views and five 2026 redesign views (home, browse, student desk, admin analytics, responsive comparison; synthetic data only).
- Backend reports: `backend/target/surefire-reports/` (generated, not committed).
- Database contract tests: `database/test_migrations.py`.
- The remaining final-submission task is a full screenshot sequence for the live demo/rehearsal; the
  core evidence pack is committed.
