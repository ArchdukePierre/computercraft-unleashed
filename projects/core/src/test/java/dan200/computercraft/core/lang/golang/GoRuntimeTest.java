// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.LuaHarness;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class GoRuntimeTest {
    private static LuaHarness.Result run(String source, String... input) {
        return LuaHarness.compileAndRun("go", source, input);
    }

    @Test
    public void terminatedIsNotRecovered() {
        var result = run("""
            package main

            import (
                "cc/lua"
                "fmt"
            )

            func work() {
                defer fmt.Println("inner deferred ran")
                lua.Call("error", "Terminated", 0)
            }

            func main() {
                defer fmt.Println("outer deferred ran")
                defer func() {
                    if r := recover(); r != nil {
                        fmt.Println("recovered:", r)
                    }
                }()
                work()
                fmt.Println("not reached")
            }
            """);
        assertEquals("inner deferred ran\nouter deferred ran\n", result.output());
        var error = String.valueOf(result.error());
        assertTrue(error.startsWith("Terminated"), error);
    }

    @Test
    public void terminatedInGoroutineEndsProgram() {
        var result = run("""
            package main

            import (
                "cc/lua"
                "fmt"
                "time"
            )

            func main() {
                go func() {
                    defer func() { fmt.Println("recovered:", recover()) }()
                    lua.Call("error", "Terminated", 0)
                }()
                time.Sleep(time.Second)
                fmt.Println("not reached")
            }
            """);
        assertEquals("recovered: <nil>\n", result.output());
        assertTrue(String.valueOf(result.error()).startsWith("Terminated"), result.error());
    }

    @Test
    public void tooLongWithoutYieldingIsNotRecovered() {
        var result = run("""
            package main

            import (
                "cc/lua"
                "fmt"
            )

            func main() {
                defer func() {
                    fmt.Println("deferred, recover gives", recover())
                }()
                lua.Call("error", "Too long without yielding", 0)
            }
            """);
        assertEquals("deferred, recover gives <nil>\n", result.output());
        assertTrue(String.valueOf(result.error()).contains("Too long without yielding"), result.error());
    }

    @Test
    public void loopsCallTheTick() {
        var result = new GoCompiler().compile("""
            package main

            func main() {
                n := 0
                for {
                    n++
                }
            }
            """, "@/test.go");
        var lua = Objects.requireNonNull(result.lua(), () -> LuaHarness.describe(result.diagnostics()));
        assertTrue(lua.contains("_Rtk = _Rtk - 1; if _Rtk < 0 then _Rtk = 4096; _Rtick() end;"), lua);
    }

    private static LuaHarness.Result runOnFakeComputer(String source, @Nullable String firstEvent) {
        var compiled = new GoCompiler().compile(source, "@/test.go");
        var lua = Objects.requireNonNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));
        var driver = """
            local now, queue, yields = 0, {}, 0
            os.epoch = function() now = now + 600 return now end
            os.queueEvent = function(...) queue[#queue + 1] = table.pack(...) end
            os.startTimer = function() return 0 end
            -- Event waits yield their filter, as the computer's own os.pullEvent does.
            os.pullEventRaw = function(filter) return coroutine.yield(filter) end
            os.pullEvent = function(filter)
                local event = table.pack(coroutine.yield(filter))
                if event[1] == "terminate" then error("Terminated", 0) end
                return table.unpack(event, 1, event.n)
            end
            local first = %s
            local program = assert(load(%s, "@/test.go"))
            local co = coroutine.create(program)
            local ok, filter = coroutine.resume(co)
            while ok and coroutine.status(co) ~= "dead" do
                yields = yields + 1
                local event
                if first then
                    event, first = table.pack(first), nil
                else
                    -- Like the computer: events the program does not wait for are dropped.
                    repeat event = table.remove(queue, 1) until event == nil or filter == nil or event[1] == filter or event[1] == "terminate"
                    if event == nil then error("the program waits, but no event is left", 0) end
                end
                ok, filter = coroutine.resume(co, table.unpack(event, 1, event.n))
            end
            print("yields " .. (yields > 0 and "some" or "none"))
            if not ok then error(filter, 0) end
            """.formatted(firstEvent == null ? "nil" : "\"" + firstEvent + "\"", "[==========[" + lua + "]==========]");
        return LuaHarness.run(driver, "@/driver.lua");
    }

    @Test
    public void longLoopsYieldToTheComputer() {
        var result = runOnFakeComputer("""
            package main

            import "fmt"

            func main() {
                total := 0
                for i := 0; i < 300000; i++ {
                    total += i % 7
                }
                fmt.Println(total)
            }
            """, null);
        assertEquals("899997\nyields some\n", result.all());
    }

    @Test
    public void recursionAloneYieldsToTheComputer() {
        var result = runOnFakeComputer("""
            package main

            import "fmt"

            func fib(n int) int {
                if n < 2 {
                    return n
                }
                return fib(n-1) + fib(n-2)
            }

            func main() {
                fmt.Println(fib(25))
            }
            """, null);
        assertEquals("75025\nyields some\n", result.all());
    }

    @Test
    public void breathInsideAGoroutinePassesThrough() {
        var result = runOnFakeComputer("""
            package main

            import (
                "cc/event"
                "cc/lua"
                "fmt"
            )

            func main() {
                event.Queue("mine", "x")
                code := "local breathe = require('cc.internal.lang_breathe').breathe for i = 1, 4 do breathe() end return 'breathed'"
                f := lua.Call("load", code)[0].(*lua.Object)
                fmt.Println(f.Invoke()...)
                name, args := event.Pull("mine")
                fmt.Println(name, args)
            }
            """, null);
        assertEquals("breathed\nmine [x]\nyields some\n", result.all());
    }

    @Test
    public void drivenProgramsKeepTheirEventsToThemselves() throws Exception {
        var compiled = new GoCompiler().compile("""
            package main

            import (
                "cc/event"
                "fmt"
            )

            func main() {
                n := 0
                for i := 0; i < 100000; i++ {
                    n += i
                }
                name, args := event.Pull("msg")
                fmt.Println(n, name, args)
            }
            """, "@/test.go");
        var lua = Objects.requireNonNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));
        String parallel;
        try (var stream = GoRuntimeTest.class.getResourceAsStream("/data/computercraft/lua/rom/apis/parallel.lua")) {
            parallel = new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.ISO_8859_1);
        }
        var driver = """
            local now, queue = 0, {}
            os.epoch = function() now = now + 600 return now end
            os.queueEvent = function(...) queue[#queue + 1] = table.pack(...) end
            os.startTimer = function() return 0 end
            os.pullEventRaw = function(filter) return coroutine.yield(filter) end
            os.pullEvent = function(filter)
                local event = table.pack(coroutine.yield(filter))
                if event[1] == "terminate" then error("Terminated", 0) end
                return table.unpack(event, 1, event.n)
            end
            local env = setmetatable({ dofile = function() return require end }, { __index = _ENV })
            load(%s, "@/rom/apis/parallel.lua", "t", env)()
            local program = assert(load(%s, "@/test.go"))
            local drive = require("cc.internal.lang_breathe").run
            os.queueEvent("msg", "hi")
            local co = coroutine.create(function()
                env.waitForAny(function() drive(program) end, function()
                    local seen = 0
                    while true do
                        if os.pullEvent() == "msg" then seen = seen + 1 print("seen " .. seen) end
                    end
                end)
            end)
            local result = table.pack(coroutine.resume(co))
            while coroutine.status(co) ~= "dead" do
                local filter, event = result[2], nil
                repeat event = table.remove(queue, 1) until event == nil or filter == nil or event[1] == filter or event[1] == "terminate"
                if event == nil then error("the program waits, but no event is left", 0) end
                result = table.pack(coroutine.resume(co, table.unpack(event, 1, event.n)))
            end
            if not result[1] then error(result[2], 0) end
            """.formatted("[==========[" + parallel + "]==========]", "[==========[" + lua + "]==========]");
        var result = LuaHarness.run(driver, "@/driver.lua");
        assertNull(result.error(), result.errors());
        assertEquals("seen 1\n4999950000 msg [hi]\n", result.output());
    }

    @Test
    public void terminateWhileBlockedRunsDeferredCalls() {
        var result = runOnFakeComputer("""
            package main

            import (
                "fmt"
                "time"
            )

            func main() {
                defer fmt.Println("deferred ran")
                ch := make(chan int)
                go func() {
                    time.Sleep(time.Hour)
                    ch <- 1
                }()
                <-ch
                fmt.Println("not reached")
            }
            """, "terminate");
        assertEquals("deferred ran\nyields some\n", result.output());
        assertTrue(String.valueOf(result.error()).startsWith("Terminated"), result.error());
    }

    @Test
    public void terminateDuringALongLoopRunsDeferredCalls() {
        var result = runOnFakeComputer("""
            package main

            import "fmt"

            func main() {
                defer fmt.Println("deferred ran")
                total := 0
                for i := 0; i < 300000; i++ {
                    total += i % 7
                }
                fmt.Println("not reached", total)
            }
            """, "terminate");
        assertEquals("deferred ran\nyields some\n", result.output());
        assertTrue(String.valueOf(result.error()).startsWith("Terminated"), result.error());
    }

    @Test
    public void luaErrorsAreRecoverable() {
        var result = run("""
            package main

            import (
                "cc/lua"
                "fmt"
            )

            func main() {
                defer func() {
                    r := recover()
                    err, ok := r.(error)
                    fmt.Println(ok, err)
                }()
                lua.Call("error", "bad thing", 0)
            }
            """);
        assertEquals("true bad thing\n", result.all());
    }

    @Test
    public void deepRecursion() {
        var result = run("""
            package main

            import "fmt"

            func depth(n int) int {
                if n == 0 {
                    return 0
                }
                return depth(n-1) + 1
            }

            func main() {
                fmt.Println(depth(5000))
            }
            """);
        assertEquals("5000\n", result.all());
    }

    @Test
    public void exitCodeEndsWithoutDefers() {
        var result = run("""
            package main

            import (
                "fmt"
                "os"
            )

            func main() {
                defer fmt.Println("deferred")
                fmt.Println("bye")
                os.Exit(0)
            }
            """);
        assertEquals("bye\n", result.all());
    }

    @Test
    public void readsInputLines() {
        var result = run("""
            package main

            import (
                "bufio"
                "fmt"
                "os"
            )

            func main() {
                sc := bufio.NewScanner(os.Stdin)
                for sc.Scan() {
                    fmt.Printf("[%s]", sc.Text())
                }
                fmt.Println()
            }
            """, "one", "two words", "");
        assertEquals("[one][two words][]\n", result.all());
    }

    @Test
    public void runtimeErrorPointsAtProgramLine() {
        var result = run("""
            package main

            import "fmt"

            func main() {
                var m map[string][]int
                fmt.Println(len(m["x"]))
                var p *struct{ n int }
                p.n = 3
            }
            """);
        assertNull(result.error());
        assertTrue(result.errors().contains("/test.go:9 +0x"), result.errors());
    }
}
