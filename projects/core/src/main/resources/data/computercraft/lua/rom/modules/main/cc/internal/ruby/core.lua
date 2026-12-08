-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The core of the Ruby runtime: objects, classes and modules, method lookup,
constants, exceptions, Kernel, and running a program.

Objects are tables whose metatable belongs to their class. A metatable's
`__index` is the class's public method cache; the cache's own `__index` looks
methods up through the ancestors and remembers them. Any change to methods or
modules clears every cache.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, rawget, rawset, select, error, next, tostring, tonumber, pcall, xpcall =
        type, getmetatable, setmetatable, rawget, rawset, select, error, next, tostring, tonumber, pcall, xpcall
    local floor = math.floor
    local ssub, sbyte, sfind, smatch, sgsub = string.sub, string.byte, string.find, string.match, string.gsub
    local tconcat, tunpack = table.concat, table.unpack

    local M = {}
    R.M = M
    R.NONE = setmetatable({}, { __tostring = function() return "NONE" end })
    local NONE = R.NONE

    local ids = setmetatable({}, { __mode = "k" })
    local sym_ids = {}
    local id_counter = 1

    local function object_id(x)
        local t = type(x)
        if t == "number" then return 2 * x + 1 end
        if x == nil then return 8 end
        if x == true then return 20 end
        if x == false then return 0 end
        if t == "string" then
            local id = sym_ids[x]
            if not id then
                id_counter = id_counter + 1
                id = id_counter * 8 + 12
                sym_ids[x] = id
            end
            return id
        end
        local id = ids[x]
        if not id then
            id_counter = id_counter + 1
            id = id_counter * 8
            ids[x] = id
        end
        return id
    end
    R.object_id = object_id

    local HEX = "0123456789abcdef"
    local function address(x)
        local n = 0x7f3a2c000000 + object_id(x) * 8
        local digits = {}
        for i = 16, 1, -1 do
            local d = n % 16
            digits[i] = ssub(HEX, d + 1, d + 1)
            n = (n - d) / 16
        end
        return "0x" .. tconcat(digits)
    end
    R.address = address

    local dirty = {}
    local all_modules = setmetatable({}, { __mode = "k" })

    local function invalidate()
        for cache in next, dirty do
            for k in next, cache do
                if k ~= "#all" then cache[k] = nil end
            end
            dirty[cache] = nil
        end
    end
    R.invalidate = invalidate

    local function invalidate_ancestors()
        for mod in next, all_modules do mod["#anc"] = nil end
        invalidate()
    end

    local function raw_module(name, isclass, super)
        local mod = {
            ["#m"] = {}, ["#vis"] = {}, ["#k"] = {}, ["#kord"] = {}, ["#cv"] = {}, ["#inc"] = {}, ["#pre"] = {},
            ["#name"] = name, ["#super"] = super, ["#isclass"] = isclass or nil,
        }
        all_modules[mod] = true
        return mod
    end

    local function module_chain(mod, out)
        local pre = mod["#pre"]
        for i = #pre, 1, -1 do module_chain(pre[i], out) end
        out[#out + 1] = mod
        local inc = mod["#inc"]
        for i = #inc, 1, -1 do module_chain(inc[i], out) end
    end

    local function ancestors(cls)
        local cached = cls["#anc"]
        if cached then return cached end
        local flat = {}
        local c = cls
        while c do
            module_chain(c, flat)
            c = c["#super"]
        end
        local seen, rev = {}, {}
        for i = #flat, 1, -1 do
            local m = flat[i]
            if not seen[m] then
                seen[m] = true
                rev[#rev + 1] = m
            end
        end
        local result = {}
        for i = #rev, 1, -1 do result[#result + 1] = rev[i] end
        cls["#anc"] = result
        return result
    end
    R.ancestors = ancestors

    local function find(cls, name)
        local anc = cls["#anc"] or ancestors(cls)
        for i = 1, #anc do
            local mod = anc[i]
            local f = mod["#m"][name]
            if f ~= nil then
                if f == false then return nil end
                return f, mod
            end
        end
        return nil
    end
    R.find = find

    local function truthy(x) return x ~= nil and x ~= false end

    local function send1(recv, name, value)
        local f = (M[type(recv)] or recv)[name] or R.miss(recv, name)
        return f(recv, nil, 1, value)
    end

    local FloatMT
    local MM = {}
    MM.__add = function(a, b) return send1(a, "+", b) end
    MM.__sub = function(a, b) return send1(a, "-", b) end
    MM.__mul = function(a, b) return send1(a, "*", b) end
    MM.__mod = function(a, b) return send1(a, "%", b) end
    MM.__div = function(a, b) return send1(a, "/", b) end
    MM.__pow = function(a, b) return send1(a, "**", b) end
    MM.__unm = function(a)
        local f = (M[type(a)] or a)["-@"] or R.miss(a, "-@")
        return f(a, nil, 0)
    end
    MM.__lt = function(a, b)
        if type(a) == "number" and type(b) == "table" and getmetatable(b) ~= FloatMT then
            return truthy(send1(b, ">", a))
        end
        return truthy(send1(a, "<", b))
    end
    MM.__le = function(a, b)
        if type(a) == "number" and type(b) == "table" and getmetatable(b) ~= FloatMT then
            return truthy(send1(b, ">=", a))
        end
        return truthy(send1(a, "<=", b))
    end
    MM.__eq = function(a, b) return truthy(send1(a, "==", b)) end
    MM.__tostring = function(a) return R.tos(a) end
    MM.__concat = function(a, b)
        return R.tos(a) .. R.tos(b)
    end
    R.MM = MM

    local function lookup_cache(cls, private)
        local misses = {}
        return function(t, name)
            if type(name) ~= "string" or misses[name] then return nil end
            local c = sbyte(name, 1)
            if c == 64 or c == 35 or c == nil then return nil end
            local f, owner = find(cls, name)
            if f then
                if not private and owner["#vis"][name] == "private" then f = false end
                rawset(t, name, f)
                dirty[t] = true
            else
                misses[name] = true
                dirty[misses] = true
            end
            return f
        end
    end

    local function instance_mt(cls)
        local mt = cls["#mt"]
        if mt then return mt end
        local all, pub = {}, {}
        setmetatable(all, { __index = lookup_cache(cls, true) })
        setmetatable(pub, { __index = lookup_cache(cls, false) })
        rawset(pub, "#all", all)
        mt = { __index = pub, class = cls }
        for k, v in next, MM do mt[k] = v end
        cls["#mt"] = mt
        return mt
    end
    R.instance_mt = instance_mt

    local Class, Module
    local meta_mt = nil

    local function metaclass(mod)
        local meta = rawget(mod, "#meta")
        if meta then return meta end
        local super
        if mod["#isclass"] then
            local s = mod["#super"]
            super = s and metaclass(s) or Class
        else
            super = Module
        end
        meta = raw_module(nil, true, super)
        meta["#sing"] = true
        meta["#attached"] = mod
        if meta_mt == nil then
            meta_mt = {}
            for k, v in next, instance_mt(Class) do meta_mt[k] = v end
            meta_mt.__eq = nil
        end
        setmetatable(meta, meta_mt)
        rawset(mod, "#meta", meta)
        local mt = instance_mt(meta)
        mt.__eq = nil
        setmetatable(mod, mt)
        return meta
    end
    R.metaclass = metaclass

    local BasicObject = raw_module("BasicObject", true, nil)
    local Object = raw_module("Object", true, BasicObject)
    Module = raw_module("Module", true, Object)
    Class = raw_module("Class", true, Module)
    local Kernel = raw_module("Kernel", false, nil)
    Object["#inc"][1] = Kernel
    for _, c in next, { BasicObject, Object, Module, Class, Kernel } do
        if c["#isclass"] then instance_mt(c) end
    end
    for _, c in next, { BasicObject, Object, Module, Class, Kernel } do metaclass(c) end
    R.BasicObject, R.Object, R.Module, R.Class, R.Kernel = BasicObject, Object, Module, Class, Kernel

    local function is_module(x)
        return type(x) == "table" and rawget(x, "#m") ~= nil
    end
    R.is_module = is_module

    local function is_class(x)
        return type(x) == "table" and rawget(x, "#m") ~= nil and rawget(x, "#isclass") == true
    end
    R.is_class = is_class

    local function fields(obj)
        local mt = getmetatable(obj)
        if mt and mt.frozen then return mt.__index end
        return obj
    end
    R.fields = fields

    local LuaTable, LuaFunction, NilClass, TrueClass, FalseClass, Integer, Symbol

    local function class_of(x)
        local t = type(x)
        if t == "table" then
            local mt = getmetatable(x)
            local c = mt and mt.class
            if c then return c end
            return LuaTable
        elseif t == "number" then
            return Integer
        elseif t == "string" then
            return Symbol
        elseif t == "nil" then
            return NilClass
        elseif t == "boolean" then
            return x and TrueClass or FalseClass
        elseif t == "function" then
            return LuaFunction
        end
        return LuaTable
    end
    R.class_of = class_of

    local function real_class(x)
        local c = class_of(x)
        while c["#sing"] do c = c["#super"] end
        return c
    end
    R.real_class = real_class

    local function new_class(super, name)
        local cls = raw_module(name, true, super)
        cls["#alloc"] = super and super["#alloc"]
        instance_mt(cls)
        metaclass(cls)
        return cls
    end
    R.new_class = new_class

    local function new_module(name)
        local mod = raw_module(name, false, nil)
        metaclass(mod)
        return mod
    end
    R.new_module = new_module

    local function module_name(mod)
        local name = rawget(mod, "#name")
        if name then return name end
        if mod["#sing"] then
            local attached = mod["#attached"]
            if is_module(attached) then return "#<Class:" .. module_name(attached) .. ">" end
            return "#<Class:" .. R.default_inspect(attached) .. ">"
        end
        return "#<" .. (mod["#isclass"] and "Class" or "Module") .. ":" .. address(mod) .. ">"
    end
    R.module_name = module_name

    local crefs = setmetatable({}, { __mode = "k" })

    local function clear_const_caches()
        for cache in next, crefs do
            for k in next, cache do cache[k] = nil end
        end
    end
    R.clear_const_caches = clear_const_caches

    local function set_const(mod, name, value)
        local k = mod["#k"]
        if k[name] == nil then
            local order = mod["#kord"]
            order[#order + 1] = name
        end
        k[name] = value
        if is_module(value) and rawget(value, "#name") == nil then
            if mod == Object then
                value["#name"] = name
            else
                value["#name"] = module_name(mod) .. "::" .. name
            end
        end
        clear_const_caches()
        return value
    end
    R.set_const = set_const

    local function defclass(name, super, ns)
        local cls = new_class(super, nil)
        set_const(ns or Object, name, cls)
        return cls
    end
    R.defclass = defclass

    local function defmodule(name, ns)
        local mod = new_module(nil)
        set_const(ns or Object, name, mod)
        return mod
    end
    R.defmodule = defmodule

    set_const(Object, "BasicObject", BasicObject)
    set_const(Object, "Object", Object)
    set_const(Object, "Module", Module)
    set_const(Object, "Class", Class)
    set_const(Object, "Kernel", Kernel)

    local Comparable = defmodule("Comparable")
    local Enumerable = defmodule("Enumerable")
    R.Comparable, R.Enumerable = Comparable, Enumerable

    NilClass = defclass("NilClass", Object)
    TrueClass = defclass("TrueClass", Object)
    FalseClass = defclass("FalseClass", Object)
    local Numeric = defclass("Numeric", Object)
    Numeric["#inc"][1] = Comparable
    Integer = defclass("Integer", Numeric)
    local Float = defclass("Float", Numeric)
    FloatMT = instance_mt(Float)
    R.FloatMT = FloatMT
    local String = defclass("String", Object)
    String["#inc"][1] = Comparable
    Symbol = defclass("Symbol", Object)
    Symbol["#inc"][1] = Comparable
    local Array = defclass("Array", Object)
    Array["#inc"][1] = Enumerable
    local Hash = defclass("Hash", Object)
    Hash["#inc"][1] = Enumerable
    local Range = defclass("Range", Object)
    Range["#inc"][1] = Enumerable
    local Proc = defclass("Proc", Object)
    local Method = defclass("Method", Object)
    local UnboundMethod = defclass("UnboundMethod", Object)
    LuaTable = defclass("LuaTable", Object)
    LuaFunction = defclass("LuaFunction", Object)
    R.NilClass, R.TrueClass, R.FalseClass, R.Numeric, R.Integer, R.Float = NilClass, TrueClass, FalseClass, Numeric, Integer, Float
    R.String, R.Symbol, R.Array, R.Hash, R.Range, R.Proc, R.Method = String, Symbol, Array, Hash, Range, Proc, Method
    R.UnboundMethod, R.LuaTable, R.LuaFunction = UnboundMethod, LuaTable, LuaFunction
    R.ArrayMT, R.StringMT, R.HashMT, R.RangeMT, R.ProcMT = instance_mt(Array), instance_mt(String), instance_mt(Hash), instance_mt(Range), instance_mt(Proc)

    M.number = instance_mt(Integer).__index
    M.string = instance_mt(Symbol).__index
    M["nil"] = instance_mt(NilClass).__index
    M["function"] = instance_mt(LuaFunction).__index
    M.thread = instance_mt(LuaTable).__index
    M.userdata = instance_mt(LuaTable).__index

    do
        local function either(ft, ff)
            return function(self, ...)
                if self then return ft(self, ...) end
                return ff(self, ...)
            end
        end

        local function bool_cache(private)
            local cache = {}
            setmetatable(cache, { __index = function(t, name)
                if type(name) ~= "string" then return nil end
                local c = sbyte(name, 1)
                if c == 64 or c == 35 or c == nil then return nil end
                local ft, ot = find(TrueClass, name)
                local ff, of = find(FalseClass, name)
                if not private then
                    if ft and ot["#vis"][name] == "private" then ft = false end
                    if ff and of["#vis"][name] == "private" then ff = false end
                end
                local f
                if ft == ff then
                    f = ft
                elseif ft and ff then
                    f = either(ft, ff)
                else
                    f = false
                end
                if f ~= nil then
                    rawset(t, name, f)
                    dirty[t] = true
                end
                return f
            end, })
            return cache
        end
        local pub = bool_cache(false)
        rawset(pub, "#all", bool_cache(true))
        M.boolean = pub
    end

    local function singleton_class(obj)
        local t = type(obj)
        if obj == nil then return NilClass end
        if obj == true then return TrueClass end
        if obj == false then return FalseClass end
        if t ~= "table" then R.raise(R.TypeError, "can't define singleton") end
        if is_module(obj) then return metaclass(obj) end
        local mt = getmetatable(obj)
        if not mt or not mt.class then R.raise(R.TypeError, "can't define singleton") end
        if mt.frozen then R.raise(R.FrozenError, "can't modify frozen object: " .. R.inspect(obj)) end
        local cls = mt.class
        if cls["#sing"] and cls["#attached"] == obj then return cls end
        local sing = raw_module(nil, true, cls)
        sing["#sing"] = true
        sing["#attached"] = obj
        sing["#alloc"] = cls["#alloc"]
        local smt = instance_mt(sing)
        for k, v in next, mt do
            if smt[k] == nil then smt[k] = v end
        end
        setmetatable(obj, smt)
        return sing
    end
    R.singleton_class = singleton_class

    local function send(recv, name, ...)
        local f = (M[type(recv)] or recv)[name] or R.miss(recv, name)
        return f(recv, nil, select("#", ...), ...)
    end
    R.send = send

    local function send_private(recv, name, blk, ...)
        local f = (M[type(recv)] or recv)["#all"][name] or R.miss(recv, name, 1)
        return f(recv, blk, select("#", ...), ...)
    end
    R.send_private = send_private

    local function send_blk(recv, name, blk, ...)
        local f = (M[type(recv)] or recv)[name] or R.miss(recv, name)
        return f(recv, blk, select("#", ...), ...)
    end
    R.send_blk = send_blk

    R.send1 = send1

    local function responds(x, name, private)
        local f
        if private then
            f = (M[type(x)] or x)["#all"][name]
        else
            f = (M[type(x)] or x)[name]
        end
        if f then return true end
        local rm = find(class_of(x), "respond_to_missing?")
        if rm and rm ~= R.default_respond_to_missing then
            return truthy(rm(x, nil, 2, name, private or false))
        end
        return false
    end
    R.responds = responds

    local function describe(x)
        if x == nil then return "nil" end
        if x == true then return "true" end
        if x == false then return "false" end
        if rawequal(x, R.main_obj) then return "main" end
        if is_module(x) then
            if x["#isclass"] and not x["#sing"] then return "class " .. module_name(x) end
            if x["#sing"] then return module_name(x) end
            return "module " .. module_name(x)
        end
        local c = class_of(x)
        if c["#sing"] then return R.default_inspect(x) end
        return "an instance of " .. module_name(c)
    end
    R.describe = describe

    R.default_respond_to_missing = false
    local default_method_missing

    function R.miss(recv, name, kind)
        local cls = class_of(recv)
        local mm = find(cls, "method_missing")
        if mm and mm ~= default_method_missing then
            return function(self, b, n, ...)
                if n < 0 then return mm(self, b, n - 1, name, ...) end
                return mm(self, b, n + 1, name, ...)
            end
        end
        if kind == nil then
            local f, owner = find(cls, name)
            if f then
                local vis = owner["#vis"][name] or "public"
                return function()
                    R.raise_name(R.NoMethodError, vis .. " method '" .. name .. "' called for " .. describe(recv), recv, name)
                end
            end
        end
        if kind == 2 then
            return function()
                R.raise_name(R.NameError, "undefined local variable or method '" .. name .. "' for " .. describe(recv), recv, name)
            end
        end
        return function()
            R.raise_name(R.NoMethodError, "undefined method '" .. name .. "' for " .. describe(recv), recv, name)
        end
    end

    function R.callv(f, recv, blk, args)
        local n = args.n
        if args.kw then n = -n end
        return f(recv, blk, n, tunpack(args, 1, args.n))
    end

    local SPLAT = {}
    local KWH = {}
    function R.spl(x) return { SPLAT, x } end
    function R.kwh(x) return { KWH, x } end

    function R.va(items)
        local out = { n = 0 }
        local n = 0
        for i = 1, items.n do
            local item = items[i]
            if type(item) == "table" and getmetatable(item) == nil and item[1] == SPLAT then
                local list = R.to_a(item[2])
                for j = 1, list.n do
                    n = n + 1
                    out[n] = list[j]
                end
            elseif type(item) == "table" and getmetatable(item) == nil and item[1] == KWH then
                local h = item[2]
                if h ~= nil and R.hash_size(h) > 0 then
                    n = n + 1
                    out[n] = R.hash_dup(h)
                    out.kw = true
                end
            else
                n = n + 1
                out[n] = item
            end
        end
        out.n = n
        return out
    end

    function R.arr_splat(items)
        local list = R.va(items)
        list.kw = nil
        return setmetatable(list, R.ArrayMT)
    end

    local function arity_text(min, max)
        if max == nil or max < 0 then return min .. "+" end
        if min == max then return tostring(min) end
        return min .. ".." .. max
    end

    local function argument_error(given, min, max)
        R.raise(R.ArgumentError, "wrong number of arguments (given " .. given .. ", expected " .. arity_text(min, max) .. ")")
    end
    R.argument_error = argument_error

    function R.argc(n, min, max)
        if n < 0 then
            n = -n
            if n >= min and (max < 0 or n <= max) then return n end
        end
        argument_error(n, min, max)
    end

    local function argn(n, min, max)
        if n < 0 then n = -n end
        if n < min or (max and max >= 0 and n > max) then argument_error(n, min, max) end
        return n
    end
    R.argn = argn

    function R.ary(x)
        if type(x) == "table" then
            local mt = getmetatable(x)
            if mt and mt.class and (mt.__index == R.ArrayMT.__index or R.is_array(x)) then return x end
            if mt and mt.class and responds(x, "to_ary", true) then
                local a = send_private(x, "to_ary", nil)
                if R.is_array(a) then return a end
            end
        end
        return nil
    end

    function R.bind(spec, n, ...)
        local npre, nopt, rest, npost, haskw, strict, autosplat = spec[1], spec[2], spec[3], spec[4], spec[5], spec[6], spec[7]
        local args = { ... }
        local kw = nil
        if n < 0 then
            n = -n
            if haskw then
                kw = args[n]
                args[n] = nil
                n = n - 1
            end
        end
        if autosplat and n == 1 then
            local a = R.ary(args[1])
            if a then
                n = a.n
                args = { tunpack(a, 1, n) }
            end
        end
        local required = npre + npost
        if strict then
            if n < required or (not rest and n > required + nopt) then
                if haskw and kw == nil and n > required + nopt and not rest then
                    argument_error(n, required, rest and -1 or required + nopt)
                end
                argument_error(n, required, rest and -1 or required + nopt)
            end
        end
        local out = {}
        local o = 1
        for i = 1, npre do
            out[o] = args[i]
            o = o + 1
        end
        local avail = n - required
        if avail < 0 then avail = 0 end
        local given = avail < nopt and avail or nopt
        for i = 1, nopt do
            if i <= given then
                out[o] = args[npre + i]
            else
                out[o] = nil
            end
            o = o + 1
        end
        if rest then
            local count = n - npre - given - npost
            local list = { n = count > 0 and count or 0 }
            for i = 1, list.n do list[i] = args[npre + given + i] end
            out[o] = setmetatable(list, R.ArrayMT)
            o = o + 1
        end
        local post_start = n - npost
        if post_start < npre + given then post_start = npre + given end
        for i = 1, npost do
            out[o] = args[post_start + i]
            o = o + 1
        end
        out[o] = kw
        return given, tunpack(out, 1, o)
    end

    function R.kwargs(spec, kw)
        local names, required, kwrest, nokw = spec[8], spec[9], spec[10], spec[11]
        local out = {}
        local missing = {}
        local used = {}
        for i = 1, #names do
            local name = names[i]
            local v = NONE
            if kw ~= nil then
                local found = R.hash_get_none(kw, name)
                if found ~= NONE then
                    v = found
                    used[name] = true
                end
            end
            if v == NONE and required[i] then missing[#missing + 1] = ":" .. name end
            out[i] = v
        end
        if #missing > 0 then
            R.raise(R.ArgumentError, (#missing == 1 and "missing keyword: " or "missing keywords: ") .. tconcat(missing, ", "))
        end
        local n = #names
        if kwrest then
            local rest = R.hash_new()
            if kw ~= nil then
                R.hash_each(kw, function(k, v)
                    if not (type(k) == "string" and used[k]) then R.hash_set(rest, k, v) end
                end)
            end
            out[n + 1] = rest
            n = n + 1
        elseif kw ~= nil then
            local unknown = {}
            R.hash_each(kw, function(k)
                if not (type(k) == "string" and used[k]) then unknown[#unknown + 1] = R.inspect(k) end
            end)
            if #unknown > 0 then
                if nokw and #names == 0 then
                    R.raise(R.ArgumentError, "no keywords accepted")
                end
                R.raise(R.ArgumentError, (#unknown == 1 and "unknown keyword: " or "unknown keywords: ") .. tconcat(unknown, ", "))
            end
        end
        return tunpack(out, 1, n)
    end

    function R.hash_merge_kw(h, rest)
        local out = R.hash_dup(h)
        if rest ~= nil then R.hash_each(rest, function(k, v) R.hash_set(out, k, v) end) end
        return out
    end

    local fn_info = setmetatable({}, { __mode = "k" })
    R.fn_info = fn_info

    local ALWAYS_PRIVATE = {
        initialize = true, initialize_copy = true, initialize_clone = true, initialize_dup = true,
        ["respond_to_missing?"] = true,
    }

    local function add_method(target, name, fn, vis)
        target["#m"][name] = fn
        if vis == "public" then vis = nil end
        target["#vis"][name] = vis
        invalidate()
    end
    R.add_method = add_method

    function R.def(target, name, fn, arity)
        if not is_module(target) then target = singleton_class(target) end
        local vis = target["#defvis"]
        if ALWAYS_PRIVATE[name] then vis = "private" end
        fn_info[fn] = { name = name, owner = target, arity = arity }
        add_method(target, name, fn, vis)
        if target["#modfunc"] then
            local meta = metaclass(target)
            add_method(meta, name, fn, nil)
            target["#vis"][name] = "private"
        end
        local hook = find(class_of(target), "method_added")
        if hook and hook ~= R.default_hook then hook(target, nil, 1, name) end
        return name
    end

    function R.defs(obj, name, fn, arity)
        local sing = singleton_class(obj)
        fn_info[fn] = { name = name, owner = sing, arity = arity }
        add_method(sing, name, fn, nil)
        return name
    end

    function R.definee(self)
        if rawequal(self, R.main_obj) then return Object end
        if is_module(self) then return self end
        return real_class(self)
    end

    function R.alias(target, new, old)
        if not is_module(target) then target = singleton_class(target) end
        local f = find(target, old)
        if not f then
            R.raise_name(R.NameError, "undefined method '" .. old .. "' for " .. (target["#isclass"] and "class" or "module") .. " '" .. module_name(target) .. "'", target, old)
        end
        add_method(target, new, f, target["#vis"][old])
        return nil
    end

    function R.undef(target, name)
        if not is_module(target) then target = singleton_class(target) end
        if not find(target, name) then
            R.raise_name(R.NameError, "undefined method '" .. name .. "' for class '" .. module_name(target) .. "'", target, name)
        end
        add_method(target, name, false, nil)
        return nil
    end

    local function defm(cls, name, fn, vis)
        cls["#m"][name] = fn
        if vis then cls["#vis"][name] = vis end
    end
    R.defm = defm

    local function defs(cls, name, fn)
        metaclass(cls)["#m"][name] = fn
    end
    R.defsm = defs

    local function make_cref(cls, parent)
        local cache = {}
        crefs[cache] = true
        return { cls = cls, parent = parent, c = cache }
    end
    R.make_cref = make_cref
    R.topcref = make_cref(Object, nil)

    local function own_const(mod, name)
        return mod["#k"][name]
    end

    local function const_missing(scope, name)
        local hook = find(class_of(scope), "const_missing")
        if hook and hook ~= R.default_const_missing then return hook(scope, nil, 1, name) end
        local full = (scope == Object or scope == nil) and name or (module_name(scope) .. "::" .. name)
        R.raise_name(R.NameError, "uninitialized constant " .. full, scope, name)
    end

    local function const_lookup(cref, name, quiet)
        local c = cref
        while c and c.parent do
            local v = own_const(c.cls, name)
            if v ~= nil then return v end
            c = c.parent
        end
        local cls = cref.cls
        local anc = ancestors(cls)
        for i = 1, #anc do
            local v = own_const(anc[i], name)
            if v ~= nil then return v end
        end
        if not cls["#isclass"] or cls["#sing"] then
            anc = ancestors(Object)
            for i = 1, #anc do
                local v = own_const(anc[i], name)
                if v ~= nil then return v end
            end
        end
        if R.cc_constant then
            local v = R.cc_constant(name)
            if v ~= nil then return v end
        end
        if quiet then return nil end
        return const_missing(cref.cls, name)
    end

    function R.const(cref, name)
        local v = const_lookup(cref, name, false)
        if v ~= nil and v ~= false then cref.c[name] = v end
        return v
    end

    function R.const_or_nil(cref, name)
        return const_lookup(cref, name, true)
    end

    local function const_in(mod, name, quiet)
        if not is_module(mod) then
            if R.cc_const_in then
                local v = R.cc_const_in(mod, name)
                if v ~= nil then return v end
            end
            R.raise(R.TypeError, R.inspect(mod) .. " is not a class/module")
        end
        local anc = ancestors(mod)
        for i = 1, #anc do
            local v = own_const(anc[i], name)
            if v ~= nil then return v end
        end
        if mod == Object and R.cc_constant then
            local v = R.cc_constant(name)
            if v ~= nil then return v end
        end
        if quiet then return nil end
        return const_missing(mod, name)
    end
    R.const_get_in = const_in

    function R.const_in(mod, name) return const_in(mod, name, false) end
    function R.const_in_or_nil(mod, name) return const_in(mod, name, true) end

    function R.const_set(cref, name, value)
        return set_const(cref.cls, name, value)
    end

    function R.const_set_in(mod, name, value)
        if not is_module(mod) then R.raise(R.TypeError, R.inspect(mod) .. " is not a class/module") end
        return set_const(mod, name, value)
    end

    local function run_body(cls, cref, body)
        local saved_vis, saved_mf = rawget(cls, "#defvis"), rawget(cls, "#modfunc")
        cls["#defvis"] = nil
        cls["#modfunc"] = nil
        local result = body(cls, nil, make_cref(cls, cref))
        cls["#defvis"] = saved_vis
        cls["#modfunc"] = saved_mf
        return result
    end

    local function real_class_super(cls)
        local s = cls["#super"]
        while s and s["#sing"] do s = s["#super"] end
        return s
    end

    function R.class(cref, ns, name, super, body)
        local container = ns or cref.cls
        if not is_module(container) then R.raise(R.TypeError, R.inspect(container) .. " is not a class/module") end
        local existing = own_const(container, name)
        local cls
        if existing ~= nil then
            if not is_class(existing) then R.raise(R.TypeError, name .. " is not a class") end
            if super ~= nil and real_class_super(existing) ~= super then
                R.raise(R.TypeError, "superclass mismatch for class " .. name)
            end
            cls = existing
        else
            if super ~= nil and not is_class(super) then
                R.raise(R.TypeError, "superclass must be an instance of Class (given " .. describe(super) .. ")")
            end
            if super ~= nil and super["#sing"] then R.raise(R.TypeError, "can't make subclass of singleton class") end
            if super == Class then R.raise(R.TypeError, "can't make subclass of Class") end
            cls = new_class(super or Object, nil)
            set_const(container, name, cls)
            local parent = super or Object
            local hook = find(class_of(parent), "inherited")
            if hook and hook ~= R.default_hook then hook(parent, nil, 1, cls) end
        end
        return run_body(cls, cref, body)
    end

    function R.module(cref, ns, name, body)
        local container = ns or cref.cls
        if not is_module(container) then R.raise(R.TypeError, R.inspect(container) .. " is not a class/module") end
        local mod = own_const(container, name)
        if mod ~= nil then
            if not is_module(mod) or mod["#isclass"] then R.raise(R.TypeError, name .. " is not a module") end
        else
            mod = new_module(nil)
            set_const(container, name, mod)
        end
        return run_body(mod, cref, body)
    end

    function R.sclass(cref, obj, body)
        local sing = singleton_class(obj)
        return run_body(sing, cref, body)
    end

    local function cvar_base(cref)
        local cls = cref.cls
        while cls["#sing"] do
            local attached = cls["#attached"]
            if is_module(attached) then
                cls = attached
            else
                cls = cls["#super"]
            end
        end
        return cls
    end

    local function cvar_find(cls, name)
        local anc = ancestors(cls)
        for i = 1, #anc do
            local cv = anc[i]["#cv"]
            if cv[name] ~= nil then return cv end
        end
        return nil
    end
    R.cvar_find = cvar_find

    function R.cvget(cref, name)
        local cls = cvar_base(cref)
        local cv = cvar_find(cls, name)
        if not cv then
            R.raise_name(R.NameError, "uninitialized class variable " .. name .. " in " .. module_name(cls), cls, name)
        end
        return cv[name]
    end

    function R.cvget_or_nil(cref, name)
        local cv = cvar_find(cvar_base(cref), name)
        return cv and cv[name]
    end

    function R.cvset(cref, name, value)
        local cls = cvar_base(cref)
        local cv = cvar_find(cls, name) or cls["#cv"]
        cv[name] = value
        return value
    end

    function R.defined_cvar(cref, name)
        if cvar_find(cvar_base(cref), name) then return R.str("class variable") end
        return nil
    end

    local gspecial = {}
    local gvalues = {}
    local galiases = {}
    R.G = setmetatable({}, {
        __index = function(_, name)
            name = galiases[name] or name
            local special = gspecial[name]
            if special then return special.get() end
            return gvalues[name]
        end,
        __newindex = function(_, name, value)
            name = galiases[name] or name
            local special = gspecial[name]
            if special then
                if not special.set then R.raise(R.NameError, "$" .. ssub(name, 2) .. " is a read-only variable") end
                special.set(value)
                return
            end
            gvalues[name] = value
        end,
    })
    R.gspecial = gspecial

    function R.galias(new, old)
        galiases[new] = galiases[old] or old
        return nil
    end

    function R.defined_gvar(name)
        name = galiases[name] or name
        if gspecial[name] or gvalues[name] ~= nil then return R.str("global-variable") end
        return nil
    end

    local function frozen_error(obj)
        R.raise(R.FrozenError, "can't modify frozen " .. module_name(real_class(obj)) .. ": " .. R.inspect(obj))
    end
    R.frozen_error = frozen_error

    local function is_frozen(x)
        if type(x) ~= "table" then return true end
        local mt = getmetatable(x)
        if not mt or not mt.class then return false end
        if mt == FloatMT then return true end
        return mt.frozen == true
    end
    R.is_frozen = is_frozen

    local function freeze(obj)
        if type(obj) ~= "table" then return obj end
        local mt = getmetatable(obj)
        if not mt or not mt.class or mt.frozen or mt == FloatMT then return obj end
        if is_module(obj) then
            obj["#frozen"] = true
            return obj
        end
        if R.is_string(obj) then R.sv(obj) end
        local shadow = {}
        for k, v in next, obj do shadow[k] = v end
        for k in next, shadow do obj[k] = nil end
        setmetatable(shadow, { __index = mt.__index })
        local fmt = {}
        for k, v in next, mt do fmt[k] = v end
        fmt.__index = shadow
        fmt.__newindex = function(t) frozen_error(t) end
        fmt.__pairs = function() return next, shadow, nil end
        fmt.frozen = true
        setmetatable(obj, fmt)
        return obj
    end
    R.freeze = freeze

    local Exception = defclass("Exception", Object)
    R.Exception = Exception
    local function exc_class(name, super, ns)
        local cls = defclass(name, super, ns)
        R[name] = cls
        return cls
    end
    exc_class("NoMemoryError", Exception)
    local ScriptError = exc_class("ScriptError", Exception)
    exc_class("LoadError", ScriptError)
    exc_class("NotImplementedError", ScriptError)
    exc_class("SyntaxError", ScriptError)
    exc_class("SecurityError", Exception)
    local SignalException = exc_class("SignalException", Exception)
    exc_class("Interrupt", SignalException)
    local StandardError = exc_class("StandardError", Exception)
    local ArgumentError = exc_class("ArgumentError", StandardError)
    exc_class("UncaughtThrowError", ArgumentError)
    exc_class("EncodingError", StandardError)
    exc_class("FiberError", StandardError)
    local IOError = exc_class("IOError", StandardError)
    exc_class("EOFError", IOError)
    local IndexError = exc_class("IndexError", StandardError)
    exc_class("KeyError", IndexError)
    local StopIteration = exc_class("StopIteration", IndexError)
    exc_class("ClosedQueueError", StopIteration)
    exc_class("LocalJumpError", StandardError)
    local NameError = exc_class("NameError", StandardError)
    exc_class("NoMethodError", NameError)
    local RangeError = exc_class("RangeError", StandardError)
    exc_class("FloatDomainError", RangeError)
    exc_class("RegexpError", StandardError)
    local RuntimeError = exc_class("RuntimeError", StandardError)
    exc_class("FrozenError", RuntimeError)
    exc_class("SystemCallError", StandardError)
    exc_class("ThreadError", StandardError)
    exc_class("TypeError", StandardError)
    exc_class("ZeroDivisionError", StandardError)
    local NoMatchingPatternError = exc_class("NoMatchingPatternError", StandardError)
    exc_class("NoMatchingPatternKeyError", NoMatchingPatternError)
    exc_class("LuaError", StandardError)
    exc_class("SystemExit", Exception)
    exc_class("SystemStackError", Exception)
    local Errno = defmodule("Errno")
    exc_class("ENOENT", R.SystemCallError, Errno)
    R.Errno = Errno

    local function is_a(x, mod)
        local anc = ancestors(class_of(x))
        for i = 1, #anc do
            if anc[i] == mod then return true end
        end
        return false
    end
    R.is_a = is_a

    local function is_exception(x)
        if type(x) ~= "table" then return false end
        local mt = getmetatable(x)
        return mt ~= nil and mt.class ~= nil and is_a(x, Exception)
    end
    R.is_exception = is_exception

    local chunk_lines, chunk_inline, chunk_ops = {}, {}, {}
    R.chunk_lines = chunk_lines

    function R.lines(chunk, map, ops)
        local list, inline = {}, {}
        for i = 1, #map, 3 do
            local label = map[i + 2]
            if ssub(label, 1, 1) == "~" then
                inline[#inline + 1] = { map[i], map[i + 1], ssub(label, 2) }
            else
                list[#list + 1] = { map[i], map[i + 1], label }
            end
        end
        chunk_lines[chunk] = list
        chunk_inline[chunk] = inline
        chunk_ops[chunk] = ops
    end

    local function ops_on_line(chunk, line)
        local found = {}
        local ops = chunk_ops[chunk]
        if not ops or not line then return found end
        local prefix = line .. " "
        for entry in string.gmatch(ops, "[^\n]+") do
            if ssub(entry, 1, #prefix) == prefix then
                local op, left, right = smatch(entry, "^%d+ (%S+) (%S+) (%S+)$")
                if op then found[#found + 1] = { op, left, right } end
            end
        end
        return found
    end

    local function failed_op(chunk, line, name, comparison)
        local list = ops_on_line(chunk, line)
        local candidates = {}
        for i = 1, #list do
            local e = list[i]
            local is_cmp = e[1] == "<" or e[1] == "<=" or e[1] == ">" or e[1] == ">="
            if is_cmp == comparison then candidates[#candidates + 1] = e end
        end
        if name then
            for i = 1, #candidates do
                if candidates[i][2] == name then return candidates[i][1], "left" end
            end
            for i = 1, #candidates do
                if candidates[i][3] == name then return candidates[i][1], "right" end
            end
        end
        if #candidates == 0 then return nil, nil end
        local op = candidates[1][1]
        local all_numbers = true
        for i = 1, #candidates do
            if candidates[i][1] ~= op then op = nil end
            if candidates[i][2] ~= "#" then all_numbers = false end
        end
        return op, all_numbers and "right" or "left"
    end

    local function short_source(source)
        if ssub(source, 1, 1) == "@" or ssub(source, 1, 1) == "=" then return ssub(source, 2) end
        return source
    end
    R.short_source = short_source

    local function frame_label(source, first, last)
        local list = chunk_lines[source]
        local best
        for i = 1, #list do
            local entry = list[i]
            if entry[1] == first and entry[2] == last then return entry[3], true, first, last end
            if entry[1] <= first and entry[2] >= last and (not best or entry[2] - entry[1] < best[2] - best[1]) then
                best = entry
            end
        end
        if best then return best[3], false, best[1], best[2] end
        return "block", true, first, last
    end

    local function by_size(a, b) return a[2] - a[1] < b[2] - b[1] end

    local function backtrace(level)
        local out = {}
        if not debug or not debug.getinfo then return out end
        local merge
        for l = level, level + 250 do
            local info = debug.getinfo(l, "Sl")
            if not info then break end
            local source, cur = info.source, info.currentline
            if source and chunk_lines[source] and cur and cur > 0 then
                local label, own, first, last
                if info.linedefined == 0 then
                    label, own, first, last = "<main>", true, 1, math.huge
                else
                    label, own, first, last = frame_label(source, info.linedefined, info.lastlinedefined)
                end
                if merge ~= label then
                    local file = short_source(source)
                    local found = {}
                    local inline = chunk_inline[source]
                    for i = 1, #inline do
                        local e = inline[i]
                        if e[1] <= cur and cur <= e[2] and first <= e[1] and e[2] <= last and not (e[1] == first and e[2] == last) then
                            found[#found + 1] = e
                        end
                    end
                    if #found > 1 then table.sort(found, by_size) end
                    for i = 1, #found do
                        out[#out + 1] = file .. ":" .. cur .. ":in '" .. found[i][3] .. "'"
                        cur = found[i][1]
                    end
                    out[#out + 1] = file .. ":" .. cur .. ":in '" .. label .. "'"
                end
                merge = not own and label or nil
            end
        end
        return out
    end
    R.backtrace = backtrace

    local function exc_new(cls, msg)
        local e = setmetatable({}, instance_mt(cls))
        e["#msg"] = msg
        return e
    end
    R.exc_new = exc_new

    local function raise_exc(e, level)
        if rawget(fields(e), "#bt") == nil then
            local bt = backtrace((level or 2) + 1)
            fields(e)["#bt"] = bt
        end
        if rawget(fields(e), "#cause") == nil and R.ei ~= nil and R.ei ~= e then fields(e)["#cause"] = R.ei end
        error(e, 0)
    end
    R.raise_exc = raise_exc

    function R.raise(cls, msg)
        raise_exc(exc_new(cls, msg and R.str(msg) or nil), 2)
    end

    function R.raise_name(cls, msg, recv, name)
        local e = exc_new(cls, R.str(msg))
        e["@name"] = name
        e["@receiver"] = recv
        raise_exc(e, 2)
    end

    local SIGNAL = {}
    R.SIGNAL = SIGNAL

    function R.brk(tag, value)
        error(setmetatable({ tag, value }, SIGNAL), 0)
    end

    function R.brk_orphan()
        R.raise(R.LocalJumpError, "break from proc-closure")
    end

    function R.ret(tag, value)
        error(setmetatable({ tag, value }, SIGNAL), 0)
    end

    function R.catchret(tag, ok, ...)
        if ok then return ... end
        local e = ...
        if type(e) == "table" and getmetatable(e) == SIGNAL and e[1] == tag then return e[2] end
        error(e, 0)
    end

    function R.bad_return()
        R.raise(R.LocalJumpError, "unexpected return")
    end

    function R.redo_block()
        R.raise(R.NotImplementedError, "redo in a block is not supported")
    end

    function R.super_outside()
        R.raise(R.RuntimeError, "super called outside of method")
    end

    local lua_error_class = {
        { "attempt to perform arithmetic", "NoMethodError" },
        { "attempt to compare", "ArgumentError" },
        { "attempt to concatenate", "TypeError" },
        { "attempt to index", "NoMethodError" },
        { "attempt to call", "NoMethodError" },
        { "stack overflow", "SystemStackError" },
    }

    local function convert_lua_error(err)
        local msg = err
        local loc = nil
        local file, line, rest = smatch(msg, "^([^:\n]*):(%d+): (.*)$")
        if file then
            loc = file .. ":" .. line
            msg = rest
        end
        if msg == "Terminated" then
            local e = exc_new(R.Interrupt, R.str("Terminated"))
            e["#lua"] = err
            e["#bt"] = loc and { loc } or {}
            return e
        end
        if sfind(msg, "Too long without yielding", 1, true) then
            local e = exc_new(R.SignalException, R.str("Too long without yielding"))
            e["#lua"] = err
            e["#bt"] = loc and { loc } or {}
            return e
        end
        local cls = R.LuaError
        local text = msg
        for i = 1, #lua_error_class do
            local entry = lua_error_class[i]
            if sfind(msg, entry[1], 1, true) then
                cls = R[entry[2]]
                break
            end
        end
        local chunk = file and (chunk_ops["@" .. file] and "@" .. file or "=" .. file)
        if cls == R.NoMethodError then
            local what = smatch(msg, "%(a (%a+) value%)") or smatch(msg, "a (%a+) value")
            if what == "nil" or what == "boolean" then
                local recv = what == "nil" and "nil" or "true or false"
                local op, side
                if sfind(msg, "arithmetic", 1, true) then
                    op, side = failed_op(chunk, tonumber(line), smatch(msg, "^attempt to perform arithmetic on %a+ '([^']*)'"), false)
                end
                if side == "right" and op ~= "-@" then
                    cls = R.TypeError
                    text = recv .. " can't be coerced into Integer"
                elseif op then
                    text = "undefined method '" .. op .. "' for " .. recv
                else
                    text = "undefined method for " .. recv .. " (" .. msg .. ")"
                end
            else
                cls = R.LuaError
            end
        elseif cls == R.ArgumentError then
            local a, b = smatch(msg, "attempt to compare (%a+) with (%a+)")
            if not a then
                a = smatch(msg, "attempt to compare two (%a+) values")
                b = a
            end
            if a then
                local names = { number = "Integer", ["nil"] = "nil", string = "Symbol", boolean = "true or false", table = "Object" }
                if a == "nil" or a == "boolean" then
                    cls = R.NoMethodError
                    text = "undefined method '" .. (failed_op(chunk, tonumber(line), nil, true) or "<") .. "' for " .. names[a]
                else
                    text = "comparison of " .. (names[a] or a) .. " with " .. (names[b] or b) .. " failed"
                end
            end
        elseif cls == R.SystemStackError then
            text = "stack level too deep"
        end
        local e = exc_new(cls, R.str(text))
        e["#lua"] = err
        e["#bt"] = loc and { loc } or {}
        return e
    end

    function R.exc(err)
        if type(err) == "table" then
            local mt = getmetatable(err)
            if mt == SIGNAL then return nil end
            if mt and mt.class and is_exception(err) then return err end
            if mt and mt.__name == "exception" and type(rawget(err, "message")) == "string" then
                return convert_lua_error(rawget(err, "message"))
            end
            local e = exc_new(R.LuaError, R.str(tostring(err)))
            e["#lua"] = err
            return e
        end
        if type(err) == "string" then return convert_lua_error(err) end
        local e = exc_new(R.LuaError, R.str(tostring(err)))
        e["#lua"] = err
        return e
    end

    function R.rescue_std(ex)
        return is_a(ex, StandardError)
    end

    function R.rescue_match(ex, ...)
        for i = 1, select("#", ...) do
            local cls = select(i, ...)
            if type(cls) == "table" and getmetatable(cls) == nil and cls[1] == SPLAT then
                local list = R.to_a(cls[2])
                for j = 1, list.n do
                    if R.rescue_match(ex, list[j]) then return true end
                end
            elseif is_module(cls) then
                if is_a(ex, cls) then return true end
            elseif cls ~= nil then
                if not is_module(cls) and not responds(cls, "===") then
                    R.raise(R.TypeError, "class or module required for rescue clause")
                end
                if truthy(send1(cls, "===", ex)) then return true end
            end
        end
        return false
    end

    function R.loop_stop(err)
        local ex = R.exc(err)
        if ex and is_a(ex, StopIteration) then
            return rawget(fields(ex), "@result")
        end
        error(err, 0)
    end

    function R.no_match(value)
        R.raise(NoMatchingPatternError, R.inspect(value))
    end

    function R.eq(a, b)
        if a == b then return true end
        local ta = type(a)
        if ta == type(b) then return false end
        if ta == "table" then return truthy(send1(a, "==", b)) end
        if type(b) == "table" then
            if ta == "number" then
                if getmetatable(b) == FloatMT then return a == b[1] end
                return truthy(send1(b, "==", a))
            end
        end
        return false
    end
    local eq = R.eq

    function R.ne(a, b)
        if type(a) == "table" then
            local f = a["!="]
            if f and f ~= R.default_ne then return truthy(f(a, nil, 1, b)) end
        end
        return not eq(a, b)
    end

    function R.eqq(a, b)
        if rawequal(a, b) then return true end
        local ta = type(a)
        if ta == "table" then return truthy(send1(a, "===", b)) end
        if ta == "number" and type(b) == "table" and getmetatable(b) == FloatMT then return a == b[1] end
        return false
    end

    function R.blockarg(x)
        if x == nil then return nil end
        if type(x) == "function" then return x end
        if type(x) == "string" then return R.sym_fn(x) end
        local mt = getmetatable(x)
        if mt and mt.class == Proc then return x["#fn"] end
        if mt and mt.class and is_a(x, Proc) then return x["#fn"] end
        if not responds(x, "to_proc", true) then
            R.raise(R.TypeError, "wrong argument type " .. module_name(real_class(x)) .. " (expected Proc)")
        end
        local p = send_private(x, "to_proc", nil)
        if type(p) == "table" and is_a(p, Proc) then return p["#fn"] end
        R.raise(R.TypeError, "can't convert " .. module_name(real_class(x)) .. " to Proc")
    end

    function R.noblock()
        R.raise(R.LocalJumpError, "no block given (yield)")
    end

    local function super_method(owner, name, self)
        local anc = ancestors(class_of(self))
        local found = false
        for i = 1, #anc do
            local mod = anc[i]
            if found then
                local f = mod["#m"][name]
                if f ~= nil then
                    if f == false then return nil end
                    return f
                end
            elseif mod == owner then
                found = true
            end
        end
        if not found and owner == nil then return find(class_of(self), name) end
        return nil
    end

    local function no_super(name, self)
        R.raise_name(R.NoMethodError, "super: no superclass method '" .. name .. "' for " .. describe(self), self, name)
    end

    function R.super(owner, name, self, blk, n, ...)
        local f = super_method(owner, name, self)
        if not f then
            local mm = find(class_of(self), "method_missing")
            if mm and mm ~= default_method_missing then
                if n < 0 then return mm(self, blk, n - 1, name, ...) end
                return mm(self, blk, n + 1, name, ...)
            end
            no_super(name, self)
        end
        return f(self, blk, n, ...)
    end

    function R.super_v(owner, name, self, blk, args)
        local n = args.n
        if args.kw then n = -n end
        return R.super(owner, name, self, blk, n, tunpack(args, 1, args.n))
    end

    function R.defined_super(owner, name, self)
        if super_method(owner, name, self) then return R.str("super") end
        return nil
    end

    function R.defined_method(obj, name, private)
        local f
        if private then
            f = (M[type(obj)] or obj)["#all"][name]
        else
            f = (M[type(obj)] or obj)[name]
        end
        if f then return R.str("method") end
        return nil
    end

    function R.defined_ivar(obj, name)
        if type(obj) == "table" and rawget(fields(obj), name) ~= nil then return R.str("instance-variable") end
        return nil
    end

    function R.defined_const(cref, name)
        if const_lookup(cref, name, true) ~= nil then return R.str("constant") end
        return nil
    end

    function R.defined_const_in(mod, name)
        if is_module(mod) and const_in(mod, name, true) ~= nil then return R.str("constant") end
        return nil
    end

    local K = {}
    R.K = K

    local main_obj = setmetatable({}, instance_mt(Object))
    R.main_obj = main_obj
    do
        local sing = singleton_class(main_obj)
        defm(sing, "to_s", function() return R.str("main") end)
        defm(sing, "inspect", function() return R.str("main") end)
    end

    local function out_write(text)
        local stdout = R.G["$stdout"]
        if stdout ~= nil and not rawequal(stdout, R.stdout_obj) then
            send(stdout, "write", R.str(text))
            return
        end
        if R.stdout_writer then R.stdout_writer(text) return end
        local w = R.env_global("write")
        w(text)
    end
    R.out_write = out_write

    local function err_write(text)
        local stderr = R.G["$stderr"]
        if stderr ~= nil and not rawequal(stderr, R.stderr_obj) then
            send(stderr, "write", R.str(text))
            return
        end
        local pe = R.env_global("printError")
        if ssub(text, -1) == "\n" then text = ssub(text, 1, -2) end
        if pe then pe(text) else out_write(text .. "\n") end
    end
    R.err_write = err_write

    local function puts_into(parts, x, seen)
        if R.is_array(x) then
            if x.n == 0 and not seen then
                parts[#parts + 1] = "\n"
                return
            end
            seen = seen or {}
            if seen[x] then
                parts[#parts + 1] = "[...]\n"
                return
            end
            seen[x] = true
            for i = 1, x.n do puts_into(parts, x[i], seen) end
            seen[x] = nil
            return
        end
        local s
        if x == nil then
            s = ""
        else
            s = R.tos(x)
        end
        if ssub(s, -1) ~= "\n" then s = s .. "\n" end
        parts[#parts + 1] = s
    end
    R.puts_text = function(n, ...)
        local parts = {}
        if n == 0 then return "\n" end
        for i = 1, n do puts_into(parts, (select(i, ...))) end
        return tconcat(parts)
    end

    function K.puts(_, _, n, ...)
        if n < 0 then n = -n end
        out_write(R.puts_text(n, ...))
        return nil
    end

    function K.print(_, _, n, ...)
        if n < 0 then n = -n end
        local parts = {}
        for i = 1, n do parts[i] = R.tos((select(i, ...))) end
        if n == 0 then
            local last = R.G["$_"]
            if last ~= nil then parts[1] = R.tos(last) end
        end
        out_write(tconcat(parts))
        return nil
    end

    function K.p(_, _, n, ...)
        if n < 0 then n = -n end
        local parts = {}
        for i = 1, n do parts[i] = R.inspect((select(i, ...))) .. "\n" end
        if n > 0 then out_write(tconcat(parts)) end
        if n == 0 then return nil end
        if n == 1 then return (...) end
        return setmetatable({ n = n, ... }, R.ArrayMT)
    end
    K.pp = K.p

    function K.putc(_, _, n, c)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(c) == "number" then
            out_write(string.char(c % 256))
        else
            out_write(ssub(R.tos(c), 1, 1))
        end
        return c
    end

    function K.warn(_, _, n, ...)
        if n < 0 then n = n + 1 end
        if n < 0 then n = -n end
        for i = 1, n do
            local x = select(i, ...)
            if not (type(x) == "table" and getmetatable(x) and getmetatable(x).class == Hash) then
                err_write(R.puts_text(1, x))
            end
        end
        return nil
    end

    function K.gets(_, _, n)
        if n < 0 or n > 2 then n = argn(n, 0, 2) end
        local read = R.env_global("read")
        local line = read and read()
        if line == nil then
            R.G["$_"] = nil
            return nil
        end
        local s = R.str(line .. "\n")
        R.G["$_"] = s
        return s
    end
    K.readline = function(self, b, n)
        local line = K.gets(self, b, n)
        if line == nil then R.raise(R.EOFError, "end of file reached") end
        return line
    end
    K.readlines = function()
        local out = setmetatable({ n = 0 }, R.ArrayMT)
        local read = R.env_global("read")
        while read do
            local line = read()
            if line == nil then break end
            out.n = out.n + 1
            out[out.n] = R.str(line .. "\n")
        end
        return out
    end

    function K.sleep(_, _, n, t)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local seconds = 0
        if t ~= nil then seconds = R.to_lua_number(t) end
        local os_sleep = R.env_global("sleep") or (R.env_global("os") or {}).sleep
        local start = R.clock()
        if os_sleep then os_sleep(seconds) end
        return floor(R.clock() - start + 0.5)
    end

    function K.raise(_, _, n, a, b, c)
        local kw = nil
        if n < 0 then
            n = -n
            kw = select(n, a, b, c)
            if n == 1 then a = nil elseif n == 2 then b = nil else c = nil end
            n = n - 1
        end
        local e
        if n == 0 then
            e = R.ei
            if e == nil then e = exc_new(RuntimeError, R.str("unhandled exception")) end
        elseif n == 1 and R.is_string(a) then
            e = exc_new(RuntimeError, R.str(R.sv(a)))
        elseif is_module(a) or (type(a) == "table" and not is_exception(a)) then
            if not responds(a, "exception", true) then R.raise(R.TypeError, "exception class/object expected") end
            if n >= 2 then
                e = send(a, "exception", b)
            else
                e = send(a, "exception")
            end
            if not is_exception(e) then R.raise(R.TypeError, "exception object expected") end
        elseif is_exception(a) then
            e = a
            if n >= 2 then
                e = send(a, "exception", b)
            end
        else
            R.raise(R.TypeError, "exception class/object expected")
        end
        if n >= 3 and c ~= nil then fields(e)["#bt"] = R.backtrace_from(c) end
        if kw ~= nil then
            local cause = R.hash_get_none(kw, "cause")
            if cause ~= NONE then fields(e)["#cause"] = cause or false end
        end
        raise_exc(e, 2)
    end
    K.fail = K.raise

    local CATCH = {}
    local catch_tags = {}

    function K.catch(_, blk, n, tag)
        if n == 0 then tag = setmetatable({}, instance_mt(Object)) end
        catch_tags[#catch_tags + 1] = tag
        local results = table.pack(pcall(blk, nil, nil, 1, tag))
        catch_tags[#catch_tags] = nil
        if results[1] then return results[2] end
        local e = results[2]
        if type(e) == "table" and getmetatable(e) == CATCH and eq(e[1], tag) then return e[2] end
        error(e, 0)
    end

    function K.throw(_, _, n, tag, value)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        for i = #catch_tags, 1, -1 do
            if eq(catch_tags[i], tag) then error(setmetatable({ tag, value }, CATCH), 0) end
        end
        local e = exc_new(R.UncaughtThrowError, R.str("uncaught throw " .. R.inspect(tag)))
        e["@tag"] = tag
        e["@value"] = value
        raise_exc(e, 2)
    end
    R.CATCH = CATCH

    function K.loop(self, blk, n)
        if n ~= 0 then n = argn(n, 0, 0) end
        if blk == nil then return R.enum_for(self, "loop", 0) end
        local ok, err = pcall(function()
            while true do blk(nil, nil, 0) end
        end)
        if ok then return nil end
        return R.loop_stop(err)
    end

    function K.lambda(_, blk, n)
        if n ~= 0 then n = argn(n, 0, 0) end
        if blk == nil then R.raise(ArgumentError, "tried to create Proc object without a block") end
        return R.proc(blk)
    end

    function K.proc(_, blk, n)
        if n ~= 0 then n = argn(n, 0, 0) end
        if blk == nil then R.raise(ArgumentError, "tried to create Proc object without a block") end
        return R.proc(blk)
    end

    function K.binding()
        R.raise(R.NotImplementedError, "binding is not supported")
    end

    function K.caller(_, _, n, start)
        if n < 0 or n > 2 then n = argn(n, 0, 2) end
        local bt = backtrace(3)
        local from = start or 1
        local out = setmetatable({ n = 0 }, R.ArrayMT)
        for i = from + 1, #bt do
            out.n = out.n + 1
            out[out.n] = R.str(bt[i])
        end
        return out
    end

    local SystemExit = R.SystemExit

    local function exit_exc(status, msg)
        local e = exc_new(SystemExit, R.str(msg or "exit"))
        e["@status"] = status
        return e
    end

    local function exit_status(n, status)
        if n == 0 or status == true then return 0 end
        if status == false then return 1 end
        if type(status) == "number" then return status end
        R.raise(R.TypeError, "no implicit conversion of " .. R.num_desc(status) .. " into Integer")
    end

    function K.exit(_, _, n, status)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        raise_exc(exit_exc(exit_status(n, status)), 2)
    end

    K["exit!"] = function(_, _, n, status)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local e = exit_exc(exit_status(n, status))
        e["#now"] = true
        raise_exc(e, 2)
    end

    function K.abort(_, _, n, msg)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if msg ~= nil then err_write(R.sv(msg) .. "\n") end
        raise_exc(exit_exc(1, msg and R.sv(msg) or "exit"), 2)
    end

    local exit_handlers = {}
    function K.at_exit(_, blk)
        if blk == nil then R.raise(ArgumentError, "called without a block") end
        exit_handlers[#exit_handlers + 1] = blk
        return R.proc(blk)
    end

    function R.at_exit_fn(f)
        exit_handlers[#exit_handlers + 1] = f
        return nil
    end

    function R.env_global(name)
        local env = R.env or _ENV
        return env[name]
    end

    R.clock = function()
        local os = R.env_global("os")
        if os and os.epoch then return os.epoch("utc") / 1000 end
        if os and os.clock then return os.clock() end
        return 0
    end

    R.running = false
    R.irbvars = {}
    R.irbnames = {}
    function R.irb_declare(...)
        for i = 1, select("#", ...) do R.irbnames[select(i, ...)] = true end
    end

    local function message_text(e)
        local ok, s = pcall(function() return R.sv(send(e, "message")) end)
        if ok and type(s) == "string" then return s end
        local m = rawget(fields(e), "#msg")
        if m == nil then return module_name(real_class(e)) end
        return R.tos(m)
    end
    R.message_text = message_text

    local function error_report(e)
        local cls = module_name(real_class(e))
        local msg = message_text(e)
        local bt = rawget(fields(e), "#bt")
        local lines = {}
        if type(bt) == "table" and getmetatable(bt) then bt = R.array_to_lua_strings(bt) end
        local first = bt and bt[1]
        local head
        if msg == "" then
            msg = cls == "RuntimeError" and "unhandled exception" or cls
        end
        local nl = sfind(msg, "\n", 1, true)
        local firstline, restlines = msg, nil
        if nl then
            firstline = ssub(msg, 1, nl - 1)
            restlines = ssub(msg, nl + 1)
        end
        local tail = " (" .. cls .. ")"
        if msg == "unhandled exception" and cls == "RuntimeError" then tail = "" end
        if first then
            head = first .. ": " .. firstline .. tail
        else
            head = firstline .. tail
        end
        lines[1] = head
        if restlines then lines[#lines + 1] = restlines end
        if bt then
            for i = 2, #bt do lines[#lines + 1] = "\tfrom " .. bt[i] end
        end
        local cause = rawget(fields(e), "#cause")
        if cause and is_exception(cause) and not rawequal(cause, e) then
            local cbt = rawget(fields(cause), "#bt")
            lines[#lines + 1] = (cbt and cbt[1] and (cbt[1] .. ": ") or "") .. message_text(cause) .. " (" .. module_name(real_class(cause)) .. ")"
        end
        return tconcat(lines, "\n")
    end
    R.error_report = error_report

    local function traceback_handler(err)
        local e = R.exc(err)
        if e == nil then
            if type(err) == "table" and getmetatable(err) == CATCH then
                e = exc_new(R.UncaughtThrowError, R.str("uncaught throw " .. R.inspect(err[1])))
            elseif type(err) == "table" and getmetatable(err) == SIGNAL then
                e = exc_new(R.LocalJumpError, R.str("break from proc-closure"))
            else
                return err
            end
        end
        local f = fields(e)
        local bt = rawget(f, "#bt")
        if bt == nil or (type(bt) == "table" and #bt <= 1 and rawget(f, "#lua")) then
            local full = backtrace(3)
            if #full > 0 then f["#bt"] = full end
        end
        return e
    end
    R.traceback_handler = traceback_handler

    local function report(e)
        if type(e) ~= "table" or not is_exception(e) then
            err_write(tostring(e) .. "\n")
            return false
        end
        if is_a(e, SystemExit) then
            return (rawget(fields(e), "@status") or 0) == 0
        end
        if is_a(e, R.SignalException) and rawget(fields(e), "#lua") ~= nil then
            err_write(message_text(e) .. "\n")
            return false
        end
        err_write(error_report(e) .. "\n")
        return false
    end
    R.report = report

    local function run_exit_handlers(status)
        while #exit_handlers > 0 do
            local h = exit_handlers[#exit_handlers]
            exit_handlers[#exit_handlers] = nil
            local ok, err = xpcall(h, traceback_handler, nil, nil, 0)
            if not ok then status = report(err) and status end
        end
        return status
    end

    function R.main(main, chunk, data, ...)
        if R.running then return main(main_obj, nil) end
        R.running = true
        R.program = chunk
        local argv = setmetatable({ n = 0 }, R.ArrayMT)
        local n = select("#", ...)
        for i = 1, n do
            local a = select(i, ...)
            if type(a) == "string" then
                argv.n = argv.n + 1
                argv[argv.n] = R.str(a)
            end
        end
        set_const(Object, "ARGV", argv)
        R.script_name = R.str(short_source(chunk))
        if data then set_const(Object, "DATA", R.make_data(data)) end
        Object["#defvis"] = "private"
        local ok, err = xpcall(main, traceback_handler, main_obj, nil)
        Object["#defvis"] = nil
        local status = true
        if not ok then status = report(err) end
        if not (not ok and type(err) == "table" and is_exception(err) and rawget(fields(err), "#now")) then
            status = run_exit_handlers(status)
        end
        R.running = false
        return status
    end

    function R.irb(main)
        R.running = true
        Object["#defvis"] = "private"
        local results = table.pack(xpcall(main, traceback_handler, main_obj, nil))
        Object["#defvis"] = nil
        if not results[1] then error(results[2], 0) end
        return results[2]
    end

    function R.load_ruby(source, chunk)
        local ok, lang = pcall(require, "cc.internal.lang")
        if not ok then R.raise(R.LoadError, "the Ruby compiler is not available") end
        local lua, problems = require("cc.internal.lang_breathe").compile(lang, "ruby", source, chunk)
        if not lua then
            local first = problems and problems[1]
            local msg = first and (short_source(chunk) .. ":" .. first.line .. ": " .. first.message) or "syntax error"
            R.raise(R.SyntaxError, msg)
        end
        local fn, err = require("cc.internal.lang_load").load(lua, chunk, R.env or _ENV)
        if not fn then R.raise(R.SyntaxError, err) end
        return fn
    end

    local loaded = {}
    local STDLIB = { set = true, json = true, pp = true, prettyprint = true, ["English"] = true, ["securerandom"] = true,
        ["time"] = true, ["date"] = false, ["stringio"] = true, ["bigdecimal"] = false, ["prime"] = false, ["matrix"] = false,
        ["benchmark"] = true, ["timeout"] = false, ["io/console"] = true, ["fiber"] = false, ["forwardable"] = true,
        ["ostruct"] = true, ["observer"] = false, ["singleton"] = true, ["digest"] = false, ["open3"] = false,
        ["socket"] = false, ["net/http"] = false, ["fileutils"] = false, ["tempfile"] = false, ["optparse"] = false,
        ["yaml"] = false, ["csv"] = false, ["erb"] = false, ["logger"] = false, ["etc"] = false, ["zlib"] = false,
        ["rbconfig"] = true, ["rubygems"] = true, ["enumerator"] = true, ["thread"] = true, ["rational"] = true,
        ["complex"] = true,
    }

    local function fs_api() return R.env_global("fs") end

    local function find_file(name, base)
        local fs = fs_api()
        if not fs then return nil end
        local candidates = {}
        local function add(path)
            candidates[#candidates + 1] = path
            if ssub(path, -3) ~= ".rb" then candidates[#candidates + 1] = path .. ".rb" end
        end
        if ssub(name, 1, 1) == "/" then
            add(name)
        else
            if base then add(fs.combine(base, name)) end
            local shell = R.env_global("shell")
            local dir = shell and shell.dir and shell.dir() or ""
            add(fs.combine(dir, name))
            local paths = R.load_path_list and R.load_path_list() or {}
            for i = 1, #paths do add(fs.combine(paths[i], name)) end
        end
        for i = 1, #candidates do
            local path = fs.combine(candidates[i], "")
            if fs.exists(path) and not fs.isDir(path) then return path end
        end
        return nil
    end

    local function run_file(path)
        local fs = fs_api()
        local handle = fs.open(path, "rb") or fs.open(path, "r")
        if not handle then R.raise(R.LoadError, "cannot load such file -- " .. path) end
        local source = handle.readAll() or ""
        handle.close()
        local fn = R.load_ruby(source, "@/" .. path)
        local was = R.running
        R.running = true
        fn()
        R.running = was
        return true
    end

    local function require_name(name, base)
        local key = name
        local std = STDLIB[sgsub(name, "%.rb$", "")]
        if std ~= nil then
            local stdname = sgsub(name, "%.rb$", "")
            if loaded["std:" .. stdname] then return false end
            if not std then R.raise(R.LoadError, "cannot load such file -- " .. name .. " (this library is not available on computers)") end
            loaded["std:" .. stdname] = true
            if R.stdlib_loaded then R.stdlib_loaded(stdname) end
            return true
        end
        local path = find_file(name, base)
        if not path then R.raise(R.LoadError, "cannot load such file -- " .. key) end
        if loaded[path] then return false end
        loaded[path] = true
        return run_file(path)
    end

    function K.require(_, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local fs, base = fs_api(), nil
        if fs and R.program then base = fs.getDir(short_source(R.program)) end
        return require_name(R.sv(R.to_str(name)), base)
    end

    local function caller_dir()
        if not debug or not debug.getinfo then return nil end
        for l = 3, 10 do
            local info = debug.getinfo(l, "S")
            if not info then break end
            if info.source and chunk_lines[info.source] then
                local src = short_source(info.source)
                local fs = fs_api()
                if fs then return fs.getDir(src) end
                return smatch(src, "^(.*)/[^/]*$") or ""
            end
        end
        return nil
    end

    function K.require_relative(_, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local base = caller_dir() or ""
        local path = find_file(R.sv(R.to_str(name)), base)
        if not path then R.raise(R.LoadError, "cannot load such file -- " .. R.sv(R.to_str(name))) end
        if loaded[path] then return false end
        loaded[path] = true
        return run_file(path)
    end

    function K.load(_, _, n, name)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local path = find_file(R.sv(R.to_str(name)), nil)
        if not path then R.raise(R.LoadError, "cannot load such file -- " .. R.sv(R.to_str(name))) end
        return run_file(path)
    end

    function R.dir_of(file)
        local d = smatch(file, "^(.*)/[^/]*$")
        if d == "" then d = "/" end
        return R.str(d or ".")
    end

    function R.xstr(cmd)
        local shell = R.env_global("shell")
        if not shell then R.raise(R.NotImplementedError, "commands in backquotes need the shell") end
        shell.run(cmd)
        return R.str("")
    end

    R.default_hook = false
    R.default_const_missing = false
    R.default_ne = false

    function R.finish_core()
        default_method_missing = find(BasicObject, "method_missing")
        R.default_respond_to_missing = find(Object, "respond_to_missing?")
        R.default_hook = find(Module, "method_added")
        R.default_const_missing = find(Module, "const_missing")
        R.default_ne = find(BasicObject, "!=")
        invalidate_ancestors()
    end

    R.invalidate_ancestors = invalidate_ancestors
    R.defs_builtin = defs
    R.truthy = truthy
    R.exit_exc = exit_exc
    R.K_loop = K.loop
    R.require_name = require_name
    R.find_file = find_file
    R.const_lookup = const_lookup
    R.make_cref = make_cref
    R.SPLAT, R.KWH = SPLAT, KWH
    R.real_class_super = real_class_super
    R.argument_error = argument_error
    R.ALWAYS_PRIVATE = ALWAYS_PRIVATE
    R.CREFS = crefs
    R.String_cls = String
    R.Object_cls = Object
    R.Symbol_cls = Symbol
    R.Exception = Exception
    R.StandardError = StandardError
    R.RuntimeError = RuntimeError
    R.ArgumentError = ArgumentError
    R.IndexError = IndexError
    R.RangeError = RangeError
    R.NameError = NameError
    R.StopIteration = StopIteration
    R.UnboundMethod = UnboundMethod

    R.breathe = require "cc.internal.lang_breathe".breathe
end
