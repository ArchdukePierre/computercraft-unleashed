-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's encoding/json package: turning Go values into JSON and back, driven by the type descriptors.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local F = require "cc.internal.golang.fmt"

local type, tostring, tonumber, ipairs, next, error, pcall = type, tostring, tonumber, ipairs, next, error, pcall
local sbyte, ssub, srep, sfind = string.byte, string.sub, string.rep, string.find
local concat = table.concat
local floor, huge, abs = math.floor, math.huge, math.abs
local decode, encode = R.decode, R.encode
local typeof, unbox = R.typeof, R.unbox
local T = R.T

local M = {}

local function tagValue(tag, key)
    if not tag then return nil end
    local i = 1
    while i <= #tag do
        while ssub(tag, i, i) == " " do i = i + 1 end
        local name = tag:match("^([^:\"%s]+):\"", i)
        if not name then return nil end
        i = i + #name + 2
        local val = {}
        while i <= #tag and ssub(tag, i, i) ~= "\"" do
            local c = ssub(tag, i, i)
            if c == "\\" then
                i = i + 1
                c = ssub(tag, i, i)
            end
            val[#val + 1] = c
            i = i + 1
        end
        i = i + 1
        if name == key then return concat(val) end
    end
    return nil
end

local fieldCache = setmetatable({}, { __mode = "k" })

local function fields(d)
    local cached = fieldCache[d]
    if cached then return cached end
    local out, seen = {}, {}
    local function walk(desc, path, depth)
        if depth > 10 then return end
        for i, f in ipairs(desc.f) do
            local tag = tagValue(f.tag, "json")
            if tag ~= "-" then
                local name, opts = tag, ""
                if tag then
                    local comma = sfind(tag, ",", 1, true)
                    if comma then
                        name, opts = ssub(tag, 1, comma - 1), ssub(tag, comma)
                    end
                end
                local p = {}
                for k = 1, #path do p[k] = path[k] end
                p[#p + 1] = i
                local ft = f.t
                local embeddedStruct = f.em and (ft.k == "struct" or (ft.k == "ptr" and ft.e.k == "struct"))
                if embeddedStruct and (name == nil or name == "") then
                    walk(ft.k == "ptr" and ft.e or ft, p, depth + 1)
                elseif f.x or (f.em and name and name ~= "") then
                    if name == nil or name == "" then name = f.n end
                    if not seen[name] then
                        seen[name] = true
                        out[#out + 1] = {
                            name = name, path = p, desc = ft, goName = f.n,
                            omitempty = sfind(opts, ",omitempty", 1, true) ~= nil,
                            quoted = sfind(opts, ",string", 1, true) ~= nil,
                        }
                    end
                end
            end
        end
    end
    walk(d, {}, 0)
    fieldCache[d] = out
    return out
end

local Fail = {}

local function fail(code, msg) error({ json = Fail, code = code, msg = msg }, 0) end

local hex = "0123456789abcdef"

local function quote(s, html)
    local out = { '"' }
    local i, n = 1, #s
    local start = 1
    while i <= n do
        local c = sbyte(s, i)
        if c < 0x80 then
            local esc
            if c == 34 then esc = '\\"'
            elseif c == 92 then esc = "\\\\"
            elseif c == 10 then esc = "\\n"
            elseif c == 13 then esc = "\\r"
            elseif c == 9 then esc = "\\t"
            elseif c == 8 then esc = "\\b"
            elseif c == 12 then esc = "\\f"
            elseif c < 32 or (html and (c == 60 or c == 62 or c == 38)) then
                esc = "\\u00" .. ssub(hex, floor(c / 16) + 1, floor(c / 16) + 1) .. ssub(hex, c % 16 + 1, c % 16 + 1)
            end
            if esc then
                out[#out + 1] = ssub(s, start, i - 1)
                out[#out + 1] = esc
                start = i + 1
            end
            i = i + 1
        else
            local r, size = decode(s, i)
            if r == 0xFFFD and size == 1 then
                out[#out + 1] = ssub(s, start, i - 1)
                out[#out + 1] = "\\ufffd"
                start = i + 1
            elseif r == 0x2028 or r == 0x2029 then
                out[#out + 1] = ssub(s, start, i - 1)
                out[#out + 1] = r == 0x2028 and "\\u2028" or "\\u2029"
                start = i + size
            end
            i = i + size
        end
    end
    out[#out + 1] = ssub(s, start)
    out[#out + 1] = '"'
    return concat(out)
end

local b64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

local function base64(bytes)
    local arr, off, n = bytes[1], bytes[2], bytes[3]
    local out = {}
    for i = 0, n - 1, 3 do
        local a, b, c = arr[off + i], arr[off + i + 1], arr[off + i + 2]
        local rem = n - i
        b = rem > 1 and b or 0
        c = rem > 2 and c or 0
        local v = a * 65536 + b * 256 + c
        local c1, c2, c3, c4 = floor(v / 262144) % 64, floor(v / 4096) % 64, floor(v / 64) % 64, v % 64
        out[#out + 1] = ssub(b64, c1 + 1, c1 + 1) .. ssub(b64, c2 + 1, c2 + 1)
            .. (rem > 1 and ssub(b64, c3 + 1, c3 + 1) or "=") .. (rem > 2 and ssub(b64, c4 + 1, c4 + 1) or "=")
    end
    return concat(out)
end

local function unbase64(s)
    local map = {}
    for i = 1, 64 do map[sbyte(b64, i)] = i - 1 end
    s = s:gsub("[\r\n]", "")
    if #s % 4 ~= 0 then return nil end
    local out = {}
    for i = 1, #s, 4 do
        local q = { sbyte(s, i, i + 3) }
        local v, pad = 0, 0
        for k = 1, 4 do
            local x = map[q[k]]
            if q[k] == 61 then
                pad = pad + 1
                x = 0
            elseif x == nil then
                return nil
            end
            v = v * 64 + x
        end
        out[#out + 1] = floor(v / 65536) % 256
        if pad < 2 then out[#out + 1] = floor(v / 256) % 256 end
        if pad < 1 then out[#out + 1] = v % 256 end
    end
    return { out, 1, #out, #out }
end

local function floatText(f, bits)
    if f ~= f or f == huge or f == -huge then
        fail(2, F.formatFloat(f, "g", -1, bits))
    end
    local a = abs(f)
    local fmtc = "f"
    if a ~= 0 and (a < 1e-6 or a >= 1e21) then fmtc = "e" end
    local s = F.formatFloat(f, fmtc, -1, bits)
    if fmtc == "e" then s = s:gsub("e%-0(%d)$", "e-%1") end
    return s
end

local intKinds = { int = true, int8 = true, int16 = true, int32 = true, int64 = true, uint = true, uint8 = true,
    uint16 = true, uint32 = true, uint64 = true, uintptr = true, }

local function isEmpty(v, d)
    local k = d.k
    if k == "bool" then return v == false end
    if intKinds[k] then return v == 0 end
    if k == "float64" or k == "float32" then return v == 0 end
    if k == "string" then return v == "" end
    if k == "slice" then return v[3] == 0 end
    if k == "map" then return v[2] == 0 end
    if k == "array" then return d.len == 0 end
    if k == "ptr" or k == "iface" or k == "func" or k == "chan" then return v == nil end
    return false
end

local encodeValue

local work = 0
local function step()
    work = work + 1
    if work >= 1024 then
        work = 0
        R.tick()
    end
end

local function newline(st, depth)
    if st.indent == nil then return "" end
    return "\n" .. st.prefix .. srep(st.indent, depth)
end

local function callMarshaler(v, d)
    local m = d.m
    if not m then return nil end
    if m.MarshalJSON then
        local b, err = m.MarshalJSON(v)
        if err ~= nil then
            fail(3, "json: error calling MarshalJSON for type " .. d.n .. ": " .. tostring(F.Sprint({ { err }, 1, 1, 1 })))
        end
        return R.bytesstr(b), "raw"
    end
    if m.MarshalText then
        local b, err = m.MarshalText(v)
        if err ~= nil then
            fail(3, "json: error calling MarshalText for type " .. d.n .. ": " .. tostring(F.Sprint({ { err }, 1, 1, 1 })))
        end
        return R.bytesstr(b), "text"
    end
    return nil
end

local function compactRaw(raw)
    local ok, node = pcall(M.parse, raw)
    if not ok then fail(3, "json: error calling MarshalJSON: invalid JSON") end
    return node
end

local encodeNode

encodeValue = function(v, d, st, depth)
    step()
    if depth > 1000 then fail(2, "encountered a cycle") end
    local k = d.k
    if k == "iface" then
        if v == nil then return "null" end
        return encodeValue(unbox(v), typeof(v), st, depth)
    end
    local special, how = callMarshaler(v, d)
    if special then
        if how == "raw" then return encodeNode(compactRaw(special), st, depth) end
        return quote(special, st.html)
    end
    if k == "ptr" then
        if v == nil then return "null" end
        local e = d.e
        local pv = (e.k == "struct" or e.k == "array") and v or v[1]
        local special2, how2 = callMarshaler(pv, e)
        if special2 then
            if how2 == "raw" then return encodeNode(compactRaw(special2), st, depth) end
            return quote(special2, st.html)
        end
        return encodeValue(pv, e, st, depth + 1)
    end
    if k == "bool" then return v and "true" or "false" end
    if intKinds[k] then return R.itoa(v, k:sub(1, 1) == "u") end
    if k == "float64" then return floatText(v, 64) end
    if k == "float32" then return floatText(v, 32) end
    if k == "string" then return quote(v, st.html) end
    if k == "slice" then
        if v == R.NILS then return "null" end
        if d.e.k == "uint8" and not d.e.named then return '"' .. base64(v) .. '"' end
        local arr, off, n = v[1], v[2], v[3]
        if n == 0 then return "[]" end
        local parts = {}
        for i = 0, n - 1 do parts[#parts + 1] = newline(st, depth + 1) .. encodeValue(arr[off + i], d.e, st, depth + 1) end
        return "[" .. concat(parts, ",") .. newline(st, depth) .. "]"
    end
    if k == "array" then
        if d.len == 0 then return "[]" end
        local parts = {}
        for i = 1, d.len do parts[#parts + 1] = newline(st, depth + 1) .. encodeValue(v[i], d.e, st, depth + 1) end
        return "[" .. concat(parts, ",") .. newline(st, depth) .. "]"
    end
    if k == "map" then
        if v == R.NILM then return "null" end
        local kd = d.key
        local items = {}
        local originals = v[3]
        for ck, val in next, v[1] do
            local key = originals and originals[ck]
            if key == nil then key = ck end
            local ks
            if kd.k == "string" then
                ks = key
            elseif intKinds[kd.k] then
                ks = R.itoa(key, kd.k:sub(1, 1) == "u")
            else
                local text = callMarshaler(key, kd)
                if not text then fail(1, "json: unsupported type: " .. d.n) end
                ks = text
            end
            items[#items + 1] = { ks, R.unnil(val) }
        end
        if #items == 0 then return "{}" end
        table.sort(items, function(a, b) return a[1] < b[1] end)
        local parts = {}
        local sep = st.indent and ": " or ":"
        for _, it in ipairs(items) do
            parts[#parts + 1] = newline(st, depth + 1) .. quote(it[1], st.html) .. sep .. encodeValue(it[2], d.e, st, depth + 1)
        end
        return "{" .. concat(parts, ",") .. newline(st, depth) .. "}"
    end
    if k == "struct" then
        local parts = {}
        local sep = st.indent and ": " or ":"
        for _, f in ipairs(fields(d)) do
            local fv, ok = v, true
            for idx, p in ipairs(f.path) do
                fv = fv[p]
                if idx < #f.path and fv == nil then
                    ok = false
                    break
                end
            end
            if ok and not (f.omitempty and isEmpty(fv, f.desc)) then
                local text = encodeValue(fv, f.desc, st, depth + 1)
                if f.quoted and (intKinds[f.desc.k] or f.desc.k == "float64" or f.desc.k == "bool" or f.desc.k == "string") then
                    text = f.desc.k == "string" and quote(text, st.html) or ('"' .. text .. '"')
                end
                parts[#parts + 1] = newline(st, depth + 1) .. quote(f.name, st.html) .. sep .. text
            end
        end
        if #parts == 0 then return "{}" end
        return "{" .. concat(parts, ",") .. newline(st, depth) .. "}"
    end
    if k == "complex128" or k == "complex64" or k == "chan" or k == "func" or k == "unsafeptr" then
        fail(1, "json: unsupported type: " .. d.n)
    end
    return "null"
end

encodeNode = function(node, st, depth)
    local k = node.k
    if k == "null" then return "null" end
    if k == "bool" then return node.v and "true" or "false" end
    if k == "num" then return node.v end
    if k == "str" then return quote(node.v, st.html) end
    if k == "arr" then
        if #node.items == 0 then return "[]" end
        local parts = {}
        for _, it in ipairs(node.items) do parts[#parts + 1] = newline(st, depth + 1) .. encodeNode(it, st, depth + 1) end
        return "[" .. concat(parts, ",") .. newline(st, depth) .. "]"
    end
    if #node.keys == 0 then return "{}" end
    local parts = {}
    local sep = st.indent and ": " or ":"
    for i, key in ipairs(node.keys) do
        parts[#parts + 1] = newline(st, depth + 1) .. quote(key, st.html) .. sep .. encodeNode(node.vals[i], st, depth + 1)
    end
    return "{" .. concat(parts, ",") .. newline(st, depth) .. "}"
end

function M.marshal(v, prefix, indent, html)
    local st = { html = html, prefix = prefix, indent = (prefix ~= "" or indent ~= "") and indent or nil }
    local ok, res = pcall(encodeValue, v, T.iface, st, 0)
    if ok then return res, 0, "" end
    if type(res) == "table" and res.json == Fail then return "", res.code, res.msg end
    error(res, 0)
end

local function quoteChar(c)
    if c == "'" then return "'\\''" end
    if c == '"' then return "'\"'" end
    local q = F.quote(c, false)
    return "'" .. ssub(q, 2, -2) .. "'"
end

local function syntax(msg, off) error({ json = Fail, syntax = true, msg = msg, off = off }, 0) end

local Parser = {}
Parser.__index = Parser

function Parser:ws()
    local _, e = sfind(self.s, "^[ \t\r\n]*", self.i)
    self.i = e + 1
end

function Parser:charAt()
    return ssub(self.s, self.i, self.i)
end

function Parser:eof(context)
    syntax("unexpected end of JSON input", self.n)
end

function Parser:bad(context)
    local r, size = decode(self.s, self.i)
    local c = ssub(self.s, self.i, self.i + size - 1)
    if r == 0xFFFD and size == 1 then c = ssub(self.s, self.i, self.i) end
    syntax("invalid character " .. quoteChar(c) .. " " .. context, self.i - 1)
end

function Parser:value(depth)
    step()
    if depth > 10000 then syntax("exceeded max depth", self.i - 1) end
    self:ws()
    if self.i > self.n then self:eof() end
    local c = sbyte(self.s, self.i)
    local start = self.i - 1
    if c == 123 then
        self.i = self.i + 1
        local node = { k = "obj", keys = {}, vals = {}, off = start }
        self:ws()
        if self.i > self.n then self:eof() end
        if sbyte(self.s, self.i) == 125 then
            self.i = self.i + 1
            return node
        end
        while true do
            self:ws()
            if self.i > self.n then self:eof() end
            if sbyte(self.s, self.i) ~= 34 then self:bad("looking for beginning of object key string") end
            local key = self:string()
            self:ws()
            if self.i > self.n then self:eof() end
            if sbyte(self.s, self.i) ~= 58 then self:bad("after object key") end
            self.i = self.i + 1
            local val = self:value(depth + 1)
            node.keys[#node.keys + 1] = key
            node.vals[#node.vals + 1] = val
            self:ws()
            if self.i > self.n then self:eof() end
            local d = sbyte(self.s, self.i)
            if d == 44 then
                self.i = self.i + 1
            elseif d == 125 then
                self.i = self.i + 1
                return node
            else
                self:bad("after object key:value pair")
            end
        end
    elseif c == 91 then
        self.i = self.i + 1
        local node = { k = "arr", items = {}, off = start }
        self:ws()
        if self.i > self.n then self:eof() end
        if sbyte(self.s, self.i) == 93 then
            self.i = self.i + 1
            return node
        end
        while true do
            node.items[#node.items + 1] = self:value(depth + 1)
            self:ws()
            if self.i > self.n then self:eof() end
            local d = sbyte(self.s, self.i)
            if d == 44 then
                self.i = self.i + 1
            elseif d == 93 then
                self.i = self.i + 1
                return node
            else
                self:bad("after array element")
            end
        end
    elseif c == 34 then
        return { k = "str", v = self:string(), off = start }
    elseif c == 116 or c == 102 or c == 110 then
        local word = c == 116 and "true" or c == 102 and "false" or "null"
        for k = 1, #word do
            local ch = sbyte(self.s, self.i + k - 1)
            if ch == nil then self.i = self.i + k - 1 self:eof() end
            if ch ~= sbyte(word, k) then
                self.i = self.i + k - 1
                self:bad("in literal " .. word .. " (expecting " .. quoteChar(ssub(word, k, k)) .. ")")
            end
        end
        self.i = self.i + #word
        if word == "null" then return { k = "null", off = start } end
        return { k = "bool", v = word == "true", off = start }
    elseif c == 45 or (c >= 48 and c <= 57) then
        return self:number()
    end
    self:bad("looking for beginning of value")
end

function Parser:number()
    local s, i = self.s, self.i
    local start = i
    if sbyte(s, i) == 45 then
        i = i + 1
        if i > self.n then self.i = i self:eof() end
    end
    local c = sbyte(s, i)
    if c == 48 then
        i = i + 1
    elseif c and c >= 49 and c <= 57 then
        while true do
            c = sbyte(s, i)
            if not (c and c >= 48 and c <= 57) then break end
            i = i + 1
        end
    else
        self.i = i
        self:bad("in numeric literal")
    end
    c = sbyte(s, i)
    if c == 46 then
        i = i + 1
        c = sbyte(s, i)
        if not c then self.i = i self:eof() end
        if not (c >= 48 and c <= 57) then self.i = i self:bad("after decimal point in numeric literal") end
        while true do
            c = sbyte(s, i)
            if not (c and c >= 48 and c <= 57) then break end
            i = i + 1
        end
    end
    c = sbyte(s, i)
    if c == 101 or c == 69 then
        i = i + 1
        c = sbyte(s, i)
        if c == 43 or c == 45 then
            i = i + 1
            c = sbyte(s, i)
        end
        if not c then self.i = i self:eof() end
        if not (c >= 48 and c <= 57) then self.i = i self:bad("in exponent of numeric literal") end
        while true do
            c = sbyte(s, i)
            if not (c and c >= 48 and c <= 57) then break end
            i = i + 1
        end
    end
    self.i = i
    return { k = "num", v = ssub(s, start, i - 1), off = start - 1 }
end

function Parser:string()
    local s = self.s
    local i = self.i + 1
    local out = {}
    local start = i
    while true do
        local c = sbyte(s, i)
        if c == nil then self.i = i self:eof() end
        if c == 34 then
            out[#out + 1] = ssub(s, start, i - 1)
            self.i = i + 1
            return concat(out)
        elseif c == 92 then
            out[#out + 1] = ssub(s, start, i - 1)
            local e = sbyte(s, i + 1)
            if e == nil then self.i = i + 1 self:eof() end
            local simple = { [34] = '"', [92] = "\\", [47] = "/", [98] = "\b", [102] = "\f", [110] = "\n", [114] = "\r", [116] = "\t" }
            if simple[e] then
                out[#out + 1] = simple[e]
                i = i + 2
            elseif e == 117 then
                local h = ssub(s, i + 2, i + 5)
                for k = 1, 4 do
                    local ch = ssub(h, k, k)
                    if ch == "" then self.i = i + 1 + k self:eof() end
                    if not ch:match("%x") then
                        self.i = i + 1 + k
                        self:bad("in \\u hexadecimal character escape")
                    end
                end
                local r = tonumber(h, 16)
                i = i + 6
                if r >= 0xD800 and r < 0xDC00 then
                    local h2 = ssub(s, i, i + 5)
                    local r2 = h2:match("^\\u(%x%x%x%x)$") and tonumber(ssub(h2, 3), 16)
                    if r2 and r2 >= 0xDC00 and r2 < 0xE000 then
                        r = 0x10000 + (r - 0xD800) * 1024 + (r2 - 0xDC00)
                        i = i + 6
                    else
                        r = 0xFFFD
                    end
                elseif r >= 0xDC00 and r < 0xE000 then
                    r = 0xFFFD
                end
                out[#out + 1] = encode(r)
            else
                self.i = i + 1
                self:bad("in string escape code")
            end
            start = i
        elseif c < 32 then
            self.i = i
            self:bad("in string literal")
        else
            if c >= 0x80 then
                local r, size = decode(s, i)
                if r == 0xFFFD and size == 1 then
                    out[#out + 1] = ssub(s, start, i - 1)
                    out[#out + 1] = "\239\191\189"
                    start = i + 1
                end
                i = i + size
            else
                i = i + 1
            end
        end
    end
end

function M.parse(text)
    local p = setmetatable({ s = text, i = 1, n = #text }, Parser)
    local v = p:value(0)
    p:ws()
    if p.i <= p.n then p:bad("after top-level value") end
    return v
end

local function kindName(node)
    local k = node.k
    if k == "num" then return "number" end
    if k == "str" then return "string" end
    if k == "arr" then return "array" end
    if k == "obj" then return "object" end
    if k == "bool" then return "bool" end
    return "null"
end

local function toAny(node)
    local k = node.k
    if k == "null" then return nil end
    if k == "bool" or k == "str" then return node.v end
    if k == "num" then return { d = T.float64, v = tonumber(node.v) } end
    if k == "arr" then
        local arr, n = {}, #node.items
        for i = 1, n do arr[i] = toAny(node.items[i]) end
        return { d = T.anyslice, v = { arr, 1, n, n } }
    end
    local m = R.makem()
    for i, key in ipairs(node.keys) do R.mset(m, key, R.tonilv(toAny(node.vals[i]))) end
    return { d = T.anymap, v = m }
end

local function zero(d)
    if d.zero then return d.zero() end
    return d.z
end

local strconv

local function typeError(st, node, d, extra)
    if not st.err then
        st.err = { value = kindName(node) .. (extra or ""), type = d.n, off = node.off, struct = st.struct or "",
            field = st.field or "", }
    end
end

local decodeInto

decodeInto = function(node, d, cur, st)
    step()
    local k = d.k
    if node.k == "null" then
        if k == "iface" or k == "ptr" or k == "slice" or k == "map" then return zero(d) end
        return cur
    end
    if k == "iface" then
        if d.empty then return toAny(node) end
        typeError(st, node, d)
        return cur
    end
    if k == "ptr" then
        local e = d.e
        local target = cur
        if target == nil then
            if e.k == "struct" or e.k == "array" then target = zero(e) else target = { zero(e) } end
        end
        if e.k == "struct" or e.k == "array" then
            decodeInto(node, e, target, st)
        else
            target[1] = decodeInto(node, e, target[1], st)
        end
        return target
    end
    if k == "bool" then
        if node.k ~= "bool" then typeError(st, node, d) return cur end
        return node.v
    end
    if intKinds[k] then
        if node.k ~= "num" then typeError(st, node, d) return cur end
        strconv = strconv or R.pkg("strconv")
        local bits = ({ int8 = 8, int16 = 16, int32 = 32, uint8 = 8, uint16 = 16, uint32 = 32 })[k] or 64
        local v, code
        if k:sub(1, 1) == "u" then v, code = strconv.parseUint(node.v, 10, bits) else v, code = strconv.parseInt(node.v, 10, bits) end
        if code ~= 0 then
            typeError(st, node, d, " " .. node.v)
            return cur
        end
        return v
    end
    if k == "float64" or k == "float32" then
        if node.k ~= "num" then typeError(st, node, d) return cur end
        local v = tonumber(node.v)
        if k == "float32" then v = R.f32(v) end
        if v == huge or v == -huge then typeError(st, node, d, " " .. node.v) return cur end
        return v
    end
    if k == "string" then
        if node.k ~= "str" then typeError(st, node, d) return cur end
        return node.v
    end
    if k == "slice" then
        if d.e.k == "uint8" and not d.e.named and node.k == "str" then
            local b = unbase64(node.v)
            if not b then
                if not st.err then st.err = { plain = "illegal base64 data at input byte 0" } end
                return cur
            end
            return b
        end
        if node.k ~= "arr" then typeError(st, node, d) return cur end
        local arr, n = {}, #node.items
        for i = 1, n do arr[i] = decodeInto(node.items[i], d.e, zero(d.e), st) end
        return { arr, 1, n, n }
    end
    if k == "array" then
        if node.k ~= "arr" then typeError(st, node, d) return cur end
        for i = 1, d.len do
            local it = node.items[i]
            if it then cur[i] = decodeInto(it, d.e, cur[i], st) else cur[i] = zero(d.e) end
        end
        return cur
    end
    if k == "map" then
        if node.k ~= "obj" then typeError(st, node, d) return cur end
        local m = cur
        if m == nil or m == R.NILM then m = R.makem() end
        local kd = d.key
        for i, key in ipairs(node.keys) do
            local gk = key
            if intKinds[kd.k] then
                strconv = strconv or R.pkg("strconv")
                local v, code = strconv.parseInt(key, 10, 64)
                if code ~= 0 then typeError(st, { k = "str", off = node.off }, kd) gk = nil else gk = v end
            elseif kd.k ~= "string" then
                typeError(st, node, d)
                gk = nil
            end
            if gk ~= nil then
                local h = m[1][gk]
                local old = h ~= nil and R.unnil(h) or zero(d.e)
                local nv = decodeInto(node.vals[i], d.e, old, st)
                if nv == nil then nv = R.NILV end
                if m[1][gk] == nil then m[2] = m[2] + 1 end
                m[1][gk] = nv
            end
        end
        return m
    end
    if k == "struct" then
        if node.k ~= "obj" then typeError(st, node, d) return cur end
        local fs = fields(d)
        for i, key in ipairs(node.keys) do
            local f
            for _, cand in ipairs(fs) do
                if cand.name == key then
                    f = cand
                    break
                end
            end
            if not f then
                local lower = key:lower()
                for _, cand in ipairs(fs) do
                    if cand.name:lower() == lower then
                        f = cand
                        break
                    end
                end
            end
            if f then
                local holder = cur
                for idx = 1, #f.path - 1 do holder = holder[f.path[idx]] end
                local last = f.path[#f.path]
                local savedStruct, savedField = st.struct, st.field
                st.struct = d.n:gsub("^.*%.", "")
                st.field = (savedField and savedField ~= "" and (savedField .. ".") or "") .. f.name
                local val = node.vals[i]
                if f.quoted and val.k == "str" and f.desc.k ~= "string" then
                    local ok, inner = pcall(M.parse, val.v)
                    if ok then val = inner end
                end
                holder[last] = decodeInto(val, f.desc, holder[last], st)
                st.struct, st.field = savedStruct, savedField
            end
        end
        return cur
    end
    typeError(st, node, d)
    return cur
end

function M.unmarshal(text, v)
    local d = typeof(v)
    if d == nil then return 3, "json: Unmarshal(nil)", "", "", "", 0 end
    if d.k ~= "ptr" then return 3, "json: Unmarshal(non-pointer " .. d.n .. ")", "", "", "", 0 end
    local target = unbox(v)
    if target == nil then return 3, "json: Unmarshal(nil " .. d.n .. ")", "", "", "", 0 end
    local ok, node = pcall(M.parse, text)
    if not ok then
        if type(node) == "table" and node.json == Fail then return 1, node.msg, "", "", "", node.off end
        error(node, 0)
    end
    local st = {}
    local e = d.e
    if e.k == "struct" or e.k == "array" then
        decodeInto(node, e, target, st)
    else
        target[1] = decodeInto(node, e, target[1], st)
    end
    if st.err then
        if st.err.plain then return 4, st.err.plain, "", "", "", 0 end
        return 2, st.err.value, st.err.type, st.err.struct, st.err.field, st.err.off or 0
    end
    return 0, "", "", "", "", 0
end

function M.nextValue(s)
    local p = setmetatable({ s = s, i = 1, n = #s }, Parser)
    p:ws()
    if p.i > p.n then return "", "", false end
    local start = p.i
    local ok = pcall(function() p:value(0) end)
    if not ok then return ssub(s, start), "", true end
    return ssub(s, start, p.i - 1), ssub(s, p.i), true
end

return M
