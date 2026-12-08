// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CSharpPerformanceTest {
    private static final long LIMIT_MS = 15_000;

    private static void time(String name, String body, String expected) {
        var source = "using System;\nusing System.Collections.Generic;\nusing System.Linq;\nusing System.Text;\n\nclass Program\n{\n" + body + "\n}\n";
        var result = CSharpTestSupport.compile(source);
        var lua = result.lua();
        assertNotNull(lua, () -> LuaHarness.describe(result.diagnostics()));
        var start = System.nanoTime();
        var run = LuaHarness.run(lua, CSharpTestSupport.CHUNK);
        var ms = (System.nanoTime() - start) / 1_000_000;
        assertNull(run.error(), run::all);
        assertEquals(expected, run.output());
        System.out.println("[csharp perf] " + name + ": " + ms + " ms");
        assertTrue(ms < LIMIT_MS, name + " took " + ms + " ms");
    }

    @Test
    public void integerMaths() {
        var total = 0;
        for (var i = 0; i < 100000; i++) total += i * 7 % 13 - (i >> 2) + (i & 15);
        time("int maths", """
            static void Main()
            {
                int total = 0;
                for (int i = 0; i < 100000; i++) total += i * 7 % 13 - (i >> 2) + (i & 15);
                Console.WriteLine(total);
            }
            """, total + "\n");
    }

    @Test
    public void methodCalls() {
        time("static and virtual calls", """
            interface IShape { int Area(); }
            record Sq(int S) : IShape { public int Area() => S * S; }
            static int Twice(int x) => x + x;

            static void Main()
            {
                int total = 0;
                IShape sq = new Sq(3);
                for (int i = 0; i < 100000; i++) total += Twice(i) + sq.Area();
                Console.WriteLine(total);
            }
            """, "1410865408\n");
    }

    @Test
    public void listAppends() {
        time("List add and index", """
            static void Main()
            {
                var list = new List<int>();
                for (int i = 0; i < 100000; i++) list.Add(i);
                long sum = 0;
                for (int i = 0; i < list.Count; i++) sum += list[i];
                Console.WriteLine(list.Count + " " + sum);
            }
            """, "100000 4999950000\n");
    }

    @Test
    public void dictionaryCounts() {
        time("Dictionary updates", """
            static void Main()
            {
                var counts = new Dictionary<int, int>();
                for (int i = 0; i < 100000; i++)
                {
                    int k = i % 1000;
                    counts[k] = counts.GetValueOrDefault(k) + 1;
                }
                Console.WriteLine(counts.Count + " " + counts[7]);
            }
            """, "1000 100\n");
    }

    @Test
    public void stringBuilding() {
        time("StringBuilder appends", """
            static void Main()
            {
                var sb = new StringBuilder();
                for (int i = 0; i < 100000; i++) sb.Append(i % 10);
                Console.WriteLine(sb.Length + " " + sb.ToString().Substring(0, 12));
            }
            """, "100000 012345678901\n");
    }

    @Test
    public void linqPipeline() {
        time("LINQ over 100000 items", """
            static void Main()
            {
                var total = Enumerable.Range(0, 100000).Where(x => x % 3 == 0).Select(x => (long)x * 2).Sum();
                Console.WriteLine(total);
            }
            """, "3333366666\n");
    }
}
