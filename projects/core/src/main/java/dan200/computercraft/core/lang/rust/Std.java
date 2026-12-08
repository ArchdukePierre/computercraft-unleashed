// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.rust.Types.PrimKind;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class Std {
    private static final String[] INTS = { "i8", "i16", "i32", "i64", "i128", "isize", "u8", "u16", "u32", "u64", "u128", "usize" };
    private static final String[] FLOATS = { "f32", "f64" };

    private static volatile @Nullable String source;
    private static volatile Ast.@Nullable Crate crate;
    private static volatile @Nullable List<String> parseErrors;

    private Std() {
    }

    static String source() {
        var s = source;
        if (s != null) return s;
        synchronized (Std.class) {
            s = source;
            if (s != null) return s;
            var main = read("std.rs");
            main = main.replace("@@STR@@", read("std_str.rs"))
                .replace("@@NUMBERS@@", numbers() + tuples())
                .replace("@@COLLECTIONS@@", read("std_collections.rs"))
                .replace("@@ITER@@", read("std_iter.rs"))
                .replace("@@REST@@", read("std_rest.rs") + optional("std_cc.rs") + optional("std_rand.rs"))
                .replace("@@RAND_NUMBERS@@", randNumbers());
            source = s = main;
            return s;
        }
    }

    static Ast.Crate crate() {
        var c = crate;
        if (c != null) return c;
        synchronized (Std.class) {
            c = crate;
            if (c != null) return c;
            var src = source();
            var diagnostics = new Diagnostics(src);
            c = RustCompiler.parse(src, diagnostics);
            parseErrors = diagnostics.sorted().stream().filter(d -> d.isError()).map(d -> d.line() + ":" + d.column() + ": " + d.message()).toList();
            crate = c;
            return c;
        }
    }

    static List<String> parseErrors() {
        crate();
        var errors = parseErrors;
        return errors == null ? List.of() : errors;
    }

    private static String read(String name) {
        try (var stream = Std.class.getResourceAsStream(name)) {
            if (stream == null) throw new IllegalStateException("Missing " + name);
            return new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String optional(String name) {
        try (var stream = Std.class.getResourceAsStream(name)) {
            if (stream == null) return "";
            return new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String numbers() {
        var out = new StringBuilder("pub mod num_impls {\n    use crate::cmp::Ordering;\n    use crate::num::{ParseIntError, ParseFloatError, TryFromIntError};\n");
        for (var t : INTS) intImpls(out, t);
        for (var t : FLOATS) floatImpls(out, t);
        for (var from : INTS) {
            for (var to : INTS) {
                if (from.equals(to)) continue;
                if (lossless(from, to)) {
                    out.append("    impl From<").append(from).append("> for ").append(to).append(" {\n        #[intrinsic = \"num_cast\"]\n        fn from(v: ")
                        .append(from).append(") -> ").append(to).append(";\n    }\n");
                } else {
                    out.append("    impl TryFrom<").append(from).append("> for ").append(to).append(" {\n        type Error = TryFromIntError;\n")
                        .append("        #[intrinsic = \"int_try_from\"]\n        fn try_from(v: ").append(from).append(") -> Result<").append(to).append(", TryFromIntError>;\n    }\n");
                }
            }
            for (var to : FLOATS) {
                var fromKind = PrimKind.byName(from);
                var bits = fromKind == null ? 128 : fromKind.bits;
                if (bits <= (to.equals("f32") ? 16 : 32)) {
                    out.append("    impl From<").append(from).append("> for ").append(to).append(" {\n        #[intrinsic = \"num_cast\"]\n        fn from(v: ")
                        .append(from).append(") -> ").append(to).append(";\n    }\n");
                }
            }
        }
        out.append("    impl From<f32> for f64 {\n        #[intrinsic = \"num_cast\"]\n        fn from(v: f32) -> f64;\n    }\n");
        out.append("    impl From<bool> for i32 {\n        #[intrinsic = \"num_cast\"]\n        fn from(v: bool) -> i32;\n    }\n");
        out.append("    impl From<bool> for u8 {\n        #[intrinsic = \"num_cast\"]\n        fn from(v: bool) -> u8;\n    }\n");
        out.append("    impl From<bool> for usize {\n        #[intrinsic = \"num_cast\"]\n        fn from(v: bool) -> usize;\n    }\n");
        out.append("    impl From<bool> for u32 {\n        #[intrinsic = \"num_cast\"]\n        fn from(v: bool) -> u32;\n    }\n");
        out.append("    impl From<bool> for i64 {\n        #[intrinsic = \"num_cast\"]\n        fn from(v: bool) -> i64;\n    }\n");
        out.append("}\n");
        for (var t : INTS) {
            out.append("pub mod ").append(t).append(" {\n    pub const MIN: ").append(t).append(" = ").append(t).append("::MIN;\n    pub const MAX: ")
                .append(t).append(" = ").append(t).append("::MAX;\n}\n");
        }
        for (var t : FLOATS) {
            out.append("pub mod ").append(t).append(" {\n")
                .append("    pub const MAX: ").append(t).append(" = ").append(t).append("::MAX;\n")
                .append("    pub const MIN: ").append(t).append(" = ").append(t).append("::MIN;\n")
                .append("    pub const EPSILON: ").append(t).append(" = ").append(t).append("::EPSILON;\n")
                .append("    pub const INFINITY: ").append(t).append(" = ").append(t).append("::INFINITY;\n")
                .append("    pub const NEG_INFINITY: ").append(t).append(" = ").append(t).append("::NEG_INFINITY;\n")
                .append("    pub const NAN: ").append(t).append(" = ").append(t).append("::NAN;\n")
                .append("    pub const MIN_POSITIVE: ").append(t).append(" = ").append(t).append("::MIN_POSITIVE;\n")
                .append("    pub mod consts {\n");
            String[][] consts = {
                { "PI", "3.14159265358979323846264338327950288" }, { "TAU", "6.28318530717958647692528676655900577" },
                { "E", "2.71828182845904523536028747135266250" }, { "SQRT_2", "1.41421356237309504880168872420969808" },
                { "FRAC_1_SQRT_2", "0.707106781186547524400844362104849039" }, { "LN_2", "0.693147180559945309417232121458176568" },
                { "LN_10", "2.30258509299404568401799145468436421" }, { "LOG2_E", "1.44269504088896340735992468100189214" },
                { "LOG10_E", "0.434294481903251827651128918916605082" }, { "LOG2_10", "3.32192809488736234787031942948939018" },
                { "LOG10_2", "0.301029995663981195213738894724493027" }, { "FRAC_PI_2", "1.57079632679489661923132169163975144" },
                { "FRAC_PI_3", "1.04719755119659774615421446109316763" }, { "FRAC_PI_4", "0.785398163397448309615660845819875721" },
                { "FRAC_PI_6", "0.52359877559829887307710723054658381" }, { "FRAC_PI_8", "0.39269908169872415480783042290993786" },
                { "FRAC_1_PI", "0.318309886183790671537767526745028724" }, { "FRAC_2_PI", "0.636619772367581343075535053490057448" },
                { "FRAC_2_SQRT_PI", "1.12837916709551257389615890312154517" },
            };
            for (var c : consts) out.append("        pub const ").append(c[0]).append(": ").append(t).append(" = ").append(c[1]).append(";\n");
            out.append("    }\n}\n");
        }
        return out.toString();
    }

    private static String randNumbers() {
        var out = new StringBuilder();
        for (var t : INTS) {
            out.append("""
                    impl SampleUniform for $T {
                        fn sample_between(lo: $T, hi: $T, inclusive: bool) -> $T {
                            if inclusive { if hi < lo { panic!("cannot sample empty range"); } int_between(lo as f64, hi as f64) as $T }
                            else { if hi <= lo { panic!("cannot sample empty range"); } int_between(lo as f64, (hi - 1) as f64) as $T }
                        }
                    }
                    impl Standard for $T { fn sample_standard() -> $T { int_between($T::MIN as f64, $T::MAX as f64) as $T } }
                """.replace("$T", t));
        }
        return out.toString();
    }

    private static boolean lossless(String from, String to) {
        var f = PrimKind.byName(from);
        var t = PrimKind.byName(to);
        if (f == null || t == null) return false;
        if (from.endsWith("size") || to.endsWith("size")) {
            if (to.equals("usize")) return from.equals("u8") || from.equals("u16");
            if (to.equals("isize")) return from.equals("u8") || from.equals("i8") || from.equals("i16");
            return false;
        }
        if (f.signed && !t.signed) return false;
        if (!f.signed && t.signed) return t.bits > f.bits;
        return t.bits > f.bits;
    }

    private static String minLiteral(String t) {
        var kind = PrimKind.byName(t);
        if (kind == null || !kind.signed) return "0";
        var bits = kind.bits;
        var max = BigInteger.ONE.shiftLeft(bits - 1).subtract(BigInteger.ONE);
        return "-" + max + " - 1";
    }

    private static String maxLiteral(String t) {
        var kind = PrimKind.byName(t);
        if (kind == null) return "0";
        var bits = kind.bits;
        return (kind.signed ? BigInteger.ONE.shiftLeft(bits - 1) : BigInteger.ONE.shiftLeft(bits)).subtract(BigInteger.ONE).toString();
    }

    private static void intImpls(StringBuilder out, String t) {
        var kind = PrimKind.byName(t);
        if (kind == null) return;
        var signed = kind.signed;
        var unsignedOf = signed ? "u" + t.substring(1) : t;
        var text = """
                impl $T {
                    pub const MIN: $T = $MIN;
                    pub const MAX: $T = $MAX;
                    pub const BITS: u32 = $BITS;
                    pub fn min_value() -> $T { $T::MIN }
                    pub fn max_value() -> $T { $T::MAX }
                    #[intrinsic = "int_pow"]
                    pub fn pow(self, exp: u32) -> $T;
                    #[intrinsic = "int_checked_add"]
                    pub fn checked_add(self, rhs: $T) -> Option<$T>;
                    #[intrinsic = "int_checked_sub"]
                    pub fn checked_sub(self, rhs: $T) -> Option<$T>;
                    #[intrinsic = "int_checked_mul"]
                    pub fn checked_mul(self, rhs: $T) -> Option<$T>;
                    #[intrinsic = "int_checked_div"]
                    pub fn checked_div(self, rhs: $T) -> Option<$T>;
                    #[intrinsic = "int_checked_rem"]
                    pub fn checked_rem(self, rhs: $T) -> Option<$T>;
                    #[intrinsic = "int_checked_pow"]
                    pub fn checked_pow(self, exp: u32) -> Option<$T>;
                    #[intrinsic = "int_wrapping_add"]
                    pub fn wrapping_add(self, rhs: $T) -> $T;
                    #[intrinsic = "int_wrapping_sub"]
                    pub fn wrapping_sub(self, rhs: $T) -> $T;
                    #[intrinsic = "int_wrapping_mul"]
                    pub fn wrapping_mul(self, rhs: $T) -> $T;
                    #[intrinsic = "int_wrapping_div"]
                    pub fn wrapping_div(self, rhs: $T) -> $T;
                    #[intrinsic = "int_wrapping_rem"]
                    pub fn wrapping_rem(self, rhs: $T) -> $T;
                    #[intrinsic = "int_wrapping_neg"]
                    pub fn wrapping_neg(self) -> $T;
                    #[intrinsic = "int_wrapping_pow"]
                    pub fn wrapping_pow(self, exp: u32) -> $T;
                    #[intrinsic = "int_saturating_add"]
                    pub fn saturating_add(self, rhs: $T) -> $T;
                    #[intrinsic = "int_saturating_sub"]
                    pub fn saturating_sub(self, rhs: $T) -> $T;
                    #[intrinsic = "int_saturating_mul"]
                    pub fn saturating_mul(self, rhs: $T) -> $T;
                    #[intrinsic = "int_saturating_pow"]
                    pub fn saturating_pow(self, exp: u32) -> $T;
                    #[intrinsic = "int_overflowing_add"]
                    pub fn overflowing_add(self, rhs: $T) -> ($T, bool);
                    #[intrinsic = "int_overflowing_sub"]
                    pub fn overflowing_sub(self, rhs: $T) -> ($T, bool);
                    #[intrinsic = "int_overflowing_mul"]
                    pub fn overflowing_mul(self, rhs: $T) -> ($T, bool);
                    #[intrinsic = "int_rem_euclid"]
                    pub fn rem_euclid(self, rhs: $T) -> $T;
                    #[intrinsic = "int_div_euclid"]
                    pub fn div_euclid(self, rhs: $T) -> $T;
                    #[intrinsic = "int_abs_diff"]
                    pub fn abs_diff(self, other: $T) -> $U;
                    #[intrinsic = "int_count_ones"]
                    pub fn count_ones(self) -> u32;
                    #[intrinsic = "int_count_zeros"]
                    pub fn count_zeros(self) -> u32;
                    #[intrinsic = "int_leading_zeros"]
                    pub fn leading_zeros(self) -> u32;
                    #[intrinsic = "int_trailing_zeros"]
                    pub fn trailing_zeros(self) -> u32;
                    #[intrinsic = "int_rotate_left"]
                    pub fn rotate_left(self, n: u32) -> $T;
                    #[intrinsic = "int_rotate_right"]
                    pub fn rotate_right(self, n: u32) -> $T;
                    #[intrinsic = "int_from_str_radix"]
                    pub fn from_str_radix(src: &str, radix: u32) -> Result<$T, ParseIntError>;
                    #[intrinsic = "int_isqrt"]
                    pub fn isqrt(self) -> $T;
                    #[intrinsic = "int_ilog"]
                    pub fn ilog(self, base: $T) -> u32;
                    #[intrinsic = "int_ilog2"]
                    pub fn ilog2(self) -> u32;
                    #[intrinsic = "int_ilog10"]
                    pub fn ilog10(self) -> u32;
                    #[intrinsic = "int_is_power_of_two"]
                    pub fn is_power_of_two(self) -> bool;
                    #[intrinsic = "int_next_power_of_two"]
                    pub fn next_power_of_two(self) -> $T;
                    #[intrinsic = "int_midpoint"]
                    pub fn midpoint(self, rhs: $T) -> $T;
                    #[intrinsic = "int_to_le_bytes"]
                    pub fn to_le_bytes(self) -> crate::vec::Vec<u8>;
                    pub fn trailing_ones(self) -> u32 { (!self).trailing_zeros() }
                    pub fn leading_ones(self) -> u32 { (!self).leading_zeros() }
                    pub fn reverse_bits(self) -> $T {
                        let mut v = self as $U;
                        let mut r: $U = 0;
                        let mut i = 0;
                        while i < $BITS {
                            r = (r << 1) | (v & 1);
                            v >>= 1;
                            i += 1;
                        }
                        r as $T
                    }
                    pub fn div_ceil(self, rhs: $T) -> $T {
                        let d = self / rhs;
                        let r = self % rhs;
                        if (r > 0 && rhs > 0) || (r < 0 && rhs < 0) { d + 1 } else { d }
                    }
                    pub fn swap_bytes(self) -> $T { self }
                    pub fn to_be(self) -> $T { self }
                    pub fn to_le(self) -> $T { self }
                }
                impl Clone for $T {
                    #[intrinsic = "copy"]
                    fn clone(&self) -> $T;
                }
                impl Copy for $T {}
                impl PartialEq for $T {
                    #[intrinsic = "eq"]
                    fn eq(&self, other: &$T) -> bool;
                    #[intrinsic = "ne"]
                    fn ne(&self, other: &$T) -> bool;
                }
                impl Eq for $T {}
                impl PartialOrd for $T {
                    #[intrinsic = "partial_cmp"]
                    fn partial_cmp(&self, other: &$T) -> Option<Ordering>;
                    #[intrinsic = "lt"]
                    fn lt(&self, other: &$T) -> bool;
                    #[intrinsic = "le"]
                    fn le(&self, other: &$T) -> bool;
                    #[intrinsic = "gt"]
                    fn gt(&self, other: &$T) -> bool;
                    #[intrinsic = "ge"]
                    fn ge(&self, other: &$T) -> bool;
                }
                impl Ord for $T {
                    #[intrinsic = "cmp"]
                    fn cmp(&self, other: &$T) -> Ordering;
                    #[intrinsic = "num_max"]
                    fn max(self, other: $T) -> $T;
                    #[intrinsic = "num_min"]
                    fn min(self, other: $T) -> $T;
                    #[intrinsic = "num_clamp"]
                    fn clamp(self, min: $T, max: $T) -> $T;
                }
                impl crate::hash::Hash for $T {}
                impl Default for $T {
                    fn default() -> $T { 0 }
                }
                impl crate::fmt::Display for $T {
                    #[intrinsic = "fmt_display_int"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::fmt::Debug for $T {
                    #[intrinsic = "fmt_display_int"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::fmt::LowerHex for $T {
                    #[intrinsic = "fmt_radix"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::fmt::UpperHex for $T {
                    #[intrinsic = "fmt_radix"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::fmt::Octal for $T {
                    #[intrinsic = "fmt_radix"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::fmt::Binary for $T {
                    #[intrinsic = "fmt_radix"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::str::FromStr for $T {
                    type Err = ParseIntError;
                    #[intrinsic = "parse_int"]
                    fn from_str(s: &str) -> Result<$T, ParseIntError>;
                }
                impl crate::iter::Step for $T {
                    #[intrinsic = "step_forward"]
                    fn forward(start: $T, n: usize) -> $T;
                    #[intrinsic = "step_backward"]
                    fn backward(start: $T, n: usize) -> $T;
                    #[intrinsic = "step_between"]
                    fn steps_between(start: &$T, end: &$T) -> usize;
                }
                impl crate::iter::Sum for $T {
                    fn sum<I: Iterator<Item = $T>>(iter: I) -> $T { let mut s: $T = 0; for x in iter { s = s + x; } s }
                }
                impl<'a> crate::iter::Sum<&'a $T> for $T {
                    fn sum<I: Iterator<Item = &'a $T>>(iter: I) -> $T { let mut s: $T = 0; for x in iter { s = s + *x; } s }
                }
                impl crate::iter::Product for $T {
                    fn product<I: Iterator<Item = $T>>(iter: I) -> $T { let mut s: $T = 1; for x in iter { s = s * x; } s }
                }
                impl<'a> crate::iter::Product<&'a $T> for $T {
                    fn product<I: Iterator<Item = &'a $T>>(iter: I) -> $T { let mut s: $T = 1; for x in iter { s = s * *x; } s }
                }
                """;
        out.append(text.replace("$T", t).replace("$U", unsignedOf).replace("$MIN", minLiteral(t)).replace("$MAX", maxLiteral(t))
            .replace("$BITS", Integer.toString(kind.bits)));
        if (signed) {
            out.append("""
                    impl $T {
                        #[intrinsic = "int_abs"]
                        pub fn abs(self) -> $T;
                        #[intrinsic = "int_unsigned_abs"]
                        pub fn unsigned_abs(self) -> $U;
                        #[intrinsic = "int_signum"]
                        pub fn signum(self) -> $T;
                        pub fn is_positive(self) -> bool { self > 0 }
                        pub fn is_negative(self) -> bool { self < 0 }
                        #[intrinsic = "int_checked_neg"]
                        pub fn checked_neg(self) -> Option<$T>;
                        #[intrinsic = "int_checked_abs"]
                        pub fn checked_abs(self) -> Option<$T>;
                    }
                    impl crate::ops::Neg for $T {
                        type Output = $T;
                        #[intrinsic = "neg"]
                        fn neg(self) -> $T;
                    }
                    """.replace("$T", t).replace("$U", unsignedOf));
        }
        String[][] ops = {
            { "Add", "add" }, { "Sub", "sub" }, { "Mul", "mul" }, { "Div", "div" }, { "Rem", "rem" },
            { "BitAnd", "bitand" }, { "BitOr", "bitor" }, { "BitXor", "bitxor" },
        };
        for (var op : ops) {
            out.append("    impl crate::ops::").append(op[0]).append(" for ").append(t).append(" {\n        type Output = ").append(t)
                .append(";\n        #[intrinsic = \"").append(op[1]).append("\"]\n        fn ").append(op[1]).append("(self, rhs: ").append(t)
                .append(") -> ").append(t).append(";\n    }\n");
            out.append("    impl crate::ops::").append(op[0]).append("Assign for ").append(t).append(" {\n        #[intrinsic = \"")
                .append(op[1]).append("_assign\"]\n        fn ").append(op[1]).append("_assign(&mut self, rhs: ").append(t).append(");\n    }\n");
        }
        for (var op : new String[][]{ { "Shl", "shl" }, { "Shr", "shr" } }) {
            for (var rhs : new String[]{ "u32", "i32", "usize" }) {
                out.append("    impl crate::ops::").append(op[0]).append("<").append(rhs).append("> for ").append(t).append(" {\n        type Output = ").append(t)
                    .append(";\n        #[intrinsic = \"").append(op[1]).append("\"]\n        fn ").append(op[1]).append("(self, rhs: ").append(rhs)
                    .append(") -> ").append(t).append(";\n    }\n");
            }
        }
        out.append("    impl crate::ops::Not for ").append(t).append(" {\n        type Output = ").append(t)
            .append(";\n        #[intrinsic = \"not\"]\n        fn not(self) -> ").append(t).append(";\n    }\n");
    }

    private static void floatImpls(StringBuilder out, String t) {
        var text = """
                impl $T {
                    pub const MAX: $T = $FMAX;
                    pub const MIN: $T = -$FMAX;
                    pub const EPSILON: $T = $EPS;
                    pub const MIN_POSITIVE: $T = $MINPOS;
                    pub const INFINITY: $T = 1.0 / 0.0;
                    pub const NEG_INFINITY: $T = -1.0 / 0.0;
                    pub const NAN: $T = 0.0 / 0.0;
                    pub const DIGITS: u32 = $DIGITS;
                    #[intrinsic = "float_abs"]
                    pub fn abs(self) -> $T;
                    #[intrinsic = "float_sqrt"]
                    pub fn sqrt(self) -> $T;
                    #[intrinsic = "float_cbrt"]
                    pub fn cbrt(self) -> $T;
                    #[intrinsic = "float_powi"]
                    pub fn powi(self, n: i32) -> $T;
                    #[intrinsic = "float_powf"]
                    pub fn powf(self, n: $T) -> $T;
                    #[intrinsic = "float_exp"]
                    pub fn exp(self) -> $T;
                    #[intrinsic = "float_exp2"]
                    pub fn exp2(self) -> $T;
                    #[intrinsic = "float_exp_m1"]
                    pub fn exp_m1(self) -> $T;
                    #[intrinsic = "float_ln"]
                    pub fn ln(self) -> $T;
                    #[intrinsic = "float_ln_1p"]
                    pub fn ln_1p(self) -> $T;
                    #[intrinsic = "float_log"]
                    pub fn log(self, base: $T) -> $T;
                    #[intrinsic = "float_log10"]
                    pub fn log10(self) -> $T;
                    #[intrinsic = "float_log2"]
                    pub fn log2(self) -> $T;
                    #[intrinsic = "float_sin"]
                    pub fn sin(self) -> $T;
                    #[intrinsic = "float_cos"]
                    pub fn cos(self) -> $T;
                    #[intrinsic = "float_tan"]
                    pub fn tan(self) -> $T;
                    #[intrinsic = "float_asin"]
                    pub fn asin(self) -> $T;
                    #[intrinsic = "float_acos"]
                    pub fn acos(self) -> $T;
                    #[intrinsic = "float_atan"]
                    pub fn atan(self) -> $T;
                    #[intrinsic = "float_atan2"]
                    pub fn atan2(self, other: $T) -> $T;
                    #[intrinsic = "float_sinh"]
                    pub fn sinh(self) -> $T;
                    #[intrinsic = "float_cosh"]
                    pub fn cosh(self) -> $T;
                    #[intrinsic = "float_tanh"]
                    pub fn tanh(self) -> $T;
                    pub fn sin_cos(self) -> ($T, $T) { (self.sin(), self.cos()) }
                    #[intrinsic = "float_floor"]
                    pub fn floor(self) -> $T;
                    #[intrinsic = "float_ceil"]
                    pub fn ceil(self) -> $T;
                    #[intrinsic = "float_round"]
                    pub fn round(self) -> $T;
                    #[intrinsic = "float_round_ties_even"]
                    pub fn round_ties_even(self) -> $T;
                    #[intrinsic = "float_trunc"]
                    pub fn trunc(self) -> $T;
                    #[intrinsic = "float_fract"]
                    pub fn fract(self) -> $T;
                    #[intrinsic = "float_signum"]
                    pub fn signum(self) -> $T;
                    #[intrinsic = "float_is_nan"]
                    pub fn is_nan(self) -> bool;
                    #[intrinsic = "float_is_infinite"]
                    pub fn is_infinite(self) -> bool;
                    #[intrinsic = "float_is_finite"]
                    pub fn is_finite(self) -> bool;
                    #[intrinsic = "float_is_normal"]
                    pub fn is_normal(self) -> bool;
                    #[intrinsic = "float_is_sign_negative"]
                    pub fn is_sign_negative(self) -> bool;
                    pub fn is_sign_positive(self) -> bool { !self.is_sign_negative() }
                    #[intrinsic = "float_min"]
                    pub fn min(self, other: $T) -> $T;
                    #[intrinsic = "float_max"]
                    pub fn max(self, other: $T) -> $T;
                    pub fn clamp(self, min: $T, max: $T) -> $T { if self < min { min } else if self > max { max } else { self } }
                    pub fn mul_add(self, a: $T, b: $T) -> $T { self * a + b }
                    #[intrinsic = "float_hypot"]
                    pub fn hypot(self, other: $T) -> $T;
                    pub fn to_degrees(self) -> $T { self * (180.0 / 3.14159265358979323846264338327950288) }
                    pub fn to_radians(self) -> $T { self * (3.14159265358979323846264338327950288 / 180.0) }
                    pub fn recip(self) -> $T { 1.0 / self }
                    #[intrinsic = "float_total_cmp"]
                    pub fn total_cmp(&self, other: &$T) -> Ordering;
                    #[intrinsic = "float_rem_euclid"]
                    pub fn rem_euclid(self, rhs: $T) -> $T;
                    #[intrinsic = "float_div_euclid"]
                    pub fn div_euclid(self, rhs: $T) -> $T;
                    #[intrinsic = "float_copysign"]
                    pub fn copysign(self, sign: $T) -> $T;
                    #[intrinsic = "float_to_bits"]
                    pub fn to_bits(self) -> u64;
                }
                impl Clone for $T {
                    #[intrinsic = "copy"]
                    fn clone(&self) -> $T;
                }
                impl Copy for $T {}
                impl PartialEq for $T {
                    #[intrinsic = "eq"]
                    fn eq(&self, other: &$T) -> bool;
                }
                impl PartialOrd for $T {
                    #[intrinsic = "partial_cmp"]
                    fn partial_cmp(&self, other: &$T) -> Option<Ordering>;
                    #[intrinsic = "lt"]
                    fn lt(&self, other: &$T) -> bool;
                    #[intrinsic = "le"]
                    fn le(&self, other: &$T) -> bool;
                    #[intrinsic = "gt"]
                    fn gt(&self, other: &$T) -> bool;
                    #[intrinsic = "ge"]
                    fn ge(&self, other: &$T) -> bool;
                }
                impl Default for $T {
                    fn default() -> $T { 0.0 }
                }
                impl crate::fmt::Display for $T {
                    #[intrinsic = "fmt_display_float"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::fmt::Debug for $T {
                    #[intrinsic = "fmt_debug_float"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::fmt::LowerExp for $T {
                    #[intrinsic = "fmt_exp"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::fmt::UpperExp for $T {
                    #[intrinsic = "fmt_exp"]
                    fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result;
                }
                impl crate::str::FromStr for $T {
                    type Err = ParseFloatError;
                    #[intrinsic = "parse_float"]
                    fn from_str(s: &str) -> Result<$T, ParseFloatError>;
                }
                impl crate::ops::Neg for $T {
                    type Output = $T;
                    #[intrinsic = "neg"]
                    fn neg(self) -> $T;
                }
                impl crate::iter::Sum for $T {
                    fn sum<I: Iterator<Item = $T>>(iter: I) -> $T { let mut s: $T = 0.0; for x in iter { s = s + x; } s }
                }
                impl<'a> crate::iter::Sum<&'a $T> for $T {
                    fn sum<I: Iterator<Item = &'a $T>>(iter: I) -> $T { let mut s: $T = 0.0; for x in iter { s = s + *x; } s }
                }
                impl crate::iter::Product for $T {
                    fn product<I: Iterator<Item = $T>>(iter: I) -> $T { let mut s: $T = 1.0; for x in iter { s = s * x; } s }
                }
                impl<'a> crate::iter::Product<&'a $T> for $T {
                    fn product<I: Iterator<Item = &'a $T>>(iter: I) -> $T { let mut s: $T = 1.0; for x in iter { s = s * *x; } s }
                }
                """;
        var isF32 = t.equals("f32");
        out.append(text.replace("$T", t)
            .replace("$FMAX", isF32 ? "3.40282347e+38" : "1.7976931348623157e+308")
            .replace("$EPS", isF32 ? "1.1920929e-7" : "2.220446049250313e-16")
            .replace("$MINPOS", isF32 ? "1.17549435e-38" : "2.2250738585072014e-308")
            .replace("$DIGITS", isF32 ? "6" : "15"));
        for (var op : new String[][]{ { "Add", "add" }, { "Sub", "sub" }, { "Mul", "mul" }, { "Div", "div" }, { "Rem", "rem" } }) {
            out.append("    impl crate::ops::").append(op[0]).append(" for ").append(t).append(" {\n        type Output = ").append(t)
                .append(";\n        #[intrinsic = \"").append(op[1]).append("\"]\n        fn ").append(op[1]).append("(self, rhs: ").append(t)
                .append(") -> ").append(t).append(";\n    }\n");
            out.append("    impl crate::ops::").append(op[0]).append("Assign for ").append(t).append(" {\n        #[intrinsic = \"")
                .append(op[1]).append("_assign\"]\n        fn ").append(op[1]).append("_assign(&mut self, rhs: ").append(t).append(");\n    }\n");
        }
    }

    private static String tuples() {
        var out = new StringBuilder("pub mod tuple_impls {\n    use crate::cmp::Ordering;\n");
        for (var n = 1; n <= 8; n++) {
            var params = new StringBuilder();
            var type = new StringBuilder("(");
            for (var i = 0; i < n; i++) {
                if (i > 0) {
                    params.append(", ");
                    type.append(", ");
                }
                params.append("T").append(i);
                type.append("T").append(i);
            }
            if (n == 1) type.append(",");
            type.append(")");
            var ty = type.toString();
            out.append("    impl<").append(bounded(n, "PartialEq")).append("> PartialEq for ").append(ty).append(" {\n        fn eq(&self, other: &")
                .append(ty).append(") -> bool { ");
            for (var i = 0; i < n; i++) {
                if (i > 0) out.append(" && ");
                out.append("self.").append(i).append(" == other.").append(i);
            }
            out.append(" }\n    }\n");
            out.append("    impl<").append(bounded(n, "Eq")).append("> Eq for ").append(ty).append(" {}\n");
            out.append("    impl<").append(bounded(n, "PartialOrd")).append("> PartialOrd for ").append(ty).append(" {\n        fn partial_cmp(&self, other: &")
                .append(ty).append(") -> Option<Ordering> {\n");
            for (var i = 0; i < n - 1; i++) {
                out.append("            match self.").append(i).append(".partial_cmp(&other.").append(i).append(") { Some(Ordering::Equal) => {} non_eq => return non_eq }\n");
            }
            out.append("            self.").append(n - 1).append(".partial_cmp(&other.").append(n - 1).append(")\n        }\n    }\n");
            out.append("    impl<").append(bounded(n, "Ord")).append("> Ord for ").append(ty).append(" {\n        fn cmp(&self, other: &")
                .append(ty).append(") -> Ordering {\n");
            for (var i = 0; i < n - 1; i++) {
                out.append("            match self.").append(i).append(".cmp(&other.").append(i).append(") { Ordering::Equal => {} non_eq => return non_eq }\n");
            }
            out.append("            self.").append(n - 1).append(".cmp(&other.").append(n - 1).append(")\n        }\n    }\n");
            out.append("    impl<").append(bounded(n, "Clone")).append("> Clone for ").append(ty).append(" {\n        fn clone(&self) -> ").append(ty).append(" { (");
            for (var i = 0; i < n; i++) {
                if (i > 0) out.append(", ");
                out.append("self.").append(i).append(".clone()");
            }
            if (n == 1) out.append(",");
            out.append(") }\n    }\n");
            out.append("    impl<").append(bounded(n, "Copy")).append("> Copy for ").append(ty).append(" {}\n");
            out.append("    impl<").append(bounded(n, "Default")).append("> Default for ").append(ty).append(" {\n        fn default() -> ").append(ty).append(" { (");
            for (var i = 0; i < n; i++) {
                if (i > 0) out.append(", ");
                out.append("T").append(i).append("::default()");
            }
            if (n == 1) out.append(",");
            out.append(") }\n    }\n");
            out.append("    impl<").append(bounded(n, "crate::fmt::Debug")).append("> crate::fmt::Debug for ").append(ty)
                .append(" {\n        fn fmt(&self, f: &mut crate::fmt::Formatter) -> crate::fmt::Result {\n            let mut t = f.debug_tuple(\"\");\n");
            for (var i = 0; i < n; i++) out.append("            t.field(&self.").append(i).append(");\n");
            out.append("            t.finish()\n        }\n    }\n");
            out.append("    impl<").append(bounded(n, "crate::hash::Hash")).append("> crate::hash::Hash for ").append(ty).append(" {}\n");
        }
        out.append("}\n");
        return out.toString();
    }

    private static String bounded(int n, String bound) {
        var out = new StringBuilder();
        for (var i = 0; i < n; i++) {
            if (i > 0) out.append(", ");
            out.append("T").append(i).append(": ").append(bound);
        }
        return out.toString();
    }
}
