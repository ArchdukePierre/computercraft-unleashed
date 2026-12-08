// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.transfer;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.filesystem.MountConstants;
import dan200.computercraft.api.filesystem.WritableMount;
import dan200.computercraft.core.filesystem.FileSystem;
import dan200.computercraft.core.filesystem.FileSystemException;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.config.Config;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ComputerFiles {
    private final @Nullable FileSystem fileSystem;
    private final @Nullable MinecraftServer server;
    private final int computerId;
    private @Nullable WritableMount mount;

    private ComputerFiles(@Nullable FileSystem fileSystem, @Nullable MinecraftServer server, int computerId) {
        this.fileSystem = fileSystem;
        this.server = server;
        this.computerId = computerId;
    }

    public static ComputerFiles open(ServerComputer computer) throws IOException {
        if (computer.isOn()) {
            var fileSystem = computer.getRunningFileSystem();
            if (fileSystem == null) throw new IOException("The computer is starting. Try again in a moment.");
            return new ComputerFiles(fileSystem, null, computer.getID());
        }

        if (computer.getID() < 0) throw new IOException("This computer has no files yet. Turn it on once first.");
        return new ComputerFiles(null, computer.getLevel().getServer(), computer.getID());
    }

    public static @Nullable String sanitise(String path) {
        var clean = FileSystem.sanitizePath(path, false);
        if (clean.equals("..") || clean.startsWith("../")) return null;
        return clean;
    }

    public boolean isRunning() {
        return fileSystem != null;
    }

    public boolean exists(String path) throws IOException {
        if (fileSystem != null) return wrap(() -> fileSystem.exists(path));
        return requireMount().exists(path);
    }

    public boolean isDirectory(String path) throws IOException {
        if (fileSystem != null) return wrap(() -> fileSystem.isDir(path));
        return requireMount().isDirectory(path);
    }

    public boolean isReadOnly(String path) throws IOException {
        if (fileSystem != null) return wrap(() -> fileSystem.isReadOnly(path));
        return false;
    }

    public long size(String path) throws IOException {
        if (fileSystem != null) return wrap(() -> fileSystem.getSize(path));
        return requireMount().getSize(path);
    }

    public List<Entry> list(String path, int limit) throws IOException {
        List<String> names;
        if (fileSystem != null) {
            names = new ArrayList<>(wrap(() -> fileSystem.list(path)));
        } else {
            names = new ArrayList<>();
            requireMount().list(path, names);
        }
        if (names.size() > limit) {
            names.sort(String::compareToIgnoreCase);
            names = names.subList(0, limit);
        }

        var entries = new ArrayList<Entry>(names.size());
        for (var name : names) {
            var child = path.isEmpty() ? name : path + "/" + name;
            var directory = isDirectory(child);
            entries.add(new Entry(name, directory, directory ? 0 : safeSize(child)));
        }
        entries.sort((a, b) -> a.directory() != b.directory() ? (a.directory() ? -1 : 1) : a.name().compareToIgnoreCase(b.name()));
        return entries;
    }

    private long safeSize(String path) {
        try {
            return size(path);
        } catch (IOException e) {
            return 0;
        }
    }

    public byte[] read(String path, int maxSize) throws IOException {
        if (isDirectory(path)) throw new IOException("/" + path + " is a directory");
        var size = size(path);
        if (size > maxSize) throw new IOException("/" + path + " is larger than the transfer limit (" + maxSize + " bytes)");

        if (fileSystem != null) {
            var handle = wrap(() -> fileSystem.openForRead(path));
            try {
                return readAll(handle.get(), (int) size, maxSize);
            } finally {
                handle.close();
            }
        } else {
            try (var channel = requireMount().openForRead(path)) {
                return readAll(channel, (int) size, maxSize);
            }
        }
    }

    private static byte[] readAll(SeekableByteChannel channel, int expected, int maxSize) throws IOException {
        var buffer = ByteBuffer.allocate(Math.min(Math.max(expected, 0), maxSize));
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) < 0) break;
        }
        buffer.flip();
        return buffer.remaining() == buffer.capacity() ? buffer.array() : Arrays.copyOf(buffer.array(), buffer.remaining());
    }

    public void write(String path, byte[] data) throws IOException {
        var parent = FileSystem.getDirectory(path);
        if (fileSystem != null) {
            if (wrap(() -> fileSystem.isReadOnly(path))) throw new IOException("/" + path + " is read only");
            if (!parent.isEmpty() && !wrap(() -> fileSystem.exists(parent))) wrapVoid(() -> fileSystem.makeDir(parent));

            var handle = wrap(() -> fileSystem.openForWrite(path, MountConstants.WRITE_OPTIONS));
            try {
                writeAll(handle.get(), data);
            } finally {
                handle.close();
            }
        } else {
            var mount = requireMount();
            if (!parent.isEmpty() && !mount.exists(parent)) mount.makeDirectory(parent);
            try (var channel = mount.openFile(path, MountConstants.WRITE_OPTIONS)) {
                writeAll(channel, data);
            }
        }
    }

    public void makeDirectory(String path) throws IOException {
        if (path.isEmpty()) throw new IOException("A folder needs a name");
        if (exists(path)) throw new IOException("/" + path + " already exists");
        if (fileSystem != null) {
            if (wrap(() -> fileSystem.isReadOnly(path))) throw new IOException("/" + path + " is read only");
            wrapVoid(() -> fileSystem.makeDir(path));
        } else {
            requireMount().makeDirectory(path);
        }
    }

    public void delete(String path) throws IOException {
        if (path.isEmpty()) throw new IOException("The top folder cannot be deleted");
        if (!exists(path)) throw new IOException("/" + path + " does not exist");
        if (fileSystem != null) {
            if (wrap(() -> fileSystem.isReadOnly(path))) throw new IOException("/" + path + " is read only");
            wrapVoid(() -> fileSystem.delete(path));
        } else {
            requireMount().delete(path);
        }
    }

    public void move(String from, String to) throws IOException {
        if (from.isEmpty() || to.isEmpty()) throw new IOException("The top folder cannot be moved");
        if (to.equals(from) || to.startsWith(from + "/")) throw new IOException("A folder cannot be moved inside itself");
        if (!exists(from)) throw new IOException("/" + from + " does not exist");
        if (exists(to)) throw new IOException("/" + to + " already exists");

        var parent = FileSystem.getDirectory(to);
        if (fileSystem != null) {
            if (!parent.isEmpty() && !wrap(() -> fileSystem.exists(parent))) wrapVoid(() -> fileSystem.makeDir(parent));
            wrapVoid(() -> fileSystem.move(from, to));
        } else {
            var mount = requireMount();
            if (!parent.isEmpty() && !mount.exists(parent)) mount.makeDirectory(parent);
            mount.rename(from, to);
        }
    }

    private static void writeAll(SeekableByteChannel channel, byte[] data) throws IOException {
        var buffer = ByteBuffer.wrap(data);
        while (buffer.hasRemaining()) channel.write(buffer);
    }

    private synchronized WritableMount requireMount() {
        var mount = this.mount;
        if (mount != null) return mount;
        if (server == null) throw new IllegalStateException("No mount");
        return this.mount = ComputerCraftAPI.createSaveDirMount(server, "computer/" + computerId, Config.capacity(Config.computerSpaceLimit));
    }

    private interface FsAction<T> {
        T run() throws FileSystemException;
    }

    private interface FsVoidAction {
        void run() throws FileSystemException;
    }

    private static <T> T wrap(FsAction<T> action) throws IOException {
        try {
            return action.run();
        } catch (FileSystemException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    private static void wrapVoid(FsVoidAction action) throws IOException {
        try {
            action.run();
        } catch (FileSystemException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    public record Entry(String name, boolean directory, long size) {
    }
}
