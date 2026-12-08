-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's time module, on the computer's clocks. sleep() uses os.sleep, so
the computer keeps running other programs.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local builtin = py.builtin
    local F, tonum, intval = py.F, py.tonum, py.intval
    local floor = math.floor
    local None = py.None
    local tuple_of = py.tuple_of

    local function epoch_ms()
        if os.epoch then
            local ok, v = pcall(os.epoch, "utc")
            if ok and type(v) == "number" then return v end
        end
        if os.clock then
            local ok, v = pcall(os.clock)
            if ok and type(v) == "number" then return floor(v * 1000) end
        end
        return 0
    end
    local function clock()
        if os.clock then
            local ok, v = pcall(os.clock)
            if ok and type(v) == "number" then return v end
        end
        return epoch_ms() / 1000
    end

    local M = {}
    M.time = builtin("time", function() return F(epoch_ms() / 1000) end)
    M.time_ns = builtin("time_ns", function() return py.mul(epoch_ms(), 1000000) end)
    M.monotonic = builtin("monotonic", function() return F(clock()) end)
    M.monotonic_ns = builtin("monotonic_ns", function() return py.float_to_int(clock() * 1e9) end)
    M.perf_counter = builtin("perf_counter", function() return F(clock()) end)
    M.perf_counter_ns = builtin("perf_counter_ns", function() return py.float_to_int(clock() * 1e9) end)
    M.process_time = builtin("process_time", function() return F(clock()) end)
    M.thread_time = M.process_time
    M.sleep = builtin("sleep", function(s)
        local v = tonum(s)
        if v == nil then throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", py.type_name(s)) end
        if v < 0 then throw(Exc.ValueError, "sleep length must be non-negative") end
        local saved = py.R[1]
        local sleep_fn = os.sleep or sleep
        if sleep_fn then sleep_fn(v) end
        py.R[1] = saved
        return None
    end)

    local fields = { "tm_year", "tm_mon", "tm_mday", "tm_hour", "tm_min", "tm_sec", "tm_wday", "tm_yday", "tm_isdst" }
    local StructTime = py.builtin_class("struct_time", { py.tuple }, "tuple")
    StructTime[py.K.MOD] = "time"
    for i, f in ipairs(fields) do
        py.def(StructTime, f, py.getset(f, function(t) return t[i] end))
    end
    py.def(StructTime, "__repr__", function(t)
        local parts = {}
        for i, f in ipairs(fields) do parts[i] = f .. "=" .. py.repr(t[i]) end
        return "time.struct_time(" .. table.concat(parts, ", ") .. ")"
    end)
    py.refresh(StructTime)

    local function days_from_civil(y, m, d)
        y = m <= 2 and y - 1 or y
        local era = floor(y / 400)
        local yoe = y - era * 400
        local doy = floor((153 * (m + (m > 2 and -3 or 9)) + 2) / 5) + d - 1
        local doe = yoe * 365 + floor(yoe / 4) - floor(yoe / 100) + doy
        return era * 146097 + doe - 719468
    end
    local function civil_from_days(z)
        z = z + 719468
        local era = floor(z / 146097)
        local doe = z - era * 146097
        local yoe = floor((doe - floor(doe / 1460) + floor(doe / 36524) - floor(doe / 146096)) / 365)
        local y = yoe + era * 400
        local doy = doe - (365 * yoe + floor(yoe / 4) - floor(yoe / 100))
        local mp = floor((5 * doy + 2) / 153)
        local d = doy - floor((153 * mp + 2) / 5) + 1
        local m = mp < 10 and mp + 3 or mp - 9
        if m <= 2 then y = y + 1 end
        return y, m, d
    end
    py.days_from_civil, py.civil_from_days = days_from_civil, civil_from_days

    local function struct_from_seconds(secs)
        local days = floor(secs / 86400)
        local rem = secs - days * 86400
        local y, m, d = civil_from_days(days)
        local wday = (days + 3) % 7
        local yday = days - days_from_civil(y, 1, 1) + 1
        return setmetatable({ y, m, d, floor(rem / 3600), floor(rem % 3600 / 60), floor(rem % 60), wday, yday, 0 }, StructTime)
    end
    py.struct_from_seconds = struct_from_seconds

    local function secs_arg(t)
        if t == nil or t == None then return floor(epoch_ms() / 1000) end
        return floor(tonum(t))
    end
    M.gmtime = builtin("gmtime", function(t) return struct_from_seconds(secs_arg(t)) end, { args = { "secs" }, ndefaults = 1 })
    M.localtime = builtin("localtime", function(t) return struct_from_seconds(secs_arg(t)) end, { args = { "secs" }, ndefaults = 1 })
    M.mktime = builtin("mktime", function(st)
        local y, m, d = intval(st[1]), intval(st[2]), intval(st[3])
        return F(days_from_civil(y, m, d) * 86400 + intval(st[4]) * 3600 + intval(st[5]) * 60 + intval(st[6]))
    end)
    M.struct_time = StructTime

    local DAYS = { "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday" }
    local MONTHS = { "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December" }
    py.DAY_NAMES, py.MONTH_NAMES = DAYS, MONTHS

    local function strftime(fmt, st)
        local y, mo, d, h, mi, s, wd, yd = intval(st[1]), intval(st[2]), intval(st[3]), intval(st[4]), intval(st[5]), intval(st[6]),
            intval(st[7]), intval(st[8])
        return (fmt:gsub("%%(.)", function(c)
            if c == "Y" then return string.format("%d", y) end
            if c == "y" then return string.format("%02d", y % 100) end
            if c == "m" then return string.format("%02d", mo) end
            if c == "d" then return string.format("%02d", d) end
            if c == "e" then return string.format("%2d", d) end
            if c == "H" then return string.format("%02d", h) end
            if c == "I" then return string.format("%02d", (h % 12 == 0) and 12 or h % 12) end
            if c == "M" then return string.format("%02d", mi) end
            if c == "S" then return string.format("%02d", s) end
            if c == "p" then return h < 12 and "AM" or "PM" end
            if c == "A" then return DAYS[wd + 1] end
            if c == "a" then return DAYS[wd + 1]:sub(1, 3) end
            if c == "B" then return MONTHS[mo] end
            if c == "b" or c == "h" then return MONTHS[mo]:sub(1, 3) end
            if c == "j" then return string.format("%03d", yd) end
            if c == "w" then return string.format("%d", (wd + 1) % 7) end
            if c == "u" then return string.format("%d", wd + 1) end
            if c == "c" then return string.format("%s %s %2d %02d:%02d:%02d %d", DAYS[wd + 1]:sub(1, 3), MONTHS[mo]:sub(1, 3), d, h, mi, s, y) end
            if c == "x" then return string.format("%02d/%02d/%02d", mo, d, y % 100) end
            if c == "X" then return string.format("%02d:%02d:%02d", h, mi, s) end
            if c == "D" then return string.format("%02d/%02d/%02d", mo, d, y % 100) end
            if c == "T" then return string.format("%02d:%02d:%02d", h, mi, s) end
            if c == "R" then return string.format("%02d:%02d", h, mi) end
            if c == "F" then return string.format("%d-%02d-%02d", y, mo, d) end
            if c == "Z" then return "UTC" end
            if c == "z" then return "+0000" end
            if c == "n" then return "\n" end
            if c == "t" then return "\t" end
            if c == "%" then return "%" end
            return "%" .. c
        end))
    end
    py.strftime = strftime
    M.strftime = builtin("strftime", function(fmt, t)
        local st = (t == nil or t == None) and struct_from_seconds(secs_arg(nil)) or t
        return strftime(py.strval(fmt), st)
    end, { args = { "format", "t" }, ndefaults = 1 })
    M.asctime = builtin("asctime", function(t)
        local st = (t == nil or t == None) and struct_from_seconds(secs_arg(nil)) or t
        return strftime("%a %b %e %H:%M:%S %Y", st)
    end, { args = { "t" }, ndefaults = 1 })
    M.ctime = builtin("ctime", function(t) return strftime("%a %b %e %H:%M:%S %Y", struct_from_seconds(secs_arg(t))) end,
        { args = { "secs" }, ndefaults = 1 })
    M.timezone = 0
    M.altzone = 0
    M.daylight = 0
    M.tzname = tuple_of({ "UTC", "UTC" })
    return py.lua_module("time", M)
end
