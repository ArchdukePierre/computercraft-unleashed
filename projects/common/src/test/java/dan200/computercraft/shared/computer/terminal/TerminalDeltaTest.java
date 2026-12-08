// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.terminal;

import dan200.computercraft.core.terminal.Palette;
import dan200.computercraft.core.terminal.Terminal;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class TerminalDeltaTest {
    private static final String HEX = "0123456789abcdef";

    @ParameterizedTest
    @ValueSource(longs = { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16 })
    public void randomEditsStayInSync(long seed) {
        var random = new Random(seed);
        var server = new NetworkedTerminal(4 + random.nextInt(30), 2 + random.nextInt(15), true);
        var client = roundTrip(TerminalState.create(server)).create();
        var sentVersion = server.getChangeVersion();

        var deltas = 0;
        for (var step = 0; step < 400; step++) {
            var ops = 1 + random.nextInt(6);
            for (var i = 0; i < ops; i++) randomOp(server, random);

            if (random.nextInt(4) == 0) continue;

            var update = roundTrip(TerminalState.createUpdate(server, sentVersion));
            if (update.isDelta()) deltas++;
            assertTrue(update.apply(client), "Update should apply at step " + step);
            sentVersion = update.getVersion();
            assertSameContents(server, client, "seed " + seed + " step " + step);
        }

        assertTrue(deltas > 0, "Expected at least some incremental updates");
    }

    @Test
    public void singleRowChangeIsSmall() {
        var server = new NetworkedTerminal(51, 19, true);
        var client = roundTrip(TerminalState.create(server)).create();
        var base = server.getChangeVersion();

        server.setCursorPos(0, 3);
        server.write("Hello");

        var update = TerminalState.createUpdate(server, base);
        assertTrue(update.isDelta());
        assertEquals(51 * 2 + Palette.PALETTE_SIZE * 3, update.size());
        assertTrue(roundTrip(update).apply(client));
        assertSameContents(server, client, "single row");
    }

    @Test
    public void scrollingSendsOnlyNewRows() {
        var server = new NetworkedTerminal(20, 10, true);
        for (var y = 0; y < 10; y++) {
            server.setCursorPos(0, y);
            server.write("line " + y);
        }
        var client = roundTrip(TerminalState.create(server)).create();
        var base = server.getChangeVersion();

        server.scroll(1);
        server.setCursorPos(0, 9);
        server.write("new line");

        var update = roundTrip(TerminalState.createUpdate(server, base));
        assertTrue(update.isDelta());
        assertEquals(20 * 2 + Palette.PALETTE_SIZE * 3, update.size(), "Only the new bottom row should be sent");
        assertTrue(update.apply(client));
        assertSameContents(server, client, "scroll");
    }

    @Test
    public void resizeFallsBackToFull() {
        var server = new NetworkedTerminal(10, 5, true);
        var base = server.getChangeVersion();
        server.resize(12, 6);
        assertFalse(TerminalState.createUpdate(server, base).isDelta());
    }

    @Test
    public void longScrollHistoryFallsBackToFull() {
        var server = new NetworkedTerminal(10, 50, true);
        var base = server.getChangeVersion();
        for (var i = 0; i < 40; i++) server.scroll(1);
        assertFalse(TerminalState.createUpdate(server, base).isDelta());
    }

    @Test
    public void wrongBaseIsRejected() {
        var server = new NetworkedTerminal(10, 5, true);
        var client = roundTrip(TerminalState.create(server)).create();
        var base = server.getChangeVersion();

        server.setCursorPos(0, 0);
        server.write("a");
        var first = TerminalState.createUpdate(server, base);
        server.setCursorPos(0, 1);
        server.write("b");
        var second = TerminalState.createUpdate(server, first.getVersion());

        var before = client.getLine(1).toString();
        assertFalse(roundTrip(second).apply(client));
        assertEquals(before, client.getLine(1).toString());
    }

    @Test
    public void versionsFromAnotherTerminalAreNeverReused() {
        var first = new NetworkedTerminal(10, 5, true);
        first.write("x");
        var staleVersion = first.getChangeVersion();

        var second = new NetworkedTerminal(10, 5, true);
        assertFalse(TerminalState.createUpdate(second, staleVersion).isDelta(), "A version from another terminal must force a full copy");
    }

    private static void randomOp(NetworkedTerminal terminal, Random random) {
        var width = terminal.getWidth();
        var height = terminal.getHeight();
        switch (random.nextInt(12)) {
            case 0, 1, 2 -> {
                terminal.setCursorPos(random.nextInt(width + 4) - 2, random.nextInt(height + 2) - 1);
                terminal.setTextColour(random.nextInt(16));
                terminal.setBackgroundColour(random.nextInt(16));
                terminal.write(randomText(random, 1 + random.nextInt(width + 2)));
            }
            case 3, 4 -> {
                terminal.setCursorPos(random.nextInt(width + 4) - 2, random.nextInt(height));
                var length = 1 + random.nextInt(width);
                terminal.blit(bytes(randomText(random, length)), bytes(randomColours(random, length)), bytes(randomColours(random, length)));
            }
            case 5, 6 -> terminal.scroll(random.nextInt(5) - 2);
            case 7 -> terminal.scroll(random.nextInt(3 * height) - height);
            case 8 -> {
                terminal.setCursorPos(0, random.nextInt(height));
                terminal.clearLine();
            }
            case 9 -> {
                if (random.nextInt(4) == 0) terminal.clear();
            }
            case 10 -> {
                var colour = random.nextInt(16);
                terminal.getPalette().setColour(colour, random.nextDouble(), random.nextDouble(), random.nextDouble());
                terminal.setChanged();
            }
            case 11 -> {
                if (random.nextInt(8) == 0) terminal.resize(Math.max(1, width + random.nextInt(5) - 2), Math.max(1, height + random.nextInt(5) - 2));
            }
            default -> throw new IllegalStateException();
        }
    }

    private static String randomText(Random random, int length) {
        var builder = new StringBuilder(length);
        for (var i = 0; i < length; i++) builder.append((char) (32 + random.nextInt(95)));
        return builder.toString();
    }

    private static String randomColours(Random random, int length) {
        var builder = new StringBuilder(length);
        for (var i = 0; i < length; i++) builder.append(HEX.charAt(random.nextInt(16)));
        return builder.toString();
    }

    private static ByteBuffer bytes(String text) {
        return ByteBuffer.wrap(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static TerminalState roundTrip(TerminalState state) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        state.write(buffer);
        var result = new TerminalState(buffer);
        assertEquals(0, buffer.readableBytes(), "Whole packet should be read");
        return result;
    }

    private static void assertSameContents(Terminal expected, Terminal actual, String context) {
        assertEquals(expected.getWidth(), actual.getWidth(), context + ": width");
        assertEquals(expected.getHeight(), actual.getHeight(), context + ": height");
        assertEquals(expected.getCursorX(), actual.getCursorX(), context + ": cursor x");
        assertEquals(expected.getCursorY(), actual.getCursorY(), context + ": cursor y");
        assertEquals(expected.getTextColour(), actual.getTextColour(), context + ": text colour");
        assertEquals(expected.getBackgroundColour(), actual.getBackgroundColour(), context + ": background colour");
        for (var y = 0; y < expected.getHeight(); y++) {
            assertEquals(expected.getLine(y).toString(), actual.getLine(y).toString(), context + ": text row " + y);
            assertEquals(expected.getTextColourLine(y).toString(), actual.getTextColourLine(y).toString(), context + ": text colour row " + y);
            assertEquals(expected.getBackgroundColourLine(y).toString(), actual.getBackgroundColourLine(y).toString(), context + ": background row " + y);
        }
        for (var i = 0; i < Palette.PALETTE_SIZE; i++) {
            var e = expected.getPalette().getColour(i);
            var a = actual.getPalette().getColour(i);
            for (var c = 0; c < 3; c++) {
                assertEquals((int) (e[c] * 0xFF), (int) Math.round(a[c] * 0xFF), context + ": palette " + i);
            }
        }
    }
}
