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
  notification states.
- Report create/edit: guided progress rail, photo-first upload panel, colour-coded sections, sticky
  submission panel.
- Public item detail: photographic fallback, clearer status/facts, private claim panel.
- Admin: dark information header, metric cards, charts in the new palette, account tables,
  moderation/claims/safekeeping panels, drawers and timelines.
- Responsive states at desktop, tablet, and phone widths.

## New frontend files

- `frontend/src/redesign.css` — the new visual system, component overrides, motion, and responsive
  rules. Loaded after the legacy stylesheet so existing component markup keeps working.
- `frontend/src/directives/reveal.ts` — scroll reveal with reduced-motion and timer fallback.
- `frontend/src/components/CountUp.vue` — accessible, reduced-motion-aware statistic animation.
- `frontend/src/lib/photos.ts` — local category/item photo mapping and fallbacks.
- `frontend/src/assets/photos/` — downloaded, locally stored, optimised WebP photography.
- `frontend/src/assets/fonts/` — locally stored Bricolage Grotesque, DM Sans, and Instrument Serif.

## Photography

All images are authentic photographs from Unsplash and Pexels, downloaded and stored locally, then
converted to WebP. No AI-generated images were used. Full photographer/source/licence details are in
[`docs/PHOTO_CREDITS.md`](../PHOTO_CREDITS.md).

The reliability follow-up replaced mismatched fallbacks (business-book stack, sunglasses, shop key
display, memorial-hall umbrella, coin purse with keys) with appropriate local photography for
textbooks, eyeglasses, single/sets of keys, a left-behind umbrella, wallets, card holders, earbuds,
USB drives, and hoodies. User-uploaded report photos always take precedence; fallbacks remain
illustrative only.

## Reliability follow-up

- Notification "Open related record" links now deep-link to the exact related suggestion, claim,
  staff claim review, owned report, or handover item, and those views auto-open the referenced
  record from the query string.
- The Matches page no longer depends on a stale-data workaround; backend fixes exclude stale rows
  and reconcile legacy snapshots, while the SPA still handles a no-longer-current direct link
  gracefully.
- Homepage search benefits from backend word-form/prefix tolerant public search, so public items such
  as a calculus textbook with handwritten notes are discoverable without exposing private fields.

## Verification

- `npm run build` passes `vue-tsc` and the Vite production build.
- Public home, login, item detail, report form, student desk, admin analytics, admin accounts,
  moderation, claims, and safekeeping were inspected in the browser at desktop, tablet, and phone
  widths.
- Existing API calls, cookie authentication, CSRF handling, role-based navigation, and form
  workflows remain in place.
- No backend source, API contract, database schema, or migration was changed in this phase.

## Known issues / future work

- The previous demo-seed stale-match conflict (`409 MATCH_SUGGESTION_STALE` for the whole Matches
  tab) is fixed by V10 snapshot retirement, startup/admin reconciliation, strict eligibility queries,
  and the updated demo seed; direct links to a stale suggestion still show a clear error toast.
- Admin tables intentionally scroll horizontally on narrow phones; a swipe hint is shown.
- Category fallback photographs are illustrative when a report has no uploaded photo. They are not
  presented as evidence of the actual item.
- A public aggregate endpoint for “items returned” or “reunions” would allow richer homepage stats.
  The current homepage only shows live counts the public API actually exposes.
