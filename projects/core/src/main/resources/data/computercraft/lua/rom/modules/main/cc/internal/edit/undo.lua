-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Undo history for the `edit` program.

The history is a list of steps. Each step is a table with:

 - `edits`: A list of `{ y, x, removed, inserted }`. Each one replaced the text
   `removed` starting at line `y`, column `x`, with `inserted`. They are
   applied in order, and undone in reverse order.
 - `before`, `after`: The cursor and selection before and after the step.
 - `kind`: What made the step, used to merge runs of typing.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

-- table.move is missing on some older Lua runtimes.
local move = table.move or function(list, first, last, target)
    if target > first then
        for i = last, first, -1 do list[target + i - first] = list[i] end
    else
        for i = first, last do list[target + i - first] = list[i] end
    end
end

local function new(max_steps, max_bytes)
    return {
        n = 0,
        top = 0,
        saved = 0,
        open = false,
        size = 0,
        max_steps = max_steps or 1000,
        max_bytes = max_bytes or 4194304,
    }
end

local function step_size(step)
    local size = 64
    local edits = step.edits
    for i = 1, #edits do
        local edit = edits[i]
        size = size + #edit[3] + #edit[4] + 32
    end
    return size
end

local function trim(history)
    local drop = 0
    while history.n - drop > 1 and (history.n - drop > history.max_steps or history.size > history.max_bytes) do
        drop = drop + 1
        history.size = history.size - history[drop].size
    end
    if drop == 0 then return end

    local top = history.top
    move(history, drop + 1, top, 1)
    for i = top, top - drop + 1, -1 do history[i] = nil end

    history.n, history.top = history.n - drop, top - drop
    if history.saved >= 0 then
        history.saved = history.saved - drop
        if history.saved < 0 then history.saved = -1 end
    end
end

local function push(history, step)
    for i = history.top, history.n + 1, -1 do
        history.size = history.size - history[i].size
        history[i] = nil
    end
    if history.saved > history.n then history.saved = -1 end

    step.size = step_size(step)
    history.n = history.n + 1
    history.top = history.n
    history[history.n] = step
    history.size = history.size + step.size
    history.open = true

    trim(history)
end

local function current(history)
    if history.open and history.n == history.top and history.n > 0 then return history[history.n] end
    return nil
end

local function grow(history, bytes)
    local step = history[history.n]
    step.size = step.size + bytes
    history.size = history.size + bytes
end

local function seal(history)
    history.open = false
end

local function undo(history)
    history.open = false
    if history.n == 0 then return nil end

    local step = history[history.n]
    history.n = history.n - 1
    return step
end

local function redo(history)
    history.open = false
    if history.n == history.top then return nil end

    history.n = history.n + 1
    return history[history.n]
end

local function mark_saved(history)
    history.saved = history.n
    history.open = false
end

local function is_modified(history)
    return history.n ~= history.saved
end

return {
    new = new,
    push = push,
    current = current,
    grow = grow,
    seal = seal,
    undo = undo,
    redo = redo,
    mark_saved = mark_saved,
    is_modified = is_modified,
}
