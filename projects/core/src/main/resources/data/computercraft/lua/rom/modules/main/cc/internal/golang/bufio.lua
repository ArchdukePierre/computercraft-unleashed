-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's bufio package: the parts written in Lua for speed.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local U = require "cc.internal.golang.unicode"
local OS = require "cc.internal.golang.os"

local sbyte, schar, sfind = string.byte, string.char, string.find
local concat = table.concat
local decode = R.decode
local isSpace = U.IsSpace

local M = {}

function M.sameFunc(a, b) return R.unbox(a) == R.unbox(b) end

M.readLine = OS.readLine

function M.indexByte(s, c)
    local i = sfind(s, schar(c), 1, true)
    if i then return i - 1 end
    return -1
end

function M.skipSpace(s)
    local i, n = 1, #s
    while i <= n do
        local c = sbyte(s, i)
        if c < 0x80 then
            if not (c == 32 or (c >= 9 and c <= 13)) then break end
            i = i + 1
        else
            local r, size = decode(s, i)
            if not isSpace(r) then break end
            i = i + size
        end
    end
    return i - 1
end

function M.nextSpace(s)
    local i, n = 1, #s
    while i <= n do
        local c = sbyte(s, i)
        if c < 0x80 then
            if c == 32 or (c >= 9 and c <= 13) then return i - 1 end
            i = i + 1
        else
            local r, size = decode(s, i)
            if isSpace(r) then return i - 1 end
            i = i + size
        end
    end
    return -1
end

function M.join(parts)
    local n = parts[3]
    if n == 0 then return "" end
    local off = parts[2]
    return concat(parts[1], "", off, off + n - 1)
end

return M
