-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's math package. The functions follow Go's own algorithms step by step, so results match Go's to the bit.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local type = type
local floor, ceil, abs, sqrt, huge = math.floor, math.ceil, math.abs, math.sqrt, math.huge
local mfrexp, msin, mcos, mtan, mfmod = math.frexp, math.sin, math.cos, math.tan, math.fmod
local spack, sunpack = string.pack, string.unpack

local NaN = 0 / 0
local Pi = 3.14159265358979323846
local Pi2 = 1.5707963267948966
local Pi4 = 0.7853981633974483
local Ln2 = 0.6931471805599453
local TWO32 = 4294967296

local M = {}

local function words(f) return sunpack(">I4I4", spack(">d", f)) end
local function fromwords(hi, lo) return (sunpack(">d", spack(">I4I4", hi, lo))) end

local function isnan(x) return x ~= x end
local function isinf(x) return x == huge or x == -huge end

local function num(x)
    if type(x) == "table" then return R.tofloat(x) end
    return x
end

local function frexp(f)
    if f == 0 or f ~= f or f == huge or f == -huge then return f, 0 end
    local m, e = mfrexp(f)
    return m, e
end

local function ldexp(frac, e)
    if frac == 0 or frac ~= frac or frac == huge or frac == -huge then return frac end
    local m, e0 = mfrexp(frac)
    local E = e + e0
    if E > 1024 then return frac < 0 and -huge or huge end
    if E < -1080 then return 0 end
    if E == 1024 then return (m * 2) * 2 ^ 1023 end
    if E < -1021 then return (m * 2 ^ -1000) * 2 ^ (E + 1000) end
    return m * 2 ^ E
end

local function trunc(x)
    if x >= 0 then return floor(x) end
    return ceil(x)
end

local function modf(f)
    if f < 1 then
        if f < 0 then
            local i, fr = modf(-f)
            return -i, -fr
        end
        if f == 0 then return f, f end
        return 0, f
    end
    local i = floor(f)
    return i, f - i
end

M.Frexp = frexp
M.Ldexp = function(frac, e) return ldexp(frac, num(e)) end
M.Modf = modf
M.Trunc = function(x) if isnan(x) or isinf(x) then return x end return trunc(x) end
M.Floor = function(x) if isnan(x) or isinf(x) then return x end return floor(x) end
M.Ceil = function(x) if isnan(x) or isinf(x) then return x end return ceil(x) end
M.Abs = function(x) return abs(x) end
M.Sqrt = function(x) return sqrt(x) end
M.NaN = function() return NaN end
M.IsNaN = isnan
M.Inf = function(sign) if num(sign) >= 0 then return huge end return -huge end
M.Signbit = function(x) return x < 0 end

function M.IsInf(f, sign)
    sign = num(sign)
    return (sign >= 0 and f == huge) or (sign <= 0 and f == -huge)
end

function M.Copysign(f, sign)
    if (sign < 0) ~= (f < 0) then return -f end
    return f
end

function M.Round(x)
    if isnan(x) or isinf(x) then return x end
    local t = trunc(x)
    if abs(x - t) >= 0.5 then
        if x < 0 then return t - 1 end
        return t + 1
    end
    return t
end

function M.RoundToEven(x)
    if isnan(x) or isinf(x) then return x end
    local t = trunc(x)
    local d = abs(x - t)
    if d > 0.5 or (d == 0.5 and t % 2 ~= 0) then
        if x < 0 then return t - 1 end
        return t + 1
    end
    return t
end

function M.Max(x, y)
    if x == huge or y == huge then return huge end
    if isnan(x) or isnan(y) then return NaN end
    if x > y then return x end
    return y
end

function M.Min(x, y)
    if x == -huge or y == -huge then return -huge end
    if isnan(x) or isnan(y) then return NaN end
    if x < y then return x end
    return y
end

function M.Dim(x, y)
    local v = x - y
    if v <= 0 then return 0 end
    return v
end

function M.Mod(x, y)
    if y == 0 or isinf(x) or isnan(x) or isnan(y) then return NaN end
    if isinf(y) then return x end
    return mfmod(x, y)
end

local HalfMax = 1.7976931348623157e308 / 2

function M.Remainder(x, y)
    if isnan(x) or isnan(y) or isinf(x) or y == 0 then return NaN end
    if isinf(y) then return x end
    local sign = false
    if x < 0 then
        x = -x
        sign = true
    end
    if y < 0 then y = -y end
    if x == y then return 0 end
    if y <= HalfMax then x = mfmod(x, y + y) end
    if y < 4.45014771701440276618e-308 then
        if x + x > y then
            x = x - y
            if x + x >= y then x = x - y end
        end
    else
        local yHalf = 0.5 * y
        if x > yHalf then
            x = x - y
            if x >= yHalf then x = x - y end
        end
    end
    if sign then x = -x end
    return x
end

local Ln2Hi = 6.93147180369123816490e-01
local Ln2Lo = 1.90821492927058770002e-10

local function expmulti(hi, lo, k)
    local P1 = 1.66666666666666657415e-01
    local P2 = -2.77777777770155933842e-03
    local P3 = 6.61375632143793436117e-05
    local P4 = -1.65339022054652515390e-06
    local P5 = 4.13813679705723846039e-08
    local r = hi - lo
    local t = r * r
    local c = r - t * (P1 + t * (P2 + t * (P3 + t * (P4 + t * P5))))
    local y = 1 - ((lo - (r * c) / (2 - c)) - hi)
    return ldexp(y, k)
end

local function exp(x)
    if isnan(x) or x == huge then return x end
    if x == -huge then return 0 end
    if x > 7.09782712893383973096e+02 then return huge end
    if x < -7.45133219101941108420e+02 then return 0 end
    if -3.725290298461914e-09 < x and x < 3.725290298461914e-09 then return 1 + x end
    local k = 0
    if x < 0 then k = trunc(1.44269504088896338700e+00 * x - 0.5)
    elseif x > 0 then k = trunc(1.44269504088896338700e+00 * x + 0.5) end
    local hi = x - k * Ln2Hi
    local lo = k * Ln2Lo
    return expmulti(hi, lo, k)
end
M.Exp = exp

function M.Exp2(x)
    if isnan(x) or x == huge then return x end
    if x == -huge then return 0 end
    if x > 1.0239999999999999e+03 then return huge end
    if x < -1.0740e+03 then return 0 end
    local n = 0
    if x > 0 then n = trunc(x + 0.5) elseif x < 0 then n = trunc(x - 0.5) end
    local t = x - n
    local hi = t * Ln2Hi
    local lo = -t * Ln2Lo
    return expmulti(hi, lo, n)
end

local function log(x)
    if isnan(x) or x == huge then return x end
    if x < 0 then return NaN end
    if x == 0 then return -huge end
    local f1, ki = mfrexp(x)
    if f1 < 0.70710678118654752440 then
        f1 = f1 * 2
        ki = ki - 1
    end
    local f = f1 - 1
    local k = ki
    local s = f / (2 + f)
    local s2 = s * s
    local s4 = s2 * s2
    local t1 = s2 * (6.666666666666735130e-01 + s4 * (2.857142874366239149e-01 + s4 * (1.818357216161805012e-01 + s4 * 1.479819860511658591e-01)))
    local t2 = s4 * (3.999999999940941908e-01 + s4 * (2.222219843214978396e-01 + s4 * 1.531383769920937332e-01))
    local Rr = t1 + t2
    local hfsq = 0.5 * f * f
    return k * Ln2Hi - ((hfsq - (s * (hfsq + Rr) + k * Ln2Lo)) - f)
end
M.Log = log

function M.Log10(x) return log(x) * 0.43429448190325182765 end

function M.Log2(x)
    local frac, e = frexp(x)
    if frac == 0.5 then return e - 1 end
    return log(frac) * 1.44269504088896340736 + e
end

local function log1p(x)
    if x < -1 or x ~= x then return NaN end
    if x == -1 then return -huge end
    if x == huge then return huge end
    local absx = abs(x)
    local f, k, c = 0, 1, 0
    local iuZero = false
    if absx < 4.142135623730950488017e-01 then
        if absx < 1.862645149230957e-09 then
            if absx < 5.551115123125783e-17 then return x end
            return x - x * x * 0.5
        end
        if x > -2.928932188134524755992e-01 then
            k = 0
            f = x
        end
    end
    if k ~= 0 then
        local u, hi, lo
        if absx < 9007199254740992 then
            u = 1.0 + x
            hi, lo = words(u)
            k = floor(hi / 1048576) - 1023
            if k > 0 then c = 1.0 - (u - x) else c = x - (u - 1.0) end
            c = c / u
        else
            u = x
            hi, lo = words(u)
            k = floor(hi / 1048576) - 1023
            c = 0
        end
        local mh = hi % 1048576
        if mh < 0x6a09e or (mh == 0x6a09e and lo < 0x667f3bcd) then
            u = fromwords(mh + 0x3ff00000, lo)
            iuZero = mh == 0 and lo == 0
        else
            k = k + 1
            u = fromwords(mh + 0x3fe00000, lo)
            iuZero = (1048576 - mh) * TWO32 - lo < 4
        end
        f = u - 1.0
    end
    local hfsq = 0.5 * f * f
    if iuZero then
        if f == 0 then
            if k == 0 then return 0 end
            c = c + k * Ln2Lo
            return k * Ln2Hi + c
        end
        local Rr = hfsq * (1.0 - 0.66666666666666666 * f)
        if k == 0 then return f - Rr end
        return k * Ln2Hi - ((Rr - (k * Ln2Lo + c)) - f)
    end
    local s = f / (2.0 + f)
    local z = s * s
    local Rr = z * (6.666666666666735130e-01 + z * (3.999999999940941908e-01 + z * (2.857142874366239149e-01 + z * (2.222219843214978396e-01 + z * (1.818357216161805012e-01 + z * (1.531383769920937332e-01 + z * 1.479819860511658591e-01))))))
    if k == 0 then return f - (hfsq - s * (hfsq + Rr)) end
    return k * Ln2Hi - ((hfsq - (s * (hfsq + Rr) + (k * Ln2Lo + c))) - f)
end
M.Log1p = log1p

function M.Expm1(x)
    if x == huge or isnan(x) then return x end
    if x == -huge then return -1 end
    local absx, sign = x, false
    if x < 0 then
        absx = -absx
        sign = true
    end
    if absx >= 3.88162421113569373274e+01 then
        if sign then return -1 end
        if absx >= 7.09782712893383973096e+02 then return huge end
    end
    local c, k = 0, 0
    if absx > 3.46573590279972654709e-01 then
        local hi, lo
        if absx < 1.03972077083991796413e+00 then
            if not sign then
                hi = x - Ln2Hi
                lo = Ln2Lo
                k = 1
            else
                hi = x + Ln2Hi
                lo = -Ln2Lo
                k = -1
            end
        else
            if not sign then k = trunc(1.44269504088896338700e+00 * x + 0.5)
            else k = trunc(1.44269504088896338700e+00 * x - 0.5) end
            hi = x - k * Ln2Hi
            lo = k * Ln2Lo
        end
        x = hi - lo
        c = (hi - x) - lo
    elseif absx < 5.551115123125783e-17 then
        return x
    end
    local hfx = 0.5 * x
    local hxs = x * hfx
    local r1 = 1 + hxs * (-3.33333333333331316428e-02 + hxs * (1.58730158725481460165e-03 + hxs * (-7.93650757867487942473e-05 + hxs * (4.00821782732936239552e-06 + hxs * -2.01099218183624371326e-07))))
    local t = 3 - r1 * hfx
    local e = hxs * ((r1 - t) / (6.0 - x * t))
    if k == 0 then return x - (x * e - hxs) end
    e = x * (e - c) - c
    e = e - hxs
    if k == -1 then return 0.5 * (x - e) - 0.5 end
    if k == 1 then
        if x < -0.25 then return -2 * (e - (x + 0.5)) end
        return 1 + 2 * (x - e)
    end
    if k <= -2 or k > 56 then
        local y = 1 - (e - x)
        if k == 1024 then
            y = y * 2 * 2 ^ 1023
        else
            y = y * 2 ^ k
        end
        return y - 1
    end
    if k < 20 then
        local tt = 1 - 2 ^ -k
        local y = tt - (e - x)
        return y * 2 ^ k
    end
    local tt = 2 ^ -k
    local y = x - (e + tt)
    y = y + 1
    return y * 2 ^ k
end

local function pow(x, y)
    if y == 0 or x == 1 then return 1 end
    if y == 1 then return x end
    if isnan(x) or isnan(y) then return NaN end
    if x == 0 then
        if y < 0 then return huge end
        if y > 0 then return 0 end
    end
    if isinf(y) then
        if x == -1 then return 1 end
        if (abs(x) < 1) == (y == huge) then return 0 end
        return huge
    end
    if isinf(x) then
        if x == -huge then return pow(1 / x, -y) end
        if y < 0 then return 0 end
        if y > 0 then return huge end
    end
    if y == 0.5 then return sqrt(x) end
    if y == -0.5 then return 1 / sqrt(x) end
    local yi, yf = modf(abs(y))
    if yf ~= 0 and x < 0 then return NaN end
    if yi >= 9223372036854775808 then
        if x == -1 then return 1 end
        if (abs(x) < 1) == (y > 0) then return 0 end
        return huge
    end
    local a1, ae = 1.0, 0
    if yf ~= 0 then
        if yf > 0.5 then
            yf = yf - 1
            yi = yi + 1
        end
        a1 = exp(yf * log(x))
    end
    local x1, xe = frexp(x)
    local i = yi
    while i ~= 0 do
        if xe < -4096 or 4096 < xe then
            ae = ae + xe
            break
        end
        if i % 2 == 1 then
            a1 = a1 * x1
            ae = ae + xe
        end
        x1 = x1 * x1
        xe = xe * 2
        if x1 < 0.5 then
            x1 = x1 + x1
            xe = xe - 1
        end
        i = floor(i / 2)
    end
    if y < 0 then
        a1 = 1 / a1
        ae = -ae
    end
    return ldexp(a1, ae)
end
M.Pow = pow

local pow10tab = {}
for i = 0, 31 do pow10tab[i] = tonumber("1e" .. i) end
local pow10pos = {}
for i = 0, 9 do pow10pos[i] = tonumber("1e" .. (i * 32)) end
local pow10neg = {}
for i = 0, 10 do pow10neg[i] = tonumber("1e-" .. (i * 32)) end

function M.Pow10(n)
    n = num(n)
    if n >= 0 and n <= 308 then return pow10pos[floor(n / 32)] * pow10tab[n % 32] end
    if n >= -323 and n <= 0 then return pow10neg[floor(-n / 32)] / pow10tab[-n % 32] end
    if n > 0 then return huge end
    return 0
end

function M.Cbrt(x)
    if x == 0 or isnan(x) or isinf(x) then return x end
    local sign = false
    if x < 0 then
        x = -x
        sign = true
    end
    local hi, lo = words(x)
    local qh = floor(hi / 3)
    local ql = floor(((hi % 3) * TWO32 + lo) / 3)
    local t = fromwords(qh + 715094163, ql)
    if x < 2.22507385850720138309e-308 then
        t = 18014398509481984 * x
        hi, lo = words(t)
        qh = floor(hi / 3)
        ql = floor(((hi % 3) * TWO32 + lo) / 3)
        t = fromwords(qh + 696219795, ql)
    end
    local r = t * t / x
    local s = 5.42857142857142815906e-01 + r * t
    t = t * (3.57142857142857150787e-01 + 1.60714285714285720630e+00 / (s + 1.41428571428571436819e+00 + -7.05306122448979611050e-01 / s))
    hi, lo = words(t)
    lo = lo - lo % 1073741824 + 1073741824
    if lo >= TWO32 then
        lo = lo - TWO32
        hi = hi + 1
    end
    t = fromwords(hi, lo)
    s = t * t
    r = x / s
    local w = t + t
    r = (r - t) / (w + r)
    t = t + t * r
    if sign then t = -t end
    return t
end

function M.Hypot(p, q)
    p, q = abs(p), abs(q)
    if p == huge or q == huge then return huge end
    if isnan(p) or isnan(q) then return NaN end
    if p < q then p, q = q, p end
    if p == 0 then return 0 end
    q = q / p
    return p * sqrt(1 + q * q)
end

local PI4A = 7.85398125648498535156e-1
local PI4B = 3.77489470793079817668e-8
local PI4C = 2.69515142907905952645e-15
local FourOverPi = 1.2732395447351628
local reduceThreshold = 536870912

local S0, S1, S2, S3, S4, S5 = 1.58962301576546568060e-10, -2.50507477628578072866e-8, 2.75573136213857245213e-6,
    -1.98412698295895385996e-4, 8.33333333332211858878e-3, -1.66666666666666307295e-1
local C0, C1, C2, C3, C4, C5 = -1.13585365213876817300e-11, 2.08757008419747316778e-9, -2.75573141792967388112e-7,
    2.48015872888517045348e-5, -1.38888888888730564116e-3, 4.16666666666665929218e-2

local function reduce(x)
    local j = floor(x * FourOverPi)
    local y = j
    if j % 2 == 1 then
        j = j + 1
        y = y + 1
    end
    j = j % 8
    local z = ((x - y * PI4A) - y * PI4B) - y * PI4C
    return j, z
end

local function sinpoly(z, zz) return z + z * zz * ((((((S0 * zz) + S1) * zz + S2) * zz + S3) * zz + S4) * zz + S5) end
local function cospoly(zz) return 1.0 - 0.5 * zz + zz * zz * ((((((C0 * zz) + C1) * zz + C2) * zz + C3) * zz + C4) * zz + C5) end

local function sin(x)
    if x == 0 or isnan(x) then return x end
    if isinf(x) then return NaN end
    local sign = false
    if x < 0 then
        x = -x
        sign = true
    end
    if x >= reduceThreshold then
        local v = msin(x)
        if sign then v = -v end
        return v
    end
    local j, z = reduce(x)
    if j > 3 then
        sign = not sign
        j = j - 4
    end
    local zz = z * z
    local y
    if j == 1 or j == 2 then y = cospoly(zz) else y = sinpoly(z, zz) end
    if sign then y = -y end
    return y
end
M.Sin = sin

local function cos(x)
    if isnan(x) or isinf(x) then return NaN end
    local sign = false
    x = abs(x)
    if x >= reduceThreshold then return mcos(x) end
    local j, z = reduce(x)
    if j > 3 then
        j = j - 4
        sign = not sign
    end
    if j > 1 then sign = not sign end
    local zz = z * z
    local y
    if j == 1 or j == 2 then y = sinpoly(z, zz) else y = cospoly(zz) end
    if sign then y = -y end
    return y
end
M.Cos = cos

function M.Tan(x)
    if x == 0 or isnan(x) then return x end
    if isinf(x) then return NaN end
    local sign = false
    if x < 0 then
        x = -x
        sign = true
    end
    if x >= reduceThreshold then
        local v = mtan(x)
        if sign then v = -v end
        return v
    end
    local j = floor(x * FourOverPi)
    local y = j
    if j % 2 == 1 then
        j = j + 1
        y = y + 1
    end
    local z = ((x - y * PI4A) - y * PI4B) - y * PI4C
    local zz = z * z
    if zz > 1e-14 then
        y = z + z * (zz * (((-1.30936939181383777646e4 * zz) + 1.15351664838587416140e6) * zz + -1.79565251976484877988e7)
            / ((((zz + 1.36812963470692954678e4) * zz + -1.32089234440210967447e6) * zz + 2.50083801823357915839e7) * zz + -5.38695755929454629881e7))
    else
        y = z
    end
    if j % 4 >= 2 then y = -1 / y end
    if sign then y = -y end
    return y
end

local function xatan(x)
    local z = x * x
    z = z * ((((-8.750608600031904122785e-01 * z + -1.615753718733365076637e+01) * z + -7.500855792314704667340e+01) * z + -1.228866684490136173410e+02) * z + -6.485021904942025371773e+01)
        / (((((z + 2.485846490142306297962e+01) * z + 1.650270098316988542046e+02) * z + 4.328810604912902668951e+02) * z + 4.853903996359136964868e+02) * z + 1.945506571482613964425e+02)
    z = x * z + x
    return z
end

local Morebits = 6.123233995736765886130e-17

local function satan(x)
    if x <= 0.66 then return xatan(x) end
    if x > 2.41421356237309504880 then return Pi2 - xatan(1 / x) + Morebits end
    return Pi4 + xatan((x - 1) / (x + 1)) + 0.5 * Morebits
end

local function atan(x)
    if x == 0 then return x end
    if x > 0 then return satan(x) end
    return -satan(-x)
end
M.Atan = atan

local function asin(x)
    if x == 0 then return x end
    local sign = false
    if x < 0 then
        x = -x
        sign = true
    end
    if x > 1 then return NaN end
    local temp = sqrt(1 - x * x)
    if x > 0.7 then
        temp = Pi2 - satan(temp / x)
    else
        temp = satan(x / temp)
    end
    if sign then temp = -temp end
    return temp
end
M.Asin = asin
M.Acos = function(x) return Pi2 - asin(x) end

function M.Atan2(y, x)
    if isnan(y) or isnan(x) then return NaN end
    if y == 0 then
        if x >= 0 then return 0 end
        return Pi
    end
    if x == 0 then return y < 0 and -Pi2 or Pi2 end
    if isinf(x) then
        if x == huge then
            if isinf(y) then return y < 0 and -Pi4 or Pi4 end
            return 0
        end
        if isinf(y) then return y < 0 and -2.356194490192345 or 2.356194490192345 end
        return y < 0 and -Pi or Pi
    end
    if isinf(y) then return y < 0 and -Pi2 or Pi2 end
    local q = atan(y / x)
    if x < 0 then
        if q <= 0 then return q + Pi end
        return q - Pi
    end
    return q
end

function M.Sinh(x)
    local sign = false
    if x < 0 then
        x = -x
        sign = true
    end
    local temp
    if x > 21 then
        temp = exp(x) * 0.5
    elseif x > 0.5 then
        local ex = exp(x)
        temp = (ex - 1 / ex) * 0.5
    else
        local sq = x * x
        temp = (((-0.2630563213397497062819489000e+2 * sq + -0.2894211355989563807284660366e+4) * sq + -0.8991272022039509355398013511e+5) * sq + -0.6307673640497716991184787251e+6) * x
        temp = temp / (((sq + -0.173678953558233699533450911e+3) * sq + 0.1521517378790019070696485176e+5) * sq + -0.6307673640497716991212077277e+6)
    end
    if sign then temp = -temp end
    return temp
end

function M.Cosh(x)
    x = abs(x)
    if x > 21 then return exp(x) * 0.5 end
    local ex = exp(x)
    return (ex + 1 / ex) * 0.5
end

function M.Tanh(x)
    local z = abs(x)
    if z > 0.5 * 8.8029691931113054295988e+01 then
        if x < 0 then return -1 end
        return 1
    elseif z >= 0.625 then
        local s = exp(2 * z)
        z = 1 - 2 / (s + 1)
        if x < 0 then z = -z end
        return z
    end
    if x == 0 then return x end
    local s = x * x
    return x + x * s * ((-9.64399179425052238628e-1 * s + -9.92877231001918586564e1) * s + -1.61468768441708447952e3)
        / (((s + 1.12811678491632931402e2) * s + 2.23548839060100448583e3) * s + 4.84406305325125486048e3)
end

function M.Asinh(x)
    if isnan(x) or isinf(x) then return x end
    local sign = false
    if x < 0 then
        x = -x
        sign = true
    end
    local temp
    if x > 268435456 then
        temp = log(x) + 6.93147180559945286227e-01
    elseif x > 2 then
        temp = log(2 * x + 1 / (sqrt(x * x + 1) + x))
    elseif x < 3.725290298461914e-09 then
        temp = x
    else
        temp = log1p(x + x * x / (1 + sqrt(1 + x * x)))
    end
    if sign then temp = -temp end
    return temp
end

function M.Acosh(x)
    if x < 1 or isnan(x) then return NaN end
    if x == 1 then return 0 end
    if x >= 268435456 then return log(x) + Ln2 end
    if x > 2 then return log(2 * x - 1 / (x + sqrt(x * x - 1))) end
    local t = x - 1
    return log1p(t + sqrt(2 * t + t * t))
end

function M.Atanh(x)
    if x < -1 or x > 1 or isnan(x) then return NaN end
    if x == 1 then return huge end
    if x == -1 then return -huge end
    local sign = false
    if x < 0 then
        x = -x
        sign = true
    end
    local temp
    if x < 3.725290298461914e-09 then
        temp = x
    elseif x < 0.5 then
        temp = x + x
        temp = 0.5 * log1p(temp + temp * x / (1 - x))
    else
        temp = 0.5 * log1p((x + x) / (1 - x))
    end
    if sign then temp = -temp end
    return temp
end

local function stirling(x)
    if x > 200 then return huge, 1 end
    local w = 1 / x
    w = 1 + w * ((((7.87311395793093628397e-04 * w + -2.29549961613378126380e-04) * w + -2.68132617805781232825e-03) * w + 3.47222221605458667310e-03) * w + 8.33333333333482257126e-02)
    local y1 = exp(x)
    local y2 = 1.0
    if x > 143.01608 then
        local v = pow(x, 0.5 * x - 0.25)
        y1, y2 = v, v / y1
    else
        y1 = pow(x, x - 0.5) / y1
    end
    return y1, 2.506628274631000502417 * w * y2
end

local GP = { 1.60119522476751861407e-04, 1.19135147006586384913e-03, 1.04213797561761569935e-02,
    4.76367800457137231464e-02, 2.07448227648435975150e-01, 4.94214826801497100753e-01, 9.99999999999999996796e-01, }
local GQ = { -2.31581873324120129819e-05, 5.39605580493303397842e-04, -4.45641913851797240494e-03,
    1.18139785222060435552e-02, 3.58236398605498653373e-02, -2.34591795718243348568e-01, 7.14304917030273074085e-02,
    1.00000000000000000320e+00, }

function M.Gamma(x)
    local Euler = 0.57721566490153286060651209008240243104215933593992
    if (x < 0 and select(2, modf(x)) == 0) or x == -huge or isnan(x) then return NaN end
    if x == huge then return huge end
    if x == 0 then return huge end
    local q = abs(x)
    local p = floor(q)
    if q > 33 then
        if x >= 0 then
            local y1, y2 = stirling(x)
            return y1 * y2
        end
        local signgam = 1
        if p % 2 == 0 then signgam = -1 end
        local z = q - p
        if z > 0.5 then
            p = p + 1
            z = q - p
        end
        z = q * sin(Pi * z)
        if z == 0 then return signgam * huge end
        local sq1, sq2 = stirling(q)
        local absz = abs(z)
        local d = absz * sq1 * sq2
        if isinf(d) then z = Pi / absz / sq1 / sq2 else z = Pi / d end
        return signgam * z
    end
    local z = 1.0
    while x >= 3 do
        x = x - 1
        z = z * x
    end
    local small = false
    while x < 0 do
        if x > -1e-09 then
            small = true
            break
        end
        z = z / x
        x = x + 1
    end
    if not small then
        while x < 2 do
            if x < 1e-09 then
                small = true
                break
            end
            z = z / x
            x = x + 1
        end
    end
    if small then
        if x == 0 then return huge end
        return z / ((1 + Euler * x) * x)
    end
    if x == 2 then return z end
    x = x - 2
    p = (((((x * GP[1] + GP[2]) * x + GP[3]) * x + GP[4]) * x + GP[5]) * x + GP[6]) * x + GP[7]
    q = ((((((x * GQ[1] + GQ[2]) * x + GQ[3]) * x + GQ[4]) * x + GQ[5]) * x + GQ[6]) * x + GQ[7]) * x + GQ[8]
    return z * p / q
end

function M.Float64bits(f)
    if f ~= f then return R.ubox(0x7FF80000, 1) end
    return R.ubox(words(f))
end

function M.Float64frombits(b)
    local hi, lo = R.split(b)
    return fromwords(hi, lo)
end

function M.Float32bits(f)
    return (sunpack(">I4", spack(">f", f)))
end

function M.Float32frombits(b)
    return (sunpack(">f", spack(">I4", num(b) % TWO32)))
end

function M.Nextafter(x, y)
    if isnan(x) or isnan(y) then return NaN end
    if x == y then return x end
    if x == 0 then
        local tiny = fromwords(0, 1)
        if y < 0 then return -tiny end
        return tiny
    end
    local hi, lo = words(x)
    if (y > x) == (x > 0) then
        lo = lo + 1
        if lo == TWO32 then
            lo = 0
            hi = hi + 1
        end
    else
        if lo == 0 then
            lo = TWO32 - 1
            hi = hi - 1
        else
            lo = lo - 1
        end
    end
    return fromwords(hi, lo)
end

return M
