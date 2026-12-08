// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dan200.computercraft.core.terminal;

import dan200.computercraft.core.util.Colour;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public class Terminal {
    protected static final String BASE_16 = "0123456789abcdef";

    private static final int SCROLL_HISTORY = 32;

    public static final long UNKNOWN_SCROLL = Long.MIN_VALUE;

    protected int width;
    protected int height;
    protected final boolean colour;

    protected int cursorX = 0;
    protected int cursorY = 0;
    protected boolean cursorBlink = false;
    protected int cursorColour = 0;
    protected int cursorBackgroundColour = 15;

    protected TextBuffer[] text;
    protected TextBuffer[] textColour;
    protected TextBuffer[] backgroundColour;

    protected final Palette palette;

    private final @Nullable Runnable onChanged;

    private static final AtomicLong VERSION_EPOCHS = new AtomicLong();
    private long changeVersion = VERSION_EPOCHS.incrementAndGet() << 32;
    protected long[] rowVersions;
    private long layoutVersion = changeVersion;
    private final long[] scrollVersions = new long[SCROLL_HISTORY];
    private final int[] scrollAmounts = new int[SCROLL_HISTORY];
    private long scrollCount = 0;
    private long evictedScrollVersion = 0;

    public Terminal(int width, int height, boolean colour) {
        this(width, height, colour, null);
    }

    public Terminal(int width, int height, boolean colour, @Nullable Runnable changedCallback) {
        this.width = width;
        this.height = height;
        this.colour = colour;
        palette = new Palette(colour);
        onChanged = changedCallback;

        text = new TextBuffer[height];
        textColour = new TextBuffer[height];
        backgroundColour = new TextBuffer[height];
        rowVersions = new long[height];
        for (var i = 0; i < this.height; i++) {
            text[i] = new TextBuffer(' ', this.width);
            textColour[i] = new TextBuffer(BASE_16.charAt(cursorColour), this.width);
            backgroundColour[i] = new TextBuffer(BASE_16.charAt(cursorBackgroundColour), this.width);
        }
    }

    public synchronized void reset() {
        cursorColour = 0;
        cursorBackgroundColour = 15;
        cursorX = 0;
        cursorY = 0;
        cursorBlink = false;
        clear();
        setChanged();
        palette.resetColours();
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean isColour() {
        return colour;
    }

    public synchronized void resize(int width, int height) {
        if (width == this.width && height == this.height) {
            return;
        }

        var oldHeight = this.height;
        var oldWidth = this.width;
        var oldText = text;
        var oldTextColour = textColour;
        var oldBackgroundColour = backgroundColour;

        this.width = width;
        this.height = height;

        text = new TextBuffer[height];
        textColour = new TextBuffer[height];
        backgroundColour = new TextBuffer[height];
        for (var i = 0; i < this.height; i++) {
            if (i >= oldHeight) {
                text[i] = new TextBuffer(' ', this.width);
                textColour[i] = new TextBuffer(BASE_16.charAt(cursorColour), this.width);
                backgroundColour[i] = new TextBuffer(BASE_16.charAt(cursorBackgroundColour), this.width);
            } else if (this.width == oldWidth) {
                text[i] = oldText[i];
                textColour[i] = oldTextColour[i];
                backgroundColour[i] = oldBackgroundColour[i];
            } else {
                text[i] = new TextBuffer(' ', this.width);
                textColour[i] = new TextBuffer(BASE_16.charAt(cursorColour), this.width);
                backgroundColour[i] = new TextBuffer(BASE_16.charAt(cursorBackgroundColour), this.width);
                text[i].write(oldText[i]);
                textColour[i].write(oldTextColour[i]);
                backgroundColour[i].write(oldBackgroundColour[i]);
            }
        }

        layoutVersion = ++changeVersion;
        rowVersions = new long[height];
        Arrays.fill(rowVersions, layoutVersion);
        setChanged();
    }

    public void setCursorPos(int x, int y) {
        if (cursorX != x || cursorY != y) {
            cursorX = x;
            cursorY = y;
            setChanged();
        }
    }

    public void setCursorBlink(boolean blink) {
        if (cursorBlink != blink) {
            cursorBlink = blink;
            setChanged();
        }
    }

    public void setTextColour(int colour) {
        if (cursorColour != colour) {
            cursorColour = colour;
            setChanged();
        }
    }

    public void setBackgroundColour(int colour) {
        if (cursorBackgroundColour != colour) {
            cursorBackgroundColour = colour;
            setChanged();
        }
    }

    public int getCursorX() {
        return cursorX;
    }

    public int getCursorY() {
        return cursorY;
    }

    public boolean getCursorBlink() {
        return cursorBlink;
    }

    public int getTextColour() {
        return cursorColour;
    }

    public int getBackgroundColour() {
        return cursorBackgroundColour;
    }

    public Palette getPalette() {
        return palette;
    }

    public synchronized void blit(ByteBuffer text, ByteBuffer textColour, ByteBuffer backgroundColour) {
        var x = cursorX;
        var y = cursorY;
        if (y >= 0 && y < height) {
            this.text[y].write(text, x);
            this.textColour[y].write(textColour, x);
            this.backgroundColour[y].write(backgroundColour, x);
            markRowChanged(y);
            setChanged();
        }
    }

    public synchronized void write(String text) {
        var x = cursorX;
        var y = cursorY;
        if (y >= 0 && y < height) {
            this.text[y].write(text, x);
            textColour[y].fill(BASE_16.charAt(cursorColour), x, x + text.length());
            backgroundColour[y].fill(BASE_16.charAt(cursorBackgroundColour), x, x + text.length());
            markRowChanged(y);
            setChanged();
        }
    }

    public synchronized void scroll(int yDiff) {
        if (yDiff == 0) return;

        var version = ++changeVersion;
        if (yDiff >= height || yDiff <= -height) {
            for (var y = 0; y < height; y++) blankRow(y, version);
        } else if (yDiff > 0) {
            rotateLeft(text, yDiff);
            rotateLeft(textColour, yDiff);
            rotateLeft(backgroundColour, yDiff);
            rotateLeft(rowVersions, yDiff);
            for (var y = height - yDiff; y < height; y++) blankRow(y, version);
        } else {
            var amount = -yDiff;
            rotateLeft(text, height - amount);
            rotateLeft(textColour, height - amount);
            rotateLeft(backgroundColour, height - amount);
            rotateLeft(rowVersions, height - amount);
            for (var y = 0; y < amount; y++) blankRow(y, version);
        }

        var slot = (int) (scrollCount % SCROLL_HISTORY);
        if (scrollCount >= SCROLL_HISTORY) evictedScrollVersion = scrollVersions[slot];
        scrollVersions[slot] = version;
        scrollAmounts[slot] = Math.max(-height, Math.min(height, yDiff));
        scrollCount++;

        setChanged();
    }

    public synchronized void clear() {
        var version = ++changeVersion;
        for (var y = 0; y < height; y++) {
            text[y].fill(' ');
            textColour[y].fill(BASE_16.charAt(cursorColour));
            backgroundColour[y].fill(BASE_16.charAt(cursorBackgroundColour));
            rowVersions[y] = version;
        }
        setChanged();
    }

    public synchronized void clearLine() {
        var y = cursorY;
        if (y >= 0 && y < height) {
            text[y].fill(' ');
            textColour[y].fill(BASE_16.charAt(cursorColour));
            backgroundColour[y].fill(BASE_16.charAt(cursorBackgroundColour));
            markRowChanged(y);
            setChanged();
        }
    }

    public synchronized TextBuffer getLine(int y) {
        return text[y];
    }

    public synchronized void setLine(int y, String text, String textColour, String backgroundColour) {
        this.text[y].write(text);
        this.textColour[y].write(textColour);
        this.backgroundColour[y].write(backgroundColour);
        markRowChanged(y);
        setChanged();
    }

    public synchronized TextBuffer getTextColourLine(int y) {
        return textColour[y];
    }

    public synchronized TextBuffer getBackgroundColourLine(int y) {
        return backgroundColour[y];
    }

    public final void setChanged() {
        if (onChanged != null) onChanged.run();
    }

    public synchronized long getChangeVersion() {
        return changeVersion;
    }

    protected final boolean canUpdateFrom(long base) {
        return base >= layoutVersion && base <= changeVersion && base >= evictedScrollVersion;
    }

    protected final long getScrollSince(long version) {
        if (version < evictedScrollVersion) return UNKNOWN_SCROLL;

        long total = 0;
        var retained = (int) Math.min(scrollCount, SCROLL_HISTORY);
        for (var i = 1; i <= retained; i++) {
            var slot = (int) ((scrollCount - i) % SCROLL_HISTORY);
            if (scrollVersions[slot] <= version) break;
            total += scrollAmounts[slot];
        }
        return total;
    }

    private void markRowChanged(int y) {
        rowVersions[y] = ++changeVersion;
    }

    private void blankRow(int y, long version) {
        text[y].fill(' ');
        textColour[y].fill(BASE_16.charAt(cursorColour));
        backgroundColour[y].fill(BASE_16.charAt(cursorBackgroundColour));
        rowVersions[y] = version;
    }

    private static void rotateLeft(Object[] array, int amount) {
        reverse(array, 0, amount);
        reverse(array, amount, array.length);
        reverse(array, 0, array.length);
    }

    private static void reverse(Object[] array, int start, int end) {
        for (int i = start, j = end - 1; i < j; i++, j--) {
            var tmp = array[i];
            array[i] = array[j];
            array[j] = tmp;
        }
    }

    private static void rotateLeft(long[] array, int amount) {
        reverse(array, 0, amount);
        reverse(array, amount, array.length);
        reverse(array, 0, array.length);
    }

    private static void reverse(long[] array, int start, int end) {
        for (int i = start, j = end - 1; i < j; i++, j--) {
            var tmp = array[i];
            array[i] = array[j];
            array[j] = tmp;
        }
    }

    public static int getColour(char c, Colour def) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return 15 - def.ordinal();
    }
}
