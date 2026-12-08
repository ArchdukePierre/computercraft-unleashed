// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import java.util.ArrayList;
import java.util.List;

final class Lexer {
    private static final String[] OPS3 = { "**=", "//=", ">>=", "<<=", "...", "!=", };
    private static final String[] OPS2 = {
        "**", "//", ">>", "<<", "<=", ">=", "==", "!=", "->", ":=", "+=", "-=", "*=", "/=", "%=", "@=", "&=", "|=",
        "^=",
    };
    private static final String OPS1 = "+-*/%@&|^~<>()[]{},:;.=";

    private final String src;
    private final int length;
    private int pos;
    private int line = 1;
    private int lineStart;
    private final List<Token> tokens = new ArrayList<>();

    private final int[] indents = new int[128];
    private final int[] altIndents = new int[128];
    private int indentDepth;

    private final char[] parenStack = new char[256];
    private final int[] parenLine = new int[256];
    private final int[] parenCol = new int[256];
    private int parenDepth;

    int unclosedLine = -1;
    int unclosedCol = -1;
    char unclosedChar;

    private Lexer(String src) {
        this.src = src;
        this.length = src.length();
    }

    static Lexer tokenize(String src) {
        var lexer = new Lexer(src);
        lexer.run();
        return lexer;
    }

    List<Token> tokens() {
        return tokens;
    }

    private int col() {
        return pos - lineStart + 1;
    }

    private char peek(int offset) {
        var p = pos + offset;
        return p < length ? src.charAt(p) : '\0';
    }

    private void add(Token.Kind kind, String text, int startLine, int startCol, int offset) {
        tokens.add(new Token(kind, text, startLine, startCol, line, col(), offset));
    }

    private void newLine() {
        line++;
        lineStart = pos;
    }

    private void run() {
        var atLineStart = true;
        if (src.startsWith("ï»¿")) {
            pos = 3;
            lineStart = 3;
        }
        while (true) {
            if (atLineStart && parenDepth == 0) {
                atLineStart = false;
                if (!indentation()) break;
            }
            if (pos >= length) break;
            var c = src.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\f') {
                pos++;
                continue;
            }
            if (c == '#') {
                while (pos < length && src.charAt(pos) != '\n' && src.charAt(pos) != '\r') pos++;
                continue;
            }
            if (c == '\n' || c == '\r') {
                var startCol = col();
                var startLine = line;
                pos += c == '\r' && peek(1) == '\n' ? 2 : 1;
                if (parenDepth == 0) {
                    tokens.add(new Token(Token.Kind.NEWLINE, "", startLine, startCol, startLine, startCol + 1, pos));
                    atLineStart = true;
                }
                newLine();
                continue;
            }
            if (c == '\\') {
                var next = peek(1);
                if (next == '\n' || next == '\r') {
                    pos += next == '\r' && peek(2) == '\n' ? 3 : 2;
                    newLine();
                    if (pos >= length) {
                        throw new PySyntaxError("unexpected EOF while parsing", line, col());
                    }
                    continue;
                }
                throw new PySyntaxError("unexpected character after line continuation character", line, col() + 1);
            }
            if (isIdentStart(c)) {
                name();
                continue;
            }
            if (isDigit(c) || (c == '.' && isDigit(peek(1)))) {
                number();
                continue;
            }
            if (c == '"' || c == '\'') {
                string(pos, line, col());
                continue;
            }
            operator(c);
        }

        if (parenDepth > 0) {
            unclosedLine = parenLine[parenDepth - 1];
            unclosedCol = parenCol[parenDepth - 1];
            unclosedChar = parenStack[parenDepth - 1];
        }
        if (!tokens.isEmpty()) {
            var last = tokens.get(tokens.size() - 1);
            if (last.kind != Token.Kind.NEWLINE && last.kind != Token.Kind.DEDENT && last.kind != Token.Kind.INDENT) {
                tokens.add(new Token(Token.Kind.NEWLINE, "", line, col(), line, col() + 1, pos));
            }
        }
        while (indentDepth > 0) {
            indentDepth--;
            tokens.add(new Token(Token.Kind.DEDENT, "", line, col(), line, col(), pos));
        }
        tokens.add(new Token(Token.Kind.END, "", line, col(), line, col(), pos));
    }

    private boolean indentation() {
        while (true) {
            var column = 0;
            var alt = 0;
            var start = pos;
            while (pos < length) {
                var c = src.charAt(pos);
                if (c == ' ') {
                    column++;
                    alt++;
                } else if (c == '\t') {
                    column = (column / 8 + 1) * 8;
                    alt++;
                } else if (c == '\f') {
                    column = 0;
                    alt = 0;
                } else {
                    break;
                }
                pos++;
            }
            if (pos >= length) return false;
            var c = src.charAt(pos);
            if (c == '#' || c == '\n' || c == '\r') {
                while (pos < length && src.charAt(pos) != '\n' && src.charAt(pos) != '\r') pos++;
                if (pos >= length) return false;
                pos += src.charAt(pos) == '\r' && peek(1) == '\n' ? 2 : 1;
                newLine();
                continue;
            }
            var top = indentDepth == 0 ? 0 : indents[indentDepth - 1];
            var altTop = indentDepth == 0 ? 0 : altIndents[indentDepth - 1];
            if (column == top) {
                if (alt != altTop) throw tabError();
            } else if (column > top) {
                if (alt <= altTop) throw tabError();
                if (indentDepth >= indents.length) {
                    throw new PySyntaxError("IndentationError", "too many levels of indentation", line, col(), line, col() + 1);
                }
                indents[indentDepth] = column;
                altIndents[indentDepth] = alt;
                indentDepth++;
                tokens.add(new Token(Token.Kind.INDENT, src.substring(start, pos), line, 1, line, col(), pos));
            } else {
                while (indentDepth > 0 && column < indents[indentDepth - 1]) {
                    indentDepth--;
                    tokens.add(new Token(Token.Kind.DEDENT, "", line, col(), line, col(), pos));
                }
                var newTop = indentDepth == 0 ? 0 : indents[indentDepth - 1];
                if (column != newTop) {
                    var end = pos;
                    while (end < length && src.charAt(end) != '\n' && src.charAt(end) != '\r') end++;
                    throw new PySyntaxError("IndentationError", "unindent does not match any outer indentation level",
                        line, end - lineStart + 1, line, end - lineStart + 2);
                }
                var newAlt = indentDepth == 0 ? 0 : altIndents[indentDepth - 1];
                if (alt != newAlt) throw tabError();
            }
            return true;
        }
    }

    private PySyntaxError tabError() {
        var end = pos;
        while (end < length && src.charAt(end) != '\n' && src.charAt(end) != '\r') end++;
        return new PySyntaxError("TabError", "inconsistent use of tabs and spaces in indentation", line,
            end - lineStart + 1, line, end - lineStart + 2);
    }

    static boolean isIdentStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || c >= 0x80;
    }

    static boolean isIdentChar(char c) {
        return isIdentStart(c) || isDigit(c);
    }

    static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private void name() {
        var start = pos;
        var startCol = col();
        while (pos < length && isIdentChar(src.charAt(pos))) pos++;
        var text = src.substring(start, pos);
        if (pos < length && (src.charAt(pos) == '"' || src.charAt(pos) == '\'') && isStringPrefix(text)) {
            string(start, line, startCol);
            return;
        }
        checkIdentifier(text, startCol);
        add(Token.Kind.NAME, text, line, startCol, start);
    }

    private void checkIdentifier(String text, int startCol) {
        var i = 0;
        while (i < text.length()) {
            var c = text.charAt(i);
            if (c < 0x80) {
                i++;
                continue;
            }
            var codePoint = Utf8.decodeAt(text, i);
            var size = Utf8.sizeAt(text, i);
            if (codePoint < 0 || !Character.isLetterOrDigit(codePoint) && codePoint != 0xB7) {
                var col = startCol + i;
                if (codePoint < 0) {
                    throw new PySyntaxError("invalid character '\\x" + Integer.toHexString(c) + "'", line, col, line, col + 1);
                }
                var hex = String.format("%04X", codePoint);
                if (Character.isISOControl(codePoint) || Character.isSpaceChar(codePoint) || !Character.isDefined(codePoint)) {
                    throw new PySyntaxError("invalid non-printable character U+" + hex, line, col, line, col + 1);
                }
                throw new PySyntaxError("invalid character '" + shown(text, i, codePoint) + "' (U+" + hex + ")", line, col, line, col + 1);
            }
            i += size;
        }
    }

    private static boolean isStringPrefix(String text) {
        switch (text.toLowerCase(java.util.Locale.ROOT)) {
            case "r", "u", "b", "f", "br", "rb", "fr", "rf":
                return true;
            default:
                return false;
        }
    }

    private void number() {
        var start = pos;
        var startCol = col();
        var c = src.charAt(pos);
        if (c == '0' && (peek(1) == 'x' || peek(1) == 'X' || peek(1) == 'o' || peek(1) == 'O' || peek(1) == 'b' || peek(1) == 'B')) {
            var kind = Character.toLowerCase(peek(1));
            pos += 2;
            var name = kind == 'x' ? "hexadecimal" : kind == 'o' ? "octal" : "binary";
            var digits = 0;
            while (pos < length) {
                var d = src.charAt(pos);
                if (d == '_') {
                    pos++;
                    if (pos >= length || !isRadixDigit(src.charAt(pos), kind)) {
                        throw new PySyntaxError("invalid " + name + " literal", line, col() - 1);
                    }
                    continue;
                }
                if (!isRadixDigit(d, kind)) break;
                pos++;
                digits++;
            }
            if (pos < length && isIdentChar(src.charAt(pos))) {
                var d = src.charAt(pos);
                if (kind == 'o' && isDigit(d)) {
                    throw new PySyntaxError("invalid digit '" + d + "' in octal literal", line, col());
                }
                if (kind == 'b' && isDigit(d)) {
                    throw new PySyntaxError("invalid digit '" + d + "' in binary literal", line, col());
                }
                throw new PySyntaxError("invalid " + name + " literal", line, col() - 1);
            }
            if (digits == 0) throw new PySyntaxError("invalid " + name + " literal", line, col() - 1);
            add(Token.Kind.NUMBER, src.substring(start, pos), line, startCol, start);
            return;
        }

        var isFloat = false;
        if (c != '.') {
            digitRun();
        }
        if (pos < length && src.charAt(pos) == '.') {
            isFloat = true;
            pos++;
            if (pos < length && isDigit(src.charAt(pos))) digitRun();
        }
        if (pos < length && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
            var save = pos;
            pos++;
            if (pos < length && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) pos++;
            if (pos < length && isDigit(src.charAt(pos))) {
                digitRun();
                isFloat = true;
            } else {
                pos = save;
                throw new PySyntaxError("invalid decimal literal", line, col());
            }
        }
        if (pos < length && (src.charAt(pos) == 'j' || src.charAt(pos) == 'J')) {
            pos++;
            isFloat = true;
        }
        if (pos < length && isIdentChar(src.charAt(pos))) {
            throw new PySyntaxError("invalid decimal literal", line, col() - 1);
        }
        var text = src.substring(start, pos);
        if (!isFloat && text.length() > 1 && text.charAt(0) == '0') {
            var zeros = 0;
            while (zeros < text.length() && (text.charAt(zeros) == '0' || text.charAt(zeros) == '_')) zeros++;
            if (zeros < text.length()) {
                throw new PySyntaxError("leading zeros in decimal integer literals are not permitted; use an 0o prefix for octal integers",
                    line, startCol, line, startCol + zeros);
            }
        }
        add(Token.Kind.NUMBER, text, line, startCol, start);
    }

    private void digitRun() {
        while (pos < length) {
            var d = src.charAt(pos);
            if (d == '_') {
                pos++;
                if (pos >= length || !isDigit(src.charAt(pos))) {
                    throw new PySyntaxError("invalid decimal literal", line, col() - 1);
                }
                continue;
            }
            if (!isDigit(d)) break;
            pos++;
        }
    }

    private static boolean isRadixDigit(char d, char kind) {
        return switch (kind) {
            case 'x' -> isDigit(d) || (d >= 'a' && d <= 'f') || (d >= 'A' && d <= 'F');
            case 'o' -> d >= '0' && d <= '7';
            default -> d == '0' || d == '1';
        };
    }

    private void string(int start, int startLine, int startCol) {
        var quote = src.charAt(pos);
        var triple = peek(1) == quote && peek(2) == quote;
        pos += triple ? 3 : 1;
        while (true) {
            if (pos >= length) {
                if (triple) {
                    throw new PySyntaxError("unterminated triple-quoted string literal (detected at line " + line + ")",
                        startLine, startCol, startLine, startCol + 1);
                }
                throw new PySyntaxError("unterminated string literal (detected at line " + startLine + ")", startLine, startCol,
                    startLine, startCol + 1);
            }
            var c = src.charAt(pos);
            if (c == '\\') {
                var next = peek(1);
                if (next == '\r' && peek(2) == '\n') {
                    pos += 3;
                    newLine();
                } else if (next == '\n' || next == '\r') {
                    pos += 2;
                    newLine();
                } else {
                    pos += pos + 1 < length ? 2 : 1;
                }
                continue;
            }
            if (c == '\n' || c == '\r') {
                if (!triple) {
                    throw new PySyntaxError("unterminated string literal (detected at line " + line + ")", startLine,
                        startCol, startLine, startCol + 1);
                }
                pos += c == '\r' && peek(1) == '\n' ? 2 : 1;
                newLine();
                continue;
            }
            if (c == quote) {
                if (!triple) {
                    pos++;
                    break;
                }
                if (peek(1) == quote && peek(2) == quote) {
                    pos += 3;
                    break;
                }
            }
            pos++;
        }
        var text = src.substring(start, pos);
        tokens.add(new Token(Token.Kind.STRING, text, startLine, startCol, line, col(), start));
    }

    private void operator(char c) {
        var startCol = col();
        for (var op : OPS3) {
            if (src.startsWith(op, pos)) {
                pos += 3;
                add(Token.Kind.OP, op, line, startCol, pos - 3);
                return;
            }
        }
        for (var op : OPS2) {
            if (src.startsWith(op, pos)) {
                pos += 2;
                add(Token.Kind.OP, op, line, startCol, pos - 2);
                return;
            }
        }
        if (OPS1.indexOf(c) >= 0) {
            if (c == '(' || c == '[' || c == '{') {
                if (parenDepth >= parenStack.length) {
                    throw new PySyntaxError("too many nested parentheses", line, startCol);
                }
                parenStack[parenDepth] = c;
                parenLine[parenDepth] = line;
                parenCol[parenDepth] = startCol;
                parenDepth++;
            } else if (c == ')' || c == ']' || c == '}') {
                if (parenDepth == 0) throw new PySyntaxError("unmatched '" + c + "'", line, startCol);
                var open = parenStack[parenDepth - 1];
                var expected = open == '(' ? ')' : open == '[' ? ']' : '}';
                if (c != expected) {
                    var openLine = parenLine[parenDepth - 1];
                    if (openLine != line) {
                        throw new PySyntaxError("closing parenthesis '" + c + "' does not match opening parenthesis '" + open
                            + "' on line " + openLine, line, startCol);
                    }
                    throw new PySyntaxError("closing parenthesis '" + c + "' does not match opening parenthesis '" + open + "'",
                        line, startCol);
                }
                parenDepth--;
            }
            pos++;
            add(Token.Kind.OP, String.valueOf(c), line, startCol, pos - 1);
            return;
        }
        if (c == '!') {
            throw new PySyntaxError("invalid syntax", line, startCol);
        }
        if (c >= 0x80) {
            var codePoint = Utf8.decodeAt(src, pos);
            if (codePoint < 0) {
                throw new PySyntaxError("invalid character '\\x" + Integer.toHexString(c) + "'", line, startCol);
            }
            var hex = String.format("%04X", codePoint);
            if (Character.isISOControl(codePoint) || Character.isSpaceChar(codePoint) || !Character.isDefined(codePoint)) {
                throw new PySyntaxError("invalid non-printable character U+" + hex, line, startCol);
            }
            throw new PySyntaxError("invalid character '" + shown(src, pos, codePoint) + "' (U+" + hex + ")", line, startCol);
        }
        if (c == 0) throw new PySyntaxError("source code cannot contain null bytes", line, startCol);
        throw new PySyntaxError("invalid syntax", line, startCol);
    }

    private static String shown(String text, int i, int codePoint) {
        return codePoint < 256 ? String.valueOf((char) codePoint) : text.substring(i, i + Utf8.sizeAt(text, i));
    }
}
