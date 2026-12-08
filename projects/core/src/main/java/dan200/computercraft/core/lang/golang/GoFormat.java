// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

final class GoFormat {
    private GoFormat() {
    }

    private record Digits(String d, int dp) {
    }

    private static Digits digits(BigDecimal v) {
        var unscaled = v.unscaledValue().abs().toString();
        var stripped = unscaled.replaceAll("0+$", "");
        if (stripped.isEmpty()) return new Digits("", 0);
        var dp = unscaled.length() - v.scale();
        return new Digits(stripped, dp);
    }

    private static Digits shortestDigits(double d) {
        var exact = new BigDecimal(Math.abs(d));
        for (var p = 1; p <= 17; p++) {
            var r = exact.round(new MathContext(p, RoundingMode.HALF_EVEN));
            if (r.doubleValue() == Math.abs(d)) return digits(r);
        }
        return digits(exact.round(new MathContext(17, RoundingMode.HALF_EVEN)));
    }

    static String formatShortest(double d) {
        if (Double.isNaN(d)) return "NaN";
        if (Double.isInfinite(d)) return d > 0 ? "+Inf" : "-Inf";
        if (d == 0) return "0";
        var digs = shortestDigits(d);
        var prec = digs.d.length();
        var exp = digs.dp - 1;
        var neg = d < 0;
        if (exp < -4 || exp >= 6) return fmtE(neg, digs, prec - 1);
        return fmtF(neg, digs, Math.max(prec - digs.dp, 0));
    }

    static String formatG(double d, int prec) {
        if (Double.isNaN(d)) return "NaN";
        if (Double.isInfinite(d)) return d > 0 ? "+Inf" : "-Inf";
        if (prec == 0) prec = 1;
        var neg = d < 0 || (d == 0 && 1 / d < 0);
        Digits digs;
        if (d == 0) {
            digs = new Digits("", 0);
        } else {
            digs = digits(new BigDecimal(Math.abs(d)).round(new MathContext(prec, RoundingMode.HALF_EVEN)));
        }
        var nd = digs.d.length();
        var eprec = prec;
        if (eprec > nd && nd >= digs.dp) eprec = nd;
        var exp = digs.dp - 1;
        if (d == 0) exp = 0;
        if (exp < -4 || exp >= eprec) {
            if (prec > nd) prec = nd;
            return fmtE(neg, digs, Math.max(prec - 1, 0));
        }
        if (prec > digs.dp) prec = nd;
        return fmtF(neg, digs, Math.max(prec - digs.dp, 0));
    }

    private static char digit(Digits digs, int i) {
        return i >= 0 && i < digs.d.length() ? digs.d.charAt(i) : '0';
    }

    private static String fmtE(boolean neg, Digits digs, int prec) {
        var out = new StringBuilder();
        if (neg) out.append('-');
        out.append(digs.d.isEmpty() ? '0' : digs.d.charAt(0));
        if (prec > 0) {
            out.append('.');
            for (var i = 1; i <= prec; i++) out.append(digit(digs, i));
        }
        out.append('e');
        var exp = digs.d.isEmpty() ? 0 : digs.dp - 1;
        out.append(exp < 0 ? '-' : '+');
        exp = Math.abs(exp);
        if (exp < 10) out.append('0');
        out.append(exp);
        return out.toString();
    }

    private static String fmtF(boolean neg, Digits digs, int prec) {
        var out = new StringBuilder();
        if (neg) out.append('-');
        if (digs.dp > 0) {
            for (var i = 0; i < digs.dp; i++) out.append(digit(digs, i));
        } else {
            out.append('0');
        }
        if (prec > 0) {
            out.append('.');
            for (var i = 0; i < prec; i++) out.append(digit(digs, digs.dp + i));
        }
        return out.toString();
    }

    static String lua(double d) {
        if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
        return Double.toString(d);
    }
}
