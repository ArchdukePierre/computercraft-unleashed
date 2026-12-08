-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The Python runtime: object model, operators, calls, exceptions and the
helpers that compiled Python code uses.

Values: ints are Lua numbers (when integral and below 2^53) or big tables
(`cc.internal.python.bigint`); floats are Lua numbers when not integral, and
boxed `{ value }` otherwise (so `2.0` is not `2`); `True`/`False` are Lua
booleans; `None` is a unique table; `str` is a Lua string. Other objects are
tables whose metatable is their class.

Classes are tables too. Their string keys hold the plain methods visible
through the MRO (so `obj.method(...)` is fast) and Lua metamethods; their
numeric keys hold the class's own namespace, MRO and other internals.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local type, getmetatable, setmetatable, rawget, rawset, rawequal = type, getmetatable, setmetatable, rawget, rawset, rawequal
local select, error, pcall, next = select, error, pcall, next
local floor, huge, fmod = math.floor, math.huge, math.fmod
local sformat, schar, sfind, sbyte, ssub = string.format, string.char, string.find, string.byte, string.sub
local tconcat, tunpack, tremove = table.concat, table.unpack, table.remove
local getinfo = debug.getinfo

local big = require "cc.internal.python.bigint"
local breathe = require("cc.internal.lang_breathe").breathe

local P = {}
local py = { P = P, big = big, breathe = breathe }

P.BREATHE = function()
    breathe()
    return 0
end

P.LUNPACK = tunpack
P.FSJOIN = tconcat

local DICT, ORDER, NAME, QUAL, MOD, BASES, MRO, FLAGS, CACHE, SUBS, MROSET = 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11
py.K = { DICT = DICT, ORDER = ORDER, NAME = NAME, QUAL = QUAL, MOD = MOD, BASES = BASES, MRO = MRO, FLAGS = FLAGS, CACHE = CACHE, SUBS = SUBS, MROSET = MROSET }

local LIMIT = 9007199254740992
local STRMT = getmetatable("")

local R = {
    1000,
    limit = 1000,
}
P.R = R
py.R = R

local MQ = setmetatable({}, { __tostring = function() return "<metadata query>" end })
P.MQ = MQ

local TypeType
local ObjectType

local function new_raw_class(name, meta)
    local T = {
        [DICT] = {}, [ORDER] = {}, [NAME] = name, [QUAL] = name, [MOD] = "builtins", [BASES] = {}, [MRO] = {},
        [FLAGS] = { datanames = {} }, [CACHE] = {}, [SUBS] = {}, [MROSET] = {},
    }
    T.__name = name
    return setmetatable(T, meta)
end

TypeType = new_raw_class("type", nil)
setmetatable(TypeType, TypeType)
ObjectType = new_raw_class("object", TypeType)
py.type = TypeType
py.object = ObjectType

local function c3(T, bases)
    local seqs = {}
    for i = 1, #bases do
        local m = bases[i][MRO]
        local copy = {}
        for j = 1, #m do copy[j] = m[j] end
        seqs[#seqs + 1] = copy
    end
    local copy = {}
    for i = 1, #bases do copy[i] = bases[i] end
    seqs[#seqs + 1] = copy
    local result = { T }
    while true do
        local nonempty = false
        for i = 1, #seqs do if #seqs[i] > 0 then nonempty = true break end end
        if not nonempty then return result end
        local candidate
        for i = 1, #seqs do
            local seq = seqs[i]
            if #seq > 0 then
                local c = seq[1]
                local good = true
                for j = 1, #seqs do
                    local other = seqs[j]
                    for k = 2, #other do
                        if other[k] == c then good = false break end
                    end
                    if not good then break end
                end
                if good then candidate = c break end
            end
        end
        if not candidate then return nil end
        result[#result + 1] = candidate
        for i = 1, #seqs do
            local seq = seqs[i]
            if seq[1] == candidate then tremove(seq, 1) end
        end
    end
end

local function set_bases(T, bases)
    T[BASES] = bases
    local mro = c3(T, bases)
    if not mro then return false end
    T[MRO] = mro
    local set = {}
    for i = 1, #mro do set[mro[i]] = true end
    T[MROSET] = set
    for i = 1, #bases do
        local subs = bases[i][SUBS]
        subs[#subs + 1] = T
    end
    return true
end

set_bases(ObjectType, {})
set_bases(TypeType, { ObjectType })
py.set_bases = set_bases

local function lookup(T, k)
    local v = T[CACHE][k]
    if v ~= nil then return v end
    local mro = T[MRO]
    for i = 1, #mro do
        v = mro[i][DICT][k]
        if v ~= nil then
            T[CACHE][k] = v
            return v
        end
    end
    return nil
end
py.lookup = lookup

local function isclass(x)
    if type(x) ~= "table" then return false end
    local mt = getmetatable(x)
    return mt ~= nil and type(mt) == "table" and rawget(mt, FLAGS) ~= nil and mt[MROSET][TypeType] == true and rawget(x, MRO) ~= nil
end
py.isclass = isclass

local IntType, FloatType, BoolType, StrType, NoneType, ListType, TupleType, DictType, SetType, FrozenSetType
local FunctionType, BuiltinType, MethodType, ModuleType, RangeType, SliceType, BytesType, GeneratorType
local None

local function builtin_class(name, bases, base)
    local T = new_raw_class(name, TypeType)
    set_bases(T, bases or { ObjectType })
    T[FLAGS].base = base or (bases and bases[1] and bases[1][FLAGS].base) or "object"
    T[FLAGS].builtin = true
    return T
end
py.builtin_class = builtin_class

IntType = builtin_class("int", nil, "int")
BoolType = builtin_class("bool", { IntType }, "int")
FloatType = builtin_class("float", nil, "float")
StrType = builtin_class("str", nil, "str")
NoneType = builtin_class("NoneType", nil, "none")
ListType = builtin_class("list", nil, "list")
TupleType = builtin_class("tuple", nil, "tuple")
DictType = builtin_class("dict", nil, "dict")
SetType = builtin_class("set", nil, "set")
FrozenSetType = builtin_class("frozenset", nil, "set")
FunctionType = builtin_class("function", nil, "function")
BuiltinType = builtin_class("builtin_function_or_method", nil, "function")
MethodType = builtin_class("method", nil, "method")
ModuleType = builtin_class("module", nil, "module")
RangeType = builtin_class("range", nil, "range")
SliceType = builtin_class("slice", nil, "slice")
BytesType = builtin_class("bytes", nil, "bytes")
GeneratorType = builtin_class("generator", nil, "generator")

py.int, py.bool, py.float, py.StrType, py.NoneType = IntType, BoolType, FloatType, StrType, NoneType
py.list, py.tuple, py.dict, py.set, py.frozenset = ListType, TupleType, DictType, SetType, FrozenSetType
py.function_type, py.builtin_type, py.method, py.module, py.range, py.slice = FunctionType, BuiltinType, MethodType, ModuleType, RangeType, SliceType
py.bytes, py.generator = BytesType, GeneratorType

big.set_meta(IntType)

None = setmetatable({}, NoneType)
py.None = None
P.None = None
P.LISTC = ListType
P.TUPC = TupleType
P.SMT = setmetatable
P.INF = huge

local EMPTY_TUPLE = setmetatable({}, TupleType)
P.ETUP = EMPTY_TUPLE
py.empty_tuple = EMPTY_TUPLE

local function list_of(t) return setmetatable(t, ListType) end
local function tuple_of(t) return setmetatable(t, TupleType) end
py.list_of, py.tuple_of = list_of, tuple_of

local NZ = setmetatable({ 0, true }, FloatType)
P.NZ = NZ
py.NZ = NZ

local function box(x) return setmetatable({ x }, FloatType) end

local function F(x)
    if x % 1 ~= 0 then return x end
    return setmetatable({ x }, FloatType)
end
py.F = F
P.FLT = box

local function zero(negative)
    if negative then return NZ end
    return setmetatable({ 0 }, FloatType)
end
py.zero = zero

local function numkind(x)
    local t = type(x)
    if t == "number" then return x % 1 == 0 and "int" or "float" end
    if t == "boolean" then return "bool" end
    if t == "table" then
        local c = getmetatable(x)
        if c == FloatType then return "float" end
        if c == IntType then return "int" end
        if c and rawget(c, FLAGS) then
            local base = c[FLAGS].base
            if base == "int" then return "int" end
            if base == "float" then return "float" end
        end
    end
    return nil
end
py.numkind = numkind

local function tonum(x)
    local t = type(x)
    if t == "number" then return x end
    if t == "boolean" then return x and 1 or 0 end
    local c = getmetatable(x)
    if c == FloatType then return x[1] end
    if c == IntType then return big.to_number(x) end
    if c and rawget(c, FLAGS) then
        local base = c[FLAGS].base
        if base == "int" or base == "float" then return tonum(x[1]) end
    end
    return nil
end
py.tonum = tonum

local function intval(x)
    local t = type(x)
    if t == "number" then
        if x % 1 == 0 then return x end
        return nil
    end
    if t == "boolean" then return x and 1 or 0 end
    if t == "table" then
        local c = getmetatable(x)
        if c == IntType then return x end
        if c and rawget(c, FLAGS) and c[FLAGS].base == "int" and c ~= BoolType then return intval(x[1]) end
    end
    return nil
end
py.intval = intval

local function isnegzero(x) return x == NZ or (type(x) == "table" and x[2] == true and getmetatable(x) == FloatType) end
py.isnegzero = isnegzero

local function floatval(x)
    local t = type(x)
    if t == "number" then if x % 1 ~= 0 then return x end return nil end
    if t == "table" then
        local c = getmetatable(x)
        if c == FloatType then return x[1] end
        if c and rawget(c, FLAGS) and c[FLAGS].base == "float" then return floatval(x[1]) or tonum(x[1]) end
    end
    return nil
end
py.floatval = floatval

local throw
local Exc = {}
py.Exc = Exc

local function type_name(x)
    local t = type(x)
    if t == "number" then return x % 1 == 0 and "int" or "float" end
    if t == "string" then return "str" end
    if t == "boolean" then return "bool" end
    if t == "function" then return py.func_type(x)[NAME] end
    if t == "table" then
        local c = getmetatable(x)
        if c and rawget(c, NAME) then
            local f = rawget(c, FLAGS)
            if f and f.tp_name then return f.tp_name end
            return c[NAME]
        end
        return "LuaTable"
    end
    if t == "nil" then return "NoneType" end
    return t
end
py.type_name = type_name

local function typeof(x)
    local t = type(x)
    if t == "number" then return x % 1 == 0 and IntType or FloatType end
    if t == "string" then return StrType end
    if t == "boolean" then return BoolType end
    if t == "function" then return py.func_type(x) end
    if t == "table" then
        local c = getmetatable(x)
        if c and rawget(c, FLAGS) then return c end
        return py.LuaTableType or ObjectType
    end
    return NoneType
end
py.typeof = typeof

local function isinstance(x, T)
    local c = typeof(x)
    if c == T then return true end
    return c[MROSET][T] == true
end
py.isinstance = isinstance

local python_chunks = {}
py.python_chunks = python_chunks
local builtin_meta = {}
py.builtin_meta = builtin_meta
local meta_cache = setmetatable({}, { __mode = "k" })
local func_attrs = setmetatable({}, { __mode = "k" })
py.func_attrs = func_attrs

local function fmeta(f)
    local m = builtin_meta[f]
    if m then return m end
    m = meta_cache[f]
    if m then return m end
    local info = getinfo(f, "S")
    if info and python_chunks[info.source] then
        m = f(MQ)
        if type(m) == "table" then
            meta_cache[f] = m
            return m
        end
    end
    return nil
end
py.fmeta = fmeta

function py.func_type(f)
    local m = builtin_meta[f]
    if m then return BuiltinType end
    m = fmeta(f)
    if m then return FunctionType end
    return BuiltinType
end

local function builtin(name, f, meta)
    meta = meta or {}
    meta.name = meta.name or name
    meta.builtin = true
    builtin_meta[f] = meta
    return f
end
py.builtin = builtin

local repr, str

local bound_method

local function is_data_descriptor(d)
    if type(d) ~= "table" then return false end
    local c = getmetatable(d)
    if not c or not rawget(c, FLAGS) then return false end
    return c[FLAGS].datadesc == true
end

local function attr_error(o, k)
    local e
    if isclass(o) then
        e = py.new_exc(Exc.AttributeError, "type object '%s' has no attribute '%s'", o[NAME], k)
    elseif getmetatable(o) == ModuleType then
        e = py.new_exc(Exc.AttributeError, "module '%s' has no attribute '%s'", rawget(o[1], "__name__") or "?", k)
    else
        e = py.new_exc(Exc.AttributeError, "'%s' object has no attribute '%s'", type_name(o), k)
    end
    e.name = k
    e.obj = o
    error(e, 0)
end
py.attr_error = attr_error

local function bind(d, o, c)
    local t = type(d)
    if t == "function" then
        if builtin_meta[d] and builtin_meta[d].static then return d end
        return bound_method(d, o)
    end
    if t == "table" then
        local dc = getmetatable(d)
        if dc and rawget(dc, FLAGS) then
            local get = dc[FLAGS].get
            if get then return get(d, o, c) end
        end
    end
    return d
end
py.bind = bind

local getattr_slow

local function GA(o, k)
    local c = getmetatable(o)
    if c ~= nil and c ~= STRMT then
        local f = rawget(c, FLAGS)
        if f and not f.special then
            local v = o[k]
            if v ~= nil and not f.datanames[k] then return v end
        end
    end
    return getattr_slow(o, k)
end
P.GA = GA
py.getattr = GA

local function instance_dict(o, f)
    if f.managed then return rawget(o, 0) end
    return o
end

getattr_slow = function(o, k)
    local t = type(o)
    local c
    if t == "table" then
        c = getmetatable(o)
        if not (c and rawget(c, FLAGS)) then return py.foreign_getattr(o, k) end
    else
        c = typeof(o)
        if t == "function" then
            local fa = func_attrs[o]
            if fa then
                local v = fa[k]
                if v ~= nil then return v end
            end
        end
    end
    local f = c[FLAGS]
    if f.getattribute then
        local ok, v = pcall(f.getattribute, o, k)
        if ok then return v end
        if f.getattr and py.isinstance(v, Exc.AttributeError) then return f.getattr(o, k) end
        error(v, 0)
    end
    if f.meta then return py.type_getattr(o, k) end
    local d = lookup(c, k)
    if d ~= nil and is_data_descriptor(d) then return bind(d, o, c) end
    if t == "table" then
        local dict = instance_dict(o, f)
        if dict then
            local v = rawget(dict, k)
            if v ~= nil then return v end
        end
    end
    if d ~= nil then return bind(d, o, c) end
    if f.getattr then return f.getattr(o, k) end
    if f.module then return py.module_getattr(o, k) end
    return attr_error(o, k)
end

local function getattr_or_nil(o, k)
    local ok, v = pcall(GA, o, k)
    if ok then return v end
    if py.isinstance(v, Exc.AttributeError) then return nil end
    error(v, 0)
end
py.getattr_or_nil = getattr_or_nil

local function SA(o, k, v)
    local c = getmetatable(o)
    if c ~= nil and c ~= STRMT then
        local f = rawget(c, FLAGS)
        if f and f.plainset then
            rawset(o, k, v)
            return
        end
    end
    return py.setattr_slow(o, k, v)
end
P.SA = SA
py.setattr = SA

function py.setattr_slow(o, k, v)
    local t = type(o)
    if t == "function" then
        local fa = func_attrs[o]
        if not fa then fa = {} func_attrs[o] = fa end
        fa[k] = v
        if k == "__qualname__" and type(v) == "string" then
            local m = fmeta(o)
            if m and not m.builtin then m.argname = v end
        end
        return
    end
    if t ~= "table" then
        throw(Exc.AttributeError, "'%s' object has no attribute '%s'", type_name(o), k)
    end
    local c = getmetatable(o)
    if not (c and rawget(c, FLAGS)) then return py.foreign_setattr(o, k, v) end
    local f = c[FLAGS]
    if f.setattr then return f.setattr(o, k, v) end
    return py.object_setattr(o, k, v)
end

function py.object_setattr(o, k, v)
    local c = getmetatable(o)
    local f = c[FLAGS]
    if f.meta then return py.type_setattr(o, k, v) end
    local d = lookup(c, k)
    if d ~= nil and type(d) == "table" then
        local dc = getmetatable(d)
        if dc and rawget(dc, FLAGS) and dc[FLAGS].set then
            return dc[FLAGS].set(d, o, v)
        end
    end
    if f.nodict then
        if d ~= nil then throw(Exc.AttributeError, "'%s' object attribute '%s' is read-only", c[NAME], k) end
        throw(Exc.AttributeError, "'%s' object has no attribute '%s'", c[NAME], k)
    end
    if f.slots and not f.slots[k] then
        throw(Exc.AttributeError, "'%s' object has no attribute '%s'", c[NAME], k)
    end
    if f.managed then
        local dict = rawget(o, 0)
        if not dict then dict = {} rawset(o, 0, dict) end
        dict[k] = v
    else
        rawset(o, k, v)
    end
end

function py.object_delattr(o, k)
    local c = getmetatable(o)
    local f = c[FLAGS]
    if f.meta then return py.type_delattr(o, k) end
    local d = lookup(c, k)
    if d ~= nil and type(d) == "table" then
        local dc = getmetatable(d)
        if dc and rawget(dc, FLAGS) and dc[FLAGS].delete then return dc[FLAGS].delete(d, o) end
    end
    local dict = f.managed and rawget(o, 0) or o
    if f.nodict or not dict or rawget(dict, k) == nil then attr_error(o, k) end
    rawset(dict, k, nil)
end

local function DA(o, k)
    local t = type(o)
    if t == "function" then
        local fa = func_attrs[o]
        if fa and fa[k] ~= nil then fa[k] = nil return end
        attr_error(o, k)
    end
    if t ~= "table" then attr_error(o, k) end
    local c = getmetatable(o)
    if not (c and rawget(c, FLAGS)) then rawset(o, k, nil) return end
    local f = c[FLAGS]
    if f.delattr then return f.delattr(o, k) end
    return py.object_delattr(o, k)
end
P.DA = DA

local call_kw

local function call(f, ...)
    return f(...)
end
py.call = call

do
local cm_slow

local function CM0(o, k)
    local c = getmetatable(o)
    if c ~= nil then
        local m = c[k]
        if m ~= nil and c ~= STRMT and o[k] == nil then return m(o) end
    end
    return cm_slow(o, k)
end
local function CM1(o, k, a)
    local c = getmetatable(o)
    if c ~= nil then
        local m = c[k]
        if m ~= nil and c ~= STRMT and o[k] == nil then return m(o, a) end
    end
    return cm_slow(o, k, a)
end
local function CM2(o, k, a, b)
    local c = getmetatable(o)
    if c ~= nil then
        local m = c[k]
        if m ~= nil and c ~= STRMT and o[k] == nil then return m(o, a, b) end
    end
    return cm_slow(o, k, a, b)
end
local function CM3(o, k, a, b, d)
    local c = getmetatable(o)
    if c ~= nil then
        local m = c[k]
        if m ~= nil and c ~= STRMT and o[k] == nil then return m(o, a, b, d) end
    end
    return cm_slow(o, k, a, b, d)
end
local function CMN(o, k, ...)
    local c = getmetatable(o)
    if c ~= nil then
        local m = c[k]
        if m ~= nil and c ~= STRMT and o[k] == nil then return m(o, ...) end
    end
    return cm_slow(o, k, ...)
end
P.CM0, P.CM1, P.CM2, P.CM3, P.CMN = CM0, CM1, CM2, CM3, CMN
py.callmethod = CMN

cm_slow = function(o, k, ...)
    local t = type(o)
    if t == "string" then
        local m = StrType[k]
        if m ~= nil then return m(o, ...) end
    end
    local f = GA(o, k)
    return f(...)
end

end

bound_method = function(f, self)
    return setmetatable({ f, self }, MethodType)
end
py.bound_method = bound_method
MethodType.__call = function(m, ...) return m[1](m[2], ...) end

local function fname(m)
    return m.argname or m.qualname or m.name or "?"
end

local function ARGERR(m, ...)
    local args = m.args
    local npos = #args
    local given = select("#", ...)
    local values = { ... }
    local count = 0
    for i = 1, given do if values[i] ~= nil then count = i end end
    local name = fname(m)
    if count > npos and not m.vararg then
        local nreq = npos - (m.ndefaults or 0)
        local takes
        if nreq == npos then
            takes = sformat("%d positional argument%s", npos, npos == 1 and "" or "s")
        else
            takes = sformat("from %d to %d positional arguments", nreq, npos)
        end
        local kwn = m.kwgiven or 0
        local extra = ""
        if kwn > 0 then
            extra = sformat(" positional argument%s (and %d keyword-only argument%s)", count == 1 and "" or "s", kwn, kwn == 1 and "" or "s")
            throw(Exc.TypeError, "%s() takes %s but %d%s were given", name, takes, count, extra)
        end
        throw(Exc.TypeError, "%s() takes %s but %d %s given", name, takes, count, count == 1 and "was" or "were")
    end
    local missing = {}
    local nreq = npos - (m.ndefaults or 0)
    for i = 1, nreq do
        if values[i] == nil then missing[#missing + 1] = "'" .. args[i] .. "'" end
    end
    if #missing > 0 then
        local list
        if #missing == 1 then
            list = missing[1]
        elseif #missing == 2 then
            list = missing[1] .. " and " .. missing[2]
        else
            list = tconcat(missing, ", ", 1, #missing - 1) .. ", and " .. missing[#missing]
        end
        throw(Exc.TypeError, "%s() missing %d required positional argument%s: %s", name, #missing, #missing == 1 and "" or "s", list)
    end
    throw(Exc.TypeError, "%s() got bad arguments", name)
end
P.ARGERR = function(m, ...)
    local ok, e = pcall(ARGERR, m, ...)
    if not ok and type(e) == "table" then e[2] = 1 end
    error(e, 0)
end
py.argerr = ARGERR

local dict_new, dict_set, dict_len, dict_iter_kv

local function KWBIND(kw, m)
    local kwonly = m.kwonly
    local results = {}
    local n = 0
    if kwonly then
        for i = 1, #kwonly do
            local name = kwonly[i]
            local v = kw and kw[name]
            if v ~= nil then kw[name] = nil end
            n = n + 1
            results[n] = v
        end
        local missing = {}
        for i = 1, #kwonly do
            if results[i] == nil and m.kwreq and m.kwreq[kwonly[i]] then missing[#missing + 1] = "'" .. kwonly[i] .. "'" end
        end
        if #missing > 0 then
            local list
            if #missing == 1 then list = missing[1]
            elseif #missing == 2 then list = missing[1] .. " and " .. missing[2]
            else list = tconcat(missing, ", ", 1, #missing - 1) .. ", and " .. missing[#missing] end
            throw(Exc.TypeError, "%s() missing %d required keyword-only argument%s: %s", fname(m), #missing, #missing == 1 and "" or "s", list)
        end
    end
    if m.kwarg then
        local d = dict_new()
        if kw then
            local order = kw[0]
            if order then
                for i = 1, #order do
                    local name = order[i]
                    local v = kw[name]
                    if v ~= nil then dict_set(d, name, v) end
                end
            end
        end
        n = n + 1
        results[n] = d
    elseif kw then
        local order = kw[0]
        if order then
            for i = 1, #order do
                if kw[order[i]] ~= nil then
                    throw(Exc.TypeError, "%s() got an unexpected keyword argument '%s'", fname(m), order[i])
                end
            end
        end
    end
    return tunpack(results, 1, n)
end
P.KWBIND = function(kw, m)
    local results = table.pack(pcall(KWBIND, kw, m))
    if results[1] then return tunpack(results, 2, results.n) end
    local e = results[2]
    if type(e) == "table" then e[2] = 1 end
    error(e, 0)
end

call_kw = function(f, names, ...)
    local total = select("#", ...)
    local nkw = #names
    local npos = total - nkw
    local args = { ... }
    local kw = { [0] = {} }
    local order = kw[0]
    for i = 1, nkw do
        local name = names[i]
        order[i] = name
        kw[name] = args[npos + i]
        args[npos + i] = nil
    end
    return py.call_dict(f, args, npos, kw)
end
P.CALLKW = call_kw
py.call_kw = call_kw

function py.call_dict(f, args, npos, kw)
    local t = type(f)
    if t == "function" then
        local m = fmeta(f)
        if not m then
            if next(kw[0]) == nil then return f(tunpack(args, 1, npos)) end
            throw(Exc.TypeError, "%s() takes no keyword arguments", py.func_name(f))
        end
        return py.call_with_meta(f, m, args, npos, kw)
    end
    if t == "table" then
        local c = getmetatable(f)
        if c == MethodType then
            local a = { f[2] }
            for i = 1, npos do a[i + 1] = args[i] end
            return py.call_dict(f[1], a, npos + 1, kw)
        end
        if c and rawget(c, FLAGS) then
            local kwcall = c[FLAGS].kwcall
            if kwcall then return kwcall(f, args, npos, kw) end
            local metacall = c[FLAGS].metacall
            if metacall then
                local a = { f }
                for i = 1, npos do a[i + 1] = args[i] end
                return py.call_dict(metacall, a, npos + 1, kw)
            end
            if c[FLAGS].meta or c == TypeType then return py.type_call_kw(f, args, npos, kw) end
            local m = lookup(c, "__call__")
            if m then
                local a = { f }
                for i = 1, npos do a[i + 1] = args[i] end
                return py.call_dict(m, a, npos + 1, kw)
            end
        end
    end
    throw(Exc.TypeError, "'%s' object is not callable", type_name(f))
end

function py.func_name(f)
    local m = fmeta(f)
    if m then return m.name end
    local fa = func_attrs[f]
    if fa and fa.__name__ then return fa.__name__ end
    return "function"
end

local function clear_kw(...)
    R.kw = nil
    return ...
end

function py.call_with_meta(f, m, args, npos, kw)
    local params = m.args
    local nparams = #params
    local order = kw[0]
    local name = fname(m)
    local final = {}
    local nfinal = npos
    for i = 1, npos do final[i] = args[i] end
    local rest = nil
    local posonly = m.posonly or 0
    for i = 1, #order do
        local k = order[i]
        local v = kw[k]
        local placed = false
        for j = 1, nparams do
            if params[j] == k then
                if j <= posonly then
                    if not m.kwarg then
                        local names = {}
                        for o = 1, #order do
                            for q = 1, posonly do if params[q] == order[o] then names[#names + 1] = order[o] end end
                        end
                        throw(Exc.TypeError, "%s() got some positional-only arguments passed as keyword arguments: '%s'", name,
                            tconcat(names, ", "))
                    end
                    break
                end
                if j <= npos then throw(Exc.TypeError, "%s() got multiple values for argument '%s'", name, k) end
                final[j] = v
                if j > nfinal then nfinal = j end
                placed = true
                break
            end
        end
        if not placed then
            local isKwOnly = false
            if m.kwonly then
                for j = 1, #m.kwonly do if m.kwonly[j] == k then isKwOnly = true break end end
            end
            if not isKwOnly and not m.kwarg then
                throw(Exc.TypeError, "%s() got an unexpected keyword argument '%s'", name, k)
            end
            if not rest then rest = { [0] = {} } end
            rest[k] = v
            rest[0][#rest[0] + 1] = k
        end
    end
    if npos > nparams and not m.vararg then
        local given = npos
        local kwonlyGiven = 0
        if m.kwonly then
            for i = 1, #order do
                for j = 1, #m.kwonly do if m.kwonly[j] == order[i] then kwonlyGiven = kwonlyGiven + 1 end end
            end
        end
        local nreq = nparams - (m.ndefaults or 0)
        local takes = nreq == nparams and sformat("%d positional argument%s", nparams, nparams == 1 and "" or "s")
            or sformat("from %d to %d positional arguments", nreq, nparams)
        if kwonlyGiven > 0 then
            throw(Exc.TypeError, "%s() takes %s but %d positional argument%s (and %d keyword-only argument%s) were given", name, takes,
                given, given == 1 and "" or "s", kwonlyGiven, kwonlyGiven == 1 and "" or "s")
        end
        throw(Exc.TypeError, "%s() takes %s but %d %s given", name, takes, given, given == 1 and "was" or "were")
    end
    if m.vararg and nfinal < npos then nfinal = npos end
    if m.kwonly or m.kwarg then
        R.kw = rest
        if m.builtin then return clear_kw(f(tunpack(final, 1, nfinal))) end
    end
    return f(tunpack(final, 1, nfinal))
end

local function CALLX(f, args, kwargs)
    if kwargs == nil or dict_len(kwargs) == 0 then
        return f(tunpack(args, 1, #args))
    end
    local kw = { [0] = {} }
    for k, v in dict_iter_kv(kwargs) do
        if type(k) ~= "string" then throw(Exc.TypeError, "keywords must be strings") end
        kw[k] = v
        kw[0][#kw[0] + 1] = k
    end
    local a = {}
    for i = 1, #args do a[i] = args[i] end
    return py.call_dict(f, a, #args, kw)
end
P.CALLX = CALLX
py.callx = CALLX

local function CMKW(o, k, names, ...)
    local t = type(o)
    local f
    if t == "string" then
        local m = StrType[k]
        if m then return call_kw(m, names, o, ...) end
    end
    local c = getmetatable(o)
    if c and c ~= STRMT and rawget(c, FLAGS) then
        local m = c[k]
        if m ~= nil and o[k] == nil then return call_kw(m, names, o, ...) end
    end
    f = GA(o, k)
    return call_kw(f, names, ...)
end
P.CMKW = CMKW

local function CMX(o, k, args, kwargs)
    return CALLX(GA(o, k), args, kwargs)
end
P.CMX = CMX

P.RECERR = function()
    R[1] = R[1] + 1
    local e = py.new_exc(Exc.RecursionError, "maximum recursion depth exceeded")
    e[2] = 1
    error(e, 0)
end
P.RECERR0 = function()
    R[1] = R[1] + 1
    throw(Exc.RecursionError, "maximum recursion depth exceeded")
end

P.UNB = function(name)
    throw(Exc.UnboundLocalError, "local variable '%s' referenced before assignment", name)
end
P.FREEUNB = function(name)
    throw(Exc.NameError, "free variable '%s' referenced before assignment in enclosing scope", name)
end

local NotImplemented
do

local binop_slow

local function int_result(x)
    if x < LIMIT and x > -LIMIT then return x end
    return big.from_number(x)
end
py.int_result = int_result

local function float_pair(a, b)
    local x, y
    if type(a) == "number" then x = a elseif getmetatable(a) == FloatType and not a[2] then x = a[1] else return nil end
    if type(b) == "number" then y = b elseif getmetatable(b) == FloatType and not b[2] then y = b[1] else return nil end
    return x, y
end

local function ADD(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a + b
        if r % 1 ~= 0 then return r end
        if a % 1 == 0 and b % 1 == 0 then
            if r < LIMIT and r > -LIMIT then return r end
            return big.add(a, b)
        end
        return box(r)
    end
    if type(a) == "string" and type(b) == "string" then return a .. b end
    local x, y = float_pair(a, b)
    if x then
        local r = x + y
        if r % 1 ~= 0 then return r end
        if r ~= 0 then return box(r) end
    end
    return binop_slow("+", a, b)
end
local function SUB(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a - b
        if r % 1 ~= 0 then return r end
        if a % 1 == 0 and b % 1 == 0 then
            if r < LIMIT and r > -LIMIT then return r end
            return big.sub(a, b)
        end
        return box(r)
    end
    local x, y = float_pair(a, b)
    if x then
        local r = x - y
        if r % 1 ~= 0 then return r end
        if r ~= 0 then return box(r) end
    end
    return binop_slow("-", a, b)
end
local function MUL(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a * b
        if r % 1 ~= 0 then return r end
        if a % 1 == 0 and b % 1 == 0 then
            if r < LIMIT and r > -LIMIT then return r end
            return big.mul(a, b)
        end
        if r == 0 then return zero((a < 0) ~= (b < 0)) end
        return box(r)
    end
    local x, y = float_pair(a, b)
    if x then
        local r = x * y
        if r % 1 ~= 0 then return r end
        if r ~= 0 then return box(r) end
    end
    return binop_slow("*", a, b)
end
local function DIV(a, b)
    if type(a) == "number" and type(b) == "number" then
        if b == 0 then
            if a % 1 == 0 and b % 1 == 0 then throw(Exc.ZeroDivisionError, "division by zero") end
            throw(Exc.ZeroDivisionError, "float division by zero")
        end
        local r = a / b
        if r % 1 ~= 0 then return r end
        if r == 0 then return zero((a < 0) ~= (b < 0)) end
        return box(r)
    end
    return binop_slow("/", a, b)
end
local function FDIV(a, b)
    if type(a) == "number" and type(b) == "number" and a % 1 == 0 and b % 1 == 0 then
        if b == 0 then throw(Exc.ZeroDivisionError, "integer division or modulo by zero") end
        return floor(a / b)
    end
    return binop_slow("//", a, b)
end
local function MOD(a, b)
    if type(a) == "number" and type(b) == "number" and a % 1 == 0 and b % 1 == 0 then
        if b == 0 then throw(Exc.ZeroDivisionError, "integer division or modulo by zero") end
        if a < 4503599627370496 and a > -4503599627370496 and b < 4503599627370496 and b > -4503599627370496 then
            return a % b
        end
        local r = fmod(a, b)
        if r ~= 0 and (r < 0) ~= (b < 0) then r = r + b end
        return r
    end
    if type(a) == "string" then return py.str_mod(a, b) end
    return binop_slow("%", a, b)
end
P.ADD, P.SUB, P.MUL, P.DIV, P.FDIV, P.MOD = ADD, SUB, MUL, DIV, FDIV, MOD
py.add, py.sub, py.mul, py.div, py.fdiv, py.mod = ADD, SUB, MUL, DIV, FDIV, MOD

local function int_pow(a, e)
    if type(a) == "number" and type(e) == "number" then
        local result, base, n = 1, a, e
        local exact = true
        while n > 0 do
            if n % 2 == 1 then
                result = result * base
                if result >= LIMIT or result <= -LIMIT then exact = false break end
            end
            n = floor(n / 2)
            if n > 0 then
                base = base * base
                if base >= LIMIT or base <= -LIMIT then exact = false break end
            end
        end
        if exact then return result end
    end
    if type(e) ~= "number" then
        if a == 0 or a == 1 then return a end
        if a == -1 then
            local _, r = big.divmod(e, 2)
            return r == 0 and 1 or -1
        end
        throw(Exc.OverflowError, "exponent too large")
    end
    return big.pow(a, e)
end
py.int_pow = int_pow

local float_pow

local function POW(a, b)
    if type(a) == "number" and type(b) == "number" and a % 1 == 0 and b % 1 == 0 and b >= 0 then
        return int_pow(a, b)
    end
    return binop_slow("**", a, b)
end
P.POW = POW
py.pow = POW

float_pow = function(x, y)
    if x == 0 and y < 0 then throw(Exc.ZeroDivisionError, "0.0 cannot be raised to a negative power") end
    if x < 0 and y % 1 ~= 0 and y == y and y ~= huge and y ~= -huge then
        return py.complex_pow(x, y)
    end
    local r = x ^ y
    if r == huge or r == -huge then
        if x ~= huge and x ~= -huge and y ~= huge and y ~= -huge then throw(Exc.OverflowError, "(34, 'Result too large')") end
    end
    return r
end
py.float_pow = float_pow

local band32, bor32, bxor32 = bit32.band, bit32.bor, bit32.bxor
local TWO32 = 4294967296

local function bitop_small(a, b, op)
    if a >= 0 and b >= 0 and a < TWO32 and b < TWO32 then return op(a, b) end
    local ahi, alo = floor(a / TWO32), a % TWO32
    local bhi, blo = floor(b / TWO32), b % TWO32
    local hi = op(ahi % TWO32, bhi % TWO32)
    if hi >= 2147483648 then hi = hi - TWO32 end
    return hi * TWO32 + op(alo, blo)
end

local function BAND(a, b)
    if type(a) == "number" and type(b) == "number" and a % 1 == 0 and b % 1 == 0 then return bitop_small(a, b, band32) end
    if a == true or a == false then
        if b == true or b == false then return a and b end
    end
    return binop_slow("&", a, b)
end
local function BOR(a, b)
    if type(a) == "number" and type(b) == "number" and a % 1 == 0 and b % 1 == 0 then return bitop_small(a, b, bor32) end
    if a == true or a == false then
        if b == true or b == false then return a or b end
    end
    return binop_slow("|", a, b)
end
local function BXOR(a, b)
    if type(a) == "number" and type(b) == "number" and a % 1 == 0 and b % 1 == 0 then return bitop_small(a, b, bxor32) end
    if a == true or a == false then
        if b == true or b == false then return a ~= b end
    end
    return binop_slow("^", a, b)
end
local function SHL(a, b)
    if type(a) == "number" and type(b) == "number" and a % 1 == 0 and b % 1 == 0 then
        if b < 0 then throw(Exc.ValueError, "negative shift count") end
        if b < 53 then
            local r = a * 2 ^ b
            if r < LIMIT and r > -LIMIT then return r end
        end
        if a == 0 then return 0 end
        return big.lshift(a, b)
    end
    return binop_slow("<<", a, b)
end
local function SHR(a, b)
    if type(a) == "number" and type(b) == "number" and a % 1 == 0 and b % 1 == 0 then
        if b < 0 then throw(Exc.ValueError, "negative shift count") end
        if b >= 60 then return a < 0 and -1 or 0 end
        return floor(a / 2 ^ b)
    end
    return binop_slow(">>", a, b)
end
local function MATMUL(a, b) return binop_slow("@", a, b) end
P.BAND, P.BOR, P.BXOR, P.SHL, P.SHR, P.MATMUL = BAND, BOR, BXOR, SHL, SHR, MATMUL
py.band, py.bor, py.bxor, py.shl, py.shr = BAND, BOR, BXOR, SHL, SHR

local function NEG(a)
    if type(a) == "number" then
        if a == 0 then return 0 end
        return -a
    end
    local k = numkind(a)
    if k == "float" then
        local v = floatval(a) or tonum(a)
        if v == 0 then return zero(not isnegzero(a)) end
        return F(-v)
    end
    if k == "int" or k == "bool" then return big.neg(intval(a)) end
    return py.unary("__neg__", a, "-")
end
local function POS(a)
    if type(a) == "number" then return a end
    local k = numkind(a)
    if k == "bool" then return a and 1 or 0 end
    if k == "int" then return intval(a) end
    if k == "float" then
        if getmetatable(a) == FloatType then return a end
        return F(tonum(a))
    end
    return py.unary("__pos__", a, "+")
end
local function INV(a)
    if type(a) == "number" and a % 1 == 0 then return -a - 1 end
    local k = numkind(a)
    if k == "int" or k == "bool" then return big.invert(intval(a)) end
    return py.unary("__invert__", a, "~")
end
P.NEG, P.POS, P.INV = NEG, POS, INV
py.neg, py.pos, py.inv = NEG, POS, INV

function py.unary(name, a, sym)
    local c = typeof(a)
    local m = lookup(c, name)
    if m then return m(a) end
    throw(Exc.TypeError, "bad operand type for unary %s: '%s'", sym, type_name(a))
end

local NUMOPS = {}
py.NUMOPS = NUMOPS

local function float_binop(op, x, y, xneg0, yneg0)
    if op == "+" then
        local r = x + y
        if r == 0 then return zero(xneg0 and yneg0) end
        return F(r)
    elseif op == "-" then
        local r = x - y
        if r == 0 then return zero(xneg0 and not yneg0 and y == 0) end
        return F(r)
    elseif op == "*" then
        local r = x * y
        if r == 0 then
            local xn = x < 0 or xneg0
            local yn = y < 0 or yneg0
            return zero(xn ~= yn)
        end
        return F(r)
    elseif op == "/" then
        if y == 0 then throw(Exc.ZeroDivisionError, "float division by zero") end
        local r = x / y
        if r == 0 then
            local xn = x < 0 or xneg0
            local yn = y < 0 or yneg0
            return zero(xn ~= yn)
        end
        return F(r)
    elseif op == "//" then
        if y == 0 then throw(Exc.ZeroDivisionError, "float floor division by zero") end
        local mod = fmod(x, y)
        local div = (x - mod) / y
        if mod ~= 0 then
            if (y < 0) ~= (mod < 0) then div = div - 1 end
        end
        local fd
        if div ~= 0 then
            fd = floor(div)
            if div - fd > 0.5 then fd = fd + 1 end
        else
            local xn = x < 0 or xneg0
            local yn = y < 0 or yneg0
            return zero(xn ~= yn)
        end
        return F(fd)
    elseif op == "%" then
        if y == 0 then throw(Exc.ZeroDivisionError, "float modulo") end
        local mod = fmod(x, y)
        if mod ~= 0 then
            if (y < 0) ~= (mod < 0) then mod = mod + y end
        else
            return zero(y < 0 or yneg0)
        end
        return F(mod)
    elseif op == "**" then
        if xneg0 and y % 1 == 0 and y % 2 == 1 then
            if y < 0 then throw(Exc.ZeroDivisionError, "0.0 cannot be raised to a negative power") end
            return NZ
        end
        local r = float_pow(x, y)
        if type(r) == "table" then return r end
        return F(r)
    end
    return nil
end
py.float_binop = float_binop

local function int_binop(op, a, b)
    if op == "+" then return big.add(a, b)
    elseif op == "-" then return big.sub(a, b)
    elseif op == "*" then return big.mul(a, b)
    elseif op == "//" then
        if b == 0 then throw(Exc.ZeroDivisionError, "integer division or modulo by zero") end
        local q = big.divmod(a, b)
        return q
    elseif op == "%" then
        if b == 0 then throw(Exc.ZeroDivisionError, "integer division or modulo by zero") end
        local _, r = big.divmod(a, b)
        return r
    elseif op == "/" then
        if b == 0 then throw(Exc.ZeroDivisionError, "division by zero") end
        if type(a) == "number" and type(b) == "number" then
            local r = a / b
            if r == 0 then return zero((a < 0) ~= (b < 0)) end
            return F(r)
        end
        return py.int_truediv(a, b)
    elseif op == "**" then
        if big.is_neg(b) then
            local x, y = big.to_number(a), big.to_number(b)
            if x == 0 then throw(Exc.ZeroDivisionError, "0.0 cannot be raised to a negative power") end
            return F(x ^ y)
        end
        return int_pow(a, b)
    elseif op == "&" then return big.band(a, b)
    elseif op == "|" then return big.bor(a, b)
    elseif op == "^" then return big.bxor(a, b)
    elseif op == "<<" then
        if big.is_neg(b) then throw(Exc.ValueError, "negative shift count") end
        if type(b) ~= "number" then throw(Exc.OverflowError, "too many digits in integer") end
        return big.lshift(a, b)
    elseif op == ">>" then
        if big.is_neg(b) then throw(Exc.ValueError, "negative shift count") end
        if type(b) ~= "number" then return big.is_neg(a) and -1 or 0 end
        return big.rshift(a, b)
    end
    return nil
end
py.int_binop = int_binop

function py.int_truediv(a, b)
    local x, y = big.to_number(a), big.to_number(b)
    if (type(a) == "number" or big.bit_length(a) <= 53) and (type(b) == "number" or big.bit_length(b) <= 53) then
        return F(x / y)
    end
    local neg = big.is_neg(a) ~= big.is_neg(b)
    local aa, bb = big.abs(a), big.abs(b)
    local shift = big.bit_length(bb) - big.bit_length(aa) + 55
    local num, den = aa, bb
    if shift > 0 then num = big.lshift(aa, shift) else den = big.lshift(bb, -shift) end
    local q, r = big.divmod(num, den)
    local qn = big.to_number(q)
    if r ~= 0 and qn % 2 == 0 then qn = qn + 1 end
    local result = big.to_number(q) * 2 ^ (-shift)
    if r ~= 0 then
        result = qn * 2 ^ (-shift)
    end
    if result == huge then throw(Exc.OverflowError, "integer division result too large for a float") end
    return F(neg and -result or result)
end

local OPNAMES = {
    ["+"] = { "__add__", "__radd__" }, ["-"] = { "__sub__", "__rsub__" }, ["*"] = { "__mul__", "__rmul__" },
    ["/"] = { "__truediv__", "__rtruediv__" }, ["//"] = { "__floordiv__", "__rfloordiv__" }, ["%"] = { "__mod__", "__rmod__" },
    ["**"] = { "__pow__", "__rpow__" }, ["@"] = { "__matmul__", "__rmatmul__" }, ["<<"] = { "__lshift__", "__rlshift__" },
    [">>"] = { "__rshift__", "__rrshift__" }, ["&"] = { "__and__", "__rand__" }, ["|"] = { "__or__", "__ror__" },
    ["^"] = { "__xor__", "__rxor__" },
}
py.OPNAMES = OPNAMES

local function op_error(op, a, b)
    if op == "+" and type(a) == "string" then
        throw(Exc.TypeError, 'can only concatenate str (not "%s") to str', type_name(b))
    end
    if op == "+" and getmetatable(a) == ListType and type(b) ~= "table" or (op == "+" and getmetatable(a) == ListType and not isinstance(b, ListType)) then
        throw(Exc.TypeError, 'can only concatenate list (not "%s") to list', type_name(b))
    end
    if op == "+" and getmetatable(a) == TupleType and not isinstance(b, TupleType) then
        throw(Exc.TypeError, 'can only concatenate tuple (not "%s") to tuple', type_name(b))
    end
    if op == "**" then
        throw(Exc.TypeError, "unsupported operand type(s) for ** or pow(): '%s' and '%s'", type_name(a), type_name(b))
    end
    throw(Exc.TypeError, "unsupported operand type(s) for %s: '%s' and '%s'", op, type_name(a), type_name(b))
end
py.op_error = op_error

binop_slow = function(op, a, b)
    local ka, kb = numkind(a), numkind(b)
    if ka and kb then
        local ca, cb = typeof(a), typeof(b)
        local builtinA = ca == IntType or ca == FloatType or ca == BoolType
        local builtinB = cb == IntType or cb == FloatType or cb == BoolType
        if builtinA and builtinB or not (lookup(ca, OPNAMES[op][1]) ~= lookup(IntType, OPNAMES[op][1]) and not builtinA)
            and not (not builtinB and lookup(cb, OPNAMES[op][2]) ~= lookup(IntType, OPNAMES[op][2]) and lookup(cb, OPNAMES[op][2]) ~= lookup(FloatType, OPNAMES[op][2])) then
            if ka == "float" or kb == "float" then
                if op == "&" or op == "|" or op == "^" or op == "<<" or op == ">>" then return op_error(op, a, b) end
                local x = floatval(a) or tonum(a)
                local y = floatval(b) or tonum(b)
                if ka ~= "float" and type(intval(a)) == "table" then
                    x = big.to_number(intval(a))
                    if x == huge or x == -huge then throw(Exc.OverflowError, "int too large to convert to float") end
                end
                if kb ~= "float" and type(intval(b)) == "table" then
                    y = big.to_number(intval(b))
                    if y == huge or y == -huge then throw(Exc.OverflowError, "int too large to convert to float") end
                end
                return float_binop(op, x, y, isnegzero(a), isnegzero(b))
            end
            local x, y = intval(a), intval(b)
            if ka == "bool" and kb == "bool" then
                if op == "&" then return a and b end
                if op == "|" then return a or b end
                if op == "^" then return a ~= b end
            end
            return int_binop(op, x, y)
        end
    end
    local names = OPNAMES[op]
    local ca, cb = typeof(a), typeof(b)
    if cb ~= ca and cb[MROSET][ca] then
        local rm = lookup(cb, names[2])
        if rm and rm ~= lookup(ca, names[2]) then
            local r = rm(b, a)
            if r ~= NotImplemented then return r end
        end
    end
    local lm = lookup(ca, names[1])
    if lm then
        local r = lm(a, b)
        if r ~= NotImplemented then return r end
    end
    if cb ~= ca then
        local rm = lookup(cb, names[2])
        if rm then
            local r = rm(b, a)
            if r ~= NotImplemented then return r end
        end
    end
    return op_error(op, a, b)
end
py.binop = binop_slow

local INAMES = {
    ["+"] = "__iadd__", ["-"] = "__isub__", ["*"] = "__imul__", ["/"] = "__itruediv__", ["//"] = "__ifloordiv__",
    ["%"] = "__imod__", ["**"] = "__ipow__", ["@"] = "__imatmul__", ["<<"] = "__ilshift__", [">>"] = "__irshift__",
    ["&"] = "__iand__", ["|"] = "__ior__", ["^"] = "__ixor__",
}
local function inplace(op, fallback)
    local name = INAMES[op]
    return function(a, b)
        if type(a) == "table" then
            local c = getmetatable(a)
            if c and rawget(c, FLAGS) then
                local m = lookup(c, name)
                if m then
                    local r = m(a, b)
                    if r ~= NotImplemented then return r end
                end
            end
        end
        return fallback(a, b)
    end
end
local function IADD(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a + b
        if r % 1 ~= 0 then return r end
        if a % 1 == 0 and b % 1 == 0 then
            if r < LIMIT and r > -LIMIT then return r end
            return big.add(a, b)
        end
        return box(r)
    end
    if type(a) == "string" and type(b) == "string" then return a .. b end
    if type(a) == "number" and getmetatable(b) == FloatType then return ADD(a, b) end
    if type(a) == "table" then
        local c = getmetatable(a)
        if c == ListType then
            return py.list_iadd(a, b)
        end
        if c == FloatType then return ADD(a, b) end
        if c and rawget(c, FLAGS) then
            local m = lookup(c, "__iadd__")
            if m then
                local r = m(a, b)
                if r ~= NotImplemented then return r end
            end
        end
    end
    return binop_slow("+", a, b)
end
local isub_slow = inplace("-", SUB)
local function ISUB(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a - b
        if r % 1 ~= 0 then return r end
        if a % 1 == 0 and b % 1 == 0 then
            if r < LIMIT and r > -LIMIT then return r end
            return big.sub(a, b)
        end
        return box(r)
    end
    return isub_slow(a, b)
end
P.IADD, P.ISUB = IADD, ISUB
P.IMUL = inplace("*", MUL)
P.IDIV = inplace("/", DIV)
P.IFDIV = inplace("//", FDIV)
P.IMOD = inplace("%", MOD)
P.IPOW = inplace("**", POW)
P.IMATMUL = inplace("@", MATMUL)
P.ISHL = inplace("<<", SHL)
P.ISHR = inplace(">>", SHR)
P.IBAND = inplace("&", BAND)
P.IBOR = inplace("|", BOR)
P.IBXOR = inplace("^", BXOR)

end

local function truth_slow(x)
    local c = getmetatable(x)
    if c == ListType or c == TupleType then return x[1] ~= nil end
    if not (c and rawget(c, FLAGS)) then return true end
    local f = c[FLAGS]
    local tf = f.truth
    if tf then return tf(x) end
    local m = lookup(c, "__bool__")
    if m then
        local r = m(x)
        if r ~= true and r ~= false then
            throw(Exc.TypeError, "__bool__ should return bool, returned %s", type_name(r))
        end
        return r
    end
    m = lookup(c, "__len__")
    if m then
        local n = m(x)
        local v = intval(n)
        if v == nil then throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", type_name(n)) end
        if big.is_neg(v) then throw(Exc.ValueError, "__len__() should return >= 0") end
        return v ~= 0
    end
    return true
end

local function T(x)
    if x == true then return true end
    if x == false or x == None or x == 0 or x == "" then return false end
    local c = getmetatable(x)
    if c == nil or c == STRMT then return true end
    return truth_slow(x)
end
P.T = T
py.truth = T

do

local eq_slow, lt_slow

local function EQ(a, b)
    if a == b then
        if type(a) ~= "table" then return true end
        local c = getmetatable(a)
        if c == NoneType or c == ListType or c == TupleType or c == DictType then return true end
        return eq_slow(a, b)
    end
    local ta, tb = type(a), type(b)
    if ta == tb and (ta == "number" or ta == "string") then return false end
    if ta ~= "table" and tb ~= "table" then
        if ta == "boolean" and tb == "number" then return (a and 1 or 0) == b end
        if ta == "number" and tb == "boolean" then return a == (b and 1 or 0) end
        return false
    end
    return eq_slow(a, b)
end
P.EQ = EQ
py.eq = EQ

local function NE(a, b)
    if a == b then
        if type(a) ~= "table" then return false end
        local c = getmetatable(a)
        if c == NoneType or c == ListType or c == TupleType or c == DictType then return false end
        return py.ne_slow(a, b)
    end
    local ta, tb = type(a), type(b)
    if ta == tb and (ta == "number" or ta == "string") then return true end
    if ta ~= "table" and tb ~= "table" then
        if ta == "boolean" and tb == "number" then return (a and 1 or 0) ~= b end
        if ta == "number" and tb == "boolean" then return a ~= (b and 1 or 0) end
        return true
    end
    return py.ne_slow(a, b)
end
P.NE = NE
py.ne = NE

local function LT(a, b)
    local ta, tb = type(a), type(b)
    if ta == "number" and tb == "number" then return a < b end
    if ta == "string" and tb == "string" then return a < b end
    return lt_slow("<", a, b)
end
local function LE(a, b)
    local ta, tb = type(a), type(b)
    if ta == "number" and tb == "number" then return a <= b end
    if ta == "string" and tb == "string" then return a <= b end
    return lt_slow("<=", a, b)
end
local function GT(a, b)
    local ta, tb = type(a), type(b)
    if ta == "number" and tb == "number" then return a > b end
    if ta == "string" and tb == "string" then return a > b end
    return lt_slow(">", a, b)
end
local function GE(a, b)
    local ta, tb = type(a), type(b)
    if ta == "number" and tb == "number" then return a >= b end
    if ta == "string" and tb == "string" then return a >= b end
    return lt_slow(">=", a, b)
end
P.LT, P.LE, P.GT, P.GE = LT, LE, GT, GE
py.lt, py.le, py.gt, py.ge = LT, LE, GT, GE

P.BEQ = function(a, b)
    local r = EQ(a, b)
    if r == true or r == false then return r end
    return T(r)
end
P.BNE = function(a, b)
    local r = NE(a, b)
    if r == true or r == false then return r end
    return T(r)
end
P.BLT = function(a, b)
    if type(a) == "number" and type(b) == "number" then return a < b end
    local r = LT(a, b)
    if r == true or r == false then return r end
    return T(r)
end
P.BLE = function(a, b)
    if type(a) == "number" and type(b) == "number" then return a <= b end
    local r = LE(a, b)
    if r == true or r == false then return r end
    return T(r)
end
P.BGT = function(a, b)
    if type(a) == "number" and type(b) == "number" then return a > b end
    local r = GT(a, b)
    if r == true or r == false then return r end
    return T(r)
end
P.BGE = function(a, b)
    if type(a) == "number" and type(b) == "number" then return a >= b end
    local r = GE(a, b)
    if r == true or r == false then return r end
    return T(r)
end

local CMPNAMES = { ["<"] = { "__lt__", "__gt__" }, ["<="] = { "__le__", "__ge__" }, [">"] = { "__gt__", "__lt__" }, [">="] = { "__ge__", "__le__" } }
py.CMPNAMES = CMPNAMES

local function num_compare(op, a, b)
    local x, y = intval(a), intval(b)
    if x == nil or y == nil or type(x) == "table" or type(y) == "table" then
        local c = py.num_cmp(a, b)
        if c == nil then return false end
        if op == "<" then return c < 0 elseif op == "<=" then return c <= 0 elseif op == ">" then return c > 0 else return c >= 0 end
    end
    if op == "<" then return x < y elseif op == "<=" then return x <= y elseif op == ">" then return x > y else return x >= y end
end

function py.num_cmp(a, b)
    local ka, kb = numkind(a), numkind(b)
    local x, y
    if ka == "float" then x = floatval(a) or tonum(a) else x = intval(a) end
    if kb == "float" then y = floatval(b) or tonum(b) else y = intval(b) end
    if type(x) == "number" and type(y) == "number" then
        if x ~= x or y ~= y then return nil end
        if x < y then return -1 elseif x > y then return 1 else return 0 end
    end
    if type(x) == "number" and (x ~= x) then return nil end
    if type(y) == "number" and (y ~= y) then return nil end
    if type(x) == "number" and (x == huge or x == -huge) then return x > 0 and 1 or -1 end
    if type(y) == "number" and (y == huge or y == -huge) then return y > 0 and -1 or 1 end
    if ka == "float" then
        local c = py.num_cmp(b, a)
        return c and -c
    end
    if kb == "float" and y % 1 ~= 0 then
        local fl = floor(y)
        local c = big.cmp(x, big.from_number(fl))
        if c <= 0 then return -1 end
        return 1
    end
    if type(y) == "number" then y = big.from_number(y) end
    if type(x) == "number" then x = big.from_number(x) end
    return big.cmp(x, y)
end

local function sequence_compare(op, a, b)
    local na, nb = #a, #b
    local n = na < nb and na or nb
    for i = 1, n do
        local x, y = a[i], b[i]
        if not (x == y and type(x) ~= "table") and not P.BEQ(x, y) then
            if op == "<" then return LT(x, y)
            elseif op == "<=" then return LE(x, y)
            elseif op == ">" then return GT(x, y)
            else return GE(x, y) end
        end
    end
    if op == "<" then return na < nb elseif op == "<=" then return na <= nb elseif op == ">" then return na > nb else return na >= nb end
end
py.sequence_compare = sequence_compare

lt_slow = function(op, a, b)
    local ka, kb = numkind(a), numkind(b)
    local ca, cb = typeof(a), typeof(b)
    if ka and kb and (ca == IntType or ca == FloatType or ca == BoolType or not lookup(ca, CMPNAMES[op][1]) or lookup(ca, CMPNAMES[op][1]) == lookup(IntType, CMPNAMES[op][1]) or lookup(ca, CMPNAMES[op][1]) == lookup(FloatType, CMPNAMES[op][1]))
        and (cb == IntType or cb == FloatType or cb == BoolType or not lookup(cb, CMPNAMES[op][2]) or lookup(cb, CMPNAMES[op][2]) == lookup(IntType, CMPNAMES[op][2]) or lookup(cb, CMPNAMES[op][2]) == lookup(FloatType, CMPNAMES[op][2])) then
        return num_compare(op, a, b)
    end
    if (ca == ListType and cb == ListType) or (ca == TupleType and cb == TupleType) then
        return sequence_compare(op, a, b)
    end
    local names = CMPNAMES[op]
    if cb ~= ca and cb[MROSET][ca] then
        local rm = lookup(cb, names[2])
        if rm then
            local r = rm(b, a)
            if r ~= NotImplemented then return r end
        end
    end
    local lm = lookup(ca, names[1])
    if lm then
        local r = lm(a, b)
        if r ~= NotImplemented then return r end
    end
    local rm = lookup(cb, names[2])
    if rm then
        local r = rm(b, a)
        if r ~= NotImplemented then return r end
    end
    throw(Exc.TypeError, "'%s' not supported between instances of '%s' and '%s'", op, type_name(a), type_name(b))
end
py.compare = lt_slow

eq_slow = function(a, b)
    local ka, kb = numkind(a), numkind(b)
    local ca, cb = typeof(a), typeof(b)
    if ka and kb and (ca == IntType or ca == FloatType or ca == BoolType or rawget(ca[CACHE], "__eq__") == nil and lookup(ca, "__eq__") == lookup(IntType, "__eq__"))
        and (cb == IntType or cb == FloatType or cb == BoolType or lookup(cb, "__eq__") == lookup(IntType, "__eq__") or lookup(cb, "__eq__") == lookup(FloatType, "__eq__")) then
        local c = py.num_cmp(a, b)
        return c == 0
    end
    if ca == cb and (ca == ListType or ca == TupleType) then
        if a == b then return true end
        local n = #a
        if n ~= #b then return false end
        for i = 1, n do
            local x, y = a[i], b[i]
            if not (x == y and type(x) ~= "table") and not P.BEQ(x, y) then return false end
        end
        return true
    end
    if cb ~= ca and cb[MROSET][ca] then
        local rm = lookup(cb, "__eq__")
        if rm then
            local r = rm(b, a)
            if r ~= NotImplemented then return r end
        end
    end
    local lm = lookup(ca, "__eq__")
    if lm then
        local r = lm(a, b)
        if r ~= NotImplemented then return r end
    end
    local rm = lookup(cb, "__eq__")
    if rm then
        local r = rm(b, a)
        if r ~= NotImplemented then return r end
    end
    return rawequal(a, b)
end
py.eq_slow = eq_slow

function py.ne_slow(a, b)
    local ca, cb = typeof(a), typeof(b)
    local ka, kb = numkind(a), numkind(b)
    if ka and kb and (ca == IntType or ca == FloatType or ca == BoolType) and (cb == IntType or cb == FloatType or cb == BoolType) then
        local c = py.num_cmp(a, b)
        return c ~= 0
    end
    if cb ~= ca and cb[MROSET][ca] then
        local rm = lookup(cb, "__ne__")
        if rm then
            local r = rm(b, a)
            if r ~= NotImplemented then return r end
        end
    end
    local lm = lookup(ca, "__ne__")
    if lm then
        local r = lm(a, b)
        if r ~= NotImplemented then return r end
    end
    local rm = lookup(cb, "__ne__")
    if rm then
        local r = rm(b, a)
        if r ~= NotImplemented then return r end
    end
    return not rawequal(a, b)
end

local function IN(container, item)
    local c = getmetatable(container)
    if c == STRMT then
        if type(item) ~= "string" then
            throw(Exc.TypeError, "'in <string>' requires string as left operand, not %s", type_name(item))
        end
        return sfind(container, item, 1, true) ~= nil
    end
    if c == ListType or c == TupleType then
        for i = 1, #container do
            local x = container[i]
            if x == item or P.BEQ(x, item) then return true end
        end
        return false
    end
    return py.contains_slow(container, item)
end
P.IN = IN
py.contains = IN

end

local function int_str(x)
    if type(x) == "number" then return sformat("%d", x) end
    return big.tostring(x, 10)
end
py.int_str = int_str

local float_repr

local function ESCAPES()
    local t = {}
    for i = 0, 255 do
        local c = schar(i)
        if i == 9 then t[c] = "\\t"
        elseif i == 10 then t[c] = "\\n"
        elseif i == 13 then t[c] = "\\r"
        elseif i == 92 then t[c] = "\\\\"
        elseif i < 32 or i == 127 then t[c] = sformat("\\x%02x", i)
        elseif i >= 128 and i < 160 then t[c] = sformat("\\x%02x", i)
        else t[c] = c end
    end
    return t
end
local escapes = ESCAPES()

local function printable_cp(cp)
    if cp < 0xA1 then return cp >= 0x20 and cp < 0x7F end
    if cp == 0xAD then return false end
    if cp >= 0x2028 and cp <= 0x202F then return cp == 0x202F end
    if cp == 0x2060 or cp == 0xFEFF or (cp >= 0x200B and cp <= 0x200F) then return false end
    if cp >= 0xD800 and cp <= 0xDFFF then return false end
    if cp >= 0xE000 and cp <= 0xF8FF then return false end
    return true
end
py.printable_cp = printable_cp

local function utf8_at(s, i)
    local c = sbyte(s, i)
    local n, cp
    if c >= 0xC2 and c <= 0xDF then n, cp = 2, c - 0xC0
    elseif c >= 0xE0 and c <= 0xEF then n, cp = 3, c - 0xE0
    elseif c >= 0xF0 and c <= 0xF4 then n, cp = 4, c - 0xF0
    else return nil end
    if i + n - 1 > #s then return nil end
    for k = 1, n - 1 do
        local d = sbyte(s, i + k)
        if d < 0x80 or d > 0xBF then return nil end
        cp = cp * 64 + (d - 0x80)
    end
    if (n == 3 and cp < 0x800) or (n == 4 and (cp < 0x10000 or cp > 0x10FFFF)) then return nil end
    return n, cp
end
py.utf8_at = utf8_at

local function escape_cp(cp)
    if cp < 0x100 then return sformat("\\x%02x", cp) end
    if cp < 0x10000 then return sformat("\\u%04x", cp) end
    return sformat("\\U%08x", cp)
end

local function str_repr(s, ascii_only)
    local quote = "'"
    if sfind(s, "'", 1, true) and not sfind(s, '"', 1, true) then quote = '"' end
    if not sfind(s, "[%c\\'\128-\255]") then return quote .. s .. quote end
    local out, n = {}, 0
    local i, len = 1, #s
    while i <= len do
        local c = sbyte(s, i)
        local piece
        local step = 1
        if c >= 0x80 then
            local size, cp = utf8_at(s, i)
            if size then
                step = size
                if ascii_only or not printable_cp(cp) then piece = escape_cp(cp) else piece = ssub(s, i, i + size - 1) end
            elseif ascii_only or c < 0xA1 or c == 0xAD then
                piece = sformat("\\x%02x", c)
            else
                piece = schar(c)
            end
        elseif c == 39 and quote == "'" then
            piece = "\\'"
        else
            piece = escapes[schar(c)]
        end
        n = n + 1
        out[n] = piece
        i = i + step
    end
    return quote .. tconcat(out) .. quote
end
py.str_repr = str_repr

repr = function(x)
    local t = type(x)
    if t == "string" then return str_repr(x) end
    if t == "number" then
        if x % 1 == 0 then return sformat("%d", x) end
        return float_repr(x)
    end
    if t == "boolean" then return x and "True" or "False" end
    if x == None then return "None" end
    local c = typeof(x)
    local m = lookup(c, "__repr__")
    local r = m(x)
    if type(r) ~= "string" then
        throw(Exc.TypeError, "__repr__ returned non-string (type %s)", type_name(r))
    end
    return r
end
py.repr = repr
P.REPR = repr

local small_int_text = {}
str = function(x)
    local t = type(x)
    if t == "string" then return x end
    if t == "number" then
        if x % 1 == 0 then
            local s = small_int_text[x]
            if s then return s end
            s = sformat("%d", x)
            if x >= -1000 and x <= 10000 then small_int_text[x] = s end
            return s
        end
        return float_repr(x)
    end
    if t == "boolean" then return x and "True" or "False" end
    if x == None then return "None" end
    local c = typeof(x)
    local m = lookup(c, "__str__")
    local r = m(x)
    if type(r) ~= "string" then
        if type(r) == "table" and isinstance(r, StrType) then return r[1] end
        throw(Exc.TypeError, "__str__ returned non-string (type %s)", type_name(r))
    end
    return r
end
py.str = str
P.STR = str

local BaseException = builtin_class("BaseException", nil, "exception")
Exc.BaseException = BaseException

local function exc_class(name, base)
    local T = builtin_class(name, { base or Exc.Exception })
    Exc[name] = T
    return T
end
py.exc_class = exc_class

local Exception = exc_class("Exception", BaseException)
exc_class("SystemExit", BaseException)
exc_class("KeyboardInterrupt", BaseException)
exc_class("GeneratorExit", BaseException)
exc_class("ArithmeticError")
exc_class("ZeroDivisionError", Exc.ArithmeticError)
exc_class("OverflowError", Exc.ArithmeticError)
exc_class("FloatingPointError", Exc.ArithmeticError)
exc_class("AssertionError")
exc_class("AttributeError")
exc_class("BufferError")
exc_class("EOFError")
exc_class("ImportError")
exc_class("ModuleNotFoundError", Exc.ImportError)
exc_class("LookupError")
exc_class("IndexError", Exc.LookupError)
exc_class("KeyError", Exc.LookupError)
exc_class("MemoryError")
exc_class("NameError")
exc_class("UnboundLocalError", Exc.NameError)
exc_class("OSError")
exc_class("FileNotFoundError", Exc.OSError)
exc_class("FileExistsError", Exc.OSError)
exc_class("IsADirectoryError", Exc.OSError)
exc_class("NotADirectoryError", Exc.OSError)
exc_class("PermissionError", Exc.OSError)
exc_class("TimeoutError", Exc.OSError)
exc_class("ConnectionError", Exc.OSError)
exc_class("BlockingIOError", Exc.OSError)
exc_class("ChildProcessError", Exc.OSError)
exc_class("BrokenPipeError", Exc.ConnectionError)
exc_class("ConnectionAbortedError", Exc.ConnectionError)
exc_class("ConnectionRefusedError", Exc.ConnectionError)
exc_class("ConnectionResetError", Exc.ConnectionError)
exc_class("InterruptedError", Exc.OSError)
exc_class("ProcessLookupError", Exc.OSError)
exc_class("ReferenceError")
exc_class("RuntimeError")
exc_class("NotImplementedError", Exc.RuntimeError)
exc_class("RecursionError", Exc.RuntimeError)
exc_class("StopIteration")
exc_class("StopAsyncIteration")
exc_class("SyntaxError")
exc_class("IndentationError", Exc.SyntaxError)
exc_class("TabError", Exc.IndentationError)
exc_class("SystemError")
exc_class("TypeError")
exc_class("ValueError")
exc_class("UnicodeError", Exc.ValueError)
exc_class("UnicodeDecodeError", Exc.UnicodeError)
exc_class("UnicodeEncodeError", Exc.UnicodeError)
exc_class("UnicodeTranslateError", Exc.UnicodeError)
exc_class("Warning")
exc_class("UserWarning", Exc.Warning)
exc_class("DeprecationWarning", Exc.Warning)
exc_class("RuntimeWarning", Exc.Warning)
exc_class("SyntaxWarning", Exc.Warning)
exc_class("FutureWarning", Exc.Warning)
exc_class("PendingDeprecationWarning", Exc.Warning)
exc_class("ImportWarning", Exc.Warning)
exc_class("UnicodeWarning", Exc.Warning)
exc_class("BytesWarning", Exc.Warning)
exc_class("ResourceWarning", Exc.Warning)
exc_class("EncodingWarning", Exc.Warning)
exc_class("LuaError", Exc.RuntimeError)
Exc.IOError = Exc.OSError
Exc.EnvironmentError = Exc.OSError
py.Exception = Exception
py.BaseException = BaseException

local function new_exc(cls, msg, ...)
    local args
    if msg == nil then
        args = EMPTY_TUPLE
    else
        if select("#", ...) > 0 then msg = sformat(msg, ...) end
        args = tuple_of({ msg })
    end
    return setmetatable({ args = args }, cls)
end
py.new_exc = new_exc

throw = function(cls, msg, ...)
    error(new_exc(cls, msg, ...), 0)
end
py.throw = throw

function py.key_error(key)
    error(setmetatable({ args = tuple_of({ key }) }, Exc.KeyError), 0)
end

py.repr_ = repr
py.ESC = escapes
py.T = T
py.call = call

require "cc.internal.python.classes" (py)
NotImplemented = py.NotImplemented

require "cc.internal.python.containers" (py)
dict_new, dict_set, dict_len, dict_iter_kv = py.dict_new, py.dict_set, py.dict_len, py.dict_iter_kv

require "cc.internal.python.format" (py)
float_repr = py.float_repr

require "cc.internal.python.strmeth" (py)

require "cc.internal.python.errors" (py)

require "cc.internal.python.builtins" (py)
require "cc.internal.python.bytearray" (py)

require "cc.internal.python.modules" (py)

require "cc.internal.python.ccapi" (py)

require "cc.internal.python.extras" (py)

P.py_internal = function() return py end

py.complex_pow = py.complex_pow or function()
    throw(Exc.ValueError, "math domain error")
end

return P
