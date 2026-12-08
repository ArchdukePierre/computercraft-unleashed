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

public class JavaRuntimeTest {
    private static LuaHarness.Result run(String source, String... input) {
        var result = JavaTestSupport.compile(source);
        var lua = result.lua();
        assertNotNull(lua, () -> LuaHarness.describe(result.diagnostics()));
        return LuaHarness.run(lua, JavaTestSupport.CHUNK, input);
    }

    private static String main(String body) {
        return "import cc.*;\nimport java.util.*;\n\npublic class Main {\n    public static void main(String[] args) throws Exception {\n" + body + "\n    }\n}\n";
    }

    @Test
    public void terminatedIsNotCaughtButFinallyRuns() {
        var r = run(main("""
            try {
                Lua.call("error", "Terminated", 0);
            } catch (Throwable t) {
                System.out.println("caught " + t);
            } finally {
                System.out.println("finally");
            }
            System.out.println("after");
            """));
        assertEquals("finally\n", r.output());
        assertTrue(String.valueOf(r.error()).startsWith("Terminated"), r.error());
    }

    @Test
    public void tooLongWithoutYieldingIsNotCaught() {
        var r = run(main("""
            try {
                try {
                    Lua.call("error", "Too long without yielding", 0);
                } catch (Exception e) {
                    System.out.println("caught");
                }
            } finally {
                System.out.println("outer finally");
            }
            """));
        assertEquals("outer finally\n", r.output());
        assertTrue(String.valueOf(r.error()).contains("Too long without yielding"), r.error());
    }

    @Test
    public void terminatedPassesThroughThreads() {
        var r = run(main("""
            Thread t = new Thread(() -> Lua.call("error", "Terminated", 0));
            t.start();
            t.join();
            System.out.println("not reached");
            """));
        assertEquals("", r.output());
        assertTrue(String.valueOf(r.error()).startsWith("Terminated"), r.error());
    }

    @Test
    public void luaErrorsBecomeExceptions() {
        var r = run(main("""
            try {
                Lua.call("error", "boom", 0);
            } catch (LuaException e) {
                System.out.println("LuaException: " + e.getMessage());
            }
            """));
        assertEquals("LuaException: boom\n", r.output());
        assertNull(r.error());
    }

    @Test
    public void uncaughtExceptionsPrintAStackTrace() {
        var r = run("""
            public class Main {
                static int depth(int n) {
                    if (n == 0) throw new IllegalStateException("bottom");
                    return depth(n - 1) + 1;
                }

                public static void main(String[] args) {
                    System.out.println("start");
                    depth(2);
                }
            }
            """);
        assertEquals("start\n", r.output());
        assertEquals("""
            Exception in thread "main" java.lang.IllegalStateException: bottom
            \tat Main.depth(Main.java:3)
            \tat Main.depth(Main.java:4)
            \tat Main.depth(Main.java:4)
            \tat Main.main(Main.java:9)
            """, r.errors());
        assertNull(r.error());
    }

    @Test
    public void stackOverflowIsAnError() {
        var r = run("""
            public class Main {
                static int f(int n) { return f(n + 1) + 1; }

                public static void main(String[] args) {
                    try {
                        f(0);
                    } catch (StackOverflowError e) {
                        System.out.println("overflow caught");
                    }
                }
            }
            """);
        assertEquals("overflow caught\n", r.output());
    }

    @Test
    public void readsStandardInput() {
        var r = run("""
            import java.util.Scanner;

            public class Main {
                public static void main(String[] args) {
                    Scanner in = new Scanner(System.in);
                    String name = in.nextLine();
                    int a = in.nextInt(), b = in.nextInt();
                    System.out.println("Hi " + name + ", " + (a + b));
                    System.out.println(in.hasNext());
                }
            }
            """, "Ada", "3 4");
        assertEquals("Hi Ada, 7\nfalse\n", r.output());
    }

    @Test
    public void systemExitStopsTheProgram() {
        var r = run(main("""
            System.out.println("one");
            if (args.length == 0) System.exit(2);
            System.out.println("two");
            """));
        assertEquals("one\n", r.output());
        assertNull(r.error());
    }

    @Test
    public void errorsGoToStandardError() {
        var r = run(main("""
            System.err.println("bad thing");
            System.out.println("good thing");
            System.err.print("a");
            System.err.print("b\\n");
            """));
        assertEquals("good thing\n", r.output());
        assertEquals("bad thing\nab\n", r.errors());
    }

    @Test
    public void callsLuaFunctions() {
        var r = run(main("""
            Object[] r = Lua.call("string.rep", "ab", 3);
            System.out.println(r[0] + " " + r.length);
            Object[] two = Lua.call("string.find", "hello", "l+");
            System.out.println(two[0] + " " + two[1]);
            LuaObject str = Lua.object("string");
            System.out.println(str.call("upper", "shout")[0]);
            Object t = Lua.call("table.pack", 1, "x", true)[0];
            System.out.println(t);
            System.out.println(Lua.call("type", List.of(1, 2))[0]);
            Map<String, Object> m = new HashMap<>();
            m.put("k", 5);
            System.out.println(Lua.call("next", m)[0]);
            """));
        assertNull(r.error());
        assertEquals("ababab 1\n3 4\nSHOUT\n{1=1, 2=x, 3=true, n=3}\ntable\nk\n", r.output());
    }

    @Test
    public void staticStateDoesNotLeakBetweenRuns() {
        var source = """
            public class Main {
                static int count;

                public static void main(String[] args) {
                    count++;
                    System.out.println(count);
                }
            }
            """;
        assertEquals("1\n", run(source).output());
        assertEquals("1\n", run(source).output());
    }
}
