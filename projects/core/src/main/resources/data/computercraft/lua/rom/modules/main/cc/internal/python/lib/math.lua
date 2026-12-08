-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's math module.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local builtin = py.builtin
    local big = py.big
    local F, tonum, intval, numkind = py.F, py.tonum, py.intval, py.numkind
    local floor, huge, sqrt, log, exp = math.floor, math.huge, math.sqrt, math.log, math.exp
    local type, select = type, select
    local None = py.None
    local lookup, typeof = py.lookup, py.typeof

    local M = {}

    local function domain() throw(Exc.ValueError, "math domain error") end
    local function range_error() throw(Exc.OverflowError, "math range error") end

    local function x_of(x)
        local t = type(x)
        if t == "number" then return x end
        local v = tonum(x)
        if v ~= nil then
            if v == huge or v == -huge then
                local iv = intval(x)
                if iv ~= nil and type(iv) == "table" then throw(Exc.OverflowError, "int too large to convert to float") end
            end
            return v
        end
        if t == "table" then
            local m = lookup(typeof(x), "__float__")
            if m then return tonum(m(x)) end
            m = lookup(typeof(x), "__index__")
            if m then return tonum(m(x)) end
        end
        throw(Exc.TypeError, "must be real number, not %s", py.type_name(x))
    end

    local function negzero(x) return py.isnegzero(x) end

    local function result(v)
        if v ~= v then return v end
        return F(v)
    end

    local function def(name, fn, meta)
        M[name] = builtin(name, fn, meta)
    end

    local function ldexp(v, n)
        if v == 0 or v ~= v or v == huge or v == -huge then return v end
        local m, e = math.frexp(v)
        local k = e + n
        if k > 1024 then return v < 0 and -huge or huge end
        if k == 1024 then return m * 2 * 2 ^ 1023 end
        if k < -1074 then return v < 0 and -0.0 or 0.0 end
        return m * 2 ^ k
    end
    py.ldexp = ldexp

    M.pi = math.pi
    M.e = exp(1)
    M.tau = 2 * math.pi
    M.inf = huge
    M.nan = 0 / 0

    local function int_round(name, x, f)
        local k = numkind(x)
        if k == "int" or k == "bool" then return intval(x) end
        if k == nil and type(x) == "table" then
            local m = lookup(typeof(x), name)
            if m then return m(x) end
        end
        local v = x_of(x)
        if v ~= v then throw(Exc.ValueError, "cannot convert float NaN to integer") end
        if v == huge or v == -huge then throw(Exc.OverflowError, "cannot convert float infinity to integer") end
        return py.float_to_int(f(v))
    end
    def("floor", function(x) return int_round("__floor__", x, floor) end)
    def("ceil", function(x) return int_round("__ceil__", x, function(v) return -floor(-v) end) end)
    def("trunc", function(x) return int_round("__trunc__", x, function(v) return v < 0 and -floor(-v) or floor(v) end) end)

    def("fabs", function(x)
        local v = x_of(x)
        if v < 0 then v = -v end
        if v == 0 then return py.zero(false) end
        return result(v)
    end)
    def("sqrt", function(x)
        local v = x_of(x)
        if v < 0 then domain() end
        if v == 0 then return py.zero(negzero(x)) end
        return result(sqrt(v))
    end)
    def("isqrt", function(n)
        local v = intval(n)
        if v == nil then
            local m = lookup(typeof(n), "__index__")
            if m then v = intval(m(n)) end
        end
        if v == nil then throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", py.type_name(n)) end
        if big.is_neg(v) then throw(Exc.ValueError, "isqrt() argument must be nonnegative") end
        if type(v) == "number" then
            local r = floor(sqrt(v))
            while r * r > v do r = r - 1 end
            while (r + 1) * (r + 1) <= v do r = r + 1 end
            return r
        end
        local x = big.lshift(1, floor((big.bit_length(v) + 1) / 2))
        while true do
            local y = big.rshift(big.add(x, (big.divmod(v, x))), 1)
            if big.cmp(y, x) >= 0 then return x end
            x = y
        end
    end)
    def("exp", function(x)
        local v = x_of(x)
        local r = exp(v)
        if r == huge and v ~= huge then range_error() end
        return result(r)
    end)
    def("expm1", function(x)
        local v = x_of(x)
        if v == 0 then return py.zero(negzero(x)) end
        if v > -1e-5 and v < 1e-5 then return result(v + v * v / 2 + v * v * v / 6) end
        local r = exp(v) - 1
        if r == huge and v ~= huge then range_error() end
        return result(r)
    end)

    local function log_any(x)
        local iv = intval(x)
        if iv ~= nil and type(iv) == "table" then
            if big.is_neg(iv) then domain() end
            local bits = big.bit_length(iv)
            if bits > 1000 then
                local shifted = big.to_number(big.rshift(iv, bits - 60))
                return log(shifted) + (bits - 60) * log(2)
            end
            return log(big.to_number(iv))
        end
        local v = x_of(x)
        if v <= 0 then domain() end
        return log(v)
    end
    def("log", function(x, base)
        local r = log_any(x)
        if base ~= nil then
            local b = log_any(base)
            if b == 0 then throw(Exc.ZeroDivisionError, "float division by zero") end
            r = r / b
        end
        return result(r)
    end, { args = { "x", "base" }, ndefaults = 1 })
    def("log2", function(x)
        local iv = intval(x)
        if iv ~= nil and iv ~= 0 and not big.is_neg(iv) then
            local bits = big.bit_length(iv)
            if big.cmp(big.lshift(1, bits - 1), iv) == 0 then return F(bits - 1) end
        end
        local v = x_of(x)
        if v <= 0 then domain() end
        local m, e = math.frexp(v)
        if m == 0.5 then return F(e - 1) end
        return result(log_any(x) / log(2))
    end)
    def("log10", function(x)
        local v = x_of(x)
        if v <= 0 and intval(x) == nil then domain() end
        local iv = intval(x)
        if iv ~= nil and type(iv) == "table" then return result(log_any(x) / log(10)) end
        if v <= 0 then domain() end
        return result(math.log10(v))
    end)
    def("log1p", function(x)
        local v = x_of(x)
        if v <= -1 then domain() end
        if v == 0 then return py.zero(negzero(x)) end
        if v > -1e-5 and v < 1e-5 then return result(v - v * v / 2 + v * v * v / 3) end
        return result(log(1 + v))
    end)
    def("pow", function(x, y)
        local a, b = x_of(x), x_of(y)
        if a == 0 and b < 0 then domain() end
        if a < 0 and b % 1 ~= 0 and b == b and b ~= huge and b ~= -huge then domain() end
        local r = a ^ b
        if (r == huge or r == -huge) and a ~= huge and a ~= -huge and b ~= huge and b ~= -huge then range_error() end
        if r == 0 and negzero(x) and b % 2 == 1 then return py.NZ end
        return result(r)
    end)

    local function unary(name, f, odd, check)
        def(name, function(x)
            local v = x_of(x)
            if check then check(v) end
            if odd and v == 0 then return py.zero(negzero(x)) end
            local r = f(v)
            return result(r)
        end)
    end
    unary("sin", math.sin, true, function(v) if v == huge or v == -huge then domain() end end)
    unary("cos", math.cos, false, function(v) if v == huge or v == -huge then domain() end end)
    unary("tan", math.tan, true, function(v) if v == huge or v == -huge then domain() end end)
    unary("asin", math.asin, true, function(v) if v < -1 or v > 1 then domain() end end)
    unary("acos", math.acos, false, function(v) if v < -1 or v > 1 then domain() end end)
    unary("atan", math.atan, true)
    unary("sinh", function(v) local r = math.sinh(v) if (r == huge or r == -huge) and v ~= huge and v ~= -huge then range_error() end return r end, true)
    unary("cosh", function(v) local r = math.cosh(v) if r == huge and v ~= huge and v ~= -huge then range_error() end return r end, false)
    unary("tanh", math.tanh, true)
    unary("asinh", function(v)
        if v == huge or v == -huge then return v end
        local a = v < 0 and -v or v
        local r = log(a + sqrt(a * a + 1))
        return v < 0 and -r or r
    end, true)
    unary("acosh", function(v)
        if v < 1 then domain() end
        if v == huge then return v end
        return log(v + sqrt(v * v - 1))
    end, false)
    unary("atanh", function(v)
        if v <= -1 or v >= 1 then domain() end
        return 0.5 * log((1 + v) / (1 - v))
    end, true)
    def("atan2", function(y, x)
        local a, b = x_of(y), x_of(x)
        if a == 0 then
            local yneg = negzero(y) or a < 0
            if b > 0 or (b == 0 and not negzero(x)) then return py.zero(yneg) end
            return result(yneg and -math.pi or math.pi)
        end
        return result(math.atan(a, b))
    end)
    def("degrees", function(x) return result(x_of(x) * 180 / math.pi) end)
    def("radians", function(x) return result(x_of(x) * math.pi / 180) end)
    def("hypot", function(...)
        local n = select("#", ...)
        local args = { ... }
        local maxv = 0
        local vals = {}
        for i = 1, n do
            local v = x_of(args[i])
            if v < 0 then v = -v end
            if v == huge then return huge end
            vals[i] = v
            if v > maxv then maxv = v end
        end
        if maxv == 0 then return py.zero(false) end
        local s = 0
        for i = 1, n do
            local r = vals[i] / maxv
            s = s + r * r
        end
        return result(maxv * sqrt(s))
    end, { args = {}, vararg = "coordinates" })
    def("dist", function(p, q)
        local a, na = py.to_array(p)
        local b, nb = py.to_array(q)
        if na ~= nb then throw(Exc.ValueError, "both points must have the same number of dimensions") end
        local diffs = {}
        for i = 1, na do diffs[i] = x_of(a[i]) - x_of(b[i]) end
        return M.hypot(table.unpack(diffs, 1, na))
    end)
    def("copysign", function(x, y)
        local a, b = x_of(x), x_of(y)
        local bneg = b < 0 or negzero(y) or (b == 0 and 1 / b < 0)
        if a < 0 then a = -a end
        if a == 0 then return py.zero(bneg) end
        return result(bneg and -a or a)
    end)
    def("fmod", function(x, y)
        local a, b = x_of(x), x_of(y)
        if b == 0 or a == huge or a == -huge then domain() end
        if b == huge or b == -huge then return result(a) end
        local r = math.fmod(a, b)
        if r == 0 then return py.zero(a < 0 or negzero(x)) end
        return result(r)
    end)
    def("remainder", function(x, y)
        local a, b = x_of(x), x_of(y)
        if b == 0 or a == huge or a == -huge then domain() end
        local m = math.fmod(a, b)
        local ab = b < 0 and -b or b
        local am = m < 0 and -m or m
        local r
        if am > ab / 2 then
            r = m - (m < 0 and -ab or ab)
        elseif am == ab / 2 then
            local q = (a - m) / b
            if q % 2 ~= 0 then r = m - (m < 0 and -ab or ab) else r = m end
        else
            r = m
        end
        return result(r)
    end)
    def("frexp", function(x)
        local v = x_of(x)
        if v == 0 then return py.tuple_of({ py.zero(negzero(x)), 0 }) end
        if v ~= v or v == huge or v == -huge then return py.tuple_of({ result(v), 0 }) end
        local m, e = math.frexp(v)
        return py.tuple_of({ result(m), e })
    end)
    def("ldexp", function(x, i)
        local v = x_of(x)
        local n = intval(i)
        if n == nil then throw(Exc.TypeError, "Expected an int as second argument to ldexp.") end
        if type(n) == "table" then n = big.is_neg(n) and -100000 or 100000 end
        if v == 0 then return py.zero(negzero(x)) end
        local r = ldexp(v, n)
        if (r == huge or r == -huge) and v ~= huge and v ~= -huge then range_error() end
        if r == 0 then return py.zero(v < 0) end
        return result(r)
    end)
    def("modf", function(x)
        local v = x_of(x)
        if v == huge or v == -huge then return py.tuple_of({ py.zero(v < 0), result(v) }) end
        local ip = v < 0 and -floor(-v) or floor(v)
        local fp = v - ip
        local fz = fp == 0 and py.zero(v < 0 or negzero(x)) or result(fp)
        local iz = ip == 0 and py.zero(v < 0 or negzero(x)) or result(ip)
        return py.tuple_of({ fz, iz })
    end)
    def("isfinite", function(x)
        local v = x_of(x)
        return v == v and v ~= huge and v ~= -huge
    end)
    def("isinf", function(x)
        local v = x_of(x)
        return v == huge or v == -huge
    end)
    def("isnan", function(x)
        local v = x_of(x)
        return v ~= v
    end)
    def("isclose", function(a, b, ...)
        local kw = py.take_kw()
        local rel = 1e-9
        local abs_tol = 0
        if kw then
            if kw.rel_tol ~= nil then rel = x_of(kw.rel_tol) end
            if kw.abs_tol ~= nil then abs_tol = x_of(kw.abs_tol) end
        end
        if rel < 0 or abs_tol < 0 then throw(Exc.ValueError, "tolerances must be non-negative") end
        local x, y = x_of(a), x_of(b)
        if x == y then return true end
        if x == huge or x == -huge or y == huge or y == -huge then return false end
        local diff = x - y
        if diff < 0 then diff = -diff end
        local ax, ay = x < 0 and -x or x, y < 0 and -y or y
        return diff <= rel * ay or diff <= rel * ax or diff <= abs_tol
    end, { args = { "a", "b" }, kwonly = { "rel_tol", "abs_tol" } })

    local function int_arg(n, name)
        local v = intval(n)
        if v == nil then
            if numkind(n) == "float" then throw(Exc.TypeError, "'float' object cannot be interpreted as an integer") end
            local m = type(n) == "table" and lookup(typeof(n), "__index__")
            if m then return intval(m(n)) end
            throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", py.type_name(n))
        end
        return v
    end

    def("factorial", function(n)
        local v = int_arg(n)
        if big.is_neg(v) then throw(Exc.ValueError, "factorial() not defined for negative values") end
        if type(v) ~= "number" then throw(Exc.OverflowError, "factorial() argument should not exceed 9223372036854775807") end
        local r = 1
        for i = 2, v do r = py.mul(r, i) end
        return r
    end)
    def("comb", function(n, k)
        local a, b = int_arg(n), int_arg(k)
        if big.is_neg(a) then throw(Exc.ValueError, "n must be a non-negative integer") end
        if big.is_neg(b) then throw(Exc.ValueError, "k must be a non-negative integer") end
        if big.cmp(b, a) > 0 then return 0 end
        if big.cmp(big.mul(b, 2), a) > 0 then b = big.sub(a, b) end
        local r = 1
        local i = 1
        while big.cmp(i, b) <= 0 do
            r = big.divmod(big.mul(r, big.add(big.sub(a, b), i)), i)
            i = big.add(i, 1)
        end
        return r
    end)
    def("perm", function(n, k)
        local a = int_arg(n)
        if big.is_neg(a) then throw(Exc.ValueError, "n must be a non-negative integer") end
        local b = (k == nil or k == None) and a or int_arg(k)
        if big.is_neg(b) then throw(Exc.ValueError, "k must be a non-negative integer") end
        if big.cmp(b, a) > 0 then return 0 end
        local r = 1
        local i = 0
        while big.cmp(i, b) < 0 do
            r = big.mul(r, big.sub(a, i))
            i = big.add(i, 1)
        end
        return r
    end, { args = { "n", "k" }, ndefaults = 1 })
    local function gcd2(a, b)
        a, b = big.abs(a), big.abs(b)
        while b ~= 0 do
            local _, r = big.divmod(a, b)
            a, b = b, r
        end
        return a
    end
    def("gcd", function(...)
        local r = 0
        for i = 1, select("#", ...) do r = gcd2(r, int_arg((select(i, ...)))) end
        return r
    end, { args = {}, vararg = "integers" })
    def("lcm", function(...)
        local n = select("#", ...)
        if n == 0 then return 1 end
        local r = 1
        for i = 1, n do
            local v = int_arg((select(i, ...)))
            if v == 0 then return 0 end
            r = big.abs(big.divmod(big.mul(r, v), gcd2(r, v)))
        end
        return r
    end, { args = {}, vararg = "integers" })
    def("prod", function(it, ...)
        local kw = py.take_kw()
        local r = 1
        if kw and kw.start ~= nil then r = kw.start end
        for _, v in py.iterate(it) do r = py.mul(r, v) end
        return r
    end, { args = { "iterable" }, kwonly = { "start" } })

    def("fsum", function(it)
        local partials = {}
        local special = 0
        local inf_sum = 0
        for _, item in py.iterate(it) do
            local x = x_of(item)
            if x ~= x or x == huge or x == -huge then
                if x ~= x then special = 0 / 0 else inf_sum = inf_sum + x end
                special = special + 0
            else
                local i = 0
                local n = #partials
                for j = 1, n do
                    local y = partials[j]
                    if (x < 0 and -x or x) < (y < 0 and -y or y) then x, y = y, x end
                    local hi = x + y
                    local lo = y - (hi - x)
                    if lo ~= 0 then
                        i = i + 1
                        partials[i] = lo
                    end
                    x = hi
                end
                for j = n, i + 1, -1 do partials[j] = nil end
                partials[i + 1] = x
            end
        end
        if special ~= special then return 0 / 0 end
        if inf_sum ~= 0 then
            if inf_sum ~= inf_sum then throw(Exc.ValueError, "-inf + inf in fsum") end
            return inf_sum
        end
        local n = #partials
        local hi = 0
        if n > 0 then
            hi = partials[n]
            n = n - 1
            local lo = 0
            while n > 0 do
                local x = hi
                local y = partials[n]
                n = n - 1
                hi = x + y
                local yr = hi - x
                lo = y - yr
                if lo ~= 0 then break end
            end
            if n > 0 and ((lo < 0 and partials[n] < 0) or (lo > 0 and partials[n] > 0)) then
                local y = lo * 2
                local x = hi + y
                local yr = x - hi
                if y == yr then hi = x end
            end
        end
        if hi == 0 then return py.zero(false) end
        return result(hi)
    end)

    local function erf(x)
        local ax = x < 0 and -x or x
        local r
        if ax < 2.5 then
            local sum, term, n = ax, ax, 0
            local x2 = ax * ax
            repeat
                n = n + 1
                term = term * x2 / n
                local add = term / (2 * n + 1)
                if n % 2 == 1 then sum = sum - add else sum = sum + add end
            until add < 1e-17 * sum
            r = sum * 2 / sqrt(math.pi)
        else
            local t = 0
            for k = 60, 1, -1 do t = k / 2 / (ax + t) end
            r = 1 - exp(-ax * ax) / sqrt(math.pi) / (ax + t)
        end
        return x < 0 and -r or r
    end
    def("erf", function(x) return result(erf(x_of(x))) end)
    def("erfc", function(x)
        local v = x_of(x)
        if v > 2.5 then
            local t = 0
            for k = 60, 1, -1 do t = k / 2 / (v + t) end
            return result(exp(-v * v) / sqrt(math.pi) / (v + t))
        end
        return result(1 - erf(v))
    end)
    local LANCZOS = {
        0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313, -176.61502916214059,
        12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6, 1.5056327351493116e-7,
    }
    local function gamma(x)
        if x < 0.5 then return math.pi / (math.sin(math.pi * x) * gamma(1 - x)) end
        x = x - 1
        local a = LANCZOS[1]
        local t = x + 7.5
        for i = 1, 8 do a = a + LANCZOS[i + 1] / (x + i) end
        return sqrt(2 * math.pi) * t ^ (x + 0.5) * exp(-t) * a
    end
    def("gamma", function(x)
        local v = x_of(x)
        if v % 1 == 0 and v <= 0 then domain() end
        if v % 1 == 0 and v < 25 then
            local r = 1
            for i = 2, v - 1 do r = r * i end
            return result(r)
        end
        local r = gamma(v)
        if r == huge then range_error() end
        return result(r)
    end)
    def("lgamma", function(x)
        local v = x_of(x)
        if v % 1 == 0 and v <= 0 then domain() end
        if v == 1 or v == 2 then return py.zero(false) end
        local g = gamma(v)
        if g < 0 then g = -g end
        return result(log(g))
    end)
    def("nextafter", function(x, y)
        local a, b = x_of(x), x_of(y)
        if a ~= a or b ~= b then return 0 / 0 end
        if a == b then return result(b) end
        if a == 0 then return result(b > 0 and 4.9406564584124654e-324 or -4.9406564584124654e-324) end
        local m, e = math.frexp(a)
        local step = ldexp(1, math.max(e - 53, -1074))
        local s = a > 0 and 1 or -1
        if (b > a) == (a > 0) then return result(a + s * step) end
        if (m == 0.5 or m == -0.5) and e - 54 >= -1074 then step = step / 2 end
        local r = a - s * step
        if r == 0 then return py.zero(a < 0) end
        return result(r)
    end)
    def("ulp", function(x)
        local v = x_of(x)
        if v ~= v then return v end
        if v < 0 then v = -v end
        if v == huge then return huge end
        if v == 0 then return 4.9406564584124654e-324 end
        local _, e = math.frexp(v)
        return result(ldexp(1, math.max(e - 53, -1074)))
    end)

    return py.lua_module("math", M)
end
