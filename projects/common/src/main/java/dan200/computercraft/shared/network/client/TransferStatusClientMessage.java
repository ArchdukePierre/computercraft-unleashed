// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.computer.transfer.TransferStatus;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public class TransferStatusClientMessage implements NetworkMessage<ClientNetworkContext> {
    private final int containerId;
    private final int id;
    private final TransferStatus status;
    private final int received;
    private final @Nullable Component message;

    public TransferStatusClientMessage(int containerId, int id, TransferStatus status, int received, @Nullable Component message) {
        this.containerId = containerId;
        this.id = id;
        this.status = status;
        this.received = received;
        this.message = message;
    }

    public TransferStatusClientMessage(FriendlyByteBuf buf) {
        containerId = buf.readVarInt();
        id = buf.readVarInt();
        status = buf.readEnum(TransferStatus.class);
        received = buf.readVarInt();
        message = buf.readNullable(FriendlyByteBuf::readComponent);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId);
        buf.writeVarInt(id);
        buf.writeEnum(status);
        buf.writeVarInt(received);
        buf.writeNullable(message, FriendlyByteBuf::writeComponent);
    }

    @Override
    public void handle(ClientNetworkContext context) {
        context.handleTransferStatus(containerId, id, status, received, message);
    }

    @Override
    public MessageType<TransferStatusClientMessage> type() {
        return NetworkMessages.TRANSFER_STATUS;
    }
}
