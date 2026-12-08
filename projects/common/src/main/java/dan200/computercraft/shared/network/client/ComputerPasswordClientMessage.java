// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public class ComputerPasswordClientMessage implements NetworkMessage<ClientNetworkContext> {
    private final BlockPos pos;
    private final Component name;
    private final @Nullable Component error;

    public ComputerPasswordClientMessage(BlockPos pos, Component name, @Nullable Component error) {
        this.pos = pos.immutable();
        this.name = name;
        this.error = error;
    }

    public ComputerPasswordClientMessage(FriendlyByteBuf buf) {
        pos = buf.readBlockPos();
        name = buf.readComponent();
        error = buf.readBoolean() ? buf.readComponent() : null;
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeComponent(name);
        buf.writeBoolean(error != null);
        if (error != null) buf.writeComponent(error);
    }

    @Override
    public void handle(ClientNetworkContext context) {
        context.handleComputerPassword(pos, name, error);
    }

    @Override
    public MessageType<ComputerPasswordClientMessage> type() {
        return NetworkMessages.COMPUTER_PASSWORD;
    }
}
