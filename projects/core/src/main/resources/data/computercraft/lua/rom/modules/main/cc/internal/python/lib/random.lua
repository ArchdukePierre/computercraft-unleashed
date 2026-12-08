-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's random module: the Mersenne Twister and CPython's algorithms on
top of it, so a seeded program gives the same numbers as CPython.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local builtin, def = py.builtin, py.def
    local big = py.big
    local F, tonum, intval, numkind = py.F, py.tonum, py.intval, py.numkind
    local floor, log, sqrt, cos, sin, exp, huge = math.floor, math.log, math.sqrt, math.cos, math.sin, math.exp, math.huge
    local band, bxor, bor, rshift, lshift, bnot = bit32.band, bit32.bxor, bit32.bor, bit32.rshift, bit32.lshift, bit32.bnot
    local type, setmetatable, getmetatable = type, setmetatable, getmetatable
    local None = py.None
    local list_of, tuple_of = py.list_of, py.tuple_of

    local N, M = 624, 397
    local MATRIX_A, UPPER, LOWER = 0x9908b0df, 0x80000000, 0x7fffffff

    local function mul32(a, b)
        local alo, ahi = a % 65536, floor(a / 65536)
        local blo, bhi = b % 65536, floor(b / 65536)
        local cross = (ahi * blo + alo * bhi) % 65536
        return (cross * 65536 + alo * blo) % 4294967296
    end

    local function init_genrand(mt, s)
        mt[0] = s % 4294967296
        for i = 1, N - 1 do
            local prev = mt[i - 1]
            mt[i] = (mul32(1812433253, bxor(prev, rshift(prev, 30))) + i) % 4294967296
        end
    end

    local function init_by_array(state, key)
        local mt = state.mt
        init_genrand(mt, 19650218)
        local i, j = 1, 0
        local n = #key
        local k = N > n and N or n
        while k > 0 do
            local prev = mt[i - 1]
            mt[i] = (bxor(mt[i], mul32(bxor(prev, rshift(prev, 30)), 1664525)) + key[j + 1] + j) % 4294967296
            i = i + 1
            j = j + 1
            if i >= N then mt[0] = mt[N - 1] i = 1 end
            if j >= n then j = 0 end
            k = k - 1
        end
        k = N - 1
        while k > 0 do
            local prev = mt[i - 1]
            mt[i] = (bxor(mt[i], mul32(bxor(prev, rshift(prev, 30)), 1566083941)) - i) % 4294967296
            i = i + 1
            if i >= N then mt[0] = mt[N - 1] i = 1 end
            k = k - 1
        end
        mt[0] = 0x80000000
        state.index = N
    end

    local function genrand(state)
        local mt = state.mt
        if state.index >= N then
            for kk = 0, N - M - 1 do
                local y = bor(band(mt[kk], UPPER), band(mt[kk + 1], LOWER))
                mt[kk] = bxor(mt[kk + M], rshift(y, 1), y % 2 == 1 and MATRIX_A or 0)
            end
            for kk = N - M, N - 2 do
                local y = bor(band(mt[kk], UPPER), band(mt[kk + 1], LOWER))
                mt[kk] = bxor(mt[kk + (M - N)], rshift(y, 1), y % 2 == 1 and MATRIX_A or 0)
            end
            local y = bor(band(mt[N - 1], UPPER), band(mt[0], LOWER))
            mt[N - 1] = bxor(mt[M - 1], rshift(y, 1), y % 2 == 1 and MATRIX_A or 0)
            state.index = 0
        end
        local y = mt[state.index]
        state.index = state.index + 1
        y = bxor(y, rshift(y, 11))
        y = bxor(y, band(lshift(y, 7), 0x9d2c5680))
        y = bxor(y, band(lshift(y, 15), 0xefc60000))
        y = bxor(y, rshift(y, 18))
        return y
    end

    local function random(state)
        local a = rshift(genrand(state), 5)
        local b = rshift(genrand(state), 6)
        return (a * 67108864.0 + b) * (1.0 / 9007199254740992.0)
    end

    local function getrandbits(state, k)
        if k == 0 then return 0 end
        if k <= 32 then return rshift(genrand(state), 32 - k) end
        local result = 0
        local shift = 0
        local words = floor((k - 1) / 32) + 1
        for _ = 1, words do
            local r = genrand(state)
            if k < 32 then r = rshift(r, 32 - k) end
            result = big.add(result, big.lshift(r, shift))
            shift = shift + 32
            k = k - 32
        end
        return result
    end

    local K512 = {
        "428a2f98d728ae22", "7137449123ef65cd", "b5c0fbcfec4d3b2f", "e9b5dba58189dbbc", "3956c25bf348b538", "59f111f1b605d019",
        "923f82a4af194f9b", "ab1c5ed5da6d8118", "d807aa98a3030242", "12835b0145706fbe", "243185be4ee4b28c", "550c7dc3d5ffb4e2",
        "72be5d74f27b896f", "80deb1fe3b1696b1", "9bdc06a725c71235", "c19bf174cf692694", "e49b69c19ef14ad2", "efbe4786384f25e3",
        "0fc19dc68b8cd5b5", "240ca1cc77ac9c65", "2de92c6f592b0275", "4a7484aa6ea6e483", "5cb0a9dcbd41fbd4", "76f988da831153b5",
        "983e5152ee66dfab", "a831c66d2db43210", "b00327c898fb213f", "bf597fc7beef0ee4", "c6e00bf33da88fc2", "d5a79147930aa725",
        "06ca6351e003826f", "142929670a0e6e70", "27b70a8546d22ffc", "2e1b21385c26c926", "4d2c6dfc5ac42aed", "53380d139d95b3df",
        "650a73548baf63de", "766a0abb3c77b2a8", "81c2c92e47edaee6", "92722c851482353b", "a2bfe8a14cf10364", "a81a664bbc423001",
        "c24b8b70d0f89791", "c76c51a30654be30", "d192e819d6ef5218", "d69906245565a910", "f40e35855771202a", "106aa07032bbd1b8",
        "19a4c116b8d2d0c8", "1e376c085141ab53", "2748774cdf8eeb99", "34b0bcb5e19b48a8", "391c0cb3c5c95a63", "4ed8aa4ae3418acb",
        "5b9cca4f7763e373", "682e6ff3d6b2b8a3", "748f82ee5defb2fc", "78a5636f43172f60", "84c87814a1f0ab72", "8cc702081a6439ec",
        "90befffa23631e28", "a4506cebde82bde9", "bef9a3f7b2c67915", "c67178f2e372532b", "ca273eceea26619c", "d186b8c721c0c207",
        "eada7dd6cde0eb1e", "f57d4f7fee6ed178", "06f067aa72176fba", "0a637dc5a2c898a6", "113f9804bef90dae", "1b710b35131c471b",
        "28db77f523047d84", "32caab7b40c72493", "3c9ebe0a15c9bebc", "431d67c49c100d4c", "4cc5d4becb3e42b6", "597f299cfc657e2a",
        "5fcb6fab3ad6faec", "6c44198c4a475817",
    }
    local function w64(hex) return { tonumber(hex:sub(1, 8), 16), tonumber(hex:sub(9, 16), 16) } end
    local function add64(a, b)
        local lo = a[2] + b[2]
        local carry = lo >= 4294967296 and 1 or 0
        return { (a[1] + b[1] + carry) % 4294967296, lo % 4294967296 }
    end
    local function rotr64(a, n)
        local hi, lo = a[1], a[2]
        if n >= 32 then hi, lo = lo, hi n = n - 32 end
        if n == 0 then return { hi, lo } end
        return { bor(rshift(hi, n), lshift(lo, 32 - n)), bor(rshift(lo, n), lshift(hi, 32 - n)) }
    end
    local function shr64(a, n)
        local hi, lo = a[1], a[2]
        if n >= 32 then return { 0, rshift(hi, n - 32) } end
        return { rshift(hi, n), bor(rshift(lo, n), lshift(hi, 32 - n)) }
    end
    local function xor64(a, b, c) return { bxor(a[1], b[1], c and c[1] or 0), bxor(a[2], b[2], c and c[2] or 0) } end
    local function and64(a, b) return { band(a[1], b[1]), band(a[2], b[2]) } end
    local function not64(a) return { bnot(a[1]), bnot(a[2]) } end

    local function sha512(msg)
        local k = {}
        for i = 1, 80 do k[i] = w64(K512[i]) end
        local h = {
            w64("6a09e667f3bcc908"), w64("bb67ae8584caa73b"), w64("3c6ef372fe94f82b"), w64("a54ff53a5f1d36f1"),
            w64("510e527fade682d1"), w64("9b05688c2b3e6c1f"), w64("1f83d9abfb41bd6b"), w64("5be0cd19137e2179"),
        }
        local len = #msg
        local bits = len * 8
        local bitstr = {}
        for i = 7, 0, -1 do bitstr[#bitstr + 1] = string.char(floor(bits / 2 ^ (8 * i)) % 256) end
        msg = msg .. "\128" .. string.rep("\0", (111 - len) % 128) .. string.rep("\0", 8) .. table.concat(bitstr)
        for chunk = 1, #msg, 128 do
            local w = {}
            for i = 0, 15 do
                local p = chunk + i * 8
                local b = { msg:byte(p, p + 7) }
                w[i] = { ((b[1] * 256 + b[2]) * 256 + b[3]) * 256 + b[4], ((b[5] * 256 + b[6]) * 256 + b[7]) * 256 + b[8] }
            end
            for i = 16, 79 do
                local s0 = xor64(rotr64(w[i - 15], 1), rotr64(w[i - 15], 8), shr64(w[i - 15], 7))
                local s1 = xor64(rotr64(w[i - 2], 19), rotr64(w[i - 2], 61), shr64(w[i - 2], 6))
                w[i] = add64(add64(add64(w[i - 16], s0), w[i - 7]), s1)
            end
            local a, b, c, d, e, f, g, hh = h[1], h[2], h[3], h[4], h[5], h[6], h[7], h[8]
            for i = 0, 79 do
                local S1 = xor64(rotr64(e, 14), rotr64(e, 18), rotr64(e, 41))
                local ch = xor64(and64(e, f), and64(not64(e), g))
                local t1 = add64(add64(add64(add64(hh, S1), ch), k[i + 1]), w[i])
                local S0 = xor64(rotr64(a, 28), rotr64(a, 34), rotr64(a, 39))
                local maj = xor64(and64(a, b), and64(a, c), and64(b, c))
                local t2 = add64(S0, maj)
                hh, g, f, e, d, c, b, a = g, f, e, add64(d, t1), c, b, a, add64(t1, t2)
            end
            h[1], h[2], h[3], h[4] = add64(h[1], a), add64(h[2], b), add64(h[3], c), add64(h[4], d)
            h[5], h[6], h[7], h[8] = add64(h[5], e), add64(h[6], f), add64(h[7], g), add64(h[8], hh)
        end
        local out = {}
        for i = 1, 8 do
            for _, word in ipairs({ h[i][1], h[i][2] }) do
                out[#out + 1] = string.char(floor(word / 16777216) % 256, floor(word / 65536) % 256, floor(word / 256) % 256, word % 256)
            end
        end
        return table.concat(out)
    end
    py.sha512 = sha512

    local function seed_state(state, a)
        if a == nil or a == None then
            local okE, e = pcall(os.epoch, "utc")
            local okC, c = pcall(os.clock)
            local t = (okE and type(e) == "number" and e or 0) + floor((okC and type(c) == "number" and c or 0) * 1000000)
            a = t
        end
        local n
        local t = type(a)
        if t == "string" or getmetatable(a) == py.bytes then
            local s = t == "string" and a or a.s
            local bytes = s .. sha512(s)
            n = 0
            for i = 1, #bytes do n = big.add(big.mul(n, 256), bytes:byte(i)) end
        else
            local iv = intval(a)
            if iv ~= nil and t ~= "boolean" then
                n = big.abs(iv)
            elseif t == "boolean" then
                n = a and 1 or 0
            else
                local h = py.hash(a)
                if big.is_neg(h) then h = big.add(h, big.lshift(1, 64)) end
                n = h
            end
        end
        local key = {}
        if n == 0 then
            key[1] = 0
        else
            while n ~= 0 do
                local q, r = big.divmod(n, 4294967296)
                key[#key + 1] = r
                n = q
            end
        end
        init_by_array(state, key)
        state.gauss_next = nil
    end

    local RandomType = py.builtin_class("Random", nil, "object")
    RandomType[py.K.MOD] = "random"
    local function new_state(cls)
        local st = setmetatable({ mt = {}, index = N + 1 }, cls or RandomType)
        return st
    end

    local function randbelow(st, n)
        if n == 0 then return 0 end
        local k = big.bit_length(n)
        local r = getrandbits(st, k)
        while big.cmp(r, n) >= 0 do r = getrandbits(st, k) end
        return r
    end

    local function index_arg(x, which)
        local v = intval(x)
        if v ~= nil and type(x) ~= "boolean" then return v end
        if type(x) == "boolean" then return x and 1 or 0 end
        if numkind(x) == "float" then
            local f = tonum(x)
            if f % 1 ~= 0 then throw(Exc.ValueError, "non-integer arg %d for randrange()", which) end
            return py.float_to_int(f)
        end
        local m = py.lookup(py.typeof(x), "__index__")
        if m then return intval(m(x)) end
        throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", py.type_name(x))
    end

    local ONE = {}
    local function randrange(st, start, stop, step)
        local istart = index_arg(start, 1)
        if stop == nil or stop == None then
            if step ~= nil and step ~= ONE then throw(Exc.TypeError, "Missing a non-None stop argument") end
            if big.cmp(istart, 0) > 0 then return randbelow(st, istart) end
            throw(Exc.ValueError, "empty range for randrange()")
        end
        local istop = index_arg(stop, 2)
        local width = big.sub(istop, istart)
        local istep = (step == nil or step == ONE) and 1 or index_arg(step, 3)
        if istep == 1 then
            if big.cmp(width, 0) > 0 then return big.add(istart, randbelow(st, width)) end
            throw(Exc.ValueError, "empty range for randrange() (%s, %s, %s)", py.int_str(istart), py.int_str(istop), py.int_str(width))
        end
        local n
        if big.cmp(istep, 0) > 0 then
            n = big.divmod(big.sub(big.add(width, istep), 1), istep)
        elseif big.cmp(istep, 0) < 0 then
            n = big.divmod(big.add(big.add(width, istep), 1), istep)
        else
            throw(Exc.ValueError, "zero step for randrange()")
        end
        if big.cmp(n, 0) <= 0 then throw(Exc.ValueError, "empty range for randrange()") end
        return big.add(istart, big.mul(istep, randbelow(st, n)))
    end

    local function seq_len(x) return py.builtins.len(x) end

    local methods = {}
    methods.seed = function(st, a, version)
        seed_state(st, a)
        return None
    end
    methods.random = function(st) return F(random(st)) end
    methods.getrandbits = function(st, k)
        local n = intval(k)
        if n == nil then throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", py.type_name(k)) end
        if big.is_neg(n) then throw(Exc.ValueError, "number of bits must be non-negative") end
        return getrandbits(st, n)
    end
    methods.randrange = function(st, start, stop, step) return randrange(st, start, stop, step or ONE) end
    methods.randint = function(st, a, b) return randrange(st, a, py.add(b, 1), ONE) end
    methods.choice = function(st, seq)
        return py.getitem(seq, randbelow(st, seq_len(seq)))
    end
    methods.shuffle = function(st, x)
        local n = seq_len(x)
        for i = n - 1, 1, -1 do
            local j = randbelow(st, i + 1)
            local a, b = py.getitem(x, i), py.getitem(x, j)
            py.setitem(x, i, b)
            py.setitem(x, j, a)
        end
        return None
    end
    methods.uniform = function(st, a, b)
        local x, y = tonum(a), tonum(b)
        return F(x + (y - x) * random(st))
    end
    methods.triangular = function(st, low, high, mode)
        local lo = low == nil and 0 or tonum(low)
        local hi = high == nil and 1 or tonum(high)
        local u = random(st)
        local c
        if mode == nil or mode == None then c = 0.5 else
            if hi == lo then return F(lo) end
            c = (tonum(mode) - lo) / (hi - lo)
        end
        if u > c then
            u = 1 - u
            c = 1 - c
            lo, hi = hi, lo
        end
        return F(lo + (hi - lo) * sqrt(u * c))
    end
    methods.gauss = function(st, mu, sigma)
        mu = mu == nil and 0 or tonum(mu)
        sigma = sigma == nil and 1 or tonum(sigma)
        local z = st.gauss_next
        st.gauss_next = nil
        if z == nil then
            local x2pi = random(st) * 2 * math.pi
            local g2rad = sqrt(-2 * log(1 - random(st)))
            z = cos(x2pi) * g2rad
            st.gauss_next = sin(x2pi) * g2rad
        end
        return F(mu + z * sigma)
    end
    local NV_MAGICCONST = 4 * exp(-0.5) / sqrt(2.0)
    methods.normalvariate = function(st, mu, sigma)
        mu = mu == nil and 0 or tonum(mu)
        sigma = sigma == nil and 1 or tonum(sigma)
        local z
        while true do
            local u1 = random(st)
            local u2 = 1 - random(st)
            z = NV_MAGICCONST * (u1 - 0.5) / u2
            local zz = z * z / 4
            if zz <= -log(u2) then break end
        end
        return F(mu + z * sigma)
    end
    methods.lognormvariate = function(st, mu, sigma) return F(exp(tonum(methods.normalvariate(st, mu, sigma)))) end
    methods.expovariate = function(st, lambd) return F(-log(1 - random(st)) / tonum(lambd)) end
    methods.sample = function(st, population, k)
        local kw = py.take_kw()
        if py.is_set(population) then population = py.tuple_of((py.to_array(population))) end
        local n = seq_len(population)
        if kw and kw.counts ~= nil and kw.counts ~= None then
            local cum, total = {}, 0
            for i, c in ipairs((py.to_array(kw.counts))) do
                total = py.add(total, c)
                cum[i] = total
            end
            if #cum ~= n then throw(Exc.ValueError, "The number of counts does not match the population") end
            cum[#cum] = nil
            if numkind(total) ~= "int" then throw(Exc.TypeError, "Counts must be integers") end
            if big.cmp(total, 0) <= 0 then throw(Exc.ValueError, "Total of counts must be greater than zero") end
            local selections = methods.sample(st, py.range_new(0, total, 1), k)
            local out = {}
            for i = 1, #selections do
                local s = selections[i]
                local lo, hi = 0, #cum
                while lo < hi do
                    local mid = floor((lo + hi) / 2)
                    if py.lt(s, cum[mid + 1]) then hi = mid else lo = mid + 1 end
                end
                out[i] = py.getitem(population, lo)
            end
            return list_of(out)
        end
        local kk = intval(k)
        if kk == nil then throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", py.type_name(k)) end
        if kk < 0 or kk > n then throw(Exc.ValueError, "Sample larger than population or is negative") end
        local result = {}
        local setsize = 21
        if kk > 5 then
            setsize = setsize + 4 ^ math.ceil(log(kk * 3) / log(4))
        end
        if n <= setsize then
            local pool = py.to_array(population)
            for i = 0, kk - 1 do
                local j = randbelow(st, n - i)
                result[i + 1] = pool[j + 1]
                pool[j + 1] = pool[n - i]
            end
        else
            local selected = {}
            for i = 0, kk - 1 do
                local j = randbelow(st, n)
                while selected[j] do j = randbelow(st, n) end
                selected[j] = true
                result[i + 1] = py.getitem(population, j)
            end
        end
        return list_of(result)
    end
    methods.choices = function(st, population, weights, ...)
        local kw = py.take_kw()
        local cum = kw and kw.cum_weights
        if cum == None then cum = nil end
        if kw and kw.weights ~= nil then weights = kw.weights end
        if weights == None then weights = nil end
        local k = kw and kw.k or 1
        k = intval(k)
        local pop = py.to_array(population)
        local n = #pop
        local out = {}
        if cum == nil then
            if weights == nil then
                for i = 1, k do out[i] = pop[floor(random(st) * n) + 1] end
                return list_of(out)
            end
            cum = {}
            local total = 0
            for i, w in ipairs(py.to_array(weights)) do
                total = py.add(total, w)
                cum[i] = total
            end
        else
            if weights ~= nil then throw(Exc.TypeError, "Cannot specify both weights and cumulative weights") end
            cum = py.to_array(cum)
        end
        if #cum ~= n then throw(Exc.ValueError, "The number of weights does not match the population") end
        local total = tonum(cum[n]) + 0.0
        if total <= 0 then throw(Exc.ValueError, "Total of weights must be greater than zero") end
        if total ~= total or total == huge then throw(Exc.ValueError, "Total of weights must be finite") end
        local hi = n - 1
        for i = 1, k do
            local x = random(st) * total
            local lo, h = 0, hi
            while lo < h do
                local mid = floor((lo + h) / 2)
                if x < tonum(cum[mid + 1]) then h = mid else lo = mid + 1 end
            end
            out[i] = pop[lo + 1]
        end
        return list_of(out)
    end
    methods.getstate = function(st)
        local words = {}
        for i = 0, N - 1 do words[i + 1] = st.mt[i] end
        words[N + 1] = st.index
        return tuple_of({ 3, tuple_of(words), st.gauss_next and F(st.gauss_next) or None })
    end
    methods.setstate = function(st, state)
        local words = state[2]
        for i = 0, N - 1 do st.mt[i] = words[i + 1] end
        st.index = words[N + 1]
        local g = state[3]
        st.gauss_next = (g ~= None) and tonum(g) or nil
        return None
    end
    methods.randbytes = function(st, n)
        local count = intval(n)
        local v = getrandbits(st, count * 8)
        local out = {}
        for i = 1, count do
            local q, r = big.divmod(v, 256)
            out[i] = string.char(r)
            v = q
        end
        return py.bytes_of(table.concat(out))
    end
    local TWOPI, LOG4, SG_MAGICCONST = 2 * math.pi, log(4.0), 1.0 + log(4.5)
    local function pymod(x, y)
        local r = math.fmod(x, y)
        if r ~= 0 and (y < 0) ~= (r < 0) then r = r + y end
        return r
    end
    methods.vonmisesvariate = function(st, mu, kappa)
        local m, k = tonum(mu), tonum(kappa)
        if k <= 1e-6 then return F(TWOPI * random(st)) end
        local s = 0.5 / k
        local r = s + sqrt(1.0 + s * s)
        local z
        while true do
            local u1 = random(st)
            z = cos(math.pi * u1)
            local d = z / (r + z)
            local u2 = random(st)
            if u2 < 1.0 - d * d or u2 <= (1.0 - d) * exp(d) then break end
        end
        local q = 1.0 / r
        local f = (q + z) / (1.0 + q * z)
        local u3 = random(st)
        local theta
        if u3 > 0.5 then theta = pymod(m + math.acos(f), TWOPI) else theta = pymod(m - math.acos(f), TWOPI) end
        return F(theta)
    end
    methods.gammavariate = function(st, alpha, beta)
        local a, b = tonum(alpha), tonum(beta)
        if a <= 0.0 or b <= 0.0 then throw(Exc.ValueError, "gammavariate: alpha and beta must be > 0.0") end
        if a > 1.0 then
            local ainv = sqrt(2.0 * a - 1.0)
            local bbb = a - LOG4
            local ccc = a + ainv
            while true do
                local u1 = random(st)
                if 1e-7 < u1 and u1 < 0.9999999 then
                    local u2 = 1.0 - random(st)
                    local v = log(u1 / (1.0 - u1)) / ainv
                    local x = a * exp(v)
                    local z = u1 * u1 * u2
                    local r = bbb + ccc * v - x
                    if r + SG_MAGICCONST - 4.5 * z >= 0.0 or r >= log(z) then return F(x * b) end
                end
            end
        elseif a == 1.0 then
            return F(-log(1.0 - random(st)) * b)
        end
        local x
        while true do
            local u = random(st)
            local bb = (math.exp(1) + a) / math.exp(1)
            local p = bb * u
            if p <= 1.0 then x = p ^ (1.0 / a) else x = -log((bb - p) / a) end
            local u1 = random(st)
            if p > 1.0 then
                if u1 <= x ^ (a - 1.0) then break end
            elseif u1 <= exp(-x) then
                break
            end
        end
        return F(x * b)
    end
    methods.betavariate = function(st, alpha, beta)
        local y = tonum(methods.gammavariate(st, alpha, 1.0))
        if y ~= 0 then return F(y / (y + tonum(methods.gammavariate(st, beta, 1.0)))) end
        return F(0.0)
    end
    methods.paretovariate = function(st, alpha)
        local u = 1.0 - random(st)
        return F(u ^ (-1.0 / tonum(alpha)))
    end
    methods.weibullvariate = function(st, alpha, beta)
        local u = 1.0 - random(st)
        return F(tonum(alpha) * (-log(u)) ^ (1.0 / tonum(beta)))
    end

    local metas = {
        seed = { args = { "self", "a", "version" }, ndefaults = 2 },
        randrange = { args = { "self", "start", "stop", "step" }, ndefaults = 2 },
        gauss = { args = { "self", "mu", "sigma" }, ndefaults = 2 },
        normalvariate = { args = { "self", "mu", "sigma" }, ndefaults = 2 },
        triangular = { args = { "self", "low", "high", "mode" }, ndefaults = 3 },
        sample = { args = { "self", "population", "k" }, kwonly = { "counts" } },
        choices = { args = { "self", "population", "weights" }, ndefaults = 1, kwonly = { "cum_weights", "k" } },
        random = { args = { "self" } },
        getstate = { args = { "self" } },
        setstate = { args = { "self", "state" } },
        getrandbits = { args = { "self", "k" } },
        randbytes = { args = { "self", "n" } },
        randint = { args = { "self", "a", "b" } },
        choice = { args = { "self", "seq" } },
        shuffle = { args = { "self", "x" } },
        uniform = { args = { "self", "a", "b" } },
        expovariate = { args = { "self", "lambd" } },
        lognormvariate = { args = { "self", "mu", "sigma" } },
        vonmisesvariate = { args = { "self", "mu", "kappa" } },
        gammavariate = { args = { "self", "alpha", "beta" } },
        betavariate = { args = { "self", "alpha", "beta" } },
        paretovariate = { args = { "self", "alpha" } },
        weibullvariate = { args = { "self", "alpha", "beta" } },
    }
    for name, fn in pairs(methods) do def(RandomType, name, fn, metas[name] or nil) end
    def(RandomType, "__init__", function(self, x)
        rawset(self, "mt", rawget(self, "mt") or {})
        seed_state(self, x)
        return None
    end, { args = { "self", "x" }, ndefaults = 1 })
    def(RandomType, "__new__", function(cls) return new_state(cls) end, { args = { "cls" }, vararg = "args", static = true })
    py.refresh(RandomType)

    local inst = new_state()
    seed_state(inst, nil)
    local attrs = { Random = RandomType }
    for name, fn in pairs(methods) do
        local meta = metas[name]
        local m = nil
        if meta then
            m = {}
            for k, v in pairs(meta) do m[k] = v end
            local args = {}
            for i = 2, #meta.args do args[#args + 1] = meta.args[i] end
            m.args = args
        end
        attrs[name] = builtin(name, function(...) return fn(inst, ...) end, m)
    end
    attrs.SystemRandom = RandomType
    return py.lua_module("random", attrs)
end
