-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The fast parts of Python's json module: the scanner and the encoder.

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
    local sbyte, ssub, sfind, sformat, schar = string.byte, string.sub, string.find, string.format, string.char
    local tconcat = table.concat
    local huge = math.huge
    local list_of = py.list_of
    local dict_new, dict_set = py.dict_new, py.dict_set

    local M = {}
    local error_class = nil
    local breathe = py.breathe
    local steps = 0

    local function lineinfo(doc, pos)
        local lineno = 1
        local last = 0
        local i = 1
        while true do
            local j = sfind(doc, "\n", i, true)
            if not j or j > pos then break end
            lineno = lineno + 1
            last = j
            i = j + 1
        end
        return lineno, pos - last + 1
    end

    local function fail(msg, doc, pos)
        if error_class then
            error(error_class(msg, doc, pos), 0)
        end
        local line, col = lineinfo(doc, pos)
        throw(Exc.ValueError, "%s: line %d column %d (char %d)", msg, line, col, pos)
    end

    M.set_error_class = builtin("set_error_class", function(cls)
        error_class = cls
        return None
    end)

    local WS = { [32] = true, [9] = true, [10] = true, [13] = true }
    local ESC = { [34] = '"', [92] = "\\", [47] = "/", [98] = "\b", [102] = "\f", [110] = "\n", [114] = "\r", [116] = "\t" }

    local function utf8_char(cp)
        if cp < 0x100 then return schar(cp) end
        if cp < 0x800 then return schar(0xC0 + math.floor(cp / 64), 0x80 + cp % 64) end
        if cp < 0x10000 then
            return schar(0xE0 + math.floor(cp / 4096), 0x80 + math.floor(cp / 64) % 64, 0x80 + cp % 64)
        end
        return schar(0xF0 + math.floor(cp / 262144), 0x80 + math.floor(cp / 4096) % 64, 0x80 + math.floor(cp / 64) % 64,
            0x80 + cp % 64)
    end

    local function skip_ws(s, i)
        local b = sbyte(s, i)
        while b and WS[b] do
            i = i + 1
            b = sbyte(s, i)
        end
        return i
    end

    local scan

    local function scan_string(s, i, opts)
        local start = i - 1
        local parts = {}
        local n = #s
        local strict = opts.strict
        while true do
            local j = i
            while j <= n do
                local b = sbyte(s, j)
                if b == 34 or b == 92 or (b < 32 and strict) then break end
                j = j + 1
            end
            if j > n then fail("Unterminated string starting at", s, start - 1) end
            if j > i then parts[#parts + 1] = ssub(s, i, j - 1) end
            local b = sbyte(s, j)
            if b == 34 then return tconcat(parts), j + 1 end
            if b < 32 then fail("Invalid control character at", s, j - 1) end
            local e = sbyte(s, j + 1)
            if e == nil then fail("Unterminated string starting at", s, start - 1) end
            if e == 117 then
                local hex = ssub(s, j + 2, j + 5)
                if #hex < 4 or not hex:match("^%x%x%x%x$") then fail("Invalid \\uXXXX escape", s, j) end
                local cp = tonumber(hex, 16)
                local nexti = j + 6
                if cp >= 0xD800 and cp <= 0xDBFF and ssub(s, nexti, nexti + 1) == "\\u" then
                    local hex2 = ssub(s, nexti + 2, nexti + 5)
                    if hex2:match("^%x%x%x%x$") then
                        local lo = tonumber(hex2, 16)
                        if lo >= 0xDC00 and lo <= 0xDFFF then
                            cp = 0x10000 + (cp - 0xD800) * 1024 + (lo - 0xDC00)
                            nexti = nexti + 6
                        end
                    end
                end
                parts[#parts + 1] = utf8_char(cp)
                i = nexti
            else
                local c = ESC[e]
                if not c then fail("Invalid \\escape", s, j - 1) end
                parts[#parts + 1] = c
                i = j + 2
            end
        end
    end

    local function scan_number(s, i, opts)
        local a, b = sfind(s, "^-?%d+", i)
        if not a then return nil end
        local intpart = ssub(s, a, b)
        if #intpart > 1 and (ssub(intpart, 1, 1) == "0" or ssub(intpart, 1, 2) == "-0") and #intpart > (ssub(intpart, 1, 1) == "-" and 2 or 1) then
            local zero = ssub(intpart, 1, 1) == "-" and 2 or 1
            b = a + zero - 1
            intpart = ssub(s, a, b)
        end
        local j = b + 1
        local frac, exp = "", ""
        local fa, fb = sfind(s, "^%.%d+", j)
        if fa then
            frac = ssub(s, fa, fb)
            j = fb + 1
        end
        local ea, eb = sfind(s, "^[eE][-+]?%d+", j)
        if ea then
            exp = ssub(s, ea, eb)
            j = eb + 1
        end
        local text = intpart .. frac .. exp
        if frac ~= "" or exp ~= "" then
            if opts.parse_float ~= None then return opts.parse_float(text), j end
            return py.float_from_string(text), j
        end
        if opts.parse_int ~= None then return opts.parse_int(text), j end
        return py.parse_int(text, 10), j
    end

    scan = function(s, i, opts, depth)
        steps = steps + 1
        if steps > 2048 then steps = 0 breathe() end
        local b = sbyte(s, i)
        if b == 34 then return scan_string(s, i + 1, opts) end
        if b == 123 then
            local pairs_list = opts.object_pairs_hook ~= None and {} or nil
            local d = not pairs_list and dict_new() or nil
            i = skip_ws(s, i + 1)
            if sbyte(s, i) == 125 then
                if pairs_list then return opts.object_pairs_hook(list_of({})), i + 1 end
                if opts.object_hook ~= None then return opts.object_hook(d), i + 1 end
                return d, i + 1
            end
            while true do
                if sbyte(s, i) ~= 34 then
                    fail("Expecting property name enclosed in double quotes", s, i - 1)
                end
                local key
                key, i = scan_string(s, i + 1, opts)
                i = skip_ws(s, i)
                if sbyte(s, i) ~= 58 then fail("Expecting ':' delimiter", s, i - 1) end
                i = skip_ws(s, i + 1)
                local value
                value, i = scan(s, i, opts, depth + 1)
                if pairs_list then
                    pairs_list[#pairs_list + 1] = py.tuple_of({ key, value })
                else
                    dict_set(d, key, value)
                end
                i = skip_ws(s, i)
                local c = sbyte(s, i)
                if c == 125 then
                    i = i + 1
                    break
                end
                if c ~= 44 then fail("Expecting ',' delimiter", s, i - 1) end
                i = skip_ws(s, i + 1)
                if sbyte(s, i) ~= 34 then
                    fail("Expecting property name enclosed in double quotes", s, i - 1)
                end
            end
            if pairs_list then return opts.object_pairs_hook(list_of(pairs_list)), i end
            if opts.object_hook ~= None then return opts.object_hook(d), i end
            return d, i
        end
        if b == 91 then
            local out = {}
            i = skip_ws(s, i + 1)
            if sbyte(s, i) == 93 then return list_of(out), i + 1 end
            while true do
                local value
                value, i = scan(s, i, opts, depth + 1)
                out[#out + 1] = value
                i = skip_ws(s, i)
                local c = sbyte(s, i)
                if c == 93 then return list_of(out), i + 1 end
                if c ~= 44 then fail("Expecting ',' delimiter", s, i - 1) end
                i = skip_ws(s, i + 1)
            end
        end
        if b == 110 and ssub(s, i, i + 3) == "null" then return None, i + 4 end
        if b == 116 and ssub(s, i, i + 3) == "true" then return true, i + 4 end
        if b == 102 and ssub(s, i, i + 4) == "false" then return false, i + 5 end
        if b == 78 and ssub(s, i, i + 2) == "NaN" then return opts.parse_constant("NaN"), i + 3 end
        if b == 73 and ssub(s, i, i + 7) == "Infinity" then return opts.parse_constant("Infinity"), i + 8 end
        if b == 45 and ssub(s, i, i + 8) == "-Infinity" then return opts.parse_constant("-Infinity"), i + 9 end
        if b == 45 or (b and b >= 48 and b <= 57) then
            local v, j = scan_number(s, i, opts)
            if v ~= nil then return v, j end
        end
        fail("Expecting value", s, i - 1)
    end

    M.scan_once = builtin("scan_once", function(s, idx, strict, object_hook, object_pairs_hook, parse_float, parse_int,
                                                parse_constant)
        local opts = {
            strict = py.truth(strict), object_hook = object_hook, object_pairs_hook = object_pairs_hook,
            parse_float = parse_float, parse_int = parse_int, parse_constant = parse_constant,
        }
        local i = py.intval(idx) + 1
        local v, j = scan(s, i, opts, 0)
        return py.tuple_of({ v, j - 1 })
    end)

    M.skip_ws = builtin("skip_ws", function(s, idx) return skip_ws(s, py.intval(idx) + 1) - 1 end)

    local SHORT = { ['"'] = '\\"', ["\\"] = "\\\\", ["\n"] = "\\n", ["\r"] = "\\r", ["\t"] = "\\t", ["\b"] = "\\b", ["\f"] = "\\f" }
    local function encode_string(s, ascii)
        local pattern = ascii and '[%c"\\\127-\255]' or '[%c"\\]'
        return '"' .. s:gsub(pattern, function(c)
            local short = SHORT[c]
            if short then return short end
            return sformat("\\u%04x", sbyte(c))
        end) .. '"'
    end
    M.encode_basestring_ascii = builtin("encode_basestring_ascii", function(s) return encode_string(s, true) end)
    M.encode_basestring = builtin("encode_basestring", function(s) return encode_string(s, false) end)

    local function float_text(v, allow_nan)
        local f = py.tonum(v)
        if f ~= f then
            if not allow_nan then throw(Exc.ValueError, "Out of range float values are not JSON compliant") end
            return "NaN"
        end
        if f == huge or f == -huge then
            if not allow_nan then throw(Exc.ValueError, "Out of range float values are not JSON compliant") end
            return f > 0 and "Infinity" or "-Infinity"
        end
        if py.isnegzero(v) then return "-0.0" end
        return py.float_repr(f)
    end

    M.encode = builtin("encode", function(obj, indent, item_sep, key_sep, sort_keys, skipkeys, ensure_ascii, allow_nan,
                                          check_circular, default)
        local out = {}
        local n = 0
        local ascii = py.truth(ensure_ascii)
        local nan_ok = py.truth(allow_nan)
        local sorting = py.truth(sort_keys)
        local skipping = py.truth(skipkeys)
        local circular = py.truth(check_circular)
        local markers = {}
        local ind = nil
        if indent ~= None then
            if type(indent) == "string" then ind = indent else ind = string.rep(" ", py.intval(indent)) end
        end
        local function emit(s)
            n = n + 1
            out[n] = s
        end
        local enc
        local function newline(level)
            if ind then emit("\n" .. string.rep(ind, level)) end
        end
        local function key_text(k)
            if type(k) == "string" then return k end
            if k == true then return "true" end
            if k == false then return "false" end
            if k == None then return "null" end
            local kind = py.numkind(k)
            if kind == "float" then return float_text(k, nan_ok) end
            if kind == "int" then return py.int_str(py.intval(k)) end
            if py.isinstance(k, py.StrType) then return py.strval(k) end
            if skipping then return nil end
            throw(Exc.TypeError, "keys must be str, int, float, bool or None, not %s", py.type_name(k))
        end
        enc = function(o, level)
            steps = steps + 1
            if steps > 2048 then steps = 0 breathe() end
            local t = type(o)
            if t == "string" then emit(encode_string(o, ascii)) return end
            if o == None then emit("null") return end
            if o == true then emit("true") return end
            if o == false then emit("false") return end
            local kind = py.numkind(o)
            if kind == "int" then emit(py.int_str(py.intval(o))) return end
            if kind == "float" then emit(float_text(o, nan_ok)) return end
            local c = getmetatable(o)
            local isList = c == py.list or c == py.tuple or (t == "table" and (py.isinstance(o, py.list) or py.isinstance(o, py.tuple)))
            local isDict = not isList and (c == py.dict or (t == "table" and py.isinstance(o, py.dict)))
            if py.isinstance(o, py.StrType) then emit(encode_string(py.strval(o), ascii)) return end
            if isList or isDict then
                if circular then
                    if markers[o] then throw(Exc.ValueError, "Circular reference detected") end
                    markers[o] = true
                end
                if isList then
                    local items, count = py.to_array(o)
                    if count == 0 then
                        emit("[]")
                    else
                        emit("[")
                        for i = 1, count do
                            if i > 1 then emit(item_sep) end
                            newline(level + 1)
                            enc(items[i], level + 1)
                        end
                        newline(level)
                        emit("]")
                    end
                else
                    local keys, values = {}, {}
                    for k, v in py.dict_iter_kv(o) do
                        keys[#keys + 1] = k
                        values[#values + 1] = v
                    end
                    if sorting and #keys > 1 then
                        local idx = {}
                        for i = 1, #keys do idx[i] = i end
                        py.merge_sort(idx, #idx, function(a, b) return py.lt(keys[a], keys[b]) end)
                        local k2, v2 = {}, {}
                        for i = 1, #idx do k2[i], v2[i] = keys[idx[i]], values[idx[i]] end
                        keys, values = k2, v2
                    end
                    if #keys == 0 then
                        emit("{}")
                    else
                        emit("{")
                        local first = true
                        for i = 1, #keys do
                            local kt = key_text(keys[i])
                            if kt ~= nil then
                                if not first then emit(item_sep) end
                                first = false
                                newline(level + 1)
                                emit(encode_string(kt, ascii))
                                emit(key_sep)
                                enc(values[i], level + 1)
                            end
                        end
                        newline(level)
                        emit("}")
                    end
                end
                if circular then markers[o] = nil end
                return
            end
            if circular then
                if markers[o] then throw(Exc.ValueError, "Circular reference detected") end
                markers[o] = true
            end
            local replacement = default(o)
            enc(replacement, level)
            if circular then markers[o] = nil end
        end
        enc(obj, 0)
        return tconcat(out)
    end)

    return py.lua_module("_json", M)
end
