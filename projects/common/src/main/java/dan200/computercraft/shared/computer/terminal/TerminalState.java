// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.terminal;

import dan200.computercraft.core.terminal.Palette;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

/**
 * A snapshot of a terminal's state, either complete or incremental.
 * <p>
 * A complete snapshot describes every row of the terminal. An incremental snapshot (a "delta") only holds the rows which
 * changed after a given {@linkplain #getBaseVersion() base version}, plus how far the terminal scrolled since then. A
 * delta can only be applied to a terminal which was last synced to exactly that base version, see
 * {@link NetworkedTerminal#readDelta(TerminalState)}.
 * <p>
 * The cursor and palette are small, and so are always sent in full.
 */
public class TerminalState {
    private static final int MAX_DIMENSION = 4096;

    private static final int PALETTE_BYTES = Palette.PALETTE_SIZE * 3;

    public static final long FULL = -1;

    private final boolean colour;
    final int width;
    final int height;
    final int cursorX;
    final int cursorY;
    final boolean cursorBlink;
    final int cursorBgColour;
    final int cursorFgColour;
    final long version;
    final long baseVersion;
    final int scroll;
    final int @Nullable [] rows;
    final byte[] contents;

    TerminalState(
        boolean colour, int width, int height, int cursorX, int cursorY, boolean cursorBlink, int cursorFgColour, int cursorBgColour,
        long version, long baseVersion, int scroll, int @Nullable [] rows, byte[] contents
    ) {
        this.colour = colour;
        this.width = width;
        this.height = height;
        this.cursorX = cursorX;
        this.cursorY = cursorY;
        this.cursorBlink = cursorBlink;
        this.cursorFgColour = cursorFgColour;
        this.cursorBgColour = cursorBgColour;
        this.version = version;
        this.baseVersion = baseVersion;
        this.scroll = scroll;
        this.rows = rows;
        this.contents = contents;
    }

    @Contract("null -> null; !null -> !null")
    public static @Nullable TerminalState create(@Nullable NetworkedTerminal terminal) {
        return terminal == null ? null : terminal.write();
    }

    public static TerminalState createUpdate(NetworkedTerminal terminal, long baseVersion) {
        return terminal.writeDelta(baseVersion);
    }

    public TerminalState(FriendlyByteBuf buf) {
        colour = buf.readBoolean();
        width = buf.readVarInt();
        height = buf.readVarInt();
        if (width < 0 || height < 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
            throw new DecoderException("Invalid terminal size " + width + "x" + height);
        }

        cursorX = buf.readVarInt();
        cursorY = buf.readVarInt();
        cursorBlink = buf.readBoolean();

        var cursorColour = buf.readByte();
        this.cursorBgColour = (cursorColour >> 4) & 0xF;
        this.cursorFgColour = cursorColour & 0xF;

        version = buf.readVarLong();
        if (buf.readBoolean()) {
            baseVersion = buf.readVarLong();
            scroll = buf.readVarInt();
            var count = buf.readVarInt();
            if (count < 0 || count > height) throw new DecoderException("Invalid row count " + count);

            var rows = this.rows = new int[count];
            var last = -1;
            for (var i = 0; i < count; i++) {
                var row = buf.readVarInt();
                if (row <= last || row >= height) throw new DecoderException("Invalid row " + row);
                rows[i] = last = row;
            }
        } else {
            baseVersion = FULL;
            scroll = 0;
            rows = null;
        }

        contents = buf.readByteArray();
        if (contents.length != expectedLength(width, rows == null ? height : rows.length)) {
            throw new DecoderException("Terminal contents have the wrong length");
        }
    }

    static int expectedLength(int width, int rows) {
        return width * rows * 2 + PALETTE_BYTES;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBoolean(colour);
        buf.writeVarInt(width);
        buf.writeVarInt(height);
        buf.writeVarInt(cursorX);
        buf.writeVarInt(cursorY);
        buf.writeBoolean(cursorBlink);
        buf.writeByte(cursorBgColour << 4 | cursorFgColour);

        buf.writeVarLong(version);
        var rows = this.rows;
        if (rows == null) {
            buf.writeBoolean(false);
        } else {
            buf.writeBoolean(true);
            buf.writeVarLong(baseVersion);
            buf.writeVarInt(scroll);
            buf.writeVarInt(rows.length);
            for (var row : rows) buf.writeVarInt(row);
        }

        buf.writeByteArray(contents);
    }

    public int size() {
        return contents.length;
    }

    public boolean isDelta() {
        return rows != null;
    }

    public long getVersion() {
        return version;
    }

    public long getBaseVersion() {
        return baseVersion;
    }

    public boolean apply(NetworkedTerminal terminal) {
        if (rows == null) {
            terminal.read(this);
            return true;
        } else {
            return terminal.readDelta(this);
        }
    }

    public NetworkedTerminal create() {
        if (rows != null) throw new IllegalStateException("Cannot create a terminal from an incremental update");
        var terminal = new NetworkedTerminal(width, height, colour);
        terminal.read(this);
        return terminal;
    }
}
