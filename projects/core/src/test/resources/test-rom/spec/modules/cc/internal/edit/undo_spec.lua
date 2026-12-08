-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

describe("cc.internal.edit.undo", function()
    local undo = require "cc.internal.edit.undo"

    local function step(size)
        return { edits = { { 1, 1, "", ("x"):rep(size or 1) } } }
    end

    it("undoes and redoes steps", function()
        local history = undo.new()
        local a, b = step(), step()
        undo.push(history, a)
        undo.push(history, b)

        expect(undo.undo(history)):eq(b)
        expect(undo.undo(history)):eq(a)
        expect(undo.undo(history)):eq(nil)
        expect(undo.redo(history)):eq(a)
        expect(undo.redo(history)):eq(b)
        expect(undo.redo(history)):eq(nil)
    end)

    it("forgets undone steps when a new step is added", function()
        local history = undo.new()
        local a, b, c = step(), step(), step()
        undo.push(history, a)
        undo.push(history, b)
        undo.undo(history)
        undo.push(history, c)

        expect(undo.redo(history)):eq(nil)
        expect(undo.undo(history)):eq(c)
        expect(undo.undo(history)):eq(a)
    end)

    it("only lets the newest step grow", function()
        local history = undo.new()
        local a = step()
        undo.push(history, a)
        expect(undo.current(history)):eq(a)

        undo.seal(history)
        expect(undo.current(history)):eq(nil)

        undo.push(history, step())
        undo.undo(history)
        expect(undo.current(history)):eq(nil)
    end)

    it("tracks unsaved changes", function()
        local history = undo.new()
        expect(undo.is_modified(history)):eq(false)

        undo.push(history, step())
        expect(undo.is_modified(history)):eq(true)

        undo.mark_saved(history)
        expect(undo.is_modified(history)):eq(false)
        expect(undo.current(history)):eq(nil)

        undo.undo(history)
        expect(undo.is_modified(history)):eq(true)
        undo.redo(history)
        expect(undo.is_modified(history)):eq(false)

        undo.undo(history)
        undo.push(history, step())
        undo.undo(history)
        expect(undo.is_modified(history)):eq(true)
    end)

    it("keeps a limited number of steps", function()
        local history = undo.new(3)
        local steps = {}
        for i = 1, 5 do
            steps[i] = step()
            undo.push(history, steps[i])
        end

        expect(undo.undo(history)):eq(steps[5])
        expect(undo.undo(history)):eq(steps[4])
        expect(undo.undo(history)):eq(steps[3])
        expect(undo.undo(history)):eq(nil)
    end)

    it("keeps a limited amount of text, but always the newest step", function()
        local history = undo.new(100, 1000)
        local small, big = step(10), step(5000)
        undo.push(history, small)
        undo.push(history, big)

        expect(undo.undo(history)):eq(big)
        expect(undo.undo(history)):eq(nil)
    end)

    it("forgets the saved state once it is dropped", function()
        local history = undo.new(2)
        for _ = 1, 3 do undo.push(history, step()) end
        undo.undo(history)
        undo.undo(history)
        expect(undo.undo(history)):eq(nil)
        expect(undo.is_modified(history)):eq(true)
    end)
end)
