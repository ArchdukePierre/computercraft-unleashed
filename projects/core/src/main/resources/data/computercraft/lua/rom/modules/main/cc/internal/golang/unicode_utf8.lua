-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's unicode/utf8 package: the parts written in Lua.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local S = require "cc.internal.golang.strings"

local sbyte, sfind = string.byte, string.find
local decode = R.decode

local M = {}

M.RuneCountInString = S.runeCount

function M.DecodeRuneInString(s)
    if s == "" then return 0xFFFD, 0 end
    return decode(s, 1)
end

function M.DecodeLastRuneInString(s)
    if s == "" then return 0xFFFD, 0 end
    return S.lastRune(s, #s)
end

function M.ValidString(s)
    if not sfind(s, "[\128-\255]") then return true end
    local i, n = 1, #s
    while i <= n do
        local c = sbyte(s, i)
        if c < 0x80 then
            i = i + 1
        else
            local r, size = decode(s, i)
            if r == 0xFFFD and size == 1 then return false end
            i = i + size
        end
    end
    return true
end

function M.FullRuneInString(s)
    local n = #s
    if n == 0 then return false end
    local c = sbyte(s, 1)
    if c < 0xC2 or c > 0xF4 then return true end
    local need = c < 0xE0 and 2 or c < 0xF0 and 3 or 4
    if n >= need then return true end
    local lo, hi = 0x80, 0xBF
    if c == 0xE0 then lo = 0xA0 elseif c == 0xED then hi = 0x9F elseif c == 0xF0 then lo = 0x90 elseif c == 0xF4 then hi = 0x8F end
    local c1 = sbyte(s, 2)
    if n > 1 and (c1 < lo or c1 > hi) then return true end
    local c2 = sbyte(s, 3)
    if n > 2 and (c2 < 0x80 or c2 > 0xBF) then return true end
    return false
end

return M
