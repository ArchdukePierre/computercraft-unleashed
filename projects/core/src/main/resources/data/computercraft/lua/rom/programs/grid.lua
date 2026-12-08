-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local interfaces = { peripheral.find("grid_interface") }
if #interfaces == 0 then
    printError("No grid interface found. Put one next to this computer, touching a cable.")
    return
end

local function describe(name, kind)
    local ok, text = pcall(function()
        if kind == "lamp" then
            local on = peripheral.call(name, "isOn")
            return (on and "on" or "off") .. ", brightness " .. peripheral.call(name, "getBrightness")
                .. (peripheral.call(name, "isPowered") and "" or ", no power")
        elseif peripheral.hasType(name, "machine") then
            return peripheral.call(name, "isRunning") and "working" or "idle"
        elseif kind == "fission_reactor" then
            return ("%.0f%% power, %.0f K"):format(peripheral.call(name, "getPower") * 100, peripheral.call(name, "getTemperature"))
        elseif kind == "battery_bank" or kind == "capacitor" then
            return ("%.0f%% full"):format(peripheral.call(name, "getFill") * 100)
        else
            local methods = peripheral.getMethods(name) or {}
            for _, method in ipairs(methods) do
                if method == "getOutput" then return peripheral.call(name, "getOutput") .. " FE/t" end
            end
        end
        return nil
    end)
    if ok and text then return text end
    return nil
end

for _, grid in ipairs(interfaces) do
    term.setTextColour(colours.yellow)
    print(("%s: %d cables, %s"):format(peripheral.getName(grid), grid.getCableCount(),
        grid.isPowered() and "lamps powered" or "not enough power for the lamps"))
    term.setTextColour(colours.white)
    print(("Supply %d FE/t, demand %d FE/t, stored %d of %d FE"):format(
        grid.getSupply(), grid.getDemand(), grid.getStored(), grid.getStorageCapacity()))

    local devices = grid.getDevices()
    table.sort(devices, function(a, b) return a.name < b.name end)
    for _, device in ipairs(devices) do
        local state = describe(device.name, device.type)
        if state then
            print("  " .. device.name .. ": " .. state)
        else
            print("  " .. device.name)
        end
    end
end
