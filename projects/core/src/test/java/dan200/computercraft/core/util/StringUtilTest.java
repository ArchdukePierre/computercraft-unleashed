// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.util;

import dan200.computercraft.api.lua.LuaValues;
import dan200.computercraft.test.core.ReplaceUnderscoresDisplayNameGenerator;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayNameGeneration(ReplaceUnderscoresDisplayNameGenerator.class)
class StringUtilTest {
    @ParameterizedTest
    @ValueSource(strings = { "hello\nworld", "hello\r\nworld", "hello\rworld" })
    public void getClipboardString_keeps_every_line(String input) {
        var result = StringUtil.getClipboardString(input);
        assertEquals(LuaValues.encode("hello\nworld"), result);
    }

    @Test
    public void getClipboardString_keeps_tabs_and_blank_lines() {
        var result = StringUtil.getClipboardString("if x then\r\n\r\n\treturn 1\r\nend\r\n");
        assertEquals(LuaValues.encode("if x then\n\n\treturn 1\nend\n"), result);
    }

    @Test
    public void getClipboardString_has_no_length_limit() {
        var input = "abcdefghijklmnop\n".repeat(100_000);
        var result = StringUtil.getClipboardString(input);
        assertEquals(input.length(), result.remaining());
        assertEquals(LuaValues.encode(input), result);
    }

    @Test
    public void getClipboardString_drops_nul_and_unknown_characters() {
        var result = StringUtil.getClipboardString("a\0b中c");
        assertEquals(LuaValues.encode("abc"), result);
    }

    @Test
    public void getFirstLine_stops_at_newline() {
        assertEquals(LuaValues.encode("first"), StringUtil.getFirstLine(LuaValues.encode("first\nsecond")));
        assertEquals(LuaValues.encode(""), StringUtil.getFirstLine(LuaValues.encode("\nsecond")));
        assertEquals(LuaValues.encode("only"), StringUtil.getFirstLine(LuaValues.encode("only")));
    }

    @Test
    public void getFirstLine_matches_old_paste_rules() {
        assertEquals(LuaValues.encode("a\tb"), StringUtil.getFirstLine(LuaValues.encode("a\tb\nc")));
        var line = StringUtil.getFirstLine(LuaValues.encode("x".repeat(2000)));
        assertEquals(StringUtil.LEGACY_PASTE_LENGTH, line.remaining());
    }

    @Test
    public void terminalToClipboard_decodes_utf8_when_valid() {
        var utf8 = ByteBuffer.wrap("café → ok".getBytes(StandardCharsets.UTF_8));
        assertEquals("café → ok", StringUtil.terminalToClipboard(utf8));
    }

    @Test
    public void terminalToClipboard_falls_back_to_latin1() {
        var latin1 = ByteBuffer.wrap(new byte[]{ 'c', 'a', 'f', (byte) 0xE9 });
        assertEquals("café", StringUtil.terminalToClipboard(latin1));
    }

    @Test
    public void clipboard_round_trips_through_the_terminal_charset() {
        var text = "local x = \"café\"\n\tprint(x)\n";
        assertEquals(text, StringUtil.terminalToClipboard(StringUtil.getClipboardString(text)));
    }
}
