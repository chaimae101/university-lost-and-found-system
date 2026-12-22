# Frontend visual redesign — The Found Desk 2026

## Direction

The redesign moves the SPA away from a warm, minimal admin template and toward a colourful
university editorial platform. The references were:

- Wix **WellWell** (`wh-1032`): oversized colour-block typography, rounded panels, playful
  navigation, and a bold cream/maroon/lavender palette.
- Wix **CogniBloom Collective** (`wh-1357`): a calm sage field, giant display type, a dotted
  editorial card, and a friendly organisation identity.
- The supplied Pinterest references: a collage of lost personal objects on black (strong cut-out
  energy, coral/lime/lavender accents, sticker-like labels) and a documentary storage-room image
  full of tagged belongings (authentic, human, behind-the-scenes).

The result keeps the Found Desk's calm privacy story but gives it a more youthful, photographic,
and intentionally composed identity.

## Design system

- **Palette:** deep navy `#111936`, cobalt `#2457e6`, warm cream `#fff7e7`, coral `#ff6b4a`,
  lime `#c9f36b`, lavender `#cbb8ff`, sky `#dce9ff`, and mint for success states.
- **Type:** Bricolage Grotesque for display/headings, DM Sans for UI/body, Instrument Serif italic
  for the emotional accent line.
- **Shape language:** large rounded panels, thick navy outlines, offset coral/lime shadows,
  sticker chips, dotted rules, and occasional rotated photo frames.
- **Layout:** editorial split heroes, overlapping photo collages, colour-block process cards,
  image-led item cards, dense but readable admin tables, and a dark navy admin header panel.
- **Motion:** route fade/slide, scroll reveal with a safe fallback, count-up statistics, image zoom,
  hover lifts, drawer slide-in, toast transitions, and reduced-motion support.
- **No new runtime dependency was needed.** The existing Vue transition system and CSS handle the
  motion; a small `IntersectionObserver` directive and a count-up component were added.

## Redesigned areas

- Public homepage: hero collage, ticker, process story, live notice discovery, live stats,
  category photography, private-by-design section, recently returned notices, final CTA.
- Site header/footer and mobile navigation.
- Login and registration split-screen experiences.
- Student desk: welcome hero, live summary cards, notice thumbnails, tabs, match/claim/collection/
  notification states, match cards with score dials and strongest-factor chips, accessible match
  drawer and score breakdown.
- Report create/edit: guided progress rail, photo-first upload panel with provenance labels,
  colour-coded sections, sticky submission panel.
- Public item detail: photographic fallback, clearer status/facts, private claim panel.
- Admin: dark information header, metric cards, charts in the new palette with `<details>` data
  tables, account tables, moderation/claims/matches/handovers/safekeeping panels, accessible
  drawers and timelines.
- Responsive states at desktop, tablet, and phone widths.

## Frontend files

- `frontend/src/redesign.css` — the new visual system, component overrides, motion, and responsive
  rules. Loaded after the legacy stylesheet so existing component markup keeps working.
- `frontend/src/directives/reveal.ts` — scroll reveal with reduced-motion and timer fallback.
- `frontend/src/components/CountUp.vue` — accessible, reduced-motion-aware statistic animation.
- `frontend/src/lib/photos.ts` — local category/item photo mapping and fallbacks.
- `frontend/src/lib/format.ts` — display helpers plus `utcToLocalInput` / `localInputToUtc` for
  timezone-safe report editing.
- `frontend/src/lib/api.ts` — same-origin Axios client with `withCredentials` and
  `withXSRFToken: true`; normalized `ApiError`; 401 handler hook.
- `frontend/src/assets/photos/` — downloaded, locally stored, optimised WebP photography.
- `frontend/src/assets/fonts/` — locally stored Bricolage Grotesque, DM Sans, and Instrument Serif.
- `frontend/src/test/` — Vitest unit/component specs (12 files, 56 tests).

## Photography and image provenance

All images are authentic photographs from Unsplash and Pexels, downloaded and stored locally, then
converted to WebP. No AI-generated images were used. Full photographer/source/licence details are in
[`docs/PHOTO_CREDITS.md`](../PHOTO_CREDITS.md); software/library attributions are in
[`docs/THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md).

The reliability follow-up replaced mismatched fallbacks (business-book stack, sunglasses, shop key
display, memorial-hall umbrella, coin purse with keys) with appropriate local photography for
textbooks, eyeglasses, single/sets of keys, a left-behind umbrella, wallets, card holders, earbuds,
USB drives, and hoodies. User-uploaded report photos always take precedence; fallbacks remain
illustrative only.

Photo provenance (V12 + SPA): the backend distinguishes uploaded photos (`USER_UPLOAD`) from
system placeholders (`DEFAULT`) with `item_images.image_origin`. `DEFAULT` placeholder rows never
earn photo-matching points, and the SPA labels placeholder photography so a fallback is not mistaken
for evidence of the real item. Uploaded photos show on cards/detail, and the SPA surfaces the
seven-factor breakdown (including photo similarity) with `rules-v3` explanations.

## Reliability follow-up

- Notification "Open related record" links deep-link to the exact related suggestion, claim,
  staff claim review, owned report, or handover item, and those views auto-open the referenced
  record from the query string.
- The Matches page no longer depends on a stale-data workaround; backend fixes exclude stale rows
  and reconcile legacy snapshots, while the SPA still handles a no-longer-current direct link
  gracefully.
- Homepage search benefits from backend word-form/prefix tolerant public search, so public items such
  as a calculus textbook with handwritten notes are discoverable without exposing private fields.
- Matching factor chips show the strongest contributors first with one-decimal point values
  (`formatScore` shows whole scores as integers and fractional scores with one decimal).
- Admin detail-open errors are now visible on the page (M-1), partial report-photo batch uploads keep
  their successful files (M-2), cancelling the account verification prompt no longer sends a PATCH
  (M-3), and a 401 clears the session and redirects to login while failed bootstrap stays retryable
  (M-4).
- Drawers use `role="dialog"`, `aria-modal="true"`, an accessible label, move focus inside on open,
  close on Escape, and restore focus to the trigger.
- Charts render an explicit empty state instead of an empty canvas, destroy the chart when data
  becomes empty, and expose a readable `<details>` data table next to every chart.

## Verification (23 December 2026)

- **Scale:** **22 views / 24 routes** in `frontend/src/views/` and `frontend/src/router/index.ts`.
- **Unit/component tests:** Vitest 5.1.2 + `@vue/test-utils` 2.6 + jsdom 31 — **12 test files, 56
  tests pass** (`npm test`):
  - `format.spec.ts` (8) — timezone round-trips (UTC, `Europe/Moscow` UTC+3, `America/New_York` UTC−5), sub-second display with second precision, display helpers.
  - `matches.spec.ts` (4) — `formatScore`, `topFactors`.
  - `api.spec.ts` (8) — client config (same-origin, credentials, CSRF header mirroring), error normalization, 401 handler, non-Axios passthrough.
  - `auth.spec.ts` (6) — bootstrap success/401/network retry, shared in-flight request, `clearSession`, login/logout.
  - `AdminAccountsView.spec.ts` (3) — prompt cancel sends no PATCH, confirm sends PATCH, blank note.
  - `AdminModerationView.spec.ts` (2) — publish checks and review context rendering.
  - `CustodyPanel.spec.ts` (4) — current custody, previous-to-new history, availability explanations and blocked manual changes.
  - `ItemDetailView.spec.ts` (2) — claim declaration and photo provenance display.
  - `ReportImageManager.spec.ts` (5) — partial batch upload keeps successes, invalid type continues, all-success emission, re-moderation notice for published reports, five-photo limit.
  - `MyMatchesView.spec.ts` (5) — top factors + decimals, drawer dialog/aria-modal/Escape/focus restore, empty/error/loading states.
  - `ChartPanel.spec.ts` (4) — empty state, custom empty message, data table, destroys chart on empty.
  - `ReportEditView.spec.ts` (5) — local display, exact UTC instant preserved when unchanged, edited local time converted to UTC, published-report re-moderation notice, found-report storage-location prefill, load error state.
- **Type check:** `npm run typecheck` (`vue-tsc --noEmit`) passes.
- **Build:** `npm run build` passes (Vite 8 production build).
- **Real-browser checks in Chromium (21 Dec 2026, isolated demo-seeded E2E database):**
  - Guest home rendered without console errors; the only API error was the expected guest
    `/api/v1/users/me` 401 probe.
  - Admin login through the UI succeeded; logout worked.
  - Notifications "Mark all read" sent `POST /api/v1/notifications/read-all` through Axios and
    returned **200** with the CSRF guard active.
  - Admin analytics rendered **8 metric cards, 5 chart canvases, 5 `<details>` data tables, and 0
    empty charts**.
  - Admin match review drawer exposed `role="dialog"`, `aria-modal="true"`, label "Match review
    details", moved focus inside, and closed on Escape.
  - Login as the E2E user and the user desk pages rendered.
- **Screenshots:** 21 fresh viewport screenshots in
  `docs/testing/screenshots/final-2026-12-21/` (`01-home-guest.png` … `21-user-claims.png`); the 9
  older screenshots (Dec 2026, pre-V12) remain in `docs/testing/screenshots/`. See
  `docs/testing/screenshots/README.md` for the file-by-file descriptions.
- **Published-report re-moderation notice (22 Dec 2026):** the edit view shows a notice when a
  report is `PUBLISHED`, updates the local status to `IN_REVIEW` when photos change, and tells the
  owner when a save or photo change returns the report to moderation. Covered by `ReportEditView.spec.ts` and `ReportImageManager.spec.ts`.
- **Single-origin CSRF client (H-2):** the SPA is always served from the same origin as `/api`
  (Vite dev proxy locally; single Docker image behind Caddy or the Railway HTTPS edge in production). `VITE_API_BASE_URL` was
  removed, Axios uses `withCredentials: true` and `withXSRFToken: true`, and the E2E script
  refreshes `X-XSRF-TOKEN` from the rotated cookie per mutation.
- **Timezone fix (H-1):** `utcToLocalInput`/`localInputToUtc` in `frontend/src/lib/format.ts`;
  `ReportEditView.vue` preserves the exact original UTC string (including sub-seconds) when the
  field is untouched. Verified by tests in UTC+3 and UTC−5.
- Existing API calls, cookie authentication, CSRF handling, role-based navigation, and form
  workflows remain in place.

## Known issues / future work

- **No automated browser test suite in npm.** Frontend tests are unit/component tests (Vitest);
  browser evidence comes from the API-level `live_e2e.py` script (through the Vite proxy) and
  manual Chromium checks on 21 Dec 2026. A Playwright-style suite is a future enhancement.
- **H-1/M-1 coverage limits:** M-1 (admin detail-open error visibility in `AdminHandoversView`,
  `AdminModerationView`, `AdminMatchesView`) is verified by typecheck/build and the 21 Dec admin
  page render, not by a dedicated component test. M-2, M-3, M-4, and H-1 have Vitest coverage.
- **Duplicate-upload detection is byte-identical only** — the backend caps byte-identical SHA-256
  uploads at 0.50 similarity; re-encoded/resized copies are not detected as duplicates (perceptual
  hashing is future work).
- **Matching is heuristic, not ML** — edge false positives/negatives remain possible; matches are
  advisory and require user/admin review.
- The previous demo-seed stale-match conflict (`409 MATCH_SUGGESTION_STALE` for the whole Matches
  tab) is fixed by V10 snapshot retirement, startup/admin reconciliation, strict eligibility queries,
  and the updated demo seed; direct links to a stale suggestion still show a clear error toast.
- Admin tables intentionally scroll horizontally on narrow phones; a swipe hint is shown.
- Category fallback photographs are illustrative when a report has no uploaded photo. They are not
  presented as evidence of the actual item and never earn photo-matching points.
- A public aggregate endpoint for "items returned" or "reunions" would allow richer homepage stats.
  The current homepage only shows live counts the public API actually exposes.
- No email delivery; notifications are in-app + WebSocket push with REST polling fallback.
