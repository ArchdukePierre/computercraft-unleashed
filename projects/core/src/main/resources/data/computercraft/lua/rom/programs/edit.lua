-- SPDX-FileCopyrightText: 2017 Daniel Ratcliffe
--
-- SPDX-License-Identifier: LicenseRef-CCPL

-- Get file to edit
local tArgs = { ... }
if #tArgs == 0 then
    local programName = arg[0] or fs.getName(shell.getRunningProgram())
    print("Usage: " .. programName .. " <path>")
    return
end

-- Error checking
local sPath = shell.resolve(tArgs[1])
local bReadOnly = fs.isReadOnly(sPath)
if fs.exists(sPath) and fs.isDir(sPath) then
    print("Cannot edit a directory.")
    return
end

-- Create .lua files by default
if not fs.exists(sPath) and not string.find(sPath, "%.") then
    local sExtension = settings.get("edit.default_extension")
    if sExtension ~= "" and type(sExtension) == "string" then
        sPath = sPath .. "." .. sExtension
    end
end

local buffer = require "cc.internal.edit.buffer"
local highlight = require "cc.internal.edit.highlight"
local menu = require "cc.internal.menu"
local search = require "cc.internal.edit.search"
local undo = require "cc.internal.edit.undo"
local view = require "cc.internal.edit.view"

local find, sub, match = string.find, string.sub, string.match
local max, min = math.max, math.min

local tCompleteEnv = _ENV
local bRunning = true

local function load_file(path)
    if fs.exists(path) then
        local file = fs.open(path, "r")
        if file then
            local contents = file.readAll()
            file.close()
            return buffer.from_string(contents or "")
        end
    end
    return { "" }
end

local w, h = term.getSize()
local lines = load_file(sPath)

local ed = {
    lines = lines,
    cache = highlight.new_cache(lines),
    history = undo.new(),
    name = fs.getName(sPath),
    read_only = bReadOnly,

    x = 1, y = 1, ax = nil, ay = nil,
    scroll_x = 0, scroll_y = 0,
    w = w, h = h, gutter = 0, tab_width = 4,

    theme = view.theme(term.isColour()),
    rows = {}, epoch = 0,
    version = 0,

    message = nil, message_ok = true,
    ignore_case = true,
}

local function set_status(text, ok)
    ed.message, ed.message_ok = text, ok ~= false
end

local function writable()
    if bReadOnly then
        set_status("File is read only", false)
        return false
    end
    return true
end

local function update_gutter()
    local gutter = 0
    if ed.show_numbers then
        gutter = max(2, #tostring(#ed.lines)) + 1
        if ed.w - gutter < 8 then gutter = 0 end
    end

    if gutter ~= ed.gutter then
        ed.gutter = gutter
        view.invalidate(ed)
    end
end

local function read_settings()
    local tab_width = settings.get("edit.tab_width")
    if type(tab_width) ~= "number" then tab_width = 4 end
    tab_width = max(1, min(16, math.floor(tab_width)))

    local numbers, show = settings.get("edit.line_numbers"), nil
    if numbers == false then
        show = false
    elseif numbers == true and settings.getDetails("edit.line_numbers").changed then
        show = true
    else
        show = ed.w >= 30
    end

    if tab_width ~= ed.tab_width or show ~= ed.show_numbers then
        ed.tab_width, ed.show_numbers = tab_width, show
        view.invalidate(ed)
    end
    update_gutter()
end

-- Menus
local menu_items = {}
if not bReadOnly then
    table.insert(menu_items, "Save")
end
if shell.openTab then
    table.insert(menu_items, "Run")
end
if peripheral.find("printer") then
    table.insert(menu_items, "Print")
end
table.insert(menu_items, "Find")
if not bReadOnly then
    table.insert(menu_items, "Replace")
end
table.insert(menu_items, "Go to")
table.insert(menu_items, "Exit")

if bReadOnly then
    set_status("File is read only", false)
elseif fs.getFreeSpace(sPath) < 1024 then
    set_status("Disk is low on space", false)
else
    local message
    if term.isColour() then
        message = "Press Ctrl or click here to access menu"
    else
        message = "Press Ctrl to access menu"
    end

    if #message > w - 5 then
        message = "Press Ctrl for menu"
    end

    set_status(message)
end

local function snapshot()
    return { ed.y, ed.x, ed.ay, ed.ax }
end

local function restore(state)
    ed.y, ed.x, ed.ay, ed.ax = state[1], state[2], state[3], state[4]
    ed.want_col, ed.follow = nil, true
end

local function record(kind, edits, before)
    local step = { kind = kind, edits = edits, before = before, after = snapshot() }
    undo.push(ed.history, step)
    return step
end

local function apply(y1, x1, y2, x2, text)
    local removed = ""
    if y1 ~= y2 or x1 ~= x2 then removed = buffer.remove(ed.lines, y1, x1, y2, x2) end

    local ey, ex = y1, x1
    if text ~= "" then ey, ex = buffer.insert(ed.lines, y1, x1, text) end

    highlight.changed(ed.cache, y1, y2, ey - y1)
    ed.version = ed.version + 1
    ed.message = nil
    if y2 ~= y1 or ey ~= y1 then update_gutter() end
    return removed, ey, ex
end

local function replace(y1, x1, y2, x2, text, kind)
    local before = snapshot()
    local removed, ey, ex = apply(y1, x1, y2, x2, text)
    ed.y, ed.x, ed.ay, ed.ax = ey, ex, nil, nil
    ed.want_col, ed.follow = nil, true
    return record(kind, { { y1, x1, removed, text } }, before)
end

local function get_selection()
    return view.selection(ed)
end

local function has_selection()
    return get_selection() ~= nil
end

local function insert_text(text, kind)
    local y1, x1, y2, x2 = get_selection()
    if not y1 then y1, x1, y2, x2 = ed.y, ed.x, ed.y, ed.x end
    return replace(y1, x1, y2, x2, text, kind)
end

local function moved()
    undo.seal(ed.history)
    ed.follow = true
end

local function move_to(y, x, extend, keep_col)
    if extend then
        if not ed.ay then ed.ay, ed.ax = ed.y, ed.x end
    else
        ed.ay, ed.ax = nil, nil
    end
    ed.y, ed.x = y, x
    if not keep_col then ed.want_col = nil end
    moved()
end

local function move_vertical(delta, extend)
    local y = max(1, min(#ed.lines, ed.y + delta))
    if y == ed.y then
        if extend then move_to(y, delta < 0 and 1 or #ed.lines[y] + 1, true) end
        return
    end

    local col = ed.want_col or view.display_col(ed.lines[ed.y], ed.x, ed.tab_width)
    move_to(y, view.byte_at(ed.lines[y], col, ed.tab_width), extend, true)
    ed.want_col = col
end

local function move_left(extend, word)
    local y1, x1 = get_selection()
    if y1 and not extend then return move_to(y1, x1) end

    local y, x = ed.y, ed.x
    if x > 1 then
        x = word and buffer.word_left(ed.lines[y], x) or x - 1
    elseif y > 1 then
        y = y - 1
        x = #ed.lines[y] + 1
    end
    move_to(y, x, extend)
end

local function move_right(extend, word)
    local y1, _, y2, x2 = get_selection()
    if y1 and not extend then return move_to(y2, x2) end

    local y, x = ed.y, ed.x
    local line = ed.lines[y]
    if x <= #line then
        x = word and buffer.word_right(line, x) or x + 1
    elseif y < #ed.lines then
        y, x = y + 1, 1
    end
    move_to(y, x, extend)
end

local function select_all()
    local n = #ed.lines
    ed.ay, ed.ax, ed.y, ed.x = 1, 1, n, #ed.lines[n] + 1
    ed.want_col = nil
    undo.seal(ed.history)
end

local dedent_words = { ["end"] = true, ["else"] = true, ["elseif"] = true, ["until"] = true }

local function indent_width(indent)
    return view.display_col(indent, #indent + 1, ed.tab_width) - 1
end

local function outdent(indent)
    if sub(indent, -1) == "\t" then return sub(indent, 1, -2) end
    local spaces = #match(indent, " *$")
    local remove = min(spaces, (indent_width(indent) - 1) % 4 + 1)
    return sub(indent, 1, #indent - remove)
end

local function dedent_target(y, indent)
    local prev = y - 1
    while prev >= 1 and not find(ed.lines[prev], "%S") do prev = prev - 1 end
    if prev < 1 then return nil end

    local prev_line = ed.lines[prev]
    local prev_indent = match(prev_line, "^[ \t]*")
    local width, prev_width = indent_width(indent), indent_width(prev_indent)
    if highlight.opens_block(prev_line, highlight.get_state(ed.cache, prev)) then
        if prev_width < width then return prev_indent end
    elseif width > 0 and width >= prev_width then
        return outdent(indent)
    end
    return nil
end

local function check_dedent(step)
    local y, x = ed.y, ed.x
    local line = ed.lines[y]
    local indent, word = match(sub(line, 1, x - 1), "^([ \t]*)(%S+)$")
    if not word then return end
    if dedent_words[word] then
        if find(line, "^[%w_]", x) then return end
    elseif word ~= "}" and word ~= ")" and word ~= "]" then
        return
    end
    if highlight.get_state(ed.cache, y) ~= 0 then return end

    local target = dedent_target(y, indent)
    if not target or target == indent then return end

    apply(y, 1, y, #indent + 1, target)
    step.edits[#step.edits + 1] = { y, 1, indent, target }
    step.dedent = word
    ed.x = x - #indent + #target
    step.after = snapshot()
end

local function type_char(c)
    if not writable() then return end

    local step = not has_selection() and undo.current(ed.history)
    if step and step.kind == "type" then
        if step.dedent and dedent_words[step.dedent] and find(c, "^[%w_]") then
            local edit = table.remove(step.edits)
            apply(edit[1], 1, edit[1], #edit[4] + 1, edit[3])
            ed.x = ed.x - #edit[4] + #edit[3]
            step.dedent = nil
        end

        if not step.dedent and step.ey == ed.y and step.ex == ed.x then
            apply(ed.y, ed.x, ed.y, ed.x, c)
            local edit = step.edits[1]
            edit[4] = edit[4] .. c
            ed.x = ed.x + #c
            step.ey, step.ex = ed.y, ed.x
            step.after = snapshot()
            undo.grow(ed.history, #c)
            ed.want_col, ed.follow = nil, true
            check_dedent(step)
            return
        end
    end

    step = insert_text(c, "type")
    step.ey, step.ex = ed.y, ed.x
    check_dedent(step)
end

local function newline()
    if not writable() then return end

    local y1, x1, y2, x2 = get_selection()
    if not y1 then y1, x1, y2, x2 = ed.y, ed.x, ed.y, ed.x end

    local before = sub(ed.lines[y1], 1, x1 - 1)
    local after = sub(ed.lines[y2], x2)
    local indent = match(before, "^[ \t]*")
    local text, inner = "\n" .. indent, nil

    if highlight.opens_block(before, highlight.get_state(ed.cache, y1)) then
        local unit = (indent ~= "" and not find(indent, " ", 1, true)) and "\t" or "    "
        inner = indent .. unit
        local word = match(after, "^[ \t]*([%a_][%w_]*)")
        if word == "end" or word == "until" or find(after, "^[ \t]*[%)%]}]") then
            text = "\n" .. inner .. "\n" .. indent
        else
            text, inner = "\n" .. inner, nil
        end
    end

    local step = replace(y1, x1, y2, x2, text, "newline")
    if inner then
        ed.y, ed.x = y1 + 1, #inner + 1
        step.after = snapshot()
    end
    undo.seal(ed.history)
end

local function backspace(word)
    if not writable() then return end

    local y1, x1, y2, x2 = get_selection()
    if y1 then
        replace(y1, x1, y2, x2, "", "delete")
        return undo.seal(ed.history)
    end

    local y, x = ed.y, ed.x
    local line = ed.lines[y]
    local from_y, from_x = y, nil
    if x > 1 then
        if word then
            from_x = buffer.word_left(line, x)
        elseif x > 4 and sub(line, x - 4, x - 1) == "    " and not find(sub(line, 1, x - 1), "%S") then
            from_x = x - 4
        else
            from_x = x - 1
        end
    elseif y > 1 then
        from_y, from_x = y - 1, #ed.lines[y - 1] + 1
    else
        return
    end

    local step = undo.current(ed.history)
    if step and step.kind == "backspace" and step.sy == y and step.sx == x then
        local removed = apply(from_y, from_x, y, x, "")
        local edit = step.edits[1]
        edit[1], edit[2], edit[3] = from_y, from_x, removed .. edit[3]
        step.sy, step.sx = from_y, from_x
        ed.y, ed.x = from_y, from_x
        step.after = snapshot()
        undo.grow(ed.history, #removed)
        ed.want_col, ed.follow = nil, true
        return
    end

    step = replace(from_y, from_x, y, x, "", "backspace")
    step.sy, step.sx = from_y, from_x
end

local function delete(word)
    if not writable() then return end

    local y1, x1, y2, x2 = get_selection()
    if y1 then
        replace(y1, x1, y2, x2, "", "delete")
        return undo.seal(ed.history)
    end

    local y, x = ed.y, ed.x
    local line = ed.lines[y]
    local to_y, to_x
    if x <= #line then
        to_y, to_x = y, word and buffer.word_right(line, x) or x + 1
    elseif y < #ed.lines then
        to_y, to_x = y + 1, 1
    else
        return
    end

    local step = undo.current(ed.history)
    if step and step.kind == "forward" and step.sy == y and step.sx == x then
        local removed = apply(y, x, to_y, to_x, "")
        local edit = step.edits[1]
        edit[3] = edit[3] .. removed
        step.after = snapshot()
        undo.grow(ed.history, #removed)
        ed.follow = true
        return
    end

    step = replace(y, x, to_y, to_x, "", "forward")
    step.sy, step.sx = y, x
end

local function shift_lines(unindent)
    if not writable() then return end

    local first, last = ed.y, ed.y
    local y1, _, y2, x2 = get_selection()
    if y1 then
        first, last = y1, y2
        if last > first and x2 == 1 then last = last - 1 end
    end

    local before, edits = snapshot(), {}
    for y = first, last do
        local line = ed.lines[y]
        if unindent then
            local amount = sub(line, 1, 1) == "\t" and 1 or min(4, #match(line, "^ *"))
            if amount > 0 then
                local removed = apply(y, 1, y, amount + 1, "")
                edits[#edits + 1] = { y, 1, removed, "" }
                if ed.y == y then ed.x = max(1, ed.x - amount) end
                if ed.ay == y then ed.ax = max(1, ed.ax - amount) end
            end
        elseif line ~= "" then
            apply(y, 1, y, 1, "    ")
            edits[#edits + 1] = { y, 1, "", "    " }
            if ed.y == y and ed.x > 1 then ed.x = ed.x + 4 end
            if ed.ay == y and ed.ax > 1 then ed.ax = ed.ax + 4 end
        end
    end

    if #edits > 0 then record("indent", edits, before) end
    undo.seal(ed.history)
    ed.want_col, ed.follow = nil, true
end

local function complete(sLine)
    if settings.get("edit.autocomplete") then
        local nStartPos = string.find(sLine, "[a-zA-Z0-9_%.:]+$")
        if nStartPos then
            sLine = string.sub(sLine, nStartPos)
            return textutils.complete(sLine, tCompleteEnv)
        end
    end
    return nil
end

local function recomplete()
    ed.completion, ed.completions, ed.completion_index = nil, nil, nil
    if bReadOnly or ed.menu or ed.prompt or has_selection() then return end

    local line = ed.lines[ed.y]
    if ed.x ~= #line + 1 then return end

    local completions = complete(sub(line, -128))
    if completions and #completions > 0 then
        ed.completions, ed.completion_index, ed.completion = completions, 1, completions[1]
    end
end

local function cycle_completion(delta)
    local completions = ed.completions
    ed.completion_index = (ed.completion_index - 1 + delta) % #completions + 1
    ed.completion = completions[ed.completion_index]
end

local function accept_completion()
    insert_text(ed.completion, "complete")
    undo.seal(ed.history)
end

local function tab(shift)
    if not writable() then return end

    local y1, _, y2 = get_selection()
    if shift then
        shift_lines(true)
    elseif y1 and y2 > y1 then
        shift_lines(false)
    elseif ed.completion then
        accept_completion()
    else
        insert_text("    ", "indent")
        undo.seal(ed.history)
    end
end

local function system_copy(text)
    local api = _G.clipboard
    if type(api) == "table" and type(api.set) == "function" then
        local ok, result = pcall(api.set, text)
        return ok and result == true
    end
    return false
end

local function copy()
    local y1, x1, y2, x2 = get_selection()
    local text, whole_line = nil, false
    if y1 then
        text = buffer.get_text(ed.lines, y1, x1, y2, x2)
    else
        text, whole_line = ed.lines[ed.y] .. "\n", true
    end

    ed.clipboard, ed.clipboard_line = text, whole_line
    return system_copy(text), y1, x1, y2, x2
end

local copied_message = "Copied (Shift+Insert to paste)"

local function copy_action()
    if not copy() then set_status(copied_message) end
end

local function cut()
    if not writable() then return end

    local shared, y1, x1, y2, x2 = copy()
    if y1 then
        replace(y1, x1, y2, x2, "", "cut")
    else
        local y, n = ed.y, #ed.lines
        local line = ed.lines[y]
        if y < n then
            replace(y, 1, y + 1, 1, "", "cut")
        elseif y > 1 then
            replace(y - 1, #ed.lines[y - 1] + 1, y, #line + 1, "", "cut")
        else
            replace(y, 1, y, #line + 1, "", "cut")
        end
    end
    undo.seal(ed.history)
    if not shared then set_status(copied_message) end
end

local function paste(text)
    if not writable() then return end
    if find(text, "\r", 1, true) then text = text:gsub("\r\n?", "\n") end
    if text == "" then return end

    if ed.clipboard_line and text == ed.clipboard and not has_selection() then
        local y, x = ed.y, ed.x
        local step = replace(y, 1, y, 1, text, "paste")
        ed.y, ed.x = buffer.end_of(y, 1, text), x
        step.after = snapshot()
    else
        insert_text(text, "paste")
    end
    undo.seal(ed.history)
end

local function undo_step()
    if not writable() then return end

    local step = undo.undo(ed.history)
    if not step then return set_status("Nothing to undo") end

    local edits = step.edits
    for i = #edits, 1, -1 do
        local edit = edits[i]
        local ey, ex = buffer.end_of(edit[1], edit[2], edit[4])
        apply(edit[1], edit[2], ey, ex, edit[3])
    end
    restore(step.before)
end

local function redo_step()
    if not writable() then return end

    local step = undo.redo(ed.history)
    if not step then return set_status("Nothing to redo") end

    local edits = step.edits
    for i = 1, #edits do
        local edit = edits[i]
        local ey, ex = buffer.end_of(edit[1], edit[2], edit[3])
        apply(edit[1], edit[2], ey, ex, edit[4])
    end
    restore(step.after)
end

local function open_prompt(prompt)
    ed.menu = nil
    prompt.text = prompt.text or ""
    prompt.pos = #prompt.text + 1
    prompt.scroll = 0
    ed.prompt = prompt
end

local function close_prompt()
    ed.prompt = nil
end

local function selected_text()
    local y1, x1, y2, x2 = get_selection()
    if y1 and y1 == y2 then return sub(ed.lines[y1], x1, x2 - 1) end
    return nil
end

local function find_step(forward)
    local query = ed.query
    if not query or query == "" then return false end

    local y, first, last
    if forward then
        y, first, last = search.find_next(ed.lines, query, ed.y, ed.x, ed.ignore_case)
    else
        local sy, sx = get_selection()
        y, first, last = search.find_previous(ed.lines, query, sy or ed.y, sx or ed.x, ed.ignore_case)
    end
    if not y then return false end

    ed.ay, ed.ax, ed.y, ed.x = y, first, y, last + 1
    ed.want_col, ed.follow = nil, "center"
    undo.seal(ed.history)
    return true
end

local function search_prompt(forward)
    local prompt = ed.prompt
    if prompt.text == "" then return close_prompt() end

    ed.query = prompt.text
    prompt.note = not find_step(forward) and "Not found" or nil
end

local function open_find()
    open_prompt {
        label = "Find: ", text = selected_text() or ed.query, case = true,
        submit = function(shift) search_prompt(not shift) end,
        up = function() search_prompt(false) end,
        down = function() search_prompt(true) end,
    }
end

local function replaced_message(count)
    if count == 1 then return "Replaced 1 match" end
    return "Replaced " .. count .. " matches"
end

local function selection_is_match()
    local text = selected_text()
    return text ~= nil and search.is_match(text, ed.query, ed.ignore_case)
end

local function replace_all()
    local query, replacement, ignore_case = ed.query, ed.replacement, ed.ignore_case
    local before, edits, total, first, last = snapshot(), {}, 0, nil, nil
    for y = 1, #ed.lines do
        local old = ed.lines[y]
        local new, count = search.replace_line(old, query, replacement, ignore_case)
        if new then
            edits[#edits + 1] = { y, 1, old, new }
            ed.lines[y] = new
            total, first, last = total + count, first or y, y
        end
    end
    if total == 0 then return 0 end

    highlight.changed(ed.cache, first, last, last - first)
    ed.version = ed.version + 1
    ed.ay, ed.ax = nil, nil
    ed.x = min(ed.x, #ed.lines[ed.y] + 1)
    ed.want_col, ed.follow = nil, true
    record("replace", edits, before)
    undo.seal(ed.history)
    return total
end

local function replace_next()
    if find_step(true) then return end

    close_prompt()
    if ed.replaced > 0 then set_status(replaced_message(ed.replaced)) else set_status("Not found", false) end
end

local function replace_answer(answer)
    answer = answer:lower()
    if answer == "y" then
        if selection_is_match() then
            insert_text(ed.replacement, "replace")
            undo.seal(ed.history)
            ed.replaced = ed.replaced + 1
        end
        replace_next()
    elseif answer == "n" then
        replace_next()
    elseif answer == "a" then
        local total = replace_all() + ed.replaced
        close_prompt()
        if total > 0 then set_status(replaced_message(total)) else set_status("Not found", false) end
    end
end

local function open_replace()
    if not writable() then return end

    open_prompt {
        label = "Replace: ", text = selected_text() or ed.query, case = true,
        submit = function()
            local query = ed.prompt.text
            if query == "" then return close_prompt() end
            ed.query = query

            open_prompt {
                label = "With: ", text = ed.replacement, case = true,
                submit = function()
                    ed.replacement, ed.replaced = ed.prompt.text, 0

                    if not selection_is_match() then
                        local sy, sx = get_selection()
                        if sy then ed.y, ed.x, ed.ay, ed.ax = sy, sx, nil, nil end
                        if not find_step(true) then
                            close_prompt()
                            return set_status("Not found", false)
                        end
                    end

                    open_prompt {
                        label = "Replace? (Y)es (N)o (A)ll", ask = true, answer = replace_answer,
                    }
                end,
            }
        end,
    }
end

local function open_goto()
    open_prompt {
        label = "Go to line: ", filter = "[^%d:]",
        submit = function()
            local text = ed.prompt.text
            close_prompt()

            local line, col = match(text, "^(%d+):?(%d*)$")
            if not line then
                if text ~= "" then set_status("Not a line number", false) end
                return
            end

            local y = max(1, min(#ed.lines, tonumber(line)))
            local x = 1
            if col ~= "" then x = view.byte_at(ed.lines[y], tonumber(col), ed.tab_width) end
            move_to(y, x)
            ed.follow = "center"
        end,
    }
end

local function scroll_to_cursor(center)
    local th, tw = ed.h - 1, ed.w - ed.gutter
    local y = ed.y
    if y <= ed.scroll_y or y > ed.scroll_y + th then
        if center then
            ed.scroll_y = max(0, min(y - math.ceil(th / 2), #ed.lines - th))
        elseif y <= ed.scroll_y then
            ed.scroll_y = y - 1
        else
            ed.scroll_y = y - th
        end
    end

    local col = view.display_col(ed.lines[y], ed.x, ed.tab_width)
    local scroll_x = ed.scroll_x
    if col - scroll_x < 1 then
        scroll_x = col - 1
    elseif col - scroll_x > tw then
        scroll_x = col - tw
    end
    if scroll_x ~= ed.scroll_x then
        ed.scroll_x = scroll_x
        view.invalidate(ed)
    end
end

local function update_marks()
    local key = ed.version .. ":" .. ed.y .. ":" .. ed.x
    if key == ed.marks_key then return end
    ed.marks_key = key

    local token, other, searched, is_bracket = highlight.find_match(ed.cache, ed.y, ed.x)
    if token and other then
        ed.marks = { { token[1], token[2], token[3], "match" }, { other[1], other[2], other[3], "match" } }
    elseif token and is_bracket and searched and ed.theme.colour then
        ed.marks = { { token[1], token[2], token[3], "error" } }
    else
        ed.marks = nil
    end
end

local function draw()
    ed.modified = undo.is_modified(ed.history)
    view.draw(ed)
end

local function save(_sPath, fWrite)
    -- Create intervening folder
    local sDir = _sPath:sub(1, _sPath:len() - fs.getName(_sPath):len())
    if not fs.exists(sDir) then
        fs.makeDir(sDir)
    end

    -- Save
    local file, fileerr
    local function innerSave()
        file, fileerr = fs.open(_sPath, "w")
        if file then
            fWrite(file)
        else
            error("Failed to open " .. _sPath)
        end
    end

    local ok, err = pcall(innerSave)
    if file then
        file.close()
    end
    return ok, err, fileerr
end

local tMenuFuncs = {
    Save = function()
        if bReadOnly then
            set_status("Access denied", false)
        else
            local ok, _, fileerr = save(sPath, function(file)
                local count = #ed.lines
                for i = 1, count, 1024 do
                    file.write(table.concat(ed.lines, "\n", i, min(count, i + 1023)) .. "\n")
                end
            end)
            if ok then
                undo.mark_saved(ed.history)
                set_status("Saved to " .. sPath)
            else
                if fileerr then
                    set_status("Error saving: " .. fileerr, false)
                else
                    set_status("Error saving to " .. sPath, false)
                end
            end
        end
    end,
    Print = function()
        local printer = peripheral.find("printer")
        if not printer then
            set_status("No printer attached", false)
            return
        end

        local nPage = 0
        local sName = fs.getName(sPath)
        if printer.getInkLevel() < 1 then
            set_status("Printer out of ink", false)
            return
        elseif printer.getPaperLevel() < 1 then
            set_status("Printer out of paper", false)
            return
        end

        local screenTerminal = term.current()
        local printerTerminal = {
            getCursorPos = printer.getCursorPos,
            setCursorPos = printer.setCursorPos,
            getSize = printer.getPageSize,
            write = printer.write,
        }
        printerTerminal.scroll = function()
            if nPage == 1 then
                printer.setPageTitle(sName .. " (page " .. nPage .. ")")
            end

            while not printer.newPage() do
                if printer.getInkLevel() < 1 then
                    set_status("Printer out of ink, please refill", false)
                elseif printer.getPaperLevel() < 1 then
                    set_status("Printer out of paper, please refill", false)
                else
                    set_status("Printer output tray full, please empty", false)
                end

                term.redirect(screenTerminal)
                draw()
                term.redirect(printerTerminal)

                sleep(0.5)
            end

            nPage = nPage + 1
            if nPage == 1 then
                printer.setPageTitle(sName)
            else
                printer.setPageTitle(sName .. " (page " .. nPage .. ")")
            end
        end

        term.redirect(printerTerminal)
        local ok, error = pcall(function()
            term.scroll()
            for _, sLine in ipairs(ed.lines) do
                print(view.expand_tabs(sLine, ed.tab_width))
            end
        end)
        term.redirect(screenTerminal)
        if not ok then
            print(error)
        end

        while not printer.endPage() do
            set_status("Printer output tray full, please empty")
            draw()
            sleep(0.5)
        end

        if nPage > 1 then
            set_status("Printed " .. nPage .. " Pages")
        else
            set_status("Printed 1 Page")
        end
    end,
    Exit = function()
        bRunning = false
    end,
    Run = function()
        local sTitle = fs.getName(sPath)
        if sTitle:sub(-4) == ".lua" then
            sTitle = sTitle:sub(1, -5)
        end
        local sTempPath = bReadOnly and ".temp." .. sTitle or fs.combine(fs.getDir(sPath), ".temp." .. sTitle)
        if fs.exists(sTempPath) then
            set_status("Error saving to " .. sTempPath, false)
            return
        end
        local ok = save(sTempPath, function(file)
            local runHandler = [[return require("cc.internal.edit_runner")(%q, %q, %q)]]
            file.write(runHandler:format(sTitle, "@/" .. sPath, table.concat(ed.lines, "\n")))
        end)
        if ok then
            local nTask = shell.openTab("/" .. sTempPath)
            if nTask then
                shell.switchTab(nTask)
            else
                set_status("Error starting Task", false)
            end
            fs.delete(sTempPath)
        else
            set_status("Error saving to " .. sTempPath, false)
        end
    end,
    Find = open_find,
    Replace = open_replace,
    ["Go to"] = open_goto,
}

local function run_menu_item(item)
    ed.menu = nil
    tMenuFuncs[item]()
end

local function toggle_menu()
    if ed.prompt then
        close_prompt()
    elseif ed.menu then
        ed.menu = nil
    else
        ed.menu, ed.menu_offset = menu.create(menu_items), 0
    end
end

local mods = {}
local modifier_keys = {
    [keys.leftCtrl] = true, [keys.rightCtrl] = true,
    [keys.leftShift] = true, [keys.rightShift] = true,
    [keys.leftAlt] = true, [keys.rightAlt] = true,
}

local ctrl_tap = false

local function ctrl_down()
    return (mods[keys.leftCtrl] or mods[keys.rightCtrl]) and not mods[keys.rightAlt]
end

local function shift_down()
    return mods[keys.leftShift] or mods[keys.rightShift] or false
end

local function menu_key(key)
    local current = ed.menu
    if key == keys.right then
        current.selected = current.selected % #current.items + 1
    elseif key == keys.left then
        current.selected = (current.selected - 2) % #current.items + 1
    elseif key == keys.enter or key == keys.numPadEnter then
        run_menu_item(current.items[current.selected])
    end
end

local function prompt_insert(text)
    local prompt = ed.prompt
    if prompt.ask then return prompt.answer(text) end

    if prompt.filter then text = text:gsub(prompt.filter, "") end
    prompt.text = sub(prompt.text, 1, prompt.pos - 1) .. text .. sub(prompt.text, prompt.pos)
    prompt.pos = prompt.pos + #text
    prompt.note = nil
end

local function prompt_key(key)
    local prompt = ed.prompt
    if prompt.ask then
        if key == keys.enter or key == keys.numPadEnter then
            prompt.answer("y")
        elseif key == keys.down then
            prompt.answer("n")
        end
        return
    end

    local text, pos = prompt.text, prompt.pos
    if key == keys.left then
        prompt.pos = max(1, pos - 1)
    elseif key == keys.right then
        prompt.pos = min(#text + 1, pos + 1)
    elseif key == keys.home then
        prompt.pos = 1
    elseif key == keys["end"] then
        prompt.pos = #text + 1
    elseif key == keys.backspace then
        if pos > 1 then
            prompt.text, prompt.pos, prompt.note = sub(text, 1, pos - 2) .. sub(text, pos), pos - 1, nil
        end
    elseif key == keys.delete then
        if pos <= #text then
            prompt.text, prompt.note = sub(text, 1, pos - 1) .. sub(text, pos + 1), nil
        end
    elseif key == keys.enter or key == keys.numPadEnter then
        prompt.submit(shift_down())
    elseif key == keys.tab and prompt.case then
        ed.ignore_case = not ed.ignore_case
        prompt.note = nil
    elseif (key == keys.up or (key == keys.f3 and shift_down())) and prompt.up then
        prompt.up()
    elseif (key == keys.down or key == keys.f3) and prompt.down then
        prompt.down()
    end
end

local function shortcut(key, shift)
    if key == keys.a then
        select_all()
    elseif key == keys.c or key == keys.insert then
        copy_action()
    elseif key == keys.x then
        cut()
    elseif key == keys.z then
        if shift then redo_step() else undo_step() end
    elseif key == keys.y then
        redo_step()
    elseif key == keys.f then
        open_find()
    elseif key == keys.h then
        open_replace()
    elseif key == keys.g then
        open_goto()
    elseif key == keys.left then
        move_left(shift, true)
    elseif key == keys.right then
        move_right(shift, true)
    elseif key == keys.home then
        move_to(1, 1, shift)
    elseif key == keys["end"] then
        move_to(#ed.lines, #ed.lines[#ed.lines] + 1, shift)
    elseif key == keys.up then
        ed.scroll_y = max(0, ed.scroll_y - 1)
    elseif key == keys.down then
        ed.scroll_y = max(0, min(#ed.lines - (ed.h - 1), ed.scroll_y + 1))
    elseif key == keys.backspace then
        backspace(true)
    elseif key == keys.delete then
        delete(true)
    end
end

local function edit_key(key)
    local shift = shift_down()
    if key == keys.up then
        if ed.completion and not shift then
            cycle_completion(-1)
        else
            move_vertical(-1, shift)
        end
    elseif key == keys.down then
        if ed.completion and not shift then
            cycle_completion(1)
        else
            move_vertical(1, shift)
        end
    elseif key == keys.left then
        move_left(shift)
    elseif key == keys.right then
        if ed.completion and not shift then
            accept_completion()
        else
            move_right(shift)
        end
    elseif key == keys.home then
        move_to(ed.y, 1, shift)
    elseif key == keys["end"] then
        move_to(ed.y, #ed.lines[ed.y] + 1, shift)
    elseif key == keys.pageUp then
        move_vertical(-(ed.h - 1), shift)
    elseif key == keys.pageDown then
        move_vertical(ed.h - 1, shift)
    elseif key == keys.tab then
        tab(shift)
    elseif key == keys.enter or key == keys.numPadEnter then
        newline()
    elseif key == keys.backspace then
        backspace(false)
    elseif key == keys.delete then
        if shift then cut() else delete(false) end
    elseif key == keys.insert then
        if shift and ed.clipboard then paste(ed.clipboard) end
    elseif key == keys.f3 then
        if not ed.query or ed.query == "" then
            open_find()
        elseif not find_step(not shift) then
            set_status("Not found", false)
        end
    end
end

local function on_key(key, held)
    if modifier_keys[key] then
        if key == keys.leftCtrl or key == keys.rightCtrl then
            if not held then
                local others = false
                for other in pairs(mods) do
                    if other ~= key then others = true end
                end
                ctrl_tap = not others
            end
        else
            ctrl_tap = false
        end
        mods[key] = true
        return
    end

    ctrl_tap = false
    if ctrl_down() then
        ed.menu = nil
        if ed.prompt then
            if key == keys.f and ed.prompt.down then return ed.prompt.down() end
            close_prompt()
        end
        return shortcut(key, shift_down())
    end

    if ed.menu then
        menu_key(key)
    elseif ed.prompt then
        prompt_key(key)
    else
        edit_key(key)
    end
end

local function on_key_up(key)
    if modifier_keys[key] then
        mods[key] = nil
        if (key == keys.leftCtrl or key == keys.rightCtrl) and ctrl_tap then
            ctrl_tap = false
            toggle_menu()
        end
    end
end

local function on_char(char)
    if ed.menu then
        local result = menu.handle_event(ed.menu, "char", char)
        if result then run_menu_item(result) end
    elseif ed.prompt then
        prompt_insert(char)
    else
        type_char(char)
    end
end

local function on_paste(first_line, text)
    if ed.prompt then
        if type(first_line) == "string" then prompt_insert(first_line) end
        return
    end
    if bReadOnly then return end

    ed.menu = nil
    text = text or first_line
    if type(text) == "string" then paste(text) end
end

local dragging, last_click = false, nil

local function screen_line(sy)
    return max(1, min(#ed.lines, ed.scroll_y + sy))
end

local function screen_col(y, sx)
    return view.byte_at(ed.lines[y], sx - ed.gutter + ed.scroll_x, ed.tab_width)
end

local function on_mouse_click(button, sx, sy)
    if ed.menu then
        local result = menu.handle_event(ed.menu, "mouse_click", button, sx + ed.menu_offset, sy)
        if result == false then
            ed.menu = nil
        elseif result then
            run_menu_item(result)
        end
        return
    end

    if sy >= ed.h then
        if not ed.prompt then toggle_menu() end
        return
    end

    close_prompt()
    if button ~= 1 then return end

    local y = screen_line(sy)
    local x = screen_col(y, sx)
    local now = os.epoch("utc")
    if last_click and last_click[1] == y and last_click[2] == x and now - last_click[3] < 500 then
        last_click, dragging = nil, false
        local first, last = buffer.word_at(ed.lines[y], x)
        if last > first then
            ed.ay, ed.ax, ed.y, ed.x = y, first, y, last
            ed.want_col = nil
            moved()
        end
        return
    end

    last_click = { y, x, now }
    move_to(y, x, shift_down())
    dragging = true
end

local function on_mouse_drag(button, sx, sy)
    if button ~= 1 or not dragging or ed.menu then return end

    local th, y = ed.h - 1, nil
    if sy > th then
        y = ed.scroll_y + th + 1
    elseif sy <= 1 then
        y = ed.scroll_y + (ed.scroll_y > 0 and 0 or 1)
    else
        y = ed.scroll_y + sy
    end
    y = max(1, min(#ed.lines, y))

    if not ed.ay then ed.ay, ed.ax = ed.y, ed.x end
    ed.y, ed.x, ed.want_col = y, screen_col(y, sx), nil
    last_click = nil
    moved()
end

local function on_mouse_scroll(direction)
    local limit = max(0, #ed.lines - (ed.h - 1))
    ed.scroll_y = max(0, min(limit, ed.scroll_y + direction))
end

-- Actual program functionality begins
read_settings()

term.setBackgroundColour(colours.black)
term.setTextColour(colours.white)
term.clear()

recomplete()
update_marks()
draw()

-- Handle input
while bRunning do
    local event = table.pack(os.pullEvent())
    local name = event[1]
    if name == "key" then
        on_key(event[2], event[3])
    elseif name == "key_up" then
        on_key_up(event[2])
    elseif name == "char" then
        ctrl_tap = false
        on_char(event[2])
    elseif name == "paste" then
        ctrl_tap = false
        on_paste(event[2], event[3])
    elseif name == "mouse_click" then
        ctrl_tap = false
        on_mouse_click(event[2], event[3], event[4])
    elseif name == "mouse_drag" then
        on_mouse_drag(event[2], event[3], event[4])
    elseif name == "mouse_up" then
        dragging = false
    elseif name == "mouse_scroll" then
        if not ed.menu then on_mouse_scroll(event[2]) end
    elseif name == "term_resize" then
        ed.w, ed.h = term.getSize()
        ed.rows = {}
        read_settings()
        update_gutter()
        view.invalidate(ed)
        term.setBackgroundColour(colours.black)
        term.clear()
        ed.follow = true
    elseif name == "setting_changed" then
        if type(event[2]) == "string" and event[2]:sub(1, 5) == "edit." then read_settings() end
    end

    if bRunning then
        if ed.follow then
            scroll_to_cursor(ed.follow == "center")
            ed.follow = nil
        end

        local complete_key = ed.version .. ":" .. ed.y .. ":" .. ed.x .. ":" .. tostring(ed.ay) .. ":"
            .. tostring(ed.ax) .. ":" .. tostring(ed.menu ~= nil) .. ":" .. tostring(ed.prompt ~= nil)
        if complete_key ~= ed.complete_key then
            ed.complete_key = complete_key
            recomplete()
        end

        update_marks()
        draw()
    end
end

-- Cleanup
term.setTextColour(colours.white)
term.setBackgroundColour(colours.black)
term.clear()
term.setCursorBlink(false)
term.setCursorPos(1, 1)
