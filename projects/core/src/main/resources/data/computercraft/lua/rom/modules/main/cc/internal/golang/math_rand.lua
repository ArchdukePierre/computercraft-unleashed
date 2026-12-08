-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's math/rand package: the generator (xoshiro128**, two outputs to a 63-bit value).

A seeded source gives the same numbers every run, but not the same numbers as Go's own generator.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local floor, log, sqrt, cos, pi = math.floor, math.log, math.sqrt, math.cos, math.pi
local bxor, bor, lshift, rshift = bit32.bxor, bit32.bor, bit32.lshift, bit32.rshift

local TWO32 = 4294967296

local M = {}

local function mul32(a, b)
    local al, ah = a % 65536, floor(a / 65536)
    return (al * b + (ah * (b % 65536)) * 65536) % TWO32
end

local function rotl(x, k) return bor(lshift(x, k), rshift(x, 32 - k)) end

local function seedState(st, seed)
    local h, l = R.split(seed)
    local z = bxor(l, mul32(h, 0x9E3779B9))
    for i = 1, 4 do
        z = (z + 0x9E3779B9) % TWO32
        local x = z
        x = mul32(bxor(x, rshift(x, 16)), 0x85EBCA6B)
        x = mul32(bxor(x, rshift(x, 13)), 0xC2B2AE35)
        st[i] = bxor(x, rshift(x, 16))
    end
    if st[1] == 0 and st[2] == 0 and st[3] == 0 and st[4] == 0 then st[1] = 1 end
end

local function next32(st)
    local s0, s1, s2, s3 = st[1], st[2], st[3], st[4]
    local result = mul32(rotl(mul32(s1, 5), 7), 9)
    local t = lshift(s1, 9)
    s2 = bxor(s2, s0)
    s3 = bxor(s3, s1)
    s1 = bxor(s1, s2)
    s0 = bxor(s0, s3)
    s2 = bxor(s2, t)
    s3 = rotl(s3, 11)
    st[1], st[2], st[3], st[4] = s0, s1, s2, s3
    return result
end

local function next63(st)
    local hi = rshift(next32(st), 1)
    local lo = next32(st)
    return R.ibox(hi, lo)
end

function M.newState(seed)
    local st = {}
    seedState(st, seed)
    return R.opaque(st)
end

function M.next63(state) return next63(R.unbox(state)) end
function M.reseed(state, seed) seedState(R.unbox(state), seed) end

local global
local function globalState()
    if not global then
        global = {}
        seedState(global, R.wallnanos())
    end
    return global
end

function M.global63() return next63(globalState()) end
function M.globalSeed(seed) seedState(globalState(), seed) end

function M.normal(a, b)
    if a <= 0 then a = 1e-300 end
    return sqrt(-2 * log(a)) * cos(2 * pi * b)
end

function M.logf(a) return log(a) end

return M
