// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide.scenes;

import dan200.computercraft.client.guide.GuideScene;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.PowerRegistry;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.fusion.FieldCoilBlock;
import dan200.computercraft.shared.unleashed.fusion.FusionCoreBlock;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dan200.computercraft.client.guide.GuideScene.at;
import static dan200.computercraft.client.guide.scenes.GuideContent.cable;
import static dan200.computercraft.client.guide.scenes.GuideContent.facing;
import static dan200.computercraft.client.guide.scenes.GuideContent.with;

final class NuclearScenes {
    static final List<Supplier<? extends ItemLike>> ITEMS = List.of(
        PowerRegistry.Items.FISSION_REACTOR,
        MaterialRegistry.Items.FUEL_ROD,
        MaterialRegistry.Items.DEPLETED_FUEL_ROD,
        MaterialRegistry.Items.ENRICHED_URANIUM,
        MaterialRegistry.Items.CORIUM,
        UnleashedRegistry.Items.FUSION_CORE,
        UnleashedRegistry.Items.FIELD_COIL,
        UnleashedRegistry.Items.DEUTERIUM_CELL,
        MaterialRegistry.Items.DT_FUEL_CELL
    );

    private NuclearScenes() {
    }

    static void register(Consumer<GuideScene> out) {
        out.accept(fissionBuild());
        out.accept(fissionControl());
        out.accept(fusion());
    }

    private static final BlockPos CORE = at(3, 2, 3);

    private static BlockState core(int glow) {
        return with(facing(PowerRegistry.Blocks.FISSION_REACTOR.get(), Direction.SOUTH), PowerBlocks.GLOW, glow);
    }

    private static BlockState turbine(boolean spinning) {
        return with(facing(PowerRegistry.Blocks.STEAM_TURBINE.get(), Direction.SOUTH), PowerBlocks.SPINNING, spinning);
    }

    private static List<BlockPos> layer(int y, boolean skipMiddle) {
        var out = new ArrayList<BlockPos>();
        for (var z = 2; z <= 4; z++) {
            for (var x = 2; x <= 4; x++) {
                if (skipMiddle && x == 3 && z == 3) continue;
                out.add(at(x, y, z));
            }
        }
        return out;
    }

    private static final List<BlockPos> SIDES = List.of(at(2, 2, 3), at(4, 2, 3), at(3, 2, 2), at(3, 2, 4));
    private static final List<BlockPos> CORNERS = List.of(at(2, 2, 2), at(4, 2, 2), at(2, 2, 4), at(4, 2, 4));

    private static void water(GuideScene.Builder b, List<BlockPos> positions) {
        for (var pos : positions) b.water(pos, pos, false);
    }

    private static GuideScene fissionBuild() {
        var b = GuideScene.create("fission/build", "Building a fission reactor",
            PowerRegistry.Blocks.FISSION_REACTOR.get(), MaterialRegistry.Items.FUEL_ROD.get(), MaterialRegistry.Items.ENRICHED_URANIUM.get())
            .floor(7, 7);
        var lead = MaterialRegistry.Blocks.LEAD_BLOCK.get().defaultBlockState();

        b.step("The core and its fuel");
        b.place(lead, layer(1, false));
        b.place(core(0), CORE);
        b.use(MaterialRegistry.Items.FUEL_ROD.get(), "Right-click to load", 3.5, 2.5, 3.9);
        b.text("The core has nine fuel rod slots. A fuel rod is enriched uranium in steel. Hoppers and turtles can load it too.", 3.5, 2.5, 3.5);
        b.wait(90);

        b.step("Water cools it");
        water(b, SIDES);
        b.wait(10);
        water(b, layer(3, true));
        b.text("Its 3x3x3 shell decides how it behaves. Water source blocks cool it and carry its heat away as steam. With too little water it overheats.", 2.5, 2.5, 3.5);
        b.wait(100);

        b.step("Graphite speeds it up");
        b.place(MaterialRegistry.Blocks.GRAPHITE_BLOCK.get().defaultBlockState(), CORNERS);
        b.text("Graphite blocks in the shell moderate it: more reactivity, so more power from the same rods.", 4.5, 2.5, 4.5);
        b.wait(90);

        b.step("Shield it");
        b.highlight(at(2, 1, 2), at(4, 1, 4), GuideScene.GOOD);
        b.text("Water, lead and steel blocks in the shell shield it, and so does a machine touching it, like the turbine that goes on top. Here lead lines the bottom and water fills the sides and top.", 3.5, 1.5, 4.5);
        b.program("`getShielding()` says how much of the shell shields, and `getRadiation()` how much is escaping.", 2.5, 2.5, 3.5);
        b.wait(110);

        b.step("Graphite lets radiation out");
        for (var corner : CORNERS) b.highlight(corner, corner, GuideScene.BAD);
        b.warn("Graphite does not shield: each graphite block is a gap. The more gaps and the higher the power, the more radiation gets out, and it sickens everyone within 8 blocks. Build a moderated reactor away from where you work.", 4.5, 2.5, 4.5);
        b.wait(110);

        b.step("Steam to a turbine");
        b.place(turbine(false), at(3, 3, 3));
        b.set(core(2), CORE);
        b.flow(GuideScene.STEAM, CORE, at(3, 3, 3));
        b.wait(10);
        b.set(turbine(true), at(3, 3, 3));
        b.text("A steam turbine on top turns the steam into power. One turbine takes up to 500 mB of steam a tick and makes up to 1,250 FE from it.", 3.5, 3.5, 3.5);
        b.wait(100);

        b.step("Stack turbines to use all the steam");
        b.place(turbine(false), at(3, 4, 3), at(3, 5, 3));
        b.flow(GuideScene.STEAM, CORE, at(3, 3, 3), at(3, 4, 3), at(3, 5, 3));
        b.wait(10);
        b.set(turbine(true), at(3, 4, 3), at(3, 5, 3));
        b.label("3 turbines: about 2,700 FE a tick", 3.5, 6.3, 3.5);
        b.text("Nine fresh rods at full power make about 1,080 mB of steam a tick, more than one turbine takes. Steam a turbine does not take goes on to the one above it, so three use it all.", 3.5, 4.5, 3.5);
        b.wait(110);
        return b.build();
    }

    private static GuideScene fissionControl() {
        var b = GuideScene.create("fission/control", "Running a reactor safely",
            PowerRegistry.Blocks.FISSION_REACTOR.get(), MaterialRegistry.Blocks.CORIUM.get(), MaterialRegistry.Items.DEPLETED_FUEL_ROD.get())
            .floor(7, 7);

        b.step("Pull the rods out slowly");
        b.placeTogether(MaterialRegistry.Blocks.LEAD_BLOCK.get().defaultBlockState(), layer(1, false));
        b.placeTogether(MaterialRegistry.Blocks.GRAPHITE_BLOCK.get().defaultBlockState(), CORNERS);
        b.placeTogether(core(0), List.of(CORE));
        b.placeTogether(turbine(true), List.of(at(3, 3, 3)));
        water(b, SIDES);
        water(b, layer(3, true));
        b.program("The control rods start fully in. `setControlRods(0 to 1)` moves them a tenth of their travel a second. 0 is all out.", 3.5, 2.5, 3.5);
        b.wait(40);
        b.set(core(1), CORE);
        b.wait(60);

        b.step("Never let it run away");
        b.set(core(3), CORE);
        b.warn("Below a reactivity of 0.0065 the power rises over seconds. Above it, it runs away in moments. `getReactivity()` tells you.", 3.5, 2.5, 3.5);
        b.text("As the fuel heats up its reactivity falls, which steadies the reactor.", 2.5, 2.5, 2.5);
        b.wait(100);

        b.step("Xenon");
        b.set(core(2), CORE);
        b.text("Xenon builds up while it runs and slows it. Lower the power and xenon keeps rising for a few minutes: pull the rods further out, or wait. `getXenon()` shows it.", 3.5, 2.5, 3.5);
        b.wait(100);

        b.step("Alarms and SCRAM");
        b.warn("Over 1200 K it raises an alarm: the computer gets `reactor_alarm`.", 3.5, 2.5, 3.5);
        b.program("`scram()` drops every rod at once. A safe program scrams as soon as the temperature runs too high.", 3.5, 3.0, 3.5);
        b.wait(40);
        b.set(core(0), CORE);
        b.set(turbine(false), at(3, 3, 3));
        b.wait(60);

        b.step("Meltdown");
        b.remove(CORE);
        b.place(MaterialRegistry.Blocks.CORIUM.get().defaultBlockState(), CORE);
        b.warn("Over 1600 K the core melts. A burst of radiation reaches 12 blocks, and the core becomes corium, which burns whatever stands on it and sickens everything within 6 blocks until it is mined out. The fuel and the reactor are lost.", 3.5, 2.5, 3.5);
        b.text("Servers can turn meltdowns off: then an overheating reactor shuts itself down at 1500 K instead.");
        b.wait(100);

        b.step("Spent fuel");
        b.remove(CORE);
        b.place(core(0), CORE);
        b.use(MaterialRegistry.Items.DEPLETED_FUEL_ROD.get(), "Take out spent rods", 3.5, 2.5, 3.9);
        b.text("Rods burn up in about two days at full power and become depleted fuel rods. Fresh rods only come out while the reactor is shut down. Spent rods still run an RTG.", 3.5, 2.5, 3.5);
        b.wait(100);
        return b.build();
    }

    private static GuideScene fusion() {
        var b = GuideScene.create("fusion/build", "The fusion reactor",
            UnleashedRegistry.Blocks.FUSION_CORE.get(), UnleashedRegistry.Blocks.FIELD_COIL.get(),
            UnleashedRegistry.Items.DEUTERIUM_CELL.get(), MaterialRegistry.Items.DT_FUEL_CELL.get())
            .floor(8, 7);
        var core = at(3, 1, 3);
        var coreOff = UnleashedRegistry.Blocks.FUSION_CORE.get().defaultBlockState();
        var coil = UnleashedRegistry.Blocks.FIELD_COIL.get().defaultBlockState();
        var sides = List.of(at(2, 1, 3), at(4, 1, 3), at(3, 1, 2), at(3, 1, 4));
        var corners = List.of(at(2, 1, 2), at(4, 1, 2), at(2, 1, 4), at(4, 1, 4));

        b.step("Coils on all four sides");
        b.place(coreOff, core);
        b.place(coil, sides);
        b.text("A fusion reactor is a core with field coils on all four sides. The coils hold the plasma in a magnetic field.", 3.5, 1.5, 3.5);
        b.wait(90);

        b.step("Corners add confinement");
        b.place(coil, corners);
        b.text("Once the sides are in place, coils on the corners hold the plasma better.", 4.5, 1.5, 4.5);
        b.wait(80);

        b.step("A million FE to ignite");
        var battery = at(6, 1, 3);
        cable(b, PowerRegistry.Blocks.SUPERCONDUCTOR_CABLE.get(), List.of(at(3, 2, 3), at(4, 2, 3), at(5, 2, 3), at(6, 2, 3)), core, battery);
        b.place(facing(PowerRegistry.Blocks.BATTERY_BANK.get(), Direction.SOUTH), battery);
        b.flow(GuideScene.POWER, battery, at(6, 2, 3), at(5, 2, 3), at(4, 2, 3), at(3, 2, 3), core);
        b.program("It needs 1,000,000 FE stored to light. `ignite()` heats the plasma, or says why it cannot.", 3.5, 1.5, 3.5);
        b.wait(40);
        b.set(with(coreOff, FusionCoreBlock.PLASMA, 1), core);
        b.set(with(coil, FieldCoilBlock.POWERED, true), at(2, 1, 3), at(4, 1, 3), at(3, 1, 2), at(3, 1, 4), at(2, 1, 2), at(4, 1, 2), at(2, 1, 4), at(4, 1, 4));
        b.wait(60);

        b.step("A program holds the plasma");
        b.set(with(coreOff, FusionCoreBlock.PLASMA, 3), core);
        b.program("A hotter, denser plasma needs a stronger field. Keep `setFieldStrength` above `getRequiredField()`, and use `setHeating` and `setInjectionRate` to hold the plasma near 150 million K.", 3.5, 1.5, 3.5);
        b.warn("Below the field it needs, the plasma loses stability. At zero it goes out: a `fusion_quench` event.", 2.5, 1.5, 2.5);
        b.text("It makes up to 50,000 FE a tick. The field and heaters cost power every tick, so the best program uses no more field than the plasma needs.");
        b.wait(120);

        b.step("Fuel");
        b.use(UnleashedRegistry.Items.DEUTERIUM_CELL.get(), "Right-click to fuel", 3.5, 1.5, 3.0);
        b.text("Deuterium cells fuel it. D-T fuel cells, made in the centrifuge, last twice as long.", 3.5, 1.5, 3.5);
        b.wait(90);
        return b.build();
    }
}
