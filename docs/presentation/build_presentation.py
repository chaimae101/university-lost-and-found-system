"""Build the final course presentation for The Found Desk.

Run from the repository root:
    python docs/presentation/build_presentation.py

The deck uses the application's 2026 visual identity, real viewport
screenshots captured in Chromium on 21 December 2026
(docs/testing/screenshots/final-2026-12-21/) and native PowerPoint diagrams.
"""

from pathlib import Path

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_CONNECTOR, MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Inches, Pt

BASE = Path(__file__).resolve().parent
OUTPUT = BASE / "The_Found_Desk_Presentation.pptx"
SHOTS = BASE.parent / "testing" / "screenshots" / "final-2026-12-21"

# Palette taken from frontend/src/redesign.css
NAVY = RGBColor(0x11, 0x19, 0x36)
NAVY_2 = RGBColor(0x1B, 0x25, 0x50)
COBALT = RGBColor(0x24, 0x57, 0xE6)
CORAL = RGBColor(0xFF, 0x6B, 0x4A)
LIME = RGBColor(0xC9, 0xF3, 0x6B)
LAVENDER = RGBColor(0xCB, 0xB8, 0xFF)
MINT = RGBColor(0xC6, 0xF6, 0xE4)
CREAM = RGBColor(0xFB, 0xF4, 0xE6)
PAPER = RGBColor(0xFF, 0xFB, 0xF3)
SOFT = RGBColor(0x3D, 0x46, 0x64)
MUTED = RGBColor(0x67, 0x6F, 0x8A)
WHITE = RGBColor(0xFF, 0xFF, 0xFF)
LINE_SOFT = RGBColor(0xD9, 0xD4, 0xE8)

DISPLAY = "Georgia"
BODY = "Segoe UI"

prs = Presentation()
prs.slide_width = Inches(13.333)
prs.slide_height = Inches(7.5)


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def add_text(slide, text, x, y, w, h, size=14, bold=False, color=NAVY, font=BODY,
             align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP, italic=False, spacing=None):
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.clear()
    tf.word_wrap = True
    tf.vertical_anchor = anchor
    tf.margin_left = 0
    tf.margin_right = 0
    tf.margin_top = 0
    tf.margin_bottom = 0
    p = tf.paragraphs[0]
    p.alignment = align
    run = p.add_run()
    run.text = text
    run.font.name = font
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    run.font.color.rgb = color
    return box


def add_paragraphs(slide, items, x, y, w, h, size=13, color=SOFT, bullet=True, spacing=7,
                   line_spacing=1.08, bold_color=NAVY):
    """items may be strings or (lead, rest) tuples; lead is bolded."""
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.clear()
    tf.word_wrap = True
    tf.margin_left = 0
    tf.margin_right = 0
    tf.margin_top = 0
    tf.margin_bottom = 0
    for index, item in enumerate(items):
        p = tf.paragraphs[0] if index == 0 else tf.add_paragraph()
        p.space_after = Pt(spacing)
        p.line_spacing = line_spacing
        if bullet:
            marker = p.add_run()
            marker.text = "•  "
            marker.font.name = BODY
            marker.font.size = Pt(size)
            marker.font.bold = True
            marker.font.color.rgb = CORAL
        if isinstance(item, tuple):
            lead, rest = item
            r1 = p.add_run()
            r1.text = lead
            r1.font.name = BODY
            r1.font.size = Pt(size)
            r1.font.bold = True
            r1.font.color.rgb = bold_color
            r2 = p.add_run()
            r2.text = rest
            r2.font.name = BODY
            r2.font.size = Pt(size)
            r2.font.color.rgb = color
        else:
            run = p.add_run()
            run.text = item
            run.font.name = BODY
            run.font.size = Pt(size)
            run.font.color.rgb = color
    return box


def add_rect(slide, x, y, w, h, fill, line=None, radius=0.08, line_width=1.25, shape=MSO_SHAPE.ROUNDED_RECTANGLE):
    box = slide.shapes.add_shape(shape, Inches(x), Inches(y), Inches(w), Inches(h))
    box.fill.solid()
    box.fill.fore_color.rgb = fill
    if line is None:
        box.line.fill.background()
    else:
        box.line.color.rgb = line
        box.line.width = Pt(line_width)
    if shape == MSO_SHAPE.ROUNDED_RECTANGLE:
        try:
            box.adjustments[0] = radius
        except Exception:
            pass
    box.shadow.inherit = False
    return box


def add_box_text(slide, x, y, w, h, text, fill=NAVY, color=WHITE, size=12, bold=True,
                 line=None, align=PP_ALIGN.CENTER, radius=0.09, font=BODY):
    box = add_rect(slide, x, y, w, h, fill, line=line, radius=radius)
    tf = box.text_frame
    tf.clear()
    tf.word_wrap = True
    tf.vertical_anchor = MSO_ANCHOR.MIDDLE
    tf.margin_left = Inches(0.06)
    tf.margin_right = Inches(0.06)
    tf.margin_top = Inches(0.02)
    tf.margin_bottom = Inches(0.02)
    lines = text.split("\n")
    for index, line_text in enumerate(lines):
        p = tf.paragraphs[0] if index == 0 else tf.add_paragraph()
        p.alignment = align
        run = p.add_run()
        run.text = line_text
        run.font.name = font
        run.font.size = Pt(size if index == 0 else max(8, size - 3))
        run.font.bold = bold if index == 0 else False
        run.font.color.rgb = color
    return box


def add_line(slide, x1, y1, x2, y2, color=NAVY, width=1.75):
    connector = slide.shapes.add_connector(MSO_CONNECTOR.STRAIGHT, Inches(x1), Inches(y1), Inches(x2), Inches(y2))
    connector.line.color.rgb = color
    connector.line.width = Pt(width)
    return connector


def add_arrow_shape(slide, x, y, w, h, direction="right", fill=CORAL):
    shape = {"right": MSO_SHAPE.RIGHT_ARROW, "down": MSO_SHAPE.DOWN_ARROW, "left": MSO_SHAPE.LEFT_ARROW}[direction]
    arrow = slide.shapes.add_shape(shape, Inches(x), Inches(y), Inches(w), Inches(h))
    arrow.fill.solid()
    arrow.fill.fore_color.rgb = fill
    arrow.line.fill.background()
    arrow.shadow.inherit = False
    return arrow


def add_picture(slide, name, x, y, w, h, shadow=CORAL, frame=NAVY, pad=0.06, offset=0.09):
    path = SHOTS / name
    with Image.open(path) as image:
        iw, ih = image.size
    scale = min((w - 2 * pad) / iw, (h - 2 * pad) / ih)
    pw, ph = iw * scale, ih * scale
    px, py = x + (w - pw) / 2, y + (h - ph) / 2
    if shadow is not None:
        add_rect(slide, px - pad + offset, py - pad + offset, pw + 2 * pad, ph + 2 * pad, shadow, radius=0.035)
    if frame is not None:
        add_rect(slide, px - pad, py - pad, pw + 2 * pad, ph + 2 * pad, frame, radius=0.035)
    slide.shapes.add_picture(str(path), Inches(px), Inches(py), width=Inches(pw), height=Inches(ph))
    return px, py, pw, ph


def add_pill(slide, text, x, y, w, h, fill, color=NAVY, size=10.5, bold=True):
    return add_box_text(slide, x, y, w, h, text, fill=fill, color=color, size=size, bold=bold, radius=0.5)


def add_card(slide, x, y, w, h, heading, body, fill=PAPER, accent=CORAL, heading_color=NAVY,
             body_color=SOFT, heading_size=14, body_size=10.5):
    add_rect(slide, x, y, w, h, fill, line=NAVY, radius=0.06, line_width=1.25)
    add_rect(slide, x, y, w, 0.075, accent, shape=MSO_SHAPE.RECTANGLE)
    add_text(slide, heading, x + 0.2, y + 0.2, w - 0.4, 0.32, heading_size, True, heading_color, DISPLAY)
    add_text(slide, body, x + 0.2, y + 0.56, w - 0.4, h - 0.66, body_size, False, body_color, BODY)


def add_footer(slide, number, dark=False):
    color = RGBColor(0xB9, 0xC0, 0xDA) if dark else MUTED
    add_text(slide, "The Found Desk · University Lost & Found Management System · 25 December 2026", 0.65, 7.1, 9, 0.25, 8.5, False, color)
    add_text(slide, f"{number} / 16", 11.7, 7.1, 1.0, 0.25, 8.5, False, color, align=PP_ALIGN.RIGHT)


def base_slide(eyebrow, title, number, accent=CORAL, title_size=30):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    slide.background.fill.solid()
    slide.background.fill.fore_color.rgb = PAPER
    add_text(slide, eyebrow.upper(), 0.65, 0.36, 10, 0.3, 11, True, CORAL)
    add_text(slide, title, 0.65, 0.68, 12.1, 0.7, title_size, True, NAVY, DISPLAY)
    add_rect(slide, 0.67, 1.45, 1.15, 0.06, accent, shape=MSO_SHAPE.RECTANGLE)
    add_footer(slide, number)
    return slide


def add_notes(slide, text):
    slide.notes_slide.notes_text_frame.text = text


# ---------------------------------------------------------------------------
# 1. Title
# ---------------------------------------------------------------------------
slide = prs.slides.add_slide(prs.slide_layouts[6])
slide.background.fill.solid()
slide.background.fill.fore_color.rgb = NAVY
add_rect(slide, 8.1, -1.2, 6.2, 6.2, NAVY_2, shape=MSO_SHAPE.OVAL)
add_rect(slide, -1.4, 5.2, 3.6, 3.6, RGBColor(0x22, 0x2F, 0x66), shape=MSO_SHAPE.OVAL)
add_text(slide, "THE FOUND DESK", 0.8, 0.85, 7.0, 0.35, 15, True, LIME)
add_text(slide, "Lost it?\nLet's get it back.", 0.76, 1.3, 7.2, 2.1, 50, True, WHITE, DISPLAY)
add_text(slide, "University Lost & Found Management System", 0.82, 3.42, 7.0, 0.5, 21, True, LIME, BODY)
add_text(slide, "A privacy-minded campus desk with explainable photo + text matching, documented custody, and verified handover.",
         0.82, 4.02, 6.6, 0.9, 14.5, False, RGBColor(0xDD, 0xE2, 0xF2))
add_pill(slide, "Vue 3 · TypeScript · Vite", 0.82, 5.08, 2.35, 0.36, COBALT, WHITE, 10)
add_pill(slide, "Spring Boot 4.2 · Java 21", 3.28, 5.08, 2.55, 0.36, LIME, NAVY, 10)
add_pill(slide, "MySQL 8.4 · Flyway V1–V16", 5.94, 5.08, 2.5, 0.36, LAVENDER, NAVY, 10)
add_text(slide, "Chaima Abouhas  ·  Bouchra Ouakili  ·  Ilyass Ougaaddi  ·  Ghita Sadek", 0.82, 6.05, 7.2, 0.35, 13, True, WHITE)
add_text(slide, "Course project · Final presentation · 25 December 2026", 0.82, 6.45, 7.2, 0.3, 11, False, RGBColor(0xB9, 0xC0, 0xDA))
add_picture(slide, "01-home-guest.png", 8.0, 1.25, 4.9, 4.2, shadow=CORAL, frame=WHITE, pad=0.05, offset=0.08)
add_text(slide, "Report it  ·  Find it  ·  Claim it  ·  Get it back", 8.0, 5.72, 4.9, 0.35, 13, True, LIME, align=PP_ALIGN.CENTER)
add_footer(slide, 1, dark=True)
add_notes(slide,
    "[0:00–0:30] Good morning. We are Team Found Desk. Our project is a university lost-and-found management system that takes an item from report to verified return. "
    "The tagline is: lost it, let's get it back. The problem is that campus lost-and-found lives in chat groups and spreadsheets, and ownership claims need private evidence and a documented chain of custody. "
    "I'll cover what we built, how matching works, how we tested it, and where deployment stands today. "
    "Screenshot: the public home page of the live app, captured on 21 December 2026.")

# ---------------------------------------------------------------------------
# 2. Problem & goals
# ---------------------------------------------------------------------------
slide = base_slide("01 · Motivation", "The campus problem we set out to solve", 2)
add_paragraphs(slide, [
    ("Scattered notices. ", "Lost and found posts disappear into chat groups, bulletin boards and spreadsheets."),
    ("Private facts leak. ", "Ownership claims need private evidence, not public descriptions or screenshots."),
    ("A match is advice. ", "A similarity suggestion must never approve a claim or release an item by itself."),
    ("Custody needs a trail. ", "Physical storage and handover require an auditable record, not an informal chat message."),
    ("Campus rules vary. ", "Categories, locations, storage arrangements and match thresholds must be configurable."),
], 0.65, 1.95, 7.15, 4.3, size=15, spacing=12)
add_card(slide, 8.25, 1.95, 4.35, 2.05, "Goal", "One calm desk to browse, report, match, claim, review, collect and audit — with public and private facts strictly separated.", MINT, COBALT, body_size=11.5)
add_card(slide, 8.25, 4.2, 4.35, 2.05, "Principle", "Persist first, explain every decision, and let MySQL enforce the invariants that concurrency can break.", CREAM, CORAL, body_size=11.5)
add_pill(slide, "Public board  →  private ownership  →  documented custody  →  verified handover", 0.65, 6.35, 7.15, 0.42, NAVY, WHITE, 11)
add_notes(slide,
    "[0:30–1:00] The problem is not just 'a website for lost items'. Five specific pains shaped the design: scattered notices, privacy leaks, "
    "the risk of treating a similarity guess as proof, no audit trail for physical custody, and the need for configurable campus rules. "
    "Our goal is one calm desk that separates public facts from private evidence, and the design principle is to persist first, explain every decision, and enforce invariants in MySQL.")

# ---------------------------------------------------------------------------
# 3. Users & roles
# ---------------------------------------------------------------------------
slide = base_slide("02 · Requirements", "Users, roles and what each can do", 3)
cols = [("Guest", LIME, NAVY), ("Registered user", COBALT, WHITE), ("Staff", LAVENDER, NAVY), ("Administrator", NAVY, WHITE)]
col_x = [3.28, 5.66, 8.04, 10.42]
for (name, fill, color), x in zip(cols, col_x):
    add_box_text(slide, x, 1.82, 2.22, 0.5, name, fill=fill, color=color, size=12.5)
rows = [
    ("Browse & search public reports and photos", ["✓", "✓", "✓", "✓"]),
    ("Register, sign in, manage profile & affiliation", ["—", "✓", "✓", "✓"]),
    ("Post lost / found reports with photos", ["—", "✓", "✓", "✓"]),
    ("See own matches, factors; hide a suggestion", ["—", "✓", "✓", "✓"]),
    ("Submit claims with evidence; respond to staff", ["—", "✓", "✓", "✓"]),
    ("Moderate; review claims, matches, custody, handovers", ["—", "—", "✓", "✓"]),
    ("Accounts, roles, reference data, matching settings", ["—", "—", "—", "✓"]),
    ("Analytics, audit and first-admin bootstrap", ["—", "—", "—", "✓"]),
]
y = 2.4
for index, (capability, marks) in enumerate(rows):
    fill = CREAM if index % 2 == 0 else PAPER
    add_rect(slide, 0.65, y, 11.99, 0.52, fill, line=LINE_SOFT, radius=0.08, line_width=0.75)
    add_text(slide, capability, 0.85, y + 0.08, 2.5, 0.38, 9.6, False, NAVY, anchor=MSO_ANCHOR.MIDDLE)
    for mark, x in zip(marks, col_x):
        add_text(slide, mark, x, y + 0.1, 2.22, 0.32, 13 if mark == "✓" else 11, True,
                 COBALT if mark == "✓" else RGBColor(0xC0, 0xC4, 0xD2), align=PP_ALIGN.CENTER)
    y += 0.55
add_text(slide, "Roles USER / STAFF / ADMIN are enforced by Spring Security; a finder or claimant is an activity, not a separate account type.",
         0.65, 6.9, 11.9, 0.25, 9.5, True, CORAL)
add_notes(slide,
    "[1:00–1:25] There are three account roles: USER, STAFF and ADMIN, plus four affiliation types shown on profiles. Guests can browse the public board only. "
    "Registered users report items, see their own matches, and submit private claims. Staff handle the day-to-day workflow. Administrators additionally manage accounts, "
    "reference data, matching settings, analytics and audit. Backend authorization is authoritative; the SPA just mirrors it.")

# ---------------------------------------------------------------------------
# 4. System architecture
# ---------------------------------------------------------------------------
slide = base_slide("03 · Architecture", "Single-origin three-tier architecture", 4)
# top row: browser -> single origin app
add_box_text(slide, 0.65, 1.92, 2.55, 1.05, "Browser\nVue 3 SPA · Axios · STOMP", fill=NAVY, color=WHITE, size=12.5)
add_box_text(slide, 3.55, 1.92, 2.75, 1.05, "Single HTTPS origin\nSpring Boot serves SPA + /api", fill=COBALT, color=WHITE, size=12)
add_arrow_shape(slide, 3.2, 2.28, 0.32, 0.32)
add_arrow_shape(slide, 6.31, 2.28, 0.32, 0.32)
add_box_text(slide, 6.65, 1.92, 2.75, 1.05, "Security filter chain\nJWT cookie/bearer · CSRF guard", fill=CORAL, color=NAVY, size=11.5)
add_arrow_shape(slide, 9.41, 2.28, 0.32, 0.32)
add_box_text(slide, 9.75, 1.92, 2.9, 1.05, "Controllers (20)\n97 REST routes · /api/v1", fill=NAVY, color=WHITE, size=12)

# middle: services box
add_rect(slide, 3.55, 3.38, 6.05, 1.62, CREAM, line=NAVY, radius=0.06)
add_text(slide, "Domain services (Spring Boot 4.2 · Java 21)", 3.75, 3.5, 5.6, 0.3, 12.5, True, NAVY, DISPLAY)
services = ["Reports +\nphoto storage", "Matching +\nimage features", "Claims +\nevidence", "Handovers +\ncustody", "Notifications +\nanalytics / audit"]
for index, label in enumerate(services):
    x = 3.72 + index * 1.17
    add_box_text(slide, x, 3.88, 1.1, 0.96, label, fill=[MINT, LIME, LAVENDER, CREAM, PAPER][index], color=NAVY, size=9.2, line=NAVY, radius=0.12)
add_arrow_shape(slide, 8.05, 3.0, 0.3, 0.34, "down")
add_arrow_shape(slide, 10.55, 3.0, 0.3, 0.34, "down")

# bottom targets
add_box_text(slide, 0.65, 5.35, 2.9, 1.12, "MySQL 8.4 / InnoDB\n33 tables · 59 FKs · Flyway V1–V16", fill=NAVY, color=WHITE, size=11.5)
add_box_text(slide, 3.75, 5.35, 2.75, 1.12, "Private file stores\nreport-images · private-evidence", fill=PAPER, color=NAVY, size=10.5, line=NAVY)
add_box_text(slide, 6.7, 5.35, 2.55, 1.12, "STOMP WebSocket\n/user/queue/notifications", fill=PAPER, color=NAVY, size=10.5, line=NAVY)
add_box_text(slide, 9.45, 5.35, 3.2, 1.12, "Async matching worker\nrecompute · retry · repair", fill=LIME, color=NAVY, size=11.5)
add_line(slide, 2.1, 5.35, 2.1, 4.5, NAVY)
add_line(slide, 2.1, 4.5, 3.55, 4.5, NAVY)
add_line(slide, 5.1, 5.0, 5.1, 5.35, NAVY)
add_line(slide, 8.0, 5.0, 8.0, 5.35, NAVY)
add_line(slide, 11.05, 5.0, 11.05, 5.35, NAVY)
add_text(slide, "No server-rendered templates. JSON over /api/v1. The SPA is same-origin in production, so cookies, CSRF and WebSocket need no cross-origin workarounds.",
         0.65, 6.68, 11.95, 0.3, 10.5, True, CORAL)
add_notes(slide,
    "[1:25–2:00] The architecture is deliberately simple. In production one Docker image serves the built Vue single-page app and the REST API from the same origin, so the "
    "HttpOnly JWT cookie, the CSRF double-submit pair and the STOMP WebSocket are all first-party. Every request passes the Spring Security filter chain, including our "
    "CookieCsrfGuardFilter. Services own transactions and state changes; repositories use explicit SQL over JdbcTemplate. MySQL holds all relational data; uploaded report "
    "photos and private claim evidence live in separate private file stores. A bounded background worker recomputes matching after commits.")

# ---------------------------------------------------------------------------
# 5. Database design
# ---------------------------------------------------------------------------
slide = base_slide("04 · Database", "Data model: MySQL enforces the invariants", 5)
metrics = [("32", "tables", NAVY, WHITE), ("55", "foreign keys", COBALT, WHITE), ("113", "indexes", CREAM, NAVY),
           ("21", "unique keys", LAVENDER, NAVY), ("33", "CHECK constraints", MINT, NAVY), ("V1–V16", "Flyway migrations", LIME, NAVY)]
for index, (value, label, fill, color) in enumerate(metrics):
    x = 0.65 + (index % 3) * 1.97
    y = 1.85 + (index // 3) * 1.0
    add_rect(slide, x, y, 1.85, 0.88, fill, line=NAVY, radius=0.08)
    add_text(slide, value, x + 0.12, y + 0.08, 1.6, 0.42, 21 if len(value) < 4 else 17, True, color, DISPLAY)
    add_text(slide, label.upper(), x + 0.12, y + 0.54, 1.62, 0.25, 7.5, True, color)
add_paragraphs(slide, [
    "33 application tables in third normal form (3NF); 33 primary-key constraints; every FK backed by an index.",
    "Generated nullable unique keys enforce one active claim, one current match snapshot, and one active handover per item.",
    "Append-only histories for publication, recovery, availability, custody, claims, responses, match review, handovers and audit.",
    "Immutable match snapshots keyed by pair + version + SHA-256 fingerprint; V12 adds image_origin provenance.",
    "Evidence and photo bytes never enter SQL — only opaque keys and validated metadata.",
], 0.65, 4.0, 5.95, 2.8, size=10.6, spacing=6)
# ERD panel
add_rect(slide, 6.85, 1.85, 5.82, 4.95, CREAM, line=NAVY, radius=0.05)
entities = [
    (7.02, 2.05, "users", "roles · profile · verification", COBALT, WHITE),
    (8.95, 2.05, "item_reports", "lost / found · status", NAVY, WHITE),
    (10.88, 2.05, "item_images", "origin · sha256 · key", LIME, NAVY),
    (7.02, 3.25, "claims", "status · evidence · history", LAVENDER, NAVY),
    (8.95, 3.25, "match_suggestions", "score · factors · fingerprint", MINT, NAVY),
    (10.88, 3.25, "handover_records", "schedule · outcome · history", CORAL, NAVY),
    (7.02, 4.45, "claim_evidence", "private store metadata", PAPER, NAVY),
    (8.95, 4.45, "custody_events", "arrangement · custodian", PAPER, NAVY),
    (10.88, 4.45, "notifications", "dedupe key · links", PAPER, NAVY),
    (7.02, 5.62, "audit_logs", "actor · action · resource", PAPER, NAVY),
    (8.95, 5.62, "system_settings", "weights · thresholds", PAPER, NAVY),
    (10.88, 5.62, "lookup tables", "categories · locations", PAPER, NAVY),
]
for x, y, name, sub, fill, color in entities:
    add_rect(slide, x, y, 1.78, 0.88, fill, line=NAVY, radius=0.08)
    add_text(slide, name, x + 0.11, y + 0.1, 1.58, 0.3, 9.2, True, color, DISPLAY)
    add_text(slide, sub, x + 0.11, y + 0.43, 1.58, 0.38, 6.9, False, color)
# relationship lines
for (x1, x2) in [(7.91, 7.91), (9.84, 9.84), (11.77, 11.77)]:
    for (y1, y2) in [(2.93, 3.25), (4.13, 4.45), (5.33, 5.62)]:
        add_line(slide, x1, y1, x2, y2, NAVY, 1.25)
add_text(slide, "Core relationships (simplified overview; the design report contains the 32-table ERD)", 6.98, 6.55, 5.6, 0.22, 8, True, MUTED)
add_notes(slide,
    "[2:00–2:30] The schema is the backbone of the system. It has 33 application tables across 12 Flyway migrations, with 59 foreign keys, 118 indexes, 21 unique constraints "
    "and 33 CHECK constraints. The design puts concurrency invariants into MySQL itself — for example generated nullable unique keys guarantee only one active claim per "
    "claimant and item, and only one current snapshot per lost/found pair. Every state change leaves an append-only history row, and private evidence bytes never enter the database. "
    "V12 added image_origin so genuine uploads can be distinguished from derived placeholder illustrations.")

# ---------------------------------------------------------------------------
# 6. Reporting & privacy
# ---------------------------------------------------------------------------
slide = base_slide("05 · Core feature", "Reporting, photos and privacy boundaries", 6)
add_paragraphs(slide, [
    ("One notice, two layers. ", "Public fields (title, description, category, place, time, photo) are separated from private identifiers and claim evidence."),
    ("Photos, optional and validated. ", "PNG, JPEG or WebP; 5 MiB each; up to 5 per report; file signature checked; stored outside MySQL under opaque keys."),
    ("Image-origin provenance (V12). ", "imageOrigin is USER_UPLOAD, DEFAULT or NONE. Missing photos show derived category illustrations that are never stored as uploads."),
    ("Placeholders are not evidence. ", "DEFAULT illustrations never contribute visual similarity points to matching."),
    ("Moderation queue. ", "Staff/administrators publish, reject with a reason, archive or expire reports; every transition is audited and notifies the owner."),
    ("Locked while in custody. ", "Found reports with active claims or reserved/returned items, and recovered lost reports, can no longer be edited."),
], 0.65, 1.92, 6.85, 4.55, size=12.2, spacing=8)
add_pill(slide, "Public board shows only public facts", 0.65, 6.55, 3.2, 0.36, LIME, NAVY, 10)
add_pill(slide, "Private identifiers & evidence stay private", 4.0, 6.55, 3.5, 0.36, LAVENDER, NAVY, 10)
add_picture(slide, "20-report-create-photos.png", 7.75, 1.85, 4.95, 3.45, shadow=CORAL, frame=NAVY)
add_picture(slide, "13-public-item-detail.png", 7.75, 5.2, 2.4, 1.65, shadow=None, frame=NAVY, pad=0.04, offset=0)
add_box_text(slide, 10.25, 5.25, 2.45, 0.55, "Report create · photo step", fill=CREAM, color=NAVY, size=10, line=NAVY)
add_box_text(slide, 10.25, 5.9, 2.45, 0.55, "Public item detail", fill=MINT, color=NAVY, size=10, line=NAVY)
add_notes(slide,
    "[2:30–3:00] Reporting is the entry point. A reporter fills in public details and can attach photos. V12 adds image origin: every stored image is either a genuine "
    "USER_UPLOAD or a DEFAULT placeholder. Placeholders are derived from the category at read time and never stored as uploads, so matching can safely ignore them. "
    "Moderation is separate from everything else: moderation only decides whether a report is public and never approves a claim or releases an item.")

# ---------------------------------------------------------------------------
# 7. Seven-factor matching
# ---------------------------------------------------------------------------
slide = base_slide("06 · Matching algorithm", "Seven-factor matching (rules-v3)", 7)
weights = [("IMAGE", "30", COBALT, WHITE), ("CATEGORY", "15", LIME, NAVY), ("NAME", "15", LAVENDER, NAVY),
           ("DESCRIPTION", "15", MINT, NAVY), ("CHARACTERISTICS", "15", CREAM, NAVY), ("DATE", "5", CORAL, NAVY), ("LOCATION", "5", PAPER, NAVY)]
x = 0.65
for name, value, fill, color in weights:
    width = 0.62 + int(value) * 0.022
    add_rect(slide, x, 1.82, width, 0.92, fill, line=NAVY, radius=0.1)
    add_text(slide, f"+{value}", x + 0.08, 1.88, width - 0.16, 0.42, 20, True, color, DISPLAY)
    add_text(slide, name, x + 0.07, 2.35, width - 0.14, 0.34, 6.6 if len(name) > 9 else 8.4, True, color)
    x += width + 0.07
add_text(slide, "Weights from system_settings; thresholds: possible ≥ 45, strong ≥ 75 (admin-configurable, strong > possible).",
         0.65, 2.87, 12.0, 0.3, 10.5, True, NAVY)
add_paragraphs(slide, [
    ("Photo similarity (30 pts). ", "Content-based features on a 64×64 sample: shape grid 0.15, HOG-style edges 0.35, colour 0.25, edge distribution 0.20, dHash 0.05; ±30° rotation and ±2 grid shift search."),
    ("Missing photo. ", "If either report has no usable upload, the 30 image points are spread proportionally across the other factors (IMAGE_NOT_PROVIDED, 0 pts)."),
    ("DEFAULT placeholders. ", "Only USER_UPLOAD images are read for matching; placeholders never earn image points."),
    ("Duplicate uploads. ", "Byte-identical files (same SHA-256) are capped at 0.50 similarity and explained as IMAGE_DUPLICATE_UPLOAD."),
    ("Explainable. ", "Every factor stores points + explanation code; list and detail views return human-readable explanations; suggestions start PENDING."),
    ("Advice, not authority. ", "Confirming or dismissing a suggestion never changes claim, custody or item state; strength (POTENTIAL/STRONG) is separate from review status."),
], 0.65, 3.3, 7.55, 3.55, size=10.7, spacing=6.5)
add_picture(slide, "18-user-match-breakdown.png", 8.45, 3.22, 4.3, 3.6, shadow=CORAL, frame=NAVY)
add_text(slide, "Real drawer: 7-factor explanation, 21 Dec 2026", 8.45, 6.85, 4.3, 0.22, 8.5, True, MUTED, align=PP_ALIGN.CENTER)
add_notes(slide,
    "[3:00–3:50] Matching is the technical centrepiece. The final rules-v3 scorer uses seven weighted factors: image content 30 points, category, title, description and "
    "distinguishing characteristics 15 each, and date and location 5 each. Thresholds are 45 for a possible match and 75 for a strong match, configurable by an administrator. "
    "Photos are compared by actual content — a 64x64 sample with shape grids, edge orientation, colour histograms and a difference hash — not by file names. Missing photos are "
    "never punished: the image weight is spread over the other factors. Default placeholder illustrations are excluded entirely, and identical files are capped at half credit. "
    "Every point is explainable: the drawer on the right is a real screenshot of the seven factors with their explanations.")

# ---------------------------------------------------------------------------
# 8. Matching reliability
# ---------------------------------------------------------------------------
slide = base_slide("07 · Reliability", "Keeping match scores fresh and the system responsive", 8)
steps = [
    ("Report / claim /\nhandover commits", NAVY, WHITE),
    ("afterCommit\nenqueue", COBALT, WHITE),
    ("Bounded worker\n1 thread · queue cap", LAVENDER, NAVY),
    ("Recompute in\nREQUIRES_NEW tx", LIME, NAVY),
    ("Snapshot current\n+ history", CORAL, NAVY),
]
x = 0.65
for index, (label, fill, color) in enumerate(steps):
    add_box_text(slide, x, 1.85, 2.08, 0.82, label, fill=fill, color=color, size=10.2)
    if index < len(steps) - 1:
        add_arrow_shape(slide, x + 2.11, 2.12, 0.28, 0.28)
    x += 2.4
add_text(slide, "failure → retry up to 3 attempts (1.5 s apart) → periodic repair every 5 min; work is deduplicated per report id.", 0.65, 2.76, 11.9, 0.28, 9.8, True, CORAL)
add_paragraphs(slide, [
    ("Settings stay in step. ", "A configuration signature (algorithm version + weights + thresholds) is stored; when it changes, matching reconciles before the next read/write."),
    ("Threshold changes. ", "PUT settings reconciles immediately: lowering the minimum creates newly eligible matches (and notifications); raising it retires pairs below the minimum."),
    ("Weight changes. ", "Weights are part of the snapshot fingerprint, so recomputation produces fresh snapshots with new scores instead of presenting stale values."),
    ("Decoder safety. ", "Image headers are checked before decoding (36,000,000 pixels and 12,000 px per side) to stop decompression bombs."),
    ("Bounded cache. ", "LRU feature cache (default 512 entries, access-ordered); unreadable or corrupt photos are never cached so they can recover."),
    ("Concurrency & reads. ", "Report row lock serialises uploads so the 5-photo limit cannot be beaten; match lists batch suggestions, reports, factors and dismissals."),
], 0.65, 3.18, 6.35, 3.75, size=10.5, spacing=6.3)
# right: settings/read flow diagram
add_rect(slide, 7.35, 3.15, 5.32, 3.72, CREAM, line=NAVY, radius=0.05)
add_text(slide, "Consistency loop", 7.55, 3.27, 4.9, 0.3, 13, True, NAVY, DISPLAY)
add_box_text(slide, 7.55, 3.68, 2.3, 0.62, "Match read or admin PUT settings", fill=NAVY, color=WHITE, size=9.5)
add_box_text(slide, 10.15, 3.68, 2.3, 0.62, "Compare stored configuration signature", fill=PAPER, color=NAVY, size=9.2, line=NAVY)
add_arrow_shape(slide, 9.9, 3.86, 0.2, 0.25)
add_box_text(slide, 7.55, 4.62, 2.3, 0.62, "Same signature → use current snapshots", fill=MINT, color=NAVY, size=9.5)
add_box_text(slide, 10.15, 4.62, 2.3, 0.62, "Different → reconcile all eligible reports", fill=CORAL, color=NAVY, size=9.5)
add_arrow_shape(slide, 9.9, 4.8, 0.2, 0.25)
add_box_text(slide, 7.55, 5.58, 2.3, 0.62, "Re-score with new weights / thresholds", fill=LIME, color=NAVY, size=9.5)
add_box_text(slide, 10.15, 5.58, 2.3, 0.62, "Store signature + version; retire stale rows", fill=LAVENDER, color=NAVY, size=9.5)
add_arrow_shape(slide, 9.9, 5.76, 0.2, 0.25)
add_text(slide, "Covered by MatchingIntegrationTest, MatchingRecomputeSchedulerTest, ImageFeatureServiceTest and ImageFeatureExtractorTest.", 7.55, 6.38, 4.95, 0.35, 8.5, True, MUTED)
add_notes(slide,
    "[3:50–4:25] Getting matching right is not just the formula. After a report, claim or handover commits, recomputation is queued to a bounded background worker with one "
    "connection in a fresh transaction — so a burst of requests cannot exhaust the connection pool. Failures are retried up to three times and then kept for a periodic repair task. "
    "A stored configuration signature makes threshold and weight changes visible immediately: lowering the threshold surfaces newly eligible pairs, raising it hides them, and "
    "weight changes create fresh snapshots. We also cap decoding size, bound the feature cache, and never cache decode failures.")

# ---------------------------------------------------------------------------
# 9. Claims, safekeeping & handover
# ---------------------------------------------------------------------------
slide = base_slide("08 · Workflows", "From notice to handover: claims, custody and collection", 9)
flow = [("1", "Report", "Lost or found\nwith photos"), ("2", "Moderate", "Publish / reject\nwith audit"), ("3", "Match", "Rules-v3\nsuggestion"), ("4", "Claim", "Private evidence\nPNG/JPEG/PDF"), ("5", "Review", "Reasoned decision\nreserves item"), ("6", "Schedule", "Approved claim\nfuture time"), ("7", "Collect", "Different admin\nrecords return")]
x = 0.65
for index, (number, heading, body) in enumerate(flow):
    fill = NAVY if index < 5 else CORAL
    color = WHITE if index < 5 else NAVY
    add_rect(slide, x, 1.82, 1.58, 1.02, fill, line=NAVY, radius=0.09)
    add_text(slide, f"{number}  {heading}", x + 0.1, 1.88, 1.4, 0.28, 10.5, True, LIME if index < 5 else NAVY, DISPLAY)
    add_text(slide, body, x + 0.1, 2.2, 1.4, 0.55, 8.3, False, color)
    x += 1.68
add_paragraphs(slide, [
    ("One active claim per claimant/item. ", "Generated nullable unique keys in MySQL enforce it; rejected and cancelled claims can be resubmitted."),
    ("Claim state machine. ", "PENDING → UNDER_REVIEW / ADDITIONAL_INFO_REQUESTED → APPROVED or REJECTED, with reasons and append-only history; claimant responses are appended, not overwritten."),
    ("Private evidence. ", "Up to 5 files (PNG, JPEG, PDF), 5 MiB each, content-sniffed, opaque keys, separate private directory, no-store downloads for owner/admin only."),
    ("Approval ≠ collection. ", "Only approval sets RESERVED_FOR_COLLECTION; only a completed handover sets RETURNED. Conflict-of-interest rules forbid self-review and require a different administrator to confirm collection."),
    ("Custody trail. ", "Append-only custody events carry arrangement, storage location, custodian and notes; availability changes require a reason."),
    ("Handover. ", "One non-cancelled/completed handover per item in MySQL; cancel keeps the reservation; completion updates item state, history and custody atomically."),
], 0.65, 3.08, 6.3, 3.85, size=10.4, spacing=6)
add_picture(slide, "09-admin-claims.png", 7.35, 3.05, 5.32, 3.55, shadow=CORAL, frame=NAVY)
add_text(slide, "Admin claims workspace · real screenshot", 7.35, 6.68, 5.32, 0.22, 8.5, True, MUTED, align=PP_ALIGN.CENTER)
add_notes(slide,
    "[4:25–5:00] Claims are where privacy matters most. A claimant submits private details and evidence files, which are stored outside MySQL and only readable by the claimant "
    "and administrators. The database enforces one active claim per claimant and item. Approval reserves the item, but it does not hand it over: a separate, different administrator "
    "must complete the handover, which atomically marks the item returned and appends a custody event. That separation of duties is enforced in the service layer with conflict-of-interest checks.")

# ---------------------------------------------------------------------------
# 10. Admin workspace, notifications & analytics
# ---------------------------------------------------------------------------
slide = base_slide("09 · Administration", "Admin workspace, live notifications and analytics", 10)
add_paragraphs(slide, [
    ("Moderation, claims, matches. ", "Queue filters, detail drawers, score breakdowns and reasoned decisions with review history and audit rows."),
    ("Handovers, safekeeping, accounts. ", "Schedule/cancel/complete collection; custody events and availability; account search, staff role grants, suspension and affiliation verification."),
    ("Reference data & audit. ", "Categories, campus locations and storage locations are managed, not hard-coded; the audit log is filterable by action, resource, actor and date."),
    ("WebSocket notifications. ", "STOMP at /api/v1/ws, /user/queue/notifications; persisted in the inbox first, pushed after commit, dedupe key per recipient and logical event; polling remains a fallback."),
    ("Analytics. ", "Seven read-only SQL aggregate endpoints drive eight metric cards and five Chart.js panels, each with an empty state and a <details> data table."),
], 0.65, 1.95, 6.25, 4.5, size=11.4, spacing=9)
add_picture(slide, "03-admin-analytics-charts.png", 7.1, 1.85, 5.58, 3.85, shadow=CORAL, frame=NAVY)
add_picture(slide, "08-admin-moderation.png", 7.1, 5.78, 2.7, 1.15, shadow=None, frame=NAVY, pad=0.04, offset=0)
add_picture(slide, "10-admin-handovers.png", 9.95, 5.78, 2.7, 1.15, shadow=None, frame=NAVY, pad=0.04, offset=0)
add_notes(slide,
    "[5:00–5:30] The administrator and staff workspace covers the whole operational loop: moderation, claims, match review, handovers, safekeeping, accounts with affiliation "
    "verification, reference data, analytics and audit. Notifications are stored in the inbox in the same transaction as the event, with a dedupe key, and then pushed over STOMP "
    "after commit; if the socket is unavailable the SPA still polls. Analytics are read-only SQL aggregates and Chart.js panels; each chart also exposes its data as a table, which "
    "helps accessibility and lets you inspect the exact numbers.")

# ---------------------------------------------------------------------------
# 11. Security
# ---------------------------------------------------------------------------
slide = base_slide("10 · Security", "Security and privacy controls", 11)
security_cards = [
    ("Sessions", "BCrypt cost 12; 15-minute HS256 JWT in HttpOnly, SameSite=Strict cookie (Secure in production); logout revokes the token id; no tokens in web storage."),
    ("CSRF guard", "XSRF-TOKEN cookie + X-XSRF-TOKEN header; CookieCsrfGuardFilter runs before Spring's CsrfFilter. Explicit Authorization-header clients are exempt."),
    ("Access control", "USER / STAFF / ADMIN roles; ownership checks; conflict-of-interest guards for claim review, match self-review and handover completion."),
    ("Inputs & errors", "Bean Validation + DB CHECK constraints; content-sniffed uploads (5 × 5 MiB photos, 5 × 5 MiB evidence); JSON error envelope; no stack traces."),
    ("Privacy", "Public views exclude private identifiers, evidence, reviewer notes and affiliation data; evidence downloads are no-store and owner/admin only."),
    ("Secrets", "JWT key, bootstrap secret and DB credentials come from environment variables; .env is ignored; .env.example/.env.production.example hold placeholders only."),
]
for index, (heading, body) in enumerate(security_cards):
    col = index % 3
    row = index // 3
    add_card(slide, 0.65 + col * 4.04, 1.85 + row * 1.75, 3.84, 1.55, heading, body, PAPER,
             [COBALT, CORAL, LAVENDER, LIME, MINT, CORAL][index], heading_size=13.5, body_size=9.8)
add_rect(slide, 0.65, 5.55, 12.0, 1.12, CORAL, line=NAVY, radius=0.06)
add_text(slide, "Found during the production smoke test", 0.85, 5.66, 5.0, 0.28, 11.5, True, NAVY, DISPLAY)
add_text(slide, "Spring Security 7's OAuth2 resource-server CSRF matcher exempted any request its bearer-token resolver could authenticate — and our resolver also reads the HttpOnly JWT cookie, so signed-in browser mutations skipped CSRF. Fixed with CookieCsrfGuardFilter and a regression test in AuthIntegrationTest.",
         0.85, 5.96, 11.6, 0.62, 10.2, True, NAVY)
add_notes(slide,
    "[5:30–6:05] Security is layered: BCrypt hashing, short-lived JWT in an HttpOnly cookie, token revocation, RBAC with conflict-of-interest guards, validation and a consistent "
    "error envelope, plus private evidence separation. I want to highlight one real finding: while verifying the production bundle we discovered that Spring Security 7's OAuth2 "
    "resource-server configuration exempted from CSRF any request its bearer-token resolver could authenticate. Because our resolver also reads the HttpOnly JWT cookie, every "
    "signed-in browser mutation was skipping CSRF — a regression test confirmed a wrong token was accepted. We added CookieCsrfGuardFilter to enforce the cookie/header pair for "
    "browser requests before Spring's own CSRF filter, and added a regression test. That is exactly why we test the built artifact, not just unit tests.")

# ---------------------------------------------------------------------------
# 12. Frontend experience
# ---------------------------------------------------------------------------
slide = base_slide("11 · User experience", "A polished, accessible single-page frontend", 12)
add_paragraphs(slide, [
    ("22 views across 24 routes. ", "Public board, item detail, login/register, report create/edit, user desk (reports, matches, claims, handovers, notifications, profile) and a complete admin workspace."),
    ("2026 editorial redesign. ", "Navy, cream, cobalt, coral, lime and lavender; Bricolage Grotesque, Instrument Serif and DM Sans served locally; local documentary photography with credits."),
    ("State handling. ", "Shared loading blocks, empty states, error notices, toasts, pagination and filters; analytics period changes show loading and error handling."),
    ("Accessibility. ", "Skip link, focus styles, labels and aria on icons, reduced-motion support, drawer dialogs with role=dialog, aria-modal, Escape and focus restoration."),
    ("Charts that explain themselves. ", "Every Chart.js panel has an empty state and a <details> data table; match cards show the top three factors by points with decimal scores."),
    ("Tested. ", "53 Vitest tests across 12 files cover timezone round-trips, auth state, CSRF/API errors, cancel behaviour, partial photo upload, chart states and match display; vue-tsc and Vite build pass."),
], 0.65, 1.95, 6.3, 4.75, size=10.9, spacing=7.5)
add_picture(slide, "15-user-desk-welcome.png", 7.2, 1.85, 5.45, 3.55, shadow=CORAL, frame=NAVY)
add_picture(slide, "16-user-matches-cards.png", 7.2, 5.5, 5.45, 1.15, shadow=None, frame=NAVY, pad=0.04, offset=0)
add_text(slide, "Real screenshots: signed-in desk and match cards with top factors", 7.2, 6.72, 5.45, 0.2, 8, True, MUTED, align=PP_ALIGN.CENTER)
add_notes(slide,
    "[6:05–6:35] The frontend was fully redesigned in this phase and covers every workflow. Two engineering fixes worth mentioning: the report edit screen used to convert "
    "UTC timestamps to the browser's local wall clock incorrectly, so editing a report outside UTC could silently shift the time; it now round-trips the exact instant and keeps "
    "the original value when the field is untouched, covered by UTC+3 and UTC-5 tests. We also added empty states and data tables to charts, dialog semantics and Escape/focus handling "
    "to drawers, and a Vitest suite. The two screenshots are from the running app on 21 December.")

# ---------------------------------------------------------------------------
# 13. Testing & verification
# ---------------------------------------------------------------------------
slide = base_slide("12 · Verification", "Tested at every layer — current tree, 21 Dec 2026", 13)
stat_cards = [
    ("120", "backend tests", "77 integration · 43 unit\n0 failures · 0 skipped", NAVY, WHITE),
    ("19", "database checks", "schema, seeds, constraints\n+ 7 orphan FK probes rejected", COBALT, WHITE),
    ("45", "frontend tests", "9 Vitest files\n+ typecheck + production build", LAVENDER, NAVY),
    ("72/72", "E2E scenarios", "fresh isolated DB via Vite proxy\nscript + report committed", LIME, NAVY),
]
for index, (value, label, detail, fill, color) in enumerate(stat_cards):
    x = 0.65 + index * 3.05
    add_rect(slide, x, 1.85, 2.86, 1.62, fill, line=NAVY, radius=0.08)
    add_text(slide, value, x + 0.18, 1.94, 2.5, 0.62, 34, True, color, DISPLAY)
    add_text(slide, label.upper(), x + 0.18, 2.58, 2.5, 0.25, 9.5, True, color)
    add_text(slide, detail, x + 0.18, 2.86, 2.55, 0.52, 8.3, False, color)
add_paragraphs(slide, [
    ("Backend coverage. ", "Auth + CSRF (incl. cookie-authenticated mutations), RBAC, reports, images, claims/evidence, safekeeping, handovers, matching (thresholds, weights, DEFAULT vs uploads, duplicate cap, concurrency), notifications REST + WebSocket, analytics/audit, SPA shell/health, DB foundation."),
    ("Regression tests for this phase. ", "H-1 timezone round-trips, H-2 API config, M-1…M-4 frontend fixes, CSRF guard bypass, settings refresh, image pixel limits, bounded cache, 5-photo race, recompute retry/recovery, symmetry swap."),
    ("Real-browser checks. ", "Chromium: guest home, admin login, POST /notifications/read-all → 200, analytics 5 charts + 5 data tables, dialog role/aria-modal/Escape/focus, logout, user login; no console errors beyond the expected guest 401 probe."),
    ("Interactive API docs. ", "Generated OpenAPI 3.1 at /v3/api-docs and Swagger UI at /swagger-ui/index.html (97 operations, 79 paths, infrastructure routes hidden); API auth/CSRF unchanged."),
    ("Evidence in repo. ", "docs/testing/e2e/ (script, 72/72 report, output) · docs/testing/screenshots/final-2026-12-21/ (21 fresh screenshots) · TEST_REPORT.md with per-class counts and bug log."),
], 0.65, 3.72, 12.0, 3.1, size=10.2, spacing=6.5)
add_notes(slide,
    "[6:35–7:10] On 21 December we re-ran everything on the final tree. Backend: 120 tests, all passing - 77 integration tests across 15 Spring Boot test classes and 43 unit tests, including the new OpenAPI/Swagger checks. "
    "Database: 23 static migration checks, plus live probes showing orphans are rejected by MySQL. Frontend: 53 Vitest tests, type-check and production build. End-to-end: all 72 "
    "scenarios passed against a freshly migrated, demo-seeded isolated database, including the new CSRF enforcement and asynchronous matching. We also drove the app in a real "
    "Chromium browser and captured 21 fresh screenshots. The API also exposes generated OpenAPI 3.1 docs at /v3/api-docs and Swagger UI at /swagger-ui/index.html, covered by two new integration tests. The Test Report lists every class and the bug log; nothing in this deck is an unexecuted claim.")

# ---------------------------------------------------------------------------
# 14. Deployment
# ---------------------------------------------------------------------------
slide = base_slide("13 · Operations", "Deployment: one image, one origin, persistent data", 14)
# diagram
add_box_text(slide, 0.65, 1.95, 2.1, 0.9, "Browser\nHTTPS", fill=NAVY, color=WHITE, size=12)
add_arrow_shape(slide, 2.8, 2.25, 0.28, 0.3)
add_box_text(slide, 3.12, 1.95, 2.15, 0.9, "Railway edge\nTLS 1.3 · HSTS · wss://", fill=LAVENDER, color=NAVY, size=10.5, line=NAVY)
add_arrow_shape(slide, 5.32, 2.25, 0.28, 0.3)
add_box_text(slide, 5.65, 1.86, 3.2, 1.08, "app service (single image)\nSpring Boot 4.2 + built Vue SPA\n/healthz · entrypoint drops to app", fill=COBALT, color=WHITE, size=10.5)
add_arrow_shape(slide, 8.9, 2.25, 0.28, 0.3)
add_box_text(slide, 9.23, 1.86, 3.4, 1.08, "MySQL (Railway)\nFlyway V1–V16 on startup\nprivate · mysql.railway.internal", fill=NAVY, color=WHITE, size=10.2)
add_box_text(slide, 5.65, 3.18, 3.2, 0.62, "Volume /data: report-images · private-evidence", fill=LIME, color=NAVY, size=9.3, line=NAVY)
add_box_text(slide, 0.65, 3.18, 4.65, 0.62, "Railway live · final-submission d25e245 · Dockerfile", fill=CREAM, color=NAVY, size=9.6, line=NAVY)
add_paragraphs(slide, [
    ("Reproducible image. ", "Dockerfile: node:24 builds the SPA → Maven packages the API with migrations → eclipse-temurin:21-jre serves both; docker-entrypoint.sh fixes /data ownership, then drops to user app; PORT honoured."),
    ("Production checklist built in. ", "COOKIE_SECURE=true, FRONTEND_ORIGIN = public HTTPS origin, new JWT/DB/bootstrap secrets, admin bootstrap once then cleared, no demo data, persistent volume, /healthz."),
    ("Live on Railway (22 Dec 2026). ", "https://app-production-5fd7a090.up.railway.app — one app service + private MySQL + /data volume; Flyway V1–V16; 105/105 main + 14/14 after restart; real-browser login/CSRF, wss:// STOMP push, 5 charts + 5 tables, item photo, admin claims."),
    ("Self-hosted bundle too. ", "compose.prod.yaml + Caddy 2.10 HTTPS + named volumes, verified locally on 21 Dec 2026 (fresh volume, auth/CSRF, photo upload, restart persistence); the Caddy profile was not run on a public VPS."),
], 0.65, 4.05, 7.3, 2.75, size=10.2, spacing=6.5)
add_picture(slide, "04-admin-analytics-charts-lower.png", 8.25, 4.02, 4.42, 2.55, shadow=CORAL, frame=NAVY)
add_notes(slide,
    "[7:10–7:45] For deployment, we packaged the whole app into one Docker image: Node builds the SPA, Maven builds the Spring Boot jar, and a slim Java 21 runtime serves both "
    "from one origin. The entrypoint prepares the root-owned /data volume directories and drops to the non-root app user. The app is live on Railway at "
    "https://app-production-5fd7a090.up.railway.app: one app service, a separate private MySQL service, a persistent volume at /data, and Railway's HTTPS edge with TLS and HSTS. "
    "We verified the live URL end to end: 105 checks before restart and 14 after a service restart with no data loss, plus real-browser login and CSRF, live WebSocket notifications, "
    "analytics charts and data tables, the item photo page, and admin claims. A self-hosted compose.prod.yaml + Caddy bundle is also included and was verified locally.")

# ---------------------------------------------------------------------------
# 15. Team contributions & challenges
# ---------------------------------------------------------------------------
slide = base_slide("14 · Team", "Team contributions & what we had to solve", 15)
# contributions panel
add_rect(slide, 0.65, 1.85, 6.0, 4.95, CREAM, line=NAVY, radius=0.05)
add_text(slide, "Contributions", 0.85, 1.98, 5.6, 0.32, 15, True, NAVY, DISPLAY)
contrib = [
    ("Chaima Abouhas", "Team lead · backend, matching engine, reports, claims, handovers, notifications, security, integration and final reliability fixes.", "20 + 10", COBALT),
    ("Bouchra Ouakili", "Requirements analysis, SRS, architecture, database design/ERD, API reference and technical documentation.", "13", LAVENDER),
    ("Ilyass Ougaaddi", "Frontend development, 2026 editorial redesign, navigation, API integration, dashboards, photography and presentation assets.", "12", LIME),
    ("Ghita Sadek", "Testing and QA: integration/regression coverage, defect tracking, test report, reliability evidence and screenshot verification.", "11", CORAL),
]
y = 2.42
for name, body, count, accent in contrib:
    add_rect(slide, 0.85, y, 0.09, 0.9, accent, shape=MSO_SHAPE.RECTANGLE)
    add_text(slide, name, 1.05, y + 0.02, 3.6, 0.26, 11.8, True, NAVY, DISPLAY)
    add_text(slide, f"{count} commits", 4.75, y + 0.05, 1.65, 0.24, 9, True, MUTED, align=PP_ALIGN.RIGHT)
    add_text(slide, body, 1.05, y + 0.29, 5.35, 0.62, 8.6, False, SOFT)
    y += 1.03
add_text(slide, "56 team-phase commits (20 / 13 / 12 / 11) plus finalization commits by Chaima under the local chaimae101 identity. Four-member authorship was recorded with an approved history rewrite; origin/main is not yet force-pushed.", 0.85, 6.6, 5.6, 0.22, 7.3, False, MUTED)
# challenges cards
challenges = [
    ("CSRF bypass in Spring Security 7", "Cookie JWT resolved as a bearer token exempted browser requests; fixed with CookieCsrfGuardFilter + regression test."),
    ("Timezone drift on report edit", "UTC stored, local input shown; fixed round-trip and preserved original instant (UTC+3 / UTC-5 tests)."),
    ("Stale matching after settings changes", "Configuration signature + reconciliation; weights in fingerprint; thresholds apply immediately."),
    ("Recompute reliability", "Bounded async worker with retries, periodic repair and batched reads — no more second connection per request."),
    ("Fresh-clone test database", "Compose test-db-init creates lost_found_test automatically; test-only storage keeps live data untouched."),
]
y = 1.85
for index, (heading, body) in enumerate(challenges):
    add_card(slide, 6.95, y, 5.7, 0.9, heading, body, PAPER, [CORAL, COBALT, LIME, LAVENDER, MINT][index], heading_size=11.5, body_size=8.4)
    y += 0.98
add_notes(slide,
    "[7:45–8:25] A quick word on the team. The original 56 commits are distributed 20, 13, 12 and 11 across the four members by responsibility: backend and integration, "
    "requirements/database/design, frontend, and QA. In this final phase, Chaima carried the additional finalization commits under the local chaimae101 identity for bug fixes, tests, docs and "
    "deployment preparation. On the right are the hardest problems we faced. The CSRF bypass is the most important: without checking the built production image we would never have "
    "seen it. Equally important were the timezone round-trip, matching staleness after settings changes, recompute reliability, and making the test database work on a fresh clone.")

# ---------------------------------------------------------------------------
# 16. Conclusion & roadmap
# ---------------------------------------------------------------------------
slide = prs.slides.add_slide(prs.slide_layouts[6])
slide.background.fill.solid()
slide.background.fill.fore_color.rgb = NAVY
add_rect(slide, 9.2, -1.0, 5.6, 5.6, NAVY_2, shape=MSO_SHAPE.OVAL)
add_text(slide, "WHERE WE ARE", 0.8, 0.7, 8, 0.3, 12, True, LIME)
add_text(slide, "Delivered, verified —\nand honest about what is next.", 0.76, 1.1, 9.6, 1.6, 32, True, WHITE, DISPLAY)
add_paragraphs(slide, [
    ("Delivered. ", "Full-stack lost & found desk: 97 API routes, 33-table schema, rules-v3 photo + text matching, claims/evidence, custody, handovers, notifications, analytics, audit, and a redesigned accessible SPA."),
    ("Verified. ", "120 backend tests, 23 DB checks, 53 frontend tests, 72/72 E2E scenarios (21 Dec; script updated), real browser checks and 21 fresh screenshots; live on Railway: 105/105 main + 14/14 after-restart cloud checks over public HTTPS."),
    ("Shipped. ", "Reproducible tests, corrected SRS/design/API/test docs, rebuilt presentation, single-image Docker deployment live at https://app-production-5fd7a090.up.railway.app with private MySQL, /data volume and HTTPS; self-hosted Caddy bundle verified locally."),
    ("Next. ", "Git remote alignment with explicit authorization; perceptual duplicate-image hashing; broader browser automation in CI; further matching heuristic tuning; custom domain / paid plan for long-term hosting."),
], 0.8, 2.95, 7.6, 3.25, size=11.2, color=RGBColor(0xDD, 0xE2, 0xF2), spacing=8, bold_color=LIME)
add_text(slide, "Questions?", 0.8, 6.35, 6, 0.6, 28, True, LIME, DISPLAY)
add_text(slide, "Report it  ·  Find it  ·  Claim it  ·  Get it back", 7.0, 6.55, 5.5, 0.35, 12.5, True, WHITE, align=PP_ALIGN.RIGHT)
add_footer(slide, 16, dark=True)
add_notes(slide,
    "[8:25–9:00 + Q&A] To conclude: the system is complete end to end and verified on the current tree - 120 backend tests, 23 database checks, 53 frontend tests, 72 end-to-end (21 Dec; script updated) "
    "scenarios, fresh browser evidence, and a live public Railway deployment at https://app-production-5fd7a090.up.railway.app with 105/105 main and 14/14 after-restart cloud checks. "
    "What remains is Git remote alignment with explicit authorization, perceptual duplicate hashing, broader browser automation, heuristic tuning, and a custom domain or paid plan for long-term hosting. "
    "Thank you — we are happy to take questions on architecture, database keys, security, matching, testing, or team contributions.")

prs.save(OUTPUT)

# Report media counts so the rebuild can be verified from the command line.
media = [shape for slide in prs.slides for shape in slide.shapes if shape.shape_type == 13]
print(f"Wrote {OUTPUT} with {len(prs.slides)} slides, {len(media)} pictures, "
      f"{sum(1 for s in prs.slides if s.has_notes_slide and s.notes_slide.notes_text_frame.text.strip())} note slides")
