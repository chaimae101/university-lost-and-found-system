# Presentation Outline and Demo Script

**Deck:** `The_Found_Desk_Presentation.pptx` (15 slides, 16:9, speaker notes included)
**Generator:** `build_presentation.py` (re-run after editing the content)
**Duration target:** 10 minutes presentation + 5 minutes Q&A/demo

## Slide map

1. **Title** — The Found Desk; privacy-minded notice desk; stack and date.
2. **The campus problem** — scattered notices, private ownership evidence, advisory matches, custody,
   configurable policy; design principles.
3. **Scope and actors** — guest, registered user, claimant, administrator/staff; finder/claimant are
   activities, not account types.
4. **Three-tier architecture** — Vue SPA → Spring Security/services → MySQL/evidence/STOMP.
5. **Data model and invariants** — 32 tables, histories, generated unique keys, immutable snapshots,
   notification resource constraint.
6. **From notice to handover** — seven-step workflow; approval ≠ collection.
7. **Explainable matching** — category/title/description/time/location, thresholds, strength vs review,
   snapshots, no automatic claim authority.
8. **Privacy and security by design** — JWT/CSRF/roles/conflicts/evidence/public-private/live push/audit.
9. **The Found Desk SPA** — visual direction, route map, states, responsive behaviour.
10. **Operational visibility** — overview/breakdowns/activity/audit/Charts.
11. **Testing evidence** — 59/59, 16 migration checks, frontend build, browser journeys, CSRF bug fix.
12. **Challenges and decisions** — CSRF scope, separation of duties, concurrency, privacy boundaries,
    test-database discipline.
13. **Repository and deliverables** — frontend/backend/database/docs folders; secrets excluded.
14. **Limitations and next steps** — automated E2E, mobile/a11y, archive/expiry, OpenAPI, deployment,
    partner contribution.
15. **Questions and live demo** — route recap.

## Suggested speaking flow

- **0:00–1:30:** problem and scope; why “public discovery vs private ownership” is the central idea.
- **1:30–3:00:** architecture and schema invariants; explain that MySQL, not only Java, protects
  concurrency.
- **3:00–4:30:** matching algorithm and the deliberate separation from claim approval.
- **4:30–6:00:** security/privacy; CSRF, JWT cookie, evidence authorisation, conflict rules.
- **6:00–7:30:** SPA routes and the full user/admin journey.
- **7:30–9:00:** testing evidence and the two genuine bugs/decisions.
- **9:00–10:00:** limitations, next steps, and Q&A handoff.

## Live demo script (5 minutes)

1. Open `http://localhost:5173`; show public browse and filters.
2. Sign in as a normal user; create a lost or found notice; show the confirmation and My reports.
3. Switch to an administrator; publish the notice in Moderation; return to the public ledger.
4. Open a found item as a second user; submit a private claim; show the private drawer and timeline.
5. Sign in as a different administrator; approve the claim; show the reservation.
6. Schedule collection; complete it with a valid time and notes; show the item returned.
7. Open Notifications; show the live toast/badge (WebSocket) and read-all.
8. Open Analytics and Audit; show the charts and filtered timeline.

Keep two browser profiles/tabs (user and admin) to avoid repeated sign-ins. Use `localhost`, not
`127.0.0.1`, to match the configured frontend origin.

## Contributions (honest statement)

- **Chaimae:** requirements/design decisions, database migrations and schema, auth/security, reports,
  matching, claims/evidence, safekeeping, handovers, notifications REST/WebSocket, analytics/audit,
  Vue SPA, tests, documentation, Git/GitHub maintenance.
- **Partner:** GitHub username and contribution evidence are still pending confirmation; do not claim
  unverified partner work in the defense. Update this section before submission.

## Known gaps to state if asked

- No automated frontend component/E2E suite; browser checks are manual.
- Desktop verified; tablet/phone and formal accessibility audit remain.
- Archive/expiry automation, generated OpenAPI, and public cloud deployment remain.
- Local evidence storage and the simple STOMP broker are course-scope choices, not production claims.
