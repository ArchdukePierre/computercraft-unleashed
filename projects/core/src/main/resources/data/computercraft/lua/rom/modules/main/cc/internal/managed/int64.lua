-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Exact 64-bit integers for the Java and C# runtimes.

A 64-bit value is a plain Lua number while it lies within +/-2^53 (where
doubles are exact), and a box `{ hi, lo }` (hi a signed 32-bit word, lo an
unsigned one) beyond that. Values are always kept in this canonical form, so a
number never equals a box and `==` works on both.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local floor, fmod, type, setmetatable = math.floor, math.fmod, type, setmetatable
local band, bor, bxor, bnot, lshift, rshift, arshift = bit32.band, bit32.bor, bit32.bxor, bit32.bnot, bit32.lshift, bit32.rshift, bit32.arshift
local format, concat = string.format, table.concat

local P32 = 4294967296
local P31 = 2147483648
local P53 = 9007199254740992

local M = {}
local box_mt = {}

local function s32(x)
    if x >= P31 then return x - P32 end
    return x
end

local function make(hi, lo)
    hi = hi % P32
    if hi >= P31 then hi = hi - P32 end
    if hi >= -2097152 and hi < 2097152 or hi == 2097152 and lo == 0 then
        return hi * P32 + lo
    end
    return setmetatable({ hi, lo }, box_mt)
end
M.make = make

local function split(x)
    if type(x) == "number" then
        local hi = floor(x / P32)
        return hi, x - hi * P32
    end
    return x[1], x[2]
end
M.split = split

function M.isbox(x) return type(x) == "table" and getmetatable(x) == box_mt end

local function add(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a + b
        if r > -P53 and r < P53 then return r end
    end
    local ah, al = split(a)
    local bh, bl = split(b)
    local lo = al + bl
    local carry = 0
    if lo >= P32 then lo, carry = lo - P32, 1 end
    return make(ah + bh + carry, lo)
end
M.add = add

local function neg(a)
    if type(a) == "number" then return 0 - a end
    local h, l = a[1], a[2]
    l = P32 - l
    h = -h - 1
    if l == P32 then l, h = 0, h + 1 end
    return make(h, l)
end
M.neg = neg

function M.sub(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a - b
        if r > -P53 and r < P53 then return r end
    end
    return add(a, neg(b))
end

local function limbs(x)
    local h, l = split(x)
    if h < 0 then h = h + P32 end
    local l0 = l % 65536
    local h0 = h % 65536
    return l0, (l - l0) / 65536, h0, (h - h0) / 65536
end

local function from_limbs(c0, c1, c2, c3)
    return make(c3 * 65536 + c2, c1 * 65536 + c0)
end

function M.mul(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a * b
        if r > -P53 and r < P53 then return r + 0 end
    end
    local a0, a1, a2, a3 = limbs(a)
    local b0, b1, b2, b3 = limbs(b)
    local r0 = a0 * b0
    local r1 = a1 * b0 + a0 * b1
    local r2 = a2 * b0 + a1 * b1 + a0 * b2
    local r3 = a3 * b0 + a2 * b1 + a1 * b2 + a0 * b3
    local c0 = r0 % 65536
    r1 = r1 + (r0 - c0) / 65536
    local c1 = r1 % 65536
    r2 = r2 + (r1 - c1) / 65536
    local c2 = r2 % 65536
    r3 = r3 + (r2 - c2) / 65536
    local c3 = r3 % 65536
    return from_limbs(c0, c1, c2, c3)
end

local function ult(ah, al, bh, bl)
    if ah ~= bh then return ah < bh end
    return al < bl
end

local function udivmod(ah, al, bh, bl)
    local qh, ql, rh, rl = 0, 0, 0, 0
    for i = 63, 0, -1 do
        rh = (rh * 2) % P32 + floor(rl / P31)
        rl = (rl * 2) % P32
        local bit
        if i >= 32 then bit = floor(ah / 2 ^ (i - 32)) % 2 else bit = floor(al / 2 ^ i) % 2 end
        rl = rl + bit
        if not ult(rh, rl, bh, bl) then
            rl = rl - bl
            rh = rh - bh
            if rl < 0 then rl, rh = rl + P32, rh - 1 end
            if i >= 32 then qh = qh + 2 ^ (i - 32) else ql = ql + 2 ^ i end
        end
    end
    return qh, ql, rh, rl
end

local function unsigned(x)
    local h, l = split(x)
    if h < 0 then h = h + P32 end
    return h, l
end

local function is_neg(x)
    if type(x) == "number" then return x < 0 end
    return x[1] < 0
end

function M.div(a, b)
    if type(a) == "number" and type(b) == "number" then
        return (a - fmod(a, b)) / b + 0
    end
    local na, nb = is_neg(a), is_neg(b)
    local ah, al = unsigned(na and neg(a) or a)
    local bh, bl = unsigned(nb and neg(b) or b)
    local qh, ql = udivmod(ah, al, bh, bl)
    local q = make(qh, ql)
    if na ~= nb then q = neg(q) end
    return q
end

function M.mod(a, b)
    if type(a) == "number" and type(b) == "number" then
        return fmod(a, b) + 0
    end
    local na, nb = is_neg(a), is_neg(b)
    local ah, al = unsigned(na and neg(a) or a)
    local bh, bl = unsigned(nb and neg(b) or b)
    local _, _, rh, rl = udivmod(ah, al, bh, bl)
    local r = make(rh, rl)
    if na then r = neg(r) end
    return r
end

local function bitop(f, a, b)
    local ah, al = unsigned(a)
    local bh, bl = unsigned(b)
    return make(f(ah, bh), f(al, bl))
end

function M.band(a, b) return bitop(band, a, b) end
function M.bor(a, b) return bitop(bor, a, b) end
function M.bxor(a, b) return bitop(bxor, a, b) end
function M.bnot(a)
    local h, l = unsigned(a)
    return make(bnot(h), bnot(l))
end

function M.shl(a, n)
    n = n % 64
    if n == 0 then return a end
    local h, l = unsigned(a)
    if n >= 32 then
        return make(lshift(l, n - 32), 0)
    end
    return make(bor(lshift(h, n), rshift(l, 32 - n)), lshift(l, n))
end

function M.shr(a, n)
    n = n % 64
    if n == 0 then return a end
    local h, l = unsigned(a)
    if n >= 32 then
        local nh = arshift(h, 31)
        return make(nh, arshift(h, n - 32))
    end
    return make(arshift(h, n), bor(rshift(l, n), lshift(h, 32 - n)))
end

function M.ushr(a, n)
    n = n % 64
    if n == 0 then return a end
    local h, l = unsigned(a)
    if n >= 32 then return make(0, rshift(h, n - 32)) end
    return make(rshift(h, n), bor(rshift(l, n), lshift(h, 32 - n)))
end

function M.toint(a)
    if type(a) == "number" then
        if a >= -P31 and a < P31 then return a + 0 end
        return (a + P31) % P32 - P31
    end
    return s32(a[2])
end

function M.todouble(a)
    if type(a) == "number" then return a end
    return a[1] * P32 + a[2]
end

function M.fromdouble(d)
    if d ~= d then return 0 end
    if d >= 9223372036854775807 then return setmetatable({ 2147483647, 4294967295 }, box_mt) end
    if d <= -9223372036854775808 then return setmetatable({ -2147483648, 0 }, box_mt) end
    if d >= 0 then d = floor(d) else d = -floor(-d) end
    if d > -P53 and d < P53 then return d + 0 end
    local hi = floor(d / P32)
    return make(hi, d - hi * P32)
end

function M.cmp(a, b)
    if type(a) == "number" and type(b) == "number" then
        if a < b then return -1 elseif a > b then return 1 else return 0 end
    end
    local ah, al = split(a)
    local bh, bl = split(b)
    if ah ~= bh then return ah < bh and -1 or 1 end
    if al ~= bl then return al < bl and -1 or 1 end
    return 0
end

local function lt(a, b) return M.cmp(a, b) < 0 end
local function le(a, b) return M.cmp(a, b) <= 0 end

local function udecimal(h, l)
    if h == 0 then return format("%d", l) end
    local c0, c1, c2, c3 = l % 65536, floor(l / 65536), h % 65536, floor(h / 65536)
    local out = {}
    while c0 ~= 0 or c1 ~= 0 or c2 ~= 0 or c3 ~= 0 do
        local r = c3
        c3 = floor(r / 10000)
        r = (r % 10000) * 65536 + c2
        c2 = floor(r / 10000)
        r = (r % 10000) * 65536 + c1
        c1 = floor(r / 10000)
        r = (r % 10000) * 65536 + c0
        c0 = floor(r / 10000)
        r = r % 10000
        out[#out + 1] = r
    end
    local parts = { format("%d", out[#out]) }
    for i = #out - 1, 1, -1 do parts[#parts + 1] = format("%04d", out[i]) end
    return concat(parts)
end

function M.tostring(a)
    if type(a) == "number" then return format("%d", a) end
    if a[1] < 0 then
        if a[1] == -2147483648 and a[2] == 0 then return "-9223372036854775808" end
        local h, l = unsigned(neg(a))
        return "-" .. udecimal(h, l)
    end
    return udecimal(a[1], a[2])
end

function M.tounsigned(a)
    local h, l = unsigned(a)
    return udecimal(h, l)
end

function M.toradix2(a, bits)
    local h, l = unsigned(a)
    if h == 0 and l == 0 then return "0" end
    local digits = "0123456789abcdef"
    local out = {}
    local mask = 2 ^ bits
    local c = { l % 65536, floor(l / 65536), h % 65536, floor(h / 65536) }
    local acc, accbits = 0, 0
    local pos = 1
    local total = 0
    while total < 64 do
        while accbits < bits and pos <= 4 do
            acc = acc + c[pos] * 2 ^ accbits
            accbits = accbits + 16
            pos = pos + 1
        end
        local d = acc % mask
        acc = (acc - d) / mask
        accbits = accbits - bits
        out[#out + 1] = digits:sub(d + 1, d + 1)
        total = total + bits
    end
    local s = concat(out):reverse():gsub("^0+", "")
    if s == "" then s = "0" end
    return s
end

function M.parse(s, radix)
    radix = radix or 10
    local negative = false
    local i = 1
    local c = s:sub(1, 1)
    if c == "-" then negative, i = true, 2 elseif c == "+" then i = 2 end
    if i > #s then return nil end
    local acc = 0
    for j = i, #s do
        local d = tonumber(s:sub(j, j), 36)
        if not d or d >= radix then return nil end
        acc = add(M.mul(acc, radix), -d)
        if not is_neg(acc) and acc ~= 0 then return nil end
    end
    if negative then return acc end
    if acc == -9223372036854775808 or (type(acc) == "table" and acc[1] == -2147483648 and acc[2] == 0) then return nil end
    return neg(acc)
end

function M.ucmp(a, b)
    local ah, al = unsigned(a)
    local bh, bl = unsigned(b)
    if ah ~= bh then return ah < bh and -1 or 1 end
    if al ~= bl then return al < bl and -1 or 1 end
    return 0
end

function M.udiv(a, b)
    local ah, al = unsigned(a)
    local bh, bl = unsigned(b)
    if ah == 0 and bh == 0 then return floor(al / bl) end
    local qh, ql = udivmod(ah, al, bh, bl)
    return make(qh, ql)
end

function M.umod(a, b)
    local ah, al = unsigned(a)
    local bh, bl = unsigned(b)
    if ah == 0 and bh == 0 then return al % bl end
    local _, _, rh, rl = udivmod(ah, al, bh, bl)
    return make(rh, rl)
end

function M.utodouble(a)
    local h, l = unsigned(a)
    return h * P32 + l
end

function M.fromudouble(d)
    d = floor(d)
    if d < P53 then return d + 0 end
    local hi = floor(d / P32)
    return make(hi, d - hi * P32)
end

M.MAX = setmetatable({ 2147483647, 4294967295 }, box_mt)
M.MIN = setmetatable({ -2147483648, 0 }, box_mt)

box_mt.__eq = function(a, b) return a[1] == b[1] and a[2] == b[2] end
box_mt.__lt = lt
box_mt.__le = le
box_mt.__tostring = M.tostring
box_mt.__name = "int64"

box_mt.__add = add
box_mt.__sub = M.sub
box_mt.__mul = M.mul
box_mt.__unm = neg

return M
