-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The methods of Python's str type. Strings are Lua strings (one byte per
character); characters 128-255 count as letters.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local type, getmetatable, setmetatable = type, getmetatable, setmetatable
    local floor = math.floor
    local ssub, sbyte, schar, sfind, srep, sgsub = string.sub, string.byte, string.char, string.find, string.rep, string.gsub

    local UPPER_MAP, LOWER_MAP = {}, {}
    for b = 0xE0, 0xFE do
        if b ~= 0xF7 then
            UPPER_MAP[schar(b)] = schar(b - 32)
            LOWER_MAP[schar(b - 32)] = schar(b)
        end
    end
    local function supper(s)
        s = string.upper(s)
        if sfind(s, "[\223-\254]") then s = sgsub(sgsub(s, "[\224-\254]", UPPER_MAP), "\223", "SS") end
        return s
    end
    local function slower(s)
        s = string.lower(s)
        if sfind(s, "[\192-\222]") then s = sgsub(s, "[\192-\222]", LOWER_MAP) end
        return s
    end
    local tconcat = table.concat
    local Exc, throw = py.Exc, py.throw
    local type_name = py.type_name
    local None = py.None
    local StrType, ListType, TupleType, DictType = py.StrType, py.list, py.tuple, py.dict
    local list_of, tuple_of = py.list_of, py.tuple_of
    local index_of = py.index_of
    local def = py.def
    local NotImplemented = py.NotImplemented
    local K = py.K
    local FLAGS = K.FLAGS

    local function sv(s, what)
        if type(s) == "string" then return s end
        if type(s) == "table" then
            local c = getmetatable(s)
            if c and rawget(c, FLAGS) and c[FLAGS].base == "str" then return s[1] end
        end
        throw(Exc.TypeError, what or "descriptor requires a 'str' object but received a '%s'", type_name(s))
    end
    py.strval = sv

    local function arg_str(s, method)
        if type(s) == "string" then return s end
        if type(s) == "table" then
            local c = getmetatable(s)
            if c and rawget(c, FLAGS) and c[FLAGS].base == "str" then return s[1] end
        end
        throw(Exc.TypeError, "%s arg must be None or str", method)
    end

    local WS = { [9] = true, [10] = true, [11] = true, [12] = true, [13] = true, [28] = true, [29] = true, [30] = true, [31] = true, [32] = true }

    local L1_UPPER, L1_LOWER = {}, { [0xAA] = true, [0xB5] = true, [0xBA] = true }
    for b = 0xC0, 0xDE do if b ~= 0xD7 then L1_UPPER[b] = true end end
    for b = 0xDF, 0xFF do if b ~= 0xF7 then L1_LOWER[b] = true end end
    local L1_DIGIT = { [0xB2] = true, [0xB3] = true, [0xB9] = true }
    local L1_NUMERIC = { [0xB2] = true, [0xB3] = true, [0xB9] = true, [0xBC] = true, [0xBD] = true, [0xBE] = true }
    local function is_upper(b) return (b >= 65 and b <= 90) or L1_UPPER[b] == true end
    local function is_lower(b) return (b >= 97 and b <= 122) or L1_LOWER[b] == true end
    local function is_alpha(b) return is_upper(b) or is_lower(b) end
    local function is_decimal(b) return b >= 48 and b <= 57 end
    local function is_digit(b) return (b >= 48 and b <= 57) or L1_DIGIT[b] == true end
    local function is_numeric(b) return (b >= 48 and b <= 57) or L1_NUMERIC[b] == true end

    local function bounds(n, start, stop)
        local s, e = 0, n
        if start ~= nil and start ~= None then
            s = index_of(start)
            if type(s) ~= "number" then s = py.big.is_neg(s) and 0 or n end
            if s < 0 then s = s + n if s < 0 then s = 0 end end
        end
        if stop ~= nil and stop ~= None then
            e = index_of(stop)
            if type(e) ~= "number" then e = py.big.is_neg(e) and 0 or n end
            if e < 0 then e = e + n if e < 0 then e = 0 end end
            if e > n then e = n end
        end
        return s, e
    end

    local M = {}

    local function str_find(s, sub, start, stop)
        s = sv(s)
        sub = arg_str(sub, "find")
        local n = #s
        local a, b = bounds(n, start, stop)
        if a > n then return -1 end
        if #sub == 0 then
            if a <= b then return a end
            return -1
        end
        local i = sfind(s, sub, a + 1, true)
        if i and i + #sub - 1 <= b then return i - 1 end
        return -1
    end
    M.find = str_find

    local function str_rfind(s, sub, start, stop)
        s = sv(s)
        sub = arg_str(sub, "rfind")
        local n = #s
        local a, b = bounds(n, start, stop)
        if #sub == 0 then
            if a <= b then return b end
            return -1
        end
        local last = -1
        local i = a + 1
        while true do
            local j = sfind(s, sub, i, true)
            if not j or j + #sub - 1 > b then break end
            last = j - 1
            i = j + 1
        end
        return last
    end
    M.rfind = str_rfind

    M.index = function(s, sub, start, stop)
        local r = str_find(s, sub, start, stop)
        if r < 0 then throw(Exc.ValueError, "substring not found") end
        return r
    end
    M.rindex = function(s, sub, start, stop)
        local r = str_rfind(s, sub, start, stop)
        if r < 0 then throw(Exc.ValueError, "substring not found") end
        return r
    end
    M.count = function(s, sub, start, stop)
        s = sv(s)
        sub = arg_str(sub, "count")
        local n = #s
        local a, b = bounds(n, start, stop)
        if #sub == 0 then
            if a > b then return 0 end
            return b - a + 1
        end
        local c, i = 0, a + 1
        while true do
            local j = sfind(s, sub, i, true)
            if not j or j + #sub - 1 > b then break end
            c = c + 1
            i = j + #sub
        end
        return c
    end

    local function prefix_check(s, prefix, start, stop, suffix, method)
        s = sv(s)
        local n = #s
        local a, b = bounds(n, start, stop)
        local function test(p)
            if type(p) ~= "string" then
                if type(p) == "table" and getmetatable(p) and rawget(getmetatable(p), FLAGS) and getmetatable(p)[FLAGS].base == "str" then
                    p = p[1]
                else
                    throw(Exc.TypeError, "%s first arg must be str or a tuple of str, not %s", method, type_name(p))
                end
            end
            if b - a < #p then return false end
            if suffix then return ssub(s, b - #p + 1, b) == p end
            return ssub(s, a + 1, a + #p) == p
        end
        if getmetatable(prefix) == TupleType then
            for i = 1, #prefix do if test(prefix[i]) then return true end end
            return false
        end
        if a > n then return false end
        return test(prefix)
    end
    M.startswith = function(s, p, a, b) return prefix_check(s, p, a, b, false, "startswith") end
    M.endswith = function(s, p, a, b) return prefix_check(s, p, a, b, true, "endswith") end

    local function strip_chars(chars, method)
        if chars == nil or chars == None then return nil end
        local c = arg_str(chars, method)
        local set = {}
        for i = 1, #c do set[sbyte(c, i)] = true end
        return set
    end

    local function do_strip(s, chars, left, right, method)
        s = sv(s)
        local set = strip_chars(chars, method)
        local i, j = 1, #s
        if set then
            if left then while i <= j and set[sbyte(s, i)] do i = i + 1 end end
            if right then while j >= i and set[sbyte(s, j)] do j = j - 1 end end
        else
            if left then while i <= j and WS[sbyte(s, i)] do i = i + 1 end end
            if right then while j >= i and WS[sbyte(s, j)] do j = j - 1 end end
        end
        return ssub(s, i, j)
    end
    M.strip = function(s, chars) return do_strip(s, chars, true, true, "strip") end
    M.lstrip = function(s, chars) return do_strip(s, chars, true, false, "lstrip") end
    M.rstrip = function(s, chars) return do_strip(s, chars, false, true, "rstrip") end

    local function split_ws(s, maxsplit)
        local out, n = {}, 0
        local i, len = 1, #s
        while true do
            while i <= len and WS[sbyte(s, i)] do i = i + 1 end
            if i > len then break end
            if maxsplit >= 0 and n >= maxsplit then
                n = n + 1
                out[n] = ssub(s, i)
                break
            end
            local j = i
            while j <= len and not WS[sbyte(s, j)] do j = j + 1 end
            n = n + 1
            out[n] = ssub(s, i, j - 1)
            i = j
        end
        return list_of(out)
    end

    local function maxsplit_of(m)
        if m == nil or m == None then return -1 end
        local v = index_of(m)
        if type(v) ~= "number" then return -1 end
        return v
    end

    M.split = function(s, sep, maxsplit)
        s = sv(s)
        maxsplit = maxsplit_of(maxsplit)
        if sep == nil or sep == None then return split_ws(s, maxsplit) end
        sep = arg_str(sep, "split")
        if #sep == 0 then throw(Exc.ValueError, "empty separator") end
        local out, n = {}, 0
        local i = 1
        while true do
            if maxsplit >= 0 and n >= maxsplit then break end
            local j = sfind(s, sep, i, true)
            if not j then break end
            n = n + 1
            out[n] = ssub(s, i, j - 1)
            i = j + #sep
        end
        out[n + 1] = ssub(s, i)
        return list_of(out)
    end

    M.rsplit = function(s, sep, maxsplit)
        s = sv(s)
        maxsplit = maxsplit_of(maxsplit)
        if maxsplit < 0 then return M.split(s, sep) end
        local parts = {}
        if sep == nil or sep == None then
            local j = #s
            local count = 0
            while true do
                while j >= 1 and WS[sbyte(s, j)] do j = j - 1 end
                if j < 1 then break end
                if count >= maxsplit then
                    parts[#parts + 1] = ssub(s, 1, j)
                    break
                end
                local i = j
                while i >= 1 and not WS[sbyte(s, i)] do i = i - 1 end
                parts[#parts + 1] = ssub(s, i + 1, j)
                count = count + 1
                j = i
            end
        else
            sep = arg_str(sep, "rsplit")
            if #sep == 0 then throw(Exc.ValueError, "empty separator") end
            local stop = #s
            local count = 0
            while count < maxsplit do
                local found = nil
                local i = 1
                while true do
                    local j = sfind(s, sep, i, true)
                    if not j or j + #sep - 1 > stop then break end
                    found = j
                    i = j + 1
                end
                if not found then break end
                parts[#parts + 1] = ssub(s, found + #sep, stop)
                stop = found - 1
                count = count + 1
            end
            parts[#parts + 1] = ssub(s, 1, stop)
        end
        local out = {}
        for i = #parts, 1, -1 do out[#out + 1] = parts[i] end
        return list_of(out)
    end

    M.splitlines = function(s, keepends)
        s = sv(s)
        local keep = keepends ~= nil and keepends ~= None and py.truth(keepends)
        local out = {}
        local i, n = 1, #s
        local start = 1
        while i <= n do
            local b = sbyte(s, i)
            local eol = 0
            if b == 13 and sbyte(s, i + 1) == 10 then eol = 2
            elseif b == 10 or b == 13 or b == 11 or b == 12 or b == 28 or b == 29 or b == 30 then eol = 1 end
            if eol > 0 then
                out[#out + 1] = ssub(s, start, keep and i + eol - 1 or i - 1)
                i = i + eol
                start = i
            else
                i = i + 1
            end
        end
        if start <= n then out[#out + 1] = ssub(s, start) end
        return list_of(out)
    end

    M.join = function(s, it)
        s = sv(s)
        local parts = {}
        local n = 0
        local c = getmetatable(it)
        if c == ListType or c == TupleType then
            for i = 1, #it do
                local v = it[i]
                if type(v) ~= "string" then
                    if type(v) == "table" and getmetatable(v) and rawget(getmetatable(v), FLAGS) and getmetatable(v)[FLAGS].base == "str" then
                        v = v[1]
                    else
                        throw(Exc.TypeError, "sequence item %d: expected str instance, %s found", i - 1, type_name(v))
                    end
                end
                parts[i] = v
            end
            return tconcat(parts, s)
        end
        for _, v in py.iterate(it) do
            if type(v) ~= "string" then
                if type(v) == "table" and getmetatable(v) and rawget(getmetatable(v), FLAGS) and getmetatable(v)[FLAGS].base == "str" then
                    v = v[1]
                else
                    throw(Exc.TypeError, "sequence item %d: expected str instance, %s found", n, type_name(v))
                end
            end
            n = n + 1
            parts[n] = v
        end
        return tconcat(parts, s)
    end

    M.replace = function(s, old, new, count)
        s = sv(s)
        old = arg_str(old, "replace")
        new = arg_str(new, "replace")
        local limit = -1
        if count ~= nil and count ~= None then
            limit = index_of(count)
            if type(limit) ~= "number" then limit = -1 end
        end
        if limit == 0 then return s end
        if #old == 0 then
            local out = { }
            local n = #s
            local done = 0
            for i = 1, n do
                if limit < 0 or done < limit then
                    out[#out + 1] = new
                    done = done + 1
                end
                out[#out + 1] = ssub(s, i, i)
            end
            if limit < 0 or done < limit then out[#out + 1] = new end
            return tconcat(out)
        end
        local out = {}
        local i = 1
        local done = 0
        while true do
            if limit >= 0 and done >= limit then break end
            local j = sfind(s, old, i, true)
            if not j then break end
            out[#out + 1] = ssub(s, i, j - 1)
            out[#out + 1] = new
            i = j + #old
            done = done + 1
        end
        out[#out + 1] = ssub(s, i)
        return tconcat(out)
    end

    M.upper = function(s) return supper(sv(s)) end
    M.lower = function(s) return slower(sv(s)) end
    M.casefold = function(s) return (string.gsub(slower(sv(s)), "\223", "ss")) end
    M.swapcase = function(s)
        s = sv(s)
        return (sgsub(s, "[%a\170\181\186\192-\255]", function(c)
            local b = sbyte(c)
            if is_upper(b) then return slower(c) end
            if is_lower(b) then return supper(c) end
            return c
        end))
    end
    M.capitalize = function(s)
        s = sv(s)
        if s == "" then return s end
        local first = ssub(s, 1, 1)
        return (first == "\223" and "Ss" or supper(first)) .. slower(ssub(s, 2))
    end
    M.title = function(s)
        s = sv(s)
        local out = {}
        local prev = false
        for i = 1, #s do
            local b = sbyte(s, i)
            local c = schar(b)
            if is_alpha(b) then
                if prev then
                    c = slower(c)
                else
                    c = b == 223 and "Ss" or supper(c)
                end
                prev = true
            else
                prev = false
            end
            out[i] = c
        end
        return tconcat(out)
    end

    local function fill_char(f, method)
        if f == nil or f == None then return " " end
        f = arg_str(f, method)
        if #f ~= 1 then throw(Exc.TypeError, "The fill character must be exactly one character long") end
        return f
    end
    M.center = function(s, width, fillchar)
        s = sv(s)
        local w = index_of(width)
        local f = fill_char(fillchar, "center")
        local n = #s
        if w <= n then return s end
        local marg = w - n
        local left = floor(marg / 2) + (marg % 2 == 1 and w % 2 == 1 and 1 or 0)
        return srep(f, left) .. s .. srep(f, marg - left)
    end
    M.ljust = function(s, width, fillchar)
        s = sv(s)
        local w = index_of(width)
        local f = fill_char(fillchar, "ljust")
        if w <= #s then return s end
        return s .. srep(f, w - #s)
    end
    M.rjust = function(s, width, fillchar)
        s = sv(s)
        local w = index_of(width)
        local f = fill_char(fillchar, "rjust")
        if w <= #s then return s end
        return srep(f, w - #s) .. s
    end
    M.zfill = function(s, width)
        s = sv(s)
        local w = index_of(width)
        if w <= #s then return s end
        local sign = ssub(s, 1, 1)
        if sign == "+" or sign == "-" then
            return sign .. srep("0", w - #s) .. ssub(s, 2)
        end
        return srep("0", w - #s) .. s
    end
    M.expandtabs = function(s, tabsize)
        s = sv(s)
        local ts = 8
        if tabsize ~= nil and tabsize ~= None then ts = index_of(tabsize) end
        local out = {}
        local col = 0
        for i = 1, #s do
            local c = ssub(s, i, i)
            if c == "\t" then
                if ts > 0 then
                    local spaces = ts - col % ts
                    out[#out + 1] = srep(" ", spaces)
                    col = col + spaces
                end
            elseif c == "\n" or c == "\r" then
                out[#out + 1] = c
                col = 0
            else
                out[#out + 1] = c
                col = col + 1
            end
        end
        return tconcat(out)
    end
    M.partition = function(s, sep)
        s = sv(s)
        sep = arg_str(sep, "partition")
        if #sep == 0 then throw(Exc.ValueError, "empty separator") end
        local i = sfind(s, sep, 1, true)
        if not i then return tuple_of({ s, "", "" }) end
        return tuple_of({ ssub(s, 1, i - 1), sep, ssub(s, i + #sep) })
    end
    M.rpartition = function(s, sep)
        s = sv(s)
        sep = arg_str(sep, "rpartition")
        if #sep == 0 then throw(Exc.ValueError, "empty separator") end
        local i = str_rfind(s, sep)
        if i < 0 then return tuple_of({ "", "", s }) end
        return tuple_of({ ssub(s, 1, i), sep, ssub(s, i + #sep + 1) })
    end
    M.removeprefix = function(s, p)
        s = sv(s)
        p = arg_str(p, "removeprefix")
        if ssub(s, 1, #p) == p then return ssub(s, #p + 1) end
        return s
    end
    M.removesuffix = function(s, p)
        s = sv(s)
        p = arg_str(p, "removesuffix")
        if #p > 0 and ssub(s, -#p) == p then return ssub(s, 1, #s - #p) end
        return s
    end

    local function wide_char(s, i, n)
        local b = sbyte(s, i)
        if b < 0xC4 or b > 0xF4 then return nil end
        local size = b >= 0xF0 and 4 or b >= 0xE0 and 3 or 2
        if i + size - 1 > n then return nil end
        for k = i + 1, i + size - 1 do
            local c = sbyte(s, k)
            if c < 0x80 or c > 0xBF then return nil end
        end
        return size
    end

    local function all_chars(s, f, letters)
        s = sv(s)
        local n = #s
        if n == 0 then return false end
        local i = 1
        while i <= n do
            local wide = wide_char(s, i, n)
            if wide then
                if not letters then return false end
                i = i + wide
            else
                if not f(sbyte(s, i)) then return false end
                i = i + 1
            end
        end
        return true
    end
    local function is_alnum(b) return is_alpha(b) or is_numeric(b) end
    local function is_space(b) return WS[b] == true or b == 0x85 or b == 0xA0 end
    M.isalpha = function(s) return all_chars(s, is_alpha, true) end
    M.isdigit = function(s) return all_chars(s, is_digit) end
    M.isdecimal = function(s) return all_chars(s, is_decimal) end
    M.isnumeric = function(s) return all_chars(s, is_numeric) end
    M.isalnum = function(s) return all_chars(s, is_alnum, true) end
    M.isspace = function(s) return all_chars(s, is_space) end
    M.isascii = function(s)
        s = sv(s)
        for i = 1, #s do if sbyte(s, i) >= 128 then return false end end
        return true
    end
    M.isprintable = function(s)
        s = sv(s)
        for i = 1, #s do
            local b = sbyte(s, i)
            if b < 32 or b == 127 then return false end
        end
        return true
    end
    M.isupper = function(s)
        s = sv(s)
        local cased = false
        for i = 1, #s do
            local b = sbyte(s, i)
            if is_lower(b) then return false end
            if is_upper(b) then cased = true end
        end
        return cased
    end
    M.islower = function(s)
        s = sv(s)
        local cased = false
        for i = 1, #s do
            local b = sbyte(s, i)
            if is_upper(b) then return false end
            if is_lower(b) then cased = true end
        end
        return cased
    end
    M.istitle = function(s)
        s = sv(s)
        local cased, prev = false, false
        for i = 1, #s do
            local b = sbyte(s, i)
            if is_upper(b) then
                if prev then return false end
                prev = true
                cased = true
            elseif is_lower(b) then
                if not prev then return false end
                prev = true
                cased = true
            else
                prev = false
            end
        end
        return cased
    end
    M.isidentifier = function(s)
        s = sv(s)
        if s == "" then return false end
        local b = sbyte(s, 1)
        if not (is_alpha(b) or b == 95) then return false end
        for i = 2, #s do
            b = sbyte(s, i)
            if not (is_alpha(b) or is_decimal(b) or b == 95) then return false end
        end
        return true
    end

    local sformat = string.format

    local function codec(encoding)
        if encoding == nil or encoding == None then return "utf-8" end
        local name = slower(py.str(encoding))
        local e = sgsub(name, "[-_ ]", "")
        if e == "utf8" then return "utf-8" end
        if e == "latin1" or e == "latin" or e == "iso88591" or e == "l1" or e == "8859" or e == "cp819" then return "latin-1" end
        if e == "ascii" or e == "usascii" or e == "646" then return "ascii" end
        throw(Exc.LookupError, "unknown encoding: %s", py.str(encoding))
    end

    local function handler(errors)
        if errors == nil or errors == None then return "strict" end
        return py.str(errors)
    end

    local function char_at(s, i)
        local c = sbyte(s, i)
        if c >= 0xC4 then
            local n, cp = py.utf8_at(s, i)
            if n and cp >= 0x100 then return n, cp end
        end
        return 1, c
    end

    local function char_escape(cp)
        if cp < 0x100 then return sformat("\\x%02x", cp) end
        if cp < 0x10000 then return sformat("\\u%04x", cp) end
        return sformat("\\U%08x", cp)
    end

    local function utf8_bytes(cp)
        if cp < 0x80 then return schar(cp) end
        if cp < 0x800 then return schar(0xC0 + floor(cp / 64), 0x80 + cp % 64) end
        if cp < 0x10000 then return schar(0xE0 + floor(cp / 4096), 0x80 + floor(cp / 64) % 64, 0x80 + cp % 64) end
        return schar(0xF0 + floor(cp / 262144), 0x80 + floor(cp / 4096) % 64, 0x80 + floor(cp / 64) % 64, 0x80 + cp % 64)
    end

    function py.encode_str(s, encoding, errors)
        local enc = codec(encoding)
        if not sfind(s, "[\128-\255]") then return s end
        local limit = enc == "ascii" and 0x80 or enc == "latin-1" and 0x100 or nil
        local out, i, pos, n = {}, 1, 0, #s
        while i <= n do
            local size, cp = char_at(s, i)
            if not limit then
                out[#out + 1] = cp >= 0x100 and ssub(s, i, i + size - 1) or utf8_bytes(cp)
            elseif cp < limit then
                out[#out + 1] = schar(cp)
            else
                local how = handler(errors)
                local j, last, count = i + size, pos, 1
                while how == "strict" and j <= n do
                    local s2, c2 = char_at(s, j)
                    if c2 < limit then break end
                    j, last, count = j + s2, last + 1, count + 1
                end
                if how == "strict" then
                    local what = count == 1 and sformat("character '%s' in position %d", char_escape(cp), pos)
                        or sformat("characters in position %d-%d", pos, last)
                    throw(Exc.UnicodeEncodeError, "'%s' codec can't encode %s: ordinal not in range(%d)", enc, what, limit)
                elseif how == "ignore" then
                    out[#out + 1] = ""
                elseif how == "replace" then
                    out[#out + 1] = "?"
                elseif how == "backslashreplace" then
                    out[#out + 1] = char_escape(cp)
                elseif how == "xmlcharrefreplace" then
                    out[#out + 1] = "&#" .. cp .. ";"
                else
                    throw(Exc.LookupError, "unknown error handler name '%s'", how)
                end
            end
            i, pos = i + size, pos + 1
        end
        return tconcat(out)
    end

    local function utf8_check(s, i)
        local c = sbyte(s, i)
        local need, cp, low, high
        if c >= 0xC2 and c <= 0xDF then need, cp = 1, c - 0xC0
        elseif c >= 0xE0 and c <= 0xEF then need, cp = 2, c - 0xE0
        elseif c >= 0xF0 and c <= 0xF4 then need, cp = 3, c - 0xF0
        else return 1, nil, "invalid start byte" end
        low, high = 0x80, 0xBF
        if c == 0xE0 then low = 0xA0 elseif c == 0xED then high = 0x9F elseif c == 0xF0 then low = 0x90 elseif c == 0xF4 then high = 0x8F end
        for k = 1, need do
            local d = sbyte(s, i + k)
            if d == nil then return k, nil, "unexpected end of data" end
            if d < low or d > high then return k, nil, "invalid continuation byte" end
            low, high = 0x80, 0xBF
            cp = cp * 64 + (d - 0x80)
        end
        return need + 1, cp
    end

    function py.decode_bytes(s, encoding, errors)
        local enc = codec(encoding)
        if enc == "latin-1" or not sfind(s, "[\128-\255]") then return s end
        local out, i, n = {}, 1, #s
        while i <= n do
            local c = sbyte(s, i)
            local size, cp, why = 1, c, nil
            if c >= 0x80 then
                if enc == "ascii" then
                    why = "ordinal not in range(128)"
                else
                    size, cp, why = utf8_check(s, i)
                end
            end
            if not why then
                out[#out + 1] = cp >= 0x100 and ssub(s, i, i + size - 1) or schar(cp)
            else
                local how = handler(errors)
                if how == "strict" then
                    local what = size == 1 and sformat("byte 0x%02x in position %d", c, i - 1)
                        or sformat("bytes in position %d-%d", i - 1, i + size - 2)
                    throw(Exc.UnicodeDecodeError, "'%s' codec can't decode %s: %s", enc, what, why)
                elseif how == "ignore" then
                    out[#out + 1] = ""
                elseif how == "replace" then
                    out[#out + 1] = "\239\191\189"
                elseif how == "backslashreplace" then
                    local parts = {}
                    for k = i, i + size - 1 do parts[#parts + 1] = sformat("\\x%02x", sbyte(s, k)) end
                    out[#out + 1] = tconcat(parts)
                else
                    throw(Exc.LookupError, "unknown error handler name '%s'", how)
                end
            end
            i = i + size
        end
        return tconcat(out)
    end

    M.encode = function(s, encoding, errors)
        return py.bytes_of(py.encode_str(sv(s), encoding, errors))
    end
    M.format = function(s, ...)
        s = sv(s)
        local kw = py.R.kw
        py.R.kw = nil
        local kwargs = nil
        if kw then
            kwargs = py.dict_new()
            for i = 1, #kw[0] do py.dict_set(kwargs, kw[0][i], kw[kw[0][i]]) end
        end
        return py.str_format(s, { ... }, kwargs)
    end
    M.format_map = function(s, mapping)
        return py.str_format(sv(s), {}, mapping)
    end
    M.translate = function(s, tbl)
        s = sv(s)
        local out = {}
        for i = 1, #s do
            local b = sbyte(s, i)
            local ok, v = pcall(py.getitem, tbl, b)
            if ok then
                if v == None then
                    v = ""
                elseif type(v) == "number" then
                    v = py.chr(v)
                elseif type(v) ~= "string" then
                    throw(Exc.TypeError, "character mapping must return integer, None or str")
                end
                out[i] = v
            else
                if not py.isinstance(v, Exc.LookupError) then error(v, 0) end
                out[i] = schar(b)
            end
        end
        return tconcat(out)
    end
    local maketrans = function(x, y, z)
        local d = py.dict_new()
        if y == nil then
            if getmetatable(x) ~= DictType then throw(Exc.TypeError, "if you give only one argument to maketrans it must be a dict") end
            for k, v in py.dict_iter_kv(x) do
                if type(k) == "string" then
                    if #k ~= 1 then throw(Exc.ValueError, "string keys in translate table must be of length 1") end
                    k = sbyte(k)
                end
                py.dict_set(d, k, v)
            end
            return d
        end
        x, y = sv(x), sv(y)
        if #x ~= #y then throw(Exc.ValueError, "the first two maketrans arguments must have equal length") end
        for i = 1, #x do py.dict_set(d, sbyte(x, i), sbyte(y, i)) end
        if z ~= nil then
            z = sv(z)
            for i = 1, #z do py.dict_set(d, sbyte(z, i), None) end
        end
        return d
    end

    local meta = {
        find = { args = { "self", "sub", "start", "end" }, ndefaults = 2 },
        rfind = { args = { "self", "sub", "start", "end" }, ndefaults = 2 },
        index = { args = { "self", "sub", "start", "end" }, ndefaults = 2 },
        rindex = { args = { "self", "sub", "start", "end" }, ndefaults = 2 },
        count = { args = { "self", "sub", "start", "end" }, ndefaults = 2 },
        startswith = { args = { "self", "prefix", "start", "end" }, ndefaults = 2 },
        endswith = { args = { "self", "suffix", "start", "end" }, ndefaults = 2 },
        split = { args = { "self", "sep", "maxsplit" }, ndefaults = 2 },
        rsplit = { args = { "self", "sep", "maxsplit" }, ndefaults = 2 },
        splitlines = { args = { "self", "keepends" }, ndefaults = 1 },
        replace = { args = { "self", "old", "new", "count" }, ndefaults = 1 },
        strip = { args = { "self", "chars" }, ndefaults = 1 },
        lstrip = { args = { "self", "chars" }, ndefaults = 1 },
        rstrip = { args = { "self", "chars" }, ndefaults = 1 },
        center = { args = { "self", "width", "fillchar" }, ndefaults = 1 },
        ljust = { args = { "self", "width", "fillchar" }, ndefaults = 1 },
        rjust = { args = { "self", "width", "fillchar" }, ndefaults = 1 },
        expandtabs = { args = { "self", "tabsize" }, ndefaults = 1 },
        encode = { args = { "self", "encoding", "errors" }, ndefaults = 2 },
        format = { args = { "self" }, vararg = "args", kwarg = "kwargs" },
    }
    for name, f in pairs(M) do
        def(StrType, name, f, meta[name] or { args = { "self" } })
    end
    def(StrType, "maketrans", py.make_staticmethod(py.builtin("maketrans", maketrans)))

    py.str_method = function(name) return M[name] end

    def(StrType, "__len__", function(s) return #sv(s) end)
    def(StrType, "__contains__", function(s, x)
        s = sv(s)
        if type(x) ~= "string" then throw(Exc.TypeError, "'in <string>' requires string as left operand, not %s", type_name(x)) end
        return sfind(s, x, 1, true) ~= nil
    end)
    def(StrType, "__getitem__", function(s, i) return py.getitem(sv(s), i) end)
    def(StrType, "__iter__", function(s) return py.getiter(sv(s)) end)
    def(StrType, "__add__", function(a, b)
        a = sv(a)
        if type(b) ~= "string" then
            if type(b) == "table" and getmetatable(b) and rawget(getmetatable(b), FLAGS) and getmetatable(b)[FLAGS].base == "str" then
                return a .. b[1]
            end
            return NotImplemented
        end
        return a .. b
    end)
    def(StrType, "__mul__", function(s, k)
        s = sv(s)
        local n = py.intval(k)
        if n == nil then return NotImplemented end
        if type(n) ~= "number" then
            if py.big.is_neg(n) then return "" end
            throw(Exc.OverflowError, "cannot fit 'int' into an index-sized integer")
        end
        if n <= 0 then return "" end
        if #s * n > 100000000 then throw(Exc.MemoryError) end
        return srep(s, n)
    end)
    def(StrType, "__rmul__", function(s, k) return StrType[1].__mul__(s, k) end)
    def(StrType, "__mod__", function(s, v) return py.percent_format(sv(s), v) end)
    def(StrType, "__rmod__", function() return NotImplemented end)
    def(StrType, "__eq__", function(a, b)
        a = sv(a)
        if type(b) == "table" and getmetatable(b) and rawget(getmetatable(b), FLAGS) and getmetatable(b)[FLAGS].base == "str" then b = b[1] end
        if type(b) ~= "string" then return NotImplemented end
        return a == b
    end)
    def(StrType, "__ne__", function(a, b)
        a = sv(a)
        if type(b) == "table" and getmetatable(b) and rawget(getmetatable(b), FLAGS) and getmetatable(b)[FLAGS].base == "str" then b = b[1] end
        if type(b) ~= "string" then return NotImplemented end
        return a ~= b
    end)
    for _, pair in ipairs({
        { "__lt__", function(a, b) return a < b end }, { "__le__", function(a, b) return a <= b end },
        { "__gt__", function(a, b) return a > b end }, { "__ge__", function(a, b) return a >= b end },
    }) do
        local cmp = pair[2]
        def(StrType, pair[1], function(a, b)
            a = sv(a)
            if type(b) == "table" and getmetatable(b) and rawget(getmetatable(b), FLAGS) and getmetatable(b)[FLAGS].base == "str" then b = b[1] end
            if type(b) ~= "string" then return NotImplemented end
            return cmp(a, b)
        end)
    end
    def(StrType, "__hash__", function(s) return py.str_hash(sv(s)) end)
    def(StrType, "__repr__", function(s) return py.str_repr(sv(s)) end)
    def(StrType, "__str__", function(s)
        if type(s) == "string" then return s end
        return s[1]
    end)
    def(StrType, "__new__", function(cls, x, encoding, errors)
        local s
        if x == nil then
            s = ""
        elseif (encoding ~= nil and encoding ~= None or errors ~= nil and errors ~= None) and py.bval(x) then
            s = py.decode_bytes(py.bval(x), encoding, errors)
        else
            s = py.str(x)
        end
        if cls == StrType then return s end
        return setmetatable({ s }, cls)
    end, { args = { "cls", "object", "encoding", "errors" }, ndefaults = 3, static = true })
    def(StrType, "__getnewargs__", function(s) return tuple_of({ sv(s) }) end)
    def(StrType, "__class_getitem__", py.class_getitem)

end
