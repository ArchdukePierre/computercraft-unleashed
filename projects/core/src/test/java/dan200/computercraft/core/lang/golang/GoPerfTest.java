// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
public class GoPerfTest {
    private static final Logger LOG = LoggerFactory.getLogger(GoPerfTest.class);
    private static final long LIMIT_MS = 15_000;

    private static void timed(String name, String body, String expected) {
        var source = """
            package main

            import (
                "fmt"
                "strings"
            )

            type counter struct{ n int }

            func (c *counter) add(k int) { c.n += k }

            type shape interface{ area() int }
            type sq struct{ s int }

            func (q sq) area() int { return q.s * q.s }

            func square(x int) int { return x * x }

            var _ = strings.Repeat

            func main() {
            """ + body + "\n}\n";
        var result = new GoCompiler().compile(source, "@/perf.go");
        var lua = Objects.requireNonNull(result.lua(), () -> LuaHarness.describe(result.diagnostics()));
        LuaHarness.run(lua, "@/perf.go");
        var start = System.nanoTime();
        var run = LuaHarness.run(lua, "@/perf.go");
        var ms = (System.nanoTime() - start) / 1_000_000;
        LOG.info("go perf {}: {} ms", name, ms);
        assertEquals(expected, run.all());
        assertTrue(ms < LIMIT_MS, name + " took " + ms + " ms");
    }

    @Test
    public void integerMaths() {
        timed("integer maths", """
                total := 0
                for i := 0; i < 100000; i++ {
                    total += i * i % 7
                }
                fmt.Println(total)
            """, "199999\n");
    }

    @Test
    public void functionCalls() {
        timed("function calls", """
                total := 0
                for i := 0; i < 100000; i++ {
                    total += square(i & 15)
                }
                fmt.Println(total)
            """, "7750000\n");
    }

    @Test
    public void methodCalls() {
        timed("method calls", """
                c := &counter{}
                for i := 0; i < 100000; i++ {
                    c.add(i & 3)
                }
                fmt.Println(c.n)
            """, "150000\n");
    }

    @Test
    public void interfaceCalls() {
        timed("interface calls", """
                var s shape = sq{3}
                total := 0
                for i := 0; i < 100000; i++ {
                    total += s.area()
                }
                fmt.Println(total)
            """, "900000\n");
    }

    @Test
    public void sliceAppends() {
        timed("slice appends", """
                var xs []int
                for i := 0; i < 100000; i++ {
                    xs = append(xs, i)
                }
                fmt.Println(len(xs), xs[99999])
            """, "100000 99999\n");
    }

    @Test
    public void stringBuilding() {
        timed("string building", """
                var b strings.Builder
                for i := 0; i < 100000; i++ {
                    b.WriteString("ab")
                }
                fmt.Println(b.Len())
            """, "200000\n");
    }

    @Test
    public void mapLookups() {
        timed("map lookups", """
                m := map[int]int{}
                for i := 0; i < 1000; i++ {
                    m[i] = i * 2
                }
                total := 0
                for i := 0; i < 100000; i++ {
                    total += m[i%1000]
                }
                fmt.Println(total)
            """, "99900000\n");
    }

    @Test
    public void stringKeyMap() {
        timed("string key map", """
                words := []string{"alpha", "beta", "gamma", "delta"}
                counts := map[string]int{}
                for i := 0; i < 100000; i++ {
                    counts[words[i%4]]++
                }
                fmt.Println(counts)
            """, "map[alpha:25000 beta:25000 delta:25000 gamma:25000]\n");
    }

    @Test
    public void channels() {
        timed("channel messages", """
                ch := make(chan int)
                done := make(chan int)
                go func() {
                    total := 0
                    for v := range ch {
                        total += v
                    }
                    done <- total
                }()
                for i := 0; i < 10000; i++ {
                    ch <- i
                }
                close(ch)
                fmt.Println(<-done)
            """, "49995000\n");
    }
}
