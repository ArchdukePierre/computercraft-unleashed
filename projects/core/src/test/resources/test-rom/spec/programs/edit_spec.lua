-- SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local helpers = require "test_helpers"
local capture, with_window, timeout = helpers.capture_program, helpers.with_window, helpers.timeout

describe("The edit program", function()
    local path = "/test-files/edit.lua"

    local function write_file(contents)
        local handle = fs.open(path, "wb")
        handle.write(contents)
        handle.close()
    end

    local function read_file(file)
        local handle = fs.open(file or path, "rb")
        local contents = handle.readAll()
        handle.close()
        return contents
    end

    local function edit(file, width, height, parent)
        local win = window.create(parent or term.current(), 1, 1, width or 40, height or 8, false)
        local co = coroutine.create(shell.run)
        local editor = { window = win }

        function editor.send(...)
            local old = term.redirect(win)
            local ok, err = coroutine.resume(co, ...)
            term.redirect(old)
            if not ok then error(err, 0) end
            return editor
        end

        function editor.line(y)
            return (win.getLine(y):gsub(" +$", ""))
        end

        function editor.status()
            return editor.line(height or 8)
        end

        function editor.dead()
            return coroutine.status(co) == "dead"
        end

        function editor.type(text)
            for char in text:gmatch(".") do editor.send("char", char) end
            return editor
        end

        function editor.press(key, ...)
            local mods = { ... }
            for i = 1, #mods do editor.send("key", mods[i], false) end
            editor.send("key", key, false)
            editor.send("key_up", key)
            for i = #mods, 1, -1 do editor.send("key_up", mods[i]) end
            return editor
        end

        function editor.ctrl(key, ...)
            return editor.press(key, keys.leftCtrl, ...)
        end

        function editor.tap_ctrl()
            editor.send("key", keys.leftCtrl, false)
            return editor.send("key_up", keys.leftCtrl)
        end

        function editor.menu(letter)
            editor.tap_ctrl()
            return editor.send("char", letter)
        end

        function editor.exit()
            editor.menu("e")
            expect(editor.dead()):describe("The editor has exited"):eq(true)
        end

        editor.send("edit " .. file)
        return editor
    end

    it("displays its usage when given no argument", function()
        expect(capture("edit"))
            :matches { ok = true, output = "Usage: edit <path>\n", error = "" }
    end)

    it("shows the file with line numbers and a status bar", function()
        write_file("print('hi')\nlocal x = 1\n")
        local editor = edit(path)
        expect(editor.line(1)):eq(" 1 print('hi')")
        expect(editor.line(2)):eq(" 2 local x = 1")
        expect(editor.line(3)):eq("")
        expect(editor.status()):eq("Press Ctrl for menu               Ln 1:1")
        editor.exit()
    end)

    it("hides line numbers on narrow screens", function()
        write_file("print('hi')\n")
        local editor = edit(path, 26)
        expect(editor.line(1)):eq("print('hi')")
        editor.exit()
    end)

    it("opens and closes the menu when Ctrl is tapped", function()
        write_file("")
        local editor = edit(path)
        editor.tap_ctrl()
        expect(editor.status()):eq("[Save] Run  Find  Replace  Go to  Exit")
        editor.press(keys.right)
        expect(editor.status()):eq(" Save [Run] Find  Replace  Go to  Exit")
        editor.tap_ctrl()
        expect(editor.status()):eq("Press Ctrl for menu               Ln 1:1")

        editor.ctrl(keys.a)
        expect(editor.status()):eq("Press Ctrl for menu               Ln 1:1")
        editor.exit()
    end)

    it("scrolls the menu to the chosen item on small screens", function()
        write_file("")
        local editor = edit(path, 20)
        editor.tap_ctrl()
        expect(editor.status()):eq("[Save] Run  Find  Re")
        for _ = 1, 5 do editor.press(keys.right) end
        expect(editor.status()):eq("eplace  Go to [Exit]")
        editor.send("key", keys.enter, false)
        expect(editor.dead()):eq(true)
    end)

    it("saves typed text", function()
        write_file("")
        local editor = edit(path)
        editor.type("hello")
        expect(editor.status()):eq("edit.lua *                        Ln 1:6")
        editor.menu("s")
        expect(editor.status()):eq("Saved to test-files/edit.lua      Ln 1:6")
        editor.exit()
        expect(read_file()):eq("hello\n")
    end)

    it("pastes text with several lines, tabs and a final line break", function()
        write_file("x\n")
        local editor = edit(path)
        editor.send("paste", "a", "a\nb\tc\n")
        expect(editor.line(1)):eq(" 1 a")
        expect(editor.line(2)):eq(" 2 b   c")
        expect(editor.line(3)):eq(" 3 x")
        expect(editor.status()):eq("edit.lua *                        Ln 3:1")
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("a\nb\tc\nx\n")
    end)

    it("reads pastes and key presses from the event queue", function()
        write_file("x\n")
        for _, event in ipairs {
            { "paste", "a", "a\nb\tc\n" },
            { "key", keys.leftCtrl, false }, { "key_up", keys.leftCtrl }, { "char", "s" },
            { "key", keys.leftCtrl, false }, { "key_up", keys.leftCtrl }, { "char", "e" },
        } do
            os.queueEvent(table.unpack(event))
        end

        with_window(40, 8, function()
            timeout(1, function() shell.run("edit " .. path) end)
        end)
        expect(read_file()):eq("a\nb\tc\nx\n")
    end)

    it("pastes only the first line on older hosts", function()
        write_file("x\n")
        local editor = edit(path)
        editor.send("paste", "a")
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("ax\n")
    end)

    it("pastes a large amount of text quickly", function()
        write_file("start\nend\n")
        local parts = {}
        for i = 1, 20000 do parts[i] = "line " .. i end
        local text = table.concat(parts, "\n") .. "\n"

        local editor = edit(path)
        editor.send("paste", "line 1", text)
        expect(editor.status()):eq("edit.lua *                    Ln 20001:1")
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq(text .. "start\nend\n")
    end)

    it("undoes and redoes a paste as one step", function()
        write_file("x\n")
        local editor = edit(path)
        editor.send("paste", "a", "a\nb\nc")
        editor.ctrl(keys.z)
        expect(editor.line(1)):eq(" 1 x")
        expect(editor.line(2)):eq("")
        expect(editor.status()):eq("edit.lua                          Ln 1:1")

        editor.ctrl(keys.y)
        expect(editor.line(3)):eq(" 3 cx")
        editor.ctrl(keys.z).ctrl(keys.z, keys.leftShift)
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("a\nb\ncx\n")
    end)

    it("undoes a run of typing as one step", function()
        write_file("")
        local editor = edit(path)
        editor.type("one")
        editor.press(keys.home)
        editor.type("two ")
        expect(editor.line(1)):eq(" 1 two one")

        editor.ctrl(keys.z)
        expect(editor.line(1)):eq(" 1 one")
        expect(editor.status()):eq("edit.lua *                        Ln 1:1")
        editor.ctrl(keys.z)
        expect(editor.line(1)):eq(" 1")
        editor.ctrl(keys.y).ctrl(keys.y)
        expect(editor.line(1)):eq(" 1 two one")
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("two one\n")
    end)

    it("selects with Shift and the arrow keys", function()
        write_file("hello world\n")
        local editor = edit(path)
        for _ = 1, 5 do editor.press(keys.right, keys.leftShift) end
        local _, _, background = editor.window.getLine(1)
        expect(background:sub(4, 9)):eq("77777f")

        editor.type("bye")
        expect(editor.line(1)):eq(" 1 bye world")

        editor.press(keys["end"]).press(keys.home, keys.leftShift).press(keys.right, keys.leftShift)
        editor.type("B")
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("bB\n")
    end)

    it("copies and cuts with the clipboard API", function()
        write_file("one\ntwo\n")
        local copied = {}
        stub(_G, "clipboard", {
            set = function(text)
                copied[#copied + 1] = text
                return true
            end,
        })

        local editor = edit(path)
        editor.press(keys.right, keys.leftShift).press(keys.right, keys.leftShift)
        editor.ctrl(keys.c)
        expect(copied):same { "on" }

        editor.press(keys.down)
        editor.ctrl(keys.x)
        expect(copied):same { "on", "two\n" }
        expect(editor.status()):eq("edit.lua *                        Ln 1:4")

        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("one\n")
    end)

    it("keeps its own clipboard when there is no clipboard API", function()
        write_file("one\n")
        stub(_G, "clipboard", nil)

        local editor = edit(path)
        editor.ctrl(keys.c)
        expect(editor.status()):eq("Copied (Shift+Insert to paste)    Ln 1:1")
        editor.press(keys.insert, keys.leftShift)
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("one\none\n")
    end)

    it("finds text, wrapping around to the top", function()
        write_file("a foo\nb\nc foo\n")
        local editor = edit(path)
        editor.ctrl(keys.f)
        expect(editor.status()):eq("Find:                                 Aa")
        editor.type("FOO")
        editor.press(keys.enter)
        expect(editor.status()):eq("Find: FOO                             Aa")

        editor.press(keys.enter)
        editor.tap_ctrl()
        expect(editor.status()):eq("Press Ctrl for menu               Ln 3:6")

        editor.ctrl(keys.f).press(keys.enter)
        editor.tap_ctrl()
        expect(editor.status()):eq("Press Ctrl for menu               Ln 1:6")

        editor.ctrl(keys.f).type("x").press(keys.enter)
        expect(editor.status()):eq("Find: foox                  Not found Aa")
        editor.tap_ctrl()
        editor.exit()
    end)

    it("can match case when finding text", function()
        write_file("Foo foo\n")
        local editor = edit(path)
        editor.ctrl(keys.f).press(keys.tab).type("foo").press(keys.enter)
        editor.tap_ctrl()
        expect(editor.status()):eq("Press Ctrl for menu               Ln 1:8")
        editor.exit()
    end)

    it("replaces every match as one step", function()
        write_file("foo bar foo\nfoo\n")
        local editor = edit(path)
        editor.ctrl(keys.h).type("foo").press(keys.enter).type("x").press(keys.enter)
        expect(editor.status()):eq("Replace? (Y)es (N)o (A)ll")
        editor.send("char", "a")
        expect(editor.status()):eq("Replaced 3 matches                Ln 1:4")
        expect(editor.line(1)):eq(" 1 x bar x")
        editor.menu("s")
        expect(read_file()):eq("x bar x\nx\n")

        editor.ctrl(keys.z)
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("foo bar foo\nfoo\n")
    end)

    it("replaces matches one at a time", function()
        write_file("foo foo foo\n")
        local editor = edit(path)
        editor.ctrl(keys.h).type("foo").press(keys.enter).type("bar").press(keys.enter)
        editor.type("yny")
        expect(editor.line(1)):eq(" 1 bar foo bar")

        expect(editor.status()):eq("Replace? (Y)es (N)o (A)ll")
        editor.tap_ctrl()
        expect(editor.status()):eq("edit.lua *                        Ln 1:8")
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("bar foo bar\n")
    end)

    it("goes to a line", function()
        write_file("1\n2\n3\n4\n5\n6\n7\n8\n9\n10\n")
        local editor = edit(path)
        editor.ctrl(keys.g).type("9").press(keys.enter)
        expect(editor.status()):eq("Press Ctrl for menu               Ln 9:1")
        editor.menu("g").type("2:2").press(keys.enter)
        expect(editor.status()):eq("Press Ctrl for menu               Ln 2:2")
        editor.exit()
    end)

    it("shows tabs as spaces, but saves them unchanged", function()
        write_file("\tx\n\t\ty\nab\tc\n")
        local editor = edit(path)
        expect(editor.line(1)):eq(" 1     x")
        expect(editor.line(2)):eq(" 2         y")
        expect(editor.line(3)):eq(" 3 ab  c")

        editor.press(keys.down).press(keys.down).press(keys.right).press(keys.right).press(keys.right)
        expect(editor.status()):eq("Press Ctrl for menu               Ln 3:5")
        editor.press(keys.up)
        expect(editor.status()):eq("Press Ctrl for menu               Ln 2:5")

        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("\tx\n\t\ty\nab\tc\n")
    end)

    it("uses the edit.tab_width setting", function()
        write_file("\tx\n")
        settings.set("edit.tab_width", 2)
        local ok, err = pcall(function()
            local editor = edit(path)
            expect(editor.line(1)):eq(" 1   x")
            editor.exit()
        end)
        settings.unset("edit.tab_width")
        if not ok then error(err, 0) end
    end)

    it("indents with Tab and unindents with Shift+Tab", function()
        write_file("a\nb\n\nc\n")
        local editor = edit(path)
        editor.press(keys.tab)
        expect(editor.line(1)):eq(" 1     a")

        for _ = 1, 3 do editor.press(keys.down, keys.leftShift) end
        editor.press(keys.tab)
        editor.press(keys.tab, keys.leftShift)
        editor.press(keys.tab, keys.leftShift)
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("a\nb\n\nc\n")
    end)

    it("auto-indents new lines", function()
        write_file("")
        local editor = edit(path)
        editor.type("if x then").press(keys.enter)
        editor.type("y()").press(keys.enter)
        editor.type("end").press(keys.enter)
        editor.type("f({").press(keys.enter)
        editor.type("1,").press(keys.enter)
        editor.type("})")
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("if x then\n    y()\nend\nf({\n    1,\n})\n")
    end)

    it("keeps the indent of words which start like end", function()
        write_file("")
        local editor = edit(path)
        editor.type("if x then").press(keys.enter)
        editor.type("ending = 1")
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("if x then\n    ending = 1\n")
    end)

    it("removes indents with Backspace and joins lines", function()
        write_file("a\n        b\nc\n")
        local editor = edit(path)
        editor.press(keys.down).press(keys["end"]).press(keys.left)
        editor.press(keys.backspace)
        expect(editor.line(2)):eq(" 2     b")
        editor.press(keys.backspace).press(keys.backspace)
        expect(editor.line(1)):eq(" 1 ab")
        editor.press(keys["end"]).press(keys.delete)
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("abc\n")
    end)

    it("places the cursor when clicked, and selects by dragging", function()
        write_file("hello world\nsecond\n")
        local editor = edit(path)
        editor.send("mouse_click", 1, 6, 1)
        expect(editor.status()):eq("Press Ctrl for menu               Ln 1:3")
        editor.send("mouse_drag", 1, 8, 2)
        editor.send("mouse_up", 1, 8, 2)
        editor.type("Y")
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("heYnd\n")
    end)

    it("scrolls with the mouse wheel", function()
        local lines = {}
        for i = 1, 20 do lines[i] = "line " .. i end
        write_file(table.concat(lines, "\n"))
        local editor = edit(path)
        editor.send("mouse_scroll", 1, 1, 1).send("mouse_scroll", 1, 1, 1)
        expect(editor.line(1)):eq(" 3 line 3")
        editor.exit()
    end)

    it("highlights long comments over several lines", function()
        write_file("--[[ start\nlocal x\n]] local y\n")
        local editor = edit(path)
        local _, line2 = editor.window.getLine(2)
        expect(line2:sub(4, 10)):eq("ddddddd")
        local _, line3 = editor.window.getLine(3)
        expect(line3:sub(4, 13)):eq("dd04444400")
        editor.exit()
    end)

    it("highlights matching brackets", function()
        write_file("f(a, { b })\n")
        local editor = edit(path)
        editor.press(keys.right)
        local _, _, background = editor.window.getLine(1)
        expect(background:sub(4, 14)):eq("f8ffffffff8")
        editor.press(keys["end"])
        _, _, background = editor.window.getLine(1)
        expect(background:sub(4, 14)):eq("f8ffffffff8")
        editor.exit()
    end)

    it("only uses greys on a basic computer", function()
        write_file("local x = 'a' -- b\nf(1)\n")
        local parent = setmetatable({
            isColour = function() return false end,
            isColor = function() return false end,
        }, { __index = term.current() })

        local editor = edit(path, 40, 8, parent)
        editor.press(keys.right, keys.leftShift).press(keys.down, keys.leftShift)
        for y = 1, 8 do
            local _, foreground, background = editor.window.getLine(y)
            expect(foreground:find("[^078f]")):describe("Text colours on line " .. y):eq(nil)
            expect(background:find("[^078f]")):describe("Background colours on line " .. y):eq(nil)
        end
        editor.exit()
    end)

    it("completes names at the end of a line", function()
        write_file("")
        local editor = edit(path)
        editor.type("pri")
        expect(editor.line(1)):eq(" 1 print(")
        editor.press(keys.tab)
        editor.menu("s")
        editor.exit()
        expect(read_file()):eq("print(\n")
    end)

    it("refuses to change read only files", function()
        local editor = edit("/rom/motd.txt")
        local first = editor.line(1)
        expect(editor.status()):str_match("^File is read only")

        editor.type("x")
        editor.send("paste", "y", "y\n")
        editor.press(keys.enter)
        expect(editor.line(1)):eq(first)

        editor.tap_ctrl()
        expect(editor.status()):eq("[Run] Find  Go to  Exit")
        editor.send("char", "e")
        expect(editor.dead()):eq(true)
    end)
end)
