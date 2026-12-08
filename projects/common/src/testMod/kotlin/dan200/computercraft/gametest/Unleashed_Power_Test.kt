// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.api.filesystem.Mount
import dan200.computercraft.api.filesystem.WritableMount
import dan200.computercraft.api.lua.ILuaContext
import dan200.computercraft.api.lua.LuaException
import dan200.computercraft.api.lua.LuaTask
import dan200.computercraft.api.lua.ObjectArguments
import dan200.computercraft.api.peripheral.IComputerAccess
import dan200.computercraft.api.peripheral.IPeripheral
import dan200.computercraft.api.peripheral.WorkMonitor
import dan200.computercraft.client.integration.jei.UnleashedJei
import dan200.computercraft.gametest.api.*
import dan200.computercraft.shared.unleashed.PowerBlocks
import dan200.computercraft.shared.unleashed.PowerRegistry
import dan200.computercraft.shared.unleashed.factory.FactoryBlockEntity
import dan200.computercraft.shared.unleashed.fission.FissionReactorBlockEntity
import dan200.computercraft.shared.unleashed.generator.BoilerBlockEntity
import dan200.computercraft.shared.unleashed.generator.SteamTurbineBlockEntity
import dan200.computercraft.shared.unleashed.generator.WindTurbineBlockEntity
import dan200.computercraft.shared.unleashed.grid.GridInterfaceBlockEntity
import dan200.computercraft.shared.unleashed.light.LampBlockEntity
import dan200.computercraft.shared.unleashed.material.MaterialRegistry
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.Registries
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class Unleashed_Power_Test {
    private class FakeComputer : IComputerAccess {
        val events = mutableListOf<String>()

        override fun mount(desiredLocation: String, mount: Mount, driveName: String): String? = null
        override fun mountWritable(desiredLocation: String, mount: WritableMount, driveName: String): String? = null
        override fun unmount(location: String?) {}
        override fun getID(): Int = 0
        override fun queueEvent(event: String, vararg arguments: Any?) {
            synchronized(events) { events.add(event + " " + arguments.firstOrNull()) }
        }

        override fun getAttachmentName(): String = "back"
        override fun getAvailablePeripherals(): Map<String, IPeripheral> = mapOf()
        override fun getAvailablePeripheral(name: String): IPeripheral? = null
        override fun getMainThreadMonitor(): WorkMonitor = object : WorkMonitor {
            override fun canWork() = true
            override fun shouldWork() = true
            override fun trackWork(time: Long, unit: TimeUnit) {}
        }
    }

    private object NoMainThread : ILuaContext {
        override fun issueMainThreadTask(task: LuaTask): Long = throw LuaException("Not in this test")
    }

    @GameTest(template = "default", batch = "unleashed_power")
    fun Power_machines_are_peripherals(helper: GameTestHelper) = helper.sequence {
        val machines = listOf(
            PowerRegistry.Blocks.GRID_INTERFACE.get() to "grid_interface",
            PowerRegistry.Blocks.BOILER.get() to "boiler",
            PowerRegistry.Blocks.STEAM_TURBINE.get() to "steam_turbine",
            PowerRegistry.Blocks.WIND_TURBINE.get() to "wind_turbine",
            PowerRegistry.Blocks.HYDRO_TURBINE.get() to "hydro_turbine",
            PowerRegistry.Blocks.FISSION_REACTOR.get() to "fission_reactor",
            PowerRegistry.Blocks.RTG.get() to "rtg",
            PowerRegistry.Blocks.BATTERY_BANK.get() to "battery_bank",
            PowerRegistry.Blocks.ELECTRIC_FURNACE.get() to "electric_furnace",
            PowerRegistry.Blocks.CRUSHER.get() to "crusher",
            PowerRegistry.Blocks.ARC_FURNACE.get() to "arc_furnace",
            PowerRegistry.Blocks.CENTRIFUGE.get() to "centrifuge",
            PowerRegistry.Blocks.LIGHT_PANEL.get() to "lamp",
        )
        fun at(i: Int) = BlockPos(i % 4, 1 + (i / 8) * 2, if (i % 8 < 4) 1 else 3)
        thenExecute {
            for ((i, machine) in machines.withIndex()) helper.setBlock(at(i), machine.first)
        }
        thenExecute {
            for ((i, machine) in machines.withIndex()) helper.assertPeripheral(at(i), Direction.UP, machine.second)
        }
    }

    @GameTest(template = "default", batch = "unleashed_power", timeoutTicks = 200)
    fun Grid_lights_a_lamp_through_its_mount(helper: GameTestHelper) = helper.sequence {
        val battery = BlockPos(1, 3, 2)
        val cable = BlockPos(2, 3, 2)
        val ceiling = BlockPos(3, 3, 2)
        val chandelier = BlockPos(3, 2, 2)
        fun lamp() = helper.getBlockEntity(chandelier, PowerRegistry.BlockEntities.CHANDELIER.get())

        thenExecute {
            helper.setBlock(ceiling, Blocks.STONE)
            helper.setBlock(chandelier, PowerRegistry.Blocks.CHANDELIER.get())
            helper.setBlock(cable, PowerRegistry.Blocks.COPPER_CABLE.get())
            helper.setBlock(battery, PowerRegistry.Blocks.BATTERY_BANK.get())
            helper.getBlockEntity(battery, PowerRegistry.BlockEntities.BATTERY_BANK.get()).energy().set(1_000_000)
        }
        thenExecute {
            val view = lamp().gridPeripheral() as LampBlockEntity.Peripheral
            view.setBrightness(15)
            view.setOn(true)
        }
        thenWaitUntil {
            val light = helper.getBlockState(chandelier).getValue(PowerBlocks.LEVEL)
            if (light != 15) helper.fail("The chandelier gives light $light, expected 15 (powered: ${(lamp().gridPeripheral() as LampBlockEntity.Peripheral).isPowered})")
        }
        thenExecute { helper.setBlock(battery, Blocks.AIR) }
        thenWaitUntil {
            val light = helper.getBlockState(chandelier).getValue(PowerBlocks.LEVEL)
            if (light != 0) helper.fail("The chandelier still gives light $light with no power")
        }
    }

    @GameTest(template = "default", batch = "unleashed_power", timeoutTicks = 200)
    fun Grid_interface_shows_lamps(helper: GameTestHelper) = helper.sequence {
        val face = BlockPos(1, 1, 2)
        val cable = BlockPos(2, 1, 2)
        val panel = BlockPos(3, 1, 2)
        val battery = BlockPos(2, 1, 3)
        val computer = FakeComputer()
        fun peripheral() = helper.getBlockEntity(face, PowerRegistry.BlockEntities.GRID_INTERFACE.get()).peripheral() as GridInterfaceBlockEntity.Peripheral
        var lampName = ""

        thenExecute {
            helper.setBlock(face, PowerRegistry.Blocks.GRID_INTERFACE.get())
            helper.setBlock(cable, PowerRegistry.Blocks.COPPER_CABLE.get())
            helper.setBlock(panel, PowerRegistry.Blocks.LIGHT_PANEL.get())
            helper.setBlock(battery, PowerRegistry.Blocks.BATTERY_BANK.get())
            helper.getBlockEntity(battery, PowerRegistry.BlockEntities.BATTERY_BANK.get()).energy().set(1_000_000)
        }
        thenExecute { peripheral().attach(computer) }
        thenWaitUntil {
            val names = peripheral().getNamesRemote(computer)
            lampName = names.firstOrNull { it.startsWith("lamp_") } ?: throw GameTestAssertException("No lamp on the grid: $names")
            if (names.none { it.startsWith("battery_bank_") }) helper.fail("No battery bank on the grid: $names")
            val types = peripheral().getTypeRemote(computer, lampName)?.toList()
            if (types != listOf<Any?>("lamp")) helper.fail("The lamp's types are $types")
        }
        thenExecute {
            peripheral().callRemote(computer, NoMainThread, ObjectArguments(lampName, "setColour", 0x00FF88))
            peripheral().callRemote(computer, NoMainThread, ObjectArguments(lampName, "setOn", true))
        }
        thenWaitUntil {
            val light = helper.getBlockState(panel).getValue(PowerBlocks.LEVEL)
            if (light != 15) helper.fail("The light panel gives light $light, expected 15")
            val colour = helper.getBlockEntity(panel, PowerRegistry.BlockEntities.LIGHT_PANEL.get()).colour()
            if (colour != 0x00FF88) helper.fail("The panel's colour is ${Integer.toHexString(colour)}")
            synchronized(computer.events) {
                if (computer.events.none { it == "peripheral $lampName" }) helper.fail("No peripheral event: ${computer.events}")
            }
        }
        thenExecute { peripheral().detach(computer) }
    }

    @GameTest(template = "default", batch = "unleashed_power", timeoutTicks = 600)
    fun Boiler_and_turbine_make_power(helper: GameTestHelper) = helper.sequence {
        val boilerPos = BlockPos(2, 1, 2)
        val turbinePos = BlockPos(2, 2, 2)
        fun boiler() = helper.getBlockEntity(boilerPos, PowerRegistry.BlockEntities.BOILER.get())
        fun turbine() = helper.getBlockEntity(turbinePos, PowerRegistry.BlockEntities.STEAM_TURBINE.get())

        thenExecute {
            helper.setBlock(boilerPos, PowerRegistry.Blocks.BOILER.get())
            helper.setBlock(turbinePos, PowerRegistry.Blocks.STEAM_TURBINE.get())
            helper.setBlock(boilerPos.west(), Blocks.WATER)
            helper.setBlock(boilerPos.east(), Blocks.WATER)
            boiler().setItem(0, ItemStack(Items.COAL, 16))
            (boiler().peripheral() as BoilerBlockEntity.Peripheral).setBurnRate(1.0)
            val view = turbine().peripheral() as SteamTurbineBlockEntity.Peripheral
            view.setValve(1.0)
            view.setLoad(0.05)
        }
        thenWaitUntil {
            val boilerView = boiler().peripheral() as BoilerBlockEntity.Peripheral
            if (boilerView.steamRate <= 0) helper.fail("No steam yet: ${boilerView.temperature} C, water ${boilerView.waterSources}")
        }
        thenWaitUntil {
            val view = turbine().peripheral() as SteamTurbineBlockEntity.Peripheral
            if (turbine().energy().stored() <= 0) helper.fail("No energy yet: ${view.rotorSpeed} RPM, steam ${view.steamRate}")
        }
    }

    @GameTest(template = "default", batch = "unleashed_power", timeoutTicks = 800)
    fun Fission_reactor_goes_critical(helper: GameTestHelper) = helper.sequence {
        val core = BlockPos(2, 2, 2)
        fun reactor() = helper.getBlockEntity(core, PowerRegistry.BlockEntities.FISSION_REACTOR.get())
        fun view() = reactor().peripheral() as FissionReactorBlockEntity.Peripheral
        var startPower = 0.0

        thenExecute {
            helper.setBlock(core, PowerRegistry.Blocks.FISSION_REACTOR.get())
            for (dir in Direction.Plane.HORIZONTAL) helper.setBlock(core.relative(dir), Blocks.WATER)
            helper.setBlock(core.below(), MaterialRegistry.Blocks.LEAD_BLOCK.get())
            for (slot in 0 until FissionReactorBlockEntity.SLOTS) reactor().setItem(slot, ItemStack(MaterialRegistry.Items.FUEL_ROD.get()))
        }
        thenExecute {
            if (view().reactivity >= 0 && view().fuelRods > 0) helper.fail("Critical with every rod in: ${view().reactivity}")
            view().setControlRods(0.38)
        }
        thenWaitUntil {
            if (view().reactivity <= 0) helper.fail("Not critical yet: rods ${view().controlRods}, reactivity ${view().reactivity}")
            startPower = view().power
        }
        thenWaitUntil {
            if (view().power < startPower * 10) helper.fail("Power ${view().power} has not risen from $startPower")
        }
        thenExecute { view().scram() }
        thenWaitUntil {
            if (view().reactivity > -0.02) helper.fail("Still near critical after a scram: ${view().reactivity}")
            if (view().controlRods < 1) helper.fail("Rods at ${view().controlRods} after a scram")
        }
    }

    @GameTest(template = "default", batch = "unleashed_power", timeoutTicks = 300)
    fun Crusher_doubles_ore(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 1, 2)
        fun crusher() = helper.getBlockEntity(pos, PowerRegistry.BlockEntities.CRUSHER.get())
        fun view() = crusher().peripheral() as FactoryBlockEntity.Peripheral

        thenExecute {
            helper.setBlock(pos, PowerRegistry.Blocks.CRUSHER.get())
            crusher().energy().set(crusher().energy().capacity())
            crusher().setItem(0, ItemStack(MaterialRegistry.Items.LEAD_ORE.get()))
        }
        thenExecute {
            val started = view().start(java.util.Optional.of(1))
            if (started[0] != true) helper.fail("The crusher did not start: ${started.toList()}")
        }
        thenWaitUntil {
            if (view().running()) helper.fail("Still crushing: ${view().progress}")
            val out = crusher().getItem(1)
            if (!out.`is`(MaterialRegistry.Items.LEAD_DUST.get()) || out.count != 2) helper.fail("Expected 2 lead dust, got $out")
        }
    }

    @GameTest(template = "default", batch = "unleashed_power", timeoutTicks = 600)
    fun Arc_furnace_makes_steel(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 1, 2)
        fun furnace() = helper.getBlockEntity(pos, PowerRegistry.BlockEntities.ARC_FURNACE.get())
        fun view() = furnace().peripheral() as FactoryBlockEntity.Peripheral

        thenExecute {
            helper.setBlock(pos, PowerRegistry.Blocks.ARC_FURNACE.get())
            furnace().energy().set(furnace().energy().capacity())
            furnace().setItem(0, ItemStack(Items.IRON_INGOT, 2))
            furnace().setItem(1, ItemStack(Items.COAL, 2))
        }
        thenExecute {
            val started = view().start(java.util.Optional.empty())
            if (started[0] != true) helper.fail("The arc furnace did not start: ${started.toList()}")
        }
        thenWaitUntil {
            val out = furnace().getItem(2)
            if (!out.`is`(MaterialRegistry.Items.STEEL_INGOT.get()) || out.count < 2) helper.fail("Expected 2 steel, got $out")
        }
    }

    @GameTest(template = "default", batch = "unleashed_power", timeoutTicks = 300)
    fun Wind_turbine_sized_from_tower(helper: GameTestHelper) = helper.sequence {
        val top = 8
        val turbinePos = BlockPos(2, top + 1, 2)
        val tower = PowerRegistry.Blocks.WIND_TURBINE_TOWER.get()
        fun turbine() = helper.getBlockEntity(turbinePos, PowerRegistry.BlockEntities.WIND_TURBINE.get())
        fun view() = turbine().peripheral() as WindTurbineBlockEntity.Peripheral

        thenExecute {
            for (y in 1..top) helper.setBlock(BlockPos(2, y, 2), tower)
            helper.setBlock(turbinePos, PowerRegistry.Blocks.WIND_TURBINE.get().defaultBlockState().setValue(PowerBlocks.FACING, Direction.NORTH))
        }
        thenWaitUntil {
            if (turbine().tower() != top) helper.fail("Tower of ${turbine().tower()}, expected $top")
        }
        thenExecute {
            val blade = 0.55 * (top + 1)
            if (abs(view().bladeLength - blade) > 1e-9) helper.fail("Blades ${view().bladeLength} long, expected $blade")
            if (view().ratedPower != Math.round(2 * blade * blade).toInt()) helper.fail("Rated ${view().ratedPower} FE/t")
            if (abs(view().ratedSpeed - minOf(60.0, 800 / blade)) > 1e-9) helper.fail("Rated speed ${view().ratedSpeed}")
            if (turbine().wide()) helper.fail("A single column is not wide")

            for (dx in -1..1) for (dz in -1..1) if (dx != 0 || dz != 0) helper.setBlock(BlockPos(2 + dx, top, 2 + dz), tower)
            for (dx in -1..1) {
                for (dz in -1..1) {
                    val pos = helper.absolutePos(BlockPos(2 + dx, top, 2 + dz))
                    helper.level.setBlock(pos, Block.updateFromNeighbourShapes(helper.level.getBlockState(pos), helper.level, pos), Block.UPDATE_CLIENTS)
                }
            }
        }
        thenWaitUntil {
            if (!turbine().wide()) helper.fail("The 3 by 3 top is not seen as wide")
        }
        thenExecute {
            val corner = helper.getBlockState(BlockPos(1, top, 1))
            val cornerSides = listOf(BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST).map { corner.getValue(it) }
            if (cornerSides != listOf(false, true, true, false)) helper.fail("The north-west corner joins the wrong sides: $corner")
            val edge = helper.getBlockState(BlockPos(2, top, 1))
            val edgeSides = listOf(BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST).map { edge.getValue(it) }
            if (edgeSides != listOf(false, true, true, true)) helper.fail("The north edge joins the wrong sides: $edge")
            val hub = WindTurbineBlockEntity.hubOffset(top, true)
            val blade = WindTurbineBlockEntity.bladeLength(top)
            val base = helper.absolutePos(turbinePos)
            val reach = Math.ceil(blade).toInt()
            for (up in -reach..reach) {
                for (across in -reach..reach) {
                    if (across * across + up * up > blade * blade) continue
                    val at = BlockPos.containing(base.x + 0.5 + across, base.y + hub.y + up, base.z + hub.z)
                    if (helper.level.getBlockState(at).`is`(tower)) helper.fail("The rotor is jammed on its own tower")
                }
            }
        }
    }

    @GameTest(template = "default", batch = "unleashed_power")
    fun Tier_recipes_craft(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val e = ItemStack.EMPTY
            fun s(item: net.minecraft.world.item.Item) = ItemStack(item)
            val copper = Items.COPPER_INGOT
            val tin = MaterialRegistry.Items.TIN_INGOT.get()
            val bronze = MaterialRegistry.Items.BRONZE_INGOT.get()
            val iron = Items.IRON_INGOT
            val casing = MaterialRegistry.Items.BASIC_CASING.get()
            val plate = MaterialRegistry.Items.STEEL_PLATE.get()
            helper.assertCraftable(listOf(s(copper), s(copper), s(copper), s(tin), e, e, e, e, e), ItemStack(bronze, 4))
            helper.assertCraftable(listOf(s(bronze), s(iron), s(bronze), s(iron), e, s(iron), s(bronze), s(iron), s(bronze)), ItemStack(casing, 2))
            helper.assertCraftable(
                listOf(s(bronze), s(Items.BUCKET), s(bronze), s(bronze), s(Items.FURNACE), s(bronze), s(bronze), s(casing), s(bronze)),
                ItemStack(PowerRegistry.Items.BOILER.get()),
            )
            helper.assertCraftable(listOf(s(plate), e, e, s(plate), e, e, s(plate), e, e), ItemStack(PowerRegistry.Items.WIND_TURBINE_TOWER.get(), 3))
        }
    }

    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 60)
    fun Giant_wind_turbine_renders(helper: GameTestHelper) = helper.sequence {
        val base = BlockPos(2, 1, 8)
        val height = 40
        val tower = PowerRegistry.Blocks.WIND_TURBINE_TOWER.get()
        val turbinePos = base.above(height)
        fun forEachSection(action: (BlockPos) -> Unit) {
            for (y in 0 until height) for (dx in -1..1) for (dz in -1..1) action(base.offset(dx, y, dz))
        }

        thenExecute {
            helper.level.dayTime = 6000L
            forEachSection { helper.setBlock(it, tower) }
            forEachSection {
                val pos = helper.absolutePos(it)
                helper.level.setBlock(pos, Block.updateFromNeighbourShapes(helper.level.getBlockState(pos), helper.level, pos), Block.UPDATE_CLIENTS)
            }
            helper.setBlock(turbinePos, PowerRegistry.Blocks.WIND_TURBINE.get().defaultBlockState().setValue(PowerBlocks.FACING, Direction.NORTH))
        }
        thenWaitUntil {
            val turbine = helper.getBlockEntity(turbinePos, PowerRegistry.BlockEntities.WIND_TURBINE.get())
            if (turbine.tower() != height || !turbine.wide()) helper.fail("Tower ${turbine.tower()}, wide ${turbine.wide()}")
        }
        thenExecute { helper.positionAt(BlockPos(-32, 34, -32), yRot = -42.0f, xRot = 0.0f) }
        thenIdle(40)
        thenScreenshot("wind_giant")
        thenExecute {
            helper.setBlock(turbinePos, Blocks.AIR)
            forEachSection { helper.setBlock(it, Blocks.AIR) }
        }
    }

    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 30)
    fun Machine_recipes_in_jei(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.positionAt(BlockPos(2, 2, 0)) }
        thenOnClient { if (!UnleashedJei.show("crusher")) throw GameTestAssertException("JEI has no crusher page") }
        thenIdle(10)
        thenScreenshot("jei_crusher", showGui = true)
        thenOnClient { if (!UnleashedJei.show("arc_furnace")) throw GameTestAssertException("JEI has no arc furnace page") }
        thenIdle(10)
        thenScreenshot("jei_arc_furnace", showGui = true)
        thenOnClient { minecraft.setScreen(null) }
    }

    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 120)
    fun Power_blocks_render(helper: GameTestHelper) = helper.sequence {
        val lamps = mutableListOf<BlockPos>()
        thenExecute {
            helper.level.dayTime = 18000L
            for (x in 0..4) for (y in 1..4) helper.setBlock(BlockPos(x, y, 4), PowerRegistry.Blocks.LIGHT_PANEL.get())
            for (x in 0..2) helper.setBlock(BlockPos(x, 4, 3), Blocks.STONE)
            helper.setBlock(BlockPos(2, 0, 4), PowerRegistry.Blocks.BATTERY_BANK.get())
            helper.getBlockEntity(BlockPos(2, 0, 4), PowerRegistry.BlockEntities.BATTERY_BANK.get()).energy().set(1_000_000)

            helper.setBlock(BlockPos(2, 3, 3), PowerRegistry.Blocks.CHANDELIER.get())
            helper.setBlock(BlockPos(0, 3, 3), PowerRegistry.Blocks.CEILING_LAMP.get())
            helper.setBlock(BlockPos(1, 3, 3), PowerRegistry.Blocks.LIGHT_BULB.get().defaultBlockState().setValue(PowerBlocks.FACING6, Direction.DOWN))
            helper.setBlock(BlockPos(0, 1, 3), PowerRegistry.Blocks.TABLE_LAMP.get())
            val floorLamp = PowerRegistry.Blocks.FLOOR_LAMP.get().defaultBlockState()
            helper.setBlock(BlockPos(4, 1, 3), floorLamp.setValue(PowerBlocks.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER))
            helper.setBlock(BlockPos(4, 2, 3), floorLamp.setValue(PowerBlocks.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER))
            helper.setBlock(BlockPos(3, 2, 3), PowerRegistry.Blocks.WALL_LAMP.get().defaultBlockState().setValue(PowerBlocks.FACING, Direction.NORTH))
            lamps += listOf(BlockPos(2, 3, 3), BlockPos(0, 3, 3), BlockPos(1, 3, 3), BlockPos(0, 1, 3), BlockPos(4, 1, 3), BlockPos(3, 2, 3))
            for (x in 0..4) for (y in 1..4) lamps += BlockPos(x, y, 4)
        }
        thenExecute {
            for (pos in lamps) {
                val lamp = helper.level.getBlockEntity(helper.absolutePos(pos)) as? LampBlockEntity ?: throw GameTestAssertException("No lamp at $pos")
                val view = lamp.gridPeripheral() as LampBlockEntity.Peripheral
                if (pos.z == 4) {
                    val hue = ((pos.x + pos.y * 5) % 20) / 20.0f
                    view.setColour(net.minecraft.util.Mth.hsvToRgb(hue, 0.85f, 1.0f) and 0xFFFFFF)
                }
                view.setBrightness(15)
                view.setOn(true)
            }
        }
        thenExecute { helper.positionAt(BlockPos(2, 2, 0), yRot = 0.0f, xRot = 10.0f) }
        thenIdle(20)
        thenScreenshot("lights")

        thenExecute {
            for (x in 0..4) for (y in 1..4) for (z in 0..4) helper.setBlock(BlockPos(x, y, z), Blocks.AIR)
            helper.setBlock(BlockPos(2, 0, 4), Blocks.POLISHED_ANDESITE)
            helper.level.dayTime = 6000L
            helper.setBlock(BlockPos(2, 1, 4), Blocks.STONE)
            helper.setBlock(BlockPos(2, 2, 4), PowerRegistry.Blocks.WIND_TURBINE.get().defaultBlockState().setValue(PowerBlocks.FACING, Direction.NORTH))
            helper.setBlock(BlockPos(0, 1, 3), PowerRegistry.Blocks.BOILER.get().defaultBlockState().setValue(PowerBlocks.FACING, Direction.NORTH))
            helper.setBlock(BlockPos(0, 2, 3), PowerRegistry.Blocks.STEAM_TURBINE.get().defaultBlockState().setValue(PowerBlocks.FACING, Direction.NORTH))
            helper.setBlock(BlockPos(4, 1, 3), PowerRegistry.Blocks.FISSION_REACTOR.get().defaultBlockState().setValue(PowerBlocks.FACING, Direction.NORTH))
            helper.setBlock(BlockPos(4, 2, 3), PowerRegistry.Blocks.CENTRIFUGE.get())
        }
        thenIdle(20)
        thenScreenshot("machines")
    }

    @GameTest(template = "default", batch = "unleashed_power")
    fun Part_two_data_loads(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val e = ItemStack.EMPTY
            fun s(item: net.minecraft.world.item.Item) = ItemStack(item)
            helper.assertCraftable(
                listOf(s(Items.DRIED_KELP), s(Items.DRIED_KELP), s(Items.DRIED_KELP), s(MaterialRegistry.Items.COPPER_WIRE.get()), s(MaterialRegistry.Items.COPPER_WIRE.get()), s(MaterialRegistry.Items.COPPER_WIRE.get()), s(Items.DRIED_KELP), s(Items.DRIED_KELP), s(Items.DRIED_KELP)),
                ItemStack(PowerRegistry.Items.COPPER_CABLE.get(), 8),
            )
            helper.assertCraftable(
                listOf(s(Items.GLASS_PANE), e, e, s(MaterialRegistry.Items.TUNGSTEN_FILAMENT.get()), e, e, s(Items.IRON_NUGGET), e, e),
                ItemStack(PowerRegistry.Items.LIGHT_BULB.get(), 2),
            )

            val features = helper.level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE)
            for (ore in listOf("ore_tin", "ore_lead", "ore_tungsten", "ore_lithium", "ore_uranium", "ore_uranium_buried")) {
                if (!features.containsKey(ResourceLocation("computercraft", ore))) helper.fail("No placed feature $ore")
            }
        }
    }
}
