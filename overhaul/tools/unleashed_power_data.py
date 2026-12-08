import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = os.path.join(ROOT, "projects", "common", "src", "main", "resources")
DATA = os.path.join(RES, "data", "computercraft")
TAG_PROVIDER = os.path.join(ROOT, "projects", "common", "src", "datagen", "java", "dan200", "computercraft", "data", "TagProvider.java")
PICKAXE_TAGS = [
    os.path.join(ROOT, "projects", loader, "src", "generated", "resources", "data", "minecraft", "tags", "blocks", "mineable", "pickaxe.json")
    for loader in ("forge", "fabric")
]

METALS = ["tin", "lead", "tungsten", "lithium", "uranium"]
ORE_TOOL = {"tin": "stone", "lead": "stone", "lithium": "stone", "tungsten": "iron", "uranium": "iron"}

MACHINES = ["grid_interface", "boiler", "steam_turbine", "wind_turbine", "hydro_turbine", "fission_reactor", "rtg",
            "battery_bank", "electric_furnace", "crusher", "arc_furnace", "centrifuge"]
TOWER = ["wind_turbine_tower"]
LAMPS = ["light_bulb", "table_lamp", "floor_lamp", "ceiling_lamp", "chandelier", "wall_lamp", "light_panel"]
CABLES = ["copper_cable", "superconductor_cable"]
STORAGE = ["tin_block", "bronze_block", "lead_block", "tungsten_block", "lithium_block", "uranium_block", "steel_block",
           "graphite_block"]
RAW_BLOCKS = [f"raw_{m}_block" for m in METALS]
ORES = [o for m in METALS for o in (f"{m}_ore", f"deepslate_{m}_ore")]

written = []


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(data, indent=2) + "\n")
    written.append(path)


def ref(name):
    if name.startswith("#"):
        return {"tag": name[1:]}
    return {"item": name if ":" in name else "minecraft:" + name}


def cc(name):
    return "computercraft:" + name


def recipe_path(name):
    return os.path.join(DATA, "recipes", name + ".json")


def shaped(name, pattern, key, count=1, category="misc", result=None):
    write(recipe_path(name), {
        "type": "minecraft:crafting_shaped",
        "category": category,
        "key": {k: ref(v) for k, v in key.items()},
        "pattern": pattern,
        "result": {"count": count, "item": cc(result or name)},
        "show_notification": True,
    })


def shapeless(name, ingredients, result, count=1, category="misc"):
    write(recipe_path(name), {
        "type": "minecraft:crafting_shapeless",
        "category": category,
        "ingredients": [ref(i) for i in ingredients],
        "result": {"count": count, "item": result if ":" in result else cc(result)},
    })


def cooking(name, ingredient, result, xp=0.7, time=200, blast=True):
    out = result if ":" in result else cc(result)
    write(recipe_path(name + "_from_smelting"), {
        "type": "minecraft:smelting", "category": "misc", "cookingtime": time, "experience": xp,
        "ingredient": ref(ingredient), "result": out,
    })
    if blast:
        write(recipe_path(name + "_from_blasting"), {
            "type": "minecraft:blasting", "category": "misc", "cookingtime": time // 2, "experience": xp,
            "ingredient": ref(ingredient), "result": out,
        })


def stonecutting(name, ingredient, result, count):
    write(recipe_path(name), {
        "type": "minecraft:stonecutting", "ingredient": ref(ingredient), "result": cc(result), "count": count,
    })


def machine(name, kind, inputs, output, count=1, extra=None, chance=0.0, energy=2400, time=100):
    data = {
        "type": "computercraft:machine",
        "machine": kind,
        "inputs": [dict(ref(i), count=n) if n != 1 else ref(i) for i, n in inputs],
        "output": {"item": output if ":" in output else cc(output), "count": count},
        "energy": energy,
        "time": time,
    }
    if extra:
        data["extra"] = {"item": extra if ":" in extra else cc(extra), "count": 1, "chance": chance}
    write(os.path.join(DATA, "recipes", "machine", kind, name + ".json"), data)

for m in METALS:
    ingot = f"{m}_ingot"
    cooking(f"{ingot}_from_raw", cc(f"raw_{m}"), ingot)
    cooking(f"{ingot}_from_ore", cc(f"{m}_ore"), ingot, xp=0.7)
    cooking(f"{ingot}_from_deepslate_ore", cc(f"deepslate_{m}_ore"), ingot, xp=0.7)
    cooking(f"{ingot}_from_dust", cc(f"{m}_dust"), ingot, xp=0.2)
    shaped(f"{m}_block", ["###", "###", "###"], {"#": cc(ingot)}, category="building")
    shapeless(f"{ingot}_from_block", [cc(f"{m}_block")], ingot, 9)
    shaped(f"raw_{m}_block", ["###", "###", "###"], {"#": cc(f"raw_{m}")}, category="building")
    shapeless(f"raw_{m}_from_block", [cc(f"raw_{m}_block")], f"raw_{m}", 9)

NUGGETS = ["tin", "bronze", "lead", "tungsten", "uranium", "steel"]
for m in NUGGETS:
    shapeless(f"{m}_nugget", [cc(f"{m}_ingot")], f"{m}_nugget", 9)
    shaped(f"{m}_ingot_from_nuggets", ["###", "###", "###"], {"#": cc(f"{m}_nugget")}, result=f"{m}_ingot")

shapeless("bronze_ingot", ["copper_ingot", "copper_ingot", "copper_ingot", cc("tin_ingot")], "bronze_ingot", 4)
shaped("bronze_block", ["###", "###", "###"], {"#": cc("bronze_ingot")}, category="building")
shapeless("bronze_ingot_from_block", [cc("bronze_block")], "bronze_ingot", 9)

shaped("steel_block", ["###", "###", "###"], {"#": cc("steel_ingot")}, category="building")
shapeless("steel_ingot_from_block", [cc("steel_block")], "steel_ingot", 9)
shaped("graphite_block", ["###", "###", "###"], {"#": cc("graphite")}, category="building")
shapeless("graphite_from_block", [cc("graphite_block")], "graphite", 9)

for m in ["iron", "gold", "copper"]:
    cooking(f"{m}_ingot_from_{m}_dust", cc(f"{m}_dust"), f"minecraft:{m}_ingot", xp=0.2)

shaped("steel_plate", ["#", "#"], {"#": cc("steel_ingot")})
shaped("lead_plate", ["#", "#"], {"#": cc("lead_ingot")})
shaped("copper_wire", ["###"], {"#": "copper_ingot"}, count=8)
shaped("copper_coil", ["WWW", "WIW", "WWW"], {"W": cc("copper_wire"), "I": "iron_ingot"})
shapeless("tungsten_filament", [cc("tungsten_ingot")], "tungsten_filament", 4)
stonecutting("silicon_wafer", cc("silicon"), "silicon_wafer", 2)
shaped("microchip", [" R ", "GWG", " C "], {"R": "redstone", "G": "gold_nugget", "W": cc("silicon_wafer"), "C": cc("copper_wire")}, count=2)
shaped("led", ["G", "W", "C"], {"G": "glowstone_dust", "W": cc("silicon_wafer"), "C": cc("copper_wire")}, count=4)
shaped("turbine_blade", ["  #", " # ", "#  "], {"#": "iron_ingot"}, count=2)
shaped("fuel_rod", ["NUN", "NUN", "NUN"], {"N": cc("steel_nugget"), "U": cc("enriched_uranium")})

shaped("basic_casing", ["BIB", "I I", "BIB"], {"B": cc("bronze_ingot"), "I": "iron_ingot"}, count=2)
shaped("advanced_casing", ["SLS", "LCL", "SLS"], {"S": cc("steel_plate"), "L": cc("lead_plate"), "C": cc("basic_casing")})
shaped("reinforced_casing", ["TST", "SCS", "TST"], {"T": cc("tungsten_ingot"), "S": cc("steel_plate"), "C": cc("advanced_casing")})

shaped("copper_cable", ["KKK", "WWW", "KKK"], {"K": "dried_kelp", "W": cc("copper_wire")}, count=8, category="redstone")
shaped("grid_interface", ["BWB", "CMC", "BKB"], {"B": cc("bronze_ingot"), "W": cc("copper_wire"), "C": cc("copper_cable"), "M": cc("wired_modem"), "K": cc("basic_casing")}, category="redstone")
shaped("boiler", ["BUB", "BFB", "BKB"], {"B": cc("bronze_ingot"), "U": "bucket", "F": "furnace", "K": cc("basic_casing")}, category="redstone")
shaped("steam_turbine", ["BTB", "CKC", "BTB"], {"B": cc("bronze_ingot"), "T": cc("turbine_blade"), "C": cc("copper_coil"), "K": cc("basic_casing")}, category="redstone")
shaped("hydro_turbine", ["TBT", "CKC", "GBG"], {"T": cc("turbine_blade"), "B": cc("bronze_ingot"), "C": cc("copper_coil"), "K": cc("basic_casing"), "G": "iron_bars"}, category="redstone")
shaped("electric_furnace", ["BCB", "WFW", "BKB"], {"B": cc("bronze_ingot"), "C": cc("copper_coil"), "W": cc("copper_wire"), "F": "furnace", "K": cc("basic_casing")}, category="redstone")
shaped("crusher", ["FHF", "CKC", "BPB"], {"F": "flint", "H": "hopper", "C": cc("copper_coil"), "K": cc("basic_casing"), "B": cc("bronze_ingot"), "P": "piston"}, category="redstone")
shaped("arc_furnace", ["TTT", "BXB", "BKB"], {"T": cc("tungsten_ingot"), "B": cc("bronze_ingot"), "X": "blast_furnace", "K": cc("basic_casing")}, category="redstone")

shaped("wind_turbine", ["TTT", "CAC", "SGS"], {"T": cc("turbine_blade"), "C": cc("copper_coil"), "A": cc("advanced_casing"), "S": cc("steel_plate"), "G": "gold_ingot"}, category="redstone")
shaped("wind_turbine_tower", ["P", "P", "P"], {"P": cc("steel_plate")}, count=3, category="building")
shaped("battery_bank", ["SLS", "LAL", "SCS"], {"S": cc("steel_plate"), "L": cc("lithium_ingot"), "A": cc("advanced_casing"), "C": cc("capacitor_bank")}, category="redstone")
shaped("centrifuge", ["SGS", "MAM", "SCS"], {"S": cc("steel_plate"), "G": "glass", "M": cc("microchip"), "A": cc("advanced_casing"), "C": cc("copper_coil")}, category="redstone")
shaped("rtg", ["LCL", "CAC", "LCL"], {"L": cc("lead_plate"), "C": cc("copper_coil"), "A": cc("advanced_casing")}, category="redstone")

shaped("fission_reactor", ["LGL", "MRM", "LGL"], {"L": cc("lead_block"), "G": cc("graphite_block"), "M": cc("microchip"), "R": cc("reinforced_casing")}, category="redstone")

shaped("superconductor_cable", ["LLL", "CEC", "LLL"], {"L": cc("lithium_ingot"), "C": cc("copper_cable"), "E": cc("exotic_matter")}, count=8, category="redstone")

shaped("light_bulb", ["G", "F", "N"], {"G": "glass_pane", "F": cc("tungsten_filament"), "N": "iron_nugget"}, count=2, category="decorations")
shaped("table_lamp", [" W ", "WBW", " G "], {"W": "white_wool", "B": cc("light_bulb"), "G": "gold_ingot"}, category="decorations")
shaped("floor_lamp", ["WBW", " I ", " I "], {"W": "white_wool", "B": cc("light_bulb"), "I": "iron_ingot"}, category="decorations")
shaped("ceiling_lamp", ["NIN", "GBG"], {"N": "iron_nugget", "I": "iron_ingot", "G": "glass", "B": cc("light_bulb")}, category="decorations")
shaped("chandelier", [" C ", "BGB", "BGB"], {"C": "chain", "G": "gold_ingot", "B": cc("light_bulb")}, category="decorations")
shaped("wall_lamp", ["GI", "BI"], {"G": "glass_pane", "B": cc("light_bulb"), "I": "iron_ingot"}, category="decorations")
shaped("light_panel", ["GGG", "GLG", "GGG"], {"G": "glass", "L": cc("led")}, count=4, category="decorations")

ORE_SOURCES = {
    "iron": ["iron_ore", "deepslate_iron_ore", "raw_iron"],
    "gold": ["gold_ore", "deepslate_gold_ore", "raw_gold"],
    "copper": ["copper_ore", "deepslate_copper_ore", "raw_copper"],
}
for m in METALS:
    ORE_SOURCES[m] = [cc(f"{m}_ore"), cc(f"deepslate_{m}_ore"), cc(f"raw_{m}")]
for m, (ore, deep, raw) in ORE_SOURCES.items():
    dust = f"{m}_dust"
    machine(f"{m}_dust_from_ore", "crusher", [(ore, 1)], dust, 2, energy=2400, time=100)
    machine(f"{m}_dust_from_deepslate_ore", "crusher", [(deep, 1)], dust, 2, energy=2400, time=100)
    machine(f"{m}_dust_from_raw", "crusher", [(raw, 1)], dust, 1, extra=dust, chance=0.5, energy=1600, time=80)
machine("gravel_from_cobblestone", "crusher", [("cobblestone", 1)], "minecraft:gravel", energy=800, time=40)
machine("sand_from_gravel", "crusher", [("gravel", 1)], "minecraft:sand", extra="minecraft:flint", chance=0.1, energy=800, time=40)
machine("cobblestone_from_stone", "crusher", [("stone", 1)], "minecraft:cobblestone", energy=600, time=30)
machine("glowstone_dust", "crusher", [("glowstone", 1)], "minecraft:glowstone_dust", 4, energy=800, time=40)
machine("blaze_powder", "crusher", [("blaze_rod", 1)], "minecraft:blaze_powder", 3, extra="minecraft:blaze_powder", chance=0.5, energy=1200, time=60)
machine("bone_meal", "crusher", [("bone", 1)], "minecraft:bone_meal", 5, energy=600, time=30)
machine("string_from_wool", "crusher", [("#minecraft:wool", 1)], "minecraft:string", 4, energy=600, time=30)

machine("steel_ingot", "arc_furnace", [("iron_ingot", 1), ("#minecraft:coals", 1)], "steel_ingot", energy=9600, time=160)
machine("steel_ingot_from_dust", "arc_furnace", [(cc("iron_dust"), 1), ("#minecraft:coals", 1)], "steel_ingot", energy=8000, time=140)
machine("silicon", "arc_furnace", [("quartz", 1), ("#minecraft:coals", 1)], "silicon", energy=12800, time=200)
machine("graphite", "arc_furnace", [("#minecraft:coals", 2)], "graphite", energy=8000, time=160)

machine("enriched_uranium", "centrifuge", [(cc("uranium_ingot"), 2)], "enriched_uranium", energy=19200, time=400)
machine("enriched_uranium_from_dust", "centrifuge", [(cc("uranium_dust"), 2)], "enriched_uranium", energy=19200, time=400)
machine("dt_fuel_cell", "centrifuge", [(cc("lithium_ingot"), 1), (cc("deuterium_cell"), 1)], "dt_fuel_cell", energy=9600, time=200)

SILK = {"condition": "minecraft:match_tool", "predicate": {"enchantments": [{"enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]}}


def loot(name, pool):
    write(os.path.join(DATA, "loot_tables", "blocks", name + ".json"), {
        "type": "minecraft:block", "pools": [pool] if pool else [], "random_sequence": "computercraft:blocks/" + name,
    })


def drop_self(name, conditions=None):
    loot(name, {
        "bonus_rolls": 0.0,
        "conditions": conditions or [{"condition": "minecraft:survives_explosion"}],
        "entries": [{"type": "minecraft:item", "name": cc(name)}],
        "rolls": 1.0,
    })


for m in METALS:
    for ore in (f"{m}_ore", f"deepslate_{m}_ore"):
        loot(ore, {
            "bonus_rolls": 0.0,
            "entries": [{"type": "minecraft:alternatives", "children": [
                {"type": "minecraft:item", "conditions": [SILK], "name": cc(ore)},
                {"type": "minecraft:item", "name": cc(f"raw_{m}"), "functions": [
                    {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune", "formula": "minecraft:ore_drops"},
                    {"function": "minecraft:explosion_decay"},
                ]},
            ]}],
            "rolls": 1.0,
        })
for name in MACHINES + TOWER + CABLES + STORAGE + RAW_BLOCKS + [l for l in LAMPS if l != "floor_lamp"]:
    drop_self(name)
drop_self("floor_lamp", [{"condition": "minecraft:survives_explosion"}, {
    "block": cc("floor_lamp"), "condition": "minecraft:block_state_property", "properties": {"half": "lower"},
}])
loot("corium", None)


def tag(registry, namespace, path, values):
    write(os.path.join(RES, "data", namespace, "tags", registry, path + ".json"), {"replace": False, "values": values})


tag("blocks", "minecraft", "needs_stone_tool", [cc(b) for m in METALS if ORE_TOOL[m] == "stone" for b in (f"{m}_ore", f"deepslate_{m}_ore", f"raw_{m}_block", f"{m}_block")]
    + [cc("bronze_block")])
tag("blocks", "minecraft", "needs_iron_tool", [cc(b) for m in METALS if ORE_TOOL[m] == "iron" for b in (f"{m}_ore", f"deepslate_{m}_ore", f"raw_{m}_block", f"{m}_block")]
    + [cc("steel_block"), cc("fission_reactor")])
tag("blocks", "minecraft", "needs_diamond_tool", [cc("corium")])
tag("blocks", "minecraft", "beacon_base_blocks", [cc("steel_block"), cc("tungsten_block")])
tag("items", "minecraft", "beacon_payment_items", [cc("steel_ingot"), cc("tungsten_ingot")])
tag("damage_type", "minecraft", "bypasses_armor", [cc("radiation")])

ores_all = []
for m in METALS:
    ores = [cc(f"{m}_ore"), cc(f"deepslate_{m}_ore")]
    ores_all += ores
    for registry in ("blocks", "items"):
        tag(registry, "forge", f"ores/{m}", ores)
        tag(registry, "c", f"{m}_ores", ores)
        tag(registry, "forge", f"storage_blocks/{m}", [cc(f"{m}_block")])
        tag(registry, "c", f"{m}_blocks", [cc(f"{m}_block")])
        tag(registry, "forge", f"storage_blocks/raw_{m}", [cc(f"raw_{m}_block")])
        tag(registry, "c", f"raw_{m}_blocks", [cc(f"raw_{m}_block")])
    tag("items", "forge", f"raw_materials/{m}", [cc(f"raw_{m}")])
    tag("items", "c", f"raw_{m}_ores", [cc(f"raw_{m}")])
    tag("items", "forge", f"ingots/{m}", [cc(f"{m}_ingot")])
    tag("items", "c", f"{m}_ingots", [cc(f"{m}_ingot")])
for registry in ("blocks", "items"):
    tag(registry, "forge", "ores", ores_all)
    tag(registry, "c", "ores", ores_all)
    for alloy in ("steel", "bronze"):
        tag(registry, "forge", f"storage_blocks/{alloy}", [cc(f"{alloy}_block")])
        tag(registry, "c", f"{alloy}_blocks", [cc(f"{alloy}_block")])
for alloy in ("steel", "bronze"):
    tag("items", "forge", f"ingots/{alloy}", [cc(f"{alloy}_ingot")])
    tag("items", "c", f"{alloy}_ingots", [cc(f"{alloy}_ingot")])
for m in NUGGETS:
    tag("items", "forge", f"nuggets/{m}", [cc(f"{m}_nugget")])
    tag("items", "c", f"{m}_nuggets", [cc(f"{m}_nugget")])
for m in ["iron", "gold", "copper"] + METALS:
    tag("items", "forge", f"dusts/{m}", [cc(f"{m}_dust")])
    tag("items", "c", f"{m}_dusts", [cc(f"{m}_dust")])
for m in ["steel", "lead"]:
    tag("items", "forge", f"plates/{m}", [cc(f"{m}_plate")])
    tag("items", "c", f"{m}_plates", [cc(f"{m}_plate")])
tag("items", "forge", "silicon", [cc("silicon")])
tag("items", "c", "silicon", [cc("silicon")])

write(os.path.join(DATA, "damage_type", "radiation.json"), {"exhaustion": 0.0, "message_id": "computercraft.radiation", "scaling": "never"})

ORES_GEN = {
    "ore_tin": ("tin", 8, 9, "trapezoid", -16, 112, 0.0, None),
    "ore_lead": ("lead", 9, 8, "trapezoid", -32, 64, 0.0, None),
    "ore_tungsten": ("tungsten", 6, 5, "trapezoid", -48, 32, 0.0, None),
    "ore_lithium": ("lithium", 7, 4, "uniform", -16, 80, 0.0, None),
    "ore_uranium": ("uranium", 4, 3, "trapezoid", -64, 0, 0.5, None),
    "ore_uranium_buried": ("uranium", 8, None, "uniform", -64, -16, 1.0, 6),
}
for name, (metal, size, count, shape, low, high, discard, rarity) in ORES_GEN.items():
    write(os.path.join(DATA, "worldgen", "configured_feature", name + ".json"), {
        "type": "minecraft:ore",
        "config": {
            "discard_chance_on_air_exposure": discard,
            "size": size,
            "targets": [
                {"state": {"Name": cc(f"{metal}_ore")}, "target": {"predicate_type": "minecraft:tag_match", "tag": "minecraft:stone_ore_replaceables"}},
                {"state": {"Name": cc(f"deepslate_{metal}_ore")}, "target": {"predicate_type": "minecraft:tag_match", "tag": "minecraft:deepslate_ore_replaceables"}},
            ],
        },
    })
    placement = [{"type": "minecraft:rarity_filter", "chance": rarity}] if rarity else [{"type": "minecraft:count", "count": count}]
    placement += [
        {"type": "minecraft:in_square"},
        {"type": "minecraft:height_range", "height": {"type": "minecraft:" + shape, "min_inclusive": {"absolute": low}, "max_inclusive": {"absolute": high}}},
        {"type": "minecraft:biome"},
    ]
    write(os.path.join(DATA, "worldgen", "placed_feature", name + ".json"), {"feature": cc(name), "placement": placement})
    write(os.path.join(DATA, "forge", "biome_modifier", name + ".json"), {
        "type": "forge:add_features", "biomes": "#minecraft:is_overworld", "features": cc(name), "step": "underground_ores",
    })


def advancement(name, icon, criterion, parent="root", frame="task", xp=0, hidden=False):
    data = {"parent": "computercraft:unleashed/" + parent, "display": {
        "icon": {"item": cc(icon)},
        "title": {"translate": f"advancements.computercraft.unleashed.{name}.title"},
        "description": {"translate": f"advancements.computercraft.unleashed.{name}.description"},
        "frame": frame, "show_toast": True, "announce_to_chat": True, "hidden": hidden,
    }, "criteria": {name: criterion}}
    if xp:
        data["rewards"] = {"experience": xp}
    write(os.path.join(DATA, "advancements", "unleashed", name + ".json"), data)


def event(name):
    return {"trigger": "computercraft:unleashed", "conditions": {"event": name}}


def has(item_name):
    return {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": [cc(item_name)]}]}}


def placed(block):
    return {"trigger": "minecraft:placed_block", "conditions": {
        "location": [{"condition": "minecraft:block_state_property", "block": cc(block)}]
    }}

advancement("bronze", "bronze_ingot", has("bronze_ingot"))
advancement("grid", "grid_interface", placed("grid_interface"), parent="bronze")
advancement("lamp", "light_bulb", event("lamp"), parent="grid")
advancement("chandelier", "chandelier", event("chandelier"), parent="lamp", frame="goal")
advancement("full_steam", "steam_turbine", event("full_steam"), parent="bronze", frame="goal")
advancement("steel", "steel_ingot", event("steel"), parent="bronze")
advancement("wind", "wind_turbine", event("wind"), parent="steel")
advancement("storm", "wind_turbine", event("storm"), parent="wind", frame="challenge", xp=50)
advancement("giant_wind", "wind_turbine_tower", event("giant_wind"), parent="wind", frame="goal")
advancement("uranium", "raw_uranium", has("raw_uranium"), parent="steel")
advancement("enriched", "enriched_uranium", event("enriched"), parent="uranium")
advancement("critical", "fission_reactor", event("critical"), parent="enriched", frame="goal")
advancement("baseload", "fuel_rod", event("baseload"), parent="critical", frame="challenge", xp=100)
advancement("rtg", "rtg", event("rtg"), parent="critical")
advancement("meltdown", "corium", event("meltdown"), parent="critical", frame="challenge", hidden=True)

UNLOCKS = {
    "redstone": [
        ("copper_cable", "copper_wire"), ("superconductor_cable", "exotic_matter"), ("grid_interface", "copper_cable"),
        ("boiler", "basic_casing"), ("steam_turbine", "turbine_blade"), ("wind_turbine", "advanced_casing"),
        ("hydro_turbine", "turbine_blade"), ("fission_reactor", "enriched_uranium"), ("rtg", "depleted_fuel_rod"),
        ("battery_bank", "lithium_ingot"), ("electric_furnace", "basic_casing"), ("crusher", "basic_casing"),
        ("arc_furnace", "tungsten_ingot"), ("centrifuge", "microchip"),
    ],
    "building": [
        ("wind_turbine_tower", "steel_plate"), ("bronze_block", "bronze_ingot"),
    ],
    "decorations": [
        ("light_bulb", "tungsten_filament"), ("table_lamp", "light_bulb"), ("floor_lamp", "light_bulb"),
        ("ceiling_lamp", "light_bulb"), ("chandelier", "light_bulb"), ("wall_lamp", "light_bulb"), ("light_panel", "led"),
    ],
    "misc": [
        ("steel_plate", "steel_ingot"), ("lead_plate", "lead_ingot"), ("copper_wire", "minecraft:copper_ingot"),
        ("copper_coil", "copper_wire"), ("tungsten_filament", "tungsten_ingot"), ("microchip", "silicon_wafer"),
        ("led", "silicon_wafer"), ("turbine_blade", "minecraft:iron_ingot"), ("fuel_rod", "enriched_uranium"),
        ("bronze_ingot", "tin_ingot"), ("basic_casing", "bronze_ingot"), ("advanced_casing", "steel_plate"),
        ("reinforced_casing", "advanced_casing"),
    ],
}
for category, entries in UNLOCKS.items():
    for name, key in entries:
        write(os.path.join(DATA, "advancements", "recipes", category, name + ".json"), {
            "parent": "minecraft:recipes/root",
            "criteria": {
                "has_key": {"conditions": {"items": [{"items": [key if ":" in key else cc(key)]}]}, "trigger": "minecraft:inventory_changed"},
                "has_the_recipe": {"conditions": {"recipe": cc(name)}, "trigger": "minecraft:recipe_unlocked"},
            },
            "requirements": [["has_key", "has_the_recipe"]],
            "rewards": {"recipes": [cc(name)]},
            "sends_telemetry_event": False,
        })

PICK = ORES + RAW_BLOCKS + STORAGE + ["corium"] + MACHINES + TOWER + LAMPS
ids = [cc(n) for n in PICK]
for path in PICKAXE_TAGS:
    data = json.loads(open(path, encoding="utf-8").read())
    values = [v for v in data["values"] if v not in ids]
    at = values.index("computercraft:auto_sorter") + 1
    data["values"] = values[:at] + ids + values[at:]
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(data, indent=2) + "\n")

FIELDS = {}
for n in PICK:
    owner = "MaterialRegistry" if n in ORES + RAW_BLOCKS + STORAGE + ["corium"] else "PowerRegistry"
    FIELDS[n] = f"{owner}.Blocks.{n.upper()}.get()"
java = open(TAG_PROVIDER, encoding="utf-8").read()
start_mark = "            UnleashedRegistry.Blocks.AUTO_SORTER.get()"
assert java.count(start_mark) == 1, "TagProvider anchor not found once"
start = java.index(start_mark) + len(start_mark)
end = java.index("\n        );", start)
extra = ",\n".join("            " + FIELDS[n] for n in PICK)
java = java[:start] + ",\n" + extra + java[end:]
if "import dan200.computercraft.shared.unleashed.PowerRegistry;" not in java:
    java = java.replace("import dan200.computercraft.shared.unleashed.UnleashedRegistry;\n",
                        "import dan200.computercraft.shared.unleashed.PowerRegistry;\nimport dan200.computercraft.shared.unleashed.UnleashedRegistry;\n"
                        "import dan200.computercraft.shared.unleashed.material.MaterialRegistry;\n")
with open(TAG_PROVIDER, "w", encoding="utf-8", newline="\n") as f:
    f.write(java)

print("Unleashed part 2 data: %d files" % len(written))
