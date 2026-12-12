# Browser verification screenshots

Synthetic test data only; no real student data or evidence. Captured from the SPA running against the
real Spring Boot API on `http://localhost:5173`.

| File | What it shows |
|---|---|
| `01-public-home.jpeg` | The Found Desk public home/browse hero and signed-in navigation. |
| `02-private-claim.jpeg` | Claim drawer with private submission, decision timeline, evidence action, and cancel action. |
| `03-match-suggestion.jpeg` | Explainable match card: score, strength, review state, factor chips, and dismissal/review actions. |
| `04-admin-analytics.jpeg` | Admin analytics overview metrics and chart workspace. |
| `admin-accounts.jpeg` | Administrator account search/filter, private university identity, verification, roles, suspension, and audit-backed actions. |
| `profile-university.jpeg` | Owner profile with private university ID, affiliation type/department, and pending manual verification. |
| `responsive-verification.jpeg` | Public home and admin accounts rendered at 390 px, 834 px, and 1280 px viewport widths. |

The demonstration accounts, reports, and photo are synthetic and loaded through the opt-in
`database/demo_seed.sql` plus a browser-created test image. These images are evidence of the manually
verified journeys recorded in `../TEST_REPORT.md`; they are not a substitute for an automated
end-to-end test suite.
