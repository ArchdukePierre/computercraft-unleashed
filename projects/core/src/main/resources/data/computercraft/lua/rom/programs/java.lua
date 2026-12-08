-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local lang = require "cc.internal.lang"

local args = table.pack(...)
if args.n < 1 then
    print("Usage: java <file.java> [arguments]")
    return false
end

local path = shell.resolve(args[1])
if not fs.exists(path) and fs.exists(path .. ".java") then path = path .. ".java" end
if not fs.exists(path) or fs.isDir(path) then
    printError("error: file not found: " .. args[1])
    error("", 0)
end

local file = fs.open(path, "rb")
local source = file.readAll() or ""
file.close()

local name = fs.getName(path)
local breathe = require "cc.internal.lang_breathe"

local function main()
    local lua, problems = breathe.compile(lang, "java", source, "@/" .. path)

    local lines
    local function source_line(n)
        if not lines then
            lines = {}
            for line in (source .. "\n"):gmatch("([^\n]*)\n") do lines[#lines + 1] = line:gsub("\r$", "") end
        end
        return lines[n]
    end

    local errors = 0
    for _, problem in ipairs(problems) do
        local first, rest = problem.message:match("^([^\n]*)\n?(.*)$")
        if problem.message:find("^can't find main") then
            printError("error: " .. problem.message)
        else
            local is_error = problem.severity == "error"
            if is_error then errors = errors + 1 end
            local show = is_error and printError or print
            show(name .. ":" .. problem.line .. ": " .. (is_error and "error" or "warning") .. ": " .. first)
            local text = source_line(problem.line)
            if text then
                show(text)
                local pad = text:sub(1, problem.column - 1):gsub("[^\t]", " ")
                show(pad .. "^")
            end
            if rest ~= "" then show(rest) end
        end
    end

    if not lua then
        if errors > 0 then printError(errors == 1 and "1 error" or errors .. " errors") end
        error("", 0)
    end

    local program, err = require "cc.internal.lang_load".load(lua, "@/" .. path, _ENV)
    if not program then
        printError(err)
        error("", 0)
    end
    if not program(table.unpack(args, 2, args.n)) then error("", 0) end
end
breathe.run(main)
