-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Drawing for the `edit` program.

The text is drawn one row at a time with [`term.blit`]. Each row remembers what
it last showed, so only rows which changed are drawn again.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local highlight = require "cc.internal.edit.highlight"

local find, sub, rep, format = string.find, string.sub, string.rep, string.format
local concat = table.concat
local max, min = math.max, math.min

local function theme(colour)
    local function pick(col, mono) return colours.toBlit(colour and col or mono) end
    return {
        colour = colour,
        text = pick(colours.white, colours.white),
        background = pick(colours.black, colours.black),
        [highlight.KEYWORD] = pick(colours.yellow, colours.white),
        [highlight.STRING] = pick(colours.red, colours.white),
        [highlight.COMMENT] = pick(colours.green, colours.lightGrey),
        [highlight.NUMBER] = pick(colours.magenta, colours.white),
        [highlight.BRACKET] = pick(colours.white, colours.white),
        selection = pick(colours.grey, colours.grey),
        match_text = pick(colours.black, colours.black),
        match_background = pick(colours.lightGrey, colours.lightGrey),
        error_text = pick(colours.white, colours.white),
        error_background = pick(colours.red, colours.grey),
        gutter = pick(colours.grey, colours.grey),
        gutter_current = pick(colours.white, colours.white),
        completion_text = pick(colours.white, colours.white),
        completion_background = pick(colours.grey, colours.grey),
        highlight = pick(colours.yellow, colours.white),
        error = pick(colours.red, colours.white),
        dim = pick(colours.grey, colours.grey),
    }
end

local function display_col(line, x, tab_width)
    local col, pos = 0, 1
    while true do
        local tab = find(line, "\t", pos, true)
        if not tab or tab >= x then return col + (x - pos) + 1 end
        col = col + (tab - pos)
        col = col + tab_width - col % tab_width
        pos = tab + 1
    end
end

local function byte_at(line, col, tab_width)
    if col < 1 then return 1 end
    local used, pos, len = 0, 1, #line
    while true do
        local tab = find(line, "\t", pos, true)
        local run = (tab or len + 1) - pos
        if col <= used + run then return pos + (col - used) - 1 end
        used = used + run
        if not tab then return len + 1 end

        local width = tab_width - used % tab_width
        if col <= used + width then return tab end
        used = used + width
        pos = tab + 1
    end
end

local function expand_tabs(line, tab_width)
    if not find(line, "\t", 1, true) then return line end
    local parts, n, col, pos = {}, 0, 0, 1
    while true do
        local tab = find(line, "\t", pos, true)
        if not tab then
            parts[n + 1] = sub(line, pos)
            return concat(parts)
        end
        local width = tab_width - (col + tab - pos) % tab_width
        parts[n + 1], parts[n + 2], n = sub(line, pos, tab - 1), rep(" ", width), n + 2
        col, pos = col + (tab - pos) + width, tab + 1
    end
end

local function selection(ed)
    local ay, ax, y, x = ed.ay, ed.ax, ed.y, ed.x
    if not ay or (ay == y and ax == x) then return nil end
    if ay < y or (ay == y and ax < x) then return ay, ax, y, x end
    return y, x, ay, ax
end

local spans = {}

local function draw_row(ed, row, y1, x1, y2, x2)
    local theme, cache = ed.theme, ed.rows[row]
    if not cache then
        cache = {}
        ed.rows[row] = cache
    end

    local w, gutter = ed.w, ed.gutter
    local y = ed.scroll_y + row
    local line = ed.lines[y]
    if not line then
        if cache.empty and cache.epoch == ed.epoch then return end
        cache.empty, cache.epoch, cache.line = true, ed.epoch, nil
        term.setCursorPos(1, row)
        term.blit(rep(" ", w), rep(theme.text, w), rep(theme.background, w))
        return
    end

    local state = highlight.get_state(ed.cache, y)

    local sel_start, sel_end, sel_break
    if y1 and y >= y1 and y <= y2 then
        sel_start = y == y1 and x1 or 1
        sel_end = y == y2 and x2 or #line + 1
        sel_break = y < y2
    end

    local marks
    if ed.marks then
        for i = 1, #ed.marks do
            local mark = ed.marks[i]
            if mark[1] == y then marks = (marks or "") .. mark[2] .. ":" .. mark[3] .. ":" .. mark[4] .. ";" end
        end
    end

    local current = y == ed.y
    local completion = current and ed.completion or nil

    if not cache.empty and cache.epoch == ed.epoch and cache.line == line and cache.y == y
        and cache.state == state and cache.sel_start == sel_start and cache.sel_end == sel_end
        and cache.sel_break == sel_break and cache.marks == marks and cache.current == current
        and cache.completion == completion then
        return
    end

    cache.empty, cache.epoch, cache.line, cache.y, cache.state = false, ed.epoch, line, y, state
    cache.sel_start, cache.sel_end, cache.sel_break = sel_start, sel_end, sel_break
    cache.marks, cache.current, cache.completion = marks, current, completion

    local _, n = highlight.lex(line, state, spans)
    local tab_width, width = ed.tab_width, w - gutter
    local first, last = ed.scroll_x + 1, ed.scroll_x + width
    local text, fg, bg = {}, {}, {}

    local len, b, col = #line, 1, 0
    local has_tab = find(line, "\t", 1, true) ~= nil
    if not has_tab and first > 1 then b, col = first, first - 1 end

    local span = 1
    while b <= len and col < last do
        while span < n and spans[span + 1] < b do span = span + 3 end
        local f, g = theme.text, theme.background
        if span < n and spans[span] <= b then f = theme[spans[span + 2]] end
        if sel_start and b >= sel_start and b < sel_end then g = theme.selection end
        if marks then
            for i = 1, #ed.marks do
                local mark = ed.marks[i]
                if mark[1] == y and b >= mark[2] and b <= mark[3] then
                    if mark[4] == "error" then
                        f, g = theme.error_text, theme.error_background
                    else
                        f, g = theme.match_text, theme.match_background
                    end
                end
            end
        end

        local c, cells = sub(line, b, b), 1
        if c == "\t" then c, cells = " ", tab_width - col % tab_width end
        for _ = 1, cells do
            col = col + 1
            if col >= first and col <= last then
                local i = col - first + 1
                text[i], fg[i], bg[i] = c, f, g
            end
        end
        b = b + 1
    end

    if b > len then
        local line_end = has_tab and col or len
        if sel_break then
            line_end = line_end + 1
            if line_end >= first and line_end <= last then
                local i = line_end - first + 1
                text[i], fg[i], bg[i] = " ", theme.text, theme.selection
            end
        end

        if completion then
            for j = 1, #completion do
                local cell = line_end + j
                if cell > last then break end
                if cell >= first then
                    local i = cell - first + 1
                    text[i], fg[i], bg[i] = sub(completion, j, j), theme.completion_text, theme.completion_background
                end
            end
        end
    end

    for i = 1, width do
        if not text[i] then text[i], fg[i], bg[i] = " ", theme.text, theme.background end
    end

    local gutter_text, gutter_fg, gutter_bg = "", "", ""
    if gutter > 0 then
        gutter_text = format("%" .. (gutter - 1) .. "d ", y)
        gutter_fg = rep(current and theme.gutter_current or theme.gutter, gutter)
        gutter_bg = rep(theme.background, gutter)
    end

    term.setCursorPos(1, row)
    term.blit(gutter_text .. concat(text), gutter_fg .. concat(fg), gutter_bg .. concat(bg))
end

local function render(width, theme, pieces)
    local text, fg = {}, {}
    for i = 1, #pieces, 2 do
        local str = pieces[i]
        text[#text + 1], fg[#fg + 1] = str, rep(pieces[i + 1], #str)
    end

    local t, f = concat(text), concat(fg)
    if #t < width then t, f = t .. rep(" ", width - #t), f .. rep(theme.text, width - #t) end
    return sub(t, 1, width), sub(f, 1, width), rep(theme.background, width)
end

local function add(pieces, str, colour)
    pieces[#pieces + 1], pieces[#pieces + 2] = str, colour
end

local function menu_bar(ed)
    local theme, w, menu = ed.theme, ed.w, ed.menu
    local pieces, len, start, finish = {}, 0, nil, nil
    for i, item in ipairs(menu.items) do
        if i == menu.selected then
            start = len + 1
            add(pieces, "[", theme.highlight)
            add(pieces, item, theme.text)
            add(pieces, "]", theme.highlight)
            finish = len + #item + 2
        else
            add(pieces, " " .. item .. " ", theme.text)
        end
        len = len + #item + 2
    end

    local offset = ed.menu_offset or 0
    if start then
        if start - offset < 1 then offset = start - 1 end
        if finish - offset > w then offset = finish - w end
    end
    offset = max(0, min(offset, len - w))
    ed.menu_offset = offset

    local text, fg = render(len + w, theme, pieces)
    return sub(text, offset + 1, offset + w), sub(fg, offset + 1, offset + w), rep(theme.background, w)
end

local function prompt_bar(ed)
    local theme, w, prompt = ed.theme, ed.w, ed.prompt

    local right, right_len = {}, 0
    if prompt.note then
        add(right, " " .. prompt.note, theme.error)
        right_len = right_len + #prompt.note + 1
    end
    if prompt.case then
        add(right, " Aa", ed.ignore_case and theme.dim or theme.highlight)
        right_len = right_len + 3
    end

    local pieces, used, cursor = {}, #prompt.label, nil
    add(pieces, prompt.label, theme.highlight)
    if not prompt.ask then
        local room = w - used - right_len - 1
        if room < 1 then right, right_len, room = {}, 0, max(1, w - used - 1) end

        local pos, scroll = prompt.pos, prompt.scroll or 0
        if pos - scroll > room then scroll = pos - room end
        if pos - scroll < 1 then scroll = pos - 1 end
        prompt.scroll = scroll

        local visible = sub(prompt.text, scroll + 1, scroll + room)
        add(pieces, visible, theme.text)
        used = used + #visible
        cursor = min(w, #prompt.label + pos - scroll)
    end

    if right_len > 0 and used + right_len <= w then
        add(pieces, rep(" ", w - used - right_len), theme.text)
        for i = 1, #right do pieces[#pieces + 1] = right[i] end
    end

    local text, fg, bg = render(w, theme, pieces)
    return text, fg, bg, cursor
end

local function status_bar(ed)
    local theme, w = ed.theme, ed.w
    local position = ed.y .. ":" .. display_col(ed.lines[ed.y], ed.x, ed.tab_width)
    local right_len = #position + 3

    local pieces, used = {}, 0
    if ed.message then
        add(pieces, ed.message, ed.message_ok and theme.highlight or theme.error)
        used = #ed.message
        if used + 1 + right_len > w then return render(w, theme, pieces) end
    else
        local name = ed.name
        local modified = ed.modified and " *" or ""
        local read_only = ed.read_only and " (read only)" or ""
        if #name + #modified + #read_only + 1 + right_len > w then read_only = "" end
        local room = max(0, w - right_len - 1 - #modified)
        if #name > room then name = sub(name, 1, room) end

        add(pieces, name, theme.text)
        add(pieces, modified, theme.highlight)
        add(pieces, read_only, theme.dim)
        used = #name + #modified + #read_only
    end

    add(pieces, rep(" ", max(0, w - used - right_len)), theme.text)
    add(pieces, "Ln ", theme.highlight)
    add(pieces, position, theme.text)
    return render(w, theme, pieces)
end

local function draw(ed)
    local th = ed.h - 1
    local y1, x1, y2, x2 = selection(ed)
    for row = 1, th do draw_row(ed, row, y1, x1, y2, x2) end

    local text, fg, bg, cursor
    if ed.menu then
        text, fg, bg = menu_bar(ed)
    elseif ed.prompt then
        text, fg, bg, cursor = prompt_bar(ed)
    else
        text, fg, bg = status_bar(ed)
    end

    local status = ed.status_cache
    if not status or status[1] ~= text or status[2] ~= fg or status[3] ~= bg or status[4] ~= ed.epoch then
        ed.status_cache = { text, fg, bg, ed.epoch }
        term.setCursorPos(1, ed.h)
        term.blit(text, fg, bg)
    end

    term.setTextColour(colours.white)
    term.setBackgroundColour(colours.black)
    if ed.menu or (ed.prompt and not cursor) then
        term.setCursorBlink(false)
    elseif ed.prompt then
        term.setCursorPos(cursor, ed.h)
        term.setCursorBlink(true)
    else
        local sx = ed.gutter + display_col(ed.lines[ed.y], ed.x, ed.tab_width) - ed.scroll_x
        local sy = ed.y - ed.scroll_y
        if sy >= 1 and sy <= th and sx > ed.gutter and sx <= ed.w then
            term.setCursorPos(sx, sy)
            term.setCursorBlink(true)
        else
            term.setCursorBlink(false)
        end
    end
end

local function invalidate(ed)
    ed.epoch = (ed.epoch or 0) + 1
    ed.status_cache = nil
end

return {
    theme = theme,
    display_col = display_col,
    byte_at = byte_at,
    expand_tabs = expand_tabs,
    selection = selection,
    draw = draw,
    invalidate = invalidate,
}
