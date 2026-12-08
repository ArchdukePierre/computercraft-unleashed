-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

describe("cc.internal.edit.buffer", function()
    local buffer = require "cc.internal.edit.buffer"

    describe("from_string", function()
        it("splits lines", function()
            expect(buffer.from_string("a\nb")):same { "a", "b" }
        end)

        it("ignores a line break at the end", function()
            expect(buffer.from_string("a\nb\n")):same { "a", "b" }
            expect(buffer.from_string("a\n\n")):same { "a", "" }
        end)

        it("treats \\r\\n as one line break", function()
            expect(buffer.from_string("a\r\nb\r\n")):same { "a", "b" }
        end)

        it("keeps other \\r characters", function()
            expect(buffer.from_string("a\rb\r")):same { "a\rb\r" }
        end)

        it("keeps tabs", function()
            expect(buffer.from_string("\tx\n")):same { "\tx" }
        end)

        it("always has one line", function()
            expect(buffer.from_string("")):same { "" }
            expect(buffer.from_string("\n")):same { "" }
        end)
    end)

    describe("insert", function()
        it("inserts within a line", function()
            local lines = { "hello world" }
            expect({ buffer.insert(lines, 1, 6, ",") }):same { 1, 7 }
            expect(lines):same { "hello, world" }
        end)

        it("inserts several lines", function()
            local lines = { "ab", "cd" }
            expect({ buffer.insert(lines, 1, 2, "1\n2\n3") }):same { 3, 2 }
            expect(lines):same { "a1", "2", "3b", "cd" }
        end)

        it("inserts text ending in a line break", function()
            local lines = { "x" }
            expect({ buffer.insert(lines, 1, 1, "a\nb\tc\n") }):same { 3, 1 }
            expect(lines):same { "a", "b\tc", "x" }
        end)

        it("inserts at the end of the text", function()
            local lines = { "a", "b" }
            expect({ buffer.insert(lines, 2, 2, "\nc") }):same { 3, 2 }
            expect(lines):same { "a", "b", "c" }
        end)

        it("inserts a large paste", function()
            local parts = {}
            for i = 1, 50000 do parts[i] = "line " .. i end

            local lines = { "start", "end" }
            expect({ buffer.insert(lines, 1, 6, "\n" .. table.concat(parts, "\n")) }):same { 50001, 11 }
            expect(#lines):eq(50002)
            expect(lines[1]):eq("start")
            expect(lines[2]):eq("line 1")
            expect(lines[50001]):eq("line 50000")
            expect(lines[50002]):eq("end")
        end)
    end)

    describe("remove", function()
        it("removes within a line", function()
            local lines = { "hello, world" }
            expect(buffer.remove(lines, 1, 6, 1, 7)):eq(",")
            expect(lines):same { "hello world" }
        end)

        it("joins two lines", function()
            local lines = { "ab", "cd", "ef" }
            expect(buffer.remove(lines, 1, 3, 2, 1)):eq("\n")
            expect(lines):same { "abcd", "ef" }
        end)

        it("removes several lines", function()
            local lines = { "a1", "2", "3b", "cd" }
            expect(buffer.remove(lines, 1, 2, 3, 2)):eq("1\n2\n3")
            expect(lines):same { "ab", "cd" }
        end)

        it("removes the last lines", function()
            local lines = { "a", "b", "c" }
            expect(buffer.remove(lines, 1, 2, 3, 2)):eq("\nb\nc")
            expect(lines):same { "a" }
        end)
    end)

    describe("get_text", function()
        local lines = { "one", "two", "three" }
        it("gets text within a line", function()
            expect(buffer.get_text(lines, 2, 2, 2, 4)):eq("wo")
        end)

        it("gets text over several lines", function()
            expect(buffer.get_text(lines, 1, 2, 2, 2)):eq("ne\nt")
            expect(buffer.get_text(lines, 1, 1, 3, 6)):eq("one\ntwo\nthree")
        end)
    end)

    describe("end_of", function()
        it("finds the end of text on one line", function()
            expect({ buffer.end_of(3, 4, "abc") }):same { 3, 7 }
        end)

        it("finds the end of text over several lines", function()
            expect({ buffer.end_of(3, 4, "a\nbc") }):same { 4, 3 }
            expect({ buffer.end_of(3, 4, "a\n") }):same { 4, 1 }
        end)
    end)

    describe("words", function()
        it("finds the word around a column", function()
            expect({ buffer.word_at("local foo_1 = 2", 8) }):same { 7, 12 }
            expect({ buffer.word_at("a = b", 2) }):same { 1, 2 }
            expect({ buffer.word_at("a = b", 3) }):same { 3, 3 }
        end)

        it("moves by word", function()
            local line = "local x = foo.bar  "
            expect(buffer.word_right(line, 1)):eq(6)
            expect(buffer.word_right(line, 6)):eq(8)
            expect(buffer.word_right(line, 12)):eq(14)
            expect(buffer.word_left(line, 14)):eq(11)
            expect(buffer.word_left(line, 11)):eq(9)
            expect(buffer.word_left(line, 20)):eq(15)
        end)
    end)
end)
