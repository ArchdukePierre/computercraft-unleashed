-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's fmt package: printing with verbs, flags, widths and precisions exactly as Go does, and scanning.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local type, tostring, tonumber, pcall, setmetatable, getmetatable = type, tostring, tonumber, pcall, setmetatable, getmetatable
local floor, huge, abs = math.floor, math.huge, math.abs
local sfmt, ssub, sbyte, schar, srep, sfind = string.format, string.sub, string.byte, string.char, string.rep, string.find
local concat = table.concat
local itoabase, typeof, unbox = R.itoabase, R.typeof, R.unbox
local T = R.T

local M = {}

local STATE

local function longdigits(f, n)
    local s = sfmt("%." .. (n - 1) .. "e", f)
    local mant, exp = s:match("^(%d[%.%d]*)e([-+]%d+)$")
    if not mant then return "0", 1 end
    local digits = mant:gsub("%.", "")
    return digits, tonumber(exp) + 1
end

local function exactdigits(f)
    local m, e = math.frexp(f)
    m = m * 9007199254740992
    e = e - 53
    while m % 2 == 0 do
        m = m / 2
        e = e + 1
    end
    local B = 10000000
    local limbs = {}
    while m > 0 do
        limbs[#limbs + 1] = m % B
        m = floor(m / B)
    end
    local function mul(k)
        local carry = 0
        for i = 1, #limbs do
            local v = limbs[i] * k + carry
            carry = floor(v / B)
            limbs[i] = v - carry * B
        end
        while carry > 0 do
            limbs[#limbs + 1] = carry % B
            carry = floor(carry / B)
        end
    end
    local scale = 0
    if e > 0 then
        while e >= 20 do
            mul(1048576)
            e = e - 20
        end
        if e > 0 then mul(2 ^ e) end
    elseif e < 0 then
        scale = -e
        local n = -e
        while n >= 9 do
            mul(1953125)
            n = n - 9
        end
        if n > 0 then mul(5 ^ n) end
    end
    local parts = { sfmt("%d", limbs[#limbs]) }
    for i = #limbs - 1, 1, -1 do parts[#parts + 1] = sfmt("%07d", limbs[i]) end
    local str = concat(parts)
    return str:gsub("0+$", ""), #str - scale
end

local function shortest(f, bits)
    if f == 0 then return "0", 1 end
    if bits == 64 and f == floor(f) and f < 1e15 then
        local s = sfmt("%d", f)
        local d = s:gsub("0+$", "")
        return d, #s
    end
    for p = 1, 17 do
        local s = sfmt("%." .. (p - 1) .. "e", f)
        local v = tonumber(s)
        if bits == 32 then v = R.f32(v) end
        if v == f then
            local mant, exp = s:match("^(%d[%.%d]*)e([-+]%d+)$")
            local digits = mant:gsub("%.", ""):gsub("0+$", "")
            if digits == "" then digits = "0" end
            return digits, tonumber(exp) + 1
        end
    end
    local digits, dp = longdigits(f, 17)
    return digits:gsub("0+$", ""), dp
end

local function rounded(f, keep)
    if f == 0 then return "", 0 end
    local want = keep + 22
    if want < 30 then want = 30 end
    local digits, dp
    if want <= 100 then digits, dp = longdigits(f, want) else digits, dp = exactdigits(f) end
    if keep < 0 then return "", dp end
    if keep >= #digits then return digits, dp end
    local nextd = sbyte(digits, keep + 1) - 48
    local up
    if nextd > 5 then
        up = true
    elseif nextd < 5 then
        up = false
    else
        local rest = ssub(digits, keep + 2)
        if rest:find("[1-9]") then
            up = true
        else
            local exact, edp = exactdigits(f)
            digits, dp = exact, edp
            local en = keep + 1 <= #exact and sbyte(exact, keep + 1) - 48 or 0
            if en ~= 5 then
                up = en > 5
            elseif ssub(exact, keep + 2):find("[1-9]") then
                up = true
            else
                local prev = keep > 0 and sbyte(exact, keep) - 48 or 0
                up = prev % 2 == 1
            end
            if keep >= #digits then return digits, dp end
        end
    end
    local d = ssub(digits, 1, keep)
    if up then
        local bytes = { sbyte(d, 1, -1) }
        local i = #bytes
        while i >= 1 do
            if bytes[i] == 57 then
                bytes[i] = 48
                i = i - 1
            else
                bytes[i] = bytes[i] + 1
                break
            end
        end
        if i == 0 then
            table.insert(bytes, 1, 49)
            dp = dp + 1
            bytes[#bytes] = nil
            if keep == 0 then bytes = { 49 } end
        end
        d = #bytes > 0 and schar(table.unpack(bytes)) or ""
        if keep == 0 then d = "1" end
    end
    return d, dp
end

local function digitAt(d, i)
    if i >= 1 and i <= #d then return ssub(d, i, i) end
    return "0"
end

local function fmtE(neg, d, dp, prec, ech)
    local out = {}
    if neg then out[#out + 1] = "-" end
    out[#out + 1] = d == "" and "0" or ssub(d, 1, 1)
    if prec > 0 then
        out[#out + 1] = "."
        local i = 2
        local m = math.min(#d, prec + 1)
        if i <= m then
            out[#out + 1] = ssub(d, i, m)
            i = m + 1
        end
        if i <= prec + 1 then out[#out + 1] = srep("0", prec + 1 - i + 1) end
    end
    out[#out + 1] = ech
    local exp = dp - 1
    if d == "" or d == "0" then exp = 0 end
    if exp < 0 then
        out[#out + 1] = "-"
        exp = -exp
    else
        out[#out + 1] = "+"
    end
    if exp < 10 then out[#out + 1] = "0" end
    out[#out + 1] = tostring(exp)
    return concat(out)
end

local function fmtF(neg, d, dp, prec)
    local out = {}
    if neg then out[#out + 1] = "-" end
    if dp > 0 then
        local m = math.min(#d, dp)
        out[#out + 1] = ssub(d, 1, m)
        if m < dp then out[#out + 1] = srep("0", dp - m) end
    else
        out[#out + 1] = "0"
    end
    if prec > 0 then
        out[#out + 1] = "."
        for i = 1, prec do out[#out + 1] = digitAt(d, dp + i) end
    end
    return concat(out)
end

local function fmtB(f)
    if f == 0 then return "0p-1074" end
    local neg = f < 0
    if neg then f = -f end
    local m, e = math.frexp and math.frexp(f) or nil, nil
    if not m then
        e = floor(math.log(f, 2)) + 1
        m = f / 2 ^ e
    end
    local mant = m * 2 ^ 53
    local exp = e - 53
    if exp < -1074 then
        mant = mant / 2 ^ (-1074 - exp)
        exp = -1074
    end
    return (neg and "-" or "") .. sfmt("%d", mant) .. "p" .. (exp >= 0 and "+" or "") .. exp
end

local function fmtX(f, prec, upper)
    local s = sfmt("%a", f)
    local sign, body = s:match("^(-?)0x(.*)$")
    if not body then return s end
    local mant, exp = body:match("^([%x%.]+)p([-+]%d+)$")
    if not mant then return s end
    if prec >= 0 then
        local ip, fp = mant:match("^(%x)%.?(%x*)$")
        if ip then
            fp = (fp .. srep("0", prec)):sub(1, prec)
            mant = prec > 0 and (ip .. "." .. fp) or ip
        end
    end
    local e = tonumber(exp)
    local es = (e < 0 and "-" or "+") .. (abs(e) < 10 and "0" or "") .. abs(e)
    local r = sign .. "0x" .. mant .. "p" .. es
    if upper then r = r:upper() end
    return r
end

local function formatFloat(f, fc, prec, bits)
    if f ~= f then return "NaN" end
    if f == huge then return "+Inf" end
    if f == -huge then return "-Inf" end
    bits = bits or 64
    if bits == 32 then f = R.f32(f) end
    if fc == "b" then return fmtB(f) end
    if fc == "x" or fc == "X" then return fmtX(f, prec, fc == "X") end
    local neg = f < 0
    local a = neg and -f or f
    local d, dp
    local shortestMode = prec < 0
    if shortestMode then
        d, dp = shortest(a, bits)
        if d == "0" then d = "" dp = 0 end
        if fc == "e" or fc == "E" then
            prec = math.max(#d - 1, 0)
        elseif fc == "f" then
            prec = math.max(#d - dp, 0)
        else
            prec = #d
        end
    else
        if fc == "e" or fc == "E" then
            d, dp = rounded(a, prec + 1)
        elseif fc == "f" then
            local _, dp0 = longdigits(a, 17)
            if a == 0 then dp0 = 0 end
            d, dp = rounded(a, dp0 + prec)
            if d == "" and a ~= 0 then dp = dp0 + prec end
        else
            if prec == 0 then prec = 1 end
            d, dp = rounded(a, prec)
        end
        if a == 0 then d, dp = "", 0 end
    end
    if fc == "e" or fc == "E" then return fmtE(neg, d, dp, prec, fc) end
    if fc == "f" then return fmtF(neg, d, dp, prec) end
    local eprec = prec
    if eprec > #d and #d >= dp then eprec = #d end
    if shortestMode then eprec = 6 end
    local exp = dp - 1
    if d == "" then exp = 0 end
    if exp < -4 or exp >= eprec then
        if prec > #d then prec = #d end
        return fmtE(neg, d, dp, math.max(prec - 1, 0), fc == "G" and "E" or "e")
    end
    if prec > dp then prec = #d end
    return fmtF(neg, d, dp, math.max(prec - dp, 0))
end
M.formatFloat = formatFloat

function M.runtimefloat(f)
    if f ~= f then return "NaN" end
    if f == huge then return "+Inf" end
    if f == -huge then return "-Inf" end
    local s = formatFloat(f, "e", 6, 64)
    local sign = "+"
    if s:sub(1, 1) == "-" then
        sign = "-"
        s = s:sub(2)
    end
    local mant, esign, edigits = s:match("^([%d%.]+)e([-+])(%d+)$")
    return sign .. mant .. "e" .. esign .. srep("0", 3 - #edigits) .. edigits
end

local unicodeData

local function isPrint(r)
    if r < 0x20 or r == 0x7F then return false end
    if r < 0x7F then return true end
    if r < 0xA1 then return false end
    if r == 0xAD then return false end
    if not unicodeData then unicodeData = R.pkg("unicode") end
    return unicodeData.isprint(r)
end
M.isPrint = isPrint

local function quoteRune(out, r, size, quote, ascii, s, i)
    if r == 0xFFFD and size == 1 then
        out[#out + 1] = sfmt("\\x%02x", sbyte(s, i))
        return
    end
    if r == quote or r == 92 then
        out[#out + 1] = "\\" .. schar(r)
        return
    end
    if ascii then
        if r < 0x80 and isPrint(r) then
            out[#out + 1] = schar(r)
            return
        end
    elseif isPrint(r) then
        out[#out + 1] = ssub(s, i, i + size - 1)
        return
    end
    if r == 7 then out[#out + 1] = "\\a"
    elseif r == 8 then out[#out + 1] = "\\b"
    elseif r == 12 then out[#out + 1] = "\\f"
    elseif r == 10 then out[#out + 1] = "\\n"
    elseif r == 13 then out[#out + 1] = "\\r"
    elseif r == 9 then out[#out + 1] = "\\t"
    elseif r == 11 then out[#out + 1] = "\\v"
    elseif r < 0x20 or r == 0x7F then out[#out + 1] = sfmt("\\x%02x", r)
    elseif r < 0x10000 then out[#out + 1] = sfmt("\\u%04x", r)
    else out[#out + 1] = sfmt("\\U%08x", r)
    end
end

local function quote(s, ascii, q)
    q = q or 34
    local out = { schar(q) }
    local i, n = 1, #s
    while i <= n do
        local c = sbyte(s, i)
        if c < 0x80 and c >= 0x20 and c ~= 0x7F and c ~= q and c ~= 92 then
            local j = i
            while j <= n do
                local cj = sbyte(s, j)
                if cj >= 0x80 or cj < 0x20 or cj == 0x7F or cj == q or cj == 92 then break end
                j = j + 1
            end
            out[#out + 1] = ssub(s, i, j - 1)
            i = j
        else
            local r, size = R.decode(s, i)
            quoteRune(out, r, size, q, ascii, s, i)
            i = i + size
        end
    end
    out[#out + 1] = schar(q)
    return concat(out)
end
M.quote = quote

local function quoteRuneLit(r, ascii)
    if type(r) == "table" or r > 0x10FFFF or r < 0 or (r >= 0xD800 and r <= 0xDFFF) then r = 0xFFFD end
    local s = R.encode(r)
    local out = { "'" }
    quoteRune(out, r, #s, 39, ascii, s, 1)
    out[#out + 1] = "'"
    return concat(out)
end
M.quoteRune = quoteRuneLit

local function canBackquote(s)
    local i, n = 1, #s
    while i <= n do
        local c = sbyte(s, i)
        if c == 96 or c == 0x7F or (c < 0x20 and c ~= 9) then return false end
        if c >= 0x80 then
            local r, size = R.decode(s, i)
            if size == 1 or r == 0xFEFF then return false end
            i = i + size
        else
            i = i + 1
        end
    end
    return true
end

local addrs = setmetatable({}, { __mode = "k" })
local nextaddr = 0
local function addr(t)
    if t == nil then return 0 end
    if type(t) ~= "table" and type(t) ~= "function" then return 0 end
    local a = addrs[t]
    if not a then
        nextaddr = nextaddr + 1
        a = 0xc000010000 + nextaddr * 16
        addrs[t] = a
    end
    return a
end
M.addr = addr

local function newp()
    return { buf = {}, wid = 0, prec = 0 }
end

local function clearflags(p)
    p.wid, p.widPresent, p.prec, p.precPresent = 0, false, 0, false
    p.minus, p.plus, p.sharp, p.space, p.zero, p.plusV, p.sharpV = false, false, false, false, false, false, false
end

local function w(p, s) p.buf[#p.buf + 1] = s end

local function runecount(s)
    local n = 0
    for i = 1, #s do
        local c = sbyte(s, i)
        if c < 0x80 or c >= 0xC0 then n = n + 1 end
    end
    return n
end

local function padding(p, n)
    if n <= 0 then return end
    w(p, srep((p.zero and not p.minus) and "0" or " ", n))
end

local function pad(p, s)
    if not p.widPresent or p.wid == 0 then
        w(p, s)
        return
    end
    local width = p.wid - runecount(s)
    if not p.minus then
        padding(p, width)
        w(p, s)
    else
        w(p, s)
        padding(p, width)
    end
end

local function padString(p, s) pad(p, s) end

local printArg, printValue

local function typename(d) return d and d.n or "<nil>" end

local function badVerb(p, verb, value, d, v)
    p.erroring = true
    w(p, "%!" .. verb .. "(")
    if d then
        w(p, d.n .. "=")
        local saved = p.erroring
        printValue(p, v, d, "v", 0, true)
        p.erroring = saved
    elseif value ~= nil then
        w(p, typename(typeof(value)) .. "=")
        printArg(p, value, "v")
    else
        w(p, "<nil>")
    end
    w(p, ")")
    p.erroring = false
end

local ldigits = "0123456789abcdefx"
local udigits = "0123456789ABCDEFX"

local function isnegint(v, signed)
    if not signed then return false end
    if type(v) == "table" then return getmetatable(v) == R.I64 and v[1] >= 2147483648 end
    return v < 0
end

local function fmtInteger(p, v, base, signed, verb, digits)
    local negative = isnegint(v, signed)
    local mag
    if negative then
        mag = itoabase(v, base, false):sub(2)
    else
        mag = itoabase(v, base, not signed or type(v) == "table" and getmetatable(v) == R.U64)
        if not signed and type(v) == "number" and v < 0 then mag = itoabase(R.i2u(v), base, true) end
    end
    if digits == udigits then mag = mag:upper() end
    local prec = 0
    if p.precPresent then
        prec = p.prec
        if prec == 0 and mag == "0" then
            local oldZero = p.zero
            p.zero = false
            padding(p, p.wid)
            p.zero = oldZero
            return
        end
    elseif p.zero and not p.minus and p.widPresent then
        prec = p.wid
        if negative or p.plus or p.space then prec = prec - 1 end
    end
    if #mag < prec then mag = srep("0", prec - #mag) .. mag end
    if p.sharp then
        if base == 2 then mag = "0b" .. mag
        elseif base == 8 then if ssub(mag, 1, 1) ~= "0" then mag = "0" .. mag end
        elseif base == 16 then mag = "0" .. ssub(digits, 17, 17) .. mag
        end
    end
    if verb == "O" then mag = "0o" .. mag end
    if negative then mag = "-" .. mag
    elseif p.plus then mag = "+" .. mag
    elseif p.space then mag = " " .. mag
    end
    local oldZero = p.zero
    p.zero = false
    pad(p, mag)
    p.zero = oldZero
end

local function fmt0x64(p, v, leading0x)
    local sharp = p.sharp
    p.sharp = leading0x
    fmtInteger(p, v, 16, false, "v", ldigits)
    p.sharp = sharp
end

local function codepoint(v)
    if type(v) == "table" then return 0xFFFD end
    if v < 0 or v > 0x10FFFF then return 0xFFFD end
    return v
end

local function fmtUnicode(p, v)
    local u = type(v) == "table" and -1 or v
    local prec = 4
    if p.precPresent and p.prec > 4 then prec = p.prec end
    local hex
    if u < 0 then hex = itoabase(R.i2u(v), 16, true):upper() else hex = sfmt("%X", u) end
    if #hex < prec then hex = srep("0", prec - #hex) .. hex end
    local s = "U+" .. hex
    if p.sharp and u >= 0 and u <= 0x10FFFF and isPrint(u) then
        s = s .. " '" .. R.encode(u) .. "'"
    end
    local oldZero = p.zero
    p.zero = false
    pad(p, s)
    p.zero = oldZero
end

local function printInteger(p, v, signed, verb)
    if verb == "v" then
        if p.sharpV and not signed then fmt0x64(p, v, true) else fmtInteger(p, v, 10, signed, verb, ldigits) end
    elseif verb == "d" then fmtInteger(p, v, 10, signed, verb, ldigits)
    elseif verb == "b" then fmtInteger(p, v, 2, signed, verb, ldigits)
    elseif verb == "o" or verb == "O" then fmtInteger(p, v, 8, signed, verb, ldigits)
    elseif verb == "x" then fmtInteger(p, v, 16, signed, verb, ldigits)
    elseif verb == "X" then fmtInteger(p, v, 16, signed, verb, udigits)
    elseif verb == "c" then pad(p, R.encode(codepoint(v)))
    elseif verb == "q" then pad(p, quoteRuneLit(codepoint(v), p.plus))
    elseif verb == "U" then fmtUnicode(p, v)
    else return false
    end
    return true
end

local function fmtFloat(p, v, size, verb, prec)
    if p.precPresent then prec = p.prec end
    local num = formatFloat(v, verb, prec, size)
    if ssub(num, 1, 1) ~= "-" and ssub(num, 1, 1) ~= "+" then num = "+" .. num end
    if p.space and ssub(num, 1, 1) == "+" and not p.plus then num = " " .. ssub(num, 2) end
    local c2 = ssub(num, 2, 2)
    if c2 == "I" or c2 == "N" then
        local oldZero = p.zero
        p.zero = false
        if c2 == "N" and not p.space and not p.plus then num = ssub(num, 2) end
        pad(p, num)
        p.zero = oldZero
        return
    end
    if p.sharp and verb ~= "b" then
        local digits = 0
        if verb == "v" or verb == "g" or verb == "G" or verb == "x" then
            digits = prec
            if digits == -1 then digits = 6 end
        end
        local tail = ""
        local body = num
        local epos
        if verb == "x" or verb == "X" then epos = body:find("[pP]") else epos = body:find("[eE]") end
        if epos then
            tail = ssub(body, epos)
            body = ssub(body, 1, epos - 1)
        end
        local hasPoint = body:find(".", 1, true) ~= nil
        local sawNonzero = false
        for i = 2, #body do
            local ch = ssub(body, i, i)
            if ch ~= "." then
                if ch ~= "0" then sawNonzero = true end
                if sawNonzero then digits = digits - 1 end
            end
        end
        if not hasPoint then
            if #body == 2 and ssub(body, 2, 2) == "0" then digits = digits - 1 end
            body = body .. "."
        end
        if digits > 0 then body = body .. srep("0", digits) end
        num = body .. tail
    end
    local sign = ssub(num, 1, 1)
    if p.plus or sign ~= "+" then
        if p.zero and not p.minus and p.widPresent and p.wid > #num then
            w(p, sign)
            padding(p, p.wid - #num)
            w(p, ssub(num, 2))
            return
        end
        pad(p, num)
        return
    end
    pad(p, ssub(num, 2))
end

local function printFloat(p, v, size, verb)
    if verb == "v" then fmtFloat(p, v, size, "g", -1)
    elseif verb == "b" or verb == "g" or verb == "G" or verb == "x" or verb == "X" then fmtFloat(p, v, size, verb, -1)
    elseif verb == "f" or verb == "e" or verb == "E" then fmtFloat(p, v, size, verb, 6)
    elseif verb == "F" then fmtFloat(p, v, size, "f", 6)
    else return false
    end
    return true
end

local function printComplex(p, v, size, verb)
    if verb == "v" or verb == "b" or verb == "g" or verb == "G" or verb == "x" or verb == "X" or verb == "f"
        or verb == "F" or verb == "e" or verb == "E" then
        local oldPlus = p.plus
        w(p, "(")
        printFloat(p, v[1], size / 2, verb)
        p.plus = true
        printFloat(p, v[2], size / 2, verb)
        w(p, "i)")
        p.plus = oldPlus
        return true
    end
    return false
end

local function truncate(p, s)
    if p.precPresent then
        local n = p.prec
        local i, len = 1, #s
        while i <= len do
            n = n - 1
            if n < 0 then return ssub(s, 1, i - 1) end
            local c = sbyte(s, i)
            if c < 0x80 then i = i + 1 else
                local _, size = R.decode(s, i)
                i = i + size
            end
        end
    end
    return s
end

local function fmtSbx(p, s, digits)
    local length = #s
    if p.precPresent and p.prec < length then length = p.prec end
    local width = 2 * length
    if width > 0 then
        if p.space then
            if p.sharp then width = width * 2 end
            width = width + length - 1
        elseif p.sharp then
            width = width + 2
        end
    else
        if p.widPresent then padding(p, p.wid) end
        return
    end
    if p.widPresent and p.wid > width and not p.minus then padding(p, p.wid - width) end
    local out = {}
    local x = ssub(digits, 17, 17)
    if p.sharp then out[#out + 1] = "0" .. x end
    for i = 1, length do
        if p.space and i > 1 then
            out[#out + 1] = " "
            if p.sharp then out[#out + 1] = "0" .. x end
        end
        local c = sbyte(s, i)
        local h = floor(c / 16)
        out[#out + 1] = ssub(digits, h + 1, h + 1) .. ssub(digits, c % 16 + 1, c % 16 + 1)
    end
    w(p, concat(out))
    if p.widPresent and p.wid > width and p.minus then padding(p, p.wid - width) end
end

local function fmtQ(p, s)
    s = truncate(p, s)
    if p.sharp and canBackquote(s) then
        padString(p, "`" .. s .. "`")
        return
    end
    pad(p, quote(s, p.plus))
end

local function printString(p, s, verb)
    if verb == "v" then
        if p.sharpV then fmtQ(p, s) else padString(p, truncate(p, s)) end
    elseif verb == "s" then padString(p, truncate(p, s))
    elseif verb == "x" then fmtSbx(p, s, ldigits)
    elseif verb == "X" then fmtSbx(p, s, udigits)
    elseif verb == "q" then fmtQ(p, s)
    else return false
    end
    return true
end

local function bytesString(s)
    return R.bytesstr(s)
end

local function printBool(p, b, verb)
    if verb == "t" or verb == "v" then
        padString(p, b and "true" or "false")
        return true
    end
    return false
end

local function fmtPointer(p, v, d, verb)
    local u = addr(v)
    if d.k == "slice" then u = v == R.NILS and 0 or addr(v[1]) end
    if d.k == "map" then u = v == R.NILM and 0 or addr(v) end
    if verb == "v" then
        if p.sharpV then
            w(p, "(" .. d.n .. ")(")
            if u == 0 then w(p, "nil") else fmt0x64(p, u, true) end
            w(p, ")")
        else
            if u == 0 then padString(p, "<nil>") else fmt0x64(p, u, not p.sharp) end
        end
    elseif verb == "p" then
        fmt0x64(p, u, not p.sharp)
    elseif verb == "b" or verb == "o" or verb == "d" or verb == "x" or verb == "X" then
        printInteger(p, u, false, verb)
    else
        return false
    end
    return true
end

local compare
compare = function(a, b, d)
    local k = d.k
    if k == "string" then
        if a == b then return 0 end
        return a < b and -1 or 1
    elseif k == "float64" or k == "float32" then
        if a ~= a then return b ~= b and 0 or -1 end
        if b ~= b then return 1 end
        if a < b then return -1 elseif a > b then return 1 end
        return 0
    elseif k == "bool" then
        if a == b then return 0 end
        return a and 1 or -1
    elseif k == "struct" then
        for i, f in ipairs(d.f) do
            local c = compare(a[i], b[i], f.t)
            if c ~= 0 then return c end
        end
        return 0
    elseif k == "array" then
        for i = 1, d.len do
            local c = compare(a[i], b[i], d.e)
            if c ~= 0 then return c end
        end
        return 0
    elseif k == "iface" then
        if a == nil or b == nil then
            if a == nil and b == nil then return 0 end
            return a == nil and -1 or 1
        end
        local da, db = typeof(a), typeof(b)
        if da ~= db then return da.n < db.n and -1 or 1 end
        return compare(unbox(a), unbox(b), da)
    elseif k == "ptr" or k == "chan" or k == "unsafeptr" then
        local x, y = addr(a), addr(b)
        if x == y then return 0 end
        return x < y and -1 or 1
    elseif k == "complex128" or k == "complex64" then
        if a[1] ~= b[1] then return a[1] < b[1] and -1 or 1 end
        if a[2] ~= b[2] then return a[2] < b[2] and -1 or 1 end
        return 0
    end
    if a == b then return 0 end
    return a < b and -1 or 1
end

local function sortedEntries(m, d)
    local entries = {}
    local orig = m[3]
    for ck, v in pairs(m[1]) do
        local key = ck
        if orig and orig[ck] ~= nil then key = orig[ck] end
        if d.kk == "iface" and type(ck) == "table" and not orig then key = nil end
        entries[#entries + 1] = { key, R.unnil(v) }
    end
    table.sort(entries, function(x, y) return compare(x[1], y[1], d.key) < 0 end)
    return entries
end

STATE = { k = "ptr", n = "*fmt.pp", size = 8, cmp = true, m = {}, sig = {} }
STATE.m.Write = function(p, b)
    local str = R.bytesstr(b)
    w(p, str)
    return #str, nil
end
STATE.m.WriteString = function(p, str)
    w(p, str)
    return #str, nil
end
STATE.m.Width = function(p) return p.wid, p.widPresent == true end
STATE.m.Precision = function(p) return p.prec, p.precPresent == true end
STATE.m.Flag = function(p, c)
    if c == 45 then return p.minus == true end
    if c == 43 then return p.plus == true or p.plusV == true end
    if c == 35 then return p.sharp == true or p.sharpV == true end
    if c == 32 then return p.space == true end
    if c == 48 then return p.zero == true end
    return false
end

local function handleMethods(p, v, d, verb)
    if p.erroring then return false end
    if verb == "w" then
        if not d.err or not p.wrapErrs then
            badVerb(p, verb, nil, d, v)
            return true
        end
        verb = "v"
    end
    if d.fmt and d.m and d.m.Format then
        local r = R.decode(verb, 1)
        local ok, err = pcall(d.m.Format, v, { d = STATE, v = p }, r)
        if not ok then
            if type(err) == "string" and (err:find("Terminated", 1, true) or err:find("Too long without", 1, true)) then
                error(err, 0)
            end
            w(p, "%!" .. verb .. "(PANIC=Format method: ")
            local pv = err
            if getmetatable(err) == R.PANIC_MT then
                if err.value ~= nil then pv = err.value else pv = R.panicvalue(err) end
            end
            printArg(p, pv, "v")
            w(p, ")")
        end
        return true
    end
    if p.sharpV then
        if d.gostr and d.m and d.m.GoString then
            local ok, s = pcall(d.m.GoString, v)
            if ok then w(p, s) return true end
        end
        return false
    end
    if verb == "v" or verb == "s" or verb == "x" or verb == "X" or verb == "q" then
        local mname = d.err and "Error" or (d.str and "String" or nil)
        if mname then
            local ok, s = pcall(d.m[mname], v)
            if ok then
                printString(p, s, verb)
            else
                if d.k == "ptr" and v == nil then
                    padString(p, "<nil>")
                    return true
                end
                if type(s) == "string" and (s:find("Terminated", 1, true) or s:find("Too long without", 1, true)) then
                    error(s, 0)
                end
                local oldFlags = { p.wid, p.widPresent, p.prec, p.precPresent, p.minus, p.plus, p.sharp, p.space, p.zero, p.plusV, p.sharpV }
                clearflags(p)
                w(p, "%!" .. verb .. "(PANIC=" .. mname .. " method: ")
                local pv = s
                if getmetatable(s) == R.PANIC_MT then
                    if s.value ~= nil then pv = s.value else pv = R.panicvalue(s) end
                end
                printArg(p, pv, "v")
                w(p, ")")
                p.wid, p.widPresent, p.prec, p.precPresent, p.minus, p.plus, p.sharp, p.space, p.zero, p.plusV, p.sharpV = table.unpack(oldFlags, 1, 11)
            end
            return true
        end
    end
    return false
end

local work = 0

printValue = function(p, v, d, verb, depth, canInterface)
    work = work + 1
    if work >= 1024 then
        work = 0
        R.tick()
    end
    if depth > 0 and canInterface and d.m then
        if handleMethods(p, v, d, verb) then return end
    end
    local k = d.k
    if k == "bool" then
        if not printBool(p, v, verb) then badVerb(p, verb, nil, d, v) end
    elseif k == "int" or k == "int8" or k == "int16" or k == "int32" or k == "int64" then
        if not printInteger(p, v, true, verb) then badVerb(p, verb, nil, d, v) end
    elseif k == "uint" or k == "uint8" or k == "uint16" or k == "uint32" or k == "uint64" or k == "uintptr" then
        if not printInteger(p, v, false, verb) then badVerb(p, verb, nil, d, v) end
    elseif k == "float32" or k == "float64" then
        if not printFloat(p, v, k == "float32" and 32 or 64, verb) then badVerb(p, verb, nil, d, v) end
    elseif k == "complex64" or k == "complex128" then
        if not printComplex(p, v, k == "complex64" and 64 or 128, verb) then badVerb(p, verb, nil, d, v) end
    elseif k == "string" then
        if not printString(p, v, verb) then badVerb(p, verb, nil, d, v) end
    elseif k == "map" then
        if p.sharpV then
            w(p, d.n)
            if v == R.NILM then
                w(p, "(nil)")
                return
            end
            w(p, "{")
        else
            w(p, "map[")
        end
        local entries = sortedEntries(v, d)
        for i, e in ipairs(entries) do
            if i > 1 then w(p, p.sharpV and ", " or " ") end
            printValue(p, e[1], d.key, verb, depth + 1, true)
            w(p, ":")
            printValue(p, e[2], d.e, verb, depth + 1, true)
        end
        w(p, p.sharpV and "}" or "]")
    elseif k == "struct" then
        if p.sharpV then w(p, d.n) end
        w(p, "{")
        for i, f in ipairs(d.f) do
            if i > 1 then w(p, p.sharpV and ", " or " ") end
            if p.plusV or p.sharpV then w(p, f.n .. ":") end
            printValue(p, v[i], f.t, verb, depth + 1, canInterface and f.x)
        end
        w(p, "}")
    elseif k == "iface" then
        if v == nil then
            if p.sharpV then
                w(p, d.n .. "(nil)")
            else
                w(p, "<nil>")
            end
        else
            printValue(p, unbox(v), typeof(v), verb, depth + 1, canInterface)
        end
    elseif k == "array" or k == "slice" then
        if verb == "s" or verb == "q" or verb == "x" or verb == "X" then
            if d.e.k == "uint8" then
                local s
                if k == "slice" then s = bytesString(v) else
                    local t = {}
                    for i = 1, d.len do t[i] = schar(v[i]) end
                    s = concat(t)
                end
                if verb == "s" then padString(p, truncate(p, s)) else printString(p, s, verb) end
                return
            end
        end
        local n, arr, off
        if k == "slice" then
            n, arr, off = v[3], v[1], v[2]
        else
            n, arr, off = d.len, v, 1
        end
        if p.sharpV then
            w(p, d.n)
            if k == "slice" and v == R.NILS then
                w(p, "(nil)")
                return
            end
            w(p, "{")
            for i = 0, n - 1 do
                if i > 0 then w(p, ", ") end
                printValue(p, arr[off + i], d.e, verb, depth + 1, canInterface)
            end
            w(p, "}")
        else
            if d.e.k == "uint8" and (verb == "v" or verb == "d") and d.e == T.uint8 then
                w(p, "[")
                for i = 0, n - 1 do
                    if i > 0 then w(p, " ") end
                    fmtInteger(p, arr[off + i], 10, false, verb, ldigits)
                end
                w(p, "]")
                return
            end
            w(p, "[")
            for i = 0, n - 1 do
                if i > 0 then w(p, " ") end
                printValue(p, arr[off + i], d.e, verb, depth + 1, canInterface)
            end
            w(p, "]")
        end
    elseif k == "ptr" then
        if depth == 0 and v ~= nil then
            local ek = d.e.k
            if ek == "array" or ek == "slice" or ek == "struct" or ek == "map" then
                w(p, "&")
                local target = v
                if ek == "slice" or ek == "map" then target = v[1] end
                printValue(p, target, d.e, verb, depth + 1, canInterface)
                return
            end
        end
        if not fmtPointer(p, v, d, verb) then badVerb(p, verb, nil, d, v) end
    elseif k == "chan" or k == "func" or k == "unsafeptr" then
        if not fmtPointer(p, v, d, verb) then badVerb(p, verb, nil, d, v) end
    else
        w(p, "?")
    end
end

printArg = function(p, value, verb)
    if value == nil then
        if verb == "T" or verb == "v" then padString(p, "<nil>") else badVerb(p, verb, nil, nil, nil) end
        return
    end
    local d = typeof(value)
    if verb == "T" then
        padString(p, truncate(p, d.n))
        return
    end
    local v = unbox(value)
    if verb == "p" then
        if not fmtPointer(p, v, d, "p") then badVerb(p, verb, value) end
        return
    end
    local k = d.k
    if not d.named and d.m == nil then
        if k == "bool" then
            if not printBool(p, v, verb) then badVerb(p, verb, value) end
            return
        elseif k == "string" then
            if not printString(p, v, verb) then badVerb(p, verb, value) end
            return
        elseif k == "int" or k == "int8" or k == "int16" or k == "int32" or k == "int64" then
            if not printInteger(p, v, true, verb) then badVerb(p, verb, value) end
            return
        elseif k == "uint" or k == "uint8" or k == "uint16" or k == "uint32" or k == "uint64" or k == "uintptr" then
            if not printInteger(p, v, false, verb) then badVerb(p, verb, value) end
            return
        elseif k == "float64" or k == "float32" then
            if not printFloat(p, v, k == "float32" and 32 or 64, verb) then badVerb(p, verb, value) end
            return
        end
    end
    if d.m and handleMethods(p, v, d, verb) then return end
    if k == "slice" and d.e.k == "uint8" and not d.named and d.e == T.uint8 then
        if verb == "v" or verb == "d" then
            if p.sharpV then
                w(p, "[]byte")
                if v == R.NILS then
                    w(p, "(nil)")
                    return
                end
                w(p, "{")
                for i = 0, v[3] - 1 do
                    if i > 0 then w(p, ", ") end
                    fmt0x64(p, v[1][v[2] + i], true)
                end
                w(p, "}")
            else
                w(p, "[")
                for i = 0, v[3] - 1 do
                    if i > 0 then w(p, " ") end
                    fmtInteger(p, v[1][v[2] + i], 10, false, verb, ldigits)
                end
                w(p, "]")
            end
            return
        elseif verb == "s" then
            padString(p, truncate(p, bytesString(v)))
            return
        elseif verb == "x" or verb == "X" or verb == "q" then
            printString(p, bytesString(v), verb)
            return
        end
    end
    printValue(p, v, d, verb, 0, true)
end

local function args(a)
    return a[1], a[2], a[3]
end

local function doPrint(p, a)
    local arr, off, n = args(a)
    local prevString = false
    for i = 0, n - 1 do
        local arg = arr[off + i]
        local d = typeof(arg)
        local isString = d ~= nil and d.k == "string"
        if i > 0 and not isString and not prevString then w(p, " ") end
        printArg(p, arg, "v")
        prevString = isString
    end
end

local function doPrintln(p, a)
    local arr, off, n = args(a)
    for i = 0, n - 1 do
        if i > 0 then w(p, " ") end
        printArg(p, arr[off + i], "v")
    end
    w(p, "\n")
end

local function tooLarge(x) return x > 1000000 or x < -1000000 end

local function parsenum(s, start, last)
    if start > last then return 0, false, last + 1 end
    local num, isnum = 0, false
    local i = start
    while i <= last do
        local c = sbyte(s, i)
        if c < 48 or c > 57 then break end
        if tooLarge(num) then return 0, false, last + 1 end
        num = num * 10 + c - 48
        isnum = true
        i = i + 1
    end
    return num, isnum, i
end

local function intFromArg(a, argNum)
    local arr, off, n = args(a)
    local num, isInt = 0, false
    local newArgNum = argNum
    if argNum < n then
        local arg = arr[off + argNum]
        local d = typeof(arg)
        if d and d.k:find("int") then
            local v = unbox(arg)
            if type(v) == "number" then
                num = v
                isInt = true
            end
        end
        newArgNum = argNum + 1
        if tooLarge(num) then
            num = 0
            isInt = false
        end
    end
    return num, isInt, newArgNum
end

local function parseArgNumber(format, i)
    if #format - i + 1 < 3 then return 0, 1, false end
    for j = i + 1, #format do
        if ssub(format, j, j) == "]" then
            local width, ok, newi = parsenum(format, i + 1, j - 1)
            if not ok or newi ~= j then return 0, j - i + 1, false end
            return width - 1, j - i + 1, true
        end
    end
    return 0, 1, false
end

local function argNumber(p, argNum, format, i, numArgs)
    if #format < i or ssub(format, i, i) ~= "[" then return argNum, i, false end
    p.reordered = true
    local index, wid, ok = parseArgNumber(format, i)
    if ok and index >= 0 and index < numArgs then return index, i + wid, true end
    p.goodArgNum = false
    return argNum, i + wid, ok
end

local function doPrintf(p, format, a)
    local arr, off, nargs = args(a)
    local stop = #format
    local argNum = 0
    local afterIndex = false
    p.reordered = false
    p.wrapped = {}
    local i = 1
    while i <= stop do
        p.goodArgNum = true
        local lasti = i
        local pct = sfind(format, "%", i, true)
        if not pct then
            w(p, ssub(format, lasti))
            break
        end
        if pct > lasti then w(p, ssub(format, lasti, pct - 1)) end
        i = pct + 1
        clearflags(p)
        local simple = false
        while i <= stop do
            local c = ssub(format, i, i)
            if c == "#" then p.sharp = true
            elseif c == "0" then p.zero = not p.minus
            elseif c == "+" then p.plus = true
            elseif c == "-" then
                p.minus = true
                p.zero = false
            elseif c == " " then p.space = true
            else
                local b = sbyte(c)
                if b >= 97 and b <= 122 and argNum < nargs then
                    if c == "w" then p.wrapped[#p.wrapped + 1] = argNum end
                    if c == "v" or c == "w" then
                        p.sharpV, p.sharp = p.sharp, false
                        p.plusV, p.plus = p.plus, false
                    end
                    printArg(p, arr[off + argNum], c)
                    argNum = argNum + 1
                    i = i + 1
                    simple = true
                end
                break
            end
            i = i + 1
        end
        if not simple then
            argNum, i, afterIndex = argNumber(p, argNum, format, i, nargs)
            if i <= stop and ssub(format, i, i) == "*" then
                i = i + 1
                p.wid, p.widPresent, argNum = intFromArg(a, argNum)
                if not p.widPresent then w(p, "%!(BADWIDTH)") end
                if p.wid < 0 then
                    p.wid = -p.wid
                    p.minus = true
                    p.zero = false
                end
                afterIndex = false
            else
                p.wid, p.widPresent, i = parsenum(format, i, stop)
                if afterIndex and p.widPresent then p.goodArgNum = false end
            end
            if i + 1 <= stop + 1 and i <= stop and ssub(format, i, i) == "." then
                i = i + 1
                if afterIndex then p.goodArgNum = false end
                argNum, i, afterIndex = argNumber(p, argNum, format, i, nargs)
                if i <= stop and ssub(format, i, i) == "*" then
                    i = i + 1
                    p.prec, p.precPresent, argNum = intFromArg(a, argNum)
                    if p.prec < 0 then
                        p.prec = 0
                        p.precPresent = false
                    end
                    if not p.precPresent then w(p, "%!(BADPREC)") end
                    afterIndex = false
                else
                    p.prec, p.precPresent, i = parsenum(format, i, stop)
                    if not p.precPresent then
                        p.prec = 0
                        p.precPresent = true
                    end
                end
            end
            if not afterIndex then argNum, i, afterIndex = argNumber(p, argNum, format, i, nargs) end
            if i > stop then
                w(p, "%!(NOVERB)")
                break
            end
            local verb, size
            local b = sbyte(format, i)
            if b >= 0x80 then
                local r
                r, size = R.decode(format, i)
                verb = R.encode(r)
            else
                verb, size = schar(b), 1
            end
            i = i + size
            if verb == "%" then
                w(p, "%")
            elseif not p.goodArgNum then
                w(p, "%!" .. verb .. "(BADINDEX)")
            elseif argNum >= nargs then
                w(p, "%!" .. verb .. "(MISSING)")
            else
                if verb == "w" then p.wrapped[#p.wrapped + 1] = argNum end
                if verb == "v" or verb == "w" then
                    p.sharpV, p.sharp = p.sharp, false
                    p.plusV, p.plus = p.plus, false
                end
                printArg(p, arr[off + argNum], verb)
                argNum = argNum + 1
            end
        end
    end
    if not p.reordered and argNum < nargs then
        clearflags(p)
        w(p, "%!(EXTRA ")
        for j = argNum, nargs - 1 do
            if j > argNum then w(p, ", ") end
            local arg = arr[off + j]
            if arg == nil then
                w(p, "<nil>")
            else
                w(p, typeof(arg).n .. "=")
                printArg(p, arg, "v")
            end
        end
        w(p, ")")
    end
end

local function sprintf(format, a, wrapErrs)
    local p = newp()
    clearflags(p)
    p.wrapErrs = wrapErrs
    doPrintf(p, format, a)
    return concat(p.buf), p
end

function M.Sprintf(format, a) return (sprintf(format, a, false)) end
function M.sprintfw(format, a) return (sprintf(format, a, true)) end

function M.Sprint(a)
    local p = newp()
    clearflags(p)
    doPrint(p, a)
    return concat(p.buf)
end

function M.Sprintln(a)
    local p = newp()
    clearflags(p)
    doPrintln(p, a)
    return concat(p.buf)
end

function M.writeOut(s) R.stdout(s) end

function M.wrapped(format, a)
    local _, p = sprintf(format, a, true)
    local arr, off = a[1], a[2]
    local out, n = {}, 0
    for _, idx in ipairs(p.wrapped) do
        local arg = arr[off + idx]
        local d = typeof(arg)
        if d and d.err then
            n = n + 1
            out[n] = arg
        end
    end
    if n == 0 then return R.NILS end
    return { out, 1, n, n }
end

function M.format(value, verb)
    local p = newp()
    clearflags(p)
    printArg(p, value, verb or "v")
    return concat(p.buf)
end

local pending = nil

local function readline()
    local line = read and read() or nil
    return line
end

function M.scanLine()
    if pending then
        local l = pending
        pending = nil
        return l, true
    end
    local l = readline()
    if l == nil then return "", false end
    return l, true
end

local function isspace(c) return c == 32 or c == 9 or c == 10 or c == 13 or c == 11 or c == 12 end

local function store(target, tok, verb)
    local d = typeof(target)
    if d == nil or d.k ~= "ptr" then return "can't scan type: " .. (d and d.n or "<nil>") end
    local cell = unbox(target)
    local e = d.e
    local k = e.k
    local strconv = R.pkg("strconv")
    if k == "string" then
        cell[1] = tok
    elseif k == "bool" then
        local v = ({ ["true"] = true, ["TRUE"] = true, ["True"] = true, t = true, T = true, ["1"] = true,
            ["false"] = false, ["FALSE"] = false, ["False"] = false, f = false, F = false, ["0"] = false, })[tok]
        if v == nil then return "syntax error scanning boolean" end
        cell[1] = v
    elseif k:find("int") then
        local base = 10
        local s = tok
        if verb == "x" or verb == "X" then base = 16
        elseif verb == "o" then base = 8
        elseif verb == "b" then base = 2
        end
        local unsigned = k:sub(1, 1) == "u"
        local bits = ({ int8 = 8, int16 = 16, int32 = 32, uint8 = 8, uint16 = 16, uint32 = 32 })[k] or 64
        local v, code
        if unsigned then v, code = strconv.parseUint(s, verb == "v" and 0 or base, bits) else v, code = strconv.parseInt(s, verb == "v" and 0 or base, bits) end
        if code == 1 then return "expected integer" end
        if code == 2 then return "strconv.ParseInt: parsing " .. quote(s) .. ": value out of range" end
        cell[1] = v
    elseif k == "float64" or k == "float32" then
        local v, code = strconv.parseFloat(tok, k == "float32" and 32 or 64)
        if code ~= 0 then return "strconv.ParseFloat: parsing " .. quote(tok) .. ": invalid syntax" end
        cell[1] = v
    elseif k == "slice" and e.e.k == "uint8" then
        cell[1] = R.strbytes(tok)
    else
        return "can't scan type: " .. d.n
    end
    return nil
end

function M.sscan(str, a, lines, format, useFormat)
    local arr, off, n = a[1], a[2], a[3]
    local i, len = 1, #str
    local count = 0
    if useFormat then
        local fi, flen = 1, #format
        local ai = 0
        while fi <= flen do
            local c = sbyte(format, fi)
            if c == 37 then
                fi = fi + 1
                local width = nil
                local ws = fi
                while fi <= flen and sbyte(format, fi) >= 48 and sbyte(format, fi) <= 57 do fi = fi + 1 end
                if fi > ws then width = tonumber(ssub(format, ws, fi - 1)) end
                local verb = ssub(format, fi, fi)
                fi = fi + 1
                if verb == "%" then
                    while i <= len and isspace(sbyte(str, i)) and sbyte(str, i) ~= 10 do i = i + 1 end
                    if ssub(str, i, i) ~= "%" then return count, "missing literal %" end
                    i = i + 1
                else
                    if ai >= n then return count, "too few operands for format '%" .. verb .. "'" end
                    local tok
                    if verb == "c" then
                        if i > len then return count, "EOF" end
                        local r, size = R.decode(str, i)
                        local target = arr[off + ai]
                        local cell = unbox(target)
                        cell[1] = r
                        i = i + size
                        count = count + 1
                        ai = ai + 1
                    else
                        while i <= len and isspace(sbyte(str, i)) and sbyte(str, i) ~= 10 do i = i + 1 end
                        if i > len then
                            if count == 0 then return count, "EOF" end
                            return count, "unexpected EOF"
                        end
                        local s = i
                        while i <= len and not isspace(sbyte(str, i)) and (not width or i - s < width) do i = i + 1 end
                        tok = ssub(str, s, i - 1)
                        local nextc = ssub(format, fi, fi)
                        if nextc ~= "" and nextc ~= "%" and not isspace(sbyte(nextc)) then
                            local stopAt = tok:find(nextc, 1, true)
                            if stopAt then
                                i = s + stopAt - 1
                                tok = ssub(tok, 1, stopAt - 1)
                            end
                        end
                        local err = store(arr[off + ai], tok, verb)
                        if err then return count, err end
                        count = count + 1
                        ai = ai + 1
                    end
                end
            elseif isspace(c) then
                local nl = c == 10
                fi = fi + 1
                while fi <= flen and isspace(sbyte(format, fi)) do
                    if sbyte(format, fi) == 10 then nl = true end
                    fi = fi + 1
                end
                while i <= len and isspace(sbyte(str, i)) and (nl or sbyte(str, i) ~= 10) do i = i + 1 end
            else
                while i <= len and isspace(sbyte(str, i)) and sbyte(str, i) ~= 10 and false do i = i + 1 end
                if sbyte(str, i) ~= c then
                    if i > len then return count, "unexpected EOF" end
                    return count, "input does not match format"
                end
                i = i + 1
                fi = fi + 1
            end
        end
        if ai < n then return count, "too many operands" end
        return count, ""
    end
    for ai = 0, n - 1 do
        while i <= len do
            local c = sbyte(str, i)
            if c == 10 and lines then
                if count < n then return count, "unexpected newline" end
                break
            end
            if not isspace(c) then break end
            i = i + 1
        end
        if i > len then
            if count == 0 then return count, "EOF" end
            return count, "unexpected EOF"
        end
        local s = i
        while i <= len and not isspace(sbyte(str, i)) do i = i + 1 end
        local tok = ssub(str, s, i - 1)
        local err = store(arr[off + ai], tok, "v")
        if err then return count, err end
        count = count + 1
    end
    if lines then
        while i <= len do
            local c = sbyte(str, i)
            if c == 10 then break end
            if not isspace(c) then return count, "expected newline" end
            i = i + 1
        end
    end
    return count, ""
end

function M.scanTokens(a)
    local arr, off, n = a[1], a[2], a[3]
    local count = 0
    for ai = 0, n - 1 do
        local tok
        while true do
            local line = pending
            if line == nil then
                line = readline()
                if line == nil then
                    if count == 0 then return count, "EOF" end
                    return count, "unexpected EOF"
                end
            end
            local s, e = line:find("%S+")
            if s then
                tok = ssub(line, s, e)
                local rest = ssub(line, e + 1)
                if rest:find("%S") then pending = rest else pending = nil end
                break
            end
            pending = nil
        end
        local err = store(arr[off + ai], tok, "v")
        if err then return count, err end
        count = count + 1
    end
    return count, ""
end

M.ldigits = ldigits
M.printArg = function(value, verb) return M.format(value, verb) end

return M
