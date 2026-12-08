-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The bridge between C# programs and the computer's Lua APIs (the CC
namespace): converting values both ways and wrapping Lua objects.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local CS = require "cc.internal.csharp.rt"
local int64 = require "cc.internal.managed.int64"

local type, setmetatable, getmetatable, pairs, select, tostring = type, setmetatable, getmetatable, pairs, select, tostring
local unpack = table.unpack

local cc = {}
CS.cc = cc

local function throw(msg) CS.fail(CS.LuaException, msg) end

local LuaObject = CS.class("CC.LuaObject")
CS.LuaObject = LuaObject
CS.setup(LuaObject, CS.Object, {}, { kind = "class", full = "CC.LuaObject" })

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
    if mt == nil then return v end
    if mt == LuaObject then return v.raw end
    local tag = mt.__boxtag
    if tag then
        if tag == "c" then return CS.chr(v.v) end
        if tag == "l" then return int64.todouble(v.v) end
        if tag == "U" then return int64.utodouble(v.v) end
        return v.v
    end
    if mt.__enumbox then return v.v end
    if mt.__name == "int64" then return int64.todouble(v) end
    if mt == CS.Decimal then return CS.Decimal.todouble(v) end
    if mt.__arr then
        local out = {}
        for i = 0, v.n - 1 do out[i + 1] = to_lua(v[i]) end
        return out
    end
    if mt == CS.Dictionary or mt == CS.SortedDictionary then
        local out = {}
        for _, kv in CS.iter(v) do
            local k = to_lua(kv.Key)
            if k ~= nil then out[k] = to_lua(kv.Value) end
        end
        return out
    end
    if mt == CS.List or mt == CS.HashSet or mt == CS.Queue or mt == CS.Stack or mt == CS.LinkedList or mt == CS.SortedSet then
        local out, n = {}, 0
        for _, x in CS.iter(v) do
            n = n + 1
            out[n] = to_lua(x)
        end
        return out
    end
    if mt == CS.ValueTuple then
        local out = {}
        for i = 1, v.n do out[i] = to_lua(v[i]) end
        return out
    end
    return v
end
cc.toLua = to_lua

local function to_net(v, depth)
    local t = type(v)
    if t == "number" then
        if v % 1 == 0 and v >= -2147483648 and v <= 2147483647 then return v end
        return CS.box(v, "d")
    end
    if t ~= "table" then return v end
    if getmetatable(v) ~= nil then return v end
    depth = (depth or 0) + 1
    if depth > 32 then return wrap(v) end
    for _, x in pairs(v) do
        if type(x) == "function" then return wrap(v) end
    end
    if is_array(v) then
        local list = CS.List.init(CS.alloc(CS.List, "System.Collections.Generic.List`1[System.Object]"))
        for i = 1, #v do list:Add(to_net(v[i], depth)) end
        return list
    end
    local map = CS.Dictionary.init(CS.alloc(CS.Dictionary, "System.Collections.Generic.Dictionary`2[System.Object,System.Object]"))
    for k, x in pairs(v) do map:set_Item(to_net(k, depth), to_net(x, depth)) end
    return map
end
cc.toNet = function(v) return to_net(v, 0) end

local function args_of(arr)
    if arr == nil then return 0, {} end
    local out = {}
    for i = 0, arr.n - 1 do out[i + 1] = to_lua(arr[i]) end
    return arr.n, out
end

local function results(...)
    local n = select("#", ...)
    local t = { n = n }
    for i = 1, n do t[i - 1] = to_net(select(i, ...), 0) end
    return setmetatable(t, CS.arrayMt("System.Object[]"))
end
cc.pack = results

local function callable(f)
    return type(f) == "function" or type(f) == "table" and getmetatable(f) ~= nil and getmetatable(f).__call ~= nil
end

local function call_raw(f, arr)
    local n, args = args_of(arr)
    if n == 0 then return f() end
    return f(unpack(args, 1, n))
end

function cc.call(obj, name, args)
    local f = obj.raw[name]
    if not callable(f) then throw("No such method: " .. tostring(name)) end
    return results(call_raw(f, args))
end
function cc.call1(obj, name, args)
    local f = obj.raw[name]
    if not callable(f) then throw("No such method: " .. tostring(name)) end
    return to_net(call_raw(f, args), 0)
end
function cc.get(obj, key) return to_net(obj.raw[key], 0) end
function cc.set(obj, key, v) obj.raw[key] = to_lua(v) end
function cc.has(obj, key) return obj.raw[key] ~= nil end
function cc.keys(obj)
    local t, n = {}, 0
    for k in pairs(obj.raw) do
        t[n] = tostring(k)
        n = n + 1
    end
    t.n = n
    return setmetatable(t, CS.arrayMt("System.String[]"))
end
function cc.objToString(obj) return "CC.LuaObject" end
function cc.wrapObject(t)
    if t == nil then return nil end
    return wrap(t)
end
function cc.wrapAll(...)
    local n = select("#", ...)
    local t = { n = n }
    for i = 1, n do t[i - 1] = wrap((select(i, ...))) end
    return setmetatable(t, CS.arrayMt("CC.LuaObject[]"))
end

local function global_path(name)
    local v = _G
    for part in name:gmatch("[^.]+") do
        if type(v) ~= "table" then return nil end
        v = v[part]
    end
    return v
end
function cc.global(name) return to_net(global_path(name), 0) end
function cc.globalObject(name)
    local v = global_path(name)
    if v == nil then return nil end
    return wrap(v)
end
function cc.callGlobal(name, args)
    local f = global_path(name)
    if not callable(f) then throw("No such function: " .. name) end
    return results(call_raw(f, args))
end
function cc.callGlobal1(name, args)
    local f = global_path(name)
    if not callable(f) then throw("No such function: " .. name) end
    return to_net(call_raw(f, args), 0)
end
function cc.callPeripheral(side, method, args)
    local n, a = args_of(args)
    return results(peripheral.call(side, method, unpack(a, 1, n)))
end

function cc.pair(a, b) return CS.tuple(a, b) end
function cc.fuel(v)
    if v == "unlimited" then return 2147483647 end
    return v
end
function cc.epoch(locale)
    return os.epoch(locale)
end
function cc.stringArray(t)
    t = t or {}
    local out = { n = #t }
    for i = 1, #t do out[i - 1] = tostring(t[i]) end
    return setmetatable(out, CS.arrayMt("System.String[]"))
end
function cc.queueEvent(name, args)
    local n, a = args_of(args)
    os.queueEvent(name, unpack(a, 1, n))
end
function cc.run(path, args)
    local n, a = args_of(args)
    return shell.run(path, unpack(a, 1, n))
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
    return setmetatable({ n = 3, [0] = x, y, z }, CS.arrayMt("System.Double[]"))
end
function cc.parallel(name, tasks)
    local fns = {}
    for i = 0, tasks.n - 1 do
        local task = tasks[i]
        fns[i + 1] = function() task() end
    end
    local r = parallel[name](unpack(fns, 1, tasks.n))
    if name == "waitForAny" then return (r or 1) - 1 end
end
function cc.readAll(path)
    local h, err = fs.open(path, "r")
    if not h then CS.fail(CS.IOException, err or path) end
    local s = h.readAll() or ""
    h.close()
    return s
end
function cc.writeAll(path, text, mode)
    local h, err = fs.open(path, mode)
    if not h then CS.fail(CS.IOException, err or path) end
    h.write(text or "")
    h.close()
end
function cc.httpGet(url)
    local h, err = http.get(url)
    if not h then CS.fail(CS.IOException, err or url) end
    local s = h.readAll() or ""
    h.close()
    return s
end
function cc.httpPost(url, body)
    local h, err = http.post(url, body)
    if not h then CS.fail(CS.IOException, err or url) end
    local s = h.readAll() or ""
    h.close()
    return s
end

local function name_hash(s)
    local h = 0
    for i = 1, #s do h = (h * 31 + s:byte(i)) % 2147483647 end
    return h
end

local Device = CS.class("CC.Device")
CS.Device = Device
CS.setup(Device, CS.Object, {}, { kind = "class", full = "CC.Device", abstract = true })
function Device.ToString(d) return d.__simple .. "(" .. tostring(d["$n"]) .. ")" end
function Device.Equals(a, b)
    return type(b) == "table" and getmetatable(b) == getmetatable(a) and b["$n"] == a["$n"]
end
function Device.GetHashCode(d) return name_hash(tostring(d["$n"])) end

local TerminalDevice = CS.class("CC.TerminalDevice")
CS.TerminalDevice = TerminalDevice
CS.setup(TerminalDevice, Device, {}, { kind = "class", full = "CC.TerminalDevice", abstract = true })

for _, name in ipairs({ "Monitor", "Holoprojector", "Printer", "Speaker", "DiskDrive", "Modem", "RedstoneRelay", "Computer",
    "CommandBlock", "QuantumRelay", "Workbench", "Inventory", "FluidStorage", "EnergyStorage", "SolarPanel", "Capacitor",
    "FusionReactor", "QuantumProcessor", "QuantumLink", "ParticleCollider", "FieldGenerator", "ArController", "Boiler",
    "SteamTurbine", "WindTurbine", "HydroTurbine", "FissionReactor", "Rtg", "BatteryBank", "GridInterface", "Lamp",
    "Machine", }) do
    local c = CS.class("CC." .. name)
    CS[name] = c
    CS.setup(c, (name == "Monitor" or name == "Holoprojector") and TerminalDevice or Device, {}, { kind = "class", full = "CC." .. name })
end

local Machine = CS.Machine
local Centrifuge = CS.class("CC.Centrifuge")
CS.Centrifuge = Centrifuge
CS.setup(Centrifuge, Machine, {}, { kind = "class", full = "CC.Centrifuge" })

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
    out.n = n
    return setmetatable(out, CS.arrayMt(tag))
end
function cc.dwrap(c, name, ...)
    if name == nil or not has_type(name, { ... }) then return nil end
    return device(c, name)
end

local function dev_name(d)
    if d == nil then CS.npe() end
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
    return CS.tuple(a, b)
end
function cc.dokPair(d, method, ...)
    local ok, err = peripheral.call(dev_name(d), method, ...)
    return CS.tuple(ok and true or false, cc.str(err))
end
function cc.dcall(d, method, args)
    local name = dev_name(d)
    local n, a = args_of(args)
    return results(peripheral.call(name, method, unpack(a, 1, n)))
end
function cc.dcall1(d, method, args)
    local name = dev_name(d)
    local n, a = args_of(args)
    return to_net(peripheral.call(name, method, unpack(a, 1, n)), 0)
end
function cc.dremote(d, remote, method, args)
    local name = dev_name(d)
    local n, a = args_of(args)
    return results(peripheral.call(name, "callRemote", remote, method, unpack(a, 1, n)))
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

function cc.ok(v) return v and true or false end
function cc.str(v)
    if type(v) == "string" then return v end
    return nil
end
function cc.stringArrayOrNull(t)
    if type(t) ~= "table" then return nil end
    return cc.stringArray(t)
end
function cc.fld(o, key)
    if o == nil then CS.npe() end
    return o[key]
end

local function new_list(name)
    return CS.List.init(CS.alloc(CS.List, "System.Collections.Generic.List`1[" .. name .. "]"))
end
local function new_dict(name)
    return CS.Dictionary.init(CS.alloc(CS.Dictionary, "System.Collections.Generic.Dictionary`2[" .. name .. "]"))
end
function cc.listOf(t)
    local list = new_list("System.Object")
    if type(t) == "table" then
        for i = 1, #t do list:Add(to_net(t[i], 0)) end
    end
    return list
end
function cc.mapOf(t)
    local map = new_dict("System.String,System.Object")
    if type(t) == "table" then
        for k, v in pairs(t) do map:set_Item(to_net(k, 0), to_net(v, 0)) end
    end
    return map
end

local Item = CS.class("CC.Item")
CS.Item = Item
CS.setup(Item, CS.Object, {}, { kind = "class", full = "CC.Item" })
function Item.ToString(i) return "Item { Name = " .. CS.str(i.name) .. ", Count = " .. CS.str(i.count) .. " }" end
cc.itemString = function(i) return CS.ToString(i) end

local Fluid = CS.class("CC.Fluid")
CS.Fluid = Fluid
CS.setup(Fluid, CS.Object, {}, { kind = "class", full = "CC.Fluid" })
function Fluid.ToString(f) return "Fluid { Name = " .. CS.str(f.name) .. ", Amount = " .. CS.str(f.amount) .. " }" end
cc.fluidString = function(f) return CS.ToString(f) end

local function count_of(v)
    if type(v) == "number" then return v end
    return 0
end
local function item_of(t, slot)
    if type(t) ~= "table" then return nil end
    return setmetatable({
        name = cc.str(t.name), count = count_of(t.count), slot = count_of(slot or t.slot), details = cc.mapOf(t),
    }, Item)
end
function cc.ditem(d, slot) return item_of(peripheral.call(dev_name(d), "getItemDetail", slot), slot) end
function cc.ditems(d)
    local list = peripheral.call(dev_name(d), "list")
    local map = new_dict("System.Int32,CC.Item")
    if type(list) == "table" then
        local slots = {}
        for slot in pairs(list) do
            if type(slot) == "number" then slots[#slots + 1] = slot end
        end
        table.sort(slots)
        for _, slot in ipairs(slots) do map:set_Item(slot, item_of(list[slot], slot)) end
    end
    return map
end
function cc.dtanks(d)
    local tanks = peripheral.call(dev_name(d), "tanks")
    local list = new_list("CC.Fluid")
    if type(tanks) == "table" then
        for i = 1, #tanks do
            local t = tanks[i]
            if type(t) == "table" then
                list:Add(setmetatable({ name = cc.str(t.name), amount = count_of(t.amount), details = cc.mapOf(t) }, Fluid))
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
    local out = { n = 0 }
    if type(t) == "table" then
        out.n = #t
        for i = 1, out.n do out[i - 1] = number_of(t[i]) end
    end
    return setmetatable(out, CS.arrayMt("System.Double[]"))
end
function cc.dboolMap(d, method, ...)
    local t = peripheral.call(dev_name(d), method, ...)
    local map = new_dict("System.String,System.Boolean")
    if type(t) == "table" then
        for k, v in pairs(t) do
            if type(k) == "string" then map:set_Item(k, v and true or false) end
        end
    end
    return map
end
function cc.dcountPair(d, method, ...)
    local count, err = peripheral.call(dev_name(d), method, ...)
    return CS.tuple(int_of(count), cc.str(err))
end

local function record(name, fields)
    local c = CS.class("CC." .. name)
    CS[name] = c
    CS.setup(c, CS.Object, {}, { kind = "class", full = "CC." .. name })
    function c.ToString(r)
        local parts = {}
        for i, field in ipairs(fields) do parts[i] = field[2] .. " = " .. CS.str(r[field[1]]) end
        return name .. " { " .. table.concat(parts, ", ") .. " }"
    end
    return c
end
local Amplitude = record("Amplitude", { { "re", "Re" }, { "im", "Im" } })
local CircuitResult = record("CircuitResult", { { "measurements", "Measurements" }, { "gates", "Gates" } })
local Partner = record("Partner", { { "x", "X" }, { "y", "Y" }, { "z", "Z" }, { "dimension", "Dimension" } })
local Particle = record("Particle", {
    { "name", "Name" }, { "px", "Px" }, { "py", "Py" }, { "pz", "Pz" }, { "energy", "Energy" },
})
local Collision = record("Collision", {
    { "energy", "Energy" }, { "kind", "Kind" }, { "product", "Product" }, { "consumed", "Consumed" },
    { "particles", "Particles" },
})
local FieldTargets = record("FieldTargets", { { "items", "Items" }, { "mobs", "Mobs" }, { "players", "Players" } })
local FieldEntity = record("FieldEntity", {
    { "name", "Name" }, { "type", "Type" }, { "x", "X" }, { "y", "Y" }, { "z", "Z" }, { "distance", "Distance" },
})

function cc.damplitudes(d)
    local t = peripheral.call(dev_name(d), "getAmplitudes")
    local list = new_list("CC.Amplitude")
    if type(t) == "table" then
        for i = 1, #t do
            local a = t[i]
            if type(a) == "table" then list:Add(setmetatable({ re = number_of(a.re), im = number_of(a.im) }, Amplitude)) end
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
    local list = new_list("CC.Item")
    if type(t) == "table" then
        for i = 1, #t do
            local item = item_of(t[i])
            if item then list:Add(item) end
        end
    end
    return list
end

local function collision_of(t)
    if type(t) ~= "table" then return nil end
    local particles = new_list("CC.Particle")
    if type(t.particles) == "table" then
        for i = 1, #t.particles do
            local p = t.particles[i]
            if type(p) == "table" then
                particles:Add(setmetatable({
                    name = cc.str(p.name), px = number_of(p.px), py = number_of(p.py), pz = number_of(p.pz),
                    energy = number_of(p.energy),
                }, Particle))
            end
        end
    end
    return setmetatable({
        energy = number_of(t.energy), kind = cc.str(t.kind), product = cc.str(t.product),
        consumed = t.consumed and true or false, particles = particles, details = cc.mapOf(t),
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
    local list = new_list("CC.FieldEntity")
    if type(t) == "table" then
        for i = 1, #t do
            local e = t[i]
            if type(e) == "table" then
                list:Add(setmetatable({
                    name = cc.str(e.name), type = cc.str(e.type), x = number_of(e.x), y = number_of(e.y), z = number_of(e.z),
                    distance = number_of(e.distance),
                }, FieldEntity))
            end
        end
    end
    return list
end

local FuelRod = record("FuelRod", { { "slot", "Slot" }, { "burnup", "Burnup" } })
local GridDevice = record("GridDevice", { { "name", "Name" }, { "type", "Type" } })
local Recipe = record("Recipe", { { "inputs", "Inputs" }, { "output", "Output" }, { "energy", "Energy" }, { "time", "Time" } })

local function list_of(t, name, make)
    local list = new_list(name)
    if type(t) == "table" then
        for i = 1, #t do
            local v = type(t[i]) == "table" and make(t[i]) or nil
            if v ~= nil then list:Add(v) end
        end
    end
    return list
end

function cc.ditemOf(d, method, ...) return item_of(peripheral.call(dev_name(d), method, ...)) end
function cc.dfuelRods(d)
    return list_of(peripheral.call(dev_name(d), "getFuel"), "CC.FuelRod", function(r)
        return setmetatable({ slot = int_of(r.slot), burnup = number_of(r.burnup) }, FuelRod)
    end)
end
function cc.dgridDevices(d)
    return list_of(peripheral.call(dev_name(d), "getDevices"), "CC.GridDevice", function(e)
        return setmetatable({ name = cc.str(e.name), type = cc.str(e.type) }, GridDevice)
    end)
end
function cc.drecipe(d)
    local r = peripheral.call(dev_name(d), "getRecipe")
    if type(r) ~= "table" then return nil end
    return setmetatable({
        inputs = list_of(r.inputs, "CC.Item", item_of), output = item_of(r.output), energy = long_of(r.energy),
        time = int_of(r.time),
    }, Recipe)
end

local function api_fn(api, method)
    local t = _G[api]
    local f = type(t) == "table" and t[method] or nil
    if type(f) ~= "function" then throw("No " .. api .. " API on this computer (" .. api .. "." .. method .. ")") end
    return f
end
function cc.api(api, method, ...) return (api_fn(api, method)(...)) end
function cc.apiOk(api, method, ...)
    local ok, err = api_fn(api, method)(...)
    return CS.tuple(ok and true or false, cc.str(err))
end
function cc.apiTriple(api, method, ...)
    local x, y, z = api_fn(api, method)(...)
    return CS.tuple(x, y, z)
end
function cc.cmdExec(command)
    local ok, lines = api_fn("commands", "exec")(command)
    return CS.tuple(ok and true or false, cc.stringArray(type(lines) == "table" and lines or {}))
end

local Event = CS.class("CC.Event")
CS.Event = Event
CS.setup(Event, CS.Object, {}, { kind = "class", full = "CC.Event" })
function Event.ToString(e)
    local parts = { CS.str(e.name) }
    local v = e.values
    for i = 0, v.n - 1 do parts[#parts + 1] = CS.str(v[i]) end
    return "Event(" .. table.concat(parts, ", ") .. ")"
end
cc.eventString = function(e) return CS.ToString(e) end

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
        e.sender, e.message, e.protocol = num(p[2]), to_net(p[3], 0), cc.str(p[4])
    elseif name == "modem_message" then
        e.side, e.channel, e.replyChannel, e.message = cc.str(p[2]), num(p[3]), num(p[4]), to_net(p[5], 0)
        if type(p[6]) == "number" then e.distance = p[6] end
    elseif name == "task_complete" then
        e.id, e.success = num(p[2]), p[3] and true or false
    elseif reason_events[name] then
        e.side, e.reason = cc.str(p[2]), cc.str(p[3])
    elseif name == "fusion_low_fuel" then
        e.side, e.fuel = cc.str(p[2]), long_of(p[3])
    elseif name == "quantum_message" then
        e.side, e.message = cc.str(p[2]), to_net(p[3], 0)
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

for _, name in ipairs({ "Lua", "Term", "Turtle", "Os", "Fs", "Peripheral", "Redstone", "Rednet", "Colors", "Colours",
    "Keys", "Textutils", "Http", "Gps", "Settings", "Disk", "Shell", "Commands", "Pocket", "Clipboard", }) do
    if rawget(CS, name) == nil then rawset(CS, name, {}) end
end

return CS
