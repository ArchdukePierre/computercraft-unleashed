-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- java.util.stream and Optional for the Java runtime.

Streams push elements one at a time through their stages, like the JDK's, so
lazy evaluation, peek, limit and short-circuiting happen in the same order.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local J = require "cc.internal.java.rt"
local int64 = J.int64
local msort = require "cc.internal.managed.sort"

local type, setmetatable, getmetatable = type, setmetatable, getmetatable
local concat = table.concat
local newEx, tostr = J.newEx, J.tostr

local function throw(c, msg) error(newEx(c, msg), 0) end
local function npe() error(J.npe(), 0) end

local function class(name, ifaces)
    local c = J.class(name)
    c.__pendingIfaces = ifaces or {}
    return c
end
local function finish(c, simple)
    local ifaces = c.__pendingIfaces
    c.__pendingIfaces = nil
    J.setup(c, J.Object, ifaces, { kind = "class", name = simple or c.__name:match("([^.$]+)$") })
    return c
end

local Optional = class("java.util.Optional")
J.Optional = Optional
local EMPTY = setmetatable({}, Optional)

function Optional.of(v)
    if v == nil then npe() end
    return setmetatable({ v = v }, Optional)
end
function Optional.ofNullable(v)
    if v == nil then return EMPTY end
    return setmetatable({ v = v }, Optional)
end
function Optional.empty() return EMPTY end
function Optional.isPresent(o) return o.v ~= nil end
function Optional.isEmpty(o) return o.v == nil end
function Optional.get(o)
    if o.v == nil then throw(J.NoSuchElementException, "No value present") end
    return o.v
end
Optional.orElseThrow0 = Optional.get
function Optional.orElse(o, other)
    if o.v ~= nil then return o.v end
    return other
end
function Optional.orElseGet(o, s)
    if o.v ~= nil then return o.v end
    return s()
end
function Optional.orElseThrow(o, s)
    if o.v ~= nil then return o.v end
    error(s(), 0)
end
function Optional.ifPresent(o, f)
    if o.v ~= nil then f(o.v) end
end
function Optional.ifPresentOrElse(o, f, g)
    if o.v ~= nil then f(o.v) else g() end
end
function Optional.map(o, f)
    if o.v == nil then return EMPTY end
    return Optional.ofNullable(f(o.v))
end
function Optional.flatMap(o, f)
    if o.v == nil then return EMPTY end
    local r = f(o.v)
    if r == nil then npe() end
    return r
end
function Optional.filter(o, p)
    if o.v == nil then return o end
    if p(o.v) then return o end
    return EMPTY
end
function Optional.or_(o, s)
    if o.v ~= nil then return o end
    return s()
end
function Optional.stream(o)
    if o.v == nil then return J.Stream.empty() end
    return J.Stream.of({ n = 1, [0] = o.v })
end
function Optional.equals(a, b)
    if getmetatable(b) ~= Optional then return false end
    if a.v == nil then return b.v == nil end
    return b.v ~= nil and J.objeq(a.v, b.v)
end
function Optional.hashCode(o)
    if o.v == nil then return 0 end
    return J.hashCode(o.v)
end
function Optional.toString(o)
    if o.v == nil then return "Optional.empty" end
    return "Optional[" .. tostr(o.v) .. "]"
end
finish(Optional)

local function prim_optional(name, fmtfn)
    local c = class("java.util." .. name)
    local empty = setmetatable({}, c)
    c.of = function(v) return setmetatable({ v = v }, c) end
    c.empty = function() return empty end
    c.isPresent = function(o) return o.v ~= nil end
    c.isEmpty = function(o) return o.v == nil end
    local function get(o)
        if o.v == nil then throw(J.NoSuchElementException, "No value present") end
        return o.v
    end
    c.getAsInt, c.getAsLong, c.getAsDouble, c.orElseThrow0 = get, get, get, get
    c.orElse = function(o, other)
        if o.v ~= nil then return o.v end
        return other
    end
    c.orElseGet = function(o, s)
        if o.v ~= nil then return o.v end
        return s()
    end
    c.orElseThrow = function(o, s)
        if o.v ~= nil then return o.v end
        error(s(), 0)
    end
    c.ifPresent = function(o, f)
        if o.v ~= nil then f(o.v) end
    end
    c.ifPresentOrElse = function(o, f, g)
        if o.v ~= nil then f(o.v) else g() end
    end
    c.equals = function(a, b) return getmetatable(b) == c and a.v == b.v end
    c.hashCode = function(o) return o.v == nil and 0 or J.hashCode(o.v) end
    c.toString = function(o)
        if o.v == nil then return name .. ".empty" end
        return name .. "[" .. fmtfn(o.v) .. "]"
    end
    J[name] = finish(c)
    return c
end
local OptionalInt = prim_optional("OptionalInt", function(v) return string.format("%d", v) end)
local OptionalLong = prim_optional("OptionalLong", function(v) return int64.tostring(v) end)
local OptionalDouble = prim_optional("OptionalDouble", function(v) return J.dtostr(v) end)

local function stats_class(name, kind)
    local c = class("java.util." .. name)
    c.init = function(self)
        self.count, self.sum, self.comp, self.simple = 0, 0, 0, 0
        if kind == "D" then
            self.min, self.max = math.huge, -math.huge
        elseif kind == "J" then
            self.min, self.max = int64.MAX, int64.MIN
        else
            self.min, self.max = 2147483647, -2147483648
        end
        return self
    end
    c.new = function() return c.init(setmetatable({}, c)) end
    c.accept = function(self, v)
        self.count = self.count + 1
        if kind == "D" then
            local tmp = v - self.comp
            local velvel = self.sum + tmp
            self.comp = (velvel - self.sum) - tmp
            self.sum = velvel
            self.simple = self.simple + v
            if v < self.min or v ~= v then self.min = v end
            if v > self.max or v ~= v then self.max = v end
        elseif kind == "J" then
            self.sum = int64.add(self.sum, v)
            if int64.cmp(v, self.min) < 0 then self.min = v end
            if int64.cmp(v, self.max) > 0 then self.max = v end
        else
            self.sum = int64.add(self.sum, v)
            if v < self.min then self.min = v end
            if v > self.max then self.max = v end
        end
    end
    c.getCount = function(self) return self.count end
    c.getSumL = function(self) return self.sum end
    c.getSum = function(self)
        if kind == "D" then return J.finalSum(self.sum, self.comp, self.simple) end
        return self.sum
    end
    c.getMin = function(self) return self.min end
    c.getMax = function(self) return self.max end
    c.getAverage = function(self)
        if self.count == 0 then return 0.0 end
        if kind == "D" then return J.finalSum(self.sum, self.comp, self.simple) / self.count end
        return int64.todouble(self.sum) / self.count
    end
    c.toString = function(self)
        if kind == "D" then
            return J.format("%s{count=%d, sum=%f, min=%f, average=%f, max=%f}", J.arr("[Ljava.lang.Object;", {
                [0] = name, J.box_long(self.count), J.box_double(self:getSum()), J.box_double(self.min),
                J.box_double(self:getAverage()), J.box_double(self.max), }, 6))
        end
        return J.format("%s{count=%d, sum=%d, min=%d, average=%f, max=%d}", J.arr("[Ljava.lang.Object;", {
            [0] = name, J.box_long(self.count), J.box_long(self.sum), kind == "J" and J.box_long(self.min) or self.min,
            J.box_double(self:getAverage()), kind == "J" and J.box_long(self.max) or self.max, }, 6))
    end
    c.__call = function(self, v) return c.accept(self, v) end
    J[name] = finish(c)
    return c
end
local IntStats = stats_class("IntSummaryStatistics", "I")
local LongStats = stats_class("LongSummaryStatistics", "J")
local DoubleStats = stats_class("DoubleSummaryStatistics", "D")

function J.finalSum(sum, comp, simple)
    local tmp = sum - comp
    if tmp ~= tmp and (simple == math.huge or simple == -math.huge) then return simple end
    return tmp
end

local Stream = class("java.util.stream.ReferencePipeline", {})
J.Stream = Stream
J.IntStream, J.LongStream, J.DoubleStream, J.BaseStream = Stream, Stream, Stream, Stream

local function make(src) return setmetatable({ src = src }, Stream) end

local breathe = require("cc.internal.lang_breathe").breathe
local steps = 0

local function run(s, sink)
    if s.used then throw(J.IllegalStateException, "stream has already been operated upon or closed") end
    s.used = true
    s.src(sink)
end

function Stream.of(arr)
    if arr == nil then npe() end
    return make(function(sink)
        for i = 0, arr.n - 1 do
            if sink(arr[i]) then return true end
        end
    end)
end
function Stream.ofNullable(v)
    if v == nil then return Stream.empty() end
    return Stream.of({ n = 1, [0] = v })
end
function Stream.empty() return make(function() end) end
function Stream.range(a, b)
    return make(function(sink)
        for i = a, b - 1 do
            if i % 2048 == 0 then breathe() end
            if sink(i) then return true end
        end
    end)
end
function Stream.rangeL(a, b, closed)
    return make(function(sink)
        local i = a
        while int64.cmp(i, b) < 0 or closed and int64.cmp(i, b) == 0 do
            steps = steps + 1
            if steps > 2048 then
                steps = 0
                breathe()
            end
            if sink(i) then return true end
            i = int64.add(i, 1)
        end
    end)
end
function Stream.iterate(seed, f)
    return make(function(sink)
        local v = seed
        while true do
            steps = steps + 1
            if steps > 2048 then
                steps = 0
                breathe()
            end
            if sink(v) then return true end
            v = f(v)
        end
    end)
end
function Stream.iterate3(seed, has, f)
    return make(function(sink)
        local v = seed
        while has(v) do
            steps = steps + 1
            if steps > 2048 then
                steps = 0
                breathe()
            end
            if sink(v) then return true end
            v = f(v)
        end
    end)
end
function Stream.generate(s)
    return make(function(sink)
        while true do
            steps = steps + 1
            if steps > 2048 then
                steps = 0
                breathe()
            end
            if sink(s()) then return true end
        end
    end)
end
function Stream.concat(a, b)
    return make(function(sink)
        local stopped = false
        run(a, function(v)
            if sink(v) then
                stopped = true
                return true
            end
        end)
        if stopped then return true end
        run(b, sink)
    end)
end

function J.stream(c)
    if c == nil then npe() end
    return make(function(sink)
        for _, v in J.iter(c) do
            if sink(v) then return true end
        end
    end)
end

local function stage(s, wrap)
    return make(function(sink) run(s, wrap(sink)) end)
end

function Stream.filter(s, p)
    return stage(s, function(sink) return function(v) if p(v) then return sink(v) end end end)
end
function Stream.map(s, f)
    return stage(s, function(sink) return function(v) return sink(f(v)) end end)
end
Stream.mapToInt, Stream.mapToLong, Stream.mapToDouble, Stream.mapToObj = Stream.map, Stream.map, Stream.map, Stream.map
function Stream.flatMap(s, f)
    return stage(s, function(sink)
        return function(v)
            local inner = f(v)
            if inner == nil then return end
            local stop = false
            run(inner, function(x)
                steps = steps + 1
                if steps > 2048 then
                    steps = 0
                    breathe()
                end
                if sink(x) then
                    stop = true
                    return true
                end
            end)
            return stop
        end
    end)
end
function Stream.mapMulti(s, f)
    return stage(s, function(sink)
        return function(v)
            local stop = false
            f(v, function(x) if not stop and sink(x) then stop = true end end)
            return stop
        end
    end)
end
function Stream.peek(s, f)
    return stage(s, function(sink) return function(v) f(v) return sink(v) end end)
end
function Stream.limit(s, n)
    if type(n) == "table" then n = int64.todouble(n) end
    if n < 0 then throw(J.IllegalArgumentException, tostr(n)) end
    return make(function(sink)
        if n == 0 then return end
        local count = 0
        run(s, function(v)
            count = count + 1
            if sink(v) then return true end
            if count >= n then return true end
        end)
    end)
end
function Stream.skip(s, n)
    if type(n) == "table" then n = int64.todouble(n) end
    return stage(s, function(sink)
        local count = 0
        return function(v)
            count = count + 1
            if count > n then return sink(v) end
        end
    end)
end
function Stream.takeWhile(s, p)
    return make(function(sink)
        run(s, function(v)
            if not p(v) then return true end
            return sink(v)
        end)
    end)
end
function Stream.dropWhile(s, p)
    return stage(s, function(sink)
        local dropping = true
        return function(v)
            if dropping and p(v) then return end
            dropping = false
            return sink(v)
        end
    end)
end
function Stream.distinct(s)
    return stage(s, function(sink)
        local seen = J.HashSet.init(setmetatable({}, J.HashSet))
        return function(v)
            if seen:add(v) then return sink(v) end
        end
    end)
end

local function natural(a, b)
    if type(a) == "number" and type(b) == "number" then
        if a < b then return -1 elseif a > b then return 1 end
        if a == b then return 0 end
        return J.dcompare(a, b)
    end
    if a == nil or b == nil then npe() end
    return J.compareTo(a, b)
end

local function sorted(s, cmp)
    return make(function(sink)
        local t, n = {}, 0
        run(s, function(v)
            n = n + 1
            t[n] = v
        end)
        msort.sort(t, 1, n, cmp)
        for i = 1, n do
            if sink(t[i]) then return true end
        end
    end)
end
function Stream.sorted(s) return sorted(s, natural) end
function Stream.sortedCmp(s, cmp) return sorted(s, J.comparatorFn(cmp)) end
function Stream.asSame(s) return s end
function Stream.boxedL(s) return Stream.map(s, J.box_long) end
function Stream.boxedD(s) return Stream.map(s, J.box_double) end
function Stream.asDoubleL(s) return Stream.map(s, int64.todouble) end
function Stream.parallel(s) return s end
Stream.sequential, Stream.unordered = Stream.parallel, Stream.parallel
function Stream.isParallel() return false end
function Stream.onClose(s, r)
    s.closers = s.closers or {}
    s.closers[#s.closers + 1] = r
    return s
end
function Stream.close(s)
    for _, r in ipairs(s.closers or {}) do r() end
end

function Stream.forEach(s, f) run(s, function(v) f(v) end) end
function Stream.toList(s)
    local t, n = {}, 0
    run(s, function(v)
        t[n] = v
        n = n + 1
    end)
    return J.immutableList(t, n, false)
end
function Stream.toArray(s)
    local t, n = {}, 0
    run(s, function(v)
        t[n] = v
        n = n + 1
    end)
    return J.arr("[Ljava.lang.Object;", t, n)
end
function Stream.toArrayF(s, gen)
    local t, n = {}, 0
    run(s, function(v)
        t[n] = v
        n = n + 1
    end)
    local a = gen(n)
    for i = 0, n - 1 do a[i] = t[i] end
    return a
end
function Stream.toArrayI(s)
    local t, n = {}, 0
    local sample
    run(s, function(v)
        t[n] = v
        n = n + 1
        sample = v
    end)
    local tag = "[I"
    if type(sample) == "number" and sample % 1 ~= 0 then tag = "[D" end
    if type(sample) == "table" then tag = "[J" end
    return J.arr(s.tag or tag, t, n)
end
function Stream.count(s)
    local n = 0
    run(s, function() n = n + 1 end)
    return n
end
function Stream.reduceIdentity(s, identity, op)
    local acc = identity
    run(s, function(v) acc = op(acc, v) end)
    return acc
end
Stream.reduceIdentityL = Stream.reduceIdentity
local function reduce_opt(s, op)
    local acc, seen = nil, false
    run(s, function(v)
        if seen then acc = op(acc, v) else acc, seen = v, true end
    end)
    return seen, acc
end
function Stream.reduce(s, op)
    local seen, acc = reduce_opt(s, op)
    if not seen then return Optional.empty() end
    return Optional.of(acc)
end
function Stream.reduceI(s, op)
    local seen, acc = reduce_opt(s, op)
    if not seen then return OptionalInt.empty() end
    return OptionalInt.of(acc)
end
function Stream.reduceD(s, op)
    local seen, acc = reduce_opt(s, op)
    if not seen then return OptionalDouble.empty() end
    return OptionalDouble.of(acc)
end
function Stream.reduce3(s, identity, acc)
    local r = identity
    run(s, function(v) r = acc(r, v) end)
    return r
end
function Stream.collect3(s, supplier, acc)
    local r = supplier()
    run(s, function(v) acc(r, v) end)
    return r
end
function Stream.collect(s, collector)
    local state = collector.supplier()
    local accumulate = collector.accumulator
    run(s, function(v) accumulate(state, v) end)
    if collector.finisher then return collector.finisher(state) end
    return state
end
local function extreme(s, cmp, sign)
    local best, seen = nil, false
    run(s, function(v)
        if v == nil then npe() end
        if not seen then
            best, seen = v, true
        elseif cmp(v, best) * sign > 0 then
            best = v
        end
    end)
    return seen, best
end
function Stream.min(s, cmp)
    local seen, v = extreme(s, J.comparatorFn(cmp), -1)
    return seen and Optional.of(v) or Optional.empty()
end
function Stream.max(s, cmp)
    local seen, v = extreme(s, J.comparatorFn(cmp), 1)
    return seen and Optional.of(v) or Optional.empty()
end
function Stream.minI(s)
    local seen, v = extreme(s, natural, -1)
    return seen and OptionalInt.of(v) or OptionalInt.empty()
end
function Stream.maxI(s)
    local seen, v = extreme(s, natural, 1)
    return seen and OptionalInt.of(v) or OptionalInt.empty()
end
local function lcmp(a, b) return int64.cmp(a, b) end
function Stream.minL(s)
    local seen, v = extreme(s, lcmp, -1)
    return seen and OptionalLong.of(v) or OptionalLong.empty()
end
function Stream.maxL(s)
    local seen, v = extreme(s, lcmp, 1)
    return seen and OptionalLong.of(v) or OptionalLong.empty()
end
local function dmin(s, sign)
    local best, seen = nil, false
    run(s, function(v)
        if not seen then
            best, seen = v, true
        elseif v ~= v or best == best and (sign < 0 and v < best or sign > 0 and v > best) then
            best = v
        end
    end)
    return seen and OptionalDouble.of(best) or OptionalDouble.empty()
end
function Stream.minD(s) return dmin(s, -1) end
function Stream.maxD(s) return dmin(s, 1) end
function Stream.sumI(s)
    local sum = 0
    run(s, function(v) sum = J.w(sum + v) end)
    return sum
end
function Stream.sumL(s)
    local sum = 0
    run(s, function(v) sum = int64.add(sum, v) end)
    return sum
end
function Stream.sumD(s)
    local st = DoubleStats.new()
    run(s, function(v) st:accept(v) end)
    return st:getSum()
end
function Stream.average(s)
    local sum, n, isDouble = 0, 0, false
    local st = DoubleStats.new()
    run(s, function(v)
        n = n + 1
        if type(v) == "number" and v % 1 ~= 0 then isDouble = true end
        sum = int64.add(sum, type(v) == "number" and v % 1 == 0 and v or 0)
        st:accept(v)
    end)
    if n == 0 then return OptionalDouble.empty() end
    if isDouble then return OptionalDouble.of(st:getAverage()) end
    return OptionalDouble.of(int64.todouble(sum) / n)
end
function Stream.averageL(s)
    local sum, n = 0, 0
    run(s, function(v)
        n = n + 1
        sum = int64.add(sum, v)
    end)
    if n == 0 then return OptionalDouble.empty() end
    return OptionalDouble.of(int64.todouble(sum) / n)
end
function Stream.summaryI(s)
    local st = IntStats.new()
    run(s, function(v) st:accept(v) end)
    return st
end
function Stream.summaryL(s)
    local st = LongStats.new()
    run(s, function(v) st:accept(v) end)
    return st
end
function Stream.summaryD(s)
    local st = DoubleStats.new()
    run(s, function(v) st:accept(v) end)
    return st
end
function Stream.anyMatch(s, p)
    local found = false
    run(s, function(v)
        if p(v) then
            found = true
            return true
        end
    end)
    return found
end
function Stream.allMatch(s, p)
    local ok = true
    run(s, function(v)
        if not p(v) then
            ok = false
            return true
        end
    end)
    return ok
end
function Stream.noneMatch(s, p) return not Stream.anyMatch(s, p) end
local function first(s)
    local found, value = false, nil
    run(s, function(v)
        found, value = true, v
        return true
    end)
    return found, value
end
function Stream.findFirst(s)
    local found, v = first(s)
    if not found then return Optional.empty() end
    if v == nil then npe() end
    return Optional.of(v)
end
function Stream.findFirstI(s)
    local found, v = first(s)
    return found and OptionalInt.of(v) or OptionalInt.empty()
end
function Stream.findFirstL(s)
    local found, v = first(s)
    return found and OptionalLong.of(v) or OptionalLong.empty()
end
function Stream.findFirstD(s)
    local found, v = first(s)
    return found and OptionalDouble.of(v) or OptionalDouble.empty()
end
function Stream.iterator(s)
    local t, n = {}, 0
    run(s, function(v)
        n = n + 1
        t[n] = v
    end)
    local i = 0
    return J.SimpleIterator.new(function() return i < n end, function()
        i = i + 1
        return t[i]
    end)
end
finish(Stream, "ReferencePipeline")

local Collectors = {}
J.Collectors = Collectors
J.Collector = {}

local function collector(supplier, accumulator, finisher)
    return { supplier = supplier, accumulator = accumulator, finisher = finisher }
end

local function new_list() return J.ArrayList.init(setmetatable({}, J.ArrayList)) end
local function new_map() return J.HashMap.init(setmetatable({}, J.HashMap)) end

function Collectors.toList()
    return collector(new_list, function(l, v) l:add(v) end)
end
function Collectors.toUnmodifiableList()
    return collector(new_list, function(l, v)
        if v == nil then npe() end
        l:add(v)
    end, function(l) return J.List.copyOf(l) end)
end
function Collectors.toSet()
    return collector(function() return J.HashSet.init(setmetatable({}, J.HashSet)) end, function(s, v) s:add(v) end)
end
function Collectors.toUnmodifiableSet()
    return collector(function() return J.HashSet.init(setmetatable({}, J.HashSet)) end, function(s, v) s:add(v) end,
        function(s) return J.Set.copyOf(s) end)
end
function Collectors.toCollection(factory)
    return collector(factory, function(c, v) c:add(v) end)
end
function Collectors.toMap(kf, vf, merge, factory)
    return collector(factory or new_map, function(m, v)
        local k, val = kf(v), vf(v)
        if val == nil then npe() end
        if merge then
            m:merge(k, val, merge)
        else
            local old = m:putIfAbsent(k, val)
            if old ~= nil then
                throw(J.IllegalStateException, "Duplicate key " .. tostr(k) .. " (attempted merging values " .. tostr(old) .. " and " .. tostr(val) .. ")")
            end
        end
    end)
end
function Collectors.joining(delim, prefix, suffix)
    return collector(function() return {} end, function(t, v) t[#t + 1] = tostr(v) end, function(t)
        return tostr(prefix) .. concat(t, tostr(delim)) .. tostr(suffix)
    end)
end
function Collectors.groupingBy(classifier, factory, downstream)
    downstream = downstream or Collectors.toList()
    return collector(factory or new_map, function(m, v)
        local k = classifier(v)
        if k == nil then throw(J.NullPointerException, "element cannot be mapped to a null key") end
        local state = m:computeIfAbsent(k, function() return downstream.supplier() end)
        downstream.accumulator(state, v)
    end, downstream.finisher and function(m)
        m:replaceAll(function(_, state) return downstream.finisher(state) end)
        return m
    end or nil)
end
function Collectors.partitioningBy(pred, downstream)
    downstream = downstream or Collectors.toList()
    return collector(function()
        local m = J.LinkedHashMap.init(setmetatable({}, J.LinkedHashMap))
        m:put(false, downstream.supplier())
        m:put(true, downstream.supplier())
        return m
    end, function(m, v)
        downstream.accumulator(m:get(pred(v) and true or false), v)
    end, downstream.finisher and function(m)
        m:replaceAll(function(_, state) return downstream.finisher(state) end)
        return m
    end or nil)
end
function Collectors.counting()
    return collector(function() return { 0 } end, function(t) t[1] = t[1] + 1 end, function(t) return J.box_long(t[1]) end)
end
function Collectors.summingInt(f)
    return collector(function() return { 0 } end, function(t, v) t[1] = J.w(t[1] + f(v)) end, function(t) return t[1] end)
end
function Collectors.summingLong(f)
    return collector(function() return { 0 } end, function(t, v) t[1] = int64.add(t[1], f(v)) end, function(t) return J.box_long(t[1]) end)
end
function Collectors.summingDouble(f)
    return collector(DoubleStats.new, function(st, v) st:accept(f(v)) end, function(st) return J.box_double(st:getSum()) end)
end
function Collectors.averaging(f)
    return collector(function() return { sum = 0, n = 0, d = DoubleStats.new(), isD = false } end, function(t, v)
        local x = f(v)
        t.n = t.n + 1
        if type(x) == "number" and x % 1 == 0 and not t.isD then
            t.sum = int64.add(t.sum, x)
        else
            t.isD = true
        end
        t.d:accept(int64.todouble(x))
    end, function(t)
        if t.n == 0 then return J.box_double(0.0) end
        if t.isD then return J.box_double(t.d:getAverage()) end
        return J.box_double(int64.todouble(t.sum) / t.n)
    end)
end
function Collectors.mapping(f, downstream)
    return collector(downstream.supplier, function(st, v) downstream.accumulator(st, f(v)) end, downstream.finisher)
end
function Collectors.filtering(p, downstream)
    return collector(downstream.supplier, function(st, v)
        if p(v) then downstream.accumulator(st, v) end
    end, downstream.finisher)
end
function Collectors.flatMapping(f, downstream)
    return collector(downstream.supplier, function(st, v)
        local inner = f(v)
        if inner then run(inner, function(x) downstream.accumulator(st, x) end) end
    end, downstream.finisher)
end
local function by(cmp, sign)
    return collector(function() return {} end, function(t, v)
        if not t.seen then
            t.seen, t.v = true, v
        elseif cmp(v, t.v) * sign > 0 then
            t.v = v
        end
    end, function(t)
        if t.seen then return Optional.of(t.v) end
        return Optional.empty()
    end)
end
function Collectors.minBy(cmp) return by(cmp, -1) end
function Collectors.maxBy(cmp) return by(cmp, 1) end
function Collectors.reducing(identity, op)
    return collector(function() return { identity } end, function(t, v) t[1] = op(t[1], v) end, function(t) return t[1] end)
end
function Collectors.reducing1(op)
    return collector(function() return {} end, function(t, v)
        if t.seen then t.v = op(t.v, v) else t.seen, t.v = true, v end
    end, function(t)
        if t.seen then return Optional.of(t.v) end
        return Optional.empty()
    end)
end
function Collectors.reducing3(identity, mapper, op)
    return collector(function() return { identity } end, function(t, v) t[1] = op(t[1], mapper(v)) end, function(t) return t[1] end)
end
function Collectors.collectingAndThen(downstream, f)
    return collector(downstream.supplier, downstream.accumulator, function(st)
        local r = st
        if downstream.finisher then r = downstream.finisher(st) end
        return f(r)
    end)
end
function Collectors.summarizing(f, kind)
    local cls = kind == "D" and DoubleStats or kind == "J" and LongStats or IntStats
    return collector(cls.new, function(st, v) st:accept(f(v)) end)
end
function Collectors.teeing(a, b, merger)
    return collector(function() return { a.supplier(), b.supplier() } end, function(t, v)
        a.accumulator(t[1], v)
        b.accumulator(t[2], v)
    end, function(t)
        local x = a.finisher and a.finisher(t[1]) or t[1]
        local y = b.finisher and b.finisher(t[2]) or t[2]
        return merger(x, y)
    end)
end

return J
