// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dan200.computercraft.shared.computer.terminal;

import dan200.computercraft.core.terminal.Palette;
import dan200.computercraft.core.terminal.Terminal;
import dan200.computercraft.core.util.Colour;
import net.minecraft.nbt.CompoundTag;

public class NetworkedTerminal extends Terminal {
    public NetworkedTerminal(int width, int height, boolean colour) {
        super(width, height, colour);
    }

    public NetworkedTerminal(int width, int height, boolean colour, Runnable changedCallback) {
        super(width, height, colour, changedCallback);
    }

    private long syncedVersion = TerminalState.FULL;

    public synchronized long getSyncedVersion() {
        return syncedVersion;
    }

    synchronized TerminalState write() {
        var contents = new byte[TerminalState.expectedLength(width, height)];
        var idx = 0;
        for (var y = 0; y < height; y++) idx = writeRow(contents, idx, y);
        idx = writePalette(contents, idx);

        assert idx == contents.length;
        return new TerminalState(
            colour, width, height, cursorX, cursorY, cursorBlink, cursorColour, cursorBackgroundColour,
            getChangeVersion(), TerminalState.FULL, 0, null, contents
        );
    }

    synchronized TerminalState writeDelta(long baseVersion) {
        if (!canUpdateFrom(baseVersion)) return write();

        var scroll = getScrollSince(baseVersion);
        if (scroll == UNKNOWN_SCROLL) return write();

        var changed = 0;
        for (var y = 0; y < height; y++) {
            if (rowVersions[y] > baseVersion) changed++;
        }

        if (changed >= height) return write();

        var rows = new int[changed];
        var contents = new byte[TerminalState.expectedLength(width, changed)];
        var idx = 0;
        var row = 0;
        for (var y = 0; y < height; y++) {
            if (rowVersions[y] <= baseVersion) continue;
            rows[row++] = y;
            idx = writeRow(contents, idx, y);
        }
        idx = writePalette(contents, idx);

        assert idx == contents.length;
        return new TerminalState(
            colour, width, height, cursorX, cursorY, cursorBlink, cursorColour, cursorBackgroundColour,
            getChangeVersion(), baseVersion, (int) Math.max(-height, Math.min(height, scroll)), rows, contents
        );
    }

    private int writeRow(byte[] contents, int idx, int y) {
        var text = this.text[y];
        var textColour = this.textColour[y];
        var backColour = backgroundColour[y];

        for (var x = 0; x < width; x++) contents[idx++] = (byte) (text.charAt(x) & 0xFF);
        for (var x = 0; x < width; x++) {
            contents[idx++] = (byte) (getColour(backColour.charAt(x), Colour.BLACK) << 4 | getColour(textColour.charAt(x), Colour.WHITE));
        }
        return idx;
    }

    private int writePalette(byte[] contents, int idx) {
        for (var i = 0; i < Palette.PALETTE_SIZE; i++) {
            for (var channel : palette.getColour(i)) contents[idx++] = (byte) ((int) (channel * 0xFF) & 0xFF);
        }
        return idx;
    }

    synchronized void read(TerminalState state) {
        if (state.isDelta()) throw new IllegalArgumentException("Use readDelta for incremental updates");

        resize(state.width, state.height);
        var contents = state.contents;
        var idx = 0;
        for (var y = 0; y < height; y++) idx = readRow(contents, idx, y);
        readTail(state, contents, idx);
    }

    synchronized boolean readDelta(TerminalState state) {
        var rows = state.rows;
        if (rows == null) throw new IllegalArgumentException("Use read for complete snapshots");
        if (syncedVersion == TerminalState.FULL || syncedVersion != state.baseVersion) return false;
        if (state.width != width || state.height != height) return false;

        if (state.scroll != 0) scroll(state.scroll);

        var contents = state.contents;
        var idx = 0;
        for (var row : rows) idx = readRow(contents, idx, row);
        readTail(state, contents, idx);
        return true;
    }

    private int readRow(byte[] contents, int idx, int y) {
        var text = this.text[y];
        var textColour = this.textColour[y];
        var backColour = backgroundColour[y];

        for (var x = 0; x < width; x++) text.setChar(x, (char) (contents[idx++] & 0xFF));
        for (var x = 0; x < width; x++) {
            var colour = contents[idx++];
            backColour.setChar(x, BASE_16.charAt((colour >> 4) & 0xF));
            textColour.setChar(x, BASE_16.charAt(colour & 0xF));
        }
        return idx;
    }

    private void readTail(TerminalState state, byte[] contents, int idx) {
        cursorX = state.cursorX;
        cursorY = state.cursorY;
        cursorBlink = state.cursorBlink;
        cursorBackgroundColour = state.cursorBgColour;
        this.cursorColour = state.cursorFgColour;

        for (var i = 0; i < Palette.PALETTE_SIZE; i++) {
            var r = (contents[idx++] & 0xFF) / 255.0;
            var g = (contents[idx++] & 0xFF) / 255.0;
            var b = (contents[idx++] & 0xFF) / 255.0;
            palette.setColour(i, r, g, b);
        }

        assert idx == contents.length;
        syncedVersion = state.version;
        setChanged();
    }

    public synchronized CompoundTag writeToNBT(CompoundTag nbt) {
        nbt.putInt("term_cursorX", cursorX);
        nbt.putInt("term_cursorY", cursorY);
        nbt.putBoolean("term_cursorBlink", cursorBlink);
        nbt.putInt("term_textColour", cursorColour);
        nbt.putInt("term_bgColour", cursorBackgroundColour);
        for (var n = 0; n < height; n++) {
            nbt.putString("term_text_" + n, text[n].toString());
            nbt.putString("term_textColour_" + n, textColour[n].toString());
            nbt.putString("term_textBgColour_" + n, backgroundColour[n].toString());
        }

        var rgb8 = new int[Palette.PALETTE_SIZE];
        for (var i = 0; i < Palette.PALETTE_SIZE; i++) rgb8[i] = Palette.encodeRGB8(palette.getColour(i));
        nbt.putIntArray("term_palette", rgb8);

        return nbt;
    }

    public synchronized void readFromNBT(CompoundTag nbt) {
        cursorX = nbt.getInt("term_cursorX");
        cursorY = nbt.getInt("term_cursorY");
        cursorBlink = nbt.getBoolean("term_cursorBlink");
        cursorColour = nbt.getInt("term_textColour");
        cursorBackgroundColour = nbt.getInt("term_bgColour");

        for (var n = 0; n < height; n++) {
            text[n].fill(' ');
            if (nbt.contains("term_text_" + n)) {
                text[n].write(nbt.getString("term_text_" + n));
            }
            textColour[n].fill(BASE_16.charAt(cursorColour));
            if (nbt.contains("term_textColour_" + n)) {
                textColour[n].write(nbt.getString("term_textColour_" + n));
            }
            backgroundColour[n].fill(BASE_16.charAt(cursorBackgroundColour));
            if (nbt.contains("term_textBgColour_" + n)) {
                backgroundColour[n].write(nbt.getString("term_textBgColour_" + n));
            }
        }

        if (nbt.contains("term_palette")) {
            var rgb8 = nbt.getIntArray("term_palette");
            if (rgb8.length == Palette.PALETTE_SIZE) {
                for (var i = 0; i < Palette.PALETTE_SIZE; i++) {
                    var colours = Palette.decodeRGB8(rgb8[i]);
                    palette.setColour(i, colours[0], colours[1], colours[2]);
                }
            }

        }
        setChanged();
    }
}
