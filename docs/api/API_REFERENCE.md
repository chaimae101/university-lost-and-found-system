# REST API Reference

Version: `v1` · Base path: `/api/v1` · Content type: `application/json` (multipart for evidence)

This reference documents the representative and workflow-critical endpoints in detail. The complete
route index (80 REST routes) is in `README.md` and `docs/PROJECT_TRACKER.md`. It is a hand-maintained
contract; a generated OpenAPI specification remains future work.

## 1. Conventions

### Authentication

- Browser clients receive a short-lived JWT in the HttpOnly `LF_ACCESS` cookie after login.
- Tools/tests may send `Authorization: Bearer <jwt>`.
- Public routes: `/auth/csrf`, `/auth/register`, `/auth/login`, `/auth/login`, `/admin/bootstrap`, and
  the read-only public item/reference routes.
- Operational `/admin/**` workflow routes require `STAFF` or `ADMIN`; sensitive account, reference,
  analytics, audit, matching-settings, and safekeeping-settings routes require `ADMIN`. Other
  `/api/v1/**` routes require authentication.

### CSRF

State-changing browser requests must send the `X-XSRF-TOKEN` header with the value of the
`XSRF-TOKEN` cookie. Call `GET /auth/csrf` first. Missing/invalid tokens return `403`.

### Errors

```json
{
  "timestamp": "2026-12-11T09:32:14.123Z",
  "status": 409,
  "code": "INVALID_CLAIM_TRANSITION",
  "message": "That claim status transition is not allowed."
}
```

Common statuses: `400` validation/invalid filter, `401` missing/expired token, `403` role/CSRF/conflict
of interest, `404` unknown or foreign resource, `409` state conflict/duplicate, `413` upload too large.

### Pagination and time

`page` is zero-based; `size` is 1–50 (default 20). Responses use:

```json
{ "content": [], "page": 0, "size": 20, "totalItems": 0, "totalPages": 0 }
```

`LocalDateTime` values are UTC without an offset (example `2026-12-11T17:30:00`). Query date filters
use ISO dates (`2026-12-11`).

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

`affiliationType` is `STUDENT`, `TEACHER`, `STAFF`, or `OTHER` (default `STUDENT`). The university ID is
private and unique; it never appears in public item responses and does not verify the account. New
accounts start `UNVERIFIED`.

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

Errors: `400` validation, `409 EMAIL_ALREADY_REGISTERED`, `409 UNIVERSITY_ID_ALREADY_REGISTERED`.

### POST `/auth/login`

Public + CSRF. Request `{ "email", "password" }`. **200** returns the same user shape and sets the
HttpOnly access cookie. Errors: `401` invalid credentials, `403` CSRF.

### POST `/auth/logout`

Authenticated + CSRF. Revokes the token identifier and clears the cookie. **204**.

### GET `/users/me`

Authenticated. **200** returns the current `AuthUserResponse` including private affiliation fields,
verification state, and account status. `PUT /users/me` with
`{ "displayName": "...", "universityId": "...", "affiliationType": "STUDENT", "department": "..." }`
updates the profile. Changing the university ID or affiliation type resets verification to
`UNVERIFIED`; changing only the display name or department preserves it.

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
| `page`, `size` | int | Pagination |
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
      "altText": "Blue wallet on the desk", "uploadedAt": "2026-12-11T15:35:00"
    }]
  }],
  "page": 0, "size": 20, "totalItems": 1, "totalPages": 1
}
```

Private identifiers, reporter university identity, and claim evidence are never included. Only
non-expired published reports are returned; recovered lost notices are hidden. Published found
reports expose the potentially-valuable flag as a workflow hint, not proof of value or an official
police registration.

### GET `/items/{reportId}`

Public. **200** `PublicItemResponse`; `404` if not published/unknown, expired, or if a lost notice is
already recovered.

### GET `/items/{reportId}/images/{imageId}`

Public for published reports. Unpublished images are visible only to the report owner, `STAFF`, or
`ADMIN`. Returns the stored image with `X-Content-Type-Options: nosniff`; published images are
publicly cacheable for one hour and non-public images use `no-store`.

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
  "occurredAt": "2026-12-11T15:30:00",
  "privateIdentifiers": "Optional private mark"
}
```

**201** `OwnedReportResponse` with `publicationStatus: "SUBMITTED"`. Errors: `400` validation.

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
request must satisfy that policy. `valuable` is an optional hint for items requiring special care; it
does not register the item with the police or assert an official procedure. **201**
`OwnedReportResponse`.

### GET `/reports/mine`

Authenticated. Filters `kind`, `status`, `page`, `size`. **200** `ReportPage<OwnedReportResponse>`
including private identifiers for the owner.

### GET / PUT / DELETE `/reports/{reportId}`

Owner-only read/update/withdraw. **200** updated report; `204` on withdraw. Withdraw records history;
it does not delete rows. Recovered lost reports and found reports with active claims or reserved/
returned items are locked (`409 REPORT_RECOVERED_LOCKED|REPORT_HAS_ACTIVE_CLAIM`).

### POST `/reports/{reportId}/recovery`

Owner-only + CSRF. `{ "reason": "Owner recovered the item." }`; marks an open lost notice recovered
and writes recovery history. **200** updated report.

### POST `/reports/{reportId}/images`

Owner-only + CSRF, `multipart/form-data` part `file`. Accepts PNG, JPEG, or WebP up to 5 MiB. A report
may have at most five images. The server validates the file signature and returns **201**
`ReportImageResponse`. Images can be uploaded while the report is editable; a found report with an
active claim, reservation, or completed handover is locked.

### DELETE `/reports/{reportId}/images/{imageId}`

Owner-only + CSRF. Removes one image while the report remains editable. **204**.

### GET `/admin/reports`

`STAFF` or `ADMIN`. Filters `kind`, `status` (default `SUBMITTED`), `page`, `size`. **200**
`ReportPage<PublicItemResponse>` moderation queue (public fields only).

### GET `/admin/reports/{reportId}`

`STAFF` or `ADMIN`. **200** `OwnedReportResponse` including private identifiers.

### PATCH `/admin/reports/{reportId}/moderation`

Admin + CSRF.

```json
{ "status": "PUBLISHED", "reason": "Public facts reviewed." }
```

Valid transitions: `SUBMITTED`→`IN_REVIEW|PUBLISHED|REJECTED`; `IN_REVIEW`→`SUBMITTED|PUBLISHED|REJECTED`;
`PUBLISHED`→`EXPIRED|ARCHIVED`. `STAFF` or `ADMIN` + CSRF. A rejection requires a non-blank
reason; the decision is persisted with actor/reason in status history, audited, and notified to the
reporter. **204**. Errors: `400 MODERATION_REASON_REQUIRED`,
`409 INVALID_REPORT_TRANSITION|REPORT_HAS_ACTIVE_CLAIM|ITEM_STATE_LOCKED`. Found reports with active
claims or reserved/returned items cannot be archived or expired.

## 5. Claims and evidence

### POST `/claims`

Authenticated + CSRF.

```json
{ "foundReportId": 429, "privateSubmission": "A private detail only the owner would know." }
```

`privateSubmission` is 20–4,000 characters. The found report must be published/available and not owned
by the claimant. **201** `ClaimDetailsResponse`; `409 ITEM_NOT_CLAIMABLE|OWN_REPORT_CANNOT_BE_CLAIMED|DUPLICATE_ACTIVE_CLAIM`.

### GET `/claims`

Authenticated. Optional `status`, pagination. **200** `ReportPage<ClaimSummaryResponse>`.

### GET `/claims/{claimId}`

Claimant-only. **200** `ClaimDetailsResponse` with private submission, status history, responses,
evidence metadata. Foreign claim → `404`.

### POST `/claims/{claimId}/cancel`

Claimant + CSRF. Allowed only for `PENDING`/`ADDITIONAL_INFO_REQUESTED`; **200** updated claim;
`409 CLAIM_NOT_CANCELLABLE`.

### POST `/claims/{claimId}/responses`

Claimant + CSRF. `{ "responseText": "at least 10 characters" }`; only after
`ADDITIONAL_INFO_REQUESTED`; appends the response and returns the claim to `PENDING`. **200**.

### POST `/claims/{claimId}/evidence`

Claimant + CSRF, `multipart/form-data` with one `file` part. PNG/JPEG/PDF, max 5 MiB, max five files.
**201** evidence metadata; `400` invalid content, `409` limit/locked, `413` oversized.

### GET `/claims/{claimId}/evidence/{evidenceId}`

Claimant or admin. Streams the private file with `no-store` and attachment disposition. **200**
binary; otherwise 404/403.

### GET `/admin/claims`

Admin. Optional `status`, pagination. **200** `ReportPage<AdminClaimSummaryResponse>`.

### GET `/admin/claims/{claimId}`

Admin. **200** `ClaimDetailsResponse` (private review view).

### PATCH `/admin/claims/{claimId}/status`

Admin + CSRF.

```json
{ "status": "APPROVED", "decisionReason": "Ownership evidence verified at the desk." }
```

Allowed targets: `UNDER_REVIEW`, `ADDITIONAL_INFO_REQUESTED`, `APPROVED`, `REJECTED`; reason required
for the last three. Approval reserves the item. **200** updated claim. Errors: `403` reviewer is
claimant/report owner; `409` invalid transition/item unavailable.

## 6. Matching

### GET `/matches`

Authenticated. Optional `strength` (`POTENTIAL`/`STRONG`), pagination. **200**
`ReportPage<UserMatchResponse>` with `score`, `strength`, `reviewStatus`, other public report preview,
and factor explanations (`CATEGORY`, `NAME`, `DESCRIPTION`, `CHARACTERISTICS`, `DATE`, `LOCATION`).
Only current `rules-v2` snapshots at or above the potential threshold for eligible reports are
listed; stale or ineligible rows are skipped rather than failing the whole response. Default weights
are 30/20/20/20/5/5 (dates and locations are supporting signals); only matches at or above the
threshold are persisted and notified.

### GET `/matches/{suggestionId}`

Report owner. **200** `UserMatchResponse`; foreign/dismissed/unknown → `404`; a no-longer-eligible
current snapshot returns `409 MATCH_SUGGESTION_STALE`.

### POST `/matches/{suggestionId}/dismiss`

Report owner + CSRF. Hides the suggestion for that user only. **200** `{ "suggestionId", "dismissed": true }`.

### GET `/admin/matches`

`STAFF` or `ADMIN`. Filters `reviewStatus`, `strength`, pagination. **200**
`ReportPage<AdminMatchSummaryResponse>`.

### GET `/admin/matches/{suggestionId}`

`STAFF` or `ADMIN`. **200** `AdminMatchDetailsResponse` with both previews, score/factors, review
history.

### PATCH `/admin/matches/{suggestionId}/review`

`STAFF` or `ADMIN` + CSRF.

```json
{ "status": "CONFIRMED", "reason": "Public report facts are consistent." }
```

Only a pending current snapshot can be reviewed. Confirmation notifies both owners. **200** updated
details; `409 MATCH_ALREADY_REVIEWED|MATCH_REVIEW_CHANGED`.

### GET / PUT `/admin/matching/settings`

Admin (+ CSRF for PUT). Read `minimumScore`, `strongScore`, `weights` (including `CHARACTERISTICS`),
and `algorithmVersion`; update with `{ "minimumScore": 45, "strongScore": 75 }`;
`strongScore > minimumScore` required.

### POST `/admin/matching/settings/reconcile`

Admin + CSRF. Recomputes current snapshots for every eligible published report and returns
`{ "reportsRecomputed": n, "algorithmVersion": "rules-v2" }`. Legacy snapshots are also reconciled
automatically once after an algorithm version upgrade.

## 7. Safekeeping

### GET `/admin/found-reports/{reportId}/safekeeping`

Admin. **200** report status, current custody, custody history, availability history.

### POST `/admin/found-reports/{reportId}/safekeeping/events`

Admin + CSRF.

```json
{
  "eventType": "DEPOSITED",
  "arrangementCode": "FINDER_HELD",
  "storageLocationId": null,
  "custodianUserId": null,
  "notes": "Stored at the property desk.",
  "occurredAt": "2026-12-11T16:00:00"
}
```

Appends custody; validates arrangement requirements and event time. A complete deposit can move
`AWAITING_STORAGE`→`AVAILABLE`. **200** updated safekeeping details.

### PATCH `/admin/found-reports/{reportId}/safekeeping/availability`

Admin + CSRF. `{ "status": "AVAILABLE", "reason": "..." }`; only `AWAITING_STORAGE`/`AVAILABLE` are
accepted. Reservation/return are owned by claims/handovers. **200** updated details.

### GET / PUT `/admin/safekeeping/settings`

Admin (+ CSRF for PUT). Reads or replaces the configurable valuable-item guidance and contact
instructions (`valuableGuidance`, `contactInstructions`, both required, maximum 1,000 characters).
This is demonstration configuration, not an official university or police procedure. Writes are
audited as `SAFEKEEPING_SETTINGS_UPDATED`.

## 8. Handovers

### GET `/handovers/mine`

Authenticated claimant. Optional `outcome`, pagination. **200** `ReportPage<HandoverSummaryResponse>`.

### GET `/handovers/{handoverId}`

Claimant-only. **200** details/history; foreign → `404`.

### POST `/admin/handovers`

Admin + CSRF.

```json
{ "claimId": 249, "scheduledAt": "2026-12-12T10:00:00", "collectionInstructions": "Main desk; bring ID." }
```

Requires an approved claim, published/reserved item, custody history, future time, and no existing
non-cancelled handover. **201** details; `409` conflicts.

### GET `/admin/handovers`

Admin. Optional `outcome`, pagination. **200** history.

### GET `/admin/handovers/{handoverId}`

Admin. **200** details/history.

### PATCH `/admin/handovers/{handoverId}/cancel`

Admin + CSRF. `{ "reason": "..." }`; scheduled only; reservation retained. **200**.

### PATCH `/admin/handovers/{handoverId}/complete`

Admin + CSRF.

```json
{ "completedAt": "2026-12-12T10:05:00", "completionNotes": "ID checked; claimant acknowledged receipt." }
```

Confirms physical collection, sets item `RETURNED`, appends custody/state/history, notifies claimant.
**200**; `400` invalid time; `403` conflict of interest; `409` not scheduled/reserved.

## 9. Notifications and live stream

### GET `/notifications`

Authenticated. `unreadOnly` (default false), pagination. **200** `ReportPage<NotificationResponse>`.
Fields: `notificationId`, `eventType`, `title`, `body`, `reportId`, `claimId`, `suggestionId`,
`createdAt`, `readAt`. Each persisted event carries an internal per-recipient `dedupe_key` protected
by a unique constraint, so retried or repeated logical events return the existing record and are
never pushed twice. The SPA uses the event type and resource ID to deep-link "Open related record"
to the exact suggestion, claim, staff claim review, owned report, or related notice.

### GET `/notifications/unread-count`

Authenticated. **200** `{ "unreadCount": 3 }`.

### GET `/notifications/{notificationId}`

Recipient-only. **200** notification; foreign/unknown → `404`.

### PATCH `/notifications/{notificationId}/read`

Recipient + CSRF. Idempotent; **200** notification with `readAt`.

### POST `/notifications/read-all`

Recipient + CSRF. **200** `{ "updated": 3 }`.

### STOMP `/api/v1/ws`

Authenticated WebSocket handshake using the JWT cookie or `Authorization: Bearer`. Subscribe to
`/user/queue/notifications`. After-commit payloads use the same `NotificationResponse` shape. REST
inbox remains the fallback.

## 10. Account administration

All routes require `ADMIN` (+ CSRF on writes).

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/admin/accounts` | Paginated search with `q`, `role`, `status`, `affiliation`, `page`, `size`. |
| `GET` | `/admin/accounts/{userId}` | One account including private affiliation fields. |
| `PATCH` | `/admin/accounts/{userId}/staff` | `{ "staff": true|false }` grants/revokes `STAFF`. |
| `PATCH` | `/admin/accounts/{userId}/status` | `{ "status": "ACTIVE"|"SUSPENDED", "reason": "..." }`. Self-suspension and removing the last active administrator are rejected. |
| `PATCH` | `/admin/accounts/{userId}/verification` | `{ "status": "UNVERIFIED"|"PENDING"|"VERIFIED"|"REJECTED", "note": "..." }`. |

`GET /admin/analytics/**`, `/admin/audit-logs/**`, `/admin/categories/**`,
`/admin/locations/**`, `/admin/storage-locations/**`, `/admin/matching/settings/**`, and
`/admin/safekeeping/settings/**` remain ADMIN-only. The remaining operational `/admin/**` workflow
routes accept `ADMIN` or `STAFF`. Staff cannot grant staff, verify affiliations, suspend accounts, or
change reference data.

## 11. Analytics and audit

### GET `/admin/analytics/overview`

Admin. **200**:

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

Admin. **200** array of `{ categoryId, categoryCode, categoryName, lostReports, foundReports, totalReports }`.

### GET `/admin/analytics/reports-by-location`

Admin. **200** array of `{ locationId, locationCode, locationName, reportCount }` for configured
campus locations.

### GET `/admin/analytics/reports-by-status`

Admin. **200** array of `{ status, count }`.

### GET `/admin/analytics/claims-by-status`

Admin. **200** array of `{ status, count }`.

### GET `/admin/analytics/handovers-by-outcome`

Admin. **200** array of `{ outcome, count }`.

### GET `/admin/analytics/activity?days=30`

Admin. `days` is 7–90. **200** continuous array of
`{ date, reportsCreated, claimsSubmitted, handoversCompleted, matchesCreated }`; missing dates are
zero-filled. Invalid range → `400`.

### GET `/admin/audit-logs`

Admin. Filters: `actionCode`, `resourceType`, `resourceId`, `actorId`, `from`, `to` (inclusive ISO
dates), `page`, `size`. **200** `ReportPage<AuditLogResponse>`:

```json
{
  "auditId": 88, "actorId": 12, "actorDisplayName": "Desk Administrator",
  "actionCode": "REPORT_MODERATED", "resourceType": "REPORT", "resourceId": 428,
  "eventSummary": "Report moderation status changed", "occurredAt": "2026-12-11T17:33:00"
}
```

Invalid date range/IDs/page → `400`.

## 12. Reference data

Public reads: `GET /categories`, `GET /locations`, `GET /storage-arrangements`,
`GET /storage-locations`.

Admin CRUD (ADMIN; CSRF on writes):

- `/admin/categories` and `/admin/categories/{id}`
- `/admin/locations` and `/admin/locations/{id}`
- `/admin/storage-locations` and `/admin/storage-locations/{id}`

Deletion is soft-deactivation where referenced. See controller records for request fields:
`CategoryRequest`, `LocationRequest`, `StorageLocationRequest`.
