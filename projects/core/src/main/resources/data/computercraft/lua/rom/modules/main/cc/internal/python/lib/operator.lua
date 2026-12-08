-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's operator module.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local Exc, throw = py.Exc, py.throw
    local builtin, def = py.builtin, py.def
    local select, setmetatable, type = select, setmetatable, type
    local None = py.None
    local tuple_of = py.tuple_of

    local M = {}
    local function f(name, fn, meta) M[name] = builtin(name, fn, meta) end

    f("add", P.ADD)
    f("sub", P.SUB)
    f("mul", P.MUL)
    f("truediv", P.DIV)
    f("floordiv", P.FDIV)
    f("mod", P.MOD)
    f("pow", P.POW)
    f("matmul", P.MATMUL)
    f("lshift", P.SHL)
    f("rshift", P.SHR)
    f("and_", P.BAND)
    f("or_", P.BOR)
    f("xor", P.BXOR)
    f("neg", P.NEG)
    f("pos", P.POS)
    f("invert", P.INV)
    f("inv", P.INV)
    f("abs", function(x) return py.builtins.abs(x) end)
    f("not_", function(x) return not py.truth(x) end)
    f("truth", function(x) return py.truth(x) end)
    f("eq", P.EQ)
    f("ne", P.NE)
    f("lt", P.LT)
    f("le", P.LE)
    f("gt", P.GT)
    f("ge", P.GE)
    f("is_", function(a, b) return a == b end)
    f("is_not", function(a, b) return a ~= b end)
    f("contains", function(a, b) return P.IN(a, b) end)
    f("getitem", function(a, b) return py.getitem(a, b) end)
    f("setitem", function(a, b, c) py.setitem(a, b, c) return None end)
    f("delitem", function(a, b) py.delitem(a, b) return None end)
    f("concat", function(a, b)
        if not py.lookup(py.typeof(a), "__getitem__") then
            throw(Exc.TypeError, "'%s' object can't be concatenated", py.type_name(a))
        end
        return P.ADD(a, b)
    end)
    f("index", function(a) return py.index_of(a) end)
    f("countOf", function(a, b)
        local n = 0
        for _, v in py.iterate(a) do if v == b or P.BEQ(v, b) then n = n + 1 end end
        return n
    end)
    f("indexOf", function(a, b)
        local i = 0
        for _, v in py.iterate(a) do
            if v == b or P.BEQ(v, b) then return i end
            i = i + 1
        end
        throw(Exc.ValueError, "sequence.index(x): x not in sequence")
    end)
    f("length_hint", function(o, default)
        local ok, n = pcall(py.builtins.len, o)
        if ok then return n end
        return default or 0
    end, { args = { "obj", "default" }, ndefaults = 1 })
    for _, pair in ipairs({
        { "iadd", P.IADD }, { "isub", P.ISUB }, { "imul", P.IMUL }, { "itruediv", P.IDIV }, { "ifloordiv", P.IFDIV },
        { "imod", P.IMOD }, { "ipow", P.IPOW }, { "ilshift", P.ISHL }, { "irshift", P.ISHR }, { "iand", P.IBAND }, { "ior", P.IBOR },
        { "ixor", P.IBXOR }, { "iconcat", P.IADD }, { "imatmul", P.IMATMUL },
    }) do
        f(pair[1], pair[2])
    end
    for _, name in ipairs({
        "add", "sub", "mul", "truediv", "floordiv", "mod", "pow", "lshift", "rshift", "and_", "or_", "xor", "neg",
        "pos", "invert", "abs", "eq", "ne", "lt", "le", "gt", "ge", "getitem", "setitem", "delitem", "contains", "index", "concat",
    }) do
        local dunder = "__" .. name:gsub("_$", "") .. "__"
        M[dunder] = M[name]
    end

    local ItemGetter = py.builtin_class("itemgetter", nil, "object")
    ItemGetter[py.K.MOD] = "operator"
    def(ItemGetter, "__new__", function(cls, ...)
        local n = select("#", ...)
        if n == 0 then throw(Exc.TypeError, "itemgetter expected 1 argument, got 0") end
        return setmetatable({ items = { ... }, n = n }, cls)
    end, { args = { "cls" }, vararg = "items", static = true })
    def(ItemGetter, "__call__", function(self, obj)
        if self.n == 1 then return py.getitem(obj, self.items[1]) end
        local out = {}
        for i = 1, self.n do out[i] = py.getitem(obj, self.items[i]) end
        return tuple_of(out)
    end)
    def(ItemGetter, "__repr__", function(self)
        local parts = {}
        for i = 1, self.n do parts[i] = py.repr(self.items[i]) end
        return "operator.itemgetter(" .. table.concat(parts, ", ") .. ")"
    end)
    py.refresh(ItemGetter)
    M.itemgetter = ItemGetter

    local AttrGetter = py.builtin_class("attrgetter", nil, "object")
    AttrGetter[py.K.MOD] = "operator"
    def(AttrGetter, "__new__", function(cls, ...)
        local n = select("#", ...)
        if n == 0 then throw(Exc.TypeError, "attrgetter expected 1 argument, got 0") end
        local names = { ... }
        for i = 1, n do
            if type(names[i]) ~= "string" then throw(Exc.TypeError, "attribute name must be a string") end
        end
        return setmetatable({ names = names, n = n }, cls)
    end, { args = { "cls" }, vararg = "attrs", static = true })
    local function resolve(obj, name)
        for part in name:gmatch("[^.]+") do obj = py.getattr(obj, part) end
        return obj
    end
    def(AttrGetter, "__call__", function(self, obj)
        if self.n == 1 then return resolve(obj, self.names[1]) end
        local out = {}
        for i = 1, self.n do out[i] = resolve(obj, self.names[i]) end
        return tuple_of(out)
    end)
    def(AttrGetter, "__repr__", function(self)
        local parts = {}
        for i = 1, self.n do parts[i] = py.repr(self.names[i]) end
        return "operator.attrgetter(" .. table.concat(parts, ", ") .. ")"
    end)
    py.refresh(AttrGetter)
    M.attrgetter = AttrGetter

    local MethodCaller = py.builtin_class("methodcaller", nil, "object")
    MethodCaller[py.K.MOD] = "operator"
    def(MethodCaller, "__new__", function(cls, name, ...)
        local kw = py.take_kw()
        return setmetatable({ name = name, args = { ... }, n = select("#", ...), kw = kw }, cls)
    end, { args = { "cls", "name" }, vararg = "args", kwarg = "kwargs", static = true })
    def(MethodCaller, "__call__", function(self, obj)
        local m = py.getattr(obj, self.name)
        if self.kw and self.kw[0][1] then
            return py.call_dict(m, { table.unpack(self.args, 1, self.n) }, self.n, py.copy_kw(self.kw))
        end
        return m(table.unpack(self.args, 1, self.n))
    end)
    def(MethodCaller, "__repr__", function(self)
        local parts = { py.repr(self.name) }
        for i = 1, self.n do parts[#parts + 1] = py.repr(self.args[i]) end
        return "operator.methodcaller(" .. table.concat(parts, ", ") .. ")"
    end)
    py.refresh(MethodCaller)
    M.methodcaller = MethodCaller

    return py.lua_module("operator", M)
end
