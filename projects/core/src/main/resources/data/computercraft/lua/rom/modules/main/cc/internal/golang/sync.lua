-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's sync package: locks and wait groups on the goroutine scheduler.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local M = {}

M.Mutex_Lock = R.lock
M.Mutex_Unlock = R.unlock
M.Mutex_TryLock = R.trylock
M.RWMutex_Lock = R.wlock
M.RWMutex_Unlock = R.wunlock
M.RWMutex_RLock = R.rlock
M.RWMutex_RUnlock = R.runlock
M.RWMutex_TryLock = R.trywlock
M.RWMutex_TryRLock = R.tryrlock
M.condWait = R.condwait
M.Cond_Signal = R.condsignal
M.Cond_Broadcast = R.condbroadcast

function M.WaitGroup_Add(wg, delta)
    if type(delta) == "table" then delta = R.tofloat(delta) end
    R.wgadd(wg, delta)
end

M.WaitGroup_Wait = R.wgwait

return M
