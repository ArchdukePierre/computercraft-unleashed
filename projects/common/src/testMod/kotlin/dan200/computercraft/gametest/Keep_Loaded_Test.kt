// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.gametest.api.*
import dan200.computercraft.shared.ModRegistry
import dan200.computercraft.shared.computer.core.ComputerChunkKeeper
import dan200.computercraft.shared.computer.core.ServerContext
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.level.ChunkPos

class Keep_Loaded_Test {
    @GameTest(template = "default", timeoutTicks = 400)
    fun Running_computer_keeps_its_chunk(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        val keeper = ServerContext.get(helper.level.server).keeper()
        val chunk = ChunkPos(helper.absolutePos(pos))

        thenExecute { helper.setBlock(pos, ModRegistry.Blocks.COMPUTER_ADVANCED.get()) }
        thenWaitUntil {
            val computer = helper.getBlockEntity(pos, ModRegistry.BlockEntities.COMPUTER_ADVANCED.get()).createServerComputer()
            if (!computer.isOn) computer.turnOn()
            if (!computer.isOn) helper.fail("Computer is not on yet")
        }
        thenWaitUntil {
            if (!keeper.isChunkKept(helper.level, chunk)) helper.fail("Chunk is not kept")
        }
        thenExecute {
            if (!helper.level.shouldTickBlocksAt(chunk.toLong())) helper.fail("Kept chunk does not tick blocks")
            val computer = helper.getBlockEntity(pos, ModRegistry.BlockEntities.COMPUTER_ADVANCED.get()).createServerComputer()
            if (!keeper.isKept(computer.instanceUUID)) helper.fail("Computer is not listed as kept")
            if (keeper.entries().none { it.chunk == chunk && it.computers.contains(computer.id) }) {
                helper.fail("Computer is not in the kept list")
            }
            computer.shutdown()
        }
        thenIdle(20)
        thenExecute {
            val computer = helper.getBlockEntity(pos, ModRegistry.BlockEntities.COMPUTER_ADVANCED.get()).createServerComputer()
            if (!keeper.isKept(computer.instanceUUID)) helper.fail("Computer was let go too soon after shutdown")
        }
        thenWaitUntil {
            val computer = helper.getBlockEntity(pos, ModRegistry.BlockEntities.COMPUTER_ADVANCED.get()).createServerComputer()
            if (keeper.isKept(computer.instanceUUID)) helper.fail("Computer is still kept after shutdown")
        }
    }

    @GameTest(template = "default", timeoutTicks = 200)
    fun Broken_computer_lets_go(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        val keeper = ServerContext.get(helper.level.server).keeper()
        val chunk = ChunkPos(helper.absolutePos(pos))

        lateinit var instance: java.util.UUID
        thenExecute { helper.setBlock(pos, ModRegistry.Blocks.COMPUTER_NORMAL.get()) }
        thenWaitUntil {
            val computer = helper.getBlockEntity(pos, ModRegistry.BlockEntities.COMPUTER_NORMAL.get()).createServerComputer()
            if (!computer.isOn) computer.turnOn()
            if (!keeper.isChunkKept(helper.level, chunk)) helper.fail("Chunk is not kept")
            if (!keeper.isKept(computer.instanceUUID)) helper.fail("Computer is not kept")
            instance = computer.instanceUUID
        }
        thenExecute { helper.destroyBlock(pos) }
        thenIdle(2)
        thenExecute {
            if (keeper.isKept(instance)) helper.fail("Computer is still kept after it was broken")
        }
    }

    @GameTest(template = "default")
    fun Ticket_is_block_ticking_only(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            if (ComputerChunkKeeper.TICKET.toString() != "computercraft:computer") helper.fail("Unexpected ticket ${ComputerChunkKeeper.TICKET}")
        }
    }
}
