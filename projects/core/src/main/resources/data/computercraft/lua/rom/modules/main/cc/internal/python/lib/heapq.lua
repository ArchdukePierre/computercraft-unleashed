-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's heapq module, with CPython's exact sift algorithms (so heaps
have the same layout).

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
    local select, getmetatable = select, getmetatable
    local None = py.None
    local list_of = py.list_of
    local BLT = P.BLT

    local function check(heap)
        if getmetatable(heap) ~= py.list and not py.isinstance(heap, py.list) then
            throw(Exc.TypeError, "heap argument must be a list")
        end
    end

    local function siftdown(heap, startpos, pos)
        local newitem = heap[pos + 1]
        while pos > startpos do
            local parentpos = floor((pos - 1) / 2)
            local parent = heap[parentpos + 1]
            if BLT(newitem, parent) then
                heap[pos + 1] = parent
                pos = parentpos
            else
                break
            end
        end
        heap[pos + 1] = newitem
    end

    local function siftup(heap, pos)
        local endpos = #heap
        local startpos = pos
        local newitem = heap[pos + 1]
        local childpos = 2 * pos + 1
        while childpos < endpos do
            local rightpos = childpos + 1
            if rightpos < endpos and not BLT(heap[childpos + 1], heap[rightpos + 1]) then
                childpos = rightpos
            end
            heap[pos + 1] = heap[childpos + 1]
            pos = childpos
            childpos = 2 * pos + 1
        end
        heap[pos + 1] = newitem
        siftdown(heap, startpos, pos)
    end

    local function siftdown_max(heap, startpos, pos)
        local newitem = heap[pos + 1]
        while pos > startpos do
            local parentpos = floor((pos - 1) / 2)
            local parent = heap[parentpos + 1]
            if BLT(parent, newitem) then
                heap[pos + 1] = parent
                pos = parentpos
            else
                break
            end
        end
        heap[pos + 1] = newitem
    end
    local function siftup_max(heap, pos)
        local endpos = #heap
        local startpos = pos
        local newitem = heap[pos + 1]
        local childpos = 2 * pos + 1
        while childpos < endpos do
            local rightpos = childpos + 1
            if rightpos < endpos and not BLT(heap[rightpos + 1], heap[childpos + 1]) then
                childpos = rightpos
            end
            heap[pos + 1] = heap[childpos + 1]
            pos = childpos
            childpos = 2 * pos + 1
        end
        heap[pos + 1] = newitem
        siftdown_max(heap, startpos, pos)
    end

    local M = {}
    M.heappush = builtin("heappush", function(heap, item)
        check(heap)
        heap[#heap + 1] = item
        siftdown(heap, 0, #heap - 1)
        return None
    end)
    M.heappop = builtin("heappop", function(heap)
        check(heap)
        local n = #heap
        if n == 0 then throw(Exc.IndexError, "index out of range") end
        local last = heap[n]
        heap[n] = nil
        if n > 1 then
            local ret = heap[1]
            heap[1] = last
            siftup(heap, 0)
            return ret
        end
        return last
    end)
    M.heapreplace = builtin("heapreplace", function(heap, item)
        check(heap)
        if #heap == 0 then throw(Exc.IndexError, "index out of range") end
        local ret = heap[1]
        heap[1] = item
        siftup(heap, 0)
        return ret
    end)
    M.heappushpop = builtin("heappushpop", function(heap, item)
        check(heap)
        if #heap > 0 and BLT(heap[1], item) then
            item, heap[1] = heap[1], item
            siftup(heap, 0)
        end
        return item
    end)
    M.heapify = builtin("heapify", function(heap)
        check(heap)
        local n = #heap
        for i = floor(n / 2) - 1, 0, -1 do siftup(heap, i) end
        return None
    end)
    M._heapify_max = builtin("_heapify_max", function(heap)
        local n = #heap
        for i = floor(n / 2) - 1, 0, -1 do siftup_max(heap, i) end
        return None
    end)
    M._heappop_max = builtin("_heappop_max", function(heap)
        local n = #heap
        local last = heap[n]
        heap[n] = nil
        if n > 1 then
            local ret = heap[1]
            heap[1] = last
            siftup_max(heap, 0)
            return ret
        end
        return last
    end)

    local function nbest(n, iterable, key, largest)
        n = py.intval(n)
        local items = py.to_array(iterable)
        local size = #items
        if n <= 0 then return list_of({}) end
        local keyfn = key ~= nil and key ~= None and key or nil
        if n == 1 then
            local best, bestkey = nil, nil
            for i = 1, size do
                local v = items[i]
                local k = keyfn and keyfn(v) or v
                if best == nil or (largest and BLT(bestkey, k)) or (not largest and BLT(k, bestkey)) then
                    best, bestkey = v, k
                end
            end
            if best == nil then return list_of({}) end
            return list_of({ best })
        end
        if n >= size then
            local l = list_of(items)
            py.sort_list(l, keyfn, largest)
            return l
        end
        local dec = {}
        for i = 1, size do
            local v = items[i]
            dec[i] = { keyfn and keyfn(v) or v, i, v }
        end
        local less
        if largest then
            less = function(a, b)
                if BLT(b[1], a[1]) then return true end
                if BLT(a[1], b[1]) then return false end
                return a[2] < b[2]
            end
        else
            less = function(a, b)
                if BLT(a[1], b[1]) then return true end
                if BLT(b[1], a[1]) then return false end
                return a[2] < b[2]
            end
        end
        py.merge_sort(dec, size, less)
        local out = {}
        for i = 1, n do out[i] = dec[i][3] end
        return list_of(out)
    end
    M.nlargest = builtin("nlargest", function(n, iterable, key)
        local kw = py.take_kw()
        if kw and kw.key ~= nil then key = kw.key end
        return nbest(n, iterable, key, true)
    end, { args = { "n", "iterable", "key" }, ndefaults = 1 })
    M.nsmallest = builtin("nsmallest", function(n, iterable, key)
        local kw = py.take_kw()
        if kw and kw.key ~= nil then key = kw.key end
        return nbest(n, iterable, key, false)
    end, { args = { "n", "iterable", "key" }, ndefaults = 1 })
    M.merge = builtin("merge", function(...)
        local kw = py.take_kw()
        local key = kw and kw.key
        if key == None then key = nil end
        local reverse = kw and kw.reverse and py.truth(kw.reverse)
        local all = {}
        local order = 0
        for i = 1, select("#", ...) do
            for _, v in py.iterate((select(i, ...))) do
                order = order + 1
                all[order] = { key and key(v) or v, i, order, v }
            end
        end
        local less
        if reverse then
            less = function(a, b)
                if BLT(b[1], a[1]) then return true end
                if BLT(a[1], b[1]) then return false end
                if a[2] ~= b[2] then return a[2] < b[2] end
                return a[3] < b[3]
            end
        else
            less = function(a, b)
                if BLT(a[1], b[1]) then return true end
                if BLT(b[1], a[1]) then return false end
                if a[2] ~= b[2] then return a[2] < b[2] end
                return a[3] < b[3]
            end
        end
        py.merge_sort(all, order, less)
        local i = 0
        return py.make_iterator(function()
            i = i + 1
            local e = all[i]
            if e then return e[4] end
        end, "generator")
    end, { args = {}, vararg = "iterables", kwonly = { "key", "reverse" } })
    return py.lua_module("heapq", M)
end
