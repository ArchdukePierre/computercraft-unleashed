-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Plain text search for the `edit` program.

Searches never use Lua patterns, and never match across lines.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local find, sub, lower = string.find, string.sub, string.lower
local concat = table.concat

local function prepare(query, ignore_case)
    if ignore_case then return lower(query) end
    return query
end

local function in_line(line, query, init, ignore_case)
    if ignore_case then line = lower(line) end
    return find(line, query, init, true)
end

local function last_in_line(line, query, limit, ignore_case)
    if ignore_case then line = lower(line) end
    local best_start, best_finish
    local pos = 1
    while true do
        local start, finish = find(line, query, pos, true)
        if not start or start >= limit then return best_start, best_finish end
        best_start, best_finish = start, finish
        pos = finish + 1
    end
end

local function find_next(lines, query, y, x, ignore_case)
    query = prepare(query, ignore_case)

    local start, finish = in_line(lines[y], query, x, ignore_case)
    if start then return y, start, finish end

    local n = #lines
    for i = y + 1, n do
        start, finish = in_line(lines[i], query, 1, ignore_case)
        if start then return i, start, finish end
    end
    for i = 1, y do
        start, finish = in_line(lines[i], query, 1, ignore_case)
        if start then
            if i == y and start >= x then return nil end
            return i, start, finish
        end
    end
    return nil
end

local function find_previous(lines, query, y, x, ignore_case)
    query = prepare(query, ignore_case)

    local start, finish = last_in_line(lines[y], query, x, ignore_case)
    if start then return y, start, finish end

    for i = y - 1, 1, -1 do
        start, finish = last_in_line(lines[i], query, math.huge, ignore_case)
        if start then return i, start, finish end
    end
    for i = #lines, y, -1 do
        start, finish = last_in_line(lines[i], query, math.huge, ignore_case)
        if start then
            if i == y and start < x then return nil end
            return i, start, finish
        end
    end
    return nil
end

local function is_match(text, query, ignore_case)
    if ignore_case then return lower(text) == lower(query) end
    return text == query
end

local function replace_line(line, query, replacement, ignore_case)
    query = prepare(query, ignore_case)
    local haystack = ignore_case and lower(line) or line

    local start, finish = find(haystack, query, 1, true)
    if not start then return nil end

    local parts, n, pos, count = {}, 0, 1, 0
    while start do
        parts[n + 1], parts[n + 2], n = sub(line, pos, start - 1), replacement, n + 2
        count, pos = count + 1, finish + 1
        start, finish = find(haystack, query, pos, true)
    end
    parts[n + 1] = sub(line, pos)
    return concat(parts), count
end

return {
    find_next = find_next,
    find_previous = find_previous,
    is_match = is_match,
    replace_line = replace_line,
}
