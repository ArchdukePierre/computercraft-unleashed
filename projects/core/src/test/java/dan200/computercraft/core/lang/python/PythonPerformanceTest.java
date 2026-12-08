// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PythonPerformanceTest {
    private static final String[][] BENCHMARKS = {
        { "integer maths", "t = 0\nfor i in range(100000):\n    t = (t + i * 7) % 1000003\nprint(t)\n", "545003\n" },
        { "function calls", "def f(a, b):\n    return a + b\nt = 0\nfor i in range(100000):\n    t = f(t, i)\nprint(t)\n", "4999950000\n" },
        { "method calls", "class C:\n    def __init__(self):\n        self.n = 0\n    def add(self, k):\n        self.n += k\n"
                + "c = C()\nfor i in range(100000):\n    c.add(i)\nprint(c.n)\n", "4999950000\n" },
        { "list appends", "l = []\nfor i in range(100000):\n    l.append(i)\nprint(len(l), l[-1])\n", "100000 99999\n" },
        { "string building", "parts = []\nfor i in range(100000):\n    parts.append(str(i % 10))\ns = ''.join(parts)\n"
                + "t = ''\nfor i in range(20000):\n    t += 'x'\nprint(len(s), len(t))\n", "100000 20000\n" },
        { "dict lookups", "d = {}\nfor i in range(1000):\n    d['k' + str(i)] = i\nt = 0\nfor i in range(100000):\n"
                + "    t += d['k' + str(i % 1000)]\nprint(t)\n", "49950000\n" },
        { "float maths", "x = 0.0\nfor i in range(100000):\n    x += i * 0.5\nprint(x)\n", "2499975000.0\n" },
        { "comprehensions", "print(sum([x * x for x in range(100000) if x % 2]))\n", "166666666650000\n" },
    };

    private static long time(String source, String expected, int copies) {
        var programs = new ArrayList<PyHarness.Program>();
        for (var i = 0; i < copies; i++) programs.add(new PyHarness.Program("run" + i, source));
        var start = System.nanoTime();
        var outputs = PyHarness.runBatch("bench.py", programs, "");
        var ms = (System.nanoTime() - start) / 1_000_000;
        for (var output : outputs.values()) {
            assertEquals("", output.errors());
            assertEquals(expected, output.output());
        }
        return ms;
    }

    @Test
    void benchmarks() {
        time("print(1)\n", "1\n", 2);
        var timings = new LinkedHashMap<String, Long>();
        for (var bench : BENCHMARKS) {
            long once = Long.MAX_VALUE;
            long twice = Long.MAX_VALUE;
            for (var i = 0; i < 2; i++) {
                once = Math.min(once, time(bench[1], bench[2], 1));
                twice = Math.min(twice, time(bench[1], bench[2], 2));
            }
            timings.put(bench[0], Math.max(0, twice - once));
        }
        var report = new StringBuilder("Python performance (100k iterations, ms, without starting the runtime):\n");
        timings.forEach((name, ms) -> report.append("  ").append(name).append(": ").append(ms).append('\n'));
        System.out.println(report);
        timings.forEach((name, ms) -> assertTrue(ms < 15_000, name + " took " + ms + " ms"));
    }
}
