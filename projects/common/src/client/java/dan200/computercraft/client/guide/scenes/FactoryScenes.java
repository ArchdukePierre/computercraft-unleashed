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
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dan200.computercraft.client.guide.GuideScene.at;
import static dan200.computercraft.client.guide.scenes.GuideContent.cable;
import static dan200.computercraft.client.guide.scenes.GuideContent.facing;
import static dan200.computercraft.client.guide.scenes.GuideContent.with;

final class FactoryScenes {
    static final List<Supplier<? extends ItemLike>> ITEMS = List.of(
        PowerRegistry.Items.ELECTRIC_FURNACE,
        PowerRegistry.Items.CRUSHER,
        PowerRegistry.Items.ARC_FURNACE,
        PowerRegistry.Items.CENTRIFUGE
    );

    private static final int ITEM_FLOW = 0xFFC9B08A;

    private FactoryScenes() {
    }

    static void register(Consumer<GuideScene> out) {
        out.accept(line());
        out.accept(arcFurnace());
        out.accept(centrifuge());
    }

    private static BlockState hopper(Direction to) {
        return Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, to);
    }

    private static GuideScene line() {
        var b = GuideScene.create("factories/line", "Factories and a processing line",
            PowerRegistry.Blocks.CRUSHER.get(), PowerRegistry.Blocks.ELECTRIC_FURNACE.get(),
            PowerRegistry.Blocks.ARC_FURNACE.get(), PowerRegistry.Blocks.CENTRIFUGE.get())
            .floor(8, 5);
        var crusherOff = facing(PowerRegistry.Blocks.CRUSHER.get(), Direction.SOUTH);
        var furnaceOff = facing(PowerRegistry.Blocks.ELECTRIC_FURNACE.get(), Direction.SOUTH);
        var crusher = at(2, 3, 2);
        var furnace = at(3, 2, 2);
        var stand = Blocks.OAK_PLANKS.defaultBlockState();

        b.step("A machine works one item at a time");
        b.place(stand, at(2, 1, 2), at(2, 2, 2));
        b.place(crusherOff, crusher);
        b.use(Items.RAW_IRON, "Right-click to put in", 2.5, 3.5, 2.0);
        b.text("Factories work through their input one item at a time, using power each tick. Sneak with an empty hand to take out what they made.", 2.5, 3.5, 2.5);
        b.wait(90);

        b.step("A program starts the batch");
        b.program("Nothing happens until a program calls `start(count)`. It makes up to that many, or with no count it runs until the input is gone.", 2.5, 3.5, 2.5);
        b.wait(30);
        b.set(with(crusherOff, PowerBlocks.ACTIVE, true), crusher);
        b.program("When the batch ends the computer gets `machine_done`, with how many it made and why it stopped.", 2.5, 3.0, 2.5);
        b.wait(80);

        b.step("Chain machines with hoppers");
        b.remove(at(2, 2, 2));
        b.place(hopper(Direction.EAST), at(2, 2, 2));
        b.place(stand, at(1, 1, 2), at(1, 2, 2));
        b.place(hopper(Direction.EAST), at(1, 3, 2));
        b.place(facing(Blocks.BARREL, Direction.UP), at(1, 4, 2));
        b.place(furnaceOff, furnace);
        b.place(hopper(Direction.EAST), at(3, 1, 2));
        b.place(facing(Blocks.BARREL, Direction.UP), at(4, 1, 2));
        b.set(with(furnaceOff, PowerBlocks.LIT, true), furnace);
        b.flow(ITEM_FLOW, at(1, 4, 2), at(1, 3, 2), crusher, at(2, 2, 2), furnace, at(3, 1, 2), at(4, 1, 2));
        for (var pos : List.of(at(1, 3, 2), at(2, 2, 2), at(3, 1, 2))) b.highlight(pos, pos, GuideScene.FOCUS);
        b.text("Hoppers, pipes and turtles fill inputs and empty outputs. The crusher turns each ore into two dusts; the furnace smelts the dust.", 3.5, 2.5, 2.5);
        b.wait(110);

        b.step("Give them power");
        var battery = at(6, 1, 1);
        var run = List.of(at(2, 3, 1), at(2, 2, 1), at(3, 2, 1), at(3, 1, 1), at(4, 1, 1), at(5, 1, 1));
        b.place(facing(PowerRegistry.Blocks.BATTERY_BANK.get(), Direction.SOUTH), battery);
        cable(b, PowerRegistry.Blocks.COPPER_CABLE.get(), run, battery, crusher, furnace);
        b.flow(GuideScene.POWER, battery, at(5, 1, 1), at(4, 1, 1), at(3, 1, 1), at(3, 2, 1), furnace);
        b.flow(GuideScene.POWER, at(3, 2, 1), at(2, 2, 1), at(2, 3, 1), crusher);
        b.text("The electric furnace uses 32 FE a tick and smelts twice as fast as a furnace. The crusher uses 24.", 4.5, 1.5, 1.5);
        b.wait(100);

        b.step("Look up what each one makes");
        b.text("With JEI installed, hover a machine and press U to see every recipe it runs, with its time and power.");
        b.program("From a program, `getRecipe()` says what it would make now, and `getProgress()` how far through the item it is.", 2.5, 3.5, 2.5);
        b.wait(100);
        return b.build();
    }

    private static GuideScene arcFurnace() {
        var b = GuideScene.create("factories/arc_furnace", "The arc furnace", PowerRegistry.Blocks.ARC_FURNACE.get())
            .floor(6, 5);
        var off = facing(PowerRegistry.Blocks.ARC_FURNACE.get(), Direction.SOUTH);
        var pos = at(2, 1, 2);

        b.step("The way into tier 2");
        b.place(off, pos);
        b.place(facing(UnleashedRegistry.Blocks.CAPACITOR_BANK.get(), Direction.SOUTH), at(2, 1, 1));
        b.flow(GuideScene.POWER, at(2, 1, 1), pos);
        b.text("Its arc runs between tungsten electrodes, so building one needs tungsten. It makes the steel and silicon of tier 2.", 2.5, 1.5, 2.5);
        b.text("It uses about 64 FE a tick while it works.", 2.5, 1.5, 1.5);
        b.wait(90);

        b.step("Steel");
        b.set(with(off, PowerBlocks.LIT, true), pos);
        b.use(Items.IRON_INGOT, "Iron and coal in", 1.6, 1.6, 2.5);
        b.use(MaterialRegistry.Items.STEEL_INGOT.get(), "Steel out", 3.4, 1.4, 2.8);
        b.text("Iron and coal make steel: steel plates, wind turbine towers, casings and reactors.");
        b.wait(90);

        b.step("Silicon");
        b.use(Items.QUARTZ, "Quartz and coal in", 1.6, 1.6, 2.5);
        b.use(MaterialRegistry.Items.SILICON.get(), "Silicon out", 3.4, 1.4, 2.8);
        b.text("Quartz and coal make silicon. Cut it into wafers in a stonecutter for microchips, LEDs and solar panels.");
        b.wait(90);

        b.step("Graphite");
        b.use(Items.COAL, "Two coal in", 1.6, 1.6, 2.5);
        b.use(MaterialRegistry.Items.GRAPHITE.get(), "Graphite out", 3.4, 1.4, 2.8);
        b.text("Two coal make graphite. Graphite blocks moderate a fission reactor.");
        b.wait(90);
        return b.build();
    }

    private static GuideScene centrifuge() {
        var b = GuideScene.create("factories/centrifuge", "The centrifuge", PowerRegistry.Blocks.CENTRIFUGE.get())
            .floor(6, 5);
        var off = PowerRegistry.Blocks.CENTRIFUGE.get().defaultBlockState();
        var pos = at(2, 1, 2);
        var computer = at(1, 1, 2);
        var bank = at(3, 1, 2);

        b.step("Spin up the rotor");
        b.place(with(facing(ModRegistry.Blocks.COMPUTER_ADVANCED.get(), Direction.SOUTH), ComputerBlock.STATE, ComputerState.ON), computer);
        b.place(off, pos);
        b.place(facing(UnleashedRegistry.Blocks.CAPACITOR_BANK.get(), Direction.WEST), bank);
        b.flow(GuideScene.POWER, bank, pos);
        b.program("A program sets the rotor's speed: `setSpeed(1600)`. It separates only between 1400 and 1800 RPM.", 2.5, 1.6, 2.5);
        b.wait(30);
        b.set(with(off, PowerBlocks.SPINNING, true), pos);
        b.wait(70);

        b.step("Pass the shaking speeds quickly");
        b.warn("The rotor shakes at 600 and 1200 RPM. Pass those speeds quickly and never hold them. `getVibration()` shows the shaking.", 2.5, 1.6, 2.5);
        b.wait(90);

        b.step("Separate");
        b.use(MaterialRegistry.Items.URANIUM_INGOT.get(), "Two uranium ingots in", 2.0, 1.8, 2.5);
        b.use(MaterialRegistry.Items.ENRICHED_URANIUM.get(), "Enriched uranium out", 3.0, 1.5, 3.0);
        b.text("Two uranium ingots make enriched uranium, for fuel rods. Lithium and a deuterium cell make a D-T fuel cell for fusion.");
        b.program("`start()` runs a batch, as with every factory. It uses 48 FE a tick.", 2.5, 1.6, 2.5);
        b.wait(100);

        b.step("Too fast crashes it");
        b.warn("Above 1800 RPM the rotor is stressed, and a stressed rotor crashes. The computer gets `centrifuge_crash`.", 2.5, 1.6, 2.5);
        b.wait(40);
        b.set(off, pos);
        b.use(MaterialRegistry.Items.STEEL_PLATE.get(), "Steel plate in its input", 2.5, 1.8, 2.0);
        b.program("To mend it, put a steel plate in its input and call `repair()`.", 2.5, 1.6, 2.5);
        b.wait(90);
        return b.build();
    }
}
