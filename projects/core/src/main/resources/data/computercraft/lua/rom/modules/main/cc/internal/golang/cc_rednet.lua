-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/rednet package: messages between computers.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local L = require "cc.internal.golang.cc_lua"

local M = {}

local function opt(s) if s == "" then return nil end return s end

function M.Open(modem) rednet.open(modem) end
function M.Close(modem) rednet.close(opt(modem)) end
function M.IsOpen(modem) return rednet.isOpen(opt(modem)) end
function M.Send(id, message, protocol) return rednet.send(id, L.toLua(message), opt(protocol)) == true end
function M.Broadcast(message, protocol) rednet.broadcast(L.toLua(message), opt(protocol)) end

function M.Receive(protocol, timeout)
    local id, message, proto = rednet.receive(opt(protocol), timeout > 0 and timeout or nil)
    if id == nil then return 0, nil, "", false end
    return id, L.toGo(message), proto or "", true
end

function M.Host(protocol, hostname) rednet.host(protocol, hostname) end
function M.Unhost(protocol) rednet.unhost(protocol) end

function M.Lookup(protocol, hostname)
    local ids = table.pack(rednet.lookup(protocol, opt(hostname)))
    local out = {}
    for i = 1, ids.n do
        if type(ids[i]) == "number" then out[#out + 1] = ids[i] end
    end
    return { out, 1, #out, #out }
end

return M
