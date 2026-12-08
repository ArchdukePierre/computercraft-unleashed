-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's strings package: the parts written in Lua for speed. The rest is Go, compiled with the program.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local U = require "cc.internal.golang.unicode"

local type = type
local sbyte, schar, ssub, sfind, srep, supper, slower = string.byte, string.char, string.sub, string.find, string.rep, string.upper, string.lower
local concat = table.concat
local huge = math.huge
local decode, encode = R.decode, R.encode

local M = {}

local function slice(t, n) return { t, 1, n, n } end

local function small(n)
    if type(n) == "table" then
        if R.isneg and R.isneg(n) then return -huge end
        return huge
    end
    return n
end

local function runeCount(s)
    if not sfind(s, "[\128-\255]") then return #s end
    local n, i, len = 0, 1, #s
    while i <= len do
        local c = sbyte(s, i)
        if c < 0x80 then
            i = i + 1
        else
            local _, size = decode(s, i)
            i = i + size
        end
        n = n + 1
    end
    return n
end
M.runeCount = runeCount

local function index(s, sub)
    if sub == "" then return 0 end
    local i = sfind(s, sub, 1, true)
    if i then return i - 1 end
    return -1
end

local function lastIndex(s, sub)
    if sub == "" then return #s end
    local last, from = nil, 1
    while true do
        local i = sfind(s, sub, from, true)
        if not i then break end
        last = i
        from = i + 1
    end
    if last then return last - 1 end
    return -1
end

local function indexByte(s, c)
    local i = sfind(s, schar(c), 1, true)
    if i then return i - 1 end
    return -1
end

local function lastIndexByte(s, c)
    for i = #s, 1, -1 do
        if sbyte(s, i) == c then return i - 1 end
    end
    return -1
end

local function validRune(r) return (r >= 0 and r < 0xD800) or (r > 0xDFFF and r <= 0x10FFFF) end

local function indexRune(s, r)
    if r >= 0 and r < 0x80 then return indexByte(s, r) end
    if r == 0xFFFD then
        local i, len = 1, #s
        while i <= len do
            local c = sbyte(s, i)
            if c < 0x80 then
                i = i + 1
            else
                local x, size = decode(s, i)
                if x == 0xFFFD then return i - 1 end
                i = i + size
            end
        end
        return -1
    end
    if not validRune(r) then return -1 end
    return index(s, encode(r))
end

M.Contains = function(s, sub) return sub == "" or sfind(s, sub, 1, true) ~= nil end
M.Index = index
M.LastIndex = lastIndex
M.IndexByte = indexByte
M.LastIndexByte = lastIndexByte
M.IndexRune = indexRune
M.ContainsRune = function(s, r) return indexRune(s, r) >= 0 end

local function indexAny(s, chars)
    if chars == "" then return -1 end
    local i, len = 1, #s
    while i <= len do
        local c = sbyte(s, i)
        local r, size = c, 1
        if c >= 0x80 then r, size = decode(s, i) end
        if indexRune(chars, r) >= 0 then return i - 1 end
        i = i + size
    end
    return -1
end
M.IndexAny = indexAny
M.ContainsAny = function(s, chars) return indexAny(s, chars) >= 0 end

local function lastRune(s, stop)
    local c = sbyte(s, stop)
    if c < 0x80 then return c, 1 end
    local lim = stop - 3
    if lim < 1 then lim = 1 end
    local start = stop - 1
    while start >= lim do
        local b = sbyte(s, start)
        if b < 0x80 or b >= 0xC0 then break end
        start = start - 1
    end
    if start < lim then start = lim end
    local r, size = decode(s, start)
    if start + size - 1 ~= stop then return 0xFFFD, 1 end
    return r, size
end
M.lastRune = lastRune

function M.LastIndexAny(s, chars)
    if chars == "" then return -1 end
    local stop = #s
    while stop >= 1 do
        local r, size = lastRune(s, stop)
        stop = stop - size
        if indexRune(chars, r) >= 0 then return stop end
    end
    return -1
end

function M.Count(s, sub)
    if sub == "" then return runeCount(s) + 1 end
    local n, from = 0, 1
    local len = #sub
    while true do
        local i = sfind(s, sub, from, true)
        if not i then return n end
        n = n + 1
        from = i + len
    end
end

function M.HasPrefix(s, p) return #s >= #p and ssub(s, 1, #p) == p end
function M.HasSuffix(s, p) return #s >= #p and (p == "" or ssub(s, -#p) == p) end

function M.EqualFold(s, t)
    local ls, lt = #s, #t
    local i = 1
    while i <= ls and i <= lt do
        local sr, tr = sbyte(s, i), sbyte(t, i)
        if sr >= 0x80 or tr >= 0x80 then break end
        if sr ~= tr then
            if tr < sr then sr, tr = tr, sr end
            if not (sr >= 65 and sr <= 90 and tr == sr + 32) then return false end
        end
        i = i + 1
    end
    if i > ls or i > lt then return ls - i == lt - i end
    local j = i
    while i <= ls do
        local sr, size = decode(s, i)
        i = i + size
        if j > lt then return false end
        local tr, tsize = decode(t, j)
        j = j + tsize
        if tr ~= sr then
            if tr < sr then sr, tr = tr, sr end
            if tr < 0x80 then
                if not (sr >= 65 and sr <= 90 and tr == sr + 32) then return false end
            else
                local r = U.SimpleFold(sr)
                while r ~= sr and r < tr do r = U.SimpleFold(r) end
                if r ~= tr then return false end
            end
        end
    end
    return j > lt
end

function M.Fields(s)
    local out, n = {}, 0
    if not sfind(s, "[\128-\255]") then
        for w in s:gmatch("[^\t\n\v\f\r ]+") do
            n = n + 1
            out[n] = w
        end
        return slice(out, n)
    end
    local isSpace = U.IsSpace
    local i, len, start = 1, #s, nil
    while i <= len do
        local r, size = decode(s, i)
        if isSpace(r) then
            if start then
                n = n + 1
                out[n] = ssub(s, start, i - 1)
                start = nil
            end
        elseif not start then
            start = i
        end
        i = i + size
    end
    if start then
        n = n + 1
        out[n] = ssub(s, start)
    end
    return slice(out, n)
end

function M.Join(elems, sep)
    local n = elems[3]
    if n == 0 then return "" end
    local off = elems[2]
    return concat(elems[1], sep, off, off + n - 1)
end

function M.join(parts)
    local n = parts[3]
    if n == 0 then return "" end
    local off = parts[2]
    return concat(parts[1], "", off, off + n - 1)
end

function M.byteString(c) return schar(c) end

function M.repeat_(s, count)
    count = small(count)
    if count == 0 or s == "" then return "" end
    if count == huge or #s * count > 0x7FFFFFFF then
        R.panic("strings: Repeat output length overflow")
    end
    if #s * count > 0x4000000 then R.fatalerror("runtime: out of memory") end
    return srep(s, count)
end
M["repeat"] = M.repeat_

function M.Replace(s, old, new, n)
    n = small(n)
    if old == new or n == 0 then return s end
    local m = M.Count(s, old)
    if m == 0 then return s end
    if n < 0 or m < n then n = m end
    local out, start = {}, 1
    for i = 0, n - 1 do
        local j = start
        if old == "" then
            if i > 0 then
                local c = sbyte(s, start)
                local size = 1
                if c >= 0x80 then size = select(2, decode(s, start)) end
                j = j + size
            end
        else
            j = sfind(s, old, start, true)
        end
        out[#out + 1] = ssub(s, start, j - 1)
        out[#out + 1] = new
        start = j + #old
    end
    out[#out + 1] = ssub(s, start)
    return concat(out)
end

local function explode(s, n)
    local l = runeCount(s)
    if n < 0 or n > l then n = l end
    local out, i = {}, 1
    for k = 1, n - 1 do
        local c = sbyte(s, i)
        local size = 1
        if c >= 0x80 then size = select(2, decode(s, i)) end
        out[k] = ssub(s, i, i + size - 1)
        i = i + size
    end
    if n > 0 then out[n] = ssub(s, i) end
    return slice(out, n)
end

local function genSplit(s, sep, save, n)
    n = small(n)
    if n == 0 then return R.NILS end
    if sep == "" then return explode(s, n) end
    if n < 0 then n = M.Count(s, sep) + 1 end
    if n > #s + 1 then n = #s + 1 end
    local out, i, from = {}, 0, 1
    local len = #sep
    while i < n - 1 do
        local m = sfind(s, sep, from, true)
        if not m then break end
        i = i + 1
        out[i] = ssub(s, from, m - 1 + save)
        from = m + len
    end
    i = i + 1
    out[i] = ssub(s, from)
    return { out, 1, i, n }
end

function M.SplitN(s, sep, n) return genSplit(s, sep, 0, n) end
function M.SplitAfterN(s, sep, n) return genSplit(s, sep, #sep, n) end

local function mapRunes(s, f)
    local out, i, len = {}, 1, #s
    while i <= len do
        if #out % 4096 == 4095 then R.tick() end
        local c = sbyte(s, i)
        if c < 0x80 then
            local r = f(c)
            if r >= 0 then out[#out + 1] = r < 0x80 and schar(r) or encode(r) end
            i = i + 1
        else
            local r, size = decode(s, i)
            r = f(r)
            if r >= 0 then out[#out + 1] = encode(r) end
            i = i + size
        end
    end
    return concat(out)
end
M.mapRunes = mapRunes

function M.ToUpper(s)
    if not sfind(s, "[\128-\255]") then return supper(s) end
    return mapRunes(s, U.ToUpper)
end

function M.ToLower(s)
    if not sfind(s, "[\128-\255]") then return slower(s) end
    return mapRunes(s, U.ToLower)
end

function M.ToTitle(s)
    if not sfind(s, "[\128-\255]") then return supper(s) end
    return mapRunes(s, U.ToTitle)
end

local function isSeparator(r)
    if r <= 0x7F then
        if (r >= 48 and r <= 57) or (r >= 97 and r <= 122) or (r >= 65 and r <= 90) or r == 95 then return false end
        return true
    end
    if U.IsLetter(r) or U.IsDigit(r) then return false end
    return U.IsSpace(r)
end

function M.Title(s)
    local prev = 32
    return mapRunes(s, function(r)
        if isSeparator(prev) then
            prev = r
            return U.ToTitle(r)
        end
        prev = r
        return r
    end)
end

local function cutter(cutset)
    if #cutset == 1 and sbyte(cutset, 1) < 0x80 then
        local b = sbyte(cutset, 1)
        return function(r) return r == b end
    end
    if not sfind(cutset, "[\128-\255]") then
        local set = {}
        for i = 1, #cutset do set[sbyte(cutset, i)] = true end
        return function(r) return set[r] == true end
    end
    return function(r) return indexRune(cutset, r) >= 0 end
end

local function trimLeft(s, has)
    local i, len = 1, #s
    while i <= len do
        local c = sbyte(s, i)
        local r, size = c, 1
        if c >= 0x80 then r, size = decode(s, i) end
        if not has(r) then break end
        i = i + size
    end
    return ssub(s, i)
end

local function trimRight(s, has)
    local stop = #s
    while stop >= 1 do
        local r, size = lastRune(s, stop)
        if not has(r) then break end
        stop = stop - size
    end
    return ssub(s, 1, stop)
end

local function asciiOnlyCutset(cutset)
    return not sfind(cutset, "[\128-\255]")
end

function M.Trim(s, cutset)
    if s == "" or cutset == "" then return s end
    local has = cutter(cutset)
    if asciiOnlyCutset(cutset) then
        local i, j = 1, #s
        while i <= j and has(sbyte(s, i)) do i = i + 1 end
        while j >= i and has(sbyte(s, j)) do j = j - 1 end
        return ssub(s, i, j)
    end
    return trimLeft(trimRight(s, has), has)
end

function M.TrimLeft(s, cutset)
    if s == "" or cutset == "" then return s end
    local has = cutter(cutset)
    if asciiOnlyCutset(cutset) then
        local i, len = 1, #s
        while i <= len and has(sbyte(s, i)) do i = i + 1 end
        return ssub(s, i)
    end
    return trimLeft(s, has)
end

function M.TrimRight(s, cutset)
    if s == "" or cutset == "" then return s end
    local has = cutter(cutset)
    if asciiOnlyCutset(cutset) then
        local j = #s
        while j >= 1 and has(sbyte(s, j)) do j = j - 1 end
        return ssub(s, 1, j)
    end
    return trimRight(s, has)
end

function M.TrimSpace(s)
    local _, j = sfind(s, "^[\t\n\v\f\r ]*")
    local start = j + 1
    local stop = #s
    while stop >= start do
        local c = sbyte(s, stop)
        if c == 32 or (c >= 9 and c <= 13) then stop = stop - 1 else break end
    end
    local first, last = sbyte(s, start), sbyte(s, stop)
    if (first and first >= 0x80) or (last and stop >= start and last >= 0x80) then
        local sub = ssub(s, start, stop)
        return trimLeft(trimRight(sub, U.IsSpace), U.IsSpace)
    end
    return ssub(s, start, stop)
end

function M.replace(s, oldnew)
    local arr, off, n = oldnew[1], oldnew[2], oldnew[3]
    local olds, news, seen, nk = {}, {}, {}, 0
    local hasEmpty = false
    for k = 0, n - 1, 2 do
        local o = arr[off + k]
        if not seen[o] then
            seen[o] = true
            nk = nk + 1
            olds[nk], news[nk] = o, arr[off + k + 1]
            if o == "" then hasEmpty = true end
        end
    end
    local nextp = {}
    for k = 1, nk do
        if olds[k] ~= "" then nextp[k] = sfind(s, olds[k], 1, true) or huge end
    end
    local out, last, i, len = {}, 1, 1, #s
    local prevEmpty = false
    while i <= len + 1 do
        local best
        for k = 1, nk do
            local o = olds[k]
            if o == "" then
                if not prevEmpty then
                    best = k
                    break
                end
            else
                if nextp[k] < i then nextp[k] = sfind(s, o, i, true) or huge end
                if nextp[k] == i then
                    best = k
                    break
                end
            end
        end
        if best then
            out[#out + 1] = ssub(s, last, i - 1)
            out[#out + 1] = news[best]
            local o = olds[best]
            prevEmpty = o == ""
            i = i + #o
            last = i
        else
            prevEmpty = false
            if hasEmpty then
                i = i + 1
            else
                local m = huge
                for k = 1, nk do
                    if nextp[k] < m then m = nextp[k] end
                end
                if m == huge then break end
                i = m
            end
        end
    end
    out[#out + 1] = ssub(s, last)
    return concat(out)
end

return M
