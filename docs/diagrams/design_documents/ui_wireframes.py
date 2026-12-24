"""Generate docs/diagrams/design_documents/ui_wireframes.{png,svg} plus one
PNG and one SVG per screen under docs/diagrams/design_documents/wireframes/.

Nine low-fidelity wireframes of implemented views. The layout, labels, route
names and actions were checked against frontend/src/views/*.vue,
components/AppHeader.vue, AccountTabs.vue, AdminTabs.vue and router/index.ts.
Sample records/scores are illustrative only and are labelled as such.
Run: python ui_wireframes.py
"""
from pathlib import Path
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch, Circle, Rectangle

OUT = Path(__file__).resolve().parent
INK = "#1F2A44"
MUTED = "#5B6578"
COBALT = "#2F5FD0"
LIME = "#D7F28A"
CORAL = "#FF8A7A"
AMBER = "#B45309"
GREEN = "#15803D"
RED = "#B42318"
BORDER = "#CBD5E1"
PALE = "#F8FAFC"
WHITE = "#FFFFFF"
plt.rcParams["font.family"] = "DejaVu Sans"


def rr(ax, x, y, w, h, fc=WHITE, ec=BORDER, lw=0.9, r=1.0, ls="-", z=2):
    p = FancyBboxPatch((x, y), w, h, boxstyle=f"round,pad=0,rounding_size={r}",
                       facecolor=fc, edgecolor=ec, linewidth=lw, linestyle=ls, zorder=z)
    ax.add_patch(p)
    return p


def tx(ax, x, y, s, size=6.6, color=INK, weight="normal", ha="left", va="center",
       style="normal", z=7, rotation=0):
    ax.text(x, y, s, fontsize=size, color=color, fontweight=weight, fontstyle=style,
            ha=ha, va=va, zorder=z, rotation=rotation, linespacing=1.18)


def btn(ax, x, y, w, h, text, kind="primary", size=6.3):
    if kind == "primary":
        fc, ec, tc = COBALT, COBALT, WHITE
    elif kind == "dark":
        fc, ec, tc = INK, INK, WHITE
    elif kind == "coral":
        fc, ec, tc = CORAL, CORAL, INK
    elif kind == "lime":
        fc, ec, tc = LIME, LIME, INK
    elif kind == "danger":
        fc, ec, tc = "#FFF1F0", "#F1A7A0", RED
    else:
        fc, ec, tc = WHITE, "#98A2B3", INK
    rr(ax, x, y, w, h, fc=fc, ec=ec, lw=0.9, r=min(1.0, h / 2), z=5)
    tx(ax, x + w / 2, y + h / 2, text, size=size, color=tc, weight="bold", ha="center", z=6)


def badge(ax, x, y, w, h, text, fc="#E8EEFF", ec=COBALT, tc=INK, size=5.7):
    rr(ax, x, y, w, h, fc=fc, ec=ec, lw=0.8, r=h / 2, z=6)
    tx(ax, x + w / 2, y + h / 2, text, size=size, color=tc, weight="bold", ha="center", z=7)


def field(ax, x, y, w, h, label, placeholder="", size=6.0, ph_size=6.2):
    """y = top of the label; draws label and input box below."""
    tx(ax, x, y, label, size=size, color=MUTED, weight="bold")
    by = y - 1.35 - h
    rr(ax, x, by, w, h, fc=WHITE, ec=BORDER, lw=0.9, r=0.75, z=4)
    if placeholder:
        tx(ax, x + 0.9, by + h / 2, placeholder, size=ph_size, color="#667085", style="italic", z=6)
    return by


def checkbox(ax, x, y, label, checked=True, size=6.0, w=1.8):
    rr(ax, x, y - 0.4, w, w, fc=COBALT if checked else WHITE, ec=COBALT, lw=0.9, r=0.3, z=6)
    if checked:
        tx(ax, x + w / 2, y + 0.5, "✓", size=6.0, color=WHITE, ha="center", weight="bold", z=7)
    tx(ax, x + w + 0.8, y + 0.55, label, size=size, color=INK, z=7)


def photo(ax, x, y, w, h, label="", fc="#E6ECF7", ec="#B6C2D9", label_size=6.0):
    rr(ax, x, y, w, h, fc=fc, ec=ec, lw=0.9, r=0.8, z=3)
    ax.plot([x + w * 0.10, x + w * 0.40, x + w * 0.60, x + w * 0.90],
            [y + h * 0.24, y + h * 0.58, y + h * 0.34, y + h * 0.66],
            color="#94A3B8", lw=1.1, zorder=4)
    ax.add_patch(Circle((x + w * 0.74, y + h * 0.76), min(w, h) * 0.08, facecolor="#CBD5E1",
                        edgecolor="none", zorder=4))
    if label:
        tx(ax, x + w / 2, y + h * 0.18, label, size=label_size, color="#475467", ha="center",
           style="italic", z=5)


def textarea(ax, x, y, w, h, placeholder, counter=None, size=6.2):
    rr(ax, x, y, w, h, fc=WHITE, ec=BORDER, lw=0.9, r=0.75, z=4)
    tx(ax, x + 0.9, y + h - 1.25, placeholder, size=size, color="#667085", style="italic",
       va="top", z=6)
    if counter:
        tx(ax, x + w - 0.8, y + 0.8, counter, size=5.2, color="#667085", ha="right", z=6)


def pill_input(ax, x, y, w, h, text, size=5.7, fc=WHITE):
    rr(ax, x, y, w, h, fc=fc, ec=BORDER, lw=0.8, r=min(1.0, h / 2), z=4)
    tx(ax, x + 0.8, y + h / 2, text, size=size, color="#475467", z=6)


def wrap_text(text, max_chars):
    lines, cur = [], ""
    for word in text.split():
        candidate = word if not cur else f"{cur} {word}"
        if cur and len(candidate) > max_chars:
            lines.append(cur)
            cur = word
        else:
            cur = candidate
    if cur:
        lines.append(cur)
    return lines


def panel_base(ax, num, title, route, role, nav="guest", active=None):
    ax.set_xlim(0, 100)
    ax.set_ylim(0, 100)
    ax.axis("off")
    rr(ax, 1.0, 1.0, 98.0, 98.0, fc=WHITE, ec="#94A3B8", lw=1.15, r=1.6, z=1)
    tx(ax, 2.6, 96.75, f"{num:02d}  {title}", size=10.2, color=INK, weight="bold", z=8)
    tx(ax, 2.7, 94.45, f"{route}   •   {role}", size=6.2, color=MUTED, z=8)

    # browser chrome
    rr(ax, 3.0, 89.8, 94.0, 3.8, fc="#EEF2F7", ec="#D7DEE8", lw=0.8, r=0.8, z=3)
    for i, c in enumerate(["#FF6B6B", "#F6C85F", "#6BCB77"]):
        ax.add_patch(Circle((5.0 + i * 1.5, 91.7), 0.42, facecolor=c, edgecolor="none", zorder=5))
    rr(ax, 10.3, 90.55, 67.0, 2.4, fc=WHITE, ec="#CBD5E1", lw=0.7, r=1.2, z=4)
    tx(ax, 11.7, 91.75, f"founddesk.local{route.split(' ')[0]}", size=5.7, color="#475467", z=6)
    tx(ax, 95.0, 91.7, "responsive browser", size=5.4, color="#667085", ha="right", z=6)

    # navy site nav
    rr(ax, 3.0, 83.4, 94.0, 6.3, fc=INK, ec=INK, lw=0.8, r=0.45, z=3)
    rr(ax, 4.7, 84.95, 3.5, 3.3, fc=LIME, ec=LIME, lw=0.7, r=0.6, z=5)
    tx(ax, 6.45, 86.65, "FD", size=6.4, color=INK, weight="bold", ha="center", z=6)
    tx(ax, 9.0, 87.55, "The Found Desk", size=6.5, color=WHITE, weight="bold", z=6)
    tx(ax, 9.0, 85.45, "University Lost & Found", size=5.0, color="#CBD5E1", z=6)

    if nav == "guest":
        for x, label in [(30.0, "Browse"), (39.0, "How it works")]:
            tx(ax, x, 86.6, label, size=5.9, color="#E2E8F0", weight="bold" if label == active else "normal", z=6)
        tx(ax, 71.0, 86.6, "Sign in", size=5.9, color="#E2E8F0", weight="bold", z=6)
        btn(ax, 78.5, 84.85, 15.2, 3.55, "Create an account", "lime", size=5.7)
    else:
        links = [("Browse", 25.5), ("How it works", 33.5), ("My desk", 45.0)]
        if nav == "admin":
            links.append(("Admin", 53.0))
        elif nav == "staff":
            links.append(("Staff", 53.0))
        for label, x in links:
            tx(ax, x, 86.6, label, size=5.7, color="#E2E8F0",
               weight="bold" if label == active else "normal", z=6)
        tx(ax, 60.2, 86.6, "Notifications (2)", size=5.4, color="#E2E8F0", z=6)
        btn(ax, 78.3, 84.85, 15.4, 3.55, "+ Report an item", "primary", size=5.6)
        ax.add_patch(Circle((95.35, 86.6), 1.35, facecolor="#475467", edgecolor=WHITE, linewidth=0.7, zorder=6))
        tx(ax, 95.35, 86.6, "C", size=5.2, color=WHITE, weight="bold", ha="center", z=7)

    # footer strip
    tx(ax, 3.2, 2.15, "Wireframe: implemented labels, controls and information architecture; photography/colour simplified. Sample data marked illustrative.",
       size=5.25, color="#667085", z=7)


# ---------------- Panel 01: Browse & Search ----------------
def p01(ax):
    panel_base(ax, 1, "Browse & Search Items", "/  ·  HomeView", "Public / Guest", "guest")
    # hero
    tx(ax, 6.0, 80.4, "CAMPUS LOST & FOUND, ALL IN ONE PLACE", size=5.5, color=COBALT, weight="bold")
    tx(ax, 6.0, 75.6, "Lost it? Let's get it back.", size=12.0, color=INK, weight="bold")
    tx(ax, 6.0, 69.7, "One place to report what you lost, post what you found,\nand get it back to the right person.", size=6.8, color="#344054")
    # search bar
    rr(ax, 6.0, 58.1, 42.0, 5.4, fc=WHITE, ec="#98A2B3", lw=1.0, r=1.5, z=5)
    tx(ax, 7.7, 60.8, "Search lost and found reports", size=6.5, color="#667085", style="italic")
    btn(ax, 38.2, 59.15, 8.7, 3.3, "Search reports", "primary", size=5.9)
    btn(ax, 6.0, 52.2, 17.4, 4.1, "I lost something", "primary", size=6.2)
    btn(ax, 24.6, 52.2, 17.4, 4.1, "I found something", "coral", size=6.2)
    tx(ax, 6.1, 51.2, "Private claims  ·  Possible matches with reasons  ·  Recorded handovers", size=6.0, color=MUTED, weight="bold")
    photo(ax, 58.0, 55.6, 36.0, 25.2, "hero photography  ·  campus / students")
    # how it works
    rr(ax, 5.2, 38.0, 89.2, 10.9, fc="#F8FAFC", ec="#D8E0EA", lw=0.8, r=1.4, z=2)
    tx(ax, 7.0, 46.8, "Three simple steps to get it back.", size=8.1, color=INK, weight="bold")
    for i, (title, sub) in enumerate([("01  Share public details", "Describe the item, place and time"),
                                        ("02  We suggest a possible match", "Explainable factors, not guesses"),
                                        ("03  Verify ownership & pick up", "Private claim → staff review → handover")]):
        x = 7.0 + i * 28.3
        rr(ax, x, 39.2, 27.0, 5.8, fc=WHITE, ec=BORDER, lw=0.7, r=0.8, z=4)
        tx(ax, x + 1.0, 43.1, title, size=5.9, color=COBALT, weight="bold")
        tx(ax, x + 1.0, 40.8, sub, size=5.35, color=MUTED)
    # recently reported
    tx(ax, 6.0, 35.5, "Recently reported.", size=8.5, color=INK, weight="bold")
    btn(ax, 73.0, 33.6, 6.3, 2.7, "All", "dark", size=5.2)
    btn(ax, 79.8, 33.6, 6.3, 2.7, "Lost", "secondary", size=5.2)
    btn(ax, 86.6, 33.6, 6.9, 2.7, "Found", "secondary", size=5.2)
    # filter bar
    rr(ax, 5.5, 27.4, 89.0, 5.0, fc="#F1F5F9", ec="#D8E0EA", lw=0.7, r=0.9, z=3)
    pill_input(ax, 7.0, 28.35, 22.0, 3.1, "Keywords: Try a wallet, keys, headphones…")
    pill_input(ax, 30.0, 28.35, 14.8, 3.1, "Category: All categories ▾")
    pill_input(ax, 45.8, 28.35, 18.6, 3.1, "Campus location: Anywhere ▾")
    btn(ax, 65.4, 28.45, 9.5, 2.9, "Search reports", "primary", size=5.25)
    btn(ax, 75.9, 28.45, 6.4, 2.9, "Clear", "secondary", size=5.25)
    # cards
    data = [("LOST", "Blue leather wallet", "12 Dec 2026 · North Library", "PUBLISHED"),
            ("FOUND", "Silver keys", "11 Dec 2026 · Library desk", "PUBLISHED"),
            ("FOUND", "Student card holder", "10 Dec 2026 · Cafeteria", "IN REVIEW")]
    for i, (kind, title, meta, status) in enumerate(data):
        x = 6.0 + i * 29.9
        rr(ax, x, 8.5, 27.5, 17.0, fc=WHITE, ec=BORDER, lw=0.8, r=1.1, z=3)
        photo(ax, x + 1.0, 16.2, 25.5, 8.3, "item photo / default illustration", fc="#EEF2F8")
        badge(ax, x + 2.0, 22.2, 8.5, 2.2, kind, fc=CORAL if kind == "LOST" else LIME, ec=CORAL if kind == "LOST" else "#A3C44A", size=5.0)
        tx(ax, x + 1.0, 14.0, title, size=6.8, color=INK, weight="bold")
        tx(ax, x + 1.0, 11.9, meta, size=5.45, color=MUTED)
        badge(ax, x + 18.4, 9.7, 8.1, 2.25, status, fc="#ECFDF3" if status == "PUBLISHED" else "#FFF7E6", ec="#86D7A2" if status == "PUBLISHED" else "#E5AE55", tc=GREEN if status == "PUBLISHED" else AMBER, size=4.7)
    tx(ax, 50.0, 6.0, "‹   1   2   3   ›", size=6.3, color=MUTED, ha="center")


# ---------------- Panel 02: Login / Registration ----------------
def p02(ax):
    panel_base(ax, 2, "Login & Registration", "/login  and  /register", "Guest-only routes", "guest")
    rr(ax, 5.0, 8.0, 42.0, 73.5, fc=WHITE, ec=BORDER, lw=0.9, r=1.1, z=3)
    rr(ax, 53.0, 8.0, 42.0, 73.5, fc=WHITE, ec=BORDER, lw=0.9, r=1.1, z=3)
    # sign in
    tx(ax, 8.0, 77.0, "Sign in", size=10.5, color=INK, weight="bold")
    tx(ax, 8.0, 72.2, "Welcome back. Check your reports, private claims,\npossible matches, and handover appointments.", size=6.2, color="#344054")
    field(ax, 8.0, 64.4, 35.8, 3.7, "Email address", "you@example.edu")
    field(ax, 8.0, 54.7, 35.8, 3.7, "Password", "••••••••••••")
    btn(ax, 8.0, 44.7, 35.8, 3.9, "Sign in", "primary", size=6.6)
    tx(ax, 8.0, 40.5, "New here?  Create an account →", size=6.0, color=COBALT, weight="bold")
    photo(ax, 8.0, 13.0, 35.8, 22.0, "campus photography  ·  hero image")
    tx(ax, 8.0, 9.8, "guestOnly: signed-in users → Home", size=5.4, color=MUTED)
    # register
    tx(ax, 56.0, 77.0, "Join the Found Desk.", size=10.5, color=INK, weight="bold")
    tx(ax, 56.0, 72.2, "One account works for both lost and found reports.\nYour reports, claims, matches and handovers in one place.", size=6.2, color="#344054")
    field(ax, 56.0, 64.6, 17.2, 3.5, "Display name", "Your full name")
    field(ax, 74.8, 64.6, 17.2, 3.5, "Email address", "you@example.edu")
    field(ax, 56.0, 56.2, 17.2, 3.5, "Affiliation", "Student ▾")
    field(ax, 74.8, 56.2, 17.2, 3.5, "University ID (optional)", "private")
    field(ax, 56.0, 47.8, 36.0, 3.5, "Department or school (optional)", "e.g. Computer Science")
    field(ax, 56.0, 39.4, 17.2, 3.5, "Password (12+ chars)", "••••••••••••")
    field(ax, 74.8, 39.4, 17.2, 3.5, "Confirm password", "••••••••••••")
    btn(ax, 56.0, 29.9, 36.0, 3.9, "Create my account", "primary", size=6.6)
    tx(ax, 56.0, 26.0, "Already have an account?  Sign in", size=6.0, color=COBALT, weight="bold")
    tx(ax, 56.0, 21.2, "Not shown publicly: university ID, affiliation status, private details.\nPasswords are BCrypt-hashed; JWT delivered in an HttpOnly cookie.", size=5.35, color=MUTED)
    tx(ax, 56.0, 9.8, "guestOnly: signed-in users → Home", size=5.4, color=MUTED)


# ---------------- Panel 03: Item detail and private claim ----------------
def p03(ax):
    panel_base(ax, 3, "Item Detail & Private Claim", "/items/:id", "Signed-in non-owner (eligible)", "user", "Browse")
    tx(ax, 6.0, 80.3, "← Back to the public board", size=6.2, color=COBALT, weight="bold")
    # left item panel
    rr(ax, 4.3, 8.5, 49.5, 69.5, fc="#FFFFFF", ec=BORDER, lw=0.9, r=1.1, z=3)
    photo(ax, 6.3, 45.5, 45.5, 28.2, "item photo  /  default category illustration")
    badge(ax, 7.8, 70.0, 9.2, 2.4, "FOUND", fc=CORAL, ec=CORAL, size=5.4)
    badge(ax, 18.0, 70.0, 11.6, 2.4, "AVAILABLE", fc="#ECFDF3", ec="#86D7A2", tc=GREEN, size=5.3)
    tx(ax, 6.3, 41.4, "Blue leather wallet", size=10.0, color=INK, weight="bold")
    tx(ax, 6.3, 38.1, "Public description: blue bifold wallet with silver clasp; contains a library card.", size=5.9, color="#344054")
    facts = [("Category", "Wallets & purses"), ("Occurred", "12 Dec 2026, 14:30"), ("Location", "North Library, 2nd floor"),
             ("Valuable", "Yes — special care guidance"), ("Status", "PUBLISHED · item AVAILABLE")]
    for i, (k, v) in enumerate(facts):
        y = 33.7 - i * 4.2
        tx(ax, 6.3, y, k, size=5.8, color=MUTED, weight="bold")
        tx(ax, 17.0, y, v, size=5.95, color=INK)
        ax.plot([6.3, 52.0], [y - 1.7, y - 1.7], color="#EDF0F4", lw=0.7, zorder=4)
    tx(ax, 6.3, 10.8, "Only public fields and your uploaded photos are shown here.", size=5.3, color=MUTED)
    # right claim form
    rr(ax, 56.5, 8.5, 38.5, 69.5, fc=WHITE, ec=BORDER, lw=0.9, r=1.1, z=3)
    tx(ax, 59.0, 75.3, "Make a private claim", size=9.1, color=INK, weight="bold")
    tx(ax, 59.0, 72.2, "Visible only to you and authorized staff/admin reviewers.", size=5.5, color=MUTED)
    tx(ax, 59.0, 68.7, "Private proof of ownership", size=5.8, color=MUTED, weight="bold")
    textarea(ax, 59.0, 54.3, 33.5, 12.4, "e.g. a scratch, an engraving, the contents inside…", counter="0 / 4000 · min 20", size=6.1)
    tx(ax, 59.0, 51.6, "Supporting evidence", size=5.8, color=MUTED, weight="bold")
    btn(ax, 59.0, 47.0, 14.2, 3.2, "Choose files", "secondary", size=5.5)
    tx(ax, 74.2, 49.4, "PNG / JPEG / PDF", size=5.2, color=MUTED)
    tx(ax, 74.2, 47.5, "≤ 5 MiB each · max 5 files", size=5.2, color=MUTED)
    for i in range(2):
        rr(ax, 59.0 + i * 8.2, 41.8, 6.8, 3.7, fc="#F1F5F9", ec=BORDER, lw=0.7, r=0.6, z=4)
        tx(ax, 62.4 + i * 8.2, 43.65, f"evidence {i+1}", size=4.9, color=MUTED, ha="center")
    # declaration box
    rr(ax, 59.0, 28.7, 33.5, 11.5, fc="#FFFBF2", ec="#E8C98C", lw=0.8, r=0.8, z=4)
    tx(ax, 60.2, 38.2, "Claimant declaration  ·  2026-12-v1", size=5.8, color=AMBER, weight="bold")
    tx(ax, 60.2, 36.0, "I declare that the item described in this found-item report\nbelongs to me, and that the information in this claim is true…\n\nI understand a match or claim approval does not transfer ownership.", size=4.9, color="#5F4A2A", va="top")
    ax.plot([91.2, 91.2], [29.4, 37.6], color="#D6B67C", lw=1.2, zorder=5)
    checkbox(ax, 59.0, 26.1, "I have read and accept the claimant declaration.", True, size=5.55, w=1.6)
    field(ax, 59.0, 22.7, 33.5, 3.4, "Typed signature", "Type your full name as shown on account", ph_size=5.9)
    tx(ax, 59.0, 17.3, "Must match your account display name (case/space-insensitive).", size=5.0, color=MUTED)
    btn(ax, 59.0, 11.0, 21.5, 3.9, "Submit private claim", "primary", size=6.0)
    tx(ax, 82.5, 12.95, "→ PENDING", size=5.6, color=COBALT, weight="bold")


# ---------------- Panel 04: Report Lost Item ----------------
def p04(ax):
    panel_base(ax, 4, "Report Lost Item", "/reports/new?kind=LOST", "Signed-in user", "user", "Browse")
    tx(ax, 6.0, 81.2, "POST A REPORT ON THE PUBLIC BOARD", size=5.2, color=COBALT, weight="bold")
    tx(ax, 6.0, 77.8, "Report a lost item", size=11.3, color=INK, weight="bold")
    tx(ax, 6.0, 73.2, "Share only details the campus needs to identify and match the item.\nPrivate details are only seen by staff and are never shown publicly.", size=5.9, color="#344054")
    btn(ax, 67.5, 74.3, 13.5, 3.7, "I lost something", "primary", size=5.7)
    btn(ax, 82.0, 74.3, 13.5, 3.7, "I found something", "secondary", size=5.7)
    # progress
    rr(ax, 6.0, 64.6, 89.0, 4.5, fc="#F1F5F9", ec="#D8E0EA", lw=0.7, r=0.9, z=3)
    for i, text in enumerate(["01  Public details", "02  Photos & storage", "03  Private details & review"]):
        x = 8.0 + i * 29.0
        fc = COBALT if i == 0 else "#E8EDF5"
        tc = WHITE if i == 0 else MUTED
        rr(ax, x, 65.3, 26.8, 3.1, fc=fc, ec=fc, lw=0.6, r=0.8, z=4)
        tx(ax, x + 13.4, 66.85, text, size=5.55, color=tc, weight="bold" if i == 0 else "normal", ha="center", z=5)
    # form panel
    rr(ax, 4.8, 8.0, 62.4, 55.2, fc=WHITE, ec=BORDER, lw=0.9, r=1.1, z=3)
    # left column
    tx(ax, 7.0, 60.2, "01  Public details", size=7.5, color=INK, weight="bold")
    field(ax, 7.0, 56.5, 26.0, 3.2, "Report title *", "e.g. Blue leather wallet with silver clasp", ph_size=5.55)
    field(ax, 7.0, 49.6, 13.0, 3.2, "Category *", "Select ▾", ph_size=5.6)
    field(ax, 21.1, 49.6, 11.9, 3.2, "Date & time *", "12/12 14:30", ph_size=5.6)
    checkbox(ax, 7.0, 43.7, "I don't know the location", False, size=5.35, w=1.5)
    field(ax, 7.0, 40.4, 26.0, 3.2, "Campus location", "Not listed / other ▾", ph_size=5.65)
    field(ax, 7.0, 33.5, 26.0, 3.2, "Location description *", "e.g. North Library, second floor", ph_size=5.5)
    field(ax, 7.0, 26.4, 26.0, 8.0, "Public description *", "", ph_size=5.4)
    tx(ax, 8.0, 23.6, "Color, material, condition, and public identifying detail…", size=5.1, color="#667085", style="italic")
    tx(ax, 32.4, 19.0, "0 / 5000", size=4.9, color="#667085", ha="right")
    # right column inside form panel
    tx(ax, 38.0, 60.2, "02  Photos  (optional)", size=7.5, color=INK, weight="bold")
    btn(ax, 38.0, 54.2, 23.0, 3.3, "+ Choose photos", "secondary", size=5.6)
    tx(ax, 38.0, 51.5, "PNG / JPEG / WebP · 5 MiB each · up to 5 photos", size=4.95, color=MUTED)
    for i in range(3):
        photo(ax, 38.0 + i * 8.1, 40.8, 7.0, 8.1, f"photo {i+1}", label_size=4.6, fc="#EEF2F8")
    tx(ax, 38.0, 36.6, "03  Private identifiers", size=7.5, color=INK, weight="bold")
    tx(ax, 38.0, 34.4, "Optional. Only authorized reviewers can see this.", size=5.1, color=MUTED)
    textarea(ax, 38.0, 23.3, 23.8, 9.5, "e.g. an engraving, a hidden sticker, contents inside…", size=5.5)
    tx(ax, 38.0, 20.1, "Never put private identifiers in the public description.", size=5.0, color=RED, weight="bold")
    # sidebar
    rr(ax, 69.2, 8.0, 26.3, 55.2, fc="#F8FAFC", ec="#D8E0EA", lw=0.8, r=1.1, z=3)
    tx(ax, 71.2, 60.2, "Before you submit", size=7.8, color=INK, weight="bold")
    bullets = ["Public reports never show private identifiers or evidence.",
               "Staff review every report before it appears on the public board.",
               "You can edit or withdraw your report from My reports.",
               "A lost item can later be marked recovered when you get it back."]
    yy = 56.5
    for b in bullets:
        ax.add_patch(Circle((72.0, yy + 0.35), 0.55, facecolor=LIME, edgecolor="#84A63B", lw=0.5, zorder=5))
        for ln in wrap_text(b, 32):
            tx(ax, 73.3, yy, ln, size=5.35, color="#344054")
            yy -= 2.15
        yy -= 1.7
    btn(ax, 71.2, 13.6, 22.0, 4.1, "Submit report for review", "primary", size=5.8)
    tx(ax, 71.2, 10.6, "Initial publication status: SUBMITTED", size=5.1, color=MUTED)


# ---------------- Panel 05: Report Found Item ----------------
def p05(ax):
    panel_base(ax, 5, "Report Found Item", "/reports/new?kind=FOUND", "Signed-in user", "user", "Browse")
    tx(ax, 6.0, 81.2, "POST A REPORT ON THE PUBLIC BOARD", size=5.2, color=COBALT, weight="bold")
    tx(ax, 6.0, 77.8, "Report a found item", size=11.3, color=INK, weight="bold")
    tx(ax, 6.0, 73.2, "Share only details the campus needs to identify and match the item.\nPrivate details are only seen by staff and are never shown publicly.", size=5.9, color="#344054")
    btn(ax, 67.5, 74.3, 13.5, 3.7, "I lost something", "secondary", size=5.7)
    btn(ax, 82.0, 74.3, 13.5, 3.7, "I found something", "primary", size=5.7)
    rr(ax, 6.0, 64.6, 89.0, 4.5, fc="#F1F5F9", ec="#D8E0EA", lw=0.7, r=0.9, z=3)
    for i, text in enumerate(["01  Public details", "02  Photos & storage", "03  Private details & review"]):
        x = 8.0 + i * 29.0
        fc = COBALT if i == 0 else "#E8EDF5"
        tc = WHITE if i == 0 else MUTED
        rr(ax, x, 65.3, 26.8, 3.1, fc=fc, ec=fc, lw=0.6, r=0.8, z=4)
        tx(ax, x + 13.4, 66.85, text, size=5.55, color=tc, weight="bold" if i == 0 else "normal", ha="center", z=5)
    rr(ax, 4.8, 8.0, 62.4, 55.2, fc=WHITE, ec=BORDER, lw=0.9, r=1.1, z=3)
    # left column
    tx(ax, 7.0, 60.2, "01  Public details", size=7.4, color=INK, weight="bold")
    field(ax, 7.0, 56.5, 26.0, 3.1, "Report title *", "e.g. Black backpack with laptop sleeve", ph_size=5.5)
    field(ax, 7.0, 49.6, 13.0, 3.1, "Category *", "Select ▾", ph_size=5.6)
    field(ax, 21.1, 49.6, 11.9, 3.1, "Date & time *", "12/12 15:10", ph_size=5.6)
    checkbox(ax, 7.0, 43.7, "I don't know the location", False, size=5.35, w=1.5)
    field(ax, 7.0, 40.4, 26.0, 3.1, "Campus location", "Not listed / other ▾", ph_size=5.6)
    field(ax, 7.0, 33.5, 26.0, 3.1, "Location description *", "e.g. Cafeteria, near east entrance", ph_size=5.5)
    tx(ax, 7.0, 26.4, "Public description *", size=5.9, color=MUTED, weight="bold")
    textarea(ax, 7.0, 17.1, 26.0, 7.9, "Describe color, material, condition, and public identifying detail…", counter="0 / 5000", size=5.1)
    # right column
    tx(ax, 38.0, 60.2, "02  Photos  (optional)", size=7.4, color=INK, weight="bold")
    btn(ax, 38.0, 54.4, 23.0, 3.1, "+ Choose photos", "secondary", size=5.5)
    tx(ax, 38.0, 51.9, "PNG / JPEG / WebP · 5 MiB each · up to 5 photos", size=4.9, color=MUTED)
    for i in range(2):
        photo(ax, 38.0 + i * 8.1, 42.1, 7.0, 7.8, f"photo {i+1}", label_size=4.6, fc="#EEF2F8")
    tx(ax, 38.0, 38.7, "03  Where the item is now", size=7.4, color=INK, weight="bold")
    field(ax, 38.0, 35.1, 23.8, 3.0, "Storage arrangement *", "Designated office / authorized storage ▾", ph_size=5.25)
    tx(ax, 38.0, 30.5, "Instructions depend on selected arrangement; required when active.", size=4.85, color=MUTED)
    field(ax, 38.0, 27.6, 23.8, 3.0, "Storage location *  (if required)", "Select a storage location ▾", ph_size=5.3)
    checkbox(ax, 38.0, 21.7, "This item may be valuable or need special care.", False, size=5.25, w=1.5)
    tx(ax, 39.8, 19.6, "If valuable, contact university police or staff before handing it in.", size=4.85, color=MUTED)
    tx(ax, 38.0, 17.1, "04  Private identifiers", size=7.1, color=INK, weight="bold")
    textarea(ax, 38.0, 9.8, 23.8, 6.1, "Optional: engraving, hidden sticker, contents…", size=5.1)
    # sidebar
    rr(ax, 69.2, 8.0, 26.3, 55.2, fc="#F8FAFC", ec="#D8E0EA", lw=0.8, r=1.1, z=3)
    tx(ax, 71.2, 60.2, "Before you submit", size=7.8, color=INK, weight="bold")
    bullets = ["Staff need to be able to check where the found item is kept.",
               "Arrangement, location and custodian requirements determine whether the item starts AWAITING_STORAGE or AVAILABLE.",
               "Staff review every report before it appears on the public board.",
               "Valuables need university police/staff guidance before hand-in."]
    yy = 56.5
    for b in bullets:
        ax.add_patch(Circle((72.0, yy + 0.35), 0.52, facecolor=LIME, edgecolor="#84A63B", lw=0.5, zorder=5))
        for ln in wrap_text(b, 35):
            tx(ax, 73.3, yy, ln, size=5.15, color="#344054")
            yy -= 2.0
        yy -= 1.35
    btn(ax, 71.2, 13.6, 22.0, 4.1, "Submit report for review", "primary", size=5.8)
    tx(ax, 71.2, 10.5, "Initial found-item status depends on custody details.", size=4.95, color=MUTED)


# ---------------- Panel 06: User Dashboard ----------------
def p06(ax):
    panel_base(ax, 6, "User Dashboard — My Desk", "/me/reports", "Registered user", "user", "My desk")
    tx(ax, 6.0, 81.1, "MY DESK", size=5.3, color=COBALT, weight="bold")
    tx(ax, 6.0, 77.9, "Welcome back, Chaima.", size=10.6, color=INK, weight="bold")
    tx(ax, 6.0, 75.0, "Everything you have posted, claimed, matched, and picked up is here.", size=5.8, color="#344054")
    tabs = [("My reports ✓", 12.8), ("Matches", 10.4), ("Claims", 9.6),
            ("Handovers", 12.0), ("Notifications", 14.8), ("Profile", 10.0)]
    x = 6.0
    for i, (t, w) in enumerate(tabs):
        rr(ax, x, 70.3, w, 2.9, fc=COBALT if i == 0 else "#F1F5F9", ec=COBALT if i == 0 else BORDER, lw=0.7, r=0.8, z=4)
        tx(ax, x + w / 2, 71.75, t, size=5.15, color=WHITE if i == 0 else "#344054", weight="bold" if i == 0 else "normal", ha="center")
        x += w + 1.0
    # quick actions and stats
    rr(ax, 5.5, 49.5, 29.0, 19.5, fc="#F8FAFF", ec="#C7D7FA", lw=0.8, r=1.1, z=3)
    tx(ax, 7.4, 66.2, "Report a lost or found item", size=7.2, color=INK, weight="bold")
    tx(ax, 7.4, 63.2, "Pick up where you left off, or start a new report.", size=5.3, color=MUTED)
    btn(ax, 7.4, 56.5, 24.0, 3.6, "+  Report a lost item", "primary", size=5.7)
    btn(ax, 7.4, 51.8, 24.0, 3.6, "+  Report a found item", "secondary", size=5.7)
    rr(ax, 36.2, 49.5, 28.0, 19.5, fc="#FFFFFF", ec=BORDER, lw=0.8, r=1.1, z=3)
    tx(ax, 38.0, 66.2, "Your desk at a glance  (example)", size=6.9, color=INK, weight="bold")
    stats = [("Lost and found reports", "3"), ("Private claims", "1"), ("Ownership reviews in progress", "1"), ("Unread notifications", "2")]
    for i, (lab, val) in enumerate(stats):
        y = 62.8 - i * 3.8
        tx(ax, 38.0, y, lab, size=5.5, color=MUTED)
        tx(ax, 62.3, y, val, size=7.0, color=COBALT, weight="bold", ha="right")
    photo(ax, 65.8, 49.5, 29.7, 19.5, "heroStudents photography  ·  My desk welcome")
    # report ledger
    rr(ax, 5.5, 8.5, 90.0, 38.8, fc=WHITE, ec=BORDER, lw=0.9, r=1.1, z=3)
    tx(ax, 7.3, 43.9, "My reports", size=7.8, color=INK, weight="bold")
    pill_input(ax, 47.5, 42.5, 12.2, 2.8, "Type: All ▾")
    pill_input(ax, 60.5, 42.5, 15.2, 2.8, "Status: Any status ▾")
    btn(ax, 86.2, 42.5, 7.4, 2.8, "Refresh", "secondary", size=5.1)
    # header
    rr(ax, 7.0, 37.2, 87.0, 3.5, fc="#F1F5F9", ec="#D8E0EA", lw=0.6, r=0.4, z=4)
    for label, x in [("Report", 8.5), ("Status", 48.0), ("Occurred / location", 59.0), ("Actions", 79.0)]:
        tx(ax, x, 38.95, label, size=5.35, color=MUTED, weight="bold", z=6)
    rows = [
        ("LOST", "Blue leather wallet", "12 Dec 2026 · North Library", "PUBLISHED", "published", "Details  Edit  Recover  Withdraw"),
        ("FOUND", "Black backpack", "10 Dec 2026 · Cafeteria", "IN_REVIEW", "review", "Details   Edit"),
    ]
    ys = [25.5, 12.8]
    for (kind, title, meta, status, stype, actions), yy in zip(rows, ys):
        rr(ax, 7.0, yy, 87.0, 10.2, fc=WHITE, ec="#E2E8F0", lw=0.7, r=0.8, z=4)
        photo(ax, 8.2, yy + 1.5, 11.8, 7.2, "photo", label_size=4.4, fc="#EEF2F8")
        badge(ax, 21.0, yy + 7.0, 8.0, 2.0, kind, fc=CORAL if kind == "LOST" else LIME, ec=CORAL if kind == "LOST" else "#A3C44A", size=4.6)
        tx(ax, 21.0, yy + 4.3, title, size=6.5, color=INK, weight="bold")
        tx(ax, 21.0, yy + 2.0, "Report no. 1042 · submitted for review", size=4.9, color=MUTED)
        if stype == "published":
            badge(ax, 48.0, yy + 4.2, 9.3, 2.3, status, fc="#ECFDF3", ec="#86D7A2", tc=GREEN, size=4.8)
        else:
            badge(ax, 48.0, yy + 4.2, 9.3, 2.3, status, fc="#FFF7E6", ec="#E5AE55", tc=AMBER, size=4.8)
        date_part, place_part = meta.split(" · ")
        tx(ax, 59.0, yy + 6.3, date_part, size=5.0, color=MUTED)
        tx(ax, 59.0, yy + 4.0, place_part, size=5.0, color=MUTED)
        tx(ax, 79.0, yy + 5.2, actions, size=4.8, color=COBALT, weight="bold")
    tx(ax, 49.0, 6.3, "Pagination and empty states follow MyReportsView; status badges use StatusBadge.vue.  Example report rows only.", size=5.15, color="#667085", ha="center")


# ---------------- Panel 07: Match suggestions ----------------
def factor_row(ax, x, y, label, points, frac, note):
    tx(ax, x, y, label, size=5.05, color=INK, weight="bold")
    tx(ax, x + 33.8, y, f"{points} pts", size=4.95, color=INK, ha="right", weight="bold")
    rr(ax, x, y - 2.2, 33.8, 1.1, fc="#EDF2F7", ec="#EDF2F7", lw=0.5, r=0.4, z=4)
    rr(ax, x, y - 2.2, max(1.0, 33.8 * frac), 1.1, fc=COBALT, ec=COBALT, lw=0.5, r=0.4, z=5)
    tx(ax, x, y - 3.9, note, size=4.15, color=MUTED)


def p07(ax):
    panel_base(ax, 7, "Match Suggestions", "/me/matches?strength=…", "Registered user", "user", "My desk")
    tx(ax, 6.0, 80.2, "MY DESK  ·  MATCHES", size=5.2, color=COBALT, weight="bold")
    tx(ax, 6.0, 76.9, "Possible matches", size=10.4, color=INK, weight="bold")
    tx(ax, 6.0, 73.2, "Suggestions are advisory only: reviewing or dismissing them never changes a claim, item or handover state.", size=5.45, color="#344054")
    pill_input(ax, 72.5, 71.0, 22.5, 3.0, "Strength: All possible matches ▾", size=5.2)
    tabs = [("My reports", 12.6), ("Matches ✓", 10.6), ("Claims", 9.4),
            ("Handovers", 11.8), ("Notifications", 14.2), ("Profile", 9.8)]
    x = 6.0
    for i, (t, w) in enumerate(tabs):
        rr(ax, x, 66.6, w, 2.8, fc=COBALT if i == 1 else "#F1F5F9", ec=COBALT if i == 1 else BORDER, lw=0.7, r=0.8, z=4)
        tx(ax, x + w / 2, 68.0, t, size=5.05, color=WHITE if i == 1 else "#344054", weight="bold" if i == 1 else "normal", ha="center")
        x += w + 1.0
    # card 1
    rr(ax, 5.3, 40.5, 51.8, 21.5, fc="#FFFFFF", ec="#7EA0EA", lw=1.2, r=1.1, z=3)
    badge(ax, 7.2, 58.7, 12.0, 2.4, "STRONG MATCH", fc="#ECFDF3", ec="#86D7A2", tc=GREEN, size=4.8)
    tx(ax, 55.5, 59.9, "Score 82.50 / 100", size=6.6, color=INK, weight="bold", ha="right")
    photo(ax, 7.2, 49.6, 14.3, 8.0, "LOST photo", label_size=4.8, fc="#EEF2F8")
    tx(ax, 22.5, 55.6, "↔", size=10.0, color=COBALT, weight="bold")
    photo(ax, 26.2, 49.6, 14.3, 8.0, "FOUND photo", label_size=4.8, fc="#EEF2F8")
    tx(ax, 42.0, 56.9, "LOST", size=5.0, color=AMBER, weight="bold")
    tx(ax, 42.0, 54.9, "Blue wallet", size=5.7, color=INK, weight="bold")
    tx(ax, 42.0, 52.7, "FOUND", size=5.0, color=GREEN, weight="bold")
    tx(ax, 42.0, 50.7, "Blue leather\nwallet", size=5.3, color=INK)
    tx(ax, 7.2, 48.1, "Occurred 12 Dec 2026 · North Library  ·  Review status: PENDING (staff/admin review separate)", size=4.9, color=MUTED)
    chip_specs = [("IMAGE 24.10", 7.2, 9.2), ("CATEGORY 15.00", 17.0, 10.4), ("NAME 11.30", 28.0, 9.4), ("CHARACTERISTICS 13.70", 38.0, 11.8)]
    for lab, xx, ww in chip_specs:
        badge(ax, xx, 44.9, ww, 2.1, lab, fc="#F1F5F9", ec="#D8E0EA", tc="#344054", size=4.25)
    btn(ax, 36.0, 40.9, 20.0, 2.8, "Score breakdown  (open)", "primary", size=5.25)
    # card 2
    rr(ax, 5.3, 12.2, 51.8, 23.0, fc=WHITE, ec=BORDER, lw=0.8, r=1.1, z=3)
    badge(ax, 7.2, 31.1, 11.2, 2.3, "POSSIBLE", fc="#FFF7E6", ec="#E5AE55", tc=AMBER, size=4.8)
    tx(ax, 55.5, 32.25, "Score 61.20 / 100", size=6.3, color=INK, weight="bold", ha="right")
    photo(ax, 7.2, 21.0, 14.3, 7.5, "LOST photo", label_size=4.6, fc="#EEF2F8")
    tx(ax, 22.5, 26.4, "↔", size=10.0, color=COBALT, weight="bold")
    photo(ax, 26.2, 21.0, 14.3, 7.5, "FOUND photo", label_size=4.6, fc="#EEF2F8")
    tx(ax, 42.2, 29.0, "Black backpack ↔", size=5.3, color=INK, weight="bold")
    tx(ax, 42.2, 26.8, "Black laptop bag", size=5.3, color=INK, weight="bold")
    tx(ax, 42.2, 24.4, "Occurred 10 Dec · Cafeteria", size=4.85, color=MUTED)
    tx(ax, 42.2, 22.3, "Potential match · review PENDING", size=4.7, color=AMBER, weight="bold")
    for i, lab in enumerate(["IMAGE 18.20", "CATEGORY 15.00", "NAME 8.40", "DESCRIPTION 9.10", "DATE 5.00"]):
        badge(ax, 7.2 + i * 9.4, 14.3, 8.8, 2.2, lab, fc="#F1F5F9", ec="#D8E0EA", tc="#344054", size=4.05)
    btn(ax, 48.0, 17.6, 8.5, 2.4, "View", "secondary", size=4.9)
    # drawer (sits below tabs, right of cards)
    rr(ax, 58.0, 8.5, 37.0, 55.5, fc=WHITE, ec="#64748B", lw=1.1, r=1.1, z=3)
    rr(ax, 58.0, 60.8, 37.0, 3.2, fc=INK, ec=INK, lw=0.8, r=0.9, z=4)
    tx(ax, 60.0, 62.4, "Score breakdown", size=7.4, color=WHITE, weight="bold", z=6)
    tx(ax, 93.0, 62.4, "×", size=8.0, color=WHITE, ha="right", z=6)
    tx(ax, 60.0, 58.4, "Blue wallet  ↔  Blue leather wallet", size=6.0, color=INK, weight="bold")
    tx(ax, 60.0, 56.0, "82.50 / 100  ·  STRONG MATCH  ·  rules-v3  ·  example values", size=4.95, color=MUTED)
    factors = [("IMAGE", "24.10", 24.1/30, "Photo similarity (content-based photo comparison)"),
               ("CATEGORY", "15.00", 1.0, "Same category"),
               ("NAME", "11.30", 11.3/15, "Close title wording"),
               ("DESCRIPTION", "8.40", 8.4/15, "Similar public description"),
               ("CHARACTERISTICS", "13.70", 13.7/15, "Shared item characteristics"),
               ("DATE", "5.00", 1.0, "Close event dates"),
               ("LOCATION", "5.00", 1.0, "Same / close campus location")]
    for i, (lab, pts, frac, note) in enumerate(factors):
        factor_row(ax, 60.0, 52.6 - i * 5.4, lab, pts, frac, note)
    ax.plot([60.0, 93.8], [14.6, 14.6], color="#D8E0EA", lw=0.8, zorder=4)
    tx(ax, 60.0, 13.2, "TOTAL  82.50", size=6.0, color=INK, weight="bold")
    btn(ax, 72.5, 9.8, 18.5, 3.0, "Hide for me", "secondary", size=5.4)
    tx(ax, 60.0, 11.3, "Private dismissal", size=4.9, color=MUTED)


# ---------------- Panel 08: Claim management ----------------
def p08(ax):
    panel_base(ax, 8, "Claim Management — Claimant & Staff Review", "/me/claims  and  /admin/claims", "Claimant + Staff/Admin", "user", "My desk")
    # left claimant panel
    rr(ax, 4.2, 8.0, 41.0, 70.8, fc="#F8FAFF", ec="#C7D7FA", lw=0.9, r=1.1, z=3)
    tx(ax, 6.2, 76.5, "My Claims", size=8.8, color=INK, weight="bold")
    tx(ax, 6.2, 73.6, "Claimant view  ·  /me/claims  ·  own claims only", size=5.3, color=MUTED)
    pill_input(ax, 6.2, 69.2, 17.6, 2.8, "Status: Any status ▾", size=5.0)
    btn(ax, 24.6, 69.2, 7.5, 2.8, "Refresh", "secondary", size=4.8)
    rr(ax, 6.2, 45.8, 37.0, 21.6, fc=WHITE, ec=BORDER, lw=0.8, r=0.9, z=4)
    tx(ax, 8.0, 64.5, "Claim #104  ·  Blue leather wallet", size=6.3, color=INK, weight="bold")
    badge(ax, 8.0, 60.5, 24.5, 2.4, "ADDITIONAL_INFO_REQUESTED", fc="#FFF7E6", ec="#E5AE55", tc=AMBER, size=4.55)
    # timeline
    tx(ax, 8.0, 58.0, "Status history", size=5.1, color=MUTED, weight="bold")
    for i, (st, txt) in enumerate([("PENDING", "submitted"), ("UNDER_REVIEW", "staff opened"), ("INFO_REQUESTED", "reply needed")]):
        x = 9.0 + i * 11.0
        ax.add_patch(Circle((x, 54.3), 0.9, facecolor=COBALT if i < 2 else "#F59E0B", edgecolor=WHITE, lw=0.6, zorder=7))
        if i < 2:
            ax.plot([x + 0.9, x + 9.9], [54.3, 54.3], color=COBALT, lw=1.1, zorder=5)
        tx(ax, x, 52.0, st, size=4.55, color="#344054", ha="center", weight="bold")
        tx(ax, x, 50.6, txt, size=4.35, color=MUTED, ha="center")
    tx(ax, 8.0, 48.55, "Declaration 2026-12-v1 accepted", size=4.65, color="#344054")
    tx(ax, 8.0, 47.0, "Typed signature: Chaima Abouhas", size=4.65, color="#344054")
    # claimant actions
    rr(ax, 6.2, 27.9, 37.0, 15.6, fc=WHITE, ec=BORDER, lw=0.8, r=0.9, z=4)
    tx(ax, 8.0, 41.9, "Your responses & evidence", size=5.5, color=INK, weight="bold")
    tx(ax, 8.0, 39.8, "Declaration snapshot stored with claim; cannot be replaced.", size=4.45, color=MUTED)
    tx(ax, 8.0, 37.7, "• evidence-1.png  ·  [Download]", size=4.45, color=COBALT)
    tx(ax, 8.0, 36.3, "• evidence-2.pdf  ·  [Download]", size=4.45, color=COBALT)
    btn(ax, 8.0, 32.0, 12.0, 2.6, "+ Upload evidence", "secondary", size=4.45)
    textarea(ax, 22.0, 31.4, 19.5, 4.2, "Reply to staff: additional information\n(10–4000 characters)", size=4.25)
    btn(ax, 8.0, 28.4, 11.4, 2.5, "Send response", "primary", size=4.4)
    btn(ax, 20.2, 28.4, 11.4, 2.5, "Cancel claim", "danger", size=4.4)
    tx(ax, 33.0, 30.2, "Cancel only PENDING /", size=3.85, color=MUTED)
    tx(ax, 33.0, 28.9, "ADDITIONAL_INFO_REQUESTED", size=3.75, color=MUTED)
    # left caption
    tx(ax, 6.2, 24.2, "Evidence upload allowed only while PENDING or ADDITIONAL_INFO_REQUESTED.", size=4.75, color=MUTED)
    tx(ax, 6.2, 21.8, "Response changes status ADDITIONAL_INFO_REQUESTED → PENDING.", size=4.75, color=MUTED)
    tx(ax, 6.2, 19.4, "Claimant cannot review own claim; conflict returns 403.", size=4.75, color=MUTED)
    # right staff panel
    rr(ax, 47.5, 8.0, 48.0, 70.8, fc=WHITE, ec="#D7C9F5", lw=0.9, r=1.1, z=3)
    tx(ax, 49.6, 76.5, "Admin Claims  ·  Staff/Admin view", size=8.4, color=INK, weight="bold")
    tx(ax, 49.6, 73.6, "/admin/claims  ·  requiresStaff  ·  Staff+Admin queue", size=5.2, color=MUTED)
    pill_input(ax, 49.6, 69.2, 17.0, 2.8, "Status: All claims ▾", size=4.9)
    btn(ax, 67.3, 69.2, 10.5, 2.8, "Refresh list", "secondary", size=4.7)
    # queue table row
    rr(ax, 49.6, 63.6, 44.0, 4.2, fc="#F1F5F9", ec="#D8E0EA", lw=0.7, r=0.5, z=4)
    for label, x in [("Claim", 50.7), ("Found report", 57.2), ("Claimant", 71.2), ("Status", 79.2), ("Actions", 86.8)]:
        tx(ax, x, 65.7, label, size=4.45, color=MUTED, weight="bold", z=6)
    tx(ax, 50.7, 61.4, "#104", size=4.65, color=INK)
    tx(ax, 57.2, 61.4, "Blue leather wallet", size=4.65, color=INK)
    tx(ax, 71.2, 61.4, "Chaima A.", size=4.65, color=INK)
    tx(ax, 79.2, 61.4, "NEEDS REVIEW", size=4.25, color=AMBER, weight="bold")
    tx(ax, 86.8, 61.4, "Review", size=4.65, color=COBALT, weight="bold")
    # review drawer
    rr(ax, 49.6, 9.2, 44.0, 49.1, fc="#FCFAFF", ec="#8B74C9", lw=1.0, r=0.9, z=4)
    rr(ax, 49.6, 54.8, 44.0, 3.5, fc=INK, ec=INK, lw=0.7, r=0.8, z=5)
    tx(ax, 51.4, 56.55, "Claim #104 — Review drawer", size=6.8, color=WHITE, weight="bold", z=7)
    tx(ax, 92.0, 56.55, "×", size=7.6, color=WHITE, ha="right", z=7)
    # two columns inside drawer
    tx(ax, 51.3, 52.0, "Found item report", size=5.2, color=INK, weight="bold")
    tx(ax, 51.3, 49.8, "Blue leather wallet  ·  PUBLISHED / AVAILABLE", size=4.65, color=GREEN, weight="bold")
    tx(ax, 51.3, 47.4, "Reporter, photos, private details, custody panel,", size=4.5, color=MUTED)
    tx(ax, 51.3, 45.5, "matches and other claims shown in review context.", size=4.5, color=MUTED)
    tx(ax, 51.3, 42.4, "Claimant declaration", size=5.2, color=INK, weight="bold")
    tx(ax, 51.3, 40.3, "Version 2026-12-v1  ·  typed signature  ·  accepted", size=4.45, color=MUTED)
    tx(ax, 51.3, 37.9, "Private evidence", size=5.2, color=INK, weight="bold")
    rr(ax, 51.3, 32.7, 12.0, 3.8, fc="#EFF6FF", ec=BORDER, lw=0.7, r=0.6, z=5)
    tx(ax, 57.3, 34.6, "evidence 1", size=4.5, color=MUTED, ha="center")
    btn(ax, 64.2, 33.0, 8.4, 2.6, "Download", "secondary", size=4.25)
    tx(ax, 51.3, 30.0, "Claimant response(s)", size=5.2, color=INK, weight="bold")
    tx(ax, 51.3, 27.9, "• reply text + timestamp (if supplied)", size=4.5, color=MUTED)
    tx(ax, 51.3, 25.3, "Decision checks", size=5.2, color=INK, weight="bold")
    for i, chk in enumerate(["report is PUBLISHED", "found item is AVAILABLE", "reviewer has no conflict"]):
        checkbox(ax, 51.3, 22.9 - i * 2.3, chk, True, size=4.5, w=1.35)
    # decision form right inside drawer
    tx(ax, 74.0, 52.0, "Record a decision", size=5.7, color=INK, weight="bold")
    tx(ax, 74.0, 49.6, "New status", size=4.55, color=MUTED, weight="bold")
    pill_input(ax, 74.0, 45.9, 18.0, 2.8, "Request more information ▾", size=4.35)
    tx(ax, 74.0, 44.1, "Options: UNDER_REVIEW · request info ·", size=4.0, color=MUTED)
    tx(ax, 74.0, 42.8, "approve · reject", size=4.0, color=MUTED)
    tx(ax, 74.0, 40.8, "Decision reason", size=4.55, color=MUTED, weight="bold")
    textarea(ax, 74.0, 31.2, 18.0, 7.6, "Required for request info /\napprove / reject decision…", size=4.4)
    checkbox(ax, 74.0, 26.2, "approval allowed — reserve item", True, size=4.3, w=1.35)
    tx(ax, 74.0, 23.4, "Approving atomically sets item\nRESERVED_FOR_COLLECTION and audit.", size=4.3, color="#344054")
    btn(ax, 74.0, 14.0, 18.0, 3.2, "Save decision", "primary", size=4.9)
    tx(ax, 74.0, 11.4, "Claimant/report owner cannot review (403).", size=3.95, color=RED, weight="bold")
    tx(ax, 49.6, 6.9, "Evidence previews / downloads are authorized; private rows are never in public responses.", size=4.35, color=MUTED)


# ---------------- Panel 09: Admin dashboard ----------------
def chart_box(ax, x, y, w, h, title, kind, values=None, labels=None):
    rr(ax, x, y, w, h, fc=WHITE, ec=BORDER, lw=0.8, r=0.9, z=3)
    tx(ax, x + 1.2, y + h - 1.5, title, size=5.7, color=INK, weight="bold")
    if kind == "bars":
        vals = values or [12, 8, 6, 5, 3]
        n = len(vals)
        base_y = y + 1.4
        max_h = h - 5.0
        bw = (w - 4.0) / n
        for i, v in enumerate(vals):
            bh = max(1.2, max_h * v / max(vals))
            xx = x + 1.8 + i * bw
            rr(ax, xx, base_y, bw * 0.62, bh, fc=COBALT if i % 2 == 0 else "#7EA0EA", ec="none", lw=0.4, r=0.3, z=4)
            if labels and i < len(labels):
                tx(ax, xx + bw * 0.31, y + 0.6, str(labels[i]), size=4.1, color=MUTED, ha="center")
        ax.plot([x + 1.5, x + w - 1.5], [base_y, base_y], color="#B6C2D9", lw=0.7, zorder=4)
    elif kind == "line":
        vals = values or [3, 5, 4, 6, 8, 7, 9, 8, 11, 9, 12, 10, 13, 11]
        ax.plot([x + 2.0 + i * (w - 4) / (len(vals) - 1) for i in range(len(vals))],
                [y + 2.0 + (h - 6.5) * v / max(vals) for v in vals], color=COBALT, lw=1.2, zorder=5)
        ax.plot([x + 2.0, x + w - 2.0], [y + 2.0, y + 2.0], color="#B6C2D9", lw=0.7, zorder=4)
    elif kind == "doughnut":
        ax.add_patch(Circle((x + w / 2 - 1.5, y + h / 2 - 0.2), min(w, h) * 0.17, facecolor="#EDF2F7", edgecolor=COBALT, lw=2.8, zorder=4))
        ax.add_patch(Circle((x + w / 2 - 1.5, y + h / 2 - 0.2), min(w, h) * 0.08, facecolor=WHITE, edgecolor="none", zorder=5))
        for i, (lab, col) in enumerate([("Approved", COBALT), ("Pending", "#7EA0EA"), ("Rejected", "#CBD5E1")]):
            ax.add_patch(Circle((x + w - 10.0, y + h / 2 + 1.7 - i * 2.4), 0.45, facecolor=col, edgecolor="none", zorder=6))
            tx(ax, x + w - 9.0, y + h / 2 + 1.7 - i * 2.4, lab, size=4.2, color=MUTED)
    tx(ax, x + w - 1.2, y + h - 1.5, "<details> data table", size=3.9, color="#667085", ha="right", style="italic")


def p09(ax):
    panel_base(ax, 9, "Admin Dashboard — Analytics", "/admin/analytics", "Administrator (ADMIN)", "admin", "Admin")
    tx(ax, 6.0, 80.4, "ADMIN WORKSPACE", size=5.2, color=AMBER, weight="bold")
    tx(ax, 6.0, 77.3, "Analytics", size=11.0, color=INK, weight="bold")
    pill_input(ax, 78.8, 75.0, 16.8, 3.1, "Period: 30 days ▾", size=5.2)
    # admin tabs
    tabs = ["Analytics •", "Moderation", "Claims", "Matches", "Handovers", "Safekeeping", "Accounts", "Locations and data", "Audit"]
    x = 5.0
    for i, t in enumerate(tabs):
        w = 12.4 if i == 7 else (10.4 if i == 0 else 8.8)
        rr(ax, x, 68.7, w, 3.1, fc=AMBER if i == 0 else "#F8F5EF", ec=AMBER if i == 0 else BORDER, lw=0.7, r=0.7, z=4)
        tx(ax, x + w / 2, 70.25, t, size=4.7, color=WHITE if i == 0 else "#344054", weight="bold" if i == 0 else "normal", ha="center")
        x += w + 0.55
    # metric cards row 1
    cards = [("Accounts", "128"), ("Published reports", "34"), ("Open claims", "6"), ("Scheduled handovers", "2")]
    for i, (label, val) in enumerate(cards):
        x = 5.0 + i * 22.8
        rr(ax, x, 54.2, 21.5, 12.6, fc=WHITE, ec=BORDER, lw=0.8, r=0.9, z=3)
        tx(ax, x + 1.4, 63.8, val, size=10.0, color=INK, weight="bold")
        tx(ax, x + 1.4, 60.2, label, size=5.6, color=INK, weight="bold")
        tx(ax, x + 1.4, 57.3, ["All roles", "22 lost · 12 found", "2 approved · 3 pending", "Collections booked"][i], size=4.8, color=MUTED)
    cards2 = [("Completed handovers", "18"), ("Found items returned", "17"), ("Lost item recovery rate", "62.4%"), ("Average recovery days", "4.8")]
    for i, (label, val) in enumerate(cards2):
        x = 5.0 + i * 22.8
        rr(ax, x, 40.2, 21.5, 12.6, fc=WHITE, ec=BORDER, lw=0.8, r=0.9, z=3)
        tx(ax, x + 1.4, 49.8, val, size=10.0, color=INK, weight="bold")
        tx(ax, x + 1.4, 46.2, label, size=5.6, color=INK, weight="bold")
        tx(ax, x + 1.4, 43.3, ["Previous completed collections", "4 currently available", "21 recovered reports", "6 pending · 2 rejected"][i], size=4.8, color=MUTED)
    # chart grid 3 x 2
    chart_box(ax, 5.0, 23.0, 28.4, 13.2, "Activity", "line")
    chart_box(ax, 35.8, 23.0, 28.4, 13.2, "Reports by category", "bars", [4, 7, 9, 5, 3], ["Wallet", "Keys", "Cards", "Bags", "Other"])
    chart_box(ax, 66.6, 23.0, 28.4, 13.2, "Reports by location", "bars", [8, 6, 4, 3, 2], ["Library", "Cafe", "Hall", "Lab", "Other"])
    chart_box(ax, 5.0, 8.0, 28.4, 13.2, "Claims by status", "doughnut")
    chart_box(ax, 35.8, 8.0, 28.4, 13.2, "Handovers by outcome", "bars", [8, 2, 18], ["Sched", "Cancel", "Done"])
    chart_box(ax, 66.6, 8.0, 28.4, 13.2, "Reports by status", "bars", [5, 4, 34, 2, 1, 7], ["Sub", "Rev", "Pub", "Rej", "Exp", "Arc"])
    tx(ax, 50.0, 4.8, "Illustrative metric/chart values. Charts are Chart.js canvases with accessible <details> data tables; period choices: 7 / 30 / 60 / 90 days.",
       size=5.0, color="#667085", ha="center")


SCREENS = [
    (p01, "01_browse_and_search"),
    (p02, "02_login_and_registration"),
    (p03, "03_item_detail_and_private_claim"),
    (p04, "04_report_lost_item"),
    (p05, "05_report_found_item"),
    (p06, "06_user_dashboard_my_desk"),
    (p07, "07_match_suggestions"),
    (p08, "08_claim_management"),
    (p09, "09_admin_dashboard_analytics"),
]
PANELS = [fn for fn, _ in SCREENS]


def main():
    out_dir = OUT / "wireframes"
    out_dir.mkdir(exist_ok=True)
    for fn, slug in SCREENS:
        fig = plt.figure(figsize=(8.4, 8.4), dpi=200, facecolor="white")
        ax = fig.add_axes([0.0, 0.0, 1.0, 1.0])
        fn(ax)
        fig.savefig(out_dir / f"{slug}.png", dpi=200)
        fig.savefig(out_dir / f"{slug}.svg")
        plt.close(fig)
    print("wrote", len(SCREENS), "screen PNG/SVG pairs to", out_dir)

    fig = plt.figure(figsize=(24.0, 27.0), dpi=160, facecolor="white")
    fig.text(0.5, 0.987, "UI Wireframes — The Found Desk", ha="center", va="top",
             fontsize=24, color=INK, fontweight="bold")
    fig.text(0.5, 0.972, "Low-fidelity wireframes verified against implemented Vue routes, views, components and labels  ·  sample rows and scores marked illustrative",
             ha="center", va="top", fontsize=10.5, color=MUTED)
    xs = [0.012, 0.345, 0.678]
    ys = [0.654, 0.341, 0.028]
    w, h = 0.310, 0.300
    for i, fn in enumerate(PANELS):
        row, col = divmod(i, 3)
        ax = fig.add_axes([xs[col], ys[row], w, h])
        fn(ax)
    fig.savefig(OUT / "ui_wireframes.png", dpi=160)
    fig.savefig(OUT / "ui_wireframes.svg")
    plt.close(fig)
    print("wrote", OUT / "ui_wireframes.png", "and .svg")


if __name__ == "__main__":
    main()
