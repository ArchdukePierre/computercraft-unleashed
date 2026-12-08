-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Enumerable, Enumerator, Range, Proc and Method for the Ruby runtime, and
the iterators compiled loops use.

An Enumerator's `next` runs `each` in a coroutine. Anything that coroutine
yields which is not one of our values (for example an event the program waits
for) is yielded on to the computer, and the reply passed back in.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, select, rawget, next = type, getmetatable, setmetatable, select, rawget, next
    local floor, huge = math.floor, math.huge
    local tconcat, tunpack, tpack = table.concat, table.unpack, table.pack
    local co_create, co_resume, co_yield, co_status = coroutine.create, coroutine.resume, coroutine.yield, coroutine.status

    local defm, defs, argn, send, send1, truthy = R.defm, R.defsm, R.argn, R.send, R.send1, R.truthy
    local Enumerable, Range, Proc, Method, UnboundMethod = R.Enumerable, R.Range, R.Proc, R.Method, R.UnboundMethod
    local Array, Integer, String = R.Array, R.Integer, R.String
    local ArrayMT, RangeMT, ProcMT, HashMT, StringMT, FloatMT = R.ArrayMT, R.RangeMT, R.ProcMT, R.HashMT, R.StringMT, R.FloatMT
    local str, sv, inspect, tos, eq, to_int = R.str, R.sv, R.inspect, R.tos, R.eq, R.to_int
    local is_array, is_hash, is_a, real_class, module_name = R.is_array, R.is_hash, R.is_a, R.real_class, R.module_name
    local arr = R.arr_of

    local MARK = {}

    local function fn_arity(fn)
        local info = R.fn_info[fn]
        if info and info.arity then return info.arity end
        if debug and debug.getinfo then
            local d = debug.getinfo(fn, "u")
            local n = (d.nparams or 3) - 3
            if d.isvararg then return -(n + 1) end
            return n
        end
        return -1
    end
    R.fn_arity = fn_arity

    local function make_proc(fn, lambda, arity)
        return setmetatable({ ["#fn"] = fn, ["#lambda"] = lambda or false, ["#arity"] = arity }, ProcMT)
    end
    function R.proc(fn, lambda) return make_proc(fn, lambda) end
    function R.lambda(fn, arity) return make_proc(fn, true, arity) end

    local function is_proc(x) return type(x) == "table" and (getmetatable(x) == ProcMT or (getmetatable(x) and getmetatable(x).class and is_a(x, Proc))) end
    R.is_proc = is_proc

    function R.proc_arity(p)
        if is_proc(p) then
            local a = p["#arity"]
            if a then return a end
            local n = fn_arity(p["#fn"])
            if not p["#lambda"] and n > 0 then return n end
            return n
        end
        if type(p) == "table" and p["#meth"] then return fn_arity(p["#meth"]) end
        return -1
    end

    defs(Proc, "new", function(_, blk)
        if blk == nil then R.raise(R.ArgumentError, "tried to create Proc object without a block") end
        return make_proc(blk, false)
    end)
    local function proc_call(self, blk, n, ...)
        return self["#fn"](nil, blk, n, ...)
    end
    defm(Proc, "call", proc_call)
    defm(Proc, "()", proc_call)
    defm(Proc, "yield", proc_call)
    defm(Proc, "[]", proc_call)
    defm(Proc, "===", proc_call)
    defm(Proc, "to_proc", function(self) return self end)
    defm(Proc, "lambda?", function(self) return self["#lambda"] == true end)
    defm(Proc, "arity", function(self) return R.proc_arity(self) end)
    defm(Proc, "parameters", function(self)
        local a = R.proc_arity(self)
        local out = {}
        local req = a < 0 and -a - 1 or a
        for i = 1, req do out[i] = arr({ self["#lambda"] and "req" or "opt", "_" .. i }, 2) end
        if a < 0 then out[#out + 1] = arr({ "rest" }, 1) end
        return arr(out, #out)
    end)
    defm(Proc, "inspect", function(self)
        local where = ""
        if debug and debug.getinfo then
            local d = debug.getinfo(self["#fn"], "S")
            if d and d.source and d.linedefined and d.linedefined > 0 then where = " " .. R.short_source(d.source) .. ":" .. d.linedefined end
        end
        return str("#<Proc:" .. R.address(self) .. where .. (self["#lambda"] and " (lambda)>" or ">"))
    end)
    defm(Proc, "to_s", Proc["#m"].inspect)
    defm(Proc, "hash", function(self) return R.object_id(self["#fn"]) end)
    defm(Proc, "==", function(self, _, _, other) return is_proc(other) and other["#fn"] == self["#fn"] end)
    defm(Proc, "curry", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local a = R.proc_arity(self)
        local need = n == 1 and to_int(count) or (a < 0 and -a - 1 or a)
        if self["#lambda"] and n == 1 and a >= 0 and need ~= a then
            R.raise(R.ArgumentError, "wrong number of arguments (given " .. need .. ", expected " .. a .. ")")
        end
        local fn = self["#fn"]
        local lambda = self["#lambda"]
        local function curried(args)
            return make_proc(function(_, blk, m, ...)
                local all = {}
                for i = 1, args.n do all[i] = args[i] end
                local c = m < 0 and -m or m
                for i = 1, c do all[args.n + i] = select(i, ...) end
                local total = args.n + c
                if total >= need then return fn(nil, blk, total, tunpack(all, 1, total)) end
                all.n = total
                return curried(all)
            end, lambda)
        end
        if need <= 0 then return self end
        return curried({ n = 0 })
    end)
    defm(Proc, ">>", function(self, _, n, g)
        if n ~= 1 then n = argn(n, 1, 1) end
        return make_proc(function(_, blk, m, ...)
            local r = self["#fn"](nil, blk, m, ...)
            return send(g, "call", r)
        end, true)
    end)
    defm(Proc, "<<", function(self, _, n, g)
        if n ~= 1 then n = argn(n, 1, 1) end
        return make_proc(function(_, blk, m, ...)
            local r = R.send_public_n(g, "call", blk, m, ...)
            return self["#fn"](nil, nil, 1, r)
        end, true)
    end)

    function R.make_method(recv, name, fn, owner)
        return setmetatable({ ["#recv"] = recv, ["#mname"] = name, ["#meth"] = fn, ["#owner"] = owner }, R.instance_mt(Method))
    end
    function R.make_unbound(name, fn, owner)
        return setmetatable({ ["#mname"] = name, ["#meth"] = fn, ["#owner"] = owner }, R.instance_mt(UnboundMethod))
    end
    local function meth_call(self, blk, n, ...)
        return self["#meth"](self["#recv"], blk, n, ...)
    end
    defm(Method, "call", meth_call)
    defm(Method, "()", meth_call)
    defm(Method, "[]", meth_call)
    defm(Method, "===", meth_call)
    defm(Method, "to_proc", function(self)
        local fn, recv = self["#meth"], self["#recv"]
        return make_proc(function(_, blk, n, ...) return fn(recv, blk, n, ...) end, true, fn_arity(fn))
    end)
    defm(Method, "arity", function(self) return fn_arity(self["#meth"]) end)
    defm(Method, "name", function(self) return self["#mname"] end)
    defm(Method, "owner", function(self) return self["#owner"] end)
    defm(Method, "receiver", function(self) return self["#recv"] end)
    defm(Method, "unbind", function(self) return R.make_unbound(self["#mname"], self["#meth"], self["#owner"]) end)
    defm(Method, "source_location", function() return nil end)
    local function method_inspect(self)
        local owner = self["#owner"]
        local sep = "#"
        local oname = owner and module_name(owner) or "?"
        if owner and owner["#sing"] then
            oname = R.inspect(owner["#attached"])
            sep = "."
        end
        return str("#<" .. module_name(real_class(self)) .. ": " .. oname .. sep .. self["#mname"] .. ">")
    end
    defm(Method, "inspect", method_inspect)
    defm(Method, "to_s", method_inspect)
    defm(Method, ">>", Proc["#m"][">>"])
    defm(Method, "<<", function(self, _, n, g)
        if n ~= 1 then n = argn(n, 1, 1) end
        return make_proc(function(_, blk, m, ...)
            local r = R.send_public_n(g, "call", blk, m, ...)
            return self["#meth"](self["#recv"], nil, 1, r)
        end, true)
    end)
    defm(Method, "curry", function(self, b, n, ...)
        local p = Method["#m"].to_proc(self)
        return Proc["#m"].curry(p, b, n, ...)
    end)
    defm(UnboundMethod, "bind", function(self, _, n, obj)
        if n ~= 1 then n = argn(n, 1, 1) end
        return R.make_method(obj, self["#mname"], self["#meth"], self["#owner"])
    end)
    defm(UnboundMethod, "bind_call", function(self, blk, n, obj, ...)
        return self["#meth"](obj, blk, n - 1, ...)
    end)
    defm(UnboundMethod, "name", function(self) return self["#mname"] end)
    defm(UnboundMethod, "owner", function(self) return self["#owner"] end)
    defm(UnboundMethod, "arity", function(self) return fn_arity(self["#meth"]) end)
    defm(UnboundMethod, "inspect", method_inspect)

    local function make_range(lo, hi, excl, cls)
        return setmetatable({ lo, hi, excl and true or false }, cls and R.instance_mt(cls) or RangeMT)
    end

    function R.range(lo, hi, excl)
        local tl, th = type(lo), type(hi)
        if not ((tl == "number" or lo == nil) and (th == "number" or hi == nil)) then
            if lo ~= nil and hi ~= nil and send1(lo, "<=>", hi) == nil then
                R.raise(R.ArgumentError, "bad value for range")
            end
        end
        return make_range(lo, hi, excl)
    end

    local function is_range(x) return type(x) == "table" and (getmetatable(x) == RangeMT or (getmetatable(x) and getmetatable(x).class and is_a(x, Range))) end
    R.is_range = is_range
    function R.range_bounds(r) return r[1], r[2], r[3] end

    defs(Range, "new", function(cls, _, n, lo, hi, excl)
        if n < 2 or n > 3 then n = argn(n, 2, 3) end
        if lo ~= nil and hi ~= nil and send1(lo, "<=>", hi) == nil then R.raise(R.ArgumentError, "bad value for range") end
        return make_range(lo, hi, truthy(excl), cls)
    end)
    defm(Range, "begin", function(self) return self[1] end)
    defm(Range, "end", function(self) return self[2] end)
    defm(Range, "exclude_end?", function(self) return self[3] end)
    local function range_inspect(self, f)
        local lo, hi = self[1], self[2]
        local a, b = "", ""
        if lo ~= nil or hi == nil then a = f(lo) end
        if lo == nil or hi ~= nil then b = f(hi) end
        return a .. (self[3] and "..." or "..") .. b
    end
    defm(Range, "inspect", function(self) return str(range_inspect(self, inspect)) end)
    defm(Range, "to_s", function(self) return str(range_inspect(self, tos)) end)
    defm(Range, "==", function(self, _, _, other)
        return is_range(other) and eq(self[1], other[1]) and eq(self[2], other[2]) and self[3] == other[3]
    end)
    defm(Range, "eql?", Range["#m"]["=="])
    defm(Range, "hash", function(self) return (R.hash_of(self[1]) * 31 + R.hash_of(self[2])) % 4294967296 end)

    local function num(x)
        if type(x) == "number" then return x end
        if type(x) == "table" and getmetatable(x) == FloatMT then return x[1] end
        return nil
    end

    local function cover(self, x)
        local lo, hi, excl = self[1], self[2], self[3]
        local nx, nlo, nhi = num(x), num(lo), num(hi)
        if nx and (lo == nil or nlo) and (hi == nil or nhi) then
            if nlo and nx < nlo then return false end
            if nhi then
                if excl then return nx < nhi end
                return nx <= nhi
            end
            return true
        end
        if lo ~= nil then
            local c = send1(lo, "<=>", x)
            if c == nil or R.cmp_int(c) > 0 then return false end
        end
        if hi ~= nil then
            local c = send1(x, "<=>", hi)
            if c == nil then return false end
            c = R.cmp_int(c)
            if excl then return c < 0 end
            return c <= 0
        end
        return true
    end
    R.range_cover = cover
    defm(Range, "cover?", function(self, _, n, x)
        if n ~= 1 then n = argn(n, 1, 1) end
        if is_range(x) then
            return cover(self, x[1]) and (x[2] == nil and self[2] == nil or cover(self, x[2]) or (x[3] and eq(x[2], self[2])))
        end
        return cover(self, x)
    end)
    defm(Range, "===", function(self, _, _, x) return cover(self, x) end)
    local function range_include(self, _, n, x)
        if n ~= 1 then n = argn(n, 1, 1) end
        local lo, hi = self[1], self[2]
        if R.is_string(lo) and R.is_string(hi) and R.is_string(x) and not (#sv(lo) == 1 and #sv(hi) == 1) then
            local found = false
            R.range_each(self, function(v)
                if eq(v, x) then
                    found = true
                    return true
                end
            end)
            return found
        end
        return cover(self, x)
    end
    defm(Range, "include?", range_include)
    defm(Range, "member?", range_include)

    local function range_each(self, fn)
        local lo, hi, excl = self[1], self[2], self[3]
        if type(lo) == "number" and (type(hi) == "number" or hi == nil) then
            local last = hi == nil and huge or (excl and hi - 1 or hi)
            if hi ~= nil and hi ~= floor(hi) and not excl then last = floor(hi) end
            if hi ~= nil and excl and hi ~= floor(hi) then last = floor(hi) end
            local i = lo
            while i <= last do
                if fn(i) then return end
                i = i + 1
            end
            return
        end
        if type(lo) == "number" and type(hi) == "table" and getmetatable(hi) == FloatMT then
            local h = hi[1]
            local i = lo
            while i < h or (not excl and i == h) do
                if fn(i) then return end
                i = i + 1
            end
            return
        end
        if lo == nil then R.raise(R.TypeError, "can't iterate from NilClass") end
        if type(lo) == "table" and getmetatable(lo) == FloatMT then R.raise(R.TypeError, "can't iterate from Float") end
        if R.is_string(lo) and (hi == nil or R.is_string(hi)) then
            local cur = sv(lo)
            local stop = hi and sv(hi)
            if stop and (#cur > #stop or (#cur == #stop and cur > stop)) then return end
            while true do
                if stop and excl and cur == stop then return end
                if fn(str(cur)) then return end
                if stop and cur == stop then return end
                cur = R.str_succ(cur)
                if stop and #cur > #stop then return end
            end
        end
        if not R.responds(lo, "succ") then R.raise(R.TypeError, "can't iterate from " .. module_name(real_class(lo))) end
        local cur = lo
        while true do
            if hi ~= nil then
                local c = R.cmp_int(send1(cur, "<=>", hi))
                if c > 0 or (excl and c == 0) then return end
            end
            if fn(cur) then return end
            cur = send(cur, "succ")
        end
    end
    R.range_each = range_each

    defm(Range, "each", function(self, blk)
        if blk == nil then return R.enum_for(self, "each", 0) end
        range_each(self, function(v) blk(nil, nil, 1, v) end)
        return self
    end)
    defm(Range, "reverse_each", function(self, blk)
        if blk == nil then return R.enum_for(self, "reverse_each", 0) end
        local lo, hi, excl = self[1], self[2], self[3]
        if type(lo) == "number" and type(hi) == "number" then
            local i = excl and hi - 1 or hi
            while i >= lo do
                blk(nil, nil, 1, i)
                i = i - 1
            end
            return self
        end
        local list = R.range_to_list(self)
        for i = #list, 1, -1 do blk(nil, nil, 1, list[i]) end
        return self
    end)
    function R.range_to_list(self)
        if self[2] == nil then R.raise(R.RangeError, "cannot convert endless range to an array") end
        local out = {}
        range_each(self, function(v) out[#out + 1] = v end)
        return out
    end
    defm(Range, "to_a", function(self)
        local list = R.range_to_list(self)
        return arr(list, #list)
    end)
    defm(Range, "entries", Range["#m"].to_a)
    defm(Range, "to_ary", Range["#m"].to_a)
    local function range_size(self)
        local lo, hi, excl = self[1], self[2], self[3]
        local nlo, nhi = num(lo), num(hi)
        if nlo and hi == nil then return R.float(huge) end
        if nlo and nhi then
            if type(lo) ~= "number" then return nil end
            local last = excl and (nhi == floor(nhi) and nhi - 1 or floor(nhi)) or floor(nhi)
            local size = last - nlo + 1
            if size < 0 then size = 0 end
            return floor(size)
        end
        if lo == nil and nhi then R.raise(R.TypeError, "can't iterate from NilClass") end
        return nil
    end
    defm(Range, "size", range_size)
    defm(Range, "count", function(self, blk, n, value)
        if blk == nil and n == 0 then
            local s = range_size(self)
            if s ~= nil then return s end
        end
        return Enumerable["#m"].count(self, blk, n, value)
    end)
    defm(Range, "first", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 then
            if self[1] == nil then R.raise(R.RangeError, "cannot get the first element of beginless range") end
            return self[1]
        end
        local c = to_int(count)
        local out = {}
        if c > 0 then
            range_each(self, function(v)
                out[#out + 1] = v
                return #out >= c
            end)
        end
        return arr(out, #out)
    end)
    defm(Range, "last", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 then
            if self[2] == nil then R.raise(R.RangeError, "cannot get the last element of endless range") end
            return self[2]
        end
        local list = R.range_to_list(self)
        local c = to_int(count)
        local out = {}
        for i = math.max(1, #list - c + 1), #list do out[#out + 1] = list[i] end
        return arr(out, #out)
    end)
    defm(Range, "min", function(self, blk, n, count)
        if blk or n > 0 then return Enumerable["#m"].min(self, blk, n, count) end
        local lo, hi, excl = self[1], self[2], self[3]
        if hi ~= nil then
            local c = R.cmp_int(send1(lo, "<=>", hi))
            if c > 0 or (excl and c == 0) then return nil end
        end
        return lo
    end)
    defm(Range, "max", function(self, blk, n, count)
        if blk or n > 0 then return Enumerable["#m"].max(self, blk, n, count) end
        local lo, hi, excl = self[1], self[2], self[3]
        if hi == nil then R.raise(R.RangeError, "cannot get the maximum of endless range") end
        local c = R.cmp_int(send1(lo, "<=>", hi))
        if c > 0 or (excl and c == 0) then return nil end
        if excl then
            if type(hi) ~= "number" then R.raise(R.TypeError, "cannot exclude non Integer end value") end
            return hi - 1
        end
        return hi
    end)
    defm(Range, "minmax", function(self, blk)
        return arr({ Range["#m"].min(self, blk, 0), Range["#m"].max(self, blk, 0) }, 2)
    end)
    defm(Range, "sum", function(self, blk, n, init)
        local lo, hi, excl = self[1], self[2], self[3]
        if blk == nil and type(lo) == "number" and type(hi) == "number" and (n == 0 or type(init) == "number") then
            local last = excl and hi - 1 or hi
            local base = n == 1 and init or 0
            if last < lo then return base end
            local s = R.mul(R.add(lo, last), R.add(R.sub(last, lo), 1))
            return R.add(base, R.div(s, 2))
        end
        return Enumerable["#m"].sum(self, blk, n, init)
    end)
    local function range_step(self, blk, n, step)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local s = n == 1 and step or 1
        if blk == nil then return R.enum_for(self, "step", n, step) end
        local lo, hi, excl = self[1], self[2], self[3]
        local floaty = R.is_float(lo) or R.is_float(hi) or R.is_float(s)
        local ns = R.to_lua_number(s)
        if ns == 0 then R.raise(R.ArgumentError, "step can't be 0") end
        if ns < 0 then R.raise(R.ArgumentError, "step can't be negative") end
        if num(lo) and (hi == nil or num(hi)) then
            local a, b = num(lo), hi == nil and huge or num(hi)
            if floaty then
                local count = floor((b - a) / ns + 1e-9)
                for i = 0, count do
                    local v = a + i * ns
                    if excl and v >= b then break end
                    blk(nil, nil, 1, R.float(v))
                end
            else
                local v = a
                while v < b or (not excl and v == b) do
                    blk(nil, nil, 1, v)
                    v = v + ns
                end
            end
            return self
        end
        local i = 0
        range_each(self, function(v)
            if i % ns == 0 then blk(nil, nil, 1, v) end
            i = i + 1
        end)
        return self
    end
    defm(Range, "step", range_step)
    defm(Range, "%", range_step)
    defm(Range, "dup", function(self) return make_range(self[1], self[2], self[3]) end)

    local STOP = {}

    local function each_elem(obj, fn)
        if is_array(obj) and getmetatable(obj) == ArrayMT then
            local i = 1
            while i <= obj.n do
                if fn(obj[i]) then return end
                i = i + 1
            end
            return
        end
        if is_range(obj) and getmetatable(obj) == RangeMT then
            range_each(obj, fn)
            return
        end
        local tag = {}
        local blk = function(_, _, n, ...)
            local x
            if n == 1 then
                x = ...
            elseif n == 0 then
                x = nil
            else
                x = arr({ ... }, n)
            end
            if fn(x) then error(setmetatable({ tag, STOP }, R.SIGNAL), 0) end
        end
        local ok, err = pcall(R.send_blk, obj, "each", blk)
        if not ok then
            if type(err) == "table" and getmetatable(err) == R.SIGNAL and err[1] == tag then return end
            error(err, 0)
        end
    end
    R.each_elem = each_elem

    local function to_list(obj)
        if is_array(obj) then
            local out = {}
            for i = 1, obj.n do out[i] = obj[i] end
            return out, obj.n
        end
        local out = {}
        local n = 0
        each_elem(obj, function(x)
            n = n + 1
            out[n] = x
        end)
        return out, n
    end
    R.enum_to_list = to_list

    local function y1(blk, x) return blk(nil, nil, 1, x) end

    local E = Enumerable
    defm(E, "to_a", function(self)
        local list, n = to_list(self)
        return arr(list, n)
    end)
    defm(E, "entries", E["#m"].to_a)
    defm(E, "map", function(self, blk)
        if blk == nil then return R.enum_for(self, "map", 0) end
        local out, n = {}, 0
        each_elem(self, function(x)
            n = n + 1
            out[n] = y1(blk, x)
        end)
        return arr(out, n)
    end)
    defm(E, "collect", E["#m"].map)
    defm(E, "flat_map", function(self, blk)
        if blk == nil then return R.enum_for(self, "flat_map", 0) end
        local out, n = {}, 0
        each_elem(self, function(x)
            local r = y1(blk, x)
            if is_array(r) then
                for i = 1, r.n do
                    n = n + 1
                    out[n] = r[i]
                end
            else
                n = n + 1
                out[n] = r
            end
        end)
        return arr(out, n)
    end)
    defm(E, "collect_concat", E["#m"].flat_map)
    local function filter(keep)
        return function(self, blk)
            if blk == nil then return R.enum_for(self, keep and "select" or "reject", 0) end
            local out, n = {}, 0
            each_elem(self, function(x)
                if truthy(y1(blk, x)) == keep then
                    n = n + 1
                    out[n] = x
                end
            end)
            return arr(out, n)
        end
    end
    defm(E, "select", filter(true))
    defm(E, "filter", filter(true))
    defm(E, "find_all", filter(true))
    defm(E, "reject", filter(false))
    defm(E, "filter_map", function(self, blk)
        if blk == nil then return R.enum_for(self, "filter_map", 0) end
        local out, n = {}, 0
        each_elem(self, function(x)
            local r = y1(blk, x)
            if truthy(r) then
                n = n + 1
                out[n] = r
            end
        end)
        return arr(out, n)
    end)
    defm(E, "find", function(self, blk, n, ifnone)
        if blk == nil then return R.enum_for(self, "find", 0) end
        local found = nil
        local hit = false
        each_elem(self, function(x)
            if truthy(y1(blk, x)) then
                found = x
                hit = true
                return true
            end
        end)
        if not hit and n == 1 and ifnone ~= nil then return send(ifnone, "call") end
        return found
    end)
    defm(E, "detect", E["#m"].find)
    defm(E, "find_index", function(self, blk, n, value)
        local i = 0
        local found = nil
        each_elem(self, function(x)
            local hit
            if n == 1 then hit = eq(x, value) else hit = truthy(y1(blk, x)) end
            if hit then
                found = i
                return true
            end
            i = i + 1
        end)
        return found
    end)
    defm(E, "each_with_index", function(self, blk, n, ...)
        if blk == nil then return R.enum_for(self, "each_with_index", 0) end
        local i = 0
        local inner = function(_, _, m, ...)
            local x
            if m == 1 then x = ... elseif m == 0 then x = nil else x = arr({ ... }, m) end
            blk(nil, nil, 2, x, i)
            i = i + 1
        end
        R.send_public_n(self, "each", inner, n, ...)
        return self
    end)
    defm(E, "each_with_object", function(self, blk, n, memo)
        if n ~= 1 then n = argn(n, 1, 1) end
        if blk == nil then return R.enum_for(self, "each_with_object", 1, memo) end
        each_elem(self, function(x) blk(nil, nil, 2, x, memo) end)
        return memo
    end)
    defm(E, "each_entry", function(self, blk)
        each_elem(self, function(x) y1(blk, x) end)
        return self
    end)
    defm(E, "inject", function(self, blk, n, a, b)
        local op, acc, have = nil, nil, false
        if n == 2 then
            acc, have, op = a, true, R.sym_name(b)
        elseif n == 1 and blk == nil then
            op = R.sym_name(a)
        elseif n == 1 then
            acc, have = a, true
        end
        each_elem(self, function(x)
            if not have then
                acc, have = x, true
            elseif op then
                acc = send1(acc, op, x)
            else
                acc = blk(nil, nil, 2, acc, x)
            end
        end)
        return acc
    end)
    defm(E, "reduce", E["#m"].inject)
    defm(E, "sum", function(self, blk, n, init)
        local list, k = to_list(self)
        local a = arr(list, k)
        if n == 1 then return R.send_blk(a, "sum", blk, init) end
        return R.send_blk(a, "sum", blk)
    end)
    defm(E, "count", function(self, blk, n, value)
        local c = 0
        each_elem(self, function(x)
            if n == 1 then
                if eq(x, value) then c = c + 1 end
            elseif blk then
                if truthy(y1(blk, x)) then c = c + 1 end
            else
                c = c + 1
            end
        end)
        return c
    end)
    local function via_array(name)
        return function(self, blk, n, ...)
            local list, k = to_list(self)
            return R.send_public_n(arr(list, k), name, blk, n, ...)
        end
    end
    for _, name in next, { "min", "max", "minmax", "sort", "sort_by", "uniq", "tally", "group_by", "partition",
        "each_slice", "each_cons", "zip", "take", "drop", "take_while", "drop_while", "chunk_while", "slice_when",
        "min_by", "max_by", "minmax_by", "to_h", "cycle", "compact", "reverse_each", "chunk",
    } do
        defm(E, name, via_array(name))
    end
    defm(E, "include?", function(self, _, n, value)
        if n ~= 1 then n = argn(n, 1, 1) end
        local found = false
        each_elem(self, function(x)
            if eq(x, value) then
                found = true
                return true
            end
        end)
        return found
    end)
    defm(E, "member?", E["#m"]["include?"])
    defm(E, "first", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 then
            local result = nil
            each_elem(self, function(x)
                result = x
                return true
            end)
            return result
        end
        local c = to_int(count)
        if c < 0 then R.raise(R.ArgumentError, "attempt to take negative size") end
        local out = {}
        if c > 0 then
            each_elem(self, function(x)
                out[#out + 1] = x
                return #out >= c
            end)
        end
        return arr(out, #out)
    end)
    local function predicate(kind)
        return function(self, blk, n, pattern)
            local result = kind ~= "any"
            each_elem(self, function(x)
                local hit
                if n == 1 then hit = R.eqq(pattern, x) elseif blk then hit = truthy(y1(blk, x)) else hit = truthy(x) end
                if kind == "any" and hit then
                    result = true
                    return true
                elseif kind == "all" and not hit then
                    result = false
                    return true
                elseif kind == "none" and hit then
                    result = false
                    return true
                end
            end)
            return result
        end
    end
    defm(E, "any?", predicate("any"))
    defm(E, "all?", predicate("all"))
    defm(E, "none?", predicate("none"))
    defm(E, "lazy", function(self) return R.make_lazy(self, {}) end)
    defm(E, "chain", function(self, _, n, ...)
        local parts = { self, ... }
        local count = (n < 0 and -n or n) + 1
        return R.make_generator(function(yield)
            for i = 1, count do each_elem(parts[i], function(x) yield(x) end) end
        end)
    end)

    local function arr_list(self) return self, self.n end

    defm(Array, "tally", function(self, _, n, into)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local h = n == 1 and into or R.hash_new()
        local list, k = arr_list(self)
        for i = 1, k do
            local x = list[i]
            local c = R.hash_get_none(h, x)
            R.hash_set(h, x, (c == R.NONE and 0 or c) + 1)
        end
        return h
    end)
    defm(Array, "group_by", function(self, blk)
        if blk == nil then return R.enum_for(self, "group_by", 0) end
        local h = R.hash_new()
        for i = 1, self.n do
            local x = self[i]
            local key = y1(blk, x)
            local list = R.hash_get_none(h, key)
            if list == R.NONE then
                list = arr({}, 0)
                R.hash_set(h, key, list)
            end
            list.n = list.n + 1
            list[list.n] = x
        end
        return h
    end)
    defm(Array, "partition", function(self, blk)
        if blk == nil then return R.enum_for(self, "partition", 0) end
        local yes, no = {}, {}
        for i = 1, self.n do
            local x = self[i]
            if truthy(y1(blk, x)) then yes[#yes + 1] = x else no[#no + 1] = x end
        end
        return arr({ arr(yes, #yes), arr(no, #no) }, 2)
    end)
    defm(Array, "each_slice", function(self, blk, n, size)
        if n ~= 1 then n = argn(n, 1, 1) end
        local s = to_int(size)
        if s <= 0 then R.raise(R.ArgumentError, "invalid slice size") end
        local slices = {}
        for i = 1, self.n, s do
            local part = {}
            for j = i, math.min(i + s - 1, self.n) do part[#part + 1] = self[j] end
            slices[#slices + 1] = arr(part, #part)
        end
        if blk == nil then return R.enum_from_list(self, "each_slice", slices, #slices) end
        for i = 1, #slices do y1(blk, slices[i]) end
        return self
    end)
    defm(Array, "each_cons", function(self, blk, n, size)
        if n ~= 1 then n = argn(n, 1, 1) end
        local s = to_int(size)
        if s <= 0 then R.raise(R.ArgumentError, "invalid size") end
        local out = {}
        for i = 1, self.n - s + 1 do
            local part = {}
            for j = i, i + s - 1 do part[#part + 1] = self[j] end
            out[#out + 1] = arr(part, s)
        end
        if blk == nil then return R.enum_from_list(self, "each_cons", out, #out) end
        for i = 1, #out do y1(blk, out[i]) end
        return self
    end)
    defm(Array, "zip", function(self, blk, n, ...)
        local others = {}
        for i = 1, n < 0 and -n or n do
            local o = select(i, ...)
            if is_array(o) then
                others[i] = o
            else
                local list, k = to_list(o)
                others[i] = arr(list, k)
            end
        end
        local out = {}
        for i = 1, self.n do
            local tuple = { self[i] }
            for j = 1, #others do tuple[j + 1] = others[j][i] end
            out[i] = arr(tuple, #others + 1)
        end
        if blk then
            for i = 1, self.n do y1(blk, out[i]) end
            return nil
        end
        return arr(out, self.n)
    end)
    defm(Array, "take_while", function(self, blk)
        if blk == nil then return R.enum_for(self, "take_while", 0) end
        local out = {}
        for i = 1, self.n do
            if not truthy(y1(blk, self[i])) then break end
            out[i] = self[i]
        end
        return arr(out, #out)
    end)
    defm(Array, "drop_while", function(self, blk)
        if blk == nil then return R.enum_for(self, "drop_while", 0) end
        local out = {}
        local dropping = true
        for i = 1, self.n do
            if dropping and not truthy(y1(blk, self[i])) then dropping = false end
            if not dropping then out[#out + 1] = self[i] end
        end
        return arr(out, #out)
    end)
    local function chunk_by(self, blk, split_when)
        local out = {}
        if self.n == 0 then return arr(out, 0) end
        local current = { self[1] }
        for i = 2, self.n do
            local r = truthy(blk(nil, nil, 2, self[i - 1], self[i]))
            if r == split_when then
                out[#out + 1] = arr(current, #current)
                current = {}
            end
            current[#current + 1] = self[i]
        end
        out[#out + 1] = arr(current, #current)
        return arr(out, #out)
    end
    defm(Array, "chunk_while", function(self, blk) return chunk_by(self, blk, false) end)
    defm(Array, "slice_when", function(self, blk) return chunk_by(self, blk, true) end)
    defm(Array, "chunk", function(self, blk)
        local out = {}
        local current, key = nil, nil
        for i = 1, self.n do
            local k = y1(blk, self[i])
            if current and eq(k, key) then
                current[#current + 1] = self[i]
            else
                if current then out[#out + 1] = arr({ key, arr(current, #current) }, 2) end
                current, key = { self[i] }, k
            end
        end
        if current then out[#out + 1] = arr({ key, arr(current, #current) }, 2) end
        return arr(out, #out)
    end)
    local function by(sign)
        return function(self, blk, n, count)
            if blk == nil then return R.enum_for(self, sign < 0 and "max_by" or "min_by", 0) end
            if n == 1 then
                local list = R.sorted_by(self, self.n, blk)
                local c = to_int(count)
                local out = {}
                for i = 1, math.min(c, self.n) do out[i] = sign > 0 and list[i] or list[self.n - i + 1] end
                return arr(out, #out)
            end
            local best, bestkey = nil, nil
            for i = 1, self.n do
                local x = self[i]
                local key = y1(blk, x)
                if i == 1 or R.cmp(key, bestkey) * sign < 0 then best, bestkey = x, key end
            end
            return best
        end
    end
    defm(Array, "min_by", by(1))
    defm(Array, "max_by", by(-1))
    defm(Array, "minmax_by", function(self, blk)
        return arr({ by(1)(self, blk, 0), by(-1)(self, blk, 0) }, 2)
    end)
    defm(Array, "sort_by", function(self, blk)
        if blk == nil then return R.enum_for(self, "sort_by", 0) end
        local out = R.sorted_by(self, self.n, blk)
        return arr(out, self.n)
    end)
    defm(Array, "each_with_object", function(self, blk, n, memo)
        if n ~= 1 then n = argn(n, 1, 1) end
        if blk == nil then return R.enum_for(self, "each_with_object", 1, memo) end
        for i = 1, self.n do blk(nil, nil, 2, self[i], memo) end
        return memo
    end)
    defm(Array, "inject", function(self, blk, n, a, b)
        local op, acc, start = nil, nil, 1
        if n == 2 then
            acc, op = a, R.sym_name(b)
        elseif n == 1 and blk == nil then
            op = R.sym_name(a)
            if self.n == 0 then return nil end
            acc = self[1]
            start = 2
        elseif n == 1 then
            acc = a
        else
            if self.n == 0 then return nil end
            acc = self[1]
            start = 2
        end
        if op == "+" then
            for i = start, self.n do
                local x = self[i]
                if type(acc) == "number" and type(x) == "number" then acc = acc + x else acc = send1(acc, "+", x) end
            end
            return acc
        end
        for i = start, self.n do
            if op then acc = send1(acc, op, self[i]) else acc = blk(nil, nil, 2, acc, self[i]) end
        end
        return acc
    end)
    defm(Array, "reduce", Array["#m"].inject)
    defm(Array, "flat_map", function(self, blk)
        if blk == nil then return R.enum_for(self, "flat_map", 0) end
        local out, n = {}, 0
        for i = 1, self.n do
            local r = y1(blk, self[i])
            if is_array(r) then
                for j = 1, r.n do
                    n = n + 1
                    out[n] = r[j]
                end
            else
                n = n + 1
                out[n] = r
            end
        end
        return arr(out, n)
    end)
    defm(Array, "collect_concat", Array["#m"].flat_map)
    defm(Array, "filter_map", function(self, blk)
        if blk == nil then return R.enum_for(self, "filter_map", 0) end
        local out, n = {}, 0
        for i = 1, self.n do
            local r = y1(blk, self[i])
            if truthy(r) then
                n = n + 1
                out[n] = r
            end
        end
        return arr(out, n)
    end)
    defm(Array, "find", function(self, blk, n, ifnone)
        if blk == nil then return R.enum_for(self, "find", 0) end
        for i = 1, self.n do
            if truthy(y1(blk, self[i])) then return self[i] end
        end
        if n == 1 and ifnone ~= nil then return send(ifnone, "call") end
        return nil
    end)
    defm(Array, "detect", Array["#m"].find)
    defm(Array, "find_all", Array["#m"].select)
    defm(Array, "each_entry", Array["#m"].each)
    defm(Array, "lazy", function(self) return R.make_lazy(self, {}) end)
    defm(Array, "one?", function(self, blk, n, pattern)
        local c = 0
        for i = 1, self.n do
            local x = self[i]
            local hit
            if n == 1 then hit = R.eqq(pattern, x) elseif blk then hit = truthy(y1(blk, x)) else hit = truthy(x) end
            if hit then
                c = c + 1
                if c > 1 then return false end
            end
        end
        return c == 1
    end)
    defm(Array, "chain", E["#m"].chain)
    defm(Array, "to_set", function(self) return R.make_set(self) end)
    defm(E, "to_set", function(self)
        local list, k = to_list(self)
        return R.make_set(arr(list, k))
    end)
    defm(E, "one?", function(self, blk, n, pattern)
        local list, k = to_list(self)
        return Array["#m"]["one?"](arr(list, k), blk, n, pattern)
    end)

    local Enumerator = R.defclass("Enumerator", R.Object)
    Enumerator["#inc"][1] = Enumerable
    local Lazy = R.defclass("Lazy", Enumerator, Enumerator)
    local Yielder = R.defclass("Yielder", R.Object, Enumerator)
    R.defclass("Generator", R.Object, Enumerator)
    R.Enumerator = Enumerator

    function R.enum_for(obj, meth, n, ...)
        local count = n < 0 and -n or n
        return setmetatable({ ["#obj"] = obj, ["#em"] = meth, ["#args"] = { n = count, ... } }, R.instance_mt(Enumerator))
    end

    function R.enum_from_list(obj, meth, list, k)
        local items = arr(list, k)
        return setmetatable({ ["#obj"] = items, ["#em"] = "each", ["#args"] = { n = 0 }, ["#label"] = { obj, meth } }, R.instance_mt(Enumerator))
    end

    function R.make_generator(gen)
        return setmetatable({ ["#gen"] = gen }, R.instance_mt(Enumerator))
    end

    local function make_yielder(fn)
        return setmetatable({ ["#yf"] = fn }, R.instance_mt(Yielder))
    end
    defm(Yielder, "<<", function(self, _, _, x)
        self["#yf"](1, x)
        return self
    end)
    defm(Yielder, "yield", function(self, _, n, ...)
        return self["#yf"](n, ...)
    end)
    defm(Yielder, "call", Yielder["#m"].yield)
    defm(Yielder, "to_proc", function(self)
        return make_proc(function(_, _, n, ...) return self["#yf"](n, ...) end, true)
    end)

    local function enum_run(self, blk)
        local gen = self["#gen"]
        if gen then
            return gen(function(x) return blk(nil, nil, 1, x) end, blk)
        end
        local block = self["#block"]
        if block then
            local y = make_yielder(function(n, ...) return blk(nil, nil, n, ...) end)
            return block(nil, nil, 1, y)
        end
        local args = self["#args"]
        return R.send_public_n(self["#obj"], self["#em"], blk, args.n, tunpack(args, 1, args.n))
    end
    R.enum_run = enum_run

    defs(Enumerator, "new", function(cls, blk, n, size)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if blk == nil then R.raise(R.ArgumentError, "no block given") end
        return setmetatable({ ["#block"] = blk, ["#size"] = size }, R.instance_mt(cls))
    end)
    defm(Enumerator, "each", function(self, blk, n, ...)
        if blk == nil and n == 0 then return self end
        if n > 0 then
            local args = self["#args"]
            local merged = { n = args.n + n }
            for i = 1, args.n do merged[i] = args[i] end
            for i = 1, n do merged[args.n + i] = select(i, ...) end
            local copy = R.enum_for(self["#obj"], self["#em"], 0)
            copy["#args"] = merged
            if blk == nil then return copy end
            return enum_run(copy, blk)
        end
        return enum_run(self, blk)
    end)
    defm(Enumerator, "size", function(self)
        local size = self["#size"]
        if size ~= nil then
            if is_proc(size) then return send(size, "call") end
            return size
        end
        local obj, meth = self["#obj"], self["#em"]
        if obj == nil then return nil end
        if meth == "each" or meth == "map" or meth == "each_with_index" or meth == "select" or meth == "reject" or meth == "filter_map"
            or meth == "flat_map" or meth == "each_index" or meth == "collect" then
            if is_array(obj) then return obj.n end
            if is_hash(obj) then return R.hash_size(obj) end
            if is_range(obj) then return R.send(obj, "size") end
        end
        if meth == "times" and type(obj) == "number" then return obj > 0 and obj or 0 end
        if meth == "loop" then return R.float(huge) end
        return nil
    end)
    defm(Enumerator, "with_index", function(self, blk, n, offset)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local start = (n == 1 and offset ~= nil) and to_int(offset) or 0
        if blk == nil then
            return R.make_generator(function(yield)
                local i = start
                return enum_run(self, function(_, _, m, ...)
                    local x
                    if m == 1 then x = ... elseif m == 0 then x = nil else x = arr({ ... }, m) end
                    local r = yield(arr({ x, i }, 2))
                    i = i + 1
                    return r
                end)
            end)
        end
        local i = start
        return enum_run(self, function(_, _, m, ...)
            local x
            if m == 1 then x = ... elseif m == 0 then x = nil else x = arr({ ... }, m) end
            local r = blk(nil, nil, 2, x, i)
            i = i + 1
            return r
        end)
    end)
    defm(Enumerator, "each_with_index", function(self, blk)
        return Enumerator["#m"].with_index(self, blk, 0)
    end)
    defm(Enumerator, "with_object", function(self, blk, n, memo)
        if n ~= 1 then n = argn(n, 1, 1) end
        enum_run(self, function(_, _, m, ...)
            local x
            if m == 1 then x = ... elseif m == 0 then x = nil else x = arr({ ... }, m) end
            return blk(nil, nil, 2, x, memo)
        end)
        return memo
    end)
    defm(Enumerator, "each_with_object", Enumerator["#m"].with_object)
    defm(Enumerator, "inspect", function(self)
        local label = self["#label"]
        if label then return str("#<Enumerator: " .. inspect(label[1]) .. ":" .. label[2] .. ">") end
        if self["#obj"] ~= nil then
            local args = self["#args"]
            local parts = {}
            for i = 1, args.n do parts[i] = inspect(args[i]) end
            local a = #parts > 0 and "(" .. tconcat(parts, ", ") .. ")" or ""
            return str("#<Enumerator: " .. inspect(self["#obj"]) .. ":" .. self["#em"] .. a .. ">")
        end
        return str("#<Enumerator: #<Enumerator::Generator:" .. R.address(self) .. ">:each>")
    end)
    defm(Enumerator, "to_s", Enumerator["#m"].inspect)

    local function enum_state(self)
        local st = rawget(R.fields(self), "#st")
        if st == nil then
            local co = co_create(function()
                local r = enum_run(self, function(_, _, n, ...)
                    return co_yield(MARK, n, ...)
                end)
                return MARK, -1, r
            end)
            st = { co = co, buffer = nil, done = false }
            self["#st"] = st
        end
        return st
    end

    local function enum_advance(st)
        local args = nil
        while true do
            local res
            if args then
                res = tpack(co_resume(st.co, tunpack(args, 1, args.n)))
            else
                res = tpack(co_resume(st.co))
            end
            if not res[1] then
                st.done = true
                error(res[2], 0)
            end
            if co_status(st.co) == "dead" then
                st.done = true
                st.result = res[4]
                return nil
            end
            if res[2] == MARK then
                local n = res[3]
                local x
                if n == 1 then x = res[4] elseif n == 0 then x = nil else x = arr({ tunpack(res, 4, 3 + n) }, n) end
                return { x }
            end
            args = tpack(co_yield(tunpack(res, 2, res.n)))
        end
    end

    local function stop_iteration(st)
        local e = R.exc_new(R.StopIteration, str("iteration reached an end"))
        e["@result"] = st.result
        R.raise_exc(e, 3)
    end

    defm(Enumerator, "next", function(self)
        local st = enum_state(self)
        if st.buffer then
            local v = st.buffer
            st.buffer = nil
            return v[1]
        end
        if st.done then stop_iteration(st) end
        local v = enum_advance(st)
        if not v then stop_iteration(st) end
        return v[1]
    end)
    defm(Enumerator, "peek", function(self)
        local st = enum_state(self)
        if st.buffer then return st.buffer[1] end
        if st.done then stop_iteration(st) end
        local v = enum_advance(st)
        if not v then stop_iteration(st) end
        st.buffer = v
        return v[1]
    end)
    defm(Enumerator, "rewind", function(self)
        self["#st"] = nil
        return self
    end)
    defm(Enumerator, "take", function(self, _, n, count)
        if n ~= 1 then n = argn(n, 1, 1) end
        local c = to_int(count)
        local out = {}
        if c > 0 then
            each_elem(self, function(x)
                out[#out + 1] = x
                return #out >= c
            end)
        end
        return arr(out, #out)
    end)
    defm(Enumerator, "+", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return E["#m"].chain(self, nil, 1, other)
    end)

    function R.make_lazy(source, ops)
        return setmetatable({ ["#src"] = source, ["#ops"] = ops }, R.instance_mt(Lazy))
    end

    local function lazy_with(self, op)
        local ops = {}
        for i, o in next, self["#ops"] do ops[i] = o end
        ops[#ops + 1] = op
        return R.make_lazy(self["#src"], ops)
    end

    local function lazy_run(self, sink)
        local ops = self["#ops"]
        local state = {}
        for i = 1, #ops do state[i] = {} end
        local stopped = false
        local function push(i, x)
            if i > #ops then
                if sink(x) then stopped = true end
                return stopped
            end
            local op = ops[i]
            local kind = op[1]
            local st = state[i]
            if kind == "map" then
                return push(i + 1, y1(op[2], x))
            elseif kind == "select" then
                if truthy(y1(op[2], x)) then return push(i + 1, x) end
            elseif kind == "reject" then
                if not truthy(y1(op[2], x)) then return push(i + 1, x) end
            elseif kind == "filter_map" then
                local r = y1(op[2], x)
                if truthy(r) then return push(i + 1, r) end
            elseif kind == "take_while" then
                if truthy(y1(op[2], x)) then return push(i + 1, x) end
                stopped = true
                return true
            elseif kind == "drop_while" then
                if st.dropping == nil then st.dropping = true end
                if st.dropping and truthy(y1(op[2], x)) then return false end
                st.dropping = false
                return push(i + 1, x)
            elseif kind == "take" then
                st.count = (st.count or 0) + 1
                if st.count > op[2] then
                    stopped = true
                    return true
                end
                local r = push(i + 1, x)
                if st.count >= op[2] then
                    stopped = true
                    return true
                end
                return r
            elseif kind == "drop" then
                st.count = (st.count or 0) + 1
                if st.count > op[2] then return push(i + 1, x) end
            elseif kind == "flat_map" then
                local r = y1(op[2], x)
                if is_array(r) then
                    for j = 1, r.n do if push(i + 1, r[j]) then return true end end
                    return false
                end
                return push(i + 1, r)
            elseif kind == "with_index" then
                st.i = st.i or op[2]
                local idx = st.i
                st.i = st.i + 1
                if op[3] then return push(i + 1, op[3](nil, nil, 2, x, idx)) end
                return push(i + 1, arr({ x, idx }, 2))
            elseif kind == "uniq" then
                st.seen = st.seen or {}
                local key = R.hkey(op[2] and y1(op[2], x) or x)
                if st.seen[key] then return false end
                st.seen[key] = true
                return push(i + 1, x)
            elseif kind == "compact" then
                if x ~= nil then return push(i + 1, x) end
            end
            return false
        end
        local take0 = false
        for i = 1, #ops do if ops[i][1] == "take" and ops[i][2] == 0 then take0 = true end end
        if take0 then return end
        each_elem(self["#src"], function(x) return push(1, x) end)
    end

    defm(Lazy, "map", function(self, blk) return lazy_with(self, { "map", blk }) end)
    defm(Lazy, "collect", Lazy["#m"].map)
    defm(Lazy, "select", function(self, blk) return lazy_with(self, { "select", blk }) end)
    defm(Lazy, "filter", Lazy["#m"].select)
    defm(Lazy, "reject", function(self, blk) return lazy_with(self, { "reject", blk }) end)
    defm(Lazy, "filter_map", function(self, blk) return lazy_with(self, { "filter_map", blk }) end)
    defm(Lazy, "flat_map", function(self, blk) return lazy_with(self, { "flat_map", blk }) end)
    defm(Lazy, "take_while", function(self, blk) return lazy_with(self, { "take_while", blk }) end)
    defm(Lazy, "drop_while", function(self, blk) return lazy_with(self, { "drop_while", blk }) end)
    defm(Lazy, "take", function(self, _, n, count)
        if n ~= 1 then n = argn(n, 1, 1) end
        return lazy_with(self, { "take", to_int(count) })
    end)
    defm(Lazy, "drop", function(self, _, n, count)
        if n ~= 1 then n = argn(n, 1, 1) end
        return lazy_with(self, { "drop", to_int(count) })
    end)
    defm(Lazy, "with_index", function(self, blk, n, offset)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        return lazy_with(self, { "with_index", n == 1 and to_int(offset) or 0, blk })
    end)
    defm(Lazy, "each_with_index", function(self, blk) return lazy_with(self, { "with_index", 0, blk }) end)
    defm(Lazy, "uniq", function(self, blk) return lazy_with(self, { "uniq", blk }) end)
    defm(Lazy, "compact", function(self) return lazy_with(self, { "compact" }) end)
    defm(Lazy, "lazy", function(self) return self end)
    defm(Lazy, "each", function(self, blk)
        if blk == nil then return self end
        lazy_run(self, function(x)
            y1(blk, x)
            return false
        end)
        return self
    end)
    local function lazy_force(self)
        local out = {}
        lazy_run(self, function(x)
            out[#out + 1] = x
            return false
        end)
        return arr(out, #out)
    end
    defm(Lazy, "force", lazy_force)
    defm(Lazy, "to_a", lazy_force)
    defm(Lazy, "first", function(self, _, n, count)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        local c = n == 1 and to_int(count) or 1
        local out = {}
        if c > 0 then
            lazy_run(self, function(x)
                out[#out + 1] = x
                return #out >= c
            end)
        end
        if n == 0 then return out[1] end
        return arr(out, #out)
    end)
    defm(Lazy, "eager", function(self) return lazy_force(self) end)
    defm(Lazy, "inspect", function(self)
        return str("#<Enumerator::Lazy: " .. inspect(self["#src"]) .. ">")
    end)
    defm(Lazy, "include?", function(self, _, _, value)
        local found = false
        lazy_run(self, function(x)
            if eq(x, value) then
                found = true
                return true
            end
            return false
        end)
        return found
    end)

    local array_each, hash_each, range_each_m, int_times, int_upto, int_downto, str_each_char

    local function co_iter(obj, meth, np, args)
        local co = co_create(function()
            return R.send_public_n(obj, meth, function(_, _, n, ...) return co_yield(MARK, n, ...) end, args.n, tunpack(args, 1, args.n))
        end)
        local i = 0
        local pending = nil
        return function()
            while true do
                local res
                if pending then
                    res = tpack(co_resume(co, tunpack(pending, 1, pending.n)))
                    pending = nil
                else
                    res = tpack(co_resume(co))
                end
                if not res[1] then error(res[2], 0) end
                if co_status(co) == "dead" then R.it_ret = res[2] return nil end
                if res[2] == MARK then
                    i = i + 1
                    local n = res[3]
                    if np >= 2 and n == 1 then
                        local a = R.ary(res[4])
                        if a then return i, tunpack(a, 1, np) end
                        return i, res[4]
                    end
                    if np <= 1 and n > 1 then return i, arr({ tunpack(res, 4, 3 + n) }, n) end
                    return i, tunpack(res, 4, 3 + (n > np and n or np))
                end
                pending = tpack(co_yield(tunpack(res, 2, res.n)))
            end
        end
    end

    local function method_of(x, name)
        return (R.M[type(x)] or x)[name]
    end

    function R.it_each(obj, np)
        if type(obj) == "table" then
            local mt = getmetatable(obj)
            if (mt == ArrayMT or (mt and mt.class and is_a(obj, Array))) and method_of(obj, "each") == array_each then
                local i = 0
                if np <= 1 then
                    return function()
                        i = i + 1
                        if i > obj.n then R.it_ret = obj return nil end
                        return i, obj[i]
                    end
                end
                return function()
                    i = i + 1
                    if i > obj.n then R.it_ret = obj return nil end
                    local x = obj[i]
                    local a = R.ary(x)
                    if a then return i, tunpack(a, 1, np) end
                    return i, x
                end
            end
            if (mt == HashMT or (mt and mt.class and is_hash(obj))) and method_of(obj, "each") == hash_each then
                local i = 0
                local count = 0
                return function()
                    while true do
                        i = i + 1
                        if i > obj.hn then R.it_ret = obj return nil end
                        local k = obj.hk[i]
                        if k ~= R.TOMB then
                            count = count + 1
                            if np >= 2 then return count, k, obj.hv[i] end
                            return count, R.pair(k, obj.hv[i])
                        end
                    end
                end
            end
            if mt == RangeMT and method_of(obj, "each") == range_each_m and type(obj[1]) == "number" and (type(obj[2]) == "number" or obj[2] == nil) then
                local i = obj[1] - 1
                local last = obj[2] == nil and huge or (obj[3] and obj[2] - 1 or obj[2])
                local count = 0
                return function()
                    i = i + 1
                    if i > last then R.it_ret = obj return nil end
                    count = count + 1
                    return count, i
                end
            end
        end
        return co_iter(obj, "each", np, { n = 0 })
    end

    function R.it_each_index(obj, np)
        if is_array(obj) and method_of(obj, "each_with_index") == R.Array["#m"].each_with_index then
            local i = 0
            return function()
                i = i + 1
                if i > obj.n then R.it_ret = obj return nil end
                return i, obj[i], i - 1
            end
        end
        return co_iter(obj, "each_with_index", 2, { n = 0 })
    end

    function R.it_times(n, np)
        if type(n) == "number" and method_of(n, "times") == int_times then
            local i = -1
            return function()
                i = i + 1
                if i >= n then R.it_ret = n return nil end
                return i + 1, i
            end
        end
        return co_iter(n, "times", np, { n = 0 })
    end

    function R.it_upto(a, b, np)
        if type(a) == "number" and type(b) == "number" and method_of(a, "upto") == int_upto then
            local i = a - 1
            return function()
                i = i + 1
                if i > b then R.it_ret = a return nil end
                return i - a + 1, i
            end
        end
        return co_iter(a, "upto", np, { n = 1, b })
    end

    function R.it_downto(a, b, np)
        if type(a) == "number" and type(b) == "number" and method_of(a, "downto") == int_downto then
            local i = a + 1
            return function()
                i = i - 1
                if i < b then R.it_ret = a return nil end
                return a - i + 1, i
            end
        end
        return co_iter(a, "downto", np, { n = 1, b })
    end

    function R.it_each_char(s, np)
        if type(s) == "table" and getmetatable(s) == StringMT and method_of(s, "each_char") == str_each_char then
            local i = 0
            return function()
                i = i + 1
                local text = sv(s)
                if i > #text then R.it_ret = s return nil end
                return i, str(text:sub(i, i))
            end
        end
        return co_iter(s, "each_char", np, { n = 0 })
    end

    function R.forin(obj)
        return R.it_each(obj, 1)
    end

    function R.finish_enum()
        array_each = R.Array["#m"].each
        hash_each = R.Hash["#m"].each
        range_each_m = Range["#m"].each
        int_times = Integer["#m"].times
        int_upto = Integer["#m"].upto
        int_downto = Integer["#m"].downto
        str_each_char = String["#m"].each_char
    end

    function R.decon(v)
        if is_array(v) then return v end
        if type(v) == "table" and getmetatable(v) and getmetatable(v).class and R.responds(v, "deconstruct", true) then
            local a = R.send_private(v, "deconstruct", nil)
            if not is_array(a) then R.raise(R.TypeError, "deconstruct must return Array") end
            return a
        end
        return nil
    end

    function R.deconk(v, keys)
        if is_hash(v) then return v end
        if type(v) == "table" and getmetatable(v) and getmetatable(v).class and R.responds(v, "deconstruct_keys", true) then
            local k = nil
            if keys then k = arr({ tunpack(keys) }, #keys) end
            local h = R.send_private(v, "deconstruct_keys", nil, k)
            if not is_hash(h) then R.raise(R.TypeError, "deconstruct_keys must return Hash") end
            return h
        end
        return nil
    end

    function R.when_splat(list, v)
        local a = R.to_a(list)
        for i = 1, a.n do
            if R.eqq(a[i], v) then return true end
        end
        return false
    end

    R.STOP = STOP
    R.HashMT_ref = HashMT
end
