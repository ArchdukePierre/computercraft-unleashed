-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/device package: finding peripherals by type, for the device packages (cc/monitor, cc/printer ...).

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local L = require "cc.internal.golang.cc_lua"

local M = {}

local function has(name, kind)
    return kind ~= "" and peripheral.hasType(name, kind) == true
end

function M.Names(kind, kind2)
    local out = {}
    for _, name in ipairs(peripheral.getNames()) do
        if has(name, kind) or has(name, kind2) then out[#out + 1] = name end
    end
    return { out, 1, #out, #out }
end

function M.Has(name, kind) return has(name, kind) end

function M.Display(text) return R.display(text) end

function M.List(name)
    local list = peripheral.call(name, "list")
    local slots, items = {}, {}
    if type(list) == "table" then
        for slot, item in pairs(list) do
            if type(slot) == "number" and type(item) == "table" then slots[#slots + 1] = slot end
        end
    end
    table.sort(slots)
    for i, slot in ipairs(slots) do items[i] = L.toGo(list[slot]) end
    return { slots, 1, #slots, #slots }, { items, 1, #items, #items }
end

return M
