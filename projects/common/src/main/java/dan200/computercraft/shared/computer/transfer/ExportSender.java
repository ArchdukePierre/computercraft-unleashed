// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.transfer;

import dan200.computercraft.shared.network.client.FileExportClientMessage;
import dan200.computercraft.shared.network.server.ServerNetworking;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

final class ExportSender implements ServerTransfers.Reservation {
    private static final int WINDOW = 4;

    private final ServerPlayer player;
    private final AbstractContainerMenu menu;
    private final TransferReceiver owner;
    private final int computerId;
    private final int exportId;
    private final String path;
    private final byte[] data;

    private int offset;
    private int inFlight;
    private boolean sentFirst;
    private boolean done;
    private volatile long lastActivity = System.nanoTime();

    ExportSender(ServerPlayer player, AbstractContainerMenu menu, TransferReceiver owner, int computerId, int exportId, String path, byte[] data) {
        this.player = player;
        this.menu = menu;
        this.owner = owner;
        this.computerId = computerId;
        this.exportId = exportId;
        this.path = path;
        this.data = data;
    }

    void pump() {
        if (done) return;
        if (player.hasDisconnected() || player.containerMenu != menu) {
            stop();
            return;
        }

        var server = player.server;
        while (inFlight < WINDOW && (!sentFirst || offset < data.length)) {
            sentFirst = true;
            var length = Math.min(FileBrowser.EXPORT_CHUNK, data.length - offset);
            var message = new FileExportClientMessage(menu.containerId, computerId, exportId, path, data, offset, length);
            offset += length;
            inFlight++;
            ServerNetworking.sendToPlayer(message, player, new PacketSendListener() {
                @Override
                public void onSuccess() {
                    server.execute(ExportSender.this::onWritten);
                }

                @Override
                public @Nullable Packet<?> onFailure() {
                    server.execute(ExportSender.this::stop);
                    return null;
                }
            });
        }

        if (inFlight == 0 && sentFirst && offset >= data.length) stop();
    }

    private void onWritten() {
        if (done) return;
        inFlight--;
        lastActivity = System.nanoTime();
        pump();
    }

    void stop() {
        if (done) return;
        done = true;
        ServerTransfers.release(this);
        owner.exportDone(this);
    }

    @Override
    public long reservedBytes() {
        return data.length;
    }

    @Override
    public long idleNanos() {
        return System.nanoTime() - lastActivity;
    }

    @Override
    public void abort() {
        stop();
    }
}
