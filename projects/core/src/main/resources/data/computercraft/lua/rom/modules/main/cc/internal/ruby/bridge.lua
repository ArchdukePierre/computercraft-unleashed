-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The computer's APIs for Ruby programs: Term, Turtle, Fs, Os, Peripheral and
the rest, with snake_case method names (Term.set_cursor_pos calls
term.setCursorPos), and the Lua module for raw access.

Ruby values are turned into Lua values on the way in (strings, numbers, lists,
tables, functions) and back on the way out. Several results become an Array.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, rawget, rawset, select, next, pairs, tostring = type, getmetatable, setmetatable, rawget, rawset, select, next, pairs, tostring
    local floor = math.floor
    local ssub, slower, sgsub, supper = string.sub, string.lower, string.gsub, string.upper
    local tpack, tunpack = table.pack, table.unpack

    local defm, defs, argn = R.defm, R.defsm, R.argn
    local str, sv, is_string, is_array, is_hash = R.str, R.sv, R.is_string, R.is_array, R.is_hash
    local LuaTable, LuaFunction = R.LuaTable, R.LuaFunction
    local LuaTablePub = R.instance_mt(LuaTable).__index

    local to_lua, from_lua

    local wrappers = setmetatable({}, { __mode = "k" })
    local WMT

    local function wrap(t)
        local w = wrappers[t]
        if w then return w end
        w = setmetatable({ ["#lt"] = t }, WMT)
        wrappers[t] = w
        return w
    end
    R.wrap_lua = wrap

    local function is_wrapper(x) return type(x) == "table" and getmetatable(x) == WMT end

    local function method_style(t)
        local mt = getmetatable(t)
        return mt ~= nil and type(mt) == "table" and type(rawget(mt, "__index")) == "table"
    end

    local function lua_key(t, name)
        local predicate = ssub(name, -1) == "?"
        if predicate or ssub(name, -1) == "!" then name = ssub(name, 1, -2) end
        if t[name] ~= nil then return name end
        local camel = sgsub(name, "_(%w)", function(c) return supper(c) end)
        if t[camel] ~= nil then return camel end
        if predicate then
            local is = "is" .. supper(ssub(camel, 1, 1)) .. ssub(camel, 2)
            if t[is] ~= nil then return is end
        end
        local flat = slower(sgsub(name, "_", ""))
        local found = nil
        local function scan(tbl)
            for k in pairs(tbl) do
                if type(k) == "string" and slower(sgsub(k, "_", "")) == flat then
                    found = k
                    return
                end
            end
        end
        scan(t)
        if not found then
            local mt = getmetatable(t)
            if type(mt) == "table" and type(rawget(mt, "__index")) == "table" then scan(rawget(mt, "__index")) end
        end
        return found
    end
    R.lua_key = lua_key

    local function convert_results(all, ok_count, ...)
        if ok_count == 0 then return nil end
        local first = ...
        if ok_count == 1 or (not all and not first) then return from_lua(first) end
        local out = {}
        for i = 1, ok_count do out[i] = from_lua((select(i, ...))) end
        return R.arr_of(out, ok_count)
    end

    local function call_lua(fn, self_raw, blk, n, all, ...)
        local count = n < 0 and -n or n
        local args = {}
        local k = 0
        if self_raw ~= nil then
            k = 1
            args[1] = self_raw
        end
        for i = 1, count do
            k = k + 1
            args[k] = to_lua(select(i, ...), 0)
        end
        if blk ~= nil then
            k = k + 1
            args[k] = to_lua(R.proc(blk), 0)
        end
        local results = tpack(fn(tunpack(args, 1, k)))
        return convert_results(all, results.n, tunpack(results, 1, results.n))
    end
    R.call_lua = call_lua

    WMT = {
        class = LuaTable,
        __index = function(w, key)
            if type(key) ~= "string" then return nil end
            local c = string.byte(key, 1)
            if c == 35 then
                if key == "#all" then return LuaTablePub["#all"] end
                return nil
            end
            if c == 64 or c == nil then return nil end
            local t = rawget(w, "#lt")
            local lk = lua_key(t, key)
            if lk ~= nil then
                local v = t[lk]
                local m
                if type(v) == "function" then
                    local style = method_style(t)
                    m = function(self, blk, n, ...)
                        return call_lua(v, style and rawget(self, "#lt") or nil, blk, n, false, ...)
                    end
                else
                    m = function() return from_lua(t[lk]) end
                end
                rawset(w, key, m)
                return m
            end
            return LuaTablePub[key]
        end,
    }
    for k, v in next, R.MM do WMT[k] = v end
    WMT.__index = WMT.__index

    to_lua = function(x, depth)
        local t = type(x)
        if t ~= "table" then return x end
        if depth > 64 then R.raise(R.ArgumentError, "value is nested too deeply to give to Lua") end
        local mt = getmetatable(x)
        if mt == WMT then return rawget(x, "#lt") end
        if mt == R.StringMT or (mt and mt.class and is_string(x)) then return sv(x) end
        if mt == R.FloatMT then return x[1] end
        if mt == nil or not mt.class then return x end
        if is_array(x) then
            local out = {}
            for i = 1, x.n do out[i] = to_lua(x[i], depth + 1) end
            return out
        end
        if is_hash(x) then
            local out = {}
            R.hash_each(x, function(k, v)
                local lk = to_lua(k, depth + 1)
                if lk ~= nil then out[lk] = to_lua(v, depth + 1) end
            end)
            return out
        end
        if R.is_proc(x) then
            local fn = x["#fn"]
            return function(...)
                local n = select("#", ...)
                local args = {}
                for i = 1, n do args[i] = from_lua((select(i, ...))) end
                return to_lua(fn(nil, nil, n, tunpack(args, 1, n)), 0)
            end
        end
        if x["#lf"] then return x["#lf"] end
        if x["#meth"] then
            local fn, recv = x["#meth"], x["#recv"]
            return function(...)
                local n = select("#", ...)
                local args = {}
                for i = 1, n do args[i] = from_lua((select(i, ...))) end
                return to_lua(fn(recv, nil, n, tunpack(args, 1, n)), 0)
            end
        end
        if R.is_range(x) or (x["#h"] and is_hash(x["#h"])) then return to_lua(R.send(x, "to_a"), depth) end
        return x
    end
    R.to_lua = to_lua

    local function lua_function(fn)
        return setmetatable({ ["#lf"] = fn }, R.instance_mt(LuaFunction))
    end

    from_lua = function(x, depth)
        depth = depth or 0
        local t = type(x)
        if t == "string" then return str(x) end
        if t == "number" then
            if x == floor(x) and x > -9.3e18 and x < 9.3e18 then return x end
            return R.float(x)
        end
        if t == "function" then return lua_function(x) end
        if t ~= "table" then return x end
        local mt = getmetatable(x)
        if mt and mt.class then return x end
        if mt ~= nil or depth > 64 then return wrap(x) end
        local n = #x
        local count = 0
        local has_function = false
        for _, v in next, x do
            count = count + 1
            if type(v) == "function" then has_function = true end
        end
        if has_function then return wrap(x) end
        if count == n then
            local out = {}
            for i = 1, n do out[i] = from_lua(x[i], depth + 1) end
            return R.arr_of(out, n)
        end
        local h = R.hash_new()
        for k, v in next, x do
            local key = k
            if type(k) == "string" then key = str(k) end
            R.hash_set(h, key, from_lua(v, depth + 1))
        end
        return h
    end
    R.from_lua = from_lua

    defm(LuaTable, "[]", function(self, _, n, key)
        if n ~= 1 then n = argn(n, 1, 1) end
        local t = rawget(self, "#lt")
        if not t then return nil end
        local k = to_lua(key, 0)
        local v = t[k]
        if v == nil and type(k) == "string" then
            local lk = lua_key(t, k)
            if lk then v = t[lk] end
        end
        return from_lua(v)
    end)
    defm(LuaTable, "[]=", function(self, _, n, key, value)
        if n ~= 2 then n = argn(n, 2, 2) end
        rawget(self, "#lt")[to_lua(key, 0)] = to_lua(value, 0)
        return value
    end)
    defm(LuaTable, "to_h", function(self)
        local t = rawget(self, "#lt")
        local h = R.hash_new()
        for k, v in pairs(t) do R.hash_set(h, type(k) == "string" and str(k) or k, from_lua(v)) end
        return h
    end)
    defm(LuaTable, "keys", function(self)
        local out = {}
        for k in pairs(rawget(self, "#lt")) do out[#out + 1] = type(k) == "string" and str(k) or k end
        return R.arr_of(out, #out)
    end)
    defm(LuaTable, "to_lua", function(self) return self end)
    defm(LuaTable, "respond_to?", function(self, _, n, name)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local t = rawget(self, "#lt")
        local key = R.sym_name(name)
        if t and lua_key(t, key) then return true end
        return R.responds(self, key, false)
    end)
    defm(LuaTable, "inspect", function(self)
        local name = rawget(self, "#api")
        if name then return str(name) end
        return str("#<LuaTable:" .. R.address(self) .. ">")
    end)
    defm(LuaTable, "to_s", LuaTable["#m"].inspect)
    defm(LuaTable, "method_missing", function(self, _, _, name)
        local key = R.sym_name(name)
        local api = rawget(self, "#api")
        if api then
            R.raise_name(R.NoMethodError, "undefined method '" .. key .. "' for " .. api .. " (the Lua table has no '" .. key .. "')", self, key)
        end
        R.raise_name(R.NoMethodError, "undefined method '" .. key .. "' for " .. R.describe(self), self, key)
    end, "private")
    defm(LuaFunction, "call", function(self, blk, n, ...)
        local f = type(self) == "function" and self or rawget(self, "#lf")
        return call_lua(f, nil, blk, n, false, ...)
    end)
    defm(LuaFunction, "()", LuaFunction["#m"].call)
    defm(LuaFunction, "[]", LuaFunction["#m"].call)
    defm(LuaFunction, "to_proc", function(self)
        local f = type(self) == "function" and self or rawget(self, "#lf")
        return R.proc(function(_, blk, n, ...) return call_lua(f, nil, blk, n, false, ...) end, true)
    end)
    defm(LuaFunction, "inspect", function(self) return str("#<LuaFunction:" .. R.address(self) .. ">") end)

    local APIS = {
        Term = "term", Turtle = "turtle", Fs = "fs", Os = "os", Peripheral = "peripheral", Redstone = "redstone",
        Rs = "rs", Rednet = "rednet", Colors = "colors", Colours = "colours", Keys = "keys", Textutils = "textutils",
        Http = "http", Gps = "gps", Parallel = "parallel", Settings = "settings", Disk = "disk", Shell = "shell",
        Multishell = "multishell", Window = "window", Paintutils = "paintutils", Vector = "vector", Pocket = "pocket",
        Commands = "commands", Clipboard = "clipboard", Help = "help", Io = "io", Bit32 = "bit32", Utf8 = "utf8",
    }
    local api_cache = {}

    function R.cc_constant(name)
        local global = APIS[name]
        if not global then return nil end
        local cached = api_cache[name]
        if cached then return cached end
        local t = R.env_global(global)
        if type(t) ~= "table" then return nil end
        local w = wrap(t)
        rawset(w, "#api", name)
        api_cache[name] = w
        return w
    end

    function R.cc_const_in(obj, name)
        if not is_wrapper(obj) then return nil end
        local t = rawget(obj, "#lt")
        local v = t[name]
        if v == nil then v = t[slower(name)] end
        if v == nil then
            local lk = lua_key(t, slower(name))
            if lk then v = t[lk] end
        end
        if v == nil then return nil end
        if type(v) == "table" and getmetatable(v) == nil then return wrap(v) end
        return from_lua(v)
    end

    local Lua = R.defmodule("Lua")
    local function resolve_path(path)
        local value = R.env or _ENV
        for part in path:gmatch("[^%.]+") do
            if type(value) ~= "table" then return nil end
            value = value[part]
        end
        return value
    end
    defs(Lua, "[]", function(_, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local v = resolve_path(R.sym_name(name))
        if type(v) == "table" and getmetatable(v) == nil then return wrap(v) end
        return from_lua(v)
    end)
    defs(Lua, "global", R.metaclass(Lua)["#m"]["[]"])
    defs(Lua, "[]=", function(_, _, n, name, value)
        if n ~= 2 then n = argn(n, 2, 2) end
        local env = R.env or _ENV
        env[R.sym_name(name)] = to_lua(value, 0)
        return value
    end)
    defs(Lua, "call", function(_, blk, n, name, ...)
        argn(n, 1, nil)
        local path = R.sym_name(name)
        local fn = resolve_path(path)
        if type(fn) ~= "function" then R.raise(R.ArgumentError, "no Lua function " .. path) end
        return call_lua(fn, nil, blk, n < 0 and n + 1 or n - 1, true, ...)
    end)
    defs(Lua, "eval", function(_, _, n, code, ...)
        if n < 1 then n = argn(n, 1, nil) end
        local fn, err = load(R.s_of(code), "=lua", "t", R.env or _ENV)
        if not fn then R.raise(R.SyntaxError, tostring(err)) end
        local count = (n < 0 and -n or n) - 1
        local args = {}
        for i = 1, count do args[i] = to_lua(select(i, ...), 0) end
        local results = tpack(fn(tunpack(args, 1, count)))
        return convert_results(true, results.n, tunpack(results, 1, results.n))
    end)
    defs(Lua, "require", function(_, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local req = R.env_global("require")
        local v = req(R.s_of(name))
        if type(v) == "table" and getmetatable(v) == nil then return wrap(v) end
        return from_lua(v)
    end)
    defs(Lua, "to_lua", function(_, _, n, x)
        if n ~= 1 then n = argn(n, 1, 1) end
        local v = to_lua(x, 0)
        if type(v) == "table" and getmetatable(v) == nil then return wrap(v) end
        return from_lua(v)
    end)

    function R.finish()
        local Kernel = R.Kernel
        for name, fn in next, R.K do
            Kernel["#m"][name] = fn
            Kernel["#vis"][name] = "private"
        end
        R.finish_core()
        R.finish_enum()
        R.finish_hash()
        R.invalidate()
    end
end
