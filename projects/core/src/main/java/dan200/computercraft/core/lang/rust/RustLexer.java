// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class RustLexer {
    enum Kind {
        IDENT, LIFETIME, INT, FLOAT, STR, BYTE_STR, CHAR, BYTE, PUNCT, EOF,
    }

    record Token(Kind kind, String text, int start, int end, BigInteger intVal, double numVal, String suffix, boolean raw) {
        boolean is(String punct) {
            return kind == Kind.PUNCT && text.equals(punct);
        }

        boolean isKeyword(String keyword) {
            return kind == Kind.IDENT && !raw && text.equals(keyword);
        }

        boolean isIdent() {
            return kind == Kind.IDENT && (raw || !KEYWORDS.contains(text));
        }
    }

    static final Set<String> KEYWORDS = Set.of(
        "as", "async", "await", "break", "const", "continue", "crate", "dyn", "else", "enum", "extern", "false", "fn",
        "for", "if", "impl", "in", "let", "loop", "match", "mod", "move", "mut", "pub", "ref", "return", "self", "Self",
        "static", "struct", "super", "trait", "true", "type", "unsafe", "use", "where", "while", "yield", "abstract",
        "become", "box", "do", "final", "macro", "override", "priv", "typeof", "unsized", "virtual"
    );

    private static final String[] PUNCTS = {
        "<<=", ">>=", "...", "..=",
        "::", "->", "=>", "==", "!=", "<=", ">=", "&&", "||", "+=", "-=", "*=", "/=", "%=", "^=", "&=", "|=", "<<", ">>",
        "..",
        "+", "-", "*", "/", "%", "^", "!", "&", "|", "=", "<", ">", "@", ".", ",", ";", ":", "#", "$", "?", "~", "{",
        "}", "[", "]", "(", ")",
    };

    private final String src;
    private final Diagnostics diagnostics;
    private final List<Token> tokens = new ArrayList<>();
    private int pos;

    RustLexer(String src, Diagnostics diagnostics) {
        this.src = src;
        this.diagnostics = diagnostics;
    }

    List<Token> lex() {
        if (!src.isEmpty() && src.charAt(0) == (char) 0xFEFF) {
            pos = 1;
        } else if (src.length() >= 3 && src.charAt(0) == (char) 0xEF && src.charAt(1) == (char) 0xBB && src.charAt(2) == (char) 0xBF) {
            pos = 3;
        }
        if (src.startsWith("#!", pos) && !src.startsWith("#![", pos)) {
            while (pos < src.length() && src.charAt(pos) != '\n') pos++;
        }

        while (true) {
            skipTrivia();
            if (pos >= src.length()) break;
            var start = pos;
            var c = src.charAt(pos);

            if (c == 'b' && peek(1) == '\'') {
                pos += 1;
                var value = charLiteral(start, true);
                add(Kind.BYTE, "", start, BigInteger.valueOf(value), 0, "");
                continue;
            }
            if (c == 'b' && peek(1) == '"') {
                pos += 1;
                var value = string(start, true);
                add(Kind.BYTE_STR, value, start, BigInteger.ZERO, 0, "");
                continue;
            }
            if ((c == 'r' && (peek(1) == '"' || (peek(1) == '#' && rawStringAhead(pos + 1))))
                || (c == 'b' && peek(1) == 'r' && (peek(2) == '"' || (peek(2) == '#' && rawStringAhead(pos + 2))))) {
                var bytes = c == 'b';
                pos += bytes ? 2 : 1;
                var value = rawString(start);
                add(bytes ? Kind.BYTE_STR : Kind.STR, value, start, BigInteger.ZERO, 0, "");
                continue;
            }
            if (c == 'c' && peek(1) == '"') {
                pos += 1;
                string(start, false);
                diagnostics.error(start, pos, "C string literals are not supported");
                add(Kind.STR, "", start, BigInteger.ZERO, 0, "");
                continue;
            }
            if (c == 'r' && peek(1) == '#' && isIdentStart(peek(2))) {
                pos += 2;
                var nameStart = pos;
                while (pos < src.length() && isIdentPart(src.charAt(pos))) pos++;
                tokens.add(new Token(Kind.IDENT, src.substring(nameStart, pos), start, pos, BigInteger.ZERO, 0, "", true));
                continue;
            }
            if (isIdentStart(c)) {
                while (pos < src.length() && isIdentPart(src.charAt(pos))) pos++;
                add(Kind.IDENT, src.substring(start, pos), start, BigInteger.ZERO, 0, "");
                continue;
            }
            if (isDigit(c)) {
                number(start);
                continue;
            }
            if (c == '"') {
                var value = string(start, false);
                add(Kind.STR, value, start, BigInteger.ZERO, 0, "");
                continue;
            }
            if (c == '\'') {
                if (isIdentStart(peek(1)) && peek(2) != '\'') {
                    var j = pos + 1;
                    while (j < src.length() && isIdentPart(src.charAt(j))) j++;
                    if (j >= src.length() || src.charAt(j) != '\'') {
                        pos = j;
                        add(Kind.LIFETIME, src.substring(start + 1, j), start, BigInteger.ZERO, 0, "");
                        continue;
                    }
                }
                var value = charLiteral(start, false);
                add(Kind.CHAR, utf8(value), start, BigInteger.valueOf(value), 0, "");
                continue;
            }

            var matched = false;
            for (var punct : PUNCTS) {
                if (src.startsWith(punct, pos)) {
                    pos += punct.length();
                    add(Kind.PUNCT, punct, start, BigInteger.ZERO, 0, "");
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                pos++;
                diagnostics.error(start, pos, "unknown start of token: " + describe(c));
            }
        }
        tokens.add(new Token(Kind.EOF, "", src.length(), src.length(), BigInteger.ZERO, 0, "", false));
        return tokens;
    }

    private void add(Kind kind, String text, int start, BigInteger intVal, double numVal, String suffix) {
        tokens.add(new Token(kind, text, start, pos, intVal, numVal, suffix, false));
    }

    private char peek(int offset) {
        var i = pos + offset;
        return i < src.length() ? src.charAt(i) : '\0';
    }

    private void skipTrivia() {
        while (pos < src.length()) {
            var c = src.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f' || c == 0x0B) {
                pos++;
            } else if (c == '/' && peek(1) == '/') {
                while (pos < src.length() && src.charAt(pos) != '\n') pos++;
            } else if (c == '/' && peek(1) == '*') {
                var start = pos;
                pos += 2;
                var depth = 1;
                while (pos < src.length() && depth > 0) {
                    if (src.startsWith("/*", pos)) {
                        depth++;
                        pos += 2;
                    } else if (src.startsWith("*/", pos)) {
                        depth--;
                        pos += 2;
                    } else {
                        pos++;
                    }
                }
                if (depth > 0) diagnostics.error(start, start + 2, "unterminated block comment");
            } else {
                return;
            }
        }
    }

    private boolean rawStringAhead(int at) {
        var j = at;
        while (j < src.length() && src.charAt(j) == '#') j++;
        return j < src.length() && src.charAt(j) == '"';
    }

    private String rawString(int start) {
        var hashes = 0;
        while (pos < src.length() && src.charAt(pos) == '#') {
            hashes++;
            pos++;
        }
        pos++;
        var close = "\"" + "#".repeat(hashes);
        var end = src.indexOf(close, pos);
        if (end < 0) {
            diagnostics.error(start, Math.min(src.length(), start + 2), "unterminated raw string");
            var value = src.substring(pos);
            pos = src.length();
            return value;
        }
        var value = src.substring(pos, end);
        pos = end + close.length();
        return value.replace("\r\n", "\n");
    }

    private String string(int start, boolean bytes) {
        pos++;
        var out = new StringBuilder();
        while (true) {
            if (pos >= src.length()) {
                diagnostics.error(start, start + 1, "unterminated double quote string");
                return out.toString();
            }
            var c = src.charAt(pos);
            if (c == '"') {
                pos++;
                return out.toString();
            }
            if (c == '\\') {
                var escStart = pos;
                pos++;
                if (pos >= src.length()) continue;
                var e = src.charAt(pos);
                if (e == '\n' || e == '\r') {
                    while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) pos++;
                    continue;
                }
                var value = escape(escStart, bytes);
                if (value < 0) continue;
                if (bytes || value < 0x80) {
                    out.append((char) value);
                } else {
                    out.append(utf8(value));
                }
                continue;
            }
            if (c == '\r' && peek(1) == '\n') {
                pos++;
                continue;
            }
            out.append(c);
            pos++;
        }
    }

    private int charLiteral(int start, boolean bytes) {
        pos++;
        int value;
        if (pos >= src.length()) {
            diagnostics.error(start, start + 1, "unterminated character literal");
            return 0;
        }
        var c = src.charAt(pos);
        if (c == '\\') {
            value = escape(pos, bytes);
            if (value < 0) value = 0;
        } else if (c == '\'') {
            diagnostics.error(start, pos + 1, "empty character literal");
            pos++;
            return 0;
        } else if (!bytes && c >= 0xC0 && c < 0xF8) {
            var length = c >= 0xF0 ? 4 : c >= 0xE0 ? 3 : 2;
            var cp = c & (length == 2 ? 0x1F : length == 3 ? 0x0F : 0x07);
            pos++;
            for (var i = 1; i < length && pos < src.length(); i++) {
                cp = (cp << 6) | (src.charAt(pos) & 0x3F);
                pos++;
            }
            value = cp;
        } else {
            value = c;
            pos++;
        }
        if (pos < src.length() && src.charAt(pos) == '\'') {
            pos++;
        } else {
            var close = src.indexOf('\'', pos);
            var newline = src.indexOf('\n', pos);
            if (close >= 0 && (newline < 0 || close < newline)) {
                diagnostics.error(start, close + 1, "character literal may only contain one codepoint");
                pos = close + 1;
            } else {
                diagnostics.error(start, pos, "unterminated character literal");
            }
        }
        return value;
    }

    private int escape(int escStart, boolean bytes) {
        pos = escStart + 1;
        if (pos >= src.length()) return -1;
        var e = src.charAt(pos++);
        switch (e) {
            case 'n':
                return '\n';
            case 'r':
                return '\r';
            case 't':
                return '\t';
            case '\\':
                return '\\';
            case '0':
                return 0;
            case '\'':
                return '\'';
            case '"':
                return '"';
            case 'x': {
                if (pos + 2 > src.length() || !isHex(src.charAt(pos)) || !isHex(src.charAt(pos + 1))) {
                    diagnostics.error(escStart, Math.min(src.length(), pos + 2), "numeric character escape is too short");
                    return -1;
                }
                var value = Integer.parseInt(src.substring(pos, pos + 2), 16);
                pos += 2;
                if (!bytes && value > 0x7F) {
                    diagnostics.error(escStart, pos, "out of range hex escape: must be a character in the range [\\x00-\\x7f]");
                }
                return value;
            }
            case 'u': {
                if (pos >= src.length() || src.charAt(pos) != '{') {
                    diagnostics.error(escStart, pos, "incorrect unicode escape sequence");
                    return -1;
                }
                var close = src.indexOf('}', pos);
                if (close < 0 || close - pos > 10) {
                    diagnostics.error(escStart, pos, "unterminated unicode escape");
                    return -1;
                }
                var digits = src.substring(pos + 1, close).replace("_", "");
                pos = close + 1;
                try {
                    var value = Integer.parseInt(digits, 16);
                    if (value > 0x10FFFF || (value >= 0xD800 && value <= 0xDFFF)) {
                        diagnostics.error(escStart, pos, "invalid unicode character escape");
                        return -1;
                    }
                    if (bytes) {
                        diagnostics.error(escStart, pos, "unicode escape in byte string");
                        return -1;
                    }
                    return value;
                } catch (NumberFormatException ex) {
                    diagnostics.error(escStart, pos, "invalid character in unicode escape");
                    return -1;
                }
            }
            default:
                diagnostics.error(escStart, pos, "unknown character escape: `" + e + "`");
                return -1;
        }
    }

    private void number(int start) {
        var radix = 10;
        if (src.charAt(pos) == '0' && (peek(1) == 'x' || peek(1) == 'o' || peek(1) == 'b')) {
            radix = peek(1) == 'x' ? 16 : peek(1) == 'o' ? 8 : 2;
            pos += 2;
        }
        var digits = new StringBuilder();
        while (pos < src.length()) {
            var c = src.charAt(pos);
            if (c == '_') {
                pos++;
            } else if (radix == 16 ? isHex(c) : isDigit(c)) {
                digits.append(c);
                pos++;
            } else {
                break;
            }
        }

        var isFloat = false;
        if (radix == 10) {
            if (pos < src.length() && src.charAt(pos) == '.' && peek(1) != '.' && !isIdentStart(peek(1))) {
                isFloat = true;
                digits.append('.');
                pos++;
                while (pos < src.length() && (isDigit(src.charAt(pos)) || src.charAt(pos) == '_')) {
                    if (src.charAt(pos) != '_') digits.append(src.charAt(pos));
                    pos++;
                }
            }
            if (pos < src.length() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                var j = pos + 1;
                if (j < src.length() && (src.charAt(j) == '+' || src.charAt(j) == '-')) j++;
                while (j < src.length() && src.charAt(j) == '_') j++;
                if (j < src.length() && isDigit(src.charAt(j))) {
                    isFloat = true;
                    digits.append('e');
                    pos++;
                    if (src.charAt(pos) == '+' || src.charAt(pos) == '-') digits.append(src.charAt(pos++));
                    while (pos < src.length() && (isDigit(src.charAt(pos)) || src.charAt(pos) == '_')) {
                        if (src.charAt(pos) != '_') digits.append(src.charAt(pos));
                        pos++;
                    }
                }
            }
        }

        var suffixStart = pos;
        if (pos < src.length() && isIdentStart(src.charAt(pos))) {
            while (pos < src.length() && isIdentPart(src.charAt(pos))) pos++;
        }
        var suffix = src.substring(suffixStart, pos);
        if (!suffix.isEmpty() && !isNumberSuffix(suffix)) {
            diagnostics.error(suffixStart, pos, "invalid suffix `" + suffix + "` for number literal");
            suffix = "";
        }
        if (suffix.equals("f32") || suffix.equals("f64")) {
            if (radix != 10) diagnostics.error(start, pos, "binary, octal and hexadecimal float literals are not supported");
            isFloat = true;
        }

        if (digits.isEmpty()) {
            diagnostics.error(start, pos, "no valid digits found for number");
            add(Kind.INT, "0", start, BigInteger.ZERO, 0, suffix);
            return;
        }
        if (isFloat) {
            double value;
            try {
                value = Double.parseDouble(digits.toString());
            } catch (NumberFormatException e) {
                value = 0;
            }
            add(Kind.FLOAT, src.substring(start, pos), start, BigInteger.ZERO, value, suffix);
        } else {
            add(Kind.INT, src.substring(start, pos), start, new BigInteger(digits.toString(), radix), 0, suffix);
        }
    }

    private static boolean isNumberSuffix(String suffix) {
        return switch (suffix) {
            case "u8", "u16", "u32", "u64", "u128", "usize", "i8", "i16", "i32", "i64", "i128", "isize", "f32", "f64" -> true;
            default -> false;
        };
    }

    static String utf8(int cp) {
        if (cp < 0x80) return String.valueOf((char) cp);
        var out = new StringBuilder();
        if (cp < 0x800) {
            out.append((char) (0xC0 | (cp >> 6)));
        } else if (cp < 0x10000) {
            out.append((char) (0xE0 | (cp >> 12)));
            out.append((char) (0x80 | ((cp >> 6) & 0x3F)));
        } else {
            out.append((char) (0xF0 | (cp >> 18)));
            out.append((char) (0x80 | ((cp >> 12) & 0x3F)));
            out.append((char) (0x80 | ((cp >> 6) & 0x3F)));
        }
        out.append((char) (0x80 | (cp & 0x3F)));
        return out.toString();
    }

    private static String describe(char c) {
        return c < 32 || c > 126 ? String.format("'\\u{%x}'", (int) c) : "'" + c + "'";
    }

    static boolean isIdentStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || (c >= 128 && Character.isUnicodeIdentifierStart(c));
    }

    static boolean isIdentPart(char c) {
        return isIdentStart(c) || isDigit(c) || (c >= 128 && Character.isUnicodeIdentifierPart(c) && !Character.isIdentifierIgnorable(c));
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isHex(char c) {
        return isDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }
}
