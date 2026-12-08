-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Pattern matching helpers (`match` statements), complex numbers, big int
literals and the attributes of function objects.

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
    local type, getmetatable, setmetatable, rawget = type, getmetatable, setmetatable, rawget
    local floor, huge, sqrt, atan2, cos, sin, log, exp = math.floor, math.huge, math.sqrt, math.atan, math.cos, math.sin, math.log, math.exp
    local sformat = string.format
    local Exc, throw = py.Exc, py.throw
    local type_name = py.type_name
    local None = py.None
    local def = py.def
    local big = py.big
    local list_of, tuple_of = py.list_of, py.tuple_of
    local numkind, tonum, F = py.numkind, py.tonum, py.F

    P.BIG = function(s)
        local neg = string.sub(s, 1, 1) == "-"
        if neg then s = string.sub(s, 2) end
        return big.from_digits(neg, s, 10)
    end

    local function is_sequence(x)
        local c = getmetatable(x)
        if c == py.list or c == py.tuple or c == py.range then return true end
        if type(x) ~= "table" or not (c and rawget(c, FLAGS)) then return false end
        local f = c[FLAGS]
        if f.base == "list" or f.base == "tuple" or f.match_sequence then return true end
        if f.base == "str" or f.base == "bytes" then return false end
        for _, base in ipairs(c[K.MRO]) do
            if base[FLAGS].match_sequence then return true end
        end
        return false
    end
    py.is_match_sequence = is_sequence

    local function is_mapping(x)
        local c = getmetatable(x)
        if c == py.dict then return true end
        if type(x) ~= "table" or not (c and rawget(c, FLAGS)) then return false end
        if c[FLAGS].base == "dict" then return true end
        for _, base in ipairs(c[K.MRO]) do
            if base[FLAGS].match_mapping then return true end
        end
        return false
    end
    py.is_match_mapping = is_mapping

    P.MSEQ = function(x)
        if not is_sequence(x) then return false end
        local c = getmetatable(x)
        if c == py.list or c == py.tuple then return #x end
        return py.builtins.len(x)
    end

    P.MSTAR = function(x, i, after)
        local n = P.MSEQ(x)
        local out = {}
        for k = i, n - after - 1 do out[#out + 1] = py.getitem(x, k) end
        return list_of(out)
    end

    P.MMAP = is_mapping

    local MISSING = {}
    P.MGET = function(x, key)
        if getmetatable(x) == py.dict then return py.dict_get(x, key) end
        local v = py.callmethod(x, "get", key, MISSING)
        if v == MISSING then return nil end
        return v
    end

    P.MREST = function(x, keys)
        local d = py.dict_new()
        for k in py.iterate_keys(x) do
            local skip = false
            for i = 1, #keys do
                if P.BEQ(keys[i], k) then skip = true break end
            end
            if not skip then py.dict_set(d, k, py.getitem(x, k)) end
        end
        return d
    end

    local SELF_MATCH = {}
    for _, T in ipairs({ py.bool, py.bytes, py.dict, py.float, py.frozenset, py.int, py.list, py.set, py.StrType, py.tuple }) do
        SELF_MATCH[T] = true
    end

    local function match_args(cls)
        local ma = py.getattr_or_nil(cls, "__match_args__")
        if ma == nil then return nil end
        if getmetatable(ma) ~= py.tuple then
            throw(Exc.TypeError, "%s.__match_args__ must be a tuple (got %s)", cls[NAME], type_name(ma))
        end
        return ma
    end

    P.MCLS = function(x, cls, npos)
        if not py.isclass(cls) then throw(Exc.TypeError, "called match pattern must be a type") end
        if npos > 0 then
            local self_match = false
            for _, base in ipairs(cls[K.MRO]) do
                if SELF_MATCH[base] then self_match = true break end
            end
            local ma = match_args(cls)
            local allowed = ma and #ma or (self_match and 1 or 0)
            if npos > allowed then
                throw(Exc.TypeError, "%s() accepts %d positional sub-pattern%s (%d given)", cls[NAME], allowed, allowed == 1 and "" or "s", npos)
            end
        end
        return py.builtins.isinstance(x, cls)
    end

    P.MATTR = function(x, cls, which)
        local name = which
        if type(which) == "number" then
            local ma = match_args(cls)
            if ma == nil then
                return x
            end
            name = ma[which + 1]
            if type(name) ~= "string" then
                throw(Exc.TypeError, "__match_args__ elements must be strings (got %s)", type_name(name))
            end
        end
        return py.getattr_or_nil(x, name)
    end

    local ComplexType = py.builtin_class("complex", nil, "complex")
    py.complex = ComplexType
    py.no_dict(ComplexType)
    ComplexType[FLAGS].immutable = true

    local function complex(re, im)
        return setmetatable({ re = re, im = im }, ComplexType)
    end
    py.make_complex = complex
    P.COMPLEX = function(re, im) return complex(re, im) end

    local function parts(x)
        local c = getmetatable(x)
        if c == ComplexType or (type(x) == "table" and c and rawget(c, FLAGS) and c[FLAGS].base == "complex") then return x.re, x.im end
        local k = numkind(x)
        if k then return tonum(x), 0 end
        return nil
    end
    py.complex_parts = parts

    local function comp_str(v)
        if v ~= v then return "nan" end
        if v == huge then return "inf" end
        if v == -huge then return "-inf" end
        if v % 1 == 0 and v > -1e16 and v < 1e16 then return sformat("%d", v) end
        return py.float_repr(v)
    end

    local function complex_repr(z)
        local re, im = z.re, z.im
        local imstr = comp_str(im)
        if re == 0 and not z.re_neg then return imstr .. "j" end
        local restr = z.re_neg and "-0" or comp_str(re)
        local sign = (im < 0 or (im == 0 and z.im_neg)) and "" or "+"
        if im ~= im then sign = "+" end
        return "(" .. restr .. sign .. imstr .. "j)"
    end
    def(ComplexType, "__repr__", complex_repr)
    def(ComplexType, "__str__", complex_repr)

    local function cdiv(ar, ai, br, bi)
        if br == 0 and bi == 0 then throw(Exc.ZeroDivisionError, "complex division by zero") end
        local abs_br, abs_bi = br < 0 and -br or br, bi < 0 and -bi or bi
        if abs_br >= abs_bi then
            local ratio = bi / br
            local denom = br + bi * ratio
            return (ar + ai * ratio) / denom, (ai - ar * ratio) / denom
        end
        local ratio = br / bi
        local denom = br * ratio + bi
        return (ar * ratio + ai) / denom, (ai * ratio - ar) / denom
    end

    local function cpow(ar, ai, br, bi)
        if br == 0 and bi == 0 then return 1, 0 end
        if ar == 0 and ai == 0 then
            if bi ~= 0 or br < 0 then throw(Exc.ZeroDivisionError, "0.0 to a negative or complex power") end
            return 0, 0
        end
        if bi == 0 and br % 1 == 0 and br > -100 and br < 100 then
            local n = br < 0 and -br or br
            local rr, ri = 1, 0
            local xr, xi = ar, ai
            while n > 0 do
                if n % 2 == 1 then rr, ri = rr * xr - ri * xi, rr * xi + ri * xr end
                n = floor(n / 2)
                if n > 0 then xr, xi = xr * xr - xi * xi, 2 * xr * xi end
            end
            if br < 0 then return cdiv(1, 0, rr, ri) end
            return rr, ri
        end
        local vabs = sqrt(ar * ar + ai * ai)
        local len = vabs ^ br
        local at = atan2(ai, ar)
        local phase = at * br
        if bi ~= 0 then
            len = len / exp(at * bi)
            phase = phase + bi * log(vabs)
        end
        return len * cos(phase), len * sin(phase)
    end

    local function cbinop(op, a, b)
        local ar, ai = parts(a)
        local br, bi = parts(b)
        if ar == nil or br == nil then return py.NotImplemented end
        if op == "+" then return complex(ar + br, ai + bi) end
        if op == "-" then return complex(ar - br, ai - bi) end
        if op == "*" then return complex(ar * br - ai * bi, ar * bi + ai * br) end
        if op == "/" then return complex(cdiv(ar, ai, br, bi)) end
        if op == "**" then return complex(cpow(ar, ai, br, bi)) end
        if op == "//" or op == "%" then throw(Exc.TypeError, "can't take floor or mod of complex number.") end
        return py.NotImplemented
    end
    for op, names in pairs(py.OPNAMES) do
        def(ComplexType, names[1], function(a, b) return cbinop(op, a, b) end)
        def(ComplexType, names[2], function(a, b) return cbinop(op, b, a) end)
    end
    def(ComplexType, "__neg__", function(z) return complex(-z.re, -z.im) end)
    def(ComplexType, "__pos__", function(z) return complex(z.re, z.im) end)
    def(ComplexType, "__abs__", function(z)
        local r = sqrt(z.re * z.re + z.im * z.im)
        return F(r)
    end)
    def(ComplexType, "__bool__", function(z) return z.re ~= 0 or z.im ~= 0 end)
    def(ComplexType, "__eq__", function(a, b)
        local ar, ai = parts(a)
        local br, bi = parts(b)
        if br == nil then return py.NotImplemented end
        return ar == br and ai == bi
    end)
    def(ComplexType, "__ne__", function(a, b)
        local br, bi = parts(b)
        if br == nil then return py.NotImplemented end
        return not (a.re == br and a.im == bi)
    end)
    def(ComplexType, "__hash__", function(z)
        local hr, hi = py.hash(F(z.re)), py.hash(F(z.im))
        return py.add(hr, py.mul(1000003, hi))
    end)
    def(ComplexType, "conjugate", function(z) return complex(z.re, -z.im) end)
    def(ComplexType, "real", py.getset("real", function(z) return F(z.re) end))
    def(ComplexType, "imag", py.getset("imag", function(z) return F(z.im) end))
    def(ComplexType, "__format__", function(z, spec)
        if spec == "" then return complex_repr(z) end
        local s = py.parse_spec(spec)
        local re = py.format_float(z.re, { type = s.type, prec = s.prec, sign = s.sign }, false)
        local im = py.format_float(z.im, { type = s.type, prec = s.prec, sign = "+" }, false)
        return py.format_str(re .. im .. "j", { width = s.width, align = s.align or ">", fill = s.fill })
    end)
    def(ComplexType, "__new__", function(cls, re, im)
        local r, i = 0, 0
        if type(re) == "string" then
            local s = re:gsub("%s", ""):gsub("^%((.*)%)$", "%1")
            local a, b = s:match("^([-+]?[%d.]+[eE]?[-+]?%d*)([-+][%d.]*[eE]?[-+]?%d*)[jJ]$")
            if a then
                r = tonumber(a)
                i = b == "+" and 1 or b == "-" and -1 or tonumber(b)
            else
                local only = s:match("^([-+]?[%d.]*[eE]?[-+]?%d*)[jJ]$")
                if only then
                    i = only == "" and 1 or only == "+" and 1 or only == "-" and -1 or tonumber(only)
                else
                    r = tonumber(s)
                end
            end
            if r == nil or i == nil then throw(Exc.ValueError, "complex() arg is a malformed string") end
        else
            if re ~= nil then
                local a, b = parts(re)
                if a == nil then throw(Exc.TypeError, "complex() first argument must be a string or a number, not '%s'", type_name(re)) end
                r, i = a, b
            end
            if im ~= nil then
                local a, b = parts(im)
                if a == nil then throw(Exc.TypeError, "complex() second argument must be a number, not '%s'", type_name(im)) end
                r, i = r - b, i + a
            end
        end
        local z = complex(r, i)
        if cls ~= ComplexType then return setmetatable(z, cls) end
        return z
    end, { args = { "cls", "real", "imag" }, ndefaults = 2, static = true })
    py.refresh(ComplexType)
    py.builtins.complex = ComplexType
    if py.BUILTINS then rawset(py.BUILTINS, "complex", ComplexType) end

    py.complex_pow = function(x, y)
        return complex(cpow(x, 0, y, 0))
    end

    local old_binop = py.binop
    py.binop = function(op, a, b)
        local ca, cb = getmetatable(a), getmetatable(b)
        if ca == ComplexType or cb == ComplexType then
            local r
            if ca == ComplexType then r = cbinop(op, a, b) else r = cbinop(op, a, b) end
            if r ~= py.NotImplemented then return r end
        end
        return old_binop(op, a, b)
    end

    local FunctionType, BuiltinType = py.function_type, py.builtin_type
    local function fattr(f, k)
        local fa = py.func_attrs[f]
        if fa then
            local v = fa[k]
            if v ~= nil then return v end
        end
        return nil
    end
    local function meta_of(f) return py.fmeta(f) or {} end

    for _, T in ipairs({ FunctionType, BuiltinType }) do
        def(T, "__name__", py.getset("__name__", function(f)
            return fattr(f, "__name__") or meta_of(f).name or "function"
        end, function(f, v)
            local fa = py.func_attrs[f]
            if not fa then fa = {} py.func_attrs[f] = fa end
            fa.__name__ = v
        end))
        def(T, "__qualname__", py.getset("__qualname__", function(f)
            local m = meta_of(f)
            return fattr(f, "__qualname__") or m.qualname or m.name or "function"
        end, function(f, v)
            local fa = py.func_attrs[f]
            if not fa then fa = {} py.func_attrs[f] = fa end
            fa.__qualname__ = v
            local m = py.fmeta(f)
            if m and not m.builtin and type(v) == "string" then m.argname = v end
        end))
        def(T, "__doc__", py.getset("__doc__", function(f)
            local v = fattr(f, "__doc__")
            if v ~= nil then return v end
            return meta_of(f).doc or None
        end, function(f, v)
            local fa = py.func_attrs[f]
            if not fa then fa = {} py.func_attrs[f] = fa end
            fa.__doc__ = v
        end))
        def(T, "__module__", py.getset("__module__", function(f)
            local v = fattr(f, "__module__")
            if v ~= nil then return v end
            if T == BuiltinType then return "builtins" end
            return meta_of(f).module or "__main__"
        end, function(f, v)
            local fa = py.func_attrs[f]
            if not fa then fa = {} py.func_attrs[f] = fa end
            fa.__module__ = v
        end))
        def(T, "__dict__", py.getset("__dict__", function(f)
            local d = py.dict_new()
            local fa = py.func_attrs[f]
            if fa then
                for k, v in pairs(fa) do
                    if k ~= "__name__" and k ~= "__qualname__" and k ~= "__doc__" and k ~= "__module__" then py.dict_set(d, k, v) end
                end
            end
            return d
        end))
        def(T, "__defaults__", py.getset("__defaults__", function(f)
            local v = fattr(f, "__defaults__")
            if v ~= nil then return v end
            return None
        end))
        def(T, "__kwdefaults__", py.getset("__kwdefaults__", function(f)
            local v = fattr(f, "__kwdefaults__")
            if v ~= nil then return v end
            return None
        end))
        def(T, "__annotations__", py.getset("__annotations__", function(f)
            local v = fattr(f, "__annotations__")
            if v == nil then
                v = py.dict_new()
                local fa = py.func_attrs[f]
                if not fa then fa = {} py.func_attrs[f] = fa end
                fa.__annotations__ = v
            end
            return v
        end))
        def(T, "__code__", py.getset("__code__", function(f)
            local m = meta_of(f)
            local varnames = {}
            for i, a in ipairs(m.args or {}) do varnames[i] = a end
            return py.simple_namespace({
                co_name = m.name or "function", co_argcount = #(m.args or {}), co_varnames = tuple_of(varnames),
                co_filename = "<python>", co_firstlineno = m.line or 0,
                co_kwonlyargcount = m.kwonly and #m.kwonly or 0, co_posonlyargcount = m.posonly or 0,
            })
        end))
        def(T, "__call__", function(f, ...) return f(...) end)
        def(T, "__get__", function(f, o)
            if o == nil or o == None then return f end
            return py.bound_method(f, o)
        end, { args = { "self", "instance", "owner" }, ndefaults = 1 })
        def(T, "__eq__", function(a, b) return a == b end)
        def(T, "__hash__", function(f) return py.id(f) / 16 end)
    end
    def(FunctionType, "__repr__", function(f)
        local m = meta_of(f)
        local q = fattr(f, "__qualname__") or m.qualname or m.name or "function"
        return sformat("<function %s at 0x%x>", q, py.id(f))
    end)
    def(BuiltinType, "__repr__", function(f)
        local m = meta_of(f)
        local name = fattr(f, "__name__") or m.name or "function"
        return sformat("<built-in function %s>", name)
    end)
    py.refresh(FunctionType)
    py.refresh(BuiltinType)

end
