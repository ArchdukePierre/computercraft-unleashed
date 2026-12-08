-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Compiles and runs a C or C++ program: the shared part of the `c` and `cpp` programs.

The compiler cannot read files, so `#include "file.h"` is resolved here: the file's text is put in place, wrapped in
line markers (`# 1 "file.h" 1` ... `# 12 "main.c" 2`) so messages and `__FILE__` name the right file.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may be removed or changed at any time.

@local
]]

local MAX_DEPTH = 32

local M = {}

local function read_file(path)
    local h = fs.open(path, "rb")
    if not h then return nil end
    local text = h.readAll() or ""
    h.close()
    return text
end

local function find_include(name, from_dir)
    local candidates = { fs.combine(from_dir, name), shell.resolve(name) }
    for _, p in ipairs(candidates) do
        if fs.exists(p) and not fs.isDir(p) then return p end
    end
    return nil
end

local function comment_state(line, in_comment)
    local i, n = 1, #line
    while i <= n do
        local c = line:sub(i, i)
        local two = line:sub(i, i + 1)
        if in_comment then
            if two == "*/" then
                in_comment = false
                i = i + 1
            end
        elseif two == "/*" then
            in_comment = true
            i = i + 1
        elseif two == "//" then
            break
        elseif c == '"' or c == "'" then
            local j = i + 1
            while j <= n and line:sub(j, j) ~= c do
                if line:sub(j, j) == "\\" then j = j + 1 end
                j = j + 1
            end
            i = j
        end
        i = i + 1
    end
    return in_comment
end

local function combine(path, display, text, depth, lines, out)
    local dir = fs.getDir(path)
    local line_no = 0
    local in_comment = false
    for line in (text .. "\n"):gmatch("([^\n]*)\n") do
        line_no = line_no + 1
        local name = nil
        if not in_comment then name = line:match('^%s*#%s*include%s*"([^"]+)"') end
        in_comment = comment_state(line, in_comment)
        local target = name and depth < MAX_DEPTH and find_include(name, dir)
        local included = target and read_file(target)
        if included then
            out[#out + 1] = '# 1 "' .. name .. '" 1'
            lines[#out] = { display, line_no }
            combine(target, name, included, depth + 1, lines, out)
            out[#out + 1] = "# " .. (line_no + 1) .. ' "' .. display .. '" 2'
            lines[#out] = { display, line_no }
        else
            out[#out + 1] = line
            lines[#out] = { display, line_no }
        end
    end
    if out[#out] == "" and text:sub(-1) ~= "\n" then
        out[#out] = nil
        lines[#out + 1] = nil
    end
end

local function source_line(lines, info, files_cache)
    local file, line = info[1], info[2]
    local text = files_cache[file]
    if text == nil then
        local p = shell.resolve(file)
        text = read_file(p) or false
        files_cache[file] = text
    end
    if not text then return nil end
    local n = 0
    for l in (text .. "\n"):gmatch("([^\n]*)\n") do
        n = n + 1
        if n == line then return l end
    end
    return nil
end

local function report(problems, lines, main_display, combined_lines)
    local files_cache = {}
    local errors, warnings = 0, 0
    for _, p in ipairs(problems) do
        local info = lines[p.line] or { main_display, p.line }
        local file, line = info[1], info[2]
        local kind = p.severity == "error" and "error" or "warning"
        if kind == "error" then errors = errors + 1 else warnings = warnings + 1 end
        local header = ("%s:%d:%d: %s: %s"):format(file, line, p.column, kind, p.message)
        local src = combined_lines[p.line] or source_line(lines, info, files_cache)
        if kind == "error" then
            printError(header)
        else
            local t = term
            local colour = t and t.isColour and t.isColour()
            local old
            if colour then
                old = t.getTextColour()
                t.setTextColour(colors.yellow)
            end
            print(header)
            if colour then t.setTextColour(old) end
        end
        if src then
            local gutter = ("%5d | "):format(line)
            local caret_line = (" "):rep(#gutter - 2) .. "| " .. src:sub(1, p.column - 1):gsub("[^\t]", " ") .. "^"
            local width = (p.end_line == p.line and p.end_column or p.column + 1) - p.column - 1
            if width > 0 then caret_line = caret_line .. ("~"):rep(math.min(width, 40)) end
            if kind == "error" then
                printError(gutter .. src)
                printError(caret_line)
            else
                print(gutter .. src)
                print(caret_line)
            end
        end
    end
    local parts = {}
    if warnings > 0 then parts[#parts + 1] = warnings .. (warnings == 1 and " warning" or " warnings") end
    if errors > 0 then parts[#parts + 1] = errors .. (errors == 1 and " error" or " errors") end
    if #parts > 0 and errors > 0 then printError(table.concat(parts, " and ") .. " generated.") end
    return errors
end

function M.run(language, program, args)
    if #args < 1 then
        print("Usage: " .. program .. " <file> [arguments]")
        return true
    end
    local display = args[1]
    local path = shell.resolve(display)
    if not fs.exists(path) then
        local ext = language == "c" and ".c" or ".cpp"
        if fs.exists(path .. ext) then
            path = path .. ext
            display = display .. ext
        end
    end
    if not fs.exists(path) or fs.isDir(path) then
        printError(program .. ": no such file: " .. display)
        return false
    end
    local text = read_file(path)
    if text == nil then
        printError(program .. ": cannot read " .. display)
        return false
    end
    local lines, out = {}, {}
    combine(path, display, text, 0, lines, out)
    local source = table.concat(out, "\n") .. "\n"

    local lang = require "cc.internal.lang"
    local breathe = require "cc.internal.lang_breathe"
    return breathe.run(function()
        local ok, lua, problems = pcall(breathe.compile, lang, language, source, "@" .. display)
        if not ok then
            if lua == "Terminated" then error(lua, 0) end
            printError(program .. ": " .. tostring(lua))
            return false
        end
        local errors = report(problems, lines, display, out)
        if not lua or errors > 0 then return false end

        local fn, err, limit = require "cc.internal.lang_load".load(lua, "@/" .. path, _ENV)
        if not fn then
            if limit then
                printError(err)
            else
                printError(program .. ": internal error: " .. tostring(err))
            end
            return false
        end
        local status = fn(table.unpack(args, 2))
        return status == 0 or status == nil
    end)
end

return M
