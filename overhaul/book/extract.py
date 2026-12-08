import glob
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
JAVA_DIRS = [os.path.join(ROOT, "projects", p, "src", "main", "java") for p in ("core", "common")]
ROM = os.path.join(ROOT, "projects", "core", "src", "main", "resources", "data", "computercraft", "lua", "rom")
RECIPES = os.path.join(ROOT, "projects", "common", "src", "main", "resources", "data", "computercraft", "recipes")
GEN_RECIPES = os.path.join(ROOT, "projects", "common", "src", "generated", "resources", "data", "computercraft", "recipes")
LANG = os.path.join(ROOT, "projects", "common", "src", "generated", "resources", "assets", "computercraft", "lang", "en_us.json")
STD_RS = os.path.join(ROOT, "projects", "core", "src", "main", "resources", "dan200", "computercraft", "core", "lang", "rust", "std_cc.rs")


def clean_doc(text):
    lines = []
    for line in text.split("\n"):
        line = re.sub(r"^\s*\*\s?", "", line.strip().removeprefix("/**").removesuffix("*/"))
        lines.append(line)
    text = "\n".join(lines).strip()
    text = re.sub(r"\{@code\s+([^}]*)\}", r"`\1`", text)
    text = re.sub(r"\{@literal\s+([^}]*)\}", r"\1", text)
    text = re.sub(r"\{@link(?:plain)?\s+([^}\s]*)(?:\s+([^}]*))?\}", lambda m: m.group(2) or m.group(1).split("#")[-1].split(".")[-1], text)
    text = re.sub(r"<p>", "\n\n", text)
    text = re.sub(r"<h\d>(.*?)</h\d>", r"\n\n\1\n\n", text)
    text = re.sub(r"<li>", "\n- ", text)
    text = re.sub(r"</?[a-zA-Z][^>]*>", "", text)
    text = text.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
    return text


def split_tags(doc):
    parts = re.split(r"\n(?=@[\w.]+)", "\n" + doc)
    desc = parts[0].strip()
    tags = []
    for part in parts[1:]:
        m = re.match(r"@([\w.]+)\s*(.*)", part, re.S)
        if m:
            tags.append((m.group(1), re.sub(r"\s*\n\s*", " ", m.group(2).strip()) if m.group(1) != "cc.usage" else m.group(2).strip()))
    desc = re.sub(r"[ \t]*\n[ \t]*(?!\n)", " ", desc)
    desc = re.sub(r"\n\s*\n", "\n\n", desc)
    desc = re.sub(r"[ \t]{2,}", " ", desc)
    return desc, tags


def java_type(t):
    t = t.strip()
    opt = t.startswith("Optional<")
    if opt:
        t = t[len("Optional<"):-1]
    base = {"double": "number", "float": "number", "int": "number", "long": "number", "Integer": "number",
            "Double": "number", "Long": "number", "String": "string", "boolean": "boolean", "Boolean": "boolean",
            "ByteBuffer": "string", "Object": "any"}.get(t)
    if base is None:
        base = "table" if t.startswith(("Map", "List", "Collection")) else "any"
    return base, opt


CLASS_RE = re.compile(r"(?:(?:public|protected|private|static|final|abstract|sealed|non-sealed)\s+)*(class|interface|record|enum)\s+(\w+)(?:<[^{]*?>)?(?:\([^)]*\))?(?:\s+extends\s+([\w.]+)(?:<[^{]*?>)?)?(?:\s+implements\s+[^{]*)?\s*\{")


def match_brace(text, start):
    depth = 0
    i = start
    in_str = None
    while i < len(text):
        c = text[i]
        if in_str:
            if c == "\\":
                i += 2
                continue
            if c == in_str:
                in_str = None
        elif c in "\"'":
            in_str = c
        elif text.startswith("//", i):
            i = text.find("\n", i)
            if i < 0:
                return len(text)
            continue
        elif text.startswith("/*", i):
            i = text.find("*/", i) + 2
            continue
        elif c == "{":
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return len(text)


def doc_before(text, pos):
    head = text[:pos]
    end = head.rfind("*/")
    if end < 0:
        return ""
    between = head[end + 2:]
    if re.sub(r"@[\w.]+(\s*\((?:[^()]|\([^()]*\))*\))?|\s|public|protected|private|static|final|abstract|sealed|non-sealed", "", between):
        return ""
    start = head.rfind("/**", 0, end)
    return head[start:end + 2] if start >= 0 else ""


classes = {}
for d in JAVA_DIRS:
    for path in glob.glob(os.path.join(d, "**", "*.java"), recursive=True):
        text = open(path, encoding="utf-8").read()
        if "@LuaFunction" not in text and "@cc.module" not in text:
            continue
        found = []
        for m in CLASS_RE.finditer(text):
            body_end = match_brace(text, m.end() - 1)
            found.append((m.start(), m.end(), body_end, m.group(2), m.group(3), doc_before(text, m.start())))
        for cs, ce, be, name, parent, cdoc in found:
            outer = [f for f in found if f[0] < cs and f[2] > be]
            key = ".".join([o[3] for o in sorted(outer)] + [name])
            methods = []
            for lm in re.finditer(r"@LuaFunction(\s*\((?:[^()]|\([^()]*\))*\))?", text[ce:be]):
                apos = ce + lm.start()
                inner = [f for f in found if f[1] <= apos < f[2] and f[0] > cs]
                if inner:
                    continue
                args = lm.group(1) or ""
                names = re.findall(r'"(\w+)"', args.split("mainThread")[0]) if "value" in args or args.strip("( )").startswith(("\"", "{")) else []
                sig = re.match(r"\s*(?:(?:@[\w.]+(?:\([^)]*\))?|public|protected|private|static|final|synchronized|default)\s+)*(?:<[^>]+>\s+)?([\w.<>\[\], ?@]+?)\s+(\w+)\s*\(([^)]*)\)", text[ce + lm.end():be])
                if not sig:
                    continue
                ret, jname, params = sig.groups()
                desc, tags = split_tags(clean_doc(doc_before(text, apos)))
                ps = []
                tparams = [t for t in tags if t[0] == "cc.tparam"]
                if tparams:
                    for _, t in tparams:
                        mm = re.match(r"\[?([^\]\s]+)\]?\s+(\[?[\w.]+\]?)\s*(.*)", t)
                        if mm:
                            opt = mm.group(2).startswith("[")
                            ps.append({"name": mm.group(2).strip("[]"), "type": mm.group(1).strip("[]"), "optional": opt, "desc": mm.group(3)})
                else:
                    pdocs = {mm.group(1): mm.group(2) for _, t in tags if _ == "param" for mm in [re.match(r"(\w+)\s*(.*)", t)] if mm}
                    for p in [p.strip() for p in params.split(",") if p.strip()]:
                        p = re.sub(r"@\w+\s+", "", p)
                        bits = p.rsplit(" ", 1)
                        if len(bits) != 2:
                            continue
                        ptype, pname = bits
                        if ptype in ("ILuaContext", "IComputerAccess", "IArguments", "LuaTable<?, ?>"):
                            continue
                        t, opt = java_type(ptype)
                        ps.append({"name": pname, "type": t, "optional": opt, "desc": pdocs.get(pname, "")})
                rets = [t for _, t in tags if _ == "cc.treturn"]
                if not rets:
                    r = [t for _, t in tags if _ == "return"]
                    if ret.strip() != "void" and r:
                        rets = [java_type(ret)[0] + " " + r[0]]
                methods.append({
                    "name": names[0] if names else jname, "aliases": names[1:], "params": ps, "returns": rets,
                    "desc": desc, "throws": [t for _, t in tags if _ == "throws"],
                    "usage": [t for _, t in tags if _ == "cc.usage"], "since": [t for _, t in tags if _ == "cc.since"],
                })
            docs = {}
            for dm in re.finditer(r"/\*\*(?:(?!\*/).)*\*/\s*(?:@[\w.]+(?:\([^)]*\))?\s*)*(?:(?:public|protected|final|static)\s+)+[\w.<>\[\], ?@]+?\s+(\w+)\s*\(", text[ce:be], re.S):
                docs.setdefault(dm.group(1), split_tags(clean_doc(dm.group(0)[:dm.group(0).rfind("*/") + 2])))
            cdesc, ctags = split_tags(clean_doc(cdoc))
            module = [t for _, t in ctags if _ == "cc.module"]
            classes[key] = {"name": name, "parent": parent, "methods": methods, "module": module[0] if module else None,
                            "desc": cdesc, "docs": docs, "path": os.path.relpath(path, ROOT).replace(os.sep, "/"), "outer": key.rsplit(".", 1)[0] if "." in key else None}


def resolve_parent(key):
    c = classes[key]
    p = c["parent"]
    if not p:
        return None
    outer = c["outer"]
    depth = 0
    while outer and "." not in p and depth < 8:
        if outer + "." + p in classes:
            return outer + "." + p
        op = classes.get(outer, {}).get("parent")
        outer = next((k for k in classes if k == op or (op and classes[k]["name"] == op.split(".")[-1] and "." not in k)), None) if op else None
        depth += 1
    cands = [k for k in classes if k == p or k.endswith("." + p) or classes[k]["name"] == p.split(".")[-1]]
    if c["outer"]:
        near = [k for k in cands if k.startswith(c["outer"].split(".")[0])]
        cands = near or cands
    full = [k for k in cands if k.endswith(p)]
    return (full or cands or [None])[0]


modules = []
for key, c in classes.items():
    if not c["module"] or c["module"].startswith("[kind"):
        continue
    methods, seen, k, depth, chain = [], set(), key, 0, []
    while k and depth < 8:
        chain.append(k)
        for m in classes[k]["methods"]:
            if m["name"] not in seen:
                seen.add(m["name"])
                methods.append(m)
        k = resolve_parent(k)
        depth += 1
    for m in methods:
        if not m["desc"] or "inheritDoc" in m["desc"]:
            for ck in chain:
                d = classes[ck]["docs"].get(m["name"])
                if d and d[0] and "inheritDoc" not in d[0]:
                    m["desc"] = d[0]
                    if not m["returns"]:
                        m["returns"] = [t for kk, t in d[1] if kk == "cc.treturn"]
                    break
    origin = "fork" if ("/unleashed/" in c["path"] or "/nextgen/" in c["path"] or c["module"] in ("clipboard", "holoprojector", "quantum_relay")) else "cct"
    modules.append({"module": c["module"], "desc": c["desc"], "methods": methods, "origin": origin, "path": c["path"]})
modules.sort(key=lambda m: m["module"])

lua_apis = []
for path in sorted(glob.glob(os.path.join(ROM, "apis", "**", "*.lua"), recursive=True)):
    text = open(path, encoding="utf-8").read()
    name = os.path.splitext(os.path.basename(path))[0]
    head = re.match(r"\s*--\[\[-(.*?)\]\]|\s*((?:---?.*\n)+)", text, re.S)
    mdesc = ""
    if head:
        raw = head.group(1) or head.group(2) or ""
        raw = re.sub(r"^\s*--+ ?", "", raw, flags=re.M)
        mdesc = split_tags(raw.strip())[0]
    funcs = []
    for m in re.finditer(r"^function\s+([\w.:]+)\s*\(([^)]*)\)", text, re.M):
        before = text[:m.start()].rstrip("\n")
        block = []
        lines = before.split("\n")
        if lines and lines[-1].strip().endswith("]]"):
            start = before.rfind("--[[")
            raw = before[start:].removeprefix("--[[-").removeprefix("--[[").removesuffix("]]")
            block = raw.split("\n")
        else:
            while lines and lines[-1].strip().startswith("--"):
                block.insert(0, re.sub(r"^\s*--+ ?", "", lines.pop()))
        doc = "\n".join(block).strip()
        if not doc or "@local" in doc:
            continue
        desc, tags = split_tags(doc)
        fname = m.group(1)
        if not fname.startswith(name + ".") and "." not in fname:
            fname = name + "." + fname
        funcs.append({"name": fname, "args": m.group(2), "desc": desc,
                      "params": [t for k, t in tags if k in ("tparam", "param")],
                      "returns": [t for k, t in tags if k in ("treturn", "return")],
                      "usage": [t for k, t in tags if k == "usage"]})
    if funcs:
        lua_apis.append({"name": os.path.relpath(path, os.path.join(ROM, "apis")).replace(os.sep, "/").removesuffix(".lua").replace("/", "."), "desc": mdesc, "functions": funcs})

events = []
for path in sorted(glob.glob(os.path.join(ROOT, "doc", "events", "*.md"))):
    text = open(path, encoding="utf-8").read()
    text = re.sub(r"^---.*?---\s*", "", text, flags=re.S)
    text = re.sub(r"<!--.*?-->", "", text, flags=re.S)
    events.append({"name": os.path.splitext(os.path.basename(path))[0], "origin": "cct", "text": text.strip()})
rs = open(STD_RS, encoding="utf-8").read()
enum = rs[rs.index("pub enum Event {"):]
enum = enum[:enum.index("\n    }\n")]
fields = {m.group(1): m.group(2) or "" for m in re.finditer(r"^\s+(\w+)(?:\s*\{([^}]*)\})?,", enum, re.M)}
fr = rs[rs.index("pub fn from_raw"):]
fr = fr[:fr.index("\n        }\n")]
known = {e["name"] for e in events}
for m in re.finditer(r'"(\w+)"\s*=>\s*(?:Event::)?(\w+)', fr):
    ev, variant = m.groups()
    if ev in known:
        continue
    known.add(ev)
    events.append({"name": ev, "origin": "fork", "fields": fields.get(variant, ""), "variant": variant})

lang = json.load(open(LANG, encoding="utf-8"))


def item_name(ref):
    if isinstance(ref, list):
        return " or ".join(item_name(r) for r in ref)
    if "tag" in ref:
        return "any " + ref["tag"].split(":")[1].replace("_", " ").rstrip("s")
    ident = ref["item"]
    ns, path = ident.split(":")
    if ns == "computercraft":
        return lang.get(f"item.computercraft.{path}") or lang.get(f"block.computercraft.{path}") or path
    return path.replace("_", " ").title()


def item_id(ref):
    if isinstance(ref, list):
        return item_id(ref[0])
    return ("#" + ref["tag"]) if "tag" in ref else ref["item"]


recipes = []
for base in (RECIPES, GEN_RECIPES):
    for path in sorted(glob.glob(os.path.join(base, "**", "*.json"), recursive=True)):
        j = json.load(open(path, encoding="utf-8"))
        t = j.get("type", "")
        rid = os.path.relpath(path, base).replace(os.sep, "/").removesuffix(".json")
        if t == "minecraft:crafting_shaped":
            res = j["result"]
            recipes.append({"id": rid, "kind": "shaped", "pattern": j["pattern"], "key": {k: item_name(v) for k, v in j["key"].items()},
                            "key_ids": {k: item_id(v) for k, v in j["key"].items()},
                            "result": item_name(res), "result_id": res["item"], "count": res.get("count", 1)})
        elif t == "minecraft:crafting_shapeless":
            res = j["result"]
            recipes.append({"id": rid, "kind": "shapeless", "ingredients": [item_name(i) for i in j["ingredients"]],
                            "ingredient_ids": [item_id(i) for i in j["ingredients"]],
                            "result": item_name(res), "result_id": res["item"], "count": res.get("count", 1)})
        elif t == "computercraft:machine":
            recipes.append({"id": rid, "kind": "machine", "machine": j["machine"],
                            "inputs": [(item_name(i), i.get("count", 1)) for i in j["inputs"]],
                            "result": item_name(j["output"]), "count": j["output"].get("count", 1),
                            "extra": item_name(j["extra"]) if j.get("extra") else None, "chance": j.get("extra", {}).get("chance", 0),
                            "energy": j["energy"], "time": j["time"]})
        elif t in ("minecraft:smelting",) and "computercraft" in json.dumps(j):
            recipes.append({"id": rid, "kind": "smelting", "input": item_name(j["ingredient"]),
                            "result": item_name({"item": j["result"]} if isinstance(j["result"], str) else j["result"]), "time": j.get("cookingtime", 200)})

out = {"modules": modules, "lua_apis": lua_apis, "events": events, "recipes": recipes,
       "lang": {k: v for k, v in lang.items() if k.startswith(("item.computercraft", "block.computercraft", "advancements.computercraft"))}}
for c in classes.values():
    c.pop("docs", None)
json.dump(out, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "book_data.json"), "w", encoding="utf-8"), indent=1)
print("modules", len(modules), "(fork", sum(m["origin"] == "fork" for m in modules), ") methods", sum(len(m["methods"]) for m in modules))
print("lua apis", len(lua_apis), "functions", sum(len(a["functions"]) for a in lua_apis))
print("events", len(events), "(fork", sum(e["origin"] == "fork" for e in events), ")")
print("recipes", len(recipes), {k: sum(r["kind"] == k for r in recipes) for k in ("shaped", "shapeless", "machine", "smelting")})
for m in modules:
    if not m["methods"]:
        print("  no methods:", m["module"], m["path"])
