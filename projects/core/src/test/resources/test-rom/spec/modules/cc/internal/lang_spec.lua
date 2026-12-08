-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

describe("cc.internal.lang", function()
    local lang = require "cc.internal.lang"

    it("lists the eight languages", function()
        local ids = {}
        for _, info in ipairs(lang.languages()) do ids[#ids + 1] = info.id end
        table.sort(ids)
        expect(ids):same { "c", "cpp", "csharp", "go", "java", "python", "ruby", "rust" }
    end)

    it("finds a file's language from its name", function()
        expect(lang.language("/hello.rs")):eq("rust")
        expect(lang.language("hello.PY")):eq("python")
        expect(lang.language("dir/main.cpp")):eq("cpp")
        expect(lang.language("notes.txt")):eq(nil)
        expect(lang.language(".rs")):eq(nil)
    end)

    it("compiles in the background and returns the Lua code", function()
        local lua, problems = lang.compile("rust", 'fn main() { println!("hi"); }', "@/t.rs")
        expect(type(lua)):eq("string")
        expect(problems):same {}
        expect(load(lua, "@/t.rs")):type("function")
    end)

    it("returns the problems of a program with errors", function()
        local lua, problems = lang.compile("rust", "fn main() {\n    let x: i32 = true;\n}\n")
        expect(lua):eq(nil)
        expect(#problems):eq(1)
        expect(problems[1]):matches { line = 2, column = 18, severity = "error", message = "mismatched types: expected `i32`, found `bool`" }
    end)

    it("checks a program in the background", function()
        expect(lang.check("rust", "fn main() {}")):same {}
        local problems = lang.check("rust", "fn main() { undefined_thing(); }")
        expect(#problems):eq(1)
        expect(problems[1].severity):eq("error")
    end)

    it("refuses unknown languages", function()
        expect.error(lang.compile, "cobol", "x"):str_match("Unknown language 'cobol'")
    end)

    it("keeps the events which arrive while it compiles", function()
        os.queueEvent("lang_spec_probe", 1, "two")
        os.queueEvent("lang_spec_probe", 3, "four")
        expect(type(lang.compile("rust", "fn main() {}"))):eq("string")

        local _, a, b = os.pullEvent("lang_spec_probe")
        expect({ a, b }):same { 1, "two" }
        _, a, b = os.pullEvent("lang_spec_probe")
        expect({ a, b }):same { 3, "four" }
    end)

    it("returns the events which arrive while it compiles, when asked to keep them", function()
        os.queueEvent("lang_spec_kept", 1, "two")
        local lua, problems, events = lang.compile("python", "print(1)\n", "@/t.py", true)
        expect(type(lua)):eq("string")
        expect(problems):same {}
        expect(events):same { { "lang_spec_kept", 1, "two", n = 3 } }

        os.queueEvent("lang_spec_after")
        expect(os.pullEvent()):eq("lang_spec_after")
    end)

    it("stops counting compiles nobody collects", function()
        for _ = 1, 8 do
            parallel.waitForAny(function() lang.compile("python", "print(1)\n") end, function() end)
        end
        sleep(2.5)
        expect(type(lang.compile("python", "print(2)\n"))):eq("string")
    end)

    it("stops a compile on Ctrl+T", function()
        os.queueEvent("terminate")
        local ok, err = pcall(lang.compile, "rust", "fn main() {}")
        expect(ok):eq(false)
        expect(err):eq("Terminated")
        expect(type(lang.compile("rust", "fn main() {}"))):eq("string")
    end)

    it("limits how many compiles one computer runs at once", function()
        local results, tasks = {}, {}
        for i = 1, 12 do
            tasks[i] = function() results[i] = table.pack(pcall(lang.compile, "rust", "fn main() {}")) end
        end
        parallel.waitForAll(table.unpack(tasks))
        local done, refused = 0, 0
        for i = 1, 12 do
            if results[i][1] then
                done = done + 1
            else
                refused = refused + 1
                expect(tostring(results[i][2]):find("Too many programs are compiling at once", 1, true)):ne(nil)
            end
        end
        expect(done):eq(8)
        expect(refused):eq(4)
    end)
end)
