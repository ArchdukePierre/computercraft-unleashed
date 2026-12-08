-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- More of the Java runtime: Random (the JDK's exact generator), threads
(cooperative coroutines), BigInteger, BigDecimal, executors and atomics.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local J = require "cc.internal.java.rt"
local int64 = J.int64
local big = require "cc.internal.managed.bignum"

local type, setmetatable, getmetatable, floor, coroutine = type, setmetatable, getmetatable, math.floor, coroutine
local unpack = table.unpack
local newEx = J.newEx

local function throw(c, msg) error(newEx(c, msg), 0) end
local function npe() error(J.npe(), 0) end

local function class(name, super, ifaces)
    local c = J.class(name)
    c.__p = { super or J.Object, ifaces or {} }
    return c
end
local function finish(c, simple)
    local p = c.__p
    c.__p = nil
    J.setup(c, p[1], p[2], { kind = "class", name = simple or c.__name:match("([^.$]+)$") })
    return c
end

local function lib_enum(name, constants)
    local c = J.class(name)
    J.setup(c, J.Enum, { J.Comparable }, { kind = "class", name = name:match("([^.$]+)$") })
    c.__enum = constants
    c.__values = {}
    c.__nvalues = #constants
    for i, n in ipairs(constants) do
        local v = setmetatable({ __name = n, __ordinal = i - 1 }, c)
        c[n] = v
        c.__values[i - 1] = v
    end
    return c
end

local Random = class("java.util.Random", nil, { J.Serializable })
J.Random = Random

local P24, P48 = 16777216, 281474976710656
local MH, ML = 0x5DE, 0xECE66D

local function scramble(seed)
    local h, l = int64.split(seed)
    h = h % 4294967296
    l = bit32.bxor(l, 0xDEECE66D)
    h = bit32.bxor(h, 0x5) % 65536
    return h * 4294967296 + l
end

function Random.init(self)
    return Random.initSeed(self, floor(math.random() * 2 ^ 31) * 65536 + floor(math.random() * 65536))
end
function Random.initSeed(self, seed)
    self.seed = scramble(seed)
    self.haveG = false
    return self
end
function Random.setSeed(self, seed)
    self.seed = scramble(seed)
    self.haveG = false
end

local function next_bits(self, bits)
    local seed = self.seed
    local sh = floor(seed / P24)
    local sl = seed - sh * P24
    local mid = (sh * ML + sl * MH) % P24
    seed = (sl * ML + mid * P24 + 0xB) % P48
    self.seed = seed
    local r = floor(seed / 2 ^ (48 - bits))
    if bits == 32 and r >= 2147483648 then r = r - 4294967296 end
    return r
end
Random.next = next_bits

function Random.nextInt(self) return next_bits(self, 32) end
function Random.nextIntBound(self, bound)
    if bound <= 0 then throw(J.IllegalArgumentException, "bound must be positive") end
    local r = next_bits(self, 31)
    local m = bound - 1
    if bit32.band(bound, m) == 0 then
        return floor(bound * r / 2147483648)
    end
    local u = r
    r = u % bound
    while u - r + m >= 2147483648 do
        u = next_bits(self, 31)
        r = u % bound
    end
    return r
end
function Random.nextIntRange(self, origin, bound)
    if origin >= bound then throw(J.IllegalArgumentException, "bound must be greater than origin") end
    local r = next_bits(self, 32)
    local n = bound - origin
    local m = n - 1
    if n < 2147483648 and bit32.band(n, m) == 0 then
        return bit32.band(r, m) + origin
    elseif n > 0 and n < 2147483648 then
        local u = (r % 4294967296) / 2
        u = floor(u)
        r = u % n
        while u + m - r >= 2147483648 do
            u = floor((next_bits(self, 32) % 4294967296) / 2)
            r = u % n
        end
        return r + origin
    end
    while r < origin or r >= bound do r = next_bits(self, 32) end
    return r
end
function Random.nextLong(self)
    local hi = next_bits(self, 32)
    local lo = next_bits(self, 32)
    return int64.add(int64.mul(hi, 4294967296), lo)
end
function Random.nextLongBound(self, bound) return Random.nextLongRange(self, 0, bound) end
function Random.nextLongRange(self, origin, bound)
    local r = Random.nextLong(self)
    local n = int64.sub(bound, origin)
    local m = int64.sub(n, 1)
    if int64.cmp(n, 0) > 0 and int64.cmp(int64.band(n, m), 0) == 0 then
        return int64.add(int64.band(r, m), origin)
    end
    local u = int64.ushr(r, 1)
    r = int64.mod(u, n)
    while int64.cmp(int64.sub(int64.add(u, m), r), 0) < 0 do
        u = int64.ushr(Random.nextLong(self), 1)
        r = int64.mod(u, n)
    end
    return int64.add(r, origin)
end
function Random.nextDouble(self)
    local a = next_bits(self, 26)
    local b = next_bits(self, 27)
    return (a * 134217728 + b) * 2 ^ -53
end
function Random.nextDoubleBound(self, bound) return Random.nextDouble(self) * bound end
function Random.nextDoubleRange(self, origin, bound)
    local r = Random.nextDouble(self) * (bound - origin) + origin
    if r >= bound then r = bound - 2 ^ -52 * bound end
    return r
end
function Random.nextFloat(self) return next_bits(self, 24) / 16777216 end
function Random.nextBoolean(self) return next_bits(self, 1) ~= 0 end
function Random.nextGaussian(self)
    if self.haveG then
        self.haveG = false
        return self.nextG
    end
    local v1, v2, s
    repeat
        v1 = 2 * Random.nextDouble(self) - 1
        v2 = 2 * Random.nextDouble(self) - 1
        s = v1 * v1 + v2 * v2
    until s < 1 and s ~= 0
    local multiplier = math.sqrt(-2 * math.log(s) / s)
    self.nextG = v2 * multiplier
    self.haveG = true
    return v1 * multiplier
end
function Random.nextBytes(self, bytes)
    local i = 0
    while i < bytes.n do
        local rnd = next_bits(self, 32) % 4294967296
        for _ = 1, math.min(bytes.n - i, 4) do
            local b = rnd % 256
            bytes[i] = b >= 128 and b - 256 or b
            rnd = floor(rnd / 256)
            i = i + 1
        end
    end
end
local function stream_of(self, n, f)
    return J.Stream.iterate3(0, function(i) return n == nil or i < n end, function(i) return i + 1 end):map(function() return f(self) end)
end
function Random.ints(self) return stream_of(self, nil, Random.nextInt) end
function Random.intsN(self, n) return stream_of(self, int64.todouble(n), Random.nextInt) end
function Random.intsRange(self, a, b) return stream_of(self, nil, function(r) return Random.nextIntRange(r, a, b) end) end
function Random.intsNRange(self, n, a, b) return stream_of(self, int64.todouble(n), function(r) return Random.nextIntRange(r, a, b) end) end
function Random.doubles(self) return stream_of(self, nil, Random.nextDouble) end
function Random.doublesN(self, n) return stream_of(self, int64.todouble(n), Random.nextDouble) end
function Random.longsN(self, n) return stream_of(self, int64.todouble(n), Random.nextLong) end
finish(Random)

local ThreadLocalRandom = class("java.util.concurrent.ThreadLocalRandom", Random, {})
J.ThreadLocalRandom = ThreadLocalRandom
local tlr
function ThreadLocalRandom.current()
    if not tlr then tlr = Random.init(setmetatable({}, ThreadLocalRandom)) end
    return tlr
end
finish(ThreadLocalRandom)

local Thread = class("java.lang.Thread", nil, { J.Runnable })
J.Thread = Thread
Thread.__call = function(self) return self:run() end

local MARK = {}
local all = {}
local current = nil
local vclock = 0
local thread_count = 0
local main_thread

local function new_name()
    local n = "Thread-" .. thread_count
    thread_count = thread_count + 1
    return n
end

function Thread.init(self)
    self.name = new_name()
    return self
end
function Thread.initRunnable(self, task)
    self.task = task
    self.name = new_name()
    return self
end
function Thread.initRunnableName(self, task, name)
    self.task = task
    self.name = name
    return self
end
function Thread.initName(self, name)
    self.name = name
    return self
end
function Thread.run(self)
    if self.task then self.task() end
end
function Thread.getName(self) return self.name end
function Thread.setName(self, n) self.name = n end
function Thread.getId(self) return self.id or 1 end
Thread.threadId = Thread.getId
function Thread.isAlive(self) return self.started and not self.done or false end
function Thread.setDaemon(self, d) self.daemon = d end
function Thread.isDaemon(self) return self.daemon or false end
function Thread.interrupt(self) self.interrupted = true end
function Thread.isInterrupted(self) return self.interrupted or false end
function Thread.setPriority() end
function Thread.getPriority() return 5 end
function Thread.toString(self) return "Thread[#" .. (self.id or 1) .. "," .. self.name .. ",5,main]" end

local next_id = 30
function Thread.start(self)
    if self.started then throw(J.IllegalThreadStateException or J.IllegalStateException, nil) end
    self.started = true
    next_id = next_id + 1
    self.id = next_id
    self.wake = vclock
    self.co = coroutine.create(function() self:run() end)
    all[#all + 1] = self
end

local function step(t)
    local prev = current
    current = t
    local res = table.pack(coroutine.resume(t.co))
    while res[1] and coroutine.status(t.co) ~= "dead" and res[2] ~= MARK do
        local got = table.pack(coroutine.yield(unpack(res, 2, res.n)))
        res = table.pack(coroutine.resume(t.co, unpack(got, 1, got.n)))
    end
    current = prev
    if not res[1] then
        t.done = true
        local err = res[2]
        if J.uncatchable(err) then error(err, 0) end
        local ex = J.convertError(err)
        if J.isThrowable(ex) then
            J.flushErr()
            printError("Exception in thread \"" .. t.name .. "\" " .. ex:toString())
            for _, l in ipairs(J.traceLines(ex)) do printError(l) end
        end
    elseif coroutine.status(t.co) == "dead" then
        t.done = true
    end
end

local function schedule(done)
    local rr = 1
    while not done() do
        local n = #all
        local ran = false
        for k = 1, n do
            local i = (rr + k - 2) % n + 1
            local t = all[i]
            if t and not t.done and t.wake <= vclock and t ~= current then
                rr = i + 1
                step(t)
                ran = true
                break
            end
        end
        for i = #all, 1, -1 do
            if all[i].done then table.remove(all, i) end
        end
        if not ran then
            local wake
            for _, t in ipairs(all) do
                if not t.done and t ~= current and (wake == nil or t.wake < wake) then wake = t.wake end
            end
            if wake == nil then return end
            if wake > vclock then
                sleep((wake - vclock) / 1000)
                vclock = wake
            end
        end
    end
end
J.schedule = schedule

local function sleep_ms(ms)
    if type(ms) == "table" then ms = int64.todouble(ms) end
    if ms < 0 then throw(J.IllegalArgumentException, "timeout value is negative") end
    if current then
        current.wake = vclock + ms
        coroutine.yield(MARK)
    else
        local target = vclock + ms
        schedule(function() return vclock >= target end)
        if vclock < target then
            sleep((target - vclock) / 1000)
            vclock = target
        end
    end
end
J.sleepMs = sleep_ms

function Thread.sleep(ms) sleep_ms(ms) end
function Thread.yield()
    if current then
        current.wake = vclock
        coroutine.yield(MARK)
    else
        local done = false
        schedule(function()
            local r = done
            done = true
            return r
        end)
    end
end
function Thread.onSpinWait() Thread.yield() end
function Thread.interrupted() return false end

local function wait_until(cond)
    if current then
        while not cond() do
            current.wake = vclock
            coroutine.yield(MARK)
        end
    else
        schedule(cond)
    end
end
J.waitUntil = wait_until

function Thread.join(self)
    if not self.started then return end
    wait_until(function() return self.done end)
end
function Thread.join1(self, ms)
    local target = vclock + int64.todouble(ms)
    wait_until(function() return self.done or vclock >= target end)
end
function Thread.currentThread()
    if current then return current end
    if not main_thread then
        main_thread = setmetatable({ name = "main", started = true, id = 1 }, Thread)
    end
    return main_thread
end
function Thread.finish()
    schedule(function()
        for _, t in ipairs(all) do
            if not t.done and not t.daemon then return false end
        end
        return true
    end)
end
function J.wait() Thread.yield() end
function Thread.ofVirtual() return { virtual = true } end
Thread.ofPlatform = Thread.ofVirtual
function Thread.startVirtualThread(task)
    local t = Thread.initRunnable(setmetatable({}, Thread), task)
    t:start()
    return t
end
function Thread.builderStart(_, task) return Thread.startVirtualThread(task) end
function Thread.builderUnstarted(_, task) return Thread.initRunnable(setmetatable({}, Thread), task) end
finish(Thread)
J.Thread_Builder = {}

local ThreadLocal = class("java.lang.ThreadLocal", nil, {})
J.ThreadLocal = ThreadLocal
function ThreadLocal.init(self)
    self.values = setmetatable({}, { __mode = "k" })
    return self
end
local function thread_key() return current or "main" end
function ThreadLocal.get(self)
    local k = thread_key()
    local v = self.values[k]
    if v == nil and self.initial then
        v = self.initial()
        self.values[k] = v
    end
    return v
end
function ThreadLocal.set(self, v) self.values[thread_key()] = v end
function ThreadLocal.withInitial(s)
    local tl = ThreadLocal.init(setmetatable({}, ThreadLocal))
    tl.initial = s
    return tl
end
finish(ThreadLocal)

local Future = class("java.util.concurrent.FutureTask", nil, {})
J.Future = Future
function Future.isDone(self) return self.state ~= nil end
function Future.isCancelled(self) return self.state == "cancelled" end
function Future.cancel(self)
    if self.state then return false end
    self.state = "cancelled"
    return true
end
function Future.get(self)
    wait_until(function() return self.state ~= nil end)
    if self.state == "failed" then
        local c = J.ExecutionException
        local e = setmetatable({}, c)
        e["$cause"] = self.err
        e["$msg"] = self.err:toString()
        e["$trace"] = J.capture(2)
        error(e, 0)
    end
    if self.state == "cancelled" then throw(J.CancellationException, nil) end
    return self.value
end
finish(Future)

local Executor = class("java.util.concurrent.ThreadPoolExecutor", nil, {})
J.Executor = Executor
J.Executors, J.ExecutorService, J.ScheduledExecutorService = Executor, Executor, Executor
local pool_count = 0

function Executor.new(n)
    pool_count = pool_count + 1
    return setmetatable({ size = n, queue = {}, workers = {}, pool = pool_count, tasks = 0, finished = 0 }, Executor)
end
local function run_task(task, future)
    local ok, err = xpcall(function()
        future.value = task.fn()
    end, J.convertError)
    if ok then future.state = "done" else
        if J.uncatchable(err) then error(err, 0) end
        future.state = "failed"
        future.err = err
    end
end
local function submit(self, fn)
    if self.shut then throw(J.RejectedExecutionException or J.IllegalStateException, "Task rejected") end
    local future = setmetatable({}, Future)
    self.queue[#self.queue + 1] = { fn = fn, future = future }
    self.tasks = self.tasks + 1
    local limit = self.size == 0 and math.huge or self.size
    local idle = 0
    for _, w in ipairs(self.workers) do
        if w.idle then idle = idle + 1 end
    end
    if idle == 0 and #self.workers < limit then
        local worker
        worker = Thread.initRunnableName(setmetatable({}, Thread), function()
            while true do
                local item = table.remove(self.queue, 1)
                if item then
                    worker.idle = false
                    run_task(item, item.future)
                    self.finished = self.finished + 1
                else
                    if self.shut then return end
                    worker.idle = true
                    wait_until(function() return #self.queue > 0 or self.shut end)
                end
            end
        end, "pool-" .. self.pool .. "-thread-" .. (#self.workers + 1))
        worker.daemon = self.daemon or false
        self.workers[#self.workers + 1] = worker
        worker:start()
    end
    return future
end
function Executor.submit(self, callable) return submit(self, callable) end
function Executor.submitRunnable(self, r) return submit(self, function() r() return nil end) end
function Executor.execute(self, r) submit(self, function() r() return nil end) end
function Executor.shutdown(self) self.shut = true end
function Executor.shutdownNow(self)
    self.shut = true
    self.queue = {}
    return J.ArrayList.create()
end
function Executor.isShutdown(self) return self.shut or false end
function Executor.isTerminated(self) return self.shut and self.finished >= self.tasks end
function Executor.awaitTermination(self)
    wait_until(function() return self.finished >= self.tasks end)
    return true
end
function Executor.close(self)
    self.shut = true
    Executor.awaitTermination(self)
end
function Executor.invokeAll(self, tasks)
    local list = J.ArrayList.create()
    for _, task in J.iter(tasks) do list:add(submit(self, task)) end
    for _, f in J.iter(list) do wait_until(function() return f.state ~= nil end) end
    return list
end
finish(Executor)

local CompletableFuture = class("java.util.concurrent.CompletableFuture", Future, {})
J.CompletableFuture = CompletableFuture
local common_pool
local function async(fn)
    if not common_pool then
        common_pool = Executor.new(0)
        common_pool.daemon = true
    end
    local f = setmetatable({}, CompletableFuture)
    local inner = submit(common_pool, fn)
    f.inner = inner
    return f
end
local function resolve(f)
    if f.inner then
        wait_until(function() return f.inner.state ~= nil end)
        f.state, f.value, f.err = f.inner.state, f.inner.value, f.inner.err
        f.inner = nil
    end
    return f
end
function CompletableFuture.init(self) return self end
function CompletableFuture.supplyAsync(s) return async(function() return s() end) end
function CompletableFuture.runAsync(r) return async(function() r() return nil end) end
function CompletableFuture.completedFuture(v) return setmetatable({ state = "done", value = v }, CompletableFuture) end
function CompletableFuture.allOf(fs)
    return async(function()
        for i = 0, fs.n - 1 do fs[i]:join() end
        return nil
    end)
end
function CompletableFuture.isDone(self)
    if self.inner then return self.inner.state ~= nil end
    return self.state ~= nil
end
function CompletableFuture.join(self)
    resolve(self)
    wait_until(function() return self.state ~= nil end)
    if self.state == "failed" then
        local e = setmetatable({}, J.CompletionException)
        e["$cause"] = self.err
        e["$msg"] = self.err:toString()
        e["$trace"] = J.capture(2)
        error(e, 0)
    end
    return self.value
end
function CompletableFuture.get(self)
    resolve(self)
    return Future.get(self)
end
function CompletableFuture.complete(self, v)
    if self.state then return false end
    self.state, self.value = "done", v
    return true
end
local function chain(self, fn)
    return async(function() return fn(self:join()) end)
end
function CompletableFuture.thenApply(self, f) return chain(self, f) end
function CompletableFuture.thenAccept(self, f) return chain(self, function(v) f(v) return nil end) end
function CompletableFuture.thenRun(self, r) return chain(self, function() r() return nil end) end
function CompletableFuture.thenCompose(self, f) return chain(self, function(v) return f(v):join() end) end
function CompletableFuture.thenCombine(self, other, f) return async(function() return f(self:join(), other:join()) end) end
function CompletableFuture.exceptionally(self, f)
    return async(function()
        resolve(self)
        wait_until(function() return self.state ~= nil end)
        if self.state == "failed" then return f(self.err) end
        return self.value
    end)
end
finish(CompletableFuture)

local CountDownLatch = class("java.util.concurrent.CountDownLatch", nil, {})
J.CountDownLatch = CountDownLatch
function CountDownLatch.init(self, n)
    if n < 0 then throw(J.IllegalArgumentException, "count < 0") end
    self.count = n
    return self
end
function CountDownLatch.countDown(self)
    if self.count > 0 then self.count = self.count - 1 end
end
function CountDownLatch.await(self) wait_until(function() return self.count == 0 end) end
function CountDownLatch.getCount(self) return self.count end
finish(CountDownLatch)

local TimeUnit = lib_enum("java.util.concurrent.TimeUnit", { "NANOSECONDS", "MICROSECONDS", "MILLISECONDS", "SECONDS", "MINUTES", "HOURS", "DAYS" })
J.TimeUnit = TimeUnit
local unit_ms = { NANOSECONDS = 1e-6, MICROSECONDS = 1e-3, MILLISECONDS = 1, SECONDS = 1000, MINUTES = 60000, HOURS = 3600000, DAYS = 86400000 }
function TimeUnit.sleep(self, d) sleep_ms(int64.todouble(d) * unit_ms[self.__name]) end
function TimeUnit.toMillis(self, d) return int64.fromdouble(int64.todouble(d) * unit_ms[self.__name]) end
function TimeUnit.toSeconds(self, d) return int64.fromdouble(int64.todouble(d) * unit_ms[self.__name] / 1000) end
function TimeUnit.toMinutes(self, d) return int64.fromdouble(int64.todouble(d) * unit_ms[self.__name] / 60000) end
function TimeUnit.toNanos(self, d) return int64.fromdouble(int64.todouble(d) * unit_ms[self.__name] * 1e6) end

local Lock = class("java.util.concurrent.locks.ReentrantLock", nil, {})
J.ReentrantLock = Lock
J.Lock = Lock
function Lock.init(self)
    self.holds = 0
    return self
end
function Lock.lock(self)
    local me = current or "main"
    wait_until(function() return self.holds == 0 or self.owner == me end)
    self.owner = me
    self.holds = self.holds + 1
end
function Lock.unlock(self)
    if self.holds == 0 then throw(J.IllegalMonitorStateException or J.IllegalStateException, nil) end
    self.holds = self.holds - 1
    if self.holds == 0 then self.owner = nil end
end
function Lock.tryLock(self)
    local me = current or "main"
    if self.holds == 0 or self.owner == me then
        self.owner = me
        self.holds = self.holds + 1
        return true
    end
    return false
end
function Lock.isLocked(self) return self.holds > 0 end
finish(Lock)

local function atomic(name, add, tostring_fn)
    local c = class("java.util.concurrent.atomic." .. name, J.Number, { J.Serializable })
    c.init = function(self)
        self.v = name == "AtomicBoolean" and false or (name == "AtomicReference" and nil or 0)
        return self
    end
    c.initValue = function(self, v)
        self.v = v
        return self
    end
    c.get = function(self) return self.v end
    c.set = function(self, v) self.v = v end
    c.lazySet = c.set
    c.getAndSet = function(self, v)
        local old = self.v
        self.v = v
        return old
    end
    c.compareAndSet = function(self, expect, update)
        if self.v == expect then
            self.v = update
            return true
        end
        return false
    end
    if add then
        c.incrementAndGet = function(self) self.v = add(self.v, 1) return self.v end
        c.decrementAndGet = function(self) self.v = add(self.v, -1) return self.v end
        c.getAndIncrement = function(self) local old = self.v self.v = add(old, 1) return old end
        c.getAndDecrement = function(self) local old = self.v self.v = add(old, -1) return old end
        c.addAndGet = function(self, d) self.v = add(self.v, d) return self.v end
        c.getAndAdd = function(self, d) local old = self.v self.v = add(old, d) return old end
        c.intValue = function(self) return J.l2i(self.v) end
        c.longValue = function(self) return self.v end
        c.doubleValue = function(self) return int64.todouble(self.v) end
    end
    c.updateAndGet = function(self, f) self.v = f(self.v) return self.v end
    c.getAndUpdate = function(self, f) local old = self.v self.v = f(old) return old end
    c.accumulateAndGet = function(self, x, f) self.v = f(self.v, x) return self.v end
    c.toString = function(self) return tostring_fn(self.v) end
    J[name] = finish(c)
end
atomic("AtomicInteger", function(a, b) return J.w(a + b) end, function(v) return string.format("%d", v) end)
atomic("AtomicLong", int64.add, int64.tostring)
atomic("AtomicBoolean", nil, function(v) return v and "true" or "false" end)
atomic("AtomicReference", nil, function(v) return J.tostr(v) end)

local BigInteger = class("java.math.BigInteger", J.Number, { J.Comparable })
J.BigInteger = BigInteger

local function bi(n) return setmetatable({ n = n }, BigInteger) end
J.newBigInteger = bi

function BigInteger.parse(s, radix)
    if s == nil then npe() end
    local n = big.parse(s, radix or 10)
    if not n then
        throw(J.NumberFormatException, s == "" and "Zero length BigInteger" or "For input string: \"" .. s .. "\"" .. (radix ~= 10 and " under radix " .. radix or ""))
    end
    return bi(n)
end
function BigInteger.valueOf(v) return bi(big.fromint64(v)) end
BigInteger.ZERO = bi(big.zero())
BigInteger.ONE = bi(big.fromnumber(1))
BigInteger.TWO = bi(big.fromnumber(2))
BigInteger.TEN = bi(big.fromnumber(10))

local function div_zero() throw(J.ArithmeticException, "BigInteger divide by zero") end

function BigInteger.add(a, b) return bi(big.add(a.n, b.n)) end
function BigInteger.subtract(a, b) return bi(big.sub(a.n, b.n)) end
function BigInteger.multiply(a, b) return bi(big.mul(a.n, b.n)) end
function BigInteger.divide(a, b)
    if b.n.sign == 0 then div_zero() end
    local q = big.divmod(a.n, b.n)
    return bi(q)
end
function BigInteger.remainder(a, b)
    if b.n.sign == 0 then div_zero() end
    local _, r = big.divmod(a.n, b.n)
    return bi(r)
end
function BigInteger.mod(a, m)
    if m.n.sign <= 0 then throw(J.ArithmeticException, "BigInteger: modulus not positive") end
    local _, r = big.divmod(a.n, m.n)
    if r.sign < 0 then r = big.add(r, m.n) end
    return bi(r)
end
function BigInteger.divideAndRemainder(a, b)
    if b.n.sign == 0 then div_zero() end
    local q, r = big.divmod(a.n, b.n)
    return J.arr("[Ljava.math.BigInteger;", { [0] = bi(q), bi(r) }, 2)
end
function BigInteger.pow(a, e)
    if e < 0 then throw(J.ArithmeticException, "Negative exponent") end
    return bi(big.pow(a.n, e))
end
function BigInteger.negate(a) return bi(big.neg(a.n)) end
function BigInteger.abs(a) return bi(big.abs(a.n)) end
function BigInteger.signum(a) return a.n.sign end
function BigInteger.compareTo(a, b) return big.cmp(a.n, b.n) end
function BigInteger.equals(a, b) return getmetatable(b) == BigInteger and big.cmp(a.n, b.n) == 0 end
function BigInteger.hashCode(a)
    local h = 0
    for _, w in ipairs(big.words(a.n)) do h = J.w((31 * h) % 4294967296 + w) end
    return J.w(h * a.n.sign)
end
function BigInteger.toString(a) return big.tostring(a.n) end
function BigInteger.toStringRadix(a, r) return big.toradix(a.n, r) end
function BigInteger.min(a, b) return big.cmp(a.n, b.n) <= 0 and a or b end
function BigInteger.max(a, b) return big.cmp(a.n, b.n) >= 0 and a or b end
function BigInteger.gcd(a, b)
    local x, y = big.abs(a.n), big.abs(b.n)
    while y.sign ~= 0 do
        local _, r = big.divmod(x, y)
        x, y = y, r
    end
    return bi(x)
end
function BigInteger.longValue(a) return big.toint64(a.n) end
function BigInteger.intValue(a) return int64.toint(big.toint64(a.n)) end
function BigInteger.doubleValue(a) return tonumber(big.tostring(a.n)) end
function BigInteger.longValueExact(a)
    if a.n.sign ~= 0 and #a.n > 3 then throw(J.ArithmeticException, "BigInteger out of long range") end
    return big.toint64(a.n)
end
function BigInteger.intValueExact(a)
    local v = big.tonumber(a.n)
    if #a.n > 2 or v > 2147483647 or v < -2147483648 then throw(J.ArithmeticException, "BigInteger out of int range") end
    return v
end
function BigInteger.shiftLeft(a, n)
    if n < 0 then return BigInteger.shiftRight(a, -n) end
    return bi(big.mul(a.n, big.pow(big.fromnumber(2), n)))
end
function BigInteger.shiftRight(a, n)
    if n < 0 then return BigInteger.shiftLeft(a, -n) end
    local d = big.pow(big.fromnumber(2), n)
    local q, r = big.divmod(a.n, d)
    if a.n.sign < 0 and r.sign ~= 0 then q = big.sub(q, big.fromnumber(1)) end
    return bi(q)
end
function BigInteger.testBit(a, n)
    local q = BigInteger.shiftRight(a, n)
    local _, r = big.divmod(q.n, big.fromnumber(2))
    return r.sign ~= 0
end
function BigInteger.bitLength(a)
    local m = a.n.sign < 0 and big.sub(big.neg(a.n), big.fromnumber(1)) or a.n
    local n = 0
    while m.sign ~= 0 do
        m = big.divmod(m, big.fromnumber(2))
        n = n + 1
    end
    return n
end
function BigInteger.bitCount(a)
    local m = big.abs(a.n)
    local n = 0
    while m.sign ~= 0 do
        local q, r = big.divmod(m, big.fromnumber(2))
        if r.sign ~= 0 then n = n + 1 end
        m = q
    end
    return n
end
function BigInteger.modPow(a, e, m)
    if m.n.sign <= 0 then throw(J.ArithmeticException, "BigInteger: modulus not positive") end
    local result = big.fromnumber(1)
    local base = BigInteger.mod(a, m).n
    local exp = e.n
    local two = big.fromnumber(2)
    while exp.sign > 0 do
        local q, r = big.divmod(exp, two)
        if r.sign ~= 0 then
            local _, rr = big.divmod(big.mul(result, base), m.n)
            result = rr
        end
        exp = q
        if exp.sign > 0 then
            local _, bb = big.divmod(big.mul(base, base), m.n)
            base = bb
        end
    end
    return bi(result)
end
function BigInteger.modInverse(a, m)
    local old_r, r = BigInteger.mod(a, m).n, m.n
    local old_s, s = big.fromnumber(1), big.zero()
    while r.sign ~= 0 do
        local q = big.divmod(old_r, r)
        old_r, r = r, big.sub(old_r, big.mul(q, r))
        old_s, s = s, big.sub(old_s, big.mul(q, s))
    end
    if big.cmp(old_r, big.fromnumber(1)) ~= 0 then throw(J.ArithmeticException, "BigInteger not invertible.") end
    return BigInteger.mod(bi(old_s), m)
end
function BigInteger.sqrt(a)
    if a.n.sign < 0 then throw(J.ArithmeticException, "Negative BigInteger") end
    if a.n.sign == 0 then return a end
    local x = big.parse(string.format("%.0f", math.sqrt(tonumber(big.tostring(a.n)))), 10) or big.fromnumber(1)
    if x.sign == 0 then x = big.fromnumber(1) end
    while true do
        local q = big.divmod(a.n, x)
        local y = big.divmod(big.add(x, q), big.fromnumber(2))
        if big.cmp(y, x) >= 0 then
            while big.cmp(big.mul(x, x), a.n) > 0 do x = big.sub(x, big.fromnumber(1)) end
            local x1 = big.add(x, big.fromnumber(1))
            while big.cmp(big.mul(x1, x1), a.n) <= 0 do
                x = x1
                x1 = big.add(x, big.fromnumber(1))
            end
            return bi(x)
        end
        x = y
    end
end
function BigInteger.isProbablePrime(a)
    local n = big.abs(a.n)
    if big.cmp(n, big.fromnumber(2)) < 0 then return false end
    for _, p in ipairs({ 2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37 }) do
        local bp = big.fromnumber(p)
        if big.cmp(n, bp) == 0 then return true end
        local _, r = big.divmod(n, bp)
        if r.sign == 0 then return false end
    end
    local one = big.fromnumber(1)
    local nm1 = big.sub(n, one)
    local d, s = nm1, 0
    while not big.isodd(d) do
        d = big.divmod(d, big.fromnumber(2))
        s = s + 1
    end
    local N = bi(n)
    for _, base in ipairs({ 2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37, 41 }) do
        local x = BigInteger.modPow(bi(big.fromnumber(base)), bi(d), N).n
        if big.cmp(x, one) ~= 0 and big.cmp(x, nm1) ~= 0 then
            local composite = true
            for _ = 1, s - 1 do
                local _, xx = big.divmod(big.mul(x, x), n)
                x = xx
                if big.cmp(x, nm1) == 0 then
                    composite = false
                    break
                end
            end
            if composite then return false end
        end
    end
    return true
end
function BigInteger.nextProbablePrime(a)
    local x = BigInteger.add(a, BigInteger.ONE)
    while not BigInteger.isProbablePrime(x) do x = BigInteger.add(x, BigInteger.ONE) end
    return x
end
finish(BigInteger)

local RoundingMode = lib_enum("java.math.RoundingMode", { "UP", "DOWN", "CEILING", "FLOOR", "HALF_UP", "HALF_DOWN", "HALF_EVEN", "UNNECESSARY" })
J.RoundingMode = RoundingMode

local BigDecimal = class("java.math.BigDecimal", J.Number, { J.Comparable })
J.BigDecimal = BigDecimal

local function bd(n, scale) return setmetatable({ u = n, sc = scale }, BigDecimal) end
local TEN = big.fromnumber(10)
local function pow10(n) return big.pow(TEN, n) end

function BigDecimal.parse(s)
    if s == nil then npe() end
    local sign, int, frac, exp = s:match("^([+-]?)(%d*)%.?(%d*)[eE]?([+-]?%d*)$")
    if not sign or int == "" and frac == "" then
        throw(J.NumberFormatException, "Character " .. (s:match("[^%d.eE+-]") or "array") .. " is neither a decimal digit number, decimal point, nor \"e\" notation exponential mark.")
    end
    local n = big.parse(sign .. (int .. frac ~= "" and int .. frac or "0"), 10)
    local scale = #frac - (tonumber(exp) or 0)
    return bd(n, scale)
end
function BigDecimal.ofInt(v) return bd(big.fromint64(v), 0) end
function BigDecimal.ofScaled(v, scale) return bd(big.fromint64(v), scale) end
function BigDecimal.ofBigInteger(b) return bd(b.n, 0) end
function BigDecimal.valueOfDouble(d) return BigDecimal.parse(J.dtostr(d)) end
function BigDecimal.ofDoubleExact(d)
    if d ~= d or d == math.huge or d == -math.huge then throw(J.NumberFormatException, "Infinite or NaN") end
    if d == 0 then return bd(big.zero(), 0) end
    local m, e = math.frexp(d)
    local mant = m * 2 ^ 53
    e = e - 53
    local n = big.fromnumber(mant)
    if e >= 0 then return bd(big.mul(n, big.pow(big.fromnumber(2), e)), 0) end
    local k = -e
    local r = bd(big.mul(n, big.pow(big.fromnumber(5), k)), k)
    return r:stripTrailingZerosKeepInt()
end
BigDecimal.ZERO = bd(big.zero(), 0)
BigDecimal.ONE = bd(big.fromnumber(1), 0)
BigDecimal.TEN = bd(big.fromnumber(10), 0)

local function align(a, b)
    if a.sc == b.sc then return a.u, b.u, a.sc end
    if a.sc > b.sc then return a.u, big.mul(b.u, pow10(a.sc - b.sc)), a.sc end
    return big.mul(a.u, pow10(b.sc - a.sc)), b.u, b.sc
end

function BigDecimal.add(a, b)
    local x, y, s = align(a, b)
    return bd(big.add(x, y), s)
end
function BigDecimal.subtract(a, b)
    local x, y, s = align(a, b)
    return bd(big.sub(x, y), s)
end
function BigDecimal.multiply(a, b) return bd(big.mul(a.u, b.u), a.sc + b.sc) end
function BigDecimal.negate(a) return bd(big.neg(a.u), a.sc) end
function BigDecimal.abs(a) return bd(big.abs(a.u), a.sc) end
function BigDecimal.signum(a) return a.u.sign end
function BigDecimal.scale(a) return a.sc end
function BigDecimal.precision(a)
    if a.u.sign == 0 then return 1 end
    return #big.tostring(big.abs(a.u))
end
function BigDecimal.unscaledValue(a) return bi(a.u) end
function BigDecimal.compareTo(a, b)
    local x, y = align(a, b)
    return big.cmp(x, y)
end
function BigDecimal.equals(a, b)
    return getmetatable(b) == BigDecimal and a.sc == b.sc and big.cmp(a.u, b.u) == 0
end
function BigDecimal.hashCode(a) return J.w(31 * BigInteger.hashCode(bi(a.u)) + a.sc) end
function BigDecimal.max(a, b) return BigDecimal.compareTo(a, b) >= 0 and a or b end
function BigDecimal.min(a, b) return BigDecimal.compareTo(a, b) <= 0 and a or b end

local function round_div(n, d, mode)
    local q, r = big.divmod(n, d)
    if r.sign == 0 then return q end
    local name = mode.__name
    local sign = n.sign * d.sign
    local twice = big.cmp(big.mul(big.abs(r), big.fromnumber(2)), big.abs(d))
    local up
    if name == "UP" then up = true
    elseif name == "DOWN" then up = false
    elseif name == "CEILING" then up = sign > 0
    elseif name == "FLOOR" then up = sign < 0
    elseif name == "HALF_UP" then up = twice >= 0
    elseif name == "HALF_DOWN" then up = twice > 0
    elseif name == "HALF_EVEN" then up = twice > 0 or twice == 0 and big.isodd(q)
    else throw(J.ArithmeticException, "Rounding necessary") end
    if up then q = big.add(q, big.fromnumber(sign)) end
    return q
end

function BigDecimal.setScale(a, scale, mode)
    if scale == a.sc then return a end
    if scale > a.sc then return bd(big.mul(a.u, pow10(scale - a.sc)), scale) end
    return bd(round_div(a.u, pow10(a.sc - scale), mode), scale)
end
function BigDecimal.setScaleExact(a, scale) return BigDecimal.setScale(a, scale, RoundingMode.UNNECESSARY) end
function BigDecimal.divideScale(a, b, scale, mode)
    if b.u.sign == 0 then throw(J.ArithmeticException, a.u.sign == 0 and "Division undefined" or "Division by zero") end
    local shift = scale - a.sc + b.sc
    local num, den = a.u, b.u
    if shift >= 0 then num = big.mul(num, pow10(shift)) else den = big.mul(den, pow10(-shift)) end
    return bd(round_div(num, den, mode), scale)
end
function BigDecimal.divideMode(a, b, mode) return BigDecimal.divideScale(a, b, a.sc, mode) end
function BigDecimal.divide(a, b)
    if b.u.sign == 0 then throw(J.ArithmeticException, a.u.sign == 0 and "Division undefined" or "Division by zero") end
    local preferred = a.sc - b.sc
    for extra = 0, 400 do
        local scale = math.max(preferred, 0) + extra
        local shift = scale - a.sc + b.sc
        local num, den = a.u, b.u
        if shift >= 0 then num = big.mul(num, pow10(shift)) else den = big.mul(den, pow10(-shift)) end
        local q, r = big.divmod(num, den)
        if r.sign == 0 then
            local res = bd(q, scale)
            while res.sc > preferred do
                local q2, r2 = big.divmod(res.u, TEN)
                if r2.sign ~= 0 then break end
                res = bd(q2, res.sc - 1)
            end
            return res
        end
    end
    throw(J.ArithmeticException, "Non-terminating decimal expansion; no exact representable decimal result.")
end
function BigDecimal.remainder(a, b)
    local x, y, s = align(a, b)
    if y.sign == 0 then throw(J.ArithmeticException, "Division by zero") end
    local _, r = big.divmod(x, y)
    return bd(r, s)
end
function BigDecimal.pow(a, n) return bd(big.pow(a.u, n), a.sc * n) end
function BigDecimal.movePointLeft(a, n) return bd(a.u, a.sc + n) end
function BigDecimal.movePointRight(a, n) return bd(a.u, a.sc - n) end
function BigDecimal.stripTrailingZeros(a)
    if a.u.sign == 0 then return bd(big.zero(), 0) end
    local u, s = a.u, a.sc
    while true do
        local q, r = big.divmod(u, TEN)
        if r.sign ~= 0 then break end
        u, s = q, s - 1
    end
    return bd(u, s)
end
function BigDecimal.stripTrailingZerosKeepInt(a)
    local r = BigDecimal.stripTrailingZeros(a)
    if r.sc < 0 then return BigDecimal.setScale(r, 0, RoundingMode.UNNECESSARY) end
    return r
end
function BigDecimal.toPlainString(a)
    local digits = big.tostring(big.abs(a.u))
    local neg = a.u.sign < 0 and "-" or ""
    if a.sc <= 0 then
        if a.u.sign == 0 then return "0" end
        return neg .. digits .. string.rep("0", -a.sc)
    end
    if #digits <= a.sc then digits = string.rep("0", a.sc - #digits + 1) .. digits end
    return neg .. digits:sub(1, #digits - a.sc) .. "." .. digits:sub(#digits - a.sc + 1)
end
function BigDecimal.toString(a)
    local digits = big.tostring(big.abs(a.u))
    local adjusted = #digits - 1 - a.sc
    if a.sc >= 0 and adjusted >= -6 then return BigDecimal.toPlainString(a) end
    local neg = a.u.sign < 0 and "-" or ""
    local mant = digits:sub(1, 1)
    if #digits > 1 then mant = mant .. "." .. digits:sub(2) end
    return neg .. mant .. "E" .. (adjusted >= 0 and "+" or "") .. adjusted
end
function BigDecimal.doubleValue(a) return tonumber(BigDecimal.toString(a)) end
function BigDecimal.intValue(a) return int64.toint(big.toint64(BigDecimal.setScale(a, 0, RoundingMode.DOWN).u)) end
function BigDecimal.longValue(a) return big.toint64(BigDecimal.setScale(a, 0, RoundingMode.DOWN).u) end
function BigDecimal.toBigInteger(a) return bi(BigDecimal.setScale(a, 0, RoundingMode.DOWN).u) end
finish(BigDecimal)

local Duration = class("java.time.Duration", nil, { J.Comparable })
J.Duration = Duration
local function duration(ms) return setmetatable({ ms = ms }, Duration) end
function Duration.ofMillis(ms) return duration(int64.todouble(ms)) end
function Duration.ofSeconds(s) return duration(int64.todouble(s) * 1000) end
function Duration.ofMinutes(m) return duration(int64.todouble(m) * 60000) end
function Duration.ofNanos(n) return duration(int64.todouble(n) / 1e6) end
function Duration.between(a, b) return duration(b.ms - a.ms) end
function Duration.toMillis(d) return floor(d.ms) end
function Duration.toSeconds(d) return floor(d.ms / 1000) end
Duration.getSeconds = Duration.toSeconds
function Duration.toNanos(d) return int64.fromdouble(d.ms * 1e6) end
function Duration.compareTo(a, b) return a.ms < b.ms and -1 or a.ms > b.ms and 1 or 0 end
function Duration.toString(d)
    local s = d.ms / 1000
    if s == 0 then return "PT0S" end
    local h = floor(s / 3600)
    local m = floor((s % 3600) / 60)
    local sec = s % 60
    local out = "PT"
    if h > 0 then out = out .. h .. "H" end
    if m > 0 then out = out .. m .. "M" end
    if sec > 0 then
        if sec % 1 == 0 then out = out .. string.format("%d", sec) .. "S" else out = out .. J.dtostr(sec):gsub("0+$", "") .. "S" end
    end
    return out
end
finish(Duration)

local Instant = class("java.time.Instant", nil, { J.Comparable })
J.Instant = Instant
function Instant.now() return setmetatable({ ms = J.currentTimeMillis() }, Instant) end
function Instant.ofEpochMilli(ms) return setmetatable({ ms = int64.todouble(ms) }, Instant) end
function Instant.toEpochMilli(i) return i.ms end
function Instant.getEpochSecond(i) return floor(i.ms / 1000) end
function Instant.compareTo(a, b) return a.ms < b.ms and -1 or a.ms > b.ms and 1 or 0 end
function Instant.toString(i) return tostring(i.ms) end
finish(Instant)

J.Process = {}
J.Callable = {}

return J
