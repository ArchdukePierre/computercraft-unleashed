// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import java.util.Set;

public final class Names {
    private Names() {
    }

    private static final Set<String> RESERVED = Set.of(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil",
        "not", "or", "repeat", "return", "then", "true", "until", "while", "self", "_ENV", "_G", "string", "math",
        "table", "os", "io", "term", "turtle", "fs", "peripheral", "rs", "redstone", "rednet", "colors", "colours",
        "keys", "textutils", "http", "gps", "settings", "parallel", "disk", "shell", "multishell", "window", "vector",
        "paintutils", "bit32", "bit", "coroutine", "debug", "utf8", "print", "write", "read", "printError", "sleep",
        "tostring", "tonumber", "type", "pairs", "ipairs", "error", "pcall", "xpcall", "assert", "setmetatable",
        "getmetatable", "rawequal", "rawget", "rawset", "rawlen", "select", "next", "require", "load", "unpack",
        "package", "arg", "this", "help", "commands", "pocket", "exception", "J", "C"
    );

    public static String lua(String name) {
        var sb = new StringBuilder(name.length() + 2);
        for (var i = 0; i < name.length(); i++) {
            var c = name.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_') {
                sb.append(c);
            } else if (c == '$') {
                sb.append("_S_");
            } else {
                sb.append("_x").append(Integer.toHexString(c)).append('_');
            }
        }
        var s = sb.toString();
        if (RESERVED.contains(s) || s.startsWith("__")) s = s + "_";
        return s;
    }

    public static String quote(String s) {
        var sb = new StringBuilder(s.length() + 2);
        sb.append('"');
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\0' -> sb.append("\\000");
                default -> {
                    if (c < 0x20 || c == 0x7f) {
                        sb.append('\\').append(String.format("%03d", (int) c));
                    } else if (c > 0xff) {
                        sb.append('?');
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    public static String number(double d) {
        if (Double.isNaN(d)) return "(0/0)";
        if (Double.isInfinite(d)) return d > 0 ? "(1/0)" : "(-1/0)";
        if (d == 0) return 1 / d < 0 ? "J.negz" : "0";
        if (d == Math.rint(d) && Math.abs(d) < 1e15) {
            var s = Long.toString((long) d);
            return d < 0 ? "(" + s + ")" : s;
        }
        var s = Double.toString(d);
        if (s.contains("E")) s = s.replace("E", "e");
        return d < 0 ? "(" + s + ")" : s;
    }
}
