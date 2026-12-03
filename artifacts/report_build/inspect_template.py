from __future__ import annotations

import hashlib
import json
import zipfile
from pathlib import Path

from docx import Document
from docx.enum.style import WD_STYLE_TYPE
from docx.oxml.ns import qn


REFERENCE = Path(r"C:\Users\fimra\Desktop\SIMATS\DeadlineZero (192511019) & (192421252) Report.docx")
OUT_DIR = Path(r"C:\Users\fimra\Documents\ChatGPT\AgentScope\artifacts\report_build")


def emu_inches(value):
    return round(value.inches, 4) if value is not None else None


def color_value(color):
    if color is None:
        return None
    rgb = getattr(color, "rgb", None)
    return str(rgb) if rgb is not None else None


def run_spec(run):
    font = run.font
    return {
        "text": run.text,
        "bold": font.bold,
        "italic": font.italic,
        "underline": bool(font.underline) if font.underline is not None else None,
        "font": font.name,
        "size_pt": round(font.size.pt, 2) if font.size else None,
        "color": color_value(font.color),
        "all_caps": font.all_caps,
        "small_caps": font.small_caps,
    }


def para_spec(paragraph, index, location="body"):
    fmt = paragraph.paragraph_format
    ppr = paragraph._p.pPr
    page_break_before = None
    keep_with_next = None
    keep_together = None
    if ppr is not None:
        page_break_before = ppr.find(qn("w:pageBreakBefore")) is not None
        keep_with_next = ppr.find(qn("w:keepNext")) is not None
        keep_together = ppr.find(qn("w:keepLines")) is not None
    xml_text = paragraph._p.xml
    return {
        "location": location,
        "index": index,
        "style": paragraph.style.name if paragraph.style else None,
        "text": paragraph.text,
        "alignment": int(paragraph.alignment) if paragraph.alignment is not None else None,
        "left_indent_in": emu_inches(fmt.left_indent),
        "right_indent_in": emu_inches(fmt.right_indent),
        "first_line_indent_in": emu_inches(fmt.first_line_indent),
        "space_before_pt": round(fmt.space_before.pt, 2) if fmt.space_before else None,
        "space_after_pt": round(fmt.space_after.pt, 2) if fmt.space_after else None,
        "line_spacing": str(fmt.line_spacing) if fmt.line_spacing is not None else None,
        "page_break_before": page_break_before,
        "keep_with_next": keep_with_next,
        "keep_together": keep_together,
        "explicit_page_break": 'w:type="page"' in xml_text,
        "runs": [run_spec(run) for run in paragraph.runs],
    }


def cell_text(cell):
    return "\n".join(p.text for p in cell.paragraphs)


def table_spec(table, index):
    rows = []
    for r_index, row in enumerate(table.rows):
        rows.append({
            "index": r_index,
            "cells": [
                {
                    "index": c_index,
                    "text": cell_text(cell),
                    "width_in": emu_inches(cell.width),
                    "paragraphs": [para_spec(p, p_index, f"table[{index}].row[{r_index}].cell[{c_index}]") for p_index, p in enumerate(cell.paragraphs)],
                }
                for c_index, cell in enumerate(row.cells)
            ],
        })
    return {
        "index": index,
        "style": table.style.name if table.style else None,
        "rows": len(table.rows),
        "cols": len(table.columns),
        "column_widths_in": [emu_inches(col.width) for col in table.columns],
        "data": rows,
    }


def style_spec(style):
    font = style.font
    pf = style.paragraph_format if style.type == WD_STYLE_TYPE.PARAGRAPH else None
    return {
        "name": style.name,
        "type": int(style.type),
        "base_style": style.base_style.name if style.base_style else None,
        "font": font.name,
        "size_pt": round(font.size.pt, 2) if font.size else None,
        "bold": font.bold,
        "italic": font.italic,
        "color": color_value(font.color),
        "alignment": int(pf.alignment) if pf is not None and pf.alignment is not None else None,
        "space_before_pt": round(pf.space_before.pt, 2) if pf is not None and pf.space_before else None,
        "space_after_pt": round(pf.space_after.pt, 2) if pf is not None and pf.space_after else None,
        "line_spacing": str(pf.line_spacing) if pf is not None and pf.line_spacing is not None else None,
    }


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    doc = Document(REFERENCE)
    structure = {
        "reference": str(REFERENCE),
        "sha256": hashlib.sha256(REFERENCE.read_bytes()).hexdigest().upper(),
        "sections": [],
        "paragraphs": [para_spec(p, i) for i, p in enumerate(doc.paragraphs)],
        "tables": [table_spec(t, i) for i, t in enumerate(doc.tables)],
        "styles": [style_spec(s) for s in doc.styles if s.type in (WD_STYLE_TYPE.PARAGRAPH, WD_STYLE_TYPE.CHARACTER)],
        "headers": [],
        "footers": [],
    }
    for i, section in enumerate(doc.sections):
        structure["sections"].append({
            "index": i,
            "orientation": int(section.orientation),
            "start_type": int(section.start_type),
            "page_width_in": emu_inches(section.page_width),
            "page_height_in": emu_inches(section.page_height),
            "top_margin_in": emu_inches(section.top_margin),
            "bottom_margin_in": emu_inches(section.bottom_margin),
            "left_margin_in": emu_inches(section.left_margin),
            "right_margin_in": emu_inches(section.right_margin),
            "header_distance_in": emu_inches(section.header_distance),
            "footer_distance_in": emu_inches(section.footer_distance),
        })
        structure["headers"].append([para_spec(p, j, f"section[{i}].header") for j, p in enumerate(section.header.paragraphs)])
        structure["footers"].append([para_spec(p, j, f"section[{i}].footer") for j, p in enumerate(section.footer.paragraphs)])

    (OUT_DIR / "template_structure.json").write_text(json.dumps(structure, indent=2, ensure_ascii=False), encoding="utf-8")

    outline = []
    for p in structure["paragraphs"]:
        if p["text"].strip():
            flags = []
            if p["page_break_before"]:
                flags.append("pageBreakBefore")
            if p["explicit_page_break"]:
                flags.append("explicitPageBreak")
            outline.append(f"P{p['index']:04d} [{p['style']}] {' '.join(flags)} :: {p['text']}")
    for t in structure["tables"]:
        outline.append(f"TABLE {t['index']} [{t['style']}] {t['rows']}x{t['cols']}")
        for row in t["data"]:
            outline.append("  " + " | ".join(cell["text"].replace("\n", " / ") for cell in row["cells"]))
    for i, paras in enumerate(structure["headers"]):
        for p in paras:
            if p["text"].strip():
                outline.append(f"HEADER S{i} P{p['index']} [{p['style']}] :: {p['text']}")
    for i, paras in enumerate(structure["footers"]):
        for p in paras:
            if p["text"].strip():
                outline.append(f"FOOTER S{i} P{p['index']} [{p['style']}] :: {p['text']}")
    (OUT_DIR / "template_outline.txt").write_text("\n".join(outline), encoding="utf-8")

    package = []
    with zipfile.ZipFile(REFERENCE) as archive:
        for info in archive.infolist():
            data = archive.read(info.filename)
            package.append({
                "path": info.filename,
                "size": len(data),
                "sha256": hashlib.sha256(data).hexdigest(),
            })
    (OUT_DIR / "template_package_inventory.json").write_text(json.dumps(package, indent=2), encoding="utf-8")

    print(json.dumps({
        "paragraphs": len(doc.paragraphs),
        "tables": len(doc.tables),
        "sections": len(doc.sections),
        "styles": len(structure["styles"]),
        "package_parts": len(package),
    }))


if __name__ == "__main__":
    main()
