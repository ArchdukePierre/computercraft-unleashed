// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public class RustPowerTest {
    private static final String FAKES = """
        local devices = {
            boiler_0 = { "boiler" }, turbine_0 = { "steam_turbine" }, wind_0 = { "wind_turbine" },
            hydro_0 = { "hydro_turbine" }, reactor_0 = { "fission_reactor" }, rtg_0 = { "rtg" },
            battery_0 = { "battery_bank" }, grid = { "grid_interface", "peripheral_hub" },
            lamp_0 = { "lamp" }, lamp_1 = { "lamp" }, crusher_0 = { "crusher", "machine" },
            furnace_0 = { "electric_furnace" }, centrifuge_0 = { "centrifuge", "machine" },
        }
        local names = {}
        for name in pairs(devices) do names[#names + 1] = name end
        table.sort(names)
        local results = {
            ["boiler_0.getTemperature"] = { 104.5 }, ["boiler_0.getFuel"] = { { name = "minecraft:coal", count = 12 } },
            ["reactor_0.getTemperature"] = { 812.5 },
            ["reactor_0.getFuel"] = { { { slot = 1, burnup = 0.25 }, { slot = 2, burnup = 0 } } },
            getSteamRate = { 40 }, getBurnRate = { 0.5 }, getWaterSources = { 2 }, getLavaSources = { 1 },
            getBurnTime = { 320 }, getRotorSpeed = { 1795.5 }, getValve = { 1 }, getLoad = { 0.08 },
            getEfficiency = { 0.99 }, getOutput = { 99 }, isTripped = { false }, reset = { true },
            getEnergy = { 3000000000 }, getEnergyCapacity = { 16000000 }, getWindSpeed = { 13.5 }, getPitch = { 35 },
            getBrake = { false }, getDamage = { 0.125 }, isBroken = { false }, getObstruction = { 0.25 },
            getBladeLength = { 7.5 }, getRatedSpeed = { 24.5 }, getRatedPower = { 2400 },
            getFlow = { 3 }, getGate = { 0.75 }, getControlRods = { 0.4 }, getPower = { 0.9 },
            getReactivity = { 0.0001 }, getMaxTemperature = { 1600 }, getXenon = { 0.95 }, getFuelRods = { 9 },
            getCoolant = { 8 }, getModerators = { 8 }, getShielding = { 1 }, getRadiation = { 0 },
            getFuelLeft = { 0.75 }, getFill = { 0.5 }, getInputRate = { 120 }, getOutputRate = { 80 },
            getMode = { "discharge" }, getSupply = { 2700 }, getDemand = { 1200 }, getTransfer = { 1200 },
            getStored = { 8000000 }, getStorageCapacity = { 16000000 }, getLimit = { 2048 }, isPowered = { true },
            getCableCount = { 42 },
            getDevices = { { { name = "lamp_0", type = "lamp" }, { name = "lamp_1", type = "lamp" } } },
            isOn = { true }, getBrightness = { 12 }, getColour = { 65280 }, isLit = { true },
            getKind = { "chandelier" }, getPowerUse = { 3 }, start = { true }, isRunning = { true },
            getRemaining = { 16 }, getProgress = { 0.5 }, getMade = { 3 }, getEnergyUse = { 24 },
            getRecipe = { { inputs = { { name = "computercraft:lead_ore", count = 1 } },
                output = { name = "computercraft:lead_dust", count = 2 }, energy = 2400, time = 100 } },
            getItems = { { { slot = 1, name = "computercraft:lead_ore", count = 30 } } },
            getSpeed = { 1600 }, getTargetSpeed = { 1600 }, getVibration = { 0.05 }, isCrashed = { false },
            repair = { false, "not_crashed" },
        }
        local shown = { setBurnRate = true, setValve = true, setLoad = true, setBrake = true, setPitch = true,
            setGate = true, setControlRods = true, scram = true, setMode = true, setOn = true, setBrightness = true,
            setColour = true, start = true, stop = true, setSpeed = true }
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
                local r = results[n .. "." .. method] or results[method]
                if r then return table.unpack(r) end
            end,
        }
        local queued = {
            { "turbine_trip", "turbine_0", "overspeed" }, { "turbine_damaged", "wind_0", 0.5 },
            { "reactor_alarm", "reactor_0", "temperature" }, { "reactor_scram", "reactor_0", "manual" },
            { "machine_done", "crusher_0", 16, "done" }, { "centrifuge_crash", "centrifuge_0" },
        }
        local qi = 0
        os.pullEvent = function()
            qi = qi + 1
            local e = queued[qi]
            if not e then error("no more events", 0) end
            return table.unpack(e)
        end
        """;

    private static Path dir() throws URISyntaxException {
        return Path.of(Objects.requireNonNull(RustPowerTest.class.getResource("/dan200/computercraft/core/lang/rust/power")).toURI());
    }

    @Test
    public void devicesAndEvents() throws IOException, URISyntaxException {
        var source = Files.readString(dir().resolve("power.rs"), StandardCharsets.UTF_8);
        var compiled = Languages.compile(Objects.requireNonNull(Languages.byId("rust")), source, "@/power.rs");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));

        var result = LuaHarness.run(FAKES + "\n" + compiled.lua(), "@/power.rs");
        var record = System.getenv("RECORD_RUST_POWER");
        if (record != null) Files.writeString(Path.of(record), result.all(), StandardCharsets.UTF_8);
        assertNull(result.error(), result::all);
        var expected = Files.readString(dir().resolve("power.expected"), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertEquals(expected, result.output());
    }

    @Test
    public void helpExampleCompiles() throws IOException, URISyntaxException {
        var source = Files.readString(dir().resolve("help_example.rs"), StandardCharsets.UTF_8);
        var compiled = Languages.compile(Objects.requireNonNull(Languages.byId("rust")), source, "@/help_example.rs");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));
    }
}
