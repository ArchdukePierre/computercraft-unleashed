-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's time package: clocks, sleeping, timers and formatting.

Programs see the computer's clock when it has one. Times are shown in UTC, as on the Go playground.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local type = type
local sbyte, ssub, sfmt, srep = string.byte, string.sub, string.format, string.rep
local concat = table.concat
local floor = math.floor

local M = {}

local function num(x)
    if type(x) == "table" then return R.tofloat(x) end
    return x
end

M.itoa = R.itoa

local function frac(digits, prec)
    local n = #digits
    local f
    if n > prec then
        f = ssub(digits, n - prec + 1)
        digits = ssub(digits, 1, n - prec)
    else
        f = srep("0", prec - n) .. digits
        digits = "0"
    end
    f = f:gsub("0+$", "")
    if f ~= "" then f = "." .. f end
    return digits, f
end

function M.Duration_String(d)
    local s = R.itoa(d)
    local neg = sbyte(s, 1) == 45
    if neg then s = ssub(s, 2) end
    local out
    if #s <= 9 then
        local u = tonumber(s)
        if u == 0 then return "0s" end
        local unit, prec
        if u < 1000 then
            unit, prec = "ns", 0
        elseif u < 1000000 then
            unit, prec = "\194\181s", 3
        else
            unit, prec = "ms", 6
        end
        local whole, f = frac(s, prec)
        out = whole .. f .. unit
    else
        local whole, f = frac(s, 9)
        local secs = tonumber(whole)
        out = (secs % 60) .. f .. "s"
        local mins = floor(secs / 60)
        if mins > 0 then
            out = (mins % 60) .. "m" .. out
            local hours = floor(mins / 60)
            if hours > 0 then out = sfmt("%d", hours) .. "h" .. out end
        end
    end
    if neg then out = "-" .. out end
    return out
end

local units = { ns = 1, us = 1000, ["\194\181s"] = 1000, ["\206\188s"] = 1000, ms = 1000000, s = 1000000000,
    m = 60000000000, h = 3600000000000, }

local TWO63 = R.ubox(2147483648, 0)

local function ugt(a, b) return R.uvcmp(a, b) > 0 end

function M.parseDuration(s)
    local i, n = 1, #s
    local neg = false
    local c = sbyte(s, 1)
    if c == 45 or c == 43 then
        neg = c == 45
        i = 2
    end
    if ssub(s, i) == "0" then return 0, 0, "" end
    if i > n then return 0, 1, "" end
    local d = 0
    while i <= n do
        c = sbyte(s, i)
        if not (c == 46 or (c >= 48 and c <= 57)) then return 0, 1, "" end
        local v, pre = 0, false
        while i <= n do
            c = sbyte(s, i)
            if c < 48 or c > 57 then break end
            if ugt(v, R.udiv(TWO63, 10)) then return 0, 1, "" end
            v = R.uadd(R.umul(v, 10), c - 48)
            if ugt(v, TWO63) then return 0, 1, "" end
            pre = true
            i = i + 1
        end
        local f, scale, post = 0, 1, false
        if i <= n and sbyte(s, i) == 46 then
            i = i + 1
            local overflow = false
            while i <= n do
                c = sbyte(s, i)
                if c < 48 or c > 57 then break end
                post = true
                if not overflow then
                    if ugt(f, R.udiv(R.usub(TWO63, 1), 10)) then
                        overflow = true
                    else
                        local y = R.uadd(R.umul(f, 10), c - 48)
                        if ugt(y, TWO63) then
                            overflow = true
                        else
                            f = y
                            scale = scale * 10
                        end
                    end
                end
                i = i + 1
            end
        end
        if not pre and not post then return 0, 1, "" end
        local j = i
        while j <= n do
            c = sbyte(s, j)
            if c == 46 or (c >= 48 and c <= 57) then break end
            j = j + 1
        end
        if j == i then return 0, 2, "" end
        local u = ssub(s, i, j - 1)
        i = j
        local unit = units[u]
        if not unit then return 0, 3, u end
        if ugt(v, R.udiv(TWO63, unit)) then return 0, 1, "" end
        v = R.umul(v, unit)
        if f ~= 0 then
            v = R.uadd(v, R.ftou(num(f) * (unit / scale)))
            if ugt(v, TWO63) then return 0, 1, "" end
        end
        d = R.uadd(d, v)
        if ugt(d, TWO63) then return 0, 1, "" end
    end
    if neg then
        if type(d) == "number" then return -d, 0, "" end
        return R.u2i(R.uneg(d)), 0, ""
    end
    if ugt(d, R.usub(TWO63, 1)) then return 0, 1, "" end
    return R.u2i(d), 0, ""
end

function M.quote(s)
    local out = { '"' }
    local i, n = 1, #s
    while i <= n do
        local c = sbyte(s, i)
        if c >= 0x80 or c < 32 then
            local r, width = R.decode(s, i)
            if r == 0xFFFD then width = 1 end
            if r == 0xFFFD and ssub(s, i, i + 2) == "\239\191\189" then width = 3 end
            for j = 0, width - 1 do out[#out + 1] = sfmt("\\x%02x", sbyte(s, i + j)) end
            i = i + width
        else
            if c == 34 or c == 92 then out[#out + 1] = "\\" end
            out[#out + 1] = string.char(c)
            i = i + 1
        end
    end
    out[#out + 1] = '"'
    return concat(out)
end

function M.nowNanos() return R.wallnanos() end

function M.monoNanos() return floor(R.monotime() * 1e9 + 0.5) + 1 end

function M.monoString(m)
    local s = R.itoa(m)
    if #s <= 9 then s = srep("0", 10 - #s) .. s end
    return ssub(s, 1, #s - 9) .. "." .. ssub(s, #s - 8)
end

function M.Sleep(d)
    R.sleep(num(d) / 1e9)
end

function M.newTimer(d, f)
    local secs = num(d) / 1e9
    if secs < 0 then secs = 0 end
    return R.opaque(R.addtimer(secs, nil, function() R.go(f) end))
end

function M.newTicker(d, f)
    local period = num(d) / 1e9
    local ticker = { ticker = true, stopped = false }
    local function arm(delay)
        if delay < 0 then delay = 0 end
        ticker.cur = R.addtimer(delay, nil, function()
            if ticker.stopped then return end
            local at = ticker.cur.at
            R.go(f)
            arm(at + period - R.monotime())
        end)
    end
    arm(period)
    return R.opaque(ticker)
end

function M.stopTimer(id)
    if id == nil then return false end
    local t = R.unbox(id)
    if type(t) ~= "table" then return false end
    if t.ticker then
        local was = not t.stopped
        t.stopped = true
        if t.cur then R.stoptimer(t.cur) end
        return was
    end
    return R.stoptimer(t)
end

local longMonths = { "January", "February", "March", "April", "May", "June", "July", "August", "September", "October",
    "November", "December", }
local longDays = { "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday" }

local function pad(v, width)
    local neg = v < 0
    if neg then v = -v end
    local s = sfmt("%d", v)
    if #s < width then s = srep("0", width - #s) .. s end
    if neg then s = "-" .. s end
    return s
end

local function isLower(c) return c and c >= 97 and c <= 122 end
local function isDigit(c) return c and c >= 48 and c <= 57 end

local function nextChunk(layout, i)
    local n = #layout
    local function at(k) return ssub(layout, i, i + k - 1) end
    local c = sbyte(layout, i)
    if c == 74 then
        if at(3) == "Jan" then
            if at(7) == "January" then return "January", 7 end
            if not isLower(sbyte(layout, i + 3)) then return "Jan", 3 end
        end
    elseif c == 77 then
        if at(3) == "Mon" then
            if at(6) == "Monday" then return "Monday", 6 end
            if not isLower(sbyte(layout, i + 3)) then return "Mon", 3 end
        end
        if at(3) == "MST" then return "MST", 3 end
    elseif c == 48 then
        local c1 = sbyte(layout, i + 1)
        if c1 and c1 >= 49 and c1 <= 54 then return at(2), 2 end
        if at(3) == "002" then return "002", 3 end
    elseif c == 49 then
        if sbyte(layout, i + 1) == 53 then return "15", 2 end
        return "1", 1
    elseif c == 50 then
        if at(4) == "2006" then return "2006", 4 end
        return "2", 1
    elseif c == 95 then
        if sbyte(layout, i + 1) == 50 then
            if ssub(layout, i + 1, i + 4) == "2006" then return nil end
            return "_2", 2
        end
        if at(3) == "__2" then return "__2", 3 end
    elseif c == 51 then
        return "3", 1
    elseif c == 52 then
        return "4", 1
    elseif c == 53 then
        return "5", 1
    elseif c == 80 then
        if sbyte(layout, i + 1) == 77 then return "PM", 2 end
    elseif c == 112 then
        if sbyte(layout, i + 1) == 109 then return "pm", 2 end
    elseif c == 45 then
        for _, z in ipairs({ "-070000", "-07:00:00", "-0700", "-07:00", "-07" }) do
            if at(#z) == z then return z, #z end
        end
    elseif c == 90 then
        for _, z in ipairs({ "Z070000", "Z07:00:00", "Z0700", "Z07:00", "Z07" }) do
            if at(#z) == z then return z, #z end
        end
    elseif c == 46 or c == 44 then
        local d = sbyte(layout, i + 1)
        if d == 48 or d == 57 then
            local j = i + 1
            while j <= n and sbyte(layout, j) == d do j = j + 1 end
            if not isDigit(sbyte(layout, j)) then
                return { sep = string.char(c), trim = d == 57, digits = j - i - 1 }, j - i
            end
        end
    end
    return nil
end

local function zoneDigits(offset, std)
    if sbyte(std, 1) == 90 and offset == 0 then return "Z" end
    local form = ssub(std, 2)
    local zone = offset >= 0 and floor(offset / 60) or -floor(-offset / 60)
    local abs, sign = offset, "+"
    if zone < 0 then sign, zone, abs = "-", -zone, -offset end
    local out = sign .. pad(floor(zone / 60), 2)
    if form == "07:00" or form == "07:00:00" then out = out .. ":" end
    if form ~= "07" then out = out .. pad(zone % 60, 2) end
    if form == "070000" or form == "07:00:00" then
        if form == "07:00:00" then out = out .. ":" end
        out = out .. pad(abs % 60, 2)
    end
    return out
end

function M.format(_, layout, y, mo, d, wd, yd, h, mi, s, ns, zone, offset)
    local out = {}
    local i, n = 1, #layout
    local lit = i
    while i <= n do
        local std, len = nextChunk(layout, i)
        if std then
            if lit < i then out[#out + 1] = ssub(layout, lit, i - 1) end
            local v
            if type(std) == "table" then
                if not (std.trim and (std.digits == 0 or ns == 0)) then
                    local digits = ssub(pad(ns, 9), 1, std.digits)
                    if std.trim then digits = digits:gsub("0+$", "") end
                    if digits ~= "" or not std.trim then v = std.sep .. digits end
                end
            elseif std == "2006" then v = pad(y, 4)
            elseif std == "06" then v = pad((y < 0 and -y or y) % 100, 2)
            elseif std == "January" then v = longMonths[mo]
            elseif std == "Jan" then v = ssub(longMonths[mo], 1, 3)
            elseif std == "1" then v = pad(mo, 0)
            elseif std == "01" then v = pad(mo, 2)
            elseif std == "Monday" then v = longDays[wd + 1]
            elseif std == "Mon" then v = ssub(longDays[wd + 1], 1, 3)
            elseif std == "2" then v = pad(d, 0)
            elseif std == "_2" then v = (d < 10 and " " or "") .. pad(d, 0)
            elseif std == "02" then v = pad(d, 2)
            elseif std == "__2" then v = (yd < 100 and (yd < 10 and "  " or " ") or "") .. pad(yd, 0)
            elseif std == "002" then v = pad(yd, 3)
            elseif std == "15" then v = pad(h, 2)
            elseif std == "3" or std == "03" then
                local hr = h % 12
                if hr == 0 then hr = 12 end
                v = pad(hr, std == "03" and 2 or 0)
            elseif std == "4" then v = pad(mi, 0)
            elseif std == "04" then v = pad(mi, 2)
            elseif std == "5" then v = pad(s, 0)
            elseif std == "05" then v = pad(s, 2)
            elseif std == "PM" then v = h >= 12 and "PM" or "AM"
            elseif std == "pm" then v = h >= 12 and "pm" or "am"
            elseif std == "MST" then
                if zone ~= "" then v = zone else v = zoneDigits(offset, "-0700") end
            else
                v = zoneDigits(offset, std)
            end
            if v then out[#out + 1] = v end
            i = i + len
            lit = i
        elseif sbyte(layout, i) == 95 and ssub(layout, i + 1, i + 4) == "2006" then
            i = i + 1
        else
            i = i + 1
        end
    end
    if lit <= n then out[#out + 1] = ssub(layout, lit) end
    return concat(out)
end

local function cutspace(s)
    local i = 1
    while sbyte(s, i) == 32 do i = i + 1 end
    return ssub(s, i)
end

local function skip(value, prefix)
    while #prefix > 0 do
        if sbyte(prefix, 1) == 32 then
            if #value > 0 and sbyte(value, 1) ~= 32 then return value, false end
            prefix = cutspace(prefix)
            value = cutspace(value)
        else
            if #value == 0 or sbyte(value, 1) ~= sbyte(prefix, 1) then return value, false end
            prefix = ssub(prefix, 2)
            value = ssub(value, 2)
        end
    end
    return value, true
end

local function getnum(s, fixed)
    local c0, c1 = sbyte(s, 1), sbyte(s, 2)
    if not isDigit(c0) then return nil, s end
    if not isDigit(c1) then
        if fixed then return nil, s end
        return c0 - 48, ssub(s, 2)
    end
    return (c0 - 48) * 10 + (c1 - 48), ssub(s, 3)
end

local function getnum3(s, fixed)
    local v, i = 0, 1
    while i <= 3 and isDigit(sbyte(s, i)) do
        v = v * 10 + sbyte(s, i) - 48
        i = i + 1
    end
    if i == 1 or (fixed and i ~= 4) then return nil, s end
    return v, ssub(s, i)
end

local function lookup(names, value, width)
    for i, name in ipairs(names) do
        if width then name = ssub(name, 1, width) end
        if #value >= #name and ssub(value, 1, #name):lower() == name:lower() then return i, ssub(value, #name + 1) end
    end
    return nil, value
end

local function nanos(value, nbytes)
    local c = sbyte(value, 1)
    if c ~= 46 and c ~= 44 then return nil end
    if nbytes > 10 then nbytes = 10 end
    local digits = ssub(value, 2, nbytes)
    if not digits:find("^%d+$") then return nil end
    return tonumber(digits) * 10 ^ (10 - nbytes)
end

local function isLeap(y) return y % 4 == 0 and (y % 100 ~= 0 or y % 400 == 0) end
local monthDays = { 31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31 }
local daysBefore = { 0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334, 365 }

local function daysIn(m, y)
    if m == 2 and isLeap(y) then return 29 end
    return monthDays[m]
end

local function nextElem(layout, i)
    local n = #layout
    while i <= n do
        local std, len = nextChunk(layout, i)
        if std then return i, std, len end
        i = i + 1
    end
    return nil
end

local function isFrac(std) return type(std) == "table" end

function M.parse(layout, value)
    local year, month, day, yday = 0, -1, -1, -1
    local hour, min, sec, nsec = 0, 0, 0, 0
    local pmSet, amSet = false, false
    local isUTC, hasOffset, offset, zname = false, false, 0, ""
    local li = 1
    local function fail(lelem, velem) return 0, 0, 0, 0, 0, 0, 0, 0, 0, "", 1, lelem, velem, "" end
    local function failMsg(msg) return 0, 0, 0, 0, 0, 0, 0, 0, 0, "", 2, "", "", msg end
    while true do
        local at, std, len = nextElem(layout, li)
        local prefix = ssub(layout, li, (at or #layout + 1) - 1)
        local ok
        value, ok = skip(value, prefix)
        if not ok then return fail(prefix, value) end
        if not at then
            if #value ~= 0 then return failMsg(": extra text: " .. M.quote(value)) end
            break
        end
        local stdstr = ssub(layout, at, at + len - 1)
        li = at + len
        local hold = value
        local bad, rangeErr = false, nil
        local v
        if isFrac(std) then
            if std.trim then
                local c0 = sbyte(value, 1)
                if #value >= 2 and (c0 == 46 or c0 == 44) and isDigit(sbyte(value, 2)) then
                    local i = 0
                    while i + 1 < #value and isDigit(sbyte(value, i + 2)) do i = i + 1 end
                    v = nanos(value, 1 + i)
                    if v then nsec, value = v, ssub(value, 2 + i) else bad = true end
                end
            else
                local ndigit = 1 + std.digits
                if #value < ndigit then
                    bad = true
                else
                    v = nanos(value, ndigit)
                    if v then nsec, value = v, ssub(value, ndigit + 1) else bad = true end
                end
            end
        elseif std == "2006" then
            local p = ssub(value, 1, 4)
            if #value < 4 or not p:find("^%d%d%d%d$") then bad = true else year, value = tonumber(p), ssub(value, 5) end
        elseif std == "06" then
            local p = ssub(value, 1, 2)
            if not p:find("^%d%d$") then
                bad = true
            else
                year, value = tonumber(p), ssub(value, 3)
                year = year + (year >= 69 and 1900 or 2000)
            end
        elseif std == "January" or std == "Jan" then
            v, value = lookup(longMonths, value, std == "Jan" and 3 or nil)
            if v then month = v else bad = true end
        elseif std == "1" or std == "01" then
            v, value = getnum(value, std == "01")
            if not v then bad = true else
                month = v
                if v <= 0 or v > 12 then rangeErr = "month" end
            end
        elseif std == "Monday" or std == "Mon" then
            v, value = lookup(longDays, value, std == "Mon" and 3 or nil)
            if not v then bad = true end
        elseif std == "2" or std == "_2" or std == "02" then
            if std == "_2" and sbyte(value, 1) == 32 then value = ssub(value, 2) end
            v, value = getnum(value, std == "02")
            if v then day = v else bad = true end
        elseif std == "__2" or std == "002" then
            for _ = 1, 2 do
                if std == "__2" and sbyte(value, 1) == 32 then value = ssub(value, 2) end
            end
            v, value = getnum3(value, std == "002")
            if v then yday = v else bad = true end
        elseif std == "15" then
            v, value = getnum(value, false)
            if not v then bad = true else
                hour = v
                if v >= 24 then rangeErr = "hour" end
            end
        elseif std == "3" or std == "03" then
            v, value = getnum(value, std == "03")
            if not v then bad = true else
                hour = v
                if v > 12 then rangeErr = "hour" end
            end
        elseif std == "4" or std == "04" then
            v, value = getnum(value, std == "04")
            if not v then bad = true else
                min = v
                if v >= 60 then rangeErr = "minute" end
            end
        elseif std == "5" or std == "05" then
            v, value = getnum(value, std == "05")
            if not v then
                bad = true
            elseif v >= 60 then
                sec, rangeErr = v, "second"
            else
                sec = v
                local c0 = sbyte(value, 1)
                if #value >= 2 and (c0 == 46 or c0 == 44) and isDigit(sbyte(value, 2)) then
                    local _, nstd = nextElem(layout, li)
                    if not isFrac(nstd) then
                        local k = 2
                        while k < #value and isDigit(sbyte(value, k + 1)) do k = k + 1 end
                        v = nanos(value, k)
                        if v then nsec, value = v, ssub(value, k + 1) else bad = true end
                    end
                end
            end
        elseif std == "PM" or std == "pm" then
            local p = ssub(value, 1, 2)
            local am, pm = "AM", "PM"
            if std == "pm" then am, pm = "am", "pm" end
            if #value < 2 then bad = true
            elseif p == pm then pmSet, value = true, ssub(value, 3)
            elseif p == am then amSet, value = true, ssub(value, 3)
            else bad = true end
        elseif std == "MST" then
            if ssub(value, 1, 3) == "UTC" then
                isUTC, value = true, ssub(value, 4)
            else
                local zone = value:match("^%u%u%u%u?%u?")
                if zone then zname, value = zone, ssub(value, #zone + 1) else bad = true end
            end
        else
            if sbyte(std, 1) == 90 and sbyte(value, 1) == 90 then
                isUTC, value = true, ssub(value, 2)
            else
                local plain = ssub(std, 2)
                local sign, hh, mm, ss, rest
                if plain == "07:00" then
                    if #value >= 6 and sbyte(value, 4) == 58 then
                        sign, hh, mm, ss, rest = ssub(value, 1, 1), ssub(value, 2, 3), ssub(value, 5, 6), "00", ssub(value, 7)
                    end
                elseif plain == "07" then
                    if #value >= 3 then sign, hh, mm, ss, rest = ssub(value, 1, 1), ssub(value, 2, 3), "00", "00", ssub(value, 4) end
                elseif plain == "07:00:00" then
                    if #value >= 9 and sbyte(value, 4) == 58 and sbyte(value, 7) == 58 then
                        sign, hh, mm, ss, rest = ssub(value, 1, 1), ssub(value, 2, 3), ssub(value, 5, 6), ssub(value, 8, 9), ssub(value, 10)
                    end
                elseif plain == "070000" then
                    if #value >= 7 then
                        sign, hh, mm, ss, rest = ssub(value, 1, 1), ssub(value, 2, 3), ssub(value, 4, 5), ssub(value, 6, 7), ssub(value, 8)
                    end
                else
                    if #value >= 5 then sign, hh, mm, ss, rest = ssub(value, 1, 1), ssub(value, 2, 3), ssub(value, 4, 5), "00", ssub(value, 6) end
                end
                local h2, m2, s2 = hh and getnum(hh, true), mm and getnum(mm, true), ss and getnum(ss, true)
                if not (h2 and m2 and s2) or (sign ~= "+" and sign ~= "-") then
                    bad = true
                else
                    offset = (h2 * 60 + m2) * 60 + s2
                    if sign == "-" then offset = -offset end
                    hasOffset, value = true, rest
                end
            end
        end
        if rangeErr then return failMsg(": " .. rangeErr .. " out of range") end
        if bad then return fail(stdstr, hold) end
    end
    if pmSet and hour < 12 then
        hour = hour + 12
    elseif amSet and hour == 12 then
        hour = 0
    end
    if yday >= 0 then
        local m, d = 0, nil
        if isLeap(year) then
            if yday == 31 + 29 then
                m, d = 2, 29
            elseif yday > 31 + 29 then
                yday = yday - 1
            end
        end
        if yday < 1 or yday > 365 then return failMsg(": day-of-year out of range") end
        if m == 0 then
            m = floor((yday - 1) / 31) + 1
            if daysBefore[m + 1] < yday then m = m + 1 end
            d = yday - daysBefore[m]
        end
        if month >= 0 and month ~= m then return failMsg(": day-of-year does not match month") end
        month = m
        if day >= 0 and day ~= d then return failMsg(": day-of-year does not match day") end
        day = d
    else
        if month < 0 then month = 1 end
        if day < 0 then day = 1 end
    end
    if day < 1 or day > daysIn(month, year) then return failMsg(": day out of range") end
    local kind = isUTC and 1 or hasOffset and 2 or zname ~= "" and 3 or 0
    return year, month, day, hour, min, sec, nsec, kind, offset, zname, 0, "", "", ""
end

return M
