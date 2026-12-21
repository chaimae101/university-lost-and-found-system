# The Found Desk — Vue frontend

Vue 3 + TypeScript + Vite single-page application for the University Lost and Found Management
System. The 2026 visual identity is a colourful university editorial platform: deep navy, cobalt,
warm cream, coral, lime, and lavender; Bricolage Grotesque display type; locally stored documentary
photography; collage compositions; sticker-like labels; and restrained, reduced-motion-aware
animation.

The design system lives in `src/redesign.css`, loaded after the legacy structural stylesheet. It
keeps the existing component classes and API integration while replacing the visual language. The
redesign report is at [`../docs/design/FRONTEND_REDESIGN.md`](../docs/design/FRONTEND_REDESIGN.md)
and photo credits/licensing are at [`../docs/PHOTO_CREDITS.md`](../docs/PHOTO_CREDITS.md).

## Run locally

1. Start MySQL and the Spring Boot API from the repository root:

   ```bash
   docker compose --profile app up -d backend
   ```

   The API listens on `http://localhost:8080` and the Vite dev proxy forwards `/api` there.

2. Install and run the frontend:

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

   Open `http://localhost:5173`. Use `localhost` rather than `127.0.0.1` in development so the
   browser origin matches the API’s configured `FRONTEND_ORIGIN`.

3. Production build:

   ```bash
   npm run build
   npm run preview
   ```

## API and security integration

- Authentication uses the backend’s short-lived JWT in an HttpOnly, SameSite cookie. The SPA does
  not read or store the token.
- State-changing calls use Spring Security’s CSRF cookie. The backend scopes `XSRF-TOKEN` to `/`
  so the SPA can read it; Axios sends it as `X-XSRF-TOKEN`.
- Live notifications connect to `/api/v1/ws` over STOMP and subscribe to
  `/user/queue/notifications`. The handshake uses the existing JWT cookie; the SPA still polls the
  inbox as a fallback when the socket is unavailable.
- The SPA is **single-origin by design**: it always calls `/api` on the page's own origin. In
  development the Vite proxy forwards `/api` (including WebSocket upgrades) to `localhost:8080`; in
  production serve the built `dist/` behind a reverse proxy that does the same. There is no
  `VITE_API_BASE_URL` setting because a cross-origin API cannot share the host-only `XSRF-TOKEN`
  cookie the SPA must read to send `X-XSRF-TOKEN`.
- Production must enable `COOKIE_SECURE=true`, HTTPS, and a verified TLS certificate. The
  `FRONTEND_ORIGIN` variable on the backend must match the public HTTPS origin.

## Pages

| Area | Routes |
|---|---|
| Public | `/`, `/items/:id`, `/login`, `/register` |
| Reports | `/reports/new`, `/reports/:id/edit`, `/me/reports` |
| User desk | `/me/matches`, `/me/claims`, `/me/handovers`, `/me/notifications`, `/me/profile` |
| Administration | `/admin/analytics`, `/admin/moderation`, `/admin/claims`, `/admin/matches`, `/admin/handovers`, `/admin/safekeeping`, `/admin/accounts`, `/admin/reference`, `/admin/audit` |

The SPA covers public browse/search with report thumbnails and fallback illustrations; item detail
galleries; optional photo preview/upload; lost/found report creation and eligible editing; private
claims and evidence upload/download; match explanations and dismissal; notification inbox and read
actions; collection details; university profile fields with verification state; administrator
moderation, claim decisions, match review, handover scheduling and completion, custody events,
account/staff management, reference data, analytics charts, and filterable audit history. Staff
sessions see the operational tabs but not account, reference-data, analytics, audit, or guidance
settings.

## Verification

- `npm test` runs **45 Vitest tests in 9 files** (jsdom + Vue Test Utils) covering timezone
  round-trips, auth state, API/CSRF error handling, cancel behaviour, partial photo upload,
  chart empty states/data tables, match factor display and drawer accessibility.
- `npm run typecheck` (`vue-tsc --noEmit`) passes and `npm run build` produces the production bundle.
- The current tree was also exercised end to end through the Vite proxy (72/72 API-level scenarios)
  and in Chromium on 21 December 2026; evidence and fresh screenshots live in `../docs/testing/`.
- The unit/component suite is run with `npm test`; there is no browser-driver suite in the npm
  scripts (the end-to-end script is documented in `../docs/testing/e2e/`).
- The opt-in demo accounts and password are documented in `../docs/DEMO_DATA.md`; they are for a
  disposable local demonstration database only.
