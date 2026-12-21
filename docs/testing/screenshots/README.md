# Browser verification screenshots

Synthetic test/demo data only; no real student data or evidence. All screenshots were captured
from the SPA running against the real Spring Boot API through the single-origin proxy
(`http://localhost:5173` / `http://127.0.0.1:5173`).

Two sets are kept here:

- the **current final set** in [`final-2026-12-21/`](final-2026-12-21/) — 21 Chromium viewport
  screenshots captured on **21 December 2026** against the isolated, freshly migrated and
  demo-seeded `lost_found_e2e` database (Flyway V1–V12 + `database/demo_seed.sql`);
- the **original 9 screenshots** in this folder — Dec 2026, before V12 (some before the editorial
  redesign). They are kept as historical before/after evidence.

These images are evidence of the manually verified journeys recorded in
[`../TEST_REPORT.md`](../TEST_REPORT.md) and are not a substitute for an automated browser test
suite.

## Final set — `final-2026-12-21/` (21 screenshots, Chromium, 21 Dec 2026)

Capture method: Chromium in-app browser, viewport captures (not full-page stitched) at desktop width,
signed in as the demo admin or the E2E user as appropriate, with the app served through the Vite dev
proxy and backed by the isolated `lost_found_e2e` database.

| File | What it shows |
|---|---|
| `01-home-guest.png` | Public home as a guest: header with Sign in / Create an account, oversized "Lost it? Let's get it back." hero with lime accent, search field, and "I lost something / I found something" calls to action. |
| `02-admin-analytics-top.png` | Admin workspace — Analytics: dark navy admin header panel with period selector, admin tab bar, and the top metric cards (accounts, published reports with lost/found split). |
| `03-admin-analytics-charts.png` | Admin Analytics: Chart.js chart canvases in the cobalt/coral/lavender palette. |
| `04-admin-analytics-charts-lower.png` | Admin Analytics: lower chart/breakdown section of the analytics page. |
| `05-admin-matches-list.png` | Admin match review queue: current match suggestions with scores, strength/review states, and report pairs. |
| `06-admin-match-review-drawer.png` | Accessible admin match review drawer (`role="dialog"`, `aria-modal="true"`, label "Match review details"): suggestion 7008, score 92.5, "Strong match" / "Needs review" badges, scoring version `rules-v3`, lost/found report previews, and the start of the score breakdown. |
| `07-admin-match-breakdown.png` | Admin match detail: seven-factor score breakdown rows with points and explanations. |
| `08-admin-moderation.png` | Admin moderation queue: submitted/in-review reports with moderation actions. |
| `09-admin-claims.png` | Admin claims review: claim queue and private claim review workspace. |
| `10-admin-handovers.png` | Admin handovers: scheduled/completed collection appointments and statuses. |
| `11-admin-safekeeping.png` | Admin safekeeping: found-item custody, storage arrangement, and availability workspace. |
| `12-home-how-it-works.png` | Public home "how it works" process/editorial section. |
| `13-public-item-detail.png` | Public item detail page: photo, status, public facts, and the private claim entry panel. |
| `14-public-item-detail-facts.png` | Public item detail: facts/status area (date, location, category, valuable/recovery guidance). |
| `15-user-desk-welcome.png` | Signed-in user desk: welcome hero, live summary cards, and desk tabs. |
| `16-user-matches-cards.png` | User Matches page: score dial (89.3), "Strong match" / "Confirmed" badges, strongest factor chips with one-decimal points (Photo similarity +28.2, Category agreement +15, Item name similarity +13.1), and Score breakdown / Hide actions. |
| `17-user-match-drawer.png` | User match drawer opened from the Matches page. |
| `18-user-match-breakdown.png` | User match score breakdown with all seven factors and explanations. |
| `19-report-create-top.png` | Report create form: guided progress rail, colour-coded sections, and sticky submission panel. |
| `20-report-create-photos.png` | Report create photo panel: upload/preview area with photo provenance/limit guidance. |
| `21-user-claims.png` | User "My claims" page: claim cards and status-aware claim workspace. |

## Original set — root of `docs/testing/screenshots/` (9 screenshots, Dec 2026, pre-V12)

| File | What it shows |
|---|---|
| `01-public-home.jpeg` | **Before redesign** — the original Found Desk public home and signed-in navigation. |
| `02-private-claim.jpeg` | **Before redesign** — private claim drawer, decision timeline, evidence action, and cancel action. |
| `03-match-suggestion.jpeg` | **Before redesign** — explainable match card: score, strength, review state, factor chips, and dismissal/review actions. |
| `04-admin-analytics.jpeg` | **Before redesign** — admin analytics overview metrics and chart workspace. |
| `05-redesign-home.jpeg` | **After redesign** — colour-block editorial hero, photo collage, display typography, search, and calls to action. |
| `06-redesign-browse.jpeg` | **After redesign** — live public notice discovery with category chips, filters, image-led cards, and colour-coded status. |
| `07-redesign-dashboard.jpeg` | **After redesign** — student desk welcome hero, live summary cards, tabs, report thumbnails, and status-aware notice rows. |
| `08-redesign-admin-analytics.jpeg` | **After redesign** — navy admin header, metric cards, and the new cobalt/coral/lavender chart palette. |
| `09-redesign-responsive.jpeg` | **After redesign** — public home, item detail, report form, browse, and account administration at 390/834/1280 px viewport widths. |

The demonstration accounts, reports, and photos are synthetic and loaded through the opt-in
`database/demo_seed.sql` (plus browser- or E2E-created test images). The original set was captured
before V12 (image-origin provenance, `rules-v3` photo similarity); for current evidence use
`final-2026-12-21/`.
