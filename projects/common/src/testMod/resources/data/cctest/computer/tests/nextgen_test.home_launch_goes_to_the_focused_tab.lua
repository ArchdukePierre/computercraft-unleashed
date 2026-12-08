-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- With multishell, an app opened from the home screen goes only to the tab being looked at, like typing does.

test.assert(multishell, "This test needs multishell")

local probe = "home_launch_tab_probe.lua"
local handle = fs.open(probe, "w")
handle.write("_G.home_launch_tab_count = (_G.home_launch_tab_count or 0) + 1\n")
handle.close()

_G.home_launch_tab_count = 0

local tab = shell.openTab("shell")
sleep(0.1)

os.queueEvent("home_launch", "home_launch_tab_probe")
sleep(0.2)
test.eq(0, _G.home_launch_tab_count, "A tab in the background should not run it")

multishell.setFocus(tab)
sleep(0.1)
os.queueEvent("home_launch", "home_launch_tab_probe")
for _ = 1, 40 do
    if _G.home_launch_tab_count > 0 then break end
    sleep(0.05)
end
sleep(0.2)
fs.delete(probe)

test.eq(1, _G.home_launch_tab_count, "The tab being looked at should run it once")
