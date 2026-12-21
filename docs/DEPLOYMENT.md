# Production deployment guide — The Found Desk

This guide describes how to deploy The Found Desk as a single-origin web application: the built Vue
SPA and the Spring Boot REST API are served from one HTTPS origin backed by MySQL 8.4 and persistent
private file storage.

## 1. Current deployment status (21 December 2026)

- **Prepared and locally verified; public HTTPS deployment pending provider credentials.**
- The production image (`Dockerfile`), `compose.prod.yaml`, `.env.production.example`, and
  `deploy/Caddyfile` are complete and were exercised locally on 21 December 2026 (see section 4 for
  exactly what was verified).
- No public cloud deployment has been performed yet: there are no provider accounts/credentials, no
  public DNS name, and no public TLS certificate in this environment. **No public URL is claimed.**
- No demo data, demo accounts, or published credentials may be used in any deployment.

## 2. Architecture

### Single image

`Dockerfile` builds one runnable image in three stages:

1. `node:24-alpine` runs `npm ci` and `npm run build` (`vue-tsc --noEmit && vite build`) for the SPA.
2. `maven:3.9.12-eclipse-temurin-21` packages the Spring Boot jar with `database/migrations`
   bundled into the classpath (`db/migration`).
3. `eclipse-temurin:21-jre` is the runtime:
   - runs as the non-root `app` user;
   - serves the SPA from `/app/static` via
     `SPRING_WEB_RESOURCES_STATIC_LOCATIONS=file:/app/static/` (with `SpaForwardController`
     forwarding SPA routes to `index.html`);
   - stores report photos in `/data/report-images` (`REPORT_IMAGE_DIRECTORY`) and private claim
     evidence in `/data/private-evidence` (`CLAIM_EVIDENCE_DIRECTORY`);
   - sets `SERVER_FORWARD_HEADERS_STRATEGY=native` for proxy-forwarded headers;
   - supports `JAVA_OPTS` (default `-Xms128m -Xmx512m`);
   - starts with `exec java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar /app/app.jar`, so a platform
     `PORT` variable is honoured.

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

## 3. Prerequisites

- A Linux host, VM, or VPS with Docker Engine/Desktop and Docker Compose v2, or a container platform
  (see section 10).
- Outbound network access during the image build (base images, npm registry, Maven Central).
- For HTTPS with the bundled Caddy profile:
  - a DNS name (`APP_DOMAIN`) whose A/AAAA record points at the host;
  - inbound TCP ports 80 and 443 reachable from the internet (Caddy needs port 80 for ACME HTTP
    validation and automatic redirects);
  - the host's public IP and firewall/security-group rules configured accordingly.
- A password manager or secret store to generate and hold production secrets.
- Optional: `curl` (or PowerShell) for the bootstrap and verification calls, and `openssl` for
  secret generation.

## 4. Environment and secrets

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

Open `http://localhost:8090` (`APP_PORT`). The app container applies Flyway migrations V1–V12 on
startup against the fresh `mysql_data` volume and reconciles matching snapshots.

Verified locally on 21 December 2026:

- production image build succeeded;
- fresh MySQL volume → Flyway V1–V12 applied;
- `GET /` and SPA routes returned `200`; `GET /healthz` returned `200`; `GET /api/v1/users/me`
  returned `401`; unauthenticated/public API rules behaved as specified;
- admin bootstrap succeeded, followed by login;
- `POST` without `X-XSRF-TOKEN` returned `403`; with the token it returned `201`;
- lost report creation, photo upload, owner download and (after moderation publish) public image
  download succeeded;
- after a container restart, the report and uploaded image were still served from the named
  volumes.

## 5. HTTPS deployment with Caddy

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

## 6. First administrator bootstrap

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

With no bootstrap secret configured, `POST /api/v1/admin/bootstrap` returns `503
ADMIN_BOOTSTRAP_DISABLED`; a second attempt after success returns `409
ADMIN_ALREADY_PROVISIONED`. Never reuse the bootstrap secret or the administrator password
elsewhere.

## 7. Post-deploy verification checklist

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
- [ ] Restart/recreate the `app` container and confirm the report, uploaded photo, claims, and
      accounts persist (database and storage volumes intact).

## 8. Backups, volumes, and recovery

Persistent state lives in named volumes:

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

## 9. Operations: logs, health, updates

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

## 10. Platform notes (Render, Railway, Fly.io, VPS, other PaaS)

- **Single image:** deploy the root `Dockerfile` image; the platform supplies `PORT`, which the
  entrypoint honours. Do not run the SPA and API as separate services.
- **Database:** supply an external MySQL 8.4-compatible managed database (or run the `mysql` service
  on a private network). Set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` for the `app`. Do **not**
  reuse the local Compose `sslMode=DISABLED` URL against a managed/remote database: configure TLS
  with certificate/hostname verification as required by the provider.
- **Persistent storage:** attach a persistent disk/volume and mount it for both
  `/data/report-images` and `/data/private-evidence` (separate subpaths of one private disk are
  fine). Ephemeral container filesystems lose uploads on redeploy.
- **Environment:** set `MYSQL_*`/DB credentials, `JWT_SECRET`, `JWT_ISSUER`, `JWT_ACCESS_TTL`,
  `BOOTSTRAP_ADMIN_SECRET`, `FRONTEND_ORIGIN` (exact public HTTPS origin, no trailing slash),
  `COOKIE_SECURE=true`, `COOKIE_SAME_SITE=Strict`, and optionally `JAVA_OPTS`.
- **TLS and WebSocket:** terminate TLS at the platform or a reverse proxy (Caddy/Nginx/Traefik) in
  front of the app, and confirm the platform forwards WebSocket upgrades for `/api/v1/ws`
  (`/user/queue/notifications`). Forwarded headers are handled with `SERVER_FORWARD_HEADERS_STRATEGY=native`.
- **Migrations:** let the app run Flyway on boot (single instance), or run them as a release step
  before switching traffic; keep `clean-disabled` semantics and never run destructive DB commands.
- **Bootstrap:** run the one-time admin bootstrap against the public HTTPS origin (section 6), then
  remove `BOOTSTRAP_ADMIN_SECRET` from the platform's environment and restart the service.

## 11. Security hardening

- Use fresh, unique, high-entropy secrets for the database, `JWT_SECRET` (Base64 of ≥ 32 random
  bytes), and `BOOTSTRAP_ADMIN_SECRET`; never reuse development or demo values, never commit
  `.env.production`.
- Set `COOKIE_SECURE=true` and serve only HTTPS. Keep `COOKIE_SAME_SITE=Strict`. Set
  `FRONTEND_ORIGIN` to the exact public HTTPS origin (single CORS allow-list entry).
- Keep MySQL off the public internet (Compose does not publish its port); for managed/external
  databases require TLS verification. Restrict host SSH/firewall access and keep ports 80/443 as the
  only public application ports.
- Never load `demo_seed.sql`, the demonstration password (`DemoPass!2026`), or `@demo.lostfound.test`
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

## 12. Known limitations

- A public cloud HTTPS deployment has not been performed yet (see section 1); the deployment is
  ready and locally verified, pending provider credentials and a DNS name.
- Uploads are stored on a local/private filesystem (named volumes or a mounted persistent disk),
  not in private object storage; operators are responsible for volumes, disk capacity, and backups.
- There is no built-in multi-instance/HA configuration: the bundled Compose file runs one app
  instance and one MySQL instance, and the app's local file storage is not shared across replicas.
- Analytics is read-only SQL aggregation over the operational tables; there is no separate
  reporting store or data-warehouse export.
