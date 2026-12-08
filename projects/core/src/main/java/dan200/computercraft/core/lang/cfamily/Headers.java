// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class Headers {
    private static final String ROOT = "/data/computercraft/lua/rom/modules/main/cc/internal/cfamily/include/";
    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();
    private static final String MISSING = "\u0000missing";

    private static final Set<String> CPP_ONLY = Set.of(
        "iostream", "string", "vector", "map", "set", "unordered_map", "unordered_set", "algorithm", "numeric",
        "utility", "memory", "functional", "sstream", "iomanip", "queue", "stack", "deque", "list", "forward_list",
        "array", "tuple", "optional", "variant", "string_view", "chrono", "thread", "random", "limits", "bitset",
        "iterator", "stdexcept", "exception", "typeinfo", "type_traits", "initializer_list", "cmath", "cstdlib",
        "cstring", "cctype", "cstdio", "climits", "cstdint", "cfloat", "cstddef", "cassert", "ctime", "cerrno",
        "cinttypes", "cstdarg", "cstdbool", "ios", "istream", "ostream", "fstream", "new", "cc", "bits/stdc++.h",
        "complex", "valarray", "regex", "atomic", "mutex", "numbers", "concepts", "ranges", "compare", "span",
        "streambuf", "locale", "cwchar", "cwctype", "ciso646", "csetjmp", "csignal", "any", "charconv", "format",
        "bit", "source_location", "cuchar", "codecvt", "ratio", "system_error", "iosfwd", "version",
        "condition_variable", "future", "shared_mutex", "execution", "memory_resource", "scoped_allocator",
        "typeindex", "cfenv", "ext/pb_ds/assoc_container.hpp", "ext/pb_ds/tree_policy.hpp"
    );

    private Headers() {
    }

    static boolean cppOnly(String name) {
        return CPP_ONLY.contains(name);
    }

    static @Nullable String text(String name, boolean cpp) {
        if (name.contains("..") || name.startsWith("/") || name.contains("\\")) return null;
        if (!cpp && CPP_ONLY.contains(name)) return null;
        var text = CACHE.computeIfAbsent(name, Headers::load);
        if (text.equals(MISSING)) return !cpp && EMPTY.contains(name) || cpp && EMPTY_CPP.contains(name) ? "" : null;
        return text;
    }

    private static String load(String name) {
        var file = name.replace("+", "x");
        try (InputStream stream = Headers.class.getResourceAsStream(ROOT + file)) {
            if (stream == null) return MISSING;
            return new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            return MISSING;
        }
    }

    static final List<String> EMPTY = List.of("signal.h", "locale.h", "wchar.h", "wctype.h", "unistd.h", "setjmp.h",
        "fenv.h", "uchar.h", "threads.h", "complex.h", "tgmath.h", "sys/types.h", "sys/time.h", "stdatomic.h");

    static final List<String> EMPTY_CPP = List.of("signal.h", "locale.h", "wchar.h", "wctype.h", "unistd.h",
        "setjmp.h", "fenv.h", "uchar.h", "sys/types.h", "sys/time.h", "csignal", "clocale", "cwchar", "cwctype",
        "csetjmp", "cfenv", "cuchar");
}
