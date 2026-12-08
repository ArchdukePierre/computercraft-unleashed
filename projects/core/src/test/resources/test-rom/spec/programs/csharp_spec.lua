-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local capture = require "test_helpers".capture_program

describe("The csharp program", function()

    local function run_and_terminate(...)
        local args = table.pack(...)
        local done, result = false, nil
        parallel.waitForAll(
            function()
                result = capture(table.unpack(args, 1, args.n))
                done = true
                os.queueEvent("spec_stopped")
            end,
            function()
                while not done do
                    if os.pullEventRaw() == "spec_started" then os.queueEvent("terminate") end
                end
            end
        )
        return result
    end
    local function write_file(path, contents)
        local handle = fs.open(path, "w")
        handle.write(contents)
        handle.close()
    end

    local function run_counting_breaths(...)
        local args = table.pack(...)
        local breaths, probes, done, result = 0, 0, false, nil
        os.queueEvent("probe", "ok")
        parallel.waitForAll(
            function()
                result = capture(table.unpack(args, 1, args.n))
                done = true
                os.queueEvent("spec_done")
            end,
            function()
                while not done do
                    local event = os.pullEvent()
                    if event == "lang_breathe" then breaths = breaths + 1 elseif event == "probe" then probes = probes + 1 end
                end
            end
        )
        expect(probes):eq(1)
        return result, breaths
    end

    it("prints usage with no arguments", function()
        expect(capture("csharp"))
            :matches { ok = true, output = "Usage: csharp <file.cs> [arguments]\n", error = "" }
    end)

    it("runs a program with arguments", function()
        write_file("/tmp/Hello.cs", [[
using System;
using System.Collections.Generic;
using System.Linq;

Console.WriteLine($"Hello, {args.Length} {string.Join(",", args)}");
var counts = new Dictionary<string, int>();
foreach (var w in "a b a c b a".Split(' ')) counts[w] = counts.GetValueOrDefault(w) + 1;
Console.WriteLine(string.Join(" ", counts.Select(kv => kv.Key + "=" + kv.Value)));
Console.WriteLine(Math.PI.ToString("F2"));
]])
        expect(capture("csharp", "/tmp/Hello.cs", "x", "y"))
            :matches { ok = true, output = "Hello, 2 x,y\na=3 b=2 c=1\n3.14\n", error = "" }
    end)

    it("reports compile errors like the C# compiler", function()
        write_file("/tmp/Bad.cs", [[
class Bad
{
    static void Main()
    {
        int x = "no";
    }
}
]])
        expect(capture("csharp", "/tmp/Bad.cs")):matches {
            ok = false, output = "",
            error = "Bad.cs(5,17): error CS0029: Cannot implicitly convert type 'string' to 'int'\n"
                .. "        int x = \"no\";\n"
                .. "                ^\n",
        }
    end)

    it("reports unhandled exceptions with a stack trace", function()
        write_file("/tmp/Div.cs", [[
using System;

class Div
{
    static int Divide(int a, int b)
    {
        return a / b;
    }

    static void Main()
    {
        Console.WriteLine("before");
        Console.WriteLine(Divide(1, 0));
    }
}
]])
        expect(capture("csharp", "/tmp/Div.cs")):matches {
            ok = false, output = "before\n",
            error = "Unhandled exception. System.DivideByZeroException: Attempted to divide by zero.\n"
                .. "   at Div.Divide(Int32 a, Int32 b) in /tmp/Div.cs:line 7\n"
                .. "   at Div.Main() in /tmp/Div.cs:line 13\n",
        }
    end)

    it("fails when the program fails", function()
        write_file("/tmp/Quit.cs", [[
using System;

class Quit {
    static int Main(string[] args) {
        Console.WriteLine("bye");
        return int.Parse(args[0]);
    }
}
]])
        expect(capture("csharp", "/tmp/Quit.cs", "3")):matches { ok = false, output = "bye\n", error = "" }
        expect(capture("csharp", "/tmp/Quit.cs", "0")):matches { ok = true, output = "bye\n", error = "" }
        expect(capture("csharp", "/tmp/Missing.cs").ok):eq(false)
    end)

    it("can use the computer's APIs", function()
        write_file("/tmp/Api.cs", [[
using System;
using CC;

Console.WriteLine(Os.GetComputerID());
var (w, h) = Term.GetSize();
Console.WriteLine(w + "x" + h);
object[] raw = Lua.Call("os.getComputerID");
Console.WriteLine(raw[0]);
]])
        local w, h = term.getSize()
        local id = os.getComputerID()
        expect(capture("csharp", "/tmp/Api.cs"))
            :matches { ok = true, output = id .. "\n" .. w .. "x" .. h .. "\n" .. id .. "\n", error = "" }
    end)

    it("yields during long work and keeps the computer's events", function()
        write_file("/tmp/Busy.cs", [[
using System;
using CC;

long start = Os.Epoch("utc");
long n = 0;
while (Os.Epoch("utc") - start < 2000) n++;
object[] ev = Os.PullEvent("probe");
Console.WriteLine(ev[0] + " " + ev[1] + " " + (n > 0));
]])
        local result, breaths = run_counting_breaths("csharp", "/tmp/Busy.cs")
        expect(result):matches { ok = true, output = "probe ok True\n", error = "" }
        expect(breaths >= 1):eq(true)
    end)

    it("stops at Ctrl+T while busy, even inside catch-all handlers", function()
        write_file("/tmp/Stop.cs", [[
using CC;

Os.QueueEvent("spec_started");
long n = 0;
try
{
    while (true)
    {
        try { n++; } catch { Console.WriteLine("caught inner"); }
    }
}
catch (Exception e)
{
    Console.WriteLine("caught " + e.Message);
}
finally
{
    Console.WriteLine("finally");
}
]])
        local result = run_and_terminate("csharp", "/tmp/Stop.cs")
        expect(result):matches { ok = false, output = "finally\n", error = "Terminated\n" }
    end)

    it("uses typed devices and events", function()
        local calls = {}
        stub(peripheral, "getNames", function() return { "chest", "right" } end)
        stub(peripheral, "hasType", function(name, ty)
            return name == "right" and ty == "monitor" or name == "chest" and ty == "inventory"
        end)
        stub(peripheral, "call", function(name, method, ...)
            calls[#calls + 1] = name .. "." .. method .. "(" .. table.concat({ ... }, ",") .. ")"
            if method == "getSize" then return 15, 10 end
            if method == "getItemDetail" then return { name = "minecraft:stone", count = 3 } end
        end)
        write_file("/tmp/Devices.cs", [[
using System;
using CC;

Monitor mon = Monitor.Find();
mon.SetTextScale(0.5);
mon.Write("hi");
var (w, h) = mon.GetSize();
Console.WriteLine(mon.Name + " " + w + "x" + h);
Event ev = Event.Pull("monitor_touch");
Console.WriteLine(ev.Name + " " + ev.Side + " " + ev.X + " " + ev.Y);
Event k = Event.Pull("key");
Console.WriteLine((k.Key == Keys.Enter) + " " + k.Held);
Item item = Inventory.Wrap("chest").GetItemDetail(1);
Console.WriteLine(item.Name + " x" + item.Count);
Console.WriteLine(Printer.Find() == null);
]])
        os.queueEvent("monitor_touch", "right", 4, 2)
        os.queueEvent("key", keys.enter, false)
        expect(capture("csharp", "/tmp/Devices.cs")):matches {
            ok = true, error = "",
            output = "right 15x10\nmonitor_touch right 4 2\nTrue False\nminecraft:stone x3\nTrue\n",
        }
        expect(calls):same { "right.setTextScale(0.5)", "right.write(hi)", "right.getSize()", "chest.getItemDetail(1)" }
    end)
end)
