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

public class RustUnleashedTest {
    private static final String FAKES = """
        local devices = {
            solar_0 = { "solar_panel" }, cap_0 = { "capacitor" }, reactor = { "fusion_reactor" },
            qpu = { "quantum_processor" }, link = { "quantum_link" }, collider = { "particle_collider" },
            field = { "field_generator" }, ar = { "ar_controller" },
        }
        local names = {}
        for name in pairs(devices) do names[#names + 1] = name end
        table.sort(names)
        local results = {
            getOutput = { 42 }, getLight = { 15 }, canSeeSky = { true }, getEnergy = { 1000 },
            getEnergyCapacity = { 10000000 }, getFill = { 0.5 }, getOutputs = { { north = true, south = false } },
            ignite = { false, "Needs field coils on all four sides" }, getTemperature = { 140.5 },
            getProbabilities = { { 0.5, 0, 0, 0.5 } },
            getAmplitudes = { { { re = 0.5, im = 0 }, { re = 0, im = 0 }, { re = 0, im = 0 }, { re = 0.5, im = 0 } } },
            run = { { measurements = { "11", 0 }, gates = 4 } }, measureAll = { "11" }, random = { 173 },
            getPartner = { { x = 1, y = 64, z = -3, dimension = "minecraft:the_nether" } },
            getItems = { { { slot = 1, name = "minecraft:diamond", count = 5 } } },
            transferItems = { 5 }, send = { true }, isRingComplete = { true },
            getLastCollision = { {
                energy = 30, kind = "exotic", product = "computercraft:exotic_matter", consumed = true,
                particles = { { name = "exotic", px = 1.5, py = -2, pz = 0.5, energy = 4 } },
            } },
            getTargets = { { items = true, mobs = true, players = false } },
            getEntities = { { { name = "Zombie", type = "minecraft:zombie", x = 1, y = 0, z = 2, distance = 2.25 } } },
            addText = { 1 }, getSize = { 480, 270 },
        }
        local shown = { setOutput = true, setHeating = true, h = true, cnot = true, run = true, send = true,
            setMode = true, addText = true, setValue = true, move = true, transferItems = true }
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
                local r = results[method]
                if r then return table.unpack(r) end
            end,
        }
        local queued = {
            { "fusion_quench", "reactor", "unstable" }, { "quantum_message", "link", "hello" },
            { "collision", "collider", { kind = "shower" } }, { "ar_viewer", "ar", "Steve", true },
            { "fusion_low_fuel", "reactor", 150 },
        }
        local qi = 0
        os.pullEvent = function()
            qi = qi + 1
            local e = queued[qi]
            if not e then error("no more events", 0) end
            return table.unpack(e)
        end
        """;

    @Test
    public void machinesAndEvents() throws IOException, URISyntaxException {
        var dir = Path.of(Objects.requireNonNull(RustUnleashedTest.class.getResource("/dan200/computercraft/core/lang/rust/unleashed")).toURI());
        var source = Files.readString(dir.resolve("unleashed.rs"), StandardCharsets.UTF_8);
        var compiler = Objects.requireNonNull(Languages.byId("rust"));
        var compiled = Languages.compile(compiler, source, "@/unleashed.rs");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));

        var result = LuaHarness.run(FAKES + "\n" + compiled.lua(), "@/unleashed.rs");
        var record = System.getenv("RECORD_RUST_UNLEASHED");
        if (record != null) Files.writeString(Path.of(record), result.all(), StandardCharsets.UTF_8);
        assertNull(result.error(), result::all);
        var expected = Files.readString(dir.resolve("unleashed.expected"), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertEquals(expected, result.output());
    }

    @Test
    public void helpExampleCompiles() throws IOException, URISyntaxException {
        var dir = Path.of(Objects.requireNonNull(RustUnleashedTest.class.getResource("/dan200/computercraft/core/lang/rust/unleashed")).toURI());
        var source = Files.readString(dir.resolve("help_example.rs"), StandardCharsets.UTF_8);
        var compiled = Languages.compile(Objects.requireNonNull(Languages.byId("rust")), source, "@/help_example.rs");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));
    }
}
