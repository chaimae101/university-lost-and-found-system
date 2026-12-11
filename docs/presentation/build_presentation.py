"""Build the course presentation for The Found Desk.

Run from the repository root:
    python docs/presentation/build_presentation.py
"""

from pathlib import Path

from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_CONNECTOR, MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Inches, Pt

OUTPUT = Path(__file__).with_name("The_Found_Desk_Presentation.pptx")

PAPER = RGBColor(0xF6, 0xF1, 0xE7)
PAPER_RAISED = RGBColor(0xFB, 0xF8, 0xF1)
INK = RGBColor(0x1F, 0x2A, 0x24)
INK_SOFT = RGBColor(0x3C, 0x46, 0x3F)
FOREST = RGBColor(0x17, 0x33, 0x27)
FOREST_LIGHT = RGBColor(0x24, 0x4C, 0x3A)
AMBER = RGBColor(0xC9, 0x82, 0x2F)
AMBER_SOFT = RGBColor(0xF2, 0xDF, 0xBD)
LINE = RGBColor(0xD8, 0xCF, 0xBF)
MUTED = RGBColor(0x6D, 0x71, 0x68)
DANGER = RGBColor(0xA6, 0x47, 0x35)
GREEN_SOFT = RGBColor(0xDE, 0xEA, 0xDF)

prs = Presentation()
prs.slide_width = Inches(13.333)
prs.slide_height = Inches(7.5)

display_font = "Georgia"
body_font = "Calibri"


def new_slide(title=None, eyebrow=None):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    background = slide.background
    background.fill.solid()
    background.fill.fore_color.rgb = PAPER
    if eyebrow:
        add_text(slide, eyebrow.upper(), 0.65, 0.35, 10, 0.35, 12, True, AMBER, body_font)
    if title:
        add_text(slide, title, 0.65, 0.7, 11.8, 0.9, 34, True, FOREST, display_font)
        bar = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, Inches(0.67), Inches(1.62), Inches(1.1), Inches(0.05))
        bar.fill.solid()
        bar.fill.fore_color.rgb = AMBER
        bar.line.fill.background()
    return slide


def add_text(slide, text, x, y, w, h, size=18, bold=False, color=INK, font=body_font, align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP):
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.clear()
    tf.word_wrap = True
    tf.vertical_anchor = anchor
    p = tf.paragraphs[0]
    p.alignment = align
    run = p.add_run()
    run.text = text
    run.font.name = font
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.color.rgb = color
    return box


def add_bullets(slide, items, x, y, w, h, size=17, color=INK_SOFT, spacing=8):
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.clear()
    tf.word_wrap = True
    for index, item in enumerate(items):
        p = tf.paragraphs[0] if index == 0 else tf.add_paragraph()
        p.space_after = Pt(spacing)
        p.line_spacing = 1.12
        run = p.add_run()
        run.text = f"•  {item}"
        run.font.name = body_font
        run.font.size = Pt(size)
        run.font.color.rgb = color
    return box


def add_card(slide, x, y, w, h, heading, body, fill=PAPER_RAISED, accent=AMBER):
    card = slide.shapes.add_shape(MSO_SHAPE.ROUNDED_RECTANGLE, Inches(x), Inches(y), Inches(w), Inches(h))
    card.fill.solid()
    card.fill.fore_color.rgb = fill
    card.line.color.rgb = LINE
    card.line.width = Pt(1)
    card.adjustments[0] = 0.06
    stripe = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, Inches(x), Inches(y), Inches(w), Inches(0.06))
    stripe.fill.solid()
    stripe.fill.fore_color.rgb = accent
    stripe.line.fill.background()
    add_text(slide, heading, x + 0.25, y + 0.22, w - 0.5, 0.4, 18, True, FOREST, display_font)
    add_text(slide, body, x + 0.25, y + 0.72, w - 0.5, h - 0.9, 13, False, INK_SOFT, body_font)
    return card


def add_notes(slide, text):
    slide.notes_slide.notes_text_frame.text = text


def add_footer(slide, number):
    add_text(slide, "The Found Desk · University Lost and Found", 0.65, 7.07, 8, 0.25, 9, False, MUTED)
    add_text(slide, str(number), 12.35, 7.07, 0.4, 0.25, 9, False, MUTED, align=PP_ALIGN.RIGHT)


def add_box(slide, x, y, w, h, text, fill=FOREST, color=PAPER, size=13, bold=True):
    box = slide.shapes.add_shape(MSO_SHAPE.ROUNDED_RECTANGLE, Inches(x), Inches(y), Inches(w), Inches(h))
    box.fill.solid()
    box.fill.fore_color.rgb = fill
    box.line.color.rgb = fill
    box.adjustments[0] = 0.08
    tf = box.text_frame
    tf.clear()
    tf.word_wrap = True
    tf.vertical_anchor = MSO_ANCHOR.MIDDLE
    p = tf.paragraphs[0]
    p.alignment = PP_ALIGN.CENTER
    run = p.add_run()
    run.text = text
    run.font.name = body_font
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.color.rgb = color
    return box


def add_arrow(slide, x1, y1, x2, y2, color=AMBER):
    connector = slide.shapes.add_connector(
        MSO_CONNECTOR.STRAIGHT, Inches(x1), Inches(y1), Inches(x2), Inches(y2)
    )
    connector.line.color.rgb = color
    connector.line.width = Pt(2)
    return connector


# 1. Title
slide = prs.slides.add_slide(prs.slide_layouts[6])
slide.background.fill.solid()
slide.background.fill.fore_color.rgb = FOREST
add_text(slide, "THE FOUND DESK", 0.85, 1.3, 11.5, 0.6, 18, True, AMBER, body_font)
add_text(slide, "University Lost and Found\nManagement System", 0.85, 1.9, 10.8, 2.2, 44, True, PAPER, display_font)
add_text(
    slide,
    "A privacy-minded notice desk with explainable matches, documented custody, and verified collection.",
    0.9,
    4.3,
    9.8,
    1.1,
    19,
    False,
    RGBColor(0xE8, 0xE1, 0xD2),
)
add_text(slide, "Course project · Version 1.0 · 2026-12-11", 0.9, 6.25, 8, 0.4, 13, False, AMBER_SOFT)
add_text(slide, "Vue 3  ·  Spring Boot 4 / Java 21  ·  MySQL 8.4", 0.9, 6.65, 9, 0.35, 12, False, RGBColor(0xCF, 0xC7, 0xB6))
add_notes(slide, "Introduce the product as a campus property desk, not a generic admin template. Emphasise public discovery vs private evidence.")
add_footer(slide, 1)

# 2. Problem and goals
slide = new_slide("The campus problem", "01 · Motivation")
add_bullets(
    slide,
    [
        "Lost and found notices are scattered across chat groups, bulletin boards, and spreadsheets.",
        "Ownership claims need private evidence, not public descriptions.",
        "A match suggestion is advice; it must never approve a claim or release an item.",
        "Physical custody and handover need an audit trail, not an informal chat.",
        "Campus policy must be configurable: categories, locations, storage, thresholds.",
    ],
    0.75,
    1.95,
    7.5,
    3.6,
    18,
)
add_card(slide, 8.65, 1.95, 3.9, 2.0, "Goal", "One calm place to browse, claim, review, collect, and audit — with public and private facts separated.", GREEN_SOFT)
add_card(slide, 8.65, 4.2, 3.9, 2.0, "Principle", "Persist first, explain every decision, and let MySQL enforce the invariants that concurrency can break.", PAPER_RAISED, AMBER)
add_notes(slide, "Frame the problem with real campus friction. The key design principle is separation of concerns: discovery, ownership, custody, collection.")
add_footer(slide, 2)

# 3. Scope and roles
slide = new_slide("Scope and actors", "02 · Requirements")
roles = [
    ("Guest", "Browse public notices, search/filter, register or sign in."),
    ("Registered user", "Post lost/found notices, view own matches, submit private claims, track notifications."),
    ("Claimant", "Provide ownership evidence, respond to information requests, see collection details."),
    ("Administrator / staff", "Moderate, review claims/matches, manage custody, schedule/complete handovers, inspect analytics/audit."),
]
for index, (role, text) in enumerate(roles):
    y = 1.95 + index * 1.05
    add_box(slide, 0.75, y, 2.35, 0.72, role, FOREST if index % 2 == 0 else FOREST_LIGHT)
    add_text(slide, text, 3.35, y + 0.06, 8.9, 0.7, 15, False, INK_SOFT)
add_text(slide, "A finder and a claimant are activities, not separate account types.", 0.75, 6.25, 11.8, 0.4, 13, True, AMBER)
add_notes(slide, "Mention that a user can be both finder and claimant over time. Administrators cannot review conflicts of interest.")
add_footer(slide, 3)

# 4. Architecture
slide = new_slide("Three-tier architecture", "03 · Design")
add_box(slide, 0.75, 2.15, 3.25, 1.1, "Vue 3 + TypeScript SPA\nREST + STOMP client", AMBER, FOREST)
add_box(slide, 4.65, 1.7, 4.1, 1.0, "Spring Security\nJWT cookie · CSRF · roles · CORS", FOREST_LIGHT)
add_box(slide, 4.65, 3.0, 4.1, 1.25, "Domain services\nreports · matching · claims\nsafekeeping · handovers · notifications", FOREST_LIGHT)
add_box(slide, 4.65, 4.55, 4.1, 0.85, "Analytics & audit\nread-only SQL", FOREST_LIGHT)
add_box(slide, 9.45, 2.1, 3.1, 1.0, "MySQL 8.4 / InnoDB\nFlyway V1–V8", FOREST)
add_box(slide, 9.45, 3.65, 3.1, 0.9, "Private evidence\nlocal provider (dev)", PAPER_RAISED, FOREST, 12)
add_box(slide, 9.45, 4.9, 3.1, 0.75, "STOMP broker\n/user/queue", PAPER_RAISED, FOREST, 12)
add_arrow(slide, 4.0, 2.7, 4.65, 2.2)
add_arrow(slide, 4.0, 2.8, 4.65, 3.5)
add_arrow(slide, 8.75, 3.6, 9.45, 3.2)
add_arrow(slide, 8.75, 4.9, 9.45, 4.25, FOREST_LIGHT)
add_arrow(slide, 8.75, 3.35, 9.45, 5.25, FOREST_LIGHT)
add_text(slide, "No server-rendered templates. JSON over /api/v1. The browser never stores the JWT.", 0.75, 6.0, 11.8, 0.5, 13, False, MUTED)
add_notes(slide, "Walk left to right. Controllers validate transport; services own transactions, state machines, and permissions; repositories use explicit SQL.")
add_footer(slide, 4)

# 5. Data model
slide = new_slide("Data model and invariants", "04 · Database")
add_bullets(
    slide,
    [
        "31 application tables · 53 foreign-key links · 103 indexes · 28 CHECK constraints.",
        "Separate histories: report publication, lost recovery, found availability, custody, claim, responses, match review, handover, audit.",
        "Generated nullable unique keys enforce one active claim and one non-cancelled/completed handover.",
        "Immutable match snapshots are keyed by pair + algorithm version + SHA-256 public-input fingerprint.",
        "Notifications reference exactly one report, claim, or suggestion; private evidence never enters SQL as bytes.",
    ],
    0.75,
    1.95,
    11.8,
    3.7,
    17,
)
add_card(slide, 0.75, 5.55, 3.7, 1.1, "Approval ≠ collection", "Reservation is a claim decision; RETURNED is a handover fact.", GREEN_SOFT)
add_card(slide, 4.7, 5.55, 3.7, 1.1, "Current custody", "Latest append-only custody event owns arrangement, location, custodian.", PAPER_RAISED)
add_card(slide, 8.65, 5.55, 3.9, 1.1, "Concurrency", "MySQL keys plus conditional updates prevent double approval/scheduling/completion.", PAPER_RAISED, DANGER)
add_notes(slide, "Show how the schema reflects the domain. Emphasise that concurrency rules are enforced in MySQL, not only in Java.")
add_footer(slide, 5)

# 6. Core workflow
slide = new_slide("From notice to handover", "05 · Workflow")
steps = [
    ("1", "Report", "Lost/found notice with public and private facts."),
    ("2", "Moderate", "Publication state reviewed by an administrator."),
    ("3", "Match", "Explainable suggestion; never automatic approval."),
    ("4", "Claim", "Private evidence; one active claim per claimant/item."),
    ("5", "Review", "Reasoned decision; approval reserves the item."),
    ("6", "Schedule", "Approved claim; future collection appointment."),
    ("7", "Collect", "Different admin confirms return + custody event."),
]
x = 0.55
for index, (number, heading, body) in enumerate(steps):
    y = 2.0 if index % 2 == 0 else 3.55
    box = slide.shapes.add_shape(MSO_SHAPE.ROUNDED_RECTANGLE, Inches(x), Inches(y), Inches(1.65), Inches(1.15))
    box.fill.solid()
    box.fill.fore_color.rgb = FOREST if index < 5 else AMBER
    box.line.fill.background()
    box.adjustments[0] = 0.08
    add_text(slide, number, x + 0.1, y + 0.08, 0.35, 0.35, 14, True, AMBER_SOFT if index < 5 else FOREST, display_font)
    add_text(slide, heading, x + 0.08, y + 0.36, 1.5, 0.3, 15, True, PAPER, display_font)
    add_text(slide, body, x + 0.08, y + 0.7, 1.5, 0.4, 9, False, PAPER)
    x += 1.8
add_text(slide, "Public discovery → private ownership → documented custody → verified collection", 0.75, 5.45, 11.8, 0.5, 17, True, FOREST, display_font, PP_ALIGN.CENTER)
add_notes(slide, "Trace the end-to-end journey. Point out where privacy changes and where a different administrator is required.")
add_footer(slide, 6)

# 7. Matching
slide = new_slide("Explainable matching", "06 · Algorithm")
add_text(slide, "Score = category + title terms + public-description terms + time proximity + location", 0.75, 1.95, 11.8, 0.6, 19, True, FOREST, display_font)
factors = [
    ("Category", "30", "Same category"),
    ("Title", "25", "Weighted term overlap"),
    ("Description", "20", "Public keyword overlap"),
    ("Time", "15", "Closer event times score higher"),
    ("Location", "10", "Canonical or reported place"),
]
x = 0.75
for heading, value, body in factors:
    add_card(slide, x, 2.85, 2.25, 1.7, f"{heading}  +{value}", body, PAPER_RAISED, AMBER if heading == "Category" else LINE)
    x += 2.35
add_bullets(
    slide,
    [
        "Thresholds are configurable: default potential 45, strong 75; strong must exceed potential.",
        "Strength (POTENTIAL/STRONG) is separate from review (PENDING/CONFIRMED/DISMISSED).",
        "Snapshot fingerprints make re-evaluation traceable; older snapshots stay immutable.",
        "A confirmed match never approves a claim, reserves an item, or records a return.",
    ],
    0.75,
    4.85,
    11.8,
    1.7,
    15,
)
add_notes(slide, "Stress the separation between match advice and workflow authority. This is a key design decision in the report.")
add_footer(slide, 7)

# 8. Security/privacy
slide = new_slide("Privacy and security by design", "07 · Trust")
security = [
    ("Sessions", "BCrypt(12), 15-minute JWT in an HttpOnly cookie, revocation table."),
    ("Requests", "CSRF cookie/header, role checks, CORS allow-list, validated input."),
    ("Conflicts", "No self-review as claimant/report owner; handover conflict guards."),
    ("Evidence", "PNG/JPEG/PDF validation, opaque keys, no-store downloads, owner/admin only."),
    ("Public/private", "Public responses omit private identifiers, claim text, evidence, notes."),
    ("Live push", "JWT handshake; notifications saved before push; per-user destination."),
    ("Audit", "Append-only actor/action/resource/summary; no confidential evidence content."),
]
for index, (heading, body) in enumerate(security[:6]):
    col = index % 3
    row = index // 3
    add_card(
        slide,
        0.75 + col * 3.98,
        1.85 + row * 1.62,
        3.72,
        1.42,
        heading,
        body,
        PAPER_RAISED,
        AMBER if index % 2 == 0 else FOREST_LIGHT,
    )
add_card(
    slide,
    0.75,
    5.25,
    11.85,
    1.15,
    security[6][0],
    security[6][1],
    PAPER_RAISED,
    AMBER,
)
add_notes(slide, "Emphasise privacy: public browse is intentionally separate from private claim evidence and reviewer notes.")
add_footer(slide, 8)

# 9. Frontend
slide = new_slide("The Found Desk SPA", "08 · User experience")
add_bullets(
    slide,
    [
        "Warm paper surfaces, forest ink, one amber accent, editorial typography, restrained motion.",
        "Public: home/browse, item detail, login, register.",
        "Reports and user desk: create notice, my reports, matches, claims/evidence, collections, notifications.",
        "Admin: analytics, moderation, claim review, match review, handovers, safekeeping, audit.",
        "Reusable loading/empty/error/success states, toast host, pagination, filter chips.",
        "Responsive grids; drawer becomes a bottom sheet on narrow widths; reduced-motion support.",
    ],
    0.75,
    1.95,
    7.4,
    3.9,
    17,
)
mock = slide.shapes.add_shape(MSO_SHAPE.ROUNDED_RECTANGLE, Inches(8.45), Inches(1.85), Inches(4.15), Inches(4.5))
mock.fill.solid()
mock.fill.fore_color.rgb = PAPER_RAISED
mock.line.color.rgb = LINE
add_text(slide, "FD  THE FOUND DESK", 8.65, 2.0, 3.7, 0.3, 11, True, FOREST, display_font)
add_text(slide, "Lost something?\nLet the desk help.", 8.65, 2.45, 3.4, 0.9, 20, True, FOREST, display_font)
add_text(slide, "Search a name, colour, place…", 8.65, 3.45, 3.4, 0.35, 9, False, MUTED)
for row in range(2):
    for col in range(2):
        card = slide.shapes.add_shape(MSO_SHAPE.ROUNDED_RECTANGLE, Inches(8.65 + col * 1.85), Inches(4.0 + row * 1.05), Inches(1.7), Inches(0.9))
        card.fill.solid()
        card.fill.fore_color.rgb = GREEN_SOFT if col == 0 else AMBER_SOFT
        card.line.color.rgb = LINE
add_notes(slide, "Describe the approved visual direction and the page map. The mock panel is a stylised representation, not a screenshot.")
add_footer(slide, 9)

# 10. Analytics and audit
slide = new_slide("Operational visibility", "09 · Administration")
add_card(slide, 0.75, 1.9, 3.7, 2.1, "Overview", "Accounts, published reports, open/approved claims, scheduled/completed handovers, available/returned items.", GREEN_SOFT)
add_card(slide, 4.7, 1.9, 3.7, 2.1, "Breakdowns", "Reports by category/status, claims by status, collections by outcome.", PAPER_RAISED)
add_card(slide, 8.65, 1.9, 3.9, 2.1, "Activity", "Continuous 7–90 day UTC series: reports, claims, collections, matches; missing dates zero-filled.", PAPER_RAISED, AMBER)
add_card(slide, 0.75, 4.35, 5.85, 1.9, "Audit history", "Append-only timeline filtered by action, resource, actor, and inclusive dates. Actor display names joined for review.", PAPER_RAISED, FOREST_LIGHT)
add_card(slide, 6.85, 4.35, 5.7, 1.9, "Charts", "Chart.js line/bar/doughnut views backed by SQL aggregates; no client-computed authoritative totals.", GREEN_SOFT, AMBER)
add_notes(slide, "Explain that analytics are read-only and share the operational schema, avoiding a second reporting store for the course scope.")
add_footer(slide, 10)

# 11. Testing
slide = new_slide("Testing evidence", "10 · Verification")
add_text(slide, "54", 0.75, 1.95, 1.7, 1.2, 66, True, FOREST, display_font)
add_text(slide, "backend tests passed\n0 failures · 0 errors", 2.55, 2.15, 3.6, 0.9, 16, True, INK_SOFT)
add_text(slide, "15", 6.4, 1.95, 1.4, 1.2, 66, True, AMBER, display_font)
add_text(slide, "migration/design checks", 7.75, 2.35, 3.5, 0.5, 16, True, INK_SOFT)
add_text(slide, "✓", 0.75, 3.55, 0.5, 0.5, 28, True, GREEN_SOFT if False else FOREST)
add_bullets(
    slide,
    [
        "34 integration tests: auth/CSRF, reports, claims/evidence, safekeeping, handovers, matching, notifications REST + WebSocket, analytics, audit.",
        "11 unit tests: account rules and rule-based scoring.",
        "9 database foundation tests: schema, seeds, constraints, concurrent claim/handover keys.",
        "Frontend production build: vue-tsc + Vite, 2,376 modules.",
        "Browser-verified: register → report → moderate → claim → approve → schedule → complete, plus live toast.",
        "Bug found and fixed: CSRF cookie scoped too narrowly for the SPA.",
    ],
    0.75,
    3.35,
    11.8,
    3.0,
    15,
)
add_notes(slide, "Use the actual numbers. Mention that browser checks are manual and automated frontend E2E remains a gap.")
add_footer(slide, 11)

# 12. Challenges
slide = new_slide("Challenges and decisions", "11 · Engineering judgement")
challenges = [
    ("CSRF and the SPA", "The token cookie was scoped to /api/v1 and unreadable at /register. Fixed by scoping it to /, then rerunning all tests."),
    ("Separation of duties", "The first admin also owned the found report, so claim review was correctly blocked. Verified with a second admin."),
    ("Concurrency", "Generated nullable unique keys plus conditional updates ensure one active claim and one non-cancelled/completed handover."),
    ("Privacy boundaries", "Public report views, owner views, claim evidence, notifications, and audit each have distinct exposure rules."),
    ("Test integrity", "Manual UI fixtures polluted a shared schema; resetting the database restored clean-schema regression assumptions."),
]
for index, (heading, body) in enumerate(challenges):
    col = index % 2
    row = index // 2
    add_card(slide, 0.75 + col * 6.05, 1.85 + row * 1.55, 5.65, 1.35, heading, body, PAPER_RAISED, DANGER if index == 0 else AMBER)
add_notes(slide, "These are genuine issues encountered during implementation. They show verification and honest handling of failures.")
add_footer(slide, 12)

# 13. Deliverables
slide = new_slide("Repository and deliverables", "12 · Submission")
add_bullets(
    slide,
    [
        "frontend/ — Vue SPA, reusable components, routes, API client, auth/reference/toast stores, Chart.js analytics.",
        "backend/ — Spring Boot API, domain services, JDBC repositories, tests, Flyway integration.",
        "database/ — V1–V8 migrations, schema/seed snapshots, migration contract tests.",
        "docs/SRS/ — software requirements specification.",
        "docs/system-design/ — revised DFD/data proposal and design report with ERD, API summary, wireframes.",
        "docs/testing/ — test report, ≥15 functional cases, bug log, coverage gaps.",
        "docs/api/ — detailed REST/STOMP reference.",
        "docs/presentation/ — this deck and speaker notes.",
    ],
    0.75,
    1.95,
    11.8,
    3.9,
    16,
)
add_text(slide, "Private repository · secrets excluded · no public deployment claimed", 0.75, 6.15, 11.8, 0.4, 14, True, AMBER)
add_notes(slide, "Map the course deliverables to folders. Note that the repository is private and .env/secrets are excluded.")
add_footer(slide, 13)

# 14. Limitations and next steps
slide = new_slide("Limitations and next steps", "13 · Honest status")
add_bullets(
    slide,
    [
        "Automated frontend component/E2E tests and a committed screenshot pack.",
        "Tablet/phone verification and a formal keyboard/screen-reader audit.",
        "Archive/expiry automation and retention configuration.",
        "Generated OpenAPI contract and a complete API validation report.",
        "Cloud deployment: HTTPS, secure cookies, managed MySQL, private object storage, verified public URL.",
        "Partner contribution evidence and final topic/team confirmation.",
        "Horizontal scaling would require a STOMP broker relay or sticky sessions.",
    ],
    0.75,
    1.95,
    11.8,
    3.9,
    17,
)
add_card(slide, 0.75, 5.7, 11.8, 0.85, "Ready for the course demo", "The implemented flow is complete end-to-end: browse, report, match, claim, review, collect, notify, analyze, audit.", GREEN_SOFT)
add_notes(slide, "Be explicit about gaps. Do not claim deployment or automated frontend tests.")
add_footer(slide, 14)

# 15. Q&A
slide = prs.slides.add_slide(prs.slide_layouts[6])
slide.background.fill.solid()
slide.background.fill.fore_color.rgb = FOREST
add_text(slide, "THE FOUND DESK", 0.9, 1.3, 11, 0.5, 17, True, AMBER, body_font)
add_text(slide, "Questions & live demo", 0.9, 2.1, 11, 1.2, 48, True, PAPER, display_font)
add_text(
    slide,
    "Register → browse → report → match → claim → review → schedule → collect → notify → audit",
    0.95,
    4.1,
    11.3,
    0.7,
    18,
    False,
    RGBColor(0xE8, 0xE1, 0xD2),
)
add_text(slide, "Thank you.", 0.95, 5.8, 6, 0.6, 26, True, AMBER_SOFT, display_font)
add_notes(slide, "Offer the live demo route. Be ready to explain schema constraints, CSRF, conflict-of-interest rules, and the matching/claim separation.")
add_footer(slide, 15)

prs.save(OUTPUT)
print(f"Wrote {OUTPUT}")
