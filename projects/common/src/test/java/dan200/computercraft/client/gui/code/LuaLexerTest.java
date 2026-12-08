// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.client.gui.code.LuaLexer.Kind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class LuaLexerTest {
    private record Token(String text, Kind kind) {
    }

    private static List<Token> lex(String line) {
        var tokens = new ArrayList<Token>();
        LuaLexer.lex(line, LuaLexer.NORMAL, (start, end, kind) -> tokens.add(new Token(line.substring(start, end), kind)));
        return tokens;
    }

    @Test
    void basicTokens() {
        assertEquals(List.of(
            new Token("local", Kind.KEYWORD), new Token("x", Kind.TEXT), new Token("=", Kind.OPERATOR),
            new Token("0x1F", Kind.NUMBER), new Token("..", Kind.OPERATOR), new Token("\"a\\\"b\"", Kind.STRING),
            new Token("-- note", Kind.COMMENT)
        ), lex("local x = 0x1F .. \"a\\\"b\" -- note"));
    }

    @Test
    void callsAndGlobals() {
        assertEquals(List.of(
            new Token("term", Kind.GLOBAL), new Token(".", Kind.OPERATOR), new Token("write", Kind.FUNCTION),
            new Token("(", Kind.BRACKET), new Token("nil", Kind.CONSTANT), new Token(")", Kind.BRACKET)
        ), lex("term.write(nil)"));

        assertEquals(new Token("print", Kind.GLOBAL), lex("print \"hi\"").get(0));
        assertEquals(new Token("go", Kind.FUNCTION), lex("go()").get(0));
        assertEquals(new Token("read", Kind.TEXT), lex("self.read = 1").get(2));
    }

    @Test
    void longCommentsSpanLines() {
        var tokens = new ArrayList<Token>();
        var line1 = "x = 1 --[==[ start";
        var state = LuaLexer.lex(line1, LuaLexer.NORMAL, (s, e, k) -> tokens.add(new Token(line1.substring(s, e), k)));
        assertNotEquals(LuaLexer.NORMAL, state);
        assertEquals(new Token("--[==[ start", Kind.COMMENT), tokens.get(tokens.size() - 1));

        tokens.clear();
        var line2 = "middle ]] still";
        state = LuaLexer.lex(line2, state, (s, e, k) -> tokens.add(new Token(line2.substring(s, e), k)));
        assertNotEquals(LuaLexer.NORMAL, state);
        assertEquals(List.of(new Token(line2, Kind.COMMENT)), tokens);

        tokens.clear();
        var line3 = "end ]==] y = 2";
        state = LuaLexer.lex(line3, state, (s, e, k) -> tokens.add(new Token(line3.substring(s, e), k)));
        assertEquals(LuaLexer.NORMAL, state);
        assertEquals(new Token("end ]==]", Kind.COMMENT), tokens.get(0));
        assertEquals(new Token("y", Kind.TEXT), tokens.get(1));
    }

    @Test
    void longStrings() {
        var tokens = lex("local s = [[ hello ]] .. x");
        assertEquals(new Token("[[ hello ]]", Kind.STRING), tokens.get(3));
    }

    @Test
    void numbers() {
        assertEquals(new Token("1.5e-3", Kind.NUMBER), lex("1.5e-3").get(0));
        assertEquals(new Token(".5", Kind.NUMBER), lex(".5").get(0));
    }

    @Test
    void unfinishedStringStopsAtTheEndOfTheLine() {
        assertEquals(List.of(new Token("\"oops", Kind.STRING)), lex("\"oops"));
    }
}
