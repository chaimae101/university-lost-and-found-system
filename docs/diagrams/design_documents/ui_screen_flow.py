"""Generate docs/diagrams/design_documents/ui_screen_flow.{png,svg}.

The layout is derived only from implemented Vue routes/views and guard logic in
frontend/src/router/index.ts, AppHeader.vue, AccountTabs.vue and AdminTabs.vue.
Run from any directory: python ui_screen_flow.py
"""
from pathlib import Path
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch, FancyArrowPatch, Polygon, PathPatch
from matplotlib.path import Path as MplPath
from matplotlib.lines import Line2D

OUT = Path(__file__).resolve().parent

INK = "#1F2A44"
MUTED = "#5B6578"
COBALT = "#2F5FD0"
PURPLE = "#6D28D9"
AMBER = "#B45309"
GREEN = "#15803D"
RED = "#B42318"
LINE = "#475467"

plt.rcParams["font.family"] = "DejaVu Sans"


def box(ax, x, y, w, h, title, lines=(), fc="#EEF4FF", ec=COBALT, title_size=11.2, body_size=8.8):
    patch = FancyBboxPatch((x, y), w, h, boxstyle="round,pad=0,rounding_size=0.65",
                           linewidth=1.25, edgecolor=ec, facecolor=fc, zorder=4)
    ax.add_patch(patch)
    ax.text(x + w / 2, y + h - 0.46, title, ha="center", va="top", fontsize=title_size,
            fontweight="bold", color=INK, zorder=6, linespacing=1.13)
    if lines:
        # Leave room below the title; lines are pre-wrapped and concise.
        top = y + h - 1.30 if title_size > 10 else y + h - 1.04
        ax.text(x + 0.34, top, "\n".join(lines), ha="left", va="top", fontsize=body_size,
                color="#344054", zorder=6, linespacing=1.34)
    return (x, y, w, h)


def diamond(ax, cx, cy, w, h, title, sub=()):
    pts = [(cx, cy + h / 2), (cx + w / 2, cy), (cx, cy - h / 2), (cx - w / 2, cy)]
    ax.add_patch(Polygon(pts, closed=True, facecolor="#FFF7E6", edgecolor="#D97706",
                         linewidth=1.35, zorder=5))
    text = title if not sub else title + "\n" + "\n".join(sub)
    ax.text(cx, cy, text, ha="center", va="center", fontsize=8.6, color="#7C2D12",
            fontweight="bold", zorder=7, linespacing=1.22)


def arrow(ax, p1, p2, text="", color=LINE, style="solid", rad=0.0, width=1.25,
          label_pos=None, label_size=8.2, zorder=3):
    patch = FancyArrowPatch(p1, p2, arrowstyle="-|>", mutation_scale=13,
                            connectionstyle=f"arc3,rad={rad}", linewidth=width,
                            color=color, linestyle=style, shrinkA=1, shrinkB=1,
                            zorder=zorder)
    ax.add_patch(patch)
    if text:
        if label_pos is None:
            label_pos = ((p1[0] + p2[0]) / 2, (p1[1] + p2[1]) / 2)
        ax.text(label_pos[0], label_pos[1], text, ha="center", va="center", fontsize=label_size,
                color=color, zorder=8, linespacing=1.15,
                bbox=dict(boxstyle="round,pad=0.16", fc="white", ec="none", alpha=0.88))


def lane(ax, y, h, label, fc, ec):
    ax.add_patch(FancyBboxPatch((2.0, y), 96.0, h, boxstyle="round,pad=0,rounding_size=0.85",
                                linewidth=1.25, edgecolor=ec, facecolor=fc,
                                linestyle=(0, (5, 3)), zorder=1))
    ax.text(3.0, y + h - 0.35, label, ha="left", va="top", fontsize=11.4,
            fontweight="bold", color=ec, zorder=2)


fig, ax = plt.subplots(figsize=(26, 16.25), dpi=160)
fig.patch.set_facecolor("white")
ax.set_xlim(0, 100)
ax.set_ylim(0, 64)
ax.axis("off")

ax.text(50, 63.1, "UI Screen-Flow Diagram — The Found Desk", ha="center", va="top",
        fontsize=23, fontweight="bold", color=INK)
ax.text(50, 61.75,
        "Verified from frontend/src/router/index.ts, AppHeader.vue, AccountTabs.vue, AdminTabs.vue and view templates  •  backend authorization remains authoritative",
        ha="center", va="top", fontsize=10.4, color=MUTED)

# ---------------- Swimlanes ----------------
lane(ax, 49.6, 10.7,
     "PUBLIC / GUEST  (signed-in users may still browse; route guards: guestOnly on /login,/register)",
     "#F8FAFF", COBALT)
lane(ax, 31.3, 17.1,
     "REGISTERED USER — MY DESK (requiresAuth)",
     "#F8FAFF", COBALT)
lane(ax, 16.5, 13.6,
     "STAFF / ADMIN WORKSPACE  (requiresStaff for /admin/* operations; /admin redirects to /admin/moderation)",
     "#FAF8FF", PURPLE)
lane(ax, 3.5, 11.7,
     "ADMIN-ONLY TABS  (requiresAdmin in the SPA router; backend enforces ADMIN on /api/v1/admin/** subsets)",
     "#FFFCF5", AMBER)

# ---------------- Public screens ----------------
box(ax, 4.0, 51.3, 19.0, 6.4, 'Browse & Search — "/"', [
    "HomeView · search/filter/category/location/date",
    "Recently reported cards · guest browsing",
    "actions: Search reports · I lost something ·",
    "I found something · item card → /items/:id",
], fc="#EEF4FF", ec=COBALT)
box(ax, 27.0, 51.3, 19.6, 6.4, 'Item Detail — "/items/:id"', [
    "ItemDetailView · public facts + photos",
    "eligible member: Make a private claim",
    "private proof · declaration (2026-12-v1)",
    "accept + typed signature · submit claim",
], fc="#EEF4FF", ec=COBALT)
box(ax, 61.8, 52.4, 15.2, 5.3, 'Sign in — "/login"', [
    "LoginView · guestOnly",
    "email/password → ?next or /me/reports",
], fc="#FFFFFF", ec=COBALT, title_size=10.6, body_size=8.4)
box(ax, 79.2, 52.4, 15.2, 5.3, 'Create account — "/register"', [
    "RegisterView · guestOnly",
    "success → auto-login → /me/reports",
], fc="#FFFFFF", ec=COBALT, title_size=10.3, body_size=8.4)
diamond(ax, 51.0, 51.0, 11.0, 4.7, "requiresAuth?", ["router.beforeEach", "auth.bootstrap()"])

arrow(ax, (23.0, 54.9), (27.0, 54.9), "open item card", label_pos=(25.0, 56.0), label_size=7.6)
arrow(ax, (27.0, 53.0), (23.0, 53.0), "back", color=MUTED, style="dashed",
      rad=-0.22, label_pos=(25.0, 51.9), label_size=7.4)
arrow(ax, (23.0, 56.4), (61.8, 56.2), "Sign in / Create account", rad=-0.10,
      label_pos=(42.5, 58.0), label_size=7.8)
arrow(ax, (77.0, 55.0), (79.2, 55.0), "↔", label_pos=(78.1, 56.1), label_size=7.8)
arrow(ax, (16.0, 51.3), (46.5, 53.2), "My desk / Report an item / claim link", rad=-0.16,
      color=COBALT, label_pos=(31.5, 49.8), label_size=7.8)
arrow(ax, (56.5, 51.6), (61.8, 54.6), "No → /login?next=…", color=RED, style="dashed",
      rad=0.20, label_pos=(62.6, 51.3), label_size=7.3)
arrow(ax, (49.8, 48.7), (23.2, 46.9), "Yes → protected route", color=GREEN, rad=-0.10,
      label_pos=(34.5, 47.75), label_size=7.4)
arrow(ax, (69.4, 52.4), (24.5, 46.9), "login / register success → ?next or /me/reports",
      color=LINE, rad=0.24, label_pos=(51.4, 48.1), label_size=7.2)

# ---------------- Registered user screens ----------------
my_reports = box(ax, 3.4, 40.6, 21.8, 6.3, 'My Dashboard / My reports — "/me/reports"', [
    "MyReportsView · welcome + desk stats + report ledger",
    "filters Type/Status § Refresh · Details · Edit",
    "Mark recovered (LOST, OPEN) · Withdraw (eligible)",
    "quick actions: Report a lost item / found item",
], fc="#EEF4FF", ec=COBALT, title_size=10.2, body_size=8.4)
box(ax, 27.0, 43.4, 16.0, 4.9, 'Report a lost item — "/reports/new"', [
    "ReportCreateView · kind=LOST",
    "01 public · 02 photos/storage · 03 private",
], fc="#EEF4FF", ec=COBALT, title_size=9.4, body_size=8.0)
box(ax, 45.0, 43.4, 16.0, 4.9, 'Report a found item — "/reports/new"', [
    "ReportCreateView · kind=FOUND",
    "adds storage arrangement/location, valuable flag",
], fc="#EEF4FF", ec=COBALT, title_size=9.4, body_size=8.0)
box(ax, 63.0, 43.4, 15.6, 4.9, 'Edit report — "/reports/:id/edit"', [
    "ReportEditView · owner edit/prefill",
    "public edit on PUBLISHED → IN_REVIEW",
], fc="#FFFFFF", ec=COBALT, title_size=9.5, body_size=8.0)
box(ax, 80.6, 40.7, 15.7, 7.6, 'Notifications — "/me/notifications"', [
    "NotificationsView · unread/read/all",
    "deep links by event type + ID:",
    "MATCH_* → /me/matches?suggestion=",
    "CLAIM_* → /me/claims?claim=",
    "CLAIM_SUBMITTED_REVIEW → /admin/claims?claim=",
    "HANDOVER_* → /items/:id; report → /me/reports?report=",
], fc="#EEF4FF", ec=COBALT, title_size=9.8, body_size=7.4)

box(ax, 5.0, 33.1, 18.2, 4.4, 'Matches — "/me/matches"', [
    "MyMatchesView · strength filter · 7-factor drawer",
    "Hide for me (private dismissal)",
], fc="#EEF4FF", ec=COBALT, title_size=9.8, body_size=8.0)
box(ax, 26.4, 33.1, 18.2, 4.4, 'Claims — "/me/claims"', [
    "MyClaimsView · declaration/history/responses",
    "evidence upload · cancel only PENDING/INFO_REQUESTED",
], fc="#EEF4FF", ec=COBALT, title_size=9.8, body_size=8.0)
box(ax, 47.8, 33.1, 18.2, 4.4, 'Handovers — "/me/handovers"', [
    "MyHandoversView · appointment/outcome/instructions",
    "claimant's collection record",
], fc="#EEF4FF", ec=COBALT, title_size=9.8, body_size=8.0)
box(ax, 69.2, 33.1, 12.6, 4.4, 'Profile — "/me/profile"', [
    "ProfileView · display name,",
    "affiliation, university ID, department",
], fc="#FFFFFF", ec=COBALT, title_size=9.8, body_size=8.0)

# User navigation
arrow(ax, (25.2, 43.2), (27.0, 45.4), "", color=COBALT, rad=-0.12, width=1.05)
arrow(ax, (25.2, 42.3), (45.0, 45.2), "Report a lost/found item", color=COBALT, rad=0.10,
      label_pos=(34.2, 42.0), label_size=7.6, width=1.05)
arrow(ax, (25.2, 41.5), (63.0, 45.0), "Edit own report", color=COBALT, rad=-0.20,
      style="dashed", label_pos=(54.5, 41.3), label_size=7.4, width=1.0)
# A compact AccountTabs navigation rail
ax.add_patch(FancyBboxPatch((28.0, 39.2), 61.0, 1.25, boxstyle="round,pad=0,rounding_size=0.35",
                            facecolor="#E8EEFF", edgecolor="#9DB7F5", linewidth=0.9, zorder=5))
ax.text(58.5, 39.82, "AccountTabs (rendered on every My desk page):  My reports  |  Matches  |  Claims  |  Handovers  |  Notifications  |  Profile",
        ha="center", va="center", fontsize=8.2, color=INK, zorder=6)
arrow(ax, (13.0, 40.6), (8.0, 37.5), "", color=COBALT, rad=-0.08, width=1.0)
arrow(ax, (20.0, 40.6), (30.0, 37.5), "", color=COBALT, rad=0.02, width=1.0)
arrow(ax, (22.0, 41.0), (49.0, 37.5), "", color=COBALT, rad=-0.08, width=1.0)

# Report create/edit outcomes back to My Reports
arrow(ax, (45.9, 43.4), (25.2, 40.9), "submit → SUBMITTED\nfor review", color=MUTED, style="dashed",
      rad=-0.22, label_pos=(36.0, 42.0), label_size=7.2)
arrow(ax, (63.0, 43.4), (25.2, 40.4), "saved / re-review", color=MUTED, style="dashed",
      rad=-0.30, label_pos=(58.0, 41.2), label_size=7.2)

# Claim submission: route through the gap between My reports and Report creation
claim_path = MplPath([(28.6, 51.3), (28.6, 48.9), (26.1, 48.9), (26.1, 35.3), (26.4, 35.3)],
                     [MplPath.MOVETO, MplPath.LINETO, MplPath.LINETO, MplPath.LINETO, MplPath.LINETO])
ax.add_patch(PathPatch(claim_path, fill=False, edgecolor=COBALT, linewidth=1.35,
                       linestyle=(0, (4, 2)), zorder=3))
ax.add_patch(FancyArrowPatch((26.1, 35.9), (26.4, 35.3), arrowstyle="-|>", mutation_scale=13,
                             color=COBALT, linewidth=1.35, zorder=3))
ax.text(53.5, 49.05,
        "item claim form (eligible signed-in non-owner: FOUND + PUBLISHED + AVAILABLE) → submit → My Claims: PENDING + declaration snapshot",
        ha="center", va="center", fontsize=7.1, color=COBALT, zorder=8,
        bbox=dict(boxstyle="round,pad=0.20", fc="white", ec=COBALT, lw=0.6, alpha=0.95))
# Notification deep links (all link targets are also documented inside the Notifications box)
arrow(ax, (88.4, 40.7), (68.0, 37.5), "MATCH_* / CLAIM_* deep links", color=COBALT,
      style="dashed", rad=0.18, label_pos=(81.0, 38.8), label_size=7.1)
arrow(ax, (88.4, 40.7), (47.0, 37.5), "claim / report event links", color=COBALT,
      style="dashed", rad=0.22, label_pos=(65.5, 41.3), label_size=7.1)

# ---------------- Staff / admin operational screens ----------------
diamond(ax, 8.2, 24.3, 9.6, 4.5, "STAFF or\nADMIN?", ["header link", "or /admin"])
arrow(ax, (10.5, 40.6), (8.2, 26.9), "header Admin/Staff link", color=PURPLE, style="dashed",
      rad=0.16, label_pos=(8.2, 29.2), label_size=7.2)
arrow(ax, (6.0, 22.8), (12.0, 50.2), "No → hidden / redirect Home", color=RED, style="dashed",
      rad=-0.25, label_pos=(4.3, 37.3), label_size=7.0)

# AdminTabs rail above the operational screens
ax.add_patch(FancyBboxPatch((14.0, 26.2), 83.4, 1.15, boxstyle="round,pad=0,rounding_size=0.32",
                            facecolor="#EFE9FF", edgecolor="#B8A3F0", linewidth=0.9, zorder=5))
ax.text(55.7, 26.77,
        "AdminTabs:  Analytics*  |  Moderation  |  Claims  |  Matches  |  Handovers  |  Safekeeping  |  Accounts*  |  Locations & data*  |  Audit*     (* admin-only)",
        ha="center", va="center", fontsize=8.0, color=INK, zorder=6)
arrow(ax, (13.0, 24.3), (15.5, 26.7), "Yes → /admin\n→ moderation", color=PURPLE,
      label_pos=(13.0, 28.15), label_size=7.1)

ops = [
    (14.8, 15.6, "Moderation", "/admin/moderation · queue filters", "drawer: checklist · photos · history", "staff comments vs ADMIN actions"),
    (31.4, 15.6, "Claims", "/admin/claims · review context", "declaration snapshot · evidence preview", "decision status + reason"),
    (48.0, 15.6, "Matches", "/admin/matches · status/strength", "confirm/dismiss + required reason", "7-factor breakdown/history"),
    (64.6, 15.6, "Handovers", "/admin/handovers · approved claims", "schedule/cancel/complete collection", "declaration + custody context"),
    (81.2, 16.0, "Safekeeping", "/admin/safekeeping · found report ID", "CustodyPanel/history · availability", "guidance settings (ADMIN)"),
]
for x, w, name, line1, line2, line3 in ops:
    box(ax, x, 20.3, w, 5.3, name, [
        line1, line2, line3,
    ], fc="#F3F0FF", ec=PURPLE, title_size=10.2, body_size=7.15)
    cx = x + w / 2
    arrow(ax, (cx, 26.2), (cx, 25.6), "", color=PURPLE, style="dashed", width=1.0)

# Cross-role effects
arrow(ax, (19.2, 25.6), (17.0, 51.3), "Publish → public board", color=GREEN, style="dashed",
      rad=0.22, label_pos=(11.7, 48.85), label_size=7.0)
arrow(ax, (36.5, 20.3), (43.0, 37.5), "claim decision → status + notification", color=GREEN,
      style="dashed", rad=-0.10, label_pos=(32.5, 30.65), label_size=6.9)
arrow(ax, (72.0, 20.3), (61.0, 37.5), "schedule/cancel/complete → notification", color=GREEN,
      style="dashed", rad=0.16, label_pos=(69.0, 30.65), label_size=6.9)
arrow(ax, (81.2, 22.7), (77.8, 22.7), "custody/availability context", color=PURPLE,
      style="dashed", label_pos=(79.3, 24.9), label_size=6.5)

# ---------------- Admin-only screens ----------------
diamond(ax, 10.2, 9.9, 10.0, 4.8, "is ADMIN?", ["requiresAdmin tab", "guard → Home if No"])
arrow(ax, (22.0, 20.3), (12.6, 12.3), "admin-only tab selected", color=AMBER,
      style="dashed", rad=0.12, label_pos=(18.8, 15.9), label_size=7.1)
arrow(ax, (5.2, 9.9), (3.2, 51.3), "No → Home (route guard redirect)", color=RED, style="dashed",
      rad=-0.10, label_pos=(4.4, 35.3), label_size=6.8)

ax.add_patch(FancyBboxPatch((20.0, 13.3), 74.4, 1.05, boxstyle="round,pad=0,rounding_size=0.30",
                            facecolor="#FFF0CC", edgecolor="#E1B457", linewidth=0.9, zorder=5))
ax.text(57.2, 13.82, "Admin-only tabs (AdminTabs):  Analytics  |  Accounts  |  Locations & data  |  Audit",
        ha="center", va="center", fontsize=8.0, color=INK, zorder=6)
arrow(ax, (15.2, 9.9), (20.4, 13.55), "Yes", color=AMBER, label_pos=(16.5, 12.3), label_size=7.3)

admin_nodes = [
    (20.0, 16.2, 'Analytics', '"/admin/analytics"', "metric cards · Chart.js + data tables"),
    (38.5, 15.4, 'Accounts', '"/admin/accounts"', "roles · status · affiliation verification"),
    (56.2, 17.4, 'Locations & data', '"/admin/reference"', "categories · campus/storage locations"),
    (76.0, 16.0, 'Audit', '"/admin/audit"', "filterable append-only activity log"),
]
for x, w, name, route, detail in admin_nodes:
    box(ax, x, 6.4, w, 6.2, f"{name} — {route}", [detail, "ADMIN-only route + backend rule"],
        fc="#FFF7E6", ec=AMBER, title_size=9.7, body_size=7.9)
    cx = x + w / 2
    arrow(ax, (cx, 13.3), (cx, 12.6), "", color=AMBER, style="dashed", width=1.0)

# Legend
legend_handles = [
    Line2D([0], [0], color=LINE, lw=1.5, marker=">", markersize=6, label="User navigation / UI action"),
    Line2D([0], [0], color=COBALT, lw=1.4, ls="--", marker=">", markersize=6, label="Deep link / claim / data effect"),
    Line2D([0], [0], color=PURPLE, lw=1.4, ls="--", marker=">", markersize=6, label="Role / AdminTabs navigation"),
    Line2D([0], [0], color=GREEN, lw=1.4, ls="--", marker=">", markersize=6, label="Workflow notification / public outcome"),
    Line2D([0], [0], color=RED, lw=1.4, ls="--", marker=">", markersize=6, label="Guard denial / redirect"),
]
leg = fig.legend(handles=legend_handles, loc="lower center", bbox_to_anchor=(0.5, 0.012),
                 ncol=5, frameon=False, fontsize=9.0, handlelength=2.8, columnspacing=1.8)
ax.text(50, 1.42,
        "Guard facts (router/index.ts): requiresAuth → {name:'login', query:{next: to.fullPath}}; requiresAdmin or requiresStaff failure → Home; guestOnly + authenticated → Home. "
        "My desk redirects /me → /me/reports; Admin redirects /admin → /admin/moderation. Backend Spring Security remains authoritative.",
        ha="center", va="center", fontsize=8.25, color=MUTED,
        bbox=dict(boxstyle="round,pad=0.32", fc="#F8FAFC", ec="#CBD5E1", lw=0.9))

plt.subplots_adjust(left=0.012, right=0.988, top=0.985, bottom=0.065)
fig.savefig(OUT / "ui_screen_flow.png", dpi=160)
fig.savefig(OUT / "ui_screen_flow.svg")
plt.close(fig)
print("wrote", OUT / "ui_screen_flow.png", "and .svg")
