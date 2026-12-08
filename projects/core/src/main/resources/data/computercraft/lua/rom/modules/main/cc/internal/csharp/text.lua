-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Strings for the C# runtime: System.String's methods (strings are Lua
strings, chars are numbers), culture-aware comparison as .NET's en-US culture
orders ASCII text, System.Char, StringBuilder and regular expressions.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local CS = require "cc.internal.csharp.rt"
local engine = require "cc.internal.managed.regex"

local type, setmetatable, rawequal, tostring = type, setmetatable, rawequal, tostring
local byte, char, sub, find, upper, lower, rep = string.byte, string.char, string.sub, string.find, string.upper, string.lower, string.rep
local concat, floor = table.concat, math.floor

local fail = CS.fail
local chr = CS.chr

local function npe() fail(CS.NullReferenceException) end

local function aoore(msg, param)
    local e = CS.newEx(CS.ArgumentOutOfRangeException, msg)
    e._param = param
    CS.throwAt(e, 4)
end

local ORDER = " _-,;:!?.'\"()[]{}@*/\\&#%`^+<=>|~$0123456789aAbBcCdDeEfFgGhHiIjJkKlLmMnNoOpPqQrRsStTuUvVwWxXyYzZ"
local primary, tertiary = {}, {}
do
    local w = 0
    local i = 1
    while i <= #ORDER do
        local c = byte(ORDER, i)
        if c >= 97 and c <= 122 then
            w = w + 1
            primary[c] = w
            primary[c - 32] = w
            tertiary[c] = 0
            tertiary[c - 32] = 1
            i = i + 2
        else
            w = w + 1
            primary[c] = w
            tertiary[c] = 0
            i = i + 1
        end
    end
    for c = 0, 31 do
        primary[c] = -(32 - c)
        tertiary[c] = 0
    end
    primary[127] = -33
    tertiary[127] = 0
    for c = 128, 255 do
        primary[c] = 1000 + c
        tertiary[c] = 0
    end
end

local function strcmp(a, b)
    if a == b then return 0 end
    if a == nil then return -1 end
    if b == nil then return 1 end
    local na, nb = #a, #b
    local n = na < nb and na or nb
    for i = 1, n do
        local x, y = byte(a, i), byte(b, i)
        if x ~= y then
            local px, py = primary[x], primary[y]
            if px ~= py then return px < py and -1 or 1 end
        end
    end
    if na ~= nb then return na < nb and -1 or 1 end
    for i = 1, n do
        local x, y = byte(a, i), byte(b, i)
        if x ~= y then
            local tx, ty = tertiary[x], tertiary[y]
            if tx ~= ty then return tx < ty and -1 or 1 end
        end
    end
    return 0
end
CS.strcmp = strcmp

local function strcmp_ignore(a, b)
    if a == b then return 0 end
    if a == nil then return -1 end
    if b == nil then return 1 end
    local na, nb = #a, #b
    local n = na < nb and na or nb
    for i = 1, n do
        local px, py = primary[byte(a, i)], primary[byte(b, i)]
        if px ~= py then return px < py and -1 or 1 end
    end
    if na ~= nb then return na < nb and -1 or 1 end
    return 0
end
CS.strcmpIgnore = strcmp_ignore

local function ordinal(a, b)
    if a == b then return 0 end
    if a == nil then return -1 end
    if b == nil then return 1 end
    local na, nb = #a, #b
    local n = na < nb and na or nb
    for i = 1, n do
        local x, y = byte(a, i), byte(b, i)
        if x ~= y then return x - y end
    end
    return na - nb
end

local function ordinal_ignore(a, b)
    if a == nil or b == nil then return ordinal(a, b) end
    return ordinal(upper(a), upper(b))
end

local function compare_with(a, b, mode)
    if mode == 4 then
        local r = ordinal(a, b)
        return r
    elseif mode == 5 then
        return ordinal_ignore(a, b)
    elseif mode == 1 or mode == 3 then
        return strcmp_ignore(a, b)
    end
    return strcmp(a, b)
end

local String = CS.class("System.String")
CS.String = String

local function is_space(c)
    return c == 32 or (c >= 9 and c <= 13) or c == 133 or c == 160
end

function String.rep(c, n)
    if n < 0 then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "count ('" .. n .. "') must be a non-negative value.")
        e._param = "count"
        e._value, e._hasValue = n, true
        CS.throwAt(e, 3)
    end
    return rep(chr(c), n)
end
function String.fromChars(a)
    if a == nil then return "" end
    local parts = {}
    for i = 0, a.n - 1 do parts[i + 1] = chr(a[i]) end
    return concat(parts)
end
function String.fromChars3(a, start, len)
    local parts = {}
    for i = start, start + len - 1 do parts[#parts + 1] = chr(a[i]) end
    return concat(parts)
end
function String.charAt(s, i)
    if s == nil then npe() end
    if type(i) == "table" then i = i:GetOffset(#s) end
    local c = byte(s, i + 1)
    if c == nil or i < 0 then fail(CS.IndexOutOfRangeException) end
    return c
end
function String.range(s, r)
    local a, b = r:bounds(#s)
    return sub(s, a + 1, b)
end
function String.Substring(s, start)
    if s == nil then npe() end
    if start < 0 then aoore("StartIndex cannot be less than zero.", "startIndex") end
    if start > #s then aoore("startIndex cannot be larger than length of string.", "startIndex") end
    return sub(s, start + 1)
end
function String.Substring2(s, start, len)
    if s == nil then npe() end
    if start < 0 then aoore("StartIndex cannot be less than zero.", "startIndex") end
    if len < 0 then aoore("Length cannot be less than zero.", "length") end
    if start > #s then aoore("startIndex cannot be larger than length of string.", "startIndex") end
    if start + len > #s then aoore("Index and length must refer to a location within the string.", "length") end
    return sub(s, start + 1, start + len)
end
function String.IndexOfChar(s, c)
    if s == nil then npe() end
    local i = find(s, chr(c), 1, true)
    return i and i - 1 or -1
end
function String.IndexOfChar2(s, c, start)
    if s == nil then npe() end
    if start < 0 or start > #s then aoore("Index was out of range. Must be non-negative and less than or equal to the size of the collection.", "startIndex") end
    local i = find(s, chr(c), start + 1, true)
    return i and i - 1 or -1
end
function String.IndexOf(s, t)
    if s == nil then npe() end
    if t == nil then fail(CS.ArgumentNullException, nil) end
    local i = find(s, t, 1, true)
    return i and i - 1 or -1
end
function String.IndexOf2(s, t, start)
    if s == nil then npe() end
    if start < 0 or start > #s then aoore("Index was out of range. Must be non-negative and less than or equal to the size of the collection.", "startIndex") end
    local i = find(s, t, start + 1, true)
    return i and i - 1 or -1
end
function String.IndexOfCmp(s, t, mode)
    if mode == 5 or mode == 1 or mode == 3 then
        local i = find(lower(s), lower(t), 1, true)
        return i and i - 1 or -1
    end
    return String.IndexOf(s, t)
end
function String.LastIndexOfChar(s, c)
    if s == nil then npe() end
    for i = #s, 1, -1 do
        if byte(s, i) == c then return i - 1 end
    end
    return -1
end
function String.LastIndexOf(s, t)
    if s == nil then npe() end
    if t == "" then return #s > 0 and #s - 1 or 0 end
    local last = -1
    local i = find(s, t, 1, true)
    while i do
        last = i - 1
        i = find(s, t, i + 1, true)
    end
    return last
end
function String.IndexOfAny(s, chars)
    for i = 1, #s do
        local c = byte(s, i)
        for j = 0, chars.n - 1 do
            if chars[j] == c then return i - 1 end
        end
    end
    return -1
end
function String.ContainsChar(s, c)
    if s == nil then npe() end
    return find(s, chr(c), 1, true) ~= nil
end
function String.Contains(s, t)
    if s == nil then npe() end
    if t == nil then
        local e = CS.newEx(CS.ArgumentNullException)
        e._param = "value"
        CS.throwAt(e, 3)
    end
    return find(s, t, 1, true) ~= nil
end
function String.ContainsCmp(s, t, mode)
    if mode == 5 or mode == 1 or mode == 3 then return find(lower(s), lower(t), 1, true) ~= nil end
    return String.Contains(s, t)
end
function String.StartsWith(s, t)
    if s == nil then npe() end
    return sub(s, 1, #t) == t
end
function String.StartsWithChar(s, c) return byte(s, 1) == c end
function String.StartsWithCmp(s, t, mode)
    if mode == 5 or mode == 1 or mode == 3 then return lower(sub(s, 1, #t)) == lower(t) end
    return String.StartsWith(s, t)
end
function String.EndsWith(s, t)
    if s == nil then npe() end
    return t == "" or sub(s, -#t) == t
end
function String.EndsWithChar(s, c) return byte(s, #s) == c end
function String.EndsWithCmp(s, t, mode)
    if mode == 5 or mode == 1 or mode == 3 then return t == "" or lower(sub(s, -#t)) == lower(t) end
    return String.EndsWith(s, t)
end
function String.ToUpper(s)
    if s == nil then npe() end
    return (s:gsub("%l", upper))
end
function String.ToLower(s)
    if s == nil then npe() end
    return (s:gsub("%u", lower))
end
local function trim_chars(s, chars, left, right)
    if s == nil then npe() end
    local test
    if chars == nil or chars.n == 0 then
        test = is_space
    else
        local set = {}
        for i = 0, chars.n - 1 do set[chars[i]] = true end
        test = function(c) return set[c] end
    end
    local i, j = 1, #s
    if left then while i <= j and test(byte(s, i)) do i = i + 1 end end
    if right then while j >= i and test(byte(s, j)) do j = j - 1 end end
    return sub(s, i, j)
end
function String.Trim(s) return trim_chars(s, nil, true, true) end
function String.TrimChars(s, chars) return trim_chars(s, chars, true, true) end
function String.TrimStart(s) return trim_chars(s, nil, true, false) end
function String.TrimStartChars(s, chars) return trim_chars(s, chars, true, false) end
function String.TrimEnd(s) return trim_chars(s, nil, false, true) end
function String.TrimEndChars(s, chars) return trim_chars(s, chars, false, true) end
function String.Replace(s, a, b)
    if s == nil then npe() end
    if a == nil then fail(CS.ArgumentNullException, nil) end
    if a == "" then fail(CS.ArgumentException, "String cannot be of zero length. (Parameter 'oldValue')") end
    b = b or ""
    local out = {}
    local pos = 1
    while true do
        local i, j = find(s, a, pos, true)
        if not i then break end
        out[#out + 1] = sub(s, pos, i - 1)
        out[#out + 1] = b
        pos = j + 1
    end
    if pos == 1 then return s end
    out[#out + 1] = sub(s, pos)
    return concat(out)
end
function String.ReplaceChar(s, a, b)
    if s == nil then npe() end
    local ca, cb = chr(a), chr(b)
    local out = s:gsub(ca:gsub("%W", "%%%0"), (cb:gsub("%%", "%%%%")))
    return out
end

local function split_core(s, is_sep_at, seplen, count, opts)
    if s == nil then npe() end
    opts = opts or 0
    local remove_empty = opts % 2 == 1
    local trim = floor(opts / 2) % 2 == 1
    local parts = {}
    if count == 0 then return parts end
    local start = 1
    local i = 1
    local n = #s
    local function add(piece)
        if trim then piece = String.Trim(piece) end
        if remove_empty and piece == "" then return end
        parts[#parts + 1] = piece
    end
    while i <= n do
        if count and #parts >= count - 1 then break end
        local len = is_sep_at(i)
        if len then
            add(sub(s, start, i - 1))
            i = i + len
            start = i
        else
            i = i + 1
        end
    end
    local last = sub(s, start)
    if trim then last = String.Trim(last) end
    if not (remove_empty and last == "") then parts[#parts + 1] = last end
    return parts
end

local function to_array(parts)
    local t = { n = #parts }
    for i = 1, #parts do t[i - 1] = parts[i] end
    return setmetatable(t, CS.arrayMt("System.String[]"))
end
String.toArray = to_array

local function char_sep(chars)
    if chars == nil or (type(chars) == "table" and chars.n == 0) then
        return nil
    end
    local set = {}
    if type(chars) == "number" then
        set[chars] = true
    else
        for i = 0, chars.n - 1 do set[chars[i]] = true end
    end
    return set
end
local function split_chars(s, chars, count, opts)
    local set = char_sep(chars)
    local test
    if set then
        test = function(i) return set[byte(s, i)] and 1 or nil end
    else
        test = function(i) return is_space(byte(s, i)) and 1 or nil end
    end
    return to_array(split_core(s, test, 1, count, opts))
end
function String.SplitChars(s, chars) return split_chars(s, chars, nil, 0) end
function String.SplitCharOpt(s, c, opts) return split_chars(s, c, nil, opts) end
function String.SplitCharCount(s, c, count) return split_chars(s, c, count, 0) end
function String.SplitCharsOpt(s, chars, opts) return split_chars(s, chars, nil, opts) end
local function split_strings(s, seps, opts)
    local list = {}
    if type(seps) == "string" then
        if seps ~= "" then list[1] = seps end
    elseif seps ~= nil then
        for i = 0, seps.n - 1 do
            if seps[i] ~= nil and seps[i] ~= "" then list[#list + 1] = seps[i] end
        end
    end
    if #list == 0 then
        if type(seps) == "string" then return to_array(split_core(s, function() return nil end, 0, nil, opts)) end
        return split_chars(s, nil, nil, opts)
    end
    local test = function(i)
        for _, sep in ipairs(list) do
            if sub(s, i, i + #sep - 1) == sep then return #sep end
        end
        return nil
    end
    return to_array(split_core(s, test, 0, nil, opts))
end
function String.SplitString(s, sep) return split_strings(s, sep, 0) end
function String.SplitStringOpt(s, sep, opts) return split_strings(s, sep, opts) end
function String.SplitStringsOpt(s, seps, opts) return split_strings(s, seps, opts) end

local function pad_check(w)
    if w < 0 then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "totalWidth ('" .. w .. "') must be a non-negative value.")
        e._param = "totalWidth"
        e._value, e._hasValue = w, true
        CS.throwAt(e, 4)
    end
end
function String.PadLeft(s, w)
    if s == nil then npe() end
    pad_check(w)
    if #s >= w then return s end
    return rep(" ", w - #s) .. s
end
function String.PadLeftChar(s, w, c)
    if s == nil then npe() end
    pad_check(w)
    if #s >= w then return s end
    return rep(chr(c), w - #s) .. s
end
function String.PadRight(s, w)
    if s == nil then npe() end
    pad_check(w)
    if #s >= w then return s end
    return s .. rep(" ", w - #s)
end
function String.PadRightChar(s, w, c)
    if s == nil then npe() end
    pad_check(w)
    if #s >= w then return s end
    return s .. rep(chr(c), w - #s)
end
function String.Insert(s, i, v)
    if s == nil then npe() end
    if i < 0 or i > #s then aoore("Index was out of range. Must be non-negative and less than or equal to the size of the collection.", "startIndex") end
    return sub(s, 1, i) .. v .. sub(s, i + 1)
end
function String.Remove(s, i)
    if s == nil then npe() end
    if i < 0 then aoore("StartIndex cannot be less than zero.", "startIndex") end
    if i > #s then aoore("startIndex cannot be larger than length of string.", "startIndex") end
    return sub(s, 1, i)
end
function String.Remove2(s, i, n)
    if s == nil then npe() end
    if i < 0 then aoore("StartIndex cannot be less than zero.", "startIndex") end
    if n < 0 then aoore("Count cannot be less than zero.", "count") end
    if i + n > #s then aoore("Index and count must refer to a location within the string.", "count") end
    return sub(s, 1, i) .. sub(s, i + n + 1)
end
function String.ToCharArray(s)
    if s == nil then npe() end
    local t = { n = #s }
    for i = 1, #s do t[i - 1] = byte(s, i) end
    return setmetatable(t, CS.arrayMt("System.Char[]"))
end
function String.CompareTo(a, b)
    if a == nil then npe() end
    return strcmp(a, b)
end
function String.Compare(a, b) return strcmp(a, b) end
function String.CompareIgnore(a, b, ic)
    if ic then return strcmp_ignore(a, b) end
    return strcmp(a, b)
end
function String.CompareCmp(a, b, mode) return compare_with(a, b, mode) end
function String.CompareOrdinal(a, b) return ordinal(a, b) end
function String.equalsCmp(a, b, mode)
    if a == nil then npe() end
    if mode == 5 or mode == 1 or mode == 3 then return b ~= nil and lower(a) == lower(b) end
    return a == b
end
function String.equals3(a, b, mode)
    if a == nil or b == nil then return a == b end
    return String.equalsCmp(a, b, mode)
end
function String.equalsObj(a, b)
    if a == nil then npe() end
    return a == b
end
function String.hash(s)
    local h = 5381
    for i = 1, #s do h = (h * 33 + byte(s, i)) % 4294967296 end
    return CS.signed(h)
end
function String.isNullOrEmpty(s) return s == nil or s == "" end
function String.isNullOrWhiteSpace(s)
    if s == nil then return true end
    for i = 1, #s do
        if not is_space(byte(s, i)) then return false end
    end
    return true
end
local function join_values(sep, items, n, kind)
    local parts = {}
    for i = 1, n do
        local v = items[i]
        if v == nil then
            parts[i] = ""
        elseif kind and kind ~= "" then
            parts[i] = CS.memberString(v, kind)
        else
            parts[i] = CS.str(v)
        end
    end
    return concat(parts, sep or "")
end
function String.join(sep, arr, kind)
    if arr == nil then fail(CS.ArgumentNullException, nil) end
    local items = {}
    for i = 0, arr.n - 1 do items[i + 1] = arr[i] end
    return join_values(sep, items, arr.n, kind)
end
function String.joinEnum(sep, src, kind)
    if src == nil then fail(CS.ArgumentNullException, nil) end
    local items, n = CS.toSeq(src)
    if kind and type(kind) == "string" and sub(kind, 1, 2) == "e:" then kind = nil end
    return join_values(sep, items, n, kind)
end
function String.concat(arr)
    local items = {}
    for i = 0, arr.n - 1 do items[i + 1] = arr[i] end
    return join_values("", items, arr.n)
end
function String.concatEnum(src, kind)
    local items, n = CS.toSeq(src)
    return join_values("", items, n, kind)
end
function String.iter(s) return CS.enumOf(CS.iter(s)) end
String.__index = String
CS.setup(String, CS.Object, { CS.IComparable, CS.IEnumerable_1 }, { kind = "class", full = "System.String" })

local prim = CS.primMethods
local old_compare = prim.CompareTo
prim.CompareTo = function(a, b)
    if type(a) == "string" then return strcmp(a, b) end
    return old_compare(a, b)
end
for _, name in ipairs({ "Substring", "Substring2", "IndexOf", "Contains", "StartsWith", "EndsWith", "ToUpper", "ToLower",
    "Trim", "Replace", "Split", "PadLeft", "PadRight", "ToCharArray", }) do
    if String[name] and prim[name] == nil then
        prim[name] = function(s, ...) return String[name](s, ...) end
    end
end

local StringComparer = CS.class("System.StringComparer")
CS.StringComparer = StringComparer
function StringComparer.Compare(c, a, b) return c.fn(a, b) end
function StringComparer.Equals(c, a, b)
    if rawequal(c, a) and b == nil then return true end
    return c.eq(a, b)
end
function StringComparer.GetHashCode(c, s)
    if s == nil then return 0 end
    return c.hc(s)
end
CS.setup(StringComparer, CS.Object, { CS.IComparer_1, CS.IEqualityComparer_1 }, { kind = "class", full = "System.StringComparer" })
local function string_comparer(name, fn, ignore_case)
    local c = setmetatable({
        fn = fn,
        eq = ignore_case and function(a, b) return a == b or a ~= nil and b ~= nil and upper(a) == upper(b) end or function(a, b) return a == b end,
        hc = ignore_case and function(s) return String.hash(upper(s)) end or function(s) return String.hash(s) end,
    }, StringComparer)
    StringComparer[name] = c
    return c
end
string_comparer("Ordinal", function(a, b)
    local r = ordinal(a, b)
    if r < 0 then return -1 elseif r > 0 then return 1 end
    return 0
end, false)
string_comparer("OrdinalIgnoreCase", function(a, b)
    local r = ordinal_ignore(a, b)
    if r < 0 then return -1 elseif r > 0 then return 1 end
    return 0
end, true)
string_comparer("CurrentCulture", strcmp, false)
string_comparer("CurrentCultureIgnoreCase", strcmp_ignore, true)

local Char = {}
CS.Char = Char

local function is_upper(c) return c >= 65 and c <= 90 or c >= 192 and c <= 222 and c ~= 215 end
local function is_lower(c) return c >= 97 and c <= 122 or c >= 223 and c <= 255 and c ~= 247 or c == 181 or c == 170 or c == 186 end
local function is_letter(c) return is_upper(c) or is_lower(c) end
local function is_digit(c) return c >= 48 and c <= 57 end
function Char.IsDigit(c) return is_digit(c) end
function Char.IsNumber(c) return is_digit(c) or c == 178 or c == 179 or c == 185 or c == 188 or c == 189 or c == 190 end
function Char.IsLetter(c) return is_letter(c) end
function Char.IsLetterOrDigit(c) return is_letter(c) or is_digit(c) end
function Char.IsUpper(c) return is_upper(c) end
function Char.IsLower(c) return is_lower(c) end
function Char.IsWhiteSpace(c) return is_space(c) end
local punct = {}
for ch in ("!\"#%&'()*,-./:;?@[\\]_{}"):gmatch(".") do punct[byte(ch)] = true end
for _, c in ipairs({ 161, 167, 171, 182, 183, 187, 191 }) do punct[c] = true end
local symbol = {}
for ch in ("$+<=>^`|~"):gmatch(".") do symbol[byte(ch)] = true end
for _, c in ipairs({ 162, 163, 164, 165, 166, 168, 169, 172, 174, 175, 176, 177, 180, 184, 215, 247 }) do symbol[c] = true end
function Char.IsPunctuation(c) return punct[c] == true end
function Char.IsSymbol(c) return symbol[c] == true end
function Char.IsControl(c) return c < 32 or c >= 127 and c < 160 end
function Char.IsSeparator(c) return c == 32 or c == 160 end
function Char.IsAscii(c) return c < 128 end
function Char.IsAsciiDigit(c) return is_digit(c) end
function Char.IsAsciiLetter(c) return c >= 65 and c <= 90 or c >= 97 and c <= 122 end
function Char.ToUpper(c)
    if c >= 97 and c <= 122 or c >= 224 and c <= 254 and c ~= 247 then return c - 32 end
    return c
end
function Char.ToLower(c)
    if c >= 65 and c <= 90 or c >= 192 and c <= 222 and c ~= 215 then return c + 32 end
    return c
end
function Char.GetNumericValue(c)
    if is_digit(c) then return c - 48 end
    return -1
end
function Char.Parse(s)
    if s == nil then fail(CS.ArgumentNullException, nil) end
    if #s ~= 1 then fail(CS.FormatException, "String must be exactly one character long.") end
    return byte(s)
end
function Char.TryParse(s, out)
    if s == nil or #s ~= 1 then
        out.v = 0
        return false
    end
    out.v = byte(s)
    return true
end

local StringBuilder = CS.class("System.Text.StringBuilder")
CS.StringBuilder = StringBuilder

function StringBuilder.init(self)
    self.parts = {}
    self.np = 0
    self.len = 0
    return self
end
function StringBuilder.initStr(self, s)
    StringBuilder.init(self)
    if s ~= nil and s ~= "" then
        self.parts[1] = s
        self.np = 1
        self.len = #s
    end
    return self
end
local function flat(sb)
    local np = sb.np
    if np == 0 then return "" end
    if np == 1 then return sb.parts[1] end
    local s = concat(sb.parts, "", 1, np)
    sb.parts = { s }
    sb.np = 1
    return s
end
StringBuilder.flat = flat
local function set(sb, s)
    sb.parts = { s }
    sb.np = 1
    sb.len = #s
end
function StringBuilder.append(sb, s)
    if s == "" then return sb end
    local np = sb.np + 1
    sb.parts[np] = s
    sb.np = np
    sb.len = sb.len + #s
    if np > 64 then
        local merged = concat(sb.parts, "", 1, np)
        sb.parts = { merged }
        sb.np = 1
    end
    return sb
end
function StringBuilder.insert(sb, i, s)
    local cur = flat(sb)
    if i < 0 or i > #cur then aoore("Index was out of range. Must be non-negative and less than or equal to the size of the collection.", "index") end
    set(sb, sub(cur, 1, i) .. s .. sub(cur, i + 1))
    return sb
end
function StringBuilder.Remove(sb, start, len)
    local cur = flat(sb)
    if start < 0 or len < 0 then aoore("StartIndex cannot be less than zero.", "startIndex") end
    if start + len > #cur then aoore("Index was out of range. Must be non-negative and less than or equal to the size of the collection.", "length") end
    set(sb, sub(cur, 1, start) .. sub(cur, start + len + 1))
    return sb
end
function StringBuilder.ReplaceStr(sb, a, b)
    set(sb, String.Replace(flat(sb), a, b))
    return sb
end
function StringBuilder.ReplaceChar(sb, a, b)
    set(sb, String.ReplaceChar(flat(sb), a, b))
    return sb
end
function StringBuilder.Clear(sb)
    sb.parts = {}
    sb.np = 0
    sb.len = 0
    return sb
end
function StringBuilder.ToString(sb) return flat(sb) end
function StringBuilder.ToString2(sb, start, len) return String.Substring2(flat(sb), start, len) end
function StringBuilder.set_Length(sb, n)
    local cur = flat(sb)
    if n < 0 then aoore("Length cannot be less than zero.", "value") end
    if n <= #cur then set(sb, sub(cur, 1, n)) else set(sb, cur .. rep("\0", n - #cur)) end
end
function StringBuilder.charAt(sb, i)
    local s = flat(sb)
    if i < 0 or i >= #s then aoore("Index was out of range. Must be non-negative and less than the size of the collection.", "index") end
    return byte(s, i + 1)
end
function StringBuilder.setChar(sb, i, c)
    local s = flat(sb)
    if i < 0 or i >= #s then aoore("Index was out of range. Must be non-negative and less than the size of the collection.", "index") end
    set(sb, sub(s, 1, i) .. chr(c) .. sub(s, i + 2))
end
CS.setup(StringBuilder, CS.Object, {}, { kind = "class", full = "System.Text.StringBuilder" })

local Encoding = CS.class("System.Text.Encoding")
CS.Encoding = Encoding
function Encoding.GetBytes(_, s)
    local t = { n = #s }
    for i = 1, #s do t[i - 1] = byte(s, i) end
    return setmetatable(t, CS.arrayMt("System.Byte[]"))
end
function Encoding.GetString(_, b)
    local parts = {}
    for i = 0, b.n - 1 do parts[i + 1] = char(b[i]) end
    return concat(parts)
end
CS.setup(Encoding, CS.Object, {}, { kind = "class", full = "System.Text.UTF8Encoding" })
Encoding.UTF8 = setmetatable({}, Encoding)

local function flags_of(opts)
    opts = opts or 0
    return {
        icase = opts % 2 == 1, multiline = floor(opts / 2) % 2 == 1, dotall = floor(opts / 16) % 2 == 1, net = true,
    }
end

local function strip_whitespace(pattern)
    local out, i, inclass = {}, 1, false
    while i <= #pattern do
        local c = sub(pattern, i, i)
        if c == "\\" then
            out[#out + 1] = sub(pattern, i, i + 1)
            i = i + 2
        elseif c == "[" then
            inclass = true
            out[#out + 1] = c
            i = i + 1
        elseif c == "]" then
            inclass = false
            out[#out + 1] = c
            i = i + 1
        elseif not inclass and c:match("%s") then
            i = i + 1
        elseif not inclass and c == "#" then
            local nl = find(pattern, "\n", i, true)
            i = nl and nl + 1 or #pattern + 1
        else
            out[#out + 1] = c
            i = i + 1
        end
    end
    return concat(out)
end

local function compile(pattern, opts)
    if pattern == nil then fail(CS.ArgumentNullException, nil) end
    if opts and floor(opts / 32) % 2 == 1 then pattern = strip_whitespace(pattern) end
    local ok, re = pcall(engine.compile, pattern, flags_of(opts))
    if not ok then
        fail(CS.ArgumentException, "Invalid pattern '" .. pattern .. "' at offset " .. #pattern .. ". " .. tostring(re))
    end
    return re
end

local Group = CS.class("System.Text.RegularExpressions.Group")
CS.RegexGroup = Group
function Group.ToString(g) return g.Value end
CS.setup(Group, CS.Object, {}, { kind = "class", full = "System.Text.RegularExpressions.Group" })

local Groups = CS.class("System.Text.RegularExpressions.GroupCollection")
CS.RegexGroups = Groups
function Groups.at(gs, i)
    local g = gs[i]
    if g == nil then return setmetatable({ Value = "", Index = 0, Length = 0, Success = false, Name = tostring(i) }, Group) end
    return g
end
function Groups.named(gs, name)
    local idx = gs.names and gs.names[name]
    if idx == nil then
        local n = tonumber(name)
        if n then return Groups.at(gs, n) end
        return setmetatable({ Value = "", Index = 0, Length = 0, Success = false, Name = name }, Group)
    end
    return Groups.at(gs, idx)
end
function Groups.__iter(gs)
    local i = -1
    return function()
        i = i + 1
        if i >= gs.n then return nil end
        return true, Groups.at(gs, i)
    end
end
function Groups.GetEnumerator(gs) return CS.enumOf(Groups.__iter(gs)) end
function Groups.get_Count(gs) return gs.n end
CS.setup(Groups, CS.Object, { CS.IEnumerable_1 }, { kind = "class", full = "System.Text.RegularExpressions.GroupCollection" })

local Match = CS.class("System.Text.RegularExpressions.Match")
CS.RegexMatch = Match

local function make_match(regex, s, ms, me, caps)
    local re = regex.re
    local groups = { n = re.ngroups + 1, names = re.names }
    local m = setmetatable({
        Value = sub(s, ms, me - 1), Index = ms - 1, Length = me - ms, Success = true, Name = "0",
        Groups = nil, regex = regex, input = s, stop = me, start = ms,
    }, Match)
    groups[0] = m
    local idx_names = {}
    for name, idx in pairs(re.names or {}) do idx_names[idx] = name end
    for i = 1, re.ngroups do
        local cs, ce = caps[2 * i - 1], caps[2 * i]
        if cs then
            groups[i] = setmetatable({ Value = sub(s, cs, ce - 1), Index = cs - 1, Length = ce - cs, Success = true, Name = idx_names[i] or tostring(i) }, Group)
        else
            groups[i] = setmetatable({ Value = "", Index = 0, Length = 0, Success = false, Name = idx_names[i] or tostring(i) }, Group)
        end
    end
    m.Groups = setmetatable(groups, Groups)
    return m
end

local empty_match
local function get_empty()
    if not empty_match then
        empty_match = setmetatable({ Value = "", Index = 0, Length = 0, Success = false, Name = "0" }, Match)
        empty_match.Groups = setmetatable({ n = 1, [0] = empty_match }, Groups)
    end
    return empty_match
end
Match.Empty = nil
function Match.NextMatch(m)
    if not m.Success then return m end
    local init = m.stop
    if m.stop == m.start then init = init + 1 end
    return m.regex:MatchFrom(m.input, init - 1)
end
function Match.ToString(m) return m.Value end
CS.setup(Match, Group, {}, { kind = "class", full = "System.Text.RegularExpressions.Match" })
setmetatable(Match, { __index = function(_, k) if k == "Empty" then return get_empty() end end })

local Matches = CS.class("System.Text.RegularExpressions.MatchCollection")
CS.RegexMatches = Matches
function Matches.at(ms, i)
    if i < 0 or i >= ms.n then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "Specified argument was out of the range of valid values.")
        e._param = "i"
        CS.throwAt(e, 3)
    end
    return ms[i]
end
function Matches.__iter(ms)
    local i = -1
    return function()
        i = i + 1
        if i >= ms.n then return nil end
        return true, ms[i]
    end
end
function Matches.GetEnumerator(ms) return CS.enumOf(Matches.__iter(ms)) end
function Matches.get_Count(ms) return ms.n end
function Matches.get_Item(ms, i) return Matches.at(ms, i) end
CS.setup(Matches, CS.Object, { CS.IReadOnlyList_1 }, { kind = "class", full = "System.Text.RegularExpressions.MatchCollection" })

local Regex = CS.class("System.Text.RegularExpressions.Regex")
CS.Regex = Regex
function Regex.init(self, pattern)
    self.pattern = pattern
    self.opts = 0
    self.re = compile(pattern, 0)
    return self
end
function Regex.initOpts(self, pattern, opts)
    self.pattern = pattern
    self.opts = opts
    self.re = compile(pattern, opts)
    return self
end
function Regex.ToString(r) return r.pattern end
function Regex.MatchFrom(r, s, start)
    if s == nil then fail(CS.ArgumentNullException, nil) end
    local ms, me, caps = engine.exec(r.re, s, start + 1)
    if not ms then return get_empty() end
    return make_match(r, s, ms, me, caps)
end
function Regex.Match(r, s) return Regex.MatchFrom(r, s, 0) end
function Regex.IsMatch(r, s)
    if s == nil then fail(CS.ArgumentNullException, nil) end
    return engine.exec(r.re, s, 1) ~= nil
end
function Regex.Matches(r, s)
    if s == nil then fail(CS.ArgumentNullException, nil) end
    local list = { n = 0 }
    local init = 1
    while init <= #s + 1 do
        local ms, me, caps = engine.exec(r.re, s, init)
        if not ms then break end
        list[list.n] = make_match(r, s, ms, me, caps)
        list.n = list.n + 1
        init = me == ms and ms + 1 or me
    end
    return setmetatable(list, Matches)
end
local function replace(r, s, repl, count)
    if s == nil then fail(CS.ArgumentNullException, nil) end
    local out = {}
    local pos, init, done = 1, 1, 0
    while init <= #s + 1 do
        if count and count >= 0 and done >= count then break end
        local ms, me, caps = engine.exec(r.re, s, init)
        if not ms then break end
        out[#out + 1] = sub(s, pos, ms - 1)
        if type(repl) == "function" then
            out[#out + 1] = repl(make_match(r, s, ms, me, caps)) or ""
        else
            out[#out + 1] = engine.expand(repl, s, ms, me, caps, r.re, "net")
        end
        done = done + 1
        pos = me
        if me == ms then
            if ms <= #s then out[#out + 1] = sub(s, ms, ms) end
            pos = ms + 1
            init = ms + 1
        else
            init = me
        end
    end
    out[#out + 1] = sub(s, pos)
    return concat(out)
end
function Regex.Replace(r, s, repl) return replace(r, s, repl or "", nil) end
function Regex.ReplaceFn(r, s, f) return replace(r, s, f, nil) end
function Regex.ReplaceCount(r, s, repl, count) return replace(r, s, repl, count) end
function Regex.Split(r, s)
    local parts = {}
    local pos, init = 1, 1
    while init <= #s + 1 do
        local ms, me, caps = engine.exec(r.re, s, init)
        if not ms then break end
        if me == ms and (ms == 1 or ms == #s + 1) then
            init = ms + 1
        else
            parts[#parts + 1] = sub(s, pos, ms - 1)
            for i = 1, r.re.ngroups do
                local cs, ce = caps[2 * i - 1], caps[2 * i]
                if cs then parts[#parts + 1] = sub(s, cs, ce - 1) end
            end
            pos = me
            init = me == ms and ms + 1 or me
        end
    end
    parts[#parts + 1] = sub(s, pos)
    return to_array(parts)
end
local function cached(pattern, opts)
    return Regex.initOpts(setmetatable({}, Regex), pattern, opts or 0)
end
function Regex.sIsMatch(s, p, o) return Regex.IsMatch(cached(p, o), s) end
function Regex.sMatch(s, p, o) return Regex.Match(cached(p, o), s) end
function Regex.sMatches(s, p, o) return Regex.Matches(cached(p, o), s) end
function Regex.sReplace(s, p, r, o) return Regex.Replace(cached(p, o), s, r) end
function Regex.sReplaceFn(s, p, f) return Regex.ReplaceFn(cached(p, 0), s, f) end
function Regex.sSplit(s, p) return Regex.Split(cached(p, 0), s) end
function Regex.Escape(s)
    return (s:gsub("[\\%*%+%?|{%[%(%)%^%$%.#%s]", function(c)
        if c == "\n" then return "\\n" elseif c == "\t" then return "\\t" elseif c == "\r" then return "\\r"
        elseif c == "\f" then return "\\f" elseif c == " " then return "\\ " end
        return "\\" .. c
    end))
end
CS.setup(Regex, CS.Object, {}, { kind = "class", full = "System.Text.RegularExpressions.Regex" })

return CS
