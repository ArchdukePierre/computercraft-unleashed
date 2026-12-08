-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/lua package: calling any Lua function, and turning values into Lua and back.

Go values become Lua values: strings, numbers and booleans as they are, slices and arrays as lists, maps and structs as
tables, *lua.Object as the value it holds. Lua values come back as nil, bool, int (whole numbers), float64, string,
[]any (lists), map[string]any (tables with string keys), map[any]any (other tables) and *lua.Object (functions and
tables with functions, such as peripherals and windows).

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local type, pairs, next, getmetatable, tostring = type, pairs, next, getmetatable, tostring
local floor = math.floor
local unpack, pack = table.unpack, table.pack

local T = R.T
local typeof, unbox = R.typeof, R.unbox

local M = {}

local anyany = { k = "map", n = "map[interface {}]interface {}", size = 8, cmp = false, key = T.iface, e = T.iface,
    kk = "iface", z = R.NILM, }
T.anyanymap = anyany

local objectDesc

function M.registerObjectType(sample)
    objectDesc = typeof(sample)
    return true
end

local function object(raw)
    if not objectDesc then R.panic("cc/lua: objects are not set up") end
    return { d = objectDesc, v = { R.opaque(raw) } }
end
M.object = object

local toGo

toGo = function(v, depth)
    depth = depth or 0
    local t = type(v)
    if t == "nil" or t == "boolean" or t == "string" then return v end
    if t == "number" then
        if v == floor(v) and v > -9007199254740992 and v < 9007199254740992 then return v end
        return { d = T.float64, v = v }
    end
    if t ~= "table" or depth > 64 or getmetatable(v) ~= nil then return object(v) end
    local count, strings = 0, true
    for k, val in pairs(v) do
        if type(val) == "function" then return object(v) end
        if type(k) ~= "string" then strings = false end
        count = count + 1
    end
    local n = #v
    if count == n then
        local arr = {}
        for i = 1, n do arr[i] = toGo(v[i], depth + 1) end
        return { d = T.anyslice, v = { arr, 1, n, n } }
    end
    local m = R.makem()
    if strings then
        for k, val in pairs(v) do R.mset(m, k, R.tonilv(toGo(val, depth + 1))) end
        return { d = T.anymap, v = m }
    end
    for k, val in pairs(v) do
        local gk = toGo(k, depth + 1)
        R.msetk(m, R.ikey(gk), gk, R.tonilv(toGo(val, depth + 1)))
    end
    return { d = anyany, v = m }
end
M.toGo = function(v) return toGo(v, 0) end

local toLua

local function intKind(k)
    return k == "int" or k == "int8" or k == "int16" or k == "int32" or k == "int64" or k == "uint" or k == "uint8"
        or k == "uint16" or k == "uint32" or k == "uint64" or k == "uintptr"
end

local function typed(v, d, depth)
    if depth > 64 then return nil end
    local k = d.k
    if k == "iface" then return toLua(v, depth) end
    if k == "string" or k == "bool" or k == "func" then return v end
    if k == "float64" or k == "float32" then return v end
    if intKind(k) then
        if type(v) == "table" then return R.tofloat(v) end
        return v
    end
    if k == "complex128" or k == "complex64" then return { v[1], v[2] } end
    if k == "slice" then
        local arr, off, n = v[1], v[2], v[3]
        local out = {}
        for i = 1, n do out[i] = typed(arr[off + i - 1], d.e, depth + 1) end
        return out
    end
    if k == "array" then
        local out = {}
        for i = 1, d.len do out[i] = typed(v[i], d.e, depth + 1) end
        return out
    end
    if k == "map" then
        local out, originals = {}, v[3]
        for ck, val in next, v[1] do
            local key = originals and originals[ck]
            if key == nil then key = ck end
            local lk = typed(key, d.key, depth + 1)
            if lk ~= nil then out[lk] = typed(R.unnil(val), d.e, depth + 1) end
        end
        return out
    end
    if k == "struct" then
        local out = {}
        for i, f in ipairs(d.f) do
            if f.x then out[f.n] = typed(v[i], f.t, depth + 1) end
        end
        return out
    end
    if k == "ptr" then
        if v == nil then return nil end
        if d == objectDesc then return unbox(v[1]) end
        local e = d.e
        if e.k == "struct" or e.k == "array" then return typed(v, e, depth + 1) end
        return typed(v[1], e, depth + 1)
    end
    if k == "unsafeptr" then return v end
    return nil
end

toLua = function(x, depth)
    if x == nil then return nil end
    local t = type(x)
    if t ~= "table" then return x end
    local d = x.d
    if d == R.TINT then return R.tofloat(x.v) end
    if d == T.opaque then return x.v end
    return typed(x.v, d, depth or 0)
end
M.toLua = function(x) return toLua(x, 0) end
M.typed = function(v, d) return typed(v, d, 0) end

local function args(list)
    local arr, off, n = list[1], list[2], list[3]
    local out = {}
    for i = 1, n do out[i] = toLua(arr[off + i - 1], 0) end
    return out, n
end
M.args = args

local function results(r)
    local out = {}
    for i = 1, r.n do out[i] = toGo(r[i], 0) end
    return { out, 1, r.n, r.n }
end
M.results = results

local function lookup(name)
    local v = _ENV
    for part in name:gmatch("[^%.]+") do
        if type(v) ~= "table" then return nil end
        v = v[part]
    end
    return v
end

function M.call(name, list)
    local fn = lookup(name)
    if fn == nil then R.panic("lua: " .. name .. " is not defined") end
    local a, n = args(list)
    return results(pack(fn(unpack(a, 1, n))))
end

function M.global(name)
    return toGo(lookup(name), 0)
end

local function raw(o)
    if o == nil then R.panic("lua: method call on a nil *lua.Object") end
    return unbox(o[1])
end

function M.objCall(o, method, self, list)
    local r = raw(o)
    local fn = r
    if method ~= "" then
        if type(r) ~= "table" then R.panic("lua: " .. type(r) .. " has no method " .. method) end
        fn = r[method]
        if fn == nil then R.panic("lua: no method " .. method) end
    end
    local a, n = args(list)
    if self then return results(pack(fn(r, unpack(a, 1, n)))) end
    return results(pack(fn(unpack(a, 1, n))))
end

function M.objGet(o, key) return toGo(raw(o)[toLua(key, 0)], 0) end
function M.objSet(o, key, value) raw(o)[toLua(key, 0)] = toLua(value, 0) end

function M.objLen(o)
    local r = raw(o)
    if type(r) == "table" or type(r) == "string" then return #r end
    return 0
end

function M.objKeys(o)
    local r = raw(o)
    local keys = {}
    if type(r) == "table" then
        for k in pairs(r) do keys[#keys + 1] = k end
    end
    table.sort(keys, function(a, b)
        local ta, tb = type(a), type(b)
        if ta ~= tb then return ta < tb end
        if ta == "number" or ta == "string" then return a < b end
        return tostring(a) < tostring(b)
    end)
    local out = {}
    for i = 1, #keys do out[i] = toGo(keys[i], 0) end
    return { out, 1, #out, #out }
end

function M.objString(o) return tostring(raw(o)) end
function M.objType(o) return type(raw(o)) end

function M.strings(t)
    if type(t) ~= "table" then return R.NILS end
    local out = {}
    for i = 1, #t do out[i] = tostring(t[i]) end
    return { out, 1, #out, #out }
end

return M
