import re

TAGS = r"</?(?:kbd|span|abbr|code|em|strong|br|a|p|div|sup|sub|b|i)(?:\s[^<>]*)?/?>"
ENTITIES = {"hellip": "...", "amp": "&", "lt": "<", "gt": ">", "nbsp": " ", "quot": '"', "mdash": ", ", "ndash": "-"}
WARN = ("WARNING", "CAUTION", "IMPORTANT", "DANGER")
FIXES = [
    ("with the exception that Optional, Optional) and Optional, Optional) transfer to/from the turtle's inventory, rather than taking an inventory name.",
     "except that `pushItems` and `pullItems` move items to and from the turtle's own inventory, and take no inventory name."),
    ("This has largely the same methods and shape as AbstractInventoryMethods,", "It has much the same methods as an inventory,"),
]


def clean(text):
    if not text:
        return text
    text = re.sub(r"^\s*SPDX-FileCopyrightText:.*?SPDX-License-Identifier:\s*\S+\s*(?:\[\[-\s*)?", "", text, flags=re.S)
    text = re.sub(r"\s##+\s.*$", "", text, flags=re.S)
    text = re.sub(r"\s*\[[\w -]+\]:\s*https?://\S+", "", text)
    text = text.replace("�", "'")
    for old, new in FIXES:
        text = text.replace(old, new)
    text = re.sub(r"\[((?:[^\[\]`]|`[^`]*`)+)\]\((?:https?:|\.\.?/|/|#)[^)\s]*\)", r"\1", text)
    text = re.sub(r"\[([^\[\]`]*[A-Za-z][^\[\]`]*)\]`[^`]+`", r"\1", text)
    text = re.sub(r"<abbr[^<>]*>\s*(?:&hellip;|\.\.\.)\s*</abbr>", "...", text)
    parts = text.split("`")
    for i in range(0, len(parts), 2):
        p = parts[i]
        p = re.sub(r"\[([^\[\]]*[A-Za-z][^\[\]]*)\]\[[\w -]*\]", r"\1", p)
        p = re.sub(TAGS, "", p)
        p = re.sub(r"&(\w+);", lambda m: ENTITIES.get(m.group(1), m.group(0)), p)
        p = re.sub(r"(?<![\w*])_([A-Za-z][^_]*?)_(?!\w)", r"*\1*", p)
        parts[i] = p
    text = "`".join(parts)
    return re.sub(r"[ \t]{2,}", " ", text).strip()


def html_table(html):
    rows = [["Colour", "Decimal", "Hex", "Paint", "Palette", "RGB"]]
    body = html.split("<tbody>", 1)[-1]
    for tr in re.findall(r"<tr>(.*?)</tr>", body, flags=re.S):
        cells = [re.sub(r"<[^<>]+>", "", c).strip() for c in re.findall(r"<td[^<>]*>(.*?)</td>", tr, flags=re.S)]
        cells = [c for c in cells if c]
        if len(cells) == 6:
            rows.append(["`%s`" % cells[0]] + cells[1:])
    return rows if len(rows) > 1 else None


def callouts(text):
    pieces = re.split(r"(?:^|\s)>\s*\[!(\w+)\]", text)
    notes = []
    for k in range(1, len(pieces), 2):
        body = re.sub(r"(?:^|\s)>(?=\s|$)", " ", pieces[k + 1])
        body = re.sub(r"\s+", " ", body).strip()
        body = re.sub(r"\s*Let's say we have a monitor.*$", "", body)
        body = body.replace(": - ", ": ").replace(". - ", ". ")
        if body:
            notes.append(("warn" if pieces[k].upper() in WARN else "tip", body))
    return pieces[0].strip(), notes


def clean_blocks(blocks):
    out = []
    for b in blocks:
        kind = b["t"]
        if kind in ("code", "sig", "part", "figure", "recipes", "machines"):
            if kind == "figure":
                b["caption"] = clean(b["caption"])
            out.append(b)
            continue
        if kind == "chapter":
            b["lead"] = clean(b.get("lead", ""))
            out.append(b)
            continue
        if kind == "table":
            b["rows"] = [[clean(c) for c in row] for row in b["rows"]]
            out.append(b)
            continue

        text = b.get("text", "")
        table = None
        if "<table" in text:
            text, html = text.split("<table", 1)
            table = html_table(html)
        text, notes = callouts(text)
        text = clean(text)
        if text or kind not in ("p", "desc", "li"):
            b["text"] = text
            out.append(b)
        if table:
            out.append({"t": "table", "rows": table, "widths": [0.26, 0.13, 0.13, 0.1, 0.15, 0.23], "mono": False})
        for note_kind, body in notes:
            out.append({"t": "note", "kind": note_kind, "text": clean(body)})
    return out
