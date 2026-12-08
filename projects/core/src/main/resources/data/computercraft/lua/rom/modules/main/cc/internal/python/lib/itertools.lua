-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's itertools module. Every function returns a lazy iterator.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local K = py.K
    local Exc, throw = py.Exc, py.throw
    local def = py.def
    local select, setmetatable, type = select, setmetatable, type
    local None = py.None
    local tuple_of = py.tuple_of
    local getiter, get_next = py.getiter, py.get_next
    local intval = py.intval

    local M = {}

    local function iterator_class(name)
        local T = py.builtin_class(name, nil, "object")
        T[K.MOD] = "itertools"
        def(T, "__iter__", function(self) return self end)
        def(T, "__next__", function(self)
            local v = self.f()
            if v == nil then throw(Exc.StopIteration) end
            return v
        end)
        py.iterclasses[T] = true
        return T
    end
    local function make(T, f) return setmetatable({ f = f }, T) end

    local function nexter(it) return get_next(getiter(it)) end

    local function class(name, args, fn)
        local T = iterator_class(name)
        def(T, "__new__", function(_, ...) return fn(T, ...) end, {
            args = args.args, ndefaults = args.ndefaults, vararg = args.vararg, kwonly = args.kwonly, kwarg = args.kwarg,
            static = true,
        })
        py.refresh(T)
        M[name] = T
        return T
    end

    local CountType = class("count", { args = { "cls", "start", "step" }, ndefaults = 2 }, function(T, start, step)
        local n = start == nil and 0 or start
        local s = step == nil and 1 or step
        local it = make(T, function() local v = n n = P.ADD(n, s) return v end)
        it.repr = function()
            if s == 1 then return "count(" .. py.repr(n) .. ")" end
            return "count(" .. py.repr(n) .. ", " .. py.repr(s) .. ")"
        end
        return it
    end)
    def(CountType, "__repr__", function(self) return self.repr() end)
    py.refresh(CountType)

    class("cycle", { args = { "cls", "iterable" } }, function(T, iterable)
        local nextf = nexter(iterable)
        local saved = {}
        local i = 0
        local exhausted = false
        return make(T, function()
            if not exhausted then
                local v = nextf()
                if v ~= nil then
                    saved[#saved + 1] = v
                    return v
                end
                exhausted = true
                if #saved == 0 then return nil end
            end
            if #saved == 0 then return nil end
            i = i % #saved + 1
            return saved[i]
        end)
    end)

    local RepeatType = class("repeat", { args = { "cls", "object", "times" }, ndefaults = 1 }, function(T, obj, times)
        local n = times
        if n ~= nil then
            n = intval(n)
            if n < 0 then n = 0 end
        end
        local it = make(T, function()
            if n == nil then return obj end
            if n <= 0 then return nil end
            n = n - 1
            return obj
        end)
        it.repr = function()
            if n == nil then return "repeat(" .. py.repr(obj) .. ")" end
            return "repeat(" .. py.repr(obj) .. ", " .. n .. ")"
        end
        return it
    end)
    def(RepeatType, "__repr__", function(self) return self.repr() end)
    def(RepeatType, "__length_hint__", function() return 0 end)
    py.refresh(RepeatType)

    class("accumulate", { args = { "cls", "iterable", "func" }, ndefaults = 1, kwonly = { "initial" } }, function(T, iterable, func)
        local kw = py.take_kw()
        local initial = kw and kw.initial
        if initial == None then initial = nil end
        local fn = (func == nil or func == None) and P.ADD or func
        local nextf = nexter(iterable)
        local total = nil
        local started = false
        return make(T, function()
            if not started then
                started = true
                if initial ~= nil then
                    total = initial
                    return total
                end
                total = nextf()
                return total
            end
            if total == nil then return nil end
            local v = nextf()
            if v == nil then return nil end
            total = fn(total, v)
            return total
        end)
    end)

    local function chain_of(T, its, n)
        local i = 0
        local cur = nil
        return make(T, function()
            while true do
                if cur == nil then
                    i = i + 1
                    if i > n then return nil end
                    cur = nexter(its[i])
                end
                local v = cur()
                if v ~= nil then return v end
                cur = nil
            end
        end)
    end
    local ChainType = class("chain", { args = { "cls" }, vararg = "iterables" }, function(T, ...)
        return chain_of(T, { ... }, select("#", ...))
    end)
    def(ChainType, "from_iterable", py.make_classmethod(py.builtin("from_iterable", function(_, iterables)
        local outer = nexter(iterables)
        local cur = nil
        return make(ChainType, function()
            while true do
                if cur == nil then
                    local nxt = outer()
                    if nxt == nil then return nil end
                    cur = nexter(nxt)
                end
                local v = cur()
                if v ~= nil then return v end
                cur = nil
            end
        end)
    end)))
    py.refresh(ChainType)

    class("compress", { args = { "cls", "data", "selectors" } }, function(T, data, selectors)
        local nd, ns = nexter(data), nexter(selectors)
        return make(T, function()
            while true do
                local d = nd()
                if d == nil then return nil end
                local s = ns()
                if s == nil then return nil end
                if py.truth(s) then return d end
            end
        end)
    end)

    class("dropwhile", { args = { "cls", "predicate", "iterable" } }, function(T, pred, iterable)
        local nextf = nexter(iterable)
        local dropping = true
        return make(T, function()
            while true do
                local v = nextf()
                if v == nil then return nil end
                if not dropping then return v end
                if not py.truth(pred(v)) then
                    dropping = false
                    return v
                end
            end
        end)
    end)

    class("takewhile", { args = { "cls", "predicate", "iterable" } }, function(T, pred, iterable)
        local nextf = nexter(iterable)
        local done = false
        return make(T, function()
            if done then return nil end
            local v = nextf()
            if v == nil then return nil end
            if py.truth(pred(v)) then return v end
            done = true
            return nil
        end)
    end)

    class("filterfalse", { args = { "cls", "function", "iterable" } }, function(T, pred, iterable)
        local nextf = nexter(iterable)
        return make(T, function()
            while true do
                local v = nextf()
                if v == nil then return nil end
                local keep
                if pred == None then keep = not py.truth(v) else keep = not py.truth(pred(v)) end
                if keep then return v end
            end
        end)
    end)

    class("starmap", { args = { "cls", "function", "iterable" } }, function(T, fn, iterable)
        local nextf = nexter(iterable)
        return make(T, function()
            local v = nextf()
            if v == nil then return nil end
            local args, n = py.to_array(v)
            return fn(table.unpack(args, 1, n))
        end)
    end)

    class("islice", { args = { "cls", "iterable" }, vararg = "args" }, function(T, iterable, ...)
        local n = select("#", ...)
        local start, stop, step = 0, nil, 1
        local a, b, c = ...
        local function idx(x, which)
            if x == nil or x == None then return nil end
            local v = intval(x)
            if v == nil or type(v) ~= "number" or v < 0 then
                if which == "step" then throw(Exc.ValueError, "Step for islice() must be a positive integer or None.") end
                if which == "stop" and n == 1 then
                    throw(Exc.ValueError, "Stop argument for islice() must be None or an integer: 0 <= x <= sys.maxsize.")
                end
                throw(Exc.ValueError, "Indices for islice() must be None or an integer: 0 <= x <= sys.maxsize.")
            end
            return v
        end
        if n == 0 then throw(Exc.TypeError, "islice expected at least 2 arguments, got 1") end
        if n == 1 then
            stop = idx(a, "stop")
        else
            start = idx(a, "start") or 0
            stop = idx(b, "stop")
            if n >= 3 then
                step = idx(c, "step") or 1
                if step == 0 then throw(Exc.ValueError, "Step for islice() must be a positive integer or None.") end
            end
        end
        local nextf = nexter(iterable)
        local pos = 0
        local nexti = start
        return make(T, function()
            if stop ~= nil and nexti >= stop then
                while pos < stop do
                    if nextf() == nil then break end
                    pos = pos + 1
                end
                return nil
            end
            while pos < nexti do
                if nextf() == nil then return nil end
                pos = pos + 1
            end
            local v = nextf()
            if v == nil then return nil end
            pos = pos + 1
            nexti = nexti + step
            return v
        end)
    end)

    class("zip_longest", { args = { "cls" }, vararg = "iterables", kwonly = { "fillvalue" } }, function(T, ...)
        local kw = py.take_kw()
        local fill = kw and kw.fillvalue
        if fill == nil then fill = None end
        local n = select("#", ...)
        local nexts = {}
        for i = 1, n do nexts[i] = nexter((select(i, ...))) end
        local active = n
        local done = {}
        return make(T, function()
            if active == 0 or n == 0 then return nil end
            local out = {}
            for i = 1, n do
                local v = nil
                if not done[i] then
                    v = nexts[i]()
                    if v == nil then
                        done[i] = true
                        active = active - 1
                        if active == 0 then return nil end
                    end
                end
                out[i] = v == nil and fill or v
            end
            return tuple_of(out)
        end)
    end)

    class("pairwise", { args = { "cls", "iterable" } }, function(T, iterable)
        local nextf = nexter(iterable)
        local prev = nil
        local started = false
        return make(T, function()
            if not started then
                started = true
                prev = nextf()
                if prev == nil then return nil end
            end
            if prev == nil then return nil end
            local v = nextf()
            if v == nil then prev = nil return nil end
            local pair = tuple_of({ prev, v })
            prev = v
            return pair
        end)
    end)

    class("product", { args = { "cls" }, vararg = "iterables", kwonly = { "repeat" } }, function(T, ...)
        local kw = py.take_kw()
        local rep = kw and kw["repeat"] or 1
        rep = intval(rep)
        local pools = {}
        for i = 1, select("#", ...) do pools[i] = py.to_array((select(i, ...))) end
        local all = {}
        for _ = 1, rep do for i = 1, #pools do all[#all + 1] = pools[i] end end
        local n = #all
        for i = 1, n do if #all[i] == 0 then return make(T, function() return nil end) end end
        local idx = {}
        for i = 1, n do idx[i] = 1 end
        local first = true
        local done = false
        return make(T, function()
            if done then return nil end
            if first then
                first = false
            else
                local i = n
                while i >= 1 do
                    idx[i] = idx[i] + 1
                    if idx[i] <= #all[i] then break end
                    idx[i] = 1
                    i = i - 1
                end
                if i < 1 then done = true return nil end
            end
            local out = {}
            for i = 1, n do out[i] = all[i][idx[i]] end
            return tuple_of(out)
        end)
    end)

    class("permutations", { args = { "cls", "iterable", "r" }, ndefaults = 1 }, function(T, iterable, r)
        local pool = py.to_array(iterable)
        local n = #pool
        r = (r == nil or r == None) and n or intval(r)
        if r < 0 then throw(Exc.ValueError, "r must be non-negative") end
        if r > n then return make(T, function() return nil end) end
        local indices = {}
        for i = 1, n do indices[i] = i end
        local cycles = {}
        for i = 1, r do cycles[i] = n - i + 1 end
        local first = true
        local done = false
        local function current()
            local out = {}
            for i = 1, r do out[i] = pool[indices[i]] end
            return tuple_of(out)
        end
        return make(T, function()
            if done then return nil end
            if first then
                first = false
                return current()
            end
            local i = r
            while i >= 1 do
                cycles[i] = cycles[i] - 1
                if cycles[i] == 0 then
                    local moved = indices[i]
                    for j = i, n - 1 do indices[j] = indices[j + 1] end
                    indices[n] = moved
                    cycles[i] = n - i + 1
                else
                    local j = cycles[i]
                    indices[i], indices[n - j + 1] = indices[n - j + 1], indices[i]
                    return current()
                end
                i = i - 1
            end
            done = true
            return nil
        end)
    end)

    local function combos(T, iterable, r, replace)
        local pool = py.to_array(iterable)
        local n = #pool
        r = intval(r)
        if r < 0 then throw(Exc.ValueError, "r must be non-negative") end
        if (not replace and r > n) or (replace and n == 0 and r > 0) then return make(T, function() return nil end) end
        local indices = {}
        for i = 1, r do indices[i] = replace and 1 or i end
        local first = true
        local done = false
        local function current()
            local out = {}
            for i = 1, r do out[i] = pool[indices[i]] end
            return tuple_of(out)
        end
        return make(T, function()
            if done then return nil end
            if first then
                first = false
                return current()
            end
            local i = r
            if replace then
                while i >= 1 and indices[i] == n do i = i - 1 end
                if i < 1 then done = true return nil end
                local v = indices[i] + 1
                for j = i, r do indices[j] = v end
            else
                while i >= 1 and indices[i] == i + n - r do i = i - 1 end
                if i < 1 then done = true return nil end
                indices[i] = indices[i] + 1
                for j = i + 1, r do indices[j] = indices[j - 1] + 1 end
            end
            return current()
        end)
    end
    class("combinations", { args = { "cls", "iterable", "r" } }, function(T, iterable, r) return combos(T, iterable, r, false) end)
    class("combinations_with_replacement", { args = { "cls", "iterable", "r" } }, function(T, iterable, r) return combos(T, iterable, r, true) end)

    local GrouperType = iterator_class("_grouper")
    py.refresh(GrouperType)
    class("groupby", { args = { "cls", "iterable", "key" }, ndefaults = 1 }, function(T, iterable, key)
        local keyfn = (key == nil or key == None) and nil or key
        local nextf = nexter(iterable)
        local state = { tgtkey = nil, currkey = nil, currvalue = nil, id = 0, exhausted = false }
        local function step()
            local v = nextf()
            if v == nil then
                state.exhausted = true
                return false
            end
            state.currvalue = v
            state.currkey = keyfn and keyfn(v) or v
            return true
        end
        local started = false
        return make(T, function()
            if not started then
                started = true
                if not step() then return nil end
            end
            while not state.exhausted and state.tgtkey ~= nil and P.BEQ(state.currkey, state.tgtkey) do
                if not step() then return nil end
            end
            if state.exhausted then return nil end
            state.tgtkey = state.currkey
            state.id = state.id + 1
            local myid = state.id
            local tgt = state.tgtkey
            local first = true
            local grouper = make(GrouperType, function()
                if state.id ~= myid then return nil end
                if first then
                    first = false
                    if state.exhausted then return nil end
                    return state.currvalue
                end
                if not step() then return nil end
                if P.BEQ(state.currkey, tgt) then return state.currvalue end
                return nil
            end)
            return tuple_of({ tgt, grouper })
        end)
    end)

    M.tee = py.builtin("tee", function(iterable, n)
        n = n == nil and 2 or intval(n)
        local nextf = nexter(iterable)
        local buffer = {}
        local positions = {}
        local out = {}
        local TeeType = M._tee
        for i = 1, n do
            positions[i] = 1
            out[i] = make(TeeType, function()
                local p = positions[i]
                if buffer[p] == nil then
                    local v = nextf()
                    if v == nil then return nil end
                    buffer[p] = v
                end
                positions[i] = p + 1
                return buffer[p]
            end)
        end
        return tuple_of(out)
    end, { args = { "iterable", "n" }, ndefaults = 1 })
    M._tee = iterator_class("_tee")
    py.refresh(M._tee)

    return py.lua_module("itertools", M)
end
