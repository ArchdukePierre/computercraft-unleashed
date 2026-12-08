// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.gametest.api.*
import dan200.computercraft.shared.unleashed.UnleashedRegistry
import dan200.computercraft.shared.unleashed.sorter.AutoSorterBlockEntity
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks

class Sorter_Test {
    private val sorterPos = BlockPos(2, 1, 2)
    private val west = BlockPos(1, 1, 2)
    private val east = BlockPos(3, 1, 2)
    private val input = BlockPos(2, 2, 2)

    private fun GameTestHelper.sorter(mode: AutoSorterBlockEntity.Mode): AutoSorterBlockEntity {
        setBlock(sorterPos, UnleashedRegistry.Blocks.AUTO_SORTER.get())
        val sorter = getBlockEntity(sorterPos, UnleashedRegistry.BlockEntities.AUTO_SORTER.get())
        sorter.energy().set(10_000)
        sorter.setMode(mode)
        return sorter
    }

    private fun GameTestHelper.count(pos: BlockPos, item: Item) = getContainerAt(pos).countItem(item)

    @GameTest(template = "default", batch = "unleashed_sorter")
    fun Puts_away_next_to_the_same_item(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.setBlock(west, Blocks.BARREL)
            helper.setBlock(east, Blocks.BARREL)
            helper.setBlock(input, Blocks.BARREL)
            helper.setContainerItem(west, 0, ItemStack(Items.COBBLESTONE, 5))
            helper.setContainerItem(east, 0, ItemStack(Items.DIRT, 5))
            helper.setContainerItem(input, 0, ItemStack(Items.COBBLESTONE, 10))
            helper.setContainerItem(input, 1, ItemStack(Items.DIRT, 10))
            helper.sorter(AutoSorterBlockEntity.Mode.INPUT)
        }
        thenWaitUntil {
            if (!helper.getContainerAt(input).isEmpty) helper.fail("The input barrel is not empty yet")
        }
        thenExecute {
            if (helper.count(west, Items.COBBLESTONE) != 15) helper.fail("The west barrel holds ${helper.count(west, Items.COBBLESTONE)} cobblestone, expected 15")
            if (helper.count(east, Items.DIRT) != 15) helper.fail("The east barrel holds ${helper.count(east, Items.DIRT)} dirt, expected 15")
        }
    }

    @GameTest(template = "default", batch = "unleashed_sorter")
    fun New_kinds_get_an_empty_container(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.setBlock(west, Blocks.BARREL)
            helper.setBlock(east, Blocks.BARREL)
            helper.setBlock(input, Blocks.BARREL)
            helper.setContainerItem(west, 0, ItemStack(Items.COBBLESTONE, 5))
            helper.setContainerItem(input, 0, ItemStack(Items.OAK_LOG, 8))
            helper.sorter(AutoSorterBlockEntity.Mode.INPUT)
        }
        thenWaitUntil {
            if (!helper.getContainerAt(input).isEmpty) helper.fail("The input barrel is not empty yet")
        }
        thenExecute {
            if (helper.count(east, Items.OAK_LOG) != 8) helper.fail("The empty barrel holds ${helper.count(east, Items.OAK_LOG)} logs, expected 8")
            if (helper.count(west, Items.OAK_LOG) != 0) helper.fail("Logs went in with the cobblestone")
        }
    }

    @GameTest(template = "default", batch = "unleashed_sorter")
    fun Tidies_a_container(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.setBlock(west, Blocks.BARREL)
            helper.setContainerItem(west, 5, ItemStack(Items.DIRT, 10))
            helper.setContainerItem(west, 2, ItemStack(Items.COBBLESTONE, 20))
            helper.setContainerItem(west, 0, ItemStack(Items.DIRT, 30))
            helper.setContainerItem(west, 8, ItemStack(Items.OAK_LOG, 4))
            helper.sorter(AutoSorterBlockEntity.Mode.TIDY)
        }
        thenWaitUntil {
            val barrel = helper.getContainerAt(west)
            val got = (0 until 4).map {
                val s = barrel.getItem(it)
                if (s.isEmpty) "empty" else "${s.count} ${s.item}"
            }
            val want = listOf("4 oak_log", "20 cobblestone", "40 dirt", "empty")
            if (got != want) helper.fail("The barrel holds $got, expected $want")
        }
    }
}
