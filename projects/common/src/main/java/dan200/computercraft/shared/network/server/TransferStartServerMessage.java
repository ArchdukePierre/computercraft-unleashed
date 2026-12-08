// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.computer.transfer.IncomingTransfer;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import dan200.computercraft.shared.computer.transfer.TransferKind;
import dan200.computercraft.shared.computer.transfer.TransferStatus;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessages;
import dan200.computercraft.shared.network.client.TransferStatusClientMessage;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;

public class TransferStartServerMessage extends ComputerServerMessage {
    private final int id;
    private final TransferKind kind;
    private final int totalSize;
    private final byte[] checksum;
    private final String path;
    private final boolean overwrite;

    public TransferStartServerMessage(AbstractContainerMenu menu, int id, TransferKind kind, int totalSize, byte[] checksum, String path, boolean overwrite) {
        super(menu);
        if (checksum.length != IncomingTransfer.CHECKSUM_LENGTH) throw new IllegalArgumentException("Bad checksum length");
        this.id = id;
        this.kind = kind;
        this.totalSize = totalSize;
        this.checksum = checksum;
        this.path = path;
        this.overwrite = overwrite;
    }

    public TransferStartServerMessage(FriendlyByteBuf buf) {
        super(buf);
        id = buf.readVarInt();
        kind = buf.readEnum(TransferKind.class);
        totalSize = buf.readVarInt();
        checksum = new byte[IncomingTransfer.CHECKSUM_LENGTH];
        buf.readBytes(checksum);
        path = buf.readUtf(ServerTransfers.MAX_PATH);
        overwrite = buf.readBoolean();
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        super.write(buf);
        buf.writeVarInt(id);
        buf.writeEnum(kind);
        buf.writeVarInt(totalSize);
        buf.writeBytes(checksum);
        buf.writeUtf(path, ServerTransfers.MAX_PATH);
        buf.writeBoolean(overwrite);
    }

    @Override
    protected boolean isUserInput() {
        return true;
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        var player = context.getSender();
        var transfers = container.getInput().getTransfers();
        if (transfers == null) {
            ServerNetworking.sendToPlayer(new TransferStatusClientMessage(
                player.containerMenu.containerId, id, TransferStatus.FAILED, 0, Component.translatable("gui.computercraft.transfer.unsupported")
            ), player);
            return;
        }

        transfers.start(player, id, kind, path, overwrite, totalSize, checksum);
    }

    @Override
    public MessageType<TransferStartServerMessage> type() {
        return NetworkMessages.TRANSFER_START;
    }
}
