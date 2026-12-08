-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/computer package: the computer itself (the os API).

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local M = {}

function M.ID() return os.getComputerID() end
function M.Label() return os.getComputerLabel() or "" end
function M.SetLabel(label) os.setComputerLabel(label ~= "" and label or nil) end
function M.Clock() return os.clock() end
function M.Time() return os.time() end
function M.Day() return os.day() end
function M.Epoch(kind) return os.epoch(kind ~= "" and kind or nil) end
function M.Version() return os.version() end
function M.Shutdown() os.shutdown() end
function M.Reboot() os.reboot() end

return M
