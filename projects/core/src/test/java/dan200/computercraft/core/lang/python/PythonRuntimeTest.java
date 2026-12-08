// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PythonRuntimeTest {
    private static LuaHarness.Result runWith(String driver, String source) {
        return PyHarness.run("/test.py", Map.of("/test.py", source), List.of(), driver);
    }

    private record Breathing(String output, String errors, int breaths, List<String> queued) {
    }

    private static Breathing breathing(LuaHarness.Result result) {
        var errors = result.errors();
        var at = errors.lastIndexOf("\u0001breaths ");
        assertTrue(at >= 0, errors);
        var parts = errors.substring(at + 9).trim().split(" ", -1);
        var queued = parts.length > 1 && !parts[1].isEmpty() ? List.of(parts[1].split(",", -1)) : List.<String>of();
        return new Breathing(result.output(), errors.substring(0, at), Integer.parseInt(parts[0]), queued);
    }

    @Test
    void longLoopsYieldToTheComputer() {
        var source = """
            t = 0
            for i in range(50000):
                t += i
            print(t)
            """;
        var result = PyHarness.runBreathing(source, "lang_breathe");
        assertNull(result.error(), result.errors());
        var seen = breathing(result);
        assertEquals("1249975000\n", seen.output());
        assertEquals("", seen.errors());
        assertTrue(seen.breaths() >= 1, "the loop never yielded");
        assertEquals("lang_breathe", seen.queued().get(0));
        assertEquals("probe", seen.queued().get(1));
    }

    @Test
    void breathingPassesThroughGeneratorsTryAndWith() {
        var source = """
            import contextlib
            def numbers(n):
                for i in range(n):
                    yield i
            def depth(n):
                return 0 if n == 0 else 1 + depth(n - 1)
            def nested(n):
                try:
                    if n == 0:
                        return sum(x * 2 for x in numbers(20000))
                    return nested(n - 1)
                finally:
                    pass
            with contextlib.nullcontext():
                total = sum(range(30000))
            ordered = sorted(range(20000), key=lambda v: -v)
            print(nested(80), total, depth(500), ordered[:3], [k for k in range(10000) if k % 4999 == 0])
            """;
        var result = PyHarness.runBreathing(source, "lang_breathe");
        assertNull(result.error(), result.errors());
        var seen = breathing(result);
        assertEquals("399980000 449985000 500 [19999, 19998, 19997] [0, 4999, 9998]\n", seen.output());
        assertTrue(seen.breaths() >= 3, "only " + seen.breaths() + " breaths");
    }

    @Test
    void terminateWhileBreathingIsNotCaught() {
        var source = """
            try:
                try:
                    try:
                        while True:
                            pass
                    except:
                        print("caught by except:")
                except BaseException:
                    print("caught by except BaseException")
            finally:
                print("finally ran")
            print("not reached")
            """;
        var result = PyHarness.runBreathing(source, "terminate");
        var seen = breathing(result);
        assertEquals("finally ran\n", seen.output());
        assertTrue(seen.breaths() >= 1);
        assertTrue(String.valueOf(result.error()).startsWith("Terminated"), result.error());
    }

    @Test
    void terminateIsNotCaught() {
        var source = """
            try:
                input()
            except:
                print("caught by bare except")
            finally:
                print("finally ran")
            print("not reached")
            """;
        var result = runWith("read = function() error('Terminated', 0) end", source);
        assertEquals("finally ran\n", result.output());
        assertTrue(String.valueOf(result.error()).startsWith("Terminated"), result.error());
    }

    @Test
    void terminateIsNotCaughtByException() {
        var source = """
            def f():
                try:
                    input()
                except Exception:
                    print("caught by except Exception")
                finally:
                    print("inner finally")
            try:
                f()
            except BaseException:
                print("BaseException does not catch Ctrl+T")
            except KeyboardInterrupt as e:
                print("handler sees", type(e).__name__)
                raise
            """;
        var result = runWith("read = function() error('Terminated', 0) end", source);
        assertEquals("inner finally\nhandler sees KeyboardInterrupt\n", result.output());
        assertTrue(String.valueOf(result.error()).startsWith("Terminated"), result.error());
    }

    @Test
    void timeLimitIsNotCaught() {
        var source = """
            for i in range(3):
                try:
                    input()
                except BaseException:
                    print("caught")
                finally:
                    print("cleanup", i)
            """;
        var result = runWith("read = function() error('Too long without yielding', 0) end", source);
        assertEquals("cleanup 0\n", result.output());
        assertTrue(String.valueOf(result.error()).startsWith("Too long without yielding"), result.error());
    }

    @Test
    void withBlocksExitOnTerminate() {
        var source = """
            class Res:
                def __enter__(self):
                    return self
                def __exit__(self, *exc):
                    print("exit", exc[0].__name__)
                    return True
            with Res():
                input()
            print("after")
            """;
        var result = runWith("read = function() error('Terminated', 0) end", source);
        assertEquals("exit KeyboardInterrupt\n", result.output());
        assertTrue(String.valueOf(result.error()).startsWith("Terminated"), result.error());
    }

    @Test
    void foreignYieldsPassThroughGenerators() {
        var source = """
            import lua
            def ticks(n):
                for i in range(n):
                    reply = lua.call("coroutine.yield", i)
                    yield reply
            print(list(ticks(3)))
            try:
                print([lua.call("coroutine.yield", s) for s in "ab"])
            finally:
                print("done")
            """;
        var lua = "local runner = require 'cc.internal.python.runner'\n"
            + "local co = coroutine.create(function() return runner.run_source(" + PyHarness.luaQuote(source) + ", '/y.py', {}) end)\n"
            + "local ok, v = coroutine.resume(co)\n"
            + "while coroutine.status(co) ~= 'dead' do ok, v = coroutine.resume(co, 'got ' .. tostring(v)) end\n"
            + "assert(ok, v)\n";
        var result = LuaHarness.run(lua, "=yields");
        assertNull(result.error(), result.errors());
        assertEquals("['got 0', 'got 1', 'got 2']\n['got a', 'got b']\ndone\n", result.output());
    }

    @Test
    void importsOtherFiles() {
        var files = Map.of(
            "/main.py", "import helper\nfrom pkg import tools\nfrom pkg.tools import double as d\nprint(helper.greet('x'), tools.double(4), d(5))\n"
                + "print(helper.__name__, tools.__name__)\n",
            "/helper.py", "def greet(name):\n    return 'hello ' + name\n",
            "/pkg/__init__.py", "",
            "/pkg/tools.py", "def double(n):\n    return n * 2\n"
        );
        var result = PyHarness.run("/main.py", files, List.of(), "");
        assertNull(result.error(), result.errors());
        assertEquals("hello x 8 10\nhelper pkg.tools\n", result.output());
        assertEquals("", result.errors());
    }

    @Test
    void importErrorsPointAtTheImportedFile() {
        var files = Map.of("/main.py", "import broken\n", "/broken.py", "x = 1\ny = (\n");
        var result = PyHarness.run("/main.py", files, List.of(), "");
        assertTrue(result.errors().contains("File \"/broken.py\", line 2"), result.errors());
        assertTrue(result.errors().contains("SyntaxError: '(' was never closed"), result.errors());
    }

    @Test
    void argumentsAndInput() {
        var result = PyHarness.run("/test.py", Map.of("/test.py", "import sys\nprint(sys.argv)\nname = input('Name: ')\nprint('hi', name)\n"),
            List.of("one", "two"), "", "Steve");
        assertEquals("['/test.py', 'one', 'two']\nName: hi Steve\n", result.output());
    }

    @Test
    void luaEscapeHatch() {
        var source = """
            import lua
            print(lua.eval("1 + 2"), lua.call("string.rep", "ab", 2), lua.call("math.max", 3, 9))
            t = lua.eval("{ 1, 2, x = 'y' }")
            print(t[1], t["x"], len(t))
            print(lua.call("select", "#", 1, None, 3))
            print(lua.call("string.find", "hello", "ll"))
            """;
        var result = PyHarness.run(source);
        assertNull(result.error(), result.errors());
        assertEquals("3 abab 9\n1 y 3\n3\n(3, 4)\n", result.output());
    }

    @Test
    void luaCallersMayPassExtraArguments() {
        var source = """
            import lua
            call3 = lua.eval("function(f) return f(1, 2, 3) end")
            call0 = lua.eval("function(f) return f() end")
            def none():
                return "none"
            def one(a):
                return a
            def star(*a):
                return len(a)
            class C:
                def m(self, a):
                    return a * 10
            print(call3(none), call3(one), call3(star), call3(C().m), call3(lambda a, b=5: a + b))
            try:
                call0(one)
            except TypeError as e:
                print(e)
            """;
        var result = PyHarness.run(source);
        assertNull(result.error(), result.errors());
        assertEquals("none 1 3 10 3\none() missing 1 required positional argument: 'a'\n", result.output());
    }

    @Test
    void eventsAreAlwaysTuples() {
        var result = runWith("os.pullEvent = function() return 'redstone' end os.pullEventRaw = os.pullEvent", """
            from cc import os as ccos
            ev = ccos.pull_event()
            name, *params = ccos.pull_event_raw()
            print(repr(ev), name, params)
            """);
        assertNull(result.error(), result.errors());
        assertEquals("('redstone',) redstone []\n", result.output());
    }

    @Test
    void encodeAndDecodeUseTheirEncoding() {
        var result = PyHarness.run("""
            s = "caf\\xe9"
            b = s.encode()
            print(b, len(b), b.decode() == s, s.encode("latin-1"), bytes("\\xe9", "utf-8"), str(b"\\xc3\\xa9", "utf-8") == "\\xe9")
            try:
                b"\\xe9abc".decode()
            except UnicodeDecodeError as e:
                print(e)
            try:
                s.encode("ascii")
            except UnicodeEncodeError as e:
                print(e)
            print("\\xe9\\u20ac".encode("ascii", "backslashreplace"), b"a\\xe9".decode("utf-8", "backslashreplace"))
            import base64
            print(base64.b64encode("\\xe9".encode()), "\\u20ac".encode())
            """);
        assertNull(result.error(), result.errors());
        assertEquals("""
            b'caf\\xc3\\xa9' 5 True b'caf\\xe9' b'\\xc3\\xa9' True
            'utf-8' codec can't decode byte 0xe9 in position 0: invalid continuation byte
            'ascii' codec can't encode character '\\xe9' in position 3: ordinal not in range(128)
            b'\\\\xe9\\\\u20ac' a\\xe9
            b'w6k=' b'\\xe2\\x82\\xac'
            """, result.output());
    }

    @Test
    void generatorsOfLoopsLeftEarlyAreClosed() {
        var result = PyHarness.run("""
            def gen(name):
                try:
                    yield 1
                    yield 2
                finally:
                    print("closed", name)
            for x in gen("a"):
                break
            print("after a")
            def first():
                for x in gen("b"):
                    return x * 10
            print(first())
            g = gen("c")
            for x in iter(g):
                break
            print("c continues", next(g))
            for i, x in enumerate(gen("d")):
                break
            print("after d")
            for x in (y for y in range(3)):
                break
            print(list(g))
            """);
        assertNull(result.error(), result.errors());
        assertEquals("closed a\nafter a\nclosed b\n10\nc continues 2\nclosed d\nafter d\nclosed c\n[]\n", result.output());
    }

    @Test
    void importedModulesPastLuaLimitsGetAPlainMessage() {
        var chain = "a = 1\nt = " + String.join(" + ", Collections.nCopies(300, "a")) + "\n";
        var result = PyHarness.run("/main.py", Map.of("/main.py", """
            try:
                import big
            except SystemError as e:
                print(e)
            print(exec("x = 1"), eval("2 + 3"))
            """, "/big.py", chain), List.of(), "");
        assertNull(result.error(), result.errors());
        assertEquals(
            "/big.py:2: This is nested too deeply to run on a computer. Move some of the inner parts into their own variables or functions.\nNone 5\n",
            result.output()
        );
    }

    private static LuaHarness.Result runDriven(String source, String before, String next) {
        var driver = """
            local clock, queue = 0, {}
            os.epoch = function() clock = clock + 600 return clock end
            os.queueEvent = function(...) queue[#queue + 1] = table.pack(...) end
            os.pullEventRaw = function(filter) return coroutine.yield(filter) end
            os.pullEvent = function(filter)
                local event = table.pack(coroutine.yield(filter))
                if event[1] == "terminate" then error("Terminated", 0) end
                return table.unpack(event, 1, event.n)
            end
            local env = setmetatable({ dofile = function() return require end }, { __index = _ENV })
            load(PARALLEL, "@/rom/apis/parallel.lua", "t", env)()
            parallel = { waitForAll = env.waitForAll, waitForAny = env.waitForAny }
            """;
        var lua = "local PARALLEL = " + PyHarness.luaQuote(readRom("apis/parallel.lua")) + "\n" + driver
            + "local runner = require 'cc.internal.python.runner'\n"
            + "local drive = require 'cc.internal.lang_breathe'.run\n"
            + before + "\n"
            + "local main = function()\n"
            + "  local next = " + next + "\n"
            + "  local program = function() local ok, e = drive(runner.run_source, " + PyHarness.luaQuote(source) + ", '/test.py', {}) if e then error(e, 0) end end\n"
            + "  if next then parallel.waitForAny(program, next) else program() end\n"
            + "end\n"
            + "local co, result = coroutine.create(main), nil\n"
            + "result = table.pack(coroutine.resume(co))\n"
            + "while coroutine.status(co) ~= 'dead' do\n"
            + "  local filter, event = result[2], nil\n"
            + "  repeat event = table.remove(queue, 1) until event == nil or filter == nil or event[1] == filter or event[1] == 'terminate'\n"
            + "  if event == nil then error('the program waits, but no event is left', 0) end\n"
            + "  result = table.pack(coroutine.resume(co, table.unpack(event, 1, event.n)))\n"
            + "end\n"
            + "if not result[1] then error(result[2], 0) end\n";
        return LuaHarness.run(lua, "=python-driven");
    }

    private static String readRom(String path) {
        try (var stream = PythonRuntimeTest.class.getResourceAsStream("/data/computercraft/lua/rom/" + path)) {
            return new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void drivenProgramsKeepTheirEventsToThemselves() {
        var source = """
            import parallel
            from cc import os as ccos
            n = 0
            for i in range(60000):
                n += i
            print(n, ccos.pull_event("msg"))
            """;
        var result = runDriven(source, "os.queueEvent('msg', 'hi')", """
            function()
                local seen = 0
                while true do
                    local name = os.pullEvent()
                    if name == 'msg' then seen = seen + 1 print('seen ' .. seen) end
                end
            end""");
        assertNull(result.error(), result.errors());
        assertEquals("seen 1\n1799970000 ('msg', 'hi')\n", result.output());
    }

    @Test
    void uncaughtErrorsShowTracebacks() {
        var result = PyHarness.run("def f():\n    return 1 / 0\nf()\n");
        assertEquals("""
            Traceback (most recent call last):
              File "/test.py", line 3, in <module>
                f()
              File "/test.py", line 2, in f
                return 1 / 0
            ZeroDivisionError: division by zero
            """, result.errors());
    }

    @Test
    void syntaxErrorsDoNotRun() {
        var result = PyHarness.run("print('first')\nx = (1 +\n");
        assertEquals("", result.output());
        assertEquals("""
              File "/test.py", line 2
                x = (1 +
                    ^
            SyntaxError: '(' was never closed
            """, result.errors());
    }

    @Test
    void interactivePrompt() {
        var lua = "local runner = require 'cc.internal.python.runner'\nrunner.repl()\nprint('[left]')\n";
        var result = LuaHarness.run(lua, "=repl", "1 + 2", "x = 5", "x * 2", "def f(n):", "    return n * 3", "", "f(4)", "'text'", "None",
            "1/0", "for i in range(2):", "    print(i)", "", "exit()");
        assertNull(result.error(), result.errors());
        assertEquals("Python 3.10 on CC: Tweaked\nCall exit() to leave.\n>>> 3\n>>> >>> 10\n>>> ... ... >>> 12\n>>> 'text'\n>>> >>> "
            + ">>> ... ... 0\n1\n>>> [left]\n", result.output());
        assertEquals("Traceback (most recent call last):\n  File \"<stdin>\", line 1, in <module>\nZeroDivisionError: division by zero\n",
            result.errors());
    }

    @Test
    void systemExitEndsQuietly() {
        var result = PyHarness.run("import sys\nprint('a')\nsys.exit(0)\nprint('b')\n");
        assertEquals("a\n", result.output());
        assertEquals("", result.errors());
        assertNull(result.error());
    }
}
