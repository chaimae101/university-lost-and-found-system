# Railway Cloud Deployment Verification — The Found Desk

| Item | Value |
|---|---|
| Public URL | **https://app-production-5fd7a090.up.railway.app** |
| Deployment date | 22 December 2026 (UTC) |
| Git branch | `final-submission` |
| Deployed commit | `d25e245900b93e7c2efa17827be6b8b34cfcc547` (`d25e245`) |
| Repository | `github.com/chaimae101/university-lost-and-found-system` (public since 24 December 2026; private at verification time) |
| Provider / region | Railway, project `mindful-elegance` (id `893ce786-476a-4eb9-b9e1-07e50d3f651f`), environment `production`, region `europe-west4` / `ams` |
| Build method | Root `Dockerfile` (multi-stage: `node:24-alpine` → `maven:3.9.12-eclipse-temurin-21` → `eclipse-temurin:21-jre`) |
| Deployment result | **Succeeded** — first deploy `89b8e0a2-b9b4-4976-98d0-ec50e0354c90` (SUCCESS), restart/redeploy `77c7f155-6195-4f17-9001-4920a283ddb8` (SUCCESS) |
| Verification scripts | `docs/testing/railway/railway_cloud_verify.py` → `railway_cloud_results_main.json` (105/105) and `railway_cloud_results_after_restart.json` (14/14) |
| Credentials | Generated production secrets and the dedicated test-account credentials are stored only in a local file outside the repository (`%USERPROFILE%\Desktop\found-desk-railway-access.json`). They are not printed here and not committed. |

## 1. Railway service architecture

| Service | Type | Details |
|---|---|---|
| `app` (`8b421e32-dbf8-4626-a7e9-c6d48da5d7c4`) | GitHub repo service → Dockerfile | Builds `final-submission` root `Dockerfile`; runs one Spring Boot (Tomcat) process serving the built Vue SPA (`/app/static`), `/api/v1/**`, `/api/v1/ws`, `/api/v1/admin/**`, `/healthz` on one origin. Public domain `app-production-5fd7a090.up.railway.app` targets port `8080`; `PORT` is provided by Railway. |
| `MySQL` (`64919abb-ca53-4ea1-be48-d125d508a61b`) | Railway MySQL template | Private only (`mysql.railway.internal:3306`, database `railway`, no public TCP proxy). Volume `mysql-volume` mounted at `/var/lib/mysql` (region `ams`). Server reports MySQL 9.7; Flyway validated and migrated successfully (see §4). |
| `app-volume` (`a0b25b7b-8237-4983-83cc-9862d6722663`) | Persistent volume on `app` | Mounted at `/data` (region `ams`). `REPORT_IMAGE_DIRECTORY=/data/report-images`, `CLAIM_EVIDENCE_DIRECTORY=/data/private-evidence`. |

### Railway-specific adjustments made

- **Volume permissions (code fix, commit `d25e245`)**: Railway mounts volumes as `root`, while the image runs as the unprivileged `app` user. `Dockerfile` now copies `docker-entrypoint.sh`; at container start the entrypoint creates the two upload directories under `/data`, fixes ownership to `app:app`, and drops privileges with `setpriv --reuid=app --regid=app --init-groups` before launching Java. Verified locally in the built image against pre-existing root-owned files, and in Railway (uploads persisted across a redeploy/restart).
- **GitHub App**: the "Railway App" GitHub App was installed on the single repository `chaimae101/university-lost-and-found-system` so Railway could read the repository while it was private. The repository was made public on 24 December 2026; the existing Railway connection remains valid.
- **Branch**: the service deploy trigger was connected to `final-submission` (`serviceConnect`), because the first automatic deploy attempted the repository default branch (`main`, old commit `9bf5ab9`). Subsequent deployments built `final-submission` @ `d25e245`.
- **Build**: with the Dockerfile present on `final-submission`, Railway ran the Dockerfile build (`[internal] load build definition from Dockerfile`, node/maven/jre stages). The service instance has `dockerfilePath: Dockerfile`, healthcheck `/healthz` (timeout 120 s), restart policy `ON_FAILURE` × 10.
- **Environment variables** (names only; secrets generated fresh, never reused from `.env` or sample data):

| Variable | Value / source |
|---|---|
| `DB_URL` | `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&sslMode=PREFERRED` |
| `DB_USERNAME` | `${{MySQL.MYSQLUSER}}` |
| `DB_PASSWORD` | `${{MySQL.MYSQLPASSWORD}}` |
| `JWT_SECRET` | Fresh Base64 of 32 random bytes |
| `JWT_ISSUER` | `https://app-production-5fd7a090.up.railway.app` |
| `JWT_ACCESS_TTL` | `PT15M` |
| `FRONTEND_ORIGIN` | `https://app-production-5fd7a090.up.railway.app` |
| `COOKIE_SECURE` | `true` |
| `COOKIE_SAME_SITE` | `Strict` |
| `JAVA_OPTS` | `-Xms128m -Xmx512m` |
| `BOOTSTRAP_ADMIN_SECRET` | Fresh Base64 of 48 random bytes for the one-time bootstrap; **cleared after the first administrator was provisioned** (redeploy `77c7f155…`), confirmed disabled (`503 ADMIN_BOOTSTRAP_DISABLED`). |

Image defaults supply `REPORT_IMAGE_DIRECTORY=/data/report-images`, `CLAIM_EVIDENCE_DIRECTORY=/data/private-evidence`, `SPRING_WEB_RESOURCES_STATIC_LOCATIONS=file:/app/static/`, `SERVER_FORWARD_HEADERS_STRATEGY=native`.

## 2. Availability (A)

| Check | Result |
|---|---|
| TLS certificate | Valid — TLSv1.3, Let's Encrypt `*.up.railway.app`, valid to 24 Feb 2027; HSTS header `max-age=31536000; includeSubDomains` |
| Root page `/` | `200`, SPA shell (`<div id="app">`) |
| SPA routes direct load — `/login`, `/register`, `/items/1`, `/reports/new`, `/me`, `/me/claims`, `/admin` | All `200` SPA shell |
| `GET /healthz` | `200 {"status":"UP"}` |
| `GET /api/v1/users/me` (no session) | `401` JSON envelope |
| `GET /api/v1/items`, `/api/v1/categories`, `/api/v1/locations`, `/v3/api-docs` | `200` |
| Unknown `/api/v1/...` path | `401` JSON (not the SPA shell) |

## 3. Authentication and CSRF (B, C)

| Check | Result |
|---|---|
| Registration (3 dedicated test accounts) | `201` |
| Login / logout | `200` / `204`; after logout the revoked token returns `401`; logging in again works |
| Session cookie attributes (`LF_ACCESS`) | `HttpOnly; Secure; SameSite=Strict; Path=/api/v1` |
| CSRF cookie (`XSRF-TOKEN`) | `Secure; SameSite=Strict; Path=/`, not HttpOnly (readable by the SPA) |
| Unauthenticated protected routes (`/users/me`, `/reports/mine`, `/claims`, `/notifications`, `/admin/claims`, `/admin/accounts`) | all `401` |
| Unsafe request without `X-XSRF-TOKEN` (anonymous login) | `403` |
| Unsafe request with mismatched `X-XSRF-TOKEN` | `403` |
| Unsafe request with matching cookie/header pair | `200` |
| Authenticated mutation without `X-XSRF-TOKEN` (report create) | `403` |
| Real browser | Chromium on the public HTTPS origin: fetch login returned `200` with roles and `Secure` cookies; the admin session loaded the Vue SPA pages and authenticated API responses |

## 4. Build, startup and database logs (sanitized excerpts)

First deployment build (`89b8e0a2…`, success):

```text
[internal] load build definition from Dockerfile
[frontend-build 4/6] RUN npm ci --no-audit --no-fund
[frontend-build 6/6] RUN npm run build
[backend-build 7/7] RUN mvn --batch-mode -q -DskipTests package
[runtime 4/7] COPY --from=backend-build /build/backend/target/lost-and-found-api-*.jar /app/app.jar
====================
Starting Healthcheck
====================
Path: /healthz
Retry window: 2m0s
[1/1] Healthcheck succeeded!
```

First deployment runtime (Flyway V1–V16, MySQL connectivity, health):

```text
Starting LostAndFoundApplication v0.1.0-SNAPSHOT using Java 21.0.13.1 with PID 1 (/app/app.jar started by app in /app)
Tomcat initialized with port 8080 (http)
HikariPool-1 - Added connection com.mysql.cj.jdbc.ConnectionImpl@…
Database: jdbc:mysql://mysql.railway.internal:3306/railway?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&sslMode=PREFERRED (MySQL 9.7)
WARN Using MySQL 9.7 which is newer than the version Flyway has been verified with. The latest verified version of MySQL is 9.4.
Successfully validated 16 migrations (execution time 00:00.040s)
Current version of schema `railway`: 1
Migrating schema `railway` to version "2 - reference data" … "16 - clean sample data wording"
Successfully applied 8 migrations to schema `railway`, now at version v16 (execution time 00:01.824s)
Adding welcome page: URL [file:/app/static/index.html]
Tomcat started on port 8080 (http) with context path '/'
Started LostAndFoundApplication in 10.68 seconds
MatchingReconciliationRunner : Matching snapshots reconciled for the current algorithm version.
```

Restart/redeploy after clearing the bootstrap secret (`77c7f155…`, success):

```text
Starting LostAndFoundApplication v0.1.0-SNAPSHOT … started by app in /app
Successfully validated 16 migrations (execution time 00:00.031s)
Current version of schema `railway`: 16
Schema `railway` is up to date. No migration necessary.
Started LostAndFoundApplication in 4.097 seconds
[1/1] Healthcheck succeeded!
```

No application `ERROR`/exception lines appear in the build or runtime logs of either deployment. The warnings present are: Flyway's advisory that MySQL 9.7 is newer than its latest verified version (9.4); the existing MySQL deprecation notice for `VALUES()` during a V10–V12 setting upsert; and SpringDoc's default-enabled notices for `/v3/api-docs` and `/swagger-ui.html` (both are public GET routes; they can be disabled with `SPRINGDOC_API_DOCS_ENABLED=false` and `SPRINGDOC_SWAGGER_UI_ENABLED=false` if desired).

## 5. Reports, images and privacy (D)

| Check | Result |
|---|---|
| Lost report created (user 1), found report created (user 2), and a lost report with **unknown location** (user 2) | `201`; statuses `SUBMITTED`; found item `AVAILABLE`; unknown location accepted with `eventLocationUnknown=true`, `eventLocationDescription=null` |
| Unknown location combined with a description | `400 INVALID_LOCATION_CHOICE` |
| Image upload (PNG) to lost and found reports | `201`, `mediaType=image/png`, `imageOrigin=USER_UPLOAD` |
| Another user requests an unpublished owner image | `404` |
| Public image route for an unpublished report | `404` |
| Owner image download | `200 image/png`, `Cache-Control: no-store, private`, exact uploaded bytes |
| Five-image limit | 5 images accepted; 6th upload `409 IMAGE_LIMIT_REACHED` |
| Publication by admin (3 reports) | `204` each |
| Public lost report detail | `200`, 5 image entries, private identifiers absent |
| Public image download | `200 image/png`, `Cache-Control: max-age=3600, public`, exact uploaded bytes |
| Public found report detail | `200`, 1 uploaded photo |
| Public unknown-location report | `200`, `eventLocationUnknown=true`, `eventLocationDescription=null` |
| Public responses leak private identifiers? | No |
| Real browser public item page | Uploaded photo rendered (`/api/v1/items/8/images/9`, natural size 96×96) with "Photo uploaded by the reporter." |

## 6. Matching (F)

| Check | Result |
|---|---|
| Published lost/found pair produces a suggestion | Yes — `score=79.65` (`STRONG`), `suggestionId` in run state; found via the asynchronous recompute loop |
| Seven factors with explanations | `CATEGORY_SAME`, `CHARACTERISTICS_MATCH`, `DATE_WITHIN_24_HOURS`, `DESCRIPTION_SHARED_TERMS`, `IMAGE_LOW_SIMILARITY` (9.65 pts), `LOCATION_SAME`, `NAME_CLOSE` |
| Contribution sum equals score | `79.65 == 79.65` |
| Photo factor compared (not `IMAGE_NOT_PROVIDED`) | Yes |
| Same suggestion visible from the finder's side | Yes |
| Staff/admin match review list and detail | `200`; admin detail returns 7 factors and both report previews |
| Admin matching settings read | `rules-v3`, 7 weights, thresholds 45/75 |
| Threshold update to 50/80 and restore to 45/75 | Applied and verified on read-back |
| Reconcile endpoint | `200`; exactly one current snapshot for the pair before and after; user match list stable and unique (no duplicates) |
| Suggestion snapshot persists across restart | Yes (admin detail `score=79.65`, 7 factors); active user list correctly hides the suggestion once the found item is returned |

## 7. Claims, administration and analytics (G, H)

| Check | Result |
|---|---|
| Claim without accepted declaration | `400 CLAIM_DECLARATION_REQUIRED` |
| Claim with mismatched typed signature | `400 CLAIM_SIGNATURE_MISMATCH` |
| Reporter claiming own found item | `409 OWN_REPORT_CANNOT_BE_CLAIMED` |
| Valid claim by user 1 (declaration accepted + typed full name) | `201`, `PENDING`, stored declaration version `2026-12-v1` with signature and acceptance time |
| Claimant can read own claim and declaration snapshot | `200` |
| Regular user denied admin routes (`/admin/claims`, `/admin/accounts`, `/admin/analytics/overview`, `/admin/reports`) | `403` |
| Admin grants `STAFF` role to test staff account | `200`, roles `STAFF, USER` |
| Staff can read claim queue and claim context (report, photo, declaration, custody, decision checks) | `200` |
| Staff denied admin-only routes (`/admin/accounts`, `/admin/analytics/overview`, `/admin/audit-logs`) | `403` |
| Admin claim context allows approval | `approvalAllowed=true` |
| Claim moved to `UNDER_REVIEW`, then `APPROVED` with reason | `200`; item becomes `RESERVED_FOR_COLLECTION` |
| Custody transfer while claim is approved | `200`; previous arrangement `FINDER_HELD` → `DESIGNATED_OFFICE`, recorded by "Found Desk Administrator", item remains `RESERVED_FOR_COLLECTION` |
| Manual availability override on reserved item | `409 ITEM_STATE_CONTROLLED_BY_CLAIMS_OR_HANDOVER` |
| Handover scheduled | `201 SCHEDULED` |
| Handover completed | `200 COMPLETED`; item `RETURNED` |
| `COLLECTED` custody event | Claimant recorded as custodian, previous arrangement `DESIGNATED_OFFICE` |
| Claimant inbox events | `CLAIM_SUBMITTED`, `CLAIM_STATUS_CHANGED`, `HANDOVER_SCHEDULED`, `HANDOVER_COMPLETED` (plus `MATCH_SUGGESTED`, `REPORT_MODERATED`); unread count > 0 |
| Analytics overview | `200` — 4 users, 7 published reports (4 lost / 3 found), 1 approved claim, 1 completed handover, 1 returned found item |
| Analytics breakdowns (`reports-by-category`, `reports-by-location`, `reports-by-status`, `claims-by-status`, `handovers-by-outcome`, `activity?days=7`) | All `200` with data |
| Audit log | `200`, entries recorded |
| Account management (search, single account, affiliation verification) | `200`; user 1 marked `VERIFIED` |
| Reference data (`admin/categories`) and safekeeping settings | `200` |
| Real browser admin pages | `/admin/analytics` renders 5 Chart.js canvases, 5 "View data table" `<details>` sections and the expected headings/totals; `/admin/claims` renders claims #1 (Approved) and #2 (Under review) with the full-review drawer description |

### WebSocket over public HTTPS (H)

- Real Chromium page on the public HTTPS origin opened `wss://app-production-5fd7a090.up.railway.app/api/v1/ws` using the `Secure`/`HttpOnly` session cookie; STOMP `CONNECT` → `CONNECTED` (`version:1.2`, `user-name:2`) then `SUBSCRIBE /user/queue/notifications`.
- While subscribed, an administrator moved claim #2 to `UNDER_REVIEW`; the browser received a `MESSAGE` frame in real time:
  `{"notificationId":24,"eventType":"CLAIM_STATUS_CHANGED","title":"Claim under review","body":"Your claim for \"Grey canvas pencil case with blue zipper\" is under review.","claimId":2,"createdAt":"2026-12-22T06:56:15.446724"}`
- A first live push (`CLAIM_SUBMITTED`) was also received in the browser when user 1 submitted a new claim on the second found item (notification inbox event recorded; the push arrived as a `MESSAGE` frame on the user queue).
- REST inbox endpoints remain the fallback and contain the same events.

## 8. Persistence after restart (E)

The `app` service was restarted by redeploying it with a changed environment variable (clearing `BOOTSTRAP_ADMIN_SECRET`; new deployment `77c7f155…`, same commit, same volumes — neither volume was deleted or recreated). After `/healthz` returned `200`, the script re-checked the live system:

| Check | Result |
|---|---|
| `/healthz` after restart | `200 {"status":"UP"}` |
| User and admin accounts persist (login) | `200` |
| Published lost/found reports and their returned/availability states persist | `200` (5 images on lost report; found report `RETURNED`) |
| Uploaded report photo served from the `/data` volume after restart | `200 image/png`, exact bytes |
| Owner image endpoint | `200` |
| Claim and declaration snapshot persist | `200`, `APPROVED` |
| Completed handover persists in `GET /handovers/mine?outcome=COMPLETED` | `200` |
| Match suggestion snapshot persists | `200` (admin detail, score 79.65, 7 factors) |
| Unknown-location report persists | `200`, `eventLocationUnknown=true` |
| Analytics totals persist | `200` (7 published, 1 returned) |
| Admin claim context (declaration + `COLLECTED` custody) persists | `200` |
| Bootstrap endpoint disabled after first admin | `503 ADMIN_BOOTSTRAP_DISABLED` |

After the documentation commit was pushed to `final-submission`, Railway automatically built and deployed it (deployment `1c0770b0-9deb-410f-b4bf-da85a287cea2`, status SUCCESS; same image content, schema already at v16, "No migration necessary", startup 3.895 s, no application errors). The after-restart phase was re-run against that deployment and passed **14/14** again, confirming that the accounts, reports, uploaded images on `/data`, claims, handover, match snapshot, analytics totals and disabled bootstrap persisted unchanged.

## 9. Failed or unverified items

- **No unresolved verification failures.** Final script results: main phase **105/105**, after-restart phase **14/14**, plus the browser checks listed above.
- Observations during the run (all resolved):
  - A few HTTP responses stalled at the network edge while the server had already applied the action (for example a fifth-photo upload, a publish request, and a validation error body). The verifier reconciles such timeouts against server state; subsequent checks (published state, image count, decision) confirmed the intended server-side results. Railway logs showed no application errors or restarts.
  - Completing the handover initially returned `400` because the client machine clock was ahead of the server clock, making `completedAt` appear in the future. Retrying with a timestamp anchored between the handover creation time and the server's HTTP `Date` succeeded (`200 COMPLETED`); the verifier now computes it from the server clock.
  - After the item was returned, the user-facing match list no longer shows its suggestion (expected eligibility rule); persistence of the suggestion is verified through the admin match-detail endpoint instead.
  - Flyway logs an advisory warning that MySQL 9.7 is newer than its latest verified version (9.4); all 16 migrations validated and applied without error.
- **Not re-run in the cloud**: the repository's local API-level E2E script (`docs/testing/e2e/live_e2e.py`, 72 checks) targets a disposable freshly-migrated DB through the Vite proxy; the Railway deployment was verified with the equivalent dedicated script plus real-browser checks instead.
- **Custom domain / paid plan**: the deployment uses the Railway-provided `*.up.railway.app` domain on a Trial workspace; no custom domain or paid plan is configured.
- **Test data**: dedicated test accounts (`founddesk.admin@example.com`, `founddesk.staff@example.com`, `founddesk.user1@example.com`, `founddesk.user2@example.com`) and 7 published test reports, 2 claims, 1 completed handover, and associated images remain as test records in the cloud database. Reports 1–3, created in the very first interrupted script run, were withdrawn (`DELETE /reports/{id}` → `204`); reports 4–6, created in a second interrupted run after the upload helper was fixed, remain published and are part of the 7 published test reports alongside the main run's reports 7–9 and the second found item (report 10). No real personal information was used. The sample/demo seed was not loaded into Railway.

## 10. Reproducing the verification

```powershell
# main checks (after deployment and admin bootstrap)
python docs/testing/railway/railway_cloud_verify.py `
  --base https://app-production-5fd7a090.up.railway.app `
  --secrets "$env:USERPROFILE\Desktop\found-desk-railway-access.json" `
  --state "$env:TEMP\fd-railway-state.json" `
  --results docs/testing/railway/railway_cloud_results_main.json `
  --phase main

# restart the app service, then:
python docs/testing/railway/railway_cloud_verify.py `
  --base https://app-production-5fd7a090.up.railway.app `
  --secrets "$env:USERPROFILE\Desktop\found-desk-railway-access.json" `
  --state "$env:TEMP\fd-railway-state.json" `
  --results docs/testing/railway/railway_cloud_results_after_restart.json `
  --phase after-restart
```

The scripts never print secrets; results files contain only check names, pass/fail flags and short non-sensitive details. Machine-readable results are in `docs/testing/railway/railway_cloud_results_main.json` and `railway_cloud_results_after_restart.json`.

## 11. Scorecard impact

| Criterion | Score | Basis |
|---|---|---|
| Cloud deployment (this task) | **5/5 — verified** | Public HTTPS URL reachable and healthy; Railway single app service + separate private MySQL + persistent `/data` volume; Flyway V1–V16 applied automatically; all required checks A–H passed on the live URL (main phase 105/105, after-restart phase 14/14, plus real-browser CSRF, WebSocket and analytics checks). |

The base-project and advanced-feature categories were scored in the earlier improvement work and were not re-scored by this deployment task; only the cloud deployment criterion changes from 0/5 to 5/5.
