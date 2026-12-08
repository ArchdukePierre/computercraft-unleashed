// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import com.mojang.authlib.GameProfile
import dan200.computercraft.gametest.api.*
import dan200.computercraft.shared.platform.PlatformHelper
import dan200.computercraft.shared.unleashed.UnleashedRegistry
import dan200.computercraft.shared.unleashed.vault.VaultCoreBlockEntity
import dan200.computercraft.shared.unleashed.vault.VaultLinkItem
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.ChestBlock
import net.minecraft.world.level.block.state.properties.ChestType
import net.minecraft.world.phys.Vec3
import java.util.*

class Vault_Test {
    private fun GameTestHelper.check(ok: Boolean, message: () -> String) {
        if (!ok) fail(message())
    }

    private fun GameTestHelper.core(pos: BlockPos, energy: Long): VaultCoreBlockEntity {
        setBlock(pos, UnleashedRegistry.Blocks.VAULT_CORE.get())
        val core = getBlockEntity(pos, UnleashedRegistry.BlockEntities.VAULT_CORE.get())
        core.energy().set(energy)
        return core
    }

    @GameTest(template = "default", batch = "unleashed_vault")
    fun Indexes_pulls_and_stores(helper: GameTestHelper) = helper.sequence {
        val corePos = BlockPos(2, 1, 2)
        val pickup = corePos.above()
        thenExecute {
            val core = helper.core(corePos, 1_000)
            helper.setBlock(BlockPos(0, 1, 0), Blocks.BARREL)
            helper.setBlock(BlockPos(4, 1, 4), Blocks.BARREL)
            helper.setBlock(pickup, Blocks.BARREL)
            helper.setContainerItem(BlockPos(0, 1, 0), 0, ItemStack(Items.NAUTILUS_SHELL, 40))
            helper.setContainerItem(BlockPos(0, 1, 0), 1, ItemStack(Items.NAUTILUS_SHELL, 30))
            helper.setContainerItem(BlockPos(4, 1, 4), 0, ItemStack(Items.PRISMARINE_CRYSTALS, 12))

            val vault = core.peripheral() as VaultCoreBlockEntity.Peripheral
            helper.check(vault.count("minecraft:nautilus_shell") == 70L) { "Counted ${vault.count("minecraft:nautilus_shell")} shells, expected 70" }
            helper.check(vault.count("prismarine_crystals") == 12L) { "Counted ${vault.count("prismarine_crystals")} crystals, expected 12" }
            val found = vault.find("nautilus")
            helper.check(found.size == 1 && found[0]["count"] == 70L) { "find(\"nautilus\") gave $found" }

            val pulled = vault.pull("minecraft:nautilus_shell", Optional.of(50), Optional.empty()).result!![0]
            helper.check(pulled == 50) { "Pulled $pulled, expected 50" }
            helper.check(helper.getContainerAt(pickup).countItem(Items.NAUTILUS_SHELL) == 50) { "The pickup barrel did not get 50 shells" }
            helper.check(vault.count("nautilus_shell") == 20L) { "Storage holds ${vault.count("nautilus_shell")} shells after the pull, expected 20" }
            helper.check(core.energy().stored() == 950L) { "Energy is ${core.energy().stored()} FE, expected 950" }

            val stored = vault.store(Optional.empty()).result!![0]
            helper.check(stored == 50) { "Stored $stored, expected 50" }
            helper.check(helper.getContainerAt(pickup).isEmpty) { "The pickup barrel is not empty after store()" }
            helper.check(vault.count("nautilus_shell") == 70L) { "Storage holds ${vault.count("nautilus_shell")} shells after store(), expected 70" }
        }
    }

    @GameTest(template = "default", batch = "unleashed_vault")
    fun Counts_a_double_chest_once(helper: GameTestHelper) = helper.sequence {
        val corePos = BlockPos(2, 1, 2)
        thenExecute {
            val core = helper.core(corePos, 1_000)
            val chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
            helper.setBlock(BlockPos(0, 1, 4), chest.setValue(ChestBlock.TYPE, ChestType.LEFT))
            helper.setBlock(BlockPos(1, 1, 4), chest.setValue(ChestBlock.TYPE, ChestType.RIGHT))
            helper.setContainerItem(BlockPos(0, 1, 4), 0, ItemStack(Items.ECHO_SHARD, 10))

            val vault = core.peripheral() as VaultCoreBlockEntity.Peripheral
            helper.check(vault.count("echo_shard") == 10L) { "Counted ${vault.count("echo_shard")} echo shards in a double chest, expected 10" }
        }
    }

    @GameTest(template = "default", batch = "unleashed_vault")
    fun Delivers_to_a_player(helper: GameTestHelper) = helper.sequence {
        val corePos = BlockPos(2, 1, 2)
        thenExecute {
            val core = helper.core(corePos, 1_000)
            helper.setBlock(BlockPos(4, 1, 0), Blocks.BARREL)
            helper.setContainerItem(BlockPos(4, 1, 0), 0, ItemStack(Items.HEART_OF_THE_SEA, 5))

            val player = PlatformHelper.get().createFakePlayer(helper.level, GameProfile(UUID.randomUUID(), "vault_test"))
            val at = helper.absoluteVec(Vec3(2.5, 2.0, 2.5))
            player.setPos(at.x, at.y, at.z)
            val delivered = core.deliver(Items.HEART_OF_THE_SEA, 3, player)
            helper.check(delivered == 3) { "Delivered $delivered, expected 3" }
            helper.check(player.inventory.countItem(Items.HEART_OF_THE_SEA) == 3) { "The player holds ${player.inventory.countItem(Items.HEART_OF_THE_SEA)}, expected 3" }
            helper.check(core.energy().stored() == 997L) { "Energy is ${core.energy().stored()} FE, expected 997" }

            val link = ItemStack(UnleashedRegistry.Items.VAULT_LINK.get())
            VaultLinkItem.setLink(link, core)
            val found = VaultLinkItem.find(helper.level.server, VaultLinkItem.getLink(link)!!)
            helper.check(found === core) { "The Vault Link did not find its core" }
        }
    }
}
