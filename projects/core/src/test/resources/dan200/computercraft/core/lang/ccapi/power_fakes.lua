-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- Fake ComputerCraft: Unleashed part 2 devices (power, industry and light) and their events, for the C and C++
-- tests. Calls with arguments, and calls which change something, are printed as they happen.
--
-- Everything here is on a power grid, reached through the grid interface grid_0: like a wired modem, it is a
-- peripheral_hub, so its devices show in peripheral.getNames with names such as lamp_0. crusher_0 has only its own
-- type (not "machine"), to show that a machine is found by its own type too.
local names = {
    "boiler_0", "turbine_0", "wind_0", "hydro_0", "fission_0", "rtg_0", "battery_0", "grid_0", "lamp_0", "lamp_1",
    "furnace_0", "crusher_0", "centrifuge_0",
}
local devices = {
    boiler_0 = { "boiler" }, turbine_0 = { "steam_turbine" }, wind_0 = { "wind_turbine" },
    hydro_0 = { "hydro_turbine" }, fission_0 = { "fission_reactor" }, rtg_0 = { "rtg" },
    battery_0 = { "battery_bank" }, grid_0 = { "grid_interface", "peripheral_hub" }, lamp_0 = { "lamp" },
    lamp_1 = { "lamp" }, furnace_0 = { "electric_furnace", "machine" }, crusher_0 = { "crusher" },
    centrifuge_0 = { "centrifuge", "machine" },
}

local results = {
    ["boiler_0.getTemperature"] = { 412.5 }, ["boiler_0.getSteamRate"] = { 46 }, getBurnRate = { 0.5 },
    getWaterSources = { 2 }, getLavaSources = { 1 },
    ["boiler_0.getFuel"] = { { name = "minecraft:coal", count = 12 } }, getBurnTime = { 640 },

    ["turbine_0.getRotorSpeed"] = { 1795.5 }, ["turbine_0.getSteamRate"] = { 400 }, getValve = { 0.8 },
    getLoad = { 0.65 }, getEfficiency = { 0.98 }, ["turbine_0.getOutput"] = { 980 }, isTripped = { false },
    reset = { true },

    getWindSpeed = { 12.5 }, ["wind_0.getRotorSpeed"] = { 18.5 }, getPitch = { 45 }, getBrake = { true },
    ["wind_0.getOutput"] = { 64 }, getDamage = { 0.25 }, isBroken = { false }, getObstruction = { 0.1 },
    getBladeLength = { 7.5 }, getRatedSpeed = { 24.5 }, getRatedPower = { 3000000000 },

    getFlow = { 3 }, getGate = { 1 }, ["hydro_0.getOutput"] = { 32 },

    getControlRods = { 0.5 }, getPower = { 0.42 }, getReactivity = { -0.0012 },
    ["fission_0.getTemperature"] = { 905.5 }, getMaxTemperature = { 1600 }, ["fission_0.getSteamRate"] = { 540 },
    getXenon = { 0.15 }, ["fission_0.getFuelRods"] = { 9 },
    ["fission_0.getFuel"] = { { { slot = 1, burnup = 0.25 }, { slot = 5, burnup = 0.5 } } },
    getCoolant = { 26 }, getModerators = { 8 }, getShielding = { 0.75 }, getRadiation = { 0.05 },

    ["rtg_0.getOutput"] = { 30 }, ["rtg_0.getFuelRods"] = { 3 }, getFuelLeft = { 0.8 },

    ["battery_0.getEnergy"] = { 8000000 }, ["battery_0.getEnergyCapacity"] = { 16000000 }, getFill = { 0.5 },
    getInputRate = { 1200 }, getOutputRate = { 900 }, getMode = { "charge" },

    getDevices = { { { name = "lamp_0", type = "lamp" }, { name = "boiler_0", type = "boiler" } } },
    getSupply = { 2400 }, getDemand = { 1800 }, getTransfer = { 1800 }, getStored = { 2500000000 },
    getStorageCapacity = { 4800000000 }, getLimit = { 2048 }, isPowered = { true }, getCableCount = { 37 },

    isOn = { true }, getBrightness = { 12 }, getColour = { 0x00FFFF }, isLit = { true }, getKind = { "chandelier" },
    getPowerUse = { 4 },

    ["furnace_0.start"] = { true }, ["furnace_0.isRunning"] = { true }, ["furnace_0.getRemaining"] = { 15 },
    ["furnace_0.getProgress"] = { 0.25 }, ["furnace_0.getMade"] = { 1 }, ["furnace_0.getEnergyUse"] = { 16 },
    ["furnace_0.getRecipe"] = { {
        inputs = { { name = "minecraft:iron_ore", count = 1 } }, output = { name = "minecraft:iron_ingot", count = 1 },
        energy = 1600, time = 100,
    } },
    ["furnace_0.getItems"] = { {
        { slot = 1, name = "minecraft:iron_ore", count = 15 }, { slot = 2, name = "minecraft:iron_ingot", count = 1 },
    } },
    ["crusher_0.start"] = { false, "No input" }, ["crusher_0.isRunning"] = { false }, ["crusher_0.getItems"] = { {} },

    ["centrifuge_0.start"] = { true }, ["centrifuge_0.isRunning"] = { true }, ["centrifuge_0.getRemaining"] = { 1 },
    ["centrifuge_0.getProgress"] = { 0.5 }, ["centrifuge_0.getMade"] = { 0 }, ["centrifuge_0.getEnergyUse"] = { 48 },
    ["centrifuge_0.getRecipe"] = { {
        inputs = { { name = "computercraft:uranium_ingot", count = 2 } },
        output = { name = "computercraft:enriched_uranium", count = 1 }, energy = 96000, time = 2000,
    } },
    ["centrifuge_0.getItems"] = { { { slot = 1, name = "computercraft:uranium_ingot", count = 4 } } },
    getSpeed = { 1450.5 }, getTargetSpeed = { 1500 }, getVibration = { 0.05 }, isCrashed = { false },
    repair = { false, "Not crashed" },

    getEnergy = { 5000 }, getEnergyCapacity = { 100000 },
}

local function show(v)
    if type(v) ~= "table" then return tostring(v) end
    local keys = {}
    for k in pairs(v) do keys[#keys + 1] = k end
    table.sort(keys, function(a, b) return tostring(a) < tostring(b) end)
    for i, k in ipairs(keys) do keys[i] = tostring(k) .. "=" .. show(v[k]) end
    return "{" .. table.concat(keys, " ") .. "}"
end

peripheral = {
    getNames = function() return names end,
    getType = function(n)
        if devices[n] then return table.unpack(devices[n]) end
    end,
    hasType = function(n, t)
        if not devices[n] then return nil end
        for _, kind in ipairs(devices[n]) do
            if kind == t then return true end
        end
        return false
    end,
    call = function(n, method, ...)
        if not devices[n] then error("No peripheral attached", 0) end
        local args = table.pack(...)
        if args.n > 0 or not (method:find("^get") or method:find("^is") or method:find("^can")) then
            for i = 1, args.n do args[i] = show(args[i]) end
            print("> " .. n .. "." .. method .. "(" .. table.concat(args, ", ", 1, args.n) .. ")")
        end
        local r = results[n .. "." .. method] or results[method]
        if r then return table.unpack(r) end
    end,
}

local queued = {
    { "turbine_trip", "turbine_0", "overspeed" }, { "turbine_damaged", "wind_0", 0.25 },
    { "reactor_alarm", "fission_0", "temperature" }, { "reactor_scram", "fission_0", "manual" },
    { "machine_done", "furnace_0", 12, "no_input" }, { "centrifuge_crash", "centrifuge_0" },
}
local qi = 0
os.pullEvent = function()
    qi = qi + 1
    local e = queued[qi]
    if not e then error("no more events", 0) end
    return table.unpack(e)
end
os.pullEventRaw = os.pullEvent
