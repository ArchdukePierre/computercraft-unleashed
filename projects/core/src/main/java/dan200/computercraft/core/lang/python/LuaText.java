// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import java.util.Set;

final class LuaText {
    static final Set<String> KEYWORDS = Set.of(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil", "not",
        "or", "repeat", "return", "then", "true", "until", "while"
    );

    static final char MARK = marker(1);
    static final char MARK_END = marker(2);

    private LuaText() {
    }

    static String quote(String s) {
        var out = new StringBuilder(s.length() + 2);
        out.append('"');
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c >= 32 && c < 127) {
                        out.append(c);
                    } else {
                        var v = c & 0xFF;
                        out.append('\\');
                        if (v < 100) out.append('0');
                        if (v < 10) out.append('0');
                        out.append(v);
                    }
                }
            }
        }
        out.append('"');
        return out.toString();
    }

    static boolean isIdentifier(String s) {
        if (s.isEmpty() || KEYWORDS.contains(s)) return false;
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i);
            var ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || (i > 0 && c >= '0' && c <= '9');
            if (!ok) return false;
        }
        return true;
    }

    static String index(String table, String key) {
        return isIdentifier(key) ? table + "." + key : table + "[" + quote(key) + "]";
    }

    static String mark(int line) {
        return MARK + Integer.toString(line) + MARK_END;
    }

    static String resolveMarks(String text) {
        var out = new StringBuilder(text.length() + 1024);
        var line = 1;
        var n = text.length();
        var i = 0;
        while (i < n) {
            var c = text.charAt(i);
            if (c == MARK) {
                var end = text.indexOf(MARK_END, i);
                var target = Integer.parseInt(text.substring(i + 1, end));
                while (line < target) {
                    out.append('\n');
                    line++;
                }
                i = end + 1;
            } else {
                if (c == '\n') line++;
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    static String stripMarks(String text) {
        if (text.indexOf(MARK) < 0) return text;
        var out = new StringBuilder(text.length());
        var i = 0;
        while (i < text.length()) {
            var c = text.charAt(i);
            if (c == MARK) {
                i = text.indexOf(MARK_END, i) + 1;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    static String number(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return Long.toString((long) v);
        return Double.toString(v);
    }

    private static char marker(int code) {
        return (char) code;
    }
}
