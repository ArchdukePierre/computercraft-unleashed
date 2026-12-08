// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide.scenes;

import dan200.computercraft.client.guide.GuideScene;
import dan200.computercraft.shared.unleashed.PowerRegistry;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dan200.computercraft.client.guide.GuideScene.at;
import static dan200.computercraft.client.guide.scenes.GuideContent.facing;

final class MaterialScenes {
    static final List<Supplier<? extends ItemLike>> ITEMS = List.of(
        MaterialRegistry.Items.TIN_ORE,
        MaterialRegistry.Items.DEEPSLATE_TIN_ORE,
        MaterialRegistry.Items.RAW_TIN,
        MaterialRegistry.Items.LEAD_ORE,
        MaterialRegistry.Items.DEEPSLATE_LEAD_ORE,
        MaterialRegistry.Items.RAW_LEAD,
        MaterialRegistry.Items.TUNGSTEN_ORE,
        MaterialRegistry.Items.DEEPSLATE_TUNGSTEN_ORE,
        MaterialRegistry.Items.RAW_TUNGSTEN,
        MaterialRegistry.Items.LITHIUM_ORE,
        MaterialRegistry.Items.DEEPSLATE_LITHIUM_ORE,
        MaterialRegistry.Items.RAW_LITHIUM,
        MaterialRegistry.Items.URANIUM_ORE,
        MaterialRegistry.Items.DEEPSLATE_URANIUM_ORE,
        MaterialRegistry.Items.RAW_URANIUM,
        MaterialRegistry.Items.BRONZE_INGOT,
        MaterialRegistry.Items.STEEL_INGOT,
        MaterialRegistry.Items.BASIC_CASING,
        MaterialRegistry.Items.ADVANCED_CASING,
        MaterialRegistry.Items.REINFORCED_CASING,
        MaterialRegistry.Items.RAW_TIN_BLOCK,
        MaterialRegistry.Items.RAW_LEAD_BLOCK,
        MaterialRegistry.Items.RAW_TUNGSTEN_BLOCK,
        MaterialRegistry.Items.RAW_LITHIUM_BLOCK,
        MaterialRegistry.Items.RAW_URANIUM_BLOCK,
        MaterialRegistry.Items.TIN_BLOCK,
        MaterialRegistry.Items.BRONZE_BLOCK,
        MaterialRegistry.Items.LEAD_BLOCK,
        MaterialRegistry.Items.TUNGSTEN_BLOCK,
        MaterialRegistry.Items.LITHIUM_BLOCK,
        MaterialRegistry.Items.URANIUM_BLOCK,
        MaterialRegistry.Items.STEEL_BLOCK,
        MaterialRegistry.Items.GRAPHITE_BLOCK
    );

    private MaterialScenes() {
    }

    static void register(Consumer<GuideScene> out) {
        out.accept(ores());
        out.accept(tiers());
        out.accept(blocks());
    }

    private record Ore(String name, int column, List<Integer> rows, Block stone, Block deepslate, ItemLike raw, String text) {
    }

    private static boolean deep(int row) {
        return row <= 3;
    }

    private static GuideScene ores() {
        var ores = List.of(
            new Ore("Tin", 1, List.of(3, 5, 7, 9), MaterialRegistry.Blocks.TIN_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_TIN_ORE.get(),
                MaterialRegistry.Items.RAW_TIN.get(),
                "Tin: y -16 to 112, about as common as copper. Mine it with a stone pickaxe. Three copper and one tin make four bronze."),
            new Ore("Lead", 2, List.of(2, 4, 6), MaterialRegistry.Blocks.LEAD_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_LEAD_ORE.get(),
                MaterialRegistry.Items.RAW_LEAD.get(),
                "Lead: y -32 to 64, with a stone pickaxe. Lead plates go into advanced casings and shield reactors."),
            new Ore("Tungsten", 3, List.of(1, 3, 5), MaterialRegistry.Blocks.TUNGSTEN_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_TUNGSTEN_ORE.get(),
                MaterialRegistry.Items.RAW_TUNGSTEN.get(),
                "Tungsten: y -48 to 32, and it needs an iron pickaxe. Filaments for bulbs, electrodes for the arc furnace, armour for reinforced casings."),
            new Ore("Lithium", 4, List.of(3, 5, 7), MaterialRegistry.Blocks.LITHIUM_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_LITHIUM_ORE.get(),
                MaterialRegistry.Items.RAW_LITHIUM.get(),
                "Lithium: y -16 to 80, with a stone pickaxe. Battery banks, superconducting cable and D-T fusion fuel."),
            new Ore("Uranium", 5, List.of(1, 2, 4), MaterialRegistry.Blocks.URANIUM_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_URANIUM_ORE.get(),
                MaterialRegistry.Items.RAW_URANIUM.get(),
                "Uranium: rare and deep, y -64 to 0, with an iron pickaxe. Its specks glow. Enrich it in a centrifuge for fuel rods. It is radioactive but safe to carry: only reactors and corium cause radiation sickness.")
        );

        var b = GuideScene.create("materials/ores", "The five ores",
            MaterialRegistry.Blocks.TIN_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_TIN_ORE.get(), MaterialRegistry.Items.RAW_TIN.get(),
            MaterialRegistry.Blocks.LEAD_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_LEAD_ORE.get(), MaterialRegistry.Items.RAW_LEAD.get(),
            MaterialRegistry.Blocks.TUNGSTEN_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_TUNGSTEN_ORE.get(), MaterialRegistry.Items.RAW_TUNGSTEN.get(),
            MaterialRegistry.Blocks.LITHIUM_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_LITHIUM_ORE.get(), MaterialRegistry.Items.RAW_LITHIUM.get(),
            MaterialRegistry.Blocks.URANIUM_ORE.get(), MaterialRegistry.Blocks.DEEPSLATE_URANIUM_ORE.get(), MaterialRegistry.Items.RAW_URANIUM.get())
            .floor(7, 3, Blocks.GRASS_BLOCK.defaultBlockState())
            .view(-20, 12);

        b.step("A cut through the ground");
        var deepslate = new ArrayList<BlockPos>();
        var stone = new ArrayList<BlockPos>();
        for (var row = 1; row <= 9; row++) {
            for (var x = 0; x <= 6; x++) {
                if (isOre(ores, x, row)) continue;
                (deep(row) ? deepslate : stone).add(at(x, row, 1));
            }
        }
        b.placeTogether(Blocks.DEEPSLATE.defaultBlockState(), deepslate);
        b.placeTogether(Blocks.STONE.defaultBlockState(), stone);
        for (var ore : ores) {
            var deepOres = new ArrayList<BlockPos>();
            var stoneOres = new ArrayList<BlockPos>();
            for (var row : ore.rows()) (deep(row) ? deepOres : stoneOres).add(at(ore.column(), row, 1));
            if (!deepOres.isEmpty()) b.placeTogether(ore.deepslate().defaultBlockState(), deepOres);
            if (!stoneOres.isEmpty()) b.placeTogether(ore.stone().defaultBlockState(), stoneOres);
        }
        b.label("y 112", -0.6, 9.5, 1.5);
        b.label("y 0", -0.6, 3.9, 1.5);
        b.label("y -64", -0.6, 1.0, 1.5);
        b.text("Five new ores are found in the overworld, in stone above y 0 and in deepslate below it. Each drops its raw metal; silk touch keeps the ore.", 3.5, 5.5, 1.5);
        b.wait(100);

        for (var ore : ores) {
            b.step(ore.name());
            b.highlight(at(ore.column(), 1, 1), at(ore.column(), 9, 1), GuideScene.FOCUS);
            b.label(ore.name(), ore.column() + 0.5, 10.0, 1.5);
            b.use(ore.raw(), "Raw " + ore.name().toLowerCase(Locale.ROOT), ore.column() + 0.5, ore.rows().get(ore.rows().size() - 1) + 0.5, 1.0);
            b.text(ore.text(), ore.column() + 0.5, ore.rows().get(0) + 0.5, 1.5);
            b.wait(90);
        }

        b.step("Crush for double");
        b.text("Raw metal smelts into one ingot. A crusher turns ore into two dusts, and each dust smelts into an ingot: twice the metal from the same ore.");
        b.text("Nine ingots make a block and nine nuggets make an ingot.");
        b.wait(100);
        return b.build();
    }

    private static boolean isOre(List<Ore> ores, int x, int row) {
        for (var ore : ores) {
            if (ore.column() != x) continue;
            for (var r : ore.rows()) {
                if (r == row) return true;
            }
        }
        return false;
    }

    private static GuideScene tiers() {
        var b = GuideScene.create("materials/tiers", "Four tiers of machines",
            MaterialRegistry.Items.BASIC_CASING.get(), MaterialRegistry.Items.ADVANCED_CASING.get(), MaterialRegistry.Items.REINFORCED_CASING.get(),
            MaterialRegistry.Items.BRONZE_INGOT.get(), MaterialRegistry.Items.STEEL_INGOT.get())
            .floor(3, 5);

        b.step("Tier 1: bronze and steam");
        b.place(facing(PowerRegistry.Blocks.BOILER.get(), Direction.SOUTH), at(1, 1, 2));
        b.place(facing(PowerRegistry.Blocks.STEAM_TURBINE.get(), Direction.SOUTH), at(1, 2, 2));
        b.use(MaterialRegistry.Items.BASIC_CASING.get(), "Basic casing", 1.5, 3.2, 2.5);
        b.text("Three copper and one tin make four bronze. Bronze and iron make the basic casing, for boilers, turbines, furnaces, crushers and the arc furnace.", 1.5, 1.5, 2.5);
        b.wait(100);

        b.step("Tier 2: steel and silicon");
        b.resize(6, 5);
        b.place(PowerRegistry.Blocks.CENTRIFUGE.get().defaultBlockState(), at(4, 1, 2));
        b.place(facing(PowerRegistry.Blocks.BATTERY_BANK.get(), Direction.SOUTH), at(4, 2, 2));
        b.use(MaterialRegistry.Items.ADVANCED_CASING.get(), "Advanced casing", 4.5, 3.2, 2.5);
        b.text("The arc furnace makes steel. Steel plates and lead plates around a basic casing make the advanced casing, for wind turbines, batteries, centrifuges and RTGs.", 4.5, 1.5, 2.5);
        b.wait(100);

        b.step("Tier 3: the atom");
        b.resize(9, 5);
        b.place(facing(PowerRegistry.Blocks.FISSION_REACTOR.get(), Direction.SOUTH), at(7, 1, 2));
        b.place(facing(UnleashedRegistry.Blocks.QUANTUM_PROCESSOR.get(), Direction.SOUTH), at(7, 2, 2));
        b.use(MaterialRegistry.Items.REINFORCED_CASING.get(), "Reinforced casing", 7.5, 3.2, 2.5);
        b.text("Tungsten and steel around an advanced casing make the reinforced casing, for reactors, quantum machines and the particle collider.", 7.5, 1.5, 2.5);
        b.wait(100);

        b.step("Tier 4: fusion");
        b.resize(11, 5);
        b.place(UnleashedRegistry.Blocks.FUSION_CORE.get().defaultBlockState(), at(9, 1, 2));
        b.place(UnleashedRegistry.Blocks.FIELD_COIL.get().defaultBlockState(), at(9, 2, 2));
        b.use(UnleashedRegistry.Items.EXOTIC_MATTER.get(), "Exotic matter", 9.5, 3.2, 2.5);
        b.text("Fusion needs superconducting coils, and superconducting cable needs exotic matter from the particle collider.", 9.5, 1.5, 2.5);
        b.wait(100);

        b.step("Look up any recipe");
        b.text("Every machine is built around the casing of its tier. With JEI, hover an item and press R to see how it is made. On a computer, `help progress` shows the ladder.");
        b.use(Items.CRAFTING_TABLE, "R in JEI", 5.5, 1.0, 4.0);
        b.wait(90);
        return b.build();
    }

    private static List<BlockPos> row(int start, int count) {
        var out = new ArrayList<BlockPos>();
        for (var i = 0; i < count; i++) out.add(at(start + i, 1, 2));
        return out;
    }

    private static GuideScene blocks() {
        var raw = List.of(
            MaterialRegistry.Blocks.RAW_TIN_BLOCK.get(), MaterialRegistry.Blocks.RAW_LEAD_BLOCK.get(), MaterialRegistry.Blocks.RAW_TUNGSTEN_BLOCK.get(),
            MaterialRegistry.Blocks.RAW_LITHIUM_BLOCK.get(), MaterialRegistry.Blocks.RAW_URANIUM_BLOCK.get()
        );
        var storage = List.of(
            MaterialRegistry.Blocks.TIN_BLOCK.get(), MaterialRegistry.Blocks.BRONZE_BLOCK.get(), MaterialRegistry.Blocks.LEAD_BLOCK.get(),
            MaterialRegistry.Blocks.TUNGSTEN_BLOCK.get(), MaterialRegistry.Blocks.LITHIUM_BLOCK.get(), MaterialRegistry.Blocks.URANIUM_BLOCK.get(),
            MaterialRegistry.Blocks.STEEL_BLOCK.get(), MaterialRegistry.Blocks.GRAPHITE_BLOCK.get()
        );
        var b = GuideScene.create("materials/blocks", "Storage blocks",
            MaterialRegistry.Items.RAW_TIN_BLOCK.get(), MaterialRegistry.Items.RAW_LEAD_BLOCK.get(), MaterialRegistry.Items.RAW_TUNGSTEN_BLOCK.get(),
            MaterialRegistry.Items.RAW_LITHIUM_BLOCK.get(), MaterialRegistry.Items.RAW_URANIUM_BLOCK.get(),
            MaterialRegistry.Items.TIN_BLOCK.get(), MaterialRegistry.Items.BRONZE_BLOCK.get(), MaterialRegistry.Items.LEAD_BLOCK.get(),
            MaterialRegistry.Items.TUNGSTEN_BLOCK.get(), MaterialRegistry.Items.LITHIUM_BLOCK.get(), MaterialRegistry.Items.URANIUM_BLOCK.get(),
            MaterialRegistry.Items.STEEL_BLOCK.get(), MaterialRegistry.Items.GRAPHITE_BLOCK.get())
            .floor(8, 5);
        var rawRow = row(1, raw.size());
        var storageRow = row(0, storage.size());

        b.step("Nine raw ores make a raw block");
        var rawStates = new ArrayList<BlockState>();
        for (var block : raw) rawStates.add(block.defaultBlockState());
        b.placeEach(rawRow, rawStates);
        b.use(MaterialRegistry.Items.RAW_TIN.get(), "Nine raw tin", 0.5, 1.4, 2.5);
        b.text("Craft nine raw ores into a raw block to save room in your chests, and the block back into nine. From left to right: tin, lead, tungsten, lithium and uranium.", 3.5, 1.5, 2.5);
        b.wait(100);

        b.step("Nine ingots make a storage block");
        b.remove(rawRow);
        var storageStates = new ArrayList<BlockState>();
        for (var block : storage) storageStates.add(block.defaultBlockState());
        b.placeEach(storageRow, storageStates);
        b.text("Nine ingots make a storage block, and the block crafts back into nine ingots. From left to right: tin, bronze, lead, tungsten, lithium, uranium, steel and graphite, which takes nine graphite.", 3.5, 1.5, 2.5);
        b.wait(110);

        b.step("Blocks for a reactor");
        b.highlight(at(2, 1, 2), at(2, 1, 2), GuideScene.GOOD);
        b.highlight(at(6, 1, 2), at(6, 1, 2), GuideScene.GOOD);
        b.highlight(at(7, 1, 2), at(7, 1, 2), GuideScene.FOCUS);
        b.label("Lead", 2.5, 2.3, 2.5);
        b.label("Steel", 6.5, 2.3, 2.5);
        b.label("Graphite", 7.5, 3.3, 2.5);
        b.text("Lead and steel blocks in a fission reactor's shell shield it. Graphite blocks there moderate it for more power, but they do not shield.", 4.5, 1.5, 2.5);
        b.wait(110);

        b.step("Beacons and light");
        b.highlight(at(3, 1, 2), at(3, 1, 2), GuideScene.FOCUS);
        b.highlight(at(6, 1, 2), at(6, 1, 2), GuideScene.FOCUS);
        b.highlight(at(5, 1, 2), at(5, 1, 2), GuideScene.GOOD);
        b.label("Tungsten", 3.5, 2.3, 2.5);
        b.label("Uranium", 5.5, 2.3, 2.5);
        b.label("Steel", 6.5, 3.3, 2.5);
        b.text("Steel and tungsten blocks can build a beacon's base. Uranium blocks glow faintly, and like all uranium they are safe to keep.", 4.5, 1.5, 2.5);
        b.wait(100);
        return b.build();
    }
}
