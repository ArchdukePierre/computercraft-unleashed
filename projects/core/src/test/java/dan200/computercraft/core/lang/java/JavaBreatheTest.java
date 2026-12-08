// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.LuaHarness;
import dan200.computercraft.core.lang.managed.BreatheHarness;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JavaBreatheTest {
    private static String program(String members, String body) {
        return """
            import java.util.*;
            import java.util.stream.*;

            public class Main {
            """ + members + """

                public static void main(String[] args) throws Exception {
            """ + body + """
                }
            }
            """;
    }

    private static BreatheHarness.Result breathe(String source, String resumeWith) {
        var result = JavaTestSupport.compile(source);
        var lua = result.lua();
        assertNotNull(lua, () -> LuaHarness.describe(result.diagnostics()));
        return BreatheHarness.run(lua, JavaTestSupport.CHUNK, resumeWith);
    }

    private static void yieldsAndPrints(String source, String expected) {
        var r = breathe(source, "lang_breathe");
        assertNull(r.error(), () -> r.output() + r.errors() + r.error());
        assertEquals(expected, r.output());
        assertEquals(expected + "--- stderr ---\n", JavaTestSupport.run(source));
        assertTrue(r.yields() >= 1, "yields: " + r.yields());
        assertEquals(r.yields(), r.queued(), "every yield is a breath");
    }

    @Test
    public void whileLoops() {
        yieldsAndPrints(program("", """
            long sum = 0;
            int i = 0;
            while (i < 20000) { sum += i; i++; }
            int j = 0;
            do { j += 2; } while (j < 10000);
            System.out.println(sum + " " + j);
            """), "199990000 10000\n");
    }

    @Test
    public void forLoops() {
        yieldsAndPrints(program("", """
            long sum = 0;
            for (int i = 0; i < 30000; i++) sum += i % 7;
            for (int i = 10000; i > 0; i -= 3) sum -= 1;
            int[] a = new int[5000];
            for (int i = 0; i < a.length; i++) a[i] = i;
            for (int x : a) sum += x;
            System.out.println(sum);
            """), "12584161\n");
    }

    @Test
    public void recursion() {
        yieldsAndPrints(program("static int fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }", """
            System.out.println(fib(18));
            """), "2584\n");
    }

    @Test
    public void collectionsAndStreams() {
        yieldsAndPrints(program("", """
            var list = new ArrayList<Integer>();
            for (int i = 0; i < 6000; i++) list.add(i * 7919 % 6000);
            long sum = 0;
            for (int x : list) sum += x;
            list.sort((p, q) -> q.compareTo(p));
            long total = IntStream.range(0, 10000).mapToLong(x -> x).sum();
            int[] prims = new int[6000];
            for (int i = 0; i < prims.length; i++) prims[i] = (i * 7919) % 6000;
            Arrays.sort(prims);
            System.out.println(sum + " " + list.get(0) + " " + list.get(5999) + " " + total + " " + prims[5999]);
            """), "17997000 5999 0 49995000 5999\n");
    }

    @Test
    public void threadsPassYieldsThrough() {
        yieldsAndPrints(program("", """
            long[] result = new long[1];
            Thread t = new Thread(() -> {
                long s = 0;
                for (int i = 0; i < 20000; i++) s += i;
                result[0] = s;
            });
            t.start();
            t.join();
            System.out.println(result[0]);
            """), "199990000\n");
    }

    @Test
    public void tryAndFinallyPassYieldsThrough() {
        yieldsAndPrints(program("", """
            long sum = 0;
            try {
                for (int i = 0; i < 10000; i++) {
                    try { sum += i; } finally { sum += 1; }
                }
            } catch (Exception e) {
                System.out.println("caught " + e);
            } finally {
                System.out.println("finally");
            }
            System.out.println(sum);
            """), "finally\n50005000\n");
    }

    @Test
    public void terminatingIsNotCaughtButFinallyRuns() {
        var r = breathe(program("", """
            int i = 0;
            try {
                try {
                    while (i >= 0) i = (i + 1) % 1000;
                } catch (Throwable t) {
                    System.out.println("caught throwable");
                }
            } catch (Exception e) {
                System.out.println("caught " + e);
            } finally {
                System.out.println("finally");
            }
            System.out.println("after");
            """), "terminate");
        assertEquals("finally\n", r.output());
        assertEquals("Terminated", r.error());
    }

    @Test
    public void corpusOutputIsUnchanged() {
        for (var name : new String[]{ "j032_recursion", "j033_sorting_algos" }) {
            var path = JavaTestSupport.resources("programs").resolve(name + ".java");
            var source = JavaTestSupport.read(path);
            var expected = JavaTestSupport.read(JavaTestSupport.sibling(path, ".expected"));
            var result = JavaTestSupport.compile(source);
            var lua = result.lua();
            assertNotNull(lua, name);
            var r = BreatheHarness.run(lua, JavaTestSupport.CHUNK, "lang_breathe");
            assertNull(r.error(), () -> name + ": " + r.error());
            assertEquals(expected, r.output() + "--- stderr ---\n" + r.errors(), name);
        }
    }
}
