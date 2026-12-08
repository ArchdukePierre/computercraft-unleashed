-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's runtime package: the scheduler's controls.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local M = {}

M.Gosched = R.gosched
M.NumGoroutine = R.numgoroutine
M.Goexit = R.goexit

return M
