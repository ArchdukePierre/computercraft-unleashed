// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.shared.computer.blocks.AbstractComputerBlock;
import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity;
import dan200.computercraft.shared.computer.core.ComputerOwnership;
import dan200.computercraft.shared.computer.core.ComputerSharing;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

public class ComputerUnlockServerMessage implements NetworkMessage<ServerNetworkContext> {
    private final BlockPos pos;
    private final String password;

    public ComputerUnlockServerMessage(BlockPos pos, String password) {
        this.pos = pos.immutable();
        this.password = password.length() > ComputerSharing.MAX_PASSWORD ? password.substring(0, ComputerSharing.MAX_PASSWORD) : password;
    }

    public ComputerUnlockServerMessage(FriendlyByteBuf buf) {
        pos = buf.readBlockPos();
        password = buf.readUtf(ComputerSharing.MAX_PASSWORD);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(password, ComputerSharing.MAX_PASSWORD);
    }

    @Override
    public void handle(ServerNetworkContext context) {
        var player = context.getSender();
        var level = player.level();
        if (!level.isLoaded(pos)) return;
        if (!(level.getBlockEntity(pos) instanceof AbstractComputerBlockEntity computer) || !computer.isUsable(player)) return;
        if (!(level.getBlockState(pos).getBlock() instanceof AbstractComputerBlock<?> block)) return;

        var serverComputer = computer.createServerComputer();
        if (!ComputerOwnership.canView(player, serverComputer)) {
            var sharing = ComputerSharing.get(player.server);
            if (!sharing.tryPassword(serverComputer.getID(), player, password)) {
                var error = sharing.tooManyTries(player) ? "gui.computercraft.sharing.password.too_many" : "gui.computercraft.sharing.password.wrong";
                AbstractComputerBlock.askPassword(player, computer, Component.translatable(error));
                return;
            }
        }
        block.openFor(player, computer);
    }

    @Override
    public MessageType<ComputerUnlockServerMessage> type() {
        return NetworkMessages.COMPUTER_UNLOCK;
    }
}
