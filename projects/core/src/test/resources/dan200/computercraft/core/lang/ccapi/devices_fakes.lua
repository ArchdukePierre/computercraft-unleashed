-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- Fake peripherals and events for the C and C++ device tests (devices.c, devices.cpp). Calls which change something
-- are printed as they happen.
local devices = {
    right = { "monitor" }, left = { "printer" }, chest_0 = { "inventory" }, tank_0 = { "fluid_storage" },
    relay_0 = { "quantum_relay" }, top = { "modem" }, back = { "speaker" }, turtle_1 = { "turtle", "inventory" },
}
local names = {}
for name in pairs(devices) do names[#names + 1] = name end
table.sort(names)
local results = {
    getSize = { 57, 38 }, getCursorPos = { 4, 5 }, getPaletteColour = { 1, 0.5, 0 }, isColour = { true },
    getTextScale = { 0.5 }, getPageSize = { 25, 21 }, getInkLevel = { 64 }, newPage = { true },
    list = { { [1] = { name = "minecraft:dirt", count = 5 }, [3] = { name = "minecraft:stone", count = 64 } } },
    size = { 27 }, pushItems = { 7 }, tanks = { { { name = "minecraft:water", amount = 1000 } } },
    getStats = { { toWireless = 3, toWired = 4, dropped = 1, enabled = true } },
    callRemote = { "a", 2 }, playNote = { true }, getNamesRemote = { { "chest_0", "tank_0" } }, getID = { 12 },
    getLabel = { "miner" },
}
local shown = {
    setTextScale = true, setCursorPos = true, setTextColour = true, setBackgroundColour = true, write = true,
    setPageTitle = true, pushItems = true, transmit = true, playNote = true, callRemote = true, blit = true,
    clear = true, turnOn = true, setPaletteColour = true,
}
peripheral = {
    getNames = function() return names end,
    getType = function(n) return devices[n] and devices[n][1] end,
    hasType = function(n, t)
        if not devices[n] then return nil end
        for _, k in ipairs(devices[n]) do if k == t then return true end end
        return false
    end,
    call = function(n, method, ...)
        if not devices[n] then error("No peripheral attached", 0) end
        if shown[method] then
            local parts = table.pack(...)
            for i = 1, parts.n do parts[i] = tostring(parts[i]) end
            print("> " .. n .. "." .. method .. "(" .. table.concat(parts, ", ", 1, parts.n) .. ")")
        end
        if method == "getItemDetail" then
            local slot = ...
            if slot == 3 then return { name = "minecraft:stone", count = 64, displayName = "Stone" } end
            return nil
        end
        local r = results[method]
        if r then return table.unpack(r) end
    end,
}
local queued = {
    { "monitor_touch", "right", 3, 4 }, { "key", 65, false }, { "char", "a" },
    { "modem_message", "top", 5, 6, "hi", 12.5 }, { "peripheral_detach", "left" }, { "weird", 1, "x" },
    { "mouse_click", 2, 10, 11 }, { "task_complete", 4, true, "done", 3 },
}
local qi = 0
os.pullEvent = function()
    qi = qi + 1
    local e = queued[qi]
    if not e then error("no more events", 0) end
    return table.unpack(e)
end
os.pullEventRaw = function() return "terminate" end
