-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's os package: the computer's terminal and files.

File names are relative to the shell's current directory, as they are for other programs.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local type, pcall = type, pcall

local M = {}

function M.args()
    local a = R.args
    local t = {}
    for i = 1, #a do t[i] = tostring(a[i]) end
    return { t, 1, #t, #t }
end

function M.Exit(code)
    if type(code) == "table" then code = R.tofloat(code) end
    R.exit(code)
end

function M.Getenv(key)
    if settings and settings.get then
        local ok, v = pcall(settings.get, "golang.env." .. key)
        if ok and type(v) == "string" then return v end
    end
    return ""
end

function M.writeFd(fd, s)
    if fd == 2 then R.stderr(s) else R.stdout(s) end
end

function M.readLine()
    R.flush()
    local line = read()
    if line == nil then return "", false end
    return line, true
end

local function resolve(name)
    if shell and shell.resolve then return shell.resolve(name) end
    return name
end

local function hasFs() return type(fs) == "table" and fs.open ~= nil end

function M.readFile(name)
    if not hasFs() then return "", false, false end
    local path = resolve(name)
    if fs.isDir(path) then return "", true, true end
    if not fs.exists(path) then return "", false, false end
    local h = fs.open(path, "rb")
    if not h then return "", false, false end
    local data = h.readAll() or ""
    h.close()
    return data, true, false
end

function M.writeFile(name, data)
    if not hasFs() then return 4 end
    local path = resolve(name)
    if fs.isDir(path) then return 2 end
    if fs.isReadOnly(path) then return 1 end
    local ok, h = pcall(fs.open, path, "wb")
    if not ok or not h then return 1 end
    local wrote = pcall(h.write, data)
    h.close()
    if not wrote then return 4 end
    return 0
end

function M.appendFile(name, data)
    if not hasFs() then return false end
    local ok, h = pcall(fs.open, resolve(name), "ab")
    if not ok or not h then return false end
    local wrote = pcall(h.write, data)
    h.close()
    return wrote
end

function M.remove(name)
    if not hasFs() then return 2 end
    local path = resolve(name)
    if not fs.exists(path) then return 2 end
    if fs.isReadOnly(path) then return 1 end
    if not pcall(fs.delete, path) then return 1 end
    return 0
end

function M.makeDir(name)
    if not hasFs() then return 1 end
    if not pcall(fs.makeDir, resolve(name)) then return 1 end
    return 0
end

function M.exists(name)
    if not hasFs() then return false, false end
    local path = resolve(name)
    return fs.exists(path), fs.isDir(path)
end

function M.getwd()
    if shell and shell.dir then return "/" .. shell.dir() end
    return "/"
end

function M.hostname()
    if os.getComputerLabel then
        local label = os.getComputerLabel()
        if label then return label end
    end
    if os.getComputerID then return "computer-" .. os.getComputerID() end
    return "localhost"
end

return M
