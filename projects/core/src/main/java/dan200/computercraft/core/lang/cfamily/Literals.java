// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;

final class Literals {
    private Literals() {
    }

    static final class Int {
        final long value;
        final boolean unsigned;
        final int longs;
        final boolean decimal;
        final boolean sizeSuffix;
        final boolean tooLarge;

        Int(long value, boolean unsigned, int longs, boolean decimal, boolean sizeSuffix, boolean tooLarge) {
            this.value = value;
            this.unsigned = unsigned;
            this.longs = longs;
            this.decimal = decimal;
            this.sizeSuffix = sizeSuffix;
            this.tooLarge = tooLarge;
        }
    }

    static boolean looksFloat(String text) {
        var lower = text.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("0x")) return lower.contains("p") || lower.contains(".");
        return lower.contains(".") || lower.contains("e");
    }

    static @Nullable Int parseInteger(String text) {
        var s = text;
        var radix = 10;
        var start = 0;
        var lower = s.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("0x")) {
            radix = 16;
            start = 2;
        } else if (lower.startsWith("0b")) {
            radix = 2;
            start = 2;
        } else if (s.length() > 1 && s.charAt(0) == '0') {
            radix = 8;
            start = 1;
        }
        var end = start;
        while (end < s.length() && Character.digit(s.charAt(end), radix == 8 ? 10 : radix) >= 0) end++;
        if (end == start && radix != 8) return null;
        var digits = s.substring(start, end);
        if (radix == 8) {
            for (var i = 0; i < digits.length(); i++) {
                if (digits.charAt(i) > '7') return null;
            }
            if (digits.isEmpty()) digits = "0";
        }
        var suffix = lower.substring(end);
        var unsigned = false;
        var longs = 0;
        var size = false;
        switch (suffix) {
            case "" -> {
            }
            case "u" -> unsigned = true;
            case "l" -> longs = 1;
            case "ll" -> longs = 2;
            case "ul", "lu" -> {
                unsigned = true;
                longs = 1;
            }
            case "ull", "llu" -> {
                unsigned = true;
                longs = 2;
            }
            case "z" -> size = true;
            case "uz", "zu" -> {
                size = true;
                unsigned = true;
            }
            default -> {
                return null;
            }
        }
        var rawSuffix = s.substring(end);
        if (rawSuffix.contains("lL") || rawSuffix.contains("Ll")) return null;
        var big = new BigInteger(digits.isEmpty() ? "0" : digits, radix);
        var tooLarge = big.bitLength() > 64;
        return new Int(big.longValue(), unsigned, longs, radix == 10, size, tooLarge);
    }

    static final class Flt {
        final double value;
        final char suffix;

        Flt(double value, char suffix) {
            this.value = value;
            this.suffix = suffix;
        }
    }

    static @Nullable Flt parseFloat(String text) {
        var s = text;
        var suffix = (char) 0;
        var last = Character.toLowerCase(s.charAt(s.length() - 1));
        var hex = s.length() > 2 && s.charAt(0) == '0' && (s.charAt(1) == 'x' || s.charAt(1) == 'X');
        if (last == 'f' && !hex || last == 'l') {
            suffix = last;
            s = s.substring(0, s.length() - 1);
        } else if (hex && last == 'f' && s.toLowerCase(java.util.Locale.ROOT).contains("p")) {
            suffix = 'f';
            s = s.substring(0, s.length() - 1);
        }
        if (s.isEmpty()) return null;
        for (var i = 0; i < s.length(); i++) {
            var c = Character.toLowerCase(s.charAt(i));
            var ok = Character.isDigit(c) || c == '.' || c == 'e' || c == '+' || c == '-' || c == 'x' || c == 'p'
                || hex && c >= 'a' && c <= 'f';
            if (!ok) return null;
        }
        try {
            if (hex) {
                if (!s.toLowerCase(java.util.Locale.ROOT).contains("p")) return null;
                var d = Double.parseDouble(s);
                return new Flt(suffix == 'f' ? (float) d : d, suffix);
            }
            if (suffix == 'f') return new Flt(Float.parseFloat(s), 'f');
            return new Flt(Double.parseDouble(s), suffix);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static final class Chr {
        final long value;
        final char prefix;
        final boolean multi;

        Chr(long value, char prefix, boolean multi) {
            this.value = value;
            this.prefix = prefix;
            this.multi = multi;
        }
    }

    static @Nullable Chr parseChar(String text, boolean cpp) {
        var prefix = (char) 0;
        var i = 0;
        if (text.startsWith("u8")) {
            prefix = '8';
            i = 2;
        } else if (text.startsWith("L") || text.startsWith("u") || text.startsWith("U")) {
            prefix = text.charAt(0);
            i = 1;
        }
        if (i >= text.length() || text.charAt(i) != '\'') return null;
        var body = text.substring(i + 1, text.length() - 1);
        if (body.isEmpty()) return null;
        var units = new java.util.ArrayList<Long>();
        var p = new int[]{ 0 };
        while (p[0] < body.length()) {
            var v = escape(body, p, prefix == 0 || prefix == '8');
            if (v == null) return null;
            if ((prefix == 0 || prefix == '8') && v > 0xFF) {
                for (var b : utf8(v)) units.add((long) (b & 0xFF));
            } else {
                units.add(v);
            }
        }
        if (prefix == 0) {
            if (units.size() == 1) {
                var v = units.get(0);
                return new Chr(cpp ? (byte) (long) v : (byte) (long) v, prefix, false);
            }
            long v = 0;
            for (var u : units) v = (v << 8) | (u & 0xFF);
            return new Chr((int) v, prefix, true);
        }
        long v = units.get(units.size() - 1);
        if (prefix == 'u') v &= 0xFFFF;
        if (prefix == '8') v &= 0xFF;
        if (prefix == 'L' || prefix == 'U') v = Fold.normalize(v, CType.INT);
        return new Chr(v, prefix, units.size() > 1);
    }

    static final class Str {
        final long[] units;
        final char prefix;

        Str(long[] units, char prefix) {
            this.units = units;
            this.prefix = prefix;
        }
    }

    static char stringPrefix(String text) {
        if (text.startsWith("u8")) return '8';
        var c = text.charAt(0);
        if (c == 'L' || c == 'u' || c == 'U') return c;
        return 0;
    }

    static @Nullable Str parseString(String text) {
        var prefix = stringPrefix(text);
        var i = prefix == '8' ? 2 : prefix != 0 ? 1 : 0;
        var raw = i < text.length() && text.charAt(i) == 'R';
        if (raw) {
            var open = text.indexOf('(', i);
            var close = text.lastIndexOf(')');
            if (open < 0 || close < open) return null;
            var body = text.substring(open + 1, close);
            return new Str(encode(rawUnits(body), prefix), prefix);
        }
        if (i >= text.length() || text.charAt(i) != '"') return null;
        var body = text.substring(i + 1, text.length() - 1);
        var units = new java.util.ArrayList<Long>();
        var narrow = prefix == 0 || prefix == '8';
        var p = new int[]{ 0 };
        while (p[0] < body.length()) {
            var start = p[0];
            var c = body.charAt(start);
            if (c != '\\' && !narrow && c >= 0x80) {
                var cp = decodeUtf8(body, p);
                units.add((long) cp);
                continue;
            }
            var isUcn = c == '\\' && start + 1 < body.length() && (body.charAt(start + 1) == 'u' || body.charAt(start + 1) == 'U');
            var v = escape(body, p, narrow);
            if (v == null) return null;
            if (narrow && isUcn) {
                for (var b : utf8(v)) units.add((long) (b & 0xFF));
            } else {
                units.add(v);
            }
        }
        var arr = new long[units.size()];
        for (var k = 0; k < arr.length; k++) arr[k] = units.get(k);
        return new Str(prefix == 'u' || prefix == 'U' || prefix == 'L' ? toUnits(arr, prefix) : arr, prefix);
    }

    private static long[] rawUnits(String body) {
        var arr = new long[body.length()];
        for (var i = 0; i < arr.length; i++) arr[i] = body.charAt(i);
        return arr;
    }

    private static long[] encode(long[] bytes, char prefix) {
        if (prefix == 0 || prefix == '8') return bytes;
        var s = new StringBuilder();
        for (var b : bytes) s.append((char) b);
        var cps = new java.util.ArrayList<Long>();
        var p = new int[]{ 0 };
        while (p[0] < s.length()) cps.add((long) decodeUtf8(s.toString(), p));
        var arr = new long[cps.size()];
        for (var i = 0; i < arr.length; i++) arr[i] = cps.get(i);
        return toUnits(arr, prefix);
    }

    private static long[] toUnits(long[] cps, char prefix) {
        if (prefix != 'u') return cps;
        var out = new java.util.ArrayList<Long>();
        for (var cp : cps) {
            if (cp >= 0x10000 && cp <= 0x10FFFF) {
                var v = cp - 0x10000;
                out.add(0xD800 + (v >> 10));
                out.add(0xDC00 + (v & 0x3FF));
            } else {
                out.add(cp & 0xFFFF);
            }
        }
        var arr = new long[out.size()];
        for (var i = 0; i < arr.length; i++) arr[i] = out.get(i);
        return arr;
    }

    private static int decodeUtf8(String s, int[] p) {
        int c = s.charAt(p[0]) & 0xFF;
        int need;
        int cp;
        if (c < 0x80) {
            p[0]++;
            return c;
        } else if ((c & 0xE0) == 0xC0) {
            need = 1;
            cp = c & 0x1F;
        } else if ((c & 0xF0) == 0xE0) {
            need = 2;
            cp = c & 0x0F;
        } else if ((c & 0xF8) == 0xF0) {
            need = 3;
            cp = c & 0x07;
        } else {
            p[0]++;
            return c;
        }
        var q = p[0] + 1;
        for (var k = 0; k < need; k++, q++) {
            if (q >= s.length()) {
                p[0]++;
                return c;
            }
            int d = s.charAt(q) & 0xFF;
            if ((d & 0xC0) != 0x80) {
                p[0]++;
                return c;
            }
            cp = (cp << 6) | (d & 0x3F);
        }
        p[0] = q;
        return cp;
    }

    static byte[] utf8(long cp) {
        var out = new ByteArrayOutputStream();
        var c = (int) cp;
        if (c < 0x80) {
            out.write(c);
        } else if (c < 0x800) {
            out.write(0xC0 | (c >> 6));
            out.write(0x80 | (c & 0x3F));
        } else if (c < 0x10000) {
            out.write(0xE0 | (c >> 12));
            out.write(0x80 | ((c >> 6) & 0x3F));
            out.write(0x80 | (c & 0x3F));
        } else {
            out.write(0xF0 | (c >> 18));
            out.write(0x80 | ((c >> 12) & 0x3F));
            out.write(0x80 | ((c >> 6) & 0x3F));
            out.write(0x80 | (c & 0x3F));
        }
        return out.toByteArray();
    }

    private static @Nullable Long escape(String s, int[] p, boolean narrow) {
        var c = s.charAt(p[0]++);
        if (c != '\\') return (long) (c & 0xFF);
        if (p[0] >= s.length()) return null;
        var e = s.charAt(p[0]++);
        switch (e) {
            case 'n':
                return 10L;
            case 't':
                return 9L;
            case 'r':
                return 13L;
            case '0', '1', '2', '3', '4', '5', '6', '7': {
                long v = e - '0';
                var n = 1;
                while (n < 3 && p[0] < s.length() && s.charAt(p[0]) >= '0' && s.charAt(p[0]) <= '7') {
                    v = v * 8 + (s.charAt(p[0]++) - '0');
                    n++;
                }
                return narrow ? v & 0xFF : v;
            }
            case 'x': {
                long v = 0;
                var n = 0;
                while (p[0] < s.length() && Character.digit(s.charAt(p[0]), 16) >= 0) {
                    v = v * 16 + Character.digit(s.charAt(p[0]++), 16);
                    n++;
                    if (v > 0xFFFFFFFFL) v &= 0xFFFFFFFFL;
                }
                if (n == 0) return null;
                if (narrow && v > 0xFF) {
                    return v & 0xFF;
                }
                return v;
            }
            case 'u', 'U': {
                var n = e == 'u' ? 4 : 8;
                long v = 0;
                for (var k = 0; k < n; k++) {
                    if (p[0] >= s.length() || Character.digit(s.charAt(p[0]), 16) < 0) return null;
                    v = v * 16 + Character.digit(s.charAt(p[0]++), 16);
                }
                return v;
            }
            case 'a':
                return 7L;
            case 'b':
                return 8L;
            case 'f':
                return 12L;
            case 'v':
                return 11L;
            case 'e', 'E':
                return 27L;
            case '\\', '\'', '"', '?':
                return (long) e;
            default:
                return (long) (e & 0xFF);
        }
    }
}
