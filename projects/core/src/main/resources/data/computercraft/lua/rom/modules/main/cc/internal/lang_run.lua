-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Running programs written in the computer's other languages (`rust`, `ruby`, `python`...): read the file,
compile it, show any problems with the line they are on, and run it.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may be removed or changed at any time.

@local
]]

local expect = require "cc.expect".expect

local M = {}

local function colour(c)
    if term.isColour() then term.setTextColour(c) end
end

local function read_file(path)
    local handle = fs.open(path, "rb")
    if not handle then return nil end
    local text = handle.readAll() or ""
    handle.close()
    return text
end

local function source_line(source, line)
    local n = 1
    for text in (source .. "\n"):gmatch("([^\n]*)\n") do
        if n == line then return (text:gsub("\r$", "")) end
        n = n + 1
    end
    return nil
end

function M.report(name, source, problems)
    expect(1, name, "string")
    expect(2, source, "string")
    expect(3, problems, "table")
    local errors, warnings = 0, 0
    local width = term.getSize()
    local old = term.getTextColour()
    for _, p in ipairs(problems) do
        if p.severity == "error" then errors = errors + 1 else warnings = warnings + 1 end
        colour(p.severity == "error" and colours.red or colours.yellow)
        write(p.severity)
        colour(colours.white)
        print(": " .. p.message)
        colour(colours.lightBlue)
        local gutter = (" "):rep(#tostring(p.line))
        print(gutter .. "--> " .. name .. ":" .. p.line .. ":" .. p.column)
        local text = source_line(source, p.line)
        if text then
            local first = 1
            local room = width - #gutter - 4
            if p.column > room - 4 then first = p.column - math.floor(room / 2) end
            local shown = text:gsub("\t", " "):sub(first, first + room - 1)
            print(gutter .. " |")
            write(p.line .. " | ")
            colour(old)
            print(shown)
            colour(colours.lightBlue)
            local span = 1
            if p.end_line == p.line and p.end_column > p.column then span = p.end_column - p.column end
            local start = p.column - first
            if start < 0 then start = 0 end
            span = math.max(1, math.min(span, room - start))
            write(gutter .. " | ")
            colour(p.severity == "error" and colours.red or colours.yellow)
            print((" "):rep(start) .. ("^"):rep(span))
        end
        colour(old)
    end
    if errors > 0 then
        colour(colours.red)
        print(("%d error%s"):format(errors, errors == 1 and "" or "s") .. (warnings > 0 and (", %d warning%s"):format(warnings, warnings == 1 and "" or "s") or ""))
        colour(old)
    end
    return errors
end

function M.run(language, usage, path, ...)
    expect(1, language, "string")
    expect(2, usage, "string")
    if path == nil then
        printError("Usage: " .. usage .. " <file> [arguments]")
        return false
    end
    local lang = require "cc.internal.lang"
    local resolved = shell.resolve(path)
    if not fs.exists(resolved) or fs.isDir(resolved) then
        for _, info in ipairs(lang.languages()) do
            if info.id == language then
                for _, ext in ipairs(info.extensions) do
                    if fs.exists(resolved .. "." .. ext) then
                        resolved = resolved .. "." .. ext
                        break
                    end
                end
            end
        end
    end
    if not fs.exists(resolved) or fs.isDir(resolved) then
        printError(usage .. ": no such file: " .. path)
        return false
    end
    local source = read_file(resolved)
    if not source then
        printError(usage .. ": cannot read " .. path)
        return false
    end
    local name = fs.getName(resolved)
    local breathe = require "cc.internal.lang_breathe"
    return breathe.run(function(...)
        local ok, lua, problems = pcall(breathe.compile, lang, language, source, "@/" .. resolved)
        if not ok then
            if lua == "Terminated" then error(lua, 0) end
            printError(usage .. ": " .. tostring(lua))
            return false
        end
        if #problems > 0 then M.report(name, source, problems) end
        if not lua then return false end
        local fn, err, limit = require "cc.internal.lang_load".load(lua, "@/" .. resolved, _ENV)
        if not fn then
            printError(limit and err or "internal error: the compiled program does not load: " .. err)
            return false
        end
        local code = fn(...)
        return code == nil or code == 0
    end, ...)
end

return M
