-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Text storage for the `edit` program.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

The text is a list of lines, without their line breaks. A position is a line
number and a byte column, where the column may be one past the end of the line.

@local
]]

local find, sub, byte = string.find, string.sub, string.byte
local concat = table.concat

local move = table.move or function(list, first, last, target)
    if target > first then
        for i = last, first, -1 do list[target + i - first] = list[i] end
    else
        for i = first, last do list[target + i - first] = list[i] end
    end
end

local function split(text)
    local lines, n, pos = {}, 0, 1
    while true do
        local nl = find(text, "\n", pos, true)
        n = n + 1
        if not nl then
            lines[n] = sub(text, pos)
            return lines, n
        end
        lines[n] = sub(text, pos, nl - 1)
        pos = nl + 1
    end
end

local function from_string(contents)
    local lines, n, pos, len = {}, 0, 1, #contents
    while pos <= len do
        local nl = find(contents, "\n", pos, true)
        n = n + 1
        if nl then
            local last = nl - 1
            if last >= pos and byte(contents, last) == 13 then last = last - 1 end
            lines[n] = sub(contents, pos, last)
            pos = nl + 1
        else
            lines[n] = sub(contents, pos)
            pos = len + 1
        end
    end

    if n == 0 then lines[1] = "" end
    return lines
end

local function end_of(y, x, text)
    local count, pos = 0, 1
    while true do
        local nl = find(text, "\n", pos, true)
        if not nl then break end
        count, pos = count + 1, nl + 1
    end

    if count == 0 then return y, x + #text end
    return y + count, #text - pos + 2
end

local function get_text(lines, y1, x1, y2, x2)
    if y1 == y2 then return sub(lines[y1], x1, x2 - 1) end

    local first, last = sub(lines[y1], x1), sub(lines[y2], 1, x2 - 1)
    if y2 == y1 + 1 then return first .. "\n" .. last end
    return first .. "\n" .. concat(lines, "\n", y1 + 1, y2 - 1) .. "\n" .. last
end

local function insert(lines, y, x, text)
    local line = lines[y]
    if not find(text, "\n", 1, true) then
        lines[y] = sub(line, 1, x - 1) .. text .. sub(line, x)
        return y, x + #text
    end

    local new, count = split(text)
    local n = #lines
    if y < n then move(lines, y + 1, n, y + count) end

    local last = new[count]
    lines[y] = sub(line, 1, x - 1) .. new[1]
    for i = 2, count - 1 do lines[y + i - 1] = new[i] end
    lines[y + count - 1] = last .. sub(line, x)
    return y + count - 1, #last + 1
end

local function remove(lines, y1, x1, y2, x2)
    local removed = get_text(lines, y1, x1, y2, x2)
    lines[y1] = sub(lines[y1], 1, x1 - 1) .. sub(lines[y2], x2)

    if y2 > y1 then
        local n = #lines
        if y2 < n then move(lines, y2 + 1, n, y1 + 1) end
        for i = n, n - (y2 - y1) + 1, -1 do lines[i] = nil end
    end

    return removed
end

local function is_word(c)
    return c ~= nil and (c == 95 or (c >= 48 and c <= 57) or (c >= 65 and c <= 90) or (c >= 97 and c <= 122))
end

local function is_space(c)
    return c == 32 or c == 9
end

local function word_at(line, x)
    local s, e = x, x
    while is_word(byte(line, s - 1)) do s = s - 1 end
    while is_word(byte(line, e)) do e = e + 1 end
    return s, e
end

local function same_class(a, b)
    if is_word(a) then return is_word(b) end
    return b ~= nil and not is_word(b) and not is_space(b)
end

local function word_left(line, x)
    while x > 1 and is_space(byte(line, x - 1)) do x = x - 1 end
    local c = byte(line, x - 1)
    while x > 1 and same_class(c, byte(line, x - 1)) do x = x - 1 end
    return x
end

local function word_right(line, x)
    local len = #line
    while x <= len and is_space(byte(line, x)) do x = x + 1 end
    local c = byte(line, x)
    while x <= len and same_class(c, byte(line, x)) do x = x + 1 end
    return x
end

return {
    split = split,
    from_string = from_string,
    end_of = end_of,
    get_text = get_text,
    insert = insert,
    remove = remove,
    word_at = word_at,
    word_left = word_left,
    word_right = word_right,
}
