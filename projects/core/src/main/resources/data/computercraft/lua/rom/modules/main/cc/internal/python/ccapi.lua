-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The computer's APIs as Python modules, and the `lua` module.

Lua functions are called with Python values converted to Lua (None is nil,
lists and tuples become arrays, dicts become tables) and their results
converted back: one result is returned as itself, several as a tuple, none as
None. Lua tables of functions (peripherals, windows, file handles) become
objects whose methods are called with snake_case or camelCase names.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local K = py.K
    local FLAGS = K.FLAGS
    local type, getmetatable, setmetatable, rawget, rawset, pairs, select, pcall, tostring = type, getmetatable, setmetatable, rawget, rawset, pairs, select, pcall, tostring
    local sformat, supper, slower, sgsub, smatch = string.format, string.upper, string.lower, string.gsub, string.match
    local tunpack, tpack = table.unpack, table.pack
    local Exc, throw = py.Exc, py.throw
    local None = py.None
    local def, builtin = py.def, py.builtin
    local list_of, tuple_of = py.list_of, py.tuple_of

    local LuaTableType = py.builtin_class("LuaTable", nil, "object")
    LuaTableType[K.MOD] = "lua"
    py.LuaTableType = LuaTableType
    local LuaFunctionType = py.builtin_class("LuaFunction", nil, "object")
    LuaFunctionType[K.MOD] = "lua"

    local to_lua, to_py

    local function camel(name)
        return (sgsub(name, "_(%w)", function(c) return supper(c) end))
    end
    local function snake(name)
        local s = sgsub(name, "(%u+)(%u%l)", "%1_%2")
        s = sgsub(s, "(%l)(%u)", "%1_%2")
        s = sgsub(s, "(%d)(%u)", "%1_%2")
        return slower(s)
    end
    py.camel, py.snake = camel, snake

    local function find_key(t, name)
        local v = t[name]
        if v ~= nil then return name, v end
        local c = camel(name)
        v = t[c]
        if v ~= nil then return c, v end
        for k, val in pairs(t) do
            if type(k) == "string" and snake(k) == name then return k, val end
        end
        local lower = slower(name)
        v = t[lower]
        if v ~= nil and lower ~= name then return lower, v end
        return nil, nil
    end
    py.lua_find_key = find_key

    local wrap_cache = setmetatable({}, { __mode = "k" })
    local function wrap_function(f, name)
        local w = wrap_cache[f]
        if w then return w end
        w = function(...)
            local n = select("#", ...)
            local args = { ... }
            for i = 1, n do args[i] = to_lua(args[i]) end
            local saved_depth = py.R[1]
            local result = tpack(f(tunpack(args, 1, n)))
            py.R[1] = saved_depth
            if result.n == 0 then return None end
            if result.n == 1 then return to_py(result[1]) end
            local out = {}
            for i = 1, result.n do out[i] = to_py(result[i]) end
            return tuple_of(out)
        end
        builtin(name or "function", w, { args = {}, vararg = "args", lua = f })
        wrap_cache[f] = w
        return w
    end
    py.wrap_lua_function = wrap_function

    local function wrap_table(t)
        return setmetatable({ t = t }, LuaTableType)
    end
    py.wrap_lua_table = wrap_table

    local function has_functions(t)
        for _, v in pairs(t) do if type(v) == "function" then return true end end
        return false
    end

    local function is_array(t)
        local n = #t
        local count = 0
        for _ in pairs(t) do count = count + 1 end
        return count == n
    end

    to_py = function(v)
        local t = type(v)
        if t == "nil" then return None end
        if t == "number" then
            if v % 1 == 0 and (v >= 9007199254740992 or v <= -9007199254740992) then return py.big.from_number(v) end
            return v
        end
        if t == "string" or t == "boolean" then return v end
        if t == "function" then return wrap_function(v) end
        if t == "table" then
            local mt = getmetatable(v)
            if mt and type(mt) == "table" and rawget(mt, FLAGS) then return v end
            if has_functions(v) or mt ~= nil then return wrap_table(v) end
            if next(v) == nil then return list_of({}) end
            if is_array(v) then
                local out = {}
                for i = 1, #v do out[i] = to_py(v[i]) end
                return list_of(out)
            end
            local d = py.dict_new()
            local keys = {}
            for k in pairs(v) do keys[#keys + 1] = k end
            table.sort(keys, function(a, b)
                local ta, tb = type(a), type(b)
                if ta ~= tb then return ta < tb end
                if ta == "number" or ta == "string" then return a < b end
                return tostring(a) < tostring(b)
            end)
            for _, k in ipairs(keys) do py.dict_set(d, to_py(k), to_py(v[k])) end
            return d
        end
        return wrap_table({ value = v })
    end
    py.to_py = to_py

    local function most_args(v)
        local f, bound = v, 0
        if getmetatable(v) == py.method then f, bound = v[1], 1 end
        if type(f) ~= "function" then return nil end
        local m = py.fmeta(f)
        if not m or m.vararg or type(m.args) ~= "table" then return nil end
        local most = #m.args - bound
        return most > 0 and most or 0
    end

    to_lua = function(v)
        local t = type(v)
        if t == "string" or t == "boolean" then return v end
        if t == "number" then return v end
        if t == "function" then
            local m = py.builtin_meta[v]
            if m and m.lua then return m.lua end
            local most = most_args(v)
            return function(...)
                local n = select("#", ...)
                if most and n > most then n = most end
                local args = { ... }
                for i = 1, n do args[i] = to_py(args[i]) end
                return to_lua(v(tunpack(args, 1, n)))
            end
        end
        if v == None then return nil end
        local c = getmetatable(v)
        if c == LuaTableType then return v.t end
        if c == py.list or c == py.tuple then
            local out = {}
            for i = 1, #v do out[i] = to_lua(v[i]) end
            return out
        end
        if c == py.dict then
            local out = {}
            for k, val in py.dict_iter_kv(v) do
                local lk = to_lua(k)
                if lk ~= nil then out[lk] = to_lua(val) end
            end
            return out
        end
        if c == py.float or c == py.int then return py.tonum(v) end
        if py.is_set(v) then
            local out = {}
            for k in py.set_iter(v) do out[#out + 1] = to_lua(k) end
            return out
        end
        if c == py.bytes then return v.s end
        if py.callable(v) then
            local most = most_args(v)
            return function(...)
                local n = select("#", ...)
                if most and n > most then n = most end
                local args = { ... }
                for i = 1, n do args[i] = to_py(args[i]) end
                return to_lua(v(tunpack(args, 1, n)))
            end
        end
        return v
    end
    py.to_lua = to_lua

    LuaTableType[FLAGS].special = true
    function py.foreign_getattr(o, k)
        local t = o
        if getmetatable(o) == LuaTableType then t = o.t end
        local key, v = find_key(t, k)
        if key == nil then throw(Exc.AttributeError, "Lua table has no field '%s'", k) end
        if type(v) == "function" then
            local f = v
            return builtin(k, function(...)
                local n = select("#", ...)
                local args = { ... }
                for i = 1, n do args[i] = to_lua(args[i]) end
                local saved_depth = py.R[1]
                local result = tpack(f(tunpack(args, 1, n)))
                py.R[1] = saved_depth
                if result.n == 0 then return None end
                if result.n == 1 then return to_py(result[1]) end
                local out = {}
                for i = 1, result.n do out[i] = to_py(result[i]) end
                return tuple_of(out)
            end, { args = {}, vararg = "args" })
        end
        return to_py(v)
    end
    function py.foreign_setattr(o, k, v)
        local t = o
        if getmetatable(o) == LuaTableType then t = o.t end
        local key = find_key(t, k) or k
        t[key] = to_lua(v)
    end

    def(LuaTableType, "__getattribute__", function(o, k) return py.foreign_getattr(o, k) end)
    def(LuaTableType, "__setattr__", function(o, k, v) py.foreign_setattr(o, k, v) return None end)
    def(LuaTableType, "__getitem__", function(o, k) return to_py(o.t[to_lua(k)]) end)
    def(LuaTableType, "__setitem__", function(o, k, v) o.t[to_lua(k)] = to_lua(v) end)
    def(LuaTableType, "__contains__", function(o, k) return o.t[to_lua(k)] ~= nil end)
    def(LuaTableType, "__len__", function(o) return #o.t end)
    def(LuaTableType, "__iter__", function(o)
        local keys = {}
        for k in pairs(o.t) do keys[#keys + 1] = k end
        local i = 0
        return py.make_iterator(function()
            i = i + 1
            if keys[i] == nil then return nil end
            return to_py(keys[i])
        end, "LuaTable_iterator")
    end)
    def(LuaTableType, "__repr__", function(o) return sformat("<Lua table %s>", tostring(o.t)) end)
    def(LuaTableType, "__eq__", function(a, b)
        if getmetatable(b) ~= LuaTableType then return py.NotImplemented end
        return a.t == b.t
    end)
    def(LuaTableType, "__hash__", function(o) return py.id(o.t) end)
    def(LuaTableType, "__call__", function(o, ...)
        local n = select("#", ...)
        local args = { ... }
        for i = 1, n do args[i] = to_lua(args[i]) end
        local result = tpack(o.t(tunpack(args, 1, n)))
        if result.n == 0 then return None end
        if result.n == 1 then return to_py(result[1]) end
        local out = {}
        for i = 1, result.n do out[i] = to_py(result[i]) end
        return tuple_of(out)
    end)
    def(LuaTableType, "keys", function(o)
        local out = {}
        for k in pairs(o.t) do out[#out + 1] = to_py(k) end
        return list_of(out)
    end)
    def(LuaTableType, "items", function(o)
        local out = {}
        for k, v in pairs(o.t) do out[#out + 1] = tuple_of({ to_py(k), to_py(v) }) end
        return list_of(out)
    end)
    def(LuaTableType, "get", function(o, k, d)
        local v = o.t[to_lua(k)]
        if v == nil then if d == nil then return None end return d end
        return to_py(v)
    end, { args = { "self", "key", "default" }, ndefaults = 1 })
    def(LuaTableType, "__dir__", function(o)
        local out = {}
        for k in pairs(o.t) do if type(k) == "string" then out[#out + 1] = snake(k) end end
        table.sort(out)
        return list_of(out)
    end)
    py.refresh(LuaTableType)

    local function api_table(name)
        if name == "os" then return os end
        if name == "rs" then return rs or redstone end
        if name == "colours" then return colours or colors end
        if name == "shell" then return shell end
        if name == "multishell" then return multishell end
        return _ENV[name]
    end

    local function event_function(f, name)
        return builtin(name, function(filter)
            local event = tpack(f(to_lua(filter)))
            local out = {}
            for i = 1, event.n do out[i] = to_py(event[i]) end
            return tuple_of(out)
        end, { args = { "filter" }, ndefaults = 1, lua = f })
    end
    local EVENT_FUNCTIONS = { pullEvent = true, pullEventRaw = true }

    local function api_module(name)
        local t = api_table(name)
        if t == nil then return nil end
        local attrs = {}
        for k, v in pairs(t) do
            if type(k) == "string" then
                local pv
                if type(v) == "function" and name == "os" and EVENT_FUNCTIONS[k] then
                    pv = event_function(v, k)
                else
                    pv = type(v) == "function" and wrap_function(v, k) or to_py(v)
                end
                attrs[k] = pv
                local s = snake(k)
                if attrs[s] == nil then attrs[s] = pv end
                if type(v) == "number" and (name == "colors" or name == "colours" or name == "keys") then
                    attrs[supper(k)] = pv
                    attrs[supper(s)] = pv
                end
            end
        end
        local m = py.lua_module(name, attrs)
        rawset(m[1], "__lua__", t)
        return m
    end

    local function lua_module()
        local attrs = {}
        attrs.globals = wrap_table(_ENV)
        attrs.call = builtin("call", function(name, ...)
            local f = _ENV
            for part in name:gmatch("[^.]+") do
                if type(f) ~= "table" then throw(Exc.AttributeError, "no Lua global '%s'", name) end
                f = f[part]
            end
            if type(f) ~= "function" and not (type(f) == "table" and getmetatable(f) and getmetatable(f).__call) then
                throw(Exc.TypeError, "Lua value '%s' is not a function", name)
            end
            return wrap_function(f, name)(...)
        end, { args = { "name" }, vararg = "args" })
        attrs.eval = builtin("eval", function(code, ...)
            local fn = load("return " .. code, "=lua.eval", "t", _ENV)
            local err
            if not fn then fn, err = load(code, "=lua.eval", "t", _ENV) end
            if not fn then throw(Exc.SyntaxError, "%s", err) end
            return wrap_function(fn, "eval")(...)
        end, { args = { "code" }, vararg = "args" })
        attrs.table = builtin("table", function(v)
            if v == nil then return wrap_table({}) end
            return wrap_table(to_lua(v))
        end, { args = { "value" }, ndefaults = 1 })
        attrs.to_python = builtin("to_python", function(v)
            if getmetatable(v) == LuaTableType then return to_py(v.t) end
            return v
        end)
        attrs.LuaTable = LuaTableType
        attrs.LuaError = Exc.LuaError
        return py.lua_module("lua", attrs)
    end

    local cc_names = {
        "os", "term", "turtle", "fs", "peripheral", "redstone", "rs", "rednet", "colors", "colours", "keys",
        "textutils", "gps", "settings", "disk", "parallel", "paintutils", "window", "vector", "pocket", "commands",
        "multishell", "shell", "http", "help", "bit32", "clipboard",
    }

    local DEVICE_NAMES = {}
    for n in ("Device Monitor Holoprojector Printer Speaker DiskDrive Modem RedstoneRelay Computer CommandBlock "
        .. "QuantumRelay Workbench Inventory FluidStorage EnergyStorage SolarPanel Capacitor CapacitorBank FusionReactor "
        .. "QuantumProcessor QuantumLink ParticleCollider FieldGenerator ArController ARController Record Item Fluid "
        .. "Amplitude Collision Particle Targets Event pull_event pull_event_raw devices "
        .. "Boiler SteamTurbine WindTurbine HydroTurbine FissionReactor Rtg RTG BatteryBank GridInterface Lamp Machine "
        .. "Centrifuge FuelRod Recipe"):gmatch("%S+") do
        DEVICE_NAMES[n] = true
    end

    local function cc_lazy(name)
        if not DEVICE_NAMES[name] then return nil end
        local devices = py.import_module("cc.devices")
        if name == "devices" then return devices end
        return rawget(devices[1], name)
    end

    function py.cc_module(name)
        if name == "lua" then return lua_module() end
        if name == "cc" then
            local attrs = {}
            for _, n in ipairs(cc_names) do
                local ok, m = pcall(py.cc_module, "cc." .. n)
                if ok and m then attrs[n] = m end
            end
            local m = py.lua_module("cc", attrs)
            rawset(m[1], "__path__", list_of({}))
            rawset(m[1], py.MODULE_LAZY, cc_lazy)
            return m
        end
        local api = smatch(name, "^cc%.(.+)$") or name
        local m = py.MODULES["cc." .. api]
        if m then return m end
        m = api_module(api)
        if m then py.MODULES["cc." .. api] = m end
        return m
    end

end
