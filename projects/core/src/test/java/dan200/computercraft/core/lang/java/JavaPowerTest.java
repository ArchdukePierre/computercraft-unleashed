// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JavaPowerTest {
    public static final String POWER = """
        local machines = {
            back = { "grid_interface", "peripheral_hub" }, boiler_0 = { "boiler" }, turbine_0 = { "steam_turbine" },
            wind_0 = { "wind_turbine" }, hydro_0 = { "hydro_turbine" }, fission_0 = { "fission_reactor" }, rtg_0 = { "rtg" },
            battery_0 = { "battery_bank" }, lamp_0 = { "lamp" }, lamp_1 = { "lamp" },
            furnace_0 = { "electric_furnace", "machine" }, arc_0 = { "arc_furnace" }, centrifuge_0 = { "centrifuge", "machine" },
        }
        local order = {
            "back", "boiler_0", "turbine_0", "wind_0", "hydro_0", "fission_0", "rtg_0", "battery_0", "lamp_0", "lamp_1",
            "furnace_0", "arc_0", "centrifuge_0",
        }
        local answers = {
            back = {
                getDevices = { { { name = "lamp_0", type = "lamp" }, { name = "furnace_0", type = "electric_furnace" } } },
                getSupply = { 2048 }, getDemand = { 900 }, getTransfer = { 900 }, getStored = { 12345678901 },
                getStorageCapacity = { 16000000000 }, getLimit = { 131072 }, isPowered = { true }, getCableCount = { 42 },
            },
            boiler_0 = {
                getTemperature = { 412.5 }, getSteamRate = { 46 }, getBurnRate = { 0.75 }, getWaterSources = { 2 },
                getLavaSources = { 1 }, getFuel = { { name = "minecraft:coal", count = 12 } }, getBurnTime = { 1600 },
            },
            turbine_0 = {
                getRotorSpeed = { 1795.5 }, getSteamRate = { 400 }, getValve = { 1 }, getLoad = { 0.5 }, getEfficiency = { 0.98 },
                getOutput = { 980 }, isTripped = { false }, reset = { true }, getEnergy = { 250000 },
                getEnergyCapacity = { 1000000 },
            },
            wind_0 = {
                getWindSpeed = { 12.5 }, getRotorSpeed = { 30 }, getPitch = { 15 }, getBrake = { false }, getOutput = { 64 },
                getDamage = { 0.25 }, isBroken = { false }, getObstruction = { 0.1 }, getEnergy = { 6400 },
                getEnergyCapacity = { 100000 }, getBladeLength = { 9.5 }, getRatedSpeed = { 48 }, getRatedPower = { 640 },
            },
            hydro_0 = { getFlow = { 3 }, getGate = { 0.5 }, getOutput = { 24 }, getEnergy = { 2400 }, getEnergyCapacity = { 50000 } },
            fission_0 = {
                getControlRods = { 0.8 }, getPower = { 0.42 }, getReactivity = { -0.001 }, getTemperature = { 905.5 },
                getMaxTemperature = { 1600 }, getSteamRate = { 540 }, getXenon = { 0.3 }, getFuelRods = { 9 },
                getFuel = { { { slot = 1, burnup = 0.25 }, { slot = 2, burnup = 0.5 } } }, getCoolant = { 26 },
                getModerators = { 4 }, getShielding = { 0.95 }, getRadiation = { 0.05 },
            },
            rtg_0 = { getOutput = { 30 }, getFuelRods = { 3 }, getFuelLeft = { 0.5 }, getEnergy = { 1000 }, getEnergyCapacity = { 20000 } },
            battery_0 = {
                getEnergy = { 9876543210 }, getEnergyCapacity = { 16000000000 }, getFill = { 0.6 }, getInputRate = { 512 },
                getOutputRate = { 32768 }, getMode = { "auto" },
            },
            lamp_0 = {
                isOn = { true }, getBrightness = { 12 }, getColour = { 0xFFCC88 }, isPowered = { true }, isLit = { true },
                getKind = { "chandelier" }, getPowerUse = { 4 },
            },
            lamp_1 = { getKind = { "light_bulb" } },
            furnace_0 = {
                start = { false, "No input" }, isRunning = { true }, getRemaining = { 8 }, getProgress = { 0.5 },
                getRecipe = { {
                    inputs = { { name = "minecraft:raw_iron", count = 1 } }, output = { name = "minecraft:iron_ingot", count = 1 },
                    energy = 1600, time = 100,
                } },
                getItems = { {
                    { slot = 1, name = "minecraft:raw_iron", count = 8 }, { slot = 2, name = "minecraft:iron_ingot", count = 3 },
                } },
                getMade = { 3 }, getEnergyUse = { 16 }, getEnergy = { 4000 }, getEnergyCapacity = { 10000 },
            },
            centrifuge_0 = {
                start = { true }, getSpeed = { 1450.5 }, getTargetSpeed = { 1500 }, getVibration = { 0.125 }, isCrashed = { true },
                repair = { false, "Needs a steel plate" }, getProgress = { 0.25 },
            },
        }
        function peripheral.getNames() return { table.unpack(order) } end
        function peripheral.hasType(name, ty)
            local types = machines[name]
            if not types then return nil end
            for _, t in ipairs(types) do if t == ty then return true end end
            return false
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
        os.queueEvent("turbine_trip", "turbine_0", "overspeed")
        os.queueEvent("turbine_damaged", "wind_0", 0.5)
        os.queueEvent("reactor_alarm", "fission_0", "temperature")
        os.queueEvent("reactor_scram", "fission_0", "manual")
        os.queueEvent("machine_done", "furnace_0", 8, "done")
        os.queueEvent("centrifuge_crash", "centrifuge_0")
        """;

    public static final String HELP = """
        peripheral = {}
        local machines = {
            back = { "grid_interface", "peripheral_hub" }, lamp_0 = { "lamp" }, lamp_1 = { "lamp" }, turbine_0 = { "steam_turbine" },
        }
        function peripheral.getNames() return { "back", "lamp_0", "lamp_1", "turbine_0" } end
        function peripheral.hasType(name, ty)
            local types = machines[name]
            if not types then return nil end
            for _, t in ipairs(types) do if t == ty then return true end end
            return false
        end
        local tripped, speeds = { true, false }, { 1900, 1700 }
        local turbine = {
            isTripped = function() return table.remove(tripped, 1) end,
            getRotorSpeed = function() return table.remove(speeds, 1) end,
            getLoad = function() return 0.5 end,
            getOutput = function() return 980 end,
            reset = function() return true end,
        }
        function peripheral.call(name, method, ...)
            local args = table.pack(...)
            local parts = {}
            for i = 1, args.n do parts[i] = tostring(args[i]) end
            print("call " .. name .. "." .. method .. "(" .. table.concat(parts, ", ") .. ")")
            local f = name == "turbine_0" and turbine[method]
            if f then return f() end
            return nil
        end
        local naps = 0
        function sleep()
            naps = naps + 1
            if naps == 2 then error("Terminated", 0) end
        end
        os.sleep = sleep
        """;

    private static LuaHarness.Result run(String body) {
        return run(JavaDevicesTest.FAKE + POWER, body);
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
    public void runsTheGenerators() {
        var r = run("""
            Boiler boiler = Boiler.find();
            boiler.setBurnRate(0.75);
            System.out.println(boiler + " " + boiler.getTemperature() + " " + boiler.getSteamRate() + " " + boiler.getBurnRate());
            Item fuel = boiler.getFuel();
            System.out.println(boiler.getWaterSources() + " " + boiler.getLavaSources() + " " + fuel + " " + boiler.getBurnTime());
            SteamTurbine turbine = SteamTurbine.wrap("turbine_0");
            turbine.setValve(1);
            turbine.setLoad(0.5);
            System.out.println(turbine.getRotorSpeed() + " " + turbine.getSteamRate() + " " + turbine.getValve() + " " + turbine.getLoad() + " " + turbine.getEfficiency());
            System.out.println(turbine.getOutput() + " " + turbine.isTripped() + " " + turbine.reset() + " " + turbine.getEnergy() + "/" + turbine.getEnergyCapacity());
            WindTurbine wind = WindTurbine.find();
            wind.setPitch(15);
            wind.setBrake(false);
            System.out.println(wind.getWindSpeed() + " " + wind.getRotorSpeed() + " " + wind.getPitch() + " " + wind.getBrake() + " " + wind.getOutput());
            System.out.println(wind.getDamage() + " " + wind.isBroken() + " " + wind.getObstruction() + " " + wind.getEnergy() + "/" + wind.getEnergyCapacity());
            System.out.println(wind.getBladeLength() + " " + wind.getRatedSpeed() + " " + wind.getRatedPower());
            HydroTurbine hydro = HydroTurbine.find();
            hydro.setGate(0.5);
            System.out.println(hydro.getFlow() + " " + hydro.getGate() + " " + hydro.getOutput() + " " + hydro.getEnergy() + "/" + hydro.getEnergyCapacity());
            Rtg rtg = Rtg.find();
            System.out.println(rtg.getOutput() + " " + rtg.getFuelRods() + " " + rtg.getFuelLeft() + " " + rtg.getEnergy() + "/" + rtg.getEnergyCapacity());
            System.out.println(Boiler.findAll().length + " " + (SteamTurbine.wrap("boiler_0") == null) + " " + (WindTurbine.wrap("nothing") == null));
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            call boiler_0.setBurnRate(0.75)
            call boiler_0.getTemperature()
            call boiler_0.getSteamRate()
            call boiler_0.getBurnRate()
            Boiler(boiler_0) 412.5 46 0.75
            call boiler_0.getFuel()
            call boiler_0.getWaterSources()
            call boiler_0.getLavaSources()
            call boiler_0.getBurnTime()
            2 1 Item[name=minecraft:coal, count=12] 1600
            call turbine_0.setValve(1)
            call turbine_0.setLoad(0.5)
            call turbine_0.getRotorSpeed()
            call turbine_0.getSteamRate()
            call turbine_0.getValve()
            call turbine_0.getLoad()
            call turbine_0.getEfficiency()
            1795.5 400 1.0 0.5 0.98
            call turbine_0.getOutput()
            call turbine_0.isTripped()
            call turbine_0.reset()
            call turbine_0.getEnergy()
            call turbine_0.getEnergyCapacity()
            980 false true 250000/1000000
            call wind_0.setPitch(15)
            call wind_0.setBrake(false)
            call wind_0.getWindSpeed()
            call wind_0.getRotorSpeed()
            call wind_0.getPitch()
            call wind_0.getBrake()
            call wind_0.getOutput()
            12.5 30.0 15.0 false 64
            call wind_0.getDamage()
            call wind_0.isBroken()
            call wind_0.getObstruction()
            call wind_0.getEnergy()
            call wind_0.getEnergyCapacity()
            0.25 false 0.1 6400/100000
            call wind_0.getBladeLength()
            call wind_0.getRatedSpeed()
            call wind_0.getRatedPower()
            9.5 48.0 640
            call hydro_0.setGate(0.5)
            call hydro_0.getFlow()
            call hydro_0.getGate()
            call hydro_0.getOutput()
            call hydro_0.getEnergy()
            call hydro_0.getEnergyCapacity()
            3 0.5 24 2400/50000
            call rtg_0.getOutput()
            call rtg_0.getFuelRods()
            call rtg_0.getFuelLeft()
            call rtg_0.getEnergy()
            call rtg_0.getEnergyCapacity()
            30 3 0.5 1000/20000
            1 true true
            """, r.output());
    }

    @Test
    public void runsAFissionReactorAndABatteryBank() {
        var r = run("""
            FissionReactor reactor = FissionReactor.find();
            reactor.setControlRods(0.8);
            System.out.println(reactor.getControlRods() + " " + reactor.getPower() + " " + reactor.getReactivity() + " " + reactor.getTemperature() + " " + reactor.getMaxTemperature());
            System.out.println(reactor.getSteamRate() + " " + reactor.getXenon() + " " + reactor.getFuelRods() + " " + reactor.getCoolant() + " " + reactor.getModerators());
            System.out.println(reactor.getShielding() + " " + reactor.getRadiation());
            List<FuelRod> rods = reactor.getFuel();
            System.out.println(rods.size() + " " + rods.get(0).slot + " " + rods.get(0).burnup + " " + rods.get(1).getBurnup() + " " + rods.get(1));
            reactor.scram();
            BatteryBank battery = BatteryBank.find();
            battery.setMode("charge");
            long stored = battery.getEnergy();
            System.out.println(stored + " " + (stored > Integer.MAX_VALUE) + " " + battery.getEnergyCapacity() + " " + battery.getFill());
            System.out.println(battery.getInputRate() + " " + battery.getOutputRate() + " " + battery.getMode());
            System.out.println(FissionReactor.wrap("fission_0").equals(reactor) + " " + (BatteryBank.wrap("rtg_0") == null));
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            call fission_0.setControlRods(0.8)
            call fission_0.getControlRods()
            call fission_0.getPower()
            call fission_0.getReactivity()
            call fission_0.getTemperature()
            call fission_0.getMaxTemperature()
            0.8 0.42 -0.001 905.5 1600.0
            call fission_0.getSteamRate()
            call fission_0.getXenon()
            call fission_0.getFuelRods()
            call fission_0.getCoolant()
            call fission_0.getModerators()
            540 0.3 9 26 4
            call fission_0.getShielding()
            call fission_0.getRadiation()
            0.95 0.05
            call fission_0.getFuel()
            2 1 0.25 0.5 FuelRod[slot=2, burnup=0.5]
            call fission_0.scram()
            call battery_0.setMode(charge)
            call battery_0.getEnergy()
            call battery_0.getEnergyCapacity()
            call battery_0.getFill()
            9876543210 true 16000000000 0.6
            call battery_0.getInputRate()
            call battery_0.getOutputRate()
            call battery_0.getMode()
            512 32768 auto
            true true
            """, r.output());
    }

    @Test
    public void findsLampsThroughAGridInterface() {
        var r = run("""
            GridInterface grid = GridInterface.find();
            System.out.println(grid.getName() + " " + grid.getSupply() + " " + grid.getDemand() + " " + grid.getTransfer() + " " + grid.getLimit());
            long stored = grid.getStored();
            System.out.println(stored + " " + (stored > Integer.MAX_VALUE) + " " + grid.getStorageCapacity() + " " + grid.isPowered() + " " + grid.getCableCount());
            for (GridDevice device : grid.getDevices()) System.out.println(device.name + " " + device.getType() + " " + device);
            Lamp[] lamps = Lamp.findAll();
            System.out.println(lamps.length + " " + lamps[0].getName() + " " + lamps[1].name());
            Lamp lamp = Lamp.find();
            lamp.setOn(true);
            lamp.setBrightness(12);
            lamp.setColour(0xFFCC88);
            lamp.setColor(0x88CCFF);
            System.out.println(lamp + " " + lamp.isOn() + " " + lamp.getBrightness() + " " + (lamp.getColour() == 0xFFCC88) + " " + lamp.getColor());
            System.out.println(lamp.isPowered() + " " + lamp.isLit() + " " + lamp.getKind() + " " + lamp.getPowerUse() + " " + lamps[1].getKind());
            System.out.println(Lamp.wrap("lamp_1").equals(lamps[1]) + " " + (Lamp.wrap("back") == null) + " " + (GridInterface.wrap("back") != null));
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            call back.getSupply()
            call back.getDemand()
            call back.getTransfer()
            call back.getLimit()
            back 2048 900 900 131072
            call back.getStored()
            call back.getStorageCapacity()
            call back.isPowered()
            call back.getCableCount()
            12345678901 true 16000000000 true 42
            call back.getDevices()
            lamp_0 lamp GridDevice[name=lamp_0, type=lamp]
            furnace_0 electric_furnace GridDevice[name=furnace_0, type=electric_furnace]
            2 lamp_0 lamp_1
            call lamp_0.setOn(true)
            call lamp_0.setBrightness(12)
            call lamp_0.setColour(16764040)
            call lamp_0.setColour(8965375)
            call lamp_0.isOn()
            call lamp_0.getBrightness()
            call lamp_0.getColour()
            call lamp_0.getColour()
            Lamp(lamp_0) true 12 true 16764040
            call lamp_0.isPowered()
            call lamp_0.isLit()
            call lamp_0.getKind()
            call lamp_0.getPowerUse()
            call lamp_1.getKind()
            true true chandelier 4 light_bulb
            true true true
            """, r.output());
    }

    @Test
    public void runsMachinesAndACentrifuge() {
        var r = run("""
            Machine furnace = Machine.find();
            Object[] started = furnace.start(8);
            System.out.println(furnace + " " + started[0] + " " + started[1] + " " + started.length);
            System.out.println(furnace.isRunning() + " " + furnace.getRemaining() + " " + furnace.getProgress() + " " + furnace.getMade() + " " + furnace.getEnergyUse());
            Recipe recipe = furnace.getRecipe();
            System.out.println(recipe.inputs.get(0).name + " " + recipe.output.name + " " + recipe.energy + " " + recipe.time);
            System.out.println(recipe);
            for (Item item : furnace.getItems()) System.out.println(item.slot + " " + item.name + " " + item.count);
            System.out.println(furnace.getEnergy() + "/" + furnace.getEnergyCapacity());
            furnace.stop();
            Machine arc = Machine.wrap("arc_0");
            System.out.println(arc.getName() + " " + arc.getRemaining() + " " + (arc.getRecipe() == null) + " " + arc.getItems().size());
            Machine[] machines = Machine.findAll();
            for (Machine m : machines) System.out.println(m + " " + (m instanceof Centrifuge));
            Centrifuge centrifuge = Centrifuge.find();
            centrifuge.setSpeed(1500);
            System.out.println(centrifuge.getSpeed() + " " + centrifuge.getTargetSpeed() + " " + centrifuge.getVibration() + " " + centrifuge.isCrashed());
            Object[] fixed = centrifuge.repair();
            System.out.println(fixed[0] + " " + fixed[1] + " " + centrifuge.start()[0] + " " + centrifuge.getProgress());
            if (machines[2] instanceof Centrifuge c) System.out.println("cast " + c.getName() + " " + c.equals(centrifuge));
            Machine asMachine = centrifuge;
            System.out.println(asMachine.getName() + " " + (Centrifuge.wrap("furnace_0") == null) + " " + Centrifuge.findAll().length);
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            call furnace_0.start(8)
            Machine(furnace_0) false No input 2
            call furnace_0.isRunning()
            call furnace_0.getRemaining()
            call furnace_0.getProgress()
            call furnace_0.getMade()
            call furnace_0.getEnergyUse()
            true 8 0.5 3 16
            call furnace_0.getRecipe()
            minecraft:raw_iron minecraft:iron_ingot 1600 100
            Recipe[inputs=[Item[name=minecraft:raw_iron, count=1]], output=Item[name=minecraft:iron_ingot, count=1], energy=1600, time=100]
            call furnace_0.getItems()
            1 minecraft:raw_iron 8
            2 minecraft:iron_ingot 3
            call furnace_0.getEnergy()
            call furnace_0.getEnergyCapacity()
            4000/10000
            call furnace_0.stop()
            call arc_0.getRemaining()
            call arc_0.getRecipe()
            call arc_0.getItems()
            arc_0 null true 0
            Machine(furnace_0) false
            Machine(arc_0) false
            Centrifuge(centrifuge_0) true
            call centrifuge_0.setSpeed(1500)
            call centrifuge_0.getSpeed()
            call centrifuge_0.getTargetSpeed()
            call centrifuge_0.getVibration()
            call centrifuge_0.isCrashed()
            1450.5 1500.0 0.125 true
            call centrifuge_0.repair()
            call centrifuge_0.start()
            call centrifuge_0.getProgress()
            false Needs a steel plate true 0.25
            cast centrifuge_0 true
            centrifuge_0 true 1
            """, r.output());
    }

    @Test
    public void powerEventsHaveTypedFields() {
        var r = run("""
            Event e = Event.pull();
            System.out.println(e.name + " " + e.side + " " + e.reason);
            e = Event.pull();
            System.out.println(e.name + " " + e.side + " " + e.damage + " " + e.getDamage());
            e = Event.pull();
            System.out.println(e.name + " " + e.side + " " + e.reason);
            e = Event.pull();
            System.out.println(e.name + " " + e.side + " " + e.getReason());
            e = Event.pull();
            System.out.println(e.name + " " + e.side + " " + e.made + " " + e.getMade() + " " + e.reason);
            e = Event.pull();
            System.out.println(e.name + " " + e.side + " " + e.reason + " " + e.made + " " + e.damage + " " + e.values.length);
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            turbine_trip turbine_0 overspeed
            turbine_damaged wind_0 0.5 0.5
            reactor_alarm fission_0 temperature
            reactor_scram fission_0 manual
            machine_done furnace_0 8 8 done
            centrifuge_crash centrifuge_0 null 0 0.0 1
            """, r.output());
    }

    public static String partTwoExample(String page) {
        var start = page.indexOf("Part 2 adds power");
        assertTrue(start >= 0, "no part 2 paragraph in the help page");
        start = page.indexOf("\nex:\n", start);
        assertTrue(start >= 0, "no part 2 example in the help page");
        start += "\nex:\n".length();
        return page.substring(start, page.indexOf("\n\n", start) + 1);
    }

    @Test
    public void theHelpPageExampleWorks() throws IOException {
        String page;
        try (var stream = JavaPowerTest.class.getResourceAsStream("/data/computercraft/lua/rom/help/java.txt")) {
            page = new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        }
        var r = run(HELP, partTwoExample(page));
        assertEquals("""
            call lamp_0.setBrightness(12)
            call lamp_0.setOn(true)
            call lamp_1.setBrightness(12)
            call lamp_1.setOn(true)
            call turbine_0.setValve(1)
            call turbine_0.isTripped()
            call turbine_0.reset()
            call turbine_0.getRotorSpeed()
            call turbine_0.getLoad()
            call turbine_0.setLoad(0.55)
            call turbine_0.getOutput()
            1900 RPM, 980 FE/t
            call turbine_0.isTripped()
            call turbine_0.getRotorSpeed()
            call turbine_0.getLoad()
            call turbine_0.setLoad(0.45)
            call turbine_0.getOutput()
            1700 RPM, 980 FE/t
            """, r.output());
        assertTrue(String.valueOf(r.error()).startsWith("Terminated"), r::all);
    }

    @Test
    public void machineTypesAreCheckedWhenCompiling() {
        var downcast = """
            import cc.*;

            public class Main {
                public static void main(String[] args) {
                    Centrifuge c = Machine.find();
                }
            }
            """;
        assertEquals("5:36: incompatible types: Machine cannot be converted to Centrifuge",
            JavaTestSupport.firstError(JavaTestSupport.compile(downcast)));

        var construct = """
            import cc.*;

            public class Main {
                public static void main(String[] args) {
                    Machine m = new Machine();
                }
            }
            """;
        assertEquals("5:21: Machine() has private access in Machine",
            JavaTestSupport.firstError(JavaTestSupport.compile(construct)));

        var upcast = """
            import cc.*;

            public class Main {
                public static void main(String[] args) {
                    Machine m = Centrifuge.find();
                    Device d = Lamp.find();
                    long stored = GridInterface.find().getStored();
                    int output = SteamTurbine.find().getOutput();
                    int rated = WindTurbine.find().getRatedPower();
                }
            }
            """;
        assertNull(JavaTestSupport.firstError(JavaTestSupport.compile(upcast)));
    }
}
