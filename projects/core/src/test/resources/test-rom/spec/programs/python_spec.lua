-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local capture = require "test_helpers".capture_program

describe("The python program", function()
    local function write_file(path, contents)
        local file = fs.open(path, "w")
        file.write(contents)
        file.close()
    end

    it("runs a file with arguments", function()
        write_file("/tmp/python/hello.py", "import sys\nprint('Hello', 6 * 7, sys.argv[1:])\nprint(f'{2 ** 100:,}')\n")
        expect(capture("python", "/tmp/python/hello.py", "a", "b"))
            :matches { ok = true, output = "Hello 42 ['a', 'b']\n1,267,650,600,228,229,401,496,703,205,376\n", error = "" }
    end)

    it("runs code given with -c", function()
        expect(capture("python", "-c", '"print(sum(x * x for x in range(10)))"'))
            :matches { ok = true, output = "285\n", error = "" }
    end)

    it("reports compile errors like CPython", function()
        write_file("/tmp/python/bad.py", "print('never runs')\nx = (1 +\n")
        expect(capture("python", "/tmp/python/bad.py")):matches {
            ok = false,
            output = "",
            error = '  File "/tmp/python/bad.py", line 2\n    x = (1 +\n        ^\nSyntaxError: \'(\' was never closed\n',
        }
    end)

    it("reports runtime errors with a traceback", function()
        write_file("/tmp/python/boom.py", "def f(n):\n    return 10 / n\nprint(f(2))\nprint(f(0))\n")
        expect(capture("python", "/tmp/python/boom.py")):matches {
            ok = false,
            output = "5.0\n",
            error = 'Traceback (most recent call last):\n'
                .. '  File "/tmp/python/boom.py", line 4, in <module>\n'
                .. '    print(f(0))\n'
                .. '  File "/tmp/python/boom.py", line 2, in f\n'
                .. '    return 10 / n\n'
                .. 'ZeroDivisionError: division by zero\n',
        }
    end)

    it("calls the computer's APIs", function()
        write_file("/tmp/python/api.py", table.concat({
            "from cc import os",
            "import term, colors",
            "w, h = term.get_size()",
            "print(os.get_computer_id() == os.getComputerID(), w > 0, h > 0)",
            "print(colors.RED == colors.red, isinstance(os.clock(), (int, float)))",
        }, "\n") .. "\n")
        expect(capture("python", "/tmp/python/api.py"))
            :matches { ok = true, output = "True True True\nTrue True\n", error = "" }
    end)

    it("yields during long computations and keeps the events", function()
        write_file("/tmp/python/busy.py", table.concat({
            "import time",
            "from cc import os as ccos",
            "start = time.time()",
            "n = 0",
            "while time.time() - start < 2:",
            "    n += 1",
            "event = ccos.pull_event('probe')",
            "print('done', n > 0, event[0], event[1])",
        }, "\n") .. "\n")

        os.queueEvent("probe", "hello")
        local breaths, seen, finished, result = 0, 0, false, nil
        parallel.waitForAll(
            function()
                result = capture("python", "/tmp/python/busy.py")
                finished = true
                os.queueEvent("python_finished")
            end,
            function()
                while not finished do
                    local name = os.pullEvent()
                    if name == "lang_breathe" then breaths = breaths + 1 end
                    if name == "probe" then seen = seen + 1 end
                end
            end
        )

        expect(result):matches { ok = true, output = "done True probe hello\n", error = "" }
        expect(breaths >= 1):eq(true)
        expect(seen):describe("probe events seen next to the program"):eq(1)
    end)

    it("runs functions in parallel, which take no arguments", function()
        write_file("/tmp/python/par.py", table.concat({
            "import parallel",
            "from cc import os as ccos",
            "log = []",
            "def ticker():",
            "    for i in range(3):",
            "        ccos.queue_event('python_tick', i)",
            "        ccos.pull_event('python_tick')",
            "        log.append(i)",
            "def other():",
            "    log.append('other')",
            "parallel.wait_for_all(ticker, other)",
            "print(sorted(map(str, log)))",
        }, "\n") .. "\n")
        expect(capture("python", "/tmp/python/par.py"))
            :matches { ok = true, output = "['0', '1', '2', 'other']\n", error = "" }
    end)

    it("stops on Ctrl+T while it compiles", function()
        write_file("/tmp/python/never.py", "print('never runs')\n")
        os.queueEvent("terminate")
        expect(capture("python", "/tmp/python/never.py")):matches { ok = false, output = "", error = "Terminated\n" }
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
        write_file("/tmp/python/devices.py", table.concat({
            "from cc import Monitor, Inventory, pull_event, colors",
            "mon = Monitor.find()",
            "print(mon.name(), mon.get_size())",
            "mon.set_text_scale(0.5)",
            "mon.clear()",
            "mon.write_at(1, 1, 'Touch me', colors.YELLOW)",
            "inv = Inventory.wrap('left')",
            "print({slot: (item.name, item.count) for slot, item in inv.list().items()})",
            "ev = pull_event('monitor_touch')",
            "print(ev.name, ev.side, ev.x, ev.y, ev.side == mon.name())",
            "ev = pull_event('key')",
            "print(ev.name, ev.key, ev.held)",
            "ev = pull_event('char')",
            "print(ev.name, repr(ev.ch))",
            "ev = pull_event('modem_message')",
            "print(ev.name, ev.side, ev.channel, ev.reply_channel, ev.message, ev.distance)",
        }, "\n") .. "\n")
        os.queueEvent("monitor_touch", "monitor_0", 3, 4)
        os.queueEvent("key", keys.enter, true)
        os.queueEvent("char", "a")
        os.queueEvent("modem_message", "back", 5, 6, { "hi" }, 8)
        expect(capture("python", "/tmp/python/devices.py")):matches {
            ok = true,
            output = "monitor_0 (29, 12)\n"
                .. "{1: ('minecraft:dirt', 3), 3: ('minecraft:stone', 1)}\n"
                .. "monitor_touch monitor_0 3 4 True\n"
                .. "key " .. keys.enter .. " True\n"
                .. "char 'a'\n"
                .. "modem_message back 5 6 ['hi'] 8\n",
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
        write_file("/tmp/python/unleashed.py", table.concat({
            "from cc import FusionReactor, ArController, pull_event",
            "reactor = FusionReactor.find()",
            "hud = ArController.find()",
            "ok, why = reactor.ignite()",
            "label = hud.add_text(1, 2, why, 0xFF0000)",
            "print(ok, why, label, reactor.get_temperature())",
            "ev = pull_event('ar_viewer')",
            "print(ev.side, ev.player, ev.wearing)",
            "ev = pull_event('fusion_quench')",
            "print(ev.side, ev.reason)",
        }, "\n") .. "\n")
        os.queueEvent("ar_viewer", "ar_0", "Alex", true)
        os.queueEvent("fusion_quench", "reactor_0", "cold")
        expect(capture("python", "/tmp/python/unleashed.py")):matches {
            ok = true,
            output = "False Needs deuterium 7 12.0\nar_0 Alex True\nreactor_0 cold\n",
            error = "",
        }
        expect(table.concat(calls, " ")):eq(
            "reactor_0.ignite() ar_0.addText(1, 2, Needs deuterium, 16711680, nil) reactor_0.getTemperature()")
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
        write_file("/tmp/python/power.py", table.concat({
            "from cc import Lamp, SteamTurbine, GridInterface, pull_event",
            "for lamp in Lamp.find_all():",
            "    lamp.set_on(True)",
            "turbine = SteamTurbine.find()",
            "names = [d.name for d in GridInterface.find().get_devices()]",
            "print(names, Lamp.wrap('lamp_0'), turbine.get_rotor_speed())",
            "ev = pull_event('turbine_trip')",
            "print(ev.side, ev.reason)",
            "ev = pull_event('machine_done')",
            "print(ev.side, ev.made, ev.reason)",
        }, "\n") .. "\n")
        os.queueEvent("turbine_trip", "turbine_0", "overspeed")
        os.queueEvent("machine_done", "furnace_0", 3, "done")
        expect(capture("python", "/tmp/python/power.py")):matches {
            ok = true,
            output = "['lamp_0', 'turbine_0'] Lamp('lamp_0') 2050.0\nturbine_0 overspeed\nfurnace_0 3 done\n",
            error = "",
        }
        expect(table.concat(calls, " ")):eq(
            "left.setOn(true) lamp_0.setOn(true) back.getDevices() turbine_0.getRotorSpeed()")
    end)

    it("reads and writes files and imports modules", function()
        write_file("/tmp/python/helper.py", "def shout(s):\n    return s.upper() + '!'\n")
        write_file("/tmp/python/files.py", table.concat({
            "import helper, os",
            "with open('/tmp/python/out.txt', 'w') as f:",
            "    f.write('line one\\nline two\\n')",
            "with open('/tmp/python/out.txt') as f:",
            "    print([l.strip() for l in f])",
            "print(helper.shout('hi'), os.path.exists('/tmp/python/out.txt'), 'files.py' in os.listdir('/tmp/python'))",
        }, "\n") .. "\n")
        expect(capture("python", "/tmp/python/files.py"))
            :matches { ok = true, output = "['line one', 'line two']\nHI! True True\n", error = "" }
    end)
end)
