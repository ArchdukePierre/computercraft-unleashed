// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.computer.transfer.FileBrowser;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;

public class FileBrowseServerMessage extends ComputerServerMessage {
    private final int requestId;
    private final FileBrowser.Action action;
    private final String path;
    private final String target;

    public FileBrowseServerMessage(AbstractContainerMenu menu, FileBrowser.Action action, String path) {
        this(menu, 0, action, path, "");
    }

    public FileBrowseServerMessage(AbstractContainerMenu menu, int requestId, FileBrowser.Action action, String path, String target) {
        super(menu);
        this.requestId = requestId;
        this.action = action;
        this.path = path;
        this.target = target;
    }

    public FileBrowseServerMessage(FriendlyByteBuf buf) {
        super(buf);
        requestId = buf.readVarInt();
        action = buf.readEnum(FileBrowser.Action.class);
        path = buf.readUtf(ServerTransfers.MAX_PATH);
        target = buf.readUtf(ServerTransfers.MAX_PATH);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        super.write(buf);
        buf.writeVarInt(requestId);
        buf.writeEnum(action);
        buf.writeUtf(path, ServerTransfers.MAX_PATH);
        buf.writeUtf(target, ServerTransfers.MAX_PATH);
    }

    @Override
    protected boolean allowedWhileWatching() {
        return true;
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        var transfers = container.getInput().getTransfers();
        if (transfers == null) return;
        FileBrowser.handle(context.getSender(), context.getSender().containerMenu, container.getComputer(), transfers, requestId, action, path, target);
    }

    @Override
    public MessageType<FileBrowseServerMessage> type() {
        return NetworkMessages.FILE_BROWSE;
    }
}
