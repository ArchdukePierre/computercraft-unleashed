-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/textutils package: serialising and printing text.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local L = require "cc.internal.golang.cc_lua"

local M = {}

function M.Serialize(v) return textutils.serialize(L.toLua(v)) end
function M.SerializeCompact(v) return textutils.serialize(L.toLua(v), { compact = true }) end
function M.Unserialize(s) return L.toGo(textutils.unserialize(s)) end
function M.SerializeJSON(v) return textutils.serializeJSON(L.toLua(v)) end

function M.unserializeJSON(s)
    local v, err = textutils.unserializeJSON(s)
    if v == nil and err then return nil, err end
    return L.toGo(v), ""
end

function M.SlowWrite(text, rate) textutils.slowWrite(R.display(text), rate > 0 and rate or nil) end
function M.SlowPrint(text, rate) textutils.slowPrint(R.display(text), rate > 0 and rate or nil) end
function M.FormatTime(t, h24) return textutils.formatTime(t, h24) end
function M.PagedPrint(text) return textutils.pagedPrint(R.display(text)) end
function M.URLEncode(s) return textutils.urlEncode(s) end

function M.Tabulate(rows)
    local arr, off, n = rows[1], rows[2], rows[3]
    local out = {}
    for i = 1, n do out[i] = L.typed(arr[off + i - 1], R.T.strslice) end
    textutils.tabulate(table.unpack(out, 1, n))
end

return M
