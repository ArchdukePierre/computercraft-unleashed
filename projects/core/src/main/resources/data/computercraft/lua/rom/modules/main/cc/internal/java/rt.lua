-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The core of the Java runtime: classes, exceptions, arithmetic, boxing,
arrays and the program entry point. Compiled Java programs require this module
as `J`; other parts of the library are loaded when first used.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local int64 = require "cc.internal.managed.int64"
local numfmt = require "cc.internal.managed.numfmt"

local type, setmetatable, getmetatable, rawget, rawset, pairs, ipairs, select, error, tostring, xpcall =
    type, setmetatable, getmetatable, rawget, rawset, pairs, ipairs, select, error, tostring, xpcall
local floor, fmod, huge = math.floor, math.fmod, math.huge
local byte, char, format, sub, find = string.byte, string.char, string.format, string.sub, string.find
local band, bor, bxor, bnot, lshift, rshift, arshift = bit32.band, bit32.bor, bit32.bxor, bit32.bnot, bit32.lshift, bit32.rshift, bit32.arshift

local J = {}

J.breathe = require("cc.internal.lang_breathe").breathe

local lazy = {}
local function lazily(module, names)
    for _, n in ipairs(names) do lazy[n] = module end
end
lazily("cc.internal.java.lang", {
    "String", "StringBuilder", "Integer", "Long", "Double", "Float", "Short", "Byte", "Character", "Boolean",
    "Void", "charAt", "cs_length", "cs_charAt", "cs_sub", "pow", "sqrt", "cbrt", "rint", "round", "roundf", "sinh",
    "cosh", "tanh", "log", "log10", "log1p", "hypot", "signum", "floorDiv", "lfloorDiv", "floorMod", "lfloorMod",
    "addExact", "laddExact", "subtractExact", "lsubtractExact", "multiplyExact", "lmultiplyExact", "negateExact",
    "toIntExact", "incrementExact", "decrementExact", "ulp", "fma", "iabs", "labs", "lmax", "lmin", "dmax", "dmin",
    "icompare", "lcompare", "dcompare", "isignum", "lsignum", "isInfinite", "isFinite", "checkCount", "Class",
    "getClass", "classOf", "primClass", "arrClass", "tostrOrNil",
})
lazily("cc.internal.java.util", {
    "ArrayList", "LinkedList", "Vector", "Stack", "HashMap", "LinkedHashMap", "TreeMap", "Hashtable",
    "IdentityHashMap", "WeakHashMap", "EnumMap", "HashSet", "LinkedHashSet", "TreeSet", "EnumSet", "ArrayDeque",
    "PriorityQueue", "Collections", "Arrays", "Objects", "List", "Set", "Map", "Entry", "Comparator", "F", "iter",
    "forEach", "removeIf", "listSort", "listReplaceAll", "seqGetFirst", "seqGetLast", "seqAddFirst", "seqAddLast",
    "seqRemoveFirst", "seqRemoveLast", "listReversed", "iterRemove", "iterForEachRemaining", "spliter",
    "AbstractList", "AbstractCollection", "AbstractMap", "AbstractSet", "AbstractQueue", "AbstractMap_SimpleEntry",
    "AbstractMap_SimpleImmutableEntry",
   
    "StringJoiner", "StringTokenizer", "BitSet", "UUID", "Locale",
   
    "ConcurrentHashMap", "CopyOnWriteArrayList", "LinkedBlockingQueue", "ArrayBlockingQueue",
    "ConcurrentLinkedQueue", "Timer",
})
lazily("cc.internal.java.stream", {
    "Stream", "IntStream", "LongStream", "DoubleStream", "BaseStream", "Collectors", "Collector", "Optional",
    "OptionalInt", "OptionalLong", "OptionalDouble", "stream", "IntSummaryStatistics", "LongSummaryStatistics",
    "DoubleSummaryStatistics",
})
lazily("cc.internal.java.fmt", { "format", "DecimalFormat", "NumberFormat" })
lazily("cc.internal.java.io", {
    "Scanner", "BufferedReader", "PrintStream", "InputStream", "Reader", "InputStreamReader", "Writer",
    "OutputStreamWriter", "BufferedWriter", "PrintWriter", "StringWriter", "OutputStream",
    "stdinRead",
})
lazily("cc.internal.java.misc", {
    "Random", "ThreadLocalRandom", "Thread", "Thread_Builder", "ThreadLocal", "BigInteger", "BigDecimal",
    "RoundingMode", "Executor", "Executors", "ExecutorService", "Future", "Callable", "CompletableFuture",
    "CountDownLatch", "TimeUnit", "AtomicInteger", "AtomicLong", "AtomicBoolean", "AtomicReference",
    "ReentrantLock", "Lock", "Duration", "Instant", "Process", "wait", "ScheduledExecutorService",
})
lazily("cc.internal.java.regex", { "Pattern", "Matcher", "MatchResultImpl" })
lazily("cc.internal.java.cc", {
    "cc", "LuaObject", "Lua", "Term", "Turtle", "Os", "Fs", "FileHandle", "Peripheral", "Redstone", "Rednet",
    "Colors", "Colours", "Keys", "Textutils", "Http", "Gps", "Settings", "Parallel", "Disk", "Shell",
})

local all_modules = { "cc.internal.java.lang", "cc.internal.java.util", "cc.internal.java.stream", "cc.internal.java.fmt",
    "cc.internal.java.io", "cc.internal.java.misc", "cc.internal.java.regex", "cc.internal.java.cc", }
setmetatable(J, {
    __index = function(t, k)
        local module = lazy[k]
        if module then
            lazy[k] = nil
            require(module)
            return rawget(t, k)
        end
        for _, m in ipairs(all_modules) do require(m) end
        return rawget(t, k)
    end,
})

J.int64 = int64
J.numfmt = numfmt

local Object = {}
Object.__index = Object
Object.__name = "java.lang.Object"
Object.__simple = "Object"
Object.__isa = { [Object] = true }
Object.__kind = "class"
J.Object = Object

function J.class(name)
    local c = { __name = name, __sinit = {}, __iinits = {}, __einit = {} }
    c.__index = c
    return c
end

local interfaces = {}

function J.sinit(c, f) c.__sinit[#c.__sinit + 1] = f end
function J.iinit(c, f) c.__iinits[#c.__iinits + 1] = f end
function J.einit(c, f) c.__einit[#c.__einit + 1] = f end

local internal = { __index = true, __name = true, __isa = true, __super = true, __sinit = true, __iinits = true,
    __einit = true, __alloc = true, __iinit = true, __clinit = true, __ci = true, __kind = true, __simple = true,
    __ifaces = true, __values = true, __enum = true, __record = true, __sam = true, __abstract = true, __init = true,
    __call = true, __outerinfo = true, __statics = true, }

local function inherit(c, from)
    for k, v in pairs(from) do
        if type(v) == "function" and rawget(c, k) == nil and not internal[k] then
            if type(k) ~= "string" or sub(k, 1, 6) ~= "__init" then rawset(c, k, v) end
        end
    end
end

local function make_alloc(c, fields, outer)
    local names, values, n = {}, {}, 0
    for k, v in pairs(fields) do
        n = n + 1
        names[n], values[n] = k, v
    end
    if outer then
        return function(o)
            local obj = { __outer = o }
            for i = 1, n do obj[names[i]] = values[i] end
            return setmetatable(obj, c)
        end
    end
    if n == 0 then return function() return setmetatable({}, c) end end
    if n == 1 then
        local k1, v1 = names[1], values[1]
        return function() return setmetatable({ [k1] = v1 }, c) end
    end
    if n == 2 then
        local k1, v1, k2, v2 = names[1], values[1], names[2], values[2]
        return function() return setmetatable({ [k1] = v1, [k2] = v2 }, c) end
    end
    return function()
        local obj = {}
        for i = 1, n do obj[names[i]] = values[i] end
        return setmetatable(obj, c)
    end
end

function J.setup(c, super, ifaces, info)
    local kind = info.kind
    if kind ~= "interface" then super = super or Object end
    c.__super = super
    c.__ifaces = ifaces
    c.__kind = kind
    c.__simple = info.name
    c.__abstract = info.abstract
    local isa = { [c] = true }
    if super then for k in pairs(super.__isa) do isa[k] = true end end
    for _, i in ipairs(ifaces) do
        for k in pairs(i.__isa or { [i] = true }) do isa[k] = true end
    end
    if kind == "interface" then isa[Object] = true end
    c.__isa = isa
    if info.aliases then
        for alias, target in pairs(info.aliases) do
            if rawget(c, alias) == nil then rawset(c, alias, rawget(c, target)) end
        end
    end
    if super then inherit(c, super) end
    for _, i in ipairs(ifaces) do inherit(c, i) end
    if info.consts then for k, v in pairs(info.consts) do rawset(c, k, v) end end
    if info.statics then for k, v in pairs(info.statics) do rawset(c, k, v) end end
    c.__alloc = make_alloc(c, info.fields or {}, info.outer)
    local inits = c.__iinits
    local ninit = #inits
    if ninit == 0 then
        c.__iinit = function(this) return this end
    elseif ninit == 1 then
        local f = inits[1]
        c.__iinit = function(this) f(this) return this end
    else
        c.__iinit = function(this)
            for i = 1, ninit do inits[i](this) end
            return this
        end
    end
    local einit, sinit = c.__einit, c.__sinit
    if #einit == 0 and #sinit == 0 and not (super and super.__clinit and not super.__ci) then
        c.__ci = true
        c.__clinit = function() return c end
    else
        c.__ci = false
        c.__clinit = function()
            if c.__ci then return c end
            c.__ci = true
            if super and super.__clinit and not super.__ci then super.__clinit() end
            for i = 1, #einit do einit[i]() end
            if info.enum then
                local values = {}
                for i, name in ipairs(info.enum) do values[i - 1] = rawget(c, name) end
                c.__values = values
                c.__nvalues = #info.enum
            end
            for i = 1, #sinit do sinit[i]() end
            return c
        end
    end
    if info.enum then
        c.__enum = info.enum
        if rawget(c, "toString") == nil or c.toString == Object.toString then rawset(c, "toString", J.Enum.toString) end
        if c.__ci then
            c.__values = {}
            c.__nvalues = 0
        end
    end
    if info.record then J.record(c, info.record) end
    if info.sam then
        local sam = info.sam
        c.__call = function(self, ...) return self[sam](self, ...) end
        c.__sam = sam
    elseif super and super.__call then
        c.__call = super.__call
        c.__sam = super.__sam
    end
    c.__tostring = function(self) return self:toString() end
    return c
end

local function iface(key, name, supers)
    local c = J.class(name)
    J.setup(c, nil, supers or {}, { kind = "interface", name = name:match("([^.$]+)$") })
    J[key] = c
    interfaces[key] = c
    return c
end
J.iface = iface
do
    local Iterable = iface("Iterable", "java.lang.Iterable")
    iface("Comparable", "java.lang.Comparable")
    iface("CharSequence", "java.lang.CharSequence")
    iface("Runnable", "java.lang.Runnable")
    local AutoCloseable = iface("AutoCloseable", "java.lang.AutoCloseable")
    iface("Cloneable", "java.lang.Cloneable")
    iface("Appendable", "java.lang.Appendable")
    iface("Serializable", "java.io.Serializable")
    iface("Closeable", "java.io.Closeable", { AutoCloseable })
    iface("Flushable", "java.io.Flushable")
    iface("Spliterator", "java.util.Spliterator")
    iface("RandomAccess", "java.util.RandomAccess")
    local Iterator = iface("Iterator", "java.util.Iterator")
    iface("ListIterator", "java.util.ListIterator", { Iterator })
    iface("Enumeration", "java.util.Enumeration")
    local Collection = iface("Collection", "java.util.Collection", { Iterable })
    local Seq = iface("SequencedCollection", "java.util.SequencedCollection", { Collection })
    iface("List", "java.util.List", { Seq })
    local Set = iface("Set", "java.util.Set", { Collection })
    local SeqSet = iface("SequencedSet", "java.util.SequencedSet", { Set, Seq })
    local SortedSet = iface("SortedSet", "java.util.SortedSet", { SeqSet })
    iface("NavigableSet", "java.util.NavigableSet", { SortedSet })
    local Queue = iface("Queue", "java.util.Queue", { Collection })
    iface("Deque", "java.util.Deque", { Queue, Seq })
    iface("BlockingQueue", "java.util.concurrent.BlockingQueue", { Queue })
    local Map = iface("Map", "java.util.Map")
    local SeqMap = iface("SequencedMap", "java.util.SequencedMap", { Map })
    local SortedMap = iface("SortedMap", "java.util.SortedMap", { SeqMap })
    iface("NavigableMap", "java.util.NavigableMap", { SortedMap })
    iface("ConcurrentMap", "java.util.concurrent.ConcurrentMap", { Map })
    iface("Map_Entry", "java.util.Map$Entry")
    iface("MatchResult", "java.util.regex.MatchResult")
    for _, key in ipairs({ "List", "Set", "Map" }) do
        setmetatable(J[key], {
            __index = function(t, k)
                require "cc.internal.java.util"
                return rawget(t, k)
            end,
        })
    end
end

function J.dcall(iface, name, recv, ...)
    if type(recv) == "table" then return recv[name](recv, ...) end
    return iface[name](recv, ...)
end

function J.scall(recv, name, ...)
    if type(recv) == "function" then return recv(...) end
    if recv == nil then error(J.newEx(J.NullPointerException, nil), 0) end
    return recv[name](recv, ...)
end

local idhash = setmetatable({}, { __mode = "k" })
local seed = 0x1b6d3586
local function next_hash()
    seed = bxor(seed, lshift(seed, 13))
    seed = bxor(seed, rshift(seed, 17))
    seed = bxor(seed, lshift(seed, 5))
    return band(seed, 0x7fffffff)
end

function J.identityHashCode(o)
    if o == nil then return 0 end
    local t = type(o)
    if t ~= "table" and t ~= "function" and t ~= "thread" then return J.hashCode(o) end
    local h = idhash[o]
    if not h then
        h = next_hash()
        idhash[o] = h
    end
    return h
end

function Object.init(self) return self end
function Object.equals(a, b) return rawequal(a, b) end
function Object.hashCode(a) return J.identityHashCode(a) end
function Object.toString(a)
    return J.className(a) .. "@" .. format("%x", J.identityHashCode(a))
end
function Object.getClass(a) return J.getClass(a) end
function Object.clone(a)
    local copy = {}
    for k, v in pairs(a) do copy[k] = v end
    return setmetatable(copy, getmetatable(a))
end
Object.__tostring = Object.toString

function J.className(o)
    local t = type(o)
    if t == "string" then return "java.lang.String" end
    if t == "number" then return "java.lang.Integer" end
    if t == "boolean" then return "java.lang.Boolean" end
    if t == "function" then return "Main$$Lambda/0x0000000801000a00" end
    if t == "table" then
        local mt = getmetatable(o)
        if mt then
            if mt.__tag then return mt.__tag end
            if mt.__name then return mt.__name end
        end
    end
    return "java.lang.Object"
end

local string_isa, int_isa, bool_isa = {}, {}, {}

function J.tostr(o)
    local t = type(o)
    if t == "string" then return o end
    if t == "number" then
        if o ~= o or o == huge or o == -huge or o % 1 ~= 0 then return J.dtostr(o) end
        return format("%d", o)
    end
    if o == nil then return "null" end
    if t == "boolean" then return o and "true" or "false" end
    if t == "table" then
        local f = o.toString
        if f then return f(o) end
        return tostring(o)
    end
    return J.className(o) .. "@" .. format("%x", J.identityHashCode(o))
end

local function npe(msg)
    return J.NullPointerException.initMsg(setmetatable({}, J.NullPointerException), msg)
end
J.npe = function() return npe(nil) end

function J.toString(o)
    if o == nil then error(npe(nil), 0) end
    return J.tostr(o)
end

function J.equals(a, b)
    if a == nil then error(npe(nil), 0) end
    if a == b then return true end
    if type(a) == "table" then
        local f = a.equals
        if f then return f(a, b) end
    end
    return false
end

local string_hash_cache, string_hash_count = {}, 0
local function string_hash(s)
    local h = string_hash_cache[s]
    if h then return h end
    h = 0
    for i = 1, #s do h = (h * 31 + byte(s, i)) % 4294967296 end
    if h >= 2147483648 then h = h - 4294967296 end
    if string_hash_count > 4096 then
        string_hash_cache, string_hash_count = {}, 0
    end
    string_hash_cache[s] = h
    string_hash_count = string_hash_count + 1
    return h
end
J.stringHash = string_hash

function J.hashCode(o)
    local t = type(o)
    if t == "string" then return string_hash(o) end
    if t == "number" then return o end
    if t == "boolean" then return o and 1231 or 1237 end
    if o == nil then error(npe(nil), 0) end
    if t == "table" then
        local f = o.hashCode
        if f then return f(o) end
    end
    return J.identityHashCode(o)
end

local function string_compare(a, b)
    if a == b then return 0 end
    local n = #a
    local m = #b
    local k = n < m and n or m
    for i = 1, k do
        local x, y = byte(a, i), byte(b, i)
        if x ~= y then return x - y end
    end
    return n - m
end
J.stringCompare = string_compare

function J.compareTo(a, b)
    local t = type(a)
    if t == "number" then
        if b == nil then error(npe(nil), 0) end
        if a < b then return -1 elseif a > b then return 1 else return 0 end
    end
    if t == "string" then
        if b == nil then error(npe(nil), 0) end
        return string_compare(a, b)
    end
    if t == "boolean" then
        if a == b then return 0 end
        return a and 1 or -1
    end
    if a == nil then error(npe(nil), 0) end
    return a:compareTo(b)
end

function J.isa(o, c)
    local t = type(o)
    if t == "table" then
        local mt = getmetatable(o)
        local isa = mt and mt.__isa
        return isa ~= nil and isa[c] == true
    elseif t == "string" then
        return string_isa[c] == true
    elseif t == "number" then
        return int_isa[c] == true
    elseif t == "boolean" then
        return bool_isa[c] == true
    elseif t == "function" then
        return c == Object or c.__kind == "interface"
    end
    return false
end

local function simple_cast_name(c) return c.__name or "?" end

local function module_of(name)
    if name:find("^java%.") then return "module java.base of loader 'bootstrap'" end
    return "unnamed module of loader 'app'"
end

function J.cast(o, c)
    if o == nil or J.isa(o, c) then return o end
    local from, to = J.className(o), simple_cast_name(c)
    local fm, tm = module_of(from), module_of(to)
    local where
    if fm == tm then
        where = from .. " and " .. to .. " are in " .. fm
    else
        where = from .. " is in " .. fm .. "; " .. to .. " is in " .. tm
    end
    error(J.ClassCastException.initMsg(setmetatable({}, J.ClassCastException),
        "class " .. from .. " cannot be cast to class " .. to .. " (" .. where .. ")"), 0)
end

J.NOMATCH = {}
local EXIT = setmetatable({}, { __tostring = function() return "exit" end })
J.EXIT = EXIT

local Throwable = J.class("java.lang.Throwable")
J.Throwable = Throwable

local chunk_source, file_name, fn_names = nil, "Main.java", {}
function J.fnames(file, names)
    file_name = file
    fn_names = names
    local info = debug.getinfo(2, "S")
    if info then chunk_source = info.source end
end

local function capture(start, ex)
    local frames = {}
    if not chunk_source then return frames end
    local skipping, chain = ex ~= nil, nil
    for level = start, 200 do
        local info = debug.getinfo(level, "Sl")
        if not info then break end
        if info.source == chunk_source then
            if skipping then
                local name = fn_names[info.linedefined]
                local cls = name and name:match("^(.*)%.<init>$")
                if cls then
                    if not chain then
                        chain = {}
                        local c = getmetatable(ex)
                        while c do
                            chain[c.__name] = true
                            c = c.__super
                        end
                    end
                    if not chain[cls] then skipping = false end
                else
                    skipping = false
                end
            end
            if not skipping then frames[#frames + 1] = { info.linedefined, info.currentline } end
        end
    end
    local merged, pending = {}, nil
    for i = 1, #frames do
        local f = frames[i]
        if fn_names[f[1]] == "" then
            if not pending then pending = f[2] end
        else
            merged[#merged + 1] = pending and { f[1], pending } or f
            pending = nil
        end
    end
    return merged
end
J.capture = capture

function Throwable.init(self)
    self["$trace"] = capture(3, self)
    return self
end
function Throwable.initMsg(self, msg)
    self["$msg"] = msg
    self["$trace"] = capture(3, self)
    return self
end
function Throwable.initMsgCause(self, msg, cause)
    self["$msg"] = msg
    self["$cause"] = cause
    self["$trace"] = capture(3, self)
    return self
end
function Throwable.initCause(self, cause)
    if cause ~= nil then self["$msg"] = cause:toString() end
    self["$cause"] = cause
    self["$trace"] = capture(3, self)
    return self
end
function Throwable.initObj(self, detail)
    self["$msg"] = detail ~= nil and J.tostr(detail) or nil
    if J.isa(detail, Throwable) then self["$cause"] = detail end
    self["$trace"] = capture(3, self)
    return self
end
function Throwable.getMessage(self) return self["$msg"] end
function Throwable.getLocalizedMessage(self) return self:getMessage() end
function Throwable.getCause(self) return self["$cause"] end
function Throwable.setCause(self, cause)
    self["$cause"] = cause
    return self
end
function Throwable.toString(self)
    local msg = self:getLocalizedMessage()
    local name = J.className(self)
    if msg ~= nil then return name .. ": " .. msg end
    return name
end
function Throwable.fillInStackTrace(self)
    self["$trace"] = capture(3, self)
    return self
end
function Throwable.addSuppressed(self, t)
    local s = self["$supp"]
    if not s then
        s = {}
        self["$supp"] = s
    end
    s[#s + 1] = t
end
function Throwable.getSuppressed(self)
    local s = self["$supp"] or {}
    local out = { n = #s }
    for i = 1, #s do out[i - 1] = s[i] end
    return J.arr("[Ljava.lang.Throwable;", out, #s)
end

local function frame_name(linedefined)
    local name = fn_names[linedefined]
    if name == nil or name == "" then return "Main.main" end
    return name
end

local function frame_text(f)
    return frame_name(f[1]) .. "(" .. file_name .. ":" .. f[2] .. ")"
end

function J.traceLines(t)
    local lines = {}
    local frames = t["$trace"] or {}
    for i = 1, #frames do lines[#lines + 1] = "\tat " .. frame_text(frames[i]) end
    return lines
end

local function enclosed_lines(t, lines, enclosing, caption, prefix, seen)
    if seen[t] then
        lines[#lines + 1] = prefix .. caption .. "[CIRCULAR REFERENCE: " .. t:toString() .. "]"
        return
    end
    seen[t] = true
    local trace = t["$trace"] or {}
    local m, n = #trace, #enclosing
    while m >= 1 and n >= 1 and frame_text(trace[m]) == frame_text(enclosing[n]) do
        m = m - 1
        n = n - 1
    end
    local common = #trace - m
    lines[#lines + 1] = prefix .. caption .. t:toString()
    for i = 1, m do lines[#lines + 1] = prefix .. "\tat " .. frame_text(trace[i]) end
    if common ~= 0 then lines[#lines + 1] = prefix .. "\t... " .. common .. " more" end
    local supp = t["$supp"]
    if supp then
        for i = 1, #supp do enclosed_lines(supp[i], lines, trace, "Suppressed: ", prefix .. "\t", seen) end
    end
    local cause = t["$cause"]
    if cause ~= nil and cause ~= t then enclosed_lines(cause, lines, trace, "Caused by: ", prefix, seen) end
end

function J.stackLines(t)
    local lines = { t:toString() }
    local trace = t["$trace"] or {}
    for i = 1, #trace do lines[#lines + 1] = "\tat " .. frame_text(trace[i]) end
    local seen = { [t] = true }
    local supp = t["$supp"]
    if supp then
        for i = 1, #supp do enclosed_lines(supp[i], lines, trace, "Suppressed: ", "\t", seen) end
    end
    local cause = t["$cause"]
    if cause ~= nil and cause ~= t then enclosed_lines(cause, lines, trace, "Caused by: ", "", seen) end
    return lines
end

function Throwable.printStackTrace(self)
    local err = J.err
    for _, l in ipairs(J.stackLines(self)) do err:println_s(l) end
end

function Throwable.getStackTrace(self)
    local frames = self["$trace"] or {}
    local out = {}
    for i = 1, #frames do
        local name = frame_name(frames[i][1])
        local cls, method = name:match("^(.*)%.([^.]*)$")
        out[i - 1] = J.StackTraceElement.make(cls or name, method or "", file_name, frames[i][2])
    end
    return J.arr("[Ljava.lang.StackTraceElement;", out, #frames)
end
function Throwable.setStackTrace() end

local StackTraceElement = J.class("java.lang.StackTraceElement")
J.StackTraceElement = StackTraceElement
function StackTraceElement.make(cls, method, file, line)
    return setmetatable({ cls = cls, method = method, file = file, line = line }, StackTraceElement)
end
function StackTraceElement.getMethodName(self) return self.method end
function StackTraceElement.getClassName(self) return self.cls end
function StackTraceElement.getLineNumber(self) return self.line end
function StackTraceElement.getFileName(self) return self.file end
function StackTraceElement.toString(self) return self.cls .. "." .. self.method .. "(" .. self.file .. ":" .. self.line .. ")" end

local function exception(name, parent)
    local simple = name:match("([^.$]+)$")
    local c = J.class(name)
    J.setup(c, parent, {}, { kind = "class", name = simple })
    J[simple] = c
    return c
end

J.setup(Throwable, Object, {}, { kind = "class", name = "Throwable" })
J.setup(StackTraceElement, Object, {}, { kind = "class", name = "StackTraceElement" })
local Exception = exception("java.lang.Exception", Throwable)
local RuntimeException = exception("java.lang.RuntimeException", Exception)
local Error = exception("java.lang.Error", Throwable)
exception("java.lang.ArithmeticException", RuntimeException)
local IOOBE = exception("java.lang.IndexOutOfBoundsException", RuntimeException)
exception("java.lang.ArrayIndexOutOfBoundsException", IOOBE)
exception("java.lang.StringIndexOutOfBoundsException", IOOBE)
exception("java.lang.NullPointerException", RuntimeException)
exception("java.lang.ClassCastException", RuntimeException)
local IAE = exception("java.lang.IllegalArgumentException", RuntimeException)
local ISE = exception("java.lang.IllegalStateException", RuntimeException)
exception("java.lang.NumberFormatException", IAE)
local PSE = exception("java.util.regex.PatternSyntaxException", IAE)
function PSE.init3(self, desc, regex, index)
    self.desc, self.regex, self.index = desc, regex, index
    self["$trace"] = J.capture(3, self)
    return self
end
function PSE.getDescription(self) return self.desc end
function PSE.getIndex(self) return self.index end
function PSE.getPattern(self) return self.regex end
function PSE.getMessage(self)
    local msg = self.desc
    if self.index >= 0 then msg = msg .. " near index " .. self.index end
    msg = msg .. "\n" .. tostring(self.regex)
    if self.index >= 0 and self.regex and self.index < #self.regex then msg = msg .. "\n" .. string.rep(" ", self.index) .. "^" end
    return msg
end
function J.patternFail(msg)
    local engine = require "cc.internal.managed.regex"
    local desc, index = msg:match("^(.-) near index (%-?%d+)$")
    local e = setmetatable({}, PSE)
    PSE.init3(e, desc or msg, engine.current, tonumber(index) or -1)
    error(e, 0)
end
exception("java.lang.UnsupportedOperationException", RuntimeException)
exception("java.lang.ArrayStoreException", RuntimeException)
exception("java.lang.NegativeArraySizeException", RuntimeException)
exception("java.lang.CloneNotSupportedException", Exception)
exception("java.lang.InterruptedException", Exception)
local ROE = exception("java.lang.ReflectiveOperationException", Exception)
exception("java.lang.ClassNotFoundException", ROE)
exception("java.lang.SecurityException", RuntimeException)
local VME = exception("java.lang.VirtualMachineError", Error)
exception("java.lang.StackOverflowError", VME)
exception("java.lang.OutOfMemoryError", VME)
exception("java.lang.AssertionError", Error)
exception("java.lang.ExceptionInInitializerError", Error)
exception("java.lang.MatchException", RuntimeException)
local NSEE = exception("java.util.NoSuchElementException", RuntimeException)
exception("java.util.ConcurrentModificationException", RuntimeException)
exception("java.util.InputMismatchException", NSEE)
exception("java.util.EmptyStackException", RuntimeException)
exception("java.util.MissingResourceException", RuntimeException)
local IOE = exception("java.io.IOException", Exception)
exception("java.io.FileNotFoundException", IOE)
exception("java.io.EOFException", IOE)
exception("java.io.UncheckedIOException", RuntimeException)
exception("java.util.concurrent.ExecutionException", Exception)
exception("java.util.concurrent.TimeoutException", Exception)
exception("java.util.concurrent.CancellationException", ISE)
exception("java.util.concurrent.CompletionException", RuntimeException)
exception("cc.LuaException", RuntimeException)

for name, c in pairs({ Exception = Exception, RuntimeException = RuntimeException, Error = Error }) do J[name] = c end
for _, c in ipairs({ J.IndexOutOfBoundsException, J.ArrayIndexOutOfBoundsException, J.StringIndexOutOfBoundsException }) do
    c.initIndex = function(self, i)
        local prefix = c == J.StringIndexOutOfBoundsException and "String index out of range: "
            or c == J.ArrayIndexOutOfBoundsException and "Array index out of range: " or "Index out of range: "
        self["$msg"] = prefix .. i
        self["$trace"] = capture(3, self)
        return self
    end
end
J.Math, J.StrictMath, J.System = {}, {}, {}

function J.newEx(c, msg)
    local e = setmetatable({}, c)
    e["$msg"] = msg
    e["$trace"] = capture(3)
    return e
end
local newEx = J.newEx

function J.throw(e)
    if e == nil then e = newEx(J.NullPointerException, nil) end
    error(e, 0)
end

function J.matchException(v)
    return newEx(J.MatchException, v == nil and nil or J.tostr(v))
end

local function is_throwable(e)
    if type(e) ~= "table" then return false end
    local mt = getmetatable(e)
    local isa = mt and mt.__isa
    return isa ~= nil and isa[Throwable] == true
end
J.isThrowable = is_throwable

local function uncatchable(e)
    if e == EXIT then return true end
    if type(e) ~= "string" then return false end
    return e == "Terminated" or find(e, "Terminated$") ~= nil or find(e, "Too long without yielding", 1, true) ~= nil
end
J.uncatchable = uncatchable

local function convert_error(e)
    if is_throwable(e) or uncatchable(e) or e == J.NOMATCH then return e end
    local msg = type(e) == "string" and e or tostring(e)
    local stripped = msg:gsub("^[^:\n]*:%d+: ", "")
    local c
    if find(stripped, "nil value", 1, true) or find(stripped, "attempt to index", 1, true) and find(stripped, "nil", 1, true)
        or find(stripped, "attempt to compare nil", 1, true) or find(stripped, "attempt to compare number with nil", 1, true)
        or find(stripped, "with nil", 1, true) then
        c = J.NullPointerException
        stripped = nil
    elseif find(stripped, "stack overflow", 1, true) then
        c = J.StackOverflowError
        stripped = nil
    else
        c = J.LuaException
    end
    local ex = setmetatable({}, c)
    ex["$msg"] = stripped
    ex["$trace"] = capture(3)
    return ex
end
J.convertError = convert_error

function J.try(body, catcher, fin)
    local ok, c, v = xpcall(body, convert_error)
    if not ok and catcher and is_throwable(c) then
        local ex = c
        ok, c, v = xpcall(catcher, convert_error, ex)
        if ok and c == J.NOMATCH then
            ok, c, v = false, ex, nil
        end
    end
    if fin and not (not ok and c == EXIT) then
        local fc, fv = fin()
        if fc then return fc, fv end
    end
    if not ok then error(c, 0) end
    return c, v
end

function J.withres(res, body)
    local ok, c, v = xpcall(body, convert_error)
    if res ~= nil then
        if ok then
            J.scall(res, "close")
        elseif c ~= EXIT then
            local cok, cerr = xpcall(function() J.scall(res, "close") end, convert_error)
            if not cok and is_throwable(c) and is_throwable(cerr) then c:addSuppressed(cerr) end
        end
    end
    if not ok then error(c, 0) end
    return c, v
end

local P31, P32 = 2147483648, 4294967296

local function w(x)
    if x >= -2147483648 and x <= 2147483647 then return x + 0 end
    return (x + P31) % P32 - P31
end
J.w = w
function J.iadd(a, b) return w(a + b) end
J.negz = -1 / math.huge

function J.imul(a, b)
    local p = a * b
    if p >= -9007199254740992 and p <= 9007199254740992 then return w(p) end
    local bl = b % 65536
    return w(w(a * ((b - bl) / 65536)) * 65536 + a * bl)
end

local function div_zero()
    return newEx(J.ArithmeticException, "/ by zero")
end

function J.idiv(a, b)
    if b == 0 then error(div_zero(), 0) end
    local q = (a - fmod(a, b)) / b
    if q == 2147483648 then return -2147483648 end
    return q + 0
end

function J.imod(a, b)
    if b == 0 then error(div_zero(), 0) end
    return fmod(a, b) + 0
end

local function signed(x)
    if x >= P31 then return x - P32 end
    return x
end
J.signed = signed

function J.band(a, b) return signed(band(a, b)) end
function J.bor(a, b) return signed(bor(a, b)) end
function J.bxor(a, b) return signed(bxor(a, b)) end
function J.bnot(a) return signed(bnot(a)) end
function J.shl(a, n) return signed(lshift(a % P32, n % 32)) end
function J.shr(a, n) return signed(arshift(a % P32, n % 32)) end
function J.ushr(a, n) return signed(rshift(a % P32, n % 32)) end

function J.i2b(x)
    x = x % 256
    if x >= 128 then return x - 256 end
    return x
end
function J.i2s(x)
    x = x % 65536
    if x >= 32768 then return x - 65536 end
    return x
end
function J.i2c(x) return x % 65536 end

function J.d2i(d)
    if d ~= d then return 0 end
    if d >= 2147483647 then return 2147483647 end
    if d <= -2147483648 then return -2147483648 end
    if d >= 0 then return floor(d) end
    return -floor(-d) + 0
end

J.fround = numfmt.fround

function J.dmod(a, b) return fmod(a, b) end

local i64_add, i64_sub, i64_mul = int64.add, int64.sub, int64.mul
J.ladd = i64_add
J.lsub = i64_sub
J.lmul = i64_mul
J.lneg = int64.neg
J.land = int64.band
J.lor = int64.bor
J.lxor = int64.bxor
J.lnot = int64.bnot
J.lshl = int64.shl
J.lshr = int64.shr
J.lushr = int64.ushr
J.l2i = int64.toint
J.l2d = int64.todouble
J.d2l = int64.fromdouble
J.LMAX = int64.MAX
J.LMIN = int64.MIN

local function lzero(b) return b == 0 end
function J.ldiv(a, b)
    if lzero(b) then error(div_zero(), 0) end
    return int64.div(a, b)
end
function J.lmod(a, b)
    if lzero(b) then error(div_zero(), 0) end
    return int64.mod(a, b)
end
function J.lconst(hi, lo) return int64.make(hi, lo) end
J.ltostr = int64.tostring

local char_cache = {}
for i = 0, 255 do char_cache[i] = char(i) end

function J.chr(c)
    local s = char_cache[c]
    if s then return s end
    if c < 0x800 then
        return char(0xC0 + floor(c / 64), 0x80 + c % 64)
    end
    return char(0xE0 + floor(c / 4096), 0x80 + floor(c / 64) % 64, 0x80 + c % 64)
end

local shortest = numfmt.shortest

local function java_digits(neg, digits, exp)
    local out
    if exp >= -3 and exp < 7 then
        if exp >= 0 then
            if #digits <= exp + 1 then
                out = digits .. ("0"):rep(exp + 1 - #digits) .. ".0"
            else
                out = sub(digits, 1, exp + 1) .. "." .. sub(digits, exp + 2)
            end
        else
            out = "0." .. ("0"):rep(-exp - 1) .. digits
        end
    else
        out = sub(digits, 1, 1) .. "." .. (#digits > 1 and sub(digits, 2) or "0") .. "E" .. exp
    end
    if neg then return "-" .. out end
    return out
end

function J.dtostr(d)
    if d ~= d then return "NaN" end
    if d == huge then return "Infinity" end
    if d == -huge then return "-Infinity" end
    if d == 0 then
        if 1 / d < 0 then return "-0.0" end
        return "0.0"
    end
    local neg = d < 0
    if neg then d = -d end
    if d < 1e7 and d % 1 == 0 then
        return (neg and "-" or "") .. format("%d", d) .. ".0"
    end
    local digits, exp = shortest(d, false, 2)
    return java_digits(neg, digits, exp)
end

function J.ftostr(d)
    if d ~= d then return "NaN" end
    if d == huge then return "Infinity" end
    if d == -huge then return "-Infinity" end
    if d == 0 then
        if 1 / d < 0 then return "-0.0" end
        return "0.0"
    end
    local neg = d < 0
    if neg then d = -d end
    if d < 1e7 and d % 1 == 0 then
        return (neg and "-" or "") .. format("%d", d) .. ".0"
    end
    local digits, exp = shortest(d, true, 2)
    return java_digits(neg, digits, exp)
end

local function box_class(name, simple)
    local c = J.class(name)
    c.__simple = simple
    return c
end

local DoubleBox = box_class("java.lang.Double", "Double")
local FloatBox = box_class("java.lang.Float", "Float")
local LongBox = box_class("java.lang.Long", "Long")
local ShortBox = box_class("java.lang.Short", "Short")
local ByteBox = box_class("java.lang.Byte", "Byte")
local CharBox = box_class("java.lang.Character", "Character")
J.DoubleBox, J.FloatBox, J.LongBox, J.ShortBox, J.ByteBox, J.CharBox = DoubleBox, FloatBox, LongBox, ShortBox, ByteBox, CharBox

function J.box_double(v) return setmetatable({ v = v }, DoubleBox) end
function J.box_float(v) return setmetatable({ v = v }, FloatBox) end
function J.box_long(v) return setmetatable({ v = v }, LongBox) end
function J.box_short(v) return setmetatable({ v = v }, ShortBox) end
function J.box_byte(v) return setmetatable({ v = v }, ByteBox) end
function J.box_char(v) return setmetatable({ v = v }, CharBox) end

function J.ni(x)
    if x == nil then error(npe(nil), 0) end
    return x
end
J.nb = J.ni

function J.unbox(o, prim)
    if o == nil then error(npe(nil), 0) end
    local t = type(o)
    local v
    if t == "number" or t == "boolean" then
        v = o
    elseif t == "table" and rawget(o, "v") ~= nil and getmetatable(o) ~= nil then
        v = o.v
    else
        J.cast(o, prim == "boolean" and J.Boolean or J.Integer)
    end
    if prim == "int" then
        if getmetatable(o) == LongBox then return int64.toint(v) end
        return J.d2i(v)
    elseif prim == "long" then
        if type(v) == "number" and v % 1 ~= 0 then return int64.fromdouble(v) end
        return v
    elseif prim == "double" then
        return int64.todouble(v)
    elseif prim == "float" then
        return numfmt.fround(int64.todouble(v))
    end
    return v
end

function J.boxeq(a, b)
    if a == nil or b == nil then return a == b end
    if type(a) == "number" and type(b) == "number" then
        return a == b and a >= -128 and a <= 127
    end
    if a == b then return true end
    if type(a) ~= "table" or type(b) ~= "table" then return false end
    local ma = getmetatable(a)
    if ma ~= getmetatable(b) then return false end
    local v, x = a.v, b.v
    if v ~= x then return false end
    if ma == CharBox then return v <= 127 end
    if ma == LongBox or ma == ShortBox or ma == ByteBox then return type(v) == "number" and v >= -128 and v <= 127 end
    return false
end

local function double_bits(d)
    local s = string.pack("<d", d)
    local lo, hi = string.unpack("<I4I4", s)
    return hi, lo
end
J.doubleBits = double_bits

function DoubleBox.equals(a, b)
    if getmetatable(b) ~= DoubleBox then return false end
    local x, y = a.v, b.v
    if x ~= x then return y ~= y end
    if x == 0 and y == 0 then return 1 / x == 1 / y end
    return x == y
end
function DoubleBox.hashCode(a)
    local v = a.v
    if v ~= v then v = 0 / 0 end
    local hi, lo = double_bits(v)
    if v ~= v then hi, lo = 0x7ff80000, 0 end
    return signed(bxor(hi, lo))
end
function DoubleBox.toString(a) return J.dtostr(a.v) end
function DoubleBox.compareTo(a, b) return J.dcompare(a.v, b.v) end
function FloatBox.equals(a, b)
    if getmetatable(b) ~= FloatBox then return false end
    local x, y = a.v, b.v
    if x ~= x then return y ~= y end
    return x == y and 1 / x == 1 / y or x == y and x ~= 0
end
function FloatBox.hashCode(a)
    local v = a.v
    if v ~= v then return 0x7fc00000 end
    return signed((string.unpack("<I4", string.pack("<f", v))))
end
function FloatBox.toString(a) return J.ftostr(a.v) end
function FloatBox.compareTo(a, b) return J.dcompare(a.v, b.v) end
function LongBox.equals(a, b) return getmetatable(b) == LongBox and a.v == b.v end
function LongBox.hashCode(a)
    local hi, lo = int64.split(a.v)
    return signed(bxor(hi % P32, lo))
end
function LongBox.toString(a) return int64.tostring(a.v) end
function LongBox.compareTo(a, b) return int64.cmp(a.v, b.v) end
for _, c in ipairs({ ShortBox, ByteBox }) do
    c.equals = function(a, b) return getmetatable(b) == c and a.v == b.v end
    c.hashCode = function(a) return a.v end
    c.toString = function(a) return format("%d", a.v) end
    c.compareTo = function(a, b) return a.v - b.v end
end
function CharBox.equals(a, b) return getmetatable(b) == CharBox and a.v == b.v end
function CharBox.hashCode(a) return a.v end
function CharBox.toString(a) return J.chr(a.v) end
function CharBox.compareTo(a, b) return a.v - b.v end

local array_methods = {}
local array_mts = {}

local function oob(i, n)
    return newEx(J.ArrayIndexOutOfBoundsException, "Index " .. J.tostr(i) .. " out of bounds for length " .. n)
end

local function array_mt(tag)
    local m = array_mts[tag]
    if m then return m end
    m = {
        __tag = tag,
        __name = tag,
        __index = function(t, i)
            if type(i) == "number" then
                local n = rawget(t, "n")
                if i >= 0 and i < n and i % 1 == 0 then return nil end
                error(oob(i, n), 2)
            end
            return array_methods[i]
        end,
        __newindex = function(t, i, v)
            if type(i) == "number" then
                local n = rawget(t, "n")
                if i >= 0 and i < n and i % 1 == 0 then
                    rawset(t, i, v)
                    return
                end
                error(oob(i, n), 2)
            end
            rawset(t, i, v)
        end,
        __tostring = function(t) return tag .. "@" .. format("%x", J.identityHashCode(t)) end,
    }
    m.__isa = { [Object] = true }
    array_mts[tag] = m
    return m
end
J.arrayMt = array_mt

function J.arr(tag, t, n)
    t.n = n
    return setmetatable(t, array_mt(tag))
end

local function fill(t, n, v)
    for s = 0, n - 1, 65536 do
        local e = s + 65535
        if e > n - 1 then e = n - 1 end
        for i = s, e do t[i] = v end
        if e < n - 1 then J.breathe() end
    end
end
J.fill = fill

function J.newarr(tag, n, default)
    if n < 0 then error(newEx(J.NegativeArraySizeException, J.tostr(n)), 0) end
    local t = { n = n }
    if default ~= nil then fill(t, n, default) end
    return setmetatable(t, array_mt(tag))
end

function J.newarrN(tag, dims, default)
    local function make(level, t)
        local n = dims[level]
        if n < 0 then error(newEx(J.NegativeArraySizeException, J.tostr(n)), 0) end
        local inner = sub(t, 2)
        local arr = { n = n }
        if level < #dims then
            for i = 0, n - 1 do arr[i] = make(level + 1, inner) end
        elseif default ~= nil and sub(t, 2, 2) ~= "[" then
            fill(arr, n, default)
        end
        return setmetatable(arr, array_mt(t))
    end
    return make(1, tag)
end

function J.isarr(o, tag)
    if type(o) ~= "table" then return false end
    local mt = getmetatable(o)
    local t = mt and mt.__tag
    if not t then return false end
    if t == tag then return true end
    if tag == "[Ljava.lang.Object;" then return sub(t, 1, 2) == "[L" or sub(t, 1, 2) == "[[" end
    return false
end

function J.castarr(o, tag)
    if o == nil or J.isarr(o, tag) then return o end
    return J.cast(o, J.class(tag))
end

function J.aset(t, i, v) t[i] = v end

function array_methods.clone(t)
    local copy = { n = t.n }
    for i = 0, t.n - 1 do copy[i] = rawget(t, i) end
    return setmetatable(copy, getmetatable(t))
end
function array_methods.equals(a, b) return rawequal(a, b) end
function array_methods.hashCode(a) return J.identityHashCode(a) end
function array_methods.toString(a) return getmetatable(a).__tag .. "@" .. format("%x", J.identityHashCode(a)) end
function array_methods.getClass(a) return J.arrClass(getmetatable(a).__tag) end

function J.arraycopy(src, sp, dst, dp, n)
    if src == nil or dst == nil then error(npe(nil), 0) end
    if n < 0 or sp < 0 or dp < 0 or sp + n > src.n or dp + n > dst.n then
        local bad
        if sp + n > src.n then
            bad = "arraycopy: last source index " .. (sp + n) .. " out of bounds for length " .. src.n
        elseif dp + n > dst.n then
            bad = "arraycopy: last destination index " .. (dp + n) .. " out of bounds for length " .. dst.n
        elseif n < 0 then
            bad = "arraycopy: length " .. n .. " is negative"
        elseif sp < 0 then
            bad = "arraycopy: source index " .. sp .. " out of bounds for length " .. src.n
        else
            bad = "arraycopy: destination index " .. dp .. " out of bounds for length " .. dst.n
        end
        error(newEx(J.ArrayIndexOutOfBoundsException, bad), 0)
    end
    if src == dst and sp < dp then
        for i = n - 1, 0, -1 do rawset(dst, dp + i, rawget(src, sp + i)) end
    else
        for i = 0, n - 1 do rawset(dst, dp + i, rawget(src, sp + i)) end
    end
end

local Enum = J.class("java.lang.Enum")
J.Enum = Enum
J.setup(Enum, Object, {}, { kind = "class", name = "Enum" })
function Enum.toString(self) return self.__name end
function Enum.name(self) return self.__name end
function Enum.ordinal(self) return self.__ordinal end
function Enum.compareTo(a, b) return a.__ordinal - b.__ordinal end
function Enum.getDeclaringClass(self) return J.classOf(J.enumClass(self)) end

function J.enumClass(e)
    local c = getmetatable(e)
    while c and not rawget(c, "__enum") do c = c.__super end
    return c
end

function J.enumValues(c)
    if not c.__ci then c.__clinit() end
    local values, n = c.__values, c.__nvalues or 0
    local out = { n = n }
    for i = 0, n - 1 do out[i] = values[i] end
    return setmetatable(out, array_mt("[L" .. c.__name .. ";"))
end

function J.enumValueOf(c, name)
    if not c.__ci then c.__clinit() end
    if name == nil then error(newEx(J.NullPointerException, "Name is null"), 0) end
    local values = c.__values
    for i = 0, (c.__nvalues or 0) - 1 do
        if values[i].__name == name then return values[i] end
    end
    error(newEx(J.IllegalArgumentException, "No enum constant " .. c.__name:gsub("%$", ".") .. "." .. name), 0)
end

local Record = J.class("java.lang.Record")
J.Record = Record
J.setup(Record, Object, {}, { kind = "class", name = "Record" })

local function component_string(v, tag)
    if tag == "D" then return J.dtostr(v) end
    if tag == "F" then return J.ftostr(v) end
    if tag == "C" then return J.chr(v) end
    if tag == "J" then return int64.tostring(v) end
    if tag == "Z" then return v and "true" or "false" end
    if tag == "I" or tag == "S" or tag == "B" then return format("%d", v) end
    return J.tostr(v)
end

local function component_hash(v, tag)
    if tag == "D" then return DoubleBox.hashCode({ v = v }) end
    if tag == "F" then return FloatBox.hashCode({ v = v }) end
    if tag == "J" then return LongBox.hashCode({ v = v }) end
    if tag == "Z" then return v and 1231 or 1237 end
    if tag == "I" or tag == "S" or tag == "B" or tag == "C" then return v end
    if v == nil then return 0 end
    return J.hashCode(v)
end

local function component_equal(a, b, tag)
    if tag == "D" or tag == "F" then
        if a ~= a then return b ~= b end
        return a == b and (a ~= 0 or 1 / a == 1 / b)
    end
    if tag == "L" or tag == "[" then
        if a == nil then return b == nil end
        if tag == "[" then return rawequal(a, b) end
        return J.equals(a, b)
    end
    return a == b
end

function J.record(c, comps)
    c.__record = comps
    if rawget(c, "toString") == nil or c.toString == Object.toString then
        rawset(c, "toString", function(self)
            local parts = {}
            for i, comp in ipairs(comps) do
                parts[i] = comp[1] .. "=" .. component_string(self[comp[2]], comp[3])
            end
            return c.__simple .. "[" .. table.concat(parts, ", ") .. "]"
        end)
    end
    if rawget(c, "equals") == nil or c.equals == Object.equals then
        rawset(c, "equals", function(self, other)
            if rawequal(self, other) then return true end
            if type(other) ~= "table" or getmetatable(other) ~= getmetatable(self) then return false end
            for _, comp in ipairs(comps) do
                if not component_equal(self[comp[2]], other[comp[2]], comp[3]) then return false end
            end
            return true
        end)
    end
    if rawget(c, "hashCode") == nil or c.hashCode == Object.hashCode then
        rawset(c, "hashCode", function(self)
            local h = 0
            for _, comp in ipairs(comps) do
                h = w((h * 31) % P32 + component_hash(self[comp[2]], comp[3]))
            end
            return h
        end)
    end
end

local err_buf = ""

local PrintStream = J.class("java.io.PrintStream")
J.PrintStream = PrintStream
J.setup(PrintStream, Object, {}, { kind = "class", name = "PrintStream" })

local out = setmetatable({}, PrintStream)
function out.print_s(_, s) write(s) end
function out.println_s(_, s) print(s) end
J.out = out

local errs = setmetatable({}, PrintStream)
function errs.print_s(_, s)
    err_buf = err_buf .. s
    while true do
        local nl = find(err_buf, "\n", 1, true)
        if not nl then break end
        printError(sub(err_buf, 1, nl - 1))
        err_buf = sub(err_buf, nl + 1)
    end
end
function errs.println_s(self, s) self:print_s(s .. "\n") end
J.err = errs

local function flush_err()
    if err_buf ~= "" then
        printError(err_buf)
        err_buf = ""
    end
end
J.flushErr = flush_err

function PrintStream.printf(self, fmt, args)
    self:print_s(J.format(fmt, args))
    return self
end
function PrintStream.write_b(self, b) self:print_s(J.chr(b % 256)) end
function PrintStream.print_s(_, s) write(s) end
function PrintStream.println_s(_, s) print(s) end
function PrintStream.new() return setmetatable({}, PrintStream) end

local fake_ms = 0
local function epoch_ms()
    if os.epoch then
        local ok, v = pcall(os.epoch, "utc")
        if ok and type(v) == "number" then return v end
    end
    if os.clock then
        local ok, v = pcall(os.clock)
        if ok and type(v) == "number" then return floor(v * 1000) end
    end
    fake_ms = fake_ms + 1
    return fake_ms
end

function J.currentTimeMillis() return epoch_ms() end

function J.nanoTime() return int64.mul(epoch_ms(), 1000000) end

J.exitCode = 0
function J.exit(code)
    J.exitCode = code
    error(EXIT, 0)
end

function J.getProperty(key)
    local props = { ["java.version"] = "21", ["line.separator"] = "\n", ["os.name"] = "CraftOS", ["user.name"] = "computer",
        ["java.vendor"] = "CC: Tweaked", ["file.separator"] = "/", ["path.separator"] = ":", }
    return props[key]
end

function J.iter(it)
    if it == nil then error(npe(nil), 0) end
    local iterator
    if type(it) == "function" then
        iterator = it()
    else
        local fast = it.__iter
        if fast then return fast(it) end
        iterator = it:iterator()
    end
    return function()
        if iterator:hasNext() then return true, iterator:next() end
        return nil
    end
end

function J.dyn(op, a, b)
    if op == "+" and (type(a) == "string" or type(b) == "string") then return J.tostr(a) .. J.tostr(b) end
    local x = type(a) == "table" and a.v or a
    local y = type(b) == "table" and b.v or b
    if op == "+" then return x + y
    elseif op == "-" then return x - y
    elseif op == "*" then return x * y
    elseif op == "/" then return x / y
    elseif op == "%" then return fmod(x, y)
    elseif op == "<" then return x < y
    elseif op == ">" then return x > y
    elseif op == "<=" then return x <= y
    elseif op == ">=" then return x >= y
    end
    return nil
end

function J.main(cls, name, ...)
    local n = select("#", ...)
    local args = { n = n }
    for i = 1, n do args[i - 1] = select(i, ...) end
    setmetatable(args, array_mt("[Ljava.lang.String;"))
    local ok, err = xpcall(function()
        if cls.__clinit and not cls.__ci then cls.__clinit() end
        cls[name](args)
        if rawget(J, "Thread") then J.Thread.finish() end
    end, convert_error)
    flush_err()
    if ok then return true end
    if err == EXIT then return J.exitCode == 0 end
    if is_throwable(err) then
        local lines = J.stackLines(err)
        printError("Exception in thread \"main\" " .. lines[1])
        for i = 2, #lines do printError(lines[i]) end
        return false
    end
    error(err, 0)
end

function J.isaTables() return string_isa, int_isa, bool_isa end

string_isa[Object] = true
int_isa[Object] = true
bool_isa[Object] = true

return J
