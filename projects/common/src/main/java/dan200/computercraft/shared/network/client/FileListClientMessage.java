// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.computer.transfer.ComputerFiles;
import dan200.computercraft.shared.computer.transfer.FileBrowser;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class FileListClientMessage implements NetworkMessage<ClientNetworkContext> {
    private static final int MAX_NAME = 255;

    private final int containerId;
    private final int computerId;
    private final int requestId;
    private final String path;
    private final List<ComputerFiles.Entry> entries;
    private final @Nullable Component error;

    public FileListClientMessage(int containerId, int computerId, String path, List<ComputerFiles.Entry> entries, @Nullable Component error) {
        this(containerId, computerId, 0, path, entries, error);
    }

    public FileListClientMessage(int containerId, int computerId, int requestId, String path, List<ComputerFiles.Entry> entries, @Nullable Component error) {
        this.requestId = requestId;
        this.containerId = containerId;
        this.computerId = computerId;
        this.path = path;
        this.entries = entries;
        this.error = error;
    }

    public FileListClientMessage(FriendlyByteBuf buf) {
        containerId = buf.readVarInt();
        computerId = buf.readVarInt();
        requestId = buf.readVarInt();
        path = buf.readUtf(ServerTransfers.MAX_PATH);
        var count = buf.readVarInt();
        if (count < 0 || count > FileBrowser.MAX_ENTRIES) throw new DecoderException("Too many entries");
        var entries = this.entries = new ArrayList<>(count);
        for (var i = 0; i < count; i++) {
            entries.add(new ComputerFiles.Entry(buf.readUtf(MAX_NAME), buf.readBoolean(), buf.readVarLong()));
        }
        error = buf.readNullable(FriendlyByteBuf::readComponent);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId);
        buf.writeVarInt(computerId);
        buf.writeVarInt(requestId);
        buf.writeUtf(path, ServerTransfers.MAX_PATH);
        buf.writeVarInt(entries.size());
        for (var entry : entries) {
            var name = entry.name();
            buf.writeUtf(name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name, MAX_NAME);
            buf.writeBoolean(entry.directory());
            buf.writeVarLong(entry.size());
        }
        buf.writeNullable(error, FriendlyByteBuf::writeComponent);
    }

    @Override
    public void handle(ClientNetworkContext context) {
        context.handleFileList(containerId, computerId, requestId, path, entries, error);
    }

    @Override
    public MessageType<FileListClientMessage> type() {
        return NetworkMessages.FILE_LIST;
    }
}
