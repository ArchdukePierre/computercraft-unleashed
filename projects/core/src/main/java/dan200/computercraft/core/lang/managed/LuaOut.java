// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import dan200.computercraft.core.lang.Languages;

public final class LuaOut {
    private static final char MARK = marker(1);
    private static final char END = marker(2);

    private final StringBuilder sb = new StringBuilder();
    private int line = 1;
    private boolean needSep;

    public static String at(int line) {
        return line <= 0 ? "" : MARK + Integer.toString(line) + END;
    }

    public int line() {
        return line;
    }

    public int length() {
        return sb.length();
    }

    public void write(String s) {
        Languages.checkCancelled();
        var n = s.length();
        var i = 0;
        while (i < n) {
            var c = s.charAt(i);
            if (c == MARK) {
                var j = s.indexOf(END, i);
                if (j < 0) break;
                var target = Integer.parseInt(s.substring(i + 1, j));
                if (target > line) {
                    while (line < target) {
                        sb.append('\n');
                        line++;
                    }
                }
                i = j + 1;
                continue;
            }
            if (c == '\n') line++;
            sb.append(c);
            i++;
        }
        needSep = true;
    }

    public void stmt(String s) {
        if (s.isEmpty()) return;
        if (needSep && sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n' && sb.charAt(sb.length() - 1) != ' ') sb.append(' ');
        write(s);
        if (!s.endsWith(";") && !s.endsWith(" end") && !s.endsWith("end")) {
            sb.append(';');
        }
    }

    public void insert(int index, String s) {
        sb.insert(index, s);
    }

    public static String strip(String s) {
        if (s.indexOf(MARK) < 0) return s;
        var sb = new StringBuilder(s.length());
        var i = 0;
        while (i < s.length()) {
            var c = s.charAt(i);
            if (c == MARK) {
                var j = s.indexOf(END, i);
                if (j < 0) break;
                i = j + 1;
                continue;
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    public static boolean hasMarker(String s) {
        return s.indexOf(MARK) >= 0;
    }

    @Override
    public String toString() {
        return sb.toString();
    }

    private static char marker(int code) {
        return (char) code;
    }
}
