from __future__ import annotations

import subprocess
from pathlib import Path

from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.units import mm
from reportlab.lib.utils import ImageReader
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen import canvas

ROOT = Path(__file__).resolve().parent
OUTPUT_PDF = ROOT / "SYNTACS_2026_Poster_Evaluation_Combined_Hardcoded.pdf"
IIT_LOGO = ROOT / "Indian_Institute_of_Technology_Ropar_logo.png"
SYNTACS_LOGO = ROOT / "SYNTACS(1).png"

# Poster IDs are intentionally hard coded in the required evaluation order.
POSTER_IDS = [
    13, 16, 20, 52, 56, 61, 62, 63, 12, 14, 19, 25, 29, 30, 33, 35, 46, 48, 57,
    11, 18, 21, 23, 27, 28, 41, 44, 49, 51, 64, 6, 22, 37, 39, 42, 43, 50, 53,
    55, 59, 60, 65, 24, 26, 31, 32, 34, 38, 45,
]

PRIMARY = colors.HexColor("#1D2F6F")
PRIMARY_SOFT = colors.HexColor("#EEF1F8")
ACCENT = colors.HexColor("#2F3744")
INK = colors.HexColor("#111827")
LINE = colors.HexColor("#CFD5DF")
LINE_STRONG = colors.HexColor("#AEB7C4")


def _find_font_file(family_name: str) -> str | None:
    try:
        result = subprocess.run(
            ["fc-list", ":", "file", "family"],
            capture_output=True,
            text=True,
            check=False,
        )
    except FileNotFoundError:
        return None

    target = family_name.lower()
    for line in result.stdout.splitlines():
        parts = line.split(":", 2)
        if len(parts) < 2:
            continue
        path = parts[0].strip()
        family = parts[1].lower()
        if target in family and path.lower().endswith((".ttf", ".otf")):
            return path
    return None


def _register_fonts() -> dict[str, str]:
    fonts = {
        "heading_regular": "Helvetica",
        "heading_bold": "Helvetica-Bold",
        "body_regular": "Helvetica",
        "body_bold": "Helvetica-Bold",
    }

    montserrat = _find_font_file("Montserrat")
    poppins = _find_font_file("Poppins")
    opensans = _find_font_file("Open Sans")

    if montserrat:
        pdfmetrics.registerFont(TTFont("MontserratCustom", montserrat))
        fonts["heading_regular"] = "MontserratCustom"
    elif poppins:
        pdfmetrics.registerFont(TTFont("PoppinsCustom", poppins))
        fonts["heading_regular"] = "PoppinsCustom"

    montserrat_bold = _find_font_file("Montserrat SemiBold") or _find_font_file("Montserrat Bold")
    poppins_bold = _find_font_file("Poppins SemiBold") or _find_font_file("Poppins Bold")
    if montserrat_bold:
        pdfmetrics.registerFont(TTFont("MontserratBoldCustom", montserrat_bold))
        fonts["heading_bold"] = "MontserratBoldCustom"
    elif poppins_bold:
        pdfmetrics.registerFont(TTFont("PoppinsBoldCustom", poppins_bold))
        fonts["heading_bold"] = "PoppinsBoldCustom"

    if opensans:
        pdfmetrics.registerFont(TTFont("OpenSansCustom", opensans))
        fonts["body_regular"] = "OpenSansCustom"

    opensans_bold = _find_font_file("Open Sans Semibold") or _find_font_file("Open Sans Bold")
    if opensans_bold:
        pdfmetrics.registerFont(TTFont("OpenSansBoldCustom", opensans_bold))
        fonts["body_bold"] = "OpenSansBoldCustom"

    return fonts


def _draw_checkbox(c: canvas.Canvas, center_x: float, center_y: float, size: float = 9) -> None:
    half = size / 2
    c.setStrokeColor(colors.HexColor("#7B8798"))
    c.setLineWidth(0.8)
    c.rect(center_x - half, center_y - half, size, size, stroke=1, fill=0)


def _draw_image_contained(c: canvas.Canvas, image_path: Path, x: float, y: float, w: float, h: float) -> None:
    if not image_path.exists():
        return
    img = ImageReader(str(image_path))
    iw, ih = img.getSize()
    scale = min(w / iw, h / ih)
    draw_w = iw * scale
    draw_h = ih * scale
    draw_x = x + (w - draw_w) / 2
    draw_y = y + (h - draw_h) / 2
    c.drawImage(img, draw_x, draw_y, draw_w, draw_h, preserveAspectRatio=True, mask="auto")


def _draw_form_page(c: canvas.Canvas, fonts: dict[str, str], poster_id: int) -> None:
    width, height = A4

    margin = 15 * mm
    content_x = margin
    content_w = width - (2 * margin)
    y = height - margin

    header_h = 30 * mm
    logo_w = 28 * mm
    logo_h = 22 * mm

    c.setStrokeColor(LINE_STRONG)
    c.setLineWidth(0.8)
    c.line(content_x, y - header_h, content_x + content_w, y - header_h)

    _draw_image_contained(c, IIT_LOGO, content_x, y - logo_h - 2 * mm, logo_w, logo_h)
    _draw_image_contained(c, SYNTACS_LOGO, content_x + content_w - logo_w, y - logo_h - 2 * mm, logo_w, logo_h)

    title_x = content_x + logo_w + 6 * mm
    title_w = content_w - (2 * logo_w) - 12 * mm

    c.setFillColor(PRIMARY)
    c.setFont(fonts["heading_bold"], 21)
    c.drawCentredString(title_x + title_w / 2, y - 10 * mm, "SYNTACS 2026")

    c.setFillColor(colors.HexColor("#233A7B"))
    c.setFont(fonts["heading_regular"], 10.3)
    c.drawCentredString(
        title_x + title_w / 2,
        y - 15.8 * mm,
        "Symposium on Novel Technologies and Advanced Computing Systems",
    )

    c.setFillColor(ACCENT)
    c.setFont(fonts["body_bold"], 9.6)
    c.drawCentredString(
        title_x + title_w / 2,
        y - 20.9 * mm,
        "Department of Computer Science and Engineering",
    )
    c.drawCentredString(
        title_x + title_w / 2,
        y - 25.2 * mm,
        "Indian Institute of Technology Ropar",
    )

    y -= header_h + 6 * mm

    def section_title(numbered_title: str) -> None:
        nonlocal y
        c.setFillColor(PRIMARY)
        c.setFont(fonts["heading_bold"], 11.8)
        c.drawString(content_x, y, numbered_title)
        y -= 6.2 * mm

    section_title("1. Poster Information")
    c.setFillColor(INK)
    c.setFont(fonts["body_bold"], 10.8)
    c.drawString(content_x, y, "Poster ID:")
    c.setStrokeColor(LINE_STRONG)
    c.setLineWidth(0.8)
    c.line(content_x + 23 * mm, y - 0.3 * mm, content_x + content_w, y - 0.3 * mm)
    c.setFillColor(INK)
    c.setFont(fonts["body_bold"], 10.8)
    c.drawString(content_x + 25 * mm, y, str(poster_id))
    y -= 9 * mm

    section_title("2. Evaluation Criteria")

    table_x = content_x
    table_w = content_w
    row_h = 13 * mm
    header_h_t = 10.5 * mm
    crit_w = table_w * 0.57
    score_w = (table_w - crit_w) / 5

    c.setFillColor(PRIMARY_SOFT)
    c.rect(table_x, y - header_h_t, table_w, header_h_t, stroke=0, fill=1)

    c.setStrokeColor(LINE)
    c.setLineWidth(0.7)
    c.rect(table_x, y - header_h_t, table_w, header_h_t, stroke=1, fill=0)

    c.setStrokeColor(LINE)
    c.line(table_x + crit_w, y, table_x + crit_w, y - header_h_t)
    for i in range(1, 5):
        xx = table_x + crit_w + i * score_w
        c.line(xx, y, xx, y - header_h_t)

    c.setFillColor(PRIMARY)
    c.setFont(fonts["heading_bold"], 10.8)
    c.drawString(table_x + 3 * mm, y - header_h_t / 2 - 3.2, "Criteria")
    for i, label in enumerate(["5", "4", "3", "2", "1"]):
        xx = table_x + crit_w + i * score_w + score_w / 2
        c.drawCentredString(xx, y - header_h_t / 2 - 3.2, label)

    y -= header_h_t

    criteria_rows = [
        "Visual Design & Appearance",
        "Presentation Skill",
        "Research Depth & Technicality",
        "Novelty & Real-World Impact",
    ]

    c.setFont(fonts["body_bold"], 10.2)
    for row in criteria_rows:
        c.setStrokeColor(LINE)
        c.setLineWidth(0.7)
        c.rect(table_x, y - row_h, table_w, row_h, stroke=1, fill=0)

        c.line(table_x + crit_w, y, table_x + crit_w, y - row_h)
        for i in range(1, 5):
            xx = table_x + crit_w + i * score_w
            c.line(xx, y, xx, y - row_h)

        c.setFillColor(colors.HexColor("#1F2C47"))
        c.drawString(table_x + 3 * mm, y - row_h / 2 - 3.0, row)

        for i in range(5):
            cx = table_x + crit_w + i * score_w + score_w / 2
            cy = y - row_h / 2
            _draw_checkbox(c, cx, cy, size=8.8)

        y -= row_h

    c.setFillColor(ACCENT)
    c.setFont(fonts["body_regular"], 9.6)
    c.drawString(
        content_x,
        y - 4.1 * mm,
        "5 = Excellent | 4 = Very Good | 3 = Good | 2 = Okay | 1 = Can Do Better",
    )
    y -= 10 * mm

    section_title("3. Award Nomination")
    c.setFillColor(ACCENT)
    c.setFont(fonts["body_regular"], 9.8)
    c.drawString(content_x, y, "You can nominate for multiple categories.")
    y -= 5.5 * mm

    awards = [
        "Best in Novelty & Real-World Impact",
        "Best Research Depth & Technicality",
        "Best Presentation",
        "Best Visual Design & Appearance",
    ]

    c.setFillColor(INK)
    c.setFont(fonts["body_regular"], 10.8)
    for label in awards:
        _draw_checkbox(c, content_x + 4.4, y - 2.2, size=8.8)
        c.drawString(content_x + 11, y - 5.4, label)
        y -= 8.2 * mm

    footer_line_y = margin + 8 * mm
    c.setStrokeColor(LINE_STRONG)
    c.setLineWidth(0.8)
    c.line(content_x, footer_line_y, content_x + content_w, footer_line_y)

    c.setFillColor(ACCENT)
    c.setFont(fonts["body_bold"], 9.8)
    c.drawCentredString(
        content_x + content_w / 2,
        footer_line_y - 4.7 * mm,
        "SYNTACS 2026 | IIT Ropar",
    )


def generate_combined() -> Path:
    fonts = _register_fonts()
    c = canvas.Canvas(str(OUTPUT_PDF), pagesize=A4)
    c.setTitle("SYNTACS 2026 Poster Evaluation Form (Combined)")
    c.setAuthor("SYNTACS 2026 Organizing Committee")
    c.setSubject("Combined Conference Poster Evaluation Forms")

    for poster_id in POSTER_IDS:
        _draw_form_page(c, fonts, poster_id)
        c.showPage()

    c.save()
    return OUTPUT_PDF


if __name__ == "__main__":
    output = generate_combined()
    print(f"{output} ({len(POSTER_IDS)} pages)")
