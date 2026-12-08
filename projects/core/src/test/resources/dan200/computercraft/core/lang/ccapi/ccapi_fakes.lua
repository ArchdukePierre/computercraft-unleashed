-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- Fake computer APIs for the cc.h and <cc> tests: calls that change something are printed, getters return fixed
-- values, and events come from a queue.

local function say(...)
    local t = table.pack(...)
    for i = 1, t.n do t[i] = tostring(t[i]) end
    print("[" .. table.concat(t, " ", 1, t.n) .. "]")
end

local queue = {}
local function pull(filter)
    for i = 1, #queue do
        local ev = queue[i]
        if filter == nil or ev[1] == filter then
            table.remove(queue, i)
            return table.unpack(ev, 1, ev.n)
        end
    end
    error("no event " .. tostring(filter), 0)
end
os.queueEvent = function(...) queue[#queue + 1] = table.pack(...) end
os.pullEvent = pull
os.pullEventRaw = pull
os.getComputerID = function() return 7 end
local label
os.getComputerLabel = function() return label end
os.setComputerLabel = function(l) label = l end
os.clock = function() return 12.5 end
os.time = function() return 6.25 end
os.day = function() return 3 end
os.epoch = function() return 1700000000123 end
os.startTimer = function(t) say("os.startTimer", t) return 11 end
os.cancelTimer = function(id) say("os.cancelTimer", id) end
os.setAlarm = function(t) say("os.setAlarm", t) return 12 end
os.cancelAlarm = function(id) say("os.cancelAlarm", id) end
os.version = function() return "CraftOS 1.9" end
os.sleep = function(t) say("os.sleep", t) end

term = {
    write = function(s) say("term.write", s) end,
    blit = function(a, b, c) say("term.blit", a, b, c) end,
    clear = function() say("term.clear") end,
    clearLine = function() say("term.clearLine") end,
    setCursorPos = function(x, y) say("term.setCursorPos", x, y) end,
    getCursorPos = function() return 3, 4 end,
    getSize = function() return 51, 19 end,
    setCursorBlink = function(b) say("term.setCursorBlink", b) end,
    getCursorBlink = function() return true end,
    setTextColour = function(c) say("term.setTextColour", c) end,
    setBackgroundColour = function(c) say("term.setBackgroundColour", c) end,
    getTextColour = function() return 16384 end,
    getBackgroundColour = function() return 32768 end,
    isColour = function() return true end,
    scroll = function(n) say("term.scroll", n) end,
    setPaletteColour = function(c, r, g, b) say("term.setPaletteColour", c, r, g, b) end,
}

keys = { getName = function(c) if c == 28 then return "enter" end return nil end }

local rs_out = {}
redstone = {
    setOutput = function(s, v) rs_out[s] = v say("redstone.setOutput", s, v) end,
    getOutput = function(s) return rs_out[s] == true end,
    getInput = function(s) return s == "back" end,
    setAnalogOutput = function(s, v) say("redstone.setAnalogOutput", s, v) end,
    getAnalogOutput = function() return 9 end,
    getAnalogInput = function(s) return s == "back" and 15 or 0 end,
    setBundledOutput = function(s, v) say("redstone.setBundledOutput", s, v) end,
    getBundledOutput = function() return 5 end,
    getBundledInput = function() return 6 end,
    testBundledInput = function(_, c) return c == 2 end,
}

local modem = {
    isWireless = function() return true end,
    transmit = function(a, b, m) say("modem.transmit", a, b, m) end,
}
peripheral = {
    isPresent = function(s) return s == "left" end,
    getType = function(s) if s == "left" then return "modem" end return nil end,
    wrap = function(s) if s == "left" then return modem end return nil end,
    find = function(t) if t == "modem" then return modem end return nil end,
    getNames = function() return { "left", "monitor_0" } end,
}

rednet = {
    open = function(s) say("rednet.open", s) end,
    close = function(s) say("rednet.close", s) end,
    isOpen = function(s) return s == "left" end,
    send = function(id, m, p) say("rednet.send", id, m, p) return true end,
    broadcast = function(m, p) say("rednet.broadcast", m, p) end,
    receive = function(p, t) if t then return nil end return 5, "pong", p end,
    host = function(p, h) say("rednet.host", p, h) end,
    lookup = function(_, h) if h == "server" then return 9 end return nil end,
}

local slot = 1
turtle = {
    back = function() return false, "Movement obstructed" end,
    select = function(n) slot = n return true end,
    getSelectedSlot = function() return slot end,
    getItemCount = function(n) return n * 2 end,
    getItemSpace = function(n) return 64 - n * 2 end,
    getItemDetail = function(n) if n == 1 then return { name = "minecraft:coal", count = 2 } end return nil end,
    getFuelLevel = function() return 80 end,
    getFuelLimit = function() return "unlimited" end,
    craft = function() return false, "No matching recipes" end,
    inspect = function() return true, { name = "minecraft:stone" } end,
    inspectUp = function() return false, "No block to inspect" end,
    inspectDown = function() return true, { name = "minecraft:dirt" } end,
}
for _, name in ipairs {
    "forward", "up", "down", "turnLeft", "turnRight", "dig", "digUp", "digDown", "place", "placeUp", "placeDown",
    "detect", "detectUp", "detectDown", "compare", "compareUp", "compareDown", "attack", "attackUp", "attackDown",
    "drop", "dropUp", "dropDown", "suck", "suckUp", "suckDown", "refuel", "transferTo", "equipLeft", "equipRight",
} do
    turtle[name] = function(...) say("turtle." .. name, ...) return true end
end

local dirs = {}
fs = {
    exists = function(p) return p == "rom" or p == "data.txt" or dirs[p] ~= nil end,
    isDir = function(p) return p == "rom" or dirs[p] ~= nil end,
    isReadOnly = function(p) return p == "rom" end,
    makeDir = function(p) dirs[p] = true say("fs.makeDir", p) end,
    delete = function(p) if p == "rom" then error("/rom: Access denied", 0) end say("fs.delete", p) end,
    copy = function(a, b) say("fs.copy", a, b) end,
    move = function(a, b) say("fs.move", a, b) end,
    getSize = function(p) if p == "data.txt" then return 120 end error("/" .. p .. ": No such file", 0) end,
    getFreeSpace = function() return 1000000 end,
    list = function(p) if p == "" then return { "data.txt", "rom" } end error("/" .. p .. ": Not a directory", 0) end,
}

gps = { locate = function() return 10, 64, -3 end }

shell = {
    run = function(c) say("shell.run", c) return c ~= "fail" end,
    dir = function() return "home" end,
}

function pair(a, b) return a + b, a * b end
