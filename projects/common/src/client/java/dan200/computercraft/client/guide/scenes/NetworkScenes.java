// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide.scenes;

import dan200.computercraft.client.guide.GuideScene;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.nextgen.fiber.FiberCableBlock;
import dan200.computercraft.shared.nextgen.relay.QuantumRelayBlock;
import dan200.computercraft.shared.peripheral.modem.wired.CableBlock;
import dan200.computercraft.shared.peripheral.modem.wired.CableModemVariant;
import dan200.computercraft.shared.peripheral.modem.wired.WiredModemFullBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dan200.computercraft.client.guide.GuideScene.at;
import static dan200.computercraft.client.guide.scenes.ComputerScenes.computer;
import static dan200.computercraft.client.guide.scenes.ComputerScenes.wireless;
import static dan200.computercraft.client.guide.scenes.GuideContent.connect;
import static dan200.computercraft.client.guide.scenes.GuideContent.facing;
import static dan200.computercraft.client.guide.scenes.GuideContent.with;

final class NetworkScenes {
    static final List<Supplier<? extends ItemLike>> ITEMS = List.of(
        ModRegistry.Items.WIRED_MODEM,
        ModRegistry.Items.WIRED_MODEM_FULL,
        ModRegistry.Items.CABLE,
        ModRegistry.Items.WIRELESS_MODEM_NORMAL,
        ModRegistry.Items.WIRELESS_MODEM_ADVANCED,
        ModRegistry.Items.FIBER_CABLE,
        ModRegistry.Items.QUANTUM_RELAY,
        ModRegistry.Items.REDSTONE_RELAY
    );

    private NetworkScenes() {
    }

    static void register(Consumer<GuideScene> out) {
        out.accept(wired());
        out.accept(wirelessModems());
        out.accept(gps());
        out.accept(fiber());
        out.accept(quantumRelay());
        out.accept(redstoneRelay());
    }

    private static BooleanProperty side(Direction direction) {
        return switch (direction) {
            case NORTH -> CableBlock.NORTH;
            case SOUTH -> CableBlock.SOUTH;
            case EAST -> CableBlock.EAST;
            case WEST -> CableBlock.WEST;
            case UP -> CableBlock.UP;
            case DOWN -> CableBlock.DOWN;
        };
    }

    private static BlockState loneModem(Direction attachedTo) {
        return ModRegistry.Blocks.CABLE.get().defaultBlockState()
            .setValue(CableBlock.CABLE, false)
            .setValue(CableBlock.MODEM, CableModemVariant.from(attachedTo, false, false));
    }

    private static BlockState cable(BlockPos pos, Collection<BlockPos> network) {
        return connect(ModRegistry.Blocks.CABLE.get().defaultBlockState().setValue(CableBlock.CABLE, true), pos, network);
    }

    private static BlockState cableModem(BlockPos pos, Collection<BlockPos> network, Direction attachedTo, boolean shared) {
        return cable(pos, network)
            .setValue(CableBlock.MODEM, CableModemVariant.from(attachedTo, false, shared))
            .setValue(side(attachedTo), true);
    }

    private static void cables(GuideScene.Builder b, List<BlockPos> run, BlockPos... also) {
        var network = new HashSet<BlockPos>(run);
        network.addAll(List.of(also));
        var states = new ArrayList<BlockState>();
        for (var pos : run) states.add(cable(pos, network));
        b.placeEach(run, states);
    }

    static void wire(GuideScene.Builder b, List<BlockPos> run, Direction firstFaces, Direction lastFaces, boolean lastShared) {
        var network = new HashSet<BlockPos>(run);
        var states = new ArrayList<BlockState>();
        for (var i = 0; i < run.size(); i++) {
            var pos = run.get(i);
            BlockState state;
            if (i == 0) {
                state = cableModem(pos, network, firstFaces, false);
            } else if (i == run.size() - 1) {
                state = cableModem(pos, network, lastFaces, lastShared);
            } else {
                state = cable(pos, network);
            }
            states.add(state);
        }
        b.placeEach(run, states);
    }

    private static BlockState fullModem(boolean shared) {
        return with(ModRegistry.Blocks.WIRED_MODEM_FULL.get().defaultBlockState(), WiredModemFullBlock.PERIPHERAL_ON, shared);
    }

    private static GuideScene wired() {
        var b = GuideScene.create("networks/wired", "Wired modems and cable",
            ModRegistry.Items.WIRED_MODEM.get(), ModRegistry.Items.CABLE.get(), ModRegistry.Items.WIRED_MODEM_FULL.get())
            .floor(9, 6);
        var pc = at(1, 1, 2);
        var printerPos = at(7, 1, 2);
        var first = at(2, 1, 2);
        var last = at(6, 1, 2);
        var middle = List.of(at(3, 1, 2), at(4, 1, 2), at(5, 1, 2));
        var network = new HashSet<BlockPos>(middle);
        network.add(first);
        network.add(last);

        b.step("A modem on each end");
        b.place(computer(ModRegistry.Blocks.COMPUTER_NORMAL.get(), true), pc);
        b.place(facing(ModRegistry.Blocks.PRINTER.get(), Direction.SOUTH), printerPos);
        b.place(loneModem(Direction.WEST), first);
        b.place(loneModem(Direction.EAST), last);
        b.text("Put a wired modem on the computer and another on the block you want to reach. A modem sticks to the face you click.", 2.15, 1.5, 2.5);
        b.wait(90);

        b.step("Join them with cable");
        var states = new ArrayList<BlockState>();
        for (var pos : middle) states.add(cable(pos, network));
        b.placeEach(middle, states);
        b.set(cableModem(first, network, Direction.WEST, false), first);
        b.set(cableModem(last, network, Direction.EAST, false), last);
        b.text("Cable joins modems into one network. It can run any distance, as long as its chunks are loaded.", 4.5, 1.5, 2.5);
        b.wait(90);

        b.step("Right-click a modem to share its block");
        b.set(cableModem(last, network, Direction.EAST, true), last);
        b.label("printer_0", 7.5, 2.3, 2.5);
        b.text("Right-click the modem on the printer. It turns red and shares the printer with the network, named `printer_0`.", 6.5, 1.5, 2.5);
        b.wait(100);

        b.step("Use it by name");
        b.flow(GuideScene.DATA, pc, first, at(4, 1, 2), last, printerPos);
        b.program("`peripheral.wrap(\"printer_0\")` or `peripheral.find(\"printer\")` gets it, as if it touched the computer.", 1.5, 1.5, 2.5);
        b.wait(100);

        b.step("A full modem shares every side");
        var branch = at(4, 1, 3);
        var full = at(4, 1, 4);
        var grown = new HashSet<BlockPos>(network);
        grown.add(branch);
        grown.add(full);
        b.set(cable(at(4, 1, 2), grown), at(4, 1, 2));
        b.place(cable(branch, grown), branch);
        b.place(fullModem(false), full);
        b.place(facing(Blocks.BARREL, Direction.UP), at(3, 1, 4));
        b.place(facing(ModRegistry.Blocks.MONITOR_NORMAL.get(), Direction.SOUTH), at(5, 1, 4));
        b.wait(10);
        b.set(fullModem(true), full);
        b.text("A full block modem shares every block touching it at once. Right-click it to share them all.", 4.5, 1.5, 4.5);
        b.wait(110);

        b.step("Computers talk over the cable");
        b.program("`modem.transmit(channel, replyChannel, message)` sends to every computer on the network listening on that channel. `rednet` does the same by computer ID.", 1.5, 1.5, 2.5);
        b.wait(100);
        return b.build();
    }

    private static GuideScene wirelessModems() {
        var normal = ModRegistry.Blocks.WIRELESS_MODEM_NORMAL.get();
        var b = GuideScene.create("networks/wireless", "Wireless and ender modems",
            ModRegistry.Items.WIRELESS_MODEM_NORMAL.get(), ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get())
            .floor(12, 5);
        var near = at(1, 1, 2);
        var far = at(10, 1, 2);
        var nearModem = near.above();
        var farModem = far.above();

        b.step("A modem on each computer");
        b.place(computer(ModRegistry.Blocks.COMPUTER_NORMAL.get(), true), near, far);
        b.place(wireless(normal, false), nearModem, farModem);
        b.text("Put a wireless modem on each computer. They reach each other through the air, with no cable.", 1.5, 2.15, 2.5);
        b.wait(80);

        b.step("Send and receive");
        b.set(wireless(normal, true), nearModem, farModem);
        b.flow(GuideScene.DATA, nearModem, at(5, 4, 2), farModem);
        b.program("`rednet.open(\"top\")` turns the modem on. `rednet.send(id, message)` sends to a computer by its ID; `rednet.receive()` waits for a message.", 1.5, 1.5, 2.5);
        b.wait(110);

        b.step("Range grows with height");
        b.measure(new Vec3(1.5, 1.05, 3.4), new Vec3(10.5, 1.05, 3.4), "64 blocks near the ground");
        b.text("A wireless modem reaches 64 blocks up to height 96. Above that its range grows, up to 384 blocks at the top of the world.", 5.5, 1.5, 2.5);
        b.wait(110);

        b.step("Ender modems reach anywhere");
        b.set(wireless(ModRegistry.Blocks.WIRELESS_MODEM_ADVANCED.get(), true), nearModem, farModem);
        b.text("An ender modem reaches any distance, even into other dimensions. Programs use it the same way.", 10.5, 2.15, 2.5);
        b.wait(100);
        return b.build();
    }

    private static GuideScene gps() {
        var modem = wireless(ModRegistry.Blocks.WIRELESS_MODEM_NORMAL.get(), true);
        var b = GuideScene.create("networks/gps", "GPS: finding a position", ModRegistry.Items.WIRELESS_MODEM_NORMAL.get())
            .floor(9, 9);
        var hosts = List.of(at(1, 1, 1), at(7, 1, 1), at(1, 1, 7), at(7, 4, 7));

        b.step("Four computers as GPS hosts");
        b.place(Blocks.STONE_BRICKS.defaultBlockState(), at(7, 1, 7), at(7, 2, 7), at(7, 3, 7));
        for (var host : hosts) {
            b.place(computer(ModRegistry.Blocks.COMPUTER_NORMAL.get(), true), host);
            b.place(modem, host.above());
        }
        b.program("Each one runs `gps host x y z` with its own position. Press F3 to read the coordinates.", 1.5, 1.5, 1.5);
        b.wait(110);

        b.step("Not all at one height");
        b.highlight(at(7, 4, 7));
        b.text("Spread them out, and put at least one higher or lower than the rest, or a position cannot be worked out.", 7.5, 4.5, 7.5);
        b.wait(100);

        b.step("Any computer can find itself");
        var seeker = at(4, 1, 4);
        b.place(facing(ModRegistry.Blocks.TURTLE_NORMAL.get(), Direction.SOUTH), seeker);
        for (var host : hosts) b.flow(GuideScene.DATA, host.above(), seeker);
        b.program("A computer, turtle or pocket computer with a wireless modem in range calls `gps.locate()` and gets back its x, y and z.", 4.5, 1.5, 4.5);
        b.wait(110);
        return b.build();
    }

    private static GuideScene fiber() {
        var block = ModRegistry.Blocks.FIBER_CABLE.get();
        var b = GuideScene.create("networks/fiber", "Fiber cable", ModRegistry.Items.FIBER_CABLE.get())
            .floor(9, 5);
        var pc = at(1, 1, 2);
        var left = at(2, 1, 2);
        var right = at(6, 1, 2);
        var printerPos = at(7, 1, 2);
        var run = List.of(at(3, 1, 2), at(4, 1, 2), at(5, 1, 2));
        var network = new HashSet<BlockPos>(run);
        network.add(left);
        network.add(right);

        b.step("A thin cable for wired networks");
        b.place(computer(ModRegistry.Blocks.COMPUTER_NORMAL.get(), true), pc);
        b.place(fullModem(false), left);
        b.place(fullModem(true), right);
        b.place(facing(ModRegistry.Blocks.PRINTER.get(), Direction.SOUTH), printerPos);
        GuideContent.cable(b, block, run, left, right);
        b.text("Fiber cable joins a wired network just as cable does. Here full modems join it to the computer and the printer.", 4.5, 1.5, 2.5);
        b.wait(90);

        b.step("It lights up with traffic");
        for (var pos : run) b.set(with(connect(block.defaultBlockState(), pos, network), FiberCableBlock.ACTIVE, true), pos);
        b.flow(GuideScene.DATA, pc, left, at(4, 1, 2), right, printerPos);
        b.text("Fiber glows while messages cross it, so you can see a network working.", 4.5, 1.5, 2.5);
        b.wait(100);

        b.step("Measure the traffic");
        b.use(ModRegistry.Items.LOGIC_ANALYZER.get(), "Right-click the fiber", 4.5, 1.6, 2.6);
        b.text("The logic analyzer shows how many messages a second pass through it.", 4.5, 1.5, 2.5);
        b.wait(90);
        return b.build();
    }

    private static GuideScene quantumRelay() {
        var off = ModRegistry.Blocks.QUANTUM_RELAY.get().defaultBlockState();
        var b = GuideScene.create("networks/quantum_relay", "The quantum relay", ModRegistry.Items.QUANTUM_RELAY.get())
            .floor(11, 5);
        var pc = at(1, 1, 2);
        var modemPos = at(2, 1, 2);
        var relay = at(5, 1, 2);
        var far = at(9, 1, 2);

        b.step("Join it to a wired network");
        b.place(computer(ModRegistry.Blocks.COMPUTER_NORMAL.get(), true), pc);
        b.place(fullModem(false), modemPos);
        b.place(off, relay);
        cables(b, List.of(at(3, 1, 2), at(4, 1, 2)), modemPos, relay);
        b.text("Touch the relay to a wired network: with cable, as here, or with a modem.", 5.5, 1.5, 2.5);
        b.wait(90);

        b.step("The whole network goes wireless");
        b.set(with(off, QuantumRelayBlock.ON, true), relay);
        b.place(computer(ModRegistry.Blocks.COMPUTER_NORMAL.get(), true), far);
        b.place(wireless(ModRegistry.Blocks.WIRELESS_MODEM_ADVANCED.get(), true), far.above());
        b.flow(GuideScene.DATA, pc, modemPos, at(4, 1, 2), relay, at(7, 3, 2), far.above());
        b.text("Messages sent on the cable go out to every wireless and ender modem, in every dimension, and theirs come back onto the cable. It works like one ender modem the whole network shares.", 5.5, 1.5, 2.5);
        b.wait(120);

        b.step("Turn it on and off");
        b.program("`setEnabled(false)` stops it and `isEnabled()` says whether it is on. `getStats()` counts the messages it has passed.", 5.5, 1.5, 2.5);
        b.wait(90);

        b.step("No echoes");
        b.text("A message is relayed once at most, so two relays never bounce messages back and forth.", 5.5, 1.5, 2.5);
        b.wait(80);
        return b.build();
    }

    private static GuideScene redstoneRelay() {
        var b = GuideScene.create("networks/redstone_relay", "The redstone relay", ModRegistry.Items.REDSTONE_RELAY.get())
            .floor(10, 5);
        var pc = at(1, 1, 2);
        var relay = at(7, 1, 2);
        var lampPos = at(7, 2, 2);
        var leverPos = at(8, 1, 2);
        var lamp = Blocks.REDSTONE_LAMP.defaultBlockState();
        var lever = Blocks.LEVER.defaultBlockState()
            .setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL)
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
            .setValue(BlockStateProperties.POWERED, true);

        b.step("Six redstone sides, far from the computer");
        b.place(computer(ModRegistry.Blocks.COMPUTER_NORMAL.get(), true), pc);
        b.place(facing(ModRegistry.Blocks.REDSTONE_RELAY.get(), Direction.SOUTH), relay);
        wire(b, List.of(at(2, 1, 2), at(3, 1, 2), at(4, 1, 2), at(5, 1, 2), at(6, 1, 2)), Direction.WEST, Direction.EAST, true);
        b.text("A redstone relay gives a computer six more redstone sides, anywhere on its wired network. Put a wired modem on it and right-click the modem.", 7.5, 1.5, 2.5);
        b.wait(100);

        b.step("Power a side");
        b.place(lamp, lampPos);
        b.wait(10);
        b.set(with(lamp, BlockStateProperties.LIT, true), lampPos);
        b.flow(GuideScene.DATA, pc, at(4, 1, 2), at(6, 1, 2), relay);
        b.program("`relay.setOutput(\"top\", true)` powers its top, just as `redstone.setOutput` does on a computer. `setAnalogOutput` sets a strength from 0 to 15.", 7.5, 2.5, 2.5);
        b.wait(100);

        b.step("Read a side");
        b.place(lever, leverPos);
        b.program("`relay.getInput(side)` reads a side, and the computer gets a `redstone` event when an input changes.", 8.5, 1.5, 2.5);
        b.wait(100);

        b.step("As many as you need");
        b.label("redstone_relay_0", 7.5, 3.4, 2.5);
        b.text("Each relay has its own name on the network, such as `redstone_relay_0`, so one computer can run many.", 7.5, 1.5, 2.5);
        b.wait(80);
        return b.build();
    }
}
