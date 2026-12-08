-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- java.util.Formatter (String.format, printf) and java.text.DecimalFormat
for the Java runtime.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local J = require "cc.internal.java.rt"
local int64 = J.int64
local numfmt = J.numfmt

local type, getmetatable, tostring, tonumber = type, getmetatable, tostring, tonumber
local sub, rep, upper, format, byte = string.sub, string.rep, string.upper, string.format, string.byte
local concat, floor, huge = table.concat, math.floor, math.huge

local function throw(c, msg) error(J.newEx(c, msg), 0) end

local function fmt_exception(name, msg)
    local c = J[name]
    if not c then
        c = J.class("java.util." .. name)
        J.setup(c, J.IllegalArgumentException, {}, { kind = "class", name = name })
        J[name] = c
    end
    throw(c, msg)
end

local function round_digits(digits, point, keep)
    if keep < 0 then return "", point end
    if #digits <= keep then return digits, point end
    local d = byte(digits, keep + 1) - 48
    local kept = sub(digits, 1, keep)
    if d >= 5 then
        local t = {}
        for i = 1, #kept do t[i] = byte(kept, i) - 48 end
        local i = #t
        while i >= 1 do
            if t[i] == 9 then
                t[i] = 0
                i = i - 1
            else
                t[i] = t[i] + 1
                break
            end
        end
        if i == 0 then
            table.insert(t, 1, 1)
            point = point + 1
        end
        for k = 1, #t do t[k] = tostring(t[k]) end
        kept = concat(t)
    end
    return kept, point
end

local function digits_of(v)
    if v == 0 then return "0", 1 end
    local digits, exp = numfmt.shortest(v, false, 1)
    return digits, exp + 1
end
J.digitsOf = digits_of
J.roundDigits = round_digits

local function fixed(v, prec)
    local digits, point = digits_of(v)
    digits, point = round_digits(digits, point, point + prec)
    local int, frac
    if point <= 0 then
        int = "0"
        frac = rep("0", -point) .. digits
    elseif #digits <= point then
        int = digits .. rep("0", point - #digits)
        frac = ""
    else
        int = sub(digits, 1, point)
        frac = sub(digits, point + 1)
    end
    if int == "" then int = "0" end
    if #frac < prec then frac = frac .. rep("0", prec - #frac) end
    frac = sub(frac, 1, prec)
    return int, frac
end
J.fixedDigits = fixed

local function scientific(v, prec)
    if v == 0 then return "0" .. (prec > 0 and "." .. rep("0", prec) or ""), 0 end
    local digits, point = digits_of(v)
    digits, point = round_digits(digits, point, prec + 1)
    if #digits < prec + 1 then digits = digits .. rep("0", prec + 1 - #digits) end
    local mant = sub(digits, 1, 1)
    if prec > 0 then mant = mant .. "." .. sub(digits, 2, prec + 1) end
    return mant, point - 1
end

local function group(int, sep)
    local out = int:reverse():gsub("(%d%d%d)", "%1" .. sep):reverse()
    if sub(out, 1, 1) == sep then out = sub(out, 2) end
    return out
end
J.groupDigits = group

local function arg_kind(a)
    local t = type(a)
    if t == "number" then return "int", a end
    if t == "string" then return "string", a end
    if t == "boolean" then return "boolean", a end
    if a == nil then return "null", nil end
    if t == "table" then
        local mt = getmetatable(a)
        if mt == J.DoubleBox or mt == J.FloatBox then return "float", a.v end
        if mt == J.LongBox then return "long", a.v end
        if mt == J.ShortBox or mt == J.ByteBox then return "int", a.v end
        if mt == J.CharBox then return "char", a.v end
        if rawget(J, "BigInteger") and mt == J.BigInteger then return "bigint", a end
        if rawget(J, "BigDecimal") and mt == J.BigDecimal then return "bigdec", a end
    end
    return "object", a
end

local function class_name(a) return J.className(a) end

local function pad(s, width, left, zero)
    if not width or #s >= width then return s end
    if left then return s .. rep(" ", width - #s) end
    if zero then
        local sign = sub(s, 1, 1)
        if sign == "-" or sign == "+" or sign == " " or sign == "(" then
            return sign .. rep("0", width - #s) .. sub(s, 2)
        end
        return rep("0", width - #s) .. s
    end
    return rep(" ", width - #s) .. s
end

local function sign_wrap(neg, body, flags)
    if neg then
        if flags:find("(", 1, true) then return "(" .. body .. ")" end
        return "-" .. body
    end
    if flags:find("+", 1, true) then return "+" .. body end
    if flags:find(" ", 1, true) then return " " .. body end
    return body
end

local function format_int(kind, v, flags, conv)
    if conv == "d" then
        local neg, s
        if kind == "long" then
            neg = int64.cmp(v, 0) < 0
            s = int64.tostring(neg and int64.neg(v) or v)
            if s:sub(1, 1) == "-" then s = s:sub(2) end
        elseif kind == "bigint" then
            neg = v:signum() < 0
            s = v:abs():toString()
        else
            neg = v < 0
            s = format("%d", neg and -v or v)
        end
        if flags:find(",", 1, true) then s = group(s, ",") end
        return sign_wrap(neg, s, flags)
    end
    local s
    if kind == "long" then
        s = int64.toradix2(v, conv == "o" and 3 or 4)
    elseif kind == "bigint" then
        s = v:toStringRadix(conv == "o" and 8 or 16)
    else
        local u = v % 4294967296
        s = conv == "o" and format("%o", u) or format("%x", u)
    end
    if flags:find("#", 1, true) then s = (conv == "o" and "0" or "0x") .. s end
    return s
end

local function format_float(v, flags, conv, prec)
    if v ~= v then return "NaN" end
    local neg = v < 0 or v == 0 and 1 / v < 0
    if neg then v = -v end
    if v == huge then return neg and (flags:find("(", 1, true) and "(Infinity)" or "-Infinity") or (flags:find("+", 1, true) and "+Infinity" or "Infinity") end
    local body
    if conv == "f" then
        local int, frac = fixed(v, prec or 6)
        if flags:find(",", 1, true) then int = group(int, ",") end
        body = int
        if (prec or 6) > 0 then body = body .. "." .. frac elseif flags:find("#", 1, true) then body = body .. "." end
    elseif conv == "e" then
        local mant, exp = scientific(v, prec or 6)
        body = mant .. "e" .. (exp < 0 and "-" or "+") .. format("%02d", exp < 0 and -exp or exp)
    elseif conv == "g" then
        local p = prec or 6
        if p == 0 then p = 1 end
        local digits, point = digits_of(v)
        local _, rp = round_digits(digits, point, p)
        if v ~= 0 and (rp - 1 < -4 or rp - 1 >= p) then
            local mant, exp = scientific(v, p - 1)
            body = mant .. "e" .. (exp < 0 and "-" or "+") .. format("%02d", exp < 0 and -exp or exp)
        else
            local decimals = p - (v == 0 and 1 or rp)
            if decimals < 0 then decimals = 0 end
            local int, frac = fixed(v, decimals)
            if flags:find(",", 1, true) then int = group(int, ",") end
            body = int .. (decimals > 0 and "." .. frac or "")
        end
    elseif conv == "a" then
        body = format("%a", v)
    end
    return sign_wrap(neg, body, flags)
end

function J.format(fmt, args)
    if fmt == nil then error(J.npe(), 0) end
    local out = {}
    local pos = 1
    local n = #fmt
    local ordinary = 0
    local last
    local count = args and args.n or 0
    while pos <= n do
        local pct = fmt:find("%", pos, true)
        if not pct then
            out[#out + 1] = sub(fmt, pos)
            break
        end
        out[#out + 1] = sub(fmt, pos, pct - 1)
        local index, q = "", pct + 1
        local explicit = fmt:match("^(%d+)%$", q)
        if explicit then
            index = explicit .. "$"
            q = q + #explicit + 1
        elseif sub(fmt, q, q) == "<" then
            index = "<"
            q = q + 1
        end
        local s, e, flags, width, prec, conv = fmt:find("^([-#+ 0,(]*)(%d*)%.?(%d*)([a-zA-Z%%])", q)
        if s then s = pct end
        if not s then
            local bad = sub(fmt, pct + 1, pct + 1)
            if bad == "" then fmt_exception("UnknownFormatConversionException", "Conversion = '%'") end
            fmt_exception("UnknownFormatConversionException", "Conversion = '" .. bad .. "'")
        end
        local precision = nil
        local spec = sub(fmt, s, e)
        if spec:find("%.%d") then precision = tonumber(prec) end
        local w = width ~= "" and tonumber(width) or nil
        local left = flags:find("-", 1, true) ~= nil
        local zero = flags:find("0", 1, true) ~= nil
        pos = e + 1
        local lc = conv:lower()
        if conv == "n" then
            out[#out + 1] = "\n"
        elseif conv == "%" then
            out[#out + 1] = pad("%", w, left, false)
        else
            local arg
            if index == "<" then
                arg = last
            elseif index ~= "" and index:sub(-1) == "$" then
                local i = tonumber(index:sub(1, -2))
                if not i or i < 1 or i > count then fmt_exception("MissingFormatArgumentException", "Format specifier '" .. spec .. "'") end
                arg = args[i - 1]
            else
                if ordinary >= count then fmt_exception("MissingFormatArgumentException", "Format specifier '" .. spec .. "'") end
                arg = args[ordinary]
                ordinary = ordinary + 1
            end
            last = arg
            local kind, v = arg_kind(arg)
            local text
            if lc == "s" then
                text = J.tostr(arg)
                if precision then text = sub(text, 1, precision) end
            elseif lc == "b" then
                if kind == "null" then text = "false" elseif kind == "boolean" then text = tostring(v) else text = "true" end
                if precision then text = sub(text, 1, precision) end
            elseif lc == "h" then
                text = kind == "null" and "null" or format("%x", J.hashCode(arg) % 4294967296)
            elseif lc == "c" then
                if kind == "null" then
                    text = "null"
                elseif kind == "char" or kind == "int" then
                    text = J.chr(v)
                else
                    fmt_exception("IllegalFormatConversionException", conv .. " != " .. class_name(arg))
                end
            elseif lc == "d" or lc == "x" or lc == "o" then
                if kind == "null" then
                    text = "null"
                elseif kind == "int" or kind == "long" or kind == "bigint" then
                    if precision then fmt_exception("IllegalFormatPrecisionException", tostring(precision)) end
                    text = format_int(kind, v, flags, lc)
                else
                    fmt_exception("IllegalFormatConversionException", lc .. " != " .. class_name(arg))
                end
            elseif lc == "f" or lc == "e" or lc == "g" or lc == "a" then
                if kind == "null" then
                    text = "null"
                elseif kind == "float" then
                    text = format_float(v, flags, lc, precision)
                elseif kind == "bigdec" then
                    text = format_float(v:doubleValue(), flags, lc, precision)
                    if lc == "f" then
                        local s2 = v:setScale(precision or 6, J.RoundingMode.HALF_UP):toPlainString()
                        local neg = s2:sub(1, 1) == "-"
                        if neg then s2 = s2:sub(2) end
                        if flags:find(",", 1, true) then
                            local int, frac = s2:match("^(%d+)(.*)$")
                            s2 = group(int, ",") .. frac
                        end
                        text = sign_wrap(neg, s2, flags)
                    end
                else
                    fmt_exception("IllegalFormatConversionException", lc .. " != " .. class_name(arg))
                end
            elseif lc == "t" then
                text = "?"
            else
                fmt_exception("UnknownFormatConversionException", "Conversion = '" .. conv .. "'")
            end
            text = pad(text, w, left, zero and (lc == "d" or lc == "f" or lc == "e" or lc == "g" or lc == "x" or lc == "o"))
            if conv ~= lc then text = upper(text) end
            out[#out + 1] = text
        end
    end
    return concat(out)
end

local DecimalFormat = J.class("java.text.DecimalFormat")
J.DecimalFormat = DecimalFormat
J.NumberFormat = DecimalFormat

local function parse_pattern(p)
    local pos = p:find(";", 1, true)
    if pos then p = sub(p, 1, pos - 1) end
    local prefix, body, suffix = p:match("^([^#0,.]*)([#0,.]+[E0-9]*)(.*)$")
    if not body then return { prefix = p, suffix = "", minInt = 1, minFrac = 0, maxFrac = 0, grouping = false } end
    local percent = (prefix .. suffix):find("%", 1, true) ~= nil
    local int, frac = body:match("^([#0,]*)%.?([#0]*)")
    local dot = body:find(".", 1, true)
    local minInt = select(2, int:gsub("0", ""))
    local groupSize = 0
    local lastComma = int:match(".*(),")
    if lastComma then groupSize = #int - lastComma end
    local minFrac = select(2, frac:gsub("0", ""))
    return {
        prefix = prefix:gsub("\194\164", "$"):gsub("\164", "$"),
        suffix = suffix,
        minInt = minInt,
        minFrac = minFrac,
        maxFrac = dot and #frac or 0,
        grouping = lastComma ~= nil,
        groupSize = groupSize > 0 and groupSize or 3,
        percent = percent,
    }
end

function DecimalFormat.init(self, pattern)
    self.p = parse_pattern(pattern)
    return self
end
function DecimalFormat.new(pattern) return DecimalFormat.init(setmetatable({}, DecimalFormat), pattern) end

local function round_half_even(v, decimals)
    local digits, point = digits_of(v)
    local keep = point + decimals
    if keep < 0 then return "0", 1 end
    if #digits <= keep then return digits, point end
    local d = byte(digits, keep + 1) - 48
    local rest = sub(digits, keep + 2)
    local up
    if d > 5 or d == 5 and rest:find("[1-9]") then
        up = true
    elseif d == 5 then
        local scaled = v * 10 ^ decimals
        local fl = floor(scaled)
        if scaled - fl > 0.5 then
            up = true
        elseif scaled - fl < 0.5 then
            up = false
        else
            local last = keep > 0 and byte(digits, keep) - 48 or 0
            up = last % 2 == 1
        end
    else
        up = false
    end
    if not up then return sub(digits, 1, keep), point end
    return round_digits(sub(digits, 1, keep) .. "9", point, keep)
end

function DecimalFormat.formatNum(self, v)
    if type(v) == "table" then v = int64.todouble(v) end
    local p = self.p
    if v ~= v then return "NaN" end
    local neg = v < 0 or v == 0 and 1 / v < 0
    if neg then v = -v end
    if p.percent then v = v * 100 end
    if v == huge then return (neg and "-" or "") .. p.prefix .. "\226\136\158" .. p.suffix end
    local digits, point = round_half_even(v, p.maxFrac)
    local int, frac
    if digits == "" or digits == "0" and point <= 1 then
        int, frac = "", ""
    elseif point <= 0 then
        int, frac = "", rep("0", -point) .. digits
    elseif #digits <= point then
        int, frac = digits .. rep("0", point - #digits), ""
    else
        int, frac = sub(digits, 1, point), sub(digits, point + 1)
    end
    frac = sub(frac, 1, p.maxFrac):gsub("0+$", "")
    if #frac < p.minFrac then frac = frac .. rep("0", p.minFrac - #frac) end
    int = int:gsub("^0+", "")
    if #int < p.minInt then int = rep("0", p.minInt - #int) .. int end
    if p.grouping and #int > p.groupSize then
        local out = int:reverse():gsub("(" .. rep("%d", p.groupSize) .. ")", "%1,"):reverse()
        if sub(out, 1, 1) == "," then out = sub(out, 2) end
        int = out
    end
    local body = int
    if frac ~= "" then body = body .. "." .. frac end
    if body == "" then body = "0" end
    if neg and body:find("[1-9]") then return "-" .. p.prefix .. body .. p.suffix end
    return p.prefix .. body .. p.suffix
end
function DecimalFormat.formatObj(self, o)
    if type(o) == "number" then return self:formatNum(o) end
    return self:formatNum(J.doubleValue(o))
end
function DecimalFormat.setMaximumFractionDigits(self, n)
    self.p.maxFrac = n
    if self.p.minFrac > n then self.p.minFrac = n end
end
function DecimalFormat.setMinimumFractionDigits(self, n)
    self.p.minFrac = n
    if self.p.maxFrac < n then self.p.maxFrac = n end
end
function DecimalFormat.setGroupingUsed(self, b) self.p.grouping = b end
J.setup(DecimalFormat, J.Object, {}, { kind = "class", name = "DecimalFormat" })

return J
