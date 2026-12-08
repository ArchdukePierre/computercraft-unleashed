-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The fast parts of Python's collections module: deque and the field getters
of named tuples.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local Exc, throw = py.Exc, py.throw
    local def, builtin = py.def, py.builtin
    local K = py.K
    local None = py.None
    local setmetatable, getmetatable, type = setmetatable, getmetatable, type
    local intval, repr = py.intval, py.repr
    local BEQ = P.BEQ
    local tconcat = table.concat

    local DequeType = py.builtin_class("deque", nil, "object")
    DequeType[K.MOD] = "collections"

    local function Q(self) return self[1] end
    local function qlen(q) return q.t - q.h + 1 end

    local function push_right(q, v)
        q.t = q.t + 1
        q[q.t] = v
        q.s = q.s + 1
        if q.m and q.t - q.h + 1 > q.m then
            q[q.h] = nil
            q.h = q.h + 1
        end
    end
    local function push_left(q, v)
        q.h = q.h - 1
        q[q.h] = v
        q.s = q.s + 1
        if q.m and q.t - q.h + 1 > q.m then
            q[q.t] = nil
            q.t = q.t - 1
        end
    end

    local function new_deque(cls)
        return setmetatable({ { h = 1, t = 0, s = 0 } }, cls or DequeType)
    end

    local function index(q, i)
        local n = qlen(q)
        local idx = intval(i)
        if idx == nil then
            throw(Exc.TypeError, "sequence index must be integer, not '%s'", py.type_name(i))
        end
        if type(idx) ~= "number" then throw(Exc.IndexError, "deque index out of range") end
        if idx < 0 then idx = idx + n end
        if idx < 0 or idx >= n then throw(Exc.IndexError, "deque index out of range") end
        return q.h + idx
    end

    local function extend(self, iterable)
        local q = Q(self)
        if iterable == self then iterable = py.list_of((py.to_array(self))) end
        for _, v in py.iterate(iterable) do push_right(q, v) end
    end

    def(DequeType, "__new__", function(cls) return new_deque(cls) end, { args = { "cls" }, vararg = "args", kwarg = "kwargs", static = true })
    def(DequeType, "__init__", function(self, iterable, maxlen)
        local kw = py.take_kw()
        if kw then
            if kw.iterable ~= nil then iterable = kw.iterable end
            if kw.maxlen ~= nil then maxlen = kw.maxlen end
        end
        local q = Q(self)
        for i = q.h, q.t do q[i] = nil end
        q.h, q.t = 1, 0
        if maxlen ~= nil and maxlen ~= None then
            local m = intval(maxlen)
            if m == nil then throw(Exc.TypeError, "an integer is required") end
            if m < 0 then throw(Exc.ValueError, "maxlen must be non-negative") end
            q.m = m
        else
            q.m = nil
        end
        if iterable ~= nil then extend(self, iterable) end
        return None
    end, { args = { "self", "iterable", "maxlen" }, ndefaults = 2, kwonly = {}, kwarg = "kw" })

    def(DequeType, "append", function(self, v) push_right(Q(self), v) return None end)
    def(DequeType, "appendleft", function(self, v) push_left(Q(self), v) return None end)
    def(DequeType, "pop", function(self)
        local q = Q(self)
        if q.t < q.h then throw(Exc.IndexError, "pop from an empty deque") end
        local v = q[q.t]
        q[q.t] = nil
        q.t = q.t - 1
        q.s = q.s + 1
        return v
    end)
    def(DequeType, "popleft", function(self)
        local q = Q(self)
        if q.t < q.h then throw(Exc.IndexError, "pop from an empty deque") end
        local v = q[q.h]
        q[q.h] = nil
        q.h = q.h + 1
        q.s = q.s + 1
        return v
    end)
    def(DequeType, "extend", function(self, iterable) extend(self, iterable) return None end)
    def(DequeType, "extendleft", function(self, iterable)
        local q = Q(self)
        if iterable == self then iterable = py.list_of((py.to_array(self))) end
        for _, v in py.iterate(iterable) do push_left(q, v) end
        return None
    end)
    def(DequeType, "clear", function(self)
        local q = Q(self)
        for i = q.h, q.t do q[i] = nil end
        q.h, q.t = 1, 0
        q.s = q.s + 1
        return None
    end)
    local function items(self)
        local q = Q(self)
        local out = {}
        for i = q.h, q.t do out[#out + 1] = q[i] end
        return out
    end
    local function from_items(cls, arr, maxlen)
        local d = new_deque(cls)
        local q = Q(d)
        q.m = maxlen
        for i = 1, #arr do push_right(q, arr[i]) end
        return d
    end
    def(DequeType, "copy", function(self)
        local c = getmetatable(self)
        if c == DequeType then return from_items(DequeType, items(self), Q(self).m) end
        local m = Q(self).m
        if m then return P.CALLKW(c, { "maxlen" }, self, m) end
        return c(self)
    end)
    def(DequeType, "__copy__", DequeType[K.DICT].copy)
    def(DequeType, "count", function(self, x)
        local q = Q(self)
        local s = q.s
        local n = 0
        for i = q.h, q.t do
            local v = q[i]
            if v == x or BEQ(v, x) then n = n + 1 end
            if q.s ~= s then throw(Exc.RuntimeError, "deque mutated during iteration") end
        end
        return n
    end)
    def(DequeType, "index", function(self, x, start, stop)
        local q = Q(self)
        local n = qlen(q)
        local a = start == nil and 0 or intval(start)
        local b = stop == nil and n or intval(stop)
        if a < 0 then a = a + n if a < 0 then a = 0 end end
        if b < 0 then b = b + n if b < 0 then b = 0 end end
        if b > n then b = n end
        local s = q.s
        for i = a, b - 1 do
            local v = q[q.h + i]
            if v == x or BEQ(v, x) then return i end
            if q.s ~= s then throw(Exc.RuntimeError, "deque mutated during iteration") end
        end
        throw(Exc.ValueError, "%s is not in deque", repr(x))
    end, { args = { "self", "x", "start", "stop" }, ndefaults = 2 })
    def(DequeType, "insert", function(self, i, x)
        local q = Q(self)
        local n = qlen(q)
        if q.m and n >= q.m then throw(Exc.IndexError, "deque already at its maximum size") end
        local idx = intval(i)
        if idx < 0 then idx = idx + n if idx < 0 then idx = 0 end end
        if idx > n then idx = n end
        local arr = items(self)
        table.insert(arr, idx + 1, x)
        for k = q.h, q.t do q[k] = nil end
        q.h, q.t = 1, #arr
        for k = 1, #arr do q[k] = arr[k] end
        q.s = q.s + 1
        return None
    end)
    def(DequeType, "remove", function(self, x)
        local q = Q(self)
        for i = q.h, q.t do
            local v = q[i]
            if v == x or BEQ(v, x) then
                for k = i, q.t - 1 do q[k] = q[k + 1] end
                q[q.t] = nil
                q.t = q.t - 1
                q.s = q.s + 1
                return None
            end
        end
        throw(Exc.ValueError, "%s is not in deque", repr(x))
    end)
    def(DequeType, "reverse", function(self)
        local q = Q(self)
        local i, j = q.h, q.t
        while i < j do
            q[i], q[j] = q[j], q[i]
            i, j = i + 1, j - 1
        end
        q.s = q.s + 1
        return None
    end)
    def(DequeType, "rotate", function(self, n)
        local q = Q(self)
        local len = qlen(q)
        if len <= 1 then return None end
        local k = n == nil and 1 or intval(n)
        k = k % len
        if k == 0 then return None end
        for _ = 1, k do
            local v = q[q.t]
            q[q.t] = nil
            q.t = q.t - 1
            q.h = q.h - 1
            q[q.h] = v
        end
        q.s = q.s + 1
        return None
    end, { args = { "self", "n" }, ndefaults = 1 })
    def(DequeType, "maxlen", py.getset("maxlen", function(self)
        local m = Q(self).m
        if m == nil then return None end
        return m
    end))
    def(DequeType, "__len__", function(self) return qlen(Q(self)) end)
    def(DequeType, "__bool__", function(self) local q = Q(self) return q.t >= q.h end)
    def(DequeType, "__getitem__", function(self, i)
        local q = Q(self)
        if getmetatable(i) == py.slice then throw(Exc.TypeError, "sequence index must be integer, not 'slice'") end
        return q[index(q, i)]
    end)
    def(DequeType, "__setitem__", function(self, i, v)
        local q = Q(self)
        q[index(q, i)] = v
        return None
    end)
    def(DequeType, "__delitem__", function(self, i)
        local q = Q(self)
        local at = index(q, i)
        for k = at, q.t - 1 do q[k] = q[k + 1] end
        q[q.t] = nil
        q.t = q.t - 1
        q.s = q.s + 1
        return None
    end)
    def(DequeType, "__contains__", function(self, x)
        local q = Q(self)
        local s = q.s
        for i = q.h, q.t do
            local v = q[i]
            if v == x or BEQ(v, x) then return true end
            if q.s ~= s then throw(Exc.RuntimeError, "deque mutated during iteration") end
        end
        return false
    end)
    local DequeIter = py.builtin_class("_collections._deque_iterator", nil, "object")
    DequeIter[K.NAME] = "_deque_iterator"
    py.iterclasses[DequeIter] = true
    def(DequeIter, "__iter__", function(self) return self end)
    def(DequeIter, "__next__", function(self)
        local v = self.f()
        if v == nil then throw(Exc.StopIteration) end
        return v
    end)
    py.refresh(DequeIter)
    local function iter_of(self, reverse)
        local q = Q(self)
        local s = q.s
        local n = qlen(q)
        local k = 0
        local function f()
            if q.s ~= s then
                s = q.s
                throw(Exc.RuntimeError, "deque mutated during iteration")
            end
            if k >= n then return nil end
            k = k + 1
            if reverse then return q[q.t - k + 1] end
            return q[q.h + k - 1]
        end
        return setmetatable({ f = f }, DequeIter)
    end
    def(DequeType, "__iter__", function(self) return iter_of(self, false) end)
    def(DequeType, "__reversed__", function(self) return iter_of(self, true) end)
    def(DequeType, "__repr__", function(self)
        local name = getmetatable(self)[K.NAME]
        if py.repr_guard(self) then return "[...]" end
        local ok, parts = pcall(function()
            local out = {}
            for _, v in ipairs(items(self)) do out[#out + 1] = repr(v) end
            return out
        end)
        py.repr_unguard(self)
        if not ok then error(parts, 0) end
        local body = "[" .. tconcat(parts, ", ") .. "]"
        local m = Q(self).m
        if m then return name .. "(" .. body .. ", maxlen=" .. m .. ")" end
        return name .. "(" .. body .. ")"
    end)
    local function cmp(op)
        return function(self, other)
            if not py.isinstance(other, DequeType) then return py.NotImplemented end
            return op(py.list_of(items(self)), py.list_of(items(other)))
        end
    end
    def(DequeType, "__eq__", cmp(P.EQ))
    def(DequeType, "__ne__", cmp(P.NE))
    def(DequeType, "__lt__", cmp(P.LT))
    def(DequeType, "__le__", cmp(P.LE))
    def(DequeType, "__gt__", cmp(P.GT))
    def(DequeType, "__ge__", cmp(P.GE))
    def(DequeType, "__hash__", None)
    def(DequeType, "__add__", function(self, other)
        if not py.isinstance(other, DequeType) then
            throw(Exc.TypeError, "can only concatenate deque (not \"%s\") to deque", py.type_name(other))
        end
        local arr = items(self)
        for _, v in ipairs(items(other)) do arr[#arr + 1] = v end
        return from_items(getmetatable(self), arr, Q(self).m)
    end)
    def(DequeType, "__iadd__", function(self, other) extend(self, other) return self end)
    def(DequeType, "__mul__", function(self, n)
        local arr = items(self)
        local out = {}
        for _ = 1, intval(n) do for i = 1, #arr do out[#out + 1] = arr[i] end end
        return from_items(getmetatable(self), out, Q(self).m)
    end)
    def(DequeType, "__rmul__", DequeType[K.DICT].__mul__)
    def(DequeType, "__imul__", function(self, n)
        local arr = items(self)
        local q = Q(self)
        for i = q.h, q.t do q[i] = nil end
        q.h, q.t = 1, 0
        for _ = 1, intval(n) do for i = 1, #arr do push_right(q, arr[i]) end end
        return self
    end)
    def(DequeType, "__class_getitem__", py.make_classmethod(builtin("__class_getitem__", function(cls) return cls end)))
    py.refresh(DequeType)

    local function tuplegetter(i, doc)
        local idx = intval(i) + 1
        local g = py.getset("field", function(o) return o[idx] end, function()
            throw(Exc.AttributeError, "can't set attribute")
        end)
        rawset(g, "__doc__", doc)
        return g
    end

    local function count_elements(mapping, iterable)
        local get = py.getattr(mapping, "get")
        for _, v in py.iterate(iterable) do
            py.setitem(mapping, v, P.ADD(get(v, 0), 1))
        end
        return None
    end

    local M = {
        deque = DequeType,
        _tuplegetter = builtin("_tuplegetter", tuplegetter),
        _count_elements = builtin("_count_elements", count_elements),
    }
    return py.lua_module("_collections", M)
end
