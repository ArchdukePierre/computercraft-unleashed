-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The runtime of Rust programs (see the `rust` program). Compiled programs call into this module for anything
that is more than a line of Lua: checked integer arithmetic, formatting, strings, collections, panics.

Values follow the compiler's representation: numbers are Lua numbers, `char`s and strings are Lua strings, `Vec`s
and arrays are tables `{ n = len, ... }`, slices are views `{ t = table, o = offset, n = len }`, `Option` is `nil`
for `None`, `Result` is `{ tag = 0, value }` or `{ tag = 1, error }`, and a mutable reference to a value that is not
a table is a place `{ table, key }`.

@local
]]

local rt = {}

local type, tostring, tonumber, select, error, xpcall, getmetatable, setmetatable, pairs =
    type, tostring, tonumber, select, error, xpcall, getmetatable, setmetatable, pairs
local floor, huge, fmod, abs = math.floor, math.huge, math.fmod, math.abs
local sfmt, sbyte = string.format, string.byte

local NEG_ZERO = -1 / huge

local priv = {}
rt._priv = priv

local Panic, Exit = {}, {}

local function panic(msg, loc)
    error(setmetatable({ msg = tostring(msg), loc = loc }, Panic), 0)
end
rt.panic = panic
priv.panic = panic

local ebuf = ""

function rt.eprint(s)
    ebuf = ebuf .. s
    while true do
        local i = ebuf:find("\n", 1, true)
        if not i then break end
        printError(ebuf:sub(1, i - 1))
        ebuf = ebuf:sub(i + 1)
    end
end

function rt.eprintln(s) rt.eprint(s .. "\n") end

function rt.println(s) print(s) end

function rt.print(s)
    if s ~= "" then write(s) end
end

local function flush()
    if ebuf ~= "" then
        printError(ebuf)
        ebuf = ""
    end
end

function rt.run(main, lines, file, ...)
    rt.args = { n = select("#", ...) + 1, file, ... }
    for i = 2, rt.args.n do rt.args[i] = tostring(rt.args[i]) end

    local map = {}
    for n in lines:gmatch("[^,]+") do map[#map + 1] = tonumber(n) end
    local getinfo = type(debug) == "table" and debug.getinfo
    local source = getinfo and getinfo(main, "S").source

    local function user_line()
        if not getinfo then return nil end
        for level = 3, 400 do
            local info = getinfo(level, "Sl")
            if not info then break end
            if info.source == source and (info.currentline or 0) > 0 then
                local line = map[info.currentline]
                if line and line > 0 then return line end
            end
        end
        return nil
    end

    local function handler(err)
        local mt = getmetatable(err)
        if mt == Exit then return err end
        if mt == Panic then
            if not err.loc then
                local line = user_line()
                err.loc = line and tostring(line)
            end
            return err
        end
        local line = user_line()
        return setmetatable({ msg = tostring(err), loc = line and tostring(line), lua = true }, Panic)
    end

    local ok, err = xpcall(main, handler)
    flush()
    if ok then return 0 end
    if getmetatable(err) == Exit then return err.code end
    local msg = err.msg
    if err.lua then
        if msg:find("stack overflow", 1, true) or msg:find("StackOverflow", 1, true) then
            printError("")
            printError("thread 'main' has overflowed its stack")
            printError("fatal runtime error: stack overflow")
            return 134
        elseif msg:find("Too long without yielding", 1, true) or msg:find("Terminated", 1, true) then
            printError(msg)
            return 130
        end
        msg = "internal error: " .. msg
    end
    printError(("thread 'main' panicked at %s:%s:"):format(file, err.loc or "?"))
    printError(msg)
    return 101
end

rt.yield = require "cc.internal.lang_breathe".breathe

function rt.process_exit(code)
    flush()
    error(setmetatable({ code = code }, Exit), 0)
end

function rt.process_abort() rt.process_exit(134) end

local KIND = {
    i8 = { -128, 128, 8, true }, i16 = { -32768, 32768, 16, true }, i32 = { -2147483648, 2147483648, 32, true },
    i64 = { -2 ^ 63, 2 ^ 63, 64, true }, isize = { -2 ^ 63, 2 ^ 63, 64, true }, i128 = { -2 ^ 127, 2 ^ 127, 128, true },
    u8 = { 0, 256, 8, false }, u16 = { 0, 65536, 16, false }, u32 = { 0, 4294967296, 32, false },
    u64 = { 0, 2 ^ 64, 64, false }, usize = { 0, 2 ^ 64, 64, false }, u128 = { 0, 2 ^ 128, 128, false },
}
priv.KIND = KIND

local function kind_of(name) return KIND[name] or KIND.i64 end
priv.kind_of = kind_of

local function istr(v)
    if v == 0 then return "0" end
    if v ~= v then return "NaN" end
    if v == huge then return "inf" elseif v == -huge then return "-inf" end
    if abs(v) < 2 ^ 53 then return sfmt("%d", v) end
    return priv.exact_integer(v)
end
priv.istr = istr

local function wrap(v, kind)
    local k = KIND[kind] or KIND.i64
    local lo, hi = k[1], k[2]
    if v >= lo and v < hi then
        if v == 0 then return 0 end
        return v
    end
    local span = hi - lo
    local m = (v - lo) % span + lo
    if m == 0 then return 0 end
    return m
end
priv.wrap = wrap

function rt.ck(v, lo, hi, op)
    if v < lo or v > hi then panic("attempt to " .. op .. " with overflow") end
    if v == 0 then return 0 end
    return v
end

function rt.ck64(v, op)
    if v >= 9223372036854775808 or v < -9223372036854775808 then panic("attempt to " .. op .. " with overflow") end
    if v == 0 then return 0 end
    return v
end

function rt.cku(v, op)
    if v < 0 or v >= 18446744073709551616 then panic("attempt to " .. op .. " with overflow") end
    if v == 0 then return 0 end
    return v
end

local function trunc_div(a, b)
    local q = (a - fmod(a, b)) / b
    if q == 0 then return 0 end
    return q
end

function rt.idiv(a, b, kind)
    if b == 0 then panic("attempt to divide by zero") end
    local q = trunc_div(a, b)
    local k = kind_of(kind)
    if q >= k[2] then panic("attempt to divide with overflow") end
    return q
end

function rt.irem(a, b, kind)
    if b == 0 then panic("attempt to calculate the remainder with a divisor of zero") end
    local k = kind_of(kind)
    if k[4] and b == -1 and a == k[1] then panic("attempt to calculate the remainder with overflow") end
    local r = fmod(a, b)
    if r == 0 then return 0 end
    return r
end

local P32 = 4294967296
local bit32 = bit32

local function split64(v)
    return floor(v / P32) % P32, v % P32
end

local function join64(h, l, signed)
    if signed and h >= 2147483648 then return (h - P32) * P32 + l end
    return h * P32 + l
end

local function bitop(op, a, b, kind)
    local k = kind_of(kind)
    if k[3] <= 32 then return wrap(op(a % P32, b % P32), kind) end
    local ah, al = split64(a)
    local bh, bl = split64(b)
    return join64(op(ah, bh), op(al, bl), k[4])
end

function rt.band(a, b, kind) return bitop(bit32.band, a, b, kind) end
function rt.bor(a, b, kind) return bitop(bit32.bor, a, b, kind) end
function rt.bxor(a, b, kind) return bitop(bit32.bxor, a, b, kind) end

function rt.bnot(v, kind)
    local k = kind_of(kind)
    if k[4] then return -v - 1 end
    return (k[2] - 1) - v
end

function rt.shl(a, n, kind)
    local k = kind_of(kind)
    if n < 0 or n >= k[3] then panic("attempt to shift left with overflow") end
    return wrap(a * 2 ^ n, kind)
end

function rt.shr(a, n, kind)
    local k = kind_of(kind)
    if n < 0 or n >= k[3] then panic("attempt to shift right with overflow") end
    local r = floor(a / 2 ^ n)
    if r == 0 then return 0 end
    return r
end

function rt.cast_int(v, kind) return wrap(v, kind) end

function rt.f2i(v, kind)
    if v ~= v then return 0 end
    local k = kind_of(kind)
    if v <= k[1] then return k[1] end
    if v >= k[2] then return k[2] - 1 end
    local r = v >= 0 and floor(v) or -floor(-v)
    if r == 0 then return 0 end
    return r
end

function rt.int_try_from(v, kind)
    local k = kind_of(kind)
    if v >= k[1] and v < k[2] then return { tag = 0, v } end
    return { tag = 1, {} }
end

local function mul32(a, b)
    local ah, al = floor(a / 65536), a % 65536
    return ((ah * b % 65536) * 65536 + al * b) % P32
end

local function in_range(v, k) return v >= k[1] and v < k[2] end

local function wrapping_mul(a, b, kind)
    local k = kind_of(kind)
    if k[3] <= 32 then return wrap(mul32(a % P32, b % P32), kind) end
    return wrap(a * b, kind)
end

local function checked_op(op, a, b, kind)
    local k = kind_of(kind)
    local v
    if op == "add" then v = a + b
    elseif op == "sub" then v = a - b
    elseif op == "mul" then v = a * b
    elseif op == "div" then
        if b == 0 then return nil end
        v = trunc_div(a, b)
    elseif op == "rem" then
        if b == 0 or (k[4] and b == -1 and a == k[1]) then return nil end
        v = fmod(a, b)
    end
    if not in_range(v, k) then return nil end
    if v == 0 then return 0 end
    return v
end

function rt.int_checked_add(a, b, kind) return checked_op("add", a, b, kind) end
function rt.int_checked_sub(a, b, kind) return checked_op("sub", a, b, kind) end
function rt.int_checked_mul(a, b, kind) return checked_op("mul", a, b, kind) end
function rt.int_checked_div(a, b, kind) return checked_op("div", a, b, kind) end
function rt.int_checked_rem(a, b, kind) return checked_op("rem", a, b, kind) end

function rt.int_checked_neg(a, kind)
    local k = kind_of(kind)
    local v = -a
    if not in_range(v, k) then return nil end
    if v == 0 then return 0 end
    return v
end

function rt.int_checked_abs(a, kind)
    if a < 0 then return rt.int_checked_neg(a, kind) end
    return a
end

local function pow_steps(base, exp, mul)
    if exp == 0 then return 1 end
    local acc = 1
    while true do
        if exp % 2 == 1 then
            acc = mul(acc, base)
            if acc == nil then return nil end
            if exp == 1 then return acc end
        end
        exp = floor(exp / 2)
        base = mul(base, base)
        if base == nil then return nil end
    end
end

function rt.int_pow(base, exp, kind)
    local k = kind_of(kind)
    return pow_steps(base, exp, function(x, y)
        local v = x * y
        if not in_range(v, k) then panic("attempt to multiply with overflow") end
        return v
    end)
end

function rt.int_checked_pow(base, exp, kind)
    return pow_steps(base, exp, function(x, y) return checked_op("mul", x, y, kind) end)
end

function rt.int_wrapping_pow(base, exp, kind)
    return pow_steps(base, exp, function(x, y) return wrapping_mul(x, y, kind) end)
end

function rt.int_saturating_pow(base, exp, kind)
    local k = kind_of(kind)
    local v = rt.int_checked_pow(base, exp, kind)
    if v ~= nil then return v end
    if base < 0 and exp % 2 == 1 then return k[1] end
    return k[2] - 1
end

function rt.int_wrapping_add(a, b, kind) return wrap(a + b, kind) end
function rt.int_wrapping_sub(a, b, kind) return wrap(a - b, kind) end
function rt.int_wrapping_mul(a, b, kind) return wrapping_mul(a, b, kind) end
function rt.int_wrapping_neg(a, kind) return wrap(-a, kind) end

function rt.int_wrapping_div(a, b, kind)
    if b == 0 then panic("attempt to divide by zero") end
    return wrap(trunc_div(a, b), kind)
end

function rt.int_wrapping_rem(a, b, kind)
    if b == 0 then panic("attempt to calculate the remainder with a divisor of zero") end
    local k = kind_of(kind)
    if k[4] and b == -1 then return 0 end
    local r = fmod(a, b)
    if r == 0 then return 0 end
    return r
end

local function saturate(v, kind)
    local k = kind_of(kind)
    if v < k[1] then return k[1] end
    if v >= k[2] then return k[2] - 1 end
    if v == 0 then return 0 end
    return v
end

function rt.int_saturating_add(a, b, kind) return saturate(a + b, kind) end
function rt.int_saturating_sub(a, b, kind) return saturate(a - b, kind) end
function rt.int_saturating_mul(a, b, kind) return saturate(a * b, kind) end

function rt.int_overflowing_add(a, b, kind)
    local v = a + b
    return { wrap(v, kind), not in_range(v, kind_of(kind)) }
end

function rt.int_overflowing_sub(a, b, kind)
    local v = a - b
    return { wrap(v, kind), not in_range(v, kind_of(kind)) }
end

function rt.int_overflowing_mul(a, b, kind)
    local v = a * b
    return { wrapping_mul(a, b, kind), not in_range(v, kind_of(kind)) }
end

function rt.int_rem_euclid(a, b, kind)
    if b == 0 then panic("attempt to calculate the remainder with a divisor of zero") end
    local r = fmod(a, b)
    if r < 0 then r = r + abs(b) end
    if r == 0 then return 0 end
    return r
end

function rt.int_div_euclid(a, b, kind)
    if b == 0 then panic("attempt to divide by zero") end
    local q = trunc_div(a, b)
    if fmod(a, b) < 0 then
        if b > 0 then q = q - 1 else q = q + 1 end
    end
    local k = kind_of(kind)
    if not in_range(q, k) then panic("attempt to divide with overflow") end
    if q == 0 then return 0 end
    return q
end

function rt.int_abs_diff(a, b) return abs(a - b) end

function rt.int_abs(a, kind)
    local k = kind_of(kind)
    if a == k[1] and k[4] then panic("attempt to negate with overflow") end
    return abs(a)
end

function rt.int_unsigned_abs(a) return abs(a) end

function rt.int_signum(a)
    if a > 0 then return 1 elseif a < 0 then return -1 end
    return 0
end

local function ubits(v, kind)
    local k = kind_of(kind)
    if v < 0 then return v + 2 ^ k[3], k[3] end
    return v, k[3]
end

function rt.int_count_ones(v, kind)
    local u, bits = ubits(v, kind)
    local n = 0
    for _ = 1, bits do
        if u == 0 then break end
        local b = u % 2
        n = n + b
        u = (u - b) / 2
    end
    return n
end

function rt.int_count_zeros(v, kind)
    local _, bits = ubits(v, kind)
    return bits - rt.int_count_ones(v, kind)
end

function rt.int_leading_zeros(v, kind)
    local u, bits = ubits(v, kind)
    local n = 0
    local top = 2 ^ (bits - 1)
    while n < bits and u < top do
        n = n + 1
        u = u * 2
    end
    return n
end

function rt.int_trailing_zeros(v, kind)
    local u, bits = ubits(v, kind)
    if u == 0 then return bits end
    local n = 0
    while u % 2 == 0 do
        n = n + 1
        u = u / 2
    end
    return n
end

local function rotate(v, n, kind, left)
    local u, bits = ubits(v, kind)
    n = n % bits
    if not left then n = (bits - n) % bits end
    local span = 2 ^ bits
    local r = (u * 2 ^ n) % span + floor(u / 2 ^ (bits - n))
    return wrap(r, kind)
end

function rt.int_rotate_left(v, n, kind) return rotate(v, n, kind, true) end
function rt.int_rotate_right(v, n, kind) return rotate(v, n, kind, false) end

function rt.int_isqrt(v)
    if v < 0 then panic("argument of integer square root cannot be negative") end
    local r = floor(math.sqrt(v))
    while r * r > v do r = r - 1 end
    while (r + 1) * (r + 1) <= v do r = r + 1 end
    return r
end

function rt.int_ilog(v, base)
    if v <= 0 then panic("argument of integer logarithm must be positive") end
    if base < 2 then panic("base of integer logarithm must be at least 2") end
    local n, p = 0, base
    while p <= v do
        n = n + 1
        p = p * base
    end
    return n
end

function rt.int_ilog2(v) return rt.int_ilog(v, 2) end
function rt.int_ilog10(v) return rt.int_ilog(v, 10) end

function rt.int_is_power_of_two(v)
    if v <= 0 then return false end
    while v % 2 == 0 do v = v / 2 end
    return v == 1
end

function rt.int_next_power_of_two(v, kind)
    local p = 1
    while p < v do p = p * 2 end
    local k = kind_of(kind)
    if p >= k[2] then panic("attempt to add with overflow") end
    return p
end

function rt.int_midpoint(a, b)
    local s = a + b
    return floor(s / 2)
end

function rt.int_to_le_bytes(v, kind)
    local u, bits = ubits(v, kind)
    local out = { n = bits / 8 }
    for i = 1, out.n do
        local b = u % 256
        out[i] = b
        u = (u - b) / 256
    end
    return out
end

function rt.int_from_str_radix(s, radix, kind)
    local k = kind_of(kind)
    local function err(e) return { tag = 1, { kind = e } } end
    if radix < 2 or radix > 36 then panic("from_str_radix_int: must lie in the range `[2, 36]`") end
    if s == "" then return err(0) end
    local i, neg = 1, false
    local c = sbyte(s, 1)
    if c == 43 then
        i = 2
    elseif c == 45 then
        if not k[4] then return err(1) end
        neg, i = true, 2
    end
    if i > #s then return err(1) end
    local v = 0
    for j = i, #s do
        local ch = sbyte(s, j)
        local d
        if ch >= 48 and ch <= 57 then d = ch - 48
        elseif ch >= 97 and ch <= 122 then d = ch - 87
        elseif ch >= 65 and ch <= 90 then d = ch - 55
        else return err(1) end
        if d >= radix then return err(1) end
        v = v * radix + (neg and -d or d)
        if v >= k[2] then return err(2) end
        if v < k[1] then return err(3) end
    end
    if v == 0 then v = 0 end
    return { tag = 0, v }
end

local LIMIT_TEXT = {
    i64 = { "9223372036854775807", "9223372036854775808" }, isize = { "9223372036854775807", "9223372036854775808" },
    u64 = { "18446744073709551615" }, usize = { "18446744073709551615" },
    i128 = { "170141183460469231731687303715884105727", "170141183460469231731687303715884105728" },
    u128 = { "340282366920938463463374607431768211455" },
}

local function over_limit(digits, limit)
    digits = digits:gsub("^0+", "")
    if #digits ~= #limit then return #digits > #limit end
    return digits > limit
end

function rt.parse_int(s, kind)
    local k = kind_of(kind)
    local function err(e) return { tag = 1, { kind = e } } end
    if s == "" then return err(0) end
    local sign = s:sub(1, 1)
    local digits = s
    local neg = false
    if sign == "+" then
        digits = s:sub(2)
    elseif sign == "-" then
        if not k[4] then return err(1) end
        neg, digits = true, s:sub(2)
    end
    if digits == "" or digits:find("[^0-9]") then return err(1) end
    local limits = LIMIT_TEXT[kind]
    if limits then
        if neg and over_limit(digits, limits[2]) then return err(3) end
        if not neg and over_limit(digits, limits[1]) then return err(2) end
        local v = tonumber(digits)
        if neg then v = -v end
        if v == 0 then v = 0 end
        return { tag = 0, v }
    end
    local v = tonumber(digits)
    if neg then v = -v end
    if v >= k[2] then return err(2) end
    if v < k[1] then return err(3) end
    if v == 0 then v = 0 end
    return { tag = 0, v }
end

function rt.step_between(a, b) return b - a end

local frexp = math.frexp or function(v)
    if v == 0 or v ~= v or v == huge or v == -huge then return v, 0 end
    local e = floor(math.log(abs(v)) / math.log(2)) + 1
    local m = v / 2 ^ e
    while abs(m) >= 1 do m, e = m / 2, e + 1 end
    while abs(m) < 0.5 do m, e = m * 2, e - 1 end
    return m, e
end
priv.frexp = frexp

local F32_MAX = 3.4028234663852886e38

local function f32(v)
    if v ~= v or v == 0 or v == huge or v == -huge then return v end
    local m, e = frexp(v)
    local bits = 24
    if e < -125 then bits = 24 - (-125 - e) end
    if bits <= 0 then
        if bits == 0 and abs(m) > 0.5 then return (v > 0 and 1 or -1) * 2 ^ -149 end
        return v > 0 and 0 or NEG_ZERO
    end
    local scale = 2 ^ bits
    local x = m * scale
    local r = floor(x)
    local d = x - r
    if d > 0.5 or (d == 0.5 and r % 2 == 1) then r = r + 1 end
    local result = r * 2 ^ (e - bits)
    if result > F32_MAX then return huge elseif result < -F32_MAX then return -huge end
    return result
end
rt.f32 = f32
priv.f32 = f32

function rt.float_abs(x) return abs(x) end
function rt.float_sqrt(x) if x < 0 then return 0 / 0 end return math.sqrt(x) end

function rt.float_cbrt(x)
    if x == 0 or x ~= x or x == huge or x == -huge then return x end
    local y = abs(x) ^ (1 / 3)
    y = y - (y * y * y - abs(x)) / (3 * y * y)
    local r = floor(y + 0.5)
    if r * r * r == abs(x) then y = r end
    return x < 0 and -y or y
end

function rt.float_powi(x, n)
    local recip = n < 0
    n = abs(n)
    local r = 1
    while true do
        if n % 2 == 1 then r = r * x end
        n = floor(n / 2)
        if n == 0 then break end
        x = x * x
    end
    if recip then return 1 / r end
    return r
end

function rt.float_powf(x, y) return x ^ y end
function rt.float_exp(x) return math.exp(x) end
function rt.float_exp2(x) return 2 ^ x end

function rt.float_exp_m1(x)
    if abs(x) < 1e-5 then return x + x * x / 2 + x * x * x / 6 end
    return math.exp(x) - 1
end

function rt.float_ln(x)
    if x < 0 then return 0 / 0 end
    return math.log(x)
end

function rt.float_ln_1p(x)
    if abs(x) < 1e-4 then return x - x * x / 2 + x * x * x / 3 end
    return math.log(1 + x)
end

local function log_base(x, base)
    if x < 0 then return 0 / 0 end
    if x == 0 then return -huge end
    local r = math.log(x) / math.log(base)
    local n = floor(r + 0.5)
    if base ^ n == x then return n end
    return r
end

function rt.float_log(x, base) return log_base(x, base) end
function rt.float_log10(x)
    if math.log10 and x > 0 then
        local r = math.log10(x)
        local n = floor(r + 0.5)
        if 10 ^ n == x then return n end
        return r
    end
    return log_base(x, 10)
end
function rt.float_log2(x)
    if x > 0 and x < huge then
        local m, e = frexp(x)
        if m == 0.5 then return e - 1 end
    end
    return log_base(x, 2)
end

function rt.float_sin(x) return math.sin(x) end
function rt.float_cos(x) return math.cos(x) end
function rt.float_tan(x) return math.tan(x) end
function rt.float_asin(x) return math.asin(x) end
function rt.float_acos(x) return math.acos(x) end
function rt.float_atan(x) return math.atan(x) end
function rt.float_atan2(y, x)
    if math.atan2 then return math.atan2(y, x) end
    return math.atan(y, x)
end

function rt.float_sinh(x)
    if math.sinh then return math.sinh(x) end
    return (math.exp(x) - math.exp(-x)) / 2
end
function rt.float_cosh(x)
    if math.cosh then return math.cosh(x) end
    return (math.exp(x) + math.exp(-x)) / 2
end
function rt.float_tanh(x)
    if math.tanh then return math.tanh(x) end
    if x > 20 then return 1 elseif x < -20 then return -1 end
    local a, b = math.exp(x), math.exp(-x)
    return (a - b) / (a + b)
end

local function keep_sign(r, x)
    if r == 0 and (x < 0 or 1 / x < 0) then return NEG_ZERO end
    return r
end

function rt.float_floor(x) return keep_sign(floor(x), x) end
function rt.float_ceil(x) return keep_sign(math.ceil(x), x) end

function rt.float_trunc(x)
    if x ~= x or x == huge or x == -huge then return x end
    return keep_sign(x >= 0 and floor(x) or -floor(-x), x)
end

function rt.float_round(x)
    if x ~= x or x == huge or x == -huge then return x end
    local a = abs(x)
    local r = floor(a)
    if a - r >= 0.5 then r = r + 1 end
    return keep_sign(x < 0 and -r or r, x)
end

function rt.float_round_ties_even(x)
    if x ~= x or x == huge or x == -huge then return x end
    local a = abs(x)
    local r = floor(a)
    local d = a - r
    if d > 0.5 or (d == 0.5 and r % 2 == 1) then r = r + 1 end
    return keep_sign(x < 0 and -r or r, x)
end

function rt.float_fract(x) return x - rt.float_trunc(x) end

function rt.float_signum(x)
    if x ~= x then return x end
    if x > 0 or (x == 0 and 1 / x > 0) then return 1 end
    return -1
end

function rt.float_is_nan(x) return x ~= x end
function rt.float_is_infinite(x) return x == huge or x == -huge end
function rt.float_is_finite(x) return x == x and x ~= huge and x ~= -huge end
function rt.float_is_normal(x) return x == x and x ~= huge and x ~= -huge and abs(x) >= 2.2250738585072014e-308 end
function rt.float_is_sign_negative(x) return x < 0 or (x == 0 and 1 / x < 0) end

function rt.float_min(a, b)
    if a ~= a then return b end
    if b ~= b then return a end
    if b < a then return b end
    return a
end

function rt.float_max(a, b)
    if a ~= a then return b end
    if b ~= b then return a end
    if b > a then return b end
    return a
end

function rt.float_hypot(x, y)
    x, y = abs(x), abs(y)
    if x == huge or y == huge then return huge end
    local m = x > y and x or y
    if m == 0 then return 0 end
    local a, b = x / m, y / m
    return m * math.sqrt(a * a + b * b)
end

local function total_key(x)
    if x ~= x then return huge, 1 end
    if x == 0 then return 0, 1 / x > 0 and 1 or -1 end
    return x, 0
end

function rt.float_total_cmp(a, b)
    local ka, sa = total_key(a)
    local kb, sb = total_key(b)
    if ka < kb then return -1 elseif ka > kb then return 1 end
    if sa < sb then return -1 elseif sa > sb then return 1 end
    return 0
end

function rt.float_rem_euclid(x, y)
    local r = fmod(x, y)
    if r < 0 then r = r + abs(y) end
    return r
end

function rt.float_div_euclid(x, y)
    local q = rt.float_trunc(x / y)
    if fmod(x, y) < 0 then
        if y > 0 then q = q - 1 else q = q + 1 end
    end
    return q
end

function rt.float_copysign(x, s)
    local neg = s < 0 or (s == 0 and 1 / s < 0)
    if neg then return -abs(x) end
    return abs(x)
end

function rt.float_to_bits(x)
    if x ~= x then return 9221120237041090560 end
    local sign = (x < 0 or (x == 0 and 1 / x < 0)) and 2 ^ 63 or 0
    x = abs(x)
    if x == huge then return sign + 9218868437227405312 end
    if x == 0 then return sign end
    local m, e = frexp(x)
    local exp = e + 1022
    local frac
    if exp <= 0 then
        frac = x / 2 ^ -1074
        exp = 0
    else
        frac = (m * 2 - 1) * 2 ^ 52
    end
    return sign + exp * 2 ^ 52 + frac
end

function rt.parse_float(s, is_f32)
    local function err(e) return { tag = 1, { kind = e } } end
    if s == "" then return err(0) end
    local sign, body = s:match("^([+-]?)(.*)$")
    local lower = body:lower()
    local v
    if lower == "inf" or lower == "infinity" then
        v = huge
    elseif lower == "nan" then
        v = 0 / 0
    elseif body:find("^%d+%.?%d*$") or body:find("^%.%d+$") or body:find("^%d+%.?%d*[eE][+-]?%d+$") or body:find("^%.%d+[eE][+-]?%d+$") then
        v = tonumber(body)
    else
        return err(1)
    end
    if v == nil then return err(1) end
    if sign == "-" then v = -v end
    if is_f32 then v = f32(v) end
    return { tag = 0, v }
end

local function cmp(a, b)
    if a == b then return 0 end
    if type(a) == "boolean" then return a and 1 or -1 end
    if a < b then return -1 end
    return 1
end
rt.cmp = cmp
priv.cmp = cmp

function rt.partial_cmp(a, b)
    if a ~= a or b ~= b then return nil end
    return cmp(a, b)
end

function rt.bool_cmp(a, b, op)
    local x, y = a and 1 or 0, b and 1 or 0
    if op == "<" then return x < y elseif op == "<=" then return x <= y elseif op == ">" then return x > y end
    return x >= y
end

function rt.max(a, b)
    if cmp(b, a) < 0 then return a end
    return b
end

function rt.min(a, b)
    if cmp(b, a) < 0 then return b end
    return a
end

function rt.clamp(v, lo, hi)
    if cmp(lo, hi) > 0 then panic("assertion failed: min <= max") end
    if cmp(v, lo) < 0 then return lo end
    if cmp(v, hi) > 0 then return hi end
    return v
end

local function deep_eq(a, b)
    if a == b then return true end
    if type(a) ~= "table" or type(b) ~= "table" then return false end
    for k, v in pairs(a) do
        if not deep_eq(v, b[k]) then return false end
    end
    for k in pairs(b) do
        if a[k] == nil then return false end
    end
    return true
end
rt.deep_eq = deep_eq

function rt.identity(x) return x end

function rt.copy(t)
    local r = {}
    for k, v in pairs(t) do r[k] = v end
    return r
end

local function contents(t)
    local c = {}
    for k, v in pairs(t) do c[k] = v end
    return c
end

local function fill(t, c)
    for k in pairs(t) do t[k] = nil end
    for k, v in pairs(c) do t[k] = v end
end

function rt.replace(dst, src)
    if dst ~= src then fill(dst, contents(src)) end
end

function rt.swap_tables(a, b)
    if a == b then return end
    local ca, cb = contents(a), contents(b)
    fill(a, cb)
    fill(b, ca)
end

function rt.replace_table(dst, src)
    local old = contents(dst)
    fill(dst, contents(src))
    return old
end

function rt.swap_refs(a, b)
    local v = a[1][a[2]]
    a[1][a[2]] = b[1][b[2]]
    b[1][b[2]] = v
end

function rt.replace_ref(r, v)
    local old = r[1][r[2]]
    r[1][r[2]] = v
    return old
end

function rt.get(r) return r[1][r[2]] end

function rt.ok_unit() return { tag = 0 } end

function rt.rc_dyn(rc, vt) return { { d = rc[1], vt = vt }, rc[2], rc[3] } end

function rt.rc_weak_count(rc) return rc[3] end
function rt.rc_ptr_eq(a, b) return rawequal(a, b) end

function rt.rc_downgrade(rc)
    rc[3] = rc[3] + 1
    return { rc }
end

function rt.rc_try_unwrap(rc)
    if rc[2] == 1 then
        rc[2] = 0
        return { tag = 0, rc[1] }
    end
    return { tag = 1, rc }
end

function rt.rc_get_mut(rc, is_table)
    if rc[2] ~= 1 or rc[3] ~= 0 then return nil end
    if is_table then return rc[1] end
    return { rc, 1 }
end

function rt.rc_make_mut(place, clone, is_table)
    local rc = place[1][place[2]]
    if rc[2] ~= 1 then
        rc[2] = rc[2] - 1
        rc = { clone(rc[1]), 1, 0 }
        place[1][place[2]] = rc
    end
    if is_table then return rc[1] end
    return { rc, 1 }
end

function rt.rc_drop(place)
    local rc = place[1] and place[1][place[2]] or place
    if type(rc) == "table" and rc[2] then rc[2] = rc[2] - 1 end
end

function rt.weak_new() return {} end

function rt.weak_upgrade(w)
    local rc = w[1]
    if rc == nil or rc[2] <= 0 then return nil end
    rc[2] = rc[2] + 1
    return rc
end

function rt.weak_clone(w)
    if w[1] then w[1][3] = w[1][3] + 1 end
    return { w[1] }
end

function rt.weak_strong_count(w)
    if w[1] == nil then return 0 end
    return w[1][2]
end

local function io_error(kind, message) return { tag = 1, { kind = kind, message = message } } end
local NOT_FOUND = "No such file or directory (os error 2)"

function rt.io_read_line(_, buf)
    local line = read and read()
    if line == nil then return { tag = 0, 0 } end
    line = line .. "\n"
    buf[1][buf[2]] = buf[1][buf[2]] .. line
    return { tag = 0, #line }
end

function rt.io_write_stdout(_, s)
    rt.print(s)
    return { tag = 0 }
end

function rt.io_write_stderr(_, s)
    rt.eprint(s)
    return { tag = 0 }
end

rt.io_write_stdout_fmt = rt.io_write_stdout
rt.io_write_stderr_fmt = rt.io_write_stderr

local function resolve(path)
    if type(shell) == "table" and shell.resolve then return shell.resolve(path) end
    return path
end

function rt.fs_read_to_string(path)
    if type(fs) ~= "table" then return io_error(0, NOT_FOUND) end
    local p = resolve(path)
    if not fs.exists(p) or fs.isDir(p) then return io_error(0, NOT_FOUND) end
    local h = fs.open(p, "r")
    if not h then return io_error(1, "Permission denied (os error 13)") end
    local data = h.readAll() or ""
    h.close()
    return { tag = 0, data }
end

function rt.fs_write(path, contents_)
    if type(fs) ~= "table" then return io_error(1, "Permission denied (os error 13)") end
    local h, err = fs.open(resolve(path), "w")
    if not h then return io_error(1, tostring(err)) end
    h.write(contents_)
    h.close()
    return { tag = 0 }
end

function rt.fs_exists(path)
    return type(fs) == "table" and fs.exists(resolve(path))
end

function rt.fs_remove_file(path)
    if not rt.fs_exists(path) then return io_error(0, NOT_FOUND) end
    local ok, err = pcall(fs.delete, resolve(path))
    if not ok then return io_error(1, tostring(err)) end
    return { tag = 0 }
end

function rt.fs_create_dir(path)
    if type(fs) ~= "table" then return io_error(1, "Permission denied (os error 13)") end
    local ok, err = pcall(fs.makeDir, resolve(path))
    if not ok then return io_error(1, tostring(err)) end
    return { tag = 0 }
end

function rt.env_args()
    local args = rt.args or { n = 1, "main" }
    local v = { n = args.n }
    for i = 1, args.n do v[i] = args[i] end
    return { v = v, i = 0, j = v.n }
end

local function now_millis(kind)
    if type(os.epoch) == "function" then
        local ok, ms = pcall(os.epoch, kind)
        if ok and type(ms) == "number" then return ms end
    end
    if type(os.clock) == "function" then
        local ok, seconds = pcall(os.clock)
        if ok and type(seconds) == "number" then return floor(seconds * 1000) end
    end
    return 0
end

function rt.instant_now() return { millis = now_millis("utc") } end
function rt.system_time_now() return { millis = now_millis("utc") } end

function rt.sleep(duration)
    if sleep then sleep(duration.nanos / 1e9) end
end
rt.thread_sleep = rt.sleep

function rt.thread_yield()
    if type(os.queueEvent) == "function" and type(os.pullEvent) == "function" then
        os.queueEvent("rust_yield")
        os.pullEvent("rust_yield")
    end
end

local function lookup(name)
    local value = _ENV
    for part in name:gmatch("[^%.]+") do
        if type(value) ~= "table" then return nil end
        value = value[part]
    end
    return value
end

function rt.lua_call(name, ...)
    local f
    if name:sub(1, 3) == "rt." then f = rt[name:sub(4)] else f = lookup(name) end
    if type(f) ~= "function" then panic("`" .. name .. "` is not available on this computer") end
    return f(...)
end

local function to_value(x)
    local t = type(x)
    if t == "boolean" then return { tag = 1, x } end
    if t == "number" then return { tag = 2, x } end
    if t == "string" then return { tag = 3, x } end
    if t == "table" then
        local v = { n = #x }
        for i = 1, v.n do v[i] = to_value(x[i]) end
        return { tag = 4, v }
    end
    return { tag = 0 }
end
rt.to_value = to_value

local function from_value(v)
    local tag = v.tag
    if tag == 1 or tag == 2 or tag == 3 then return v[1] end
    if tag == 4 then
        local list, out = v[1], {}
        for i = 1, list.n do out[i] = from_value(list[i]) end
        return out
    end
    return nil
end
rt.from_value = from_value

local function values_of(n, ...)
    local v = { n = n }
    for i = 1, n do v[i] = to_value((select(i, ...))) end
    return v
end

function rt.pull_event(filter)
    local packed = table.pack(os.pullEvent(filter))
    return packed[1], values_of(packed.n - 1, table.unpack(packed, 2, packed.n))
end

function rt.peripheral_call(name, method, args)
    local lua_args = {}
    for i = 1, #args do lua_args[i] = from_value(args[i]) end
    local results = table.pack(peripheral.call(name, method, table.unpack(lua_args)))
    return values_of(results.n, table.unpack(results, 1, results.n))
end

function rt.inventory_list(name)
    local items = peripheral.call(name, "list") or {}
    local slots = {}
    for slot in pairs(items) do slots[#slots + 1] = slot end
    table.sort(slots)
    local out = { n = #slots }
    for i, slot in ipairs(slots) do
        local item = items[slot]
        out[i] = { slot = slot, name = item.name, count = item.count }
    end
    return out
end

function rt.fluid_tanks(name, method)
    local tanks = peripheral.call(name, method) or {}
    local out = { n = 0 }
    for i = 1, #tanks do
        out[i] = { name = tanks[i].name, amount = tanks[i].amount }
        out.n = i
    end
    return out
end

function rt.relay_stats(name)
    local s = peripheral.call(name, "getStats") or {}
    return { to_wireless = s.toWireless or 0, to_wired = s.toWired or 0, dropped = s.dropped or 0, enabled = s.enabled == true }
end

function rt.peripheral_list(name, method, ...)
    local list = peripheral.call(name, method, ...) or {}
    local out = { n = #list }
    for i = 1, #list do out[i] = list[i] end
    return out
end

function rt.side_outputs(name)
    local map = peripheral.call(name, "getOutputs") or {}
    local sides = {}
    for side in pairs(map) do sides[#sides + 1] = side end
    table.sort(sides)
    local out = { n = #sides }
    for i, side in ipairs(sides) do out[i] = { side = side, on = map[side] == true } end
    return out
end

function rt.circuit_run(name, circuit)
    local r = peripheral.call(name, "run", circuit) or {}
    local m = r.measurements or {}
    local out = { n = #m }
    for i = 1, #m do out[i] = tostring(m[i]) end
    return { measurements = out, gates = r.gates or 0 }
end

function rt.field_entities(name)
    local list = peripheral.call(name, "getEntities") or {}
    local out = { n = #list }
    for i, e in ipairs(list) do
        out[i] = { name = e.name, kind = e.type, x = e.x, y = e.y, z = e.z, distance = e.distance }
    end
    return out
end

function rt.collision(name)
    local c = peripheral.call(name, "getLastCollision")
    if c == nil then return nil end
    local ps = c.particles or {}
    local particles = { n = #ps }
    for i, p in ipairs(ps) do
        particles[i] = { name = p.name, px = p.px, py = p.py, pz = p.pz, energy = p.energy }
    end
    return {
        energy = c.energy or 0, kind = c.kind or "", product = c.product, consumed = c.consumed == true,
        particles = particles,
    }
end

function rt.grid_devices(name)
    local list = peripheral.call(name, "getDevices") or {}
    local out = { n = #list }
    for i, d in ipairs(list) do out[i] = { name = d.name, kind = d.type } end
    return out
end

function rt.machine_recipe(name)
    local r = peripheral.call(name, "getRecipe")
    if r == nil then return nil end
    local ins = r.inputs or {}
    local inputs = { n = #ins }
    for i, item in ipairs(ins) do inputs[i] = { name = item.name, count = item.count } end
    local out = r.output or {}
    return { inputs = inputs, output = { name = out.name or "", count = out.count or 0 }, energy = r.energy or 0, time = r.time or 0 }
end

function rt.call_global(name, args)
    local f = lookup(name)
    if type(f) ~= "function" then panic("`" .. name .. "` is not available on this computer") end
    local lua_args = {}
    for i = 1, #args do lua_args[i] = from_value(args[i]) end
    local results = table.pack(f(table.unpack(lua_args, 1, #args)))
    return values_of(results.n, table.unpack(results, 1, results.n))
end

local function need(api)
    if type(_ENV[api]) ~= "table" then panic("`" .. api .. "` is not available on this computer") end
    return _ENV[api]
end

local function fuel(v)
    if type(v) ~= "number" then return 4294967295 end
    return v
end

function rt.turtle_fuel() return fuel(need("turtle").getFuelLevel()) end
function rt.turtle_fuel_limit() return fuel(need("turtle").getFuelLimit()) end

local function inspect(fn)
    local ok, data = need("turtle")[fn]()
    if ok and type(data) == "table" then return data end
    return nil
end

function rt.turtle_inspect() return inspect("inspect") end
function rt.turtle_inspect_up() return inspect("inspectUp") end
function rt.turtle_inspect_down() return inspect("inspectDown") end

local function message_text(message)
    if type(message) == "string" then return message end
    if type(textutils) == "table" then return textutils.serialize(message) end
    return tostring(message)
end

function rt.rednet_receive()
    local id, message = need("rednet").receive()
    return id, message_text(message)
end

function rt.rednet_receive_timeout(seconds)
    local id, message = need("rednet").receive(nil, seconds)
    if id == nil then return nil end
    return { id, message_text(message) }
end

function rt.gps_locate(timeout)
    local x, y, z = need("gps").locate(timeout)
    if x == nil then return nil end
    return { x, y, z }
end

function rt.rand_float() return math.random() end

function rt.rand_int(lo, hi)
    lo, hi = priv.to_float(lo), priv.to_float(hi)
    local span = hi - lo
    if span < 2147483647 then return lo + math.random(0, span) end
    return lo + floor(math.random() * (span + 1))
end

function rt.from_lua_list_opt(t)
    if type(t) ~= "table" then return nil end
    return rt.from_lua_list(t)
end

function rt.pack(n, ...)
    local t = { ... }
    if n == 0 then return nil end
    return t
end

function rt.to_lua_list(v)
    local t = {}
    for i = 1, v.n do t[i] = v[i] end
    return t
end

function rt.from_lua_list(t)
    if type(t) ~= "table" then return { n = 0 } end
    local v = { n = #t }
    for i = 1, v.n do v[i] = t[i] end
    return v
end

function rt.view_to_vec(s)
    local t, o = s.t or s, s.t and s.o or 0
    local v = { n = s.n }
    for i = 1, s.n do v[i] = t[o + i] end
    return v
end

require "cc.internal.rust.rt_big" (rt, priv)
require "cc.internal.rust.rt_fmt" (rt, priv)
require "cc.internal.rust.rt_str" (rt, priv)
require "cc.internal.rust.rt_coll" (rt, priv)

return rt
