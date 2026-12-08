// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.client.gui.code.LuaLexer.Kind;
import dan200.computercraft.client.gui.code.LuaLexer.Sink;

import java.util.Set;

public final class CodeLexer {
    public static final int NORMAL = 0;
    private static final int TRIPLE_SINGLE = 100;
    private static final int TRIPLE_DOUBLE = 101;
    private static final int BACKTICK = 102;
    private static final int TEXT_BLOCK = 103;
    private static final int VERBATIM = 104;
    private static final int RUBY_BEGIN = 105;
    private static final int OPEN_STRING = 106;
    private static final int RAW_HASHES = 200;

    public record Spec(
        Set<String> keywords, Set<String> constants, Set<String> builtins, boolean hashComments, boolean slashComments,
        boolean nestedComments, boolean tripleStrings, boolean backtickStrings, boolean rustStrings, boolean verbatim,
        boolean preprocessor, boolean ruby, boolean multilineString
    ) {
    }

    private CodeLexer() {
    }

    public static int lex(Spec spec, String line, int state, Sink sink) {
        var length = line.length();
        var i = 0;

        if (state != NORMAL) {
            var end = continueOpen(spec, line, state);
            if (end < 0) {
                if (length > 0) sink.token(0, length, isCommentState(state) ? Kind.COMMENT : Kind.STRING);
                return state;
            }
            if (end > 0) sink.token(0, end, isCommentState(state) ? Kind.COMMENT : Kind.STRING);
            i = end;
            state = NORMAL;
        }

        if (spec.ruby() && line.startsWith("=begin")) {
            sink.token(0, length, Kind.COMMENT);
            return RUBY_BEGIN;
        }
        if (spec.preprocessor() && i == 0) {
            var first = 0;
            while (first < length && (line.charAt(first) == ' ' || line.charAt(first) == '\t')) first++;
            if (first < length && line.charAt(first) == '#') {
                var j = first + 1;
                while (j < length && line.charAt(j) == ' ') j++;
                while (j < length && LuaLexer.isNamePart(line.charAt(j))) j++;
                sink.token(first, j, Kind.KEYWORD);
                i = j;
            }
        }

        while (i < length) {
            var c = line.charAt(i);
            if (c == ' ' || c == '\t') {
                i++;
                continue;
            }

            if (spec.hashComments() && c == '#' && !(spec.rustStrings())) {
                if (!(spec.ruby() && i + 1 < length && line.charAt(i + 1) == '{')) {
                    sink.token(i, length, Kind.COMMENT);
                    return NORMAL;
                }
            }
            if (spec.slashComments() && c == '/' && i + 1 < length) {
                var d = line.charAt(i + 1);
                if (d == '/') {
                    sink.token(i, length, Kind.COMMENT);
                    return NORMAL;
                }
                if (d == '*') {
                    var r = blockComment(spec, line, i + 2, 1);
                    if (r < 0) {
                        sink.token(i, length, Kind.COMMENT);
                        return -r;
                    }
                    sink.token(i, r, Kind.COMMENT);
                    i = r;
                    continue;
                }
            }

            if (spec.rustStrings() && c == '#' && i + 1 < length && (line.charAt(i + 1) == '[' || line.charAt(i + 1) == '!')) {
                var j = line.indexOf(']', i);
                j = j < 0 ? length : j + 1;
                sink.token(i, j, Kind.CONSTANT);
                i = j;
                continue;
            }
            if (c == '@' && !spec.verbatim() && i + 1 < length && LuaLexer.isNameStart(line.charAt(i + 1)) && !spec.ruby()) {
                var j = i + 1;
                while (j < length && (LuaLexer.isNamePart(line.charAt(j)) || line.charAt(j) == '.')) j++;
                sink.token(i, j, Kind.CONSTANT);
                i = j;
                continue;
            }

            if (spec.tripleStrings() && i + 2 < length && (c == '"' || c == '\'') && line.charAt(i + 1) == c && line.charAt(i + 2) == c
                && (c == '"' || !spec.slashComments())) {
                var close = line.indexOf(String.valueOf(c).repeat(3), i + 3);
                if (close < 0) {
                    sink.token(i, length, Kind.STRING);
                    return spec.slashComments() ? TEXT_BLOCK : (c == '\'' ? TRIPLE_SINGLE : TRIPLE_DOUBLE);
                }
                sink.token(i, close + 3, Kind.STRING);
                i = close + 3;
                continue;
            }
            if (spec.backtickStrings() && c == '`') {
                var close = line.indexOf('`', i + 1);
                if (close < 0) {
                    sink.token(i, length, Kind.STRING);
                    return BACKTICK;
                }
                sink.token(i, close + 1, Kind.STRING);
                i = close + 1;
                continue;
            }
            if (spec.verbatim() && (c == '@' || c == '$') && i + 1 < length) {
                var j = i + 1;
                if (j < length && (line.charAt(j) == '@' || line.charAt(j) == '$')) j++;
                if (j < length && line.charAt(j) == '"') {
                    var verbatimString = line.substring(i, j).contains("@");
                    if (verbatimString) {
                        var r = verbatimEnd(line, j + 1);
                        if (r < 0) {
                            sink.token(i, length, Kind.STRING);
                            return VERBATIM;
                        }
                        sink.token(i, r, Kind.STRING);
                        i = r;
                    } else {
                        var r = quoted(line, j, '"');
                        sink.token(i, r, Kind.STRING);
                        i = r;
                    }
                    continue;
                }
            }
            if (spec.rustStrings() && (c == 'r' || c == 'b')) {
                var j = i;
                if (line.charAt(j) == 'b') j++;
                if (j < length && line.charAt(j) == 'r') {
                    var k = j + 1;
                    var hashes = 0;
                    while (k < length && line.charAt(k) == '#') {
                        hashes++;
                        k++;
                    }
                    if (k < length && line.charAt(k) == '"') {
                        var close = line.indexOf("\"" + "#".repeat(hashes), k + 1);
                        if (close < 0) {
                            sink.token(i, length, Kind.STRING);
                            return RAW_HASHES + hashes;
                        }
                        sink.token(i, close + 1 + hashes, Kind.STRING);
                        i = close + 1 + hashes;
                        continue;
                    }
                } else if (j < length && j > i && (line.charAt(j) == '"' || line.charAt(j) == '\'')) {
                    var r = quoted(line, j, line.charAt(j));
                    sink.token(i, r, Kind.STRING);
                    i = r;
                    continue;
                }
            }
            if (!spec.slashComments() && !spec.ruby() && isStringPrefix(line, i) >= 0) {
                var j = isStringPrefix(line, i);
                var q = line.charAt(j);
                if (j + 2 < length && line.charAt(j + 1) == q && line.charAt(j + 2) == q) {
                    var close = line.indexOf(String.valueOf(q).repeat(3), j + 3);
                    if (close < 0) {
                        sink.token(i, length, Kind.STRING);
                        return q == '\'' ? TRIPLE_SINGLE : TRIPLE_DOUBLE;
                    }
                    sink.token(i, close + 3, Kind.STRING);
                    i = close + 3;
                } else {
                    var r = quoted(line, j, q);
                    sink.token(i, r, Kind.STRING);
                    i = r;
                }
                continue;
            }
            if (c == '"') {
                var r = quoted(line, i, '"');
                var closed = r <= length && r > i + 1 && line.charAt(r - 1) == '"' && !escapedAt(line, r - 1);
                sink.token(i, r, Kind.STRING);
                if (!closed && spec.multilineString()) return OPEN_STRING;
                i = r;
                continue;
            }
            if (c == '\'') {
                if (spec.rustStrings() && i + 1 < length && LuaLexer.isNameStart(line.charAt(i + 1))
                    && !(i + 2 < length && line.charAt(i + 2) == '\'')) {
                    var j = i + 1;
                    while (j < length && LuaLexer.isNamePart(line.charAt(j))) j++;
                    sink.token(i, j, Kind.CONSTANT);
                    i = j;
                    continue;
                }
                var r = quoted(line, i, '\'');
                sink.token(i, r, Kind.STRING);
                i = r;
                continue;
            }

            if (spec.ruby() && c == ':' && i + 1 < length && LuaLexer.isNameStart(line.charAt(i + 1)) && (i == 0 || line.charAt(i - 1) != ':')) {
                var j = i + 1;
                while (j < length && (LuaLexer.isNamePart(line.charAt(j)) || line.charAt(j) == '?' || line.charAt(j) == '!')) j++;
                sink.token(i, j, Kind.CONSTANT);
                i = j;
                continue;
            }
            if (spec.ruby() && (c == '@' || c == '$') && i + 1 < length && (LuaLexer.isNameStart(line.charAt(i + 1)) || line.charAt(i + 1) == '@')) {
                var j = i + 1;
                while (j < length && (LuaLexer.isNamePart(line.charAt(j)) || line.charAt(j) == '@')) j++;
                sink.token(i, j, Kind.GLOBAL);
                i = j;
                continue;
            }

            if (isDigit(c) || (c == '.' && i + 1 < length && isDigit(line.charAt(i + 1)))) {
                var j = i + 1;
                while (j < length && (LuaLexer.isNamePart(line.charAt(j)) || line.charAt(j) == '.'
                    || ((line.charAt(j) == '+' || line.charAt(j) == '-') && (line.charAt(j - 1) == 'e' || line.charAt(j - 1) == 'E')))) {
                    if (line.charAt(j) == '.' && j + 1 < length && line.charAt(j + 1) == '.') break;
                    j++;
                }
                sink.token(i, j, Kind.NUMBER);
                i = j;
                continue;
            }

            if (LuaLexer.isNameStart(c) || c > 127) {
                var j = i + 1;
                while (j < length && (LuaLexer.isNamePart(line.charAt(j)) || line.charAt(j) > 127)) j++;
                if (spec.ruby() && j < length && (line.charAt(j) == '?' || line.charAt(j) == '!')) j++;
                var word = line.substring(i, j);
                Kind kind;
                var macro = spec.rustStrings() && j < length && line.charAt(j) == '!' && !(j + 1 < length && line.charAt(j + 1) == '=');
                if (spec.keywords().contains(word)) {
                    kind = Kind.KEYWORD;
                } else if (spec.constants().contains(word)) {
                    kind = Kind.CONSTANT;
                } else if (macro) {
                    kind = Kind.FUNCTION;
                    j++;
                } else if (isCall(line, j)) {
                    kind = spec.builtins().contains(word) ? Kind.GLOBAL : Kind.FUNCTION;
                } else if (spec.builtins().contains(word) || Character.isUpperCase(c)) {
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
            while (j < length && isOperator(line.charAt(j)) && !(line.charAt(j) == '/' && j + 1 < length && (line.charAt(j + 1) == '/' || line.charAt(j + 1) == '*'))) j++;
            sink.token(i, j, isOperator(c) ? Kind.OPERATOR : Kind.TEXT);
            i = j;
        }
        return NORMAL;
    }

    private static boolean isCommentState(int state) {
        return (state > 0 && state < 64) || state == RUBY_BEGIN;
    }

    private static int continueOpen(Spec spec, String line, int state) {
        if (state > 0 && state < 64) {
            var r = blockComment(spec, line, 0, state);
            return r < 0 ? -1 : r;
        }
        switch (state) {
            case TRIPLE_SINGLE -> {
                var close = line.indexOf("'''");
                return close < 0 ? -1 : close + 3;
            }
            case TRIPLE_DOUBLE, TEXT_BLOCK -> {
                var close = line.indexOf("\"\"\"");
                return close < 0 ? -1 : close + 3;
            }
            case BACKTICK -> {
                var close = line.indexOf('`');
                return close < 0 ? -1 : close + 1;
            }
            case VERBATIM -> {
                return verbatimEnd(line, 0);
            }
            case RUBY_BEGIN -> {
                return line.startsWith("=end") ? line.length() : -1;
            }
            case OPEN_STRING -> {
                var j = 0;
                while (j < line.length()) {
                    var d = line.charAt(j);
                    if (d == '\\') {
                        j += 2;
                        continue;
                    }
                    if (d == '"') return j + 1;
                    j++;
                }
                return -1;
            }
            default -> {
                if (state >= RAW_HASHES) {
                    var close = line.indexOf("\"" + "#".repeat(state - RAW_HASHES));
                    return close < 0 ? -1 : close + 1 + (state - RAW_HASHES);
                }
                return 0;
            }
        }
    }

    private static int blockComment(Spec spec, String line, int from, int depth) {
        var j = from;
        while (j < line.length()) {
            if (line.startsWith("*/", j)) {
                depth--;
                j += 2;
                if (depth == 0) return j;
                continue;
            }
            if (spec.nestedComments() && line.startsWith("/*", j)) {
                depth++;
                j += 2;
                continue;
            }
            j++;
        }
        return -Math.min(depth, 63);
    }

    private static int verbatimEnd(String line, int from) {
        var j = from;
        while (j < line.length()) {
            if (line.charAt(j) == '"') {
                if (j + 1 < line.length() && line.charAt(j + 1) == '"') {
                    j += 2;
                    continue;
                }
                return j + 1;
            }
            j++;
        }
        return -1;
    }

    private static int quoted(String line, int at, char quote) {
        var j = at + 1;
        while (j < line.length()) {
            var d = line.charAt(j);
            if (d == '\\') {
                j += 2;
                continue;
            }
            j++;
            if (d == quote) return j;
        }
        return Math.min(j, line.length());
    }

    private static boolean escapedAt(String line, int at) {
        var backslashes = 0;
        for (var k = at - 1; k >= 0 && line.charAt(k) == '\\'; k--) backslashes++;
        return backslashes % 2 == 1;
    }

    private static int isStringPrefix(String line, int i) {
        var j = i;
        while (j < line.length() && j - i < 2 && "rRbBfFuU".indexOf(line.charAt(j)) >= 0) j++;
        if (j == i || j >= line.length()) return -1;
        if (i > 0 && LuaLexer.isNamePart(line.charAt(i - 1))) return -1;
        var q = line.charAt(j);
        return q == '"' || q == '\'' ? j : -1;
    }

    private static boolean isCall(String line, int after) {
        var j = after;
        while (j < line.length() && line.charAt(j) == ' ') j++;
        if (j < line.length() && line.charAt(j) == '<') {
            var close = line.indexOf('>', j);
            if (close > 0 && close + 1 < line.length() && line.charAt(close + 1) == '(') return true;
        }
        return j < line.length() && line.charAt(j) == '(';
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isOperator(char c) {
        return "+-*/%^&|<>=!~?:;,.".indexOf(c) >= 0;
    }
}
