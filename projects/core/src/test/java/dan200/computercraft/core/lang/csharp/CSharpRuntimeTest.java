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

public class CSharpRuntimeTest {
    private static LuaHarness.Result run(String source, String... input) {
        var result = CSharpTestSupport.compile(source);
        var lua = result.lua();
        assertNotNull(lua, () -> LuaHarness.describe(result.diagnostics()));
        return LuaHarness.run(lua, CSharpTestSupport.CHUNK, input);
    }

    private static String main(String body) {
        return "using System;\nusing System.Collections.Generic;\nusing CC;\n\nclass Program\n{\n    static void Main(string[] args)\n    {\n" + body + "\n    }\n}\n";
    }

    @Test
    public void terminatedIsNotCaughtButFinallyRuns() {
        var r = run(main("""
            try
            {
                Lua.Call("error", "Terminated", 0);
            }
            catch (Exception e)
            {
                Console.WriteLine("caught " + e.Message);
            }
            finally
            {
                Console.WriteLine("finally");
            }
            Console.WriteLine("after");
            """));
        assertEquals("finally\n", r.output());
        assertTrue(String.valueOf(r.error()).startsWith("Terminated"), r.error());
    }

    @Test
    public void tooLongWithoutYieldingIsNotCaught() {
        var r = run(main("""
            try
            {
                try { Lua.Call("error", "Too long without yielding", 0); }
                catch (Exception) { Console.WriteLine("caught"); }
            }
            finally { Console.WriteLine("outer finally"); }
            """));
        assertEquals("outer finally\n", r.output());
        assertTrue(String.valueOf(r.error()).contains("Too long without yielding"), r.error());
    }

    @Test
    public void luaErrorsBecomeExceptions() {
        var r = run(main("""
            try { Lua.Call("error", "boom", 0); }
            catch (LuaException e) { Console.WriteLine("LuaException: " + e.Message); }
            """));
        assertEquals("LuaException: boom\n", r.output());
        assertNull(r.error());
    }

    @Test
    public void unhandledExceptionsPrintAStackTrace() {
        var r = run("""
            using System;

            class Program
            {
                static int Depth(int n)
                {
                    if (n == 0) throw new InvalidOperationException("bottom");
                    return Depth(n - 1) + 1;
                }

                static void Main()
                {
                    Console.WriteLine("start");
                    Depth(2);
                }
            }
            """);
        assertEquals("start\n", r.output());
        assertEquals("""
            Unhandled exception. System.InvalidOperationException: bottom
               at Program.Depth(Int32 n) in /Program.cs:line 7
               at Program.Depth(Int32 n) in /Program.cs:line 8
               at Program.Depth(Int32 n) in /Program.cs:line 8
               at Program.Main() in /Program.cs:line 14
            """, r.errors());
        assertNull(r.error());
    }

    @Test
    public void caughtTracesStopAtTheCatch() {
        var r = run("""
            using System;

            class Program
            {
                static void Fail() => throw new Exception("x");

                static void Catcher()
                {
                    try { Fail(); }
                    catch (Exception e) { Console.WriteLine(e.StackTrace); }
                }

                static void Main() => Catcher();
            }
            """);
        assertEquals("   at Program.Fail() in /Program.cs:line 5\n   at Program.Catcher() in /Program.cs:line 9\n", r.output());
    }

    @Test
    public void readsInputLines() {
        var r = run(main("""
            string? line;
            int total = 0;
            while ((line = Console.ReadLine()) != null) total += int.Parse(line);
            Console.WriteLine(total);
            """), "1", "2", "39");
        assertEquals("42\n", r.output());
    }

    @Test
    public void environmentExitStopsTheProgram() {
        var r = run(main("""
            Console.WriteLine("one");
            try { Environment.Exit(3); }
            finally { Console.WriteLine("not run"); }
            Console.WriteLine("two");
            """));
        assertEquals("one\n", r.output());
        assertNull(r.error());
    }

    @Test
    public void errorGoesToStandardError() {
        var r = run(main("""
            Console.Error.WriteLine("problem");
            Console.WriteLine("fine");
            """));
        assertEquals("fine\n", r.output());
        assertEquals("problem\n", r.errors());
    }

    @Test
    public void callsLuaAndConvertsValues() {
        var r = run(main("""
            object[] parts = Lua.Call("string.rep", "ab", 3);
            Console.WriteLine(parts[0]);
            object[] two = Lua.Call("math.max", 3, 4.5);
            Console.WriteLine(two[0]);
            var list = new List<object> { 1, "x", true };
            object packed = Lua.CallOne("table.pack", list);
            Console.WriteLine(packed is Dictionary<object, object> ? "table" : packed?.GetType().Name);
            Console.WriteLine(Lua.CallOne("type", list));
            """));
        assertEquals("ababab\n4.5\ntable\ntable\n", r.output());
        assertNull(r.error());
    }

    @Test
    public void staticStateIsFreshEachRun() {
        var source = """
            using System;
            class Program
            {
                static int counter;
                static void Main() { counter++; Console.WriteLine(counter); }
            }
            """;
        assertEquals("1\n", run(source).output());
        assertEquals("1\n", run(source).output());
    }
}
