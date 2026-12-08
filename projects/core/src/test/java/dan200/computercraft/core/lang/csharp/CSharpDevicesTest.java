// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CSharpDevicesTest {
    static final String FAKE = """
        keys = { enter = 257, q = 81 }
        colors = { white = 1, orange = 2, red = 16384, black = 32768 }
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
        var source = "using System;\nusing System.Collections.Generic;\nusing CC;\n\nclass Program\n{\n    static void Main(string[] args)\n    {\n"
            + body + "\n    }\n}\n";
        var result = CSharpTestSupport.compile(source);
        var lua = result.lua();
        assertNotNull(lua, () -> LuaHarness.describe(result.diagnostics()));
        return LuaHarness.run(prelude + "\n" + lua, CSharpTestSupport.CHUNK);
    }

    @Test
    public void findsAndCallsAMonitor() {
        var r = run("""
            Monitor mon = Monitor.Find();
            Console.WriteLine(mon.Name + " " + mon.GetName() + " " + mon);
            mon.SetTextScale(0.5);
            mon.Write("hi");
            var (w, h) = mon.GetSize();
            Console.WriteLine($"{w}x{h}");
            Console.WriteLine(mon.GetTextScale() + " " + mon.IsColour() + " " + mon.IsColor());
            Console.WriteLine(mon.GetPaletteColour(Colors.Orange) == 0xFF8000);
            mon.SetTextColor(Colors.Red);
            mon.WriteAt(2, 3, "ok", Colors.White, Colors.Black);
            Console.WriteLine(Monitor.FindAll().Length);
            Console.WriteLine(Monitor.Wrap("monitor_7").Name);
            Console.WriteLine(Monitor.Wrap("chest_0") == null);
            Console.WriteLine(Monitor.Wrap("nothing") == null);
            Console.WriteLine(mon.Equals(Monitor.Wrap("left")));
            object[] pos = mon.Call("getCursorPos");
            Console.WriteLine(pos.Length + " " + pos[0] + " " + pos[1]);
            var p = mon.GetCursorPos();
            Console.WriteLine(p.X + "," + p.Y);
            Device d = mon;
            Console.WriteLine(d is Monitor);
            try
            {
                Monitor gone = Monitor.Wrap("nothing");
                gone.Write("x");
            }
            catch (NullReferenceException)
            {
                Console.WriteLine("NullReferenceException");
            }
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            left left Monitor(left)
            call left.setTextScale(0.5)
            call left.write(hi)
            call left.getSize()
            39x19
            call left.getTextScale()
            call left.isColour()
            call left.isColour()
            0.5 True True
            call left.getPaletteColour(2)
            True
            call left.setTextColour(16384)
            call left.setCursorPos(2, 3)
            call left.setTextColour(1)
            call left.setBackgroundColour(32768)
            call left.write(ok)
            2
            monitor_7
            True
            True
            True
            call left.getCursorPos()
            2 3 4
            call left.getCursorPos()
            3,4
            True
            NullReferenceException
            """, r.output());
    }

    @Test
    public void usesAnInventoryAndAPrinter() {
        var r = run("""
            Inventory chest = Inventory.Find();
            Console.WriteLine(chest.Name);
            Dictionary<int, Item> items = chest.List();
            foreach (var kv in items) Console.WriteLine(kv.Key + " " + kv.Value.Name + " " + kv.Value.Count);
            Item first = chest.GetItemDetail(1);
            Console.WriteLine(first.Name + " " + first.Count + " " + first.Details["displayName"] + " " + first);
            Console.WriteLine(chest.GetItemDetail(2) == null);
            Console.WriteLine(chest.PushItems("printer_1", 1, 8));
            Console.WriteLine(EnergyStorage.Find() == null);
            Printer printer = Printer.Wrap("printer_1");
            Console.WriteLine(printer.NewPage() + " " + printer.GetInkLevel());
            var page = printer.GetPageSize();
            Console.WriteLine(page.Width + "x" + page.Height);
            try
            {
                Commands.Exec("say hi");
            }
            catch (LuaException e)
            {
                Console.WriteLine(e.Message);
            }
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            chest_0
            call chest_0.list()
            1 minecraft:stone 64
            3 minecraft:dirt 2
            call chest_0.getItemDetail(1)
            minecraft:stone 64 Stone Item { Name = minecraft:stone, Count = 64 }
            call chest_0.getItemDetail(2)
            True
            call chest_0.pushItems(printer_1, 1, 8)
            5
            True
            call printer_1.newPage()
            call printer_1.getInkLevel()
            True 7
            call printer_1.getPageSize()
            25x21
            No commands API on this computer (commands.exec)
            """, r.output());
    }

    @Test
    public void eventsHaveTypedFields() {
        var r = run("""
            Os.QueueEvent("monitor_touch", "left", 5, 7);
            Os.QueueEvent("key", 257, true);
            Os.QueueEvent("char", "q");
            Os.QueueEvent("modem_message", "back", 10, 20, "hello", 4.5);
            Os.QueueEvent("mystery", "a", 2);
            Os.QueueEvent("timer", 3);
            Event ev = Event.Pull();
            if (ev.Name == "monitor_touch") Console.WriteLine(ev.Side + " " + ev.X + " " + ev.Y);
            ev = Event.Pull();
            Console.WriteLine(ev.Name + " " + ev.Key + " " + ev.Held + " " + (ev.Key == Keys.Enter));
            ev = Event.Pull();
            Console.WriteLine((ev.Ch == "q") + " " + ev.Ch);
            ev = Event.Pull();
            Console.WriteLine(ev.Side + " " + ev.Channel + " " + ev.ReplyChannel + " " + ev.Message + " " + ev.Distance + " " + ev.Distance.HasValue);
            ev = Event.Pull("timer");
            Console.WriteLine(ev.Name + " " + ev.Id + " " + ev.Values.Length);
            Os.QueueEvent("mystery", "a", 2);
            ev = Event.Pull();
            Console.WriteLine(ev + " " + ev.Values[0] + " " + ev.Values[1] + " " + ev.Is("mystery"));
            switch (ev.Name)
            {
                case "mystery": Console.WriteLine("switch ok"); break;
                default: Console.WriteLine("switch wrong"); break;
            }
            Os.QueueEvent("terminate");
            Console.WriteLine(Event.PullRaw().Name);
            Os.QueueEvent("probe", "x");
            object[] old = Os.PullEvent();
            Console.WriteLine(old[0] + " " + old[1] + " " + old.Length);
            Os.QueueEvent("terminate");
            Event.Pull();
            Console.WriteLine("not reached");
            """);
        assertEquals("""
            left 5 7
            key 257 True True
            True q
            back 10 20 hello 4.5 True
            timer 3 1
            Event(mystery, a, 2) a 2 True
            switch ok
            terminate
            probe x 2
            """, r.output());
        assertTrue(String.valueOf(r.error()).startsWith("Terminated"), r::all);
    }

    @Test
    public void usesTheUnleashedMachines() {
        var r = run(FAKE + UNLEASHED, """
            SolarPanel solar = SolarPanel.Find();
            Console.WriteLine(solar.Name + " " + solar.GetOutput() + " " + solar.GetLight() + " " + solar.CanSeeSky() + " " + solar.GetEnergy());
            Capacitor bank = Capacitor.Wrap("capacitor_0");
            long stored = bank.GetEnergy();
            Console.WriteLine(stored + " " + (stored > int.MaxValue) + " " + bank.GetFill());
            bank.SetOutput("north", true);
            Console.WriteLine(bank.GetOutput("north") + " " + bank.GetOutputs()["north"] + " " + bank.GetOutputs()["up"]);
            FusionReactor reactor = FusionReactor.Find();
            var (ok, error) = reactor.Ignite();
            Console.WriteLine(ok + " " + error);
            reactor.SetInjectionRate(0.5);
            Console.WriteLine(reactor.GetTemperature() + " " + reactor.GetFuel());
            QuantumProcessor qpu = QuantumProcessor.Find();
            qpu.Reset(2);
            qpu.H(0);
            qpu.Cnot(0, 1);
            qpu.Rx(1, 0.5);
            CircuitResult result = qpu.Run("h 0; cnot 0 1; measure 0; measureall");
            Console.WriteLine(string.Join(",", result.Measurements) + " " + result.Gates);
            Console.WriteLine(qpu.Measure(0) + " " + qpu.Random(16) + " " + string.Join(",", qpu.GetProbabilities()));
            List<Amplitude> amps = qpu.GetAmplitudes();
            Console.WriteLine(amps.Count + " " + amps[0].Re + " " + amps[1].Im + " " + amps[1]);
            QuantumLink link = QuantumLink.Find();
            Console.WriteLine(link.Send(new Dictionary<string, string> { ["text"] = "hi" }));
            Partner partner = link.GetPartner();
            Console.WriteLine(partner.X + " " + partner.Y + " " + partner.Z + " " + partner.Dimension + " " + partner);
            var moved = link.TransferItems(4);
            Console.WriteLine(moved.Count + " " + moved.Error);
            Console.WriteLine(link.TransferEnergy(1000L));
            Item stack = link.GetItems()[0];
            Console.WriteLine(stack.Slot + " " + stack.Name + " " + stack.Count);
            ParticleCollider collider = ParticleCollider.Find();
            var ring = collider.IsRingComplete();
            Console.WriteLine(ring.Ok + " " + ring.Problem);
            collider.SetBeamEnergy(4.5);
            Console.WriteLine(collider.Collide().Ok);
            Collision last = collider.GetLastCollision();
            Console.WriteLine(last.Kind + " " + last.Energy + " " + last.Product + " " + last.Consumed + " " + last.Particles[0].Name + " " + last.Particles[0].Px);
            FieldGenerator field = FieldGenerator.Find();
            field.SetMode("repel");
            field.SetTargets(true, false, true);
            FieldTargets targets = field.GetTargets();
            Console.WriteLine(field.GetMode() + " " + targets.Items + " " + targets.Mobs + " " + targets.Players);
            FieldEntity zombie = field.GetEntities()[0];
            Console.WriteLine(zombie.Name + " " + zombie.Type + " " + zombie.Distance + " " + zombie);
            ArController ar = ArController.Find();
            int id = ar.AddText(10, 20, "Core temp", 0xFF0000, 2);
            int bar = ar.AddBar(10, 40, 100, 8, 0.75);
            ar.SetText(id, "Core 150 MK");
            ar.SetColor(bar, 0x00FF00);
            var (w, h) = ar.GetSize();
            Console.WriteLine(id + " " + bar + " " + w + "x" + h + " " + string.Join(",", ar.GetPlayers()) + " " + ar.Remove(id));
            Console.WriteLine(SolarPanel.FindAll().Length + " " + (Monitor.Find() == null) + " " + (ArController.Wrap("fusion_0") == null));
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            call solar_0.getOutput()
            call solar_0.getLight()
            call solar_0.canSeeSky()
            call solar_0.getEnergy()
            solar_0 40 15 True 5000
            call capacitor_0.getEnergy()
            call capacitor_0.getFill()
            123456789012 True 0.25
            call capacitor_0.setOutput(north, true)
            call capacitor_0.getOutput(north)
            call capacitor_0.getOutputs()
            call capacitor_0.getOutputs()
            True True False
            call fusion_0.ignite()
            False Needs deuterium
            call fusion_0.setInjectionRate(0.5)
            call fusion_0.getTemperature()
            call fusion_0.getFuel()
            150.5 5000000000
            call qpu_0.reset(2)
            call qpu_0.h(0)
            call qpu_0.cnot(0, 1)
            call qpu_0.rx(1, 0.5)
            call qpu_0.run(h 0; cnot 0 1; measure 0; measureall)
            1,0110 7
            call qpu_0.measure(0)
            call qpu_0.random(16)
            call qpu_0.getProbabilities()
            1 123456 0.5,0.5
            call qpu_0.getAmplitudes()
            2 0.5 -0.5 Amplitude { Re = 0, Im = -0.5 }
            call link_0.send(table)
            True
            call link_0.getPartner()
            1 64 -3 minecraft:the_nether Partner { X = 1, Y = 64, Z = -3, Dimension = minecraft:the_nether }
            call link_0.transferItems(4)
            0 No partner
            call link_0.transferEnergy(1000)
            900
            call link_0.getItems()
            2 minecraft:diamond 5
            call collider_0.isRingComplete()
            False Gap at 3 64 7
            call collider_0.setBeamEnergy(4.5)
            call collider_0.collide()
            True
            call collider_0.getLastCollision()
            transmutation 4.5 minecraft:gold_ingot True pion 0.25
            call field_0.setMode(repel)
            call field_0.setTargets(true, false, true)
            call field_0.getTargets()
            call field_0.getMode()
            repel True False True
            call field_0.getEntities()
            Zombie minecraft:zombie 2.5 FieldEntity { Name = Zombie, Type = minecraft:zombie, X = 1.5, Y = 0, Z = -2, Distance = 2.5 }
            call ar_0.addText(10, 20, Core temp, 16711680, 2)
            call ar_0.addBar(10, 40, 100, 8, 0.75)
            call ar_0.setText(7, Core 150 MK)
            call ar_0.setColour(8, 65280)
            call ar_0.getSize()
            call ar_0.getPlayers()
            call ar_0.remove(7)
            7 8 480x270 Steve,Alex True
            1 True True
            """, r.output());
    }

    @Test
    public void unleashedEventsHaveTypedFields() {
        var r = run(FAKE + UNLEASHED, """
            Event e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Side);
            e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Side + " " + e.Reason);
            e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Fuel);
            e = Event.Pull();
            var message = (Dictionary<object, object>)e.Message;
            Console.WriteLine(e.Name + " " + e.Side + " " + message["text"]);
            e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Result.Kind + " " + e.Result.Energy + " " + e.Result.Particles[0].Name + " " + e.Result.Consumed);
            e = Event.Pull("ar_viewer");
            Console.WriteLine(e.Name + " " + e.Side + " " + e.Player + " " + e.Wearing + " [" + e.Reason + "]");
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            fusion_ignited fusion_0
            fusion_quench fusion_0 unstable
            fusion_low_fuel 120
            quantum_message link_0 hi
            collision shower 2.5 muon False
            ar_viewer ar_0 Steve True []
            """, r.output());

        var failed = run(FAKE + UNLEASHED, """
            Event e = Event.Pull("field_failed");
            Console.WriteLine(e.Name + " " + e.Side + " " + e.Reason + " " + e.Values.Length);
            """);
        assertNull(failed.error(), failed::all);
        assertEquals("field_failed field_0 no_power 2\n", failed.output());
    }

    private static String error(String body) {
        var source = "using CC;\n\nclass Program\n{\n    static void Main()\n    {\n" + body + "\n    }\n}\n";
        return CSharpTestSupport.firstError(CSharpTestSupport.compile(source));
    }

    @Test
    public void wrongArgumentTypesAreCompileErrors() {
        assertEquals("8:26: error CS1503: Argument 1: cannot convert from 'string' to 'double'",
            error("        Monitor mon = Monitor.Find();\n        mon.SetTextScale(\"big\");"));
        assertEquals("7:19: error CS0029: Cannot implicitly convert type 'object[]' to 'Event'",
            error("        Event e = Os.PullEvent();"));
        assertEquals("7:21: error CS0029: Cannot implicitly convert type 'LuaObject' to 'Monitor'",
            error("        Monitor m = Peripheral.Find(\"monitor\");"));
        assertEquals("7:17: error CS0122: 'Monitor.Monitor()' is inaccessible due to its protection level",
            error("        var m = new Monitor();"));
    }
}
