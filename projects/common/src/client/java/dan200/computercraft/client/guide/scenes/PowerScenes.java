// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide.scenes;

import dan200.computercraft.client.guide.GuideScene;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.computer.blocks.ComputerBlock;
import dan200.computercraft.shared.computer.core.ComputerState;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.PowerRegistry;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.generator.WindTurbineBlockEntity;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dan200.computercraft.client.guide.GuideScene.at;
import static dan200.computercraft.client.guide.GuideScene.column;
import static dan200.computercraft.client.guide.scenes.GuideContent.cable;
import static dan200.computercraft.client.guide.scenes.GuideContent.connect;
import static dan200.computercraft.client.guide.scenes.GuideContent.facing;
import static dan200.computercraft.client.guide.scenes.GuideContent.with;

final class PowerScenes {
    static final List<Supplier<? extends ItemLike>> GRID_ITEMS = List.of(
        PowerRegistry.Items.COPPER_CABLE, PowerRegistry.Items.SUPERCONDUCTOR_CABLE, PowerRegistry.Items.GRID_INTERFACE,
        UnleashedRegistry.Items.CAPACITOR_BANK, PowerRegistry.Items.BATTERY_BANK
    );
    static final List<Supplier<? extends ItemLike>> GENERATOR_ITEMS = List.of(
        UnleashedRegistry.Items.PHOTOVOLTAIC_PANEL, PowerRegistry.Items.BOILER, PowerRegistry.Items.STEAM_TURBINE,
        PowerRegistry.Items.HYDRO_TURBINE, PowerRegistry.Items.WIND_TURBINE, PowerRegistry.Items.WIND_TURBINE_TOWER,
        PowerRegistry.Items.RTG
    );

    private PowerScenes() {
    }

    static void register(Consumer<GuideScene> out) {
        out.accept(gridCables());
        out.accept(gridInterface());
        out.accept(capacitor());
        out.accept(battery());
        out.accept(solar());
        out.accept(boiler());
        out.accept(hydro());
        out.accept(rtg());
        out.accept(windBuild());
        out.accept(windSizes());
        out.accept(windWide());
    }

    private static BlockState cableState() {
        return PowerRegistry.Blocks.COPPER_CABLE.get().defaultBlockState();
    }

    private static BlockState panel() {
        return UnleashedRegistry.Blocks.PHOTOVOLTAIC_PANEL.get().defaultBlockState();
    }

    private static BlockState computerOn() {
        return with(facing(ModRegistry.Blocks.COMPUTER_ADVANCED.get(), Direction.SOUTH), ComputerBlock.STATE, ComputerState.ON);
    }

    private static GuideScene gridCables() {
        var b = GuideScene.create("grid/cables", "A power grid", PowerRegistry.Blocks.COPPER_CABLE.get(), PowerRegistry.Blocks.SUPERCONDUCTOR_CABLE.get())
            .floor(9, 5);
        var panels = List.of(at(1, 1, 1), at(1, 1, 2), at(1, 1, 3));
        var run = new ArrayList<BlockPos>(List.of(at(2, 1, 1), at(2, 1, 2), at(2, 1, 3)));
        for (var x = 3; x <= 7; x++) run.add(at(x, 1, 2));
        var furnace = at(5, 1, 1);
        var lamp = at(6, 1, 3);
        var battery = at(7, 1, 3);
        var ends = new ArrayList<BlockPos>(panels);
        ends.addAll(List.of(furnace, lamp, battery));

        b.step("Cable joins blocks into a grid");
        b.place(panel(), panels);
        cable(b, PowerRegistry.Blocks.COPPER_CABLE.get(), run, ends.toArray(BlockPos[]::new));
        b.flow(GuideScene.POWER, at(1, 1, 2), at(2, 1, 2), at(3, 1, 2), at(4, 1, 2), at(5, 1, 2), at(6, 1, 2), at(7, 1, 2));
        b.text("Every cable touching another is one grid. Everything touching the grid is on it: generators, storage, machines and lamps.", 4.5, 1.5, 2.5);
        b.wait(90);

        b.step("Machines and lamps take what they need");
        b.place(facing(PowerRegistry.Blocks.ELECTRIC_FURNACE.get(), Direction.SOUTH), furnace);
        b.place(LightScenes.on(PowerRegistry.Blocks.TABLE_LAMP.get().defaultBlockState()), lamp);
        b.flow(GuideScene.POWER, at(2, 1, 2), at(3, 1, 2), at(4, 1, 2), at(5, 1, 2), furnace);
        b.flow(GuideScene.POWER, at(5, 1, 2), at(6, 1, 2), lamp);
        b.text("Each tick the grid pays its lamps first, then its machines, then fills its storage with what is left.", 5.5, 1.5, 1.5);
        b.wait(90);

        b.step("Storage covers the gap");
        b.place(facing(PowerRegistry.Blocks.BATTERY_BANK.get(), Direction.SOUTH), battery);
        b.flow(GuideScene.POWER, at(6, 1, 2), at(7, 1, 2), battery);
        b.text("Spare power charges the battery bank.", 7.5, 1.5, 3.5);
        b.wait(60);
        b.hide();
        b.flow(GuideScene.POWER, battery, at(7, 1, 2), at(6, 1, 2), at(5, 1, 2), furnace);
        b.text("When the generators fall short, at night for solar panels, storage feeds the grid. With too little power, every lamp on the grid goes dark together.", 7.5, 1.5, 3.5);
        b.wait(90);

        b.step("Faster cable for big grids");
        var fast = List.of(at(3, 1, 2), at(4, 1, 2));
        var net = new HashSet<BlockPos>(run);
        net.addAll(ends);
        var states = new ArrayList<BlockState>();
        for (var pos : fast) states.add(connect(PowerRegistry.Blocks.SUPERCONDUCTOR_CABLE.get().defaultBlockState(), pos, net));
        b.placeEach(fast, states);
        b.label("Copper: 2,048 FE a tick", 6.5, 2.2, 2.5);
        b.label("Superconducting: 131,072 FE a tick", 3.5, 2.2, 2.5);
        b.text("A grid moves as much power each tick as its weakest cable carries. Superconducting cable needs exotic matter from the particle collider.");
        b.wait(100);
        return b.build();
    }

    private static GuideScene gridInterface() {
        var b = GuideScene.create("grid/interface", "Machines on a computer", PowerRegistry.Blocks.GRID_INTERFACE.get())
            .floor(9, 6);
        var computer = at(1, 1, 3);
        var face = at(2, 1, 3);
        var boilerPos = at(4, 1, 2);
        var lampPos = at(6, 1, 4);
        var crusherPos = at(7, 1, 2);
        var run = new ArrayList<BlockPos>();
        for (var x = 3; x <= 7; x++) run.add(at(x, 1, 3));

        b.step("Put it against a computer");
        b.place(computerOn(), computer);
        b.place(PowerRegistry.Blocks.GRID_INTERFACE.get().defaultBlockState(), face);
        cable(b, PowerRegistry.Blocks.COPPER_CABLE.get(), run, face, boilerPos, lampPos, crusherPos);
        b.text("A Grid Interface joins a computer to a power grid. Cables carry data as well as power.", 2.5, 1.5, 3.5);
        b.wait(70);

        b.step("Every machine on the grid is a peripheral");
        b.place(facing(PowerRegistry.Blocks.BOILER.get(), Direction.SOUTH), boilerPos);
        b.place(LightScenes.on(PowerRegistry.Blocks.TABLE_LAMP.get().defaultBlockState()), lampPos);
        b.place(facing(PowerRegistry.Blocks.CRUSHER.get(), Direction.SOUTH), crusherPos);
        b.flow(GuideScene.DATA, crusherPos, at(7, 1, 3), at(6, 1, 3), at(5, 1, 3), at(4, 1, 3), at(3, 1, 3), face, computer);
        b.terminal(1.5, 1.9, 3.0, "> peripherals", "Attached Peripherals:", "boiler_0 (boiler)", "crusher_0 (machine)", "lamp_0 (lamp)");
        b.text("Machines and lamps get names from their type and a number, as on a wired modem network.", 4.5, 1.5, 2.5);
        b.wait(110);

        b.step("Use them from a program");
        b.program("Find a machine by its type: `peripheral.find(\"boiler\")`. Every language's `find()` reaches them through the cable.", 2.5, 1.5, 3.5);
        b.program("`getSupply()`, `getDemand()` and `getStored()` on the interface show the whole grid's power.", 2.5, 1.5, 3.5);
        b.wait(100);

        b.step("Far grids keep running");
        b.text("A grid whose interface a running computer uses keeps its chunks loaded, up to 16. A far wind farm keeps feeding the base.");
        b.wait(80);
        return b.build();
    }

    private static GuideScene capacitor() {
        var b = GuideScene.create("storage/capacitor", "Capacitor banks", UnleashedRegistry.Blocks.CAPACITOR_BANK.get())
            .floor(7, 5);
        var bank = at(3, 1, 2);
        var furnace = at(4, 1, 2);

        b.step("It stores power");
        b.place(facing(UnleashedRegistry.Blocks.CAPACITOR_BANK.get(), Direction.EAST), bank);
        b.place(panel(), at(2, 1, 2), at(3, 2, 2), at(3, 1, 1));
        b.flow(GuideScene.POWER, at(2, 1, 2), bank);
        b.flow(GuideScene.POWER, at(3, 2, 2), bank);
        b.flow(GuideScene.POWER, at(3, 1, 1), bank);
        b.text("A capacitor bank holds 2,000,000 FE. It takes power in on every side but its front.", 3.5, 1.5, 2.5);
        b.wait(90);

        b.step("Power goes out of its front");
        b.place(facing(PowerRegistry.Blocks.ELECTRIC_FURNACE.get(), Direction.SOUTH), furnace);
        b.flow(GuideScene.POWER, bank, furnace);
        b.text("Its front faces the way you look when you place it. Point it at the machine or cable it feeds.", 4.5, 1.5, 2.5);
        b.wait(80);

        b.step("More outputs from a program");
        b.program("`setOutput(side, true)` gives power out of other sides too. `getFill()` says how full it is, from 0 to 1.", 3.5, 1.5, 2.5);
        b.text("A comparator next to it reads how full it is, for redstone.");
        b.wait(90);
        return b.build();
    }

    private static GuideScene battery() {
        var b = GuideScene.create("storage/battery", "Battery banks", PowerRegistry.Blocks.BATTERY_BANK.get())
            .floor(8, 5);
        var bank = at(5, 1, 3);
        var furnace = at(3, 1, 1);
        var panels = List.of(at(1, 1, 1), at(1, 1, 2), at(1, 1, 3));
        var run = List.of(at(2, 1, 1), at(2, 1, 2), at(2, 1, 3), at(3, 1, 2), at(4, 1, 2), at(5, 1, 2));
        var ends = new ArrayList<BlockPos>(panels);
        ends.add(furnace);
        ends.add(bank);

        b.step("Sixteen million FE");
        b.place(panel(), panels);
        cable(b, PowerRegistry.Blocks.COPPER_CABLE.get(), run, ends.toArray(BlockPos[]::new));
        b.place(facing(PowerRegistry.Blocks.ELECTRIC_FURNACE.get(), Direction.SOUTH), furnace);
        b.place(facing(PowerRegistry.Blocks.BATTERY_BANK.get(), Direction.SOUTH), bank);
        b.text("A battery bank holds 16,000,000 FE, eight capacitor banks' worth. It needs lithium, from tier 2.", 5.5, 1.5, 3.5);
        b.wait(80);

        b.step("It charges from spare power");
        b.flow(GuideScene.POWER, at(1, 1, 2), at(2, 1, 2), at(3, 1, 2), at(4, 1, 2), at(5, 1, 2), bank);
        b.text("On its own setting, \"auto\", it fills with whatever power the grid does not use.", 5.5, 1.5, 3.5);
        b.wait(80);

        b.step("And gives it back");
        b.remove(panels);
        b.flow(GuideScene.POWER, bank, at(5, 1, 2), at(4, 1, 2), at(3, 1, 2), at(2, 1, 2), at(2, 1, 1), furnace);
        b.text("When the generators stop, it feeds the grid until they start again.", 5.5, 1.5, 3.5);
        b.wait(80);

        b.step("Modes");
        b.program("`setMode(\"auto\")`, `\"charge\"`, `\"discharge\"` or `\"off\"`. On \"discharge\" it also feeds machines touching it.", 5.5, 1.5, 3.5);
        b.wait(90);
        return b.build();
    }

    private static GuideScene solar() {
        var b = GuideScene.create("generators/solar", "Solar panels", UnleashedRegistry.Blocks.PHOTOVOLTAIC_PANEL.get())
            .floor(9, 9, Blocks.GRASS_BLOCK.defaultBlockState());
        var first = at(2, 1, 4);
        var furnace = at(3, 1, 4);

        b.step("Under open sky");
        b.place(panel(), first);
        b.place(facing(PowerRegistry.Blocks.ELECTRIC_FURNACE.get(), Direction.SOUTH), furnace);
        b.flow(GuideScene.POWER, first, furnace);
        b.text("A photovoltaic panel makes up to 40 FE a tick in full sun, a quarter more above y 128. No program is needed.", 2.5, 1.6, 4.5);
        b.wait(80);
        b.place(Blocks.STONE.defaultBlockState(), at(2, 3, 4));
        b.warn("Anything above it blocks the sky, and it makes nothing.", 2.5, 3.5, 4.5);
        b.wait(60);
        b.remove(at(2, 3, 4));

        b.step("Every side but the top");
        b.text("Power comes out of every side but its top. Machines and cable touching it get it.", 2.5, 1.6, 4.5);
        b.warn("Panels do not pass power through each other. Each one must touch cable, storage or a machine.", 2.5, 1.0, 4.5);
        b.wait(90);

        b.step("A field of panels");
        b.remove(first, furnace);
        var cables = GuideScene.box(2, 1, 2, 6, 1, 6);
        var panels = GuideScene.box(2, 2, 2, 6, 2, 6);
        var bank = at(7, 1, 4);
        var net = new HashSet<BlockPos>(cables);
        net.addAll(panels);
        net.add(bank);
        var states = new ArrayList<BlockState>();
        for (var pos : cables) states.add(connect(cableState(), pos, net));
        b.placeEach(cables, states);
        b.place(panel(), panels);
        b.place(facing(PowerRegistry.Blocks.BATTERY_BANK.get(), Direction.EAST), bank);
        b.flow(GuideScene.POWER, at(4, 2, 4), at(4, 1, 4), at(5, 1, 4), at(6, 1, 4), bank);
        b.text("Lay cable under the panels. Twenty-five panels make up to 1,000 FE a tick at noon.", 4.5, 2.6, 2.5);
        b.wait(90);

        b.step("Night and rain");
        b.text("Panels make nothing at night and less in rain. Store their power in a capacitor or battery bank.", 7.5, 1.5, 4.5);
        b.wait(80);
        return b.build();
    }

    private static GuideScene boiler() {
        var b = GuideScene.create("generators/boiler", "Boilers and steam turbines", PowerRegistry.Blocks.BOILER.get(), PowerRegistry.Blocks.STEAM_TURBINE.get())
            .floor(9, 6);
        var boilerOff = facing(PowerRegistry.Blocks.BOILER.get(), Direction.SOUTH);
        var turbineOff = facing(PowerRegistry.Blocks.STEAM_TURBINE.get(), Direction.SOUTH);
        var boilerPos = at(3, 1, 3);
        var turbinePos = at(3, 2, 3);

        b.step("Water beside the boiler");
        b.place(boilerOff, boilerPos);
        b.water(at(2, 1, 3), at(2, 1, 3), false);
        b.water(at(4, 1, 3), at(4, 1, 3), false);
        b.text("Each water source block touching the boiler gives it 25 mB of water a tick.", 2.5, 1.7, 3.5);
        b.wait(70);

        b.step("Fuel and a program");
        b.use(Items.COAL, "Right-click to add fuel", 3.5, 1.5, 4.0);
        b.wait(30);
        b.set(with(boilerOff, PowerBlocks.LIT, true), boilerPos);
        b.program("`setBurnRate(1)` burns any furnace fuel four times as fast as a furnace and makes 40 mB of steam a tick. It starts at 0.", 3.5, 1.5, 3.5);
        b.text("Lava touching the boiler adds heat for free.");
        b.wait(90);

        b.step("A turbine on top");
        b.place(turbineOff, turbinePos);
        b.flow(GuideScene.STEAM, boilerPos, turbinePos);
        b.wait(10);
        b.set(with(turbineOff, PowerBlocks.SPINNING, true), turbinePos);
        b.program("`setValve(1)` lets the steam in. `setLoad(0 to 1)` sets how hard its generator pulls: more load makes more power and slows the rotor.", 3.5, 2.5, 3.5);
        b.wait(100);

        b.step("Hold 1800 RPM");
        b.text("It runs best at 1800 RPM. A program changes the load to hold it there.", 3.5, 2.5, 3.5);
        b.warn("At 2200 RPM it trips and shuts its valve. `reset()` it once it is back below 2000.", 3.5, 2.8, 3.5);
        b.wait(90);

        b.step("More boilers, more power");
        for (var x : new int[]{ 5, 7 }) {
            b.place(boilerOff, at(x, 1, 3));
            b.water(at(x, 1, 2), at(x, 1, 2), false);
            b.set(with(boilerOff, PowerBlocks.LIT, true), at(x, 1, 3));
            b.place(with(turbineOff, PowerBlocks.SPINNING, true), at(x, 2, 3));
        }
        b.text("About 100 FE a tick from each boiler at full burn. Steam the bottom turbine does not take goes on to a turbine above it.", 5.5, 2.5, 3.5);
        b.wait(100);
        return b.build();
    }

    private static GuideScene hydro() {
        var b = GuideScene.create("generators/hydro", "Hydro turbines", PowerRegistry.Blocks.HYDRO_TURBINE.get())
            .floor(7, 7);
        var off = facing(PowerRegistry.Blocks.HYDRO_TURBINE.get(), Direction.SOUTH);
        var pos = at(3, 1, 3);

        b.step("Moving water beside it");
        b.place(off, pos);
        b.water(at(2, 1, 3), at(2, 1, 3), true);
        b.water(at(4, 1, 3), at(4, 1, 3), true);
        b.water(at(3, 1, 2), at(3, 1, 2), true);
        b.text("6 FE a tick for each block of flowing water beside it. Still water gives nothing.", 3.5, 1.7, 3.5);
        b.wait(80);

        b.step("Falling water on top");
        b.water(at(3, 2, 3), at(3, 4, 3), true);
        b.text("12 more for water falling onto it from above.", 3.5, 3.5, 3.5);
        b.wait(70);

        b.step("Open the gate");
        b.set(with(off, PowerBlocks.SPINNING, true), pos);
        b.program("It starts with its gate shut. `setGate(0 to 1)` opens it.", 3.5, 1.5, 3.5);
        b.wait(70);

        b.step("Small but free");
        b.text("Up to 36 FE a tick with no fuel: a good first generator. It is tier 1, built from bronze.");
        b.wait(70);
        return b.build();
    }

    private static GuideScene rtg() {
        var b = GuideScene.create("generators/rtg", "Radioisotope generators", PowerRegistry.Blocks.RTG.get())
            .floor(6, 5);
        var pos = at(2, 1, 2);
        var off = PowerRegistry.Blocks.RTG.get().defaultBlockState();
        var lamp = at(4, 1, 3);

        b.step("Spent fuel still makes heat");
        b.place(off, pos);
        b.use(MaterialRegistry.Items.DEPLETED_FUEL_ROD.get(), "Right-click to put in", 2.5, 1.5, 2.0);
        b.text("Depleted fuel rods from a fission reactor still give off heat. An RTG turns it into power.", 2.5, 1.5, 2.5);
        b.wait(80);

        b.step("Steady power, no program");
        b.set(with(off, PowerBlocks.ACTIVE, true), pos);
        cable(b, PowerRegistry.Blocks.COPPER_CABLE.get(), List.of(at(3, 1, 2), at(4, 1, 2)), pos, lamp);
        b.place(LightScenes.on(PowerRegistry.Blocks.TABLE_LAMP.get().defaultBlockState()), lamp);
        b.flow(GuideScene.POWER, pos, at(3, 1, 2), at(4, 1, 2), lamp);
        b.text("Each rod makes 10 FE a tick at first, fading over five days. Four rods fit. It needs no program: you cannot switch off decay.", 2.5, 1.5, 2.5);
        b.wait(100);
        return b.build();
    }

    private static CompoundTag turbine(int tower, boolean wide) {
        var tag = new CompoundTag();
        tag.putInt("Tower", tower);
        tag.putBoolean("Wide", wide);
        return tag;
    }

    private static BlockState tower() {
        return PowerRegistry.Blocks.WIND_TURBINE_TOWER.get().defaultBlockState();
    }

    private static GuideScene windBuild() {
        var turbine = facing(PowerRegistry.Blocks.WIND_TURBINE.get(), Direction.SOUTH);
        var top = at(4, 7, 4);
        var hub = new Vec3(4.5, 7.75, 5.4);
        var b = GuideScene.create("wind_turbine/build", "Building a wind turbine", PowerRegistry.Blocks.WIND_TURBINE.get(), PowerRegistry.Blocks.WIND_TURBINE_TOWER.get())
            .floor(9, 9, Blocks.GRASS_BLOCK.defaultBlockState());

        b.step("Stack the tower");
        b.place(tower(), column(4, 4, 1, 6));
        b.text("Stack Wind Turbine Tower sections. Three steel plates make three.", 4.5, 6.5, 4.5);
        b.wait(60);

        b.step("Put the turbine on top");
        b.place(turbine, top);
        b.data(top, turbine(6, false));
        b.text("The turbine's front is its rotor. It faces you when you place it.", 4.5, 7.75, 5.4);
        b.wait(40);
        b.measure(hub, hub.add(0, WindTurbineBlockEntity.bladeLength(6), 0), "Blade " + blade(6) + " blocks");
        b.text("Each blade is 0.55 times the hub's height, as on full-size turbines.");
        b.wait(70);

        b.step("Keep the blades clear");
        var tree = List.of(at(2, 5, 5), at(2, 6, 5), at(3, 5, 5));
        b.place(Blocks.OAK_LEAVES.defaultBlockState(), tree);
        b.highlight(at(2, 5, 5), at(3, 6, 5), GuideScene.BAD);
        b.warn("Every block the blades sweep must be empty. Trees count. A jammed rotor makes nothing.", 2.5, 5.5, 5.5);
        b.wait(60);
        b.text("Keep the space in front of the rotor open too. Blocks there steal wind.", 4.5, 4.5, 7.5);
        b.wait(60);

        b.step("Take the power out");
        b.remove(tree);
        var run = new ArrayList<BlockPos>();
        for (var y = 7; y >= 1; y--) run.add(at(5, y, 4));
        run.add(at(6, 1, 4));
        var capacitor = at(7, 1, 4);
        cable(b, PowerRegistry.Blocks.COPPER_CABLE.get(), run, top, capacitor);
        b.place(facing(UnleashedRegistry.Blocks.CAPACITOR_BANK.get(), Direction.EAST), capacitor);
        var path = new ArrayList<BlockPos>();
        path.add(top);
        path.addAll(run);
        path.add(capacitor);
        b.flow(GuideScene.POWER, path.toArray(BlockPos[]::new));
        b.text("Power comes out of every side but the front. Run cable down beside the tower to where it is needed.", 5.5, 4.5, 4.5);
        b.wait(80);

        b.step("Release the brake");
        b.program("The turbine is placed with its brake on. A program releases it with `setBrake(false)` and sets the blades with `setPitch(degrees)`.", 4.5, 8.2, 4.5);
        b.wait(30);
        b.spin(top, 45);
        b.wait(70);

        b.step("Turn the blades out of storms");
        b.spin(top, 70);
        b.warn("Above 1.3 times its rated speed the blades are damaged. In storms a program turns them out of the wind with `setPitch`.", 4.5, 9.5, 5.4);
        b.wait(60);
        b.use(MaterialRegistry.Items.TURBINE_BLADE.get(), "Right-click to mend", 4.5, 7.5, 4.0);
        b.text("Broken blades stop the rotor until you use a Turbine Blade on the turbine.");
        b.spin(top, 45);
        b.wait(70);
        return b.build();
    }

    private static String blade(int tower) {
        return String.format(Locale.ROOT, "%.1f", WindTurbineBlockEntity.bladeLength(tower));
    }

    private static GuideScene windSizes() {
        var turbine = facing(PowerRegistry.Blocks.WIND_TURBINE.get(), Direction.SOUTH);
        var b = GuideScene.create("wind_turbine/sizes", "Taller towers, bigger turbines", PowerRegistry.Blocks.WIND_TURBINE.get(), PowerRegistry.Blocks.WIND_TURBINE_TOWER.get())
            .floor(7, 7, Blocks.GRASS_BLOCK.defaultBlockState())
            .view(-35, 18);
        var height = 0;
        for (var tower : new int[]{ 4, 12, 24, 48 }) {
            b.step("A tower of " + tower);
            if (height > 0) b.remove(at(3, height + 1, 3));
            b.place(tower(), column(3, 3, height + 1, tower));
            var top = at(3, tower + 1, 3);
            b.place(turbine, top);
            b.data(top, turbine(tower, false));
            b.spin(top, Math.min(60, WindTurbineBlockEntity.ratedSpeed(tower)));
            b.measure(new Vec3(2.1, 1, 3.5), new Vec3(2.1, tower + 1, 3.5), tower + " blocks");
            b.text(String.format(Locale.ROOT, "Blades %s blocks long. Rated %d FE a tick at %.0f RPM.",
                blade(tower), WindTurbineBlockEntity.ratedPower(tower), WindTurbineBlockEntity.ratedSpeed(tower)));
            if (tower == 4) b.text("A small turbine makes very little. Wind is weak near the ground.");
            if (tower == 24) b.text("Big rotors turn slowly, as full-size ones do. Their tips move at about 84 m/s.");
            if (tower == 48) b.text("48 sections is the largest: a rotor 54 blocks across. Build it on a hill for more wind.");
            b.wait(90);
            height = tower;
        }
        return b.build();
    }

    private static GuideScene windWide() {
        var b = GuideScene.create("wind_turbine/wide", "A round tower for a giant", PowerRegistry.Blocks.WIND_TURBINE_TOWER.get(), PowerRegistry.Blocks.WIND_TURBINE.get())
            .floor(7, 7, Blocks.GRASS_BLOCK.defaultBlockState())
            .view(-35, 15);
        var height = 40;

        b.step("Build the tower 3 by 3");
        var positions = new ArrayList<BlockPos>();
        var states = new ArrayList<BlockState>();
        for (var y = 1; y <= height; y++) {
            var layer = new HashSet<BlockPos>();
            for (var x = 2; x <= 4; x++) {
                for (var z = 2; z <= 4; z++) layer.add(at(x, y, z));
            }
            for (var z = 2; z <= 4; z++) {
                for (var x = 2; x <= 4; x++) {
                    var pos = at(x, y, z);
                    positions.add(pos);
                    states.add(connect(tower(), pos, layer));
                }
            }
        }
        b.text("Build the tower 3 by 3 and its sections join into one round tube, like the towers on wind farms.", 4.5, 20, 4.5);
        b.placeEach(positions, states);
        b.wait(30);

        b.step("Put the turbine on the middle");
        var top = at(3, height + 1, 3);
        b.place(facing(PowerRegistry.Blocks.WIND_TURBINE.get(), Direction.SOUTH), top);
        b.data(top, turbine(height, true));
        b.spin(top, WindTurbineBlockEntity.ratedSpeed(height));
        b.text("On a wide tower the nacelle is drawn a little wider than the tube, and the rotor sits clear of it.", 3.5, height + 3, 3.5);
        b.wait(80);

        b.step("Only height counts");
        b.text("Power depends only on the height of the middle column. The 3 by 3 tower is for looks. Use it for towers of 40 or more.");
        b.wait(90);
        return b.build();
    }
}
