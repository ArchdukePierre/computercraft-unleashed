-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Formatting for the C# runtime: composite format strings ({0,5:F2}) and
.NET's standard and custom numeric format strings, with the en-US culture.

Standard formats (F, N, E, P, C, G with a precision) round the exact binary value
of a double, ties to even; custom formats (0.00, #,##0) first take 15 significant
digits (7 for float) and then round ties away from zero, as .NET does.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local CS = require "cc.internal.csharp.rt"
local int64 = require "cc.internal.managed.int64"
local bignum = require "cc.internal.managed.bignum"

local type, getmetatable, tostring, tonumber = type, getmetatable, tostring, tonumber
local byte, sub, rep, format, upper, lower, find = string.byte, string.sub, string.rep, string.format, string.upper, string.lower, string.find
local concat, abs, huge = table.concat, math.abs, math.huge

local fail = CS.fail

local function bad_format() fail(CS.FormatException, "Format specifier was invalid.") end

local function exact_digits(x)
    if x == 0 then return "0", 0 end
    local m, e = math.frexp(x)
    m = m * 9007199254740992
    e = e - 53
    while m % 2 == 0 do
        m = m / 2
        e = e + 1
    end
    if e >= 0 then
        local v = bignum.mul(bignum.fromnumber(m), bignum.pow(bignum.fromnumber(2), e))
        return bignum.tostring(v), 0
    end
    local v = bignum.mul(bignum.fromnumber(m), bignum.pow(bignum.fromnumber(5), -e))
    return bignum.tostring(v), e
end
CS.exactDigits = exact_digits

local function round_keep(d, e, keep, mode)
    local n = #d
    if keep >= n then return d, e end
    if keep < 0 then return "0", e + n end
    local first = byte(d, keep + 1) - 48
    local up
    if first > 5 then
        up = true
    elseif first < 5 then
        up = false
    else
        local rest_zero = not find(d, "[1-9]", keep + 2)
        if not rest_zero then
            up = true
        elseif mode == "away" then
            up = true
        else
            local prev = keep > 0 and byte(d, keep) - 48 or 0
            up = prev % 2 == 1
        end
    end
    local kept = sub(d, 1, keep)
    local ne = e + (n - keep)
    if up then
        local digits = {}
        for i = 1, keep do digits[i] = byte(kept, i) - 48 end
        local i = keep
        while i >= 1 do
            if digits[i] == 9 then
                digits[i] = 0
                i = i - 1
            else
                digits[i] = digits[i] + 1
                break
            end
        end
        local s = {}
        if i < 1 then s[1] = "1" end
        for j = 1, keep do s[#s + 1] = tostring(digits[j]) end
        kept = concat(s)
    end
    if kept == "" then kept = "0" end
    kept = kept:gsub("^0+(%d)", "%1")
    return kept, ne
end

local function fixed_parts(d, e, decimals, mode)
    local keep = #d + e + decimals
    d, e = round_keep(d, e, keep, mode)
    local ip, fp
    local point = #d + e
    if point <= 0 then
        ip = "0"
        fp = rep("0", -point) .. d
    elseif e >= 0 then
        ip = d .. rep("0", e)
        fp = ""
    else
        ip = sub(d, 1, point)
        fp = sub(d, point + 1)
    end
    if #fp < decimals then fp = fp .. rep("0", decimals - #fp) else fp = sub(fp, 1, decimals) end
    ip = ip:gsub("^0+(%d)", "%1")
    if d == "0" then ip = "0" end
    return ip, fp
end

local function sig_digits(d, e, n, mode)
    if d == "0" then return "0", 0 end
    local nd, ne = round_keep(d, e, n, mode)
    return nd, #nd + ne - 1
end

local function from_value(v, kind)
    if kind == "int" then
        local neg = v < 0
        if neg then v = -v end
        return { neg = neg, d = format("%d", v), e = 0, kind = "int" }
    elseif kind == "long" then
        local s = int64.tostring(v)
        local neg = sub(s, 1, 1) == "-"
        if neg then s = sub(s, 2) end
        return { neg = neg, d = s, e = 0, kind = "int" }
    elseif kind == "ulong" then
        return { neg = false, d = int64.tounsigned(v), e = 0, kind = "int" }
    elseif kind == "decimal" then
        local s = CS.Decimal.digits(v)
        return { neg = CS.Decimal.isNeg(v), d = s.d, e = s.e, kind = "decimal", scale = s.scale }
    end
    local neg = v < 0 or (v == 0 and 1 / v < 0)
    if neg then v = -v end
    local d, e = exact_digits(v)
    return { neg = neg, d = d, e = e, kind = kind }
end

local function group(ip)
    local n = #ip
    if n <= 3 then return ip end
    local parts = {}
    local first = n % 3
    if first > 0 then parts[1] = sub(ip, 1, first) end
    for i = first + 1, n, 3 do parts[#parts + 1] = sub(ip, i, i + 2) end
    return concat(parts, ",")
end

local function is_zero_digits(s) return not find(s, "[1-9]") end

local function std_round_mode(num) return num.kind == "decimal" and "away" or "even" end

local function fmt_fixed(num, decimals, grouped)
    local ip, fp = fixed_parts(num.d, num.e, decimals, std_round_mode(num))
    if grouped then ip = group(ip) end
    local s = decimals > 0 and ip .. "." .. fp or ip
    if num.neg and (not (is_zero_digits(ip) and is_zero_digits(fp)) or num.kind == "double" or num.kind == "float") then
        if num.kind ~= "decimal" and num.kind ~= "int" or not (is_zero_digits(ip) and is_zero_digits(fp)) then return "-" .. s end
    end
    return s
end

local function exp_string(x, min_digits, ch, plus_always)
    local sign = x < 0 and "-" or (plus_always and "+" or "")
    local digits = format("%d", abs(x))
    if #digits < min_digits then digits = rep("0", min_digits - #digits) .. digits end
    return ch .. sign .. digits
end

local function fmt_exp(num, decimals, ch)
    local d, x = sig_digits(num.d, num.e, decimals + 1, std_round_mode(num))
    if d == "0" then x = 0 end
    if #d < decimals + 1 then d = d .. rep("0", decimals + 1 - #d) end
    local s = sub(d, 1, 1)
    if decimals > 0 then s = s .. "." .. sub(d, 2, decimals + 1) end
    s = s .. exp_string(x, 3, ch, true)
    if num.neg then s = "-" .. s end
    return s
end

local function fmt_general(num, n, ch)
    local d, x = sig_digits(num.d, num.e, n, num.kind == "decimal" and "away" or "even")
    d = d:gsub("0+$", "")
    if d == "" then d = "0" end
    local s
    if d == "0" then
        s = "0"
    elseif x < -5 or x >= n then
        s = sub(d, 1, 1)
        if #d > 1 then s = s .. "." .. sub(d, 2) end
        s = s .. exp_string(x, 2, ch, true)
    elseif x < 0 then
        s = "0." .. rep("0", -x - 1) .. d
    elseif #d <= x + 1 then
        s = d .. rep("0", x + 1 - #d)
    else
        s = sub(d, 1, x + 1) .. "." .. sub(d, x + 2)
    end
    if num.neg and (d ~= "0" or num.kind == "double" or num.kind == "float") then s = "-" .. s end
    return s
end

local function fmt_hex(v, kind, width, digits, lowercase)
    local s
    if kind == "long" or kind == "ulong" then
        s = upper(int64.toradix2(v, 4))
    else
        if v < 0 then v = v + 2 ^ (width or 32) end
        s = format("%X", v)
    end
    if #s < digits then s = rep("0", digits - #s) .. s end
    if lowercase then s = lower(s) end
    return s
end

local custom

local function fmt_number(v, kind, f, width)
    if f == nil or f == "" then
        if kind == "double" then return CS.dtostr(v) end
        if kind == "float" then return CS.ftostr(v) end
        if kind == "decimal" then return CS.Decimal.tostr(v) end
        if kind == "long" then return int64.tostring(v) end
        if kind == "ulong" then return int64.tounsigned(v) end
        return format("%d", v)
    end
    local c = sub(f, 1, 1)
    local prec_s = sub(f, 2)
    local is_std = #f <= 3 and c:match("%a") and (prec_s == "" or prec_s:match("^%d%d?$"))
    if not is_std then return custom(v, kind, f) end
    local prec = prec_s ~= "" and tonumber(prec_s) or nil
    local uc = upper(c)
    if kind == "double" or kind == "float" then
        if v ~= v then return "NaN" end
        if v == huge then return CS.INF end
        if v == -huge then return "-" .. CS.INF end
    end
    if uc == "R" then
        if kind == "double" then return CS.shortest(v, false) end
        if kind == "float" then return CS.shortest(v, true) end
        if kind == "decimal" or kind == "int" or kind == "long" or kind == "ulong" then bad_format() end
    end
    if uc == "D" then
        if kind ~= "int" and kind ~= "long" and kind ~= "ulong" then bad_format() end
        local num = from_value(v, kind)
        local d = num.d
        if prec and #d < prec then d = rep("0", prec - #d) .. d end
        return num.neg and "-" .. d or d
    end
    if uc == "X" then
        if kind ~= "int" and kind ~= "long" and kind ~= "ulong" then bad_format() end
        return fmt_hex(v, kind, width, prec or 0, c == "x")
    end
    if uc == "B" then
        if kind ~= "int" and kind ~= "long" and kind ~= "ulong" then bad_format() end
        local s = int64.toradix2(v, 1)
        if kind == "int" and v < 0 then s = sub(s, -(width or 32)) end
        if prec and #s < prec then s = rep("0", prec - #s) .. s end
        return s
    end
    local num = from_value(v, kind)
    if uc == "F" then return fmt_fixed(num, prec or 2, false) end
    if uc == "N" then return fmt_fixed(num, prec or 2, true) end
    if uc == "E" then return fmt_exp(num, prec or 6, c) end
    if uc == "P" then
        num.e = num.e + 2
        local s = fmt_fixed(num, prec or 2, true)
        return s .. "%"
    end
    if uc == "C" then
        local neg = num.neg
        num.neg = false
        local s = "$" .. fmt_fixed(num, prec or 2, true)
        if neg then return "(" .. s .. ")" end
        return s
    end
    if uc == "G" then
        if prec == nil or prec == 0 then
            if kind == "double" then return CS.shortest(v, false) end
            if kind == "float" then return CS.shortest(v, true) end
            if kind == "decimal" then return CS.Decimal.tostr(v) end
            return fmt_number(v, kind, nil)
        end
        return fmt_general(num, prec, c == "g" and "e" or "E")
    end
    bad_format()
end
CS.fmtNumber = fmt_number

local function sections(f)
    local list, cur, i, n = {}, {}, 1, #f
    while i <= n do
        local ch = sub(f, i, i)
        if ch == "\\" then
            cur[#cur + 1] = sub(f, i, i + 1)
            i = i + 2
        elseif ch == "'" or ch == "\"" then
            local close = find(f, ch, i + 1, true) or n
            cur[#cur + 1] = sub(f, i, close)
            i = close + 1
        elseif ch == ";" then
            list[#list + 1] = concat(cur)
            cur = {}
            i = i + 1
        else
            cur[#cur + 1] = ch
            i = i + 1
        end
    end
    list[#list + 1] = concat(cur)
    return list
end

local function parse_section(sec)
    local tokens = {}
    local int_digits, int_zeros_from, frac_digits, frac_zeros = 0, nil, 0, 0
    local seen_point, grouping, percent, permille, scale = false, false, 0, 0, 0
    local exp = nil
    local i, n = 1, #sec
    while i <= n do
        local ch = sub(sec, i, i)
        if ch == "0" or ch == "#" then
            if seen_point then
                frac_digits = frac_digits + 1
                if ch == "0" then frac_zeros = frac_digits end
            else
                int_digits = int_digits + 1
                if ch == "0" and not int_zeros_from then int_zeros_from = int_digits end
            end
            tokens[#tokens + 1] = { t = "digit", c = ch, frac = seen_point }
            i = i + 1
        elseif ch == "." then
            if not seen_point then
                seen_point = true
                tokens[#tokens + 1] = { t = "point" }
            end
            i = i + 1
        elseif ch == "," then
            local nxt = sub(sec, i + 1, i + 1)
            if not seen_point and (nxt == "0" or nxt == "#") and int_digits > 0 then
                grouping = true
            elseif not seen_point and int_digits > 0 then
                scale = scale + 3
            end
            i = i + 1
        elseif ch == "%" then
            percent = percent + 1
            tokens[#tokens + 1] = { t = "lit", s = "%" }
            i = i + 1
        elseif (ch == "E" or ch == "e") and (sub(sec, i + 1, i + 1) == "0" or sub(sec, i + 1, i + 2):match("^[+-]0")) then
            local j = i + 1
            local sign = sub(sec, j, j)
            local plus = false
            if sign == "+" then
                plus = true
                j = j + 1
            elseif sign == "-" then
                j = j + 1
            end
            local zeros = 0
            while sub(sec, j, j) == "0" do
                zeros = zeros + 1
                j = j + 1
            end
            exp = { ch = ch, plus = plus, digits = zeros }
            tokens[#tokens + 1] = { t = "exp" }
            i = j
        elseif ch == "\\" then
            tokens[#tokens + 1] = { t = "lit", s = sub(sec, i + 1, i + 1) }
            i = i + 2
        elseif ch == "'" or ch == "\"" then
            local close = find(sec, ch, i + 1, true) or (n + 1)
            tokens[#tokens + 1] = { t = "lit", s = sub(sec, i + 1, close - 1) }
            i = close + 1
        else
            tokens[#tokens + 1] = { t = "lit", s = ch }
            i = i + 1
        end
    end
    return {
        tokens = tokens, int_digits = int_digits, int_zeros = int_zeros_from and (int_digits - int_zeros_from + 1) or 0,
        frac_digits = frac_digits, frac_zeros = frac_zeros, grouping = grouping, percent = percent, scale = scale,
        exp = exp, has_digits = int_digits + frac_digits > 0, permille = permille,
    }
end

local function custom_number(v, kind)
    local num = from_value(v, kind)
    if (kind == "double" or kind == "float") and num.d ~= "0" then
        local d, e = round_keep(num.d, num.e, kind == "float" and 7 or 15, "even")
        num.d, num.e = d, e
    end
    return num
end

local function apply_section(num, s, neg_section)
    local mode = "away"
    num.e = num.e + 2 * s.percent - s.scale
    local out = {}
    local int_s, frac_s
    local exp_value
    if s.exp then
        local total = s.int_digits + s.frac_digits
        local d, x = sig_digits(num.d, num.e, total > 0 and total or 1, mode)
        if d == "0" then x = s.int_digits - 1 end
        local ints = s.int_digits > 0 and s.int_digits or 1
        if #d < total then d = d .. rep("0", total - #d) end
        int_s = sub(d, 1, ints)
        frac_s = sub(d, ints + 1, ints + s.frac_digits)
        exp_value = x - (ints - 1)
    else
        int_s, frac_s = fixed_parts(num.d, num.e, s.frac_digits, mode)
    end
    local keep = #frac_s
    while keep > s.frac_zeros and sub(frac_s, keep, keep) == "0" do keep = keep - 1 end
    frac_s = sub(frac_s, 1, keep)
    local is_zero = is_zero_digits(int_s) and is_zero_digits(frac_s)
    if int_s == "0" or is_zero_digits(int_s) then int_s = "" end
    if #int_s < s.int_zeros then int_s = rep("0", s.int_zeros - #int_s) .. int_s end
    if s.grouping and #int_s > 0 then int_s = group(int_s) end
    local int_done, frac_pos, point_done = false, 0, false
    for _, tok in ipairs(s.tokens) do
        if tok.t == "digit" then
            if not tok.frac then
                if not int_done then
                    out[#out + 1] = int_s
                    int_done = true
                end
            else
                frac_pos = frac_pos + 1
                if frac_pos <= #frac_s then
                    if not point_done then
                        out[#out + 1] = "."
                        point_done = true
                    end
                    out[#out + 1] = sub(frac_s, frac_pos, frac_pos)
                end
            end
        elseif tok.t == "point" then
            if not int_done then
                out[#out + 1] = int_s
                int_done = true
            end
            if #frac_s > 0 and not point_done then
                out[#out + 1] = "."
                point_done = true
            end
        elseif tok.t == "exp" then
            if not int_done then
                out[#out + 1] = int_s
                int_done = true
            end
            local e = s.exp
            local x = exp_value or 0
            local sign = x < 0 and "-" or (e.plus and "+" or "")
            local digits = format("%d", abs(x))
            if #digits < e.digits then digits = rep("0", e.digits - #digits) .. digits end
            out[#out + 1] = e.ch .. sign .. digits
        else
            out[#out + 1] = tok.s
        end
    end
    local text = concat(out)
    return text, is_zero
end

custom = function(v, kind, f)
    if kind == "double" or kind == "float" then
        if v ~= v then return "NaN" end
        if v == huge then return CS.INF end
        if v == -huge then return "-" .. CS.INF end
    end
    local secs = sections(f)
    local parsed = {}
    for i, sec in ipairs(secs) do parsed[i] = parse_section(sec) end
    local num = custom_number(v, kind)
    local neg = num.neg
    local idx = 1
    if neg and #parsed >= 2 and secs[2] ~= "" then idx = 2 end
    local sec = parsed[idx]
    num.neg = false
    local text, is_zero = apply_section({ d = num.d, e = num.e, neg = false, kind = num.kind }, sec, idx == 2)
    if is_zero and #parsed >= 3 then
        local z = parsed[3]
        local ztext = apply_section({ d = "0", e = 0, neg = false, kind = num.kind }, z, false)
        return ztext
    end
    if is_zero and idx == 2 then
        text = apply_section({ d = num.d, e = num.e, neg = false, kind = num.kind }, parsed[1], false)
        return text
    end
    if neg and idx == 1 and (not is_zero or num.kind == "double" or num.kind == "float") then
        if not (is_zero and not parsed[1].has_digits) then text = "-" .. text end
        if is_zero and text == "-" then text = "" end
    end
    return text
end

function CS.fmtInt(v, f, width) return fmt_number(v, "int", f, width) end
function CS.fmtLong(v, f) return fmt_number(v, "long", f) end
function CS.fmtULong(v, f) return fmt_number(v, "ulong", f) end
function CS.fmtDouble(v, f) return fmt_number(v, "double", f) end
function CS.fmtFloat(v, f) return fmt_number(v, "float", f) end
function CS.fmtDecimal(v, f) return fmt_number(v, "decimal", f) end

local tag_kind = { l = "long", U = "ulong", d = "double", f = "float", s = "int", B = "int", b = "int", S = "int", u = "int" }
local tag_width = { s = 16, b = 8, B = 8, S = 16, u = 32 }

local function fmt_enum(c, v, f)
    local u = upper(f)
    if u == "G" or u == "" then return CS.enumName(c, v) end
    if u == "D" then return format("%d", v) end
    if u == "X" then return fmt_hex(v, "int", 32, 8, false) end
    if u == "F" then
        local saved = c.__flags
        c.__flags = true
        local s = CS.enumName(c, v)
        c.__flags = saved
        return s
    end
    fail(CS.FormatException, "Format string can be only \"G\", \"g\", \"X\", \"x\", \"F\", \"f\", \"D\" or \"d\".")
end

local function fmt_any(v, f)
    if v == nil then return "" end
    local t = type(v)
    if f == nil or f == "" then return CS.str(v) end
    if t == "number" then return fmt_number(v, "int", f) end
    if t == "string" or t == "boolean" then return CS.str(v) end
    if t == "table" then
        local mt = getmetatable(v)
        if mt then
            local tag = mt.__boxtag
            if tag then
                if tag == "c" then return CS.chr(v.v) end
                return fmt_number(v.v, tag_kind[tag], f, tag_width[tag])
            end
            if mt.__enumbox then return fmt_enum(mt.__enumbox, v.v, f) end
            if mt == CS.Decimal then return fmt_number(v, "decimal", f) end
            if mt.__name == "int64" then return fmt_number(v, "long", f) end
            local tsf = v.ToStringFormat
            if tsf then return tsf(v, f) end
            local ts = v.ToString
            if ts and rawget(mt, "__formattable") then return ts(v, f) end
        end
    end
    return CS.str(v)
end
CS.fmtAny = fmt_any

local function align(s, width)
    if width == nil then return s end
    local pad = abs(width) - #s
    if pad <= 0 then return s end
    if width > 0 then return rep(" ", pad) .. s end
    return s .. rep(" ", pad)
end

function CS.fmtValue(v, f, width)
    return align(fmt_any(v, f), width)
end

local function format_error(msg)
    fail(CS.FormatException, "Input string was not in a correct format. " .. msg)
end

function CS.format(fmt, args)
    if fmt == nil then
        local e = CS.newEx(CS.ArgumentNullException)
        e._param = "format"
        CS.throwAt(e, 3)
    end
    local out = {}
    local i, n = 1, #fmt
    local nargs = args and args.n or 0
    while i <= n do
        local ch = sub(fmt, i, i)
        if ch == "{" then
            if sub(fmt, i + 1, i + 1) == "{" then
                out[#out + 1] = "{"
                i = i + 2
            else
                local j = i + 1
                local digits_start = j
                while j <= n and sub(fmt, j, j):match("%d") do j = j + 1 end
                if j == digits_start then
                    if j > n then format_error("Failure to parse near offset " .. (j - 1) .. ". Format item ends prematurely.") end
                    format_error("Failure to parse near offset " .. (j - 1) .. ". Expected an ASCII digit.")
                end
                local index = tonumber(sub(fmt, digits_start, j - 1))
                while sub(fmt, j, j) == " " do j = j + 1 end
                local width
                if sub(fmt, j, j) == "," then
                    j = j + 1
                    while sub(fmt, j, j) == " " do j = j + 1 end
                    local ws = j
                    if sub(fmt, j, j) == "-" then j = j + 1 end
                    while j <= n and sub(fmt, j, j):match("%d") do j = j + 1 end
                    width = tonumber(sub(fmt, ws, j - 1))
                    if width == nil then format_error("Failure to parse near offset " .. (j - 1) .. ". Expected an ASCII digit.") end
                    while sub(fmt, j, j) == " " do j = j + 1 end
                end
                local f
                if sub(fmt, j, j) == ":" then
                    local fs = j + 1
                    local close = find(fmt, "}", fs, true)
                    if not close then format_error("Failure to parse near offset " .. n .. ". Format item ends prematurely.") end
                    f = sub(fmt, fs, close - 1)
                    j = close
                end
                if j > n then format_error("Failure to parse near offset " .. (j - 1) .. ". Format item ends prematurely.") end
                if sub(fmt, j, j) ~= "}" then format_error("Failure to parse near offset " .. (j - 1) .. ". Expected '}'.") end
                if index >= nargs then
                    fail(CS.FormatException, "Index (zero based) must be greater than or equal to zero and less than the size of the argument list.")
                end
                out[#out + 1] = align(fmt_any(args[index], f), width)
                i = j + 1
            end
        elseif ch == "}" then
            if sub(fmt, i + 1, i + 1) == "}" then
                out[#out + 1] = "}"
                i = i + 2
            else
                format_error("Failure to parse near offset " .. (i - 1) .. ". Unexpected closing brace without a corresponding opening brace.")
            end
        else
            local j = find(fmt, "[{}]", i)
            if not j then
                out[#out + 1] = sub(fmt, i)
                break
            end
            out[#out + 1] = sub(fmt, i, j - 1)
            i = j
        end
    end
    return concat(out)
end

return CS
