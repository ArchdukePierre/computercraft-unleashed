// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cpp;

import dan200.computercraft.core.lang.LuaHarness;
import dan200.computercraft.core.lang.cfamily.CFamilyTesting;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ResourceLock(CFamilyTesting.LOCK)
public class CppBreatheTest {
    private static final String PROGRAM = """
        #include <cstdio>
        #include <vector>
        #include <algorithm>
        #include <stdexcept>
        #include <string>
        long depth(int n) { return n == 0 ? 0 : 1 + depth(n - 1); }
        int main() {
            long total = 0;
            try {
                for (int i = 0; i < 40000; i++) total += i % 5;
                throw std::runtime_error("done");
            } catch (const std::exception& e) {
                std::printf("caught %s\\n", e.what());
            }
            std::vector<int> v;
            for (int i = 0; i < 20000; i++) v.push_back((i * 7919) % 10007);
            std::sort(v.begin(), v.end());
            std::string s;
            for (int x : v) if (x % 1000 == 0) s += std::to_string(x) + ",";
            std::printf("%ld %d %d %s\\n", total, v.front(), v.back(), s.c_str());
            std::printf("%ld\\n", depth(30000));
            return 0;
        }
        """;

    private static final String FOREVER = """
        #include <cstdio>
        int main() {
            long n = 0;
            try {
                for (long i = 0; i < 100000000000L; i++) n += i & 1;
            } catch (...) {
                std::puts("caught");
            }
            std::printf("%ld\\n", n);
            return 0;
        }
        """;

    @Test
    public void longProgramsYield() {
        var plain = CFamilyTesting.run("cpp", "long.cpp", PROGRAM);
        assertNull(plain.error(), "plain run");
        var yielding = CFamilyTesting.runYielding("cpp", "long.cpp", PROGRAM, "lang_breathe");
        assertNull(yielding.error(), "yielding run");
        var counts = CFamilyTesting.yieldCounts(yielding.output());
        assertEquals(plain.output(), counts.output(), "output");
        assertTrue(counts.yields() >= 1, "yields: " + counts);
        assertTrue(counts.queued() >= 1, "queued: " + counts);
    }

    @Test
    public void terminateIsNotCaught() {
        LuaHarness.Result r = CFamilyTesting.runYielding("cpp", "forever.cpp", FOREVER, "terminate");
        var error = r.error();
        assertTrue(error != null && error.startsWith("Terminated"), "error: " + error);
        assertFalse(r.output().contains("caught"), r.output());
    }

    private static final String GUARDED = """
        #include <cstdio>
        struct Guard {
            const char *name;
            explicit Guard(const char *n) : name(n) {}
            ~Guard() { std::printf("destructor %s\\n", name); }
        };
        int main() {
            Guard outer("outer");
            try {
                Guard inner("inner");
                long long n = 0;
                for (;;) n++;
            } catch (...) {
                std::puts("caught");
            }
            return 0;
        }
        """;

    @Test
    public void terminateRunsDestructors() {
        LuaHarness.Result r = CFamilyTesting.runYielding("cpp", "guarded.cpp", GUARDED, "terminate");
        var error = r.error();
        assertTrue(error != null && error.startsWith("Terminated"), "error: " + error);
        assertEquals("destructor inner\ndestructor outer\n", r.output());
    }
}
