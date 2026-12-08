-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's hashlib module: md5, sha1, sha224, sha256, sha384 and sha512.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local def, builtin = py.def, py.builtin
    local None = py.None
    local band, bor, bxor, bnot, lrotate, rrotate, rshift = bit32.band, bit32.bor, bit32.bxor, bit32.bnot,
        bit32.lrotate, bit32.rrotate, bit32.rshift
    local sbyte, schar, sformat, srep = string.byte, string.char, string.format, string.rep
    local floor = math.floor
    local tconcat = table.concat
    local getmetatable, setmetatable, type = getmetatable, setmetatable, type

    local function be32(n) return schar(floor(n / 16777216) % 256, floor(n / 65536) % 256, floor(n / 256) % 256, n % 256) end
    local function le32(n) return schar(n % 256, floor(n / 256) % 256, floor(n / 65536) % 256, floor(n / 16777216) % 256) end
    local function read_be(s, i) local a, b, c, d = sbyte(s, i, i + 3) return ((a * 256 + b) * 256 + c) * 256 + d end
    local function read_le(s, i) local a, b, c, d = sbyte(s, i, i + 3) return ((d * 256 + c) * 256 + b) * 256 + a end

    local function pad(msg, little)
        local len = #msg
        local bits = len * 8
        local lenbytes = {}
        for i = 0, 7 do lenbytes[i + 1] = schar(floor(bits / 2 ^ (8 * i)) % 256) end
        local lenstr = tconcat(lenbytes)
        if not little then lenstr = lenstr:reverse() end
        return msg .. "\128" .. srep("\0", (55 - len) % 64) .. lenstr
    end

    local MD5_K, MD5_S = {}, {
        7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 5, 9, 14, 20, 5, 9, 14, 20,
        5, 9, 14, 20, 5, 9, 14, 20, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 6, 10, 15, 21, 6, 10,
        15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
    }
    for i = 0, 63 do MD5_K[i] = floor(math.abs(math.sin(i + 1)) * 4294967296) % 4294967296 end
    local function md5(msg)
        msg = pad(msg, true)
        local a0, b0, c0, d0 = 0x67452301, 0xefcdab89, 0x98badcfe, 0x10325476
        for chunk = 1, #msg, 64 do
            local M = {}
            for i = 0, 15 do M[i] = read_le(msg, chunk + i * 4) end
            local A, B, C, D = a0, b0, c0, d0
            for i = 0, 63 do
                local F, g
                if i < 16 then F = bor(band(B, C), band(bnot(B), D)) g = i
                elseif i < 32 then F = bor(band(D, B), band(bnot(D), C)) g = (5 * i + 1) % 16
                elseif i < 48 then F = bxor(B, C, D) g = (3 * i + 5) % 16
                else F = bxor(C, bor(B, bnot(D))) g = (7 * i) % 16 end
                F = (F + A + MD5_K[i] + M[g]) % 4294967296
                A, D, C = D, C, B
                B = (B + lrotate(F, MD5_S[i + 1])) % 4294967296
            end
            a0, b0, c0, d0 = (a0 + A) % 4294967296, (b0 + B) % 4294967296, (c0 + C) % 4294967296, (d0 + D) % 4294967296
        end
        return le32(a0) .. le32(b0) .. le32(c0) .. le32(d0)
    end

    local function sha1(msg)
        msg = pad(msg, false)
        local h0, h1, h2, h3, h4 = 0x67452301, 0xEFCDAB89, 0x98BADCFE, 0x10325476, 0xC3D2E1F0
        for chunk = 1, #msg, 64 do
            local w = {}
            for i = 0, 15 do w[i] = read_be(msg, chunk + i * 4) end
            for i = 16, 79 do w[i] = lrotate(bxor(w[i - 3], w[i - 8], w[i - 14], w[i - 16]), 1) end
            local a, b, c, d, e = h0, h1, h2, h3, h4
            for i = 0, 79 do
                local f, k
                if i < 20 then f = bor(band(b, c), band(bnot(b), d)) k = 0x5A827999
                elseif i < 40 then f = bxor(b, c, d) k = 0x6ED9EBA1
                elseif i < 60 then f = bor(band(b, c), band(b, d), band(c, d)) k = 0x8F1BBCDC
                else f = bxor(b, c, d) k = 0xCA62C1D6 end
                local temp = (lrotate(a, 5) + f + e + k + w[i]) % 4294967296
                e, d, c, b, a = d, c, lrotate(b, 30), a, temp
            end
            h0, h1, h2, h3, h4 = (h0 + a) % 4294967296, (h1 + b) % 4294967296, (h2 + c) % 4294967296,
                (h3 + d) % 4294967296, (h4 + e) % 4294967296
        end
        return be32(h0) .. be32(h1) .. be32(h2) .. be32(h3) .. be32(h4)
    end

    local K256 = {
        0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5, 0xd807aa98,
        0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174, 0xe49b69c1, 0xefbe4786,
        0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da, 0x983e5152, 0xa831c66d, 0xb00327c8,
        0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967, 0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
        0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85, 0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819,
        0xd6990624, 0xf40e3585, 0x106aa070, 0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a,
        0x5b9cca4f, 0x682e6ff3, 0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7,
        0xc67178f2,
    }
    local function sha256(msg, is224)
        msg = pad(msg, false)
        local H
        if is224 then
            H = { 0xc1059ed8, 0x367cd507, 0x3070dd17, 0xf70e5939, 0xffc00b31, 0x68581511, 0x64f98fa7, 0xbefa4fa4 }
        else
            H = { 0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19 }
        end
        for chunk = 1, #msg, 64 do
            local w = {}
            for i = 0, 15 do w[i] = read_be(msg, chunk + i * 4) end
            for i = 16, 63 do
                local s0 = bxor(rrotate(w[i - 15], 7), rrotate(w[i - 15], 18), rshift(w[i - 15], 3))
                local s1 = bxor(rrotate(w[i - 2], 17), rrotate(w[i - 2], 19), rshift(w[i - 2], 10))
                w[i] = (w[i - 16] + s0 + w[i - 7] + s1) % 4294967296
            end
            local a, b, c, d, e, f, g, h = H[1], H[2], H[3], H[4], H[5], H[6], H[7], H[8]
            for i = 0, 63 do
                local S1 = bxor(rrotate(e, 6), rrotate(e, 11), rrotate(e, 25))
                local ch = bxor(band(e, f), band(bnot(e), g))
                local temp1 = (h + S1 + ch + K256[i + 1] + w[i]) % 4294967296
                local S0 = bxor(rrotate(a, 2), rrotate(a, 13), rrotate(a, 22))
                local maj = bxor(band(a, b), band(a, c), band(b, c))
                local temp2 = (S0 + maj) % 4294967296
                h, g, f, e, d, c, b, a = g, f, e, (d + temp1) % 4294967296, c, b, a, (temp1 + temp2) % 4294967296
            end
            H[1], H[2], H[3], H[4] = (H[1] + a) % 4294967296, (H[2] + b) % 4294967296, (H[3] + c) % 4294967296, (H[4] + d) % 4294967296
            H[5], H[6], H[7], H[8] = (H[5] + e) % 4294967296, (H[6] + f) % 4294967296, (H[7] + g) % 4294967296, (H[8] + h) % 4294967296
        end
        local out = {}
        for i = 1, is224 and 7 or 8 do out[i] = be32(H[i]) end
        return tconcat(out)
    end

    py.import_module("random")
    local sha512 = py.sha512

    local ALGOS = {
        md5 = { md5, 64, 16 }, sha1 = { sha1, 64, 20 }, sha256 = { sha256, 64, 32 },
        sha224 = { function(m) return sha256(m, true) end, 64, 28 }, sha512 = { sha512, 128, 64 },
    }

    local HashType = py.builtin_class("HASH", nil, "object")
    HashType[py.K.MOD] = "_hashlib"
    local function data_of(x)
        if x == nil or x == None then return "" end
        if getmetatable(x) == py.bytes then return x.s end
        if getmetatable(x) == py.bytearray then return py.bytes_value and py.bytes_value(x) or x.s end
        if type(x) == "string" then throw(Exc.TypeError, "Strings must be encoded before hashing") end
        throw(Exc.TypeError, "object supporting the buffer API required")
    end
    local function new_hash(name, data)
        local algo = ALGOS[name]
        if not algo then throw(Exc.ValueError, "unsupported hash type %s", name) end
        return setmetatable({ name = name, algo = algo, parts = { data_of(data) } }, HashType)
    end
    def(HashType, "update", function(self, data)
        self.parts[#self.parts + 1] = data_of(data)
        return None
    end)
    local function digest(self)
        local s = tconcat(self.parts)
        self.parts = { s }
        return self.algo[1](s)
    end
    def(HashType, "digest", function(self) return py.bytes_of(digest(self)) end)
    def(HashType, "hexdigest", function(self)
        local d = digest(self)
        local out = {}
        for i = 1, #d do out[i] = sformat("%02x", sbyte(d, i)) end
        return tconcat(out)
    end)
    def(HashType, "copy", function(self)
        return setmetatable({ name = self.name, algo = self.algo, parts = { tconcat(self.parts) } }, HashType)
    end)
    def(HashType, "name", py.getset("name", function(self) return self.name end))
    def(HashType, "digest_size", py.getset("digest_size", function(self) return self.algo[3] end))
    def(HashType, "block_size", py.getset("block_size", function(self) return self.algo[2] end))
    def(HashType, "__repr__", function(self) return "<" .. self.name .. " _hashlib.HASH object @ 0x" .. sformat("%x", py.id(self)) .. ">" end)
    py.refresh(HashType)

    local M = {}
    for name in pairs(ALGOS) do
        M[name] = builtin(name, function(data) return new_hash(name, data) end, { args = { "string" }, ndefaults = 1, kwonly = { "usedforsecurity" } })
    end
    M.new = builtin("new", function(name, data) return new_hash(py.strval(name):lower(), data) end, { args = { "name", "data" }, ndefaults = 1 })
    M.algorithms_guaranteed = py.frozenset_of(py.set_new())
    for name in pairs(ALGOS) do py.set_add(M.algorithms_guaranteed, name) end
    M.algorithms_available = M.algorithms_guaranteed
    return py.lua_module("hashlib", M)
end
