// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.computer.transfer.FileBrowser;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

public class FileExportClientMessage implements NetworkMessage<ClientNetworkContext> {
    private final int containerId;
    private final int computerId;
    private final int exportId;
    private final String path;
    private final int totalSize;
    private final int fileOffset;
    private final byte[] bytes;
    private final int bytesStart;
    private final int length;
    private final @Nullable Component error;

    public FileExportClientMessage(int containerId, int computerId, int exportId, String path, byte[] file, int fileOffset, int length) {
        this(containerId, computerId, exportId, path, file.length, fileOffset, file, fileOffset, length, null);
    }

    private FileExportClientMessage(
        int containerId, int computerId, int exportId, String path, int totalSize, int fileOffset, byte[] bytes, int bytesStart, int length,
        @Nullable Component error
    ) {
        if (length > FileBrowser.EXPORT_CHUNK) throw new IllegalArgumentException("Chunk too large");
        this.containerId = containerId;
        this.computerId = computerId;
        this.exportId = exportId;
        this.path = path;
        this.totalSize = totalSize;
        this.fileOffset = fileOffset;
        this.bytes = bytes;
        this.bytesStart = bytesStart;
        this.length = length;
        this.error = error;
    }

    public static FileExportClientMessage error(int containerId, int computerId, int exportId, String path, Component error) {
        return new FileExportClientMessage(containerId, computerId, exportId, path, 0, 0, new byte[0], 0, 0, error);
    }

    public FileExportClientMessage(FriendlyByteBuf buf) {
        containerId = buf.readVarInt();
        computerId = buf.readVarInt();
        exportId = buf.readVarInt();
        path = buf.readUtf(ServerTransfers.MAX_PATH);
        totalSize = buf.readVarInt();
        fileOffset = buf.readVarInt();
        length = buf.readVarInt();
        if (length < 0 || length > FileBrowser.EXPORT_CHUNK || length > buf.readableBytes()) throw new DecoderException("Bad chunk length");
        bytes = new byte[length];
        bytesStart = 0;
        buf.readBytes(bytes);
        error = buf.readNullable(FriendlyByteBuf::readComponent);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId);
        buf.writeVarInt(computerId);
        buf.writeVarInt(exportId);
        buf.writeUtf(path, ServerTransfers.MAX_PATH);
        buf.writeVarInt(totalSize);
        buf.writeVarInt(fileOffset);
        buf.writeVarInt(length);
        buf.writeBytes(bytes, bytesStart, length);
        buf.writeNullable(error, FriendlyByteBuf::writeComponent);
    }

    @Override
    public void handle(ClientNetworkContext context) {
        var chunk = bytesStart == 0 && bytes.length == length ? bytes : Arrays.copyOfRange(bytes, bytesStart, bytesStart + length);
        context.handleFileExport(containerId, computerId, exportId, path, totalSize, fileOffset, chunk, error);
    }

    @Override
    public MessageType<FileExportClientMessage> type() {
        return NetworkMessages.FILE_EXPORT;
    }
}
