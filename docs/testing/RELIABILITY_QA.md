# Reliability QA verification checklist

Date: 2026-12-15
Scope: reported matching, notification, navigation, homepage, imagery, and moderation reliability
issues. This sheet records how each issue was reproduced/checked and what was observed after the
fixes. Automated coverage is summarised in [`TEST_REPORT.md`](TEST_REPORT.md).

## 1. Environment and data

- Disposable demo database: `lost_found` migrated to Flyway V10 and reset with
  `docker compose --profile demo run --rm demo-seed`.
- Automated suite database: isolated `lost_found_test` (`$env:MYSQL_DATABASE = 'lost_found_test'`)
  so demo candidates do not alter test expectations.
- API + demo accounts: `DemoPass!2026`; student `demo.student@demo.lostfound.test`, second student
  `demo.student2@demo.lostfound.test`, staff `demo.staff@demo.lostfound.test`, admin
  `demo.admin@demo.lostfound.test`.
- SPA run through Vite dev proxy (`http://localhost:5173` → API `http://localhost:8080`).

## 2. Issue-by-issue verification

| # | Reported symptom | Check performed | Observed after fix | Result |
|---|---|---|---|---|
| 1 | Matches tab returned `409 MATCH_SUGGESTION_STALE` for demo student and hid real matches | Logged in via API as `demo.student` and `GET /api/v1/matches`; opened `/me/matches?suggestion=7001` in browser | `200` with 2 current suggestions (`7002` score 92.96 wallet; `7001` score 81.96 backpack); drawer auto-opened suggestion 7001 (82, STRONG · CONFIRMED); no stale error | Pass |
| 2 | Matching quality / word-form / characteristic gaps | Published calculus textbook (`OTHER`) vs textbook (`DOCUMENTS`); published unrelated `OTHER` items; unit + integration tests | Textbook scored 81.25–82.50 (`STRONG`) with `CATEGORY_BROAD_MATCH` and `CHARACTERISTICS_MATCH`; unrelated textbook/water-bottle scored below 45 and created no suggestion or notification | Pass |
| 3 | Order/concurrency could miss valid matches | Concurrent publish test in `MatchingIntegrationTest`; found-first publish test; admin reconcile endpoint test | Exactly one current suggestion per pair; one notification per owner; found-first also creates suggestion; stale/recovered rows excluded without 409 | Pass |
| 4 | Duplicate notification records | Repeated claim/match events, duplicate SQL insert attempt, WebSocket duplicate-event test, demo seed checks | Unique `(recipient_id, dedupe_key)` rejects duplicate; repeated service calls return existing row; WebSocket pushes only first creation | Pass |
| 5 | "Open related record" did not open actual record | Browser `/me/notifications` as demo student | Links resolved to `/me/claims?claim=6004`, `/me/claims?claim=6002`, `/me/matches?suggestion=7001`; navigating to claim/match links auto-opened the specific drawer | Pass |
| 6 | Eligible calculus textbook missing from homepage / search | Browser home and `/?keyword=handwriting`; API `/api/v1/items?keyword=handwriting&size=50`; public detail `GET /api/v1/items/8009` | Home card list includes textbook first (`15 notices`); `handwriting` returns textbook 8009 and glasses 8007 (word form matches `handwritten`); public response contains no `DEMO PRIVATE` identifier; expired notices excluded by test | Pass |
| 7 | Inappropriate/mock item images | Inspected new fallback mapping and browser card images; rebuilt frontend | Textbook card shows `item-textbook.webp`; glasses/wallet/umbrella/keys/earbuds/USB/card-holder/hoodie mappings use downloaded local Unsplash/Pexels photos; user uploads still preferred | Pass |
| 8 | Moderation decisions, staff permissions, claim separation, state consistency | Staff/admin HTTP tests; student 403 checks; rejection without/with reason; claim approval/rejection flow; archive/expire while pending/reserved; recovered lost edit/withdraw | Staff reject without reason `400 MODERATION_REASON_REQUIRED`; reason persisted in history/notification; audit row `REPORT_MODERATED` actor staff; pending claim blocks archive `409 REPORT_HAS_ACTIVE_CLAIM`; approved reservation blocks expiry `409 ITEM_STATE_LOCKED`; claim approval `200`, item `RESERVED_FOR_COLLECTION`, claimant sees decision/reason; student admin call `403`; recovered lost edit/withdraw `409 REPORT_RECOVERED_LOCKED` | Pass |

## 3. Browser evidence notes

- Public home at `http://localhost:5173/` rendered 15 notices; first card
  `Calculus textbook with handwritten notes` used `/src/assets/photos/item-textbook.webp`.
- `http://localhost:5173/?keyword=handwriting` rendered 2 notices (calculus textbook and
  prescription glasses) with the expected fallback photos.
- After signing in as `demo.student@demo.lostfound.test`, `/me/notifications` showed claim and match
  notification links with exact query parameters.
- `/me/matches?suggestion=7001` and `/me/claims?claim=6004` auto-opened their drawers; no console
  errors were recorded beyond the expected pre-login anonymous `/api/v1/users/me` 401 bootstrap.
- `npm run build` passed after all frontend edits.

## 4. Residual QA risks

- Browser checks were performed manually through the in-app browser; no Playwright/Vitest suite is
  configured.
- The Vite dev server command is long-running; it was stopped by the harness timeout after browser
  verification, which does not affect the production build or API.
- Demo data is intentionally illustrative; do not treat seeded scores or photos as evidence of a
  real report.
