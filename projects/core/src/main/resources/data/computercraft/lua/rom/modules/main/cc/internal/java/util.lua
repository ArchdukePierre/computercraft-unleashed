-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- java.util collections for the Java runtime. HashMap and HashSet use the
JDK's own hashing, bucket layout and resizing, so they iterate in the same order
as on a real JVM.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local J = require "cc.internal.java.rt"
local msort = require "cc.internal.managed.sort"

local type, setmetatable, getmetatable, rawget, rawequal, floor = type, setmetatable, getmetatable, rawget, rawequal, math.floor
local concat = table.concat
local band, bxor, rshift = bit32.band, bit32.bxor, bit32.rshift
local newEx, tostr = J.newEx, J.tostr

local function throw(c, msg) error(newEx(c, msg), 0) end
local function uoe() throw(J.UnsupportedOperationException, nil) end
local function nsee(msg) throw(J.NoSuchElementException, msg) end
local function cme() throw(J.ConcurrentModificationException, nil) end
local function npe() error(J.npe(), 0) end

local function objeq(a, b)
    if a == b then return true end
    if type(a) == "table" and b ~= nil then return J.equals(a, b) end
    return false
end
J.objeq = objeq

local function class(name, super, ifaces, simple)
    local c = J.class(name)
    c.__pending = { super = super, ifaces = ifaces or {}, simple = simple or name:match("([^.$]+)$") }
    return c
end

local function finish(c)
    local p = c.__pending
    c.__pending = nil
    J.setup(c, p.super, p.ifaces, { kind = "class", name = p.simple })
    return c
end

local Coll = class("java.util.AbstractCollection", J.Object, { J.Collection }, "AbstractCollection")
J.AbstractCollection = Coll

function Coll.isEmpty(self) return self:size() == 0 end
function Coll.contains(self, o)
    for _, v in J.iter(self) do
        if objeq(o, v) then return true end
    end
    return false
end
function Coll.containsAll(self, c)
    for _, v in J.iter(c) do
        if not self:contains(v) then return false end
    end
    return true
end
function Coll.addAll(self, c)
    local changed = false
    local items = {}
    for _, v in J.iter(c) do items[#items + 1] = v end
    for i = 1, #items do
        if self:add(items[i]) then changed = true end
    end
    return changed
end
function Coll.removeAll(self, c)
    if c == nil then npe() end
    return J.removeIf(self, function(v) return c:contains(v) end)
end
function Coll.retainAll(self, c)
    if c == nil then npe() end
    return J.removeIf(self, function(v) return not c:contains(v) end)
end
function Coll.clear(self)
    local it = self:iterator()
    while it:hasNext() do
        it:next()
        it:remove()
    end
end
function Coll.toArray(self)
    local t, n = {}, 0
    for _, v in J.iter(self) do
        t[n] = v
        n = n + 1
    end
    return J.arr("[Ljava.lang.Object;", t, n)
end
function Coll.toArrayT(self, a)
    local t, n = {}, 0
    for _, v in J.iter(self) do
        t[n] = v
        n = n + 1
    end
    local tag = getmetatable(a) and getmetatable(a).__tag or "[Ljava.lang.Object;"
    if a.n >= n then
        for i = 0, n - 1 do a[i] = t[i] end
        if a.n > n then a[n] = nil end
        return a
    end
    return J.arr(tag, t, n)
end
function Coll.toArrayF(self, gen)
    return self:toArrayT(gen(0))
end
function Coll.toString(self)
    local parts = {}
    for _, v in J.iter(self) do
        parts[#parts + 1] = rawequal(v, self) and "(this Collection)" or tostr(v)
    end
    return "[" .. concat(parts, ", ") .. "]"
end
function Coll.stream(self) return J.stream(self) end
function Coll.forEach(self, f) J.forEach(self, f) end
function Coll.__iter(self)
    local it = self:iterator()
    return function()
        if it:hasNext() then return true, it:next() end
        return nil
    end
end
function Coll.iterator(self)
    local fast = getmetatable(self).__iter
    if fast == Coll.__iter then throw(J.UnsupportedOperationException, "iterator") end
    local list, n = {}, 0
    for _, v in fast(self) do
        n = n + 1
        list[n] = v
    end
    local i = 0
    return J.SimpleIterator.new(function() return i < n end, function()
        i = i + 1
        return list[i]
    end)
end
finish(Coll)

local SimpleIterator = class("java.util.Iterator$Simple", J.Object, { J.Iterator }, "Iterator")
J.SimpleIterator = SimpleIterator
function SimpleIterator.new(has, nxt, rem)
    return setmetatable({ has = has, nxt = nxt, rem = rem }, SimpleIterator)
end
function SimpleIterator.hasNext(self) return self.has() end
function SimpleIterator.next(self)
    if not self.has() then nsee(nil) end
    return self.nxt()
end
function SimpleIterator.remove(self)
    if not self.rem then uoe() end
    self.rem()
end
finish(SimpleIterator)

function J.iterRemove(it)
    local f = it.remove
    if f then return f(it) end
    uoe()
end
function J.iterForEachRemaining(it, f)
    while it:hasNext() do f(it:next()) end
end
function J.spliter() return nil end

function J.forEach(c, f)
    if c == nil then npe() end
    for _, v in J.iter(c) do f(v) end
end

function J.removeIf(c, pred)
    local fast = c.__removeIf
    if fast then return fast(c, pred) end
    local removed = false
    local it = c:iterator()
    while it:hasNext() do
        if pred(it:next()) then
            it:remove()
            removed = true
        end
    end
    return removed
end

local function ioobe(i, n) throw(J.IndexOutOfBoundsException, "Index " .. i .. " out of bounds for length " .. n) end
local function ioobe_add(i, n) throw(J.IndexOutOfBoundsException, "Index: " .. i .. ", Size: " .. n) end

local AbstractList = class("java.util.AbstractList", Coll, { J.List }, "AbstractList")
J.AbstractList = AbstractList

function AbstractList.add(self, v)
    self:addAt(self:size(), v)
    return true
end
function AbstractList.addAt() uoe() end
function AbstractList.set() uoe() end
function AbstractList.removeAt() uoe() end
function AbstractList.indexOf(self, o)
    for i = 0, self:size() - 1 do
        if objeq(o, self:get(i)) then return i end
    end
    return -1
end
function AbstractList.lastIndexOf(self, o)
    for i = self:size() - 1, 0, -1 do
        if objeq(o, self:get(i)) then return i end
    end
    return -1
end
function AbstractList.contains(self, o) return self:indexOf(o) >= 0 end
function AbstractList.remove(self, o)
    local i = self:indexOf(o)
    if i < 0 then return false end
    self:removeAt(i)
    return true
end
function AbstractList.clear(self)
    for i = self:size() - 1, 0, -1 do self:removeAt(i) end
end
function AbstractList.addAllAt(self, index, c)
    local items = {}
    for _, v in J.iter(c) do items[#items + 1] = v end
    for k = 1, #items do self:addAt(index + k - 1, items[k]) end
    return #items > 0
end
function AbstractList.iterator(self) return self:listIteratorAt(0) end
function AbstractList.listIterator(self) return self:listIteratorAt(0) end
function AbstractList.listIteratorAt(self, start)
    local n = self:size()
    if start < 0 or start > n then ioobe_add(start, n) end
    return J.ListIter.new(self, start)
end
function AbstractList.__iter(self)
    local i, list = 0, self
    local mc = rawget(self, "$m")
    return function()
        if i >= list:size() then return nil end
        if rawget(list, "$m") ~= mc then cme() end
        local v = list:get(i)
        i = i + 1
        return true, v
    end
end
function AbstractList.subList(self, a, b)
    local n = self:size()
    if a < 0 then throw(J.IndexOutOfBoundsException, "fromIndex = " .. a) end
    if b > n then throw(J.IndexOutOfBoundsException, "toIndex = " .. b) end
    if a > b then throw(J.IllegalArgumentException, "fromIndex(" .. a .. ") > toIndex(" .. b .. ")") end
    return J.SubList.new(self, a, b)
end
function AbstractList.equals(self, o)
    if rawequal(self, o) then return true end
    if not J.isa(o, J.List) then return false end
    local n = self:size()
    if o:size() ~= n then return false end
    local i = 0
    for _, v in J.iter(o) do
        if not objeq(self:get(i), v) then return false end
        i = i + 1
    end
    return true
end
function AbstractList.hashCode(self)
    local h = 1
    for _, v in J.iter(self) do
        h = J.w((31 * h) % 4294967296 + (v == nil and 0 or J.hashCode(v)))
    end
    return h
end
function AbstractList.sortList(self, cmp)
    local n = self:size()
    local t = {}
    for i = 0, n - 1 do t[i + 1] = self:get(i) end
    msort.sort(t, 1, n, J.comparatorFn(cmp))
    for i = 0, n - 1 do self:set(i, t[i + 1]) end
end
finish(AbstractList)

local ListIter = class("java.util.ListIterator$Impl", J.Object, { J.ListIterator }, "ListItr")
J.ListIter = ListIter
function ListIter.new(list, start)
    return setmetatable({ list = list, cursor = start, last = -1, mc = rawget(list, "$m") }, ListIter)
end
local function check_mod(it)
    if rawget(it.list, "$m") ~= it.mc then cme() end
end
function ListIter.hasNext(it) return it.cursor ~= it.list:size() end
function ListIter.next(it)
    check_mod(it)
    local i = it.cursor
    if i >= it.list:size() then nsee(nil) end
    it.cursor = i + 1
    it.last = i
    return it.list:get(i)
end
function ListIter.hasPrevious(it) return it.cursor ~= 0 end
function ListIter.previous(it)
    check_mod(it)
    local i = it.cursor - 1
    if i < 0 then nsee(nil) end
    it.cursor = i
    it.last = i
    return it.list:get(i)
end
function ListIter.nextIndex(it) return it.cursor end
function ListIter.previousIndex(it) return it.cursor - 1 end
function ListIter.remove(it)
    if it.last < 0 then throw(J.IllegalStateException, nil) end
    check_mod(it)
    it.list:removeAt(it.last)
    it.cursor = it.last
    it.last = -1
    it.mc = rawget(it.list, "$m")
end
function ListIter.set(it, v)
    if it.last < 0 then throw(J.IllegalStateException, nil) end
    check_mod(it)
    it.list:set(it.last, v)
end
function ListIter.add(it, v)
    check_mod(it)
    it.list:addAt(it.cursor, v)
    it.cursor = it.cursor + 1
    it.last = -1
    it.mc = rawget(it.list, "$m")
end
finish(ListIter)

local ArrayList = class("java.util.ArrayList", AbstractList, { J.List, J.RandomAccess, J.Cloneable, J.Serializable })
J.ArrayList = ArrayList

function ArrayList.init(self)
    self["$n"] = 0
    self["$m"] = 0
    return self
end
function ArrayList.initCap(self, cap)
    if cap < 0 then throw(J.IllegalArgumentException, "Illegal Capacity: " .. cap) end
    return ArrayList.init(self)
end
function ArrayList.initFrom(self, c)
    if c == nil then npe() end
    ArrayList.init(self)
    local n = 0
    for _, v in J.iter(c) do
        n = n + 1
        self[n] = v
    end
    self["$n"] = n
    return self
end
function ArrayList.create() return setmetatable({ ["$n"] = 0, ["$m"] = 0 }, ArrayList) end
function ArrayList.size(self) return self["$n"] end
function ArrayList.isEmpty(self) return self["$n"] == 0 end
function ArrayList.get(self, i)
    local n = self["$n"]
    if i < 0 or i >= n then ioobe(i, n) end
    return self[i + 1]
end
function ArrayList.set(self, i, v)
    local n = self["$n"]
    if i < 0 or i >= n then ioobe(i, n) end
    local old = self[i + 1]
    self[i + 1] = v
    return old
end
function ArrayList.add(self, v)
    local n = self["$n"] + 1
    self[n] = v
    self["$n"] = n
    self["$m"] = self["$m"] + 1
    return true
end
function ArrayList.addAt(self, i, v)
    local n = self["$n"]
    if i < 0 or i > n then ioobe_add(i, n) end
    for k = n, i + 1, -1 do self[k + 1] = self[k] end
    self[i + 1] = v
    self["$n"] = n + 1
    self["$m"] = self["$m"] + 1
end
function ArrayList.removeAt(self, i)
    local n = self["$n"]
    if i < 0 or i >= n then ioobe(i, n) end
    local old = self[i + 1]
    for k = i + 1, n - 1 do self[k] = self[k + 1] end
    self[n] = nil
    self["$n"] = n - 1
    self["$m"] = self["$m"] + 1
    return old
end
function ArrayList.remove(self, o)
    local n = self["$n"]
    for k = 1, n do
        if objeq(o, self[k]) then
            ArrayList.removeAt(self, k - 1)
            return true
        end
    end
    return false
end
function ArrayList.indexOf(self, o)
    for k = 1, self["$n"] do
        if objeq(o, self[k]) then return k - 1 end
    end
    return -1
end
function ArrayList.lastIndexOf(self, o)
    for k = self["$n"], 1, -1 do
        if objeq(o, self[k]) then return k - 1 end
    end
    return -1
end
function ArrayList.contains(self, o) return ArrayList.indexOf(self, o) >= 0 end
function ArrayList.clear(self)
    for k = 1, self["$n"] do self[k] = nil end
    self["$n"] = 0
    self["$m"] = self["$m"] + 1
end
function ArrayList.addAll(self, c)
    local items, m = {}, 0
    for _, v in J.iter(c) do
        m = m + 1
        items[m] = v
    end
    local n = self["$n"]
    for k = 1, m do self[n + k] = items[k] end
    self["$n"] = n + m
    self["$m"] = self["$m"] + 1
    return m > 0
end
function ArrayList.__iter(self)
    local cursor, mc = 0, self["$m"]
    return function()
        if cursor == self["$n"] then return nil end
        if self["$m"] ~= mc then cme() end
        cursor = cursor + 1
        return true, self[cursor]
    end
end
function ArrayList.__removeIf(self, pred)
    local n, j = self["$n"], 0
    local removed = false
    for k = 1, n do
        local v = self[k]
        if pred(v) then
            removed = true
        else
            j = j + 1
            self[j] = v
        end
    end
    for k = j + 1, n do self[k] = nil end
    self["$n"] = j
    if removed then self["$m"] = self["$m"] + 1 end
    return removed
end
function ArrayList.sortList(self, cmp)
    msort.sort(self, 1, self["$n"], J.comparatorFn(cmp))
    self["$m"] = self["$m"] + 1
end
function ArrayList.toArray(self)
    local t, n = {}, self["$n"]
    for k = 1, n do t[k - 1] = self[k] end
    return J.arr("[Ljava.lang.Object;", t, n)
end
function ArrayList.toString(self)
    local n = self["$n"]
    local parts = {}
    for k = 1, n do
        local v = self[k]
        parts[k] = rawequal(v, self) and "(this Collection)" or tostr(v)
    end
    return "[" .. concat(parts, ", ") .. "]"
end
function ArrayList.forEach(self, f)
    local mc = self["$m"]
    for k = 1, self["$n"] do
        f(self[k])
        if self["$m"] ~= mc then cme() end
    end
end
function ArrayList.clone(self)
    local copy = ArrayList.init(setmetatable({}, getmetatable(self)))
    for k = 1, self["$n"] do copy[k] = self[k] end
    copy["$n"] = self["$n"]
    return copy
end
function ArrayList.ensureCapacity() end
function ArrayList.trimToSize() end
finish(ArrayList)

local Vector = class("java.util.Vector", ArrayList, { J.List, J.RandomAccess })
J.Vector = Vector
function Vector.elementAt(self, i) return self:get(i) end
function Vector.addElement(self, v) self:add(v) end
function Vector.firstElement(self)
    if self["$n"] == 0 then nsee(nil) end
    return self[1]
end
function Vector.lastElement(self)
    if self["$n"] == 0 then nsee(nil) end
    return self[self["$n"]]
end
function Vector.removeElementAt(self, i) self:removeAt(i) end
function Vector.insertElementAt(self, v, i) self:addAt(i, v) end
function Vector.removeAllElements(self) self:clear() end
finish(Vector)

local Stack = class("java.util.Stack", Vector, {})
J.Stack = Stack
local function empty_stack() throw(J.EmptyStackException, nil) end
function Stack.push(self, v)
    self:add(v)
    return v
end
function Stack.pop(self)
    local n = self["$n"]
    if n == 0 then empty_stack() end
    return self:removeAt(n - 1)
end
function Stack.peek(self)
    local n = self["$n"]
    if n == 0 then empty_stack() end
    return self[n]
end
function Stack.empty(self) return self["$n"] == 0 end
function Stack.search(self, o)
    local n = self["$n"]
    for k = n, 1, -1 do
        if objeq(o, self[k]) then return n - k + 1 end
    end
    return -1
end
finish(Stack)

J.CopyOnWriteArrayList = finish(class("java.util.concurrent.CopyOnWriteArrayList", ArrayList, { J.List, J.RandomAccess }))

local DequeBase = class("java.util.AbstractSequentialList", AbstractList, { J.List })

function DequeBase.init(self)
    self["$h"] = 1
    self["$n"] = 0
    self["$m"] = 0
    return self
end
function DequeBase.initCap(self) return DequeBase.init(self) end
function DequeBase.initFrom(self, c)
    if c == nil then npe() end
    DequeBase.init(self)
    for _, v in J.iter(c) do self:addLast(v) end
    self["$m"] = 0
    return self
end
function DequeBase.size(self) return self["$n"] end
function DequeBase.isEmpty(self) return self["$n"] == 0 end
function DequeBase.get(self, i)
    local n = self["$n"]
    if i < 0 or i >= n then ioobe_add(i, n) end
    return self[self["$h"] + i]
end
function DequeBase.set(self, i, v)
    local n = self["$n"]
    if i < 0 or i >= n then ioobe_add(i, n) end
    local k = self["$h"] + i
    local old = self[k]
    self[k] = v
    return old
end
function DequeBase.addLast(self, v)
    local n = self["$n"]
    self[self["$h"] + n] = v
    self["$n"] = n + 1
    self["$m"] = self["$m"] + 1
end
function DequeBase.addFirst(self, v)
    local h = self["$h"] - 1
    self[h] = v
    self["$h"] = h
    self["$n"] = self["$n"] + 1
    self["$m"] = self["$m"] + 1
end
function DequeBase.add(self, v)
    self:addLast(v)
    return true
end
function DequeBase.addAt(self, i, v)
    local n = self["$n"]
    if i < 0 or i > n then ioobe_add(i, n) end
    local h = self["$h"]
    for k = h + n - 1, h + i, -1 do self[k + 1] = self[k] end
    self[h + i] = v
    self["$n"] = n + 1
    self["$m"] = self["$m"] + 1
end
function DequeBase.removeAt(self, i)
    local n = self["$n"]
    if i < 0 or i >= n then ioobe_add(i, n) end
    local h = self["$h"]
    local old = self[h + i]
    if i == 0 then
        self[h] = nil
        self["$h"] = h + 1
    else
        for k = h + i, h + n - 2 do self[k] = self[k + 1] end
        self[h + n - 1] = nil
    end
    self["$n"] = n - 1
    self["$m"] = self["$m"] + 1
    return old
end
function DequeBase.clear(self)
    local h = self["$h"]
    for k = h, h + self["$n"] - 1 do self[k] = nil end
    self["$h"] = 1
    self["$n"] = 0
    self["$m"] = self["$m"] + 1
end
function DequeBase.__iter(self)
    local cursor, mc = 0, self["$m"]
    return function()
        if cursor == self["$n"] then return nil end
        if self["$m"] ~= mc then cme() end
        cursor = cursor + 1
        return true, self[self["$h"] + cursor - 1]
    end
end
function DequeBase.peekFirst(self)
    if self["$n"] == 0 then return nil end
    return self[self["$h"]]
end
function DequeBase.peekLast(self)
    local n = self["$n"]
    if n == 0 then return nil end
    return self[self["$h"] + n - 1]
end
function DequeBase.pollFirst(self)
    if self["$n"] == 0 then return nil end
    return self:removeAt(0)
end
function DequeBase.pollLast(self)
    local n = self["$n"]
    if n == 0 then return nil end
    return self:removeAt(n - 1)
end
function DequeBase.getFirst(self)
    if self["$n"] == 0 then nsee(nil) end
    return self[self["$h"]]
end
function DequeBase.getLast(self)
    local n = self["$n"]
    if n == 0 then nsee(nil) end
    return self[self["$h"] + n - 1]
end
function DequeBase.removeFirst(self)
    if self["$n"] == 0 then nsee(nil) end
    return self:removeAt(0)
end
function DequeBase.removeLast(self)
    local n = self["$n"]
    if n == 0 then nsee(nil) end
    return self:removeAt(n - 1)
end
function DequeBase.offerFirst(self, v)
    self:addFirst(v)
    return true
end
function DequeBase.offerLast(self, v)
    self:addLast(v)
    return true
end
function DequeBase.offer(self, v) return self:offerLast(v) end
function DequeBase.poll(self) return self:pollFirst() end
function DequeBase.peek(self) return self:peekFirst() end
function DequeBase.element(self) return self:getFirst() end
function DequeBase.removeHead(self) return self:removeFirst() end
function DequeBase.push(self, v) self:addFirst(v) end
function DequeBase.pop(self) return self:removeFirst() end
function DequeBase.descendingIterator(self)
    local i = self["$n"]
    return SimpleIterator.new(function() return i > 0 end, function()
        i = i - 1
        return self[self["$h"] + i]
    end)
end
function DequeBase.removeFirstOccurrence(self, o) return self:remove(o) end
function DequeBase.removeLastOccurrence(self, o)
    local i = self:lastIndexOf(o)
    if i < 0 then return false end
    self:removeAt(i)
    return true
end
function DequeBase.clone(self)
    local copy = DequeBase.init(setmetatable({}, getmetatable(self)))
    for _, v in J.iter(self) do copy:addLast(v) end
    return copy
end
function DequeBase.reversed(self)
    local copy = DequeBase.init(setmetatable({}, getmetatable(self)))
    for _, v in J.iter(self) do copy:addFirst(v) end
    return copy
end
finish(DequeBase)

local LinkedList = class("java.util.LinkedList", DequeBase, { J.List, J.Deque, J.Cloneable, J.Serializable })
J.LinkedList = LinkedList
finish(LinkedList)

local ArrayDeque = class("java.util.ArrayDeque", DequeBase, { J.Deque, J.Cloneable, J.Serializable })
J.ArrayDeque = ArrayDeque
local function no_null(v)
    if v == nil then npe() end
end
function ArrayDeque.addLast(self, v)
    no_null(v)
    DequeBase.addLast(self, v)
end
function ArrayDeque.addFirst(self, v)
    no_null(v)
    DequeBase.addFirst(self, v)
end
function ArrayDeque.get() uoe() end
finish(ArrayDeque)

for _, name in ipairs({ "LinkedBlockingQueue", "ArrayBlockingQueue", "ConcurrentLinkedQueue" }) do
    local c = class("java.util.concurrent." .. name, DequeBase, { J.BlockingQueue })
    c.put = function(self, v) self:addLast(v) end
    c.take = function(self)
        while self["$n"] == 0 do J.Thread.yield() end
        return self:removeFirst()
    end
    J[name] = finish(c)
end
J.AbstractQueue = DequeBase

local SubList = class("java.util.SubList", AbstractList, { J.List })
J.SubList = SubList
function SubList.new(parent, a, b)
    return setmetatable({ parent = parent, off = a, len = b - a, ["$m"] = rawget(parent, "$m") }, SubList)
end
function SubList.size(self) return self.len end
function SubList.get(self, i)
    if i < 0 or i >= self.len then ioobe(i, self.len) end
    return self.parent:get(self.off + i)
end
function SubList.set(self, i, v)
    if i < 0 or i >= self.len then ioobe(i, self.len) end
    return self.parent:set(self.off + i, v)
end
function SubList.addAt(self, i, v)
    if i < 0 or i > self.len then ioobe_add(i, self.len) end
    self.parent:addAt(self.off + i, v)
    self.len = self.len + 1
    self["$m"] = rawget(self.parent, "$m")
end
function SubList.removeAt(self, i)
    if i < 0 or i >= self.len then ioobe(i, self.len) end
    local v = self.parent:removeAt(self.off + i)
    self.len = self.len - 1
    self["$m"] = rawget(self.parent, "$m")
    return v
end
finish(SubList)

local ImmutableList = class("java.util.ImmutableCollections$ListN", ArrayList, { J.List, J.RandomAccess })
J.ImmutableList = ImmutableList
for _, m in ipairs({ "add", "addAt", "set", "removeAt", "remove", "clear", "addAll", "addAllAt", "removeAll",
    "retainAll", "sortList", "__removeIf", "addFirst", "addLast", "removeFirst", "removeLast", "replaceAll", }) do
    ImmutableList[m] = uoe
end
function ImmutableList.contains(self, o)
    if o == nil then npe() end
    return ArrayList.contains(self, o)
end
finish(ImmutableList)

local function immutable_list(t, n, check_null)
    local l = setmetatable({ ["$n"] = n, ["$m"] = 0 }, ImmutableList)
    for i = 0, n - 1 do
        local v = t[i]
        if v == nil and check_null then npe() end
        l[i + 1] = v
    end
    return l
end
J.immutableList = immutable_list

J.List = J.List
local ListStatics = {}
function ListStatics.of(t) return immutable_list(t, t.n, true) end
function ListStatics.copyOf(c)
    local t, n = {}, 0
    for _, v in J.iter(c) do
        t[n] = v
        n = n + 1
    end
    return immutable_list(t, n, true)
end
for k, v in pairs(ListStatics) do J.List[k] = v end

local ArrayAsList = class("java.util.Arrays$ArrayList", AbstractList, { J.List, J.RandomAccess })
function ArrayAsList.size(self) return self.a.n end
function ArrayAsList.get(self, i)
    local n = self.a.n
    if i < 0 or i >= n then throw(J.ArrayIndexOutOfBoundsException, "Index " .. i .. " out of bounds for length " .. n) end
    return self.a[i]
end
function ArrayAsList.set(self, i, v)
    local n = self.a.n
    if i < 0 or i >= n then throw(J.ArrayIndexOutOfBoundsException, "Index " .. i .. " out of bounds for length " .. n) end
    local old = self.a[i]
    self.a[i] = v
    return old
end
function ArrayAsList.sortList(self, cmp)
    local n = self.a.n
    local t = {}
    for i = 0, n - 1 do t[i + 1] = self.a[i] end
    msort.sort(t, 1, n, J.comparatorFn(cmp))
    for i = 0, n - 1 do self.a[i] = t[i + 1] end
end
finish(ArrayAsList)
J.ArrayAsList = ArrayAsList

local UnmodList = class("java.util.Collections$UnmodifiableRandomAccessList", AbstractList, { J.List, J.RandomAccess })
function UnmodList.size(self) return self.l:size() end
function UnmodList.get(self, i) return self.l:get(i) end
function UnmodList.__iter(self) return J.iter(self.l) end
function UnmodList.toString(self) return self.l:toString() end
function UnmodList.sortList() uoe() end
function UnmodList.__removeIf() uoe() end
finish(UnmodList)

local AbstractMap = class("java.util.AbstractMap", J.Object, { J.Map }, "AbstractMap")
J.AbstractMap = AbstractMap
finish(AbstractMap)

local Entry = class("java.util.HashMap$Node", J.Object, { J.Map_Entry }, "Node")
J.MapEntry = Entry
function Entry.getKey(e) return e[2] end
function Entry.getValue(e) return e[3] end
function Entry.setValue(e, v)
    if e.immutable then uoe() end
    local old = e[3]
    e[3] = v
    return old
end
function Entry.toString(e) return tostr(e[2]) .. "=" .. tostr(e[3]) end
function Entry.equals(e, o)
    if rawequal(e, o) then return true end
    if not J.isa(o, J.Map_Entry) then return false end
    return objeq(e[2], o:getKey()) and objeq(e[3], o:getValue())
end
function Entry.hashCode(e)
    local k, v = e[2], e[3]
    local kh = k == nil and 0 or J.hashCode(k)
    local vh = v == nil and 0 or J.hashCode(v)
    return J.signed(bxor(kh % 4294967296, vh % 4294967296))
end
finish(Entry)

local function entry(k, v, immutable)
    local e = setmetatable({ 0, k, v }, Entry)
    if immutable then e.immutable = true end
    return e
end
J.entry = entry

local function spread(key)
    if key == nil then return 0 end
    local h = J.hashCode(key) % 4294967296
    return bxor(h, rshift(h, 16))
end

local function table_size_for(cap)
    local n = 1
    while n < cap do n = n * 2 end
    if n > 1073741824 then n = 1073741824 end
    return n
end

local HashMap = class("java.util.HashMap", AbstractMap, { J.Map, J.Cloneable, J.Serializable })
J.HashMap = HashMap

function HashMap.init(self)
    self["$n"] = 0
    self["$m"] = 0
    self["$thr"] = 0
    self["$cap"] = 0
    self["$lf"] = 0.75
    return self
end
function HashMap.initCap(self, cap)
    if cap < 0 then throw(J.IllegalArgumentException, "Illegal initial capacity: " .. cap) end
    HashMap.init(self)
    self["$thr"] = table_size_for(cap)
    return self
end
function HashMap.initCapLoad(self, cap, lf)
    HashMap.initCap(self, cap)
    if lf <= 0 or lf ~= lf then throw(J.IllegalArgumentException, "Illegal load factor: " .. J.ftostr(lf)) end
    self["$lf"] = lf
    return self
end
function HashMap.newHashMap(n)
    return HashMap.initCap(setmetatable({}, HashMap), J.d2i(math.ceil(n / 0.75)))
end

local function resize(self)
    local oldTab = self["$t"]
    local oldCap = self["$cap"]
    local oldThr = self["$thr"]
    local lf = self["$lf"]
    local newCap, newThr = 0, 0
    if oldCap > 0 then
        newCap = oldCap * 2
        if oldCap >= 16 then newThr = oldThr * 2 end
    elseif oldThr > 0 then
        newCap = oldThr
    else
        newCap = 16
        newThr = 12
    end
    if newThr == 0 then newThr = floor(J.fround(newCap * lf)) end
    self["$thr"] = newThr
    self["$cap"] = newCap
    local newTab = {}
    self["$t"] = newTab
    if oldTab then
        for j = 0, oldCap - 1 do
            local e = oldTab[j]
            if e then
                if e[4] == nil then
                    newTab[band(e[1], newCap - 1)] = e
                else
                    local loH, loT, hiH, hiT
                    while e do
                        local nxt = e[4]
                        if band(e[1], oldCap) == 0 then
                            if loT then loT[4] = e else loH = e end
                            loT = e
                        else
                            if hiT then hiT[4] = e else hiH = e end
                            hiT = e
                        end
                        e = nxt
                    end
                    if loT then
                        loT[4] = nil
                        newTab[j] = loH
                    end
                    if hiT then
                        hiT[4] = nil
                        newTab[j + oldCap] = hiH
                    end
                end
            end
        end
    end
    return newTab
end

local function find_node(self, key)
    local tab = self["$t"]
    if not tab then return nil end
    local h = spread(key)
    local e = tab[band(h, self["$cap"] - 1)]
    while e do
        local k = e[2]
        if e[1] == h and (k == key or type(key) == "table" and key ~= nil and J.equals(key, k)) then return e end
        e = e[4]
    end
    return nil
end
HashMap.findNode = find_node

local function noop() end

local function put_val(self, key, value, only_absent)
    local tab = self["$t"]
    if not tab or self["$cap"] == 0 then tab = resize(self) end
    local h = spread(key)
    local cap = self["$cap"]
    local i = band(h, cap - 1)
    local p = tab[i]
    if p == nil then
        local node = setmetatable({ h, key, value }, Entry)
        tab[i] = node
        self:afterNew(node)
    else
        local count = 0
        while true do
            local k = p[2]
            if p[1] == h and (k == key or type(key) == "table" and J.equals(key, k)) then
                local old = p[3]
                if not only_absent or old == nil then p[3] = value end
                self:afterAccess(p)
                return old
            end
            local nxt = p[4]
            count = count + 1
            if nxt == nil then
                local node = setmetatable({ h, key, value }, Entry)
                p[4] = node
                self:afterNew(node)
                if count >= 8 and cap < 64 then
                    self["$m"] = self["$m"] + 1
                    self["$n"] = self["$n"] + 1
                    resize(self)
                    if self["$n"] > self["$thr"] then resize(self) end
                    self:afterInsert()
                    return nil
                end
                break
            end
            p = nxt
        end
    end
    self["$m"] = self["$m"] + 1
    local n = self["$n"] + 1
    self["$n"] = n
    if n > self["$thr"] then resize(self) end
    self:afterInsert()
    return nil
end

local function remove_node(self, key, match_value, value)
    local tab = self["$t"]
    if not tab then return nil end
    local h = spread(key)
    local i = band(h, self["$cap"] - 1)
    local e, prev = tab[i], nil
    while e do
        local k = e[2]
        if e[1] == h and (k == key or type(key) == "table" and J.equals(key, k)) then
            if match_value and not objeq(value, e[3]) then return nil end
            if prev then prev[4] = e[4] else tab[i] = e[4] end
            e[4] = nil
            self["$m"] = self["$m"] + 1
            self["$n"] = self["$n"] - 1
            self:afterRemove(e)
            return e
        end
        prev = e
        e = e[4]
    end
    return nil
end
HashMap.removeNode = remove_node

HashMap.afterNew = noop
HashMap.afterAccess = noop
HashMap.afterInsert = noop
HashMap.afterRemove = noop

function HashMap.size(self) return self["$n"] end
function HashMap.isEmpty(self) return self["$n"] == 0 end
function HashMap.get(self, key)
    local e = find_node(self, key)
    if e then
        self:afterAccess(e)
        return e[3]
    end
    return nil
end
function HashMap.containsKey(self, key) return find_node(self, key) ~= nil end
function HashMap.put(self, key, value) return put_val(self, key, value, false) end
function HashMap.putIfAbsent(self, key, value) return put_val(self, key, value, true) end
function HashMap.remove(self, key)
    local e = remove_node(self, key, false)
    return e and e[3]
end
function HashMap.remove2(self, key, value) return remove_node(self, key, true, value) ~= nil end
function HashMap.clear(self)
    if self["$n"] > 0 or self["$t"] then
        self["$m"] = self["$m"] + 1
        local tab = self["$t"]
        if tab then for k in pairs(tab) do tab[k] = nil end end
        self["$n"] = 0
        self:afterClear()
    end
end
HashMap.afterClear = noop

function HashMap.__nodes(self)
    local tab = self["$t"]
    local cap = self["$cap"]
    local i, e = -1, nil
    local mc = self["$m"]
    return function()
        if self["$m"] ~= mc then cme() end
        if e then e = e[4] end
        while not e do
            i = i + 1
            if not tab or i >= cap then return nil end
            e = tab[i]
        end
        return e
    end
end

function HashMap.__nodesRaw(self)
    local tab = self["$t"]
    local cap = self["$cap"]
    local i, e = -1, nil
    return function()
        if e then e = e[4] end
        while not e do
            i = i + 1
            if not tab or i >= cap then return nil end
            e = tab[i]
        end
        return e
    end
end

function HashMap.containsValue(self, v)
    for e in self:__nodes() do
        if objeq(v, e[3]) then return true end
    end
    return false
end
function HashMap.getOrDefault(self, key, def)
    local e = find_node(self, key)
    if e then return e[3] end
    return def
end
local function find_for_update(self, key)
    if self["$n"] > self["$thr"] or not self["$t"] or self["$cap"] == 0 then resize(self) end
    local tab, cap = self["$t"], self["$cap"]
    local h = spread(key)
    local i = band(h, cap - 1)
    local first = tab[i]
    local e, count = first, 0
    while e do
        local k = e[2]
        if e[1] == h and (k == key or type(key) == "table" and J.equals(key, k)) then return e, h, i, count end
        count = count + 1
        e = e[4]
    end
    return nil, h, i, count
end

local function head_insert(self, h, i, key, value, count, mc)
    local tab = self["$t"]
    local node = setmetatable({ h, key, value, tab[i] }, Entry)
    tab[i] = node
    self:afterNew(node)
    self["$m"] = mc + 1
    self["$n"] = self["$n"] + 1
    if count >= 7 and self["$cap"] < 64 then resize(self) end
    self:afterInsert()
end

function HashMap.computeIfAbsent(self, key, f)
    local e, h, i, count = find_for_update(self, key)
    if e and e[3] ~= nil then
        self:afterAccess(e)
        return e[3]
    end
    local mc = self["$m"]
    local v = f(key)
    if self["$m"] ~= mc then cme() end
    if v == nil then return nil end
    if e then
        e[3] = v
        self:afterAccess(e)
        return v
    end
    head_insert(self, h, i, key, v, count, mc)
    return v
end
function HashMap.computeIfPresent(self, key, f)
    local e = find_node(self, key)
    if not e or e[3] == nil then return nil end
    local mc = self["$m"]
    local v = f(key, e[3])
    if self["$m"] ~= mc then cme() end
    if v == nil then
        remove_node(self, key, false)
    else
        e[3] = v
        self:afterAccess(e)
    end
    return v
end
function HashMap.compute(self, key, f)
    local e, h, i, count = find_for_update(self, key)
    local old = e and e[3]
    local mc = self["$m"]
    local v = f(key, old)
    if self["$m"] ~= mc then cme() end
    if e then
        if v ~= nil then
            e[3] = v
            self:afterAccess(e)
        else
            remove_node(self, key, false)
        end
    elseif v ~= nil then
        head_insert(self, h, i, key, v, count, mc)
    end
    return v
end
function HashMap.merge(self, key, value, f)
    if value == nil or f == nil then npe() end
    local e, h, i, count = find_for_update(self, key)
    if e then
        local v
        if e[3] ~= nil then
            local mc = self["$m"]
            v = f(e[3], value)
            if self["$m"] ~= mc then cme() end
        else
            v = value
        end
        if v ~= nil then
            e[3] = v
            self:afterAccess(e)
        else
            remove_node(self, key, false)
        end
        return v
    end
    head_insert(self, h, i, key, value, count, self["$m"])
    return value
end
function HashMap.forEach(self, f)
    local mc = self["$m"]
    for e in self:__nodes() do
        f(e[2], e[3])
    end
    if self["$m"] ~= mc then cme() end
end
function HashMap.replaceAll(self, f)
    for e in self:__nodes() do e[3] = f(e[2], e[3]) end
end
function HashMap.replace(self, key, v)
    local e = find_node(self, key)
    if not e then return nil end
    local old = e[3]
    e[3] = v
    self:afterAccess(e)
    return old
end
function HashMap.replace3(self, key, old, v)
    local e = find_node(self, key)
    if not e or not objeq(old, e[3]) then return false end
    e[3] = v
    self:afterAccess(e)
    return true
end
function HashMap.putAll(self, m)
    if m == nil then npe() end
    local s = m:size()
    if s > 0 then
        if not self["$t"] then
            local t = floor(J.fround(J.fround(s / self["$lf"]) + 1))
            if t > self["$thr"] then self["$thr"] = table_size_for(t) end
        else
            while s > self["$thr"] and self["$cap"] < 1073741824 do resize(self) end
        end
        for _, e in J.iter(m:entrySet()) do put_val(self, e:getKey(), e:getValue(), false) end
    end
end
function HashMap.initFrom(self, m)
    HashMap.init(self)
    HashMap.putAll(self, m)
    return self
end
function HashMap.clone(self)
    local copy = HashMap.init(setmetatable({}, getmetatable(self)))
    HashMap.putAll(copy, self)
    return copy
end

local KeySet, Values, EntrySet

function HashMap.keySet(self) return setmetatable({ m = self }, KeySet) end
function HashMap.values(self) return setmetatable({ m = self }, Values) end
function HashMap.entrySet(self) return setmetatable({ m = self }, EntrySet) end

finish(HashMap)

function AbstractMap.toString(self)
    local parts = {}
    for _, e in J.iter(self:entrySet()) do
        local k, v = e:getKey(), e:getValue()
        parts[#parts + 1] = (rawequal(k, self) and "(this Map)" or tostr(k)) .. "=" .. (rawequal(v, self) and "(this Map)" or tostr(v))
    end
    return "{" .. concat(parts, ", ") .. "}"
end
function AbstractMap.equals(self, o)
    if rawequal(self, o) then return true end
    if not J.isa(o, J.Map) or o:size() ~= self:size() then return false end
    for _, e in J.iter(self:entrySet()) do
        local k, v = e:getKey(), e:getValue()
        if v == nil then
            if not (o:get(k) == nil and o:containsKey(k)) then return false end
        elseif not objeq(v, o:get(k)) then
            return false
        end
    end
    return true
end
function AbstractMap.hashCode(self)
    local h = 0
    for _, e in J.iter(self:entrySet()) do h = J.w(h + e:hashCode()) end
    return h
end
function AbstractMap.isEmpty(self) return self:size() == 0 end
function AbstractMap.getOrDefault(self, key, def)
    local v = self:get(key)
    if v ~= nil or self:containsKey(key) then return v end
    return def
end
function AbstractMap.forEach(self, f)
    for _, e in J.iter(self:entrySet()) do f(e:getKey(), e:getValue()) end
end
function AbstractMap.putIfAbsent(self, key, value)
    local v = self:get(key)
    if v == nil then v = self:put(key, value) end
    return v
end
function AbstractMap.computeIfAbsent(self, key, f)
    local v = self:get(key)
    if v == nil then
        v = f(key)
        if v ~= nil then self:put(key, v) end
    end
    return v
end
function AbstractMap.computeIfPresent(self, key, f)
    local old = self:get(key)
    if old == nil then return nil end
    local v = f(key, old)
    if v == nil then self:remove(key) else self:put(key, v) end
    return v
end
function AbstractMap.compute(self, key, f)
    local v = f(key, self:get(key))
    if v == nil then self:remove(key) else self:put(key, v) end
    return v
end
function AbstractMap.merge(self, key, value, f)
    local old = self:get(key)
    local v = old == nil and value or f(old, value)
    if v == nil then self:remove(key) else self:put(key, v) end
    return v
end
function AbstractMap.containsValue(self, v)
    for _, e in J.iter(self:entrySet()) do
        if objeq(v, e:getValue()) then return true end
    end
    return false
end
function AbstractMap.putAll(self, m)
    for _, e in J.iter(m:entrySet()) do self:put(e:getKey(), e:getValue()) end
end
function AbstractMap.replaceAll(self, f)
    for _, e in J.iter(self:entrySet()) do e:setValue(f(e:getKey(), e:getValue())) end
end
function AbstractMap.replace(self, key, v)
    if self:containsKey(key) then return self:put(key, v) end
    return nil
end
function AbstractMap.remove2(self, key, value)
    if self:containsKey(key) and objeq(value, self:get(key)) then
        self:remove(key)
        return true
    end
    return false
end
for k, v in pairs(AbstractMap) do
    local own = rawget(HashMap, k)
    if type(v) == "function" and (own == nil or own == J.Object[k]) and type(k) == "string" and k:sub(1, 2) ~= "__" then HashMap[k] = v end
end

local MapIter = class("java.util.HashMap$HashIterator", J.Object, { J.Iterator }, "HashIterator")
J.MapIter = MapIter
function MapIter.new(m, part)
    local it = setmetatable({ m = m, part = part or 0, mc = m["$m"] }, MapIter)
    it.nodes = m:__nodesRaw()
    it.nxt = it.nodes()
    return it
end
function MapIter.hasNext(it) return it.nxt ~= nil end
function MapIter.next(it)
    if it.m["$m"] ~= it.mc then cme() end
    local e = it.nxt
    if not e then nsee(nil) end
    it.nxt = it.nodes()
    it.last = e
    if it.part == 0 then return e end
    return e[it.part]
end
function MapIter.remove(it)
    local e = it.last
    if not e then throw(J.IllegalStateException, nil) end
    if it.m["$m"] ~= it.mc then cme() end
    it.m:removeNode(e[2], false)
    it.last = nil
    it.mc = it.m["$m"]
end
finish(MapIter)

local function view(name, iter_fn, contains_fn, remove_fn)
    local c = class(name, Coll, { name:find("Values") and J.Collection or J.Set }, name:match("%$(.*)$"))
    c.size = function(self) return self.m:size() end
    c.__iter = iter_fn
    c.contains = contains_fn
    c.remove = remove_fn
    c.clear = function(self) self.m:clear() end
    c.add = uoe
    c.iterator = function(self) return J.MapIter.new(self.m, self.part) end
    c.equals = function(self, o)
        if rawequal(self, o) then return true end
        if not J.isa(o, J.Set) or o:size() ~= self:size() then return false end
        return self:containsAll(o)
    end
    c.hashCode = function(self)
        local h = 0
        for _, v in J.iter(self) do h = J.w(h + (v == nil and 0 or J.hashCode(v))) end
        return h
    end
    return c
end

KeySet = view("java.util.HashMap$KeySet", function(self)
    local nodes = self.m:__nodes()
    return function()
        local e = nodes()
        if e then return true, e[2] end
        return nil
    end
end, function(self, o) return self.m:containsKey(o) end, function(self, o)
    if self.m:containsKey(o) then
        self.m:remove(o)
        return true
    end
    return false
end)
KeySet.part = 2
finish(KeySet)
J.KeySetView = KeySet

Values = view("java.util.HashMap$Values", function(self)
    local nodes = self.m:__nodes()
    return function()
        local e = nodes()
        if e then return true, e[3] end
        return nil
    end
end, function(self, o) return self.m:containsValue(o) end, function(self, o)
    for e in self.m:__nodes() do
        if objeq(o, e[3]) then
            self.m:removeNode(e[2], false)
            return true
        end
    end
    return false
end)
Values.part = 3
Values.equals = J.Object.equals
Values.hashCode = J.Object.hashCode
finish(Values)

EntrySet = view("java.util.HashMap$EntrySet", function(self)
    local nodes = self.m:__nodes()
    return function()
        local e = nodes()
        if e then return true, e end
        return nil
    end
end, function(self, o)
    if not J.isa(o, J.Map_Entry) then return false end
    local e = self.m:findNode(o:getKey())
    return e ~= nil and objeq(e[3], o:getValue())
end, function(self, o)
    if not J.isa(o, J.Map_Entry) then return false end
    return self.m:removeNode(o:getKey(), true, o:getValue()) ~= nil
end)
finish(EntrySet)

local LinkedHashMap = class("java.util.LinkedHashMap", HashMap, { J.Map, J.SequencedMap })
J.LinkedHashMap = LinkedHashMap

function LinkedHashMap.init(self)
    HashMap.init(self)
    return self
end
function LinkedHashMap.initCap(self, cap) return HashMap.initCap(self, cap) end
function LinkedHashMap.initCapLoad(self, cap, lf) return HashMap.initCapLoad(self, cap, lf) end
function LinkedHashMap.initAccess(self, cap, lf, access)
    HashMap.initCapLoad(self, cap, lf)
    self["$acc"] = access
    return self
end
function LinkedHashMap.initFrom(self, m)
    HashMap.init(self)
    HashMap.putAll(self, m)
    return self
end
function LinkedHashMap.afterNew(self, node)
    local tail = self["$tl"]
    node[5] = tail
    if tail then tail[6] = node else self["$hd"] = node end
    self["$tl"] = node
end
local function unlink(self, e)
    local b, a = e[5], e[6]
    if b then b[6] = a else self["$hd"] = a end
    if a then a[5] = b else self["$tl"] = b end
    e[5], e[6] = nil, nil
end
function LinkedHashMap.afterRemove(self, e) unlink(self, e) end
function LinkedHashMap.afterAccess(self, e)
    if self["$acc"] and self["$tl"] ~= e then
        unlink(self, e)
        LinkedHashMap.afterNew(self, e)
        self["$m"] = self["$m"] + 1
    end
end
function LinkedHashMap.afterInsert(self)
    local first = self["$hd"]
    if first and self:removeEldestEntry(first) then remove_node(self, first[2], false) end
end
function LinkedHashMap.afterClear(self)
    self["$hd"], self["$tl"] = nil, nil
end
function LinkedHashMap.removeEldestEntry() return false end
function LinkedHashMap.__nodes(self)
    local e = nil
    local started = false
    local mc = self["$m"]
    return function()
        if self["$m"] ~= mc then cme() end
        if not started then
            started = true
            e = self["$hd"]
        elseif e then
            e = e[6]
        end
        return e
    end
end
function LinkedHashMap.__nodesRaw(self)
    local e, started = nil, false
    return function()
        if not started then
            started = true
            e = self["$hd"]
        elseif e then
            e = e[6]
        end
        return e
    end
end
function LinkedHashMap.firstEntry(self)
    local e = self["$hd"]
    return e and entry(e[2], e[3], true)
end
function LinkedHashMap.lastEntry(self)
    local e = self["$tl"]
    return e and entry(e[2], e[3], true)
end
function LinkedHashMap.pollFirstEntry(self)
    local e = self["$hd"]
    if not e then return nil end
    remove_node(self, e[2], false)
    return entry(e[2], e[3], true)
end
function LinkedHashMap.pollLastEntry(self)
    local e = self["$tl"]
    if not e then return nil end
    remove_node(self, e[2], false)
    return entry(e[2], e[3], true)
end
function LinkedHashMap.containsValue(self, v)
    for e in self:__nodes() do
        if objeq(v, e[3]) then return true end
    end
    return false
end
function LinkedHashMap.reversed(self)
    local copy = LinkedHashMap.init(setmetatable({}, LinkedHashMap))
    local e = self["$tl"]
    while e do
        put_val(copy, e[2], e[3], false)
        e = e[5]
    end
    return copy
end
finish(LinkedHashMap)

J.ConcurrentHashMap = finish(class("java.util.concurrent.ConcurrentHashMap", HashMap, { J.ConcurrentMap }))
J.Hashtable = finish(class("java.util.Hashtable", HashMap, { J.Map }))
J.IdentityHashMap = finish(class("java.util.IdentityHashMap", HashMap, { J.Map }))
J.WeakHashMap = finish(class("java.util.WeakHashMap", HashMap, { J.Map }))

local HashSet = class("java.util.HashSet", Coll, { J.Set, J.Cloneable, J.Serializable })
J.HashSet = HashSet
local PRESENT = true

function HashSet.init(self)
    self.map = HashMap.init(setmetatable({}, HashMap))
    return self
end
function HashSet.initCap(self, cap)
    self.map = HashMap.initCap(setmetatable({}, HashMap), cap)
    return self
end
function HashSet.initCapLoad(self, cap, lf)
    self.map = HashMap.initCapLoad(setmetatable({}, HashMap), cap, lf)
    return self
end
function HashSet.initFrom(self, c)
    if c == nil then npe() end
    local n = c:size()
    self.map = HashMap.initCap(setmetatable({}, HashMap), math.max(floor(J.fround(n / 0.75)) + 1, 16))
    for _, v in J.iter(c) do HashSet.add(self, v) end
    return self
end
function HashSet.size(self) return self.map["$n"] end
function HashSet.isEmpty(self) return self.map["$n"] == 0 end
function HashSet.contains(self, o) return find_node(self.map, o) ~= nil end
function HashSet.add(self, v) return put_val(self.map, v, PRESENT, false) == nil end
function HashSet.remove(self, o) return remove_node(self.map, o, false) ~= nil end
function HashSet.clear(self) self.map:clear() end
function HashSet.__iter(self)
    local nodes = self.map:__nodes()
    return function()
        local e = nodes()
        if e then return true, e[2] end
        return nil
    end
end
function HashSet.iterator(self) return MapIter.new(self.map, 2) end
function HashSet.equals(self, o)
    if rawequal(self, o) then return true end
    if not J.isa(o, J.Set) or o:size() ~= self:size() then return false end
    return self:containsAll(o)
end
function HashSet.hashCode(self)
    local h = 0
    for _, v in J.iter(self) do h = J.w(h + (v == nil and 0 or J.hashCode(v))) end
    return h
end
function HashSet.clone(self)
    local copy = setmetatable({}, getmetatable(self))
    copy.map = self.map:clone()
    return copy
end
function HashSet.__removeIf(self, pred)
    local victims = {}
    for e in self.map:__nodes() do
        if pred(e[2]) then victims[#victims + 1] = e[2] end
    end
    for i = 1, #victims do remove_node(self.map, victims[i], false) end
    return #victims > 0
end
finish(HashSet)

local LinkedHashSet = class("java.util.LinkedHashSet", HashSet, { J.Set, J.SequencedSet })
J.LinkedHashSet = LinkedHashSet
function LinkedHashSet.init(self)
    self.map = LinkedHashMap.init(setmetatable({}, LinkedHashMap))
    return self
end
function LinkedHashSet.initCap(self, cap)
    self.map = HashMap.initCap(setmetatable({}, LinkedHashMap), cap)
    return self
end
function LinkedHashSet.initFrom(self, c)
    if c == nil then npe() end
    self.map = HashMap.initCap(setmetatable({}, LinkedHashMap), math.max(2 * c:size(), 11))
    for _, v in J.iter(c) do HashSet.add(self, v) end
    return self
end
function LinkedHashSet.getFirst(self)
    local e = self.map["$hd"]
    if not e then nsee(nil) end
    return e[2]
end
function LinkedHashSet.getLast(self)
    local e = self.map["$tl"]
    if not e then nsee(nil) end
    return e[2]
end
finish(LinkedHashSet)

local ImmutableSet = class("java.util.ImmutableCollections$SetN", LinkedHashSet, { J.Set })
for _, m in ipairs({ "add", "remove", "clear", "addAll", "removeAll", "retainAll", "__removeIf" }) do ImmutableSet[m] = uoe end
function ImmutableSet.contains(self, o)
    if o == nil then npe() end
    return HashSet.contains(self, o)
end
finish(ImmutableSet)

J.Set = J.Set
function J.Set.of(t)
    local s = LinkedHashSet.init(setmetatable({}, ImmutableSet))
    for i = 0, t.n - 1 do
        local v = t[i]
        if v == nil then npe() end
        if put_val(s.map, v, PRESENT, false) ~= nil then throw(J.IllegalArgumentException, "duplicate element: " .. tostr(v)) end
    end
    return s
end
function J.Set.copyOf(c)
    local s = LinkedHashSet.init(setmetatable({}, ImmutableSet))
    for _, v in J.iter(c) do
        if v == nil then npe() end
        put_val(s.map, v, PRESENT, false)
    end
    return s
end

local ImmutableMap = class("java.util.ImmutableCollections$MapN", LinkedHashMap, { J.Map })
for _, m in ipairs({ "put", "remove", "remove2", "clear", "putAll", "putIfAbsent", "computeIfAbsent", "computeIfPresent",
    "compute", "merge", "replace", "replace3", "replaceAll", }) do
    ImmutableMap[m] = uoe
end
function ImmutableMap.get(self, key)
    if key == nil then npe() end
    return HashMap.get(self, key)
end
function ImmutableMap.containsKey(self, key)
    if key == nil then npe() end
    return HashMap.containsKey(self, key)
end
finish(ImmutableMap)

J.Map = J.Map
function J.Map.of(t)
    local m = LinkedHashMap.init(setmetatable({}, ImmutableMap))
    for i = 1, #t, 2 do
        local k, v = t[i], t[i + 1]
        if k == nil or v == nil then npe() end
        if put_val(m, k, v, false) ~= nil then throw(J.IllegalArgumentException, "duplicate key: " .. tostr(k)) end
    end
    return m
end
function J.Map.ofEntries(arr)
    local t = {}
    for i = 0, arr.n - 1 do
        t[#t + 1] = arr[i]:getKey()
        t[#t + 1] = arr[i]:getValue()
    end
    return J.Map.of(t)
end
function J.Map.entry(k, v)
    if k == nil or v == nil then npe() end
    return entry(k, v, true)
end
function J.Map.entryMutable(k, v) return entry(k, v, false) end
function J.Map.copyOf(src)
    local m = LinkedHashMap.init(setmetatable({}, ImmutableMap))
    for _, e in J.iter(src:entrySet()) do put_val(m, e:getKey(), e:getValue(), false) end
    return m
end

J.Entry = {}
function J.Entry.comparingByKey(cmp)
    local c = J.comparatorFn(cmp)
    return function(a, b) return c(a:getKey(), b:getKey()) end
end
function J.Entry.comparingByValue(cmp)
    local c = J.comparatorFn(cmp)
    return function(a, b) return c(a:getValue(), b:getValue()) end
end
J.AbstractMap_SimpleEntry = Entry
J.AbstractMap_SimpleImmutableEntry = Entry

local TreeMap = class("java.util.TreeMap", AbstractMap, { J.NavigableMap, J.Cloneable, J.Serializable })
J.TreeMap = TreeMap

local TreeEntry = class("java.util.TreeMap$Entry", Entry, { J.Map_Entry }, "Entry")
finish(TreeEntry)

local function height(n) return n and n.ht or 0 end
local function fix(n)
    local a, b = height(n.l), height(n.r)
    n.ht = (a > b and a or b) + 1
end
local function rotr(n)
    local l = n.l
    n.l = l.r
    l.r = n
    fix(n)
    fix(l)
    return l
end
local function rotl(n)
    local r = n.r
    n.r = r.l
    r.l = n
    fix(n)
    fix(r)
    return r
end
local function balance(n)
    fix(n)
    local bf = height(n.l) - height(n.r)
    if bf > 1 then
        if height(n.l.l) < height(n.l.r) then n.l = rotl(n.l) end
        return rotr(n)
    elseif bf < -1 then
        if height(n.r.r) < height(n.r.l) then n.r = rotr(n.r) end
        return rotl(n)
    end
    return n
end

local function natural(a, b)
    if a == nil or b == nil then npe() end
    return J.compareTo(a, b)
end

function J.comparatorFn(cmp)
    if cmp == nil then return natural end
    return cmp
end

function TreeMap.init(self)
    self["$n"] = 0
    self["$m"] = 0
    self.cmp = natural
    return self
end
function TreeMap.initCmp(self, cmp)
    TreeMap.init(self)
    self.cmp = J.comparatorFn(cmp)
    self.ucmp = cmp
    return self
end
function TreeMap.initFrom(self, m)
    TreeMap.init(self)
    if J.isa(m, J.SortedMap) and m.cmp then
        self.cmp = m.cmp
        self.ucmp = m.ucmp
    end
    for _, e in J.iter(m:entrySet()) do self:put(e:getKey(), e:getValue()) end
    return self
end
function TreeMap.comparator(self) return self.ucmp end
function TreeMap.size(self) return self["$n"] end

local function tree_find(self, key)
    local cmp = self.cmp
    local n = self.root
    if key == nil and cmp == natural then npe() end
    while n do
        local c = cmp(key, n[2])
        if c == 0 then return n end
        if c < 0 then n = n.l else n = n.r end
    end
    return nil
end

function TreeMap.get(self, key)
    local n = tree_find(self, key)
    return n and n[3]
end
function TreeMap.containsKey(self, key) return tree_find(self, key) ~= nil end
function TreeMap.put(self, key, value)
    local cmp = self.cmp
    if key == nil and cmp == natural then npe() end
    if self.root == nil then cmp(key, key) end
    local old, found = nil, false
    local function ins(n)
        if not n then
            self["$n"] = self["$n"] + 1
            self["$m"] = self["$m"] + 1
            return setmetatable({ 0, key, value, ht = 1 }, TreeEntry)
        end
        local c = cmp(key, n[2])
        if c == 0 then
            old, found = n[3], true
            n[3] = value
            return n
        elseif c < 0 then
            n.l = ins(n.l)
        else
            n.r = ins(n.r)
        end
        if found then return n end
        return balance(n)
    end
    self.root = ins(self.root)
    return old
end
local function remove_min(n)
    if not n.l then return n.r, n end
    local min
    n.l, min = remove_min(n.l)
    return balance(n), min
end
function TreeMap.remove(self, key)
    local cmp = self.cmp
    if key == nil and cmp == natural then npe() end
    local removed
    local function del(n)
        if not n then return nil end
        local c = cmp(key, n[2])
        if c < 0 then
            n.l = del(n.l)
        elseif c > 0 then
            n.r = del(n.r)
        else
            removed = n
            if not n.l then return n.r end
            if not n.r then return n.l end
            local r, min = remove_min(n.r)
            min.l = n.l
            min.r = r
            return balance(min)
        end
        return balance(n)
    end
    self.root = del(self.root)
    if removed then
        self["$n"] = self["$n"] - 1
        self["$m"] = self["$m"] + 1
        return removed[3]
    end
    return nil
end
function TreeMap.clear(self)
    self.root = nil
    self["$n"] = 0
    self["$m"] = self["$m"] + 1
end
function TreeMap.__nodes(self, descending)
    local stack, n = {}, self.root
    local mc = self["$m"]
    local first, second = "l", "r"
    if descending then first, second = "r", "l" end
    return function()
        if self["$m"] ~= mc then cme() end
        while n do
            stack[#stack + 1] = n
            n = n[first]
        end
        local top = stack[#stack]
        if not top then return nil end
        stack[#stack] = nil
        n = top[second]
        return top
    end
end
function TreeMap.removeNode(self, key) return self:remove(key) end
function TreeMap.__nodesRaw(self)
    local list, n = {}, 0
    for node in self:__nodes() do
        n = n + 1
        list[n] = node
    end
    local i = 0
    return function()
        i = i + 1
        return list[i]
    end
end
function TreeMap.findNode(self, key) return tree_find(self, key) end
function TreeMap.keySet(self) return setmetatable({ m = self }, KeySet) end
function TreeMap.navigableKeySet(self) return setmetatable({ m = self }, KeySet) end
function TreeMap.values(self) return setmetatable({ m = self }, Values) end
function TreeMap.entrySet(self) return setmetatable({ m = self }, EntrySet) end
function TreeMap.containsValue(self, v)
    for e in self:__nodes() do
        if objeq(v, e[3]) then return true end
    end
    return false
end
local function edge(self, dir)
    local n = self.root
    if not n then return nil end
    while n[dir] do n = n[dir] end
    return n
end
local function snap(n) return n and entry(n[2], n[3], true) end
function TreeMap.firstKey(self)
    local n = edge(self, "l")
    if not n then nsee(nil) end
    return n[2]
end
function TreeMap.lastKey(self)
    local n = edge(self, "r")
    if not n then nsee(nil) end
    return n[2]
end
function TreeMap.firstEntry(self) return snap(edge(self, "l")) end
function TreeMap.lastEntry(self) return snap(edge(self, "r")) end
function TreeMap.pollFirstEntry(self)
    local n = edge(self, "l")
    if not n then return nil end
    local e = snap(n)
    self:remove(n[2])
    return e
end
function TreeMap.pollLastEntry(self)
    local n = edge(self, "r")
    if not n then return nil end
    local e = snap(n)
    self:remove(n[2])
    return e
end
local function lower_node(self, key, inclusive)
    local cmp, n, best = self.cmp, self.root, nil
    if key == nil and cmp == natural then npe() end
    while n do
        local c = cmp(key, n[2])
        if c > 0 or inclusive and c == 0 then
            best = n
            if c == 0 then return n end
            n = n.r
        else
            n = n.l
        end
    end
    return best
end
local function higher_node(self, key, inclusive)
    local cmp, n, best = self.cmp, self.root, nil
    if key == nil and cmp == natural then npe() end
    while n do
        local c = cmp(key, n[2])
        if c < 0 or inclusive and c == 0 then
            best = n
            if c == 0 then return n end
            n = n.l
        else
            n = n.r
        end
    end
    return best
end
TreeMap.lowerNode = lower_node
TreeMap.higherNode = higher_node
function TreeMap.floorKey(self, k) local n = lower_node(self, k, true) return n and n[2] end
function TreeMap.lowerKey(self, k) local n = lower_node(self, k, false) return n and n[2] end
function TreeMap.ceilingKey(self, k) local n = higher_node(self, k, true) return n and n[2] end
function TreeMap.higherKey(self, k) local n = higher_node(self, k, false) return n and n[2] end
function TreeMap.floorEntry(self, k) return snap(lower_node(self, k, true)) end
function TreeMap.lowerEntry(self, k) return snap(lower_node(self, k, false)) end
function TreeMap.ceilingEntry(self, k) return snap(higher_node(self, k, true)) end
function TreeMap.higherEntry(self, k) return snap(higher_node(self, k, false)) end
local function sub_map(self, lo, loInc, hi, hiInc)
    local m = TreeMap.initCmp(setmetatable({}, TreeMap), self.ucmp)
    local cmp = self.cmp
    for n in self:__nodes() do
        local k = n[2]
        local ok = true
        if lo ~= nil then
            local c = cmp(k, lo)
            if c < 0 or c == 0 and not loInc then ok = false end
        end
        if ok and hi ~= nil then
            local c = cmp(k, hi)
            if c > 0 or c == 0 and not hiInc then ok = false end
        end
        if ok then m:put(k, n[3]) end
    end
    return m
end
TreeMap.subMapRange = sub_map
function TreeMap.headMap(self, to) return sub_map(self, nil, false, to, false) end
function TreeMap.headMapIncl(self, to, inc) return sub_map(self, nil, false, to, inc) end
function TreeMap.tailMap(self, from) return sub_map(self, from, true, nil, false) end
function TreeMap.tailMapIncl(self, from, inc) return sub_map(self, from, inc, nil, false) end
function TreeMap.subMap2(self, a, b) return sub_map(self, a, true, b, false) end
function TreeMap.subMap4(self, a, ai, b, bi) return sub_map(self, a, ai, b, bi) end
function TreeMap.descendingMap(self)
    local cmp = self.cmp
    local m = TreeMap.initCmp(setmetatable({}, TreeMap), function(a, b) return cmp(b, a) end)
    for n in self:__nodes() do m:put(n[2], n[3]) end
    return m
end
function TreeMap.descendingKeySet(self)
    local cmp = self.cmp
    local s = J.TreeSet.initCmp(setmetatable({}, J.TreeSet), function(a, b) return cmp(b, a) end)
    for n in self:__nodes() do s:add(n[2]) end
    return s
end
function TreeMap.clone(self) return TreeMap.initFrom(setmetatable({}, TreeMap), self) end
function TreeMap.forEach(self, f)
    for n in self:__nodes() do f(n[2], n[3]) end
end
finish(TreeMap)

local TreeSet = class("java.util.TreeSet", Coll, { J.NavigableSet, J.Cloneable, J.Serializable })
J.TreeSet = TreeSet
function TreeSet.init(self)
    self.map = TreeMap.init(setmetatable({}, TreeMap))
    return self
end
function TreeSet.initCmp(self, cmp)
    self.map = TreeMap.initCmp(setmetatable({}, TreeMap), cmp)
    return self
end
function TreeSet.initFrom(self, c)
    TreeSet.init(self)
    if J.isa(c, J.SortedSet) and c.map then
        self.map.cmp = c.map.cmp
        self.map.ucmp = c.map.ucmp
    end
    for _, v in J.iter(c) do self.map:put(v, PRESENT) end
    return self
end
function TreeSet.size(self) return self.map["$n"] end
function TreeSet.contains(self, o) return tree_find(self.map, o) ~= nil end
function TreeSet.add(self, v)
    if tree_find(self.map, v) then return false end
    self.map:put(v, PRESENT)
    return true
end
function TreeSet.remove(self, o)
    if not tree_find(self.map, o) then return false end
    self.map:remove(o)
    return true
end
function TreeSet.clear(self) self.map:clear() end
function TreeSet.__iter(self)
    local nodes = self.map:__nodes()
    return function()
        local n = nodes()
        if n then return true, n[2] end
        return nil
    end
end
function TreeSet.iterator(self) return MapIter.new(self.map, 2) end
function TreeSet.descendingIterator(self)
    local nodes = self.map:__nodes(true)
    local nxt = nodes()
    return SimpleIterator.new(function() return nxt ~= nil end, function()
        local v = nxt[2]
        nxt = nodes()
        return v
    end)
end
function TreeSet.first(self) return self.map:firstKey() end
function TreeSet.last(self) return self.map:lastKey() end
function TreeSet.floor(self, v) return self.map:floorKey(v) end
function TreeSet.lower(self, v) return self.map:lowerKey(v) end
function TreeSet.ceiling(self, v) return self.map:ceilingKey(v) end
function TreeSet.higher(self, v) return self.map:higherKey(v) end
function TreeSet.pollFirst(self)
    local e = self.map:pollFirstEntry()
    return e and e:getKey()
end
function TreeSet.pollLast(self)
    local e = self.map:pollLastEntry()
    return e and e:getKey()
end
function TreeSet.comparator(self) return self.map.ucmp end
local function set_from_map(m)
    local s = setmetatable({}, TreeSet)
    s.map = m
    return s
end
function TreeSet.headSet(self, to) return set_from_map(self.map:headMap(to)) end
function TreeSet.headSetIncl(self, to, inc) return set_from_map(self.map:headMapIncl(to, inc)) end
function TreeSet.tailSet(self, from) return set_from_map(self.map:tailMap(from)) end
function TreeSet.tailSetIncl(self, from, inc) return set_from_map(self.map:tailMapIncl(from, inc)) end
function TreeSet.subSet2(self, a, b) return set_from_map(self.map:subMap2(a, b)) end
function TreeSet.subSet4(self, a, ai, b, bi) return set_from_map(self.map:subMap4(a, ai, b, bi)) end
function TreeSet.descendingSet(self) return set_from_map(self.map:descendingMap()) end
function TreeSet.equals(self, o) return HashSet.equals(self, o) end
function TreeSet.hashCode(self) return HashSet.hashCode(self) end
function TreeSet.clone(self) return set_from_map(self.map:clone()) end
finish(TreeSet)

local function by_ordinal(a, b) return a.__ordinal - b.__ordinal end
local EnumMap = class("java.util.EnumMap", TreeMap, { J.Map })
J.EnumMap = EnumMap
function EnumMap.initClass(self) return TreeMap.initCmp(self, by_ordinal) end
function EnumMap.initFrom(self, m)
    TreeMap.initCmp(self, by_ordinal)
    for _, e in J.iter(m:entrySet()) do self:put(e:getKey(), e:getValue()) end
    return self
end
finish(EnumMap)

local EnumSet = class("java.util.EnumSet", TreeSet, { J.Set })
J.EnumSet = EnumSet
local function enum_set()
    local s = setmetatable({}, EnumSet)
    s.map = TreeMap.initCmp(setmetatable({}, TreeMap), by_ordinal)
    return s
end
function EnumSet.of(t)
    local s = enum_set()
    for i = 0, t.n - 1 do s:add(t[i]) end
    return s
end
function EnumSet.of2(first, rest)
    local s = enum_set()
    s:add(first)
    for i = 0, rest.n - 1 do s:add(rest[i]) end
    return s
end
function EnumSet.allOf(cls)
    local s = enum_set()
    local values = J.enumValues(cls.info)
    for i = 0, values.n - 1 do s:add(values[i]) end
    return s
end
function EnumSet.noneOf() return enum_set() end
function EnumSet.range(a, b)
    local s = enum_set()
    local values = J.enumValues(J.enumClass(a))
    for i = a.__ordinal, b.__ordinal do s:add(values[i]) end
    return s
end
function EnumSet.complementOf(other)
    local s = enum_set()
    local next_item, state, control = J.iter(other)
    local _, first = next_item(state, control)
    if not first then return s end
    local values = J.enumValues(J.enumClass(first))
    for i = 0, values.n - 1 do
        if not other:contains(values[i]) then s:add(values[i]) end
    end
    return s
end
function EnumSet.copyOf(c)
    local s = enum_set()
    for _, v in J.iter(c) do s:add(v) end
    return s
end
finish(EnumSet)

local PriorityQueue = class("java.util.PriorityQueue", Coll, { J.Queue, J.Serializable })
J.PriorityQueue = PriorityQueue

function PriorityQueue.init(self)
    self.q = {}
    self["$n"] = 0
    self["$m"] = 0
    self.cmp = natural
    return self
end
function PriorityQueue.initCap(self, cap)
    if cap < 1 then throw(J.IllegalArgumentException, nil) end
    return PriorityQueue.init(self)
end
function PriorityQueue.initCmp(self, cmp)
    PriorityQueue.init(self)
    self.cmp = J.comparatorFn(cmp)
    self.ucmp = cmp
    return self
end
function PriorityQueue.initCapCmp(self, _, cmp) return PriorityQueue.initCmp(self, cmp) end

local function sift_up(self, k, x)
    local q, cmp = self.q, self.cmp
    while k > 0 do
        local parent = floor((k - 1) / 2)
        local e = q[parent]
        if cmp(x, e) >= 0 then break end
        q[k] = e
        k = parent
    end
    q[k] = x
end
local function sift_down(self, k, x)
    local q, cmp, n = self.q, self.cmp, self["$n"]
    local half = floor(n / 2)
    while k < half do
        local child = 2 * k + 1
        local c = q[child]
        local right = child + 1
        if right < n and cmp(c, q[right]) > 0 then
            child = right
            c = q[child]
        end
        if cmp(x, c) <= 0 then break end
        q[k] = c
        k = child
    end
    q[k] = x
end
function PriorityQueue.initFrom(self, c)
    PriorityQueue.init(self)
    if J.isa(c, J.PriorityQueue) or J.isa(c, J.SortedSet) then
        local src = c.cmp and c or c.map
        if src and src.cmp then
            self.cmp = src.cmp
            self.ucmp = src.ucmp
        end
    end
    local n = 0
    for _, v in J.iter(c) do
        if v == nil then npe() end
        self.q[n] = v
        n = n + 1
    end
    self["$n"] = n
    if not J.isa(c, J.PriorityQueue) and not J.isa(c, J.SortedSet) then
        for i = floor(n / 2) - 1, 0, -1 do sift_down(self, i, self.q[i]) end
    end
    return self
end
function PriorityQueue.comparator(self) return self.ucmp end
function PriorityQueue.size(self) return self["$n"] end
function PriorityQueue.offer(self, v)
    if v == nil then npe() end
    self["$m"] = self["$m"] + 1
    local i = self["$n"]
    self["$n"] = i + 1
    if i == 0 then
        self.cmp(v, v)
        self.q[0] = v
    else
        sift_up(self, i, v)
    end
    return true
end
PriorityQueue.add = PriorityQueue.offer
function PriorityQueue.peek(self) return self.q[0] end
function PriorityQueue.poll(self)
    local n = self["$n"]
    if n == 0 then return nil end
    local q = self.q
    local result = q[0]
    self["$m"] = self["$m"] + 1
    n = n - 1
    self["$n"] = n
    local x = q[n]
    q[n] = nil
    if n > 0 then sift_down(self, 0, x) end
    return result
end
function PriorityQueue.removeHead(self)
    if self["$n"] == 0 then nsee(nil) end
    return self:poll()
end
function PriorityQueue.element(self)
    if self["$n"] == 0 then nsee(nil) end
    return self.q[0]
end
local function remove_at(self, i)
    local q = self.q
    self["$m"] = self["$m"] + 1
    local s = self["$n"] - 1
    self["$n"] = s
    if s == i then
        q[i] = nil
    else
        local moved = q[s]
        q[s] = nil
        sift_down(self, i, moved)
        if q[i] == moved then sift_up(self, i, moved) end
    end
end
function PriorityQueue.remove(self, o)
    for i = 0, self["$n"] - 1 do
        if objeq(o, self.q[i]) then
            remove_at(self, i)
            return true
        end
    end
    return false
end
function PriorityQueue.contains(self, o)
    for i = 0, self["$n"] - 1 do
        if objeq(o, self.q[i]) then return true end
    end
    return false
end
function PriorityQueue.clear(self)
    self.q = {}
    self["$n"] = 0
    self["$m"] = self["$m"] + 1
end
function PriorityQueue.__iter(self)
    local i, mc = 0, self["$m"]
    return function()
        if self["$m"] ~= mc then cme() end
        if i >= self["$n"] then return nil end
        i = i + 1
        return true, self.q[i - 1]
    end
end
function PriorityQueue.iterator(self)
    local i, last = 0, -1
    return SimpleIterator.new(function() return i < self["$n"] end, function()
        last = i
        i = i + 1
        return self.q[last]
    end, function()
        remove_at(self, last)
        i = last
    end)
end
function PriorityQueue.toArray(self)
    local t = {}
    for i = 0, self["$n"] - 1 do t[i] = self.q[i] end
    return J.arr("[Ljava.lang.Object;", t, self["$n"])
end
finish(PriorityQueue)

function J.seqGetFirst(c)
    if c.getFirst then return c:getFirst() end
    if c:size() == 0 then nsee(nil) end
    return c:get(0)
end
function J.seqGetLast(c)
    if c.getLast then return c:getLast() end
    if c:size() == 0 then nsee(nil) end
    return c:get(c:size() - 1)
end
function J.seqAddFirst(c, v)
    if c.addFirst then return c:addFirst(v) end
    c:addAt(0, v)
end
function J.seqAddLast(c, v)
    if c.addLast then return c:addLast(v) end
    c:add(v)
end
function J.seqRemoveFirst(c)
    if c.removeFirst then return c:removeFirst() end
    if c:size() == 0 then nsee(nil) end
    return c:removeAt(0)
end
function J.seqRemoveLast(c)
    if c.removeLast then return c:removeLast() end
    if c:size() == 0 then nsee(nil) end
    return c:removeAt(c:size() - 1)
end
function J.listReversed(c)
    local l = ArrayList.init(setmetatable({}, ArrayList))
    for i = c:size() - 1, 0, -1 do l:add(c:get(i)) end
    return l
end
function J.listSort(list, cmp)
    if list.sortList then return list:sortList(cmp) end
    AbstractList.sortList(list, cmp)
end
function J.listReplaceAll(list, f)
    for i = 0, list:size() - 1 do list:set(i, f(list:get(i))) end
end

local Collections = {}
J.Collections = Collections

function Collections.sort(list, cmp) J.listSort(list, cmp) end
function Collections.reverse(list)
    local n = list:size()
    for i = 0, floor(n / 2) - 1 do
        local a = list:get(i)
        list:set(i, list:get(n - 1 - i))
        list:set(n - 1 - i, a)
    end
end
function Collections.shuffle(list, rnd)
    rnd = rnd or J.Random.init(setmetatable({}, J.Random))
    for i = list:size(), 2, -1 do
        local j = rnd:nextIntBound(i)
        local a = list:get(i - 1)
        list:set(i - 1, list:get(j))
        list:set(j, a)
    end
end
function Collections.swap(list, i, j)
    local a = list:get(i)
    list:set(i, list:get(j))
    list:set(j, a)
end
local function extreme(c, cmp, sign)
    local fn = J.comparatorFn(cmp)
    local best, found = nil, false
    for _, v in J.iter(c) do
        if not found then
            best, found = v, true
        elseif fn(v, best) * sign > 0 then
            best = v
        end
    end
    if not found then nsee(nil) end
    return best
end
function Collections.max(c, cmp) return extreme(c, cmp, 1) end
function Collections.min(c, cmp) return extreme(c, cmp, -1) end
function Collections.frequency(c, o)
    local n = 0
    for _, v in J.iter(c) do
        if objeq(o, v) then n = n + 1 end
    end
    return n
end
function Collections.unmodifiableList(list) return setmetatable({ l = list }, UnmodList) end
function Collections.unmodifiableCollection(c) return setmetatable({ l = c }, UnmodList) end
function Collections.unmodifiableSet(s)
    local copy = J.Set.copyOf(s)
    return copy
end
function Collections.unmodifiableMap(m)
    local copy = LinkedHashMap.init(setmetatable({}, ImmutableMap))
    for _, e in J.iter(m:entrySet()) do put_val(copy, e:getKey(), e:getValue(), false) end
    return copy
end
function Collections.nCopies(n, o)
    if n < 0 then throw(J.IllegalArgumentException, "List length = " .. n) end
    local t = {}
    for i = 0, n - 1 do t[i] = o end
    return immutable_list(t, n, false)
end
function Collections.addAll(c, items)
    local changed = false
    for i = 0, items.n - 1 do
        if c:add(items[i]) then changed = true end
    end
    return changed
end
function Collections.fill(list, o)
    for i = 0, list:size() - 1 do list:set(i, o) end
end
function Collections.binarySearch(list, key, cmp)
    local fn = J.comparatorFn(cmp)
    local lo, hi = 0, list:size() - 1
    while lo <= hi do
        local mid = floor((lo + hi) / 2)
        local c = fn(list:get(mid), key)
        if c < 0 then lo = mid + 1 elseif c > 0 then hi = mid - 1 else return mid end
    end
    return -(lo + 1)
end
function Collections.disjoint(a, b)
    for _, v in J.iter(a) do
        if b:contains(v) then return false end
    end
    return true
end
function Collections.rotate(list, d)
    local n = list:size()
    if n == 0 then return end
    d = d % n
    if d == 0 then return end
    local t = {}
    for i = 0, n - 1 do t[(i + d) % n] = list:get(i) end
    for i = 0, n - 1 do list:set(i, t[i]) end
end
function Collections.emptyIterator()
    return SimpleIterator.new(function() return false end, function() return nil end)
end
function Collections.list(e)
    local l = ArrayList.init(setmetatable({}, ArrayList))
    while e:hasMoreElements() do l:add(e:nextElement()) end
    return l
end

local Arrays = {}
J.Arrays = Arrays

local function elem_str(v, kind)
    if kind == "D" then return J.dtostr(v) end
    if kind == "F" then return J.ftostr(v) end
    if kind == "C" then return J.chr(v) end
    if kind == "J" then return J.ltostr(v) end
    if kind == "Z" then return v and "true" or "false" end
    if kind == "L" then return tostr(v) end
    return string.format("%d", v)
end

function Arrays.toString(a, kind)
    if a == nil then return "null" end
    local parts = {}
    for i = 0, a.n - 1 do parts[i + 1] = elem_str(a[i], kind) end
    return "[" .. concat(parts, ", ") .. "]"
end
function Arrays.deepToString(a)
    if a == nil then return "null" end
    local seen = {}
    local function deep(arr)
        seen[arr] = true
        local parts = {}
        for i = 0, arr.n - 1 do
            local v = arr[i]
            local mt = type(v) == "table" and getmetatable(v)
            if mt and mt.__tag then
                if seen[v] then
                    parts[i + 1] = "[...]"
                elseif mt.__tag:sub(2, 2) == "[" or mt.__tag:sub(2, 2) == "L" then
                    parts[i + 1] = deep(v)
                else
                    parts[i + 1] = Arrays.toString(v, mt.__tag:sub(2, 2))
                end
            else
                parts[i + 1] = tostr(v)
            end
        end
        seen[arr] = nil
        return "[" .. concat(parts, ", ") .. "]"
    end
    return deep(a)
end

local function to_lua(a, from, to)
    local t = {}
    for i = from, to - 1 do t[#t + 1] = a[i] end
    return t
end
local function back(a, t, from)
    for i = 1, #t do a[from + i - 1] = t[i] end
end
local function check_range(a, from, to)
    if from > to then throw(J.IllegalArgumentException, "fromIndex(" .. from .. ") > toIndex(" .. to .. ")") end
    if from < 0 then throw(J.ArrayIndexOutOfBoundsException, "Array index out of range: " .. from) end
    if to > a.n then throw(J.ArrayIndexOutOfBoundsException, "Array index out of range: " .. to) end
end

local function lt_num(x, y) return x < y end
local function lt_long(x, y) return J.int64.cmp(x, y) < 0 end
local function lt_double(x, y) return J.dcompare(x, y) < 0 end
local sort_steps = 0
local function counted(lt)
    return function(x, y)
        sort_steps = sort_steps + 1
        if sort_steps > 2048 then
            sort_steps = 0
            J.breathe()
        end
        return lt(x, y)
    end
end
local lt_num_c, lt_long_c, lt_double_c = counted(lt_num), counted(lt_long), counted(lt_double)
local function prim_sort(t, lt)
    if #t > 4096 then
        lt = lt == lt_num and lt_num_c or lt == lt_long and lt_long_c or lt_double_c
    end
    table.sort(t, lt)
end
function Arrays.sortPrim(a)
    local t = to_lua(a, 0, a.n)
    local long = getmetatable(a).__tag == "[J"
    prim_sort(t, long and lt_long or lt_num)
    back(a, t, 0)
end
function Arrays.sortDouble(a)
    local t = to_lua(a, 0, a.n)
    prim_sort(t, lt_double)
    back(a, t, 0)
end
function Arrays.sortPrimRange(a, from, to)
    check_range(a, from, to)
    local t = to_lua(a, from, to)
    local tag = getmetatable(a).__tag
    prim_sort(t, tag == "[J" and lt_long or (tag == "[D" or tag == "[F") and lt_double or lt_num)
    back(a, t, from)
end
function Arrays.sortObj(a, cmp)
    local t = to_lua(a, 0, a.n)
    msort.sort(t, 1, #t, J.comparatorFn(cmp))
    back(a, t, 0)
end
function Arrays.sortObjRange(a, from, to, cmp)
    check_range(a, from, to)
    local t = to_lua(a, from, to)
    msort.sort(t, 1, #t, J.comparatorFn(cmp))
    back(a, t, from)
end
function Arrays.fill(a, v)
    J.fill(a, a.n, v)
end
function Arrays.fillRange(a, from, to, v)
    check_range(a, from, to)
    for i = from, to - 1 do a[i] = v end
end
function Arrays.asList(a)
    if a == nil then npe() end
    return setmetatable({ a = a, ["$m"] = 0 }, ArrayAsList)
end
function Arrays.copyOf(a, n, default)
    if n < 0 then throw(J.NegativeArraySizeException, J.tostr(n)) end
    local t = {}
    for i = 0, n - 1 do
        if i < a.n then t[i] = a[i] else t[i] = default end
    end
    return J.arr(getmetatable(a).__tag, t, n)
end
function Arrays.copyOfRange(a, from, to, default)
    if from > to then throw(J.IllegalArgumentException, from .. " > " .. to) end
    if from < 0 or from > a.n then throw(J.ArrayIndexOutOfBoundsException, "Array index out of range: " .. from) end
    local t = {}
    for i = from, to - 1 do
        if i < a.n then t[i - from] = a[i] else t[i - from] = default end
    end
    return J.arr(getmetatable(a).__tag, t, to - from)
end
function Arrays.equals(a, b)
    if a == b then return true end
    if a == nil or b == nil or a.n ~= b.n then return false end
    for i = 0, a.n - 1 do
        if a[i] ~= b[i] then return false end
    end
    return true
end
function Arrays.equalsObj(a, b)
    if a == b then return true end
    if a == nil or b == nil or a.n ~= b.n then return false end
    for i = 0, a.n - 1 do
        if not (a[i] == nil and b[i] == nil or a[i] ~= nil and objeq(a[i], b[i])) then return false end
    end
    return true
end
function Arrays.deepEquals(a, b)
    if a == b then return true end
    if a == nil or b == nil or a.n ~= b.n then return false end
    for i = 0, a.n - 1 do
        local x, y = a[i], b[i]
        local mx = type(x) == "table" and getmetatable(x)
        if mx and mx.__tag then
            if not Arrays.deepEquals(x, y) then return false end
        elseif not (x == nil and y == nil or x ~= nil and objeq(x, y)) then
            return false
        end
    end
    return true
end
local function elem_hash(v, kind)
    if v == nil then return 0 end
    if kind == "D" then return J.DoubleBox.hashCode({ v = v }) end
    if kind == "J" then return J.LongBox.hashCode({ v = v }) end
    if kind == "Z" then return v and 1231 or 1237 end
    if kind == "L" then return J.hashCode(v) end
    return v
end
function Arrays.hashCode(a, kind)
    if a == nil then return 0 end
    local h = 1
    for i = 0, a.n - 1 do h = J.w((31 * h) % 4294967296 + elem_hash(a[i], kind)) end
    return h
end
function Arrays.deepHashCode(a)
    if a == nil then return 0 end
    local h = 1
    for i = 0, a.n - 1 do
        local v = a[i]
        local mt = type(v) == "table" and getmetatable(v)
        local eh
        if mt and mt.__tag then
            local k = mt.__tag:sub(2, 2)
            eh = (k == "[" or k == "L") and Arrays.deepHashCode(v) or Arrays.hashCode(v, k)
        else
            eh = elem_hash(v, "L")
        end
        h = J.w((31 * h) % 4294967296 + eh)
    end
    return h
end
function Arrays.intStream(a) return J.Stream.of(a) end
function Arrays.intStreamRange(a, from, to)
    check_range(a, from, to)
    local t = {}
    for i = from, to - 1 do t[i - from] = a[i] end
    t.n = to - from
    return J.Stream.of(t)
end
Arrays.longStream = Arrays.intStream
Arrays.doubleStream = Arrays.intStream
Arrays.objStream = Arrays.intStream
Arrays.objStreamRange = Arrays.intStreamRange
function Arrays.binarySearch(a, key, cmp)
    local fn = cmp and J.comparatorFn(cmp) or function(x, y)
        if type(x) == "number" and type(y) == "number" then
            if x < y then return -1 elseif x > y then return 1 else return 0 end
        end
        return J.compareTo(x, y)
    end
    local lo, hi = 0, a.n - 1
    while lo <= hi do
        local mid = floor((lo + hi) / 2)
        local c = fn(a[mid], key)
        if c < 0 then lo = mid + 1 elseif c > 0 then hi = mid - 1 else return mid end
    end
    return -(lo + 1)
end
function Arrays.setAll(a, f)
    for i = 0, a.n - 1 do a[i] = f(i) end
end
function Arrays.mismatch(a, b)
    local n = math.min(a.n, b.n)
    for i = 0, n - 1 do
        if a[i] ~= b[i] then return i end
    end
    if a.n == b.n then return -1 end
    return n
end
function Arrays.compare(a, b)
    local n = math.min(a.n, b.n)
    for i = 0, n - 1 do
        if a[i] ~= b[i] then return a[i] < b[i] and -1 or 1 end
    end
    return a.n - b.n
end

local Objects = {}
J.Objects = Objects
function Objects.equals(a, b)
    if a == b then return true end
    if a == nil or b == nil then return false end
    return J.equals(a, b)
end
function Objects.deepEquals(a, b)
    if a == b then return true end
    if a == nil or b == nil then return false end
    local ma = type(a) == "table" and getmetatable(a)
    if ma and ma.__tag then return Arrays.deepEquals(a, b) end
    return J.equals(a, b)
end
function Objects.hash(arr) return Arrays.hashCode(arr, "L") end
function Objects.hashCode(o)
    if o == nil then return 0 end
    return J.hashCode(o)
end
function Objects.toStringDefault(o, def)
    if o == nil then return def end
    return tostr(o)
end
function Objects.requireNonNull(o, msg)
    if o == nil then throw(J.NullPointerException, msg) end
    return o
end
function Objects.requireNonNullSupplier(o, s)
    if o == nil then throw(J.NullPointerException, s and s() or nil) end
    return o
end
function Objects.requireNonNullElse(o, def)
    if o ~= nil then return o end
    if def == nil then throw(J.NullPointerException, "defaultObj") end
    return def
end
function Objects.requireNonNullElseGet(o, s)
    if o ~= nil then return o end
    return s()
end
function Objects.compare(a, b, cmp)
    if a == b then return 0 end
    return cmp(a, b)
end
function Objects.checkIndex(i, n)
    if i < 0 or i >= n then ioobe(i, n) end
    return i
end

local Comparator = {}
J.Comparator = Comparator
function Comparator.naturalOrder() return natural end
function Comparator.reverseOrder() return function(a, b) return natural(b, a) end end
function Comparator.reversed(c)
    local fn = J.comparatorFn(c)
    return function(a, b) return fn(b, a) end
end
local function key_compare(x, y)
    if type(x) == "number" and type(y) == "number" then
        if x < y then return -1 elseif x > y then return 1 else return 0 end
    end
    return natural(x, y)
end
function Comparator.comparing(key, cmp)
    if key == nil then npe() end
    if cmp then return function(a, b) return cmp(key(a), key(b)) end end
    return function(a, b) return key_compare(key(a), key(b)) end
end
function Comparator.thenComparing(c, other)
    return function(a, b)
        local r = c(a, b)
        if r ~= 0 then return r end
        return other(a, b)
    end
end
function Comparator.thenComparingKey(c, key, cmp)
    return Comparator.thenComparing(c, Comparator.comparing(key, cmp))
end
function Comparator.nullsFirst(c)
    return function(a, b)
        if a == nil then return b == nil and 0 or -1 end
        if b == nil then return 1 end
        return c and c(a, b) or 0
    end
end
function Comparator.nullsLast(c)
    return function(a, b)
        if a == nil then return b == nil and 0 or 1 end
        if b == nil then return -1 end
        return c and c(a, b) or 0
    end
end

local F = {}
J.F = F
F.identity = function(x) return x end
function F.compose(f, g) return function(x) return f(g(x)) end end
function F.andThen(f, g) return function(...) return g(f(...)) end end
function F.andThenRun(f, g)
    return function(...)
        f(...)
        g(...)
    end
end
function F.pand(p, q) return function(...) return p(...) and q(...) end end
function F.por(p, q) return function(...) return p(...) or q(...) end end
function F.pnot(p) return function(...) return not p(...) end end
function F.isEqual(t) return function(x) return Objects.equals(t, x) end end
function F.minBy(c) return function(a, b) if c(a, b) <= 0 then return a end return b end end
function F.maxBy(c) return function(a, b) if c(a, b) >= 0 then return a end return b end end

local StringTokenizer = class("java.util.StringTokenizer", J.Object, { J.Enumeration })
J.StringTokenizer = StringTokenizer
function StringTokenizer.init3(self, str, delim, returnDelims)
    if str == nil then npe() end
    self.str, self.delim, self.ret, self.pos = str, delim or " \t\n\r\f", returnDelims, 1
    return self
end
function StringTokenizer.init(self, str) return StringTokenizer.init3(self, str, nil, false) end
function StringTokenizer.init2(self, str, delim) return StringTokenizer.init3(self, str, delim, false) end
local function is_delim(self, c) return self.delim:find(c, 1, true) ~= nil end
local function skip_delims(self, pos)
    if self.ret then return pos end
    while pos <= #self.str and is_delim(self, self.str:sub(pos, pos)) do pos = pos + 1 end
    return pos
end
local function scan_token(self, pos)
    local start = pos
    while pos <= #self.str and not is_delim(self, self.str:sub(pos, pos)) do pos = pos + 1 end
    if self.ret and start == pos and pos <= #self.str then pos = pos + 1 end
    return pos
end
function StringTokenizer.hasMoreTokens(self) return skip_delims(self, self.pos) <= #self.str end
StringTokenizer.hasMoreElements = StringTokenizer.hasMoreTokens
function StringTokenizer.nextToken(self)
    local start = skip_delims(self, self.pos)
    if start > #self.str then nsee(nil) end
    local stop = scan_token(self, start)
    self.pos = stop
    return self.str:sub(start, stop - 1)
end
StringTokenizer.nextElement = StringTokenizer.nextToken
function StringTokenizer.nextTokenDelim(self, delim)
    self.delim = delim
    return StringTokenizer.nextToken(self)
end
function StringTokenizer.countTokens(self)
    local count, pos = 0, self.pos
    while true do
        pos = skip_delims(self, pos)
        if pos > #self.str then break end
        pos = scan_token(self, pos)
        count = count + 1
    end
    return count
end
finish(StringTokenizer)

local StringJoiner = class("java.util.StringJoiner", J.Object, {})
J.StringJoiner = StringJoiner
function StringJoiner.init(self, delim)
    self.delim, self.prefix, self.suffix, self.parts = tostr(delim), "", "", {}
    return self
end
function StringJoiner.init3(self, delim, prefix, suffix)
    StringJoiner.init(self, delim)
    self.prefix, self.suffix = tostr(prefix), tostr(suffix)
    return self
end
function StringJoiner.add(self, s)
    self.parts[#self.parts + 1] = s
    return self
end
function StringJoiner.toString(self)
    if #self.parts == 0 and self.empty then return self.empty end
    return self.prefix .. concat(self.parts, self.delim) .. self.suffix
end
function StringJoiner.length(self) return #self:toString() end
function StringJoiner.setEmptyValue(self, s)
    self.empty = tostr(s)
    return self
end
function StringJoiner.merge(self, other)
    if #other.parts > 0 then self.parts[#self.parts + 1] = concat(other.parts, other.delim) end
    return self
end
finish(StringJoiner)

local BitSet = class("java.util.BitSet", J.Object, {})
J.BitSet = BitSet
function BitSet.init(self)
    self.bits = {}
    return self
end
BitSet.initCap = BitSet.init
function BitSet.set(self, i) self.bits[i] = true end
function BitSet.setValue(self, i, v) self.bits[i] = v or nil end
function BitSet.clear(self, i) self.bits[i] = nil end
function BitSet.get(self, i) return self.bits[i] == true end
function BitSet.flip(self, i) self.bits[i] = not self.bits[i] or nil end
local function bit_indices(self)
    local idx = {}
    for i in pairs(self.bits) do idx[#idx + 1] = i end
    table.sort(idx)
    return idx
end
function BitSet.cardinality(self) return #bit_indices(self) end
function BitSet.length(self)
    local idx = bit_indices(self)
    return #idx == 0 and 0 or idx[#idx] + 1
end
function BitSet.size(self) return math.max(64, math.ceil(self:length() / 64) * 64) end
function BitSet.isEmpty(self) return next(self.bits) == nil end
function BitSet.nextSetBit(self, from)
    for _, i in ipairs(bit_indices(self)) do
        if i >= from then return i end
    end
    return -1
end
function BitSet.nextClearBit(self, from)
    local i = from
    while self.bits[i] do i = i + 1 end
    return i
end
function BitSet.and_(self, o)
    for i in pairs(self.bits) do
        if not o.bits[i] then self.bits[i] = nil end
    end
end
function BitSet.or_(self, o)
    for i in pairs(o.bits) do self.bits[i] = true end
end
function BitSet.xor(self, o)
    for i in pairs(o.bits) do self.bits[i] = not self.bits[i] or nil end
end
function BitSet.stream(self)
    local idx = bit_indices(self)
    local t = { n = #idx }
    for k, i in ipairs(idx) do t[k - 1] = i end
    return J.Stream.of(t)
end
function BitSet.toString(self)
    local parts = {}
    for k, i in ipairs(bit_indices(self)) do parts[k] = tostring(i) end
    return "{" .. concat(parts, ", ") .. "}"
end
finish(BitSet)

local UUID = class("java.util.UUID", J.Object, { J.Comparable })
J.UUID = UUID
function UUID.randomUUID()
    local hex = "0123456789abcdef"
    local parts = {}
    for i = 1, 32 do
        local d = math.random(0, 15)
        if i == 13 then d = 4 end
        if i == 17 then d = 8 + d % 4 end
        parts[i] = hex:sub(d + 1, d + 1)
    end
    local s = concat(parts)
    return setmetatable({ s = s:sub(1, 8) .. "-" .. s:sub(9, 12) .. "-" .. s:sub(13, 16) .. "-" .. s:sub(17, 20) .. "-" .. s:sub(21) }, UUID)
end
function UUID.toString(self) return self.s end
function UUID.compareTo(a, b) return J.stringCompare(a.s, b.s) end
finish(UUID)

J.Locale = {}
J.AbstractSet = Coll
J.Timer = finish(class("java.util.Timer", J.Object, {}))

return J
