-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's errors package: the parts that need to look at types.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local typeof, unbox = R.typeof, R.unbox

local M = {}

function M.comparable(v)
    local d = typeof(v)
    return d ~= nil and d.cmp == true
end

function M.equal(a, b) return R.ieq(a, b) end

local function isAggregate(d) return d.k == "struct" or d.k == "array" end

function M.checkAsTarget(target)
    local d = typeof(target)
    if d == nil or d.k ~= "ptr" or unbox(target) == nil then R.panic("errors: target must be a non-nil pointer") end
    local e = d.e
    if e.k ~= "iface" and not R.implements(e, R.T.error) then
        R.panic("errors: *target must be interface or implement error")
    end
end

function M.assignTo(err, target)
    local d = typeof(target)
    local e = d.e
    local ed = typeof(err)
    local ptr = unbox(target)
    if e.k == "iface" then
        if not R.implements(ed, e) then return false end
        ptr[1] = err
        return true
    end
    if ed ~= e then return false end
    local v = unbox(err)
    if isAggregate(e) then
        e.cpin(ptr, v)
    else
        ptr[1] = v
    end
    return true
end

return M
