-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Formatting for the Python runtime: float repr (shortest round trip), the
format specification mini-language, str.format and printf-style `%`.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local type, getmetatable, tonumber = type, getmetatable, tonumber
    local floor, huge = math.floor, math.huge
    local sformat, ssub, sbyte, schar, sfind, srep, supper = string.format, string.sub, string.byte, string.char, string.find, string.rep, string.upper
    local tconcat = table.concat
    local Exc, throw = py.Exc, py.throw
    local lookup, typeof, type_name = py.lookup, py.typeof, py.type_name
    local big = py.big
    local FloatType, IntType, StrType, DictType, TupleType = py.float, py.int, py.StrType, py.dict, py.tuple
    local numkind, intval, floatval, tonum = py.numkind, py.intval, py.floatval, py.tonum
    local def = py.def

    local function shortest(x)
        for p = 0, 16 do
            local s = sformat("%." .. p .. "e", x)
            if tonumber(s) == x then
                local mant, exp = s:match("^([%d.]+)e([-+]%d+)$")
                local digits = mant:gsub("%.", "")
                digits = digits:gsub("0+$", "")
                if digits == "" then digits = "0" end
                return digits, tonumber(exp) + 1
            end
        end
        local s = sformat("%.16e", x)
        local mant, exp = s:match("^([%d.]+)e([-+]%d+)$")
        local digits = mant:gsub("%.", ""):gsub("0+$", "")
        return digits, tonumber(exp) + 1
    end
    py.shortest_digits = shortest

    local function float_repr(x, negzero)
        if x ~= x then return "nan" end
        if x == huge then return "inf" end
        if x == -huge then return "-inf" end
        if x == 0 then return negzero and "-0.0" or "0.0" end
        local sign = ""
        if x < 0 then sign = "-" x = -x end
        local digits, decpt = shortest(x)
        local n = #digits
        if decpt <= -4 or decpt > 16 then
            local mant = ssub(digits, 1, 1)
            if n > 1 then mant = mant .. "." .. ssub(digits, 2) end
            local e = decpt - 1
            return sign .. mant .. (e < 0 and "e-" or "e+") .. sformat("%02d", e < 0 and -e or e)
        end
        if decpt <= 0 then
            return sign .. "0." .. srep("0", -decpt) .. digits
        end
        if decpt >= n then
            return sign .. digits .. srep("0", decpt - n) .. ".0"
        end
        return sign .. ssub(digits, 1, decpt) .. "." .. ssub(digits, decpt + 1)
    end
    py.float_repr = function(x) return float_repr(x, false) end
    py.float_repr_signed = float_repr

    def(FloatType, "__repr__", function(f)
        local v = floatval(f)
        return float_repr(v, py.isnegzero(f))
    end)

    local frexp = math.frexp
    local function odd_exp(x)
        if x < 0 then x = -x end
        local f, e = frexp(x)
        local m = f * 9007199254740992
        e = e - 53
        while m % 2 == 0 do
            m = m / 2
            e = e + 1
        end
        return e, m
    end

    local function exact_digits(x)
        local e, m = odd_exp(x)
        if e >= 0 then return big.tostring(big.mul(big.from_number(m), big.lshift(1, e)), 10), 0 end
        return big.tostring(big.mul(big.from_number(m), big.pow(5, -e)), 10), -e
    end

    local function round_digits(digits, k)
        if k <= 0 then return digits .. srep("0", -k) end
        local n = #digits
        if k > n then
            digits = srep("0", k - n) .. digits
            n = k
        end
        local keep = ssub(digits, 1, n - k)
        local rest = ssub(digits, n - k + 1)
        local first = sbyte(rest, 1) - 48
        local up
        if first > 5 then
            up = true
        elseif first < 5 then
            up = false
        else
            up = sfind(rest, "[1-9]", 2) ~= nil
            if not up then
                local last = keep == "" and 0 or sbyte(keep, -1) - 48
                up = last % 2 == 1
            end
        end
        if keep == "" then keep = "0" end
        if up then
            local i = #keep
            local out = {}
            local carry = 1
            while i >= 1 do
                local d = sbyte(keep, i) - 48 + carry
                if d == 10 then
                    out[i] = "0"
                    carry = 1
                else
                    out[i] = schar(48 + d)
                    carry = 0
                end
                i = i - 1
            end
            keep = tconcat(out)
            if carry == 1 then keep = "1" .. keep end
        end
        return keep
    end

    local function exact_f(x, prec)
        local negative = x < 0
        local digits, scale = exact_digits(x)
        local r = round_digits(digits, scale - prec)
        if prec > 0 then
            if #r <= prec then r = srep("0", prec - #r + 1) .. r end
            r = ssub(r, 1, #r - prec) .. "." .. ssub(r, #r - prec + 1)
        end
        return (negative and "-" or "") .. r
    end

    local function fmt_f(x, prec, alt)
        local s
        if x == 0 or x ~= x or x == huge or x == -huge then
            s = sformat("%." .. (prec > 99 and 99 or prec) .. "f", x)
            if prec > 99 then s = s .. srep("0", prec - 99) end
        elseif prec > 99 then
            s = exact_f(x, prec)
        else
            s = sformat("%." .. prec .. "f", x)
            local e = odd_exp(x)
            if e == -(prec + 1) then
                local more = sformat("%." .. (prec + 1) .. "f", x)
                local truncated = ssub(more, 1, #more - 1)
                if prec == 0 then truncated = ssub(truncated, 1, #truncated - 1) end
                local last = sbyte(truncated, -1) - 48
                if last % 2 == 0 then s = truncated end
            end
        end
        if alt and prec == 0 then s = s .. "." end
        return s
    end
    py.fmt_f = fmt_f

    local function fix_exponent(s, upper, alt, prec)
        local mant, esign, edigits = s:match("^(-?[%d.]+)e([-+])(%d+)$")
        if not mant then return s end
        if alt and prec == 0 then mant = mant .. "." end
        edigits = sformat("%02d", tonumber(edigits))
        local r = mant .. "e" .. esign .. edigits
        if upper then r = supper(r) end
        return r
    end

    local function fmt_e(x, prec, upper, alt)
        if x == 0 or x ~= x or x == huge or x == -huge then
            return fix_exponent(sformat("%." .. (prec > 99 and 99 or prec) .. "e", x) .. "", upper, alt, prec)
        end
        if prec > 99 then
            local negative = x < 0
            local digits, scale = exact_digits(x)
            local exp10 = #digits - 1 - scale
            local r = round_digits(digits, #digits - 1 - prec)
            if #r > prec + 1 then
                r = ssub(r, 1, prec + 1)
                exp10 = exp10 + 1
            end
            local mant = ssub(r, 1, 1) .. (prec > 0 and "." .. ssub(r, 2) or "")
            local s = (negative and "-" or "") .. mant .. (exp10 < 0 and "e-" or "e+") .. sformat("%02d", exp10 < 0 and -exp10 or exp10)
            if upper then s = supper(s) end
            return s
        end
        local s = sformat("%." .. prec .. "e", x)
        local more = sformat("%." .. (prec + 1) .. "e", x)
        local exp10 = tonumber(more:match("e([-+]%d+)$"))
        local q = prec - exp10
        local e, m = odd_exp(x)
        if e + 1 + q == 0 and (q >= 0 or (-q <= 22 and m % (5 ^ -q) == 0)) then
            local mant = more:match("^(-?[%d.]+)e")
            local truncated = ssub(mant, 1, #mant - 1)
            if prec == 0 then truncated = ssub(truncated, 1, #truncated - 1) end
            local last = sbyte(truncated, -1) - 48
            if last % 2 == 0 then s = truncated .. ssub(more, #mant + 1) end
        end
        return fix_exponent(s, upper, alt, prec)
    end

    local function fmt_g(x, prec, upper, alt, add_dot_0)
        if prec == 0 then prec = 1 end
        if x == 0 then
            local r = alt and "0." .. srep("0", prec - 1) or "0"
            return r
        end
        local s = fmt_e(x, prec - 1, false, false)
        local exp = tonumber(s:match("e([-+]%d+)$"))
        local r
        if exp >= -4 and exp < (add_dot_0 and prec - 1 or prec) then
            r = fmt_f(x, prec - 1 - exp, false)
            if not alt and sfind(r, ".", 1, true) then r = r:gsub("0+$", ""):gsub("%.$", "") end
            if alt and not sfind(r, ".", 1, true) then r = r .. "." end
            if add_dot_0 and not sfind(r, ".", 1, true) then r = r .. ".0" end
        else
            r = fmt_e(x, prec - 1, false, alt)
            if not alt then
                local mant, rest = r:match("^(.-)(e.*)$")
                if sfind(mant, ".", 1, true) then mant = mant:gsub("0+$", ""):gsub("%.$", "") end
                r = mant .. rest
            end
        end
        if upper then r = supper(r) end
        return r

    end
    py.fmt_g = fmt_g

    local function parse_spec(spec)
        local s = { fill = nil, align = nil, sign = nil, alt = false, zero = false, width = nil, grouping = nil, prec = nil, type = nil }
        local i = 1
        local n = #spec
        local c1, c2 = ssub(spec, 1, 1), ssub(spec, 2, 2)
        if n >= 2 and (c2 == "<" or c2 == ">" or c2 == "=" or c2 == "^") then
            s.fill, s.align = c1, c2
            i = 3
        elseif c1 == "<" or c1 == ">" or c1 == "=" or c1 == "^" then
            s.align = c1
            i = 2
        end
        local c = ssub(spec, i, i)
        if c == "+" or c == "-" or c == " " then s.sign = c i = i + 1 end
        if ssub(spec, i, i) == "z" then s.z = true i = i + 1 end
        if ssub(spec, i, i) == "#" then s.alt = true i = i + 1 end
        if ssub(spec, i, i) == "0" then s.zero = true i = i + 1 end
        local w = spec:match("^%d+", i)
        if w then s.width = tonumber(w) i = i + #w end
        c = ssub(spec, i, i)
        if c == "," or c == "_" then s.grouping = c i = i + 1 end
        if ssub(spec, i, i) == "." then
            local p = spec:match("^%d+", i + 1)
            if not p then throw(Exc.ValueError, "Format specifier missing precision") end
            s.prec = tonumber(p)
            i = i + 1 + #p
        end
        if i <= n then
            s.type = ssub(spec, i, i)
            i = i + 1
        end
        if i <= n then throw(Exc.ValueError, "Invalid format specifier") end
        return s
    end
    py.parse_spec = parse_spec

    local function group(digits, sep, size)
        local n = #digits
        if n <= size then return digits end
        local parts = {}
        local first = n % size
        if first == 0 then first = size end
        parts[1] = ssub(digits, 1, first)
        local i = first + 1
        while i <= n do
            parts[#parts + 1] = ssub(digits, i, i + size - 1)
            i = i + size
        end
        return tconcat(parts, sep)
    end

    local function pad(s, sign, body, default_align)
        local width = s.width or 0
        local align = s.align or default_align
        local fill = s.fill or " "
        if s.zero and not s.align then
            fill = "0"
            align = "="
        end
        local len = #sign + #body
        if len >= width then return sign .. body end
        local padding = width - len
        if align == "<" then return sign .. body .. srep(fill, padding) end
        if align == ">" then return srep(fill, padding) .. sign .. body end
        if align == "^" then
            local left = floor(padding / 2)
            return srep(fill, left) .. sign .. body .. srep(fill, padding - left)
        end
        return sign .. srep(fill, padding) .. body
    end

    local function zero_group(s, sign, intdigits, rest, sep, size)
        local width = s.width or 0
        local need = width - #sign - #rest
        local grouped = group(intdigits, sep, size)
        if #grouped >= need then return sign .. grouped .. rest end
        local digits = intdigits
        while true do
            digits = "0" .. digits
            grouped = group(digits, sep, size)
            if #grouped >= need then break end
        end
        if #grouped > need and ssub(grouped, 1, 1) == sep then grouped = ssub(grouped, 2) end
        return sign .. grouped .. rest
    end

    local function sign_of(s, negative)
        if negative then return "-" end
        if s.sign == "+" then return "+" end
        if s.sign == " " then return " " end
        return ""
    end

    local function format_int(v, s)
        local t = s.type or "d"
        if s.prec and t ~= "e" and t ~= "E" and t ~= "f" and t ~= "F" and t ~= "g" and t ~= "G" and t ~= "%" then
            throw(Exc.ValueError, "Precision not allowed in integer format specifier")
        end
        if t == "e" or t == "E" or t == "f" or t == "F" or t == "g" or t == "G" or t == "%" then
            return py.format_float(big.to_number(v), s, false)
        end
        if t == "c" then
            if s.sign then throw(Exc.ValueError, "Sign not allowed with integer format specifier 'c'") end
            return pad(s, "", py.chr(v), ">")
        end
        if t == "s" then throw(Exc.ValueError, "Unknown format code 's' for object of type 'int'") end
        local negative = big.is_neg(v)
        local a = big.abs(v)
        local digits, prefix
        if t == "d" or t == "n" then
            digits = big.tostring(a, 10)
            prefix = ""
        elseif t == "x" or t == "X" then
            digits = big.tostring(a, 16)
            if t == "X" then digits = supper(digits) end
            prefix = s.alt and (t == "x" and "0x" or "0X") or ""
        elseif t == "o" then
            digits = big.tostring(a, 8)
            prefix = s.alt and "0o" or ""
        elseif t == "b" then
            digits = big.tostring(a, 2)
            prefix = s.alt and "0b" or ""
        else
            throw(Exc.ValueError, "Unknown format code '%s' for object of type 'int'", t)
        end
        local sign = sign_of(s, negative) .. prefix
        if s.grouping then
            local size = (t == "d" or t == "n") and 3 or 4
            if s.grouping == "," and t ~= "d" and t ~= "n" then
                throw(Exc.ValueError, "Cannot specify ',' with '%s'.", t)
            end
            if s.zero and not s.align then return zero_group(s, sign, digits, "", s.grouping, size) end
            digits = group(digits, s.grouping, size)
        end
        return pad(s, sign, digits, ">")
    end
    py.format_int = format_int

    function py.format_float(x, s, negzero)
        local t = s.type
        local negative = x < 0 or (x == 0 and negzero)
        if s.z and x == 0 then negative = false end
        local a = negative and -x or x
        local body
        local prec = s.prec
        if a ~= a then
            body = "nan"
            negative = x ~= x and false or negative
        elseif a == huge then
            body = "inf"
        elseif t == "e" or t == "E" then
            body = fmt_e(a, prec or 6, t == "E", s.alt)
        elseif t == "f" or t == "F" then
            body = fmt_f(a, prec or 6, s.alt)
        elseif t == "g" or t == "G" then
            body = fmt_g(a, prec or 6, t == "G", s.alt)
        elseif t == "n" then
            body = fmt_g(a, prec or 6, false, s.alt)
        elseif t == "%" then
            body = fmt_f(a * 100, prec or 6, s.alt) .. "%"
        elseif t == nil then
            if prec == nil then
                body = float_repr(a, false)
            else
                body = fmt_g(a, prec, false, s.alt, true)
            end
        else
            throw(Exc.ValueError, "Unknown format code '%s' for object of type 'float'", t)
        end
        if t == "F" or t == "E" or t == "G" then body = supper(body) end
        local sign = sign_of(s, negative)
        if s.grouping then
            local intpart, rest = body:match("^(%d+)(.*)$")
            if intpart then
                if s.zero and not s.align then return zero_group(s, sign, intpart, rest, s.grouping, 3) end
                body = group(intpart, s.grouping, 3) .. rest
            end
        end
        return pad(s, sign, body, ">")
    end

    local function format_str(v, s)
        if s.type and s.type ~= "s" then
            throw(Exc.ValueError, "Unknown format code '%s' for object of type 'str'", s.type)
        end
        if s.sign then throw(Exc.ValueError, "Sign not allowed in string format specifier") end
        if s.align == "=" then throw(Exc.ValueError, "'=' alignment not allowed in string format specifier") end
        if s.alt then throw(Exc.ValueError, "Alternate form (#) not allowed in string format specifier") end
        if s.grouping then throw(Exc.ValueError, "Cannot specify '%s' with 's'.", s.grouping) end
        if s.prec then v = ssub(v, 1, s.prec) end
        local width = s.width or 0
        if #v >= width then return v end
        local fill = s.fill or " "
        if s.zero and not s.align then fill = s.fill or "0" end
        local align = s.align or "<"
        local padding = width - #v
        if align == ">" then return srep(fill, padding) .. v end
        if align == "^" then
            local left = floor(padding / 2)
            return srep(fill, left) .. v .. srep(fill, padding - left)
        end
        return v .. srep(fill, padding)
    end
    py.format_str = format_str

    local function FMT(v, spec)
        local t = type(v)
        if t == "string" then
            if spec == "" then return v end
            return format_str(v, parse_spec(spec))
        end
        if t == "number" then
            if spec == "" then
                if v % 1 == 0 then return sformat("%d", v) end
                return float_repr(v, false)
            end
            if v % 1 == 0 then return format_int(v, parse_spec(spec)) end
            return py.format_float(v, parse_spec(spec), false)
        end
        if t == "boolean" then
            if spec == "" then return v and "True" or "False" end
            return format_int(v and 1 or 0, parse_spec(spec))
        end
        local T = typeof(v)
        local m = lookup(T, "__format__")
        local r = m(v, spec)
        if type(r) ~= "string" then throw(Exc.TypeError, "__format__ must return a str, not %s", type_name(r)) end
        return r
    end
    P.FMT = FMT
    py.format = FMT

    def(IntType, "__format__", function(v, spec)
        if spec == "" then return py.str(v) end
        return format_int(intval(v), parse_spec(spec))
    end)
    def(FloatType, "__format__", function(v, spec)
        if spec == "" then return py.str(v) end
        return py.format_float(floatval(v) or tonum(v), parse_spec(spec), py.isnegzero(v))
    end)
    def(StrType, "__format__", function(v, spec)
        local s = type(v) == "string" and v or v[1]
        if spec == "" then return s end
        return format_str(s, parse_spec(spec))
    end)
    def(py.bool, "__format__", function(v, spec)
        if spec == "" then return v and "True" or "False" end
        return format_int(v and 1 or 0, parse_spec(spec))
    end)

    local function field_value(name, args, kwargs, auto)
        local first, rest = name:match("^([^.[]*)(.*)$")
        local value
        if first == "" then
            if auto.mode == "manual" then
                throw(Exc.ValueError, "cannot switch from manual field specification to automatic field numbering")
            end
            auto.mode = "auto"
            local i = auto.next
            auto.next = i + 1
            if i >= #args then throw(Exc.IndexError, "Replacement index %d out of range for positional args tuple", i) end
            value = args[i + 1]
        elseif first:match("^%d+$") then
            if auto.mode == "auto" then
                throw(Exc.ValueError, "cannot switch from automatic field numbering to manual field specification")
            end
            auto.mode = "manual"
            local i = tonumber(first)
            if i >= #args then throw(Exc.IndexError, "Replacement index %d out of range for positional args tuple", i) end
            value = args[i + 1]
        else
            if kwargs == nil then py.key_error(first) end
            value = py.dict_get(kwargs, first)
            if value == nil then py.key_error(first) end
        end
        while rest ~= "" do
            local attr, after = rest:match("^%.([^.[]+)(.*)$")
            if attr then
                value = py.getattr(value, attr)
                rest = after
            else
                local key, after2 = rest:match("^%[([^%]]*)%](.*)$")
                if not key then throw(Exc.ValueError, "Only '.' or '[' may follow ']' in format field specifier") end
                if key:match("^%d+$") then
                    value = py.getitem(value, tonumber(key))
                else
                    value = py.getitem(value, key)
                end
                rest = after2
            end
        end
        return value
    end

    local function str_format(fmt, args, kwargs, depth)
        depth = depth or 0
        if depth > 2 then throw(Exc.ValueError, "Max string recursion exceeded") end
        local out = {}
        local i, n = 1, #fmt
        local auto = args.auto or { next = 0 }
        args.auto = auto
        while i <= n do
            local c = ssub(fmt, i, i)
            if c == "{" then
                if ssub(fmt, i + 1, i + 1) == "{" then
                    out[#out + 1] = "{"
                    i = i + 2
                else
                    local j = i + 1
                    local level = 1
                    while j <= n do
                        local d = ssub(fmt, j, j)
                        if d == "{" then level = level + 1
                        elseif d == "}" then
                            level = level - 1
                            if level == 0 then break end
                        end
                        j = j + 1
                    end
                    if j > n then throw(Exc.ValueError, "expected '}' before end of string") end
                    local field = ssub(fmt, i + 1, j - 1)
                    local k = 1
                    local bracket = false
                    while k <= #field do
                        local d = ssub(field, k, k)
                        if d == "[" then bracket = true
                        elseif d == "]" then bracket = false
                        elseif not bracket and (d == "!" or d == ":") then break end
                        k = k + 1
                    end
                    local name = ssub(field, 1, k - 1)
                    local conv, spec = nil, ""
                    local rest = ssub(field, k)
                    if ssub(rest, 1, 1) == "!" then
                        conv = ssub(rest, 2, 2)
                        rest = ssub(rest, 3)
                        if rest ~= "" and ssub(rest, 1, 1) ~= ":" then
                            throw(Exc.ValueError, "expected ':' after conversion specifier")
                        end
                        if conv == "" then throw(Exc.ValueError, "end of string while looking for conversion specifier") end
                    end
                    if ssub(rest, 1, 1) == ":" then spec = ssub(rest, 2) end
                    local value = field_value(name, args, kwargs, auto)
                    if conv == "r" then value = py.repr(value)
                    elseif conv == "s" then value = py.str(value)
                    elseif conv == "a" then value = py.ascii(value)
                    elseif conv ~= nil then throw(Exc.ValueError, "Unknown conversion specifier %s", conv) end
                    if sfind(spec, "{", 1, true) then spec = str_format(spec, args, kwargs, depth + 1) end
                    out[#out + 1] = FMT(value, spec)
                    i = j + 1
                end
            elseif c == "}" then
                if ssub(fmt, i + 1, i + 1) == "}" then
                    out[#out + 1] = "}"
                    i = i + 2
                else
                    throw(Exc.ValueError, "Single '}' encountered in format string")
                end
            else
                local j = i
                while j <= n do
                    local d = ssub(fmt, j, j)
                    if d == "{" or d == "}" then break end
                    j = j + 1
                end
                out[#out + 1] = ssub(fmt, i, j - 1)
                i = j
            end
        end
        return tconcat(out)
    end
    py.str_format = str_format

    local function num_arg(v, code)
        local k = numkind(v)
        if k == nil then
            local T = typeof(v)
            if code == "d" or code == "i" or code == "u" or code == "x" or code == "X" or code == "o" then
                local m = lookup(T, "__index__") or lookup(T, "__int__")
                if m then return m(v), "int" end
                throw(Exc.TypeError, "%%%s format: a real number is required, not %s", code, type_name(v))
            end
            local m = lookup(T, "__float__")
            if m then return m(v), "float" end
            throw(Exc.TypeError, "must be real number, not %s", type_name(v))
        end
        return v, k
    end

    local function percent_format(fmt, values)
        local out = {}
        local args
        local mapping = nil
        local c = getmetatable(values)
        if c == TupleType or (type(values) == "table" and c and rawget(c, py.K.FLAGS) and c[py.K.FLAGS].base == "tuple" and not c[py.K.FLAGS].meta) then
            args = values
        elseif c == DictType or (type(values) == "table" and c and rawget(c, 8) and lookup(c, "__getitem__") and not lookup(c, "__iter__") == false and c ~= StrType and type(values) ~= "string" and lookup(c, "keys")) then
            mapping = values
            args = { values }
        else
            args = { values }
        end
        local argi = 1
        local function next_arg()
            local v = args[argi]
            if v == nil then throw(Exc.TypeError, "not enough arguments for format string") end
            argi = argi + 1
            return v
        end
        local i, n = 1, #fmt
        local usedMapping = false
        while i <= n do
            local pct = sfind(fmt, "%", i, true)
            if not pct then
                out[#out + 1] = ssub(fmt, i)
                break
            end
            out[#out + 1] = ssub(fmt, i, pct - 1)
            local j = pct + 1
            local key = nil
            if ssub(fmt, j, j) == "(" then
                local close = j + 1
                local level = 1
                while close <= n do
                    local d = ssub(fmt, close, close)
                    if d == "(" then level = level + 1 elseif d == ")" then level = level - 1 if level == 0 then break end end
                    close = close + 1
                end
                if close > n then throw(Exc.ValueError, "incomplete format key") end
                key = ssub(fmt, j + 1, close - 1)
                j = close + 1
                if not mapping then throw(Exc.TypeError, "format requires a mapping") end
                usedMapping = true
            end
            local flags = {}
            while true do
                local d = ssub(fmt, j, j)
                if d == "-" or d == "+" or d == " " or d == "#" or d == "0" then
                    flags[d] = true
                    j = j + 1
                else
                    break
                end
            end
            local width = nil
            if ssub(fmt, j, j) == "*" then
                width = intval(next_arg())
                if width < 0 then flags["-"] = true width = -width end
                j = j + 1
            else
                local w = fmt:match("^%d+", j)
                if w then width = tonumber(w) j = j + #w end
            end
            local prec = nil
            if ssub(fmt, j, j) == "." then
                j = j + 1
                if ssub(fmt, j, j) == "*" then
                    prec = intval(next_arg())
                    j = j + 1
                else
                    local p = fmt:match("^%d+", j) or ""
                    prec = tonumber(p) or 0
                    j = j + #p
                end
            end
            while ssub(fmt, j, j) == "h" or ssub(fmt, j, j) == "l" or ssub(fmt, j, j) == "L" do j = j + 1 end
            local code = ssub(fmt, j, j)
            if code == "" then throw(Exc.ValueError, "incomplete format") end
            local piece
            if code == "%" then
                piece = "%"
            else
                local v
                if key then
                    v = py.getitem(mapping, key)
                else
                    v = next_arg()
                end
                local spec = {
                    fill = nil, align = flags["-"] and "<" or nil, sign = flags["+"] and "+" or (flags[" "] and " " or nil),
                    alt = flags["#"] or false, zero = flags["0"] and not flags["-"] or false, width = width, prec = prec,
                }
                if code == "s" or code == "r" or code == "a" then
                    local s = code == "s" and py.str(v) or code == "r" and py.repr(v) or py.ascii(v)
                    if prec then s = ssub(s, 1, prec) end
                    spec.zero = false
                    spec.sign = nil
                    spec.prec = nil
                    spec.align = spec.align or ">"
                    piece = format_str(s, spec)
                elseif code == "d" or code == "i" or code == "u" then
                    local x, k = num_arg(v, code)
                    local iv = k == "float" and py.float_to_int(x) or intval(x)
                    spec.type = "d"
                    spec.prec = nil
                    piece = format_int(iv, spec)
                    if prec and prec > 0 then
                        local negative = big.is_neg(iv)
                        local digits = big.tostring(big.abs(iv), 10)
                        if #digits < prec then digits = srep("0", prec - #digits) .. digits end
                        local sign = negative and "-" or (spec.sign or "")
                        spec.zero = spec.zero and not prec
                        piece = pad(spec, sign, digits, ">")
                    end
                elseif code == "x" or code == "X" or code == "o" then
                    local x, k = num_arg(v, code)
                    if k == "float" then throw(Exc.TypeError, "%%%s format: an integer is required, not float", code) end
                    spec.type = code
                    spec.prec = nil
                    piece = format_int(intval(x), spec)
                elseif code == "e" or code == "E" or code == "f" or code == "F" or code == "g" or code == "G" then
                    local x = num_arg(v, code)
                    spec.type = code
                    piece = py.format_float(tonum(x) or 0, spec, py.isnegzero(x))
                elseif code == "c" then
                    if type(v) == "string" then
                        if #v ~= 1 then throw(Exc.TypeError, "%%c requires int or char") end
                        piece = v
                    else
                        piece = py.chr(intval(v))
                    end
                    spec.zero = false
                    piece = format_str(piece, { width = width, align = flags["-"] and "<" or ">" })
                else
                    throw(Exc.ValueError, "unsupported format character '%s' (0x%x) at index %d", code, sbyte(code), j - 1)
                end
            end
            out[#out + 1] = piece
            i = j + 1
        end
        if not usedMapping and argi <= #args and c == TupleType then
            throw(Exc.TypeError, "not all arguments converted during string formatting")
        end
        if not usedMapping and c ~= TupleType and argi == 1 and not mapping then
            throw(Exc.TypeError, "not all arguments converted during string formatting")
        end
        return tconcat(out)
    end
    py.percent_format = percent_format
    py.str_mod = function(s, v)
        if type(s) ~= "string" then return py.binop("%", s, v) end
        return percent_format(s, v)
    end

end
