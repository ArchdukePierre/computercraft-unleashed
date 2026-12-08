import collections
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PROVIDER = os.path.join(ROOT, "projects", "common", "src", "datagen", "java", "dan200", "computercraft", "data", "LanguageProvider.java")
EN_US = os.path.join(ROOT, "projects", "common", "src", "generated", "resources", "assets", "computercraft", "lang", "en_us.json")

BEGIN = "        // ---- ComputerCraft: Unleashed (written by overhaul/tools/unleashed_lang.py) ----"
END = "        // ---- end of Unleashed ----"

STRINGS = []


def add(key, text):
    STRINGS.append(("add", key, text, None))


def config_group(path, text, tooltip):
    STRINGS.append((f"group:{path}", f"gui.computercraft.config.{path}", text, tooltip))


def config_entry(field, path, text, tooltip):
    STRINGS.append((f"entry:{field}", f"gui.computercraft.config.{path}", text, tooltip))

config_group("keep_loaded", "Keep computers running", (
    "Keeps running computers and turtles going when no player is near. A computer that is on keeps\n"
    "its own chunk loaded at the lowest level where blocks still work: its block entities and redstone\n"
    "run, but mobs, other entities, random ticks and mob spawning in that chunk do not. A turtle's\n"
    "chunk follows it."))
config_entry("keepLoaded", "keep_loaded.enabled", "Enabled",
             "Keep the chunks of running computers and turtles loaded.")
config_entry("keepLoadedPerPlayer", "keep_loaded.per_player", "Chunks per player", (
    "The most chunks one player's computers may keep loaded. Computers past the limit stop when\n"
    "their chunk unloads, as without this feature. Set to 0 for no limit."))
config_entry("keepLoadedPerWorld", "keep_loaded.per_world", "Chunks per world",
             "The most chunks computers may keep loaded in one world (dimension). Set to 0 for no limit.")
config_entry("keepLoadedOwnerOffline", "keep_loaded.while_owner_offline", "Keep while the owner is offline", (
    "Keep a player's computers running while that player is offline. Turn this off on busy servers\n"
    "to keep only the computers of players who are online."))

add("commands.computercraft.kept.synopsis", "List the chunks running computers keep loaded.")
add("commands.computercraft.kept.desc",
    "List every chunk kept loaded so the computers and turtles in it keep running, with their ids and owners.")
add("commands.computercraft.kept.none", "No chunks are kept loaded for computers.")
add("commands.computercraft.kept.restoring", "Waiting for its computers after the restart")
add("commands.computercraft.kept.refused", "Computer #%s at %s, %s, %s will stop when no one is near: %s.")
add("commands.computercraft.kept.world_cap", "this world already keeps %s chunks loaded for computers")
add("commands.computercraft.kept.player_cap", "your computers already keep %s chunks loaded")
add("commands.computercraft.kept.machines", "machines: %s")

for block, name in [
    ("photovoltaic_panel", "Photovoltaic Panel"),
    ("capacitor_bank", "Capacitor Bank"),
    ("fusion_core", "Fusion Reactor Core"),
    ("field_coil", "Field Coil"),
    ("quantum_processor", "Quantum Processor"),
    ("quantum_link", "Quantum Link"),
    ("particle_collider", "Particle Collider"),
    ("beam_pipe", "Beam Pipe"),
    ("field_generator", "Field Generator"),
    ("ar_controller", "AR Controller"),
]:
    add(f"block.computercraft.{block}", name)

for item, name in [
    ("deuterium_cell", "Deuterium Cell"),
    ("entangled_crystal", "Entangled Crystal"),
    ("exotic_matter", "Exotic Matter"),
    ("ar_lens", "AR Lens"),
]:
    add(f"item.computercraft.{item}", name)

add("item.computercraft.ar_lens.linked", "Lens linked to this controller")
add("item.computercraft.ar_lens.unlinked", "Use it on an AR controller to link it, then wear it")
add("item.computercraft.ar_lens.link", "Linked to controller %s")
add("item.computercraft.entangled_crystal.unpaired", "Not entangled. Crystals are made in pairs.")
add("item.computercraft.entangled_crystal.pair", "Pair %s")

add("gui.computercraft.unleashed.output", "Output: %s FE/t")
add("gui.computercraft.unleashed.stored", "Stored: %s of %s")
add("gui.computercraft.unleashed.solar.sky", "Sees the sky")
add("gui.computercraft.unleashed.solar.no_sky", "Cannot see the sky")
add("gui.computercraft.unleashed.capacitor.rates", "In %s/t, out %s/t")
add("gui.computercraft.unleashed.fusion.burning", "Plasma at %s million K, density %s")
add("gui.computercraft.unleashed.fusion.field", "Field %s (needs %s), stability %s%%")
add("gui.computercraft.unleashed.fusion.cold", "Not burning. Ignite it from a computer.")
add("gui.computercraft.unleashed.fusion.fuel", "Fuel %s, field coils %s")
add("gui.computercraft.unleashed.link.empty", "No crystal inside")
add("gui.computercraft.unleashed.link.pair", "Holds crystal %s")
add("gui.computercraft.unleashed.link.no_partner", "The other crystal is not in a loaded link")
add("gui.computercraft.unleashed.link.partner", "Linked to %s")
add("gui.computercraft.unleashed.quantum.qubits", "%s qubits, %s gates run")
add("gui.computercraft.unleashed.collider.ring", "Ring of %s pipes, up to %s TeV")
add("gui.computercraft.unleashed.collider.no_ring", "No ring: %s")
add("gui.computercraft.unleashed.collider.beam", "Beam at %s TeV, %s per collision")
add("gui.computercraft.unleashed.field.mode", "Mode %s, radius %s, strength %s%%")
add("gui.computercraft.unleashed.field.cost", "Uses %s FE/t")
add("gui.computercraft.unleashed.ar.elements", "Drawing %s of %s elements")
add("gui.computercraft.unleashed.ar.nobody", "Nobody is wearing a linked lens")
add("gui.computercraft.unleashed.ar.viewers", "Seen by %s")

for name, title, description in [
    ("root", "ComputerCraft: Unleashed", "Build a computer. Then build what it runs."),
    ("kept_running", "Never Sleeps", "Walk far away from a running computer. It keeps working."),
    ("solar", "Free Power", "Place a photovoltaic panel"),
    ("capacitor", "Charged Up", "Place a capacitor bank"),
    ("fusion_ignited", "A Star in a Box", "Ignite a fusion reactor from a computer"),
    ("fusion_hour", "Steady Burn", "Keep a fusion reactor burning for an hour"),
    ("quantum_circuit", "Superposition", "Run a circuit on a quantum processor"),
    ("entangled", "Spooky Action", "Craft a pair of entangled crystals"),
    ("quantum_cross_dimension", "Across Worlds", "Send something through a quantum link to another dimension"),
    ("first_collision", "Atom Smasher", "Fire the particle collider"),
    ("exotic_matter", "Strange Matter", "Make exotic matter in the particle collider"),
    ("field_generator", "Personal Space", "Turn on a field generator"),
    ("ar_lens", "Heads Up", "Link an AR lens to an AR controller"),
]:
    add(f"advancements.computercraft.unleashed.{name}.title", title)
    add(f"advancements.computercraft.unleashed.{name}.description", description)

config_group("unleashed", "ComputerCraft: Unleashed", "ComputerCraft: Unleashed machines.")
config_entry("fissionMeltdown", "unleashed.fission_meltdown", "Reactor meltdowns", (
    "Whether a fission reactor that overheats melts down: its core turns into corium, a radioactive\n"
    "block that must be mined out (nothing else is damaged). When off, an overheating reactor shuts\n"
    "itself down instead."))

for block, name in [
    ("copper_cable", "Copper Cable"),
    ("superconductor_cable", "Superconducting Cable"),
    ("grid_interface", "Grid Interface"),
    ("boiler", "Boiler"),
    ("steam_turbine", "Steam Turbine"),
    ("wind_turbine", "Wind Turbine"),
    ("hydro_turbine", "Hydro Turbine"),
    ("fission_reactor", "Fission Reactor"),
    ("rtg", "Radioisotope Generator"),
    ("battery_bank", "Battery Bank"),
    ("electric_furnace", "Electric Furnace"),
    ("crusher", "Crusher"),
    ("arc_furnace", "Arc Furnace"),
    ("centrifuge", "Centrifuge"),
    ("light_bulb", "Light Bulb"),
    ("table_lamp", "Table Lamp"),
    ("floor_lamp", "Floor Lamp"),
    ("ceiling_lamp", "Ceiling Lamp"),
    ("chandelier", "Chandelier"),
    ("wall_lamp", "Wall Lamp"),
    ("light_panel", "Light Panel"),
    ("wind_turbine_tower", "Wind Turbine Tower"),
    ("tin_ore", "Tin Ore"),
    ("deepslate_tin_ore", "Deepslate Tin Ore"),
    ("raw_tin_block", "Block of Raw Tin"),
    ("tin_block", "Block of Tin"),
    ("bronze_block", "Block of Bronze"),
    ("lead_ore", "Lead Ore"),
    ("deepslate_lead_ore", "Deepslate Lead Ore"),
    ("tungsten_ore", "Tungsten Ore"),
    ("deepslate_tungsten_ore", "Deepslate Tungsten Ore"),
    ("lithium_ore", "Lithium Ore"),
    ("deepslate_lithium_ore", "Deepslate Lithium Ore"),
    ("uranium_ore", "Uranium Ore"),
    ("deepslate_uranium_ore", "Deepslate Uranium Ore"),
    ("raw_lead_block", "Block of Raw Lead"),
    ("raw_tungsten_block", "Block of Raw Tungsten"),
    ("raw_lithium_block", "Block of Raw Lithium"),
    ("raw_uranium_block", "Block of Raw Uranium"),
    ("lead_block", "Block of Lead"),
    ("tungsten_block", "Block of Tungsten"),
    ("lithium_block", "Block of Lithium"),
    ("uranium_block", "Block of Uranium"),
    ("steel_block", "Block of Steel"),
    ("graphite_block", "Block of Graphite"),
    ("corium", "Corium"),
]:
    add(f"block.computercraft.{block}", name)

for item, name in [
    ("raw_lead", "Raw Lead"), ("raw_tungsten", "Raw Tungsten"), ("raw_lithium", "Raw Lithium"), ("raw_uranium", "Raw Uranium"),
    ("lead_ingot", "Lead Ingot"), ("tungsten_ingot", "Tungsten Ingot"), ("lithium_ingot", "Lithium Ingot"),
    ("uranium_ingot", "Uranium Ingot"), ("steel_ingot", "Steel Ingot"),
    ("lead_nugget", "Lead Nugget"), ("tungsten_nugget", "Tungsten Nugget"), ("uranium_nugget", "Uranium Nugget"),
    ("steel_nugget", "Steel Nugget"),
    ("iron_dust", "Iron Dust"), ("gold_dust", "Gold Dust"), ("copper_dust", "Copper Dust"), ("lead_dust", "Lead Dust"),
    ("tungsten_dust", "Tungsten Dust"), ("lithium_dust", "Lithium Dust"), ("uranium_dust", "Uranium Dust"),
    ("silicon", "Silicon"), ("silicon_wafer", "Silicon Wafer"), ("graphite", "Graphite"),
    ("steel_plate", "Steel Plate"), ("lead_plate", "Lead Plate"),
    ("copper_wire", "Copper Wire"), ("copper_coil", "Copper Coil"), ("tungsten_filament", "Tungsten Filament"),
    ("led", "LED"), ("microchip", "Microchip"), ("turbine_blade", "Turbine Blade"),
    ("enriched_uranium", "Enriched Uranium"), ("fuel_rod", "Fuel Rod"), ("depleted_fuel_rod", "Depleted Fuel Rod"),
    ("dt_fuel_cell", "D-T Fuel Cell"),
    ("raw_tin", "Raw Tin"), ("tin_ingot", "Tin Ingot"), ("tin_nugget", "Tin Nugget"), ("tin_dust", "Tin Dust"),
    ("bronze_ingot", "Bronze Ingot"), ("bronze_nugget", "Bronze Nugget"),
    ("basic_casing", "Basic Machine Casing"), ("advanced_casing", "Advanced Machine Casing"),
    ("reinforced_casing", "Reinforced Machine Casing"),
]:
    add(f"item.computercraft.{item}", name)

add("item.computercraft.basic_casing.tooltip", "The frame for tier 1 machines: boilers, turbines, furnaces and crushers")
add("item.computercraft.advanced_casing.tooltip", "The frame for tier 2 machines: wind turbines, batteries and centrifuges")
add("item.computercraft.reinforced_casing.tooltip", "The frame for tier 3 and 4: reactors, quantum processors, colliders and fusion")

add("item.computercraft.radioactive", "Radioactive")
add("item.computercraft.dt_fuel_cell.tooltip", "Fusion fuel: lasts twice as long as a deuterium cell")
add("item.computercraft.depleted_fuel_rod.tooltip", "Spent fuel. Its decay heat still runs an RTG.")
add("item.computercraft.depleted_fuel_rod.decay", "Decay heat left: %s")
add("item.computercraft.fuel_rod.burnup", "Burnt: %s")
add("effect.computercraft.radiation", "Radiation Sickness")
add("death.attack.computercraft.radiation", "%1$s died of radiation sickness")
add("death.attack.computercraft.radiation.player", "%1$s died of radiation sickness while fighting %2$s")

add("gui.computercraft.unleashed.grid.none", "Not on a grid. Touch a cable.")
add("gui.computercraft.unleashed.grid.size", "%s cables, %s devices")
add("gui.computercraft.unleashed.grid.flow", "Supply %s/t, demand %s/t")
add("gui.computercraft.unleashed.grid.stored", "Stored %s of %s")
add("gui.computercraft.unleashed.lamp.on", "On")
add("gui.computercraft.unleashed.lamp.unpowered", "On, but its grid has no power")
add("gui.computercraft.unleashed.lamp.off", "Off. Turn it on from a computer.")
add("gui.computercraft.unleashed.lamp.settings", "Brightness %s, colour %s")
add("gui.computercraft.unleashed.lamp.use", "Uses %s FE/t when lit")
add("gui.computercraft.unleashed.boiler.heat", "%s °C, making %s mB of steam a tick")
add("gui.computercraft.unleashed.boiler.rate", "Burn rate %s%%")
add("gui.computercraft.unleashed.boiler.sources", "Water sources %s, lava sources %s")
add("gui.computercraft.unleashed.turbine.speed", "Rotor at %s RPM")
add("gui.computercraft.unleashed.turbine.tripped", "Tripped at %s RPM. Reset it from a computer.")
add("gui.computercraft.unleashed.turbine.steam", "Steam %s mB/t, valve %s%%, load %s%%")
add("gui.computercraft.unleashed.wind.speed", "Wind %s m/s, rotor %s RPM")
add("gui.computercraft.unleashed.wind.size", "Tower %s blocks, blades %s blocks, rated %s FE/t")
add("gui.computercraft.unleashed.wind.pitch", "Blades at %s degrees")
add("gui.computercraft.unleashed.wind.braked", "Brake on. Release it from a computer.")
add("gui.computercraft.unleashed.wind.jammed", "A block is in the rotor's way")
add("gui.computercraft.unleashed.wind.broken", "Blades broken. Use a turbine blade on it.")
add("gui.computercraft.unleashed.hydro.flow", "Water flow %s, gate %s%%")
add("gui.computercraft.unleashed.rtg.rods", "%s spent rods, %s%% decay heat left")
add("gui.computercraft.unleashed.battery.mode", "Mode: %s")
add("gui.computercraft.unleashed.fission.power", "Power %s%%, fuel at %s K")
add("gui.computercraft.unleashed.fission.rods", "Control rods %s%% in, %s fuel rods")
add("gui.computercraft.unleashed.fission.shell", "Water %s, graphite %s, shielded %s%%")
add("gui.computercraft.unleashed.factory.running", "Working, %s made so far")
add("gui.computercraft.unleashed.factory.idle", "Idle (last batch made %s). Start it from a computer.")
add("gui.computercraft.unleashed.centrifuge.speed", "Rotor at %s RPM (set to %s)")
add("gui.computercraft.unleashed.centrifuge.crashed", "Rotor crashed at %s RPM (set to %s). Repair it from a computer.")

add("key.categories.computercraft", "ComputerCraft: Unleashed")
add("key.computercraft.guide", "See how it works (hold over an item)")
add("gui.computercraft.guide.title", "Guide")
add("gui.computercraft.guide.hold", "Hold %s to see how it works")
add("gui.computercraft.guide.heading", "HOW IT WORKS")
add("gui.computercraft.guide.step", "Step %s of %s")
add("gui.computercraft.guide.paused", "Paused. Press Space to play.")
add("gui.computercraft.guide.back", "Back a step (A or Left)")
add("gui.computercraft.guide.replay", "Start again (R)")
add("gui.computercraft.guide.next", "Next step (D or Right)")
add("gui.computercraft.guide.next_scene", "Next part (D or Right)")
add("gui.computercraft.guide.close", "Close (Esc)")
add("gui.computercraft.guide.index", "All guides")
add("gui.computercraft.guide.index_hint", "Click a block to see how it works")
add("gui.computercraft.guide.scenes", "%s parts")
add("gui.computercraft.guide.program", "In a program:")
add("gui.computercraft.home.app.guide", "Guide")
add("gui.computercraft.home.app.guide.desc", "See how every block works, step by step")

add("gui.computercraft.unleashed.jei.cost", "%s s at %s FE/t")
add("gui.computercraft.unleashed.jei.chance", "%s%% chance")
add("gui.computercraft.unleashed.jei.chance_short", "%s%%")
add("jei.computercraft.info.electric_furnace", "Smelts anything a furnace smelts, twice as fast, using 32 FE a tick. A program starts it.")
add("jei.computercraft.info.wind_turbine", "Stands on a tower of Wind Turbine Tower blocks: the taller the tower, the bigger the turbine and the more power it makes. A program releases its brake and sets the blade pitch. Every block the blades sweep must be clear.")
add("jei.computercraft.info.wind_turbine_tower", "Stack these under a wind turbine. Each blade is 0.55 times the hub's height, as on real turbines, so 48 sections carry a rotor 54 blocks across. For a giant, build the tower 3 by 3 and it joins into one round tube.")
add("jei.computercraft.info.tin", "Found in stone and deepslate from y -16 to 112, about as often as copper. Mine it with a stone pickaxe. Three copper ingots and one tin ingot make four bronze, the metal of the first machines.")
add("jei.computercraft.info.lead", "Found from y -32 to 64. Mine it with a stone pickaxe. Lead plates go into advanced machine casings and shield reactors.")
add("jei.computercraft.info.tungsten", "Found from y -48 to 32. Mine it with an iron pickaxe. Its electrodes run the arc furnace, its filaments light every bulb, and it armours reinforced machine casings.")
add("jei.computercraft.info.lithium", "Found from y -16 to 80. Mine it with a stone pickaxe. Used in battery banks, superconducting cable and D-T fusion fuel.")
add("jei.computercraft.info.uranium", "Rare and deep, from y -64 to 0. Mine it with an iron pickaxe. Enrich it in a centrifuge for fuel rods. It is radioactive.")

for name, title, description in [
    ("bronze", "Bronze Age", "Make bronze from copper and tin"),
    ("giant_wind", "Tall Tower", "Make power with a wind turbine on a tower 40 or more blocks tall"),
    ("steel", "Forged in Fire", "Make steel in an arc furnace"),
    ("grid", "Plugged In", "Place a grid interface"),
    ("lamp", "Let There Be Light", "Light a lamp from a program"),
    ("chandelier", "Ballroom", "Light a chandelier"),
    ("full_steam", "Full Steam Ahead", "Run a steam turbine at 1800 RPM"),
    ("wind", "Catch the Wind", "Make power with a wind turbine"),
    ("storm", "Weather the Storm", "Keep a wind turbine running through a minute of thunderstorm, unharmed"),
    ("uranium", "Yellowcake", "Mine raw uranium"),
    ("enriched", "Enrichment", "Enrich uranium in a centrifuge"),
    ("critical", "Critical Mass", "Bring a fission reactor to critical"),
    ("baseload", "Baseload", "Hold a fission reactor at 90% power for ten minutes"),
    ("rtg", "Spent but Not Wasted", "Power an RTG with a depleted fuel rod"),
    ("meltdown", "That Was Not Supposed to Happen", "Melt down a fission reactor"),
]:
    add(f"advancements.computercraft.unleashed.{name}.title", title)
    add(f"advancements.computercraft.unleashed.{name}.description", description)


def java_string(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n") + '"'


def provider_block():
    lines = [BEGIN]
    for call, key, text, _ in STRINGS:
        if call == "add":
            lines.append(f"        add({java_string(key)}, {java_string(text)});")
        elif call.startswith("group:"):
            lines.append(f"        addConfigGroup(ConfigSpec.serverSpec, {java_string(call[6:])}, {java_string(text)});")
        elif call.startswith("entry:"):
            lines.append(f"        addConfigEntry(ConfigSpec.{call[6:]}, {java_string(text)});")
    lines.append(END)
    return "\n".join(lines) + "\n"

add("block.computercraft.vault_core", "Vault Core")
add("item.computercraft.vault_link", "Vault Link")
add("item.computercraft.vault_link.unlinked", "Not tuned: use it on your Vault Core, then craft it onto a pocket computer")
add("item.computercraft.vault_link.linked", "Tuned to the Vault Core at %s, %s, %s (%s)")
add("upgrade.computercraft.vault_link.adjective", "Vault")
add("gui.computercraft.unleashed.vault.storage", "%s containers, %s of %s slots used")
add("gui.computercraft.unleashed.vault.kinds", "%s kinds of item")
add("gui.computercraft.unleashed.vault.no_pickup", "Put a chest on top: what you take arrives there")
add("gui.computercraft.unleashed.vault.dimensions", "Entangled crystal: reaches other dimensions")
add("gui.computercraft.unleashed.vault.not_yours", "This Vault Core belongs to someone else")
add("gui.computercraft.unleashed.vault.linked", "Vault Link tuned to this Vault Core")
add("gui.computercraft.home.app.vault", "Vault")
add("gui.computercraft.home.app.vault.desc", "Find anything in your storage and take it")
add("jei.computercraft.info.vault_core", "Keeps a list of everything in the chests, barrels and shulker boxes within 16 blocks. The Vault app on a computer next to it finds any item and puts it in the chest on top. Moving an item costs 1 FE.")
add("jei.computercraft.info.vault_link", "Use it on your Vault Core, then craft it onto a pocket computer: the Vault app on that pocket computer reaches your storage from anywhere and puts what you take in your inventory.")
for name, title, description in [
    ("vault", "Never Lost Again", "Take something from a Vault"),
    ("vault_other_dimension", "Long Reach", "Take something from your Vault while in another dimension"),
]:
    add(f"advancements.computercraft.unleashed.{name}.title", title)
    add(f"advancements.computercraft.unleashed.{name}.description", description)

config_entry("privateComputers", "private_computers", "Private computers", (
    "Whether computers and turtles placed by players are private until their owner shares them. A\n"
    "private computer's screen is open only to its owner, the friends they add in its Sharing app, and\n"
    "operators. Anyone else needs its password, and then can watch the screen and read the files but\n"
    "not type or change anything. Owners can still open any computer to everyone from the Sharing app.\n"
    "Set to false for the old behaviour, where anyone may use any computer its owner has not made\n"
    "private."))
add("gui.computercraft.home.app.sharing", "Sharing")
add("gui.computercraft.home.app.sharing.desc", "Choose who can use this computer, and who can watch it with a password")
add("gui.computercraft.sharing.title", "Sharing")
add("gui.computercraft.sharing.open", "Anyone can use this computer")
add("gui.computercraft.sharing.password_hint", "New password")
add("gui.computercraft.sharing.set", "Set")
add("gui.computercraft.sharing.remove_password", "Remove password")
add("gui.computercraft.sharing.no_password", "Set a password to let other players watch this computer: they see its screen and read its files, but change nothing.")
add("gui.computercraft.sharing.has_password", "Password set. Players who know it: %s. A new password locks them out until they type it.")
add("gui.computercraft.sharing.friends", "Friends")
add("gui.computercraft.sharing.friends.none", "No friends yet. Friends can use this computer and edit its files, as you can.")
add("gui.computercraft.sharing.friend.away", "%s (away)")
add("gui.computercraft.sharing.friend.remove", "Remove")
add("gui.computercraft.sharing.add", "Add a friend")
add("gui.computercraft.sharing.add.title", "Add a friend")
add("gui.computercraft.sharing.add.help", "Players in this world now, nearest first. Click one to let them use this computer and edit its files.")
add("gui.computercraft.sharing.add.none", "Nobody else is in this world right now.")
add("gui.computercraft.sharing.loading", "Loading...")
add("gui.computercraft.sharing.friend.added", "%s can now use this computer and edit its files.")
add("gui.computercraft.sharing.friend.gone", "That player has left the world.")
add("gui.computercraft.sharing.friend.owner", "That player owns this computer.")
add("gui.computercraft.sharing.friend.full", "A computer can have at most %s friends.")
add("gui.computercraft.sharing.password.set", "Password set. Anyone who had the old one must type the new one.")
add("gui.computercraft.sharing.password.removed", "Password removed. Nobody can watch with one now.")
add("gui.computercraft.sharing.password.too_long", "A password can be at most %s characters.")
add("gui.computercraft.sharing.password.title", "%s is private")
add("gui.computercraft.sharing.password.explain", "Type its password to watch it. You will see its screen and can read its files, but cannot change anything.")
add("gui.computercraft.sharing.password.label", "Password")
add("gui.computercraft.sharing.password.watch", "Watch")
add("gui.computercraft.sharing.password.wrong", "That password is wrong.")
add("gui.computercraft.sharing.password.too_many", "Too many tries. Wait a minute, then try again.")
add("gui.computercraft.sharing.private", "This computer is private. Ask its owner to add you as a friend.")
add("gui.computercraft.sharing.watching", "You are watching: you can read this computer, but not change anything.")
add("gui.computercraft.sharing.watching.title", "Watching")
add("gui.computercraft.sharing.badge", "Watching: you can read, not type")
add("gui.computercraft.sharing.closed", "You can no longer see this computer.")
add("gui.computercraft.sharing.changed", "Your access to this computer changed. Open it again.")
add("gui.computercraft.quill.status.read_only", "Read only: watching")
add("gui.computercraft.quill.message.watching", "You are watching this computer: you can read its files, but not change them.")

add("block.computercraft.quantum_teleporter", "Quantum Teleporter")
add("block.computercraft.quantum_item_teleporter", "Quantum Item Teleporter")
add("gui.computercraft.unleashed.teleporter.unlinked", "Not linked: put one crystal of an entangled pair in each teleporter")
add("gui.computercraft.unleashed.teleporter.no_partner", "The teleporter with the other crystal is not loaded, or there is none")
add("gui.computercraft.unleashed.teleporter.blocked", "The other teleporter is blocked: clear the two blocks above it")
add("gui.computercraft.unleashed.teleporter.no_power", "Not enough power: this trip needs %s")
add("gui.computercraft.unleashed.teleporter.partner", "Linked to the teleporter at %s, %s, %s (%s)")
add("gui.computercraft.unleashed.teleporter.cost", "A trip costs %s a passenger")
add("gui.computercraft.unleashed.teleporter.trips", "Trips: %s")
add("gui.computercraft.unleashed.item_teleporter.cost", "Each item costs %s FE")
add("gui.computercraft.unleashed.item_teleporter.counts", "Sent %s items, received %s")
add("jei.computercraft.info.quantum_teleporter", "Put one crystal of an entangled pair in each of two Quantum Teleporters. Stand on one for two seconds and you arrive on the other, at any distance and in any dimension. Animals, mobs and dropped items go too. A trip costs 1,000 FE plus 1 FE a block, or 20,000 FE to another dimension. Sneak to stay put.")
add("jei.computercraft.info.quantum_item_teleporter", "Put one crystal of an entangled pair in each of two Quantum Item Teleporters. Items fed into one (by a hopper, a pipe or by hand) arrive in the other and go into the container behind it. Both ways work at once. Each item costs 10 FE, or 100 FE to another dimension.")
for name, title, description in [
    ("quantum_teleport", "Beam Me Across", "Travel by Quantum Teleporter"),
    ("quantum_teleport_dimension", "No Portal Needed", "Travel to another dimension by Quantum Teleporter"),
    ("quantum_items", "Spooky Delivery", "Send items through a Quantum Item Teleporter"),
]:
    add(f"advancements.computercraft.unleashed.{name}.title", title)
    add(f"advancements.computercraft.unleashed.{name}.description", description)

add("block.computercraft.auto_sorter", "Auto Sorter")
add("gui.computercraft.unleashed.sorter.mode.all", "Sorting everything: puts away what arrives on top, tidies each container, gathers each item in one place")
add("gui.computercraft.unleashed.sorter.mode.input", "Only putting away what arrives in the container on top")
add("gui.computercraft.unleashed.sorter.mode.tidy", "Only tidying each container")
add("gui.computercraft.unleashed.sorter.mode.off", "Off: sneak and use it again to turn it on")
add("gui.computercraft.unleashed.sorter.storage", "%s containers, %s of %s slots used")
add("gui.computercraft.unleashed.sorter.no_storage", "No storage: put it against a chest, barrel or shulker box. It looks after every container joined to it.")
add("gui.computercraft.unleashed.sorter.no_input", "Put a chest, a barrel or a placed backpack on top: what you drop in it is put away")
add("gui.computercraft.unleashed.sorter.no_room", "No room for %s: add a container, or empty one")
add("gui.computercraft.unleashed.sorter.moved", "Moved %s items")
for name, text in [
    ("tools", "Tools and weapons"), ("armor", "Armor"), ("magic", "Brewing and enchanting"), ("food", "Food"),
    ("farming", "Farming"), ("redstone", "Redstone"), ("ores", "Ores and raw metal"), ("metals", "Ingots, gems and dusts"),
    ("wood", "Wood"), ("stone", "Stone and earth"), ("mob_drops", "Mob drops"), ("blocks", "Building blocks"), ("other", "Other items"),
]:
    add(f"gui.computercraft.unleashed.sorter.category.{name}", text)
add("jei.computercraft.info.auto_sorter", "Put it against your chests, barrels or shulker boxes, Sophisticated Storage's included: it looks after every container joined to it. Whatever you drop in the container on top (a chest, a barrel, or a placed backpack) goes where it belongs: with the same item, or else with things of its kind. It also tidies each container and gathers each item in one place. Moving an item costs 1 FE. Sneak and use it to change what it does.")
add("advancements.computercraft.unleashed.auto_sorter.title", "A Place for Everything")
add("advancements.computercraft.unleashed.auto_sorter.description", "Let an Auto Sorter put your things away")


def write_provider():
    s = open(PROVIDER, encoding="utf-8").read()
    block = provider_block()
    if BEGIN in s:
        a = s.index(BEGIN)
        b = s.index(END, a) + len(END) + 1
        s = s[:a] + block + s[b:]
    else:
        m = re.search(r"    private void addTranslations\(\) \{\n", s)
        assert m, "addTranslations not found"
        s = s[:m.end()] + block + "\n" + s[m.end():]
    open(PROVIDER, "w", encoding="utf-8", newline="\n").write(s)


def write_json():
    text = open(EN_US, encoding="utf-8").read()
    data = json.loads(text, object_pairs_hook=collections.OrderedDict)
    for _, key, value, tooltip in STRINGS:
        data[key] = value
        if tooltip is not None:
            data[key + ".tooltip"] = tooltip
    ordered = collections.OrderedDict(sorted(data.items()))
    open(EN_US, "w", encoding="utf-8", newline="\n").write(json.dumps(ordered, indent=2, ensure_ascii=False) + "\n")

add("gui.computercraft.home.app.handbook", "Handbook")
add("gui.computercraft.home.app.handbook.desc", "Read the handbook: every machine, recipe and function, with a search")
add("gui.computercraft.handbook.title", "Handbook")
add("gui.computercraft.handbook.search", "Search the book")
add("gui.computercraft.handbook.hint", "Left, Right: chapter    Ctrl+F: search    Esc: back")
add("gui.computercraft.handbook.none", "Nothing found")
add("gui.computercraft.handbook.found", "%s found")
add("gui.computercraft.handbook.found_many", "The first %s found")
add("gui.computercraft.handbook.missing", "The handbook could not be read.")
add("gui.computercraft.handbook.figure", "Click to see this built in the guide")
add("gui.computercraft.handbook.any_order", "any order")
add("gui.computercraft.handbook.previous", "Previous chapter")
add("gui.computercraft.handbook.next", "Next chapter")
add("gui.computercraft.handbook.part", "PART %s  %s")
add("gui.computercraft.handbook.tip", "TIP")
add("gui.computercraft.handbook.warn", "WATCH OUT")
add("gui.computercraft.handbook.tier", "TIER")
add("gui.computercraft.handbook.casing", "CASING")
add("gui.computercraft.handbook.power", "POWER")
add("gui.computercraft.handbook.starts", "STARTS WITH")


if __name__ == "__main__":
    write_provider()
    write_json()
    print(f"{len(STRINGS)} Unleashed strings written")
