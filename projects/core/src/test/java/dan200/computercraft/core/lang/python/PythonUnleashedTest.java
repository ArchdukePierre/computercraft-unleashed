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

class PythonUnleashedTest {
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

    private static LuaHarness.Result run(String driver, String source) {
        return PyHarness.run("/test.py", Map.of("/test.py", source), List.of(), FAKE_MACHINES + driver);
    }

    @Test
    void everyMachineHasItsMethods() {
        var result = run("", """
            from cc import SolarPanel, Capacitor, CapacitorBank, FusionReactor, QuantumProcessor, QuantumLink
            from cc import ParticleCollider, FieldGenerator, ArController, ARController
            solar = SolarPanel.find()
            print(solar, solar.get_output(), solar.can_see_sky(), solar.get_energy_capacity())
            cap = Capacitor.wrap('capacitor_0')
            cap.set_output('north', True)
            print(cap.get_output('north'), cap.get_output('up'), sorted(cap.get_outputs().items()), cap.get_fill(),
                  CapacitorBank is Capacitor, Capacitor.wrap('solar_0'))
            reactor = FusionReactor.find()
            print(reactor.ignite())
            reactor.set_field_strength(0.6)
            print(reactor.get_temperature(), reactor.get_stability(), reactor.get_fuel(), reactor.is_ignited())
            qp = QuantumProcessor.find()
            qp.reset(2)
            qp.h(0)
            qp.cnot(0, 1)
            qp.rx(1, 1.5)
            r = qp.run('h 0; cx 0 1; measure')
            print(r.measurements, r.gates, r['gates'], qp.measure_all(), qp.random(8))
            print(qp.get_probabilities(), qp.get_amplitudes())
            re, im = qp.get_amplitudes()[1]
            print(re, im, abs(qp.get_amplitudes()[0]))
            link = QuantumLink.find()
            partner = link.get_partner()
            print(link.is_linked(), partner.dimension, partner.y, link.send({'hello': 'there'}), link.transfer_items(5),
                  link.transfer_energy(100))
            item = link.get_items()[0]
            print(item.name, item.count, item.slot)
            col = ParticleCollider.find()
            col.set_beam_energy(12.5)
            print(col.is_ring_complete(), col.collide(), col.get_max_energy())
            c = col.get_last_collision()
            print(c.kind, c.energy, c.product, c.consumed, c.particles[0].name, c.particles[0].px)
            fg = FieldGenerator.find()
            fg.set_mode('levitate')
            fg.set_radius(4)
            fg.set_targets(items=True, players=True)
            t = fg.get_targets()
            e = fg.get_entities()[0]
            print(fg.get_mode(), t.items, t.mobs, t.players, fg.get_strength(), e.name, e.type, e.distance)
            hud = ArController.find()
            first = hud.add_text(10, 20, 'Hi', 0xFF0000)
            bar = hud.add_bar(10, 30, 100, 8, 0.5, color=0x00FF00)
            hud.set_value(bar, 0.75)
            hud.set_color(first, 0x0000FF)
            print(first, bar, hud.remove(first), hud.remove(bar), hud.get_size(), hud.get_players(),
                  ARController is ArController)
            """);
        assertEquals("""
            SolarPanel('solar_0') 12 True 10000
            lua setOutput north true
            True False [('north', True), ('south', False)] 0.25 True None
            (False, 'Needs deuterium')
            lua setFieldStrength 0.6
            150.0 0.75 420 False
            lua reset 2
            lua h 0
            lua cnot 0 1
            lua rx 1 1.5
            lua run h 0; cx 0 1; measure
            [1, 1] 3 3 11 200
            [0.5, 0.0, 0.0, 0.5] [Amplitude(re=0.5, im=0.0), Amplitude(re=0.0, im=-0.5)]
            0.0 -0.5 0.5
            lua send there
            lua transferItems 5
            True minecraft:the_nether 64 True (3, None) 90
            minecraft:diamond 5 2
            lua setBeamEnergy 12.5
            (True, None) (False, 'No target in the collider') 40.0
            shower 12.5 None True pion 1.5
            lua setMode levitate
            lua setRadius 4
            lua setTargets true false true
            levitate True False True 1.0 Zombie minecraft:zombie 2.25
            lua addText 10 20 Hi 16711680 nil
            lua addBar 10 30 100 8 0.5 65280 nil
            lua setValue 2 0.75
            lua setColour 1 255
            1 2 True False (480, 270) ['Steve'] True
            """, result.all());
    }

    @Test
    void machineEventsHaveTheirFields() {
        var result = run(MACHINE_EVENTS, """
            from cc import pull_event
            ev = pull_event('fusion_ignited')
            print(ev.name, ev.side)
            ev = pull_event()
            print(ev.name, ev.side, ev.reason)
            ev = pull_event()
            print(ev.name, ev.fuel)
            ev = pull_event()
            print(ev.name, ev.side, ev.message)
            ev = pull_event()
            r = ev.result
            print(ev.name, r.kind, r.energy, r.product, r.consumed, r.particles)
            ev = pull_event()
            print(ev.name, ev.side, ev.reason)
            ev = pull_event()
            print(ev.name, ev.player, ev.wearing, repr(ev))
            """);
        assertEquals("""
            fusion_ignited reactor_0
            fusion_quench reactor_0 unstable
            fusion_low_fuel 80
            quantum_message link_0 {'hello': 'world'}
            collision exotic 20.0 cc:exotic_matter True []
            field_failed field_0 no_power
            ar_viewer Steve True Event('ar_viewer', side='ar_0', player='Steve', wearing=True)
            """, result.all());
    }

    @Test
    void theHelpPageExampleWorks() throws IOException {
        String page;
        try (var stream = PythonUnleashedTest.class.getResourceAsStream("/data/computercraft/lua/rom/help/python.txt")) {
            page = new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        }
        var example = PythonDevicesTest.helpExample(page, "A fusion reactor with its readings on an AR lens:");
        var result = run("""
            fake_ignite = true
            queue_events(
                { "timer", 1 }, { "ar_viewer", "ar_0", "Steve", true }, { "timer", 2 },
                { "fusion_quench", "reactor_0", "cold" }
            )
            """, example);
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
    void ignitingWithoutFuelSaysWhy() {
        var result = run("", """
            from cc import FusionReactor
            ok, why = FusionReactor.find().ignite()
            print(ok, why)
            """);
        assertEquals("False Needs deuterium\n", result.all());
    }
}
