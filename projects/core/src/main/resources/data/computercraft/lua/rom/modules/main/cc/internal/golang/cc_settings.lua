-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/settings package: the computer's settings.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local L = require "cc.internal.golang.cc_lua"

local M = {}

local function opt(s) if s == "" then return nil end return s end

function M.Get(name) return L.toGo(settings.get(name)) end
function M.Set(name, value) settings.set(name, L.toLua(value)) end
function M.Unset(name) settings.unset(name) end
function M.Clear() settings.clear() end
function M.GetNames() return L.strings(settings.getNames()) end
function M.Load(path) return settings.load(opt(path)) == true end
function M.Save(path) return settings.save(opt(path)) == true end

return M
