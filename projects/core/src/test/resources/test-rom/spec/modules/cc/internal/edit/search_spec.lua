-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

describe("cc.internal.edit.search", function()
    local search = require "cc.internal.edit.search"
    local lines = { "foo bar", "bar", "Foo foo" }

    describe("find_next", function()
        it("finds the next match", function()
            expect({ search.find_next(lines, "bar", 1, 1, false) }):same { 1, 5, 7 }
            expect({ search.find_next(lines, "bar", 1, 6, false) }):same { 2, 1, 3 }
        end)

        it("wraps around to the top", function()
            expect({ search.find_next(lines, "bar", 2, 2, false) }):same { 1, 5, 7 }
            expect({ search.find_next(lines, "foo", 3, 8, false) }):same { 1, 1, 3 }
        end)

        it("can ignore case", function()
            expect({ search.find_next(lines, "FOO", 2, 1, true) }):same { 3, 1, 3 }
            expect(search.find_next(lines, "FOO", 2, 1, false)):eq(nil)
        end)

        it("does not use patterns", function()
            local text = { "a.b", "axb" }
            expect({ search.find_next(text, ".", 2, 1, false) }):same { 1, 2, 2 }
            expect(search.find_next(text, "%a", 1, 1, false)):eq(nil)
        end)
    end)

    describe("find_previous", function()
        it("finds the previous match", function()
            expect({ search.find_previous(lines, "foo", 3, 5, false) }):same { 1, 1, 3 }
            expect({ search.find_previous(lines, "foo", 3, 8, false) }):same { 3, 5, 7 }
        end)

        it("wraps around to the bottom", function()
            expect({ search.find_previous(lines, "bar", 1, 1, false) }):same { 2, 1, 3 }
        end)
    end)

    describe("replace_line", function()
        it("replaces every match", function()
            expect({ search.replace_line("a.a.a", ".", "--", false) }):same { "a--a--a", 2 }
        end)

        it("can ignore case", function()
            expect({ search.replace_line("Foo foo", "FOO", "x", true) }):same { "x x", 2 }
        end)

        it("returns nothing without a match", function()
            expect(search.replace_line("abc", "d", "e", false)):eq(nil)
        end)
    end)

    it("checks whether text is a match", function()
        expect(search.is_match("Foo", "foo", true)):eq(true)
        expect(search.is_match("Foo", "foo", false)):eq(false)
    end)
end)
