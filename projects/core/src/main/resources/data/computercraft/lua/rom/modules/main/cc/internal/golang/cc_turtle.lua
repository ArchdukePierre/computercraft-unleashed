-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/turtle package: moving and using a turtle.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local L = require "cc.internal.golang.cc_lua"

local M = {}

local function api()
    if type(turtle) ~= "table" then R.panic("cc/turtle: this computer is not a turtle") end
    return turtle
end

local function action(name)
    return function(...)
        local ok, why = api()[name](...)
        return ok == true, why or ""
    end
end

for go, lua in pairs {
    Forward = "forward", Back = "back", Up = "up", Down = "down", TurnLeft = "turnLeft", TurnRight = "turnRight",
    Dig = "dig", DigUp = "digUp", DigDown = "digDown", Place = "place", PlaceUp = "placeUp", PlaceDown = "placeDown",
    Attack = "attack", AttackUp = "attackUp", AttackDown = "attackDown", Drop = "drop", DropUp = "dropUp",
    DropDown = "dropDown", Suck = "suck", SuckUp = "suckUp", SuckDown = "suckDown", Refuel = "refuel",
    EquipLeft = "equipLeft", EquipRight = "equipRight", Craft = "craft",
} do
    M[go] = action(lua)
end

local function test(name)
    return function(...) return api()[name](...) == true end
end

for go, lua in pairs {
    Detect = "detect", DetectUp = "detectUp", DetectDown = "detectDown", Compare = "compare", CompareUp = "compareUp",
    CompareDown = "compareDown", CompareTo = "compareTo", Select = "select", TransferTo = "transferTo",
} do
    M[go] = test(lua)
end

function M.GetSelectedSlot() return api().getSelectedSlot() end
function M.GetItemCount(slot) return api().getItemCount(slot) end
function M.GetItemSpace(slot) return api().getItemSpace(slot) end

function M.GetItemDetail(slot)
    local d = api().getItemDetail(slot)
    if type(d) ~= "table" then return { "", 0 }, false end
    return { d.name or "", d.count or 0 }, true
end

local function number(v)
    if type(v) == "number" then return v end
    return -1
end

function M.GetFuelLevel() return number(api().getFuelLevel()) end
function M.GetFuelLimit() return number(api().getFuelLimit()) end

local function block(ok, info)
    if not ok or type(info) ~= "table" then return { "", R.NILM, R.NILM }, false end
    local state, tags = R.makem(), R.makem()
    for k, v in pairs(info.state or {}) do R.mset(state, tostring(k), R.tonilv(L.toGo(v))) end
    for k, v in pairs(info.tags or {}) do if v then R.mset(tags, tostring(k), true) end end
    return { info.name or "", state, tags }, true
end

function M.Inspect() return block(api().inspect()) end
function M.InspectUp() return block(api().inspectUp()) end
function M.InspectDown() return block(api().inspectDown()) end

return M
