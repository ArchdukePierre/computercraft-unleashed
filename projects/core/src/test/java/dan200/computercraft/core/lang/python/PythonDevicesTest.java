// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PythonDevicesTest {
    static final String FAKE_COMPUTER = """
        local function log(...)
            local n, parts = select("#", ...), {}
            for i = 1, n do parts[i] = tostring((select(i, ...))) end
            print("lua " .. table.concat(parts, " "))
        end
        local scale = 1
        local monitor = {
            setTextScale = function(s) scale = s log("setTextScale", s) end,
            getTextScale = function() return scale end,
            getSize = function() return 29, 12 end,
            setCursorPos = function(x, y) log("setCursorPos", x, y) end,
            setTextColour = function(c) log("setTextColour", c) end,
            setBackgroundColour = function(c) log("setBackgroundColour", c) end,
            write = function(t) log("write", t) end,
            isColour = function() return true end,
            clear = function() log("clear") end,
            getPaletteColour = function() return 1, 0.5, 0 end,
        }
        local chest = {
            size = function() return 27 end,
            list = function() return { { name = "minecraft:dirt", count = 3 }, { name = "minecraft:stone", count = 64 } } end,
            getItemDetail = function(slot)
                if slot ~= 1 then return nil end
                return { name = "minecraft:dirt", count = 3, displayName = "Dirt", maxCount = 64 }
            end,
            pushItems = function(...) log("pushItems", ...) return (select(3, ...)) end,
        }
        local turtle_dev = { getID = function() return 7 end, size = function() return 16 end }
        local printer = {
            newPage = function() return true end,
            getPageSize = function() return 25, 21 end,
            getInkLevel = function() return 5 end,
        }
        local tank = {
            tanks = function() return { { name = "minecraft:water", amount = 1000 }, [3] = { name = "minecraft:lava", amount = 5 } } end,
        }
        local devices = {
            left = { types = { inventory = true }, methods = chest },
            right = { types = { monitor = true }, methods = monitor },
            top = { types = { turtle = true, inventory = true }, methods = turtle_dev },
            monitor_0 = { types = { monitor = true }, methods = monitor },
            printer_0 = { types = { printer = true }, methods = printer },
            tank_0 = { types = { fluid_storage = true }, methods = tank },
        }
        local order = { "left", "right", "top", "monitor_0", "printer_0", "tank_0" }
        peripheral = {
            getNames = function() return { table.unpack(order) } end,
            isPresent = function(name) return devices[name] ~= nil end,
            hasType = function(name, kind)
                local d = devices[name]
                if not d then return nil end
                return d.types[kind] == true
            end,
            getMethods = function(name)
                local d = devices[name]
                if not d then return nil end
                local out = {}
                for k in pairs(d.methods) do out[#out + 1] = k end
                table.sort(out)
                return out
            end,
            call = function(name, method, ...)
                local d = devices[name]
                if not d then error("No peripheral attached", 2) end
                local f = d.methods[method]
                if not f then error("No such method " .. method, 2) end
                return f(...)
            end,
        }
        clipboard = { set = function(text) log("clipboard", text) return true end }
        colors = { white = 1, yellow = 16 }
        local queue = {
            table.pack("key", 28, false),
            table.pack("char", "a"),
            table.pack("monitor_touch", "right", 3, 4),
            table.pack("modem_message", "back", 5, 6, { hello = "world" }, 12.5),
            table.pack("timer", 5),
            table.pack("terminate"),
        }
        function os.pullEventRaw(filter)
            while true do
                local e = table.remove(queue, 1)
                if not e then error("no more events", 0) end
                if filter == nil or e[1] == filter or e[1] == "terminate" then return table.unpack(e, 1, e.n) end
            end
        end
        function os.pullEvent(filter)
            local e = table.pack(os.pullEventRaw(filter))
            if e[1] == "terminate" then error("Terminated", 0) end
            return table.unpack(e, 1, e.n)
        end
        """;

    private static LuaHarness.Result run(String source) {
        return PyHarness.run("/test.py", Map.of("/test.py", source), List.of(), FAKE_COMPUTER);
    }

    @Test
    void findsAndWrapsDevices() {
        var result = run("""
            from cc import Monitor, Inventory, Computer, Device
            import cc
            import cc.devices as devices
            mon = Monitor.find()
            print(mon, mon.name())
            print([m.name() for m in Monitor.find_all()])
            print(Monitor.wrap('left'), Monitor.wrap('nothing'), Monitor.wrap('monitor_0'))
            print([d.name() for d in Inventory.find_all()], Computer.find(), Computer.wrap('left'))
            print(Device.wrap('printer_0'), devices.Monitor is Monitor, cc.devices is devices, cc.Monitor is Monitor)
            try:
                from cc import nothing_here
            except ImportError:
                print('ImportError')
            """);
        assertEquals("""
            Monitor('right') right
            ['right', 'monitor_0']
            None None Monitor('monitor_0')
            ['left', 'top'] Computer('top') None
            Device('printer_0') True True True
            ImportError
            """, result.all());
    }

    @Test
    void callsMethodsWithArgumentsAndResults() {
        var result = run("""
            from cc import Monitor, Inventory, Computer, Printer
            mon = Monitor.find()
            mon.set_text_scale(0.5)
            print(mon.get_text_scale())
            w, h = mon.get_size()
            print(w, h, hex(mon.get_palette_colour(1)), mon.is_color())
            mon.write_at(2, 3, 'hi', 1, 32768)
            mon.setTextScale(1)
            print(hasattr(mon, 'no_such_method'), mon.call('getSize'))
            inv = Inventory.find()
            items = inv.list()
            print(sorted(items.keys()), items[1].name, items[1].count, items[2]['count'])
            d = inv.get_item_detail(1)
            print(d.display_name, d['maxCount'], inv.get_item_detail(9))
            print(inv.push_items(mon, 1, 2))
            print(Computer.find().get_id())
            p = Printer.find()
            print(p.new_page(), p.get_page_size(), p.get_ink_level())
            from cc import FluidStorage
            print([(f.name, f.amount) if f else None for f in FluidStorage.find().tanks()])
            """);
        assertEquals("""
            lua setTextScale 0.5
            0.5
            29 12 0xff8000 True
            lua setCursorPos 2 3
            lua setTextColour 1
            lua setBackgroundColour 32768
            lua write hi
            lua setTextScale 1
            False (29, 12)
            [1, 2] minecraft:dirt 3 64
            Dirt 64 None
            lua pushItems right 1 2 nil
            2
            7
            True (25, 21) 5
            [('minecraft:water', 1000), None, ('minecraft:lava', 5)]
            """, result.all());
    }

    @Test
    void pullsTypedEvents() {
        var result = run("""
            from cc import pull_event, pull_event_raw, Event, Monitor
            from cc import os as ccos
            mon = Monitor.find()
            ev = pull_event()
            print(ev.name, ev.key, ev.held, ev.x)
            ev = pull_event('char')
            print(ev.name, ev.ch)
            ev = pull_event('monitor_touch')
            print(ev.side, ev.x, ev.y, ev.side == mon.name())
            print(repr(ev))
            name, *rest = ev
            print(name, rest, ev[0], len(ev))
            ev = pull_event()
            print(ev.side, ev.channel, ev.reply_channel, ev.message, ev.distance)
            print(ccos.pull_event())
            ev = pull_event_raw()
            print(ev.name, ev.values)
            e = Event('paste', 'first', 'first\\nsecond')
            print(e.text.split(), Event('custom', 1, 2).values)
            """);
        assertEquals("""
            key 28 False None
            char a
            right 3 4 True
            Event('monitor_touch', side='right', x=3, y=4)
            monitor_touch ['right', 3, 4] monitor_touch 4
            back 5 6 {'hello': 'world'} 12.5
            ('timer', 5)
            terminate ()
            ['first', 'second'] (1, 2)
            """, result.all());
    }

    @Test
    void pullEventStopsOnTerminate() {
        var result = run("""
            from cc import pull_event
            while True:
                print(pull_event().name)
            """);
        assertEquals("key\nchar\nmonitor_touch\nmodem_message\ntimer\n", result.output());
        assertTrue(String.valueOf(result.error()).startsWith("Terminated"), result.all());
    }

    static String helpExample(String page, String title) {
        var start = page.indexOf(title + "\n");
        assertTrue(start >= 0, "no example in the help page");
        start += title.length() + 1;
        var end = page.indexOf("\n\n", start);
        return page.substring(start, end + 1);
    }

    @Test
    void theHelpPageExampleWorks() throws IOException {
        String page;
        try (var stream = PythonDevicesTest.class.getResourceAsStream("/data/computercraft/lua/rom/help/python.txt")) {
            page = new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        }
        var result = run(helpExample(page, "A monitor which marks where it is touched:"));
        assertEquals("""
            lua setTextScale 0.5
            lua clear
            lua setCursorPos 1 1
            lua setTextColour 16
            lua write Touch me
            lua setCursorPos 3 4
            lua write X
            """, result.output());
        assertTrue(String.valueOf(result.error()).startsWith("Terminated"), result.all());
    }

    @Test
    void clipboardIsInTheCcPackage() {
        var result = run("""
            from cc import clipboard
            import cc.clipboard
            print(clipboard.set('copied'), cc.clipboard is clipboard)
            """);
        assertEquals("lua clipboard copied\nTrue True\n", result.all());
    }
}
