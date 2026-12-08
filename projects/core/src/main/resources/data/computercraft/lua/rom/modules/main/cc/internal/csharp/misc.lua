-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The rest of the C# runtime's library: DateTime and TimeSpan, Stopwatch,
Environment, threads and tasks (which run to completion when started), files
and paths on the computer, text writers and readers, and the console's colours
and cursor.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local CS = require "cc.internal.csharp.rt"
local int64 = require "cc.internal.managed.int64"

local type, setmetatable, getmetatable, tostring, tonumber = type, setmetatable, getmetatable, tostring, tonumber
local floor, abs = math.floor, math.abs
local sub, format, rep, find = string.sub, string.format, string.rep, string.find
local concat = table.concat

local fail = CS.fail

local fake_ms = 0
local function epoch_ms()
    if os.epoch then
        local ok, v = pcall(os.epoch, "utc")
        if ok and type(v) == "number" then return v end
    end
    if os.clock then
        local ok, v = pcall(os.clock)
        if ok and type(v) == "number" then return floor(v * 1000) end
    end
    fake_ms = fake_ms + 1
    return fake_ms
end
CS.epochMs = epoch_ms

local TICKS_PER_MS = 10000
local MS_PER_DAY = 86400000
local TimeSpan = CS.class("System.TimeSpan")
CS.TimeSpan = TimeSpan

local function span(ticks) return setmetatable({ ticks = ticks }, TimeSpan) end
TimeSpan.span = span
function TimeSpan.init3(self, h, m, s)
    self.ticks = ((h * 60 + m) * 60 + s) * 10000000
    return self
end
function TimeSpan.init4(self, d, h, m, s)
    self.ticks = (((d * 24 + h) * 60 + m) * 60 + s) * 10000000
    return self
end
function TimeSpan.initTicks(self, t)
    self.ticks = int64.todouble(t)
    return self
end
local function from_ms(ms)
    local t = ms * TICKS_PER_MS
    t = t >= 0 and floor(t + 0.5) or -floor(-t + 0.5)
    return span(t)
end
TimeSpan.Zero = span(0)
function TimeSpan.FromDays(d) return from_ms(d * MS_PER_DAY) end
function TimeSpan.FromHours(h) return from_ms(h * 3600000) end
function TimeSpan.FromMinutes(m) return from_ms(m * 60000) end
function TimeSpan.FromSeconds(s) return from_ms(s * 1000) end
function TimeSpan.FromMilliseconds(ms) return from_ms(ms) end
function TimeSpan.FromTicks(t) return span(int64.todouble(t)) end
local function trunc(x) return x >= 0 and floor(x) or -floor(-x) end
function TimeSpan.get_Days(t) return trunc(t.ticks / 864000000000) end
function TimeSpan.get_Hours(t) return trunc(t.ticks / 36000000000) % 24 * (t.ticks < 0 and -1 or 1) end
function TimeSpan.get_Minutes(t) return trunc(abs(t.ticks) / 600000000) % 60 * (t.ticks < 0 and -1 or 1) end
function TimeSpan.get_Seconds(t) return trunc(abs(t.ticks) / 10000000) % 60 * (t.ticks < 0 and -1 or 1) end
function TimeSpan.get_Milliseconds(t) return trunc(abs(t.ticks) / 10000) % 1000 * (t.ticks < 0 and -1 or 1) end
function TimeSpan.get_Ticks(t) return t.ticks end
function TimeSpan.get_TotalDays(t) return t.ticks / 864000000000 end
function TimeSpan.get_TotalHours(t) return t.ticks / 36000000000 end
function TimeSpan.get_TotalMinutes(t) return t.ticks / 600000000 end
function TimeSpan.get_TotalSeconds(t) return t.ticks / 10000000 end
function TimeSpan.get_TotalMilliseconds(t) return t.ticks / 10000 end
function TimeSpan.Add(a, b) return span(a.ticks + b.ticks) end
function TimeSpan.Subtract(a, b) return span(a.ticks - b.ticks) end
function TimeSpan.Negate(a) return span(-a.ticks) end
function TimeSpan.Duration(a) return span(abs(a.ticks)) end
function TimeSpan.ToString(t)
    local ticks = t.ticks
    local neg = ticks < 0
    if neg then ticks = -ticks end
    local days = floor(ticks / 864000000000)
    local rest = ticks - days * 864000000000
    local h = floor(rest / 36000000000)
    rest = rest - h * 36000000000
    local m = floor(rest / 600000000)
    rest = rest - m * 600000000
    local s = floor(rest / 10000000)
    local frac = rest - s * 10000000
    local out = (neg and "-" or "") .. (days > 0 and (days .. ".") or "") .. format("%02d:%02d:%02d", h, m, s)
    if frac > 0 then out = out .. "." .. format("%07d", frac) end
    return out
end
function TimeSpan.ToStringFormat(t, f)
    if f == nil or f == "" or f == "c" or f == "t" or f == "T" then return TimeSpan.ToString(t) end
    local ticks = abs(t.ticks)
    local d = floor(ticks / 864000000000)
    local h = floor(ticks / 36000000000) % 24
    local m = floor(ticks / 600000000) % 60
    local s = floor(ticks / 10000000) % 60
    if f == "g" then
        local out = (t.ticks < 0 and "-" or "") .. (d > 0 and (d .. ":") or "") .. format("%d:%02d:%02d", h, m, s)
        local frac = ticks % 10000000
        if frac > 0 then out = out .. format(".%07d", frac):gsub("0+$", "") end
        return out
    end
    local out, i = {}, 1
    while i <= #f do
        local c = sub(f, i, i)
        if c == "\\" then
            out[#out + 1] = sub(f, i + 1, i + 1)
            i = i + 2
        elseif c == "'" or c == "\"" then
            local close = find(f, c, i + 1, true) or #f + 1
            out[#out + 1] = sub(f, i + 1, close - 1)
            i = close + 1
        else
            local j = i
            while sub(f, j + 1, j + 1) == c do j = j + 1 end
            local n = j - i + 1
            if c == "d" then out[#out + 1] = format("%0" .. n .. "d", d)
            elseif c == "h" then out[#out + 1] = format("%0" .. n .. "d", h)
            elseif c == "m" then out[#out + 1] = format("%0" .. n .. "d", m)
            elseif c == "s" then out[#out + 1] = format("%0" .. n .. "d", s)
            elseif c == "f" or c == "F" then out[#out + 1] = sub(format("%07d", ticks % 10000000), 1, n)
            else fail(CS.FormatException, "Input string was not in a correct format.") end
            i = j + 1
        end
    end
    return concat(out)
end
function TimeSpan.CompareTo(a, b)
    if a.ticks < b.ticks then return -1 elseif a.ticks > b.ticks then return 1 end
    return 0
end
function TimeSpan.Equals(a, b) return type(b) == "table" and getmetatable(b) == TimeSpan and a.ticks == b.ticks end
function TimeSpan.GetHashCode(t) return CS.signed(t.ticks % 4294967296) end
function TimeSpan.op_Addition(a, b) return span(a.ticks + b.ticks) end
function TimeSpan.op_Subtraction(a, b) return span(a.ticks - b.ticks) end
function TimeSpan.op_LessThan(a, b) return a.ticks < b.ticks end
function TimeSpan.op_GreaterThan(a, b) return a.ticks > b.ticks end
function TimeSpan.op_LessThanOrEqual(a, b) return a.ticks <= b.ticks end
function TimeSpan.op_GreaterThanOrEqual(a, b) return a.ticks >= b.ticks end
function TimeSpan.op_Equality(a, b) return a.ticks == b.ticks end
function TimeSpan.op_Inequality(a, b) return a.ticks ~= b.ticks end
CS.setup(TimeSpan, CS.ValueType, { CS.IComparable }, { kind = "struct", full = "System.TimeSpan" })
TimeSpan.__byvalue = nil
TimeSpan.__eqcustom = true
TimeSpan.__default = function() return TimeSpan.Zero end

local DateTime = CS.class("System.DateTime")
CS.DateTime = DateTime

local function days_from_civil(y, m, d)
    local yy = m <= 2 and y - 1 or y
    local era = floor(yy / 400)
    local yoe = yy - era * 400
    local mp = (m + 9) % 12
    local doy = floor((153 * mp + 2) / 5) + d - 1
    local doe = yoe * 365 + floor(yoe / 4) - floor(yoe / 100) + doy
    return era * 146097 + doe - 306
end
local function civil_from_days(z)
    z = z + 306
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
local function is_leap(y) return y % 4 == 0 and (y % 100 ~= 0 or y % 400 == 0) end
local month_days = { 31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31 }
local function days_in_month(y, m)
    if m == 2 and is_leap(y) then return 29 end
    return month_days[m]
end

local function dt(ms) return setmetatable({ ms = ms }, DateTime) end
local function check_date(y, m, d)
    if y < 1 or y > 9999 or m < 1 or m > 12 or d < 1 or d > days_in_month(y, m) then
        fail(CS.ArgumentOutOfRangeException, "Year, Month, and Day parameters describe an un-representable DateTime.")
    end
end
function DateTime.init3(self, y, m, d)
    check_date(y, m, d)
    self.ms = days_from_civil(y, m, d) * MS_PER_DAY
    return self
end
function DateTime.init6(self, y, m, d, h, mi, s)
    check_date(y, m, d)
    if h < 0 or h > 23 or mi < 0 or mi > 59 or s < 0 or s > 59 then
        fail(CS.ArgumentOutOfRangeException, "Hour, Minute, and Second parameters describe an un-representable DateTime.")
    end
    self.ms = days_from_civil(y, m, d) * MS_PER_DAY + ((h * 60 + mi) * 60 + s) * 1000
    return self
end
local UNIX_DAYS = 719162
function DateTime.now()
    local ms = epoch_ms()
    return dt(UNIX_DAYS * MS_PER_DAY + ms)
end
function DateTime.today()
    local n = DateTime.now()
    return dt(floor(n.ms / MS_PER_DAY) * MS_PER_DAY)
end
DateTime.MinValue = dt(0)
DateTime.MaxValue = dt(days_from_civil(9999, 12, 31) * MS_PER_DAY + MS_PER_DAY - 1)
DateTime.__default = function() return DateTime.MinValue end
local function parts(t)
    local days = floor(t.ms / MS_PER_DAY)
    local rest = t.ms - days * MS_PER_DAY
    local y, m, d = civil_from_days(days)
    local h = floor(rest / 3600000)
    local mi = floor(rest / 60000) % 60
    local s = floor(rest / 1000) % 60
    local ms = rest % 1000
    return y, m, d, h, mi, s, ms, days
end
function DateTime.get_Year(t) return (parts(t)) end
function DateTime.get_Month(t) return select(2, parts(t)) end
function DateTime.get_Day(t) return select(3, parts(t)) end
function DateTime.get_Hour(t) return select(4, parts(t)) end
function DateTime.get_Minute(t) return select(5, parts(t)) end
function DateTime.get_Second(t) return select(6, parts(t)) end
function DateTime.get_Millisecond(t) return select(7, parts(t)) end
function DateTime.get_DayOfWeek(t) return (floor(t.ms / MS_PER_DAY) + 1) % 7 end
function DateTime.get_DayOfYear(t)
    local y, _, _, _, _, _, _, days = parts(t)
    return days - days_from_civil(y, 1, 1) + 1
end
function DateTime.get_Ticks(t) return int64.mul(t.ms, TICKS_PER_MS) end
function DateTime.get_Date(t) return dt(floor(t.ms / MS_PER_DAY) * MS_PER_DAY) end
function DateTime.get_TimeOfDay(t) return span((t.ms % MS_PER_DAY) * TICKS_PER_MS) end
local function add_ms(t, ms)
    local r = t.ms + ms
    if r < 0 or r > DateTime.MaxValue.ms then
        fail(CS.ArgumentOutOfRangeException, "The added or subtracted value results in an un-representable DateTime.")
    end
    return dt(r)
end
local function round_ms(x) return x >= 0 and floor(x + 0.5) or -floor(-x + 0.5) end
function DateTime.AddDays(t, d) return add_ms(t, round_ms(d * MS_PER_DAY)) end
function DateTime.AddHours(t, h) return add_ms(t, round_ms(h * 3600000)) end
function DateTime.AddMinutes(t, m) return add_ms(t, round_ms(m * 60000)) end
function DateTime.AddSeconds(t, s) return add_ms(t, round_ms(s * 1000)) end
function DateTime.AddMilliseconds(t, ms) return add_ms(t, round_ms(ms)) end
function DateTime.AddMonths(t, n)
    local y, m, d = parts(t)
    local total = y * 12 + (m - 1) + n
    local ny, nm = floor(total / 12), total % 12 + 1
    local dim = days_in_month(ny, nm)
    if d > dim then d = dim end
    return dt(days_from_civil(ny, nm, d) * MS_PER_DAY + t.ms % MS_PER_DAY)
end
function DateTime.AddYears(t, n) return DateTime.AddMonths(t, n * 12) end
function DateTime.Add(t, s) return add_ms(t, s.ticks / TICKS_PER_MS) end
function DateTime.SubtractDate(a, b) return span((a.ms - b.ms) * TICKS_PER_MS) end
function DateTime.SubtractSpan(a, s) return add_ms(a, -s.ticks / TICKS_PER_MS) end
function DateTime.op_Subtraction(a, b) return span((a.ms - b.ms) * TICKS_PER_MS) end
function DateTime.op_Addition(a, s) return add_ms(a, s.ticks / TICKS_PER_MS) end
function DateTime.op_LessThan(a, b) return a.ms < b.ms end
function DateTime.op_GreaterThan(a, b) return a.ms > b.ms end
function DateTime.op_LessThanOrEqual(a, b) return a.ms <= b.ms end
function DateTime.op_GreaterThanOrEqual(a, b) return a.ms >= b.ms end
function DateTime.op_Equality(a, b) return a.ms == b.ms end
function DateTime.op_Inequality(a, b) return a.ms ~= b.ms end
function DateTime.CompareTo(a, b)
    if a.ms < b.ms then return -1 elseif a.ms > b.ms then return 1 end
    return 0
end
function DateTime.Equals(a, b) return type(b) == "table" and getmetatable(b) == DateTime and a.ms == b.ms end
function DateTime.GetHashCode(t) return CS.signed(t.ms % 4294967296) end
local month_names = { "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December" }
local day_names = { "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday" }
local function hour12(h)
    local x = h % 12
    if x == 0 then x = 12 end
    return x
end
function DateTime.ToStringFormat(t, f)
    if f == nil or f == "" or f == "G" then return DateTime.ToString(t) end
    local y, m, d, h, mi, s, ms = parts(t)
    local dow = DateTime.get_DayOfWeek(t)
    if f == "d" then return format("%d/%d/%d", m, d, y) end
    if f == "D" then return format("%s, %s %d, %d", day_names[dow + 1], month_names[m], d, y) end
    if f == "t" then return format("%d:%02d %s", hour12(h), mi, h < 12 and "AM" or "PM") end
    if f == "T" then return format("%d:%02d:%02d %s", hour12(h), mi, s, h < 12 and "AM" or "PM") end
    if f == "o" or f == "O" then return format("%04d-%02d-%02dT%02d:%02d:%02d.%03d0000", y, m, d, h, mi, s, ms) end
    if f == "s" then return format("%04d-%02d-%02dT%02d:%02d:%02d", y, m, d, h, mi, s) end
    if f == "f" then return DateTime.ToStringFormat(t, "D") .. " " .. DateTime.ToStringFormat(t, "t") end
    if f == "F" then return DateTime.ToStringFormat(t, "D") .. " " .. DateTime.ToStringFormat(t, "T") end
    if f == "g" then return DateTime.ToStringFormat(t, "d") .. " " .. DateTime.ToStringFormat(t, "t") end
    if f == "M" or f == "m" then return format("%s %d", month_names[m], d) end
    if f == "Y" or f == "y" then return format("%s %d", month_names[m], y) end
    local out, i = {}, 1
    while i <= #f do
        local c = sub(f, i, i)
        if c == "\\" then
            out[#out + 1] = sub(f, i + 1, i + 1)
            i = i + 2
        elseif c == "'" or c == "\"" then
            local close = find(f, c, i + 1, true) or #f + 1
            out[#out + 1] = sub(f, i + 1, close - 1)
            i = close + 1
        else
            local j = i
            while sub(f, j + 1, j + 1) == c do j = j + 1 end
            local n = j - i + 1
            if c == "y" then
                if n <= 2 then out[#out + 1] = format(n == 1 and "%d" or "%02d", y % 100) else out[#out + 1] = format("%0" .. n .. "d", y) end
            elseif c == "M" then
                if n == 1 then out[#out + 1] = tostring(m) elseif n == 2 then out[#out + 1] = format("%02d", m)
                elseif n == 3 then out[#out + 1] = sub(month_names[m], 1, 3) else out[#out + 1] = month_names[m] end
            elseif c == "d" then
                if n == 1 then out[#out + 1] = tostring(d) elseif n == 2 then out[#out + 1] = format("%02d", d)
                elseif n == 3 then out[#out + 1] = sub(day_names[dow + 1], 1, 3) else out[#out + 1] = day_names[dow + 1] end
            elseif c == "H" then out[#out + 1] = format(n == 1 and "%d" or "%02d", h)
            elseif c == "h" then out[#out + 1] = format(n == 1 and "%d" or "%02d", hour12(h))
            elseif c == "m" then out[#out + 1] = format(n == 1 and "%d" or "%02d", mi)
            elseif c == "s" then out[#out + 1] = format(n == 1 and "%d" or "%02d", s)
            elseif c == "f" or c == "F" then
                local digits = sub(format("%03d0000", ms), 1, n)
                if c == "F" then digits = digits:gsub("0+$", "") end
                out[#out + 1] = digits
            elseif c == "t" then
                local ampm = h < 12 and "AM" or "PM"
                out[#out + 1] = n == 1 and sub(ampm, 1, 1) or ampm
            elseif c == ":" or c == "/" or c == "-" or c == " " or c == "," or c == "." or c == "T" or c == "Z" then
                out[#out + 1] = rep(c, n)
            elseif c ~= "K" and c ~= "z" then
                out[#out + 1] = rep(c, n)
            end
            i = j + 1
        end
    end
    return concat(out)
end
function DateTime.ToString(t)
    local y, m, d, h, mi, s = parts(t)
    return format("%d/%d/%d %d:%02d:%02d %s", m, d, y, hour12(h), mi, s, h < 12 and "AM" or "PM")
end
function DateTime.ToShortDateString(t) return DateTime.ToStringFormat(t, "d") end
function DateTime.ToShortTimeString(t) return DateTime.ToStringFormat(t, "t") end
function DateTime.ToLongDateString(t) return DateTime.ToStringFormat(t, "D") end
function DateTime.IsLeapYear(y) return is_leap(y) end
function DateTime.DaysInMonth(y, m)
    if m < 1 or m > 12 then fail(CS.ArgumentOutOfRangeException, "Month must be between one and twelve.") end
    return days_in_month(y, m)
end
function DateTime.Parse(str)
    if str == nil then fail(CS.ArgumentNullException, nil) end
    local s = str:gsub("^%s+", ""):gsub("%s+$", "")
    local y, m, d, rest = s:match("^(%d%d%d%d)%-(%d%d?)%-(%d%d?)(.*)$")
    if not y then
        m, d, y, rest = s:match("^(%d%d?)/(%d%d?)/(%d%d%d%d)(.*)$")
    end
    if not y then fail(CS.FormatException, "String '" .. str .. "' was not recognized as a valid DateTime.") end
    y, m, d = tonumber(y), tonumber(m), tonumber(d)
    local h, mi, sec = 0, 0, 0
    if rest and rest ~= "" then
        local hh, mm, ss = rest:match("^[T ](%d%d?):(%d%d):?(%d*)")
        if not hh then fail(CS.FormatException, "String '" .. str .. "' was not recognized as a valid DateTime.") end
        h, mi, sec = tonumber(hh), tonumber(mm), tonumber(ss) or 0
        if rest:match("[Pp][Mm]%s*$") and h < 12 then h = h + 12 end
        if rest:match("[Aa][Mm]%s*$") and h == 12 then h = 0 end
    end
    return DateTime.init6(setmetatable({}, DateTime), y, m, d, h, mi, sec)
end
CS.setup(DateTime, CS.ValueType, { CS.IComparable, CS.IFormattable }, { kind = "struct", full = "System.DateTime" })
DateTime.__byvalue = nil
DateTime.__eqcustom = true
DateTime.__default = function() return DateTime.MinValue end

local Stopwatch = CS.class("System.Diagnostics.Stopwatch")
CS.Stopwatch = Stopwatch
local clock_ms = epoch_ms
function Stopwatch.init(self)
    self.elapsed = 0
    self.running = false
    return self
end
function Stopwatch.StartNew()
    local w = Stopwatch.init(setmetatable({}, Stopwatch))
    w:Start()
    return w
end
function Stopwatch.Start(w)
    if not w.running then
        w.started = clock_ms()
        w.running = true
    end
end
function Stopwatch.Stop(w)
    if w.running then
        w.elapsed = w.elapsed + (clock_ms() - w.started)
        w.running = false
    end
end
function Stopwatch.Reset(w)
    w.elapsed = 0
    w.running = false
end
function Stopwatch.Restart(w)
    w.elapsed = 0
    w.started = clock_ms()
    w.running = true
end
local function elapsed(w)
    if w.running then return w.elapsed + (clock_ms() - w.started) end
    return w.elapsed
end
function Stopwatch.get_ElapsedMilliseconds(w) return floor(elapsed(w)) end
function Stopwatch.get_ElapsedTicks(w) return floor(elapsed(w) * TICKS_PER_MS) end
function Stopwatch.get_Elapsed(w) return span(floor(elapsed(w) * TICKS_PER_MS)) end
function Stopwatch.GetTimestamp() return int64.mul(floor(clock_ms()), TICKS_PER_MS) end
CS.setup(Stopwatch, CS.Object, {}, { kind = "class", full = "System.Diagnostics.Stopwatch" })

local Environment = {}
CS.Environment = Environment
function Environment.Exit(code) CS.exit(code) end
function Environment.TickCount() return floor(clock_ms()) % 2147483648 end
function Environment.MachineName()
    local label = os.getComputerLabel and os.getComputerLabel()
    return label or "computer"
end
function Environment.getExitCode() return CS.exitCode end
function Environment.setExitCode(v) CS.exitCode = v end
function Environment.CurrentDirectory()
    if shell and shell.dir then return "/" .. shell.dir() end
    return "/"
end
function Environment.GetCommandLineArgs()
    return setmetatable({ n = 1, [0] = "program" }, CS.arrayMt("System.String[]"))
end

local Thread = CS.class("System.Threading.Thread")
CS.Thread = Thread
local next_id = 1
local main_thread
function Thread.init(self, action)
    next_id = next_id + 1
    self.id = next_id
    self.action = action
    return self
end
function Thread.Start(t)
    if t.started then fail(CS.InvalidOperationException, "Thread is running or terminated; it cannot restart.") end
    t.started = true
    t.alive = true
    t.action()
    t.alive = false
end
function Thread.Join() end
function Thread.get_IsAlive(t) return t.alive == true end
function Thread.Sleep(ms)
    if ms > 0 and sleep then sleep(ms / 1000) end
end
function Thread.SleepSpan(s) Thread.Sleep(s.ticks / TICKS_PER_MS) end
function Thread.current()
    if not main_thread then main_thread = setmetatable({ id = 1, name = nil }, Thread) end
    return main_thread
end
function Thread.setName(t, n) t.name = n end
function Thread.setBackground(t, b) t.background = b end
function Thread.Yield() return true end
function Thread.finish() end
CS.setup(Thread, CS.Object, {}, { kind = "class", full = "System.Threading.Thread" })

local Interlocked = {}
CS.Interlocked = Interlocked
function Interlocked.Increment(box)
    box.v = CS.w(box.v + 1)
    return box.v
end
function Interlocked.Decrement(box)
    box.v = CS.w(box.v - 1)
    return box.v
end
function Interlocked.Add(box, n)
    box.v = CS.w(box.v + n)
    return box.v
end
function Interlocked.Exchange(box, v)
    local old = box.v
    box.v = v
    return old
end

local Task = CS.class("System.Threading.Tasks.Task")
CS.Task = Task
Task.__task = true
local function done(v) return setmetatable({ result = v }, Task) end
function Task.FromResult(v) return done(v) end
function Task.fromException(e) return setmetatable({ ex = e }, Task) end
Task.Completed = done(nil)
function Task.awaitResult(t)
    if t.ex then CS.rethrow(t.ex) end
    return t.result
end
local function aggregate(t)
    local e = CS.newEx(CS.AggregateException, "One or more errors occurred. (" .. t.ex:get_Message() .. ")")
    e._inner = t.ex
    CS.throwAt(e, 4)
end
function Task.result(t)
    if t.ex then aggregate(t) end
    return t.result
end
function Task.Wait(t)
    if t.ex then aggregate(t) end
end
function Task.GetAwaiter(t) return t end
function Task.GetResult(t) return Task.awaitResult(t) end
function Task.get_IsCompleted() return true end
function Task.Delay(ms)
    if ms > 0 and sleep then sleep(ms / 1000) end
    return Task.Completed
end
function Task.DelaySpan(s) return Task.Delay(s.ticks / TICKS_PER_MS) end
function Task.Run(f)
    return CS.async(f)
end
function Task.RunAsync(f)
    local ok, t = pcall(f)
    if not ok then
        if CS.isException(t) then return Task.fromException(t) end
        error(t, 0)
    end
    return t
end
function Task.WhenAll(tasks)
    local results = { n = tasks.n }
    for i = 0, tasks.n - 1 do
        local t = tasks[i]
        if t.ex then return Task.fromException(t.ex) end
        results[i] = t.result
    end
    return done(setmetatable(results, CS.arrayMt("System.Object[]")))
end
function Task.WhenAllEnum(src)
    local items, n = CS.toSeq(src)
    local arr = { n = n }
    for i = 1, n do arr[i - 1] = items[i] end
    return Task.WhenAll(arr)
end
function Task.WhenAny(tasks) return done(tasks[0]) end
function Task.Yield() return Task.Completed end
function Task.ToString() return "System.Threading.Tasks.Task" end
CS.setup(Task, CS.Object, {}, { kind = "class", full = "System.Threading.Tasks.Task" })
Task.__task = true

function CS.ParallelFor(from, to, body)
    for i = from, to - 1 do body(i) end
end
function CS.ParallelForEach(src, body)
    for _, v in CS.iter(src) do body(v) end
end
CS.Parallel = {}

local CTS = CS.class("System.Threading.CancellationTokenSource")
CS.CancellationTokenSource = CTS
local CToken = CS.class("System.Threading.CancellationToken")
CS.CancellationToken = CToken
function CTS.init(self)
    self.token = setmetatable({ src = self }, CToken)
    return self
end
function CTS.get_Token(s) return s.token end
function CTS.Cancel(s) s.cancelled = true end
function CTS.get_IsCancellationRequested(s) return s.cancelled == true end
function CToken.get_IsCancellationRequested(t) return t.src ~= nil and t.src.cancelled == true end
function CToken.ThrowIfCancellationRequested(t)
    if CToken.get_IsCancellationRequested(t) then fail(CS.OperationCanceledException) end
end
CS.setup(CTS, CS.Object, { CS.IDisposable }, { kind = "class", full = "System.Threading.CancellationTokenSource" })
CS.setup(CToken, CS.ValueType, {}, { kind = "struct", full = "System.Threading.CancellationToken" })
CToken.__byvalue = nil
CToken.None = setmetatable({}, CToken)
CToken.__default = function() return CToken.None end

local Lock = CS.class("System.Threading.Lock")
CS.Lock = Lock
function Lock.init(self) return self end
CS.setup(Lock, CS.Object, {}, { kind = "class", full = "System.Threading.Lock" })

local Lazy = CS.class("System.Lazy`1")
CS.Lazy = Lazy
function Lazy.init(self, f)
    self.f = f
    return self
end
function Lazy.get_Value(l)
    if not l.created then
        l.value = l.f()
        l.created = true
    end
    return l.value
end
function Lazy.get_IsValueCreated(l) return l.created == true end
function Lazy.ToString(l)
    if not l.created then return "Value is not created." end
    return CS.str(l.value)
end
CS.setup(Lazy, CS.Object, {}, { kind = "class", full = "System.Lazy`1" })

local Index = CS.IndexMt
CS.Index = Index
function Index.init(self, v, from_end)
    self.v = v
    self.e = from_end
    return self
end
CS.Range = CS.RangeMt

local function io_fail(c, msg) fail(c, msg) end
local File = {}
CS.File = File
local function full(path)
    if sub(path, 1, 1) == "/" then return path end
    if shell and shell.resolve then return "/" .. shell.resolve(path) end
    return path
end
function File.Exists(path)
    if path == nil or not fs then return false end
    return fs.exists(full(path)) and not fs.isDir(full(path))
end
local function read_handle(path)
    if path == nil then fail(CS.ArgumentNullException, nil) end
    if not fs or not fs.exists(full(path)) then io_fail(CS.FileNotFoundException, "Could not find file '" .. full(path) .. "'.") end
    local h = fs.open(full(path), "r")
    if not h then io_fail(CS.IOException, "Could not open file '" .. full(path) .. "'.") end
    return h
end
function File.ReadAllText(path)
    local h = read_handle(path)
    local s = h.readAll() or ""
    h.close()
    return s
end
function File.ReadAllLines(path)
    local text = File.ReadAllText(path)
    local lines = {}
    for line in (text .. "\n"):gmatch("(.-)\r?\n") do lines[#lines + 1] = line end
    if text == "" or sub(text, -1) == "\n" then lines[#lines] = nil end
    return CS.String.toArray(lines)
end
local function write_file(path, text, mode)
    if path == nil then fail(CS.ArgumentNullException, nil) end
    if not fs then io_fail(CS.IOException, "No file system.") end
    local h = fs.open(full(path), mode)
    if not h then io_fail(CS.DirectoryNotFoundException, "Could not find a part of the path '" .. full(path) .. "'.") end
    h.write(text or "")
    h.close()
end
function File.WriteAllText(path, text) write_file(path, text, "w") end
function File.AppendAllText(path, text) write_file(path, text, "a") end
function File.WriteAllLines(path, lines)
    local parts = {}
    for _, l in CS.iter(lines) do parts[#parts + 1] = (l or "") .. "\n" end
    write_file(path, concat(parts), "w")
end
function File.Delete(path)
    if fs and fs.exists(full(path)) then fs.delete(full(path)) end
end
local Directory = {}
CS.Directory = Directory
function Directory.Exists(path) return fs ~= nil and fs.isDir(full(path)) end
function Directory.CreateDirectory(path) if fs then fs.makeDir(full(path)) end end
function Directory.GetFiles(path)
    local out = {}
    if fs and fs.isDir(full(path)) then
        for _, name in ipairs(fs.list(full(path))) do
            local p = fs.combine(full(path), name)
            if not fs.isDir(p) then out[#out + 1] = "/" .. p end
        end
    end
    return CS.String.toArray(out)
end
local Path = {}
CS.Path = Path
function Path.Combine(a, b)
    if a == nil or b == nil then fail(CS.ArgumentNullException, nil) end
    if b == "" then return a end
    if a == "" or sub(b, 1, 1) == "/" then return b end
    if sub(a, -1) == "/" then return a .. b end
    return a .. "/" .. b
end
function Path.GetFileName(p)
    if p == nil then return nil end
    return p:match("([^/\\]*)$")
end
function Path.GetExtension(p)
    if p == nil then return nil end
    local name = Path.GetFileName(p)
    local ext = name:match("(%.[^.]*)$")
    if ext == "." then return "" end
    return ext or ""
end
function Path.GetFileNameWithoutExtension(p)
    if p == nil then return nil end
    local name = Path.GetFileName(p)
    return (name:gsub("%.[^.]*$", ""))
end
function Path.GetDirectoryName(p)
    if p == nil then return nil end
    local dir = p:match("^(.*)[/\\][^/\\]*$")
    if dir == nil then return "" end
    if dir == "" then return nil end
    return dir
end

local TextWriter = CS.class("System.IO.TextWriter")
CS.TextWriter = TextWriter
function TextWriter.WriteS(w, s) w.out(s or "") end
function TextWriter.WriteLineS(w, s) w.out((s or "") .. "\n") end
CS.setup(TextWriter, CS.Object, { CS.IDisposable }, { kind = "class", full = "System.IO.TextWriter", abstract = true })

local StringWriter = CS.class("System.IO.StringWriter")
CS.StringWriter = StringWriter
function StringWriter.new()
    local w = setmetatable({ parts = {} }, StringWriter)
    w.out = function(s) w.parts[#w.parts + 1] = s end
    return w
end
function StringWriter.ToString(w) return concat(w.parts) end
CS.setup(StringWriter, TextWriter, {}, { kind = "class", full = "System.IO.StringWriter" })

local TextReader = CS.class("System.IO.TextReader")
CS.TextReader = TextReader
CS.setup(TextReader, CS.Object, { CS.IDisposable }, { kind = "class", full = "System.IO.TextReader", abstract = true })
local StringReader = CS.class("System.IO.StringReader")
CS.StringReader = StringReader
function StringReader.new(s) return setmetatable({ s = s or "", pos = 1 }, StringReader) end
function StringReader.ReadLine(r)
    if r.pos > #r.s then return nil end
    local nl = find(r.s, "\n", r.pos, true)
    local line
    if nl then
        line = sub(r.s, r.pos, nl - 1)
        r.pos = nl + 1
    else
        line = sub(r.s, r.pos)
        r.pos = #r.s + 1
    end
    return (line:gsub("\r$", ""))
end
function StringReader.ReadToEnd(r)
    local s = sub(r.s, r.pos)
    r.pos = #r.s + 1
    return s
end
CS.setup(StringReader, TextReader, {}, { kind = "class", full = "System.IO.StringReader" })

local Console = CS.Console
local out_writer = setmetatable({}, TextWriter)
out_writer.out = function(s) if s ~= "" then write(s) end end
function out_writer.WriteLineS(_, s) print(s or "") end
local err_writer = setmetatable({}, TextWriter)
err_writer.out = function(s) CS.errWrite(s) end
rawset(Console, "Out", out_writer)
rawset(Console, "Error", err_writer)
rawset(Console, "In", setmetatable({}, TextReader))

local term_colours = {
    [0] = 32768, [1] = 2048, [2] = 8192, [3] = 512, [4] = 16384, [5] = 1024, [6] = 2, [7] = 256, [8] = 128, [9] = 2048,
    [10] = 32, [11] = 512, [12] = 16384, [13] = 4, [14] = 16, [15] = 1,
}
local fg, bg = 7, 0
function Console.getFg() return fg end
function Console.getBg() return bg end
function Console.setFg(c)
    fg = c
    if term and term.setTextColour then term.setTextColour(term_colours[c] or 1) end
end
function Console.setBg(c)
    bg = c
    if term and term.setBackgroundColour then term.setBackgroundColour(term_colours[c] or 32768) end
end
function Console.ResetColor()
    Console.setFg(7)
    Console.setBg(0)
    if term and term.setTextColour then term.setTextColour(1) end
end
function Console.Clear()
    if term and term.clear then
        term.clear()
        term.setCursorPos(1, 1)
    end
end
function Console.SetCursorPosition(x, y)
    if term and term.setCursorPos then term.setCursorPos(x + 1, y + 1) end
end
function Console.getLeft()
    if term and term.getCursorPos then return term.getCursorPos() - 1 end
    return 0
end
function Console.getTop()
    if term and term.getCursorPos then return select(2, term.getCursorPos()) - 1 end
    return 0
end
function Console.setLeft(x) Console.SetCursorPosition(x, Console.getTop()) end
function Console.setTop(y) Console.SetCursorPosition(Console.getLeft(), y) end
local cursor_visible = true
function Console.getCursorVisible() return cursor_visible end
function Console.setCursorVisible(v)
    cursor_visible = v
    if term and term.setCursorBlink then term.setCursorBlink(v) end
end
function Console.width()
    if term and term.getSize then return (term.getSize()) end
    return 51
end
function Console.height()
    if term and term.getSize then return select(2, term.getSize()) end
    return 19
end
function Console.Beep() end
local ConsoleKeyInfo = { __name = "System.ConsoleKeyInfo" }
ConsoleKeyInfo.__index = ConsoleKeyInfo
function Console.ReadKey()
    local line = Console.ReadLine()
    local c = line and string.byte(line, 1) or 13
    local key = c
    if c >= 97 and c <= 122 then key = c - 32 end
    return setmetatable({ KeyChar = c, Key = key }, ConsoleKeyInfo)
end

local Debug = {}
CS.Debug = Debug
function Debug.Assert() end

local GC = {}
CS.GC = GC

local EventArgs = CS.class("System.EventArgs")
CS.EventArgs = EventArgs
function EventArgs.init(self) return self end
CS.setup(EventArgs, CS.Object, {}, { kind = "class", full = "System.EventArgs" })
EventArgs.Empty = setmetatable({}, EventArgs)

CS.Tuple = {}

return CS
