-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Hash for the Ruby runtime.

Hashes keep insertion order: keys and values live in two lists (with
tombstones for deleted entries), and an index maps a normalised key to its slot.
Normalised keys follow eql?: Strings by content, 1 and 1.0 differ, arrays by
their elements, objects with their own `hash` method by its value.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, select, tostring = type, getmetatable, setmetatable, select, tostring
    local sfmt = string.format
    local tconcat = table.concat

    local defm, defs, argn, truthy = R.defm, R.defsm, R.argn, R.truthy
    local Hash, HashMT, StringMT, FloatMT, ArrayMT = R.Hash, R.HashMT, R.StringMT, R.FloatMT, R.ArrayMT
    local str, sv, inspect, eq, is_string, is_array = R.str, R.sv, R.inspect, R.eq, R.is_string, R.is_array
    local find, class_of, real_class, module_name = R.find, R.class_of, R.real_class, R.module_name

    local TOMB = setmetatable({}, { __tostring = function() return "TOMB" end })
    local NILKEY = setmetatable({}, { __tostring = function() return "NILKEY" end })
    local default_hash

    local function key_string(x, depth)
        local t = type(x)
        if t == "number" then
            if x == math.floor(x) and x > -1e15 and x < 1e15 then return "i" .. sfmt("%d", x) end
            return "i" .. sfmt("%.17g", x)
        end
        if t == "string" then return "y" .. #x .. ":" .. x end
        if x == nil then return "N" end
        if x == true then return "T" end
        if x == false then return "F" end
        if t == "table" then
            local mt = getmetatable(x)
            if mt == StringMT or (mt and mt.class and is_string(x)) then
                local s = sv(x)
                return "s" .. #s .. ":" .. s
            end
            if mt == FloatMT then return "f" .. sfmt("%.17g", x[1]) end
            if depth < 32 and (mt == ArrayMT or is_array(x)) then
                local parts = {}
                for i = 1, x.n do parts[i] = key_string(x[i], depth + 1) end
                return "[" .. tconcat(parts, ",") .. "]"
            end
            if mt and mt.class then
                local h = find(class_of(x), "hash")
                if h and h ~= default_hash then
                    local hv = h(x, nil, 0)
                    return "u" .. module_name(real_class(x)) .. ":" .. key_string(hv, depth + 1)
                end
            end
            return "o" .. R.object_id(x)
        end
        return "o" .. tostring(x)
    end

    local function hkey(k)
        local t = type(k)
        if t == "number" or t == "string" or t == "boolean" then return k end
        if k == nil then return NILKEY end
        if t == "table" then
            local mt = getmetatable(k)
            if mt == StringMT then return "\0s" .. sv(k) end
            if mt == R.BigMT then return "\0b" .. R.int_to_s(k) end
            if mt == FloatMT then
                local v = k[1]
                if v == 0 then return "\0f0" end
                return "\0f" .. sfmt("%.17g", v)
            end
            if mt == ArrayMT then return "\0" .. key_string(k, 0) end
            if mt and mt.class then
                if is_string(k) then return "\0s" .. sv(k) end
                if is_array(k) then return "\0" .. key_string(k, 0) end
                local h = find(class_of(k), "hash")
                if h and h ~= default_hash then return "\0" .. key_string(k, 0) end
            end
            return k
        end
        return k
    end
    R.hkey = hkey

    function R.hash_of(x)
        local k = hkey(x)
        if type(k) == "number" then return k end
        if type(k) == "string" then
            local h = 5381
            for i = 1, #k do h = (h * 33 + string.byte(k, i)) % 4294967296 end
            return h
        end
        return R.object_id(x)
    end

    function R.eql(a, b)
        if rawequal(a, b) then return true end
        local ka, kb = hkey(a), hkey(b)
        if type(ka) == "table" or type(kb) == "table" then return false end
        return ka == kb
    end

    local function new_hash(cls)
        return setmetatable({ hk = {}, hv = {}, hi = {}, hn = 0, hs = 0, hc = false }, cls and R.instance_mt(cls) or HashMT)
    end
    R.hash_new = function() return new_hash(nil) end
    R.allocator(Hash, new_hash)

    local function is_hash(x)
        if type(x) ~= "table" then return false end
        local mt = getmetatable(x)
        if mt == HashMT then return true end
        return mt ~= nil and mt.class ~= nil and R.is_a(x, Hash)
    end
    R.is_hash = is_hash

    local function norm(self, k)
        if self.hc then
            if k == nil then return NILKEY end
            return k
        end
        return hkey(k)
    end

    local function get_none(self, k)
        local slot = self.hi[norm(self, k)]
        if slot then return self.hv[slot] end
        return R.NONE
    end
    R.hash_get_none = get_none
    R.hget_none = get_none

    local function default_value(self, k)
        local p = self.hp
        if p then return p["#fn"](nil, nil, 2, self, k) end
        return self.hd
    end

    local function get(self, k)
        local t = type(k)
        local slot = self.hi[(t == "number" or t == "string") and k or norm(self, k)]
        if slot then return self.hv[slot] end
        local p = self.hp
        if p then return p["#fn"](nil, nil, 2, self, k) end
        return self.hd
    end
    R.hash_get = get

    local function set(self, k, v)
        local t = type(k)
        local nk = (t == "number" or t == "string") and k or norm(self, k)
        local slot = self.hi[nk]
        if slot then
            self.hv[slot] = v
            return v
        end
        if not self.hc and type(k) == "table" and getmetatable(k) == StringMT then k = R.freeze(str(sv(k))) end
        local n = self.hn + 1
        self.hn = n
        self.hk[n] = k
        self.hv[n] = v
        self.hi[nk] = n
        self.hs = self.hs + 1
        return v
    end
    R.hash_set = set

    local function compact(self)
        local hk, hv = {}, {}
        local hi = {}
        local n = 0
        local okeys, ovals = self.hk, self.hv
        for i = 1, self.hn do
            local k = okeys[i]
            if k ~= TOMB then
                n = n + 1
                hk[n] = k
                hv[n] = ovals[i]
                hi[norm(self, k)] = n
            end
        end
        self.hk, self.hv, self.hi, self.hn = hk, hv, hi, n
    end

    local function delete(self, k)
        local nk = norm(self, k)
        local slot = self.hi[nk]
        if not slot then return false, nil end
        local v = self.hv[slot]
        self.hk[slot] = TOMB
        self.hv[slot] = nil
        self.hi[nk] = nil
        self.hs = self.hs - 1
        if self.hn > 32 and self.hs * 2 < self.hn then compact(self) end
        return true, v
    end
    R.hash_delete = delete

    local function each(self, fn)
        local hk, hv = self.hk, self.hv
        local n = self.hn
        for i = 1, n do
            local k = hk[i]
            if k ~= TOMB then fn(k, hv[i]) end
            if hk ~= self.hk then
                hk, hv = self.hk, self.hv
            end
        end
    end
    R.hash_each = each

    function R.hash_size(self) return self.hs end
    R.hsize = function(self) return self.hs end

    local function dup(self)
        local h = new_hash(nil)
        each(self, function(k, v) set(h, k, v) end)
        return h
    end
    R.hash_dup = dup

    function R.hash_lit(list, n)
        local h = setmetatable({ hk = {}, hv = {}, hi = {}, hn = 0, hs = 0, hc = false }, HashMT)
        for i = 1, n, 2 do set(h, list[i], list[i + 1]) end
        return h
    end

    local DSPL = {}
    function R.dspl(x) return { DSPL, x } end

    function R.hash_dsplat(list, n)
        local h = setmetatable({ hk = {}, hv = {}, hi = {}, hn = 0, hs = 0, hc = false }, HashMT)
        local i = 1
        while i <= n do
            local item = list[i]
            if type(item) == "table" and getmetatable(item) == nil and item[1] == DSPL then
                local other = item[2]
                if other ~= nil then
                    if not is_hash(other) then
                        if R.responds(other, "to_hash", true) then
                            other = R.send_private(other, "to_hash", nil)
                        else
                            R.raise(R.TypeError, "no implicit conversion of " .. R.num_desc(other) .. " into Hash")
                        end
                    end
                    each(other, function(k, v) set(h, k, v) end)
                end
                i = i + 1
            else
                set(h, item, list[i + 1])
                i = i + 2
            end
        end
        return h
    end

    local param_cache = setmetatable({}, { __mode = "k" })
    R.param_cache = param_cache
    local function block_params(blk)
        local n = param_cache[blk]
        if n then return n end
        if debug and debug.getinfo then
            local info = debug.getinfo(blk, "u")
            n = (info.nparams or 3) - 3
            if info.isvararg and n < 2 then n = 2 end
        else
            n = 2
        end
        param_cache[blk] = n
        return n
    end
    R.block_params = block_params

    local function pair(k, v) return setmetatable({ n = 2, k, v }, ArrayMT) end
    R.pair = pair

    local function yield_pair(blk, k, v, np)
        if np >= 2 then return blk(nil, nil, 2, k, v) end
        return blk(nil, nil, 1, pair(k, v))
    end
    R.yield_pair = yield_pair

    local QUOTE_LAST = { ["+"] = true, ["-"] = true, ["*"] = true, ["/"] = true, ["`"] = true, ["%"] = true, ["^"] = true,
        ["&"] = true, ["|"] = true, ["]"] = true, ["<"] = true, ["="] = true, [">"] = true, ["~"] = true, ["@"] = true,
    }

    local function key_needs_quote(name)
        if name == "" or not R.simple_symbol(name) then return true end
        local first = name:sub(1, 1)
        if first == "@" or first == "$" or first == "!" then return true end
        return QUOTE_LAST[name:sub(-1)] == true
    end

    local in_inspect = {}
    function R.hash_inspect(self)
        if self.hs == 0 then return "{}" end
        if in_inspect[self] then return "{...}" end
        in_inspect[self] = true
        local parts = {}
        local ok, err = pcall(each, self, function(k, v)
            if type(k) == "string" then
                if key_needs_quote(k) then
                    parts[#parts + 1] = R.str_inspect(k) .. ": " .. inspect(v)
                else
                    parts[#parts + 1] = k .. ": " .. inspect(v)
                end
            else
                parts[#parts + 1] = inspect(k) .. " => " .. inspect(v)
            end
        end)
        in_inspect[self] = nil
        if not ok then error(err, 0) end
        return "{" .. tconcat(parts, ", ") .. "}"
    end

    local function to_hash(x)
        if is_hash(x) then return x end
        if type(x) == "table" and getmetatable(x) and getmetatable(x).class and R.responds(x, "to_hash", true) then
            return R.send_private(x, "to_hash", nil)
        end
        R.raise(R.TypeError, "no implicit conversion of " .. R.num_desc(x) .. " into Hash")
    end
    R.to_hash = to_hash

    defs(Hash, "new", function(cls, blk, n, ...)
        local count = R.kwsplit(n, ...)
        argn(count, 0, 1)
        local h = R.allocate(cls)
        if blk then
            if count == 1 then R.raise(R.ArgumentError, "wrong number of arguments (given 1, expected 0)") end
            h.hp = R.proc(blk)
        elseif count == 1 then
            h.hd = ...
        end
        R.send_private(h, "initialize", nil)
        return h
    end)
    defs(Hash, "[]", function(cls, _, n, ...)
        local h = R.allocate(cls)
        local count = n < 0 and -n or n
        if count == 1 then
            local x = ...
            if is_hash(x) then
                each(x, function(k, v) set(h, k, v) end)
                return h
            end
            if is_array(x) then
                for i = 1, x.n do
                    local p = x[i]
                    set(h, p[1], p[2])
                end
                return h
            end
        end
        if count % 2 == 1 then R.raise(R.ArgumentError, "odd number of arguments for Hash") end
        for i = 1, count, 2 do set(h, select(i, ...), (select(i + 1, ...))) end
        return h
    end)
    defm(Hash, "initialize", function() return nil end, "private")
    defm(Hash, "initialize_copy", function(self, _, _, other)
        self.hk, self.hv, self.hi, self.hn, self.hs = {}, {}, {}, 0, 0
        self.hd, self.hp, self.hc = other.hd, other.hp, other.hc
        each(other, function(k, v) set(self, k, v) end)
        return self
    end, "private")
    defm(Hash, "inspect", function(self) return str(R.hash_inspect(self)) end)
    defm(Hash, "to_s", function(self) return str(R.hash_inspect(self)) end)
    defm(Hash, "[]", function(self, _, _, k) return get(self, k) end)
    defm(Hash, "[]=", function(self, _, _, k, v) return set(self, k, v) end)
    defm(Hash, "store", function(self, _, n, k, v)
        if n ~= 2 then n = argn(n, 2, 2) end
        return set(self, k, v)
    end)
    defm(Hash, "fetch", function(self, blk, n, k, default)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local v = get_none(self, k)
        if v ~= R.NONE then return v end
        if blk then return blk(nil, nil, 1, k) end
        if n == 2 then return default end
        local e = R.exc_new(R.KeyError, str("key not found: " .. inspect(k)))
        e["@key"] = k
        e["@receiver"] = self
        R.raise_exc(e, 2)
    end)
    defm(Hash, "dig", function(self, _, n, k, ...)
        if n < 1 then n = argn(n, 1, nil) end
        local v = get(self, k)
        if n == 1 or v == nil then return v end
        return R.send(v, "dig", ...)
    end)
    local function has_key(self, _, n, k)
        if n ~= 1 then n = argn(n, 1, 1) end
        return self.hi[norm(self, k)] ~= nil
    end
    defm(Hash, "key?", has_key)
    defm(Hash, "has_key?", has_key)
    defm(Hash, "include?", has_key)
    defm(Hash, "member?", has_key)
    local function has_value(self, _, n, v)
        if n ~= 1 then n = argn(n, 1, 1) end
        local found = false
        each(self, function(_, x) if not found and eq(x, v) then found = true end end)
        return found
    end
    defm(Hash, "value?", has_value)
    defm(Hash, "has_value?", has_value)
    defm(Hash, "key", function(self, _, n, v)
        if n ~= 1 then n = argn(n, 1, 1) end
        local result = nil
        local found = false
        each(self, function(k, x)
            if not found and eq(x, v) then
                result = k
                found = true
            end
        end)
        return result
    end)
    defm(Hash, "keys", function(self)
        local out = {}
        local i = 0
        each(self, function(k)
            i = i + 1
            out[i] = k
        end)
        return R.arr_of(out, i)
    end)
    defm(Hash, "values", function(self)
        local out = {}
        local i = 0
        each(self, function(_, v)
            i = i + 1
            out[i] = v
        end)
        return R.arr_of(out, i)
    end)
    defm(Hash, "values_at", function(self, _, n, ...)
        local out = {}
        for i = 1, n < 0 and -n or n do out[i] = get(self, (select(i, ...))) end
        return R.arr_of(out, n < 0 and -n or n)
    end)
    defm(Hash, "fetch_values", function(self, blk, n, ...)
        local out = {}
        for i = 1, n < 0 and -n or n do out[i] = Hash["#m"].fetch(self, blk, 1, (select(i, ...))) end
        return R.arr_of(out, n < 0 and -n or n)
    end)
    defm(Hash, "length", function(self) return self.hs end)
    defm(Hash, "size", function(self) return self.hs end)
    defm(Hash, "count", function(self, blk, n, value)
        if blk == nil and n == 0 then return self.hs end
        local c = 0
        local np = blk and block_params(blk) or 1
        each(self, function(k, v)
            if n == 1 then
                if eq(pair(k, v), value) then c = c + 1 end
            elseif truthy(yield_pair(blk, k, v, np)) then
                c = c + 1
            end
        end)
        return c
    end)
    defm(Hash, "empty?", function(self) return self.hs == 0 end)
    defm(Hash, "delete", function(self, blk, n, k)
        if n ~= 1 then n = argn(n, 1, 1) end
        local ok, v = delete(self, k)
        if ok then return v end
        if blk then return blk(nil, nil, 1, k) end
        return nil
    end)
    defm(Hash, "each", function(self, blk)
        if blk == nil then return R.enum_for(self, "each", 0) end
        local np = block_params(blk)
        each(self, function(k, v) yield_pair(blk, k, v, np) end)
        return self
    end)
    defm(Hash, "each_pair", Hash["#m"].each)
    defm(Hash, "each_key", function(self, blk)
        if blk == nil then return R.enum_for(self, "each_key", 0) end
        each(self, function(k) blk(nil, nil, 1, k) end)
        return self
    end)
    defm(Hash, "each_value", function(self, blk)
        if blk == nil then return R.enum_for(self, "each_value", 0) end
        each(self, function(_, v) blk(nil, nil, 1, v) end)
        return self
    end)
    defm(Hash, "each_with_index", function(self, blk)
        if blk == nil then return R.enum_for(self, "each_with_index", 0) end
        local i = 0
        each(self, function(k, v)
            blk(nil, nil, 2, pair(k, v), i)
            i = i + 1
        end)
        return self
    end)
    defm(Hash, "each_with_object", function(self, blk, n, memo)
        if n ~= 1 then n = argn(n, 1, 1) end
        each(self, function(k, v) blk(nil, nil, 2, pair(k, v), memo) end)
        return memo
    end)
    defm(Hash, "map", function(self, blk)
        if blk == nil then return R.enum_for(self, "map", 0) end
        local out = {}
        local i = 0
        local np = block_params(blk)
        each(self, function(k, v)
            i = i + 1
            out[i] = yield_pair(blk, k, v, np)
        end)
        return R.arr_of(out, i)
    end)
    defm(Hash, "collect", Hash["#m"].map)
    defm(Hash, "flat_map", function(self, blk)
        local out = {}
        local i = 0
        local np = block_params(blk)
        each(self, function(k, v)
            local r = yield_pair(blk, k, v, np)
            if is_array(r) then
                for j = 1, r.n do
                    i = i + 1
                    out[i] = r[j]
                end
            else
                i = i + 1
                out[i] = r
            end
        end)
        return R.arr_of(out, i)
    end)
    defm(Hash, "filter_map", function(self, blk)
        local out = {}
        local i = 0
        local np = block_params(blk)
        each(self, function(k, v)
            local r = yield_pair(blk, k, v, np)
            if truthy(r) then
                i = i + 1
                out[i] = r
            end
        end)
        return R.arr_of(out, i)
    end)
    local function select_hash(self, blk, keep)
        local h = new_hash(nil)
        local np = block_params(blk)
        each(self, function(k, v)
            if truthy(yield_pair(blk, k, v, np)) == keep then set(h, k, v) end
        end)
        return h
    end
    defm(Hash, "select", function(self, blk)
        if blk == nil then return R.enum_for(self, "select", 0) end
        return select_hash(self, blk, true)
    end)
    defm(Hash, "filter", Hash["#m"].select)
    defm(Hash, "reject", function(self, blk)
        if blk == nil then return R.enum_for(self, "reject", 0) end
        return select_hash(self, blk, false)
    end)
    local function select_in_place(self, blk, keep, nil_if_same)
        local before = self.hs
        local np = block_params(blk)
        local remove = {}
        each(self, function(k, v)
            if truthy(yield_pair(blk, k, v, np)) ~= keep then remove[#remove + 1] = k end
        end)
        for i = 1, #remove do delete(self, remove[i]) end
        if nil_if_same and self.hs == before then return nil end
        return self
    end
    defm(Hash, "select!", function(self, blk) return select_in_place(self, blk, true, true) end)
    defm(Hash, "filter!", function(self, blk) return select_in_place(self, blk, true, true) end)
    defm(Hash, "keep_if", function(self, blk) return select_in_place(self, blk, true, false) end)
    defm(Hash, "reject!", function(self, blk) return select_in_place(self, blk, false, true) end)
    defm(Hash, "delete_if", function(self, blk) return select_in_place(self, blk, false, false) end)
    defm(Hash, "find", function(self, blk)
        local np = block_params(blk)
        local result = nil
        local found = false
        each(self, function(k, v)
            if not found and truthy(yield_pair(blk, k, v, np)) then
                result = pair(k, v)
                found = true
            end
        end)
        return result
    end)
    defm(Hash, "detect", Hash["#m"].find)
    local function predicate(all, none)
        return function(self, blk, n, pattern)
            local np = blk and block_params(blk) or 1
            local result = all or none
            local done = false
            each(self, function(k, v)
                if done then return end
                local hit
                if n == 1 then
                    hit = R.eqq(pattern, pair(k, v))
                elseif blk then
                    hit = truthy(yield_pair(blk, k, v, np))
                else
                    hit = true
                end
                if all and not hit then
                    result = false
                    done = true
                elseif none and hit then
                    result = false
                    done = true
                elseif not all and not none and hit then
                    result = true
                    done = true
                end
            end)
            return result
        end
    end
    defm(Hash, "any?", predicate(false, false))
    defm(Hash, "all?", predicate(true, false))
    defm(Hash, "none?", predicate(false, true))
    defm(Hash, "to_a", function(self)
        local out = {}
        local i = 0
        each(self, function(k, v)
            i = i + 1
            out[i] = pair(k, v)
        end)
        return R.arr_of(out, i)
    end)
    defm(Hash, "entries", Hash["#m"].to_a)
    defm(Hash, "to_h", function(self, blk)
        if blk == nil then
            if getmetatable(self) == HashMT then return self end
            return dup(self)
        end
        local h = new_hash(nil)
        local np = block_params(blk)
        each(self, function(k, v)
            local p = yield_pair(blk, k, v, np)
            if not is_array(p) or p.n ~= 2 then R.raise(R.TypeError, "wrong element type " .. module_name(real_class(p)) .. " (expected array)") end
            set(h, p[1], p[2])
        end)
        return h
    end)
    defm(Hash, "to_hash", function(self) return self end)
    defm(Hash, "to_proc", function(self)
        return R.proc(function(_, _, _, k) return get(self, k) end, true)
    end)
    defm(Hash, "transform_values", function(self, blk)
        if blk == nil then return R.enum_for(self, "transform_values", 0) end
        local h = new_hash(nil)
        each(self, function(k, v) set(h, k, blk(nil, nil, 1, v)) end)
        return h
    end)
    defm(Hash, "transform_values!", function(self, blk)
        each(self, function(k, v) set(self, k, blk(nil, nil, 1, v)) end)
        return self
    end)
    local function transform_keys(self, blk, mapping)
        local h = new_hash(nil)
        each(self, function(k, v)
            local nk
            if mapping then
                local m = get_none(mapping, k)
                if m ~= R.NONE then
                    nk = m
                elseif blk then
                    nk = blk(nil, nil, 1, k)
                else
                    nk = k
                end
            else
                nk = blk(nil, nil, 1, k)
            end
            set(h, nk, v)
        end)
        return h
    end
    defm(Hash, "transform_keys", function(self, blk, n, mapping)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if blk == nil and n == 0 then return R.enum_for(self, "transform_keys", 0) end
        return transform_keys(self, blk, n == 1 and to_hash(mapping) or nil)
    end)
    defm(Hash, "transform_keys!", function(self, blk, n, mapping)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local h = transform_keys(self, blk, n == 1 and to_hash(mapping) or nil)
        self.hk, self.hv, self.hi, self.hn, self.hs = h.hk, h.hv, h.hi, h.hn, h.hs
        return self
    end)
    local function merge_into(self, other, blk)
        each(to_hash(other), function(k, v)
            if blk then
                local old = get_none(self, k)
                if old ~= R.NONE then v = blk(nil, nil, 3, k, old, v) end
            end
            set(self, k, v)
        end)
    end
    defm(Hash, "merge", function(self, blk, n, ...)
        local h = dup(self)
        h.hd, h.hp = self.hd, self.hp
        for i = 1, n < 0 and -n or n do merge_into(h, select(i, ...), blk) end
        return h
    end)
    defm(Hash, "merge!", function(self, blk, n, ...)
        for i = 1, n < 0 and -n or n do merge_into(self, select(i, ...), blk) end
        return self
    end)
    defm(Hash, "update", Hash["#m"]["merge!"])
    defm(Hash, "replace", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        other = to_hash(other)
        self.hk, self.hv, self.hi, self.hn, self.hs = {}, {}, {}, 0, 0
        each(other, function(k, v) set(self, k, v) end)
        self.hd, self.hp = other.hd, other.hp
        return self
    end)
    defm(Hash, "clear", function(self)
        self.hk, self.hv, self.hi, self.hn, self.hs = {}, {}, {}, 0, 0
        return self
    end)
    defm(Hash, "default", function(self, _, n, k)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 1 and self.hp then return default_value(self, k) end
        return self.hd
    end)
    defm(Hash, "default=", function(self, _, _, v)
        self.hd = v
        self.hp = nil
        return v
    end)
    defm(Hash, "default_proc", function(self) return self.hp end)
    defm(Hash, "default_proc=", function(self, _, _, p)
        self.hp = p
        if p ~= nil then self.hd = nil end
        return p
    end)
    defm(Hash, "invert", function(self)
        local h = new_hash(nil)
        each(self, function(k, v) set(h, v, k) end)
        return h
    end)
    defm(Hash, "first", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local out = {}
        local c = n == 1 and R.to_int(count) or 1
        each(self, function(k, v)
            if #out < c then out[#out + 1] = pair(k, v) end
        end)
        if n == 0 then return out[1] end
        return R.arr_of(out, #out)
    end)
    defm(Hash, "shift", function(self)
        for i = 1, self.hn do
            local k = self.hk[i]
            if k ~= TOMB then
                local v = self.hv[i]
                delete(self, k)
                return pair(k, v)
            end
        end
        return nil
    end)
    defm(Hash, "compact", function(self)
        local h = new_hash(nil)
        each(self, function(k, v) if v ~= nil then set(h, k, v) end end)
        return h
    end)
    defm(Hash, "compact!", function(self)
        local remove = {}
        each(self, function(k, v) if v == nil then remove[#remove + 1] = k end end)
        for i = 1, #remove do delete(self, remove[i]) end
        if #remove == 0 then return nil end
        return self
    end)
    defm(Hash, "slice", function(self, _, n, ...)
        local h = new_hash(nil)
        for i = 1, n < 0 and -n or n do
            local k = select(i, ...)
            local v = get_none(self, k)
            if v ~= R.NONE then set(h, k, v) end
        end
        return h
    end)
    defm(Hash, "except", function(self, _, n, ...)
        local h = dup(self)
        for i = 1, n < 0 and -n or n do delete(h, (select(i, ...))) end
        return h
    end)
    defm(Hash, "sort", function(self, blk)
        local list = Hash["#m"].to_a(self)
        return R.send_blk(list, "sort", blk)
    end)
    defm(Hash, "sum", function(self, blk, n, init)
        local list = Hash["#m"].to_a(self)
        if n == 1 then return R.send_blk(list, "sum", blk, init) end
        return R.send_blk(list, "sum", blk)
    end)
    defm(Hash, "assoc", function(self, _, n, k)
        if n ~= 1 then n = argn(n, 1, 1) end
        local v = get_none(self, k)
        if v == R.NONE then return nil end
        return pair(k, v)
    end)
    defm(Hash, "rassoc", function(self, _, n, v)
        if n ~= 1 then n = argn(n, 1, 1) end
        local result = nil
        each(self, function(k, x) if result == nil and eq(x, v) then result = pair(k, x) end end)
        return result
    end)
    defm(Hash, "compare_by_identity", function(self)
        local h = new_hash(nil)
        each(self, function(k, v) set(h, k, v) end)
        self.hc = true
        self.hk, self.hv, self.hi, self.hn, self.hs = {}, {}, {}, 0, 0
        each(h, function(k, v) set(self, k, v) end)
        return self
    end)
    defm(Hash, "compare_by_identity?", function(self) return self.hc == true end)
    defm(Hash, "==", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if rawequal(self, other) then return true end
        if not is_hash(other) or other.hs ~= self.hs then return false end
        local same = true
        each(self, function(k, v)
            if same then
                local o = get_none(other, k)
                if o == R.NONE or not eq(v, o) then same = false end
            end
        end)
        return same
    end)
    defm(Hash, "eql?", Hash["#m"]["=="])
    defm(Hash, "hash", function(self)
        local h = self.hs
        each(self, function(k, v) h = (h + (R.hash_of(k) * 31 + (R.hash_of(v) or 0))) % 4294967296 end)
        return h
    end)
    defm(Hash, "freeze", function(self) return R.freeze(self) end)
    defm(Hash, "group_by", function(self, blk)
        local h = new_hash(nil)
        local np = block_params(blk)
        each(self, function(k, v)
            local key = yield_pair(blk, k, v, np)
            local list = get_none(h, key)
            if list == R.NONE then
                list = R.arr_of({}, 0)
                set(h, key, list)
            end
            list.n = list.n + 1
            list[list.n] = pair(k, v)
        end)
        return h
    end)
    defm(Hash, "partition", function(self, blk)
        local yes, no = {}, {}
        local np = block_params(blk)
        each(self, function(k, v)
            if truthy(yield_pair(blk, k, v, np)) then yes[#yes + 1] = pair(k, v) else no[#no + 1] = pair(k, v) end
        end)
        return R.arr_of({ R.arr_of(yes, #yes), R.arr_of(no, #no) }, 2)
    end)
    local function by(self, blk, sign)
        local np = block_params(blk)
        local best, bestkey = nil, nil
        local found = false
        each(self, function(k, v)
            local key = yield_pair(blk, k, v, np)
            if not found or R.cmp(key, bestkey) * sign < 0 then
                best, bestkey = pair(k, v), key
                found = true
            end
        end)
        return best
    end
    local function hash_by(name, sign)
        return function(self, blk, n, count)
            if blk == nil then return R.enum_for(self, name, n, count) end
            if n ~= 0 then
                local list = Hash["#m"].to_a(self)
                local np = block_params(blk)
                return R.send_public_n(list, name, function(_, _, _, p) return yield_pair(blk, p[1], p[2], np) end, 1, count)
            end
            return by(self, blk, sign)
        end
    end
    defm(Hash, "min_by", hash_by("min_by", 1))
    defm(Hash, "max_by", hash_by("max_by", -1))
    defm(Hash, "sort_by", function(self, blk)
        local list = Hash["#m"].to_a(self)
        local np = block_params(blk)
        local out = R.sorted_by(list, list.n, function(_, _, _, p) return yield_pair(blk, p[1], p[2], np) end)
        return R.arr_of(out, list.n)
    end)

    R.NILKEY = NILKEY
    R.TOMB = TOMB

    function R.finish_hash()
        default_hash = find(R.Object, "hash")
    end

    function R.hash_pairs(self)
        local out = {}
        each(self, function(k, v) out[#out + 1] = { k, v } end)
        return out
    end

    function R.hexcept(h, keys)
        local out = dup(h)
        for i = 1, #keys do delete(out, keys[i]) end
        return out
    end

    function R.K.Hash(_, _, n, x)
        if n ~= 1 then n = argn(n, 1, 1) end
        if x == nil or (is_array(x) and x.n == 0) then return new_hash(nil) end
        if is_array(x) then R.raise(R.TypeError, "can't convert Array into Hash") end
        return to_hash(x)
    end
end
