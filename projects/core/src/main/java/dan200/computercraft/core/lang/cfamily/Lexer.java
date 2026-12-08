// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import java.util.ArrayList;
import java.util.List;

final class Lexer {
    private static final String[] PUNCT = {
        "%:%:", "...", "<<=", ">>=", "<=>", "->*",
        "->", "++", "--", "<<", ">>", "<=", ">=", "==", "!=", "&&", "||", "*=", "/=", "%=", "+=", "-=", "&=", "^=",
        "|=", "##", "::", ".*", "<:", ":>", "<%", "%>", "%:",
        "#", "[", "]", "(", ")", "{", "}", ".", "&", "*", "+", "-", "~", "!", "/", "%", "<", ">", "^", "|", "?", ":",
        ";", "=", ",", "@", "$", "`", "\\",
    };

    private final String src;
    private final int len;
    private final Diags diags;
    private final boolean cpp;
    private final boolean fixedPos;
    private final int fixedLine;
    private final int fixedCol;
    private final int file;
    private final boolean reportErrors;

    private int pos;
    private int line = 1;
    private int col = 1;

    Lexer(String src, Diags diags, boolean cpp, int file, boolean reportErrors) {
        this(src, diags, cpp, file, reportErrors, false, 0, 0);
    }

    Lexer(String src, Diags diags, boolean cpp, int file, boolean reportErrors, boolean fixedPos, int fixedLine, int fixedCol) {
        this.src = src;
        this.len = src.length();
        this.diags = diags;
        this.cpp = cpp;
        this.file = file;
        this.reportErrors = reportErrors;
        this.fixedPos = fixedPos;
        this.fixedLine = fixedLine;
        this.fixedCol = fixedCol;
    }

    private int peekAt(int offset) {
        var p = pos;
        for (var i = 0; ; i++) {
            p = skipSplices(p);
            if (p >= len) return -1;
            if (i == offset) return src.charAt(p);
            p++;
        }
    }

    private int skipSplices(int p) {
        while (p < len && src.charAt(p) == '\\') {
            var q = p + 1;
            while (q < len && (src.charAt(q) == ' ' || src.charAt(q) == '\t') && q < p + 64) q++;
            if (q < len && src.charAt(q) == '\n') {
                p = q + 1;
            } else if (q + 1 < len && src.charAt(q) == '\r' && src.charAt(q + 1) == '\n') {
                p = q + 2;
            } else {
                break;
            }
        }
        return p;
    }

    private int peek() {
        return peekAt(0);
    }

    private void advance() {
        while (true) {
            var p = skipSplices(pos);
            if (p == pos) break;
            for (var i = pos; i < p; i++) {
                if (src.charAt(i) == '\n') {
                    line++;
                    col = 1;
                }
            }
            pos = p;
        }
        if (pos >= len) return;
        var c = src.charAt(pos++);
        if (c == '\n') {
            line++;
            col = 1;
        } else {
            col++;
        }
    }

    private Token make(Token.Kind kind, String text, int tline, int tcol) {
        if (fixedPos) return new Token(kind, text, fixedLine, fixedCol, file, tline);
        return new Token(kind, text, tline, tcol, file, tline);
    }

    List<Token> tokenize() {
        var out = new ArrayList<Token>(Math.max(16, len / 4));
        var lineStart = true;
        var space = false;
        while (true) {
            var c = peek();
            if (c < 0) break;
            if (c == '\n') {
                var t = make(Token.Kind.NEWLINE, "\n", line, col);
                advance();
                out.add(t);
                lineStart = true;
                space = false;
                continue;
            }
            if (c == ' ' || c == '\t' || c == '\r' || c == '\f' || c == 11) {
                advance();
                space = true;
                continue;
            }
            if (c == '/' && peekAt(1) == '/') {
                while (peek() >= 0 && peek() != '\n') advance();
                space = true;
                continue;
            }
            if (c == '/' && peekAt(1) == '*') {
                var sl = line;
                var sc = col;
                advance();
                advance();
                var closed = false;
                while (peek() >= 0) {
                    if (peek() == '*' && peekAt(1) == '/') {
                        advance();
                        advance();
                        closed = true;
                        break;
                    }
                    advance();
                }
                if (!closed && reportErrors) diags.error(sl, sc, sc + 2, "unterminated /* comment");
                space = true;
                continue;
            }
            var tline = line;
            var tcol = col;
            var tok = lexToken();
            if (fixedPos) {
                tok.line = fixedLine;
                tok.col = fixedCol;
            } else {
                tok.line = tline;
                tok.col = tcol;
            }
            tok.file = file;
            tok.lline = tline;
            tok.spaceBefore = space;
            tok.lineStart = lineStart;
            out.add(tok);
            lineStart = false;
            space = false;
        }
        if (out.isEmpty() || out.get(out.size() - 1).kind != Token.Kind.NEWLINE) {
            out.add(make(Token.Kind.NEWLINE, "\n", line, col));
        }
        out.add(make(Token.Kind.EOF, "", line, col));
        return out;
    }

    private static boolean isIdentStart(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || c >= 0x80;
    }

    private static boolean isIdentChar(int c) {
        return isIdentStart(c) || (c >= '0' && c <= '9');
    }

    private Token lexToken() {
        var tline = line;
        var tcol = col;
        var c = peek();
        if (c == 'L' || c == 'u' || c == 'U' || c == 'R') {
            var prefixLen = 0;
            var c1 = peekAt(1);
            if (c == 'u' && c1 == '8') {
                prefixLen = 2;
            } else if (c != 'R') {
                prefixLen = 1;
            }
            var q = peekAt(prefixLen);
            var raw = false;
            if (cpp && (c == 'R' && prefixLen == 0 || q == 'R')) {
                if (c == 'R') {
                    raw = peekAt(1) == '"';
                } else {
                    raw = peekAt(prefixLen + 1) == '"';
                }
            }
            if (raw) {
                var sb = new StringBuilder();
                var n = c == 'R' ? 0 : prefixLen;
                for (var i = 0; i < n; i++) {
                    sb.append((char) peek());
                    advance();
                }
                return lexRawString(sb, tline, tcol);
            }
            if (c != 'R' && (q == '"' || q == '\'')) {
                var sb = new StringBuilder();
                for (var i = 0; i < prefixLen; i++) {
                    sb.append((char) peek());
                    advance();
                }
                return lexQuoted(sb, (char) q, tline, tcol);
            }
        }
        if (isIdentStart(c)) {
            var sb = new StringBuilder();
            while (isIdentChar(peek())) {
                sb.append((char) peek());
                advance();
            }
            while (peek() == '$' || isIdentChar(peek())) {
                sb.append((char) peek());
                advance();
            }
            return make(Token.Kind.IDENT, sb.toString(), tline, tcol);
        }
        if ((c >= '0' && c <= '9') || (c == '.' && peekAt(1) >= '0' && peekAt(1) <= '9')) {
            var sb = new StringBuilder();
            sb.append((char) c);
            advance();
            while (true) {
                var d = peek();
                if ((d == '+' || d == '-') && sb.length() > 0) {
                    var prev = sb.charAt(sb.length() - 1);
                    if (prev == 'e' || prev == 'E' || prev == 'p' || prev == 'P') {
                        sb.append((char) d);
                        advance();
                        continue;
                    }
                }
                if (d == '\'' && isIdentChar(peekAt(1))) {
                    advance();
                    continue;
                }
                if (isIdentChar(d) || d == '.') {
                    sb.append((char) d);
                    advance();
                    continue;
                }
                break;
            }
            return make(Token.Kind.NUMBER, sb.toString(), tline, tcol);
        }
        if (c == '"' || c == '\'') return lexQuoted(new StringBuilder(), (char) c, tline, tcol);
        for (var p : PUNCT) {
            if (matches(p)) {
                if (cpp && p.equals("<:") && peekAt(2) == ':' && peekAt(3) != ':' && peekAt(3) != '>') continue;
                for (var i = 0; i < p.length(); i++) advance();
                var text = switch (p) {
                    case "<:" -> "[";
                    case ":>" -> "]";
                    case "<%" -> "{";
                    case "%>" -> "}";
                    case "%:" -> "#";
                    case "%:%:" -> "##";
                    default -> p;
                };
                return make(Token.Kind.PUNCT, text, tline, tcol);
            }
        }
        advance();
        return make(Token.Kind.OTHER, String.valueOf((char) c), tline, tcol);
    }

    private boolean matches(String p) {
        for (var i = 0; i < p.length(); i++) {
            if (peekAt(i) != p.charAt(i)) return false;
        }
        return true;
    }

    private Token lexQuoted(StringBuilder sb, char quote, int tline, int tcol) {
        sb.append(quote);
        advance();
        while (true) {
            var c = peek();
            if (c < 0 || c == '\n') {
                if (reportErrors) {
                    diags.warn(tline, tcol, tcol + 1, "missing terminating " + (quote == '"' ? "'\"'" : "' character"));
                }
                return make(Token.Kind.OTHER, sb.toString(), tline, tcol);
            }
            sb.append((char) c);
            advance();
            if (c == '\\') {
                var d = peek();
                if (d >= 0 && d != '\n') {
                    sb.append((char) d);
                    advance();
                }
            } else if (c == quote) {
                break;
            }
        }
        return make(quote == '"' ? Token.Kind.STRING : Token.Kind.CHAR, sb.toString(), tline, tcol);
    }

    private Token lexRawString(StringBuilder sb, int tline, int tcol) {
        sb.append('R');
        advance();
        sb.append('"');
        advance();
        var delim = new StringBuilder();
        while (peek() >= 0 && peek() != '(' && delim.length() < 17) {
            delim.append((char) peek());
            advance();
        }
        if (peek() != '(') {
            if (reportErrors) diags.error(tline, tcol, tcol + 1, "invalid delimiter in raw string literal");
            return make(Token.Kind.OTHER, sb.toString(), tline, tcol);
        }
        sb.append(delim).append('(');
        advance();
        var end = ")" + delim + "\"";
        var close = src.indexOf(end, pos);
        if (close < 0) {
            if (reportErrors) diags.error(tline, tcol, tcol + 1, "missing terminating '\"' character");
            while (pos < len) advanceRaw();
            return make(Token.Kind.OTHER, sb.toString(), tline, tcol);
        }
        while (pos < close + end.length()) {
            sb.append(src.charAt(pos));
            advanceRaw();
        }
        return make(Token.Kind.STRING, sb.toString(), tline, tcol);
    }

    private void advanceRaw() {
        var c = src.charAt(pos++);
        if (c == '\n') {
            line++;
            col = 1;
        } else {
            col++;
        }
    }
}
