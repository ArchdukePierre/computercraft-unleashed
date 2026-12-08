-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Formatting for Rust programs: `format!`, `println!`, `{:?}` and friends, done the way Rust does them
(shortest round-trip floats, exact rounding, padding by characters).

@local
]]

return function(rt, priv)
    local floor, huge, abs, fmod = math.floor, math.huge, math.abs, math.fmod
    local sbyte, concat = string.byte, table.concat
    local tostring, tonumber = tostring, tonumber
    local panic, frexp, f32 = priv.panic, priv.frexp, priv.f32

    local OK = { tag = 0 }
    local NOSPEC = {}
    rt.nospec = NOSPEC

    local BASE = 10000000

    local function big_mul(limbs, m)
        local carry = 0
        for i = 1, #limbs do
            local x = limbs[i] * m + carry
            carry = floor(x / BASE)
            limbs[i] = x - carry * BASE
        end
        while carry > 0 do
            local c = floor(carry / BASE)
            limbs[#limbs + 1] = carry - c * BASE
            carry = c
        end
    end

    local function big_text(limbs)
        local parts = { tostring(limbs[#limbs]) }
        for i = #limbs - 1, 1, -1 do parts[#parts + 1] = ("%07d"):format(limbs[i]) end
        return concat(parts)
    end

    local function exact_digits(v)
        local m, e = frexp(v)
        local M = m * 2 ^ 53
        local E = e - 53
        local limbs = {}
        while M > 0 do
            local l = fmod(M, BASE)
            limbs[#limbs + 1] = l
            M = (M - l) / BASE
        end
        local frac = 0
        if E >= 0 then
            while E >= 20 do big_mul(limbs, 1048576) E = E - 20 end
            if E > 0 then big_mul(limbs, 2 ^ E) end
        else
            frac = -E
            local k = frac
            while k >= 10 do big_mul(limbs, 9765625) k = k - 10 end
            if k > 0 then big_mul(limbs, 5 ^ k) end
        end
        local text = big_text(limbs)
        local point = #text - frac
        local first = text:find("[1-9]")
        if not first then return "0", 1 end
        point = point - (first - 1)
        text = text:sub(first):gsub("0+$", "")
        return text, point
    end
    priv.exact_digits = exact_digits

    function priv.exact_integer(v)
        local neg = v < 0
        local digits, point = exact_digits(abs(v))
        local text = digits .. ("0"):rep(point - #digits)
        return neg and "-" .. text or text
    end

    local function round_digits(digits, point, n)
        if n >= #digits then return digits, point end
        if n < 0 then return "", point end
        local kept = digits:sub(1, n)
        local next_digit = sbyte(digits, n + 1) - 48
        local rest_zero = not digits:find("[1-9]", n + 2)
        local up = next_digit > 5 or (next_digit == 5 and not rest_zero)
        if next_digit == 5 and rest_zero then
            local last = n > 0 and sbyte(kept, n) - 48 or 0
            up = last % 2 == 1
        end
        if not up then
            kept = kept:gsub("0+$", "")
            if kept == "" then return "", point end
            return kept, point
        end
        local bytes = { sbyte(kept, 1, -1) }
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
        local out = string.char(table.unpack(bytes))
        if i < 1 then
            out = "1" .. out
            point = point + 1
        end
        out = out:gsub("0+$", "")
        if out == "" then out = "1" end
        return out, point
    end

    local function shortest(v, single)
        local digits, point = exact_digits(v)
        local limit = single and 9 or 17
        for n = 1, limit do
            local d, p = round_digits(digits, point, n)
            if d ~= "" then
                local back = tonumber("0." .. d .. "e" .. p)
                if single then back = back and f32(back) end
                if back == v then return d, p end
            end
        end
        return round_digits(digits, point, limit)
    end
    priv.shortest = shortest

    local function plain(digits, point, min_frac)
        local int, frac
        if point <= 0 then
            int = "0"
            frac = ("0"):rep(-point) .. digits
        elseif point >= #digits then
            int = digits .. ("0"):rep(point - #digits)
            frac = ""
        else
            int = digits:sub(1, point)
            frac = digits:sub(point + 1)
        end
        if #frac < min_frac then frac = frac .. ("0"):rep(min_frac - #frac) end
        if frac == "" then return int end
        return int .. "." .. frac
    end

    local function fixed(v, prec)
        if v == 0 then return plain("0", 1, prec) end
        local digits, point = exact_digits(v)
        local d, p = round_digits(digits, point, point + prec)
        if d == "" then return plain("0", 1, prec) end
        return plain(d, p, prec)
    end

    local function exponent_text(digits, point, upper)
        local text = digits:sub(1, 1)
        if #digits > 1 then text = text .. "." .. digits:sub(2) end
        return text .. (upper and "E" or "e") .. tostring(point - 1)
    end

    local function ulen(s)
        local n = 0
        for i = 1, #s do
            local c = sbyte(s, i)
            if c < 128 or c >= 192 then n = n + 1 end
        end
        return n
    end
    priv.ulen = ulen

    local function pad(s, spec, default_align)
        local width = spec.width
        if not width then return s end
        local len = ulen(s)
        if len >= width then return s end
        local fill = spec.fill or " "
        local align = spec.align or default_align
        local diff = width - len
        if align == "<" then return s .. fill:rep(diff) end
        if align == "^" then
            local left = floor(diff / 2)
            return fill:rep(left) .. s .. fill:rep(diff - left)
        end
        return fill:rep(diff) .. s
    end

    local function pad_number(sign, prefix, digits, spec)
        if spec.zero and spec.width then
            local len = #sign + #prefix + ulen(digits)
            if len < spec.width then digits = ("0"):rep(spec.width - len) .. digits end
            return sign .. prefix .. digits
        end
        return pad(sign .. prefix .. digits, spec, ">")
    end

    local HEX_LOWER, HEX_UPPER = "0123456789abcdef", "0123456789ABCDEF"

    local function radix_digits(u, radix, upper)
        if u == 0 then return "0" end
        local chars = upper and HEX_UPPER or HEX_LOWER
        local out = {}
        if priv.is_big(u) then
            while priv.is_big(u) do
                local q, d = priv.big_divmod(u, radix)
                out[#out + 1] = chars:sub(d + 1, d + 1)
                u = q
            end
        end
        while u > 0 do
            local d = fmod(u, radix)
            out[#out + 1] = chars:sub(d + 1, d + 1)
            u = (u - d) / radix
        end
        return string.reverse(concat(out))
    end

    function rt.fmt_radix(v, spec, kind, ty)
        ty = ty or spec.ty or "x"
        local k = priv.kind_of(kind)
        local u = v
        if u < 0 then u = priv.big_add(u, priv.canon(2 ^ k[3])) end
        local radix, prefix = 16, "0x"
        if ty == "o" then radix, prefix = 8, "0o" elseif ty == "b" then radix, prefix = 2, "0b" end
        local digits = radix_digits(u, radix, ty == "X")
        return pad_number("", spec.alt and prefix or "", digits, spec)
    end

    function rt.fmt_int(v, spec)
        if spec.ty == "x" or spec.ty == "X" then return rt.fmt_radix(v, spec, "i64", spec.ty) end
        local sign = v < 0 and "-" or (spec.plus and "+" or "")
        if priv.is_big(v) then
            local digits = priv.istr(v)
            if digits:sub(1, 1) == "-" then digits = digits:sub(2) end
            return pad_number(sign, "", digits, spec)
        end
        return pad_number(sign, "", priv.istr(abs(v)), spec)
    end

    function rt.fmt_float(v, spec, debug, single)
        if v ~= v then return pad("NaN", spec, ">") end
        local negative = v < 0 or (v == 0 and 1 / v < 0)
        local sign = negative and "-" or (spec.plus and "+" or "")
        local a = abs(v)
        if a == huge then return pad_number(sign, "", "inf", { width = spec.width, fill = spec.fill, align = spec.align }) end
        local text
        if spec.prec then
            text = fixed(a, spec.prec)
        elseif a == 0 then
            text = debug and "0.0" or "0"
        else
            local digits, point = shortest(a, single)
            if debug and (a < 1e-4 or a >= 1e16) then
                text = exponent_text(digits, point, false)
            else
                text = plain(digits, point, debug and 1 or 0)
            end
        end
        return pad_number(sign, "", text, spec)
    end

    function rt.fmt_exp(v, spec, ty)
        ty = ty or spec.ty or "e"
        if v ~= v then return pad("NaN", spec, ">") end
        local negative = v < 0 or (v == 0 and 1 / v < 0)
        local sign = negative and "-" or (spec.plus and "+" or "")
        local a = abs(v)
        if a == huge then return pad(sign .. "inf", spec, ">") end
        local digits, point
        if a == 0 then
            digits, point = "0", 1
        elseif spec.prec then
            digits, point = exact_digits(a)
            digits, point = round_digits(digits, point, spec.prec + 1)
            if digits == "" then digits, point = "1", point + 1 end
            digits = digits .. ("0"):rep(spec.prec + 1 - #digits)
        else
            digits, point = shortest(a, false)
        end
        return pad_number(sign, "", exponent_text(digits, point, ty == "E"), spec)
    end

    function rt.fmt_str(s, spec)
        local prec = spec.prec
        if prec and ulen(s) > prec then
            local n, i = 0, 1
            while i <= #s and n < prec do
                local c = sbyte(s, i)
                i = i + (c < 128 and 1 or c >= 240 and 4 or c >= 224 and 3 or 2)
                n = n + 1
            end
            s = s:sub(1, i - 1)
        end
        return pad(s, spec, "<")
    end

    local ESCAPES = { [0] = "\\0", [9] = "\\t", [10] = "\\n", [13] = "\\r", [34] = "\\\"", [39] = "\\'", [92] = "\\\\" }

    local function escape(s, quote)
        return (s:gsub("[%c\"'\\\128-\255][\128-\191]*", function(ch)
            local c = sbyte(ch, 1)
            if c == 34 or c == 39 then
                if c == quote then return ESCAPES[c] end
                return ch
            end
            if ESCAPES[c] then return ESCAPES[c] end
            if c < 32 or c == 127 then return ("\\u{%x}"):format(c) end
            if c == 194 and #ch == 2 and sbyte(ch, 2) < 160 then return ("\\u{%x}"):format(sbyte(ch, 2)) end
            return ch
        end))
    end

    function rt.debug_str(s) return "\"" .. escape(s, 34) .. "\"" end
    function rt.debug_char(c) return "'" .. escape(c, 39) .. "'" end
    priv.escape = escape

    local function fwrite(f, s)
        local n = f.n + 1
        f.n = n
        f.buf[n] = s
        return OK
    end
    rt.fwrite = fwrite

    local function fmt_with(fn, v, spec)
        local f = { buf = {}, n = 0, spec = spec or NOSPEC }
        fn(v, f)
        return concat(f.buf, "", 1, f.n)
    end
    rt.fmt_with = fmt_with
    priv.fmt_with = fmt_with

    function rt.f_int(v, f) return fwrite(f, rt.fmt_int(v, f.spec)) end
    function rt.f_float(v, f) return fwrite(f, rt.fmt_float(v, f.spec, false, false)) end
    function rt.f_float32(v, f) return fwrite(f, rt.fmt_float(v, f.spec, false, true)) end
    function rt.f_float_debug(v, f) return fwrite(f, rt.fmt_float(v, f.spec, true, false)) end
    function rt.f_float_debug32(v, f) return fwrite(f, rt.fmt_float(v, f.spec, true, true)) end
    function rt.f_str(v, f) return fwrite(f, rt.fmt_str(v, f.spec)) end
    function rt.f_str_debug(v, f) return fwrite(f, rt.fmt_str(rt.debug_str(v), f.spec)) end
    function rt.f_char_debug(v, f) return fwrite(f, rt.fmt_str(rt.debug_char(v), f.spec)) end
    function rt.f_bool(v, f) return fwrite(f, rt.fmt_str(tostring(v), f.spec)) end
    function rt.f_unknown(_, f) return fwrite(f, "?") end

    function rt.f_dyn_debug(v, f)
        local fn = v.vt.__debug
        if not fn then panic("this value cannot be printed with {:?}") end
        return fn(v.d, f)
    end

    function rt.f_dyn_display(v, f)
        local fn = v.vt.__display
        if not fn then panic("this value cannot be printed with {}") end
        return fn(v.d, f)
    end

    local function indent(s) return "    " .. s:gsub("\n", "\n    ") end

    function rt.debug_tuple(f, name, values, fmts)
        fwrite(f, name)
        local n = #fmts
        if n == 0 then return OK end
        if f.spec.alt then
            fwrite(f, "(\n")
            for i = 1, n do fwrite(f, indent(fmt_with(fmts[i], values[i], f.spec)) .. ",\n") end
        else
            fwrite(f, "(")
            for i = 1, n do
                if i > 1 then fwrite(f, ", ") end
                fmts[i](values[i], f)
            end
        end
        return fwrite(f, ")")
    end

    function rt.debug_struct(f, name, names, values, fmts)
        fwrite(f, name)
        local n = #names
        if n == 0 then return OK end
        if f.spec.alt then
            fwrite(f, " {\n")
            for i = 1, n do fwrite(f, indent(names[i] .. ": " .. fmt_with(fmts[i], values[i], f.spec)) .. ",\n") end
            return fwrite(f, "}")
        end
        fwrite(f, " { ")
        for i = 1, n do
            if i > 1 then fwrite(f, ", ") end
            fwrite(f, names[i] .. ": ")
            fmts[i](values[i], f)
        end
        return fwrite(f, " }")
    end

    function rt.string_write(place, text)
        place[1][place[2]] = place[1][place[2]] .. text
        return OK
    end
end
