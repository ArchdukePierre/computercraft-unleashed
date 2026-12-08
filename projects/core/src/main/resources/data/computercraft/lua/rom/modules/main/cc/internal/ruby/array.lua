-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Array for the Ruby runtime. An Array is a table { n = count, [1] ... [n] }.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, select, next = type, getmetatable, setmetatable, select, next
    local floor, huge = math.floor, math.huge
    local tconcat, tunpack = table.concat, table.unpack

    local defm, defs, argn, send1, truthy = R.defm, R.defsm, R.argn, R.send1, R.truthy
    local Array, ArrayMT, StringMT, FloatMT = R.Array, R.ArrayMT, R.StringMT, R.FloatMT
    local is_a, real_class, module_name = R.is_a, R.real_class, R.module_name
    local str, sv, inspect, tos, eq, to_int = R.str, R.sv, R.inspect, R.tos, R.eq, R.to_int
    local int_to_s = R.int_to_s

    local function arr(list, n)
        list.n = n or #list
        return setmetatable(list, ArrayMT)
    end
    R.arr_of = arr

    function R.arr(t) return setmetatable(t, ArrayMT) end

    local function is_array(x)
        if type(x) ~= "table" then return false end
        local mt = getmetatable(x)
        if mt == ArrayMT then return true end
        return mt ~= nil and mt.class ~= nil and is_a(x, Array)
    end
    R.is_array = is_array

    R.allocator(Array, function(cls)
        return setmetatable({ n = 0 }, R.instance_mt(cls))
    end)

    function R.to_a(x)
        if is_array(x) then return x end
        if x == nil then return arr({}, 0) end
        if type(x) == "table" and getmetatable(x) and getmetatable(x).class then
            if R.responds(x, "to_a", true) then
                local a = R.send_private(x, "to_a", nil)
                if is_array(a) then return a end
                R.raise(R.TypeError, "can't convert " .. module_name(real_class(x)) .. " to Array")
            end
        end
        return arr({ x }, 1)
    end

    function R.masgn(x)
        if is_array(x) then return x end
        if type(x) == "table" and getmetatable(x) and getmetatable(x).class and R.responds(x, "to_ary", true) then
            local a = R.send_private(x, "to_ary", nil)
            if is_array(a) then return a end
        end
        return arr({ x }, 1)
    end

    function R.mrest(a, from, npost)
        local out = {}
        local count = a.n - npost - from + 1
        for i = 1, count do out[i] = a[from + i - 1] end
        return arr(out, count > 0 and count or 0)
    end

    function R.mpost(a, npre, npost, j)
        if a.n >= npre + npost then return a[a.n - npost + j + 1] end
        return a[npre + j + 1]
    end

    function R.slice_n(a, from, count)
        local out = {}
        for i = 1, count do out[i] = a[from + i - 1] end
        return arr(out, count > 0 and count or 0)
    end

    function R.K.Array(_, _, n, x)
        if n ~= 1 then n = argn(n, 1, 1) end
        if is_array(x) then return x end
        if x == nil then return arr({}, 0) end
        if R.is_hash and R.is_hash(x) then return R.send(x, "to_a") end
        if type(x) == "table" and getmetatable(x) and getmetatable(x).class then
            if R.responds(x, "to_ary", true) then return R.send_private(x, "to_ary", nil) end
            if R.responds(x, "to_a", true) then return R.send_private(x, "to_a", nil) end
        end
        return arr({ x }, 1)
    end

    local function check_array(x)
        if is_array(x) then return x end
        if type(x) == "table" and getmetatable(x) and getmetatable(x).class and R.responds(x, "to_ary", true) then
            return R.send_private(x, "to_ary", nil)
        end
        R.raise(R.TypeError, "no implicit conversion of " .. R.num_desc(x) .. " into Array")
    end
    R.check_array = check_array

    local function merge_sort(list, n, after)
        if n < 2 then return list end
        local tmp = {}
        local width = 1
        local src, dst = list, tmp
        while width < n do
            local i = 1
            while i <= n do
                local mid = i + width
                local hi = i + 2 * width
                if mid > n + 1 then mid = n + 1 end
                if hi > n + 1 then hi = n + 1 end
                local a, b, k = i, mid, i
                while a < mid and b < hi do
                    if after(src[a], src[b]) then
                        dst[k] = src[b]
                        b = b + 1
                    else
                        dst[k] = src[a]
                        a = a + 1
                    end
                    k = k + 1
                end
                while a < mid do
                    dst[k] = src[a]
                    a = a + 1
                    k = k + 1
                end
                while b < hi do
                    dst[k] = src[b]
                    b = b + 1
                    k = k + 1
                end
                i = hi
            end
            src, dst = dst, src
            width = width * 2
        end
        if src ~= list then
            for i = 1, n do list[i] = src[i] end
        end
        return list
    end
    R.merge_sort = merge_sort

    local function default_after(n, list)
        local all_num, all_str = true, true
        for i = 1, n do
            local x = list[i]
            if type(x) ~= "number" then all_num = false end
            if not (type(x) == "table" and getmetatable(x) == StringMT) then all_str = false end
            if not all_num and not all_str then break end
        end
        if all_num then return function(a, b) return a > b end end
        if all_str then return function(a, b) return sv(a) > sv(b) end end
        return function(a, b) return R.cmp(a, b) > 0 end
    end
    R.default_after = default_after

    local function sorted(list, n, blk)
        local copy = {}
        for i = 1, n do copy[i] = list[i] end
        local after
        if blk then
            after = function(a, b)
                local c = blk(nil, nil, 2, a, b)
                if c == nil then R.cmp_fail(a, b) end
                return R.cmp_int(c) > 0
            end
        else
            after = default_after(n, copy)
        end
        merge_sort(copy, n, after)
        return copy
    end
    R.sorted = sorted

    local function sorted_by(list, n, blk)
        local keys = {}
        local idx = {}
        for i = 1, n do
            keys[i] = blk(nil, nil, 1, list[i])
            idx[i] = i
        end
        local kafter = default_after(n, keys)
        merge_sort(idx, n, function(a, b) return kafter(keys[a], keys[b]) end)
        local out = {}
        for i = 1, n do out[i] = list[idx[i]] end
        return out
    end
    R.sorted_by = sorted_by

    local in_inspect = {}
    function R.array_inspect(self)
        if in_inspect[self] then return "[...]" end
        in_inspect[self] = true
        local parts = {}
        local ok, err = pcall(function()
            for i = 1, self.n do parts[i] = inspect(self[i]) end
        end)
        in_inspect[self] = nil
        if not ok then error(err, 0) end
        return "[" .. tconcat(parts, ", ") .. "]"
    end

    local function join(self, sep, seen)
        if seen[self] then R.raise(R.ArgumentError, "recursive array join") end
        seen[self] = true
        local parts = {}
        for i = 1, self.n do
            local x = self[i]
            if is_array(x) then
                parts[i] = join(x, sep, seen)
            elseif x == nil then
                parts[i] = ""
            else
                parts[i] = tos(x)
            end
        end
        seen[self] = nil
        return tconcat(parts, sep)
    end
    R.array_join = function(self, sep) return join(self, sep, {}) end

    defs(Array, "new", function(cls, blk, n, size, default)
        if n < 0 or n > 2 then n = argn(n, 0, 2) end
        local a = R.allocate(cls)
        if n >= 1 and is_array(size) then
            for i = 1, size.n do a[i] = size[i] end
            a.n = size.n
            return a
        end
        local count = n >= 1 and to_int(size) or 0
        if count < 0 then R.raise(R.ArgumentError, "negative array size") end
        for i = 1, count do
            if blk then
                a[i] = blk(nil, nil, 1, i - 1)
            else
                a[i] = default
            end
        end
        a.n = count
        return a
    end)
    defs(Array, "[]", function(_, _, n, ...)
        n = n < 0 and -n or n
        return arr({ ... }, n)
    end)
    defm(Array, "initialize", function() return nil end, "private")
    defm(Array, "initialize_copy", function(self, _, _, other)
        for i = 1, self.n do self[i] = nil end
        for i = 1, other.n do self[i] = other[i] end
        self.n = other.n
        return self
    end, "private")
    defm(Array, "inspect", function(self) return str(R.array_inspect(self)) end)
    defm(Array, "to_s", function(self) return str(R.array_inspect(self)) end)
    defm(Array, "to_a", function(self)
        if getmetatable(self) == ArrayMT then return self end
        local out = {}
        for i = 1, self.n do out[i] = self[i] end
        return arr(out, self.n)
    end)
    defm(Array, "entries", Array["#m"].to_a)
    defm(Array, "to_ary", function(self) return self end)
    defm(Array, "length", function(self) return self.n end)
    defm(Array, "size", function(self) return self.n end)
    defm(Array, "empty?", function(self) return self.n == 0 end)
    defm(Array, "frozen?", function(self) return R.is_frozen(self) end)
    defm(Array, "hash", function(self)
        local h = 7
        for i = 1, self.n do h = (h * 31 + (R.hash_of(self[i]) or 0)) % 4294967296 end
        return h
    end)
    defm(Array, "==", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if rawequal(self, other) then return true end
        if not is_array(other) then
            if type(other) == "table" and getmetatable(other) and getmetatable(other).class and R.responds(other, "to_ary", true) then
                return truthy(send1(other, "==", self))
            end
            return false
        end
        if self.n ~= other.n then return false end
        for i = 1, self.n do
            if not eq(self[i], other[i]) then return false end
        end
        return true
    end)
    defm(Array, "eql?", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if not is_array(other) or self.n ~= other.n then return false end
        for i = 1, self.n do
            if not R.eql(self[i], other[i]) then return false end
        end
        return true
    end)
    defm(Array, "<=>", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if not is_array(other) then return nil end
        local len = self.n < other.n and self.n or other.n
        for i = 1, len do
            local c = send1(self[i], "<=>", other[i])
            if c == nil then return nil end
            c = R.cmp_int(c)
            if c ~= 0 then return c end
        end
        if self.n < other.n then return -1 elseif self.n > other.n then return 1 end
        return 0
    end)

    local function aref(self, n, a, b)
        if n == 2 then
            local i, len = R.index_len(to_int(a), to_int(b), self.n)
            if not i then return nil end
            local out = {}
            for k = 1, len do out[k] = self[i + k - 1] end
            return arr(out, len)
        end
        if type(a) == "number" then
            local i = a
            if i < 0 then i = i + self.n end
            if i < 0 or i >= self.n then return nil end
            return self[i + 1]
        end
        if R.is_range(a) then
            local i, len = R.range_len(a, self.n)
            if not i then return nil end
            local out = {}
            for k = 1, len do out[k] = self[i + k - 1] end
            return arr(out, len)
        end
        local i = to_int(a)
        if i < 0 then i = i + self.n end
        if i < 0 or i >= self.n then return nil end
        return self[i + 1]
    end
    R.array_aref = aref

    defm(Array, "[]", function(self, _, n, a, b)
        if n == 1 and type(a) == "number" then
            if a >= 0 then
                if a < self.n then return self[a + 1] end
                return nil
            end
            local i = a + self.n
            if i < 0 then return nil end
            return self[i + 1]
        end
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        return aref(self, n, a, b)
    end)
    defm(Array, "slice", function(self, _, n, a, b)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        return aref(self, n, a, b)
    end)
    defm(Array, "at", function(self, _, n, i)
        if n ~= 1 then n = argn(n, 1, 1) end
        return aref(self, 1, to_int(i))
    end)

    local function splice(self, start, len, values, vn)
        local n = self.n
        if start > n then
            for k = n + 1, start do self[k] = nil end
            n = start
        end
        local tail = {}
        local tn = 0
        for k = start + len + 1, n do
            tn = tn + 1
            tail[tn] = self[k]
        end
        local pos = start
        for k = 1, vn do
            pos = pos + 1
            self[pos] = values[k]
        end
        for k = 1, tn do
            pos = pos + 1
            self[pos] = tail[k]
        end
        for k = pos + 1, n do self[k] = nil end
        self.n = pos
    end
    R.array_splice = splice

    defm(Array, "[]=", function(self, _, n, a, b, c)
        if n < 2 or n > 3 then n = argn(n, 2, 3) end
        if n == 2 and type(a) == "number" then
            local i = a
            if i < 0 then
                i = i + self.n
                if i < 0 then R.raise(R.IndexError, "index " .. int_to_s(a) .. " too small for array; minimum: -" .. int_to_s(self.n)) end
            end
            if i >= self.n then
                for k = self.n + 1, i do self[k] = nil end
                self[i + 1] = b
                self.n = i + 1
            else
                self[i + 1] = b
            end
            return b
        end
        local start, len, value
        if n == 3 then
            start, len, value = to_int(a), to_int(b), c
            if start < 0 then
                if start + self.n < 0 then R.raise(R.IndexError, "index " .. int_to_s(start) .. " too small for array; minimum: -" .. int_to_s(self.n)) end
                start = start + self.n
            end
            if len < 0 then R.raise(R.IndexError, "negative length (" .. int_to_s(len) .. ")") end
        elseif R.is_range(a) then
            local lo, hi, excl = R.range_bounds(a)
            start = lo == nil and 0 or to_int(lo)
            if start < 0 then start = start + self.n end
            if start < 0 then R.raise(R.RangeError, R.inspect(a) .. " out of range") end
            local stop = hi == nil and self.n - 1 or to_int(hi)
            if stop < 0 then stop = stop + self.n end
            if excl and hi ~= nil then stop = stop - 1 end
            len = stop - start + 1
            if len < 0 then len = 0 end
            value = b
        else
            local i = to_int(a)
            return Array["#m"]["[]="](self, nil, 2, i, b)
        end
        if start + len > self.n then len = self.n - start end
        if len < 0 then len = 0 end
        if is_array(value) then
            splice(self, start, len, value, value.n)
        else
            splice(self, start, len, { value }, 1)
        end
        return value
    end)
    defm(Array, "dig", function(self, _, n, i, ...)
        if n < 1 then n = argn(n, 1, nil) end
        local v = aref(self, 1, to_int(i))
        if n == 1 or v == nil then return v end
        return R.send(v, "dig", ...)
    end)
    defm(Array, "fetch", function(self, blk, n, index, default)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local i = to_int(index)
        local k = i < 0 and i + self.n or i
        if k >= 0 and k < self.n then return self[k + 1] end
        if blk then return blk(nil, nil, 1, index) end
        if n == 2 then return default end
        R.raise(R.IndexError, "index " .. int_to_s(i) .. " outside of array bounds: " .. int_to_s(-self.n) .. "..." .. int_to_s(self.n))
    end)
    defm(Array, "values_at", function(self, _, n, ...)
        local out = {}
        local k = 0
        for i = 1, n < 0 and -n or n do
            local idx = select(i, ...)
            if R.is_range(idx) then
                local s, len = R.range_len(idx, self.n)
                if s then
                    for j = 1, len do
                        k = k + 1
                        out[k] = self[s + j - 1]
                    end
                end
            else
                k = k + 1
                out[k] = aref(self, 1, to_int(idx))
            end
        end
        return arr(out, k)
    end)
    local function first_last(first)
        return function(self, _, n, count)
            if n < 0 or n > 1 then n = argn(n, 0, 1) end
            if n == 0 then
                if self.n == 0 then return nil end
                return first and self[1] or self[self.n]
            end
            local c = to_int(count)
            if c < 0 then R.raise(R.ArgumentError, "negative array size") end
            if c > self.n then c = self.n end
            local out = {}
            local from = first and 1 or self.n - c + 1
            for i = 1, c do out[i] = self[from + i - 1] end
            return arr(out, c)
        end
    end
    defm(Array, "first", first_last(true))
    defm(Array, "last", first_last(false))
    local function push(self, _, n, ...)
        local count = n < 0 and -n or n
        local base = self.n
        for i = 1, count do self[base + i] = select(i, ...) end
        self.n = base + count
        return self
    end
    defm(Array, "push", push)
    defm(Array, "append", push)
    defm(Array, "<<", function(self, _, _, x)
        local k = self.n + 1
        self[k] = x
        self.n = k
        return self
    end)
    defm(Array, "pop", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 then
            local k = self.n
            if k == 0 then return nil end
            local v = self[k]
            self[k] = nil
            self.n = k - 1
            return v
        end
        local c = to_int(count)
        if c > self.n then c = self.n end
        local out = {}
        for i = 1, c do out[i] = self[self.n - c + i] end
        for i = self.n - c + 1, self.n do self[i] = nil end
        self.n = self.n - c
        return arr(out, c)
    end)
    defm(Array, "shift", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 then
            if self.n == 0 then return nil end
            local v = self[1]
            local k = self.n
            for i = 1, k - 1 do self[i] = self[i + 1] end
            self[k] = nil
            self.n = k - 1
            return v
        end
        local c = to_int(count)
        if c > self.n then c = self.n end
        local out = {}
        for i = 1, c do out[i] = self[i] end
        local rest = {}
        for i = c + 1, self.n do rest[i - c] = self[i] end
        for i = 1, self.n do self[i] = rest[i] end
        self.n = self.n - c
        return arr(out, c)
    end)
    local function unshift(self, _, n, ...)
        local count = n < 0 and -n or n
        if count == 0 then return self end
        for i = self.n, 1, -1 do self[i + count] = self[i] end
        for i = 1, count do self[i] = select(i, ...) end
        self.n = self.n + count
        return self
    end
    defm(Array, "unshift", unshift)
    defm(Array, "prepend", unshift)
    defm(Array, "insert", function(self, _, n, index, ...)
        if n < 1 then n = argn(n, 1, nil) end
        local i = to_int(index)
        local count = (n < 0 and -n or n) - 1
        if count == 0 then return self end
        if i < 0 then
            i = i + self.n + 1
            if i < 0 then R.raise(R.IndexError, "index " .. int_to_s(to_int(index)) .. " too small for array; minimum: -" .. int_to_s(self.n + 1)) end
        end
        splice(self, i, 0, { ... }, count)
        return self
    end)
    defm(Array, "concat", function(self, _, n, ...)
        local parts = { ... }
        for i = 1, n < 0 and -n or n do
            local other = check_array(parts[i])
            local base = self.n
            local on = other.n
            for k = 1, on do self[base + k] = other[k] end
            self.n = base + on
        end
        return self
    end)
    defm(Array, "+", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        other = check_array(other)
        local out = {}
        for i = 1, self.n do out[i] = self[i] end
        for i = 1, other.n do out[self.n + i] = other[i] end
        return arr(out, self.n + other.n)
    end)
    defm(Array, "*", function(self, _, n, x)
        if n ~= 1 then n = argn(n, 1, 1) end
        if R.is_string(x) then return str(join(self, sv(x), {})) end
        local c = to_int(x)
        if c < 0 then R.raise(R.ArgumentError, "negative argument") end
        local out = {}
        local k = 0
        for _ = 1, c do
            for i = 1, self.n do
                k = k + 1
                out[k] = self[i]
            end
        end
        return arr(out, k)
    end)
    local function key_set(a)
        local set = {}
        for i = 1, a.n do set[R.hkey(a[i])] = true end
        return set
    end
    defm(Array, "-", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        local set = key_set(check_array(other))
        local out = {}
        local k = 0
        for i = 1, self.n do
            local x = self[i]
            if not set[R.hkey(x)] then
                k = k + 1
                out[k] = x
            end
        end
        return arr(out, k)
    end)
    defm(Array, "difference", function(self, _, n, ...)
        local result = self
        for i = 1, n < 0 and -n or n do result = Array["#m"]["-"](result, nil, 1, (select(i, ...))) end
        if result == self then return Array["#m"].to_a(self) end
        return result
    end)
    local function uniq_list(list, n, blk)
        local seen = {}
        local out = {}
        local k = 0
        for i = 1, n do
            local x = list[i]
            local key = R.hkey(blk and blk(nil, nil, 1, x) or x)
            if not seen[key] then
                seen[key] = true
                k = k + 1
                out[k] = x
            end
        end
        return out, k
    end
    defm(Array, "&", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        local set = key_set(check_array(other))
        local out = {}
        local k = 0
        local seen = {}
        for i = 1, self.n do
            local key = R.hkey(self[i])
            if set[key] and not seen[key] then
                seen[key] = true
                k = k + 1
                out[k] = self[i]
            end
        end
        return arr(out, k)
    end)
    defm(Array, "intersection", function(self, _, n, ...)
        local result = self
        for i = 1, n < 0 and -n or n do result = Array["#m"]["&"](result, nil, 1, (select(i, ...))) end
        return result
    end)
    defm(Array, "intersect?", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return Array["#m"]["&"](self, nil, 1, other).n > 0
    end)
    defm(Array, "|", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        other = check_array(other)
        local all = {}
        for i = 1, self.n do all[i] = self[i] end
        for i = 1, other.n do all[self.n + i] = other[i] end
        local out, k = uniq_list(all, self.n + other.n, nil)
        return arr(out, k)
    end)
    defm(Array, "union", function(self, _, n, ...)
        local result = Array["#m"].to_a(self)
        for i = 1, n < 0 and -n or n do result = Array["#m"]["|"](result, nil, 1, (select(i, ...))) end
        if n == 0 then
            local out, k = uniq_list(self, self.n, nil)
            return arr(out, k)
        end
        return result
    end)
    local function replace_contents(self, list, k)
        for i = 1, self.n do self[i] = nil end
        for i = 1, k do self[i] = list[i] end
        self.n = k
    end
    R.array_replace = replace_contents
    defm(Array, "uniq", function(self, blk)
        local out, k = uniq_list(self, self.n, blk)
        return arr(out, k)
    end)
    defm(Array, "uniq!", function(self, blk)
        local out, k = uniq_list(self, self.n, blk)
        if k == self.n then return nil end
        replace_contents(self, out, k)
        return self
    end)
    local function compact(self)
        local out = {}
        local k = 0
        for i = 1, self.n do
            if self[i] ~= nil then
                k = k + 1
                out[k] = self[i]
            end
        end
        return out, k
    end
    defm(Array, "compact", function(self)
        local out, k = compact(self)
        return arr(out, k)
    end)
    defm(Array, "compact!", function(self)
        local out, k = compact(self)
        if k == self.n then return nil end
        replace_contents(self, out, k)
        return self
    end)
    local function flatten(list, n, depth, out, k, seen)
        for i = 1, n do
            local x = list[i]
            if is_array(x) and depth ~= 0 then
                if seen[x] then R.raise(R.ArgumentError, "tried to flatten recursive array") end
                seen[x] = true
                k = flatten(x, x.n, depth - 1, out, k, seen)
                seen[x] = nil
            else
                k = k + 1
                out[k] = x
            end
        end
        return k
    end
    defm(Array, "flatten", function(self, _, n, depth)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local out = {}
        local k = flatten(self, self.n, (n == 1 and depth ~= nil) and to_int(depth) or -1, out, 0, { [self] = true })
        return arr(out, k)
    end)
    defm(Array, "flatten!", function(self, _, n, depth)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local out = {}
        local k = flatten(self, self.n, (n == 1 and depth ~= nil) and to_int(depth) or -1, out, 0, { [self] = true })
        local changed = false
        for i = 1, self.n do if is_array(self[i]) then changed = true end end
        replace_contents(self, out, k)
        return changed and self or nil
    end)
    local function reversed(self)
        local out = {}
        local n = self.n
        for i = 1, n do out[i] = self[n - i + 1] end
        return out, n
    end
    defm(Array, "reverse", function(self)
        local out, n = reversed(self)
        return arr(out, n)
    end)
    defm(Array, "reverse!", function(self)
        local out, n = reversed(self)
        replace_contents(self, out, n)
        return self
    end)
    local function rotated(self, count)
        local n = self.n
        local out = {}
        if n == 0 then return out, 0 end
        local c = count % n
        for i = 1, n do out[i] = self[(i - 1 + c) % n + 1] end
        return out, n
    end
    defm(Array, "rotate", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local out, k = rotated(self, n == 1 and to_int(count) or 1)
        return arr(out, k)
    end)
    defm(Array, "rotate!", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local out, k = rotated(self, n == 1 and to_int(count) or 1)
        replace_contents(self, out, k)
        return self
    end)
    defm(Array, "sort", function(self, blk)
        local out = sorted(self, self.n, blk)
        return arr(out, self.n)
    end)
    defm(Array, "sort!", function(self, blk)
        local out = sorted(self, self.n, blk)
        replace_contents(self, out, self.n)
        return self
    end)
    defm(Array, "sort_by!", function(self, blk)
        if blk == nil then return R.enum_for(self, "sort_by!", 0) end
        local out = sorted_by(self, self.n, blk)
        replace_contents(self, out, self.n)
        return self
    end)
    defm(Array, "each", function(self, blk)
        if blk == nil then return R.enum_for(self, "each", 0) end
        local i = 1
        while i <= self.n do
            blk(nil, nil, 1, self[i])
            i = i + 1
        end
        return self
    end)
    defm(Array, "each_index", function(self, blk)
        if blk == nil then return R.enum_for(self, "each_index", 0) end
        local i = 0
        while i < self.n do
            blk(nil, nil, 1, i)
            i = i + 1
        end
        return self
    end)
    defm(Array, "reverse_each", function(self, blk)
        if blk == nil then return R.enum_for(self, "reverse_each", 0) end
        local i = self.n
        while i >= 1 do
            if i <= self.n then blk(nil, nil, 1, self[i]) end
            i = i - 1
        end
        return self
    end)
    defm(Array, "each_with_index", function(self, blk)
        if blk == nil then return R.enum_for(self, "each_with_index", 0) end
        local i = 1
        while i <= self.n do
            blk(nil, nil, 2, self[i], i - 1)
            i = i + 1
        end
        return self
    end)
    local function map(self, blk)
        local out = {}
        local n = self.n
        for i = 1, n do out[i] = blk(nil, nil, 1, self[i]) end
        return out, n
    end
    defm(Array, "map", function(self, blk)
        if blk == nil then return R.enum_for(self, "map", 0) end
        local out, n = map(self, blk)
        return arr(out, n)
    end)
    defm(Array, "collect", Array["#m"].map)
    defm(Array, "map!", function(self, blk)
        if blk == nil then return R.enum_for(self, "map!", 0) end
        for i = 1, self.n do self[i] = blk(nil, nil, 1, self[i]) end
        return self
    end)
    defm(Array, "collect!", Array["#m"]["map!"])
    local function filter(self, blk, keep)
        local out = {}
        local k = 0
        for i = 1, self.n do
            local x = self[i]
            if truthy(blk(nil, nil, 1, x)) == keep then
                k = k + 1
                out[k] = x
            end
        end
        return out, k
    end
    local function filter_method(name, keep, bang)
        defm(Array, name, function(self, blk)
            if blk == nil then return R.enum_for(self, name, 0) end
            local out, k = filter(self, blk, keep)
            if not bang then return arr(out, k) end
            if k == self.n then return bang == "nil" and nil or self end
            replace_contents(self, out, k)
            return self
        end)
    end
    filter_method("select", true, false)
    filter_method("filter", true, false)
    filter_method("reject", false, false)
    filter_method("select!", true, "nil")
    filter_method("filter!", true, "nil")
    filter_method("reject!", false, "nil")
    filter_method("keep_if", true, "self")
    filter_method("delete_if", false, "self")
    defm(Array, "delete", function(self, blk, n, value)
        if n ~= 1 then n = argn(n, 1, 1) end
        local out = {}
        local k = 0
        local found = nil
        local any = false
        for i = 1, self.n do
            local x = self[i]
            if eq(x, value) then
                found = x
                any = true
            else
                k = k + 1
                out[k] = x
            end
        end
        if not any then
            if blk then return blk(nil, nil, 1, value) end
            return nil
        end
        replace_contents(self, out, k)
        return found
    end)
    defm(Array, "delete_at", function(self, _, n, index)
        if n ~= 1 then n = argn(n, 1, 1) end
        local i = to_int(index)
        if i < 0 then i = i + self.n end
        if i < 0 or i >= self.n then return nil end
        local v = self[i + 1]
        splice(self, i, 1, {}, 0)
        return v
    end)
    defm(Array, "slice!", function(self, _, n, a, b)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local result = aref(self, n, a, b)
        if result == nil then return nil end
        if n == 1 and not R.is_range(a) then
            local i = to_int(a)
            if i < 0 then i = i + self.n end
            splice(self, i, 1, {}, 0)
            return result
        end
        local start, len
        if n == 2 then
            start, len = R.index_len(to_int(a), to_int(b), self.n)
        else
            start, len = R.range_len(a, self.n)
        end
        splice(self, start - 1, len, {}, 0)
        return result
    end)
    defm(Array, "clear", function(self)
        replace_contents(self, {}, 0)
        return self
    end)
    defm(Array, "replace", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        other = check_array(other)
        local copy = {}
        for i = 1, other.n do copy[i] = other[i] end
        replace_contents(self, copy, other.n)
        return self
    end)
    defm(Array, "fill", function(self, blk, n, ...)
        local args = { ... }
        local count = n < 0 and -n or n
        local value
        local ai = 1
        if not blk then
            value = args[1]
            ai = 2
        end
        local start, len = 0, self.n
        local a, b = args[ai], args[ai + 1]
        if count >= ai and a ~= nil then
            if R.is_range(a) then
                start, len = R.range_len(a, self.n)
                start = start - 1
            else
                start = to_int(a)
                if start < 0 then start = start + self.n end
                if start < 0 then start = 0 end
                len = (count >= ai + 1 and b ~= nil) and to_int(b) or self.n - start
            end
        end
        for i = start + 1, start + len do
            if blk then self[i] = blk(nil, nil, 1, i - 1) else self[i] = value end
        end
        if start + len > self.n then self.n = start + len end
        return self
    end)
    defm(Array, "include?", function(self, _, n, x)
        if n ~= 1 then n = argn(n, 1, 1) end
        for i = 1, self.n do
            if eq(self[i], x) then return true end
        end
        return false
    end)
    defm(Array, "member?", Array["#m"]["include?"])
    local function find_index(self, blk, n, value)
        if n == 0 and blk == nil then return R.enum_for(self, "index", 0) end
        for i = 1, self.n do
            if n >= 1 then
                if eq(self[i], value) then return i - 1 end
            elseif truthy(blk(nil, nil, 1, self[i])) then
                return i - 1
            end
        end
        return nil
    end
    defm(Array, "index", find_index)
    defm(Array, "find_index", find_index)
    defm(Array, "rindex", function(self, blk, n, value)
        for i = self.n, 1, -1 do
            if n >= 1 then
                if eq(self[i], value) then return i - 1 end
            elseif blk and truthy(blk(nil, nil, 1, self[i])) then
                return i - 1
            end
        end
        return nil
    end)
    defm(Array, "join", function(self, _, n, sep)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local s = ""
        if sep ~= nil then
            s = R.s_of(sep)
        elseif R.G["$,"] ~= nil then
            s = R.s_of(R.G["$,"])
        end
        return str(join(self, s, {}))
    end)
    defm(Array, "assoc", function(self, _, n, key)
        if n ~= 1 then n = argn(n, 1, 1) end
        for i = 1, self.n do
            local x = self[i]
            if is_array(x) and x.n > 0 and eq(x[1], key) then return x end
        end
        return nil
    end)
    defm(Array, "rassoc", function(self, _, n, value)
        if n ~= 1 then n = argn(n, 1, 1) end
        for i = 1, self.n do
            local x = self[i]
            if is_array(x) and x.n > 1 and eq(x[2], value) then return x end
        end
        return nil
    end)
    defm(Array, "transpose", function(self)
        if self.n == 0 then return arr({}, 0) end
        local width = check_array(self[1]).n
        local out = {}
        for j = 1, width do out[j] = arr({}, 0) end
        for i = 1, self.n do
            local row = check_array(self[i])
            if row.n ~= width then
                R.raise(R.IndexError, "element size differs (" .. int_to_s(row.n) .. " should be " .. int_to_s(width) .. ")")
            end
            for j = 1, width do
                out[j][i] = row[j]
                out[j].n = i
            end
        end
        return arr(out, width)
    end)
    defm(Array, "product", function(self, blk, n, ...)
        local lists = { self }
        for i = 1, n < 0 and -n or n do lists[#lists + 1] = check_array((select(i, ...))) end
        local out = {}
        local k = 0
        local current = {}
        local function rec(depth)
            if depth > #lists then
                local tuple = {}
                for i = 1, #lists do tuple[i] = current[i] end
                k = k + 1
                out[k] = arr(tuple, #lists)
                return
            end
            local list = lists[depth]
            for i = 1, list.n do
                current[depth] = list[i]
                rec(depth + 1)
            end
        end
        rec(1)
        if blk then
            for i = 1, k do blk(nil, nil, 1, out[i]) end
            return self
        end
        return arr(out, k)
    end)
    local function combos(self, size, repeat_ok)
        local out = {}
        local k = 0
        local current = {}
        local function rec(start, depth)
            if depth > size then
                local tuple = {}
                for i = 1, size do tuple[i] = current[i] end
                k = k + 1
                out[k] = arr(tuple, size)
                return
            end
            for i = start, self.n do
                current[depth] = self[i]
                rec(repeat_ok and i or i + 1, depth + 1)
            end
        end
        if size >= 0 then rec(1, 1) end
        return out, k
    end
    local function each_or_list(self, blk, name, out, k)
        if blk then
            for i = 1, k do blk(nil, nil, 1, out[i]) end
            return self
        end
        return R.enum_from_list(self, name, out, k)
    end
    defm(Array, "combination", function(self, blk, n, size)
        if n ~= 1 then n = argn(n, 1, 1) end
        local out, k = combos(self, to_int(size), false)
        return each_or_list(self, blk, "combination", out, k)
    end)
    defm(Array, "repeated_combination", function(self, blk, n, size)
        if n ~= 1 then n = argn(n, 1, 1) end
        local out, k = combos(self, to_int(size), true)
        return each_or_list(self, blk, "repeated_combination", out, k)
    end)
    local function perms(self, size, repeat_ok)
        local out = {}
        local k = 0
        local used = {}
        local current = {}
        local function rec(depth)
            if depth > size then
                local tuple = {}
                for i = 1, size do tuple[i] = current[i] end
                k = k + 1
                out[k] = arr(tuple, size)
                return
            end
            for i = 1, self.n do
                if repeat_ok or not used[i] then
                    used[i] = true
                    current[depth] = self[i]
                    rec(depth + 1)
                    used[i] = nil
                end
            end
        end
        if size >= 0 and size <= self.n or repeat_ok then rec(1) end
        return out, k
    end
    defm(Array, "permutation", function(self, blk, n, size)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local out, k = perms(self, n == 1 and to_int(size) or self.n, false)
        return each_or_list(self, blk, "permutation", out, k)
    end)
    defm(Array, "repeated_permutation", function(self, blk, n, size)
        if n ~= 1 then n = argn(n, 1, 1) end
        local out, k = perms(self, to_int(size), true)
        return each_or_list(self, blk, "repeated_permutation", out, k)
    end)
    defm(Array, "sample", function(self, _, n, ...)
        local count, kw = R.kwsplit(n, ...)
        local rnd = R.lua_random
        if kw ~= nil then
            local g = R.hash_get_none(kw, "random")
            if g ~= R.NONE then rnd = function() return R.to_lua_number(R.send(g, "rand")) end end
        end
        if count == 0 then
            if self.n == 0 then return nil end
            return self[floor(rnd() * self.n) + 1]
        end
        local c = to_int((...))
        local copy = {}
        for i = 1, self.n do copy[i] = self[i] end
        for i = self.n, 2, -1 do
            local j = floor(rnd() * i) + 1
            copy[i], copy[j] = copy[j], copy[i]
        end
        local out = {}
        for i = 1, c < self.n and c or self.n do out[i] = copy[i] end
        return arr(out, #out)
    end)
    local function shuffled(self, rnd)
        local copy = {}
        for i = 1, self.n do copy[i] = self[i] end
        for i = self.n, 2, -1 do
            local j = floor(rnd() * i) + 1
            copy[i], copy[j] = copy[j], copy[i]
        end
        return copy
    end
    local function random_of(n, ...)
        local _, kw = R.kwsplit(n, ...)
        if kw ~= nil then
            local g = R.hash_get_none(kw, "random")
            if g ~= R.NONE then
                return function()
                    local v = R.send(g, "rand")
                    return R.to_lua_number(v)
                end
            end
        end
        return R.lua_random
    end
    defm(Array, "shuffle", function(self, _, n, ...)
        return arr(shuffled(self, random_of(n, ...)), self.n)
    end)
    defm(Array, "shuffle!", function(self, _, n, ...)
        replace_contents(self, shuffled(self, random_of(n, ...)), self.n)
        return self
    end)
    defm(Array, "bsearch", function(self, blk)
        if blk == nil then return R.enum_for(self, "bsearch", 0) end
        local lo, hi = 1, self.n
        local found = nil
        while lo <= hi do
            local mid = floor((lo + hi) / 2)
            local r = blk(nil, nil, 1, self[mid])
            if r == true then
                found = self[mid]
                hi = mid - 1
            elseif r == false or r == nil then
                lo = mid + 1
            else
                local c = R.cmp_int(r)
                if c == 0 then return self[mid] end
                if c < 0 then hi = mid - 1 else lo = mid + 1 end
            end
        end
        return found
    end)
    defm(Array, "pack", function(self, _, n, fmt)
        if n ~= 1 then n = argn(n, 1, 1) end
        local f = R.s_of(fmt)
        local out = {}
        if f == "U*" then
            for i = 1, self.n do out[i] = utf8.char(to_int(self[i])) end
        elseif f == "C*" or f == "c*" then
            for i = 1, self.n do out[i] = string.char(to_int(self[i]) % 256) end
        else
            R.raise(R.NotImplementedError, "pack is not supported for " .. f)
        end
        return str(tconcat(out))
    end)
    defm(Array, "sum", function(self, blk, n, init)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local acc = n == 1 and init or 0
        local floaty = R.is_float(acc)
        local total, comp = 0, 0
        local all_num = type(acc) == "number" or floaty
        if all_num then
            total = R.to_lua_number(acc)
            for i = 1, self.n do
                local x = self[i]
                if blk then x = blk(nil, nil, 1, x) end
                if type(x) == "number" and not floaty and type(total) == "number" and total + x < 9007199254740992 and total + x > -9007199254740992 then
                    total = total + x
                elseif (type(x) == "number" or R.is_big(x)) and not floaty then
                    total = R.add(total, x)
                elseif type(x) == "number" then
                    local t = total + x
                    if math.abs(total) >= math.abs(x) then comp = comp + ((total - t) + x) else comp = comp + ((x - t) + total) end
                    total = t
                elseif type(x) == "table" and getmetatable(x) == FloatMT then
                    if not floaty and R.is_big(total) then total = R.big_to_float(total) end
                    floaty = true
                    local v = x[1]
                    local t = total + v
                    if math.abs(total) >= math.abs(v) then comp = comp + ((total - t) + v) else comp = comp + ((v - t) + total) end
                    total = t
                else
                    all_num = false
                    acc = floaty and R.float(total + comp) or total + comp
                    for j = i, self.n do
                        local y = self[j]
                        if blk and j > i then y = blk(nil, nil, 1, y) elseif j == i then y = x end
                        acc = send1(acc, "+", y)
                    end
                    return acc
                end
            end
            if floaty then return R.float(total + comp) end
            return total + comp
        end
        for i = 1, self.n do
            local x = self[i]
            if blk then x = blk(nil, nil, 1, x) end
            acc = send1(acc, "+", x)
        end
        return acc
    end)
    local function minmax_list(self, blk, sign)
        local best = nil
        local found = false
        for i = 1, self.n do
            local x = self[i]
            if not found then
                best = x
                found = true
            else
                local c
                if blk then
                    c = R.cmp_int(blk(nil, nil, 2, x, best))
                elseif type(x) == "number" and type(best) == "number" then
                    c = x < best and -1 or (x > best and 1 or 0)
                else
                    c = R.cmp(x, best)
                end
                if c * sign < 0 then best = x end
            end
        end
        return best
    end
    local function min_max(sign, name)
        return function(self, blk, n, count)
            if n < 0 or n > 1 then n = argn(n, 0, 1) end
            if n == 1 then
                local list
                if blk then
                    list = sorted(self, self.n, blk)
                else
                    list = sorted(self, self.n, nil)
                end
                local c = to_int(count)
                local out = {}
                for i = 1, c < self.n and c or self.n do out[i] = sign > 0 and list[i] or list[self.n - i + 1] end
                return arr(out, #out)
            end
            return minmax_list(self, blk, sign)
        end
    end
    defm(Array, "min", min_max(1, "min"))
    defm(Array, "max", min_max(-1, "max"))
    defm(Array, "minmax", function(self, blk)
        return arr({ minmax_list(self, blk, 1), minmax_list(self, blk, -1) }, 2)
    end)
    defm(Array, "take", function(self, _, n, count)
        if n ~= 1 then n = argn(n, 1, 1) end
        local c = to_int(count)
        if c < 0 then R.raise(R.ArgumentError, "attempt to take negative size") end
        local out = {}
        for i = 1, c < self.n and c or self.n do out[i] = self[i] end
        return arr(out, #out)
    end)
    defm(Array, "drop", function(self, _, n, count)
        if n ~= 1 then n = argn(n, 1, 1) end
        local c = to_int(count)
        if c < 0 then R.raise(R.ArgumentError, "attempt to drop negative size") end
        local out = {}
        for i = c + 1, self.n do out[i - c] = self[i] end
        return arr(out, self.n > c and self.n - c or 0)
    end)
    defm(Array, "cycle", function(self, blk, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if blk == nil then return R.enum_for(self, "cycle", n, count) end
        if n == 1 and count ~= nil then
            for _ = 1, to_int(count) do
                for i = 1, self.n do blk(nil, nil, 1, self[i]) end
            end
            return nil
        end
        if self.n == 0 then return nil end
        while true do
            for i = 1, self.n do blk(nil, nil, 1, self[i]) end
        end
    end)
    defm(Array, "to_h", function(self, blk)
        local h = R.hash_new()
        for i = 1, self.n do
            local pair = self[i]
            if blk then pair = blk(nil, nil, 1, pair) end
            if not is_array(pair) then
                R.raise(R.TypeError, "wrong element type " .. module_name(real_class(pair)) .. " at " .. int_to_s(i - 1) .. " (expected array)")
            end
            if pair.n ~= 2 then
                R.raise(R.ArgumentError, "wrong array length at " .. int_to_s(i - 1) .. " (expected 2, was " .. int_to_s(pair.n) .. ")")
            end
            R.hash_set(h, pair[1], pair[2])
        end
        return h
    end)
    defm(Array, "count", function(self, blk, n, value)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 and blk == nil then return self.n end
        local c = 0
        for i = 1, self.n do
            if n == 1 then
                if eq(self[i], value) then c = c + 1 end
            elseif truthy(blk(nil, nil, 1, self[i])) then
                c = c + 1
            end
        end
        return c
    end)
    defm(Array, "none?", function(self, blk, n, pattern)
        for i = 1, self.n do
            local x = self[i]
            local hit
            if n == 1 then hit = R.eqq(pattern, x) elseif blk then hit = truthy(blk(nil, nil, 1, x)) else hit = truthy(x) end
            if hit then return false end
        end
        return true
    end)
    defm(Array, "any?", function(self, blk, n, pattern)
        for i = 1, self.n do
            local x = self[i]
            local hit
            if n == 1 then hit = R.eqq(pattern, x) elseif blk then hit = truthy(blk(nil, nil, 1, x)) else hit = truthy(x) end
            if hit then return true end
        end
        return false
    end)
    defm(Array, "all?", function(self, blk, n, pattern)
        for i = 1, self.n do
            local x = self[i]
            local hit
            if n == 1 then hit = R.eqq(pattern, x) elseif blk then hit = truthy(blk(nil, nil, 1, x)) else hit = truthy(x) end
            if not hit then return false end
        end
        return true
    end)
    defm(Array, "freeze", function(self) return R.freeze(self) end)

    R.huge = huge
    R.tunpack = tunpack
    R.next = next
end
