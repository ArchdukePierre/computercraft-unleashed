-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Containers for the Python runtime: list, tuple, dict, set, frozenset,
range, slice and bytes, plus iteration, indexing and unpacking.

Sets reproduce CPython's hash table (open addressing, linear probes, resize
rules), so that sets of ints, floats and tuples iterate in the same order as
CPython. Once a set holds a value whose CPython hash varies from run to run
(str, None, plain objects), it keeps insertion order instead.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local K = py.K
    local NAME, FLAGS = K.NAME, K.FLAGS
    local type, getmetatable, setmetatable, rawget, select, error, pcall = type, getmetatable, setmetatable, rawget, select, error, pcall
    local floor, huge = math.floor, math.huge
    local sformat, ssub, sbyte, schar, sfind = string.format, string.sub, string.byte, string.char, string.find
    local tconcat, tunpack, tremove, tinsert = table.concat, table.unpack, table.remove, table.insert
    local bxor32, bor32, lshift32, rshift32 = bit32.bxor, bit32.bor, bit32.lshift, bit32.rshift
    local Exc, throw = py.Exc, py.throw
    local lookup, typeof, type_name = py.lookup, py.typeof, py.type_name
    local None = py.None
    local def = py.def
    local big = py.big
    local ListType, TupleType, DictType, SetType, FrozenSetType = py.list, py.tuple, py.dict, py.set, py.frozenset
    local RangeType, SliceType, BytesType, FloatType, IntType, NoneType = py.range, py.slice, py.bytes, py.float, py.int, py.NoneType
    local StrType, GeneratorType = py.StrType, py.generator
    local STRMT = getmetatable("")
    local EMPTY_TUPLE = py.empty_tuple
    local list_of, tuple_of = py.list_of, py.tuple_of
    local intval = py.intval
    local repr = py.repr
    local EQ, BEQ, LT = py.eq, P.BEQ, py.lt
    local NotImplemented = py.NotImplemented

    local GenericAliasType = py.builtin_class("GenericAlias", nil, "object")
    GenericAliasType[py.K.MOD] = "types"
    py.GenericAlias = GenericAliasType
    local function alias_arg_repr(a)
        if a == py.Ellipsis then return "..." end
        if py.isclass(a) then
            local mod = a[py.K.MOD]
            if mod == "builtins" or mod == nil then return a[py.K.QUAL] end
            return mod .. "." .. a[py.K.QUAL]
        end
        return repr(a)
    end
    local function new_alias(origin, args)
        local argt
        if getmetatable(args) == TupleType then argt = args else argt = tuple_of({ args }) end
        return setmetatable({ __origin__ = origin, __args__ = argt, __parameters__ = EMPTY_TUPLE }, GenericAliasType)
    end
    py.new_generic_alias = new_alias
    def(GenericAliasType, "__new__", function(_, origin, args) return new_alias(origin, args) end,
        { args = { "cls", "origin", "args" }, static = true })
    def(GenericAliasType, "__repr__", function(self)
        local parts = {}
        local args = self.__args__
        for i = 1, #args do parts[i] = alias_arg_repr(args[i]) end
        if #args == 0 then parts[1] = "()" end
        return alias_arg_repr(self.__origin__) .. "[" .. table.concat(parts, ", ") .. "]"
    end)
    def(GenericAliasType, "__call__", function(self, ...) return self.__origin__(...) end)
    def(GenericAliasType, "__mro_entries__", function(self) return tuple_of({ self.__origin__ }) end)
    def(GenericAliasType, "__getitem__", function(self, item) return new_alias(self.__origin__, item) end)
    def(GenericAliasType, "__eq__", function(self, other)
        if getmetatable(other) ~= GenericAliasType then return NotImplemented end
        return self.__origin__ == other.__origin__ and EQ(self.__args__, other.__args__)
    end)
    def(GenericAliasType, "__hash__", function(self) return py.hash(self.__origin__) + py.hash(self.__args__) end)
    def(GenericAliasType, "__getattr__", function(self, k)
        if k == "__name__" or k == "__qualname__" or k == "__module__" then return py.getattr(self.__origin__, k) end
        return py.getattr(self.__origin__, k)
    end)
    local UnionType = py.builtin_class("UnionType", nil, "object")
    UnionType[py.K.MOD] = "types"
    py.UnionType = UnionType
    local function union_add(args, x)
        if x == None then x = py.NoneType end
        if getmetatable(x) == UnionType then
            for i = 1, #x.args do union_add(args, x.args[i]) end
            return
        end
        for i = 1, #args do if args[i] == x or (getmetatable(x) == GenericAliasType and EQ(args[i], x)) then return end end
        args[#args + 1] = x
    end
    local function union_ok(x)
        return x == None or py.isclass(x) or getmetatable(x) == UnionType or getmetatable(x) == GenericAliasType
    end
    function py.union_type(a, b)
        if not union_ok(a) or not union_ok(b) then return NotImplemented end
        local args = {}
        union_add(args, a)
        union_add(args, b)
        if #args == 1 then return args[1] end
        return setmetatable({ args = args }, UnionType)
    end
    function py.union_args(x)
        if getmetatable(x) == UnionType then return x.args end
        return nil
    end
    def(UnionType, "__repr__", function(self)
        local parts = {}
        for i = 1, #self.args do
            local a = self.args[i]
            parts[i] = a == py.NoneType and "None" or alias_arg_repr(a)
        end
        return table.concat(parts, " | ")
    end)
    def(UnionType, "__or__", function(a, b) return py.union_type(a, b) end)
    def(UnionType, "__ror__", function(a, b) return py.union_type(b, a) end)
    def(UnionType, "__args__", py.getset("__args__", function(self) return tuple_of({ table.unpack(self.args) }) end))
    def(UnionType, "__eq__", function(a, b)
        if getmetatable(b) ~= UnionType or #a.args ~= #b.args then return false end
        for i = 1, #a.args do
            local found = false
            for j = 1, #b.args do if a.args[i] == b.args[j] then found = true end end
            if not found then return false end
        end
        return true
    end)
    def(UnionType, "__hash__", function(self)
        local h = 0
        for i = 1, #self.args do h = h + py.hash(self.args[i]) end
        return h
    end)
    def(UnionType, "__instancecheck__", function(self, x)
        for i = 1, #self.args do if py.isinstance(x, self.args[i]) then return true end end
        return false
    end)
    def(UnionType, "__subclasscheck__", function(self, c)
        for i = 1, #self.args do if py.builtins.issubclass(c, self.args[i]) then return true end end
        return false
    end)

    py.class_getitem = py.make_classmethod(py.builtin("__class_getitem__", function(cls, item) return new_alias(cls, item) end))

    local function list_next(t, i)
        i = i + 1
        local v = t[i]
        if v ~= nil then return i, v end
    end

    local function str_next(s, i)
        i = i + 1
        if i <= #s then return i, ssub(s, i, i) end
    end

    local iter_slow

    local function ITER(x)
        local c = getmetatable(x)
        if c == ListType or c == TupleType then return list_next, x, 0 end
        if c == STRMT then return str_next, x, 0 end
        return iter_slow(x, c)
    end
    P.ITER = ITER
    py.iterate = ITER

    local get_next

    iter_slow = function(x, c)
        if c == DictType then
            local keys, order_n = x[1], x[4]
            local start_n = x[5]
            local i = 0
            return function()
                if x[5] ~= start_n then throw(Exc.RuntimeError, "dictionary changed size during iteration") end
                while true do
                    i = i + 1
                    if i > x[4] then return nil end
                    local k = keys[i]
                    if k ~= py.TOMB then return true, k end
                end
            end, nil, nil, order_n
        end
        local breathe = py.breathe
        if c == RangeType then
            local start, step, n = x.start, x.step, x.len
            if type(start) == "number" and type(step) == "number" and type(n) == "number" then
                local k = -1
                return function()
                    k = k + 1
                    if k < n then
                        if k % 2048 == 2047 then breathe() end
                        return true, start + k * step
                    end
                end
            end
            local k, count = 0, 0
            return function()
                if LT(k, n) then
                    local v = py.add(start, py.mul(k, step))
                    k = py.add(k, 1)
                    count = count + 1
                    if count > 2048 then count = 0 breathe() end
                    return true, v
                end
            end
        end
        local nextf = get_next(py.getiter(x))
        local count = 0
        return function()
            local v = nextf()
            if v ~= nil then
                count = count + 1
                if count > 2048 then count = 0 breathe() end
                return true, v
            end
        end
    end

    local ListIterType = py.builtin_class("list_iterator", nil, "object")
    local StrIterType = py.builtin_class("str_iterator", nil, "object")
    local IteratorType = py.builtin_class("iterator", nil, "object")
    local CallableIterType = py.builtin_class("callable_iterator", nil, "object")
    py.no_dict(ListIterType)

    local function make_lua_iterator(f, name)
        return setmetatable({ f = f, name = name }, IteratorType)
    end
    py.make_iterator = make_lua_iterator

    function py.getiter(x)
        local c = getmetatable(x)
        if c == ListType or c == TupleType then
            return setmetatable({ seq = x, i = 0 }, ListIterType)
        end
        if c == STRMT then return setmetatable({ seq = x, i = 0 }, StrIterType) end
        local T = typeof(x)
        local m = lookup(T, "__iter__")
        if m == nil or m == None then
            local gi = lookup(T, "__getitem__")
            if gi and m ~= None then
                local i = -1
                return make_lua_iterator(function()
                    i = i + 1
                    local ok, v = pcall(gi, x, i)
                    if ok then return v end
                    if py.isinstance(v, Exc.IndexError) or py.isinstance(v, Exc.StopIteration) then return nil end
                    error(v, 0)
                end, "iterator")
            end
            throw(Exc.TypeError, "'%s' object is not iterable", type_name(x))
        end
        local it = m(x)
        local itc = typeof(it)
        if lookup(itc, "__next__") == nil then
            throw(Exc.TypeError, "iter() returned non-iterator of type '%s'", type_name(it))
        end
        return it
    end

    get_next = function(it)
        local c = getmetatable(it)
        if c == ListIterType then
            local seq = it.seq
            return function()
                local i = it.i + 1
                local v = seq[i]
                if v ~= nil then it.i = i return v end
                it.i = #seq + 1
                return nil
            end
        end
        if c == StrIterType then
            local s = it.seq
            return function()
                local i = it.i + 1
                if i <= #s then it.i = i return ssub(s, i, i) end
                return nil
            end
        end
        if c == IteratorType then return it.f end
        if c == GeneratorType then return py.gen_next_func(it) end
        local T = typeof(it)
        local m = lookup(T, "__next__")
        if m == nil then throw(Exc.TypeError, "'%s' object is not an iterator", type_name(it)) end
        return function()
            local ok, v = pcall(m, it)
            if ok then return v end
            if py.isinstance(v, Exc.StopIteration) then return nil end
            error(v, 0)
        end
    end
    py.get_next = get_next

    function py.next(it)
        local c = getmetatable(it)
        if c == ListIterType then
            local i = it.i + 1
            local v = it.seq[i]
            if v ~= nil then it.i = i return v end
            it.i = #it.seq + 1
            return nil
        end
        if c == IteratorType then return it.f() end
        if c == GeneratorType then return py.gen_next(it) end
        if c == StrIterType then
            local i = it.i + 1
            if i <= #it.seq then it.i = i return ssub(it.seq, i, i) end
            return nil
        end
        local m = lookup(typeof(it), "__next__")
        if m == nil then throw(Exc.TypeError, "'%s' object is not an iterator", type_name(it)) end
        local ok, v = pcall(m, it)
        if ok then return v end
        if py.isinstance(v, Exc.StopIteration) then return nil end
        error(v, 0)
    end

    for _, T in ipairs({ ListIterType, StrIterType, IteratorType }) do
        def(T, "__iter__", function(self) return self end)
        def(T, "__next__", function(self)
            local v = py.next(self)
            if v == nil then throw(Exc.StopIteration) end
            return v
        end)
        def(T, "__length_hint__", function(self)
            if self.seq then return #self.seq - self.i end
            return 0
        end)
    end
    def(CallableIterType, "__iter__", function(self) return self end)

    function py.callable_iter(f, sentinel)
        local done = false
        local count = 0
        return make_lua_iterator(function()
            if done then return nil end
            count = count + 1
            if count > 2048 then count = 0 py.breathe() end
            local v = f()
            if BEQ(v, sentinel) then done = true return nil end
            return v
        end, "callable_iterator")
    end

    local function to_array(x)
        local c = getmetatable(x)
        if c == ListType or c == TupleType then
            local out = {}
            for i = 1, #x do out[i] = x[i] end
            return out, #x
        end
        if c == STRMT then
            local out = {}
            for i = 1, #x do out[i] = ssub(x, i, i) end
            return out, #x
        end
        local out, n = {}, 0
        for _, v in ITER(x) do
            n = n + 1
            out[n] = v
        end
        return out, n
    end
    py.to_array = to_array

    local function unpack_error(n, got)
        if got > n then throw(Exc.ValueError, "too many values to unpack (expected %d)", n) end
        throw(Exc.ValueError, "not enough values to unpack (expected %d, got %d)", n, got)
    end

    local function UNPACK(x, n)
        local c = getmetatable(x)
        if c == TupleType or c == ListType then
            local len = #x
            if len ~= n then unpack_error(n, len) end
            return tunpack(x, 1, n)
        end
        if c == STRMT then
            if #x ~= n then unpack_error(n, #x) end
            local out = {}
            for i = 1, n do out[i] = ssub(x, i, i) end
            return tunpack(out, 1, n)
        end
        local typeT = typeof(x)
        if lookup(typeT, "__iter__") == nil and lookup(typeT, "__getitem__") == nil then
            throw(Exc.TypeError, "cannot unpack non-iterable %s object", type_name(x))
        end
        local nextf = get_next(py.getiter(x))
        local out = {}
        for i = 1, n do
            local v = nextf()
            if v == nil then unpack_error(n, i - 1) end
            out[i] = v
        end
        if nextf() ~= nil then throw(Exc.ValueError, "too many values to unpack (expected %d)", n) end
        return tunpack(out, 1, n)
    end
    P.UNPACK = UNPACK

    local function UNPACKS(x, before, after)
        local typeT = typeof(x)
        if getmetatable(x) ~= STRMT and lookup(typeT, "__iter__") == nil and lookup(typeT, "__getitem__") == nil then
            throw(Exc.TypeError, "cannot unpack non-iterable %s object", type_name(x))
        end
        local arr, n = to_array(x)
        if n < before + after then
            throw(Exc.ValueError, "not enough values to unpack (expected at least %d, got %d)", before + after, n)
        end
        local out = {}
        for i = 1, before do out[i] = arr[i] end
        local mid = {}
        for i = before + 1, n - after do mid[#mid + 1] = arr[i] end
        out[before + 1] = list_of(mid)
        for i = 1, after do out[before + 1 + i] = arr[n - after + i] end
        return tunpack(out, 1, before + after + 1)
    end
    P.UNPACKS = UNPACKS

    local function index_of(i, what)
        local t = type(i)
        if t == "number" then
            if i % 1 == 0 then return i end
        elseif t == "boolean" then
            return i and 1 or 0
        else
            local v = intval(i)
            if v ~= nil then return v end
            if t == "table" then
                local m = lookup(typeof(i), "__index__")
                if m then return index_of(m(i), what) end
            end
        end
        if what then
            throw(Exc.TypeError, "%s indices must be integers or slices, not %s", what, type_name(i))
        end
        throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", type_name(i))
    end
    py.index_of = index_of

    local LIMIT_ = 9007199254740991

    local function slice_indices(lo, hi, step, n)
        if step == nil or step == None then
            step = 1
        else
            step = index_of(step)
            if type(step) ~= "number" then step = big.is_neg(step) and -LIMIT_ or LIMIT_ end
            if step == 0 then throw(Exc.ValueError, "slice step cannot be zero") end
        end
        local start, stop
        if step > 0 then
            if lo == nil or lo == None then start = 0 else
                start = index_of(lo)
                if type(start) ~= "number" then start = big.is_neg(start) and 0 or n end
                if start < 0 then start = start + n if start < 0 then start = 0 end elseif start > n then start = n end
            end
            if hi == nil or hi == None then stop = n else
                stop = index_of(hi)
                if type(stop) ~= "number" then stop = big.is_neg(stop) and 0 or n end
                if stop < 0 then stop = stop + n if stop < 0 then stop = 0 end elseif stop > n then stop = n end
            end
        else
            if lo == nil or lo == None then start = n - 1 else
                start = index_of(lo)
                if type(start) ~= "number" then start = big.is_neg(start) and -1 or n - 1 end
                if start < 0 then start = start + n if start < 0 then start = -1 end elseif start >= n then start = n - 1 end
            end
            if hi == nil or hi == None then stop = -1 else
                stop = index_of(hi)
                if type(stop) ~= "number" then stop = big.is_neg(stop) and -1 or n - 1 end
                if stop < 0 then stop = stop + n if stop < 0 then stop = -1 end elseif stop >= n then stop = n - 1 end
            end
        end
        local count
        if step > 0 then
            count = stop > start and floor((stop - start - 1) / step) + 1 or 0
        else
            count = start > stop and floor((start - stop - 1) / -step) + 1 or 0
        end
        return start, stop, step, count
    end
    py.slice_indices = slice_indices

    local function seq_index(seq, i, n, what)
        local k = index_of(i, what)
        if type(k) ~= "number" then
            throw(Exc.IndexError, "%s index out of range", what)
        end
        if k < 0 then k = k + n end
        if k < 0 or k >= n then throw(Exc.IndexError, "%s index out of range", what) end
        return k + 1
    end

    local getitem_slow

    local function GI(o, i)
        local c = getmetatable(o)
        if c == ListType or c == TupleType then
            if type(i) == "number" then
                local v = o[i + 1]
                if v ~= nil and i >= 0 and i % 1 == 0 then return v end
                if i < 0 and i % 1 == 0 then
                    v = o[#o + i + 1]
                    if v ~= nil and i + #o >= 0 then return v end
                end
            end
            if getmetatable(i) == SliceType then return py.seq_slice(o, i.start, i.stop, i.step, c) end
            return o[seq_index(o, i, #o, c == ListType and "list" or "tuple")]
        end
        if c == DictType then
            local v = py.dict_get(o, i)
            if v ~= nil then return v end
            return py.dict_missing(o, i)
        end
        if c == STRMT then
            if type(i) == "number" and i % 1 == 0 then
                local n = #o
                if i < 0 then i = i + n end
                if i >= 0 and i < n then return ssub(o, i + 1, i + 1) end
                throw(Exc.IndexError, "string index out of range")
            end
            if getmetatable(i) == SliceType then return py.str_slice(o, i.start, i.stop, i.step) end
            local k = seq_index(o, i, #o, "string")
            return ssub(o, k, k)
        end
        return getitem_slow(o, i, c)
    end
    P.GI = GI
    py.getitem = GI

    getitem_slow = function(o, i, c)
        local T = typeof(o)
        local m = lookup(T, "__getitem__")
        if m then return m(o, i) end
        if py.isclass(o) then
            local cg = py.getattr_or_nil(o, "__class_getitem__")
            if cg then return cg(i) end
            throw(Exc.TypeError, "'type' object is not subscriptable")
        end
        throw(Exc.TypeError, "'%s' object is not subscriptable", type_name(o))
    end

    local function SI(o, i, v)
        local c = getmetatable(o)
        if c == ListType then
            if type(i) == "number" and i % 1 == 0 then
                local n = #o
                local k = i
                if k < 0 then k = k + n end
                if k >= 0 and k < n then o[k + 1] = v return end
                throw(Exc.IndexError, "list assignment index out of range")
            end
            if getmetatable(i) == SliceType then return py.list_setslice(o, i.start, i.stop, i.step, v) end
            local k = index_of(i, "list")
            local n = #o
            if type(k) ~= "number" then throw(Exc.IndexError, "list assignment index out of range") end
            if k < 0 then k = k + n end
            if k < 0 or k >= n then throw(Exc.IndexError, "list assignment index out of range") end
            o[k + 1] = v
            return
        end
        if c == DictType then return py.dict_set(o, i, v) end
        local m = lookup(typeof(o), "__setitem__")
        if m then return m(o, i, v) end
        throw(Exc.TypeError, "'%s' object does not support item assignment", type_name(o))
    end
    P.SI = SI
    py.setitem = SI

    local function DI(o, i)
        local c = getmetatable(o)
        if c == ListType then
            if getmetatable(i) == SliceType then return py.list_delslice(o, i.start, i.stop, i.step) end
            local n = #o
            local k = index_of(i, "list")
            if type(k) ~= "number" then throw(Exc.IndexError, "list assignment index out of range") end
            if k < 0 then k = k + n end
            if k < 0 or k >= n then throw(Exc.IndexError, "list assignment index out of range") end
            tremove(o, k + 1)
            return
        end
        if c == DictType then
            if not py.dict_del(o, i) then py.key_error(i) end
            return
        end
        local m = lookup(typeof(o), "__delitem__")
        if m then return m(o, i) end
        throw(Exc.TypeError, "'%s' object doesn't support item deletion", type_name(o))
    end
    P.DI = DI
    py.delitem = DI

    local function make_slice(lo, hi, step)
        return setmetatable({ start = lo == nil and None or lo, stop = hi == nil and None or hi, step = step == nil and None or step }, SliceType)
    end
    P.SLICE = make_slice
    py.make_slice = make_slice

    function py.seq_slice(o, lo, hi, step, c)
        local start, _, st, count = slice_indices(lo, hi, step, #o)
        local out = {}
        local k = start + 1
        for i = 1, count do
            out[i] = o[k]
            k = k + st
        end
        return setmetatable(out, c == TupleType and TupleType or ListType)
    end

    function py.str_slice(s, lo, hi, step)
        if step == nil or step == None then
            local n = #s
            local start, stop
            if lo == nil or lo == None then start = 0 else
                start = index_of(lo)
                if type(start) ~= "number" then start = big.is_neg(start) and 0 or n end
                if start < 0 then start = start + n if start < 0 then start = 0 end end
            end
            if hi == nil or hi == None then stop = n else
                stop = index_of(hi)
                if type(stop) ~= "number" then stop = big.is_neg(stop) and 0 or n end
                if stop < 0 then stop = stop + n if stop < 0 then stop = 0 end end
            end
            if stop > n then stop = n end
            if start >= stop then return "" end
            return ssub(s, start + 1, stop)
        end
        local start, _, st, count = slice_indices(lo, hi, step, #s)
        local out = {}
        local k = start + 1
        for i = 1, count do
            out[i] = ssub(s, k, k)
            k = k + st
        end
        return tconcat(out)
    end

    local function GS(o, lo, hi, step)
        local c = getmetatable(o)
        if c == ListType or c == TupleType then return py.seq_slice(o, lo, hi, step, c) end
        if c == STRMT then return py.str_slice(o, lo, hi, step) end
        return GI(o, make_slice(lo, hi, step))
    end
    P.GS = GS

    function py.list_setslice(o, lo, hi, step, v)
        local values = to_array(v)
        local nv = #values
        local n = #o
        if step ~= nil and step ~= None and index_of(step) ~= 1 then
            local start, _, st, count = slice_indices(lo, hi, step, n)
            if count ~= nv then
                throw(Exc.ValueError, "attempt to assign sequence of size %d to extended slice of size %d", nv, count)
            end
            local k = start + 1
            for i = 1, count do
                o[k] = values[i]
                k = k + st
            end
            return
        end
        local start, stop = slice_indices(lo, hi, nil, n)
        if stop < start then stop = start end
        local tail = {}
        for i = stop + 1, n do tail[#tail + 1] = o[i] end
        for i = n, start + 1, -1 do o[i] = nil end
        local k = start
        for i = 1, nv do
            k = k + 1
            o[k] = values[i]
        end
        for i = 1, #tail do
            k = k + 1
            o[k] = tail[i]
        end
    end

    function py.list_delslice(o, lo, hi, step)
        local n = #o
        local start, _, st, count = slice_indices(lo, hi, step, n)
        if count == 0 then return end
        local remove = {}
        local k = start + 1
        for _ = 1, count do
            remove[k] = true
            k = k + st
        end
        local out, m = {}, 0
        for i = 1, n do
            if not remove[i] then
                m = m + 1
                out[m] = o[i]
            end
        end
        for i = 1, n do o[i] = out[i] end
    end

    local function SS(o, lo, hi, step, v)
        local c = getmetatable(o)
        if c == ListType then return py.list_setslice(o, lo, hi, step, v) end
        return SI(o, make_slice(lo, hi, step), v)
    end
    P.SS = SS

    local function DS(o, lo, hi, step)
        local c = getmetatable(o)
        if c == ListType then return py.list_delslice(o, lo, hi, step) end
        return DI(o, make_slice(lo, hi, step))
    end
    P.DS = DS

    def(SliceType, "__repr__", function(s) return sformat("slice(%s, %s, %s)", repr(s.start), repr(s.stop), repr(s.step)) end)
    def(SliceType, "indices", function(s, n)
        local start, stop, step = slice_indices(s.start, s.stop, s.step, index_of(n))
        return tuple_of({ start, stop, step })
    end)
    def(SliceType, "__eq__", function(a, b)
        if getmetatable(b) ~= SliceType then return NotImplemented end
        return BEQ(a.start, b.start) and BEQ(a.stop, b.stop) and BEQ(a.step, b.step)
    end)
    def(SliceType, "__new__", function(_, a, b, c)
        if b == nil then return make_slice(None, a, None) end
        return make_slice(a, b, c)
    end, { args = { "cls", "start", "stop", "step" }, ndefaults = 2, static = true })
    def(SliceType, "start", py.getset("start", function(s) return s.start end))
    def(SliceType, "stop", py.getset("stop", function(s) return s.stop end))
    def(SliceType, "step", py.getset("step", function(s) return s.step end))
    SliceType[FLAGS].unhashable = true

    local TWO32 = 4294967296
    local function u64_mul(ahi, alo, bhi, blo)
        local a0, a1 = alo % 65536, floor(alo / 65536)
        local a2, a3 = ahi % 65536, floor(ahi / 65536)
        local b0, b1 = blo % 65536, floor(blo / 65536)
        local b2, b3 = bhi % 65536, floor(bhi / 65536)
        local r0 = a0 * b0
        local r1 = a0 * b1 + a1 * b0
        local r2 = a0 * b2 + a1 * b1 + a2 * b0
        local r3 = a0 * b3 + a1 * b2 + a2 * b1 + a3 * b0
        local c = floor(r0 / 65536)
        local d0 = r0 % 65536
        r1 = r1 + c
        c = floor(r1 / 65536)
        local d1 = r1 % 65536
        r2 = r2 + c
        c = floor(r2 / 65536)
        local d2 = r2 % 65536
        r3 = r3 + c
        local d3 = r3 % 65536
        return d3 * 65536 + d2, d1 * 65536 + d0
    end
    local function u64_add(ahi, alo, bhi, blo)
        local lo = alo + blo
        local carry = 0
        if lo >= TWO32 then lo = lo - TWO32 carry = 1 end
        local hi = (ahi + bhi + carry) % TWO32
        return hi, lo
    end
    local function u64_rotl(hi, lo, n)
        if n >= 32 then hi, lo = lo, hi n = n - 32 end
        if n == 0 then return hi, lo end
        local nhi = bor32(lshift32(hi, n), rshift32(lo, 32 - n))
        local nlo = bor32(lshift32(lo, n), rshift32(hi, 32 - n))
        return nhi, nlo
    end
    local function u64_of(h)
        if type(h) == "number" then
            return floor(h / TWO32) % TWO32, h % TWO32
        end
        local _, r = big.divmod(h, big.lshift(1, 64))
        local q, lo = big.divmod(r, TWO32)
        return big.to_number(q), big.to_number(lo)
    end
    local function u64_signed(hi, lo)
        if hi >= 2147483648 then
            local v = (hi - TWO32) * TWO32 + lo
            if v > -9007199254740992 then return v end
            return big.add(big.mul(hi - TWO32, TWO32), lo)
        end
        local v = hi * TWO32 + lo
        if v < 9007199254740992 then return v end
        return big.add(big.mul(hi, TWO32), lo)
    end

    local P61BIG = big.P61

    local function float_hash(v)
        if v ~= v then return 0 end
        if v == huge then return 314159 end
        if v == -huge then return -314159 end
        if v % 1 == 0 then
            if v < 9007199254740992 and v > -9007199254740992 then
                if v == -1 then return -2 end
                return v
            end
            return big.hash(big.from_number(v))
        end
        local m, e = math.frexp(v)
        local sign = 1
        if m < 0 then sign = -1 m = -m end
        local x = 0
        while m ~= 0 do
            local shifted = big.band(big.lshift(x, 28), P61BIG)
            x = big.bor(shifted, big.rshift(x, 33))
            m = m * 268435456.0
            e = e - 28
            local y = floor(m)
            m = m - y
            x = big.add(x, y)
            if big.cmp(x, P61BIG) >= 0 then x = big.sub(x, P61BIG) end
        end
        if e >= 0 then e = e % 61 else e = 60 - ((-1 - e) % 61) end
        x = big.bor(big.band(big.lshift(x, e), P61BIG), big.rshift(x, 61 - e))
        if sign < 0 then x = big.neg(x) end
        if x == -1 then x = -2 end
        return x
    end
    py.float_hash = float_hash

    local function str_hash(s)
        local h = 2166136261
        for i = 1, #s do
            h = bxor32(h, sbyte(s, i))
            h = (h * 16777619) % TWO32
        end
        if h >= 2147483648 then h = h - TWO32 end
        if h == -1 then h = -2 end
        return h
    end
    py.str_hash = str_hash

    local hash

    local XXPRIME_1_HI, XXPRIME_1_LO = 0x9E3779B1, 0x85EBCA87
    local XXPRIME_2_HI, XXPRIME_2_LO = 0xC2B2AE3D, 0x27D4EB4F
    local XXPRIME_5_HI, XXPRIME_5_LO = 0x27D4EB2F, 0x165667C5

    local function tuple_hash(t)
        local acc_hi, acc_lo = XXPRIME_5_HI, XXPRIME_5_LO
        local n = #t
        for i = 1, n do
            local lane_hi, lane_lo = u64_of(hash(t[i]))
            local mhi, mlo = u64_mul(lane_hi, lane_lo, XXPRIME_2_HI, XXPRIME_2_LO)
            acc_hi, acc_lo = u64_add(acc_hi, acc_lo, mhi, mlo)
            acc_hi, acc_lo = u64_rotl(acc_hi, acc_lo, 31)
            acc_hi, acc_lo = u64_mul(acc_hi, acc_lo, XXPRIME_1_HI, XXPRIME_1_LO)
        end
        local xhi = XXPRIME_5_HI
        local xlo = bxor32(XXPRIME_5_LO, 3527539)
        xlo = bxor32(xlo, n % TWO32)
        acc_hi, acc_lo = u64_add(acc_hi, acc_lo, xhi, xlo)
        if acc_hi == 0xFFFFFFFF and acc_lo == 0xFFFFFFFF then return 1546275796 end
        return u64_signed(acc_hi, acc_lo)
    end

    hash = function(x)
        local t = type(x)
        if t == "number" then
            if x % 1 == 0 then
                if x == -1 then return -2 end
                return x
            end
            return float_hash(x)
        end
        if t == "string" then return str_hash(x) end
        if t == "boolean" then return x and 1 or 0 end
        local c = getmetatable(x)
        if c == FloatType then return float_hash(x[1]) end
        if c == TupleType then return tuple_hash(x) end
        if c == IntType then return big.hash(x) end
        if c == NoneType then return 7568448 end
        local T = typeof(x)
        if T[FLAGS].unhashable then throw(Exc.TypeError, "unhashable type: '%s'", T[NAME]) end
        local m = lookup(T, "__hash__")
        if m == nil or m == None then throw(Exc.TypeError, "unhashable type: '%s'", T[NAME]) end
        local h = m(x)
        local v = intval(h)
        if v == nil then throw(Exc.TypeError, "__hash__ method should return an integer") end
        if type(v) == "table" then v = big.hash(v) end
        if v == -1 then v = -2 end
        return v
    end
    py.hash = hash

    local function stable_hash(x)
        local t = type(x)
        if t == "number" or t == "boolean" then return true end
        if t == "string" then return false end
        local c = getmetatable(x)
        if c == FloatType or c == IntType then return true end
        if c == TupleType then
            for i = 1, #x do if not stable_hash(x[i]) then return false end end
            return true
        end
        if c == FrozenSetType then return x.mode == nil end
        if c and rawget(c, FLAGS) and lookup(c, "__hash__") ~= lookup(py.object, "__hash__") then return true end
        return false
    end

    local TOMB = setmetatable({}, { __tostring = function() return "<deleted>" end })
    py.TOMB = TOMB

    local serialise

    local function norm(k)
        local t = type(k)
        if t == "string" then return k, false end
        if t == "number" then
            if k ~= k then return k, true end
            return k, false
        end
        if t == "boolean" then return k and 1 or 0, false end
        if t == "function" then return k, false end
        local c = getmetatable(k)
        if c == FloatType then
            local v = k[1]
            return v, false
        end
        if c == NoneType then return k, false end
        if c == TupleType or c == IntType or c == FrozenSetType then
            return serialise(k), true
        end
        local T = typeof(k)
        if T[FLAGS].unhashable then throw(Exc.TypeError, "unhashable type: '%s'", T[NAME]) end
        local f = T[FLAGS]
        if f.base == "int" or f.base == "float" or f.base == "str" then
            local hm = lookup(T, "__hash__")
            local em = lookup(T, "__eq__")
            if (hm == lookup(py.int, "__hash__") or hm == lookup(py.float, "__hash__") or hm == lookup(StrType, "__hash__"))
                and (em == lookup(py.int, "__eq__") or em == lookup(py.float, "__eq__") or em == lookup(StrType, "__eq__")) then
                return norm(k[1])
            end
        end
        local hm = lookup(T, "__hash__")
        if hm == nil or hm == None then throw(Exc.TypeError, "unhashable type: '%s'", T[NAME]) end
        if hm == lookup(py.object, "__hash__") and lookup(T, "__eq__") == lookup(py.object, "__eq__") then return k, false end
        return k, true
    end
    py.norm_key = norm

    serialise = function(k)
        local t = type(k)
        if t == "string" then return "s" .. #k .. ":" .. k end
        if t == "number" then
            if k % 1 == 0 then return "i" .. sformat("%d", k) end
            return "f" .. sformat("%.17g", k)
        end
        if t == "boolean" then return k and "i1" or "i0" end
        local c = getmetatable(k)
        if c == FloatType then
            local v = k[1]
            if v < 9007199254740992 and v > -9007199254740992 then return "i" .. sformat("%d", v) end
            return "i" .. big.tostring(big.from_number(v), 16)
        end
        if c == IntType then return "i" .. big.tostring(k, 16) end
        if c == NoneType then return "N" end
        if c == TupleType then
            local parts = {}
            for i = 1, #k do parts[i] = serialise(k[i]) end
            return "t" .. #k .. "(" .. tconcat(parts, ",") .. ")"
        end
        if c == FrozenSetType then
            local parts = {}
            for _, v in ITER(k) do parts[#parts + 1] = serialise(v) end
            table.sort(parts)
            return "z" .. #parts .. "(" .. tconcat(parts, ",") .. ")"
        end
        return nil
    end

    function py.hash_key(h)
        if type(h) == "number" then return "#" .. sformat("%d", h) end
        return "#" .. big.tostring(h, 16)
    end

    local KEYS, VALS, INDEX, USED, COUNT, CINDEX = 1, 2, 3, 4, 5, 6

    local function dict_new()
        return setmetatable({ {}, {}, {}, 0, 0 }, DictType)
    end
    py.dict_new = dict_new

    local function find_complex(d, k, nk)
        local ci = d[CINDEX]
        if not ci then return nil end
        if type(nk) == "string" then return ci[nk] end
        local h = hash(k)
        local bucket = ci[py.hash_key(h)]
        if not bucket then return nil end
        local keys = d[KEYS]
        for i = 1, #bucket do
            local slot = bucket[i]
            local other = keys[slot]
            if other ~= TOMB and (other == k or BEQ(other, k)) then return slot end
        end
        return nil
    end

    local function slot_of(d, k)
        local nk, complex = norm(k)
        if not complex then return d[INDEX][nk] end
        if type(nk) == "number" then return nil end
        if nk == k then nk = serialise(k) or k end
        return find_complex(d, k, nk)
    end

    local function dict_get(d, k)
        local t = type(k)
        if t == "string" or (t == "number" and k == k) then
            local slot = d[INDEX][k]
            if slot then return d[VALS][slot] end
            return nil
        end
        local slot = slot_of(d, k)
        if slot then return d[VALS][slot] end
        return nil
    end
    py.dict_get = dict_get

    local function compact(d)
        local keys, vals = d[KEYS], d[VALS]
        local nk, nv, n = {}, {}, 0
        for i = 1, d[USED] do
            local k = keys[i]
            if k ~= TOMB then
                n = n + 1
                nk[n] = k
                nv[n] = vals[i]
            end
        end
        d[KEYS], d[VALS], d[USED] = nk, nv, n
        local index = {}
        local ci = nil
        for i = 1, n do
            local k = nk[i]
            local key, complex = norm(k)
            if complex then
                ci = ci or {}
                local s = type(key) == "string" and key or (key == k and serialise(k)) or nil
                if s then
                    ci[s] = i
                else
                    local hk = py.hash_key(hash(k))
                    ci[hk] = ci[hk] or {}
                    local b = ci[hk]
                    b[#b + 1] = i
                end
            else
                index[key] = i
            end
        end
        d[INDEX] = index
        d[CINDEX] = ci
    end

    local function dict_set(d, k, v)
        local t = type(k)
        local nk, complex
        if t == "string" then
            nk, complex = k, false
        else
            nk, complex = norm(k)
        end
        if not complex then
            local index = d[INDEX]
            local slot = index[nk]
            if slot then
                d[VALS][slot] = v
                return
            end
            local n = d[USED] + 1
            d[USED] = n
            d[KEYS][n] = k
            d[VALS][n] = v
            index[nk] = n
            d[COUNT] = d[COUNT] + 1
            return
        end
        local s = (type(nk) == "string" and nk) or (nk == k and serialise(k)) or nil
        local ci = d[CINDEX]
        if not ci then ci = {} d[CINDEX] = ci end
        if s then
            local slot = ci[s]
            if slot then d[VALS][slot] = v return end
            local n = d[USED] + 1
            d[USED] = n
            d[KEYS][n] = k
            d[VALS][n] = v
            ci[s] = n
            d[COUNT] = d[COUNT] + 1
            return
        end
        local slot = find_complex(d, k, k)
        if slot then d[VALS][slot] = v return end
        local n = d[USED] + 1
        d[USED] = n
        d[KEYS][n] = k
        d[VALS][n] = v
        local hk = py.hash_key(hash(k))
        local b = ci[hk]
        if not b then b = {} ci[hk] = b end
        b[#b + 1] = n
        d[COUNT] = d[COUNT] + 1
    end
    py.dict_set = dict_set

    local function dict_del(d, k)
        local nk, complex = norm(k)
        local slot
        if not complex then
            slot = d[INDEX][nk]
            if not slot then return nil end
            d[INDEX][nk] = nil
        else
            local s = (type(nk) == "string" and nk) or (nk == k and serialise(k)) or nil
            local ci = d[CINDEX]
            if not ci then return nil end
            if s then
                slot = ci[s]
                if not slot then return nil end
                ci[s] = nil
            else
                slot = find_complex(d, k, k)
                if not slot then return nil end
                local hk = py.hash_key(hash(k))
                local b = ci[hk]
                for i = 1, #b do if b[i] == slot then tremove(b, i) break end end
                if #b == 0 then ci[hk] = nil end
            end
        end
        local v = d[VALS][slot]
        d[KEYS][slot] = TOMB
        d[VALS][slot] = nil
        d[COUNT] = d[COUNT] - 1
        if slot == d[USED] then
            local n = slot
            while n > 0 and d[KEYS][n] == TOMB do d[KEYS][n] = nil n = n - 1 end
            d[USED] = n
        elseif d[USED] > 16 and d[COUNT] * 2 < d[USED] then
            compact(d)
        end
        return v
    end
    py.dict_del = dict_del

    local function dict_len(d) return d[COUNT] end
    py.dict_len = dict_len

    local function dict_iter_kv(d)
        local keys, vals = d[KEYS], d[VALS]
        local i = 0
        return function()
            while true do
                i = i + 1
                if i > d[USED] then return nil end
                local k = keys[i]
                if k ~= TOMB then return k, vals[i] end
            end
        end
    end
    py.dict_iter_kv = dict_iter_kv

    local function dict_clear(d)
        d[KEYS], d[VALS], d[INDEX], d[USED], d[COUNT], d[CINDEX] = {}, {}, {}, 0, 0, nil
    end
    py.dict_clear = dict_clear

    function py.dict_missing(d, k)
        local c = getmetatable(d)
        if c ~= DictType then
            local m = lookup(c, "__missing__")
            if m then return m(d, k) end
        end
        py.key_error(k)
    end

    local function dict_from_pairs(...)
        local d = dict_new()
        local n = select("#", ...)
        local args = { ... }
        for i = 1, n, 2 do dict_set(d, args[i], args[i + 1]) end
        return d
    end
    P.DICTKV = dict_from_pairs
    py.dict_from_pairs = dict_from_pairs

    local function dict_update(d, other)
        local c = getmetatable(other)
        if c == DictType or (c and rawget(c, FLAGS) and c[FLAGS].base == "dict" and lookup(c, "keys") == lookup(DictType, "keys")) then
            for k, v in dict_iter_kv(other) do dict_set(d, k, v) end
            return
        end
        local T = typeof(other)
        local keys = lookup(T, "keys")
        if keys then
            for _, k in ITER(keys(other)) do dict_set(d, k, GI(other, k)) end
            return
        end
        local i = 0
        for _, item in ITER(other) do
            local arr, n = to_array(item)
            if n ~= 2 then
                throw(Exc.ValueError, "dictionary update sequence element #%d has length %d; 2 is required", i, n)
            end
            dict_set(d, arr[1], arr[2])
            i = i + 1
        end
    end
    py.dict_update = dict_update

    P.DICTX = function(flags, ...)
        local d = dict_new()
        local args = { ... }
        local k = 1
        local kwcheck = select(select("#", ...), ...) == true and #flags * 2 < select("#", ...)
        for i = 1, #flags do
            if ssub(flags, i, i) == "*" then
                local m = args[k]
                k = k + 1
                if kwcheck then
                    local T = typeof(m)
                    if not (getmetatable(m) == DictType or lookup(T, "keys")) then
                        throw(Exc.TypeError, "argument after ** must be a mapping, not %s", type_name(m))
                    end
                    for key in py.iterate_keys(m) do
                        if dict_get(d, key) ~= nil then
                            throw(Exc.TypeError, "got multiple values for keyword argument '%s'", py.str(key))
                        end
                        dict_set(d, key, GI(m, key))
                    end
                else
                    if not (getmetatable(m) == DictType or lookup(typeof(m), "keys")) then
                        throw(Exc.TypeError, "'%s' object is not a mapping", type_name(m))
                    end
                    dict_update(d, m)
                end
            else
                local key, v = args[k], args[k + 1]
                k = k + 2
                if kwcheck and dict_get(d, key) ~= nil then
                    throw(Exc.TypeError, "got multiple values for keyword argument '%s'", py.str(key))
                end
                dict_set(d, key, v)
            end
        end
        return d
    end

    function py.iterate_keys(m)
        if getmetatable(m) == DictType then
            local it = dict_iter_kv(m)
            return function()
                local k = it()
                return k
            end
        end
        local nextf = get_next(py.getiter(py.callmethod(m, "keys")))
        return nextf
    end

    local DUMMY = {}

    local function set_empty(cls)
        return setmetatable({ slots = {}, map = {}, cmap = nil, used = 0, fill = 0, mask = 7, finger = 0 }, cls or SetType)
    end
    py.set_empty = set_empty

    local function set_mkey(s, k)
        local nk, complex = norm(k)
        if not complex then return s.map, nk end
        local ser = (type(nk) == "string" and nk) or (nk == k and serialise(k)) or nil
        if not s.cmap then s.cmap = {} end
        if ser then return s.cmap, ser end
        return nil, nil
    end

    local function set_find(s, k)
        local map, key = set_mkey(s, k)
        if map then return map[key] ~= nil end
        local list = s.mode and s.order or nil
        if list then
            for i = 1, s.n do
                local v = list[i]
                if v ~= TOMB and (v == k or BEQ(v, k)) then return true end
            end
            return false
        end
        local slots = s.slots
        for i = 0, s.mask do
            local e = slots[i]
            if e and e ~= DUMMY and (e[1] == k or BEQ(e[1], k)) then return true end
        end
        return false
    end
    py.set_contains = set_find

    local function set_to_order(s)
        local order, n = {}, 0
        local slots = s.slots
        local map = {}
        local cmap = nil
        for i = 0, s.mask do
            local e = slots[i]
            if e and e ~= DUMMY then
                n = n + 1
                order[n] = e[1]
                local m, key = set_mkey(s, e[1])
                if m == s.map then map[key] = n elseif m then cmap = cmap or {} cmap[key] = n end
            end
        end
        s.mode = true
        s.order, s.n = order, n
        s.map, s.cmap = map, cmap
        s.slots = nil
    end

    local function insert_clean(slots, mask, e)
        local hi, lo = e[2], e[3]
        local i = lo % (mask + 1)
        local phi, plo = hi, lo
        while true do
            if not slots[i] then slots[i] = e return i end
            if i + 9 <= mask then
                for j = 1, 9 do
                    if not slots[i + j] then slots[i + j] = e return i + j end
                end
            end
            plo = floor(plo / 32) + (phi % 32) * 134217728
            phi = floor(phi / 32)
            i = (i * 5 + 1 + plo) % (mask + 1)
        end
    end

    local function set_resize(s, minused)
        local newsize = 8
        while newsize <= minused do newsize = newsize * 2 end
        local old = s.slots
        local oldmask = s.mask
        local slots = {}
        local mask = newsize - 1
        s.slots, s.mask = slots, mask
        s.fill = s.used
        for i = 0, oldmask do
            local e = old[i]
            if e and e ~= DUMMY then
                local at = insert_clean(slots, mask, e)
                local m, key = set_mkey(s, e[1])
                if m then m[key] = at end
            end
        end
    end

    local function set_add_hashed(s, k, hi, lo)
        local slots, mask = s.slots, s.mask
        local i = lo % (mask + 1)
        local phi, plo = hi, lo
        local free = nil
        while true do
            local probes = (i + 9 <= mask) and 9 or 0
            local j = i
            for _ = 0, probes do
                local e = slots[j]
                if not e then
                    local e2 = { k, hi, lo }
                    local m, key = set_mkey(s, k)
                    if free then
                        slots[free] = e2
                        s.used = s.used + 1
                        if m then m[key] = free end
                        return
                    end
                    slots[j] = e2
                    s.fill = s.fill + 1
                    s.used = s.used + 1
                    if m then m[key] = j end
                    if s.fill * 5 >= mask * 3 then
                        set_resize(s, s.used > 50000 and s.used * 2 or s.used * 4)
                    end
                    return
                elseif e == DUMMY then
                    if not free then free = j end
                end
                j = j + 1
            end
            plo = floor(plo / 32) + (phi % 32) * 134217728
            phi = floor(phi / 32)
            i = (i * 5 + 1 + plo) % (mask + 1)
        end
    end

    local function set_add(s, k)
        if set_find(s, k) then return end
        if s.mode then
            local n = s.n + 1
            s.n = n
            s.order[n] = k
            local m, key = set_mkey(s, k)
            if m then m[key] = n end
            s.used = s.used + 1
            return
        end
        if not stable_hash(k) then
            set_to_order(s)
            return set_add(s, k)
        end
        local hi, lo = u64_of(hash(k))
        set_add_hashed(s, k, hi, lo)
    end
    py.set_add = set_add

    local function set_discard(s, k)
        local map, key = set_mkey(s, k)
        local at
        if map then
            at = map[key]
            if at == nil then return false end
            map[key] = nil
        else
            if s.mode then
                for i = 1, s.n do
                    local v = s.order[i]
                    if v ~= TOMB and (v == k or BEQ(v, k)) then at = i break end
                end
            else
                for i = 0, s.mask do
                    local e = s.slots[i]
                    if e and e ~= DUMMY and (e[1] == k or BEQ(e[1], k)) then at = i break end
                end
            end
            if not at then return false end
        end
        if s.mode then
            s.order[at] = TOMB
        else
            s.slots[at] = DUMMY
        end
        s.used = s.used - 1
        return true
    end
    py.set_discard = set_discard

    local function set_iter(s)
        if s.mode then
            local order = s.order
            local i = 0
            return function()
                while true do
                    i = i + 1
                    if i > s.n then return nil end
                    local v = order[i]
                    if v ~= TOMB then return v end
                end
            end
        end
        local slots = s.slots
        local i = -1
        local mask = s.mask
        return function()
            if s.slots ~= slots then throw(Exc.RuntimeError, "Set changed size during iteration") end
            while true do
                i = i + 1
                if i > mask then return nil end
                local e = slots[i]
                if e and e ~= DUMMY then return e[1] end
            end
        end
    end
    py.set_iter = set_iter

    local function set_len(s) return s.used end
    py.set_len = set_len

    local function set_merge(s, other)
        if other == s or other.used == 0 then return end
        if s.mode or other.mode then
            for v in set_iter(other) do set_add(s, v) end
            return
        end
        if (s.fill + other.used) * 5 >= s.mask * 3 then
            set_resize(s, (s.used + other.used) * 2)
        end
        local oslots = other.slots
        if s.fill == 0 and s.mask == other.mask and other.fill == other.used then
            local slots = s.slots
            for i = 0, other.mask do
                local e = oslots[i]
                if e and e ~= DUMMY then
                    slots[i] = e
                    local m, key = set_mkey(s, e[1])
                    if m then m[key] = i end
                end
            end
            s.fill, s.used = other.fill, other.used
            return
        end
        if s.fill == 0 then
            local slots, mask = s.slots, s.mask
            s.fill, s.used = other.used, other.used
            for i = 0, other.mask do
                local e = oslots[i]
                if e and e ~= DUMMY then
                    local at = insert_clean(slots, mask, e)
                    local m, key = set_mkey(s, e[1])
                    if m then m[key] = at end
                end
            end
            return
        end
        for i = 0, other.mask do
            local e = oslots[i]
            if e and e ~= DUMMY and not set_find(s, e[1]) then set_add_hashed(s, e[1], e[2], e[3]) end
        end
    end

    local function is_set(x)
        local c = getmetatable(x)
        return c == SetType or c == FrozenSetType or (c and rawget(c, FLAGS) and c[FLAGS].base == "set")
    end
    py.is_set = is_set

    local function set_update(s, it)
        if is_set(it) then return set_merge(s, it) end
        local c = getmetatable(it)
        if c == DictType then
            if not s.mode and (s.fill + it[COUNT]) * 5 >= s.mask * 3 then
                set_resize(s, (s.used + it[COUNT]) * 2)
            end
            for k in dict_iter_kv(it) do set_add(s, k) end
            return
        end
        for _, v in ITER(it) do set_add(s, v) end
    end
    py.set_update = set_update

    local function set_new(it, cls)
        local s = set_empty(cls)
        if it ~= nil and it ~= None then set_update(s, it) end
        return s
    end
    py.set_new = set_new
    py.frozenset_of = function(s)
        local f = set_empty(FrozenSetType)
        set_merge(f, s)
        return f
    end

    P.SETN = function(...)
        local s = set_empty()
        for i = 1, select("#", ...) do set_add(s, (select(i, ...))) end
        return s
    end
    P.SETC = function(items)
        local f = set_empty(FrozenSetType)
        for i = 1, #items do set_add(f, items[i]) end
        local f2 = set_empty(FrozenSetType)
        for v in set_iter(f) do set_add(f2, v) end
        local s = set_empty()
        set_merge(s, f2)
        return s
    end
    P.SETX = function(flags, ...)
        local s = set_empty()
        local args = { ... }
        for i = 1, #flags do
            if ssub(flags, i, i) == "*" then set_update(s, args[i]) else set_add(s, args[i]) end
        end
        return s
    end

    local function set_copy(s, cls)
        local r = set_empty(cls or getmetatable(s))
        set_merge(r, s)
        return r
    end
    py.set_copy = set_copy

    local function as_set(x)
        if is_set(x) then return x end
        return set_new(x)
    end

    local function set_union(s, others, cls)
        local r = set_copy(s, cls)
        for i = 1, #others do set_update(r, others[i]) end
        return r
    end

    local function set_intersection(s, other, cls)
        local r = set_empty(cls or getmetatable(s))
        if is_set(other) then
            local a, b = s, other
            if b.used > a.used then a, b = b, a end
            for v in set_iter(b) do
                if set_find(a, v) then set_add(r, v) end
            end
            return r
        end
        for _, v in ITER(other) do
            if set_find(s, v) then set_add(r, v) end
        end
        return r
    end

    local function set_difference(s, other, cls)
        cls = cls or getmetatable(s)
        local osize
        if is_set(other) then osize = other.used
        elseif getmetatable(other) == DictType then osize = other[COUNT]
        else
            local r = set_copy(s, cls)
            for _, v in ITER(other) do set_discard(r, v) end
            return r
        end
        if floor(s.used / 4) > osize then
            local r = set_copy(s, cls)
            if is_set(other) then
                for v in set_iter(other) do set_discard(r, v) end
            else
                for k in dict_iter_kv(other) do set_discard(r, k) end
            end
            return r
        end
        local r = set_empty(cls)
        local contains = is_set(other) and set_find or function(d, k) return dict_get(d, k) ~= nil end
        for v in set_iter(s) do
            if not contains(other, v) then set_add(r, v) end
        end
        return r
    end

    local function set_symmetric_difference_update(s, other)
        if s == other then
            s.slots, s.map, s.cmap, s.used, s.fill, s.mask, s.finger = {}, {}, nil, 0, 0, 7, 0
            s.mode, s.order, s.n = nil, nil, nil
            return
        end
        local o = is_set(other) and other or set_new(other)
        for v in set_iter(o) do
            if not set_discard(s, v) then set_add(s, v) end
        end
    end

    local function set_symmetric_difference(s, other, cls)
        local r = set_new(other, cls or getmetatable(s))
        set_symmetric_difference_update(r, s)
        return r
    end

    local function set_issubset(a, b)
        b = as_set(b)
        if a.used > b.used then return false end
        for v in set_iter(a) do if not set_find(b, v) then return false end end
        return true
    end

    local function seq_repr(self, open, close, single)
        local guard = py.repr_guard(self)
        if guard then return open .. "..." .. close end
        local n = #self
        local parts = {}
        local ok, err = pcall(function()
            for i = 1, n do parts[i] = repr(self[i]) end
        end)
        py.repr_unguard(self)
        if not ok then error(err, 0) end
        if single and n == 1 then return open .. parts[1] .. "," .. close end
        return open .. tconcat(parts, ", ") .. close
    end
    py.seq_repr = seq_repr

    local repr_active = {}
    function py.repr_guard(o)
        if repr_active[o] then return true end
        repr_active[o] = true
        return false
    end
    function py.repr_unguard(o) repr_active[o] = nil end

    def(ListType, "__repr__", function(self) return seq_repr(self, "[", "]", false) end)
    def(ListType, "__len__", function(self) return #self end)
    def(ListType, "__hash__", None)
    def(ListType, "__getitem__", function(self, i)
        if getmetatable(i) == SliceType then return py.seq_slice(self, i.start, i.stop, i.step, ListType) end
        return self[seq_index(self, i, #self, "list")]
    end)
    def(ListType, "__setitem__", function(self, i, v)
        if getmetatable(i) == SliceType then return py.list_setslice(self, i.start, i.stop, i.step, v) end
        local k = index_of(i, "list")
        local n = #self
        if type(k) ~= "number" then throw(Exc.IndexError, "list assignment index out of range") end
        if k < 0 then k = k + n end
        if k < 0 or k >= n then throw(Exc.IndexError, "list assignment index out of range") end
        self[k + 1] = v
    end)
    def(ListType, "__delitem__", function(self, i)
        if getmetatable(i) == SliceType then return py.list_delslice(self, i.start, i.stop, i.step) end
        tremove(self, seq_index(self, i, #self, "list"))
    end)
    def(ListType, "__contains__", function(self, v)
        for i = 1, #self do
            local x = self[i]
            if x == v or BEQ(x, v) then return true end
        end
        return false
    end)
    def(ListType, "__iter__", function(self) return setmetatable({ seq = self, i = 0 }, ListIterType) end)
    def(ListType, "__reversed__", function(self)
        local i = #self + 1
        return make_lua_iterator(function()
            i = i - 1
            if i >= 1 and i <= #self then return self[i] end
            return nil
        end, "list_reverseiterator")
    end)
    local function list_append(self, v)
        self[#self + 1] = v
        return None
    end
    def(ListType, "append", list_append, { args = { "self", "object" } })
    local function list_extend(self, it)
        local n = #self
        local c = getmetatable(it)
        if c == ListType or c == TupleType then
            local m = #it
            for i = 1, m do self[n + i] = it[i] end
            return None
        end
        for _, v in ITER(it) do
            n = n + 1
            self[n] = v
        end
        return None
    end
    def(ListType, "extend", list_extend, { args = { "self", "iterable" } })
    py.list_extend = list_extend
    function py.list_iadd(self, other)
        list_extend(self, other)
        return self
    end
    def(ListType, "insert", function(self, i, v)
        local n = #self
        local k = index_of(i)
        if type(k) ~= "number" then k = big.is_neg(k) and -n - 1 or n end
        if k < 0 then k = k + n if k < 0 then k = 0 end end
        if k > n then k = n end
        tinsert(self, k + 1, v)
        return None
    end, { args = { "self", "index", "object" } })
    def(ListType, "pop", function(self, i)
        local n = #self
        if n == 0 then throw(Exc.IndexError, "pop from empty list") end
        if i == nil then
            local v = self[n]
            self[n] = nil
            return v
        end
        local k = index_of(i)
        if type(k) ~= "number" then throw(Exc.IndexError, "pop index out of range") end
        if k < 0 then k = k + n end
        if k < 0 or k >= n then throw(Exc.IndexError, "pop index out of range") end
        return tremove(self, k + 1)
    end, { args = { "self", "index" }, ndefaults = 1 })
    def(ListType, "remove", function(self, v)
        for i = 1, #self do
            local x = self[i]
            if x == v or BEQ(x, v) then
                tremove(self, i)
                return None
            end
        end
        throw(Exc.ValueError, "list.remove(x): x not in list")
    end, { args = { "self", "value" } })
    def(ListType, "clear", function(self)
        for i = #self, 1, -1 do self[i] = nil end
        return None
    end)
    local function seq_index_of(self, v, start, stop, what)
        local n = #self
        local s, e = 0, n
        if start ~= nil and start ~= None then
            s = index_of(start)
            if s < 0 then s = s + n if s < 0 then s = 0 end end
        end
        if stop ~= nil and stop ~= None then
            e = index_of(stop)
            if e < 0 then e = e + n if e < 0 then e = 0 end end
            if e > n then e = n end
        end
        for i = s + 1, e do
            local x = self[i]
            if x == v or BEQ(x, v) then return i - 1 end
        end
        if what == "tuple" then throw(Exc.ValueError, "tuple.index(x): x not in tuple") end
        throw(Exc.ValueError, "%s is not in list", repr(v))
    end
    def(ListType, "index", function(self, v, start, stop) return seq_index_of(self, v, start, stop, "list") end,
        { args = { "self", "value", "start", "stop" }, ndefaults = 2 })
    def(ListType, "count", function(self, v)
        local c = 0
        for i = 1, #self do
            local x = self[i]
            if x == v or BEQ(x, v) then c = c + 1 end
        end
        return c
    end)
    def(ListType, "reverse", function(self)
        local n = #self
        for i = 1, floor(n / 2) do self[i], self[n + 1 - i] = self[n + 1 - i], self[i] end
        return None
    end)
    def(ListType, "copy", function(self)
        local out = {}
        for i = 1, #self do out[i] = self[i] end
        return list_of(out)
    end)

    local function merge_sort(a, n, less)
        if n < 2 then return end
        local breathe = py.breathe
        local RUN = 16
        for lo = 1, n, RUN do
            local hi = lo + RUN - 1
            if hi > n then hi = n end
            if lo % 2048 == 1 then breathe() end
            for i = lo + 1, hi do
                local v = a[i]
                local j = i - 1
                while j >= lo and less(v, a[j]) do
                    a[j + 1] = a[j]
                    j = j - 1
                end
                a[j + 1] = v
            end
        end
        local width = RUN
        local tmp = {}
        local work = 0
        while width < n do
            for lo = 1, n, 2 * width do
                work = work + width
                if work > 4096 then work = 0 breathe() end
                local mid = lo + width - 1
                if mid < n then
                    local hi = lo + 2 * width - 1
                    if hi > n then hi = n end
                    if less(a[mid + 1], a[mid]) then
                        local i, j, k = lo, mid + 1, lo
                        for x = lo, mid do tmp[x] = a[x] end
                        while i <= mid and j <= hi do
                            if less(a[j], tmp[i]) then
                                a[k] = a[j]
                                j = j + 1
                            else
                                a[k] = tmp[i]
                                i = i + 1
                            end
                            k = k + 1
                        end
                        while i <= mid do
                            a[k] = tmp[i]
                            i = i + 1
                            k = k + 1
                        end
                    end
                end
            end
            width = width * 2
        end
    end
    py.merge_sort = merge_sort

    local BLT = P.BLT
    local function sort_list(self, key, reverse)
        local n = #self
        local rev = reverse ~= nil and reverse ~= None and py.truth(reverse)
        if key ~= nil and key ~= None then
            local items = {}
            for i = 1, n do items[i] = { key(self[i]), self[i] } end
            local less
            if rev then
                less = function(x, y) return BLT(y[1], x[1]) end
            else
                less = function(x, y) return BLT(x[1], y[1]) end
            end
            merge_sort(items, n, less)
            for i = 1, n do self[i] = items[i][2] end
            return None
        end
        if rev then
            merge_sort(self, n, function(x, y) return BLT(y, x) end)
        else
            merge_sort(self, n, BLT)
        end
        return None
    end
    py.sort_list = sort_list
    def(ListType, "sort", function(self, ...)
        if select("#", ...) > 0 then throw(Exc.TypeError, "sort() takes no positional arguments") end
        local kw = py.R.kw
        py.R.kw = nil
        local key, reverse
        if kw then
            key = kw.key
            reverse = kw.reverse
            for i = 1, #kw[0] do
                local k = kw[0][i]
                if k ~= "key" and k ~= "reverse" then
                    throw(Exc.TypeError, "'%s' is an invalid keyword argument for sort()", k)
                end
            end
        end
        return sort_list(self, key, reverse)
    end, { args = { "self" }, kwonly = { "key", "reverse" } })

    def(ListType, "__add__", function(self, other)
        if not py.isinstance(other, ListType) then
            throw(Exc.TypeError, 'can only concatenate list (not "%s") to list', type_name(other))
        end
        local out, n = {}, #self
        for i = 1, n do out[i] = self[i] end
        for i = 1, #other do out[n + i] = other[i] end
        return list_of(out)
    end)
    def(ListType, "__iadd__", function(self, other)
        list_extend(self, other)
        return self
    end)
    local function seq_repeat(self, times, cls)
        local k = index_of(times)
        if type(k) ~= "number" then throw(Exc.OverflowError, "cannot fit 'int' into an index-sized integer") end
        local out, n = {}, #self
        local m = 0
        for _ = 1, k do
            for i = 1, n do
                m = m + 1
                out[m] = self[i]
            end
        end
        return setmetatable(out, cls)
    end
    def(ListType, "__mul__", function(self, k)
        if not intval(k) and not lookup(typeof(k), "__index__") then return NotImplemented end
        return seq_repeat(self, k, ListType)
    end)
    def(ListType, "__rmul__", function(self, k)
        if not intval(k) and not lookup(typeof(k), "__index__") then return NotImplemented end
        return seq_repeat(self, k, ListType)
    end)
    def(ListType, "__imul__", function(self, k)
        local r = seq_repeat(self, k, ListType)
        for i = #self, 1, -1 do self[i] = nil end
        for i = 1, #r do self[i] = r[i] end
        return self
    end)
    local function seq_eq(a, b)
        if a == b then return true end
        local n = #a
        if n ~= #b then return false end
        for i = 1, n do
            local x, y = a[i], b[i]
            if not (x == y and type(x) ~= "table") and not BEQ(x, y) then return false end
        end
        return true
    end
    def(ListType, "__eq__", function(a, b)
        if not py.isinstance(b, ListType) then return NotImplemented end
        return seq_eq(a, b)
    end)
    def(ListType, "__ne__", function(a, b)
        if not py.isinstance(b, ListType) then return NotImplemented end
        return not seq_eq(a, b)
    end)
    for _, op in ipairs({ "<", "<=", ">", ">=" }) do
        def(ListType, py.CMPNAMES[op][1], function(a, b)
            if not py.isinstance(b, ListType) then return NotImplemented end
            return py.sequence_compare(op, a, b)
        end)
        def(TupleType, py.CMPNAMES[op][1], function(a, b)
            if not py.isinstance(b, TupleType) then return NotImplemented end
            return py.sequence_compare(op, a, b)
        end)
    end
    ListType[FLAGS].unhashable = true
    def(ListType, "__hash__", None, false)
    def(ListType, "__init__", function(self, it)
        for i = #self, 1, -1 do self[i] = nil end
        if it ~= nil then list_extend(self, it) end
        return None
    end, { args = { "self", "iterable" }, ndefaults = 1 })
    def(ListType, "__new__", function(cls) return setmetatable({}, cls) end, { args = { "cls" }, vararg = "args", kwarg = "kw", static = true })
    def(ListType, "__class_getitem__", py.class_getitem)

    def(TupleType, "__repr__", function(self) return seq_repr(self, "(", ")", true) end)
    def(TupleType, "__len__", function(self) return #self end)
    def(TupleType, "__getitem__", function(self, i)
        if getmetatable(i) == SliceType then return py.seq_slice(self, i.start, i.stop, i.step, TupleType) end
        return self[seq_index(self, i, #self, "tuple")]
    end)
    def(TupleType, "__contains__", ListType[1].__contains__)
    def(TupleType, "__iter__", function(self) return setmetatable({ seq = self, i = 0 }, ListIterType) end)
    def(TupleType, "index", function(self, v, start, stop) return seq_index_of(self, v, start, stop, "tuple") end,
        { args = { "self", "value", "start", "stop" }, ndefaults = 2 })
    def(TupleType, "count", ListType[1].count)
    def(TupleType, "__hash__", function(self) return tuple_hash(self) end)
    def(TupleType, "__add__", function(self, other)
        if not py.isinstance(other, TupleType) then
            throw(Exc.TypeError, 'can only concatenate tuple (not "%s") to tuple', type_name(other))
        end
        local out, n = {}, #self
        for i = 1, n do out[i] = self[i] end
        for i = 1, #other do out[n + i] = other[i] end
        return tuple_of(out)
    end)
    def(TupleType, "__mul__", function(self, k)
        if not intval(k) then return NotImplemented end
        return seq_repeat(self, k, TupleType)
    end)
    def(TupleType, "__rmul__", function(self, k)
        if not intval(k) then return NotImplemented end
        return seq_repeat(self, k, TupleType)
    end)
    def(TupleType, "__eq__", function(a, b)
        if not py.isinstance(b, TupleType) then return NotImplemented end
        return seq_eq(a, b)
    end)
    def(TupleType, "__ne__", function(a, b)
        if not py.isinstance(b, TupleType) then return NotImplemented end
        return not seq_eq(a, b)
    end)
    def(TupleType, "__new__", function(cls, it)
        local out = {}
        if it ~= nil then out = to_array(it) end
        if cls == TupleType and #out == 0 then return EMPTY_TUPLE end
        return setmetatable(out, cls)
    end, { args = { "cls", "iterable" }, ndefaults = 1, static = true })
    def(TupleType, "__init__", function() return None end, { args = { "self" }, vararg = "args", kwarg = "kw" })
    def(TupleType, "__class_getitem__", py.class_getitem)
    def(TupleType, "__getnewargs__", function(self) return tuple_of({ tuple_of({ tunpack(self) }) }) end)

    def(DictType, "__repr__", function(self)
        if py.repr_guard(self) then return "{...}" end
        local parts = {}
        local ok, err = pcall(function()
            for k, v in dict_iter_kv(self) do parts[#parts + 1] = repr(k) .. ": " .. repr(v) end
        end)
        py.repr_unguard(self)
        if not ok then error(err, 0) end
        return "{" .. tconcat(parts, ", ") .. "}"
    end)
    def(DictType, "__len__", function(self) return self[COUNT] end)
    def(DictType, "__hash__", None)
    def(SetType, "__hash__", None)
    def(DictType, "__getitem__", function(self, k)
        local v = dict_get(self, k)
        if v ~= nil then return v end
        return py.dict_missing(self, k)
    end)
    def(DictType, "__setitem__", function(self, k, v) dict_set(self, k, v) end)
    def(DictType, "__delitem__", function(self, k) if dict_del(self, k) == nil then py.key_error(k) end end)
    def(DictType, "__contains__", function(self, k) return dict_get(self, k) ~= nil end)
    def(DictType, "__iter__", function(self)
        local f = iter_slow(self, DictType)
        return make_lua_iterator(function()
            local _, k = f()
            return k
        end, "dict_keyiterator")
    end)
    def(DictType, "get", function(self, k, default)
        local v = dict_get(self, k)
        if v ~= nil then return v end
        if default == nil then return None end
        return default
    end, { args = { "self", "key", "default" }, ndefaults = 1 })
    def(DictType, "setdefault", function(self, k, default)
        local v = dict_get(self, k)
        if v ~= nil then return v end
        if default == nil then default = None end
        dict_set(self, k, default)
        return default
    end, { args = { "self", "key", "default" }, ndefaults = 1 })
    def(DictType, "pop", function(self, k, default)
        local v = dict_del(self, k)
        if v ~= nil then return v end
        if default ~= nil then return default end
        py.key_error(k)
    end, { args = { "self", "key", "default" }, ndefaults = 1 })
    def(DictType, "popitem", function(self)
        if self[COUNT] == 0 then throw(Exc.KeyError, "popitem(): dictionary is empty") end
        local keys = self[KEYS]
        for i = self[USED], 1, -1 do
            local k = keys[i]
            if k ~= TOMB then
                local v = dict_del(self, k)
                return tuple_of({ k, v })
            end
        end
    end)
    def(DictType, "clear", function(self) dict_clear(self) return None end)
    def(DictType, "copy", function(self)
        local d = dict_new()
        for k, v in dict_iter_kv(self) do dict_set(d, k, v) end
        return d
    end)
    def(DictType, "update", function(self, other, ...)
        if select("#", ...) > 0 then throw(Exc.TypeError, "update expected at most 1 argument, got %d", select("#", ...) + 1) end
        local kw = py.R.kw
        py.R.kw = nil
        if other ~= nil then dict_update(self, other) end
        if kw then for i = 1, #kw[0] do dict_set(self, kw[0][i], kw[kw[0][i]]) end end
        return None
    end, { args = { "self", "other" }, ndefaults = 1, kwarg = "kwargs" })
    def(DictType, "fromkeys", py.make_classmethod(py.builtin("fromkeys", function(cls, it, v)
        local d = cls == DictType and dict_new() or cls()
        if v == nil then v = None end
        for _, k in ITER(it) do SI(d, k, v) end
        return d
    end, { args = { "cls", "iterable", "value" }, ndefaults = 1 })))
    def(DictType, "__eq__", function(a, b)
        if not py.isinstance(b, DictType) then return NotImplemented end
        if a[COUNT] ~= b[COUNT] then return false end
        for k, v in dict_iter_kv(a) do
            local w = dict_get(b, k)
            if w == nil or not (v == w and type(v) ~= "table" or BEQ(v, w)) then return false end
        end
        return true
    end)
    def(DictType, "__ne__", function(a, b)
        if not py.isinstance(b, DictType) then return NotImplemented end
        return not DictType[1].__eq__(a, b)
    end)
    def(DictType, "__or__", function(a, b)
        if not py.isinstance(b, DictType) then return NotImplemented end
        local d = dict_new()
        for k, v in dict_iter_kv(a) do dict_set(d, k, v) end
        for k, v in dict_iter_kv(b) do dict_set(d, k, v) end
        return d
    end)
    def(DictType, "__ior__", function(a, b)
        dict_update(a, b)
        return a
    end)
    def(DictType, "__reversed__", function(self)
        local keys = {}
        for k in dict_iter_kv(self) do keys[#keys + 1] = k end
        local i = #keys + 1
        return make_lua_iterator(function()
            i = i - 1
            return keys[i]
        end, "dict_reversekeyiterator")
    end)
    DictType[FLAGS].unhashable = true
    def(DictType, "__hash__", None, false)
    def(DictType, "__init__", function(self, other, ...)
        if select("#", ...) > 0 then throw(Exc.TypeError, "dict expected at most 1 argument, got %d", select("#", ...) + 1) end
        local kw = py.R.kw
        py.R.kw = nil
        if other ~= nil then dict_update(self, other) end
        if kw then for i = 1, #kw[0] do dict_set(self, kw[0][i], kw[kw[0][i]]) end end
        return None
    end, { args = { "self", "other" }, ndefaults = 1, kwarg = "kwargs" })
    def(DictType, "__new__", function(cls) return setmetatable({ {}, {}, {}, 0, 0 }, cls) end,
        { args = { "cls" }, vararg = "args", kwarg = "kw", static = true })
    def(DictType, "__class_getitem__", py.class_getitem)

    local KeysView = py.builtin_class("dict_keys", nil, "object")
    local ValuesView = py.builtin_class("dict_values", nil, "object")
    local ItemsView = py.builtin_class("dict_items", nil, "object")
    py.KeysView, py.ValuesView, py.ItemsView = KeysView, ValuesView, ItemsView

    local function view_iter(view, kind)
        local d = view.d
        local start = d[COUNT]
        local keys, vals = d[KEYS], d[VALS]
        local i = 0
        return function()
            if d[COUNT] ~= start then throw(Exc.RuntimeError, "dictionary changed size during iteration") end
            keys, vals = d[KEYS], d[VALS]
            while true do
                i = i + 1
                if i > d[USED] then return nil end
                local k = keys[i]
                if k ~= TOMB then
                    if kind == 1 then return k end
                    if kind == 2 then return vals[i] end
                    return tuple_of({ k, vals[i] })
                end
            end
        end
    end
    for kind, V in ipairs({ KeysView, ValuesView, ItemsView }) do
        def(V, "__iter__", function(self) return make_lua_iterator(view_iter(self, kind), V[NAME] == "dict_keys" and "dict_keyiterator" or "dict_iterator") end)
        def(V, "__len__", function(self) return self.d[COUNT] end)
        def(V, "__reversed__", function(self)
            local items = {}
            for v in view_iter(self, kind) do items[#items + 1] = v end
            local i = #items + 1
            return make_lua_iterator(function() i = i - 1 return items[i] end, "reversed")
        end)
        local label = V[NAME]
        def(V, "__repr__", function(self)
            local parts = {}
            for v in view_iter(self, kind) do parts[#parts + 1] = repr(v) end
            return label .. "([" .. tconcat(parts, ", ") .. "])"
        end)
        V[FLAGS].iter = function(self) return view_iter(self, kind) end
    end
    def(KeysView, "__contains__", function(self, k) return dict_get(self.d, k) ~= nil end)
    def(ItemsView, "__contains__", function(self, item)
        local arr, n = to_array(item)
        if n ~= 2 then return false end
        local v = dict_get(self.d, arr[1])
        return v ~= nil and BEQ(v, arr[2])
    end)
    def(ValuesView, "__contains__", function(self, x)
        for _, v in dict_iter_kv(self.d) do if v == x or BEQ(v, x) then return true end end
        return false
    end)
    for _, V in ipairs({ KeysView, ItemsView }) do
        def(V, "__and__", function(a, b) return set_intersection(set_new(a), b, SetType) end)
        def(V, "__or__", function(a, b) return set_union(set_new(a), { b }, SetType) end)
        def(V, "__sub__", function(a, b) return set_difference(set_new(a), b, SetType) end)
        def(V, "__xor__", function(a, b) return set_symmetric_difference(set_new(a), b, SetType) end)
        def(V, "__rand__", function(a, b) return set_intersection(set_new(b), a, SetType) end)
        def(V, "__ror__", function(a, b) return set_union(set_new(b), { a }, SetType) end)
        def(V, "__eq__", function(a, b)
            if not (is_set(b) or getmetatable(b) == KeysView or getmetatable(b) == ItemsView) then return NotImplemented end
            local sa, sb = set_new(a), as_set(b)
            return set_issubset(sa, sb) and set_issubset(sb, sa)
        end)
        def(V, "isdisjoint", function(a, b)
            for _, v in ITER(b) do if py.contains(a, v) then return false end end
            return true
        end)
    end
    def(DictType, "keys", function(self) return setmetatable({ d = self }, KeysView) end)
    def(DictType, "values", function(self) return setmetatable({ d = self }, ValuesView) end)
    def(DictType, "items", function(self) return setmetatable({ d = self }, ItemsView) end)

    P.ITEMS = function(d)
        if getmetatable(d) == DictType then
            local keys, vals = d[KEYS], d[VALS]
            local start = d[COUNT]
            local i = 0
            return function()
                if d[COUNT] ~= start then throw(Exc.RuntimeError, "dictionary changed size during iteration") end
                keys, vals = d[KEYS], d[VALS]
                while true do
                    i = i + 1
                    if i > d[USED] then return nil end
                    local k = keys[i]
                    if k ~= TOMB then return true, k, vals[i] end
                end
            end
        end
        local items = py.callmethod(d, "items")
        local f, s, c = ITER(items)
        return function()
            local nc, v = f(s, c)
            if nc == nil then return nil end
            c = nc
            local a, b = UNPACK(v, 2)
            return true, a, b
        end
    end

    P.ZIP2 = function(x, y)
        local fx = get_next(py.getiter(x))
        local fy = get_next(py.getiter(y))
        return function()
            local a = fx()
            if a == nil then return nil end
            local b = fy()
            if b == nil then return nil end
            return true, a, b
        end
    end

    local function set_repr(self)
        local c = getmetatable(self)
        local name = c[NAME]
        if self.used == 0 then return name .. "()" end
        if py.repr_guard(self) then return name .. "(...)" end
        local parts = {}
        local ok, err = pcall(function()
            for v in set_iter(self) do parts[#parts + 1] = repr(v) end
        end)
        py.repr_unguard(self)
        if not ok then error(err, 0) end
        local body = "{" .. tconcat(parts, ", ") .. "}"
        if c == SetType then return body end
        return name .. "(" .. body .. ")"
    end
    for _, S in ipairs({ SetType, FrozenSetType }) do
        def(S, "__repr__", set_repr)
        def(S, "__len__", function(self) return self.used end)
        def(S, "__contains__", function(self, v)
            local ok, r = pcall(set_find, self, v)
            if ok then return r end
            if py.isinstance(r, Exc.TypeError) and is_set(v) then return set_find(self, py.frozenset_of(v)) end
            error(r, 0)
        end)
        def(S, "__iter__", function(self) return make_lua_iterator(set_iter(self), "set_iterator") end)
        S[FLAGS].iter = set_iter
        def(S, "copy", function(self) return set_copy(self) end)
        def(S, "union", function(self, ...)
            return set_union(self, { ... }, getmetatable(self) == FrozenSetType and FrozenSetType or SetType)
        end, { args = { "self" }, vararg = "others" })
        def(S, "intersection", function(self, ...)
            local r = self
            local n = select("#", ...)
            if n == 0 then return set_copy(self) end
            for i = 1, n do r = set_intersection(r, select(i, ...), getmetatable(self)) end
            return r
        end, { args = { "self" }, vararg = "others" })
        def(S, "difference", function(self, ...)
            local r = self
            local n = select("#", ...)
            if n == 0 then return set_copy(self) end
            for i = 1, n do r = set_difference(r, select(i, ...), getmetatable(self)) end
            return r
        end, { args = { "self" }, vararg = "others" })
        def(S, "symmetric_difference", function(self, other) return set_symmetric_difference(self, other) end)
        def(S, "issubset", function(self, other) return set_issubset(self, other) end)
        def(S, "issuperset", function(self, other) return set_issubset(as_set(other), self) end)
        def(S, "isdisjoint", function(self, other)
            for _, v in ITER(other) do if set_find(self, v) then return false end end
            return true
        end)
        def(S, "__or__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return set_union(a, { b })
        end)
        def(S, "__and__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return set_intersection(a, b)
        end)
        def(S, "__sub__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return set_difference(a, b)
        end)
        def(S, "__xor__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return set_symmetric_difference(a, b)
        end)
        def(S, "__eq__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return a.used == b.used and set_issubset(a, b)
        end)
        def(S, "__ne__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return not (a.used == b.used and set_issubset(a, b))
        end)
        def(S, "__le__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return set_issubset(a, b)
        end)
        def(S, "__lt__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return a.used < b.used and set_issubset(a, b)
        end)
        def(S, "__ge__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return set_issubset(b, a)
        end)
        def(S, "__gt__", function(a, b)
            if not is_set(b) then return NotImplemented end
            return a.used > b.used and set_issubset(b, a)
        end)
        def(S, "__class_getitem__", py.class_getitem)
    end
    def(SetType, "add", function(self, v) set_add(self, v) return None end)
    def(SetType, "remove", function(self, v)
        if not set_discard(self, v) then py.key_error(v) end
        return None
    end)
    def(SetType, "discard", function(self, v) set_discard(self, v) return None end)
    def(SetType, "pop", function(self)
        if self.used == 0 then throw(Exc.KeyError, "pop from an empty set") end
        if self.mode then
            for i = 1, self.n do
                local v = self.order[i]
                if v ~= TOMB then set_discard(self, v) return v end
            end
        end
        local slots, mask = self.slots, self.mask
        local i = self.finger % (mask + 1)
        while true do
            local e = slots[i]
            if e and e ~= DUMMY then
                set_discard(self, e[1])
                self.finger = i + 1
                return e[1]
            end
            i = i + 1
            if i > mask then i = 0 end
        end
    end)
    def(SetType, "clear", function(self)
        self.slots, self.map, self.cmap, self.used, self.fill, self.mask, self.finger = {}, {}, nil, 0, 0, 7, 0
        self.mode, self.order, self.n = nil, nil, nil
        return None
    end)
    def(SetType, "update", function(self, ...)
        for i = 1, select("#", ...) do set_update(self, (select(i, ...))) end
        return None
    end, { args = { "self" }, vararg = "others" })
    local function replace_body(self, r)
        self.slots, self.map, self.cmap, self.used, self.fill, self.mask, self.finger = r.slots, r.map, r.cmap, r.used, r.fill, r.mask, r.finger
        self.mode, self.order, self.n = r.mode, r.order, r.n
    end
    def(SetType, "intersection_update", function(self, ...)
        local r = self
        for i = 1, select("#", ...) do r = set_intersection(r, select(i, ...), SetType) end
        replace_body(self, r)
        return None
    end, { args = { "self" }, vararg = "others" })
    def(SetType, "difference_update", function(self, ...)
        for i = 1, select("#", ...) do
            for _, v in ITER((select(i, ...))) do set_discard(self, v) end
        end
        return None
    end, { args = { "self" }, vararg = "others" })
    def(SetType, "symmetric_difference_update", function(self, other)
        set_symmetric_difference_update(self, other)
        return None
    end)
    def(SetType, "__ior__", function(a, b)
        if not is_set(b) then return NotImplemented end
        set_update(a, b)
        return a
    end)
    def(SetType, "__iand__", function(a, b)
        if not is_set(b) then return NotImplemented end
        replace_body(a, set_intersection(a, b, SetType))
        return a
    end)
    def(SetType, "__isub__", function(a, b)
        if not is_set(b) then return NotImplemented end
        for v in set_iter(set_copy(b)) do set_discard(a, v) end
        return a
    end)
    def(SetType, "__ixor__", function(a, b)
        if not is_set(b) then return NotImplemented end
        set_symmetric_difference_update(a, b)
        return a
    end)
    SetType[FLAGS].unhashable = true
    def(SetType, "__hash__", None, false)
    def(SetType, "__init__", function(self, it)
        self.slots, self.map, self.cmap, self.used, self.fill, self.mask, self.finger = {}, {}, nil, 0, 0, 7, 0
        self.mode, self.order, self.n = nil, nil, nil
        if it ~= nil then set_update(self, it) end
        return None
    end, { args = { "self", "iterable" }, ndefaults = 1 })
    def(SetType, "__new__", function(cls) return set_empty(cls) end, { args = { "cls" }, vararg = "args", static = true })
    def(FrozenSetType, "__new__", function(cls, it)
        if cls == FrozenSetType and getmetatable(it) == FrozenSetType then return it end
        return set_new(it, cls)
    end, { args = { "cls", "iterable" }, ndefaults = 1, static = true })
    def(FrozenSetType, "__init__", function() return None end, { args = { "self" }, vararg = "args", kwarg = "kw" })
    def(FrozenSetType, "__hash__", function(self)
        local hhi, hlo = 0, 0
        for v in set_iter(self) do
            local ehi, elo = u64_of(hash(v))
            local x_hi, x_lo = ehi, bxor32(elo, 89869747)
            local s_hi = bor32(lshift32(ehi, 16), rshift32(elo, 16))
            local s_lo = lshift32(elo, 16)
            x_hi, x_lo = bxor32(x_hi, s_hi), bxor32(x_lo, s_lo)
            x_hi, x_lo = u64_mul(x_hi, x_lo, 0, 3644798167)
            hhi, hlo = bxor32(hhi, x_hi), bxor32(hlo, x_lo)
        end
        local empties = self.mode and 0 or (self.mask + 1 - self.fill)
        if empties % 2 == 1 then
            local z_hi, z_lo = u64_mul(0, 89869747, 0, 3644798167)
            hhi, hlo = bxor32(hhi, z_hi), bxor32(hlo, z_lo)
        end
        local r11_hi, r11_lo = rshift32(hhi, 11), bor32(rshift32(hlo, 11), lshift32(hhi, 21))
        local r25_hi, r25_lo = rshift32(hhi, 25), bor32(rshift32(hlo, 25), lshift32(hhi, 7))
        hhi = bxor32(hhi, bxor32(r11_hi, r25_hi))
        hlo = bxor32(hlo, bxor32(r11_lo, r25_lo))
        hhi, hlo = u64_mul(hhi, hlo, 0, 69069)
        hhi, hlo = u64_add(hhi, hlo, 0, 907133923)
        if hhi == 0xFFFFFFFF and hlo == 0xFFFFFFFF then return 590923713 end
        return u64_signed(hhi, hlo)
    end)

    local function range_new(start, stop, step)
        local a, b, s = index_of(start), index_of(stop), index_of(step)
        if s == 0 then throw(Exc.ValueError, "range() arg 3 must not be zero") end
        local n
        if type(a) == "number" and type(b) == "number" and type(s) == "number" then
            if s > 0 then
                n = b > a and floor((b - a - 1) / s) + 1 or 0
            else
                n = a > b and floor((a - b - 1) / -s) + 1 or 0
            end
        else
            if not big.is_neg(s) then
                if big.cmp(b, a) > 0 then n = big.add(big.divmod(big.sub(big.sub(b, a), 1), s), 1) else n = 0 end
            else
                if big.cmp(a, b) > 0 then n = big.add(big.divmod(big.sub(big.sub(a, b), 1), big.neg(s)), 1) else n = 0 end
            end
        end
        return setmetatable({ start = a, stop = b, step = s, len = n }, RangeType)
    end
    py.range_new = range_new

    local function range_builtin(a, b, c)
        if a == nil then throw(Exc.TypeError, "range expected at least 1 argument, got 0") end
        if b == nil then return range_new(0, a, 1) end
        if c == nil then return range_new(a, b, 1) end
        return range_new(a, b, c)
    end
    P.RANGE = py.builtin("range", range_builtin)
    py.range_builtin = P.RANGE

    P.RANGEN = function(n)
        local t = type(n)
        if t == "number" and n % 1 == 0 then
            if n < 0 then return 0 end
            return n
        end
        local v = index_of(n)
        if type(v) ~= "number" then
            if big.is_neg(v) then return 0 end
            return 9007199254740991
        end
        if v < 0 then return 0 end
        return v
    end
    P.RANGE2 = function(a, b)
        local r = range_new(a, b, 1)
        local n = r.len
        if type(n) ~= "number" then n = 9007199254740991 end
        return r.start, n
    end
    P.RANGE3 = function(a, b, s)
        local r = range_new(a, b, s)
        local n = r.len
        if type(n) ~= "number" then n = 9007199254740991 end
        return r.start, n, r.step
    end

    def(RangeType, "__repr__", function(r)
        if r.step == 1 then return sformat("range(%s, %s)", py.int_str(r.start), py.int_str(r.stop)) end
        return sformat("range(%s, %s, %s)", py.int_str(r.start), py.int_str(r.stop), py.int_str(r.step))
    end)
    def(RangeType, "__len__", function(r)
        if type(r.len) ~= "number" then throw(Exc.OverflowError, "Python int too large to convert to C ssize_t") end
        return r.len
    end)
    def(RangeType, "__getitem__", function(r, i)
        if getmetatable(i) == SliceType then
            local n = r.len
            local start, stop, step = slice_indices(i.start, i.stop, i.step, n)
            return range_new(py.add(r.start, py.mul(start, r.step)), py.add(r.start, py.mul(stop, r.step)), py.mul(step, r.step))
        end
        local k = index_of(i, "range")
        if big.is_neg(k) then k = py.add(k, r.len) end
        if big.is_neg(k) or big.cmp(k, r.len) >= 0 then throw(Exc.IndexError, "range object index out of range") end
        return py.add(r.start, py.mul(k, r.step))
    end)
    def(RangeType, "__contains__", function(r, v)
        local x = intval(v)
        if x == nil or type(v) == "table" and getmetatable(v) ~= IntType then
            for _, y in ITER(r) do if BEQ(y, v) then return true end end
            return false
        end
        local s = r.step
        if not big.is_neg(s) then
            if big.cmp(x, r.start) < 0 or big.cmp(x, r.stop) >= 0 then return false end
        else
            if big.cmp(x, r.start) > 0 or big.cmp(x, r.stop) <= 0 then return false end
        end
        local _, rem = big.divmod(big.sub(x, r.start), s)
        return rem == 0
    end)
    def(RangeType, "__iter__", function(r)
        local f = iter_slow(r, RangeType)
        return make_lua_iterator(function()
            local _, v = f()
            return v
        end, "range_iterator")
    end)
    def(RangeType, "__reversed__", function(r)
        local n = r.len
        local k = n
        return make_lua_iterator(function()
            k = py.sub(k, 1)
            if big.is_neg(k) then return nil end
            return py.add(r.start, py.mul(k, r.step))
        end, "range_iterator")
    end)
    def(RangeType, "index", function(r, v)
        if not RangeType[1].__contains__(r, v) then throw(Exc.ValueError, "%s is not in range", repr(v)) end
        local q = big.divmod(big.sub(intval(v), r.start), r.step)
        return q
    end)
    def(RangeType, "count", function(r, v)
        return RangeType[1].__contains__(r, v) and 1 or 0
    end)
    def(RangeType, "__eq__", function(a, b)
        if getmetatable(b) ~= RangeType then return NotImplemented end
        if not BEQ(a.len, b.len) then return false end
        if a.len == 0 then return true end
        if not BEQ(a.start, b.start) then return false end
        if a.len == 1 then return true end
        return BEQ(a.step, b.step)
    end)
    def(RangeType, "__hash__", function(r) return tuple_hash(tuple_of({ r.len, r.start, r.step })) end)
    def(RangeType, "__bool__", function(r) return r.len ~= 0 end)
    def(RangeType, "start", py.getset("start", function(r) return r.start end))
    def(RangeType, "stop", py.getset("stop", function(r) return r.stop end))
    def(RangeType, "step", py.getset("step", function(r) return r.step end))
    def(RangeType, "__new__", function(_, a, b, c) return range_builtin(a, b, c) end,
        { args = { "cls", "start", "stop", "step" }, ndefaults = 2, static = true })
    RangeType[FLAGS].truth = function(r) return r.len ~= 0 end
    RangeType[FLAGS].builtin_truth = true

    local function bytes_of(s) return setmetatable({ s = s }, BytesType) end
    py.bytes_of = bytes_of
    P.BYTES = bytes_of

    local function bval(x)
        if type(x) ~= "table" then return nil end
        local c = getmetatable(x)
        if c == BytesType then return x.s end
        if c and rawget(c, FLAGS) and c[FLAGS].base == "bytes" then return x.s end
        return nil
    end
    py.bval = bval

    local function bytes_repr(s, prefix)
        local quote = "'"
        if sfind(s, "'", 1, true) and not sfind(s, '"', 1, true) then quote = '"' end
        local out = {}
        for i = 1, #s do
            local b = sbyte(s, i)
            local c = schar(b)
            if c == quote or c == "\\" then
                out[i] = "\\" .. c
            elseif b == 9 then out[i] = "\\t"
            elseif b == 10 then out[i] = "\\n"
            elseif b == 13 then out[i] = "\\r"
            elseif b < 32 or b >= 127 then out[i] = sformat("\\x%02x", b)
            else out[i] = c end
        end
        return (prefix or "b") .. quote .. tconcat(out) .. quote
    end
    py.bytes_repr = bytes_repr

    def(BytesType, "__repr__", function(b) return bytes_repr(b.s) end)
    def(BytesType, "__len__", function(b) return #b.s end)
    def(BytesType, "__getitem__", function(b, i)
        if getmetatable(i) == SliceType then return bytes_of(py.str_slice(b.s, i.start, i.stop, i.step)) end
        local k = seq_index(b.s, i, #b.s, "index")
        return sbyte(b.s, k)
    end)
    def(BytesType, "__iter__", function(b)
        local i = 0
        local s = b.s
        return make_lua_iterator(function()
            i = i + 1
            if i <= #s then return sbyte(s, i) end
        end, "bytes_iterator")
    end)
    def(BytesType, "__eq__", function(a, b)
        local y = bval(b)
        if y == nil then return NotImplemented end
        return a.s == y
    end)
    def(BytesType, "__lt__", function(a, b)
        local y = bval(b)
        if y == nil then return NotImplemented end
        return a.s < y
    end)
    def(BytesType, "__le__", function(a, b)
        local y = bval(b)
        if y == nil then return NotImplemented end
        return a.s <= y
    end)
    def(BytesType, "__gt__", function(a, b)
        local y = bval(b)
        if y == nil then return NotImplemented end
        return a.s > y
    end)
    def(BytesType, "__ge__", function(a, b)
        local y = bval(b)
        if y == nil then return NotImplemented end
        return a.s >= y
    end)
    def(BytesType, "__hash__", function(b) return str_hash(b.s) end)
    def(BytesType, "__add__", function(a, b)
        local y = bval(b)
        if y == nil then
            local radd = lookup(typeof(b), "__radd__")
            if radd then
                local r = radd(b, a)
                if r ~= NotImplemented then return r end
            end
            throw(Exc.TypeError, "can't concat %s to %s", type_name(b), type_name(a))
        end
        return bytes_of(a.s .. y)
    end)
    local function bytes_repeat(a, k)
        if type(k) ~= "number" and py.numkind(k) ~= "int" and not lookup(typeof(k), "__index__") then return NotImplemented end
        local n = index_of(k)
        if type(n) ~= "number" then throw(Exc.OverflowError, "cannot fit 'int' into an index-sized integer") end
        return bytes_of(n > 0 and string.rep(a.s, n) or "")
    end
    def(BytesType, "__mul__", bytes_repeat)
    def(BytesType, "__rmul__", bytes_repeat)
    def(BytesType, "__mod__", function(a, values)
        local conv
        if getmetatable(values) == TupleType then
            local t = {}
            for i = 1, #values do t[i] = bval(values[i]) or values[i] end
            conv = tuple_of(t)
        else
            conv = bval(values) or values
        end
        local fmt = string.gsub(a.s, "%%([%-+ #0]*%d*%.?%d*)([%%b])", function(spec, ch)
            if ch == "b" then return "%" .. spec .. "s" end
        end)
        return bytes_of(py.percent_format(fmt, conv))
    end)
    def(BytesType, "__contains__", function(b, x)
        if type(x) == "number" then
            if x % 1 ~= 0 then throw(Exc.TypeError, "a bytes-like object is required, not 'float'") end
            if x < 0 or x > 255 then throw(Exc.ValueError, "byte must be in range(0, 256)") end
            return sfind(b.s, schar(x), 1, true) ~= nil
        end
        if type(x) == "boolean" then return sfind(b.s, schar(x and 1 or 0), 1, true) ~= nil end
        local y = bval(x)
        if y then return sfind(b.s, y, 1, true) ~= nil end
        throw(Exc.TypeError, "a bytes-like object is required, not '%s'", type_name(x))
    end)
    def(BytesType, "decode", function(b, encoding, errors)
        return py.decode_bytes(b.s, encoding, errors)
    end, { args = { "self", "encoding", "errors" }, ndefaults = 2 })
    def(BytesType, "hex", function(b, sep, bytes_per_sep)
        local out = {}
        for i = 1, #b.s do out[i] = sformat("%02x", sbyte(b.s, i)) end
        if sep == nil or sep == None then return tconcat(out) end
        local sepstr = bval(sep) or sep
        local per = bytes_per_sep == nil and 1 or intval(bytes_per_sep)
        local groups = {}
        if per > 0 then
            local first = #out % per
            if first == 0 then first = per end
            local i = 1
            local size = first
            while i <= #out do
                groups[#groups + 1] = tconcat(out, "", i, math.min(i + size - 1, #out))
                i = i + size
                size = per
            end
        else
            per = -per
            for i = 1, #out, per do groups[#groups + 1] = tconcat(out, "", i, math.min(i + per - 1, #out)) end
        end
        return tconcat(groups, sepstr)
    end, { args = { "self", "sep", "bytes_per_sep" }, ndefaults = 2 })
    def(BytesType, "fromhex", py.make_classmethod(py.builtin("fromhex", function(cls, s)
        if type(s) ~= "string" then throw(Exc.TypeError, "fromhex() argument must be str, not %s", py.type_name(s)) end
        local out = {}
        local i, n = 1, #s
        while i <= n do
            local c = ssub(s, i, i)
            if c == " " or c == "\t" or c == "\n" or c == "\r" or c == "\v" or c == "\f" then
                i = i + 1
            else
                local pair = ssub(s, i, i + 1)
                if not pair:match("^%x%x$") then
                    local bad = pair:match("^%x") and i + 1 or i
                    throw(Exc.ValueError, "non-hexadecimal number found in fromhex() arg at position %d", bad - 1)
                end
                out[#out + 1] = schar(tonumber(pair, 16))
                i = i + 2
            end
        end
        local b = setmetatable({ s = tconcat(out) }, BytesType)
        if cls ~= BytesType then return cls(b) end
        return b
    end)))
    local function unwrap_bytes(x)
        local y = bval(x)
        if y then return y end
        if type(x) == "table" and getmetatable(x) == TupleType then
            local t = {}
            for i = 1, #x do t[i] = unwrap_bytes(x[i]) end
            return tuple_of(t)
        end
        if type(x) == "table" and getmetatable(x) == ListType then
            local t = {}
            for i = 1, #x do t[i] = unwrap_bytes(x[i]) end
            return list_of(t)
        end
        return x
    end
    local function wrap_bytes(x)
        if type(x) == "string" then return setmetatable({ s = x }, BytesType) end
        local c = getmetatable(x)
        if c == ListType or c == TupleType then
            local t = {}
            for i = 1, #x do t[i] = wrap_bytes(x[i]) end
            return setmetatable(t, c)
        end
        return x
    end
    for _, name in ipairs({
        "capitalize", "center", "count", "endswith", "expandtabs", "find", "index", "isalnum", "isalpha",
        "isascii", "isdigit", "islower", "isspace", "istitle", "isupper", "join", "ljust", "lower", "lstrip", "partition",
        "removeprefix", "removesuffix", "replace", "rfind", "rindex", "rjust", "rpartition", "rsplit", "rstrip", "split",
        "splitlines", "startswith", "strip", "swapcase", "title", "upper", "zfill",
    }) do
        local method = name == "index" and "find" or name == "rindex" and "rfind" or name
        def(BytesType, name, function(self, ...)
            local n = select("#", ...)
            local args = { ... }
            if name == "join" then
                local parts = {}
                for _, v in py.iterate(args[1]) do
                    local y = bval(v)
                    if not y then
                        throw(Exc.TypeError, "sequence item %d: expected a bytes-like object, %s found", #parts, py.type_name(v))
                    end
                    parts[#parts + 1] = y
                end
                return bytes_of(tconcat(parts, self.s))
            end
            for i = 1, n do args[i] = unwrap_bytes(args[i]) end
            local kw = py.take_kw()
            local r
            if kw and kw[0][1] then
                for k, v in pairs(kw) do if k ~= 0 then kw[k] = unwrap_bytes(v) end end
                r = py.call_dict(py.getattr(self.s, method), args, n, kw)
            else
                r = py.callmethod(self.s, method, table.unpack(args, 1, n))
            end
            if method ~= name and r == -1 then throw(Exc.ValueError, "subsection not found") end
            return wrap_bytes(r)
        end, { args = { "self" }, vararg = "args", kwarg = "kwargs" })
    end
    def(BytesType, "__new__", function(cls, x, encoding, errors)
        if x == nil then return setmetatable({ s = "" }, cls) end
        if type(x) == "string" then
            if encoding == nil then throw(Exc.TypeError, "string argument without an encoding") end
            return setmetatable({ s = py.encode_str(x, encoding, errors) }, cls)
        end
        if type(x) == "number" and x % 1 == 0 then
            if x < 0 then throw(Exc.ValueError, "negative count") end
            return setmetatable({ s = string.rep("\0", x) }, cls)
        end
        local y = bval(x)
        if y then return setmetatable({ s = y }, cls) end
        local out = {}
        for _, v in ITER(x) do
            local n = index_of(v)
            if n < 0 or n > 255 then throw(Exc.ValueError, "bytes must be in range(0, 256)") end
            out[#out + 1] = schar(n)
        end
        return setmetatable({ s = tconcat(out) }, cls)
    end, { args = { "cls", "source", "encoding", "errors" }, ndefaults = 3, static = true })

    function py.contains_slow(container, item)
        local c = getmetatable(container)
        if c == DictType then return dict_get(container, item) ~= nil end
        if c == SetType or c == FrozenSetType then return SetType[1].__contains__(container, item) end
        local T = typeof(container)
        local m = lookup(T, "__contains__")
        if m then return py.truth(m(container, item)) end
        if lookup(T, "__iter__") == nil and lookup(T, "__getitem__") == nil then
            throw(Exc.TypeError, "argument of type '%s' is not iterable", type_name(container))
        end
        for _, v in ITER(container) do
            if v == item or BEQ(v, item) then return true end
        end
        return false
    end

    P.LISTX = function(flags, ...)
        local out, n = {}, 0
        local args = { ... }
        for i = 1, #flags do
            if ssub(flags, i, i) == "*" then
                local x = args[i]
                local c = getmetatable(x)
                if c ~= ListType and c ~= TupleType and c ~= STRMT and lookup(typeof(x), "__iter__") == nil
                    and lookup(typeof(x), "__getitem__") == nil then
                    throw(Exc.TypeError, "Value after * must be an iterable, not %s", type_name(x))
                end
                for _, v in ITER(x) do
                    n = n + 1
                    out[n] = v
                end
            else
                n = n + 1
                out[n] = args[i]
            end
        end
        return list_of(out)
    end
    P.TUPLEX = function(flags, ...)
        local l = P.LISTX(flags, ...)
        return setmetatable(l, TupleType)
    end
    P.LISTN = function(...) return list_of({ ... }) end
    P.TUP = function(...)
        if select("#", ...) == 0 then return EMPTY_TUPLE end
        return tuple_of({ ... })
    end

    function py.layout_new(cls)
        local base = cls[FLAGS].base
        if base == "dict" then return setmetatable({ {}, {}, {}, 0, 0 }, cls) end
        if base == "set" then return set_empty(cls) end
        return setmetatable({}, cls)
    end

    local DictProxy = py.builtin_class("instance_dict", { DictType }, "dict")
    function py.instance_dict_view(o)
        local c = getmetatable(o)
        local f = c[FLAGS]
        local raw = f.managed and rawget(o, 0) or o
        if f.managed and not raw then
            raw = {}
            rawset(o, 0, raw)
        end
        local d = setmetatable({ {}, {}, {}, 0, 0 }, DictProxy)
        d.raw = raw
        local keys = {}
        for k in pairs(raw) do
            if type(k) == "string" then keys[#keys + 1] = k end
        end
        local rank = py.attr_rank(c)
        table.sort(keys, function(a, b)
            local ra, rb = rank[a], rank[b]
            if ra and rb then return ra < rb end
            if ra then return true end
            if rb then return false end
            return a < b
        end)
        for i = 1, #keys do dict_set(d, keys[i], raw[keys[i]]) end
        return d
    end

    local function attr_order(T, out, seen)
        if T == py.object or seen[T] then return end
        seen[T] = true
        local f = T[FLAGS]
        local own = f.attrorder
        if not own then
            local ann = T[py.K.DICT].__annotations__
            if ann and getmetatable(ann) == DictType then
                own = {}
                for k in dict_iter_kv(ann) do if type(k) == "string" then own[#own + 1] = k end end
            end
        end
        local parent = T[py.K.MRO][2]
        local hasSuper = false
        for i = 1, own and #own or 0 do
            if own[i] == "*super*" then hasSuper = true end
        end
        if not hasSuper and parent then attr_order(parent, out, seen) end
        for i = 1, own and #own or 0 do
            local name = own[i]
            if name == "*super*" then
                if parent then attr_order(parent, out, seen) end
            elseif not out.index[name] then
                out[#out + 1] = name
                out.index[name] = #out
            end
        end
    end
    function py.attr_rank(c)
        local f = c[FLAGS]
        local rank = f.attrrank
        if rank then return rank end
        local out = { index = {} }
        attr_order(c, out, {})
        rank = out.index
        f.attrrank = rank
        return rank
    end
    def(DictProxy, "__setitem__", function(self, k, v)
        dict_set(self, k, v)
        rawset(self.raw, k, v)
    end)
    def(DictProxy, "__delitem__", function(self, k)
        if dict_del(self, k) == nil then py.key_error(k) end
        rawset(self.raw, k, nil)
    end)
    def(DictProxy, "update", function(self, other)
        dict_update(self, other)
        for k, v in dict_iter_kv(self) do if type(k) == "string" then rawset(self.raw, k, v) end end
        return None
    end)
    def(DictProxy, "pop", function(self, k, default)
        local v = dict_del(self, k)
        if v ~= nil then rawset(self.raw, k, nil) return v end
        if default ~= nil then return default end
        py.key_error(k)
    end, { args = { "self", "key", "default" }, ndefaults = 1 })
    def(DictProxy, "setdefault", function(self, k, default)
        local v = dict_get(self, k)
        if v ~= nil then return v end
        if default == nil then default = None end
        dict_set(self, k, default)
        rawset(self.raw, k, default)
        return default
    end, { args = { "self", "key", "default" }, ndefaults = 1 })
    def(DictProxy, "__repr__", DictType[1].__repr__)
    py.refresh(DictProxy)

    py.TupleIndex = seq_index
    py.ListIterType = ListIterType
    py.IteratorType = IteratorType
    py.set_merge = set_merge
    py.set_union, py.set_intersection, py.set_difference, py.set_symmetric_difference = set_union, set_intersection, set_difference,
        set_symmetric_difference
    py.set_issubset = set_issubset
    py.u64_of = u64_of
    py.tuple_hash = tuple_hash
end
