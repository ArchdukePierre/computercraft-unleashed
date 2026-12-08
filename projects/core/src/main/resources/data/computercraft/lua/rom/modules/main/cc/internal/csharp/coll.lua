-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- System.Collections.Generic for the C# runtime: List, Dictionary, HashSet,
the sorted collections, Queue, Stack, LinkedList and PriorityQueue, with .NET's
element orders (Dictionary and HashSet keep insertion order and reuse removed
slots last-in first-out; List.Sort is .NET's introsort).

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local CS = require "cc.internal.csharp.rt"
local int64 = require "cc.internal.managed.int64"

local type, setmetatable, getmetatable, rawget, rawequal = type, setmetatable, getmetatable, rawget, rawequal
local floor = math.floor
local remove, insert = table.remove, table.insert
local bxor = bit32.bxor

local fail = CS.fail
local P32 = 4294967296

local function npe() fail(CS.NullReferenceException) end
local function arg_null(name) fail(CS.ArgumentNullException, nil) end
local function modified() fail(CS.InvalidOperationException, "Collection was modified; enumeration operation may not execute.") end

local NAN = {}

local function key_of(v)
    local t = type(v)
    if t == "string" or t == "boolean" then return v end
    if t == "number" then
        if v ~= v then return NAN end
        return v
    end
    if t == "table" then
        local mt = getmetatable(v)
        if mt == nil then return v end
        if mt.__name == "int64" then return "\0L" .. int64.tostring(v) end
        if mt.__eqcustom or mt.__boxtag or mt.__enumbox or mt == CS.Decimal then return nil end
        return v
    end
    return v
end
CS.keyOf = key_of

local function hash(v)
    local t = type(v)
    if v == nil then return 0 end
    if t == "string" then return CS.String.hash(v) end
    if t == "number" then
        if v == floor(v) and v >= -2147483648 and v < 2147483648 then return v end
        return CS.Double.hash(v)
    end
    if t == "boolean" then return v and 1 or 0 end
    if t == "table" then
        local mt = getmetatable(v)
        if mt then
            if mt.__name == "int64" then return CS.Int64.hash(v) end
            if mt.__boxtag or mt.__enumbox then return hash(v.v) end
        end
        local f = v.GetHashCode
        if f then return f(v) end
    end
    return CS.identityHash(v)
end
CS.hash = hash

function CS.hashCombine(...)
    local h = 17
    for i = 1, select("#", ...) do
        local v = select(i, ...)
        h = (h * 31 + (v == nil and 0 or hash(v))) % 4294967296
    end
    if h >= 2147483648 then h = h - 4294967296 end
    return h
end

local function equals(a, b)
    if rawequal(a, b) then return true end
    if a == nil or b == nil then return false end
    local ta = type(a)
    if ta == "number" then return type(b) == "number" and (a == b or (a ~= a and b ~= b)) end
    if ta ~= "table" then return a == b end
    return CS.Equals(a, b)
end
CS.equals = equals

local strcmp

local function compare(a, b)
    if a == nil then return b == nil and 0 or -1 end
    if b == nil then return 1 end
    local ta = type(a)
    if ta == "number" and type(b) == "number" then
        if a < b then return -1 elseif a > b then return 1 elseif a == b then return 0 end
        if a ~= a then return b ~= b and 0 or -1 end
        return 1
    end
    if ta == "string" then
        strcmp = strcmp or CS.strcmp
        return strcmp(a, b)
    end
    if ta == "boolean" then
        if a == b then return 0 end
        return a and 1 or -1
    end
    if ta == "table" then
        local mt = getmetatable(a)
        if mt and mt.__name == "int64" or type(b) == "table" and getmetatable(b) and getmetatable(b).__name == "int64" then
            if type(a) ~= "table" or (mt and mt.__name == "int64") then return int64.cmp(a, b) end
        end
        if mt and (mt.__boxtag or mt.__enumbox) then
            local y = type(b) == "table" and b.v or b
            return compare(a.v, y)
        end
        local f = a.CompareTo
        if f then return f(a, b) end
    end
    if type(b) == "table" and getmetatable(b) and getmetatable(b).__name == "int64" then return int64.cmp(a, b) end
    local e = CS.newEx(CS.InvalidOperationException, "Failed to compare two elements in the array.")
    e._inner = CS.newEx(CS.ArgumentException, "At least one object must implement IComparable.")
    CS.throwAt(e, 3)
end
CS.compare = compare

local function comparer_fn(c)
    if c == nil then return compare end
    if type(c) == "function" then return c end
    local f = rawget(c, "fn")
    if f then return f end
    return function(a, b) return CS.vcall("Compare", c, a, b) end
end
CS.comparerFn = comparer_fn

local function eq_fns(c)
    if c == nil then return nil end
    if rawget(c, "default") then return nil end
    return function(a, b) return c:Equals(a, b) end, function(a) return c:GetHashCode(a) end
end

local Comparer = CS.class("System.Collections.Generic.Comparer`1")
CS.Comparer = Comparer
function Comparer.Compare(self, a, b) return self.fn(a, b) end
CS.setup(Comparer, CS.Object, { CS.IComparer_1 }, { kind = "class", full = "System.Collections.Generic.Comparer`1", abstract = true })
Comparer.Default = setmetatable({ fn = compare }, Comparer)
function Comparer.Create(f) return setmetatable({ fn = f }, Comparer) end
Comparer.__index = function(t, k)
    if k == "fn" then
        local f = function(a, b) return t:Compare(a, b) end
        rawset(t, "fn", f)
        return f
    end
    return Comparer[k]
end

local EqualityComparer = CS.class("System.Collections.Generic.EqualityComparer`1")
CS.EqualityComparer = EqualityComparer
function EqualityComparer.Equals(_, a, b) return equals(a, b) end
function EqualityComparer.GetHashCode(_, a)
    if a == nil then return 0 end
    return hash(a)
end
CS.setup(EqualityComparer, CS.Object, { CS.IEqualityComparer_1 }, { kind = "class", full = "System.Collections.Generic.EqualityComparer`1", abstract = true })
EqualityComparer.Default = setmetatable({ default = true }, EqualityComparer)

local KVP = CS.class("System.Collections.Generic.KeyValuePair`2")
CS.KeyValuePair = KVP
function KVP.new(k, v) return setmetatable({ Key = k, Value = v }, KVP) end
function KVP.ToString(kv) return "[" .. CS.str(kv.Key) .. ", " .. CS.str(kv.Value) .. "]" end
function KVP.Deconstruct(kv, a, b)
    if a then a.v = kv.Key end
    if b then b.v = kv.Value end
    return kv.Key, kv.Value
end
function KVP.Equals(a, b)
    return type(b) == "table" and getmetatable(b) == KVP and equals(a.Key, b.Key) and equals(a.Value, b.Value)
end
function KVP.GetHashCode(kv) return bxor(hash(kv.Key) % P32, hash(kv.Value) % P32) end
CS.setup(KVP, CS.ValueType, {}, { kind = "struct", full = "System.Collections.Generic.KeyValuePair`2" })
KVP.__eqcustom = true
KVP.__default = function() return setmetatable({}, KVP) end

function CS.count(x)
    if x == nil then npe() end
    local mt = getmetatable(x)
    if mt and mt.__arr then return x.n end
    local f = x.get_Count
    if f then return f(x) end
    local n = rawget(x, "n")
    if n then return n end
    n = rawget(x, "count")
    if n then return n end
    n = rawget(x, "Count")
    if n then return n end
    local c = 0
    for _ in CS.iter(x) do c = c + 1 end
    return c
end

function CS.listGet(x, i)
    if x == nil then npe() end
    local mt = getmetatable(x)
    if mt and mt.__arr then return CS.aget(x, i) end
    local f = x.get_Item
    if f then return f(x, i) end
    fail(CS.NotSupportedException)
end
function CS.listSet(x, i, v)
    if x == nil then npe() end
    local mt = getmetatable(x)
    if mt and mt.__arr then return CS.aset(x, i, v) end
    local f = x.set_Item
    if f then return f(x, i, v) end
    fail(CS.NotSupportedException)
end

local function to_seq(src)
    if src == nil then arg_null("collection") end
    local mt = getmetatable(src)
    local out, n = {}, 0
    if mt and (mt.__arr or mt == CS.List) then
        for i = 0, src.n - 1 do out[i + 1] = src[i] end
        return out, src.n
    end
    for _, v in CS.iter(src) do
        n = n + 1
        out[n] = v
    end
    return out, n
end
CS.toSeq = to_seq

local sort_steps = 0
local function count(n)
    sort_steps = sort_steps + n
    if sort_steps > 2048 then
        sort_steps = 0
        CS.breathe()
    end
end

local function introsort(t, lo, hi, cmp)
    local function swap(i, j)
        t[i], t[j] = t[j], t[i]
    end
    local function swap_if_greater(i, j)
        if cmp(t[i], t[j]) > 0 then t[i], t[j] = t[j], t[i] end
    end
    local function insertion(l, h)
        for i = l, h - 1 do
            local v = t[i + 1]
            local j = i
            while j >= l and cmp(v, t[j]) < 0 do
                t[j + 1] = t[j]
                j = j - 1
            end
            t[j + 1] = v
        end
    end
    local function down_heap(base, i, n)
        local d = t[base + i - 1]
        while i <= floor(n / 2) do
            local child = 2 * i
            if child < n and cmp(t[base + child - 1], t[base + child]) < 0 then child = child + 1 end
            if not (cmp(d, t[base + child - 1]) < 0) then break end
            t[base + i - 1] = t[base + child - 1]
            i = child
        end
        t[base + i - 1] = d
    end
    local function heapsort(l, h)
        local n = h - l + 1
        for i = floor(n / 2), 1, -1 do down_heap(l, i, n) end
        for i = n, 2, -1 do
            count(16)
            swap(l, l + i - 1)
            down_heap(l, 1, i - 1)
        end
    end
    local function partition(l, h)
        local mid = l + floor((h - l) / 2)
        swap_if_greater(l, mid)
        swap_if_greater(l, h)
        swap_if_greater(mid, h)
        local pivot = t[mid]
        swap(mid, h - 1)
        local left, right = l, h - 1
        while left < right do
            left = left + 1
            while cmp(t[left], pivot) < 0 do left = left + 1 end
            right = right - 1
            while cmp(pivot, t[right]) < 0 do right = right - 1 end
            if left >= right then break end
            swap(left, right)
        end
        if left ~= h - 1 then swap(left, h - 1) end
        return left
    end
    local function sort(l, h, depth)
        while h > l do
            local size = h - l + 1
            count(size)
            if size <= 16 then
                if size == 2 then
                    swap_if_greater(l, h)
                    return
                end
                if size == 3 then
                    swap_if_greater(l, h - 1)
                    swap_if_greater(l, h)
                    swap_if_greater(h - 1, h)
                    return
                end
                insertion(l, h)
                return
            end
            if depth == 0 then
                heapsort(l, h)
                return
            end
            depth = depth - 1
            local p = partition(l, h)
            sort(p + 1, h, depth)
            h = p - 1
        end
    end
    local n = hi - lo + 1
    if n > 1 then
        local log2 = 0
        local x = n
        while x > 1 do
            x = floor(x / 2)
            log2 = log2 + 1
        end
        sort(lo, hi, 2 * (log2 + 1))
    end
end
CS.introsort = introsort

local function sort_wrapped(t, lo, hi, cmp)
    local ok, err = pcall(introsort, t, lo, hi, cmp)
    if not ok then
        if CS.isException(err) and getmetatable(err) ~= CS.InvalidOperationException then
            local e = CS.newEx(CS.InvalidOperationException, "Failed to compare two elements in the array.")
            e._inner = err
            CS.throwAt(e, 3)
        end
        error(err, 0)
    end
end
CS.sortWrapped = sort_wrapped

local List = CS.class("System.Collections.Generic.List`1")
CS.List = List
List.__usesClr = true

local function index_oob()
    local e = CS.newEx(CS.ArgumentOutOfRangeException, "Index was out of range. Must be non-negative and less than the size of the collection.")
    e._param = "index"
    CS.throwAt(e, 4)
end

function List.init(self)
    self.n = 0
    self.ver = 0
    return self
end
List.initCapacity = function(self, cap)
    if cap < 0 then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "Non-negative number required.")
        e._param = "capacity"
        CS.throwAt(e, 3)
    end
    self.cap = cap
    return List.init(self)
end
function List.initFrom(self, src)
    List.init(self)
    local items, n = to_seq(src)
    for i = 1, n do self[i - 1] = items[i] end
    self.n = n
    return self
end
function List.get(l, i)
    if l == nil then npe() end
    if type(i) == "table" then i = i:GetOffset(l.n) end
    if i < 0 or i >= l.n then index_oob() end
    return l[i]
end
function List.set(l, i, v)
    if l == nil then npe() end
    if type(i) == "table" then i = i:GetOffset(l.n) end
    if i < 0 or i >= l.n then index_oob() end
    l[i] = v
    l.ver = l.ver + 1
end
function List.get_Item(l, i) return List.get(l, i) end
function List.set_Item(l, i, v) return List.set(l, i, v) end
function List.get_Count(l) return l.n end
function List.get_Capacity(l)
    local c = l.cap or 0
    if c < l.n then
        c = c == 0 and 4 or c
        while c < l.n do c = c * 2 end
        l.cap = c
    end
    return c
end
function List.set_Capacity(l, c)
    if c < l.n then fail(CS.ArgumentOutOfRangeException, nil) end
    l.cap = c
end
function List.Add(l, v)
    local n = l.n
    l[n] = v
    l.n = n + 1
    l.ver = l.ver + 1
    local c = l.cap
    if c and n + 1 > c then l.cap = c == 0 and 4 or c * 2 end
end
function List.AddRange(l, src)
    local items, n = to_seq(src)
    for i = 1, n do List.Add(l, items[i]) end
end
function List.Insert(l, idx, v)
    if idx < 0 or idx > l.n then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "Index must be within the bounds of the List.")
        e._param = "index"
        CS.throwAt(e, 3)
    end
    for i = l.n, idx + 1, -1 do l[i] = l[i - 1] end
    l[idx] = v
    l.n = l.n + 1
    l.ver = l.ver + 1
end
function List.InsertRange(l, idx, src)
    local items, n = to_seq(src)
    if idx < 0 or idx > l.n then fail(CS.ArgumentOutOfRangeException, nil) end
    for i = l.n - 1, idx, -1 do l[i + n] = l[i] end
    for i = 1, n do l[idx + i - 1] = items[i] end
    l.n = l.n + n
    l.ver = l.ver + 1
end
function List.IndexOf(l, v)
    for i = 0, l.n - 1 do
        if equals(l[i], v) then return i end
    end
    return -1
end
function List.IndexOfFrom(l, v, start)
    for i = start, l.n - 1 do
        if equals(l[i], v) then return i end
    end
    return -1
end
function List.LastIndexOf(l, v)
    for i = l.n - 1, 0, -1 do
        if equals(l[i], v) then return i end
    end
    return -1
end
function List.Contains(l, v) return List.IndexOf(l, v) >= 0 end
function List.RemoveAt(l, idx)
    if idx < 0 or idx >= l.n then index_oob() end
    for i = idx, l.n - 2 do l[i] = l[i + 1] end
    l[l.n - 1] = nil
    l.n = l.n - 1
    l.ver = l.ver + 1
end
function List.Remove(l, v)
    local i = List.IndexOf(l, v)
    if i < 0 then return false end
    List.RemoveAt(l, i)
    return true
end
function List.RemoveRange(l, idx, count)
    if idx < 0 or count < 0 then fail(CS.ArgumentOutOfRangeException, nil) end
    if l.n - idx < count then
        fail(CS.ArgumentException, "Offset and length were out of bounds for the array or count is greater than the number of elements from index to the end of the source collection.")
    end
    if count == 0 then return end
    local n = l.n
    for i = idx, n - count - 1 do l[i] = l[i + count] end
    for i = n - count, n - 1 do l[i] = nil end
    l.n = n - count
    l.ver = l.ver + 1
end
function List.RemoveAll(l, pred)
    local j = 0
    local n = l.n
    for i = 0, n - 1 do
        local v = l[i]
        if not pred(v) then
            l[j] = v
            j = j + 1
        end
    end
    for i = j, n - 1 do l[i] = nil end
    l.n = j
    if n ~= j then l.ver = l.ver + 1 end
    return n - j
end
function List.Clear(l)
    for i = 0, l.n - 1 do l[i] = nil end
    l.n = 0
    l.ver = l.ver + 1
end
function List.Exists(l, pred) return List.FindIndex(l, pred) >= 0 end
function List.Find(l, pred)
    for i = 0, l.n - 1 do
        if pred(l[i]) then return l[i] end
    end
    return nil
end
function List.FindLast(l, pred)
    for i = l.n - 1, 0, -1 do
        if pred(l[i]) then return l[i] end
    end
    return nil
end
function List.FindIndex(l, pred)
    for i = 0, l.n - 1 do
        if pred(l[i]) then return i end
    end
    return -1
end
function List.FindIndexFrom(l, start, pred)
    for i = start, l.n - 1 do
        if pred(l[i]) then return i end
    end
    return -1
end
function List.FindLastIndex(l, pred)
    for i = l.n - 1, 0, -1 do
        if pred(l[i]) then return i end
    end
    return -1
end
local function new_list_like(l)
    return List.init(CS.alloc(List, rawget(l, "_t")))
end
function List.FindAll(l, pred)
    local r = new_list_like(l)
    for i = 0, l.n - 1 do
        if pred(l[i]) then List.Add(r, l[i]) end
    end
    return r
end
function List.TrueForAll(l, pred)
    for i = 0, l.n - 1 do
        if not pred(l[i]) then return false end
    end
    return true
end
function List.ForEach(l, action)
    local ver = l.ver
    for i = 0, l.n - 1 do
        action(l[i])
        if l.ver ~= ver then modified() end
    end
end
function List.Sort(l)
    if l.n > 1 then sort_wrapped(l, 0, l.n - 1, compare) end
    l.ver = l.ver + 1
end
function List.SortCmp(l, cmp)
    if l.n > 1 then sort_wrapped(l, 0, l.n - 1, cmp) end
    l.ver = l.ver + 1
end
function List.SortComparer(l, c)
    if l.n > 1 then sort_wrapped(l, 0, l.n - 1, comparer_fn(c)) end
    l.ver = l.ver + 1
end
function List.SortRange(l, idx, count, c)
    if count > 1 then sort_wrapped(l, idx, idx + count - 1, comparer_fn(c)) end
    l.ver = l.ver + 1
end
function List.Reverse(l)
    local i, j = 0, l.n - 1
    while i < j do
        l[i], l[j] = l[j], l[i]
        i, j = i + 1, j - 1
    end
    l.ver = l.ver + 1
end
function List.ReverseRange(l, idx, count)
    local i, j = idx, idx + count - 1
    while i < j do
        l[i], l[j] = l[j], l[i]
        i, j = i + 1, j - 1
    end
    l.ver = l.ver + 1
end
function List.GetRange(l, idx, count)
    if idx < 0 or count < 0 then fail(CS.ArgumentOutOfRangeException, nil) end
    if l.n - idx < count then
        fail(CS.ArgumentException, "Offset and length were out of bounds for the array or count is greater than the number of elements from index to the end of the source collection.")
    end
    local r = new_list_like(l)
    for i = idx, idx + count - 1 do List.Add(r, l[i]) end
    return r
end
List.Slice = List.GetRange
function List.GetRangeR(l, range)
    local s, e = range:bounds(l.n)
    return List.GetRange(l, s, e - s)
end
local function elem_array_name(l)
    local t = rawget(l, "_t")
    local inner = t and t:match("^[^%[]*%[(.*)%]$")
    return (inner or "System.Object") .. "[]"
end
function List.ToArray(l)
    local t = { n = l.n }
    for i = 0, l.n - 1 do t[i] = l[i] end
    return setmetatable(t, CS.arrayMt(elem_array_name(l)))
end
local function binary_search(t, lo, hi, v, cmp)
    while lo <= hi do
        local mid = lo + floor((hi - lo) / 2)
        local c = cmp(t[mid], v)
        if c == 0 then return mid end
        if c < 0 then lo = mid + 1 else hi = mid - 1 end
    end
    return -lo - 1
end
CS.binarySearch = binary_search
function List.BinarySearch(l, v) return binary_search(l, 0, l.n - 1, v, compare) end
function List.BinarySearchCmp(l, v, c) return binary_search(l, 0, l.n - 1, v, comparer_fn(c)) end
function List.ConvertAll(l, f)
    local r = List.init(CS.alloc(List, "System.Collections.Generic.List`1[System.Object]"))
    for i = 0, l.n - 1 do List.Add(r, f(l[i])) end
    return r
end
function List.CopyTo(l, arr, idx)
    if l.n > arr.n - idx then fail(CS.ArgumentException, "Destination array was not long enough. Check the destination index, length, and the array's lower bounds.") end
    for i = 0, l.n - 1 do arr[idx + i] = l[i] end
end
function List.CopyToStart(l, arr) List.CopyTo(l, arr, 0) end
function List.AsReadOnly(l)
    return setmetatable({ list = l, _t = (rawget(l, "_t") or ""):gsub("^System%.Collections%.Generic%.List`1", "System.Collections.ObjectModel.ReadOnlyCollection`1") }, CS.ReadOnlyCollection)
end
function List.TrimExcess(l) l.cap = l.n end
function List.EnsureCapacity(l, c)
    local cur = List.get_Capacity(l)
    if cur < c then
        local nc = cur == 0 and 4 or cur * 2
        if nc < c then nc = c end
        l.cap = nc
        return nc
    end
    return cur
end
local ListEnum = CS.class("System.Collections.Generic.List`1+Enumerator")
function ListEnum.MoveNext(e)
    local l = e.l
    if l.ver ~= e.ver then modified() end
    local i = e.i + 1
    if i < l.n then
        e.i = i
        e.cur = l[i]
        return true
    end
    e.i = l.n
    e.cur = nil
    return false
end
function ListEnum.get_Current(e) return e.cur end
function ListEnum.Dispose() end
function ListEnum.Reset(e) e.i = -1 end
CS.setup(ListEnum, CS.ValueType, { CS.IEnumerator_1, CS.IDisposable }, { kind = "struct", full = "System.Collections.Generic.List`1+Enumerator" })
function List.GetEnumerator(l) return setmetatable({ l = l, i = -1, ver = l.ver }, ListEnum) end
function List.__iter(l)
    local i, ver = -1, l.ver
    return function()
        if l.ver ~= ver then modified() end
        i = i + 1
        if i >= l.n then return nil end
        return true, l[i]
    end
end
CS.setup(List, CS.Object, { CS.IList_1, CS.IReadOnlyList_1, CS.IList }, { kind = "class", full = "System.Collections.Generic.List`1" })
List.__usesClr = true

local ROC = CS.class("System.Collections.ObjectModel.ReadOnlyCollection`1")
CS.ReadOnlyCollection = ROC
ROC.__usesClr = true
function ROC.Contains(r, v) return List.Contains(r.list, v) end
function ROC.IndexOf(r, v) return List.IndexOf(r.list, v) end
function ROC.get_Item(r, i) return List.get(r.list, i) end
function ROC.get_Count(r) return r.list.n end
function ROC.GetEnumerator(r) return List.GetEnumerator(r.list) end
function ROC.__iter(r) return List.__iter(r.list) end
CS.setup(ROC, CS.Object, { CS.IList_1, CS.IReadOnlyList_1 }, { kind = "class", full = "System.Collections.ObjectModel.ReadOnlyCollection`1" })
ROC.__usesClr = true

local FREE = setmetatable({}, { __tostring = function() return "FREE" end })
local NULLKEY = {}

local function ht_init(self, comparer)
    self.keys, self.vals = {}, {}
    self.index = {}
    self.buckets = nil
    self.size, self.count = 0, 0
    self.free = {}
    self.ver = 0
    if comparer ~= nil then
        local eq, hc = eq_fns(comparer)
        self.eq, self.hc = eq, hc
        self.comparer = comparer
    end
    return self
end

local function ht_find(self, k)
    local eq = self.eq
    if eq then
        local b = self.buckets
        if not b then return nil end
        local list = b[self.hc(k)]
        if not list then return nil end
        local keys = self.keys
        for i = 1, #list do
            local s = list[i]
            if eq(keys[s], k) then return s end
        end
        return nil
    end
    local lk = key_of(k == nil and NULLKEY or k)
    if lk ~= nil then return self.index[lk] end
    local b = self.buckets
    if not b then return nil end
    local list = b[hash(k)]
    if not list then return nil end
    local keys = self.keys
    for i = 1, #list do
        local s = list[i]
        if equals(keys[s], k) then return s end
    end
    return nil
end

local function ht_link(self, k, slot)
    local eq = self.eq
    local h
    if not eq then
        local lk = key_of(k == nil and NULLKEY or k)
        if lk ~= nil then
            self.index[lk] = slot
            return
        end
        h = hash(k)
    else
        h = self.hc(k)
    end
    local b = self.buckets
    if not b then
        b = {}
        self.buckets = b
    end
    local list = b[h]
    if not list then
        list = {}
        b[h] = list
    end
    list[#list + 1] = slot
end

local function ht_unlink(self, k, slot)
    local eq = self.eq
    local h
    if not eq then
        local lk = key_of(k == nil and NULLKEY or k)
        if lk ~= nil then
            self.index[lk] = nil
            return
        end
        h = hash(k)
    else
        h = self.hc(k)
    end
    local list = self.buckets and self.buckets[h]
    if not list then return end
    for i = 1, #list do
        if list[i] == slot then
            remove(list, i)
            break
        end
    end
    if #list == 0 then self.buckets[h] = nil end
end

local function ht_insert(self, k, v)
    local free = self.free
    local nfree = #free
    local slot
    if nfree > 0 then
        slot = free[nfree]
        free[nfree] = nil
    else
        slot = self.size + 1
        self.size = slot
    end
    self.keys[slot] = k
    self.vals[slot] = v
    self.count = self.count + 1
    self.ver = self.ver + 1
    ht_link(self, k, slot)
    return slot
end

local function ht_remove_slot(self, slot)
    local k = self.keys[slot]
    ht_unlink(self, k, slot)
    self.keys[slot] = FREE
    self.vals[slot] = nil
    self.count = self.count - 1
    local free = self.free
    free[#free + 1] = slot
end

local function ht_clear(self)
    self.keys, self.vals = {}, {}
    self.index = {}
    self.buckets = nil
    self.size, self.count = 0, 0
    self.free = {}
    self.ver = self.ver + 1
end

local Dictionary = CS.class("System.Collections.Generic.Dictionary`2")
CS.Dictionary = Dictionary
Dictionary.__usesClr = true

local function check_key(k)
    if k == nil then
        local e = CS.newEx(CS.ArgumentNullException)
        e._param = "key"
        CS.throwAt(e, 4)
    end
end

function Dictionary.init(self) return ht_init(self, nil) end
function Dictionary.initCapacity(self) return ht_init(self, nil) end
function Dictionary.initComparer(self, c) return ht_init(self, c) end
function Dictionary.initFrom(self, other)
    ht_init(self, rawget(other, "comparer"))
    for _, kv in CS.iter(other) do Dictionary.AddKV(self, kv.Key, kv.Value) end
    return self
end
Dictionary.initFromEnum = Dictionary.initFrom

function Dictionary.get_Item(d, k)
    check_key(k)
    local s = ht_find(d, k)
    if not s then
        local e = CS.newEx(CS.KeyNotFoundException, "The given key '" .. CS.str(k) .. "' was not present in the dictionary.")
        CS.throwAt(e, 3)
    end
    return d.vals[s]
end
function Dictionary.set_Item(d, k, v)
    check_key(k)
    local s = ht_find(d, k)
    if s then
        d.vals[s] = v
        return
    end
    ht_insert(d, k, v)
end
function Dictionary.AddKV(d, k, v)
    check_key(k)
    if ht_find(d, k) then
        fail(CS.ArgumentException, "An item with the same key has already been added. Key: " .. CS.str(k))
    end
    ht_insert(d, k, v)
end
function Dictionary.Add(d, kv) Dictionary.AddKV(d, kv.Key, kv.Value) end
function Dictionary.TryAdd(d, k, v)
    check_key(k)
    if ht_find(d, k) then return false end
    ht_insert(d, k, v)
    return true
end
function Dictionary.RemoveKey(d, k)
    check_key(k)
    local s = ht_find(d, k)
    if not s then return false end
    ht_remove_slot(d, s)
    return true
end
function Dictionary.RemoveOut(d, k, out)
    check_key(k)
    local s = ht_find(d, k)
    if not s then
        out.v = out.d
        return false
    end
    out.v = d.vals[s]
    ht_remove_slot(d, s)
    return true
end
function Dictionary.Remove(d, kv)
    if type(kv) == "table" and getmetatable(kv) == KVP then
        local s = ht_find(d, kv.Key)
        if s and equals(d.vals[s], kv.Value) then
            ht_remove_slot(d, s)
            return true
        end
        return false
    end
    return Dictionary.RemoveKey(d, kv)
end
function Dictionary.ContainsKey(d, k)
    check_key(k)
    return ht_find(d, k) ~= nil
end
function Dictionary.Contains(d, kv)
    local s = ht_find(d, kv.Key)
    return s ~= nil and equals(d.vals[s], kv.Value)
end
function Dictionary.ContainsValue(d, v)
    local keys, vals = d.keys, d.vals
    for i = 1, d.size do
        if keys[i] ~= FREE and equals(vals[i], v) then return true end
    end
    return false
end
function Dictionary.TryGetValue(d, k, out)
    check_key(k)
    local s = ht_find(d, k)
    if s then
        out.v = d.vals[s]
        return true
    end
    out.v = out.d
    return false
end
function Dictionary.GetValueOrDefault(d, k, default)
    if d == nil then npe() end
    local s = ht_find(d, k)
    if s then return d.vals[s] end
    return default
end
function Dictionary.Clear(d) ht_clear(d) end
function Dictionary.get_Count(d) return d.count end
function Dictionary.EnsureCapacity(d, c) return c > d.count and c or d.count end
function Dictionary.TrimExcess() end

local function dict_iter(d, what)
    local i, ver = 0, d.ver
    local keys, vals, size = d.keys, d.vals, d.size
    return function()
        if d.ver ~= ver then modified() end
        keys, vals, size = d.keys, d.vals, d.size
        while true do
            i = i + 1
            if i > size then return nil end
            local k = keys[i]
            if k ~= FREE then
                if what == 1 then return true, k end
                if what == 2 then return true, vals[i] end
                return true, setmetatable({ Key = k, Value = vals[i] }, KVP)
            end
        end
    end
end
function Dictionary.__iter(d) return dict_iter(d, 0) end

local LuaEnum = CS.class("System.Collections.Generic.Enumerator")
function LuaEnum.MoveNext(e)
    local ok, v = e.f()
    if ok then
        e.cur = v
        return true
    end
    e.cur = nil
    return false
end
function LuaEnum.get_Current(e) return e.cur end
function LuaEnum.Dispose() end
CS.setup(LuaEnum, CS.Object, { CS.IEnumerator_1, CS.IDisposable }, { kind = "class", full = "System.Collections.Generic.Enumerator" })
local function enum_of(f) return setmetatable({ f = f }, LuaEnum) end
CS.enumOf = enum_of

function Dictionary.GetEnumerator(d) return enum_of(dict_iter(d, 0)) end

local DictKeys = CS.class("System.Collections.Generic.Dictionary`2+KeyCollection")
CS.DictKeys = DictKeys
DictKeys.__usesClr = true
function DictKeys.__iter(k) return dict_iter(k.d, 1) end
function DictKeys.GetEnumerator(k) return enum_of(dict_iter(k.d, 1)) end
function DictKeys.Contains(k, key) return ht_find(k.d, key) ~= nil end
function DictKeys.get_Count(k) return k.d.count end
function DictKeys.CopyTo(k, arr, idx)
    for _, v in dict_iter(k.d, 1) do
        arr[idx] = v
        idx = idx + 1
    end
end
CS.setup(DictKeys, CS.Object, { CS.ICollection_1, CS.IReadOnlyCollection_1 }, { kind = "class", full = "System.Collections.Generic.Dictionary`2+KeyCollection" })
DictKeys.__usesClr = true

local DictValues = CS.class("System.Collections.Generic.Dictionary`2+ValueCollection")
CS.DictValues = DictValues
DictValues.__usesClr = true
function DictValues.__iter(k) return dict_iter(k.d, 2) end
function DictValues.GetEnumerator(k) return enum_of(dict_iter(k.d, 2)) end
function DictValues.get_Count(k) return k.d.count end
function DictValues.CopyTo(k, arr, idx)
    for _, v in dict_iter(k.d, 2) do
        arr[idx] = v
        idx = idx + 1
    end
end
function DictValues.Contains(k, v) return Dictionary.ContainsValue(k.d, v) end
CS.setup(DictValues, CS.Object, { CS.ICollection_1, CS.IReadOnlyCollection_1 }, { kind = "class", full = "System.Collections.Generic.Dictionary`2+ValueCollection" })
DictValues.__usesClr = true

local function sub_name(t, suffix)
    local args = t and t:match("(%[.*%])$") or ""
    return "System.Collections.Generic.Dictionary`2+" .. suffix .. args
end
function Dictionary.get_Keys(d) return setmetatable({ d = d, _t = sub_name(rawget(d, "_t"), "KeyCollection") }, DictKeys) end
function Dictionary.get_Values(d) return setmetatable({ d = d, _t = sub_name(rawget(d, "_t"), "ValueCollection") }, DictValues) end
CS.setup(Dictionary, CS.Object, { CS.IDictionary_2, CS.IReadOnlyDictionary_2, CS.IDictionary }, { kind = "class", full = "System.Collections.Generic.Dictionary`2" })
Dictionary.__usesClr = true

local HashSet = CS.class("System.Collections.Generic.HashSet`1")
CS.HashSet = HashSet
HashSet.__usesClr = true

function HashSet.init(self) return ht_init(self, nil) end
function HashSet.initCapacity(self) return ht_init(self, nil) end
function HashSet.initComparer(self, c) return ht_init(self, c) end
function HashSet.initFrom(self, src)
    ht_init(self, nil)
    for _, v in CS.iter(src) do HashSet.AddSet(self, v) end
    return self
end
function HashSet.AddSet(s, v)
    if ht_find(s, v) then return false end
    ht_insert(s, v, true)
    return true
end
function HashSet.Add(s, v) HashSet.AddSet(s, v) end
function HashSet.Remove(s, v)
    local slot = ht_find(s, v)
    if not slot then return false end
    ht_remove_slot(s, slot)
    return true
end
function HashSet.Contains(s, v) return ht_find(s, v) ~= nil end
function HashSet.Clear(s) ht_clear(s) end
function HashSet.get_Count(s) return s.count end
local function set_iter(s)
    local i, ver = 0, s.ver
    return function()
        if s.ver ~= ver then modified() end
        local keys = s.keys
        while true do
            i = i + 1
            if i > s.size then return nil end
            local k = keys[i]
            if k ~= FREE then return true, k end
        end
    end
end
function HashSet.__iter(s) return set_iter(s) end
function HashSet.GetEnumerator(s) return enum_of(set_iter(s)) end
local function other_set(s, other)
    if type(other) == "table" and getmetatable(other) == HashSet and rawget(other, "comparer") == rawget(s, "comparer") then return other end
    local o = ht_init(CS.alloc(HashSet), rawget(s, "comparer"))
    for _, v in CS.iter(other) do HashSet.AddSet(o, v) end
    return o
end
function HashSet.UnionWith(s, other)
    for _, v in CS.iter(other) do HashSet.AddSet(s, v) end
end
function HashSet.IntersectWith(s, other)
    local o = other_set(s, other)
    local keys = s.keys
    for i = 1, s.size do
        local k = keys[i]
        if k ~= FREE and not ht_find(o, k) then ht_remove_slot(s, i) end
    end
end
function HashSet.ExceptWith(s, other)
    for _, v in CS.iter(other) do HashSet.Remove(s, v) end
end
function HashSet.SymmetricExceptWith(s, other)
    local o = other_set(s, other)
    for _, v in set_iter(o) do
        if not HashSet.Remove(s, v) then HashSet.AddSet(s, v) end
    end
end
function HashSet.IsSubsetOf(s, other)
    local o = other_set(s, other)
    for _, v in set_iter(s) do
        if not ht_find(o, v) then return false end
    end
    return true
end
function HashSet.IsSupersetOf(s, other)
    for _, v in CS.iter(other) do
        if not ht_find(s, v) then return false end
    end
    return true
end
function HashSet.IsProperSubsetOf(s, other)
    local o = other_set(s, other)
    return o.count > s.count and HashSet.IsSubsetOf(s, o)
end
function HashSet.IsProperSupersetOf(s, other)
    local o = other_set(s, other)
    return s.count > o.count and HashSet.IsSupersetOf(s, o)
end
function HashSet.Overlaps(s, other)
    for _, v in CS.iter(other) do
        if ht_find(s, v) then return true end
    end
    return false
end
function HashSet.SetEquals(s, other)
    local o = other_set(s, other)
    return o.count == s.count and HashSet.IsSubsetOf(s, o)
end
function HashSet.RemoveWhere(s, pred)
    local n = 0
    local keys = s.keys
    for i = 1, s.size do
        local k = keys[i]
        if k ~= FREE and pred(k) then
            ht_remove_slot(s, i)
            n = n + 1
        end
    end
    return n
end
function HashSet.TryGetValue(s, v, out)
    local slot = ht_find(s, v)
    if slot then
        out.v = s.keys[slot]
        return true
    end
    out.v = out.d
    return false
end
function HashSet.CopyTo(s, arr, idx)
    for _, v in set_iter(s) do
        arr[idx] = v
        idx = idx + 1
    end
end
CS.setup(HashSet, CS.Object, { CS.ISet_1, CS.IReadOnlySet_1 }, { kind = "class", full = "System.Collections.Generic.HashSet`1" })
HashSet.__usesClr = true

local function sorted_find(keys, n, k, cmp)
    local lo, hi = 1, n
    while lo <= hi do
        local mid = floor((lo + hi) / 2)
        local c = cmp(keys[mid], k)
        if c == 0 then return mid, true end
        if c < 0 then lo = mid + 1 else hi = mid - 1 end
    end
    return lo, false
end

local SortedSet = CS.class("System.Collections.Generic.SortedSet`1")
CS.SortedSet = SortedSet
SortedSet.__usesClr = true
function SortedSet.init(self)
    self.items = {}
    self.cmp = compare
    self.ver = 0
    return self
end
function SortedSet.initComparer(self, c)
    SortedSet.init(self)
    self.cmp = comparer_fn(c)
    self.comparer = c
    return self
end
function SortedSet.initFrom(self, src)
    SortedSet.init(self)
    for _, v in CS.iter(src) do SortedSet.AddSet(self, v) end
    return self
end
function SortedSet.initFromComparer(self, src, c)
    SortedSet.initComparer(self, c)
    for _, v in CS.iter(src) do SortedSet.AddSet(self, v) end
    return self
end
function SortedSet.get_Count(s) return #s.items end
function SortedSet.AddSet(s, v)
    local items = s.items
    local pos, found = sorted_find(items, #items, v, s.cmp)
    if found then return false end
    insert(items, pos, v)
    s.ver = s.ver + 1
    return true
end
function SortedSet.Add(s, v) SortedSet.AddSet(s, v) end
function SortedSet.Remove(s, v)
    local items = s.items
    local pos, found = sorted_find(items, #items, v, s.cmp)
    if not found then return false end
    remove(items, pos)
    s.ver = s.ver + 1
    return true
end
function SortedSet.Contains(s, v)
    local _, found = sorted_find(s.items, #s.items, v, s.cmp)
    return found
end
function SortedSet.Clear(s)
    s.items = {}
    s.ver = s.ver + 1
end
function SortedSet.get_Min(s) return s.items[1] end
function SortedSet.get_Max(s) return s.items[#s.items] end
local function sorted_iter(s, reverse)
    local items, ver = s.items, s.ver
    local n = #items
    local i = reverse and n + 1 or 0
    return function()
        if s.ver ~= ver then modified() end
        if reverse then i = i - 1 else i = i + 1 end
        if i < 1 or i > n then return nil end
        return true, items[i]
    end
end
function SortedSet.__iter(s) return sorted_iter(s, false) end
function SortedSet.GetEnumerator(s) return enum_of(sorted_iter(s, false)) end
function SortedSet.Reverse(s)
    local items = {}
    for i = #s.items, 1, -1 do items[#items + 1] = s.items[i] end
    return CS.Linq.fromSeq(items, #items)
end
function SortedSet.UnionWith(s, other)
    for _, v in CS.iter(other) do SortedSet.AddSet(s, v) end
end
function SortedSet.IntersectWith(s, other)
    local keep = {}
    for _, v in CS.iter(other) do
        if SortedSet.Contains(s, v) then keep[#keep + 1] = v end
    end
    s.items = {}
    for _, v in ipairs(keep) do SortedSet.AddSet(s, v) end
end
function SortedSet.ExceptWith(s, other)
    for _, v in CS.iter(other) do SortedSet.Remove(s, v) end
end
function SortedSet.IsSubsetOf(s, other)
    local o = SortedSet.initComparer(CS.alloc(SortedSet), s.comparer)
    for _, v in CS.iter(other) do SortedSet.AddSet(o, v) end
    for _, v in ipairs(s.items) do
        if not SortedSet.Contains(o, v) then return false end
    end
    return true
end
function SortedSet.IsSupersetOf(s, other)
    for _, v in CS.iter(other) do
        if not SortedSet.Contains(s, v) then return false end
    end
    return true
end
function SortedSet.Overlaps(s, other)
    for _, v in CS.iter(other) do
        if SortedSet.Contains(s, v) then return true end
    end
    return false
end
function SortedSet.SetEquals(s, other)
    local o = SortedSet.initComparer(CS.alloc(SortedSet), s.comparer)
    for _, v in CS.iter(other) do SortedSet.AddSet(o, v) end
    if #o.items ~= #s.items then return false end
    for i = 1, #s.items do
        if s.cmp(s.items[i], o.items[i]) ~= 0 then return false end
    end
    return true
end
function SortedSet.RemoveWhere(s, pred)
    local keep, n = {}, 0
    for _, v in ipairs(s.items) do
        if pred(v) then n = n + 1 else keep[#keep + 1] = v end
    end
    s.items = keep
    s.ver = s.ver + 1
    return n
end
function SortedSet.GetViewBetween(s, lo, hi)
    local o = SortedSet.initComparer(CS.alloc(SortedSet, rawget(s, "_t")), s.comparer)
    for _, v in ipairs(s.items) do
        if s.cmp(v, lo) >= 0 and s.cmp(v, hi) <= 0 then o.items[#o.items + 1] = v end
    end
    return o
end
function SortedSet.CopyTo(s, arr, idx)
    for i, v in ipairs(s.items) do arr[idx + i - 1] = v end
end
CS.setup(SortedSet, CS.Object, { CS.ISet_1, CS.IReadOnlySet_1 }, { kind = "class", full = "System.Collections.Generic.SortedSet`1" })
SortedSet.__usesClr = true

local function sorted_map(full, name)
    local M = CS.class(full)
    CS[name] = M
    M.__usesClr = true
    function M.init(self)
        self.keys, self.vals = {}, {}
        self.cmp = compare
        self.ver = 0
        return self
    end
    function M.initComparer(self, c)
        M.init(self)
        self.cmp = comparer_fn(c)
        self.comparer = c
        return self
    end
    function M.initFrom(self, other)
        M.init(self)
        for _, kv in CS.iter(other) do M.AddKV(self, kv.Key, kv.Value) end
        return self
    end
    function M.get_Count(m) return #m.keys end
    function M.get_Item(m, k)
        check_key(k)
        local pos, found = sorted_find(m.keys, #m.keys, k, m.cmp)
        if not found then
            CS.throwAt(CS.newEx(CS.KeyNotFoundException, "The given key '" .. CS.str(k) .. "' was not present in the dictionary."), 3)
        end
        return m.vals[pos]
    end
    function M.set_Item(m, k, v)
        check_key(k)
        local pos, found = sorted_find(m.keys, #m.keys, k, m.cmp)
        if found then
            m.vals[pos] = v
        else
            insert(m.keys, pos, k)
            insert(m.vals, pos, v)
        end
        m.ver = m.ver + 1
    end
    function M.AddKV(m, k, v)
        check_key(k)
        local pos, found = sorted_find(m.keys, #m.keys, k, m.cmp)
        if found then
            local shown = name == "SortedDictionary" and "[" .. CS.str(k) .. ", " .. CS.str(v) .. "]" or CS.str(k)
            fail(CS.ArgumentException, "An item with the same key has already been added. Key: " .. shown)
        end
        insert(m.keys, pos, k)
        insert(m.vals, pos, v)
        m.ver = m.ver + 1
    end
    function M.Add(m, kv) M.AddKV(m, kv.Key, kv.Value) end
    function M.TryAdd(m, k, v)
        local _, found = sorted_find(m.keys, #m.keys, k, m.cmp)
        if found then return false end
        M.AddKV(m, k, v)
        return true
    end
    function M.RemoveKey(m, k)
        check_key(k)
        local pos, found = sorted_find(m.keys, #m.keys, k, m.cmp)
        if not found then return false end
        remove(m.keys, pos)
        remove(m.vals, pos)
        m.ver = m.ver + 1
        return true
    end
    M.Remove = M.RemoveKey
    function M.RemoveAt(m, i)
        remove(m.keys, i + 1)
        remove(m.vals, i + 1)
        m.ver = m.ver + 1
    end
    function M.ContainsKey(m, k)
        check_key(k)
        local _, found = sorted_find(m.keys, #m.keys, k, m.cmp)
        return found
    end
    function M.ContainsValue(m, v)
        for _, x in ipairs(m.vals) do
            if equals(x, v) then return true end
        end
        return false
    end
    function M.TryGetValue(m, k, out)
        local pos, found = sorted_find(m.keys, #m.keys, k, m.cmp)
        if found then
            out.v = m.vals[pos]
            return true
        end
        out.v = out.d
        return false
    end
    function M.IndexOfKey(m, k)
        local pos, found = sorted_find(m.keys, #m.keys, k, m.cmp)
        return found and pos - 1 or -1
    end
    function M.IndexOfValue(m, v)
        for i, x in ipairs(m.vals) do
            if equals(x, v) then return i - 1 end
        end
        return -1
    end
    function M.GetKeyAtIndex(m, i) return m.keys[i + 1] end
    function M.GetValueAtIndex(m, i) return m.vals[i + 1] end
    function M.Clear(m)
        m.keys, m.vals = {}, {}
        m.ver = m.ver + 1
    end
    local function it(m, what)
        local i, ver = 0, m.ver
        return function()
            if m.ver ~= ver then modified() end
            i = i + 1
            local k = m.keys[i]
            if i > #m.keys then return nil end
            if what == 1 then return true, k end
            if what == 2 then return true, m.vals[i] end
            return true, setmetatable({ Key = k, Value = m.vals[i] }, KVP)
        end
    end
    function M.__iter(m) return it(m, 0) end
    function M.GetEnumerator(m) return enum_of(it(m, 0)) end
    function M.get_Keys(m)
        local l = List.init(CS.alloc(List))
        for _, k in ipairs(m.keys) do List.Add(l, k) end
        return l
    end
    function M.get_Values(m)
        local l = List.init(CS.alloc(List))
        for _, v in ipairs(m.vals) do List.Add(l, v) end
        return l
    end
    CS.setup(M, CS.Object, { CS.IDictionary_2, CS.IReadOnlyDictionary_2 }, { kind = "class", full = full })
    M.__usesClr = true
    return M
end
sorted_map("System.Collections.Generic.SortedDictionary`2", "SortedDictionary")
sorted_map("System.Collections.Generic.SortedList`2", "SortedList")

local Queue = CS.class("System.Collections.Generic.Queue`1")
CS.Queue = Queue
Queue.__usesClr = true
function Queue.init(self)
    self.head, self.tail = 1, 0
    self.items = {}
    self.ver = 0
    return self
end
function Queue.initFrom(self, src)
    Queue.init(self)
    for _, v in CS.iter(src) do Queue.Enqueue(self, v) end
    return self
end
function Queue.get_Count(q) return q.tail - q.head + 1 end
function Queue.Enqueue(q, v)
    q.tail = q.tail + 1
    q.items[q.tail] = v
    q.ver = q.ver + 1
end
local function queue_empty() fail(CS.InvalidOperationException, "Queue empty.") end
function Queue.Dequeue(q)
    if q.tail < q.head then queue_empty() end
    local v = q.items[q.head]
    q.items[q.head] = nil
    q.head = q.head + 1
    q.ver = q.ver + 1
    return v
end
function Queue.Peek(q)
    if q.tail < q.head then queue_empty() end
    return q.items[q.head]
end
function Queue.TryDequeue(q, out)
    if q.tail < q.head then
        out.v = out.d
        return false
    end
    out.v = Queue.Dequeue(q)
    return true
end
function Queue.TryPeek(q, out)
    if q.tail < q.head then
        out.v = out.d
        return false
    end
    out.v = q.items[q.head]
    return true
end
function Queue.Contains(q, v)
    for i = q.head, q.tail do
        if equals(q.items[i], v) then return true end
    end
    return false
end
function Queue.Clear(q)
    q.items = {}
    q.head, q.tail = 1, 0
    q.ver = q.ver + 1
end
local function queue_iter(q)
    local i, ver = q.head - 1, q.ver
    return function()
        if q.ver ~= ver then modified() end
        i = i + 1
        if i > q.tail then return nil end
        return true, q.items[i]
    end
end
function Queue.__iter(q) return queue_iter(q) end
function Queue.GetEnumerator(q) return enum_of(queue_iter(q)) end
local function elem_name(o)
    local t = rawget(o, "_t")
    local inner = t and t:match("^[^%[]*%[(.*)%]$")
    return (inner or "System.Object") .. "[]"
end
function Queue.ToArray(q)
    local t = { n = 0 }
    for i = q.head, q.tail do
        t[t.n] = q.items[i]
        t.n = t.n + 1
    end
    return setmetatable(t, CS.arrayMt(elem_name(q)))
end
CS.setup(Queue, CS.Object, { CS.IEnumerable_1, CS.IReadOnlyCollection_1, CS.ICollection }, { kind = "class", full = "System.Collections.Generic.Queue`1" })
Queue.__usesClr = true

local Stack = CS.class("System.Collections.Generic.Stack`1")
CS.Stack = Stack
Stack.__usesClr = true
function Stack.init(self)
    self.n = 0
    self.ver = 0
    return self
end
function Stack.initFrom(self, src)
    Stack.init(self)
    for _, v in CS.iter(src) do Stack.Push(self, v) end
    return self
end
function Stack.get_Count(s) return s.n end
function Stack.Push(s, v)
    s[s.n] = v
    s.n = s.n + 1
    s.ver = s.ver + 1
end
local function stack_empty() fail(CS.InvalidOperationException, "Stack empty.") end
function Stack.Pop(s)
    if s.n == 0 then stack_empty() end
    s.n = s.n - 1
    local v = s[s.n]
    s[s.n] = nil
    s.ver = s.ver + 1
    return v
end
function Stack.Peek(s)
    if s.n == 0 then stack_empty() end
    return s[s.n - 1]
end
function Stack.TryPop(s, out)
    if s.n == 0 then
        out.v = out.d
        return false
    end
    out.v = Stack.Pop(s)
    return true
end
function Stack.TryPeek(s, out)
    if s.n == 0 then
        out.v = out.d
        return false
    end
    out.v = s[s.n - 1]
    return true
end
function Stack.Contains(s, v)
    for i = 0, s.n - 1 do
        if equals(s[i], v) then return true end
    end
    return false
end
function Stack.Clear(s)
    for i = 0, s.n - 1 do s[i] = nil end
    s.n = 0
    s.ver = s.ver + 1
end
local function stack_iter(s)
    local i, ver = s.n, s.ver
    return function()
        if s.ver ~= ver then modified() end
        i = i - 1
        if i < 0 then return nil end
        return true, s[i]
    end
end
function Stack.__iter(s) return stack_iter(s) end
function Stack.GetEnumerator(s) return enum_of(stack_iter(s)) end
function Stack.ToArray(s)
    local t = { n = s.n }
    for i = 0, s.n - 1 do t[i] = s[s.n - 1 - i] end
    return setmetatable(t, CS.arrayMt(elem_name(s)))
end
CS.setup(Stack, CS.Object, { CS.IEnumerable_1, CS.IReadOnlyCollection_1, CS.ICollection }, { kind = "class", full = "System.Collections.Generic.Stack`1" })
Stack.__usesClr = true

local LinkedListNode = CS.class("System.Collections.Generic.LinkedListNode`1")
CS.LinkedListNode = LinkedListNode
function LinkedListNode.init(self, v)
    self.value = v
    return self
end
function LinkedListNode.setValue(node, v) node.value = v end
function LinkedListNode.get_Next(node)
    local l = node.list
    if l == nil or node.next == l.head then return nil end
    return node.next
end
function LinkedListNode.get_Previous(node)
    local l = node.list
    if l == nil or node == l.head then return nil end
    return node.prev
end
function LinkedListNode.get_List(node) return node.list end
function LinkedListNode.get_Value(node) return node.value end
CS.setup(LinkedListNode, CS.Object, {}, { kind = "class", full = "System.Collections.Generic.LinkedListNode`1" })

local LinkedList = CS.class("System.Collections.Generic.LinkedList`1")
CS.LinkedList = LinkedList
LinkedList.__usesClr = true
function LinkedList.init(self)
    self.count = 0
    self.ver = 0
    return self
end
function LinkedList.initFrom(self, src)
    LinkedList.init(self)
    for _, v in CS.iter(src) do LinkedList.AddLast(self, v) end
    return self
end
function LinkedList.get_Count(l) return l.count end
function LinkedList.get_First(l) return l.head end
function LinkedList.get_Last(l) return l.head and l.head.prev end
local function new_node(l, v) return setmetatable({ value = v, list = l }, LinkedListNode) end
local function insert_before(l, node, new)
    new.next = node
    new.prev = node.prev
    node.prev.next = new
    node.prev = new
    l.count = l.count + 1
    l.ver = l.ver + 1
end
local function insert_empty(l, new)
    new.next = new
    new.prev = new
    l.head = new
    l.count = l.count + 1
    l.ver = l.ver + 1
end
function LinkedList.AddLast(l, v)
    local node = new_node(l, v)
    if l.head == nil then insert_empty(l, node) else insert_before(l, l.head, node) end
    return node
end
function LinkedList.AddFirst(l, v)
    local node = new_node(l, v)
    if l.head == nil then
        insert_empty(l, node)
    else
        insert_before(l, l.head, node)
        l.head = node
    end
    return node
end
function LinkedList.AddBefore(l, node, v)
    local new = new_node(l, v)
    insert_before(l, node, new)
    if node == l.head then l.head = new end
    return new
end
function LinkedList.AddAfter(l, node, v)
    local new = new_node(l, v)
    insert_before(l, node.next, new)
    return new
end
function LinkedList.Add(l, v) LinkedList.AddLast(l, v) end
function LinkedList.RemoveNode(l, node)
    if node.next == node then
        l.head = nil
    else
        node.next.prev = node.prev
        node.prev.next = node.next
        if l.head == node then l.head = node.next end
    end
    node.list, node.next, node.prev = nil, nil, nil
    l.count = l.count - 1
    l.ver = l.ver + 1
end
function LinkedList.Find(l, v)
    local node = l.head
    if node == nil then return nil end
    repeat
        if equals(node.value, v) then return node end
        node = node.next
    until node == l.head
    return nil
end
function LinkedList.FindLast(l, v)
    if l.head == nil then return nil end
    local node = l.head.prev
    repeat
        if equals(node.value, v) then return node end
        node = node.prev
    until node == l.head.prev
    return nil
end
function LinkedList.Remove(l, v)
    if type(v) == "table" and getmetatable(v) == LinkedListNode and v.list == l then
        LinkedList.RemoveNode(l, v)
        return true
    end
    local node = LinkedList.Find(l, v)
    if node == nil then return false end
    LinkedList.RemoveNode(l, node)
    return true
end
local function ll_empty() fail(CS.InvalidOperationException, "The LinkedList is empty.") end
function LinkedList.RemoveFirst(l)
    if l.head == nil then ll_empty() end
    LinkedList.RemoveNode(l, l.head)
end
function LinkedList.RemoveLast(l)
    if l.head == nil then ll_empty() end
    LinkedList.RemoveNode(l, l.head.prev)
end
function LinkedList.Contains(l, v) return LinkedList.Find(l, v) ~= nil end
function LinkedList.Clear(l)
    l.head = nil
    l.count = 0
    l.ver = l.ver + 1
end
local function ll_iter(l)
    local node, ver, started = l.head, l.ver, false
    return function()
        if l.ver ~= ver then modified() end
        if node == nil then return nil end
        if started then
            node = node.next
            if node == l.head then
                node = nil
                return nil
            end
        end
        started = true
        return true, node.value
    end
end
function LinkedList.__iter(l) return ll_iter(l) end
function LinkedList.GetEnumerator(l) return enum_of(ll_iter(l)) end
function LinkedList.CopyTo(l, arr, idx)
    for _, v in ll_iter(l) do
        arr[idx] = v
        idx = idx + 1
    end
end
CS.setup(LinkedList, CS.Object, { CS.ICollection_1, CS.IReadOnlyCollection_1 }, { kind = "class", full = "System.Collections.Generic.LinkedList`1" })
LinkedList.__usesClr = true

local PQ = CS.class("System.Collections.Generic.PriorityQueue`2")
CS.PriorityQueue = PQ
PQ.__usesClr = true
function PQ.init(self)
    self.n = 0
    self.els, self.prs = {}, {}
    self.cmp = compare
    self.ver = 0
    return self
end
function PQ.initComparer(self, c)
    PQ.init(self)
    self.cmp = comparer_fn(c)
    return self
end
local function pq_up(q, e, p, i)
    local els, prs, cmp = q.els, q.prs, q.cmp
    while i > 0 do
        local parent = floor((i - 1) / 4)
        if cmp(p, prs[parent]) < 0 then
            els[i], prs[i] = els[parent], prs[parent]
            i = parent
        else
            break
        end
    end
    els[i], prs[i] = e, p
end
local function pq_down(q, e, p, i)
    local els, prs, cmp, size = q.els, q.prs, q.cmp, q.n
    while true do
        local c = i * 4 + 1
        if c >= size then break end
        local minc = c
        local upper = c + 4
        if upper > size then upper = size end
        c = c + 1
        while c < upper do
            if cmp(prs[c], prs[minc]) < 0 then minc = c end
            c = c + 1
        end
        if cmp(p, prs[minc]) <= 0 then break end
        els[i], prs[i] = els[minc], prs[minc]
        i = minc
    end
    els[i], prs[i] = e, p
end
function PQ.Enqueue(q, e, p)
    local n = q.n
    q.n = n + 1
    q.ver = q.ver + 1
    pq_up(q, e, p, n)
end
local function pq_remove_root(q)
    local last = q.n - 1
    q.n = last
    q.ver = q.ver + 1
    if last > 0 then
        local e, p = q.els[last], q.prs[last]
        q.els[last], q.prs[last] = nil, nil
        pq_down(q, e, p, 0)
    else
        q.els[0], q.prs[0] = nil, nil
    end
end
local function pq_empty() fail(CS.InvalidOperationException, "Queue empty.") end
function PQ.Dequeue(q)
    if q.n == 0 then pq_empty() end
    local e = q.els[0]
    pq_remove_root(q)
    return e
end
function PQ.Peek(q)
    if q.n == 0 then pq_empty() end
    return q.els[0]
end
function PQ.TryDequeue(q, oe, op)
    if q.n == 0 then
        oe.v, op.v = oe.d, op.d
        return false
    end
    oe.v, op.v = q.els[0], q.prs[0]
    pq_remove_root(q)
    return true
end
function PQ.TryPeek(q, oe, op)
    if q.n == 0 then
        oe.v, op.v = oe.d, op.d
        return false
    end
    oe.v, op.v = q.els[0], q.prs[0]
    return true
end
function PQ.EnqueueDequeue(q, e, p)
    if q.n ~= 0 and q.cmp(p, q.prs[0]) > 0 then
        local root = q.els[0]
        pq_down(q, e, p, 0)
        q.ver = q.ver + 1
        return root
    end
    return e
end
function PQ.EnqueueRange(q, items)
    if q.n == 0 then
        for _, t in CS.iter(items) do
            q.els[q.n], q.prs[q.n] = t[1], t[2]
            q.n = q.n + 1
        end
        q.ver = q.ver + 1
        if q.n > 1 then
            for i = floor((q.n - 2) / 4), 0, -1 do pq_down(q, q.els[i], q.prs[i], i) end
        end
    else
        for _, t in CS.iter(items) do PQ.Enqueue(q, t[1], t[2]) end
    end
end
function PQ.Clear(q)
    q.els, q.prs = {}, {}
    q.n = 0
    q.ver = q.ver + 1
end
function PQ.get_Count(q) return q.n end
local PQItems = CS.class("System.Collections.Generic.PriorityQueue`2+UnorderedItemsCollection")
CS.PQItems = PQItems
function PQItems.__iter(it)
    local q = it.q
    local i = -1
    return function()
        i = i + 1
        if i >= q.n then return nil end
        return true, CS.tuple(q.els[i], q.prs[i])
    end
end
function PQItems.GetEnumerator(it) return enum_of(PQItems.__iter(it)) end
function PQItems.get_Count(it) return it.q.n end
CS.setup(PQItems, CS.Object, { CS.IReadOnlyCollection_1 }, { kind = "class", full = "System.Collections.Generic.PriorityQueue`2+UnorderedItemsCollection" })
function PQ.get_UnorderedItems(q) return setmetatable({ q = q }, PQItems) end
CS.setup(PQ, CS.Object, {}, { kind = "class", full = "System.Collections.Generic.PriorityQueue`2" })
PQ.__usesClr = true

local Array = {}
CS.Array = Array

local function arr_check(a)
    if a == nil then
        local e = CS.newEx(CS.ArgumentNullException)
        e._param = "array"
        CS.throwAt(e, 4)
    end
end

function Array.longLength(a) return a.n end
function Array.rank(a) return a.dims and #a.dims or 1 end
function Array.GetLength(a, d)
    if a.dims then
        local n = a.dims[d + 1]
        if n == nil then fail(CS.IndexOutOfRangeException) end
        return n
    end
    if d ~= 0 then fail(CS.IndexOutOfRangeException) end
    return a.n
end
function Array.Clone(a)
    local t = { n = a.n, dims = a.dims }
    for i = 0, a.n - 1 do t[i] = CS.copy(a[i]) end
    return setmetatable(t, getmetatable(a))
end
function Array.CopyTo(a, dest, idx)
    if a.n > dest.n - idx then fail(CS.ArgumentException, "Destination array was not long enough. Check the destination index, length, and the array's lower bounds.") end
    for i = 0, a.n - 1 do dest[idx + i] = a[i] end
end
function Array.Sort(a)
    arr_check(a)
    if a.n > 1 then sort_wrapped(a, 0, a.n - 1, compare) end
end
function Array.SortCmp(a, cmp)
    arr_check(a)
    if a.n > 1 then sort_wrapped(a, 0, a.n - 1, cmp) end
end
function Array.SortComparer(a, c)
    arr_check(a)
    if a.n > 1 then sort_wrapped(a, 0, a.n - 1, comparer_fn(c)) end
end
function Array.SortRange(a, idx, len)
    arr_check(a)
    if len > 1 then sort_wrapped(a, idx, idx + len - 1, compare) end
end
function Array.SortKeys(keys, items)
    local n = keys.n
    local pairs_ = {}
    for i = 0, n - 1 do pairs_[i] = { keys[i], items[i] } end
    if n > 1 then sort_wrapped(pairs_, 0, n - 1, function(x, y) return compare(x[1], y[1]) end) end
    for i = 0, n - 1 do
        keys[i] = pairs_[i][1]
        items[i] = pairs_[i][2]
    end
end
function Array.Reverse(a)
    arr_check(a)
    local i, j = 0, a.n - 1
    while i < j do
        a[i], a[j] = a[j], a[i]
        i, j = i + 1, j - 1
    end
end
function Array.ReverseRange(a, idx, len)
    local i, j = idx, idx + len - 1
    while i < j do
        a[i], a[j] = a[j], a[i]
        i, j = i + 1, j - 1
    end
end
function Array.IndexOf(a, v)
    arr_check(a)
    for i = 0, a.n - 1 do
        if equals(a[i], v) then return i end
    end
    return -1
end
function Array.LastIndexOf(a, v)
    for i = a.n - 1, 0, -1 do
        if equals(a[i], v) then return i end
    end
    return -1
end
function Array.Fill(a, v)
    for i = 0, a.n - 1 do a[i] = CS.copy(v) end
end
function Array.Resize(box, size)
    local old = box.v
    local t = { n = size }
    if old then
        for i = 0, math.min(size, old.n) - 1 do t[i] = old[i] end
        local fill = old.n > 0 and type(old[0]) == "number" and 0 or (old.n > 0 and type(old[0]) == "boolean" and false or nil)
        if fill ~= nil then for i = old.n, size - 1 do t[i] = fill end end
        box.v = setmetatable(t, getmetatable(old))
    else
        box.v = setmetatable(t, CS.arrayMt("System.Object[]"))
    end
end
function Array.Copy(src, si, dst, di, len)
    if src == nil or dst == nil then fail(CS.ArgumentNullException, nil) end
    if si < 0 or di < 0 or len < 0 then fail(CS.ArgumentOutOfRangeException, nil) end
    if si + len > src.n or di + len > dst.n then
        fail(CS.ArgumentException, "Source array was not long enough. Check the source index, length, and the array's lower bounds.")
    end
    if rawequal(src, dst) and si < di then
        for i = len - 1, 0, -1 do dst[di + i] = src[si + i] end
    else
        for i = 0, len - 1 do dst[di + i] = src[si + i] end
    end
end
function Array.Clear(a, idx, len)
    local d = a.n > 0 and a[0]
    local z = type(d) == "number" and 0 or (type(d) == "boolean" and false or nil)
    for i = idx, idx + len - 1 do a[i] = z end
end
function Array.ClearAll(a) Array.Clear(a, 0, a.n) end
function Array.Exists(a, pred) return Array.FindIndex(a, pred) >= 0 end
function Array.Find(a, pred)
    for i = 0, a.n - 1 do
        if pred(a[i]) then return a[i] end
    end
    return nil
end
function Array.FindIndex(a, pred)
    for i = 0, a.n - 1 do
        if pred(a[i]) then return i end
    end
    return -1
end
function Array.FindLast(a, pred)
    for i = a.n - 1, 0, -1 do
        if pred(a[i]) then return a[i] end
    end
    return nil
end
function Array.FindAll(a, pred)
    local t = { n = 0 }
    for i = 0, a.n - 1 do
        if pred(a[i]) then
            t[t.n] = a[i]
            t.n = t.n + 1
        end
    end
    return setmetatable(t, getmetatable(a))
end
function Array.TrueForAll(a, pred)
    for i = 0, a.n - 1 do
        if not pred(a[i]) then return false end
    end
    return true
end
function Array.ConvertAll(a, f)
    local t = { n = a.n }
    for i = 0, a.n - 1 do t[i] = f(a[i]) end
    return setmetatable(t, CS.arrayMt("System.Object[]"))
end
function Array.ForEach(a, f)
    for i = 0, a.n - 1 do f(a[i]) end
end
function Array.BinarySearch(a, v) return binary_search(a, 0, a.n - 1, v, compare) end
function Array.Empty()
    return setmetatable({ n = 0 }, CS.arrayMt("System.Object[]"))
end
function Array.AsReadOnly(a)
    local l = List.init(CS.alloc(List))
    for i = 0, a.n - 1 do List.Add(l, a[i]) end
    return List.AsReadOnly(l)
end
function Array.range(a, r)
    local s, e = r:bounds(a.n)
    local t = { n = e - s }
    for i = s, e - 1 do t[i - s] = a[i] end
    return setmetatable(t, getmetatable(a))
end

local ArrayMethods = {}
CS.ArrayMethods = ArrayMethods
function ArrayMethods.Contains(a, v) return Array.IndexOf(a, v) >= 0 end
function ArrayMethods.IndexOf(a, v) return Array.IndexOf(a, v) end
function ArrayMethods.get_Count(a) return a.n end
function ArrayMethods.get_Item(a, i) return CS.aget(a, i) end
function ArrayMethods.set_Item(a, i, v) return CS.aset(a, i, v) end
function ArrayMethods.CopyTo(a, dest, idx) return Array.CopyTo(a, dest, idx) end
function ArrayMethods.Clone(a) return Array.Clone(a) end
function ArrayMethods.GetEnumerator(a)
    local i = -1
    return enum_of(function()
        i = i + 1
        if i >= a.n then return nil end
        return true, a[i]
    end)
end
function ArrayMethods.ToString(a) return getmetatable(a).__arr end
function ArrayMethods.Equals(a, b) return rawequal(a, b) end
function ArrayMethods.GetHashCode(a) return CS.identityHash(a) end
function ArrayMethods.GetType(a) return CS.GetType(a) end
function ArrayMethods.Add() fail(CS.NotSupportedException, "Collection was of a fixed size.") end
function ArrayMethods.Remove() fail(CS.NotSupportedException, "Collection was of a fixed size.") end
function ArrayMethods.Clear() fail(CS.NotSupportedException, "Collection was of a fixed size.") end
function ArrayMethods.Insert() fail(CS.NotSupportedException, "Collection was of a fixed size.") end
function ArrayMethods.RemoveAt() fail(CS.NotSupportedException, "Collection was of a fixed size.") end

return CS
