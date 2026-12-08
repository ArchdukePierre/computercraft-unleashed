-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- System.Linq for the C# runtime. Queries are lazy, as in .NET: each step
runs as the result is enumerated, so side effects in lambdas happen in the
same order. OrderBy is a stable sort.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local CS = require "cc.internal.csharp.rt"
local int64 = require "cc.internal.managed.int64"
local msort = require "cc.internal.managed.sort"

local type, setmetatable, getmetatable = type, setmetatable, getmetatable

local fail = CS.fail

local Linq = {}
CS.Linq = Linq

local function no_elements() fail(CS.InvalidOperationException, "Sequence contains no elements") end
local function no_match() fail(CS.InvalidOperationException, "Sequence contains no matching element") end
local function null_source(name)
    local e = CS.newEx(CS.ArgumentNullException)
    e._param = name or "source"
    CS.throwAt(e, 4)
end

local Seq = CS.class("System.Linq.Enumerable+Iterator`1")
Seq.__usesClr = false
function Seq.__iter(s) return s.it() end
function Seq.GetEnumerator(s) return CS.enumOf(s.it()) end
CS.setup(Seq, CS.Object, { CS.IEnumerable_1, CS.IEnumerable }, { kind = "class", full = "System.Linq.Enumerable+Iterator`1" })
local function seq(it) return setmetatable({ it = it }, Seq) end

local steps = 0
local function count()
    steps = steps + 1
    if steps > 2048 then
        steps = 0
        CS.breathe()
    end
end
Linq.seq = seq

local function iter(src)
    if src == nil then null_source() end
    return CS.iter(src)
end

local function to_seq(src)
    if src == nil then null_source() end
    return CS.toSeq(src)
end

function Linq.fromSeq(items, n)
    return seq(function()
        local i = 0
        return function()
            i = i + 1
            if i > n then return nil end
            return true, items[i]
        end
    end)
end
local from_seq = Linq.fromSeq

function Linq.Where(src, pred)
    if src == nil then null_source() end
    return seq(function()
        local f = iter(src)
        return function()
            while true do
                local ok, v = f()
                if not ok then return nil end
                if pred(v) then return true, v end
            end
        end
    end)
end
function Linq.WhereI(src, pred)
    if src == nil then null_source() end
    return seq(function()
        local f = iter(src)
        local i = -1
        return function()
            while true do
                local ok, v = f()
                if not ok then return nil end
                i = i + 1
                if pred(v, i) then return true, v end
            end
        end
    end)
end
function Linq.Select(src, sel)
    if src == nil then null_source() end
    return seq(function()
        local f = iter(src)
        return function()
            local ok, v = f()
            if not ok then return nil end
            return true, sel(v)
        end
    end)
end
function Linq.SelectI(src, sel)
    if src == nil then null_source() end
    return seq(function()
        local f = iter(src)
        local i = -1
        return function()
            local ok, v = f()
            if not ok then return nil end
            i = i + 1
            return true, sel(v, i)
        end
    end)
end
function Linq.SelectMany(src, sel)
    if src == nil then null_source() end
    return seq(function()
        local outer = iter(src)
        local inner
        return function()
            while true do
                count()
                if inner then
                    local ok, v = inner()
                    if ok then return true, v end
                    inner = nil
                end
                local ok, o = outer()
                if not ok then return nil end
                inner = iter(sel(o))
            end
        end
    end)
end
function Linq.SelectMany2(src, coll, result)
    if src == nil then null_source() end
    return seq(function()
        local outer = iter(src)
        local inner, cur
        return function()
            while true do
                count()
                if inner then
                    local ok, v = inner()
                    if ok then return true, result(cur, v) end
                    inner = nil
                end
                local ok, o = outer()
                if not ok then return nil end
                cur = o
                inner = iter(coll(o))
            end
        end
    end)
end
function Linq.Cast(src)
    if src == nil then null_source() end
    return seq(function() return iter(src) end)
end
function Linq.OfType(src, t)
    if src == nil then null_source() end
    return seq(function()
        local f = iter(src)
        return function()
            while true do
                local ok, v = f()
                if not ok then return nil end
                if v ~= nil and t:IsInstanceOfType(v) then return true, CS.unboxed(v) end
            end
        end
    end)
end
function Linq.AsEnumerable(src) return src end

local Ordered = CS.class("System.Linq.OrderedEnumerable`2")
local function ordered_iter(o)
    local items, n = to_seq(o.src)
    local keys = {}
    local idx = {}
    for i = 1, n do idx[i] = i end
    for k, spec in ipairs(o.specs) do
        local kv = {}
        for i = 1, n do kv[i] = spec.key(items[i]) end
        keys[k] = kv
    end
    local specs = o.specs
    msort.sort(idx, 1, n, function(a, b)
        for k, spec in ipairs(specs) do
            local c = spec.cmp(keys[k][a], keys[k][b])
            if c ~= 0 then
                if spec.desc then return -c end
                return c
            end
        end
        return 0
    end)
    local i = 0
    return function()
        i = i + 1
        if i > n then return nil end
        return true, items[idx[i]]
    end
end
function Ordered.__iter(o) return ordered_iter(o) end
function Ordered.GetEnumerator(o) return CS.enumOf(ordered_iter(o)) end
CS.setup(Ordered, CS.Object, { CS.IOrderedEnumerable_1, CS.IEnumerable_1 }, { kind = "class", full = "System.Linq.OrderedEnumerable`2" })

local function identity(x) return x end

function Linq.OrderBy(src, key, desc)
    if src == nil then null_source() end
    return setmetatable({ src = src, specs = { { key = key, cmp = CS.compare, desc = desc } } }, Ordered)
end
function Linq.OrderByCmp(src, key, cmp, desc)
    if src == nil then null_source() end
    return setmetatable({ src = src, specs = { { key = key, cmp = CS.comparerFn(cmp), desc = desc } } }, Ordered)
end
function Linq.Order(src, desc) return Linq.OrderBy(src, identity, desc) end
function Linq.ThenBy(o, key, desc)
    local specs = {}
    for i, s in ipairs(o.specs) do specs[i] = s end
    specs[#specs + 1] = { key = key, cmp = CS.compare, desc = desc }
    return setmetatable({ src = o.src, specs = specs }, Ordered)
end
function Linq.Reverse(src)
    if src == nil then null_source() end
    return seq(function()
        local items, n = to_seq(src)
        local i = n + 1
        return function()
            i = i - 1
            if i < 1 then return nil end
            return true, items[i]
        end
    end)
end

local function keymap()
    local index, buckets, keys, vals = {}, {}, {}, {}
    local m = { keys = keys, vals = vals, n = 0 }
    function m.find(k)
        local lk = CS.keyOf(k == nil and m or k)
        if lk ~= nil then return index[lk] end
        local list = buckets[CS.hash(k)]
        if list then
            for _, i in ipairs(list) do
                if CS.equals(keys[i], k) then return i end
            end
        end
        return nil
    end
    function m.add(k, v)
        local n = m.n + 1
        m.n = n
        keys[n], vals[n] = k, v
        local lk = CS.keyOf(k == nil and m or k)
        if lk ~= nil then
            index[lk] = n
        else
            local h = CS.hash(k)
            local list = buckets[h]
            if not list then
                list = {}
                buckets[h] = list
            end
            list[#list + 1] = n
        end
        return n
    end
    return m
end

local Grouping = CS.class("System.Linq.Grouping`2")
CS.Grouping = Grouping
function Grouping.__iter(g)
    local i = 0
    return function()
        i = i + 1
        if i > g.n then return nil end
        return true, g[i]
    end
end
function Grouping.GetEnumerator(g) return CS.enumOf(Grouping.__iter(g)) end
function Grouping.get_Key(g) return g.Key end
function Grouping.get_Count(g) return g.n end
CS.setup(Grouping, CS.Object, { CS.IGrouping_2, CS.IEnumerable_1 }, { kind = "class", full = "System.Linq.Grouping`2" })

local function group(src, key, elem)
    local map = keymap()
    local groups = {}
    for _, v in iter(src) do
        local k = key(v)
        local i = map.find(k)
        local g
        if i then
            g = groups[i]
        else
            g = setmetatable({ Key = k, n = 0 }, Grouping)
            i = map.add(k, g)
            groups[i] = g
        end
        g.n = g.n + 1
        g[g.n] = elem and elem(v) or v
    end
    return groups, map.n, map
end

function Linq.GroupBy(src, key, elem)
    if src == nil then null_source() end
    return seq(function()
        local groups, n = group(src, key, elem)
        local i = 0
        return function()
            i = i + 1
            if i > n then return nil end
            return true, groups[i]
        end
    end)
end
function Linq.GroupByResult(src, key, result)
    if src == nil then null_source() end
    return seq(function()
        local groups, n = group(src, key, nil)
        local i = 0
        return function()
            i = i + 1
            if i > n then return nil end
            local g = groups[i]
            return true, result(g.Key, g)
        end
    end)
end

local Lookup = CS.class("System.Linq.Lookup`2")
CS.Lookup = Lookup
function Lookup.get_Item(l, k)
    local i = l.map.find(k)
    if i then return l.groups[i] end
    return setmetatable({ Key = k, n = 0 }, Grouping)
end
function Lookup.get_Count(l) return l.n end
function Lookup.Contains(l, k) return l.map.find(k) ~= nil end
function Lookup.__iter(l)
    local i = 0
    return function()
        i = i + 1
        if i > l.n then return nil end
        return true, l.groups[i]
    end
end
function Lookup.GetEnumerator(l) return CS.enumOf(Lookup.__iter(l)) end
CS.setup(Lookup, CS.Object, { CS.ILookup_2, CS.IEnumerable_1 }, { kind = "class", full = "System.Linq.Lookup`2" })
function Linq.ToLookup(src, key, elem)
    local groups, n, map = group(src, key, elem)
    return setmetatable({ groups = groups, n = n, map = map }, Lookup)
end

function Linq.ToList(src)
    if src == nil then null_source() end
    local l = CS.List.init(CS.alloc(CS.List, "System.Collections.Generic.List`1[System.Object]"))
    local n = 0
    for _, v in iter(src) do
        l[n] = v
        n = n + 1
    end
    l.n = n
    return l
end
function Linq.ToArray(src)
    if src == nil then null_source() end
    local t = { n = 0 }
    for _, v in iter(src) do
        t[t.n] = v
        t.n = t.n + 1
    end
    local name = "System.Object[]"
    local mt = getmetatable(src)
    if mt and mt.__arr then name = mt.__arr end
    return setmetatable(t, CS.arrayMt(name))
end
function Linq.ToDictionary(src, key, val)
    if src == nil then null_source() end
    local d = CS.Dictionary.init(CS.alloc(CS.Dictionary, "System.Collections.Generic.Dictionary`2[System.Object,System.Object]"))
    for _, v in iter(src) do CS.Dictionary.AddKV(d, key(v), val and val(v) or v) end
    return d
end
function Linq.ToDictionaryKV(src)
    local d = CS.Dictionary.init(CS.alloc(CS.Dictionary, "System.Collections.Generic.Dictionary`2[System.Object,System.Object]"))
    for _, kv in iter(src) do CS.Dictionary.AddKV(d, kv.Key, kv.Value) end
    return d
end
function Linq.ToHashSet(src)
    local s = CS.HashSet.init(CS.alloc(CS.HashSet, "System.Collections.Generic.HashSet`1[System.Object]"))
    for _, v in iter(src) do CS.HashSet.AddSet(s, v) end
    return s
end

local function as_list(src)
    local mt = getmetatable(src)
    if mt and (mt.__arr or mt == CS.List) then return src end
    return nil
end

function Linq.First(src, pred)
    if src == nil then null_source() end
    local l = not pred and as_list(src)
    if l then
        if l.n == 0 then no_elements() end
        return l[0]
    end
    for _, v in iter(src) do
        if not pred or pred(v) then return v end
    end
    if pred then no_match() end
    no_elements()
end
function Linq.FirstOrDefault(src, pred, default)
    if src == nil then null_source() end
    for _, v in iter(src) do
        if not pred or pred(v) then return v end
    end
    return default
end
function Linq.Last(src, pred)
    if src == nil then null_source() end
    local found, last = false, nil
    for _, v in iter(src) do
        if not pred or pred(v) then
            found = true
            last = v
        end
    end
    if not found then
        if pred then no_match() end
        no_elements()
    end
    return last
end
function Linq.LastOrDefault(src, pred, default)
    if src == nil then null_source() end
    local found, last = false, nil
    for _, v in iter(src) do
        if not pred or pred(v) then
            found = true
            last = v
        end
    end
    if not found then return default end
    return last
end
function Linq.Single(src, pred)
    if src == nil then null_source() end
    local found, val = false, nil
    for _, v in iter(src) do
        if not pred or pred(v) then
            if found then
                fail(CS.InvalidOperationException, pred and "Sequence contains more than one matching element" or "Sequence contains more than one element")
            end
            found = true
            val = v
        end
    end
    if not found then
        if pred then no_match() end
        no_elements()
    end
    return val
end
function Linq.SingleOrDefault(src, pred, default)
    if src == nil then null_source() end
    local found, val = false, nil
    for _, v in iter(src) do
        if not pred or pred(v) then
            if found then
                fail(CS.InvalidOperationException, pred and "Sequence contains more than one matching element" or "Sequence contains more than one element")
            end
            found = true
            val = v
        end
    end
    if not found then return default end
    return val
end
local function index_fail()
    local e = CS.newEx(CS.ArgumentOutOfRangeException, "Index was out of range. Must be non-negative and less than the size of the collection.")
    e._param = "index"
    CS.throwAt(e, 4)
end
function Linq.ElementAt(src, i)
    if src == nil then null_source() end
    if type(i) == "table" then i = i:GetOffset(CS.count(src)) end
    local l = as_list(src)
    if l then
        if i < 0 or i >= l.n then index_fail() end
        return l[i]
    end
    if i >= 0 then
        local k = 0
        for _, v in iter(src) do
            if k == i then return v end
            k = k + 1
        end
    end
    index_fail()
end
function Linq.ElementAtOrDefault(src, i, default)
    if src == nil then null_source() end
    if i < 0 then return default end
    local k = 0
    for _, v in iter(src) do
        if k == i then return v end
        k = k + 1
    end
    return default
end
function Linq.DefaultIfEmpty(src, default)
    if src == nil then null_source() end
    return seq(function()
        local f = iter(src)
        local first, empty_done = true, false
        return function()
            local ok, v = f()
            if ok then
                first = false
                return true, v
            end
            if first and not empty_done then
                empty_done = true
                return true, default
            end
            return nil
        end
    end)
end

function Linq.Any(src, pred)
    if src == nil then null_source() end
    if not pred then
        local l = as_list(src)
        if l then return l.n > 0 end
        local ok = iter(src)()
        return ok == true
    end
    for _, v in iter(src) do
        if pred(v) then return true end
    end
    return false
end
function Linq.All(src, pred)
    if src == nil then null_source() end
    for _, v in iter(src) do
        if not pred(v) then return false end
    end
    return true
end
function Linq.Count(src, pred)
    if src == nil then null_source() end
    if not pred then
        local mt = getmetatable(src)
        if mt and (mt.__arr or mt == CS.List or mt == CS.Dictionary or mt == CS.HashSet or mt == CS.Stack) then return CS.count(src) end
        if mt and (mt == CS.Queue or mt == CS.SortedSet or mt == CS.SortedDictionary or mt == CS.LinkedList) then return CS.count(src) end
    end
    local n = 0
    for _, v in iter(src) do
        if not pred or pred(v) then n = n + 1 end
    end
    return n
end
function Linq.Contains(src, value)
    if src == nil then null_source() end
    local mt = getmetatable(src)
    if mt and (mt == CS.HashSet or mt == CS.SortedSet) then return src:Contains(value) end
    for _, v in iter(src) do
        if CS.equals(v, value) then return true end
    end
    return false
end
function Linq.SequenceEqual(a, b)
    if a == nil then null_source("first") end
    if b == nil then null_source("second") end
    local fa, fb = iter(a), iter(b)
    while true do
        local oka, va = fa()
        local okb, vb = fb()
        if not oka or not okb then return not oka and not okb end
        if not CS.equals(va, vb) then return false end
    end
end

local function values(src, sel)
    if src == nil then null_source() end
    local f = iter(src)
    if not sel then return f end
    return function()
        local ok, v = f()
        if not ok then return nil end
        return true, sel(v)
    end
end

function Linq.SumI(src, sel)
    local s = 0
    for _, v in values(src, sel) do
        if v ~= nil then
            s = s + v
            if s >= 2147483648 or s < -2147483648 then CS.overflow() end
        end
    end
    return s
end
function Linq.SumL(src, sel)
    local s = 0
    for _, v in values(src, sel) do
        if v ~= nil then s = CS.laddChecked(s, v) end
    end
    return s
end
function Linq.SumD(src, sel)
    local s = 0
    for _, v in values(src, sel) do
        if v ~= nil then s = s + v end
    end
    return s
end
function Linq.SumF(src, sel)
    local s = 0
    for _, v in values(src, sel) do
        if v ~= nil then s = CS.fround(s + v) end
    end
    return s
end
function Linq.SumM(src, sel)
    local s = CS.Decimal.Zero
    for _, v in values(src, sel) do
        if v ~= nil then s = CS.Decimal.add(s, v) end
    end
    return s
end
local function average(src, sel, add, zero, todouble)
    local s, n = zero, 0
    for _, v in values(src, sel) do
        s = add(s, v)
        n = n + 1
    end
    if n == 0 then no_elements() end
    return todouble(s) / n
end
function Linq.AverageI(src, sel) return average(src, sel, function(a, b) return a + b end, 0, function(x) return x end) end
function Linq.AverageL(src, sel) return average(src, sel, int64.add, 0, int64.todouble) end
function Linq.AverageD(src, sel) return average(src, sel, function(a, b) return a + b end, 0, function(x) return x end) end
function Linq.AverageM(src, sel)
    local s, n = CS.Decimal.Zero, 0
    for _, v in values(src, sel) do
        s = CS.Decimal.add(s, v)
        n = n + 1
    end
    if n == 0 then no_elements() end
    return CS.Decimal.div(s, CS.Decimal.fromint(n))
end
local function extreme(src, sel, default, sign)
    local found, best = false, nil
    for _, v in values(src, sel) do
        if v ~= nil then
            if not found then
                found, best = true, v
            elseif sign * CS.compare(v, best) > 0 then
                best = v
            elseif type(v) == "number" and v ~= v and sign < 0 then
                best = v
            end
        end
    end
    if not found then
        if default == nil then return nil end
        no_elements()
    end
    return best
end
function Linq.Min(src, sel, default) return extreme(src, sel, default, -1) end
function Linq.Max(src, sel, default) return extreme(src, sel, default, 1) end
local function extreme_by(src, key, sign)
    if src == nil then null_source() end
    local found, best, bestk = false, nil, nil
    for _, v in iter(src) do
        local k = key(v)
        if not found then
            found, best, bestk = true, v, k
        elseif k ~= nil and (bestk == nil or sign * CS.compare(k, bestk) > 0) then
            best, bestk = v, k
        end
    end
    if not found then
        return nil
    end
    return best
end
function Linq.MinBy(src, key) return extreme_by(src, key, -1) end
function Linq.MaxBy(src, key) return extreme_by(src, key, 1) end
function Linq.Aggregate1(src, f)
    if src == nil then null_source() end
    local first, acc = true, nil
    for _, v in iter(src) do
        if first then
            first, acc = false, v
        else
            acc = f(acc, v)
        end
    end
    if first then no_elements() end
    return acc
end
function Linq.Aggregate2(src, seed, f)
    if src == nil then null_source() end
    local acc = seed
    for _, v in iter(src) do acc = f(acc, v) end
    return acc
end
function Linq.Aggregate3(src, seed, f, result) return result(Linq.Aggregate2(src, seed, f)) end

local function distinct_iter(f, key)
    local seen = keymap()
    return function()
        while true do
            local ok, v = f()
            if not ok then return nil end
            local k = key and key(v) or v
            if not seen.find(k) then
                seen.add(k, true)
                return true, v
            end
        end
    end
end
function Linq.Distinct(src)
    if src == nil then null_source() end
    return seq(function() return distinct_iter(iter(src), nil) end)
end
function Linq.DistinctBy(src, key)
    if src == nil then null_source() end
    return seq(function() return distinct_iter(iter(src), key) end)
end
local function concat_iter(a, b)
    local f, second = iter(a), false
    return function()
        while true do
            local ok, v = f()
            if ok then return true, v end
            if second then return nil end
            second = true
            f = iter(b)
        end
    end
end
function Linq.Concat(a, b)
    if a == nil then null_source("first") end
    if b == nil then null_source("second") end
    return seq(function() return concat_iter(a, b) end)
end
function Linq.Union(a, b)
    if a == nil then null_source("first") end
    if b == nil then null_source("second") end
    return seq(function() return distinct_iter(concat_iter(a, b), nil) end)
end
function Linq.Intersect(a, b)
    return seq(function()
        local other = keymap()
        for _, v in iter(b) do
            if not other.find(v) then other.add(v, true) end
        end
        local f = distinct_iter(iter(a), nil)
        return function()
            while true do
                local ok, v = f()
                if not ok then return nil end
                if other.find(v) then return true, v end
            end
        end
    end)
end
function Linq.Except(a, b)
    return seq(function()
        local other = keymap()
        for _, v in iter(b) do
            if not other.find(v) then other.add(v, true) end
        end
        local f = distinct_iter(iter(a), nil)
        return function()
            while true do
                local ok, v = f()
                if not ok then return nil end
                if not other.find(v) then return true, v end
            end
        end
    end)
end
function Linq.Take(src, n)
    if src == nil then null_source() end
    if type(n) == "table" then
        return seq(function()
            local items, count = to_seq(src)
            local s, e = n:bounds(count)
            local i = s
            return function()
                i = i + 1
                if i > e then return nil end
                return true, items[i]
            end
        end)
    end
    return seq(function()
        local f = iter(src)
        local i = 0
        return function()
            if i >= n then return nil end
            i = i + 1
            return f()
        end
    end)
end
function Linq.Skip(src, n)
    if src == nil then null_source() end
    return seq(function()
        local f = iter(src)
        local skipped = false
        return function()
            if not skipped then
                skipped = true
                for _ = 1, n do
                    if not f() then return nil end
                end
            end
            return f()
        end
    end)
end
function Linq.TakeWhile(src, pred)
    if src == nil then null_source() end
    return seq(function()
        local f = iter(src)
        local done = false
        return function()
            if done then return nil end
            local ok, v = f()
            if not ok or not pred(v) then
                done = true
                return nil
            end
            return true, v
        end
    end)
end
function Linq.SkipWhile(src, pred)
    if src == nil then null_source() end
    return seq(function()
        local f = iter(src)
        local skipping = true
        return function()
            while true do
                local ok, v = f()
                if not ok then return nil end
                if not skipping or not pred(v) then
                    skipping = false
                    return true, v
                end
            end
        end
    end)
end
function Linq.TakeLast(src, n)
    return seq(function()
        local items, count = to_seq(src)
        local i = count - n
        if i < 0 then i = 0 end
        return function()
            i = i + 1
            if i > count then return nil end
            return true, items[i]
        end
    end)
end
function Linq.SkipLast(src, n)
    return seq(function()
        local items, count = to_seq(src)
        local stop = count - n
        local i = 0
        return function()
            i = i + 1
            if i > stop then return nil end
            return true, items[i]
        end
    end)
end
function Linq.Chunk(src, size)
    if size < 1 then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "'" .. size .. "' must be greater than '0'.")
        e._param = "size"
        e._value, e._hasValue = size, true
        CS.throwAt(e, 3)
    end
    return seq(function()
        local f = iter(src)
        local done = false
        return function()
            if done then return nil end
            local t = { n = 0 }
            while t.n < size do
                local ok, v = f()
                if not ok then
                    done = true
                    break
                end
                t[t.n] = v
                t.n = t.n + 1
            end
            if t.n == 0 then return nil end
            return true, setmetatable(t, CS.arrayMt("System.Object[]"))
        end
    end)
end
function Linq.Append(src, x)
    return seq(function()
        local f = iter(src)
        local done = false
        return function()
            local ok, v = f()
            if ok then return true, v end
            if done then return nil end
            done = true
            return true, x
        end
    end)
end
function Linq.Prepend(src, x)
    return seq(function()
        local f
        return function()
            if not f then
                f = iter(src)
                return true, x
            end
            return f()
        end
    end)
end
function Linq.Zip(a, b, result)
    return seq(function()
        local fa, fb = iter(a), iter(b)
        return function()
            local oka, va = fa()
            if not oka then return nil end
            local okb, vb = fb()
            if not okb then return nil end
            if result then return true, result(va, vb) end
            return true, CS.tuple(va, vb)
        end
    end)
end

function Linq.Join(outer, inner, okey, ikey, result)
    return seq(function()
        local lookup = Linq.ToLookup(inner, ikey, nil)
        local fo = iter(outer)
        local cur, group, gi
        return function()
            while true do
                count()
                if group and gi < group.n then
                    gi = gi + 1
                    return true, result(cur, group[gi])
                end
                local ok, o = fo()
                if not ok then return nil end
                local k = okey(o)
                cur = o
                local idx = k ~= nil and lookup.map.find(k)
                group = idx and lookup.groups[idx] or nil
                gi = 0
            end
        end
    end)
end
function Linq.GroupJoin(outer, inner, okey, ikey, result)
    return seq(function()
        local lookup = Linq.ToLookup(inner, ikey, nil)
        local fo = iter(outer)
        return function()
            local ok, o = fo()
            if not ok then return nil end
            local k = okey(o)
            local idx = k ~= nil and lookup.map.find(k)
            local g = idx and lookup.groups[idx] or setmetatable({ Key = k, n = 0 }, Grouping)
            return true, result(o, g)
        end
    end)
end

function Linq.Range(start, count)
    if count < 0 or start + count - 1 > 2147483647 then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "Specified argument was out of the range of valid values.")
        e._param = "count"
        CS.throwAt(e, 3)
    end
    return seq(function()
        local i = start - 1
        local last = start + count - 1
        return function()
            if i >= last then return nil end
            i = i + 1
            if i % 2048 == 0 then CS.breathe() end
            return true, i
        end
    end)
end
function Linq.Repeat(x, count)
    if count < 0 then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "Specified argument was out of the range of valid values.")
        e._param = "count"
        CS.throwAt(e, 3)
    end
    return seq(function()
        local i = 0
        return function()
            if i >= count then return nil end
            i = i + 1
            if i % 2048 == 0 then CS.breathe() end
            return true, x
        end
    end)
end
function Linq.Empty() return from_seq({}, 0) end

return CS
