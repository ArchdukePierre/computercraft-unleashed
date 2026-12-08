// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import java.util.Set;

public final class LuaLexer {
    public enum Kind {
        TEXT,
        KEYWORD,
        CONSTANT,
        GLOBAL,
        FUNCTION,
        STRING,
        NUMBER,
        COMMENT,
        OPERATOR,
        BRACKET,
    }

    @FunctionalInterface
    public interface Sink {
        void token(int start, int end, Kind kind);
    }

    public static final int NORMAL = 0;

    private static final Set<String> KEYWORDS = Set.of(
        "and", "break", "do", "else", "elseif", "end", "for", "function", "goto", "if", "in", "local", "not", "or",
        "repeat", "return", "then", "until", "while"
    );

    private static final Set<String> CONSTANTS = Set.of("true", "false", "nil", "self");

    private static final Set<String> GLOBALS = Set.of(
        "assert", "collectgarbage", "error", "getmetatable", "ipairs", "load", "loadstring", "next", "pairs", "pcall",
        "print", "rawequal", "rawget", "rawlen", "rawset", "require", "select", "setmetatable", "tonumber", "tostring",
        "type", "unpack", "xpcall", "_G", "_ENV", "_VERSION", "_HOST", "bit32", "coroutine", "debug", "io", "math",
        "string", "table", "utf8",
        "clipboard", "colors", "colours", "commands", "disk", "fs", "gps", "help", "http", "keys", "multishell", "os",
        "paintutils", "parallel", "peripheral", "pocket", "printError", "read", "rednet", "redstone", "rs", "settings",
        "shell", "sleep", "term", "textutils", "turtle", "vector", "window", "write"
    );

    private LuaLexer() {
    }

    private static int longString(int level) {
        return 1 + level * 2;
    }

    private static int longComment(int level) {
        return 2 + level * 2;
    }

    public static int lex(String line, int state, Sink sink) {
        var length = line.length();
        var i = 0;

        if (state != NORMAL) {
            var level = (state - 1) / 2;
            var comment = state % 2 == 0;
            var close = findClose(line, 0, level);
            if (close < 0) {
                if (length > 0) sink.token(0, length, comment ? Kind.COMMENT : Kind.STRING);
                return state;
            }
            sink.token(0, close, comment ? Kind.COMMENT : Kind.STRING);
            i = close;
        }

        while (i < length) {
            var c = line.charAt(i);

            if (c == ' ' || c == '\t') {
                i++;
                continue;
            }

            if (c == '-' && i + 1 < length && line.charAt(i + 1) == '-') {
                var level = longOpen(line, i + 2);
                if (level >= 0) {
                    var bodyStart = i + 2 + level + 2;
                    var close = findClose(line, bodyStart, level);
                    if (close < 0) {
                        sink.token(i, length, Kind.COMMENT);
                        return longComment(level);
                    }
                    sink.token(i, close, Kind.COMMENT);
                    i = close;
                } else {
                    sink.token(i, length, Kind.COMMENT);
                    return NORMAL;
                }
                continue;
            }

            if (c == '[') {
                var level = longOpen(line, i);
                if (level >= 0) {
                    var bodyStart = i + level + 2;
                    var close = findClose(line, bodyStart, level);
                    if (close < 0) {
                        sink.token(i, length, Kind.STRING);
                        return longString(level);
                    }
                    sink.token(i, close, Kind.STRING);
                    i = close;
                    continue;
                }
            }

            if (c == '"' || c == '\'') {
                var j = i + 1;
                while (j < length) {
                    var d = line.charAt(j);
                    if (d == '\\') {
                        j += 2;
                        continue;
                    }
                    j++;
                    if (d == c) break;
                }
                j = Math.min(j, length);
                sink.token(i, j, Kind.STRING);
                i = j;
                continue;
            }

            if (isDigit(c) || (c == '.' && i + 1 < length && isDigit(line.charAt(i + 1)))) {
                var j = number(line, i);
                sink.token(i, j, Kind.NUMBER);
                i = j;
                continue;
            }

            if (isNameStart(c)) {
                var j = i + 1;
                while (j < length && isNamePart(line.charAt(j))) j++;
                var word = line.substring(i, j);
                Kind kind;
                if (KEYWORDS.contains(word)) {
                    kind = Kind.KEYWORD;
                } else if (CONSTANTS.contains(word)) {
                    kind = Kind.CONSTANT;
                } else if (isCall(line, j) && !afterDot(line, i)) {
                    kind = GLOBALS.contains(word) ? Kind.GLOBAL : Kind.FUNCTION;
                } else if (isCall(line, j)) {
                    kind = Kind.FUNCTION;
                } else if (GLOBALS.contains(word) && !afterDot(line, i)) {
                    kind = Kind.GLOBAL;
                } else {
                    kind = Kind.TEXT;
                }
                sink.token(i, j, kind);
                i = j;
                continue;
            }

            if (c == '(' || c == ')' || c == '[' || c == ']' || c == '{' || c == '}') {
                sink.token(i, i + 1, Kind.BRACKET);
                i++;
                continue;
            }

            var j = i + 1;
            while (j < length && isOperator(line.charAt(j)) && !(line.charAt(j) == '-' && j + 1 < length && line.charAt(j + 1) == '-')) j++;
            sink.token(i, j, isOperator(c) ? Kind.OPERATOR : Kind.TEXT);
            i = j;
        }

        return NORMAL;
    }

    private static int longOpen(String line, int at) {
        if (at >= line.length() || line.charAt(at) != '[') return -1;
        var j = at + 1;
        while (j < line.length() && line.charAt(j) == '=') j++;
        return j < line.length() && line.charAt(j) == '[' ? j - at - 1 : -1;
    }

    private static int findClose(String line, int from, int level) {
        var i = Math.max(0, from);
        while (true) {
            var close = line.indexOf(']', i);
            if (close < 0) return -1;
            var j = close + 1;
            var equals = 0;
            while (j < line.length() && line.charAt(j) == '=') {
                j++;
                equals++;
            }
            if (equals == level && j < line.length() && line.charAt(j) == ']') return j + 1;
            i = close + 1;
        }
    }

    private static int number(String line, int i) {
        var length = line.length();
        var j = i;
        if (line.charAt(j) == '0' && j + 1 < length && (line.charAt(j + 1) == 'x' || line.charAt(j + 1) == 'X')) {
            j += 2;
            while (j < length && (isHex(line.charAt(j)) || line.charAt(j) == '.')) j++;
            if (j < length && (line.charAt(j) == 'p' || line.charAt(j) == 'P')) j = exponent(line, j);
            return j;
        }
        while (j < length && (isDigit(line.charAt(j)) || line.charAt(j) == '.')) j++;
        if (j < length && (line.charAt(j) == 'e' || line.charAt(j) == 'E')) j = exponent(line, j);
        return j;
    }

    private static int exponent(String line, int j) {
        j++;
        if (j < line.length() && (line.charAt(j) == '+' || line.charAt(j) == '-')) j++;
        while (j < line.length() && isDigit(line.charAt(j))) j++;
        return j;
    }

    private static boolean isCall(String line, int after) {
        var j = after;
        while (j < line.length() && (line.charAt(j) == ' ' || line.charAt(j) == '\t')) j++;
        if (j >= line.length()) return false;
        var c = line.charAt(j);
        return c == '(' || c == '"' || c == '\'' || c == '{' || (c == '[' && longOpen(line, j) >= 0);
    }

    private static boolean afterDot(String line, int i) {
        var j = i - 1;
        while (j >= 0 && (line.charAt(j) == ' ' || line.charAt(j) == '\t')) j--;
        return j >= 0 && (line.charAt(j) == '.' || line.charAt(j) == ':');
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isHex(char c) {
        return isDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    static boolean isNameStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
    }

    static boolean isNamePart(char c) {
        return isNameStart(c) || isDigit(c);
    }

    private static boolean isOperator(char c) {
        return "+-*/%^#&~|<>=;:,.".indexOf(c) >= 0;
    }
}
