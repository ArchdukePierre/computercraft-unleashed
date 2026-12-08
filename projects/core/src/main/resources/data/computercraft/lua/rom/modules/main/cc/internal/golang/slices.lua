-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's slices package: sorting ordered values, written in Lua.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local S = require "cc.internal.golang.sort"

local M = {}

function M.sortOrdered(x)
    local d = R.typeof(x)
    local k = d and d.e and d.e.k
    if k == "float64" or k == "float32" then
        S.sortSlice(R.unbox(x), S.floatLess)
    else
        S.sortSlice(R.unbox(x))
    end
end

return M
