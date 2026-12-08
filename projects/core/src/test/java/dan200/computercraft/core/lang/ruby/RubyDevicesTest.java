// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RubyDevicesTest {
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

    private static LuaHarness.Result run(String ruby) {
        var compiled = new RubyCompiler().compile(ruby, "@/test.rb");
        var lua = compiled.lua();
        assertNotNull(lua, () -> LuaHarness.describe(compiled.diagnostics()));
        var level = "=".repeat(8);
        return LuaHarness.run(FAKE_COMPUTER + "local code = [" + level + "[" + lua + "]" + level + "]\n"
            + "assert(load(code, '@/test.rb'))()\n", "=driver");
    }

    @Test
    public void findsAndWrapsDevices() {
        var result = run("""
            mon = Monitor.find
            puts mon.inspect, mon.name
            p Monitor.find_all.map(&:name)
            p Monitor.wrap("left"), Monitor.wrap(:nothing), Monitor.wrap("monitor_0")
            p Inventory.find_all.map(&:name), Computer.find, Computer.wrap("left")
            p Device.wrap("printer_0"), Monitor.new("right") == mon, mon.is_a?(Device)
            """);
        assertEquals("""
            #<Monitor right>
            right
            ["right", "monitor_0"]
            nil
            nil
            #<Monitor monitor_0>
            ["left", "top"]
            #<Computer top>
            nil
            #<Device printer_0>
            true
            true
            """, result.all());
    }

    @Test
    public void callsMethodsWithArgumentsAndResults() {
        var result = run("""
            mon = Monitor.find
            mon.set_text_scale(0.5)
            p mon.get_text_scale
            w, h = mon.get_size
            puts "#{w}x#{h} #{mon.get_palette_colour(1).to_s(16)} #{mon.colour?} #{mon.is_color}"
            mon.write_at(2, 3, "hi", 1, 32768)
            mon.setTextScale(1)
            p mon.respond_to?(:no_such_method), mon.respond_to?(:set_text_scale), mon.call("getSize")
            inv = Inventory.find
            items = inv.list
            p items.keys
            puts items[1].name, items[1].count, items[2]["count"]
            d = inv.get_item_detail(1)
            puts d.display_name, d[:maxCount]
            p inv.get_item_detail(9)
            p inv.push_items(mon, 1, 2)
            p Computer.find.get_id
            pr = Printer.find
            p pr.new_page, pr.get_page_size, pr.get_ink_level
            p FluidStorage.find.tanks.map { |f| f && [f.name, f.amount] }
            begin
              mon.not_a_method
            rescue NoMethodError => e
              puts e.message
            end
            """);
        assertEquals("""
            lua setTextScale 0.5
            0.5
            29x12 ff8000 true true
            lua setCursorPos 2 3
            lua setTextColour 1
            lua setBackgroundColour 32768
            lua write hi
            lua setTextScale 1
            false
            true
            [29, 12]
            [1, 2]
            minecraft:dirt
            3
            64
            Dirt
            64
            nil
            lua pushItems right 1 2
            2
            7
            true
            [25, 21]
            5
            [["minecraft:water", 1000], nil, ["minecraft:lava", 5]]
            undefined method 'not_a_method' for an instance of Monitor
            """, result.all());
    }

    @Test
    public void pullsTypedEvents() {
        var result = run("""
            mon = Monitor.find
            ev = pull_event
            p ev.name, ev.key, ev.held?, ev.x
            ev = Event.pull("char")
            p ev.ch
            ev = pull_event("monitor_touch")
            puts ev.side, ev.x, ev.y, ev.side == mon.name
            p ev, ev.to_a, ev[0], ev.type
            ev = pull_event
            p ev.side, ev.channel, ev.reply_channel, ev.message, ev.distance
            p Os.pull_event
            ev = pull_event_raw
            p ev.name, ev.values
            e = Event.new("paste", "first", "first\\nsecond")
            p e.text, Event.new(:custom, 1, 2).values
            """);
        assertEquals("""
            "key"
            28
            false
            nil
            "a"
            right
            3
            4
            true
            #<Event monitor_touch side="right" x=3 y=4>
            ["monitor_touch", "right", 3, 4]
            "monitor_touch"
            :monitor_touch
            "back"
            5
            6
            {"hello" => "world"}
            12.5
            ["timer", 5]
            "terminate"
            []
            "first\\nsecond"
            [1, 2]
            """, result.all());
    }

    @Test
    public void pullEventStopsOnTerminate() {
        var result = run("loop { puts pull_event.name }\n");
        assertEquals("key\nchar\nmonitor_touch\nmodem_message\ntimer\n", result.output());
        assertTrue(result.all().contains("Terminated"), result.all());
    }

    @Test
    public void theHelpPageExampleWorks() throws IOException {
        String page;
        try (var stream = RubyDevicesTest.class.getResourceAsStream("/data/computercraft/lua/rom/help/ruby.txt")) {
            page = new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        }
        var title = "A monitor which marks where it is touched:\n";
        var start = page.indexOf(title);
        assertTrue(start >= 0, "no example in the help page");
        start += title.length();
        var result = run(page.substring(start, page.indexOf("\n\n", start) + 1));
        assertEquals("""
            lua setTextScale 0.5
            lua clear
            lua setCursorPos 1 1
            lua setTextColour 16
            lua write Touch me
            lua setCursorPos 3 4
            lua write X
            """, result.output());
        assertTrue(result.all().contains("Terminated"), result.all());
    }

    @Test
    public void ownClassesWin() {
        var result = run("""
            class Monitor
              def self.find = :mine
            end
            Event = Struct.new(:name)
            p Monitor.find, Event.new("x").name
            """);
        assertEquals(":mine\n\"x\"\n", result.all());
    }
}
