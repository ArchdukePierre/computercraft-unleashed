-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's sort package: the parts written in Lua.

Sorting numbers and strings cannot show the order equal elements end up in, so those use Lua's sort. Sorts with a
user's comparison run Go's own pdqsort, compiled from Go.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local tsort = table.sort

local M = {}

local function floatLess(a, b) return a < b or (a ~= a and b == b) end

local function sortSlice(s, less)
    local arr, off, n = s[1], s[2], s[3]
    if n < 2 then return end
    local tmp = {}
    for i = 1, n do tmp[i] = arr[off + i - 1] end
    R.tick()
    if less then tsort(tmp, less) else tsort(tmp) end
    R.tick()
    for i = 1, n do arr[off + i - 1] = tmp[i] end
end
M.sortSlice = sortSlice

function M.sortInts(x) sortSlice(x) end
function M.sortStrings(x) sortSlice(x) end
function M.sortFloat64s(x) sortSlice(x, floatLess) end

function M.sliceLen(x)
    local s = R.unbox(x)
    if type(s) ~= "table" then R.panic("reflect: call of Swapper on non-slice value") end
    return s[3]
end

function M.swapSlice(x, i, j)
    local s = R.unbox(x)
    local arr, off = s[1], s[2]
    arr[off + i], arr[off + j] = arr[off + j], arr[off + i]
end

M.floatLess = floatLess

return M
