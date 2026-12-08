// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import com.mojang.authlib.GameProfile
import dan200.computercraft.api.ComputerCraftAPI
import dan200.computercraft.api.lua.Coerced
import dan200.computercraft.api.network.Packet
import dan200.computercraft.api.network.PacketReceiver
import dan200.computercraft.api.network.PacketSender
import dan200.computercraft.api.network.wired.WiredNode
import dan200.computercraft.api.network.wired.WiredSender
import dan200.computercraft.client.gui.AbstractComputerScreen
import dan200.computercraft.client.gui.code.QuillScreen
import dan200.computercraft.gametest.api.ClientGameTest
import dan200.computercraft.gametest.api.Structures
import dan200.computercraft.gametest.api.Timeouts
import dan200.computercraft.gametest.api.Times
import dan200.computercraft.gametest.api.getBlockEntity
import dan200.computercraft.gametest.api.positionAt
import dan200.computercraft.gametest.api.sequence
import dan200.computercraft.gametest.api.thenComputerOk
import dan200.computercraft.gametest.api.thenOnClient
import dan200.computercraft.gametest.api.thenScreenshot
import dan200.computercraft.impl.network.wired.WiredNetworkInfo
import dan200.computercraft.shared.ModRegistry
import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity
import dan200.computercraft.shared.computer.core.ComputerOwnership
import dan200.computercraft.shared.computer.transfer.ComputerFiles
import dan200.computercraft.shared.nextgen.fiber.FiberCableBlock
import dan200.computercraft.shared.nextgen.holo.HoloprojectorBlockEntity
import dan200.computercraft.shared.nextgen.holo.HoloprojectorPeripheral
import dan200.computercraft.shared.platform.PlatformHelper
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.phys.Vec3
import org.lwjgl.glfw.GLFW
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class Nextgen_Test {
    @GameTest(template = "default")
    fun Fiber_joins_wired_network(helper: GameTestHelper) = helper.sequence {
        val left = BlockPos(1, 2, 2)
        val cable = BlockPos(2, 2, 2)
        val right = BlockPos(3, 2, 2)
        thenExecute {
            helper.setBlock(left, ModRegistry.Blocks.WIRED_MODEM_FULL.get())
            helper.setBlock(cable, ModRegistry.Blocks.FIBER_CABLE.get())
            helper.setBlock(right, ModRegistry.Blocks.WIRED_MODEM_FULL.get())
        }
        thenWaitUntil {
            val fiber = helper.getBlockEntity(cable, ModRegistry.BlockEntities.FIBER_CABLE.get())
            val nodes = WiredNetworkInfo.of(fiber.node).nodes()
            if (nodes != 3) helper.fail("Expected 3 nodes on the network, got $nodes")
        }
        thenExecute {
            val state = helper.getBlockState(cable)
            if (!state.getValue(FiberCableBlock.EAST) || !state.getValue(FiberCableBlock.WEST)) {
                helper.fail("Fiber should show connections to both modems: $state")
            }
        }
    }

    @GameTest(template = "default")
    fun Relay_forwards_without_echo(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        val received = AtomicInteger()
        val receiver = object : PacketReceiver {
            override fun getLevel(): Level = helper.level
            override fun getPosition(): Vec3 = Vec3.atCenterOf(helper.absolutePos(pos))
            override fun getRange(): Double = Double.MAX_VALUE
            override fun isInterdimensional(): Boolean = true
            override fun receiveSameDimension(packet: Packet, distance: Double) = count(packet)
            override fun receiveDifferentDimension(packet: Packet) = count(packet)

            private fun count(packet: Packet) {
                if (packet.channel == 4321 && packet.payload == "hello") received.incrementAndGet()
            }
        }
        val wireless = ComputerCraftAPI.getWirelessNetwork(helper.level.server)

        thenExecute {
            helper.setBlock(pos, ModRegistry.Blocks.QUANTUM_RELAY.get())
            wireless.addReceiver(receiver)
        }
        thenIdle(4)
        thenExecute {
            val relay = helper.getBlockEntity(pos, ModRegistry.BlockEntities.QUANTUM_RELAY.get())
            val sender = object : WiredSender {
                override fun getNode(): WiredNode = relay.node
                override fun getLevel(): Level = helper.level
                override fun getPosition(): Vec3 = Vec3.atCenterOf(helper.absolutePos(pos))
                override fun getSenderID(): String = "test"
            }
            relay.node.transmitSameDimension(Packet(4321, 1, "hello", sender), Double.MAX_VALUE)
        }
        thenWaitUntil { if (received.get() < 1) helper.fail("Packet was not relayed") }
        thenIdle(10)
        thenExecute {
            wireless.removeReceiver(receiver)
            if (received.get() != 1) helper.fail("Expected exactly one relayed copy, got ${received.get()}")
        }

        val wiredReceived = AtomicInteger()
        val wiredReceiver = object : PacketReceiver {
            override fun getLevel(): Level = helper.level
            override fun getPosition(): Vec3 = Vec3.atCenterOf(helper.absolutePos(pos))
            override fun getRange(): Double = Double.MAX_VALUE
            override fun isInterdimensional(): Boolean = true
            override fun receiveSameDimension(packet: Packet, distance: Double) = count(packet)
            override fun receiveDifferentDimension(packet: Packet) = count(packet)

            private fun count(packet: Packet) {
                if (packet.channel == 8765 && packet.payload == "back") wiredReceived.incrementAndGet()
            }
        }
        thenExecute {
            val relay = helper.getBlockEntity(pos, ModRegistry.BlockEntities.QUANTUM_RELAY.get())
            relay.node.addReceiver(wiredReceiver)
            val sender = object : PacketSender {
                override fun getLevel(): Level = helper.level
                override fun getPosition(): Vec3 = Vec3.atCenterOf(helper.absolutePos(pos))
                override fun getSenderID(): String = "test"
            }
            wireless.transmitInterdimensional(Packet(8765, 1, "back", sender))
        }
        thenWaitUntil { if (wiredReceived.get() < 1) helper.fail("Wireless packet did not reach the wired network") }
        thenIdle(10)
        thenExecute {
            val relay = helper.getBlockEntity(pos, ModRegistry.BlockEntities.QUANTUM_RELAY.get())
            relay.node.removeReceiver(wiredReceiver)
            if (wiredReceived.get() != 1) helper.fail("Expected exactly one copy on the wired network, got ${wiredReceived.get()}")
        }
    }

    @GameTest(template = "default")
    fun Owner_controls_file_access(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        thenExecute { helper.setBlock(pos, ModRegistry.Blocks.COMPUTER_NORMAL.get()) }
        thenExecute {
            val computer = helper.getBlockEntity(pos, ModRegistry.BlockEntities.COMPUTER_NORMAL.get())
            val owner = PlatformHelper.get().createFakePlayer(helper.level, GameProfile(UUID.randomUUID(), "owner"))
            val stranger = PlatformHelper.get().createFakePlayer(helper.level, GameProfile(UUID.randomUUID(), "stranger"))
            val server = computer.createServerComputer()

            if (ComputerOwnership.canManage(owner, server)) helper.fail("Nobody should manage a computer without an owner")

            computer.setOwner(owner.uuid)
            if (!ComputerOwnership.canManage(owner, server)) helper.fail("The owner should manage their computer")
            if (ComputerOwnership.canManage(stranger, server)) helper.fail("A stranger should not manage the computer")

            val tag = computer.saveWithoutMetadata()
            if (!tag.hasUUID("PlacedBy") || tag.getUUID("PlacedBy") != owner.uuid) helper.fail("Owner was not saved: $tag")
        }
    }

    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 90)
    fun Screens_and_blocks_render(helper: GameTestHelper) = helper.sequence {
        val computerPos = BlockPos(2, 2, 3)
        var computerScreen: AbstractComputerScreen<*>? = null

        thenExecute {
            helper.setBlock(BlockPos(0, 2, 3), ModRegistry.Blocks.HOLOPROJECTOR.get())
            helper.setBlock(BlockPos(1, 2, 3), ModRegistry.Blocks.FIBER_CABLE.get())
            helper.setBlock(computerPos, ModRegistry.Blocks.COMPUTER_ADVANCED.get())
            helper.setBlock(BlockPos(3, 2, 3), ModRegistry.Blocks.FIBER_CABLE.get())
            helper.setBlock(BlockPos(4, 2, 3), ModRegistry.Blocks.QUANTUM_RELAY.get())
            helper.setBlock(BlockPos(1, 2, 4), ModRegistry.Blocks.TURTLE_DOCK.get())
            helper.setBlock(BlockPos(3, 2, 4), ModRegistry.Blocks.WIRED_MODEM_FULL.get())

            val player = helper.level.randomPlayer!!
            helper.getBlockEntity(computerPos, ModRegistry.BlockEntities.COMPUTER_ADVANCED.get()).setOwner(player.uuid)

            val projector = helper.getBlockEntity(BlockPos(0, 2, 3), ModRegistry.BlockEntities.HOLOPROJECTOR.get())
            val peripheral = projector.peripheral() as HoloprojectorPeripheral
            peripheral.setSize(14, 3)
            peripheral.setCursorPos(1, 1)
            peripheral.write(Coerced("Holoprojector"))
            peripheral.setCursorPos(1, 2)
            peripheral.write(Coerced("Next-Gen"))
        }
        thenExecute { helper.positionAt(BlockPos(2, 2, 0), yRot = 0.0f, xRot = 20.0f) }
        thenIdle(20)

        thenScreenshot("blocks")
        thenOnClient {
            val projector = minecraft.level!!.getBlockEntity(helper.absolutePos(BlockPos(0, 2, 3))) as HoloprojectorBlockEntity
            val line = projector.clientTerminal?.getLine(0)?.toString()?.trim()
            if (line != "Holoprojector") throw GameTestAssertException("The projector's screen did not reach the client (got $line)")
        }

        thenExecute { helper.useBlock(computerPos, helper.level.randomPlayer!!) }
        thenIdle(20)
        thenOnClient { computerScreen = minecraft.screen as AbstractComputerScreen<*> }
        thenScreenshot("computer", showGui = true)

        thenOnClient { computerScreen!!.openPasteToFile("print(\"hello\")\nprint(\"world\")\n") }
        thenIdle(5)
        thenScreenshot("paste_to_file", showGui = true)

        thenOnClient { computerScreen!!.openFiles() }
        thenIdle(20)
        thenScreenshot("file_browser", showGui = true)
        thenOnClient { minecraft.setScreen(null) }
    }

    @GameTest(template = "default", timeoutTicks = Timeouts.COMPUTER_TIMEOUT, batch = "nextgen_home")
    fun Home_launch_runs_at_prompt(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            placeTestComputer(helper, ModRegistry.Blocks.COMPUTER_NORMAL.get(), "nextgen_test.home_launch_runs_at_prompt")
        }
        thenComputerOk()
    }

    @GameTest(template = "default", timeoutTicks = Timeouts.COMPUTER_TIMEOUT, batch = "nextgen_home")
    fun Home_launch_goes_to_the_focused_tab(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            placeTestComputer(helper, ModRegistry.Blocks.COMPUTER_ADVANCED.get(), "nextgen_test.home_launch_goes_to_the_focused_tab")
        }
        thenComputerOk()
    }

    private fun placeTestComputer(helper: GameTestHelper, block: Block, label: String) {
        val pos = BlockPos(2, 2, 2)
        helper.setBlock(pos, block)
        val computer = helper.level.getBlockEntity(helper.absolutePos(pos)) as AbstractComputerBlockEntity
        computer.setComputerID(0)
        computer.setLabel(label)
        computer.createServerComputer().turnOn()
    }

    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 90)
    fun Home_screen_opens_apps(helper: GameTestHelper) = helper.sequence {
        val computerPos = BlockPos(2, 2, 3)
        var screen: AbstractComputerScreen<*>? = null

        thenExecute {
            helper.level.dayTime = Times.NOON
            helper.setBlock(computerPos, ModRegistry.Blocks.COMPUTER_ADVANCED.get())
            helper.getBlockEntity(computerPos, ModRegistry.BlockEntities.COMPUTER_ADVANCED.get()).setOwner(helper.level.randomPlayer!!.uuid)
        }
        thenExecute { helper.positionAt(BlockPos(2, 2, 0), yRot = 0.0f, xRot = 20.0f) }
        thenIdle(5)
        thenExecute { helper.useBlock(computerPos, helper.level.randomPlayer!!) }
        thenIdle(30)
        thenOnClient {
            val opened = minecraft.screen as AbstractComputerScreen<*>
            screen = opened
            if (!opened.isHomeShown) throw GameTestAssertException("The owner should see the home screen first")
        }
        thenScreenshot("home", showGui = true)

        thenOnClient { clickApp(screen!!, "edit") }
        thenIdle(5)
        thenScreenshot("home_edit", showGui = true)
        thenOnClient {
            val opened = screen!!
            opened.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)
            if (minecraft.screen !== opened) throw GameTestAssertException("Escape should not close the computer while a dialog is open")
            if (opened.homeView!!.hasSheet()) throw GameTestAssertException("Escape should close the dialog")
        }

        thenOnClient { clickApp(screen!!, "settings") }
        thenIdle(5)
        thenScreenshot("home_settings", showGui = true)
        thenOnClient { screen!!.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0) }

        thenOnClient { clickApp(screen!!, "power") }
        thenIdle(5)
        thenScreenshot("home_power", showGui = true)
        thenOnClient { screen!!.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0) }

        thenOnClient { clickApp(screen!!, "lua") }
        thenIdle(20)
        thenOnClient {
            val opened = screen!!
            if (opened.isHomeShown) throw GameTestAssertException("Opening Lua should show the terminal")
            val terminal = opened.menu.terminal
            val text = (0 until terminal.height).joinToString("\n") { terminal.getLine(it).toString() }
            if (!text.contains("Interactive Lua prompt")) throw GameTestAssertException("Lua did not start:\n$text")
        }
        thenScreenshot("home_lua", showGui = true)

        thenExecute { helper.level.dayTime = Times.MIDNIGHT }
        thenOnClient { screen!!.showHome() }
        thenIdle(30)
        thenScreenshot("home_night", showGui = true)
        thenOnClient { minecraft.setScreen(null) }
        thenExecute { helper.level.dayTime = Times.NOON }

        thenExecute {
            helper.level.randomPlayer!!.setItemInHand(InteractionHand.MAIN_HAND, ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get()))
        }
        thenIdle(2)
        thenExecute {
            val player = helper.level.randomPlayer!!
            player.getItemInHand(InteractionHand.MAIN_HAND).use(helper.level, player, InteractionHand.MAIN_HAND)
        }
        thenIdle(30)
        thenOnClient {
            val opened = minecraft.screen as? AbstractComputerScreen<*> ?: throw GameTestAssertException("The pocket computer did not open")
            if (!opened.isHomeShown) throw GameTestAssertException("The pocket computer's holder should see the home screen first")
        }
        thenScreenshot("home_pocket", showGui = true)

        thenOnClient {
            val opened = minecraft.screen as AbstractComputerScreen<*>
            val home = opened.homeView!!
            opened.mouseScrolled(home.x + 10.0, home.y + 40.0, -1.0)
        }
        thenIdle(10)
        thenOnClient { clickApp(minecraft.screen, "power") }
        thenIdle(5)
        thenScreenshot("home_pocket_power", showGui = true)
        thenOnClient { minecraft.setScreen(null) }
        thenExecute { helper.level.randomPlayer!!.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY) }
    }

    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 90)
    fun Quill_edits_saves_and_runs(helper: GameTestHelper) = helper.sequence {
        val computerPos = BlockPos(2, 2, 3)
        val hello = "-- Says hello on the terminal\nlocal name = \"Quill\"\nfor i = 1, 3 do\n    print(\"Hello from \" .. name .. \" #\" .. i)\nend\n"
        val broken = "local x = 1\nif x > 0 then\n    print(\"no end here\")\n"

        thenExecute {
            helper.level.dayTime = Times.NOON
            helper.setBlock(computerPos, ModRegistry.Blocks.COMPUTER_ADVANCED.get())
            val computer = helper.getBlockEntity(computerPos, ModRegistry.BlockEntities.COMPUTER_ADVANCED.get())
            computer.setOwner(helper.level.randomPlayer!!.uuid)
            val files = ComputerFiles.open(computer.createServerComputer())
            files.write("hello.lua", hello.toByteArray())
            files.write("broken.lua", broken.toByteArray())
        }
        thenExecute { helper.positionAt(BlockPos(2, 2, 0), yRot = 0.0f, xRot = 20.0f) }
        thenIdle(5)
        thenExecute { helper.useBlock(computerPos, helper.level.randomPlayer!!) }
        thenIdle(20)
        thenOnClient { clickApp(minecraft.screen, "quill") }
        thenIdle(10)
        thenOnClient {
            val quill = minecraft.screen as? QuillScreen ?: throw GameTestAssertException("Quill did not open")
            quill.openFile("hello.lua")
        }
        thenIdle(20)
        thenOnClient {
            val quill = minecraft.screen as QuillScreen
            if (quill.fileText("hello.lua") != hello.trimEnd('\n') + "\n" && quill.fileText("hello.lua") != hello) {
                throw GameTestAssertException("hello.lua did not load: ${quill.fileText("hello.lua")}")
            }
            "-- edited".forEach { quill.charTyped(it, 0) }
            quill.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0)
            quill.keyPressed(GLFW.GLFW_KEY_F5, 0, 0)
        }
        thenIdle(40)
        thenExecute {
            val computer = helper.getBlockEntity(computerPos, ModRegistry.BlockEntities.COMPUTER_ADVANCED.get())
            val saved = String(ComputerFiles.open(computer.createServerComputer()).read("hello.lua", 100000))
            if (!saved.startsWith("-- edited\n-- Says hello")) helper.fail("The edit was not saved: $saved")
        }
        thenOnClient {
            val quill = minecraft.screen as QuillScreen
            val terminal = (quill.parentScreen as AbstractComputerScreen<*>).menu.terminal
            val text = (0 until terminal.height).joinToString("\n") { terminal.getLine(it).toString() }
            if (!text.contains("Hello from Quill #3")) throw GameTestAssertException("The program did not run:\n$text")
        }
        thenScreenshot("quill", showGui = true)

        thenOnClient { (minecraft.screen as QuillScreen).openFile("broken.lua") }
        thenIdle(30)
        thenOnClient {
            if ((minecraft.screen as QuillScreen).problemLine() == 0) throw GameTestAssertException("The syntax error was not found")
        }
        thenScreenshot("quill_error", showGui = true)

        thenOnClient { minecraft.screen!!.keyPressed(GLFW.GLFW_KEY_F1, 0, 0) }
        thenIdle(3)
        thenScreenshot("quill_help", showGui = true)
        thenOnClient { minecraft.setScreen(null) }
    }

    private fun clickApp(screen: Any?, app: String) {
        val computer = screen as AbstractComputerScreen<*>
        val centre = computer.homeView?.appCentre(app) ?: throw GameTestAssertException("No '$app' app on the home screen")
        computer.mouseClicked(centre[0].toDouble(), centre[1].toDouble(), 0)
        computer.mouseReleased(centre[0].toDouble(), centre[1].toDouble(), 0)
    }

    @GameTest(template = "default")
    fun Holoprojector_is_a_terminal(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        thenExecute { helper.setBlock(pos, ModRegistry.Blocks.HOLOPROJECTOR.get()) }
        thenExecute {
            val projector = helper.getBlockEntity(pos, ModRegistry.BlockEntities.HOLOPROJECTOR.get())
            val peripheral = projector.peripheral() as HoloprojectorPeripheral
            peripheral.setSize(10, 3)
            peripheral.setCursorPos(1, 1)
            peripheral.write(Coerced("hi"))

            val terminal = peripheral.terminal
            if (terminal.width != 10 || terminal.height != 3) helper.fail("Wrong size ${terminal.width}x${terminal.height}")
            if (!terminal.getLine(0).toString().startsWith("hi")) helper.fail("Text not written: '${terminal.getLine(0)}'")
        }
    }
}
