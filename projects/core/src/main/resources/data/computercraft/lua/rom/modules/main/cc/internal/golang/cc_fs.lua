-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/fs package: the computer's files, as the fs API sees them (paths from the root).

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local L = require "cc.internal.golang.cc_lua"

local M = {}

local function message(err)
    return (tostring(err):gsub("^[^:]*:%d+: ", ""))
end

function M.list(path)
    local ok, r = pcall(fs.list, path)
    if not ok then return L.strings(nil), message(r) end
    return L.strings(r), ""
end

function M.getSize(path)
    local ok, r = pcall(fs.getSize, path)
    if not ok then return 0, message(r) end
    return r, ""
end

function M.run(op, a, b)
    local ok, err
    if op == "move" or op == "copy" then ok, err = pcall(fs[op], a, b) else ok, err = pcall(fs[op], a) end
    if not ok then return message(err) end
    return ""
end

function M.readFile(path)
    if fs.isDir(path) then return "", path .. ": Is a directory" end
    local h, err = fs.open(path, "rb")
    if not h then return "", err or (path .. ": No such file") end
    local data = h.readAll() or ""
    h.close()
    return data, ""
end

function M.writeFile(path, data, appendMode)
    local h, err = fs.open(path, appendMode and "ab" or "wb")
    if not h then return err or (path .. ": Cannot write file") end
    h.write(data)
    h.close()
    return ""
end

function M.Exists(path) return fs.exists(path) end
function M.IsDir(path) return fs.isDir(path) end
function M.IsReadOnly(path) return fs.isReadOnly(path) end
function M.IsDriveRoot(path) return fs.isDriveRoot(path) end

local function number(v)
    if type(v) == "number" then return v end
    return -1
end

function M.GetFreeSpace(path) return number(fs.getFreeSpace(path)) end
function M.GetCapacity(path) return number(fs.getCapacity(path)) end

function M.Combine(parts)
    local arr, off, n = parts[1], parts[2], parts[3]
    if n == 0 then return "" end
    return fs.combine(table.unpack(arr, off, off + n - 1))
end

function M.GetName(path) return fs.getName(path) end
function M.GetDir(path) return fs.getDir(path) end
function M.GetDrive(path) return fs.getDrive(path) or "" end
function M.Find(pattern) return L.strings(fs.find(pattern)) end

return M
