-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's bisect module.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local Exc, throw = py.Exc, py.throw
    local builtin = py.builtin
    local floor = math.floor
    local None = py.None
    local BLT = P.BLT
    local getmetatable = getmetatable

    local function args(a, lo, hi, kw)
        local key = nil
        if kw then
            if kw.lo ~= nil then lo = kw.lo end
            if kw.hi ~= nil then hi = kw.hi end
            key = kw.key
            if key == None then key = nil end
        end
        lo = lo == nil and 0 or py.intval(lo)
        if lo < 0 then throw(Exc.ValueError, "lo must be non-negative") end
        if hi == nil or hi == None then hi = py.builtins.len(a) else hi = py.intval(hi) end
        return lo, hi, key
    end

    local function get(a, i)
        if getmetatable(a) == py.list then return a[i + 1] end
        return py.getitem(a, i)
    end

    local function left(a, x, lo, hi, key)
        while lo < hi do
            local mid = floor((lo + hi) / 2)
            local v = get(a, mid)
            if key then v = key(v) end
            if BLT(v, x) then lo = mid + 1 else hi = mid end
        end
        return lo
    end
    local function right(a, x, lo, hi, key)
        while lo < hi do
            local mid = floor((lo + hi) / 2)
            local v = get(a, mid)
            if key then v = key(v) end
            if BLT(x, v) then hi = mid else lo = mid + 1 end
        end
        return lo
    end

    local meta = { args = { "a", "x", "lo", "hi" }, ndefaults = 2, kwonly = { "key" } }
    local M = {}
    M.bisect_left = builtin("bisect_left", function(a, x, lo, hi)
        local l, h, key = args(a, lo, hi, py.take_kw())
        return left(a, x, l, h, key)
    end, meta)
    M.bisect_right = builtin("bisect_right", function(a, x, lo, hi)
        local l, h, key = args(a, lo, hi, py.take_kw())
        return right(a, x, l, h, key)
    end, meta)
    M.bisect = M.bisect_right
    M.insort_left = builtin("insort_left", function(a, x, lo, hi)
        local l, h, key = args(a, lo, hi, py.take_kw())
        local i = left(a, key and key(x) or x, l, h, key)
        py.callmethod(a, "insert", i, x)
        return None
    end, meta)
    M.insort_right = builtin("insort_right", function(a, x, lo, hi)
        local l, h, key = args(a, lo, hi, py.take_kw())
        local i = right(a, key and key(x) or x, l, h, key)
        py.callmethod(a, "insert", i, x)
        return None
    end, meta)
    M.insort = M.insort_right
    return py.lua_module("bisect", M)
end
