// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessages;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.nio.ByteBuffer;

public class TransferChunkServerMessage extends ComputerServerMessage {
    private final int id;
    private final int offset;
    private final ByteBuffer data;

    public TransferChunkServerMessage(AbstractContainerMenu menu, int id, int offset, ByteBuffer data) {
        super(menu);
        if (data.remaining() > ServerTransfers.MAX_CHUNK) throw new IllegalArgumentException("Chunk is too large");
        this.id = id;
        this.offset = offset;
        this.data = data;
    }

    public TransferChunkServerMessage(FriendlyByteBuf buf) {
        super(buf);
        id = buf.readVarInt();
        offset = buf.readVarInt();
        var length = buf.readVarInt();
        if (length < 0 || length > ServerTransfers.MAX_CHUNK || length > buf.readableBytes()) {
            throw new DecoderException("Invalid chunk length " + length);
        }
        var bytes = new byte[length];
        buf.readBytes(bytes);
        data = ByteBuffer.wrap(bytes);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        super.write(buf);
        buf.writeVarInt(id);
        buf.writeVarInt(offset);
        buf.writeVarInt(data.remaining());
        buf.writeBytes(data.duplicate());
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        var transfers = container.getInput().getTransfers();
        if (transfers != null) transfers.chunk(context.getSender(), id, offset, data);
    }

    @Override
    public MessageType<TransferChunkServerMessage> type() {
        return NetworkMessages.TRANSFER_CHUNK;
    }
}
