-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's strconv package: parsing and formatting numbers and quoted strings.

The parsers return a result code instead of an error: 0 for success, 1 for a syntax error, 2 for a value out of
range and 100 + base for a bad base. The Go side of the package turns codes into errors.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local F = require "cc.internal.golang.fmt"
local U = require "cc.internal.golang.unicode"

local type, tonumber = type, tonumber
local sbyte, schar, ssub, sfind, slower = string.byte, string.char, string.sub, string.find, string.lower
local concat = table.concat
local floor, huge = math.floor, math.huge
local decode, encode = R.decode, R.encode

local TWO32 = 4294967296
local TWO31 = 2147483648

local M = {}

local function num(x)
    if type(x) == "table" then return R.tofloat(x) end
    return x
end

function M.Itoa(i) return R.itoa(i) end

local function lower(c)
    if c >= 65 and c <= 90 then return c + 32 end
    return c
end

local function underscoreOK(s)
    local saw = "^"
    local i, n = 1, #s
    local c = sbyte(s, 1)
    if c == 45 or c == 43 then i = 2 end
    local hex = false
    if n - i + 1 >= 2 and sbyte(s, i) == 48 then
        local p = lower(sbyte(s, i + 1))
        if p == 98 or p == 111 or p == 120 then
            i = i + 2
            saw = "0"
            hex = p == 120
        end
    end
    while i <= n do
        c = sbyte(s, i)
        local lc = lower(c)
        if (c >= 48 and c <= 57) or (hex and lc >= 97 and lc <= 102) then
            saw = "0"
        elseif c == 95 then
            if saw ~= "0" then return false end
            saw = "_"
        else
            if saw == "_" then return false end
            saw = "!"
        end
        i = i + 1
    end
    return saw ~= "_"
end

local function parseU(s, base, bitSize)
    if s == "" then return 0, 0, 1 end
    local base0 = base == 0
    local s0 = s
    local i, n = 1, #s
    if base == 0 then
        base = 10
        if sbyte(s, 1) == 48 then
            local p = n >= 3 and lower(sbyte(s, 2)) or 0
            if p == 98 then
                base, i = 2, 3
            elseif p == 111 then
                base, i = 8, 3
            elseif p == 120 then
                base, i = 16, 3
            else
                base, i = 8, 2
            end
        end
    elseif base < 2 or base > 36 then
        return 0, 0, 100 + base
    end
    if bitSize == 0 then bitSize = 64 end
    local maxHi, maxLo
    if bitSize >= 64 then
        maxHi, maxLo = TWO32 - 1, TWO32 - 1
    elseif bitSize > 32 then
        maxHi, maxLo = 2 ^ (bitSize - 32) - 1, TWO32 - 1
    else
        maxHi, maxLo = 0, 2 ^ bitSize - 1
    end
    local hi, lo = 0, 0
    local underscores = false
    while i <= n do
        local c = sbyte(s, i)
        local d
        if c == 95 and base0 then
            underscores = true
            d = nil
        elseif c >= 48 and c <= 57 then
            d = c - 48
        else
            local lc = lower(c)
            if lc >= 97 and lc <= 122 then
                d = lc - 87
            else
                return 0, 0, 1
            end
        end
        if d then
            if d >= base then return 0, 0, 1 end
            local l = lo * base + d
            local carry = floor(l / TWO32)
            local h = hi * base + carry
            if h >= TWO32 then return maxHi, maxLo, 2 end
            lo = l - carry * TWO32
            hi = h
            if hi > maxHi or (hi == maxHi and lo > maxLo) then return maxHi, maxLo, 2 end
        end
        i = i + 1
    end
    if underscores and not underscoreOK(s0) then return 0, 0, 1 end
    return hi, lo, 0
end

function M.parseUint(s, base, bitSize)
    local hi, lo, code = parseU(s, num(base), num(bitSize))
    if code ~= 0 and code ~= 2 then return 0, code end
    return R.ubox(hi, lo), code
end

local function negpair(h, l)
    if l == 0 then
        if h == 0 then return 0, 0 end
        return TWO32 - h, 0
    end
    return TWO32 - 1 - h, TWO32 - l
end

local function parseI(s, base, bitSize)
    if s == "" then return 0, 1 end
    local neg = false
    local body = s
    local c = sbyte(s, 1)
    if c == 43 then
        body = ssub(s, 2)
    elseif c == 45 then
        neg = true
        body = ssub(s, 2)
    end
    local hi, lo, code = parseU(body, base, bitSize)
    if code ~= 0 and code ~= 2 then return 0, code end
    if bitSize == 0 then bitSize = 64 end
    local ch, cl
    if bitSize > 32 then ch, cl = 2 ^ (bitSize - 33), 0 else ch, cl = 0, 2 ^ (bitSize - 1) end
    local ge = hi > ch or (hi == ch and lo >= cl)
    local gt = hi > ch or (hi == ch and lo > cl)
    if code == 2 then
        ge, gt = true, true
    end
    if not neg and ge then
        if bitSize == 64 then return R.ibox(TWO31 - 1, TWO32 - 1), 2 end
        return 2 ^ (bitSize - 1) - 1, 2
    end
    if neg and gt then
        if bitSize == 64 then return R.ibox(TWO31, 0), 2 end
        return -(2 ^ (bitSize - 1)), 2
    end
    if hi < 2097152 then
        local v = hi * TWO32 + lo
        if neg then v = -v end
        return v, 0
    end
    if neg then hi, lo = negpair(hi, lo) end
    return R.ibox(hi, lo), 0
end

function M.parseInt(s, base, bitSize) return parseI(s, num(base), num(bitSize)) end
function M.atoi(s) return parseI(s, 10, 0) end

local function floatText(s)
    local i, n = 1, #s
    local c = sbyte(s, 1)
    local sign = ""
    if c == 43 or c == 45 then
        if c == 45 then sign = "-" end
        i = 2
    end
    local rest = slower(ssub(s, i))
    if rest == "inf" or rest == "infinity" then return sign == "-" and -huge or huge, true end
    if rest == "nan" and sign == "" and i == 1 then return 0 / 0, true end
    local hex = false
    if n - i + 1 > 2 and sbyte(s, i) == 48 and lower(sbyte(s, i + 1)) == 120 then
        hex = true
        i = i + 2
    end
    local sawdot, sawdigits, underscores = false, false, false
    local mant = {}
    while i <= n do
        c = sbyte(s, i)
        if c == 95 then
            underscores = true
        elseif c == 46 then
            if sawdot then break end
            sawdot = true
            mant[#mant + 1] = "."
        elseif (c >= 48 and c <= 57) or (hex and lower(c) >= 97 and lower(c) <= 102) then
            sawdigits = true
            mant[#mant + 1] = schar(c)
        else
            break
        end
        i = i + 1
    end
    if not sawdigits then return nil end
    local exp = ""
    if i <= n and lower(sbyte(s, i)) == (hex and 112 or 101) then
        i = i + 1
        if i > n then return nil end
        local esign = ""
        c = sbyte(s, i)
        if c == 43 or c == 45 then
            if c == 45 then esign = "-" end
            i = i + 1
        end
        if i > n then return nil end
        local e = {}
        while i <= n do
            c = sbyte(s, i)
            if c == 95 then
                underscores = true
            elseif c >= 48 and c <= 57 then
                e[#e + 1] = schar(c)
            else
                break
            end
            i = i + 1
        end
        if #e == 0 then return nil end
        exp = esign .. concat(e)
    elseif hex then
        return nil
    end
    if i <= n then return nil end
    if underscores and not underscoreOK(s) then return nil end
    return { sign = sign, hex = hex, mant = concat(mant), exp = exp }, false
end

local function hexValue(t)
    local m = t.mant
    local dot = sfind(m, ".", 1, true)
    local frac = 0
    if dot then
        frac = #m - dot
        m = ssub(m, 1, dot - 1) .. ssub(m, dot + 1)
    end
    local v = 0
    for k = 1, #m do v = v * 16 + tonumber(ssub(m, k, k), 16) end
    local e = tonumber(t.exp) - 4 * frac
    if v == 0 then return 0 end
    if e < -1000 then return (v * 2 ^ -1000) * 2 ^ (e + 1000) end
    if e > 1000 then return (v * 2 ^ 1000) * 2 ^ (e - 1000) end
    return v * 2 ^ e
end

function M.parseFloat(s, bitSize)
    bitSize = num(bitSize)
    local t, special = floatText(s)
    if t == nil then return 0, 1 end
    if special then
        if bitSize == 32 then return R.f32(t), 0 end
        return t, 0
    end
    local v
    if t.hex then
        v = hexValue(t)
    else
        local text = t.mant
        if sbyte(text, 1) == 46 then text = "0" .. text end
        if sbyte(text, #text) == 46 then text = text .. "0" end
        if t.exp ~= "" then text = text .. "e" .. t.exp end
        v = tonumber(text)
        if v == nil then return 0, 1 end
    end
    if t.sign == "-" then v = -v end
    if bitSize == 32 then v = R.f32(v) end
    if v == huge or v == -huge then return v, 2 end
    return v, 0
end

local function checkBase(base)
    base = num(base)
    if base < 2 or base > 36 then R.panic("strconv: illegal AppendInt/FormatInt base") end
    return base
end

function M.FormatInt(i, base)
    base = checkBase(base)
    if base == 10 then return R.itoa(i) end
    return R.itoabase(i, base, false)
end

function M.FormatUint(i, base)
    base = checkBase(base)
    return R.itoabase(i, base, true)
end

local formats = { b = true, e = true, E = true, f = true, g = true, G = true, x = true, X = true }

function M.FormatFloat(f, fmtc, prec, bitSize)
    local c = schar(num(fmtc) % 256)
    if not formats[c] then return "%" .. c end
    return F.formatFloat(f, c, num(prec), num(bitSize))
end

function M.Quote(s) return F.quote(s, false) end
function M.QuoteToASCII(s) return F.quote(s, true) end
function M.QuoteRune(r) return F.quoteRune(r, false) end
function M.QuoteRuneToASCII(r) return F.quoteRune(r, true) end
M.IsPrint = U.IsPrint

local simple = { [97] = 7, [98] = 8, [102] = 12, [110] = 10, [114] = 13, [116] = 9, [118] = 11, [92] = 92 }

local function unquoteChar(s, quote)
    if s == "" then return 0, false, "", false end
    local c = sbyte(s, 1)
    if c == quote and (quote == 39 or quote == 34) then return 0, false, "", false end
    if c >= 0x80 then
        local r, size = decode(s, 1)
        return r, true, ssub(s, size + 1), true
    end
    if c ~= 92 then return c, false, ssub(s, 2), true end
    if #s <= 1 then return 0, false, "", false end
    c = sbyte(s, 2)
    local rest = ssub(s, 3)
    local v = simple[c]
    if v then return v, false, rest, true end
    if c == 120 or c == 117 or c == 85 then
        local n = c == 120 and 2 or c == 117 and 4 or 8
        if #rest < n then return 0, false, "", false end
        local value = 0
        for j = 1, n do
            local x = tonumber(ssub(rest, j, j), 16)
            if not x then return 0, false, "", false end
            value = value * 16 + x
        end
        rest = ssub(rest, n + 1)
        if c == 120 then return value, false, rest, true end
        if not ((value >= 0 and value < 0xD800) or (value > 0xDFFF and value <= 0x10FFFF)) then return 0, false, "", false end
        return value, true, rest, true
    end
    if c >= 48 and c <= 55 then
        local value = c - 48
        if #rest < 2 then return 0, false, "", false end
        for j = 1, 2 do
            local x = sbyte(rest, j) - 48
            if x < 0 or x > 7 then return 0, false, "", false end
            value = value * 8 + x
        end
        if value > 255 then return 0, false, "", false end
        return value, false, ssub(rest, 3), true
    end
    if c == 39 or c == 34 then
        if c ~= quote then return 0, false, "", false end
        return c, false, rest, true
    end
    return 0, false, "", false
end
M.unquoteChar = unquoteChar

function M.unquote(s)
    local n = #s
    if n < 2 then return "", false end
    local quote = sbyte(s, 1)
    local close = sfind(s, schar(quote), 2, true)
    if not close then return "", false end
    if quote == 96 then
        if close ~= n then return "", false end
        return ssub(s, 2, n - 1):gsub("\r", ""), true
    end
    if quote ~= 34 and quote ~= 39 then return "", false end
    local inner = ssub(s, 2, close - 1)
    if close == n and not sfind(inner, "[\\\n]") then
        if quote == 34 then
            local ok = true
            local i, len = 1, #inner
            while i <= len do
                local r, size = decode(inner, i)
                if r == 0xFFFD and size == 1 then
                    ok = false
                    break
                end
                i = i + size
            end
            if ok then return inner, true end
        else
            local r, size = decode(inner, 1)
            if size == #inner and (r ~= 0xFFFD or size ~= 1) then return inner, true end
        end
    end
    local out = {}
    local rest = ssub(s, 2)
    while rest ~= "" and sbyte(rest, 1) ~= quote do
        if sbyte(rest, 1) == 10 then return "", false end
        local r, multibyte, tail, ok = unquoteChar(rest, quote)
        if not ok then return "", false end
        rest = tail
        if r < 0x80 or not multibyte then out[#out + 1] = schar(r) else out[#out + 1] = encode(r) end
        if quote == 39 then break end
    end
    if rest == "" or sbyte(rest, 1) ~= quote then return "", false end
    if #rest ~= 1 then return "", false end
    return concat(out), true
end

return M
