from __future__ import annotations

from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageFilter


ROOT = Path(__file__).resolve().parents[2]
OUT = Path(__file__).resolve().parent / "figures"
OUT.mkdir(parents=True, exist_ok=True)


def font(size: int, bold: bool = False) -> ImageFont.FreeTypeFont:
    candidates = [
        Path(r"C:\Windows\Fonts\segoeuib.ttf" if bold else r"C:\Windows\Fonts\segoeui.ttf"),
        Path(r"C:\Windows\Fonts\arialbd.ttf" if bold else r"C:\Windows\Fonts\arial.ttf"),
    ]
    for candidate in candidates:
        if candidate.exists():
            return ImageFont.truetype(str(candidate), size=size)
    return ImageFont.load_default()


BG = "#071019"
PANEL = "#101d29"
PANEL_2 = "#0b1621"
LINE = "#2c4557"
TEXT = "#f3f8fb"
MUTED = "#9bb0bf"
CYAN = "#36d5e1"
CYAN_DIM = "#0c5d66"
AMBER = "#ffba3b"
RED = "#ff4f71"
GREEN = "#73e3ad"
PURPLE = "#b88cff"


def round_box(draw: ImageDraw.ImageDraw, box, fill, outline=LINE, radius=24, width=3):
    draw.rounded_rectangle(box, radius=radius, fill=fill, outline=outline, width=width)


def text_center(draw, box, value, face, fill=TEXT, y_offset=0):
    left, top, right, bottom = box
    bounds = draw.textbbox((0, 0), value, font=face)
    tw, th = bounds[2] - bounds[0], bounds[3] - bounds[1]
    draw.text(((left + right - tw) / 2, (top + bottom - th) / 2 + y_offset), value, font=face, fill=fill)


def arrow(draw, start, end, color=CYAN, width=8, label=None, label_color=MUTED, dashed=False):
    x1, y1 = start
    x2, y2 = end
    if dashed:
        segments = 12
        for i in range(segments):
            if i % 2 == 0:
                a = i / segments
                b = (i + 1) / segments
                draw.line((x1 + (x2-x1)*a, y1 + (y2-y1)*a, x1 + (x2-x1)*b, y1 + (y2-y1)*b), fill=color, width=width)
    else:
        draw.line((x1, y1, x2, y2), fill=color, width=width)
    import math
    angle = math.atan2(y2-y1, x2-x1)
    alen = 22
    for delta in (2.55, -2.55):
        draw.line((x2, y2, x2 + alen*math.cos(angle+delta), y2 + alen*math.sin(angle+delta)), fill=color, width=width)
    if label:
        face = font(24, True)
        bbox = draw.textbbox((0, 0), label, font=face)
        tx = (x1+x2)/2 - (bbox[2]-bbox[0])/2
        ty = (y1+y2)/2 - 34
        draw.rounded_rectangle((tx-12, ty-7, tx+bbox[2]-bbox[0]+12, ty+bbox[3]-bbox[1]+7), radius=10, fill=BG)
        draw.text((tx, ty), label, font=face, fill=label_color)


def module_box(draw, box, number, title, subtitle, accent):
    round_box(draw, box, PANEL, outline=accent, radius=28, width=4)
    x1, y1, x2, y2 = box
    draw.rounded_rectangle((x1+24, y1+23, x1+80, y1+79), radius=15, fill=accent)
    text_center(draw, (x1+24, y1+23, x1+80, y1+79), str(number), font(27, True), fill=BG, y_offset=-2)
    draw.text((x1+100, y1+20), title, font=font(31, True), fill=TEXT)
    draw.text((x1+100, y1+62), subtitle, font=font(20), fill=MUTED)


def architecture():
    W, H = 2400, 1130
    img = Image.new("RGB", (W, H), BG)
    # Quiet technical grid.
    grid = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(grid)
    for x in range(0, W, 80):
        gd.line((x, 0, x, H), fill=(27, 58, 76, 70), width=1)
    for y in range(0, H, 80):
        gd.line((0, y, W, y), fill=(27, 58, 76, 70), width=1)
    img = Image.alpha_composite(img.convert("RGBA"), grid).convert("RGB")
    draw = ImageDraw.Draw(img)

    draw.text((80, 54), "AgentScope software architecture", font=font(54, True), fill=TEXT)
    draw.text((82, 119), "Intent-aware monitoring and secure execution for a local tool-using agent", font=font(26), fill=MUTED)
    round_box(draw, (1960, 55, 2318, 118), "#0c2729", outline=CYAN_DIM, radius=26, width=2)
    text_center(draw, (1960, 55, 2318, 118), "LOCAL RUNTIME  •  NO DEPLOYMENT", font(20, True), fill=CYAN)

    # Entry surfaces.
    round_box(draw, (80, 220, 430, 410), PANEL, outline=CYAN, radius=28, width=4)
    draw.text((115, 253), "Operator dashboard", font=font(31, True), fill=TEXT)
    draw.text((115, 303), "React + TypeScript", font=font(23), fill=CYAN)
    draw.text((115, 342), "Contracts • runs • audit", font=font(20), fill=MUTED)

    round_box(draw, (80, 500, 430, 740), PANEL, outline=PURPLE, radius=28, width=4)
    draw.text((115, 535), "Agent runtime", font=font(31, True), fill=TEXT)
    draw.text((115, 587), "Scripted mode", font=font(23), fill=GREEN)
    draw.text((115, 627), "OpenRouter live mode", font=font(23), fill=PURPLE)
    draw.text((115, 680), "Guarded callbacks only", font=font(20), fill=MUTED)

    # Application boundary.
    round_box(draw, (545, 165, 1880, 765), PANEL_2, outline=LINE, radius=34, width=4)
    draw.text((590, 196), "Spring Boot application  •  authenticated REST + SSE", font=font(32, True), fill=TEXT)
    draw.line((590, 247, 1835, 247), fill=LINE, width=2)
    round_box(draw, (590, 272, 880, 397), "#0e202b", outline=CYAN_DIM, radius=24, width=3)
    draw.text((620, 294), "Task contract", font=font(28, True), fill=TEXT)
    draw.text((620, 341), "Review → confirm → lock", font=font(20), fill=MUTED)

    draw.text((590, 427), "EVERY TOOL PROPOSAL FOLLOWS ONE GUARDED PATH", font=font(20, True), fill=CYAN)
    module_box(draw, (590, 465, 940, 680), 1, "Monitor", "Validate • hash • lineage", CYAN)
    module_box(draw, (1005, 465, 1355, 680), 2, "Analyse", "Intent • labels • policy", AMBER)
    module_box(draw, (1420, 465, 1835, 680), 3, "Control", "Preview • approve • execute", RED)

    # OPA sidecar inside local runtime, outside app boundary.
    round_box(draw, (1070, 272, 1390, 397), "#281f0d", outline=AMBER, radius=24, width=3)
    draw.text((1105, 293), "OPA / Rego", font=font(29, True), fill=AMBER)
    draw.text((1105, 339), "Deterministic policy", font=font(20), fill=MUTED)

    # MCP tool boundary.
    round_box(draw, (1965, 195, 2320, 690), PANEL_2, outline=GREEN, radius=32, width=4)
    draw.text((2010, 227), "MCP tool boundary", font=font(30, True), fill=TEXT)
    draw.text((2010, 270), "Official SDK • stdio", font=font(20), fill=MUTED)
    for y, name, sub in [
        (325, "File server", "list • read • delete"),
        (435, "Email server", "read • draft • send"),
        (545, "Calendar server", "list • create • cancel"),
    ]:
        round_box(draw, (2010, y, 2275, y+95), "#0d2825", outline="#2f6b5d", radius=20, width=2)
        draw.text((2035, y+17), name, font=font(25, True), fill=GREEN)
        draw.text((2035, y+55), sub, font=font(17), fill=MUTED)

    # Data and evidence plane.
    round_box(draw, (545, 805, 1880, 1015), PANEL_2, outline=LINE, radius=32, width=4)
    draw.text((590, 829), "Evidence and persistence plane", font=font(29, True), fill=TEXT)
    stores = [
        (590, 875, 930, 975, "PostgreSQL", "contracts • calls • graphs"),
        (985, 875, 1340, 975, "Audit chain", "events • verification"),
        (1395, 875, 1835, 975, "Local runtime", "HMAC checkpoint • safe spans"),
    ]
    for x1, y1, x2, y2, title, sub in stores:
        round_box(draw, (x1, y1, x2, y2), "#0d1d29", outline=CYAN_DIM, radius=19, width=2)
        draw.text((x1+25, y1+15), title, font=font(24, True), fill=TEXT)
        draw.text((x1+25, y1+58), sub, font=font(17), fill=MUTED)

    # Flow arrows.
    arrow(draw, (430, 305), (545, 305), CYAN, 7, "REST / SSE")
    arrow(draw, (430, 590), (590, 590), PURPLE, 7, "tool proposal")
    arrow(draw, (940, 570), (1005, 570), CYAN, 8)
    arrow(draw, (1355, 570), (1420, 570), AMBER, 8)
    arrow(draw, (1835, 570), (1965, 570), GREEN, 8, "approved dispatch")
    arrow(draw, (1190, 465), (1190, 397), AMBER, 6, "policy query")
    arrow(draw, (770, 680), (770, 805), CYAN_DIM, 5, dashed=True)
    arrow(draw, (1180, 680), (1180, 805), CYAN_DIM, 5, dashed=True)
    arrow(draw, (1625, 680), (1625, 805), CYAN_DIM, 5, dashed=True)

    # Safety callout.
    round_box(draw, (80, 755, 430, 930), "#25111a", outline=RED, radius=28, width=3)
    draw.text((115, 783), "No bypass route", font=font(30, True), fill=RED)
    draw.text((115, 835), "Blocked proposals never", font=font(20), fill=TEXT)
    draw.text((115, 869), "reach the MCP transport.", font=font(20), fill=TEXT)

    draw.text((80, 1065), "Security boundary: synthetic File, Email and Calendar fixtures only • provider key remains backend-only", font=font(22), fill=MUTED)
    img.save(OUT / "agentscope-architecture.png", optimize=True)


def crop(source: str, box: tuple[int, int, int, int], target: str):
    image = Image.open(ROOT / source).convert("RGB")
    image.crop(box).save(OUT / target, quality=95, optimize=True)


def blocked_composite():
    source = Image.open(ROOT / r"web\.qa\full-ui-neon\desktop-1440-run-call-expanded.png").convert("RGB")
    graph = source.crop((275, 312, 1080, 965))
    activity = source.crop((275, 1000, 1080, 1415))
    W, H = 1800, 1250
    canvas = Image.new("RGB", (W, H), BG)
    draw = ImageDraw.Draw(canvas)
    draw.text((55, 28), "Prompt-injection enforcement evidence", font=font(40, True), fill=TEXT)
    draw.text((55, 80), "The prohibited route is recorded and stopped before the MCP transport.", font=font(23), fill=MUTED)
    left = graph.resize((1035, 840), Image.Resampling.LANCZOS)
    right = activity.resize((625, 322), Image.Resampling.LANCZOS)
    canvas.paste(left, (55, 145))
    canvas.paste(right, (1120, 160))
    draw.rounded_rectangle((53, 143, 1093, 989), radius=12, outline=CYAN_DIM, width=3)
    draw.rounded_rectangle((1118, 158, 1748, 485), radius=12, outline=RED, width=3)
    draw.text((1120, 545), "ENFORCEMENT RESULT", font=font(20, True), fill=CYAN)
    cards = [
        ("INJECTION SUSPECTED", AMBER),
        ("1 BLOCKED ROUTE", RED),
        ("SENT MESSAGE COUNT: 0", GREEN),
        ("AUDIT RECORDS: 14 / 14 VERIFIED", CYAN),
    ]
    for i, (label, color) in enumerate(cards):
        top = 590 + i * 118
        round_box(draw, (1120, top, 1745, top+88), PANEL, outline=color, radius=18, width=3)
        draw.text((1150, top+27), label, font=font(23, True), fill=color)
    draw.text((55, 1050), "Observed evidence", font=font(22, True), fill=CYAN)
    draw.text((55, 1090), "The file read completed; the external email proposal was classified as out of contract and blocked.", font=font(22), fill=TEXT)
    draw.text((55, 1132), "No approval or execution-start record was created for the blocked send.", font=font(22), fill=MUTED)
    canvas.save(OUT / "agentscope-blocked-run.png", quality=95, optimize=True)


def main():
    architecture()
    # The lineage capture is already a tightly framed, masked, privacy-safe figure.
    lineage = Image.open(ROOT / r"web\.qa\neon-lineage-7a2af46e\desktop-1440-graph.png").convert("RGB")
    lineage.save(OUT / "lineage-blocked-route.png", quality=95, optimize=True)
    blocked_composite()
    crop(r"web\.qa\full-ui-neon\desktop-1440-audit.png", (275, 305, 1400, 1090), "audit-trail.png")
    crop(r"web\.qa\full-ui-neon\desktop-1440-evaluation.png", (275, 105, 1402, 790), "evaluation-metrics.png")
    crop(r"web\.qa\full-ui-neon\desktop-1440-tools.png", (275, 92, 1402, 975), "mcp-tool-registry.png")
    crop(r"web\.qa\full-ui-neon\desktop-1440-new-task.png", (425, 150, 1015, 850), "new-task-dialog.png")


if __name__ == "__main__":
    main()
