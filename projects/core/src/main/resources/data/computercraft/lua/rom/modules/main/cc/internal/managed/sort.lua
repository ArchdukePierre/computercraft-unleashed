-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- A stable merge sort, shared by the Java and C# runtimes (List.sort and
Collections.sort must keep equal elements in order; table.sort does not).

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local M = {}

local breathe = require("cc.internal.lang_breathe").breathe
local steps = 0
local function count(n)
    steps = steps + n
    if steps > 2048 then
        steps = 0
        breathe()
    end
end

function M.sort(t, lo, hi, cmp)
    local n = hi - lo + 1
    if n < 2 then return end
    local run = 16
    for s = lo, hi, run do
        local e = s + run - 1
        if e > hi then e = hi end
        for i = s + 1, e do
            local v = t[i]
            local j = i - 1
            while j >= s and cmp(t[j], v) > 0 do
                t[j + 1] = t[j]
                j = j - 1
            end
            t[j + 1] = v
        end
        count(e - s + 1)
    end
    if n <= run then return end
    local buf = {}
    local width = run
    while width < n do
        for s = lo, hi, 2 * width do
            local mid = s + width - 1
            if mid >= hi then break end
            local e = s + 2 * width - 1
            if e > hi then e = hi end
            count(e - s + 1)
            if cmp(t[mid], t[mid + 1]) > 0 then
                for k = s, mid do buf[k - s + 1] = t[k] end
                local i, j, k = 1, mid + 1, s
                local ni = mid - s + 1
                local check = k + 2048
                while i <= ni and j <= e do
                    if k > check then
                        check = k + 2048
                        breathe()
                    end
                    if cmp(t[j], buf[i]) < 0 then
                        t[k] = t[j]
                        j = j + 1
                    else
                        t[k] = buf[i]
                        i = i + 1
                    end
                    k = k + 1
                end
                while i <= ni do
                    t[k] = buf[i]
                    i = i + 1
                    k = k + 1
                end
            end
        end
        width = width * 2
    end
end

return M
