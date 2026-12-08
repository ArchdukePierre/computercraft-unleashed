-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- Vault: find anything in your storage and take it.
--
-- On a computer next to a Vault Core, what you take goes into the chest on top of the core.
-- On a pocket computer with a Vault Link, it goes straight into your inventory.
--
-- Make it your own: `copy rom/programs/vault.lua myvault.lua`, then `edit myvault.lua`.

-- Settings: change these to suit you. ----------------------------------------------------
local TAKE = 64
local REFRESH = 2

local vault = peripheral.find("vault")
if not vault then
    printError("No Vault found.")
    print("Put a Vault Core next to this computer, or craft a Vault Link onto your pocket computer.")
    return
end

local remote = vault.isRemote()
local colour = term.isColour()
local width, height = term.getSize()

local query = ""
local items = {}
local selected = 1
local scroll = 0
local message = ""
local menu = false
local choice = 1

local function menuEntries()
    if remote then return { "Link", "Exit" } end
    return { "Put away", "Exit" }
end

local function refresh()
    local ok, result = pcall(vault.find, query)
    if ok then
        items = result
    else
        items = {}
        message = result
    end
    selected = math.max(1, math.min(selected, #items))
end

local function take(count)
    local item = items[selected]
    if not item then return end
    local moved, err = vault.take(item.name, count)
    if moved and moved > 0 then
        message = ("Took %d %s"):format(moved, item.displayName)
    else
        message = err or ("No %s left"):format(item.displayName)
    end
    refresh()
end

local function runMenu(entry)
    if entry == "Link" then
        local ok, err = vault.link()
        message = ok and "Linked to the nearest Vault Core" or err
    elseif entry == "Put away" then
        local moved, err = vault.store()
        message = moved and ("Put away %d items"):format(moved) or err
    end
    refresh()
end

local function draw()
    local listTop, listHeight = 3, height - 4
    if selected <= scroll then scroll = selected - 1 end
    if selected > scroll + listHeight then scroll = selected - listHeight end

    term.setBackgroundColour(colours.black)
    term.clear()

    term.setCursorPos(1, 1)
    term.setTextColour(colour and colours.orange or colours.white)
    term.write("Vault")
    local ok, info
    if remote then
        ok, info = pcall(vault.getCost)
        info = ok and info and (info .. " FE each") or nil
    else
        ok, info = pcall(vault.getEnergy)
        info = ok and (info .. " FE") or nil
    end
    if info then
        term.setTextColour(colours.lightGrey)
        term.setCursorPos(width - #info + 1, 1)
        term.write(info)
    end

    term.setCursorPos(1, 2)
    term.setTextColour(colours.white)
    term.write("Find: " .. query)

    for row = 1, listHeight do
        local index = scroll + row
        local item = items[index]
        if item then
            local count = tostring(item.count)
            local room = width - #count - 2
            local name = item.displayName:sub(1, room)
            if index == selected then
                term.setBackgroundColour(colour and colours.grey or colours.white)
                term.setTextColour(colour and colours.white or colours.black)
            else
                term.setBackgroundColour(colours.black)
                term.setTextColour(colours.white)
            end
            term.setCursorPos(1, listTop + row - 1)
            term.write(" " .. name .. (" "):rep(room - #name) .. count .. " ")
        end
    end
    term.setBackgroundColour(colours.black)
    if #items == 0 and message == "" then
        term.setCursorPos(2, listTop)
        term.setTextColour(colours.lightGrey)
        term.write(query == "" and "Nothing in storage yet" or "Nothing matches")
    end

    term.setCursorPos(1, height - 1)
    term.setTextColour(colour and colours.yellow or colours.white)
    term.write(message:sub(1, width))
    term.setCursorPos(1, height)
    term.setTextColour(colours.lightGrey)
    if menu then
        for i, entry in ipairs(menuEntries()) do
            term.write(i == choice and "[" .. entry .. "] " or " " .. entry .. "  ")
        end
    elseif width >= 40 then
        term.write(("Enter: take %d  Tab: take 1  Ctrl: menu"):format(TAKE))
    else
        term.write("Enter:take Tab:1 Ctrl:menu")
    end

    term.setTextColour(colours.white)
    term.setCursorPos(math.min(width, 7 + #query), 2)
    term.setCursorBlink(not menu)
end

refresh()
draw()
local timer = os.startTimer(REFRESH)
while true do
    local event, a, b, c = os.pullEvent()
    if event == "char" and not menu then
        query, selected, message = query .. a, 1, ""
        refresh()
    elseif event == "key" and menu then
        local entries = menuEntries()
        if a == keys.left then
            choice = math.max(1, choice - 1)
        elseif a == keys.right then
            choice = math.min(#entries, choice + 1)
        elseif a == keys.enter or a == keys.numPadEnter then
            menu = false
            if entries[choice] == "Exit" then break end
            runMenu(entries[choice])
        elseif a == keys.leftCtrl or a == keys.rightCtrl then
            menu = false
        end
    elseif event == "key" then
        if a == keys.backspace then
            query, selected, message = query:sub(1, -2), 1, ""
            refresh()
        elseif a == keys.up then
            selected = math.max(1, selected - 1)
        elseif a == keys.down then
            selected = math.min(#items, selected + 1)
        elseif a == keys.enter or a == keys.numPadEnter then
            take(TAKE)
        elseif a == keys.tab then
            take(1)
        elseif a == keys.leftCtrl or a == keys.rightCtrl then
            menu, choice = true, 1
        end
    elseif event == "mouse_click" and b and c then
        local index = scroll + c - 2
        if items[index] then
            selected = index
            take(a == 1 and TAKE or 1)
        end
    elseif event == "mouse_scroll" then
        selected = math.max(1, math.min(#items, selected + a))
    elseif event == "timer" and a == timer then
        refresh()
        timer = os.startTimer(REFRESH)
    elseif event == "term_resize" then
        width, height = term.getSize()
    end
    draw()
end

term.setBackgroundColour(colours.black)
term.setTextColour(colours.white)
term.clear()
term.setCursorPos(1, 1)
