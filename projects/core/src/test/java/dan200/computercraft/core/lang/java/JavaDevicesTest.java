// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JavaDevicesTest {
    static final String FAKE = """
        keys = { enter = 257, q = 81 }
        local devices = {
            left = { "monitor" },
            monitor_7 = { "monitor" },
            chest_0 = { "minecraft:chest", "inventory" },
            printer_1 = { "printer" },
        }
        local order = { "left", "monitor_7", "chest_0", "printer_1" }
        peripheral = {}
        function peripheral.getNames() return { table.unpack(order) } end
        function peripheral.hasType(name, ty)
            local d = devices[name]
            if not d then return nil end
            for _, t in ipairs(d) do if t == ty then return true end end
            return false
        end
        local answers = {
            getSize = { 39, 19 }, getCursorPos = { 3, 4 }, getTextScale = { 0.5 }, isColour = { true },
            getPaletteColour = { 1, 0.5, 0 }, pushItems = { 5 }, getPageSize = { 25, 21 }, newPage = { true },
            getInkLevel = { 7 },
            list = { { [1] = { name = "minecraft:stone", count = 64 }, [3] = { name = "minecraft:dirt", count = 2 } } },
        }
        function peripheral.call(name, method, ...)
            local args = table.pack(...)
            local parts = {}
            for i = 1, args.n do parts[i] = tostring(args[i]) end
            print("call " .. name .. "." .. method .. "(" .. table.concat(parts, ", ") .. ")")
            if method == "getItemDetail" then
                if args[1] == 1 then return { name = "minecraft:stone", count = 64, displayName = "Stone" } end
                return nil
            end
            local a = answers[method]
            if a then return table.unpack(a) end
            return nil
        end
        local queue = {}
        function os.queueEvent(...) queue[#queue + 1] = table.pack(...) end
        function os.pullEventRaw(filter)
            while true do
                local e = table.remove(queue, 1)
                if not e then error("no more events", 0) end
                if filter == nil or e[1] == filter then return table.unpack(e, 1, e.n) end
            end
        end
        function os.pullEvent(filter)
            local e = table.pack(os.pullEventRaw(filter))
            if e[1] == "terminate" then error("Terminated", 0) end
            return table.unpack(e, 1, e.n)
        end
        """;

    static final String UNLEASHED = """
        local machines = {
            solar_0 = "solar_panel", capacitor_0 = "capacitor", fusion_0 = "fusion_reactor", qpu_0 = "quantum_processor",
            link_0 = "quantum_link", collider_0 = "particle_collider", field_0 = "field_generator", ar_0 = "ar_controller",
        }
        local order = { "solar_0", "capacitor_0", "fusion_0", "qpu_0", "link_0", "collider_0", "field_0", "ar_0" }
        local answers = {
            solar_0 = { getOutput = { 40 }, getLight = { 15 }, canSeeSky = { true }, getEnergy = { 5000 } },
            capacitor_0 = {
                getEnergy = { 123456789012 }, getFill = { 0.25 }, getOutput = { true },
                getOutputs = { { north = true, up = false } },
            },
            fusion_0 = { ignite = { false, "Needs deuterium" }, getTemperature = { 150.5 }, getFuel = { 5000000000 } },
            qpu_0 = {
                run = { { measurements = { 1, "0110" }, gates = 7 } }, measure = { 1 }, random = { 123456 },
                getProbabilities = { { 0.5, 0.5 } }, getAmplitudes = { { { re = 0.5, im = 0 }, { re = 0, im = -0.5 } } },
            },
            link_0 = {
                send = { true }, transferItems = { 0, "No partner" }, transferEnergy = { 900 },
                getPartner = { { x = 1, y = 64, z = -3, dimension = "minecraft:the_nether" } },
                getItems = { { { slot = 2, name = "minecraft:diamond", count = 5 } } },
            },
            collider_0 = {
                isRingComplete = { false, "Gap at 3 64 7" }, collide = { true },
                getLastCollision = { {
                    energy = 4.5, kind = "transmutation", product = "minecraft:gold_ingot", consumed = true,
                    particles = { { name = "pion", px = 0.25, py = 0, pz = -1, energy = 1.5 } },
                } },
            },
            field_0 = {
                getMode = { "repel" }, getTargets = { { items = true, mobs = false, players = true } },
                getEntities = { { { name = "Zombie", type = "minecraft:zombie", x = 1.5, y = 0, z = -2, distance = 2.5 } } },
            },
            ar_0 = { addText = { 7 }, addBar = { 8 }, getSize = { 480, 270 }, getPlayers = { { "Steve", "Alex" } }, remove = { true } },
        }
        function peripheral.getNames() return { table.unpack(order) } end
        function peripheral.hasType(name, ty)
            if not machines[name] then return nil end
            return machines[name] == ty
        end
        function peripheral.call(name, method, ...)
            local args = table.pack(...)
            local parts = {}
            for i = 1, args.n do parts[i] = type(args[i]) == "table" and "table" or tostring(args[i]) end
            print("call " .. name .. "." .. method .. "(" .. table.concat(parts, ", ") .. ")")
            local a = answers[name] and answers[name][method]
            if a then return table.unpack(a, 1, #a) end
            return nil
        end
        os.queueEvent("fusion_ignited", "fusion_0")
        os.queueEvent("fusion_quench", "fusion_0", "unstable")
        os.queueEvent("fusion_low_fuel", "fusion_0", 120)
        os.queueEvent("quantum_message", "link_0", { text = "hi" })
        os.queueEvent("collision", "collider_0", {
            energy = 2.5, kind = "shower", consumed = false, particles = { { name = "muon", px = 0, py = 1, pz = 0, energy = 0.5 } },
        })
        os.queueEvent("field_failed", "field_0", "no_power")
        os.queueEvent("ar_viewer", "ar_0", "Steve", true)
        """;

    private static LuaHarness.Result run(String body) {
        return run(FAKE, body);
    }

    private static LuaHarness.Result run(String prelude, String body) {
        var source = "import cc.*;\nimport java.util.*;\n\npublic class Main {\n    public static void main(String[] args) throws Exception {\n"
            + body + "\n    }\n}\n";
        var result = JavaTestSupport.compile(source);
        var lua = result.lua();
        assertNotNull(lua, () -> LuaHarness.describe(result.diagnostics()));
        return LuaHarness.run(prelude + "\n" + lua, JavaTestSupport.CHUNK);
    }

    @Test
    public void findsAndCallsAMonitor() {
        var r = run("""
            Monitor mon = Monitor.find();
            System.out.println(mon.getName() + " " + mon);
            mon.setTextScale(0.5);
            mon.write("hi");
            int[] size = mon.getSize();
            System.out.println(size[0] + "x" + size[1]);
            System.out.println(mon.getTextScale() + " " + mon.isColour() + " " + mon.isColor());
            System.out.println(mon.getPaletteColour(Colors.ORANGE) == 0xFF8000);
            mon.setTextColor(Colors.RED);
            mon.writeAt(2, 3, "ok", Colors.WHITE, Colors.BLACK);
            System.out.println(Monitor.findAll().length);
            System.out.println(Monitor.wrap("monitor_7").name());
            System.out.println(Monitor.wrap("chest_0") == null);
            System.out.println(Monitor.wrap("nothing") == null);
            System.out.println(mon.equals(Monitor.wrap("left")));
            Object[] pos = mon.call("getCursorPos");
            System.out.println(pos.length + " " + pos[0] + " " + pos[1]);
            Device d = mon;
            System.out.println(d instanceof Monitor);
            try {
                Monitor gone = Monitor.wrap("nothing");
                gone.write("x");
            } catch (NullPointerException ex) {
                System.out.println("NullPointerException");
            }
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            left Monitor(left)
            call left.setTextScale(0.5)
            call left.write(hi)
            call left.getSize()
            39x19
            call left.getTextScale()
            call left.isColour()
            call left.isColour()
            0.5 true true
            call left.getPaletteColour(2)
            true
            call left.setTextColour(16384)
            call left.setCursorPos(2, 3)
            call left.setTextColour(1)
            call left.setBackgroundColour(32768)
            call left.write(ok)
            2
            monitor_7
            true
            true
            true
            call left.getCursorPos()
            2 3 4
            true
            NullPointerException
            """, r.output());
    }

    @Test
    public void usesAnInventoryAndAPrinter() {
        var r = run("""
            Inventory chest = Inventory.find();
            System.out.println(chest.getName());
            Map<Integer, Item> items = chest.list();
            for (var e : items.entrySet()) System.out.println(e.getKey() + " " + e.getValue().name + " " + e.getValue().count);
            Item first = chest.getItemDetail(1);
            System.out.println(first.getName() + " " + first.getCount() + " " + first.details.get("displayName"));
            System.out.println(chest.getItemDetail(2) == null);
            System.out.println(chest.pushItems("printer_1", 1, 8));
            System.out.println(EnergyStorage.find() == null);
            Printer printer = Printer.wrap("printer_1");
            System.out.println(printer.newPage() + " " + printer.getInkLevel());
            int[] page = printer.getPageSize();
            System.out.println(page[0] + "x" + page[1]);
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            chest_0
            call chest_0.list()
            1 minecraft:stone 64
            3 minecraft:dirt 2
            call chest_0.getItemDetail(1)
            minecraft:stone 64 Stone
            call chest_0.getItemDetail(2)
            true
            call chest_0.pushItems(printer_1, 1, 8)
            5
            true
            call printer_1.newPage()
            call printer_1.getInkLevel()
            true 7
            call printer_1.getPageSize()
            25x21
            """, r.output());
    }

    @Test
    public void eventsHaveTypedFields() {
        var r = run("""
            Os.queueEvent("monitor_touch", "left", 5, 7);
            Os.queueEvent("key", 257, true);
            Os.queueEvent("char", "q");
            Os.queueEvent("modem_message", "back", 10, 20, "hello", 4.5);
            Os.queueEvent("mystery", "a", 2);
            Os.queueEvent("timer", 3);
            Event e = Event.pull();
            if (e.name.equals("monitor_touch")) System.out.println(e.side + " " + e.x + " " + e.y + " " + e.getX());
            e = Event.pull();
            System.out.println(e.name + " " + e.key + " " + e.held + " " + (e.key == Keys.ENTER));
            e = Event.pull();
            System.out.println(e.ch.equals("q") + " " + e.getCh());
            e = Event.pull();
            System.out.println(e.side + " " + e.channel + " " + e.replyChannel + " " + e.message + " " + e.distance);
            e = Event.pull("timer");
            System.out.println(e.name + " " + e.id + " " + e.values.length);
            Os.queueEvent("mystery", "a", 2);
            e = Event.pull();
            System.out.println(e + " " + e.values[0] + " " + e.values[1] + " " + e.is("mystery"));
            switch (e.name) {
                case "mystery" -> System.out.println("switch ok");
                default -> System.out.println("switch wrong");
            }
            Os.queueEvent("terminate");
            System.out.println(Event.pullRaw().name);
            Os.queueEvent("probe", "x");
            Object[] old = Os.pullEvent();
            System.out.println(old[0] + " " + old[1] + " " + old.length);
            Os.queueEvent("terminate");
            Event.pull();
            System.out.println("not reached");
            """);
        assertEquals("""
            left 5 7 5
            key 257 true true
            true q
            back 10 20 hello 4.5
            timer 3 1
            Event[mystery, a, 2] a 2 true
            switch ok
            terminate
            probe x 2
            """, r.output());
        assertTrue(String.valueOf(r.error()).startsWith("Terminated"), r::all);
    }

    @Test
    public void usesTheUnleashedMachines() {
        var r = run(FAKE + UNLEASHED, """
            SolarPanel solar = SolarPanel.find();
            System.out.println(solar.getName() + " " + solar.getOutput() + " " + solar.getLight() + " " + solar.canSeeSky() + " " + solar.getEnergy());
            Capacitor bank = Capacitor.wrap("capacitor_0");
            long stored = bank.getEnergy();
            System.out.println(stored + " " + (stored > Integer.MAX_VALUE) + " " + bank.getFill());
            bank.setOutput("north", true);
            System.out.println(bank.getOutput("north") + " " + bank.getOutputs().get("north") + " " + bank.getOutputs().get("up"));
            FusionReactor reactor = FusionReactor.find();
            Object[] lit = reactor.ignite();
            System.out.println(lit[0] + " " + lit[1] + " " + lit.length);
            reactor.setInjectionRate(0.5);
            System.out.println(reactor.getTemperature() + " " + reactor.getFuel());
            QuantumProcessor qpu = QuantumProcessor.find();
            qpu.reset(2);
            qpu.h(0);
            qpu.cnot(0, 1);
            qpu.rx(1, 0.5);
            CircuitResult result = qpu.run("h 0; cnot 0 1; measure 0; measureall");
            System.out.println(result.measurements + " " + result.gates + " " + result);
            System.out.println(qpu.measure(0) + " " + qpu.random(16) + " " + Arrays.toString(qpu.getProbabilities()));
            List<Amplitude> amps = qpu.getAmplitudes();
            System.out.println(amps.size() + " " + amps.get(0).re + " " + amps.get(1).getIm() + " " + amps.get(1));
            QuantumLink link = QuantumLink.find();
            System.out.println(link.send(Map.of("text", "hi")));
            Partner partner = link.getPartner();
            System.out.println(partner.x + " " + partner.y + " " + partner.z + " " + partner.dimension);
            Object[] moved = link.transferItems(4);
            System.out.println(moved[0] + " " + moved[1]);
            System.out.println(link.transferEnergy(1000L));
            Item stack = link.getItems().get(0);
            System.out.println(stack.slot + " " + stack.name + " " + stack.count);
            ParticleCollider collider = ParticleCollider.find();
            Object[] ring = collider.isRingComplete();
            System.out.println(ring[0] + " " + ring[1]);
            collider.setBeamEnergy(4.5);
            System.out.println(collider.collide()[0]);
            Collision last = collider.getLastCollision();
            System.out.println(last.kind + " " + last.energy + " " + last.product + " " + last.consumed + " " + last.particles.get(0).name + " " + last.particles.get(0).px);
            FieldGenerator field = FieldGenerator.find();
            field.setMode("repel");
            field.setTargets(true, false, true);
            FieldTargets targets = field.getTargets();
            System.out.println(field.getMode() + " " + targets.items + " " + targets.mobs + " " + targets.players);
            FieldEntity zombie = field.getEntities().get(0);
            System.out.println(zombie.name + " " + zombie.type + " " + zombie.distance + " " + zombie);
            ArController ar = ArController.find();
            int id = ar.addText(10, 20, "Core temp", 0xFF0000, 2);
            int bar = ar.addBar(10, 40, 100, 8, 0.75);
            ar.setText(id, "Core 150 MK");
            ar.setColor(bar, 0x00FF00);
            int[] size = ar.getSize();
            System.out.println(id + " " + bar + " " + size[0] + "x" + size[1] + " " + String.join(",", ar.getPlayers()) + " " + ar.remove(id));
            System.out.println(SolarPanel.findAll().length + " " + (Monitor.find() == null) + " " + (ArController.wrap("fusion_0") == null));
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            call solar_0.getOutput()
            call solar_0.getLight()
            call solar_0.canSeeSky()
            call solar_0.getEnergy()
            solar_0 40 15 true 5000
            call capacitor_0.getEnergy()
            call capacitor_0.getFill()
            123456789012 true 0.25
            call capacitor_0.setOutput(north, true)
            call capacitor_0.getOutput(north)
            call capacitor_0.getOutputs()
            call capacitor_0.getOutputs()
            true true false
            call fusion_0.ignite()
            false Needs deuterium 2
            call fusion_0.setInjectionRate(0.5)
            call fusion_0.getTemperature()
            call fusion_0.getFuel()
            150.5 5000000000
            call qpu_0.reset(2)
            call qpu_0.h(0)
            call qpu_0.cnot(0, 1)
            call qpu_0.rx(1, 0.5)
            call qpu_0.run(h 0; cnot 0 1; measure 0; measureall)
            [1, 0110] 7 CircuitResult[measurements=[1, 0110], gates=7]
            call qpu_0.measure(0)
            call qpu_0.random(16)
            call qpu_0.getProbabilities()
            1 123456 [0.5, 0.5]
            call qpu_0.getAmplitudes()
            2 0.5 -0.5 Amplitude[re=0.0, im=-0.5]
            call link_0.send(table)
            true
            call link_0.getPartner()
            1 64 -3 minecraft:the_nether
            call link_0.transferItems(4)
            0 No partner
            call link_0.transferEnergy(1000)
            900
            call link_0.getItems()
            2 minecraft:diamond 5
            call collider_0.isRingComplete()
            false Gap at 3 64 7
            call collider_0.setBeamEnergy(4.5)
            call collider_0.collide()
            true
            call collider_0.getLastCollision()
            transmutation 4.5 minecraft:gold_ingot true pion 0.25
            call field_0.setMode(repel)
            call field_0.setTargets(true, false, true)
            call field_0.getTargets()
            call field_0.getMode()
            repel true false true
            call field_0.getEntities()
            Zombie minecraft:zombie 2.5 FieldEntity[name=Zombie, type=minecraft:zombie, x=1.5, y=0.0, z=-2.0, distance=2.5]
            call ar_0.addText(10, 20, Core temp, 16711680, 2)
            call ar_0.addBar(10, 40, 100, 8, 0.75)
            call ar_0.setText(7, Core 150 MK)
            call ar_0.setColour(8, 65280)
            call ar_0.getSize()
            call ar_0.getPlayers()
            call ar_0.remove(7)
            7 8 480x270 Steve,Alex true
            1 true true
            """, r.output());
    }

    @Test
    public void unleashedEventsHaveTypedFields() {
        var r = run(FAKE + UNLEASHED, """
            Event e = Event.pull();
            System.out.println(e.name + " " + e.side);
            e = Event.pull();
            System.out.println(e.name + " " + e.side + " " + e.reason);
            e = Event.pull();
            System.out.println(e.name + " " + e.fuel + " " + e.getFuel());
            e = Event.pull();
            System.out.println(e.name + " " + e.side + " " + e.message);
            e = Event.pull();
            System.out.println(e.name + " " + e.result.kind + " " + e.result.energy + " " + e.result.particles.get(0).name + " " + e.getResult().consumed);
            e = Event.pull("ar_viewer");
            System.out.println(e.name + " " + e.side + " " + e.player + " " + e.wearing + " " + e.isWearing() + " " + e.reason);
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            fusion_ignited fusion_0
            fusion_quench fusion_0 unstable
            fusion_low_fuel 120 120
            quantum_message link_0 {text=hi}
            collision shower 2.5 muon false
            ar_viewer ar_0 Steve true true null
            """, r.output());

        var failed = run(FAKE + UNLEASHED, """
            Event e = Event.pull("field_failed");
            System.out.println(e.name + " " + e.side + " " + e.reason + " " + e.values.length);
            """);
        assertNull(failed.error(), failed::all);
        assertEquals("field_failed field_0 no_power 2\n", failed.output());
    }

    @Test
    public void wrongArgumentTypesAreCompileErrors() {
        var program = """
            import cc.*;

            public class Main {
                public static void main(String[] args) {
                    Monitor mon = Monitor.find();
                    mon.setTextScale("big");
                }
            }
            """;
        assertEquals("6:26: incompatible types: String cannot be converted to double",
            JavaTestSupport.firstError(JavaTestSupport.compile(program)));

        var wrongType = """
            import cc.*;

            public class Main {
                public static void main(String[] args) {
                    Monitor mon = Peripheral.find("monitor");
                }
            }
            """;
        assertEquals("5:38: incompatible types: LuaObject cannot be converted to Monitor",
            JavaTestSupport.firstError(JavaTestSupport.compile(wrongType)));

        var wrongEvent = """
            import cc.*;

            public class Main {
                public static void main(String[] args) {
                    Event e = Os.pullEvent();
                }
            }
            """;
        assertEquals("5:31: incompatible types: Object[] cannot be converted to Event",
            JavaTestSupport.firstError(JavaTestSupport.compile(wrongEvent)));

        var construct = """
            import cc.*;

            public class Main {
                public static void main(String[] args) {
                    Monitor m = new Monitor();
                }
            }
            """;
        assertEquals("5:21: Monitor() has private access in Monitor",
            JavaTestSupport.firstError(JavaTestSupport.compile(construct)));
    }
}
