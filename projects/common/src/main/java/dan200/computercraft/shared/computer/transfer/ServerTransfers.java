// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.transfer;

import dan200.computercraft.core.input.ComputerInput;
import dan200.computercraft.core.util.ThreadUtils;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.config.Config;
import dan200.computercraft.shared.network.client.TransferStatusClientMessage;
import dan200.computercraft.shared.network.server.ServerNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public final class ServerTransfers {
    private static final Logger LOG = LoggerFactory.getLogger(ServerTransfers.class);

    public static final int MAX_CHUNK = 30 * 1024;

    public static final int MAX_PATH = 256;

    private static final long IDLE_NANOS = TimeUnit.SECONDS.toNanos(30);
    private static final long MIN_BUDGET = 64L * 1024 * 1024;

    private static final Set<Reservation> active = ConcurrentHashMap.newKeySet();
    private static final AtomicLong reserved = new AtomicLong();

    static final ExecutorService IO = Executors.newSingleThreadExecutor(ThreadUtils.factory("Transfer"));

    private ServerTransfers() {
    }

    static long budget() {
        return Math.max(MIN_BUDGET, 4L * Config.uploadMaxSize);
    }

    static @Nullable IncomingTransfer reserve(int id, TransferKind kind, String path, boolean overwrite, int totalSize, byte[] checksum) {
        var transfer = new IncomingTransfer(id, kind, path, overwrite, totalSize, checksum);
        return reserve(transfer) ? transfer : null;
    }

    public static boolean reserve(Reservation reservation) {
        var size = reservation.reservedBytes();
        if (size < 0) return false;
        if (tryReserve(size)) {
            active.add(reservation);
            return true;
        }

        for (var other : active) {
            if (other.idleNanos() > IDLE_NANOS) {
                release(other);
                other.abort();
            }
        }

        if (tryReserve(size)) {
            active.add(reservation);
            return true;
        }
        return false;
    }

    private static boolean tryReserve(long size) {
        var budget = budget();
        while (true) {
            var current = reserved.get();
            if (current + size > budget) return false;
            if (reserved.compareAndSet(current, current + size)) return true;
        }
    }

    public static void release(Reservation reservation) {
        if (active.remove(reservation)) reserved.addAndGet(-reservation.reservedBytes());
    }

    static @Nullable Result checkTarget(ComputerFiles files, String path, boolean overwrite) {
        try {
            if (files.exists(path)) {
                if (files.isDirectory(path)) return Result.failed(Component.translatable("gui.computercraft.transfer.is_directory", "/" + path));
                if (!overwrite) return new Result(TransferStatus.EXISTS, Component.translatable("gui.computercraft.transfer.exists", "/" + path));
            }
            if (files.isReadOnly(path)) return Result.failed(Component.translatable("gui.computercraft.transfer.read_only", "/" + path));
            return null;
        } catch (IOException | RuntimeException e) {
            LOG.debug("Failed to check /{}", path, e);
            return Result.failed(Component.literal(String.valueOf(e.getMessage())));
        }
    }

    static void finish(ServerPlayer player, AbstractContainerMenu menu, ServerComputer computer, ComputerInput input, IncomingTransfer transfer) {
        if (!transfer.checksumMatches()) {
            release(transfer);
            send(player, menu, transfer, Result.failed(Component.translatable("gui.computercraft.transfer.corrupted")));
            return;
        }

        switch (transfer.kind()) {
            case PASTE -> {
                release(transfer);
                if (!computer.isOn()) {
                    send(player, menu, transfer, Result.failed(Component.translatable("gui.computercraft.transfer.computer_off")));
                    return;
                }
                var text = sanitisePaste(transfer.bytes());
                if (text.length > 0) input.paste(ByteBuffer.wrap(text).asReadOnlyBuffer());
                send(player, menu, transfer, new Result(TransferStatus.DONE, Component.translatable("gui.computercraft.transfer.pasted", text.length)));
            }
            case WRITE_FILE -> writeFile(player, menu, computer, transfer);
        }
    }

    private static void writeFile(ServerPlayer player, AbstractContainerMenu menu, ServerComputer computer, IncomingTransfer transfer) {
        ComputerFiles files;
        try {
            files = ComputerFiles.open(computer);
        } catch (IOException e) {
            release(transfer);
            send(player, menu, transfer, Result.failed(Component.literal(String.valueOf(e.getMessage()))));
            return;
        }

        var server = computer.getLevel().getServer();
        var path = transfer.path();
        var bytes = transfer.bytes();
        IO.execute(() -> {
            Result result;
            try {
                if (files.exists(path) && files.isDirectory(path)) {
                    result = Result.failed(Component.translatable("gui.computercraft.transfer.is_directory", "/" + path));
                } else if (files.exists(path) && !transfer.overwrite()) {
                    result = new Result(TransferStatus.EXISTS, Component.translatable("gui.computercraft.transfer.exists", "/" + path));
                } else {
                    files.write(path, bytes);
                    result = new Result(TransferStatus.DONE, Component.translatable("gui.computercraft.transfer.written", bytes.length, "/" + path));
                }
            } catch (IOException | RuntimeException e) {
                LOG.debug("Failed to write /{} for {}", path, player.getScoreboardName(), e);
                result = Result.failed(Component.literal(String.valueOf(e.getMessage())));
            }

            var finalResult = result;
            server.execute(() -> {
                release(transfer);
                send(player, menu, transfer, finalResult);
            });
        });
    }

    static byte[] sanitisePaste(byte[] bytes) {
        var out = new byte[bytes.length];
        var length = 0;
        var lastWasCr = false;
        for (var b : bytes) {
            var wasCr = lastWasCr;
            lastWasCr = b == '\r';
            if (b == 0 || (b == '\n' && wasCr)) continue;
            out[length++] = b == '\r' ? (byte) '\n' : b;
        }
        return length == out.length ? out : Arrays.copyOf(out, length);
    }

    static void send(ServerPlayer player, AbstractContainerMenu menu, IncomingTransfer transfer, Result result) {
        send(player, menu, transfer.id(), result.status(), transfer.received(), result.message());
    }

    static void send(ServerPlayer player, AbstractContainerMenu menu, int id, TransferStatus status, int received, @Nullable Component message) {
        if (player.hasDisconnected()) return;
        ServerNetworking.sendToPlayer(new TransferStatusClientMessage(menu.containerId, id, status, received, message), player);
    }

    public interface Reservation {
        long reservedBytes();

        long idleNanos();

        void abort();
    }

    record Result(TransferStatus status, @Nullable Component message) {
        static Result failed(Component message) {
            return new Result(TransferStatus.FAILED, message);
        }
    }
}
