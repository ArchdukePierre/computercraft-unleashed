-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The fast parts of Python's functools module: reduce, cmp_to_key and the
lru_cache wrapper (which, like CPython's, adds no Python frame).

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
    local None = py.None
    local select, setmetatable, getmetatable, type = select, setmetatable, getmetatable, type
    local tuple_of = py.tuple_of
    local dict_new, dict_get, dict_set, dict_del, dict_len = py.dict_new, py.dict_get, py.dict_set, py.dict_del, py.dict_len
    local tunpack = table.unpack

    local M = {}

    M.reduce = builtin("reduce", function(fn, iterable, ...)
        local hasInitial = select("#", ...) > 0
        local acc = ...
        local nextf = py.get_next(py.getiter(iterable))
        if not hasInitial then
            acc = nextf()
            if acc == nil then throw(Exc.TypeError, "reduce() of empty iterable with no initial value") end
        end
        while true do
            local v = nextf()
            if v == nil then break end
            acc = fn(acc, v)
        end
        return acc
    end, { args = { "function", "iterable" }, vararg = "initial" })

    local KeyType = py.builtin_class("KeyWrapper", nil, "object")
    KeyType[py.K.MOD] = "functools"
    local function cmp_of(a, b)
        if getmetatable(b) ~= KeyType then throw(Exc.TypeError, "other argument must be K instance") end
        local r = a.cmp(a.obj, b.obj)
        return r
    end
    def(KeyType, "__lt__", function(a, b) return P.LT(cmp_of(a, b), 0) end)
    def(KeyType, "__gt__", function(a, b) return P.GT(cmp_of(a, b), 0) end)
    def(KeyType, "__le__", function(a, b) return P.LE(cmp_of(a, b), 0) end)
    def(KeyType, "__ge__", function(a, b) return P.GE(cmp_of(a, b), 0) end)
    def(KeyType, "__eq__", function(a, b) return P.EQ(cmp_of(a, b), 0) end)
    def(KeyType, "__hash__", None)
    def(KeyType, "__call__", function(self, obj) return setmetatable({ obj = obj, cmp = self.cmp }, KeyType) end)
    def(KeyType, "obj", py.getset("obj", function(self) return self.obj end))
    py.refresh(KeyType)
    M.cmp_to_key = builtin("cmp_to_key", function(mycmp)
        return setmetatable({ cmp = mycmp }, KeyType)
    end, { args = { "mycmp" } })

    local KWMARK = {}
    local function make_key(typed, args, n, kw)
        if n == 1 and not kw and not typed then
            local a = args[1]
            local t = type(a)
            if t == "string" or (t == "number" and a % 1 == 0) then return a end
        end
        local key = {}
        for i = 1, n do key[i] = args[i] end
        if kw then
            key[#key + 1] = KWMARK
            local order = kw[0]
            for i = 1, #order do
                key[#key + 1] = order[i]
                key[#key + 1] = kw[order[i]]
            end
        end
        if typed then
            for i = 1, n do key[#key + 1] = py.typeof(args[i]) end
            if kw then
                local order = kw[0]
                for i = 1, #order do key[#key + 1] = py.typeof(kw[order[i]]) end
            end
        end
        return tuple_of(key)
    end
    py.KWMARK = KWMARK

    M._lru_cache_wrapper = builtin("_lru_cache_wrapper", function(fn, maxsize, typed, cacheinfo)
        local cache = dict_new()
        local hits, misses = 0, 0
        local limit = (maxsize ~= None) and py.intval(maxsize) or nil
        if limit and limit < 0 then limit = 0 end
        local istyped = py.truth(typed)
        local R = py.R
        local function done(d, ...)
            R[1] = d + 1
            return ...
        end
        local function call(args, n, kw)
            local d = R[1] - 1
            R[1] = d
            if d < 0 then P.RECERR0() end
            if kw then return done(d, py.call_dict(fn, args, n, kw)) end
            return done(d, fn(tunpack(args, 1, n)))
        end
        local wrapper = function(...)
            local kw = py.take_kw()
            if kw and not kw[0][1] then kw = nil end
            local n = select("#", ...)
            local args = { ... }
            if limit == 0 then
                misses = misses + 1
                return call(args, n, kw)
            end
            local key = make_key(istyped, args, n, kw)
            local v = dict_get(cache, key)
            if v ~= nil then
                hits = hits + 1
                if limit then
                    dict_del(cache, key)
                    dict_set(cache, key, v)
                end
                return v
            end
            misses = misses + 1
            local result = call(args, n, kw)
            if dict_get(cache, key) == nil then
                dict_set(cache, key, result)
                if limit and dict_len(cache) > limit then
                    local oldest = py.dict_iter_kv(cache)()
                    dict_del(cache, oldest)
                end
            end
            return result
        end
        builtin("wrapper", wrapper, { args = {}, vararg = "args", kwarg = "kwds" })
        local fa = {}
        py.func_attrs[wrapper] = fa
        fa.cache_info = builtin("cache_info", function()
            return cacheinfo(hits, misses, limit == nil and None or limit, dict_len(cache))
        end)
        fa.cache_clear = builtin("cache_clear", function()
            py.dict_clear(cache)
            hits, misses = 0, 0
            return None
        end)
        return wrapper
    end)

    return py.lua_module("_functools", M)
end
