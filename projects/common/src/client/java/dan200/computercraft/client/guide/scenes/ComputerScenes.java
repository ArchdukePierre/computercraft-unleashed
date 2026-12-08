// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide.scenes;

import dan200.computercraft.client.guide.GuideScene;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.computer.blocks.ComputerBlock;
import dan200.computercraft.shared.computer.core.ComputerState;
import dan200.computercraft.shared.nextgen.dock.TurtleDockBlock;
import dan200.computercraft.shared.nextgen.holo.HoloprojectorBlock;
import dan200.computercraft.shared.peripheral.diskdrive.DiskDriveBlock;
import dan200.computercraft.shared.peripheral.diskdrive.DiskDriveState;
import dan200.computercraft.shared.peripheral.modem.wireless.WirelessModemBlock;
import dan200.computercraft.shared.peripheral.monitor.MonitorBlock;
import dan200.computercraft.shared.peripheral.monitor.MonitorEdgeState;
import dan200.computercraft.shared.peripheral.printer.PrinterBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dan200.computercraft.client.guide.GuideScene.at;
import static dan200.computercraft.client.guide.scenes.GuideContent.facing;
import static dan200.computercraft.client.guide.scenes.GuideContent.with;

final class ComputerScenes {
    static final List<Supplier<? extends ItemLike>> ITEMS = List.of(
        ModRegistry.Items.COMPUTER_NORMAL,
        ModRegistry.Items.COMPUTER_ADVANCED,
        ModRegistry.Items.COMPUTER_COMMAND,
        ModRegistry.Items.TURTLE_NORMAL,
        ModRegistry.Items.TURTLE_ADVANCED,
        ModRegistry.Items.POCKET_COMPUTER_NORMAL,
        ModRegistry.Items.POCKET_COMPUTER_ADVANCED,
        ModRegistry.Items.MONITOR_NORMAL,
        ModRegistry.Items.MONITOR_ADVANCED,
        ModRegistry.Items.DISK_DRIVE,
        ModRegistry.Items.DISK,
        ModRegistry.Items.PRINTER,
        ModRegistry.Items.SPEAKER,
        ModRegistry.Items.CODE_TABLET,
        ModRegistry.Items.LOGIC_ANALYZER,
        ModRegistry.Items.TURTLE_DOCK,
        ModRegistry.Items.HOLOPROJECTOR
    );

    private static final int FUEL = 0xFFE0A040;

    private static final int WALL_X = 1;
    private static final int WALL_Z = 2;

    private ComputerScenes() {
    }

    static void register(Consumer<GuideScene> out) {
        out.accept(computers());
        out.accept(sharing());
        out.accept(turtles());
        out.accept(pocket());
        out.accept(monitors());
        out.accept(diskDrive());
        out.accept(printer());
        out.accept(speaker());
        out.accept(codeTablet());
        out.accept(logicAnalyzer());
        out.accept(turtleDock());
        out.accept(holoprojector());
    }

    static BlockState computer(Block block, boolean on) {
        return with(facing(block, Direction.SOUTH), ComputerBlock.STATE, on ? ComputerState.ON : ComputerState.OFF);
    }

    static BlockState wireless(Block block, boolean on) {
        return with(facing(block, Direction.DOWN), WirelessModemBlock.ON, on);
    }

    private static BlockState lamp(boolean lit) {
        return with(Blocks.REDSTONE_LAMP.defaultBlockState(), BlockStateProperties.LIT, lit);
    }

    private static Block normalComputer() {
        return ModRegistry.Blocks.COMPUTER_NORMAL.get();
    }

    private static GuideScene computers() {
        var normal = normalComputer();
        var b = GuideScene.create("computers/basics", "Computers",
            ModRegistry.Items.COMPUTER_NORMAL.get(), ModRegistry.Items.COMPUTER_ADVANCED.get(), ModRegistry.Items.COMPUTER_COMMAND.get())
            .floor(7, 5);
        var pos = at(3, 1, 2);

        b.step("Place it and right-click it");
        b.place(computer(normal, false), pos);
        b.wait(10);
        b.set(computer(normal, true), pos);
        b.terminal(3.5, 2.4, 2.5, "> _");
        b.text("Right-click a computer to open its screen. Type a program's name and press Enter to run it.", 3.5, 1.5, 2.5);
        b.wait(90);

        b.step("Programs in many languages");
        b.terminal(3.5, 2.4, 2.5, "> edit hello.py", "> hello.py", "Hello!");
        b.text("Programs can be Lua, Python, Ruby, Rust, Go, Java, C#, C or C++. A file runs in the language its name ends with: hello.py runs as Python.", 3.5, 1.5, 2.5);
        b.text("`edit` and a file name opens the editor. Hold Ctrl+T to stop a program, Ctrl+R to restart, Ctrl+S to shut down.");
        b.wait(120);

        b.step("A startup file runs when it starts");
        b.terminal(3.5, 2.4, 2.5, "> edit startup.lua");
        b.program("A file named `startup.lua` runs each time the computer starts, and `shell.run` in it can start programs in the other languages. A computer that was on starts again when its chunk loads.", 3.5, 1.5, 2.5);
        b.wait(110);

        b.step("Blocks on its sides");
        var right = at(2, 1, 2);
        var left = at(4, 1, 2);
        var top = at(3, 2, 2);
        b.place(facing(ModRegistry.Blocks.DISK_DRIVE.get(), Direction.SOUTH), right);
        b.place(facing(ModRegistry.Blocks.MONITOR_NORMAL.get(), Direction.SOUTH), left);
        b.place(facing(ModRegistry.Blocks.SPEAKER.get(), Direction.SOUTH), top);
        b.label("right", 2.5, 2.2, 2.5);
        b.label("left", 4.5, 2.2, 2.5);
        b.label("top", 3.5, 3.2, 2.5);
        b.program("A block on any side is a peripheral. `peripheral.find(\"monitor\")` finds one by its type; `peripheral.wrap(\"left\")` takes the one on a side.", 3.5, 1.5, 2.5);
        b.text("Sides are named as the computer sees them, looking out of its screen.");
        b.wait(110);

        b.step("Redstone on every side");
        b.remove(right);
        b.place(lamp(false), right);
        b.wait(20);
        b.set(lamp(true), right);
        b.program("`redstone.setOutput(\"right\", true)` powers a side. `redstone.getInput(side)` reads one, and a `redstone` event comes when an input changes.", 2.5, 1.5, 2.5);
        b.wait(100);

        b.step("Normal, advanced and command");
        b.remove(right, left, top);
        b.place(computer(ModRegistry.Blocks.COMPUTER_COMMAND.get(), true), at(1, 1, 2));
        b.place(computer(ModRegistry.Blocks.COMPUTER_ADVANCED.get(), true), at(5, 1, 2));
        b.label("Command", 1.5, 2.2, 2.5);
        b.label("Normal", 3.5, 2.2, 2.5);
        b.label("Advanced", 5.5, 2.2, 2.5);
        b.text("Advanced computers have a colour screen and take mouse clicks.", 5.5, 1.5, 2.5);
        b.text("Command computers run game commands with `commands.exec`. Only operators in creative mode can use one, and they cannot be crafted.", 1.5, 1.5, 2.5);
        b.wait(120);
        return b.build();
    }

    private static BlockState player() {
        return Blocks.PLAYER_HEAD.defaultBlockState();
    }

    private static GuideScene sharing() {
        var advanced = ModRegistry.Blocks.COMPUTER_ADVANCED.get();
        var b = GuideScene.create("computers/sharing", "Sharing a computer", ModRegistry.Items.COMPUTER_ADVANCED.get())
            .floor(9, 5);
        var pos = at(4, 1, 2);
        var you = at(2, 1, 3);
        var friend = at(6, 1, 3);
        var watcher = at(7, 1, 1);

        b.step("Yours until you share it");
        b.place(computer(advanced, true), pos);
        b.place(player(), you);
        b.label("You", 2.5, 1.8, 3.5);
        b.terminal(4.5, 2.4, 2.5, "-- farm.lua", "while true do", "  harvest()", "  sleep(60)", "end");
        b.text("A computer you place is yours. Other players cannot use it or read its files until you share it.", 4.5, 1.5, 2.5);
        b.wait(110);

        b.step("Add a friend");
        b.place(player(), friend);
        b.label("Friend", 6.5, 1.8, 3.5);
        b.flow(GuideScene.DATA, friend, at(5, 1, 2), pos);
        b.text("Open the Sharing app on its home screen and choose Add a friend. It lists the players in the world now: click one. A friend uses the computer and edits its files, as you do.", 6.5, 1.5, 3.5);
        b.wait(130);

        b.step("A password to watch");
        b.place(player(), watcher);
        b.label("Knows the password", 7.5, 1.8, 1.5);
        b.text("Set a password, and players who type it can watch: they see the screen live and can read every file, but cannot type or change anything. A new password locks them out.", 7.5, 1.5, 1.5);
        b.wait(140);

        b.step("Open to everyone");
        b.highlight(pos);
        b.text("For a shop or a public terminal, switch on Anyone can use this computer. Everyone can use its screen; its files stay yours and your friends'.", 4.5, 1.5, 2.5);
        b.text("Operators can always use any computer. A server can turn private computers off with private_computers in its config.");
        b.wait(120);
        return b.build();
    }

    private static GuideScene turtles() {
        var normal = ModRegistry.Blocks.TURTLE_NORMAL.get();
        var b = GuideScene.create("computers/turtles", "Turtles",
            ModRegistry.Items.TURTLE_NORMAL.get(), ModRegistry.Items.TURTLE_ADVANCED.get())
            .floor(7, 5);
        var turtle = facing(normal, Direction.EAST);

        b.step("A computer that moves");
        b.place(turtle, at(1, 1, 2));
        b.text("A turtle is a computer that moves, digs, builds and carries 16 slots of items. Right-click it for its screen and inventory.", 1.5, 1.5, 2.5);
        b.wait(90);

        b.step("Give it fuel");
        b.use(Items.COAL, "Put fuel in its inventory", 1.5, 1.6, 2.6);
        b.program("Moving uses fuel. `turtle.refuel()` burns fuel from the selected slot, and `turtle.getFuelLevel()` says how much is left.", 1.5, 1.5, 2.5);
        b.text("One coal is 80 moves. A turtle holds up to 20,000 fuel.");
        b.wait(100);

        b.step("Move and turn");
        b.program("`turtle.forward()`, `back()`, `up()` and `down()` move it one block. `turnLeft()` and `turnRight()` turn it on the spot.", 2.5, 1.5, 2.5);
        b.remove(at(1, 1, 2));
        b.place(turtle, at(2, 1, 2));
        b.wait(12);
        b.remove(at(2, 1, 2));
        b.place(turtle, at(3, 1, 2));
        b.wait(70);

        b.step("Tools let it dig");
        b.place(Blocks.STONE.defaultBlockState(), at(4, 1, 2), at(4, 2, 2));
        b.use(Items.DIAMOND_PICKAXE, "Craft it with a diamond pickaxe", 3.5, 2.3, 2.5);
        b.program("With a pickaxe, `turtle.dig()` mines the block in front, and `digUp()` and `digDown()` the ones above and below. `turtle.detect()` says if a block is there.", 3.5, 1.5, 2.5);
        b.wait(40);
        b.remove(at(4, 1, 2));
        b.wait(10);
        b.remove(at(3, 1, 2));
        b.place(turtle, at(4, 1, 2));
        b.wait(60);

        b.step("Two upgrades, one on each side");
        b.text("An upgrade can be a tool, a wireless or ender modem, a crafting table or a speaker. Craft it onto the turtle, or swap upgrades from a program with `turtle.equipLeft()` and `equipRight()`.", 4.5, 1.5, 2.5);
        b.wait(110);

        b.step("Advanced turtles");
        b.place(facing(ModRegistry.Blocks.TURTLE_ADVANCED.get(), Direction.EAST), at(2, 1, 3));
        b.text("An advanced turtle has a colour screen, takes mouse clicks and holds up to 100,000 fuel.", 2.5, 1.5, 3.5);
        b.wait(90);
        return b.build();
    }

    private static GuideScene pocket() {
        var normal = ModRegistry.Items.POCKET_COMPUTER_NORMAL.get();
        var b = GuideScene.create("computers/pocket", "Pocket computers", normal, ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            .floor(4, 5);
        var home = at(6, 1, 2);
        var modem = at(6, 2, 2);
        var lampPos = at(7, 1, 2);

        b.step("A computer you carry");
        b.use(normal, "Right-click to open it", 2.0, 1.6, 2.5);
        b.text("A pocket computer is a computer in your hand. Right-click with it to open its screen. It runs the same programs as any computer.", 2.0, 1.5, 2.5);
        b.wait(90);

        b.step("Give it an upgrade");
        b.place(Blocks.CRAFTING_TABLE.defaultBlockState(), at(2, 1, 2));
        b.use(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get(), "Craft it with a wireless modem", 2.5, 2.4, 2.5);
        b.text("Craft a pocket computer with a wireless modem, an ender modem or a speaker to give it that upgrade.", 2.5, 1.5, 2.5);
        b.wait(90);

        b.step("Talk to a computer at home");
        b.remove(at(2, 1, 2));
        b.resize(9, 5);
        b.place(computer(normalComputer(), true), home);
        b.place(wireless(ModRegistry.Blocks.WIRELESS_MODEM_NORMAL.get(), true), modem);
        b.place(lamp(false), lampPos);
        b.use(normal, "Send a message", 2.0, 1.6, 2.5);
        b.flow(GuideScene.DATA, at(2, 1, 2), at(4, 3, 2), modem);
        b.wait(20);
        b.set(lamp(true), lampPos);
        b.program("With a modem, `rednet.send(id, message)` reaches a computer by its ID. At home, `rednet.receive()` gets the message and the computer acts on it.", 6.5, 1.5, 2.5);
        b.wait(110);

        b.step("Advanced pocket computers");
        b.use(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(), "Colour and mouse", 2.0, 1.6, 2.5);
        b.text("An advanced pocket computer has a colour screen and takes mouse clicks.", 2.0, 1.5, 2.5);
        b.wait(80);
        return b.build();
    }

    private static BlockState monitor(Block block, int x, int y, int width, int height) {
        return facing(block, Direction.SOUTH).setValue(MonitorBlock.STATE,
            MonitorEdgeState.fromConnections(y < height - 1, y > 0, x > 0, x < width - 1));
    }

    private static void growWall(GuideScene.Builder b, Block block, int width, int height, int oldWidth, int oldHeight) {
        var positions = new ArrayList<BlockPos>();
        var states = new ArrayList<BlockState>();
        var rejoin = new LinkedHashMap<BlockState, List<BlockPos>>();
        for (var y = 0; y < height; y++) {
            for (var x = 0; x < width; x++) {
                var pos = at(WALL_X + x, 1 + y, WALL_Z);
                var state = monitor(block, x, y, width, height);
                if (x < oldWidth && y < oldHeight) {
                    rejoin.computeIfAbsent(state, k -> new ArrayList<>()).add(pos);
                } else {
                    positions.add(pos);
                    states.add(state);
                }
            }
        }
        b.placeEach(positions, states);
        for (var entry : rejoin.entrySet()) b.set(entry.getKey(), entry.getValue().toArray(BlockPos[]::new));
    }

    private static void setWall(GuideScene.Builder b, Block block, int width, int height) {
        var groups = new LinkedHashMap<BlockState, List<BlockPos>>();
        for (var y = 0; y < height; y++) {
            for (var x = 0; x < width; x++) {
                groups.computeIfAbsent(monitor(block, x, y, width, height), k -> new ArrayList<>()).add(at(WALL_X + x, 1 + y, WALL_Z));
            }
        }
        for (var entry : groups.entrySet()) b.set(entry.getKey(), entry.getValue().toArray(BlockPos[]::new));
    }

    private static GuideScene monitors() {
        var normal = ModRegistry.Blocks.MONITOR_NORMAL.get();
        var b = GuideScene.create("computers/monitors", "Monitors",
            ModRegistry.Items.MONITOR_NORMAL.get(), ModRegistry.Items.MONITOR_ADVANCED.get())
            .floor(3, 5);

        b.step("One monitor");
        b.place(computer(normalComputer(), true), at(WALL_X - 1, 1, WALL_Z));
        b.place(monitor(normal, 0, 0, 1, 1), at(WALL_X, 1, WALL_Z));
        b.terminal(1.5, 1.6, 3.1, "Hello");
        b.program("Put a monitor beside a computer. `peripheral.find(\"monitor\")` gets it; `write`, `setCursorPos` and `clear` work as on the computer's own screen.", 1.5, 1.5, 3.0);
        b.text("`monitor left` and a program's name runs that program with its screen on the monitor.");
        b.wait(110);

        b.step("Monitors join into one screen");
        b.resize(5, 5);
        growWall(b, normal, 3, 2, 1, 1);
        b.label("3 by 2", 2.5, 3.3, 2.5);
        b.text("Monitors of one kind placed side by side join into one bigger screen. The text stays the same size, so more of it fits.", 2.5, 1.5, 3.0);
        b.wait(100);

        b.step("Up to 8 by 6");
        b.resize(10, 5);
        growWall(b, normal, 8, 6, 3, 2);
        b.label("8 by 6, the largest", 5.0, 7.3, 2.5);
        b.program("`setTextScale(scale)` from 0.5 to 5 makes the text smaller or larger. `getSize()` says how many characters fit.", 5.0, 3.5, 3.0);
        b.wait(110);

        b.step("Advanced monitors are touch screens");
        setWall(b, ModRegistry.Blocks.MONITOR_ADVANCED.get(), 8, 6);
        b.highlight(at(5, 4, WALL_Z));
        b.text("Advanced monitors show colour. Right-clicking one sends a `monitor_touch` event with the spot touched, so a program can draw buttons.", 5.5, 4.5, 3.0);
        b.wait(110);
        return b.build();
    }

    private static GuideScene diskDrive() {
        var b = GuideScene.create("computers/disk_drive", "Disk drives and floppy disks",
            ModRegistry.Items.DISK_DRIVE.get(), ModRegistry.Items.DISK.get())
            .floor(6, 5);
        var drive = at(3, 1, 2);
        var empty = facing(ModRegistry.Blocks.DISK_DRIVE.get(), Direction.SOUTH);

        b.step("A drive beside a computer");
        b.place(computer(normalComputer(), true), at(2, 1, 2));
        b.place(empty, drive);
        b.text("A disk drive reads floppy disks for the computer it touches, or for any computer on its wired network.", 3.5, 1.5, 2.5);
        b.wait(80);

        b.step("Put a disk in");
        b.use(ModRegistry.Items.DISK.get(), "Right-click to put it in", 3.5, 1.6, 2.6);
        b.wait(20);
        b.set(with(empty, DiskDriveBlock.STATE, DiskDriveState.FULL), drive);
        b.terminal(2.5, 2.4, 2.5, "> ls", "disk  rom", "startup.lua");
        b.text("Its files appear in the folder `disk`. A floppy disk holds 64 MB.", 3.5, 1.5, 2.5);
        b.wait(100);

        b.step("Carry programs between computers");
        b.program("`copy hello.py disk/` puts a file on the disk. Take the disk to another computer and copy it off. `label set` gives a disk a name.", 3.5, 1.5, 2.5);
        b.text("A disk with a startup file runs it instead of the computer's own when the computer starts.");
        b.wait(110);

        b.step("Music discs");
        b.use(Items.MUSIC_DISC_CAT, "Music discs work too", 3.5, 1.6, 2.6);
        b.program("`disk.playAudio(side)` plays a music disc in the drive. `disk.eject(side)` pops a disk out.", 3.5, 1.5, 2.5);
        b.wait(90);
        return b.build();
    }

    private static GuideScene printer() {
        var b = GuideScene.create("computers/printer", "Printers", ModRegistry.Items.PRINTER.get())
            .floor(6, 5);
        var pos = at(3, 1, 2);
        var idle = facing(ModRegistry.Blocks.PRINTER.get(), Direction.SOUTH);
        var loaded = with(idle, PrinterBlock.TOP, true);

        b.step("Ink and paper");
        b.place(computer(normalComputer(), true), at(2, 1, 2));
        b.place(idle, pos);
        b.use(Items.BLACK_DYE, "Any dye is ink", 3.2, 1.7, 2.6);
        b.use(Items.PAPER, "Then paper", 3.8, 1.4, 2.6);
        b.set(loaded, pos);
        b.text("Right-click the printer and put in a dye as ink, and some paper. The dye's colour is the colour of the text.", 3.5, 1.5, 2.5);
        b.wait(100);

        b.step("Print a page");
        b.program("`printer.newPage()` starts a page, `printer.write(text)` writes on it, and `printer.endPage()` prints it.", 3.5, 1.5, 2.5);
        b.wait(30);
        b.set(with(loaded, PrinterBlock.BOTTOM, true), pos);
        b.use(ModRegistry.Items.PRINTED_PAGE.get(), "Take the page out", 3.5, 1.3, 2.7);
        b.text("A page holds 21 lines of 25 characters. `setPageTitle` names it.");
        b.wait(100);

        b.step("Bind pages into a book");
        b.use(ModRegistry.Items.PRINTED_PAGES.get(), "Two or more pages and string", 2.5, 1.8, 2.7);
        b.use(ModRegistry.Items.PRINTED_BOOK.get(), "Add leather for a book", 4.0, 1.8, 2.7);
        b.text("Craft two or more printed pages with string to bind them, up to 16 pages. Add leather as well to make a printed book.");
        b.wait(100);
        return b.build();
    }

    private static GuideScene speaker() {
        var b = GuideScene.create("computers/speaker", "Speakers", ModRegistry.Items.SPEAKER.get())
            .floor(6, 5);

        b.step("Play a note");
        b.place(computer(normalComputer(), true), at(2, 1, 2));
        b.place(facing(ModRegistry.Blocks.SPEAKER.get(), Direction.SOUTH), at(3, 1, 2));
        b.program("`speaker.playNote(\"harp\", 1, 12)` plays a note block note: the instrument, a volume up to 3 and a pitch from 0 to 24.", 3.5, 1.5, 2.5);
        b.wait(100);

        b.step("Play any game sound");
        b.program("`speaker.playSound(name)` plays any sound from the game by its name, such as `entity.cat.ambient`.", 3.5, 1.5, 2.5);
        b.wait(80);

        b.step("Play music and recorded sound");
        b.program("`speaker play song.dfpwm` plays a sound file. A program can also make its own sound and play it with `speaker.playAudio`.", 3.5, 1.5, 2.5);
        b.wait(100);

        b.step("On turtles and pocket computers");
        b.text("A speaker plays up to 8 notes a tick. Craft one onto a turtle or a pocket computer to take the sound with you.");
        b.wait(80);
        return b.build();
    }

    private static GuideScene codeTablet() {
        var tablet = ModRegistry.Items.CODE_TABLET.get();
        var b = GuideScene.create("computers/code_tablet", "The code tablet", tablet)
            .floor(9, 5);
        var pc = at(7, 1, 2);

        b.step("Link it to your computer");
        b.place(computer(ModRegistry.Blocks.COMPUTER_ADVANCED.get(), true), pc);
        b.use(tablet, "Sneak and right-click", 7.5, 1.6, 2.6);
        b.highlight(pc);
        b.text("Sneak and use the tablet on one of your computers or turtles to link it.", 7.5, 1.5, 2.5);
        b.wait(90);

        b.step("Open its screen from anywhere");
        b.use(tablet, "Right-click", 1.5, 1.6, 2.5);
        b.flow(GuideScene.DATA, at(1, 1, 2), at(4, 3, 2), pc);
        b.measure(new Vec3(1.5, 1.05, 3.4), new Vec3(7.5, 1.05, 3.4), "up to 256 blocks");
        b.terminal(1.5, 2.6, 2.5, "> _");
        b.text("Right-click with it anywhere in the same dimension, up to 256 blocks away, to open that computer's full screen.", 1.5, 1.5, 2.5);
        b.wait(110);

        b.step("Everything its screen has");
        b.text("From the tablet you can type and paste, save pasted text as a file, browse the computer's files, and use its power and terminate buttons.", 7.5, 1.5, 2.5);
        b.wait(90);

        b.step("Only for your own computers");
        b.warn("Linking needs the same access as opening the computer by hand, and the tablet checks it again every time you use it.", 7.5, 1.5, 2.5);
        b.wait(90);
        return b.build();
    }

    private static GuideScene logicAnalyzer() {
        var analyzer = ModRegistry.Items.LOGIC_ANALYZER.get();
        var b = GuideScene.create("computers/logic_analyzer", "The logic analyzer", analyzer)
            .floor(9, 5);
        var pc = at(1, 1, 2);
        var printerPos = at(7, 1, 2);

        b.step("Use it on a block");
        b.place(computer(normalComputer(), true), pc);
        b.place(facing(ModRegistry.Blocks.PRINTER.get(), Direction.SOUTH), printerPos);
        NetworkScenes.wire(b, List.of(at(2, 1, 2), at(3, 1, 2), at(4, 1, 2), at(5, 1, 2), at(6, 1, 2)), Direction.WEST, Direction.EAST, true);
        b.use(analyzer, "Right-click a block", 7.5, 1.6, 2.6);
        b.highlight(printerPos);
        b.text("Use it on a block to see the peripheral it gives a computer: its type and every function, by name.", 7.5, 1.5, 2.5);
        b.wait(100);

        b.step("See a whole network");
        b.use(analyzer, "Right-click a cable", 4.5, 1.6, 2.6);
        b.highlight(at(2, 1, 2), at(6, 1, 2), GuideScene.DATA);
        b.text("On a cable or a modem it lists the network it is part of: every computer and peripheral on it.", 4.5, 1.5, 2.5);
        b.wait(100);

        b.step("Watch the messages");
        b.use(analyzer, "Sneak and right-click", 4.5, 1.6, 2.6);
        b.flow(GuideScene.DATA, pc, at(2, 1, 2), at(4, 1, 2), at(6, 1, 2), printerPos);
        b.text("Sneak and use it on a wired block or a wireless modem to watch the messages crossing that network, in a corner of your screen.", 4.5, 1.5, 2.5);
        b.wait(110);
        return b.build();
    }

    private static GuideScene turtleDock() {
        var dockBlock = ModRegistry.Blocks.TURTLE_DOCK.get();
        var b = GuideScene.create("computers/turtle_dock", "The turtle dock", ModRegistry.Items.TURTLE_DOCK.get())
            .floor(7, 5);
        var dock = at(3, 1, 2);
        var idle = dockBlock.defaultBlockState();
        var turtles = List.of(at(2, 1, 2), at(4, 1, 2), at(3, 2, 2));

        b.step("Turtles beside it are docked");
        b.place(idle, dock);
        b.place(facing(ModRegistry.Blocks.TURTLE_NORMAL.get(), Direction.SOUTH), turtles);
        b.set(with(idle, TurtleDockBlock.DOCKED, true), dock);
        b.text("Turtles touching the dock are docked. Right-click the dock to open it.", 3.5, 1.5, 2.5);
        b.wait(90);

        b.step("It keeps them fuelled");
        b.use(Items.COAL, "Fuel in its Fuel slot", 3.5, 1.6, 2.6);
        for (var pos : turtles) b.flow(FUEL, dock, pos);
        b.text("Every second it refuels its docked turtles from its fuel slot.", 3.5, 1.5, 2.5);
        b.wait(90);

        b.step("Install programs on all of them");
        b.use(ModRegistry.Items.DISK.get(), "A floppy disk in its Disk slot", 3.5, 1.6, 2.6);
        for (var pos : turtles) b.flow(GuideScene.DATA, dock, pos);
        b.text("Put in a floppy disk and press Install: the disk's files are copied onto every docked turtle at once. Reboot restarts them all.", 3.5, 1.5, 2.5);
        b.wait(110);

        b.step("Swap their tools");
        b.use(Items.DIAMOND_PICKAXE, "A tool in its Tool slot", 3.5, 2.6, 2.6);
        b.highlight(at(3, 2, 2));
        b.text("Put a tool or peripheral in the Tool slot and press Equip L or Equip R. It goes on the turtle on top of the dock, or else the first docked turtle.", 3.5, 2.5, 2.5);
        b.wait(110);
        return b.build();
    }

    private static GuideScene holoprojector() {
        var block = ModRegistry.Blocks.HOLOPROJECTOR.get();
        var b = GuideScene.create("computers/holoprojector", "The holoprojector", ModRegistry.Items.HOLOPROJECTOR.get())
            .floor(6, 5);
        var pos = at(3, 1, 2);
        var off = facing(block, Direction.SOUTH);

        b.step("A screen in the air");
        b.place(computer(ModRegistry.Blocks.COMPUTER_ADVANCED.get(), true), at(3, 1, 1));
        b.place(off, pos);
        b.wait(10);
        b.set(with(off, HoloprojectorBlock.ON, true), pos);
        b.terminal(3.5, 3.0, 2.6, "Base status", "Power: OK");
        b.text("A holoprojector draws a see-through screen floating above it, facing the way it was placed.", 3.5, 1.5, 2.5);
        b.wait(100);

        b.step("Use it like a monitor");
        b.program("It has every function a monitor has. `term.redirect(holo)` sends a program's output to it.", 3.5, 1.5, 2.5);
        b.wait(90);

        b.step("Size, scale and see-through");
        b.program("`setSize(width, height)` sets it in characters, up to 82 by 40; it starts at 39 by 13. `setScale` draws it bigger and `setOpacity` makes it more or less solid.", 3.5, 1.5, 2.5);
        b.wait(110);
        return b.build();
    }
}
