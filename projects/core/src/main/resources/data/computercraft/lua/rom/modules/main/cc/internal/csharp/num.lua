-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Numbers for the C# runtime: System.Math, parsing, Convert, decimal (a
96-bit integer and a scale), BigInteger, BitConverter, Random (the same
sequence as .NET's seeded Random) and the helpers of System.Enum.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local CS = require "cc.internal.csharp.rt"
local int64 = require "cc.internal.managed.int64"
local bignum = require "cc.internal.managed.bignum"

local type, setmetatable, getmetatable, tostring, tonumber = type, setmetatable, getmetatable, tostring, tonumber
local floor, ceil, abs, huge, sqrt, log, exp = math.floor, math.ceil, math.abs, math.huge, math.sqrt, math.log, math.exp
local byte, sub, format, lower, upper, rep = string.byte, string.sub, string.format, string.lower, string.upper, string.rep
local concat = table.concat
local band, bxor = bit32.band, bit32.bxor

local fail = CS.fail
local P31, P32 = 2147483648, 4294967296

local function null_arg(name)
    local e = CS.newEx(CS.ArgumentNullException)
    e._param = name
    CS.throwAt(e, 4)
end

local Math = {}
CS.Math = Math

function Math.iabs(v)
    if v == -P31 then fail(CS.OverflowException, "Negating the minimum value of a twos complement number is invalid.") end
    return v < 0 and -v or v
end
function Math.labs(v)
    if v == int64.MIN then fail(CS.OverflowException, "Negating the minimum value of a twos complement number is invalid.") end
    if int64.cmp(v, 0) < 0 then return int64.neg(v) end
    return v
end
function Math.Pow(x, y)
    if y == 0 then return 1 end
    if x == 1 then return 1 end
    return x ^ y
end
function Math.Sqrt(x) return sqrt(x) end
function Math.Cbrt(x)
    if x == 0 or x ~= x or x == huge or x == -huge then return x end
    local neg = x < 0
    local a = neg and -x or x
    local r = a ^ (1 / 3)
    r = r - (r * r * r - a) / (3 * r * r)
    local ri = floor(r + 0.5)
    if ri * ri * ri == a then r = ri end
    return neg and -r or r
end

local function round_even(x)
    if x ~= x or x == huge or x == -huge then return x end
    local f = floor(x)
    local d = x - f
    local r
    if d > 0.5 then
        r = f + 1
    elseif d < 0.5 then
        r = f
    elseif f % 2 == 0 then
        r = f
    else
        r = f + 1
    end
    if r == 0 and (x < 0 or 1 / x < 0) then return -1 / huge end
    return r
end
CS.roundEven = round_even

local function trunc(x)
    if x ~= x or x == huge or x == -huge then return x end
    local r = x >= 0 and floor(x) or -floor(-x)
    if r == 0 and (x < 0 or 1 / x < 0) then return -1 / huge end
    return r
end

local function round_mode(x, mode)
    if mode == 0 then return round_even(x) end
    if mode == 1 then
        if x ~= x or x == huge or x == -huge then return x end
        local half = 0.49999999999999994
        return trunc(x + (x < 0 and -half or half))
    end
    if mode == 2 then return trunc(x) end
    if mode == 3 then return floor(x) end
    if mode == 4 then return ceil(x) end
    fail(CS.ArgumentException, "The value '" .. tostring(mode) .. "' is not a valid MidpointRounding value.")
end
local pow10 = {}
for i = 0, 15 do pow10[i] = 10 ^ i end
local function round_digits(x, digits, mode)
    if digits < 0 or digits > 15 then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "Rounding digits must be between 0 and 15, inclusive.")
        e._param = "digits"
        CS.throwAt(e, 4)
    end
    if abs(x) < 1e16 then
        local p = pow10[digits]
        x = x * p
        x = round_mode(x, mode)
        x = x / p
    end
    return x
end
function Math.Round(x) return round_even(x) end
function Math.RoundDigits(x, d) return round_digits(x, d, 0) end
function Math.RoundMode(x, m) return round_mode(x, m) end
function Math.RoundDigitsMode(x, d, m) return round_digits(x, d, m) end
function Math.Truncate(x) return trunc(x) end
function Math.Sign(x)
    if x ~= x then fail(CS.ArithmeticException, "Function does not accept floating point Not-a-Number values.") end
    if x > 0 then return 1 elseif x < 0 then return -1 end
    return 0
end
function Math.lsign(x) return int64.cmp(x, 0) end
function Math.Sinh(x) return (exp(x) - exp(-x)) / 2 end
function Math.Cosh(x) return (exp(x) + exp(-x)) / 2 end
function Math.Tanh(x)
    if x > 20 then return 1 end
    if x < -20 then return -1 end
    local a, b = exp(x), exp(-x)
    return (a - b) / (a + b)
end
function Math.Log(x)
    if x < 0 or x ~= x then return 0 / 0 end
    return log(x)
end
function Math.LogBase(x, b)
    if b == 1 or b <= 0 or x < 0 then return 0 / 0 end
    return Math.Log(x) / Math.Log(b)
end
local log10 = math.log10
function Math.Log10(x)
    if x < 0 or x ~= x then return 0 / 0 end
    if log10 then return log10(x) end
    local r = log(x) / log(10)
    local ri = floor(r + 0.5)
    if 10 ^ ri == x then return ri end
    return r
end
function Math.Log2(x)
    if x < 0 or x ~= x then return 0 / 0 end
    if x == 0 then return -huge end
    local m, e = math.frexp(x)
    if m == 0.5 then return e - 1 end
    return log(x) / log(2)
end
local function clamp_fail(lo, hi)
    fail(CS.ArgumentException, "'" .. CS.str(lo) .. "' cannot be greater than " .. CS.str(hi) .. ".")
end
function Math.iclamp(v, lo, hi)
    if lo > hi then clamp_fail(lo, hi) end
    if v < lo then return lo end
    if v > hi then return hi end
    return v
end
function Math.dclamp(v, lo, hi)
    if lo > hi then clamp_fail(CS.box(lo, "d"), CS.box(hi, "d")) end
    if v < lo then return lo end
    if v > hi then return hi end
    return v
end
function Math.lclamp(v, lo, hi)
    if int64.cmp(lo, hi) > 0 then clamp_fail(CS.box(lo, "l"), CS.box(hi, "l")) end
    if int64.cmp(v, lo) < 0 then return lo end
    if int64.cmp(v, hi) > 0 then return hi end
    return v
end
function Math.BigMul(a, b) return int64.mul(a, b) end
function Math.DivRem(a, b)
    local q = CS.idiv(a, b)
    return CS.tuple(q, a - q * b)
end
function Math.DivRemOut(a, b, out)
    local q = CS.idiv(a, b)
    out.v = a - q * b
    return q
end
function Math.Hypot(x, y) return sqrt(x * x + y * y) end
function Math.IEEERemainder(x, y)
    local q = round_even(x / y)
    return x - q * y
end

local function trim_ws(s)
    return (s:gsub("^[%s\0]+", ""):gsub("[%s\0]+$", ""))
end

local function format_fail(s)
    fail(CS.FormatException, "The input string '" .. s .. "' was not in a correct format.")
end

local type_words = {
    int = "an Int32", long = "an Int64", short = "an Int16", byte = "an unsigned byte", sbyte = "a signed byte",
    uint = "a UInt32", ulong = "a UInt64", ushort = "a UInt16",
}
local int_ranges = {
    int = { -P31, P31 - 1 }, short = { -32768, 32767 }, byte = { 0, 255 }, sbyte = { -128, 127 }, uint = { 0, P32 - 1 },
    ushort = { 0, 65535 },
}
local function overflow_fail(kind)
    fail(CS.OverflowException, "Value was either too large or too small for " .. type_words[kind] .. ".")
end

local function parse_int(s, kind)
    if s == nil then return nil, "null" end
    local t = trim_ws(s)
    local sign, digits = t:match("^([+-]?)(%d+)$")
    if not digits then return nil, "format" end
    digits = digits:gsub("^0+(%d)", "%1")
    if kind == "long" or kind == "ulong" then
        if kind == "ulong" then
            if sign == "-" then
                if digits:match("^0+$") then return 0 end
                return nil, "overflow"
            end
            if #digits > 20 or #digits == 20 and digits > "18446744073709551615" then return nil, "overflow" end
            return bignum.toint64(bignum.parse(digits, 10))
        end
        local v = int64.parse(sign .. digits, 10)
        if v == nil then return nil, "overflow" end
        return v
    end
    if #digits > 12 then return nil, "overflow" end
    local v = tonumber(digits)
    if sign == "-" then v = -v end
    local r = int_ranges[kind]
    if v < r[1] or v > r[2] then return nil, "overflow" end
    return v + 0
end

local function parser(kind)
    return function(s)
        local v, err = parse_int(s, kind)
        if v == nil then
            if err == "null" then null_arg("s") end
            if err == "overflow" then overflow_fail(kind) end
            format_fail(s)
        end
        return v
    end, function(s, out)
        local v = parse_int(s, kind)
        if v == nil then
            out.v = 0
            return false
        end
        out.v = v
        return true
    end
end

local function int_class(name, kind)
    local c = rawget(CS, name) or {}
    rawset(CS, name, c)
    c.Parse, c.TryParse = parser(kind)
    return c
end
local Int32 = int_class("Int32", "int")
local Int64 = int_class("Int64", "long")
int_class("Int16", "short")
int_class("Byte", "byte")
int_class("SByte", "sbyte")
int_class("UInt16", "ushort")
int_class("UInt32", "uint")
int_class("UInt64", "ulong")

function Int32.ParseStyle(s, style)
    if s == nil then null_arg("s") end
    if band(style, 512) ~= 0 then
        local t = trim_ws(s)
        if not t:match("^%x+$") then format_fail(s) end
        local v = tonumber(t, 16)
        if v > P32 - 1 then overflow_fail("int") end
        return CS.signed(v)
    end
    return Int32.Parse(s)
end
function Int32.Abs(v) return Math.iabs(v) end
function Int32.IsPow2(v) return v > 0 and band(v, v - 1) == 0 end
function Int32.PopCount(v)
    v = v % P32
    local n = 0
    while v > 0 do
        n = n + v % 2
        v = floor(v / 2)
    end
    return n
end
function Int32.Sign(v)
    if v > 0 then return 1 elseif v < 0 then return -1 end
    return 0
end
function Int64.hash(v)
    local h, l = int64.split(v)
    return CS.signed(bxor(h % P32, l))
end

CS.ULONG_MAX = -1

local Double = rawget(CS, "Double") or {}
CS.Double = Double

local function parse_double(s)
    if s == nil then return nil, "null" end
    local t = trim_ws(s)
    local l = lower(t)
    if l == "nan" then return 0 / 0 end
    if l == "infinity" or l == "+infinity" or t == CS.INF or t == "+" .. CS.INF then return huge end
    if l == "-infinity" or t == "-" .. CS.INF then return -huge end
    local body = t:gsub(",", "")
    if not body:match("^[+-]?%d*%.?%d*[eE]?[+-]?%d*$") then return nil, "format" end
    local mant = body:match("^([+-]?%d*%.?%d*)[eE][+-]?%d+$")
    if not mant then
        mant = body
        if not mant:match("^[+-]?%d*%.?%d*$") then return nil, "format" end
    end
    if not mant:match("%d") then return nil, "format" end
    local v = tonumber(body)
    if v == nil then return nil, "format" end
    return v
end
CS.parseDouble = parse_double

function Double.Parse(s)
    local v, err = parse_double(s)
    if v == nil then
        if err == "null" then null_arg("s") end
        format_fail(s)
    end
    return v
end
Double.ParseProvider = Double.Parse
function Double.TryParse(s, out)
    local v = parse_double(s)
    if v == nil then
        out.v = 0
        return false
    end
    out.v = v
    return true
end
function Double.IsInfinity(d) return d == huge or d == -huge end
function Double.IsFinite(d) return d == d and d ~= huge and d ~= -huge end
function Double.IsInteger(d) return d == floor(d) and d ~= huge and d ~= -huge end
function Double.hash(d)
    if d ~= d then return 0 end
    if d == 0 then return 0 end
    local s = string.pack("<d", d)
    local lo, hi = string.unpack("<I4I4", s)
    return CS.signed(bxor(lo, hi))
end

local Single = rawget(CS, "Single") or {}
CS.Single = Single
function Single.Parse(s) return CS.fround(Double.Parse(s)) end
function Single.TryParse(s, out)
    local ok = Double.TryParse(s, out)
    out.v = CS.fround(out.v)
    return ok
end

local Boolean = rawget(CS, "Boolean") or {}
CS.Boolean = Boolean
function Boolean.Parse(s)
    if s == nil then null_arg("value") end
    local t = lower(trim_ws(s))
    if t == "true" then return true end
    if t == "false" then return false end
    fail(CS.FormatException, "String '" .. s .. "' was not recognized as a valid Boolean.")
end
function Boolean.TryParse(s, out)
    if s == nil then
        out.v = false
        return false
    end
    local t = lower(trim_ws(s))
    if t == "true" or t == "false" then
        out.v = t == "true"
        return true
    end
    out.v = false
    return false
end
function Boolean.CompareTo(a, b)
    if a == b then return 0 end
    return a and 1 or -1
end

local Convert = {}
CS.Convert = Convert

local function convert_round(d, kind)
    if d ~= d then overflow_fail(kind) end
    local r = round_even(d)
    local range = int_ranges[kind]
    if r < range[1] or r > range[2] then overflow_fail(kind) end
    return r + 0
end
function Convert.ToInt32S(s)
    if s == nil then return 0 end
    return Int32.Parse(s)
end
function Convert.ToInt32D(d) return convert_round(d, "int") end
function Convert.ToInt32M(m) return convert_round(CS.Decimal.todouble(CS.Decimal.Round(m, 0)), "int") end
function Convert.ToInt32L(v)
    if int64.cmp(v, -P31) < 0 or int64.cmp(v, P31 - 1) > 0 then overflow_fail("int") end
    return int64.toint(v)
end
function Convert.ToInt32O(o)
    if o == nil then return 0 end
    local t = type(o)
    if t == "number" then return o end
    if t == "string" then return Int32.Parse(o) end
    if t == "boolean" then return o and 1 or 0 end
    local mt = getmetatable(o)
    if mt and mt.__boxtag then
        local tag = mt.__boxtag
        if tag == "d" or tag == "f" then return convert_round(o.v, "int") end
        if tag == "l" or tag == "U" then return Convert.ToInt32L(o.v) end
        return convert_round(o.v, "int")
    end
    if mt == CS.Decimal then return Convert.ToInt32M(o) end
    if mt and mt.__enumbox then return o.v end
    CS.castFail(o, "System.IConvertible")
end
local function parse_base(s, base, bits)
    if s == nil then return 0 end
    local t = s
    if base == 16 then t = t:gsub("^0[xX]", "") end
    local neg = false
    if base == 10 and sub(t, 1, 1) == "-" then
        neg = true
        t = sub(t, 2)
    end
    if t == "" then fail(CS.FormatException, "Could not find any recognizable digits.") end
    local v = 0
    for i = 1, #t do
        local d = tonumber(sub(t, i, i), base)
        if d == nil then fail(CS.FormatException, "Additional non-parsable characters are at the end of the string.") end
        v = v * base + d
    end
    if base == 10 then
        if neg then v = -v end
        if bits == 32 and (v < -P31 or v > P31 - 1) then overflow_fail("int") end
        return v
    end
    if bits == 32 then
        if v > P32 - 1 then overflow_fail("int") end
        return CS.signed(v)
    end
    return int64.fromudouble(v)
end
function Convert.ToInt32Base(s, b) return parse_base(s, b, 32) end
function Convert.ToInt64S(s)
    if s == nil then return 0 end
    return Int64.Parse(s)
end
function Convert.ToInt64D(d)
    if d ~= d or d >= 9223372036854775807 or d < -9223372036854775808 then overflow_fail("long") end
    return int64.fromdouble(round_even(d))
end
function Convert.ToInt64Base(s, b) return parse_base(s, b, 64) end
function Convert.ToDoubleS(s)
    if s == nil then return 0 end
    return Double.Parse(s)
end
function Convert.ToDoubleO(o)
    if o == nil then return 0 end
    local t = type(o)
    if t == "number" then return o end
    if t == "string" then return Double.Parse(o) end
    if t == "boolean" then return o and 1 or 0 end
    local mt = getmetatable(o)
    if mt and mt.__boxtag then
        if mt.__boxtag == "l" then return int64.todouble(o.v) end
        if mt.__boxtag == "U" then return int64.utodouble(o.v) end
        return o.v
    end
    if mt == CS.Decimal then return CS.Decimal.todouble(o) end
    CS.castFail(o, "System.IConvertible")
end
function Convert.ToBooleanS(s)
    if s == nil then return false end
    return Boolean.Parse(s)
end
function Convert.ToCharI(i)
    if i < 0 or i > 65535 then fail(CS.OverflowException, "Value was either too large or too small for a character.") end
    return i
end
function Convert.ToCharS(s)
    if s == nil then null_arg("value") end
    if #s ~= 1 then fail(CS.FormatException, "String must be exactly one character long.") end
    return byte(s)
end
local function to_base(v, base, bits)
    if base == 10 then return CS.str(v) end
    local u
    if bits == 32 then
        u = v < 0 and v + P32 or v
        if base == 16 then return format("%x", u) end
    else
        if base == 16 then return int64.toradix2(v, 4) end
        if base == 8 then return int64.toradix2(v, 3) end
        if base == 2 then return int64.toradix2(v, 1) end
    end
    if u == 0 then return "0" end
    local digits = {}
    while u > 0 do
        digits[#digits + 1] = tostring(u % base)
        u = floor(u / base)
    end
    return concat(digits):reverse()
end
function Convert.ToStringBase(v, b)
    if b ~= 2 and b ~= 8 and b ~= 10 and b ~= 16 then fail(CS.ArgumentException, "Invalid Base.") end
    return to_base(v, b, 32)
end
function Convert.ToStringBaseL(v, b)
    if b ~= 2 and b ~= 8 and b ~= 10 and b ~= 16 then fail(CS.ArgumentException, "Invalid Base.") end
    return to_base(v, b, 64)
end
function Convert.ToByteI(i)
    if i < 0 or i > 255 then overflow_fail("byte") end
    return i
end
function Convert.ToByteS(s)
    if s == nil then return 0 end
    return CS.Byte.Parse(s)
end
function Convert.ToHexString(b)
    local parts = {}
    for i = 0, b.n - 1 do parts[i + 1] = format("%02X", b[i]) end
    return concat(parts)
end

local Decimal = CS.class("System.Decimal")
CS.Decimal = Decimal
local MAXM = bignum.parse("79228162514264337593543950335", 10)
local TEN = bignum.fromnumber(10)
local ZERO_B = bignum.zero()

local tens = {}
local function ten_pow(n)
    local t = tens[n]
    if not t then
        t = bignum.pow(TEN, n)
        tens[n] = t
    end
    return t
end

local function mk(m, s) return setmetatable({ m = m, s = s }, Decimal) end

local function dec_overflow() fail(CS.OverflowException, "Value was either too large or too small for a Decimal.") end

local function rescale_down(m, s, ns, away)
    local d = ten_pow(s - ns)
    local q, r = bignum.divmod(bignum.abs(m), d)
    local twice = bignum.mul(r, bignum.fromnumber(2))
    local c = bignum.cmp(twice, d)
    if c > 0 or c == 0 and (away or bignum.isodd(q)) then q = bignum.add(q, bignum.fromnumber(1)) end
    if m.sign < 0 then q = bignum.neg(q) end
    return q
end

local function normalize(m, s)
    if s > 28 then
        m = rescale_down(m, s, 28, false)
        s = 28
    end
    while bignum.cmp(bignum.abs(m), MAXM) > 0 do
        if s == 0 then dec_overflow() end
        m = rescale_down(m, s, s - 1, false)
        s = s - 1
    end
    return mk(m, s)
end

local function align(a, b)
    if a.s == b.s then return a.m, b.m, a.s end
    if a.s < b.s then return bignum.mul(a.m, ten_pow(b.s - a.s)), b.m, b.s end
    return a.m, bignum.mul(b.m, ten_pow(a.s - b.s)), a.s
end

function Decimal.add(a, b)
    local x, y, s = align(a, b)
    return normalize(bignum.add(x, y), s)
end
function Decimal.sub(a, b)
    local x, y, s = align(a, b)
    return normalize(bignum.sub(x, y), s)
end
function Decimal.mul(a, b)
    return normalize(bignum.mul(a.m, b.m), a.s + b.s)
end
local function div_zero() fail(CS.DivideByZeroException) end
function Decimal.div(a, b)
    if bignum.iszero(b.m) then div_zero() end
    if bignum.iszero(a.m) then return mk(ZERO_B, math.max(a.s - b.s, 0)) end
    local s = a.s - b.s
    local num, den = bignum.abs(a.m), bignum.abs(b.m)
    if s < 0 then
        num = bignum.mul(num, ten_pow(-s))
        s = 0
    end
    local neg = (a.m.sign < 0) ~= (b.m.sign < 0)
    local q, r = bignum.divmod(num, den)
    while not bignum.iszero(r) and s < 28 do
        local nq = bignum.mul(q, TEN)
        local nr10 = bignum.mul(r, TEN)
        local dq, dr = bignum.divmod(nr10, den)
        nq = bignum.add(nq, dq)
        if bignum.cmp(nq, MAXM) > 0 then break end
        q, r = nq, dr
        s = s + 1
    end
    if not bignum.iszero(r) then
        local twice = bignum.mul(r, bignum.fromnumber(2))
        local c = bignum.cmp(twice, den)
        if c > 0 or c == 0 and bignum.isodd(q) then q = bignum.add(q, bignum.fromnumber(1)) end
    end
    if neg then q = bignum.neg(q) end
    return normalize(q, s)
end
function Decimal.mod(a, b)
    if bignum.iszero(b.m) then div_zero() end
    local x, y, s = align(a, b)
    local q = bignum.divmod(bignum.abs(x), bignum.abs(y))
    local r = bignum.sub(bignum.abs(x), bignum.mul(q, bignum.abs(y)))
    if x.sign < 0 then r = bignum.neg(r) end
    return normalize(r, s)
end
function Decimal.neg(a) return mk(bignum.neg(a.m), a.s) end
function Decimal.CompareTo(a, b)
    if b == nil then return 1 end
    local x, y = align(a, b)
    return bignum.cmp(x, y)
end
function Decimal.Equals(a, b)
    if a == nil or b == nil then return a == b end
    if getmetatable(b) ~= Decimal then return false end
    return Decimal.CompareTo(a, b) == 0
end
function Decimal.EqualsN(a, b)
    if a == nil or b == nil then return a == nil and b == nil end
    return Decimal.CompareTo(a, b) == 0
end
function Decimal.hash(a)
    local s = Decimal.tostr(a):gsub("%.?0+$", "")
    return CS.String.hash(s)
end
Decimal.GetHashCode = Decimal.hash
Decimal.__eqcustom = true
function Decimal.fromint(i) return mk(bignum.fromnumber(i), 0) end
function Decimal.fromlong(l) return mk(bignum.fromint64(l), 0) end
function Decimal.fromulong(l) return mk(bignum.parse(int64.tounsigned(l), 10), 0) end
local function parse_plain(str)
    local neg = sub(str, 1, 1) == "-"
    if neg or sub(str, 1, 1) == "+" then str = sub(str, 2) end
    local ip, fp = str:match("^(%d*)%.?(%d*)$")
    local digits = (ip or "") .. (fp or "")
    if digits == "" then digits = "0" end
    local m = bignum.parse(digits, 10)
    if neg then m = bignum.neg(m) end
    return m, #(fp or "")
end
function Decimal.parse(str, scale)
    local m, s = parse_plain(str)
    if scale and scale > s then
        m = bignum.mul(m, ten_pow(scale - s))
        s = scale
    end
    return normalize(m, s)
end
function Decimal.fromdouble(d)
    if d ~= d or d == huge or d == -huge then dec_overflow() end
    if abs(d) >= 7.9228162514264338e28 then dec_overflow() end
    if d == 0 then return mk(ZERO_B, 0) end
    local s = format("%.14e", d)
    local mant, ex = s:match("^(-?[%d.]+)e([-+]%d+)$")
    local m, sc = parse_plain(mant)
    sc = sc - tonumber(ex)
    if sc < 0 then
        m = bignum.mul(m, ten_pow(-sc))
        sc = 0
    end
    while sc > 0 do
        local q, r = bignum.divmod(bignum.abs(m), TEN)
        if not bignum.iszero(r) then break end
        m = m.sign < 0 and bignum.neg(q) or q
        sc = sc - 1
    end
    if sc > 28 then
        m = rescale_down(m, sc, 28, false)
        sc = 28
    end
    return normalize(m, sc)
end
function Decimal.todouble(a)
    return tonumber(Decimal.tostr(a))
end
local function truncate_int(a)
    if a.s == 0 then return a.m end
    local q = bignum.divmod(bignum.abs(a.m), ten_pow(a.s))
    if a.m.sign < 0 then q = bignum.neg(q) end
    return q
end
function Decimal.toint(a)
    local v = bignum.tonumber(truncate_int(a))
    if v < -P31 or v > P31 - 1 then overflow_fail("int") end
    return v
end
function Decimal.tolong(a)
    local t = truncate_int(a)
    if bignum.cmp(t, bignum.parse("9223372036854775807", 10)) > 0 or bignum.cmp(t, bignum.parse("-9223372036854775808", 10)) < 0 then
        overflow_fail("long")
    end
    return bignum.toint64(t)
end
function Decimal.toulong(a)
    local t = truncate_int(a)
    if t.sign < 0 then overflow_fail("ulong") end
    return bignum.toint64(t)
end
function Decimal.tostr(a)
    local digits = bignum.tostring(bignum.abs(a.m))
    local s = a.s
    if s > 0 then
        if #digits <= s then digits = rep("0", s - #digits + 1) .. digits end
        digits = sub(digits, 1, #digits - s) .. "." .. sub(digits, #digits - s + 1)
    end
    if a.m.sign < 0 then digits = "-" .. digits end
    return digits
end
Decimal.ToString = Decimal.tostr
function Decimal.digits(a)
    local d = bignum.tostring(bignum.abs(a.m))
    return { d = d, e = -a.s, scale = a.s }
end
function Decimal.isNeg(a) return a.m.sign < 0 end
local function dec_round(a, digits, mode)
    if digits < 0 or digits > 28 then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "Decimal can only round to between 0 and 28 digits of precision.")
        e._param = "decimals"
        CS.throwAt(e, 4)
    end
    if a.s <= digits then return a end
    local m
    if mode == 0 or mode == nil then
        m = rescale_down(a.m, a.s, digits, false)
    elseif mode == 1 then
        m = rescale_down(a.m, a.s, digits, true)
    else
        local d = ten_pow(a.s - digits)
        local q, r = bignum.divmod(bignum.abs(a.m), d)
        local neg = a.m.sign < 0
        local up = not bignum.iszero(r) and ((mode == 3 and neg) or (mode == 4 and not neg))
        if up then q = bignum.add(q, bignum.fromnumber(1)) end
        m = neg and bignum.neg(q) or q
    end
    return mk(m, digits)
end
function Decimal.Round(a, digits) return dec_round(a, digits, 0) end
function Decimal.RoundMode(a, digits, mode) return dec_round(a, digits, mode) end
function Decimal.Truncate(a) return mk(truncate_int(a), 0) end
function Decimal.Floor(a)
    local t = truncate_int(a)
    if a.m.sign < 0 and Decimal.CompareTo(mk(t, 0), a) ~= 0 then t = bignum.sub(t, bignum.fromnumber(1)) end
    return mk(t, 0)
end
function Decimal.Ceiling(a)
    local t = truncate_int(a)
    if a.m.sign > 0 and Decimal.CompareTo(mk(t, 0), a) ~= 0 then t = bignum.add(t, bignum.fromnumber(1)) end
    return mk(t, 0)
end
function Decimal.Abs(a) return mk(bignum.abs(a.m), a.s) end
function Decimal.Sign(a) return a.m.sign end
function Decimal.Max(a, b) return Decimal.CompareTo(a, b) >= 0 and a or b end
function Decimal.Min(a, b) return Decimal.CompareTo(a, b) <= 0 and a or b end
local function parse_decimal(s)
    if s == nil then return nil, "null" end
    local t = trim_ws(s):gsub(",", "")
    if not t:match("^[+-]?%d*%.?%d*$") or not t:match("%d") then return nil, "format" end
    local m, sc = parse_plain(t)
    if sc > 28 then
        m = rescale_down(m, sc, 28, false)
        sc = 28
    end
    if bignum.cmp(bignum.abs(m), MAXM) > 0 then return nil, "overflow" end
    return mk(m, sc)
end
function Decimal.Parse(s)
    local v, err = parse_decimal(s)
    if v == nil then
        if err == "null" then null_arg("s") end
        if err == "overflow" then dec_overflow() end
        format_fail(s)
    end
    return v
end
function Decimal.TryParse(s, out)
    local v = parse_decimal(s)
    if v == nil then
        out.v = mk(ZERO_B, 0)
        return false
    end
    out.v = v
    return true
end
Decimal.__index = Decimal
Decimal.__tostring = Decimal.tostr
CS.setup(Decimal, CS.ValueType, { CS.IComparable, CS.IFormattable }, { kind = "struct", full = "System.Decimal" })
Decimal.__byvalue = nil
Decimal.__eqcustom = true
Decimal.__prim = nil
Decimal.Zero = mk(ZERO_B, 0)
Decimal.One = mk(bignum.fromnumber(1), 0)
Decimal.MinusOne = mk(bignum.fromnumber(-1), 0)
Decimal.MaxValue = mk(MAXM, 0)
Decimal.MinValue = mk(bignum.neg(MAXM), 0)
Decimal.__default = function() return Decimal.Zero end
function Decimal.Equals2(a, b) return Decimal.Equals(a, b) end

local BigInteger = CS.class("System.Numerics.BigInteger")
CS.BigInteger = BigInteger
local function big(b) return setmetatable({ b = b }, BigInteger) end
local function to_big(v)
    if type(v) == "table" and getmetatable(v) == BigInteger then return v.b end
    if type(v) == "number" then return bignum.fromnumber(v) end
    return bignum.fromint64(v)
end
BigInteger.Zero = big(bignum.zero())
BigInteger.One = big(bignum.fromnumber(1))
BigInteger.MinusOne = big(bignum.fromnumber(-1))
function BigInteger.initInt(self, v)
    self.b = bignum.fromnumber(v)
    return self
end
function BigInteger.initLong(self, v)
    self.b = bignum.fromint64(v)
    return self
end
function BigInteger.initDouble(self, d)
    self.b = bignum.fromnumber(d >= 0 and floor(d) or -floor(-d))
    return self
end
function BigInteger.get_IsZero(a) return bignum.iszero(a.b) end
function BigInteger.get_IsOne(a) return bignum.cmp(a.b, bignum.fromnumber(1)) == 0 end
function BigInteger.get_IsEven(a) return not bignum.isodd(a.b) end
function BigInteger.get_Sign(a) return a.b.sign end
function BigInteger.Parse(s)
    if s == nil then null_arg("value") end
    local t = trim_ws(s)
    if not t:match("^[+-]?%d+$") then format_fail(s) end
    if sub(t, 1, 1) == "+" then t = sub(t, 2) end
    return big(bignum.parse(t, 10))
end
function BigInteger.TryParse(s, out)
    if s == nil or not trim_ws(s):match("^[+-]?%d+$") then
        out.v = BigInteger.Zero
        return false
    end
    out.v = BigInteger.Parse(s)
    return true
end
function BigInteger.Pow(a, e)
    if e < 0 then fail(CS.ArgumentOutOfRangeException, nil) end
    return big(bignum.pow(a.b, e))
end
function BigInteger.Abs(a) return big(bignum.abs(a.b)) end
function BigInteger.Max(a, b) return bignum.cmp(a.b, b.b) >= 0 and a or b end
function BigInteger.Min(a, b) return bignum.cmp(a.b, b.b) <= 0 and a or b end
local function bdivmod(a, b)
    if bignum.iszero(b) then fail(CS.DivideByZeroException) end
    local q, r = bignum.divmod(bignum.abs(a), bignum.abs(b))
    if (a.sign < 0) ~= (b.sign < 0) then q = bignum.neg(q) end
    if a.sign < 0 then r = bignum.neg(r) end
    return q, r
end
function BigInteger.GreatestCommonDivisor(a, b)
    local x, y = bignum.abs(a.b), bignum.abs(b.b)
    while not bignum.iszero(y) do
        local _, r = bignum.divmod(x, y)
        x, y = y, r
    end
    return big(x)
end
function BigInteger.ModPow(v, e, m)
    local result = bignum.fromnumber(1)
    local base = select(2, bdivmod(v.b, m.b))
    local ex = e.b
    local two = bignum.fromnumber(2)
    while not bignum.iszero(ex) do
        if bignum.isodd(ex) then result = select(2, bdivmod(bignum.mul(result, base), m.b)) end
        base = select(2, bdivmod(bignum.mul(base, base), m.b))
        ex = bignum.divmod(ex, two)
    end
    return big(result)
end
function BigInteger.Remainder(a, b) return big(select(2, bdivmod(a.b, b.b))) end
function BigInteger.DivRem(a, b, out)
    local q, r = bdivmod(a.b, b.b)
    out.v = big(r)
    return big(q)
end
function BigInteger.Log10(a) return Math.Log10(bignum.tonumber(a.b)) end
function BigInteger.ToString(a) return bignum.tostring(a.b) end
function BigInteger.ToStringFormat(a, f)
    local u = upper(sub(f or "", 1, 1))
    if u == "X" then return upper(bignum.toradix(a.b, 16)) end
    if u == "N" then return CS.fmtNumber(bignum.tonumber(a.b), "double", f) end
    return bignum.tostring(a.b)
end
function BigInteger.CompareTo(a, b) return bignum.cmp(a.b, to_big(b)) end
function BigInteger.Equals(a, b)
    if type(b) ~= "table" or getmetatable(b) ~= BigInteger then return false end
    return bignum.cmp(a.b, b.b) == 0
end
function BigInteger.GetHashCode(a) return CS.String.hash(bignum.tostring(a.b)) end
function BigInteger.op_Addition(a, b) return big(bignum.add(a.b, b.b)) end
function BigInteger.op_Subtraction(a, b) return big(bignum.sub(a.b, b.b)) end
function BigInteger.op_Multiply(a, b) return big(bignum.mul(a.b, b.b)) end
function BigInteger.op_Division(a, b) return big((bdivmod(a.b, b.b))) end
function BigInteger.op_Modulus(a, b) return big(select(2, bdivmod(a.b, b.b))) end
function BigInteger.op_UnaryNegation(a) return big(bignum.neg(a.b)) end
function BigInteger.op_Increment(a) return big(bignum.add(a.b, bignum.fromnumber(1))) end
function BigInteger.op_Decrement(a) return big(bignum.sub(a.b, bignum.fromnumber(1))) end
function BigInteger.op_LeftShift(a, n) return big(bignum.mul(a.b, bignum.pow(bignum.fromnumber(2), n))) end
function BigInteger.op_RightShift(a, n)
    local d = bignum.pow(bignum.fromnumber(2), n)
    local q, r = bignum.divmod(bignum.abs(a.b), d)
    if a.b.sign < 0 then
        q = bignum.neg(q)
        if not bignum.iszero(r) then q = bignum.sub(q, bignum.fromnumber(1)) end
    end
    return big(q)
end
function BigInteger.op_LessThan(a, b) return bignum.cmp(a.b, b.b) < 0 end
function BigInteger.op_GreaterThan(a, b) return bignum.cmp(a.b, b.b) > 0 end
function BigInteger.op_LessThanOrEqual(a, b) return bignum.cmp(a.b, b.b) <= 0 end
function BigInteger.op_GreaterThanOrEqual(a, b) return bignum.cmp(a.b, b.b) >= 0 end
function BigInteger.op_Equality(a, b) return bignum.cmp(a.b, b.b) == 0 end
function BigInteger.op_Inequality(a, b) return bignum.cmp(a.b, b.b) ~= 0 end
BigInteger.op_Implicit_int_BigInteger = function(v) return big(bignum.fromnumber(v)) end
BigInteger.op_Implicit_long_BigInteger = function(v) return big(bignum.fromint64(v)) end
BigInteger.op_Implicit_ulong_BigInteger = function(v) return big(bignum.parse(int64.tounsigned(v), 10)) end
BigInteger.op_Explicit_double_BigInteger = function(d) return big(bignum.fromnumber(d >= 0 and floor(d) or -floor(-d))) end
BigInteger.op_Explicit_BigInteger_int = function(a)
    local v = bignum.tonumber(a.b)
    if v < -P31 or v > P31 - 1 then overflow_fail("int") end
    return v
end
BigInteger.op_Explicit_BigInteger_long = function(a) return bignum.toint64(a.b) end
BigInteger.op_Explicit_BigInteger_double = function(a) return tonumber(bignum.tostring(a.b)) end
CS.setup(BigInteger, CS.ValueType, { CS.IComparable, CS.IFormattable }, { kind = "struct", full = "System.Numerics.BigInteger" })
BigInteger.__byvalue = nil
BigInteger.__eqcustom = true
BigInteger.__default = function() return BigInteger.Zero end

local BitConverter = {}
CS.BitConverter = BitConverter
function BitConverter.DoubleToInt64Bits(d)
    local lo, hi = string.unpack("<I4i4", string.pack("<d", d))
    return int64.make(hi, lo)
end
function BitConverter.Int64BitsToDouble(v)
    local hi, lo = int64.split(v)
    return (string.unpack("<d", string.pack("<I4i4", lo, hi)))
end

local Random = CS.class("System.Random")
CS.Random = Random
local MBIG, MSEED = 2147483647, 161803398

local function seed_random(self, seed)
    local sa = {}
    for i = 0, 55 do sa[i] = 0 end
    local subtraction = seed == -P31 and P31 - 1 or abs(seed)
    local mj = MSEED - subtraction
    sa[55] = mj
    local mk = 1
    local ii = 0
    for _ = 1, 54 do
        ii = ii + 21
        if ii >= 55 then ii = ii - 55 end
        sa[ii] = mk
        mk = mj - mk
        if mk < 0 then mk = mk + MBIG end
        mj = sa[ii]
    end
    for _ = 1, 4 do
        for i = 1, 55 do
            local n = i + 30
            if n >= 55 then n = n - 55 end
            local v = sa[i] - sa[1 + n]
            if v < 0 then v = v + MBIG end
            sa[i] = v
        end
    end
    self.sa = sa
    self.inext = 0
    self.inextp = 21
    return self
end

local function sample_int(self)
    local sa = self.sa
    local inext = self.inext + 1
    if inext >= 56 then inext = 1 end
    local inextp = self.inextp + 1
    if inextp >= 56 then inextp = 1 end
    local r = sa[inext] - sa[inextp]
    if r == MBIG then r = r - 1 end
    if r < 0 then r = r + MBIG end
    sa[inext] = r
    self.inext = inext
    self.inextp = inextp
    return r
end
local INV = 1.0 / MBIG
local function sample(self) return sample_int(self) * INV end

local seed_counter = 0
function Random.init(self)
    seed_counter = seed_counter + 1
    local t = (os.epoch and os.epoch("utc") or os.time() * 1000) + seed_counter * 7919
    return seed_random(self, t % P31)
end
function Random.initSeed(self, seed) return seed_random(self, seed) end
local shared
function Random.getShared()
    if not shared then shared = Random.init(setmetatable({}, Random)) end
    return shared
end
function Random.Next(self) return sample_int(self) end
function Random.NextMax(self, max)
    if max < 0 then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "'" .. max .. "' must be a non-negative value.")
        e._param = "maxValue"
        e._value, e._hasValue = max, true
        CS.throwAt(e, 3)
    end
    return CS.d2i(sample(self) * max)
end
local function large_sample(self)
    local result = sample_int(self)
    local negative = sample_int(self) % 2 == 0
    if negative then result = -result end
    local d = result
    d = d + (MBIG - 1)
    d = d / (2 * MBIG - 1)
    return d
end
function Random.NextRange(self, min, max)
    if min > max then
        local e = CS.newEx(CS.ArgumentOutOfRangeException, "'" .. min .. "' must be less than or equal to '" .. max .. "'.")
        e._param = "minValue"
        e._value, e._hasValue = min, true
        CS.throwAt(e, 3)
    end
    local range = max - min
    if range <= MBIG then return CS.d2i(sample(self) * range) + min end
    return CS.d2i(floor(large_sample(self) * range) + min)
end
function Random.NextDouble(self) return sample(self) end
function Random.NextSingle(self) return CS.fround(sample(self)) end
function Random.NextBytes(self, buf)
    for i = 0, buf.n - 1 do buf[i] = sample_int(self) % 256 end
end
local function next_uint64(self)
    local a = CS.d2i(sample(self) * 4194304)
    local b = CS.d2i(sample(self) * 4194304)
    local c = CS.d2i(sample(self) * 1048576)
    local lo = a + (b % 1024) * 4194304
    local hi = floor(b / 1024) + c * 4096
    return int64.make(hi, lo)
end
local function log2_ceiling(v)
    local d = int64.utodouble(v)
    local bits = 0
    while 2 ^ bits < d do bits = bits + 1 end
    return bits
end
local function next_int64_range(self, min, max)
    local range = int64.sub(max, min)
    if int64.ucmp(range, 1) > 0 then
        local bits = log2_ceiling(range)
        while true do
            local r = int64.ushr(next_uint64(self), 64 - bits)
            if int64.ucmp(r, range) < 0 then return int64.add(r, min) end
        end
    end
    return min
end
function Random.NextInt64(self) return next_int64_range(self, 0, int64.MAX) end
function Random.NextInt64Max(self, max) return next_int64_range(self, 0, max) end
function Random.NextInt64Range(self, min, max) return next_int64_range(self, min, max) end
function Random.Shuffle(self, arr)
    local n = arr.n
    for i = 0, n - 2 do
        local j = Random.NextRange(self, i, n)
        if j ~= i then arr[i], arr[j] = arr[j], arr[i] end
    end
end
function Random.GetItems(self, choices, length)
    local t = { n = length }
    for i = 0, length - 1 do t[i] = choices[Random.NextMax(self, choices.n)] end
    return setmetatable(t, getmetatable(choices))
end
CS.setup(Random, CS.Object, {}, { kind = "class", full = "System.Random" })

local function enum_class(t)
    local c = t.cls
    if c and c.__ci == false and c.__clinit then c.__clinit() end
    return c
end
local function enum_value_of(c, name, ignore_case)
    local names, values = c.__names, c.__values
    for i = 1, #names do
        if names[i] == name or ignore_case and lower(names[i]) == lower(name) then return values[i] end
    end
    return nil
end
local function enum_parse(t, s, ignore_case)
    local c = enum_class(t)
    if s == nil then null_arg("value") end
    local str = trim_ws(s)
    if str:match("^[+-]?%d+$") then return tonumber(str) end
    local total = 0
    for part in (str .. ","):gmatch("([^,]*),") do
        local name = trim_ws(part)
        local v = enum_value_of(c, name, ignore_case)
        if v == nil then return nil end
        total = total + v
    end
    return total
end
function CS.EnumParse(t, s, ignore_case)
    local v = enum_parse(t, s, ignore_case)
    if v == nil then fail(CS.ArgumentException, "Requested value '" .. s .. "' was not found.") end
    return v
end
function CS.EnumTryParse(t, s, out)
    local ok, v = pcall(enum_parse, t, s, false)
    if ok and v ~= nil then
        out.v = v
        return true
    end
    out.v = 0
    return false
end
function CS.EnumIsDefined(t, v)
    local c = enum_class(t)
    if type(v) == "string" then return enum_value_of(c, v, false) ~= nil end
    v = CS.unboxed(v)
    for _, x in ipairs(c.__values) do
        if x == v then return true end
    end
    return false
end
function CS.EnumGetValues(t)
    local c = enum_class(t)
    local list = {}
    for i, v in ipairs(c.__values) do list[i] = v end
    table.sort(list, function(a, b) return (a < 0 and a + P32 or a) < (b < 0 and b + P32 or b) end)
    local out = { n = 0 }
    local last
    for _, v in ipairs(list) do
        if v ~= last then
            out[out.n] = v
            out.n = out.n + 1
            last = v
        end
    end
    return setmetatable(out, CS.arrayMt(c.__name .. "[]"))
end
function CS.EnumGetValuesT(t)
    local arr = CS.EnumGetValues(t)
    local c = enum_class(t)
    for i = 0, arr.n - 1 do arr[i] = CS.boxEnum(arr[i], c) end
    return arr
end
function CS.EnumGetNames(t)
    local c = enum_class(t)
    local pairs_ = {}
    for i, v in ipairs(c.__values) do pairs_[i] = { v, c.__names[i], i } end
    table.sort(pairs_, function(a, b)
        local x, y = a[1] < 0 and a[1] + P32 or a[1], b[1] < 0 and b[1] + P32 or b[1]
        if x ~= y then return x < y end
        return a[3] < b[3]
    end)
    local out = { n = #pairs_ }
    for i, p in ipairs(pairs_) do out[i - 1] = p[2] end
    return setmetatable(out, CS.arrayMt("System.String[]"))
end
function CS.EnumGetName(t, v)
    local c = enum_class(t)
    v = CS.unboxed(v)
    for i, x in ipairs(c.__values) do
        if x == v then return c.__names[i] end
    end
    return nil
end
function CS.EnumHasFlag(v, flag)
    if flag == nil then null_arg("flag") end
    local f = CS.unboxed(flag)
    return band(CS.unboxed(v), f) == f
end
function CS.EnumCompare(a, b)
    local x = CS.unboxed(a)
    local y = CS.unboxed(b)
    if y == nil then return 1 end
    if x < y then return -1 elseif x > y then return 1 end
    return 0
end
local Enum = CS.class("System.Enum")
CS.Enum = Enum
CS.setup(Enum, CS.ValueType, { CS.IComparable, CS.IFormattable }, { kind = "class", full = "System.Enum", abstract = true })

local Guid = CS.class("System.Guid")
CS.Guid = Guid
local function hex(n, digits) return format("%0" .. digits .. "x", n) end
function Guid.NewGuid()
    local r = CS.Random.getShared()
    local parts = {}
    for i = 1, 16 do parts[i] = r:NextMax(256) end
    parts[7] = band(parts[7], 15) + 64
    parts[9] = band(parts[9], 63) + 128
    return setmetatable({ b = parts }, Guid)
end
function Guid.ToString(g)
    local b = g.b
    local function bytes(i, j)
        local s = {}
        for k = i, j do s[#s + 1] = hex(b[k], 2) end
        return concat(s)
    end
    return bytes(1, 4) .. "-" .. bytes(5, 6) .. "-" .. bytes(7, 8) .. "-" .. bytes(9, 10) .. "-" .. bytes(11, 16)
end
function Guid.Equals(a, b)
    if type(b) ~= "table" or getmetatable(b) ~= Guid then return false end
    return Guid.ToString(a) == Guid.ToString(b)
end
function Guid.GetHashCode(g) return CS.String.hash(Guid.ToString(g)) end
CS.setup(Guid, CS.ValueType, {}, { kind = "struct", full = "System.Guid" })
Guid.__byvalue = nil
Guid.__eqcustom = true
local zeros = {}
for i = 1, 16 do zeros[i] = 0 end
Guid.Empty = setmetatable({ b = zeros }, Guid)
Guid.__default = function() return Guid.Empty end

return CS
