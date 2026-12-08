-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Number formatting for printf and iostreams, matching glibc digit for digit.

Lua's own formatting rounds exact ties away from zero; C rounds them to even. Ties are rare (the number must be
exactly half way, like 0.125 printed with two digits) and are fixed here by rounding the exact decimal digits.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may be removed or changed at any time.

@local
]]

local floor, abs, huge = math.floor, math.abs, math.huge
local format, rep, sub, byte, char, find, upper = string.format, string.rep, string.sub, string.byte, string.char, string.find, string.upper

local rt = require "cc.internal.cfamily.rt"
local halves, udec64, sdec64 = rt.halves, rt.udec64, rt.sdec64

local TWO31 = 2147483648

local M = {}

local function round_half_even(s)
    local body = sub(s, 1, -2)
    local last = nil
    for i = #body, 1, -1 do
        local c = byte(body, i)
        if c >= 48 and c <= 57 then
            last = i
            break
        end
    end
    if not last then return body end
    local d = byte(body, last) - 48
    if d % 2 == 0 then
        if sub(body, -1) == "." then body = sub(body, 1, -2) end
        return body
    end
    local chars = {}
    for i = 1, #body do chars[i] = sub(body, i, i) end
    local i = last
    while true do
        local c = chars[i]
        if c == "." then
            i = i - 1
        elseif c == "-" or i < 1 then
            table.insert(chars, i + 1, "1")
            break
        else
            local n = byte(c) - 48 + 1
            if n == 10 then
                chars[i] = "0"
                i = i - 1
                if i < 1 then
                    table.insert(chars, 1, "1")
                    break
                end
            else
                chars[i] = char(48 + n)
                break
            end
        end
    end
    local out = table.concat(chars)
    if sub(out, -1) == "." then out = sub(out, 1, -2) end
    return out
end

local function exponent10(v)
    local s = format("%.17e", v)
    local e = find(s, "e", 1, true)
    return tonumber(sub(s, e + 1))
end

local function is_tie(v, d)
    v = abs(v)
    if d >= 0 then
        if d > 1000 then return false end
        local y = v * 2 ^ (d + 1)
        return y < 9007199254740992 and y == floor(y) and y % 2 == 1
    end
    local k = -d
    if k > 22 then return false end
    local y = v / 2 ^ (k - 1)
    if y >= 9007199254740992 or y ~= floor(y) or y % 2 ~= 1 then return false end
    return y % (5 ^ k) == 0
end

local function fixed(v, prec)
    if prec > 99 then
        local s = fixed(v, 99)
        return s .. rep("0", prec - 99)
    end
    if is_tie(v, prec) and prec < 99 then
        return round_half_even(format("%." .. (prec + 1) .. "f", v))
    end
    return format("%." .. prec .. "f", v)
end

local function sci(v, prec)
    if prec > 99 then prec = 99 end
    if v == 0 then
        local m = prec > 0 and "0." .. rep("0", prec) or "0"
        if 1 / v < 0 then m = "-" .. m end
        return m, 0
    end
    local e10 = exponent10(v)
    local s
    if prec < 99 and is_tie(v, prec - e10) then
        local exact = format("%." .. (prec + 1) .. "e", v)
        local epos = find(exact, "e", 1, true)
        local mant = round_half_even(sub(exact, 1, epos - 1))
        local exp = tonumber(sub(exact, epos + 1))
        local neg = sub(mant, 1, 1) == "-"
        local digits = neg and sub(mant, 2) or mant
        if sub(digits, 1, 2) == "10" then
            digits = "1" .. (prec > 0 and "." .. rep("0", prec) or "")
            exp = exp + 1
        end
        return (neg and "-" or "") .. digits, exp
    end
    s = format("%." .. prec .. "e", v)
    local epos = find(s, "e", 1, true)
    return sub(s, 1, epos - 1), tonumber(sub(s, epos + 1))
end

local function exp_text(exp)
    local sign = exp < 0 and "-" or "+"
    local a = abs(exp)
    return sign .. (a < 10 and "0" .. a or tostring(a))
end

local function strip_zeros(s)
    if not find(s, ".", 1, true) then return s end
    s = s:gsub("0+$", "")
    if sub(s, -1) == "." then s = sub(s, 1, -2) end
    return s
end

local function hexfloat(v, prec, upperCase)
    local neg = v < 0 or v == 0 and 1 / v < 0
    v = abs(v)
    local s
    if v == 0 then
        s = "0x0" .. (prec and prec > 0 and "." .. rep("0", prec) or "") .. "p+0"
    else
        local m, e = math.frexp(v)
        m = m * 2
        e = e - 1
        if e < -1022 then
            m = v / 2 ^ -1022
            e = -1022
        end
        local lead = floor(m)
        local frac = m - lead
        local digits = {}
        for i = 1, 13 do
            frac = frac * 16
            local d = floor(frac)
            digits[i] = format("%x", d)
            frac = frac - d
        end
        local ds = table.concat(digits):gsub("0+$", "")
        if prec then
            if #ds > prec then
                local all = lead * 16 ^ #ds + tonumber(ds ~= "" and ds or "0", 16)
                local drop = #ds - prec
                local unit = 16 ^ drop
                local q = floor(all / unit)
                local r = all - q * unit
                if r > unit / 2 or r == unit / 2 and q % 2 == 1 then q = q + 1 end
                local newLead = floor(q / 16 ^ prec)
                local rest = q - newLead * 16 ^ prec
                lead = newLead
                ds = prec > 0 and format("%0" .. prec .. "x", rest) or ""
            else
                ds = ds .. rep("0", prec - #ds)
            end
        end
        s = "0x" .. format("%x", lead) .. (ds ~= "" and "." .. ds or "") .. "p" .. (e < 0 and "-" or "+") .. abs(e)
    end
    if upperCase then s = upper(s) end
    return (neg and "-" or "") .. s
end

function M.float(v, conv, flags, width, prec)
    local alt = flags and find(flags, "#", 1, true)
    local up = conv == "F" or conv == "E" or conv == "G" or conv == "A"
    local body
    local neg = false
    if v ~= v then
        body = "nan"
        neg = true
    elseif v == huge or v == -huge then
        body = "inf"
        neg = v < 0
    end
    if body then
        if up then body = upper(body) end
        local sign = neg and "-" or flags and find(flags, "+", 1, true) and "+" or flags and find(flags, " ", 1, true) and " " or ""
        return M.pad(sign .. body, width, flags and find(flags, "-", 1, true), false)
    end
    local lower = conv:lower()
    local p = prec
    local negzero = v == 0 and 1 / v < 0
    if negzero then v = 0.0 end
    if lower == "a" then
        body = hexfloat(v, p, up)
    elseif lower == "f" then
        body = fixed(v, p or 6)
        if alt and (p == 0) then body = body .. "." end
    elseif lower == "e" then
        local m, e = sci(v, p or 6)
        if alt and p == 0 then m = m .. "." end
        body = m .. (up and "E" or "e") .. exp_text(e)
    else
        local P = p or 6
        if P == 0 then P = 1 end
        local m, x = sci(v, P - 1)
        if P > x and x >= -4 then
            body = fixed(v, P - 1 - x)
            if not alt then body = strip_zeros(body) end
        else
            if not alt then m = strip_zeros(m) end
            body = m .. (up and "E" or "e") .. exp_text(x)
        end
        if alt and not find(body, ".", 1, true) then
            local epos = find(body, "[eE]")
            if epos then body = sub(body, 1, epos - 1) .. "." .. sub(body, epos) else body = body .. "." end
        end
    end
    if negzero and sub(body, 1, 1) ~= "-" then body = "-" .. body end
    if sub(body, 1, 1) ~= "-" and flags then
        if find(flags, "+", 1, true) then body = "+" .. body elseif find(flags, " ", 1, true) then body = " " .. body end
    end
    if up and lower ~= "a" then body = upper(body) end
    return M.pad(body, width, flags and find(flags, "-", 1, true), flags and find(flags, "0", 1, true))
end

function M.pad(s, width, left, zeros)
    if not width or #s >= width then return s end
    local n = width - #s
    if left then return s .. rep(" ", n) end
    if zeros then
        local prefix = s:match("^[%+%- ]?0[xX]") or s:match("^[%+%- ]")
        if prefix then return prefix .. rep("0", n) .. sub(s, #prefix + 1) end
        return rep("0", n) .. s
    end
    return rep(" ", n) .. s
end

local function to_base(hi, lo, base, upperCase)
    if hi == 0 and lo == 0 then return "0" end
    if base == 16 then
        local s
        if hi > 0 then s = format("%x", hi) .. format("%08x", lo) else s = format("%x", lo) end
        return upperCase and upper(s) or s
    end
    local digits = {}
    while hi > 0 or lo > 0 do
        local d = lo % 8
        digits[#digits + 1] = char(48 + d)
        lo = floor(lo / 8) + (hi % 8) * 536870912
        hi = floor(hi / 8)
    end
    return string.reverse(table.concat(digits))
end

local function arg_bits(v, length)
    if type(v) == "boolean" then v = v and 1 or 0 end
    local hi, lo = halves(v)
    if length == "hh" then return 0, lo % 256
    elseif length == "h" then return 0, lo % 65536
    elseif length == "" or length == nil then return 0, lo
    end
    return hi, lo
end

function M.int(v, conv, flags, width, prec, length)
    local hi, lo = arg_bits(v, length)
    local digits
    local neg = false
    local bitsWide = (length == "hh" and 8) or (length == "h" and 16) or ((length == "" or length == nil) and 32) or 64
    if conv == "d" or conv == "i" then
        if bitsWide < 64 then
            local x = lo
            local half = 2 ^ (bitsWide - 1)
            if x >= half then x = x - 2 ^ bitsWide end
            if x < 0 then
                neg = true
                x = -x
            end
            digits = format("%d", x)
        else
            if hi >= TWO31 then
                neg = true
                digits = sub(sdec64(hi, lo), 2)
            else
                digits = udec64(hi, lo)
            end
        end
    elseif conv == "u" then
        digits = udec64(hi, lo)
    elseif conv == "x" or conv == "X" then
        digits = to_base(hi, lo, 16, conv == "X")
    else
        digits = to_base(hi, lo, 8, false)
    end
    local zeroValue = hi == 0 and lo == 0
    if prec then
        if prec == 0 and zeroValue then digits = "" end
        if #digits < prec then digits = rep("0", prec - #digits) .. digits end
    end
    local prefix = ""
    local alt = flags and find(flags, "#", 1, true)
    if alt then
        if (conv == "x" or conv == "X") and not zeroValue then prefix = conv == "x" and "0x" or "0X" end
        if conv == "o" and sub(digits, 1, 1) ~= "0" then digits = "0" .. digits end
    end
    local sign = ""
    if neg then sign = "-"
    elseif (conv == "d" or conv == "i") and flags then
        if find(flags, "+", 1, true) then sign = "+" elseif find(flags, " ", 1, true) then sign = " " end
    end
    local s = sign .. prefix .. digits
    local left = flags and find(flags, "-", 1, true)
    local zeros = flags and find(flags, "0", 1, true) and not prec and not left
    if zeros and width and #s < width then
        return sign .. prefix .. rep("0", width - #s) .. digits
    end
    return M.pad(s, width, left, false)
end

function M.d(v)
    if v == 0 then return "0" end
    return format("%d", v)
end

return M
