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

public class RubyUnleashedTest {
    static final String FAKE_MACHINES = """
        local function log(...)
            local n, parts = select("#", ...), {}
            for i = 1, n do parts[i] = tostring((select(i, ...))) end
            print("lua " .. table.concat(parts, " "))
        end
        local lit = false
        local reactor = {
            ignite = function()
                if not fake_ignite then return false, "Needs deuterium" end
                lit = true
                log("ignite")
                return true
            end,
            isIgnited = function() return lit end,
            getTemperature = function() return 150 end,
            getStability = function() return 0.75 end,
            setFieldStrength = function(v) log("setFieldStrength", v) end,
            getFuel = function() return 420 end,
        }
        local solar = {
            getOutput = function() return 12 end,
            canSeeSky = function() return true end,
            getEnergyCapacity = function() return 10000 end,
        }
        local capacitor = {
            getFill = function() return 0.25 end,
            setOutput = function(side, on) log("setOutput", side, on) end,
            getOutput = function(side) return side == "north" end,
            getOutputs = function() return { north = true, south = false } end,
        }
        local processor = {
            reset = function(n) log("reset", n) end,
            h = function(q) log("h", q) end,
            cnot = function(c, t) log("cnot", c, t) end,
            rx = function(q, a) log("rx", q, a) end,
            measureAll = function() return "11" end,
            getProbabilities = function() return { 0.5, 0, 0, 0.5 } end,
            getAmplitudes = function() return { { re = 0.5, im = 0 }, { re = 0, im = -0.5 } } end,
            run = function(circuit) log("run", circuit) return { measurements = { 1, 1 }, gates = 3 } end,
            random = function(bits) return bits * 25 end,
        }
        local link = {
            isLinked = function() return true end,
            getPartner = function() return { x = 1, y = 64, z = -3, dimension = "minecraft:the_nether" } end,
            send = function(m) log("send", type(m) == "table" and m.hello or m) return true end,
            transferItems = function(limit) log("transferItems", limit) return 3 end,
            transferEnergy = function(amount) return math.floor(amount * 9 / 10) end,
            getItems = function() return { { slot = 2, name = "minecraft:diamond", count = 5 } } end,
        }
        local collider = {
            isRingComplete = function() return true end,
            getMaxEnergy = function() return 40 end,
            setBeamEnergy = function(t) log("setBeamEnergy", t) end,
            collide = function() return false, "No target in the collider" end,
            getLastCollision = function()
                return {
                    energy = 12.5, kind = "shower", consumed = true,
                    particles = { { name = "pion", px = 1.5, py = 0, pz = -2, energy = 3 } },
                }
            end,
        }
        local field = {
            setMode = function(m) log("setMode", m) end,
            getMode = function() return "levitate" end,
            setRadius = function(r) log("setRadius", r) end,
            setTargets = function(a, b, c) log("setTargets", a, b, c) end,
            getTargets = function() return { items = true, mobs = false, players = true } end,
            getStrength = function() return 1 end,
            getEntities = function()
                return { { name = "Zombie", type = "minecraft:zombie", x = 1, y = 0, z = -2, distance = 2.25 } }
            end,
        }
        local next_id = 0
        local ar = {
            clear = function() log("clear") end,
            addText = function(x, y, text, colour, scale)
                next_id = next_id + 1
                log("addText", x, y, text, colour, scale)
                return next_id
            end,
            addBar = function(x, y, w, h, value, colour, background)
                next_id = next_id + 1
                log("addBar", x, y, w, h, value, colour, background)
                return next_id
            end,
            setText = function(id, text) log("setText", id, text) end,
            setValue = function(id, value) log("setValue", id, value) end,
            setColour = function(id, colour) log("setColour", id, colour) end,
            remove = function(id) return id == 1 end,
            getSize = function() return 480, 270 end,
            getPlayers = function() return { "Steve" } end,
        }
        local devices = {
            solar_0 = { kind = "solar_panel", methods = solar },
            capacitor_0 = { kind = "capacitor", methods = capacitor },
            reactor_0 = { kind = "fusion_reactor", methods = reactor },
            qp_0 = { kind = "quantum_processor", methods = processor },
            link_0 = { kind = "quantum_link", methods = link },
            collider_0 = { kind = "particle_collider", methods = collider },
            field_0 = { kind = "field_generator", methods = field },
            ar_0 = { kind = "ar_controller", methods = ar },
        }
        local order = { "solar_0", "capacitor_0", "reactor_0", "qp_0", "link_0", "collider_0", "field_0", "ar_0" }
        peripheral = {
            getNames = function() return { table.unpack(order) } end,
            isPresent = function(name) return devices[name] ~= nil end,
            getType = function(name) return devices[name] and devices[name].kind end,
            hasType = function(name, kind)
                local d = devices[name]
                if not d then return nil end
                return d.kind == kind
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
        local timers = 0
        function os.startTimer() timers = timers + 1 log("startTimer", 1) return timers end
        local queue = {}
        function queue_events(...)
            for i = 1, select("#", ...) do queue[#queue + 1] = table.pack(table.unpack((select(i, ...)))) end
            queue[#queue + 1] = table.pack("terminate")
        end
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

    static final String MACHINE_EVENTS = """
        queue_events(
            { "fusion_ignited", "reactor_0" },
            { "fusion_quench", "reactor_0", "unstable" },
            { "fusion_low_fuel", "reactor_0", 80 },
            { "quantum_message", "link_0", { hello = "world" } },
            { "collision", "collider_0", {
                energy = 20, kind = "exotic", product = "cc:exotic_matter", consumed = true, particles = {},
            } },
            { "field_failed", "field_0", "no_power" },
            { "ar_viewer", "ar_0", "Steve", true }
        )
        """;

    private static LuaHarness.Result run(String driver, String ruby) {
        var compiled = new RubyCompiler().compile(ruby, "@/test.rb");
        var lua = compiled.lua();
        assertNotNull(lua, () -> LuaHarness.describe(compiled.diagnostics()));
        var level = "=".repeat(8);
        return LuaHarness.run(FAKE_MACHINES + driver + "\nlocal code = [" + level + "[" + lua + "]" + level + "]\n"
            + "assert(load(code, '@/test.rb'))()\n", "=driver");
    }

    @Test
    public void everyMachineHasItsMethods() {
        var result = run("", """
            solar = SolarPanel.find
            p solar, solar.get_output, solar.can_see_sky, solar.get_energy_capacity
            cap = Capacitor.wrap("capacitor_0")
            cap.set_output("north", true)
            p cap.get_output("north"), cap.get_output("up"), cap.get_outputs, cap.get_fill, CapacitorBank == Capacitor
            reactor = FusionReactor.find
            p reactor.ignite
            reactor.set_field_strength(0.6)
            p reactor.get_temperature, reactor.get_stability, reactor.get_fuel, reactor.ignited?
            qp = QuantumProcessor.find
            qp.reset(2)
            qp.h(0)
            qp.cnot(0, 1)
            qp.rx(1, 1.5)
            r = qp.run("h 0; cx 0 1; measure")
            p r.measurements, r.gates, r[:gates], qp.measure_all, qp.random(8)
            p qp.get_probabilities, qp.get_amplitudes
            re, im = qp.get_amplitudes[1]
            p re, im
            link = QuantumLink.find
            partner = link.get_partner
            p link.linked?, partner.dimension, partner.y, link.send({ "hello" => "there" }), link.transfer_items(5)
            p link.transfer_energy(100)
            item = link.get_items.first
            p item.name, item.count, item.slot
            col = ParticleCollider.find
            col.set_beam_energy(12.5)
            p col.is_ring_complete, col.ring_complete?, col.collide, col.get_max_energy
            c = col.get_last_collision
            p c.kind, c.energy, c.product, c.consumed, c.particles.first.name, c.particles.first.px
            fg = FieldGenerator.find
            fg.set_mode("levitate")
            fg.set_radius(4)
            fg.set_targets(true, false, true)
            t = fg.get_targets
            e = fg.get_entities.first
            p fg.get_mode, t.items, t.mobs, t.players, fg.get_strength, e.name, e.type, e.distance
            hud = ArController.find
            first = hud.add_text(10, 20, "Hi", 0xFF0000)
            bar = hud.add_bar(10, 30, 100, 8, 0.5, 0x00FF00)
            hud.set_value(bar, 0.75)
            hud.set_color(first, 0x0000FF)
            p first, bar, hud.remove(first), hud.remove(bar), hud.get_size, hud.get_players, ARController == ArController
            """);
        assertEquals("""
            #<SolarPanel solar_0>
            12
            true
            10000
            lua setOutput north true
            true
            false
            {"north" => true, "south" => false}
            0.25
            true
            [false, "Needs deuterium"]
            lua setFieldStrength 0.6
            150.0
            0.75
            420
            false
            lua reset 2
            lua h 0
            lua cnot 0 1
            lua rx 1 1.5
            lua run h 0; cx 0 1; measure
            [1, 1]
            3
            3
            "11"
            200
            [0.5, 0.0, 0.0, 0.5]
            [#<QuantumProcessor::Amplitude re=0.5 im=0.0>, #<QuantumProcessor::Amplitude re=0.0 im=-0.5>]
            0.0
            -0.5
            lua send there
            lua transferItems 5
            true
            "minecraft:the_nether"
            64
            true
            [3, nil]
            90
            "minecraft:diamond"
            5
            2
            lua setBeamEnergy 12.5
            [true, nil]
            true
            [false, "No target in the collider"]
            40.0
            "shower"
            12.5
            nil
            true
            "pion"
            1.5
            lua setMode levitate
            lua setRadius 4
            lua setTargets true false true
            "levitate"
            true
            false
            true
            1.0
            "Zombie"
            "minecraft:zombie"
            2.25
            lua addText 10 20 Hi 16711680 nil
            lua addBar 10 30 100 8 0.5 65280 nil
            lua setValue 2 0.75
            lua setColour 1 255
            1
            2
            true
            false
            [480, 270]
            ["Steve"]
            true
            """, result.all());
    }

    @Test
    public void machineEventsHaveTheirFields() {
        var result = run(MACHINE_EVENTS, """
            ev = pull_event("fusion_ignited")
            p ev.name, ev.side
            ev = pull_event
            p ev.side, ev.reason
            ev = pull_event
            p ev.fuel
            ev = pull_event
            p ev.side, ev.message
            ev = Event.pull
            r = ev.result
            p r.kind, r.energy, r.product, r.consumed, r.particles, r.class
            ev = pull_event
            p ev.side, ev.reason
            ev = pull_event
            p ev.player, ev.wearing, ev.wearing?, ev
            """);
        assertEquals("""
            "fusion_ignited"
            "reactor_0"
            "reactor_0"
            "unstable"
            80
            "link_0"
            {"hello" => "world"}
            "exotic"
            20.0
            "cc:exotic_matter"
            true
            []
            ParticleCollider::Collision
            "field_0"
            "no_power"
            "Steve"
            true
            true
            #<Event ar_viewer side="ar_0" player="Steve" wearing=true>
            """, result.all());
    }

    @Test
    public void theHelpPageExampleWorks() throws IOException {
        String page;
        try (var stream = RubyUnleashedTest.class.getResourceAsStream("/data/computercraft/lua/rom/help/ruby.txt")) {
            page = new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        }
        var title = "A fusion reactor with its readings on an AR lens:\n";
        var start = page.indexOf(title);
        assertTrue(start >= 0, "no example in the help page");
        start += title.length();
        var result = run("""
            fake_ignite = true
            queue_events(
                { "timer", 1 }, { "ar_viewer", "ar_0", "Steve", true }, { "timer", 2 },
                { "fusion_quench", "reactor_0", "cold" }
            )
            """, page.substring(start, page.indexOf("\n\n", start) + 1));
        assertEquals("""
            lua clear
            lua addBar 10 10 160 10 0 3394611 nil
            lua addText 10 24 Reactor 16777215 nil
            lua ignite
            lua setText 2 Lit
            lua startTimer 1
            lua setValue 1 0.75
            lua setText 2 150 million K
            lua startTimer 1
            lua setValue 1 0.75
            lua setText 2 150 million K
            lua startTimer 1
            lua setText 2 Stopped: cold
            """, result.all());
    }

    @Test
    public void ignitingWithoutFuelSaysWhy() {
        var result = run("", "ok, why = FusionReactor.find.ignite\np ok, why\n");
        assertEquals("false\n\"Needs deuterium\"\n", result.all());
    }
}
