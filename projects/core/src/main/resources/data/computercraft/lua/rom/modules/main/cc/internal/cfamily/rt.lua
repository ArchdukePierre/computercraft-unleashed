-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The run-time library of the C and C++ compilers: memory, integer arithmetic and program start-up.

Memory is a set of tables indexed by byte address, one per kind of cell (bytes, 16-bit, signed and unsigned 32-bit,
float, signed and unsigned 64-bit, double). A value is stored at its first byte. Reading a cell that is not there,
or writing one where another kind of cell lives, goes through a slow path that works byte by byte, so programs may
look at any object through `char *` or a union.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may be removed or changed at any time.

@local
]]

local floor, fmod, huge = math.floor, math.fmod, math.huge
local band, bor, bxor = bit32.band, bit32.bor, bit32.bxor
local spack, sunpack, schar, sbyte, ssub = string.pack, string.unpack, string.char, string.byte, string.sub
local concat = table.concat
local type, rawget, rawset, setmetatable, error, tostring = type, rawget, rawset, setmetatable, error, tostring

local TWO32, TWO31, TWO53, TWO16 = 4294967296, 2147483648, 9007199254740992, 65536

local K8, K16, KI32, KU32, KF32, KI64, KU64, KF64, KMIX = 1, 2, 3, 4, 5, 6, 7, 8, 9
local SIZE = { 1, 2, 4, 4, 4, 8, 8, 8 }

local HEAP_BASE = 4294967296
local STACK_BASE = 17592186044416
local RT_DATA = 983040

local M = {}

local SIGNAL = {}

local SMT, UMT = {}, {}

local function box(hi, lo, mt)
    return setmetatable({ hi, lo }, mt)
end

local function canon_s(hi, lo)
    if hi >= TWO31 then
        local h = hi - TWO32
        if h >= -2097152 then return h * TWO32 + lo end
        return box(hi, lo, SMT)
    end
    if hi < 2097152 then return hi * TWO32 + lo end
    return box(hi, lo, SMT)
end

local function canon_u(hi, lo)
    if hi < 2097152 then return hi * TWO32 + lo end
    return box(hi, lo, UMT)
end

local function halves(v)
    if type(v) == "table" then return v[1], v[2] end
    local lo = v % TWO32
    local hi = ((v - lo) / TWO32) % TWO32
    return hi, lo
end

local function mullo32(x, y)
    local xl = x % TWO16
    local xh = (x - xl) / TWO16
    return (xl * y + (xh * y % TWO16) * TWO16) % TWO32
end

local function mul32x32(x, y)
    local xl = x % TWO16
    local xh = (x - xl) / TWO16
    local yl = y % TWO16
    local yh = (y - yl) / TWO16
    local ll = xl * yl
    local lh = xl * yh
    local hl = xh * yl
    local hh = xh * yh
    local mid = lh + hl
    local midl = mid % TWO16
    local midh = (mid - midl) / TWO16
    local lo = ll + midl * TWO16
    local carry = 0
    if lo >= TWO32 then
        carry = floor(lo / TWO32)
        lo = lo % TWO32
    end
    return hh + midh + carry, lo
end

local function add64(ahi, alo, bhi, blo)
    local lo = alo + blo
    local c = 0
    if lo >= TWO32 then
        lo = lo - TWO32
        c = 1
    end
    return (ahi + bhi + c) % TWO32, lo
end

local function sub64(ahi, alo, bhi, blo)
    local lo = alo - blo
    local b = 0
    if lo < 0 then
        lo = lo + TWO32
        b = 1
    end
    return (ahi - bhi - b) % TWO32, lo
end

local function mul64(ahi, alo, bhi, blo)
    local hi, lo = mul32x32(alo, blo)
    hi = (hi + mullo32(ahi, blo) + mullo32(alo, bhi)) % TWO32
    return hi, lo
end

local function neg64(hi, lo)
    return sub64(0, 0, hi, lo)
end

local function ult64(ahi, alo, bhi, blo)
    return ahi < bhi or ahi == bhi and alo < blo
end

local function slt64(ahi, alo, bhi, blo)
    local as, bs = ahi >= TWO31, bhi >= TWO31
    if as ~= bs then return as end
    return ahi < bhi or ahi == bhi and alo < blo
end

local function shl64(hi, lo, n)
    if n == 0 then return hi, lo end
    if n >= 64 then return 0, 0 end
    if n >= 32 then return (lo * 2 ^ (n - 32)) % TWO32, 0 end
    local p = 2 ^ n
    local carry = floor(lo * p / TWO32)
    return (hi * p + carry) % TWO32, (lo * p) % TWO32
end

local function shr64(hi, lo, n, arith)
    if n == 0 then return hi, lo end
    local neg = arith and hi >= TWO31
    if n >= 64 then
        if neg then return TWO32 - 1, TWO32 - 1 end
        return 0, 0
    end
    local nhi, nlo
    if n >= 32 then
        nlo = floor(hi / 2 ^ (n - 32))
        nhi = 0
        if neg then
            nlo = nlo + (TWO32 - 2 ^ (64 - n))
            nhi = TWO32 - 1
        end
        return nhi, nlo % TWO32
    end
    local p = 2 ^ n
    nlo = floor(lo / p) + (hi % p) * 2 ^ (32 - n)
    nhi = floor(hi / p)
    if neg then nhi = nhi + (TWO32 - 2 ^ (32 - n)) end
    return nhi % TWO32, nlo % TWO32
end

local function udivmod64(ahi, alo, bhi, blo)
    if bhi == 0 and ahi == 0 then
        local q = floor(alo / blo)
        return 0, q, 0, alo - q * blo
    end
    if bhi == 0 and blo < 2097152 then
        local r = ahi % blo
        local qhi = (ahi - r) / blo
        local l1 = floor(alo / TWO16)
        local l0 = alo % TWO16
        local x = r * TWO16 + l1
        local q1 = floor(x / blo)
        r = x - q1 * blo
        x = r * TWO16 + l0
        local q0 = floor(x / blo)
        r = x - q0 * blo
        return qhi, q1 * TWO16 + q0, 0, r
    end
    local qhi, qlo, rhi, rlo = 0, 0, 0, 0
    for i = 63, 0, -1 do
        rhi, rlo = shl64(rhi, rlo, 1)
        local bit
        if i >= 32 then bit = floor(ahi / 2 ^ (i - 32)) % 2 else bit = floor(alo / 2 ^ i) % 2 end
        rlo = rlo + bit
        if not ult64(rhi, rlo, bhi, blo) then
            rhi, rlo = sub64(rhi, rlo, bhi, blo)
            if i >= 32 then qhi = qhi + 2 ^ (i - 32) else qlo = qlo + 2 ^ i end
        end
    end
    return qhi, qlo, rhi, rlo
end

local function udec64(hi, lo)
    if hi < 2097152 then return string.format("%d", hi * TWO32 + lo) end
    local parts = {}
    while hi > 0 or lo >= 1000000000 do
        local qhi, qlo, _, r = udivmod64(hi, lo, 0, 1000000000)
        parts[#parts + 1] = string.format("%09d", r)
        hi, lo = qhi, qlo
    end
    local out = { tostring(floor(lo)) }
    for i = #parts, 1, -1 do out[#out + 1] = parts[i] end
    return concat(out)
end

local function sdec64(hi, lo)
    if hi >= TWO31 then
        local nh, nl = neg64(hi, lo)
        return "-" .. udec64(nh, nl)
    end
    return udec64(hi, lo)
end

local function mt_of(a, b)
    if type(a) == "table" then return getmetatable(a) end
    return getmetatable(b)
end

local function binop(f)
    return function(a, b)
        local mt = mt_of(a, b)
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        local hi, lo = f(ahi, alo, bhi, blo)
        if mt == UMT then return canon_u(hi, lo) end
        return canon_s(hi, lo)
    end
end

local function box_tonumber(v)
    if type(v) ~= "table" then return v end
    local hi, lo = v[1], v[2]
    if getmetatable(v) == SMT and hi >= TWO31 then return (hi - TWO32) * TWO32 + lo end
    return hi * TWO32 + lo
end

for _, mt in ipairs { SMT, UMT } do
    mt.__add = binop(add64)
    mt.__sub = binop(sub64)
    mt.__mul = binop(mul64)
    mt.__unm = function(a)
        local hi, lo = neg64(a[1], a[2])
        if getmetatable(a) == UMT then return canon_u(hi, lo) end
        return canon_s(hi, lo)
    end
    mt.__eq = function(a, b) return a[1] == b[1] and a[2] == b[2] end
    mt.__tostring = function(a)
        if getmetatable(a) == UMT then return udec64(a[1], a[2]) end
        return sdec64(a[1], a[2])
    end
end

SMT.__lt = function(a, b)
    local ahi, alo = halves(a)
    local bhi, blo = halves(b)
    return slt64(ahi, alo, bhi, blo)
end
SMT.__le = function(a, b)
    local ahi, alo = halves(a)
    local bhi, blo = halves(b)
    return not slt64(bhi, blo, ahi, alo)
end
UMT.__lt = function(a, b)
    local ahi, alo = halves(a)
    local bhi, blo = halves(b)
    return ult64(ahi, alo, bhi, blo)
end
UMT.__le = function(a, b)
    local ahi, alo = halves(a)
    local bhi, blo = halves(b)
    return not ult64(bhi, blo, ahi, alo)
end

local function box_mod(a, b)
    if type(b) == "table" then
        local mt = mt_of(a, b)
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        local neg = mt == SMT and ahi >= TWO31
        if neg then ahi, alo = neg64(ahi, alo) end
        local _, _, rhi, rlo = udivmod64(ahi, alo, bhi, blo)
        if neg and (rhi ~= 0 or rlo ~= 0) then rhi, rlo = sub64(bhi, blo, rhi, rlo) end
        if mt == UMT then return canon_u(rhi, rlo) end
        return canon_s(rhi, rlo)
    end
    local mt = getmetatable(a)
    local hi, lo = halves(a)
    local neg = mt == SMT and hi >= TWO31
    if neg then hi, lo = neg64(hi, lo) end
    local r
    if b < TWO32 then
        local _, _, _, rl = udivmod64(hi, lo, 0, b)
        r = rl
    else
        local bhi, blo = halves(b)
        local _, _, rhi, rlo = udivmod64(hi, lo, bhi, blo)
        r = rhi * TWO32 + rlo
    end
    if neg and r ~= 0 then r = b - r end
    return r
end
SMT.__mod = box_mod
UMT.__mod = box_mod

local function box_div(a, b)
    if type(b) == "number" and b > 0 and b < TWO53 then
        local mt = mt_of(a, b)
        local hi, lo = halves(a)
        local neg = mt == SMT and hi >= TWO31
        if neg then hi, lo = neg64(hi, lo) end
        local bhi, blo = halves(b)
        local qhi, qlo, rhi, rlo = udivmod64(hi, lo, bhi, blo)
        if rhi == 0 and rlo == 0 then
            if neg then qhi, qlo = neg64(qhi, qlo) end
            if mt == UMT then return canon_u(qhi, qlo) end
            return canon_s(qhi, qlo)
        end
    end
    return box_tonumber(a) / box_tonumber(b)
end
SMT.__div = box_div
UMT.__div = box_div

local function K64(text, unsigned)
    local neg = false
    if ssub(text, 1, 1) == "-" then
        neg = true
        text = ssub(text, 2)
    end
    local hi, lo = 0, 0
    for i = 1, #text do
        hi, lo = mul64(hi, lo, 0, 10)
        hi, lo = add64(hi, lo, 0, sbyte(text, i) - 48)
    end
    if neg then hi, lo = neg64(hi, lo) end
    if unsigned then return canon_u(hi, lo) end
    return canon_s(hi, lo)
end

M.K64 = K64
M.halves = halves
M.canon_s = canon_s
M.canon_u = canon_u
M.udec64 = udec64
M.sdec64 = sdec64
M.box_tonumber = box_tonumber
M.SIGNAL = SIGNAL

local frexp = math.frexp
local FLT_MAX = 3.4028234663852886e38
local ROUND = {}
for e = -125, 129 do ROUND[e] = 3 * 2 ^ (e + 27) end
local SUBNORMAL = 3 * 2 ^ -98

local function fround(x)
    if x ~= x or x == 0 or x == huge or x == -huge then return x end
    local _, e = frexp(x)
    local r
    if e < -125 then
        r = (x + SUBNORMAL) - SUBNORMAL
    else
        local k = ROUND[e]
        if not k then return x > 0 and huge or -huge end
        if x > 0 then r = (x + k) - k else r = (x - k) + k end
    end
    if r > FLT_MAX then return huge elseif r < -FLT_MAX then return -huge end
    return r
end
M.fround = fround

function M.new(cpp, data_top)
    local L = { cpp = cpp, NZ = 1 / -huge }

    local M8, M16, I32, U32, F32, I64, U64, F64 = {}, {}, {}, {}, {}, {}, {}, {}
    local TABLES = { M8, M16, I32, U32, F32, I64, U64, F64 }
    local BK = {}
    local PAGES = {}
    local FN = {}
    L.M8, L.M16, L.I32, L.U32, L.F32, L.I64, L.U64, L.F64, L.FN = M8, M16, I32, U32, F32, I64, U64, F64, FN
    L.SIGNAL = SIGNAL

    local function map_range(from, size)
        local first = from - from % 65536
        local last = from + math.max(size, 1) - 1
        last = last - last % 65536
        for p = first, last, 65536 do PAGES[p] = true end
    end
    L.map_range = map_range
    map_range(RT_DATA, 65536)
    map_range(1048576, data_top - 1048576 + 1)

    local function valid(a)
        if type(a) ~= "number" or a ~= floor(a) then return false end
        if a >= STACK_BASE then return a < TWO53 end
        return PAGES[a - a % 65536] == true
    end
    L.valid = valid

    local report_signal

    local function segv()
        report_signal("Segmentation fault", 139)
    end
    L.segv = segv

    local function encode(kind, v, out)
        if kind == K8 then
            out[1] = v % 256
        elseif kind == K16 then
            local u = v % 65536
            out[1], out[2] = u % 256, floor(u / 256)
        elseif kind == KI32 or kind == KU32 then
            local u = v % TWO32
            out[1], out[2], out[3], out[4] = u % 256, floor(u / 256) % 256, floor(u / 65536) % 256, floor(u / 16777216)
        elseif kind == KF32 then
            out[1], out[2], out[3], out[4] = sbyte(spack("<f", v), 1, 4)
        elseif kind == KF64 then
            out[1], out[2], out[3], out[4], out[5], out[6], out[7], out[8] = sbyte(spack("<d", v), 1, 8)
        else
            local hi, lo = halves(v)
            out[1], out[2], out[3], out[4] = lo % 256, floor(lo / 256) % 256, floor(lo / 65536) % 256, floor(lo / 16777216)
            out[5], out[6], out[7], out[8] = hi % 256, floor(hi / 256) % 256, floor(hi / 65536) % 256, floor(hi / 16777216)
        end
    end

    local function decode(kind, b)
        if kind == K8 then
            local x = b[1]
            return x >= 128 and x - 256 or x
        elseif kind == K16 then
            local x = b[1] + b[2] * 256
            return x >= 32768 and x - 65536 or x
        elseif kind == KI32 then
            local x = b[1] + b[2] * 256 + b[3] * 65536 + b[4] * 16777216
            return x >= TWO31 and x - TWO32 or x
        elseif kind == KU32 then
            return b[1] + b[2] * 256 + b[3] * 65536 + b[4] * 16777216
        elseif kind == KF32 then
            return (sunpack("<f", schar(b[1], b[2], b[3], b[4])))
        elseif kind == KF64 then
            return (sunpack("<d", schar(b[1], b[2], b[3], b[4], b[5], b[6], b[7], b[8])))
        else
            local lo = b[1] + b[2] * 256 + b[3] * 65536 + b[4] * 16777216
            local hi = b[5] + b[6] * 256 + b[7] * 65536 + b[8] * 16777216
            if kind == KI64 then return canon_s(hi, lo) end
            return canon_u(hi, lo)
        end
    end

    local tmpb = {}

    local function cell_at(x)
        local b = x - x % 8
        local bk = BK[b]
        if bk == nil then return nil end
        if bk ~= KMIX and bk ~= nil then
            local s = SIZE[bk]
            local start = x - x % s
            if rawget(TABLES[bk], start) ~= nil then return bk, start end
            return nil
        end
        if rawget(M8, x) ~= nil then return K8, x end
        local s2 = x - x % 2
        if rawget(M16, s2) ~= nil then return K16, s2 end
        local s4 = x - x % 4
        if rawget(I32, s4) ~= nil then return KI32, s4 end
        if rawget(U32, s4) ~= nil then return KU32, s4 end
        if rawget(F32, s4) ~= nil then return KF32, s4 end
        if rawget(I64, b) ~= nil then return KI64, b end
        if rawget(U64, b) ~= nil then return KU64, b end
        if rawget(F64, b) ~= nil then return KF64, b end
        return nil
    end

    local function read_byte(x)
        local kind, start = cell_at(x)
        if not kind then return 0 end
        if kind == K8 then return rawget(M8, x) % 256 end
        encode(kind, rawget(TABLES[kind], start), tmpb)
        return tmpb[x - start + 1]
    end
    L.read_byte = read_byte

    local function fix_block(b)
        local kind = nil
        for k = 1, 8 do
            local t, s = TABLES[k], SIZE[k]
            for off = 0, 7, s do
                if rawget(t, b + off) ~= nil then
                    if kind == nil then kind = k elseif kind ~= k then BK[b] = KMIX return end
                end
            end
        end
        BK[b] = kind
    end

    local function evict(a, n)
        local first = a - a % 8
        local last = (a + n - 1) - (a + n - 1) % 8
        local bytes = {}
        for b = first, last, 8 do
            if BK[b] ~= nil then
                for k = 1, 8 do
                    local t, s = TABLES[k], SIZE[k]
                    for off = 0, 7, s do
                        local start = b + off
                        local v = rawget(t, start)
                        if v ~= nil and start < a + n and start + s > a then
                            rawset(t, start, nil)
                            if k == K8 then
                                if start < a or start >= a + n then rawset(M8, start, v) end
                            else
                                encode(k, v, bytes)
                                for i = 0, s - 1 do
                                    local x = start + i
                                    if x < a or x >= a + n then
                                        local byte = bytes[i + 1]
                                        rawset(M8, x, byte >= 128 and byte - 256 or byte)
                                    end
                                end
                            end
                        end
                    end
                end
                fix_block(b)
            end
        end
    end

    local function write_byte(x, byte)
        local kind, start = cell_at(x)
        if kind and kind ~= K8 then
            local t = TABLES[kind]
            encode(kind, rawget(t, start), tmpb)
            tmpb[x - start + 1] = byte
            rawset(t, start, decode(kind, tmpb))
            return
        end
        rawset(M8, x, byte >= 128 and byte - 256 or byte)
        local b = x - x % 8
        local bk = BK[b]
        if bk == nil then BK[b] = K8 elseif bk ~= K8 and bk ~= KMIX then BK[b] = KMIX end
    end
    L.write_byte = write_byte

    local function slow_read(kind, a)
        if not valid(a) then segv() end
        local s = SIZE[kind]
        local b = {}
        local all_bytes = a % s == 0
        for i = 0, s - 1 do
            local k = cell_at(a + i)
            if k ~= nil and k ~= K8 then all_bytes = false end
            b[i + 1] = read_byte(a + i)
        end
        local v = decode(kind, b)
        if all_bytes then
            for i = 0, s - 1 do rawset(M8, a + i, nil) end
            rawset(TABLES[kind], a, v)
            fix_block(a - a % 8)
        end
        return v
    end

    local function slow_write(kind, a, v)
        if not valid(a) or not valid(a + SIZE[kind] - 1) then segv() end
        local s = SIZE[kind]
        local ck, cstart = cell_at(a)
        if ck and ck ~= kind and SIZE[ck] > s and cstart + SIZE[ck] >= a + s then
            local t = TABLES[ck]
            local whole = {}
            encode(ck, rawget(t, cstart), whole)
            local part = {}
            encode(kind, v, part)
            for i = 1, s do whole[a - cstart + i] = part[i] end
            rawset(t, cstart, decode(ck, whole))
            return
        end
        evict(a, s)
        if a % s == 0 then
            rawset(TABLES[kind], a, v)
            fix_block(a - a % 8)
        else
            local part = {}
            encode(kind, v, part)
            for i = 1, s do write_byte(a + i - 1, part[i]) end
        end
    end

    for kind = 1, 8 do
        local s = SIZE[kind]
        local t = TABLES[kind]
        setmetatable(t, {
            __index = function(_, a)
                if BK[a - a % 8] == nil then
                    if PAGES[a - a % 65536] or a >= STACK_BASE and a < TWO53 then return 0 end
                    segv()
                end
                return slow_read(kind, a)
            end,
            __newindex = function(_, a, v)
                local b = a - a % 8
                local bk = BK[b]
                if a % s == 0 then
                    if bk == nil then
                        if PAGES[a - a % 65536] or a >= STACK_BASE and a < TWO53 then
                            BK[b] = kind
                            rawset(t, a, v)
                            return
                        end
                    elseif bk == kind then
                        rawset(t, a, v)
                        return
                    end
                end
                slow_write(kind, a, v)
            end,
        })
    end

    setmetatable(FN, { __index = function() segv() end })

    local breathe = require("cc.internal.lang_breathe").breathe
    L.breathe = breathe

    local function zero(a, n)
        if n <= 0 then return end
        if not valid(a) or not valid(a + n - 1) then segv() end
        local first = a - a % 8
        local last = (a + n - 1) - (a + n - 1) % 8
        if first ~= a or last + 8 ~= a + n then
            evict(a, n)
        end
        for b = first, last, 8 do
            if b % 32768 == 0 then breathe() end
            local bk = BK[b]
            if bk ~= nil and b >= a and b + 8 <= a + n then
                if bk == KMIX then
                    for k = 1, 8 do
                        local t, s = TABLES[k], SIZE[k]
                        for off = 0, 7, s do rawset(t, b + off, nil) end
                    end
                else
                    local t, s = TABLES[bk], SIZE[bk]
                    for off = 0, 7, s do rawset(t, b + off, nil) end
                end
                BK[b] = nil
            end
        end
    end
    L.zero = zero

    local function memmove(d, s, n)
        if n <= 0 or d == s then return end
        if not valid(s) or not valid(s + n - 1) or not valid(d) or not valid(d + n - 1) then segv() end
        local function copy_block(off)
            local sb, db = s + off, d + off
            local bk = BK[sb]
            if bk == nil then
                zero(db, 8)
                return
            end
            if bk ~= KMIX then
                local t, sz = TABLES[bk], SIZE[bk]
                local dbk = BK[db]
                if dbk ~= nil and dbk ~= bk then zero(db, 8) end
                for o = 0, 7, sz do
                    local v = rawget(t, sb + o)
                    if v == nil then
                        if BK[db] ~= nil then t[db + o] = 0 end
                    else
                        t[db + o] = v
                    end
                end
                return
            end
            for i = 0, 7 do write_byte(db + i, read_byte(sb + i)) end
        end
        if s % 8 == d % 8 then
            local head = (8 - s % 8) % 8
            if head > n then head = n end
            local function bytes(from, to, backwards)
                if backwards then
                    for i = to, from, -1 do write_byte(d + i, read_byte(s + i)) end
                else
                    for i = from, to do write_byte(d + i, read_byte(s + i)) end
                end
            end
            local nblocks = floor((n - head) / 8)
            local tail_from = head + nblocks * 8
            if d < s or d >= s + n then
                bytes(0, head - 1, false)
                for k = 0, nblocks - 1 do
                    if k % 4096 == 4095 then breathe() end
                    copy_block(head + k * 8)
                end
                bytes(tail_from, n - 1, false)
            else
                bytes(tail_from, n - 1, true)
                for k = nblocks - 1, 0, -1 do
                    if k % 4096 == 4095 then breathe() end
                    copy_block(head + k * 8)
                end
                bytes(0, head - 1, true)
            end
            return
        end
        if d < s or d >= s + n then
            for i = 0, n - 1 do
                if i % 16384 == 16383 then breathe() end
                write_byte(d + i, read_byte(s + i))
            end
        else
            for i = n - 1, 0, -1 do
                if i % 16384 == 16383 then breathe() end
                write_byte(d + i, read_byte(s + i))
            end
        end
    end
    L.memmove = memmove
    L.memcpy = memmove

    local function memset(d, c, n)
        if n <= 0 then return end
        c = c % 256
        if c == 0 then
            zero(d, n)
            return
        end
        if not valid(d) or not valid(d + n - 1) then segv() end
        local i = 0
        while i < n do
            local x = d + i
            if i % 32768 == 0 and i > 0 then breathe() end
            if x % 8 == 0 and i + 8 <= n then
                local bk = BK[x]
                if bk ~= nil and bk ~= KMIX then
                    local t, sz = TABLES[bk], SIZE[bk]
                    local pat = {}
                    for k = 1, sz do pat[k] = c end
                    local v = decode(bk, pat)
                    for o = 0, 7, sz do t[x + o] = v end
                    i = i + 8
                else
                    for k = 0, 7 do write_byte(x + k, c) end
                    i = i + 8
                end
            else
                write_byte(x, c)
                i = i + 1
            end
        end
    end
    L.memset = memset

    function L.bytes(a, s)
        local n = #s
        if n == 0 then return end
        if not valid(a) or not valid(a + n - 1) then segv() end
        for i = 1, n do
            if i % 32768 == 0 then breathe() end
            local x = a + i - 1
            local byte = sbyte(s, i)
            local b = x - x % 8
            local bk = BK[b]
            if bk == nil or bk == K8 then
                BK[b] = K8
                rawset(M8, x, byte >= 128 and byte - 256 or byte)
            else
                write_byte(x, byte)
            end
        end
    end

    local function cstr(a, max)
        if a == 0 then segv() end
        local parts, n = {}, 0
        local limit = max or 1e15
        local i = 0
        while i < limit do
            local c = M8[a + i]
            if c == 0 then break end
            n = n + 1
            parts[n] = c % 256
            i = i + 1
            if n >= 4096 then
                breathe()
                parts = { schar(table.unpack(parts, 1, n)) }
                n = 1
                local rest = cstr(a + i, max and max - i)
                return parts[1] .. rest
            end
        end
        if n == 0 then return "" end
        return schar(table.unpack(parts, 1, n))
    end
    L.cstr = cstr

    function L.lstr(a, n)
        local parts = {}
        for i = 1, n do
            if i % 32768 == 0 then breathe() end
            parts[i] = schar(M8[a + i - 1] % 256)
        end
        return concat(parts)
    end

    function L.strlen(a)
        if a == 0 then segv() end
        local i = 0
        while M8[a + i] ~= 0 do
            i = i + 1
            if i % 65536 == 0 then breathe() end
        end
        return i
    end

    local heap_top = HEAP_BASE
    local SIZES = {}
    local heap_live = 0
    local HEAP_LIMIT = 1073741824 * 64

    local function malloc(n)
        if type(n) == "table" or n > 2147483647 then return 0 end
        if heap_live + n > HEAP_LIMIT then return 0 end
        local size = math.max(n, 1)
        local p = heap_top
        heap_top = heap_top + size + (16 - size % 16) % 16 + 16
        map_range(p, size)
        SIZES[p] = n
        heap_live = heap_live + n
        return p
    end
    L.malloc = malloc
    L.alloc = malloc

    local function free(p)
        if p == 0 then return end
        local n = SIZES[p]
        if n == nil then
            L.fatal_message("free(): invalid pointer")
            L.abort()
        end
        SIZES[p] = nil
        heap_live = heap_live - n
        if n > 0 then zero(p, n) end
    end
    L.free = free

    function L.calloc(count, size)
        if type(count) == "table" or type(size) == "table" then return 0 end
        local n = count * size
        if n > 2147483647 then return 0 end
        return malloc(n)
    end

    function L.realloc(p, n)
        if p == 0 then return malloc(n) end
        local old = SIZES[p]
        if old == nil then
            L.fatal_message("realloc(): invalid pointer")
            L.abort()
        end
        if type(n) == "table" or n > 2147483647 then return 0 end
        if n == 0 then
            free(p)
            return 0
        end
        local q = malloc(n)
        if q == 0 then return 0 end
        memmove(q, p, math.min(old, n))
        free(p)
        return q
    end

    function L.alloc_size(p)
        return SIZES[p]
    end

    function L.valloc(n)
        local p = malloc(type(n) == "table" and 0 or n)
        return p
    end

    function L.vfree(p)
        if SIZES[p] then free(p) end
    end

    local atexit_list = {}
    L.atexit_list = atexit_list

    report_signal = function(name, status)
        local location = L.locate and L.locate() or nil
        error(setmetatable({ signal = name, status = status, location = location }, SIGNAL), 0)
    end
    L.raise = report_signal

    function L.fpe()
        report_signal("Floating point exception", 136)
    end

    function L.abort()
        report_signal("Aborted", 134)
    end

    function L.stack_overflow()
        report_signal("Segmentation fault", 139)
    end

    function L.exit(status)
        error(setmetatable({ exit = status }, SIGNAL), 0)
    end

    function L.fatal_message(msg)
        if L.flush_all then L.flush_all() end
        if L.stderr_line then L.stderr_line(msg) else printError(msg) end
    end

    local fpe = L.fpe

    function L.imul32(a, b)
        local bl = b % TWO16
        local bh = (b - bl) / TWO16
        local r = (a * bh % TWO16) * TWO16 + a * bl
        return (r + TWO31) % TWO32 - TWO31
    end

    function L.umul32(a, b)
        return mullo32(a % TWO32, b % TWO32)
    end

    function L.div32(a, b)
        if b == 0 then fpe() end
        if b == -1 then
            if a == -TWO31 then fpe() end
            return -a + 0
        end
        local r = fmod(a, b)
        return (a - r) / b
    end

    function L.div32u(a, b)
        if b == 0 then fpe() end
        return (a - a % b) / b
    end

    function L.mod32(a, b)
        if b == 0 then fpe() end
        if b == -1 then
            if a == -TWO31 then fpe() end
            return 0
        end
        local r = fmod(a, b)
        if r == 0 then return 0 end
        return r
    end

    function L.mod32u(a, b)
        if b == 0 then fpe() end
        return a % b
    end

    function L.shl32(a, n)
        return (a * 2 ^ (n % 32) + TWO31) % TWO32 - TWO31
    end

    function L.shl32u(a, n)
        return (a * 2 ^ (n % 32)) % TWO32
    end

    function L.shr32(a, n)
        local p = 2 ^ (n % 32)
        return (a - a % p) / p
    end

    L.shr32u = L.shr32

    function L.add64s(a, b)
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        return canon_s(add64(ahi, alo, bhi, blo))
    end

    function L.add64u(a, b)
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        return canon_u(add64(ahi, alo, bhi, blo))
    end

    function L.sub64s(a, b)
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        return canon_s(sub64(ahi, alo, bhi, blo))
    end

    function L.sub64u(a, b)
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        return canon_u(sub64(ahi, alo, bhi, blo))
    end

    function L.mul64s(a, b)
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        return canon_s(mul64(ahi, alo, bhi, blo))
    end

    function L.mul64u(a, b)
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        return canon_u(mul64(ahi, alo, bhi, blo))
    end

    function L.neg64s(a)
        if type(a) == "number" then return -a + 0 end
        return canon_s(neg64(a[1], a[2]))
    end

    function L.neg64u(a)
        local hi, lo = halves(a)
        return canon_u(neg64(hi, lo))
    end

    function L.not64s(a)
        if type(a) == "number" then return -1 - a end
        return canon_s(TWO32 - 1 - a[1], TWO32 - 1 - a[2])
    end

    function L.not64u(a)
        local hi, lo = halves(a)
        return canon_u(TWO32 - 1 - hi, TWO32 - 1 - lo)
    end

    local function sdivmod(a, b, want_mod)
        if b == 0 then fpe() end
        if type(a) == "number" and type(b) == "number" then
            local r = fmod(a, b)
            if want_mod then return r == 0 and 0 or r end
            return (a - r) / b
        end
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        local an, bn = ahi >= TWO31, bhi >= TWO31
        if an and ahi == TWO31 and alo == 0 and bhi == TWO32 - 1 and blo == TWO32 - 1 then fpe() end
        if an then ahi, alo = neg64(ahi, alo) end
        if bn then bhi, blo = neg64(bhi, blo) end
        local qhi, qlo, rhi, rlo = udivmod64(ahi, alo, bhi, blo)
        if want_mod then
            if an then rhi, rlo = neg64(rhi, rlo) end
            return canon_s(rhi, rlo)
        end
        if an ~= bn then qhi, qlo = neg64(qhi, qlo) end
        return canon_s(qhi, qlo)
    end

    function L.div64s(a, b) return sdivmod(a, b, false) end
    function L.mod64s(a, b) return sdivmod(a, b, true) end

    function L.div64u(a, b)
        if b == 0 then fpe() end
        if type(a) == "number" and type(b) == "number" then return (a - a % b) / b end
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        local qhi, qlo = udivmod64(ahi, alo, bhi, blo)
        return canon_u(qhi, qlo)
    end

    function L.mod64u(a, b)
        if b == 0 then fpe() end
        if type(a) == "number" and type(b) == "number" then return a % b end
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        local _, _, rhi, rlo = udivmod64(ahi, alo, bhi, blo)
        return canon_u(rhi, rlo)
    end

    local function count(n)
        if type(n) == "table" then return n[2] % 64 end
        return n % 64
    end

    function L.shl64s(a, n)
        local hi, lo = halves(a)
        return canon_s(shl64(hi, lo, count(n)))
    end

    function L.shl64u(a, n)
        local hi, lo = halves(a)
        return canon_u(shl64(hi, lo, count(n)))
    end

    function L.shr64s(a, n)
        local hi, lo = halves(a)
        return canon_s(shr64(hi, lo, count(n), true))
    end

    function L.shr64u(a, n)
        local hi, lo = halves(a)
        return canon_u(shr64(hi, lo, count(n), false))
    end

    local function bitop(f, canon)
        return function(a, b)
            local ahi, alo = halves(a)
            local bhi, blo = halves(b)
            return canon(f(ahi, bhi), f(alo, blo))
        end
    end

    L.band64s = bitop(band, canon_s)
    L.band64u = bitop(band, canon_u)
    L.bor64s = bitop(bor, canon_s)
    L.bor64u = bitop(bor, canon_u)
    L.bxor64s = bitop(bxor, canon_s)
    L.bxor64u = bitop(bxor, canon_u)

    function L.tos64(v)
        if type(v) == "number" then
            if v < TWO53 then return v end
        end
        local hi, lo = halves(v)
        return canon_s(hi, lo)
    end

    function L.tou64(v)
        if type(v) == "number" and v >= 0 then return v end
        local hi, lo = halves(v)
        return canon_u(hi, lo)
    end

    L.tonum64 = box_tonumber
    L.K64 = K64

    function L.mulmod(a, b, m)
        local p = a * b
        if p < TWO53 then return p % m end
        local ahi, alo = halves(a)
        local bhi, blo = halves(b)
        local hi, lo = mul64(ahi, alo, bhi, blo)
        local mhi, mlo = halves(m)
        local _, _, rhi, rlo = udivmod64(hi, lo, mhi, mlo)
        return rhi * TWO32 + rlo
    end

    function L.bits64(v, off, width)
        local hi, lo = halves(v)
        hi, lo = shr64(hi, lo, off, false)
        if width < 32 then return lo % 2 ^ width end
        if width < 64 then hi = hi % 2 ^ (width - 32) end
        return canon_u(hi, lo)
    end

    function L.setbits64(old, off, width, v)
        local ohi, olo = halves(old)
        local vhi, vlo = halves(v)
        local mhi, mlo
        if width >= 64 then mhi, mlo = TWO32 - 1, TWO32 - 1
        elseif width >= 32 then mhi, mlo = 2 ^ (width - 32) - 1, TWO32 - 1
        else mhi, mlo = 0, 2 ^ width - 1 end
        vhi, vlo = band(vhi, mhi), band(vlo, mlo)
        mhi, mlo = shl64(mhi, mlo, off)
        vhi, vlo = shl64(vhi, vlo, off)
        ohi = bor(band(ohi, TWO32 - 1 - mhi), vhi)
        olo = bor(band(olo, TWO32 - 1 - mlo), vlo)
        return canon_u(ohi, olo)
    end

    local function trunc(d)
        if d >= 0 then return floor(d) end
        return -floor(-d)
    end
    L.trunc = trunc

    local function d2i32(d)
        if d ~= d or d >= TWO31 or d <= -TWO31 - 1 then return -TWO31 end
        return trunc(d) + 0
    end
    L.d2i32 = d2i32
    function L.d2i8(d) return (d2i32(d) + 128) % 256 - 128 end
    function L.d2i16(d) return (d2i32(d) + 32768) % 65536 - 32768 end
    function L.d2u8(d) return d2i32(d) % 256 end
    function L.d2u16(d) return d2i32(d) % 65536 end

    local function d2i64(d)
        if d ~= d or d >= 9223372036854775807 or d < -9223372036854775808 then return box(TWO31, 0, SMT) end
        local t = trunc(d) + 0
        if t < TWO53 and t > -TWO53 then return t end
        local lo = t % TWO32
        local hi = ((t - lo) / TWO32) % TWO32
        return canon_s(hi, lo)
    end
    L.d2i64 = d2i64

    function L.d2u32(d)
        local v = d2i64(d)
        if type(v) == "table" then return v[2] end
        return v % TWO32
    end

    function L.d2u64(d)
        if d ~= d then return box(TWO31, 0, UMT) end
        if d >= 9223372036854775807 then
            if d >= 18446744073709551615 then return box(TWO31, 0, UMT) end
            local t = trunc(d)
            local lo = t % TWO32
            local hi = ((t - lo) / TWO32) % TWO32
            return canon_u(hi, lo)
        end
        local v = d2i64(d)
        if type(v) == "number" and v >= 0 then return v end
        local hi, lo = halves(v)
        return canon_u(hi, lo)
    end

    L.fround = fround

    function L.cocall(f, ...)
        local co = coroutine.create(f)
        local r = table.pack(coroutine.resume(co, ...))
        while coroutine.status(co) ~= "dead" do
            local back = table.pack(coroutine.yield(table.unpack(r, 2, r.n)))
            r = table.pack(coroutine.resume(co, table.unpack(back, 1, back.n)))
        end
        return table.unpack(r, 1, r.n)
    end

    require("cc.internal.cfamily.stdio").install(L)
    require("cc.internal.cfamily.libc").install(L)
    require("cc.internal.cfamily.ccapi").install(L)
    if cpp then require("cc.internal.cpp.rt").install(L) end

    return L
end

return M
