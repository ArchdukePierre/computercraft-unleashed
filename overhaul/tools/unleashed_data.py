import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
DATA = os.path.join(ROOT, "projects", "common", "src", "main", "resources", "data", "computercraft")
TAG_PROVIDER = os.path.join(ROOT, "projects", "common", "src", "datagen", "java", "dan200", "computercraft", "data", "TagProvider.java")
PICKAXE_TAGS = [
    os.path.join(ROOT, "projects", loader, "src", "generated", "resources", "data", "minecraft", "tags", "blocks", "mineable", "pickaxe.json")
    for loader in ("forge", "fabric")
]

BLOCKS = [
    ("photovoltaic_panel", "PHOTOVOLTAIC_PANEL"),
    ("capacitor_bank", "CAPACITOR_BANK"),
    ("fusion_core", "FUSION_CORE"),
    ("field_coil", "FIELD_COIL"),
    ("quantum_processor", "QUANTUM_PROCESSOR"),
    ("quantum_link", "QUANTUM_LINK"),
    ("particle_collider", "PARTICLE_COLLIDER"),
    ("beam_pipe", "BEAM_PIPE"),
    ("field_generator", "FIELD_GENERATOR"),
    ("ar_controller", "AR_CONTROLLER"),
    ("vault_core", "VAULT_CORE"),
    ("quantum_teleporter", "QUANTUM_TELEPORTER"),
    ("quantum_item_teleporter", "QUANTUM_ITEM_TELEPORTER"),
    ("auto_sorter", "AUTO_SORTER"),
]


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(data, indent=2) + "\n")


def item(name):
    return {"item": name if ":" in name else "minecraft:" + name}


def shaped(name, pattern, key, count=1, category="redstone"):
    write(os.path.join(DATA, "recipes", name + ".json"), {
        "type": "minecraft:crafting_shaped",
        "category": category,
        "key": {k: item(v) for k, v in key.items()},
        "pattern": pattern,
        "result": {"count": count, "item": "computercraft:" + name},
        "show_notification": True,
    })

CC = "computercraft:"
shaped("capacitor_bank", ["BRB", "RCR", "BKB"],
       {"B": CC + "bronze_ingot", "R": "redstone", "C": "copper_block", "K": CC + "basic_casing"})
shaped("vault_core", ["BCB", "RKR", "BCB"],
       {"B": CC + "bronze_ingot", "C": "chest", "R": "redstone", "K": CC + "basic_casing"})
shaped("auto_sorter", ["BHB", "RCR", "BKB"],
       {"B": CC + "bronze_ingot", "H": "hopper", "R": "redstone", "C": "comparator", "K": CC + "basic_casing"})
shaped("vault_link", ["SMS", "PWP", "SMS"],
       {"S": CC + "steel_plate", "M": CC + "microchip", "P": "ender_pearl", "W": "computercraft:wireless_modem_normal"}, category="equipment")
shaped("photovoltaic_panel", ["GGG", "WWW", "SCS"],
       {"G": "glass", "W": CC + "silicon_wafer", "S": CC + "steel_plate", "C": CC + "copper_wire"})
shaped("field_generator", ["SPS", "DAD", "SCS"],
       {"S": CC + "steel_plate", "P": "ender_pearl", "D": "diamond", "A": CC + "advanced_casing", "C": CC + "copper_coil"})
shaped("ar_controller", ["SLS", "MWM", "SRS"],
       {"S": CC + "steel_plate", "L": CC + "led", "M": CC + "microchip", "W": "computercraft:wireless_modem_advanced", "R": "redstone"})
shaped("ar_lens", ["IMI", "GLG"],
       {"I": "iron_ingot", "M": CC + "microchip", "G": "light_blue_stained_glass_pane", "L": CC + "led"}, category="equipment")
shaped("quantum_processor", ["ADA", "MCM", "ARA"],
       {"A": "amethyst_shard", "D": "diamond", "M": CC + "microchip", "C": "computercraft:computer_advanced", "R": CC + "reinforced_casing"})
shaped("quantum_link", ["SAS", "AMA", "SOS"],
       {"S": CC + "steel_plate", "A": "amethyst_block", "M": "computercraft:wireless_modem_advanced", "O": "obsidian"})
shaped("particle_collider", ["SMS", "DCD", "SRS"],
       {"S": CC + "steel_plate", "M": CC + "microchip", "D": "diamond", "C": "computercraft:computer_advanced", "R": CC + "reinforced_casing"})
shaped("beam_pipe", ["SCS", "GGG", "SCS"],
       {"S": CC + "steel_plate", "C": CC + "copper_coil", "G": "glass"}, count=8)
shaped("field_coil", ["WWW", "WRW", "WWW"],
       {"W": CC + "superconductor_cable", "R": CC + "reinforced_casing"}, count=4)
shaped("fusion_core", ["TST", "XEX", "TRT"],
       {"T": CC + "tungsten_block", "S": CC + "superconductor_cable", "X": CC + "steel_block", "E": "end_crystal", "R": CC + "reinforced_casing"})
shaped("deuterium_cell", ["NGN", "GWG", "NGN"],
       {"N": "iron_nugget", "G": "glass_pane", "W": "water_bucket"}, count=4, category="misc")
write(os.path.join(DATA, "recipes", "entangled_pair.json"), {"type": "computercraft:entangled_pair", "category": "misc"})
shaped("quantum_teleporter", ["XEX", "QDQ", "FRF"],
       {"X": CC + "exotic_matter", "E": "ender_eye", "Q": CC + "quantum_processor", "D": "diamond_block",
        "F": CC + "field_coil", "R": CC + "reinforced_casing"})
shaped("quantum_item_teleporter", ["SES", "QHQ", "SRS"],
       {"S": CC + "steel_plate", "E": "ender_eye", "Q": CC + "quantum_processor", "H": "hopper", "R": CC + "reinforced_casing"})

UNLOCKS = [
    ("photovoltaic_panel", "redstone", "computercraft:silicon_wafer"),
    ("capacitor_bank", "redstone", "computercraft:basic_casing"),
    ("field_coil", "redstone", "computercraft:superconductor_cable"),
    ("fusion_core", "redstone", "computercraft:superconductor_cable"),
    ("deuterium_cell", "misc", "computercraft:fusion_core"),
    ("quantum_processor", "redstone", "computercraft:reinforced_casing"),
    ("quantum_link", "redstone", "computercraft:wireless_modem_advanced"),
    ("particle_collider", "redstone", "computercraft:reinforced_casing"),
    ("beam_pipe", "redstone", "computercraft:particle_collider"),
    ("field_generator", "redstone", "computercraft:advanced_casing"),
    ("ar_controller", "redstone", "computercraft:microchip"),
    ("ar_lens", "equipment", "computercraft:ar_controller"),
    ("entangled_pair", "misc", "computercraft:exotic_matter"),
    ("vault_core", "redstone", "computercraft:basic_casing"),
    ("vault_link", "equipment", "computercraft:vault_core"),
    ("quantum_teleporter", "redstone", "computercraft:exotic_matter"),
    ("quantum_item_teleporter", "redstone", "computercraft:quantum_processor"),
    ("auto_sorter", "redstone", "computercraft:basic_casing"),
]
for name, category, key in UNLOCKS:
    write(os.path.join(DATA, "advancements", "recipes", category, name + ".json"), {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_key": {"conditions": {"items": [{"items": [key]}]}, "trigger": "minecraft:inventory_changed"},
            "has_the_recipe": {"conditions": {"recipe": "computercraft:" + name}, "trigger": "minecraft:recipe_unlocked"},
        },
        "requirements": [["has_key", "has_the_recipe"]],
        "rewards": {"recipes": ["computercraft:" + name]},
        "sends_telemetry_event": False,
    })

for name, _ in BLOCKS:
    write(os.path.join(DATA, "loot_tables", "blocks", name + ".json"), {
        "type": "minecraft:block",
        "pools": [{
            "bonus_rolls": 0.0,
            "conditions": [{"condition": "minecraft:survives_explosion"}],
            "entries": [{"type": "minecraft:item", "name": "computercraft:" + name}],
            "rolls": 1.0,
        }],
        "random_sequence": "computercraft:blocks/" + name,
    })

def advancement(name, icon, criterion, parent="root", frame="task", xp=0, hidden=False, background=None):
    display = {
        "icon": {"item": "computercraft:" + icon},
        "title": {"translate": f"advancements.computercraft.unleashed.{name}.title"},
        "description": {"translate": f"advancements.computercraft.unleashed.{name}.description"},
        "frame": frame,
        "show_toast": True,
        "announce_to_chat": True,
        "hidden": hidden,
    }
    if background:
        display["background"] = background
    data = {}
    if parent:
        data["parent"] = "computercraft:unleashed/" + parent
    data["display"] = display
    data["criteria"] = {name: criterion}
    if xp:
        data["rewards"] = {"experience": xp}
    write(os.path.join(DATA, "advancements", "unleashed", name + ".json"), data)


def event(name):
    return {"trigger": "computercraft:unleashed", "conditions": {"event": name}}


def placed(block):
    return {"trigger": "minecraft:placed_block", "conditions": {
        "location": [{"condition": "minecraft:block_state_property", "block": "computercraft:" + block}]
    }}


def has(item_name):
    return {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": ["computercraft:" + item_name]}]}}


advancement("root", "fusion_core",
            {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"tag": "computercraft:computer"}]}},
            parent=None, background="minecraft:textures/block/deepslate_tiles.png")
advancement("kept_running", "computer_advanced", event("kept_running"))
advancement("solar", "photovoltaic_panel", placed("photovoltaic_panel"))
advancement("capacitor", "capacitor_bank", placed("capacitor_bank"), parent="solar")
advancement("fusion_ignited", "fusion_core", event("fusion_ignited"), parent="capacitor", frame="goal")
advancement("fusion_hour", "deuterium_cell", event("fusion_hour"), parent="fusion_ignited", frame="challenge", xp=100)
advancement("quantum_circuit", "quantum_processor", event("quantum_circuit"))
advancement("entangled", "entangled_crystal", has("entangled_crystal"), parent="quantum_circuit")
advancement("quantum_cross_dimension", "quantum_link", event("quantum_link_cross_dimension"), parent="entangled", frame="challenge", xp=100)
advancement("first_collision", "particle_collider", event("first_collision"))
advancement("exotic_matter", "exotic_matter", event("exotic_matter"), parent="first_collision", frame="challenge", xp=100)
advancement("field_generator", "field_generator", event("field_generator"))
advancement("ar_lens", "ar_lens", event("ar_lens"))
advancement("vault", "vault_core", event("vault"))
advancement("vault_other_dimension", "vault_link", event("vault_other_dimension"), parent="vault", frame="goal", xp=50)
advancement("quantum_teleport", "quantum_teleporter", event("quantum_teleport"), parent="entangled", frame="goal", xp=50)
advancement("quantum_teleport_dimension", "quantum_teleporter", event("quantum_teleport_dimension"), parent="quantum_teleport",
            frame="challenge", xp=100)
advancement("quantum_items", "quantum_item_teleporter", event("quantum_items"), parent="entangled")
advancement("auto_sorter", "auto_sorter", event("auto_sorter"))

ids = ["computercraft:" + name for name, _ in BLOCKS]
for path in PICKAXE_TAGS:
    with open(path, encoding="utf-8") as f:
        text = f.read()
    data = json.loads(text)
    values = [v for v in data["values"] if v not in ids]
    at = values.index("computercraft:holoprojector") + 1
    data["values"] = values[:at] + ids + values[at:]
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(data, indent=2) + "\n")

with open(TAG_PROVIDER, encoding="utf-8") as f:
    java = f.read()
anchor = "            ModRegistry.Blocks.HOLOPROJECTOR.get()\n        );"
if "UnleashedRegistry.Blocks.PHOTOVOLTAIC_PANEL" not in java:
    assert java.count(anchor) == 1, "TagProvider anchor not found once"
    extra = ",\n".join(f"            UnleashedRegistry.Blocks.{field}.get()" for _, field in BLOCKS)
    java = java.replace(anchor, "            ModRegistry.Blocks.HOLOPROJECTOR.get(),\n" + extra + "\n        );")
    java = java.replace("import dan200.computercraft.shared.platform.RegistryWrappers;\n",
                        "import dan200.computercraft.shared.platform.RegistryWrappers;\nimport dan200.computercraft.shared.unleashed.UnleashedRegistry;\n")
    assert "import dan200.computercraft.shared.unleashed.UnleashedRegistry;" in java
    with open(TAG_PROVIDER, "w", encoding="utf-8", newline="\n") as f:
        f.write(java)

print("Unleashed data written")
