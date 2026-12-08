-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Arbitrary precision integers for the Python runtime.

Python ints whose magnitude is below 2^53 are plain Lua numbers. Larger ones are
tables holding a sign (`neg`) and limbs in base 2^24, least significant first.
Every function here returns a plain number again when the result is small.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local breathe = require("cc.internal.lang_breathe").breathe
local floor, abs, huge = math.floor, math.abs, math.huge
local sformat = string.format
local concat = table.concat
local setmetatable, type = setmetatable, type

local BASE = 16777216
local HALF = 8388608
local LIMIT = 9007199254740992

local M = {}
local meta = {}

function M.set_meta(mt) meta = mt end

local function is_big(x) return type(x) == "table" and x.neg ~= nil end
M.is_big = is_big

local function mag_trim(a)
    local n = #a
    while n > 0 and a[n] == 0 do a[n] = nil n = n - 1 end
    return a
end

local function mag_from_number(x)
    local a, n = {}, 0
    while x > 0 do
        n = n + 1
        local q = floor(x / BASE)
        a[n] = x - q * BASE
        x = q
    end
    return a
end

local function mag_to_number(a)
    local x = 0
    for i = #a, 1, -1 do x = x * BASE + a[i] end
    return x
end

local function mag_cmp(a, b)
    local na, nb = #a, #b
    if na ~= nb then return na < nb and -1 or 1 end
    for i = na, 1, -1 do
        local x, y = a[i], b[i]
        if x ~= y then return x < y and -1 or 1 end
    end
    return 0
end

local function mag_add(a, b)
    local r, carry = {}, 0
    local n = #a > #b and #a or #b
    for i = 1, n do
        local s = (a[i] or 0) + (b[i] or 0) + carry
        if s >= BASE then r[i] = s - BASE carry = 1 else r[i] = s carry = 0 end
    end
    if carry > 0 then r[n + 1] = carry end
    return r
end

local function mag_sub(a, b)
    local r, borrow = {}, 0
    for i = 1, #a do
        local s = a[i] - (b[i] or 0) - borrow
        if s < 0 then r[i] = s + BASE borrow = 1 else r[i] = s borrow = 0 end
    end
    return mag_trim(r)
end

local function mag_mul(a, b)
    local na, nb = #a, #b
    if na == 0 or nb == 0 then return {} end
    local r = {}
    for i = 1, na + nb do r[i] = 0 end
    local long = na * nb > 65536
    for i = 1, na do
        if long and i % 64 == 0 then breathe() end
        local ai = a[i]
        if ai ~= 0 then
            local carry = 0
            local k = i
            for j = 1, nb do
                local t = r[k] + ai * b[j] + carry
                carry = floor(t / BASE)
                r[k] = t - carry * BASE
                k = k + 1
            end
            while carry > 0 do
                local t = r[k] + carry
                carry = floor(t / BASE)
                r[k] = t - carry * BASE
                k = k + 1
            end
        end
    end
    return mag_trim(r)
end

local function mag_mul_small(a, m, add)
    local r, carry = {}, add or 0
    for i = 1, #a do
        local t = a[i] * m + carry
        carry = floor(t / BASE)
        r[i] = t - carry * BASE
    end
    local n = #a
    while carry > 0 do
        n = n + 1
        local q = floor(carry / BASE)
        r[n] = carry - q * BASE
        carry = q
    end
    return mag_trim(r)
end

local function mag_divmod_small(a, d)
    local q, rem = {}, 0
    for i = #a, 1, -1 do
        local t = rem * BASE + a[i]
        local qi = floor(t / d)
        q[i] = qi
        rem = t - qi * d
    end
    return mag_trim(q), rem
end

local function mag_shl_limbs(a, k)
    if #a == 0 then return {} end
    local r = {}
    for i = 1, k do r[i] = 0 end
    for i = 1, #a do r[i + k] = a[i] end
    return r
end

local function mag_shl_bits(a, bits)
    if bits == 0 then
        local r = {}
        for i = 1, #a do r[i] = a[i] end
        return r
    end
    local m = 2 ^ bits
    return mag_mul_small(a, m, 0)
end

local function mag_shr_bits(a, bits)
    if bits == 0 then
        local r = {}
        for i = 1, #a do r[i] = a[i] end
        return r
    end
    local d = 2 ^ bits
    local q = mag_divmod_small(a, d)
    return q
end

local function mag_divmod(a, b)
    local nb = #b
    if mag_cmp(a, b) < 0 then
        local r = {}
        for i = 1, #a do r[i] = a[i] end
        return {}, r
    end
    if nb == 1 then
        local q, r = mag_divmod_small(a, b[1])
        return q, r == 0 and {} or { r }
    end
    local shift = 0
    local top = b[nb]
    while top < HALF do top = top * 2 shift = shift + 1 end
    local u = mag_shl_bits(a, shift)
    local v = mag_shl_bits(b, shift)
    local nu = #a
    if #u == nu then u[nu + 1] = 0 end
    local n = #v
    local m = #u - n
    local q = {}
    local vtop, vnext = v[n], v[n - 1]
    local long = m * n > 65536
    for j = m, 1, -1 do
        if long and j % 64 == 0 then breathe() end
        local num = u[j + n] * BASE + u[j + n - 1]
        local qhat = floor(num / vtop)
        local rhat = num - qhat * vtop
        if qhat >= BASE then qhat = BASE - 1 rhat = num - qhat * vtop end
        while rhat < BASE and qhat * vnext > rhat * BASE + u[j + n - 2] do
            qhat = qhat - 1
            rhat = rhat + vtop
        end
        local borrow, carry = 0, 0
        for i = 1, n do
            local p = qhat * v[i] + carry
            carry = floor(p / BASE)
            local s = u[j + i - 1] - (p - carry * BASE) - borrow
            if s < 0 then u[j + i - 1] = s + BASE borrow = 1 else u[j + i - 1] = s borrow = 0 end
        end
        local s = u[j + n] - carry - borrow
        if s < 0 then
            u[j + n] = s + BASE
            qhat = qhat - 1
            local c = 0
            for i = 1, n do
                local t = u[j + i - 1] + v[i] + c
                if t >= BASE then u[j + i - 1] = t - BASE c = 1 else u[j + i - 1] = t c = 0 end
            end
            u[j + n] = (u[j + n] + c) % BASE
        else
            u[j + n] = s
        end
        q[j] = qhat
    end
    for i = 1, m do q[i] = q[i] or 0 end
    mag_trim(q)
    local r = {}
    for i = 1, n do r[i] = u[i] end
    mag_trim(r)
    r = mag_shr_bits(r, shift)
    return q, r
end

local function make(neg, mag)
    mag_trim(mag)
    local n = #mag
    if n <= 3 then
        local x = mag_to_number(mag)
        if x < LIMIT then return neg and -x or x end
    end
    mag.neg = neg
    return setmetatable(mag, meta)
end

local function to_mag(x)
    if type(x) == "number" then
        if x < 0 then return true, mag_from_number(-x) end
        return false, mag_from_number(x)
    end
    return x.neg, x
end

local function mag_copy(a)
    local r = {}
    for i = 1, #a do r[i] = a[i] end
    return r
end

function M.from_number(x)
    if x < LIMIT and x > -LIMIT then return x end
    if x ~= x or x == huge or x == -huge then error("cannot convert", 2) end
    local neg = x < 0
    return make(neg, mag_from_number(neg and -x or x))
end

function M.to_number(x)
    if type(x) == "number" then return x end
    local n = #x
    local bits = (n - 1) * 24
    local top = x[n]
    local tb = 0
    while top >= 1 do top = top / 2 tb = tb + 1 end
    bits = bits + tb
    if bits <= 72 then
        local v = mag_to_number(x)
        return x.neg and -v or v
    end
    if bits > 1024 then return x.neg and -huge or huge end
    local shift = bits - 55
    local q, r = M.mag_shr(x, shift)
    local v = mag_to_number(q)
    local sticky = #r > 0
    local low = v % 4
    v = v - low
    if low > 2 or (low == 2 and (sticky or v % 8 ~= 0)) then v = v + 4 end
    local result = v * 2 ^ shift
    if result == huge or result ~= result then result = huge end
    return x.neg and -result or result
end

function M.mag_shr(a, bits)
    local limbs = floor(bits / 24)
    local rest = bits - limbs * 24
    local lost = {}
    local r = {}
    for i = 1, limbs do if a[i] ~= 0 then lost[1] = 1 end end
    for i = limbs + 1, #a do r[i - limbs] = a[i] end
    if rest > 0 then
        local d = 2 ^ rest
        local q, rem = mag_divmod_small(r, d)
        if rem ~= 0 then lost[1] = 1 end
        r = q
    end
    return mag_trim(r), lost
end

function M.add(a, b)
    local na, ma = to_mag(a)
    local nb, mb = to_mag(b)
    if na == nb then return make(na, mag_add(ma, mb)) end
    local c = mag_cmp(ma, mb)
    if c == 0 then return 0 end
    if c > 0 then return make(na, mag_sub(ma, mb)) end
    return make(nb, mag_sub(mb, ma))
end

function M.neg(a)
    if type(a) == "number" then return -a end
    return make(not a.neg, mag_copy(a))
end

function M.sub(a, b)
    return M.add(a, M.neg(b))
end

function M.mul(a, b)
    local na, ma = to_mag(a)
    local nb, mb = to_mag(b)
    if #ma == 0 or #mb == 0 then return 0 end
    return make(na ~= nb, mag_mul(ma, mb))
end

function M.divmod(a, b)
    local na, ma = to_mag(a)
    local nb, mb = to_mag(b)
    local q, r = mag_divmod(ma, mb)
    local qv = make(na ~= nb, q)
    local rv = make(na, r)
    if na ~= nb and #r > 0 then
        qv = M.sub(qv, 1)
        rv = M.add(rv, b)
    end
    return qv, rv
end

function M.cmp(a, b)
    local na, ma = to_mag(a)
    local nb, mb = to_mag(b)
    if #ma == 0 and #mb == 0 then return 0 end
    if na ~= nb then return na and -1 or 1 end
    local c = mag_cmp(ma, mb)
    return na and -c or c
end

function M.eq(a, b) return M.cmp(a, b) == 0 end

function M.abs(a)
    if type(a) == "number" then return abs(a) end
    if a.neg then return make(false, mag_copy(a)) end
    return a
end

function M.is_neg(a)
    if type(a) == "number" then return a < 0 end
    return a.neg
end

function M.is_zero(a)
    return a == 0
end

function M.pow(a, e)
    local result = 1
    local base = a
    if type(e) ~= "number" then error("exponent too large", 2) end
    while e > 0 do
        if e % 2 == 1 then result = M.mul(result, base) end
        e = floor(e / 2)
        if e > 0 then base = M.mul(base, base) end
    end
    return result
end

function M.powmod(a, e, m)
    local result = 1
    local _, base = M.divmod(a, m)
    while not (e == 0) do
        local q, r = M.divmod(e, 2)
        if r == 1 then
            local _, t = M.divmod(M.mul(result, base), m)
            result = t
        end
        e = q
        if not (e == 0) then
            local _, t = M.divmod(M.mul(base, base), m)
            base = t
        end
    end
    local _, final = M.divmod(result, m)
    return final
end

function M.bit_length(a)
    local _, ma = to_mag(a)
    local n = #ma
    if n == 0 then return 0 end
    local top, bits = ma[n], 0
    while top >= 1 do top = floor(top / 2) bits = bits + 1 end
    return (n - 1) * 24 + bits
end

local function to_twos(a, n)
    local neg, mag = to_mag(a)
    local r = {}
    for i = 1, n do r[i] = mag[i] or 0 end
    if neg then
        local carry = 1
        for i = 1, n do
            local v = BASE - 1 - r[i] + carry
            if v >= BASE then r[i] = v - BASE carry = 1 else r[i] = v carry = 0 end
        end
    end
    return r, neg
end

local function from_twos(r, neg)
    local n = #r
    if neg then
        local carry = 1
        for i = 1, n do
            local v = BASE - 1 - r[i] + carry
            if v >= BASE then r[i] = v - BASE carry = 1 else r[i] = v carry = 0 end
        end
        return make(true, r)
    end
    return make(false, r)
end

local function limb_count(a)
    if type(a) == "number" then
        local x = a < 0 and -a or a
        local n = 1
        while x >= BASE do x = x / BASE n = n + 1 end
        return n
    end
    return #a
end

local band32, bor32, bxor32 = bit32.band, bit32.bor, bit32.bxor

local function bitop(a, b, op)
    local n = limb_count(a)
    local nb = limb_count(b)
    if nb > n then n = nb end
    n = n + 1
    local ra, na = to_twos(a, n)
    local rb, nb2 = to_twos(b, n)
    local r = {}
    for i = 1, n do r[i] = op(ra[i], rb[i]) end
    local neg
    if op == band32 then neg = na and nb2 elseif op == bor32 then neg = na or nb2 else neg = na ~= nb2 end
    return from_twos(r, neg)
end

function M.band(a, b) return bitop(a, b, band32) end

function M.bor(a, b) return bitop(a, b, bor32) end

function M.bxor(a, b) return bitop(a, b, bxor32) end

function M.invert(a) return M.sub(M.neg(a), 1) end

function M.lshift(a, k)
    local neg, mag = to_mag(a)
    if #mag == 0 then return 0 end
    local limbs = floor(k / 24)
    local bits = k - limbs * 24
    local r = mag_shl_bits(mag, bits)
    r = mag_shl_limbs(r, limbs)
    return make(neg, r)
end

function M.rshift(a, k)
    local neg, mag = to_mag(a)
    local q, lost = M.mag_shr(mag, k)
    local v = make(neg, q)
    if neg and #lost > 0 then v = M.sub(v, 1) end
    return v
end

local DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz"

function M.tostring(a, base)
    base = base or 10
    if type(a) == "number" then
        if base == 10 then return sformat("%d", a) end
        local neg = a < 0
        local x = neg and -a or a
        if x == 0 then return "0" end
        local out, n = {}, 0
        while x > 0 do
            local d = x % base
            n = n + 1
            out[n] = DIGITS:sub(d + 1, d + 1)
            x = (x - d) / base
        end
        local s = concat(out):reverse()
        return neg and "-" .. s or s
    end
    local mag = mag_copy(a)
    local chunk, width = 10000000, 7
    if base ~= 10 then
        chunk, width = base, 1
        local c = base
        while c * base <= BASE do c = c * base width = width + 1 end
        chunk = c
    end
    local parts, n = {}, 0
    local long = #mag > 256
    while #mag > 0 do
        local r
        mag, r = mag_divmod_small(mag, chunk)
        n = n + 1
        if long and n % 64 == 0 then breathe() end
        if base == 10 then
            parts[n] = r
        else
            local s = {}
            for i = width, 1, -1 do
                local d = r % base
                s[i] = DIGITS:sub(d + 1, d + 1)
                r = (r - d) / base
            end
            parts[n] = concat(s)
        end
    end
    local out = {}
    for i = n, 1, -1 do
        local p = parts[i]
        if base == 10 then
            if i == n then out[#out + 1] = sformat("%d", p) else out[#out + 1] = sformat("%07d", p) end
        else
            if i == n then out[#out + 1] = p:gsub("^0+", "") else out[#out + 1] = p end
        end
    end
    local s = concat(out)
    if s == "" then s = "0" end
    return a.neg and "-" .. s or s
end

function M.parse(digits, base)
    local mag = {}
    if base == 10 then
        local len = #digits
        local first = len % 7
        if first == 0 then first = 7 end
        local pos = 1
        local stop = first
        local chunks = 0
        while pos <= len do
            chunks = chunks + 1
            if chunks % 512 == 0 then breathe() end
            local piece = digits:sub(pos, stop)
            if not piece:find("^%d+$") then return nil end
            local v = tonumber(piece)
            local m = 10 ^ (stop - pos + 1)
            mag = mag_mul_small(mag, m, v)
            pos = stop + 1
            stop = pos + 6
        end
        return mag
    end
    for i = 1, #digits do
        if i % 4096 == 0 then breathe() end
        local c = digits:sub(i, i):lower()
        local d = DIGITS:find(c, 1, true)
        if not d or d > base then return nil end
        mag = mag_mul_small(mag, base, d - 1)
    end
    return mag
end

function M.from_digits(neg, digits, base)
    local mag = M.parse(digits, base)
    if not mag then return nil end
    return make(neg, mag)
end

function M.hash(a)
    local neg, mag = to_mag(a)
    local P61 = M.P61
    local h = 0
    for i = #mag, 1, -1 do
        h = M.add(M.mul(h, BASE), mag[i])
        local _, r = M.divmod(h, P61)
        h = r
    end
    if neg then h = M.neg(h) end
    if h == -1 then h = -2 end
    return h
end

M.BASE = BASE
M.make = make
M.to_mag = to_mag
M.mag_cmp = mag_cmp

M.P61 = make(false, mag_sub(mag_mul_small(mag_from_number(2 ^ 48), 8192, 0), { 1 }))

return M
