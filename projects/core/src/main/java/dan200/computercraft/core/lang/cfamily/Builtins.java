// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import java.util.Map;

final class Builtins {
    private Builtins() {
    }

    static final Map<String, String> PROTOS = Map.ofEntries(
        Map.entry("__builtin_expect", "long (long, long)"),
        Map.entry("__builtin_expect_with_probability", "long (long, long, double)"),
        Map.entry("__builtin_unreachable", "void (void)"),
        Map.entry("__builtin_trap", "void (void)"),
        Map.entry("__builtin_abort", "void (void)"),
        Map.entry("__builtin_popcount", "int (unsigned int)"),
        Map.entry("__builtin_popcountl", "int (unsigned long)"),
        Map.entry("__builtin_popcountll", "int (unsigned long long)"),
        Map.entry("__builtin_clz", "int (unsigned int)"),
        Map.entry("__builtin_clzl", "int (unsigned long)"),
        Map.entry("__builtin_clzll", "int (unsigned long long)"),
        Map.entry("__builtin_ctz", "int (unsigned int)"),
        Map.entry("__builtin_ctzl", "int (unsigned long)"),
        Map.entry("__builtin_ctzll", "int (unsigned long long)"),
        Map.entry("__builtin_ffs", "int (int)"),
        Map.entry("__builtin_ffsl", "int (long)"),
        Map.entry("__builtin_ffsll", "int (long long)"),
        Map.entry("__builtin_parity", "int (unsigned int)"),
        Map.entry("__builtin_parityl", "int (unsigned long)"),
        Map.entry("__builtin_parityll", "int (unsigned long long)"),
        Map.entry("__builtin_clrsb", "int (int)"),
        Map.entry("__builtin_bswap16", "unsigned short (unsigned short)"),
        Map.entry("__builtin_bswap32", "unsigned int (unsigned int)"),
        Map.entry("__builtin_bswap64", "unsigned long (unsigned long)"),
        Map.entry("__builtin_abs", "int (int)"),
        Map.entry("__builtin_labs", "long (long)"),
        Map.entry("__builtin_llabs", "long long (long long)"),
        Map.entry("__builtin_fabs", "double (double)"),
        Map.entry("__builtin_fabsf", "float (float)"),
        Map.entry("__builtin_sqrt", "double (double)"),
        Map.entry("__builtin_huge_val", "double (void)"),
        Map.entry("__builtin_huge_valf", "float (void)"),
        Map.entry("__builtin_inf", "double (void)"),
        Map.entry("__builtin_inff", "float (void)"),
        Map.entry("__builtin_nan", "double (const char *)"),
        Map.entry("__builtin_nanf", "float (const char *)"),
        Map.entry("__builtin_isnan", "int (double)"),
        Map.entry("__builtin_isinf", "int (double)"),
        Map.entry("__builtin_isfinite", "int (double)"),
        Map.entry("__builtin_signbit", "int (double)"),
        Map.entry("__builtin_memcpy", "void *(void *, const void *, unsigned long)"),
        Map.entry("__builtin_memset", "void *(void *, int, unsigned long)"),
        Map.entry("__builtin_memmove", "void *(void *, const void *, unsigned long)"),
        Map.entry("__builtin_memcmp", "int (const void *, const void *, unsigned long)"),
        Map.entry("__builtin_strlen", "unsigned long (const char *)"),
        Map.entry("__builtin_strcmp", "int (const char *, const char *)"),
        Map.entry("__builtin_alloca", "void *(unsigned long)"),
        Map.entry("__builtin_frame_address", "void *(unsigned int)"),
        Map.entry("__builtin_return_address", "void *(unsigned int)"),
        Map.entry("__builtin_assume", "void (int)"),
        Map.entry("__builtin_prefetch", "void (const void *, ...)"),
        Map.entry("__builtin_add_overflow", "_Bool (...)"),
        Map.entry("__builtin_sub_overflow", "_Bool (...)"),
        Map.entry("__builtin_mul_overflow", "_Bool (...)"),
        Map.entry("__builtin_constant_p", "int (...)"),
        Map.entry("__builtin_classify_type", "int (...)"),
        Map.entry("__builtin_va_start", "void (...)"),
        Map.entry("__builtin_va_end", "void (...)"),
        Map.entry("__builtin_va_copy", "void (...)"),
        Map.entry("__builtin_c23_va_start", "void (...)"),
        Map.entry("__builtin_LINE", "unsigned int (void)"),
        Map.entry("__builtin_FILE", "const char *(void)"),
        Map.entry("__builtin_FUNCTION", "const char *(void)"),
        Map.entry("__builtin_is_constant_evaluated", "_Bool (void)"),
        Map.entry("__builtin_addressof", "void *(...)"),
        Map.entry("__builtin_launder", "void *(...)"),
        Map.entry("__builtin_floor", "double (double)"),
        Map.entry("__builtin_ceil", "double (double)"),
        Map.entry("__builtin_powi", "double (double, int)"),
        Map.entry("__builtin_copysign", "double (double, double)"),
        Map.entry("__builtin_bit_cast", "int (...)")
    );

    static boolean has(String name) {
        return PROTOS.containsKey(name);
    }
}
