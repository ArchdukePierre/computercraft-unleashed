// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class Lexer {
    private static final String[] OPS = {
        "<<=", "...", "->", "::", "++", "--", "&&", "||", "==", "!=", "<=",
        "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<", "=>", "??=", "??", "?.", "?[", "..",
        "(", ")", "{", "}", "[", "]", ";", ",", ".", "@", "=", ">", "<", "!", "~", "?", ":", "+", "-", "*", "/",
        "&", "|", "^", "%", "#",
    };

    public static final Set<String> JAVA_KEYWORDS = Set.of(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
        "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if",
        "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private",
        "protected", "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
        "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false", "null", "_"
    );

    public static final Set<String> CSHARP_KEYWORDS = Set.of(
        "abstract", "as", "base", "bool", "break", "byte", "case", "catch", "char", "checked", "class", "const",
        "continue", "decimal", "default", "delegate", "do", "double", "else", "enum", "event", "explicit", "extern",
        "false", "finally", "fixed", "float", "for", "foreach", "goto", "if", "implicit", "in", "int", "interface",
        "internal", "is", "lock", "long", "namespace", "new", "null", "object", "operator", "out", "override",
        "params", "private", "protected", "public", "readonly", "ref", "return", "sbyte", "sealed", "short",
        "sizeof", "stackalloc", "static", "string", "struct", "switch", "this", "throw", "true", "try", "typeof",
        "uint", "ulong", "unchecked", "unsafe", "ushort", "using", "virtual", "void", "volatile", "while"
    );

    private final String src;
    private final boolean csharp;
    private final Diags diags;
    private final int[] lineStarts;
    private int pos;
    private final List<Token> tokens = new ArrayList<>();
    private boolean sawSpace;
    private boolean failed;

    public Lexer(String src, boolean csharp, Diags diags) {
        this.src = src;
        this.csharp = csharp;
        this.diags = diags;
        var starts = new ArrayList<Integer>();
        starts.add(0);
        for (var i = 0; i < src.length(); i++) {
            if (src.charAt(i) == '\n') starts.add(i + 1);
        }
        lineStarts = new int[starts.size()];
        for (var i = 0; i < lineStarts.length; i++) lineStarts[i] = starts.get(i);
    }

    public int lineOf(int offset) {
        var lo = 0;
        var hi = lineStarts.length - 1;
        while (lo < hi) {
            var mid = (lo + hi + 1) >>> 1;
            if (lineStarts[mid] <= offset) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo + 1;
    }

    public int colOf(int offset) {
        return offset - lineStarts[lineOf(offset) - 1] + 1;
    }

    public String lineText(int line) {
        if (line < 1 || line > lineStarts.length) return "";
        var start = lineStarts[line - 1];
        var end = src.indexOf('\n', start);
        if (end < 0) end = src.length();
        if (end > start && src.charAt(end - 1) == '\r') end--;
        return src.substring(start, end);
    }

    public boolean failed() {
        return failed;
    }

    private void error(int at, int endAt, String message) {
        if (failed) return;
        failed = true;
        diags.error(lineOf(at), colOf(at), Math.max(colOf(at) + 1, endAt > at ? colOf(Math.min(endAt, src.length())) : colOf(at) + 1), message);
    }

    private char peek(int offset) {
        var i = pos + offset;
        return i < src.length() ? src.charAt(i) : '\0';
    }

    private boolean more() {
        return pos < src.length();
    }

    public List<Token> tokenize() {
        if (src.startsWith("ï»¿")) pos = 3;
        while (!failed) {
            skipSpace();
            if (failed) break;
            if (!more()) {
                add(Token.EOF, "<EOF>", null, pos, pos);
                break;
            }
            lexOne();
        }
        if (failed) {
            tokens.add(new Token(Token.EOF, "<EOF>", null, src.length(), src.length(), lineOf(src.length()), colOf(src.length()), false, true, null));
        }
        return tokens;
    }

    private void add(int kind, String text, @Nullable Object value, int start, int end) {
        tokens.add(new Token(kind, text, value, start, end, lineOf(start), colOf(start), false, sawSpace, null));
        sawSpace = false;
    }

    private void skipSpace() {
        while (more()) {
            var c = src.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f' || c == '\u000B') {
                pos++;
                sawSpace = true;
            } else if (c == '/' && peek(1) == '/') {
                while (more() && src.charAt(pos) != '\n') pos++;
                sawSpace = true;
            } else if (c == '/' && peek(1) == '*') {
                var start = pos;
                var close = src.indexOf("*/", pos + 2);
                if (close < 0) {
                    error(start, start + 2, csharp ? "error CS1035: End-of-file found, '*/' expected" : "unclosed comment");
                    pos = src.length();
                    return;
                }
                pos = close + 2;
                sawSpace = true;
            } else if (csharp && c == '#' && atLineStart()) {
                while (more() && src.charAt(pos) != '\n') pos++;
                sawSpace = true;
            } else {
                return;
            }
        }
    }

    private boolean atLineStart() {
        var i = pos - 1;
        while (i >= 0 && (src.charAt(i) == ' ' || src.charAt(i) == '\t')) i--;
        return i < 0 || src.charAt(i) == '\n';
    }

    private static boolean isIdentStart(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_' || c == '$' || c >= 0x80;
    }

    private static boolean isIdentPart(char c) {
        return isIdentStart(c) || c >= '0' && c <= '9';
    }

    private void lexOne() {
        var start = pos;
        var c = src.charAt(pos);
        if (csharp && c == '@' && (peek(1) == '"' || peek(1) == '$' && peek(2) == '"')) {
            lexCsString();
            return;
        }
        if (csharp && c == '$' && (peek(1) == '"' || peek(1) == '@' && peek(2) == '"' || peek(1) == '$')) {
            lexCsString();
            return;
        }
        if (csharp && c == '@' && isIdentStart(peek(1))) {
            pos++;
            var s = pos;
            while (more() && isIdentPart(src.charAt(pos))) pos++;
            tokens.add(new Token(Token.IDENT, src.substring(s, pos), null, start, pos, lineOf(start), colOf(start), false, sawSpace, null));
            sawSpace = false;
            return;
        }
        if (isIdentStart(c) && !(csharp && c == '$')) {
            while (more() && isIdentPart(src.charAt(pos)) && !(csharp && src.charAt(pos) == '$')) pos++;
            var text = src.substring(start, pos);
            var kw = (csharp ? CSHARP_KEYWORDS : JAVA_KEYWORDS).contains(text);
            tokens.add(new Token(Token.IDENT, text, null, start, pos, lineOf(start), colOf(start), kw, sawSpace, null));
            sawSpace = false;
            return;
        }
        if (c >= '0' && c <= '9' || c == '.' && peek(1) >= '0' && peek(1) <= '9') {
            lexNumber();
            return;
        }
        if (c == '"') {
            if (!csharp && peek(1) == '"' && peek(2) == '"') {
                lexTextBlock();
            } else if (csharp && peek(1) == '"' && peek(2) == '"') {
                lexCsString();
            } else if (csharp) {
                lexCsString();
            } else {
                lexString();
            }
            return;
        }
        if (c == '\'') {
            lexChar();
            return;
        }
        for (var op : OPS) {
            if (src.startsWith(op, pos)) {
                if (!csharp && (op.equals("=>") || op.equals("??") || op.equals("??=") || op.equals("?.") || op.equals("?[") || op.equals("..") || op.equals("#"))) continue;
                pos += op.length();
                add(Token.OP, op, null, start, pos);
                return;
            }
        }
        if (c == '\\' && !csharp && peek(1) == 'u') {
            error(start, start + 2, "illegal unicode escape");
            return;
        }
        error(start, start + 1, csharp ? "error CS1056: Unexpected character '" + c + "'" : "illegal character: '" + (c < 0x20 || c > 0x7e ? String.format("\\u%04x", (int) c) : String.valueOf(c)) + "'");
    }

    private void lexNumber() {
        var start = pos;
        var isHex = false;
        var isBin = false;
        var isOctal = false;
        var isFloat = false;
        if (src.charAt(pos) == '0' && (peek(1) == 'x' || peek(1) == 'X')) {
            isHex = true;
            pos += 2;
            while (more() && (Character.digit(src.charAt(pos), 16) >= 0 || src.charAt(pos) == '_')) pos++;
            if (more() && (src.charAt(pos) == '.' || src.charAt(pos) == 'p' || src.charAt(pos) == 'P') && !csharp) {
                isFloat = true;
                if (src.charAt(pos) == '.') {
                    pos++;
                    while (more() && (Character.digit(src.charAt(pos), 16) >= 0 || src.charAt(pos) == '_')) pos++;
                }
                if (more() && (src.charAt(pos) == 'p' || src.charAt(pos) == 'P')) {
                    pos++;
                    if (more() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) pos++;
                    while (more() && Character.isDigit(src.charAt(pos))) pos++;
                }
            }
        } else if (src.charAt(pos) == '0' && (peek(1) == 'b' || peek(1) == 'B')) {
            isBin = true;
            pos += 2;
            while (more() && (src.charAt(pos) == '0' || src.charAt(pos) == '1' || src.charAt(pos) == '_')) pos++;
        } else {
            if (src.charAt(pos) == '0' && !csharp) isOctal = true;
            while (more() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '_')) pos++;
            if (more() && src.charAt(pos) == '.' && peek(1) >= '0' && peek(1) <= '9') {
                isFloat = true;
                pos++;
                while (more() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '_')) pos++;
            } else if (more() && src.charAt(pos) == '.' && !csharp && !isIdentStart(peek(1)) && peek(1) != '.') {
                isFloat = true;
                pos++;
            }
            if (more() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                var save = pos;
                pos++;
                if (more() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) pos++;
                if (more() && Character.isDigit(src.charAt(pos))) {
                    isFloat = true;
                    while (more() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '_')) pos++;
                } else {
                    pos = save;
                }
            }
        }
        var bodyEnd = pos;
        var suffix = "";
        while (more() && isIdentPart(src.charAt(pos))) pos++;
        suffix = src.substring(bodyEnd, pos);
        var body = src.substring(start, bodyEnd).replace("_", "");
        var text = src.substring(start, pos);
        if (body.endsWith("_") || src.substring(start, bodyEnd).endsWith("_")) {
            error(start, pos, csharp ? "error CS1001: Identifier expected" : "illegal underscore");
            return;
        }
        var lower = suffix.toLowerCase(java.util.Locale.ROOT);
        try {
            if (isFloat || !isHex && (lower.equals("f") || lower.equals("d") || lower.equals("m"))) {
                if (lower.equals("f")) {
                    var v = isHex ? (float) Double.parseDouble(body + (body.contains("p") || body.contains("P") ? "" : "p0")) : Float.parseFloat(body);
                    if (Float.isInfinite(v)) {
                        error(start, pos, csharp ? "error CS0594: Floating-point constant is outside the range of type 'float'" : "floating-point number too large");
                        return;
                    }
                    add(Token.FLOAT, text, (double) v, start, pos);
                } else if (lower.equals("m") && csharp) {
                    add(Token.DECIMAL, text, new java.math.BigDecimal(body), start, pos);
                } else if (lower.isEmpty() || lower.equals("d")) {
                    var v = Double.parseDouble(isHex && !(body.contains("p") || body.contains("P")) ? body + "p0" : body);
                    if (Double.isInfinite(v)) {
                        error(start, pos, csharp ? "error CS0594: Floating-point constant is outside the range of type 'double'" : "floating-point number too large");
                        return;
                    }
                    if (v == 0 && hasNonZeroDigit(body) && !csharp) {
                        error(start, pos, "floating-point number too small");
                        return;
                    }
                    add(Token.DOUBLE, text, v, start, pos);
                } else {
                    error(start, pos, csharp ? "error CS1002: ; expected" : "';' expected");
                }
                return;
            }
            BigInteger value;
            if (isHex) {
                value = new BigInteger(body.substring(2), 16);
            } else if (isBin) {
                value = new BigInteger(body.substring(2), 2);
            } else if (isOctal && body.length() > 1) {
                for (var i = 1; i < body.length(); i++) {
                    if (body.charAt(i) > '7') {
                        error(start, pos, "integer number too large");
                        return;
                    }
                }
                value = new BigInteger(body.substring(1), 8);
            } else {
                value = new BigInteger(body);
            }
            var radix10 = !isHex && !isBin && !isOctal;
            if (csharp) {
                lexCsInteger(text, value, lower, start);
                return;
            }
            if (lower.equals("l")) {
                if (radix10 ? value.compareTo(BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE)) > 0 : value.bitLength() > 64) {
                    error(start, pos, "integer number too large");
                    return;
                }
                add(Token.LONG, text, value.longValue(), start, pos);
            } else if (lower.isEmpty()) {
                if (radix10 ? value.compareTo(BigInteger.valueOf(2147483648L)) > 0 : value.bitLength() > 32) {
                    error(start, pos, "integer number too large");
                    return;
                }
                add(Token.INT, text, radix10 ? value.longValue() : (long) value.intValue(), start, pos);
            } else {
                error(start, pos, "';' expected");
            }
        } catch (NumberFormatException e) {
            error(start, pos, csharp ? "error CS1013: Invalid number" : "malformed floating-point literal");
        }
    }

    private static boolean hasNonZeroDigit(String body) {
        for (var i = 0; i < body.length(); i++) {
            var c = body.charAt(i);
            if (c == 'e' || c == 'E' || c == 'p' || c == 'P') break;
            if (c >= '1' && c <= '9') return true;
        }
        return false;
    }

    private void lexCsInteger(String text, BigInteger value, String suffix, int start) {
        var isU = suffix.contains("u");
        var isL = suffix.contains("l");
        if (!suffix.isEmpty() && !suffix.equals("u") && !suffix.equals("l") && !suffix.equals("ul") && !suffix.equals("lu")) {
            error(start, pos, "error CS1002: ; expected");
            return;
        }
        if (value.bitLength() > 64) {
            error(start, pos, "error CS1021: Integral constant is too large");
            return;
        }
        var v = value.longValue();
        var fitsInt = value.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) <= 0;
        var fitsUInt = value.compareTo(BigInteger.valueOf(0xFFFFFFFFL)) <= 0;
        var fitsLong = value.bitLength() <= 63;
        int kind;
        if (!isU && !isL) {
            kind = fitsInt ? Token.INT : fitsUInt ? Token.UINT : fitsLong ? Token.LONG : Token.ULONG;
        } else if (isU && !isL) {
            kind = fitsUInt ? Token.UINT : Token.ULONG;
        } else if (!isU) {
            kind = fitsLong ? Token.LONG : Token.ULONG;
        } else {
            kind = Token.ULONG;
        }
        add(kind, text, v, start, pos);
    }

    private int readEscape(int literalStart, boolean inChar) {
        var at = pos;
        pos++;
        if (!more()) {
            error(literalStart, pos, csharp ? "error CS1010: Newline in constant" : inChar ? "unclosed character literal" : "unclosed string literal");
            return -1;
        }
        var c = src.charAt(pos++);
        switch (c) {
            case 'n':
                return '\n';
            case 't':
                return '\t';
            case 'r':
                return '\r';
            case 'b':
                return '\b';
            case 'f':
                return '\f';
            case '0':
                if (csharp) return 0;
                break;
            case '\\':
                return '\\';
            case '\'':
                return '\'';
            case '"':
                return '"';
            case 's':
                if (!csharp) return ' ';
                break;
            case 'a':
                if (csharp) return 7;
                break;
            case 'v':
                if (csharp) return 11;
                break;
            case 'e':
                if (csharp) return 27;
                break;
            case 'u': {
                while (!csharp && more() && src.charAt(pos) == 'u') pos++;
                if (pos + 4 > src.length()) break;
                try {
                    var v = Integer.parseInt(src.substring(pos, pos + 4), 16);
                    pos += 4;
                    return v;
                } catch (NumberFormatException e) {
                    break;
                }
            }
            case 'x':
                if (csharp) {
                    var s = pos;
                    while (more() && pos - s < 4 && Character.digit(src.charAt(pos), 16) >= 0) pos++;
                    if (pos == s) break;
                    return Integer.parseInt(src.substring(s, pos), 16);
                }
                break;
            case 'U':
                if (csharp && pos + 8 <= src.length()) {
                    try {
                        var v = Integer.parseInt(src.substring(pos, pos + 8), 16);
                        pos += 8;
                        return v;
                    } catch (NumberFormatException e) {
                        break;
                    }
                }
                break;
            default:
                break;
        }
        if (!csharp && c >= '0' && c <= '7') {
            var v = c - '0';
            var max = c <= '3' ? 2 : 1;
            for (var i = 0; i < max && more() && src.charAt(pos) >= '0' && src.charAt(pos) <= '7'; i++) {
                v = v * 8 + (src.charAt(pos) - '0');
                pos++;
            }
            return v;
        }
        error(at, pos, csharp ? "error CS1009: Unrecognized escape sequence" : "illegal escape character in " + (inChar ? "character" : "string") + " literal");
        return -1;
    }

    private static void appendCode(StringBuilder sb, int code) {
        if (code < 0x100) {
            sb.append((char) code);
        } else {
            var bytes = new String(Character.toChars(code)).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            for (var b : bytes) sb.append((char) (b & 0xFF));
        }
    }

    private void lexString() {
        var start = pos;
        pos++;
        var sb = new StringBuilder();
        while (true) {
            if (!more() || src.charAt(pos) == '\n' || src.charAt(pos) == '\r') {
                error(start, pos, "unclosed string literal");
                return;
            }
            var c = src.charAt(pos);
            if (c == '"') {
                pos++;
                break;
            }
            if (c == '\\') {
                var v = readEscape(start, false);
                if (v < 0) return;
                appendCode(sb, v);
            } else {
                sb.append(c);
                pos++;
            }
        }
        add(Token.STRING, src.substring(start, pos), sb.toString(), start, pos);
    }

    private void lexTextBlock() {
        var start = pos;
        pos += 3;
        while (more() && (src.charAt(pos) == ' ' || src.charAt(pos) == '\t' || src.charAt(pos) == '\f')) pos++;
        if (!more() || src.charAt(pos) != '\n' && src.charAt(pos) != '\r') {
            error(start, pos, "illegal text block open delimiter sequence, missing line terminator");
            return;
        }
        if (src.charAt(pos) == '\r') pos++;
        if (more() && src.charAt(pos) == '\n') pos++;
        var contentStart = pos;
        var close = -1;
        var i = pos;
        while (i < src.length()) {
            var c = src.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == '"' && src.startsWith("\"\"\"", i)) {
                close = i;
                break;
            }
            i++;
        }
        if (close < 0) {
            error(start, start + 3, "unclosed text block");
            return;
        }
        var raw = src.substring(contentStart, close).replace("\r\n", "\n").replace('\r', '\n');
        pos = close + 3;
        var lines = new ArrayList<String>(List.of(raw.split("\n", -1)));
        var lastIsClosing = lines.get(lines.size() - 1).isBlank();
        var min = Integer.MAX_VALUE;
        for (var j = 0; j < lines.size(); j++) {
            var line = lines.get(j);
            var isLast = j == lines.size() - 1;
            if (line.isBlank() && !isLast) continue;
            var indent = 0;
            while (indent < line.length() && (line.charAt(indent) == ' ' || line.charAt(indent) == '\t')) indent++;
            if (isLast && !lastIsClosing && indent == line.length()) continue;
            min = Math.min(min, indent);
        }
        if (min == Integer.MAX_VALUE) min = 0;
        var sb = new StringBuilder();
        for (var j = 0; j < lines.size(); j++) {
            var line = lines.get(j);
            var isLast = j == lines.size() - 1;
            if (isLast && lastIsClosing) break;
            var stripped = line.isBlank() ? "" : line.substring(Math.min(min, line.length()));
            var e = stripped.length();
            while (e > 0 && (stripped.charAt(e - 1) == ' ' || stripped.charAt(e - 1) == '\t')) e--;
            sb.append(stripped, 0, e);
            if (!isLast) sb.append('\n');
        }
        var text = sb.toString();
        var out = new StringBuilder();
        {
            var j = 0;
            for (; j < text.length(); j++) {
                var c = text.charAt(j);
                if (c != '\\' || j + 1 >= text.length()) {
                    out.append(c);
                    continue;
                }
                var n = text.charAt(j + 1);
                j++;
                switch (n) {
                    case 'n' -> out.append('\n');
                    case 't' -> out.append('\t');
                    case 'r' -> out.append('\r');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 's' -> out.append(' ');
                    case '"' -> out.append('"');
                    case '\'' -> out.append('\'');
                    case '\\' -> out.append('\\');
                    case '\n' -> {
                    }
                    default -> {
                        if (n >= '0' && n <= '7') {
                            var v = n - '0';
                            var max = n <= '3' ? 2 : 1;
                            for (var k = 0; k < max && j + 1 < text.length() && text.charAt(j + 1) >= '0' && text.charAt(j + 1) <= '7'; k++) {
                                v = v * 8 + (text.charAt(j + 1) - '0');
                                j++;
                            }
                            out.append((char) v);
                        } else if (n == 'u' && j + 4 < text.length()) {
                            try {
                                appendCode(out, Integer.parseInt(text.substring(j + 1, j + 5), 16));
                                j += 4;
                            } catch (NumberFormatException ex) {
                                error(start, pos, "illegal escape character in string literal");
                                return;
                            }
                        } else {
                            error(start, pos, "illegal escape character in string literal");
                            return;
                        }
                    }
                }
            }
        }
        add(Token.STRING, src.substring(start, pos), out.toString(), start, pos);
    }

    private void lexChar() {
        var start = pos;
        pos++;
        if (!more() || src.charAt(pos) == '\'' || src.charAt(pos) == '\n') {
            if (more() && src.charAt(pos) == '\'') {
                pos++;
                error(start, pos, csharp ? "error CS1011: Empty character literal" : "empty character literal");
            } else {
                error(start, pos, csharp ? "error CS1010: Newline in constant" : "unclosed character literal");
            }
            return;
        }
        int value;
        if (src.charAt(pos) == '\\') {
            value = readEscape(start, true);
            if (value < 0) return;
        } else {
            value = src.charAt(pos++);
        }
        if (!more() || src.charAt(pos) != '\'') {
            error(start, pos, csharp ? "error CS1012: Too many characters in character literal" : "unclosed character literal");
            return;
        }
        pos++;
        add(Token.CHAR, src.substring(start, pos), (long) value, start, pos);
    }

    private void lexCsString() {
        var start = pos;
        var dollars = 0;
        var verbatim = false;
        while (more() && (src.charAt(pos) == '$' || src.charAt(pos) == '@')) {
            if (src.charAt(pos) == '$') dollars++;
            if (src.charAt(pos) == '@') verbatim = true;
            pos++;
        }
        if (!more() || src.charAt(pos) != '"') {
            error(start, pos, "error CS1056: Unexpected character '$'");
            return;
        }
        var quotes = 0;
        while (pos + quotes < src.length() && src.charAt(pos + quotes) == '"') quotes++;
        if (quotes >= 3) {
            lexCsRawString(start, dollars, quotes);
            return;
        }
        pos++;
        var interp = dollars > 0;
        var parts = new ArrayList<Token.InterpPart>();
        var sb = new StringBuilder();
        var segStart = pos;
        while (true) {
            if (!more() || !verbatim && (src.charAt(pos) == '\n' || src.charAt(pos) == '\r')) {
                error(start, pos, verbatim ? "error CS1039: Unterminated string literal" : "error CS1010: Newline in constant");
                return;
            }
            var c = src.charAt(pos);
            if (c == '"') {
                if (verbatim && peek(1) == '"') {
                    sb.append('"');
                    pos += 2;
                    continue;
                }
                pos++;
                break;
            }
            if (c == '\\' && !verbatim) {
                var v = readEscape(start, false);
                if (v < 0) return;
                appendCode(sb, v);
                continue;
            }
            if (interp && c == '{') {
                if (peek(1) == '{') {
                    sb.append('{');
                    pos += 2;
                    continue;
                }
                parts.add(new Token.InterpPart(sb.toString(), false, segStart, null, null));
                sb.setLength(0);
                if (!lexHole(parts, start, verbatim, 1)) return;
                segStart = pos;
                continue;
            }
            if (interp && c == '}') {
                if (peek(1) == '}') {
                    sb.append('}');
                    pos += 2;
                    continue;
                }
                error(pos, pos + 1, "error CS8086: A '}' character must be escaped (by doubling) in an interpolated string.");
                return;
            }
            sb.append(c);
            pos++;
        }
        if (!interp) {
            add(Token.STRING, src.substring(start, pos), sb.toString(), start, pos);
            return;
        }
        parts.add(new Token.InterpPart(sb.toString(), false, segStart, null, null));
        tokens.add(new Token(Token.INTERP, src.substring(start, pos), null, start, pos, lineOf(start), colOf(start), false, sawSpace, parts));
        sawSpace = false;
    }

    private boolean lexHole(List<Token.InterpPart> parts, int start, boolean verbatim, int braces) {
        pos += braces;
        var exprStart = pos;
        var depth = 0;
        var alignStart = -1;
        var formatStart = -1;
        var exprEnd = -1;
        var alignEnd = -1;
        while (true) {
            if (!more()) {
                error(start, pos, "error CS8076: Missing close delimiter '}' for interpolated expression started with '{'.");
                return false;
            }
            var c = src.charAt(pos);
            if (formatStart >= 0) {
                if (c == '}') break;
                if (c == '\n' && !verbatim) {
                    error(start, pos, "error CS1010: Newline in constant");
                    return false;
                }
                pos++;
                continue;
            }
            if (c == '"' || c == '\'') {
                var q = c;
                pos++;
                while (more() && src.charAt(pos) != q) {
                    if (src.charAt(pos) == '\\') pos++;
                    pos++;
                }
                pos++;
                continue;
            }
            if (c == '@' && peek(1) == '"') {
                pos += 2;
                while (more() && !(src.charAt(pos) == '"' && peek(1) != '"')) {
                    if (src.charAt(pos) == '"') pos++;
                    pos++;
                }
                pos++;
                continue;
            }
            if (c == '(' || c == '[' || c == '{') depth++;
            if (c == ')' || c == ']') depth--;
            if (c == '}') {
                if (depth == 0) break;
                depth--;
            }
            if (depth == 0 && c == ',' && alignStart < 0) {
                exprEnd = pos;
                alignStart = pos + 1;
            } else if (depth == 0 && c == ':' && !(pos + 1 < src.length() && src.charAt(pos + 1) == ':') && !isTernaryColon(exprStart, pos)) {
                if (exprEnd < 0) exprEnd = pos;
                if (alignStart >= 0) alignEnd = pos;
                formatStart = pos + 1;
            }
            pos++;
        }
        if (exprEnd < 0) exprEnd = pos;
        if (alignStart >= 0 && alignEnd < 0) alignEnd = formatStart >= 0 ? formatStart - 1 : pos;
        var expr = src.substring(exprStart, exprEnd);
        var alignment = alignStart >= 0 ? src.substring(alignStart, alignEnd).trim() : null;
        var format = formatStart >= 0 ? src.substring(formatStart, pos) : null;
        if (expr.isBlank()) {
            error(exprStart - 1, pos + 1, "error CS1733: Expected expression");
            return false;
        }
        parts.add(new Token.InterpPart(expr, true, exprStart, alignment, format));
        pos += braces;
        return true;
    }

    private boolean isTernaryColon(int exprStart, int at) {
        return false;
    }

    private void lexCsRawString(int start, int dollars, int quotes) {
        pos += quotes;
        var multiLine = false;
        var p = pos;
        while (p < src.length() && (src.charAt(p) == ' ' || src.charAt(p) == '\t')) p++;
        if (p < src.length() && (src.charAt(p) == '\n' || src.charAt(p) == '\r')) {
            multiLine = true;
        }
        var delim = "\"".repeat(quotes);
        var close = src.indexOf(delim, pos);
        if (close < 0) {
            error(start, pos, "error CS8997: Unterminated raw string literal.");
            return;
        }
        var contentStart = pos;
        pos = close + quotes;
        var content = src.substring(contentStart, close);
        var parts = new ArrayList<Token.InterpPart>();
        if (multiLine) {
            content = content.replace("\r\n", "\n");
            var lines = content.split("\n", -1);
            var last = lines[lines.length - 1];
            if (!last.isBlank()) {
                error(start, pos, "error CS9000: Raw string literal delimiter must be on its own line.");
                return;
            }
            var indent = last.length();
            var sb = new StringBuilder();
            for (var i = 1; i < lines.length - 1; i++) {
                var line = lines[i];
                if (i > 1) sb.append('\n');
                if (line.isBlank()) continue;
                sb.append(line.length() >= indent ? line.substring(indent) : line.stripLeading());
            }
            content = sb.toString();
        }
        if (dollars == 0) {
            add(Token.STRING, src.substring(start, pos), content, start, pos);
            return;
        }
        var sb = new StringBuilder();
        var i = 0;
        while (i < content.length()) {
            var c = content.charAt(i);
            if (c == '{') {
                var n = 0;
                while (i + n < content.length() && content.charAt(i + n) == '{') n++;
                if (n >= dollars) {
                    for (var k = 0; k < n - dollars; k++) sb.append('{');
                    parts.add(new Token.InterpPart(sb.toString(), false, contentStart, null, null));
                    sb.setLength(0);
                    var j = i + n;
                    var depth = 0;
                    var exprEnd = -1;
                    var formatStart = -1;
                    var alignStart = -1;
                    while (j < content.length()) {
                        var d = content.charAt(j);
                        if (d == '(' || d == '[') depth++;
                        if (d == ')' || d == ']') depth--;
                        if (d == '}' && depth == 0) break;
                        if (d == ',' && depth == 0 && alignStart < 0 && formatStart < 0) {
                            exprEnd = j;
                            alignStart = j + 1;
                        }
                        if (d == ':' && depth == 0 && formatStart < 0) {
                            if (exprEnd < 0) exprEnd = j;
                            formatStart = j + 1;
                        }
                        j++;
                    }
                    if (exprEnd < 0) exprEnd = j;
                    var alignment = alignStart >= 0 ? content.substring(alignStart, formatStart >= 0 ? formatStart - 1 : j).trim() : null;
                    var format = formatStart >= 0 ? content.substring(formatStart, j) : null;
                    parts.add(new Token.InterpPart(content.substring(i + n, exprEnd), true, contentStart, alignment, format));
                    i = j + dollars;
                    continue;
                }
                for (var k = 0; k < n; k++) sb.append('{');
                i += n;
                continue;
            }
            if (c == '}') {
                var n = 0;
                while (i + n < content.length() && content.charAt(i + n) == '}') n++;
                for (var k = 0; k < n; k++) sb.append('}');
                i += n;
                continue;
            }
            sb.append(c);
            i++;
        }
        parts.add(new Token.InterpPart(sb.toString(), false, contentStart, null, null));
        tokens.add(new Token(Token.INTERP, src.substring(start, pos), null, start, pos, lineOf(start), colOf(start), false, sawSpace, parts));
        sawSpace = false;
    }
}
