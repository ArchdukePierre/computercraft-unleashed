// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.transfer;

import dan200.computercraft.core.filesystem.FileSystem;
import dan200.computercraft.shared.computer.core.ComputerOwnership;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.config.Config;
import dan200.computercraft.shared.network.client.FileExportClientMessage;
import dan200.computercraft.shared.network.client.FileListClientMessage;
import dan200.computercraft.shared.network.server.ServerNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.io.IOException;
import java.util.List;

public final class FileBrowser {
    public static final int MAX_ENTRIES = 2048;

    public static final int EXPORT_CHUNK = 256 * 1024;

    public static final int MAX_EXPORT = 256 * 1024 * 1024;

    public enum Action {
        LIST,
        EXPORT,
        MAKE_DIRECTORY,
        DELETE,
        MOVE,
    }

    private FileBrowser() {
    }

    public static void handle(ServerPlayer player, AbstractContainerMenu menu, ServerComputer computer, TransferReceiver transfers, Action action, String rawPath) {
        handle(player, menu, computer, transfers, 0, action, rawPath, "");
    }

    public static void handle(
        ServerPlayer player, AbstractContainerMenu menu, ServerComputer computer, TransferReceiver transfers,
        int requestId, Action action, String rawPath, String rawTarget
    ) {
        var reads = action == Action.LIST || action == Action.EXPORT;
        if (!(reads ? ComputerOwnership.canReadFiles(player, computer) : ComputerOwnership.canManage(player, computer))) {
            var watching = !reads && ComputerOwnership.canReadFiles(player, computer);
            reply(player, menu, computer, requestId, action, rawPath, watching ? ComputerOwnership.watchingMessage() : ComputerOwnership.deniedMessage());
            return;
        }

        var path = ComputerFiles.sanitise(rawPath);
        if (path == null) {
            reply(player, menu, computer, requestId, action, rawPath, Component.translatable("gui.computercraft.transfer.bad_path", rawPath));
            return;
        }

        var target = action == Action.MOVE ? ComputerFiles.sanitise(rawTarget) : "";
        if (target == null) {
            reply(player, menu, computer, requestId, action, rawPath, Component.translatable("gui.computercraft.transfer.bad_path", rawTarget));
            return;
        }

        if (!transfers.tryBeginRead()) {
            reply(player, menu, computer, requestId, action, path, Component.translatable("gui.computercraft.transfer.busy"));
            return;
        }

        ComputerFiles files;
        try {
            files = ComputerFiles.open(computer);
        } catch (IOException e) {
            transfers.endRead();
            reply(player, menu, computer, requestId, action, path, Component.literal(String.valueOf(e.getMessage())));
            return;
        }

        var server = computer.getLevel().getServer();
        var computerId = computer.getID();
        switch (action) {
            case LIST -> ServerTransfers.IO.execute(() -> {
                List<ComputerFiles.Entry> entries;
                Component error = null;
                try {
                    entries = files.list(path, MAX_ENTRIES);
                } catch (IOException | RuntimeException e) {
                    entries = List.of();
                    error = Component.literal(String.valueOf(e.getMessage()));
                }

                var finalEntries = List.copyOf(entries);
                var finalError = error;
                server.execute(() -> {
                    transfers.endRead();
                    if (player.hasDisconnected()) return;
                    ServerNetworking.sendToPlayer(new FileListClientMessage(menu.containerId, computerId, requestId, path, finalEntries, finalError), player);
                });
            });
            case MAKE_DIRECTORY, DELETE, MOVE -> ServerTransfers.IO.execute(() -> {
                Component error = null;
                try {
                    switch (action) {
                        case MAKE_DIRECTORY -> files.makeDirectory(path);
                        case DELETE -> files.delete(path);
                        case MOVE -> files.move(path, target);
                        default -> throw new IllegalStateException("Unexpected " + action);
                    }
                } catch (IOException | RuntimeException e) {
                    error = Component.literal(String.valueOf(e.getMessage()));
                }

                var folder = FileSystem.getDirectory(action == Action.MOVE ? target : path);
                List<ComputerFiles.Entry> entries = List.of();
                if (error == null) {
                    try {
                        entries = files.list(folder, MAX_ENTRIES);
                    } catch (IOException | RuntimeException e) {
                        error = Component.literal(String.valueOf(e.getMessage()));
                    }
                }

                var finalEntries = List.copyOf(entries);
                var finalError = error;
                server.execute(() -> {
                    transfers.endRead();
                    if (player.hasDisconnected()) return;
                    ServerNetworking.sendToPlayer(new FileListClientMessage(menu.containerId, computerId, requestId, folder, finalEntries, finalError), player);
                });
            });
            case EXPORT -> {
                var exportId = transfers.nextExportId();
                var maxSize = Math.min(Config.uploadMaxSize, MAX_EXPORT);
                ServerTransfers.IO.execute(() -> {
                    byte[] data = null;
                    Component error = null;
                    if (player.containerMenu == menu) {
                        try {
                            data = files.read(path, maxSize);
                        } catch (IOException | RuntimeException e) {
                            error = Component.literal(String.valueOf(e.getMessage()));
                        }
                    }

                    var finalData = data;
                    var finalError = error;
                    server.execute(() -> {
                        if (player.hasDisconnected() || player.containerMenu != menu) {
                            transfers.endRead();
                            return;
                        }
                        if (finalData == null) {
                            transfers.endRead();
                            if (finalError != null) {
                                ServerNetworking.sendToPlayer(FileExportClientMessage.error(menu.containerId, computerId, exportId, path, finalError), player);
                            }
                            return;
                        }

                        var sender = new ExportSender(player, menu, transfers, computerId, exportId, path, finalData);
                        if (!ServerTransfers.reserve(sender)) {
                            transfers.endRead();
                            ServerNetworking.sendToPlayer(FileExportClientMessage.error(
                                menu.containerId, computerId, exportId, path, Component.translatable("gui.computercraft.transfer.busy")
                            ), player);
                            return;
                        }
                        transfers.startExport(sender);
                    });
                });
            }
        }
    }

    private static void reply(ServerPlayer player, AbstractContainerMenu menu, ServerComputer computer, int requestId, Action action, String path, Component error) {
        switch (action) {
            case LIST, MAKE_DIRECTORY, DELETE, MOVE ->
                ServerNetworking.sendToPlayer(new FileListClientMessage(menu.containerId, computer.getID(), requestId, path, List.of(), error), player);
            case EXPORT -> ServerNetworking.sendToPlayer(FileExportClientMessage.error(menu.containerId, computer.getID(), 0, path, error), player);
        }
    }
}
