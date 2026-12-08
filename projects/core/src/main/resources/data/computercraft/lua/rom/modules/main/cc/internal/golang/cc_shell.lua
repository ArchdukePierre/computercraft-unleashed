-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/shell package: running other programs.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local M = {}

function M.Run(command, list)
    local arr, off, n = list[1], list[2], list[3]
    return shell.run(command, table.unpack(arr, off, off + n - 1)) == true
end

function M.Dir() return shell.dir() end
function M.SetDir(dir) shell.setDir(dir) end
function M.Resolve(path) return shell.resolve(path) end
function M.ResolveProgram(name) return shell.resolveProgram(name) or "" end
function M.Path() return shell.path() end

return M
