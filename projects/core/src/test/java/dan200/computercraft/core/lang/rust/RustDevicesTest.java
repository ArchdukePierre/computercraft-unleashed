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

public class RustDevicesTest {
    private static final String FAKES = """
        local devices = {
            right = { "monitor" }, left = { "printer" }, chest_0 = { "inventory" }, tank_0 = { "fluid_storage" },
            relay_0 = { "quantum_relay" }, top = { "modem" }, back = { "speaker" },
        }
        local names = {}
        for name in pairs(devices) do names[#names + 1] = name end
        table.sort(names)
        local results = {
            getSize = { 57, 38 }, getPaletteColour = { 1, 0.5, 0 }, isColour = { true }, getPageSize = { 25, 21 },
            list = { { [1] = { name = "minecraft:dirt", count = 5 }, [3] = { name = "minecraft:stone", count = 64 } } },
            pushItems = { 7 }, tanks = { { { name = "minecraft:water", amount = 1000 } } },
            getStats = { { toWireless = 3, toWired = 4, dropped = 1, enabled = true } },
            callRemote = { "a", 2 }, playNote = { true },
        }
        local shown = { setTextScale = true, setCursorPos = true, setTextColour = true, setBackgroundColour = true,
            write = true, setPageTitle = true, pushItems = true, transmit = true, playNote = true, callRemote = true }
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
        }
        local qi = 0
        os.pullEvent = function()
            qi = qi + 1
            local e = queued[qi]
            if not e then error("no more events", 0) end
            return table.unpack(e)
        end
        os.pullEventRaw = function() return "terminate" end
        """;

    @Test
    public void devicesAndEvents() throws IOException, URISyntaxException {
        var dir = Path.of(Objects.requireNonNull(RustDevicesTest.class.getResource("/dan200/computercraft/core/lang/rust/devices")).toURI());
        var source = Files.readString(dir.resolve("devices.rs"), StandardCharsets.UTF_8);
        var compiler = Objects.requireNonNull(Languages.byId("rust"));
        var compiled = Languages.compile(compiler, source, "@/devices.rs");
        assertNotNull(compiled.lua(), () -> LuaHarness.describe(compiled.diagnostics()));

        var result = LuaHarness.run(FAKES + "\n" + compiled.lua(), "@/devices.rs");
        var record = System.getenv("RECORD_RUST_DEVICES");
        if (record != null) Files.writeString(Path.of(record), result.all(), StandardCharsets.UTF_8);
        assertNull(result.error(), result::all);
        var expected = Files.readString(dir.resolve("devices.expected"), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertEquals(expected, result.output());
    }
}
