// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.data;

import com.google.gson.JsonObject;
import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.ComputerCraftTags;
import dan200.computercraft.api.pocket.PocketUpgradeDataProvider;
import dan200.computercraft.api.turtle.TurtleUpgradeDataProvider;
import dan200.computercraft.api.upgrades.UpgradeBase;
import dan200.computercraft.client.gui.AbstractComputerScreen;
import dan200.computercraft.client.gui.NoTermComputerScreen;
import dan200.computercraft.client.gui.widgets.ComputerSidebar;
import dan200.computercraft.core.metrics.Metric;
import dan200.computercraft.core.metrics.Metrics;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.command.arguments.ComputerSelector;
import dan200.computercraft.shared.computer.metrics.basic.Aggregate;
import dan200.computercraft.shared.computer.metrics.basic.AggregatedMetric;
import dan200.computercraft.shared.computer.upload.UploadResult;
import dan200.computercraft.shared.config.ConfigFile;
import dan200.computercraft.shared.config.ConfigSpec;
import dan200.computercraft.shared.peripheral.modem.wired.CableBlockEntity;
import dan200.computercraft.shared.platform.RegistryWrappers;
import dan200.computercraft.shared.turtle.upgrades.TurtleStorage;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

public final class LanguageProvider implements DataProvider {
    private final PackOutput output;
    private final TurtleUpgradeDataProvider turtleUpgrades;
    private final PocketUpgradeDataProvider pocketUpgrades;

    private final Map<String, String> translations = new HashMap<>();

    public LanguageProvider(PackOutput output, TurtleUpgradeDataProvider turtleUpgrades, PocketUpgradeDataProvider pocketUpgrades) {
        this.output = output;
        this.turtleUpgrades = turtleUpgrades;
        this.pocketUpgrades = pocketUpgrades;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cachedOutput) {
        addTranslations();
        getExpectedKeys().forEach(x -> {
            if (!translations.containsKey(x)) throw new IllegalStateException("No translation for " + x);
        });

        var json = new JsonObject();
        for (var pair : translations.entrySet()) json.addProperty(pair.getKey(), pair.getValue());
        return DataProvider.saveStable(cachedOutput, json, output.getOutputFolder().resolve("assets/" + ComputerCraftAPI.MOD_ID + "/lang/en_us.json"));
    }

    @Override
    public String getName() {
        return "Languages";
    }

    private void addTranslations() {
        addConfigGroup(ConfigSpec.serverSpec, "keep_loaded", "Keep computers running");
        addConfigEntry(ConfigSpec.keepLoaded, "Enabled");
        addConfigEntry(ConfigSpec.keepLoadedPerPlayer, "Chunks per player");
        addConfigEntry(ConfigSpec.keepLoadedPerWorld, "Chunks per world");
        addConfigEntry(ConfigSpec.keepLoadedOwnerOffline, "Keep while the owner is offline");
        add("commands.computercraft.kept.synopsis", "List the chunks running computers keep loaded.");
        add("commands.computercraft.kept.desc", "List every chunk kept loaded so the computers and turtles in it keep running, with their ids and owners.");
        add("commands.computercraft.kept.none", "No chunks are kept loaded for computers.");
        add("commands.computercraft.kept.restoring", "Waiting for its computers after the restart");
        add("commands.computercraft.kept.refused", "Computer #%s at %s, %s, %s will stop when no one is near: %s.");
        add("commands.computercraft.kept.world_cap", "this world already keeps %s chunks loaded for computers");
        add("commands.computercraft.kept.player_cap", "your computers already keep %s chunks loaded");
        add("commands.computercraft.kept.machines", "machines: %s");
        add("block.computercraft.photovoltaic_panel", "Photovoltaic Panel");
        add("block.computercraft.capacitor_bank", "Capacitor Bank");
        add("block.computercraft.fusion_core", "Fusion Reactor Core");
        add("block.computercraft.field_coil", "Field Coil");
        add("block.computercraft.quantum_processor", "Quantum Processor");
        add("block.computercraft.quantum_link", "Quantum Link");
        add("block.computercraft.particle_collider", "Particle Collider");
        add("block.computercraft.beam_pipe", "Beam Pipe");
        add("block.computercraft.field_generator", "Field Generator");
        add("block.computercraft.ar_controller", "AR Controller");
        add("item.computercraft.deuterium_cell", "Deuterium Cell");
        add("item.computercraft.entangled_crystal", "Entangled Crystal");
        add("item.computercraft.exotic_matter", "Exotic Matter");
        add("item.computercraft.ar_lens", "AR Lens");
        add("item.computercraft.ar_lens.linked", "Lens linked to this controller");
        add("item.computercraft.ar_lens.unlinked", "Use it on an AR controller to link it, then wear it");
        add("item.computercraft.ar_lens.link", "Linked to controller %s");
        add("item.computercraft.entangled_crystal.unpaired", "Not entangled. Crystals are made in pairs.");
        add("item.computercraft.entangled_crystal.pair", "Pair %s");
        add("gui.computercraft.unleashed.output", "Output: %s FE/t");
        add("gui.computercraft.unleashed.stored", "Stored: %s of %s");
        add("gui.computercraft.unleashed.solar.sky", "Sees the sky");
        add("gui.computercraft.unleashed.solar.no_sky", "Cannot see the sky");
        add("gui.computercraft.unleashed.capacitor.rates", "In %s/t, out %s/t");
        add("gui.computercraft.unleashed.fusion.burning", "Plasma at %s million K, density %s");
        add("gui.computercraft.unleashed.fusion.field", "Field %s (needs %s), stability %s%%");
        add("gui.computercraft.unleashed.fusion.cold", "Not burning. Ignite it from a computer.");
        add("gui.computercraft.unleashed.fusion.fuel", "Fuel %s, field coils %s");
        add("gui.computercraft.unleashed.link.empty", "No crystal inside");
        add("gui.computercraft.unleashed.link.pair", "Holds crystal %s");
        add("gui.computercraft.unleashed.link.no_partner", "The other crystal is not in a loaded link");
        add("gui.computercraft.unleashed.link.partner", "Linked to %s");
        add("gui.computercraft.unleashed.quantum.qubits", "%s qubits, %s gates run");
        add("gui.computercraft.unleashed.collider.ring", "Ring of %s pipes, up to %s TeV");
        add("gui.computercraft.unleashed.collider.no_ring", "No ring: %s");
        add("gui.computercraft.unleashed.collider.beam", "Beam at %s TeV, %s per collision");
        add("gui.computercraft.unleashed.field.mode", "Mode %s, radius %s, strength %s%%");
        add("gui.computercraft.unleashed.field.cost", "Uses %s FE/t");
        add("gui.computercraft.unleashed.ar.elements", "Drawing %s of %s elements");
        add("gui.computercraft.unleashed.ar.nobody", "Nobody is wearing a linked lens");
        add("gui.computercraft.unleashed.ar.viewers", "Seen by %s");
        add("advancements.computercraft.unleashed.root.title", "ComputerCraft: Unleashed");
        add("advancements.computercraft.unleashed.root.description", "Build a computer. Then build what it runs.");
        add("advancements.computercraft.unleashed.kept_running.title", "Never Sleeps");
        add("advancements.computercraft.unleashed.kept_running.description", "Walk far away from a running computer. It keeps working.");
        add("advancements.computercraft.unleashed.solar.title", "Free Power");
        add("advancements.computercraft.unleashed.solar.description", "Place a photovoltaic panel");
        add("advancements.computercraft.unleashed.capacitor.title", "Charged Up");
        add("advancements.computercraft.unleashed.capacitor.description", "Place a capacitor bank");
        add("advancements.computercraft.unleashed.fusion_ignited.title", "A Star in a Box");
        add("advancements.computercraft.unleashed.fusion_ignited.description", "Ignite a fusion reactor from a computer");
        add("advancements.computercraft.unleashed.fusion_hour.title", "Steady Burn");
        add("advancements.computercraft.unleashed.fusion_hour.description", "Keep a fusion reactor burning for an hour");
        add("advancements.computercraft.unleashed.quantum_circuit.title", "Superposition");
        add("advancements.computercraft.unleashed.quantum_circuit.description", "Run a circuit on a quantum processor");
        add("advancements.computercraft.unleashed.entangled.title", "Spooky Action");
        add("advancements.computercraft.unleashed.entangled.description", "Craft a pair of entangled crystals");
        add("advancements.computercraft.unleashed.quantum_cross_dimension.title", "Across Worlds");
        add("advancements.computercraft.unleashed.quantum_cross_dimension.description", "Send something through a quantum link to another dimension");
        add("advancements.computercraft.unleashed.first_collision.title", "Atom Smasher");
        add("advancements.computercraft.unleashed.first_collision.description", "Fire the particle collider");
        add("advancements.computercraft.unleashed.exotic_matter.title", "Strange Matter");
        add("advancements.computercraft.unleashed.exotic_matter.description", "Make exotic matter in the particle collider");
        add("advancements.computercraft.unleashed.field_generator.title", "Personal Space");
        add("advancements.computercraft.unleashed.field_generator.description", "Turn on a field generator");
        add("advancements.computercraft.unleashed.ar_lens.title", "Heads Up");
        add("advancements.computercraft.unleashed.ar_lens.description", "Link an AR lens to an AR controller");
        addConfigGroup(ConfigSpec.serverSpec, "unleashed", "ComputerCraft: Unleashed");
        addConfigEntry(ConfigSpec.fissionMeltdown, "Reactor meltdowns");
        add("block.computercraft.copper_cable", "Copper Cable");
        add("block.computercraft.superconductor_cable", "Superconducting Cable");
        add("block.computercraft.grid_interface", "Grid Interface");
        add("block.computercraft.boiler", "Boiler");
        add("block.computercraft.steam_turbine", "Steam Turbine");
        add("block.computercraft.wind_turbine", "Wind Turbine");
        add("block.computercraft.hydro_turbine", "Hydro Turbine");
        add("block.computercraft.fission_reactor", "Fission Reactor");
        add("block.computercraft.rtg", "Radioisotope Generator");
        add("block.computercraft.battery_bank", "Battery Bank");
        add("block.computercraft.electric_furnace", "Electric Furnace");
        add("block.computercraft.crusher", "Crusher");
        add("block.computercraft.arc_furnace", "Arc Furnace");
        add("block.computercraft.centrifuge", "Centrifuge");
        add("block.computercraft.light_bulb", "Light Bulb");
        add("block.computercraft.table_lamp", "Table Lamp");
        add("block.computercraft.floor_lamp", "Floor Lamp");
        add("block.computercraft.ceiling_lamp", "Ceiling Lamp");
        add("block.computercraft.chandelier", "Chandelier");
        add("block.computercraft.wall_lamp", "Wall Lamp");
        add("block.computercraft.light_panel", "Light Panel");
        add("block.computercraft.wind_turbine_tower", "Wind Turbine Tower");
        add("block.computercraft.tin_ore", "Tin Ore");
        add("block.computercraft.deepslate_tin_ore", "Deepslate Tin Ore");
        add("block.computercraft.raw_tin_block", "Block of Raw Tin");
        add("block.computercraft.tin_block", "Block of Tin");
        add("block.computercraft.bronze_block", "Block of Bronze");
        add("block.computercraft.lead_ore", "Lead Ore");
        add("block.computercraft.deepslate_lead_ore", "Deepslate Lead Ore");
        add("block.computercraft.tungsten_ore", "Tungsten Ore");
        add("block.computercraft.deepslate_tungsten_ore", "Deepslate Tungsten Ore");
        add("block.computercraft.lithium_ore", "Lithium Ore");
        add("block.computercraft.deepslate_lithium_ore", "Deepslate Lithium Ore");
        add("block.computercraft.uranium_ore", "Uranium Ore");
        add("block.computercraft.deepslate_uranium_ore", "Deepslate Uranium Ore");
        add("block.computercraft.raw_lead_block", "Block of Raw Lead");
        add("block.computercraft.raw_tungsten_block", "Block of Raw Tungsten");
        add("block.computercraft.raw_lithium_block", "Block of Raw Lithium");
        add("block.computercraft.raw_uranium_block", "Block of Raw Uranium");
        add("block.computercraft.lead_block", "Block of Lead");
        add("block.computercraft.tungsten_block", "Block of Tungsten");
        add("block.computercraft.lithium_block", "Block of Lithium");
        add("block.computercraft.uranium_block", "Block of Uranium");
        add("block.computercraft.steel_block", "Block of Steel");
        add("block.computercraft.graphite_block", "Block of Graphite");
        add("block.computercraft.corium", "Corium");
        add("item.computercraft.raw_lead", "Raw Lead");
        add("item.computercraft.raw_tungsten", "Raw Tungsten");
        add("item.computercraft.raw_lithium", "Raw Lithium");
        add("item.computercraft.raw_uranium", "Raw Uranium");
        add("item.computercraft.lead_ingot", "Lead Ingot");
        add("item.computercraft.tungsten_ingot", "Tungsten Ingot");
        add("item.computercraft.lithium_ingot", "Lithium Ingot");
        add("item.computercraft.uranium_ingot", "Uranium Ingot");
        add("item.computercraft.steel_ingot", "Steel Ingot");
        add("item.computercraft.lead_nugget", "Lead Nugget");
        add("item.computercraft.tungsten_nugget", "Tungsten Nugget");
        add("item.computercraft.uranium_nugget", "Uranium Nugget");
        add("item.computercraft.steel_nugget", "Steel Nugget");
        add("item.computercraft.iron_dust", "Iron Dust");
        add("item.computercraft.gold_dust", "Gold Dust");
        add("item.computercraft.copper_dust", "Copper Dust");
        add("item.computercraft.lead_dust", "Lead Dust");
        add("item.computercraft.tungsten_dust", "Tungsten Dust");
        add("item.computercraft.lithium_dust", "Lithium Dust");
        add("item.computercraft.uranium_dust", "Uranium Dust");
        add("item.computercraft.silicon", "Silicon");
        add("item.computercraft.silicon_wafer", "Silicon Wafer");
        add("item.computercraft.graphite", "Graphite");
        add("item.computercraft.steel_plate", "Steel Plate");
        add("item.computercraft.lead_plate", "Lead Plate");
        add("item.computercraft.copper_wire", "Copper Wire");
        add("item.computercraft.copper_coil", "Copper Coil");
        add("item.computercraft.tungsten_filament", "Tungsten Filament");
        add("item.computercraft.led", "LED");
        add("item.computercraft.microchip", "Microchip");
        add("item.computercraft.turbine_blade", "Turbine Blade");
        add("item.computercraft.enriched_uranium", "Enriched Uranium");
        add("item.computercraft.fuel_rod", "Fuel Rod");
        add("item.computercraft.depleted_fuel_rod", "Depleted Fuel Rod");
        add("item.computercraft.dt_fuel_cell", "D-T Fuel Cell");
        add("item.computercraft.raw_tin", "Raw Tin");
        add("item.computercraft.tin_ingot", "Tin Ingot");
        add("item.computercraft.tin_nugget", "Tin Nugget");
        add("item.computercraft.tin_dust", "Tin Dust");
        add("item.computercraft.bronze_ingot", "Bronze Ingot");
        add("item.computercraft.bronze_nugget", "Bronze Nugget");
        add("item.computercraft.basic_casing", "Basic Machine Casing");
        add("item.computercraft.advanced_casing", "Advanced Machine Casing");
        add("item.computercraft.reinforced_casing", "Reinforced Machine Casing");
        add("item.computercraft.basic_casing.tooltip", "The frame for tier 1 machines: boilers, turbines, furnaces and crushers");
        add("item.computercraft.advanced_casing.tooltip", "The frame for tier 2 machines: wind turbines, batteries and centrifuges");
        add("item.computercraft.reinforced_casing.tooltip", "The frame for tier 3 and 4: reactors, quantum processors, colliders and fusion");
        add("item.computercraft.radioactive", "Radioactive");
        add("item.computercraft.dt_fuel_cell.tooltip", "Fusion fuel: lasts twice as long as a deuterium cell");
        add("item.computercraft.depleted_fuel_rod.tooltip", "Spent fuel. Its decay heat still runs an RTG.");
        add("item.computercraft.depleted_fuel_rod.decay", "Decay heat left: %s");
        add("item.computercraft.fuel_rod.burnup", "Burnt: %s");
        add("effect.computercraft.radiation", "Radiation Sickness");
        add("death.attack.computercraft.radiation", "%1$s died of radiation sickness");
        add("death.attack.computercraft.radiation.player", "%1$s died of radiation sickness while fighting %2$s");
        add("gui.computercraft.unleashed.grid.none", "Not on a grid. Touch a cable.");
        add("gui.computercraft.unleashed.grid.size", "%s cables, %s devices");
        add("gui.computercraft.unleashed.grid.flow", "Supply %s/t, demand %s/t");
        add("gui.computercraft.unleashed.grid.stored", "Stored %s of %s");
        add("gui.computercraft.unleashed.lamp.on", "On");
        add("gui.computercraft.unleashed.lamp.unpowered", "On, but its grid has no power");
        add("gui.computercraft.unleashed.lamp.off", "Off. Turn it on from a computer.");
        add("gui.computercraft.unleashed.lamp.settings", "Brightness %s, colour %s");
        add("gui.computercraft.unleashed.lamp.use", "Uses %s FE/t when lit");
        add("gui.computercraft.unleashed.boiler.heat", "%s °C, making %s mB of steam a tick");
        add("gui.computercraft.unleashed.boiler.rate", "Burn rate %s%%");
        add("gui.computercraft.unleashed.boiler.sources", "Water sources %s, lava sources %s");
        add("gui.computercraft.unleashed.turbine.speed", "Rotor at %s RPM");
        add("gui.computercraft.unleashed.turbine.tripped", "Tripped at %s RPM. Reset it from a computer.");
        add("gui.computercraft.unleashed.turbine.steam", "Steam %s mB/t, valve %s%%, load %s%%");
        add("gui.computercraft.unleashed.wind.speed", "Wind %s m/s, rotor %s RPM");
        add("gui.computercraft.unleashed.wind.size", "Tower %s blocks, blades %s blocks, rated %s FE/t");
        add("gui.computercraft.unleashed.wind.pitch", "Blades at %s degrees");
        add("gui.computercraft.unleashed.wind.braked", "Brake on. Release it from a computer.");
        add("gui.computercraft.unleashed.wind.jammed", "A block is in the rotor's way");
        add("gui.computercraft.unleashed.wind.broken", "Blades broken. Use a turbine blade on it.");
        add("gui.computercraft.unleashed.hydro.flow", "Water flow %s, gate %s%%");
        add("gui.computercraft.unleashed.rtg.rods", "%s spent rods, %s%% decay heat left");
        add("gui.computercraft.unleashed.battery.mode", "Mode: %s");
        add("gui.computercraft.unleashed.fission.power", "Power %s%%, fuel at %s K");
        add("gui.computercraft.unleashed.fission.rods", "Control rods %s%% in, %s fuel rods");
        add("gui.computercraft.unleashed.fission.shell", "Water %s, graphite %s, shielded %s%%");
        add("gui.computercraft.unleashed.factory.running", "Working, %s made so far");
        add("gui.computercraft.unleashed.factory.idle", "Idle (last batch made %s). Start it from a computer.");
        add("gui.computercraft.unleashed.centrifuge.speed", "Rotor at %s RPM (set to %s)");
        add("gui.computercraft.unleashed.centrifuge.crashed", "Rotor crashed at %s RPM (set to %s). Repair it from a computer.");
        add("key.categories.computercraft", "ComputerCraft: Unleashed");
        add("key.computercraft.guide", "See how it works (hold over an item)");
        add("gui.computercraft.guide.title", "Guide");
        add("gui.computercraft.guide.hold", "Hold %s to see how it works");
        add("gui.computercraft.guide.heading", "HOW IT WORKS");
        add("gui.computercraft.guide.step", "Step %s of %s");
        add("gui.computercraft.guide.paused", "Paused. Press Space to play.");
        add("gui.computercraft.guide.back", "Back a step (A or Left)");
        add("gui.computercraft.guide.replay", "Start again (R)");
        add("gui.computercraft.guide.next", "Next step (D or Right)");
        add("gui.computercraft.guide.next_scene", "Next part (D or Right)");
        add("gui.computercraft.guide.close", "Close (Esc)");
        add("gui.computercraft.guide.index", "All guides");
        add("gui.computercraft.guide.index_hint", "Click a block to see how it works");
        add("gui.computercraft.guide.scenes", "%s parts");
        add("gui.computercraft.guide.program", "In a program:");
        add("gui.computercraft.home.app.guide", "Guide");
        add("gui.computercraft.home.app.guide.desc", "See how every block works, step by step");
        add("gui.computercraft.unleashed.jei.cost", "%s s at %s FE/t");
        add("gui.computercraft.unleashed.jei.chance", "%s%% chance");
        add("gui.computercraft.unleashed.jei.chance_short", "%s%%");
        add("jei.computercraft.info.electric_furnace", "Smelts anything a furnace smelts, twice as fast, using 32 FE a tick. A program starts it.");
        add("jei.computercraft.info.wind_turbine", "Stands on a tower of Wind Turbine Tower blocks: the taller the tower, the bigger the turbine and the more power it makes. A program releases its brake and sets the blade pitch. Every block the blades sweep must be clear.");
        add("jei.computercraft.info.wind_turbine_tower", "Stack these under a wind turbine. Each blade is 0.55 times the hub's height, as on real turbines, so 48 sections carry a rotor 54 blocks across. For a giant, build the tower 3 by 3 and it joins into one round tube.");
        add("jei.computercraft.info.tin", "Found in stone and deepslate from y -16 to 112, about as often as copper. Mine it with a stone pickaxe. Three copper ingots and one tin ingot make four bronze, the metal of the first machines.");
        add("jei.computercraft.info.lead", "Found from y -32 to 64. Mine it with a stone pickaxe. Lead plates go into advanced machine casings and shield reactors.");
        add("jei.computercraft.info.tungsten", "Found from y -48 to 32. Mine it with an iron pickaxe. Its electrodes run the arc furnace, its filaments light every bulb, and it armours reinforced machine casings.");
        add("jei.computercraft.info.lithium", "Found from y -16 to 80. Mine it with a stone pickaxe. Used in battery banks, superconducting cable and D-T fusion fuel.");
        add("jei.computercraft.info.uranium", "Rare and deep, from y -64 to 0. Mine it with an iron pickaxe. Enrich it in a centrifuge for fuel rods. It is radioactive.");
        add("advancements.computercraft.unleashed.bronze.title", "Bronze Age");
        add("advancements.computercraft.unleashed.bronze.description", "Make bronze from copper and tin");
        add("advancements.computercraft.unleashed.giant_wind.title", "Tall Tower");
        add("advancements.computercraft.unleashed.giant_wind.description", "Make power with a wind turbine on a tower 40 or more blocks tall");
        add("advancements.computercraft.unleashed.steel.title", "Forged in Fire");
        add("advancements.computercraft.unleashed.steel.description", "Make steel in an arc furnace");
        add("advancements.computercraft.unleashed.grid.title", "Plugged In");
        add("advancements.computercraft.unleashed.grid.description", "Place a grid interface");
        add("advancements.computercraft.unleashed.lamp.title", "Let There Be Light");
        add("advancements.computercraft.unleashed.lamp.description", "Light a lamp from a program");
        add("advancements.computercraft.unleashed.chandelier.title", "Ballroom");
        add("advancements.computercraft.unleashed.chandelier.description", "Light a chandelier");
        add("advancements.computercraft.unleashed.full_steam.title", "Full Steam Ahead");
        add("advancements.computercraft.unleashed.full_steam.description", "Run a steam turbine at 1800 RPM");
        add("advancements.computercraft.unleashed.wind.title", "Catch the Wind");
        add("advancements.computercraft.unleashed.wind.description", "Make power with a wind turbine");
        add("advancements.computercraft.unleashed.storm.title", "Weather the Storm");
        add("advancements.computercraft.unleashed.storm.description", "Keep a wind turbine running through a minute of thunderstorm, unharmed");
        add("advancements.computercraft.unleashed.uranium.title", "Yellowcake");
        add("advancements.computercraft.unleashed.uranium.description", "Mine raw uranium");
        add("advancements.computercraft.unleashed.enriched.title", "Enrichment");
        add("advancements.computercraft.unleashed.enriched.description", "Enrich uranium in a centrifuge");
        add("advancements.computercraft.unleashed.critical.title", "Critical Mass");
        add("advancements.computercraft.unleashed.critical.description", "Bring a fission reactor to critical");
        add("advancements.computercraft.unleashed.baseload.title", "Baseload");
        add("advancements.computercraft.unleashed.baseload.description", "Hold a fission reactor at 90% power for ten minutes");
        add("advancements.computercraft.unleashed.rtg.title", "Spent but Not Wasted");
        add("advancements.computercraft.unleashed.rtg.description", "Power an RTG with a depleted fuel rod");
        add("advancements.computercraft.unleashed.meltdown.title", "That Was Not Supposed to Happen");
        add("advancements.computercraft.unleashed.meltdown.description", "Melt down a fission reactor");
        add("block.computercraft.vault_core", "Vault Core");
        add("item.computercraft.vault_link", "Vault Link");
        add("item.computercraft.vault_link.unlinked", "Not tuned: use it on your Vault Core, then craft it onto a pocket computer");
        add("item.computercraft.vault_link.linked", "Tuned to the Vault Core at %s, %s, %s (%s)");
        add("upgrade.computercraft.vault_link.adjective", "Vault");
        add("gui.computercraft.unleashed.vault.storage", "%s containers, %s of %s slots used");
        add("gui.computercraft.unleashed.vault.kinds", "%s kinds of item");
        add("gui.computercraft.unleashed.vault.no_pickup", "Put a chest on top: what you take arrives there");
        add("gui.computercraft.unleashed.vault.dimensions", "Entangled crystal: reaches other dimensions");
        add("gui.computercraft.unleashed.vault.not_yours", "This Vault Core belongs to someone else");
        add("gui.computercraft.unleashed.vault.linked", "Vault Link tuned to this Vault Core");
        add("gui.computercraft.home.app.vault", "Vault");
        add("gui.computercraft.home.app.vault.desc", "Find anything in your storage and take it");
        add("jei.computercraft.info.vault_core", "Keeps a list of everything in the chests, barrels and shulker boxes within 16 blocks. The Vault app on a computer next to it finds any item and puts it in the chest on top. Moving an item costs 1 FE.");
        add("jei.computercraft.info.vault_link", "Use it on your Vault Core, then craft it onto a pocket computer: the Vault app on that pocket computer reaches your storage from anywhere and puts what you take in your inventory.");
        add("advancements.computercraft.unleashed.vault.title", "Never Lost Again");
        add("advancements.computercraft.unleashed.vault.description", "Take something from a Vault");
        add("advancements.computercraft.unleashed.vault_other_dimension.title", "Long Reach");
        add("advancements.computercraft.unleashed.vault_other_dimension.description", "Take something from your Vault while in another dimension");
        addConfigEntry(ConfigSpec.privateComputers, "Private computers");
        add("gui.computercraft.home.app.sharing", "Sharing");
        add("gui.computercraft.home.app.sharing.desc", "Choose who can use this computer, and who can watch it with a password");
        add("gui.computercraft.sharing.title", "Sharing");
        add("gui.computercraft.sharing.open", "Anyone can use this computer");
        add("gui.computercraft.sharing.password_hint", "New password");
        add("gui.computercraft.sharing.set", "Set");
        add("gui.computercraft.sharing.remove_password", "Remove password");
        add("gui.computercraft.sharing.no_password", "Set a password to let other players watch this computer: they see its screen and read its files, but change nothing.");
        add("gui.computercraft.sharing.has_password", "Password set. Players who know it: %s. A new password locks them out until they type it.");
        add("gui.computercraft.sharing.friends", "Friends");
        add("gui.computercraft.sharing.friends.none", "No friends yet. Friends can use this computer and edit its files, as you can.");
        add("gui.computercraft.sharing.friend.away", "%s (away)");
        add("gui.computercraft.sharing.friend.remove", "Remove");
        add("gui.computercraft.sharing.add", "Add a friend");
        add("gui.computercraft.sharing.add.title", "Add a friend");
        add("gui.computercraft.sharing.add.help", "Players in this world now, nearest first. Click one to let them use this computer and edit its files.");
        add("gui.computercraft.sharing.add.none", "Nobody else is in this world right now.");
        add("gui.computercraft.sharing.loading", "Loading...");
        add("gui.computercraft.sharing.friend.added", "%s can now use this computer and edit its files.");
        add("gui.computercraft.sharing.friend.gone", "That player has left the world.");
        add("gui.computercraft.sharing.friend.owner", "That player owns this computer.");
        add("gui.computercraft.sharing.friend.full", "A computer can have at most %s friends.");
        add("gui.computercraft.sharing.password.set", "Password set. Anyone who had the old one must type the new one.");
        add("gui.computercraft.sharing.password.removed", "Password removed. Nobody can watch with one now.");
        add("gui.computercraft.sharing.password.too_long", "A password can be at most %s characters.");
        add("gui.computercraft.sharing.password.title", "%s is private");
        add("gui.computercraft.sharing.password.explain", "Type its password to watch it. You will see its screen and can read its files, but cannot change anything.");
        add("gui.computercraft.sharing.password.label", "Password");
        add("gui.computercraft.sharing.password.watch", "Watch");
        add("gui.computercraft.sharing.password.wrong", "That password is wrong.");
        add("gui.computercraft.sharing.password.too_many", "Too many tries. Wait a minute, then try again.");
        add("gui.computercraft.sharing.private", "This computer is private. Ask its owner to add you as a friend.");
        add("gui.computercraft.sharing.watching", "You are watching: you can read this computer, but not change anything.");
        add("gui.computercraft.sharing.watching.title", "Watching");
        add("gui.computercraft.sharing.badge", "Watching: you can read, not type");
        add("gui.computercraft.sharing.closed", "You can no longer see this computer.");
        add("gui.computercraft.sharing.changed", "Your access to this computer changed. Open it again.");
        add("gui.computercraft.quill.status.read_only", "Read only: watching");
        add("gui.computercraft.quill.message.watching", "You are watching this computer: you can read its files, but not change them.");
        add("block.computercraft.quantum_teleporter", "Quantum Teleporter");
        add("block.computercraft.quantum_item_teleporter", "Quantum Item Teleporter");
        add("gui.computercraft.unleashed.teleporter.unlinked", "Not linked: put one crystal of an entangled pair in each teleporter");
        add("gui.computercraft.unleashed.teleporter.no_partner", "The teleporter with the other crystal is not loaded, or there is none");
        add("gui.computercraft.unleashed.teleporter.blocked", "The other teleporter is blocked: clear the two blocks above it");
        add("gui.computercraft.unleashed.teleporter.no_power", "Not enough power: this trip needs %s");
        add("gui.computercraft.unleashed.teleporter.partner", "Linked to the teleporter at %s, %s, %s (%s)");
        add("gui.computercraft.unleashed.teleporter.cost", "A trip costs %s a passenger");
        add("gui.computercraft.unleashed.teleporter.trips", "Trips: %s");
        add("gui.computercraft.unleashed.item_teleporter.cost", "Each item costs %s FE");
        add("gui.computercraft.unleashed.item_teleporter.counts", "Sent %s items, received %s");
        add("jei.computercraft.info.quantum_teleporter", "Put one crystal of an entangled pair in each of two Quantum Teleporters. Stand on one for two seconds and you arrive on the other, at any distance and in any dimension. Animals, mobs and dropped items go too. A trip costs 1,000 FE plus 1 FE a block, or 20,000 FE to another dimension. Sneak to stay put.");
        add("jei.computercraft.info.quantum_item_teleporter", "Put one crystal of an entangled pair in each of two Quantum Item Teleporters. Items fed into one (by a hopper, a pipe or by hand) arrive in the other and go into the container behind it. Both ways work at once. Each item costs 10 FE, or 100 FE to another dimension.");
        add("advancements.computercraft.unleashed.quantum_teleport.title", "Beam Me Across");
        add("advancements.computercraft.unleashed.quantum_teleport.description", "Travel by Quantum Teleporter");
        add("advancements.computercraft.unleashed.quantum_teleport_dimension.title", "No Portal Needed");
        add("advancements.computercraft.unleashed.quantum_teleport_dimension.description", "Travel to another dimension by Quantum Teleporter");
        add("advancements.computercraft.unleashed.quantum_items.title", "Spooky Delivery");
        add("advancements.computercraft.unleashed.quantum_items.description", "Send items through a Quantum Item Teleporter");
        add("block.computercraft.auto_sorter", "Auto Sorter");
        add("gui.computercraft.unleashed.sorter.mode.all", "Sorting everything: puts away what arrives on top, tidies each container, gathers each item in one place");
        add("gui.computercraft.unleashed.sorter.mode.input", "Only putting away what arrives in the container on top");
        add("gui.computercraft.unleashed.sorter.mode.tidy", "Only tidying each container");
        add("gui.computercraft.unleashed.sorter.mode.off", "Off: sneak and use it again to turn it on");
        add("gui.computercraft.unleashed.sorter.storage", "%s containers, %s of %s slots used");
        add("gui.computercraft.unleashed.sorter.no_storage", "No storage: put it against a chest, barrel or shulker box. It looks after every container joined to it.");
        add("gui.computercraft.unleashed.sorter.no_input", "Put a chest, a barrel or a placed backpack on top: what you drop in it is put away");
        add("gui.computercraft.unleashed.sorter.no_room", "No room for %s: add a container, or empty one");
        add("gui.computercraft.unleashed.sorter.moved", "Moved %s items");
        add("gui.computercraft.unleashed.sorter.category.tools", "Tools and weapons");
        add("gui.computercraft.unleashed.sorter.category.armor", "Armor");
        add("gui.computercraft.unleashed.sorter.category.magic", "Brewing and enchanting");
        add("gui.computercraft.unleashed.sorter.category.food", "Food");
        add("gui.computercraft.unleashed.sorter.category.farming", "Farming");
        add("gui.computercraft.unleashed.sorter.category.redstone", "Redstone");
        add("gui.computercraft.unleashed.sorter.category.ores", "Ores and raw metal");
        add("gui.computercraft.unleashed.sorter.category.metals", "Ingots, gems and dusts");
        add("gui.computercraft.unleashed.sorter.category.wood", "Wood");
        add("gui.computercraft.unleashed.sorter.category.stone", "Stone and earth");
        add("gui.computercraft.unleashed.sorter.category.mob_drops", "Mob drops");
        add("gui.computercraft.unleashed.sorter.category.blocks", "Building blocks");
        add("gui.computercraft.unleashed.sorter.category.other", "Other items");
        add("jei.computercraft.info.auto_sorter", "Put it against your chests, barrels or shulker boxes, Sophisticated Storage's included: it looks after every container joined to it. Whatever you drop in the container on top (a chest, a barrel, or a placed backpack) goes where it belongs: with the same item, or else with things of its kind. It also tidies each container and gathers each item in one place. Moving an item costs 1 FE. Sneak and use it to change what it does.");
        add("advancements.computercraft.unleashed.auto_sorter.title", "A Place for Everything");
        add("advancements.computercraft.unleashed.auto_sorter.description", "Let an Auto Sorter put your things away");
        add("gui.computercraft.home.app.handbook", "Handbook");
        add("gui.computercraft.home.app.handbook.desc", "Read the handbook: every machine, recipe and function, with a search");
        add("gui.computercraft.handbook.title", "Handbook");
        add("gui.computercraft.handbook.search", "Search the book");
        add("gui.computercraft.handbook.hint", "Left, Right: chapter    Ctrl+F: search    Esc: back");
        add("gui.computercraft.handbook.none", "Nothing found");
        add("gui.computercraft.handbook.found", "%s found");
        add("gui.computercraft.handbook.found_many", "The first %s found");
        add("gui.computercraft.handbook.missing", "The handbook could not be read.");
        add("gui.computercraft.handbook.figure", "Click to see this built in the guide");
        add("gui.computercraft.handbook.any_order", "any order");
        add("gui.computercraft.handbook.previous", "Previous chapter");
        add("gui.computercraft.handbook.next", "Next chapter");
        add("gui.computercraft.handbook.part", "PART %s  %s");
        add("gui.computercraft.handbook.tip", "TIP");
        add("gui.computercraft.handbook.warn", "WATCH OUT");
        add("gui.computercraft.handbook.tier", "TIER");
        add("gui.computercraft.handbook.casing", "CASING");
        add("gui.computercraft.handbook.power", "POWER");
        add("gui.computercraft.handbook.starts", "STARTS WITH");

        add("itemGroup.computercraft", "ComputerCraft: Unleashed");

        // Blocks and items
        add(ModRegistry.Items.COMPUTER_NORMAL.get(), "Computer");
        add(ModRegistry.Items.COMPUTER_ADVANCED.get(), "Advanced Computer");
        add(ModRegistry.Items.COMPUTER_COMMAND.get(), "Command Computer");

        add(ModRegistry.Items.DISK_DRIVE.get(), "Disk Drive");
        add(ModRegistry.Items.PRINTER.get(), "Printer");
        add(ModRegistry.Items.SPEAKER.get(), "Speaker");
        add(ModRegistry.Items.MONITOR_NORMAL.get(), "Monitor");
        add(ModRegistry.Items.MONITOR_ADVANCED.get(), "Advanced Monitor");
        add(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get(), "Wireless Modem");
        add(ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get(), "Ender Modem");
        add(ModRegistry.Items.WIRED_MODEM.get(), "Wired Modem");
        add(ModRegistry.Items.CABLE.get(), "Networking Cable");
        add(ModRegistry.Items.WIRED_MODEM_FULL.get(), "Wired Modem");
        add(ModRegistry.Items.REDSTONE_RELAY.get(), "Redstone Relay");

        add(ModRegistry.Items.FIBER_CABLE.get(), "Fiber Optic Cable");
        add(ModRegistry.Items.QUANTUM_RELAY.get(), "Quantum Relay");
        add(ModRegistry.Items.TURTLE_DOCK.get(), "Turtle Dock");
        add(ModRegistry.Items.HOLOPROJECTOR.get(), "Holoprojector");
        add(ModRegistry.Items.CODE_TABLET.get(), "Code Tablet");
        add(ModRegistry.Items.LOGIC_ANALYZER.get(), "Logic Analyzer");
        add("gui.computercraft.files", "Files");
        add("gui.computercraft.files.drop_hint", "Drop files here to import them into this folder.");
        add("gui.computercraft.files.empty", "This folder is empty.");
        add("gui.computercraft.files.export", "Export");
        add("gui.computercraft.files.exporting", "Exporting %s...");
        add("gui.computercraft.files.import", "Import...");
        add("gui.computercraft.files.importing", "Importing %s...");
        add("gui.computercraft.files.loading", "Loading...");
        add("gui.computercraft.files.open_folder", "Open folder");
        add("gui.computercraft.files.refresh", "Refresh");
        add("gui.computercraft.files.up", "Up");
        add("gui.computercraft.paste_to_file", "Paste to file");
        add("gui.computercraft.paste_to_file.cc_charset", "CC charset");
        add("gui.computercraft.paste_to_file.characters", "Characters");
        add("gui.computercraft.paste_to_file.empty", "The clipboard is empty.");
        add("gui.computercraft.paste_to_file.paste", "Paste");
        add("gui.computercraft.paste_to_file.path", "Save as");
        add("gui.computercraft.paste_to_file.summary", "%s lines, %s from the clipboard");
        add("gui.computercraft.paste_to_file.utf8", "Exact (UTF-8)");
        add("gui.computercraft.tooltip.files", "Files");
        add("gui.computercraft.tooltip.files.key", "Browse, import and export files");

        add("gui.computercraft.home", "Home screen");
        add("gui.computercraft.home.app.terminal", "Terminal");
        add("gui.computercraft.home.app.terminal.desc", "Type commands on this computer. You can also just start typing on the home screen.");
        add("gui.computercraft.home.app.files", "Files");
        add("gui.computercraft.home.app.files.desc", "Browse this computer's files, and copy files to and from your own computer.");
        add("gui.computercraft.home.app.edit", "Edit");
        add("gui.computercraft.home.app.edit.desc", "Edit a file in the terminal's own editor.");
        add("gui.computercraft.home.app.lua", "Lua");
        add("gui.computercraft.home.app.lua.desc", "Try out Lua code, one line at a time.");
        add("gui.computercraft.home.app.paint", "Paint");
        add("gui.computercraft.home.app.paint.desc", "Draw a picture and save it as a file.");
        add("gui.computercraft.home.app.worm", "Worm");
        add("gui.computercraft.home.app.worm.desc", "Play Worm, the snake game. Steer with the arrow keys.");
        add("gui.computercraft.home.app.adventure", "Adventure");
        add("gui.computercraft.home.app.adventure.desc", "Play a text adventure. Type what you want to do.");
        add("gui.computercraft.home.app.help", "Help");
        add("gui.computercraft.home.app.help.desc", "Read the built-in help.");
        add("gui.computercraft.home.app.paste", "Paste");
        add("gui.computercraft.home.app.paste.desc", "Save what you copied as a file on this computer.");
        add("gui.computercraft.home.app.settings", "Settings");
        add("gui.computercraft.home.app.settings.desc", "Name this computer, and choose what computers open to.");
        add("gui.computercraft.home.app.power", "Power");
        add("gui.computercraft.home.app.power.desc", "Turn this computer off or restart it.");
        add("gui.computercraft.home.app.program.desc", "Run %s. Right-click to edit it.");
        add("gui.computercraft.home.locked", "Only this computer's owner and their friends can use this.");
        add("gui.computercraft.home.turn_on", "Turn on");
        add("gui.computercraft.home.unnamed", "Computer %s");
        add("gui.computercraft.home.open", "Open");
        add("gui.computercraft.home.edit.title", "Edit a file");
        add("gui.computercraft.home.paint.title", "Draw a picture");
        add("gui.computercraft.home.file.hint", "File name");
        add("gui.computercraft.home.file.no_name", "Type a file name first.");
        add("gui.computercraft.home.file.bad_name", "File names cannot contain \".");
        add("gui.computercraft.home.settings.title", "Settings");
        add("gui.computercraft.home.settings.name_hint", "Name this computer");
        add("gui.computercraft.home.settings.save", "Save");
        add("gui.computercraft.home.settings.saved", "Saved");
        add("gui.computercraft.home.settings.not_owner", "Only the owner can rename it.");
        add("gui.computercraft.home.settings.start_on_home", "Start on the home screen");
        add("gui.computercraft.home.settings.id", "ID %s");
        add("gui.computercraft.home.power.title", "Power");
        add("gui.computercraft.home.power.is_on", "This computer is on.");
        add("gui.computercraft.home.power.is_off", "This computer is off.");
        add("gui.computercraft.home.power.shut_down", "Shut down");
        add("gui.computercraft.home.power.restart", "Restart");
        add("gui.computercraft.home.power.turn_on", "Turn on");
        add("gui.computercraft.tooltip.home", "Home screen");
        add("gui.computercraft.tooltip.home.key", "Your apps and programs");
        add("gui.computercraft.tooltip.terminal", "Terminal");
        add("gui.computercraft.tooltip.terminal.key", "Back to the command line");
        add("gui.computercraft.home.paste.exact", "Exact characters (UTF-8)");

        add("gui.computercraft.home.app.quill", "Quill");
        add("gui.computercraft.home.app.quill.desc", "Write code with files and tabs, colours, error checking and suggestions. F5 runs your program.");
        add("gui.computercraft.transfer.path_too_long", "That path is too long. Paths can be at most %s characters.");
        add("gui.computercraft.quill.title", "Quill");
        add("gui.computercraft.quill.loading", "Opening %s...");
        add("gui.computercraft.quill.zoom", "Zoom: %sx");
        add("gui.computercraft.quill.run", "Run");
        add("gui.computercraft.quill.stop", "Stop");
        add("gui.computercraft.quill.run.tooltip", "Save this file and run it in the terminal (F5)");
        add("gui.computercraft.quill.stop.tooltip", "Stop the running program (Shift+F5)");
        add("gui.computercraft.quill.close.tooltip", "Close Quill. Your open files stay open (Esc)");
        add("gui.computercraft.quill.welcome.title", "Quill");
        add("gui.computercraft.quill.welcome.hint", "Pick a file in the explorer to start editing.");
        add("gui.computercraft.quill.welcome.new", "New file");
        add("gui.computercraft.quill.welcome.save", "Save");
        add("gui.computercraft.quill.welcome.run", "Save and run in the terminal");
        add("gui.computercraft.quill.welcome.find", "Find and replace");
        add("gui.computercraft.quill.welcome.terminal", "Show the terminal");
        add("gui.computercraft.quill.welcome.close", "Close Quill");
        add("gui.computercraft.quill.find.hint", "Find");
        add("gui.computercraft.quill.find.none", "No results");
        add("gui.computercraft.quill.find.count", "%s found");
        add("gui.computercraft.quill.replace.hint", "Replace");
        add("gui.computercraft.quill.replace.one", "Replace");
        add("gui.computercraft.quill.replace.all", "All");
        add("gui.computercraft.quill.replace.done", "Replaced %s");
        add("gui.computercraft.quill.explorer", "Explorer");
        add("gui.computercraft.quill.explorer.new_file", "New file");
        add("gui.computercraft.quill.explorer.new_folder", "New folder");
        add("gui.computercraft.quill.explorer.refresh", "Refresh");
        add("gui.computercraft.quill.explorer.collapse", "Close all folders");
        add("gui.computercraft.quill.explorer.empty", "No files yet");
        add("gui.computercraft.quill.activity.explorer", "Explorer (Ctrl+B)");
        add("gui.computercraft.quill.activity.search", "Find (Ctrl+F)");
        add("gui.computercraft.quill.activity.terminal", "Terminal (Ctrl+`)");
        add("gui.computercraft.quill.activity.help", "Keyboard shortcuts (F1)");
        add("gui.computercraft.quill.tab.close", "Close (Ctrl+W)");
        add("gui.computercraft.quill.panel.terminal", "Terminal");
        add("gui.computercraft.quill.panel.hint", "The computer's screen. Click it to type.");
        add("gui.computercraft.quill.panel.close", "Hide the terminal (Ctrl+`)");
        add("gui.computercraft.quill.panel.off", "The computer is off");
        add("gui.computercraft.quill.menu.open", "Open");
        add("gui.computercraft.quill.menu.rename", "Rename");
        add("gui.computercraft.quill.menu.delete", "Delete");
        add("gui.computercraft.quill.menu.new_file", "New file");
        add("gui.computercraft.quill.menu.new_folder", "New folder");
        add("gui.computercraft.quill.menu.cut", "Cut");
        add("gui.computercraft.quill.menu.copy", "Copy");
        add("gui.computercraft.quill.menu.paste", "Paste");
        add("gui.computercraft.quill.menu.select_all", "Select all");
        add("gui.computercraft.quill.menu.comment", "Comment out");
        add("gui.computercraft.quill.menu.find", "Find");
        add("gui.computercraft.quill.dialog.ok", "OK");
        add("gui.computercraft.quill.dialog.new_file", "New file");
        add("gui.computercraft.quill.dialog.new_folder", "New folder");
        add("gui.computercraft.quill.dialog.rename", "Rename");
        add("gui.computercraft.quill.dialog.name_hint", "Name, for example mine.lua");
        add("gui.computercraft.quill.dialog.delete.title", "Delete %s?");
        add("gui.computercraft.quill.dialog.delete.message", "This cannot be undone.");
        add("gui.computercraft.quill.dialog.delete.folder", "Everything in this folder is deleted too. This cannot be undone.");
        add("gui.computercraft.quill.dialog.delete", "Delete");
        add("gui.computercraft.quill.dialog.save.title", "Save changes to %s?");
        add("gui.computercraft.quill.dialog.save.message", "Your changes are lost if you close it without saving.");
        add("gui.computercraft.quill.dialog.save", "Save");
        add("gui.computercraft.quill.dialog.dont_save", "Don't save");
        add("gui.computercraft.quill.dialog.goto", "Go to line");
        add("gui.computercraft.quill.dialog.goto.hint", "Line number, 1 to %s");
        add("gui.computercraft.quill.status.saved", "All saved");
        add("gui.computercraft.quill.status.unsaved", "%s unsaved");
        add("gui.computercraft.quill.status.no_problems", "No errors");
        add("gui.computercraft.quill.status.problem", "Error on line %s");
        add("gui.computercraft.quill.status.position", "Ln %s, Col %s");
        add("gui.computercraft.quill.status.spaces", "Spaces: %s");
        add("gui.computercraft.quill.status.tabs", "Tabs");
        add("gui.computercraft.quill.status.lua", "Lua");
        add("gui.computercraft.quill.status.text", "Plain text");
        add("gui.computercraft.quill.message.saved", "Saved %s");
        add("gui.computercraft.quill.message.save_failed", "Could not save %s. %s");
        add("gui.computercraft.quill.message.too_large", "%s is too big to open here. Use edit in the terminal.");
        add("gui.computercraft.quill.message.open_first", "Open a file to run it.");
        add("gui.computercraft.quill.message.running", "Running %s");
        add("gui.computercraft.quill.message.stopped", "Asked the program to stop");
        add("gui.computercraft.quill.message.exists", "%s already exists");
        add("gui.computercraft.quill.message.bad_name", "\"%s\" cannot be a file name.");
        add("gui.computercraft.quill.message.failed", "That did not work.");
        add("gui.computercraft.quill.message.no_room", "The window is too small to show the terminal here. Close Quill to see it.");
        add("gui.computercraft.quill.message.not_a_number", "\"%s\" is not a line number.");
        add("gui.computercraft.quill.help.title", "Keyboard shortcuts");
        add("gui.computercraft.quill.help.save", "Save");
        add("gui.computercraft.quill.help.save_all", "Save all");
        add("gui.computercraft.quill.help.run", "Run, or stop the running program");
        add("gui.computercraft.quill.help.new", "New file");
        add("gui.computercraft.quill.help.close", "Close the tab");
        add("gui.computercraft.quill.help.tabs", "Next tab");
        add("gui.computercraft.quill.help.find", "Find, or find and replace");
        add("gui.computercraft.quill.help.goto", "Go to a line");
        add("gui.computercraft.quill.help.next_word", "Select the word, then the next one like it");
        add("gui.computercraft.quill.help.comment", "Comment lines out or back in");
        add("gui.computercraft.quill.help.move", "Move lines up or down");
        add("gui.computercraft.quill.help.copy", "Copy lines up or down");
        add("gui.computercraft.quill.help.delete_line", "Delete lines");
        add("gui.computercraft.quill.help.suggest", "Show suggestions");
        add("gui.computercraft.quill.help.sidebar", "Show or hide the explorer");
        add("gui.computercraft.quill.help.terminal", "Show or hide the terminal");
        add("gui.computercraft.quill.help.zoom", "Bigger or smaller (Ctrl+0 resets)");
        add("gui.computercraft.quill.help.escape", "Close a box, then Quill");
        add("gui.computercraft.home.replace_question", "Replace it?");
        add("gui.computercraft.home.saving", "Saving...");
        add("gui.computercraft.home.files.skip", "Skip");
        add("gui.computercraft.home.files.busy", "Wait for the export in progress to finish.");
        add("gui.computercraft.home.files.help", "Double-click to open a folder or edit a file.");
        add("gui.computercraft.tooltip.paste_file", "Paste the clipboard into a file");
        add("gui.computercraft.tooltip.paste_file.key", "Ctrl+Shift+V");
        add("gui.computercraft.transfer.bad_path", "\"%s\" is not a valid file name.");
        add("gui.computercraft.transfer.busy", "The server is busy with other transfers. Try again in a moment.");
        add("gui.computercraft.transfer.cancelled", "Cancelled.");
        add("gui.computercraft.transfer.computer_off", "Turn the computer on to paste into it.");
        add("gui.computercraft.transfer.corrupted", "The data arrived damaged. Try again.");
        add("gui.computercraft.transfer.exists", "%s already exists.");
        add("gui.computercraft.transfer.exported", "Saved %s to the exports folder.");
        add("gui.computercraft.transfer.failed", "Transfer failed");
        add("gui.computercraft.transfer.is_directory", "%s is a folder.");
        add("gui.computercraft.transfer.pasted", "Pasted %s bytes.");
        add("gui.computercraft.transfer.progress.file", "Sending %s: %s%%");
        add("gui.computercraft.transfer.progress.paste", "Pasting %s: %s%%");
        add("gui.computercraft.transfer.read_only", "%s is read only.");
        add("gui.computercraft.transfer.replace", "Replace");
        add("gui.computercraft.transfer.replace_title", "Replace file?");
        add("gui.computercraft.transfer.timed_out", "The transfer stopped responding.");
        add("gui.computercraft.transfer.too_large", "Too large to send (limit: %s bytes).");
        add("gui.computercraft.transfer.unsupported", "This screen does not accept transfers.");
        add("gui.computercraft.transfer.written", "Wrote %s bytes to %s.");
        add("gui.computercraft.turtle_dock.docked", "Docked turtles: %s");
        add("gui.computercraft.turtle_dock.equip_left", "Equip L");
        add("gui.computercraft.turtle_dock.equip_right", "Equip R");
        add("gui.computercraft.turtle_dock.fuel", "Fuel");
        add("gui.computercraft.turtle_dock.image", "Disk");
        add("gui.computercraft.turtle_dock.install", "Install");
        add("gui.computercraft.turtle_dock.reboot", "Reboot");
        add("gui.computercraft.turtle_dock.status.0", "Ready");
        add("gui.computercraft.turtle_dock.status.1", "Installing...");
        add("gui.computercraft.turtle_dock.status.2", "Disk installed, turtles rebooted");
        add("gui.computercraft.turtle_dock.status.3", "Install failed");
        add("gui.computercraft.turtle_dock.status.4", "Insert a floppy disk with files");
        add("gui.computercraft.turtle_dock.status.5", "No turtle next to the dock");
        add("gui.computercraft.turtle_dock.status.6", "Turtles rebooted");
        add("gui.computercraft.turtle_dock.status.7", "Tool swapped on the top turtle");
        add("gui.computercraft.turtle_dock.status.8", "That item is not a turtle upgrade");
        add("gui.computercraft.turtle_dock.status.9", "You do not own these turtles");
        add("gui.computercraft.ownership.not_owner", "Only this computer's owner and their friends can do that");
        add("gui.computercraft.ownership.operators_only", "Only server operators can do that");
        add("gui.computercraft.turtle_dock.tool", "Tool");
        add("item.computercraft.code_tablet.how_to_link", "Sneak and use on a computer or turtle to link this tablet");
        add("item.computercraft.code_tablet.linked", "Linked to %s");
        add("item.computercraft.code_tablet.no_access", "You can't use this computer");
        add("item.computercraft.code_tablet.not_found", "%s is not loaded");
        add("item.computercraft.code_tablet.out_of_range", "Too far away (range: %s blocks)");
        add("item.computercraft.code_tablet.title", "Remote: %s");
        add("item.computercraft.code_tablet.tooltip.linked", "Linked to %s. Use to open its screen.");
        add("item.computercraft.logic_analyzer.hud", "Packet monitor");
        add("item.computercraft.logic_analyzer.hud.dropped", "%s packets not shown (too many at once)");
        add("item.computercraft.logic_analyzer.hud.waiting", "Waiting for packets...");
        add("item.computercraft.logic_analyzer.network", "Wired network: %s nodes, %s peripherals");
        add("item.computercraft.logic_analyzer.no_methods", "no methods");
        add("item.computercraft.logic_analyzer.no_network", "Sneak and use on a cable, wired modem or wireless modem to watch its packets");
        add("item.computercraft.logic_analyzer.nothing", "Nothing to analyze here");
        add("item.computercraft.logic_analyzer.peripheral", "Peripheral: %s");
        add("item.computercraft.logic_analyzer.stopped", "Packet monitor stopped");
        add("item.computercraft.logic_analyzer.tooltip", "Use on a block to list its peripheral and network. Sneak and use on a cable or modem to watch packets.");
        add("item.computercraft.logic_analyzer.traffic", "Traffic: %s packets/s, %s in total");
        add("item.computercraft.logic_analyzer.watching_wired", "Watching packets on this wired network");
        add("item.computercraft.logic_analyzer.watching_wireless", "Watching wireless packets near this modem");
        add("resourcepack.computercraft.nextgen", "ComputerCraft: Unleashed look");
        addConfigEntry(ConfigSpec.clipboardAccess, "Clipboard access");
        addConfigEntry(ConfigSpec.fileAccess, "File access");
        addConfigEntry(ConfigSpec.codeTabletRange, "Code tablet range");

        add(ModRegistry.Items.TURTLE_NORMAL.get(), "Turtle");
        add(ModRegistry.Blocks.TURTLE_NORMAL.get().getDescriptionId() + ".upgraded", "%s Turtle");
        add(ModRegistry.Blocks.TURTLE_NORMAL.get().getDescriptionId() + ".upgraded_twice", "%s %s Turtle");

        add(ModRegistry.Items.TURTLE_ADVANCED.get(), "Advanced Turtle");
        add(ModRegistry.Blocks.TURTLE_ADVANCED.get().getDescriptionId() + ".upgraded", "Advanced %s Turtle");
        add(ModRegistry.Blocks.TURTLE_ADVANCED.get().getDescriptionId() + ".upgraded_twice", "Advanced %s %s Turtle");

        add(ModRegistry.Items.DISK.get(), "Floppy Disk");
        add(ModRegistry.Items.TREASURE_DISK.get(), "Floppy Disk");
        add(ModRegistry.Items.PRINTED_PAGE.get(), "Printed Page");
        add(ModRegistry.Items.PRINTED_PAGES.get(), "Printed Pages");
        add(ModRegistry.Items.PRINTED_BOOK.get(), "Printed Book");

        add(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), "Pocket Computer");
        add(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get().getDescriptionId() + ".upgraded", "%s Pocket Computer");
        add(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(), "Advanced Pocket Computer");
        add(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get().getDescriptionId() + ".upgraded", "Advanced %s Pocket Computer");

        // Tags (for EMI)
        add(ComputerCraftTags.Items.COMPUTER, "Computers");
        add(ComputerCraftTags.Items.TURTLE, "Turtles");
        add(ComputerCraftTags.Items.WIRED_MODEM, "Wired modems");
        add(ComputerCraftTags.Items.MONITOR, "Monitors");
        add(ComputerCraftTags.Items.DISKS, "Disks");
        add(ComputerCraftTags.Items.POCKET_COMPUTERS, "Pocket Computers");

        // Turtle/pocket upgrades
        add("upgrade.minecraft.diamond_sword.adjective", "Melee");
        add("upgrade.minecraft.diamond_shovel.adjective", "Digging");
        add("upgrade.minecraft.diamond_pickaxe.adjective", "Mining");
        add("upgrade.minecraft.diamond_axe.adjective", "Felling");
        add("upgrade.minecraft.diamond_hoe.adjective", "Farming");
        add("upgrade.minecraft.crafting_table.adjective", "Crafty");
        add("upgrade.computercraft.wireless_modem_normal.adjective", "Wireless");
        add("upgrade.computercraft.wireless_modem_advanced.adjective", "Ender");
        add("upgrade.computercraft.speaker.adjective", "Noisy");
        add(TurtleStorage.ADJECTIVE, "Storage");

        add(TurtleStorage.DATA_PACK_TRANSLATION, "Turtle storage upgrades");

        add(CableBlockEntity.PERIPHERAL_CONNECTED, "Peripheral \"%s\" connected to network");
        add(CableBlockEntity.PERIPHERAL_DISCONNECTED, "Peripheral \"%s\" disconnected from network");

        // Commands
        add("commands.computercraft.synopsis", "Various commands for controlling computers.");
        add("commands.computercraft.desc", "The /computercraft command provides various debugging and administrator tools for controlling and interacting with computers.");
        add("commands.computercraft.help.synopsis", "Provide help for a specific command");
        add("commands.computercraft.help.desc", "Displays this help message");
        add("commands.computercraft.help.no_children", "%s has no sub-commands");
        add("commands.computercraft.help.no_command", "No such command '%s'");
        add("commands.computercraft.dump.synopsis", "Display the status of computers.");
        add("commands.computercraft.dump.desc", "Display the status of all computers or specific information about one computer. You can specify the computer's instance id (e.g. 123), computer id (e.g #123) or label (e.g. \"@My Computer\").");
        add("commands.computercraft.dump.action", "View more info about this computer");
        add("commands.computercraft.dump.open_path", "View this computer's files");
        add("commands.computercraft.shutdown.synopsis", "Shutdown computers remotely.");
        add("commands.computercraft.shutdown.desc", "Shutdown the listed computers or all if none are specified. You can specify the computer's instance id (e.g. 123), computer id (e.g #123) or label (e.g. \"@My Computer\").");
        add("commands.computercraft.shutdown.done", "Shutdown %s/%s computers");
        add("commands.computercraft.turn_on.synopsis", "Turn computers on remotely.");
        add("commands.computercraft.turn_on.desc", "Turn on the listed computers. You can specify the computer's instance id (e.g. 123), computer id (e.g #123) or label (e.g. \"@My Computer\").");
        add("commands.computercraft.turn_on.done", "Turned on %s/%s computers");
        add("commands.computercraft.tp.synopsis", "Teleport to a specific computer.");
        add("commands.computercraft.tp.desc", "Teleport to the location of a computer. You can either specify the computer's instance id (e.g. 123) or computer id (e.g #123).");
        add("commands.computercraft.tp.action", "Teleport to this computer");
        add("commands.computercraft.view.synopsis", "View the terminal of a computer.");
        add("commands.computercraft.view.desc", "Open the terminal of a computer, allowing remote control of a computer. This does not provide access to turtle's inventories. You can either specify the computer's instance id (e.g. 123) or computer id (e.g #123).");
        add("commands.computercraft.view.action", "View this computer");
        add("commands.computercraft.view.not_player", "Cannot open terminal for non-player");
        add("commands.computercraft.track.synopsis", "Track execution times for computers.");
        add("commands.computercraft.track.desc", "Track how long computers execute for, as well as how many events they handle. This presents information in a similar way to /forge track and can be useful for diagnosing lag.");
        add("commands.computercraft.track.start.synopsis", "Start tracking all computers");
        add("commands.computercraft.track.start.desc", "Start tracking all computers' execution times and event counts. This will discard the results of previous runs.");
        add("commands.computercraft.track.start.stop", "Run %s to stop tracking and view the results");
        add("commands.computercraft.track.stop.synopsis", "Stop tracking all computers");
        add("commands.computercraft.track.stop.desc", "Stop tracking all computers' events and execution times");
        add("commands.computercraft.track.stop.action", "Click to stop tracking");
        add("commands.computercraft.track.stop.not_enabled", "Not currently tracking computers");
        add("commands.computercraft.track.dump.synopsis", "Dump the latest track results");
        add("commands.computercraft.track.dump.desc", "Dump the latest results of computer tracking.");
        add("commands.computercraft.track.dump.no_timings", "No timings available");
        add("commands.computercraft.track.dump.computer", "Computer");
        add("commands.computercraft.queue.synopsis", "Send a computer_command event to a command computer");
        add("commands.computercraft.queue.desc", "Send a computer_command event to a command computer, passing through the additional arguments. This is mostly designed for map makers, acting as a more computer-friendly version of /trigger. Any player can run the command, which would most likely be done through a text component's click event.");

        add("commands.computercraft.generic.yes", "Y");
        add("commands.computercraft.generic.no", "N");
        add("commands.computercraft.generic.exception", "Unhandled exception (%s)");
        add("commands.computercraft.generic.additional_rows", "%d additional rows…");

        // Argument types
        add("argument.computercraft.computer.instance", "Unique instance ID");
        add("argument.computercraft.computer.id", "Computer ID");
        add("argument.computercraft.computer.label", "Computer label");
        add("argument.computercraft.computer.distance", "Distance to entity");
        add("argument.computercraft.computer.family", "Computer family");

        // Exceptions
        add("argument.computercraft.computer.no_matching", "No computers matching '%s'");
        add("argument.computercraft.computer.many_matching", "Multiple computers matching '%s' (instances %s)");
        add("argument.computercraft.tracking_field.no_field", "Unknown field '%s'");
        add("argument.computercraft.argument_expected", "Argument expected");
        add("argument.computercraft.unknown_computer_family", "Unknown computer family '%s'");

        // Metrics
        add(Metrics.COMPUTER_TASKS, "Tasks");
        add(Metrics.SERVER_TASKS, "Server tasks");
        add(Metrics.PERIPHERAL_OPS, "Peripheral calls");
        add(Metrics.FS_OPS, "Filesystem operations");
        add(Metrics.HTTP_REQUESTS, "HTTP requests");
        add(Metrics.HTTP_UPLOAD, "HTTP upload");
        add(Metrics.HTTP_DOWNLOAD, "HTTP download");
        add(Metrics.WEBSOCKET_INCOMING, "Websocket incoming");
        add(Metrics.WEBSOCKET_OUTGOING, "Websocket outgoing");
        add(Metrics.TURTLE_OPS, "Turtle operations");

        add(AggregatedMetric.TRANSLATION_PREFIX + Aggregate.MAX.id(), "%s (max)");
        add(AggregatedMetric.TRANSLATION_PREFIX + Aggregate.AVG.id(), "%s (avg)");
        add(AggregatedMetric.TRANSLATION_PREFIX + Aggregate.COUNT.id(), "%s (count)");

        // Additional UI elements
        add("gui.computercraft.terminal", "Computer terminal");
        add("gui.computercraft.tooltip.computer_id", "Computer ID: %s");
        add("gui.computercraft.tooltip.disk_id", "Disk ID: %s");
        add(ComputerSidebar.TURN_ON, "Turn this computer on");
        add(ComputerSidebar.SHUT_DOWN_MSG, "Turn this computer off");
        add(ComputerSidebar.SHUT_DOWN_KEY, "Hold Ctrl+S");
        add(ComputerSidebar.TERMINATE_MSG, "Stop the currently running code");
        add(ComputerSidebar.TERMINATE_KEY, "Hold Ctrl+T");
        add(UploadResult.FAILED_TITLE, "Upload Failed");
        add(UploadResult.COMPUTER_OFF_MSG, "You must turn the computer on before uploading files.");
        add(UploadResult.TOO_MUCH_MSG, "Your files are too large to be uploaded.");
        add(AbstractComputerScreen.NAME_TOO_LONG, "File names are too long to be uploaded.");
        add(AbstractComputerScreen.TOO_MANY_FILES, "Cannot upload this many files.");
        add(AbstractComputerScreen.CANNOT_COMPUTE_CHECKSUM, "Uploading files failed (%s)");
        add(AbstractComputerScreen.UPLOAD_CORRUPTED, "Files corrupted when uploading. Please try again.");
        add(AbstractComputerScreen.NO_RESPONSE_TITLE, "Transferring Files");
        add(AbstractComputerScreen.NO_RESPONSE_MSG, "Your computer has not used your transferred files. You may need to run the %s program and try again.");
        add(NoTermComputerScreen.HELP, "Pocket computer open. Press ESC to close.");

        // Config options
        addConfigEntry(ConfigSpec.computerSpaceLimit, "Computer space limit (bytes)");
        addConfigEntry(ConfigSpec.floppySpaceLimit, "Floppy Disk space limit (bytes)");
        addConfigEntry(ConfigSpec.uploadMaxSize, "File upload size limit (bytes)");
        addConfigEntry(ConfigSpec.maximumFilesOpen, "Maximum files open per computer");
        addConfigEntry(ConfigSpec.defaultComputerSettings, "Default Computer settings");
        addConfigEntry(ConfigSpec.logComputerErrors, "Log computer errors");
        addConfigEntry(ConfigSpec.commandRequireCreative, "Command computers require creative");
        addConfigEntry(ConfigSpec.disabledGenericMethods, "Disabled generic methods");

        addConfigGroup(ConfigSpec.serverSpec, "execution", "Execution");
        addConfigEntry(ConfigSpec.computerThreads, "Computer threads");
        addConfigEntry(ConfigSpec.maxMainGlobalTime, "Server tick global time limit");
        addConfigEntry(ConfigSpec.maxMainComputerTime, "Server tick computer time limit");

        addConfigGroup(ConfigSpec.serverSpec, "http", "HTTP");
        addConfigEntry(ConfigSpec.httpEnabled, "Enable the HTTP API");
        addConfigEntry(ConfigSpec.httpWebsocketEnabled, "Enable websockets");
        addConfigEntry(ConfigSpec.httpRules, "Allow/deny rules");
        addConfigEntry(ConfigSpec.httpMaxRequests, "Maximum concurrent requests");
        addConfigEntry(ConfigSpec.httpMaxWebsockets, "Maximum concurrent websockets");
        addConfigGroup(ConfigSpec.serverSpec, "http.bandwidth", "Bandwidth");
        addConfigEntry(ConfigSpec.httpDownloadBandwidth, "Global download limit");
        addConfigEntry(ConfigSpec.httpUploadBandwidth, "Global upload limit");

        addConfigGroup(ConfigSpec.serverSpec, "http.proxy", "Proxy");
        addConfigEntry(ConfigSpec.httpProxyHost, "Host name");
        addConfigEntry(ConfigSpec.httpProxyPort, "Port");
        addConfigEntry(ConfigSpec.httpProxyType, "Proxy type");

        addConfigGroup(ConfigSpec.serverSpec, "peripheral", "Peripherals");
        addConfigEntry(ConfigSpec.commandBlockEnabled, "Enable command block peripheral");
        addConfigEntry(ConfigSpec.modemRange, "Modem range (default)");
        addConfigEntry(ConfigSpec.modemHighAltitudeRange, "Modem range (high-altitude)");
        addConfigEntry(ConfigSpec.modemRangeDuringStorm, "Modem range (bad weather)");
        addConfigEntry(ConfigSpec.modemHighAltitudeRangeDuringStorm, "Modem range (high-altitude, bad weather)");
        addConfigEntry(ConfigSpec.maxNotesPerTick, "Maximum notes that a computer can play at once");
        addConfigEntry(ConfigSpec.monitorBandwidth, "Monitor bandwidth");

        addConfigGroup(ConfigSpec.serverSpec, "turtle", "Turtles");
        addConfigEntry(ConfigSpec.turtlesNeedFuel, "Enable fuel");
        addConfigEntry(ConfigSpec.turtleFuelLimit, "Turtle fuel limit");
        addConfigEntry(ConfigSpec.advancedTurtleFuelLimit, "Advanced Turtle fuel limit");
        addConfigEntry(ConfigSpec.turtlesCanPush, "Turtles can push entities");

        addConfigGroup(ConfigSpec.serverSpec, "term_sizes", "Terminal sizes");
        addConfigGroup(ConfigSpec.serverSpec, "term_sizes.computer", "Computer");
        addConfigEntry(ConfigSpec.computerTermWidth, "Terminal width");
        addConfigEntry(ConfigSpec.computerTermHeight, "Terminal height");
        addConfigGroup(ConfigSpec.serverSpec, "term_sizes.pocket_computer", "Pocket Computer");
        addConfigEntry(ConfigSpec.pocketTermWidth, "Terminal width");
        addConfigEntry(ConfigSpec.pocketTermHeight, "Terminal height");
        addConfigGroup(ConfigSpec.serverSpec, "term_sizes.monitor", "Monitor");
        addConfigEntry(ConfigSpec.monitorWidth, "Max monitor width");
        addConfigEntry(ConfigSpec.monitorHeight, "Max monitor height");

        addConfigEntry(ConfigSpec.monitorRenderer, "Monitor renderer");
        addConfigEntry(ConfigSpec.monitorDistance, "Monitor distance");
        addConfigEntry(ConfigSpec.uploadNagDelay, "Upload nag delay");
        addConfigEntry(ConfigSpec.clipboardFromComputers, "Clipboard from computers");
    }

    private Stream<String> getExpectedKeys() {
        return Stream.of(
            RegistryWrappers.BLOCKS.stream()
                .filter(x -> RegistryWrappers.BLOCKS.getKey(x).getNamespace().equals(ComputerCraftAPI.MOD_ID))
                .map(Block::getDescriptionId)
                // Exclude blocks that just reuse vanilla translations, such as the lectern.
                .filter(x -> !x.startsWith("block.minecraft.")),
            RegistryWrappers.ITEMS.stream()
                .filter(x -> RegistryWrappers.ITEMS.getKey(x).getNamespace().equals(ComputerCraftAPI.MOD_ID))
                .map(Item::getDescriptionId),
            turtleUpgrades.getGeneratedUpgrades().stream().map(UpgradeBase::getUnlocalisedAdjective),
            pocketUpgrades.getGeneratedUpgrades().stream().map(UpgradeBase::getUnlocalisedAdjective),
            Metric.metrics().values().stream().map(x -> AggregatedMetric.TRANSLATION_PREFIX + x.name() + ".name"),
            ConfigSpec.serverSpec.entries().map(ConfigFile.Entry::translationKey),
            ConfigSpec.clientSpec.entries().map(ConfigFile.Entry::translationKey),
            ComputerSelector.options().values().stream().map(ComputerSelector.Option::translationKey)
        ).flatMap(x -> x);
    }

    private void add(String id, String text) {
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(text, "text cannot be null");

        if (translations.containsKey(id)) throw new IllegalArgumentException("Duplicate translation " + id);
        translations.put(id, text);
    }

    private void add(Component component, String text) {
        Objects.requireNonNull(component, "component cannot be null");
        Objects.requireNonNull(text, "text cannot be null");

        if (!component.getSiblings().isEmpty()) throw new IllegalArgumentException("Component cannot have siblings");
        if (!(component.getContents() instanceof TranslatableContents translatable)) {
            throw new IllegalArgumentException("Component must be translatable");
        }

        add(translatable.getKey(), text);
    }

    private void add(Item item, String text) {
        add(item.getDescriptionId(), text);
    }

    private void add(Metric metric, String text) {
        add(AggregatedMetric.TRANSLATION_PREFIX + metric.name() + ".name", text);
    }

    private void add(TagKey<Item> tag, String text) {
        add("tag.item." + tag.location().getNamespace() + "." + tag.location().getPath(), text);
    }

    private void addConfigGroup(ConfigFile spec, String path, String text) {
        var entry = spec.getEntry(path);
        if (!(entry instanceof ConfigFile.Group)) throw new IllegalArgumentException("Cannot find group " + path);
        addConfigEntry(entry, text);
    }

    private void addConfigEntry(ConfigFile.Entry value, String text) {
        add(value.translationKey(), text);
        add(value.translationKey() + ".tooltip", value.comment());
    }
}
