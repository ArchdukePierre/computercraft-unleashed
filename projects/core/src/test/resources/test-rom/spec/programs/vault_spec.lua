-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local helpers = require "test_helpers"
local capture = helpers.capture_program
local with_window_lines = helpers.with_window_lines

describe("The vault program", function()
    local function fake_vault(remote)
        local taken = {}
        local all = {
            { name = "minecraft:iron_ingot", displayName = "Iron Ingot", count = 412 },
            { name = "minecraft:raw_iron", displayName = "Raw Iron", count = 96 },
            { name = "minecraft:torch", displayName = "Torch", count = 30 },
        }
        local vault = {
            isRemote = function() return remote end,
            find = function(query)
                local out = {}
                for _, item in ipairs(all) do
                    if item.displayName:lower():find(query:lower(), 1, true) then out[#out + 1] = item end
                end
                return out
            end,
            take = function(name, count)
                taken[#taken + 1] = { name, count }
                return count
            end,
            getEnergy = function() return 1200 end,
            getCost = function() return 3 end,
            store = function() return 5 end,
            link = function() return true end,
        }
        return vault, taken
    end

    local function events(list)
        local i = 0
        stub(os, "pullEvent", function()
            i = i + 1
            local event = list[i]
            if not event then error("Terminated", 0) end
            return table.unpack(event)
        end)
    end

    local function trim(line) return (line:gsub("%s+$", "")) end

    it("says what to do when there is no vault", function()
        stub(peripheral, "find", function() return nil end)
        expect(capture("vault")):matches {
            ok = true,
            output = "Put a Vault Core next to this computer, or craft a Vault Link onto your pocket computer.\n",
            error = "No Vault found.\n",
        }
    end)

    it("finds items as you type and takes a stack or one", function()
        local vault, taken = fake_vault(false)
        stub(peripheral, "find", function() return vault end)
        events { { "char", "i" }, { "char", "r" }, { "key", keys.down }, { "key", keys.enter }, { "key", keys.tab } }

        local lines = with_window_lines(51, 19, function() shell.run("vault") end)

        expect(taken):same { { "minecraft:raw_iron", 64 }, { "minecraft:raw_iron", 1 } }
        expect(trim(lines[1])):equals("Vault" .. (" "):rep(51 - 5 - 7) .. "1200 FE")
        expect(lines[2]:sub(1, 8)):equals("Find: ir")
        expect(trim(lines[3])):equals(" Iron Ingot" .. (" "):rep(51 - 11 - 4) .. "412")
        expect(trim(lines[4])):equals(" Raw Iron" .. (" "):rep(51 - 9 - 3) .. "96")
        expect(trim(lines[5])):equals("")
        expect(trim(lines[18])):equals("Took 1 Raw Iron")
        expect(trim(lines[19])):equals("Enter: take 64  Tab: take 1  Ctrl: menu")
    end)

    it("links a pocket computer from the Ctrl menu, and fits a pocket screen", function()
        local vault = fake_vault(true)
        stub(peripheral, "find", function() return vault end)
        events { { "key", keys.leftCtrl }, { "key", keys.enter } }

        local lines = with_window_lines(26, 20, function() shell.run("vault") end)

        expect(trim(lines[1])):equals("Vault" .. (" "):rep(26 - 5 - 9) .. "3 FE each")
        expect(trim(lines[19])):equals("Linked to the nearest Vaul")
        expect(trim(lines[20])):equals("Enter:take Tab:1 Ctrl:menu")
    end)
end)
