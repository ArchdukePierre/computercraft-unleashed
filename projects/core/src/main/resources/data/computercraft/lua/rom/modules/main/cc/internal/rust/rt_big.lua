-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Exact integers for Rust's 64 and 128 bit types.

An integer is a plain Lua number while its magnitude is below 2^53 (where numbers are exact), and a "big" beyond:
a table `{ neg = sign, n = count, [1..n] = 24 bit limbs, least significant first }`. Values are always kept in this
canonical form, so a number never equals a big and `==` works on both. Bigs compare with `<` and `<=` against numbers
and bigs through their metatable.

@local
]]

return function(rt, priv)
    local floor, type, setmetatable, getmetatable, tostring = math.floor, type, setmetatable, getmetatable, tostring
    local concat = table.concat
    local band, bor, bxor = bit32.band, bit32.bor, bit32.bxor
    local panic = priv.panic

    local BASE = 16777216
    local P53 = 9007199254740992

    local Big = {}
    Big.__index = Big

    local function is_big(v) return type(v) == "table" and getmetatable(v) == Big end
    priv.is_big = is_big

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

    local function mag_divmod(a, b)
        if mag_cmp(a, b) < 0 then
            local copy = { n = a.n }
            for i = 1, a.n do copy[i] = a[i] end
            return { n = 0 }, copy
        end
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
        return setmetatable(mag, Big)
    end
    priv.big_make = make

    local function parts(v)
        if is_big(v) then return v.neg, v end
        return v < 0, mag_of_number(v)
    end

    local function canon(v)
        if type(v) == "number" and (v >= P53 or v <= -P53) then return make(v < 0, mag_of_number(v)) end
        return v
    end
    priv.canon = canon

    local function add(a, b)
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

    local function neg(a)
        if type(a) == "number" then return a == 0 and 0 or -a end
        local m = { n = a.n }
        for i = 1, a.n do m[i] = a[i] end
        return make(not a.neg, m)
    end

    local function sub(a, b)
        if type(a) == "number" and type(b) == "number" then
            local r = a - b
            if r < P53 and r > -P53 then return r end
        end
        return add(a, neg(b))
    end

    local function mul(a, b)
        if type(a) == "number" and type(b) == "number" then
            local r = a * b
            if r < P53 and r > -P53 then return r == 0 and 0 or r end
        end
        local an, am = parts(a)
        local bn, bm = parts(b)
        return make(an ~= bn, mag_mul(am, bm))
    end

    local function divmod(a, b)
        if type(a) == "number" and type(b) == "number" then
            local r = math.fmod(a, b)
            local q = (a - r) / b
            return q == 0 and 0 or q, r == 0 and 0 or r
        end
        local an, am = parts(a)
        local bn, bm = parts(b)
        local q, r = mag_divmod(am, bm)
        return make(an ~= bn, q), make(an, r)
    end

    local function cmp(a, b)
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

    priv.big_add, priv.big_sub, priv.big_mul, priv.big_neg, priv.big_divmod, priv.big_cmp = add, sub, mul, neg, divmod, cmp

    Big.__lt = function(a, b) return cmp(a, b) < 0 end
    Big.__le = function(a, b) return cmp(a, b) <= 0 end
    Big.__eq = function(a, b) return cmp(a, b) == 0 end
    Big.__add = add
    Big.__sub = sub
    Big.__mul = mul
    Big.__unm = neg

    local function to_float(v)
        if not is_big(v) then return v end
        local x = 0
        for i = v.n, 1, -1 do x = x * BASE + v[i] end
        return v.neg and -x or x
    end
    rt.tofloat = to_float
    priv.to_float = to_float

    local function big_tostring(v)
        local negv, m = parts(v)
        if m.n == 0 then return "0" end
        local chunks = {}
        local cur = { n = m.n }
        for i = 1, m.n do cur[i] = m[i] end
        while cur.n > 0 do
            local r
            cur, r = mag_divsmall(cur, 10000000)
            chunks[#chunks + 1] = r
        end
        local out = { tostring(chunks[#chunks]) }
        for i = #chunks - 1, 1, -1 do out[#out + 1] = ("%07d"):format(chunks[i]) end
        return (negv and "-" or "") .. concat(out)
    end
    Big.__tostring = big_tostring

    local old_istr = priv.istr
    priv.istr = function(v)
        if is_big(v) then return big_tostring(v) end
        return old_istr(v)
    end

    local function parse_decimal(s)
        local negv = false
        if s:sub(1, 1) == "-" then
            negv = true
            s = s:sub(2)
        end
        local mag = { n = 0 }
        local i = 1
        while i <= #s do
            local chunk = s:sub(i, i + 6)
            mag = mag_mul(mag, mag_of_number(10 ^ #chunk))
            mag = mag_add(mag, mag_of_number(tonumber(chunk)))
            i = i + 7
        end
        return make(negv, mag)
    end
    priv.parse_decimal = parse_decimal

    function rt.bigint(s) return parse_decimal(s) end

    local WIDE = {
        i64 = { parse_decimal("-9223372036854775808"), parse_decimal("9223372036854775807"), 64, true },
        u64 = { 0, parse_decimal("18446744073709551615"), 64, false },
        i128 = { parse_decimal("-170141183460469231731687303715884105728"), parse_decimal("170141183460469231731687303715884105727"), 128, true },
        u128 = { 0, parse_decimal("340282366920938463463374607431768211455"), 128, false },
    }
    WIDE.isize, WIDE.usize = WIDE.i64, WIDE.u64
    priv.WIDE = WIDE

    local function in_wide(v, w)
        if type(v) == "number" and v > -P53 and v < P53 then return v >= 0 or w[4] end
        return cmp(v, w[1]) >= 0 and cmp(v, w[2]) <= 0
    end

    local function checked(v, kind, op)
        local w = WIDE[kind]
        if w and not in_wide(v, w) then panic("attempt to " .. op .. " with overflow") end
        return v
    end

    function rt.iadd(a, b, kind)
        if type(a) == "number" and type(b) == "number" then
            local r = a + b
            if r < P53 and r > -P53 and (r >= 0 or WIDE[kind][4]) then return r == 0 and 0 or r end
        end
        return checked(add(a, b), kind, "add")
    end

    function rt.isub(a, b, kind)
        if type(a) == "number" and type(b) == "number" then
            local r = a - b
            if r < P53 and r > -P53 and (r >= 0 or WIDE[kind][4]) then return r == 0 and 0 or r end
        end
        return checked(sub(a, b), kind, "subtract")
    end

    function rt.imul(a, b, kind)
        if type(a) == "number" and type(b) == "number" then
            local r = a * b
            if r < P53 and r > -P53 and (r >= 0 or WIDE[kind][4]) then return r == 0 and 0 or r end
        end
        return checked(mul(a, b), kind, "multiply")
    end

    function rt.ineg(a, kind)
        if type(a) == "number" and a > -P53 and a < P53 then
            if a ~= 0 and not WIDE[kind][4] then panic("attempt to negate with overflow") end
            return a == 0 and 0 or -a
        end
        return checked(neg(a), kind, "negate")
    end

    local POW2 = {}
    local function pow2(bits)
        local m = POW2[bits]
        if not m then
            m = mag_of_number(1)
            for _ = 1, bits do m = mag_shl1(m, 0) end
            POW2[bits] = m
        end
        return m
    end

    local function to_bits(v, bits)
        local negv, m = parts(v)
        local full = floor(bits / 24)
        local rest = bits - full * 24
        local r, n = { n = 0 }, full
        for i = 1, full do r[i] = m[i] or 0 end
        if rest > 0 then
            n = full + 1
            r[n] = (m[n] or 0) % (2 ^ rest)
        end
        r.n = n
        mag_trim(r)
        local modulus = pow2(bits)
        if negv and r.n > 0 then r = mag_sub(modulus, r) end
        return r, modulus
    end

    local function from_bits(m, bits, signed)
        if signed and mag_cmp(m, pow2(bits - 1)) >= 0 then
            return make(true, mag_sub(pow2(bits), m))
        end
        return make(false, m)
    end

    local function wrap_wide(v, kind)
        local w = WIDE[kind]
        if type(v) == "number" and v > -P53 and v < P53 and (v >= 0 or w[4]) then return v end
        if in_wide(v, w) then return v end
        local m = to_bits(v, w[3])
        return from_bits(m, w[3], w[4])
    end
    priv.wrap_wide = wrap_wide

    local P32, P16, P24 = 4294967296, 65536, 16777216
    local lshift, rshift, arshift = bit32.lshift, bit32.rshift, bit32.arshift

    local function neg64(hi, lo)
        if lo == 0 then return (P32 - hi) % P32, 0 end
        return P32 - 1 - hi, P32 - lo
    end

    local function split(v)
        if type(v) == "number" then
            local m = v < 0 and -v or v
            local hi = floor(m / P32)
            local lo = m - hi * P32
            hi = hi % P32
            if v < 0 then return neg64(hi, lo) end
            return hi, lo
        end
        local l2 = v[2] or 0
        local lo = (v[1] or 0) + (l2 % 256) * P24
        local hi = floor(l2 / 256) + ((v[3] or 0) % P16) * P16
        if v.neg then return neg64(hi, lo) end
        return hi, lo
    end

    local function join(hi, lo, signed)
        local negv = false
        if signed and hi >= 2147483648 then
            negv = true
            hi, lo = neg64(hi, lo)
        end
        if hi < 2097152 then
            local v = hi * P32 + lo
            if negv then return -v end
            return v
        end
        return make(negv, { n = 3, lo % P24, floor(lo / P24) + (hi % P16) * 256, floor(hi / P16) })
    end

    local function mul64(ahi, alo, bhi, blo)
        local a0, a1, a2, a3 = alo % P16, floor(alo / P16), ahi % P16, floor(ahi / P16)
        local b0, b1, b2, b3 = blo % P16, floor(blo / P16), bhi % P16, floor(bhi / P16)
        local c1 = a0 * b1 + a1 * b0
        local lo = a0 * b0 + (c1 % P16) * P16
        local carry = floor(lo / P32)
        lo = lo - carry * P32
        local hi = (floor(c1 / P16) + a0 * b2 + a1 * b1 + a2 * b0 + ((a0 * b3 + a1 * b2 + a2 * b1 + a3 * b0) % P16) * P16 + carry) % P32
        return hi, lo
    end

    local function add64(a, b, signed)
        local ah, al = split(a)
        local bh, bl = split(b)
        local lo, carry = al + bl, 0
        if lo >= P32 then lo, carry = lo - P32, 1 end
        return join((ah + bh + carry) % P32, lo, signed)
    end

    local function sub64(a, b, signed)
        local ah, al = split(a)
        local bh, bl = split(b)
        local lo, borrow = al - bl, 0
        if lo < 0 then lo, borrow = lo + P32, 1 end
        return join((ah - bh - borrow) % P32, lo, signed)
    end

    local function shl64(hi, lo, n)
        if n >= 32 then return lshift(lo, n - 32), 0 end
        if n > 0 then return bor(lshift(hi, n), rshift(lo, 32 - n)), lshift(lo, n) end
        return hi, lo
    end

    local function shr64(hi, lo, n, signed)
        if n >= 32 then return signed and arshift(hi, 31) or 0, signed and arshift(hi, n - 32) or rshift(hi, n - 32) end
        if n > 0 then return signed and arshift(hi, n) or rshift(hi, n), bor(rshift(lo, n), lshift(hi, 32 - n)) end
        return hi, lo
    end

    local function is64(kind)
        local w = WIDE[kind]
        return w ~= nil and w[3] == 64
    end

    local function wide_bitop(op, a, b, kind)
        local w = WIDE[kind]
        local am = to_bits(a, w[3])
        local bm = to_bits(b, w[3])
        local limbs = math.ceil(w[3] / 24)
        local r = { n = limbs }
        for i = 1, limbs do r[i] = op(am[i] or 0, bm[i] or 0) end
        return from_bits(mag_trim(r), w[3], w[4])
    end

    local core = {}
    for _, name in ipairs({ "idiv", "irem", "band", "bor", "bxor", "bnot", "shl", "shr", "cast_int", "f2i",
        "int_checked_add", "int_checked_sub", "int_checked_mul", "int_checked_div", "int_checked_rem", "int_checked_neg",
        "int_wrapping_add", "int_wrapping_sub", "int_wrapping_mul", "int_wrapping_neg", "int_saturating_add",
        "int_saturating_sub", "int_saturating_mul", "int_overflowing_add", "int_overflowing_sub", "int_overflowing_mul",
        "int_pow", "int_checked_pow", "int_wrapping_pow", "int_saturating_pow", "int_abs", "int_unsigned_abs",
        "int_abs_diff", "int_rem_euclid", "int_div_euclid", "int_count_ones", "int_leading_zeros", "int_trailing_zeros",
        "int_try_from", "parse_int", "int_from_str_radix", "int_isqrt", "int_ilog", "int_ilog2", "int_ilog10",
        "int_is_power_of_two", "int_next_power_of_two", "ck64", "cku", "int_signum", "int_midpoint",
    }) do
        core[name] = rt[name]
    end

    local function small(v) return type(v) == "number" and v < P53 and v > -P53 end

    function rt.idiv(a, b, kind)
        if not WIDE[kind] or (small(a) and small(b)) then return core.idiv(a, b, kind) end
        if b == 0 then panic("attempt to divide by zero") end
        local q = divmod(a, b)
        return checked(q, kind, "divide")
    end

    function rt.irem(a, b, kind)
        if not WIDE[kind] or (small(a) and small(b)) then return core.irem(a, b, kind) end
        if b == 0 then panic("attempt to calculate the remainder with a divisor of zero") end
        if WIDE[kind][4] and b == -1 and cmp(a, WIDE[kind][1]) == 0 then panic("attempt to calculate the remainder with overflow") end
        local _, r = divmod(a, b)
        return r
    end

    function rt.band(a, b, kind)
        if not WIDE[kind] or (small(a) and small(b) and a >= 0 and b >= 0) then return core.band(a, b, kind) end
        if is64(kind) then
            local ah, al = split(a)
            local bh, bl = split(b)
            return join(band(ah, bh), band(al, bl), WIDE[kind][4])
        end
        return wide_bitop(band, a, b, kind)
    end
    function rt.bor(a, b, kind)
        if not WIDE[kind] or (small(a) and small(b) and a >= 0 and b >= 0) then return core.bor(a, b, kind) end
        if is64(kind) then
            local ah, al = split(a)
            local bh, bl = split(b)
            return join(bor(ah, bh), bor(al, bl), WIDE[kind][4])
        end
        return wide_bitop(bor, a, b, kind)
    end
    function rt.bxor(a, b, kind)
        if not WIDE[kind] or (small(a) and small(b) and a >= 0 and b >= 0) then return core.bxor(a, b, kind) end
        if is64(kind) then
            local ah, al = split(a)
            local bh, bl = split(b)
            return join(bxor(ah, bh), bxor(al, bl), WIDE[kind][4])
        end
        return wide_bitop(bxor, a, b, kind)
    end

    function rt.bnot(v, kind)
        local w = WIDE[kind]
        if not w then return core.bnot(v, kind) end
        if w[4] then return sub(neg(v), 1) end
        return sub(w[2], v)
    end

    function rt.shl(a, n, kind)
        local w = WIDE[kind]
        if not w then return core.shl(a, n, kind) end
        if n < 0 or n >= w[3] then panic("attempt to shift left with overflow") end
        if w[3] == 64 then
            local hi, lo = split(a)
            hi, lo = shl64(hi, lo, n)
            return join(hi, lo, w[4])
        end
        return wrap_wide(mul(a, canon(2 ^ n)), kind)
    end

    function rt.shr(a, n, kind)
        local w = WIDE[kind]
        if not w then return core.shr(a, n, kind) end
        if n < 0 or n >= w[3] then panic("attempt to shift right with overflow") end
        if small(a) then return core.shr(a, n, kind) end
        if w[3] == 64 then
            local hi, lo = split(a)
            hi, lo = shr64(hi, lo, n, w[4])
            return join(hi, lo, w[4])
        end
        local q, r = divmod(a, canon(2 ^ n))
        if cmp(r, 0) < 0 then q = sub(q, 1) end
        return q
    end

    function rt.cast_int(v, kind)
        if WIDE[kind] then return wrap_wide(canon(v), kind) end
        if is_big(v) then
            local k = priv.kind_of(kind)
            return from_bits(to_bits(v, k[3]), k[3], k[4])
        end
        return core.cast_int(v, kind)
    end

    function rt.f2i(v, kind)
        local w = WIDE[kind]
        if not w then return core.f2i(v, kind) end
        if v ~= v then return 0 end
        local r = v >= 0 and floor(v) or -floor(-v)
        r = canon(r)
        if cmp(r, w[1]) < 0 then return w[1] end
        if cmp(r, w[2]) > 0 then return w[2] end
        return r == 0 and 0 or r
    end

    function rt.ck64(v, op)
        if small(v) then return v end
        return checked(canon(v), "i64", op)
    end

    function rt.cku(v, op)
        if small(v) and v >= 0 then return v end
        return checked(canon(v), "u64", op)
    end

    local function opt_checked(v, kind)
        if in_wide(v, WIDE[kind]) then return v end
        return nil
    end

    local function wrap_op(name, f)
        rt[name] = function(a, b, kind)
            if WIDE[kind] then return f(a, b, kind) end
            return core[name](a, b, kind)
        end
    end

    wrap_op("int_checked_add", function(a, b, kind) return opt_checked(add(a, b), kind) end)
    wrap_op("int_checked_sub", function(a, b, kind) return opt_checked(sub(a, b), kind) end)
    wrap_op("int_checked_mul", function(a, b, kind) return opt_checked(mul(a, b), kind) end)
    wrap_op("int_checked_div", function(a, b, kind)
        if b == 0 then return nil end
        local q = divmod(a, b)
        return opt_checked(q, kind)
    end)
    wrap_op("int_checked_rem", function(a, b, kind)
        if b == 0 then return nil end
        if WIDE[kind][4] and b == -1 and cmp(a, WIDE[kind][1]) == 0 then return nil end
        local _, r = divmod(a, b)
        return r
    end)
    local function fits(r, kind)
        return r < P53 and r > -P53 and (r >= 0 or WIDE[kind][4])
    end

    wrap_op("int_wrapping_add", function(a, b, kind)
        if is64(kind) then
            if small(a) and small(b) and fits(a + b, kind) then return a + b end
            return add64(a, b, WIDE[kind][4])
        end
        return wrap_wide(add(a, b), kind)
    end)
    wrap_op("int_wrapping_sub", function(a, b, kind)
        if is64(kind) then
            if small(a) and small(b) and fits(a - b, kind) then return a - b end
            return sub64(a, b, WIDE[kind][4])
        end
        return wrap_wide(sub(a, b), kind)
    end)
    wrap_op("int_wrapping_mul", function(a, b, kind)
        if is64(kind) then
            if small(a) and small(b) and fits(a * b, kind) then
                local r = a * b
                return r == 0 and 0 or r
            end
            local ah, al = split(a)
            local bh, bl = split(b)
            local hi, lo = mul64(ah, al, bh, bl)
            return join(hi, lo, WIDE[kind][4])
        end
        return wrap_wide(mul(a, b), kind)
    end)

    local function saturate(v, kind)
        local w = WIDE[kind]
        if cmp(v, w[1]) < 0 then return w[1] end
        if cmp(v, w[2]) > 0 then return w[2] end
        return v
    end

    wrap_op("int_saturating_add", function(a, b, kind) return saturate(add(a, b), kind) end)
    wrap_op("int_saturating_sub", function(a, b, kind) return saturate(sub(a, b), kind) end)
    wrap_op("int_saturating_mul", function(a, b, kind) return saturate(mul(a, b), kind) end)
    wrap_op("int_overflowing_add", function(a, b, kind)
        local v = add(a, b)
        return { wrap_wide(v, kind), not in_wide(v, WIDE[kind]) }
    end)
    wrap_op("int_overflowing_sub", function(a, b, kind)
        local v = sub(a, b)
        return { wrap_wide(v, kind), not in_wide(v, WIDE[kind]) }
    end)
    wrap_op("int_overflowing_mul", function(a, b, kind)
        local v = mul(a, b)
        return { wrap_wide(v, kind), not in_wide(v, WIDE[kind]) }
    end)
    wrap_op("int_abs_diff", function(a, b) return cmp(a, b) >= 0 and sub(a, b) or sub(b, a) end)
    wrap_op("int_rem_euclid", function(a, b)
        if b == 0 then panic("attempt to calculate the remainder with a divisor of zero") end
        local _, r = divmod(a, b)
        if cmp(r, 0) < 0 then r = add(r, cmp(b, 0) < 0 and neg(b) or b) end
        return r
    end)
    wrap_op("int_div_euclid", function(a, b, kind)
        if b == 0 then panic("attempt to divide by zero") end
        local q, r = divmod(a, b)
        if cmp(r, 0) < 0 then q = cmp(b, 0) > 0 and sub(q, 1) or add(q, 1) end
        return checked(q, kind, "divide")
    end)

    local function pow_steps(base, exp, step)
        if exp == 0 then return 1 end
        local acc = 1
        while true do
            if exp % 2 == 1 then
                acc = step(acc, base)
                if acc == nil then return nil end
                if exp == 1 then return acc end
            end
            exp = floor(exp / 2)
            base = step(base, base)
            if base == nil then return nil end
        end
    end

    wrap_op("int_pow", function(base, exp, kind) return pow_steps(base, exp, function(x, y) return checked(mul(x, y), kind, "multiply") end) end)
    wrap_op("int_checked_pow", function(base, exp, kind) return pow_steps(base, exp, function(x, y) return opt_checked(mul(x, y), kind) end) end)
    wrap_op("int_wrapping_pow", function(base, exp, kind) return pow_steps(base, exp, function(x, y) return wrap_wide(mul(x, y), kind) end) end)
    wrap_op("int_saturating_pow", function(base, exp, kind)
        local v = pow_steps(base, exp, function(x, y) return opt_checked(mul(x, y), kind) end)
        if v ~= nil then return v end
        if cmp(base, 0) < 0 and exp % 2 == 1 then return WIDE[kind][1] end
        return WIDE[kind][2]
    end)

    local function wrap_unary(name, f)
        rt[name] = function(a, kind)
            if WIDE[kind] then return f(a, kind) end
            return core[name](a, kind)
        end
    end

    wrap_unary("int_checked_neg", function(a, kind) return opt_checked(neg(a), kind) end)
    wrap_unary("int_wrapping_neg", function(a, kind)
        if is64(kind) then return sub64(0, a, WIDE[kind][4]) end
        return wrap_wide(neg(a), kind)
    end)

    local function rotate64(v, n, kind, left)
        n = n % 64
        if not left then n = (64 - n) % 64 end
        if n == 0 then return v end
        local hi, lo = split(v)
        local h1, l1 = shl64(hi, lo, n)
        local h2, l2 = shr64(hi, lo, 64 - n, false)
        return join(bor(h1, h2), bor(l1, l2), WIDE[kind][4])
    end
    local core_rotate_left, core_rotate_right = rt.int_rotate_left, rt.int_rotate_right
    rt.int_rotate_left = function(v, n, kind)
        if is64(kind) then return rotate64(v, n, kind, true) end
        return core_rotate_left(v, n, kind)
    end
    rt.int_rotate_right = function(v, n, kind)
        if is64(kind) then return rotate64(v, n, kind, false) end
        return core_rotate_right(v, n, kind)
    end
    wrap_unary("int_abs", function(a, kind)
        if cmp(a, 0) >= 0 then return a end
        return checked(neg(a), kind, "negate")
    end)
    wrap_unary("int_unsigned_abs", function(a) return cmp(a, 0) >= 0 and a or neg(a) end)
    wrap_unary("int_signum", function(a) return cmp(a, 0) end)
    wrap_unary("int_count_ones", function(a, kind)
        local m = to_bits(a, WIDE[kind][3])
        local count = 0
        for i = 1, m.n do
            local x = m[i]
            while x > 0 do
                count = count + x % 2
                x = floor(x / 2)
            end
        end
        return count
    end)
    wrap_unary("int_leading_zeros", function(a, kind)
        local bits = WIDE[kind][3]
        local m = to_bits(a, bits)
        if m.n == 0 then return bits end
        local top = m[m.n]
        local used = (m.n - 1) * 24
        while top > 0 do
            used = used + 1
            top = floor(top / 2)
        end
        return bits - used
    end)
    wrap_unary("int_trailing_zeros", function(a, kind)
        local bits = WIDE[kind][3]
        local m = to_bits(a, bits)
        if m.n == 0 then return bits end
        local count = 0
        for i = 1, m.n do
            local x = m[i]
            if x == 0 then
                count = count + 24
            else
                while x % 2 == 0 do
                    count = count + 1
                    x = x / 2
                end
                return count
            end
        end
        return count
    end)

    rt.int_try_from = function(v, kind)
        if WIDE[kind] then
            if in_wide(v, WIDE[kind]) then return { tag = 0, v } end
            return { tag = 1, {} }
        end
        if is_big(v) then return { tag = 1, {} } end
        return core.int_try_from(v, kind)
    end

    rt.parse_int = function(s, kind)
        local w = WIDE[kind]
        if not w then return core.parse_int(s, kind) end
        local function err(e) return { tag = 1, { kind = e } } end
        if s == "" then return err(0) end
        local sign, digits = s:sub(1, 1), s
        local negv = false
        if sign == "+" then
            digits = s:sub(2)
        elseif sign == "-" then
            if not w[4] then return err(1) end
            negv, digits = true, s:sub(2)
        end
        if digits == "" or digits:find("[^0-9]") then return err(1) end
        local v = parse_decimal((negv and "-" or "") .. digits)
        if cmp(v, w[1]) < 0 then return err(3) end
        if cmp(v, w[2]) > 0 then return err(2) end
        return { tag = 0, v }
    end

    rt.int_from_str_radix = function(s, radix, kind)
        local w = WIDE[kind]
        if not w then return core.int_from_str_radix(s, radix, kind) end
        local function err(e) return { tag = 1, { kind = e } } end
        if s == "" then return err(0) end
        local negv, i = false, 1
        local c = s:sub(1, 1)
        if c == "+" then
            i = 2
        elseif c == "-" then
            if not w[4] then return err(1) end
            negv, i = true, 2
        end
        if i > #s then return err(1) end
        local v = 0
        for j = i, #s do
            local d = tonumber(s:sub(j, j), 36)
            if d == nil or d >= radix then return err(1) end
            v = add(mul(v, radix), negv and -d or d)
            if cmp(v, w[2]) > 0 then return err(2) end
            if cmp(v, w[1]) < 0 then return err(3) end
        end
        return { tag = 0, v }
    end

    rt.int_isqrt = function(v, kind)
        if small(v) then return core.int_isqrt(v, kind) end
        local r = canon(floor(math.sqrt(to_float(v))))
        while cmp(mul(r, r), v) > 0 do r = sub(r, 1) end
        while cmp(mul(add(r, 1), add(r, 1)), v) <= 0 do r = add(r, 1) end
        return r
    end

    rt.int_ilog = function(v, base, kind)
        if small(v) then return core.int_ilog(v, base, kind) end
        local n, p = 0, base
        while cmp(p, v) <= 0 do
            n = n + 1
            p = mul(p, base)
        end
        return n
    end
    rt.int_ilog2 = function(v, kind) return rt.int_ilog(v, 2, kind) end
    rt.int_ilog10 = function(v, kind) return rt.int_ilog(v, 10, kind) end

    rt.int_is_power_of_two = function(v, kind)
        if small(v) then return core.int_is_power_of_two(v, kind) end
        local m = to_bits(v, WIDE[kind] and WIDE[kind][3] or 128)
        local seen = false
        for i = 1, m.n do
            local x = m[i]
            while x > 0 do
                if x % 2 == 1 then
                    if seen then return false end
                    seen = true
                end
                x = floor(x / 2)
            end
        end
        return seen
    end

    rt.int_next_power_of_two = function(v, kind)
        if not WIDE[kind] then return core.int_next_power_of_two(v, kind) end
        local p = 1
        while cmp(p, v) < 0 do p = mul(p, 2) end
        return checked(p, kind, "add")
    end

    rt.int_midpoint = function(a, b, kind)
        if small(a) and small(b) then return core.int_midpoint(a, b, kind) end
        local q, r = divmod(add(a, b), 2)
        if cmp(r, 0) < 0 then q = sub(q, 1) end
        return q
    end

    function rt.key_int(v)
        if is_big(v) then return "#" .. big_tostring(v) end
        return v
    end

    local old_cmp = rt.cmp
    rt.cmp = function(a, b)
        if is_big(a) or is_big(b) then return cmp(a, b) end
        return old_cmp(a, b)
    end
    priv.cmp = rt.cmp
end
