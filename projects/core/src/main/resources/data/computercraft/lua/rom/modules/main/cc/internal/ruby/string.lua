-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- String and Symbol for the Ruby runtime, and the to_s/inspect helpers.

A String is a table holding a Lua string (field 1), plus pieces appended with
`<<` (field 2) which are joined when the string is next read. A Symbol is a
plain Lua string. One character is one byte.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, tostring, tonumber, select, next = type, getmetatable, setmetatable, tostring, tonumber, select, next
    local floor, huge = math.floor, math.huge
    local sfmt, ssub, sbyte, schar, sfind, srep, sgsub, slower, supper, sreverse, smatch =
        string.format, string.sub, string.byte, string.char, string.find, string.rep, string.gsub, string.lower, string.upper, string.reverse, string.match
    local tconcat = table.concat

    local defm, defs, argn, send, send1, truthy = R.defm, R.defsm, R.argn, R.send, R.send1, R.truthy
    local String, Symbol = R.String, R.Symbol
    local StringMT, FloatMT = R.StringMT, R.FloatMT
    local is_a = R.is_a
    local int_to_s, float_to_s = R.int_to_s, R.float_to_s

    local function str(s) return setmetatable({ s }, StringMT) end
    R.str = str

    local function sv(s)
        local pending = s[2]
        if pending then
            local chunks = s[3]
            local full
            if chunks then
                full = s[1] .. tconcat(chunks) .. tconcat(pending)
                s[3] = nil
            else
                full = s[1] .. tconcat(pending)
            end
            s[1] = full
            s[2] = nil
            return full
        end
        return s[1]
    end
    R.sv = sv

    local function is_string(x)
        if type(x) ~= "table" then return false end
        local mt = getmetatable(x)
        if mt == StringMT then return true end
        return mt ~= nil and mt.class ~= nil and is_a(x, String)
    end
    R.is_string = is_string

    function R.fstr(s) return R.freeze(str(s)) end

    local function set(s, value)
        s[1] = value
        s[2] = nil
        s[3] = nil
    end
    R.str_set = set

    R.allocator(String, function(cls)
        return setmetatable({ "" }, R.instance_mt(cls))
    end)

    local function to_str(x)
        if is_string(x) then return x end
        if type(x) == "table" and getmetatable(x) and getmetatable(x).class and R.responds(x, "to_str", true) then
            local r = R.send_private(x, "to_str", nil)
            if is_string(r) then return r end
        end
        R.raise(R.TypeError, "no implicit conversion of " .. R.num_desc(x) .. " into String")
    end
    R.to_str = to_str
    local function s_of(x)
        if type(x) == "table" and getmetatable(x) == StringMT then
            if x[2] then return sv(x) end
            return x[1]
        end
        return sv(to_str(x))
    end
    R.s_of = s_of

    function R.K.String(_, _, n, x)
        n = R.argn(n, 1, 1)
        if is_string(x) then return x end
        local mt = type(x) == "table" and getmetatable(x)
        if mt and mt.class and R.responds(x, "to_str", true) then return to_str(x) end
        local r = R.send_private(x, "to_s", nil)
        if not is_string(r) then R.raise(R.TypeError, "can't convert " .. R.num_desc(x) .. " into String") end
        return r
    end

    function R.tos(x)
        local t = type(x)
        if t == "table" then
            local mt = getmetatable(x)
            if mt == StringMT then return sv(x) end
            if mt == FloatMT then return float_to_s(x[1]) end
            if mt and mt.class then
                local r = send(x, "to_s")
                if is_string(r) then return sv(r) end
                return R.default_to_s(x)
            end
            return tostring(x)
        elseif t == "number" then
            return int_to_s(x)
        elseif t == "string" then
            return x
        elseif x == nil then
            return ""
        end
        return tostring(x)
    end
    local tos = R.tos

    local ESC = {
        [7] = "\\a", [8] = "\\b", [9] = "\\t", [10] = "\\n", [11] = "\\v", [12] = "\\f", [13] = "\\r", [27] = "\\e",
        [34] = "\\\"", [92] = "\\\\",
    }

    local function utf8_len(s, i, n)
        local c = sbyte(s, i)
        local len
        if c < 0xC2 then
            return nil
        elseif c < 0xE0 then
            len = 2
        elseif c < 0xF0 then
            len = 3
        elseif c < 0xF5 then
            len = 4
        else
            return nil
        end
        if i + len - 1 > n then return nil end
        for j = i + 1, i + len - 1 do
            local d = sbyte(s, j)
            if d < 0x80 or d > 0xBF then return nil end
        end
        return len
    end
    R.utf8_len = utf8_len

    local function str_inspect(s)
        if not sfind(s, "[%c\"\\#\128-\255]") then return "\"" .. s .. "\"" end
        local out = { "\"" }
        local i, n = 1, #s
        while i <= n do
            local c = sbyte(s, i)
            local e = ESC[c]
            if e then
                out[#out + 1] = e
                i = i + 1
            elseif c == 35 then
                local d = sbyte(s, i + 1)
                if d == 123 or d == 36 or d == 64 then out[#out + 1] = "\\#" else out[#out + 1] = "#" end
                i = i + 1
            elseif c < 32 then
                out[#out + 1] = sfmt("\\u%04X", c)
                i = i + 1
            elseif c == 127 then
                out[#out + 1] = "\\u007F"
                i = i + 1
            elseif c >= 128 then
                local len = utf8_len(s, i, n)
                if len then
                    out[#out + 1] = ssub(s, i, i + len - 1)
                    i = i + len
                else
                    out[#out + 1] = sfmt("\\x%02X", c)
                    i = i + 1
                end
            else
                local j = i
                while j <= n do
                    local d = sbyte(j == i and s or s, j)
                    if d < 32 or d >= 127 or d == 34 or d == 92 or d == 35 then break end
                    j = j + 1
                end
                out[#out + 1] = ssub(s, i, j - 1)
                i = j
            end
        end
        out[#out + 1] = "\""
        return tconcat(out)
    end
    R.str_inspect = str_inspect

    local OPERATOR_SYMBOLS = {
        ["+"] = true, ["-"] = true, ["*"] = true, ["/"] = true, ["%"] = true, ["**"] = true, ["=="] = true,
        ["==="] = true, ["!="] = true, ["=~"] = true, ["!~"] = true, ["<=>"] = true, ["<"] = true, ["<="] = true,
        [">"] = true, [">="] = true, ["<<"] = true, [">>"] = true, ["&"] = true, ["|"] = true, ["^"] = true,
        ["~"] = true, ["!"] = true, ["[]"] = true, ["[]="] = true, ["+@"] = true, ["-@"] = true, ["`"] = true,
    }

    local function simple_symbol(name)
        if OPERATOR_SYMBOLS[name] then return true end
        if smatch(name, "^[%a_\128-\255][%w_\128-\255]*[?!=]?$") then
            if ssub(name, -1) == "=" and smatch(name, "[?!]=$") then return false end
            return true
        end
        if smatch(name, "^@@?[%a_\128-\255][%w_\128-\255]*$") then return true end
        if smatch(name, "^%$[%a_][%w_]*$") or smatch(name, "^%$[~*$?!@/\\;,.=:<>\"&`'+0]$") or smatch(name, "^%$%d+$") then return true end
        return false
    end
    R.simple_symbol = simple_symbol

    local function sym_inspect(name)
        if simple_symbol(name) then return ":" .. name end
        return ":" .. str_inspect(name)
    end
    R.sym_inspect = sym_inspect

    function R.inspect(x)
        local t = type(x)
        if t == "table" then
            local mt = getmetatable(x)
            if mt == StringMT then return str_inspect(sv(x)) end
            if mt == FloatMT then return float_to_s(x[1]) end
            if mt and mt.class then
                local r = send(x, "inspect")
                if is_string(r) then return sv(r) end
                return tos(r)
            end
            return tostring(x)
        elseif t == "number" then
            return int_to_s(x)
        elseif t == "string" then
            return sym_inspect(x)
        elseif x == nil then
            return "nil"
        end
        return tostring(x)
    end

    local function ascii_upper(s)
        if not sfind(s, "[\128-\255]") then return supper(s) end
        return (sgsub(s, "[a-z]", function(c) return schar(sbyte(c) - 32) end))
    end
    local function ascii_lower(s)
        if not sfind(s, "[\128-\255]") then return slower(s) end
        return (sgsub(s, "[A-Z]", function(c) return schar(sbyte(c) + 32) end))
    end
    R.ascii_upper, R.ascii_lower = ascii_upper, ascii_lower

    local function capitalize(s)
        if s == "" then return s end
        return ascii_upper(ssub(s, 1, 1)) .. ascii_lower(ssub(s, 2))
    end
    local function swapcase(s)
        return (sgsub(s, "[%a]", function(c)
            local b = sbyte(c)
            if b >= 97 and b <= 122 then return schar(b - 32) end
            if b >= 65 and b <= 90 then return schar(b + 32) end
            return c
        end))
    end

    local WS = "[ \t\n\v\f\r%z]"
    local function lstrip(s) return (sgsub(s, "^[ \t\n\v\f\r%z]+", "")) end
    local function rstrip(s) return (sgsub(s, "[ \t\n\v\f\r%z]+$", "")) end
    local function strip(s) return rstrip(lstrip(s)) end

    local function chomp(s, sep)
        if sep == nil then
            if ssub(s, -2) == "\r\n" then return ssub(s, 1, -3) end
            local last = ssub(s, -1)
            if last == "\n" or last == "\r" then return ssub(s, 1, -2) end
            return s
        end
        if sep == "" then return (sgsub(s, "[\r\n]*$", "")) end
        if #sep > 0 and ssub(s, -#sep) == sep then return ssub(s, 1, #s - #sep) end
        return s
    end
    local function chop(s)
        if ssub(s, -2) == "\r\n" then return ssub(s, 1, -3) end
        return ssub(s, 1, -2)
    end

    local function index_len(i, len, n)
        if i < 0 then i = i + n end
        if i < 0 or i > n or len < 0 then return nil end
        if i + len > n then len = n - i end
        return i + 1, len
    end
    R.index_len = index_len

    local function range_len(range, n)
        local lo, hi, excl = R.range_bounds(range)
        local a = lo == nil and 0 or R.to_int(lo)
        local b
        if hi == nil then
            b = n - 1
            excl = false
        else
            b = R.to_int(hi)
        end
        if a < 0 then a = a + n end
        if a < 0 or a > n then return nil end
        if b < 0 then b = b + n end
        if excl then b = b - 1 end
        local len = b - a + 1
        if len < 0 then len = 0 end
        if a + len > n then len = n - a end
        return a + 1, len
    end
    R.range_len = range_len

    local function char_set(spec)
        local negate = false
        local i = 1
        if #spec > 1 and ssub(spec, 1, 1) == "^" then
            negate = true
            i = 2
        end
        local set = {}
        local n = #spec
        while i <= n do
            local c = sbyte(spec, i)
            if c == 92 and i < n then
                i = i + 1
                c = sbyte(spec, i)
            end
            if i + 2 <= n and sbyte(spec, i + 1) == 45 then
                local d = sbyte(spec, i + 2)
                if d >= c then
                    for k = c, d do set[k] = true end
                end
                i = i + 3
            else
                set[c] = true
                i = i + 1
            end
        end
        return function(b)
            if negate then return not set[b] end
            return set[b] == true
        end
    end
    local function char_sets(n, ...)
        local tests = {}
        for i = 1, n do tests[i] = char_set(s_of((select(i, ...)))) end
        return function(b)
            for i = 1, #tests do
                if not tests[i](b) then return false end
            end
            return true
        end
    end

    local function expand_tr(spec)
        local out = {}
        local i, n = 1, #spec
        while i <= n do
            local c = sbyte(spec, i)
            if c == 92 and i < n then
                i = i + 1
                c = sbyte(spec, i)
            end
            if i + 2 <= n and sbyte(spec, i + 1) == 45 then
                local d = sbyte(spec, i + 2)
                for k = c, d do out[#out + 1] = k end
                i = i + 3
            else
                out[#out + 1] = c
                i = i + 1
            end
        end
        return out
    end

    local function tr(s, from, to, squeeze)
        local negate = #from > 1 and ssub(from, 1, 1) == "^"
        local map = {}
        local fromlist = expand_tr(negate and ssub(from, 2) or from)
        local tolist = expand_tr(to)
        local last = tolist[#tolist]
        if negate then
            local inset = {}
            for _, c in next, fromlist do inset[c] = true end
            local out = {}
            local prev = nil
            for i = 1, #s do
                local c = sbyte(s, i)
                if not inset[c] then
                    if last then
                        if not (squeeze and prev == last) then out[#out + 1] = schar(last) end
                        prev = last
                    end
                else
                    out[#out + 1] = schar(c)
                    prev = nil
                end
            end
            return tconcat(out)
        end
        for k, c in next, fromlist do
            if map[c] == nil then
                local t = tolist[k] or last
                map[c] = t or false
            end
        end
        local out = {}
        local prev = nil
        for i = 1, #s do
            local c = sbyte(s, i)
            local m = map[c]
            if m == nil then
                out[#out + 1] = schar(c)
                prev = nil
            elseif m then
                if not (squeeze and prev == m) then out[#out + 1] = schar(m) end
                prev = m
            end
        end
        return tconcat(out)
    end

    local function succ(s)
        if s == "" then return "" end
        local bytes = { sbyte(s, 1, -1) }
        local n = #bytes
        local last_alnum = nil
        for i = n, 1, -1 do
            local c = bytes[i]
            if (c >= 48 and c <= 57) or (c >= 65 and c <= 90) or (c >= 97 and c <= 122) then
                last_alnum = i
                break
            end
        end
        if not last_alnum then
            local i = n
            while i >= 1 do
                if bytes[i] < 255 then
                    bytes[i] = bytes[i] + 1
                    break
                end
                bytes[i] = 0
                i = i - 1
            end
            if i < 1 then table.insert(bytes, 1, 1) end
            return schar(table.unpack(bytes))
        end
        local i = last_alnum
        while true do
            local c = bytes[i]
            local carry = nil
            if c >= 48 and c <= 57 then
                if c == 57 then
                    bytes[i] = 48
                    carry = 49
                else
                    bytes[i] = c + 1
                end
            elseif c >= 65 and c <= 90 then
                if c == 90 then
                    bytes[i] = 65
                    carry = 65
                else
                    bytes[i] = c + 1
                end
            elseif c >= 97 and c <= 122 then
                if c == 122 then
                    bytes[i] = 97
                    carry = 97
                else
                    bytes[i] = c + 1
                end
            end
            if not carry then break end
            local j = i - 1
            while j >= 1 do
                local d = bytes[j]
                if (d >= 48 and d <= 57) or (d >= 65 and d <= 90) or (d >= 97 and d <= 122) then break end
                j = j - 1
            end
            if j < 1 then
                table.insert(bytes, i, carry)
                break
            end
            i = j
        end
        return schar(table.unpack(bytes))
    end
    R.str_succ = succ

    local function to_i(s, base)
        base = base or 10
        local text = sgsub(s, "^[ \t\n\v\f\r]+", "")
        local sign = 1
        local c = ssub(text, 1, 1)
        if c == "-" or c == "+" then
            if c == "-" then sign = -1 end
            text = ssub(text, 2)
        end
        local lower = slower(ssub(text, 1, 2))
        if base == 0 then
            base = (lower == "0x" and 16) or (lower == "0b" and 2) or (lower == "0o" and 8) or (lower == "0d" and 10)
                or (ssub(text, 1, 1) == "0" and 8) or 10
            if lower == "0d" then text = ssub(text, 3) end
        end
        if (base == 16 and lower == "0x") or (base == 2 and lower == "0b") or (base == 8 and lower == "0o") then text = ssub(text, 3) end
        local value = 0
        local prev_us = true
        for i = 1, #text do
            local ch = sbyte(text, i)
            local d
            if ch == 95 then
                if prev_us then break end
                prev_us = true
            else
                if ch >= 48 and ch <= 57 then
                    d = ch - 48
                elseif ch >= 97 and ch <= 122 then
                    d = ch - 87
                elseif ch >= 65 and ch <= 90 then
                    d = ch - 55
                end
                if d == nil or d >= base then break end
                value = value * base + d
                prev_us = false
            end
        end
        return sign * value
    end
    R.str_to_i = to_i

    local function to_f(s)
        local text = sgsub(s, "_", "")
        local num = smatch(text, "^%s*[-+]?%d+%.?%d*[eE][-+]?%d+") or smatch(text, "^%s*[-+]?%d+%.%d+") or smatch(text, "^%s*[-+]?%d+")
            or smatch(text, "^%s*[-+]?%.%d+")
        if not num then return 0 end
        return tonumber(num) or 0
    end
    R.str_to_f = to_f

    defs(String, "new", function(cls, _, n, ...)
        local count = R.kwsplit(n, ...)
        argn(count, 0, 1)
        local s = R.allocate(cls)
        if count == 1 then set(s, s_of((...))) end
        return s
    end)
    defm(String, "initialize", function(self, _, n, s)
        if n > 0 and s ~= nil then set(self, s_of(s)) end
        return nil
    end, "private")
    defm(String, "initialize_copy", function(self, _, _, other)
        set(self, sv(other))
        return self
    end, "private")
    defm(String, "to_s", function(self)
        if getmetatable(self) == StringMT then return self end
        return str(sv(self))
    end)
    defm(String, "to_str", String["#m"].to_s)
    defm(String, "inspect", function(self) return str(str_inspect(sv(self))) end)
    defm(String, "dump", function(self) return str(str_inspect(sv(self))) end)
    defm(String, "length", function(self) return #sv(self) end)
    defm(String, "size", function(self) return #sv(self) end)
    defm(String, "bytesize", function(self) return #sv(self) end)
    defm(String, "empty?", function(self) return sv(self) == "" end)
    defm(String, "+", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return str(sv(self) .. s_of(other))
    end)
    defm(String, "*", function(self, _, n, count)
        if n ~= 1 then n = argn(n, 1, 1) end
        local c = R.to_int(count)
        if c < 0 then R.raise(R.ArgumentError, "negative argument") end
        return str(srep(sv(self), c))
    end)
    defm(String, "%", function(self, _, n, args)
        if n ~= 1 then n = argn(n, 1, 1) end
        if R.is_array(args) then return str(R.format(sv(self), args.n, table.unpack(args, 1, args.n))) end
        return str(R.format(sv(self), 1, args))
    end)
    local function append(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        local piece
        if getmetatable(other) == StringMT then
            piece = other[2] and sv(other) or other[1]
        elseif type(other) == "number" then
            if other < 0 then R.raise(R.RangeError, int_to_s(other) .. " out of char range") end
            piece = other < 256 and schar(other) or utf8.char(other)
        else
            piece = s_of(other)
        end
        local pending = self[2]
        if pending then
            local k = #pending + 1
            pending[k] = piece
            if k >= 1024 then
                local chunks = self[3]
                if chunks then chunks[#chunks + 1] = tconcat(pending) else self[3] = { tconcat(pending) } end
                self[2] = {}
            end
        else
            self[2] = { piece }
        end
        return self
    end
    defm(String, "<<", append)
    defm(String, "concat", function(self, b, n, ...)
        for i = 1, n < 0 and -n or n do append(self, b, 1, (select(i, ...))) end
        return self
    end)
    defm(String, "prepend", function(self, _, n, ...)
        local parts = {}
        for i = 1, n < 0 and -n or n do parts[i] = s_of((select(i, ...))) end
        set(self, tconcat(parts) .. sv(self))
        return self
    end)
    defm(String, "replace", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        set(self, s_of(other))
        return self
    end)
    defm(String, "clear", function(self)
        set(self, "")
        return self
    end)
    defm(String, "insert", function(self, _, n, index, other)
        if n ~= 2 then n = argn(n, 2, 2) end
        local s = sv(self)
        local i = R.to_int(index)
        local o = s_of(other)
        if i < 0 then i = i + #s + 1 end
        if i < 0 or i > #s then R.raise(R.IndexError, "index " .. int_to_s(R.to_int(index)) .. " out of string") end
        set(self, ssub(s, 1, i) .. o .. ssub(s, i + 1))
        return self
    end)
    local function str_eq(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if is_string(other) then return sv(self) == sv(other) end
        if type(other) == "table" and getmetatable(other) and getmetatable(other).class and R.responds(other, "to_str", true) then
            return truthy(send1(other, "==", self))
        end
        return false
    end
    defm(String, "==", str_eq)
    defm(String, "===", str_eq)
    defm(String, "eql?", function(self, _, _, other) return is_string(other) and sv(self) == sv(other) end)
    defm(String, "equal?", function(self, _, _, other) return rawequal(self, other) end)
    defm(String, "hash", function(self)
        local s = sv(self)
        local h = 5381
        for i = 1, #s do h = (h * 33 + sbyte(s, i)) % 4294967296 end
        return h
    end)
    defm(String, "<=>", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if not is_string(other) then return nil end
        local a, b = sv(self), sv(other)
        if a < b then return -1 elseif a > b then return 1 end
        return 0
    end)
    local function str_cmp(op)
        return function(self, _, n, other)
            if n ~= 1 then n = argn(n, 1, 1) end
            if not is_string(other) then R.cmp_fail(self, other) end
            local a, b = sv(self), sv(other)
            if op == "<" then return a < b elseif op == "<=" then return a <= b elseif op == ">" then return a > b end
            return a >= b
        end
    end
    defm(String, "<", str_cmp("<"))
    defm(String, "<=", str_cmp("<="))
    defm(String, ">", str_cmp(">"))
    defm(String, ">=", str_cmp(">="))
    defm(String, "casecmp", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if not is_string(other) then return nil end
        local a, b = ascii_lower(sv(self)), ascii_lower(sv(other))
        if a < b then return -1 elseif a > b then return 1 end
        return 0
    end)
    defm(String, "casecmp?", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if not is_string(other) then return nil end
        return ascii_lower(sv(self)) == ascii_lower(sv(other))
    end)

    local function case_method(name, f)
        defm(String, name, function(self) return str(f(sv(self))) end)
        defm(String, name .. "!", function(self)
            local s = sv(self)
            local r = f(s)
            if r == s then return nil end
            set(self, r)
            return self
        end)
    end
    case_method("upcase", ascii_upper)
    case_method("downcase", ascii_lower)
    case_method("capitalize", capitalize)
    case_method("swapcase", swapcase)
    case_method("strip", strip)
    case_method("lstrip", lstrip)
    case_method("rstrip", rstrip)
    case_method("chop", chop)
    case_method("reverse", sreverse)
    case_method("succ", succ)
    case_method("next", succ)
    defm(String, "chomp", function(self, _, n, sep)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        return str(chomp(sv(self), sep ~= nil and s_of(sep) or nil))
    end)
    defm(String, "chomp!", function(self, _, n, sep)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local s = sv(self)
        local r = chomp(s, sep ~= nil and s_of(sep) or nil)
        if r == s then return nil end
        set(self, r)
        return self
    end)
    defm(String, "delete_prefix", function(self, _, n, p)
        if n ~= 1 then n = argn(n, 1, 1) end
        local s, pre = sv(self), s_of(p)
        if ssub(s, 1, #pre) == pre then return str(ssub(s, #pre + 1)) end
        return str(s)
    end)
    defm(String, "delete_suffix", function(self, _, n, p)
        if n ~= 1 then n = argn(n, 1, 1) end
        local s, suf = sv(self), s_of(p)
        if #suf > 0 and ssub(s, -#suf) == suf then return str(ssub(s, 1, #s - #suf)) end
        return str(s)
    end)
    defm(String, "chr", function(self) return str(ssub(sv(self), 1, 1)) end)
    defm(String, "chars", function(self)
        local s = sv(self)
        local out = {}
        for i = 1, #s do out[i] = str(ssub(s, i, i)) end
        return R.arr_of(out, #s)
    end)
    defm(String, "bytes", function(self)
        local s = sv(self)
        local out = {}
        for i = 1, #s do out[i] = sbyte(s, i) end
        return R.arr_of(out, #s)
    end)
    defm(String, "codepoints", function(self)
        local s = sv(self)
        local out = {}
        local ok = pcall(function()
            for _, c in utf8.codes(s) do out[#out + 1] = c end
        end)
        if not ok then R.raise(R.ArgumentError, "invalid byte sequence in UTF-8") end
        return R.arr_of(out, #out)
    end)
    defm(String, "getbyte", function(self, _, n, i)
        if n ~= 1 then n = argn(n, 1, 1) end
        local s = sv(self)
        local k = R.to_int(i)
        if k < 0 then k = k + #s end
        if k < 0 or k >= #s then return nil end
        return sbyte(s, k + 1)
    end)
    defm(String, "setbyte", function(self, _, n, i, b)
        if n ~= 2 then n = argn(n, 2, 2) end
        local s = sv(self)
        local k = R.to_int(i)
        if k < 0 then k = k + #s end
        set(self, ssub(s, 1, k) .. schar(R.to_int(b) % 256) .. ssub(s, k + 2))
        return b
    end)
    local function lines_of(s, sep, chomp_lines)
        local out = {}
        local pos = 1
        local n = #s
        if sep == "" then sep = "\n\n" end
        while pos <= n do
            local a, b = sfind(s, sep, pos, true)
            local line
            if a then
                line = ssub(s, pos, chomp_lines and a - 1 or b)
                pos = b + 1
            else
                line = ssub(s, pos)
                pos = n + 1
            end
            out[#out + 1] = line
        end
        return out
    end
    R.lines_of = lines_of
    defm(String, "lines", function(self, _, n, ...)
        local count, kw = R.kwsplit(n, ...)
        argn(count, 0, 1)
        local sep = count == 1 and s_of((...)) or "\n"
        local chomp_lines = kw ~= nil and truthy(R.hash_get_none(kw, "chomp") ~= R.NONE and R.hash_get_none(kw, "chomp"))
        local list = lines_of(sv(self), sep, chomp_lines)
        for i = 1, #list do list[i] = str(list[i]) end
        return R.arr_of(list, #list)
    end)
    defm(String, "each_line", function(self, b, n, ...)
        if b == nil then return R.enum_for(self, "each_line", n, ...) end
        local count = n < 0 and -n - 1 or n
        local sep = count >= 1 and s_of((...)) or "\n"
        local list = lines_of(sv(self), sep, false)
        for i = 1, #list do b(nil, nil, 1, str(list[i])) end
        return self
    end)
    defm(String, "each_char", function(self, b)
        if b == nil then return R.enum_for(self, "each_char", 0) end
        local s = sv(self)
        for i = 1, #s do b(nil, nil, 1, str(ssub(s, i, i))) end
        return self
    end)
    defm(String, "each_byte", function(self, b)
        if b == nil then return R.enum_for(self, "each_byte", 0) end
        local s = sv(self)
        for i = 1, #s do b(nil, nil, 1, sbyte(s, i)) end
        return self
    end)
    defm(String, "each_codepoint", function(self, b)
        if b == nil then return R.enum_for(self, "each_codepoint", 0) end
        for _, c in utf8.codes(sv(self)) do b(nil, nil, 1, c) end
        return self
    end)
    defm(String, "ord", function(self)
        local s = sv(self)
        if s == "" then R.raise(R.ArgumentError, "empty string") end
        local c = sbyte(s, 1)
        if c >= 0xC2 and utf8_len(s, 1, #s) then return utf8.codepoint(s, 1) end
        return c
    end)
    defm(String, "sum", function(self)
        local s = sv(self)
        local total = 0
        for i = 1, #s do total = total + sbyte(s, i) end
        return total % 65536
    end)
    defm(String, "to_i", function(self, _, n, base)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local b = n == 1 and R.to_int(base) or 10
        if b ~= 0 and (b < 2 or b > 36) then R.raise(R.ArgumentError, "invalid radix " .. int_to_s(b)) end
        return to_i(sv(self), b)
    end)
    defm(String, "to_f", function(self) return R.float(to_f(sv(self))) end)
    defm(String, "to_r", function(self) return R.float(to_f(sv(self))) end)
    defm(String, "to_c", function(self) return R.float(to_f(sv(self))) end)
    defm(String, "hex", function(self) return to_i(sv(self), 16) end)
    defm(String, "oct", function(self)
        local s = sv(self)
        local lower = slower(sgsub(s, "^[-+]", ""))
        if ssub(lower, 1, 2) == "0x" then return to_i(s, 16) end
        if ssub(lower, 1, 2) == "0b" then return to_i(s, 2) end
        return to_i(s, 8)
    end)
    defm(String, "to_sym", function(self) return sv(self) end)
    defm(String, "intern", function(self) return sv(self) end)
    defm(String, "freeze", function(self) return R.freeze(self) end)
    defm(String, "+@", function(self)
        if R.is_frozen(self) then return str(sv(self)) end
        return self
    end)
    defm(String, "-@", function(self)
        if R.is_frozen(self) then return self end
        return R.freeze(str(sv(self)))
    end)
    defm(String, "dedup", String["#m"]["-@"])
    defm(String, "include?", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return sfind(sv(self), s_of(other), 1, true) ~= nil
    end)
    defm(String, "start_with?", function(self, _, n, ...)
        local s = sv(self)
        for i = 1, n < 0 and -n or n do
            local p = select(i, ...)
            if R.is_regexp(p) then
                local m = R.rx_match_at(p, s, 1, true)
                if m then return true end
            else
                local pre = s_of(p)
                if ssub(s, 1, #pre) == pre then return true end
            end
        end
        return false
    end)
    defm(String, "end_with?", function(self, _, n, ...)
        local s = sv(self)
        for i = 1, n < 0 and -n or n do
            local suf = s_of((select(i, ...)))
            if suf == "" or ssub(s, -#suf) == suf then return true end
        end
        return false
    end)
    defm(String, "index", function(self, _, n, pat, start)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local s = sv(self)
        local pos = 0
        if n == 2 then
            pos = R.to_int(start)
            if pos < 0 then pos = pos + #s end
            if pos < 0 or pos > #s then return nil end
        end
        if R.is_regexp(pat) then
            local m = R.rx_search(pat, s, pos + 1)
            if m then return m.start - 1 end
            return nil
        end
        local a = sfind(s, s_of(pat), pos + 1, true)
        return a and a - 1 or nil
    end)
    defm(String, "byteindex", String["#m"].index)
    defm(String, "rindex", function(self, _, n, pat, start)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local s = sv(self)
        local limit = #s
        if n == 2 then
            limit = R.to_int(start)
            if limit < 0 then limit = limit + #s end
            if limit < 0 then return nil end
        end
        if R.is_regexp(pat) then
            for p = math.min(limit, #s), 0, -1 do
                local m = R.rx_match_at(pat, s, p + 1, false)
                if m then return p end
            end
            return nil
        end
        local sub = s_of(pat)
        for p = math.min(limit, #s - #sub), 0, -1 do
            if ssub(s, p + 1, p + #sub) == sub then return p end
        end
        return nil
    end)
    defm(String, "count", function(self, _, n, ...)
        if n < 1 then n = argn(n, 1, nil) end
        local test = char_sets(n, ...)
        local s = sv(self)
        local c = 0
        for i = 1, #s do if test(sbyte(s, i)) then c = c + 1 end end
        return c
    end)
    local function delete(s, test)
        local out = {}
        for i = 1, #s do
            local b = sbyte(s, i)
            if not test(b) then out[#out + 1] = schar(b) end
        end
        return tconcat(out)
    end
    defm(String, "delete", function(self, _, n, ...)
        if n < 1 then n = argn(n, 1, nil) end
        return str(delete(sv(self), char_sets(n, ...)))
    end)
    defm(String, "delete!", function(self, _, n, ...)
        if n < 1 then n = argn(n, 1, nil) end
        local s = sv(self)
        local r = delete(s, char_sets(n, ...))
        if r == s then return nil end
        set(self, r)
        return self
    end)
    local function squeeze(s, test)
        local out = {}
        local prev = nil
        for i = 1, #s do
            local b = sbyte(s, i)
            if not (b == prev and (test == nil or test(b))) then out[#out + 1] = schar(b) end
            prev = b
        end
        return tconcat(out)
    end
    defm(String, "squeeze", function(self, _, n, ...)
        return str(squeeze(sv(self), n > 0 and char_sets(n, ...) or nil))
    end)
    defm(String, "squeeze!", function(self, _, n, ...)
        local s = sv(self)
        local r = squeeze(s, n > 0 and char_sets(n, ...) or nil)
        if r == s then return nil end
        set(self, r)
        return self
    end)
    defm(String, "tr", function(self, _, n, from, to)
        if n ~= 2 then n = argn(n, 2, 2) end
        return str(tr(sv(self), s_of(from), s_of(to), false))
    end)
    defm(String, "tr!", function(self, _, n, from, to)
        if n ~= 2 then n = argn(n, 2, 2) end
        local s = sv(self)
        local r = tr(s, s_of(from), s_of(to), false)
        if r == s then return nil end
        set(self, r)
        return self
    end)
    defm(String, "tr_s", function(self, _, n, from, to)
        if n ~= 2 then n = argn(n, 2, 2) end
        return str(tr(sv(self), s_of(from), s_of(to), true))
    end)
    local function pad(self, n, width, padstr, mode)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local s = sv(self)
        local w = R.to_int(width)
        local p = padstr ~= nil and s_of(padstr) or " "
        if p == "" then R.raise(R.ArgumentError, "zero width padding") end
        local total = w - #s
        if total <= 0 then return str(s) end
        local function fill(k)
            local reps = floor(k / #p) + 1
            return ssub(srep(p, reps), 1, k)
        end
        if mode == "l" then return str(s .. fill(total)) end
        if mode == "r" then return str(fill(total) .. s) end
        local left = floor(total / 2)
        return str(fill(left) .. s .. fill(total - left))
    end
    defm(String, "ljust", function(self, _, n, w, p) return pad(self, n, w, p, "l") end)
    defm(String, "rjust", function(self, _, n, w, p) return pad(self, n, w, p, "r") end)
    defm(String, "center", function(self, _, n, w, p) return pad(self, n, w, p, "c") end)

    local function split(s, pattern, limit)
        local out = {}
        limit = limit or 0
        if limit == 1 then
            if s ~= "" then out[1] = s end
            return out
        end
        local awk = pattern == nil or pattern == " "
        if awk then
            local pos = 1
            local n = #s
            local _, e = sfind(s, "^[ \t\n\v\f\r]+")
            if e then pos = e + 1 end
            while pos <= n do
                if limit > 0 and #out == limit - 1 then
                    out[#out + 1] = ssub(s, pos)
                    break
                end
                local a, b = sfind(s, "[ \t\n\v\f\r]+", pos)
                if not a then
                    out[#out + 1] = ssub(s, pos)
                    break
                end
                out[#out + 1] = ssub(s, pos, a - 1)
                pos = b + 1
                if pos > n and limit < 0 then out[#out + 1] = "" end
            end
        elseif type(pattern) == "string" then
            if pattern == "" then
                for i = 1, #s do
                    if limit > 0 and #out == limit - 1 then
                        out[#out + 1] = ssub(s, i)
                        break
                    end
                    out[#out + 1] = ssub(s, i, i)
                end
            else
                local pos = 1
                while true do
                    if limit > 0 and #out == limit - 1 then
                        out[#out + 1] = ssub(s, pos)
                        break
                    end
                    local a, b = sfind(s, pattern, pos, true)
                    if not a then
                        out[#out + 1] = ssub(s, pos)
                        break
                    end
                    out[#out + 1] = ssub(s, pos, a - 1)
                    pos = b + 1
                end
            end
        else
            out = R.rx_split(pattern, s, limit)
        end
        if limit == 0 then
            while #out > 0 and out[#out] == "" do out[#out] = nil end
        end
        return out
    end
    R.split = split

    defm(String, "split", function(self, b, n, pattern, limit)
        if n < 0 or n > 2 then n = argn(n, 0, 2) end
        local s = sv(self)
        local pat = nil
        if pattern ~= nil then
            if R.is_regexp(pattern) then
                pat = pattern
            else
                pat = s_of(pattern)
            end
        elseif R.G["$;"] ~= nil then
            pat = s_of(R.G["$;"])
        end
        local list = split(s, pat, n == 2 and R.to_int(limit) or 0)
        for i = 1, #list do list[i] = str(list[i]) end
        if b then
            for i = 1, #list do b(nil, nil, 1, list[i]) end
            return self
        end
        return R.arr_of(list, #list)
    end)
    defm(String, "partition", function(self, _, n, sep)
        if n ~= 1 then n = argn(n, 1, 1) end
        local s = sv(self)
        if R.is_regexp(sep) then
            local m = R.rx_search(sep, s, 1)
            if not m then return R.arr_of({ str(s), str(""), str("") }, 3) end
            return R.arr_of({ str(ssub(s, 1, m.start - 1)), str(ssub(s, m.start, m.stop - 1)), str(ssub(s, m.stop)) }, 3)
        end
        local p = s_of(sep)
        local a, b2 = sfind(s, p, 1, true)
        if not a then return R.arr_of({ str(s), str(""), str("") }, 3) end
        return R.arr_of({ str(ssub(s, 1, a - 1)), str(p), str(ssub(s, b2 + 1)) }, 3)
    end)
    defm(String, "rpartition", function(self, _, n, sep)
        if n ~= 1 then n = argn(n, 1, 1) end
        local s = sv(self)
        local p = s_of(sep)
        for pos = #s - #p + 1, 1, -1 do
            if ssub(s, pos, pos + #p - 1) == p then
                return R.arr_of({ str(ssub(s, 1, pos - 1)), str(p), str(ssub(s, pos + #p)) }, 3)
            end
        end
        return R.arr_of({ str(""), str(""), str(s) }, 3)
    end)

    local function slice_range(self, n, a, b)
        local s = sv(self)
        if n == 2 then
            local i, len = index_len(R.to_int(a), R.to_int(b), #s)
            return s, i, len
        end
        if type(a) == "number" or R.is_float(a) then
            local i = R.to_int(a)
            if i < 0 then i = i + #s end
            if i < 0 or i >= #s then return s, nil end
            return s, i + 1, 1
        end
        if R.is_range(a) then
            local i, len = range_len(a, #s)
            return s, i, len
        end
        return s, nil, nil
    end

    local function str_aref(self, _, n, a, b)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        if R.is_regexp(a) then
            local m = R.rx_search(a, sv(self), 1)
            if not m then
                R.set_last_match(nil)
                return nil
            end
            R.set_last_match(m)
            if n == 2 then return R.match_group(m, b) end
            return str(ssub(m.subject, m.start, m.stop - 1))
        end
        if is_string(a) then
            if sfind(sv(self), sv(a), 1, true) then return str(sv(a)) end
            return nil
        end
        local s, i, len = slice_range(self, n, a, b)
        if not i then return nil end
        return str(ssub(s, i, i + len - 1))
    end
    defm(String, "[]", str_aref)
    defm(String, "slice", str_aref)
    defm(String, "byteslice", str_aref)
    defm(String, "slice!", function(self, blk, n, a, b)
        local result = str_aref(self, blk, n, a, b)
        if result == nil then return nil end
        local s = sv(self)
        if R.is_regexp(a) or is_string(a) then
            local piece = sv(result)
            local p = sfind(s, piece, 1, true)
            set(self, ssub(s, 1, p - 1) .. ssub(s, p + #piece))
            return result
        end
        local _, i, len = slice_range(self, n, a, b)
        set(self, ssub(s, 1, i - 1) .. ssub(s, i + len))
        return result
    end)
    defm(String, "[]=", function(self, _, n, a, b, c)
        if n < 2 or n > 3 then n = argn(n, 2, 3) end
        local s = sv(self)
        local value
        local i, len
        if n == 3 then
            value = s_of(c)
            i, len = index_len(R.to_int(a), R.to_int(b), #s)
            if not i then R.raise(R.IndexError, "index " .. int_to_s(R.to_int(a)) .. " out of string") end
        else
            value = s_of(b)
            if R.is_regexp(a) then
                local m = R.rx_search(a, s, 1)
                if not m then R.raise(R.IndexError, "regexp not matched") end
                i, len = m.start, m.stop - m.start
            elseif is_string(a) then
                local p = sfind(s, sv(a), 1, true)
                if not p then R.raise(R.IndexError, "string not matched") end
                i, len = p, #sv(a)
            elseif R.is_range(a) then
                i, len = range_len(a, #s)
                if not i then R.raise(R.RangeError, R.inspect(a) .. " out of range") end
            else
                local k = R.to_int(a)
                if k < 0 then k = k + #s end
                if k < 0 or k >= #s then R.raise(R.IndexError, "index " .. int_to_s(R.to_int(a)) .. " out of string") end
                i, len = k + 1, 1
            end
        end
        set(self, ssub(s, 1, i - 1) .. value .. ssub(s, i + len))
        return n == 3 and c or b
    end)
    defm(String, "encoding", function() return R.ENCODING end)
    defm(String, "force_encoding", function(self) return self end)
    defm(String, "encode", function(self) return str(sv(self)) end)
    defm(String, "unicode_normalize", function(self) return str(sv(self)) end)
    defm(String, "scrub", function(self) return str(sv(self)) end)
    defm(String, "b", function(self) return str(sv(self)) end)
    defm(String, "valid_encoding?", function() return true end)
    defm(String, "ascii_only?", function(self) return not sfind(sv(self), "[\128-\255]") end)
    defm(String, "unpack1", function(self, _, n, fmt)
        if n ~= 1 then n = argn(n, 1, 1) end
        local f = s_of(fmt)
        local s = sv(self)
        if f == "U*" or f == "U" then return utf8.codepoint(s, 1) end
        if f == "C*" or f == "C" then return sbyte(s, 1) end
        R.raise(R.NotImplementedError, "unpack1 is not supported for " .. f)
    end)
    defm(String, "upto", function(self, b, n, last, exclusive)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        if b == nil then return R.enum_for(self, "upto", n, last, exclusive) end
        local cur = sv(self)
        local stop = s_of(last)
        if #cur > #stop then return self end
        while true do
            if truthy(exclusive) and cur == stop then break end
            b(nil, nil, 1, str(cur))
            if cur == stop or #cur > #stop then break end
            cur = succ(cur)
            if #cur > #stop then break end
        end
        return self
    end)
    defm(String, "between?", function(self, _, n, lo, hi)
        if n ~= 2 then n = argn(n, 2, 2) end
        local s = sv(self)
        return s >= s_of(lo) and s <= s_of(hi)
    end)
    defm(String, "crypt", function(self) return str(sv(self)) end)
    defm(String, "each_grapheme_cluster", String["#m"].each_char)

    defm(Symbol, "to_s", function(self) return str(self) end)
    defm(Symbol, "id2name", function(self) return str(self) end)
    defm(Symbol, "name", function(self) return R.fstr(self) end)
    defm(Symbol, "to_sym", function(self) return self end)
    defm(Symbol, "inspect", function(self) return str(sym_inspect(self)) end)
    defm(Symbol, "to_proc", function(self) return R.proc(R.sym_fn(self), true) end)
    defm(Symbol, "length", function(self) return #self end)
    defm(Symbol, "size", function(self) return #self end)
    defm(Symbol, "empty?", function(self) return self == "" end)
    defm(Symbol, "upcase", function(self) return ascii_upper(self) end)
    defm(Symbol, "downcase", function(self) return ascii_lower(self) end)
    defm(Symbol, "capitalize", function(self) return capitalize(self) end)
    defm(Symbol, "swapcase", function(self) return swapcase(self) end)
    defm(Symbol, "succ", function(self) return succ(self) end)
    defm(Symbol, "start_with?", function(self, _, n, ...)
        for i = 1, n < 0 and -n or n do
            local pre = s_of((select(i, ...)))
            if ssub(self, 1, #pre) == pre then return true end
        end
        return false
    end)
    defm(Symbol, "end_with?", function(self, _, n, ...)
        for i = 1, n < 0 and -n or n do
            local suf = s_of((select(i, ...)))
            if suf == "" or ssub(self, -#suf) == suf then return true end
        end
        return false
    end)
    defm(Symbol, "[]", function(self, b, n, a, c) return str_aref(str(self), b, n, a, c) end)
    defm(Symbol, "<=>", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(other) ~= "string" then return nil end
        if self < other then return -1 elseif self > other then return 1 end
        return 0
    end)
    defm(Symbol, "==", function(self, _, _, other) return self == other end)
    defm(Symbol, "===", function(self, _, _, other) return self == other end)
    defm(Symbol, "hash", function(self) return R.object_id(self) end)
    defm(Symbol, "encoding", function() return R.ENCODING end)
    defs(Symbol, "all_symbols", function() return R.arr_of({}, 0) end)
    R.metaclass(Symbol)["#m"].new = false

    local sym_fns = {}
    function R.sym_fn(name)
        local f = sym_fns[name]
        if f then return f end
        local M = R.M
        f = function(_, blk, n, recv, ...)
            if n < 1 then R.raise(R.ArgumentError, "no receiver given") end
            local m = (M[type(recv)] or recv)[name] or R.miss(recv, name)
            return m(recv, blk, n - 1, ...)
        end
        sym_fns[name] = f
        R.param_cache[f] = 1
        return f
    end

    R.WS = WS
    R.huge = huge
    R.char_sets = char_sets

    function R.eqs(x, s)
        if type(x) == "table" and getmetatable(x) == StringMT then return sv(x) == s end
        if is_string(x) then return sv(x) == s end
        if type(x) == "table" and getmetatable(x) and getmetatable(x).class then return truthy(send1(str(s), "===", x)) end
        return false
    end
end
