-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local lang = require "cc.internal.lang"

local args = table.pack(...)
if args.n < 1 then
    print("Usage: csharp <file.cs> [arguments]")
    return false
end

local path = shell.resolve(args[1])
if not fs.exists(path) and fs.exists(path .. ".cs") then path = path .. ".cs" end
if not fs.exists(path) or fs.isDir(path) then
    printError("error CS2001: Source file '" .. args[1] .. "' could not be found.")
    error("", 0)
end

local file = fs.open(path, "rb")
local source = file.readAll() or ""
file.close()

local name = fs.getName(path)
local breathe = require "cc.internal.lang_breathe"

local function main()
    local lua, problems = breathe.compile(lang, "csharp", source, "@/" .. path)

    local lines
    local function source_line(n)
        if not lines then
            lines = {}
            for line in (source .. "\n"):gmatch("([^\n]*)\n") do lines[#lines + 1] = line:gsub("\r$", "") end
        end
        return lines[n]
    end

    for _, problem in ipairs(problems) do
        local is_error = problem.severity == "error"
        local show = is_error and printError or print
        local message = problem.message
        if not message:find("^error ") and not message:find("^warning ") then
            message = (is_error and "error" or "warning") .. ": " .. message
        end
        show(name .. "(" .. problem.line .. "," .. problem.column .. "): " .. message)
        local text = source_line(problem.line)
        if text and text:find("%S") then
            show(text)
            local pad = text:sub(1, problem.column - 1):gsub("[^\t]", " ")
            show(pad .. "^")
        end
    end

    if not lua then error("", 0) end

    local program, err = require "cc.internal.lang_load".load(lua, "@/" .. path, _ENV)
    if not program then
        printError(err)
        error("", 0)
    end
    if not program(table.unpack(args, 2, args.n)) then error("", 0) end
end
breathe.run(main)
