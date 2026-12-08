// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide.scenes;

import dan200.computercraft.client.guide.GuideScene;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.PowerRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dan200.computercraft.client.guide.GuideScene.at;
import static dan200.computercraft.client.guide.scenes.GuideContent.facing;
import static dan200.computercraft.client.guide.scenes.GuideContent.with;

final class LightScenes {
    static final List<Supplier<? extends ItemLike>> ITEMS = List.of(
        PowerRegistry.Items.LIGHT_BULB, PowerRegistry.Items.TABLE_LAMP, PowerRegistry.Items.FLOOR_LAMP,
        PowerRegistry.Items.CEILING_LAMP, PowerRegistry.Items.CHANDELIER, PowerRegistry.Items.WALL_LAMP,
        PowerRegistry.Items.LIGHT_PANEL
    );

    private LightScenes() {
    }

    static void register(Consumer<GuideScene> out) {
        out.accept(powering());
    }

    static BlockState on(BlockState state) {
        return with(with(state, PowerBlocks.LIT, true), PowerBlocks.LEVEL, 15);
    }

    private static GuideScene powering() {
        Block chandelier = PowerRegistry.Blocks.CHANDELIER.get();
        Block ceilingLamp = PowerRegistry.Blocks.CEILING_LAMP.get();
        var b = GuideScene.create("lamps/power", "Powering and lighting lamps", chandelier, ceilingLamp,
            PowerRegistry.Blocks.LIGHT_BULB.get(), PowerRegistry.Blocks.TABLE_LAMP.get(), PowerRegistry.Blocks.FLOOR_LAMP.get(),
            PowerRegistry.Blocks.WALL_LAMP.get(), PowerRegistry.Blocks.LIGHT_PANEL.get())
            .floor(8, 4)
            .view(-35, 20);

        var battery = at(0, 1, 2);
        var lampA = at(6, 3, 2);
        var lampB = at(2, 3, 2);
        var cableBlock = PowerRegistry.Blocks.COPPER_CABLE.get();

        var beam = new ArrayList<BlockPos>();
        for (var x = 2; x <= 7; x++) beam.add(at(x, 4, 2));
        var run = new ArrayList<BlockPos>();
        for (var y = 1; y <= 5; y++) run.add(at(1, y, 2));
        for (var x = 2; x <= 7; x++) run.add(at(x, 5, 2));
        var floorRun = List.of(at(2, 1, 2), at(3, 1, 2), at(4, 1, 2), at(5, 1, 2), at(6, 1, 2));
        var foot = at(1, 1, 2);
        var laid = new ArrayList<BlockPos>(run);
        laid.add(battery);

        b.step("Power runs through the mount");
        b.place(facing(PowerRegistry.Blocks.BATTERY_BANK.get(), Direction.SOUTH), battery);
        b.place(Blocks.STONE_BRICKS.defaultBlockState(), beam);
        placeCable(b, cableBlock, run, laid);
        b.place(chandelier.defaultBlockState(), lampA);
        b.place(ceilingLamp.defaultBlockState(), lampB);
        var path = new ArrayList<BlockPos>();
        path.add(battery);
        path.addAll(run);
        b.flow(GuideScene.POWER, path.toArray(BlockPos[]::new));
        b.text("A lamp takes power from a cable touching it, or touching the block it hangs from. This cable runs on top of the beam.", 4.5, 5.5, 2.5);
        b.wait(90);

        b.step("A program turns them on");
        b.program("Lamps start off. A program turns them on with `setOn(true)` and sets `setBrightness(0 to 15)`.", 6.5, 3.4, 2.5);
        b.wait(30);
        b.set(on(chandelier.defaultBlockState()), lampA);
        b.set(on(ceilingLamp.defaultBlockState()), lampB);
        b.wait(60);

        b.step("Any colour");
        b.program("`setColour(0xRRGGBB)` picks any colour.", 2.5, 3.4, 2.5);
        for (var colour : new int[]{ 0xFF4A3A, 0x4AE06A, 0xFFD58A, 0x4A7BFF }) {
            b.tint(colour, lampA, lampB);
            b.wait(22);
        }
        b.wait(20);

        b.step("Lamps that hang");
        b.tint(-1, lampA, lampB);
        var bulb = at(4, 3, 2);
        b.place(PowerRegistry.Blocks.LIGHT_BULB.get().defaultBlockState(), bulb);
        b.wait(15);
        b.set(on(PowerRegistry.Blocks.LIGHT_BULB.get().defaultBlockState()), bulb);
        b.label("Ceiling lamp", 2.5, 2.7, 2.5);
        b.label("Light bulb", 4.5, 2.7, 2.5);
        b.label("Chandelier", 6.5, 2.7, 2.5);
        b.text("Ceiling lamps, light bulbs and chandeliers hang from the block above them, and take power through it.");
        b.wait(90);

        b.step("Lamps that stand or fix to a wall");
        var wallLamp = at(5, 4, 3);
        var tableLamp = at(3, 1, 3);
        var floorLow = at(7, 1, 2);
        var floorHigh = at(7, 2, 2);
        BlockState floorLower = with(PowerRegistry.Blocks.FLOOR_LAMP.get().defaultBlockState(), PowerBlocks.HALF, DoubleBlockHalf.LOWER);
        BlockState floorUpper = with(PowerRegistry.Blocks.FLOOR_LAMP.get().defaultBlockState(), PowerBlocks.HALF, DoubleBlockHalf.UPPER);
        BlockState wall = with(PowerRegistry.Blocks.WALL_LAMP.get().defaultBlockState(), PowerBlocks.FACING, Direction.SOUTH);
        laid.addAll(floorRun);
        placeCable(b, cableBlock, floorRun, laid);
        b.set(GuideContent.connect(cableBlock.defaultBlockState(), foot, laid), foot);
        b.place(PowerRegistry.Blocks.TABLE_LAMP.get().defaultBlockState(), tableLamp);
        b.place(floorLower, floorLow);
        b.place(floorUpper, floorHigh);
        b.place(wall, wallLamp);
        b.wait(15);
        b.set(on(PowerRegistry.Blocks.TABLE_LAMP.get().defaultBlockState()), tableLamp);
        b.set(on(floorLower), floorLow);
        b.set(on(floorUpper), floorHigh);
        b.set(on(wall), wallLamp);
        b.label("Table lamp", 3.5, 2.1, 3.5);
        b.label("Floor lamp", 7.5, 3.3, 2.5);
        b.label("Wall lamp", 5.5, 5.0, 3.5);
        b.text("Table and floor lamps stand on a block, and wall lamps fix to the side of one. A cable touching the lamp or that block powers it.");
        b.wait(100);

        b.step("A wall of light panels");
        var panels = new ArrayList<BlockPos>();
        var states = new ArrayList<BlockState>();
        for (var y = 1; y <= 3; y++) {
            for (var x = 1; x <= 7; x++) {
                panels.add(at(x, y, 0));
                states.add(on(PowerRegistry.Blocks.LIGHT_PANEL.get().defaultBlockState()));
            }
        }
        laid.add(at(1, 1, 1));
        laid.add(at(1, 1, 0));
        placeCable(b, cableBlock, List.of(at(1, 1, 1)), laid);
        b.set(GuideContent.connect(cableBlock.defaultBlockState(), foot, laid), foot);
        b.placeEach(panels, states);
        var hues = new int[]{ 0xFF4A3A, 0xFF9A3A, 0xFFE04A, 0x6AE04A, 0x3AD6FF, 0x4A7BFF, 0xB04AFF };
        for (var i = 0; i < panels.size(); i++) b.tint(hues[(i + i / 7) % hues.length], panels.get(i));
        b.text("Light panels pass power to the panels beside them, so one cable feeds the whole wall.", 1.5, 1.5, 0.5);
        b.program("One program can set hundreds of lamps at once.", 7.5, 3.5, 0.5);
        b.wait(100);
        return b.build();
    }

    private static void placeCable(GuideScene.Builder b, Block cableBlock, List<BlockPos> pieces, List<BlockPos> network) {
        var states = new ArrayList<BlockState>();
        for (var pos : pieces) states.add(GuideContent.connect(cableBlock.defaultBlockState(), pos, network));
        b.placeEach(pieces, states);
    }
}
