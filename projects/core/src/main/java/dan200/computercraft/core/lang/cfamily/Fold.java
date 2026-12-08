// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

final class Fold {
    private Fold() {
    }

    static long normalize(long v, CType t) {
        var a = t.arith();
        if (a.k == CType.K.BOOL) return v != 0 ? 1 : 0;
        var bits = a.bits();
        if (bits >= 64) return v;
        var mask = (1L << bits) - 1;
        var u = v & mask;
        if (a.isSigned() && (u & (1L << (bits - 1))) != 0) u |= ~mask;
        return u;
    }

    static boolean isUnsigned64(CType t) {
        var a = t.arith();
        return a.isUnsigned() && a.bits() >= 64;
    }

    static double toDouble(long v, CType t) {
        if (isUnsigned64(t) && v < 0) return (double) (v >>> 1) * 2.0 + (v & 1);
        return v;
    }

    static long fromDouble(double d, CType t) {
        var a = t.arith();
        if (a.k == CType.K.BOOL) return d != 0 || Double.isNaN(d) ? 1 : 0;
        if (isUnsigned64(a)) {
            if (Double.isNaN(d)) return Long.MIN_VALUE;
            if (d >= 9.223372036854775808E18) {
                var r = d - 9.223372036854775808E18;
                if (r >= 9.223372036854775808E18) return Long.MIN_VALUE;
                return cvt64(r) ^ Long.MIN_VALUE;
            }
            return cvt64(d);
        }
        if (a.bits() >= 64) return cvt64(d);
        if (a.bits() == 32 && a.isUnsigned()) return normalize(cvt64(d), a);
        return normalize(cvt32(d), a);
    }

    private static long cvt64(double d) {
        if (Double.isNaN(d) || d >= 9.223372036854775808E18 || d < -9.223372036854775808E18) return Long.MIN_VALUE;
        return (long) d;
    }

    private static long cvt32(double d) {
        if (Double.isNaN(d) || d >= 2147483648.0 || d <= -2147483649.0) return Integer.MIN_VALUE;
        return (long) d;
    }

    static @Nullable Long binary(Ir.Op op, long x, long y, CType t) {
        var uns = t.arith().isUnsigned();
        long r;
        switch (op) {
            case ADD -> r = x + y;
            case SUB -> r = x - y;
            case MUL -> r = x * y;
            case DIV -> {
                if (y == 0) return null;
                if (uns && t.arith().bits() >= 64) {
                    r = Long.divideUnsigned(x, y);
                } else {
                    if (x == Long.MIN_VALUE && y == -1) return null;
                    if (!uns && t.arith().bits() == 32 && x == Integer.MIN_VALUE && y == -1) return null;
                    r = x / y;
                }
            }
            case MOD -> {
                if (y == 0) return null;
                if (uns && t.arith().bits() >= 64) {
                    r = Long.remainderUnsigned(x, y);
                } else {
                    if (y == -1) {
                        r = 0;
                    } else {
                        r = x % y;
                    }
                }
            }
            case AND -> r = x & y;
            case OR -> r = x | y;
            case XOR -> r = x ^ y;
            case SHL -> {
                var n = (int) (y & (t.arith().bits() >= 64 ? 63 : 31));
                r = x << n;
            }
            case SHR -> {
                var n = (int) (y & (t.arith().bits() >= 64 ? 63 : 31));
                if (uns) {
                    var bits = t.arith().bits();
                    var ux = bits >= 64 ? x : x & ((1L << bits) - 1);
                    r = ux >>> n;
                } else {
                    r = x >> n;
                }
            }
            default -> {
                return null;
            }
        }
        return normalize(r, t);
    }

    static int compare(long x, long y, CType t) {
        if (isUnsigned64(t)) return Long.compareUnsigned(x, y);
        return Long.compare(x, y);
    }

    static String text(long v, CType t) {
        if (isUnsigned64(t)) return Long.toUnsignedString(v);
        return Long.toString(v);
    }
}
