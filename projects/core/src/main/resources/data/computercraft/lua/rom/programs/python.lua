-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local runner = require "cc.internal.python.runner"
local drive = require "cc.internal.lang_breathe".run

local args = table.pack(...)

local function usage()
    print("Usage:")
    print("  python file.py [args...]")
    print("  python -c \"code\" [args...]")
    print("  python  (starts the interactive prompt)")
end

local function fail()
    error("", 0)
end

local function finish(ok, lua_error)
    if lua_error then error(lua_error, 0) end
    if not ok then fail() end
    return true
end

if args.n == 0 then
    drive(runner.repl)
    return true
end

local first = args[1]
if first == "-h" or first == "--help" or first == "-?" then
    usage()
    return true
end
if first == "-V" or first == "--version" then
    print("Python 3.10.11")
    return true
end

local rest = {}
if first == "-c" then
    if args.n < 2 then
        printError("Argument expected for the -c option")
        usage()
        fail()
    end
    for i = 3, args.n do rest[#rest + 1] = args[i] end
    return finish(drive(runner.run_source, args[2], "<string>", rest))
end

if first:sub(1, 1) == "-" and first ~= "-" then
    printError("Unknown option: " .. first)
    usage()
    fail()
end

for i = 2, args.n do rest[#rest + 1] = args[i] end
local path = "/" .. shell.resolve(first)
if not fs.exists(path) and fs.exists(path .. ".py") then path = path .. ".py" end
if fs.isDir(path) then
    printError(("python: can't find '__main__' module in '%s'"):format(first))
    fail()
end
return finish(drive(runner.run_file, path, rest))
