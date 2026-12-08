-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's math/bits package: the 64-bit operations, done on two 32-bit halves.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local floor = math.floor
local band, bor, rshift, lshift = bit32.band, bit32.bor, bit32.rshift, bit32.lshift
local split, ubox = R.split, R.ubox

local M = {}

local function pop32(x)
    local n = 0
    while x ~= 0 do
        x = band(x, x - 1)
        n = n + 1
    end
    return n
end

local function clz32(x)
    if x == 0 then return 32 end
    local n = 0
    if band(x, 0xFFFF0000) == 0 then n = n + 16 x = lshift(x, 16) end
    if band(x, 0xFF000000) == 0 then n = n + 8 x = lshift(x, 8) end
    if band(x, 0xF0000000) == 0 then n = n + 4 x = lshift(x, 4) end
    if band(x, 0xC0000000) == 0 then n = n + 2 x = lshift(x, 2) end
    if band(x, 0x80000000) == 0 then n = n + 1 end
    return n
end

local function ctz32(x)
    if x == 0 then return 32 end
    local n = 0
    while band(x, 1) == 0 do
        x = rshift(x, 1)
        n = n + 1
    end
    return n
end

local function rev32(x)
    local r = 0
    for _ = 1, 32 do
        r = bor(lshift(r, 1), band(x, 1))
        x = rshift(x, 1)
    end
    return r
end

local function revbytes32(x)
    return bor(lshift(band(x, 0xFF), 24), lshift(band(rshift(x, 8), 0xFF), 16), lshift(band(rshift(x, 16), 0xFF), 8), rshift(x, 24))
end

function M.OnesCount64(x)
    local h, l = split(x)
    return pop32(h) + pop32(l)
end

function M.LeadingZeros64(x)
    local h, l = split(x)
    if h ~= 0 then return clz32(h) end
    return 32 + clz32(l)
end

function M.TrailingZeros64(x)
    local h, l = split(x)
    if l ~= 0 then return ctz32(l) end
    return 32 + ctz32(h)
end

function M.Reverse64(x)
    local h, l = split(x)
    return ubox(rev32(l), rev32(h))
end

function M.ReverseBytes64(x)
    local h, l = split(x)
    return ubox(revbytes32(l), revbytes32(h))
end

function M.Mul64(x, y)
    local xh, xl = split(x)
    local yh, yl = split(y)
    local a = { xl % 65536, floor(xl / 65536), xh % 65536, floor(xh / 65536) }
    local b = { yl % 65536, floor(yl / 65536), yh % 65536, floor(yh / 65536) }
    local r = { 0, 0, 0, 0, 0, 0, 0, 0 }
    for i = 1, 4 do
        local carry = 0
        for j = 1, 4 do
            local t = r[i + j - 1] + a[i] * b[j] + carry
            carry = floor(t / 65536)
            r[i + j - 1] = t % 65536
        end
        local k = i + 4
        while carry > 0 do
            local t = r[k] + carry
            carry = floor(t / 65536)
            r[k] = t % 65536
            k = k + 1
        end
    end
    return ubox(r[8] * 65536 + r[7], r[6] * 65536 + r[5]), ubox(r[4] * 65536 + r[3], r[2] * 65536 + r[1])
end

return M
