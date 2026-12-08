// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

final class Utf8 {
    private Utf8() {
    }

    static int sizeAt(String s, int i) {
        var c = s.charAt(i);
        if (c < 0x80) return 1;
        if (c >= 0xC2 && c <= 0xDF) return 2;
        if (c >= 0xE0 && c <= 0xEF) return 3;
        if (c >= 0xF0 && c <= 0xF4) return 4;
        return 1;
    }

    static int decodeAt(String s, int i) {
        var c = s.charAt(i);
        if (c < 0x80) return c;
        var size = sizeAt(s, i);
        if (size == 1 || i + size > s.length()) return -1;
        var cp = size == 2 ? c & 0x1F : size == 3 ? c & 0x0F : c & 0x07;
        for (var k = 1; k < size; k++) {
            var d = s.charAt(i + k);
            if ((d & 0xC0) != 0x80) return -1;
            cp = (cp << 6) | (d & 0x3F);
        }
        return cp;
    }

    static void encode(StringBuilder out, int cp) {
        if (cp < 0x80) {
            out.append((char) cp);
        } else if (cp < 0x800) {
            out.append((char) (0xC0 | (cp >> 6))).append((char) (0x80 | (cp & 0x3F)));
        } else if (cp < 0x10000) {
            out.append((char) (0xE0 | (cp >> 12))).append((char) (0x80 | ((cp >> 6) & 0x3F)))
                .append((char) (0x80 | (cp & 0x3F)));
        } else {
            out.append((char) (0xF0 | (cp >> 18))).append((char) (0x80 | ((cp >> 12) & 0x3F)))
                .append((char) (0x80 | ((cp >> 6) & 0x3F))).append((char) (0x80 | (cp & 0x3F)));
        }
    }
}
