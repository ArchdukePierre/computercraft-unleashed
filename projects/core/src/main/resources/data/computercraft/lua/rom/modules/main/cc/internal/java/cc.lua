-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The bridge between Java programs and the computer's Lua APIs (the cc
package): converting values both ways and wrapping Lua objects.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local J = require "cc.internal.java.rt"
local int64 = J.int64

local type, setmetatable, getmetatable, pairs, select, tostring = type, setmetatable, getmetatable, pairs, select, tostring
local unpack = table.unpack

local cc = {}
J.cc = cc

local function throw(c, msg) error(J.newEx(c, msg), 0) end

local LuaObject = J.class("cc.LuaObject")
J.LuaObject = LuaObject
J.setup(LuaObject, J.Object, {}, { kind = "class", name = "LuaObject" })

local function wrap(t) return setmetatable({ raw = t }, LuaObject) end

local function is_array(t)
    local n = #t
    local count = 0
    for _ in pairs(t) do count = count + 1 end
    return count == n and n > 0
end

local function to_lua(v)
    local t = type(v)
    if t ~= "table" then return v end
    local mt = getmetatable(v)
    if mt == LuaObject then return v.raw end
    if mt == J.DoubleBox or mt == J.FloatBox or mt == J.ShortBox or mt == J.ByteBox then return v.v end
    if mt == J.LongBox then return int64.todouble(v.v) end
    if mt == J.CharBox then return J.chr(v.v) end
    if mt and mt.__tag then
        local out = {}
        for i = 0, v.n - 1 do out[i + 1] = to_lua(v[i]) end
        return out
    end
    if J.isa(v, J.Map) then
        local out = {}
        for _, e in J.iter(v:entrySet()) do
            local k = to_lua(e:getKey())
            if k ~= nil then out[k] = to_lua(e:getValue()) end
        end
        return out
    end
    if J.isa(v, J.Collection) then
        local out, n = {}, 0
        for _, x in J.iter(v) do
            n = n + 1
            out[n] = to_lua(x)
        end
        return out
    end
    if mt == nil then return v end
    return v
end
cc.toLua = to_lua

local function to_java(v, depth)
    local t = type(v)
    if t == "number" then
        if v % 1 == 0 and v >= -2147483648 and v <= 2147483647 then return v end
        if v % 1 == 0 and v > -9007199254740992 and v < 9007199254740992 then return J.box_long(v) end
        return J.box_double(v)
    end
    if t ~= "table" then return v end
    if getmetatable(v) ~= nil then return v end
    depth = (depth or 0) + 1
    if depth > 32 then return wrap(v) end
    for _, x in pairs(v) do
        if type(x) == "function" then return wrap(v) end
    end
    if is_array(v) then
        local list = J.ArrayList.create()
        for i = 1, #v do list:add(to_java(v[i], depth)) end
        return list
    end
    local map = J.HashMap.init(setmetatable({}, J.HashMap))
    for k, x in pairs(v) do map:put(to_java(k, depth), to_java(x, depth)) end
    return map
end
cc.toJava = function(v) return to_java(v, 0) end

local function args_of(arr)
    if arr == nil then return 0 end
    local out = {}
    for i = 0, arr.n - 1 do out[i + 1] = to_lua(arr[i]) end
    return arr.n, out
end

local function results(...)
    local n = select("#", ...)
    local t = {}
    for i = 1, n do t[i - 1] = to_java(select(i, ...), 0) end
    return J.arr("[Ljava.lang.Object;", t, n)
end
cc.pack = results

local function call_raw(f, arr)
    local n, args = args_of(arr)
    if n == 0 then return f() end
    return f(unpack(args, 1, n))
end

function cc.call(obj, name, args)
    local f = obj.raw[name]
    if type(f) ~= "function" and not (type(f) == "table" and getmetatable(f) and getmetatable(f).__call) then
        throw(J.LuaException, "No such method: " .. tostring(name))
    end
    return results(call_raw(f, args))
end
function cc.call1(obj, name, args)
    local f = obj.raw[name]
    if type(f) ~= "function" then throw(J.LuaException, "No such method: " .. tostring(name)) end
    return to_java(call_raw(f, args), 0)
end
function cc.get(obj, key) return to_java(obj.raw[key], 0) end
function cc.set(obj, key, v) obj.raw[key] = to_lua(v) end
function cc.has(obj, key) return obj.raw[key] ~= nil end
function cc.keys(obj)
    local t, n = {}, 0
    for k in pairs(obj.raw) do
        t[n] = tostring(k)
        n = n + 1
    end
    return J.arr("[Ljava.lang.String;", t, n)
end
function cc.raw(obj)
    if obj == nil then return nil end
    return obj.raw
end
function cc.objToString(obj) return "LuaObject@" .. string.format("%x", J.identityHashCode(obj)) end
function cc.wrapObject(t)
    if t == nil then return nil end
    return wrap(t)
end
function cc.wrapAll(...)
    local n = select("#", ...)
    local t = {}
    for i = 1, n do t[i - 1] = wrap((select(i, ...))) end
    return J.arr("[Lcc.LuaObject;", t, n)
end

local function global_path(name)
    local v = _G
    for part in name:gmatch("[^.]+") do
        if type(v) ~= "table" then return nil end
        v = v[part]
    end
    return v
end
function cc.global(name) return to_java(global_path(name), 0) end
function cc.globalObject(name)
    local v = global_path(name)
    if v == nil then return nil end
    return wrap(v)
end
function cc.callGlobal(name, args)
    local f = global_path(name)
    if type(f) ~= "function" then throw(J.LuaException, "No such function: " .. name) end
    return results(call_raw(f, args))
end
function cc.callGlobal1(name, args)
    local f = global_path(name)
    if type(f) ~= "function" then throw(J.LuaException, "No such function: " .. name) end
    return to_java(call_raw(f, args), 0)
end
function cc.callPeripheral(side, method, args)
    local n, a = args_of(args)
    return results(peripheral.call(side, method, unpack(a or {}, 1, n)))
end

function cc.intPair(x, y) return J.arr("[I", { [0] = x, y }, 2) end
function cc.ok(v) return v and true or false end
function cc.fuel(v)
    if v == "unlimited" then return 2147483647 end
    return v
end
function cc.stringArray(t)
    t = t or {}
    local out = {}
    for i = 1, #t do out[i - 1] = tostring(t[i]) end
    return J.arr("[Ljava.lang.String;", out, #t)
end
function cc.intArray(t)
    if t == nil then return nil end
    local out = {}
    for i = 1, #t do out[i - 1] = t[i] end
    return J.arr("[I", out, #t)
end
function cc.queueEvent(name, args)
    local n, a = args_of(args)
    os.queueEvent(name, unpack(a or {}, 1, n))
end
function cc.run(path, args)
    local n, a = args_of(args)
    return shell.run(path, unpack(a or {}, 1, n))
end
function cc.colorsCombine(arr)
    local r = 0
    for i = 0, arr.n - 1 do r = bit32.bor(r, arr[i]) end
    return r
end
function cc.colorsSubtract(c, arr)
    for i = 0, arr.n - 1 do c = bit32.band(c, bit32.bnot(arr[i])) end
    return c
end
function cc.locate(timeout)
    local x, y, z = gps.locate(timeout)
    if x == nil then return nil end
    return J.arr("[D", { [0] = x, y, z }, 3)
end
function cc.receive(protocol, timeout)
    local id, msg, proto = rednet.receive(protocol, timeout)
    if id == nil then return nil end
    return results(id, msg, proto)
end
function cc.parallel(name, tasks)
    local fns = {}
    for i = 0, tasks.n - 1 do
        local task = tasks[i]
        fns[i + 1] = function() task() end
    end
    parallel[name](unpack(fns, 1, tasks.n))
end

function cc.openFile(path, mode)
    local h, err = fs.open(path, mode)
    if not h then throw(J.IOException, err or path) end
    return h
end
function cc.fcall(h, name, ...)
    local f = h[name]
    if not f then throw(J.IOException, "Cannot " .. name .. " this file") end
    return (f(...))
end
function cc.readAll(path)
    local h, err = fs.open(path, "r")
    if not h then throw(J.IOException, err or path) end
    local s = h.readAll() or ""
    h.close()
    return s
end
function cc.writeAll(path, text)
    local h, err = fs.open(path, "w")
    if not h then throw(J.IOException, err or path) end
    h.write(text)
    h.close()
end
function cc.appendAll(path, text)
    local h, err = fs.open(path, "a")
    if not h then throw(J.IOException, err or path) end
    h.write(text)
    h.close()
end
function cc.readLines(path)
    local h, err = fs.open(path, "r")
    if not h then throw(J.IOException, err or path) end
    local list = J.ArrayList.create()
    while true do
        local line = h.readLine()
        if line == nil then break end
        list:add(line)
    end
    h.close()
    return list
end
function cc.httpGet(url)
    local h, err = http.get(url)
    if not h then throw(J.IOException, err or url) end
    local s = h.readAll() or ""
    h.close()
    return s
end
function cc.httpPost(url, body)
    local h, err = http.post(url, body)
    if not h then throw(J.IOException, err or url) end
    local s = h.readAll() or ""
    h.close()
    return s
end

local function npe() error(J.npe(), 0) end

local Device = J.class("cc.Device")
J.Device = Device
J.setup(Device, J.Object, {}, { kind = "class", name = "Device", abstract = true })
function Device.toString(d) return d.__simple .. "(" .. tostring(d["$n"]) .. ")" end
function Device.equals(a, b)
    return type(b) == "table" and getmetatable(b) == getmetatable(a) and b["$n"] == a["$n"]
end
function Device.hashCode(d) return J.hashCode(d["$n"]) end

local TerminalDevice = J.class("cc.TerminalDevice")
J.TerminalDevice = TerminalDevice
J.setup(TerminalDevice, Device, {}, { kind = "class", name = "TerminalDevice", abstract = true })

local device_names = { "Monitor", "Holoprojector", "Printer", "Speaker", "DiskDrive", "Modem", "RedstoneRelay", "Computer",
    "CommandBlock", "QuantumRelay", "Workbench", "Inventory", "FluidStorage", "EnergyStorage", "SolarPanel", "Capacitor",
    "FusionReactor", "QuantumProcessor", "QuantumLink", "ParticleCollider", "FieldGenerator", "ArController", "Boiler",
    "SteamTurbine", "WindTurbine", "HydroTurbine", "FissionReactor", "Rtg", "BatteryBank", "GridInterface", "Lamp",
    "Machine", }
for _, name in ipairs(device_names) do
    local c = J.class("cc." .. name)
    J[name] = c
    J.setup(c, (name == "Monitor" or name == "Holoprojector") and TerminalDevice or Device, {}, { kind = "class", name = name })
end

local Machine = J.Machine
local Centrifuge = J.class("cc.Centrifuge")
J.Centrifuge = Centrifuge
J.setup(Centrifuge, Machine, {}, { kind = "class", name = "Centrifuge" })

local function has_type(name, types)
    for i = 1, #types do
        if peripheral.hasType(name, types[i]) then return true end
    end
    return false
end

local function device(c, name)
    if c == Machine and peripheral.hasType(name, "centrifuge") then c = Centrifuge end
    return setmetatable({ ["$n"] = name }, c)
end

function cc.dfind(c, ...)
    local types = { ... }
    for _, name in ipairs(peripheral.getNames()) do
        if has_type(name, types) then return device(c, name) end
    end
    return nil
end
function cc.dfindAll(c, tag, ...)
    local types = { ... }
    local out, n = {}, 0
    for _, name in ipairs(peripheral.getNames()) do
        if has_type(name, types) then
            out[n] = device(c, name)
            n = n + 1
        end
    end
    return J.arr(tag, out, n)
end
function cc.dwrap(c, name, ...)
    if name == nil or not has_type(name, { ... }) then return nil end
    return device(c, name)
end

local function dev_name(d)
    if d == nil then npe() end
    return d["$n"]
end
cc.dname = dev_name

function cc.dc(d, method, ...) return (peripheral.call(dev_name(d), method, ...)) end
function cc.dbool(d, method, ...) return peripheral.call(dev_name(d), method, ...) and true or false end
function cc.dstr(d, method, ...)
    local v = peripheral.call(dev_name(d), method, ...)
    if type(v) == "string" then return v end
    return nil
end
function cc.dnum(d, method, ...)
    local v = peripheral.call(dev_name(d), method, ...)
    if type(v) == "number" then return v end
    return nil
end
function cc.dpair(d, method, ...)
    local a, b = peripheral.call(dev_name(d), method, ...)
    return cc.intPair(a, b)
end
function cc.dokPair(d, method, ...)
    local ok, err = peripheral.call(dev_name(d), method, ...)
    return results(ok and true or false, err)
end
function cc.dcall(d, method, args)
    local name = dev_name(d)
    local n, a = args_of(args)
    return results(peripheral.call(name, method, unpack(a or {}, 1, n)))
end
function cc.dcall1(d, method, args)
    local name = dev_name(d)
    local n, a = args_of(args)
    return to_java(peripheral.call(name, method, unpack(a or {}, 1, n)), 0)
end
function cc.dremote(d, remote, method, args)
    local name = dev_name(d)
    local n, a = args_of(args)
    return results(peripheral.call(name, "callRemote", remote, method, unpack(a or {}, 1, n)))
end

local function byte_of(v) return math.floor(v * 255 + 0.5) end
function cc.dpalette(d, colour)
    local r, g, b = peripheral.call(dev_name(d), "getPaletteColour", colour)
    return byte_of(r) * 65536 + byte_of(g) * 256 + byte_of(b)
end
function cc.dwriteAt(d, x, y, text, fg, bg)
    local name = dev_name(d)
    peripheral.call(name, "setCursorPos", x, y)
    if fg ~= nil then peripheral.call(name, "setTextColour", fg) end
    if bg ~= nil then peripheral.call(name, "setBackgroundColour", bg) end
    peripheral.call(name, "write", text)
end

function cc.str(v)
    if type(v) == "string" then return v end
    return nil
end
function cc.stringArrayOrNull(t)
    if type(t) ~= "table" then return nil end
    return cc.stringArray(t)
end
function cc.listOf(t)
    local list = J.ArrayList.create()
    if type(t) == "table" then
        for i = 1, #t do list:add(to_java(t[i], 0)) end
    end
    return list
end
function cc.fld(o, key)
    if o == nil then npe() end
    return o[key]
end

local Item = J.class("cc.Item")
J.Item = Item
J.setup(Item, J.Object, {}, { kind = "class", name = "Item" })
function Item.toString(i) return "Item[name=" .. J.tostr(i.name) .. ", count=" .. J.tostr(i.count) .. "]" end

local Fluid = J.class("cc.Fluid")
J.Fluid = Fluid
J.setup(Fluid, J.Object, {}, { kind = "class", name = "Fluid" })
function Fluid.toString(f) return "Fluid[name=" .. J.tostr(f.name) .. ", amount=" .. J.tostr(f.amount) .. "]" end

local function count_of(v)
    if type(v) == "number" then return v end
    return 0
end
local function item_of(t, slot)
    if type(t) ~= "table" then return nil end
    return setmetatable({
        name = cc.str(t.name), count = count_of(t.count), slot = count_of(slot or t.slot), details = to_java(t, 0),
    }, Item)
end
function cc.ditem(d, slot) return item_of(peripheral.call(dev_name(d), "getItemDetail", slot), slot) end
function cc.ditems(d)
    local list = peripheral.call(dev_name(d), "list")
    local map = J.HashMap.init(setmetatable({}, J.HashMap))
    if type(list) == "table" then
        local slots = {}
        for slot in pairs(list) do
            if type(slot) == "number" then slots[#slots + 1] = slot end
        end
        table.sort(slots)
        for _, slot in ipairs(slots) do map:put(slot, item_of(list[slot], slot)) end
    end
    return map
end
function cc.dtanks(d)
    local tanks = peripheral.call(dev_name(d), "tanks")
    local list = J.ArrayList.create()
    if type(tanks) == "table" then
        for i = 1, #tanks do
            local t = tanks[i]
            if type(t) == "table" then
                list:add(setmetatable({ name = cc.str(t.name), amount = count_of(t.amount), details = to_java(t, 0) }, Fluid))
            end
        end
    end
    return list
end

local function int_of(v)
    if type(v) == "number" and v == v then return math.floor(v) end
    return 0
end
local function number_of(v)
    if type(v) == "number" then return v end
    return 0
end
local function long_of(v)
    if type(v) ~= "number" or v ~= v then return 0 end
    v = math.floor(v)
    if v > -9007199254740992 and v < 9007199254740992 then return v end
    return int64.fromdouble(v)
end
function cc.l2n(v)
    if type(v) == "table" then return int64.todouble(v) end
    return v
end
function cc.dint(d, method, ...) return int_of(peripheral.call(dev_name(d), method, ...)) end
function cc.dnumber(d, method, ...) return number_of(peripheral.call(dev_name(d), method, ...)) end
function cc.dlong(d, method, ...) return long_of(peripheral.call(dev_name(d), method, ...)) end
function cc.dnumbers(d, method, ...)
    local t = peripheral.call(dev_name(d), method, ...)
    local out, n = {}, 0
    if type(t) == "table" then
        n = #t
        for i = 1, n do out[i - 1] = number_of(t[i]) end
    end
    return J.arr("[D", out, n)
end
function cc.dboolMap(d, method, ...)
    local t = peripheral.call(dev_name(d), method, ...)
    local map = J.HashMap.init(setmetatable({}, J.HashMap))
    if type(t) == "table" then
        for k, v in pairs(t) do
            if type(k) == "string" then map:put(k, v and true or false) end
        end
    end
    return map
end
function cc.dcountPair(d, method, ...)
    local count, err = peripheral.call(dev_name(d), method, ...)
    return J.arr("[Ljava.lang.Object;", { [0] = int_of(count), cc.str(err) }, 2)
end

local function record(name, fields, doubles)
    local c = J.class("cc." .. name)
    J[name] = c
    J.setup(c, J.Object, {}, { kind = "class", name = name })
    function c.toString(r)
        local parts = {}
        for i, field in ipairs(fields) do
            local v = r[field]
            parts[i] = field .. "=" .. (doubles[field] and type(v) == "number" and J.dtostr(v) or J.tostr(v))
        end
        return name .. "[" .. table.concat(parts, ", ") .. "]"
    end
    return c
end
local Amplitude = record("Amplitude", { "re", "im" }, { re = true, im = true })
local CircuitResult = record("CircuitResult", { "measurements", "gates" }, {})
local Partner = record("Partner", { "x", "y", "z", "dimension" }, {})
local Particle = record("Particle", { "name", "px", "py", "pz", "energy" }, { px = true, py = true, pz = true, energy = true })
local Collision = record("Collision", { "energy", "kind", "product", "consumed", "particles" }, { energy = true })
local FieldTargets = record("FieldTargets", { "items", "mobs", "players" }, {})
local FieldEntity = record("FieldEntity", { "name", "type", "x", "y", "z", "distance" },
    { x = true, y = true, z = true, distance = true })

function cc.damplitudes(d)
    local t = peripheral.call(dev_name(d), "getAmplitudes")
    local list = J.ArrayList.create()
    if type(t) == "table" then
        for i = 1, #t do
            local a = t[i]
            if type(a) == "table" then list:add(setmetatable({ re = number_of(a.re), im = number_of(a.im) }, Amplitude)) end
        end
    end
    return list
end
function cc.drun(d, circuit)
    local r = peripheral.call(dev_name(d), "run", circuit)
    if type(r) ~= "table" then return nil end
    return setmetatable({ measurements = cc.listOf(r.measurements), gates = int_of(r.gates) }, CircuitResult)
end
function cc.dpartner(d)
    local t = peripheral.call(dev_name(d), "getPartner")
    if type(t) ~= "table" then return nil end
    return setmetatable({ x = int_of(t.x), y = int_of(t.y), z = int_of(t.z), dimension = cc.str(t.dimension) }, Partner)
end
function cc.ditemList(d, method, ...)
    local t = peripheral.call(dev_name(d), method, ...)
    local list = J.ArrayList.create()
    if type(t) == "table" then
        for i = 1, #t do
            local item = item_of(t[i])
            if item then list:add(item) end
        end
    end
    return list
end

local function collision_of(t)
    if type(t) ~= "table" then return nil end
    local particles = J.ArrayList.create()
    if type(t.particles) == "table" then
        for i = 1, #t.particles do
            local p = t.particles[i]
            if type(p) == "table" then
                particles:add(setmetatable({
                    name = cc.str(p.name), px = number_of(p.px), py = number_of(p.py), pz = number_of(p.pz),
                    energy = number_of(p.energy),
                }, Particle))
            end
        end
    end
    return setmetatable({
        energy = number_of(t.energy), kind = cc.str(t.kind), product = cc.str(t.product),
        consumed = t.consumed and true or false, particles = particles, details = to_java(t, 0),
    }, Collision)
end
cc.collisionOf = collision_of

function cc.dtargets(d)
    local t = peripheral.call(dev_name(d), "getTargets")
    if type(t) ~= "table" then return nil end
    return setmetatable({
        items = t.items and true or false, mobs = t.mobs and true or false, players = t.players and true or false,
    }, FieldTargets)
end
function cc.dentities(d)
    local t = peripheral.call(dev_name(d), "getEntities")
    local list = J.ArrayList.create()
    if type(t) == "table" then
        for i = 1, #t do
            local e = t[i]
            if type(e) == "table" then
                list:add(setmetatable({
                    name = cc.str(e.name), type = cc.str(e.type), x = number_of(e.x), y = number_of(e.y), z = number_of(e.z),
                    distance = number_of(e.distance),
                }, FieldEntity))
            end
        end
    end
    return list
end

local FuelRod = record("FuelRod", { "slot", "burnup" }, { burnup = true })
local GridDevice = record("GridDevice", { "name", "type" }, {})
local Recipe = record("Recipe", { "inputs", "output", "energy", "time" }, {})

local function list_of(t, make)
    local list = J.ArrayList.create()
    if type(t) == "table" then
        for i = 1, #t do
            local v = type(t[i]) == "table" and make(t[i]) or nil
            if v ~= nil then list:add(v) end
        end
    end
    return list
end

function cc.ditemOf(d, method, ...) return item_of(peripheral.call(dev_name(d), method, ...)) end
function cc.dfuelRods(d)
    return list_of(peripheral.call(dev_name(d), "getFuel"), function(r)
        return setmetatable({ slot = int_of(r.slot), burnup = number_of(r.burnup) }, FuelRod)
    end)
end
function cc.dgridDevices(d)
    return list_of(peripheral.call(dev_name(d), "getDevices"), function(e)
        return setmetatable({ name = cc.str(e.name), type = cc.str(e.type) }, GridDevice)
    end)
end
function cc.drecipe(d)
    local r = peripheral.call(dev_name(d), "getRecipe")
    if type(r) ~= "table" then return nil end
    return setmetatable({
        inputs = list_of(r.inputs, item_of), output = item_of(r.output), energy = long_of(r.energy), time = int_of(r.time),
    }, Recipe)
end

local function api_fn(api, method)
    local t = _G[api]
    local f = type(t) == "table" and t[method] or nil
    if type(f) ~= "function" then
        throw(J.LuaException, "No " .. api .. " API on this computer (" .. api .. "." .. method .. ")")
    end
    return f
end
function cc.api(api, method, ...) return (api_fn(api, method)(...)) end
function cc.apiAll(api, method, ...) return results(api_fn(api, method)(...)) end
function cc.apiInts(api, method, ...)
    local t = table.pack(api_fn(api, method)(...))
    local out = {}
    for i = 1, t.n do out[i - 1] = t[i] end
    return J.arr("[I", out, t.n)
end
function cc.cmdExec(command)
    local ok, lines = api_fn("commands", "exec")(command)
    return J.arr("[Ljava.lang.Object;", { [0] = ok and true or false, cc.stringArray(type(lines) == "table" and lines or {}) }, 2)
end

local Event = J.class("cc.Event")
J.Event = Event
J.setup(Event, J.Object, {}, { kind = "class", name = "Event" })
function Event.toString(e)
    local parts = { J.tostr(e.name) }
    local v = e.values
    for i = 0, v.n - 1 do parts[#parts + 1] = J.tostr(v[i]) end
    return "Event[" .. table.concat(parts, ", ") .. "]"
end

local function num(v)
    if type(v) == "number" then return v end
    return 0
end
local side_events = { monitor_resize = true, peripheral = true, peripheral_detach = true, disk = true, disk_eject = true,
    speaker_audio_empty = true, fusion_ignited = true, centrifuge_crash = true, }
local reason_events = { fusion_quench = true, field_failed = true, turbine_trip = true, reactor_alarm = true,
    reactor_scram = true, }
local mouse_events = { mouse_click = true, mouse_up = true, mouse_drag = true }

local function event_of(p)
    local name = p[1]
    local e = {
        name = name, values = results(unpack(p, 2, p.n)), key = 0, held = false, button = 0, x = 0, y = 0, direction = 0,
        id = 0, sender = 0, channel = 0, replyChannel = 0, success = false, fuel = 0, wearing = false, damage = 0, made = 0,
    }
    if name == "char" then
        e.ch = cc.str(p[2])
    elseif name == "key" then
        e.key, e.held = num(p[2]), p[3] and true or false
    elseif name == "key_up" then
        e.key = num(p[2])
    elseif name == "paste" then
        e.text = cc.str(p[2])
    elseif mouse_events[name] then
        e.button, e.x, e.y = num(p[2]), num(p[3]), num(p[4])
    elseif name == "mouse_scroll" then
        e.direction, e.x, e.y = num(p[2]), num(p[3]), num(p[4])
    elseif name == "monitor_touch" then
        e.side, e.x, e.y = cc.str(p[2]), num(p[3]), num(p[4])
    elseif side_events[name] then
        e.side = cc.str(p[2])
    elseif name == "timer" or name == "alarm" then
        e.id = num(p[2])
    elseif name == "rednet_message" then
        e.sender, e.message, e.protocol = num(p[2]), to_java(p[3], 0), cc.str(p[4])
    elseif name == "modem_message" then
        e.side, e.channel, e.replyChannel, e.message = cc.str(p[2]), num(p[3]), num(p[4]), to_java(p[5], 0)
        if type(p[6]) == "number" then e.distance = J.box_double(p[6]) end
    elseif name == "task_complete" then
        e.id, e.success = num(p[2]), p[3] and true or false
    elseif reason_events[name] then
        e.side, e.reason = cc.str(p[2]), cc.str(p[3])
    elseif name == "fusion_low_fuel" then
        e.side, e.fuel = cc.str(p[2]), long_of(p[3])
    elseif name == "quantum_message" then
        e.side, e.message = cc.str(p[2]), to_java(p[3], 0)
    elseif name == "collision" then
        e.side, e.result = cc.str(p[2]), collision_of(p[3])
    elseif name == "ar_viewer" then
        e.side, e.player, e.wearing = cc.str(p[2]), cc.str(p[3]), p[4] and true or false
    elseif name == "turbine_damaged" then
        e.side, e.damage = cc.str(p[2]), number_of(p[3])
    elseif name == "machine_done" then
        e.side, e.made, e.reason = cc.str(p[2]), int_of(p[3]), cc.str(p[4])
    end
    return setmetatable(e, Event)
end
cc.eventOf = event_of

function cc.pull(raw, filter)
    if raw then return event_of(table.pack(os.pullEventRaw(filter))) end
    return event_of(table.pack(os.pullEvent(filter)))
end

for _, name in ipairs({ "Lua", "Term", "Turtle", "Os", "Fs", "FileHandle", "Peripheral", "Redstone", "Rednet", "Colors",
    "Colours", "Keys", "Textutils", "Http", "Gps", "Settings", "Parallel", "Disk", "Shell", "Commands", "Pocket",
    "Clipboard", }) do
    if rawget(J, name) == nil then rawset(J, name, {}) end
end

return J
