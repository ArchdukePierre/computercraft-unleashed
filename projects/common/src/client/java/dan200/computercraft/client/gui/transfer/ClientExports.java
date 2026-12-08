// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.transfer;

import dan200.computercraft.shared.computer.transfer.FileBrowser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

public final class ClientExports {
    private static final Logger LOG = LoggerFactory.getLogger(ClientExports.class);

    private static final int MAX_SIZE = FileBrowser.MAX_EXPORT;

    private static final Set<String> RESERVED_NAMES = Set.of(
        "con", "prn", "aux", "nul", "conin$", "conout$",
        "com0", "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9", "com¹", "com²", "com³",
        "lpt0", "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9", "lpt¹", "lpt²", "lpt³"
    );

    public static final int MAX_IN_MEMORY = 8 * 1024 * 1024;

    private @Nullable String requestedPath;
    private int exportId = -1;
    private byte @Nullable [] buffer;
    private int received;
    private boolean toMemory;

    public void expect(String path) {
        expect(path, false);
    }

    public void expect(String path, boolean toMemory) {
        requestedPath = path;
        exportId = -1;
        buffer = null;
        received = 0;
        this.toMemory = toMemory;
    }

    public void cancel() {
        requestedPath = null;
        buffer = null;
    }

    public boolean isBusy() {
        return requestedPath != null;
    }

    public @Nullable Outcome onChunk(int computerId, int id, String path, int totalSize, int offset, byte[] data, @Nullable Component error) {
        var requested = requestedPath;
        if (requested == null || !requested.equals(path)) return null;

        if (error != null) {
            requestedPath = null;
            buffer = null;
            return new Outcome(false, error, null);
        }

        if (exportId == -1) {
            var limit = toMemory ? MAX_IN_MEMORY : MAX_SIZE;
            if (offset != 0 || totalSize < 0 || totalSize > limit) return fail(Component.translatable("gui.computercraft.transfer.too_large", limit));
            exportId = id;
            buffer = new byte[totalSize];
            received = 0;
        }

        var buffer = this.buffer;
        if (id != exportId || buffer == null || offset != received || data.length > buffer.length - received) {
            return fail(Component.translatable("gui.computercraft.transfer.corrupted"));
        }

        System.arraycopy(data, 0, buffer, received, data.length);
        received += data.length;
        if (received < buffer.length) return null;

        requestedPath = null;
        this.buffer = null;
        if (toMemory) return new Outcome(true, Component.empty(), null, buffer);
        try {
            var target = resolve(exportFolder(computerId), path);
            var parent = target.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.write(target, buffer);
            return new Outcome(true, Component.translatable("gui.computercraft.transfer.exported", "/" + path), target);
        } catch (IOException | IllegalArgumentException e) {
            LOG.warn("Failed to save exported file /{}", path, e);
            return new Outcome(false, Component.literal(String.valueOf(e.getMessage())), null);
        }
    }

    private Outcome fail(Component message) {
        requestedPath = null;
        buffer = null;
        return new Outcome(false, message, null);
    }

    public static Path exportFolder(int computerId) {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("computercraft").resolve("exports")
            .resolve(computerId >= 0 ? "computer_" + computerId : "computer").toAbsolutePath().normalize();
    }

    static Path resolve(Path folder, String path) {
        var target = folder;
        var any = false;
        for (var part : path.split("/", -1)) {
            if (part.isEmpty()) continue;
            if (!isSafeName(part)) throw new IllegalArgumentException("Unsafe file name: " + part);
            target = target.resolve(part);
            any = true;
        }
        if (!any) throw new IllegalArgumentException("Empty path");

        target = target.normalize();
        if (!target.startsWith(folder) || target.equals(folder)) throw new IllegalArgumentException("Path escapes the export folder");
        return target;
    }

    static boolean isSafeName(String name) {
        if (name.length() > 255 || name.equals(".") || name.equals("..")) return false;
        if (name.endsWith(".") || name.endsWith(" ") || name.startsWith(" ")) return false;
        for (var i = 0; i < name.length(); i++) {
            var c = name.charAt(i);
            if (c < 32 || "<>:\"/\\|?*".indexOf(c) >= 0) return false;
        }
        var stem = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
        return !RESERVED_NAMES.contains(stem.strip().toLowerCase(Locale.ROOT));
    }

    @SuppressWarnings("ArrayRecordComponent")
    public record Outcome(boolean success, Component message, @Nullable Path file, byte @Nullable [] data) {
        public Outcome(boolean success, Component message, @Nullable Path file) {
            this(success, message, file, null);
        }
    }
}
