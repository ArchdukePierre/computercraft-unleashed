// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

final class Utf8 {
    static final int RUNE_ERROR = 0xFFFD;

    private Utf8() {
    }

    static int decode(String s, int at, int length) {
        var size = size(s, at, length);
        if (size <= 0) return -1;
        var b0 = s.charAt(at) & 0xFF;
        if (size == 1) return b0;
        if (size == 2) return ((b0 & 0x1F) << 6) | (s.charAt(at + 1) & 0x3F);
        if (size == 3) return ((b0 & 0x0F) << 12) | ((s.charAt(at + 1) & 0x3F) << 6) | (s.charAt(at + 2) & 0x3F);
        return ((b0 & 0x07) << 18) | ((s.charAt(at + 1) & 0x3F) << 12) | ((s.charAt(at + 2) & 0x3F) << 6) | (s.charAt(at + 3) & 0x3F);
    }

    static int size(String s, int at, int length) {
        if (at >= length) return 0;
        var b0 = s.charAt(at) & 0xFF;
        if (b0 < 0x80) return 1;
        int n;
        int min;
        if (b0 >= 0xC2 && b0 <= 0xDF) {
            n = 2;
            min = 0x80;
        } else if (b0 >= 0xE0 && b0 <= 0xEF) {
            n = 3;
            min = 0x800;
        } else if (b0 >= 0xF0 && b0 <= 0xF4) {
            n = 4;
            min = 0x10000;
        } else {
            return 0;
        }
        if (at + n > length) return 0;
        var cp = b0 & (0xFF >> (n + 1));
        for (var i = 1; i < n; i++) {
            var b = s.charAt(at + i) & 0xFF;
            if ((b & 0xC0) != 0x80) return 0;
            cp = (cp << 6) | (b & 0x3F);
        }
        if (cp < min || cp > 0x10FFFF || (cp >= 0xD800 && cp < 0xE000)) return 0;
        return n;
    }

    static void encode(StringBuilder out, long cp) {
        if (cp < 0 || cp > 0x10FFFF || (cp >= 0xD800 && cp < 0xE000)) cp = RUNE_ERROR;
        var c = (int) cp;
        if (c < 0x80) {
            out.append((char) c);
        } else if (c < 0x800) {
            out.append((char) (0xC0 | (c >> 6))).append((char) (0x80 | (c & 0x3F)));
        } else if (c < 0x10000) {
            out.append((char) (0xE0 | (c >> 12))).append((char) (0x80 | ((c >> 6) & 0x3F))).append((char) (0x80 | (c & 0x3F)));
        } else {
            out.append((char) (0xF0 | (c >> 18))).append((char) (0x80 | ((c >> 12) & 0x3F)))
                .append((char) (0x80 | ((c >> 6) & 0x3F))).append((char) (0x80 | (c & 0x3F)));
        }
    }

    static int[] codePoints(String s) {
        var out = new int[s.length()];
        var n = 0;
        var i = 0;
        while (i < s.length()) {
            var size = size(s, i, s.length());
            if (size == 0) {
                out[n++] = RUNE_ERROR;
                i++;
            } else {
                out[n++] = decode(s, i, s.length());
                i += size;
            }
        }
        return java.util.Arrays.copyOf(out, n);
    }
}
