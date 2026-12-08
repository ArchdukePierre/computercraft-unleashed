// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.transfer;

import dan200.computercraft.core.input.ComputerInput;
import dan200.computercraft.shared.computer.core.ComputerOwnership;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.config.Config;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.ByteBuffer;

public final class TransferReceiver {
    private final AbstractContainerMenu menu;
    private final ServerComputer computer;
    private final ComputerInput input;
    private @Nullable IncomingTransfer current;
    private @Nullable ExportSender export;
    private boolean busyReading;
    private boolean checkingTarget;
    private int nextExportId;

    public TransferReceiver(AbstractContainerMenu menu, ServerComputer computer, ComputerInput input) {
        this.menu = menu;
        this.computer = computer;
        this.input = input;
    }

    public void start(ServerPlayer player, int id, TransferKind kind, String rawPath, boolean overwrite, int totalSize, byte[] checksum) {
        close();

        if (totalSize < 0 || totalSize > Config.uploadMaxSize) {
            ServerTransfers.send(player, menu, id, TransferStatus.FAILED, 0,
                Component.translatable("gui.computercraft.transfer.too_large", Config.uploadMaxSize));
            return;
        }

        var path = "";
        switch (kind) {
            case PASTE -> {
                if (!computer.isOn()) {
                    ServerTransfers.send(player, menu, id, TransferStatus.FAILED, 0, Component.translatable("gui.computercraft.transfer.computer_off"));
                    return;
                }
            }
            case WRITE_FILE -> {
                if (!ComputerOwnership.canManage(player, computer)) {
                    ServerTransfers.send(player, menu, id, TransferStatus.FAILED, 0, ComputerOwnership.deniedMessage());
                    return;
                }
                var clean = ComputerFiles.sanitise(rawPath);
                if (clean == null || clean.isEmpty()) {
                    ServerTransfers.send(player, menu, id, TransferStatus.FAILED, 0, Component.translatable("gui.computercraft.transfer.bad_path", rawPath));
                    return;
                }
                if (checkingTarget) {
                    ServerTransfers.send(player, menu, id, TransferStatus.FAILED, 0, Component.translatable("gui.computercraft.transfer.busy"));
                    return;
                }
                path = clean;
            }
        }

        var transfer = ServerTransfers.reserve(id, kind, path, overwrite, totalSize, checksum);
        if (transfer == null) {
            ServerTransfers.send(player, menu, id, TransferStatus.FAILED, 0, Component.translatable("gui.computercraft.transfer.busy"));
            return;
        }
        current = transfer;

        if (kind != TransferKind.WRITE_FILE) {
            proceed(player, transfer);
            return;
        }

        ComputerFiles files;
        try {
            files = ComputerFiles.open(computer);
        } catch (IOException e) {
            close();
            ServerTransfers.send(player, menu, id, TransferStatus.FAILED, 0, Component.literal(String.valueOf(e.getMessage())));
            return;
        }

        var server = computer.getLevel().getServer();
        var target = path;
        checkingTarget = true;
        ServerTransfers.IO.execute(() -> {
            var problem = ServerTransfers.checkTarget(files, target, overwrite);
            server.execute(() -> {
                checkingTarget = false;
                if (current != transfer) return;
                if (problem != null) {
                    close();
                    ServerTransfers.send(player, menu, id, problem.status(), 0, problem.message());
                } else {
                    proceed(player, transfer);
                }
            });
        });
    }

    private void proceed(ServerPlayer player, IncomingTransfer transfer) {
        if (transfer.isComplete()) {
            complete(player, transfer);
        } else {
            ServerTransfers.send(player, menu, transfer.id(), TransferStatus.ACK, 0, null);
        }
    }

    public void chunk(ServerPlayer player, int id, int offset, ByteBuffer data) {
        var transfer = current;
        if (transfer == null || transfer.id() != id) return;

        if (transfer.isAborted()) {
            current = null;
            ServerTransfers.send(player, menu, id, TransferStatus.FAILED, transfer.received(), Component.translatable("gui.computercraft.transfer.timed_out"));
            return;
        }

        if (!transfer.append(offset, data)) {
            close();
            ServerTransfers.send(player, menu, id, TransferStatus.FAILED, transfer.received(), Component.translatable("gui.computercraft.transfer.corrupted"));
            return;
        }

        if (transfer.isComplete()) {
            complete(player, transfer);
        } else {
            ServerTransfers.send(player, menu, id, TransferStatus.ACK, transfer.received(), null);
        }
    }

    public void cancel(int id) {
        var transfer = current;
        if (transfer != null && transfer.id() == id) close();
    }

    private void complete(ServerPlayer player, IncomingTransfer transfer) {
        current = null;
        ServerTransfers.finish(player, menu, computer, input, transfer);
    }

    boolean tryBeginRead() {
        if (busyReading) return false;
        busyReading = true;
        return true;
    }

    void endRead() {
        busyReading = false;
    }

    int nextExportId() {
        return ++nextExportId;
    }

    void startExport(ExportSender sender) {
        export = sender;
        sender.pump();
    }

    void exportDone(ExportSender sender) {
        if (export != sender) return;
        export = null;
        endRead();
    }

    public void dispose() {
        close();
        var sender = export;
        export = null;
        if (sender != null) sender.stop();
    }

    public void close() {
        var transfer = current;
        current = null;
        if (transfer != null) {
            ServerTransfers.release(transfer);
            transfer.abort();
        }
    }
}
