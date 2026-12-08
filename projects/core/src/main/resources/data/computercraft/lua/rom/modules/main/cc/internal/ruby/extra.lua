-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- More of the Ruby library: Struct, Time, Set, JSON, IO objects ($stdout and
friends), DATA, Process, Encoding, OpenStruct, Forwardable, Singleton,
SecureRandom and Benchmark.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, select, tostring, tonumber, next = type, getmetatable, setmetatable, select, tostring, tonumber, next
    local floor, huge = math.floor, math.huge
    local sfmt, ssub, sbyte, schar, sfind, srep, sgsub = string.format, string.sub, string.byte, string.char, string.find, string.rep, string.gsub
    local tconcat, tunpack = table.concat, table.unpack

    local defm, defs, argn, send, send1, truthy = R.defm, R.defsm, R.argn, R.send, R.send1, R.truthy
    local str, sv, s_of, inspect, tos, eq, to_int = R.str, R.sv, R.s_of, R.inspect, R.tos, R.eq, R.to_int
    local arr, is_array, is_hash = R.arr_of, R.is_array, R.is_hash
    local real_class, find, class_of = R.real_class, R.find, R.class_of
    local Object = R.Object

    local Struct = R.defclass("Struct", Object)
    Struct["#inc"][1] = R.Enumerable
    R.Struct = Struct

    local function struct_members(obj)
        local cls = real_class(obj)
        while cls and not cls["#members"] do cls = cls["#super"] end
        return cls and cls["#members"] or {}
    end

    local function struct_class(self)
        local cls = self
        while cls and not cls["#members"] do cls = cls["#super"] end
        return cls
    end

    local function struct_init(obj, cls, n, ...)
        local members = cls["#members"]
        local vals = {}
        local count, kw = R.kwsplit(n, ...)
        local mode = cls["#kwinit"]
        if mode == true or (mode == nil and kw ~= nil and count == 0) then
            if count > 0 then R.raise(R.ArgumentError, "wrong number of arguments (given " .. count .. ", expected 0)") end
            if kw ~= nil then
                local unknown = {}
                R.hash_each(kw, function(k, v)
                    local name = type(k) == "string" and k or tos(k)
                    local idx = nil
                    for i = 1, #members do if members[i] == name then idx = i end end
                    if idx then vals[idx] = v else unknown[#unknown + 1] = name end
                end)
                if #unknown > 0 then R.raise(R.ArgumentError, "unknown keywords: " .. tconcat(unknown, ", ")) end
            end
        else
            local args = { ... }
            if kw ~= nil then
                count = count + 1
                args[count] = kw
            end
            if count > #members then R.raise(R.ArgumentError, "struct size differs") end
            for i = 1, count do vals[i] = args[i] end
        end
        obj["#vals"] = vals
    end

    defs(Struct, "new", function(self, blk, n, ...)
        if self ~= Struct then
            local obj = setmetatable({}, R.instance_mt(self))
            local init = R.instance_mt(self).__index["#all"].initialize
            init(obj, blk, n, ...)
            return obj
        end
        local count, kw = R.kwsplit(n, ...)
        local args = { ... }
        local members = {}
        local name = nil
        local start = 1
        if count >= 1 and R.is_string(args[1]) then
            name = sv(args[1])
            start = 2
        end
        for i = start, count do members[#members + 1] = R.sym_name(args[i]) end
        local cls = R.new_class(Struct, nil)
        cls["#members"] = members
        if kw ~= nil then
            local k = R.hash_get_none(kw, "keyword_init")
            if k ~= R.NONE then cls["#kwinit"] = k == nil and nil or truthy(k) end
        end
        for i = 1, #members do
            local m = members[i]
            defm(cls, m, function(obj) return obj["#vals"][i] end)
            defm(cls, m .. "=", function(obj, _, _, v)
                obj["#vals"][i] = v
                return v
            end)
        end
        if name then R.set_const(Struct, name, cls) end
        if blk then R.with_class_definee(cls, function() return blk(cls, nil, 1, cls) end) end
        R.invalidate()
        return cls
    end)
    defm(Struct, "initialize", function(self, _, n, ...)
        struct_init(self, struct_class(R.real_class(self)), n, ...)
        return nil
    end, "private")
    defs(Struct, "[]", function(self, blk, n, ...) return send(self, "new", ...) end)
    defs(Struct, "members", function(self)
        local members = struct_class(self)["#members"]
        local out = {}
        for i = 1, #members do out[i] = members[i] end
        return arr(out, #members)
    end)
    defs(Struct, "keyword_init?", function(self) return struct_class(self)["#kwinit"] end)

    local function struct_vals(self) return self["#vals"] end

    defm(Struct, "initialize_copy", function(self, _, _, other)
        local copy = {}
        for k, v in next, struct_vals(other) do copy[k] = v end
        self["#vals"] = copy
        return self
    end, "private")
    defm(Struct, "members", function(self)
        local members = struct_members(self)
        local out = {}
        for i = 1, #members do out[i] = members[i] end
        return arr(out, #members)
    end)
    defm(Struct, "to_a", function(self)
        local members = struct_members(self)
        local vals = struct_vals(self)
        local out = {}
        for i = 1, #members do out[i] = vals[i] end
        return arr(out, #members)
    end)
    defm(Struct, "deconstruct", Struct["#m"].to_a)
    defm(Struct, "values", Struct["#m"].to_a)
    defm(Struct, "to_h", function(self, blk)
        local members = struct_members(self)
        local vals = struct_vals(self)
        local h = R.hash_new()
        for i = 1, #members do
            if blk then
                local p = blk(nil, nil, 2, members[i], vals[i])
                R.hash_set(h, p[1], p[2])
            else
                R.hash_set(h, members[i], vals[i])
            end
        end
        return h
    end)
    defm(Struct, "deconstruct_keys", function(self, _, _, keys)
        local members = struct_members(self)
        local vals = struct_vals(self)
        local h = R.hash_new()
        for i = 1, #members do
            local want = keys == nil
            if keys ~= nil then
                for j = 1, keys.n do if keys[j] == members[i] then want = true end end
            end
            if want then R.hash_set(h, members[i], vals[i]) end
        end
        return h
    end)
    local function member_index(self, key)
        local members = struct_members(self)
        if type(key) == "number" then
            local i = key < 0 and key + #members or key
            if i < 0 or i >= #members then
                R.raise(R.IndexError, "offset " .. key .. " too " .. (key < 0 and "small" or "large") .. " for struct(size:" .. #members .. ")")
            end
            return i + 1
        end
        local name = R.sym_name(key)
        for i = 1, #members do if members[i] == name then return i end end
        R.raise_name(R.NameError, "no member '" .. name .. "' in struct", self, name)
    end
    defm(Struct, "[]", function(self, _, n, key)
        if n ~= 1 then n = argn(n, 1, 1) end
        return struct_vals(self)[member_index(self, key)]
    end)
    defm(Struct, "[]=", function(self, _, n, key, v)
        if n ~= 2 then n = argn(n, 2, 2) end
        local vals = struct_vals(self)
        local i = member_index(self, key)
        if R.is_frozen(self) then R.frozen_error(self) end
        vals[i] = v
        return v
    end)
    defm(Struct, "each", function(self, blk)
        if blk == nil then return R.enum_for(self, "each", 0) end
        local vals = struct_vals(self)
        for i = 1, #struct_members(self) do blk(nil, nil, 1, vals[i]) end
        return self
    end)
    defm(Struct, "each_pair", function(self, blk)
        local members = struct_members(self)
        local vals = struct_vals(self)
        for i = 1, #members do blk(nil, nil, 2, members[i], vals[i]) end
        return self
    end)
    defm(Struct, "size", function(self) return #struct_members(self) end)
    defm(Struct, "length", function(self) return #struct_members(self) end)
    defm(Struct, "values_at", function(self, _, n, ...)
        local vals = struct_vals(self)
        local out = {}
        for i = 1, n < 0 and -n or n do out[i] = vals[member_index(self, (select(i, ...)))] end
        return arr(out, n < 0 and -n or n)
    end)
    defm(Struct, "dig", function(self, _, n, key, ...)
        local v = struct_vals(self)[member_index(self, key)]
        if n == 1 or v == nil then return v end
        return send(v, "dig", ...)
    end)
    defm(Struct, "==", function(self, _, _, other)
        if rawequal(self, other) then return true end
        if type(other) ~= "table" or real_class(other) ~= real_class(self) then return false end
        local a, b = struct_vals(self), struct_vals(other)
        for i = 1, #struct_members(self) do
            if not eq(a[i], b[i]) then return false end
        end
        return true
    end)
    defm(Struct, "eql?", function(self, _, _, other)
        if type(other) ~= "table" or real_class(other) ~= real_class(self) then return false end
        local a, b = struct_vals(self), struct_vals(other)
        for i = 1, #struct_members(self) do
            if not R.eql(a[i], b[i]) then return false end
        end
        return true
    end)
    defm(Struct, "hash", function(self)
        local h = R.object_id(real_class(self))
        local vals = struct_vals(self)
        for i = 1, #struct_members(self) do h = (h * 31 + R.hash_of(vals[i])) % 4294967296 end
        return h
    end)
    local function struct_inspect(self)
        local members = struct_members(self)
        local vals = struct_vals(self)
        local parts = {}
        for i = 1, #members do parts[i] = members[i] .. "=" .. inspect(vals[i]) end
        local cls = real_class(self)
        local name = rawget(cls, "#name")
        local head = "#<struct " .. (name and (name .. " ") or "")
        return str(head .. tconcat(parts, ", ") .. ">")
    end
    defm(Struct, "inspect", struct_inspect)
    defm(Struct, "to_s", struct_inspect)

    function R.copy_fields(copy, original)
        local vals = rawget(R.fields(original), "#vals")
        if vals then
            local c = {}
            for k, v in next, vals do c[k] = v end
            copy["#vals"] = c
        end
        local mt = getmetatable(original)
        if mt and mt.__index and rawget(R.fields(original), "hk") then
            copy.hk, copy.hv, copy.hi = {}, {}, {}
            copy.hn, copy.hs = 0, 0
            R.hash_each(original, function(k, v) R.hash_set(copy, k, v) end)
        end
    end

    local Data = R.defclass("Data", Object)
    R.Data = Data

    local function data_members(cls)
        while cls and not rawget(cls, "#dmembers") do cls = cls["#super"] end
        return cls and cls["#dmembers"] or {}
    end
    local function data_vals(obj) return obj["#vals"] or {} end

    local function list_names(names)
        return (#names > 1 and "s: " or ": ") .. tconcat(names, ", ")
    end

    defs(Data, "define", function(self, blk, n, ...)
        local count = n < 0 and -n or n
        local members = {}
        for i = 1, count do
            local name = R.sym_name((select(i, ...)))
            for j = 1, #members do
                if members[j] == name then R.raise(R.ArgumentError, "duplicate member: " .. name) end
            end
            members[i] = name
        end
        local cls = R.new_class(self, nil)
        cls["#dmembers"] = members
        for i = 1, #members do
            defm(cls, members[i], function(obj) return data_vals(obj)[i] end)
        end
        if blk then R.with_class_definee(cls, function() return blk(cls, nil, 1, cls) end) end
        R.invalidate()
        return cls
    end)
    defs(Data, "members", function(self)
        local members = data_members(self)
        local out = {}
        for i = 1, #members do out[i] = members[i] end
        return arr(out, #members)
    end)

    local function data_new(self, _, n, ...)
        if self == Data then R.raise_name(R.NoMethodError, "undefined method 'new' for class Data", self, "new") end
        local members = data_members(self)
        local count, kw = R.kwsplit(n, ...)
        if count > #members then
            R.raise(R.ArgumentError, "wrong number of arguments (given " .. count .. ", expected 0.." .. #members .. ")")
        end
        local h = R.hash_new()
        for i = 1, count do R.hash_set(h, members[i], (select(i, ...))) end
        if kw ~= nil then R.hash_each(kw, function(k, v) R.hash_set(h, k, v) end) end
        local obj = setmetatable({}, R.instance_mt(self))
        local init = R.instance_mt(self).__index["#all"].initialize
        init(obj, nil, -1, h)
        return R.freeze(obj)
    end
    defs(Data, "new", data_new)
    defs(Data, "[]", data_new)

    defm(Data, "initialize", function(self, _, n, ...)
        local count, kw = R.kwsplit(n, ...)
        if count > 0 then
            R.raise(R.ArgumentError, "wrong number of arguments (given " .. count .. ", expected 0)")
        end
        local members = data_members(real_class(self))
        local vals, set, unknown = {}, {}, {}
        if kw ~= nil then
            R.hash_each(kw, function(k, v)
                local name = type(k) == "string" and k or tos(k)
                local index = nil
                for i = 1, #members do if members[i] == name then index = i end end
                if index then
                    vals[index] = v
                    set[index] = true
                else
                    unknown[#unknown + 1] = inspect(k)
                end
            end)
        end
        if #unknown > 0 then R.raise(R.ArgumentError, "unknown keyword" .. list_names(unknown)) end
        local missing = {}
        for i = 1, #members do if not set[i] then missing[#missing + 1] = ":" .. members[i] end end
        if #missing > 0 then R.raise(R.ArgumentError, "missing keyword" .. list_names(missing)) end
        self["#vals"] = vals
        return nil
    end, "private")
    defm(Data, "members", function(self) return send(real_class(self), "members") end)
    defm(Data, "to_h", function(self, blk)
        local members = data_members(real_class(self))
        local vals = data_vals(self)
        local h = R.hash_new()
        for i = 1, #members do
            if blk then
                local p = blk(nil, nil, 2, members[i], vals[i])
                R.hash_set(h, p[1], p[2])
            else
                R.hash_set(h, members[i], vals[i])
            end
        end
        return h
    end)
    defm(Data, "deconstruct", function(self)
        local members = data_members(real_class(self))
        local vals = data_vals(self)
        local out = {}
        for i = 1, #members do out[i] = vals[i] end
        return arr(out, #members)
    end)
    defm(Data, "deconstruct_keys", function(self, _, _, keys)
        local members = data_members(real_class(self))
        local vals = data_vals(self)
        local h = R.hash_new()
        for i = 1, #members do
            local want = keys == nil
            if keys ~= nil then
                for j = 1, keys.n do if keys[j] == members[i] then want = true end end
            end
            if want then R.hash_set(h, members[i], vals[i]) end
        end
        return h
    end)
    defm(Data, "with", function(self, _, n, ...)
        local count, kw = R.kwsplit(n, ...)
        if count > 0 then
            R.raise(R.ArgumentError, "wrong number of arguments (given " .. count .. ", expected 0)")
        end
        if kw == nil then return self end
        local h = Data["#m"].to_h(self)
        R.hash_each(kw, function(k, v) R.hash_set(h, k, v) end)
        return data_new(real_class(self), nil, -1, h)
    end)
    defm(Data, "==", function(self, _, _, other)
        if rawequal(self, other) then return true end
        if type(other) ~= "table" or real_class(other) ~= real_class(self) then return false end
        local a, b = data_vals(self), data_vals(other)
        for i = 1, #data_members(real_class(self)) do
            if not eq(a[i], b[i]) then return false end
        end
        return true
    end)
    defm(Data, "eql?", function(self, _, _, other)
        if type(other) ~= "table" or real_class(other) ~= real_class(self) then return false end
        local a, b = data_vals(self), data_vals(other)
        for i = 1, #data_members(real_class(self)) do
            if not R.eql(a[i], b[i]) then return false end
        end
        return true
    end)
    defm(Data, "hash", function(self)
        local h = R.object_id(real_class(self))
        local vals = data_vals(self)
        for i = 1, #data_members(real_class(self)) do h = (h * 31 + R.hash_of(vals[i])) % 4294967296 end
        return h
    end)
    local function data_inspect(self)
        local members = data_members(real_class(self))
        local vals = data_vals(self)
        local parts = {}
        for i = 1, #members do parts[i] = members[i] .. "=" .. inspect(vals[i]) end
        local name = rawget(real_class(self), "#name")
        return str("#<data " .. (name and (name .. " ") or "") .. tconcat(parts, ", ") .. ">")
    end
    defm(Data, "inspect", data_inspect)
    defm(Data, "to_s", data_inspect)

    local Time = R.defclass("Time", Object)
    Time["#inc"][1] = R.Comparable
    R.Time = Time

    local function epoch_ms(kind)
        local os = R.env_global("os")
        if os and os.epoch then
            local ok, v = pcall(os.epoch, kind)
            if ok and type(v) == "number" then return v end
        end
        if os and os.clock then return os.clock() * 1000 end
        return 0
    end

    local function zone_offset()
        local utc = epoch_ms("utc")
        local local_ms = epoch_ms("local")
        local minutes = floor((local_ms - utc) / 60000 + 0.5)
        if math.abs(minutes) > 24 * 60 then minutes = 0 end
        return minutes * 60
    end

    local function make_time(seconds, offset)
        return setmetatable({ ["#t"] = seconds, ["#off"] = offset or 0 }, R.instance_mt(Time))
    end

    local function civil(days)
        days = days + 719468
        local era = floor(days / 146097)
        local doe = days - era * 146097
        local yoe = floor((doe - floor(doe / 1460) + floor(doe / 36524) - floor(doe / 146096)) / 365)
        local y = yoe + era * 400
        local doy = doe - (365 * yoe + floor(yoe / 4) - floor(yoe / 100))
        local mp = floor((5 * doy + 2) / 153)
        local d = doy - floor((153 * mp + 2) / 5) + 1
        local m = mp < 10 and mp + 3 or mp - 9
        if m <= 2 then y = y + 1 end
        return y, m, d
    end

    local function days_from_civil(y, m, d)
        if m <= 2 then y = y - 1 end
        local era = floor(y / 400)
        local yoe = y - era * 400
        local mp = m > 2 and m - 3 or m + 9
        local doy = floor((153 * mp + 2) / 5) + d - 1
        local doe = yoe * 365 + floor(yoe / 4) - floor(yoe / 100) + doy
        return era * 146097 + doe - 719468
    end

    local function fields_of(t)
        local secs = t["#t"] + t["#off"]
        local whole = floor(secs)
        local days = floor(whole / 86400)
        local rem = whole - days * 86400
        local y, m, d = civil(days)
        local wday = (days + 4) % 7
        local yday = days - days_from_civil(y, 1, 1) + 1
        return {
            year = y, month = m, day = d, hour = floor(rem / 3600), min = floor(rem % 3600 / 60), sec = rem % 60,
            wday = wday, yday = yday, frac = secs - whole,
        }
    end

    local function offset_text(off, colon)
        local sign = off < 0 and "-" or "+"
        local a = math.abs(off)
        return sign .. sfmt("%02d", floor(a / 3600)) .. (colon and ":" or "") .. sfmt("%02d", floor(a % 3600 / 60))
    end

    local DAYS = { "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday" }
    local MONTHS = { "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December" }

    local function strftime(t, fmt)
        local f = fields_of(t)
        return (sgsub(fmt, "%%([-0^#]?)(%d*)([a-zA-Z%%])", function(flag, width, c)
            local v
            if c == "Y" then
                v = tostring(f.year)
            elseif c == "C" then
                v = sfmt("%02d", floor(f.year / 100))
            elseif c == "y" then
                v = sfmt("%02d", f.year % 100)
            elseif c == "m" then
                v = sfmt("%02d", f.month)
            elseif c == "d" then
                v = sfmt("%02d", f.day)
            elseif c == "e" then
                v = sfmt("%2d", f.day)
            elseif c == "j" then
                v = sfmt("%03d", f.yday)
            elseif c == "H" then
                v = sfmt("%02d", f.hour)
            elseif c == "k" then
                v = sfmt("%2d", f.hour)
            elseif c == "I" then
                v = sfmt("%02d", (f.hour - 1) % 12 + 1)
            elseif c == "l" then
                v = sfmt("%2d", (f.hour - 1) % 12 + 1)
            elseif c == "M" then
                v = sfmt("%02d", f.min)
            elseif c == "S" then
                v = sfmt("%02d", f.sec)
            elseif c == "L" then
                v = sfmt("%03d", floor(f.frac * 1000))
            elseif c == "N" then
                v = sfmt("%09d", floor(f.frac * 1e9))
            elseif c == "p" then
                v = f.hour < 12 and "AM" or "PM"
            elseif c == "P" then
                v = f.hour < 12 and "am" or "pm"
            elseif c == "A" then
                v = DAYS[f.wday + 1]
            elseif c == "a" then
                v = ssub(DAYS[f.wday + 1], 1, 3)
            elseif c == "B" then
                v = MONTHS[f.month]
            elseif c == "b" or c == "h" then
                v = ssub(MONTHS[f.month], 1, 3)
            elseif c == "u" then
                v = tostring(f.wday == 0 and 7 or f.wday)
            elseif c == "w" then
                v = tostring(f.wday)
            elseif c == "z" then
                v = offset_text(t["#off"], false)
            elseif c == "Z" then
                v = t["#off"] == 0 and "UTC" or ""
            elseif c == "s" then
                v = sfmt("%d", floor(t["#t"]))
            elseif c == "F" then
                v = sfmt("%d-%02d-%02d", f.year, f.month, f.day)
            elseif c == "T" or c == "X" then
                v = sfmt("%02d:%02d:%02d", f.hour, f.min, f.sec)
            elseif c == "D" or c == "x" then
                v = sfmt("%02d/%02d/%02d", f.month, f.day, f.year % 100)
            elseif c == "R" then
                v = sfmt("%02d:%02d", f.hour, f.min)
            elseif c == "c" then
                v = sfmt("%s %s %2d %02d:%02d:%02d %d", ssub(DAYS[f.wday + 1], 1, 3), ssub(MONTHS[f.month], 1, 3), f.day, f.hour, f.min, f.sec, f.year)
            elseif c == "%" then
                v = "%"
            else
                return "%" .. flag .. width .. c
            end
            if flag == "-" then v = sgsub(v, "^[0 ]+(%d)", "%1") end
            if flag == "^" then v = string.upper(v) end
            if width ~= "" and #v < tonumber(width) then v = srep(flag == "0" and "0" or " ", tonumber(width) - #v) .. v end
            return v
        end))
    end

    local function time_s(t) return t["#t"] end

    defs(Time, "now", function() return make_time(epoch_ms("utc") / 1000, zone_offset()) end)
    defs(Time, "at", function(_, _, n, secs, sub)
        if n < 1 or n > 3 then n = argn(n, 1, 3) end
        local s = R.to_lua_number(secs)
        if n >= 2 and sub ~= nil then s = s + R.to_lua_number(sub) / 1e6 end
        return make_time(s, zone_offset())
    end)
    local function time_new(utc, n, ...)
        if n == 0 then return make_time(epoch_ms("utc") / 1000, utc and 0 or zone_offset()) end
        local a = { ... }
        local y = to_int(a[1])
        local mo = a[2] and to_int(a[2]) or 1
        local d = a[3] and to_int(a[3]) or 1
        local h = a[4] and to_int(a[4]) or 0
        local mi = a[5] and to_int(a[5]) or 0
        local s = a[6] and R.to_lua_number(a[6]) or 0
        local off = utc and 0 or zone_offset()
        local secs = days_from_civil(y, mo, d) * 86400 + h * 3600 + mi * 60 + s - off
        return make_time(secs, off)
    end
    defs(Time, "new", function(_, _, n, ...) return time_new(false, n < 0 and -n - 1 or n, ...) end)
    defs(Time, "local", function(_, _, n, ...) return time_new(false, n, ...) end)
    defs(Time, "mktime", function(_, _, n, ...) return time_new(false, n, ...) end)
    defs(Time, "utc", function(_, _, n, ...) return time_new(true, n, ...) end)
    defs(Time, "gm", function(_, _, n, ...) return time_new(true, n, ...) end)
    defm(Time, "to_f", function(self) return R.float(time_s(self)) end)
    defm(Time, "to_i", function(self) return floor(time_s(self)) end)
    defm(Time, "to_r", function(self) return R.float(time_s(self)) end)
    defm(Time, "usec", function(self) return floor((time_s(self) % 1) * 1e6 + 0.5) % 1000000 end)
    defm(Time, "nsec", function(self) return floor((time_s(self) % 1) * 1e9 + 0.5) % 1000000000 end)
    defm(Time, "-", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(other) == "table" and other["#t"] then return R.float(time_s(self) - time_s(other)) end
        return make_time(time_s(self) - R.to_lua_number(other), self["#off"])
    end)
    defm(Time, "+", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return make_time(time_s(self) + R.to_lua_number(other), self["#off"])
    end)
    defm(Time, "<=>", function(self, _, _, other)
        if type(other) ~= "table" or not other["#t"] then return nil end
        local a, b = time_s(self), time_s(other)
        if a < b then return -1 elseif a > b then return 1 end
        return 0
    end)
    defm(Time, "==", function(self, _, _, other) return type(other) == "table" and other["#t"] == self["#t"] end)
    for _, name in next, { "year", "month", "day", "hour", "min", "sec", "wday", "yday" } do
        defm(Time, name, function(self) return fields_of(self)[name] end)
    end
    defm(Time, "mon", Time["#m"].month)
    defm(Time, "mday", Time["#m"].day)
    defm(Time, "utc_offset", function(self) return self["#off"] end)
    defm(Time, "gmt_offset", Time["#m"].utc_offset)
    defm(Time, "utc?", function(self) return self["#off"] == 0 end)
    defm(Time, "utc", function(self) return make_time(time_s(self), 0) end)
    defm(Time, "getutc", Time["#m"].utc)
    defm(Time, "localtime", function(self) return make_time(time_s(self), zone_offset()) end)
    defm(Time, "zone", function(self) return self["#off"] == 0 and str("UTC") or nil end)
    defm(Time, "monday?", function(self) return fields_of(self).wday == 1 end)
    defm(Time, "sunday?", function(self) return fields_of(self).wday == 0 end)
    defm(Time, "saturday?", function(self) return fields_of(self).wday == 6 end)
    defm(Time, "strftime", function(self, _, n, fmt)
        if n ~= 1 then n = argn(n, 1, 1) end
        return str(strftime(self, s_of(fmt)))
    end)
    defm(Time, "to_s", function(self)
        if self["#off"] == 0 then return str(strftime(self, "%Y-%m-%d %H:%M:%S UTC")) end
        return str(strftime(self, "%Y-%m-%d %H:%M:%S %z"))
    end)
    defm(Time, "inspect", function(self)
        local frac = time_s(self) % 1
        local base = strftime(self, "%Y-%m-%d %H:%M:%S")
        if frac > 0 then
            local digits = sgsub(sfmt("%.9f", frac), "^0%.", "")
            digits = sgsub(digits, "0+$", "")
            base = base .. "." .. digits
        end
        if self["#off"] == 0 then return str(base .. " UTC") end
        return str(base .. " " .. offset_text(self["#off"], false))
    end)
    defm(Time, "hash", function(self) return floor(time_s(self) * 1000) end)

    local Process = R.defmodule("Process")
    R.set_const(Process, "CLOCK_MONOTONIC", 1)
    R.set_const(Process, "CLOCK_REALTIME", 0)
    R.set_const(Process, "CLOCK_PROCESS_CPUTIME_ID", 2)
    defs(Process, "clock_gettime", function(_, _, n, _, unit)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local ms = epoch_ms("utc")
        local os = R.env_global("os")
        if os and os.clock then ms = os.clock() * 1000 end
        if unit == "millisecond" then return floor(ms) end
        if unit == "microsecond" then return floor(ms * 1000) end
        if unit == "nanosecond" then return floor(ms * 1e6) end
        if unit == "float_millisecond" then return R.float(ms) end
        return R.float(ms / 1000)
    end)
    defs(Process, "pid", function()
        local os = R.env_global("os")
        return os and os.getComputerID and os.getComputerID() or 0
    end)
    local GC = R.defmodule("GC")
    defs(GC, "start", function() return nil end)
    defs(GC, "count", function() return 0 end)
    defs(GC, "disable", function() return false end)
    defs(GC, "enable", function() return false end)
    local ObjectSpace = R.defmodule("ObjectSpace")
    defs(ObjectSpace, "garbage_collect", function() return nil end)
    local Benchmark = R.defmodule("Benchmark")
    defs(Benchmark, "realtime", function(_, blk)
        local start = R.clock()
        blk(nil, nil, 0)
        return R.float(R.clock() - start)
    end)
    defs(Benchmark, "measure", function(_, blk)
        local start = R.clock()
        blk(nil, nil, 0)
        return R.float(R.clock() - start)
    end)

    local Encoding = R.defclass("Encoding", Object)
    local function encoding(name)
        local e = setmetatable({ ["#ename"] = name }, R.instance_mt(Encoding))
        return e
    end
    local utf8_enc = encoding("UTF-8")
    local binary_enc = encoding("ASCII-8BIT")
    local ascii_enc = encoding("US-ASCII")
    R.set_const(Encoding, "UTF_8", utf8_enc)
    R.set_const(Encoding, "ASCII_8BIT", binary_enc)
    R.set_const(Encoding, "BINARY", binary_enc)
    R.set_const(Encoding, "US_ASCII", ascii_enc)
    R.set_const(Encoding, "ASCII", ascii_enc)
    R.ENCODING = utf8_enc
    defm(Encoding, "to_s", function(self) return str(self["#ename"]) end)
    defm(Encoding, "name", function(self) return str(self["#ename"]) end)
    defm(Encoding, "inspect", function(self) return str("#<Encoding:" .. self["#ename"] .. ">") end)
    defs(Encoding, "default_external", function() return utf8_enc end)
    defs(Encoding, "default_internal", function() return nil end)
    R.set_const(Object, "RUBY_VERSION", R.fstr("3.4.0"))
    R.set_const(Object, "RUBY_PLATFORM", R.fstr("computercraft"))
    R.set_const(Object, "RUBY_ENGINE", R.fstr("ruby"))
    R.set_const(Object, "RUBY_PATCHLEVEL", 0)
    R.set_const(Object, "RUBY_RELEASE_DATE", R.fstr("2024-12-25"))
    R.set_const(Object, "RUBY_COPYRIGHT", R.fstr("ruby - Copyright (C) 1993-2024 Yukihiro Matsumoto"))
    R.set_const(Object, "ENV", R.hash_new())

    local IO = R.defclass("IO", Object)
    R.IO = IO
    local function make_io(kind)
        return setmetatable({ ["#io"] = kind }, R.instance_mt(IO))
    end
    local stdout, stderr, stdin = make_io("out"), make_io("err"), make_io("in")
    R.stdout_obj, R.stderr_obj = stdout, stderr
    local function io_write(self, text)
        if self["#io"] == "err" then
            R.err_write(text)
        elseif self["#io"] == "out" then
            local saved = R.G["$stdout"]
            if not rawequal(saved, stdout) then
                local w = R.env_global("write")
                w(text)
            else
                R.out_write(text)
            end
        else
            R.raise(R.IOError, "not opened for writing")
        end
    end
    defm(IO, "puts", function(self, _, n, ...)
        if n < 0 then n = -n end
        io_write(self, R.puts_text(n, ...))
        return nil
    end)
    defm(IO, "print", function(self, _, n, ...)
        local parts = {}
        for i = 1, n < 0 and -n or n do parts[i] = tos((select(i, ...))) end
        io_write(self, tconcat(parts))
        return nil
    end)
    defm(IO, "write", function(self, _, n, ...)
        local total = 0
        for i = 1, n < 0 and -n or n do
            local s = tos((select(i, ...)))
            io_write(self, s)
            total = total + #s
        end
        return total
    end)
    defm(IO, "<<", function(self, _, _, x)
        io_write(self, tos(x))
        return self
    end)
    defm(IO, "printf", function(self, b, n, ...)
        local s = R.K.format(self, b, n, ...)
        io_write(self, sv(s))
        return nil
    end)
    defm(IO, "p", function(self, b, n, ...) return R.K.p(self, b, n, ...) end)
    defm(IO, "flush", function(self) return self end)
    defm(IO, "sync", function() return true end)
    defm(IO, "sync=", function(_, _, _, v) return v end)
    defm(IO, "fsync", function() return 0 end)
    defm(IO, "fileno", function(self) return self["#io"] == "in" and 0 or self["#io"] == "out" and 1 or 2 end)
    defm(IO, "tty?", function() return true end)
    defm(IO, "isatty", function() return true end)
    defm(IO, "gets", function(self, b, n) return R.K.gets(self, b, n < 0 and 0 or 0) end)
    defm(IO, "readline", function(self, b) return R.K.readline(self, b, 0) end)
    defm(IO, "readlines", function(self, b) return R.K.readlines(self, b, 0) end)
    defm(IO, "read", function()
        local lines = {}
        local read = R.env_global("read")
        while read do
            local line = read()
            if line == nil then break end
            lines[#lines + 1] = line .. "\n"
        end
        return str(tconcat(lines))
    end)
    defm(IO, "each_line", function(self, blk)
        while true do
            local line = R.K.gets(self, nil, 0)
            if line == nil then break end
            blk(nil, nil, 1, line)
        end
        return self
    end)
    defm(IO, "inspect", function(self)
        return str("#<IO:<" .. (self["#io"] == "out" and "STDOUT" or self["#io"] == "err" and "STDERR" or "STDIN") .. ">>")
    end)
    R.set_const(Object, "STDOUT", stdout)
    R.set_const(Object, "STDERR", stderr)
    R.set_const(Object, "STDIN", stdin)
    local gvals = { ["$stdout"] = stdout, ["$stderr"] = stderr, ["$stdin"] = stdin }
    for name, default in next, gvals do
        R.gspecial[name] = {
            get = function() return gvals[name] end,
            set = function(v) gvals[name] = v == nil and default or v end,
        }
    end
    R.gspecial["$>"] = R.gspecial["$stdout"]
    R.gspecial["$PROGRAM_NAME"] = { get = function() return R.script_name end, set = function(v) R.script_name = v end }
    R.gspecial["$0"] = R.gspecial["$PROGRAM_NAME"]
    R.gspecial["$!"] = { get = function() return R.ei end }
    R.gspecial["$@"] = { get = function() return R.ei and send(R.ei, "backtrace") end }
    R.gspecial["$LOAD_PATH"] = { get = function()
        if not R.load_path then R.load_path = arr({}, 0) end
        return R.load_path
    end, }
    R.gspecial["$:"] = R.gspecial["$LOAD_PATH"]
    R.gspecial["$LOADED_FEATURES"] = { get = function()
        if not R.loaded_features then R.loaded_features = arr({}, 0) end
        return R.loaded_features
    end, }
    R.gspecial["$\""] = R.gspecial["$LOADED_FEATURES"]
    function R.load_path_list()
        local out = {}
        if R.load_path then
            for i = 1, R.load_path.n do out[i] = tos(R.load_path[i]) end
        end
        return out
    end

    local DataFile = R.new_class(Object, "DataFile")
    function R.make_data(text)
        return setmetatable({ ["#data"] = text, ["#pos"] = 1 }, R.instance_mt(DataFile))
    end
    defm(DataFile, "read", function(self)
        local text = ssub(self["#data"], self["#pos"])
        self["#pos"] = #self["#data"] + 1
        return str(text)
    end)
    defm(DataFile, "gets", function(self)
        local data, pos = self["#data"], self["#pos"]
        if pos > #data then return nil end
        local nl = sfind(data, "\n", pos, true)
        local line = ssub(data, pos, nl or #data)
        self["#pos"] = (nl or #data) + 1
        return str(line)
    end)
    defm(DataFile, "each_line", function(self, blk)
        while true do
            local line = DataFile["#m"].gets(self)
            if line == nil then break end
            blk(nil, nil, 1, line)
        end
        return self
    end)
    defm(DataFile, "readlines", function(self)
        local out = {}
        while true do
            local line = DataFile["#m"].gets(self)
            if line == nil then break end
            out[#out + 1] = line
        end
        return arr(out, #out)
    end)
    defm(DataFile, "rewind", function(self)
        self["#pos"] = 1
        return 0
    end)
    defm(DataFile, "eof?", function(self) return self["#pos"] > #self["#data"] end)

    local Set = R.defclass("Set", Object)
    Set["#inc"][1] = R.Enumerable
    R.SetClass = Set

    local function set_hash(self) return self["#h"] end
    local function new_set(cls)
        return setmetatable({ ["#h"] = R.hash_new() }, R.instance_mt(cls or Set))
    end
    function R.make_set(list)
        local s = new_set(nil)
        for i = 1, list.n do R.hash_set(s["#h"], list[i], true) end
        return s
    end
    local function set_add(self, x)
        if R.is_frozen(self) then R.frozen_error(self) end
        R.hash_set(set_hash(self), x, true)
    end
    local function set_items(self)
        local out = {}
        R.hash_each(set_hash(self), function(k) out[#out + 1] = k end)
        return out
    end
    local function to_items(x)
        if type(x) == "table" and x["#h"] and is_hash(x["#h"]) then return set_items(x) end
        if is_array(x) then
            local out = {}
            for i = 1, x.n do out[i] = x[i] end
            return out
        end
        local list = R.enum_to_list(x)
        return list
    end
    R.allocator(Set, function(cls) return new_set(cls) end)
    defs(Set, "new", function(cls, blk, n, items)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local s = new_set(cls)
        if items ~= nil then
            for _, x in next, to_items(items) do
                if blk then x = blk(nil, nil, 1, x) end
                set_add(s, x)
            end
        end
        return s
    end)
    defs(Set, "[]", function(cls, _, n, ...)
        local s = new_set(cls)
        for i = 1, n < 0 and -n or n do set_add(s, (select(i, ...))) end
        return s
    end)
    defm(Set, "initialize_copy", function(self, _, _, other)
        self["#h"] = R.hash_dup(set_hash(other))
        return self
    end, "private")
    defm(Set, "add", function(self, _, _, x)
        set_add(self, x)
        return self
    end)
    defm(Set, "<<", Set["#m"].add)
    defm(Set, "add?", function(self, _, _, x)
        if R.hash_get_none(set_hash(self), x) ~= R.NONE then return nil end
        set_add(self, x)
        return self
    end)
    defm(Set, "delete", function(self, _, _, x)
        R.hash_delete(set_hash(self), x)
        return self
    end)
    defm(Set, "delete?", function(self, _, _, x)
        local ok = R.hash_delete(set_hash(self), x)
        if ok then return self end
        return nil
    end)
    local function set_include(self, _, _, x) return R.hash_get_none(set_hash(self), x) ~= R.NONE end
    defm(Set, "include?", set_include)
    defm(Set, "member?", set_include)
    defm(Set, "===", set_include)
    defm(Set, "contain?", set_include)
    defm(Set, "size", function(self) return R.hash_size(set_hash(self)) end)
    defm(Set, "length", Set["#m"].size)
    defm(Set, "count", function(self, blk, n, value)
        if blk == nil and n == 0 then return R.hash_size(set_hash(self)) end
        return R.Enumerable["#m"].count(self, blk, n, value)
    end)
    defm(Set, "empty?", function(self) return R.hash_size(set_hash(self)) == 0 end)
    defm(Set, "each", function(self, blk)
        if blk == nil then return R.enum_for(self, "each", 0) end
        for _, x in next, set_items(self) do blk(nil, nil, 1, x) end
        return self
    end)
    defm(Set, "to_a", function(self)
        local items = set_items(self)
        return arr(items, #items)
    end)
    defm(Set, "to_set", function(self) return self end)
    defm(Set, "dup", function(self)
        local s = new_set(real_class(self))
        s["#h"] = R.hash_dup(set_hash(self))
        return s
    end)
    local function combine(self, other, fn)
        local result = new_set(real_class(self))
        local mine = set_items(self)
        local theirs = to_items(other)
        fn(result, mine, theirs)
        return result
    end
    local function union(self, _, _, other)
        return combine(self, other, function(r, a, b)
            for _, x in next, a do set_add(r, x) end
            for _, x in next, b do set_add(r, x) end
        end)
    end
    defm(Set, "|", union)
    defm(Set, "union", union)
    defm(Set, "+", union)
    local function intersection(self, _, _, other)
        return combine(self, other, function(r, a, b)
            local inb = R.hash_new()
            for _, x in next, b do R.hash_set(inb, x, true) end
            for _, x in next, a do if R.hash_get_none(inb, x) ~= R.NONE then set_add(r, x) end end
        end)
    end
    defm(Set, "&", intersection)
    defm(Set, "intersection", intersection)
    local function difference(self, _, _, other)
        return combine(self, other, function(r, a, b)
            local inb = R.hash_new()
            for _, x in next, b do R.hash_set(inb, x, true) end
            for _, x in next, a do if R.hash_get_none(inb, x) == R.NONE then set_add(r, x) end end
        end)
    end
    defm(Set, "-", difference)
    defm(Set, "difference", difference)
    defm(Set, "^", function(self, _, _, other)
        local a = union(self, nil, 1, other)
        local both = intersection(self, nil, 1, other)
        return difference(a, nil, 1, both)
    end)
    local function subset(self, other, proper)
        local mine = set_items(self)
        if proper and #mine >= R.hash_size(set_hash(other)) then return false end
        for _, x in next, mine do
            if R.hash_get_none(set_hash(other), x) == R.NONE then return false end
        end
        return true
    end
    defm(Set, "subset?", function(self, _, _, other) return subset(self, other, false) end)
    defm(Set, "<=", function(self, _, _, other) return subset(self, other, false) end)
    defm(Set, "proper_subset?", function(self, _, _, other) return subset(self, other, true) end)
    defm(Set, "<", function(self, _, _, other) return subset(self, other, true) end)
    defm(Set, "superset?", function(self, _, _, other) return subset(other, self, false) end)
    defm(Set, ">=", function(self, _, _, other) return subset(other, self, false) end)
    defm(Set, "proper_superset?", function(self, _, _, other) return subset(other, self, true) end)
    defm(Set, ">", function(self, _, _, other) return subset(other, self, true) end)
    defm(Set, "disjoint?", function(self, _, _, other) return R.hash_size(set_hash(intersection(self, nil, 1, other))) == 0 end)
    defm(Set, "intersect?", function(self, _, _, other) return R.hash_size(set_hash(intersection(self, nil, 1, other))) > 0 end)
    defm(Set, "merge", function(self, _, n, ...)
        for i = 1, n < 0 and -n or n do
            for _, x in next, to_items((select(i, ...))) do set_add(self, x) end
        end
        return self
    end)
    defm(Set, "clear", function(self)
        self["#h"] = R.hash_new()
        return self
    end)
    local function set_filter(keep)
        return function(self, blk)
            local remove = {}
            for _, x in next, set_items(self) do
                if truthy(blk(nil, nil, 1, x)) ~= keep then remove[#remove + 1] = x end
            end
            for _, x in next, remove do R.hash_delete(set_hash(self), x) end
            return self
        end
    end
    defm(Set, "select!", set_filter(true))
    defm(Set, "filter!", set_filter(true))
    defm(Set, "keep_if", set_filter(true))
    defm(Set, "reject!", set_filter(false))
    defm(Set, "delete_if", set_filter(false))
    defm(Set, "map!", function(self, blk)
        local items = set_items(self)
        self["#h"] = R.hash_new()
        for _, x in next, items do set_add(self, blk(nil, nil, 1, x)) end
        return self
    end)
    defm(Set, "==", function(self, _, _, other)
        if rawequal(self, other) then return true end
        if type(other) ~= "table" or not other["#h"] then return false end
        if R.hash_size(set_hash(self)) ~= R.hash_size(set_hash(other)) then return false end
        return subset(self, other, false)
    end)
    defm(Set, "eql?", Set["#m"]["=="])
    defm(Set, "hash", function(self)
        local h = 0
        for _, x in next, set_items(self) do h = (h + R.hash_of(x)) % 4294967296 end
        return h
    end)
    local function set_inspect(self)
        local parts = {}
        for i, x in next, set_items(self) do parts[i] = inspect(x) end
        return str("#<Set: {" .. tconcat(parts, ", ") .. "}>")
    end
    defm(Set, "inspect", set_inspect)
    defm(Set, "to_s", set_inspect)
    defm(Set, "freeze", function(self)
        R.freeze(set_hash(self))
        return R.freeze(self)
    end)
    local function set_select(keep)
        return function(self, blk)
            if blk == nil then return R.enum_for(self, keep and "select" or "reject", 0) end
            local out = new_set(real_class(self))
            for _, x in next, set_items(self) do
                if truthy(blk(nil, nil, 1, x)) == keep then set_add(out, x) end
            end
            return out
        end
    end
    defm(Set, "select", set_select(true))
    defm(Set, "filter", set_select(true))
    defm(Set, "reject", set_select(false))

    local JSON = R.defmodule("JSON")
    local JSONError = R.defclass("JSONError", R.StandardError, JSON)
    local ParserError = R.defclass("ParserError", JSONError, JSON)
    local GeneratorError = R.defclass("GeneratorError", JSONError, JSON)
    R.JSON = JSON

    local ESCAPES = { ["\""] = "\\\"", ["\\"] = "\\\\", ["\n"] = "\\n", ["\r"] = "\\r", ["\t"] = "\\t", ["\b"] = "\\b", ["\f"] = "\\f" }
    local function json_string(s)
        return "\"" .. sgsub(s, "[%c\"\\]", function(c)
            return ESCAPES[c] or sfmt("\\u%04x", sbyte(c))
        end) .. "\""
    end

    local function generate(x, pretty, indent, depth)
        depth = depth or 0
        if depth > 100 then R.raise(R.ArgumentError, "nesting of 101 is too deep") end
        local t = type(x)
        if x == nil then return "null" end
        if x == true then return "true" end
        if x == false then return "false" end
        if t == "number" then return R.int_to_s(x) end
        if t == "string" then return json_string(x) end
        if R.is_float(x) then
            local v = x[1]
            if v ~= v or v == huge or v == -huge then R.raise(GeneratorError, R.float_to_s(v) .. " not allowed in JSON") end
            return R.float_to_s(v)
        end
        if R.is_string(x) then return json_string(sv(x)) end
        local pad = pretty and srep(indent, depth + 1) or ""
        local close_pad = pretty and srep(indent, depth) or ""
        local nl = pretty and "\n" or ""
        if is_array(x) then
            if x.n == 0 then return "[]" end
            local parts = {}
            for i = 1, x.n do parts[i] = pad .. generate(x[i], pretty, indent, depth + 1) end
            return "[" .. nl .. tconcat(parts, "," .. nl) .. nl .. close_pad .. "]"
        end
        if is_hash(x) then
            if R.hash_size(x) == 0 then return "{}" end
            local parts = {}
            R.hash_each(x, function(k, v)
                parts[#parts + 1] = pad .. json_string(tos(k)) .. (pretty and ": " or ":") .. generate(v, pretty, indent, depth + 1)
            end)
            return "{" .. nl .. tconcat(parts, "," .. nl) .. nl .. close_pad .. "}"
        end
        local to_json = find(class_of(x), "to_json")
        if to_json and to_json ~= R.default_to_json then return sv(to_json(x, nil, 0)) end
        if R.responds(x, "to_h", true) and not R.is_range(x) then
            return generate(R.send_private(x, "to_h", nil), pretty, indent, depth)
        end
        return json_string(tos(x))
    end
    R.json_generate = generate

    local function json_parse(text, symbolize)
        local pos = 1
        local n = #text
        local function fail()
            local rest = ssub(text, pos, pos + 20)
            if pos > n then R.raise(ParserError, "unexpected end of input") end
            R.raise(ParserError, "unexpected character: '" .. rest .. "' at line 1 column " .. pos)
        end
        local function skip()
            while pos <= n do
                local c = sbyte(text, pos)
                if c == 32 or c == 9 or c == 10 or c == 13 then pos = pos + 1 else break end
            end
        end
        local value
        local function parse_string()
            pos = pos + 1
            local out = {}
            while true do
                if pos > n then fail() end
                local c = ssub(text, pos, pos)
                if c == "\"" then
                    pos = pos + 1
                    break
                elseif c == "\\" then
                    local e = ssub(text, pos + 1, pos + 1)
                    local map = { n = "\n", t = "\t", r = "\r", b = "\b", f = "\f", ["\""] = "\"", ["\\"] = "\\", ["/"] = "/" }
                    if map[e] then
                        out[#out + 1] = map[e]
                        pos = pos + 2
                    elseif e == "u" then
                        local cp = tonumber(ssub(text, pos + 2, pos + 5), 16)
                        if not cp then fail() end
                        pos = pos + 6
                        if cp >= 0xD800 and cp <= 0xDBFF and ssub(text, pos, pos + 1) == "\\u" then
                            local lo = tonumber(ssub(text, pos + 2, pos + 5), 16)
                            if lo and lo >= 0xDC00 and lo <= 0xDFFF then
                                cp = 0x10000 + (cp - 0xD800) * 1024 + (lo - 0xDC00)
                                pos = pos + 6
                            end
                        end
                        out[#out + 1] = utf8.char(cp)
                    else
                        fail()
                    end
                else
                    out[#out + 1] = c
                    pos = pos + 1
                end
            end
            return tconcat(out)
        end
        value = function(depth)
            if depth > 100 then R.raise(R.ArgumentError, "nesting of 101 is too deep") end
            skip()
            local c = ssub(text, pos, pos)
            if c == "{" then
                pos = pos + 1
                local h = R.hash_new()
                skip()
                if ssub(text, pos, pos) == "}" then
                    pos = pos + 1
                    return h
                end
                while true do
                    skip()
                    if ssub(text, pos, pos) ~= "\"" then fail() end
                    local key = parse_string()
                    skip()
                    if ssub(text, pos, pos) ~= ":" then fail() end
                    pos = pos + 1
                    local v = value(depth + 1)
                    R.hash_set(h, symbolize and key or str(key), v)
                    skip()
                    local d = ssub(text, pos, pos)
                    pos = pos + 1
                    if d == "}" then break end
                    if d ~= "," then
                        pos = pos - 1
                        fail()
                    end
                end
                return h
            elseif c == "[" then
                pos = pos + 1
                local out = {}
                skip()
                if ssub(text, pos, pos) == "]" then
                    pos = pos + 1
                    return arr(out, 0)
                end
                while true do
                    out[#out + 1] = value(depth + 1)
                    if out[#out] == nil then out.n = #out end
                    skip()
                    local d = ssub(text, pos, pos)
                    pos = pos + 1
                    if d == "]" then break end
                    if d ~= "," then
                        pos = pos - 1
                        fail()
                    end
                end
                return arr(out, #out)
            elseif c == "\"" then
                return str(parse_string())
            elseif ssub(text, pos, pos + 3) == "true" then
                pos = pos + 4
                return true
            elseif ssub(text, pos, pos + 4) == "false" then
                pos = pos + 5
                return false
            elseif ssub(text, pos, pos + 3) == "null" then
                pos = pos + 4
                return nil
            end
            local numtext = text:match("^-?%d+%.?%d*[eE]?[-+]?%d*", pos)
            if numtext and numtext ~= "" and numtext ~= "-" then
                pos = pos + #numtext
                local v = tonumber(numtext)
                if not v then fail() end
                if sfind(numtext, "[.eE]") then return R.float(v) end
                return v
            end
            fail()
        end
        local result = value(0)
        skip()
        if pos <= n then fail() end
        return result
    end
    R.json_parse = json_parse

    defs(JSON, "generate", function(_, _, n, x)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        return str(generate(x, false, "", 0))
    end)
    defs(JSON, "dump", R.metaclass(JSON)["#m"].generate)
    defs(JSON, "pretty_generate", function(_, _, n, x)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        return str(generate(x, true, "  ", 0))
    end)
    defs(JSON, "parse", function(_, _, n, ...)
        local count, kw = R.kwsplit(n, ...)
        argn(count, 1, 1)
        local symbolize = false
        if kw ~= nil then
            local s = R.hash_get_none(kw, "symbolize_names")
            if s ~= R.NONE then symbolize = truthy(s) end
        end
        return json_parse(s_of((...)), symbolize)
    end)
    defs(JSON, "load", R.metaclass(JSON)["#m"].parse)
    defm(Object, "to_json", function(self, _, n)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        return str(generate(self, false, "", 0))
    end)
    R.default_to_json = Object["#m"].to_json

    local OpenStruct = R.defclass("OpenStruct", Object)
    defm(OpenStruct, "initialize", function(self, _, n, h)
        self["#t"] = R.hash_new()
        if n >= 1 and h ~= nil then
            R.hash_each(R.to_hash(h), function(k, v) R.hash_set(self["#t"], R.sym_name(k), v) end)
        end
        return nil
    end, "private")
    defm(OpenStruct, "method_missing", function(self, _, n, name, value)
        local key = R.sym_name(name)
        if ssub(key, -1) == "=" then
            R.hash_set(self["#t"], ssub(key, 1, -2), value)
            return value
        end
        if n > 1 then R.raise_name(R.NoMethodError, "undefined method '" .. key .. "' for " .. R.describe(self), self, key) end
        return R.hash_get(self["#t"], key)
    end, "private")
    defm(OpenStruct, "respond_to_missing?", function(self, _, _, name)
        local key = R.sym_name(name)
        if ssub(key, -1) == "=" then return true end
        return R.hash_get_none(self["#t"], key) ~= R.NONE
    end, "private")
    defm(OpenStruct, "[]", function(self, _, _, k) return R.hash_get(self["#t"], R.sym_name(k)) end)
    defm(OpenStruct, "[]=", function(self, _, _, k, v) return R.hash_set(self["#t"], R.sym_name(k), v) end)
    defm(OpenStruct, "to_h", function(self) return R.hash_dup(self["#t"]) end)
    defm(OpenStruct, "each_pair", function(self, blk) return R.send_blk(self["#t"], "each_pair", blk) end)
    defm(OpenStruct, "dig", function(self, _, _, k, ...) return R.send(self["#t"], "dig", R.sym_name(k), ...) end)
    defm(OpenStruct, "delete_field", function(self, _, _, k)
        local _, v = R.hash_delete(self["#t"], R.sym_name(k))
        return v
    end)
    defm(OpenStruct, "==", function(self, _, _, other)
        return type(other) == "table" and real_class(other) == OpenStruct and eq(self["#t"], other["#t"])
    end)
    defm(OpenStruct, "inspect", function(self)
        local parts = {}
        R.hash_each(self["#t"], function(k, v) parts[#parts + 1] = " " .. tos(k) .. "=" .. inspect(v) end)
        return str("#<OpenStruct" .. tconcat(parts, ",") .. ">")
    end)
    defm(OpenStruct, "to_s", OpenStruct["#m"].inspect)

    local Forwardable = R.defmodule("Forwardable")
    local function delegate(mod, accessor, method, alias)
        local target = R.sym_name(accessor)
        local m = R.sym_name(method)
        R.add_method(mod, alias and R.sym_name(alias) or m, function(self, blk, n, ...)
            local recv
            if ssub(target, 1, 1) == "@" then
                recv = self[target]
            else
                recv = R.send_private(self, target, nil)
            end
            return R.send_public_n(recv, m, blk, n, ...)
        end, nil)
    end
    defm(Forwardable, "def_delegator", function(self, _, n, accessor, method, alias)
        if n < 2 or n > 3 then n = argn(n, 2, 3) end
        delegate(self, accessor, method, alias)
        return R.sym_name(alias or method)
    end)
    defm(Forwardable, "def_delegators", function(self, _, n, accessor, ...)
        for i = 1, n < 0 and -n or n - 1 do delegate(self, accessor, select(i, ...), nil) end
        return nil
    end)
    defm(Forwardable, "delegate", function(self, _, _, h)
        R.hash_each(h, function(k, v)
            local methods = is_array(k) and k or arr({ k }, 1)
            for i = 1, methods.n do delegate(self, v, methods[i], nil) end
        end)
        return nil
    end)

    local Singleton = R.defmodule("Singleton")
    defs(Singleton, "included", function(_, _, _, cls)
        local meta = R.metaclass(cls)
        R.add_method(meta, "instance", function(self)
            local inst = rawget(self, "#instance")
            if inst == nil then
                inst = R.allocate(self)
                local init = R.instance_mt(self).__index["#all"].initialize
                if init then init(inst, nil, 0) end
                self["#instance"] = inst
            end
            return inst
        end, nil)
        meta["#vis"].new = "private"
        meta["#m"].new = R.Class["#m"].new
        R.invalidate()
        return nil
    end)

    local SecureRandom = R.defmodule("SecureRandom")
    local function rand_bytes(count)
        local out = {}
        for i = 1, count do out[i] = math.random(0, 255) end
        return out
    end
    defs(SecureRandom, "hex", function(_, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local parts = {}
        for i, b in next, rand_bytes(count and to_int(count) or 16) do parts[i] = sfmt("%02x", b) end
        return str(tconcat(parts))
    end)
    defs(SecureRandom, "uuid", function()
        local b = rand_bytes(16)
        b[7] = b[7] % 16 + 64
        b[9] = b[9] % 64 + 128
        local h = {}
        for i = 1, 16 do h[i] = sfmt("%02x", b[i]) end
        local s = tconcat(h)
        return str(ssub(s, 1, 8) .. "-" .. ssub(s, 9, 12) .. "-" .. ssub(s, 13, 16) .. "-" .. ssub(s, 17, 20) .. "-" .. ssub(s, 21, 32))
    end)
    defs(SecureRandom, "random_number", function(_, _, n, limit)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        return R.random_value(R.lua_random, limit)
    end)
    defs(SecureRandom, "alphanumeric", function(_, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        local out = {}
        for i = 1, count and to_int(count) or 16 do
            local k = math.random(1, #chars)
            out[i] = ssub(chars, k, k)
        end
        return str(tconcat(out))
    end)
    defs(SecureRandom, "random_bytes", function(_, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local out = {}
        for i, b in next, rand_bytes(count and to_int(count) or 16) do out[i] = schar(b) end
        return str(tconcat(out))
    end)
    R.tunpack2 = tunpack
    R.send1x = send1
end
