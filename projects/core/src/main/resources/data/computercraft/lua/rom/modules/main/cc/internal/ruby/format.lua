-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Kernel#format (sprintf) for the Ruby runtime, with Ruby's flags, widths,
precisions, conversions and named references.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, select, tonumber = type, select, tonumber
    local floor, huge, abs = math.floor, math.huge, math.abs
    local sfmt, ssub, sbyte, srep, sfind, smatch, sgsub, supper = string.format, string.sub, string.byte, string.rep, string.find, string.match, string.gsub, string.upper
    local tconcat = table.concat

    local argn = R.argn

    local function fixed(v, prec)
        local s = sfmt("%." .. prec .. "f", v)
        local full = sfmt("%." .. (prec + 25) .. "f", abs(v))
        local tail = ssub(full, -25)
        if ssub(tail, 1, 1) == "5" and not sfind(tail, "[1-9]", 2) then
            local truncated = ssub(full, 1, #full - 25)
            if ssub(truncated, -1) == "." then truncated = ssub(truncated, 1, -2) end
            local last = sbyte(truncated, -1) - 48
            if last % 2 == 0 then
                if v < 0 then truncated = "-" .. truncated end
                return truncated
            end
        end
        return s
    end
    R.fixed = fixed

    local function to_integer(x)
        if type(x) == "number" or R.is_big(x) then return x end
        if R.is_float(x) then
            local v = x[1]
            if v ~= v or v == huge or v == -huge then R.raise(R.FloatDomainError, R.float_to_s(v)) end
            return v >= 0 and floor(v) or -floor(-v)
        end
        if R.is_string(x) then return R.K.Integer(nil, nil, 1, x) end
        if x == nil then R.raise(R.TypeError, "can't convert nil into Integer") end
        return R.to_int(x)
    end

    local function to_float(x)
        if type(x) == "number" then return x end
        if R.is_float(x) then return x[1] end
        if R.is_string(x) then return R.K.Float(nil, nil, 1, x)[1] end
        if x == nil then R.raise(R.TypeError, "can't convert nil into Float") end
        return R.to_lua_number(x)
    end

    local function negative_digits(v, base)
        local digits_of = "0123456789abcdef"
        local width = 1
        while base ^ width < -v * base do width = width + 1 end
        local x = base ^ width + v
        local out = {}
        for i = width, 1, -1 do
            local d = x % base
            out[i] = ssub(digits_of, d + 1, d + 1)
            x = (x - d) / base
        end
        local s = tconcat(out)
        local top = ssub(digits_of, base, base)
        s = sgsub(s, "^" .. top .. "+", top)
        if ssub(s, 1, 1) ~= top then s = top .. s end
        return s
    end

    local function pad(body, width, left, zero, sign)
        sign = sign or ""
        local len = #body + #sign
        if width and len < width then
            if left then return sign .. body .. srep(" ", width - len) end
            if zero then return sign .. srep("0", width - len) .. body end
            return srep(" ", width - len) .. sign .. body
        end
        return sign .. body
    end

    function R.format(fmt, n, ...)
        local args = { ... }
        local argi = 0
        local hash = nil
        if n >= 1 and R.is_hash(args[n]) then hash = args[n] end
        local function next_arg()
            argi = argi + 1
            if argi > n then R.raise(R.ArgumentError, "too few arguments") end
            return args[argi]
        end
        local out = {}
        local i, len = 1, #fmt
        while i <= len do
            repeat
            local pct = sfind(fmt, "%", i, true)
            if not pct then
                out[#out + 1] = ssub(fmt, i)
                i = len + 1
                break
            end
            out[#out + 1] = ssub(fmt, i, pct - 1)
            i = pct + 1
            if i > len then R.raise(R.ArgumentError, "incomplete format specifier; use %% (double %) instead") end
            local left, plus, space, zero, alt = false, false, false, false, false
            local width, prec = nil, nil
            local value_set, value = false, nil
            while true do
                local c = ssub(fmt, i, i)
                if c == "-" then
                    left = true
                elseif c == "+" then
                    plus = true
                elseif c == " " then
                    space = true
                elseif c == "0" then
                    zero = true
                elseif c == "#" then
                    alt = true
                elseif c == "<" or c == "{" then
                    local close = sfind(fmt, c == "<" and ">" or "}", i, true)
                    if not close then R.raise(R.ArgumentError, "malformed name - unmatched parenthesis") end
                    local name = ssub(fmt, i + 1, close - 1)
                    if not hash then R.raise(R.ArgumentError, "one hash required") end
                    local v = R.hash_get_none(hash, name)
                    if v == R.NONE then
                        local e = R.exc_new(R.KeyError, R.str("key<" .. name .. "> not found"))
                        e["@key"] = name
                        R.raise_exc(e, 2)
                    end
                    i = close
                    if c == "{" then
                        out[#out + 1] = pad(R.tos(v), width, left, false)
                        value_set = "done"
                        break
                    end
                    value_set, value = true, v
                else
                    break
                end
                i = i + 1
            end
            if value_set == "done" then
                i = i + 1
                break
            end
            do
                local digits = smatch(fmt, "^%d+", i)
                if digits then
                    width = tonumber(digits)
                    i = i + #digits
                elseif ssub(fmt, i, i) == "*" then
                    local w = to_integer(next_arg())
                    if w < 0 then
                        left = true
                        w = -w
                    end
                    width = w
                    i = i + 1
                end
                if ssub(fmt, i, i) == "." then
                    i = i + 1
                    local pd = smatch(fmt, "^%d+", i)
                    if pd then
                        prec = tonumber(pd)
                        i = i + #pd
                    elseif ssub(fmt, i, i) == "*" then
                        prec = to_integer(next_arg())
                        i = i + 1
                    else
                        prec = 0
                    end
                end
                if ssub(fmt, i, i) == "<" then
                    local close = sfind(fmt, ">", i, true)
                    local name = ssub(fmt, i + 1, close - 1)
                    value_set, value = true, R.hash_get(hash, name)
                    i = close + 1
                end
                local conv = ssub(fmt, i, i)
                i = i + 1
                if conv == "%" then
                    out[#out + 1] = "%"
                    break
                end
                if conv == "" then R.raise(R.ArgumentError, "malformed format string - %") end
                if not value_set then value = next_arg() end
                local sign = nil
                if conv == "d" or conv == "i" or conv == "u" then
                    local v = to_integer(value)
                    local negative
                    local body
                    if R.is_big(v) then
                        negative = v.neg == true
                        body = R.int_to_s(negative and -v or v)
                    else
                        negative = v < 0
                        body = R.int_to_s(abs(v))
                    end
                    if prec then body = srep("0", prec - #body) .. body end
                    if negative then sign = "-" elseif plus then sign = "+" elseif space then sign = " " end
                    out[#out + 1] = pad(body, width, left, zero and not prec, sign)
                elseif conv == "f" or conv == "e" or conv == "E" or conv == "g" or conv == "G" or conv == "a" or conv == "A" then
                    local v = to_float(value)
                    local body
                    if v ~= v then
                        body = "NaN"
                        zero = false
                    elseif v == huge or v == -huge then
                        body = "Inf"
                        zero = false
                    elseif conv == "f" then
                        body = fixed(abs(v), prec or 6)
                    elseif conv == "a" or conv == "A" then
                        body = sfmt("%" .. (prec and ("." .. prec) or "") .. conv, abs(v))
                    else
                        body = sfmt("%" .. (alt and "#" or "") .. "." .. (prec or 6) .. conv, abs(v))
                    end
                    if v < 0 or (v == 0 and 1 / v < 0) then sign = "-" elseif plus then sign = "+" elseif space then sign = " " end
                    out[#out + 1] = pad(body, width, left, zero, sign)
                elseif conv == "x" or conv == "X" or conv == "o" or conv == "b" or conv == "B" then
                    local v = to_integer(value)
                    local base = (conv == "x" or conv == "X") and 16 or conv == "o" and 8 or 2
                    local body
                    local prefix = ""
                    if v < 0 and not plus and not space then
                        body = negative_digits(v, base)
                        body = ".." .. body
                    else
                        body = R.int_to_base(abs(v), base)
                        if v < 0 then sign = "-" elseif plus then sign = "+" elseif space then sign = " " end
                    end
                    if prec and #body < prec then body = srep("0", prec - #body) .. body end
                    if alt and v ~= 0 then
                        if base == 16 then prefix = "0" .. conv elseif base == 8 then prefix = "0" elseif base == 2 then prefix = "0" .. conv end
                    end
                    if conv == "X" then body = supper(body) end
                    out[#out + 1] = pad(prefix .. body, width, left, zero and not prec, sign)
                elseif conv == "s" then
                    local s = R.tos(value)
                    if prec then s = ssub(s, 1, prec) end
                    out[#out + 1] = pad(s, width, left, false)
                elseif conv == "p" then
                    local s = R.inspect(value)
                    if prec then s = ssub(s, 1, prec) end
                    out[#out + 1] = pad(s, width, left, false)
                elseif conv == "c" then
                    local s
                    if type(value) == "number" then
                        s = value < 256 and string.char(value) or utf8.char(value)
                    else
                        s = ssub(R.tos(value), 1, 1)
                    end
                    out[#out + 1] = pad(s, width, left, false)
                else
                    R.raise(R.ArgumentError, "malformed format string - %" .. conv)
                end
            end
            until true
        end
        return tconcat(out)
    end

    local function kernel_format(_, _, n, fmt, ...)
        if n < 1 then n = argn(n, 1, nil) end
        local count = n < 0 and -n or n
        return R.str(R.format(R.s_of(fmt), count - 1, ...))
    end
    R.K.format = kernel_format
    R.K.sprintf = kernel_format
    R.K.printf = function(self, b, n, ...)
        if n == 0 then return nil end
        local s = kernel_format(self, b, n, ...)
        R.out_write(R.sv(s))
        return nil
    end
    R.select_fn = select
end
