import json
import os
import struct
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
RES = os.path.join(REPO, "projects", "common", "src", "main", "resources")
MOD = os.path.join(RES, "assets", "computercraft")
PACK = os.path.join(RES, "resourcepacks", "nextgen")
PACK_ASSETS = os.path.join(PACK, "assets", "computercraft")
GEN = os.path.join(REPO, "projects", "common", "src", "generated", "resources", "assets", "computercraft")
NEW_IDS = ("code_tablet", "logic_analyzer", "fiber_cable", "quantum_relay", "turtle_dock", "holoprojector",
           "photovoltaic_panel", "capacitor_bank", "fusion_core", "field_coil", "quantum_processor",
           "quantum_link", "particle_collider", "beam_pipe", "field_generator", "ar_controller",
           "deuterium_cell", "entangled_crystal", "exotic_matter", "ar_lens",
           "tin", "bronze", "deepslate_tin_ore", "raw_tin", "basic_casing", "advanced_casing", "reinforced_casing",
           "lead", "tungsten", "lithium", "uranium", "steel", "silicon", "graphite",
           "deepslate_lead_ore", "deepslate_tungsten_ore", "deepslate_lithium_ore", "deepslate_uranium_ore",
           "raw_lead", "raw_tungsten", "raw_lithium", "raw_uranium",
           "iron_dust", "gold_dust", "copper_dust", "copper_wire", "copper_coil", "led", "microchip",
           "turbine_blade", "enriched_uranium", "fuel_rod", "depleted_fuel_rod", "dt_fuel_cell", "corium",
           "copper_cable", "superconductor_cable", "grid_interface", "boiler", "steam_turbine", "wind_turbine",
           "hydro_turbine", "fission_reactor", "rtg", "battery_bank", "electric_furnace", "crusher", "arc_furnace",
           "centrifuge", "light_bulb", "table_lamp", "floor_lamp", "ceiling_lamp", "chandelier", "wall_lamp",
           "light_panel")
LOGOS = ((os.path.join(RES, "unleashed_logo.png"), (512, 512)), (os.path.join(RES, "unleashed_icon.png"), (128, 128)))

problems = []


def png_size(path):
    with open(path, "rb") as fh:
        head = fh.read(24)
    if head[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG")
    return struct.unpack(">II", head[16:24])


def load(path):
    with open(path) as fh:
        return json.load(fh)


def find_model(loc, roots):
    ns, _, path = loc.partition(":")
    if not path:
        ns, path = "minecraft", ns
    if ns != "computercraft":
        return "vanilla"
    for root in roots:
        p = os.path.join(root, "models", *path.split("/")) + ".json"
        if os.path.isfile(p):
            return p
    return None


def find_texture(loc, roots):
    ns, _, path = loc.partition(":")
    if not path:
        ns, path = "minecraft", ns
    if ns != "computercraft":
        return "vanilla"
    for root in roots:
        p = os.path.join(root, "textures", *path.split("/")) + ".png"
        if os.path.isfile(p):
            return p
    return None


def check_model(path, roots):
    j = load(path)
    parent = j.get("parent")
    if parent and find_model(parent, roots) is None:
        problems.append("%s: parent %s missing" % (path, parent))
    for var, tex in j.get("textures", {}).items():
        if tex.startswith("#"):
            continue
        if find_texture(tex, roots) is None:
            problems.append("%s: texture %s missing" % (path, tex))
    for o in j.get("overrides", []):
        if find_model(o["model"], roots) is None:
            problems.append("%s: override model %s missing" % (path, o["model"]))
    for e in j.get("elements", []):
        for a, b in zip(e["from"], e["to"]):
            if a > b or a < -16 or b > 32:
                problems.append("%s: bad element bounds %r %r" % (path, e["from"], e["to"]))
        r = e.get("rotation")
        if r and r["angle"] not in (-45, -22.5, 0, 22.5, 45):
            problems.append("%s: bad rotation %r" % (path, r))
        for d, f in e["faces"].items():
            if d not in ("down", "up", "north", "south", "west", "east"):
                problems.append("%s: bad face %s" % (path, d))
            if not f["texture"].startswith("#"):
                problems.append("%s: face texture should be a #variable" % path)
            if any(v < 0 or v > 16 for v in f.get("uv", [0])):
                problems.append("%s: uv outside 0..16" % path)
    return j


def check_emissive(path, roots):
    j = load(path)
    textures, emissive, chain, cur = {}, None, [], j
    while cur is not None:
        chain.append(cur)
        parent = cur.get("parent")
        p = find_model(parent, roots) if parent else None
        cur = load(p) if p not in (None, "vanilla") else None
    for m in reversed(chain):
        textures.update(m.get("textures", {}))
        emissive = m.get("computercraft:emissive_texture", emissive)
    glowing = set()
    for e in j.get("elements", []):
        for f in e["faces"].values():
            if f.get("forge_data", {}).get("block_light"):
                glowing.add(f["texture"].lstrip("#"))
    if emissive is not None and emissive not in textures:
        problems.append("%s: emissive texture #%s is not defined" % (path, emissive))
    if glowing and glowing != {emissive}:
        problems.append("%s: glowing faces use %s but the emissive texture is %s" % (path, sorted(glowing), emissive))


def check_textures(folder, only_new=False):
    for dirpath, _, files in os.walk(folder):
        for name in files:
            p = os.path.join(dirpath, name)
            if only_new and not name.split(".")[0].startswith(NEW_IDS):
                continue
            if name.endswith(".png") and os.path.basename(dirpath) == "armor":
                if png_size(p) != (64, 32):
                    problems.append("%s: an armor layer should be 64x32, is %dx%d" % ((p,) + png_size(p)))
                continue
            if name.endswith(".png") and "textures" in p:
                w, h = png_size(p)
                meta = p + ".mcmeta"
                if os.path.isfile(meta):
                    m = load(meta)["animation"]
                    if h % w:
                        problems.append("%s: animated strip is not whole frames" % p)
                    for f in m.get("frames", []):
                        if f >= h // w:
                            problems.append("%s: frame %d out of range" % (p, f))
                elif w != h:
                    problems.append("%s: %dx%d is not square and has no .mcmeta" % (p, w, h))


def main():
    mod_roots = [MOD, GEN]
    pack_roots = [PACK_ASSETS, MOD, GEN]

    for sub in ("blockstates", os.path.join("models", "block"), os.path.join("models", "item")):
        folder = os.path.join(MOD, sub)
        for name in sorted(os.listdir(folder)):
            if not name.endswith(".json") or not name.split(".")[0].startswith(NEW_IDS):
                continue
            p = os.path.join(folder, name)
            if sub == "blockstates":
                j = load(p)
                entries = list(j.get("variants", {}).values())
                entries += [part["apply"] for part in j.get("multipart", [])]
                for v in entries:
                    if find_model(v["model"], mod_roots) is None:
                        problems.append("%s: model %s missing" % (p, v["model"]))
                    for k in ("x", "y"):
                        if v.get(k, 0) not in (0, 90, 180, 270):
                            problems.append("%s: bad %s rotation" % (p, k))
            else:
                check_model(p, mod_roots)
                check_emissive(p, mod_roots)
    check_textures(os.path.join(MOD, "textures"), only_new=True)
    for path, size in LOGOS:
        if not os.path.isfile(path):
            problems.append("%s: missing" % path)
        elif png_size(path) != size:
            problems.append("%s: should be %dx%d" % ((path,) + size))

    meta = load(os.path.join(PACK, "pack.mcmeta"))
    if meta["pack"]["pack_format"] != 15:
        problems.append("pack.mcmeta: pack_format should be 15")
    for dirpath, _, files in os.walk(os.path.join(PACK_ASSETS, "models")):
        for name in files:
            p = os.path.join(dirpath, name)
            j = check_model(p, pack_roots)
            rel = os.path.relpath(p, PACK_ASSETS)
            orig = None
            for root in (MOD, GEN):
                q = os.path.join(root, rel)
                if os.path.isfile(q):
                    orig = load(q)
            if orig is None:
                problems.append("%s: replaces nothing in the mod" % p)
                continue
            if orig.get("parent") != j.get("parent"):
                problems.append("%s: parent changed" % p)
            if set(orig.get("textures", {})) != set(j.get("textures", {})):
                problems.append("%s: texture variables changed" % p)
            for k in ("render_type", "computercraft:emissive_texture"):
                if orig.get(k) != j.get(k):
                    problems.append("%s: %s changed" % (p, k))
    for dirpath, _, files in os.walk(os.path.join(PACK_ASSETS, "textures")):
        for name in files:
            p = os.path.join(dirpath, name)
            rel = os.path.relpath(p, PACK_ASSETS)
            q = os.path.join(MOD, rel)
            if not os.path.isfile(q):
                problems.append("%s: replaces nothing in the mod" % p)
            elif name.endswith(".png") and png_size(p) != png_size(q):
                problems.append("%s: size differs from the original %r" % (p, png_size(q)))
    check_textures(PACK_ASSETS)

    for line in problems:
        print("PROBLEM", line)
    print("checked: %d problem(s)" % len(problems))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
