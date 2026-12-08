// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.gametest.api.*
import dan200.computercraft.shared.ModRegistry
import dan200.computercraft.shared.computer.core.ServerContext
import dan200.computercraft.shared.unleashed.UnleashedRegistry
import dan200.computercraft.shared.unleashed.ar.ArControllerBlockEntity
import dan200.computercraft.shared.unleashed.fusion.FusionCoreBlockEntity
import dan200.computercraft.shared.unleashed.material.MaterialRegistry
import dan200.computercraft.shared.unleashed.physics.FieldGeneratorBlockEntity
import dan200.computercraft.shared.unleashed.physics.ParticleColliderBlockEntity
import dan200.computercraft.shared.unleashed.quantum.EntangledCrystalItem
import dan200.computercraft.shared.unleashed.quantum.QuantumLinkBlockEntity
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.phys.Vec3
import java.util.*

class Unleashed_Test {
    @GameTest(template = "default")
    fun Machines_are_peripherals(helper: GameTestHelper) = helper.sequence {
        val machines = listOf(
            UnleashedRegistry.Blocks.PHOTOVOLTAIC_PANEL.get() to "solar_panel",
            UnleashedRegistry.Blocks.CAPACITOR_BANK.get() to "capacitor",
            UnleashedRegistry.Blocks.FUSION_CORE.get() to "fusion_reactor",
            UnleashedRegistry.Blocks.QUANTUM_PROCESSOR.get() to "quantum_processor",
            UnleashedRegistry.Blocks.QUANTUM_LINK.get() to "quantum_link",
            UnleashedRegistry.Blocks.PARTICLE_COLLIDER.get() to "particle_collider",
            UnleashedRegistry.Blocks.FIELD_GENERATOR.get() to "field_generator",
            UnleashedRegistry.Blocks.AR_CONTROLLER.get() to "ar_controller",
        )
        fun at(i: Int) = BlockPos(i % 4, 1, if (i < 4) 1 else 3)
        thenExecute {
            for ((i, machine) in machines.withIndex()) helper.setBlock(at(i), machine.first)
        }
        thenExecute {
            for ((i, machine) in machines.withIndex()) helper.assertPeripheral(at(i), Direction.UP, machine.second)
        }
    }

    @GameTest(template = "default", timeoutTicks = 100)
    fun Machines_pass_energy(helper: GameTestHelper) = helper.sequence {
        val panel = BlockPos(2, 1, 2)
        val bank = BlockPos(3, 1, 2)
        thenExecute {
            helper.setBlock(panel, UnleashedRegistry.Blocks.PHOTOVOLTAIC_PANEL.get())
            helper.setBlock(bank, UnleashedRegistry.Blocks.CAPACITOR_BANK.get())
            helper.getBlockEntity(panel, UnleashedRegistry.BlockEntities.PHOTOVOLTAIC_PANEL.get()).energy().generate(10_000)
        }
        thenWaitUntil {
            val stored = helper.getBlockEntity(bank, UnleashedRegistry.BlockEntities.CAPACITOR_BANK.get()).energy().stored()
            if (stored < 10_000) helper.fail("The capacitor bank holds $stored FE, expected 10000")
        }
    }

    @GameTest(template = "default", timeoutTicks = 300, required = false)
    fun Solar_panel_makes_power_at_noon(helper: GameTestHelper) = helper.sequence {
        val level = helper.level
        val corner = helper.absolutePos(BlockPos(2, 1, 2))
        val panel = BlockPos(corner.x, 150, corner.z)
        thenExecute {
            level.dayTime = 6000L
            level.setBlockAndUpdate(panel, UnleashedRegistry.Blocks.PHOTOVOLTAIC_PANEL.get().defaultBlockState())
        }
        thenWaitUntil {
            val p = level.getBlockEntity(panel) as dan200.computercraft.shared.unleashed.solar.PhotovoltaicPanelBlockEntity
            val view = p.peripheral() as dan200.computercraft.shared.unleashed.solar.PhotovoltaicPanelBlockEntity.Peripheral
            if (view.output <= 0) {
                val sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, panel.above())
                helper.fail("No output: sky ${view.canSeeSky()}, light ${view.light}, raw sky light $sky, day time ${level.dayTime}")
            }
        }
        thenExecute { level.removeBlock(panel, false) }
    }

    @GameTest(template = "default", timeoutTicks = 200)
    fun Fusion_reactor_needs_its_coils(helper: GameTestHelper) = helper.sequence {
        val core = BlockPos(2, 1, 2)
        fun reactor() = helper.getBlockEntity(core, UnleashedRegistry.BlockEntities.FUSION_CORE.get())
        fun peripheral() = reactor().peripheral() as FusionCoreBlockEntity.Peripheral

        thenExecute {
            helper.setBlock(core, UnleashedRegistry.Blocks.FUSION_CORE.get())
            reactor().energy().set(reactor().energy().capacity())
            reactor().setItem(0, ItemStack(UnleashedRegistry.Items.DEUTERIUM_CELL.get(), 4))

            val result = peripheral().ignite().result!!
            if (result[0] != false) helper.fail("Lit without field coils: ${result.toList()}")
        }
        thenExecute {
            for (dir in Direction.Plane.HORIZONTAL) helper.setBlock(core.relative(dir), UnleashedRegistry.Blocks.FIELD_COIL.get())
        }
        thenExecute {
            val result = peripheral().ignite().result!!
            if (result[0] != true) helper.fail("Did not light with four coils: ${result.toList()}")
            if (!peripheral().isIgnited) helper.fail("Not burning after ignition")
            if (peripheral().coils < 4) helper.fail("Only ${peripheral().coils} coils seen")
        }
        thenIdle(20)
        thenExecute {
            peripheral().scram()
            if (peripheral().isIgnited) helper.fail("Still burning after a scram")
        }
    }

    @GameTest(template = "default", timeoutTicks = 100)
    fun Quantum_links_move_items(helper: GameTestHelper) = helper.sequence {
        val from = BlockPos(1, 1, 2)
        val to = BlockPos(3, 1, 2)
        fun link(pos: BlockPos) = helper.getBlockEntity(pos, UnleashedRegistry.BlockEntities.QUANTUM_LINK.get())

        thenExecute {
            helper.setBlock(from, UnleashedRegistry.Blocks.QUANTUM_LINK.get())
            helper.setBlock(to, UnleashedRegistry.Blocks.QUANTUM_LINK.get())
            val pair = UUID.randomUUID()
            for (pos in listOf(from, to)) {
                val crystal = ItemStack(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get())
                EntangledCrystalItem.setPair(crystal, pair)
                link(pos).setItem(0, crystal)
            }
            link(from).energy().set(100_000)
            link(from).setItem(1, ItemStack(Items.DIAMOND, 5))
        }
        thenIdle(2)
        thenExecute {
            val peripheral = link(from).peripheral() as QuantumLinkBlockEntity.Peripheral
            if (!peripheral.isLinked) helper.fail("The links are not linked")
            val moved = peripheral.transferItems(Optional.empty()).result!![0]
            if (moved != 5) helper.fail("Moved $moved items, expected 5")

            var diamonds = 0
            for (slot in 1..9) {
                val stack = link(to).getItem(slot)
                if (stack.`is`(Items.DIAMOND)) diamonds += stack.count
            }
            if (diamonds != 5) helper.fail("The other link holds $diamonds diamonds")
        }
    }

    @GameTest(template = "default", timeoutTicks = 400)
    fun Collider_runs_a_collision(helper: GameTestHelper) = helper.sequence {
        val collider = BlockPos(1, 1, 1)
        val ring = listOf(
            BlockPos(2, 1, 1), BlockPos(3, 1, 1), BlockPos(3, 1, 2), BlockPos(3, 1, 3), BlockPos(2, 1, 3),
            BlockPos(1, 1, 3), BlockPos(0, 1, 3), BlockPos(0, 1, 2), BlockPos(0, 1, 1),
        )
        fun machine() = helper.getBlockEntity(collider, UnleashedRegistry.BlockEntities.PARTICLE_COLLIDER.get())
        fun peripheral() = machine().peripheral() as ParticleColliderBlockEntity.Peripheral

        thenExecute {
            for (pos in ring) helper.setBlock(pos, UnleashedRegistry.Blocks.BEAM_PIPE.get())
            helper.setBlock(collider, UnleashedRegistry.Blocks.PARTICLE_COLLIDER.get())
            machine().energy().set(machine().energy().capacity())
            machine().setItem(0, ItemStack(Items.IRON_INGOT))
        }
        thenExecute {
            peripheral().setBeamEnergy(2.0)
            val result = peripheral().collide().result!!
            if (result[0] != true) helper.fail("Collide refused: ${result.toList()}")
            if (peripheral().ringLength != ring.size) helper.fail("Ring of ${peripheral().ringLength} pipes, expected ${ring.size}")
        }
        thenWaitUntil {
            val last = peripheral().lastCollision
            if (last == null) {
                helper.fail("No collision yet")
            } else if (last["kind"] != "elastic") {
                helper.fail("Expected an elastic collision, got $last")
            }
        }
        thenExecute {
            if (!machine().getItem(0).`is`(Items.IRON_INGOT)) helper.fail("An elastic collision used up the target")
        }
    }

    @GameTest(template = "default", timeoutTicks = 200)
    fun Field_generator_repels_items(helper: GameTestHelper) = helper.sequence {
        val generator = BlockPos(2, 1, 2)
        val centre = Vec3.atCenterOf(helper.absolutePos(generator))
        lateinit var item: net.minecraft.world.entity.item.ItemEntity

        thenExecute {
            helper.setBlock(generator, UnleashedRegistry.Blocks.FIELD_GENERATOR.get())
            val machine = helper.getBlockEntity(generator, UnleashedRegistry.BlockEntities.FIELD_GENERATOR.get())
            machine.energy().set(machine.energy().capacity())
            val peripheral = machine.peripheral() as FieldGeneratorBlockEntity.Peripheral
            peripheral.setMode("repel")
            peripheral.setRadius(4)
            peripheral.setStrength(1.0)
            item = helper.spawnItem(Items.STONE, 3.5f, 2.5f, 2.5f)
        }
        thenWaitUntil {
            if (item.position().distanceTo(centre) < 3) helper.fail("The item is still near the generator")
        }
    }

    @GameTest(template = "default")
    fun AR_controller_keeps_a_drawing(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 1, 2)
        thenExecute {
            helper.setBlock(pos, UnleashedRegistry.Blocks.AR_CONTROLLER.get())
            val peripheral = helper.getBlockEntity(pos, UnleashedRegistry.BlockEntities.AR_CONTROLLER.get()).peripheral() as ArControllerBlockEntity.Peripheral
            val text = peripheral.addText(10.0, 10.0, "Reactor", Optional.of(0xFF5555), Optional.empty())
            val bar = peripheral.addBar(10.0, 22.0, 100.0, 6.0, 0.5, Optional.empty(), Optional.empty())
            if (peripheral.elementCount != 2) helper.fail("Expected 2 elements, got ${peripheral.elementCount}")
            peripheral.setText(text, "Reactor: burning")
            peripheral.setValue(bar, 0.75)
            peripheral.move(bar, 20.0, 30.0)
            if (!peripheral.remove(text)) helper.fail("Could not remove the text")
            if (peripheral.remove(text)) helper.fail("Removed the text twice")
            peripheral.clear()
            if (peripheral.elementCount != 0) helper.fail("Clear left ${peripheral.elementCount} elements")
            if (peripheral.players.isNotEmpty()) helper.fail("Nobody should be wearing a lens")
        }
    }

    @GameTest(template = "default", timeoutTicks = 300)
    fun Machine_on_a_running_computer_is_kept(helper: GameTestHelper) = helper.sequence {
        val computerPos = BlockPos(1, 1, 2)
        val machinePos = BlockPos(2, 1, 2)
        val keeper = ServerContext.get(helper.level.server).keeper()

        thenExecute {
            helper.setBlock(machinePos, UnleashedRegistry.Blocks.AR_CONTROLLER.get())
            helper.setBlock(computerPos, ModRegistry.Blocks.COMPUTER_ADVANCED.get())
        }
        thenWaitUntil {
            val computer = helper.getBlockEntity(computerPos, ModRegistry.BlockEntities.COMPUTER_ADVANCED.get()).createServerComputer()
            if (!computer.isOn) computer.turnOn()
            if (!keeper.isMachineKept(helper.level, helper.absolutePos(machinePos))) helper.fail("The machine is not kept")
        }
        thenExecute { helper.destroyBlock(computerPos) }
        thenWaitUntil {
            if (keeper.isMachineKept(helper.level, helper.absolutePos(machinePos))) helper.fail("The machine is still kept")
        }
    }

    @GameTest(template = "default")
    fun Recipes_craft(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val e = ItemStack.EMPTY
            fun s(item: net.minecraft.world.item.Item) = ItemStack(item)
            val wafer = MaterialRegistry.Items.SILICON_WAFER.get()
            val plate = MaterialRegistry.Items.STEEL_PLATE.get()
            val coil = MaterialRegistry.Items.COPPER_COIL.get()
            helper.assertCraftable(
                listOf(s(Items.GLASS), s(Items.GLASS), s(Items.GLASS), s(wafer), s(wafer), s(wafer), s(plate), s(MaterialRegistry.Items.COPPER_WIRE.get()), s(plate)),
                ItemStack(UnleashedRegistry.Items.PHOTOVOLTAIC_PANEL.get()),
            )
            helper.assertCraftable(
                listOf(s(plate), s(coil), s(plate), s(Items.GLASS), s(Items.GLASS), s(Items.GLASS), s(plate), s(coil), s(plate)),
                ItemStack(UnleashedRegistry.Items.BEAM_PIPE.get(), 8),
            )
            helper.assertCraftable(
                listOf(s(Items.IRON_INGOT), s(MaterialRegistry.Items.MICROCHIP.get()), s(Items.IRON_INGOT), s(Items.LIGHT_BLUE_STAINED_GLASS_PANE), s(MaterialRegistry.Items.LED.get()), s(Items.LIGHT_BLUE_STAINED_GLASS_PANE), e, e, e),
                ItemStack(UnleashedRegistry.Items.AR_LENS.get()),
            )

            val crystals = helper.craftItem(s(Items.AMETHYST_SHARD), s(Items.ENDER_PEARL), s(Items.AMETHYST_SHARD), e, s(UnleashedRegistry.Items.EXOTIC_MATTER.get()))
            if (!crystals.`is`(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get()) || crystals.count != 2) helper.fail("Expected two crystals, got $crystals")
            if (EntangledCrystalItem.getPair(crystals) == null) helper.fail("The crystals are not entangled")
        }
    }
}
