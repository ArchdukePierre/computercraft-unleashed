// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.Diagnostic;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CSharpAdversarialTest {
    private static List<Diagnostic> problems(String source) {
        return CSharpTestSupport.compile(source).diagnostics();
    }

    @Test
    public void loopLeftByBreakIsNotUnreachable() {
        assertEquals(List.of(), problems("int t = 5;\nwhile (true)\n{\n    if (t == 5) break;\n}\nConsole.WriteLine(\"after\");\n"));
        assertEquals(List.of(), problems("int t = 5;\nwhile (true)\n{\n    t++;\n    if (t > 9) { break; }\n}\nConsole.WriteLine(t);\n"));
        assertEquals(List.of(), problems("int t = 5;\ndo\n{\n    if (t++ > 7) continue;\n} while (t < 10);\nConsole.WriteLine(t);\n"));
        assertEquals(List.of(), problems("static int F(int x)\n{\n    for (;;)\n    {\n        if (x > 3) break;\n        x++;\n    }\n    return x;\n}\nConsole.WriteLine(F(1));\n"));
    }

    @Test
    public void endlessLoopStillWarns() {
        var found = problems("while (true) { }\nConsole.WriteLine(\"never\");\n");
        assertTrue(found.stream().anyMatch(d -> !d.isError() && d.message().contains("CS0162")), found.toString());
    }

    @Test
    public void hoistedLocalsBecomeAssignments() {
        var names = new java.util.LinkedHashSet<String>();
        var lua = CsGen.predeclareLocals("local a = 1; local b, c = f(); local d; x = function() local e = 2 end "
            + "do local g = 3 end while y do local h = 4 end local s = \"local q = 1\"", names);
        assertEquals("a = 1; b, c = f(); ; x = function() local e = 2 end do local g = 3 end while y do local h = 4 end s = \"local q = 1\"", lua);
        assertEquals(List.of("a", "b", "c", "d", "s"), List.copyOf(names));
    }
}
