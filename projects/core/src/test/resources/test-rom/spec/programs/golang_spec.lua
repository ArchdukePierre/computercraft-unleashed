-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local capture = require "test_helpers".capture_program

describe("The golang program", function()
    local function write_file(path, contents)
        local file = fs.open(path, "w")
        file.write(contents)
        file.close()
    end

    it("runs a program", function()
        write_file("/tmp/golang_hello.go", [[
package main

import "fmt"

func main() {
	fmt.Println("Hello, world!")
	xs := []int{1, 2, 3}
	fmt.Println(len(xs), xs, 7/2, 7.0/2)
}
]])
        expect(capture("golang", "/tmp/golang_hello.go"))
            :matches { ok = true, output = "Hello, world!\n3 [1 2 3] 3 3.5\n", error = "" }
    end)

    it("stops on Ctrl+T while it compiles", function()
        write_file("/tmp/golang_never.go", "package main\n\nimport \"fmt\"\n\nfunc main() {\n\tfmt.Println(\"never runs\")\n}\n")
        os.queueEvent("terminate")
        expect(capture("golang", "/tmp/golang_never.go")):matches { ok = false, output = "", error = "Terminated\n" }
    end)

    it("accepts the run command and passes arguments", function()
        write_file("/tmp/golang_args.go", [[
package main

import (
	"fmt"
	"os"
)

func main() {
	fmt.Println(len(os.Args), os.Args[1:])
}
]])
        expect(capture("golang", "run", "/tmp/golang_args.go", "a", "b"))
            :matches { ok = true, output = "3 [a b]\n", error = "" }
    end)

    it("reports compile errors", function()
        write_file("/tmp/golang_bad.go", [[
package main

import "fmt"

func main() {
	fmt.Println(y)
}
]])
        local result = capture("golang", "/tmp/golang_bad.go")
        expect(result.ok):eq(false)
        expect(result.output):eq("")
        expect(result.error):eq(
            "# command-line-arguments\n" ..
            "/tmp/golang_bad.go:6:14: undefined: y\n" ..
            "    fmt.Println(y)\n" ..
            "                ^\n")
    end)

    it("reports panics", function()
        write_file("/tmp/golang_panic.go", [[
package main

import "fmt"

func main() {
	xs := []int{1, 2, 3}
	i := 5
	fmt.Println("before")
	fmt.Println(xs[i])
}
]])
        local result = capture("golang", "/tmp/golang_panic.go")
        expect(result.ok):eq(false)
        expect(result.output):eq("before\n")
        expect(result.error):eq(
            "panic: runtime error: index out of range [5] with length 3\n" ..
            "\n" ..
            "goroutine 1 [running]:\n" ..
            "main.main()\n" ..
            "\t/tmp/golang_panic.go:9 +0x1d\n" ..
            "exit status 2\n")
    end)

    it("can use the computer's APIs", function()
        write_file("/tmp/golang_api.go", [[
package main

import (
	"cc/computer"
	"cc/lua"
	"cc/term"
	"fmt"
)

func main() {
	w, h := term.GetSize()
	fmt.Println(computer.ID(), w, h)
	fmt.Println(lua.Call("os.getComputerID")[0])
}
]])
        local w, h = term.getSize()
        local id = os.getComputerID()
        expect(capture("golang", "/tmp/golang_api.go"))
            :matches { ok = true, output = id .. " " .. w .. " " .. h .. "\n" .. id .. "\n", error = "" }
    end)

    it("runs goroutines with real timers", function()
        write_file("/tmp/golang_sleep.go", [[
package main

import (
	"fmt"
	"time"
)

func main() {
	done := make(chan string)
	go func() {
		time.Sleep(100 * time.Millisecond)
		done <- "woke"
	}()
	select {
	case s := <-done:
		fmt.Println(s)
	case <-time.After(5 * time.Second):
		fmt.Println("timed out")
	}
}
]])
        expect(capture("golang", "/tmp/golang_sleep.go"))
            :matches { ok = true, output = "woke\n", error = "" }
    end)

    it("yields to the computer during long loops and keeps its events", function()
        write_file("/tmp/golang_busy.go", [[
package main

import (
	"cc/event"
	"fmt"
	"time"
)

func main() {
	start := time.Now().UnixMilli()
	n := 0
	for time.Now().UnixMilli()-start < 2000 {
		n++
	}
	name, args := event.Pull("golang_spec_event")
	fmt.Println(n > 0, name, args)
}
]])
        local breaths, seen, done, result = 0, 0, false, nil
        os.queueEvent("golang_spec_event", "hello")
        parallel.waitForAll(
            function()
                result = capture("golang", "/tmp/golang_busy.go")
                done = true
                os.queueEvent("golang_spec_done")
            end,
            function()
                while not done do
                    local name = os.pullEvent()
                    if name == "lang_breathe" then breaths = breaths + 1 end
                    if name == "golang_spec_event" then seen = seen + 1 end
                end
            end
        )
        expect(result):matches { ok = true, output = "true golang_spec_event [hello]\n", error = "" }
        expect(breaths > 0):describe("lang_breathe events seen"):eq(true)
        expect(seen):describe("golang_spec_event seen next to the program"):eq(1)
    end)

    it("yields to the computer during long recursion", function()
        write_file("/tmp/golang_recursive.go", [[
package main

import (
	"fmt"
	"time"
)

func fib(n int) int {
	if n < 2 {
		return n
	}
	return fib(n-1) + fib(n-2)
}

// Rounds of fib(18) until two seconds have passed: recursion only, no loop anywhere.
func rounds(deadline int64, done int) int {
	if time.Now().UnixMilli() >= deadline {
		return done
	}
	fib(18)
	return rounds(deadline, done+1)
}

func main() {
	n := rounds(time.Now().UnixMilli()+2000, 0)
	fmt.Println(n > 0, fib(18))
}
]])
        local breaths, done, result = 0, false, nil
        parallel.waitForAll(
            function()
                result = capture("golang", "/tmp/golang_recursive.go")
                done = true
                os.queueEvent("golang_spec_done")
            end,
            function()
                while not done do
                    if os.pullEvent() == "lang_breathe" then breaths = breaths + 1 end
                end
            end
        )
        expect(result):matches { ok = true, output = "true 2584\n", error = "" }
        expect(breaths > 0):describe("lang_breathe events seen"):eq(true)
    end)

    it("finds devices and reads typed events", function()
        local calls = {}
        stub(peripheral, "getNames", function() return { "left", "right" } end)
        stub(peripheral, "hasType", function(name, kind)
            if name == "right" then return kind == "monitor" end
            if name == "left" then return kind == "inventory" end
            return nil
        end)
        stub(peripheral, "call", function(name, method, ...)
            local args = table.pack(...)
            for i = 1, args.n do args[i] = tostring(args[i]) end
            calls[#calls + 1] = name .. "." .. method .. "(" .. table.concat(args, ",", 1, args.n) .. ")"
            if method == "getSize" then return 29, 12 end
            if method == "getItemDetail" then return { name = "minecraft:coal", count = 9 } end
        end)
        os.queueEvent("monitor_touch", "right", 3, 4)
        os.queueEvent("modem_message", "top", 5, 6, "hi", 2.5)
        write_file("/tmp/golang_devices.go", [[
package main

import (
	"cc/event"
	"cc/inventory"
	"cc/monitor"
	"fmt"
)

func main() {
	mon := monitor.Find()
	mon.SetTextScale(0.5)
	mon.Write("hi")
	w, h := mon.GetSize()
	missing := 0
	if monitor.Wrap("left") == nil {
		missing = 1
	}
	fmt.Println(mon.Name(), w, h, missing)
	it := inventory.Wrap("left").GetItemDetail(1)
	fmt.Println(it.Name, it.Count)
	ev := event.PullEvent("monitor_touch")
	fmt.Println(ev.Name, ev.Side, ev.X, ev.Y)
	ev = event.PullEvent("modem_message")
	fmt.Println(ev.Channel, ev.ReplyChannel, ev.Message, ev.Distance)
}
]])
        local result = capture("golang", "/tmp/golang_devices.go")
        expect(result):matches { ok = true, output = "right 29 12 1\nminecraft:coal 9\nmonitor_touch right 3 4\n5 6 hi 2.5\n", error = "" }
        expect(calls):same { "right.setTextScale(0.5)", "right.write(hi)", "right.getSize()", "left.getItemDetail(1)" }
    end)
end)
