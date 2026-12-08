-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's bytearray: bytes which can be changed in place.

A bytearray is a table holding its bytes as a Lua string (`s`), like bytes. It
has every method of bytes; the ones which make new bytes make a bytearray.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local DICT, ORDER = py.K.DICT, py.K.ORDER
    local type, getmetatable, setmetatable, pairs, ipairs = type, getmetatable, setmetatable, pairs, ipairs
    local ssub, sbyte, schar, srep, sfind, sreverse = string.sub, string.byte, string.char, string.rep, string.find, string.reverse
    local tconcat = table.concat
    local Exc, throw = py.Exc, py.throw
    local None = py.None
    local def = py.def
    local BytesType, ListType, TupleType, SliceType = py.bytes, py.list, py.tuple, py.slice
    local index_of, ITER, bval, type_name = py.index_of, py.iterate, py.bval, py.type_name

    local ByteArrayType = py.builtin_class("bytearray", nil, "bytes")

    local function ba_of(s) return setmetatable({ s = s }, ByteArrayType) end

    local function to_ba(x)
        local c = getmetatable(x)
        if c == BytesType then return ba_of(x.s) end
        if c == ListType or c == TupleType then
            local t = {}
            for i = 1, #x do t[i] = to_ba(x[i]) end
            return setmetatable(t, c)
        end
        return x
    end

    local function position(b, i)
        local k = index_of(i)
        local n = #b.s
        if type(k) ~= "number" then throw(Exc.IndexError, "bytearray index out of range") end
        if k < 0 then k = k + n end
        if k < 0 or k >= n then throw(Exc.IndexError, "bytearray index out of range") end
        return k + 1
    end

    local function byte_value(v)
        local n = index_of(v)
        if type(n) ~= "number" or n < 0 or n > 255 then throw(Exc.ValueError, "byte must be in range(0, 256)") end
        return n
    end

    local function iterable_bytes(x)
        local out = {}
        for _, v in ITER(x) do out[#out + 1] = schar(byte_value(v)) end
        return tconcat(out)
    end

    local function assigned_bytes(x)
        local s = bval(x)
        if s then return s end
        if type(x) == "string" or type(x) == "number" or type(x) == "boolean" or py.numkind(x) then
            throw(Exc.TypeError, "can assign only bytes, buffers, or iterables of ints in range(0, 256)")
        end
        if not py.lookup(py.typeof(x), "__iter__") then
            throw(Exc.TypeError, "cannot convert '%s' object to bytearray", type_name(x))
        end
        return iterable_bytes(x)
    end

    local skip = { __new__ = true, __repr__ = true, __hash__ = true, __getitem__ = true }
    for _, name in ipairs(BytesType[ORDER]) do
        local value = BytesType[DICT][name]
        if not skip[name] and value ~= nil then
            skip[name] = true
            if type(value) == "function" then
                local meta = {}
                for k, v in pairs(py.fmeta(value) or {}) do meta[k] = v end
                meta.name = nil
                def(ByteArrayType, name, function(...) return to_ba(value(...)) end, meta)
            else
                def(ByteArrayType, name, value)
            end
        end
    end

    def(ByteArrayType, "__repr__", function(b) return "bytearray(" .. py.bytes_repr(b.s) .. ")" end)
    def(ByteArrayType, "__hash__", None, false)
    def(ByteArrayType, "__getitem__", function(b, i)
        if getmetatable(i) == SliceType then return ba_of(py.str_slice(b.s, i.start, i.stop, i.step)) end
        return sbyte(b.s, position(b, i))
    end)
    def(ByteArrayType, "__setitem__", function(b, i, v)
        local s = b.s
        if getmetatable(i) ~= SliceType then
            local k = position(b, i)
            b.s = ssub(s, 1, k - 1) .. schar(byte_value(v)) .. ssub(s, k + 1)
            return
        end
        local new = assigned_bytes(v)
        local n = #s
        local start, stop, step, count = py.slice_indices(i.start, i.stop, i.step, n)
        if step == 1 then
            if stop < start then stop = start end
            b.s = ssub(s, 1, start) .. new .. ssub(s, stop + 1)
            return
        end
        if #new ~= count then
            throw(Exc.ValueError, "attempt to assign bytes of size %d to extended slice of size %d", #new, count)
        end
        local t = {}
        for k = 1, n do t[k] = ssub(s, k, k) end
        local k = start + 1
        for j = 1, count do
            t[k] = ssub(new, j, j)
            k = k + step
        end
        b.s = tconcat(t)
    end)
    def(ByteArrayType, "__delitem__", function(b, i)
        local s = b.s
        if getmetatable(i) ~= SliceType then
            local k = position(b, i)
            b.s = ssub(s, 1, k - 1) .. ssub(s, k + 1)
            return
        end
        local n = #s
        local start, stop, step, count = py.slice_indices(i.start, i.stop, i.step, n)
        if count == 0 then return end
        if step == 1 then
            b.s = ssub(s, 1, start) .. ssub(s, stop + 1)
            return
        end
        local drop = {}
        local k = start + 1
        for _ = 1, count do
            drop[k] = true
            k = k + step
        end
        local t = {}
        for j = 1, n do
            if not drop[j] then t[#t + 1] = ssub(s, j, j) end
        end
        b.s = tconcat(t)
    end)
    def(ByteArrayType, "append", function(b, v)
        b.s = b.s .. schar(byte_value(v))
        return None
    end, { args = { "self", "item" } })
    def(ByteArrayType, "extend", function(b, x)
        local s = bval(x)
        if not s then
            if type(x) == "number" or type(x) == "boolean" or not py.lookup(py.typeof(x), "__iter__") then
                throw(Exc.TypeError, "can't extend bytearray with %s", type_name(x))
            end
            s = iterable_bytes(x)
        end
        b.s = b.s .. s
        return None
    end, { args = { "self", "iterable_of_ints" } })
    def(ByteArrayType, "insert", function(b, i, v)
        local s = b.s
        local n = #s
        local k = index_of(i)
        if type(k) ~= "number" then k = py.big.is_neg(k) and 0 or n end
        if k < 0 then
            k = k + n
            if k < 0 then k = 0 end
        elseif k > n then
            k = n
        end
        b.s = ssub(s, 1, k) .. schar(byte_value(v)) .. ssub(s, k + 1)
        return None
    end, { args = { "self", "index", "item" } })
    def(ByteArrayType, "pop", function(b, i)
        local s = b.s
        local n = #s
        if n == 0 then throw(Exc.IndexError, "pop from empty bytearray") end
        local k = -1
        if i ~= nil then k = index_of(i) end
        if type(k) ~= "number" then throw(Exc.IndexError, "pop index out of range") end
        if k < 0 then k = k + n end
        if k < 0 or k >= n then throw(Exc.IndexError, "pop index out of range") end
        b.s = ssub(s, 1, k) .. ssub(s, k + 2)
        return sbyte(s, k + 1)
    end, { args = { "self", "index" }, ndefaults = 1 })
    def(ByteArrayType, "remove", function(b, v)
        local k = sfind(b.s, schar(byte_value(v)), 1, true)
        if not k then throw(Exc.ValueError, "value not found in bytearray") end
        b.s = ssub(b.s, 1, k - 1) .. ssub(b.s, k + 1)
        return None
    end, { args = { "self", "value" } })
    def(ByteArrayType, "reverse", function(b)
        b.s = sreverse(b.s)
        return None
    end)
    def(ByteArrayType, "clear", function(b)
        b.s = ""
        return None
    end)
    def(ByteArrayType, "copy", function(b) return ba_of(b.s) end)
    def(ByteArrayType, "__iadd__", function(b, x)
        local s = bval(x)
        if not s then throw(Exc.TypeError, "can't concat %s to bytearray", type_name(x)) end
        b.s = b.s .. s
        return b
    end)
    def(ByteArrayType, "__imul__", function(b, k)
        local n = index_of(k)
        b.s = n > 0 and srep(b.s, n) or ""
        return b
    end)
    def(ByteArrayType, "__new__", function(cls, x, encoding, errors)
        local b = BytesType[DICT].__new__(BytesType, x, encoding, errors)
        return setmetatable({ s = b.s }, cls)
    end, { args = { "cls", "source", "encoding", "errors" }, ndefaults = 3, static = true })

    py.builtins.bytearray = ByteArrayType
    py.bytearray = ByteArrayType
    py.refresh(ByteArrayType)
end
