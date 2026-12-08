-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Number formatting shared by the Java and C# runtimes: the shortest decimal
digits which read back as the same double (or float), and float rounding.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local format, tonumber, pack, unpack = string.format, tonumber, string.pack, string.unpack

local M = {}

function M.fround(x)
    if x ~= x or x == 0 then return x end
    return (unpack("<f", pack("<f", x)))
end
local fround = M.fround

local fmts = {}
for p = 1, 17 do fmts[p] = "%." .. (p - 1) .. "e" end

local function roundtrips(s, x, single)
    local v = tonumber(s)
    if single then return fround(v) == x end
    return v == x
end

function M.shortest(x, single, min)
    local lo, hi = 1, single and 9 or 17
    while lo < hi do
        local mid = lo + (hi - lo - (hi - lo) % 2) / 2
        if roundtrips(format(fmts[mid], x), x, single) then hi = mid else lo = mid + 1 end
    end
    local p = lo
    if min and p < min then p = min end
    local s = format(fmts[p], x)
    local mant, exp = s:match("^(%d[%.%d]*)e([-+]%d+)$")
    if not mant then return "0", 0 end
    local digits = mant:gsub("%.", "")
    digits = digits:gsub("0+$", "")
    if digits == "" then digits = "0" end
    return digits, tonumber(exp)
end

return M
