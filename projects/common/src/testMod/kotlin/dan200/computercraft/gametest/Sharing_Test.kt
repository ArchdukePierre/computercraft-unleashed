// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import com.mojang.authlib.GameProfile
import dan200.computercraft.gametest.api.*
import dan200.computercraft.shared.ModRegistry
import dan200.computercraft.shared.computer.core.ComputerOwnership
import dan200.computercraft.shared.computer.core.ComputerSharing
import dan200.computercraft.shared.computer.core.ServerComputer
import dan200.computercraft.shared.platform.PlatformHelper
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.server.level.ServerPlayer
import java.util.*

class Sharing_Test {
    private class Setup(val computer: ServerComputer, val owner: ServerPlayer, val friend: ServerPlayer, val stranger: ServerPlayer)

    private fun GameTestHelper.setup(): Setup {
        val pos = BlockPos(2, 2, 2)
        setBlock(pos, ModRegistry.Blocks.COMPUTER_NORMAL.get())
        val entity = getBlockEntity(pos, ModRegistry.BlockEntities.COMPUTER_NORMAL.get())
        val owner = PlatformHelper.get().createFakePlayer(level, GameProfile(UUID.randomUUID(), "owner"))
        entity.setOwner(owner.uuid)
        return Setup(
            entity.createServerComputer(),
            owner,
            PlatformHelper.get().createFakePlayer(level, GameProfile(UUID.randomUUID(), "friend")),
            PlatformHelper.get().createFakePlayer(level, GameProfile(UUID.randomUUID(), "stranger")),
        )
    }

    private fun GameTestHelper.check(ok: Boolean, message: String) {
        if (!ok) fail(message)
    }

    @GameTest(template = "default", batch = "nextgen_sharing")
    fun Password_lets_others_watch(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val setup = helper.setup()
            val computer = setup.computer
            val owner = setup.owner
            val stranger = setup.stranger
            val sharing = ComputerSharing.get(helper.level.server)
            val id = computer.id

            helper.check(ComputerOwnership.canUse(owner, computer), "The owner should use their computer")
            helper.check(!ComputerOwnership.canUse(stranger, computer), "A stranger should not use a private computer")
            helper.check(!ComputerOwnership.canView(stranger, computer), "A stranger should not watch a private computer")

            sharing.setPassword(id, "hunter2")
            helper.check(!sharing.tryPassword(id, stranger, "letmein"), "A wrong password should be refused")
            helper.check(sharing.tryPassword(id, stranger, "hunter2"), "The right password should be taken")
            helper.check(ComputerOwnership.canView(stranger, computer), "With the password, the stranger should watch")
            helper.check(!ComputerOwnership.canUse(stranger, computer), "Watching is not using")
            helper.check(ComputerOwnership.canReadFiles(stranger, computer), "A watcher should read the files")
            helper.check(!ComputerOwnership.canManage(stranger, computer), "A watcher should not manage the computer")
            helper.check(!ComputerOwnership.canShare(stranger, computer), "A watcher should not change the sharing")
            helper.check(sharing.viewerCount(id) == 1, "One player should know the password, not ${sharing.viewerCount(id)}")

            sharing.setPassword(id, "correct horse")
            helper.check(!ComputerOwnership.canView(stranger, computer), "A new password should lock the watcher out")
        }
    }

    @GameTest(template = "default", batch = "nextgen_sharing")
    fun Too_many_tries_are_refused(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val setup = helper.setup()
            val sharing = ComputerSharing.get(helper.level.server)
            val id = setup.computer.id
            sharing.setPassword(id, "swordfish")
            repeat(5) { sharing.tryPassword(id, setup.stranger, "guess$it") }
            helper.check(sharing.tooManyTries(setup.stranger), "Five wrong tries should be too many")
            helper.check(!sharing.tryPassword(id, setup.stranger, "swordfish"), "The right password should wait")
            helper.check(!ComputerOwnership.canView(setup.stranger, setup.computer), "The stranger should still not watch")
        }
    }

    @GameTest(template = "default", batch = "nextgen_sharing")
    fun Friends_use_and_manage(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val setup = helper.setup()
            val sharing = ComputerSharing.get(helper.level.server)
            val id = setup.computer.id

            helper.check(!ComputerOwnership.canManage(setup.friend, setup.computer), "Not a friend yet")
            helper.check(sharing.addFriend(id, setup.friend.uuid, "friend"), "Adding a friend should work")
            helper.check(ComputerOwnership.canUse(setup.friend, setup.computer), "A friend should use the computer")
            helper.check(ComputerOwnership.canManage(setup.friend, setup.computer), "A friend should manage the files")
            helper.check(!ComputerOwnership.canShare(setup.friend, setup.computer), "A friend should not change the sharing")
            helper.check(!ComputerOwnership.canUse(setup.stranger, setup.computer), "Others should still be kept out")

            sharing.removeFriend(id, setup.friend.uuid)
            helper.check(!ComputerOwnership.canUse(setup.friend, setup.computer), "A removed friend should be kept out")
        }
    }

    @GameTest(template = "default", batch = "nextgen_sharing")
    fun Open_computers_keep_their_files(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val setup = helper.setup()
            val sharing = ComputerSharing.get(helper.level.server)
            sharing.setOpen(setup.computer.id, true)
            helper.check(ComputerOwnership.canUse(setup.stranger, setup.computer), "Anyone should use an open computer")
            helper.check(!ComputerOwnership.canManage(setup.stranger, setup.computer), "Open is not managing")
            helper.check(!ComputerOwnership.canReadFiles(setup.stranger, setup.computer), "Open does not share the files")

            sharing.setOpen(setup.computer.id, false)
            helper.check(!ComputerOwnership.canUse(setup.stranger, setup.computer), "Made private again, it should be closed")
        }
    }
}
