-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Devices and events for Ruby programs: a class for each kind of peripheral
(Monitor, Printer, Inventory and the rest) with find, find_all and wrap, and a
typed Event with Event.pull and Kernel#pull_event.

The classes are made the first time a program names one of them, and only
when the program has no constant of that name itself. Os.pull_event is left as
it is.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, rawget, select, pairs, ipairs, tostring = type, getmetatable, setmetatable, rawget, select, pairs, ipairs, tostring
    local floor = math.floor
    local sgsub, slower, supper, ssub = string.gsub, string.lower, string.upper, string.sub
    local tpack, tunpack, tconcat, tsort = table.pack, table.unpack, table.concat, table.sort

    local defm, defs, argn = R.defm, R.defsm, R.argn
    local str, arr, to_lua, from_lua = R.str, R.arr_of, R.to_lua, R.from_lua

    local function snake(name)
        local s = sgsub(name, "(%u+)(%u%l)", "%1_%2")
        s = sgsub(s, "(%l)(%u)", "%1_%2")
        s = sgsub(s, "(%d)(%u)", "%1_%2")
        return slower(s)
    end

    local function camel(name)
        return (sgsub(name, "_(%w)", function(c) return supper(c) end))
    end

    local function count_of(n) return n < 0 and -n or n end

    local function peripheral_api() return R.env_global("peripheral") end

    local function arg_to_lua(x)
        if type(x) == "table" and getmetatable(x) and rawget(x, "#dev") ~= nil then return rawget(x, "#dev") end
        return to_lua(x, 0)
    end

    local function text_to_lua(x)
        if R.is_string(x) then return to_lua(x, 0) end
        return R.tos(x)
    end

    local function sorted_keys(t)
        local keys = {}
        for k in pairs(t) do keys[#keys + 1] = k end
        tsort(keys, function(a, b)
            local ta, tb = type(a), type(b)
            if ta ~= tb then return ta < tb end
            if ta == "number" or ta == "string" then return a < b end
            return tostring(a) < tostring(b)
        end)
        return keys
    end

    local function hash_of(t)
        local h = R.hash_new()
        for _, k in ipairs(sorted_keys(t)) do
            R.hash_set(h, type(k) == "string" and str(k) or k, from_lua(t[k]))
        end
        return h
    end

    local function dev_call(self, method, count, ...)
        local args = {}
        for i = 1, count do args[i] = arg_to_lua((select(i, ...))) end
        return tpack(peripheral_api().call(rawget(self, "#dev"), method, tunpack(args, 1, count)))
    end

    local function all_results(r)
        if r.n == 0 then return nil end
        if r.n == 1 then return from_lua(r[1]) end
        local out = {}
        for i = 1, r.n do out[i] = from_lua(r[i]) end
        return arr(out, r.n)
    end

    local function record_key(t, name)
        if t[name] ~= nil then return name end
        local c = camel(name)
        if t[c] ~= nil then return c end
        return nil
    end

    local function record_fields(cls)
        local c = cls
        while c do
            local fields = rawget(c, "#fields")
            if fields then return fields end
            c = c["#super"]
        end
        return nil
    end

    local function make_record(cls)
        defm(cls, "[]", function(self, _, n, key)
            if n ~= 1 then argn(n, 1, 1) end
            local t = rawget(self, "#t")
            local k = type(key) == "number" and key or R.sym_name(key)
            local lk = type(k) == "string" and record_key(t, k) or k
            return from_lua(t[lk])
        end)
        defm(cls, "to_h", function(self) return hash_of(rawget(self, "#t")) end)
        defm(cls, "method_missing", function(self, _, n, name)
            local t = rawget(self, "#t")
            local key = record_key(t, name)
            if key == nil or count_of(n) ~= 1 then
                R.raise_name(R.NoMethodError, "undefined method '" .. name .. "' for " .. R.describe(self), self, name)
            end
            return from_lua(t[key])
        end, "private")
        defm(cls, "respond_to_missing?", function(self, _, _, name)
            return record_key(rawget(self, "#t"), R.sym_name(name)) ~= nil
        end, "private")
        defm(cls, "==", function(self, _, _, other)
            if type(other) ~= "table" or getmetatable(other) ~= getmetatable(self) then return false end
            return R.eq(hash_of(rawget(self, "#t")), hash_of(rawget(other, "#t")))
        end)
        defm(cls, "inspect", function(self)
            local t = rawget(self, "#t")
            local real = R.real_class(self)
            local fields = record_fields(real)
            local parts = {}
            if fields then
                for i = 1, #fields do parts[i] = fields[i] .. "=" .. R.inspect(R.send(self, fields[i])) end
            else
                for _, k in ipairs(sorted_keys(t)) do parts[#parts + 1] = tostring(k) .. "=" .. R.inspect(from_lua(t[k])) end
            end
            return str("#<" .. R.module_name(real) .. " " .. tconcat(parts, " ") .. ">")
        end)
        defm(cls, "to_s", cls["#m"].inspect)
    end

    local function new_record(cls, t)
        return setmetatable({ ["#t"] = t }, R.instance_mt(cls))
    end

    local function float_of(v)
        if type(v) == "number" then return R.float(v) end
        return from_lua(v)
    end

    local Record, Item, Fluid, Amplitude, Particle, Collision, FuelRod, Recipe

    local function record_class(base, name, fields, convert)
        local cls = R.new_class(base, name)
        cls["#fields"] = fields
        for _, field in ipairs(fields) do
            local conv = convert and convert[field] or from_lua
            defm(cls, field, function(self) return conv(rawget(self, "#t")[field]) end)
        end
        return cls
    end

    local function records_of(t, cls)
        if type(t) ~= "table" then return arr({}, 0) end
        local out = {}
        for i = 1, #t do
            if type(t[i]) == "table" then out[#out + 1] = new_record(cls, t[i]) end
        end
        return arr(out, #out)
    end

    local function build_records(Device)
        Record = R.new_class(R.Object, "Device::Record")
        R.set_const(Device, "Record", Record)
        make_record(Record)
        local function or_zero(v) return from_lua(v or 0) end
        local function float_or_zero(v) return R.float(type(v) == "number" and v or 0) end
        Item = record_class(Record, "Inventory::Item", { "name", "count" }, { count = or_zero })
        Fluid = record_class(Record, "FluidStorage::Fluid", { "name", "amount" }, { amount = or_zero })
        Amplitude = record_class(Record, "QuantumProcessor::Amplitude", { "re", "im" }, {
            re = float_or_zero, im = float_or_zero,
        })
        local function pair_of(self) return arr({ R.send(self, "re"), R.send(self, "im") }, 2) end
        defm(Amplitude, "to_a", pair_of)
        defm(Amplitude, "to_ary", pair_of)
        Particle = record_class(Record, "ParticleCollider::Particle", { "name", "px", "py", "pz", "energy" }, {
            px = float_of, py = float_of, pz = float_of, energy = float_of,
        })
        local collision_fields = { "energy", "kind", "product", "consumed", "particles" }
        Collision = record_class(Record, "ParticleCollider::Collision", collision_fields, {
            energy = float_of,
            consumed = function(v) return v == true end,
            particles = function(v) return records_of(v, Particle) end,
        })
        FuelRod = record_class(Record, "FissionReactor::FuelRod", { "slot", "burnup" }, { burnup = float_or_zero })
        Recipe = record_class(Record, "Machine::Recipe", { "inputs", "output", "energy", "time" }, {
            inputs = function(v) return records_of(v, Item) end,
            output = function(v)
                if type(v) ~= "table" then return nil end
                return new_record(Item, v)
            end,
        })
    end

    local SHAPES = {
        none = function() return nil end,
        one = function(r) return from_lua(r[1]) end,
        all = all_results,
        bool = function(r) return r[1] == true end,
        float = function(r)
            if type(r[1]) == "number" then return R.float(r[1]) end
            return from_lua(r[1])
        end,
        pair = function(r) return arr({ from_lua(r[1]), from_lua(r[2]) }, 2) end,
        rgb = function(r)
            if r.n < 3 then return from_lua(r[1]) end
            local function byte(v) return floor(v * 255 + 0.5) end
            return byte(r[1]) * 65536 + byte(r[2]) * 256 + byte(r[3])
        end,
        title = function(r)
            if type(r[1]) == "string" then return str(r[1]) end
            return nil
        end,
        list = function(r)
            if type(r[1]) ~= "table" then return arr({}, 0) end
            return from_lua(r[1])
        end,
        map = function(r)
            if type(r[1]) ~= "table" then return R.hash_new() end
            return hash_of(r[1])
        end,
        items = function(r)
            local h = R.hash_new()
            if type(r[1]) ~= "table" then return h end
            for _, slot in ipairs(sorted_keys(r[1])) do R.hash_set(h, slot, new_record(Item, r[1][slot])) end
            return h
        end,
        item = function(r)
            if type(r[1]) ~= "table" then return nil end
            return new_record(Item, r[1])
        end,
        tanks = function(r)
            local t = r[1]
            if type(t) ~= "table" then return arr({}, 0) end
            local last = 0
            for k in pairs(t) do if type(k) == "number" and k > last then last = k end end
            local out = {}
            for i = 1, last do
                if type(t[i]) == "table" then out[i] = new_record(Fluid, t[i]) end
            end
            return arr(out, last)
        end,
        record = function(r)
            if type(r[1]) ~= "table" then return nil end
            return new_record(Record, r[1])
        end,
        records = function(r) return records_of(r[1], Record) end,
        item_list = function(r) return records_of(r[1], Item) end,
        amplitudes = function(r) return records_of(r[1], Amplitude) end,
        floats = function(r)
            local t = r[1]
            if type(t) ~= "table" then return arr({}, 0) end
            local out = {}
            for i = 1, #t do out[i] = float_of(t[i]) end
            return arr(out, #t)
        end,
        collision = function(r)
            if type(r[1]) ~= "table" then return nil end
            return new_record(Collision, r[1])
        end,
        fuel_rods = function(r) return records_of(r[1], FuelRod) end,
        recipe = function(r)
            if type(r[1]) ~= "table" then return nil end
            return new_record(Recipe, r[1])
        end,
    }

    local TERMINAL = {
        { "write", "none", text = true }, { "clear", "none" }, { "clearLine", "none" }, { "scroll", "none" },
        { "setCursorPos", "none" }, { "getCursorPos", "all" }, { "setCursorBlink", "none" },
        { "getCursorBlink", "bool" }, { "getSize", "all" },
        { "setTextColour", "none" }, { "setTextColor", "none", lua = "setTextColour" },
        { "getTextColour", "one" }, { "getTextColor", "one", lua = "getTextColour" },
        { "setBackgroundColour", "none" }, { "setBackgroundColor", "none", lua = "setBackgroundColour" },
        { "getBackgroundColour", "one" }, { "getBackgroundColor", "one", lua = "getBackgroundColour" },
        { "isColour", "bool" }, { "isColor", "bool", lua = "isColour" }, { "blit", "none" },
        { "setPaletteColour", "none" }, { "setPaletteColor", "none", lua = "setPaletteColour" },
        { "getPaletteColour", "rgb" }, { "getPaletteColor", "rgb", lua = "getPaletteColour" },
    }

    local CLASSES = {
        { "Monitor", "Terminal", { "monitor" }, { { "setTextScale", "none" }, { "getTextScale", "float" } } },
        { "Holoprojector", "Terminal", { "holoprojector" }, {
            { "setSize", "none" }, { "setScale", "none" }, { "getScale", "float" }, { "setOpacity", "none" },
            { "getOpacity", "float" },
        }, },
        { "Printer", "Device", { "printer" }, {
            { "newPage", "bool" }, { "endPage", "bool" }, { "write", "none", text = true }, { "setCursorPos", "none" },
            { "getCursorPos", "all" }, { "getPageSize", "all" }, { "setPageTitle", "none" }, { "getInkLevel", "one" },
            { "getPaperLevel", "one" },
        }, },
        { "Speaker", "Device", { "speaker" }, {
            { "playNote", "bool" }, { "playSound", "bool" }, { "playAudio", "bool" }, { "stop", "none" },
        }, },
        { "DiskDrive", "Device", { "drive" }, {
            { "isDiskPresent", "bool" }, { "getDiskLabel", "one" }, { "setDiskLabel", "none" }, { "hasData", "bool" },
            { "getMountPath", "one" }, { "hasAudio", "bool" }, { "getAudioTitle", "title" }, { "playAudio", "none" },
            { "stopAudio", "none" }, { "ejectDisk", "none" }, { "getDiskID", "one" },
        }, },
        { "Modem", "Device", { "modem" }, {
            { "open", "none" }, { "isOpen", "bool" }, { "close", "none" }, { "closeAll", "none" },
            { "transmit", "none" }, { "isWireless", "bool" }, { "getNamesRemote", "list" },
            { "isPresentRemote", "bool" }, { "getTypeRemote", "one" }, { "hasTypeRemote", "bool" },
            { "getMethodsRemote", "one" }, { "callRemote", "all" }, { "getNameLocal", "one" },
        }, },
        { "RedstoneRelay", "Device", { "redstone_relay" }, {
            { "setOutput", "none" }, { "getOutput", "bool" }, { "getInput", "bool" }, { "setAnalogOutput", "none" },
            { "getAnalogOutput", "one" }, { "getAnalogInput", "one" }, { "setBundledOutput", "none" },
            { "getBundledOutput", "one" }, { "getBundledInput", "one" }, { "testBundledInput", "bool" },
        }, },
        { "Computer", "Device", { "computer", "turtle" }, {
            { "turnOn", "none" }, { "shutdown", "none" }, { "reboot", "none" }, { "getID", "one" }, { "isOn", "bool" },
            { "getLabel", "one" },
        }, },
        { "CommandBlock", "Device", { "command" }, {
            { "getCommand", "one" }, { "setCommand", "none" }, { "runCommand", "pair" },
        }, },
        { "QuantumRelay", "Device", { "quantum_relay" }, {
            { "isEnabled", "bool" }, { "setEnabled", "none" }, { "getStats", "map" },
        }, },
        { "Workbench", "Device", { "workbench" }, { { "craft", "pair" } } },
        { "Inventory", "Device", { "inventory" }, {
            { "size", "one" }, { "list", "items" }, { "getItemDetail", "item" }, { "getItemLimit", "one" },
            { "pushItems", "one" }, { "pullItems", "one" },
        }, },
        { "FluidStorage", "Device", { "fluid_storage" }, {
            { "tanks", "tanks" }, { "pushFluid", "one" }, { "pullFluid", "one" },
        }, },
        { "EnergyStorage", "Device", { "energy_storage" }, {
            { "getEnergy", "one" }, { "getEnergyCapacity", "one" },
        }, },

        { "SolarPanel", "Device", { "solar_panel" }, {
            { "getOutput", "one" }, { "getLight", "one" }, { "canSeeSky", "bool" }, { "getEnergy", "one" },
            { "getEnergyCapacity", "one" },
        }, },
        { "Capacitor", "Device", { "capacitor" }, {
            { "getEnergy", "one" }, { "getEnergyCapacity", "one" }, { "getFill", "float" }, { "getInputRate", "one" },
            { "getOutputRate", "one" }, { "setOutput", "none" }, { "getOutput", "bool" }, { "getOutputs", "map" },
        }, },
        { "FusionReactor", "Device", { "fusion_reactor" }, {
            { "ignite", "pair" }, { "scram", "none" }, { "isIgnited", "bool" }, { "getTemperature", "float" },
            { "getDensity", "float" }, { "getFieldStrength", "float" }, { "getFieldTarget", "float" },
            { "setFieldStrength", "none" }, { "getRequiredField", "float" }, { "getStability", "float" },
            { "getHeating", "float" }, { "setHeating", "none" }, { "getInjectionRate", "float" },
            { "setInjectionRate", "none" }, { "getReactionRate", "float" }, { "getPowerOutput", "float" },
            { "getNetOutput", "float" }, { "getEnergy", "one" }, { "getEnergyCapacity", "one" }, { "getFuel", "one" },
            { "getCoils", "one" },
        }, },
        { "QuantumProcessor", "Device", { "quantum_processor" }, {
            { "reset", "none" }, { "getQubits", "one" }, { "h", "none" }, { "x", "none" }, { "y", "none" },
            { "z", "none" }, { "s", "none" }, { "t", "none" }, { "rx", "none" }, { "ry", "none" }, { "rz", "none" },
            { "cnot", "none" }, { "cz", "none" }, { "swap", "none" }, { "toffoli", "none" }, { "measure", "one" },
            { "measureAll", "one" }, { "getProbability", "float" }, { "getProbabilities", "floats" },
            { "getAmplitudes", "amplitudes" }, { "run", "record" }, { "random", "one" }, { "getEnergy", "one" },
            { "getEnergyCapacity", "one" },
        }, },
        { "QuantumLink", "Device", { "quantum_link" }, {
            { "isLinked", "bool" }, { "getPartner", "record" }, { "send", "bool" }, { "transferItems", "pair" },
            { "transferEnergy", "one" }, { "getItems", "item_list" }, { "getEnergy", "one" },
            { "getEnergyCapacity", "one" },
        }, },
        { "ParticleCollider", "Device", { "particle_collider" }, {
            { "isRingComplete", "pair" }, { "getRingLength", "one" }, { "getMaxEnergy", "float" },
            { "getBeamEnergy", "float" }, { "setBeamEnergy", "none" }, { "getCollisionCost", "one" }, { "isBusy", "bool" },
            { "collide", "pair" }, { "getLastCollision", "collision" }, { "getEnergy", "one" },
            { "getEnergyCapacity", "one" },
        }, },
        { "FieldGenerator", "Device", { "field_generator" }, {
            { "setMode", "none" }, { "getMode", "one" }, { "setRadius", "none" }, { "getRadius", "one" },
            { "setStrength", "none" }, { "getStrength", "float" }, { "setTargets", "none" }, { "getTargets", "record" },
            { "isActive", "bool" }, { "getCost", "one" }, { "getEntities", "records" }, { "getEnergy", "one" },
            { "getEnergyCapacity", "one" },
        }, },
        { "ArController", "Device", { "ar_controller" }, {
            { "clear", "none" }, { "addText", "one", text = 3 }, { "addRect", "one" }, { "addLine", "one" },
            { "addBar", "one" }, { "setText", "none", text = 2 }, { "setValue", "none" }, { "setColour", "none" },
            { "setColor", "none", lua = "setColour" }, { "move", "none" }, { "remove", "bool" }, { "setVisible", "none" },
            { "isVisible", "bool" }, { "getPlayers", "list" }, { "getSize", "all" }, { "getElementCount", "one" },
        }, },

        { "Boiler", "Device", { "boiler" }, {
            { "getTemperature", "float" }, { "getSteamRate", "one" }, { "getBurnRate", "float" },
            { "setBurnRate", "none" }, { "getWaterSources", "one" }, { "getLavaSources", "one" }, { "getFuel", "item" },
            { "getBurnTime", "one" },
        }, },
        { "SteamTurbine", "Device", { "steam_turbine" }, {
            { "getRotorSpeed", "float" }, { "getSteamRate", "one" }, { "getValve", "float" }, { "setValve", "none" },
            { "getLoad", "float" }, { "setLoad", "none" }, { "getEfficiency", "float" }, { "getOutput", "one" },
            { "isTripped", "bool" }, { "reset", "bool" }, { "getEnergy", "one" }, { "getEnergyCapacity", "one" },
        }, },
        { "WindTurbine", "Device", { "wind_turbine" }, {
            { "getWindSpeed", "float" }, { "getRotorSpeed", "float" }, { "getPitch", "float" }, { "setPitch", "none" },
            { "getBrake", "bool" }, { "setBrake", "none" }, { "getOutput", "one" }, { "getDamage", "float" },
            { "isBroken", "bool" }, { "getObstruction", "float" }, { "getEnergy", "one" },
            { "getEnergyCapacity", "one" }, { "getBladeLength", "float" }, { "getRatedSpeed", "float" },
            { "getRatedPower", "one" },
            { "bladeLength", "float", lua = "getBladeLength" }, { "ratedSpeed", "float", lua = "getRatedSpeed" },
            { "ratedPower", "one", lua = "getRatedPower" },
        }, },
        { "HydroTurbine", "Device", { "hydro_turbine" }, {
            { "getFlow", "one" }, { "getGate", "float" }, { "setGate", "none" }, { "getOutput", "one" },
            { "getEnergy", "one" }, { "getEnergyCapacity", "one" },
        }, },
        { "FissionReactor", "Device", { "fission_reactor" }, {
            { "getControlRods", "float" }, { "setControlRods", "none" }, { "scram", "none" }, { "getPower", "float" },
            { "getReactivity", "float" }, { "getTemperature", "float" }, { "getMaxTemperature", "float" },
            { "getSteamRate", "one" }, { "getXenon", "float" }, { "getFuelRods", "one" }, { "getFuel", "fuel_rods" },
            { "getCoolant", "one" }, { "getModerators", "one" }, { "getShielding", "float" },
            { "getRadiation", "float" },
        }, },
        { "Rtg", "Device", { "rtg" }, {
            { "getOutput", "one" }, { "getFuelRods", "one" }, { "getFuelLeft", "float" }, { "getEnergy", "one" },
            { "getEnergyCapacity", "one" },
        }, },
        { "BatteryBank", "Device", { "battery_bank" }, {
            { "getEnergy", "one" }, { "getEnergyCapacity", "one" }, { "getFill", "float" }, { "getInputRate", "one" },
            { "getOutputRate", "one" }, { "getMode", "one" }, { "setMode", "none" },
        }, },
        { "GridInterface", "Device", { "grid_interface" }, {
            { "getDevices", "records" }, { "getSupply", "one" }, { "getDemand", "one" }, { "getTransfer", "one" },
            { "getStored", "one" }, { "getStorageCapacity", "one" }, { "getLimit", "one" }, { "isPowered", "bool" },
            { "getCableCount", "one" },
        }, },
        { "Lamp", "Device", { "lamp" }, {
            { "setOn", "none" }, { "isOn", "bool" }, { "setBrightness", "none" }, { "getBrightness", "one" },
            { "setColour", "none" }, { "setColor", "none", lua = "setColour" }, { "getColour", "one" },
            { "getColor", "one", lua = "getColour" }, { "isPowered", "bool" }, { "isLit", "bool" },
            { "getKind", "one" }, { "getPowerUse", "one" },
        }, },
        { "Machine", "Device", { "machine", "electric_furnace", "crusher", "arc_furnace" }, {
            { "start", "pair" }, { "stop", "none" }, { "isRunning", "bool" }, { "getRemaining", "one" },
            { "getProgress", "float" }, { "getRecipe", "recipe" }, { "getItems", "item_list" }, { "getMade", "one" },
            { "getEnergyUse", "one" }, { "getEnergy", "one" }, { "getEnergyCapacity", "one" },
        }, },
        { "Centrifuge", "Machine", { "centrifuge" }, {
            { "setSpeed", "none" }, { "getSpeed", "float" }, { "getTargetSpeed", "float" }, { "getVibration", "float" },
            { "isCrashed", "bool" }, { "repair", "pair" },
        }, },
    }

    local ALIASES = { CapacitorBank = "Capacitor", ARController = "ArController", RTG = "Rtg" }

    local function define_methods(cls, specs)
        for _, spec in ipairs(specs) do
            local lua_name, shape = spec.lua or spec[1], SHAPES[spec[2]]
            local text_at = spec.text == true and 1 or spec.text
            local function call(self, n, ...)
                local count = count_of(n)
                local args = {}
                for i = 1, count do
                    local v = select(i, ...)
                    if i == text_at then args[i] = text_to_lua(v) else args[i] = arg_to_lua(v) end
                end
                return tpack(peripheral_api().call(rawget(self, "#dev"), lua_name, tunpack(args, 1, count)))
            end
            local ruby_name = snake(spec[1])
            defm(cls, ruby_name, function(self, _, n, ...) return shape(call(self, n, ...)) end)
            if ssub(ruby_name, 1, 3) == "is_" then
                defm(cls, ssub(ruby_name, 4) .. "?", function(self, _, n, ...) return call(self, n, ...)[1] == true end)
            end
        end
    end

    local function device_types(cls)
        local c = cls
        while c do
            local types = rawget(c, "#dev_types")
            if types then return types end
            c = c["#super"]
        end
        return nil
    end

    local function matches(cls, name)
        if type(name) ~= "string" then return false end
        local p = peripheral_api()
        local types = device_types(cls)
        if not types then return p.isPresent(name) == true end
        for _, kind in ipairs(types) do
            if p.hasType(name, kind) == true then return true end
        end
        return false
    end

    local function new_device(cls, name)
        local obj = R.allocate(cls)
        obj["#dev"] = name
        return obj
    end

    local function lua_methods(self)
        local methods = peripheral_api().getMethods(rawget(self, "#dev"))
        local set = {}
        if type(methods) == "table" then
            for _, m in ipairs(methods) do set[m] = true end
        end
        return set
    end

    local classes = nil

    local function build_devices()
        local Object = R.Object
        local by_name = {}

        local Device = R.new_class(Object, "Device")
        by_name.Device = Device
        defs(Device, "find", function(self)
            for _, name in ipairs(peripheral_api().getNames()) do
                if matches(self, name) then return new_device(self, name) end
            end
            return nil
        end)
        defs(Device, "find_all", function(self)
            local out = {}
            for _, name in ipairs(peripheral_api().getNames()) do
                if matches(self, name) then out[#out + 1] = new_device(self, name) end
            end
            return arr(out, #out)
        end)
        defs(Device, "wrap", function(self, _, n, name)
            if n ~= 1 then argn(n, 1, 1) end
            local lua_name = arg_to_lua(name)
            if matches(self, lua_name) then return new_device(self, lua_name) end
            return nil
        end)
        defm(Device, "initialize", function(self, _, n, name)
            if n ~= 1 then argn(n, 1, 1) end
            self["#dev"] = arg_to_lua(name)
            return nil
        end, "private")
        defm(Device, "name", function(self) return str(rawget(self, "#dev")) end)
        defm(Device, "call", function(self, _, n, method, ...)
            if count_of(n) < 1 then argn(n, 1, nil) end
            return all_results(dev_call(self, R.sym_name(method), count_of(n) - 1, ...))
        end)
        defm(Device, "method_missing", function(self, _, n, name, ...)
            local key = R.lua_key(lua_methods(self), name)
            if key == nil then
                R.raise_name(R.NoMethodError, "undefined method '" .. name .. "' for " .. R.describe(self), self, name)
            end
            local result = all_results(dev_call(self, key, count_of(n) - 1, ...))
            if ssub(name, -1) == "?" then return result ~= nil and result ~= false end
            return result
        end, "private")
        defm(Device, "respond_to_missing?", function(self, _, _, name)
            return R.lua_key(lua_methods(self), R.sym_name(name)) ~= nil
        end, "private")
        defm(Device, "==", function(self, _, _, other)
            return type(other) == "table" and getmetatable(other) ~= nil and rawget(other, "#dev") == rawget(self, "#dev")
                and R.real_class(other) == R.real_class(self)
        end)
        defm(Device, "eql?", Device["#m"]["=="])
        defm(Device, "hash", function(self) return R.send(str(rawget(self, "#dev")), "hash") end)
        defm(Device, "inspect", function(self)
            return str("#<" .. R.module_name(R.real_class(self)) .. " " .. rawget(self, "#dev") .. ">")
        end)
        defm(Device, "to_s", Device["#m"].inspect)

        local Terminal = R.new_class(Device, "Device::Terminal")
        R.set_const(Device, "Terminal", Terminal)
        define_methods(Terminal, TERMINAL)
        defm(Terminal, "write_at", function(self, _, n, x, y, text, fg, bg)
            local count = count_of(n)
            if count < 3 or count > 5 then argn(n, 3, 5) end
            local p, name = peripheral_api(), rawget(self, "#dev")
            p.call(name, "setCursorPos", to_lua(x, 0), to_lua(y, 0))
            if fg ~= nil then p.call(name, "setTextColour", to_lua(fg, 0)) end
            if bg ~= nil then p.call(name, "setBackgroundColour", to_lua(bg, 0)) end
            p.call(name, "write", text_to_lua(text))
            return nil
        end)
        local bases = { Device = Device, Terminal = Terminal }

        for _, def in ipairs(CLASSES) do
            local cls = R.new_class(bases[def[2]] or by_name[def[2]], def[1])
            cls["#dev_types"] = def[3]
            define_methods(cls, def[4])
            by_name[def[1]] = cls
        end
        for alias, target in pairs(ALIASES) do by_name[alias] = by_name[target] end

        build_records(Device)
        R.set_const(by_name.Inventory, "Item", Item)
        R.set_const(by_name.FluidStorage, "Fluid", Fluid)
        R.set_const(by_name.QuantumProcessor, "Amplitude", Amplitude)
        R.set_const(by_name.ParticleCollider, "Particle", Particle)
        R.set_const(by_name.ParticleCollider, "Collision", Collision)
        R.set_const(by_name.FissionReactor, "FuelRod", FuelRod)
        R.set_const(by_name.Machine, "Recipe", Recipe)

        R.invalidate()
        return by_name
    end

    local FIELDS = {
        char = { "ch" },
        key = { "key", "held" },
        key_up = { "key" },
        paste = { "text" },
        mouse_click = { "button", "x", "y" },
        mouse_up = { "button", "x", "y" },
        mouse_drag = { "button", "x", "y" },
        mouse_scroll = { "direction", "x", "y" },
        monitor_touch = { "side", "x", "y" },
        monitor_resize = { "side" },
        peripheral = { "side" },
        peripheral_detach = { "side" },
        disk = { "side" },
        disk_eject = { "side" },
        speaker_audio_empty = { "side" },
        term_resize = {},
        redstone = {},
        turtle_inventory = {},
        terminate = {},
        timer = { "id" },
        alarm = { "id" },
        rednet_message = { "sender", "message", "protocol" },
        modem_message = { "side", "channel", "reply_channel", "message", "distance" },
        task_complete = { "id", "success" },
        fusion_ignited = { "side" },
        fusion_quench = { "side", "reason" },
        fusion_low_fuel = { "side", "fuel" },
        quantum_message = { "side", "message" },
        collision = { "side", "result" },
        field_failed = { "side", "reason" },
        ar_viewer = { "side", "player", "wearing" },
        turbine_trip = { "side", "reason" },
        turbine_damaged = { "side", "damage" },
        reactor_alarm = { "side", "reason" },
        reactor_scram = { "side", "reason" },
        machine_done = { "side", "made", "reason" },
        centrifuge_crash = { "side" },
    }
    local ALL_FIELDS = {
        "ch", "key", "held", "text", "button", "direction", "side", "x", "y", "id", "sender", "message", "protocol",
        "channel", "reply_channel", "distance", "success", "reason", "fuel", "result", "player", "wearing", "damage",
        "made",
    }

    local function fill_event(ev, name, values)
        ev["#name"] = name
        ev["#raw"] = values
        local f = {}
        local fields = FIELDS[name] or {}
        for i = 1, #fields do f[fields[i]] = values[i] end
        local rest = values
        if name == "key" then
            f.held = f.held ~= nil and f.held ~= false
        elseif name == "paste" and values.n > 1 and R.is_string(values[2]) then
            f.text = values[2]
        elseif name == "task_complete" then
            f.success = f.success ~= nil and f.success ~= false
            rest = { n = values.n > 2 and values.n - 2 or 0 }
            for i = 3, values.n do rest[i - 2] = values[i] end
        elseif name == "ar_viewer" then
            f.wearing = f.wearing ~= nil and f.wearing ~= false
        elseif name == "turbine_damaged" and type(f.damage) == "number" then
            f.damage = R.float(f.damage)
        end
        ev["#f"] = f
        ev["#values"] = rest
        return ev
    end

    local Event = nil

    local function build_event()
        Event = R.new_class(R.Object, "Event")
        defm(Event, "initialize", function(self, _, n, name, ...)
            local count = count_of(n)
            if count < 1 then argn(n, 1, nil) end
            local values = { n = count - 1 }
            for i = 1, count - 1 do values[i] = select(i, ...) end
            fill_event(self, R.sym_name(name), values)
            return nil
        end, "private")
        for _, field in ipairs(ALL_FIELDS) do
            defm(Event, field, function(self) return rawget(self, "#f")[field] end)
        end
        defm(Event, "held?", function(self) return rawget(self, "#f").held == true end)
        defm(Event, "success?", function(self) return rawget(self, "#f").success == true end)
        defm(Event, "wearing?", function(self) return rawget(self, "#f").wearing == true end)
        defm(Event, "name", function(self) return str(rawget(self, "#name")) end)
        defm(Event, "type", function(self) return rawget(self, "#name") end)
        defm(Event, "values", function(self)
            local v = rawget(self, "#values")
            return arr({ tunpack(v, 1, v.n) }, v.n)
        end)
        defm(Event, "to_a", function(self)
            local v = rawget(self, "#raw")
            return arr({ str(rawget(self, "#name")), tunpack(v, 1, v.n) }, v.n + 1)
        end)
        defm(Event, "[]", function(self, _, n, index)
            if n ~= 1 then argn(n, 1, 1) end
            local v = rawget(self, "#raw")
            local i = R.to_int(index)
            if i < 0 then i = i + v.n + 1 end
            if i == 0 then return str(rawget(self, "#name")) end
            if i < 0 or i > v.n then return nil end
            return v[i]
        end)
        defm(Event, "==", function(self, _, _, other)
            if type(other) ~= "table" or getmetatable(other) ~= getmetatable(self) then return false end
            return R.eq(R.send(self, "to_a"), R.send(other, "to_a"))
        end)
        defm(Event, "inspect", function(self)
            local name = rawget(self, "#name")
            local fields = FIELDS[name]
            local parts = { "#<Event " .. name }
            if fields then
                local f = rawget(self, "#f")
                for i = 1, #fields do parts[#parts + 1] = fields[i] .. "=" .. R.inspect(f[fields[i]]) end
            end
            if not fields or (name == "task_complete" and rawget(self, "#values").n > 0) then
                parts[#parts + 1] = "values=" .. R.inspect(R.send(self, "values"))
            end
            return str(tconcat(parts, " ") .. ">")
        end)
        defm(Event, "to_s", Event["#m"].inspect)

        local function pull(raw, n, filter)
            if count_of(n) > 1 then argn(n, 0, 1) end
            local os_api = R.env_global("os")
            local f = raw and os_api.pullEventRaw or os_api.pullEvent
            local event = tpack(f(filter ~= nil and to_lua(filter, 0) or nil))
            local values = { n = event.n > 0 and event.n - 1 or 0 }
            for i = 2, event.n do
                if event[1] == "collision" and i == 3 and type(event[i]) == "table" then
                    if not classes then classes = build_devices() end
                    values[i - 1] = new_record(Collision, event[i])
                else
                    values[i - 1] = from_lua(event[i])
                end
            end
            return fill_event(R.allocate(Event), event[1], values)
        end
        defs(Event, "pull", function(_, _, n, filter) return pull(false, n, filter) end)
        defs(Event, "pull_raw", function(_, _, n, filter) return pull(true, n, filter) end)
        R.event_pull = pull
        R.invalidate()
    end

    R.K.pull_event = function(_, _, n, filter)
        if not Event then build_event() end
        return R.event_pull(false, n, filter)
    end
    R.K.pull_event_raw = function(_, _, n, filter)
        if not Event then build_event() end
        return R.event_pull(true, n, filter)
    end

    local DEVICE_NAMES = { Device = true, Event = true }
    for _, def in ipairs(CLASSES) do DEVICE_NAMES[def[1]] = true end
    for alias in pairs(ALIASES) do DEVICE_NAMES[alias] = true end

    local base_constant = R.cc_constant
    function R.cc_constant(name)
        local v = base_constant(name)
        if v ~= nil then return v end
        if not DEVICE_NAMES[name] then return nil end
        if name == "Event" then
            if not Event then build_event() end
            return Event
        end
        if not classes then classes = build_devices() end
        return classes[name]
    end
end
