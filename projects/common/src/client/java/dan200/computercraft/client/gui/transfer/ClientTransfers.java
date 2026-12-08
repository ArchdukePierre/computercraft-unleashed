// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.transfer;

import dan200.computercraft.client.network.ClientNetworking;
import dan200.computercraft.shared.computer.transfer.IncomingTransfer;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import dan200.computercraft.shared.computer.transfer.TransferKind;
import dan200.computercraft.shared.computer.transfer.TransferStatus;
import dan200.computercraft.shared.network.server.TransferCancelServerMessage;
import dan200.computercraft.shared.network.server.TransferChunkServerMessage;
import dan200.computercraft.shared.network.server.TransferStartServerMessage;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class ClientTransfers {
    private static final int WINDOW = 8 * ServerTransfers.MAX_CHUNK;

    private static final long TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(30);

    private static int nextId = 0;

    private final AbstractContainerMenu menu;
    private @Nullable Outgoing current;

    public ClientTransfers(AbstractContainerMenu menu) {
        this.menu = menu;
    }

    public void startPaste(ByteBuffer text) {
        var bytes = new byte[text.remaining()];
        text.duplicate().get(bytes);
        start(TransferKind.PASTE, "", false, bytes, r -> {
        });
    }

    public void startWriteFile(String path, byte[] data, boolean overwrite, Consumer<Result> onResult) {
        start(TransferKind.WRITE_FILE, path, overwrite, data, onResult);
    }

    private void start(TransferKind kind, String path, boolean overwrite, byte[] data, Consumer<Result> onResult) {
        if (path.length() > ServerTransfers.MAX_PATH) {
            onResult.accept(new Result(TransferStatus.FAILED, Component.translatable("gui.computercraft.transfer.path_too_long", ServerTransfers.MAX_PATH)));
            return;
        }
        cancel();

        var transfer = current = new Outgoing(++nextId, kind, data, onResult);
        ClientNetworking.sendToServer(new TransferStartServerMessage(
            menu, transfer.id, kind, data.length, IncomingTransfer.digest(data, data.length), path, overwrite
        ));
    }

    public void cancel() {
        var transfer = current;
        if (transfer == null) return;
        current = null;
        ClientNetworking.sendToServer(new TransferCancelServerMessage(menu, transfer.id));
        transfer.onResult.accept(new Result(TransferStatus.FAILED, Component.translatable("gui.computercraft.transfer.cancelled")));
    }

    public void tick() {
        var transfer = current;
        if (transfer == null) return;

        if (Util.getNanos() - transfer.lastHeard > TIMEOUT_NANOS) {
            current = null;
            transfer.onResult.accept(new Result(TransferStatus.FAILED, Component.translatable("gui.computercraft.transfer.timed_out")));
            return;
        }

        if (!transfer.started) return;

        while (transfer.sent < transfer.data.length && transfer.sent - transfer.acked < WINDOW) {
            var length = Math.min(ServerTransfers.MAX_CHUNK, transfer.data.length - transfer.sent);
            ClientNetworking.sendToServer(new TransferChunkServerMessage(
                menu, transfer.id, transfer.sent, ByteBuffer.wrap(transfer.data, transfer.sent, length).slice()
            ));
            transfer.sent += length;
        }
    }

    public void onStatus(int id, TransferStatus status, int received, @Nullable Component message) {
        var transfer = current;
        if (transfer == null || transfer.id != id) return;

        transfer.lastHeard = Util.getNanos();
        switch (status) {
            case ACK -> {
                transfer.started = true;
                transfer.acked = Math.max(transfer.acked, received);
                tick();
            }
            case DONE, EXISTS, FAILED -> {
                current = null;
                transfer.onResult.accept(new Result(status, message));
            }
        }
    }

    public float progress() {
        var transfer = current;
        if (transfer == null) return -1;
        return transfer.data.length == 0 ? 1 : (float) transfer.acked / transfer.data.length;
    }

    public @Nullable TransferKind currentKind() {
        var transfer = current;
        return transfer == null ? null : transfer.kind;
    }

    public int currentSize() {
        var transfer = current;
        return transfer == null ? 0 : transfer.data.length;
    }

    public record Result(TransferStatus status, @Nullable Component message) {
    }

    private static final class Outgoing {
        final int id;
        final TransferKind kind;
        final byte[] data;
        final Consumer<Result> onResult;
        int sent;
        int acked;
        boolean started;
        long lastHeard = Util.getNanos();

        Outgoing(int id, TransferKind kind, byte[] data, Consumer<Result> onResult) {
            this.id = id;
            this.kind = kind;
            this.data = data;
            this.onResult = onResult;
        }
    }
}
