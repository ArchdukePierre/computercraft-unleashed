-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local capture = require "test_helpers".capture_program

describe("The java program", function()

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
        expect(capture("java"))
            :matches { ok = true, output = "Usage: java <file.java> [arguments]\n", error = "" }
    end)

    it("runs a program with arguments", function()
        write_file("/tmp/Hello.java", [[
import java.util.*;

public class Hello {
    public static void main(String[] args) {
        System.out.println("Hello, " + args.length + " " + String.join(",", args));
        Map<String, Integer> counts = new HashMap<>();
        for (String w : "a b a c b a".split(" ")) counts.merge(w, 1, Integer::sum);
        System.out.println(counts);
        System.out.printf("%.2f%n", Math.PI);
    }
}
]])
        expect(capture("java", "/tmp/Hello.java", "x", "y"))
            :matches { ok = true, output = "Hello, 2 x,y\n{a=3, b=2, c=1}\n3.14\n", error = "" }
    end)

    it("reports compile errors like javac", function()
        write_file("/tmp/Bad.java", [[
public class Bad {
    public static void main(String[] args) {
        int x = "no";
    }
}
]])
        expect(capture("java", "/tmp/Bad.java")):matches {
            ok = false, output = "",
            error = "Bad.java:3: error: incompatible types: String cannot be converted to int\n"
                .. "        int x = \"no\";\n"
                .. "                ^\n"
                .. "1 error\n",
        }
    end)

    it("reports uncaught exceptions with a stack trace", function()
        write_file("/tmp/Div.java", [[
public class Div {
    static int divide(int a, int b) {
        return a / b;
    }

    public static void main(String[] args) {
        System.out.println("before");
        System.out.println(divide(1, 0));
    }
}
]])
        expect(capture("java", "/tmp/Div.java")):matches {
            ok = false, output = "before\n",
            error = "Exception in thread \"main\" java.lang.ArithmeticException: / by zero\n"
                .. "\tat Div.divide(Div.java:3)\n"
                .. "\tat Div.main(Div.java:8)\n",
        }
    end)

    it("fails when the program fails", function()
        write_file("/tmp/Quit.java", [[
public class Quit {
    public static void main(String[] args) {
        System.out.println("bye");
        System.exit(Integer.parseInt(args[0]));
    }
}
]])
        expect(capture("java", "/tmp/Quit.java", "3")):matches { ok = false, output = "bye\n", error = "" }
        expect(capture("java", "/tmp/Quit.java", "0")):matches { ok = true, output = "bye\n", error = "" }
        expect(capture("java", "/tmp/Missing.java").ok):eq(false)
    end)

    it("can use the computer's APIs", function()
        write_file("/tmp/Api.java", [[
import cc.*;

public class Api {
    public static void main(String[] args) {
        System.out.println(Os.getComputerID());
        int[] size = Term.getSize();
        System.out.println(size[0] + "x" + size[1]);
        Object[] raw = Lua.call("os.getComputerID");
        System.out.println(raw[0]);
    }
}
]])
        local w, h = term.getSize()
        local id = os.getComputerID()
        expect(capture("java", "/tmp/Api.java"))
            :matches { ok = true, output = id .. "\n" .. w .. "x" .. h .. "\n" .. id .. "\n", error = "" }
    end)

    it("yields during long work and keeps the computer's events", function()
        write_file("/tmp/Busy.java", [[
import cc.*;

public class Busy {
    public static void main(String[] args) {
        long start = Os.epoch("utc");
        long n = 0;
        while (Os.epoch("utc") - start < 2000) n++;
        Object[] ev = Os.pullEvent("probe");
        System.out.println(ev[0] + " " + ev[1] + " " + (n > 0));
    }
}
]])
        local result, breaths = run_counting_breaths("java", "/tmp/Busy.java")
        expect(result):matches { ok = true, output = "probe ok true\n", error = "" }
        expect(breaths >= 1):eq(true)
    end)

    it("stops at Ctrl+T while busy, even inside catch-all handlers", function()
        write_file("/tmp/Stop.java", [[
import cc.*;

public class Stop {
    public static void main(String[] args) {
        Os.queueEvent("spec_started");
        long n = 0;
        try {
            while (true) {
                try {
                    n++;
                } catch (Throwable t) {
                    System.out.println("caught inner");
                }
            }
        } catch (Exception e) {
            System.out.println("caught " + e);
        } finally {
            System.out.println("finally");
        }
    }
}
]])
        local result = run_and_terminate("java", "/tmp/Stop.java")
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
        write_file("/tmp/Devices.java", [[
import cc.*;

public class Devices {
    public static void main(String[] args) {
        Monitor mon = Monitor.find();
        mon.setTextScale(0.5);
        mon.write("hi");
        int[] size = mon.getSize();
        System.out.println(mon.getName() + " " + size[0] + "x" + size[1]);
        Event e = Event.pull("monitor_touch");
        System.out.println(e.name + " " + e.side + " " + e.x + " " + e.y);
        Event k = Event.pull("key");
        System.out.println((k.key == Keys.ENTER) + " " + k.held);
        Item item = Inventory.wrap("chest").getItemDetail(1);
        System.out.println(item.name + " x" + item.count);
        System.out.println(Printer.find() == null);
    }
}
]])
        os.queueEvent("monitor_touch", "right", 4, 2)
        os.queueEvent("key", keys.enter, false)
        expect(capture("java", "/tmp/Devices.java")):matches {
            ok = true, error = "",
            output = "right 15x10\nmonitor_touch right 4 2\ntrue false\nminecraft:stone x3\ntrue\n",
        }
        expect(calls):same { "right.setTextScale(0.5)", "right.write(hi)", "right.getSize()", "chest.getItemDetail(1)" }
    end)
end)
