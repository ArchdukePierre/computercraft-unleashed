// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import java.util.Locale;

final class JavaFormat {
    private JavaFormat() {
    }

    static String doubleToString(double d) {
        if (Double.isNaN(d)) return "NaN";
        if (Double.isInfinite(d)) return d > 0 ? "Infinity" : "-Infinity";
        if (d == 0) return 1 / d < 0 ? "-0.0" : "0.0";
        var abs = Math.abs(d);
        String s = null;
        for (var p = 1; p <= 17; p++) {
            s = String.format(Locale.ROOT, "%." + (p - 1) + "e", abs);
            if (Double.parseDouble(s) == abs) {
                if (p == 1) s = String.format(Locale.ROOT, "%.1e", abs);
                break;
            }
        }
        return render(d < 0, s == null ? Double.toString(abs) : s);
    }

    static String floatToString(float f) {
        if (Float.isNaN(f)) return "NaN";
        if (Float.isInfinite(f)) return f > 0 ? "Infinity" : "-Infinity";
        if (f == 0) return 1 / f < 0 ? "-0.0" : "0.0";
        var abs = Math.abs(f);
        String s = null;
        for (var p = 1; p <= 9; p++) {
            s = String.format(Locale.ROOT, "%." + (p - 1) + "e", (double) abs);
            if (Float.parseFloat(s) == abs) {
                if (p == 1) s = String.format(Locale.ROOT, "%.1e", (double) abs);
                break;
            }
        }
        return render(f < 0, s == null ? Float.toString(abs) : s);
    }

    private static String render(boolean negative, String sci) {
        var e = sci.indexOf('e');
        var mant = sci.substring(0, e).replace(".", "");
        var exp = Integer.parseInt(sci.substring(e + 1));
        var end = mant.length();
        while (end > 1 && mant.charAt(end - 1) == '0') end--;
        mant = mant.substring(0, end);
        var sb = new StringBuilder();
        if (negative) sb.append('-');
        if (exp >= -3 && exp < 7) {
            if (exp >= 0) {
                if (mant.length() <= exp + 1) {
                    sb.append(mant).append("0".repeat(exp + 1 - mant.length())).append(".0");
                } else {
                    sb.append(mant, 0, exp + 1).append('.').append(mant.substring(exp + 1));
                }
            } else {
                sb.append("0.").append("0".repeat(-exp - 1)).append(mant);
            }
        } else {
            sb.append(mant.charAt(0)).append('.');
            sb.append(mant.length() > 1 ? mant.substring(1) : "0");
            sb.append('E').append(exp);
        }
        return sb.toString();
    }
}
