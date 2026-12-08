// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;

public class TransferCancelServerMessage extends ComputerServerMessage {
    private final int id;

    public TransferCancelServerMessage(AbstractContainerMenu menu, int id) {
        super(menu);
        this.id = id;
    }

    public TransferCancelServerMessage(FriendlyByteBuf buf) {
        super(buf);
        id = buf.readVarInt();
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        super.write(buf);
        buf.writeVarInt(id);
    }

    @Override
    protected boolean allowedWhileWatching() {
        return true;
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        var transfers = container.getInput().getTransfers();
        if (transfers != null) transfers.cancel(id);
    }

    @Override
    public MessageType<TransferCancelServerMessage> type() {
        return NetworkMessages.TRANSFER_CANCEL;
    }
}
