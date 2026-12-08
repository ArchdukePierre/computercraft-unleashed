// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.transfer;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

public final class IncomingTransfer implements ServerTransfers.Reservation {
    public static final int CHECKSUM_LENGTH = 32;
    private static final int INITIAL_CAPACITY = 64 * 1024;

    private final int id;
    private final TransferKind kind;
    private final String path;
    private final boolean overwrite;
    private final int totalSize;
    private final byte[] checksum;

    private byte[] buffer = new byte[0];
    private int received;
    private volatile long lastActivity = System.nanoTime();
    private volatile boolean aborted;

    IncomingTransfer(int id, TransferKind kind, String path, boolean overwrite, int totalSize, byte[] checksum) {
        this.id = id;
        this.kind = kind;
        this.path = path;
        this.overwrite = overwrite;
        this.totalSize = totalSize;
        this.checksum = checksum;
    }

    public int id() {
        return id;
    }

    public TransferKind kind() {
        return kind;
    }

    public String path() {
        return path;
    }

    public boolean overwrite() {
        return overwrite;
    }

    public int totalSize() {
        return totalSize;
    }

    public int received() {
        return received;
    }

    public boolean isComplete() {
        return received == totalSize;
    }

    @Override
    public long reservedBytes() {
        return totalSize;
    }

    @Override
    public long idleNanos() {
        return System.nanoTime() - lastActivity;
    }

    @Override
    public void abort() {
        aborted = true;
        buffer = new byte[0];
    }

    public boolean isAborted() {
        return aborted;
    }

    public boolean append(int offset, ByteBuffer data) {
        var length = data.remaining();
        if (aborted || offset != received || length > totalSize - received) return false;

        var needed = received + length;
        if (needed > buffer.length) {
            var capacity = Math.max(needed, Math.min(totalSize, Math.max(INITIAL_CAPACITY, buffer.length * 2)));
            buffer = Arrays.copyOf(buffer, capacity);
        }

        data.duplicate().get(buffer, received, length);
        received = needed;
        lastActivity = System.nanoTime();
        return true;
    }

    public boolean checksumMatches() {
        return Arrays.equals(checksum, digest(buffer, received));
    }

    public byte[] bytes() {
        return buffer.length == received ? buffer : Arrays.copyOf(buffer, received);
    }

    public static byte[] digest(byte[] data, int length) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(data, 0, length);
            return digest.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
