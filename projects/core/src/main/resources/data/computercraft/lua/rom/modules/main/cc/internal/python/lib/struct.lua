-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's struct module (packing values into bytes), on Lua's string.pack.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local def, builtin = py.def, py.builtin
    local type, getmetatable, setmetatable, select = type, getmetatable, setmetatable, select
    local ssub, srep, spack, sunpack = string.sub, string.rep, string.pack, string.unpack
    local tconcat = table.concat

    local ErrorType = py.create_class(py.type, "error", { Exc.Exception }, py.dict_new())
    ErrorType[py.K.MOD] = "struct"
    local function err(fmt, ...) error(py.new_exc(ErrorType, fmt, ...), 0) end

    local STD = { x = 1, c = 1, b = 1, B = 1, ["?"] = 1, h = 2, H = 2, i = 4, I = 4, l = 4, L = 4, q = 8, Q = 8, e = 2, f = 4, d = 8, s = 1, p = 1 }
    local NATIVE = {
        x = 1, c = 1, b = 1, B = 1, ["?"] = 1, h = 2, H = 2, i = 4, I = 4, l = 4, L = 4, q = 8, Q = 8, n = 8, N = 8,
        e = 2, f = 4, d = 8, s = 1, p = 1, P = 8,
    }
    local SIGNED = { b = true, h = true, i = true, l = true, q = true, n = true }

    local cache = {}
    local function parse(fmt)
        local c = cache[fmt]
        if c then return c end
        local order, native = "<", true
        local i = 1
        local first = ssub(fmt, 1, 1)
        if first == "@" then i = 2
        elseif first == "=" or first == "<" then order, native, i = "<", false, 2
        elseif first == ">" or first == "!" then order, native, i = ">", false, 2 end
        local sizes = native and NATIVE or STD
        local items = {}
        local size = 0
        local nvalues = 0
        while i <= #fmt do
            local ch = ssub(fmt, i, i)
            if ch:match("%s") then
                i = i + 1
            else
                local count = 1
                local digits = fmt:match("^%d+", i)
                if digits then
                    count = tonumber(digits)
                    i = i + #digits
                    ch = ssub(fmt, i, i)
                    if ch == "" then err("repeat count given without format specifier") end
                end
                local s = sizes[ch]
                if not s then err("bad char in struct format") end
                if native and ch ~= "s" and ch ~= "p" and ch ~= "x" and ch ~= "c" and s > 1 then
                    local pad = (-size) % s
                    if pad > 0 then
                        items[#items + 1] = { "x", pad }
                        size = size + pad
                    end
                end
                if ch == "s" or ch == "p" then
                    items[#items + 1] = { ch, count }
                    size = size + count
                    nvalues = nvalues + 1
                elseif ch == "x" then
                    items[#items + 1] = { "x", count }
                    size = size + count
                else
                    for _ = 1, count do items[#items + 1] = { ch, s } end
                    size = size + s * count
                    nvalues = nvalues + count
                end
                i = i + 1
            end
        end
        c = { order = order, items = items, size = size, n = nvalues }
        cache[fmt] = c
        return c
    end

    local function fmt_of(f)
        if getmetatable(f) == py.bytes then return f.s end
        if type(f) ~= "string" then throw(Exc.TypeError, "Struct() argument 1 must be a str or bytes object, not %s", py.type_name(f)) end
        return f
    end

    local function pack(fmt, ...)
        local spec = parse(fmt)
        local nargs = select("#", ...)
        if nargs ~= spec.n then err("pack expected %d items for packing (got %d)", spec.n, nargs) end
        local out = {}
        local vi = 0
        local args = { ... }
        for _, item in ipairs(spec.items) do
            local ch, s = item[1], item[2]
            if ch == "x" then
                out[#out + 1] = srep("\0", s)
            else
                vi = vi + 1
                local v = args[vi]
                if ch == "s" or ch == "p" then
                    if getmetatable(v) ~= py.bytes then err("argument for 's' must be a bytes object") end
                    local b = v.s
                    if ch == "p" then
                        local n = math.min(#b, s - 1, 255)
                        b = string.char(n) .. ssub(b, 1, n)
                    end
                    out[#out + 1] = ssub(b .. srep("\0", s), 1, s)
                elseif ch == "c" then
                    if getmetatable(v) ~= py.bytes or #v.s ~= 1 then err("char format requires a bytes object of length 1") end
                    out[#out + 1] = v.s
                elseif ch == "?" then
                    out[#out + 1] = py.truth(v) and "\1" or "\0"
                elseif ch == "e" or ch == "f" or ch == "d" then
                    local x = py.tonum(v)
                    if x == nil then err("required argument is not a float") end
                    if ch == "e" then err("bad char in struct format") end
                    out[#out + 1] = spack(spec.order .. (ch == "f" and "f" or "d"), x)
                else
                    local n = py.intval(v)
                    if n == nil then err("required argument is not an integer") end
                    if type(n) ~= "number" then err("argument out of range") end
                    local bits = s * 8
                    local label = ({ b = "byte format", B = "ubyte format", h = "short format", H = "ushort format" })[ch]
                        or ("'" .. ch .. "' format")
                    if SIGNED[ch] then
                        if n < -2 ^ (bits - 1) or n >= 2 ^ (bits - 1) then
                            err("%s requires %s <= number <= %s", label, py.int_str(-py.int_pow(2, bits - 1)),
                                py.int_str(py.sub(py.int_pow(2, bits - 1), 1)))
                        end
                        out[#out + 1] = spack(spec.order .. "i" .. s, n)
                    else
                        if n < 0 or n >= 2 ^ bits then
                            if s == 8 then err("argument out of range") end
                            err("%s requires 0 <= number <= %s", label, py.int_str(py.sub(py.int_pow(2, bits), 1)))
                        end
                        out[#out + 1] = spack(spec.order .. "I" .. s, n)
                    end
                end
            end
        end
        return tconcat(out)
    end

    local function unpack(fmt, data, offset)
        local spec = parse(fmt)
        offset = offset or 0
        if #data - offset < spec.size or (offset == 0 and #data ~= spec.size) then
            err("unpack requires a buffer of %d bytes", spec.size)
        end
        local out = {}
        local pos = offset + 1
        for _, item in ipairs(spec.items) do
            local ch, s = item[1], item[2]
            if ch == "x" then
                pos = pos + s
            elseif ch == "s" then
                out[#out + 1] = py.bytes_of(ssub(data, pos, pos + s - 1))
                pos = pos + s
            elseif ch == "p" then
                local n = math.min(data:byte(pos) or 0, s - 1)
                out[#out + 1] = py.bytes_of(ssub(data, pos + 1, pos + n))
                pos = pos + s
            elseif ch == "c" then
                out[#out + 1] = py.bytes_of(ssub(data, pos, pos))
                pos = pos + 1
            elseif ch == "?" then
                out[#out + 1] = data:byte(pos) ~= 0
                pos = pos + 1
            elseif ch == "f" or ch == "d" then
                local v = sunpack(spec.order .. ch, data, pos)
                out[#out + 1] = py.F(v)
                pos = pos + s
            else
                local v = sunpack(spec.order .. (SIGNED[ch] and "i" or "I") .. s, data, pos)
                out[#out + 1] = v
                pos = pos + s
            end
        end
        return py.tuple_of(out)
    end

    local function data_of(b)
        if getmetatable(b) == py.bytes then return b.s end
        if getmetatable(b) == py.bytearray then return py.bytes_value and py.bytes_value(b) or b.s end
        throw(Exc.TypeError, "a bytes-like object is required, not '%s'", py.type_name(b))
    end

    local M = {}
    M.error = ErrorType
    M.pack = builtin("pack", function(fmt, ...) return py.bytes_of(pack(fmt_of(fmt), ...)) end, { args = { "format" }, vararg = "v" })
    M.unpack = builtin("unpack", function(fmt, buffer) return unpack(fmt_of(fmt), data_of(buffer)) end)
    M.unpack_from = builtin("unpack_from", function(fmt, buffer, offset)
        local f = fmt_of(fmt)
        local d = data_of(buffer)
        local o = offset and py.intval(offset) or 0
        local spec = parse(f)
        if #d - o < spec.size then err("unpack_from requires a buffer of at least %d bytes for unpacking %d bytes at offset %d (actual buffer size is %d)", spec.size + o, spec.size, o, #d) end
        return unpack(f, ssub(d, o + 1, o + spec.size), 0)
    end, { args = { "format", "buffer", "offset" }, ndefaults = 1 })
    M.calcsize = builtin("calcsize", function(fmt) return parse(fmt_of(fmt)).size end)
    M.iter_unpack = builtin("iter_unpack", function(fmt, buffer)
        local f = fmt_of(fmt)
        local d = data_of(buffer)
        local size = parse(f).size
        if size == 0 or #d % size ~= 0 then err("iterative unpacking requires a buffer of a multiple of %d bytes", size) end
        local pos = 0
        return py.make_iterator(function()
            if pos >= #d then return nil end
            local v = unpack(f, ssub(d, pos + 1, pos + size), 0)
            pos = pos + size
            return v
        end, "unpack_iterator")
    end)

    local StructType = py.builtin_class("Struct", nil, "object")
    StructType[py.K.MOD] = "struct"
    def(StructType, "__new__", function(cls, fmt)
        local f = fmt_of(fmt)
        parse(f)
        return setmetatable({ format = f }, cls)
    end, { args = { "cls", "format" }, static = true })
    def(StructType, "pack", function(self, ...) return py.bytes_of(pack(self.format, ...)) end, { args = { "self" }, vararg = "v" })
    def(StructType, "unpack", function(self, buffer) return unpack(self.format, data_of(buffer)) end)
    def(StructType, "size", py.getset("size", function(self) return parse(self.format).size end))
    def(StructType, "format", py.getset("format", function(self) return self.format end))
    py.refresh(StructType)
    M.Struct = StructType
    return py.lua_module("struct", M)
end
