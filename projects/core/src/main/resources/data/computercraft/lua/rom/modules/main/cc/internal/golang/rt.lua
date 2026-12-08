-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The run time of Go programs: 64-bit integers, slices, maps, interfaces, panics, goroutines and channels.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local type, select, setmetatable, getmetatable, error, pcall, xpcall, tostring, next =
    type, select, setmetatable, getmetatable, error, pcall, xpcall, tostring, next
local floor, ceil, huge, fmod = math.floor, math.ceil, math.huge, math.fmod
local sbyte, schar, sfmt, ssub = string.byte, string.char, string.format, string.sub
local concat, unpack = table.concat, table.unpack
local band32, bor32, bxor32, bnot32 = bit32.band, bit32.bor, bit32.bxor, bit32.bnot
local co_create, co_resume, co_yield, co_status = coroutine.create, coroutine.resume, coroutine.yield, coroutine.status

local R = {}

local TWO32 = 4294967296
local TWO31 = 2147483648
local TWO53 = 9007199254740992
local TWO63 = 9223372036854775808
local TWO64 = 18446744073709551616

local PANIC = {}
PANIC.__index = PANIC
PANIC.__tostring = function(p) return "go panic: " .. tostring(p.msg or p.value) end

local EXIT = {}
EXIT.__tostring = function(e) return "exit status " .. e.code end

R.PANIC_MT = PANIC
R.EXIT_MT = EXIT

local prog = { lines = 0, extra = {}, files = {}, funcs = {}, chunk = nil, path = "main.go" }

local runner

local function traceback(level)
    local frames = {}
    local skip = false
    for l = level, level + 60 do
        local info = debug.getinfo(l, "Slf")
        if not info then break end
        if info.func == runner then
            skip = true
        elseif prog.chunk and info.source == prog.chunk and info.currentline and info.currentline > 0 then
            if skip then
                skip = false
            else
                frames[#frames + 1] = { info.currentline, info.linedefined }
            end
        end
    end
    return frames
end

local function mkpanic(value, msg, rt, level)
    return setmetatable({ value = value, msg = msg, rt = rt, tb = traceback(level or 3) }, PANIC)
end

local throw

local I64 = { name = "int64" }
local U64 = { name = "uint64" }
R.I64 = I64
R.U64 = U64

local icache = setmetatable({}, { __mode = "v" })
local ucache = setmetatable({}, { __mode = "v" })

local function ibox(hi, lo)
    if hi < TWO31 then
        if hi < 2097152 then return hi * TWO32 + lo end
    else
        local v = (hi - TWO32) * TWO32 + lo
        if hi > 4292870143 or (hi == 4292870144 and lo > 0) then return v end
    end
    local row = icache[hi]
    if not row then
        row = setmetatable({}, { __mode = "v" })
        icache[hi] = row
    end
    local b = row[lo]
    if b then return b end
    b = setmetatable({ hi, lo }, I64)
    row[lo] = b
    return b
end

local function ubox(hi, lo)
    if hi < 2097152 then return hi * TWO32 + lo end
    local row = ucache[hi]
    if not row then
        row = setmetatable({}, { __mode = "v" })
        ucache[hi] = row
    end
    local b = row[lo]
    if b then return b end
    b = setmetatable({ hi, lo }, U64)
    row[lo] = b
    return b
end
R.ibox = ibox
R.ubox = ubox

local function split(x)
    if type(x) == "table" then return x[1], x[2] end
    local lo = x % TWO32
    local hi = floor(x / TWO32) % TWO32
    return hi, lo
end
R.split = split

local function isneg(x)
    if type(x) == "table" then return getmetatable(x) == I64 and x[1] >= TWO31 end
    return x < 0
end
R.isneg = isneg

local function iadd(a, b)
    local ah, al = split(a)
    local bh, bl = split(b)
    local lo = al + bl
    local c = 0
    if lo >= TWO32 then lo = lo - TWO32 c = 1 end
    return ibox((ah + bh + c) % TWO32, lo)
end

local function isub(a, b)
    local ah, al = split(a)
    local bh, bl = split(b)
    local lo = al - bl
    local c = 0
    if lo < 0 then lo = lo + TWO32 c = 1 end
    return ibox((ah - bh - c) % TWO32, lo)
end

local function mul64(ah, al, bh, bl)
    local a0, a1, a2, a3 = al % 65536, floor(al / 65536), ah % 65536, floor(ah / 65536)
    local b0, b1, b2, b3 = bl % 65536, floor(bl / 65536), bh % 65536, floor(bh / 65536)
    local r0 = a0 * b0
    local r1 = a0 * b1 + a1 * b0
    local r2 = a0 * b2 + a1 * b1 + a2 * b0
    local r3 = a0 * b3 + a1 * b2 + a2 * b1 + a3 * b0
    local c = floor(r0 / 65536) r0 = r0 % 65536
    r1 = r1 + c c = floor(r1 / 65536) r1 = r1 % 65536
    r2 = r2 + c c = floor(r2 / 65536) r2 = r2 % 65536
    r3 = (r3 + c) % 65536
    return r3 * 65536 + r2, r1 * 65536 + r0
end

local function imul(a, b)
    local ah, al = split(a)
    local bh, bl = split(b)
    return ibox(mul64(ah, al, bh, bl))
end

local function uadd(a, b)
    local ah, al = split(a)
    local bh, bl = split(b)
    local lo = al + bl
    local c = 0
    if lo >= TWO32 then lo = lo - TWO32 c = 1 end
    return ubox((ah + bh + c) % TWO32, lo)
end

local function usub(a, b)
    local ah, al = split(a)
    local bh, bl = split(b)
    local lo = al - bl
    local c = 0
    if lo < 0 then lo = lo + TWO32 c = 1 end
    return ubox((ah - bh - c) % TWO32, lo)
end

local function umul(a, b)
    local ah, al = split(a)
    local bh, bl = split(b)
    return ubox(mul64(ah, al, bh, bl))
end

R.add = iadd
R.sub = isub
R.mul = imul
R.uadd = uadd
R.usub = usub
R.umul = umul

local function ucmp(ah, al, bh, bl)
    if ah ~= bh then return ah < bh and -1 or 1 end
    if al ~= bl then return al < bl and -1 or 1 end
    return 0
end

local function icmp(a, b)
    local ah, al = split(a)
    local bh, bl = split(b)
    ah = (ah + TWO31) % TWO32
    bh = (bh + TWO31) % TWO32
    return ucmp(ah, al, bh, bl)
end

local function uvcmp(a, b)
    local ah, al = split(a)
    local bh, bl = split(b)
    return ucmp(ah, al, bh, bl)
end
R.uvcmp = uvcmp

local function udivmod(ah, al, bh, bl)
    if bh == 0 and ah < 2097152 then
        local a = ah * TWO32 + al
        local q = floor(a / bl)
        local r = a - q * bl
        if r < 0 then q = q - 1 r = r + bl elseif r >= bl then q = q + 1 r = r - bl end
        return floor(q / TWO32), q % TWO32, 0, r
    end
    if bh == 0 then
        local qh = floor(ah / bl)
        local r = ah - qh * bl
        local x = r * 65536 + floor(al / 65536)
        local q1 = floor(x / bl)
        r = x - q1 * bl
        x = r * 65536 + al % 65536
        local q2 = floor(x / bl)
        r = x - q2 * bl
        return qh, q1 * 65536 + q2, 0, r
    end
    local ql, rh, rl = 0, 0, ah
    for i = 31, 0, -1 do
        rh = (rh * 2 + floor(rl / TWO31)) % TWO32
        rl = (rl * 2) % TWO32 + floor(al / 2 ^ i) % 2
        if ucmp(rh, rl, bh, bl) >= 0 then
            local lo = rl - bl
            local c = 0
            if lo < 0 then lo = lo + TWO32 c = 1 end
            rh, rl = rh - bh - c, lo
            ql = ql + 2 ^ i
        end
    end
    return 0, ql, rh, rl
end

local function negpair(h, l)
    if l == 0 then return (TWO32 - h) % TWO32, 0 end
    return TWO32 - 1 - h, TWO32 - l
end

local function pdivzero() throw(mkpanic(nil, "integer divide by zero", true, 4)) end
R.pdivzero = pdivzero

local function idiv64(a, b)
    if b == 0 then pdivzero() end
    if type(a) == "number" and type(b) == "number" then
        local q = a / b
        if q >= 0 then return floor(q) end
        return ceil(q)
    end
    local ah, al = split(a)
    local bh, bl = split(b)
    local an, bn = ah >= TWO31, bh >= TWO31
    if an then ah, al = negpair(ah, al) end
    if bn then bh, bl = negpair(bh, bl) end
    local qh, ql = udivmod(ah, al, bh, bl)
    if an ~= bn then qh, ql = negpair(qh, ql) end
    return ibox(qh, ql)
end

local function imod64(a, b)
    if b == 0 then pdivzero() end
    if type(a) == "number" and type(b) == "number" then return fmod(a, b) end
    local ah, al = split(a)
    local bh, bl = split(b)
    local an = ah >= TWO31
    if an then ah, al = negpair(ah, al) end
    if bh >= TWO31 then bh, bl = negpair(bh, bl) end
    local _, _, rh, rl = udivmod(ah, al, bh, bl)
    if an then rh, rl = negpair(rh, rl) end
    return ibox(rh, rl)
end

local function udiv64(a, b)
    if b == 0 then pdivzero() end
    if type(a) == "number" and type(b) == "number" then return floor(a / b) end
    local ah, al = split(a)
    local bh, bl = split(b)
    local qh, ql = udivmod(ah, al, bh, bl)
    return ubox(qh, ql)
end

local function umod64(a, b)
    if b == 0 then pdivzero() end
    if type(a) == "number" and type(b) == "number" then return a % b end
    local ah, al = split(a)
    local bh, bl = split(b)
    local _, _, rh, rl = udivmod(ah, al, bh, bl)
    return ubox(rh, rl)
end

R.div = idiv64
R.mod = imod64
R.udiv = udiv64
R.umod = umod64

function R.idiv(a, b)
    if b == 0 then pdivzero() end
    local q = a / b
    if q >= 0 then return floor(q) end
    return ceil(q)
end

function R.imod(a, b)
    if b == 0 then pdivzero() end
    return fmod(a, b)
end

I64.__add = iadd
I64.__sub = isub
I64.__mul = imul
I64.__div = idiv64
I64.__mod = function(a, b)
    local r = imod64(a, b)
    if r ~= 0 and isneg(r) ~= isneg(b) then r = iadd(r, b) end
    return r
end
I64.__unm = function(a) return isub(0, a) end
I64.__lt = function(a, b) return icmp(a, b) < 0 end
I64.__le = function(a, b) return icmp(a, b) <= 0 end
U64.__add = uadd
U64.__sub = usub
U64.__mul = umul
U64.__div = udiv64
U64.__mod = umod64
U64.__unm = function(a) return usub(0, a) end
U64.__lt = function(a, b) return uvcmp(a, b) < 0 end
U64.__le = function(a, b) return uvcmp(a, b) <= 0 end

function R.uneg(a) return usub(0, a) end

local function bitop(f, a, b, box)
    if type(a) == "number" and type(b) == "number" and a >= 0 and b >= 0 and a < TWO32 and b < TWO32 then
        return f(a, b)
    end
    local ah, al = split(a)
    local bh, bl = split(b)
    return box(f(ah, bh), f(al, bl))
end
local function andnot(x, y) return band32(x, bnot32(y)) end
function R.band(a, b) return bitop(band32, a, b, ibox) end
function R.bor(a, b) return bitop(bor32, a, b, ibox) end
function R.bxor(a, b) return bitop(bxor32, a, b, ibox) end
function R.bandnot(a, b) return bitop(andnot, a, b, ibox) end
function R.uband(a, b) return bitop(band32, a, b, ubox) end
function R.ubor(a, b) return bitop(bor32, a, b, ubox) end
function R.ubxor(a, b) return bitop(bxor32, a, b, ubox) end
function R.ubandnot(a, b) return bitop(andnot, a, b, ubox) end

function R.ubnot(a)
    local h, l = split(a)
    return ubox(TWO32 - 1 - h, TWO32 - 1 - l)
end

local function to32(x) return x % TWO32 end
function R.band32(a, b) return band32(to32(a), to32(b)) end
function R.bor32(a, b) return bor32(to32(a), to32(b)) end
function R.bxor32(a, b) return bxor32(to32(a), to32(b)) end
function R.bandnot32(a, b) return band32(to32(a), bnot32(to32(b))) end

function R.shcount(n)
    if type(n) == "table" then
        if getmetatable(n) == I64 and n[1] >= TWO31 then throw(mkpanic(nil, "negative shift amount", true, 3)) end
        return 64
    end
    if n < 0 then throw(mkpanic(nil, "negative shift amount", true, 3)) end
    return n
end

local function shl64(h, l, n)
    if n >= 64 then return 0, 0 end
    if n >= 32 then return (l * 2 ^ (n - 32)) % TWO32, 0 end
    if n == 0 then return h, l end
    local carry = floor(l / 2 ^ (32 - n))
    return (h % 2 ^ (32 - n)) * 2 ^ n + carry, (l * 2 ^ n) % TWO32
end

local function shr64(h, l, n, fill)
    if n >= 64 then return fill, fill end
    if n == 0 then return h, l end
    if n >= 32 then
        local nh = floor(h / 2 ^ (n - 32))
        if fill ~= 0 then nh = nh + (TWO32 - 2 ^ (64 - n)) end
        return fill, nh % TWO32
    end
    local nl = floor(l / 2 ^ n) + (h % 2 ^ n) * 2 ^ (32 - n)
    local nh = floor(h / 2 ^ n)
    if fill ~= 0 then nh = nh + (TWO32 - 2 ^ (32 - n)) end
    return nh % TWO32, nl % TWO32
end

function R.shl(a, n)
    if n < 0 then throw(mkpanic(nil, "negative shift amount", true, 3)) end
    if type(a) == "number" and n < 53 then
        local r = a * 2 ^ n
        if r < TWO53 and r > -TWO53 then return r end
    end
    local h, l = split(a)
    return ibox(shl64(h, l, n))
end

function R.shr(a, n)
    if n < 0 then throw(mkpanic(nil, "negative shift amount", true, 3)) end
    if type(a) == "number" then
        if n >= 53 then return a < 0 and -1 or 0 end
        return floor(a / 2 ^ n)
    end
    local h, l = split(a)
    return ibox(shr64(h, l, n, h >= TWO31 and TWO32 - 1 or 0))
end

function R.ushl(a, n)
    if n < 0 then throw(mkpanic(nil, "negative shift amount", true, 3)) end
    if type(a) == "number" and n < 53 then
        local r = a * 2 ^ n
        if r < TWO53 then return r end
    end
    local h, l = split(a)
    return ubox(shl64(h, l, n))
end

function R.ushr(a, n)
    if n < 0 then throw(mkpanic(nil, "negative shift amount", true, 3)) end
    if type(a) == "number" then
        if n >= 53 then return 0 end
        return floor(a / 2 ^ n)
    end
    local h, l = split(a)
    return ubox(shr64(h, l, n, 0))
end

function R.shl32(a, n, bits, signed)
    if n < 0 then throw(mkpanic(nil, "negative shift amount", true, 3)) end
    if n >= bits then return 0 end
    local m = 2 ^ bits
    local r = (a * 2 ^ n) % m
    if signed and r >= m / 2 then r = r - m end
    return r
end

function R.shr32(a, n, bits, signed)
    if n < 0 then throw(mkpanic(nil, "negative shift amount", true, 3)) end
    if n >= bits then
        if signed and a < 0 then return -1 end
        return 0
    end
    return floor(a / 2 ^ n)
end

function R.mul32(a, b, signed)
    local r = a * b
    if r >= TWO53 or r <= -TWO53 then
        local ah, al = split(a)
        local bh, bl = split(b)
        local _, lo = mul64(ah, al, bh, bl)
        r = lo
    else
        r = r % TWO32
    end
    if signed and r >= TWO31 then r = r - TWO32 end
    return r
end

function R.tofloat(x)
    if type(x) == "number" then return x end
    local h, l = x[1], x[2]
    if getmetatable(x) == I64 and h >= TWO31 then return (h - TWO32) * TWO32 + l end
    return h * TWO32 + l
end

function R.ftoi(f)
    if f ~= f then return ibox(TWO31, 0) end
    if f >= 0 then f = floor(f) else f = ceil(f) end
    if f < TWO53 and f > -TWO53 then return f end
    if f >= TWO63 or f < -TWO63 then return ibox(TWO31, 0) end
    local neg = f < 0
    if neg then f = -f end
    local h = floor(f / TWO32)
    local l = f - h * TWO32
    if neg then h, l = negpair(h, l) end
    return ibox(h, l)
end

function R.ftou(f)
    if f ~= f or f <= -1 then return ubox(TWO31, 0) end
    f = floor(f)
    if f < TWO53 then return f end
    if f >= TWO64 then return ubox(TWO31, 0) end
    local h = floor(f / TWO32)
    return ubox(h, f - h * TWO32)
end

function R.ftosmall(f, bits, signed)
    if f ~= f then return 0 end
    if f >= 0 then f = floor(f) else f = ceil(f) end
    local m = 2 ^ bits
    f = f % m
    if signed and f >= m / 2 then f = f - m end
    return f
end

function R.u2i(x)
    if type(x) == "number" then return x end
    return ibox(x[1], x[2])
end

function R.i2u(x)
    if type(x) == "number" then
        if x >= 0 then return x end
        return ubox(split(x))
    end
    return ubox(x[1], x[2])
end

function R.wrap(x, bits, signed)
    local _, l = split(x)
    local m = 2 ^ bits
    local r = l % m
    if signed and r >= m / 2 then r = r - m end
    return r
end

function R.lim(x)
    if type(x) == "number" then return x end
    return R.tofloat(x)
end

local function itoa(x, unsigned)
    if type(x) == "number" then
        if unsigned and x < 0 then x = x + TWO64 end
        if x == floor(x) and x < TWO63 and x >= -TWO63 then return sfmt("%d", x) end
        return sfmt("%.0f", x)
    end
    local h, l = x[1], x[2]
    local neg = getmetatable(x) == I64 and h >= TWO31 and not unsigned
    if neg then h, l = negpair(h, l) end
    local parts = {}
    while h > 0 or l >= 1000000000 do
        local qh, ql, _, rl = udivmod(h, l, 0, 1000000000)
        parts[#parts + 1] = sfmt("%09d", rl)
        h, l = qh, ql
    end
    local s = sfmt("%d", l)
    for i = #parts, 1, -1 do s = s .. parts[i] end
    if neg then s = "-" .. s end
    return s
end
R.itoa = itoa

function R.itoabase(x, base, unsigned)
    if base == 10 then return itoa(x, unsigned) end
    local h, l = split(x)
    local neg = false
    if not unsigned and isneg(x) then
        neg = true
        h, l = negpair(h, l)
    end
    if h == 0 and l == 0 then return "0" end
    local digits = "0123456789abcdefghijklmnopqrstuvwxyz"
    local out = {}
    while h > 0 or l > 0 do
        local qh, ql, _, rl = udivmod(h, l, 0, base)
        out[#out + 1] = ssub(digits, rl + 1, rl + 1)
        h, l = qh, ql
    end
    local s = concat(out):reverse()
    if neg then s = "-" .. s end
    return s
end

function R.parsebits(digits, base)
    local h, l = 0, 0
    for i = 1, #digits do
        local c = sbyte(digits, i)
        local d
        if c >= 48 and c <= 57 then d = c - 48
        elseif c >= 97 and c <= 122 then d = c - 87
        elseif c >= 65 and c <= 90 then d = c - 55
        else return nil end
        if d >= base then return nil end
        if h * base + floor(l * base / TWO32) >= TWO32 then return "range" end
        local mh, ml = mul64(h, l, 0, base)
        local lo = ml + d
        local c2 = 0
        if lo >= TWO32 then lo = lo - TWO32 c2 = 1 end
        h, l = mh + c2, lo
        if h >= TWO32 then return "range" end
    end
    return h, l
end

local function basic(k, n, size, z) return { k = k, n = n, size = size, cmp = true, z = z } end
local TINT = basic("int", "int", 8, 0)
local TSTRING = basic("string", "string", 16, "")
local TBOOL = basic("bool", "bool", 1, false)
local T = {
    int = TINT, string = TSTRING, bool = TBOOL,
    int8 = basic("int8", "int8", 1, 0), int16 = basic("int16", "int16", 2, 0), int32 = basic("int32", "int32", 4, 0),
    int64 = basic("int64", "int64", 8, 0), uint = basic("uint", "uint", 8, 0), uint8 = basic("uint8", "uint8", 1, 0),
    uint16 = basic("uint16", "uint16", 2, 0), uint32 = basic("uint32", "uint32", 4, 0), uint64 = basic("uint64", "uint64", 8, 0),
    uintptr = basic("uintptr", "uintptr", 8, 0), float32 = basic("float32", "float32", 4, 0), float64 = basic("float64", "float64", 8, 0),
    complex64 = basic("complex64", "complex64", 8, nil), complex128 = basic("complex128", "complex128", 16, nil),
}
T.iface = { k = "iface", n = "interface {}", size = 16, cmp = true, im = {}, empty = true }
T.error = { k = "iface", n = "error", named = true, size = 16, cmp = true, im = { { "Error", "()STRING," } } }
T.opaque = { k = "unsafeptr", n = "unsafe.Pointer", size = 8, cmp = true }

function R.opaque(v) return { d = T.opaque, v = v } end
T.anyslice = { k = "slice", n = "[]interface {}", size = 24, cmp = false, e = T.iface }
T.strslice = { k = "slice", n = "[]string", size = 24, cmp = false, e = TSTRING }
T.bytes = { k = "slice", n = "[]uint8", size = 24, cmp = false, e = T.uint8 }
T.intslice = { k = "slice", n = "[]int", size = 24, cmp = false, e = TINT }
T.f64slice = { k = "slice", n = "[]float64", size = 24, cmp = false, e = T.float64 }
T.anymap = { k = "map", n = "map[string]interface {}", size = 8, cmp = false, key = TSTRING, e = T.iface, kk = "plain" }
R.T = T
R.TINT = TINT
R.TSTRING = TSTRING
R.TBOOL = TBOOL

function R.ifi(v)
    if type(v) == "number" then return v end
    return { d = TINT, v = v }
end

function R.unboxint(x)
    if type(x) == "table" then return x.v end
    return x
end

local function typeof(x)
    local t = type(x)
    if t == "string" then return TSTRING
    elseif t == "number" then return TINT
    elseif t == "boolean" then return TBOOL
    elseif t == "table" then return x.d
    end
    return nil
end
R.typeof = typeof

local function unbox(x)
    if type(x) == "table" then return x.v end
    return x
end
R.unbox = unbox

local function implements(d, idesc)
    if d == nil then return false end
    local im = idesc.im
    if not im or #im == 0 then return true end
    local m, sig = d.m, d.sig
    if not m then return false end
    for i = 1, #im do
        local e = im[i]
        if not m[e[1]] or sig[e[1]] ~= e[2] then return false end
    end
    return true
end
R.implements = implements

local function missing(d, idesc)
    local m, sig = d.m or {}, d.sig or {}
    for _, e in ipairs(idesc.im or {}) do
        if not m[e[1]] or sig[e[1]] ~= e[2] then return e[1] end
    end
    return "?"
end

local function ifname(fromDesc) return fromDesc and fromDesc.n or "interface {}" end

local function convpanic(msg) throw(mkpanic(nil, msg, "conv", 4)) end

function R.assert(x, desc, fromDesc)
    local d = typeof(x)
    if d ~= desc then
        if d == nil then
            convpanic("interface conversion: " .. ifname(fromDesc) .. " is nil, not " .. desc.n)
        end
        if d.n == desc.n then
            convpanic("interface conversion: " .. ifname(fromDesc) .. " is " .. d.n .. ", not " .. desc.n .. " (types from different scopes)")
        end
        convpanic("interface conversion: " .. ifname(fromDesc) .. " is " .. d.n .. ", not " .. desc.n)
    end
    if desc == TINT then return R.unboxint(x) end
    if type(x) == "table" then return x.v end
    return x
end

function R.assert2(x, desc, zero)
    local d = typeof(x)
    if d ~= desc then return zero, false end
    if desc == TINT then return R.unboxint(x), true end
    if type(x) == "table" then return x.v, true end
    return x, true
end

function R.asserti(x, idesc, fromDesc)
    local d = typeof(x)
    if d == nil then convpanic("interface conversion: interface is nil, not " .. idesc.n) end
    if not implements(d, idesc) then
        convpanic("interface conversion: " .. d.n .. " is not " .. idesc.n .. ": missing method " .. missing(d, idesc))
    end
    return x
end

function R.asserti2(x, idesc)
    if implements(typeof(x), idesc) then return x, true end
    return nil, false
end

local function ieq(a, b)
    if a == b then return true end
    local da, db = typeof(a), typeof(b)
    if da ~= db or da == nil then return false end
    if not da.cmp then throw(mkpanic(nil, "comparing uncomparable type " .. da.n, true, 3)) end
    local va, vb = unbox(a), unbox(b)
    if da.eq then return da.eq(va, vb) end
    if da.k == "complex128" or da.k == "complex64" then return va[1] == vb[1] and va[2] == vb[2] end
    return va == vb
end
R.ieq = ieq

function R.bind(f, r)
    return function(...) return f(r, ...) end
end

local REF = {
    __index = function(p, k) if k == 1 then return p.o[p.k] end end,
    __newindex = function(p, k, v) if k == 1 then p.o[p.k] = v end end,
}
local refcache = setmetatable({}, { __mode = "k" })
function R.ref(o, k)
    local row = refcache[o]
    if not row then
        row = {}
        refcache[o] = row
    end
    local r = row[k]
    if r then return r end
    r = setmetatable({ o = o, k = k }, REF)
    row[k] = r
    return r
end

function R.fieldref(o, path)
    for i = 1, #path - 1 do o = o[path[i]] end
    return R.ref(o, path[#path])
end

function R.pidx(i, n)
    throw(mkpanic(nil, "index out of range [" .. itoa(i) .. "] with length " .. itoa(n), true, 3))
end

function R.pnil()
    throw(mkpanic(nil, "invalid memory address or nil pointer dereference", "nil", 3))
end

local function pslice(msg) throw(mkpanic(nil, "slice bounds out of range " .. msg, true, 4)) end

local EMPTY = setmetatable({}, { __newindex = function() error("write to empty array", 2) end })
local NILS = { EMPTY, 1, 0, 0 }
local NILM = { setmetatable({}, { __newindex = function() error("write to nil map", 2) end }), 0, nil }
local NILV = setmetatable({}, { __tostring = function() return "nil" end })
R.NILS = NILS
R.NILM = NILM
R.NILV = NILV
R.EMPTY = EMPTY
T.anyslice.z, T.strslice.z, T.bytes.z, T.intslice.z, T.f64slice.z, T.anymap.z = NILS, NILS, NILS, NILS, NILS, NILM

function R.mkslice(t, n) return { t, 1, n, n } end
function R.slicev(...)
    local n = select("#", ...)
    if n == 0 then return NILS end
    return { { ... }, 1, n, n }
end

local classes = { 0, 8, 16, 24, 32, 48, 64, 80, 96, 112, 128, 144, 160, 176, 192, 208, 224, 240, 256, 288, 320, 352, 384, 416, 448,
    480, 512, 576, 640, 704, 768, 896, 1024, 1152, 1280, 1408, 1536, 1792, 2048, 2304, 2688, 3072, 3200, 3456, 4096, 4864,
    5376, 6144, 6528, 6784, 6912, 8192, 9472, 9728, 10240, 10880, 12288, 13568, 14336, 16384, 18432, 19072, 20480, 21760,
    24576, 27264, 28672, 32768, }

local function roundupsize(size)
    if size <= 32768 then
        local lo, hi = 1, #classes
        while lo < hi do
            local mid = floor((lo + hi) / 2)
            if classes[mid] < size then lo = mid + 1 else hi = mid end
        end
        return classes[lo]
    end
    return ceil(size / 8192) * 8192
end
R.roundupsize = roundupsize

local function nextcap(oldcap, newlen, esz)
    local newcap = oldcap
    local doublecap = newcap + newcap
    if newlen > doublecap then
        newcap = newlen
    elseif oldcap < 256 then
        newcap = doublecap
    else
        while newcap < newlen do newcap = newcap + floor((newcap + 768) / 4) end
    end
    if esz == 0 then return newcap end
    return floor(roundupsize(newcap * esz) / esz)
end
R.nextcap = nextcap

local tmove = table.move

local function copyrange(src, from, n, dst, to)
    while n > 0 do
        local k = n > 32768 and 32768 or n
        if tmove then
            tmove(src, from, from + k - 1, to, dst)
        else
            for i = 0, k - 1 do dst[to + i] = src[from + i] end
        end
        n, from, to = n - k, from + k, to + k
        if n > 0 then R.tick() end
    end
end

local function steps(i)
    if i % 4096 == 0 then R.tick() end
end

local function grow(s, newlen, esz)
    local arr, off, n = s[1], s[2], s[3]
    local cap = nextcap(s[4], newlen, esz)
    local t = {}
    copyrange(arr, off, n, t, 1)
    return t, cap
end

function R.append1(s, v, esz)
    local n, cap = s[3], s[4]
    if n < cap then
        local arr, off = s[1], s[2]
        arr[off + n] = v
        return { arr, off, n + 1, cap }
    end
    local t, ncap = grow(s, n + 1, esz)
    t[n + 1] = v
    return { t, 1, n + 1, ncap }
end

function R.appendn(s, esz, vals, k)
    local n, cap = s[3], s[4]
    local arr, off
    if n + k <= cap then
        arr, off = s[1], s[2]
    else
        local ncap
        arr, ncap = grow(s, n + k, esz)
        off = 1
        cap = ncap
    end
    for i = 1, k do arr[off + n + i - 1] = vals[i] end
    return { arr, off, n + k, cap }
end

local function appendslice(s, src, esz, cp)
    local k = src[3]
    if k == 0 then
        if s == NILS and src ~= NILS and false then return src end
        return s
    end
    local sarr, soff = src[1], src[2]
    local n, cap = s[3], s[4]
    local arr, off
    if n + k <= cap then
        arr, off = s[1], s[2]
        if arr == sarr then
            local tmp = {}
            copyrange(sarr, soff, k, tmp, 1)
            sarr, soff = tmp, 1
        end
    else
        local ncap
        arr, ncap = grow(s, n + k, esz)
        off = 1
        cap = ncap
    end
    if cp then
        for i = 1, k do
            arr[off + n + i - 1] = cp(sarr[soff + i - 1])
            steps(i)
        end
    else
        copyrange(sarr, soff, k, arr, off + n)
    end
    return { arr, off, n + k, cap }
end
function R.appends(s, src, esz) return appendslice(s, src, esz, nil) end
function R.appendsc(s, src, esz, cp) return appendslice(s, src, esz, cp) end

function R.appendstr(s, str)
    local k = #str
    if k == 0 then return s end
    local n, cap = s[3], s[4]
    local arr, off
    if n + k <= cap then
        arr, off = s[1], s[2]
    else
        local ncap
        arr, ncap = grow(s, n + k, 1)
        off = 1
        cap = ncap
    end
    for i = 1, k do
        arr[off + n + i - 1] = sbyte(str, i)
        steps(i)
    end
    return { arr, off, n + k, cap }
end

local function fillzero(arr, from, to, zero)
    if type(zero) == "function" then
        for i = from, to do if arr[i] == nil then arr[i] = zero() end end
    elseif zero ~= nil then
        for i = from, to do if arr[i] == nil then arr[i] = zero end end
    end
end

function R.makes(n, cap, zero)
    if type(n) ~= "number" or n < 0 then throw(mkpanic(nil, "makeslice: len out of range", true, 3)) end
    if cap == nil then cap = n end
    if type(cap) ~= "number" or cap < n then throw(mkpanic(nil, "makeslice: cap out of range", true, 3)) end
    if n > 100000000 then throw(mkpanic(nil, "makeslice: len out of range", true, 3)) end
    local t = {}
    if zero ~= nil then
        for i = 1, n do
            t[i] = zero
            steps(i)
        end
    end
    return { t, 1, n, cap }
end

function R.makesf(n, cap, zero)
    if type(n) ~= "number" or n < 0 then throw(mkpanic(nil, "makeslice: len out of range", true, 3)) end
    if cap == nil then cap = n end
    if type(cap) ~= "number" or cap < n then throw(mkpanic(nil, "makeslice: cap out of range", true, 3)) end
    local t = {}
    for i = 1, n do
        t[i] = zero()
        steps(i)
    end
    return { t, 1, n, cap }
end

local function boundstr(x) if x == nil then return "" end return itoa(x) end

function R.slice(s, lo, hi, max, zero)
    local n, cap = s[3], s[4]
    if lo == nil then lo = 0 end
    if hi == nil then hi = n end
    if type(lo) == "table" then lo = huge end
    if type(hi) == "table" then hi = huge end
    if max ~= nil then
        if type(max) == "table" then max = huge end
        if max < 0 or max > cap then pslice("[::" .. boundstr(max) .. "] with capacity " .. cap) end
        if hi < 0 or hi > max then pslice("[:" .. boundstr(hi) .. ":" .. boundstr(max) .. "]") end
        if lo < 0 or lo > hi then pslice("[" .. boundstr(lo) .. ":" .. boundstr(hi) .. ":]") end
    else
        max = cap
        if hi < 0 or hi > cap then pslice("[:" .. boundstr(hi) .. "] with capacity " .. cap) end
        if lo < 0 or lo > hi then pslice("[" .. boundstr(lo) .. ":" .. boundstr(hi) .. "]") end
    end
    if s == NILS then return NILS end
    local arr, off = s[1], s[2]
    if hi > n then fillzero(arr, off + n, off + hi - 1, zero) end
    return { arr, off + lo, hi - lo, max - lo }
end

function R.slicea(arr, len, lo, hi, max)
    if arr == nil then R.pnil() end
    if lo == nil then lo = 0 end
    if hi == nil then hi = len end
    if max ~= nil then
        if max < 0 or max > len then pslice("[::" .. boundstr(max) .. "] with length " .. len) end
        if hi < 0 or hi > max then pslice("[:" .. boundstr(hi) .. ":" .. boundstr(max) .. "]") end
        if lo < 0 or lo > hi then pslice("[" .. boundstr(lo) .. ":" .. boundstr(hi) .. ":]") end
    else
        max = len
        if hi < 0 or hi > len then pslice("[:" .. boundstr(hi) .. "] with length " .. len) end
        if lo < 0 or lo > hi then pslice("[" .. boundstr(lo) .. ":" .. boundstr(hi) .. "]") end
    end
    return { arr, lo + 1, hi - lo, max - lo }
end

function R.substr(s, lo, hi)
    local n = #s
    if lo == nil then lo = 0 end
    if hi == nil then hi = n end
    if type(hi) == "table" then hi = huge end
    if type(lo) == "table" then lo = huge end
    if hi < 0 or hi > n then pslice("[:" .. boundstr(hi) .. "] with length " .. n) end
    if lo < 0 or lo > hi then pslice("[" .. boundstr(lo) .. ":" .. boundstr(hi) .. "]") end
    return ssub(s, lo + 1, hi)
end

function R.slicearr(s, n)
    if s[3] < n then
        throw(mkpanic(nil, "cannot convert slice with length " .. s[3] .. " to array or pointer to array with length " .. n, true, 3))
    end
    local t = {}
    local arr, off = s[1], s[2]
    for i = 1, n do t[i] = arr[off + i - 1] end
    return t
end

function R.slicearrp(s, n)
    if s == NILS and n == 0 then return nil end
    if s[3] < n then
        throw(mkpanic(nil, "cannot convert slice with length " .. s[3] .. " to array or pointer to array with length " .. n, true, 3))
    end
    if s[2] == 1 then return s[1] end
    return R.slicearr(s, n)
end

function R.copy(dst, src)
    local n = dst[3]
    if src[3] < n then n = src[3] end
    if n == 0 then return 0 end
    local da, doff, sa, soff = dst[1], dst[2], src[1], src[2]
    if da == sa and doff > soff then
        if tmove then
            tmove(sa, soff, soff + n - 1, doff, da)
        else
            for i = n, 1, -1 do da[doff + i - 1] = sa[soff + i - 1] end
        end
    elseif da == sa then
        if tmove then
            tmove(sa, soff, soff + n - 1, doff, da)
        else
            for i = 1, n do da[doff + i - 1] = sa[soff + i - 1] end
        end
    else
        copyrange(sa, soff, n, da, doff)
    end
    return n
end

function R.copyc(dst, src, cp)
    local n = dst[3]
    if src[3] < n then n = src[3] end
    local da, doff, sa, soff = dst[1], dst[2], src[1], src[2]
    local tmp = {}
    for i = 1, n do
        tmp[i] = cp(sa[soff + i - 1])
        steps(i)
    end
    copyrange(tmp, 1, n, da, doff)
    return n
end

function R.copystr(dst, s)
    local n = dst[3]
    if #s < n then n = #s end
    local da, doff = dst[1], dst[2]
    for i = 1, n do
        da[doff + i - 1] = sbyte(s, i)
        steps(i)
    end
    return n
end

function R.array(n, z)
    local t = {}
    for i = 1, n do
        t[i] = z
        steps(i)
    end
    return t
end

function R.arrayf(n, f)
    local t = {}
    for i = 1, n do
        t[i] = f()
        steps(i)
    end
    return t
end

function R.copyarr(a, n)
    local t = {}
    copyrange(a, 1, n, t, 1)
    return t
end

function R.copyarrf(a, n, cp)
    local t = {}
    for i = 1, n do
        t[i] = cp(a[i])
        steps(i)
    end
    return t
end

function R.sclear(s, z)
    local arr, off = s[1], s[2]
    for i = 0, s[3] - 1 do
        arr[off + i] = z
        steps(i + 1)
    end
end

function R.sclearf(s, f)
    local arr, off = s[1], s[2]
    for i = 0, s[3] - 1 do
        arr[off + i] = f()
        steps(i + 1)
    end
end

R.byte = sbyte

local function decode(s, i)
    local c = sbyte(s, i)
    if c == nil then return 65533, 0 end
    if c < 0x80 then return c, 1 end
    local c1 = sbyte(s, i + 1)
    if c >= 0xC2 and c <= 0xDF then
        if c1 and c1 >= 0x80 and c1 <= 0xBF then return (c - 0xC0) * 64 + (c1 - 0x80), 2 end
        return 65533, 1
    end
    if c >= 0xE0 and c <= 0xEF then
        local lo, hi = 0x80, 0xBF
        if c == 0xE0 then lo = 0xA0 elseif c == 0xED then hi = 0x9F end
        if not c1 or c1 < lo or c1 > hi then return 65533, 1 end
        local c2 = sbyte(s, i + 2)
        if not c2 or c2 < 0x80 or c2 > 0xBF then return 65533, 1 end
        return (c - 0xE0) * 4096 + (c1 - 0x80) * 64 + (c2 - 0x80), 3
    end
    if c >= 0xF0 and c <= 0xF4 then
        local lo, hi = 0x80, 0xBF
        if c == 0xF0 then lo = 0x90 elseif c == 0xF4 then hi = 0x8F end
        if not c1 or c1 < lo or c1 > hi then return 65533, 1 end
        local c2 = sbyte(s, i + 2)
        if not c2 or c2 < 0x80 or c2 > 0xBF then return 65533, 1 end
        local c3 = sbyte(s, i + 3)
        if not c3 or c3 < 0x80 or c3 > 0xBF then return 65533, 1 end
        return (c - 0xF0) * 262144 + (c1 - 0x80) * 4096 + (c2 - 0x80) * 64 + (c3 - 0x80), 4
    end
    return 65533, 1
end
R.decode = decode

local function encode(r)
    if type(r) == "table" then r = -1 end
    if r < 0 or r > 0x10FFFF or (r >= 0xD800 and r <= 0xDFFF) then r = 0xFFFD end
    if r < 0x80 then return schar(r) end
    if r < 0x800 then return schar(0xC0 + floor(r / 64), 0x80 + r % 64) end
    if r < 0x10000 then return schar(0xE0 + floor(r / 4096), 0x80 + floor(r / 64) % 64, 0x80 + r % 64) end
    return schar(0xF0 + floor(r / 262144), 0x80 + floor(r / 4096) % 64, 0x80 + floor(r / 64) % 64, 0x80 + r % 64)
end
R.encode = encode
R.runestr = encode

function R.bytesstr(b)
    local n = b[3]
    if n == 0 then return "" end
    local arr, off = b[1], b[2]
    if n <= 4000 then return schar(unpack(arr, off, off + n - 1)) end
    local parts = {}
    local i = 0
    while i < n do
        local k = n - i
        if k > 4000 then k = 4000 end
        parts[#parts + 1] = schar(unpack(arr, off + i, off + i + k - 1))
        i = i + k
        steps(#parts)
    end
    return concat(parts)
end

function R.strbytes(s)
    local n = #s
    local t = { sbyte(s, 1, n > 4000 and 4000 or n) }
    if n > 4000 then
        for i = 4001, n do
            t[i] = sbyte(s, i)
            steps(i)
        end
    end
    return { t, 1, n, roundupsize(n) }
end

function R.strrunes(s)
    local t, i, n, k = {}, 1, #s, 0
    while i <= n do
        local r, size = decode(s, i)
        k = k + 1
        t[k] = r
        i = i + size
        steps(k)
    end
    return { t, 1, k, k == 0 and 0 or floor(roundupsize(k * 4) / 4) }
end

function R.runesstr(r)
    local parts = {}
    local arr, off = r[1], r[2]
    for i = 0, r[3] - 1 do
        parts[#parts + 1] = encode(arr[off + i])
        steps(i + 1)
    end
    return concat(parts)
end

function R.makem() return { {}, 0, nil, mp = true } end

local function nilmap() throw(mkpanic(nil, "assignment to entry in nil map", "plain", 3)) end

function R.mset(m, k, v)
    local h = m[1]
    if h[k] == nil then
        if m == NILM then nilmap() end
        m[2] = m[2] + 1
    end
    h[k] = v
end

function R.msetk(m, ck, k, v)
    local h = m[1]
    if h[ck] == nil then
        if m == NILM then nilmap() end
        m[2] = m[2] + 1
        local o = m[3]
        if not o then
            o = {}
            m[3] = o
        end
        o[ck] = k
    end
    h[ck] = v
end

function R.mdel(m, k)
    local h = m[1]
    if h[k] ~= nil then
        h[k] = nil
        m[2] = m[2] - 1
        local o = m[3]
        if o then o[k] = nil end
    end
end

function R.mclear(m)
    if m == NILM then return end
    m[1] = {}
    m[2] = 0
    m[3] = nil
end

function R.mkeys(m)
    local ks, n = {}, 0
    for k in next, m[1] do
        n = n + 1
        ks[n] = k
    end
    return ks, n
end

function R.unnil(v)
    if v == NILV then return nil end
    return v
end

function R.tonilv(v)
    if v == nil then return NILV end
    return v
end

local NILKEY = {}
local nanmt = { __tostring = function() return "NaN" end }

function R.fkey(f)
    if f ~= f then return setmetatable({}, nanmt) end
    if f == 0 then return 0 end
    return f
end

local skey

local function serialize(v, d, out)
    local k = d.k
    if k == "struct" then
        out[#out + 1] = "{"
        for i, f in ipairs(d.f) do
            if f.n ~= "_" then serialize(v[i], f.t, out) end
            out[#out + 1] = ","
        end
        out[#out + 1] = "}"
    elseif k == "array" then
        out[#out + 1] = "["
        for i = 1, d.len do
            serialize(v[i], d.e, out)
            out[#out + 1] = ","
        end
        out[#out + 1] = "]"
    elseif k == "string" then
        out[#out + 1] = #v .. ":" .. v
    elseif k == "iface" then
        if v == nil then out[#out + 1] = "nil" else
            local dd = typeof(v)
            out[#out + 1] = tostring(dd) .. "="
            serialize(unbox(v), dd, out)
        end
    elseif k == "float64" or k == "float32" then
        if v ~= v then out[#out + 1] = "NaN" .. tostring({}) elseif v == 0 then out[#out + 1] = "0" else out[#out + 1] = sfmt("%.17g", v) end
    elseif k == "complex128" or k == "complex64" then
        out[#out + 1] = sfmt("%.17g,%.17g", v[1], v[2])
    elseif k == "bool" then
        out[#out + 1] = v and "t" or "f"
    elseif k == "ptr" or k == "chan" or k == "unsafeptr" then
        out[#out + 1] = v == nil and "nil" or tostring(v)
    elseif k == "slice" or k == "map" or k == "func" then
        throw(mkpanic(nil, "hash of unhashable type " .. d.n, true, 4))
    else
        out[#out + 1] = type(v) == "table" and itoa(v) or sfmt("%.17g", v)
    end
end

skey = function(v, d)
    local out = {}
    serialize(v, d, out)
    return concat(out)
end
R.skey = skey

function R.ikey(x)
    if x == nil then return NILKEY end
    local t = type(x)
    if t ~= "table" then return x end
    local d = x.d
    if d == TINT then return x.v end
    local k = d.k
    if k == "ptr" or k == "chan" then return x.v == nil and d or x.v end
    if not d.cmp then throw(mkpanic(nil, "hash of unhashable type " .. d.n, true, 3)) end
    return "\0" .. d.n .. "\0" .. skey(x.v, d)
end

function R.maplit(kk, kdesc, pairs)
    local m = { {}, 0, nil, mp = true }
    for i = 1, #pairs, 2 do
        local k, v = pairs[i], pairs[i + 1]
        if kk == "plain" then
            R.mset(m, k, v)
        elseif kk == "float" then
            R.msetk(m, R.fkey(k), k, v)
        elseif kk == "iface" then
            R.msetk(m, R.ikey(k), k, v)
        else
            R.msetk(m, skey(k, kdesc), k, v)
        end
    end
    return m
end

R.C0 = { 0, 0 }
function R.complex(re, im) return { re, im } end
function R.cadd(a, b) return { a[1] + b[1], a[2] + b[2] } end
function R.csub(a, b) return { a[1] - b[1], a[2] - b[2] } end
function R.cmul(a, b) return { a[1] * b[1] - a[2] * b[2], a[1] * b[2] + a[2] * b[1] } end
function R.cdiv(a, b)
    local d = b[1] * b[1] + b[2] * b[2]
    return { (a[1] * b[1] + a[2] * b[2]) / d, (a[2] * b[1] - a[1] * b[2]) / d }
end
function R.cneg(a) return { -a[1], -a[2] } end
function R.ceq(a, b) return a[1] == b[1] and a[2] == b[2] end
function R.c64(a) return { R.f32(a[1]), R.f32(a[2]) } end

local spack, sunpack = string.pack, string.unpack
function R.f32(x)
    if x ~= x or x == huge or x == -huge then return x end
    local ok, v = pcall(function() return (sunpack("f", spack("f", x))) end)
    if ok then return v end
    return x > 0 and huge or -huge
end

function R.min(a, ...)
    for i = 1, select("#", ...) do
        local b = select(i, ...)
        if b < a then a = b end
    end
    return a
end
function R.max(a, ...)
    for i = 1, select("#", ...) do
        local b = select(i, ...)
        if b > a then a = b end
    end
    return a
end
function R.fmin(a, ...)
    for i = 1, select("#", ...) do
        local b = select(i, ...)
        if a ~= a or b ~= b then return 0 / 0 end
        if b < a then a = b end
    end
    return a
end
function R.fmax(a, ...)
    for i = 1, select("#", ...) do
        local b = select(i, ...)
        if a ~= a or b ~= b then return 0 / 0 end
        if b > a then a = b end
    end
    return a
end

local errbuf = ""

local function display(s)
    if not term or not s:find("[\128-\255]") then return s end
    local out, i, n = {}, 1, #s
    while i <= n do
        local c = sbyte(s, i)
        if c < 0x80 then
            local j = s:find("[\128-\255]", i) or n + 1
            out[#out + 1] = ssub(s, i, j - 1)
            i = j
        else
            local r, size = decode(s, i)
            if r < 256 and not (r == 65533 and size == 1) then
                out[#out + 1] = schar(r)
            elseif r == 0x2026 then
                out[#out + 1] = "..."
            else
                out[#out + 1] = "?"
            end
            i = i + size
        end
    end
    return concat(out)
end

R.display = display

local function flusherr()
    if errbuf ~= "" then
        printError(display(errbuf))
        errbuf = ""
    end
end

function R.stdout(s)
    if s == "" then return end
    flusherr()
    write(display(s))
end

function R.stderr(s)
    errbuf = errbuf .. s
    while true do
        local i = errbuf:find("\n", 1, true)
        if not i then break end
        printError(display(ssub(errbuf, 1, i - 1)))
        errbuf = ssub(errbuf, i + 1)
    end
end

function R.flush() flusherr() end

local printInts = { int = false, int8 = false, int16 = false, int32 = false, int64 = false, uint = true, uint8 = true,
    uint16 = true, uint32 = true, uint64 = true, uintptr = true, }

local function builtinText(x)
    if x == nil then return "nil" end
    local t = type(x)
    if t == "string" then return x end
    if t == "boolean" then return x and "true" or "false" end
    if t == "number" then return itoa(x) end
    local d, v = x.d, x.v
    local k = d.k
    if printInts[k] ~= nil then return itoa(v, printInts[k]) end
    if k == "float64" or k == "float32" then return R.pkg("fmt").runtimefloat(v) end
    if k == "complex128" or k == "complex64" then
        local rf = R.pkg("fmt").runtimefloat
        return "(" .. rf(v[1]) .. rf(v[2]) .. "i)"
    end
    if k == "string" then return v end
    if k == "bool" then return v and "true" or "false" end
    if k == "slice" then return "[" .. v[3] .. "/" .. v[4] .. "]0xc000010000" end
    if v == nil then return "0x0" end
    return "0xc000010000"
end

function R.print(...)
    local parts = {}
    for i = 1, select("#", ...) do parts[i] = builtinText((select(i, ...))) end
    R.stderr(concat(parts))
end

function R.println(...)
    local parts = {}
    for i = 1, select("#", ...) do parts[i] = builtinText((select(i, ...))) end
    R.stderr(concat(parts, " ") .. "\n")
end

local loaded = {}
function R.pkg(path)
    local m = loaded[path]
    if m then return m end
    m = require("cc.internal.golang." .. path:gsub("/", "_"))
    loaded[path] = m
    return m
end

local BLOCK, YIELD, ANY = {}, {}, {}
local runq, rhead, rtail = {}, 1, 0
local cur
local nextid = 0
local waiting = {}
local nwaiting = 0
local timers = {}
local vclock = 0
local mainG
local realtime = false

local function push(g, ...)
    rtail = rtail + 1
    runq[rtail] = g
    g.rv = table.pack(...)
end

local function pop()
    if rhead > rtail then return nil end
    local g = runq[rhead]
    runq[rhead] = nil
    rhead = rhead + 1
    return g
end

local TERM = {}

local function park()
    local v = co_yield(BLOCK)
    if v == TERM then error("Terminated", 0) end
    return v
end
R.park = park

local function ready(g, ...) push(g, ...) end
R.ready = ready

local function current() return cur end
R.current = current

local goexit = {}

local handler

local function gobody(f, ...)
    local ok, e = xpcall(f, handler, ...)
    if not ok then error(e, 0) end
end

local live = 0

function R.go(f, ...)
    nextid = nextid + 1
    live = live + 1
    local g = { id = nextid, panics = {}, parent = cur and cur.id or 1 }
    local at = debug.getinfo(2, "Sl")
    if at and at.source == prog.chunk then g.createdAt = { at.currentline, at.linedefined } end
    local args = table.pack(f, ...)
    g.co = co_create(function() return gobody(unpack(args, 1, args.n)) end)
    push(g)
    return g
end

function R.gosched()
    push(cur)
    park()
end

function R.numgoroutine() return live end

local function epochms()
    if not os.epoch then return nil end
    local ok, ms = pcall(os.epoch, "utc")
    if ok and type(ms) == "number" then return ms end
    return nil
end

local function now()
    local ms = epochms()
    if realtime and ms then return ms / 1000 end
    return (ms and ms / 1000 or 1257894000) + vclock
end
R.now = now

function R.wallnanos()
    local ms = epochms()
    local base = iadd(imul(floor(ms or 1257894000000), 1000000), 0)
    if realtime and ms then return base end
    return iadd(base, floor(vclock * 1e9 + 0.5))
end

local function cpuclock()
    if not os.clock then return 0 end
    local ok, t = pcall(os.clock)
    if ok and type(t) == "number" then return t end
    return 0
end

local function monotime()
    if realtime then return cpuclock() end
    return vclock
end
R.monotime = monotime

local function addtimer(seconds, g, fn)
    local t = { at = monotime() + seconds, g = g, fn = fn }
    if realtime then t.id = os.startTimer(seconds) end
    timers[#timers + 1] = t
    return t
end
R.addtimer = addtimer

function R.stoptimer(t)
    for i = 1, #timers do
        if timers[i] == t then
            table.remove(timers, i)
            if t.id and os.cancelTimer then os.cancelTimer(t.id) end
            return true
        end
    end
    return false
end

local function firetimer(t)
    if t.g then ready(t.g) end
    if t.fn then t.fn() end
end

function R.sleep(seconds)
    if seconds <= 0 then
        R.gosched()
        return
    end
    addtimer(seconds, cur, nil)
    park()
end

local function isfatal(e)
    if getmetatable(e) == EXIT or e == goexit then return true end
    if type(e) == "string" then
        return e:find("Terminated", 1, true) ~= nil or e:find("Too long without", 1, true) ~= nil
    end
    return getmetatable(e) == PANIC and e.fatal
end

local function topanic(e, level)
    if getmetatable(e) == PANIC or getmetatable(e) == EXIT or e == goexit then return e end
    if type(e) == "string" then
        if e:find("Terminated", 1, true) or e:find("Too long without", 1, true) then return e end
        local msg = e:gsub("^[^:]*:%d+: ", "")
        local nilvalue = msg:find("a nil value", 1, true) ~= nil
        if msg:find("attempt to index", 1, true) or msg:find("attempt to compare nil", 1, true)
            or (nilvalue and (msg:find("attempt to call", 1, true) or msg:find("attempt to perform arithmetic", 1, true)
                or msg:find("attempt to get length", 1, true) or msg:find("attempt to concatenate", 1, true))) then
            local p = mkpanic(nil, "invalid memory address or nil pointer dereference", "nil", level or 3)
            p.luaerr = e
            return p
        end
        if msg:find("stack overflow") then
            local p = mkpanic(nil, "stack overflow", "fatal", level or 3)
            p.fatalmsg = "stack overflow"
            return p
        end
        local p = mkpanic(nil, msg, "lua", level or 3)
        p.luaerr = e
        return p
    end
    return mkpanic(e, nil, false, level or 3)
end

handler = function(e) return topanic(e, 3) end
R.handler = handler

throw = function(p) error(p, 0) end
R.throw = throw

function R.panic(v)
    if v == nil then
        throw(mkpanic(nil, "panic called with nil argument", "nilpanic", 3))
    end
    throw(mkpanic(v, nil, false, 3))
end

function R.run(D, body)
    local ok, err = xpcall(body, handler)
    local p = nil
    if not ok then
        if getmetatable(err) == EXIT then
            error(err, 0)
        end
        p = err
    end
    local g = cur
    for i = #D, 1, -1 do
        local d = D[i]
        D[i] = nil
        local saved = g and g.panic
        if g then
            if type(p) == "table" and getmetatable(p) == PANIC and not isfatal(p) then
                g.panic = p
            else
                g.panic = nil
            end
        end
        local ok2, err2 = xpcall(function() return d[1](unpack(d, 2, d.n + 1)) end, handler)
        if g then g.panic = saved end
        if p ~= nil and type(p) == "table" and p.recovered then p = nil end
        if not ok2 then
            if getmetatable(err2) == EXIT then error(err2, 0) end
            if p ~= nil and getmetatable(err2) == PANIC and getmetatable(p) == PANIC then err2.prev = p end
            p = err2
        end
    end
    if p ~= nil then error(p, 0) end
end
runner = R.run

function R.recover()
    local g = cur
    if not g then return nil end
    local p = g.panic
    if p == nil or p.recovered then return nil end
    p.recovered = true
    g.panic = nil
    return R.panicvalue(p)
end

local rterr = { k = "string", n = "runtime.Error", size = 16, cmp = true, err = true }
local boundsErr = { k = "struct", n = "runtime.boundsError", size = 24, cmp = true, err = true }
local plainErr = { k = "string", n = "runtime.errorString", size = 16, cmp = true, err = true }
local nilPanicErr = { k = "struct", n = "*runtime.PanicNilError", size = 8, cmp = true, err = true }
for _, d in ipairs({ rterr, boundsErr, plainErr, nilPanicErr }) do
    d.m = { Error = function(v) return v end, RuntimeError = function() end }
    d.sig = { Error = "()STRING,", RuntimeError = "()" }
end
local luaErr = { k = "string", n = "*lua.Error", size = 16, cmp = true, err = true,
    m = { Error = function(v) return v end }, sig = { Error = "()STRING," }, }
local convErr = { k = "struct", n = "*runtime.TypeAssertionError", size = 8, cmp = true, err = true,
    m = { Error = function(v) return v end, RuntimeError = function() end }, sig = { Error = "()STRING,", RuntimeError = "()" }, }

function R.panicvalue(p)
    if p.value ~= nil then return p.value end
    if p.rt == "plain" then return { d = plainErr, v = p.msg } end
    if p.rt == "conv" then return { d = convErr, v = p.msg } end
    if p.rt == "lua" then return { d = luaErr, v = p.msg } end
    if p.rt == "nilpanic" then return { d = nilPanicErr, v = p.msg } end
    if p.rt then
        local msg = "runtime error: " .. p.msg
        if p.msg:find("^index out of range") or p.msg:find("^slice bounds") then return { d = boundsErr, v = msg } end
        return { d = plainErr, v = msg }
    end
    return p.msg
end

function R.exit(code)
    error(setmetatable({ code = code }, EXIT), 0)
end

function R.goexit()
    error(goexit, 0)
end

local CHAN = {}
CHAN.__index = CHAN

function R.makech(cap)
    if type(cap) ~= "number" or cap < 0 then throw(mkpanic(nil, "makechan: size out of range", true, 3)) end
    return setmetatable({ cap = cap, buf = {}, head = 1, count = 0, closed = false, recvq = {}, sendq = {} }, CHAN)
end

function R.chlen(ch) if ch == nil then return 0 end return ch.count end
function R.chcap(ch) if ch == nil then return 0 end return ch.cap end

local function popwaiter(q)
    while #q > 0 do
        local w = table.remove(q, 1)
        if not w.sel or not w.sel.done then
            if w.sel then w.sel.done = true end
            return w
        end
    end
    return nil
end

local function blockforever(why)
    cur.why = why
    park()
end

local function bufpush(ch, v)
    ch.buf[ch.head + ch.count] = v
    ch.count = ch.count + 1
end

local function bufpop(ch)
    local v = ch.buf[ch.head]
    ch.buf[ch.head] = nil
    ch.head = ch.head + 1
    ch.count = ch.count - 1
    return v
end

local function sendclosed() throw(mkpanic(nil, "send on closed channel", "plain", 4)) end

function R.send(ch, v)
    if ch == nil then blockforever("chan send (nil chan)") return end
    if ch.closed then sendclosed() end
    local r = popwaiter(ch.recvq)
    if r then
        r.v, r.ok = v, true
        if r.sel then r.sel.fired = r.i end
        ready(r.g)
        return
    end
    if ch.count < ch.cap then
        bufpush(ch, v)
        return
    end
    local w = { g = cur, v = v }
    ch.sendq[#ch.sendq + 1] = w
    cur.why = "chan send"
    park()
    if w.closed then sendclosed() end
end

local function tryrecv(ch, zero)
    if ch.count > 0 then
        local v = bufpop(ch)
        local s = popwaiter(ch.sendq)
        if s then
            bufpush(ch, s.v)
            if s.sel then s.sel.fired = s.i end
            ready(s.g)
        end
        return true, v, true
    end
    local s = popwaiter(ch.sendq)
    if s then
        if s.sel then s.sel.fired = s.i end
        ready(s.g)
        return true, s.v, true
    end
    if ch.closed then return true, zero, false end
    return false
end

function R.recv2(ch, zero)
    if ch == nil then blockforever("chan receive (nil chan)") return zero, false end
    local done, v, ok = tryrecv(ch, zero)
    if done then return v, ok end
    local w = { g = cur, zero = zero }
    ch.recvq[#ch.recvq + 1] = w
    cur.why = "chan receive"
    park()
    return w.v, w.ok
end

function R.recv(ch, zero)
    local v = R.recv2(ch, zero)
    return v
end

function R.close(ch)
    if ch == nil then throw(mkpanic(nil, "close of nil channel", "plain", 3)) end
    if ch.closed then throw(mkpanic(nil, "close of closed channel", "plain", 3)) end
    ch.closed = true
    while true do
        local r = popwaiter(ch.recvq)
        if not r then break end
        r.v, r.ok = r.zero, false
        if r.sel then r.sel.fired = r.i end
        ready(r.g)
    end
    while true do
        local s = popwaiter(ch.sendq)
        if not s then break end
        s.closed = true
        if s.sel then s.sel.fired = s.i end
        ready(s.g)
    end
end

function R.select(cases, hasDefault)
    local n = #cases
    local order = {}
    for i = 1, n do order[i] = i end
    for i = n, 2, -1 do
        local j = math.random(i)
        order[i], order[j] = order[j], order[i]
    end
    for k = 1, n do
        local i = order[k]
        local c = cases[i]
        local ch = c[1]
        if ch ~= nil then
            if c[2] then
                if ch.closed then sendclosed() end
                local r = popwaiter(ch.recvq)
                if r then
                    r.v, r.ok = c[3], true
                    if r.sel then r.sel.fired = r.i end
                    ready(r.g)
                    return i
                end
                if ch.count < ch.cap then
                    bufpush(ch, c[3])
                    return i
                end
            else
                local done, v, ok = tryrecv(ch, c[3])
                if done then return i, v, ok end
            end
        end
    end
    if hasDefault then return 0 end
    if n == 0 then blockforever("select (no cases)") end
    local sel = { done = false }
    local waiters = {}
    local any = false
    for i = 1, n do
        local c = cases[i]
        local ch = c[1]
        if ch ~= nil then
            any = true
            local w = { g = cur, sel = sel, i = i, v = c[2] and c[3] or nil, zero = c[3] }
            waiters[i] = w
            if c[2] then ch.sendq[#ch.sendq + 1] = w else ch.recvq[#ch.recvq + 1] = w end
        end
    end
    if not any then blockforever("select (no cases)") end
    cur.why = "select"
    park()
    local i = sel.fired
    for j = 1, n do
        local c = cases[j]
        local ch = c[1]
        if ch ~= nil and j ~= i then
            local q = c[2] and ch.sendq or ch.recvq
            for k = #q, 1, -1 do if q[k] == waiters[j] then table.remove(q, k) end end
        end
    end
    local w = waiters[i]
    if cases[i][2] then
        if w.closed then sendclosed() end
        return i
    end
    return i, w.v, w.ok
end

local function fatalerror(msg)
    local p = mkpanic(nil, msg, "fatal", 4)
    p.fatal = true
    p.fatalmsg = msg
    throw(p)
end
R.fatalerror = fatalerror

function R.lock(m)
    if not m[1] then
        m[1] = true
        return
    end
    local q = m[2]
    if q == nil then
        q = {}
        m[2] = q
    end
    q[#q + 1] = cur
    cur.why = "sync.Mutex.Lock"
    park()
end

function R.trylock(m)
    if m[1] then return false end
    m[1] = true
    return true
end

function R.unlock(m)
    if not m[1] then fatalerror("sync: unlock of unlocked mutex") end
    local q = m[2]
    if q and #q > 0 then
        ready(table.remove(q, 1))
        return
    end
    m[1] = false
end

local function rwwake(rw)
    local q = rw[4]
    if not q then return end
    while #q > 0 do
        local w = q[1]
        if w.write then
            if rw[2] == 0 and not rw[3] then
                table.remove(q, 1)
                rw[3] = true
                ready(w.g)
            end
            return
        end
        if rw[3] then return end
        table.remove(q, 1)
        rw[2] = rw[2] + 1
        ready(w.g)
    end
end

function R.rlock(rw)
    local q = rw[4]
    if not rw[3] and (q == nil or #q == 0) then
        rw[2] = rw[2] + 1
        return
    end
    if q == nil then
        q = {}
        rw[4] = q
    end
    q[#q + 1] = { g = cur, write = false }
    cur.why = "sync.RWMutex.RLock"
    park()
end

function R.runlock(rw)
    if rw[2] <= 0 then fatalerror("sync: RUnlock of unlocked RWMutex") end
    rw[2] = rw[2] - 1
    if rw[2] == 0 then rwwake(rw) end
end

function R.wlock(rw)
    if not rw[3] and rw[2] == 0 then
        rw[3] = true
        return
    end
    local q = rw[4]
    if q == nil then
        q = {}
        rw[4] = q
    end
    q[#q + 1] = { g = cur, write = true }
    cur.why = "sync.RWMutex.Lock"
    park()
end

function R.wunlock(rw)
    if not rw[3] then fatalerror("sync: Unlock of unlocked RWMutex") end
    rw[3] = false
    rwwake(rw)
end

function R.tryrlock(rw)
    if rw[3] then return false end
    rw[2] = rw[2] + 1
    return true
end

function R.trywlock(rw)
    if rw[3] or rw[2] > 0 then return false end
    rw[3] = true
    return true
end

function R.wgadd(wg, delta)
    wg[1] = wg[1] + delta
    if wg[1] < 0 then throw(mkpanic("sync: negative WaitGroup counter", nil, false, 3)) end
    if wg[1] == 0 then
        local q = wg[2]
        if q then
            wg[2] = nil
            for i = 1, #q do ready(q[i]) end
        end
    end
end

function R.wgwait(wg)
    if wg[1] == 0 then return end
    local q = wg[2]
    if q == nil then
        q = {}
        wg[2] = q
    end
    q[#q + 1] = cur
    cur.why = "semacquire"
    park()
end

function R.condwait(c)
    local q = c[2]
    if q == nil then
        q = {}
        c[2] = q
    end
    q[#q + 1] = cur
    cur.why = "sync.Cond.Wait"
    park()
end

function R.condsignal(c)
    local q = c[2]
    if q and #q > 0 then ready(table.remove(q, 1)) end
end

function R.condbroadcast(c)
    local q = c[2]
    if q then
        c[2] = nil
        for i = 1, #q do ready(q[i]) end
    end
end

local function gofile(line)
    if line <= prog.lines then return prog.path, line end
    local e = prog.extra[line]
    if e then return prog.files[e[1]] or "?", e[2] end
    return prog.path, line
end

local function goline(line)
    local _, l = gofile(line)
    return l
end
R.goline = goline

local function funcname(linedefined)
    local name = prog.funcs[linedefined]
    if name then return name end
    local best, bestLine = "main.main", -1
    for l, n in pairs(prog.funcs) do
        if l < linedefined and l > bestLine then best, bestLine = n, l end
    end
    return best .. ".func1"
end

local function trailer(tb, g, state)
    local lines = { "", "goroutine " .. (g and g.id or 1) .. " [" .. (state or "running") .. "]:" }
    if tb and #tb > 0 then
        for i = 1, #tb do
            local f = tb[i]
            local file, line = gofile(f[1])
            lines[#lines + 1] = funcname(f[2]) .. (i == #tb and "()" or "(...)")
            lines[#lines + 1] = "\t" .. file .. ":" .. line .. (i == #tb and " +0x1d" or "")
        end
    else
        lines[#lines + 1] = "main.main()"
        lines[#lines + 1] = "\t" .. prog.path .. ":" .. "?"
    end
    if g and g.createdAt then
        local file, line = gofile(g.createdAt[1])
        lines[#lines + 1] = "created by " .. funcname(g.createdAt[2]) .. " in goroutine " .. g.parent
        lines[#lines + 1] = "\t" .. file .. ":" .. line .. " +0x25"
    end
    return lines
end

local function panicstring(p)
    local v = p.value
    if v == nil then
        if p.rt == "plain" or p.rt == "conv" or p.rt == "nilpanic" then return p.msg end
        if p.rt == "lua" then return p.msg end
        return "runtime error: " .. tostring(p.msg)
    end
    local t = type(v)
    if t == "string" then return v end
    if t == "number" then return itoa(v) end
    if t == "boolean" then return tostring(v) end
    local d = v.d
    if d then
        local fmt = R.pkg("fmt")
        if d.err then
            local ok, s = pcall(function() return d.m.Error(v.v) end)
            if ok then return s end
        end
        if d.str then
            local ok, s = pcall(function() return d.m.String(v.v) end)
            if ok then return s end
        end
        local k = d.k
        if k == "float64" or k == "float32" then return fmt.runtimefloat(v.v) end
        if k == "string" then
            if d.named then return d.n .. "(\"" .. v.v .. "\")" end
            return v.v
        end
        if k:find("int") or k == "bool" then
            local s = type(v.v) == "boolean" and tostring(v.v) or itoa(v.v, k:sub(1, 1) == "u")
            if d.named or d ~= T[k] then return d.n .. "(" .. s .. ")" end
            return s
        end
        if k == "complex128" or k == "complex64" then return fmt.Sprint({ { v }, 1, 1, 1 }) end
        return "(" .. d.n .. ") 0xc000012345"
    end
    return tostring(v)
end
R.panicstring = panicstring

local function report(p, g)
    flusherr()
    if type(p) == "string" then return p end
    if getmetatable(p) == PANIC and p.fatal then
        printError(display("fatal error: " .. p.fatalmsg))
        for _, l in ipairs(trailer(p.tb, g, "running")) do printError(display(l)) end
        printError("exit status 2")
        return 2
    end
    if getmetatable(p) == PANIC then
        local chain = {}
        local q = p
        while q do
            table.insert(chain, 1, q)
            q = q.prev
        end
        for i, c in ipairs(chain) do
            local msg = panicstring(c)
            local suffix = ""
            if c.rt == "nil" then
                printError(display((i > 1 and "\tpanic: " or "panic: ") .. msg .. suffix))
                printError("[signal SIGSEGV: segmentation violation code=0x1 addr=0x0 pc=0x0]")
            else
                printError(display((i > 1 and "\tpanic: " or "panic: ") .. msg .. suffix))
            end
        end
        for _, l in ipairs(trailer(p.tb, g, "running")) do printError(display(l)) end
        if p.luaerr and (p.luaerr:find("golang/[%w_]+%.lua:") or rawget(_G, "golang_debug")) then
            printError("[go runtime: " .. p.luaerr .. "]")
        end
        printError("exit status 2")
        return 2
    end
    printError(tostring(p))
    printError("exit status 2")
    return 2
end

local function realms()
    local ms = epochms()
    if ms then return ms end
    return cpuclock() * 1000
end

local BREATH = 1000
local breathe = require("cc.internal.lang_breathe").breathe
local lastyield = 0

function R.tick()
    if realtime and cur and realms() - lastyield >= BREATH then R.gosched() end
end

local function stop_main()
    if not mainG or co_status(mainG.co) ~= "suspended" then return false end
    if waiting[mainG] then
        waiting[mainG] = nil
        nwaiting = nwaiting - 1
        push(mainG, "terminate")
    elseif mainG.rv then
        mainG.rv = table.pack(TERM)
    else
        push(mainG, TERM)
    end
    return true
end

local function waitevent()
    if not realtime then
        if #timers == 0 then return false end
        local best = 1
        for i = 2, #timers do if timers[i].at < timers[best].at then best = i end end
        local t = table.remove(timers, best)
        if t.at > vclock then vclock = t.at end
        firetimer(t)
        return true
    end
    if nwaiting == 0 and #timers == 0 then return false end
    local ev = table.pack(co_yield())
    lastyield = realms()
    local name = ev[1]
    if name == "timer" then
        for i = 1, #timers do
            local t = timers[i]
            if t.id == ev[2] then
                table.remove(timers, i)
                firetimer(t)
                break
            end
        end
    end
    local terminate = name == "terminate"
    local delivered = false
    for g, filter in pairs(waiting) do
        if filter == ANY or filter == name or name == "terminate" then
            waiting[g] = nil
            nwaiting = nwaiting - 1
            push(g, unpack(ev, 1, ev.n))
            delivered = true
        end
    end
    if terminate and not delivered then
        if stop_main() then return true end
        error("Terminated", 0)
    end
    return true
end

local function deadlock()
    local why = mainG and mainG.why or "chan receive"
    flusherr()
    if mainG and mainG.goexited and live == 0 then
        printError("fatal error: no goroutines (main called runtime.Goexit) - deadlock!")
        printError("exit status 2")
        return 2
    end
    printError("fatal error: all goroutines are asleep - deadlock!")
    printError("")
    printError("goroutine 1 [" .. why .. "]:")
    local tb = mainG and mainG.parkedtb
    if tb and #tb > 0 then
        for i = 1, #tb do
            local f = tb[i]
            local file, line = gofile(f[1])
            printError(funcname(f[2]) .. (i == #tb and "()" or "(...)"))
            printError("\t" .. file .. ":" .. line .. (i == #tb and " +0x1d" or ""))
        end
    else
        printError("main.main()")
        printError("\t" .. prog.path .. ":?")
    end
    printError("exit status 2")
    return 2
end

local function schedule()
    while true do
        local g = pop()
        if g then
            cur = g
            local rv = g.rv
            g.rv = nil
            local res
            if rv then res = table.pack(co_resume(g.co, unpack(rv, 1, rv.n))) else res = table.pack(co_resume(g.co)) end
            cur = nil
            if not res[1] then
                local e = topanic(res[2], 1)
                if e == goexit then
                    live = live - 1
                    if g == mainG then mainG.goexited = true end
                elseif getmetatable(e) == EXIT then
                    return e
                else
                    return { err = e, g = g }
                end
            elseif co_status(g.co) == "dead" then
                live = live - 1
                if g == mainG then return 0 end
            else
                local a = res[2]
                if a == YIELD then
                    push(g)
                elseif a ~= BLOCK then
                    waiting[g] = a == nil and ANY or a
                    nwaiting = nwaiting + 1
                end
            end
            if realtime and realms() - lastyield >= BREATH then
                local ok, err = pcall(breathe)
                lastyield = realms()
                if not ok then
                    if err ~= "Terminated" then error(err, 0) end
                    if g.rv and co_status(g.co) == "suspended" then
                        g.rv = table.pack(TERM)
                    elseif not stop_main() then
                        error("Terminated", 0)
                    end
                end
            end
        else
            if not waitevent() then return deadlock() end
        end
    end
end

local parkfn = park
park = function()
    if cur == mainG and mainG then mainG.parkedtb = traceback(3) end
    return parkfn()
end
R.park = park

R.args = {}

function R.start(main, inits, info, ...)
    prog.lines = info.lines
    prog.extra = info.extra
    prog.files = info.files
    prog.funcs = info.funcs
    prog.chunk = info.chunk
    local p = (prog.chunk and prog.chunk:sub(1, 1) == "@" and prog.chunk:sub(2)) or "main.go"
    prog.path = p
    R.args = { p, ... }
    realtime = coroutine.isyieldable and coroutine.isyieldable() and os.startTimer ~= nil or false
    lastyield = realms()
    runq, rhead, rtail = {}, 1, 0
    waiting, nwaiting, timers = {}, 0, {}
    live, nextid = 0, 0
    errbuf = ""
    if main == nil then
        printError("function main is undeclared in the main package")
        return 2
    end
    mainG = R.go(function()
        for i = 1, #inits do inits[i]() end
        main()
    end)
    local result = schedule()
    flusherr()
    if type(result) == "number" then return result end
    if getmetatable(result) == EXIT then
        flusherr()
        if result.code ~= 0 then printError("exit status " .. result.code) end
        return result.code
    end
    local e, g = result.err, result.g
    if type(e) == "string" then
        error(e, 0)
    end
    return report(e, g)
end

return R
