import book_clean
import glob
import json
import os
import re

from book_tables import ENERGY, FORK_EVENTS, MACHINES, NAMING, ORES, RUST_TYPES, TIERS, WIND

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
HELP = os.path.join(ROOT, "projects", "core", "src", "main", "resources", "data", "computercraft", "lua", "rom", "help")
ADV = os.path.join(ROOT, "projects", "common", "src", "main", "resources", "data", "computercraft", "advancements", "unleashed")
DATA = json.load(open(os.path.join(HERE, "book_data.json"), encoding="utf-8"))
LANG = DATA["lang"]

MACHINES.update({
    "vault_core": ("vault", "1", "Basic", "uses 1 FE an item moved", "nothing"),
    "auto_sorter": ("auto_sorter", "1", "Basic", "uses 1 FE an item moved", "nothing"),
    "quantum_teleporter": ("quantum_teleporter", "4", "Reinforced", "uses 1,000 FE a trip and up", "a crystal of a pair"),
    "quantum_item_teleporter": ("quantum_item_teleporter", "3", "Reinforced", "uses 10 FE an item", "a crystal of a pair"),
})
FORK_EVENTS.update({
    "quantum_teleport": "Someone left from or arrived at a Quantum Teleporter.",
    "quantum_items": "A Quantum Item Teleporter sent or received items.",
})
EXTRA_EVENTS = [
    {"name": "quantum_teleport", "origin": "fork", "fields": "side: String, what: String, name: String"},
    {"name": "quantum_items", "origin": "fork", "fields": "side: String, what: String, count: i32"},
]

TIDY = [
    (r"sized like a real one", "sized like a full-scale turbine"), (r"as real ones are", "as on wind farms"),
    (r"match real Python", "match CPython"), (r"differently from real Python", "differently from CPython"),
    (r"a real operating system", "an operating system"), (r"on a real JVM", "on a JVM"), (r"\breal threads", "native threads"),
    (r"like on a real machine", "as on a PC"), (r"a real quantum computer", "a quantum computer"),
    (r"as people usually write them", "as usually written"), (r"\bfor just the\b", "for the"), (r"\bjust that\b", "only that"),
    (r"\bjust the name\b", "only the name"), (r"\bjust like\b", "like"), (r"\bjust\s+", ""), (r"\bsimply\s+", ""),
    (r"\bin order to\b", "to"), (r"\bNote that\s+(\w)", lambda m: m.group(1).upper()), (r"\bvarious\s+", ""),
    (r" - (?=[a-z])", ": "),
]


def tidy(text):
    parts = text.split("`")
    for i in range(0, len(parts), 2):
        for pat, rep in TIDY:
            parts[i] = re.sub(pat, rep, parts[i])
    return re.sub(r"\[`([^`]+)`\]", r"`\1`", "`".join(parts))


def P(text):
    return {"t": "p", "text": tidy(text)}


def T(rows, widths=None, mono=()):
    return {"t": "table", "rows": [[tidy(c) for c in r] for r in rows], "widths": widths, "mono": list(mono)}


def name_of(ident):
    path = ident.split(":")[-1]
    return LANG.get(f"item.computercraft.{path}") or LANG.get(f"block.computercraft.{path}") or path.replace("_", " ").title()

def recipe_item(r):
    cells, ids = [""] * 9, [""] * 9
    if r["kind"] == "shaped":
        for y, row in enumerate(r["pattern"]):
            for x, ch in enumerate(row):
                if ch != " ":
                    cells[y * 3 + x] = r["key"][ch]
                    ids[y * 3 + x] = r.get("key_ids", {}).get(ch, "")
    else:
        for i, ing in enumerate(r["ingredients"]):
            cells[i] = ing
            ids[i] = (r.get("ingredient_ids") or [""] * 9)[i]
    return {"name": r["result"], "count": r["count"], "kind": r["kind"], "cells": cells, "ids": ids, "id": r["result_id"]}


def recipes_for(ids):
    found = []
    for i in ids:
        rs = [r for r in DATA["recipes"] if r["kind"] in ("shaped", "shapeless") and r.get("result_id") == "computercraft:" + i
              and not r["id"].endswith(("_from_block", "_from_nuggets"))]
        found += rs[:2]
    return [{"t": "recipes", "items": [recipe_item(r) for r in found]}] if found else []


def all_recipes():
    rs = [r for r in DATA["recipes"] if r["kind"] in ("shaped", "shapeless")]
    rs.sort(key=lambda r: (r["result"].lower(), r["id"]))
    return [{"t": "recipes", "items": [recipe_item(r) for r in rs]}]


def machine_power(machine):
    rs = [r for r in DATA["recipes"] if r["kind"] == "machine" and r["machine"] == machine]
    per = sorted({(r["energy"] + r["time"] - 1) // r["time"] for r in rs})
    return ("%d to %d" % (per[0], per[-1])) if len(per) > 1 else str(per[0]) if per else "?"


def machines(ids):
    items = []
    for i in ids:
        ptype, tier, casing, power, starts = MACHINES[i]
        if "%s" in power:
            power = power % machine_power(i)
        items.append({"id": "computercraft:" + i, "name": name_of(i), "type": ptype, "tier": tier, "casing": casing,
                      "power": power, "starts": starts})
    return [{"t": "machines", "items": items}]


def machine_recipes(machine):
    rows = [["Inputs", "Output", "Extra", "Time", "FE/t", "FE in all"]]
    for r in sorted([r for r in DATA["recipes"] if r["kind"] == "machine" and r["machine"] == machine], key=lambda r: r["result"] + r["id"]):
        ins = ", ".join(("%d %s" % (c, n)) if c > 1 else n for n, c in r["inputs"])
        out = ("%d %s" % (r["count"], r["result"])) if r["count"] > 1 else r["result"]
        extra = ("%s, %d%%" % (r["extra"], round(r["chance"] * 100))) if r["extra"] else ""
        rows.append([ins, out, extra, ("%g s" % (r["time"] / 20)), str((r["energy"] + r["time"] - 1) // r["time"]), "{:,}".format(r["energy"])])
    title = {"crusher": "Crusher", "arc_furnace": "Arc Furnace", "centrifuge": "Centrifuge"}[machine]
    return [{"t": "h3", "text": title}, T(rows, [0.27, 0.2, 0.2, 0.09, 0.09, 0.15])]


def smelting():
    rows = [["Input", "Output", "Furnace time"]]
    for r in sorted([r for r in DATA["recipes"] if r["kind"] == "smelting"], key=lambda r: (r["result"], r["input"])):
        rows.append([r["input"], r["result"], "%g s (blast furnace: %g s)" % (r["time"] / 20, r["time"] / 40)])
    return [T(rows, [0.38, 0.3, 0.32])]


CODE_WORDS = ("local ", "end", "}", "{", "for ", "while ", "if ", "else", "return", "import ", "from ", "fn ", "let ", "def ",
              "func ", "class ", "public ", "using ", "#include", "loop", "var ", "int ", "print", "use ", "package ")


def looks_like_code(line):
    s = line.strip()
    if line.startswith("  "):
        return True
    if re.search(r"[.:]$", s) and len(s.split()) >= 6 and not re.search(r"[;{})]\s*$", s[:-1] + " "):
        return False
    if s.startswith(CODE_WORDS) or re.search(r"[;{}]$|^\}|\)$|::|->|=>|:=", s):
        return True
    return bool(re.match(r"^[\w.\[\]\"', ]+\s*=\s*\S", s)) or bool(re.match(r"^[\w.:]+\([^)]*\)\s*$", s)) or bool(re.match(r"^[\w.]+$", s) and "." in s)


def is_prose(line):
    s = line.strip()
    return not line.startswith(" ") and len(s.split()) >= 6 and bool(re.search(r"[.:]$", s)) and not looks_like_code(line)



def help_page(name):
    text = open(os.path.join(HELP, name + ".txt"), encoding="utf-8").read()
    out = []
    for stanza in re.split(r"\n\s*\n", text):
        lines = [l.rstrip() for l in stanza.split("\n") if l.strip()]
        if not lines:
            continue
        first = lines[0].strip()
        if not lines[0].startswith(" ") and first.endswith(":") and len(first) < 48 and ". " not in first:
            out.append({"t": "h4", "text": first[:-1]})
            lines = lines[1:]
        if not lines:
            continue
        if len(lines) >= 3 and lines[0].strip().endswith(":") and ". " not in lines[0] and len(lines[0]) < 90 and not lines[0].startswith(" ") and not re.search(r"[=({]", lines[0])                 and all(looks_like_code(l) for l in lines[1:]):
            out.append({"t": "h4", "text": lines[0].strip()[:-1]})
            lines = lines[1:]
        if len(lines) >= 2 and re.match(r"^[A-Z][\w', -]*$", lines[0]) and len(lines[0].split()) <= 5 and is_prose(lines[1]):
            out.append({"t": "h4", "text": lines[0].strip()})
            lines = lines[1:]
        code = []

        def flush_code():
            if code:
                out.append({"t": "code", "text": "\n".join(code)})
                code.clear()

        def emit(group):
            for line in group:
                if line.startswith("  "):
                    code.append(line[2:])
                    continue
                flush_code()
                s = line.strip()
                if re.match(r"^[\w.]+\s*\([^)]*\)(\s*,\s*[\w.]+\s*\([^)]*\))*\s*(-\s+.*)?$", s):
                    m = re.match(r"^(.*?\))(\s+-\s+(.*))?$", s)
                    calls, rest = m.group(1), m.group(3)
                    calls_md = ", ".join("`%s`" % c.strip() for c in re.findall(r"[\w.]+\s*\([^)]*\)", calls))
                    out.append({"t": "desc", "text": tidy(calls_md + ((": " + rest) if rest else ""))})
                else:
                    s = re.sub(r'(?<![`\w])([\w.]+\([^()]*\)|"[a-z_]+")(?![`\w])', r"`\1`", s)
                    lead = re.match(r"^((?:[A-Z][\w-]*\s?){1,4}(?:\([^)]*\))?):\s", s)
                    if lead and not s.startswith(("Usage", "Example", "Note")) and not lead.group(1).strip().endswith("ComputerCraft"):
                        s = "**" + lead.group(1).strip() + ":** " + s[lead.end():]
                    out.append(P(s))
            flush_code()

        groups = []
        for line in lines:
            prose = is_prose(line)
            if groups and groups[-1][0] == prose:
                groups[-1][1].append(line)
            else:
                groups.append((prose, [line]))
        for prose, group in groups:
            codey = sum(looks_like_code(l) for l in group)
            if not prose and len(group) >= 2 and codey >= 0.7 * len(group) and any(re.search(r"[=({]", l) for l in group):
                pad = min(len(l) - len(l.lstrip()) for l in group)
                out.append({"t": "code", "text": "\n".join(l[pad:] for l in group)})
            else:
                emit(group)
    return out


def method_entry(mod, m):
    params = []
    for p in m["params"]:
        piece = "%s: %s" % (p["name"], p["type"])
        params.append("[" + piece + "]" if p["optional"] else piece)
    out = [{"t": "sig", "text": "%s(%s)" % (m["name"], ", ".join(params)), "index": "%s (%s)" % (m["name"], mod)}]
    desc = m["desc"] or ("Craft a recipe from the items in the turtle's inventory." if m["name"] == "craft" else "")
    for chunk in [c for c in desc.split("\n\n") if c.strip()][:3]:
        out.append({"t": "desc", "text": tidy(re.sub(r"\s+", " ", chunk.strip()))})
    for p in m["params"]:
        if p["desc"]:
            out.append({"t": "desc", "text": tidy("**%s**: %s" % (p["name"], p["desc"]))})
    for r in m["returns"]:
        out.append({"t": "desc", "text": tidy(lua_return(r))})
    if m["aliases"]:
        out.append({"t": "desc", "text": "Also called: " + ", ".join("`%s`" % a for a in m["aliases"])})
    return out


def reference(origin, h2):
    out, seen = [], {}
    for mod in DATA["modules"]:
        if mod["origin"] != origin or mod["module"] in ("http", "peripheral"):
            continue
        if mod["module"] in seen:
            have = seen[mod["module"]]
            extra = [m for m in mod["methods"] if m["name"] not in have]
            if extra:
                out.append({"t": "h3", "text": "On a pocket computer"})
                for m in extra:
                    out += method_entry(mod["module"], m)
            continue
        seen[mod["module"]] = {m["name"] for m in mod["methods"]}
        out.append(h2(mod["module"], True))
        if mod["desc"]:
            for chunk in [c for c in mod["desc"].split("\n\n") if c.strip()][:2]:
                out.append(P(re.sub(r"\s+", " ", chunk.strip())))
        rows = [["Method", "Does"]] + [["`%s`" % m["name"], (m["desc"].split(". ")[0].strip().rstrip(".") + ".") if m["desc"] else ""]
                                       for m in mod["methods"]]
        out.append(T(rows, [0.32, 0.68]))
        for m in mod["methods"]:
            out += method_entry(mod["module"], m)
    return out


LUA_TYPES = {"string", "number", "boolean", "table", "function", "any", "nil", "true", "false", "thread", "userdata"}
NOT_TYPES = {"The", "A", "An", "If", "When", "Whether", "This", "Any"}


def _lua_modifier(s):
    m = re.match(r"^\[((?:\d+|opt(?:=[^\],]*)?)(?:\s*,\s*(?:\d+|opt(?:=[^\],]*)?))*)\]\s*", s)
    if not m:
        return None, False, None, s
    form, optional, default = None, False, None
    for piece in [p.strip() for p in m.group(1).split(",")]:
        if piece.isdigit():
            form = piece
        else:
            optional = True
            if "=" in piece:
                default = piece.split("=", 1)[1]
    return form, optional, default, s[m.end():]


def _lua_token(s):
    s = s.lstrip()
    if s[:1] in "{(" or s.startswith("function("):
        depth = 0
        for i, ch in enumerate(s):
            if ch in "{(":
                depth += 1
            elif ch in "})":
                depth -= 1
                if depth == 0:
                    j = i + 1 + re.match(r"\S*", s[i + 1:]).end()
                    return s[:j], s[j:].lstrip()
        return "", s
    m = re.match(r"\S+", s)
    return (m.group(0), s[m.end():].lstrip()) if m else ("", s)


def _lua_is_type(tok):
    if not tok or tok in NOT_TYPES or tok == "...":
        return False
    if tok[:1] in "{(" or tok.startswith("function") or "|" in tok:
        return True
    bare = tok[:-3] if tok.endswith("...") else tok
    return bare in LUA_TYPES or bare[:1].isupper() or ("." in bare and bare.replace(".", "").isidentifier())


def _lua_facts(kind, form, optional, default):
    facts = []
    if kind:
        facts.append(kind if re.fullmatch(r"[\w.]+", kind) else "`%s`" % kind)
    if optional:
        facts.append("optional")
    if default:
        facts.append("default `%s`" % default.strip('"'))
    if form:
        facts.append("form %s" % form)
    return " (%s)" % ", ".join(facts) if facts else ""


def lua_param(line):
    form, optional, default, rest = _lua_modifier(line.strip())
    first, after = _lua_token(rest)
    if _lua_is_type(first):
        kind = first
        name, after = _lua_token(after)
    else:
        kind, name = "", first
    text = "**%s**%s" % (name, _lua_facts(kind, form, optional, default))
    return text + (": " + after if after else "")


def lua_return(line):
    form, optional, default, rest = _lua_modifier(line.strip())
    first, after = _lua_token(rest)
    kind = first if _lua_is_type(first) else ""
    if not kind:
        after = rest
    text = "Returns" + _lua_facts(kind, form, False, None)
    return text + (": " + after if after else "")


def lua_apis(h2):
    out = []
    for api in DATA["lua_apis"]:
        out.append(h2(api["name"].replace("http.http", "http"), True))
        if api["desc"]:
            out.append(P(re.sub(r"\s+", " ", api["desc"].split("\n\n")[0])))
        for f in api["functions"]:
            fname = f["name"].replace("http.http.", "http.")
            out.append({"t": "sig", "text": "%s(%s)" % (fname, f["args"]), "index": fname})
            for chunk in [c for c in f["desc"].split("\n\n") if c.strip()][:2]:
                out.append({"t": "desc", "text": tidy(re.sub(r"\s+", " ", chunk.strip()))})
            for p in f["params"]:
                out.append({"t": "desc", "text": tidy(lua_param(p))})
            for r in f["returns"]:
                out.append({"t": "desc", "text": tidy(lua_return(r))})
    return out


def events():
    out = []
    for e in sorted(DATA["events"] + EXTRA_EVENTS, key=lambda e: e["name"]):
        out.append({"t": "h3", "text": "`%s`" % e["name"], "tag": "" if e["origin"] == "cct" else "added by this fork", "index": e["name"] + " (event)"})
        if e["origin"] == "fork":
            out.append(P(FORK_EVENTS.get(e["name"], "")))
            vals = [v.strip() for v in e["fields"].split(",") if v.strip()]
            rows = [["Value", "Name", "Type"]]
            for k, v in enumerate(vals, 1):
                n, t = [x.strip() for x in v.split(":")]
                rows.append([str(k), n, RUST_TYPES.get(t, t)])
            if vals:
                out.append(T(rows, [0.12, 0.4, 0.48]))
        else:
            out += markdown(e["text"], event=True)
    return out


def advancements():
    adv = {}
    for path in glob.glob(os.path.join(ADV, "*.json")):
        j = json.load(open(path, encoding="utf-8"))
        name = os.path.splitext(os.path.basename(path))[0]
        if "display" not in j:
            continue
        adv[name] = (j.get("parent", "").split("/")[-1], j["display"].get("frame", "task"),
                     LANG.get(f"advancements.computercraft.unleashed.{name}.title", name),
                     LANG.get(f"advancements.computercraft.unleashed.{name}.description", ""))
    order = []

    def walk(parent, depth):
        for n in sorted([k for k, v in adv.items() if v[0] == parent and k != parent], key=lambda k: adv[k][2]):
            order.append((n, depth))
            walk(n, depth + 1)
    if "root" in adv:
        order.append(("root", 0))
    walk("root", 1)
    rows = [["Advancement", "How to get it", "Kind", "After"]]
    for n, depth in order:
        parent, frame, title, desc = adv[n]
        rows.append([" " * min(depth, 4) + title, desc, frame, adv[parent][2] if parent in adv and n != "root" else ""])
    return [P("The advancements have their own tab. Each row is indented under the one that unlocks it."), T(rows, [0.3, 0.42, 0.1, 0.18])]

def markdown(text, event=False):
    out, lines = [], text.split("\n")
    i, buf = 0, []

    def flush():
        if buf:
            out.append(P(" ".join(buf)))
            buf.clear()

    while i < len(lines):
        line = lines[i]
        if line.startswith("```"):
            flush()
            i += 1
            code = []
            while i < len(lines) and not lines[i].startswith("```"):
                code.append(lines[i])
                i += 1
            out.append({"t": "code", "text": "\n".join(code)})
            i += 1
            continue
        m = re.match(r"^(#{2,4})\s+(.*)", line)
        if m and event:
            flush()
            out.append({"t": "h4", "text": m.group(2)})
            i += 1
            continue
        if line.startswith("|"):
            flush()
            rows = []
            while i < len(lines) and lines[i].startswith("|"):
                if not re.match(r"^\|[-| :]+\|$", lines[i].strip()):
                    rows.append([c.strip() for c in lines[i].strip().strip("|").split("|")])
                i += 1
            out.append(T(rows))
            continue
        m = re.match(r"^\s*([-*]|(\d+)\.)\s+(.*)", line)
        if m:
            flush()
            item = m.group(3)
            i += 1
            while i < len(lines) and lines[i].startswith("  ") and lines[i].strip() and not re.match(r"^\s*([-*]|\d+\.)\s", lines[i]):
                item += " " + lines[i].strip()
                i += 1
            out.append({"t": "li", "text": tidy(item), "n": int(m.group(2)) if m.group(2) else None})
            continue
        if not line.strip():
            flush()
            i += 1
            continue
        buf.append(line.strip())
        i += 1
    flush()
    return out


def build():
    src = open(os.path.join(HERE, "book.md"), encoding="utf-8").read()
    state = {"chapter": 0, "section": 0}
    out = []

    def h2(text, mono=False):
        state["section"] += 1
        return {"t": "h2", "label": "%d.%d" % (state["chapter"], state["section"]), "text": text, "mono": mono}

    def directive(cmd, args, rest):
        if cmd == "help":
            return help_page(args[0])
        if cmd == "lead":
            for b in reversed(out):
                if b["t"] == "chapter":
                    b["lead"] = tidy(rest)
                    break
            return []
        if cmd == "note":
            return [{"t": "note", "kind": args[0], "text": tidy(rest.split(None, 1)[1])}]
        if cmd == "figure":
            spec, _, caption = rest.partition("|")
            scene, step = spec.split()[0], int(spec.split()[1])
            return [{"t": "figure", "scene": scene, "step": step, "caption": tidy(caption.strip())}]
        if cmd == "ores":
            return [T([["Ore", "Height", "Spread", "Veins a chunk", "Vein size", "Tool", "Used for"]] + ORES, [0.13, 0.12, 0.17, 0.1, 0.08, 0.09, 0.31])]
        if cmd == "tiers":
            return [T([["Tier", "Name", "Materials", "Casing", "Machines"]] + TIERS, [0.08, 0.15, 0.26, 0.12, 0.39])]
        if cmd == "recipes":
            return recipes_for(args)
        if cmd == "machines":
            return machines(args)
        if cmd == "energy":
            return [T(ENERGY, [0.24, 0.07, 0.47, 0.22])]
        if cmd == "wind":
            return [P("Each blade is 0.55 times the hub height; the rated speed is 800 divided by the blade length, at most 60 RPM. "
                      "Output is for a turbine on plains at sea level; high ground gives up to 3.4 times as much."), T(WIND)]
        if cmd == "machine-recipes":
            return machine_recipes(args[0])
        if cmd == "smelting":
            return smelting()
        if cmd == "advancements":
            return advancements()
        if cmd == "naming":
            return [T(NAMING, [0.14, 0.43, 0.43])]
        if cmd == "reference":
            return reference(args[0], h2)
        if cmd == "lua-apis":
            return lua_apis(h2)
        if cmd == "events":
            return events()
        if cmd == "all-recipes":
            return all_recipes()
        raise ValueError(cmd)

    pending = []

    def flush_text():
        text = "".join(pending).strip("\n")
        pending.clear()
        if text.strip():
            out.extend(markdown(text))

    for b in re.split(r"(?m)^(%part .*|# .*|## .*|@@.*)$", src):
        if b is None:
            continue
        if b.startswith("%part "):
            flush_text()
            num, title = [x.strip() for x in b[6:].split("|")]
            out.append({"t": "part", "num": num, "title": title})
        elif b.startswith("# "):
            flush_text()
            state["chapter"] += 1
            state["section"] = 0
            out.append({"t": "chapter", "n": state["chapter"], "title": b[2:].strip(), "lead": ""})
        elif b.startswith("## "):
            flush_text()
            out.append(h2(b[3:].strip()))
        elif b.startswith("@@"):
            flush_text()
            parts = b[2:].split()
            out.extend(directive(parts[0], parts[1:], b[2 + len(parts[0]):].strip()))
        else:
            pending.append(b)
    flush_text()
    return book_clean.clean_blocks(out)


if __name__ == "__main__":
    blocks = build()
    kinds = {}
    for b in blocks:
        kinds[b["t"]] = kinds.get(b["t"], 0) + 1
    print(len(blocks), "blocks", kinds)
