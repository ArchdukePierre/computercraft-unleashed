// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide.scenes;

import dan200.computercraft.client.guide.GuideScene;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.computer.blocks.ComputerBlock;
import dan200.computercraft.shared.computer.core.ComputerState;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.ar.ArControllerBlock;
import dan200.computercraft.shared.unleashed.physics.FieldGeneratorBlock;
import dan200.computercraft.shared.unleashed.physics.ParticleColliderBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumItemTeleporterBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumLinkBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumProcessorBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumTeleporterBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dan200.computercraft.client.guide.GuideScene.at;
import static dan200.computercraft.client.guide.scenes.GuideContent.facing;
import static dan200.computercraft.client.guide.scenes.GuideContent.with;

final class QuantumScenes {
    static final List<Supplier<? extends ItemLike>> ITEMS = List.of(
        UnleashedRegistry.Items.QUANTUM_PROCESSOR, UnleashedRegistry.Items.QUANTUM_LINK, UnleashedRegistry.Items.ENTANGLED_CRYSTAL,
        UnleashedRegistry.Items.PARTICLE_COLLIDER, UnleashedRegistry.Items.BEAM_PIPE, UnleashedRegistry.Items.EXOTIC_MATTER,
        UnleashedRegistry.Items.FIELD_GENERATOR, UnleashedRegistry.Items.AR_CONTROLLER, UnleashedRegistry.Items.AR_LENS,
        UnleashedRegistry.Items.QUANTUM_TELEPORTER, UnleashedRegistry.Items.QUANTUM_ITEM_TELEPORTER
    );

    private QuantumScenes() {
    }

    static void register(Consumer<GuideScene> out) {
        out.accept(processor());
        out.accept(link());
        out.accept(teleporter());
        out.accept(itemTeleporter());
        out.accept(collider());
        out.accept(fieldGenerator());
        out.accept(ar());
    }

    private static BlockState computerOn() {
        return with(facing(ModRegistry.Blocks.COMPUTER_ADVANCED.get(), Direction.SOUTH), ComputerBlock.STATE, ComputerState.ON);
    }

    private static GuideScene link() {
        var b = GuideScene.create("quantum_link/pair", "Quantum links",
            UnleashedRegistry.Blocks.QUANTUM_LINK.get(), UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get())
            .floor(11, 5);
        var off = UnleashedRegistry.Blocks.QUANTUM_LINK.get().defaultBlockState();
        var on = with(off, QuantumLinkBlock.LINKED, true);
        var a = at(1, 1, 2);
        var z = at(9, 1, 2);

        b.step("Make a pair of crystals");
        b.place(off, a, z);
        b.place(computerOn(), at(1, 1, 1), at(9, 1, 1));
        b.text("Craft two amethyst shards, an ender pearl and exotic matter into two entangled crystals. They only work as a pair.");
        b.wait(80);

        b.step("One crystal in each link");
        b.use(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get(), "Right-click to put in", 1.5, 1.6, 2.9);
        b.use(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get(), "Right-click to put in", 9.5, 1.6, 2.9);
        b.wait(30);
        b.set(on, a, z);
        b.flow(GuideScene.DATA, a, at(1, 3, 2), at(5, 4, 2), at(9, 3, 2), z);
        b.text("The two links now reach each other anywhere, even in another dimension. Distance makes no difference.", 5.5, 4.0, 2.5);
        b.wait(100);

        b.step("Send messages");
        b.program("`send(message)` arrives at the other link's computers as a `quantum_message` event.", 1.5, 1.5, 2.5);
        b.wait(90);

        b.step("Send items and power");
        b.program("`transferItems(limit)` sends the items in its slots. `transferEnergy(amount)` sends power, and nine tenths of it arrive.", 9.5, 1.5, 2.5);
        b.wait(100);
        return b.build();
    }

    private static List<BlockPos> ring(int x0, int z0, int width, int depth) {
        var out = new ArrayList<BlockPos>();
        for (var x = x0; x < x0 + width; x++) out.add(at(x, 1, z0));
        for (var z = z0 + 1; z < z0 + depth; z++) out.add(at(x0 + width - 1, 1, z));
        for (var x = x0 + width - 2; x >= x0; x--) out.add(at(x, 1, z0 + depth - 1));
        for (var z = z0 + depth - 2; z > z0; z--) out.add(at(x0, 1, z));
        return out;
    }

    private static BlockState teleporter(boolean linked) {
        return with(UnleashedRegistry.Blocks.QUANTUM_TELEPORTER.get().defaultBlockState(), QuantumTeleporterBlock.LINKED, linked);
    }

    private static BlockState itemTeleporter(boolean linked) {
        return with(facing(UnleashedRegistry.Blocks.QUANTUM_ITEM_TELEPORTER.get(), Direction.SOUTH), QuantumItemTeleporterBlock.LINKED, linked);
    }

    private static GuideScene teleporter() {
        var b = GuideScene.create("quantum/teleporter", "Quantum teleporters",
            UnleashedRegistry.Blocks.QUANTUM_TELEPORTER.get(), UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get())
            .floor(11, 5);
        var a = at(1, 1, 2);
        var z = at(9, 1, 2);
        var panel = UnleashedRegistry.Blocks.PHOTOVOLTAIC_PANEL.get().defaultBlockState();

        b.step("Two teleporters, one pair");
        b.place(teleporter(false), a, z);
        b.place(panel, at(1, 1, 1), at(9, 1, 1));
        b.text("Build two Quantum Teleporters, as far apart as you like, even in different dimensions. Each needs power, from a solar panel or any generator.", 5.5, 1.5, 2.5);
        b.wait(100);

        b.step("One crystal in each");
        b.use(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get(), "Right-click to put in", 1.5, 1.6, 2.9);
        b.use(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get(), "Right-click to put in", 9.5, 1.6, 2.9);
        b.wait(30);
        b.set(teleporter(true), a, z);
        b.flow(GuideScene.DATA, a, at(1, 3, 2), at(5, 4, 2), at(9, 3, 2), z);
        b.text("Put one crystal of an entangled pair in each. Their emitters light up: they are linked.", 5.5, 4.0, 2.5);
        b.wait(90);

        b.step("Stand on it");
        b.place(Blocks.PLAYER_HEAD.defaultBlockState(), at(1, 2, 2));
        b.label("You", 1.5, 2.8, 2.5);
        b.text("Stand on one. Rings of light climb around you for two seconds, then you go. Sneak to stay where you are.", 1.5, 2.2, 2.5);
        b.wait(110);

        b.step("Arrive on the other");
        b.remove(at(1, 2, 2));
        b.wait(5);
        b.place(Blocks.PLAYER_HEAD.defaultBlockState(), at(9, 2, 2));
        b.label("You", 9.5, 2.8, 2.5);
        b.text("You arrive on the other teleporter in a flash of light, wherever it is. Animals, mobs and dropped items travel too.", 9.5, 2.2, 2.5);
        b.wait(110);

        b.step("What a trip costs");
        b.text("A trip costs 1,000 FE plus 1 FE a block, or 20,000 FE to another dimension. Teleporters keep their chunks loaded, so the far one is always ready.", 5.5, 1.5, 2.5);
        b.wait(100);

        b.step("Programs");
        b.program("`teleporter.getCost()` and `teleporter.getPartner()` say where it goes and what a trip costs. A `quantum_teleport` event says who left and who arrived.", 1.5, 1.5, 2.5);
        b.wait(100);
        return b.build();
    }

    private static GuideScene itemTeleporter() {
        var b = GuideScene.create("quantum/item_teleporter", "Quantum item teleporters",
            UnleashedRegistry.Blocks.QUANTUM_ITEM_TELEPORTER.get(), UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get())
            .floor(11, 5);
        var a = at(2, 1, 2);
        var z = at(8, 1, 2);
        var hopper = at(2, 2, 2);
        var input = at(2, 3, 2);
        var output = at(8, 1, 1);
        var chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);

        b.step("A linked pair");
        b.place(itemTeleporter(true), a, z);
        b.text("Put one crystal of an entangled pair in each Quantum Item Teleporter, as with the big teleporters.", 5.0, 1.5, 2.5);
        b.wait(90);

        b.step("Feed one");
        b.place(Blocks.HOPPER.defaultBlockState(), hopper);
        b.place(chest, input);
        b.flow(0xFFC9B08A, input, hopper, a);
        b.text("Feed items into one: a hopper, a pipe, or right-click it with a stack.", 2.5, 1.5, 2.5);
        b.wait(100);

        b.step("Out of the other");
        b.place(chest, output);
        b.flow(0xFFC9B08A, a, at(5, 3, 2), z, output);
        b.text("They arrive in the other and go into the container behind it, at any distance and in any dimension. Both ways work at once.", 8.5, 1.5, 2.5);
        b.wait(110);

        b.step("What it costs");
        b.text("Each item costs 10 FE, or 100 FE to another dimension. A hopper under a teleporter can take what arrives, too.");
        b.program("`getSent()` and `getReceived()` count the items, and a `quantum_items` event comes with each batch.", 2.5, 1.5, 2.5);
        b.wait(100);
        return b.build();
    }

    private static GuideScene collider() {
        var b = GuideScene.create("collider/ring", "The particle collider",
            UnleashedRegistry.Blocks.PARTICLE_COLLIDER.get(), UnleashedRegistry.Blocks.BEAM_PIPE.get(), UnleashedRegistry.Items.EXOTIC_MATTER.get())
            .floor(6, 5, Blocks.GRAY_CONCRETE.defaultBlockState())
            .view(-30, 40);
        var collider = at(1, 1, 1);
        var off = facing(UnleashedRegistry.Blocks.PARTICLE_COLLIDER.get(), Direction.SOUTH);
        var pipe = UnleashedRegistry.Blocks.BEAM_PIPE.get().defaultBlockState();
        List<BlockPos> last = List.of();
        List<BlockPos> beam = List.of();
        int[][] sizes = { { 4, 3 }, { 7, 6 }, { 22, 21 } };
        String[] steps = { "A closed ring of beam pipe", "Each pipe adds 0.25 TeV", "20 TeV makes exotic matter" };
        String[] notes = {
            "The pipe leaves the collider on one side and comes back on another: one closed loop with no branches, at least 8 pipes long.",
            "Each pipe lets the beam reach 0.25 TeV more. Above 5 TeV a target can turn into something new.",
            "From 20 TeV the collider can make exotic matter, more often the higher the energy. That takes a ring of 80 pipes.",
        };
        b.place(off, collider);
        for (var i = 0; i < sizes.length; i++) {
            b.step(steps[i]);
            if (!last.isEmpty()) b.remove(last);
            b.resize(sizes[i][0] + 2, sizes[i][1] + 2);
            var loop = ring(1, 1, sizes[i][0], sizes[i][1]);
            var pipes = loop.subList(1, loop.size());
            var network = new HashSet<BlockPos>(loop);
            var states = new ArrayList<BlockState>();
            for (var pos : pipes) states.add(GuideContent.connect(pipe, pos, network));
            b.placeEach(pipes, states);
            var path = new ArrayList<BlockPos>(loop);
            path.add(collider);
            b.flow(GuideScene.DATA, path.toArray(BlockPos[]::new));
            b.label(pipes.size() + " pipes: up to " + (pipes.size() / 4.0) + " TeV", sizes[i][0] / 2.0 + 1, 2.2, 1.5);
            b.text(notes[i], 1.5, 1.5, 1.5);
            b.wait(100);
            last = pipes;
            beam = path;
        }

        b.step("Fire the beam");
        b.set(with(off, ParticleColliderBlock.ACTIVE, true), collider);
        b.flow(GuideScene.POWER, beam.toArray(BlockPos[]::new));
        b.program("Put a target item in the collider, `setBeamEnergy(tev)`, then `collide()`. It fires after two seconds and sends a `collision` event with what it made.", 1.5, 1.5, 1.5);
        b.warn("Each collision costs the beam energy squared times 1,000 FE: 400,000 FE at 20 TeV.", 1.5, 1.2, 1.5);
        b.wait(110);
        return b.build();
    }

    private static GuideScene fieldGenerator() {
        var b = GuideScene.create("field_generator/modes", "The field generator", UnleashedRegistry.Blocks.FIELD_GENERATOR.get())
            .floor(9, 9);
        var pos = at(4, 1, 4);
        var off = UnleashedRegistry.Blocks.FIELD_GENERATOR.get().defaultBlockState();

        b.step("A sphere of force");
        b.place(off, pos);
        b.place(computerOn(), at(3, 1, 4));
        b.place(facing(UnleashedRegistry.Blocks.CAPACITOR_BANK.get(), Direction.WEST), at(5, 1, 4));
        b.flow(GuideScene.POWER, at(5, 1, 4), pos);
        b.text("The field generator makes a sphere of force around itself, run by a program.", 4.5, 1.5, 4.5);
        b.wait(80);

        b.step("Modes");
        b.set(with(off, FieldGeneratorBlock.ACTIVE, true), pos);
        b.highlight(at(2, 1, 2), at(6, 3, 6), GuideScene.DATA);
        b.program("`setMode(\"attract\")`, `\"repel\"`, `\"levitate\"`, `\"stasis\"`, `\"barrier\"` or `\"off\"`.", 4.5, 1.5, 4.5);
        b.wait(90);

        b.step("Radius and cost");
        b.hide();
        b.highlight(at(1, 1, 1), at(7, 4, 7), GuideScene.DATA);
        b.program("`setRadius(1 to 8)` and `setStrength(0 to 1)`.", 4.5, 1.5, 4.5);
        b.warn("Its power use grows with the cube of the radius: twice the radius costs eight times as much. `getCost()` says how much.", 7.5, 2.5, 7.5);
        b.wait(100);

        b.step("What it touches");
        b.program("`setTargets(items, mobs, players)` picks what the field acts on. Players are left alone unless you ask. `getEntities()` lists what is inside.", 4.5, 1.5, 4.5);
        b.warn("When it runs out of power the field drops, with a `field_failed` event.", 5.5, 1.5, 4.5);
        b.wait(100);
        return b.build();
    }

    private static GuideScene ar() {
        var b = GuideScene.create("ar/controller", "AR: drawing over your view",
            UnleashedRegistry.Blocks.AR_CONTROLLER.get(), UnleashedRegistry.Items.AR_LENS.get())
            .floor(6, 5);
        var pos = at(2, 1, 2);
        var off = UnleashedRegistry.Blocks.AR_CONTROLLER.get().defaultBlockState();

        b.step("Link a lens");
        b.place(computerOn(), at(1, 1, 2));
        b.place(off, pos);
        b.use(UnleashedRegistry.Items.AR_LENS.get(), "Use the lens on it to link", 2.5, 1.5, 2.0);
        b.text("Use an AR lens on the controller to link it, then wear the lens. It works anywhere on the server.", 2.5, 1.5, 2.5);
        b.wait(90);

        b.step("Draw from a program");
        b.set(with(off, ArControllerBlock.ON, true), pos);
        b.program("`addText`, `addRect`, `addLine` and `addBar` draw on a 480 by 270 canvas, 0, 0 at the top left. Each returns an id.", 2.5, 1.5, 2.5);
        b.program("Change an element later with `setText`, `setValue`, `setColour` or `move`, by its id.", 1.5, 1.5, 2.5);
        b.wait(100);

        b.step("Who is watching");
        b.program("`getPlayers()` lists who wears a linked lens. An `ar_viewer` event comes when someone puts one on or takes it off.", 2.5, 1.5, 2.5);
        b.wait(90);
        return b.build();
    }

    private static GuideScene processor() {
        var b = GuideScene.create("quantum_processor/setup", "Setting up a quantum processor", UnleashedRegistry.Blocks.QUANTUM_PROCESSOR.get())
            .floor(7, 6);
        var computer = at(2, 1, 2);
        var processor = at(3, 1, 2);
        var capacitor = at(4, 1, 2);
        var processorOff = facing(UnleashedRegistry.Blocks.QUANTUM_PROCESSOR.get(), Direction.SOUTH);

        b.step("Put it against a computer");
        b.place(with(facing(ModRegistry.Blocks.COMPUTER_ADVANCED.get(), Direction.SOUTH), ComputerBlock.STATE, ComputerState.ON), computer);
        b.place(processorOff, processor);
        b.text("Place the quantum processor against a computer. The computer finds it as `quantum_processor`.", 3.5, 1.5, 2.5);
        b.wait(70);

        b.step("Give it power");
        b.place(facing(UnleashedRegistry.Blocks.CAPACITOR_BANK.get(), Direction.WEST), capacitor);
        var panel = UnleashedRegistry.Blocks.PHOTOVOLTAIC_PANEL.get().defaultBlockState();
        b.place(panel, at(4, 2, 2), at(5, 1, 2), at(4, 1, 3), at(4, 1, 1));
        b.flow(GuideScene.POWER, at(5, 1, 2), capacitor, processor);
        b.flow(GuideScene.POWER, at(4, 2, 2), capacitor);
        b.text("Every gate costs 20 FE. Solar panels charge a capacitor bank, and the bank's front feeds the processor.", 4.5, 1.5, 2.5);
        b.warn("A solar panel does not pass power through another panel. Each one must touch the bank, the processor or a cable.", 5.5, 1.5, 2.5);
        b.wait(100);

        b.step("Run gates from a program");
        b.set(with(processorOff, QuantumProcessorBlock.ON, true), processor);
        b.terminal(2.5, 1.9, 2.0, "> python bell.py", "00", "11", "11", "00");
        b.program("`reset(2)` makes two qubits, `h(0)` and `cnot(0, 1)` entangle them, and `measureAll()` reads both.", 3.5, 1.5, 2.5);
        b.wait(110);

        b.step("What it is for");
        b.text("Entangled qubits always agree: every run gives 00 or 11, never 01 or 10.");
        b.program("`random(bits)` gives true random numbers. `getProbabilities()` shows the odds before you measure.", 3.5, 1.5, 2.5);
        b.wait(100);
        return b.build();
    }
}
