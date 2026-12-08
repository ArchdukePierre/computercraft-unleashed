import html
import os
import re

from PIL import Image as PILImage
from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import inch
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.pdfmetrics import registerFontFamily
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (BaseDocTemplate, CondPageBreak, Flowable, Frame, Image, KeepTogether, NextPageTemplate,
                                PageBreak, PageTemplate, Paragraph, Spacer, Table, TableStyle)
from reportlab.platypus.tableofcontents import SimpleIndex, TableOfContents

import book_art
import book_content

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "UNLEASHED_HANDBOOK.pdf")

F = r"C:\Windows\Fonts"
pdfmetrics.registerFont(TTFont("Body", os.path.join(F, "cambria.ttc"), subfontIndex=0))
for name, file in [("Body-Bold", "cambriab.ttf"), ("Body-Italic", "cambriai.ttf"), ("Body-BoldItalic", "cambriaz.ttf"),
                   ("Mono", "consola.ttf"), ("Mono-Bold", "consolab.ttf"), ("Mono-Italic", "consolai.ttf"),
                   ("Mono-BoldItalic", "consolaz.ttf"), ("Head", "seguisb.ttf"), ("Head-Light", "segoeuil.ttf"),
                   ("Head-Regular", "segoeui.ttf"), ("Head-Black", "seguibl.ttf")]:
    pdfmetrics.registerFont(TTFont(name, os.path.join(F, file)))
registerFontFamily("Body", normal="Body", bold="Body-Bold", italic="Body-Italic", boldItalic="Body-BoldItalic")
registerFontFamily("Mono", normal="Mono", bold="Mono-Bold", italic="Mono-Italic", boldItalic="Mono-BoldItalic")

NAVY = colors.HexColor("#161D28")
INK = colors.HexColor("#20242B")
MUTED = colors.HexColor("#6C737F")
RULE = colors.HexColor("#DAD5CB")
PAPER = colors.HexColor("#F6F3EC")
ZEBRA = colors.HexColor("#FAF8F4")
GOLD = colors.HexColor("#E0A93A")
PARTS = {"I": "#1E8C7E", "II": "#C0801A", "III": "#6B50B4", "IV": "#2F6DB5"}

PAGE_W, PAGE_H = 7 * inch, 9.25 * inch
MX, MTOP, MBOT = 0.72 * inch, 0.9 * inch, 0.8 * inch
TEXT_W = PAGE_W - 2 * MX
BAND = 2.05 * inch


def style(name, font="Body", size=9.6, lead=13.2, **kw):
    kw.setdefault("textColor", INK)
    return ParagraphStyle(name, fontName=font, fontSize=size, leading=lead, **kw)


S = {
    "body": style("body", spaceAfter=5),
    "lead": style("lead", "Body-Italic", 11.4, 15.5, textColor=MUTED, spaceAfter=10),
    "cell": style("cell", size=8.2, lead=10.4),
    "cellh": style("cellh", "Head", 7.4, 9.6, textColor=colors.white),
    "li": style("li", leftIndent=15, bulletIndent=3, spaceAfter=2.5, bulletFontName="Body", bulletFontSize=9.6),
    "h2": style("h2", "Head", 13.2, 16.5, spaceBefore=15, spaceAfter=6),
    "h3": style("h3", "Head", 10.6, 13.5, spaceBefore=11, spaceAfter=4),
    "h4": style("h4", "Head", 9.2, 12, spaceBefore=8, spaceAfter=2.5),
    "code": style("code", "Mono", 7.7, 9.9),
    "sig": style("sig", "Mono-Bold", 8.5, 11),
    "desc": style("desc", size=9, lead=12, leftIndent=12, spaceAfter=2),
    "note": style("note", size=9, lead=12.2),
    "caption": style("caption", "Body-Italic", 8.4, 11, textColor=MUTED, alignment=TA_CENTER, spaceAfter=10),
    "toc0": style("toc0", "Head", 10.5, 14, spaceBefore=11),
    "toc1": style("toc1", "Body", 9.4, 13, leftIndent=10),
    "mini": style("mini", "Head-Regular", 7.8, 10.6, textColor=MUTED),
    "tiny": style("tiny", "Head", 5.8, 7, textColor=MUTED),
    "small": style("small", size=8.4, lead=11),
    "card": style("card", "Head", 10.4, 13),
    "cardv": style("cardv", size=8.3, lead=10.4),
    "grid": style("grid", size=5.4, lead=6.3, alignment=TA_CENTER),
    "rname": style("rname", "Head", 8.2, 10.2),
}


def esc(text):
    return html.escape(text, quote=False)


def inline(text):
    out = []
    for i, p in enumerate(text.split("`")):
        if i % 2:
            out.append('<font name="Mono" size="-0.6">' + esc(p) + "</font>")
        else:
            p = esc(p)
            p = re.sub(r"\*\*([^*]+)\*\*", r"<b>\1</b>", p)
            p = re.sub(r"(?<![\w*])\*([^*\s][^*]*)\*(?!\w)", r"<i>\1</i>", p)
            out.append(p)
    return "".join(out)


def boxed(inner, back, bar=None, pad=(8, 6)):
    t = Table([[inner]], colWidths=[TEXT_W])
    cmds = [("BACKGROUND", (0, 0), (-1, -1), back), ("LEFTPADDING", (0, 0), (-1, -1), pad[0] + (3 if bar else 0)),
            ("RIGHTPADDING", (0, 0), (-1, -1), pad[0]), ("TOPPADDING", (0, 0), (-1, -1), pad[1]),
            ("BOTTOMPADDING", (0, 0), (-1, -1), pad[1] + 1), ("ROUNDEDCORNERS", [3, 3, 3, 3])]
    if bar:
        cmds.append(("LINEBEFORE", (0, 0), (0, -1), 2.2, bar))
    t.setStyle(TableStyle(cmds))
    return t

class Marker(Flowable):
    def __init__(self, kind, **info):
        super().__init__()
        self.kind, self.info = kind, info
        self.width = self.height = 0

    def draw(self):
        pass


class Heading(Paragraph):
    def __init__(self, text, sty, plain):
        super().__init__(text, sty)
        self.plain = plain


class Doc(BaseDocTemplate):
    def __init__(self, path):
        super().__init__(path, pagesize=(PAGE_W, PAGE_H), leftMargin=MX, rightMargin=MX, topMargin=MTOP, bottomMargin=MBOT,
                         title="ComputerCraft: Unleashed. Handbook", author="Archduke",
                         subject="ComputerCraft: Unleashed 1.122.0 for Minecraft 1.20.1")

        def frame(top=MTOP):
            return Frame(MX, MBOT, TEXT_W, PAGE_H - top - MBOT, id="f", leftPadding=0, rightPadding=0, topPadding=0, bottomPadding=0)
        self.addPageTemplates([
            PageTemplate("cover", [frame()], onPage=self.cover),
            PageTemplate("plain", [frame()]),
            PageTemplate("part", [frame()], onPageEnd=self.part_page),
            PageTemplate("chapter", [frame(BAND + 0.3 * inch)], onPageEnd=self.chapter_page),
            PageTemplate("main", [frame()], onPageEnd=self.running),
        ])
        self.reset()

    def reset(self):
        self.part, self.chapter, self.section, self.keys = None, None, "", 0

    def beforeDocument(self):
        self.reset()

    def colour(self):
        return colors.HexColor(PARTS.get(self.part["num"], "#20242B")) if self.part else INK

    def cover(self, c, doc):
        c.saveState()
        c.setFillColor(NAVY)
        c.rect(0, 0, PAGE_W, PAGE_H, stroke=0, fill=1)
        for i, col in enumerate(PARTS.values()):
            c.setFillColor(colors.HexColor(col))
            c.rect(MX + i * 0.36 * inch, PAGE_H - 0.5 * inch, 0.3 * inch, 0.07 * inch, stroke=0, fill=1)
        logo = book_art.logo()
        if logo:
            c.drawImage(logo, MX - 4, PAGE_H - 3.5 * inch, 2.3 * inch, 2.3 * inch, mask="auto")
        c.setFillColor(colors.white)
        c.setFont("Head-Light", 30)
        c.drawString(MX, 4.5 * inch, "ComputerCraft:")
        c.setFillColor(GOLD)
        c.setFont("Head-Black", 46)
        c.drawString(MX - 2, 3.8 * inch, "Unleashed")
        c.setFillColor(colors.white)
        c.setFont("Head-Regular", 17)
        c.drawString(MX, 3.3 * inch, "The Handbook")
        c.setFillColor(colors.HexColor("#9AA4B2"))
        c.setFont("Head-Regular", 9)
        c.drawString(MX, 1.25 * inch, "Version 1.122.0 for Minecraft 1.20.1, Forge and Fabric")
        c.drawString(MX, 1.05 * inch, "An unofficial fork of CC: Tweaked")
        c.setFillColor(colors.white)
        c.setFont("Head", 10.5)
        c.drawString(MX, 0.7 * inch, "Archduke")
        c.restoreState()

    def part_page(self, c, doc):
        p = self.part
        c.saveState()
        c.setFillColor(self.colour())
        c.rect(0, 0, PAGE_W, PAGE_H, stroke=0, fill=1)
        c.setFillColor(colors.Color(1, 1, 1, 0.16))
        c.setFont("Head-Black", 190)
        c.drawRightString(PAGE_W - 0.4 * inch, 0.55 * inch, p["num"])
        c.setFillColor(colors.white)
        c.setFont("Head-Regular", 12)
        c.drawString(MX, PAGE_H - 2.6 * inch, "PART " + p["num"])
        c.setFont("Head-Black", 40)
        c.drawString(MX - 2, PAGE_H - 3.3 * inch, p["title"])
        c.setFont("Head-Regular", 10)
        y = PAGE_H - 4.1 * inch
        for n, title in p["chapters"]:
            c.setFont("Head", 10)
            c.drawRightString(MX + 0.28 * inch, y, str(n))
            c.setFont("Head-Regular", 10)
            c.drawString(MX + 0.45 * inch, y, title)
            y -= 0.235 * inch
        c.restoreState()

    def chapter_page(self, c, doc):
        ch = self.chapter
        c.saveState()
        c.setFillColor(self.colour())
        c.rect(0, PAGE_H - BAND, PAGE_W, BAND, stroke=0, fill=1)
        c.setFillColor(colors.Color(1, 1, 1, 0.14))
        c.setFont("Head-Black", 150)
        c.drawRightString(PAGE_W - 0.35 * inch, PAGE_H - BAND + 0.12 * inch, str(ch["n"]))
        c.setFillColor(colors.white)
        c.setFont("Head-Regular", 9.5)
        c.drawString(MX, PAGE_H - 0.78 * inch, ("PART %s  \u00b7  CHAPTER %d" % (self.part["num"], ch["n"])) if self.part and ch["n"] else "")
        title = Paragraph(esc(ch["title"]), style("ct", "Head-Black", 27, 30, textColor=colors.white))
        w, h = title.wrap(TEXT_W - 0.9 * inch, BAND)
        title.drawOn(c, MX, PAGE_H - BAND + 0.32 * inch)
        c.restoreState()
        self.footer(c)

    def footer(self, c):
        n = c.getPageNumber()
        c.saveState()
        c.setFont("Head", 8.2)
        c.setFillColor(INK)
        if n % 2:
            c.drawRightString(PAGE_W - MX, 0.46 * inch, str(n))
        else:
            c.drawString(MX, 0.46 * inch, str(n))
        c.restoreState()

    def running(self, c, doc):
        n = c.getPageNumber()
        odd = n % 2 == 1
        c.saveState()
        if self.chapter:
            c.setFont("Head-Regular", 7.6)
            c.setFillColor(MUTED)
            left = "%d  %s" % (self.chapter["n"], self.chapter["title"]) if self.chapter["n"] else self.chapter["title"]
            c.drawString(MX, PAGE_H - 0.56 * inch, left)
            c.drawRightString(PAGE_W - MX, PAGE_H - 0.56 * inch, self.section)
            c.setStrokeColor(RULE)
            c.setLineWidth(0.5)
            c.line(MX, PAGE_H - 0.63 * inch, PAGE_W - MX, PAGE_H - 0.63 * inch)
        if self.part:
            index = list(PARTS).index(self.part["num"])
            x = PAGE_W - 0.2 * inch if odd else 0
            y = PAGE_H - 1.5 * inch - index * 1.0 * inch
            c.setFillColor(self.colour())
            c.rect(x, y - 0.8 * inch, 0.2 * inch, 0.8 * inch, stroke=0, fill=1)
            c.setFillColor(colors.white)
            c.setFont("Head", 6.8)
            c.drawCentredString(x + 0.1 * inch, y - 0.43 * inch, self.part["num"])
        c.restoreState()
        self.footer(c)

    def afterFlowable(self, f):
        n = self.canv.getPageNumber()
        if isinstance(f, Marker):
            self.keys += 1
            key = "k%d" % self.keys
            self.canv.bookmarkPage(key)
            if f.kind == "part":
                self.part, self.chapter, self.section = f.info, None, ""
                text = "Part %s. %s" % (f.info["num"], f.info["title"])
                self.canv.addOutlineEntry(text, key, level=0, closed=False)
                self.notify("TOCEntry", (0, '<font color="%s">%s</font>' % (PARTS[f.info["num"]], text), n, key))
            else:
                self.chapter, self.section = f.info, ""
                text = ("%d. %s" % (f.info["n"], f.info["title"])) if f.info["n"] else f.info["title"]
                self.canv.addOutlineEntry(text, key, level=1 if self.part else 0, closed=True)
                self.notify("TOCEntry", (1, text, n, key))
        elif isinstance(f, Heading):
            self.keys += 1
            key = "k%d" % self.keys
            self.canv.bookmarkPage(key)
            self.canv.addOutlineEntry(f.plain, key, level=2 if self.part else 1, closed=True)
            self.section = f.plain

def table(b, tint):
    rows = b["rows"]
    ncol = max(len(r) for r in rows)
    rows = [r + [""] * (ncol - len(r)) for r in rows]
    widths = b.get("widths")
    if widths:
        widths = [TEXT_W * w for w in widths]
    else:
        lens = [max(min(len(re.sub(r"[`*]", "", r[c])), 60) for r in rows) + 4 for c in range(ncol)]
        widths = [TEXT_W * l / sum(lens) for l in lens]
        floor = 0.55 * inch
        short = [i for i, w in enumerate(widths) if w < floor]
        if short and len(short) < ncol:
            extra = sum(floor - widths[i] for i in short)
            big = [i for i in range(ncol) if i not in short]
            bigsum = sum(widths[i] for i in big)
            for i in short:
                widths[i] = floor
            for i in big:
                widths[i] -= extra * widths[i] / bigsum
    mono = set(b.get("mono") or [])
    data = []
    for ri, r in enumerate(rows):
        data.append([Paragraph(esc(c.upper()) if ri == 0 else ('<font name="Mono">' + esc(c) + "</font>") if ci in mono else inline(c),
                               S["cellh" if ri == 0 else "cell"]) for ci, c in enumerate(r)])
    t = Table(data, colWidths=widths, repeatRows=1, hAlign="LEFT")
    cmds = [("VALIGN", (0, 0), (-1, -1), "TOP"), ("LEFTPADDING", (0, 0), (-1, -1), 5), ("RIGHTPADDING", (0, 0), (-1, -1), 5),
            ("TOPPADDING", (0, 0), (-1, -1), 3.2), ("BOTTOMPADDING", (0, 0), (-1, -1), 3.6),
            ("BACKGROUND", (0, 0), (-1, 0), NAVY), ("LINEBELOW", (0, 0), (-1, 0), 1.6, tint),
            ("ROWBACKGROUNDS", (0, 1), (-1, -1), [colors.white, ZEBRA]), ("LINEBELOW", (0, 1), (-1, -1), 0.3, RULE)]
    t.setStyle(TableStyle(cmds))
    return [t, Spacer(1, 9)]


def code(b, tint):
    lines = []
    for line in b["text"].rstrip("\n").split("\n"):
        line = line.rstrip()
        while len(line) > 90:
            cut = line.rfind(" ", 40, 90)
            cut = cut if cut > 0 else 90
            lines.append(line[:cut])
            line = "    " + line[cut:].lstrip()
        lines.append(line)
    out = []
    for i in range(0, len(lines), 48):
        markup = "<br/>".join(esc(l).replace(" ", "&nbsp;") for l in lines[i:i + 48])
        out.append(boxed(Paragraph(markup, S["code"]), PAPER, tint))
    return out + [Spacer(1, 7)]


def note(b):
    warn = b["kind"] == "warn"
    colour = colors.HexColor("#C0801A" if warn else "#1E8C7E")
    label = '<font name="Head" size="7.2" color="%s">%s</font>&nbsp;&nbsp;' % (colour.hexval().replace("0x", "#"), "WATCH OUT" if warn else "TIP")
    return [boxed(Paragraph(label + inline(b["text"]), S["note"]), colors.HexColor("#FBF2DD" if warn else "#E7F4F1"), colour), Spacer(1, 8)]


def machines(b, tint):
    out = []
    for m in b["items"]:
        icon = book_art.icon(m["id"])
        chip = '&nbsp;&nbsp;<font name="Mono" size="7.6" color="#6C737F">%s</font>' % esc(m["type"]) if m["type"] != "none" else ""
        head = Paragraph(esc(m["name"]) + chip, S["card"])
        labels = ["TIER", "CASING", "POWER", "STARTS WITH"]
        values = [m["tier"], m["casing"], m["power"], m["starts"]]
        widths = [0.5 * inch, 0.85 * inch, 2.2 * inch]
        widths.append(TEXT_W - 0.62 * inch - sum(widths) - 14)
        facts = Table([[Paragraph(l, S["tiny"]) for l in labels], [Paragraph(inline(v), S["cardv"]) for v in values]], colWidths=widths)
        facts.setStyle(TableStyle([("LEFTPADDING", (0, 0), (-1, -1), 0), ("RIGHTPADDING", (0, 0), (-1, -1), 6),
                                   ("TOPPADDING", (0, 0), (-1, -1), 1), ("BOTTOMPADDING", (0, 0), (-1, -1), 0), ("VALIGN", (0, 0), (-1, -1), "TOP")]))
        picture = Image(icon, 0.42 * inch, 0.42 * inch) if icon else ""
        card = Table([[picture, [head, Spacer(1, 3), facts]]], colWidths=[0.62 * inch, TEXT_W - 0.62 * inch])
        card.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, -1), PAPER), ("ROUNDEDCORNERS", [3, 3, 3, 3]), ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
                                  ("LINEBEFORE", (0, 0), (0, -1), 2.2, tint), ("LEFTPADDING", (0, 0), (0, -1), 9),
                                  ("LEFTPADDING", (1, 0), (1, -1), 2), ("TOPPADDING", (0, 0), (-1, -1), 6), ("BOTTOMPADDING", (0, 0), (-1, -1), 7)]))
        out += [card, Spacer(1, 5)]
    return out + [Spacer(1, 4)]


def recipe_box(r):
    cell = 0.56 * inch
    data = []
    for y in range(3):
        row = []
        for x in range(3):
            name, ident = r["cells"][y * 3 + x], r["ids"][y * 3 + x]
            icon = book_art.icon(ident) if ident else None
            if icon:
                row.append([Image(icon, 0.25 * inch, 0.25 * inch), Paragraph(esc(name), S["grid"])])
            else:
                row.append(Paragraph(esc(name), S["grid"]))
        data.append(row)
    grid = Table(data, colWidths=[cell] * 3, rowHeights=[cell * 0.86] * 3)
    grid.setStyle(TableStyle([("GRID", (0, 0), (-1, -1), 0.5, RULE), ("VALIGN", (0, 0), (-1, -1), "MIDDLE"), ("ALIGN", (0, 0), (-1, -1), "CENTER"),
                              ("BACKGROUND", (0, 0), (-1, -1), ZEBRA), ("LEFTPADDING", (0, 0), (-1, -1), 1.5), ("RIGHTPADDING", (0, 0), (-1, -1), 1.5),
                              ("TOPPADDING", (0, 0), (-1, -1), 1), ("BOTTOMPADDING", (0, 0), (-1, -1), 1)]))
    icon = book_art.icon(r["id"])
    count = (' <font name="Head-Regular" color="#6C737F">\u00d7 %d</font>' % r["count"]) if r["count"] > 1 else ""
    kind = ' <font name="Body-Italic" size="6.6" color="#6C737F">any order</font>' if r["kind"] == "shapeless" else ""
    title = Paragraph(esc(r["name"]) + count + kind, S["rname"])
    head = Table([[Image(icon, 0.2 * inch, 0.2 * inch) if icon else "", title]], colWidths=[0.26 * inch if icon else 0.01, cell * 3 - (0.26 * inch if icon else 0.01)])
    head.setStyle(TableStyle([("LEFTPADDING", (0, 0), (-1, -1), 0), ("RIGHTPADDING", (0, 0), (-1, -1), 0), ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
                              ("TOPPADDING", (0, 0), (-1, -1), 0), ("BOTTOMPADDING", (0, 0), (-1, -1), 2)]))
    box = Table([[head], [grid]], colWidths=[cell * 3 + 4])
    box.setStyle(TableStyle([("LEFTPADDING", (0, 0), (-1, -1), 0), ("RIGHTPADDING", (0, 0), (-1, -1), 0), ("TOPPADDING", (0, 0), (-1, -1), 1),
                             ("BOTTOMPADDING", (0, 0), (-1, -1), 1)]))
    return box


def recipes(b):
    boxes = [recipe_box(r) for r in b["items"]]
    out = []
    for i in range(0, len(boxes), 3):
        row = boxes[i:i + 3] + [""] * (3 - len(boxes[i:i + 3]))
        t = Table([row], colWidths=[TEXT_W / 3] * 3, hAlign="LEFT")
        t.setStyle(TableStyle([("VALIGN", (0, 0), (-1, -1), "TOP"), ("LEFTPADDING", (0, 0), (-1, -1), 0), ("BOTTOMPADDING", (0, 0), (-1, -1), 9)]))
        out.append(t)
    return out + [Spacer(1, 3)]


def figure(b):
    path = book_art.figure(b["scene"], b["step"])
    if not path:
        print("  no picture for", b["scene"], b["step"])
        return []
    w, h = PILImage.open(path).size
    img = Image(path, TEXT_W, TEXT_W * h / w)
    frame = Table([[img]], colWidths=[TEXT_W])
    frame.setStyle(TableStyle([("LEFTPADDING", (0, 0), (-1, -1), 0), ("RIGHTPADDING", (0, 0), (-1, -1), 0), ("TOPPADDING", (0, 0), (-1, -1), 0),
                               ("BOTTOMPADDING", (0, 0), (-1, -1), 0), ("BOX", (0, 0), (-1, -1), 0.6, NAVY)]))
    return [KeepTogether([Spacer(1, 4), frame, Spacer(1, 4), Paragraph(inline(b["caption"]), S["caption"])])]


def story():
    blocks = book_content.build()
    part, chapter = None, None
    for b in blocks:
        if b["t"] == "part":
            part = b
            part["chapters"] = []
        elif b["t"] == "chapter":
            chapter = b
            chapter["sections"] = []
            part["chapters"].append((b["n"], b["title"]))
        elif b["t"] == "h2":
            chapter["sections"].append(b)

    out = [NextPageTemplate("plain"), Spacer(1, 1), PageBreak()]
    out += [Spacer(1, 4.4 * inch)]
    for line in ["ComputerCraft: Unleashed. The Handbook.", "For ComputerCraft: Unleashed 1.122.0, Minecraft 1.20.1.",
                 "ComputerCraft was created by Daniel Ratcliffe (dan200). CC: Tweaked is by SquidDev and its contributors. "
                 "ComputerCraft: Unleashed is by Archduke.",
                 "The mod's code is under the Mozilla Public License 2.0. The original ComputerCraft art, terminal font and help "
                 "pages are under the ComputerCraft Public License. Part IV and the language chapters are generated from the mod's "
                 "source and help pages. The pictures are scenes from the guide in the game.",
                 "The same book is in the game: open the Handbook app on any computer's home screen.",
                 "Minecraft is a trademark of Mojang Studios. This book and the mod are not made or endorsed by Mojang."]:
        out += [Paragraph(esc(line), S["small"]), Spacer(1, 5)]
    toc = TableOfContents(dotsMinLevel=1)
    toc.levelStyles = [S["toc0"], S["toc1"]]
    out += [PageBreak(), Paragraph("Contents", style("contents", "Head-Black", 26, 30, spaceAfter=6)), toc]

    tint = INK
    for b in blocks:
        t = b["t"]
        if t == "part":
            tint = colors.HexColor(PARTS[b["num"]])
            S["toc0"].textColor = INK
            out += [NextPageTemplate("part"), PageBreak(), Marker("part", num=b["num"], title=b["title"], chapters=b["chapters"]), Spacer(1, 1)]
        elif t == "chapter":
            out += [NextPageTemplate("chapter"), PageBreak(), Marker("chapter", n=b["n"], title=b["title"]),
                    Paragraph('<index item="%s"/>' % esc(b["title"]), style("x", size=1, lead=1)), NextPageTemplate("main")]
            if b["lead"]:
                out.append(Paragraph(inline(b["lead"]), S["lead"]))
            names = [("%s  %s" % (s["label"], s["text"])) for s in b["sections"]][:45]
            if len(names) > 1:
                cols = 3 if len(names) > 14 else 2
                per = -(-len(names) // cols)
                cells = [[Paragraph("<br/>".join(esc(n) for n in names[c * per:(c + 1) * per]), S["mini"]) for c in range(cols)]]
                mini = Table(cells, colWidths=[TEXT_W / cols] * cols)
                mini.setStyle(TableStyle([("VALIGN", (0, 0), (-1, -1), "TOP"), ("LEFTPADDING", (0, 0), (-1, -1), 0), ("TOPPADDING", (0, 0), (-1, -1), 0),
                                          ("BOTTOMPADDING", (0, 0), (-1, -1), 8), ("LINEBELOW", (0, 0), (-1, -1), 0.5, RULE)]))
                out += [mini, Spacer(1, 6)]
        elif t == "h2":
            shown = ('<font name="Mono-Bold">%s</font>' % esc(b["text"])) if b["mono"] else inline(b["text"])
            mark = '<font color="%s">%s</font>\u2002' % (tint.hexval().replace("0x", "#"), b["label"])
            out += [CondPageBreak(1.1 * inch), Heading(mark + shown, S["h2"], "%s %s" % (b["label"], b["text"]))]
        elif t == "h3":
            tag = ('  <font name="Head-Regular" size="7.2" color="%s">%s</font>' % (tint.hexval().replace("0x", "#"), esc(b["tag"]))) if b.get("tag") else ""
            index = ('<index item="%s"/>' % esc(b["index"])) if b.get("index") else ""
            out += [CondPageBreak(0.9 * inch), Paragraph(inline(b["text"]) + index + tag, S["h3"])]
        elif t == "h4":
            out.append(Paragraph(inline(b["text"]), S["h4"]))
        elif t == "p":
            out.append(Paragraph(inline(b["text"]), S["body"]))
        elif t == "li":
            out.append(Paragraph(inline(b["text"]), S["li"], bulletText=("%d." % b["n"]) if b["n"] else "\u2022"))
        elif t == "code":
            out += code(b, tint)
        elif t == "table":
            out += table(b, tint)
        elif t == "note":
            out += note(b)
        elif t == "machines":
            out += machines(b, tint)
        elif t == "recipes":
            out += recipes(b)
        elif t == "figure":
            out += figure(b)
        elif t == "sig":
            strip = Table([[Paragraph('%s<index item="%s"/>' % (esc(b["text"]), esc(b["index"])), S["sig"])]], colWidths=[TEXT_W])
            strip.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, -1), colors.HexColor("#EEF1F5")), ("LINEBEFORE", (0, 0), (0, -1), 2.2, tint),
                                       ("LEFTPADDING", (0, 0), (-1, -1), 8), ("TOPPADDING", (0, 0), (-1, -1), 2.5), ("BOTTOMPADDING", (0, 0), (-1, -1), 3.5)]))
            out += [CondPageBreak(0.7 * inch), Spacer(1, 7), strip, Spacer(1, 3)]
        elif t == "desc":
            out.append(Paragraph(inline(b["text"]), S["desc"]))
    out += [NextPageTemplate("chapter"), PageBreak(), Marker("chapter", n=0, title="Index"), NextPageTemplate("main"), Spacer(1, 2)]
    return out


def main():
    flow = story()
    index = SimpleIndex(dot=" . ", headers=True, name="index")
    index.setup(style("ix", size=7.6, lead=9.4), dot=" . ")
    flow.append(index)
    doc = Doc(OUT)
    doc.multiBuild(flow, canvasmaker=index.getCanvasMaker())
    print("wrote", OUT, doc.page, "pages", os.path.getsize(OUT) // 1024, "KB")


if __name__ == "__main__":
    main()
