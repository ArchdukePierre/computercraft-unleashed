-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Integers beyond 2^53 for the Ruby runtime, exact as Ruby's are.

An Integer is a plain Lua number while its magnitude is below 2^53, and a "big" beyond: a table
`{ neg = sign, n = count, [1..n] = 24 bit limbs, least significant first }` whose metatable is Integer's instance
metatable, so it answers Integer's methods and Lua's operators send to them. Values are always kept in this canonical
form, so a number never equals a big.

Compiled programs add, subtract and multiply with `R.add`, `R.sub` and `R.mul`, which stay on plain numbers until a
result would lose precision.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, tostring, tonumber = type, getmetatable, setmetatable, tostring, tonumber
    local floor, huge, sfmt, ssub, sgsub, smatch, slower, tconcat = math.floor, math.huge, string.format, string.sub, string.gsub, string.match, string.lower, table.concat

    local Integer, Float = R.Integer, R.Float
    local defm, defs, argn, send1 = R.defm, R.defsm, R.argn, R.send1
    local float, is_float = R.float, R.is_float
    local BigMT = R.instance_mt(Integer)
    R.BigMT = BigMT

    local BASE = 16777216
    local P53 = 9007199254740992

    local function is_big(v) return type(v) == "table" and getmetatable(v) == BigMT end
    R.is_big = is_big
    local function is_int(v) return type(v) == "number" or is_big(v) end
    R.is_int = is_int

    local function mag_of_number(x)
        local t, n = { n = 0 }, 0
        x = x < 0 and -x or x
        while x > 0 do
            local l = x % BASE
            n = n + 1
            t[n] = l
            x = (x - l) / BASE
        end
        t.n = n
        return t
    end

    local function mag_trim(t)
        local n = t.n
        while n > 0 and t[n] == 0 do
            t[n] = nil
            n = n - 1
        end
        t.n = n
        return t
    end

    local function mag_cmp(a, b)
        if a.n ~= b.n then return a.n < b.n and -1 or 1 end
        for i = a.n, 1, -1 do
            if a[i] ~= b[i] then return a[i] < b[i] and -1 or 1 end
        end
        return 0
    end

    local function mag_add(a, b)
        local r, carry = { n = 0 }, 0
        local n = a.n > b.n and a.n or b.n
        for i = 1, n do
            local s = (a[i] or 0) + (b[i] or 0) + carry
            if s >= BASE then
                r[i] = s - BASE
                carry = 1
            else
                r[i] = s
                carry = 0
            end
        end
        r.n = n
        if carry > 0 then
            r.n = n + 1
            r[n + 1] = carry
        end
        return r
    end

    local function mag_sub(a, b)
        local r, borrow = { n = a.n }, 0
        for i = 1, a.n do
            local s = a[i] - (b[i] or 0) - borrow
            if s < 0 then
                r[i] = s + BASE
                borrow = 1
            else
                r[i] = s
                borrow = 0
            end
        end
        return mag_trim(r)
    end

    local function mag_mul(a, b)
        if a.n == 0 or b.n == 0 then return { n = 0 } end
        local r = { n = a.n + b.n }
        for i = 1, r.n do r[i] = 0 end
        for i = 1, a.n do
            local carry, ai = 0, a[i]
            for j = 1, b.n do
                local cur = r[i + j - 1] + ai * b[j] + carry
                carry = floor(cur / BASE)
                r[i + j - 1] = cur - carry * BASE
            end
            local k = i + b.n
            while carry > 0 do
                local cur = r[k] + carry
                carry = floor(cur / BASE)
                r[k] = cur - carry * BASE
                k = k + 1
            end
        end
        return mag_trim(r)
    end

    local function mag_divsmall(a, d)
        local q, rem = { n = a.n }, 0
        for i = a.n, 1, -1 do
            local cur = rem * BASE + a[i]
            local qi = floor(cur / d)
            q[i] = qi
            rem = cur - qi * d
        end
        return mag_trim(q), rem
    end

    local function mag_shl1(a, bit)
        local r, carry = { n = a.n }, bit
        for i = 1, a.n do
            local v = a[i] * 2 + carry
            if v >= BASE then
                r[i] = v - BASE
                carry = 1
            else
                r[i] = v
                carry = 0
            end
        end
        if carry > 0 then
            r.n = a.n + 1
            r[r.n] = carry
        end
        return r
    end

    local function mag_copy(a)
        local c = { n = a.n }
        for i = 1, a.n do c[i] = a[i] end
        return c
    end

    local function mag_divmod(a, b)
        if mag_cmp(a, b) < 0 then return { n = 0 }, mag_copy(a) end
        if b.n == 1 and b[1] < 536870912 then
            local q, r = mag_divsmall(a, b[1])
            return q, mag_of_number(r)
        end
        local q = { n = a.n }
        for i = 1, a.n do q[i] = 0 end
        local r = { n = 0 }
        for i = a.n, 1, -1 do
            local limb = a[i]
            for bit = 23, 0, -1 do
                local p = 2 ^ bit
                local set = floor(limb / p) % 2
                r = mag_shl1(r, set)
                if mag_cmp(r, b) >= 0 then
                    r = mag_sub(r, b)
                    q[i] = q[i] + p
                end
            end
        end
        return mag_trim(q), r
    end

    local function make(neg, mag)
        mag = mag_trim(mag)
        local n = mag.n
        if n == 0 then return 0 end
        if n < 3 or (n == 3 and mag[3] < 32) then
            local v = 0
            for i = n, 1, -1 do v = v * BASE + mag[i] end
            return neg and -v or v
        end
        mag.neg = neg
        return setmetatable(mag, BigMT)
    end

    local function parts(v)
        if is_big(v) then return v.neg, v end
        return v < 0, mag_of_number(v)
    end

    local function canon(v)
        if type(v) == "number" and (v >= P53 or v <= -P53) and v == v and v ~= huge and v ~= -huge then
            return make(v < 0, mag_of_number(v))
        end
        return v
    end
    R.canon = canon

    local function iadd(a, b)
        if type(a) == "number" and type(b) == "number" then
            local r = a + b
            if r < P53 and r > -P53 then return r end
        end
        local an, am = parts(a)
        local bn, bm = parts(b)
        if an == bn then return make(an, mag_add(am, bm)) end
        local c = mag_cmp(am, bm)
        if c == 0 then return 0 end
        if c > 0 then return make(an, mag_sub(am, bm)) end
        return make(bn, mag_sub(bm, am))
    end

    local function ineg(a)
        if type(a) == "number" then return a == 0 and 0 or -a end
        return make(not a.neg, mag_copy(a))
    end

    local function isub(a, b)
        if type(a) == "number" and type(b) == "number" then
            local r = a - b
            if r < P53 and r > -P53 then return r end
        end
        return iadd(a, ineg(b))
    end

    local function imul(a, b)
        if type(a) == "number" and type(b) == "number" then
            local r = a * b
            if r < P53 and r > -P53 then return r == 0 and 0 or r end
        end
        local an, am = parts(a)
        local bn, bm = parts(b)
        return make(an ~= bn, mag_mul(am, bm))
    end

    local function icmp(a, b)
        if type(a) == "number" and type(b) == "number" then
            if a < b then return -1 elseif a > b then return 1 end
            return 0
        end
        local an, am = parts(a)
        local bn, bm = parts(b)
        if am.n == 0 and bm.n == 0 then return 0 end
        if an ~= bn then return an and -1 or 1 end
        local c = mag_cmp(am, bm)
        return an and -c or c
    end

    local function zerodiv() R.raise(R.ZeroDivisionError, "divided by 0") end

    local function idivmod(a, b)
        if type(a) == "number" and type(b) == "number" then
            if b == 0 then zerodiv() end
            return floor(a / b), a % b
        end
        local an, am = parts(a)
        local bn, bm = parts(b)
        if bm.n == 0 then zerodiv() end
        local q, r = mag_divmod(am, bm)
        local quot, rem = make(an ~= bn, q), make(an, r)
        if rem ~= 0 and an ~= bn then
            quot = isub(quot, 1)
            rem = iadd(rem, b)
        end
        return quot, rem
    end

    local function irem(a, b)
        local an, am = parts(a)
        local _, bm = parts(b)
        if bm.n == 0 then zerodiv() end
        local _, r = mag_divmod(am, bm)
        return make(an, r)
    end

    local function to_float(v)
        if not is_big(v) then return v end
        local x = 0
        for i = v.n, 1, -1 do x = x * BASE + v[i] end
        return v.neg and -x or x
    end
    R.big_to_float = to_float

    local function big_tostring(v)
        local negv, m = parts(v)
        if m.n == 0 then return "0" end
        local chunks = {}
        local cur = mag_copy(m)
        while cur.n > 0 do
            local r
            cur, r = mag_divsmall(cur, 10000000)
            chunks[#chunks + 1] = r
        end
        local out = { tostring(chunks[#chunks]) }
        for i = #chunks - 1, 1, -1 do out[#out + 1] = sfmt("%07d", chunks[i]) end
        return (negv and "-" or "") .. tconcat(out)
    end

    local DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz"
    local function to_base(v, base)
        if base == 10 then return big_tostring(v) end
        local negv, m = parts(v)
        if m.n == 0 then return "0" end
        local out = {}
        local cur = mag_copy(m)
        while cur.n > 0 do
            local r
            cur, r = mag_divsmall(cur, base)
            out[#out + 1] = ssub(DIGITS, r + 1, r + 1)
        end
        local s = {}
        for i = #out, 1, -1 do s[#s + 1] = out[i] end
        return (negv and "-" or "") .. tconcat(s)
    end

    local function parse_digits(text, base)
        local mag = { n = 0 }
        local b = mag_of_number(base)
        for i = 1, #text do
            local d = tonumber(ssub(text, i, i), 36)
            if d == nil or d >= base then return nil end
            mag = mag_add(mag_mul(mag, b), mag_of_number(d))
        end
        return mag
    end

    function R.bigint(text)
        local negv = ssub(text, 1, 1) == "-"
        if negv then text = ssub(text, 2) end
        return make(negv, parse_digits(text, 10))
    end

    local function ipow(base, exp)
        local acc, b = 1, base
        while exp > 0 do
            if exp % 2 == 1 then acc = imul(acc, b) end
            exp = floor(exp / 2)
            if exp > 0 then b = imul(b, b) end
        end
        return acc
    end

    local function igcd(a, b)
        if type(a) == "number" and type(b) == "number" then return R.gcd(a, b) end
        if icmp(a, 0) < 0 then a = ineg(a) end
        if icmp(b, 0) < 0 then b = ineg(b) end
        while b ~= 0 do
            local _, r = idivmod(a, b)
            a, b = b, r
        end
        return a
    end

    function R.add(a, b)
        if type(a) == "number" and type(b) == "number" then
            local r = a + b
            if r < P53 and r > -P53 then return r end
            return iadd(a, b)
        end
        return send1(a, "+", b)
    end

    function R.sub(a, b)
        if type(a) == "number" and type(b) == "number" then
            local r = a - b
            if r < P53 and r > -P53 then return r end
            return isub(a, b)
        end
        return send1(a, "-", b)
    end

    function R.mul(a, b)
        if type(a) == "number" and type(b) == "number" then
            local r = a * b
            if r < P53 and r > -P53 then return r == 0 and 0 or r end
            return imul(a, b)
        end
        return send1(a, "*", b)
    end

    local old_div, old_mod, old_pow = R.div, R.mod, R.pow

    function R.div(a, b)
        if is_big(a) or is_big(b) then
            if is_int(a) and is_int(b) then return (idivmod(a, b)) end
            if is_float(b) and is_int(a) then return float(to_float(a) / b[1]) end
            if is_float(a) and is_int(b) then return float(a[1] / to_float(b)) end
            if is_big(a) then return R.coerce_bin(a, b, "/", "Integer") end
        end
        return old_div(a, b)
    end

    function R.mod(a, b)
        if is_big(a) or is_big(b) then
            if is_int(a) and is_int(b) then
                local _, r = idivmod(a, b)
                return r
            end
            if is_float(b) and is_int(a) then return old_mod(to_float(a), b) end
            if is_float(a) and is_int(b) then return send1(a, "%", float(to_float(b))) end
            if is_big(a) then return R.coerce_bin(a, b, "%", "Integer") end
        end
        return old_mod(a, b)
    end

    function R.pow(a, b)
        if is_int(a) and type(b) == "number" and b >= 0 then
            if type(a) == "number" then
                local r = a ^ b
                if r < 4503599627370496 and r > -4503599627370496 then return r end
            end
            if b > 100000 then R.raise(R.ArgumentError, "exponent is too large") end
            return ipow(a, b)
        end
        if is_big(b) then
            if is_int(a) and icmp(b, 0) > 0 then
                if a == 1 then return 1 end
                if a == 0 then return 0 end
                if a == -1 then return (b[1] % 2 == 0) and 1 or -1 end
                R.raise(R.ArgumentError, "exponent is too large")
            end
            return float(R.to_lua_number(a) ^ to_float(b))
        end
        if is_big(a) then
            if is_float(b) then return float(to_float(a) ^ b[1]) end
            if type(b) == "number" then return float(to_float(a) ^ b) end
            return R.coerce_bin(a, b, "**", "Integer")
        end
        return old_pow(a, b)
    end

    local function method(name)
        return rawget(Integer["#m"], name)
    end

    local function wrap(name, f)
        local old = method(name)
        defm(Integer, name, function(self, blk, n, a, ...)
            if is_big(self) or is_big(a) then return f(self, blk, n, a, ...) end
            return old(self, blk, n, a, ...)
        end)
    end

    local function arith(op, exact, fop)
        local old = method(op)
        defm(Integer, op, function(self, blk, n, o)
            if n ~= 1 then n = argn(n, 1, 1) end
            if is_int(o) and (type(self) == "number" or is_big(self)) then return exact(self, o) end
            if is_big(self) then
                if is_float(o) then return float(fop(to_float(self), o[1])) end
                return R.coerce_bin(self, o, op, "Integer")
            end
            return old(self, blk, n, o)
        end)
    end
    arith("+", iadd, function(x, y) return x + y end)
    arith("-", isub, function(x, y) return x - y end)
    arith("*", imul, function(x, y) return x * y end)

    wrap("/", function(self, _, _, o) return R.div(self, o) end)
    wrap("div", function(self, _, _, o)
        if is_int(o) then return (idivmod(self, o)) end
        return (idivmod(self, R.to_int(o)))
    end)
    wrap("%", function(self, _, _, o) return R.mod(self, o) end)
    wrap("modulo", function(self, _, _, o) return R.mod(self, o) end)
    wrap("remainder", function(self, _, _, o)
        if is_int(o) then return irem(self, o) end
        return float(math.fmod(to_float(self), R.to_lua_number(o)))
    end)
    wrap("divmod", function(self, _, _, o)
        if is_int(o) then
            local q, r = idivmod(self, o)
            return R.arr_of({ q, r }, 2)
        end
        return send1(float(to_float(self)), "divmod", o)
    end)
    wrap("fdiv", function(self, _, _, o) return float(to_float(self) / R.to_lua_number(o)) end)
    wrap("**", function(self, _, _, o) return R.pow(self, o) end)
    wrap("pow", function(self, _, n, b, m)
        if n == 1 then return R.pow(self, b) end
        if not is_int(b) or not is_int(m) then R.raise(R.TypeError, "Integer#pow() 2nd argument not allowed unless all arguments are integers") end
        if icmp(m, 0) == 0 then zerodiv() end
        if icmp(b, 0) < 0 then R.raise(R.RangeError, "Integer#pow() 2nd argument not allowed to be negative when 3rd argument specified") end
        local _, result = idivmod(1, m)
        local _, base = idivmod(self, m)
        while icmp(b, 0) > 0 do
            local half, bit = idivmod(b, 2)
            if bit == 1 then
                local _, r = idivmod(imul(result, base), m)
                result = r
            end
            local _, sq = idivmod(imul(base, base), m)
            base = sq
            b = half
        end
        return result
    end)

    local function self_only(name, f)
        local old = method(name)
        defm(Integer, name, function(self, ...)
            if is_big(self) then return f(self, ...) end
            return old(self, ...)
        end)
    end
    self_only("-@", function(self) return ineg(self) end)
    self_only("abs", function(self) return self.neg and ineg(self) or self end)
    self_only("magnitude", function(self) return self.neg and ineg(self) or self end)
    self_only("~", function(self) return isub(ineg(self), 1) end)
    defm(Integer, "succ", function(self) return iadd(self, 1) end)
    defm(Integer, "next", function(self) return iadd(self, 1) end)
    defm(Integer, "pred", function(self) return isub(self, 1) end)
    self_only("even?", function(self) return self[1] % 2 == 0 end)
    self_only("odd?", function(self) return self[1] % 2 == 1 end)
    self_only("zero?", function() return false end)
    self_only("nonzero?", function(self) return self end)
    self_only("positive?", function(self) return not self.neg end)
    self_only("negative?", function(self) return self.neg == true end)
    self_only("to_f", function(self) return float(to_float(self)) end)
    self_only("size", function(self) return math.ceil(self.n * 24 / 64) * 8 end)
    self_only("hash", function(self) return R.hash_of(R.str(big_tostring(self))) end)
    self_only("inspect", function(self) return R.str(big_tostring(self)) end)
    self_only("to_s", function(self, _, n, base)
        if n == 1 then
            local b = R.to_int(base)
            if b < 2 or b > 36 then R.raise(R.ArgumentError, "invalid radix " .. b) end
            return R.str(to_base(self, b))
        end
        return R.str(big_tostring(self))
    end)
    self_only("bit_length", function(self)
        local x = self.neg and isub(ineg(self), 1) or self
        if not is_big(x) then return method("bit_length")(x) end
        local bits, top = (x.n - 1) * 24, x[x.n]
        while top > 0 do
            bits = bits + 1
            top = floor(top / 2)
        end
        return bits
    end)
    self_only("digits", function(self, _, n, base)
        local b = n == 1 and R.to_int(base) or 10
        if self.neg then R.raise(R.Math_DomainError or R.ArgumentError, "out of domain") end
        local out, cur = {}, mag_copy(self)
        while cur.n > 0 do
            local r
            cur, r = mag_divsmall(cur, b)
            out[#out + 1] = r
        end
        return R.arr_of(out, #out)
    end)
    self_only("chr", function() R.raise(R.RangeError, "bignum out of char range") end)
    self_only("times", function(self, blk)
        if blk == nil then return R.enum_for(self, "times", 0) end
        local i = 0
        while icmp(i, self) < 0 do
            blk(nil, nil, 1, i)
            i = iadd(i, 1)
        end
        return self
    end)

    local function compare(name, test)
        local old = method(name)
        defm(Integer, name, function(self, blk, n, o)
            if is_big(self) or is_big(o) then
                if n ~= 1 then n = argn(n, 1, 1) end
                if is_int(o) then return test(icmp(self, o)) end
                if is_float(o) then
                    local x, y = to_float(self), o[1]
                    return test(x < y and -1 or x > y and 1 or 0)
                end
                return R.cmp_fail(self, o)
            end
            return old(self, blk, n, o)
        end)
    end
    compare("<", function(c) return c < 0 end)
    compare("<=", function(c) return c <= 0 end)
    compare(">", function(c) return c > 0 end)
    compare(">=", function(c) return c >= 0 end)
    wrap("<=>", function(self, _, _, o)
        if is_int(o) then return icmp(self, o) end
        if is_float(o) then
            local x, y = to_float(self), o[1]
            if x < y then return -1 elseif x > y then return 1 elseif x == y then return 0 end
        end
        return nil
    end)
    local function big_eq(self, _, _, o)
        if is_int(o) then return icmp(self, o) == 0 end
        if is_float(o) then return to_float(self) == o[1] end
        if type(o) == "table" and getmetatable(o) and getmetatable(o).class then return R.truthy(send1(o, "==", self)) end
        return false
    end
    wrap("==", big_eq)
    wrap("===", big_eq)
    wrap("eql?", function(self, _, _, o) return is_int(o) and icmp(self, o) == 0 end)
    wrap("equal?", function(self, _, _, o) return is_int(o) and icmp(self, o) == 0 end)
    wrap("coerce", function(self, _, _, o)
        if is_int(o) then return R.arr_of({ o, self }, 2) end
        return R.arr_of({ float(R.to_lua_number(o)), float(to_float(self)) }, 2)
    end)
    wrap("gcd", function(self, _, _, o) return igcd(self, o) end)
    wrap("lcm", function(self, _, _, o)
        if icmp(self, 0) == 0 or icmp(o, 0) == 0 then return 0 end
        local p = imul(self, o)
        if icmp(p, 0) < 0 then p = ineg(p) end
        return (idivmod(p, igcd(self, o)))
    end)

    local function shl(self, k)
        if k < 0 then return (idivmod(self, ipow(2, -k))) end
        return imul(self, ipow(2, k))
    end
    defm(Integer, "<<", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return shl(self, R.to_int(o))
    end)
    defm(Integer, ">>", function(self, _, n, o)
        if n ~= 1 then n = argn(n, 1, 1) end
        return shl(self, -R.to_int(o))
    end)
    for _, name in ipairs({ "&", "|", "^" }) do
        wrap(name, function()
            R.raise(R.RangeError, "bitwise operations on integers beyond 2**53 are not supported on this computer")
        end)
    end

    defs(Integer, "sqrt", (function()
        local old = rawget(R.metaclass(Integer)["#m"], "sqrt")
        return function(cls, blk, n, x)
            if not is_big(x) then return old(cls, blk, n, x) end
            if x.neg then R.raise(R.Math_DomainError, "Numerical argument is out of domain - \"isqrt\"") end
            local r = canon(floor(math.sqrt(to_float(x))))
            while icmp(imul(r, r), x) > 0 do r = isub(r, 1) end
            while icmp(imul(iadd(r, 1), iadd(r, 1)), x) <= 0 do r = iadd(r, 1) end
            return r
        end
    end)())
    defs(Integer, "===", function(_, _, _, x) return is_int(x) end)

    local old_int_to_s = R.int_to_s
    R.int_to_s = function(v)
        if is_big(v) then return big_tostring(v) end
        return old_int_to_s(v)
    end

    local old_to_int = R.to_int
    R.to_int = function(x)
        if is_big(x) then R.raise(R.RangeError, "bignum too big to convert into 'long'") end
        return old_to_int(x)
    end

    local old_parse = R.parse_integer
    R.parse_integer = function(text, base)
        local v = old_parse(text, base)
        if type(v) ~= "number" or (v < P53 and v > -P53) then return v end
        local s = sgsub(text, "_", "")
        s = smatch(s, "^%s*(.-)%s*$")
        local negv = false
        local c = ssub(s, 1, 1)
        if c == "-" or c == "+" then
            negv = c == "-"
            s = ssub(s, 2)
        end
        local b = base or 10
        local lower = slower(ssub(s, 1, 2))
        if lower == "0x" then
            b, s = 16, ssub(s, 3)
        elseif lower == "0b" then
            b, s = 2, ssub(s, 3)
        elseif lower == "0o" then
            b, s = 8, ssub(s, 3)
        elseif lower == "0d" then
            b, s = 10, ssub(s, 3)
        end
        local mag = parse_digits(s, b)
        if mag == nil then return canon(v) end
        return make(negv, mag)
    end

    local string_to_i = rawget(R.String["#m"], "to_i")
    if string_to_i then
        defm(R.String, "to_i", function(self, blk, n, base)
            local v = string_to_i(self, blk, n, base)
            if type(v) ~= "number" or (v < P53 and v > -P53) then return v end
            local b = n == 1 and R.to_int(base) or 10
            local s = sgsub(R.sv(self), "_", "")
            local sign, digits = smatch(s, "^%s*([-+]?)(%w+)")
            if b == 16 then digits = sgsub(digits or "", "^0[xX]", "") elseif b == 2 then digits = sgsub(digits or "", "^0[bB]", "") end
            local valid = {}
            for i = 1, #(digits or "") do
                local d = tonumber(ssub(digits, i, i), 36)
                if d == nil or d >= b then break end
                valid[#valid + 1] = ssub(digits, i, i)
            end
            local mag = parse_digits(tconcat(valid), b)
            if mag == nil then return canon(v) end
            return make(sign == "-", mag)
        end)
    end

    local old_kernel_integer = R.K.Integer
    R.K.Integer = function(self, blk, n, x, ...)
        if is_big(x) then return x end
        return old_kernel_integer(self, blk, n, x, ...)
    end

    for _, name in ipairs({ "to_i", "to_int", "floor", "ceil", "round", "truncate" }) do
        local old = rawget(Float["#m"], name)
        if old then
            defm(Float, name, function(...)
                local v = old(...)
                if type(v) == "number" then return canon(v) end
                return v
            end)
        end
    end
end
