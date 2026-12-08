-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local capture = require "test_helpers".capture_program

local dir = "/test-files/c"

local function write_file(name, text)
    local path = fs.combine(dir, name)
    local h = fs.open(path, "w")
    h.write(text)
    h.close()
    return path
end

describe("The c program", function()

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
    it("runs a program", function()
        local path = write_file("hello.c", [[
#include <stdio.h>
int main(void) {
    printf("hello %d\n", 6 * 7);
    return 0;
}
]])
        expect(capture("c", path)):matches { ok = true, output = "hello 42\n", error = "" }
    end)

    it("passes arguments and returns the exit status", function()
        local path = write_file("args.c", [[
#include <stdio.h>
int main(int argc, char **argv) {
    for (int i = 1; i < argc; i++) printf("%s;", argv[i]);
    printf("\n");
    return argc == 3 ? 0 : 1;
}
]])
        expect(capture("c", path, "one", "two")):matches { ok = true, output = "one;two;\n" }
        expect(capture("c", path, "only")):matches { ok = false, output = "only;\n" }
    end)

    it("reads included files next to the program", function()
        write_file("util.h", "static int twice(int x) { return 2 * x; }\n")
        local path = write_file("main.c", [[
#include <stdio.h>
#include "util.h"
int main(void) { printf("%d\n", twice(21)); return 0; }
]])
        expect(capture("c", path)):matches { ok = true, output = "42\n" }
    end)

    it("reports compile errors with their position", function()
        local path = write_file("bad.c", "int main(void) {\n    return x;\n}\n")
        local result = capture("c", path)
        expect(result.ok):eq(false)
        expect(result.error:find("bad.c:2:12: error: use of undeclared identifier 'x'", 1, true) ~= nil):eq(true)
    end)

    it("reports a crash", function()
        local path = write_file("crash.c", [[
#include <stdio.h>
int main(void) {
    int *p = 0;
    printf("before\n");
    return *p;
}
]])
        local result = capture("c", path)
        expect(result.ok):eq(false)
        expect(result.output):eq("before\n")
        expect(result.error:find("Segmentation fault", 1, true) ~= nil):eq(true)
    end)

    it("fails when the file does not exist", function()
        local result = capture("c", fs.combine(dir, "missing.c"))
        expect(result.ok):eq(false)
        expect(result.error:find("no such file", 1, true) ~= nil):eq(true)
    end)

    it("fails when the program aborts", function()
        local path = write_file("abort.c", [[
#include <stdio.h>
#include <stdlib.h>
int main(void) {
    puts("about to abort");
    abort();
}
]])
        local result = capture("c", path)
        expect(result):matches { ok = false, output = "about to abort\n" }
        expect(result.error:find("Aborted", 1, true) ~= nil):eq(true)
    end)

    it("explains a program too deeply nested for Lua", function()
        local path = write_file("deep.c", "int main(int argc, char **argv) {\n    int x = argc;\n"
            .. ("    if (x > 0)\n"):rep(230) .. "        x++;\n    return x;\n}\n")
        local result = capture("c", path)
        expect(result.ok):eq(false)
        expect(result.error:find("nested too deeply to run on a computer", 1, true) ~= nil):eq(true)
    end)

    it("can call the computer's APIs", function()
        local path = write_file("api.c", [[
#include <stdio.h>
#include <cc.h>
int main(void) {
    int w, h;
    term_get_size(&w, &h);
    printf("%d %d %d\n", os_get_computer_id() == 0 ? 0 : 1, w > 0, h > 0);
    cc_value args[1] = { cc_string("abc") };
    cc_value out[1];
    cc_lua_call("string.upper", 1, args, out, 1);
    printf("%s\n", out[0].s);
    return 0;
}
]])
        local id = os.getComputerID() == 0 and 0 or 1
        expect(capture("c", path)):matches { ok = true, output = id .. " 1 1\nABC\n", error = "" }
    end)

    it("lets the computer run during a long loop", function()
        local path = write_file("busy.c", [[
#include <stdio.h>
#include <cc.h>
int main(void) {
    long long start = os_epoch();
    long n = 0;
    while (os_epoch() - start < 2000) n++;
    char name[32];
    os_pull_event_filter("probe", name, sizeof name);
    printf("got %s %d\n", name, n > 0);
    return 0;
}
]])
        local breaths, probes, done, result = 0, 0, false, nil
        os.queueEvent("probe")
        parallel.waitForAll(function()
            result = capture("c", path)
            done = true
            os.queueEvent("c_spec_done")
        end, function()
            while not done do
                local event = os.pullEvent()
                if event == "lang_breathe" then breaths = breaths + 1 elseif event == "probe" then probes = probes + 1 end
            end
        end)
        expect(result):matches { ok = true, output = "got probe 1\n", error = "" }
        expect(breaths >= 1):eq(true)
        expect(probes):eq(1)
    end)

    it("stops at Ctrl+T while busy, even inside catch-all handlers", function()
        local path = write_file("stop.c", [[
#include <cc.h>

int main(void) {
    os_queue_event("spec_started");
    long long n = 0;
    for (;;) n++;
    return 0;
}
]])
        local result = run_and_terminate("c", path)
        expect(result):matches { ok = false, output = "", error = "Terminated\n" }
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
        local path = write_file("devices.c", [[
#include <stdio.h>
#include <cc.h>
int main(void) {
    cc_monitor mon;
    cc_inventory chest;
    cc_item item;
    cc_event ev;
    int w, h;
    if (!monitor_find(&mon)) return 1;
    monitor_set_text_scale(&mon, 0.5);
    monitor_write(&mon, "hi");
    monitor_get_size(&mon, &w, &h);
    printf("%s %d %d %d\n", monitor_name(&mon), w, h, !monitor_wrap(&mon, "left"));
    if (inventory_wrap(&chest, "left") && inventory_get_item_detail(&chest, 1, &item)) printf("%s %d\n", item.name, item.count);
    os_pull_event_typed_filter(&ev, "monitor_touch");
    printf("%s %s %d %d\n", ev.name, ev.side, ev.x, ev.y);
    os_pull_event_typed_filter(&ev, "modem_message");
    printf("%d %d %s %.1f\n", ev.channel, ev.reply_channel, ev.message.s, ev.distance);
    return 0;
}
]])
        local result = capture("c", path)
        expect(result):matches { ok = true, output = "right 29 12 1\nminecraft:coal 9\nmonitor_touch right 3 4\n5 6 hi 2.5\n", error = "" }
        expect(calls):same { "right.setTextScale(0.5)", "right.write(hi)", "right.getSize()", "left.getItemDetail(1)" }
    end)
end)
