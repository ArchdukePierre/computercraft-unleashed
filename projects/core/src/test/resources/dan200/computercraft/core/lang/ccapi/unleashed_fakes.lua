-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- Fake ComputerCraft: Unleashed machines and their events, for the C and C++ machine tests. Calls with arguments,
-- and calls which change something, are printed as they happen.
local devices = {
    solar_0 = "solar_panel", cap_0 = "capacitor", fusion_0 = "fusion_reactor", qpu_0 = "quantum_processor",
    link_0 = "quantum_link", collider_0 = "particle_collider", field_0 = "field_generator", ar_0 = "ar_controller",
}
local names = {}
for name in pairs(devices) do names[#names + 1] = name end
table.sort(names)

local collision = {
    energy = 25.5, kind = "transmutation", product = "minecraft:glowstone_dust", consumed = true,
    particles = {
        { name = "photon", px = 1.5, py = -2, pz = 0.25, energy = 3.5 },
        { name = "muon", px = -1.5, py = 2, pz = -0.25, energy = 22 },
    },
}

local results = {
    ["solar_0.getOutput"] = { 12 }, getLight = { 15 }, canSeeSky = { true }, getEnergy = { 5000 },
    getEnergyCapacity = { 100000 },
    getFill = { 0.05 }, getInputRate = { 40 }, getOutputRate = { 20 }, ["cap_0.getOutput"] = { true },
    getOutputs = { { north = true, south = false, east = false, west = true, up = false, down = false } },
    ignite = { false, "Needs deuterium" }, isIgnited = { false }, getTemperature = { 148.5 }, getStability = { 0.75 },
    getFuel = { 1200 }, getCoils = { 6 }, getNetOutput = { -250.5 },
    getQubits = { 2 }, measure = { 1 }, measureAll = { "01" }, getProbabilities = { { 0.5, 0, 0, 0.5 } },
    getAmplitudes = { { { re = 0.7071, im = 0 }, { re = 0, im = -0.7071 } } },
    run = { { measurements = { 1, "11" }, gates = 3 } }, random = { 37 },
    isLinked = { true }, getPartner = { { x = 10, y = 64, z = -5, dimension = "minecraft:the_nether" } },
    send = { true }, transferItems = { 0, "Not enough energy" }, transferEnergy = { 750 },
    getItems = { { { slot = 2, name = "minecraft:diamond", count = 3 } } },
    isRingComplete = { false, "Missing beam pipe" }, getRingLength = { 48 }, getMaxEnergy = { 30 },
    getBeamEnergy = { 12.5 }, getCollisionCost = { 250000 }, isBusy = { false }, collide = { true },
    getLastCollision = { collision },
    getMode = { "levitate" }, getRadius = { 4 }, getStrength = { 0.5 },
    getTargets = { { items = true, mobs = false, players = true } }, isActive = { true }, getCost = { 64 },
    getEntities = { { { name = "Zombie", type = "minecraft:zombie", x = 1.5, y = 0, z = -2, distance = 2.5 } } },
    addText = { 1 }, addRect = { 2 }, addLine = { 3 }, addBar = { 4 }, remove = { true }, isVisible = { true },
    getPlayers = { { "Steve", "Alex" } }, getSize = { 480, 270 }, getElementCount = { 4 },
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
    getType = function(n) return devices[n] end,
    hasType = function(n, t)
        if not devices[n] then return nil end
        return devices[n] == t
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
    { "fusion_ignited", "fusion_0" }, { "fusion_quench", "fusion_0", "unstable" },
    { "fusion_low_fuel", "fusion_0", 150 }, { "quantum_message", "link_0", "hello" },
    { "collision", "collider_0", collision }, { "field_failed", "field_0", "no_power" },
    { "ar_viewer", "ar_0", "Steve", true },
}
local qi = 0
os.pullEvent = function()
    qi = qi + 1
    local e = queued[qi]
    if not e then error("no more events", 0) end
    return table.unpack(e)
end
os.pullEventRaw = os.pullEvent
