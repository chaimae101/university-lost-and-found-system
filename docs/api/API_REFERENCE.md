# REST API Reference

Version: `v1` · Base path: `/api/v1` · Content type: `application/json` (multipart for uploads)

This reference documents the final REST API: **97 endpoint mappings under `/api/v1` across 20
controllers**, plus the infrastructure routes `GET /healthz` and the SPA shell forwarding described
in section 13. The complete route index is in section 1.1. This document is the detailed
hand-maintained contract; it is complemented by a **generated OpenAPI 3.1 specification**:

- **Swagger UI (interactive explorer with "Try it out"):** start the backend and open
  `http://localhost:8080/swagger-ui/index.html` (`GET /swagger-ui/index.html`, redirected from
  `/swagger-ui.html`).
- **Raw OpenAPI document:** `GET /v3/api-docs` (JSON) and `GET /v3/api-docs.yaml` (YAML).

The generated document covers all 97 `/api/v1` operations across 79 paths and is produced from the
real controller mappings and request/response records; the `/healthz` and SPA-forwarding routes
are hidden with `@Hidden`. Swagger UI and the OpenAPI document are public `GET` routes, while the
API endpoints keep their authentication and CSRF rules. Swagger UI's request interceptor mirrors
the `XSRF-TOKEN` cookie into the `X-XSRF-TOKEN` header (`springdoc.swagger-ui.csrf.enabled=true`),
so authenticated **Try it out** calls work after executing `GET /api/v1/auth/csrf` and
`POST /api/v1/auth/login` from the page. Disable them in a hardened production
deployment with `SPRINGDOC_API_DOCS_ENABLED=false` and `SPRINGDOC_SWAGGER_UI_ENABLED=false`.
`OpenApiDocumentationIntegrationTest` verifies the document, the UI and that API security is unchanged.

## 1. Conventions

### Authentication

- Browser clients receive a short-lived JWT (HS256) in the HttpOnly `LF_ACCESS` cookie after login.
  The cookie uses `Path=/api/v1`, `SameSite=Strict` (configurable with `COOKIE_SAME_SITE`), and
  `Secure` when `COOKIE_SECURE=true`. The default TTL is 15 minutes (`JWT_ACCESS_TTL`, ISO-8601
  duration).
- Logout revokes the token identifier in `revoked_tokens` and clears the cookie; revoked and expired
  tokens are rejected. Passwords are hashed with BCrypt cost 12. Roles are `USER`, `STAFF`, and
  `ADMIN`.
- Non-browser tools/tests may send `Authorization: Bearer <jwt>` instead of the cookie.
- Public routes: `GET /auth/csrf`, `POST /auth/register`, `POST /auth/login`,
  `POST /admin/bootstrap` (requires the `X-Admin-Bootstrap-Secret` header and CSRF), and the
  read-only public reference routes `GET /categories`, `GET /locations`, `GET /storage-arrangements`,
  `GET /storage-locations`, as well as `GET /items`, `GET /items/{reportId}`, and
  `GET /items/{reportId}/images/{imageId}` (public for published reports; unpublished images are
  still restricted to the owner, `STAFF`, or `ADMIN`).
- Operational `/api/v1/admin/**` workflow routes (moderation, claims, matches and match review,
  handovers, custody/safekeeping events, and `GET /admin/me`) require `STAFF` or `ADMIN`.
  Sensitive account, category/location/storage-location reference data, analytics, audit,
  matching-settings, and safekeeping-settings routes require `ADMIN`. Other `/api/v1/**` routes
  require authentication.
- The first administrator is provisioned once through `POST /admin/bootstrap`; there are no default
  administrator credentials.
- CORS allows exactly one origin, configured with `FRONTEND_ORIGIN`. The intended deployment is
  single-origin: the SPA calls `/api` on its own origin (Vite dev proxy locally, reverse proxy in
  production), so the browser can send the host-only cookies. There is no cross-origin API base URL
  setting.

### CSRF

CSRF uses a double-submit cookie: `XSRF-TOKEN` (non-HttpOnly, `Path=/`, `Secure` when
`COOKIE_SECURE=true`, `SameSite` from `COOKIE_SAME_SITE`) and request header `X-XSRF-TOKEN` holding
the same value. Call `GET /auth/csrf` first to establish the cookie.

Protection is enforced by Spring Security's `CsrfFilter` plus `CookieCsrfGuardFilter`: any unsafe
request (`POST`, `PUT`, `PATCH`, `DELETE`) that does **not** carry an `Authorization` header must send
an `X-XSRF-TOKEN` header matching the `XSRF-TOKEN` cookie, otherwise the API returns `403` with the
JSON error envelope. Requests carrying an explicit `Authorization: Bearer ...` header are exempt
(non-browser API clients). The `XSRF-TOKEN` cookie can rotate after authenticated responses, so
browser clients must read the current cookie for every mutation; the SPA/Axios does this
automatically (`withXSRFToken: true`).

### Errors

All API errors use the same envelope:

```json
{
  "timestamp": "2026-12-11T09:32:14.123Z",
  "status": 409,
  "code": "INVALID_CLAIM_TRANSITION",
  "message": "That claim status transition is not allowed."
}
```

Common statuses: `400` validation/invalid filter/invalid request body/malformed request
parameters (`VALIDATION_FAILED`, `INVALID_REQUEST_BODY`, `INVALID_PARAMETER`, `MISSING_PARAMETER`,
`MISSING_REQUEST_PART`, `INVALID_MULTIPART_REQUEST`), `401` missing/expired/revoked token
(`UNAUTHORIZED`), `403` role/CSRF/conflict-of-interest (`FORBIDDEN`), `404` unknown or foreign
resource (`NOT_FOUND` for anonymous/missing MVC resources), `405` unsupported HTTP method
(`METHOD_NOT_ALLOWED`), `409` state conflict/duplicate, `413` upload too large (`UPLOAD_TOO_LARGE`),
`415` unsupported request content type (`UNSUPPORTED_MEDIA_TYPE`), `500` unexpected server failure
(`INTERNAL_SERVER_ERROR`, logged server-side with a generic client message), and `503` bootstrap
disabled. Framework binding/conversion errors and unexpected exceptions are handled centrally by
`AuthExceptionHandler`; clients always receive the same `{timestamp,status,code,message}` envelope.
Validation messages are generic ("Request validation failed."); the `code` identifies the failure
class.

### Pagination and time

`page` is zero-based; `size` is 1–50 (default 20). Responses use:

```json
{ "content": [], "page": 0, "size": 20, "totalItems": 0, "totalPages": 0 }
```

`LocalDateTime` values are UTC without an offset (example `2026-12-11T17:30:00`). Query date filters
use ISO dates (`2026-12-11`); report time-range filters (`from`, `to`) use ISO date-times.

### 1.1 Endpoint index

All 97 `/api/v1` routes, grouped by resource. "Auth" means any authenticated user; role names are
listed where required. Mutations also require the CSRF cookie/header pair unless an explicit
`Authorization` header is sent.

**Session validation:** every JWT includes the account's `auth_version` as the `ver` claim. Each
request validates the signature, issuer, expiry, `jti` revocation, that the account is `ACTIVE`, and
that `ver` matches the database. Suspending/reactivating an account or granting/revoking `STAFF`
increments `auth_version`, so existing tokens are rejected immediately with `401` (no wait for the
15-minute TTL). A `401` clears the stale `LF_ACCESS` cookie; the public auth entry points
(`GET /auth/csrf`, `POST /auth/login`, `POST /auth/register`, `POST /admin/bootstrap`) ignore any
stale cookie/token so the user can sign in again.

#### Authentication and current user (8)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/auth/csrf` | Public; sets CSRF cookie |
| `POST` | `/api/v1/auth/register` | Public + CSRF |
| `POST` | `/api/v1/auth/login` | Public + CSRF; sets `LF_ACCESS` cookie |
| `POST` | `/api/v1/auth/logout` | Auth + CSRF |
| `GET` | `/api/v1/users/me` | Auth |
| `PUT` | `/api/v1/users/me` | Auth + CSRF |
| `GET` | `/api/v1/admin/me` | `STAFF` or `ADMIN` |
| `POST` | `/api/v1/admin/bootstrap` | Public + CSRF + `X-Admin-Bootstrap-Secret` (one-time) |

#### Public reference data (4)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/categories` | Public |
| `GET` | `/api/v1/locations` | Public |
| `GET` | `/api/v1/storage-arrangements` | Public |
| `GET` | `/api/v1/storage-locations` | Public |

#### Public items, reports, moderation, and report images (18)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/items` | Public |
| `GET` | `/api/v1/items/{reportId}` | Public |
| `GET` | `/api/v1/items/{reportId}/images/{imageId}` | Public for published reports; owner/`STAFF`/`ADMIN` when unpublished |
| `GET` | `/api/v1/reports/mine` | Auth (owner's reports) |
| `POST` | `/api/v1/reports/lost` | Auth + CSRF |
| `POST` | `/api/v1/reports/found` | Auth + CSRF |
| `GET` | `/api/v1/reports/{reportId}` | Auth (owner only) |
| `PUT` | `/api/v1/reports/{reportId}` | Auth (owner) + CSRF |
| `DELETE` | `/api/v1/reports/{reportId}` | Auth (owner) + CSRF |
| `POST` | `/api/v1/reports/{reportId}/recovery` | Auth (owner) + CSRF |
| `POST` | `/api/v1/reports/{reportId}/images` | Auth (owner) + CSRF; multipart `file`, optional `altText` |
| `GET` | `/api/v1/reports/{reportId}/images/{imageId}` | Auth (owner/`STAFF`/`ADMIN`) |
| `PUT` | `/api/v1/reports/{reportId}/images/{imageId}` | Auth (owner) + CSRF; multipart `file`, optional `altText` (replace) |
| `DELETE` | `/api/v1/reports/{reportId}/images/{imageId}` | Auth (owner) + CSRF |
| `GET` | `/api/v1/admin/reports` | `STAFF` or `ADMIN` |
| `GET` | `/api/v1/admin/reports/{reportId}` | `STAFF` or `ADMIN` |
| `GET` | `/api/v1/admin/reports/{reportId}/review-context` | `STAFF` or `ADMIN` |
| `PATCH` | `/api/v1/admin/reports/{reportId}/moderation` | `STAFF` or `ADMIN` + CSRF |

#### Claims and private evidence (13)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/claims/declaration` | Auth |
| `POST` | `/api/v1/claims` | Auth + CSRF (accepts declaration + typed signature) |
| `GET` | `/api/v1/claims` | Auth (claimant's claims) |
| `GET` | `/api/v1/claims/{claimId}` | Auth (claimant only) |
| `POST` | `/api/v1/claims/{claimId}/cancel` | Auth (claimant) + CSRF |
| `POST` | `/api/v1/claims/{claimId}/responses` | Auth (claimant) + CSRF |
| `POST` | `/api/v1/claims/{claimId}/evidence` | Auth (claimant) + CSRF; multipart `file` |
| `GET` | `/api/v1/claims/{claimId}/evidence/{evidenceId}` | Auth (claimant only) |
| `GET` | `/api/v1/admin/claims` | `STAFF` or `ADMIN` |
| `GET` | `/api/v1/admin/claims/{claimId}` | `STAFF` or `ADMIN` |
| `GET` | `/api/v1/admin/claims/{claimId}/context` | `STAFF` or `ADMIN` |
| `PATCH` | `/api/v1/admin/claims/{claimId}/status` | `STAFF` or `ADMIN` + CSRF |
| `GET` | `/api/v1/admin/claims/{claimId}/evidence/{evidenceId}` | `STAFF` or `ADMIN` |

#### Matching (9)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/matches` | Auth (own-report suggestions) |
| `GET` | `/api/v1/matches/{suggestionId}` | Auth (own-report suggestion) |
| `POST` | `/api/v1/matches/{suggestionId}/dismiss` | Auth (own-report suggestion) + CSRF |
| `GET` | `/api/v1/admin/matches` | `STAFF` or `ADMIN` |
| `GET` | `/api/v1/admin/matches/{suggestionId}` | `STAFF` or `ADMIN` |
| `PATCH` | `/api/v1/admin/matches/{suggestionId}/review` | `STAFF` or `ADMIN` + CSRF |
| `GET` | `/api/v1/admin/matching/settings` | `ADMIN` |
| `PUT` | `/api/v1/admin/matching/settings` | `ADMIN` + CSRF |
| `POST` | `/api/v1/admin/matching/settings/reconcile` | `ADMIN` + CSRF |

#### Safekeeping and guidance settings (5)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/admin/found-reports/{reportId}/safekeeping` | `STAFF` or `ADMIN` |
| `POST` | `/api/v1/admin/found-reports/{reportId}/safekeeping/events` | `STAFF` or `ADMIN` + CSRF |
| `PATCH` | `/api/v1/admin/found-reports/{reportId}/safekeeping/availability` | `STAFF` or `ADMIN` + CSRF |
| `GET` | `/api/v1/admin/safekeeping/settings` | `ADMIN` |
| `PUT` | `/api/v1/admin/safekeeping/settings` | `ADMIN` + CSRF |

#### Handovers (7)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/handovers/mine` | Auth (claimant's handovers) |
| `GET` | `/api/v1/handovers/{handoverId}` | Auth (claimant only) |
| `POST` | `/api/v1/admin/handovers` | `STAFF` or `ADMIN` + CSRF |
| `GET` | `/api/v1/admin/handovers` | `STAFF` or `ADMIN` |
| `GET` | `/api/v1/admin/handovers/{handoverId}` | `STAFF` or `ADMIN` |
| `PATCH` | `/api/v1/admin/handovers/{handoverId}/cancel` | `STAFF` or `ADMIN` + CSRF |
| `PATCH` | `/api/v1/admin/handovers/{handoverId}/complete` | `STAFF` or `ADMIN` + CSRF |

#### Notifications (5)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/notifications` | Auth (recipient only) |
| `GET` | `/api/v1/notifications/unread-count` | Auth |
| `GET` | `/api/v1/notifications/{notificationId}` | Auth (recipient only) |
| `PATCH` | `/api/v1/notifications/{notificationId}/read` | Auth (recipient) + CSRF |
| `POST` | `/api/v1/notifications/read-all` | Auth + CSRF |

#### Account administration (5)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/admin/accounts` | `ADMIN` |
| `GET` | `/api/v1/admin/accounts/{userId}` | `ADMIN` |
| `PATCH` | `/api/v1/admin/accounts/{userId}/staff` | `ADMIN` + CSRF |
| `PATCH` | `/api/v1/admin/accounts/{userId}/status` | `ADMIN` + CSRF |
| `PATCH` | `/api/v1/admin/accounts/{userId}/verification` | `ADMIN` + CSRF |

#### Analytics and audit (8)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/admin/analytics/overview` | `ADMIN` |
| `GET` | `/api/v1/admin/analytics/reports-by-category` | `ADMIN` |
| `GET` | `/api/v1/admin/analytics/reports-by-location` | `ADMIN` |
| `GET` | `/api/v1/admin/analytics/reports-by-status` | `ADMIN` |
| `GET` | `/api/v1/admin/analytics/claims-by-status` | `ADMIN` |
| `GET` | `/api/v1/admin/analytics/handovers-by-outcome` | `ADMIN` |
| `GET` | `/api/v1/admin/analytics/activity` | `ADMIN` |
| `GET` | `/api/v1/admin/audit-logs` | `ADMIN` |

#### Reference-data administration (15)

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/v1/admin/categories` | `ADMIN` |
| `GET` | `/api/v1/admin/categories/{id}` | `ADMIN` |
| `POST` | `/api/v1/admin/categories` | `ADMIN` + CSRF |
| `PUT` | `/api/v1/admin/categories/{id}` | `ADMIN` + CSRF |
| `DELETE` | `/api/v1/admin/categories/{id}` | `ADMIN` + CSRF |
| `GET` | `/api/v1/admin/locations` | `ADMIN` |
| `GET` | `/api/v1/admin/locations/{id}` | `ADMIN` |
| `POST` | `/api/v1/admin/locations` | `ADMIN` + CSRF |
| `PUT` | `/api/v1/admin/locations/{id}` | `ADMIN` + CSRF |
| `DELETE` | `/api/v1/admin/locations/{id}` | `ADMIN` + CSRF |
| `GET` | `/api/v1/admin/storage-locations` | `ADMIN` |
| `GET` | `/api/v1/admin/storage-locations/{id}` | `ADMIN` |
| `POST` | `/api/v1/admin/storage-locations` | `ADMIN` + CSRF |
| `PUT` | `/api/v1/admin/storage-locations/{id}` | `ADMIN` + CSRF |
| `DELETE` | `/api/v1/admin/storage-locations/{id}` | `ADMIN` + CSRF |

## 2. Authentication and account

### GET `/auth/csrf`

Public. Ensures a CSRF cookie exists. **204 No Content**, `Set-Cookie: XSRF-TOKEN=...; Path=/`.

### POST `/auth/register`

Public + CSRF.

```json
{
  "email": "student@example.test",
  "displayName": "Student Name",
  "password": "at-least-12-characters",
  "universityId": "optional-private-id",
  "affiliationType": "STUDENT",
  "department": "optional department"
}
```

`password` is 12–72 characters. `affiliationType` is `STUDENT`, `TEACHER`, `STAFF`, or `OTHER`
(default `STUDENT`). The university ID is private and unique; it never appears in public item
responses and does not verify the account. New accounts start `UNVERIFIED` with role `USER`.

**201 Created**

```json
{
  "userId": 12, "email": "student@example.test", "displayName": "Student Name",
  "universityId": "optional-private-id", "affiliationType": "STUDENT",
  "department": "optional department", "affiliationStatus": "UNVERIFIED",
  "verificationNote": null, "verifiedBy": null, "verifiedAt": null,
  "accountStatus": "ACTIVE", "roles": ["USER"]
}
```

Errors: `400 VALIDATION_FAILED`, `409 EMAIL_ALREADY_REGISTERED`, `409 UNIVERSITY_ID_ALREADY_REGISTERED`.

### POST `/auth/login`

Public + CSRF. Request `{ "email", "password" }`. **200** returns the same user shape and sets the
HttpOnly `LF_ACCESS` cookie (`Path=/api/v1`, `SameSite=Strict`, `Secure` when configured, max-age
matching the JWT TTL). Errors: `401 INVALID_CREDENTIALS` (also returned for suspended accounts),
`403` CSRF, `400` validation.

### POST `/auth/logout`

Authenticated + CSRF. Revokes the token identifier in `revoked_tokens` and clears the cookie. **204**.

### GET `/users/me`

Authenticated. **200** returns the current `AuthUserResponse` including private affiliation fields,
verification state, and account status. Account status must be `ACTIVE`.

### PUT `/users/me`

Authenticated + CSRF.

```json
{ "displayName": "Student Name", "universityId": "...", "affiliationType": "STUDENT", "department": "..." }
```

Updates the profile and returns **200** `AuthUserResponse`. Changing the university ID or affiliation
type resets verification to `UNVERIFIED`; changing only the display name or department preserves it.
Errors: `400`, `409 UNIVERSITY_ID_ALREADY_REGISTERED`.

### GET `/admin/me`

`STAFF` or `ADMIN`. **200** returns the signed-in administrator/staff `AuthUserResponse`. Used as a
role-authorization profile check; a regular user receives `403`, an unauthenticated caller `401`.

### POST `/admin/bootstrap`

Public + CSRF + `X-Admin-Bootstrap-Secret` request header. Creates the first administrator once.

Request headers: `X-XSRF-TOKEN` (matching the `XSRF-TOKEN` cookie from `GET /auth/csrf`),
`X-Admin-Bootstrap-Secret: <BOOTSTRAP_ADMIN_SECRET>`.

```json
{ "email": "admin@example.test", "displayName": "Desk Administrator", "password": "12-to-72-characters" }
```

**201 Created** `AuthUserResponse` with roles `["USER", "ADMIN"]`. The server stores only the BCrypt
hash, records an `ADMIN_BOOTSTRAPPED` audit entry, and closes bootstrap state in one transaction.
Errors: `400` validation (password 12–72 characters), `401 INVALID_BOOTSTRAP_SECRET`, `403` CSRF,
`409 ADMIN_ALREADY_PROVISIONED`, `503 ADMIN_BOOTSTRAP_DISABLED` (when `BOOTSTRAP_ADMIN_SECRET` is
blank). Clear the bootstrap secret from the environment after provisioning.

## 3. Public browse and item detail

### GET `/items`

Public. Query parameters:

| Name | Type | Notes |
|---|---|---|
| `kind` | string | `LOST` or `FOUND` |
| `keyword` | string | Public title/description/location search; word-form and prefix tolerant (e.g. `handwriting` finds `handwritten`), never searches private fields |
| `categoryId` | long | Category filter |
| `locationId` | long | Campus-location filter |
| `location` | string | Location text filter |
| `from`, `to` | date-time | Event-time range |
| `page`, `size` | int | Pagination (zero-based page; size 1–50, default 20) |
| `sort`, `direction` | string | Default `createdAt` / `DESC` |

**200** `ReportPage<PublicItemResponse>`:

```json
{
  "content": [{
    "reportId": 429, "reportKind": "FOUND", "categoryCode": "BAGS",
    "categoryName": "Bags", "title": "Blue leather wallet",
    "publicDescription": "Blue leather wallet with a silver clasp.",
    "occurredAt": "2026-12-11T15:32:00",
    "eventLocationDescription": "North Library second floor",
    "publicationStatus": "PUBLISHED", "foundItemStatus": "AVAILABLE",
    "recoveryStatus": null, "valuable": true,
    "images": [{
      "imageId": 7, "mediaType": "image/png", "sizeBytes": 48213,
      "altText": "Blue wallet on the desk", "uploadedAt": "2026-12-11T15:35:00",
      "imageOrigin": "USER_UPLOAD"
    }],
    "imageOrigin": "USER_UPLOAD",
    "defaultImageKey": "wallet"
  }],
  "page": 0, "size": 20, "totalItems": 1, "totalPages": 1
}
```

Field notes:

- `images` lists only `USER_UPLOAD` photos stored for the report.
- `imageOrigin` is `USER_UPLOAD` when the report has at least one uploaded photo, `DEFAULT` when it
  has none but the server catalog derives a placeholder illustration key from the title/category,
  and `NONE` when no display image applies.
- `defaultImageKey` is the catalog-derived placeholder key (for example `wallet`, `backpack`,
  `calculator`), or `null` when the title/category has no mapping. Both fields are derived on read;
  placeholder images are **never stored** in the database or on disk and are **excluded from
  matching**.
- Private identifiers, reporter university identity, and claim evidence are never included. Only
  non-expired published reports are returned; recovered lost notices are hidden. Published found
  reports expose the potentially-valuable flag as a workflow hint, not proof of value or an official
  police registration.

Errors: `400` invalid filter/page (`INVALID_REPORT_KIND`, `INVALID_PAGE`, `INVALID_DATE_RANGE`,
`SEARCH_TERM_TOO_LONG`).

### GET `/items/{reportId}`

Public. **200** `PublicItemResponse`; `404` if not published/unknown, expired, or if a lost notice is
already recovered.

### GET `/items/{reportId}/images/{imageId}`

Public for published reports. Unpublished images are visible only to the report owner, `STAFF`, or
`ADMIN` (authenticated via cookie or bearer token). Returns the stored image inline with
`X-Content-Type-Options: nosniff`; published images carry
`Cache-Control: max-age=3600, public`, non-public images use `no-store`. Unknown image or
unauthorized non-public request → `404 REPORT_IMAGE_NOT_FOUND`.

## 4. Reports

### POST `/reports/lost`

Authenticated + CSRF.

```json
{
  "title": "Blue leather wallet with silver clasp",
  "publicDescription": "Lost near the library stairs.",
  "categoryId": 3,
  "eventLocationId": null,
  "eventLocationDescription": "North Library second floor",
  "eventLocationUnknown": false,
  "occurredAt": "2026-12-11T15:30:00",
  "privateIdentifiers": "Optional private mark"
}
```

`title` max 160, `publicDescription` max 5,000, `eventLocationDescription` max 200,
`privateIdentifiers` max 4,000 characters. Set `eventLocationUnknown: true` with a null/blank
description and null location id when the reporter does not know the location; the DB CHECK
requires unknown reports to carry no location fields and known reports to have non-blank text.
**201** `OwnedReportResponse` with `publicationStatus: "SUBMITTED"`. Errors: `400` validation,
`400 INVALID_CATEGORY`, `400 INVALID_EVENT_LOCATION`, `400 INVALID_LOCATION_CHOICE` (unknown plus
a location field), `400 LOCATION_DESCRIPTION_REQUIRED` (neither description nor unknown).

### POST `/reports/found`

Authenticated + CSRF. Same public/private fields plus:

```json
{
  "storageArrangementCode": "FINDER_HELD",
  "storageLocationId": null,
  "valuable": true
}
```

`storageArrangementCode` is required. If the arrangement requires a storage location/custodian, the
request must satisfy that policy (`400 INVALID_STORAGE_ARRANGEMENT`,
`INVALID_STORAGE_LOCATION`, `STORAGE_ARRANGEMENT_REQUIRED`, `CUSTODY_DETAILS_REQUIRED`). `valuable`
is an optional hint for items requiring special care; it does not register the item with the police
or assert an official procedure. **201** `OwnedReportResponse`.

### GET `/admin/reports/{reportId}/review-context`

`STAFF` or `ADMIN`; regular users receive `403`. **200** `ReportReviewContextResponse`: `report`
(`OwnedReportResponse` with private identifiers and image metadata), `reporter` (profile summary),
`categoryName`, `locationName`, `statusHistory[]`, `safekeeping` (`SafekeepingDetailsResponse` for
found reports, otherwise `null`), `claims[]` (found reports), `matches[]` (`suggestionId`,
`lostReportId`, `lostTitle`, `foundReportId`, `foundTitle`, `score`, `strength`, `reviewStatus`,
`currentSnapshot`, `createdAt`), `publishAllowed`, `publishChecks[]` (`code`, `label`, `severity`,
`passed`, `message`), `blockers[]`, `warnings[]`. Uploaded report photos are served by
`GET /reports/{reportId}/images/{imageId}` (authorised for `STAFF`/`ADMIN` even before publishing).

### OwnedReportResponse

Returned by report creation, owner read/update/recovery, and admin moderation detail. Fields:
`reportId`, `reportKind`, `categoryId`, `categoryCode`, `title`, `publicDescription`, `occurredAt`,
`eventLocationId`, `eventLocationDescription`, `publicationStatus`, `privateIdentifiers`,
`recoveryStatus`, `foundItemStatus`, `storageArrangementCode`, `storageLocationId`, `valuable`, `images`,
`imageOrigin`, `defaultImageKey`, `eventLocationUnknown`. `storageLocationId` is the latest custody
event's storage location (nullable), so the owner edit form can prefill the current location without
asking the user to reselect it. `PublicItemResponse` carries the same
`eventLocationUnknown` flag and a nullable `eventLocationDescription`. `images[]` entries and the
two provenance fields follow the same rules as section 3.

### GET `/reports/mine`

Authenticated. Filters `kind`, `status`, `page`, `size`. **200** `ReportPage<OwnedReportResponse>`
including private identifiers for the owner.

### GET / PUT / DELETE `/reports/{reportId}`

Owner-only read/update/withdraw. **200** `OwnedReportResponse`; `204` on withdraw. `PUT` accepts the
same fields as report creation (including `storageArrangementCode`, `storageLocationId`, `valuable`
for found reports). Withdraw records history; it does not delete rows. Recovered lost reports and
found reports with active claims or reserved/returned items are locked (`409 REPORT_RECOVERED_LOCKED`,
`REPORT_HAS_ACTIVE_CLAIM`, `REPORT_NOT_EDITABLE`, `REPORT_NOT_WITHDRAWABLE`). Foreign/unknown reports
return `404 REPORT_NOT_FOUND`.

A `PUBLISHED` report whose public fields change (title, public description, category, event time,
location/unknown flag, or found-item `valuable`) is returned to `IN_REVIEW` in the same transaction
with a `report_status_history` row and audit `REPORT_RESUBMITTED_FOR_REVIEW`; it is hidden from
public pages and matching until staff publish it again. Changing only private identifiers or found
safekeeping fields keeps it `PUBLISHED`.

### POST `/reports/{reportId}/recovery`

Owner-only + CSRF. `{ "reason": "Owner recovered the item." }` (reason optional, max 500); marks an
open lost notice recovered and writes recovery history. **200** updated `OwnedReportResponse`.
Errors: `400 NOT_A_LOST_REPORT`, `409 ITEM_ALREADY_RECOVERED`.

### Report image provenance rules

- `imageOrigin` is one of `USER_UPLOAD`, `DEFAULT`, or `NONE`.
- `USER_UPLOAD`: one or more photos were uploaded by the owner (`item_images.image_origin =
  'USER_UPLOAD'`). Only these images are served, listed, and considered by matching.
- `DEFAULT`: no uploaded photo; the server derives a placeholder illustration key
  (`defaultImageKey`) from the report title/category. No placeholder row is stored in `item_images`
  and no placeholder file exists in report image storage.
- `NONE`: no uploaded photo and no placeholder key could be derived.
- On the database, `item_images` allows stored rows to be `USER_UPLOAD` or `DEFAULT` (V12 CHECK
  constraint), and API reads (`imagesForReport`) return only `USER_UPLOAD` rows; `NONE` is
  represented by the absence of a row.

### POST `/reports/{reportId}/images`

Owner-only + CSRF, `multipart/form-data` with part `file` and optional query parameter `altText`.
Accepts PNG, JPEG, or WebP up to 5 MiB. A report may have at most five photos; the report row is
locked while the limit is checked so concurrent uploads cannot exceed it. The server validates the
file signature/content rather than trusting the client media type, stores the file outside MySQL,
records metadata only, audits `REPORT_IMAGE_ADDED`, and schedules matching recomputation after
commit. **201** `ReportImageResponse` with `Location: /api/v1/reports/{reportId}/images/{imageId}`:

```json
{
  "imageId": 7, "mediaType": "image/png", "sizeBytes": 48213,
  "altText": "Blue wallet on the desk", "uploadedAt": "2026-12-11T15:35:00",
  "imageOrigin": "USER_UPLOAD"
}
```

Images can be uploaded while the report is editable (`SUBMITTED`, `IN_REVIEW`, `PUBLISHED`); a
found report with an active claim, reservation, or completed handover and a recovered lost report
are locked (`409 REPORT_IMAGES_LOCKED`). Other errors: `400 INVALID_IMAGE_FILE`,
`409 IMAGE_LIMIT_REACHED`, `413 UPLOAD_TOO_LARGE`.

Uploading, replacing, or removing a photo on a `PUBLISHED` report also returns it to `IN_REVIEW`
(history reason `Report photo changed...`, audit `REPORT_RESUBMITTED_FOR_REVIEW`); photo changes on
`SUBMITTED`/`IN_REVIEW` reports leave the status unchanged.

### GET `/reports/{reportId}/images/{imageId}`

Authenticated; owner, `STAFF`, or `ADMIN`. Streams the stored upload inline with
`X-Content-Type-Options: nosniff`. Published-report images are publicly cacheable for one hour
(`Cache-Control: max-age=3600, public`); non-public images use `no-store`. Foreign or unknown →
`404 REPORT_IMAGE_NOT_FOUND`.

### PUT `/reports/{reportId}/images/{imageId}`

Owner-only + CSRF. Replaces an existing uploaded photo. Same constraints as upload
(PNG/JPEG/WebP, 5 MiB, `multipart/form-data` part `file`, optional `altText` query parameter); the
image ID is preserved, the old file is removed after commit, the change is audited as
`REPORT_IMAGE_REPLACED`, and matching recomputation is scheduled after commit. The report must be
editable and the image must belong to it. On a published report the replacement returns the report
to `IN_REVIEW` (see upload). **200** updated `ReportImageResponse`. Errors: `400
INVALID_IMAGE_FILE`, `404 REPORT_IMAGE_NOT_FOUND`, `409 REPORT_IMAGES_LOCKED`, `413 UPLOAD_TOO_LARGE`.

### DELETE `/reports/{reportId}/images/{imageId}`

Owner-only + CSRF. Removes one uploaded image while the report remains editable; the file is
deleted after commit, audited as `REPORT_IMAGE_REMOVED`, and matching recomputation is scheduled.
On a published report the removal returns the report to `IN_REVIEW` (see upload).
**204**. Errors: `404 REPORT_IMAGE_NOT_FOUND`, `409 REPORT_IMAGES_LOCKED`.

### GET `/admin/reports`

`STAFF` or `ADMIN`. Filters `kind`, `status` (default `SUBMITTED`), `page`, `size`. **200**
`ReportPage<PublicItemResponse>` moderation queue (public fields only, including image provenance
fields).

### GET `/admin/reports/{reportId}`

`STAFF` or `ADMIN`. **200** `OwnedReportResponse` including private identifiers.

### PATCH `/admin/reports/{reportId}/moderation`

`STAFF` or `ADMIN` + CSRF.

```json
{ "status": "PUBLISHED", "reason": "Public facts reviewed." }
```

Valid transitions: `SUBMITTED`?`IN_REVIEW|PUBLISHED|REJECTED`; `IN_REVIEW`?`SUBMITTED|PUBLISHED|REJECTED`;
`PUBLISHED`?`EXPIRED|ARCHIVED`. A rejection requires a non-blank reason; the decision is persisted
with actor/reason in status history, audited, notified to the reporter, and publication triggers
asynchronous match recomputation after commit.

Publishing validates the report with the same checks returned by `review-context`: missing
title/description, inactive category, missing date, missing location (neither description nor
explicit unknown), or a found item without a valid active arrangement, required storage location
and custodian, or in a reserved/returned state fails with `409 REPORT_INCOMPLETE` and leaves the
publication status unchanged. A missing optional photo or an `AWAITING_STORAGE` found item is a
warning only. **204**. Errors: `400 MODERATION_REASON_REQUIRED`, `409 INVALID_REPORT_TRANSITION`,
`409 REPORT_INCOMPLETE`, `409 REPORT_HAS_ACTIVE_CLAIM`, `409 ITEM_STATE_LOCKED`. Found reports
with active claims or reserved/returned items cannot be archived or expired.

Publishing sets `expires_at` (when `NULL` or already in the past) to the current UTC time plus
`reports.default_expiry_days` (seeded as 90), clearing any earlier expiry-warning marker.
**Automatic expiry:** a scheduled sweep (`ReportExpiryScheduler`; interval
`app.reports.expiry-check-interval-ms`, default 1 hour, initial delay 60 s) sends one
`REPORT_EXPIRING` notification per report when `expires_at` is within `reports.expiry_warning_days`
(seeded as 7) days, then archives expired `PUBLISHED` reports to `ARCHIVED` only when there is no
`PENDING`/`UNDER_REVIEW`/`ADDITIONAL_INFO_REQUESTED`/`APPROVED` claim, no `SCHEDULED` handover, and
no found item in `AWAITING_STORAGE`, `RESERVED_FOR_COLLECTION`, or `RETURNED`. Archiving writes a
`PUBLISHED` to `ARCHIVED` history row with a null (system) actor, audit `REPORT_ARCHIVED_AUTOMATICALLY`,
a `REPORT_ARCHIVED` owner notification, and recomputes matching. Both steps are idempotent.

## 5. Claims and evidence

### POST `/claims`

Authenticated + CSRF.

```json
{
  "foundReportId": 429,
  "privateSubmission": "A private detail only the owner would know.",
  "declarationAccepted": true,
  "typedSignature": "Chaima Abouhas"
}
```

`privateSubmission` is 20–4,000 characters. The found report must be published/available and not
owned by the claimant. The current declaration text is available from `GET /claims/declaration`
(`version`, `title`, `paragraphs`, `text`; version `2026-12-v1`). `declarationAccepted` must be
`true` and `typedSignature` must match the claimant's account display name after trimming and
collapsing spaces (case-insensitive); the accepted version, full text snapshot, typed signature,
claimant identity and acceptance time are stored in `claim_declarations` and returned in
`ClaimDetailsResponse.declaration`. **201** `ClaimDetailsResponse` with
`Location: /api/v1/claims/{claimId}`; errors `400`, `400 CLAIM_DECLARATION_REQUIRED`,
`400 CLAIM_SIGNATURE_REQUIRED|CLAIM_SIGNATURE_MISMATCH`, `404 FOUND_REPORT_NOT_FOUND`,
`409 ITEM_NOT_CLAIMABLE`, `409 OWN_REPORT_CANNOT_BE_CLAIMED`, `409 DUPLICATE_ACTIVE_CLAIM`.

`ClaimDetailsResponse` fields: `claimId`, `foundReportId`, `reportTitle`, `claimantId`,
`claimantDisplayName`, `status`, `privateSubmission`, `createdAt`, `updatedAt`, `statusHistory`,
`claimantResponses`, `evidence` (each entry `{ evidenceId, mediaType, sizeBytes, uploadedAt }`),
`declaration` (`declarationId`, `claimId`, `claimantId`, `claimantDisplayName`,
`declarationVersion`, `declarationText`, `typedSignature`, `acceptedAt`, or `null` for claims
created before declarations were introduced).

### GET `/claims/declaration`

Authenticated. Returns the current versioned declaration template: `version` (`2026-12-v1`),
`title`, `paragraphs[]`, and `text` (paragraphs joined by blank lines). Used by the claim form and
stored as the snapshot on each new claim.

### GET `/claims`

Authenticated. Optional `status`, pagination. **200** `ReportPage<ClaimSummaryResponse>`
(`claimId`, `foundReportId`, `reportTitle`, `status`, `createdAt`, `updatedAt`).

### GET `/claims/{claimId}`

Claimant-only. **200** `ClaimDetailsResponse` with private submission, status history, responses,
evidence metadata. Foreign claim → `404 CLAIM_NOT_FOUND`.

### POST `/claims/{claimId}/cancel`

Claimant + CSRF. Allowed only for `PENDING`/`ADDITIONAL_INFO_REQUESTED`; **200** updated claim;
`409 CLAIM_NOT_CANCELLABLE`.

### POST `/claims/{claimId}/responses`

Claimant + CSRF. `{ "responseText": "at least 10 characters" }` (10–4,000); only after
`ADDITIONAL_INFO_REQUESTED`; appends the response and returns the claim to `PENDING`. **200**.
Errors: `409 CLAIM_RESPONSE_NOT_REQUESTED`, `409 CLAIM_STATUS_CHANGED`.

### POST `/claims/{claimId}/evidence`

Claimant + CSRF, `multipart/form-data` with one `file` part. PNG/JPEG/PDF, max 5 MiB, max five files
per claim. Content is validated from the file bytes; files are stored in the private evidence
directory outside MySQL under an opaque generated key, and only metadata is stored in the database.
**201** `ClaimEvidenceResponse` (`evidenceId`, `mediaType`, `sizeBytes`, `uploadedAt`) with
`Location: /api/v1/claims/{claimId}/evidence/{evidenceId}`; `400 INVALID_EVIDENCE_FILE`,
`409 EVIDENCE_LIMIT_REACHED|CLAIM_EVIDENCE_LOCKED`, `413 UPLOAD_TOO_LARGE`.

### GET `/claims/{claimId}/evidence/{evidenceId}`

Claimant-only. Streams the private file with `Cache-Control: no-store`, `private`,
`X-Content-Type-Options: nosniff`, and an attachment disposition (`claim-evidence-{evidenceId}`).
**200** binary; `404 EVIDENCE_NOT_FOUND` for unknown/foreign evidence.

### GET `/admin/claims`

`STAFF` or `ADMIN`. Optional `status`, pagination. **200** `ReportPage<AdminClaimSummaryResponse>`.

### GET `/admin/claims/{claimId}`

`STAFF` or `ADMIN`. **200** `ClaimDetailsResponse` (private review view, including `declaration`).

### GET `/admin/claims/{claimId}/context`

`STAFF` or `ADMIN`; regular users receive `403`. **200** `ClaimReviewContextResponse`:
`claim` (`ClaimDetailsResponse` incl. declaration, private submission, evidence metadata and
history), `claimant` (`userId`, `displayName`, `email`, `universityId`, `affiliationType`,
`department`, `affiliationStatus`, `accountStatus`, `roles`), `report` (the full
`ReportReviewContextResponse`), `otherClaims[]`, `decisionOpen`, `approvalAllowed`,
`decisionChecks[]` (`code`, `label`, `severity`, `passed`, `message`), `approvalBlockers[]`,
`warnings[]`. The claim form and the handover screen use this context to show the signed
declaration, actual report photos, private evidence previews, matching information, current
custody/availability history, and the checks that block approval (for example an item that is not
published or no longer available).

### PATCH `/admin/claims/{claimId}/status`

`STAFF` or `ADMIN` + CSRF.

```json
{ "status": "APPROVED", "decisionReason": "Ownership evidence verified at the desk." }
```

Allowed targets: `UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, `APPROVED`, `REJECTED`; reason
(optional field, max 1,000) required for the last three (`400 CLAIM_DECISION_REASON_REQUIRED`).
Approval atomically reserves the item (`RESERVED_FOR_COLLECTION`). **200** updated claim. Errors:
`400 INVALID_CLAIM_STATUS|CLAIM_STATUS_REQUIRED`, `403 CLAIM_REVIEW_CONFLICT` (reviewer is the
claimant or found-report owner), `409 INVALID_CLAIM_TRANSITION|ITEM_NOT_AVAILABLE_FOR_APPROVAL|
CLAIM_STATUS_CHANGED`.

### GET `/admin/claims/{claimId}/evidence/{evidenceId}`

`STAFF` or `ADMIN`. Downloads private claim evidence for review. Same `no-store`, `nosniff`, and
attachment (`claim-evidence-{evidenceId}`) headers as the claimant download. **200** binary; `404
EVIDENCE_NOT_FOUND`; `500 EVIDENCE_READ_FAILED` if the stored file cannot be read.

## 6. Matching

The matcher is the explainable rule-based scorer `rules-v3` over public report data and actual
uploaded photo content. A report with `eventLocationUnknown: true` never earns `LOCATION` points and is explained as `LOCATION_UNKNOWN`; known-location same-place/shared-term scoring is unchanged. Seven weighted factors with default weights:

| Factor | Default weight | Signal |
|---|---:|---|
| `IMAGE` | 30 | Content-based photo similarity (grayscale layout, edges, color/brightness histograms, difference hashes, edge-orientation gradients) |
| `CATEGORY` | 15 | Same category (partial for generic `OTHER`) |
| `NAME` | 15 | Report title terms with synonyms, word forms, and conflict penalties |
| `DESCRIPTION` | 15 | Public description terms |
| `CHARACTERISTICS` | 15 | Distinguishing details such as color, material, condition, and notes |
| `DATE` | 5 | Event-time proximity (supporting evidence only) |
| `LOCATION` | 5 | Canonical location or reported location terms (supporting evidence only) |

Total weight is 100. Default thresholds are `minimumScore` (possible match) **45** and
`strongScore` **75**; strength is `STRONG` at or above `strongScore`, otherwise `POTENTIAL`.

Behaviour notes:

- **Image provenance in matching:** only `USER_UPLOAD` photos are compared. `DEFAULT` placeholder
  illustrations are never stored, never loaded, and never contribute; when either side has no usable
  uploaded photo, the factor is recorded as `IMAGE` with `0.00` points and explanation code
  `IMAGE_NOT_PROVIDED`, and the image weight is spread proportionally across the remaining factors
  so text-only reports are not penalised for missing photos.
- **Duplicate upload cap:** if the exact same uploaded file (same SHA-256) appears on both reports,
  visual similarity is capped at **0.50** and the factor is explained as `IMAGE_DUPLICATE_UPLOAD`.
- **No automatic decisions:** dates and locations can never create a match on their own, a generic
  `OTHER` category is only partial evidence, and strong title or colour conflicts lower the score.
- **Visibility:** only suggestions at or above `minimumScore` for eligible published reports (open
  lost notices, available found items) are persisted and notified; weaker pairs are not stored.
- **Asynchronous recomputation:** eligible report/image/moderation changes schedule matching
  recomputation after the surrounding transaction commits, in a fresh `READ_COMMITTED` transaction on
  a bounded worker pool. Failed recomputations are retried (default 3 attempts) and kept for a
  periodic repair task. Only one current snapshot exists per lost/found pair and algorithm version;
  older snapshots remain stored for history and stale rows are skipped when listing.
- **Settings changes:** `GET /admin/matching/settings` returns `algorithmVersion`, thresholds and
  factor weights; weights are **read-only** through the API/UI. `PUT /admin/matching/settings`
  validates and saves thresholds only, audits the change, and reconciles immediately. Lowering
  `minimumScore` makes newly eligible pairs appear; raising it hides pairs below the new minimum.
  Operator-side weight changes in `system_settings` are included in the configuration and snapshot
  fingerprints and produce fresh snapshots on reconciliation; reconciliation is also applied at
  startup/first use when the stored `matching.applied_configuration` (written on startup/first
  reconcile) differs, and legacy snapshots are retired by V11.
- **Review:** strength (`POTENTIAL`/`STRONG`) is separate from administrator review
  (`PENDING`/`CONFIRMED`/`DISMISSED`). A match or its confirmation never approves a claim, reserves
  an item, or records a return.

Match factor entries (`MatchFactorResponse`):

```json
{
  "factorCode": "IMAGE", "displayName": "Photo similarity",
  "contributionPoints": 28.22, "explanationCode": "IMAGE_VERY_SIMILAR",
  "explanation": "The public photos look very similar in layout, shape, and color."
}
```

Factor `explanationCode` values include `IMAGE_VERY_SIMILAR`, `IMAGE_SIMILAR`,
`IMAGE_SOME_SIMILARITY`, `IMAGE_LOW_SIMILARITY`, `IMAGE_DUPLICATE_UPLOAD`, `IMAGE_NOT_PROVIDED`,
`CATEGORY_SAME`, `CATEGORY_BROAD_MATCH`, `CATEGORY_DIFFERENT`, `NAME_CLOSE`, `NAME_SHARED_WORDS`,
`NAME_DIFFERENT_DETAILS`, `NAME_NO_OVERLAP`, `DESCRIPTION_SHARED_TERMS`, `DESCRIPTION_SOME_OVERLAP`,
`DESCRIPTION_NO_OVERLAP`, `DESCRIPTION_NOT_PROVIDED`, `CHARACTERISTICS_MATCH`,
`CHARACTERISTICS_SOME_OVERLAP`, `CHARACTERISTICS_NO_OVERLAP`, `CHARACTERISTICS_CONFLICT`,
`CHARACTERISTICS_NOT_PROVIDED`, `DATE_WITHIN_24_HOURS`, `DATE_WITHIN_3_DAYS`,
`DATE_WITHIN_7_DAYS`, `DATE_WITHIN_14_DAYS`, `DATE_WITHIN_30_DAYS`, `DATE_OLDER`, `DATE_UNKNOWN`,
`LOCATION_SAME`, `LOCATION_SHARED_TERMS`, `LOCATION_NO_OVERLAP`, `LOCATION_NOT_PROVIDED`.

### GET `/matches`

Authenticated. Optional `strength` (`POTENTIAL`/`STRONG`), `page`, `size`. **200**
`ReportPage<UserMatchResponse>` listing current `rules-v3` snapshots involving the signed-in user's
reports at or above the current `minimumScore`. Fields: `suggestionId`, `ownReportId`,
`otherReport` (public preview: `reportId`, `reportKind`, `categoryCode`, `categoryName`, `title`,
`publicDescription`, `occurredAt`, `eventLocationDescription`, `foundItemStatus`), `score`,
`strength`, `reviewStatus`, `createdAt`, `factors` (seven `MatchFactorResponse` entries). Stale,
dismissed, or no-longer-eligible rows are skipped rather than failing the whole response. Invalid
`strength`/page → `400 INVALID_MATCH_STRENGTH|INVALID_PAGE`.

### GET `/matches/{suggestionId}`

Report owner. **200** `UserMatchResponse`; foreign/dismissed/unknown → `404 MATCH_NOT_FOUND`; a
no-longer-eligible current snapshot (including one below the threshold) returns
`409 MATCH_SUGGESTION_STALE`.

### POST `/matches/{suggestionId}/dismiss`

Report owner + CSRF. Hides the suggestion for that user only. **200**
`{ "suggestionId": 7013, "dismissed": true }`. Foreign/unknown/already dismissed → `404`.

### GET `/admin/matches`

`STAFF` or `ADMIN`. Filters `reviewStatus` (`PENDING`/`CONFIRMED`/`DISMISSED`), `strength`,
`page`, `size`. **200** `ReportPage<AdminMatchSummaryResponse>`.

### GET `/admin/matches/{suggestionId}`

`STAFF` or `ADMIN`. **200** `AdminMatchDetailsResponse`: `suggestionId`, `lostReport` and
`foundReport` previews, `algorithmVersion` (`rules-v3`), `score`, `strength`, `reviewStatus`,
`createdAt`, `factors`, `reviewHistory` (`historyId`, `fromStatus`, `toStatus`, `changedBy`,
`reason`, `changedAt`).

### PATCH `/admin/matches/{suggestionId}/review`

`STAFF` or `ADMIN` + CSRF.

```json
{ "status": "CONFIRMED", "reason": "Public report facts are consistent." }
```

`status` is `CONFIRMED` or `DISMISSED`; `reason` is required (max 1,000). Only a pending current
snapshot at or above the threshold can be reviewed. Confirmation notifies both owners (`MATCH_CONFIRMED`).
**200** updated `AdminMatchDetailsResponse`. Errors: `400` validation, `404 MATCH_NOT_FOUND`,
`409 MATCH_SUGGESTION_STALE|MATCH_ALREADY_REVIEWED|MATCH_REVIEW_CHANGED`.

### GET / PUT `/admin/matching/settings`

`ADMIN` (+ CSRF for PUT). **200** `MatchingSettingsResponse`:

```json
{
  "minimumScore": 45.00,
  "strongScore": 75.00,
  "weights": {
    "IMAGE": 30, "CATEGORY": 15, "NAME": 15, "DESCRIPTION": 15,
    "CHARACTERISTICS": 15, "DATE": 5, "LOCATION": 5
  },
  "algorithmVersion": "rules-v3"
}
```

`PUT` accepts `{ "minimumScore": 45, "strongScore": 75 }` (both required, 0–100, `strongScore >
minimumScore`). Invalid thresholds → `400 INVALID_MATCH_THRESHOLDS`. The update is audited, returns
the updated settings, and reconciles current snapshots immediately.

### POST `/admin/matching/settings/reconcile`

`ADMIN` + CSRF. Recomputes current snapshots for every eligible published report and returns
`{ "reportsRecomputed": 25, "algorithmVersion": "rules-v3" }`.

## 7. Safekeeping

Custody routes (`/admin/found-reports/**`) require `STAFF` or `ADMIN` (+ CSRF on writes). Guidance
settings require `ADMIN`.

### GET `/admin/found-reports/{reportId}/safekeeping`

`STAFF` or `ADMIN`. **200** `SafekeepingDetailsResponse`: `foundReportId`, `reportTitle`,
`publicationStatus`, `foundItemStatus`, `currentCustody`, `custodyHistory`, `availabilityHistory`,
`activeClaimExists`. Custody event fields: `custodyEventId`, `eventType`, `arrangementId`,
`arrangementCode`, `arrangementName`, `storageLocationId`, `storageLocationCode`,
`storageLocationName`, `custodianUserId`, `custodianDisplayName`, `recordedBy`,
`recordedByName`, `notes`, `occurredAt`, `recordedAt`, and previous-state fields
`previousArrangementId`, `previousArrangementCode`, `previousArrangementName`,
`previousStorageLocationId`, `previousStorageLocationCode`, `previousStorageLocationName`,
`previousCustodianUserId`, `previousCustodianDisplayName` (all null for the first event;
backfilled by V15 for older rows and populated on every new event). Availability history
fields: `historyId`, `fromState`, `toState`, `changedBy`, `reason`, `changedAt`.

### POST `/admin/found-reports/{reportId}/safekeeping/events`

`STAFF` or `ADMIN` + CSRF.

```json
{
  "eventType": "TRANSFERRED",
  "arrangementCode": "DESIGNATED_OFFICE",
  "storageLocationId": 4,
  "custodianUserId": 9002,
  "notes": "Moved from the finder to the campus property desk.",
  "occurredAt": "2026-12-22T10:15:00"
}
```

Appends a custody event, copying the latest custody event's arrangement/location/custodian into
the new event's `previous_*` fields and storing `recorded_by` from the authenticated administrator.
Validates arrangement requirements and event time (not future-dated, not older than the latest
event). A complete `DEPOSITED` event can move `AWAITING_STORAGE` → `AVAILABLE`; an `AVAILABLE` item
accepts `DEPOSITED`/`TRANSFERRED`, including while a claim is pending; a
`RESERVED_FOR_COLLECTION` item accepts only `TRANSFERRED` (so its storage location or custodian
can change during an active claim) and `RETURNED` items are read-only. Custody events never change
report details, claim status or availability (except the initial deposit transition), and handover
completion appends a `COLLECTED` event with the previous custody state. **200** updated safekeeping
details. The request enum and DB CHECK include the stored lifecycle values `REPORTED`, `DEPOSITED`,
`TRANSFERRED`, `RELEASED`, `COLLECTED`; the manual custody endpoint accepts only `DEPOSITED` or
`TRANSFERRED` (`REPORTED` is created on report submission, `COLLECTED` on handover completion) and
rejects other values with `400 INVALID_CUSTODY_EVENT_TYPE`.
Errors: `400 INVALID_STORAGE_ARRANGEMENT|INVALID_STORAGE_LOCATION|CUSTODIAN_REQUIRED|
STORAGE_LOCATION_REQUIRED|CUSTODY_EVENT_IN_FUTURE|INVALID_CUSTODY_EVENT_TYPE`,
`404 FOUND_REPORT_NOT_FOUND`,
`409 ITEM_ALREADY_RETURNED|DEPOSIT_REQUIRED|RESERVED_ITEM_TRANSFER_ONLY|CUSTODY_HISTORY_MISSING|
CUSTODY_EVENT_OUT_OF_ORDER|ITEM_STATUS_CHANGED`.

### PATCH `/admin/found-reports/{reportId}/safekeeping/availability`

`STAFF` or `ADMIN` + CSRF. `{ "status": "AVAILABLE", "reason": "..." }`; only
`AWAITING_STORAGE`/`AVAILABLE` are accepted. A reason is required whenever the status actually
changes (`400 AVAILABILITY_REASON_REQUIRED`). Target `RESERVED_FOR_COLLECTION`/`RETURNED` is
rejected (`409 INVALID_SAFEKEEPING_TRANSITION`), an item controlled by a claim/handover returns
`409 ITEM_STATE_CONTROLLED_BY_CLAIMS_OR_HANDOVER`, moving to `AWAITING_STORAGE` with active claims
returns `409 ITEM_HAS_ACTIVE_CLAIMS`, and `AVAILABLE` requires recorded custody details
(`409 CUSTODY_DETAILS_REQUIRED`) under an active arrangement (`409 CUSTODY_ARRANGEMENT_INACTIVE`).
Reservation/return are owned by claim approval and handover
completion; the UI explains why those statuses cannot be selected manually and why suspension is
unavailable while a claim is active. **200** updated details.

### GET / PUT `/admin/safekeeping/settings`

`ADMIN` (+ CSRF for PUT). Reads or replaces the configurable valuable-item guidance and contact
instructions:

```json
{
  "valuableGuidance": "Potentially valuable items may need special handling. Confirm the appropriate procedure with university police or designated staff.",
  "contactInstructions": "Contact the property desk during opening hours and quote the report reference."
}
```

Both fields are required, non-blank, and at most 1,000 characters. **200**
`SafekeepingSettingsResponse`. This is configurable guidance for the university's own procedure;
review it before relying on it. Writes are audited as `SAFEKEEPING_SETTINGS_UPDATED`. Validation
errors → `400 VALIDATION_FAILED`.

## 8. Handovers

All `/admin/handovers/**` routes require `STAFF` or `ADMIN` (+ CSRF on writes).

### GET `/handovers/mine`

Authenticated claimant. Optional `outcome`, pagination. **200** `ReportPage<HandoverSummaryResponse>`.

### GET `/handovers/{handoverId}`

Claimant-only. **200** details/history; foreign → `404 HANDOVER_NOT_FOUND`.

### POST `/admin/handovers`

`STAFF` or `ADMIN` + CSRF.

```json
{ "claimId": 249, "scheduledAt": "2026-12-12T10:00:00", "collectionInstructions": "Main desk; bring ID." }
```

Requires an approved claim, published/reserved item, custody history, future time, and no existing
non-cancelled handover. **201** `HandoverDetailsResponse` with
`Location: /api/v1/admin/handovers/{handoverId}`; errors `400 INVALID_HANDOVER_TIME`,
`403 HANDOVER_CONFLICT_OF_INTEREST`, `404 CLAIM_NOT_FOUND|FOUND_REPORT_NOT_FOUND`,
`409 CLAIM_NOT_APPROVED|ITEM_NOT_RESERVED|HANDOVER_ALREADY_SCHEDULED|CUSTODY_HISTORY_MISSING|
INVALID_CLAIMANT`.

### GET `/admin/handovers`

`STAFF` or `ADMIN`. Optional `outcome`, pagination. **200**
`ReportPage<AdminHandoverSummaryResponse>`.

### GET `/admin/handovers/{handoverId}`

`STAFF` or `ADMIN`. **200** `HandoverDetailsResponse` (details + history).

### PATCH `/admin/handovers/{handoverId}/cancel`

`STAFF` or `ADMIN` + CSRF. `{ "reason": "..." }` (required, max 1,000); scheduled only; reservation
retained. **200** updated details; `409 HANDOVER_NOT_CANCELLABLE|HANDOVER_STATUS_CHANGED`.

### PATCH `/admin/handovers/{handoverId}/complete`

`STAFF` or `ADMIN` + CSRF.

```json
{ "completedAt": "2026-12-12T10:05:00", "completionNotes": "ID checked; claimant acknowledged receipt." }
```

Confirms physical collection, sets item `RETURNED`, appends custody/state/history, notifies
claimant. A reviewer other than the claimant or report owner must confirm. **200** updated details;
`400 INVALID_HANDOVER_TIME|HANDOVER_TIME_PRECEDES_CUSTODY`; `403 HANDOVER_CONFLICT_OF_INTEREST`;
`409 HANDOVER_NOT_SCHEDULED|ITEM_NOT_RESERVED|HANDOVER_ALREADY_COMPLETED|HANDOVER_STATUS_CHANGED`.

## 9. Notifications and live stream

### GET `/notifications`

Authenticated. `unreadOnly` (default false), pagination. **200** `ReportPage<NotificationResponse>`.
Fields: `notificationId`, `eventType`, `title`, `body`, `reportId`, `claimId`, `suggestionId`,
`createdAt`, `readAt`. Each persisted event carries an internal per-recipient `dedupe_key` protected
by a unique constraint, so retried or repeated logical events return the existing record and are
never pushed twice. The SPA uses the event type and resource ID to deep-link "Open related record"
to the exact suggestion, claim, staff claim review, owned report, or related notice.

`CLAIM_SUBMITTED_REVIEW` notifications are sent to every `ACTIVE` account with `STAFF` or `ADMIN`
(suspended accounts are excluded), so staff and administrators both see new claims. Lifecycle
notifications also include `REPORT_EXPIRING` (once per report/expiry date) and `REPORT_ARCHIVED`
(automatic expiry archive).

### GET `/notifications/unread-count`

Authenticated. **200** `{ "unreadCount": 3 }`.

### GET `/notifications/{notificationId}`

Recipient-only. **200** notification; foreign/unknown → `404 NOTIFICATION_NOT_FOUND`.

### PATCH `/notifications/{notificationId}/read`

Recipient + CSRF. Idempotent; **200** notification with `readAt`.

### POST `/notifications/read-all`

Recipient + CSRF. **200** `{ "updated": 3 }`.

### STOMP `/api/v1/ws`

Authenticated WebSocket handshake using the JWT cookie or `Authorization: Bearer`. Subscribe to
`/user/queue/notifications`. After-commit payloads use the same `NotificationResponse` shape. REST
inbox remains the fallback. In the single-origin production image and the Vite dev proxy, WebSocket
upgrades for `/api` (including `/api/v1/ws`) are forwarded to the API.

## 10. Account administration

All routes require `ADMIN` (+ CSRF on writes).

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/admin/accounts` | Paginated search with `q`, `role`, `status`, `affiliation`, `page`, `size`. |
| `GET` | `/admin/accounts/{userId}` | One account including private affiliation fields (`AdminAccountResponse` adds `createdAt`). |
| `PATCH` | `/admin/accounts/{userId}/staff` | `{ "staff": true|false }` grants/revokes `STAFF`. |
| `PATCH` | `/admin/accounts/{userId}/status` | `{ "status": "ACTIVE"|"SUSPENDED", "reason": "..." }`. Self-suspension (`409 CANNOT_SUSPEND_SELF`) and removing/suspending the last active administrator (`409 LAST_ADMIN`) are rejected. |
| `PATCH` | `/admin/accounts/{userId}/verification` | `{ "status": "UNVERIFIED"|"PENDING"|"VERIFIED"|"REJECTED", "note": "..." }`. |

`GET /admin/me` is available to `STAFF` and `ADMIN`. `GET /admin/analytics/**`,
`/admin/audit-logs/**`, `/admin/categories/**`, `/admin/locations/**`,
`/admin/storage-locations/**`, `/admin/matching/settings/**`,
`/admin/safekeeping/settings/**`, and `/admin/accounts/**` remain `ADMIN`-only. The remaining
operational `/admin/**` workflow routes accept `ADMIN` or `STAFF`. Staff cannot grant staff, verify
affiliations, suspend accounts, or change reference data.

Granting/revoking `STAFF` and changing account status increment `users.auth_version`, so every JWT
issued before the change is rejected immediately with `401` and the account must sign in again.
The last-administrator safeguard counts only `ACTIVE` `ADMIN` accounts.

## 11. Analytics and audit

All routes require `ADMIN`.

### GET `/admin/analytics/overview`

**200**:

```json
{
  "totalUsers": 2, "publishedReports": 2, "lostReports": 1, "foundReports": 1,
  "openClaims": 1, "pendingClaims": 1, "approvedClaims": 0, "rejectedClaims": 0,
  "scheduledHandovers": 0, "completedHandovers": 0,
  "availableFoundItems": 1, "returnedFoundItems": 0,
  "recoveredLostItems": 0, "recoveryRatePercent": 0.0, "averageRecoveryDays": null
}
```

### GET `/admin/analytics/reports-by-category`

**200** array of `{ categoryId, categoryCode, categoryName, lostReports, foundReports,
totalReports }`.

### GET `/admin/analytics/reports-by-location`

**200** array of `{ locationId, locationCode, locationName, reportCount }` for configured campus
locations.

### GET `/admin/analytics/reports-by-status`

**200** array of `{ status, count }`.

### GET `/admin/analytics/claims-by-status`

**200** array of `{ status, count }`.

### GET `/admin/analytics/handovers-by-outcome`

**200** array of `{ outcome, count }`.

### GET `/admin/analytics/activity?days=30`

`days` is 7–90. **200** continuous array of
`{ date, reportsCreated, claimsSubmitted, handoversCompleted, matchesCreated }`; missing UTC dates
are zero-filled. Invalid range → `400 INVALID_ACTIVITY_RANGE`.

### GET `/admin/audit-logs`

Filters: `actionCode`, `resourceType`, `resourceId`, `actorId`, `from`, `to` (inclusive ISO dates),
`page`, `size`. **200** `ReportPage<AuditLogResponse>`:

```json
{
  "auditId": 88, "actorId": 12, "actorDisplayName": "Desk Administrator",
  "actionCode": "REPORT_MODERATED", "resourceType": "REPORT", "resourceId": 428,
  "eventSummary": "Report moderation status changed", "occurredAt": "2026-12-11T17:33:00"
}
```

Invalid date range/IDs/page → `400` (`INVALID_AUDIT_DATE_RANGE`, `INVALID_AUDIT_ACTION`,
`INVALID_AUDIT_RESOURCE_TYPE`, `INVALID_AUDIT_RESOURCE_ID`, `INVALID_AUDIT_ACTOR_ID`,
`INVALID_PAGE`).

## 12. Reference data

Public reads: `GET /categories` (active only), `GET /locations` (active only),
`GET /storage-arrangements`, `GET /storage-locations` (active only).

Admin CRUD (`ADMIN`; CSRF on writes), returning active and inactive entries:

- `/admin/categories` and `/admin/categories/{id}`
- `/admin/locations` and `/admin/locations/{id}`
- `/admin/storage-locations` and `/admin/storage-locations/{id}`

Request records:

- `CategoryRequest`: `{ code, displayName, active }` — `code` matches `[A-Za-z0-9][A-Za-z0-9_-]{1,47}`,
  `displayName` max 100.
- `LocationRequest`: `{ code, displayName, buildingName, active, verificationStatus, notes }` —
  `verificationStatus` is `VERIFIED`, `UNVERIFIED`, or `PENDING` (default `UNVERIFIED`).
- `StorageLocationRequest`: `{ code, displayName, campusLocationId, active }`.

Responses: `CategoryResponse` (`categoryId`, `code`, `displayName`, `active`),
`CampusLocationResponse` (`locationId`, `code`, `displayName`, `buildingName`, `verificationStatus`,
`notes`, `active`), `StorageLocationResponse` (`storageLocationId`, `code`, `displayName`,
`campusLocationId`, `active`). Deletion (`204`) is soft-deactivation where referenced; missing
resources → `404 RESOURCE_NOT_FOUND`, invalid campus location → `400 INVALID_CAMPUS_LOCATION`.

All mutations are audited with the acting administrator as `actor_id`: `CATEGORY_CREATED`,
`CATEGORY_UPDATED`, `CATEGORY_DEACTIVATED` (`resource_type = 'CATEGORY'`), `CAMPUS_LOCATION_CREATED`,
`CAMPUS_LOCATION_UPDATED`, `CAMPUS_LOCATION_DEACTIVATED` (`CAMPUS_LOCATION`), and
`STORAGE_LOCATION_CREATED`, `STORAGE_LOCATION_UPDATED`, `STORAGE_LOCATION_DEACTIVATED`
(`STORAGE_LOCATION`), with the affected row ID as `resource_id`.

## 13. Infrastructure routes

These routes are outside `/api/v1` and do not count toward the 97 API mappings.

### GET `/healthz`

Public, no authentication, no application data. **200** `{"status":"UP"}`. Used by container and
platform health checks.

### SPA shell forwarding (`SpaForwardController`)

When the built SPA is packaged with the API (single-origin production image), the following `GET`
routes forward to `index.html` so client-side routes work on refresh or deep link:

`/`, `/login`, `/register`, `/items/{id}`, `/reports/new`, `/reports/{id}/edit`, `/me`,
`/me/{section}`, `/admin`, `/admin/{section}`.

All of these `GET` routes are `permitAll`; static assets (`/assets/**`, `/favicon.svg`,
`/favicon.ico`, `/index.html`) are also public. API rules are unchanged: anything under `/api/**`
(including unknown paths) never falls through to the SPA shell and is still subject to the
authentication/authorization rules above (for example `GET /api/v1/users/me` without a token
returns `401`, not the SPA).
