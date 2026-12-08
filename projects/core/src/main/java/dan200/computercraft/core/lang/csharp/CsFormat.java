// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

final class CsFormat {
    private CsFormat() {
    }

    static final String INFINITY = "â\u0088\u009e";

    static String doubleToString(double d) {
        if (Double.isNaN(d)) return "NaN";
        if (Double.isInfinite(d)) return d > 0 ? INFINITY : "-" + INFINITY;
        if (d == 0) return (1 / d < 0) ? "-0" : "0";
        return format(Double.toString(Math.abs(d)), d < 0, 17);
    }

    static String floatToString(float f) {
        if (Float.isNaN(f)) return "NaN";
        if (Float.isInfinite(f)) return f > 0 ? INFINITY : "-" + INFINITY;
        if (f == 0) return (1 / f < 0) ? "-0" : "0";
        return format(Float.toString(Math.abs(f)), f < 0, 9);
    }

    private static String format(String java, boolean negative, int precision) {
        var e = java.indexOf('E');
        var mant = e < 0 ? java : java.substring(0, e);
        var exp = e < 0 ? 0 : Integer.parseInt(java.substring(e + 1));
        var dot = mant.indexOf('.');
        var intPart = dot < 0 ? mant : mant.substring(0, dot);
        var frac = dot < 0 ? "" : mant.substring(dot + 1);
        var digits = intPart + frac;
        var scale = intPart.length() + exp;
        var lead = 0;
        while (lead < digits.length() - 1 && digits.charAt(lead) == '0') {
            lead++;
            scale--;
        }
        digits = digits.substring(lead);
        var end = digits.length();
        while (end > 1 && digits.charAt(end - 1) == '0') end--;
        digits = digits.substring(0, end);
        var nd = digits.length();
        var max = Math.max(nd, precision);
        var sb = new StringBuilder();
        if (negative) sb.append('-');
        if (scale > max || scale < -3) {
            sb.append(digits.charAt(0));
            if (nd > 1) sb.append('.').append(digits, 1, nd);
            var x = scale - 1;
            sb.append('E').append(x < 0 ? '-' : '+');
            var abs = Math.abs(x);
            if (abs < 10) sb.append('0');
            sb.append(abs);
            return sb.toString();
        }
        if (scale <= 0) {
            sb.append("0.");
            sb.append("0".repeat(-scale));
            sb.append(digits);
        } else if (scale >= nd) {
            sb.append(digits);
            sb.append("0".repeat(scale - nd));
        } else {
            sb.append(digits, 0, scale).append('.').append(digits, scale, nd);
        }
        return sb.toString();
    }
}
