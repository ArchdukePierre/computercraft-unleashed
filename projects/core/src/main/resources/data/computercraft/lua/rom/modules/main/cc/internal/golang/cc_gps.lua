-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/gps package: finding where the computer is.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local M = {}

function M.Locate(timeout)
    local x, y, z = gps.locate(timeout > 0 and timeout or nil)
    if x == nil then return 0, 0, 0, false end
    return x, y, z, true
end

return M
