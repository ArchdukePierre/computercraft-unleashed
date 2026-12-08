// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class FormatCheck {
    private FormatCheck() {
    }

    static final class Spec {
        String before = "";
        String flags = "";
        int width = -1;
        boolean star;
        int prec = -1;
        boolean starPrec;
        String length = "";
        char conv;
        boolean suppress;
        String set = "";
        boolean valid = true;
    }

    static List<Spec> parse(long[] units, boolean scan) {
        var out = new ArrayList<Spec>();
        var sb = new StringBuilder();
        var i = 0;
        var n = units.length;
        while (i < n) {
            var c = (char) (units[i] & 0xFF);
            if (c != '%') {
                sb.append(c);
                i++;
                continue;
            }
            var spec = new Spec();
            spec.before = sb.toString();
            sb.setLength(0);
            i++;
            if (i >= n) {
                spec.valid = false;
                spec.conv = 0;
                out.add(spec);
                return out;
            }
            if (scan && units[i] == '*') {
                spec.suppress = true;
                i++;
            }
            if (!scan) {
                var flags = new StringBuilder();
                while (i < n && "-+ #0'".indexOf((char) units[i]) >= 0) flags.append((char) units[i++]);
                spec.flags = flags.toString();
            }
            if (i < n && units[i] == '*' && !scan) {
                spec.star = true;
                i++;
            } else {
                var w = 0;
                var any = false;
                while (i < n && units[i] >= '0' && units[i] <= '9') {
                    w = Math.min(100000, w * 10 + (int) (units[i++] - '0'));
                    any = true;
                }
                if (any) spec.width = w;
            }
            if (!scan && i < n && units[i] == '.') {
                i++;
                if (i < n && units[i] == '*') {
                    spec.starPrec = true;
                    i++;
                } else {
                    var p = 0;
                    while (i < n && units[i] >= '0' && units[i] <= '9') p = Math.min(100000, p * 10 + (int) (units[i++] - '0'));
                    spec.prec = p;
                }
            }
            var len = new StringBuilder();
            while (i < n && "hljztLq".indexOf((char) units[i]) >= 0 && len.length() < 2) len.append((char) units[i++]);
            spec.length = len.toString();
            if (i >= n) {
                spec.valid = false;
                out.add(spec);
                return out;
            }
            spec.conv = (char) units[i++];
            if (scan && spec.conv == '[') {
                var set = new StringBuilder();
                if (i < n && units[i] == '^') set.append((char) units[i++]);
                if (i < n && units[i] == ']') set.append((char) units[i++]);
                while (i < n && units[i] != ']') set.append((char) units[i++]);
                if (i < n) i++;
                spec.set = set.toString();
            }
            var known = scan ? "diouxXaAeEfFgGsc[pn%" : "diouxXaAeEfFgGscpn%";
            if (known.indexOf(spec.conv) < 0) spec.valid = false;
            out.add(spec);
        }
        if (sb.length() > 0) {
            var tail = new Spec();
            tail.before = sb.toString();
            tail.conv = 0;
            out.add(tail);
        }
        return out;
    }

    static @Nullable String check(Spec sp, CType t, boolean scan) {
        if (t.isError() || !sp.valid || sp.conv == 0) return null;
        if (scan) {
            if (sp.conv == 'n' || sp.conv == '%') return null;
            if (!t.isPointer()) return expectedScan(sp);
            var e = t.elem().arith();
            switch (sp.conv) {
                case 'd', 'i', 'o', 'u', 'x', 'X' -> {
                    var want = intFor(sp.length, sp.conv == 'd' || sp.conv == 'i');
                    if (want == null) return null;
                    if (!e.isInteger() || e.size() != want.size()) return expectedScan(sp);
                    return null;
                }
                case 'f', 'e', 'g', 'E', 'G', 'a', 'F' -> {
                    var want = sp.length.equals("l") ? CType.DOUBLE : sp.length.equals("L") ? CType.LDOUBLE : CType.FLOAT;
                    if (e.k != want.k) return expectedScan(sp);
                    return null;
                }
                case 's', 'c', '[' -> {
                    if (sp.length.equals("l")) return null;
                    if (e.size() != 1) return "char *";
                    return null;
                }
                case 'p' -> {
                    return null;
                }
                default -> {
                    return null;
                }
            }
        }
        var a = t.arith();
        switch (sp.conv) {
            case 'd', 'i', 'o', 'u', 'x', 'X', 'c' -> {
                if (sp.conv == 'c' && sp.length.isEmpty()) {
                    if (!a.isInteger()) return "int";
                    return null;
                }
                var want = intFor(sp.length, sp.conv == 'd' || sp.conv == 'i');
                if (want == null) return null;
                if (!a.isInteger()) return want.str(false, false);
                if (a.size() != want.size()) return want.str(false, false);
                return null;
            }
            case 'f', 'F', 'e', 'E', 'g', 'G', 'a', 'A' -> {
                if (sp.length.equals("L")) {
                    if (a.k != CType.K.LDOUBLE) return "long double";
                    return null;
                }
                if (!a.isFloat() || a.k == CType.K.LDOUBLE) return "double";
                return null;
            }
            case 's' -> {
                if (sp.length.equals("l")) return null;
                if (!t.isPointer()) return "char *";
                var e = t.elem().arith();
                if (!(e.k == CType.K.CHAR || e.k == CType.K.SCHAR || e.k == CType.K.UCHAR || e.k == CType.K.VOID)) return "char *";
                return null;
            }
            case 'p' -> {
                if (!t.isPointer() && t.k != CType.K.NULLPTR) return "void *";
                return null;
            }
            case 'n' -> {
                if (!t.isPointer()) return "int *";
                return null;
            }
            default -> {
                return null;
            }
        }
    }

    private static String expectedScan(Spec sp) {
        switch (sp.conv) {
            case 'd', 'i' -> {
                var t = intFor(sp.length, true);
                return (t == null ? "int" : t.str(false, false)) + " *";
            }
            case 'o', 'u', 'x', 'X' -> {
                var t = intFor(sp.length, false);
                return (t == null ? "unsigned int" : t.str(false, false)) + " *";
            }
            case 'f', 'e', 'g', 'E', 'G', 'a', 'F' -> {
                return sp.length.equals("l") ? "double *" : sp.length.equals("L") ? "long double *" : "float *";
            }
            default -> {
                return "char *";
            }
        }
    }

    private static @Nullable CType intFor(String length, boolean signed) {
        return switch (length) {
            case "" -> signed ? CType.INT : CType.UINT;
            case "hh" -> signed ? CType.SCHAR : CType.UCHAR;
            case "h" -> signed ? CType.SHORT : CType.USHORT;
            case "l" -> signed ? CType.LONG : CType.ULONG;
            case "ll", "q" -> signed ? CType.LLONG : CType.ULLONG;
            case "j" -> signed ? CType.LONG : CType.ULONG;
            case "z" -> signed ? CType.LONG : CType.ULONG;
            case "t" -> signed ? CType.LONG : CType.ULONG;
            default -> null;
        };
    }
}
