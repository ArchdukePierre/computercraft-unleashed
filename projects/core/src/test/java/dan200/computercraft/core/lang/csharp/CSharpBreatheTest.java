// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.LuaHarness;
import dan200.computercraft.core.lang.managed.BreatheHarness;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CSharpBreatheTest {
    private static String program(String members, String body) {
        return """
            using System;
            using System.Collections.Generic;
            using System.Linq;

            class Program
            {
            """ + members + """

                static void Main()
                {
            """ + body + """
                }
            }
            """;
    }

    private static BreatheHarness.Result breathe(String source, String resumeWith) {
        var result = CSharpTestSupport.compile(source);
        var lua = result.lua();
        assertNotNull(lua, () -> LuaHarness.describe(result.diagnostics()));
        return BreatheHarness.run(lua, CSharpTestSupport.CHUNK, resumeWith);
    }

    private static void yieldsAndPrints(String source, String expected) {
        var r = breathe(source, "lang_breathe");
        assertNull(r.error(), () -> r.output() + r.errors() + r.error());
        assertEquals(expected, r.output());
        assertEquals(expected, CSharpTestSupport.run(source).replace("--- stderr ---\n", ""));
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
            Console.WriteLine(sum + " " + j);
            """), "199990000 10000\n");
    }

    @Test
    public void forLoops() {
        yieldsAndPrints(program("", """
            long sum = 0;
            for (int i = 0; i < 30000; i++) sum += i % 7;
            for (int i = 10000; i > 0; i -= 3) sum -= 1;
            int[] a = new int[5000];
            for (int i = 0; i < a.Length; i++) a[i] = i;
            foreach (var x in a) sum += x;
            Console.WriteLine(sum);
            """), "12584161\n");
    }

    @Test
    public void recursion() {
        yieldsAndPrints(program("static int Fib(int n) => n < 2 ? n : Fib(n - 1) + Fib(n - 2);", """
            Console.WriteLine(Fib(18));
            """), "2584\n");
    }

    @Test
    public void collectionsAndLinq() {
        yieldsAndPrints(program("", """
            var list = new List<int>();
            for (int i = 0; i < 6000; i++) list.Add(i * 7919 % 6000);
            long sum = 0;
            foreach (var x in list) sum += x;
            list.Sort((p, q) => q.CompareTo(p));
            var total = Enumerable.Range(0, 10000).Select(x => (long)x).Sum();
            Console.WriteLine(sum + " " + list[0] + " " + list[5999] + " " + total);
            """), "17997000 5999 0 49995000\n");
    }

    @Test
    public void iteratorsPassYieldsThrough() {
        yieldsAndPrints(program("""
            static IEnumerable<int> Numbers(int n)
            {
                for (int i = 0; i < n; i++) yield return i;
            }
            """, """
            long sum = 0;
            foreach (var x in Numbers(10000)) sum += x;
            Console.WriteLine(sum);
            """), "49995000\n");
    }

    @Test
    public void tryAndFinallyPassYieldsThrough() {
        yieldsAndPrints(program("", """
            long sum = 0;
            try
            {
                for (int i = 0; i < 10000; i++)
                {
                    try { sum += i; }
                    finally { sum += 1; }
                }
            }
            catch (Exception e) { Console.WriteLine("caught " + e.Message); }
            finally { Console.WriteLine("finally"); }
            Console.WriteLine(sum);
            """), "finally\n50005000\n");
    }

    @Test
    public void terminatingIsNotCaughtButFinallyRuns() {
        var r = breathe(program("", """
            int i = 0;
            try
            {
                try { while (true) i++; }
                catch { Console.WriteLine("plain catch"); }
            }
            catch (Exception e) { Console.WriteLine("caught " + e.Message); }
            finally { Console.WriteLine("finally"); }
            Console.WriteLine("after");
            """), "terminate");
        assertEquals("finally\n", r.output());
        assertEquals("Terminated", r.error());
    }

    @Test
    public void corpusOutputIsUnchanged() {
        for (var name : new String[]{ "c032_algorithms", "c036_more_collections" }) {
            var path = CSharpTestSupport.resources("programs").resolve(name + ".cs");
            var source = CSharpTestSupport.read(path);
            var expected = CSharpTestSupport.read(CSharpTestSupport.sibling(path, ".expected"));
            var r = breathe(source, "lang_breathe");
            assertNull(r.error(), () -> name + ": " + r.error());
            assertEquals(expected, r.output() + "--- stderr ---\n" + r.errors(), name);
        }
    }
}
