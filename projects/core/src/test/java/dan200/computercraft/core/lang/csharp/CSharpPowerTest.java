// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.LuaHarness;
import dan200.computercraft.core.lang.java.JavaPowerTest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CSharpPowerTest {
    private static LuaHarness.Result run(String body) {
        return run(CSharpDevicesTest.FAKE + JavaPowerTest.POWER, body);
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
    public void runsTheGenerators() {
        var r = run("""
            Boiler boiler = Boiler.Find();
            boiler.SetBurnRate(0.75);
            Console.WriteLine(boiler + " " + boiler.GetTemperature() + " " + boiler.GetSteamRate() + " " + boiler.GetBurnRate());
            Item fuel = boiler.GetFuel();
            Console.WriteLine(boiler.GetWaterSources() + " " + boiler.GetLavaSources() + " " + fuel + " " + boiler.GetBurnTime());
            SteamTurbine turbine = SteamTurbine.Wrap("turbine_0");
            turbine.SetValve(1);
            turbine.SetLoad(0.5);
            Console.WriteLine(turbine.GetRotorSpeed() + " " + turbine.GetSteamRate() + " " + turbine.GetValve() + " " + turbine.GetLoad() + " " + turbine.GetEfficiency());
            Console.WriteLine(turbine.GetOutput() + " " + turbine.IsTripped() + " " + turbine.Reset() + " " + turbine.GetEnergy() + "/" + turbine.GetEnergyCapacity());
            WindTurbine wind = WindTurbine.Find();
            wind.SetPitch(15);
            wind.SetBrake(false);
            Console.WriteLine(wind.GetWindSpeed() + " " + wind.GetRotorSpeed() + " " + wind.GetPitch() + " " + wind.GetBrake() + " " + wind.GetOutput());
            Console.WriteLine(wind.GetDamage() + " " + wind.IsBroken() + " " + wind.GetObstruction() + " " + wind.GetEnergy() + "/" + wind.GetEnergyCapacity());
            Console.WriteLine(wind.GetBladeLength() + " " + wind.GetRatedSpeed() + " " + wind.GetRatedPower());
            HydroTurbine hydro = HydroTurbine.Find();
            hydro.SetGate(0.5);
            Console.WriteLine(hydro.GetFlow() + " " + hydro.GetGate() + " " + hydro.GetOutput() + " " + hydro.GetEnergy() + "/" + hydro.GetEnergyCapacity());
            Rtg rtg = Rtg.Find();
            Console.WriteLine(rtg.GetOutput() + " " + rtg.GetFuelRods() + " " + rtg.GetFuelLeft() + " " + rtg.GetEnergy() + "/" + rtg.GetEnergyCapacity());
            Console.WriteLine(Boiler.FindAll().Length + " " + (SteamTurbine.Wrap("boiler_0") == null) + " " + (WindTurbine.Wrap("nothing") == null));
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
            2 1 Item { Name = minecraft:coal, Count = 12 } 1600
            call turbine_0.setValve(1)
            call turbine_0.setLoad(0.5)
            call turbine_0.getRotorSpeed()
            call turbine_0.getSteamRate()
            call turbine_0.getValve()
            call turbine_0.getLoad()
            call turbine_0.getEfficiency()
            1795.5 400 1 0.5 0.98
            call turbine_0.getOutput()
            call turbine_0.isTripped()
            call turbine_0.reset()
            call turbine_0.getEnergy()
            call turbine_0.getEnergyCapacity()
            980 False True 250000/1000000
            call wind_0.setPitch(15)
            call wind_0.setBrake(false)
            call wind_0.getWindSpeed()
            call wind_0.getRotorSpeed()
            call wind_0.getPitch()
            call wind_0.getBrake()
            call wind_0.getOutput()
            12.5 30 15 False 64
            call wind_0.getDamage()
            call wind_0.isBroken()
            call wind_0.getObstruction()
            call wind_0.getEnergy()
            call wind_0.getEnergyCapacity()
            0.25 False 0.1 6400/100000
            call wind_0.getBladeLength()
            call wind_0.getRatedSpeed()
            call wind_0.getRatedPower()
            9.5 48 640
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
            1 True True
            """, r.output());
    }

    @Test
    public void runsAFissionReactorAndABatteryBank() {
        var r = run("""
            FissionReactor reactor = FissionReactor.Find();
            reactor.SetControlRods(0.8);
            Console.WriteLine(reactor.GetControlRods() + " " + reactor.GetPower() + " " + reactor.GetReactivity() + " " + reactor.GetTemperature() + " " + reactor.GetMaxTemperature());
            Console.WriteLine(reactor.GetSteamRate() + " " + reactor.GetXenon() + " " + reactor.GetFuelRods() + " " + reactor.GetCoolant() + " " + reactor.GetModerators());
            Console.WriteLine(reactor.GetShielding() + " " + reactor.GetRadiation());
            List<FuelRod> rods = reactor.GetFuel();
            Console.WriteLine(rods.Count + " " + rods[0].Slot + " " + rods[0].Burnup + " " + rods[1].Burnup + " " + rods[1]);
            reactor.Scram();
            BatteryBank battery = BatteryBank.Find();
            battery.SetMode("charge");
            long stored = battery.GetEnergy();
            Console.WriteLine(stored + " " + (stored > int.MaxValue) + " " + battery.GetEnergyCapacity() + " " + battery.GetFill());
            Console.WriteLine(battery.GetInputRate() + " " + battery.GetOutputRate() + " " + battery.GetMode());
            Console.WriteLine(FissionReactor.Wrap("fission_0").Equals(reactor) + " " + (BatteryBank.Wrap("rtg_0") == null));
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            call fission_0.setControlRods(0.8)
            call fission_0.getControlRods()
            call fission_0.getPower()
            call fission_0.getReactivity()
            call fission_0.getTemperature()
            call fission_0.getMaxTemperature()
            0.8 0.42 -0.001 905.5 1600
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
            2 1 0.25 0.5 FuelRod { Slot = 2, Burnup = 0.5 }
            call fission_0.scram()
            call battery_0.setMode(charge)
            call battery_0.getEnergy()
            call battery_0.getEnergyCapacity()
            call battery_0.getFill()
            9876543210 True 16000000000 0.6
            call battery_0.getInputRate()
            call battery_0.getOutputRate()
            call battery_0.getMode()
            512 32768 auto
            True True
            """, r.output());
    }

    @Test
    public void findsLampsThroughAGridInterface() {
        var r = run("""
            GridInterface grid = GridInterface.Find();
            Console.WriteLine(grid.Name + " " + grid.GetSupply() + " " + grid.GetDemand() + " " + grid.GetTransfer() + " " + grid.GetLimit());
            long stored = grid.GetStored();
            Console.WriteLine(stored + " " + (stored > int.MaxValue) + " " + grid.GetStorageCapacity() + " " + grid.IsPowered() + " " + grid.GetCableCount());
            foreach (GridDevice device in grid.GetDevices()) Console.WriteLine(device.Name + " " + device.Type + " " + device);
            Lamp[] lamps = Lamp.FindAll();
            Console.WriteLine(lamps.Length + " " + lamps[0].Name + " " + lamps[1].GetName());
            Lamp lamp = Lamp.Find();
            lamp.SetOn(true);
            lamp.SetBrightness(12);
            lamp.SetColour(0xFFCC88);
            lamp.SetColor(0x88CCFF);
            Console.WriteLine(lamp + " " + lamp.IsOn() + " " + lamp.GetBrightness() + " " + (lamp.GetColour() == 0xFFCC88) + " " + lamp.GetColor());
            Console.WriteLine(lamp.IsPowered() + " " + lamp.IsLit() + " " + lamp.GetKind() + " " + lamp.GetPowerUse() + " " + lamps[1].GetKind());
            Console.WriteLine(Lamp.Wrap("lamp_1").Equals(lamps[1]) + " " + (Lamp.Wrap("back") == null) + " " + (GridInterface.Wrap("back") != null));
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
            12345678901 True 16000000000 True 42
            call back.getDevices()
            lamp_0 lamp GridDevice { Name = lamp_0, Type = lamp }
            furnace_0 electric_furnace GridDevice { Name = furnace_0, Type = electric_furnace }
            2 lamp_0 lamp_1
            call lamp_0.setOn(true)
            call lamp_0.setBrightness(12)
            call lamp_0.setColour(16764040)
            call lamp_0.setColour(8965375)
            call lamp_0.isOn()
            call lamp_0.getBrightness()
            call lamp_0.getColour()
            call lamp_0.getColour()
            Lamp(lamp_0) True 12 True 16764040
            call lamp_0.isPowered()
            call lamp_0.isLit()
            call lamp_0.getKind()
            call lamp_0.getPowerUse()
            call lamp_1.getKind()
            True True chandelier 4 light_bulb
            True True True
            """, r.output());
    }

    @Test
    public void runsMachinesAndACentrifuge() {
        var r = run("""
            Machine furnace = Machine.Find();
            var (ok, reason) = furnace.Start(8);
            Console.WriteLine(furnace + " " + ok + " " + reason);
            Console.WriteLine(furnace.IsRunning() + " " + furnace.GetRemaining() + " " + furnace.GetProgress() + " " + furnace.GetMade() + " " + furnace.GetEnergyUse());
            Recipe recipe = furnace.GetRecipe();
            Console.WriteLine(recipe.Inputs[0].Name + " " + recipe.Output.Name + " " + recipe.Energy + " " + recipe.Time);
            Console.WriteLine(recipe.Output + " " + recipe.Inputs.Count + " " + recipe);
            foreach (Item item in furnace.GetItems()) Console.WriteLine(item.Slot + " " + item.Name + " " + item.Count);
            Console.WriteLine(furnace.GetEnergy() + "/" + furnace.GetEnergyCapacity());
            furnace.Stop();
            Machine arc = Machine.Wrap("arc_0");
            Console.WriteLine(arc.Name + " " + arc.GetRemaining().HasValue + " " + (arc.GetRecipe() == null) + " " + arc.GetItems().Count);
            Machine[] machines = Machine.FindAll();
            foreach (Machine m in machines) Console.WriteLine(m + " " + (m is Centrifuge));
            Centrifuge centrifuge = Centrifuge.Find();
            centrifuge.SetSpeed(1500);
            Console.WriteLine(centrifuge.GetSpeed() + " " + centrifuge.GetTargetSpeed() + " " + centrifuge.GetVibration() + " " + centrifuge.IsCrashed());
            var repaired = centrifuge.Repair();
            Console.WriteLine(repaired.Ok + " " + repaired.Reason + " " + centrifuge.Start().Ok + " " + centrifuge.GetProgress());
            if (machines[2] is Centrifuge c) Console.WriteLine("cast " + c.Name + " " + c.Equals(centrifuge));
            Machine asMachine = centrifuge;
            Console.WriteLine(asMachine.Name + " " + (Centrifuge.Wrap("furnace_0") == null) + " " + Centrifuge.FindAll().Length);
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            call furnace_0.start(8)
            Machine(furnace_0) False No input
            call furnace_0.isRunning()
            call furnace_0.getRemaining()
            call furnace_0.getProgress()
            call furnace_0.getMade()
            call furnace_0.getEnergyUse()
            True 8 0.5 3 16
            call furnace_0.getRecipe()
            minecraft:raw_iron minecraft:iron_ingot 1600 100
            Item { Name = minecraft:iron_ingot, Count = 1 } 1 Recipe { Inputs = System.Collections.Generic.List`1[CC.Item], Output = Item { Name = minecraft:iron_ingot, Count = 1 }, Energy = 1600, Time = 100 }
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
            arc_0 False True 0
            Machine(furnace_0) False
            Machine(arc_0) False
            Centrifuge(centrifuge_0) True
            call centrifuge_0.setSpeed(1500)
            call centrifuge_0.getSpeed()
            call centrifuge_0.getTargetSpeed()
            call centrifuge_0.getVibration()
            call centrifuge_0.isCrashed()
            1450.5 1500 0.125 True
            call centrifuge_0.repair()
            call centrifuge_0.start()
            call centrifuge_0.getProgress()
            False Needs a steel plate True 0.25
            cast centrifuge_0 True
            centrifuge_0 True 1
            """, r.output());
    }

    @Test
    public void powerEventsHaveTypedFields() {
        var r = run("""
            Event e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Side + " " + e.Reason);
            e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Side + " " + e.Damage);
            e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Side + " " + e.Reason);
            e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Side + " " + e.Reason);
            e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Side + " " + e.Made + " " + e.Reason);
            e = Event.Pull();
            Console.WriteLine(e.Name + " " + e.Side + " [" + e.Reason + "] " + e.Made + " " + e.Damage + " " + e.Values.Length);
            """);
        assertNull(r.error(), r::all);
        assertEquals("""
            turbine_trip turbine_0 overspeed
            turbine_damaged wind_0 0.5
            reactor_alarm fission_0 temperature
            reactor_scram fission_0 manual
            machine_done furnace_0 8 done
            centrifuge_crash centrifuge_0 [] 0 0 1
            """, r.output());
    }

    @Test
    public void theHelpPageExampleWorks() throws IOException {
        String page;
        try (var stream = CSharpPowerTest.class.getResourceAsStream("/data/computercraft/lua/rom/help/csharp.txt")) {
            page = new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        }
        var r = run(JavaPowerTest.HELP, JavaPowerTest.partTwoExample(page));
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

    private static String error(String body) {
        var source = "using CC;\n\nclass Program\n{\n    static void Main()\n    {\n" + body + "\n    }\n}\n";
        return CSharpTestSupport.firstError(CSharpTestSupport.compile(source));
    }

    @Test
    public void machineTypesAreCheckedWhenCompiling() {
        assertEquals("7:24: error CS0266: Cannot implicitly convert type 'Machine' to 'Centrifuge'. An explicit conversion exists (are you missing a cast?)",
            error("        Centrifuge c = Machine.Find();"));
        assertEquals("7:17: error CS0122: 'Machine.Machine()' is inaccessible due to its protection level",
            error("        var m = new Machine();"));
        assertNull(error("        Machine m = Centrifuge.Find();\n        Device d = Lamp.Find();\n        long stored = GridInterface.Find().GetStored();\n        int output = SteamTurbine.Find().GetOutput();\n        int rated = WindTurbine.Find().GetRatedPower();"));
    }
}
