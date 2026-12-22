"""Live end-to-end verification through the website (Vite proxy on :5173)."""
import io
import json
import math
import os
import re
import sys
import time
import traceback
from datetime import datetime, timedelta, timezone

import requests
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter

BASE = "http://127.0.0.1:5173"
API = BASE + "/api/v1"
OUT = os.path.dirname(os.path.abspath(__file__))
ADMIN_EMAIL = "demo.admin@demo.lostfound.test"
ADMIN_PASSWORD = "DemoPass!2026"
USER_PASSWORD = "E2ePass!2026x"
STAMP = datetime.now().strftime("%H%M%S")

RESULTS = []
REPORT = {"scenarios": [], "artifacts": {}}


def check(name, condition, detail=""):
    status = "PASS" if condition else "FAIL"
    RESULTS.append({"name": name, "status": status, "detail": str(detail)})
    line = f"[{status}] {name}" + (f" :: {detail}" if detail != "" else "")
    print(line)
    return condition


def iso(dt):
    return dt.strftime("%Y-%m-%dT%H:%M:%S")


def utcnow():
    return datetime.now(timezone.utc).replace(tzinfo=None)


class Client:
    def __init__(self, label):
        self.label = label
        self.s = requests.Session()
        self.s.headers.update({"Accept": "application/json"})
        self.csrf = None
        self.refresh_csrf()

    def refresh_csrf(self):
        r = self.s.get(API + "/auth/csrf", timeout=20)
        if r.status_code != 204:
            raise RuntimeError(f"csrf status {r.status_code}: {r.text}")
        self.csrf = self.s.cookies.get("XSRF-TOKEN")
        if not self.csrf:
            for c in self.s.cookies:
                if "csrf" in c.name.lower() or "xsrf" in c.name.lower():
                    self.csrf = c.value
        if not self.csrf:
            raise RuntimeError("no csrf cookie: " + str(self.s.cookies.get_dict()))
        self.s.headers["X-XSRF-TOKEN"] = self.csrf

    def _h(self, extra=None):
        h = {"X-XSRF-TOKEN": self.csrf} if self.csrf else {}
        if extra:
            h.update(extra)
        return h

    def request(self, method, path, json_body=None, files=None, data=None, expected=None):
        url = API + path
        if method.upper() not in ("GET", "HEAD", "OPTIONS"):
            # The server rotates XSRF-TOKEN after each authenticated response,
            # so read the current cookie for every unsafe request like the SPA does.
            current = self.s.cookies.get("XSRF-TOKEN")
            if current:
                self.csrf = current
        r = self.s.request(method, url, json=json_body, files=files, data=data,
                           headers=self._h(), timeout=60)
        if expected is not None:
            allowed = expected if isinstance(expected, (list, tuple, set)) else [expected]
            if r.status_code not in allowed:
                raise RuntimeError(f"{method} {path} -> {r.status_code} (wanted {allowed}): {r.text[:1200]}")
        return r

    def get(self, path, expected=200):
        return self.request("GET", path, expected=expected)

    def post(self, path, body=None, expected=200):
        return self.request("POST", path, json_body=body, expected=expected)

    def patch(self, path, body=None, expected=200):
        return self.request("PATCH", path, json_body=body, expected=expected)

    def put(self, path, body=None, expected=200):
        return self.request("PUT", path, json_body=body, expected=expected)

    def upload(self, path, file_path, alt="Photo of the item"):
        with open(file_path, "rb") as fh:
            files = {"file": (os.path.basename(file_path), fh, "image/png")}
            data = {"altText": alt}
            return self.request("POST", path, files=files, data=data, expected=201)

    def list_items(self, path):
        r = self.get(path)
        return r.json()

    def login(self, email, password):
        self.refresh_csrf()
        r = self.post("/auth/login", {"email": email, "password": password}, expected=200)
        self.refresh_csrf()
        self.user = r.json()
        return self.user

    def register(self, email, display_name, password, affiliation="STUDENT"):
        self.refresh_csrf()
        r = self.post("/auth/register", {
            "email": email, "displayName": display_name, "password": password,
            "affiliationType": affiliation,
        }, expected=201)
        return r.json()


# ---------------------------------------------------------------------------
# Image generation
# ---------------------------------------------------------------------------

def rounded(draw, box, radius, **kw):
    draw.rounded_rectangle(box, radius=radius, **kw)


def make_watch(path, bg=(228, 224, 214), rotate=0.0, brightness=1.0, scale=1.0):
    W, H = 480, 360
    base = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(base)
    # faint desk texture stripes / noise blocks
    for x in range(0, W, 48):
        d.rectangle([x, 0, x + 23, H], fill=tuple(max(0, c - 6) for c in bg))
    layer = Image.new("RGBA", (W * 2, H * 2), (0, 0, 0, 0))
    dl = ImageDraw.Draw(layer)
    cx, cy = W, H
    # leather strap
    rounded(dl, [cx - 44, cy - 210, cx + 44, cy + 210], 22, fill=(24, 23, 25, 255))
    for y in range(int(cy - 190), int(cy + 200), 26):
        dl.line([cx - 34, y, cx - 22, y], fill=(92, 86, 78, 255), width=3)
    # buckles / holes
    for y in (cy + 150, cy + 178):
        dl.ellipse([cx - 8, y - 8, cx + 8, y + 8], fill=(40, 36, 32, 255))
    dl.rectangle([cx - 46, cy + 120, cx + 46, cy + 134], fill=(176, 180, 186, 255))
    # case + bezel
    dl.ellipse([cx - 112, cy - 112, cx + 112, cy + 112], fill=(196, 200, 206, 255),
               outline=(120, 124, 130, 255), width=6)
    dl.ellipse([cx - 92, cy - 92, cx + 92, cy + 92], fill=(70, 74, 80, 255))
    dl.ellipse([cx - 82, cy - 82, cx + 82, cy + 82], fill=(238, 236, 228, 255))
    # ticks
    for i in range(12):
        ang = math.radians(i * 30)
        r1, r2 = 62, 75
        dl.line([cx + r1 * math.sin(ang), cy - r1 * math.cos(ang),
                 cx + r2 * math.sin(ang), cy - r2 * math.cos(ang)],
                fill=(35, 35, 38, 255), width=4)
    # hands
    dl.line([cx, cy, cx + 38, cy - 14], fill=(20, 20, 22, 255), width=6)
    dl.line([cx, cy, cx - 10, cy - 56], fill=(20, 20, 22, 255), width=5)
    dl.ellipse([cx - 7, cy - 7, cx + 7, cy + 7], fill=(180, 40, 40, 255))
    # crown
    rounded(dl, [cx + 108, cy - 18, cx + 130, cy + 18], 5, fill=(170, 174, 180, 255))
    layer = layer.resize((W, H), Image.LANCZOS)
    if rotate:
        layer = layer.rotate(rotate, resample=Image.BICUBIC, center=(W / 2, H / 2))
    if scale != 1.0:
        box = layer.getbbox()
        if box:
            crop = layer.crop(box)
            nw, nh = int(crop.width * scale), int(crop.height * scale)
            crop = crop.resize((nw, nh), Image.LANCZOS)
            new = Image.new("RGBA", layer.size, (0, 0, 0, 0))
            new.paste(crop, ((W - nw) // 2, (H - nh) // 2), crop)
            layer = new
    base = Image.alpha_composite(base.convert("RGBA"), layer).convert("RGB")
    if brightness != 1.0:
        base = ImageEnhance.Brightness(base).enhance(brightness)
    base.save(path, "PNG")
    return path


def make_phone(path, bg=(222, 226, 232), rotate=0.0, brightness=1.0, body=(28, 55, 96)):
    W, H = 480, 360
    base = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(base)
    for i in range(0, 6):
        d.line([i * 90, 0, i * 90 + 60, H], fill=tuple(max(0, c - 10) for c in bg), width=12)
    layer = Image.new("RGBA", (W * 2, H * 2), (0, 0, 0, 0))
    dl = ImageDraw.Draw(layer)
    cx, cy = W, H
    # body
    rounded(dl, [cx - 96, cy - 176, cx + 96, cy + 176], 26, fill=body + (255,),
            outline=(12, 20, 34, 255), width=5)
    # screen
    rounded(dl, [cx - 82, cy - 158, cx + 82, cy + 158], 16, fill=(63, 111, 158, 255))
    # top speaker notch
    rounded(dl, [cx - 30, cy - 150, cx + 30, cy - 136], 5, fill=(18, 24, 34, 255))
    # app tiles
    for row in range(3):
        for col in range(3):
            x0 = cx - 64 + col * 46
            y0 = cy - 102 + row * 52
            rounded(dl, [x0, y0, x0 + 34, y0 + 36], 7,
                    fill=[(242, 179, 66), (92, 170, 226), (238, 112, 98)][(row + col) % 3] + (255,))
    # crack in bottom corner
    pts = [(cx + 40, cy + 158), (cx + 28, cy + 122), (cx + 46, cy + 100),
           (cx + 22, cy + 74), (cx + 36, cy + 52)]
    dl.line(pts, fill=(240, 247, 255, 255), width=4)
    dl.line([(cx + 28, cy + 122), (cx + 4, cy + 112)], fill=(240, 247, 255, 255), width=3)
    dl.line([(cx + 46, cy + 100), (cx + 68, cy + 92)], fill=(240, 247, 255, 255), width=3)
    layer = layer.resize((W, H), Image.LANCZOS)
    if rotate:
        layer = layer.rotate(rotate, resample=Image.BICUBIC, center=(W / 2, H / 2))
    base = Image.alpha_composite(base.convert("RGBA"), layer).convert("RGB")
    if brightness != 1.0:
        base = ImageEnhance.Brightness(base).enhance(brightness)
    base.save(path, "PNG")
    return path


def make_mouse(path):
    W, H = 480, 360
    base = Image.new("RGB", (W, H), (206, 213, 218))
    d = ImageDraw.Draw(base)
    d.rectangle([0, 280, W, H], fill=(160, 170, 178))
    d.rounded_rectangle([150, 70, 330, 300], 85, fill=(120, 126, 132), outline=(62, 66, 70), width=6)
    d.line([240, 72, 240, 160], fill=(62, 66, 70), width=5)
    d.rounded_rectangle([222, 96, 258, 140], 9, fill=(190, 44, 44))
    d.arc([170, 160, 310, 290], 200, 340, fill=(80, 86, 92), width=4)
    base.save(path, "PNG")
    return path


def make_lamp(path):
    W, H = 480, 360
    base = Image.new("RGB", (W, H), (232, 224, 208))
    d = ImageDraw.Draw(base)
    d.rectangle([0, 300, W, H], fill=(184, 160, 128))
    d.polygon([(160, 60), (320, 60), (370, 190), (110, 190)], fill=(240, 196, 62), outline=(170, 128, 24))
    d.line([240, 190, 240, 300], fill=(90, 94, 100), width=12)
    d.ellipse([170, 288, 310, 318], fill=(72, 76, 82))
    light = Image.new("RGB", (W, H), (255, 240, 170))
    mask = Image.new("L", (W, H), 0)
    md = ImageDraw.Draw(mask)
    md.polygon([(120, 190), (360, 190), (430, 320), (50, 320)], fill=70)
    base = Image.composite(light, base, mask.point(lambda p: p))
    base.save(path, "PNG")
    return path


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def make_report(client, kind, payload, publish_admin=None, photo=None, publish=True):
    endpoint = "/reports/lost" if kind == "LOST" else "/reports/found"
    r = client.post(endpoint, payload, expected=201)
    report = r.json()
    rid = report["reportId"]
    if photo:
        up = client.upload(f"/reports/{rid}/images", photo)
        report["uploadedImage"] = up.json()
    if publish and publish_admin is not None:
        publish_admin.patch(f"/admin/reports/{rid}/moderation", {"status": "PUBLISHED"}, expected=204)
        report["publicationStatus"] = "PUBLISHED"
    return report


def lost_payload(title, desc, category_id, location_id, location_desc, occurred_at, private=None):
    return {
        "title": title,
        "publicDescription": desc,
        "categoryId": category_id,
        "eventLocationId": location_id,
        "eventLocationDescription": location_desc,
        "occurredAt": iso(occurred_at),
        "privateIdentifiers": private or "Kept for verification in the private notes.",
    }


def found_payload(title, desc, category_id, location_id, location_desc, occurred_at, private=None):
    return {
        "title": title,
        "publicDescription": desc,
        "categoryId": category_id,
        "eventLocationId": location_id,
        "eventLocationDescription": location_desc,
        "occurredAt": iso(occurred_at),
        "storageArrangementCode": "FINDER_HELD",
        "privateIdentifiers": private or "Held by the finder for safekeeping.",
        "valuable": False,
    }


def find_pair(items, own_id, other_id):
    out = []
    for m in items:
        other = m.get("otherReport") or {}
        if m.get("ownReportId") == own_id and other.get("reportId") == other_id:
            out.append(m)
    return out


def wait_for(fetch, ready, timeout=5.0, interval=0.2):
    deadline = time.time() + timeout
    value = fetch()
    while not ready(value) and time.time() < deadline:
        time.sleep(interval)
        value = fetch()
    return value


def all_matches(client):
    return client.list_items("/matches?page=0&size=50")["content"]


def wait_for_pair(client, own_id, other_id, timeout=6.0):
    # Matching is recomputed asynchronously after the publishing transaction commits,
    # so poll briefly for this specific pair, like a user refreshing the matches page.
    def fetch():
        return find_pair(client.list_items("/matches?page=0&size=50")["content"], own_id, other_id)
    return wait_for(fetch, lambda rows: len(rows) > 0, timeout=timeout)


def admin_suggestion_pair(m):
    # Admin summaries carry flat lostReportId / foundReportId fields.
    return m.get("lostReportId"), m.get("foundReportId")


def admin_find_suggestion(admin, lost_id, found_id, review_status=None):
    def fetch():
        out = []
        query = "/admin/matches?page=0&size=50"
        if review_status:
            query += f"&reviewStatus={review_status}"
        page = admin.list_items(query)
        pages = page.get("totalPages", 1)
        items = list(page["content"])
        for p in range(1, pages):
            items += admin.list_items(query + f"&page={p}")["content"]
        for m in items:
            if admin_suggestion_pair(m) == (lost_id, found_id):
                out.append(m)
        return out
    return wait_for(fetch, lambda rows: len(rows) > 0, timeout=6.0)


def admin_find_all_suggestions_for_report(admin, report_id):
    def fetch():
        out = []
        page = admin.list_items("/admin/matches?page=0&size=50")
        pages = page.get("totalPages", 1)
        items = list(page["content"])
        for p in range(1, pages):
            items += admin.list_items(f"/admin/matches?page={p}&size=50")["content"]
        for m in items:
            if m.get("lostReportId") == report_id or m.get("foundReportId") == report_id:
                out.append(m)
        return out
    return wait_for(fetch, lambda rows: len(rows) > 0, timeout=4.0)


def notifications_all(client):
    items = []
    page = client.list_items("/notifications?page=0&size=50")
    pages = page.get("totalPages", 1)
    items += page["content"]
    for p in range(1, pages):
        items += client.list_items(f"/notifications?page={p}&size=50")["content"]
    return items


def factor_map(match):
    return {f["factorCode"]: f for f in match.get("factors", [])}


def fmt_match(m):
    return {
        "suggestionId": m.get("suggestionId"),
        "ownReportId": m.get("ownReportId"),
        "otherReportId": (m.get("otherReport") or {}).get("reportId"),
        "otherTitle": (m.get("otherReport") or {}).get("title"),
        "score": m.get("score"),
        "strength": m.get("strength"),
        "reviewStatus": m.get("reviewStatus"),
        "factors": {f["factorCode"]: {"points": f["contributionPoints"], "code": f["explanationCode"],
                                       "text": f["explanation"]} for f in m.get("factors", [])},
    }


def run():
    # ---- artifacts -------------------------------------------------------
    img_dir = os.path.join(OUT, "images")
    os.makedirs(img_dir, exist_ok=True)
    watch_a = make_watch(os.path.join(img_dir, "watch_a.png"))
    watch_b = make_watch(os.path.join(img_dir, "watch_b_angle_light.png"),
                         bg=(201, 166, 118), rotate=13, brightness=0.86, scale=0.9)
    phone_a = make_phone(os.path.join(img_dir, "phone_a.png"))
    phone_b = make_phone(os.path.join(img_dir, "phone_b_angle_light.png"),
                         bg=(178, 186, 170), rotate=-11, brightness=1.18, body=(36, 68, 112))
    mouse = make_mouse(os.path.join(img_dir, "mouse.png"))
    lamp = make_lamp(os.path.join(img_dir, "lamp.png"))

    # ---- clients ---------------------------------------------------------
    admin = Client("admin")
    admin.login(ADMIN_EMAIL, ADMIN_PASSWORD)
    check("admin login through site proxy", admin.user.get("email") == ADMIN_EMAIL, admin.user.get("email"))

    lost_email = f"e2e.lost.{STAMP}@demo.lostfound.test"
    found_email = f"e2e.found.{STAMP}@demo.lostfound.test"
    lost = Client("lost")
    found = Client("found")
    reg1 = lost.register(lost_email, "E2E Lost Owner", USER_PASSWORD)
    reg2 = found.register(found_email, "E2E Finder", USER_PASSWORD)
    lost.login(lost_email, USER_PASSWORD)
    found.login(found_email, USER_PASSWORD)
    check("two test accounts registered and logged in",
          lost.user.get("email") == lost_email and found.user.get("email") == found_email,
          f"lost={lost.user.get('userId')} found={found.user.get('userId')}")

    now = utcnow()
    REPORT["artifacts"].update({
        "images": {"watch_a": watch_a, "watch_b": watch_b, "phone_a": phone_a,
                   "phone_b": phone_b, "mouse": mouse, "lamp": lamp},
        "users": {"lost": lost_email, "found": found_email, "lostId": lost.user.get("userId"),
                  "foundId": found.user.get("userId")},
    })

    # =====================================================================
    # Scenario 1: identical photo, lost first, then found -> saved match
    # =====================================================================
    print("\n=== Scenario 1: identical photo (Lost published first, then Found) ===")
    L1 = make_report(lost, "LOST", lost_payload(
        "Black analog wristwatch",
        "Black wristwatch with a silver frame and a black leather strap. The dial has white numbers and the crown is on the right.",
        1, 1, "Near the main entrance of the Main Library.", now - timedelta(hours=3),
        "Inside the strap: initials A.K."), publish_admin=admin, photo=watch_a)
    check("L1 uploaded photo and was published by admin",
          L1.get("uploadedImage", {}).get("imageId") is not None, f"reportId={L1['reportId']}")
    saved_before = [m for m in all_matches(lost) if m.get("ownReportId") == L1["reportId"]]
    check("no match exists before the counterpart report is published",
          len(saved_before) == 0, f"premature={[(m['suggestionId'], m['otherReport']['reportId'], m['score']) for m in saved_before]}")

    F1 = make_report(found, "FOUND", found_payload(
        "Black analog wristwatch",
        "Black wristwatch with a silver-colored case and a dark leather strap. White numbers on the dial.",
        1, 1, "Study table on the second floor of the Main Library.", now - timedelta(hours=2, minutes=30)),
        publish_admin=admin, photo=watch_a)

    lost_matches = wait_for_pair(lost, L1["reportId"], F1["reportId"])
    s1_list = find_pair(lost_matches, L1["reportId"], F1["reportId"])
    check("saved match visible to lost reporter for L1<->F1", len(s1_list) == 1,
          [fmt_match(m) for m in s1_list])
    s1 = s1_list[0] if s1_list else None
    if s1:
        fm = factor_map(s1)
        check("identical-photo match score stays strong with the duplicate cap (>=75)", float(s1["score"]) >= 75, s1["score"])
        check("identical-photo match strength is STRONG", s1.get("strength") == "STRONG", s1.get("strength"))
        check("duplicate uploaded photo is capped at 15 of 30 image points",
              abs(float(fm["IMAGE"]["contributionPoints"]) - 15.0) < 0.01
              and fm["IMAGE"]["explanationCode"] == "IMAGE_DUPLICATE_UPLOAD",
              f"points={fm['IMAGE']['contributionPoints']} code={fm['IMAGE']['explanationCode']} text={fm['IMAGE']['explanation']}")
        check("duplicate-upload explanation tells both reporters the same file was used",
              "same image file" in (fm["IMAGE"].get("explanation") or "").lower(),
              fm["IMAGE"].get("explanation"))
        check("all seven factors persisted with explanations",
              len(s1["factors"]) == 7 and all(f.get("explanation") for f in s1["factors"]),
              [f["factorCode"] for f in s1["factors"]])
        s1_owner_view = lost.get(f"/matches/{s1['suggestionId']}").json()
        check("match detail endpoint returns the same saved match",
              s1_owner_view.get("suggestionId") == s1["suggestionId"], s1_owner_view.get("score"))
    found_matches = wait_for_pair(found, F1["reportId"], L1["reportId"])
    s1_found_list = find_pair(found_matches, F1["reportId"], L1["reportId"])
    check("saved match visible to finder for F1<->L1 (mirrored)", len(s1_found_list) == 1,
          [m.get("suggestionId") for m in s1_found_list])
    score_found_view = s1_found_list[0].get("score") if s1_found_list else None
    check("both reporters see the same symmetric score",
          s1 is not None and score_found_view is not None and abs(float(s1["score"]) - float(score_found_view)) < 0.011,
          f"lost={s1 and s1['score']} found={score_found_view}")
    REPORT["scenarios"].append({"name": "S1 identical photo, lost first",
                                "lost": fmt_match(s1) if s1 else None,
                                "found_view_score": score_found_view,
                                "L1": L1["reportId"], "F1": F1["reportId"]})

    # notifications for S1
    if s1:
        lost_notes = notifications_all(lost)
        found_notes = notifications_all(found)
        s1_lost_notes = [n for n in lost_notes if n.get("suggestionId") == s1["suggestionId"]
                         and n.get("eventType") == "MATCH_SUGGESTED"]
        s1_found_notes = [n for n in found_notes if n.get("suggestionId") == s1["suggestionId"]
                          and n.get("eventType") == "MATCH_SUGGESTED"]
        check("lost reporter receives exactly one match-suggested notification",
              len(s1_lost_notes) == 1, [(n["notificationId"], n["title"], n["body"]) for n in s1_lost_notes])
        check("finder receives exactly one match-suggested notification",
              len(s1_found_notes) == 1, [(n["notificationId"], n["title"], n["body"]) for n in s1_found_notes])
        if s1_lost_notes:
            n = s1_lost_notes[0]
            check("match notification links to the suggestion and report",
                  n.get("suggestionId") == s1["suggestionId"] and n.get("reportId") in (L1["reportId"], None),
                  {k: n.get(k) for k in ("notificationId", "eventType", "title", "body", "reportId", "suggestionId")})
            detail = lost.get(f"/notifications/{n['notificationId']}").json()
            check("notification detail endpoint returns the same wording",
                  detail.get("body") == n.get("body"), detail.get("title"))
        # admin overview
        admin_s1 = admin_find_suggestion(admin, L1["reportId"], F1["reportId"])
        check("admin sees exactly one saved suggestion for L1<->F1", len(admin_s1) == 1,
              [(m.get("suggestionId"), m.get("algorithmVersion"), m.get("score"), m.get("reviewStatus")) for m in admin_s1])
        if admin_s1:
            ad = admin.get(f"/admin/matches/{admin_s1[0]['suggestionId']}").json()
            check("admin match details use algorithm rules-v3",
                  ad.get("algorithmVersion") == "rules-v3"
                  and ad.get("lostReport", {}).get("reportId") == L1["reportId"]
                  and ad.get("foundReport", {}).get("reportId") == F1["reportId"],
                  {"version": ad.get("algorithmVersion"), "score": ad.get("score"),
                   "code": factor_map(ad)["IMAGE"]["explanationCode"]})

    # =====================================================================
    # Scenario 2: reverse direction Found -> Lost with angle/lighting photo
    # =====================================================================
    print("\n=== Scenario 2: Found published first, then Lost; angle/lighting variation + synonyms ===")
    F2 = make_report(found, "FOUND", found_payload(
        "Silver smartphone",
        "Smartphone with a dark blue case. The screen has a small crack in the bottom corner.",
        1, 2, "Row 3 in Teaching Building A.", now - timedelta(hours=5)),
        publish_admin=admin, photo=phone_a)
    before_l2 = admin_find_all_suggestions_for_report(admin, F2["reportId"])
    check("found-first report is matched against existing lost reports before the counterpart arrives",
          len(before_l2) >= 1 and all(m.get("foundReportId") == F2["reportId"] for m in before_l2),
          [(m.get("suggestionId"), m.get("lostReportId"), m.get("score"), m.get("strength")) for m in before_l2])
    REPORT["scenarios"].append({"name": "S2 pre-existing matches for found-first report F2",
                                "beforeL2": [(m.get("suggestionId"), m.get("lostReportId"), m.get("score"),
                                              m.get("strength")) for m in before_l2]})

    L2 = make_report(lost, "LOST", lost_payload(
        "Mobile phone",
        "Dark blue cell phone with a cracked screen corner and a blue protective case.",
        1, 2, "Lecture hall in Teaching Building A.", now - timedelta(hours=4, minutes=30)),
        publish_admin=admin, photo=phone_b)
    s2_list = wait_for_pair(lost, L2["reportId"], F2["reportId"])
    check("Found->Lost match saved for L2<->F2 with synonym wording", len(s2_list) == 1,
          [fmt_match(m) for m in s2_list])
    s2 = s2_list[0] if s2_list else None
    if s2:
        fm2 = factor_map(s2)
        check("angle/lighting variation still produces visual points",
              float(fm2["IMAGE"]["contributionPoints"]) > 0 and fm2["IMAGE"]["explanationCode"] not in (
                  "IMAGE_NOT_PROVIDED", "IMAGE_UNAVAILABLE", "IMAGE_LOW_SIMILARITY"),
              f"points={fm2['IMAGE']['contributionPoints']} code={fm2['IMAGE']['explanationCode']} text={fm2['IMAGE']['explanation']}")
        check("synonym pair (Silver smartphone / Mobile phone) reaches the possible threshold",
              float(s2["score"]) >= 45, s2["score"])
        s2_found_list = wait_for_pair(found, F2["reportId"], L2["reportId"])
        check("finder also sees the Found->Lost match", len(s2_found_list) == 1 and s2_found_list[0]["suggestionId"] == s2["suggestionId"],
              [m.get("suggestionId") for m in s2_found_list])
        n_lost = [n for n in notifications_all(lost) if n.get("eventType") == "MATCH_SUGGESTED"
                  and n.get("suggestionId") == s2["suggestionId"]]
        n_found = [n for n in notifications_all(found) if n.get("eventType") == "MATCH_SUGGESTED"
                   and n.get("suggestionId") == s2["suggestionId"]]
        check("both users get exactly one notification for the reverse-direction match",
              len(n_lost) == 1 and len(n_found) == 1,
              {"lost": [n["notificationId"] for n in n_lost], "found": [n["notificationId"] for n in n_found]})
    REPORT["scenarios"].append({"name": "S2 angle/lighting + synonyms, found first",
                                "match": fmt_match(s2) if s2 else None,
                                "L2": L2["reportId"], "F2": F2["reportId"]})

    # =====================================================================
    # Scenario 3: text-only (no photos) synonym match
    # =====================================================================
    print("\n=== Scenario 3: no photos on either side (backpack / school bag synonyms) ===")
    L3 = make_report(lost, "LOST", lost_payload(
        "Blue backpack",
        "Blue school bag with a laptop sleeve, a front pocket and a small tear on the side.",
        3, 3, "Ground floor hallway in Teaching Building B.", now - timedelta(hours=8)),
        publish_admin=admin)
    F3 = make_report(found, "FOUND", found_payload(
        "Navy backpack",
        "Dark blue backpack with a laptop compartment, a front pocket and a torn side pocket.",
        3, 3, "Near the stairs in Teaching Building B.", now - timedelta(hours=7)),
        publish_admin=admin)
    s3_list = wait_for_pair(lost, L3["reportId"], F3["reportId"])
    check("text-only backpack pair still matches without photos", len(s3_list) == 1,
          [fmt_match(m) for m in s3_list])
    s3 = s3_list[0] if s3_list else None
    if s3:
        fm3 = factor_map(s3)
        check("missing photos recorded as IMAGE_NOT_PROVIDED with 0 points",
              fm3["IMAGE"]["explanationCode"] == "IMAGE_NOT_PROVIDED"
              and float(fm3["IMAGE"]["contributionPoints"]) == 0.0,
              f"points={fm3['IMAGE']['contributionPoints']} text={fm3['IMAGE']['explanation']}")
        check("score redistributes the image weight across the other factors", float(s3["score"]) >= 75,
              f"score={s3['score']} strength={s3['strength']}")
        check("backpack synonyms contribute to the NAME factor",
              float(fm3["NAME"]["contributionPoints"]) >= 8,
              f"points={fm3['NAME']['contributionPoints']} code={fm3['NAME']['explanationCode']}")
    REPORT["scenarios"].append({"name": "S3 text-only, no photos", "match": fmt_match(s3) if s3 else None,
                                "L3": L3["reportId"], "F3": F3["reportId"]})

    # =====================================================================
    # Scenario 4a: same name, different category
    # =====================================================================
    print("\n=== Scenario 4a: same item name in a different category ===")
    L4 = make_report(lost, "LOST", lost_payload(
        "Blue backpack",
        "Blue canvas backpack with a padded laptop sleeve and a torn side pocket.",
        3, 2, "Outside the lecture theatre in Teaching Building A.", now - timedelta(hours=6)),
        publish_admin=admin)
    F4 = make_report(found, "FOUND", found_payload(
        "Blue backpack",
        "Navy-blue canvas backpack with a padded laptop sleeve and a torn side pocket.",
        1, 2, "Reception desk in Teaching Building A.", now - timedelta(hours=5)),
        publish_admin=admin)
    s4a_list = wait_for_pair(lost, L4["reportId"], F4["reportId"])
    check("same name in a different category is still a candidate when other signals agree", len(s4a_list) == 1,
          [fmt_match(m) for m in s4a_list])
    s4a = s4a_list[0] if s4a_list else None
    if s4a:
        fm4a = factor_map(s4a)
        check("category mismatch is explained with CATEGORY_DIFFERENT and 0 points",
              fm4a["CATEGORY"]["explanationCode"] == "CATEGORY_DIFFERENT"
              and float(fm4a["CATEGORY"]["contributionPoints"]) == 0.0,
              f"points={fm4a['CATEGORY']['contributionPoints']} text={fm4a['CATEGORY']['explanation']}")
        check("category mismatch does not eliminate the strong candidate", float(s4a["score"]) >= 45, s4a["score"])
    REPORT["scenarios"].append({"name": "S4a same name, different category", "match": fmt_match(s4a) if s4a else None,
                                "L4": L4["reportId"], "F4": F4["reportId"]})

    # =====================================================================
    # Scenario 4b: different brands and colours
    # =====================================================================
    print("\n=== Scenario 4b: different brands and colours ===")
    L5 = make_report(lost, "LOST", lost_payload(
        "Black Casio watch",
        "Black Casio watch with a resin band.",
        1, 1, "Main Library entrance.", now - timedelta(hours=2)),
        publish_admin=admin)
    F5 = make_report(found, "FOUND", found_payload(
        "Silver Fossil watch",
        "Silver Fossil watch with a brown leather strap.",
        1, 1, "Main Library reading room.", now - timedelta(hours=2)),
        publish_admin=admin)
    s4b_list = wait_for_pair(lost, L5["reportId"], F5["reportId"])
    check("different brands and colours do not create a saved match", len(s4b_list) == 0,
          [fmt_match(m) for m in s4b_list])
    REPORT["scenarios"].append({"name": "S4b different brands/colours", "match": fmt_match(s4b_list[0]) if s4b_list else None,
                                "L5": L5["reportId"], "F5": F5["reportId"], "saved": len(s4b_list)})

    # =====================================================================
    # Scenario 4c: same category, unrelated objects + photos
    # =====================================================================
    print("\n=== Scenario 4c: same category, unrelated objects with photos ===")
    L6 = make_report(lost, "LOST", lost_payload(
        "Wireless mouse",
        "Grey wireless mouse with a red scroll wheel.",
        1, 4, "Study room in the Student Dormitory Area.", now - timedelta(hours=3)),
        publish_admin=admin, photo=mouse)
    F6 = make_report(found, "FOUND", found_payload(
        "Desk lamp",
        "Yellow desk lamp with a flexible neck.",
        1, 4, "Common room in the Student Dormitory Area.", now - timedelta(hours=3)),
        publish_admin=admin, photo=lamp)
    s4c_list = wait_for_pair(lost, L6["reportId"], F6["reportId"])
    check("unrelated objects in the same category do not create a saved match", len(s4c_list) == 0,
          [fmt_match(m) for m in s4c_list])
    REPORT["scenarios"].append({"name": "S4c same category, unrelated objects",
                                "match": fmt_match(s4c_list[0]) if s4c_list else None,
                                "L6": L6["reportId"], "F6": F6["reportId"], "saved": len(s4c_list)})

    # =====================================================================
    # Scenario 4d: different locations and dates (supporting only)
    # =====================================================================
    print("\n=== Scenario 4d: different location and date still match when other signals are strong ===")
    L7 = make_report(lost, "LOST", lost_payload(
        "Red folding umbrella",
        "Red folding umbrella with a wooden handle and a black cover.",
        6, 1, "Main Library lobby.", now - timedelta(days=20)),
        publish_admin=admin)
    F7 = make_report(found, "FOUND", found_payload(
        "Red folding umbrella",
        "Red folding umbrella with a wooden handle and a black cover.",
        6, 6, "Sports Field and Gym entrance.", now - timedelta(hours=1)),
        publish_admin=admin)
    s4d_list = wait_for_pair(lost, L7["reportId"], F7["reportId"])
    check("different date and place still produce a candidate when other signals agree",
          len(s4d_list) == 1, [fmt_match(m) for m in s4d_list])
    s4d = s4d_list[0] if s4d_list else None
    if s4d:
        fm4d = factor_map(s4d)
        check("DATE keeps only a small supporting share for a 20-day gap (within 30 days)",
              0.0 < float(fm4d["DATE"]["contributionPoints"]) <= 2.0
              and fm4d["DATE"]["explanationCode"] == "DATE_WITHIN_30_DAYS",
              f"points={fm4d['DATE']['contributionPoints']} code={fm4d['DATE']['explanationCode']} text={fm4d['DATE']['explanation']}")
        check("LOCATION has 0 points with a clear explanation",
              float(fm4d["LOCATION"]["contributionPoints"]) == 0.0 and fm4d["LOCATION"]["explanationCode"],
              f"code={fm4d['LOCATION']['explanationCode']} text={fm4d['LOCATION']['explanation']}")
        check("score stays above the possible threshold without date/location/image",
              float(s4d["score"]) >= 45, s4d["score"])
    REPORT["scenarios"].append({"name": "S4d different location and date", "match": fmt_match(s4d) if s4d else None,
                                "L7": L7["reportId"], "F7": F7["reportId"]})

    # =====================================================================
    # Scenario 5: duplicate prevention on repeated recompute / reconcile
    # =====================================================================
    print("\n=== Scenario 5: duplicate prevention after reconcile (both reports submitted) ===")
    before_lost_notes = {n["notificationId"] for n in notifications_all(lost)}
    before_found_notes = {n["notificationId"] for n in notifications_all(found)}
    rec = admin.post("/admin/matching/settings/reconcile", expected=200)
    check("admin reconcile endpoint responds", rec.status_code == 200, rec.text[:200])
    time.sleep(2)
    if s1:
        s1_again = wait_for_pair(lost, L1["reportId"], F1["reportId"])
        check("reconcile keeps exactly one saved suggestion for L1<->F1 with the same id",
              len(s1_again) == 1 and s1_again[0]["suggestionId"] == s1["suggestionId"],
              [m.get("suggestionId") for m in s1_again])
        admin_again = admin_find_suggestion(admin, L1["reportId"], F1["reportId"])
        check("admin list still shows one suggestion for L1<->F1 after reconcile",
              len(admin_again) == 1 and admin_again[0]["suggestionId"] == s1["suggestionId"],
              [m.get("suggestionId") for m in admin_again])
        after_lost_notes = [n for n in notifications_all(lost) if n.get("suggestionId") == s1["suggestionId"]
                            and n.get("eventType") == "MATCH_SUGGESTED"]
        after_found_notes = [n for n in notifications_all(found) if n.get("suggestionId") == s1["suggestionId"]
                             and n.get("eventType") == "MATCH_SUGGESTED"]
        check("reconcile does not duplicate match notifications",
              len(after_lost_notes) == 1 and len(after_found_notes) == 1,
              {"lost": len(after_lost_notes), "found": len(after_found_notes)})
    REPORT["reconcile"] = {"status": rec.status_code, "body": rec.text[:300]}

    # =====================================================================
    # Scenario 6: admin confirms L2<->F2 suggestion (proposal, not ownership)
    # =====================================================================
    print("\n=== Scenario 6: admin confirms the L2<->F2 possible match ===")
    if s2:
        conf = admin.patch(f"/admin/matches/{s2['suggestionId']}/review",
                           {"status": "CONFIRMED", "reason": "The phone photos and details line up."}).json()
        check("admin confirmation saved with review status CONFIRMED",
              conf.get("reviewStatus") == "CONFIRMED" and conf.get("suggestionId") == s2["suggestionId"],
              {"status": conf.get("reviewStatus"), "history": len(conf.get("reviewHistory", []))})
        conf_lost_notes = [n for n in notifications_all(lost)
                           if n.get("suggestionId") == s2["suggestionId"] and n.get("eventType") == "MATCH_CONFIRMED"]
        conf_found_notes = [n for n in notifications_all(found)
                            if n.get("suggestionId") == s2["suggestionId"] and n.get("eventType") == "MATCH_CONFIRMED"]
        check("both reporters get exactly one match-confirmed notification",
              len(conf_lost_notes) == 1 and len(conf_found_notes) == 1,
              {"lost": [(n["notificationId"], n["title"]) for n in conf_lost_notes],
               "found": [(n["notificationId"], n["title"]) for n in conf_found_notes]})
        # confirming is a proposal only: found item stays available, no claim appears
        f2_owner = found.get(f"/reports/{F2['reportId']}").json()
        check("confirmation does not transfer or reserve the found item",
              f2_owner.get("foundItemStatus") == "AVAILABLE",
              f"itemStatus={f2_owner.get('foundItemStatus')}")
        s2_after = wait_for_pair(lost, L2["reportId"], F2["reportId"])
        check("confirmed match stays visible to both reporters",
              len(s2_after) == 1 and s2_after[0]["reviewStatus"] == "CONFIRMED",
              [m.get("reviewStatus") for m in s2_after])
        REPORT["confirm"] = {"suggestionId": s2["suggestionId"], "score": conf.get("score"),
                             "reviewStatus": conf.get("reviewStatus"),
                             "notifications": {"lost": [n["title"] for n in conf_lost_notes],
                                               "found": [n["title"] for n in conf_found_notes]}}

    # =====================================================================
    # Scenario 7: claim -> review -> approve -> handover -> complete -> recovery
    # =====================================================================
    print("\n=== Scenario 7: claim, admin review, handover, recovery on L1/F1 ===")
    claim_req = {
        "foundReportId": F1["reportId"],
        "privateSubmission": "The watch has a small scratch inside the strap and the crown is slightly loose. I can bring the receipt.",
        "declarationAccepted": True,
        "typedSignature": "E2E Lost Owner",
    }
    claim = lost.post("/claims", claim_req, expected=201).json()
    claim_id = claim["claimId"]
    declaration = claim.get("declaration") or {}
    check("claim stores the accepted claimant declaration and typed signature",
          declaration.get("typedSignature") == "E2E Lost Owner"
          and declaration.get("claimantDisplayName") == "E2E Lost Owner"
          and bool(declaration.get("acceptedAt"))
          and "belongs to me" in declaration.get("declarationText", ""),
          {key: declaration.get(key) for key in ("typedSignature", "claimantDisplayName", "acceptedAt", "declarationVersion")})
    check("claim submitted with PENDING status", claim.get("status") == "PENDING",
          {"claimId": claim_id, "status": claim.get("status"), "reportTitle": claim.get("reportTitle")})
    claim_notes = [n for n in notifications_all(lost) if n.get("claimId") == claim_id]
    check("claimant receives a claim-submitted notification",
          any(n.get("eventType") == "CLAIM_SUBMITTED" for n in claim_notes),
          [(n["notificationId"], n["title"], n["body"]) for n in claim_notes])
    admin_claim_notes = [n for n in notifications_all(admin) if n.get("claimId") == claim_id]
    check("reviewers receive a new-claim notification with a related link",
          len(admin_claim_notes) == 1 and admin_claim_notes[0].get("eventType") == "CLAIM_SUBMITTED_REVIEW"
          and "New claim" in admin_claim_notes[0].get("title", ""),
          [(n["notificationId"], n["eventType"], n["title"], n["body"]) for n in admin_claim_notes])

    pending = admin.list_items("/admin/claims?status=PENDING&page=0&size=50")["content"]
    found_claim = [c for c in pending if c.get("claimId") == claim_id]
    check("claim appears in the admin pending review queue", len(found_claim) == 1,
          [(c.get("claimId"), c.get("claimantDisplayName"), c.get("reportTitle")) for c in found_claim])
    admin_claim = admin.get(f"/admin/claims/{claim_id}").json()
    check("admin claim details include the private submission",
          "scratch inside the strap" in admin_claim.get("privateSubmission", ""),
          admin_claim.get("privateSubmission", "")[:60])

    under = admin.patch(f"/admin/claims/{claim_id}/status",
                        {"status": "UNDER_REVIEW", "decisionReason": "Checking the claim details."}).json()
    check("admin moves the claim to UNDER_REVIEW", under.get("status") == "UNDER_REVIEW", under.get("status"))
    approved = admin.patch(f"/admin/claims/{claim_id}/status",
                           {"status": "APPROVED", "decisionReason": "The claim details match the found wristwatch."}).json()
    check("admin approves the claim with a reason", approved.get("status") == "APPROVED",
          {"status": approved.get("status"), "history": len(approved.get("statusHistory", []))})
    f1_owner = found.get(f"/reports/{F1['reportId']}").json()
    check("approved claim reserves the found item for collection",
          f1_owner.get("foundItemStatus") == "RESERVED_FOR_COLLECTION",
          f"foundItemStatus={f1_owner.get('foundItemStatus')}")
    claim_status_notes = [n for n in notifications_all(lost) if n.get("claimId") == claim_id
                          and n.get("eventType") == "CLAIM_STATUS_CHANGED"]
    approved_notes = [n for n in claim_status_notes if n.get("title") == "Claim approved"]
    check("claimant gets exactly one claim-approved notification",
          len(approved_notes) == 1 and "approved" in approved_notes[0].get("body", "").lower(),
          [(n["notificationId"], n["title"], n["body"]) for n in claim_status_notes])

    scheduled_at = utcnow() + timedelta(minutes=30)
    handover = admin.post("/admin/handovers", {
        "claimId": claim_id,
        "scheduledAt": iso(scheduled_at),
        "collectionInstructions": "Bring your student ID to the Library property cabinet.",
    }, expected=201).json()
    handover_id = handover["handoverId"]
    check("handover scheduled for the approved claim", handover.get("outcome") == "SCHEDULED",
          {"handoverId": handover_id, "scheduledAt": handover.get("scheduledAt")})
    my_handovers = lost.list_items("/handovers/mine?page=0&size=20")["content"]
    check("claimant sees the scheduled handover in their handover list",
          any(h.get("handoverId") == handover_id and h.get("outcome") == "SCHEDULED" for h in my_handovers),
          [h.get("handoverId") for h in my_handovers])
    mine_detail = lost.get(f"/handovers/{handover_id}").json()
    check("claimant handover detail shows the collection instructions",
          "student ID" in (mine_detail.get("collectionInstructions") or ""),
          mine_detail.get("collectionInstructions"))
    handover_sched_notes = [n for n in notifications_all(lost) if n.get("eventType") == "HANDOVER_SCHEDULED"]
    check("claimant receives exactly one handover-scheduled notification",
          len(handover_sched_notes) == 1, [(n["notificationId"], n["title"], n["body"]) for n in handover_sched_notes])

    time.sleep(1.5)
    completed_at = utcnow()
    completed = admin.patch(f"/admin/handovers/{handover_id}/complete", {
        "completedAt": iso(completed_at),
        "completionNotes": "Student ID checked and the wristwatch was handed over.",
    }).json()
    check("handover completed", completed.get("outcome") == "COMPLETED",
          {"outcome": completed.get("outcome"), "history": len(completed.get("history", []))})
    f1_after = found.get(f"/reports/{F1['reportId']}").json()
    check("found item marked RETURNED after completion", f1_after.get("foundItemStatus") == "RETURNED",
          f1_after.get("foundItemStatus"))
    recovered = lost.post(f"/reports/{L1['reportId']}/recovery", {"reason": "I received the watch at the handover."}).json()
    check("lost owner can mark the lost report RECOVERED", recovered.get("recoveryStatus") == "RECOVERED",
          recovered.get("recoveryStatus"))
    complete_notes = [n for n in notifications_all(lost) if n.get("eventType") == "HANDOVER_COMPLETED"]
    check("claimant receives exactly one handover-completed notification", len(complete_notes) == 1,
          [(n["notificationId"], n["title"], n["body"]) for n in complete_notes])
    after_recovery_lost_matches = wait_for_pair(lost, L1["reportId"], F1["reportId"])
    check("resolved pair is no longer listed as an active match",
          len(after_recovery_lost_matches) == 0,
          [(m.get("suggestionId"), m.get("reviewStatus")) for m in after_recovery_lost_matches])
    claim_detail = lost.get(f"/claims/{claim_id}").json()
    check("claim detail shows APPROVED and the full history for the claimant",
          claim_detail.get("status") == "APPROVED" and len(claim_detail.get("statusHistory", [])) >= 3,
          [(h.get("toStatus") or h.get("status")) for h in claim_detail.get("statusHistory", [])])

    REPORT["claim_flow"] = {
        "claimId": claim_id, "handoverId": handover_id,
        "claimStatus": claim_detail.get("status"),
        "foundItemStatus": f1_after.get("foundItemStatus"),
        "lostRecoveryStatus": recovered.get("recoveryStatus"),
        "handoverOutcome": completed.get("outcome"),
    }

    # =====================================================================
    # Scenario 8: notification integrity (no duplicates per event, all linked)
    # =====================================================================
    print("\n=== Scenario 8: notification integrity and related links ===")
    for label, client in (("lost", lost), ("found", found), ("admin", admin)):
        notes = notifications_all(client)
        dupes = {}
        for n in notes:
            key = (n.get("eventType"), n.get("title"), n.get("suggestionId"), n.get("claimId"), n.get("reportId"))
            dupes.setdefault(key, []).append(n["notificationId"])
        repeated = {str(k): v for k, v in dupes.items() if len(v) > 1}
        check(f"{label}: no duplicate notifications for the same event and related item",
              len(repeated) == 0, repeated)
        if client in (lost, found):
            unlinked = [n["notificationId"] for n in notes
                        if not any(n.get(k) is not None for k in ("reportId", "claimId", "suggestionId"))]
            check(f"{label}: every notification has a related report, claim, or match link",
                  len(unlinked) == 0, unlinked)
            check(f"{label}: notification wording looks like plain English",
                  all(n.get("title") and n.get("body") for n in notes),
                  len(notes))
    REPORT["notifications"] = {
        "lost": [(n["notificationId"], n["eventType"], n["title"], n.get("reportId"), n.get("claimId"), n.get("suggestionId"))
                 for n in notifications_all(lost)],
        "found": [(n["notificationId"], n["eventType"], n["title"], n.get("reportId"), n.get("claimId"), n.get("suggestionId"))
                  for n in notifications_all(found)],
        "admin": [(n["notificationId"], n["eventType"], n["title"], n.get("reportId"), n.get("claimId"), n.get("suggestionId"))
                  for n in notifications_all(admin)],
    }
    REPORT["reportIds"] = {"L1": L1["reportId"], "F1": F1["reportId"], "L2": L2["reportId"], "F2": F2["reportId"],
                           "L3": L3["reportId"], "F3": F3["reportId"], "L4": L4["reportId"], "F4": F4["reportId"],
                           "L5": L5["reportId"], "F5": F5["reportId"], "L6": L6["reportId"], "F6": F6["reportId"],
                           "L7": L7["reportId"], "F7": F7["reportId"]}


if __name__ == "__main__":
    try:
        run()
    except Exception:
        traceback.print_exc()
        RESULTS.append({"name": "UNEXPECTED EXCEPTION", "status": "FAIL", "detail": traceback.format_exc()[-1500:]})
    passed = sum(1 for r in RESULTS if r["status"] == "PASS")
    failed = [r for r in RESULTS if r["status"] != "PASS"]
    print(f"\n===== {passed} passed, {len(failed)} failed =====")
    for f in failed:
        print("FAILED:", f["name"], "::", f["detail"][:600])
    REPORT["results"] = RESULTS
    REPORT["summary"] = {"passed": passed, "failed": len(failed)}
    with open(os.path.join(OUT, "live_e2e_report.json"), "w", encoding="utf-8") as fh:
        json.dump(REPORT, fh, indent=2, ensure_ascii=False, default=str)
    sys.exit(1 if failed else 0)
