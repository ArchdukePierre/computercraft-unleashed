// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JavaPerformanceTest {
    private static final long LIMIT_MS = 15_000;

    private static void time(String name, String body, String expected) {
        var source = "import java.util.*;\n\npublic class Main {\n" + body + "\n}\n";
        var result = JavaTestSupport.compile(source);
        var lua = result.lua();
        assertNotNull(lua, () -> LuaHarness.describe(result.diagnostics()));
        var start = System.nanoTime();
        var run = LuaHarness.run(lua, JavaTestSupport.CHUNK);
        var ms = (System.nanoTime() - start) / 1_000_000;
        assertNull(run.error(), run::all);
        assertEquals(expected, run.output());
        System.out.println("[java perf] " + name + ": " + ms + " ms");
        assertTrue(ms < LIMIT_MS, name + " took " + ms + " ms");
    }

    @Test
    public void integerMaths() {
        time("int maths", """
            public static void main(String[] args) {
                int total = 0;
                for (int i = 0; i < 100000; i++) total += i * 7 % 13 - (i >> 2) + (i & 15);
                System.out.println(total);
            }
            """, expectedIntMaths() + "\n");
    }

    private static String expectedIntMaths() {
        var total = 0;
        for (var i = 0; i < 100000; i++) total += i * 7 % 13 - (i >> 2) + (i & 15);
        return Integer.toString(total);
    }

    @Test
    public void methodCalls() {
        time("static and virtual calls", """
            interface Shape { int area(); }
            record Sq(int s) implements Shape { public int area() { return s * s; } }
            static int twice(int x) { return x + x; }

            public static void main(String[] args) {
                int total = 0;
                Shape sq = new Sq(3);
                for (int i = 0; i < 100000; i++) total += twice(i) + sq.area();
                System.out.println(total);
            }
            """, "1410865408\n");
    }

    @Test
    public void listAppends() {
        time("ArrayList add and get", """
            public static void main(String[] args) {
                List<Integer> list = new ArrayList<>();
                for (int i = 0; i < 100000; i++) list.add(i);
                long sum = 0;
                for (int i = 0; i < list.size(); i++) sum += list.get(i);
                System.out.println(list.size() + " " + sum);
            }
            """, "100000 4999950000\n");
    }

    @Test
    public void stringBuilding() {
        time("StringBuilder append", """
            public static void main(String[] args) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 100000; i++) sb.append((char) ('a' + i % 26));
                String s = sb.toString();
                System.out.println(s.length() + " " + s.substring(0, 5) + " " + s.charAt(99999));
            }
            """, "100000 abcde d\n");
    }

    @Test
    public void mapLookups() {
        time("HashMap put and get", """
            public static void main(String[] args) {
                Map<Integer, Integer> map = new HashMap<>();
                for (int i = 0; i < 10000; i++) map.put(i, i * 2);
                long sum = 0;
                for (int i = 0; i < 100000; i++) sum += map.get(i % 10000);
                Map<String, Integer> words = new HashMap<>();
                for (int i = 0; i < 20000; i++) words.merge("w" + (i % 100), 1, Integer::sum);
                System.out.println(sum + " " + words.get("w7"));
            }
            """, "999900000 200\n");
    }

    @Test
    public void doublesAndLongs() {
        time("double and long maths", """
            public static void main(String[] args) {
                double d = 0;
                long l = 1;
                for (int i = 1; i <= 100000; i++) {
                    d += Math.sqrt(i);
                    l = (l * 31 + i) % 1000000007L;
                }
                System.out.printf("%.3f %d%n", d, l);
            }
            """, String.format("%.3f %d", sqrtSum(), longHash()) + "\n");
    }

    private static double sqrtSum() {
        double d = 0;
        for (var i = 1; i <= 100000; i++) d += Math.sqrt(i);
        return d;
    }

    private static long longHash() {
        long l = 1;
        for (var i = 1; i <= 100000; i++) l = (l * 31 + i) % 1000000007L;
        return l;
    }
}
