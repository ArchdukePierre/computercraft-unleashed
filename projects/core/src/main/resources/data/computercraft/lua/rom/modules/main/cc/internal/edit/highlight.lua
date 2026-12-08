-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Lua syntax highlighting for the `edit` program.

Lines are lexed one at a time. Each line starts in a state, which says whether
it begins inside a long string or comment, and lexing a line gives the state
the next line starts in. These states are cached, so after an edit only the
lines from the edited one down need lexing again, stopping as soon as a line
starts in the same state as before.

This follows the same rules as [`cc.internal.syntax.lexer`], but only finds the
tokens needed for colouring and matching.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local find, sub, byte, rep = string.find, string.sub, string.byte, string.rep
local floor, max, min = math.floor, math.max, math.min

local move = table.move or function(list, first, last, target)
    if target > first then
        for i = last, first, -1 do list[target + i - first] = list[i] end
    else
        for i = first, last do list[target + i - first] = list[i] end
    end
end

local KEYWORD = 1
local STRING = 2
local COMMENT = 3
local NUMBER = 4
local BRACKET = 5

local keywords = {}
for word in ([[
    and break do else elseif end false for function goto if in local nil not or
    repeat return then true until while
]]):gmatch("%a+") do
    keywords[word] = true
end

local closers = {}
local function closer(level)
    local str = closers[level]
    if not str then
        str = "]" .. rep("=", level) .. "]"
        closers[level] = str
    end
    return str
end

local token_chars = "[^%s%+%*/%%%^#=<>:;,]"

local symbols = {}
for c in ("_+-*/%^#=<>:;,.\"'"):gmatch(".") do symbols[byte(c)] = true end

local function lex_number(line, pos)
    local exp_low, exp_high = 101, 69
    if byte(line, pos) == 48 then
        local c = byte(line, pos + 1)
        if c == 120 or c == 88 then
            pos = pos + 1
            exp_low, exp_high = 112, 80
        end
    end

    pos = pos + 1
    while true do
        local c = byte(line, pos)
        if c == exp_low or c == exp_high then
            pos = pos + 1
            c = byte(line, pos)
            if c == 43 or c == 45 then pos = pos + 1 end
        elseif c and ((c >= 48 and c <= 57) or (c >= 97 and c <= 102) or (c >= 65 and c <= 70) or c == 46) then
            pos = pos + 1
        else
            return pos - 1
        end
    end
end

local function lex_quoted(line, pos, quote)
    local pattern = quote == 34 and "[\\\"\r]" or "[\\'\r]"
    while true do
        local found = find(line, pattern, pos)
        if not found then return #line, 0 end

        local c = byte(line, found)
        if c == quote then
            return found, 0
        elseif c == 13 then
            return found - 1, 0
        end

        local escaped = byte(line, found + 1)
        if not escaped then
            return found, quote == 34 and -1 or -2
        elseif escaped == 122 then
            local next = find(line, "%S", found + 2)
            if not next then return #line, quote == 34 and -3 or -4 end
            pos = next
        else
            pos = found + 2
        end
    end
end

local function is_word_or_dot(c)
    return c ~= nil and (c == 95 or c == 46 or (c >= 48 and c <= 57) or (c >= 65 and c <= 90) or (c >= 97 and c <= 122))
end

local function number_through(line, token, pos)
    local c = byte(line, pos - 1)
    if c ~= 101 and c ~= 69 and c ~= 112 and c ~= 80 then return nil end

    local start = pos - 1
    while start > token and is_word_or_dot(byte(line, start - 1)) do start = start - 1 end

    while start < pos do
        c = byte(line, start)
        local next = byte(line, start + 1)
        if (c >= 48 and c <= 57) or (c == 46 and next and next >= 48 and next <= 57) then
            local finish = lex_number(line, start)
            if finish >= pos then return finish end
            start = finish + 1
        elseif c == 46 then
            if next ~= 46 then
                start = start + 1
            elseif byte(line, start + 2) == 46 then
                start = start + 3
            else
                start = start + 2
            end
        else
            local _, finish = find(line, "^[%w_]+", start)
            if finish >= pos - 1 then return nil end
            start = finish + 1
        end
    end
    return nil
end

local function in_error(line, token, pos)
    for i = pos - 1, token, -1 do
        local c = byte(line, i)
        if c == 32 or (c >= 9 and c <= 13) or (c >= 48 and c <= 57) or (c >= 65 and c <= 90) or (c >= 97 and c <= 122)
            or c == 40 or c == 41 or c == 91 or c == 93 or c == 123 or c == 125 then
            return false
        elseif not symbols[c] and not (c == 126 and byte(line, i + 1) == 61) then
            return true
        end
    end
    return false
end

local function scan_state(line, pos)
    local len, token = #line, pos
    local double, single = find(line, "\"", pos, true), find(line, "'", pos, true)
    local dash, bracket = find(line, "-", pos, true), find(line, "[", pos, true)
    while true do
        local start = double or len + 1
        if single and single < start then start = single end
        if dash and dash < start then start = dash end
        if bracket and bracket < start then start = bracket end
        if start > len then return 0 end

        local c = byte(line, start)
        if c ~= 91 and in_error(line, token, start) then
            local stop = find(line, "[%s%w(){}%[%]]", start + 1)
            if not stop then return 0 end
            pos = stop
        elseif c == 34 or c == 39 then
            local finish, next_state = lex_quoted(line, start + 1, c)
            if next_state ~= 0 then return next_state end
            pos = finish + 1
        elseif c == 45 then
            local finish = number_through(line, token, start)
            if finish then
                pos = finish + 1
            elseif byte(line, start + 1) == 45 then
                local open_start, open_end = find(line, "^%[=*%[", start + 2)
                if open_start then
                    local level = open_end - open_start - 1
                    local _, close = find(line, closer(level), open_end + 1, true)
                    if not close then return 2 + 2 * level end
                    pos = close + 1
                else
                    local cr = find(line, "\r", start + 2, true)
                    if not cr then return 0 end
                    pos = cr + 1
                end
            else
                pos = start + 1
            end
        elseif c == 91 then
            local next = byte(line, start + 1)
            local _, open_end
            if next == 91 or next == 61 then _, open_end = find(line, "^%[=*%[", start) end
            if open_end then
                local level = open_end - start - 1
                local _, close = find(line, closer(level), open_end + 1, true)
                if not close then return 1 + 2 * level end
                pos = close + 1
            elseif next == 61 then
                local _, equals = find(line, "^=*", start + 1)
                pos = equals + 2
            else
                pos = start + 1
            end
        end

        token = pos
        if double and double < pos then double = find(line, "\"", pos, true) end
        if single and single < pos then single = find(line, "'", pos, true) end
        if dash and dash < pos then dash = find(line, "-", pos, true) end
        if bracket and bracket < pos then bracket = find(line, "[", pos, true) end
    end
end

local function lex(line, state, out)
    local pos, n, len = 1, 0, #line

    if state ~= 0 then
        local finish, next_state
        if state > 0 then
            local _, close = find(line, closer(floor((state - 1) / 2)), 1, true)
            finish, next_state = close or len, close and 0 or state
            if out and finish >= 1 then
                out[1], out[2], out[3], n = 1, finish, state % 2 == 1 and STRING or COMMENT, 3
            end
        else
            local quote = (state == -1 or state == -3) and 34 or 39
            local start = 1
            if state <= -3 then start = find(line, "%S") end
            if start then
                finish, next_state = lex_quoted(line, start, quote)
            else
                finish, next_state = len, state
            end
            if out and finish >= 1 then out[1], out[2], out[3], n = 1, finish, STRING, 3 end
        end

        if next_state ~= 0 then return next_state, n end
        pos = finish + 1
    end

    if not out then return scan_state(line, pos), 0 end

    while true do
        local start = find(line, token_chars, pos)
        if not start then return 0, n end

        local c = byte(line, start)
        local finish, kind = start, nil
        if c == 34 or c == 39 then
            local next_state
            finish, next_state = lex_quoted(line, start + 1, c)
            kind = STRING
            if next_state ~= 0 then
                out[n + 1], out[n + 2], out[n + 3] = start, finish, kind
                return next_state, n + 3
            end
        elseif c == 45 then
            if byte(line, start + 1) == 45 then
                kind = COMMENT
                local open_start, open_end = find(line, "^%[=*%[", start + 2)
                if open_start then
                    local level = open_end - open_start - 1
                    local _, close = find(line, closer(level), open_end + 1, true)
                    if not close then
                        out[n + 1], out[n + 2], out[n + 3] = start, len, kind
                        return 2 + 2 * level, n + 3
                    end
                    finish = close
                else
                    local cr = find(line, "\r", start + 2, true)
                    finish = cr and cr - 1 or len
                end
            end
        elseif c == 91 then
            local _, open_end = find(line, "^%[=*%[", start)
            if open_end then
                kind = STRING
                local level = open_end - start - 1
                local _, close = find(line, closer(level), open_end + 1, true)
                if not close then
                    out[n + 1], out[n + 2], out[n + 3] = start, len, kind
                    return 1 + 2 * level, n + 3
                end
                finish = close
            elseif byte(line, start + 1) == 61 then
                local _, equals = find(line, "^=*", start + 1)
                finish = min(equals + 1, len)
            else
                kind = BRACKET
            end
        elseif c == 46 then
            local next = byte(line, start + 1)
            if next and next >= 48 and next <= 57 then
                finish, kind = lex_number(line, start), NUMBER
            elseif next == 46 then
                finish = byte(line, start + 2) == 46 and start + 2 or start + 1
            end
        elseif c >= 48 and c <= 57 then
            finish, kind = lex_number(line, start), NUMBER
        elseif c == 40 or c == 41 or c == 123 or c == 125 or c == 93 then
            kind = BRACKET
        elseif c == 95 or (c >= 65 and c <= 90) or (c >= 97 and c <= 122) then
            local _, word_end = find(line, "^[%w_]+", start)
            finish = word_end
            if keywords[sub(line, start, finish)] then kind = KEYWORD end
        elseif c == 126 and byte(line, start + 1) == 61 then
            finish = start + 1
        else
            local stop = find(line, "[%s%w(){}%[%]]", start + 1)
            finish = stop and stop - 1 or len
            local text = sub(line, start, finish)
            if text == "&&" or text == "||" or text == "!" then kind = KEYWORD end
        end

        if kind then out[n + 1], out[n + 2], out[n + 3], n = start, finish, kind, n + 3 end
        pos = finish + 1
    end
end

local function new_cache(lines)
    return {
        lines = lines,
        states = { 0 },
        valid = 1,
        lo = 1, hi = 0,
    }
end

local function get_state(cache, y)
    local valid = cache.valid
    if valid >= y then return cache.states[y] end

    local states, lines, lo, hi = cache.states, cache.lines, cache.lo, cache.hi
    while valid < y do
        local state = lex(lines[valid], states[valid])
        valid = valid + 1
        if valid >= lo and valid <= hi and states[valid] == state then
            valid = hi
        else
            states[valid] = state
        end
    end

    cache.valid = valid
    return states[y]
end

local function changed(cache, y1, y2, count)
    local valid, lo, hi = cache.valid, cache.lo, cache.hi
    local delta = count - (y2 - y1)
    local run_lo, run_hi = 1, 0

    if y1 >= valid and lo <= hi and lo <= y1 then
        run_lo, run_hi = lo, min(hi, y1)
    else
        if y2 < valid then
            run_lo, run_hi = y2 + 1, valid

            if lo <= valid + 1 and hi > valid then
                local line = cache.lines[valid + delta]
                if line and lex(line, cache.states[valid]) == cache.states[valid + 1] then run_hi = hi end
            end
        elseif lo <= hi and hi > y2 then
            run_lo, run_hi = max(lo, y2 + 1), hi
        end

        if run_lo <= run_hi and delta ~= 0 then
            move(cache.states, run_lo, run_hi, run_lo + delta)
        end
        run_lo, run_hi = run_lo + delta, run_hi + delta
        if y1 < valid then cache.valid = y1 end
    end

    if run_lo > run_hi then run_lo, run_hi = 1, 0 end
    cache.lo, cache.hi = run_lo, run_hi
end

local function opens(word)
    return word == "function" or word == "then" or word == "do" or word == "repeat"
        or word == "(" or word == "{" or word == "["
end

local function closes(word)
    return word == "end" or word == "until" or word == "elseif" or word == ")" or word == "}" or word == "]"
end

local tokens = {}

local function opens_block(text, state)
    local _, n = lex(text, state, tokens)
    local depth = 0
    for i = 1, n, 3 do
        local kind = tokens[i + 2]
        if kind == KEYWORD or kind == BRACKET then
            local word = sub(text, tokens[i], tokens[i + 1])
            if opens(word) then
                depth = depth + 1
            elseif word == "else" then
                if depth == 0 then depth = 1 end
            elseif closes(word) and depth > 0 then
                depth = depth - 1
            end
        end
    end
    return depth > 0
end

local bracket_close = { [40] = 41, [91] = 93, [123] = 125 }
local bracket_open = { [41] = 40, [93] = 91, [125] = 123 }
local block_start = { ["function"] = true, ["if"] = true, ["for"] = true, ["while"] = true, ["repeat"] = true }

local function scan_brackets_forward(cache, y, after, open, close, limit)
    local lines, depth = cache.lines, 1
    local state = get_state(cache, y)
    local last = min(#lines, y + limit)
    for line_y = y, last do
        local line = lines[line_y]
        local next_state, n = lex(line, state, tokens)
        for i = 1, n, 3 do
            local start = tokens[i]
            if tokens[i + 2] == BRACKET and (line_y > y or start > after) then
                local c = byte(line, start)
                if c == open then
                    depth = depth + 1
                elseif c == close then
                    depth = depth - 1
                    if depth == 0 then return { line_y, start, start } end
                end
            end
        end
        state = next_state
    end
    return nil, last == #lines
end

local function scan_brackets_backward(cache, y, before, open, close, limit)
    local lines, depth = cache.lines, 1
    local first = max(1, y - limit)
    for line_y = y, first, -1 do
        local line = lines[line_y]
        local _, n = lex(line, get_state(cache, line_y), tokens)
        for i = n - 2, 1, -3 do
            local start = tokens[i]
            if tokens[i + 2] == BRACKET and (line_y < y or start < before) then
                local c = byte(line, start)
                if c == close then
                    depth = depth + 1
                elseif c == open then
                    depth = depth - 1
                    if depth == 0 then return { line_y, start, start } end
                end
            end
        end
    end
    return nil, first == 1
end

local function scan_block_forward(cache, y, after, word, limit)
    local lines = cache.lines
    local depth, pending_do = 1, (word == "for" or word == "while") and 1 or 0
    local state = get_state(cache, y)
    local last = min(#lines, y + limit)
    for line_y = y, last do
        local line = lines[line_y]
        local next_state, n = lex(line, state, tokens)
        for i = 1, n, 3 do
            local start, finish = tokens[i], tokens[i + 1]
            if tokens[i + 2] == KEYWORD and (line_y > y or start > after) then
                local w = sub(line, start, finish)
                if w == "function" or w == "if" or w == "repeat" then
                    depth = depth + 1
                elseif w == "for" or w == "while" then
                    depth, pending_do = depth + 1, pending_do + 1
                elseif w == "do" then
                    if pending_do > 0 then pending_do = pending_do - 1 else depth = depth + 1 end
                elseif w == "end" or w == "until" then
                    depth = depth - 1
                    if depth == 0 then return { line_y, start, finish } end
                end
            end
        end
        state = next_state
    end
    return nil, last == #lines
end

local function scan_block_backward(cache, y, before, limit)
    local lines = cache.lines
    local first = max(1, y - limit)
    local stack, top, pending_do = {}, 0, 0
    local state = get_state(cache, first)
    for line_y = first, y do
        local line = lines[line_y]
        local next_state, n = lex(line, state, tokens)
        for i = 1, n, 3 do
            local start, finish = tokens[i], tokens[i + 1]
            if line_y == y and start >= before then break end
            if tokens[i + 2] == KEYWORD then
                local w = sub(line, start, finish)
                if block_start[w] or (w == "do" and pending_do == 0) then
                    top = top + 1
                    stack[top] = { line_y, start, finish }
                    if w == "for" or w == "while" then pending_do = pending_do + 1 end
                elseif w == "do" then
                    pending_do = pending_do - 1
                elseif (w == "end" or w == "until") and top > 0 then
                    stack[top] = nil
                    top = top - 1
                end
            end
        end
        state = next_state
    end

    if top > 0 then return stack[top] end
    return nil, first == 1
end

local function find_match(cache, y, x, limit)
    limit = limit or 1000
    local line = cache.lines[y]
    local _, n = lex(line, get_state(cache, y), tokens)

    local at, before, word_start, word_end, word
    for i = 1, n, 3 do
        local start, finish, kind = tokens[i], tokens[i + 1], tokens[i + 2]
        if start > x then break end
        if kind == BRACKET then
            if start == x then at = start elseif start == x - 1 then before = start end
        elseif kind == KEYWORD and finish >= x - 1 then
            local w = sub(line, start, finish)
            if block_start[w] or w == "end" or w == "until" then word_start, word_end, word = start, finish, w end
        end
    end

    local bracket = at or before

    if bracket then
        local c = byte(line, bracket)
        local match, searched
        if bracket_close[c] then
            match, searched = scan_brackets_forward(cache, y, bracket, c, bracket_close[c], limit)
        else
            match, searched = scan_brackets_backward(cache, y, bracket, bracket_open[c], c, limit)
        end
        return { y, bracket, bracket }, match, searched or false, true
    elseif word then
        local match, searched
        if word == "end" or word == "until" then
            match, searched = scan_block_backward(cache, y, word_start, limit)
        else
            match, searched = scan_block_forward(cache, y, word_end, word, limit)
        end
        return { y, word_start, word_end }, match, searched or false, false
    end

    return nil
end

return {
    KEYWORD = KEYWORD,
    STRING = STRING,
    COMMENT = COMMENT,
    NUMBER = NUMBER,
    BRACKET = BRACKET,

    lex = lex,
    new_cache = new_cache,
    get_state = get_state,
    changed = changed,
    opens_block = opens_block,
    find_match = find_match,
}
