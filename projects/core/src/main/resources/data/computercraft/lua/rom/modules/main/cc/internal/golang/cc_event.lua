-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/event package: the computer's events.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local L = require "cc.internal.golang.cc_lua"

local M = {}

function M.pull(filter, raw)
    local f = filter ~= "" and filter or nil
    local ev = table.pack((raw and os.pullEventRaw or os.pullEvent)(f))
    local params = {}
    for i = 2, ev.n do params[i - 1] = L.toGo(ev[i]) end
    local n = ev.n > 0 and ev.n - 1 or 0
    return ev[1] or "", { params, 1, n, n }
end

function M.Queue(name, list)
    local a, n = L.args(list)
    os.queueEvent(name, table.unpack(a, 1, n))
end

function M.StartTimer(seconds) return os.startTimer(seconds) end
function M.CancelTimer(id) os.cancelTimer(id) end

return M
