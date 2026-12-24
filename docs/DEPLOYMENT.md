# Production deployment guide — The Found Desk

This guide describes how to deploy The Found Desk as a single-origin web application: the built Vue
SPA and the Spring Boot REST API are served from one HTTPS origin backed by a MySQL 8.4-compatible
server (local bundle MySQL 8.4; Railway MySQL 9.7) and persistent private file storage.

## 1. Current deployment status (last cloud verification 22 December 2026)

- **Deployed on Railway:** **https://app-production-5fd7a090.up.railway.app** — branch
  `final-submission`, commit `d25e245`, root `Dockerfile`, one app service (Spring Boot API + served
  Vue SPA on the same origin), a separate private Railway MySQL service, and a persistent volume
  mounted at `/data`. The public HTTPS URL was verified end-to-end on 22 December 2026: see
  [`testing/evidence/railway-cloud-verification.md`](testing/evidence/railway-cloud-verification.md)
  for results, sanitized logs and the machine-readable check results.
- **Local tree vs last verified deployed commit:** Railway's last verified deployment runs commit
  `d25e245` (schema V16). The local V17/audit/Phase 3 changes on `main` add V17 (`users.auth_version`,
  `item_reports.expiry_warning_sent_at`, `ix_reports_expiry`) and the audit/Phase 3 improvements; a
  deploy from the shared `final-submission` branch will apply V17 automatically on boot. V17 has
  **not** yet been cloud-verified on Railway; re-run the cloud verification script after deployment.
- The provider-neutral production bundle (`Dockerfile`, `compose.prod.yaml`,
  `.env.production.example`, `deploy/Caddyfile`) is also verified locally (21 December 2026; see
  section 5 for exactly what was verified).
- The Railway deployment uses the Railway-provided `*.up.railway.app` domain on a Trial workspace;
  no custom domain is configured. Section 2 documents the exact Railway procedure that was performed.
- No demo data, demo accounts, or published credentials may be used in any deployment. The Railway
  database contains only purpose-created test accounts and synthetic test records.

## 2. Railway reference deployment (performed 22 December 2026)

This is the procedure that produced the live deployment at
**https://app-production-5fd7a090.up.railway.app** (Railway project `mindful-elegance`, environment
`production`, region `europe-west4` / `ams`). It uses Railway's GitHub integration, the root
`Dockerfile`, Railway MySQL and a Railway volume. All configuration can be done in the Railway
dashboard; this deployment was configured through the Railway dashboard and its GraphQL API.

### 2.1 Services and resources

| Resource | Configuration |
|---|---|
| `app` service | GitHub repo service for `chaimae101/university-lost-and-found-system`, deploy trigger branch **`final-submission`**, builder Dockerfile with `dockerfilePath: Dockerfile`; healthcheck path `/healthz` (timeout 120 s); restart policy `ON_FAILURE` × 10; region `europe-west4`; public domain targeting port `8080`; Railway volume `app-volume` mounted at `/data`. |
| `MySQL` service | Railway MySQL template (private network only; **no public TCP proxy / public networking**); database `railway`; volume mounted at `/var/lib/mysql`; internal host `mysql.railway.internal:3306`. Railway's MySQL reported version 9.7. |
| App volume | Railway volume at `/data` (same region as the app). `REPORT_IMAGE_DIRECTORY` defaults to `/data/report-images` and `CLAIM_EVIDENCE_DIRECTORY` to `/data/private-evidence`; the entrypoint makes both directories writable for `app`. |

The single `app` service serves the SPA (`/`, `/login`, `/items/{id}`, …), `/api/v1/**`,
`/api/v1/ws`, `/healthz` and the admin SPA routes from one HTTPS origin. The MySQL service and the
app volume are separate Railway resources; the database is never exposed publicly.

### 2.2 Procedure

1. **GitHub access.** In Railway, connect GitHub through the **Railway App** GitHub App and grant
   it access to the repository `chaimae101/university-lost-and-found-system`. The repository was
   private during the original deployment setup; it is public as of 24 December 2026, and the
   existing Railway GitHub connection remains valid.
2. **Create the project and MySQL.** Create a Railway project and add a **MySQL** service. Confirm
   its injected variables in the service's Variables tab: `MYSQLHOST` (`mysql.railway.internal`),
   `MYSQLPORT` (`3306`), `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLDATABASE` (`railway`). Keep the MySQL
   volume mounted at `/var/lib/mysql` and do not enable public networking for MySQL.
3. **Create the app service from GitHub.** Add a GitHub repo service for
   `chaimae101/university-lost-and-found-system`. Set the service's deploy trigger branch to
   **`final-submission`**. Check this explicitly: the branch selected during creation may default
   to the repository's default branch (`main`), which is old history and has no `Dockerfile`.
   Set the builder to Dockerfile with path `Dockerfile`.
4. **Attach the volume.** Add a volume to the app service (in the same region as the service) and
   mount it at **`/data`**. No subdirectory permissions need to be prepared by hand: the
   `docker-entrypoint.sh` entrypoint creates `/data/report-images` and `/data/private-evidence` as
   root, fixes ownership to `app:app`, and drops privileges to `app` before starting Java.
5. **Set the app service variables** (names below; never commit or paste real secret values into
   logs, reports or screenshots):

   | Variable | Value |
   |---|---|
   | `DB_URL` | `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&sslMode=PREFERRED` |
   | `DB_USERNAME` | `${{MySQL.MYSQLUSER}}` |
   | `DB_PASSWORD` | `${{MySQL.MYSQLPASSWORD}}` |
   | `JWT_SECRET` | Fresh standard Base64 of at least 32 cryptographically random bytes |
   | `JWT_ISSUER` | `https://<railway-domain>` (the public origin) |
   | `JWT_ACCESS_TTL` | `PT15M` |
   | `BOOTSTRAP_ADMIN_SECRET` | Fresh long random secret, used only for the first-admin bootstrap |
   | `FRONTEND_ORIGIN` | `https://<railway-domain>` (exact origin, no trailing slash) |
   | `COOKIE_SECURE` | `true` |
   | `COOKIE_SAME_SITE` | `Strict` |
   | `JAVA_OPTS` | `-Xms128m -Xmx512m` (optional tuning) |

   Replace `MySQL` in the `${{MySQL.…}}` references with the actual MySQL service name if it
   differs. Railway injects `PORT` (the entrypoint honours it; default `8080`), `RAILWAY_*` metadata
   variables, and the MySQL connection variables. The image already defaults
   `REPORT_IMAGE_DIRECTORY=/data/report-images`, `CLAIM_EVIDENCE_DIRECTORY=/data/private-evidence`,
   `SPRING_WEB_RESOURCES_STATIC_LOCATIONS=file:/app/static/` and
   `SERVER_FORWARD_HEADERS_STRATEGY=native`; setting the two directories explicitly to the same
   `/data` subpaths is harmless.
6. **Generate the public HTTPS domain.** In the app service's Networking settings, generate a
   Railway domain targeting port `8080` (for example
   `https://app-production-5fd7a090.up.railway.app`). Put that exact origin into `FRONTEND_ORIGIN`
   and `JWT_ISSUER`, then redeploy so the new values take effect. Railway terminates TLS at its edge
   with a valid Let's Encrypt certificate (`*.up.railway.app`) and sends HSTS; WebSocket upgrades on
   `/api/v1/ws` pass through the same HTTPS edge (`wss://<domain>/api/v1/ws`).
7. **Deploy and read the logs.** Deploy `final-submission`. In the deployment's build logs, confirm
   the Dockerfile stages ran (`frontend-build`, `backend-build`, `runtime`, and
   `Healthcheck ... /healthz ... succeeded`). In the runtime logs, confirm the application starts
   as user `app`, Flyway connects to `mysql.railway.internal` and validates the migrations (16 at
   commit `d25e245`; the current tree has 17, so its next deploy applies V17), pending migrations are
   applied to the schema (on first boot the template schema at V1 moves to **v16** at that commit;
   **v17** with the current tree), Tomcat starts on the injected port, the matching reconciliation
   runner completes, and
   the `/healthz` healthcheck succeeds. Railway's MySQL 9.7 triggers a Flyway advisory warning
   (latest verified version is 9.4); migrations still validate and apply, but review this warning
   when upgrading Flyway.
8. **Bootstrap the first administrator and close the bootstrap.** From a browser page on the public
   origin (or with a cookie jar following the CSRF cookie flow), call
   `POST /api/v1/admin/bootstrap` with the `XSRF-TOKEN`/`X-XSRF-TOKEN` pair and the
   `X-Admin-Bootstrap-Secret` header. Expected: `201` with roles `["ADMIN","USER"]`. Then **clear
   `BOOTSTRAP_ADMIN_SECRET`** in the app service variables and redeploy/restart; confirm
   `POST /api/v1/admin/bootstrap` now returns `503 ADMIN_BOOTSTRAP_DISABLED`. Do not reuse the
   bootstrap secret or the administrator password.
9. **Verify the live deployment.** Run the public verification script against the domain (it reads
   credentials from a local JSON file and never prints secrets):

   ```powershell
   python docs/testing/railway/railway_cloud_verify.py `
     --base https://<railway-domain> `
     --secrets "<local path>/found-desk-railway-access.json" `
     --state "$env:TEMP/fd-railway-state.json" `
     --results docs/testing/railway/railway_cloud_results_main.json `
     --phase main
   ```

   It checks availability/TLS/HSTS, SPA routes, `/healthz`, registration/login/logout, cookie
   attributes, unauthenticated rejections, CSRF rejection and acceptance, report creation, unknown
   location, photo uploads/ownership limits, moderation publish, public/private image access,
   matching factors/settings/reconcile, claims/declarations, roles, custody, handover, notifications,
   analytics and account administration. Restart the app service (for example by blanking
   `BOOTSTRAP_ADMIN_SECRET` as in step 8 — never delete the volumes), wait for `/healthz` `200`, then
   run the same script with `--phase after-restart` and
   `--results docs/testing/railway/railway_cloud_results_after_restart.json` to verify that
   accounts, reports, uploaded images, claims, handovers, match snapshots and analytics survive the
   restart. The 22 December 2026 results are **105/105** main checks and **14/14** after-restart
   checks, plus real-browser checks for CSRF/login, live WebSocket notifications, the public item
   photo page, `/admin/analytics` (5 charts + 5 data tables) and `/admin/claims`.
10. **Further deploys and restarts.** Pushing to `final-submission` triggers a new deployment.
    Flyway runs on every boot (`validate-on-migrate: true`, `clean-disabled: true`); never delete or
    recreate volumes during a restart test or an update. To restart without a new commit, restart
    or redeploy the app service from Railway (or change a variable such as clearing the bootstrap
    secret). Do not use destructive database commands.
11. **Notes specific to this deployment.** The service runs a single replica (uploads are on one
    `/data` volume and the STOMP broker is in-process). `/v3/api-docs` and `/swagger-ui.html` are
    enabled by default and were reachable for the demo (SpringDoc logs a reminder warning); set
    `SPRINGDOC_API_DOCS_ENABLED=false` and `SPRINGDOC_SWAGGER_UI_ENABLED=false` to disable them.
    Uptime and database size depend on the Railway workspace plan (this deployment is on a Trial
    workspace). The Railway volume-permission fix (`docker-entrypoint.sh`) is part of the deployed
    commit `d25e245`.

## 3. Architecture

### Single image

`Dockerfile` builds one runnable image in three stages:

1. `node:24-alpine` runs `npm ci` and `npm run build` (`vue-tsc --noEmit && vite build`) for the SPA.
2. `maven:3.9.12-eclipse-temurin-21` packages the Spring Boot jar with `database/migrations`
   bundled into the classpath (`db/migration`).
3. `eclipse-temurin:21-jre` is the runtime:
   - copies `docker-entrypoint.sh` as the container entrypoint. It starts as root only long enough
     to create `/data/report-images` and `/data/private-evidence`, `chown` them to the non-root `app`
     user (platform volumes such as Railway's are mounted root-owned), then drops privileges with
     `setpriv --reuid=app --regid=app --init-groups`;
   - runs the JVM as the non-root `app` user;
   - serves the SPA from `/app/static` via
     `SPRING_WEB_RESOURCES_STATIC_LOCATIONS=file:/app/static/` (with `SpaForwardController`
     forwarding SPA routes to `index.html`);
   - stores report photos in `/data/report-images` (`REPORT_IMAGE_DIRECTORY`) and private claim
     evidence in `/data/private-evidence` (`CLAIM_EVIDENCE_DIRECTORY`);
   - sets `SERVER_FORWARD_HEADERS_STRATEGY=native` for proxy-forwarded headers;
   - supports `JAVA_OPTS` (default `-Xms128m -Xmx512m`);
   - starts the JVM through the entrypoint as `java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar
     /app/app.jar`, so a platform `PORT` variable is honoured.

Because the SPA, `/api/**`, `/healthz`, the WebSocket endpoint `/api/v1/ws`, the auth cookie
(`Path=/api/v1`), the `XSRF-TOKEN` cookie (`Path=/`), and the CSRF header all share one origin, no
cross-origin configuration or `VITE_API_BASE_URL` is needed.

`.dockerignore` excludes `.git`, env files (except the two example files), `docs/`, tests, frontend
build output and `node_modules`, `backend/target`, `report-images`, `private-evidence`, logs,
archives, and other local state from the image build context.

### `compose.prod.yaml` (project name `found-desk-prod`)

- `mysql`: `mysql:8.4`, private Compose network only (no published port), named volume
  `mysql_data`, health check.
- `app`: builds `.` with `Dockerfile`, attaches named volumes `report_images` →
  `/data/report-images` and `private_evidence` → `/data/private-evidence`, publishes only the
  loopback port `127.0.0.1:${APP_PORT:-8080}:8080` (for direct local checks or a host reverse
  proxy), `restart: unless-stopped`.
- `caddy` (optional, profile `https`): `caddy:2.10-alpine`, ports `80` and `443`,
  `deploy/Caddyfile` mounted read-only, volumes `caddy_data` and `caddy_config`. The Caddyfile is
  `{$APP_DOMAIN}` with `reverse_proxy app:8080` and automatic HTTPS (including TLS termination for
  WebSocket upgrades on `/api/v1/ws`).
- Named volumes: `mysql_data`, `report_images`, `private_evidence`, `caddy_data`, `caddy_config`.

Local development (`compose.yaml`) is separate: it publishes MySQL on `MYSQL_PORT` (default 3307),
runs the backend in a Maven container with bind-mounted source and loopback-only `API_PORT` (8080),
and is not a production deployment.

## 4. Prerequisites

- A Linux host, VM, or VPS with Docker Engine/Desktop and Docker Compose v2, or a container platform
  (see section 11).
- Outbound network access during the image build (base images, npm registry, Maven Central).
- For HTTPS with the bundled Caddy profile:
  - a DNS name (`APP_DOMAIN`) whose A/AAAA record points at the host;
  - inbound TCP ports 80 and 443 reachable from the internet (Caddy needs port 80 for ACME HTTP
    validation and automatic redirects);
  - the host's public IP and firewall/security-group rules configured accordingly.
- A password manager or secret store to generate and hold production secrets.
- Optional: `curl` (or PowerShell) for the bootstrap and verification calls, and `openssl` for
  secret generation.

## 5. Environment and secrets

Start from `.env.production.example` and copy it to `.env.production` (ignored by Git). Never commit
`.env.production` or reuse the placeholder values.

| Variable | Required | Purpose |
|---|---|---|
| `MYSQL_DATABASE` | yes | Application database name (default `lost_found`). |
| `MYSQL_USER` | yes | Application database user (default `lost_found_app`). |
| `MYSQL_PASSWORD` | yes | Long random application DB password; must match `DB_PASSWORD`. |
| `MYSQL_ROOT_PASSWORD` | yes (Compose MySQL) | Different long random root password. |
| `JWT_SECRET` | yes | Standard Base64 of at least 32 cryptographically random bytes; signs HS256 JWTs. |
| `JWT_ISSUER` | yes | Issuer claim/validator, e.g. `https://your-public-host.example`. |
| `JWT_ACCESS_TTL` | no | Access-token lifetime; default `PT15M` (15 minutes). |
| `BOOTSTRAP_ADMIN_SECRET` | yes for first setup | Long one-time secret checked by `POST /api/v1/admin/bootstrap`. Clear it after provisioning. |
| `FRONTEND_ORIGIN` | yes | Public HTTPS browser origin, no trailing slash, e.g. `https://your-public-host.example`. Also the single CORS-allowed origin. |
| `APP_DOMAIN` | yes with `--profile https` | Public hostname Caddy obtains a certificate for. |
| `COOKIE_SECURE` | yes | Must be `true` for every public HTTPS deployment. |
| `COOKIE_SAME_SITE` | no | `Strict` by default. |
| `APP_PORT` | no | Loopback port for the app container; default `8080`. |
| `JAVA_OPTS` | no | JVM options; default `-Xms128m -Xmx512m`. |
| `PORT` (platform) | no | Honoured by the container entrypoint; defaults to `8080`. |
| `DB_URL` | external DB only | Override `compose.prod.yaml`'s internal `mysql:3306` URL when using a managed/external database. Must enable TLS verification for any non-private network database. |
| `DB_USERNAME`, `DB_PASSWORD` | external DB only | Credentials matching the external database (default to `MYSQL_USER`/`MYSQL_PASSWORD` inside Compose). |

The scheduled report-expiry sweep can be tuned with Spring properties
`app.reports.expiry-check-interval-ms` (default `3600000` ms = 1 hour) and
`app.reports.expiry-check-initial-delay-ms` (default `60000` ms); no extra infrastructure is needed.

Generate secrets (examples; use a different value for each secret):

```powershell
# PowerShell: Base64 of 32 random bytes for JWT_SECRET
$b = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
[Convert]::ToBase64String($b)

# PowerShell: long random bootstrap secret / DB passwords
$c = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($c)
[Convert]::ToBase64String($c)
```

```bash
# OpenSSL
openssl rand -base64 32   # JWT_SECRET
openssl rand -base64 48   # BOOTSTRAP_ADMIN_SECRET, DB passwords
```

`JWT_SECRET` must be standard Base64 that decodes to at least 32 bytes; the application fails at
startup otherwise.

### Local production verification

To exercise the production bundle locally on loopback HTTP without DNS or certificates, use a
non-secret placeholder `.env.production` such as:

```dotenv
MYSQL_DATABASE=lost_found
MYSQL_USER=lost_found_app
MYSQL_PASSWORD=replace-with-a-long-random-database-password
MYSQL_ROOT_PASSWORD=replace-with-a-different-long-random-root-password
JWT_SECRET=replace-with-base64-of-at-least-32-random-bytes
JWT_ISSUER=http://localhost:8090
JWT_ACCESS_TTL=PT15M
BOOTSTRAP_ADMIN_SECRET=replace-with-a-long-one-time-random-secret
FRONTEND_ORIGIN=http://localhost:8090
APP_DOMAIN=your-public-host.example
COOKIE_SECURE=false
COOKIE_SAME_SITE=Strict
APP_PORT=8090
```

`COOKIE_SECURE=false` is only for this loopback `http://localhost` check. Any real HTTPS deployment
must set `COOKIE_SECURE=true`, `FRONTEND_ORIGIN=https://...`, `JWT_ISSUER=https://...`, and
`APP_DOMAIN` to the real hostname.

Build and start:

```powershell
docker compose --env-file .env.production -f compose.prod.yaml up -d --build
docker compose --env-file .env.production -f compose.prod.yaml ps
docker compose --env-file .env.production -f compose.prod.yaml logs -f app
```

Open `http://localhost:8090` (`APP_PORT`). The app container applies Flyway migrations V1–V17 on
startup against the fresh `mysql_data` volume, reconciles matching snapshots, and starts the
configurable report-expiry sweep (default interval 1 hour, initial delay 60 s).

Verified locally on 21 December 2026 (at the then-current V1–V16 schema):

- production image build succeeded;
- fresh MySQL volume → Flyway V1–V16 applied;
- `GET /` and SPA routes returned `200`; `GET /healthz` returned `200`; `GET /api/v1/users/me`
  returned `401`; unauthenticated/public API rules behaved as specified;
- admin bootstrap succeeded, followed by login;
- `POST` without `X-XSRF-TOKEN` returned `403`; with the token it returned `201`;
- lost report creation, photo upload, owner download and (after moderation publish) public image
  download succeeded;
- after a container restart, the report and uploaded image were still served from the named
  volumes.

## 6. HTTPS deployment with Caddy

1. Provision the host and point `APP_DOMAIN` (for example `found.example.edu`) at it. Open inbound
   TCP 80 and 443 in the host firewall and any cloud security group.
2. In `.env.production`, set at least:
   - `APP_DOMAIN=found.example.edu`
   - `FRONTEND_ORIGIN=https://found.example.edu`
   - `JWT_ISSUER=https://found.example.edu`
   - `COOKIE_SECURE=true`
   - fresh `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `JWT_SECRET`, `BOOTSTRAP_ADMIN_SECRET`.
3. Start with the `https` profile:

   ```powershell
   docker compose --env-file .env.production -f compose.prod.yaml --profile https up -d --build
   ```

4. `deploy/Caddyfile` reads `{$APP_DOMAIN}` and reverse-proxies all HTTP/HTTPS traffic to
   `app:8080`; Caddy obtains and renews the certificate automatically and persists it in the
   `caddy_data` and `caddy_config` volumes. WebSocket upgrades for `/api/v1/ws` pass through the
   same proxy. The `app` container remains bound to `127.0.0.1:${APP_PORT}` only, so it is not
   directly reachable from the internet.
5. If a host-level reverse proxy (for example Caddy, Nginx, or Traefik on the host) terminates TLS
   instead, do not start the `caddy` profile; proxy to `http://127.0.0.1:${APP_PORT}` and keep the
   same env settings (`COOKIE_SECURE=true`, HTTPS `FRONTEND_ORIGIN` and `JWT_ISSUER`).

## 7. First administrator bootstrap

There are no default administrator credentials. Bootstrap is one-time and closes itself in a
transaction. Example against the local production check (`http://localhost:8090`; replace with the
HTTPS origin in a real deployment):

```bash
# 1. Obtain the XSRF-TOKEN cookie (keep the cookie jar)
curl -sS -c cookies.txt -b cookies.txt http://localhost:8090/api/v1/auth/csrf -o /dev/null

# 2. Read the token from the cookie jar (field 7)
XSRF=$(awk '$6=="XSRF-TOKEN" {print $7}' cookies.txt)

# 3. Create the first administrator
curl -sS -i -b cookies.txt -c cookies.txt -X POST http://localhost:8090/api/v1/admin/bootstrap \
  -H "Content-Type: application/json" \
  -H "X-XSRF-TOKEN: $XSRF" \
  -H "X-Admin-Bootstrap-Secret: <BOOTSTRAP_ADMIN_SECRET>" \
  -d '{"email":"admin@example.test","displayName":"Desk Administrator","password":"<12-to-72-char-password>"}'
```

Expected: `201 Created` with roles `["USER","ADMIN"]`. Then remove/blank
`BOOTSTRAP_ADMIN_SECRET` in `.env.production` and recreate the `app` container so the one-time
secret is no longer present in the environment:

```powershell
docker compose --env-file .env.production -f compose.prod.yaml up -d --force-recreate app
```

On Railway, blank `BOOTSTRAP_ADMIN_SECRET` in the `app` service variables and redeploy/restart
instead (section 2, step 8); the public origin needs no `curl` cookies file if the call is made from
a page on the same origin.

With no bootstrap secret configured, `POST /api/v1/admin/bootstrap` returns `503
ADMIN_BOOTSTRAP_DISABLED`; a second attempt after success returns `409
ADMIN_ALREADY_PROVISIONED`. Never reuse the bootstrap secret or the administrator password
elsewhere.

## 8. Post-deploy verification checklist

Run these against the deployed origin in a private/incognito browser (or with `curl`) before
announcing the URL:

- [ ] `GET /` returns the SPA shell (`200`); direct loads/refreshes of `/login`, `/register`,
      `/items/{id}`, `/reports/new`, `/me`, `/me/matches`, `/admin` return the SPA (`200`).
- [ ] `GET /healthz` returns `200 {"status":"UP"}`.
- [ ] `GET /api/v1/users/me` without a session returns `401` JSON; `GET /api/v1/items` and public
      reference routes return `200`; an unknown `/api/...` path does not return the SPA shell.
- [ ] Register a regular account and log in. With `COOKIE_SECURE=true` over HTTPS, inspect the
      `LF_ACCESS` cookie: `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/v1`, ~15 minute
      expiry. `XSRF-TOKEN` is readable by the SPA (`Path=/`).
- [ ] A state-changing request without `X-XSRF-TOKEN` returns `403` with the
      `{timestamp,status,code,message}` envelope; the same action through the SPA (or with the
      current cookie value in `X-XSRF-TOKEN`) succeeds.
- [ ] Create a lost report, upload a photo (PNG/JPEG/WebP, ≤ 5 MiB), verify the owner image download;
      moderate/publish it as staff/admin and verify the public detail page and public image URL.
- [ ] Create a matching lost/found pair and confirm a suggestion appears with seven factor
      explanations, including `IMAGE` (or `IMAGE_NOT_PROVIDED` when one side has no uploaded photo);
      check admin match review, matching settings (`GET/PUT /api/v1/admin/matching/settings`) and
      reconcile.
- [ ] Submit a private claim with evidence upload (PNG/JPEG/PDF, ≤ 5 MiB); confirm admin claim review
      and evidence download work and return `no-store`; approve and schedule a handover; record
      safekeeping/custody events; complete the handover and verify the item becomes `RETURNED`.
- [ ] Live notifications arrive over WebSocket (`/api/v1/ws`, `/user/queue/notifications`) through
      the HTTPS proxy; the REST inbox and deep links work as fallback.
- [ ] Admin analytics charts, account administration, reference data, safekeeping guidance
      (`GET/PUT /api/v1/admin/safekeeping/settings`), and audit log filters load without errors.
- [ ] Layouts are usable at mobile/tablet/desktop widths and the browser console is free of errors.
- [ ] Restart/recreate the `app` container (on Railway: redeploy/restart the `app` service without
      deleting its volume) and confirm the report, uploaded photo, claims, and accounts persist
      (database and storage volumes intact). The Railway run of 22 December 2026 is recorded check
      by check in [`testing/evidence/railway-cloud-verification.md`](testing/evidence/railway-cloud-verification.md).

## 9. Backups, volumes, and recovery

Persistent state lives in named volumes (on Railway: the MySQL service volume at `/var/lib/mysql`
and the `app` service volume mounted at `/data`, backed up together from the Railway dashboard):

- `mysql_data` (`/var/lib/mysql`) — all relational data, audit logs, notifications, metadata.
- `report_images` (`/data/report-images`) — uploaded report photos.
- `private_evidence` (`/data/private-evidence`) — private claim evidence (sensitive).
- `caddy_data`, `caddy_config` — TLS certificates/keys and Caddy state.

Back up the database and both storage volumes **together**; a database-only backup leaves image and
evidence metadata pointing at missing files. Example database dump:

```powershell
docker compose --env-file .env.production -f compose.prod.yaml exec -T mysql `
  sh -c 'exec mysqldump --single-transaction -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' `
  > "lost_found_$(Get-Date -Format yyyyMMdd-HHmmss).sql"
```

Copy/archive the `report_images` and `private_evidence` volumes on the same schedule, encrypt the
backups (evidence is private), and test a restore on a separate host/volume before relying on it.
`docker compose ... down` keeps volumes; `docker compose ... down -v` **destroys** all named volumes
including the database, uploads, and certificates — never use `-v` on production.

## 10. Operations: logs, health, updates

```powershell
# Status and logs
docker compose --env-file .env.production -f compose.prod.yaml ps
docker compose --env-file .env.production -f compose.prod.yaml logs -f app

# Restart the app (migrations and startup matching reconciliation run on boot)
docker compose --env-file .env.production -f compose.prod.yaml restart app

# Deploy a new revision (rebuild image, recreate app)
docker compose --env-file .env.production -f compose.prod.yaml up -d --build
```

- **Migrations:** Flyway runs automatically on app startup (`validate-on-migrate: true`,
  `clean-disabled: true`). Back up first; never edit an applied migration.
- **Health:** use `GET /healthz` for container/platform liveness checks; application logs go to the
  container's stdout/stderr.
- **Matching:** startup/first reconcile writes `matching.applied_configuration` and retires stale
  snapshots when the algorithm version, thresholds, or weights differ. After-commit recomputation is
  asynchronous with retries and a periodic repair task.
- **Secret rotation:** replacing `JWT_SECRET` invalidates all existing sessions (users log in again).
  Changing `MYSQL_PASSWORD` requires updating both the database user and `.env.production`.
- **Resource tuning:** adjust `JAVA_OPTS` (heap) and MySQL resources for expected load; uploaded
  files live on disk volumes, not in MySQL.

## 11. Platform notes (Render, Railway, Fly.io, VPS, other PaaS)

- **Railway is verified:** section 2 documents the actual Railway procedure and the deployment at
  https://app-production-5fd7a090.up.railway.app; the notes below are the generalized rules.
- **Single image:** deploy the root `Dockerfile` image; the platform supplies `PORT`, which the
  entrypoint honours. Do not run the SPA and API as separate services.
- **Database:** supply an external MySQL 8.4-compatible managed database (or run the `mysql` service
  on a private network). Set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` for the `app`. Do **not**
  reuse the local Compose `sslMode=DISABLED` URL against a managed/remote database: configure TLS
  with certificate/hostname verification as required by the provider (the Railway deployment uses
  `sslMode=PREFERRED` against the private `mysql.railway.internal` host, with Railway reference
  variables so no database password appears in the app's own variables).
- **Persistent storage:** attach a persistent disk/volume and mount it for both
  `/data/report-images` and `/data/private-evidence` (separate subpaths of one private disk are
  fine; the Railway deployment mounts one volume at `/data`). If the platform mounts volumes as
  root while the image runs as a non-root user, the bundled `docker-entrypoint.sh` fixes ownership
  of the two directories and drops privileges. Ephemeral container filesystems lose uploads on
  redeploy.
- **Environment:** set `MYSQL_*`/DB credentials, `JWT_SECRET`, `JWT_ISSUER`, `JWT_ACCESS_TTL`,
  `BOOTSTRAP_ADMIN_SECRET`, `FRONTEND_ORIGIN` (exact public HTTPS origin, no trailing slash),
  `COOKIE_SECURE=true`, `COOKIE_SAME_SITE=Strict`, and optionally `JAVA_OPTS`.
- **TLS and WebSocket:** terminate TLS at the platform or a reverse proxy (Caddy/Nginx/Traefik) in
  front of the app, and confirm the platform forwards WebSocket upgrades for `/api/v1/ws`
  (`/user/queue/notifications`). Forwarded headers are handled with `SERVER_FORWARD_HEADERS_STRATEGY=native`.
- **Migrations:** let the app run Flyway on boot (single instance), or run them as a release step
  before switching traffic; keep `clean-disabled` semantics and never run destructive DB commands.
- **Bootstrap:** run the one-time admin bootstrap against the public HTTPS origin (section 7), then
  remove `BOOTSTRAP_ADMIN_SECRET` from the platform's environment and restart the service.

## 12. Security hardening

- Use fresh, unique, high-entropy secrets for the database, `JWT_SECRET` (Base64 of ≥ 32 random
  bytes), and `BOOTSTRAP_ADMIN_SECRET`; never reuse development or demo values, never commit
  `.env.production`.
- Set `COOKIE_SECURE=true` and serve only HTTPS. Keep `COOKIE_SAME_SITE=Strict`. Set
  `FRONTEND_ORIGIN` to the exact public HTTPS origin (single CORS allow-list entry).
- Keep MySQL off the public internet (Compose does not publish its port); for managed/external
  databases require TLS verification. Restrict host SSH/firewall access and keep ports 80/443 as the
  only public application ports.
- Never load `demo_seed.sql`, the sample password (`DemoPass!2026`), or `@demo.lostfound.test`
  accounts into production.
- The generated OpenAPI document (`/v3/api-docs`, `/v3/api-docs.yaml`) and Swagger UI
  (`/swagger-ui/index.html`) are public `GET` routes and expose route/schema information only (no
  data, no credentials). Keep them for demos, or disable them in a hardened production
  environment with `SPRINGDOC_API_DOCS_ENABLED=false` and `SPRINGDOC_SWAGGER_UI_ENABLED=false`.
  The API endpoints themselves keep their normal authentication and CSRF enforcement either way.
- Clear `BOOTSTRAP_ADMIN_SECRET` after the first administrator exists; the endpoint is disabled
  (`503`) when the secret is blank and refuses a second provisioning attempt (`409`).
- Use least privilege: `ADMIN` only for accounts, reference data, analytics, audit, matching
  settings, and safekeeping guidance; `STAFF` for operational workflows. The last active
  administrator cannot be suspended.
- Protect `/data/private-evidence` and its backups as confidential data; evidence downloads are
  authorized and served with `no-store`. Never expose storage directories through a web server.
- Set strong administrator passwords (12–72 characters), review audit logs and application logs,
  apply image/dependency updates, and rotate `JWT_SECRET` if a token compromise is suspected (this
  signs everyone out).
- Do not expose container error details: the API returns generic error envelopes and the server is
  configured with `include-message: never` and `include-stacktrace: never`.

## 13. Known limitations

- The public deployment runs on Railway's Trial workspace using the Railway-provided
  `*.up.railway.app` domain (section 2); no custom domain, paid plan, SLA or autoscaling is
  configured. It is a single app instance backed by one MySQL service and one `/data` volume, and
  `/v3/api-docs` / Swagger UI remain enabled by default in this deployment.
- Uploads are stored on a local/private filesystem (named volumes or a mounted persistent disk),
  not in private object storage; operators are responsible for volumes, disk capacity, and backups.
- There is no built-in multi-instance/HA configuration: the bundled Compose file runs one app
  instance and one MySQL instance, and the app's local file storage is not shared across replicas.
- Analytics is read-only SQL aggregation over the operational tables; there is no separate
  reporting store or data-warehouse export.
