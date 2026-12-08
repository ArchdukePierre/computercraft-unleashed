-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Arbitrary precision integers, for Java's BigInteger and BigDecimal and C#'s
BigInteger and decimal.

A number is `{ sign = -1|0|1, [1] = least significant limb, ... }` with limbs in
base 10^7.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local floor, format, concat, tonumber = math.floor, string.format, table.concat, tonumber
local int64 = require "cc.internal.managed.int64"

local BASE = 10000000
local M = {}

local breathe = require("cc.internal.lang_breathe").breathe
local steps = 0
local function count(n)
    steps = steps + n
    if steps > 2048 then
        steps = 0
        breathe()
    end
end

local function trim(a)
    local n = #a
    while n > 0 and a[n] == 0 do
        a[n] = nil
        n = n - 1
    end
    if n == 0 then a.sign = 0 end
    return a
end

local function zero() return { sign = 0 } end
M.zero = zero

function M.fromnumber(v)
    local a = { sign = 0 }
    if v == 0 then return a end
    a.sign = v < 0 and -1 or 1
    if v < 0 then v = -v end
    local i = 1
    while v > 0 do
        local d = v % BASE
        a[i] = d
        v = (v - d) / BASE
        i = i + 1
    end
    return a
end

function M.fromint64(v)
    if type(v) == "number" then return M.fromnumber(v) end
    return M.parse(int64.tostring(v), 10)
end

local function cmp_mag(a, b)
    if #a ~= #b then return #a < #b and -1 or 1 end
    for i = #a, 1, -1 do
        if a[i] ~= b[i] then return a[i] < b[i] and -1 or 1 end
    end
    return 0
end

function M.cmp(a, b)
    if a.sign ~= b.sign then return a.sign < b.sign and -1 or 1 end
    if a.sign == 0 then return 0 end
    local c = cmp_mag(a, b)
    return a.sign > 0 and c or -c
end

local function add_mag(a, b)
    local r = {}
    local carry = 0
    local n = #a > #b and #a or #b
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
    if carry > 0 then r[n + 1] = carry end
    return r
end

local function sub_mag(a, b)
    local r = {}
    local borrow = 0
    for i = 1, #a do
        local s = a[i] - (b[i] or 0) - borrow
        if s < 0 then
            r[i] = s + BASE
            borrow = 1
        else
            r[i] = s
            borrow = 0
        end
    end
    return r
end

function M.add(a, b)
    if a.sign == 0 then return b end
    if b.sign == 0 then return a end
    local r
    if a.sign == b.sign then
        r = add_mag(a, b)
        r.sign = a.sign
    else
        local c = cmp_mag(a, b)
        if c == 0 then return zero() end
        if c > 0 then
            r = sub_mag(a, b)
            r.sign = a.sign
        else
            r = sub_mag(b, a)
            r.sign = b.sign
        end
    end
    return trim(r)
end

function M.neg(a)
    local r = { sign = -a.sign }
    for i = 1, #a do r[i] = a[i] end
    return r
end

function M.abs(a)
    if a.sign >= 0 then return a end
    return M.neg(a)
end

function M.sub(a, b) return M.add(a, M.neg(b)) end

function M.mul(a, b)
    if a.sign == 0 or b.sign == 0 then return zero() end
    local r = {}
    local na, nb = #a, #b
    for i = 1, na + nb do r[i] = 0 end
    for i = 1, na do
        count(nb)
        local ai = a[i]
        if ai ~= 0 then
            local carry = 0
            for j = 1, nb do
                local t = r[i + j - 1] + ai * b[j] + carry
                carry = floor(t / BASE)
                r[i + j - 1] = t - carry * BASE
            end
            local k = i + nb
            while carry > 0 do
                local t = r[k] + carry
                carry = floor(t / BASE)
                r[k] = t - carry * BASE
                k = k + 1
            end
        end
    end
    r.sign = a.sign * b.sign
    return trim(r)
end

local function mul_small(a, m, add)
    local r = {}
    local carry = add or 0
    for i = 1, #a do
        local t = a[i] * m + carry
        carry = floor(t / BASE)
        r[i] = t - carry * BASE
    end
    local i = #a + 1
    while carry > 0 do
        r[i] = carry % BASE
        carry = floor(carry / BASE)
        i = i + 1
    end
    r.sign = 1
    return trim(r)
end

local function div_small(a, d)
    local q = {}
    local rem = 0
    for i = #a, 1, -1 do
        local cur = rem * BASE + a[i]
        local qi = floor(cur / d)
        q[i] = qi
        rem = cur - qi * d
    end
    q.sign = 1
    return trim(q), rem
end
M.divsmall = div_small

function M.divmod(a, b)
    if a.sign == 0 then return zero(), zero() end
    local c = cmp_mag(a, b)
    if c < 0 then return zero(), a end
    local q, r
    if #b == 1 then
        local qm, rem = div_small(a, b[1])
        q = qm
        r = M.fromnumber(rem)
    else
        q = {}
        r = { sign = 0 }
        local nb = #b
        local bm = M.abs(b)
        local bb = b[nb] * BASE + b[nb - 1]
        for i = #a, 1, -1 do
            count(nb + #r)
            table.insert(r, 1, a[i])
            r.sign = 1
            trim(r)
            local qi = 0
            if cmp_mag(r, bm) >= 0 then
                local rr = (r[nb + 1] or 0) * BASE * BASE + (r[nb] or 0) * BASE + (r[nb - 1] or 0)
                local est = floor(rr / bb)
                if est >= BASE then est = BASE - 1 end
                if est < 0 then est = 0 end
                local prod = mul_small(bm, est)
                while est > 0 and cmp_mag(prod, r) > 0 do
                    est = est - 1
                    prod = mul_small(bm, est)
                end
                r = sub_mag(r, prod)
                r.sign = 1
                trim(r)
                while cmp_mag(r, bm) >= 0 do
                    r = sub_mag(r, bm)
                    r.sign = 1
                    trim(r)
                    est = est + 1
                end
                qi = est
            end
            q[i] = qi
        end
        q.sign = 1
        trim(q)
    end
    if q.sign ~= 0 then q.sign = a.sign * b.sign end
    if r.sign ~= 0 then r.sign = a.sign end
    return q, r
end

function M.pow(a, e)
    local result = M.fromnumber(1)
    local base = a
    while e > 0 do
        if e % 2 == 1 then result = M.mul(result, base) end
        e = floor(e / 2)
        if e > 0 then base = M.mul(base, base) end
    end
    return result
end

function M.tostring(a)
    if a.sign == 0 then return "0" end
    count(#a)
    local parts = { format("%d", a[#a]) }
    for i = #a - 1, 1, -1 do parts[#parts + 1] = format("%07d", a[i]) end
    local s = concat(parts)
    if a.sign < 0 then return "-" .. s end
    return s
end

local digits = "0123456789abcdefghijklmnopqrstuvwxyz"

function M.toradix(a, radix)
    if radix == 10 then return M.tostring(a) end
    if a.sign == 0 then return "0" end
    local out = {}
    local m = M.abs(a)
    while m.sign ~= 0 do
        count(#m)
        local q, r = div_small(m, radix)
        out[#out + 1] = digits:sub(r + 1, r + 1)
        m = q
    end
    local s = concat(out):reverse()
    if a.sign < 0 then return "-" .. s end
    return s
end

function M.parse(s, radix)
    radix = radix or 10
    local sign = 1
    local i = 1
    local c = s:sub(1, 1)
    if c == "-" then sign, i = -1, 2 elseif c == "+" then i = 2 end
    if i > #s then return nil end
    local a = { sign = 0 }
    if radix == 10 then
        local body = s:sub(i)
        if not body:match("^%d+$") then return nil end
        local n = 0
        for j = #body, 1, -7 do
            local k = j - 6
            if k < 1 then k = 1 end
            n = n + 1
            a[n] = tonumber(body:sub(k, j))
        end
        a.sign = 1
        trim(a)
    else
        for j = i, #s do
            local d = tonumber(s:sub(j, j), 36)
            if not d or d >= radix then return nil end
            a = mul_small(a.sign == 0 and { sign = 0 } or a, radix, d)
            if a.sign == 0 and d ~= 0 then a = M.fromnumber(d) end
        end
    end
    if a.sign ~= 0 then a.sign = sign end
    return a
end

function M.tonumber(a)
    local v = 0
    for i = #a, 1, -1 do v = v * BASE + a[i] end
    return v * a.sign
end

function M.toint64(a)
    if a.sign == 0 then return 0 end
    local m = M.abs(a)
    local limbs = {}
    for i = 1, 4 do
        local q, r = div_small(m, 65536)
        limbs[i] = r
        m = q
        if m.sign == 0 then
            for k = i + 1, 4 do limbs[k] = 0 end
            break
        end
    end
    local v = int64.make(limbs[4] * 65536 + limbs[3], limbs[2] * 65536 + limbs[1])
    if a.sign < 0 then v = int64.neg(v) end
    return v
end

function M.words(a)
    local m = M.abs(a)
    local words = {}
    while m.sign ~= 0 do
        count(#m)
        local q1, r1 = div_small(m, 65536)
        local q2, r2 = div_small(q1, 65536)
        table.insert(words, 1, r2 * 65536 + r1)
        m = q2
    end
    return words
end

function M.isodd(a) return a.sign ~= 0 and a[1] % 2 == 1 end
function M.iszero(a) return a.sign == 0 end

return M
