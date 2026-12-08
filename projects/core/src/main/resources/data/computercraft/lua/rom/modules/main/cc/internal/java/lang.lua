-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- java.lang for the Java runtime: String, StringBuilder, the wrapper
classes, Math and Class.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local J = require "cc.internal.java.rt"
local int64 = J.int64

local type, setmetatable, getmetatable, tonumber = type, setmetatable, getmetatable, tonumber
local floor, huge, abs, sqrt, exp = math.floor, math.huge, math.abs, math.sqrt, math.exp
local byte, sub, find, format, rep, lower, concat = string.byte, string.sub, string.find, string.format, string.rep, string.lower, table.concat
local newEx, w, chr = J.newEx, J.w, J.chr

local function throw(c, msg) error(newEx(c, msg), 0) end

local Comparable = J.Comparable
local CharSequence = J.CharSequence
local Number = J.class("java.lang.Number")
J.setup(Number, J.Object, {}, { kind = "class", name = "Number", abstract = true })
J.Number = Number
local Serializable = J.Serializable

local function value_class(name, simple, ifaces)
    local c = J.class(name)
    J.setup(c, J.Object, ifaces, { kind = "class", name = simple })
    return c
end

local String = value_class("java.lang.String", "String", { CharSequence, Comparable, Serializable })
J.String = String
local Integer = value_class("java.lang.Integer", "Integer", { Comparable, Serializable })
J.Integer = Integer
Integer.__isa[Number] = true
local Boolean = value_class("java.lang.Boolean", "Boolean", { Comparable, Serializable })
J.Boolean = Boolean
J.Void = value_class("java.lang.Void", "Void", {})

local string_isa, int_isa, bool_isa = J.isaTables()
for k in pairs(String.__isa) do string_isa[k] = true end
for k in pairs(Integer.__isa) do int_isa[k] = true end
for k in pairs(Boolean.__isa) do bool_isa[k] = true end

local function wrapper(box, ifaces)
    J.setup(box, Number, ifaces, { kind = "class", name = box.__simple })
    return box
end
J.Double = wrapper(J.DoubleBox, { Comparable, Serializable })
J.Float = wrapper(J.FloatBox, { Comparable, Serializable })
J.Long = wrapper(J.LongBox, { Comparable, Serializable })
J.Short = wrapper(J.ShortBox, { Comparable, Serializable })
J.Byte = wrapper(J.ByteBox, { Comparable, Serializable })
J.setup(J.CharBox, J.Object, { Comparable, Serializable }, { kind = "class", name = "Character" })
J.Character = J.CharBox
local Long, Double, Float, Short, Byte, Character = J.Long, J.Double, J.Float, J.Short, J.Byte, J.Character

local function sioobe(msg) throw(J.StringIndexOutOfBoundsException, msg) end

function J.charAt(s, i)
    local c = byte(s, i + 1)
    if c == nil or i < 0 then sioobe("Index " .. i .. " out of bounds for length " .. #s) end
    return c
end

function J.tostrOrNil(o)
    if type(o) == "string" then return o end
    return nil
end

function J.checkCount(n)
    if n < 0 then throw(J.IllegalArgumentException, "count is negative: " .. n) end
    return n
end

local function is_space(c) return c == 32 or c >= 9 and c <= 13 or c >= 28 and c <= 31 end

String.hashCode = J.stringHash

function String.ofString(s) return s end
function String.getChars(s, b, e, dst, at)
    if b < 0 or e > #s or b > e then throw(J.StringIndexOutOfBoundsException, "Range [" .. b .. ", " .. e .. ") out of bounds for length " .. #s) end
    if dst == nil then error(J.npe(), 0) end
    local count = e - b
    if at < 0 or count < 0 or at + count > dst.n then
        throw(J.StringIndexOutOfBoundsException, "Range [" .. at .. ", " .. at .. " + " .. count .. ") out of bounds for length " .. dst.n)
    end
    for i = b, e - 1 do dst[at + i - b] = byte(s, i + 1) end
end
function String.ofChars(arr)
    if arr == nil then error(J.npe(), 0) end
    local parts = {}
    for i = 0, arr.n - 1 do parts[i + 1] = chr(arr[i]) end
    return concat(parts)
end
function String.ofChars3(arr, off, count)
    if off < 0 or count < 0 or off + count > arr.n then
        sioobe("Range [" .. off .. ", " .. off .. " + " .. count .. ") out of bounds for length " .. arr.n)
    end
    local parts = {}
    for i = off, off + count - 1 do parts[#parts + 1] = chr(arr[i]) end
    return concat(parts)
end
function String.ofBuilder(sb) return sb:toString() end

function String.isBlank(s)
    for i = 1, #s do
        if not is_space(byte(s, i)) then return false end
    end
    return true
end

function String.substring(s, b)
    local n = #s
    if b < 0 or b > n then sioobe("Range [" .. b .. ", " .. n .. ") out of bounds for length " .. n) end
    return sub(s, b + 1)
end
function String.substring2(s, b, e)
    local n = #s
    if b < 0 or e > n or b > e then sioobe("Range [" .. b .. ", " .. e .. ") out of bounds for length " .. n) end
    return sub(s, b + 1, e)
end

function String.indexOfChar(s, c) return String.indexOfChar2(s, c, 0) end
function String.indexOfChar2(s, c, from)
    if from < 0 then from = 0 end
    local i = find(s, chr(c), from + 1, true)
    return i and i - 1 or -1
end
function String.indexOf(s, t) return String.indexOf2(s, t, 0) end
function String.indexOf2(s, t, from)
    if from < 0 then from = 0 end
    if from > #s then return t == "" and #s or -1 end
    local i = find(s, t, from + 1, true)
    return i and i - 1 or -1
end
function String.lastIndexOfChar(s, c) return String.lastIndexOf2(s, chr(c), #s) end
function String.lastIndexOfChar2(s, c, from) return String.lastIndexOf2(s, chr(c), from) end
function String.lastIndexOf(s, t) return String.lastIndexOf2(s, t, #s) end
function String.lastIndexOf2(s, t, from)
    local n, m = #s, #t
    if from >= n - m + 1 then from = n - m end
    for i = from, 0, -1 do
        if sub(s, i + 1, i + m) == t then return i end
    end
    return -1
end
function String.contains(s, t) return find(s, J.tostr(t), 1, true) ~= nil end
function String.startsWith(s, p) return sub(s, 1, #p) == p end
function String.startsWith2(s, p, off)
    if off < 0 or off > #s then return false end
    return sub(s, off + 1, off + #p) == p
end
function String.endsWith(s, p) return p == "" or sub(s, -#p) == p end
function String.equalsIgnoreCase(s, t) return t ~= nil and lower(s) == lower(t) end
function String.contentEquals(s, t) return s == J.tostr(t) end
function String.compareTo(s, t)
    if t == nil then error(J.npe(), 0) end
    return J.stringCompare(s, t)
end
function String.compareToIgnoreCase(s, t) return J.stringCompare(lower(s), lower(t)) end

function String.trim(s)
    local i, j = 1, #s
    while i <= j and byte(s, i) <= 32 do i = i + 1 end
    while j >= i and byte(s, j) <= 32 do j = j - 1 end
    return sub(s, i, j)
end
function String.strip(s)
    local i, j = 1, #s
    while i <= j and is_space(byte(s, i)) do i = i + 1 end
    while j >= i and is_space(byte(s, j)) do j = j - 1 end
    return sub(s, i, j)
end
function String.stripLeading(s)
    local i = 1
    while i <= #s and is_space(byte(s, i)) do i = i + 1 end
    return sub(s, i)
end
function String.stripTrailing(s)
    local j = #s
    while j >= 1 and is_space(byte(s, j)) do j = j - 1 end
    return sub(s, 1, j)
end

local function plain_replace(s, a, b)
    if a == "" then
        local parts = { b }
        for i = 1, #s do
            parts[#parts + 1] = sub(s, i, i)
            parts[#parts + 1] = b
        end
        return concat(parts)
    end
    local parts, pos = {}, 1
    while true do
        local i, j = find(s, a, pos, true)
        if not i then break end
        parts[#parts + 1] = sub(s, pos, i - 1)
        parts[#parts + 1] = b
        pos = j + 1
    end
    parts[#parts + 1] = sub(s, pos)
    return concat(parts)
end
J.plainReplace = plain_replace

function String.replaceChar(s, a, b) return plain_replace(s, chr(a), chr(b)) end
function String.replace(s, a, b)
    if a == nil or b == nil then error(J.npe(), 0) end
    return plain_replace(s, J.tostr(a), J.tostr(b))
end

local regex
local function re()
    if not regex then
        regex = require "cc.internal.managed.regex"
        regex.fail = J.patternFail
    end
    return regex
end

function String.replaceAll(s, pattern, repl) return re().replace(s, pattern, repl, false, "java") end
function String.replaceFirst(s, pattern, repl) return re().replace(s, pattern, repl, true, "java") end
function String.matches(s, pattern) return re().matches(s, pattern) end

local function to_array(list, n)
    local t = {}
    for i = 1, n do t[i - 1] = list[i] end
    return J.arr("[Ljava.lang.String;", t, n)
end

function String.split2(s, pattern, limit)
    local parts = re().split(s, pattern, limit)
    return to_array(parts, #parts)
end
function String.split(s, pattern) return String.split2(s, pattern, 0) end

function String.join(delim, parts)
    local list = {}
    for i = 0, parts.n - 1 do list[i + 1] = J.tostr(parts[i]) end
    return concat(list, J.tostr(delim))
end
function String.joinIterable(delim, parts)
    local list = {}
    for _, v in J.iter(parts) do list[#list + 1] = J.tostr(v) end
    return concat(list, J.tostr(delim))
end

function String.toCharArray(s)
    local t = { n = #s }
    for i = 1, #s do t[i - 1] = byte(s, i) end
    return setmetatable(t, J.arrayMt("[C"))
end

function String.chars(s)
    local t = { n = #s }
    for i = 1, #s do t[i - 1] = byte(s, i) end
    return J.Stream.of(t)
end

function String.lines(s)
    local t, n = {}, 0
    local pos = 1
    while pos <= #s do
        local i = find(s, "[\r\n]", pos)
        if not i then
            t[n] = sub(s, pos)
            n = n + 1
            break
        end
        t[n] = sub(s, pos, i - 1)
        n = n + 1
        if sub(s, i, i + 1) == "\r\n" then pos = i + 2 else pos = i + 1 end
    end
    t.n = n
    return J.Stream.of(t)
end

function String.codePointAt(s, i) return J.charAt(s, i) end
function String.getBytes(s)
    local t = { n = #s }
    for i = 1, #s do
        local b = byte(s, i)
        t[i - 1] = b >= 128 and b - 256 or b
    end
    return setmetatable(t, J.arrayMt("[B"))
end
function String.indent(s, n)
    if s == "" then return "" end
    local out = {}
    for line in (s .. "\n"):gmatch("(.-)\r?\n") do
        if n > 0 then
            out[#out + 1] = rep(" ", n) .. line
        elseif n < 0 then
            local k = 0
            while k < -n and k < #line and is_space(byte(line, k + 1)) do k = k + 1 end
            out[#out + 1] = sub(line, k + 1)
        else
            out[#out + 1] = line
        end
    end
    return concat(out, "\n") .. "\n"
end
function String.regionMatches(s, toff, other, ooff, len)
    if toff < 0 or ooff < 0 or toff + len > #s or ooff + len > #other then return false end
    return sub(s, toff + 1, toff + len) == sub(other, ooff + 1, ooff + len)
end
function String.regionMatches5(s, ic, toff, other, ooff, len)
    if toff < 0 or ooff < 0 or toff + len > #s or ooff + len > #other then return false end
    local a, b = sub(s, toff + 1, toff + len), sub(other, ooff + 1, ooff + len)
    if ic then return lower(a) == lower(b) end
    return a == b
end
function String.translateEscapes(s)
    local map = { n = "\n", t = "\t", r = "\r", b = "\b", f = "\f", s = " ", ["\\"] = "\\", ["'"] = "'", ['"'] = '"' }
    return (s:gsub("\\(.)", function(c) return map[c] or "\\" .. c end))
end
function String.stripIndent(s) return s end

String.CASE_INSENSITIVE_ORDER = function(a, b) return J.stringCompare(lower(a), lower(b)) end

function J.cs_length(s)
    if type(s) == "string" then return #s end
    return s:length()
end
function J.cs_charAt(s, i)
    if type(s) == "string" then return J.charAt(s, i) end
    return s:charAt(i)
end
function J.cs_sub(s, a, b)
    return String.substring2(J.tostr(s), a, b)
end

local StringBuilder = J.class("java.lang.StringBuilder")
J.StringBuilder = StringBuilder

local function flat(sb)
    local n, rope = sb.n, sb.rope
    if not rope then
        if n == 1 then return sb[1] end
        if n == 0 then return "" end
    end
    local s = concat(sb, "", 1, n)
    if rope then
        rope[#rope + 1] = s
        s = concat(rope)
        sb.rope = nil
    end
    for i = n, 2, -1 do sb[i] = nil end
    sb[1] = s
    sb.n = 1
    return s
end

local function set(sb, s)
    for i = sb.n, 2, -1 do sb[i] = nil end
    sb.rope = nil
    sb[1] = s
    sb.n = 1
    sb.len = #s
end

function StringBuilder.new() return setmetatable({ n = 0, len = 0 }, StringBuilder) end
function StringBuilder.newStr(s)
    if s == nil then error(J.npe(), 0) end
    return setmetatable({ s, n = 1, len = #s }, StringBuilder)
end
function StringBuilder.append(sb, s)
    local n = sb.n + 1
    sb[n] = s
    sb.n = n
    sb.len = sb.len + #s
    if n >= 32 then
        local piece = concat(sb, "", 1, n)
        for i = n, 1, -1 do sb[i] = nil end
        sb.n = 0
        local rope = sb.rope
        if not rope then
            rope = {}
            sb.rope = rope
        end
        local k = #rope
        while k > 0 and #rope[k] <= #piece do
            piece = rope[k] .. piece
            rope[k] = nil
            k = k - 1
        end
        rope[k + 1] = piece
    end
    return sb
end
function StringBuilder.toString(sb) return flat(sb) end
function StringBuilder.getChars(sb, b, e, dst, at)
    String.getChars(flat(sb), b, e, dst, at)
end
function StringBuilder.length(sb) return sb.len end
function StringBuilder.isEmpty(sb) return sb.len == 0 end
function StringBuilder.charAt(sb, i)
    local s = flat(sb)
    local c = byte(s, i + 1)
    if c == nil or i < 0 then sioobe("Index " .. i .. " out of bounds for length " .. #s) end
    return c
end
function StringBuilder.insert(sb, at, s)
    local cur = flat(sb)
    if at < 0 or at > #cur then sioobe("Range [" .. at .. ", " .. #cur .. ") out of bounds for length " .. #cur) end
    set(sb, sub(cur, 1, at) .. s .. sub(cur, at + 1))
    return sb
end
function StringBuilder.reverse(sb)
    set(sb, flat(sb):reverse())
    return sb
end
function StringBuilder.deleteCharAt(sb, i)
    local cur = flat(sb)
    if i < 0 or i >= #cur then sioobe("Index " .. i .. " out of bounds for length " .. #cur) end
    set(sb, sub(cur, 1, i) .. sub(cur, i + 2))
    return sb
end
function StringBuilder.delete(sb, a, b)
    local cur = flat(sb)
    local n = #cur
    if b > n then b = n end
    if a < 0 or a > b then sioobe("Range [" .. a .. ", " .. b .. ") out of bounds for length " .. n) end
    set(sb, sub(cur, 1, a) .. sub(cur, b + 1))
    return sb
end
function StringBuilder.setCharAt(sb, i, c)
    local cur = flat(sb)
    if i < 0 or i >= #cur then sioobe("Index " .. i .. " out of bounds for length " .. #cur) end
    set(sb, sub(cur, 1, i) .. chr(c) .. sub(cur, i + 2))
end
function StringBuilder.replace(sb, a, b, s)
    local cur = flat(sb)
    local n = #cur
    if b > n then b = n end
    if a < 0 or a > n or a > b then sioobe("Range [" .. a .. ", " .. b .. ") out of bounds for length " .. n) end
    set(sb, sub(cur, 1, a) .. s .. sub(cur, b + 1))
    return sb
end
function StringBuilder.indexOf(sb, s) return String.indexOf(flat(sb), s) end
function StringBuilder.indexOf2(sb, s, from) return String.indexOf2(flat(sb), s, from) end
function StringBuilder.lastIndexOf(sb, s) return String.lastIndexOf(flat(sb), s) end
function StringBuilder.setLength(sb, n)
    local cur = flat(sb)
    if n < 0 then sioobe("String index out of range: " .. n) end
    if n <= #cur then set(sb, sub(cur, 1, n)) else set(sb, cur .. rep("\0", n - #cur)) end
end
function StringBuilder.substring(sb, a) return String.substring(flat(sb), a) end
function StringBuilder.substring2(sb, a, b) return String.substring2(flat(sb), a, b) end
function StringBuilder.compareTo(a, b) return J.stringCompare(flat(a), flat(b)) end
function StringBuilder.chars(sb) return String.chars(flat(sb)) end
J.setup(StringBuilder, J.Object, { CharSequence, Comparable }, { kind = "class", name = "StringBuilder" })

local function nfe(s)
    if s == nil then throw(J.NumberFormatException, "Cannot parse null string") end
    throw(J.NumberFormatException, "For input string: \"" .. s .. "\"")
end

function Integer.parseInt(s, radix)
    if s == nil then nfe(nil) end
    local v = int64.parse(s, radix)
    if v == nil or type(v) ~= "number" or v < -2147483648 or v > 2147483647 then
        if radix ~= 10 and s ~= nil then
            throw(J.NumberFormatException, "For input string: \"" .. s .. "\"" .. (radix ~= 10 and " under radix " .. radix or ""))
        end
        nfe(s)
    end
    return v
end
function Integer.decode(s)
    local neg, body = false, s
    if sub(body, 1, 1) == "-" then neg, body = true, sub(body, 2) elseif sub(body, 1, 1) == "+" then body = sub(body, 2) end
    local radix = 10
    if sub(body, 1, 2) == "0x" or sub(body, 1, 2) == "0X" then radix, body = 16, sub(body, 3)
    elseif sub(body, 1, 1) == "#" then radix, body = 16, sub(body, 2)
    elseif sub(body, 1, 1) == "0" and #body > 1 then radix, body = 8, sub(body, 2) end
    local v = Integer.parseInt((neg and "-" or "") .. body, radix)
    return v
end
local digits36 = "0123456789abcdefghijklmnopqrstuvwxyz"
function Integer.toRadix(i, radix)
    if radix < 2 or radix > 36 then radix = 10 end
    if radix == 10 then return format("%d", i) end
    local neg = i < 0
    if neg then i = -i end
    local out = {}
    repeat
        local d = i % radix
        out[#out + 1] = sub(digits36, d + 1, d + 1)
        i = (i - d) / radix
    until i == 0
    local s = concat(out):reverse()
    return neg and "-" .. s or s
end
local function unsigned32(i) return i % 4294967296 end
local function radix2(i, bits)
    i = unsigned32(i)
    if i == 0 then return "0" end
    local base = 2 ^ bits
    local out = {}
    while i > 0 do
        local d = i % base
        out[#out + 1] = sub(digits36, d + 1, d + 1)
        i = (i - d) / base
    end
    return concat(out):reverse()
end
function Integer.toBinaryString(i) return radix2(i, 1) end
function Integer.toHexString(i) return radix2(i, 4) end
function Integer.toOctalString(i) return radix2(i, 3) end
function Integer.compareUnsigned(a, b)
    a, b = unsigned32(a), unsigned32(b)
    if a < b then return -1 elseif a > b then return 1 else return 0 end
end
function Integer.bitCount(i)
    i = unsigned32(i)
    local c = 0
    while i > 0 do
        c = c + i % 2
        i = floor(i / 2)
    end
    return c
end
function Integer.reverse(i)
    i = unsigned32(i)
    local r = 0
    for _ = 1, 32 do
        r = r * 2 + i % 2
        i = floor(i / 2)
    end
    return J.signed(r)
end
function Integer.reverseBytes(i)
    i = unsigned32(i)
    local b0, b1, b2, b3 = i % 256, floor(i / 256) % 256, floor(i / 65536) % 256, floor(i / 16777216)
    return J.signed(((b0 * 256 + b1) * 256 + b2) * 256 + b3)
end
function Integer.highestOneBit(i)
    i = unsigned32(i)
    if i == 0 then return 0 end
    local p = 1
    while p * 2 <= i do p = p * 2 end
    return J.signed(p)
end
function Integer.lowestOneBit(i)
    i = unsigned32(i)
    if i == 0 then return 0 end
    local p = 1
    while i % (p * 2) == 0 do p = p * 2 end
    return J.signed(p)
end
function Integer.numberOfLeadingZeros(i)
    i = unsigned32(i)
    if i == 0 then return 32 end
    local n = 0
    while i < 2147483648 do
        i = i * 2
        n = n + 1
    end
    return n
end
function Integer.numberOfTrailingZeros(i)
    i = unsigned32(i)
    if i == 0 then return 32 end
    local n = 0
    while i % 2 == 0 do
        i = i / 2
        n = n + 1
    end
    return n
end
function Integer.rotateLeft(i, d) return J.signed(bit32.lrotate(unsigned32(i), d % 32)) end
function Integer.rotateRight(i, d) return J.signed(bit32.rrotate(unsigned32(i), d % 32)) end
function Integer.toUnsignedString(i) return format("%d", unsigned32(i)) end
function Integer.toUnsignedLong(i) return unsigned32(i) end
function Integer.parseUnsignedInt(s)
    local v = int64.parse(s, 10)
    if v == nil or type(v) ~= "number" or v < 0 or v > 4294967295 then nfe(s) end
    return J.signed(v)
end
function Integer.divideUnsigned(a, b)
    if b == 0 then throw(J.ArithmeticException, "/ by zero") end
    return J.signed(floor(unsigned32(a) / unsigned32(b)))
end
function Integer.remainderUnsigned(a, b)
    if b == 0 then throw(J.ArithmeticException, "/ by zero") end
    return J.signed(unsigned32(a) % unsigned32(b))
end
function Integer.hashCode(i) return i end
function Integer.toString(i) return format("%d", i) end
function Integer.equals(a, b) return a == b end
function Integer.compareTo(a, b) return J.icompare(a, b) end

function J.icompare(a, b)
    if a < b then return -1 elseif a > b then return 1 else return 0 end
end
function J.isignum(i)
    if i > 0 then return 1 elseif i < 0 then return -1 else return 0 end
end
function J.iabs(i)
    if i == -2147483648 then return i end
    return abs(i)
end

function Long.compareUnsigned(a, b)
    return int64.cmp(int64.bxor(a, int64.MIN), int64.bxor(b, int64.MIN))
end
function Long.divideUnsigned(a, b)
    if int64.cmp(b, 0) == 0 then error(J.newEx(J.ArithmeticException, "/ by zero"), 0) end
    if int64.cmp(b, 0) < 0 then return Long.compareUnsigned(a, b) < 0 and 0 or 1 end
    if int64.cmp(a, 0) >= 0 then return int64.div(a, b) end
    local q = int64.shl(int64.div(int64.ushr(a, 1), b), 1)
    local r = int64.sub(a, int64.mul(q, b))
    if Long.compareUnsigned(r, b) >= 0 then q = int64.add(q, 1) end
    return q
end
function Long.remainderUnsigned(a, b)
    return int64.sub(a, int64.mul(Long.divideUnsigned(a, b), b))
end

function Long.parseLong(s, radix)
    if s == nil then nfe(nil) end
    local v = int64.parse(s, radix)
    if v == nil then nfe(s) end
    return v
end
function Long.toRadix(l, radix)
    if radix == 10 then return int64.tostring(l) end
    if type(l) == "number" then return Integer.toRadix(l, radix) end
    local neg = int64.cmp(l, 0) < 0
    local s = int64.toradix2(neg and int64.neg(l) or l, radix == 2 and 1 or radix == 8 and 3 or 4)
    return neg and "-" .. s or s
end
function Long.toBinaryString(l) return int64.toradix2(l, 1) end
function Long.toHexString(l) return int64.toradix2(l, 4) end
function Long.toOctalString(l) return int64.toradix2(l, 3) end
function Long.bitCount(l)
    local h, lo = int64.split(l)
    return Integer.bitCount(h) + Integer.bitCount(lo)
end
function Long.numberOfTrailingZeros(l)
    local h, lo = int64.split(l)
    if lo % 4294967296 ~= 0 then return Integer.numberOfTrailingZeros(lo) end
    return 32 + Integer.numberOfTrailingZeros(h)
end
function Long.numberOfLeadingZeros(l)
    local h, lo = int64.split(l)
    if h % 4294967296 ~= 0 then return Integer.numberOfLeadingZeros(h) end
    return 32 + Integer.numberOfLeadingZeros(lo)
end
function Long.hashOf(l) return Long.hashCode({ v = l }) end
function Long.highestOneBit(l)
    local h, lo = int64.split(l)
    h = h % 4294967296
    if h ~= 0 then return int64.make(Integer.highestOneBit(h), 0) end
    return int64.make(0, Integer.highestOneBit(lo) % 4294967296)
end
function Long.lowestOneBit(l)
    local h, lo = int64.split(l)
    if lo ~= 0 then return int64.make(0, Integer.lowestOneBit(lo) % 4294967296) end
    return int64.make(Integer.lowestOneBit(h), 0)
end

function J.lcompare(a, b) return int64.cmp(a, b) end
function J.lsignum(l) return int64.cmp(l, 0) end
function J.labs(l)
    if int64.cmp(l, 0) < 0 then return int64.neg(l) end
    return l
end
function J.lmax(a, b)
    if int64.cmp(a, b) >= 0 then return a end
    return b
end
function J.lmin(a, b)
    if int64.cmp(a, b) <= 0 then return a end
    return b
end

function Double.parseDouble(s)
    if s == nil then error(J.npe(), 0) end
    local t = String.trim(s)
    local v
    if t == "NaN" then
        v = 0 / 0
    elseif t == "Infinity" or t == "+Infinity" then
        v = huge
    elseif t == "-Infinity" then
        v = -huge
    elseif t:match("^[+-]?%d+%.?%d*[eE]?[+-]?%d*[fFdD]?$") or t:match("^[+-]?%.%d+[eE]?[+-]?%d*[fFdD]?$") then
        local body = t:gsub("[fFdD]$", "")
        if body:match("[eE]$") or body:match("[eE][+-]$") then v = nil else v = tonumber(body) end
    elseif t:match("^[+-]?0[xX]") then
        v = tonumber(t)
    end
    if v == nil then throw(J.NumberFormatException, s == "" and "empty String" or "For input string: \"" .. s .. "\"") end
    return v
end
function Double.hashOf(d) return Double.hashCode({ v = d }) end
function Double.doubleToLongBits(d)
    if d ~= d then return int64.make(0x7ff80000, 0) end
    local hi, lo = J.doubleBits(d)
    return int64.make(hi, lo)
end
function Double.longBitsToDouble(l)
    local hi, lo = int64.split(l)
    return (string.unpack("<d", string.pack("<I4I4", lo, hi % 4294967296)))
end
function Double.toHexString(d) return format("%a", d) end
function Float.floatToIntBits(f)
    if f ~= f then return 0x7fc00000 end
    return J.signed((string.unpack("<I4", string.pack("<f", f))))
end
function Float.intBitsToFloat(i)
    return (string.unpack("<f", string.pack("<I4", i % 4294967296)))
end
function Float.hashOf(f) return Float.hashCode({ v = f }) end

function J.dcompare(a, b)
    if a < b then return -1 end
    if a > b then return 1 end
    if a == b then
        if a == 0 then
            local x, y = 1 / a, 1 / b
            if x == y then return 0 end
            return x < y and -1 or 1
        end
        return 0
    end
    if a ~= a then return b ~= b and 0 or 1 end
    return -1
end
function J.isInfinite(d) return d == huge or d == -huge end
function J.isFinite(d) return d == d and d ~= huge and d ~= -huge end
function J.dmax(a, b)
    if a ~= a then return a end
    if b ~= b then return b end
    if a == 0 and b == 0 then return (1 / a > 0 or 1 / b > 0) and 0.0 or a end
    return a >= b and a or b
end
function J.dmin(a, b)
    if a ~= a then return a end
    if b ~= b then return b end
    if a == 0 and b == 0 then return (1 / a < 0) and a or b end
    return a <= b and a or b
end

function Short.toUnsignedInt(s) return s % 65536 end
function Byte.parseByte(s, radix)
    local v = Integer.parseInt(s, radix)
    if v < -128 or v > 127 then throw(J.NumberFormatException, "Value out of range. Value:\"" .. s .. "\" Radix:" .. radix) end
    return v
end

local function is_digit(c) return c >= 48 and c <= 57 end
local function is_upper(c) return c >= 65 and c <= 90 or c >= 0xC0 and c <= 0xDE and c ~= 0xD7 end
local function is_lower(c) return c >= 97 and c <= 122 or c >= 0xDF and c <= 0xFF and c ~= 0xF7 or c == 0xB5 end
local function is_letter(c) return is_upper(c) or is_lower(c) or c == 0xAA or c == 0xBA or c > 255 end

function Character.isDigit(c) return is_digit(c) end
function Character.isLetter(c) return is_letter(c) end
function Character.isLetterOrDigit(c) return is_letter(c) or is_digit(c) end
function Character.isUpperCase(c) return is_upper(c) end
function Character.isLowerCase(c) return is_lower(c) end
function Character.isWhitespace(c) return c == 32 or c >= 9 and c <= 13 or c >= 28 and c <= 31 end
function Character.isSpaceChar(c) return c == 32 or c == 0xA0 end
function Character.toUpperCase(c)
    if c >= 97 and c <= 122 or c >= 0xE0 and c <= 0xFE and c ~= 0xF7 then return c - 32 end
    return c
end
function Character.toLowerCase(c)
    if c >= 65 and c <= 90 or c >= 0xC0 and c <= 0xDE and c ~= 0xD7 then return c + 32 end
    return c
end
function Character.getNumericValue(c)
    if is_digit(c) then return c - 48 end
    if c >= 97 and c <= 122 then return c - 87 end
    if c >= 65 and c <= 90 then return c - 55 end
    return -1
end
function Character.digit(c, radix)
    local v = Character.getNumericValue(c)
    if v < 0 or v >= radix then return -1 end
    return v
end
function Character.forDigit(d, radix)
    if d < 0 or d >= radix or radix < 2 or radix > 36 then return 0 end
    return byte(digits36, d + 1)
end
function Character.toChars(c) return J.arr("[C", { [0] = c }, 1) end
function Character.isDefined(c) return c >= 0 and c <= 0xFFFF end
function Character.reverseBytes(c) return (c % 256) * 256 + floor(c / 256) end

function Boolean.parseBoolean(s) return s ~= nil and lower(s) == "true" end
function Boolean.compare(a, b)
    if a == b then return 0 end
    return a and 1 or -1
end
function Boolean.toString(b) return b and "true" or "false" end
function Boolean.hashCode(b) return b and 1231 or 1237 end
function Boolean.equals(a, b) return a == b end
function Boolean.compareTo(a, b) return Boolean.compare(a, b) end

function J.intValue(o)
    if type(o) == "number" then return o end
    local mt = getmetatable(o)
    if mt == Long then return int64.toint(o.v) end
    if mt == Double or mt == Float then return J.d2i(o.v) end
    if mt and o.v then return o.v end
    return o:intValue()
end
function J.longValue(o)
    if type(o) == "number" then return o end
    local mt = getmetatable(o)
    if mt == Double or mt == Float then return int64.fromdouble(o.v) end
    if mt and o.v then return o.v end
    return o:longValue()
end
function J.doubleValue(o)
    if type(o) == "number" then return o end
    local mt = getmetatable(o)
    if mt == Long then return int64.todouble(o.v) end
    if mt and o.v then return o.v end
    return o:doubleValue()
end
function J.floatValue(o) return J.fround(J.doubleValue(o)) end
function J.shortValue(o) return J.i2s(J.intValue(o)) end
function J.byteValue(o) return J.i2b(J.intValue(o)) end
function Number.intValue(o) return J.d2i(o:doubleValue()) end
function Number.longValue(o) return int64.fromdouble(o:doubleValue()) end
function Number.floatValue(o) return J.fround(o:doubleValue()) end
function Number.shortValue(o) return J.i2s(o:intValue()) end
function Number.byteValue(o) return J.i2b(o:intValue()) end

function J.pow(a, b)
    if b ~= b then return b end
    if b == 0 then return 1.0 end
    if a ~= a then return a end
    return a ^ b
end
function J.sqrt(a) return sqrt(a) end
function J.cbrt(a)
    if a < 0 then return -((-a) ^ (1 / 3)) end
    local r = a ^ (1 / 3)
    local rr = floor(r + 0.5)
    if rr * rr * rr == a then return rr end
    return r
end
function J.rint(a)
    if a ~= a or a == huge or a == -huge then return a end
    local f = floor(a)
    local d = a - f
    if d > 0.5 or d == 0.5 and f % 2 == 1 then f = f + 1 end
    if f == 0 and a < 0 then return -0.0 end
    return f
end
local function half_up(a)
    local f = floor(a)
    if a - f >= 0.5 then f = f + 1 end
    return f
end
function J.round(a)
    if a ~= a then return 0 end
    return int64.fromdouble(half_up(a))
end
function J.roundf(a)
    if a ~= a then return 0 end
    return J.d2i(half_up(a))
end
function J.sinh(x) return (exp(x) - exp(-x)) / 2 end
function J.cosh(x) return (exp(x) + exp(-x)) / 2 end
function J.tanh(x)
    if x > 20 then return 1.0 end
    if x < -20 then return -1.0 end
    local a, b = exp(x), exp(-x)
    return (a - b) / (a + b)
end
function J.log(x) return math.log(x) end
function J.log10(x)
    local r = math.log(x, 10)
    local rr = floor(r + 0.5)
    if 10 ^ rr == x then return rr end
    return r
end
function J.log1p(x) return math.log(1 + x) end
function J.hypot(a, b) return sqrt(a * a + b * b) end
function J.ieeeRemainder(a, b)
    if a ~= a or b ~= b or a == math.huge or a == -math.huge or b == 0 then return 0 / 0 end
    if b == math.huge or b == -math.huge then return a end
    local r = math.fmod(a, b)
    local ab = b < 0 and -b or b
    local ar = r < 0 and -r or r
    if 2 * ar > ab or 2 * ar == ab and math.fmod((a - r) / b, 2) ~= 0 then
        r = r < 0 and r + ab or r - ab
    end
    return r
end
function J.signum(d)
    if d > 0 then return 1.0 elseif d < 0 then return -1.0 end
    return d
end
local function exact_overflow() throw(J.ArithmeticException, "integer overflow") end
local function long_overflow() throw(J.ArithmeticException, "long overflow") end
function J.floorDiv(a, b)
    if b == 0 then throw(J.ArithmeticException, "/ by zero") end
    return w(floor(a / b))
end
function J.floorMod(a, b)
    if b == 0 then throw(J.ArithmeticException, "/ by zero") end
    return a - floor(a / b) * b
end
function J.lfloorDiv(a, b)
    local q = J.ldiv(a, b)
    if int64.cmp(int64.mod(a, b), 0) ~= 0 and (int64.cmp(a, 0) < 0) ~= (int64.cmp(b, 0) < 0) then q = int64.sub(q, 1) end
    return q
end
function J.lfloorMod(a, b)
    local m = J.lmod(a, b)
    if int64.cmp(m, 0) ~= 0 and (int64.cmp(m, 0) < 0) ~= (int64.cmp(b, 0) < 0) then m = int64.add(m, b) end
    return m
end
local function check_int(r)
    if r > 2147483647 or r < -2147483648 then exact_overflow() end
    return r
end
function J.addExact(a, b) return check_int(a + b) end
function J.subtractExact(a, b) return check_int(a - b) end
function J.multiplyExact(a, b) return check_int(a * b) end
function J.negateExact(a) return check_int(-a) end
function J.incrementExact(a) return check_int(a + 1) end
function J.decrementExact(a) return check_int(a - 1) end
function J.toIntExact(l)
    if type(l) ~= "number" or l > 2147483647 or l < -2147483648 then exact_overflow() end
    return l
end
local function long_exact(op, a, b)
    local r = op(a, b)
    local sa, sb, sr = int64.cmp(a, 0), int64.cmp(b, 0), int64.cmp(r, 0)
    return r, sa, sb, sr
end
function J.laddExact(a, b)
    local r, sa, sb, sr = long_exact(int64.add, a, b)
    if sa == sb and sa ~= 0 and sr ~= sa then long_overflow() end
    return r
end
function J.lsubtractExact(a, b)
    local r, sa, sb, sr = long_exact(int64.sub, a, b)
    if sa ~= 0 and sb ~= 0 and sa ~= sb and sr ~= sa then long_overflow() end
    return r
end
function J.lmultiplyExact(a, b)
    local r = int64.mul(a, b)
    if int64.cmp(a, 0) ~= 0 and (int64.cmp(int64.div(r, a), b) ~= 0) then long_overflow() end
    return r
end
function J.ulp(d)
    if d ~= d then return d end
    d = abs(d)
    if d == huge then return huge end
    local _, e = math.frexp(d)
    return 2 ^ (e - 53)
end
function J.fma(a, b, c) return a * b + c end

local Class = J.class("java.lang.Class")
J.Class = Class
J.setup(Class, J.Object, {}, { kind = "class", name = "Class" })
local class_cache = setmetatable({}, { __mode = "k" })

local function class_object(key, name, simple, info)
    local c = class_cache[key]
    if c then return c end
    c = setmetatable({ name = name, simple = simple, info = info }, Class)
    class_cache[key] = c
    return c
end

function J.classOf(c, fallback)
    if c == nil then return nil end
    local name = rawget(c, "__name") or fallback or c.__name or "java.lang.Object"
    local simple = rawget(c, "__simple") or name:match("([^.$]+)$") or ""
    return class_object(c, name, simple, c)
end
function J.primClass(name) return class_object(name, name, name, nil) end
function J.arrClass(tag)
    local simple = tag
    local base = tag:gsub("^%[+", "")
    local dims = #tag - #base
    local prims = { I = "int", J = "long", D = "double", F = "float", S = "short", B = "byte", C = "char", Z = "boolean" }
    local elem = prims[base] or base:match("^L(.*);$") or base
    simple = (elem:match("([^.$]+)$") or elem) .. rep("[]", dims)
    return class_object(tag, tag, simple, nil)
end

function J.getClass(o)
    local t = type(o)
    if t == "string" then return J.classOf(String) end
    if t == "number" then return J.classOf(Integer) end
    if t == "boolean" then return J.classOf(Boolean) end
    if o == nil then error(J.npe(), 0) end
    if t == "table" then
        local mt = getmetatable(o)
        if mt and mt.__tag then return J.arrClass(mt.__tag) end
        if mt then return J.classOf(mt) end
    end
    return class_object(o, J.className(o), "Lambda", nil)
end

function Class.getName(c) return c.name end
function Class.getSimpleName(c) return c.simple end
function Class.toString(c)
    local info = c.info
    if info and info.__kind == "interface" then return "interface " .. c.name end
    if c.info == nil and not c.name:find("[.%[]") then return c.name end
    return "class " .. c.name
end
function Class.isInstance(c, o) return c.info ~= nil and J.isa(o, c.info) end
function Class.cast(c, o)
    if c.info then return J.cast(o, c.info) end
    return o
end
function Class.getSuperclass(c)
    local info = c.info
    if info and info.__super then return J.classOf(info.__super) end
    return nil
end
function Class.isInterface(c) return c.info ~= nil and c.info.__kind == "interface" end
function Class.isEnum(c) return c.info ~= nil and rawget(c.info, "__enum") ~= nil end
function Class.isArray(c) return c.name:sub(1, 1) == "[" end
function Class.isRecord(c) return c.info ~= nil and rawget(c.info, "__record") ~= nil end
function Class.getEnumConstants(c)
    if not Class.isEnum(c) then return nil end
    return J.enumValues(c.info)
end
function Class.hashCode(c) return J.identityHashCode(c) end
function Class.ofEnum(e) return J.classOf(J.enumClass(e)) end

return J
