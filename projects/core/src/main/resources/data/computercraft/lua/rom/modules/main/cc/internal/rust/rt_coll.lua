-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Collections for Rust programs: Vec, slices, iterators over them, HashMap and BTreeMap, the sets, VecDeque and
BinaryHeap. HashMap keeps insertion order (Rust promises no order at all), BTreeMap keeps keys sorted.

@local
]]

return function(rt, priv)
    local floor = math.floor
    local type, pairs, tostring = type, pairs, tostring
    local sort, concat = table.sort, table.concat
    local panic, istr = priv.panic, priv.istr

    local function base(s)
        local t = s.t
        if t then return t, s.o, s.n end
        return s, 0, s.n
    end
    priv.base = base

    local function oob(n, i)
        panic("index out of bounds: the len is " .. istr(n) .. " but the index is " .. istr(i))
    end

    local function veciter(v) return { v = v, i = 0, j = v.n } end

    function rt.view(v)
        if v.t then return v end
        return { t = v, o = 0, n = v.n }
    end

    function rt.vidx(v, i)
        local n = v.n
        if i >= n or i < 0 then oob(n, i) end
        return i + 1
    end

    function rt.sidx(s, i)
        local n = s.n
        if i >= n or i < 0 then oob(n, i) end
        return (s.o or 0) + i + 1
    end

    function rt.subslice(s, before, after)
        local t, o, n = base(s)
        return { t = t, o = o + before, n = n - before - after }
    end

    function rt.vrepeat(value, count)
        local v = { n = count }
        for i = 1, count do v[i] = value end
        return v
    end

    function rt.vrepeat_clone(value, count, clone)
        local v = { n = count }
        for i = 1, count - 1 do v[i] = clone(value) end
        if count > 0 then v[count] = value end
        return v
    end

    function rt.vclone(s, clone)
        local t, o, n = base(s)
        local v = { n = n }
        for i = 1, n do v[i] = clone(t[o + i]) end
        return v
    end

    function rt.vfill_with(len, make)
        local v = { n = len }
        for i = 1, len do v[i] = make() end
        return v
    end

    local function range_bounds(r, len)
        local a = r.start or 0
        local b = r["end"]
        if b == nil then
            b = len
        elseif r.exhausted ~= nil or r.inclusive then
            b = b + 1
        end
        if r.start ~= nil and r["end"] == nil and a > len then
            panic("range start index " .. istr(a) .. " out of range for slice of length " .. istr(len))
        end
        if a > b then panic("slice index starts at " .. istr(a) .. " but ends at " .. istr(b)) end
        if b > len then panic("range end index " .. istr(b) .. " out of range for slice of length " .. istr(len)) end
        return a, b
    end
    priv.range_bounds = range_bounds

    function rt.range_bounds(r, len)
        local a, b = range_bounds(r, len)
        return { a, b }
    end

    function rt.vec_new() return { n = 0 } end

    function rt.vec_push(v, x)
        local n = v.n + 1
        v[n] = x
        v.n = n
    end

    function rt.vec_pop(v, boxed)
        local n = v.n
        if n == 0 then return nil end
        local x = v[n]
        v[n] = nil
        v.n = n - 1
        if boxed then return { x } end
        return x
    end

    function rt.vec_insert(v, i, x)
        local n = v.n
        if i > n then panic(("insertion index (is %s) should be <= len (is %s)"):format(istr(i), istr(n))) end
        for j = n, i + 1, -1 do v[j + 1] = v[j] end
        v[i + 1] = x
        v.n = n + 1
    end

    function rt.vec_remove(v, i)
        local n = v.n
        if i >= n then panic(("removal index (is %s) should be < len (is %s)"):format(istr(i), istr(n))) end
        local x = v[i + 1]
        for j = i + 1, n - 1 do v[j] = v[j + 1] end
        v[n] = nil
        v.n = n - 1
        return x
    end

    function rt.vec_swap_remove(v, i)
        local n = v.n
        if i >= n then panic(("swap_remove index (is %s) should be < len (is %s)"):format(istr(i), istr(n))) end
        local x = v[i + 1]
        v[i + 1] = v[n]
        v[n] = nil
        v.n = n - 1
        return x
    end

    function rt.vec_truncate(v, len)
        local n = v.n
        if len >= n then return end
        for j = len + 1, n do v[j] = nil end
        v.n = len
    end

    function rt.vec_clear(v) rt.vec_truncate(v, 0) end

    function rt.vec_as_slice(v) return { t = v, o = 0, n = v.n } end

    function rt.vec_append(v, other)
        local n = v.n
        for i = 1, other.n do
            v[n + i] = other[i]
            other[i] = nil
        end
        v.n = n + other.n
        other.n = 0
    end

    function rt.vec_split_off(v, at)
        local n = v.n
        if at > n then panic(("`at` split index (is %s) should be <= len (is %s)"):format(istr(at), istr(n))) end
        local out = { n = n - at }
        for i = at + 1, n do
            out[i - at] = v[i]
            v[i] = nil
        end
        v.n = at
        return out
    end

    function rt.vec_drain(v, r)
        local n = v.n
        local a, b = range_bounds(r, n)
        local out = { n = b - a }
        for i = a + 1, b do out[i - a] = v[i] end
        local gap = b - a
        for i = b + 1, n do v[i - gap] = v[i] end
        for i = n - gap + 1, n do v[i] = nil end
        v.n = n - gap
        return veciter(out)
    end

    local function retain(v, keep)
        local n, w = v.n, 0
        for r = 1, n do
            if keep(r) then
                w = w + 1
                v[w] = v[r]
            end
        end
        for j = w + 1, n do v[j] = nil end
        v.n = w
    end

    function rt.vec_retain(v, f)
        retain(v, function(r) return f(v[r]) end)
    end

    function rt.vec_retain_mut(v, f, is_table)
        retain(v, function(r)
            if is_table then return f(v[r]) end
            return f({ v, r })
        end)
    end

    function rt.vec_dedup_by(v, f, is_table)
        local n = v.n
        if n <= 1 then return end
        local w = 1
        for r = 2, n do
            local a, b
            if is_table then a, b = v[r], v[w] else a, b = { v, r }, { v, w } end
            if not f(a, b) then
                w = w + 1
                v[w] = v[r]
            end
        end
        for j = w + 1, n do v[j] = nil end
        v.n = w
    end

    function rt.vec_into_iter(v)
        local t, o, n = base(v)
        if o == 0 and t == v then return veciter(v) end
        local copy = { n = n }
        for i = 1, n do copy[i] = t[o + i] end
        return veciter(copy)
    end

    function rt.veciter_next(it, boxed)
        local i = it.i
        if i >= it.j then return nil end
        it.i = i + 1
        local x = it.v[i + 1]
        if boxed then return { x } end
        return x
    end

    function rt.veciter_as_str(it)
        local v, parts = it.v, {}
        for k = it.i + 1, it.j do parts[#parts + 1] = tostring(v[k]) end
        return concat(parts)
    end

    function rt.veciter_next_back(it, boxed)
        local j = it.j
        if j <= it.i then return nil end
        it.j = j - 1
        local x = it.v[j]
        if boxed then return { x } end
        return x
    end

    function rt.slice_len(s) return s.n end
    function rt.slice_iter(s) return { s = s, i = 0, j = s.n } end
    rt.slice_iter_mut = rt.slice_iter

    function rt.slice_iter_next(it, boxed)
        local i = it.i
        if i >= it.j then return nil end
        it.i = i + 1
        local t, o = base(it.s)
        local x = t[o + i + 1]
        if boxed then return { x } end
        return x
    end

    function rt.slice_iter_next_back(it, boxed)
        local j = it.j
        if j <= it.i then return nil end
        it.j = j - 1
        local t, o = base(it.s)
        local x = t[o + j]
        if boxed then return { x } end
        return x
    end

    function rt.slice_iter_mut_next(it, is_table)
        local i = it.i
        if i >= it.j then return nil end
        it.i = i + 1
        local t, o = base(it.s)
        if is_table then return t[o + i + 1] end
        return { t, o + i + 1 }
    end

    function rt.slice_iter_mut_next_back(it, is_table)
        local j = it.j
        if j <= it.i then return nil end
        it.j = j - 1
        local t, o = base(it.s)
        if is_table then return t[o + j] end
        return { t, o + j }
    end

    function rt.slice_index(s, i)
        local t, o, n = base(s)
        if i >= n or i < 0 then oob(n, i) end
        return t[o + i + 1]
    end

    function rt.slice_index_mut(s, i, is_table)
        local t, o, n = base(s)
        if i >= n or i < 0 then oob(n, i) end
        if is_table then return t[o + i + 1] end
        return { t, o + i + 1 }
    end

    function rt.slice_index_range(s, r)
        local t, o, n = base(s)
        local a, b = range_bounds(r, n)
        return { t = t, o = o + a, n = b - a }
    end

    function rt.slice_range(s, r)
        local t, o, n = base(s)
        local a = r.start or 0
        local b = r["end"]
        if b == nil then b = n elseif r.exhausted ~= nil or r.inclusive then b = b + 1 end
        if a > b or b > n then return nil end
        return { t = t, o = o + a, n = b - a }
    end

    function rt.slice_swap(s, a, b)
        local t, o, n = base(s)
        if a >= n then oob(n, a) end
        if b >= n then oob(n, b) end
        t[o + a + 1], t[o + b + 1] = t[o + b + 1], t[o + a + 1]
    end

    function rt.slice_reverse(s)
        local t, o, n = base(s)
        local i, j = o + 1, o + n
        while i < j do
            t[i], t[j] = t[j], t[i]
            i, j = i + 1, j - 1
        end
    end

    local function merge_sort(t, lo, hi, cmp, tmp)
        if hi - lo < 12 then
            for i = lo + 1, hi do
                local x = t[i]
                local j = i - 1
                while j >= lo and cmp(x, t[j]) < 0 do
                    t[j + 1] = t[j]
                    j = j - 1
                end
                t[j + 1] = x
            end
            return
        end
        local mid = floor((lo + hi) / 2)
        merge_sort(t, lo, mid, cmp, tmp)
        merge_sort(t, mid + 1, hi, cmp, tmp)
        if cmp(t[mid + 1], t[mid]) >= 0 then return end
        for i = lo, mid do tmp[i] = t[i] end
        local i, j, k = lo, mid + 1, lo
        while i <= mid and j <= hi do
            if cmp(t[j], tmp[i]) < 0 then
                t[k] = t[j]
                j = j + 1
            else
                t[k] = tmp[i]
                i = i + 1
            end
            k = k + 1
        end
        while i <= mid do
            t[k] = tmp[i]
            i, k = i + 1, k + 1
        end
    end

    function rt.slice_sort_by(s, cmp)
        local t, o, n = base(s)
        if n > 1 then merge_sort(t, o + 1, o + n, cmp, {}) end
    end

    function rt.slice_fill(s, value, clone)
        local t, o, n = base(s)
        for i = 1, n - 1 do t[o + i] = clone(value) end
        if n > 0 then t[o + n] = value end
    end

    function rt.slice_split_at(s, mid)
        local t, o, n = base(s)
        if mid > n then panic("mid > len") end
        return { { t = t, o = o, n = mid }, { t = t, o = o + mid, n = n - mid } }
    end

    local function views(s, size, step, from_end, exact)
        local t, o, n = base(s)
        local out, count = {}, 0
        if from_end then
            local stop = n
            while stop > 0 do
                local start = stop - size
                if start < 0 then
                    if exact then break end
                    start = 0
                end
                count = count + 1
                out[count] = { t = t, o = o + start, n = stop - start }
                stop = start
            end
        else
            local start = 0
            while start < n do
                local len = size
                if start + len > n then
                    if exact or step ~= size then break end
                    len = n - start
                end
                count = count + 1
                out[count] = { t = t, o = o + start, n = len }
                start = start + step
            end
        end
        out.n = count
        return veciter(out)
    end

    function rt.slice_windows(s, size)
        if size == 0 then panic("window size must be non-zero") end
        return views(s, size, 1, false, true)
    end

    function rt.slice_chunks(s, size)
        if size == 0 then panic("chunk size must be non-zero") end
        return views(s, size, size, false, false)
    end

    function rt.slice_chunks_exact(s, size)
        if size == 0 then panic("chunk size must be non-zero") end
        return views(s, size, size, false, true)
    end

    function rt.slice_rchunks(s, size)
        if size == 0 then panic("chunk size must be non-zero") end
        return views(s, size, size, true, false)
    end

    local function key_order(a, b)
        local ta, tb = type(a), type(b)
        if ta ~= tb then return ta < tb end
        return a < b
    end

    local function serialize(v, out)
        local t = type(v)
        if t == "string" then
            out[#out + 1] = "s" .. #v .. ":" .. v
        elseif t == "number" then
            out[#out + 1] = "n" .. istr(v) .. ";"
        elseif t == "boolean" then
            out[#out + 1] = v and "T" or "F"
        elseif t == "table" then
            local keys = {}
            for k in pairs(v) do keys[#keys + 1] = k end
            sort(keys, key_order)
            out[#out + 1] = "{"
            for i = 1, #keys do
                serialize(keys[i], out)
                serialize(v[keys[i]], out)
            end
            out[#out + 1] = "}"
        else
            out[#out + 1] = "N"
        end
    end

    function rt.serialize_key(v)
        if type(v) ~= "table" then return v end
        local out = {}
        serialize(v, out)
        return concat(out)
    end

    local function map_new(kf, cmp) return { idx = {}, list = {}, n = 0, dead = 0, kf = kf, cmp = cmp } end
    rt.map_new = map_new
    rt.set_new = map_new

    local function lookup(m, k)
        local kf = m.kf
        return m.idx[kf and kf(k) or k]
    end

    local function position(m, k)
        local list, cmp = m.list, m.cmp
        local lo, hi = 1, #list + 1
        while lo < hi do
            local mid = floor((lo + hi) / 2)
            if cmp(list[mid][1], k) < 0 then lo = mid + 1 else hi = mid end
        end
        return lo
    end

    local function compact(m)
        local list, out = m.list, {}
        for i = 1, #list do
            if not list[i].dead then out[#out + 1] = list[i] end
        end
        m.list, m.dead = out, 0
    end

    local function add(m, k, v)
        local e = { k, v }
        local kf = m.kf
        m.idx[kf and kf(k) or k] = e
        if m.cmp then
            table.insert(m.list, position(m, k), e)
        else
            m.list[#m.list + 1] = e
        end
        m.n = m.n + 1
        return e
    end

    local function drop_entry(m, e)
        local kf = m.kf
        m.idx[kf and kf(e[1]) or e[1]] = nil
        m.n = m.n - 1
        if m.cmp then
            local list = m.list
            for i = position(m, e[1]), #list do
                if list[i] == e then
                    table.remove(list, i)
                    break
                end
            end
        else
            e.dead = true
            m.dead = m.dead + 1
            if m.dead > 16 and m.dead > m.n then compact(m) end
        end
    end

    local function entries(m)
        local list, out, n = m.list, {}, 0
        for i = 1, #list do
            local e = list[i]
            if not e.dead then
                n = n + 1
                out[n] = e
            end
        end
        return out, n
    end

    local function opt(x, boxed)
        if boxed then return { x } end
        return x
    end

    function rt.map_len(m) return m.n end
    rt.set_len = rt.map_len

    function rt.map_insert(m, k, v, boxed)
        local e = lookup(m, k)
        if e then
            local old = e[2]
            e[2] = v
            return opt(old, boxed)
        end
        add(m, k, v)
        return nil
    end

    function rt.map_insert_back(m, k, v)
        local e = lookup(m, k)
        if e then
            local old = e[2]
            e[2] = v
            return old
        end
        add(m, k, v)
        return nil
    end

    function rt.map_insert_get_mut(m, k, v, is_table)
        local e = lookup(m, k)
        if e then e[2] = v else e = add(m, k, v) end
        if is_table then return e[2] end
        return { e, 2 }
    end

    function rt.map_get(m, k, boxed)
        local e = lookup(m, k)
        if not e then return nil end
        return opt(e[2], boxed)
    end

    function rt.map_get_mut(m, k, is_table)
        local e = lookup(m, k)
        if not e then return nil end
        if is_table then return e[2] end
        return { e, 2 }
    end

    function rt.map_get_key_value(m, k)
        local e = lookup(m, k)
        if not e then return nil end
        return { e[1], e[2] }
    end

    function rt.map_contains_key(m, k) return lookup(m, k) ~= nil end

    function rt.map_remove(m, k, boxed)
        local e = lookup(m, k)
        if not e then return nil end
        drop_entry(m, e)
        return opt(e[2], boxed)
    end

    function rt.map_remove_entry(m, k)
        local e = lookup(m, k)
        if not e then return nil end
        drop_entry(m, e)
        return { e[1], e[2] }
    end

    function rt.map_clear(m)
        m.idx, m.list, m.n, m.dead = {}, {}, 0, 0
    end
    rt.set_clear = rt.map_clear

    function rt.map_index(m, k)
        local e = lookup(m, k)
        if not e then panic("key not found in map") end
        return e[2]
    end

    local function map_vec(m, f)
        local es, n = entries(m)
        local v = { n = n }
        for i = 1, n do v[i] = f(es[i]) end
        return v
    end

    function rt.map_iter(m) return veciter(map_vec(m, function(e) return { e[1], e[2] } end)) end
    rt.map_into_iter = rt.map_iter

    function rt.map_iter_mut(m, is_table)
        return veciter(map_vec(m, function(e)
            if is_table then return { e[1], e[2] } end
            return { e[1], { e, 2 } }
        end))
    end

    function rt.map_keys(m) return veciter(map_vec(m, function(e) return e[1] end)) end
    rt.map_into_keys = rt.map_keys
    function rt.map_values(m) return veciter(map_vec(m, function(e) return e[2] end)) end
    rt.map_into_values = rt.map_values

    function rt.map_values_mut(m, is_table)
        return veciter(map_vec(m, function(e)
            if is_table then return e[2] end
            return { e, 2 }
        end))
    end

    function rt.map_drain(m)
        local it = rt.map_iter(m)
        rt.map_clear(m)
        return it
    end

    function rt.map_retain(m, f, is_table)
        local es, n = entries(m)
        for i = 1, n do
            local e = es[i]
            local keep
            if is_table then keep = f(e[1], e[2]) else keep = f(e[1], { e, 2 }) end
            if not keep then drop_entry(m, e) end
        end
    end

    function rt.set_insert(s, v)
        if lookup(s, v) then return false end
        add(s, v, true)
        return true
    end

    function rt.set_contains(s, v) return lookup(s, v) ~= nil end

    function rt.set_remove(s, v)
        local e = lookup(s, v)
        if not e then return false end
        drop_entry(s, e)
        return true
    end

    function rt.set_take(s, v, boxed)
        local e = lookup(s, v)
        if not e then return nil end
        drop_entry(s, e)
        return opt(e[1], boxed)
    end

    function rt.set_get(s, v, boxed)
        local e = lookup(s, v)
        if not e then return nil end
        return opt(e[1], boxed)
    end

    function rt.set_iter(s) return rt.map_keys(s) end
    rt.set_into_iter = rt.set_iter

    function rt.set_drain(s)
        local it = rt.map_keys(s)
        rt.map_clear(s)
        return it
    end

    function rt.set_retain(s, f)
        local es, n = entries(s)
        for i = 1, n do
            if not f(es[i][1]) then drop_entry(s, es[i]) end
        end
    end

    function rt.deque_new() return { h = 1, n = 0 } end
    function rt.deque_len(d) return d.n end

    function rt.deque_push_back(d, x)
        d[d.h + d.n] = x
        d.n = d.n + 1
    end

    function rt.deque_push_front(d, x)
        d.h = d.h - 1
        d[d.h] = x
        d.n = d.n + 1
    end

    function rt.deque_pop_back(d, boxed)
        if d.n == 0 then return nil end
        local i = d.h + d.n - 1
        local x = d[i]
        d[i] = nil
        d.n = d.n - 1
        return opt(x, boxed)
    end

    function rt.deque_pop_front(d, boxed)
        if d.n == 0 then return nil end
        local x = d[d.h]
        d[d.h] = nil
        d.h = d.h + 1
        d.n = d.n - 1
        if d.n == 0 then d.h = 1 end
        return opt(x, boxed)
    end

    function rt.deque_get(d, i, boxed)
        if i >= d.n or i < 0 then return nil end
        return opt(d[d.h + i], boxed)
    end

    function rt.deque_get_mut(d, i, is_table)
        if i >= d.n or i < 0 then return nil end
        if is_table then return d[d.h + i] end
        return { d, d.h + i }
    end

    function rt.deque_index(d, i)
        if i >= d.n or i < 0 then panic("Out of bounds access") end
        return d[d.h + i]
    end

    function rt.deque_index_mut(d, i, is_table)
        if i >= d.n or i < 0 then panic("Out of bounds access") end
        if is_table then return d[d.h + i] end
        return { d, d.h + i }
    end

    function rt.deque_clear(d)
        for i = d.h, d.h + d.n - 1 do d[i] = nil end
        d.h, d.n = 1, 0
    end

    local function deque_vec(d)
        local v = { n = d.n }
        for i = 1, d.n do v[i] = d[d.h + i - 1] end
        return v
    end

    function rt.deque_iter(d) return veciter(deque_vec(d)) end
    rt.deque_into_iter = rt.deque_iter

    function rt.deque_iter_mut(d, is_table)
        local v = { n = d.n }
        for i = 1, d.n do
            if is_table then v[i] = d[d.h + i - 1] else v[i] = { d, d.h + i - 1 } end
        end
        return veciter(v)
    end

    function rt.deque_insert(d, i, x)
        if i > d.n then panic("index out of bounds") end
        for j = d.h + d.n - 1, d.h + i, -1 do d[j + 1] = d[j] end
        d[d.h + i] = x
        d.n = d.n + 1
    end

    function rt.deque_remove(d, i, boxed)
        if i >= d.n or i < 0 then return nil end
        local x = d[d.h + i]
        for j = d.h + i, d.h + d.n - 2 do d[j] = d[j + 1] end
        d[d.h + d.n - 1] = nil
        d.n = d.n - 1
        return opt(x, boxed)
    end

    function rt.deque_truncate(d, len)
        if len >= d.n then return end
        for i = d.h + len, d.h + d.n - 1 do d[i] = nil end
        d.n = len
    end

    function rt.deque_make_contiguous(d) return { t = d, o = d.h - 1, n = d.n } end

    function rt.deque_drain(d, r)
        local a, b = range_bounds(r, d.n)
        local v = deque_vec(d)
        local out = { n = b - a }
        for i = a + 1, b do out[i - a] = v[i] end
        rt.deque_clear(d)
        for i = 1, a do rt.deque_push_back(d, v[i]) end
        for i = b + 1, v.n do rt.deque_push_back(d, v[i]) end
        return veciter(out)
    end

    function rt.deque_swap(d, i, j)
        if i >= d.n then oob(d.n, i) end
        if j >= d.n then oob(d.n, j) end
        d[d.h + i], d[d.h + j] = d[d.h + j], d[d.h + i]
    end

    function rt.heap_new(cmp) return { n = 0, cmp = cmp } end
    function rt.heap_len(h) return h.n end

    local function sift_up(h, start, pos)
        local cmp = h.cmp
        local elem = h[pos + 1]
        while pos > start do
            local parent = floor((pos - 1) / 2)
            if cmp(elem, h[parent + 1]) <= 0 then break end
            h[pos + 1] = h[parent + 1]
            pos = parent
        end
        h[pos + 1] = elem
        return pos
    end

    local function sift_down_to_bottom(h, pos)
        local cmp = h.cmp
        local stop = h.n
        local start = pos
        local elem = h[pos + 1]
        local child = 2 * pos + 1
        local limit = stop >= 2 and stop - 2 or 0
        while child <= limit and child + 1 < stop do
            if cmp(h[child + 1], h[child + 2]) <= 0 then child = child + 1 end
            h[pos + 1] = h[child + 1]
            pos = child
            child = 2 * pos + 1
        end
        if child == stop - 1 then
            h[pos + 1] = h[child + 1]
            pos = child
        end
        h[pos + 1] = elem
        sift_up(h, start, pos)
    end

    function rt.heap_push(h, x)
        local old = h.n
        h.n = old + 1
        h[old + 1] = x
        sift_up(h, 0, old)
    end

    function rt.heap_pop(h, boxed)
        local n = h.n
        if n == 0 then return nil end
        local item = h[n]
        h[n] = nil
        h.n = n - 1
        if h.n > 0 then
            item, h[1] = h[1], item
            sift_down_to_bottom(h, 0)
        end
        return opt(item, boxed)
    end

    function rt.heap_peek(h, boxed)
        if h.n == 0 then return nil end
        return opt(h[1], boxed)
    end

    function rt.heap_clear(h)
        for i = 1, h.n do h[i] = nil end
        h.n = 0
    end

    local function heap_vec(h)
        local v = { n = h.n }
        for i = 1, h.n do v[i] = h[i] end
        return v
    end

    function rt.heap_into_vec(h) return heap_vec(h) end
    function rt.heap_iter(h) return veciter(heap_vec(h)) end
    rt.heap_into_iter = rt.heap_iter

    function rt.heap_drain(h)
        local it = veciter(heap_vec(h))
        rt.heap_clear(h)
        return it
    end

    function rt.debug_value(v) return tostring(v) end
end
