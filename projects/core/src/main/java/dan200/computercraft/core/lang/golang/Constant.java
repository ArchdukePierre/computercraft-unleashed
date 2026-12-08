// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Locale;

final class Constant {
    enum Kind { UNKNOWN, BOOL, STRING, INT, FLOAT, COMPLEX }

    private static final int MAX_BITS = 8192;
    private static final MathContext ROUND = new MathContext(320, RoundingMode.HALF_EVEN);

    static final Constant UNKNOWN = new Constant(Kind.UNKNOWN, false, "", BigInteger.ZERO, BigInteger.ONE, BigInteger.ZERO, BigInteger.ONE);
    static final Constant TRUE = ofBool(true);
    static final Constant FALSE = ofBool(false);

    final Kind kind;
    final boolean bool;
    final String str;
    final BigInteger num;
    final BigInteger den;
    final BigInteger imNum;
    final BigInteger imDen;

    private Constant(Kind kind, boolean bool, String str, BigInteger num, BigInteger den, BigInteger imNum, BigInteger imDen) {
        this.kind = kind;
        this.bool = bool;
        this.str = str;
        this.num = num;
        this.den = den;
        this.imNum = imNum;
        this.imDen = imDen;
    }

    static Constant ofBool(boolean b) {
        return new Constant(Kind.BOOL, b, "", BigInteger.ZERO, BigInteger.ONE, BigInteger.ZERO, BigInteger.ONE);
    }

    static Constant ofString(String s) {
        return new Constant(Kind.STRING, false, s, BigInteger.ZERO, BigInteger.ONE, BigInteger.ZERO, BigInteger.ONE);
    }

    static Constant ofInt(BigInteger i) {
        if (i.bitLength() > MAX_BITS) return UNKNOWN;
        return new Constant(Kind.INT, false, "", i, BigInteger.ONE, BigInteger.ZERO, BigInteger.ONE);
    }

    static Constant ofInt(long i) {
        return ofInt(BigInteger.valueOf(i));
    }

    static Constant ofFloat(BigInteger num, BigInteger den) {
        if (den.signum() == 0) return UNKNOWN;
        if (den.signum() < 0) {
            num = num.negate();
            den = den.negate();
        }
        var g = num.gcd(den);
        if (!g.equals(BigInteger.ONE) && g.signum() != 0) {
            num = num.divide(g);
            den = den.divide(g);
        }
        if (num.bitLength() > MAX_BITS || den.bitLength() > MAX_BITS) {
            var d = new BigDecimal(num).divide(new BigDecimal(den), ROUND);
            if (d.precision() - d.scale() > 3000) return UNKNOWN;
            return fromDecimal(d);
        }
        return new Constant(Kind.FLOAT, false, "", num, den, BigInteger.ZERO, BigInteger.ONE);
    }

    static Constant ofComplex(Constant re, Constant im) {
        var r = re.toFloat();
        var i = im.toFloat();
        if (r.kind == Kind.UNKNOWN || i.kind == Kind.UNKNOWN) return UNKNOWN;
        return new Constant(Kind.COMPLEX, false, "", r.num, r.den, i.num, i.den);
    }

    static Constant fromDecimal(BigDecimal d) {
        var unscaled = d.unscaledValue();
        var scale = d.scale();
        if (scale > 4000 || scale < -4000) return UNKNOWN;
        if (scale >= 0) return ofFloat(unscaled, BigInteger.TEN.pow(scale));
        return ofFloat(unscaled.multiply(BigInteger.TEN.pow(-scale)), BigInteger.ONE);
    }

    static Constant ofDouble(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return UNKNOWN;
        return fromDecimal(new BigDecimal(d));
    }

    boolean isUnknown() {
        return kind == Kind.UNKNOWN;
    }

    boolean isNumeric() {
        return kind == Kind.INT || kind == Kind.FLOAT || kind == Kind.COMPLEX;
    }

    Constant toFloat() {
        return switch (kind) {
            case INT -> new Constant(Kind.FLOAT, false, "", num, BigInteger.ONE, BigInteger.ZERO, BigInteger.ONE);
            case FLOAT -> this;
            case COMPLEX -> imNum.signum() == 0 ? new Constant(Kind.FLOAT, false, "", num, den, BigInteger.ZERO, BigInteger.ONE) : UNKNOWN;
            default -> UNKNOWN;
        };
    }

    Constant toComplex() {
        return switch (kind) {
            case INT, FLOAT -> new Constant(Kind.COMPLEX, false, "", num, den, BigInteger.ZERO, BigInteger.ONE);
            case COMPLEX -> this;
            default -> UNKNOWN;
        };
    }

    Constant toInt() {
        return switch (kind) {
            case INT -> this;
            case FLOAT -> den.equals(BigInteger.ONE) ? ofInt(num) : UNKNOWN;
            case COMPLEX -> imNum.signum() == 0 && den.equals(BigInteger.ONE) ? ofInt(num) : UNKNOWN;
            default -> UNKNOWN;
        };
    }

    boolean isIntegral() {
        return switch (kind) {
            case INT -> true;
            case FLOAT -> den.equals(BigInteger.ONE);
            case COMPLEX -> imNum.signum() == 0 && den.equals(BigInteger.ONE);
            default -> false;
        };
    }

    double toDouble() {
        if (kind == Kind.INT) return new BigDecimal(num).doubleValue();
        if (kind == Kind.FLOAT || kind == Kind.COMPLEX) {
            if (den.equals(BigInteger.ONE)) return new BigDecimal(num).doubleValue();
            return new BigDecimal(num).divide(new BigDecimal(den), ROUND).doubleValue();
        }
        return 0;
    }

    double imagDouble() {
        if (kind != Kind.COMPLEX) return 0;
        if (imDen.equals(BigInteger.ONE)) return new BigDecimal(imNum).doubleValue();
        return new BigDecimal(imNum).divide(new BigDecimal(imDen), ROUND).doubleValue();
    }

    Constant real() {
        return switch (kind) {
            case INT, FLOAT -> this;
            case COMPLEX -> ofFloat(num, den);
            default -> UNKNOWN;
        };
    }

    Constant imag() {
        return switch (kind) {
            case INT -> ofInt(0);
            case FLOAT -> ofFloat(BigInteger.ZERO, BigInteger.ONE);
            case COMPLEX -> ofFloat(imNum, imDen);
            default -> UNKNOWN;
        };
    }

    int sign() {
        if (kind == Kind.INT || kind == Kind.FLOAT) return num.signum();
        if (kind == Kind.COMPLEX) return num.signum() | imNum.signum();
        return 0;
    }

    Constant roundFloat(int bits) {
        var f = toFloat();
        if (f.kind == Kind.UNKNOWN) return f;
        var d = f.toDouble();
        if (Double.isInfinite(d)) return UNKNOWN;
        if (bits == 32) {
            var exact = new BigDecimal(f.num).divide(new BigDecimal(f.den), ROUND);
            var fl = exact.floatValue();
            if (Float.isInfinite(fl)) return UNKNOWN;
            return ofDouble(fl);
        }
        return ofDouble(d);
    }

    private static BigInteger[] add(BigInteger an, BigInteger ad, BigInteger bn, BigInteger bd) {
        return new BigInteger[]{ an.multiply(bd).add(bn.multiply(ad)), ad.multiply(bd) };
    }

    static Constant binary(Ast.Op op, Constant x, Constant y, boolean intDiv) {
        if (x.kind == Kind.UNKNOWN || y.kind == Kind.UNKNOWN) return UNKNOWN;
        if (op.isComparison()) return ofBool(compare(op, x, y));
        switch (x.kind) {
            case BOOL -> {
                if (op == Ast.Op.ANDAND) return ofBool(x.bool && y.bool);
                if (op == Ast.Op.OROR) return ofBool(x.bool || y.bool);
                return UNKNOWN;
            }
            case STRING -> {
                if (op == Ast.Op.ADD) return ofString(x.str + y.str);
                return UNKNOWN;
            }
            case INT -> {
                if (y.kind == Kind.INT) {
                    return switch (op) {
                        case ADD -> ofInt(x.num.add(y.num));
                        case SUB -> ofInt(x.num.subtract(y.num));
                        case MUL -> ofInt(x.num.multiply(y.num));
                        case DIV -> y.num.signum() == 0 ? UNKNOWN : intDiv ? ofInt(x.num.divide(y.num)) : ofFloat(x.num, y.num);
                        case REM -> y.num.signum() == 0 ? UNKNOWN : ofInt(x.num.remainder(y.num));
                        case AND -> ofInt(x.num.and(y.num));
                        case OR -> ofInt(x.num.or(y.num));
                        case XOR -> ofInt(x.num.xor(y.num));
                        case ANDNOT -> ofInt(x.num.andNot(y.num));
                        default -> UNKNOWN;
                    };
                }
            }
            default -> {
            }
        }
        if (x.kind == Kind.COMPLEX || y.kind == Kind.COMPLEX) {
            var a = x.toComplex();
            var b = y.toComplex();
            switch (op) {
                case ADD -> {
                    var re = add(a.num, a.den, b.num, b.den);
                    var im = add(a.imNum, a.imDen, b.imNum, b.imDen);
                    return ofComplex(ofFloat(re[0], re[1]), ofFloat(im[0], im[1]));
                }
                case SUB -> {
                    var re = add(a.num, a.den, b.num.negate(), b.den);
                    var im = add(a.imNum, a.imDen, b.imNum.negate(), b.imDen);
                    return ofComplex(ofFloat(re[0], re[1]), ofFloat(im[0], im[1]));
                }
                case MUL -> {
                    var ac = ofFloat(a.num.multiply(b.num), a.den.multiply(b.den));
                    var bd = ofFloat(a.imNum.multiply(b.imNum), a.imDen.multiply(b.imDen));
                    var ad = ofFloat(a.num.multiply(b.imNum), a.den.multiply(b.imDen));
                    var bc = ofFloat(a.imNum.multiply(b.num), a.imDen.multiply(b.den));
                    return ofComplex(binary(Ast.Op.SUB, ac, bd, false), binary(Ast.Op.ADD, ad, bc, false));
                }
                case DIV -> {
                    var c = ofFloat(b.num, b.den);
                    var d = ofFloat(b.imNum, b.imDen);
                    var denom = binary(Ast.Op.ADD, binary(Ast.Op.MUL, c, c, false), binary(Ast.Op.MUL, d, d, false), false);
                    if (denom.sign() == 0) return UNKNOWN;
                    var ar = ofFloat(a.num, a.den);
                    var ai = ofFloat(a.imNum, a.imDen);
                    var re = binary(Ast.Op.ADD, binary(Ast.Op.MUL, ar, c, false), binary(Ast.Op.MUL, ai, d, false), false);
                    var im = binary(Ast.Op.SUB, binary(Ast.Op.MUL, ai, c, false), binary(Ast.Op.MUL, ar, d, false), false);
                    return ofComplex(binary(Ast.Op.DIV, re, denom, false), binary(Ast.Op.DIV, im, denom, false));
                }
                default -> {
                    return UNKNOWN;
                }
            }
        }
        var a = x.toFloat();
        var b = y.toFloat();
        if (a.kind == Kind.UNKNOWN || b.kind == Kind.UNKNOWN) return UNKNOWN;
        switch (op) {
            case ADD -> {
                var r = add(a.num, a.den, b.num, b.den);
                return ofFloat(r[0], r[1]);
            }
            case SUB -> {
                var r = add(a.num, a.den, b.num.negate(), b.den);
                return ofFloat(r[0], r[1]);
            }
            case MUL -> {
                return ofFloat(a.num.multiply(b.num), a.den.multiply(b.den));
            }
            case DIV -> {
                if (b.num.signum() == 0) return UNKNOWN;
                return ofFloat(a.num.multiply(b.den), a.den.multiply(b.num));
            }
            default -> {
                return UNKNOWN;
            }
        }
    }

    static boolean compare(Ast.Op op, Constant x, Constant y) {
        int c;
        switch (x.kind) {
            case BOOL -> {
                if (op == Ast.Op.EQL) return x.bool == y.bool;
                if (op == Ast.Op.NEQ) return x.bool != y.bool;
                return false;
            }
            case STRING -> c = Integer.signum(compareBytes(x.str, y.str));
            default -> {
                if (x.kind == Kind.COMPLEX || y.kind == Kind.COMPLEX) {
                    var a = x.toComplex();
                    var b = y.toComplex();
                    var eq = a.num.multiply(b.den).equals(b.num.multiply(a.den)) && a.imNum.multiply(b.imDen).equals(b.imNum.multiply(a.imDen));
                    if (op == Ast.Op.EQL) return eq;
                    if (op == Ast.Op.NEQ) return !eq;
                    return false;
                }
                var a = x.toFloat();
                var b = y.toFloat();
                c = a.num.multiply(b.den).compareTo(b.num.multiply(a.den));
            }
        }
        return switch (op) {
            case EQL -> c == 0;
            case NEQ -> c != 0;
            case LSS -> c < 0;
            case LEQ -> c <= 0;
            case GTR -> c > 0;
            case GEQ -> c >= 0;
            default -> false;
        };
    }

    static int compareBytes(String a, String b) {
        var n = Math.min(a.length(), b.length());
        for (var i = 0; i < n; i++) {
            var d = (a.charAt(i) & 0xFF) - (b.charAt(i) & 0xFF);
            if (d != 0) return d;
        }
        return a.length() - b.length();
    }

    static Constant unary(Ast.Op op, Constant x, int unsignedBits) {
        return switch (op) {
            case ADD -> x.isNumeric() ? x : UNKNOWN;
            case SUB -> switch (x.kind) {
                case INT -> ofInt(x.num.negate());
                case FLOAT -> ofFloat(x.num.negate(), x.den);
                case COMPLEX -> new Constant(Kind.COMPLEX, false, "", x.num.negate(), x.den, x.imNum.negate(), x.imDen);
                default -> UNKNOWN;
            };
            case XOR -> {
                if (x.kind != Kind.INT) yield UNKNOWN;
                if (unsignedBits > 0) {
                    var mask = BigInteger.ONE.shiftLeft(unsignedBits).subtract(BigInteger.ONE);
                    yield ofInt(x.num.xor(mask));
                }
                yield ofInt(x.num.not());
            }
            case NOT -> x.kind == Kind.BOOL ? ofBool(!x.bool) : UNKNOWN;
            default -> UNKNOWN;
        };
    }

    static Constant shift(Ast.Op op, Constant x, long s) {
        if (x.kind != Kind.INT) return UNKNOWN;
        if (op == Ast.Op.SHL) {
            if (s > MAX_BITS) return UNKNOWN;
            return ofInt(x.num.shiftLeft((int) s));
        }
        if (s > MAX_BITS) return ofInt(x.num.signum() < 0 ? -1 : 0);
        return ofInt(x.num.shiftRight((int) s));
    }

    static Constant fromLiteral(Ast.BasicLit lit) {
        try {
            return switch (lit.kind) {
                case INT -> parseInt(lit.value);
                case FLOAT -> parseFloat(lit.value);
                case IMAG -> {
                    var body = lit.value.substring(0, lit.value.length() - 1);
                    var v = body.matches("0[0-7_]*") || !body.contains(".") && !body.toLowerCase(Locale.ROOT).contains("e")
                        && !body.toLowerCase(Locale.ROOT).startsWith("0x") ? parseImagInt(body) : parseFloat(body);
                    if (v.kind == Kind.UNKNOWN) yield v;
                    var f = v.toFloat();
                    yield new Constant(Kind.COMPLEX, false, "", BigInteger.ZERO, BigInteger.ONE, f.num, f.den);
                }
                case RUNE -> {
                    var s = unquote(lit.value);
                    if (s == null) yield UNKNOWN;
                    var cps = Utf8.codePoints(s);
                    if (lit.value.startsWith("'\\x") || (lit.value.length() > 2 && lit.value.charAt(1) == '\\' && Lexer.isDecimal(lit.value.charAt(2)))) {
                        yield ofInt(s.charAt(0) & 0xFF);
                    }
                    yield ofInt(cps.length == 0 ? 0 : cps[0]);
                }
                case STRING -> {
                    var s = unquote(lit.value);
                    yield s == null ? UNKNOWN : ofString(s);
                }
            };
        } catch (RuntimeException e) {
            return UNKNOWN;
        }
    }

    private static Constant parseImagInt(String body) {
        var digits = body.replace("_", "");
        return ofInt(new BigInteger(digits.isEmpty() ? "0" : digits, 10));
    }

    private static Constant parseInt(String text) {
        var s = text.replace("_", "");
        var radix = 10;
        if (s.length() > 1 && s.charAt(0) == '0') {
            var c = Character.toLowerCase(s.charAt(1));
            if (c == 'x') {
                radix = 16;
                s = s.substring(2);
            } else if (c == 'o') {
                radix = 8;
                s = s.substring(2);
            } else if (c == 'b') {
                radix = 2;
                s = s.substring(2);
            } else {
                radix = 8;
                s = s.substring(1);
            }
        }
        if (s.isEmpty()) return UNKNOWN;
        return ofInt(new BigInteger(s, radix));
    }

    private static Constant parseFloat(String text) {
        var s = text.replace("_", "").toLowerCase(Locale.ROOT);
        if (s.startsWith("0x")) {
            var p = s.indexOf('p');
            var mant = s.substring(2, p < 0 ? s.length() : p);
            var exp = p < 0 ? 0 : Long.parseLong(s.substring(p + 1).replace("+", ""));
            var dot = mant.indexOf('.');
            var fracDigits = 0;
            if (dot >= 0) {
                fracDigits = mant.length() - dot - 1;
                mant = mant.substring(0, dot) + mant.substring(dot + 1);
            }
            if (mant.isEmpty()) mant = "0";
            var m = new BigInteger(mant, 16);
            var e2 = exp - 4L * fracDigits;
            if (Math.abs(e2) > MAX_BITS) return UNKNOWN;
            if (e2 >= 0) return ofFloat(m.shiftLeft((int) e2), BigInteger.ONE);
            return ofFloat(m, BigInteger.ONE.shiftLeft((int) -e2));
        }
        var e = s.indexOf('e');
        if (e >= 0) {
            var exp = Long.parseLong(s.substring(e + 1).replace("+", ""));
            if (Math.abs(exp) > 4000) return UNKNOWN;
        }
        return fromDecimal(new BigDecimal(s));
    }

    static @Nullable String unquote(String lit) {
        if (lit.length() < 2) return null;
        var q = lit.charAt(0);
        if (q == '`') {
            return lit.substring(1, lit.length() - 1).replace("\r", "");
        }
        var out = new StringBuilder();
        var end = lit.length() - 1;
        var i = 1;
        while (i < end) {
            var c = lit.charAt(i);
            if (c != '\\') {
                out.append(c);
                i++;
                continue;
            }
            i++;
            if (i >= end) return null;
            c = lit.charAt(i);
            switch (c) {
                case 'a' -> out.append((char) 7);
                case 'b' -> out.append((char) 8);
                case 'f' -> out.append((char) 12);
                case 'n' -> out.append('\n');
                case 'r' -> out.append('\r');
                case 't' -> out.append('\t');
                case 'v' -> out.append((char) 11);
                case '\\' -> out.append('\\');
                case '\'' -> out.append('\'');
                case '"' -> out.append('"');
                case 'x' -> {
                    out.append((char) Integer.parseInt(lit.substring(i + 1, i + 3), 16));
                    i += 2;
                }
                case 'u' -> {
                    Utf8.encode(out, Integer.parseInt(lit.substring(i + 1, i + 5), 16));
                    i += 4;
                }
                case 'U' -> {
                    Utf8.encode(out, Long.parseLong(lit.substring(i + 1, i + 9), 16));
                    i += 8;
                }
                default -> {
                    if (c >= '0' && c <= '7') {
                        out.append((char) Integer.parseInt(lit.substring(i, i + 3), 8));
                        i += 2;
                    } else {
                        return null;
                    }
                }
            }
            i++;
        }
        return out.toString();
    }

    @Override
    public String toString() {
        switch (kind) {
            case BOOL -> {
                return bool ? "true" : "false";
            }
            case STRING -> {
                var q = quote(str);
                if (q.length() > 72) {
                    var i = 0;
                    for (var n = 0; n < 69 && i < q.length(); n++) i += Math.max(1, Utf8.size(q, i, q.length()));
                    q = q.substring(0, i) + "...";
                }
                return q;
            }
            case INT -> {
                return num.toString();
            }
            case FLOAT -> {
                return floatString(this);
            }
            case COMPLEX -> {
                return "(" + floatString(real()) + " + " + floatString(imag()) + "i)";
            }
            default -> {
                return "unknown";
            }
        }
    }

    private static String floatString(Constant f) {
        var d = f.toDouble();
        if (Double.isInfinite(d) || (d == 0 && f.num.signum() != 0)) {
            var bd = new BigDecimal(f.num).divide(new BigDecimal(f.den), new MathContext(6, RoundingMode.HALF_EVEN));
            var unscaled = bd.unscaledValue().abs().toString();
            var exp = unscaled.length() - 1 - bd.scale();
            var mant = unscaled.length() > 1 ? unscaled.charAt(0) + "." + unscaled.substring(1).replaceAll("0+$", "") : unscaled;
            if (mant.endsWith(".")) mant = mant.substring(0, mant.length() - 1);
            return (bd.signum() < 0 ? "-" : "") + mant + "e" + (exp < 0 ? "-" : "+") + Math.abs(exp);
        }
        var s = GoFormat.formatG(d, 6);
        if (!f.den.equals(BigInteger.ONE) && s.indexOf('.') < 0 && s.indexOf('e') < 0) s = GoFormat.formatShortest(d);
        return s;
    }

    static String quote(String s) {
        var out = new StringBuilder("\"");
        var i = 0;
        while (i < s.length()) {
            var size = Utf8.size(s, i, s.length());
            if (size == 0) {
                out.append(String.format(Locale.ROOT, "\\x%02x", s.charAt(i) & 0xFF));
                i++;
                continue;
            }
            var cp = Utf8.decode(s, i, s.length());
            appendQuotedRune(out, cp, '"', s.substring(i, i + size));
            i += size;
        }
        return out.append('"').toString();
    }

    static void appendQuotedRune(StringBuilder out, int cp, char quote, String bytes) {
        if (cp == quote || cp == '\\') {
            out.append('\\').append((char) cp);
            return;
        }
        if (cp >= 0x20 && cp < 0x7F) {
            out.append((char) cp);
            return;
        }
        if (cp >= 0x80 && isPrint(cp)) {
            out.append(bytes);
            return;
        }
        switch (cp) {
            case 7 -> out.append("\\a");
            case 8 -> out.append("\\b");
            case 12 -> out.append("\\f");
            case '\n' -> out.append("\\n");
            case '\r' -> out.append("\\r");
            case '\t' -> out.append("\\t");
            case 11 -> out.append("\\v");
            default -> {
                if (cp < 0x20 || cp == 0x7F) {
                    out.append(String.format(Locale.ROOT, "\\x%02x", cp));
                } else if (cp < 0x10000) {
                    out.append(String.format(Locale.ROOT, "\\u%04x", cp));
                } else {
                    out.append(String.format(Locale.ROOT, "\\U%08x", cp));
                }
            }
        }
    }

    static boolean isPrint(int cp) {
        if (cp == 0xAD) return false;
        var type = Character.getType(cp);
        return type != Character.CONTROL && type != Character.FORMAT && type != Character.SURROGATE
            && type != Character.PRIVATE_USE && type != Character.UNASSIGNED && type != Character.LINE_SEPARATOR
            && type != Character.PARAGRAPH_SEPARATOR && (type != Character.SPACE_SEPARATOR || cp == ' ');
    }
}
