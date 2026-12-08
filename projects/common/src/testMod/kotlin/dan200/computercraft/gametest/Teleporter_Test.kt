// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.gametest.api.*
import dan200.computercraft.shared.unleashed.UnleashedRegistry
import dan200.computercraft.shared.unleashed.quantum.EntangledCrystalItem
import dan200.computercraft.shared.unleashed.quantum.QuantumItemTeleporterBlockEntity
import dan200.computercraft.shared.unleashed.quantum.QuantumTeleporterBlockEntity
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.Vec3
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

class Teleporter_Test {
    private fun crystal(pair: UUID): ItemStack {
        val stack = ItemStack(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get())
        EntangledCrystalItem.setPair(stack, pair)
        return stack
    }

    private fun GameTestHelper.pads(a: BlockPos, b: BlockPos, energy: Long): QuantumTeleporterBlockEntity {
        setBlock(a, UnleashedRegistry.Blocks.QUANTUM_TELEPORTER.get())
        setBlock(b, UnleashedRegistry.Blocks.QUANTUM_TELEPORTER.get())
        val pair = UUID.randomUUID()
        val from = getBlockEntity(a, UnleashedRegistry.BlockEntities.QUANTUM_TELEPORTER.get())
        val to = getBlockEntity(b, UnleashedRegistry.BlockEntities.QUANTUM_TELEPORTER.get())
        from.setItem(QuantumTeleporterBlockEntity.CRYSTAL_SLOT, crystal(pair))
        to.setItem(QuantumTeleporterBlockEntity.CRYSTAL_SLOT, crystal(pair))
        from.energy().set(energy)
        return from
    }

    @GameTest(template = "default", batch = "unleashed_teleport")
    fun Item_teleporter_moves_items(helper: GameTestHelper) = helper.sequence {
        val aPos = BlockPos(1, 1, 1)
        val bPos = BlockPos(3, 1, 1)
        val barrel = bPos.south()
        thenExecute {
            helper.setBlock(aPos, UnleashedRegistry.Blocks.QUANTUM_ITEM_TELEPORTER.get())
            helper.setBlock(bPos, UnleashedRegistry.Blocks.QUANTUM_ITEM_TELEPORTER.get())
            helper.setBlock(barrel, Blocks.BARREL)
            val pair = UUID.randomUUID()
            val a = helper.getBlockEntity(aPos, UnleashedRegistry.BlockEntities.QUANTUM_ITEM_TELEPORTER.get())
            val b = helper.getBlockEntity(bPos, UnleashedRegistry.BlockEntities.QUANTUM_ITEM_TELEPORTER.get())
            a.setItem(QuantumItemTeleporterBlockEntity.CRYSTAL_SLOT, crystal(pair))
            b.setItem(QuantumItemTeleporterBlockEntity.CRYSTAL_SLOT, crystal(pair))
            a.energy().set(10_000)
            a.setItem(QuantumItemTeleporterBlockEntity.SEND_FIRST, ItemStack(Items.DIAMOND, 20))
        }
        thenWaitUntil {
            val count = helper.getContainerAt(barrel).countItem(Items.DIAMOND)
            if (count != 20) helper.fail("The barrel holds $count diamonds, expected 20")
        }
        thenExecute {
            val a = helper.getBlockEntity(aPos, UnleashedRegistry.BlockEntities.QUANTUM_ITEM_TELEPORTER.get())
            val stored = a.energy().stored()
            if (stored != 9_800L) helper.fail("Energy is $stored FE, expected 9800")
        }
    }

    @GameTest(template = "default", batch = "unleashed_teleport")
    fun Teleporter_sends_whoever_stands_on_it(helper: GameTestHelper) = helper.sequence {
        val aPos = BlockPos(1, 1, 1)
        val bPos = BlockPos(3, 1, 3)
        var stand: Entity? = null
        thenExecute {
            helper.pads(aPos, bPos, 50_000)
            stand = helper.spawn(EntityType.ARMOR_STAND, Vec3(1.5, 2.0, 1.5))
        }
        thenWaitUntil {
            val at = stand!!.blockPosition()
            if (at != helper.absolutePos(bPos.above())) helper.fail("The armour stand is at $at, not on the far teleporter")
        }
        thenExecute {
            val from = helper.getBlockEntity(aPos, UnleashedRegistry.BlockEntities.QUANTUM_TELEPORTER.get())
            val stored = from.energy().stored()
            if (stored != 50_000L - 1_002L) helper.fail("Energy is $stored FE, expected ${50_000 - 1_002}")
        }
    }

    @GameTest(template = "default", batch = "unleashed_teleport")
    fun Teleporter_sends_dropped_items(helper: GameTestHelper) = helper.sequence {
        val aPos = BlockPos(1, 1, 3)
        val bPos = BlockPos(3, 1, 1)
        var item: Entity? = null
        thenExecute {
            helper.pads(aPos, bPos, 5_000)
            item = helper.spawnItem(Items.EMERALD, 1.5f, 2.0f, 3.5f)
        }
        thenWaitUntil {
            val at = item!!.blockPosition()
            if (at != helper.absolutePos(bPos.above())) helper.fail("The emerald is at $at, not on the far teleporter")
        }
    }
    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 60)
    fun Teleporter_effects_render(helper: GameTestHelper) = helper.sequence {
        val aPos = BlockPos(1, 2, 2)
        val bPos = BlockPos(3, 2, 2)
        val gatePos = BlockPos(2, 2, 4)
        thenExecute {
            helper.pads(aPos, bPos, 100_000)
            helper.setBlock(gatePos, UnleashedRegistry.Blocks.QUANTUM_ITEM_TELEPORTER.get())
            val gate = helper.getBlockEntity(gatePos, UnleashedRegistry.BlockEntities.QUANTUM_ITEM_TELEPORTER.get())
            gate.setItem(QuantumItemTeleporterBlockEntity.CRYSTAL_SLOT, crystal(UUID.randomUUID()))
            helper.positionAt(BlockPos(2, 2, 0), yRot = 0.0f, xRot = 25.0f)
        }
        thenIdle(20)
        thenScreenshot("idle")

        thenOnClient { minecraft.options.hideGui = true }
        thenExecute { helper.spawn(EntityType.ARMOR_STAND, Vec3(1.5, 3.0, 2.5)) }
        thenIdle(26)
        val charging = AtomicBoolean()
        thenOnClient { screenshot("teleporter_test.teleporter_effects_render-charging.png") { charging.set(true) } }
        thenWaitUntil { if (!charging.get()) throw GameTestAssertException("No screenshot yet") }
        thenWaitUntil {
            val there = helper.level.getEntities(EntityType.ARMOR_STAND) { it.blockPosition() == helper.absolutePos(bPos.above()) }
            if (there.isEmpty()) throw GameTestAssertException("The armour stand has not arrived yet")
        }
        thenIdle(3)
        val arrived = AtomicBoolean()
        thenOnClient { screenshot("teleporter_test.teleporter_effects_render-trip.png") { arrived.set(true) } }
        thenWaitUntil { if (!arrived.get()) throw GameTestAssertException("No screenshot yet") }
        thenOnClient { minecraft.options.hideGui = false }
    }
}
