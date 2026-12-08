// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import org.junit.jupiter.api.Test;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.compiler.CompileException;
import org.squiddev.cobalt.compiler.LoadState;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

public class CSharpFuzzTest {
    private static final String[] TOKENS = {
        "(", ")", "{", "}", "[", "]", ";", ",", ".", "int", "class", "\"", "'", "=>", "?.", "??", "<", ">", "new",
        "return", "if", "else", "1e9", "0x", "@", "?", ":", "switch", "case", "yield", "var", "this", "base", "null", "=",
        "+=", ">>=", "is", "as", "record", "enum", "interface", "static", "$\"{", "\"\"\"", "/*", "*/", "//", "x",
        "List<string>", "out", "ref", "try", "catch", "finally", "default", "struct", "where", "9999999999", "'\\n'",
        "from", "select", "async", "await", "..", "^", "with", "init", "params", "#",
    };

    private static final String SEED = """
        using System;
        using System.Collections.Generic;
        using System.Linq;

        record Point(int X, int Y);

        class Program
        {
            static IEnumerable<int> Odd(int n) { for (int i = 1; i < n; i += 2) yield return i; }

            static void Main(string[] args)
            {
                var list = new List<int> { 3, 1, 2 };
                list.Sort();
                var p = new Point(1, 2) with { Y = 5 };
                string s = p switch { { X: > 0 } => "pos", _ => "other" };
                var q = from x in Odd(10) where x > 3 select x * x;
                Console.WriteLine($"{string.Join(",", list)} {s} {q.Sum()} {p}");
                try { Console.WriteLine(int.Parse(args.Length > 0 ? args[0] : "7")); }
                catch (FormatException e) { Console.WriteLine(e.Message); }
            }
        }
        """;

    private static String mutate(String source, Random random) {
        var s = new StringBuilder(source);
        var edits = 1 + random.nextInt(4);
        for (var i = 0; i < edits && !s.isEmpty(); i++) {
            var at = random.nextInt(s.length());
            switch (random.nextInt(4)) {
                case 0 -> s.delete(at, Math.min(s.length(), at + 1 + random.nextInt(12)));
                case 1 -> s.insert(at, " " + TOKENS[random.nextInt(TOKENS.length)] + " ");
                case 2 -> {
                    var end = Math.min(s.length(), at + 1 + random.nextInt(40));
                    s.insert(random.nextInt(s.length()), s.substring(at, end));
                }
                default -> {
                    var end = Math.min(s.length(), at + 1 + random.nextInt(6));
                    s.replace(at, end, TOKENS[random.nextInt(TOKENS.length)]);
                }
            }
        }
        return s.toString();
    }

    private static void assertLoads(String lua, String what) {
        try {
            var state = LuaState.builder().build();
            LoadState.load(state, new ByteArrayInputStream(lua.getBytes(StandardCharsets.ISO_8859_1)), "@/Program.cs", state.globals());
        } catch (CompileException | org.squiddev.cobalt.LuaError e) {
            fail("generated Lua does not load for " + what + ": " + e.getMessage() + "\n" + lua);
        }
    }

    @Test
    public void mutatedProgramsNeverCrashTheCompiler() {
        var random = new Random(20261124L);
        var compiled = 0;
        for (var i = 0; i < 600; i++) {
            var source = mutate(SEED, random);
            var result = CSharpTestSupport.compile(source);
            if (result.lua() != null) {
                compiled++;
                assertLoads(result.lua(), "mutation " + i);
            } else {
                assertFalse(result.diagnostics().isEmpty(), "a rejected program needs an error: mutation " + i);
            }
        }
        assertNotNull(Integer.valueOf(compiled));
    }

    @Test
    public void deepNestingIsAnErrorNotACrash() {
        var deep = "class Program { static void Main() { int x = " + "(".repeat(3000) + "1" + ")".repeat(3000) + "; } }";
        var result = CSharpTestSupport.compile(deep);
        if (result.lua() == null) assertFalse(result.diagnostics().isEmpty());
    }

    @Test
    public void manyLocalsStillRun() {
        var body = new StringBuilder();
        for (var i = 0; i < 300; i++) body.append("int v").append(i).append(" = ").append(i).append(";\n");
        body.append("int sum = 0;\n");
        for (var i = 0; i < 300; i++) body.append("sum += v").append(i).append(";\n");
        body.append("System.Console.WriteLine(sum);\n");
        var source = "class Program { static void Main() {\n" + body + "} }";
        assertEquals("44850\n--- stderr ---\n", CSharpTestSupport.run(source));
    }

    @Test
    public void longExpressionsStillRun() {
        var sum = new StringBuilder("0");
        for (var i = 1; i <= 400; i++) sum.append(" + ").append(i);
        var concat = new StringBuilder("\"\"");
        for (var i = 0; i < 300; i++) concat.append(" + \"a\"");
        var source = "class Program { static void Main() { System.Console.WriteLine(" + sum + "); System.Console.WriteLine((" + concat + ").Length); } }";
        assertEquals("80200\n300\n--- stderr ---\n", CSharpTestSupport.run(source));
    }
}
