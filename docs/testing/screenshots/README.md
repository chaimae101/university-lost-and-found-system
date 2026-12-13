# Browser verification screenshots

Synthetic test data only; no real student data or evidence. Captured from the SPA running against the
real Spring Boot API on `http://localhost:5173`.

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

The demonstration accounts, reports, and photo are synthetic and loaded through the opt-in
`database/demo_seed.sql` plus a browser-created test image. These images are evidence of the manually
verified journeys recorded in `../TEST_REPORT.md`; they are not a substitute for an automated
end-to-end test suite.
