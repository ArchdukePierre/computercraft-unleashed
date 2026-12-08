-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's base64 module (base 64, base 32 and base 16).

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local builtin = py.builtin
    local None = py.None
    local type, getmetatable = type, getmetatable
    local sbyte, schar, ssub, sfind = string.byte, string.char, string.sub, string.find
    local floor = math.floor
    local tconcat = table.concat

    local B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    local function bytes_arg(x, fname)
        if getmetatable(x) == py.bytes then return x.s end
        if getmetatable(x) == py.bytearray then return py.bytes_value and py.bytes_value(x) or x.s end
        if type(x) == "string" and fname == "decode" then
            for i = 1, #x do
                if sbyte(x, i) > 127 then throw(Exc.ValueError, "string argument should contain only ASCII characters") end
            end
            return x
        end
        throw(Exc.TypeError, "a bytes-like object is required, not '%s'", py.type_name(x))
    end

    local function encode(s, alphabet)
        local out = {}
        for i = 1, #s, 3 do
            local a, b, c = sbyte(s, i, i + 2)
            local n = a * 65536 + (b or 0) * 256 + (c or 0)
            local c1, c2, c3, c4 = floor(n / 262144) % 64, floor(n / 4096) % 64, floor(n / 64) % 64, n % 64
            out[#out + 1] = ssub(alphabet, c1 + 1, c1 + 1) .. ssub(alphabet, c2 + 1, c2 + 1)
                .. (b and ssub(alphabet, c3 + 1, c3 + 1) or "=") .. (c and ssub(alphabet, c4 + 1, c4 + 1) or "=")
        end
        return tconcat(out)
    end

    local function decode(s, alphabet, validate)
        local map = {}
        for i = 1, 64 do map[sbyte(alphabet, i)] = i - 1 end
        local vals = {}
        local pad = 0
        for i = 1, #s do
            local c = sbyte(s, i)
            if c == 61 then
                pad = pad + 1
            elseif map[c] then
                if pad > 0 then
                    if validate then throw(Exc.ValueError, "Non-base64 digit found") end
                    break
                end
                vals[#vals + 1] = map[c]
            elseif validate then
                throw(py.Exc.ValueError, "Non-base64 digit found")
            end
        end
        if #vals % 4 == 1 then
            local e = py.new_exc(py.binascii_error or Exc.ValueError, "Invalid base64-encoded string: number of data characters (%d) cannot be 1 more than a multiple of 4", #vals)
            error(e, 0)
        end
        if #vals % 4 ~= 0 and pad == 0 then
            local e = py.new_exc(py.binascii_error or Exc.ValueError, "Incorrect padding")
            error(e, 0)
        end
        local out = {}
        for i = 1, #vals, 4 do
            local a, b, c, d = vals[i], vals[i + 1] or 0, vals[i + 2], vals[i + 3]
            local n = a * 262144 + b * 4096 + (c or 0) * 64 + (d or 0)
            out[#out + 1] = schar(floor(n / 65536) % 256)
            if c then out[#out + 1] = schar(floor(n / 256) % 256) end
            if d then out[#out + 1] = schar(n % 256) end
        end
        return tconcat(out)
    end

    local URL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    py.import_module("binascii")
    local M = {}
    M.b64encode = builtin("b64encode", function(s, altchars)
        local alphabet = B64
        if altchars ~= nil and altchars ~= None then
            local alt = bytes_arg(altchars, "encode")
            alphabet = ssub(B64, 1, 62) .. ssub(alt, 1, 2)
        end
        return py.bytes_of(encode(bytes_arg(s, "encode"), alphabet))
    end, { args = { "s", "altchars" }, ndefaults = 1 })
    M.b64decode = builtin("b64decode", function(s, altchars, validate)
        local alphabet = B64
        if altchars ~= nil and altchars ~= None then
            local alt = bytes_arg(altchars, "decode")
            alphabet = ssub(B64, 1, 62) .. ssub(alt, 1, 2)
        end
        return py.bytes_of(decode(bytes_arg(s, "decode"), alphabet, validate and py.truth(validate)))
    end, { args = { "s", "altchars", "validate" }, ndefaults = 2 })
    M.standard_b64encode = builtin("standard_b64encode", function(s) return py.bytes_of(encode(bytes_arg(s, "encode"), B64)) end)
    M.standard_b64decode = builtin("standard_b64decode", function(s) return py.bytes_of(decode(bytes_arg(s, "decode"), B64)) end)
    M.urlsafe_b64encode = builtin("urlsafe_b64encode", function(s) return py.bytes_of(encode(bytes_arg(s, "encode"), URL)) end)
    M.urlsafe_b64decode = builtin("urlsafe_b64decode", function(s) return py.bytes_of(decode(bytes_arg(s, "decode"), URL)) end)
    M.encodebytes = builtin("encodebytes", function(s)
        local e = encode(bytes_arg(s, "encode"), B64)
        local lines = {}
        for i = 1, #e, 76 do lines[#lines + 1] = ssub(e, i, i + 75) .. "\n" end
        return py.bytes_of(tconcat(lines))
    end)
    M.decodebytes = builtin("decodebytes", function(s) return py.bytes_of(decode(bytes_arg(s, "decode"), B64)) end)

    local HEX = "0123456789ABCDEF"
    M.b16encode = builtin("b16encode", function(s)
        local str = bytes_arg(s, "encode")
        local out = {}
        for i = 1, #str do
            local b = sbyte(str, i)
            out[i] = ssub(HEX, floor(b / 16) + 1, floor(b / 16) + 1) .. ssub(HEX, b % 16 + 1, b % 16 + 1)
        end
        return py.bytes_of(tconcat(out))
    end)
    M.b16decode = builtin("b16decode", function(s, casefold)
        local str = bytes_arg(s, "decode")
        if casefold and py.truth(casefold) then str = str:upper() end
        if #str % 2 == 1 then error(py.new_exc(py.binascii_error or Exc.ValueError, "Odd-length string"), 0) end
        local out = {}
        for i = 1, #str, 2 do
            local pair = ssub(str, i, i + 1)
            if not pair:match("^[0-9A-F][0-9A-F]$") then error(py.new_exc(py.binascii_error or Exc.ValueError, "Non-base16 digit found"), 0) end
            out[#out + 1] = schar(tonumber(pair, 16))
        end
        return py.bytes_of(tconcat(out))
    end, { args = { "s", "casefold" }, ndefaults = 1 })

    local B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    M.b32encode = builtin("b32encode", function(s)
        local str = bytes_arg(s, "encode")
        local out = {}
        for i = 1, #str, 5 do
            local chunk = ssub(str, i, i + 4)
            local n = #chunk
            local bits = 0
            for k = 1, 5 do bits = bits * 256 + (sbyte(chunk, k) or 0) end
            local chars = {}
            for k = 8, 1, -1 do
                local v = bits % 32
                bits = floor(bits / 32)
                chars[k] = ssub(B32, v + 1, v + 1)
            end
            local keep = ({ 2, 4, 5, 7, 8 })[n]
            for k = keep + 1, 8 do chars[k] = "=" end
            out[#out + 1] = tconcat(chars)
        end
        return py.bytes_of(tconcat(out))
    end)
    M.b32decode = builtin("b32decode", function(s, casefold)
        local str = bytes_arg(s, "decode")
        if casefold and py.truth(casefold) then str = str:upper() end
        if #str % 8 ~= 0 then error(py.new_exc(py.binascii_error or Exc.ValueError, "Incorrect padding"), 0) end
        local out = {}
        for i = 1, #str, 8 do
            local chunk = ssub(str, i, i + 7)
            local stripped = chunk:gsub("=+$", "")
            local bits = 0
            for k = 1, 8 do
                local c = ssub(stripped, k, k)
                local v = 0
                if c ~= "" then
                    local idx = sfind(B32, c, 1, true)
                    if not idx then error(py.new_exc(py.binascii_error or Exc.ValueError, "Non-base32 digit found"), 0) end
                    v = idx - 1
                end
                bits = bits * 32 + v
            end
            local bytes = {}
            for k = 5, 1, -1 do
                bytes[k] = schar(bits % 256)
                bits = floor(bits / 256)
            end
            local keep = ({ [2] = 1, [4] = 2, [5] = 3, [7] = 4, [8] = 5 })[#stripped] or 0
            out[#out + 1] = tconcat(bytes, "", 1, keep)
        end
        return py.bytes_of(tconcat(out))
    end, { args = { "s", "casefold", "map01" }, ndefaults = 2 })
    return py.lua_module("base64", M)
end
