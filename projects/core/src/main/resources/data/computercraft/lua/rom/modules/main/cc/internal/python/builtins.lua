-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's builtin functions and the methods of int, float and bool.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local K = py.K
    local NAME, FLAGS, MROSET, DICT = K.NAME, K.FLAGS, K.MROSET, K.DICT
    local type, getmetatable, setmetatable, rawget, select, error, pcall, tonumber = type, getmetatable, setmetatable, rawget, select, error, pcall, tonumber
    local floor, huge, fmod = math.floor, math.huge, math.fmod
    local sformat, ssub, sbyte, schar, sfind, slower, sgsub = string.format, string.sub, string.byte, string.char, string.find, string.lower, string.gsub
    local tconcat, tunpack = table.concat, table.unpack
    local Exc, throw = py.Exc, py.throw
    local lookup, typeof, type_name = py.lookup, py.typeof, py.type_name
    local None = py.None
    local def, builtin = py.def, py.builtin
    local big = py.big
    local R = py.R
    local IntType, FloatType, BoolType, StrType, ListType, TupleType, DictType = py.int, py.float, py.bool, py.StrType, py.list, py.tuple, py.dict
    local SetType, FrozenSetType, BytesType = py.set, py.frozenset, py.bytes
    local list_of, tuple_of = py.list_of, py.tuple_of
    local numkind, intval, floatval, tonum, F = py.numkind, py.intval, py.floatval, py.tonum, py.F
    local repr, str = py.repr, py.str
    local ITER, getiter, get_next = py.iterate, py.getiter, py.get_next
    local index_of = py.index_of
    local NotImplemented = py.NotImplemented
    local STRMT = getmetatable("")

    local B = {}
    py.builtins = B

    local function take_kw()
        local kw = R.kw
        R.kw = nil
        return kw
    end
    py.take_kw = take_kw

    local function kw_check(kw, fname, allowed)
        if not kw then return end
        for i = 1, #kw[0] do
            local k = kw[0][i]
            if not allowed[k] then throw(Exc.TypeError, "'%s' is an invalid keyword argument for %s()", k, fname) end
        end
    end

    local err_buffer = ""
    local write_fn = write
    local print_error = printError

    function py.write_out(text)
        if text == "" then return end
        if py.stdout_hook then return py.stdout_hook(text) end
        write_fn(text)
    end

    local function backslash_wide(seq)
        local b = sbyte(seq, 1)
        local size = b >= 0xF0 and 4 or b >= 0xE0 and 3 or 2
        if #seq < size then return seq end
        local cp = b - (size == 4 and 0xF0 or size == 3 and 0xE0 or 0xC0)
        for k = 2, size do cp = cp * 64 + sbyte(seq, k) - 0x80 end
        return sformat(cp > 0xFFFF and "\\U%08x" or "\\u%04x", cp) .. ssub(seq, size + 1)
    end

    function py.write_err(text)
        if text == "" then return end
        if sfind(text, "[\196-\244][\128-\191]") then text = sgsub(text, "[\196-\244][\128-\191]+", backslash_wide) end
        if py.stderr_hook then return py.stderr_hook(text) end
        err_buffer = err_buffer .. text
        while true do
            local nl = sfind(err_buffer, "\n", 1, true)
            if not nl then break end
            print_error(ssub(err_buffer, 1, nl - 1))
            err_buffer = ssub(err_buffer, nl + 1)
        end
    end

    function py.flush_err()
        if err_buffer ~= "" then
            print_error(err_buffer)
            err_buffer = ""
        end
    end

    local function print_(...)
        local kw = R.kw
        local sep, ending, file = " ", "\n", nil
        if kw then
            R.kw = nil
            kw_check(kw, "print", { sep = true, ["end"] = true, file = true, flush = true })
            local s = kw.sep
            if s ~= nil and s ~= None then
                if type(s) ~= "string" then throw(Exc.TypeError, "sep must be None or a string, not %s", type_name(s)) end
                sep = s
            end
            local e = kw["end"]
            if e ~= nil and e ~= None then
                if type(e) ~= "string" then throw(Exc.TypeError, "end must be None or a string, not %s", type_name(e)) end
                ending = e
            end
            file = kw.file
            if file == None then file = nil end
        end
        local n = select("#", ...)
        local text
        if n == 1 then
            local v = ...
            if type(v) == "string" then text = v .. ending else text = str(v) .. ending end
        else
            local parts = { ... }
            for i = 1, n do
                local v = parts[i]
                if type(v) ~= "string" then parts[i] = str(v) end
            end
            text = tconcat(parts, sep, 1, n) .. ending
        end
        if file == nil and py.sys then
            file = rawget(py.sys, "stdout")
            if file == None then return None end
        end
        if file == nil or file == py.stdout_obj then
            py.write_out(text)
        elseif file == py.stderr_obj then
            py.write_err(text)
        else
            py.callmethod(file, "write", text)
        end
        return None
    end
    B.print = builtin("print", print_, { args = {}, vararg = "args", kwonly = { "sep", "end", "file", "flush" } })
    P.PRINT = B.print

    local function input(prompt)
        if prompt ~= nil and prompt ~= None then py.write_out(str(prompt)) end
        local line = py.read_line()
        if line == nil then throw(Exc.EOFError, "EOF when reading a line") end
        return line
    end
    B.input = builtin("input", input, { args = { "prompt" }, ndefaults = 1 })
    P.INPUT = B.input
    py.read_line = function()
        if py.stdin_hook then return py.stdin_hook() end
        return read()
    end

    local LIMIT = 9007199254740992
    local mabs_ = math.abs

    local function float_to_int(x)
        if x ~= x then throw(Exc.ValueError, "cannot convert float NaN to integer") end
        if x == huge or x == -huge then throw(Exc.OverflowError, "cannot convert float infinity to integer") end
        local t = x < 0 and -floor(-x) or floor(x)
        if t < LIMIT and t > -LIMIT then
            if t == 0 then return 0 end
            return t
        end
        return big.from_number(t)
    end
    py.float_to_int = float_to_int

    local function parse_int(s, base)
        local orig = s
        s = sgsub(sgsub(s, "^%s+", ""), "%s+$", "")
        local neg = false
        local c = ssub(s, 1, 1)
        if c == "+" or c == "-" then
            neg = c == "-"
            s = ssub(s, 2)
        end
        local lower = slower(s)
        if base == 0 then
            if sfind(lower, "^0x") then base = 16 s = ssub(s, 3)
            elseif sfind(lower, "^0o") then base = 8 s = ssub(s, 3)
            elseif sfind(lower, "^0b") then base = 2 s = ssub(s, 3)
            else
                base = 10
                if sfind(s, "^0+[1-9]") or sfind(s, "^0+_*[1-9]") then return nil, orig end
            end
        elseif base == 16 and sfind(lower, "^0x") then s = ssub(s, 3)
        elseif base == 8 and sfind(lower, "^0o") then s = ssub(s, 3)
        elseif base == 2 and sfind(lower, "^0b") then s = ssub(s, 3) end
        if s == "" or ssub(s, 1, 1) == "_" and not sfind(orig, "0[xXoObB]_") then
            if s == "" then return nil, orig end
        end
        if sfind(s, "__") or ssub(s, -1) == "_" then return nil, orig end
        if ssub(s, 1, 1) == "_" then
            if not sfind(lower, "^_") then return nil, orig end
            s = ssub(s, 2)
        end
        s = sgsub(s, "_", "")
        if s == "" then return nil, orig end
        local v = big.from_digits(neg, s, base)
        if v == nil then return nil, orig end
        return v
    end
    py.parse_int = parse_int

    local function int_from_string(s, base)
        local v = parse_int(s, base)
        if v == nil then
            throw(Exc.ValueError, "invalid literal for int() with base %d: %s", base, repr(s))
        end
        return v
    end

    local function int_new(cls, x, base)
        local result
        if x == nil then
            result = 0
        elseif base ~= nil then
            local b = index_of(base)
            if b ~= 0 and (b < 2 or b > 36) then throw(Exc.ValueError, "int() base must be >= 2 and <= 36, or 0") end
            local s = x
            if type(s) ~= "string" then
                if getmetatable(s) == BytesType then s = s.s
                elseif type(s) == "table" and getmetatable(s) and rawget(getmetatable(s), FLAGS) and getmetatable(s)[FLAGS].base == "str" then s = s[1]
                else throw(Exc.TypeError, "int() can't convert non-string with explicit base") end
            end
            result = int_from_string(s, b)
        else
            local t = type(x)
            if t == "number" then
                if x % 1 == 0 then result = x else result = float_to_int(x) end
            elseif t == "string" then
                result = int_from_string(x, 10)
            elseif t == "boolean" then
                result = x and 1 or 0
            else
                local k = numkind(x)
                if k == "int" then
                    result = intval(x)
                elseif k == "float" then
                    local T = typeof(x)
                    local m = lookup(T, "__int__")
                    if m and m ~= FloatType[DICT].__int__ then result = m(x) else result = float_to_int(floatval(x) or tonum(x)) end
                elseif getmetatable(x) == BytesType then
                    result = int_from_string(x.s, 10)
                else
                    local T = typeof(x)
                    local m = lookup(T, "__int__") or lookup(T, "__index__")
                    if m then
                        result = m(x)
                        if intval(result) == nil then
                            throw(Exc.TypeError, "__int__ returned non-int (type %s)", type_name(result))
                        end
                        result = intval(result)
                    else
                        local tr = lookup(T, "__trunc__")
                        if tr then
                            result = intval(tr(x))
                        elseif T[FLAGS].base == "str" then
                            result = int_from_string(x[1], 10)
                        else
                            throw(Exc.TypeError, "int() argument must be a string, a bytes-like object or a real number, not '%s'", type_name(x))
                        end
                    end
                end
            end
        end
        if cls == IntType or cls == nil then return result end
        return setmetatable({ result }, cls)
    end
    py.int_new = int_new

    local function float_from_string(s)
        local orig = s
        s = sgsub(sgsub(s, "^%s+", ""), "%s+$", "")
        local lower = slower(s)
        local sign = 1
        local body = lower
        if ssub(body, 1, 1) == "+" then body = ssub(body, 2) elseif ssub(body, 1, 1) == "-" then sign = -1 body = ssub(body, 2) end
        if body == "inf" or body == "infinity" then return F(sign * huge) end
        if body == "nan" then return 0 / 0 end
        if not (sfind(body, "^%d[%d_]*%.?[%d_]*e[+-]?%d[%d_]*$") or sfind(body, "^%d[%d_]*%.?[%d_]*$")
            or sfind(body, "^%.%d[%d_]*e[+-]?%d[%d_]*$") or sfind(body, "^%.%d[%d_]*$")) then
            throw(Exc.ValueError, "could not convert string to float: %s", repr(orig))
        end
        if sfind(body, "__") or sfind(body, "_%.") or sfind(body, "%._") or sfind(body, "_e") or sfind(body, "e_") or ssub(body, -1) == "_" then
            throw(Exc.ValueError, "could not convert string to float: %s", repr(orig))
        end
        body = sgsub(body, "_", "")
        local v = tonumber(body)
        if v == nil then throw(Exc.ValueError, "could not convert string to float: %s", repr(orig)) end
        if v == 0 and sign < 0 then return py.NZ end
        return F(sign * v)
    end
    py.float_from_string = float_from_string

    local function float_new(cls, x)
        local result
        if x == nil then
            result = py.zero(false)
        else
            local t = type(x)
            if t == "number" then
                result = F(x)
            elseif t == "string" then
                result = float_from_string(x)
            elseif t == "boolean" then
                result = F(x and 1 or 0)
            else
                local k = numkind(x)
                if k == "float" then
                    if getmetatable(x) == FloatType then result = x else
                        local T = typeof(x)
                        local m = lookup(T, "__float__")
                        if m and m ~= FloatType[DICT].__float__ then result = m(x) else result = F(floatval(x) or tonum(x)) end
                    end
                elseif k == "int" then
                    local v = intval(x)
                    local n = big.to_number(v)
                    if n == huge or n == -huge then throw(Exc.OverflowError, "int too large to convert to float") end
                    result = F(n)
                else
                    local T = typeof(x)
                    local m = lookup(T, "__float__")
                    if m then
                        result = m(x)
                        if numkind(result) ~= "float" then
                            throw(Exc.TypeError, "%s.__float__ returned non-float (type %s)", T[NAME], type_name(result))
                        end
                    else
                        m = lookup(T, "__index__")
                        if m then
                            result = F(big.to_number(intval(m(x))))
                        elseif T[FLAGS].base == "str" then
                            result = float_from_string(x[1])
                        else
                            throw(Exc.TypeError, "float() argument must be a string or a real number, not '%s'", type_name(x))
                        end
                    end
                end
            end
        end
        if cls == FloatType or cls == nil then return result end
        local v = floatval(result) or tonum(result)
        local o = setmetatable({ v }, cls)
        if py.isnegzero(result) then o[2] = true end
        return o
    end
    py.float_new = float_new

    def(IntType, "__new__", function(cls, x, base) return int_new(cls, x, base) end,
        { args = { "cls", "x", "base" }, ndefaults = 2, static = true })
    def(FloatType, "__new__", function(cls, x) return float_new(cls, x) end, { args = { "cls", "x" }, ndefaults = 1, static = true })
    def(BoolType, "__new__", function(_, x)
        if x == nil then return false end
        return py.truth(x)
    end, { args = { "cls", "x" }, ndefaults = 1, static = true })
    def(IntType, "__init__", function() return None end, { args = { "self" }, vararg = "args", kwarg = "kw" })
    def(FloatType, "__init__", function() return None end, { args = { "self" }, vararg = "args", kwarg = "kw" })

    local function I(x)
        local v = intval(x)
        if v == nil then throw(Exc.TypeError, "descriptor requires an 'int' object but received a '%s'", type_name(x)) end
        return v
    end
    local function Fv(x) return floatval(x) or tonum(x) end

    def(IntType, "__repr__", function(x) return py.int_str(I(x)) end)
    def(IntType, "__hash__", function(x) return py.hash(I(x)) end)
    def(IntType, "__index__", function(x) return I(x) end)
    def(IntType, "__int__", function(x) return I(x) end)
    def(IntType, "__float__", function(x) return F(big.to_number(I(x))) end)
    def(IntType, "__bool__", function(x) return I(x) ~= 0 end)
    def(IntType, "__abs__", function(x) return big.abs(I(x)) end)
    def(IntType, "__neg__", function(x) return py.neg(I(x)) end)
    def(IntType, "__pos__", function(x) return I(x) end)
    def(IntType, "__invert__", function(x) return py.inv(I(x)) end)
    def(IntType, "__trunc__", function(x) return I(x) end)
    def(IntType, "__floor__", function(x) return I(x) end)
    def(IntType, "__ceil__", function(x) return I(x) end)
    def(IntType, "__round__", function(x, nd)
        local v = I(x)
        if nd == nil or nd == None then return v end
        local n = index_of(nd)
        if n >= 0 then return v end
        local m = big.pow(10, -n)
        local q, r = big.divmod(v, m)
        local twice = big.mul(r, 2)
        local c = big.cmp(twice, m)
        if c > 0 or (c == 0 and big.divmod(q, 2) ~= q and select(2, big.divmod(q, 2)) == 1) then q = big.add(q, 1) end
        return big.mul(q, m)
    end, { args = { "self", "ndigits" }, ndefaults = 1 })
    def(IntType, "bit_length", function(x) return big.bit_length(I(x)) end)
    def(IntType, "bit_count", function(x)
        local s = big.tostring(big.abs(I(x)), 2)
        local _, c = sgsub(s, "1", "")
        return c
    end)
    def(IntType, "conjugate", function(x) return I(x) end)
    def(IntType, "as_integer_ratio", function(x) return tuple_of({ I(x), 1 }) end)
    def(IntType, "is_integer", function() return true end)
    def(IntType, "real", py.getset("real", function(x) return I(x) end))
    def(IntType, "imag", py.getset("imag", function() return 0 end))
    def(IntType, "numerator", py.getset("numerator", function(x) return I(x) end))
    def(IntType, "denominator", py.getset("denominator", function() return 1 end))
    def(IntType, "to_bytes", function(x, length, byteorder, ...)
        local kw = take_kw()
        local signed = kw and kw.signed and py.truth(kw.signed) or false
        if kw then
            length = length or kw.length
            byteorder = byteorder or kw.byteorder
        end
        local v = I(x)
        local n = index_of(length or 1)
        if big.is_neg(v) then
            if not signed then throw(Exc.OverflowError, "can't convert negative int to unsigned") end
            v = big.add(v, big.lshift(1, n * 8))
        end
        local out = {}
        for i = 1, n do
            local q, r = big.divmod(v, 256)
            out[i] = schar(r)
            v = q
        end
        if v ~= 0 then throw(Exc.OverflowError, "int too big to convert") end
        local order = byteorder or "big"
        if order == "big" then
            local rev = {}
            for i = n, 1, -1 do rev[#rev + 1] = out[i] end
            out = rev
        end
        return py.bytes_of(tconcat(out))
    end, { args = { "self", "length", "byteorder" }, ndefaults = 2, kwonly = { "signed" } })
    def(IntType, "from_bytes", py.make_classmethod(builtin("from_bytes", function(cls, b, byteorder)
        local kw = take_kw()
        local signed = kw and kw.signed and py.truth(kw.signed) or false
        if kw and kw.byteorder then byteorder = kw.byteorder end
        local s
        if getmetatable(b) == BytesType then s = b.s else
            local parts = {}
            for _, v in ITER(b) do parts[#parts + 1] = schar(index_of(v)) end
            s = tconcat(parts)
        end
        if (byteorder or "big") == "little" then s = s:reverse() end
        local v = 0
        for i = 1, #s do v = big.add(big.mul(v, 256), sbyte(s, i)) end
        if signed and #s > 0 and sbyte(s, 1) >= 128 then v = big.sub(v, big.lshift(1, #s * 8)) end
        if cls ~= IntType then return cls(v) end
        return v
    end, { args = { "cls", "bytes", "byteorder" }, ndefaults = 1, kwonly = { "signed" } })))

    for op, names in pairs(py.OPNAMES) do
        local fwd, rev = names[1], names[2]
        def(IntType, fwd, function(a, b)
            if numkind(b) == nil then return NotImplemented end
            if numkind(b) == "float" then return NotImplemented end
            return py.binop(op, I(a), intval(b))
        end)
        def(IntType, rev, function(a, b)
            if numkind(b) == nil or numkind(b) == "float" then return NotImplemented end
            return py.binop(op, intval(b), I(a))
        end)
        if op ~= "&" and op ~= "|" and op ~= "^" and op ~= "<<" and op ~= ">>" and op ~= "@" then
            def(FloatType, fwd, function(a, b)
                if numkind(b) == nil then return NotImplemented end
                return py.float_binop(op, Fv(a), Fv(b), py.isnegzero(a), py.isnegzero(b))
            end)
            def(FloatType, rev, function(a, b)
                if numkind(b) == nil then return NotImplemented end
                return py.float_binop(op, Fv(b), Fv(a), py.isnegzero(b), py.isnegzero(a))
            end)
        end
    end
    for op, names in pairs(py.CMPNAMES) do
        def(IntType, names[1], function(a, b)
            if numkind(b) == nil then return NotImplemented end
            local c = py.num_cmp(I(a), b)
            if c == nil then return false end
            if op == "<" then return c < 0 elseif op == "<=" then return c <= 0 elseif op == ">" then return c > 0 else return c >= 0 end
        end)
        def(FloatType, names[1], function(a, b)
            if numkind(b) == nil then return NotImplemented end
            local c = py.num_cmp(F(Fv(a)), b)
            if c == nil then return false end
            if op == "<" then return c < 0 elseif op == "<=" then return c <= 0 elseif op == ">" then return c > 0 else return c >= 0 end
        end)
    end
    def(IntType, "__eq__", function(a, b)
        if numkind(b) == nil then return NotImplemented end
        return py.num_cmp(I(a), b) == 0
    end)
    def(IntType, "__ne__", function(a, b)
        if numkind(b) == nil then return NotImplemented end
        return py.num_cmp(I(a), b) ~= 0
    end)
    def(IntType, "__divmod__", function(a, b)
        if numkind(b) == nil then return NotImplemented end
        return tuple_of({ py.fdiv(I(a), b), py.mod(I(a), b) })
    end)
    def(IntType, "__pow__", function(a, b, m)
        if m ~= nil and m ~= None then return B.pow(I(a), b, m) end
        if numkind(b) == nil then return NotImplemented end
        return py.binop("**", I(a), intval(b) or b)
    end, { args = { "self", "value", "mod" }, ndefaults = 1 })
    def(FloatType, "__eq__", function(a, b)
        if numkind(b) == nil then return NotImplemented end
        return py.num_cmp(F(Fv(a)), b) == 0
    end)
    def(FloatType, "__ne__", function(a, b)
        if numkind(b) == nil then return NotImplemented end
        return py.num_cmp(F(Fv(a)), b) ~= 0
    end)
    def(FloatType, "__hash__", function(x) return py.float_hash(Fv(x)) end)
    def(FloatType, "__bool__", function(x) return Fv(x) ~= 0 end)
    def(FloatType, "__float__", function(x) return F(Fv(x)) end)
    def(FloatType, "__int__", function(x) return float_to_int(Fv(x)) end)
    def(FloatType, "__trunc__", function(x) return float_to_int(Fv(x)) end)
    def(FloatType, "__floor__", function(x) return float_to_int(floor(Fv(x))) end)
    def(FloatType, "__ceil__", function(x) return float_to_int(-floor(-Fv(x))) end)
    def(FloatType, "__abs__", function(x)
        local v = Fv(x)
        if v < 0 then v = -v end
        if v == 0 then return py.zero(false) end
        return F(v)
    end)
    def(FloatType, "__neg__", function(x) return py.neg(F(Fv(x))) end)
    def(FloatType, "__pos__", function(x) return F(Fv(x)) end)
    def(FloatType, "__divmod__", function(a, b)
        if numkind(b) == nil then return NotImplemented end
        return tuple_of({ py.float_binop("//", Fv(a), Fv(b)), py.float_binop("%", Fv(a), Fv(b)) })
    end)
    def(FloatType, "is_integer", function(x)
        local v = Fv(x)
        return v == v and v ~= huge and v ~= -huge and v % 1 == 0
    end)
    def(FloatType, "conjugate", function(x) return F(Fv(x)) end)
    def(FloatType, "real", py.getset("real", function(x) return F(Fv(x)) end))
    def(FloatType, "imag", py.getset("imag", function() return py.zero(false) end))
    def(FloatType, "as_integer_ratio", function(x)
        local v = Fv(x)
        if v ~= v then throw(Exc.ValueError, "cannot convert NaN to integer ratio") end
        if v == huge or v == -huge then throw(Exc.OverflowError, "cannot convert Infinity to integer ratio") end
        local m, e = math.frexp(v)
        local n = 0
        while m % 1 ~= 0 do
            m = m * 2
            n = n + 1
        end
        local num = float_to_int(m)
        local den = 1
        e = e - n
        if e > 0 then num = big.lshift(num, e) else den = big.lshift(1, -e) end
        return tuple_of({ num, den })
    end)
    def(FloatType, "hex", function(x)
        local v = Fv(x)
        if v ~= v then return "nan" end
        if v == huge then return "inf" end
        if v == -huge then return "-inf" end
        if v == 0 then return py.isnegzero(x) and "-0x0.0p+0" or "0x0.0p+0" end
        local sign = v < 0 and "-" or ""
        if v < 0 then v = -v end
        local m, e = math.frexp(v)
        m = m * 2
        e = e - 1
        local digits = {}
        local frac = m - 1
        for _ = 1, 13 do
            frac = frac * 16
            local d = floor(frac)
            digits[#digits + 1] = sformat("%x", d)
            frac = frac - d
        end
        local s = tconcat(digits)
        return sformat("%s0x1.%sp%s%d", sign, s, e >= 0 and "+" or "-", e < 0 and -e or e)
    end)
    def(FloatType, "fromhex", py.make_classmethod(builtin("fromhex", function(_, s)
        local sign, mant, exp = s:match("^%s*([-+]?)0[xX]([%x.]+)[pP]?([-+]?%d*)%s*$")
        if not mant then throw(Exc.ValueError, "invalid hexadecimal floating-point string") end
        local int_part, frac_part = mant:match("^(%x*)%.?(%x*)$")
        local v = 0
        for i = 1, #int_part do v = v * 16 + tonumber(ssub(int_part, i, i), 16) end
        local scale = 1 / 16
        for i = 1, #frac_part do
            v = v + tonumber(ssub(frac_part, i, i), 16) * scale
            scale = scale / 16
        end
        if exp ~= "" then v = v * 2 ^ tonumber(exp) end
        if sign == "-" then v = -v end
        return F(v)
    end)))
    def(FloatType, "__round__", function(x, nd)
        return B.round(F(Fv(x)), nd)
    end, { args = { "self", "ndigits" }, ndefaults = 1 })
    def(FloatType, "__getnewargs__", function(x) return tuple_of({ F(Fv(x)) }) end)
    def(BoolType, "__repr__", function(x) return x and "True" or "False" end)
    for _, op in ipairs({ "&", "|", "^" }) do
        local names = py.OPNAMES[op]
        local fn = function(a, b)
            if type(a) == "boolean" and type(b) == "boolean" then
                if op == "&" then return a and b elseif op == "|" then return a or b else return a ~= b end
            end
            if numkind(b) == nil or numkind(b) == "float" then return NotImplemented end
            return py.binop(op, intval(a), intval(b))
        end
        def(BoolType, names[1], fn)
        def(BoolType, names[2], function(a, b) return fn(b, a) end)
    end

    B.len = builtin("len", function(x)
        local c = getmetatable(x)
        if c == ListType or c == TupleType then return #x end
        if c == STRMT then return #x end
        if c == DictType then return x[5] end
        if c == SetType or c == FrozenSetType then return x.used end
        local T = typeof(x)
        local m = lookup(T, "__len__")
        if m == nil then throw(Exc.TypeError, "object of type '%s' has no len()", type_name(x)) end
        local n = m(x)
        local v = intval(n)
        if v == nil then throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", type_name(n)) end
        if big.is_neg(v) then throw(Exc.ValueError, "__len__() should return >= 0") end
        if type(v) ~= "number" then throw(Exc.OverflowError, "cannot fit 'int' into an index-sized integer") end
        return v
    end, { args = { "obj" } })
    P.LEN = B.len

    local function issubclass(C, T)
        if not py.isclass(C) then throw(Exc.TypeError, "issubclass() arg 1 must be a class") end
        if getmetatable(T) == TupleType then
            for i = 1, #T do if issubclass(C, T[i]) then return true end end
            return false
        end
        if not py.isclass(T) then
            if py.union_args and py.union_args(T) then
                for _, t in ipairs(py.union_args(T)) do if issubclass(C, t) then return true end end
                return false
            end
            local hook = type(T) == "table" and getmetatable(T) and rawget(getmetatable(T), FLAGS) and lookup(typeof(T), "__subclasscheck__")
            if hook then return py.truth(hook(T, C)) end
            throw(Exc.TypeError, "issubclass() arg 2 must be a class, a tuple of classes, or a union")
        end
        if C == T or C[MROSET][T] then return true end
        local meta = getmetatable(T)
        local hook = lookup(meta, "__subclasscheck__")
        if hook and hook ~= py.type[DICT].__subclasscheck__ then return py.truth(hook(T, C)) end
        return false
    end
    B.issubclass = builtin("issubclass", issubclass)

    local function isinstance_(x, T)
        local c = getmetatable(T)
        if c == TupleType then
            for i = 1, #T do if isinstance_(x, T[i]) then return true end end
            return false
        end
        if not py.isclass(T) then
            if py.union_args and py.union_args(T) then
                for _, t in ipairs(py.union_args(T)) do if isinstance_(x, t) then return true end end
                return false
            end
            local hook = type(T) == "table" and getmetatable(T) and rawget(getmetatable(T), FLAGS) and lookup(typeof(T), "__instancecheck__")
            if hook then return py.truth(hook(T, x)) end
            throw(Exc.TypeError, "isinstance() arg 2 must be a type, a tuple of types, or a union")
        end
        local xc = typeof(x)
        if xc == T or xc[MROSET][T] then return true end
        local meta = getmetatable(T)
        if meta ~= py.type then
            local hook = lookup(meta, "__instancecheck__")
            if hook and hook ~= py.type[DICT].__instancecheck__ then return py.truth(hook(T, x)) end
        end
        return false
    end
    B.isinstance = builtin("isinstance", isinstance_)
    P.ISINSTF = B.isinstance

    B.abs = builtin("abs", function(x)
        if type(x) == "number" then
            if x < 0 then return -x end
            return x
        end
        local k = numkind(x)
        if k == "int" or k == "bool" then
            local T = typeof(x)
            if T == IntType or T == BoolType then return big.abs(intval(x)) end
        end
        if k == "float" and getmetatable(x) == FloatType then
            local v = x[1]
            if v < 0 then v = -v end
            if v == 0 then return py.zero(false) end
            return F(v)
        end
        local m = lookup(typeof(x), "__abs__")
        if m == nil then throw(Exc.TypeError, "bad operand type for abs(): '%s'", type_name(x)) end
        return m(x)
    end)
    P.ABS = B.abs

    local function minmax(name, better, ...)
        local kw = take_kw()
        kw_check(kw, name, { key = true, default = true })
        local key = kw and kw.key
        if key == None then key = nil end
        local default = kw and kw.default
        local n = select("#", ...)
        local items
        if n == 0 then throw(Exc.TypeError, "%s expected at least 1 argument, got 0", name) end
        if n == 1 then
            items = { }
            local count = 0
            for _, v in ITER((...)) do
                count = count + 1
                items[count] = v
            end
            items.n = count
            if count == 0 then
                if default ~= nil then return default end
                throw(Exc.ValueError, "%s() arg is an empty sequence", name)
            end
        else
            if default ~= nil then
                throw(Exc.TypeError, "Cannot specify a default for %s() with multiple positional arguments", name)
            end
            items = { ... }
            items.n = n
        end
        local best = items[1]
        local bestKey = key and key(best) or best
        local breathe = py.breathe
        for i = 2, items.n do
            if i % 2048 == 0 then breathe() end
            local v = items[i]
            local k = key and key(v) or v
            if better(k, bestKey) then
                best, bestKey = v, k
            end
        end
        return best
    end
    local BLT, BGT = P.BLT, P.BGT
    B.min = builtin("min", function(...) return minmax("min", BLT, ...) end, { args = {}, vararg = "args", kwonly = { "key", "default" } })
    B.max = builtin("max", function(...) return minmax("max", BGT, ...) end, { args = {}, vararg = "args", kwonly = { "key", "default" } })
    P.MINF, P.MAXF = B.min, B.max

    B.sum = builtin("sum", function(it, start)
        local kw = take_kw()
        if kw and kw.start ~= nil then start = kw.start end
        local total = start
        if total == nil then total = 0 end
        if type(total) == "string" then throw(Exc.TypeError, "sum() can't sum strings [use ''.join(seq) instead]") end
        if getmetatable(total) == BytesType then throw(Exc.TypeError, "sum() can't sum bytes [use b''.join(seq) instead]") end
        local add = py.add
        local c = getmetatable(it)
        if c == ListType or c == TupleType then
            local breathe = py.breathe
            for i = 1, #it do
                if i % 2048 == 0 then breathe() end
                total = add(total, it[i])
            end
            return total
        end
        for _, v in ITER(it) do total = add(total, v) end
        return total
    end, { args = { "iterable", "start" }, ndefaults = 1 })
    P.SUMF = B.sum

    B.ord = builtin("ord", function(c)
        local s = c
        if type(s) ~= "string" then
            if getmetatable(s) == BytesType then s = s.s
            elseif type(s) == "table" and getmetatable(s) and rawget(getmetatable(s), FLAGS) and getmetatable(s)[FLAGS].base == "str" then s = s[1]
            else throw(Exc.TypeError, "ord() expected string of length 1, but %s found", type_name(c)) end
        end
        local n = #s
        if n == 1 then return sbyte(s) end
        if n >= 2 and n <= 4 then
            local ok, cp = pcall(utf8.codepoint, s, 1)
            if ok and cp and utf8.len(s) == 1 and cp >= 256 then return cp end
        end
        throw(Exc.TypeError, "ord() expected a character, but string of length %d found", n)
    end)
    P.ORD = B.ord

    local function chr(i)
        local n = index_of(i)
        if type(n) ~= "number" or n < 0 or n > 0x10FFFF then throw(Exc.ValueError, "chr() arg not in range(0x110000)") end
        if n < 256 then return schar(n) end
        return utf8.char(n)
    end
    py.chr = chr
    B.chr = builtin("chr", chr)
    P.CHR = B.chr

    local function radix(x, base, prefix)
        local v = intval(x)
        if v == nil then
            local m = lookup(typeof(x), "__index__")
            if m then v = intval(m(x)) end
        end
        if v == nil then throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", type_name(x)) end
        if big.is_neg(v) then return "-" .. prefix .. big.tostring(big.abs(v), base) end
        return prefix .. big.tostring(v, base)
    end
    B.hex = builtin("hex", function(x) return radix(x, 16, "0x") end)
    B.oct = builtin("oct", function(x) return radix(x, 8, "0o") end)
    B.bin = builtin("bin", function(x) return radix(x, 2, "0b") end)

    local function round_half_even(v)
        local f = floor(v)
        local diff = v - f
        if diff > 0.5 then return f + 1 end
        if diff < 0.5 then return f end
        if f % 2 == 0 then return f end
        return f + 1
    end
    B.round = builtin("round", function(x, nd)
        local k = numkind(x)
        if k == nil then
            local m = lookup(typeof(x), "__round__")
            if m == nil then throw(Exc.TypeError, "type %s doesn't define __round__ method", type_name(x)) end
            if nd == nil then return m(x) end
            return m(x, nd)
        end
        if k == "int" or k == "bool" then
            local v = intval(x)
            if nd == nil or nd == None then return v end
            return IntType[DICT].__round__(v, nd)
        end
        local T = typeof(x)
        if T ~= FloatType then
            local m = lookup(T, "__round__")
            if m and m ~= FloatType[DICT].__round__ then
                if nd == nil then return m(x) end
                return m(x, nd)
            end
        end
        local v = floatval(x) or tonum(x)
        if nd == nil or nd == None then
            if v ~= v then throw(Exc.ValueError, "cannot convert float NaN to integer") end
            if v == huge or v == -huge then throw(Exc.OverflowError, "cannot convert float infinity to integer") end
            return float_to_int(round_half_even(v))
        end
        local n = index_of(nd)
        if v ~= v or v == huge or v == -huge or v == 0 then
            if v == 0 then return py.zero(py.isnegzero(x) or (1 / v < 0)) end
            return F(v)
        end
        if type(n) ~= "number" then
            if big.is_neg(n) then return py.zero(v < 0) end
            return F(v)
        end
        if n > 308 then return F(v) end
        if n < -308 then return py.zero(v < 0) end
        local result
        if n >= 0 then
            result = tonumber(py.fmt_f(v, n, false))
        else
            local m = 10 ^ (-n)
            local r = fmod(v, m)
            local q = (v - r) / m
            local half = m / 2
            local ar = mabs_(r)
            if ar > half or (ar == half and q % 2 ~= 0) then
                q = q + (v < 0 and -1 or 1)
            end
            result = q * m
        end
        if result == 0 then return py.zero(v < 0) end
        return F(result)
    end, { args = { "number", "ndigits" }, ndefaults = 1 })
    P.ROUND = B.round

    B.divmod = builtin("divmod", function(a, b)
        local ka, kb = numkind(a), numkind(b)
        if ka and kb then
            return tuple_of({ py.fdiv(a, b), py.mod(a, b) })
        end
        local m = lookup(typeof(a), "__divmod__")
        if m then
            local r = m(a, b)
            if r ~= NotImplemented then return r end
        end
        m = lookup(typeof(b), "__rdivmod__")
        if m then
            local r = m(b, a)
            if r ~= NotImplemented then return r end
        end
        throw(Exc.TypeError, "unsupported operand type(s) for divmod(): '%s' and '%s'", type_name(a), type_name(b))
    end)
    P.DIVMOD = B.divmod

    B.pow = builtin("pow", function(base, exp, mod)
        if mod == nil or mod == None then return py.pow(base, exp) end
        local b, e, m = intval(base), intval(exp), intval(mod)
        if b == nil or e == nil or m == nil then
            throw(Exc.TypeError, "pow() 3rd argument not allowed unless all arguments are integers")
        end
        if m == 0 then throw(Exc.ValueError, "pow() 3rd argument cannot be 0") end
        local negm = big.is_neg(m)
        local am = big.abs(m)
        if big.is_neg(e) then
            local inv = py.mod_inverse(b, am)
            b = inv
            e = big.neg(e)
        end
        if am == 1 then return 0 end
        local r
        if type(b) == "number" and type(e) == "number" and type(am) == "number" and am < 67108864 then
            r = 1
            local x = b % am
            while e > 0 do
                if e % 2 == 1 then r = (r * x) % am end
                e = floor(e / 2)
                x = (x * x) % am
            end
        else
            r = big.powmod(b, e, am)
        end
        if negm and r ~= 0 then r = big.add(r, m) end
        return r
    end, { args = { "base", "exp", "mod" }, ndefaults = 1 })

    function py.mod_inverse(a, m)
        local g, x = m, 0
        local r, y = py.mod(a, m), 1
        while r ~= 0 do
            local q = py.fdiv(g, r)
            g, r = r, py.sub(g, py.mul(q, r))
            x, y = y, py.sub(x, py.mul(q, y))
        end
        if g ~= 1 then throw(Exc.ValueError, "base is not invertible for the given modulus") end
        return py.mod(x, m)
    end

    B.repr = builtin("repr", function(x) return repr(x) end)
    P.REPRF = B.repr
    local function ascii(x)
        if type(x) == "string" then return py.str_repr(x, true) end
        local s = repr(x)
        if not sfind(s, "[\128-\255]") then return s end
        local out, i = {}, 1
        while i <= #s do
            local c = sbyte(s, i)
            if c >= 0x80 then
                local size, cp = py.utf8_at(s, i)
                if size then
                    out[#out + 1] = cp < 0x100 and sformat("\\x%02x", cp) or cp < 0x10000 and sformat("\\u%04x", cp) or sformat("\\U%08x", cp)
                    i = i + size
                else
                    out[#out + 1] = sformat("\\x%02x", c)
                    i = i + 1
                end
            else
                out[#out + 1] = schar(c)
                i = i + 1
            end
        end
        return tconcat(out)
    end
    py.ascii = ascii
    B.ascii = builtin("ascii", ascii)
    P.ASCII = ascii
    B.format = builtin("format", function(v, spec)
        if spec == nil then spec = "" end
        if type(spec) ~= "string" then throw(Exc.TypeError, "format() argument 2 must be str, not %s", type_name(spec)) end
        return py.format(v, spec)
    end, { args = { "value", "format_spec" }, ndefaults = 1 })

    B.id = builtin("id", function(x) return py.id(x) end)
    P.ID = B.id
    B.hash = builtin("hash", function(x) return py.hash(x) end)
    P.HASH = B.hash

    B.iter = builtin("iter", function(x, sentinel)
        if sentinel ~= nil then
            if not py.callable(x) then throw(Exc.TypeError, "iter(v, w): v must be callable") end
            return py.callable_iter(x, sentinel)
        end
        return getiter(x)
    end, { args = { "object", "sentinel" }, ndefaults = 1 })
    P.ITERF = B.iter

    B.next = builtin("next", function(it, default)
        local T = typeof(it)
        if lookup(T, "__next__") == nil then throw(Exc.TypeError, "'%s' object is not an iterator", type_name(it)) end
        if default == nil then
            local m = lookup(T, "__next__")
            return m(it)
        end
        local v = py.next(it)
        if v == nil then return default end
        return v
    end, { args = { "iterator", "default" }, ndefaults = 1 })
    P.NEXT = B.next

    B.any = builtin("any", function(it)
        local truth = py.truth
        for _, v in ITER(it) do if truth(v) then return true end end
        return false
    end)
    B.all = builtin("all", function(it)
        local truth = py.truth
        for _, v in ITER(it) do if not truth(v) then return false end end
        return true
    end)
    P.ANY, P.ALL = B.any, B.all

    local function callable(x)
        local t = type(x)
        if t == "function" then return true end
        if t ~= "table" then return false end
        local c = getmetatable(x)
        if not (c and rawget(c, FLAGS)) then return false end
        if c == py.method or c[FLAGS].meta or c == py.type then return true end
        if c == py.NoneType then return false end
        return lookup(c, "__call__") ~= nil
    end
    py.callable = callable
    B.callable = builtin("callable", callable)
    P.CALLABLE = B.callable

    local function getattr_(o, name, default)
        if type(name) ~= "string" then
            if type(name) == "table" and getmetatable(name) and rawget(getmetatable(name), FLAGS) and getmetatable(name)[FLAGS].base == "str" then
                name = name[1]
            else
                throw(Exc.TypeError, "attribute name must be string, not '%s'", type_name(name))
            end
        end
        if default == nil then return py.getattr(o, name) end
        local v = py.getattr_or_nil(o, name)
        if v == nil then return default end
        return v
    end
    B.getattr = builtin("getattr", getattr_, { args = { "object", "name", "default" }, ndefaults = 1 })
    P.GETATTR = B.getattr
    B.setattr = builtin("setattr", function(o, name, v)
        if type(name) ~= "string" then throw(Exc.TypeError, "attribute name must be string, not '%s'", type_name(name)) end
        py.setattr(o, name, v)
        return None
    end)
    P.SETATTR = B.setattr
    B.hasattr = builtin("hasattr", function(o, name)
        if type(name) ~= "string" then throw(Exc.TypeError, "attribute name must be string, not '%s'", type_name(name)) end
        return py.getattr_or_nil(o, name) ~= nil
    end)
    P.HASATTR = B.hasattr
    B.delattr = builtin("delattr", function(o, name)
        if type(name) ~= "string" then throw(Exc.TypeError, "attribute name must be string, not '%s'", type_name(name)) end
        P.DA(o, name)
        return None
    end)

    B.sorted = builtin("sorted", function(it, ...)
        if select("#", ...) > 0 then throw(Exc.TypeError, "sorted expected 1 argument, got %d", select("#", ...) + 1) end
        local kw = take_kw()
        kw_check(kw, "sort", { key = true, reverse = true })
        local arr = py.to_array(it)
        local l = list_of(arr)
        py.sort_list(l, kw and kw.key, kw and kw.reverse)
        return l
    end, { args = { "iterable" }, kwonly = { "key", "reverse" } })
    P.SORTED = B.sorted

    local ReversedType = py.builtin_class("reversed", nil, "object")
    local EnumerateType = py.builtin_class("enumerate", nil, "object")
    local ZipType = py.builtin_class("zip", nil, "object")
    local MapType = py.builtin_class("map", nil, "object")
    local FilterType = py.builtin_class("filter", nil, "object")
    for _, T in ipairs({ ReversedType, EnumerateType, ZipType, MapType, FilterType }) do
        def(T, "__iter__", function(self) return self end)
        def(T, "__next__", function(self)
            local v = self.f()
            if v == nil then throw(Exc.StopIteration) end
            return v
        end)
        T[FLAGS].iterator = true
    end

    local function iterator_of(T, f)
        local it = setmetatable({ f = f }, T)
        return it
    end
    py.iterator_of = iterator_of

    local old_get_next = py.get_next
    local iterclasses = { [ReversedType] = true, [EnumerateType] = true, [ZipType] = true, [MapType] = true, [FilterType] = true }
    py.get_next = function(it)
        if iterclasses[getmetatable(it)] then return it.f end
        return old_get_next(it)
    end
    local old_next = py.next
    py.next = function(it)
        if iterclasses[getmetatable(it)] then return it.f() end
        return old_next(it)
    end
    py.iterclasses = iterclasses

    def(ReversedType, "__new__", function(_, seq)
        local T = typeof(seq)
        local m = lookup(T, "__reversed__")
        if m then return m(seq) end
        local len = lookup(T, "__len__")
        local gi = lookup(T, "__getitem__")
        if not (len and gi) then throw(Exc.TypeError, "'%s' object is not reversible", type_name(seq)) end
        local i = B.len(seq)
        return iterator_of(ReversedType, function()
            i = i - 1
            if i < 0 then return nil end
            return py.getitem(seq, i)
        end)
    end, { args = { "cls", "sequence" }, static = true })
    B.reversed = ReversedType
    P.REVERSED = ReversedType
    local function list_reversed(seq)
        local i = #seq + 1
        return iterator_of(ReversedType, function()
            i = i - 1
            if i >= 1 and i <= #seq then return seq[i] end
            return nil
        end)
    end
    ListType[DICT].__reversed__ = builtin("__reversed__", list_reversed)
    TupleType[DICT].__reversed__ = builtin("__reversed__", list_reversed)
    StrType[DICT].__reversed__ = builtin("__reversed__", function(s)
        local i = #s + 1
        return iterator_of(ReversedType, function()
            i = i - 1
            if i >= 1 then return ssub(s, i, i) end
            return nil
        end)
    end)

    def(EnumerateType, "__new__", function(_, it, start)
        local kw = take_kw()
        if kw and kw.start ~= nil then start = kw.start end
        local nextf = get_next(getiter(it))
        local i = start == nil and 0 or intval(start)
        if i == nil then throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", type_name(start)) end
        return iterator_of(EnumerateType, function()
            local v = nextf()
            if v == nil then return nil end
            local r = tuple_of({ i, v })
            i = py.add(i, 1)
            return r
        end)
    end, { args = { "cls", "iterable", "start" }, ndefaults = 1, static = true })
    B.enumerate = EnumerateType
    P.ENUMERATE = EnumerateType

    def(ZipType, "__new__", function(_, ...)
        local kw = take_kw()
        local strict = kw and kw.strict and py.truth(kw.strict)
        local n = select("#", ...)
        local nexts = {}
        for i = 1, n do nexts[i] = get_next(getiter((select(i, ...)))) end
        local done = false
        return iterator_of(ZipType, function()
            if done or n == 0 then return nil end
            local out = {}
            for i = 1, n do
                local v = nexts[i]()
                if v == nil then
                    done = true
                    if strict then
                        if i > 1 then
                            throw(Exc.ValueError, "zip() argument %d is shorter than argument%s%s", i, i > 2 and "s 1-" or " ", i - 1)
                        end
                        for j = 2, n do
                            if nexts[j]() ~= nil then
                                throw(Exc.ValueError, "zip() argument %d is longer than argument%s%s", j, j > 2 and "s 1-" or " ", j - 1)
                            end
                        end
                    end
                    return nil
                end
                out[i] = v
            end
            return tuple_of(out)
        end)
    end, { args = { "cls" }, vararg = "iterables", kwonly = { "strict" }, static = true })
    B.zip = ZipType
    P.ZIP = ZipType

    def(MapType, "__new__", function(_, f, ...)
        local n = select("#", ...)
        if n == 0 then throw(Exc.TypeError, "map() must have at least two arguments.") end
        if n == 1 then
            local nextf = get_next(getiter((...)))
            return iterator_of(MapType, function()
                local v = nextf()
                if v == nil then return nil end
                return f(v)
            end)
        end
        local nexts = {}
        for i = 1, n do nexts[i] = get_next(getiter((select(i, ...)))) end
        return iterator_of(MapType, function()
            local args = {}
            for i = 1, n do
                local v = nexts[i]()
                if v == nil then return nil end
                args[i] = v
            end
            return f(tunpack(args, 1, n))
        end)
    end, { args = { "cls", "func" }, vararg = "iterables", static = true })
    B.map = MapType
    P.MAP = MapType

    def(FilterType, "__new__", function(_, f, it)
        local nextf = get_next(getiter(it))
        local truth = py.truth
        return iterator_of(FilterType, function()
            while true do
                local v = nextf()
                if v == nil then return nil end
                if f == None then
                    if truth(v) then return v end
                elseif truth(f(v)) then
                    return v
                end
            end
        end)
    end, { args = { "cls", "function", "iterable" }, static = true })
    B.filter = FilterType
    P.FILTER = FilterType

    function py.dir(o)
        local names = {}
        local seen = {}
        local function add(k)
            if type(k) == "string" and not seen[k] then
                seen[k] = true
                names[#names + 1] = k
            end
        end
        if getmetatable(o) == py.module then
            for k in pairs(o[1]) do add(k) end
        elseif py.isclass(o) then
            local mro = o[K.MRO]
            for i = 1, #mro do for k in pairs(mro[i][DICT]) do add(k) end end
        else
            if type(o) == "table" then
                local f = getmetatable(o) and rawget(getmetatable(o), FLAGS)
                local dict = f and f.managed and rawget(o, 0) or o
                if type(dict) == "table" then for k in pairs(dict) do add(k) end end
            end
            local mro = typeof(o)[K.MRO]
            for i = 1, #mro do for k in pairs(mro[i][DICT]) do add(k) end end
        end
        if getmetatable(o) ~= py.module then
            local T = py.isclass(o) and o or typeof(o)
            local mro = T[K.MRO]
            local has_dict = false
            for i = 1, #mro do
                local C = mro[i]
                local slots = rawget(C[DICT], "__slots__")
                if slots ~= nil then
                    if type(slots) == "string" then add(slots) else for _, s in ITER(slots) do add(s) end end
                elseif not C[FLAGS].builtin and C ~= py.object then
                    has_dict = true
                end
            end
            if has_dict then
                if py.weakref_ok(T) then
                    add("__weakref__")
                end
            else
                for i = #names, 1, -1 do if names[i] == "__dict__" then table.remove(names, i) end end
            end
        end
        table.sort(names)
        return list_of(names)
    end
    B.dir = builtin("dir", function(o)
        if o == nil then
            local names = {}
            local G = py.current_globals and py.current_globals()
            if G then for k in pairs(G) do names[#names + 1] = k end end
            table.sort(names)
            return list_of(names)
        end
        local m = lookup(typeof(o), "__dir__")
        if m and m ~= py.object[DICT].__dir__ then
            local r = py.to_array(m(o))
            table.sort(r)
            return list_of(r)
        end
        return py.dir(o)
    end, { args = { "object" }, ndefaults = 1 })

    B.vars = builtin("vars", function(o)
        if o == nil then return py.locals_dict(3) end
        if getmetatable(o) == py.module then return py.module_dict(o) end
        if py.isclass(o) then return py.type_attrs.__dict__(o) end
        if type(o) ~= "table" then throw(Exc.TypeError, "vars() argument must have __dict__ attribute") end
        local f = rawget(getmetatable(o), FLAGS)
        if not f or f.nodict then throw(Exc.TypeError, "vars() argument must have __dict__ attribute") end
        return py.instance_dict_view(o)
    end, { args = { "object" }, ndefaults = 1 })

    local function exit(code)
        local e = py.new_exc(Exc.SystemExit)
        if code == nil then code = None end
        e.args = code == None and py.empty_tuple or tuple_of({ code })
        e.code = code
        error(e, 0)
    end
    B.exit = builtin("exit", exit, { args = { "code" }, ndefaults = 1 })
    B.quit = builtin("quit", exit, { args = { "code" }, ndefaults = 1 })
    py.sys_exit = exit

    B.open = builtin("open", function(...)
        local io = py.import_module("io")
        return rawget(io[1], "open")(...)
    end, { args = { "file", "mode", "buffering", "encoding", "errors", "newline", "closefd", "opener" }, ndefaults = 7 })

    B.breakpoint = builtin("breakpoint", function() return None end, { args = {}, vararg = "args", kwarg = "kws" })
    local function printer(text)
        local T = py.builtin_class("_Printer", nil, "object")
        T[K.MOD] = "_sitebuiltins"
        def(T, "__repr__", function() return text end)
        def(T, "__call__", function()
            py.write_out(text .. "\n")
            return None
        end)
        py.refresh(T)
        return setmetatable({}, T)
    end
    B.copyright = printer("Copyright (c) 2001-2023 Python Software Foundation.\nAll Rights Reserved.")
    B.credits = printer("Thanks to CWI, CNRI, BeOpen.com, Zope Corporation and a cast of thousands\n"
        .. "    for supporting Python development.  See www.python.org for more information.")
    B.license = printer("Type license() to see the full license text")

    local help = builtin("help", function(_, obj)
        if obj == nil then
            py.write_out("Type help(object) for help about object.\n")
            return None
        end
        if type(obj) == "string" then
            py.write_out("No Python documentation found for " .. py.repr(obj) .. ".\n")
            return None
        end
        local doc = py.getattr_or_nil(obj, "__doc__")
        local name = py.getattr_or_nil(obj, "__name__") or py.type_name(obj)
        local text = "Help on " .. py.str(name) .. ":\n\n"
        if doc ~= nil and doc ~= None then text = text .. py.str(doc) .. "\n" end
        py.write_out(text)
        return None
    end, { args = { "self", "request" }, ndefaults = 1 })
    local HelperType = py.builtin_class("_Helper", nil, "object")
    HelperType[K.MOD] = "_sitebuiltins"
    def(HelperType, "__repr__", function()
        return "Type help() for interactive help, or help(object) for help about object."
    end)
    def(HelperType, "__call__", help)
    py.refresh(HelperType)
    B.help = setmetatable({}, HelperType)

    B.int, B.float, B.bool, B.str = IntType, FloatType, BoolType, StrType
    B.list, B.tuple, B.dict, B.set, B.frozenset = ListType, TupleType, DictType, SetType, FrozenSetType
    B.object, B.type, B.range, B.slice, B.bytes = py.object, py.type, py.range, py.slice, BytesType
    B.property, B.staticmethod, B.classmethod, B.super = py.property, py.staticmethod, py.classmethod, py.super
    B.NotImplemented, B.Ellipsis, B.None, B.True, B.False = py.NotImplemented, py.Ellipsis, None, true, false
    B.BaseException = Exc.BaseException
    for name, T in pairs(Exc) do
        if name ~= "LuaError" and name ~= "_Timeout" then B[name] = T end
    end
    P.INT, P.FLOAT, P.BOOL, P.STRF, P.LISTF, P.TUPLEF, P.DICTF, P.SETF = IntType, FloatType, BoolType, StrType, ListType, TupleType, DictType, SetType
    P.TYPE = py.type
    py.range[py.K.FLAGS].ctor = py.range_builtin
    local str_new = StrType[DICT].__new__
    StrType[FLAGS].ctor = function(...)
        if select("#", ...) == 1 then return str((...)) end
        return str_new(StrType, ...)
    end
    local int_new_fn = IntType[DICT].__new__
    IntType[FLAGS].ctor = function(...)
        if select("#", ...) == 1 then
            local x = ...
            if type(x) == "number" and x % 1 == 0 then return x end
        end
        return int_new_fn(IntType, ...)
    end
    local float_new_fn = FloatType[DICT].__new__
    FloatType[FLAGS].ctor = function(...)
        if select("#", ...) == 1 then
            local x = ...
            if type(x) == "number" and x % 1 ~= 0 then return x end
        end
        return float_new_fn(FloatType, ...)
    end
    P.RANGE = py.range
    B.range = py.range

end
