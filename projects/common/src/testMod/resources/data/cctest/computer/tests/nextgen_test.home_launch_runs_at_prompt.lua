-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- An app opened from the home screen sends a "home_launch" event. A shell waiting at its prompt runs the command as if
-- it had been typed, once. A program which is running (like this test) just ignores it.

local probe = "home_launch_probe.lua"
local handle = fs.open(probe, "w")
handle.write("_G.home_launch_count = (_G.home_launch_count or 0) + 1\n_G.home_launch_args = { ... }\n")
handle.close()

_G.home_launch_count = 0
os.queueEvent("home_launch", "home_launch_probe")
sleep(0.1)
test.eq(0, _G.home_launch_count, "A running program should ignore the event")

local ok, err = pcall(parallel.waitForAny,
    function() shell.run("shell") end,
    function()
        sleep(0.1)
        os.queueEvent("home_launch", 'home_launch_probe "two words" x')
        for _ = 1, 40 do
            if _G.home_launch_count > 0 then break end
            sleep(0.05)
        end
        sleep(0.2)
    end
)
fs.delete(probe)
if not ok then error(err, 0) end

test.eq(1, _G.home_launch_count, "The shell should run the command once")
test.eq("two words", _G.home_launch_args[1], "First argument")
test.eq("x", _G.home_launch_args[2], "Second argument")
