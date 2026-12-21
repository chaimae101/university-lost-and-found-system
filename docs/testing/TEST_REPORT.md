# Test Report

## University Lost and Found Management System — The Found Desk

| Item | Value |
|---|---|
| Version | 1.2 (reliability hardening) |
| Date | 2026-12-15 |
| Environment | Windows host; Docker Desktop; `maven:3.9.12-eclipse-temurin-21`; MySQL 8.4; Node 24 / Vite 8 |
| Backend suite | **74 passed, 0 failed, 0 errors** on a clean isolated test database (`lost_found_test`) |
| Migration/design checks | **17 passed** |
| Frontend build | **passed** (`vue-tsc` + Vite production build) |
| Browser verification | Core journeys plus reliability re-checks: homepage search/images, notification deep links, match drawer, claim drawer, clean console |

## 1. Test strategy

1. **Database contract tests** (`database/test_migrations.py`) verify numeric migration ordering,
   table/ERD alignment, constraints, generated keys, history tables, seeded settings, V9
   affiliation/location/staff additions, and V10 reliability constraints (notification dedupe key,
   current-pair uniqueness, characteristic factor, calibrated weights, reconciliation setting).
2. **Backend integration tests** run against a real MySQL 8.4 schema and exercise HTTP auth, CSRF,
   roles, university verification, staff permissions, workflow transitions, concurrency,
   order-independent matching, privacy, report images, notifications/deduplication, WebSocket
   delivery, moderation/audit, and the opt-in demo seed. The full suite is run against an isolated
   test database (`MYSQL_DATABASE=lost_found_test`) so realistic demonstration candidates do not
   pollute test counts.
3. **Backend unit tests** isolate account rules and the explainable rule-based match scorer.
4. **Frontend production build** type-checks the SPA and bundles it.
5. **Browser verification** runs the SPA against the real API for the primary journeys and the
   reliability fixes (homepage search and imagery, exact notification deep links, match/claim drawers,
   no console errors).
6. **Regression discipline:** the full Maven suite is run on a clean schema; demonstration data stays
   in the disposable demo database and is validated inside a rolled-back transaction by its own test.

## 2. Executed commands

```powershell
python -m unittest database.test_migrations -v
docker compose config --quiet
$env:MYSQL_DATABASE = 'lost_found_test'
docker compose --profile test run --rm backend-test mvn --batch-mode test
cd frontend; npm run build
docker compose --profile demo run --rm demo-seed
```

Targeted runs:

```powershell
docker compose --profile test run --rm backend-test mvn --batch-mode "-Dtest=RuleBasedMatchScorerTest" test
docker compose --profile test run --rm backend-test mvn --batch-mode "-Dtest=MatchingIntegrationTest,NotificationIntegrationTest,ReportIntegrationTest,ModerationWorkflowIntegrationTest" test
docker compose --profile test run --rm backend-test mvn --batch-mode "-Dtest=DemoSeedIntegrationTest" test
docker compose --profile test run --rm backend-test mvn --batch-mode "-Dtest=DatabaseFoundationTest" test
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
| `MatchingIntegrationTest` | 10 | Pass |
| `ModerationWorkflowIntegrationTest` | 2 | Pass |
| `NotificationIntegrationTest` | 4 | Pass |
| `NotificationWebSocketIntegrationTest` | 3 | Pass |
| `ReportIntegrationTest` | 7 | Pass |
| `RuleBasedMatchScorerTest` | 9 | Pass |
| **Total** | **74** | **Pass** |
| Migration/design checks | 17 | Pass |

Fresh schema metadata: 32 application tables through V10. V10 adds `notifications.dedupe_key`,
`uq_notifications_recipient_dedupe`, `match_suggestions.current_pair_key`,
`uq_match_current_pair`, the `CHARACTERISTICS` match factor, `matching.weight.characteristics`,
calibrated weights, and `matching.reconciled_version`. Reference seed data: 3 roles, 6 categories,
3 storage arrangements, 6 match factor types, 10 demonstration locations marked `UNVERIFIED`,
3 storage locations, 14 settings, matching thresholds 45/75, no users/reports/claims/handovers. The
opt-in `database/demo_seed.sql` is exercised in a rolled-back transaction and is idempotent.

## 4. Functional test cases

The cases below combine automated integration coverage and manual browser verification. "Automated"
means an actual executed test; "browser" means the SPA was exercised against the real API. No result
is invented.

| ID | Case | Preconditions / steps | Expected | Actual | Result |
|---|---|---|---|---|---|
| FT-01 | Register a user | Open `/register`; submit name/email/password | 201, auto-login, redirected to My reports | As expected; header shows user | Pass |
| FT-02 | Duplicate email rejection | Register same email again | 400 validation/duplicate | Automated auth test covers duplicate | Pass |
| FT-03 | Login/logout and revocation | Login, access `/users/me`, logout, reuse token | Cookie session works; logout revokes token; old token rejected | Automated auth tests | Pass |
| FT-04 | Role denial | Signed-in non-admin opens admin route/API | 403 and UI guard redirects | Automated + browser | Pass |
| FT-05 | CSRF enforcement | POST without/invalid CSRF token | 403 | Auth integration tests | Pass |
| FT-06 | Create lost report | Submit lost form with public/private fields | 201 `SUBMITTED`; owner can view; private identifiers hidden publicly | Automated + browser | Pass |
| FT-07 | Create found report | Submit found form with arrangement | 201 `SUBMITTED`; custody policy applied | Automated + browser | Pass |
| FT-08 | Moderation publish | Staff/admin publishes submitted notices | 204; public list/detail now include notices | Automated + browser | Pass |
| FT-09 | Public search/filter/pagination | Browse with kind/keyword/category/location/page | Matching page; no private fields | Automated + browser | Pass |
| FT-10 | Private claim submission | Claim published/available found item | 201 pending claim; owner sees private submission; other user cannot | Automated + browser | Pass |
| FT-11 | Own report cannot be claimed | Claimant = found reporter | 409 | Automated claims test | Pass |
| FT-12 | Duplicate active claim | Submit two active claims for same claimant/item | Second 409; rejected claim can be resubmitted | Automated claims test | Pass |
| FT-13 | Claim approval conflict of interest | Claimant/report owner tries to review | 403 | Automated + browser | Pass |
| FT-14 | Claim approval reserves item | Different staff/admin approves | 200 `APPROVED`; item `RESERVED_FOR_COLLECTION`; notification created | Automated + browser | Pass |
| FT-15 | Evidence upload/download privacy | Upload PNG/JPEG/PDF; download as owner/admin; foreign user denied | Valid file stored; invalid/oversize rejected; foreign 404/403 | Automated claims test | Pass |
| FT-16 | Match suggestion and explanation | Publish matching lost/found reports | Suggestion with score/factors; users see own only; private fields absent | Automated matching tests + browser | Pass |
| FT-17 | Match dismissal privacy | User dismisses own suggestion | Hidden for that user only; other owner still sees | Automated matching test | Pass |
| FT-18 | Admin match review | Confirm pending suggestion with reason | `CONFIRMED`; review history; both owners notified; no claim/item change | Automated + notification tests | Pass |
| FT-19 | Safekeeping custody | Record deposit/transfer; read current custody/history | Append-only events; latest is current; invalid arrangement/time rejected | Automated claims/safekeeping + browser | Pass |
| FT-20 | Availability transition | Move `AWAITING_STORAGE`→`AVAILABLE`; attempt direct reserved/returned | Allowed only for the two states; claim/handover own others | Automated claims test | Pass |
| FT-21 | Schedule collection | Approved claim, published/reserved item, future time | 201 `SCHEDULED`; claimant notified; one non-cancelled per item | Browser + automated handover test | Pass |
| FT-22 | Concurrent scheduling | Two admins schedule same item simultaneously | Exactly one 201, one 409; one scheduled row | Automated handover test | Pass |
| FT-23 | Cancel/reschedule | Cancel scheduled appointment with reason | `CANCELLED`; reservation retained; reschedule succeeds | Automated + browser | Pass |
| FT-24 | Complete handover | Different admin, valid time/notes | `COMPLETED`, item `RETURNED`, custody `COLLECTED`, notification | Browser + automated handover test | Pass |
| FT-25 | Concurrent completion | Two admins complete same handover | Exactly one 200, one 409 | Automated handover test | Pass |
| FT-26 | Notification inbox and ownership | List, unread count, foreign read/404, mark read/read-all | Private per recipient; idempotent; counts update | Automated notification + browser | Pass |
| FT-27 | Live WebSocket push | SPA connects; admin moderates report | HTTP 101; toast + unread badge within seconds, before polling | Automated STOMP test | Pass |
| FT-28 | WebSocket auth rejection | Connect without token | Handshake rejected | Automated WebSocket test | Pass |
| FT-29 | Analytics | Read overview/breakdowns/activity | Correct aggregates; activity continuous; admin only | Automated insights + browser charts | Pass |
| FT-30 | Audit filters | Filter by action/resource/actor/date/pagination | Matching audit rows with actor names; invalid filters 400 | Automated + browser | Pass |
| FT-31 | Malformed/invalid requests | Invalid JSON, missing fields, invalid page/days | 400 with safe error; no stack trace | Automated validation tests | Pass |
| FT-32 | Database constraints | Invalid FK/check/duplicate generated keys | MySQL rejects; transaction rolls back | Database foundation/demo-seed tests | Pass |
| FT-33 | Report photo upload and preview | Owner uploads PNG/JPEG/WebP; SPA previews before save and on detail | 201 metadata; image appears in owner/public JSON; invalid file rejected | Automated report-image test + browser | Pass |
| FT-34 | Report photo access control | Anonymous requests unpublished image; stranger requests owner image; published image requested publicly | 404 before publication; owner/staff allowed; public image only after publication | Automated report-image test | Pass |
| FT-35 | Report photo limit and removal | Upload six images; delete one | Sixth rejected 409; delete 204; remaining images listed | Automated report-image test | Pass |
| FT-36 | Valuable-item workflow | Submit found report flagged valuable; publish; read public detail | Flag stored/displayed; guidance shown; no invented police procedure | Automated report-image test + browser | Pass |
| FT-37 | University identity privacy | Register with private ID/department; publish report | Owner/admin responses include fields; public responses never include ID/department/note | Automated account/report tests | Pass |
| FT-38 | Affiliation verification | Register with ID; admin verifies; user changes ID | Starts `UNVERIFIED`; admin can verify; identity change resets to `UNVERIFIED` | Automated account test | Pass |
| FT-39 | Staff grant/revoke and route split | Admin grants STAFF; re-login; access workflow and sensitive routes | Workflow 200; accounts/analytics/audit/settings 403; revoke restores 403 | Automated account/moderation tests | Pass |
| FT-40 | Suspension/reactivation | Admin suspends with reason; user logs in; admin reactivates | Login 401 while suspended; 200 after reactivation; audit rows written | Automated account test | Pass |
| FT-41 | Demonstration seed | Run `demo-seed` twice on a clean schema | Fixed demo rows/relationships; bcrypt password matches; second run leaves same counts | Automated demo-seed test + Compose run | Pass |
| FT-42 | Recovery analytics | Complete recovery/handover workflow | Overview exposes recovered count/rate/avg days; location breakdown responds | Automated insights test | Pass |
| FT-43 | Characteristic and word-form matching | Publish calculus textbook (`OTHER`) against textbook (`DOCUMENTS`); publish unrelated `OTHER` items | Textbook is STRONG with `CHARACTERISTICS_MATCH` and `CATEGORY_BROAD_MATCH`; unrelated pair below threshold is neither persisted nor notified | Automated scorer + matching integration tests | Pass |
| FT-44 | Order-independent and stale-safe matching | Publish matching reports concurrently and found-first; simulate legacy fingerprint; reconcile on demand | One current suggestion and one notification per owner; stale rows never cause list 409; admin reconcile restores current snapshots | Automated matching integration tests | Pass |
| FT-45 | Notification deduplication | Repeat claim/match events; attempt duplicate insert; reseed demo data | One record per logical event; database unique constraint rejects duplicate key; demo notifications reference current eligible suggestions | Automated notification + demo-seed tests | Pass |
| FT-46 | Notification deep links | Open notifications for match, claim, and staff claim review | Links target exact record query and auto-open drawer; no stale-only notice | Automated API ownership tests + browser verification | Pass |
| FT-47 | Homepage visibility and private-data safety | Search `handwriting`/`calculus textbook with handwriting`; check expired report and private keyword | Active calculus textbook appears on homepage/search; private identifiers not exposed or searchable; expired notice excluded | Automated report/moderation tests + browser | Pass |
| FT-48 | Item fallback photography | Browse cards/detail for textbook, glasses, keys, umbrella, wallet, card holder, earbuds, USB, hoodie | Appropriate local authentic photos shown; uploaded photos remain preferred | `npm run build` + browser card/photo inspection | Pass |
| FT-49 | Staff moderation and claim separation | Staff rejects with/without reason; approves/rejects claims; student tries admin endpoints | Staff persisted decisions + status history + audit + notification; rejection reason required; students 403; submitting a claim does not change item state | Automated moderation integration test | Pass |
| FT-50 | State consistency locks | Archive/expire found item with pending claim/approved reserved item; edit/withdraw recovered lost notice | 409 conflict; original statuses preserved | Automated moderation + report tests | Pass |

## 5. Unit test coverage

| Unit suite | Cases |
|---|---|
| `UserAccountServiceTest` (6) | Registration/duplicate email, password hashing, login failures, role assignment, profile update, active-user rules |
| `RuleBasedMatchScorerTest` (9) | Full transparent six-factor score, category mismatch, containment name similarity, date window, characteristic/word-form textbook match, unrelated generic items below threshold, dates/locations as supporting signals, deterministic symmetric order, invalid kinds/zero weights |

## 6. Security and privacy checks

- Passwords are BCrypt hashes; no plaintext/hash/token appears in responses.
- JWT expiry, issuer, and revocation are validated.
- CSRF is required for state changes; missing token returns 403.
- Operational staff/admin workflow routes require `STAFF` or `ADMIN`; accounts, reference data,
  analytics, audit, matching settings, and safekeeping guidance remain `ADMIN`-only.
- Claim review and handover actions reject conflicted actors; student claim submission stays separate
  from staff decisions and cannot mutate item state.
- Moderation transitions lock the report row, require a rejection reason, write actor/reason status
  history and audit records, and cannot archive/expire items locked by active claims or reservation.
- Public item responses exclude private identifiers, reporter university identity, and evidence;
  public keyword search never searches private fields and excludes expired/recovered/returned-state
  rules as specified.
- Report images are public only for published reports; unpublished images require owner/staff/admin.
  Claim evidence downloads require owner/admin authorisation and use `no-store`.
- University IDs are unique, private, and never auto-verify an account; verification is an explicit
  administrator action and changing the ID/affiliation resets it.
- Notification access is per recipient; the WebSocket handshake validates the same JWT; per-recipient
  dedupe keys and the unique index prevent duplicate inbox records at the database root.
- Audit summaries are generic; private claim text/evidence is not written to notifications or audit.
- `.env`, secrets, evidence, report images, `target/`, `node_modules/`, and `dist/` are excluded from Git.

## 7. Browser verification notes

Verified against the real API on `http://localhost:5173`:

1. Registration, automatic login, header state, and My reports.
2. Lost/found notice creation, moderation, public browse/detail, and private claim submission.
3. Match suggestion explanations, personal dismissal, and admin match review.
4. Notification inbox, unread count, read-all, second-administrator claim approval, collection
   scheduling/completion, safekeeping custody, analytics charts, audit filters, and live WebSocket
   toast.
5. Report-photo upload, valuable-item guidance, university affiliation/verification, staff route
   separation, and responsive checks at 390/834/1280 px.
6. **Reliability follow-up (2026-12-15):** homepage shows `Calculus textbook with handwritten notes`
   with the new `item-textbook.webp` fallback; `/ ?keyword=handwriting` returns the textbook and
   prescription glasses using their updated fallback images; public responses do not leak private
   identifiers. Logged in as `demo.student@demo.lostfound.test`, `/me/notifications` links point to
   `/me/claims?claim=6004` and `/me/matches?suggestion=7001`; visiting those links auto-opened the
   claim and suggestion drawers (claim 6004 REJECTED, suggestion 7001 STRONG/CONFIRMED). Console errors
   were limited to the expected anonymous `/api/v1/users/me` 401 bootstrap check before login.
7. `npm run build` passes `vue-tsc` and Vite after all frontend changes.

## 8. Bug log

| ID | Severity | Description | Resolution | Status |
|---|---|---|---|---|
| BUG-01 | High | Personal match dismissal could still allow direct access to the suggestion | Corrected access check; regression test added | Fixed |
| BUG-02 | High | CSRF cookie scoped to `/api/v1` was unreadable by the SPA at `/register`, causing 403 on register/login | Scoped `XSRF-TOKEN` to `/` | Fixed |
| BUG-03 | Medium | Handover completion rejected a future completion time | Expected validation; UI defaults to current time | Resolved/expected |
| BUG-04 | Medium | First admin could not review a claim on a report they owned | Expected conflict-of-interest rule | Expected behaviour |
| BUG-05 | Low | Test database pollution from manual UI fixtures broke clean-schema assumptions | Isolated clean test database (`lost_found_test`) documented and used | Resolved operationally |
| BUG-06 | Low | Deprecated icon package warning | Switched to `@lucide/vue` | Fixed |
| BUG-07 | Low | TypeScript 7 conflicted with vue-tsc/Volar peer range | Pinned TypeScript 6.0.3 | Fixed |
| BUG-08 | High | Demo seed confirmed suggestions pointed at recovered/returned reports and stale fingerprints; `GET /api/v1/matches` returned `409` for the whole Matches tab | V10 retires legacy snapshots and adds current-pair uniqueness; startup/admin reconciliation restores current snapshots; read validation no longer fails on legacy fingerprints; seed marks historical rows non-current and links notifications only to current eligible suggestions; tests added | Fixed |
| BUG-09 | High | Suggestions below the potential threshold were persisted and created `MATCH_SUGGESTED` notifications for invisible matches | Recompute persists/notifies only scores at or above the configured minimum threshold; regression tests assert no rows/notifications for unrelated pairs | Fixed |
| BUG-10 | High | Concurrent or differently ordered report publication could miss valid matches; entire match list failed if one row was stale | Post-commit `READ_COMMITTED` recomputation, one-current-pair uniqueness, stale-row filtering, startup/manual reconciliation; concurrency/order tests added | Fixed |
| BUG-11 | High | Notification rows had no uniqueness guard; retries or repeated events could insert duplicates | V10 `dedupe_key` + unique `(recipient_id, dedupe_key)`, idempotent repository insert, event-based keys, push only on first creation; tests added | Fixed |
| BUG-12 | Medium | "Open related record" navigated to generic lists rather than the actual report/claim/suggestion | Event-aware deep links plus query-driven auto-open in matches, claims, admin claims, and my reports views | Fixed |
| BUG-13 | Medium | Homepage/public browse missed word variants (`handwriting` vs `handwritten`) and did not filter expired notices | Token/prefix public search over public fields only; expires_at filter in search/detail; tests + browser check | Fixed |
| BUG-14 | Medium | Fallback item images were mismatched or inappropriate (business books, sunglasses, price-tag key wall, memorial-hall umbrella, coin purse) | Replaced/added authentic local Unsplash/Pexels WebP photos and precise title/category mapping; credits updated | Fixed |
| BUG-15 | Medium | Moderation transitions were not row-locked, rejection reason was optional server-side, and archiving/expiring could conflict with active claims; recovered lost notices stayed editable | Row lock, required rejection reason, claim/reservation guards, recovered locks, explicit audit summaries; staff/claim/audit tests added | Fixed |

## 9. Coverage gaps and residual risks

- No automated frontend component/E2E suite; browser journeys remain manual (build type-checks the SPA).
- A formal keyboard/screen-reader audit remains; desktop/tablet/mobile layout spot checks exist.
- Category/item fallback photographs are illustrative when a report has no uploaded photo; they are
  not evidence of the actual item, and user uploads always take precedence.
- No load/performance or 5xx fault-injection suite.
- Archive/expiry automation and OpenAPI generation remain unimplemented.
- The simple STOMP broker targets one API instance; horizontal scaling needs a broker relay/sticky
  sessions.
- Private evidence and report photos use local filesystem storage in development, not production
  object storage.
- Staff storage-location assignments are modelled in `staff_storage_locations` but enforcement is not
  location-scoped yet; staff currently receive general operational workflow access.
- Git author identity for new commits remains `chaimae101 <chaimaabouhas@gmail.com>` pending explicit
  per-member authorization; the contribution-planning distribution in `docs/CONTRIBUTION_PLAN.md` is
  a planning view kept separate from actual Git authorship, not an authorship reassignment.

## 10. Evidence index

- `docs/PROJECT_TRACKER.md` — milestone evidence, commands, decisions, and known gaps.
- `docs/CONTRIBUTION_PLAN.md` — agreed responsibility mapping and commit-tracking plan.
- `docs/api/API_REFERENCE.md` — request/response/status contracts.
- `docs/PHOTO_CREDITS.md` — updated local photography sources and licenses.
- `docs/DEMO_DATA.md` — seeded accounts and current demonstration content.
