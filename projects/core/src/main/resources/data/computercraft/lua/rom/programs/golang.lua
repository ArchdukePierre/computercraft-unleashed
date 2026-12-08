-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local args = table.pack(...)

local function usage()
    print("Usage: golang <file.go> [arguments]")
    print("       golang run <file.go> [arguments]")
    print("       golang vet <file.go>")
    print("       golang version")
end

local command = args[1]
local first
if command == "run" or command == "vet" then
    first = 2
elseif command == "version" then
    print("go version go1.22 craftos/lua")
    return
elseif command == nil or command == "help" or command == "-h" or command == "--help" then
    usage()
    return
else
    command = "run"
    first = 1
end

local file = args[first]
if file == nil then
    usage()
    error("", 0)
end

local path = shell.resolve(file)
if fs.isDir(path) then
    printError("golang: " .. file .. " is a directory, not a Go file")
    error("", 0)
end
if not fs.exists(path) then
    if fs.exists(path .. ".go") then
        path = path .. ".go"
        file = file .. ".go"
    else
        printError("golang: cannot find " .. file)
        error("", 0)
    end
end

local handle = fs.open(path, "rb")
if not handle then
    printError("golang: cannot read " .. file)
    error("", 0)
end
local source = handle.readAll() or ""
handle.close()

local shown = file
if not shown:find("^[./]") then shown = "./" .. shown end

local lang = require "cc.internal.lang"
local breathe = require "cc.internal.lang_breathe"

local function sourceLine(n)
    local i = 1
    for line in (source .. "\n"):gmatch("([^\n]*)\n") do
        if i == n then return line end
        i = i + 1
    end
    return ""
end

local function report(problem)
    printError(("%s:%d:%d: %s"):format(shown, problem.line, problem.column, problem.message))
    local text = sourceLine(problem.line):gsub("\r$", "")
    local indent = #text:match("^%s*")
    local caret = problem.column - 1 - indent
    if caret < 0 then caret = 0 end
    local body = text:sub(indent + 1):gsub("\t", " ")
    if body ~= "" then
        printError("    " .. body)
        printError("    " .. (" "):rep(caret) .. "^")
    end
end

local function compile_and_run()
    local lua, problems = breathe.compile(lang, "go", source, "@/" .. path)

    local errors = 0
    for _, problem in ipairs(problems) do
        if problem.severity == "error" then errors = errors + 1 end
    end

    if errors > 0 then
        printError("# command-line-arguments")
        local shownCount = 0
        for _, problem in ipairs(problems) do
            if problem.severity == "error" then
                if shownCount == 10 then
                    printError(("%s:%d:%d: too many errors"):format(shown, problem.line, problem.column))
                    break
                end
                report(problem)
                shownCount = shownCount + 1
            end
        end
        error("", 0)
    end

    if command == "vet" then return end

    local fn, err, limit = require("cc.internal.lang_load").load(lua, "@/" .. path, _ENV)
    if not fn then
        printError(limit and err or "golang: internal error: " .. err)
        error("", 0)
    end

    local status = fn(table.unpack(args, first + 1, args.n))
    if status ~= nil and status ~= 0 then error("", 0) end
end

breathe.run(compile_and_run)
