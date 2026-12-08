-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local capture = require "test_helpers".capture_program

describe("The ruby program", function()
    local function write_file(path, contents)
        local handle = fs.open(path, "w")
        handle.write(contents)
        handle.close()
    end

    it("runs a program with arguments", function()
        write_file("/test-files/ruby/hello.rb", 'puts "Hello, #{ARGV[0]}!"\np [1, 2, 3].map { _1 * 2 }\n')
        expect(capture("ruby", "/test-files/ruby/hello.rb", "World"))
            :matches { ok = true, output = "Hello, World!\n[2, 4, 6]\n", error = "" }
    end)

    it("finds a program without its extension", function()
        write_file("/test-files/ruby/short.rb", "puts :found\n")
        expect(capture("ruby", "/test-files/ruby/short"))
            :matches { ok = true, output = "found\n", error = "" }
    end)

    it("runs code given with -e", function()
        expect(capture("ruby", "-e", '"puts [1, 2, 3].sum"'))
            :matches { ok = true, output = "6\n", error = "" }
    end)

    it("calls the computer's APIs", function()
        write_file("/test-files/ruby/api.rb", "w, h = Term.get_size\nputs w > 0 && h > 0\nputs Os.get_computer_id\nputs Colors::RED\n")
        expect(capture("ruby", "/test-files/ruby/api.rb"))
            :matches { ok = true, output = "true\n" .. os.getComputerID() .. "\n" .. colors.red .. "\n", error = "" }
    end)

    it("shows compile errors with the line and a caret", function()
        write_file("/test-files/ruby/bad.rb", "puts(1, 2\nend\n")
        expect(capture("ruby", "/test-files/ruby/bad.rb"))
            :matches { ok = false, output = "", error = "/test-files/ruby/bad.rb:2: syntax error, unexpected 'end', expecting ')'\nend\n^\n" }
    end)

    it("loads other files with require and require_relative", function()
        write_file("/test-files/ruby/lib/helper.rb", "def helper = \"from helper\"\nHELPER = 1\n")
        write_file("/test-files/ruby/other.rb", "OTHER = :other\n")
        write_file("/test-files/ruby/uses.rb",
            "require_relative \"lib/helper\"\nrequire \"other\"\nrequire \"set\"\nputs helper, HELPER, OTHER, Set[1, 1].size\n")
        expect(capture("ruby", "/test-files/ruby/uses.rb"))
            :matches { ok = true, output = "from helper\n1\nother\n1\n", error = "" }
    end)

    it("checks a program with -c", function()
        write_file("/test-files/ruby/fine.rb", "def f = 1\n")
        expect(capture("ruby", "-c", "/test-files/ruby/fine.rb"))
            :matches { ok = true, output = "Syntax OK\n", error = "" }
    end)

    it("prints uncaught exceptions with a backtrace", function()
        write_file("/test-files/ruby/divide.rb", "def divide(a, b)\n  a / b\nend\nputs \"before\"\ndivide(1, 0)\n")
        expect(capture("ruby", "/test-files/ruby/divide.rb")):matches {
            ok = false,
            output = "before\n",
            error = "/test-files/ruby/divide.rb:2:in 'Object#divide': divided by 0 (ZeroDivisionError)\n"
                .. "\tfrom /test-files/ruby/divide.rb:5:in '<main>'\n",
        }
    end)

    it("keeps big integers exact and forgets rescued exceptions", function()
        write_file("/test-files/ruby/big.rb", table.concat({
            "def fact(n) = n <= 1 ? 1 : n * fact(n - 1)",
            "puts fact(25)",
            "begin",
            "  raise \"handled\"",
            "rescue => e",
            "  puts e.message",
            "end",
            "p $!",
            "raise \"last\"",
            "",
        }, "\n"))
        expect(capture("ruby", "/test-files/ruby/big.rb")):matches {
            ok = false,
            output = "15511210043330985984000000\nhandled\nnil\n",
            error = "/test-files/ruby/big.rb:9:in '<main>': last (RuntimeError)\n",
        }
    end)

    it("lets the computer breathe in a long loop and keeps the events", function()
        write_file("/test-files/ruby/busy.rb", table.concat({
            "Os.queue_event(\"mine\")",
            "start = Os.clock",
            "n = 0",
            "n += 1 while Os.clock < start + 1.5",
            "event = Os.pull_event(\"mine\")",
            "puts n > 0, event.inspect",
            "",
        }, "\n"))
        expect(capture("ruby", "/test-files/ruby/busy.rb"))
            :matches { ok = true, output = "true\n\"mine\"\n", error = "" }
    end)

    it("keeps the events to itself while it breathes", function()
        write_file("/test-files/ruby/neighbour.rb", table.concat({
            "start = Os.epoch(\"utc\")",
            "n = 0",
            "n += 1 while Os.epoch(\"utc\") < start + 2000",
            "event = Os.pull_event(\"probe\")",
            "puts n > 0, Array(event).first.inspect",
            "",
        }, "\n"))
        local probes, done, result = 0, false, nil
        os.queueEvent("probe", "ok")
        parallel.waitForAll(function()
            result = capture("ruby", "/test-files/ruby/neighbour.rb")
            done = true
            os.queueEvent("spec_done")
        end, function()
            while not done do
                if os.pullEvent() == "probe" then probes = probes + 1 end
            end
        end)
        expect(result):matches { ok = true, output = "true\n\"probe\"\n", error = "" }
        expect(probes):eq(1)
    end)

    local function stub_devices()
        local calls = {}
        local types = { left = { "inventory" }, monitor_0 = { "monitor" } }
        stub(peripheral, "getNames", function() return { "left", "monitor_0" } end)
        stub(peripheral, "isPresent", function(name) return types[name] ~= nil end)
        stub(peripheral, "hasType", function(name, kind)
            if not types[name] then return nil end
            return types[name][1] == kind
        end)
        stub(peripheral, "getMethods", function(name)
            if name == "left" then return { "list", "size" } end
            return { "getSize", "setTextScale", "setCursorPos", "setTextColour", "write", "clear" }
        end)
        stub(peripheral, "call", function(name, method, ...)
            local args = table.pack(...)
            for i = 1, args.n do args[i] = tostring(args[i]) end
            calls[#calls + 1] = name .. "." .. method .. "(" .. table.concat(args, ", ", 1, args.n) .. ")"
            if method == "getSize" then return 29, 12 end
            if method == "list" then return { { name = "minecraft:dirt", count = 3 }, [3] = { name = "minecraft:stone", count = 1 } } end
        end)
        return calls
    end

    it("finds devices and gives typed events", function()
        local calls = stub_devices()
        write_file("/test-files/ruby/devices.rb", table.concat({
            "mon = Monitor.find",
            "p mon.name, mon.get_size",
            "mon.set_text_scale(0.5)",
            "mon.clear",
            "mon.write_at(1, 1, \"Touch me\", Colors::YELLOW)",
            "inv = Inventory.wrap(\"left\")",
            "p inv.list.transform_values { |item| [item.name, item.count] }",
            "ev = pull_event(\"monitor_touch\")",
            "puts [ev.name, ev.side, ev.x, ev.y, ev.side == mon.name].join(\" \")",
            "ev = pull_event(\"key\")",
            "puts [ev.name, ev.key, ev.held?].join(\" \")",
            "ev = Event.pull(\"char\")",
            "p ev.ch",
            "ev = pull_event(\"modem_message\")",
            "p [ev.side, ev.channel, ev.reply_channel, ev.message, ev.distance]",
            "p Os.pull_event(\"ruby_done\")",
            "",
        }, "\n"))
        os.queueEvent("monitor_touch", "monitor_0", 3, 4)
        os.queueEvent("key", keys.enter, true)
        os.queueEvent("char", "a")
        os.queueEvent("modem_message", "back", 5, 6, { "hi" }, 8)
        os.queueEvent("ruby_done", 42)
        expect(capture("ruby", "/test-files/ruby/devices.rb")):matches {
            ok = true,
            output = "\"monitor_0\"\n[29, 12]\n"
                .. "{1 => [\"minecraft:dirt\", 3], 3 => [\"minecraft:stone\", 1]}\n"
                .. "monitor_touch monitor_0 3 4 true\n"
                .. "key " .. keys.enter .. " true\n"
                .. "\"a\"\n"
                .. "[\"back\", 5, 6, [\"hi\"], 8]\n"
                .. "[\"ruby_done\", 42]\n",
            error = "",
        }
        expect(table.concat(calls, " ")):eq("monitor_0.getSize() monitor_0.setTextScale(0.5) monitor_0.clear() "
            .. "monitor_0.setCursorPos(1, 1) monitor_0.setTextColour(" .. colors.yellow .. ") monitor_0.write(Touch me) "
            .. "left.list()")
    end)

    local function stub_machines()
        local calls = {}
        local kinds = { reactor_0 = "fusion_reactor", ar_0 = "ar_controller" }
        stub(peripheral, "getNames", function() return { "reactor_0", "ar_0" } end)
        stub(peripheral, "isPresent", function(name) return kinds[name] ~= nil end)
        stub(peripheral, "hasType", function(name, kind)
            if not kinds[name] then return nil end
            return kinds[name] == kind
        end)
        stub(peripheral, "getMethods", function() return {} end)
        stub(peripheral, "call", function(name, method, ...)
            local args = table.pack(...)
            for i = 1, args.n do args[i] = tostring(args[i]) end
            calls[#calls + 1] = name .. "." .. method .. "(" .. table.concat(args, ", ", 1, args.n) .. ")"
            if method == "ignite" then return false, "Needs deuterium" end
            if method == "addText" then return 7 end
            if method == "getTemperature" then return 12 end
        end)
        return calls
    end

    it("drives the Unleashed machines and gives their events", function()
        local calls = stub_machines()
        write_file("/test-files/ruby/unleashed.rb", table.concat({
            "reactor = FusionReactor.find",
            "hud = ArController.find",
            "ok, why = reactor.ignite",
            "label = hud.add_text(1, 2, why, 0xFF0000)",
            "p ok, why, label, reactor.get_temperature",
            "ev = pull_event(\"ar_viewer\")",
            "puts [ev.side, ev.player, ev.wearing?].join(\" \")",
            "ev = pull_event(\"fusion_quench\")",
            "puts [ev.side, ev.reason].join(\" \")",
            "",
        }, "\n"))
        os.queueEvent("ar_viewer", "ar_0", "Alex", true)
        os.queueEvent("fusion_quench", "reactor_0", "cold")
        expect(capture("ruby", "/test-files/ruby/unleashed.rb")):matches {
            ok = true,
            output = "false\n\"Needs deuterium\"\n7\n12.0\nar_0 Alex true\nreactor_0 cold\n",
            error = "",
        }
        expect(table.concat(calls, " ")):eq(
            "reactor_0.ignite() ar_0.addText(1, 2, Needs deuterium, 16711680) reactor_0.getTemperature()")
    end)

    local function stub_grid()
        local calls = {}
        local types = {
            left = { lamp = true }, back = { grid_interface = true, peripheral_hub = true },
            lamp_0 = { lamp = true }, turbine_0 = { steam_turbine = true },
        }
        stub(peripheral, "getNames", function() return { "left", "back", "lamp_0", "turbine_0" } end)
        stub(peripheral, "isPresent", function(name) return types[name] ~= nil end)
        stub(peripheral, "hasType", function(name, kind)
            if not types[name] then return nil end
            return types[name][kind] == true
        end)
        stub(peripheral, "getMethods", function() return {} end)
        stub(peripheral, "call", function(name, method, ...)
            local args = table.pack(...)
            for i = 1, args.n do args[i] = tostring(args[i]) end
            calls[#calls + 1] = name .. "." .. method .. "(" .. table.concat(args, ", ", 1, args.n) .. ")"
            if method == "getRotorSpeed" then return 2050 end
            if method == "getDevices" then
                return { { name = "lamp_0", type = "lamp" }, { name = "turbine_0", type = "steam_turbine" } }
            end
        end)
        return calls
    end

    it("drives the power devices on a grid and gives their events", function()
        local calls = stub_grid()
        write_file("/test-files/ruby/power.rb", table.concat({
            "Lamp.find_all.each { |lamp| lamp.set_on(true) }",
            "turbine = SteamTurbine.find",
            "p GridInterface.find.get_devices.map(&:name), Lamp.wrap(\"lamp_0\"), turbine.get_rotor_speed",
            "ev = pull_event(\"turbine_trip\")",
            "puts [ev.side, ev.reason].join(\" \")",
            "ev = pull_event(\"machine_done\")",
            "puts [ev.side, ev.made, ev.reason].join(\" \")",
            "",
        }, "\n"))
        os.queueEvent("turbine_trip", "turbine_0", "overspeed")
        os.queueEvent("machine_done", "furnace_0", 3, "done")
        expect(capture("ruby", "/test-files/ruby/power.rb")):matches {
            ok = true,
            output = "[\"lamp_0\", \"turbine_0\"]\n#<Lamp lamp_0>\n2050.0\nturbine_0 overspeed\nfurnace_0 3 done\n",
            error = "",
        }
        expect(table.concat(calls, " ")):eq(
            "left.setOn(true) lamp_0.setOn(true) back.getDevices() turbine_0.getRotorSpeed()")
    end)

    it("reports a missing program", function()
        expect(capture("ruby", "/test-files/ruby/missing.rb"))
            :matches { ok = false, output = "", error = "ruby: No such file or directory -- /test-files/ruby/missing.rb (LoadError)\n" }
    end)

    it("uses the exit status", function()
        expect(capture("ruby", "-e", '"exit 3"')):matches { ok = false, output = "", error = "" }
        expect(capture("ruby", "-e", "exit")):matches { ok = true, output = "", error = "" }
    end)
end)
