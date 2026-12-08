// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

final class Lexer {
    static final class SyntaxFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final int pos;
        final int end;

        SyntaxFailure(int pos, int end, String message) {
            super(message, null, false, false);
            this.pos = pos;
            this.end = end;
        }
    }

    private final String src;
    private final int length;
    private int offset;
    private boolean nlsemi;

    Tok tok = Tok.EOF;
    String lit = "";
    Ast.@Nullable Op op;
    Ast.LitKind kind = Ast.LitKind.INT;
    boolean bad;
    int pos;
    int end;

    Lexer(String src) {
        this.src = src;
        this.length = src.length();
        if (src.length() >= 3 && src.charAt(0) == 0xEF && src.charAt(1) == 0xBB && src.charAt(2) == 0xBF) offset = 3;
    }

    String source() {
        return src;
    }

    private int ch(int at) {
        return at < length ? src.charAt(at) & 0xFF : -1;
    }

    private SyntaxFailure error(int at, String message) {
        return new SyntaxFailure(at, at + 1, message);
    }

    void next() {
        var nl = nlsemi;
        nlsemi = false;
        op = null;
        bad = false;

        while (true) {
            while (offset < length) {
                var c = src.charAt(offset);
                if (c == ' ' || c == '\t' || c == '\r' || (c == '\n' && !nl)) {
                    offset++;
                } else {
                    break;
                }
            }

            pos = offset;
            var c = ch(offset);
            if (c < 0) {
                end = offset;
                if (nl) {
                    lit = "EOF";
                    tok = Tok.SEMI;
                } else {
                    tok = Tok.EOF;
                }
                return;
            }

            if (isLetter(c) || c >= 0x80) {
                ident();
                return;
            }

            switch (c) {
                case '\n' -> {
                    offset++;
                    end = offset;
                    lit = "newline";
                    tok = Tok.SEMI;
                    return;
                }
                case '0', '1', '2', '3', '4', '5', '6', '7', '8', '9' -> {
                    number(false);
                    return;
                }
                case '"' -> {
                    stdString();
                    return;
                }
                case '`' -> {
                    rawString();
                    return;
                }
                case '\'' -> {
                    rune();
                    return;
                }
                case '(' -> single(Tok.LPAREN);
                case '[' -> single(Tok.LBRACK);
                case '{' -> single(Tok.LBRACE);
                case ',' -> single(Tok.COMMA);
                case ';' -> {
                    single(Tok.SEMI);
                    lit = "semicolon";
                }
                case ')' -> {
                    single(Tok.RPAREN);
                    nlsemi = true;
                }
                case ']' -> {
                    single(Tok.RBRACK);
                    nlsemi = true;
                }
                case '}' -> {
                    single(Tok.RBRACE);
                    nlsemi = true;
                }
                case ':' -> {
                    if (ch(offset + 1) == '=') {
                        fixed(Tok.DEFINE, 2);
                    } else {
                        single(Tok.COLON);
                    }
                }
                case '.' -> {
                    if (isDecimal(ch(offset + 1))) {
                        number(true);
                        return;
                    }
                    if (ch(offset + 1) == '.' && ch(offset + 2) == '.') {
                        fixed(Tok.DOTDOTDOT, 3);
                    } else {
                        single(Tok.DOT);
                    }
                }
                case '+' -> arith(Ast.Op.ADD, '+');
                case '-' -> arith(Ast.Op.SUB, '-');
                case '*' -> {
                    op = Ast.Op.MUL;
                    if (ch(offset + 1) == '=') {
                        fixed(Tok.ASSIGNOP, 2);
                    } else {
                        single(Tok.STAR);
                    }
                }
                case '/' -> {
                    var n = ch(offset + 1);
                    if (n == '/') {
                        offset += 2;
                        while (offset < length && src.charAt(offset) != '\n') offset++;
                        continue;
                    } else if (n == '*') {
                        var start = offset;
                        var close = src.indexOf("*/", offset + 2);
                        if (close < 0) {
                            offset = length;
                            throw error(start, "comment not terminated");
                        }
                        var hasNewline = src.substring(offset, close).indexOf('\n') >= 0;
                        offset = close + 2;
                        if (hasNewline && nl) {
                            pos = start;
                            end = offset;
                            lit = "newline";
                            tok = Tok.SEMI;
                            return;
                        }
                        continue;
                    }
                    operator(Ast.Op.DIV);
                }
                case '%' -> operator(Ast.Op.REM);
                case '&' -> {
                    var n = ch(offset + 1);
                    if (n == '&') {
                        op = Ast.Op.ANDAND;
                        fixed(Tok.OPERATOR, 2);
                    } else if (n == '^') {
                        op = Ast.Op.ANDNOT;
                        if (ch(offset + 2) == '=') {
                            fixed(Tok.ASSIGNOP, 3);
                        } else {
                            fixed(Tok.OPERATOR, 2);
                        }
                    } else {
                        operator(Ast.Op.AND);
                    }
                }
                case '|' -> {
                    if (ch(offset + 1) == '|') {
                        op = Ast.Op.OROR;
                        fixed(Tok.OPERATOR, 2);
                    } else {
                        operator(Ast.Op.OR);
                    }
                }
                case '^' -> operator(Ast.Op.XOR);
                case '<' -> {
                    var n = ch(offset + 1);
                    if (n == '=') {
                        op = Ast.Op.LEQ;
                        fixed(Tok.OPERATOR, 2);
                    } else if (n == '<') {
                        op = Ast.Op.SHL;
                        if (ch(offset + 2) == '=') {
                            fixed(Tok.ASSIGNOP, 3);
                        } else {
                            fixed(Tok.OPERATOR, 2);
                        }
                    } else if (n == '-') {
                        fixed(Tok.ARROW, 2);
                    } else {
                        op = Ast.Op.LSS;
                        single(Tok.OPERATOR);
                    }
                }
                case '>' -> {
                    var n = ch(offset + 1);
                    if (n == '=') {
                        op = Ast.Op.GEQ;
                        fixed(Tok.OPERATOR, 2);
                    } else if (n == '>') {
                        op = Ast.Op.SHR;
                        if (ch(offset + 2) == '=') {
                            fixed(Tok.ASSIGNOP, 3);
                        } else {
                            fixed(Tok.OPERATOR, 2);
                        }
                    } else {
                        op = Ast.Op.GTR;
                        single(Tok.OPERATOR);
                    }
                }
                case '=' -> {
                    if (ch(offset + 1) == '=') {
                        op = Ast.Op.EQL;
                        fixed(Tok.OPERATOR, 2);
                    } else {
                        single(Tok.ASSIGN);
                    }
                }
                case '!' -> {
                    if (ch(offset + 1) == '=') {
                        op = Ast.Op.NEQ;
                        fixed(Tok.OPERATOR, 2);
                    } else {
                        op = Ast.Op.NOT;
                        single(Tok.OPERATOR);
                    }
                }
                case '~' -> {
                    op = Ast.Op.TILDE;
                    single(Tok.OPERATOR);
                }
                default -> {
                    if (c == 0) throw error(offset, "invalid NUL character");
                    throw error(offset, "invalid character " + formatU(c));
                }
            }
            return;
        }
    }

    private void single(Tok t) {
        fixed(t, 1);
    }

    private void fixed(Tok t, int n) {
        offset += n;
        end = offset;
        tok = t;
    }

    private void operator(Ast.Op o) {
        op = o;
        if (ch(offset + 1) == '=') {
            fixed(Tok.ASSIGNOP, 2);
        } else {
            single(Tok.OPERATOR);
        }
    }

    private void arith(Ast.Op o, int self) {
        op = o;
        var n = ch(offset + 1);
        if (n == self) {
            fixed(Tok.INCOP, 2);
            nlsemi = true;
        } else if (n == '=') {
            fixed(Tok.ASSIGNOP, 2);
        } else {
            single(Tok.OPERATOR);
        }
    }

    private void ident() {
        var start = offset;
        var first = true;
        while (offset < length) {
            var c = src.charAt(offset) & 0xFF;
            if (c < 0x80) {
                if (isLetter(c) || (!first && isDecimal(c))) {
                    offset++;
                    first = false;
                    continue;
                }
                break;
            }
            var cp = decodeRune(offset);
            var size = runeSize(offset);
            if (cp < 0) throw error(offset, "invalid UTF-8 encoding");
            if (Character.isDigit(cp)) {
                if (first) throw error(offset, "identifier cannot begin with digit " + formatU(cp));
            } else if (!Character.isLetter(cp)) {
                if (first) throw error(offset, "invalid character " + formatU(cp));
                throw error(offset, "invalid character " + formatU(cp) + " in identifier");
            }
            offset += size;
            first = false;
        }
        end = offset;
        lit = src.substring(start, offset);
        var keyword = Tok.keyword(lit);
        if (keyword != null) {
            tok = keyword;
            nlsemi = keyword == Tok.BREAK || keyword == Tok.CONTINUE || keyword == Tok.FALLTHROUGH || keyword == Tok.RETURN;
        } else {
            tok = Tok.NAME;
            nlsemi = true;
        }
    }

    int decodeRune(int at) {
        return Utf8.decode(src, at, length);
    }

    private int runeSize(int at) {
        return Math.max(1, Utf8.size(src, at, length));
    }

    static String formatU(int cp) {
        var hex = Integer.toHexString(cp).toUpperCase(java.util.Locale.ROOT);
        var u = "U+" + "0000".substring(Math.min(4, hex.length())) + hex;
        if (cp >= 0x20 && cp != 0x7F && Character.isDefined(cp) && !Character.isISOControl(cp)) {
            return u + " '" + new String(Character.toChars(cp)) + "'";
        }
        return u;
    }

    private static String baseName(int base) {
        return switch (base) {
            case 2 -> "binary";
            case 8 -> "octal";
            case 16 -> "hexadecimal";
            default -> "decimal";
        };
    }

    private int invalidDigit;

    private int digits(int base) {
        var digsep = 0;
        if (base <= 10) {
            var max = '0' + base;
            while (true) {
                var c = ch(offset);
                if (isDecimal(c) || c == '_') {
                    var ds = 1;
                    if (c == '_') {
                        ds = 2;
                    } else if (c >= max && invalidDigit < 0) {
                        invalidDigit = offset;
                    }
                    digsep |= ds;
                    offset++;
                } else {
                    break;
                }
            }
        } else {
            while (true) {
                var c = ch(offset);
                if (isHex(c) || c == '_') {
                    digsep |= c == '_' ? 2 : 1;
                    offset++;
                } else {
                    break;
                }
            }
        }
        return digsep;
    }

    private void number(boolean seenPoint) {
        var start = offset;
        var ok = true;
        var litKind = Ast.LitKind.INT;
        var base = 10;
        var prefix = 0;
        var digsep = 0;
        invalidDigit = -1;
        String message = null;
        var messageAt = start;

        if (!seenPoint) {
            if (ch(offset) == '0') {
                offset++;
                switch (lower(ch(offset))) {
                    case 'x' -> {
                        offset++;
                        base = 16;
                        prefix = 'x';
                    }
                    case 'o' -> {
                        offset++;
                        base = 8;
                        prefix = 'o';
                    }
                    case 'b' -> {
                        offset++;
                        base = 2;
                        prefix = 'b';
                    }
                    default -> {
                        base = 8;
                        prefix = '0';
                        digsep = 1;
                    }
                }
            }
            digsep |= digits(base);
            if (ch(offset) == '.') {
                if (prefix == 'o' || prefix == 'b') {
                    message = "invalid radix point in " + baseName(base) + " literal";
                    messageAt = offset;
                    ok = false;
                }
                offset++;
                seenPoint = true;
            }
        } else {
            offset++;
        }

        if (seenPoint) {
            litKind = Ast.LitKind.FLOAT;
            digsep |= digits(base);
        }

        if ((digsep & 1) == 0 && ok) {
            message = baseName(base) + " literal has no digits";
            messageAt = offset;
            ok = false;
        }

        var e = lower(ch(offset));
        if (e == 'e' || e == 'p') {
            if (ok) {
                if (e == 'e' && prefix != 0 && prefix != '0') {
                    message = "'" + (char) ch(offset) + "' exponent requires decimal mantissa";
                    messageAt = offset;
                    ok = false;
                } else if (e == 'p' && prefix != 'x') {
                    message = "'" + (char) ch(offset) + "' exponent requires hexadecimal mantissa";
                    messageAt = offset;
                    ok = false;
                }
            }
            offset++;
            litKind = Ast.LitKind.FLOAT;
            if (ch(offset) == '+' || ch(offset) == '-') offset++;
            var saved = invalidDigit;
            var ds = digits(10);
            invalidDigit = saved;
            digsep = ds | (digsep & 2);
            if ((ds & 1) == 0 && ok) {
                message = "exponent has no digits";
                messageAt = offset;
                ok = false;
            }
        } else if (prefix == 'x' && litKind == Ast.LitKind.FLOAT && ok) {
            message = "hexadecimal mantissa requires a 'p' exponent";
            messageAt = offset;
            ok = false;
        }

        if (ch(offset) == 'i') {
            litKind = Ast.LitKind.IMAG;
            offset++;
        }

        end = offset;
        lit = src.substring(start, offset);
        tok = Tok.LITERAL;
        kind = litKind;
        nlsemi = true;

        if (litKind == Ast.LitKind.INT && invalidDigit >= 0 && ok) {
            message = "invalid digit '" + (char) ch(invalidDigit) + "' in " + baseName(base) + " literal";
            messageAt = invalidDigit;
            ok = false;
        }
        if ((digsep & 2) != 0 && ok) {
            var i = invalidSep(lit);
            if (i >= 0) {
                message = "'_' must separate successive digits";
                messageAt = start + i;
                ok = false;
            }
        }
        if (message != null) throw error(messageAt, message);
        bad = !ok;
    }

    private static int invalidSep(String x) {
        var x1 = ' ';
        var d = '.';
        var i = 0;
        if (x.length() >= 2 && x.charAt(0) == '0') {
            x1 = (char) lower(x.charAt(1));
            if (x1 == 'x' || x1 == 'o' || x1 == 'b') {
                d = '0';
                i = 2;
            }
        }
        for (; i < x.length(); i++) {
            var p = d;
            d = x.charAt(i);
            if (d == '_') {
                if (p != '0') return i;
            } else if (isDecimal(d) || (x1 == 'x' && isHex(d))) {
                d = '0';
            } else {
                if (p == '_') return i - 1;
                d = '.';
            }
        }
        if (d == '_') return x.length() - 1;
        return -1;
    }

    private void stdString() {
        var start = offset;
        offset++;
        while (true) {
            var c = ch(offset);
            if (c == '"') {
                offset++;
                break;
            }
            if (c == '\\') {
                offset++;
                escape('"');
                continue;
            }
            if (c == '\n') throw error(offset, "newline in string");
            if (c < 0) throw error(start, "string literal not terminated");
            offset++;
        }
        finishLiteral(start, Ast.LitKind.STRING);
    }

    private void rawString() {
        var start = offset;
        var close = src.indexOf('`', offset + 1);
        if (close < 0) {
            offset = length;
            throw error(start, "raw string literal not terminated");
        }
        offset = close + 1;
        finishLiteral(start, Ast.LitKind.STRING);
    }

    private void rune() {
        var start = offset;
        offset++;
        var n = 0;
        for (; ; n++) {
            var c = ch(offset);
            if (c == '\'') {
                if (n == 0) throw error(offset, "empty rune literal or unescaped ' in rune literal");
                if (n != 1) throw error(start, "more than one character in rune literal");
                offset++;
                break;
            }
            if (c == '\\') {
                offset++;
                escape('\'');
                continue;
            }
            if (c == '\n') throw error(offset, "newline in rune literal");
            if (c < 0) throw error(start, "rune literal not terminated");
            if (c >= 0x80) {
                offset += runeSize(offset);
            } else {
                offset++;
            }
        }
        finishLiteral(start, Ast.LitKind.RUNE);
    }

    private void finishLiteral(int start, Ast.LitKind litKind) {
        end = offset;
        lit = src.substring(start, offset);
        tok = Tok.LITERAL;
        kind = litKind;
        nlsemi = true;
    }

    private void escape(int quote) {
        var c = ch(offset);
        int n;
        int base;
        long max;
        if (c == quote) {
            offset++;
            return;
        }
        switch (c) {
            case 'a', 'b', 'f', 'n', 'r', 't', 'v', '\\' -> {
                offset++;
                return;
            }
            case '0', '1', '2', '3', '4', '5', '6', '7' -> {
                n = 3;
                base = 8;
                max = 255;
            }
            case 'x' -> {
                offset++;
                n = 2;
                base = 16;
                max = 255;
            }
            case 'u' -> {
                offset++;
                n = 4;
                base = 16;
                max = 0x10FFFF;
            }
            case 'U' -> {
                offset++;
                n = 8;
                base = 16;
                max = 0x10FFFF;
            }
            default -> {
                if (c < 0) return;
                throw error(offset, "unknown escape");
            }
        }
        long x = 0;
        for (var i = n; i > 0; i--) {
            var d = ch(offset);
            if (d < 0) return;
            var digit = base;
            if (isDecimal(d)) {
                digit = d - '0';
            } else if (lower(d) >= 'a' && lower(d) <= 'f') {
                digit = lower(d) - 'a' + 10;
            }
            if (digit >= base) {
                var shown = d == '\n' ? "'\\n'" : d == '\'' ? "'\\''" : "'" + (char) d + "'";
                throw error(offset, "invalid character " + shown + " in " + baseName(base) + " escape");
            }
            x = x * base + digit;
            offset++;
        }
        if (x > max && base == 8) throw error(offset, "octal escape value " + x + " > 255");
        if (x > max || (x >= 0xD800 && x < 0xE000)) {
            throw error(offset, "escape is invalid Unicode code point " + formatU((int) Math.min(x, Integer.MAX_VALUE)));
        }
    }

    static boolean isLetter(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
    }

    static boolean isDecimal(int c) {
        return c >= '0' && c <= '9';
    }

    static boolean isHex(int c) {
        return isDecimal(c) || (lower(c) >= 'a' && lower(c) <= 'f');
    }

    static int lower(int c) {
        return c | 0x20;
    }
}
