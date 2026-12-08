-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Integer, Float, Math and Random for the Ruby runtime.

Integers are Lua numbers with no fraction; Floats are tables holding a number.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, tonumber, tostring, select = type, getmetatable, setmetatable, tonumber, tostring, select
    local floor, ceil, huge, abs, sqrt, fmod = math.floor, math.ceil, math.huge, math.abs, math.sqrt, math.fmod
    local sfmt, ssub, smatch, sgsub, srep, slower, schar, sbyte = string.format, string.sub, string.match, string.gsub, string.rep, string.lower, string.char, string.byte
    local tconcat = table.concat

    local defm, defs, argn, send1, truthy = R.defm, R.defsm, R.argn, R.send1, R.truthy
    local Integer, Float, Numeric = R.Integer, R.Float, R.Numeric
    local FloatMT = R.FloatMT
    local module_name, real_class = R.module_name, R.real_class
    local bit32 = bit32

    local function float(v) return setmetatable({ v }, FloatMT) end
    R.float = float

    local function is_float(x) return type(x) == "table" and getmetatable(x) == FloatMT end
    R.is_float = is_float

    local function is_num(x) return type(x) == "number" or (type(x) == "table" and getmetatable(x) == FloatMT) end
    R.is_numeric = is_num

    local function zerodiv() R.raise(R.ZeroDivisionError, "divided by 0") end

    local function int_to_s(n)
        if n >= -9.2e18 and n <= 9.2e18 then return sfmt("%d", n) end
        if n ~= n then return "NaN" end
        if n == huge then return "Infinity" end
        if n == -huge then return "-Infinity" end
        return sfmt("%.0f", n)
    end
    R.int_to_s = int_to_s

    local function float_to_s(v)
        if v ~= v then return "NaN" end
        if v == huge then return "Infinity" end
        if v == -huge then return "-Infinity" end
        if v == 0 then
            if 1 / v < 0 then return "-0.0" end
            return "0.0"
        end
        local s
        for p = 0, 16 do
            s = sfmt("%." .. p .. "e", v)
            if tonumber(s) == v then break end
        end
        local sign, int, frac, exp = smatch(s, "^(-?)(%d)%.?(%d*)e([-+]%d+)$")
        if not sign then return tostring(v) end
        local digits = sgsub(int .. frac, "0+$", "")
        if digits == "" then digits = "0" end
        local e = tonumber(exp)
        local decpt = e + 1
        if decpt > 16 or decpt <= -4 then
            local mant = ssub(digits, 1, 1) .. "." .. (#digits > 1 and ssub(digits, 2) or "0")
            local ae = e < 0 and -e or e
            return sign .. mant .. "e" .. (e < 0 and "-" or "+") .. (ae < 10 and "0" .. ae or tostring(ae))
        elseif decpt <= 0 then
            return sign .. "0." .. srep("0", -decpt) .. digits
        elseif decpt >= #digits then
            return sign .. digits .. srep("0", decpt - #digits) .. ".0"
        end
        return sign .. ssub(digits, 1, decpt) .. "." .. ssub(digits, decpt + 1)
    end
    R.float_to_s = float_to_s

    local function num_desc(x)
        if x == nil then return "nil" end
        if x == true then return "true" end
        if x == false then return "false" end
        return module_name(real_class(x))
    end

    local function coerce_fail(x, target)
        R.raise(R.TypeError, num_desc(x) .. " can't be coerced into " .. target)
    end

    local function coerce_bin(a, b, op, target)
        if type(b) == "table" and getmetatable(b) and getmetatable(b).class and R.responds(b, "coerce", true) then
            local pair = R.send_private(b, "coerce", nil, a)
            if not R.is_array(pair) or pair.n ~= 2 then R.raise(R.TypeError, "coerce must return [x, y]") end
            return send1(pair[1], op, pair[2])
        end
        coerce_fail(b, target)
    end
    R.coerce_bin = coerce_bin

    local function cmp_fail(a, b)
        local what
        local tb = type(b)
        if b == nil or tb == "boolean" or tb == "number" or tb == "string" or R.is_float(b) then
            what = R.inspect(b)
        else
            what = module_name(real_class(b))
        end
        R.raise(R.ArgumentError, "comparison of " .. module_name(real_class(a)) .. " with " .. what .. " failed")
    end
    R.cmp_fail = cmp_fail

    function R.cmp_int(c)
        if type(c) == "number" then
            if c > 0 then return 1 elseif c < 0 then return -1 end
            return 0
        end
        if is_float(c) then
            if c[1] > 0 then return 1 elseif c[1] < 0 then return -1 end
            return 0
        end
        if c == nil then return nil end
        local gt = truthy(send1(c, ">", 0))
        if gt then return 1 end
        if truthy(send1(c, "<", 0)) then return -1 end
        return 0
    end

    function R.div(a, b)
        if type(a) == "number" then
            if type(b) == "number" then
                if b == 0 then zerodiv() end
                return floor(a / b)
            end
            if is_float(b) then return float(a / b[1]) end
            return coerce_bin(a, b, "/", "Integer")
        end
        return send1(a, "/", b)
    end

    function R.mod(a, b)
        if type(a) == "number" then
            if type(b) == "number" then
                if b == 0 then zerodiv() end
                return a % b
            end
            if is_float(b) then
                local y = b[1]
                return float(a - y * floor(a / y))
            end
            return coerce_bin(a, b, "%", "Integer")
        end
        return send1(a, "%", b)
    end

    local function int_pow(a, b)
        if b >= 0 then
            if b == 0 then return 1 end
            local r = a ^ b
            if r == huge or r == -huge then return r end
            return r
        end
        if a == 0 then zerodiv() end
        return float(a ^ b)
    end

    function R.pow(a, b)
        if type(a) == "number" then
            if type(b) == "number" then return int_pow(a, b) end
            if is_float(b) then
                if a < 0 and b[1] ~= floor(b[1]) then return float(0 / 0) end
                return float(a ^ b[1])
            end
            return coerce_bin(a, b, "**", "Integer")
        end
        return send1(a, "**", b)
    end

    function R.to_lua_number(x)
        if type(x) == "number" then return x end
        if is_float(x) then return x[1] end
        if x == nil then R.raise(R.TypeError, "can't convert nil into Float") end
        if R.is_string(x) then R.raise(R.TypeError, "can't convert String into Float") end
        if R.responds(x, "to_f", true) then return R.to_lua_number(R.send_private(x, "to_f", nil)) end
        R.raise(R.TypeError, "can't convert " .. num_desc(x) .. " into Float")
    end
    local tonum = R.to_lua_number

    local function to_int(x)
        if type(x) == "number" then return x end
        if type(x) == "table" and getmetatable(x) == R.BigMT then R.raise(R.RangeError, "bignum too big to convert into 'long'") end
        if is_float(x) then
            local v = x[1]
            if v ~= v or v == huge or v == -huge then R.raise(R.FloatDomainError, float_to_s(v)) end
            return v >= 0 and floor(v) or ceil(v)
        end
        if x == nil then R.raise(R.TypeError, "no implicit conversion from nil to integer") end
        if type(x) == "table" and getmetatable(x) and getmetatable(x).class and R.responds(x, "to_int", true) then
            return to_int(R.send_private(x, "to_int", nil))
        end
        R.raise(R.TypeError, "no implicit conversion of " .. num_desc(x) .. " into Integer")
    end
    R.to_int = to_int

    local function to_float(v)
        if v ~= v or v == huge or v == -huge then return v end
        return v
    end

    local function int_arith(op, f)
        defm(Integer, op, function(self, _, n, o)
            if n ~= 1 then n = argn(n, 1, 1) end
            if type(o) == "number" then return f(self, o) end
            if is_float(o) then return float(f(self, o[1])) end
            return coerce_bin(self, o, op, "Integer")
        end)
    end
    int_arith("+", function(a, b) return a + b end)
    int_arith("-", function(a, b) return a - b end)
    int_arith("*", function(a, b) return a * b end)
    defm(Integer, "/", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return R.div(self, o)
    end)
    defm(Integer, "div", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(o) == "number" then
            if o == 0 then zerodiv() end
            return floor(self / o)
        end
        local v = tonum(o)
        if v == 0 then zerodiv() end
        return floor(self / v)
    end)
    local function int_mod(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return R.mod(self, o)
    end
    defm(Integer, "%", int_mod)
    defm(Integer, "modulo", int_mod)
    defm(Integer, "remainder", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(o) == "number" then
            if o == 0 then zerodiv() end
            return fmod(self, o)
        end
        return float(fmod(self, tonum(o)))
    end)
    defm(Integer, "**", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return R.pow(self, o)
    end)
    defm(Integer, "pow", function(self, _, n, b, m)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        if n == 1 then return R.pow(self, b) end
        b, m = to_int(b), to_int(m)
        if m == 0 then zerodiv() end
        if b < 0 then R.raise(R.RangeError, "Integer#pow() 2nd argument not allowed to be negative when 3rd argument specified") end
        local function mulmod(x, y)
            if abs(x * y) < 9007199254740992 then return (x * y) % m end
            local r = 0
            x = x % m
            while y > 0 do
                if y % 2 == 1 then r = (r + x) % m end
                x = (x * 2) % m
                y = floor(y / 2)
            end
            return r
        end
        local result, base = 1 % m, self % m
        while b > 0 do
            if b % 2 == 1 then result = mulmod(result, base) end
            base = mulmod(base, base)
            b = floor(b / 2)
        end
        return result
    end)
    defm(Integer, "-@", function(self) return -self end)
    defm(Integer, "+@", function(self) return self end)
    defm(Integer, "fdiv", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return float(self / tonum(o))
    end)
    local function float_divmod(x, y)
        if y == 0 then zerodiv() end
        local x_inf, y_inf = x == huge or x == -huge, y == huge or y == -huge
        local mod = (x == 0 or (y_inf and not x_inf)) and x or fmod(x, y)
        local div
        if x_inf and not y_inf then
            div = x
        else
            div = (x - mod) / y
            div = div >= 0 and floor(div + 0.5) or -floor(-div + 0.5)
        end
        if y * mod < 0 then
            mod = mod + y
            div = div - 1
        end
        if div ~= div or div == huge or div == -huge then div = float(div) end
        return R.arr_of({ div, float(mod) }, 2)
    end
    defm(Integer, "divmod", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(o) == "number" then
            if o == 0 then zerodiv() end
            return R.arr_of({ floor(self / o), self % o }, 2)
        end
        return float_divmod(self, tonum(o))
    end)
    defm(Integer, "abs", function(self) return self < 0 and -self or self end)
    defm(Integer, "magnitude", function(self) return self < 0 and -self or self end)

    local function cmp_num(a, b)
        if type(b) == "number" then return a, b end
        if is_float(b) then return a, b[1] end
        return nil
    end

    local function int_compare(op, f)
        defm(Integer, op, function(self, _, n, o)
            if n ~= 1 then n = argn(n, 1, 1) end
            local x, y = cmp_num(self, o)
            if x == nil then
                if type(o) == "table" and getmetatable(o) and getmetatable(o).class and R.responds(o, "coerce", true) then
                    local pair = R.send_private(o, "coerce", nil, self)
                    return send1(pair[1], op, pair[2])
                end
                cmp_fail(self, o)
            end
            return f(x, y)
        end)
    end
    int_compare("<", function(a, b) return a < b end)
    int_compare("<=", function(a, b) return a <= b end)
    int_compare(">", function(a, b) return a > b end)
    int_compare(">=", function(a, b) return a >= b end)
    defm(Integer, "<=>", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        local x, y = cmp_num(self, o)
        if x == nil then return nil end
        if x < y then return -1 elseif x > y then return 1 elseif x == y then return 0 end
        return nil
    end)
    local function int_eq(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(o) == "number" then return self == o end
        if is_float(o) then return self == o[1] end
        if type(o) == "table" and getmetatable(o) and getmetatable(o).class then return truthy(send1(o, "==", self)) end
        return false
    end
    defm(Integer, "==", int_eq)
    defm(Integer, "===", int_eq)
    defm(Integer, "eql?", function(self, _, _, o) return type(o) == "number" and o == self end)
    defm(Integer, "equal?", function(self, _, _, o) return type(o) == "number" and o == self end)
    defm(Integer, "hash", function(self) return self end)

    local function to_unsigned32(x) return x % 4294967296 end
    local function split(x)
        local lo = x % 4294967296
        local hi = (x - lo) / 4294967296
        return hi, lo
    end
    local function join(hi, lo)
        hi = hi % 4294967296
        if hi >= 2147483648 then hi = hi - 4294967296 end
        return hi * 4294967296 + lo
    end
    local function bitop(f)
        return function(self, _, n, o)
            if n ~= 1 then n = argn(n, 1, 1) end
            o = to_int(o)
            local ah, al = split(self)
            local bh, bl = split(o)
            return join(f(to_unsigned32(ah), to_unsigned32(bh)), f(al, bl))
        end
    end
    defm(Integer, "&", bitop(bit32.band))
    defm(Integer, "|", bitop(bit32.bor))
    defm(Integer, "^", bitop(bit32.bxor))
    defm(Integer, "~", function(self) return -self - 1 end)
    defm(Integer, "<<", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        o = to_int(o)
        if o < 0 then return floor(self / 2 ^ -o) end
        return self * 2 ^ o
    end)
    defm(Integer, ">>", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        o = to_int(o)
        if o < 0 then return self * 2 ^ -o end
        return floor(self / 2 ^ o)
    end)
    defm(Integer, "[]", function(self, _, n, i)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        i = to_int(i)
        if i < 0 then return 0 end
        return floor(self / 2 ^ i) % 2
    end)
    defm(Integer, "bit_length", function(self)
        local x = self < 0 and -self - 1 or self
        local bits = 0
        while x > 0 do
            x = floor(x / 2)
            bits = bits + 1
        end
        return bits
    end)
    defm(Integer, "allbits?", function(self, _, _, mask)
        mask = to_int(mask)
        return R.send1(self, "&", mask) == mask
    end)
    defm(Integer, "anybits?", function(self, _, _, mask) return R.send1(self, "&", to_int(mask)) ~= 0 end)
    defm(Integer, "nobits?", function(self, _, _, mask) return R.send1(self, "&", to_int(mask)) == 0 end)

    defm(Integer, "succ", function(self) return self + 1 end)
    defm(Integer, "next", function(self) return self + 1 end)
    defm(Integer, "pred", function(self) return self - 1 end)
    defm(Integer, "even?", function(self) return self % 2 == 0 end)
    defm(Integer, "odd?", function(self) return self % 2 == 1 end)
    defm(Integer, "zero?", function(self) return self == 0 end)
    defm(Integer, "nonzero?", function(self) if self == 0 then return nil end return self end)
    defm(Integer, "positive?", function(self) return self > 0 end)
    defm(Integer, "negative?", function(self) return self < 0 end)
    defm(Integer, "integer?", function() return true end)
    defm(Integer, "finite?", function() return true end)
    defm(Integer, "infinite?", function() return nil end)
    defm(Integer, "nan?", function() return false end)
    defm(Integer, "to_i", function(self) return self end)
    defm(Integer, "to_int", function(self) return self end)
    defm(Integer, "to_f", function(self) return float(self) end)
    defm(Integer, "to_r", function(self) return self end)
    defm(Integer, "to_c", function(self) return self end)
    defm(Integer, "numerator", function(self) return self end)
    defm(Integer, "denominator", function() return 1 end)
    defm(Integer, "size", function() return 8 end)
    defm(Integer, "ord", function(self) return self end)
    defm(Integer, "chr", function(self, _, n, enc)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 1 and enc ~= nil then
            if self < 0 or self > 0x10FFFF then R.raise(R.RangeError, "invalid codepoint 0x" .. sfmt("%X", self) .. " in UTF-8") end
            return R.str(utf8.char(self))
        end
        if self < 0 or self > 255 then R.raise(R.RangeError, int_to_s(self) .. " out of char range") end
        return R.str(schar(self))
    end)
    local DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz"
    local function int_to_base(self, base)
        if base == 10 then return int_to_s(self) end
        if base < 2 or base > 36 then R.raise(R.ArgumentError, "invalid radix " .. base) end
        if self == 0 then return "0" end
        local neg = self < 0
        local x = neg and -self or self
        local out = {}
        while x > 0 do
            local d = x % base
            out[#out + 1] = ssub(DIGITS, d + 1, d + 1)
            x = (x - d) / base
        end
        local s = {}
        for i = #out, 1, -1 do s[#s + 1] = out[i] end
        return (neg and "-" or "") .. tconcat(s)
    end
    R.int_to_base = int_to_base
    defm(Integer, "to_s", function(self, _, n, base)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 1 then return R.str(int_to_base(self, to_int(base))) end
        return R.str(int_to_s(self))
    end)
    defm(Integer, "inspect", function(self) return R.str(int_to_s(self)) end)
    defm(Integer, "digits", function(self, _, n, base)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        base = n == 1 and to_int(base) or 10
        if self < 0 then R.raise(R.Math_DomainError or R.ArgumentError, "out of domain") end
        local out = {}
        local x = self
        if x == 0 then out[1] = 0 end
        while x > 0 do
            local d = x % base
            out[#out + 1] = d
            x = (x - d) / base
        end
        return R.arr_of(out, #out)
    end)
    local function gcd(a, b)
        a, b = abs(a), abs(b)
        while b ~= 0 do a, b = b, a % b end
        return a
    end
    R.gcd = gcd
    defm(Integer, "gcd", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return gcd(self, to_int(o))
    end)
    defm(Integer, "lcm", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        o = to_int(o)
        if self == 0 or o == 0 then return 0 end
        return abs(self * o) / gcd(self, o)
    end)
    defm(Integer, "gcdlcm", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        o = to_int(o)
        local g = gcd(self, o)
        return R.arr_of({ g, (self == 0 or o == 0) and 0 or abs(self * o) / g }, 2)
    end)
    defm(Integer, "ceildiv", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        o = to_int(o)
        if o == 0 then zerodiv() end
        return -floor(-self / o)
    end)

    local function round_int(self, digits, mode)
        if digits >= 0 then return self end
        local m = 10 ^ -digits
        local q = self / m
        local r
        if mode == "even" then
            local f = floor(q)
            local diff = q - f
            if diff > 0.5 or (diff == 0.5 and f % 2 == 1) then f = f + 1 end
            r = f
        elseif mode == "down" then
            if q >= 0 then r = ceil(q - 0.5) else r = floor(q + 0.5) end
        else
            if q >= 0 then r = floor(q + 0.5) else r = ceil(q - 0.5) end
        end
        return r * m
    end

    local function round_mode(kw)
        if kw == nil then return "up" end
        local half = R.hash_get_none(kw, "half")
        if half == R.NONE or half == nil then return "up" end
        local h = R.sym_name(half)
        if h ~= "up" and h ~= "down" and h ~= "even" then R.raise(R.ArgumentError, "invalid rounding mode: " .. h) end
        return h
    end

    defm(Integer, "round", function(self, _, n, ...)
        local count, kw = R.kwsplit(n, ...)
        argn(count, 0, 1)
        local digits = count == 1 and to_int((...)) or 0
        return round_int(self, digits, round_mode(kw))
    end)
    defm(Integer, "floor", function(self, _, n, digits)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 or to_int(digits) >= 0 then return self end
        local m = 10 ^ -to_int(digits)
        return floor(self / m) * m
    end)
    defm(Integer, "ceil", function(self, _, n, digits)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 or to_int(digits) >= 0 then return self end
        local m = 10 ^ -to_int(digits)
        return ceil(self / m) * m
    end)
    defm(Integer, "truncate", function(self, _, n, digits)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 or to_int(digits) >= 0 then return self end
        local m = 10 ^ -to_int(digits)
        local q = self / m
        return (q >= 0 and floor(q) or ceil(q)) * m
    end)
    defm(Integer, "coerce", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(o) == "number" then return R.arr_of({ o, self }, 2) end
        return R.arr_of({ float(tonum(o)), float(self) }, 2)
    end)
    defm(Integer, "times", function(self, b)
        if b == nil then return R.enum_for(self, "times", 0) end
        local i = 0
        while i < self do
            b(nil, nil, 1, i)
            i = i + 1
        end
        return self
    end)
    defm(Integer, "upto", function(self, b, n, limit)
        if n ~= 1 then n = argn(n, 1, 1) end
        if b == nil then return R.enum_for(self, "upto", 1, limit) end
        local lim = tonum(limit)
        local i = self
        while i <= lim do
            b(nil, nil, 1, i)
            i = i + 1
        end
        return self
    end)
    defm(Integer, "downto", function(self, b, n, limit)
        if n ~= 1 then n = argn(n, 1, 1) end
        if b == nil then return R.enum_for(self, "downto", 1, limit) end
        local lim = tonum(limit)
        local i = self
        while i >= lim do
            b(nil, nil, 1, i)
            i = i - 1
        end
        return self
    end)
    defs(Integer, "sqrt", function(_, _, n, x)
        if n ~= 1 then n = argn(n, 1, 1) end
        x = to_int(x)
        if x < 0 then R.raise(R.Math_DomainError, "Numerical argument is out of domain - \"isqrt\"") end
        local r = floor(sqrt(x))
        while r * r > x do r = r - 1 end
        while (r + 1) * (r + 1) <= x do r = r + 1 end
        return r
    end)
    defs(Integer, "===", function(_, _, _, x) return type(x) == "number" end)
    R.defclass("Rational", Numeric)
    R.defclass("Complex", Numeric)
    function R.K.Rational() R.raise(R.NotImplementedError, "Rational numbers are not supported") end
    function R.K.Complex() R.raise(R.NotImplementedError, "Complex numbers are not supported") end
    R.metaclass(Integer)["#m"].new = false
    R.metaclass(Float)["#m"].new = false

    local function num_step(self, b, n, ...)
        local count, kw = R.kwsplit(n, ...)
        local limit, step = ...
        if kw ~= nil then
            local by = R.hash_get_none(kw, "by")
            if by ~= R.NONE then step = by end
            local to = R.hash_get_none(kw, "to")
            if to ~= R.NONE then limit = to end
        end
        if count < 2 and step == nil then step = 1 end
        if b == nil then return R.enum_for(self, "step", count, ...) end
        local floaty = is_float(self) or is_float(limit) or is_float(step)
        local x, s = tonum(self), tonum(step)
        if s == 0 then R.raise(R.ArgumentError, "step can't be 0") end
        local lim = limit == nil and (s > 0 and huge or -huge) or tonum(limit)
        if floaty then
            local steps = floor((lim - x) / s + 1e-9)
            for i = 0, steps do b(nil, nil, 1, float(x + i * s)) end
        else
            local i = x
            if s > 0 then
                while i <= lim do
                    b(nil, nil, 1, i)
                    i = i + s
                end
            else
                while i >= lim do
                    b(nil, nil, 1, i)
                    i = i + s
                end
            end
        end
        return self
    end
    defm(Numeric, "step", num_step)
    defm(Numeric, "integer?", function() return false end)
    defm(Numeric, "real?", function() return true end)
    defm(Numeric, "abs2", function(self) return send1(self, "*", self) end)

    local function float_arith(op, f)
        defm(Float, op, function(self, _, n, o)
            if n ~= 1 then n = argn(n, 1, 1) end
            if type(o) == "number" then return float(f(self[1], o)) end
            if is_float(o) then return float(f(self[1], o[1])) end
            return coerce_bin(self, o, op, "Float")
        end)
    end
    float_arith("+", function(a, b) return a + b end)
    float_arith("-", function(a, b) return a - b end)
    float_arith("*", function(a, b) return a * b end)
    float_arith("/", function(a, b) return a / b end)
    float_arith("**", function(a, b)
        if a < 0 and b ~= floor(b) then return 0 / 0 end
        return a ^ b
    end)
    local function float_mod(a, b)
        if b == 0 then return 0 / 0 end
        return a - b * floor(a / b)
    end
    float_arith("%", float_mod)
    float_arith("modulo", float_mod)
    defm(Float, "quo", Float["#m"]["/"])
    defm(Float, "fdiv", Float["#m"]["/"])
    defm(Float, "div", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        local y = tonum(o)
        if y == 0 then zerodiv() end
        return floor(self[1] / y)
    end)
    defm(Float, "divmod", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return float_divmod(self[1], tonum(o))
    end)
    defm(Float, "remainder", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return float(fmod(self[1], tonum(o)))
    end)
    defm(Float, "-@", function(self) return float(-self[1]) end)
    defm(Float, "+@", function(self) return self end)
    defm(Float, "abs", function(self) return float(abs(self[1])) end)
    defm(Float, "magnitude", function(self) return float(abs(self[1])) end)

    local function float_compare(op, f)
        defm(Float, op, function(self, _, n, o)
            if n ~= 1 then n = argn(n, 1, 1) end
            if type(o) == "number" then return f(self[1], o) end
            if is_float(o) then return f(self[1], o[1]) end
            cmp_fail(self, o)
        end)
    end
    float_compare("<", function(a, b) return a < b end)
    float_compare("<=", function(a, b) return a <= b end)
    float_compare(">", function(a, b) return a > b end)
    float_compare(">=", function(a, b) return a >= b end)
    defm(Float, "<=>", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        local x = self[1]
        local y
        if type(o) == "number" then y = o elseif is_float(o) then y = o[1] else return nil end
        if x < y then return -1 elseif x > y then return 1 elseif x == y then return 0 end
        return nil
    end)
    local function float_eq(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(o) == "number" then return self[1] == o end
        if is_float(o) then return self[1] == o[1] end
        if type(o) == "table" and getmetatable(o) and getmetatable(o).class then return truthy(send1(o, "==", self)) end
        return false
    end
    defm(Float, "==", float_eq)
    defm(Float, "===", float_eq)
    defm(Float, "eql?", function(self, _, _, o) return is_float(o) and o[1] == self[1] end)
    defm(Float, "equal?", function(self, _, _, o) return is_float(o) and o[1] == self[1] end)
    defm(Float, "hash", function(self) return self[1] end)
    defm(Float, "to_s", function(self) return R.str(float_to_s(self[1])) end)
    defm(Float, "inspect", function(self) return R.str(float_to_s(self[1])) end)
    defm(Float, "to_f", function(self) return self end)
    defm(Float, "nan?", function(self) return self[1] ~= self[1] end)
    defm(Float, "infinite?", function(self)
        if self[1] == huge then return 1 end
        if self[1] == -huge then return -1 end
        return nil
    end)
    defm(Float, "finite?", function(self)
        local v = self[1]
        return v == v and v ~= huge and v ~= -huge
    end)
    defm(Float, "integer?", function() return false end)
    defm(Float, "zero?", function(self) return self[1] == 0 end)
    defm(Float, "nonzero?", function(self) if self[1] == 0 then return nil end return self end)
    defm(Float, "positive?", function(self) return self[1] > 0 end)
    defm(Float, "negative?", function(self) return self[1] < 0 end)
    defm(Float, "coerce", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return R.arr_of({ float(tonum(o)), self }, 2)
    end)
    defm(Float, "next_float", function(self)
        local v = self[1]
        if v == 0 then return float(4.9406564584124654e-324) end
        local m, e = v, 0
        while abs(m) >= 2 do
            m = m / 2
            e = e + 1
        end
        while abs(m) < 1 do
            m = m * 2
            e = e - 1
        end
        return float(v + 2 ^ (e - 52))
    end)
    defm(Float, "prev_float", function(self)
        local v = self[1]
        local m, e = v, 0
        while abs(m) >= 2 do
            m = m / 2
            e = e + 1
        end
        while abs(m) < 1 and m ~= 0 do
            m = m * 2
            e = e - 1
        end
        return float(v - 2 ^ (e - 52))
    end)

    local function check_finite(v)
        if v ~= v then R.raise(R.FloatDomainError, "NaN") end
        if v == huge then R.raise(R.FloatDomainError, "Infinity") end
        if v == -huge then R.raise(R.FloatDomainError, "-Infinity") end
    end

    local function round_half_up(x, s)
        local xs = x * s
        local f = xs >= 0 and floor(xs + 0.5) or ceil(xs - 0.5)
        if s == 1 then return f end
        if x > 0 then
            if (f + 0.5) / s <= x then f = f + 1 end
        elseif x < 0 then
            if (f - 0.5) / s >= x then f = f - 1 end
        end
        return f
    end
    local function round_half_down(x, s)
        local xs = x * s
        local f = xs >= 0 and floor(xs + 0.5) or ceil(xs - 0.5)
        if x > 0 then
            if (f - 0.5) / s >= x then f = f - 1 end
        elseif x < 0 then
            if (f + 0.5) / s <= x then f = f + 1 end
        end
        return f
    end
    local function round_half_even(x, s)
        local xs = x * s
        local f = floor(xs)
        local diff = xs - f
        if diff > 0.5 then
            f = f + 1
        elseif diff == 0.5 then
            if f % 2 == 1 then f = f + 1 end
        end
        return f
    end
    local function float_round(v, digits, mode)
        if digits > 0 then
            if v ~= v or v == huge or v == -huge then return float(v) end
            if digits > 15 then return float(v) end
            local s = 10 ^ digits
            local f
            if mode == "even" then
                f = round_half_even(v, s)
            elseif mode == "down" then
                f = round_half_down(v, s)
            else
                f = round_half_up(v, s)
            end
            local r = f / s
            return float(r)
        end
        check_finite(v)
        local s = 10 ^ -digits
        local f
        if mode == "even" then
            f = round_half_even(v / s, 1)
        elseif mode == "down" then
            local q = v / s
            f = q >= 0 and ceil(q - 0.5) or floor(q + 0.5)
        else
            local q = v / s
            f = q >= 0 and floor(q + 0.5) or ceil(q - 0.5)
        end
        return f * s
    end
    R.float_round = float_round

    defm(Float, "round", function(self, _, n, ...)
        local count, kw = R.kwsplit(n, ...)
        argn(count, 0, 1)
        local digits = count == 1 and to_int((...)) or 0
        return float_round(self[1], digits, round_mode(kw))
    end)
    local function float_floor_ceil(f)
        return function(self, _, n, digits)
            if n < 0 or n > 1 then n = argn(n, 0, 1) end
            local v = self[1]
            local d = n == 1 and to_int(digits) or 0
            if d > 0 then
                if v ~= v or v == huge or v == -huge or d > 15 then return self end
                local s = 10 ^ d
                local r = f(v * s) / s
                if f == floor and r > v then r = (f(v * s) - 1) / s end
                if f == ceil and r < v then r = (f(v * s) + 1) / s end
                return float(r)
            end
            check_finite(v)
            local s = 10 ^ -d
            return f(v / s) * s
        end
    end
    defm(Float, "floor", float_floor_ceil(floor))
    defm(Float, "ceil", float_floor_ceil(ceil))
    defm(Float, "truncate", function(self, _, n, digits)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local v = self[1]
        if v >= 0 then return Float["#m"].floor(self, nil, n, digits) end
        return Float["#m"].ceil(self, nil, n, digits)
    end)
    defm(Float, "to_i", function(self)
        local v = self[1]
        check_finite(v)
        return v >= 0 and floor(v) or ceil(v)
    end)
    defm(Float, "to_int", Float["#m"].to_i)
    defm(Float, "to_r", function(self) return self end)
    defm(Float, "rationalize", function(self) return self end)

    local fc = R.Float
    R.set_const(fc, "INFINITY", float(huge))
    R.set_const(fc, "NAN", float(0 / 0))
    R.set_const(fc, "EPSILON", float(2.220446049250313e-16))
    R.set_const(fc, "MAX", float(1.7976931348623157e+308))
    R.set_const(fc, "MIN", float(2.2250738585072014e-308))
    R.set_const(fc, "DIG", 15)
    R.set_const(fc, "MANT_DIG", 53)
    R.set_const(fc, "RADIX", 2)
    R.set_const(Integer, "MAX", 9007199254740991)

    local Math = R.defmodule("Math")
    R.Math = Math
    local DomainError = R.defclass("DomainError", R.ArgumentError, Math)
    R.Math_DomainError = DomainError
    R.set_const(Math, "PI", float(math.pi))
    R.set_const(Math, "E", float(math.exp(1)))

    local function math_fn(name, f, check)
        defs(Math, name, function(_, _, n, ...)
            local count = n < 0 and -n or n
            local a, b = ...
            local x = tonum(a)
            if check and not check(x, b and tonum(b)) then
                R.raise(DomainError, "Numerical argument is out of domain - \"" .. name .. "\"")
            end
            if count >= 2 then return float(f(x, tonum(b))) end
            return float(f(x))
        end)
        Math["#m"][name] = function(_, _, n, ...) return R.metaclass(Math)["#m"][name](Math, nil, n, ...) end
        Math["#vis"][name] = "private"
    end
    math_fn("sqrt", sqrt, function(x) return x >= 0 or x ~= x end)
    math_fn("cbrt", function(x)
        if x < 0 then return -((-x) ^ (1 / 3)) end
        local r = x ^ (1 / 3)
        local rounded = floor(r + 0.5)
        if rounded ^ 3 == x then return rounded end
        return r
    end)
    math_fn("sin", math.sin)
    math_fn("cos", math.cos)
    math_fn("tan", math.tan)
    math_fn("asin", math.asin, function(x) return x >= -1 and x <= 1 end)
    math_fn("acos", math.acos, function(x) return x >= -1 and x <= 1 end)
    math_fn("atan", function(x) return math.atan(x) end)
    math_fn("atan2", function(y, x) return math.atan(y, x) end)
    math_fn("sinh", function(x) return (math.exp(x) - math.exp(-x)) / 2 end)
    math_fn("cosh", function(x) return (math.exp(x) + math.exp(-x)) / 2 end)
    math_fn("tanh", function(x)
        local a, b = math.exp(x), math.exp(-x)
        if a == huge then return 1 end
        if b == huge then return -1 end
        return (a - b) / (a + b)
    end)
    math_fn("exp", math.exp)
    math_fn("log", function(x, base)
        if base then return math.log(x) / math.log(base) end
        return math.log(x)
    end, function(x) return x >= 0 or x ~= x end)
    math_fn("log2", function(x) return math.log(x) / math.log(2) end, function(x) return x >= 0 end)
    math_fn("log10", function(x) return math.log10 and math.log10(x) or math.log(x) / math.log(10) end, function(x) return x >= 0 end)
    math_fn("hypot", function(a, b) return sqrt(a * a + b * b) end)

    local Random = R.defclass("Random", R.Object)
    R.RandomClass = Random

    local function random_value(nextf, limit)
        if limit == nil or limit == false then return float(nextf()) end
        if type(limit) == "number" then
            if limit == 0 then return float(nextf()) end
            local l = abs(limit)
            return floor(nextf() * l)
        end
        if is_float(limit) then
            if limit[1] == 0 then return float(nextf()) end
            return float(nextf() * limit[1])
        end
        if R.is_range(limit) then
            local lo, hi, excl = R.range_bounds(limit)
            if lo == nil or hi == nil then R.raise(R.ArgumentError, "invalid argument - " .. R.inspect(limit)) end
            if type(lo) == "number" and type(hi) == "number" then
                local top = excl and hi - 1 or hi
                if top < lo then return nil end
                return lo + floor(nextf() * (top - lo + 1))
            end
            local a, b = tonum(lo), tonum(hi)
            return float(a + nextf() * (b - a))
        end
        R.raise(R.ArgumentError, "invalid argument - " .. R.inspect(limit))
    end
    R.random_value = random_value

    local function lua_random() return math.random() end
    R.lua_random = lua_random

    local seed_value = 0
    function R.K.rand(_, _, n, limit)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        return random_value(lua_random, limit)
    end
    function R.K.srand(_, _, n, seed)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local old = seed_value
        seed_value = seed ~= nil and to_int(seed) or floor(R.clock() * 1000)
        math.randomseed(seed_value)
        return old
    end

    local function park_miller(state)
        return function()
            state.x = (state.x * 48271) % 2147483647
            return (state.x - 1) / 2147483646
        end
    end
    R.allocator(Random, function(cls)
        local obj = setmetatable({}, R.instance_mt(cls))
        return obj
    end)
    defm(Random, "initialize", function(self, _, n, seed)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local s = seed ~= nil and to_int(seed) or floor(R.clock() * 1000) % 2147483646
        self["#seed"] = s
        local x = s % 2147483646 + 1
        self["#state"] = { x = x }
        return nil
    end, "private")
    defm(Random, "rand", function(self, _, n, limit)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        return random_value(park_miller(self["#state"]), limit)
    end)
    defm(Random, "seed", function(self) return self["#seed"] end)
    defm(Random, "bytes", function(self, _, n, count)
        if n ~= 1 then n = argn(n, 1, 1) end
        local gen = park_miller(self["#state"])
        local out = {}
        for i = 1, to_int(count) do out[i] = schar(floor(gen() * 256)) end
        return R.str(tconcat(out))
    end)
    defs(Random, "rand", function(_, _, n, limit)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        return random_value(lua_random, limit)
    end)
    defs(Random, "new_seed", function() return floor(R.clock() * 1000000) % 9007199254740991 end)
    defs(Random, "srand", function(self, b, n, seed) return R.K.srand(self, b, n, seed) end)

    R.to_float = to_float
    R.round_mode = round_mode
    R.zerodiv = zerodiv
    R.num_desc = num_desc

    function R.parse_integer(s, base)
        local text = sgsub(sgsub(s, "^%s+", ""), "%s+$", "")
        local sign = 1
        local c = ssub(text, 1, 1)
        if c == "-" or c == "+" then
            if c == "-" then sign = -1 end
            text = ssub(text, 2)
        end
        local lower = slower(text)
        local b = base
        if (b == nil or b == 16) and ssub(lower, 1, 2) == "0x" then
            b = 16
            text = ssub(text, 3)
        elseif (b == nil or b == 2) and ssub(lower, 1, 2) == "0b" then
            b = 2
            text = ssub(text, 3)
        elseif (b == nil or b == 8) and ssub(lower, 1, 2) == "0o" then
            b = 8
            text = ssub(text, 3)
        elseif (b == nil or b == 10) and ssub(lower, 1, 2) == "0d" then
            b = 10
            text = ssub(text, 3)
        elseif b == nil and #text > 1 and ssub(text, 1, 1) == "0" then
            b = 8
            text = ssub(text, 2)
        end
        b = b or 10
        if text == "" or ssub(text, 1, 1) == "_" or ssub(text, -1) == "_" or smatch(text, "__") then return nil end
        local value = 0
        for i = 1, #text do
            local ch = sbyte(text, i)
            if ch ~= 95 then
                local d
                if ch >= 48 and ch <= 57 then
                    d = ch - 48
                elseif ch >= 97 and ch <= 122 then
                    d = ch - 87
                elseif ch >= 65 and ch <= 90 then
                    d = ch - 55
                else
                    return nil
                end
                if d >= b then return nil end
                value = value * b + d
            end
        end
        return sign * value
    end

    function R.parse_float(s)
        local text = sgsub(sgsub(s, "^%s+", ""), "%s+$", "")
        if text == "" then return nil end
        if smatch(text, "^[-+]?0[xX]%x+$") then return R.parse_integer(text, nil) end
        if not smatch(text, "^[-+]?%d[%d_]*%.?[%d_]*[eE]?[-+]?%d*$") and not smatch(text, "^[-+]?%d[%d_]*$") then
            if not smatch(text, "^[-+]?%d[%d_]*%.%d[%d_]*$") then return nil end
        end
        if smatch(text, "%.$") or smatch(text, "%.[eE]") or smatch(text, "_%.") or smatch(text, "%._") or smatch(text, "__") or smatch(text, "_$") then return nil end
        local v = tonumber((sgsub(text, "_", "")))
        return v
    end

    function R.K.Integer(_, _, n, ...)
        local count, kw = R.kwsplit(n, ...)
        argn(count, 1, 2)
        local x, base = ...
        local quiet = false
        if kw ~= nil then
            local e = R.hash_get_none(kw, "exception")
            if e == false then quiet = true end
        end
        local function fail(msg, cls)
            if quiet then return nil end
            R.raise(cls or R.ArgumentError, msg)
        end
        if type(x) == "number" then return x end
        if is_float(x) then
            local v = x[1]
            if v ~= v or v == huge or v == -huge then return fail(float_to_s(v), R.FloatDomainError) end
            return v >= 0 and floor(v) or ceil(v)
        end
        if R.is_string(x) then
            local v = R.parse_integer(R.sv(x), count == 2 and to_int(base) or nil)
            if v == nil then return fail("invalid value for Integer(): " .. R.inspect(x)) end
            return v
        end
        if x == nil then return fail("can't convert nil into Integer", R.TypeError) end
        if R.responds(x, "to_int", true) then return to_int(R.send_private(x, "to_int", nil)) end
        if R.responds(x, "to_i", true) then return R.send_private(x, "to_i", nil) end
        return fail("can't convert " .. num_desc(x) .. " into Integer", R.TypeError)
    end

    function R.K.Float(_, _, n, ...)
        local count, kw = R.kwsplit(n, ...)
        argn(count, 1, 1)
        local x = ...
        local quiet = false
        if kw ~= nil and R.hash_get_none(kw, "exception") == false then quiet = true end
        if type(x) == "number" then return float(x) end
        if is_float(x) then return x end
        if R.is_string(x) then
            local v = R.parse_float(R.sv(x))
            if v == nil then
                if quiet then return nil end
                R.raise(R.ArgumentError, "invalid value for Float(): " .. R.inspect(x))
            end
            return float(v)
        end
        if x == nil then
            if quiet then return nil end
            R.raise(R.TypeError, "can't convert nil into Float")
        end
        if R.responds(x, "to_f", true) then return R.send_private(x, "to_f", nil) end
        if quiet then return nil end
        R.raise(R.TypeError, "can't convert " .. num_desc(x) .. " into Float")
    end

    R.select = select
end
