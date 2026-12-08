-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Strings and characters for Rust programs. Strings are UTF-8 Lua strings and indexes are byte offsets, as in
Rust; a `char` is the string of its one character.

@local
]]

return function(rt, priv)
    local floor = math.floor
    local sbyte, schar, ssub, srep = string.byte, string.char, string.sub, string.rep
    local concat = table.concat
    local panic = priv.panic

    local function lead_len(c)
        if c < 0x80 then return 1 elseif c >= 0xF0 then return 4 elseif c >= 0xE0 then return 3 elseif c >= 0xC0 then return 2 end
        return 1
    end

    local function ord(ch)
        local c = sbyte(ch, 1)
        if c == nil then return 0 end
        if c < 0x80 then return c end
        local n = #ch
        if c >= 0xF0 and n >= 4 then
            return (c % 8) * 262144 + (sbyte(ch, 2) % 64) * 4096 + (sbyte(ch, 3) % 64) * 64 + sbyte(ch, 4) % 64
        elseif c >= 0xE0 and n >= 3 then
            return (c % 16) * 4096 + (sbyte(ch, 2) % 64) * 64 + sbyte(ch, 3) % 64
        elseif n >= 2 then
            return (c % 32) * 64 + sbyte(ch, 2) % 64
        end
        return c
    end

    local function chr(cp)
        if cp < 0x80 then return schar(cp) end
        if cp < 0x800 then return schar(0xC0 + floor(cp / 64), 0x80 + cp % 64) end
        if cp < 0x10000 then return schar(0xE0 + floor(cp / 4096), 0x80 + floor(cp / 64) % 64, 0x80 + cp % 64) end
        return schar(0xF0 + floor(cp / 262144), 0x80 + floor(cp / 4096) % 64, 0x80 + floor(cp / 64) % 64, 0x80 + cp % 64)
    end
    rt.ord, rt.chr = ord, chr
    priv.ord, priv.chr = ord, chr

    local function chars(s)
        local out, n, i, len = {}, 0, 1, #s
        if not s:find("[\128-\255]") then
            for j = 1, len do out[j] = ssub(s, j, j) end
            out.n = len
            return out
        end
        while i <= len do
            local l = lead_len(sbyte(s, i))
            n = n + 1
            out[n] = ssub(s, i, i + l - 1)
            i = i + l
        end
        out.n = n
        return out
    end
    priv.chars = chars

    local function veciter(v) return { v = v, i = 0, j = v.n } end
    priv.veciter = veciter

    local function is_boundary(s, i)
        if i == 0 or i == #s then return true end
        if i < 0 or i > #s then return false end
        local c = sbyte(s, i + 1)
        return c < 0x80 or c >= 0xC0
    end

    local function char_at_byte(s, i)
        local start = i
        while start > 0 and not is_boundary(s, start) do start = start - 1 end
        local l = lead_len(sbyte(s, start + 1))
        return ssub(s, start + 1, start + l), start, start + l
    end

    local function check_boundary(s, i, which)
        which = which or "end"
        if i > #s then panic(("%s byte index %d is out of bounds for string of length %d"):format(which, i, #s)) end
        if not is_boundary(s, i) then
            local ch, a, b = char_at_byte(s, i)
            panic(("%s byte index %d is not a char boundary; it is inside %s (bytes %d..%d of string)"):format(which, i, rt.debug_char(ch), a, b))
        end
    end

    local WS = {
        [9] = true, [10] = true, [11] = true, [12] = true, [13] = true, [32] = true, [0x85] = true, [0xA0] = true,
        [0x1680] = true, [0x2028] = true, [0x2029] = true, [0x202F] = true, [0x205F] = true, [0x3000] = true,
    }
    for cp = 0x2000, 0x200A do WS[cp] = true end

    local function is_ws_cp(cp) return WS[cp] == true end

    local function is_upper_cp(cp)
        if cp < 128 then return cp >= 65 and cp <= 90 end
        if cp >= 0xC0 and cp <= 0xDE then return cp ~= 0xD7 end
        if cp >= 0x100 and cp <= 0x17F then
            if (cp >= 0x139 and cp <= 0x148) or (cp >= 0x179 and cp <= 0x17E) then return cp % 2 == 1 end
            if cp == 0x138 or cp == 0x149 or cp == 0x17F then return false end
            if cp == 0x178 then return true end
            return cp % 2 == 0
        end
        if cp >= 0x391 and cp <= 0x3A9 then return cp ~= 0x3A2 end
        if cp >= 0x400 and cp <= 0x42F then return true end
        return false
    end

    local function is_lower_cp(cp)
        if cp < 128 then return cp >= 97 and cp <= 122 end
        if cp == 0xAA or cp == 0xB5 or cp == 0xBA then return true end
        if cp >= 0xDF and cp <= 0xFF then return cp ~= 0xF7 end
        if cp >= 0x100 and cp <= 0x17F then return not is_upper_cp(cp) end
        if cp >= 0x3AC and cp <= 0x3CE then return true end
        if cp >= 0x430 and cp <= 0x45F then return true end
        return false
    end

    local function is_alpha_cp(cp)
        if cp < 128 then return (cp >= 65 and cp <= 90) or (cp >= 97 and cp <= 122) end
        if cp == 0xAA or cp == 0xB5 or cp == 0xBA then return true end
        if cp >= 0xC0 and cp <= 0x24F then return cp ~= 0xD7 and cp ~= 0xF7 end
        if cp >= 0x370 and cp <= 0x3FF then return cp ~= 0x375 and cp ~= 0x37E and cp ~= 0x384 and cp ~= 0x385 and cp ~= 0x387 end
        if cp >= 0x400 and cp <= 0x52F then return cp < 0x482 or cp > 0x489 end
        if cp >= 0x5D0 and cp <= 0x5EA then return true end
        if cp >= 0x620 and cp <= 0x64A then return true end
        if cp >= 0x3040 and cp <= 0x30FF then return cp ~= 0x30FB end
        if cp >= 0x4E00 and cp <= 0x9FFF then return true end
        if cp >= 0xAC00 and cp <= 0xD7A3 then return true end
        return false
    end

    local function is_numeric_cp(cp)
        if cp < 128 then return cp >= 48 and cp <= 57 end
        if cp == 0xB2 or cp == 0xB3 or cp == 0xB9 or (cp >= 0xBC and cp <= 0xBE) then return true end
        if cp >= 0x660 and cp <= 0x669 then return true end
        if cp >= 0x2070 and cp <= 0x2079 and cp ~= 0x2071 and cp ~= 0x2072 and cp ~= 0x2073 then return true end
        if cp >= 0x2080 and cp <= 0x2089 then return true end
        if cp >= 0x2150 and cp <= 0x2189 then return true end
        if cp >= 0x2460 and cp <= 0x249B then return true end
        if cp >= 0xFF10 and cp <= 0xFF19 then return true end
        return false
    end

    local function upper_cp(cp)
        if cp >= 97 and cp <= 122 then return cp - 32 end
        if cp < 128 then return cp end
        if cp >= 0xE0 and cp <= 0xFE and cp ~= 0xF7 then return cp - 32 end
        if cp == 0xFF then return 0x178 end
        if cp == 0xB5 then return 0x39C end
        if cp >= 0x100 and cp <= 0x17F and is_lower_cp(cp) and cp ~= 0x138 and cp ~= 0x149 then
            if cp == 0x17F then return 83 end
            return cp - 1
        end
        if cp >= 0x3B1 and cp <= 0x3C9 then
            if cp == 0x3C2 then return 0x3A3 end
            return cp - 32
        end
        if cp >= 0x430 and cp <= 0x44F then return cp - 32 end
        if cp >= 0x450 and cp <= 0x45F then return cp - 80 end
        return cp
    end

    local function lower_cp(cp)
        if cp >= 65 and cp <= 90 then return cp + 32 end
        if cp < 128 then return cp end
        if cp >= 0xC0 and cp <= 0xDE and cp ~= 0xD7 then return cp + 32 end
        if cp == 0x178 then return 0xFF end
        if cp >= 0x100 and cp <= 0x17F and is_upper_cp(cp) then return cp + 1 end
        if cp >= 0x391 and cp <= 0x3A9 and cp ~= 0x3A2 then return cp + 32 end
        if cp >= 0x410 and cp <= 0x42F then return cp + 32 end
        if cp >= 0x400 and cp <= 0x40F then return cp + 80 end
        return cp
    end

    local function upper_char(ch)
        local cp = ord(ch)
        if cp == 0xDF then return "SS" end
        return chr(upper_cp(cp))
    end

    local function lower_char(ch) return chr(lower_cp(ord(ch))) end

    function rt.char_is_alphabetic(c) return is_alpha_cp(ord(c)) end
    function rt.char_is_numeric(c) return is_numeric_cp(ord(c)) end
    function rt.char_is_alphanumeric(c)
        local cp = ord(c)
        return is_alpha_cp(cp) or is_numeric_cp(cp)
    end
    function rt.char_is_whitespace(c) return is_ws_cp(ord(c)) end
    function rt.char_is_uppercase(c) return is_upper_cp(ord(c)) end
    function rt.char_is_lowercase(c) return is_lower_cp(ord(c)) end
    function rt.char_is_control(c)
        local cp = ord(c)
        return cp < 32 or (cp >= 127 and cp < 160)
    end
    function rt.char_is_ascii(c) return sbyte(c, 1) < 128 end

    function rt.char_is_ascii_alphabetic(c)
        local b = sbyte(c, 1)
        return #c == 1 and ((b >= 65 and b <= 90) or (b >= 97 and b <= 122))
    end
    function rt.char_is_ascii_uppercase(c)
        local b = sbyte(c, 1)
        return #c == 1 and b >= 65 and b <= 90
    end
    function rt.char_is_ascii_lowercase(c)
        local b = sbyte(c, 1)
        return #c == 1 and b >= 97 and b <= 122
    end
    function rt.char_is_ascii_alphanumeric(c)
        local b = sbyte(c, 1)
        return #c == 1 and ((b >= 65 and b <= 90) or (b >= 97 and b <= 122) or (b >= 48 and b <= 57))
    end
    function rt.char_is_ascii_whitespace(c)
        local b = sbyte(c, 1)
        return #c == 1 and (b == 32 or b == 9 or b == 10 or b == 12 or b == 13)
    end
    function rt.char_is_ascii_control(c)
        local b = sbyte(c, 1)
        return #c == 1 and (b < 32 or b == 127)
    end
    function rt.char_is_ascii_digit(c)
        local b = sbyte(c, 1)
        return #c == 1 and b >= 48 and b <= 57
    end
    function rt.char_is_ascii_hexdigit(c)
        local b = sbyte(c, 1)
        return #c == 1 and ((b >= 48 and b <= 57) or (b >= 65 and b <= 70) or (b >= 97 and b <= 102))
    end
    function rt.char_is_ascii_punctuation(c)
        local b = sbyte(c, 1)
        return #c == 1 and ((b >= 33 and b <= 47) or (b >= 58 and b <= 64) or (b >= 91 and b <= 96) or (b >= 123 and b <= 126))
    end
    function rt.char_is_ascii_graphic(c)
        local b = sbyte(c, 1)
        return #c == 1 and b >= 33 and b <= 126
    end

    local function to_digit(c, radix)
        if radix > 36 then panic("to_digit: radix is too high (maximum 36)") end
        if #c ~= 1 then return nil end
        local b = sbyte(c, 1)
        local d
        if b >= 48 and b <= 57 then d = b - 48
        elseif b >= 97 and b <= 122 then d = b - 87
        elseif b >= 65 and b <= 90 then d = b - 55
        else return nil end
        if d < radix then return d end
        return nil
    end

    function rt.char_is_digit(c, radix) return to_digit(c, radix) ~= nil end
    function rt.char_to_digit(c, radix) return to_digit(c, radix) end

    function rt.char_to_uppercase(c) return veciter(chars(upper_char(c))) end
    function rt.char_to_lowercase(c) return veciter(chars(lower_char(c))) end

    function rt.char_to_ascii_uppercase(c)
        local b = sbyte(c, 1)
        if #c == 1 and b >= 97 and b <= 122 then return schar(b - 32) end
        return c
    end

    function rt.char_to_ascii_lowercase(c)
        local b = sbyte(c, 1)
        if #c == 1 and b >= 65 and b <= 90 then return schar(b + 32) end
        return c
    end

    function rt.char_eq_ignore_ascii_case(a, b) return rt.char_to_ascii_lowercase(a) == rt.char_to_ascii_lowercase(b) end
    function rt.char_len_utf8(c) return #c end

    function rt.char_from_u32(i)
        if i < 0 or i > 0x10FFFF or (i >= 0xD800 and i <= 0xDFFF) or i ~= floor(i) then return nil end
        return chr(i)
    end

    function rt.char_from_digit(num, radix)
        if radix > 36 then panic("from_digit: radix is too high (maximum 36)") end
        if num >= radix or num < 0 then return nil end
        if num < 10 then return schar(48 + num) end
        return schar(87 + num)
    end

    function rt.char_from_byte(b) return chr(b) end
    function rt.char_to_u32(c) return ord(c) end

    function rt.parse_char(s)
        if s ~= "" and #s == lead_len(sbyte(s, 1)) then return { tag = 0, s } end
        return { tag = 1, {} }
    end

    function rt.parse_bool(s)
        if s == "true" then return { tag = 0, true } elseif s == "false" then return { tag = 0, false } end
        return { tag = 1, {} }
    end

    function rt.matcher_char(c) return { k = 1, s = c } end
    function rt.matcher_str(s) return { k = 2, s = s } end
    function rt.matcher_fn(f) return { k = 4, f = f } end

    function rt.matcher_chars(arr)
        local t, o = arr.t or arr, arr.t and arr.o or 0
        local set = {}
        for i = 1, arr.n do set[t[o + i]] = true end
        return { k = 3, set = set }
    end

    local function char_matches(m, ch)
        if m.k == 3 then return m.set[ch] == true end
        return m.f(ch) and true or false
    end

    local function find_from(s, m, init)
        local k = m.k
        if k <= 2 then
            if m.s == "" then
                if init > #s + 1 then return nil end
                return init, init - 1
            end
            return s:find(m.s, init, true)
        end
        local i, len = init, #s
        while i <= len do
            local l = lead_len(sbyte(s, i))
            if char_matches(m, ssub(s, i, i + l - 1)) then return i, i + l - 1 end
            i = i + l
        end
        return nil
    end

    local function all_matches(s, m)
        local starts, stops, n = {}, {}, 0
        local init, len = 1, #s
        while init <= len + 1 do
            local a, b = find_from(s, m, init)
            if not a then break end
            n = n + 1
            starts[n], stops[n] = a, b
            if b >= a then
                init = b + 1
            else
                if a > len then break end
                init = a + lead_len(sbyte(s, a))
            end
        end
        return starts, stops, n
    end

    local function vec_of(list, n)
        list.n = n
        return list
    end

    function rt.str_split(s, m, limit, inclusive, terminator)
        local starts, stops, count = all_matches(s, m)
        local out, n, start = {}, 0, 1
        for i = 1, count do
            if limit > 0 and n == limit - 1 then break end
            n = n + 1
            out[n] = ssub(s, start, inclusive and stops[i] or starts[i] - 1)
            start = stops[i] + 1
        end
        n = n + 1
        out[n] = ssub(s, start)
        if (terminator or inclusive) and out[n] == "" then
            out[n] = nil
            n = n - 1
        end
        return veciter(vec_of(out, n))
    end

    function rt.str_rsplit(s, m, limit)
        local starts, stops, count = all_matches(s, m)
        local out, n, stop = {}, 0, #s
        for i = count, 1, -1 do
            if limit > 0 and n == limit - 1 then break end
            n = n + 1
            out[n] = ssub(s, stops[i] + 1, stop)
            stop = starts[i] - 1
        end
        n = n + 1
        out[n] = ssub(s, 1, stop)
        return veciter(vec_of(out, n))
    end

    function rt.str_split_once(s, m, last)
        local starts, stops, count = all_matches(s, m)
        if count == 0 then return nil end
        local i = last and count or 1
        return { ssub(s, 1, starts[i] - 1), ssub(s, stops[i] + 1) }
    end

    function rt.str_find(s, m, last)
        if not last then
            local a = find_from(s, m, 1)
            if a then return a - 1 end
            return nil
        end
        local starts, _, count = all_matches(s, m)
        if count == 0 then return nil end
        return starts[count] - 1
    end

    function rt.str_starts_with(s, m)
        if m.k <= 2 then return ssub(s, 1, #m.s) == m.s end
        if s == "" then return false end
        local l = lead_len(sbyte(s, 1))
        return char_matches(m, ssub(s, 1, l))
    end

    function rt.str_ends_with(s, m)
        if m.k <= 2 then return m.s == "" or ssub(s, -#m.s) == m.s end
        if s == "" then return false end
        local i = #s
        while i > 1 and not is_boundary(s, i - 1) do i = i - 1 end
        return char_matches(m, ssub(s, i))
    end

    function rt.str_matches(s, m)
        local starts, stops, count = all_matches(s, m)
        local out = {}
        for i = 1, count do out[i] = ssub(s, starts[i], stops[i]) end
        return veciter(vec_of(out, count))
    end

    function rt.str_match_indices(s, m)
        local starts, stops, count = all_matches(s, m)
        local out = {}
        for i = 1, count do out[i] = { starts[i] - 1, ssub(s, starts[i], stops[i]) } end
        return veciter(vec_of(out, count))
    end

    function rt.str_replace(s, m, to, count)
        if m.k == 2 and m.s ~= "" and count == 0 and not s:find(m.s, 1, true) then return s end
        local starts, stops, n = all_matches(s, m)
        local out, start, done = {}, 1, 0
        for i = 1, n do
            if count > 0 and done == count then break end
            out[#out + 1] = ssub(s, start, starts[i] - 1)
            out[#out + 1] = to
            start = stops[i] + 1
            done = done + 1
        end
        out[#out + 1] = ssub(s, start)
        return concat(out)
    end

    local function is_ws_at(s, i)
        local c = sbyte(s, i)
        if c < 128 then return WS[c] == true, 1 end
        local l = lead_len(c)
        return is_ws_cp(ord(ssub(s, i, i + l - 1))), l
    end

    local function trim_start(s)
        local i, len = 1, #s
        while i <= len do
            local ws, l = is_ws_at(s, i)
            if not ws then break end
            i = i + l
        end
        return ssub(s, i)
    end

    local function trim_end(s)
        local j = #s
        while j >= 1 do
            local start = j
            while start > 1 and not is_boundary(s, start - 1) do start = start - 1 end
            local ws = is_ws_at(s, start)
            if not ws then break end
            j = start - 1
        end
        return ssub(s, 1, j)
    end

    function rt.str_trim(s) return trim_end(trim_start(s)) end
    rt.str_trim_start = trim_start
    rt.str_trim_end = trim_end

    function rt.str_trim_matches(s, m, start, stop)
        if m.k <= 2 and m.s == "" then return s end
        if start then
            while s ~= "" and rt.str_starts_with(s, m) do
                if m.k <= 2 then s = ssub(s, #m.s + 1) else s = ssub(s, lead_len(sbyte(s, 1)) + 1) end
            end
        end
        if stop then
            while s ~= "" and rt.str_ends_with(s, m) do
                if m.k <= 2 then
                    s = ssub(s, 1, #s - #m.s)
                else
                    local i = #s
                    while i > 1 and not is_boundary(s, i - 1) do i = i - 1 end
                    s = ssub(s, 1, i - 1)
                end
            end
        end
        return s
    end

    function rt.str_strip_prefix(s, m)
        if not rt.str_starts_with(s, m) then return nil end
        if m.k <= 2 then return ssub(s, #m.s + 1) end
        return ssub(s, lead_len(sbyte(s, 1)) + 1)
    end

    function rt.str_strip_suffix(s, m)
        if not rt.str_ends_with(s, m) then return nil end
        if m.k <= 2 then return ssub(s, 1, #s - #m.s) end
        local i = #s
        while i > 1 and not is_boundary(s, i - 1) do i = i - 1 end
        return ssub(s, 1, i - 1)
    end

    function rt.str_len(s) return #s end
    function rt.str_char_count(s) return priv.ulen(s) end
    function rt.str_chars(s) return veciter(chars(s)) end

    function rt.str_char_indices(s)
        local list, n, i, len = {}, 0, 1, #s
        while i <= len do
            local l = lead_len(sbyte(s, i))
            n = n + 1
            list[n] = { i - 1, ssub(s, i, i + l - 1) }
            i = i + l
        end
        return veciter(vec_of(list, n))
    end

    local function bytes_vec(s)
        local v = { n = #s }
        for i = 1, #s do v[i] = sbyte(s, i) end
        return v
    end

    function rt.str_bytes(s) return veciter(bytes_vec(s)) end
    function rt.str_bytes_vec(s) return bytes_vec(s) end
    function rt.str_as_bytes(s) return { t = bytes_vec(s), o = 0, n = #s } end

    local UNICODE_SPACES = "[\194\225\226\227][\128-\191]+"

    function rt.str_split_whitespace(s)
        if s:find("[\128-\255]") then
            s = s:gsub(UNICODE_SPACES, function(ch)
                if is_ws_cp(ord(ch)) then return " " end
                return ch
            end)
        end
        local out, n = {}, 0
        for w in s:gmatch("%S+") do
            n = n + 1
            out[n] = w
        end
        return veciter(vec_of(out, n))
    end

    function rt.str_lines(s)
        local out, n, start, len = {}, 0, 1, #s
        while start <= len do
            local nl = s:find("\n", start, true)
            local line
            if nl then
                line = ssub(s, start, nl - 1)
                start = nl + 1
            else
                line = ssub(s, start)
                start = len + 1
            end
            if sbyte(line, -1) == 13 then line = ssub(line, 1, -2) end
            n = n + 1
            out[n] = line
        end
        return veciter(vec_of(out, n))
    end

    function rt.str_split_at(s, mid)
        check_boundary(s, mid)
        return { ssub(s, 1, mid), ssub(s, mid + 1) }
    end

    local function map_chars(s, f)
        if not s:find("[\128-\255]") then return nil end
        local out = chars(s)
        for i = 1, out.n do out[i] = f(out[i]) end
        return concat(out, "", 1, out.n)
    end

    function rt.str_to_uppercase(s) return map_chars(s, upper_char) or s:upper() end
    function rt.str_to_lowercase(s) return map_chars(s, lower_char) or s:lower() end

    local function ascii_lower(s) return (s:gsub("%u", string.lower)) end
    function rt.str_eq_ignore_ascii_case(a, b) return #a == #b and ascii_lower(a) == ascii_lower(b) end
    function rt.str_is_ascii(s) return not s:find("[\128-\255]") end

    function rt.str_repeat(s, n)
        if n == 0 then return "" end
        return srep(s, n)
    end

    local function bounds(r, len)
        local a = r.start or 0
        local b = r["end"]
        if b == nil then b = len elseif r.exhausted ~= nil or r.inclusive then b = b + 1 end
        return a, b
    end

    function rt.str_get(s, r)
        local a, b = bounds(r, #s)
        if a > b or b > #s or not is_boundary(s, a) or not is_boundary(s, b) then return nil end
        return ssub(s, a + 1, b)
    end

    function rt.str_is_char_boundary(s, i) return is_boundary(s, i) end

    function rt.str_index_range(s, r)
        local a, b = bounds(r, #s)
        if a > #s then panic(("start byte index %d is out of bounds for string of length %d"):format(a, #s)) end
        if b > #s then panic(("end byte index %d is out of bounds for string of length %d"):format(b, #s)) end
        if a > b then panic(("byte range starts at %d but ends at %d"):format(a, b)) end
        check_boundary(s, a, "start")
        check_boundary(s, b, "end")
        return ssub(s, a + 1, b)
    end

    function rt.str_escape_debug(s) return priv.escape(s, 34) end

    function rt.str_escape_default(s)
        return (s:gsub("[%c\"'\\\128-\255][\128-\191]*", function(ch)
            local c = sbyte(ch, 1)
            if c == 9 then return "\\t" elseif c == 10 then return "\\n" elseif c == 13 then return "\\r" end
            if c == 34 or c == 39 or c == 92 then return "\\" .. ch end
            return ("\\u{%x}"):format(ord(ch))
        end))
    end

    local function valid_utf8(s)
        local i, len = 1, #s
        while i <= len do
            local c = sbyte(s, i)
            local l
            if c < 0x80 then l = 1
            elseif c >= 0xC2 and c <= 0xDF then l = 2
            elseif c >= 0xE0 and c <= 0xEF then l = 3
            elseif c >= 0xF0 and c <= 0xF4 then l = 4
            else return false, i - 1 end
            if i + l - 1 > len then return false, i - 1 end
            for k = i + 1, i + l - 1 do
                local cc = sbyte(s, k)
                if cc < 0x80 or cc > 0xBF then return false, i - 1 end
            end
            i = i + l
        end
        return true
    end

    local function bytes_to_string(v)
        local t, o = v.t or v, v.t and v.o or 0
        local parts = {}
        local i = 1
        while i <= v.n do
            local j = math.min(v.n, i + 4095)
            parts[#parts + 1] = schar(table.unpack(t, o + i, o + j))
            i = j + 1
        end
        return concat(parts)
    end

    function rt.str_from_utf8(v)
        local s = bytes_to_string(v)
        local ok, at = valid_utf8(s)
        if ok then return { tag = 0, s } end
        return { tag = 1, { valid_up_to = at } }
    end

    function rt.string_from_utf8(v)
        local s = bytes_to_string(v)
        if valid_utf8(s) then return { tag = 0, s } end
        return { tag = 1, { bytes = v } }
    end

    function rt.string_from_utf8_lossy(v)
        local s = bytes_to_string(v)
        if valid_utf8(s) then return s end
        local out, i, len = {}, 1, #s
        while i <= len do
            local ok = false
            local c = sbyte(s, i)
            local l = c < 0x80 and 1 or (c >= 0xC2 and c <= 0xDF) and 2 or (c >= 0xE0 and c <= 0xEF) and 3 or (c >= 0xF0 and c <= 0xF4) and 4 or 0
            if l > 0 and i + l - 1 <= len then
                ok = true
                for k = i + 1, i + l - 1 do
                    local cc = sbyte(s, k)
                    if cc < 0x80 or cc > 0xBF then ok = false end
                end
            end
            if ok then
                out[#out + 1] = ssub(s, i, i + l - 1)
                i = i + l
            else
                out[#out + 1] = "\239\191\189"
                i = i + 1
            end
        end
        return concat(out)
    end

    local function get(p) return p[1][p[2]] end
    local function set(p, v) p[1][p[2]] = v end

    function rt.string_push_str(p, s) set(p, get(p) .. s) end
    rt.string_push = rt.string_push_str
    function rt.string_clear(p) set(p, "") end

    local function last_char_start(s)
        local i = #s
        while i > 1 and not is_boundary(s, i - 1) do i = i - 1 end
        return i
    end

    function rt.str_pop(s)
        if s == "" then return s, nil end
        local i = last_char_start(s)
        return ssub(s, 1, i - 1), ssub(s, i)
    end

    function rt.string_pop(p)
        local s, ch = rt.str_pop(get(p))
        set(p, s)
        return ch
    end

    function rt.str_truncate(s, n)
        if n >= #s then return s end
        if not is_boundary(s, n) then panic("assertion failed: self.is_char_boundary(new_len)") end
        return ssub(s, 1, n)
    end

    function rt.string_truncate(p, n) set(p, rt.str_truncate(get(p), n)) end

    function rt.str_insert(s, idx, x)
        if idx > #s or not is_boundary(s, idx) then panic("assertion failed: self.is_char_boundary(idx)") end
        return ssub(s, 1, idx) .. x .. ssub(s, idx + 1)
    end

    function rt.string_insert(p, idx, x) set(p, rt.str_insert(get(p), idx, x)) end
    rt.string_insert_str = rt.string_insert

    function rt.str_remove(s, idx)
        if idx >= #s then panic("cannot remove a char from the end of a string") end
        if not is_boundary(s, idx) then panic("assertion failed: self.is_char_boundary(idx)") end
        local l = lead_len(sbyte(s, idx + 1))
        return ssub(s, 1, idx) .. ssub(s, idx + l + 1), ssub(s, idx + 1, idx + l)
    end

    function rt.string_remove(p, idx)
        local s, ch = rt.str_remove(get(p), idx)
        set(p, s)
        return ch
    end

    function rt.string_retain(p, f)
        local cs = chars(get(p))
        local out, n = {}, 0
        for i = 1, cs.n do
            if f(cs[i]) then
                n = n + 1
                out[n] = cs[i]
            end
        end
        set(p, concat(out, "", 1, n))
    end

    local function str_range(s, r)
        local a, b = bounds(r, #s)
        if b > #s then panic(("range end index %d out of range for slice of length %d"):format(b, #s)) end
        if a > b then panic(("slice index starts at %d but ends at %d"):format(a, b)) end
        check_boundary(s, a)
        check_boundary(s, b)
        return a, b
    end

    function rt.string_drain(p, r)
        local s = get(p)
        local a, b = str_range(s, r)
        set(p, ssub(s, 1, a) .. ssub(s, b + 1))
        return veciter(chars(ssub(s, a + 1, b)))
    end

    function rt.string_replace_range(p, r, with)
        local s = get(p)
        local a, b = str_range(s, r)
        set(p, ssub(s, 1, a) .. with .. ssub(s, b + 1))
    end

    function rt.string_split_off(p, at)
        local s = get(p)
        if at > #s then panic("assertion failed: self.is_char_boundary(at)") end
        check_boundary(s, at)
        set(p, ssub(s, 1, at))
        return ssub(s, at + 1)
    end

    function rt.slice_join_str(v, sep)
        local t, o = v.t or v, v.t and v.o or 0
        if o == 0 and t.n == v.n then return concat(t, sep, 1, v.n) end
        return concat(t, sep, o + 1, o + v.n)
    end

    function rt.slice_concat_str(v) return rt.slice_join_str(v, "") end
end
