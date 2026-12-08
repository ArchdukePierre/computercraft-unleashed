import json
import os

from mcmodel import dumps

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
RES = os.path.join(REPO, "projects", "common", "src", "main", "resources")
MOD = os.path.join(RES, "assets", "computercraft")
PACK = os.path.join(RES, "resourcepacks", "nextgen")
PACK_ASSETS = os.path.join(PACK, "assets", "computercraft")
GENERATED = os.path.join(REPO, "projects", "common", "src", "generated", "resources", "assets", "computercraft")
PREVIEWS = os.path.join(HERE, "previews")

NEXTGEN_IDS = ("code_tablet", "logic_analyzer", "fiber_cable", "quantum_relay", "turtle_dock", "holoprojector")
UNLEASHED_IDS = ("photovoltaic_panel", "capacitor_bank", "fusion_core", "field_coil", "quantum_processor",
                 "quantum_link", "particle_collider", "beam_pipe", "field_generator", "ar_controller",
                 "deuterium_cell", "entangled_crystal", "exotic_matter", "ar_lens")
MATERIAL_IDS = ("tin", "bronze", "deepslate_tin_ore", "raw_tin", "basic_casing", "advanced_casing",
                "reinforced_casing", "lead", "tungsten", "lithium", "uranium", "steel", "silicon", "graphite",
                "deepslate_lead_ore", "deepslate_tungsten_ore", "deepslate_lithium_ore", "deepslate_uranium_ore",
                "raw_lead", "raw_tungsten", "raw_lithium", "raw_uranium",
                "iron_dust", "gold_dust", "copper_dust", "copper_wire", "copper_coil", "led", "microchip",
                "turbine_blade", "enriched_uranium", "fuel_rod", "depleted_fuel_rod", "dt_fuel_cell", "corium",
                "radiation")
POWER_IDS = ("copper_cable", "superconductor_cable", "grid_interface", "boiler", "steam_turbine", "wind_turbine",
             "hydro_turbine", "fission_reactor", "rtg", "battery_bank", "electric_furnace", "crusher", "arc_furnace",
             "centrifuge", "light_bulb", "table_lamp", "floor_lamp", "ceiling_lamp", "chandelier", "wall_lamp",
             "light_panel")
NEW_IDS = NEXTGEN_IDS + UNLEASHED_IDS + MATERIAL_IDS + POWER_IDS
MOD_DIRS = ("blockstates", os.path.join("models", "block"), os.path.join("models", "item"),
            os.path.join("textures", "block"), os.path.join("textures", "item"),
            os.path.join("textures", "models", "armor"), os.path.join("textures", "mob_effect"))
LOGO = os.path.join(RES, "unleashed_logo.png")
ICON = os.path.join(RES, "unleashed_icon.png")

WRITTEN = []


def _guard(path):
    p = os.path.normcase(os.path.normpath(os.path.abspath(path)))

    def under(root):
        r = os.path.normcase(os.path.normpath(root))
        return p == r or p.startswith(r + os.sep)

    if under(PACK) or under(PREVIEWS):
        return
    if p in (os.path.normcase(os.path.normpath(LOGO)), os.path.normcase(os.path.normpath(ICON))):
        return
    if under(MOD):
        rel = os.path.relpath(p, os.path.normcase(os.path.normpath(MOD)))
        folder, base = os.path.split(rel)
        if folder not in [os.path.normcase(d) for d in MOD_DIRS]:
            raise RuntimeError("refusing to write outside the allowed folders: %s" % path)
        stem = base.split(".")[0]
        if not any(stem == i or stem.startswith(i + "_") for i in NEW_IDS):
            raise RuntimeError("refusing to write a file that is not one of the new ids: %s" % path)
        return
    raise RuntimeError("refusing to write outside the asset folders: %s" % path)


def _record(path):
    _guard(path)
    d = os.path.dirname(path)
    if not os.path.isdir(d):
        os.makedirs(d)
    rel = os.path.relpath(path, REPO).replace(os.sep, "/")
    if rel not in WRITTEN:
        WRITTEN.append(rel)


def root_for(target):
    return {"mod": MOD, "pack": PACK_ASSETS}[target]


def model_path(target, path):
    return os.path.join(root_for(target), "models", *path.split("/")) + ".json"


def texture_path(target, res):
    return os.path.join(root_for(target), "textures", *res.split("/")) + ".png"


def blockstate_path(target, name):
    return os.path.join(root_for(target), "blockstates", name + ".json")


def write_json(path, obj):
    _record(path)
    text = dumps(obj) + "\n"
    with open(path, "w", newline="\n") as fh:
        fh.write(text)


def write_text(path, text):
    _record(path)
    with open(path, "w", newline="\n") as fh:
        fh.write(text)


def write_png(path, canvas):
    _record(path)
    try:
        import bpy  # noqa: F401
    except ImportError:
        bpy = None
    if bpy is not None:
        name = "png_" + os.path.basename(path)
        img = bpy.data.images.new(name, canvas.w, canvas.h, alpha=True, float_buffer=False)
        img.alpha_mode = "STRAIGHT"
        flat = []
        for y in range(canvas.h - 1, -1, -1):
            row = canvas.px[y]
            for x in range(canvas.w):
                r, g, b, a = row[x]
                flat.extend((r / 255.0, g / 255.0, b / 255.0, a / 255.0))
        img.pixels.foreach_set(flat)
        img.filepath_raw = path
        img.file_format = "PNG"
        img.save()
        bpy.data.images.remove(img)
    else:
        from PIL import Image
        im = Image.new("RGBA", (canvas.w, canvas.h))
        im.putdata([canvas.px[y][x] for y in range(canvas.h) for x in range(canvas.w)])
        im.save(path)


def write_mcmeta(path, frametime, frames=None, interpolate=False):
    anim = {"frametime": frametime}
    if frames is not None:
        anim["frames"] = frames
    if interpolate:
        anim["interpolate"] = True
    write_text(path + ".mcmeta", json.dumps({"animation": anim}, indent=2) + "\n")
