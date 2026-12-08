// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.c;

import dan200.computercraft.core.lang.cfamily.CFamilyTesting;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ResourceLock(CFamilyTesting.LOCK)
public class CBreatheTest {
    private static final String PROGRAM = """
        #include <stdio.h>
        #include <string.h>
        static int work(int n) { return n % 7; }
        static long fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
        static char big[200000];
        int main(void) {
            long total = 0;
            for (int i = 0; i < 50000; i++) total += work(i);
            int j = 0;
            while (j < 30000) {
                total += j & 3;
                j++;
            }
            do {
                j--;
            } while (j > 0);
            memset(big, 'x', sizeof big - 1);
            printf("%ld %ld %zu\\n", total, fib(16), strlen(big));
            return 0;
        }
        """;

    @Test
    public void longLoopsYield() {
        var plain = CFamilyTesting.run("c", "loops.c", PROGRAM);
        assertNull(plain.error(), "plain run");
        var yielding = CFamilyTesting.runYielding("c", "loops.c", PROGRAM, "lang_breathe");
        assertNull(yielding.error(), "yielding run");
        var counts = CFamilyTesting.yieldCounts(yielding.output());
        assertEquals(plain.output(), counts.output(), "output");
        assertTrue(counts.yields() >= 1, "yields: " + counts);
        assertTrue(counts.queued() >= 1, "queued: " + counts);
    }
}
