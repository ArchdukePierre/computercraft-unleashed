-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/peripheral package: attached peripherals.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local L = require "cc.internal.golang.cc_lua"

local M = {}

function M.GetNames() return L.strings(peripheral.getNames()) end
function M.IsPresent(name) return peripheral.isPresent(name) == true end
function M.GetType(name) return peripheral.getType(name) or "" end
function M.HasType(name, kind) return peripheral.hasType(name, kind) == true end
function M.GetMethods(name) return L.strings(peripheral.getMethods(name)) end

return M
