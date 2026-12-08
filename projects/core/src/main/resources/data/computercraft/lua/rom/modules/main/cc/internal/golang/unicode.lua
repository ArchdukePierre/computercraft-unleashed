-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's unicode package: character classes and case mapping, from the Unicode 15.0 tables Go 1.22 uses.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local sbyte = string.byte

local CATS = "PsW1n1p3n1j3k1n1o1n1i1n1e2nAo2n3W2jQn1k1q1h1q1X1jQo1k1o1v1sX1n1p1r4n1q1r1a1l1o1w1r1q1r1o1g1q2X1n1q2g1a1m1g1n3W1oNW1X7oOX1W8X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W2X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W2X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X2W1X1W1X1W3X2W1X1W1X2W1X3W2X4W1X2W1X3W3X2W1X2W1X1W1X1W1X2W1X1W2X1W1X2W1X3W1X1W1X2a2W1X1a3W4Y1X1W1Y1X1W1Y1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W2X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W2Y1X1W1X1W1X3W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W7X2W1X2W2X1W1X4W1X1W1X1W1X1W1X1ab2X1ZRqIZ4qCZEq5Z7q1Z1q1bHWm3X1W1X1Z1q1W1X1z1Z2X1n3W1z1q4W2n1W1z3W1z1W1X2W1zHW1X9WZ1X1W2X3W3X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W5X1o1W1X1W1X2W2Xp1Wm1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1r1b1d5W2X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X2W1X1W1X1W1X1W1X1W1X1W1X1W2X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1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q1X3W8q5z3X2z3X1W2Y4q1z2s1wBi5n6l2m1j1l1m2j1l1n1t8u1w1s5n1l9m1n1h4n2o3j1k1n1oBn1h1n1sAw1z5w1gAZ1z1g2o6j3k1Z1g1oAj3k1z1Z1zDp3zX1bFdDb4d1b3zCrFW2r1W4r1X2W1X3W2X3r1W1r1o2W1r5W6r1W1r1W1r1W1r4X1W1X4a1X4r1X2W2o2W5X1r4o1r1X2r1g1fGWZ1X1f1g4r1z2o4r5o5r2o4r1o2r1o2r1o7r1oVr2o2r1o1r1oVri8j8k1j1k1r1oKr2j7k1r1on2r1oUrPoe1r6zb2rPzBgLry1gk2rMot5r1o9r1os1r8ol3r1ju7k1j1k1j1k1j1k1j1k1j1k1j1k1g1rUoi1j5k1o1jVk1j1k1j1k1j1k1j1k1o1rGoW8jZ4k1j1k1j1k1j1k1j1k1j1k1j1k1j1k1j1k1j1k1j1k1o1j/1k1j1k1o1jW1k1o1rY8om1rLo2r6zd1r2zW1r1Wf3Xm1Wm1X1W1X3W2X1W1X1W1X1W1X4W1X1W2X1Z6W2X3W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1r2W6X1W1X1b1W3X1z1n5g4n1X2zc1X1z1X5z1a2zu1Z7n1z1bEa1zNa9z7a1z7a1z7a1z7a1z7a1z7a1z7a1z7b1nW1l2m1l1m1n1l3m1n1l1m1n1i9n1i2n1l1m1n1l2m1j1k1j1k1j1k1j1k1n1Z5n1iAn2i4n1j1n1rDn2j3k1j1k1j1k1j1k1i1z1rY1zQr1zv2rCzs6rQzCs4n1r3Z1a1f1j1k1j1k1j1k1j1k1j1k1r1j2k1j1k1j1k1j1k1i1j1k1r2f1b9c4i2Z1r5f2Z3a1n1r1z2a1zs2b2q2Z2a2i1a1nw2Z1a3z1a5zh1a1z+2r1g2r4aArW1za1aCrGzVg1rAgUr8g1rFgW1rAgd1rFaWArWk6aW2ZrmKa1ztZ1r3zt1a9Ze1n6a2Zi8n1a3eGaAz2WKX1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W1X1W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"
local CASES = "X2o10W20W1o1/10/1q20kk10kk1Bi10W20OC0W208i1/10/1OC/10/170o70o71/2m100jC010lE0lE1B7VHx2k100n701B60tI0tI10cC0cC100aD017400yC01002010101120wC02002010101200+40100qC0100sC01002010101100wC0100+C010Y60Y6100cD0100YD0100201010110cA0cA200cD0100gD010a80a8100iD01B600qD01002010101100qD03002010101100qD01002010101120oD027400sD01002010101300201010120m30m35004210120103011004210120103011004210120103011VG0z40z41Z1J004210120103011002010101100X60100l301l2e100Z802Z1O00sYL01002010101100bA0100mYL012+ZL0+ZL2002010101100bC0100g40100k401JA0+XL0+XL10uXL0uXL10yXL0yXL10ZD0ZD10xC0xC22vC0vC30pC0pC20rC0rC10+qo20+qo240vC0vC10sqo20sqo220zC0zC20moo20moo210eqo20eqo220XD0XD10bD0bD10eqo20eqo210k/K0k/K10Yqo20Yqo230bD0bD20w/K0w/K10fD0fD30hD0hD80k+K0k+K30pD0pD20cqo20cqo210pD0pD40qoo20qoo210pD0pD10f40f412nD0nD20j40j460rD0rDB0gno20gno210ano20ano2d50e50e5h17600201010144a80a8400e70700i20240g20400W40220+303W10W20IG0W2090h20h214f20f24W1/10/1H0z10z11G/10/190/30/312z30z3200G010x30x310n30n340z20z210h30h310F0F1l1O0h50h510/40/410E0E10d70d7100t3010/50/52002010101100D01002010101240Z803U0W50G+10W20W1+1/10/1W1U/40/4GZ2g1h3s100U01RE0T0T1/5X3g20W30m1g2/20/2/v2g20WcE0d100WcE0600WcE03q2Wy500j14Wy500ZL+40Wzh20m2A0G08AF0Fea20xcC0xcC10vcC0vcC10dcC0dcC12ZcC0ZcC20bcC0bcC10tbC0tbC10fYC0fYC10aya20aya28q20/x50j140/x50y50eWb20eWb240ik70ik7H0mZb20mZb2o3h9x40r30r3300zxE02/5W3EG0G8E0F08AG0G8A0F08EG0G8E0F08EG0G8E0F08AG0G8A0F090G0G20G0G20G0G20G0G200F0200F0200F0200F01EG0G8E0F082q40q426i50i542e60e622W80W822W70W722y70y74EG0G8E0F08EG0G8E0F08EG0G8E0F082G0G30I0I520F0220p40200H020fYE0fYE50I0I560h50400H042G0G820F0220d6062G0G50E0E320F0220/60200D070I0I520/70220x70200H0g900vrE0400zhG0100haG0700u10S0t10t1IU0W10GUV0VJ002010101oPo10q10Qo1p10p1mv1+20W30m1+2/20/2m1002010101100j/K0100hk70100j+K010rYL0rYL10lYL0lYL1B600tXL0100v/K0100zXL0100xXL020020101012002010101820zZL02d6h377002010101Dg2/bE0/bEd10/bE0/bE60/bE0/bEpeUx2W2t1Y5RGx3d27400dWb201JD002010101100loo203740W30W32d1K00dqo20100zqo20100rqo20100Xqo20100dqo20200Zno20100poo20100fno20100Ww101VG00/20100bqo20100lZb2017900201010157V002010101zQ0/v10/v1T+4/yh20/yh2nzKo10W20W1o1/10/1/b1k20m20e1k2l20l2e4c20m20e1c2l20l2u4K0k20CS0k20GC0k20820k203Kj20j2CSj20j2GCj20j282j20j2bs1a30W40W2a3/30/3W/2+10W20W1+1/10/1WiL+10W20W1+1/10/1WrUY20a20Y1Y2Z20Z2"
local ORBITS = "h3+hG8uGi3+xE6iaGh2010p423232d12oD+1Fy13W43o11gWE1i32jm14i11W3124U3wrE8c2Z1t5+1yaC2waCAeaC3aaC1aaC8uZCPeYCXX62zEq3zAndEeBvtE4zjG1hcGWfX1bya2"
local SCRIPTS = {
    Han = "WqBP2u2Dr6m1020Q8F3bU/j6X2/lKXeMjB3f3feT1D1lWa1/sf1X1vX47z63Xq5Fmf7WX3zGZl1gw46/Y4",
    Latin = "X2P7Pm10G06M2U2WEe14ym6b17m1636C2b2Y2/7oB0E0HCk4170S0Ie1us2VZrUb34/1612024PDnPg12823tyJ6xW1P7PcX252f128cwr1U75",
    Greek = "mR3223320502022202J2+1FFdf64p1454r20XAL353b135372020202U3q12E2D352I3228e90/nY10xkLk2I0WZq1b2",
    Cyrillic = "WW1a43e5nw58Z50j20eZ4VXYU/2lyL1Xmu1z1Y10",
}
local ALPHA = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz+/"
local DEC = {}
for i = 1, 64 do DEC[sbyte(ALPHA, i)] = i - 1 end

local function unpackNumbers(s)
    local out, n, i, len = {}, 0, 1, #s
    local v, shift = 0, 1
    while i <= len do
        local d = DEC[sbyte(s, i)]
        i = i + 1
        if d >= 32 then
            v = v + (d - 32) * shift
            shift = shift * 32
        else
            n = n + 1
            out[n] = v + d * shift
            v, shift = 0, 1
        end
    end
    return out, n
end

local function unzig(v)
    if v % 2 == 0 then return v / 2 end
    return -(v + 1) / 2
end

local catStart, catCode, ncat = {}, {}, 0
do
    local nums, n = unpackNumbers(CATS)
    local at = 0
    for k = 1, n do
        local v = nums[k]
        local code = v % 32
        at = at + (v - code) / 32
        ncat = ncat + 1
        catStart[ncat], catCode[ncat] = at, code
    end
end

local LU, LL, LT, LM, LO, MN, MC, ME, ND, NL, NO = 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10
local PC, PO, SM, SO, ZS, ZL, ZP, CC, CF, CS, CO, CN = 11, 17, 18, 21, 22, 23, 24, 25, 26, 27, 28, 29

local latin = {}

local function category(r)
    if r < 0 or r > 0x10FFFF then return CN end
    local lo, hi = 1, ncat
    while lo < hi do
        local mid = lo + (hi - lo + 1 - (hi - lo + 1) % 2) / 2
        if catStart[mid] <= r then lo = mid else hi = mid - 1 end
    end
    return catCode[lo]
end

for r = 0, 255 do latin[r] = category(r) end

local function cat(r)
    if r >= 0 and r < 256 then return latin[r] end
    return category(r)
end

local caseLo, caseHi, caseU, caseL, caseT, ncase = {}, {}, {}, {}, {}, 0
do
    local nums, n = unpackNumbers(CASES)
    local k, at = 1, 0
    while k <= n do
        at = at + nums[k]
        local len = nums[k + 1]
        ncase = ncase + 1
        caseLo[ncase] = at
        if len % 2 == 1 then
            caseHi[ncase] = at + (len - 1) / 2
            caseU[ncase] = true
            k = k + 2
        else
            caseHi[ncase] = at + len / 2
            caseU[ncase], caseL[ncase], caseT[ncase] = unzig(nums[k + 2]), unzig(nums[k + 3]), unzig(nums[k + 4])
            k = k + 5
        end
    end
end

local UPPER, LOWER, TITLE = 0, 1, 2

local function caseRange(r)
    local lo, hi = 1, ncase
    while lo <= hi do
        local mid = lo + (hi - lo - (hi - lo) % 2) / 2
        if r < caseLo[mid] then
            hi = mid - 1
        elseif r > caseHi[mid] then
            lo = mid + 1
        else
            return mid
        end
    end
    return nil
end

local function convert(which, r, k)
    local d = caseU[k]
    if d == true then
        local off = r - caseLo[k]
        return caseLo[k] + (off - off % 2) + (which == LOWER and 1 or 0)
    end
    if which == UPPER then return r + d end
    if which == LOWER then return r + caseL[k] end
    return r + caseT[k]
end

local function to(which, r)
    local k = caseRange(r)
    if not k then return r end
    return convert(which, r, k)
end

local orbit = {}
do
    local nums, n = unpackNumbers(ORBITS)
    local at = 0
    for k = 1, n, 2 do
        at = at + nums[k]
        orbit[at] = at + unzig(nums[k + 1])
    end
end

local scripts = {}
local function script(name)
    local s = scripts[name]
    if s then return s end
    local nums, n = unpackNumbers(SCRIPTS[name])
    local los, his, at = {}, {}, 0
    for k = 1, n, 2 do
        local lo = at + nums[k]
        los[#los + 1], his[#his + 1] = lo, lo + nums[k + 1]
        at = lo + nums[k + 1]
    end
    s = { los, his }
    scripts[name] = s
    return s
end

local function inRanges(s, r)
    local los, his = s[1], s[2]
    local lo, hi = 1, #los
    while lo <= hi do
        local mid = lo + (hi - lo - (hi - lo) % 2) / 2
        if r < los[mid] then
            hi = mid - 1
        elseif r > his[mid] then
            lo = mid + 1
        else
            return true
        end
    end
    return false
end

local M = {}

local function isLetter(r) local c = cat(r) return c <= LO end
local function isMark(r) local c = cat(r) return c >= MN and c <= ME end
local function isNumber(r) local c = cat(r) return c >= ND and c <= NO end
local function isPunct(r) local c = cat(r) return c >= PC and c <= PO end
local function isSymbol(r) local c = cat(r) return c >= SM and c <= SO end

local function isSpace(r)
    if r <= 0xFF then
        return r == 32 or (r >= 9 and r <= 13) or r == 0x85 or r == 0xA0
    end
    return r == 0x1680 or (r >= 0x2000 and r <= 0x200A) or r == 0x2028 or r == 0x2029 or r == 0x202F
        or r == 0x205F or r == 0x3000
end

local function isPrint(r)
    if r == 32 then return true end
    local c = cat(r)
    return c <= SO
end

local function isGraphic(r)
    local c = cat(r)
    return c <= ZS
end

M.IsLetter = isLetter
M.IsMark = isMark
M.IsNumber = isNumber
M.IsPunct = isPunct
M.IsSymbol = isSymbol
M.IsSpace = isSpace
M.IsPrint = isPrint
M.isprint = isPrint
M.IsGraphic = isGraphic

function M.IsDigit(r)
    if r <= 0xFF then return r >= 48 and r <= 57 end
    return cat(r) == ND
end

function M.IsUpper(r) return cat(r) == LU end
function M.IsLower(r) return cat(r) == LL end
function M.IsTitle(r) return cat(r) == LT end

function M.IsControl(r)
    return (r >= 0 and r < 32) or (r >= 0x7F and r < 0xA0)
end

function M.ToUpper(r)
    if r < 0x80 then
        if r >= 97 and r <= 122 then return r - 32 end
        return r
    end
    return to(UPPER, r)
end

function M.ToLower(r)
    if r < 0x80 then
        if r >= 65 and r <= 90 then return r + 32 end
        return r
    end
    return to(LOWER, r)
end

function M.ToTitle(r)
    if r < 0x80 then
        if r >= 97 and r <= 122 then return r - 32 end
        return r
    end
    return to(TITLE, r)
end

function M.SimpleFold(r)
    if r < 0 or r > 0x10FFFF then return r end
    local o = orbit[r]
    if o then return o end
    local k = caseRange(r)
    if not k then return r end
    local l = convert(LOWER, r, k)
    if l ~= r then return l end
    return convert(UPPER, r, k)
end

local groups = {
    L = { LU, LO }, Lu = { LU, LU }, Ll = { LL, LL }, Lt = { LT, LT }, Lm = { LM, LM }, Lo = { LO, LO },
    M = { MN, ME }, Mn = { MN, MN }, Mc = { MC, MC }, Me = { ME, ME },
    N = { ND, NO }, Nd = { ND, ND }, Nl = { NL, NL }, No = { NO, NO },
    P = { PC, PO }, S = { SM, SO }, Z = { ZS, ZP }, Zs = { ZS, ZS }, Zl = { ZL, ZL }, Zp = { ZP, ZP },
    Cc = { CC, CC }, Cf = { CF, CF }, Cs = { CS, CS }, Co = { CO, CO },
}

function M.inTable(name, r)
    local g = groups[name]
    if g then
        local c = cat(r)
        return c >= g[1] and c <= g[2]
    end
    if name == "White_Space" then return isSpace(r) end
    if SCRIPTS[name] then return inRanges(script(name), r) end
    return false
end

M.category = cat

return M
