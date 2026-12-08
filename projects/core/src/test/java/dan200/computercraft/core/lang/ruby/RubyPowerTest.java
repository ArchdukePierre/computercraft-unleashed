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

public class RubyPowerTest {
    static final String FAKE_GRID = """
        local function log(...)
            local n, parts = select("#", ...), {}
            for i = 1, n do parts[i] = tostring((select(i, ...))) end
            print("lua " .. table.concat(parts, " "))
        end
        local boiler = {
            getTemperature = function() return 100 end,
            getSteamRate = function() return 46 end,
            getBurnRate = function() return 0.5 end,
            setBurnRate = function(rate) log("setBurnRate", rate) end,
            getWaterSources = function() return 2 end,
            getLavaSources = function() return 1 end,
            getFuel = function() return { name = "minecraft:coal", count = 12 } end,
            getBurnTime = function() return 1600 end,
        }
        local speeds, field, tripped = { 2050, 1800, 1550 }, 0.5, true
        local turbine = {
            getRotorSpeed = function() return table.remove(speeds, 1) or 1800 end,
            getSteamRate = function() return 500 end,
            getValve = function() return 1 end,
            setValve = function(v) log("setValve", v) end,
            getLoad = function() return field end,
            setLoad = function(v) field = v log("setLoad", v) end,
            getEfficiency = function() return 1 end,
            getOutput = function() return 1250 end,
            isTripped = function() return tripped end,
            reset = function() tripped = false log("reset") return true end,
            getEnergy = function() return 5000 end,
            getEnergyCapacity = function() return 100000 end,
        }
        local wind = {
            getWindSpeed = function() return 12.5 end,
            getRotorSpeed = function() return 30 end,
            getPitch = function() return 90 end,
            setPitch = function(degrees) log("setPitch", degrees) end,
            getBrake = function() return true end,
            setBrake = function(on) log("setBrake", on) end,
            getOutput = function() return 64 end,
            getDamage = function() return 0 end,
            isBroken = function() return false end,
            getObstruction = function() return 0.25 end,
            getBladeLength = function() return 7.5 end,
            getRatedSpeed = function() return 40 end,
            getRatedPower = function() return 2400 end,
        }
        local hydro = {
            getFlow = function() return 3 end,
            getGate = function() return 1 end,
            setGate = function(v) log("setGate", v) end,
            getOutput = function() return 24 end,
        }
        local fission = {
            getControlRods = function() return 1 end,
            setControlRods = function(v) log("setControlRods", v) end,
            scram = function() log("scram") end,
            getPower = function() return 0.5 end,
            getTemperature = function() return 600 end,
            getXenon = function() return 0 end,
            getFuelRods = function() return 2 end,
            getFuel = function() return { { slot = 1, burnup = 0.25 }, { slot = 4, burnup = 0 } } end,
            getShielding = function() return 1 end,
        }
        local rtg = {
            getOutput = function() return 20 end,
            getFuelLeft = function() return 1 end,
        }
        local battery = {
            getEnergy = function() return 8000000 end,
            getEnergyCapacity = function() return 16000000 end,
            getFill = function() return 0.5 end,
            getMode = function() return "auto" end,
            setMode = function(mode) log("setMode", mode) end,
        }
        local grid = {
            getDevices = function()
                return { { name = "lamp_0", type = "lamp" }, { name = "battery_0", type = "battery_bank" } }
            end,
            getSupply = function() return 1300 end,
            getLimit = function() return 2048 end,
            isPowered = function() return true end,
            getCableCount = function() return 17 end,
            getNamesRemote = function() return { "lamp_0", "battery_0" } end,
        }
        local function lamp(name, kind)
            local on, level, colour = false, 15, 0xFFFFFF
            return {
                setOn = function(v) on = v log(name, "setOn", v) end,
                isOn = function() return on end,
                setBrightness = function(v) level = v log(name, "setBrightness", v) end,
                getBrightness = function() return level end,
                setColour = function(c) colour = c log(name, "setColour", c) end,
                getColour = function() return colour end,
                isPowered = function() return true end,
                isLit = function() return on and level > 0 end,
                getKind = function() return kind end,
                getPowerUse = function() return 4 end,
            }
        end
        local function machine(name)
            local running = false
            return {
                start = function(count)
                    if name == "crusher_0" then return false, "No input" end
                    running = true
                    log(name, "start", count)
                    return true
                end,
                stop = function() running = false log(name, "stop") end,
                isRunning = function() return running end,
                getRemaining = function() if running then return 4 end return nil end,
                getProgress = function() return 1 end,
                getRecipe = function()
                    if name ~= "furnace_0" then return nil end
                    return {
                        inputs = { { name = "minecraft:raw_iron", count = 1 } },
                        output = { name = "minecraft:iron_ingot", count = 1 },
                        energy = 1600, time = 100,
                    }
                end,
                getItems = function() return { { slot = 1, name = "minecraft:raw_iron", count = 8 } } end,
                getMade = function() return 2 end,
                getEnergyUse = function() return 16 end,
                getEnergy = function() return 3200 end,
            }
        end
        local centrifuge = machine("centrifuge_0")
        centrifuge.setSpeed = function(rpm) log("setSpeed", rpm) end
        centrifuge.getSpeed = function() return 1450 end
        centrifuge.getTargetSpeed = function() return 1500 end
        centrifuge.getVibration = function() return 0.125 end
        centrifuge.isCrashed = function() return true end
        centrifuge.repair = function() return false, "Needs a steel plate" end
        local devices = {
            left = { types = { lamp = true }, methods = lamp("left", "table_lamp") },
            back = { types = { grid_interface = true, peripheral_hub = true }, methods = grid },
            boiler_0 = { types = { boiler = true }, methods = boiler },
            turbine_0 = { types = { steam_turbine = true }, methods = turbine },
            wind_0 = { types = { wind_turbine = true }, methods = wind },
            hydro_0 = { types = { hydro_turbine = true }, methods = hydro },
            fission_0 = { types = { fission_reactor = true }, methods = fission },
            rtg_0 = { types = { rtg = true }, methods = rtg },
            battery_0 = { types = { battery_bank = true }, methods = battery },
            lamp_0 = { types = { lamp = true }, methods = lamp("lamp_0", "chandelier") },
            furnace_0 = { types = { electric_furnace = true, machine = true }, methods = machine("furnace_0") },
            crusher_0 = { types = { crusher = true }, methods = machine("crusher_0") },
            centrifuge_0 = { types = { centrifuge = true, machine = true }, methods = centrifuge },
        }
        local order = {
            "left", "back", "boiler_0", "turbine_0", "wind_0", "hydro_0", "fission_0", "rtg_0", "battery_0", "lamp_0",
            "furnace_0", "crusher_0", "centrifuge_0",
        }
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
        local timers = 0
        function os.startTimer(seconds) timers = timers + 1 log("startTimer", seconds) return timers end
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

    static final String POWER_EVENTS = """
        queue_events(
            { "turbine_trip", "turbine_0", "overspeed" },
            { "turbine_damaged", "wind_0", 1 },
            { "reactor_alarm", "fission_0", "temperature" },
            { "reactor_scram", "fission_0", "manual" },
            { "machine_done", "furnace_0", 4, "no_input" },
            { "centrifuge_crash", "centrifuge_0" }
        )
        """;

    private static LuaHarness.Result run(String driver, String ruby) {
        var compiled = new RubyCompiler().compile(ruby, "@/test.rb");
        var lua = compiled.lua();
        assertNotNull(lua, () -> LuaHarness.describe(compiled.diagnostics()));
        var level = "=".repeat(8);
        return LuaHarness.run(FAKE_GRID + driver + "\nlocal code = [" + level + "[" + lua + "]" + level + "]\n"
            + "assert(load(code, '@/test.rb'))()\n", "=driver");
    }

    @Test
    public void everyGeneratorHasItsMethods() {
        var result = run("", """
            boiler = Boiler.find
            boiler.set_burn_rate(0.75)
            fuel = boiler.get_fuel
            p boiler, boiler.get_temperature, boiler.get_steam_rate, boiler.get_burn_rate, boiler.get_water_sources
            p boiler.get_lava_sources, fuel.name, fuel.count, fuel, boiler.get_burn_time
            turbine = SteamTurbine.wrap("turbine_0")
            turbine.set_valve(1)
            turbine.set_load(0.6)
            p turbine.get_rotor_speed, turbine.get_load, turbine.get_efficiency, turbine.get_steam_rate, turbine.get_output
            p turbine.is_tripped, turbine.reset, turbine.tripped?, turbine.get_energy, turbine.get_energy_capacity
            wind = WindTurbine.find
            wind.set_brake(false)
            wind.set_pitch(15)
            p wind.get_wind_speed, wind.get_pitch, wind.get_brake, wind.get_output, wind.get_damage, wind.broken?
            p wind.get_obstruction
            p wind.get_blade_length, wind.get_rated_speed, wind.get_rated_power, wind.blade_length, wind.rated_speed
            p wind.rated_power
            hydro = HydroTurbine.find
            hydro.set_gate(0.5)
            p hydro.get_flow, hydro.get_gate, hydro.get_output, HydroTurbine.wrap("wind_0")
            reactor = FissionReactor.find
            reactor.set_control_rods(0.8)
            p reactor.get_control_rods, reactor.get_power, reactor.get_temperature, reactor.get_xenon, reactor.get_fuel_rods
            p reactor.get_fuel.map { |rod| [rod.slot, rod.burnup] }, reactor.get_fuel.first, reactor.get_shielding
            reactor.scram
            rtg = RTG.find
            p rtg, RTG == Rtg, rtg.get_output, rtg.get_fuel_left
            bank = BatteryBank.find
            bank.set_mode("charge")
            p bank.get_mode, bank.get_fill, bank.get_energy, bank.get_energy_capacity
            grid = GridInterface.find
            p grid, grid.get_supply, grid.get_limit, grid.powered?, grid.get_cable_count, grid.call("getCableCount")
            p grid.get_names_remote, GridInterface.wrap("back") == grid
            """);
        assertEquals("""
            lua setBurnRate 0.75
            #<Boiler boiler_0>
            100.0
            46
            0.5
            2
            1
            "minecraft:coal"
            12
            #<Inventory::Item name="minecraft:coal" count=12>
            1600
            lua setValve 1
            lua setLoad 0.6
            2050.0
            0.6
            1.0
            500
            1250
            lua reset
            true
            true
            false
            5000
            100000
            lua setBrake false
            lua setPitch 15
            12.5
            90.0
            true
            64
            0.0
            false
            0.25
            7.5
            40.0
            2400
            7.5
            40.0
            2400
            lua setGate 0.5
            3
            1.0
            24
            nil
            lua setControlRods 0.8
            1.0
            0.5
            600.0
            0.0
            2
            [[1, 0.25], [4, 0.0]]
            #<FissionReactor::FuelRod slot=1 burnup=0.25>
            1.0
            lua scram
            #<Rtg rtg_0>
            true
            20
            1.0
            lua setMode charge
            "auto"
            0.5
            8000000
            16000000
            #<GridInterface back>
            1300
            2048
            true
            17
            17
            ["lamp_0", "battery_0"]
            true
            """, result.all());
    }

    @Test
    public void machinesAreFoundByEveryType() {
        var result = run("", """
            furnace = Machine.find
            p furnace, furnace.start, furnace.running?, furnace.get_remaining, furnace.get_progress, furnace.get_made
            p furnace.get_energy_use, furnace.get_energy
            recipe = furnace.get_recipe
            p recipe.class, recipe.inputs.first.name, recipe.inputs.first.count, recipe.output.name, recipe.energy, recipe.time
            item = furnace.get_items.first
            p item.slot, item.name, item.count
            furnace.stop
            p furnace.get_remaining, Machine.find_all.map(&:name), Machine.wrap("lamp_0")
            ok, why = Machine.wrap("crusher_0").start(8)
            p ok, why
            spinner = Centrifuge.find
            spinner.set_speed(1500)
            p spinner, spinner.is_a?(Machine), spinner.get_speed, spinner.get_target_speed, spinner.get_vibration
            p spinner.crashed?, spinner.repair, spinner.start(2), spinner.get_recipe, Centrifuge.wrap("furnace_0")
            """);
        assertEquals("""
            lua furnace_0 start nil
            #<Machine furnace_0>
            [true, nil]
            true
            4
            1.0
            2
            16
            3200
            Machine::Recipe
            "minecraft:raw_iron"
            1
            "minecraft:iron_ingot"
            1600
            100
            1
            "minecraft:raw_iron"
            8
            lua furnace_0 stop
            nil
            ["furnace_0", "crusher_0", "centrifuge_0"]
            nil
            false
            "No input"
            lua setSpeed 1500
            #<Centrifuge centrifuge_0>
            true
            1450.0
            1500.0
            0.125
            lua centrifuge_0 start 2
            true
            [false, "Needs a steel plate"]
            [true, nil]
            nil
            nil
            """, result.all());
    }

    @Test
    public void aLampOnTheGridIsFoundByItsHubName() {
        var result = run("", """
            lamps = Lamp.find_all
            p lamps, Lamp.find, Lamp.wrap("lamp_0"), Lamp.wrap("battery_0")
            grid = GridInterface.find
            grid.get_devices.each { |device| puts "#{device.name} #{device.type}" }
            p grid.get_devices.first
            chandelier = Lamp.wrap(grid.get_devices.first.name)
            chandelier.set_brightness(12)
            chandelier.set_colour(0xFFCC88)
            chandelier.set_on(true)
            p chandelier.get_kind, chandelier.on?, chandelier.get_brightness, chandelier.get_color.to_s(16), chandelier.powered?
            p chandelier.lit?, chandelier.get_power_use, chandelier == lamps[1]
            chandelier.set_color(0x88CCFF)
            p chandelier.get_colour.to_s(16)
            """);
        assertEquals("""
            [#<Lamp left>, #<Lamp lamp_0>]
            #<Lamp left>
            #<Lamp lamp_0>
            nil
            lamp_0 lamp
            battery_0 battery_bank
            #<Device::Record name="lamp_0" type="lamp">
            lua lamp_0 setBrightness 12
            lua lamp_0 setColour 16764040
            lua lamp_0 setOn true
            "chandelier"
            true
            12
            "ffcc88"
            true
            true
            4
            true
            lua lamp_0 setColour 8965375
            "88ccff"
            """, result.all());
    }

    @Test
    public void powerEventsHaveTheirFields() {
        var result = run(POWER_EVENTS, """
            ev = pull_event("turbine_trip")
            p ev.name, ev.side, ev.reason
            ev = pull_event
            p ev.side, ev.damage, ev.values
            ev = pull_event
            p ev.side, ev.reason
            ev = Event.pull
            p ev.side, ev.reason
            ev = pull_event
            p ev.made, ev.reason, ev
            ev = pull_event
            p ev.side, ev
            p Event.new("turbine_damaged", "wind_0", 0.5).damage, Event.new(:machine_done, "crusher_0", 0, "stopped").made
            """);
        assertEquals("""
            "turbine_trip"
            "turbine_0"
            "overspeed"
            "wind_0"
            1.0
            ["wind_0", 1]
            "fission_0"
            "temperature"
            "fission_0"
            "manual"
            4
            "no_input"
            #<Event machine_done side="furnace_0" made=4 reason="no_input">
            "centrifuge_0"
            #<Event centrifuge_crash side="centrifuge_0">
            0.5
            0
            """, result.all());
    }

    @Test
    public void theHelpPageExampleWorks() throws IOException {
        String page;
        try (var stream = RubyPowerTest.class.getResourceAsStream("/data/computercraft/lua/rom/help/ruby.txt")) {
            page = new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        }
        var title = "Every lamp on at brightness 12, and a steam turbine held near 1800 RPM:\n";
        var start = page.indexOf(title);
        assertTrue(start >= 0, "no example in the help page");
        start += title.length();
        var result = run("""
            queue_events(
                { "timer", 1 }, { "turbine_trip", "turbine_0", "overspeed" }, { "timer", 2 },
                { "turbine_trip", "turbine_9", "overspeed" }, { "timer", 3 }
            )
            """, page.substring(start, page.indexOf("\n\n", start) + 1));
        assertEquals("""
            lua left setBrightness 12
            lua left setOn true
            lua lamp_0 setBrightness 12
            lua lamp_0 setOn true
            lua setValve 1
            lua startTimer 1
            lua setLoad 0.625
            lua startTimer 1
            lua reset
            lua setLoad 0.625
            lua startTimer 1
            lua setLoad 0.5
            lua startTimer 1
            """, result.output());
        assertTrue(result.all().contains("Terminated"), result.all());
    }
}
