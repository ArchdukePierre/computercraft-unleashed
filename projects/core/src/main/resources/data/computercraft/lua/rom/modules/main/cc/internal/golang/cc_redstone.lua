-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/redstone package: redstone signals on the computer's sides.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local L = require "cc.internal.golang.cc_lua"

local M = {}

function M.GetSides() return L.strings(redstone.getSides()) end
function M.GetInput(side) return redstone.getInput(side) end
function M.SetOutput(side, on) redstone.setOutput(side, on) end
function M.GetOutput(side) return redstone.getOutput(side) end
function M.GetAnalogInput(side) return redstone.getAnalogInput(side) end
function M.SetAnalogOutput(side, n) redstone.setAnalogOutput(side, n) end
function M.GetAnalogOutput(side) return redstone.getAnalogOutput(side) end
function M.GetBundledInput(side) return redstone.getBundledInput(side) end
function M.GetBundledOutput(side) return redstone.getBundledOutput(side) end
function M.SetBundledOutput(side, colors) redstone.setBundledOutput(side, colors) end
function M.TestBundledInput(side, color) return redstone.testBundledInput(side, color) end

return M
