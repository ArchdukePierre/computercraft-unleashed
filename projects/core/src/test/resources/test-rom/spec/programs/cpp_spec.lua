-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local capture = require "test_helpers".capture_program

local dir = "/test-files/cpp"

local function write_file(name, text)
    local path = fs.combine(dir, name)
    local h = fs.open(path, "w")
    h.write(text)
    h.close()
    return path
end

describe("The cpp program", function()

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
        local path = write_file("hello.cpp", [[
#include <iostream>
#include <string>
#include <vector>
int main() {
    std::vector<std::string> words = {"hello", "from", "c++"};
    for (const auto& w : words) std::cout << w << ' ';
    std::cout << words.size() << '\n';
}
]])
        expect(capture("cpp", path)):matches { ok = true, output = "hello from c++ 3\n", error = "" }
    end)

    it("reports compile errors with their position", function()
        local path = write_file("bad.cpp", "#include <string>\nint main() {\n    std::string s = 5;\n}\n")
        local result = capture("cpp", path)
        expect(result.ok):eq(false)
        expect(result.error:find("bad.cpp:3:", 1, true) ~= nil):eq(true)
    end)

    it("reports an uncaught exception", function()
        local path = write_file("throw.cpp", [[
#include <cstdio>
#include <stdexcept>
int main() {
    std::puts("start");
    throw std::runtime_error("boom");
}
]])
        local result = capture("cpp", path)
        expect(result.ok):eq(false)
        expect(result.output):eq("start\n")
        expect(result.error):eq("terminate called after throwing an instance of 'std::runtime_error'\n  what():  boom\nAborted\n")
    end)

    it("fails when the file does not exist", function()
        local result = capture("cpp", fs.combine(dir, "missing.cpp"))
        expect(result.ok):eq(false)
        expect(result.error:find("no such file", 1, true) ~= nil):eq(true)
    end)

    it("fails when the program aborts or returns a non-zero status", function()
        local path = write_file("abort.cpp", [[
#include <cstdio>
#include <cstdlib>
int main(int argc, char** argv) {
    std::puts("start");
    if (argc > 1) return 3;
    std::abort();
}
]])
        local result = capture("cpp", path)
        expect(result):matches { ok = false, output = "start\n" }
        expect(result.error:find("Aborted", 1, true) ~= nil):eq(true)
        expect(capture("cpp", path, "x")):matches { ok = false, output = "start\n", error = "" }
    end)

    it("can call the computer's APIs", function()
        local path = write_file("api.cpp", [[
#include <cc>
#include <iostream>
int main() {
    auto [w, h] = cc::term::get_size();
    std::cout << (w > 0) << (h > 0) << ' ' << cc::os::get_computer_id() << '\n';
    auto r = cc::lua_call("string.rep", {cc::value::of("ab"), cc::value::of(2.0)});
    std::cout << r[0].string() << '\n';
}
]])
        local expected = "11 " .. os.getComputerID() .. "\nabab\n"
        expect(capture("cpp", path)):matches { ok = true, output = expected, error = "" }
    end)

    it("lets the computer run during a long loop", function()
        local path = write_file("busy.cpp", [[
#include <cstdio>
#include <string>
#include <cc>
int main() {
    long long start = cc::os::epoch();
    long n = 0;
    try {
        while (cc::os::epoch() - start < 2000) n++;
    } catch (...) {
        std::puts("caught");
    }
    auto e = cc::os::pull_event("probe");
    std::printf("got %s %d\n", e.name.c_str(), n > 0);
}
]])
        local breaths, probes, done, result = 0, 0, false, nil
        os.queueEvent("probe")
        parallel.waitForAll(function()
            result = capture("cpp", path)
            done = true
            os.queueEvent("cpp_spec_done")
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
        local path = write_file("stop.cpp", [[
#include <cc>
#include <cstdio>

struct Guard {
    ~Guard() { std::puts("destructor"); }
};

int main() {
    cc::os::queue_event("spec_started");
    Guard guard;
    long long n = 0;
    try {
        for (;;) {
            try { n++; } catch (...) { std::puts("caught inner"); }
        }
    } catch (...) {
        std::puts("caught");
    }
    return 0;
}
]])
        local result = run_and_terminate("cpp", path)
        expect(result):matches { ok = false, output = "destructor\n", error = "Terminated\n" }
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
        local path = write_file("devices.cpp", [[
#include <cc>
#include <iostream>
int main() {
    auto mon = cc::monitor::find();
    if (!mon) return 1;
    mon->set_text_scale(0.5);
    mon->write("hi");
    auto [w, h] = mon->get_size();
    std::cout << mon->name() << " " << w << " " << h << " " << !cc::monitor::wrap("left") << "\n";
    auto item = cc::inventory::wrap("left")->get_item_detail(1);
    std::cout << item->name << " " << item->count << "\n";
    cc::event ev = cc::pull_event("monitor_touch");
    std::cout << ev.name << " " << ev.side << " " << ev.x << " " << ev.y << "\n";
    ev = cc::pull_event("modem_message");
    std::cout << ev.channel << " " << ev.reply_channel << " " << ev.message.string() << " " << *ev.distance << "\n";
}
]])
        local result = capture("cpp", path)
        expect(result):matches { ok = true, output = "right 29 12 1\nminecraft:coal 9\nmonitor_touch right 3 4\n5 6 hi 2.5\n", error = "" }
        expect(calls):same { "right.setTextScale(0.5)", "right.write(hi)", "right.getSize()", "left.getItemDetail(1)" }
    end)
end)
