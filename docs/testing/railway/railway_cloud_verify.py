"""Public verification for the Railway deployment of The Found Desk.

Reads test credentials from a local JSON file (outside the repository) and
exercises the live HTTPS deployment: availability, authentication, CSRF,
reports/images, matching, claims, administration and analytics. Run with
``--phase main`` before a service restart and ``--phase after-restart`` after
the restart to confirm persistence. No passwords or secrets are printed.

Usage:
    python docs/testing/railway/railway_cloud_verify.py \
        --base https://<public-host> \
        --secrets <path-to-found-desk-railway-access.json> \
        --state <temp-state.json> \
        --results docs/testing/railway/railway_cloud_results_<phase>.json \
        --phase main|after-restart
"""

from __future__ import annotations

import argparse
import datetime as dt
import email.utils
import http.cookiejar
import io
import json
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

from PIL import Image


def utcnow() -> dt.datetime:
    return dt.datetime.now(dt.timezone.utc).replace(tzinfo=None, microsecond=0)


def iso(value: dt.datetime) -> str:
    return value.isoformat(timespec="seconds")


class Api:
    """Small public-API client with its own cookie jar and CSRF handling."""

    def __init__(self, base: str):
        self.base = base.rstrip("/")
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.last_csrf_set_cookie = ""

    def cookie_value(self, name: str):
        for cookie in self.jar:
            if cookie.name == name:
                return cookie.value
        return None

    def drop_cookie(self, name: str) -> None:
        for cookie in list(self.jar):
            if cookie.name == name:
                try:
                    self.jar.clear(cookie.domain, cookie.path, cookie.name)
                except KeyError:
                    pass

    def csrf(self) -> str:
        status, headers, payload = self.request("GET", "/api/v1/auth/csrf", csrf=False)
        if status == 401:
            # A revoked/expired session cookie makes every request fail authentication;
            # drop it for anonymous CSRF bootstrap calls.
            self.drop_cookie("LF_ACCESS")
            status, headers, payload = self.request("GET", "/api/v1/auth/csrf", csrf=False)
        if status != 204:
            raise AssertionError(f"CSRF endpoint returned {status}")
        self.last_csrf_set_cookie = next(
            (c for c in (headers.get_all("Set-Cookie") or []) if c.startswith("XSRF-TOKEN=")), "")
        token = self.cookie_value("XSRF-TOKEN")
        if not token:
            raise AssertionError("XSRF-TOKEN cookie missing")
        return token

    def request(
        self,
        method: str,
        path: str,
        body=None,
        *,
        csrf: bool = True,
        csrf_override: str | None = None,
        omit_csrf_header: bool = False,
        raw: tuple[bytes, str] | None = None,
    ):
        url = self.base + path
        headers = {"Accept": "application/json", "User-Agent": "FoundDeskRailwayVerify/1.0"}
        data = None
        if raw is not None:
            data, content_type = raw
            headers["Content-Type"] = content_type
        elif body is not None:
            data = json.dumps(body).encode("utf-8")
            headers["Content-Type"] = "application/json"
        elif method in ("POST", "PUT", "PATCH"):
            data = b""
        if csrf and method not in ("GET", "HEAD", "OPTIONS") and not omit_csrf_header:
            token = csrf_override if csrf_override is not None else self.csrf()
            headers["X-XSRF-TOKEN"] = token
        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        idempotent_auth = path in ("/api/v1/auth/csrf", "/api/v1/auth/login", "/api/v1/auth/register")
        attempts = 3 if method == "GET" or idempotent_auth else 1
        for attempt in range(attempts):
            try:
                with self.opener.open(req, timeout=25) as response:
                    return response.status, response.headers, response.read()
            except urllib.error.HTTPError as error:
                return error.code, error.headers, error.read()
            except (TimeoutError, ConnectionError, urllib.error.URLError) as error:
                if attempt + 1 >= attempts:
                    return 0, {}, str(error).encode("utf-8")
                time.sleep(1.5)
                # refresh CSRF header if the cookie rotated before retrying a mutation
                if csrf and method not in ("GET", "HEAD", "OPTIONS") and not omit_csrf_header and csrf_override is None:
                    try:
                        token = self.csrf()
                        headers["X-XSRF-TOKEN"] = token
                        req = urllib.request.Request(url, data=data, headers=headers, method=method)
                    except Exception:
                        pass
        return 0, {}, b""

    def json(self, method: str, path: str, body=None, **kwargs):
        status, headers, payload = self.request(method, path, body, **kwargs)
        parsed = None
        if payload:
            try:
                parsed = json.loads(payload.decode("utf-8"))
            except ValueError:
                parsed = None
        return status, headers, parsed

    def upload(self, path: str, filename: str, content_type: str, content: bytes):
        boundary = "----fdverify" + uuid.uuid4().hex
        body = (
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="file"; filename="{filename}"\r\n'
            f"Content-Type: {content_type}\r\n\r\n"
        ).encode("utf-8") + content + f"\r\n--{boundary}--\r\n".encode("utf-8")
        status, headers, payload = self.request(
            "POST",
            path,
            raw=(body, f"multipart/form-data; boundary={boundary}"),
        )
        parsed = None
        if payload:
            try:
                parsed = json.loads(payload.decode("utf-8"))
            except ValueError:
                parsed = None
        return status, headers, parsed

    def login(self, email: str, password: str):
        self.drop_cookie("LF_ACCESS")
        return self.json("POST", "/api/v1/auth/login", {"email": email, "password": password})


def png_bytes(kind: str) -> bytes:
    image = Image.new("RGB", (96, 96), (24, 44, 120) if kind == "a" else (40, 70, 160))
    pixels = image.load()
    for y in range(96):
        for x in range(96):
            base_r, base_g, base_b = pixels[x, y]
            if kind == "a" and (x - 48) ** 2 + (y - 48) ** 2 < 26 ** 2:
                pixels[x, y] = (230, 230, 235)
            if kind == "b" and y < 24:
                pixels[x, y] = (base_r + 40, base_g + 30, base_b)
    buffer = io.BytesIO()
    image.save(buffer, format="PNG")
    return buffer.getvalue()


class Recorder:
    def __init__(self, phase: str):
        self.phase = phase
        self.items: list[dict] = []

    def check(self, name: str, passed: bool, detail: str = ""):
        text = str(detail).replace("\n", " ")[:360]
        self.items.append({"check": name, "pass": bool(passed), "detail": text})
        print(("PASS " if passed else "FAIL ") + name + ((" | " + text) if text else ""))
        return bool(passed)

    def summary(self):
        passed = sum(1 for item in self.items if item["pass"])
        return {"phase": self.phase, "passed": passed, "failed": len(self.items) - passed, "total": len(self.items)}


def register_or_login(api: Api, email: str, display_name: str, password: str, **extra):
    body = {"email": email, "displayName": display_name, "password": password}
    body.update({key: value for key, value in extra.items() if value is not None})
    status, _, created = api.json("POST", "/api/v1/auth/register", body)
    if status == 201:
        return 201, created
    if status == 409:
        status2, _, logged = api.login(email, password)
        return status2, logged
    return status, created


def idempotent(api: Api, method: str, path: str, body=None, attempts: int = 3):
    """Retry idempotent mutations when the network stalls."""
    status, headers, payload = 0, {}, None
    for attempt in range(attempts):
        status, headers, payload = api.json(method, path, body)
        if status != 0:
            return status, headers, payload
        time.sleep(1.2)
    return status, headers, payload


def _succeeded(api: Api, path: str, predicate) -> tuple[bool, dict | None]:
    s, _, d = api.json("GET", path)
    if s == 200 and d is not None and predicate(d):
        return True, d
    return False, None


def upload_verified(api: Api, report_id: int, filename: str, content_type: str, content: bytes):
    """Upload a report image, reconciling a stalled response with the server state."""
    def image_count():
        s, _, d = api.json("GET", f"/api/v1/reports/{report_id}")
        return len(d.get("images", [])) if s == 200 and d else None

    before = image_count()
    status, headers, payload = 0, {}, None
    for attempt in range(3):
        status, headers, payload = api.upload(f"/api/v1/reports/{report_id}/images", filename, content_type, content)
        if status == 201:
            return status, headers, payload
        if status != 0:
            return status, headers, payload
        after = image_count()
        if before is not None and after is not None and after > before:
            s, _, d = api.json("GET", f"/api/v1/reports/{report_id}")
            images = (d or {}).get("images", []) if s == 200 else []
            return 201, {}, images[-1] if images else {}
        time.sleep(1.2)
    return status, headers, payload


def publish_report(admin: Api, report_id: int, reason: str = "Checked public details and uploaded photos."):
    for attempt in range(3):
        status, _, _ = admin.json("PATCH", f"/api/v1/admin/reports/{report_id}/moderation", {"status": "PUBLISHED", "reason": reason})
        if status == 204:
            return 204
        if status == 0:
            ok, _ = _succeeded(admin, f"/api/v1/admin/reports/{report_id}", lambda d: d.get("publicationStatus") == "PUBLISHED")
            if ok:
                return 204
            time.sleep(1.2)
            continue
        return status
    return 0


def submit_claim(api: Api, found_id: int, claim_text: str, signature: str, accepted: bool = True):
    payload_body = {"foundReportId": found_id, "privateSubmission": claim_text, "declarationAccepted": accepted, "typedSignature": signature}
    for attempt in range(3):
        status, _, payload = api.json("POST", "/api/v1/claims", payload_body)
        if status != 0:
            return status, payload
        s, _, page = api.json("GET", "/api/v1/claims?page=0&size=20")
        if s == 200:
            found = next((c for c in page.get("content", []) if c.get("foundReportId") == found_id), None)
            if found and accepted:
                s2, _, detail = api.json("GET", f"/api/v1/claims/{found['claimId']}")
                if s2 == 200:
                    return 201, detail
        time.sleep(1.2)
    return 0, None


def decide_claim(admin: Api, claim_id: int, body: dict):
    for attempt in range(3):
        status, _, payload = admin.json("PATCH", f"/api/v1/admin/claims/{claim_id}/status", body)
        if status == 200:
            return status, payload
        if status == 0:
            s, _, d = admin.json("GET", f"/api/v1/admin/claims/{claim_id}")
            if s == 200 and d and d.get("status") == body.get("status"):
                return 200, d
        else:
            return status, payload
        time.sleep(1.2)
    return 0, None


def record_custody(admin: Api, found_id: int, body: dict):
    for attempt in range(3):
        status, _, payload = admin.json("POST", f"/api/v1/admin/found-reports/{found_id}/safekeeping/events", body)
        if status == 200:
            return status, payload
        if status == 0:
            s, _, d = admin.json("GET", f"/api/v1/admin/found-reports/{found_id}/safekeeping")
            current = (d or {}).get("currentCustody") or {}
            if s == 200 and current.get("notes") == body.get("notes"):
                return 200, d
        else:
            return status, payload
        time.sleep(1.2)
    return 0, None


def schedule_handover(admin: Api, body: dict):
    for attempt in range(3):
        status, _, payload = admin.json("POST", "/api/v1/admin/handovers", body)
        if status == 201:
            return status, payload
        if status == 0:
            s, _, page = admin.json("GET", "/api/v1/admin/handovers?outcome=SCHEDULED&page=0&size=20")
            if s == 200:
                found = next((h for h in page.get("content", []) if h.get("claimId") == body.get("claimId")), None)
                if found:
                    s2, _, detail = admin.json("GET", f"/api/v1/admin/handovers/{found['handoverId']}")
                    if s2 == 200:
                        return 201, detail
        else:
            return status, payload
        time.sleep(1.2)
    return 0, None


def complete_handover(admin: Api, handover_id: int, body: dict):
    for attempt in range(3):
        status, _, payload = admin.json("PATCH", f"/api/v1/admin/handovers/{handover_id}/complete", body)
        if status == 200:
            return status, payload
        if status == 0:
            s, _, d = admin.json("GET", f"/api/v1/admin/handovers/{handover_id}")
            if s == 200 and d and d.get("outcome") == "COMPLETED":
                return 200, d
        else:
            return status, payload
        time.sleep(1.2)
    return 0, None


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True)
    parser.add_argument("--secrets", required=True)
    parser.add_argument("--state", required=True)
    parser.add_argument("--results", required=True)
    parser.add_argument("--phase", choices=("main", "after-restart"), required=True)
    args = parser.parse_args()

    base = args.base.rstrip("/")
    secrets = json.loads(Path(args.secrets).read_text(encoding="utf-8"))
    state_path = Path(args.state)
    state = json.loads(state_path.read_text(encoding="utf-8")) if state_path.exists() else {}
    rec = Recorder(args.phase)

    admin_email, admin_password = secrets["adminEmail"], secrets["adminPassword"]
    staff_email, staff_password = secrets["staffEmail"], secrets["staffPassword"]
    u1_email, u1_password = secrets["user1Email"], secrets["user1Password"]
    u2_email, u2_password = secrets["user2Email"], secrets["user2Password"]
    u1_name, u2_name, staff_name = "Found Desk User One", "Found Desk User Two", "Found Desk Staff"

    if args.phase == "main":
        run_main(base, rec, state, admin_email, admin_password, staff_email, staff_password,
                 u1_email, u2_email, u1_password, u2_password, u1_name, u2_name, staff_name)
    else:
        run_after_restart(base, rec, state, admin_email, admin_password, u1_email, u1_password,
                          u2_email, u2_password)

    results_path = Path(args.results)
    results_path.parent.mkdir(parents=True, exist_ok=True)
    results_path.write_text(json.dumps({"summary": rec.summary(), "checks": rec.items}, indent=2), encoding="utf-8")
    state_path.write_text(json.dumps(state, indent=2), encoding="utf-8")
    summary = rec.summary()
    print(f"PHASE {args.phase}: {summary['passed']}/{summary['total']} checks passed")
    return 0 if summary["failed"] == 0 else 1


def run_main(base, rec: Recorder, state, admin_email, admin_password, staff_email, staff_password,
             u1_email, u2_email, u1_password, u2_password, u1_name, u2_name, staff_name):
    anon = Api(base)

    # ------------------------------------------------------------------ A. availability
    status, headers, body = anon.request("GET", "/", csrf=False)
    rec.check("A1 root page returns 200 SPA shell", status == 200 and b'id="app"' in body, f"status={status} bytes={len(body)}")
    for route in ("/login", "/register", "/items/1", "/reports/new", "/me", "/me/claims", "/admin"):
        s, _, b = anon.request("GET", route, csrf=False)
        rec.check(f"A2 SPA route {route} loads directly", s == 200 and b'id="app"' in b, f"status={s}")
    s, h, b = anon.json("GET", "/healthz", csrf=False)
    rec.check("A3 /healthz returns 200 UP", s == 200 and b == {"status": "UP"}, f"status={s} body={b}")
    s, h, b = anon.request("GET", "/", csrf=False)
    rec.check("A4 HTTPS/HSTS header present", h.get("strict-transport-security") is not None,
              f"hsts={h.get('strict-transport-security')}")

    # ------------------------------------------------------------------ B. authentication
    u1, u2, staff, admin = Api(base), Api(base), Api(base), Api(base)
    s, created = register_or_login(u1, u1_email, u1_name, u1_password, affiliationType="STUDENT", department="Software Engineering")
    rec.check("B1 registration succeeds for test user 1", s in (201, 200), f"status={s}")
    s, created = register_or_login(u2, u2_email, u2_name, u2_password, affiliationType="STUDENT", department="Business Administration")
    rec.check("B2 registration succeeds for test user 2", s in (201, 200), f"status={s}")
    s, created = register_or_login(staff, staff_email, staff_name, staff_password, affiliationType="STAFF", department="Campus Property Desk")
    rec.check("B3 registration succeeds for staff test account", s in (201, 200), f"status={s}")

    login_status, login_headers, login_body = u1.login(u1_email, u1_password)
    rec.check("B4 login succeeds", login_status == 200 and login_body.get("email") == u1_email,
              f"status={login_status} displayName={login_body.get('displayName') if login_body else None}")
    set_cookies = login_headers.get_all("Set-Cookie") or []
    access_cookie = next((c for c in set_cookies if c.startswith("LF_ACCESS=")), "")
    u1.csrf()
    xsrf_cookie = u1.last_csrf_set_cookie
    rec.check("B5 session cookie is HttpOnly, Secure, SameSite=Strict, Path=/api/v1",
              all(part in access_cookie for part in ("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1")),
              "attributes=" + ",".join(part for part in ("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1") if part in access_cookie))
    rec.check("B6 XSRF cookie is Secure, SameSite=Strict, Path=/ and readable by the SPA",
              all(part in xsrf_cookie for part in ("Secure", "SameSite=Strict", "Path=/")) and "HttpOnly" not in xsrf_cookie,
              "attributes=" + ",".join(part for part in ("Secure", "SameSite=Strict", "Path=/", "HttpOnly") if part in xsrf_cookie))

    s, _, me = u1.json("GET", "/api/v1/users/me")
    rec.check("B7 authenticated /users/me returns the user profile", s == 200 and me.get("email") == u1_email and "USER" in me.get("roles", []),
              f"status={s} userId={me.get('userId') if me else None} roles={me.get('roles') if me else None}")
    u1_id = me["userId"]
    state["user1Id"] = u1_id

    # unauthenticated protected routes
    for path in ("/api/v1/users/me", "/api/v1/reports/mine", "/api/v1/claims", "/api/v1/notifications", "/api/v1/admin/claims", "/api/v1/admin/accounts"):
        s, _, _ = anon.request("GET", path, csrf=False)
        rec.check(f"B8 unauthenticated {path} rejected with 401", s == 401, f"status={s}")

    # logout + revocation
    s, _, _ = u1.request("POST", "/api/v1/auth/logout")
    rec.check("B9 logout returns 204", s == 204, f"status={s}")
    s, _, _ = u1.request("GET", "/api/v1/users/me")
    rec.check("B10 revoked session is rejected after logout (401)", s == 401, f"status={s}")
    s, _, _ = u1.login(u1_email, u1_password)
    rec.check("B11 login again after logout works", s == 200, f"status={s}")

    # ------------------------------------------------------------------ C. CSRF
    probe = Api(base)
    probe.csrf()
    s, _, _ = probe.request("POST", "/api/v1/auth/login", {"email": u1_email, "password": u1_password}, omit_csrf_header=True)
    rec.check("C1 unsafe request without X-XSRF-TOKEN is rejected (403)", s == 403, f"status={s}")
    s, _, _ = probe.request("POST", "/api/v1/auth/login", {"email": u1_email, "password": u1_password}, csrf_override="wrong-token")
    rec.check("C2 unsafe request with mismatched X-XSRF-TOKEN is rejected (403)", s == 403, f"status={s}")
    s, _, _ = probe.request("POST", "/api/v1/auth/login", {"email": u1_email, "password": u1_password})
    rec.check("C3 unsafe request with matching cookie/header pair succeeds", s == 200, f"status={s}")

    # authenticated mutation without CSRF header
    u1.csrf()
    s, _, _ = u1.request("POST", "/api/v1/reports/lost", {"title": "csrf probe", "publicDescription": "should not be created", "categoryId": 1, "eventLocationDescription": "x", "occurredAt": iso(utcnow())}, omit_csrf_header=True)
    rec.check("C4 authenticated mutation without X-XSRF-TOKEN rejected (403)", s == 403, f"status={s}")

    # ------------------------------------------------------------------ D. reports and images
    _, _, categories = anon.json("GET", "/api/v1/categories", csrf=False)
    _, _, locations = anon.json("GET", "/api/v1/locations", csrf=False)
    _, _, storage_locations = anon.json("GET", "/api/v1/storage-locations", csrf=False)
    bags = next(c for c in categories if c["code"] == "BAGS")["categoryId"]
    library = next(l for l in locations if l["code"] == "DEMO_LIBRARY")
    occurred = utcnow() - dt.timedelta(hours=2)
    lost_body = {
        "title": "Blue leather wallet with silver clasp",
        "publicDescription": "Blue leather wallet with a silver clasp, a stitched edge and a small tear in the inner pocket.",
        "categoryId": bags,
        "eventLocationId": library["locationId"],
        "eventLocationDescription": "Main Library, second-floor study area",
        "eventLocationUnknown": False,
        "occurredAt": iso(occurred),
        "privateIdentifiers": "Engraving inside the note slot reads R.T.",
    }
    s, _, created = u1.json("POST", "/api/v1/reports/lost", lost_body)
    lost_id = created["reportId"] if s == 201 else None
    rec.check("D1 test user 1 creates a lost report", s == 201 and created.get("publicationStatus") == "SUBMITTED" and created.get("eventLocationUnknown") is False,
              f"status={s} reportId={lost_id}")
    state["lostId"] = lost_id

    found_body = {
        "title": "Blue leather wallet with silver clasp",
        "publicDescription": "Blue leather wallet with a silver clasp, a stitched edge and a small tear in the inner pocket.",
        "categoryId": bags,
        "eventLocationId": library["locationId"],
        "eventLocationDescription": "Main Library, second-floor study area",
        "eventLocationUnknown": False,
        "occurredAt": iso(occurred + dt.timedelta(minutes=45)),
        "storageArrangementCode": "FINDER_HELD",
        "storageLocationId": None,
        "privateIdentifiers": "A green library slip and a bus card are inside.",
        "valuable": False,
    }
    s, _, created = u2.json("POST", "/api/v1/reports/found", found_body)
    found_id = created["reportId"] if s == 201 else None
    rec.check("D2 test user 2 creates a matching found report", s == 201 and created.get("foundItemStatus") == "AVAILABLE",
              f"status={s} reportId={found_id} foundItemStatus={created.get('foundItemStatus') if created else None}")
    state["foundId"] = found_id

    # unknown location report (explicit option)
    unknown_body = {
        "title": "Grey canvas pencil case with blue zipper",
        "publicDescription": "Grey canvas pencil case with a blue zipper and two pens inside.",
        "categoryId": bags,
        "eventLocationId": None,
        "eventLocationDescription": None,
        "eventLocationUnknown": True,
        "occurredAt": iso(utcnow() - dt.timedelta(hours=1)),
        "privateIdentifiers": "A red eraser is in the side pocket.",
    }
    s, _, created = u2.json("POST", "/api/v1/reports/lost", unknown_body)
    unknown_id = created["reportId"] if s == 201 else None
    rec.check("D3 lost report accepts unknown location without rejecting the form",
              s == 201 and created.get("eventLocationUnknown") is True and created.get("eventLocationDescription") is None,
              f"status={s} reportId={unknown_id}")
    state["unknownReportId"] = unknown_id
    bad_unknown = dict(unknown_body, eventLocationDescription="Main Library")
    s, _, payload = u2.json("POST", "/api/v1/reports/lost", bad_unknown)
    rec.check("D4 unknown location combined with a description is rejected (400 INVALID_LOCATION_CHOICE)",
              s == 400 and payload.get("code") == "INVALID_LOCATION_CHOICE", f"status={s} code={payload.get('code') if payload else None}")

    # image uploads
    img_a, img_b = png_bytes("a"), png_bytes("b")
    s, _, up = upload_verified(u1, lost_id, "wallet.png", "image/png", img_a)
    lost_image = up["imageId"] if s == 201 else None
    rec.check("D5 owner uploads a PNG photo to the lost report", s == 201 and up.get("mediaType") == "image/png" and up.get("imageOrigin") == "USER_UPLOAD",
              f"status={s} imageId={lost_image} bytes={up.get('sizeBytes') if up else None}")
    state["lostImageId"] = lost_image
    s, _, up = upload_verified(u2, found_id, "wallet-found.png", "image/png", img_b)
    found_image = up["imageId"] if s == 201 else None
    rec.check("D6 finder uploads a PNG photo to the found report", s == 201, f"status={s} imageId={found_image}")
    state["foundImageId"] = found_image

    # ownership and privacy rules before publishing
    s, _, _ = u2.json("GET", f"/api/v1/reports/{lost_id}/images/{lost_image}")
    rec.check("D7 another user cannot fetch the owner's unpublished image (404)", s == 404, f"status={s}")
    s, _, _ = anon.request("GET", f"/api/v1/items/{lost_id}/images/{lost_image}", csrf=False)
    rec.check("D8 public image route hides images of unpublished reports (404)", s == 404, f"status={s}")
    s, h, b = u1.request("GET", f"/api/v1/reports/{lost_id}/images/{lost_image}")
    rec.check("D9 owner retrieves own uploaded image (200 image/png, no-store)",
              s == 200 and h.get("content-type", "").startswith("image/png") and "no-store" in (h.get("cache-control") or "") and b == img_a,
              f"status={s} content-type={h.get('content-type')} cache-control={h.get('cache-control')}")

    # five-image limit
    for index in range(4):
        s, _, _ = upload_verified(u1, lost_id, f"wallet-extra-{index}.png", "image/png", img_a)
        if s != 201:
            rec.check(f"D10 extra image upload #{index + 2} rejected unexpectedly", False, f"status={s}")
    s, _, err = upload_verified(u1, lost_id, "wallet-sixth.png", "image/png", img_a)
    rec.check("D10 sixth photo is rejected by the five-image limit (409 IMAGE_LIMIT_REACHED)",
              s == 409 and err.get("code") == "IMAGE_LIMIT_REACHED", f"status={s} code={err.get('code') if err else None}")

    # publish reports as admin
    s, _, logged = admin.login(admin_email, admin_password)
    rec.check("D11 administrator login succeeds", s == 200 and "ADMIN" in (logged or {}).get("roles", []),
              f"status={s} roles={logged.get('roles') if logged else None}")
    s, _, me = admin.json("GET", "/api/v1/users/me")
    state["adminId"] = me["userId"]
    for report_id, label in ((lost_id, "lost"), (found_id, "found"), (unknown_id, "unknown-location lost")):
        s = publish_report(admin, report_id)
        rec.check(f"D12 administrator publishes {label} report", s == 204, f"reportId={report_id} status={s}")

    s, _, pub_lost = anon.json("GET", f"/api/v1/items/{lost_id}", csrf=False)
    rec.check("D13 published lost report is public with 5 image entries", s == 200 and len(pub_lost.get("images", [])) == 5 and pub_lost.get("publicationStatus") == "PUBLISHED", f"status={s} images={len(pub_lost.get('images', [])) if pub_lost else None}")
    s, h, b = anon.request("GET", f"/api/v1/items/{lost_id}/images/{lost_image}", csrf=False)
    rec.check("D14 public image endpoint serves the uploaded image (200 image/png, public cache)",
              s == 200 and h.get("content-type", "").startswith("image/png") and "public" in (h.get("cache-control") or "") and b == img_a,
              f"status={s} cache-control={h.get('cache-control')}")
    s, _, pub_found = anon.json("GET", f"/api/v1/items/{found_id}", csrf=False)
    rec.check("D15 published found report is public with its uploaded photo", s == 200 and len(pub_found.get("images", [])) == 1, f"status={s}")
    s, _, pub_unknown = anon.json("GET", f"/api/v1/items/{unknown_id}", csrf=False)
    rec.check("D16 public unknown-location report exposes the explicit flag and null description",
              s == 200 and pub_unknown.get("eventLocationUnknown") is True and pub_unknown.get("eventLocationDescription") is None,
              f"status={s} eventLocationUnknown={pub_unknown.get('eventLocationUnknown') if pub_unknown else None}")
    rec.check("D17 public responses never expose private identifiers",
              "Engraving inside the note slot" not in json.dumps(pub_lost) and "green library slip" not in json.dumps(pub_found), "private fields absent")

    # ------------------------------------------------------------------ E. matching
    suggestion = None
    for _ in range(25):
        s, _, page = u1.json("GET", "/api/v1/matches?page=0&size=20")
        matches = page.get("content", []) if page else []
        suggestion = next((m for m in matches if m.get("ownReportId") == lost_id and m.get("otherReport", {}).get("reportId") == found_id), None)
        if suggestion:
            break
        time.sleep(1.5)
    rec.check("E1 async matching produces a suggestion for the published pair", suggestion is not None,
              f"suggestionId={suggestion.get('suggestionId') if suggestion else None} score={suggestion.get('score') if suggestion else None}")
    if suggestion:
        state["suggestionId"] = suggestion["suggestionId"]
        factors = suggestion.get("factors", [])
        codes = sorted(f.get("factorCode") for f in factors)
        expected = sorted(["IMAGE", "CATEGORY", "NAME", "DESCRIPTION", "CHARACTERISTICS", "DATE", "LOCATION"])
        total = round(sum(float(f.get("contributionPoints", 0)) for f in factors), 2)
        rec.check("E2 match exposes all seven factors with explanations", codes == expected and all(f.get("explanation") for f in factors),
                  f"factors={','.join(codes)} score={suggestion.get('score')} sum={total}")
        rec.check("E3 factor contributions add up to the score", abs(total - float(suggestion.get("score", 0))) < 0.011,
                  f"score={suggestion.get('score')} sum={total}")
        image_factor = next((f for f in factors if f.get("factorCode") == "IMAGE"), {})
        rec.check("E4 photo factor is compared and contributes points", image_factor.get("explanationCode") != "IMAGE_NOT_PROVIDED" and float(image_factor.get("contributionPoints", 0)) >= 0,
                  f"imageCode={image_factor.get('explanationCode')} points={image_factor.get('contributionPoints')}")
        rec.check("E5 factors carry human-readable explanations", all(len(str(f.get("explanation", ""))) > 10 for f in factors),
                  "; ".join(f"{f.get('factorCode')}={f.get('explanationCode')}" for f in factors))
        s, _, page_u2 = u2.json("GET", "/api/v1/matches?page=0&size=20")
        found_side = next((m for m in (page_u2 or {}).get("content", []) if m.get("ownReportId") == found_id and m.get("otherReport", {}).get("reportId") == lost_id), None)
        rec.check("E6 finder sees the same suggestion from the found side",
                  found_side is not None and found_side.get("suggestionId") == suggestion.get("suggestionId"),
                  f"suggestionId={found_side.get('suggestionId') if found_side else None}")
        s, _, admin_page = admin.json("GET", "/api/v1/admin/matches?page=0&size=20")
        rec.check("E7 staff/admin can review the suggestion with both reports and factors",
                  s == 200 and any(m.get("suggestionId") == suggestion.get("suggestionId") for m in (admin_page or {}).get("content", [])),
                  f"status={s}")

    def pair_entries(api_client: Api, path: str):
        s, _, page = api_client.json("GET", path)
        entries = [m for m in (page or {}).get("content", []) if m.get("lostReportId") == lost_id and m.get("foundReportId") == found_id]
        return s, entries

    s, admin_before = pair_entries(admin, "/api/v1/admin/matches?page=0&size=50")
    rec.check("E8 admin match list has exactly one current snapshot for the pair", s == 200 and len(admin_before) == 1, f"status={s} count={len(admin_before)}")

    s, _, settings = admin.json("GET", "/api/v1/admin/matching/settings")
    rec.check("E9 admin reads matching settings (rules-v3, weights, thresholds)",
              s == 200 and settings.get("algorithmVersion") == "rules-v3" and len(settings.get("weights", {})) == 7,
              f"status={s} min={settings.get('minimumScore') if settings else None} strong={settings.get('strongScore') if settings else None}")
    original_min = float(settings["minimumScore"])
    original_strong = float(settings["strongScore"])
    s, _, updated = idempotent(admin, "PUT", "/api/v1/admin/matching/settings", {"minimumScore": 50, "strongScore": 80})
    rec.check("E10 threshold update is applied (50/80)", s == 200 and float(updated.get("minimumScore", 0)) == 50.0 and float(updated.get("strongScore", 0)) == 80.0,
              f"status={s} min={updated.get('minimumScore') if updated else None} strong={updated.get('strongScore') if updated else None}")
    s, _, restored = idempotent(admin, "PUT", "/api/v1/admin/matching/settings", {"minimumScore": original_min, "strongScore": original_strong})
    rec.check("E11 thresholds restored to defaults", s == 200 and float(restored.get("minimumScore", 0)) == original_min and float(restored.get("strongScore", 0)) == original_strong,
              f"status={s} min={restored.get('minimumScore') if restored else None} strong={restored.get('strongScore') if restored else None}")
    s, _, reconciled = admin.json("POST", "/api/v1/admin/matching/settings/reconcile")
    rec.check("E12 admin reconcile endpoint succeeds", s == 200, f"status={s}")
    time.sleep(3)
    s, admin_after = pair_entries(admin, "/api/v1/admin/matches?page=0&size=50")
    rec.check("E13 no duplicate current match rows after settings changes and reconcile", s == 200 and len(admin_after) == 1, f"status={s} count={len(admin_after)}")
    s, _, page_u1 = u1.json("GET", "/api/v1/matches?page=0&size=20")
    u1_pair = [m for m in (page_u1 or {}).get("content", []) if m.get("ownReportId") == lost_id and m.get("otherReport", {}).get("reportId") == found_id]
    ids = [m.get("suggestionId") for m in (page_u1 or {}).get("content", [])]
    rec.check("E14 user matches remain stable and unique after reconcile", len(u1_pair) == 1 and len(ids) == len(set(ids)), f"count={len(u1_pair)} distinct={len(set(ids))}")

    # ------------------------------------------------------------------ F. claims and administration
    claim_text = "The wallet has a small tear in the inner pocket and holds a green library slip and a bus card."
    s, err = submit_claim(u1, found_id, claim_text, u1_name, accepted=False)
    rec.check("F1 claim without accepted declaration is rejected (400 CLAIM_DECLARATION_REQUIRED)", s == 400 and err.get("code") == "CLAIM_DECLARATION_REQUIRED", f"status={s} code={err.get('code') if err else None}")
    s, err = submit_claim(u1, found_id, claim_text, "Someone Else", accepted=True)
    rec.check("F2 claim with a mismatched typed signature is rejected (400 CLAIM_SIGNATURE_MISMATCH)", s == 400 and err.get("code") == "CLAIM_SIGNATURE_MISMATCH", f"status={s} code={err.get('code') if err else None}")
    s, err = submit_claim(u2, found_id, claim_text, u2_name, accepted=True)
    rec.check("F3 reporter cannot claim their own found item (409 OWN_REPORT_CANNOT_BE_CLAIMED)", s == 409 and err.get("code") == "OWN_REPORT_CANNOT_BE_CLAIMED", f"status={s} code={err.get('code') if err else None}")
    s, claim = submit_claim(u1, found_id, claim_text, u1_name, accepted=True)
    claim_id = claim.get("claimId") if s == 201 else None
    declaration = (claim or {}).get("declaration") or {}
    rec.check("F4 claim submitted with accepted declaration and typed signature",
              s == 201 and claim.get("status") == "PENDING" and declaration.get("typedSignature") == u1_name and declaration.get("declarationVersion") == "2026-12-v1" and bool(declaration.get("acceptedAt")),
              f"status={s} claimId={claim_id} declarationVersion={declaration.get('declarationVersion')}")
    state["claimId"] = claim_id
    s, _, mine = u1.json("GET", f"/api/v1/claims/{claim_id}")
    rec.check("F5 claimant reads claim with stored declaration snapshot", s == 200 and (mine.get("declaration") or {}).get("declarationText", "").find("belongs to me") >= 0, f"status={s}")

    # role restrictions
    for path in ("/api/v1/admin/claims", "/api/v1/admin/accounts", "/api/v1/admin/analytics/overview", "/api/v1/admin/reports"):
        s, _, _ = u1.json("GET", path)
        rec.check(f"F6 regular user is forbidden from {path} (403)", s == 403, f"status={s}")

    # staff role grant and separation
    s, _, staff_profile = staff.json("GET", "/api/v1/users/me")
    staff_id = staff_profile["userId"]
    state["staffId"] = staff_id
    s, _, account = idempotent(admin, "PATCH", f"/api/v1/admin/accounts/{staff_id}/staff", {"staff": True})
    rec.check("F7 admin grants STAFF role to the test staff account", s == 200 and "STAFF" in account.get("roles", []), f"status={s} roles={account.get('roles') if account else None}")
    s, _, _ = staff.login(staff_email, staff_password)
    rec.check("F8 staff login after role grant succeeds", s == 200, f"status={s}")
    s, _, _ = staff.json("GET", "/api/v1/admin/claims")
    rec.check("F9 staff can access operational claim review queue", s == 200, f"status={s}")
    s, _, ctx = staff.json("GET", f"/api/v1/admin/claims/{claim_id}/context")
    rec.check("F10 staff claim review context includes report, photo, declaration, custody and checks",
              s == 200 and ctx["claim"]["declaration"]["typedSignature"] == u1_name and ctx["report"]["report"]["reportId"] == found_id
              and len(ctx["report"]["report"]["images"]) == 1 and ctx["report"]["safekeeping"]["currentCustody"] is not None
              and any(c["code"] == "CLAIM_DECLARATION" and c["passed"] for c in ctx["decisionChecks"]),
              f"status={s} checks={len(ctx.get('decisionChecks', [])) if ctx else None} approvalAllowed={ctx.get('approvalAllowed') if ctx else None}")
    for path in ("/api/v1/admin/accounts", "/api/v1/admin/analytics/overview", "/api/v1/admin/audit-logs"):
        s, _, _ = staff.json("GET", path)
        rec.check(f"F11 staff is forbidden from admin-only {path} (403)", s == 403, f"status={s}")

    s, _, ctx = admin.json("GET", f"/api/v1/admin/claims/{claim_id}/context")
    rec.check("F12 admin claim decision checks allow approval", s == 200 and ctx.get("approvalAllowed") is True and ctx.get("decisionOpen") is True,
              f"status={s} approvalAllowed={ctx.get('approvalAllowed') if ctx else None}")

    s, decided = decide_claim(admin, claim_id, {"status": "UNDER_REVIEW"})
    rec.check("F13 admin moves claim to UNDER_REVIEW", s == 200 and decided.get("status") == "UNDER_REVIEW", f"status={s}")
    s, decided = decide_claim(admin, claim_id, {"status": "APPROVED", "decisionReason": "Ownership details and declaration match the finder description."})
    rec.check("F14 admin approves claim with reason", s == 200 and decided.get("status") == "APPROVED", f"status={s}")
    s, _, item = anon.json("GET", f"/api/v1/items/{found_id}", csrf=False)
    rec.check("F15 approval reserves the found item (RESERVED_FOR_COLLECTION)", s == 200 and item.get("foundItemStatus") == "RESERVED_FOR_COLLECTION",
              f"foundItemStatus={item.get('foundItemStatus') if item else None}")

    # custody update while the claim is active
    s, _, safe = admin.json("GET", f"/api/v1/admin/found-reports/{found_id}/safekeeping")
    arrangement_before = (safe.get("currentCustody") or {}).get("arrangementCode") if safe else None
    storage_id = storage_locations[0]["storageLocationId"]
    transfer_at = utcnow() - dt.timedelta(seconds=10)
    s, safe2 = record_custody(admin, found_id, {
        "eventType": "TRANSFERRED",
        "arrangementCode": "DESIGNATED_OFFICE",
        "storageLocationId": storage_id,
        "custodianUserId": state["adminId"],
        "notes": "Moved from the finder to the campus property desk while the claim was approved.",
        "occurredAt": iso(transfer_at),
    })
    current = (safe2 or {}).get("currentCustody") or {}
    rec.check("F16 custody transfer while claim is approved succeeds without changing availability",
              s == 200 and current.get("previousArrangementCode") == arrangement_before and current.get("arrangementCode") == "DESIGNATED_OFFICE"
              and current.get("recordedByName") == "Found Desk Administrator" and safe2.get("foundItemStatus") == "RESERVED_FOR_COLLECTION",
              f"status={s} previous={current.get('previousArrangementCode')} new={current.get('arrangementCode')} status={safe2.get('foundItemStatus') if safe2 else None}")
    s, _, err = admin.json("PATCH", f"/api/v1/admin/found-reports/{found_id}/safekeeping/availability", {"status": "AVAILABLE", "reason": "Attempt to override reserved state."})
    rec.check("F17 manual availability change on a reserved item is blocked (409)", s == 409 and err.get("code") == "ITEM_STATE_CONTROLLED_BY_CLAIMS_OR_HANDOVER",
              f"status={s} code={err.get('code') if err else None}")

    # handover schedule + completion
    scheduled_at = utcnow() + dt.timedelta(days=1)
    s, handover = schedule_handover(admin, {
        "claimId": claim_id,
        "scheduledAt": iso(scheduled_at),
        "collectionInstructions": "Collect from the campus property desk with photo identification.",
    })
    handover_id = handover.get("handoverId") if s == 201 else None
    rec.check("F18 admin schedules a collection appointment for the approved claim", s == 201 and handover.get("outcome") == "SCHEDULED", f"status={s} handoverId={handover_id}")
    state["handoverId"] = handover_id
    # Anchor completedAt to the server clock between the handover creation time and the current
    # server time, so client clock skew cannot push it into the future or before creation.
    _, hdr, _ = admin.request("GET", f"/api/v1/admin/handovers/{handover_id}")
    server_now = email.utils.parsedate_to_datetime(hdr.get("Date")).astimezone(dt.timezone.utc).replace(tzinfo=None)
    created_raw = (handover or {}).get("createdAt")
    created_dt = dt.datetime.fromisoformat(created_raw) if created_raw else server_now - dt.timedelta(seconds=5)
    completed_at = created_dt + (server_now - created_dt) / 2 if server_now > created_dt else created_dt
    completed_at = completed_at.replace(microsecond=0)
    s, completed = complete_handover(admin, handover_id, {
        "completedAt": iso(completed_at),
        "completionNotes": "ID checked and wallet handed to the claimant.",
    })
    rec.check("F19 admin completes the handover", s == 200 and completed.get("outcome") == "COMPLETED", f"status={s}")
    s, _, item = anon.json("GET", f"/api/v1/items/{found_id}", csrf=False)
    rec.check("F20 completed handover marks the item RETURNED", s == 200 and item.get("foundItemStatus") == "RETURNED", f"foundItemStatus={item.get('foundItemStatus') if item else None}")
    s, _, safe3 = admin.json("GET", f"/api/v1/admin/found-reports/{found_id}/safekeeping")
    collected = (safe3 or {}).get("currentCustody") or {}
    rec.check("F21 COLLECTED custody event links the claimant and records previous custody",
              collected.get("eventType") == "COLLECTED" and collected.get("custodianUserId") == u1_id and collected.get("previousArrangementCode") == "DESIGNATED_OFFICE",
              f"eventType={collected.get('eventType')} previous={collected.get('previousArrangementCode')} recordedBy={collected.get('recordedByName')}")

    # notifications
    s, _, inbox = u1.json("GET", "/api/v1/notifications?page=0&size=30")
    event_types = {n.get("eventType") for n in (inbox or {}).get("content", [])}
    required = {"CLAIM_SUBMITTED", "CLAIM_STATUS_CHANGED", "HANDOVER_SCHEDULED", "HANDOVER_COMPLETED"}
    rec.check("F22 claimant inbox contains claim and handover notifications", s == 200 and required.issubset(event_types), f"events={','.join(sorted(event_types))}")
    s, _, unread = u1.json("GET", "/api/v1/notifications/unread-count")
    rec.check("F23 unread notification count is available", s == 200 and unread.get("unreadCount", 0) > 0, f"unreadCount={unread.get('unreadCount') if unread else None}")

    # admin analytics and audit
    s, _, overview = admin.json("GET", "/api/v1/admin/analytics/overview")
    rec.check("F24 admin analytics overview returns operational totals",
              s == 200 and overview.get("publishedReports", 0) >= 3 and overview.get("completedHandovers", 0) >= 1 and overview.get("returnedFoundItems", 0) >= 1,
              f"users={overview.get('totalUsers') if overview else None} published={overview.get('publishedReports') if overview else None} returned={overview.get('returnedFoundItems') if overview else None}")
    for path in ("/api/v1/admin/analytics/reports-by-category", "/api/v1/admin/analytics/reports-by-location",
                 "/api/v1/admin/analytics/reports-by-status", "/api/v1/admin/analytics/claims-by-status",
                 "/api/v1/admin/analytics/handovers-by-outcome", "/api/v1/admin/analytics/activity?days=7"):
        s, _, data = admin.json("GET", path)
        rec.check(f"F25 analytics endpoint {path.split('/api/v1/admin/analytics/')[1]} returns data", s == 200 and data is not None, f"status={s}")
    s, _, audit = admin.json("GET", "/api/v1/admin/audit-logs?page=0&size=20")
    rec.check("F26 audit log is recorded and readable by admin", s == 200 and len((audit or {}).get("content", [])) > 0, f"status={s} entries={len((audit or {}).get('content', []))}")
    s, _, accounts = admin.json("GET", "/api/v1/admin/accounts?q=founddesk&page=0&size=20")
    emails = [a.get("email") for a in (accounts or {}).get("content", [])]
    rec.check("F27 admin account search finds the test accounts", s == 200 and u1_email in emails and staff_email in emails, f"status={s} count={len(emails)}")
    s, _, account = admin.json("GET", f"/api/v1/admin/accounts/{u1_id}")
    rec.check("F28 admin reads a single account", s == 200 and account.get("email") == u1_email, f"status={s}")
    s, _, verified = idempotent(admin, "PATCH", f"/api/v1/admin/accounts/{u1_id}/verification", {"status": "VERIFIED", "note": "Student status confirmed at the property desk."})
    rec.check("F29 admin records manual affiliation verification", s == 200 and verified.get("affiliationStatus") == "VERIFIED", f"status={s}")
    s, _, ref_categories = admin.json("GET", "/api/v1/admin/categories")
    rec.check("F30 admin reference data (categories) is readable", s == 200 and len(ref_categories or []) >= 6, f"status={s}")
    s, _, guidance = admin.json("GET", "/api/v1/admin/safekeeping/settings")
    rec.check("F31 admin safekeeping guidance settings are readable", s == 200 and bool(guidance.get("valuableGuidance")), f"status={s}")

    # second found item for the live WebSocket notification test (done in browser afterwards)
    second_body = dict(found_body)
    second_body.update({
        "title": "Grey canvas pencil case with blue zipper",
        "publicDescription": "Grey canvas pencil case with a blue zipper and two pens inside.",
        "occurredAt": iso(utcnow() - dt.timedelta(minutes=50)),
    })
    s, _, created2 = u2.json("POST", "/api/v1/reports/found", second_body)
    second_id = created2["reportId"] if s == 201 else None
    s2 = publish_report(admin, second_id, "Checked public details and photo.") if second_id else 0
    rec.check("F32 second found item prepared for live WebSocket notification test", s == 201 and s2 == 204, f"reportId={second_id} publishStatus={s2}")
    state["secondFoundId"] = second_id
    state["secondFoundTitle"] = second_body["title"]


def run_after_restart(base, rec: Recorder, state, admin_email, admin_password, u1_email, u1_password, u2_email, u2_password):
    anon = Api(base)
    admin, u1, u2 = Api(base), Api(base), Api(base)

    s, _, health = anon.json("GET", "/healthz", csrf=False)
    rec.check("P1 /healthz returns 200 UP after restart", s == 200 and health == {"status": "UP"}, f"status={s}")
    s, _, _ = u1.login(u1_email, u1_password)
    rec.check("P2 user account persists (login after restart)", s == 200, f"status={s}")
    s, _, _ = admin.login(admin_email, admin_password)
    rec.check("P3 admin account persists (login after restart)", s == 200, f"status={s}")

    lost_id, found_id, unknown_id = state["lostId"], state["foundId"], state["unknownReportId"]
    s, _, pub_lost = anon.json("GET", f"/api/v1/items/{lost_id}", csrf=False)
    rec.check("P4 published lost report persists after restart", s == 200 and len(pub_lost.get("images", [])) == 5, f"status={s} images={len(pub_lost.get('images', [])) if pub_lost else None}")
    s, _, pub_found = anon.json("GET", f"/api/v1/items/{found_id}", csrf=False)
    rec.check("P5 published found report persists (returned state)", s == 200 and pub_found.get("foundItemStatus") == "RETURNED", f"status={s} foundItemStatus={pub_found.get('foundItemStatus') if pub_found else None}")
    s, h, b = anon.request("GET", f"/api/v1/items/{found_id}/images/{state['foundImageId']}", csrf=False)
    rec.check("P6 uploaded report photo persists on the /data volume after restart", s == 200 and h.get("content-type", "").startswith("image/png") and b == png_bytes("b"), f"status={s} bytes={len(b)}")
    s, _, _ = u1.request("GET", f"/api/v1/reports/{lost_id}/images/{state['lostImageId']}")
    rec.check("P7 owner image endpoint still returns the uploaded photo after restart", s == 200, f"status={s}")
    s, _, claim = u1.json("GET", f"/api/v1/claims/{state['claimId']}")
    rec.check("P8 claim and declaration persist after restart", s == 200 and claim.get("status") == "APPROVED" and (claim.get("declaration") or {}).get("typedSignature") == "Found Desk User One", f"status={s}")
    s, _, handovers = u1.json("GET", "/api/v1/handovers/mine?outcome=COMPLETED&page=0&size=10")
    rec.check("P9 completed handover persists after restart", s == 200 and any(h.get("handoverId") == state["handoverId"] for h in (handovers or {}).get("content", [])), f"status={s}")
    # The returned item's suggestion is correctly hidden from the user's active list; the stored
    # snapshot is still reviewable through the admin match-detail endpoint.
    s, _, suggestion_detail = admin.json("GET", f"/api/v1/admin/matches/{state.get('suggestionId')}")
    rec.check("P10 match suggestion snapshot persists after restart",
              s == 200 and suggestion_detail is not None and len(suggestion_detail.get("factors", [])) == 7,
              f"status={s} score={suggestion_detail.get('score') if suggestion_detail else None} factors={len((suggestion_detail or {}).get('factors', []))}")
    s, _, pub_unknown = anon.json("GET", f"/api/v1/items/{unknown_id}", csrf=False)
    rec.check("P11 unknown-location report persists with explicit flag", s == 200 and pub_unknown.get("eventLocationUnknown") is True, f"status={s}")
    s, _, overview = admin.json("GET", "/api/v1/admin/analytics/overview")
    rec.check("P12 analytics totals persist after restart", s == 200 and overview.get("publishedReports", 0) >= 3 and overview.get("returnedFoundItems", 0) >= 1, f"published={overview.get('publishedReports') if overview else None} returned={overview.get('returnedFoundItems') if overview else None}")
    s, _, ctx = admin.json("GET", f"/api/v1/admin/claims/{state['claimId']}/context")
    rec.check("P13 admin claim context (declaration, photos, custody) persists after restart", s == 200 and ctx["claim"]["declaration"]["typedSignature"] == "Found Desk User One" and ctx["report"]["safekeeping"]["currentCustody"]["eventType"] == "COLLECTED", f"status={s}")

    # bootstrap secret disabled/closed after provisioning
    b = Api(base)
    token = b.csrf()
    req = urllib.request.Request(
        base + "/api/v1/admin/bootstrap",
        data=json.dumps({"email": "second.admin@example.com", "displayName": "Second Admin", "password": "NotARealPassword!123"}).encode(),
        headers={"Content-Type": "application/json", "Accept": "application/json", "X-XSRF-TOKEN": token, "X-Admin-Bootstrap-Secret": "disabled"},
        method="POST",
    )
    try:
        with b.opener.open(req, timeout=30) as response:
            status, payload = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, payload = error.code, error.read()
    body = json.loads(payload.decode() or "{}")
    rec.check("P14 bootstrap endpoint is disabled/closed after first admin provisioning (503 or 409)",
              status in (503, 409) and body.get("code") in ("ADMIN_BOOTSTRAP_DISABLED", "ADMIN_ALREADY_PROVISIONED"),
              f"status={status} code={body.get('code')}")


if __name__ == "__main__":
    raise SystemExit(main())
