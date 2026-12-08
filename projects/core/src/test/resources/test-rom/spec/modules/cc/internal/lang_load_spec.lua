-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local capture = require "test_helpers".capture_program

describe("cc.internal.lang_load", function()
    local lang_load = require "cc.internal.lang_load"

    it("loads programs within Lua's limits", function()
        local fn = lang_load.load("return 1 + 2", "@/fine.rs", _ENV)
        expect(fn):type("function")
        expect(fn()):eq(3)
    end)

    it("explains code nested too deeply", function()
        local deep = "return " .. ("("):rep(250) .. "1" .. (")"):rep(250)
        local fn, message, limit = lang_load.load(deep, "@/deep.rs", _ENV)
        expect(fn):eq(nil)
        expect(limit):eq(true)
        expect(message):eq("/deep.rs:1: This is nested too deeply to run on a computer. Move some of the inner parts into their own variables or functions.")
    end)

    it("explains a function with too many variables", function()
        local parts = {}
        for i = 1, 210 do parts[i] = ("local v%d = %d"):format(i, i) end
        local fn, message, limit = lang_load.load(table.concat(parts, "\n"), "@/many.py", _ENV)
        expect(fn):eq(nil)
        expect(limit):eq(true)
        expect(message:find("This function has too many variables to run on a computer (the limit is 200 at once).", 1, true)):ne(nil)
        expect(message:sub(1, 9)):eq("/many.py:")
    end)

    it("leaves other errors as they are", function()
        local fn, message, limit = lang_load.load("x = = 1", "@/bad.lua", _ENV)
        expect(fn):eq(nil)
        expect(limit):eq(false)
        expect(message:find("unexpected symbol", 1, true)):ne(nil)
    end)

    it("is what the runners show", function()
        local file = fs.open("/tmp/lang_load_deep.rb", "w")
        file.write(("if true\n"):rep(210) .. "puts 1\n" .. ("end\n"):rep(210))
        file.close()

        local result = capture("ruby", "/tmp/lang_load_deep.rb")
        expect(result.ok):eq(false)
        expect(result.combined:find("This is nested too deeply to run on a computer.", 1, true)):ne(nil)
    end)
end)
