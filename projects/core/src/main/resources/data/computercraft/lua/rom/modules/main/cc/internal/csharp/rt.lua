-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The core of the C# runtime: classes and structs, exceptions, arithmetic,
boxing, arrays, delegates, iterators and the program entry point. Compiled C#
programs require this module as `CS`; other parts of the library are loaded
when first used.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local int64 = require "cc.internal.managed.int64"
local numfmt = require "cc.internal.managed.numfmt"

local type, setmetatable, getmetatable, rawget, rawset, rawequal, pairs, ipairs, select, error, tostring, xpcall =
    type, setmetatable, getmetatable, rawget, rawset, rawequal, pairs, ipairs, select, error, tostring, xpcall
local floor, fmod, huge, abs = math.floor, math.fmod, math.huge, math.abs
local byte, char, format, sub, find, rep = string.byte, string.char, string.format, string.sub, string.find, string.rep
local concat, unpack = table.concat, table.unpack
local band, bor, bxor, bnot, lshift, rshift, arshift = bit32.band, bit32.bor, bit32.bxor, bit32.bnot, bit32.lshift, bit32.rshift, bit32.arshift
local co_create, co_resume, co_yield, co_status = coroutine.create, coroutine.resume, coroutine.yield, coroutine.status

local CS = {}

CS.breathe = require("cc.internal.lang_breathe").breathe

local lazy = {}
local function lazily(module, names)
    for _, n in ipairs(names) do lazy[n] = module end
end
lazily("cc.internal.csharp.text", {
    "String", "Char", "StringBuilder", "Regex", "RegexMatch", "RegexGroup", "RegexGroups", "RegexMatches", "strcmp",
    "strcmpIgnore", "Encoding",
})
lazily("cc.internal.csharp.fmt", {
    "format", "fmtInt", "fmtLong", "fmtULong", "fmtDouble", "fmtFloat", "fmtDecimal", "fmtValue", "fmtAny",
})
lazily("cc.internal.csharp.num", {
    "Math", "Int32", "Int64", "Int16", "Byte", "SByte", "UInt16", "UInt32", "UInt64", "Double", "Single", "Decimal",
    "Boolean", "Convert", "BigInteger", "BitConverter", "Random", "EnumParse", "EnumTryParse", "EnumIsDefined",
    "EnumGetValues", "EnumGetNames", "EnumGetName", "EnumHasFlag", "EnumCompare", "ULONG_MAX", "Guid",
})
lazily("cc.internal.csharp.coll", {
    "List", "Dictionary", "DictKeys", "DictValues", "HashSet", "SortedSet", "SortedDictionary", "SortedList", "Queue",
    "Stack", "LinkedList", "LinkedListNode", "PriorityQueue", "PQItems", "KeyValuePair", "Comparer", "EqualityComparer",
    "ReadOnlyCollection", "Array", "count", "listGet", "listSet", "compare", "equals", "hash", "keyOf", "hashCombine",
})
lazily("cc.internal.csharp.linq", { "Linq", "Grouping", "Lookup" })
lazily("cc.internal.csharp.misc", {
    "DateTime", "TimeSpan", "Stopwatch", "Environment", "Thread", "Task", "ParallelFor", "ParallelForEach",
    "Parallel", "Interlocked", "CancellationToken", "CancellationTokenSource", "Lock", "Lazy", "File", "Directory",
    "Path", "TextWriter", "TextReader", "StringWriter", "StringReader", "Debug", "GC", "EventArgs", "Index", "Range",
    "Tuple",
})
lazily("cc.internal.csharp.cc", {
    "cc", "LuaObject", "Lua", "Term", "Os", "Turtle", "Fs", "Peripheral", "Redstone", "Rednet", "Colors", "Colours",
    "Keys", "Textutils", "Http", "Gps", "Settings", "Disk", "Shell",
})

local all_modules = {
    "cc.internal.csharp.text", "cc.internal.csharp.fmt", "cc.internal.csharp.num", "cc.internal.csharp.coll",
    "cc.internal.csharp.linq", "cc.internal.csharp.misc", "cc.internal.csharp.cc",
}
setmetatable(CS, {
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

CS.int64 = int64
CS.numfmt = numfmt

local P31, P32, P53 = 2147483648, 4294967296, 9007199254740992
CS.NEGZ = -1 / huge

local Object = { __name = "System.Object", __simple = "Object", __ns = "System", __kind = "class" }
Object.__index = Object
Object.__isa = { [Object] = true }
CS.Object = Object

function CS.class(name)
    local c = { __name = name, __sinit = {}, __iinits = {} }
    c.__index = c
    return c
end

function CS.sinit(c, f) c.__sinit[#c.__sinit + 1] = f end
function CS.iinit(c, f) c.__iinits[#c.__iinits + 1] = f end

local internal = {
    __index = true, __name = true, __isa = true, __super = true, __sinit = true, __iinits = true, __alloc = true,
    __iinit = true, __clinit = true, __ci = true, __kind = true, __simple = true, __ifaces = true, __enum = true,
    __values = true, __names = true, __flags = true, __record = true, __abstract = true, __struct = true,
    __default = true, __fields = true, __eqcustom = true, __ns = true, __tostring = true, __eq = true, __call = true,
    __defmsg = true, __clr = true, __byvalue = true, __kinds = true, __recnames = true,
}

local function inherit(c, from)
    for k, v in pairs(from) do
        if rawget(c, k) == nil and not internal[k] and type(v) == "function" then
            if type(k) ~= "string" or sub(k, 1, 6) ~= "__init" then rawset(c, k, v) end
        end
    end
end

local LazyStruct = {}
function CS.lazyStruct(c) return setmetatable({ c = c }, LazyStruct) end

local function make_alloc(c, fields)
    local names, values, lazies, n = {}, {}, {}, 0
    for k, v in pairs(fields) do
        n = n + 1
        names[n] = k
        if getmetatable(v) == LazyStruct then
            lazies[n] = v.c
            values[n] = false
        else
            values[n] = v
        end
    end
    if next(lazies) then
        return function()
            local obj = {}
            for i = 1, n do
                local l = lazies[i]
                if l then obj[names[i]] = l.__default() else obj[names[i]] = values[i] end
            end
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

local function split_name(full)
    local ns, simple = full:match("^(.*)%.([^.]+)$")
    if not ns then return nil, full end
    return ns, simple
end

function CS.setup(c, super, ifaces, info)
    local kind = info.kind
    if kind ~= "interface" then super = super or Object end
    c.__super = super
    c.__ifaces = ifaces
    c.__kind = kind
    local full = info.full or c.__name
    c.__name = full
    local ns, simple = split_name(full:gsub("`%d+", ""))
    c.__simple = info.name or simple
    c.__ns = ns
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
            if rawget(c, alias) == nil then rawset(c, alias, c[target]) end
        end
    end
    if super then inherit(c, super) end
    for _, i in ipairs(ifaces) do inherit(c, i) end
    if info.statics then for k, v in pairs(info.statics) do if rawget(c, k) == nil then rawset(c, k, v) end end end
    local fields = {}
    if super and super.__fields then for k, v in pairs(super.__fields) do fields[k] = v end end
    if info.fields then for k, v in pairs(info.fields) do fields[k] = v end end
    c.__fields = fields
    c.__alloc = make_alloc(c, fields)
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
    if info.struct then
        c.__struct = true
        c.__byvalue = true
        c.__eqcustom = true
        local alloc = c.__alloc
        c.__default = alloc
    end
    local sinit = c.__sinit
    if #sinit == 0 and not (super and super.__clinit and not super.__ci) then
        c.__ci = true
        c.__clinit = function() return c end
    else
        c.__ci = false
        c.__clinit = function()
            if c.__ci then return c end
            c.__ci = true
            if super and super.__clinit and not super.__ci then super.__clinit() end
            for i = 1, #sinit do sinit[i]() end
            return c
        end
    end
    if info.enum then
        c.__enum = true
        c.__names = info.enum
        c.__values = info.values
        c.__flags = info.flags
    end
    if info.record then c.__record = true end
    if c.__record or rawget(c, "Equals") ~= nil or rawget(c, "GetHashCode") ~= nil or (super and super.__eqcustom) then
        c.__eqcustom = true
    end
    c.__tostring = function(self) return CS.ToString(self) end
    return c
end

local function iface(key, full, supers)
    local c = CS.class(full)
    CS.setup(c, nil, supers or {}, { kind = "interface", full = full })
    CS[key] = c
    return c
end
CS.iface = iface
do
    local IEnumerable = iface("IEnumerable", "System.Collections.IEnumerable")
    local IEnumerableT = iface("IEnumerable_1", "System.Collections.Generic.IEnumerable`1", { IEnumerable })
    iface("IComparable", "System.IComparable")
    iface("IComparable_1", "System.IComparable`1")
    iface("IEquatable_1", "System.IEquatable`1")
    iface("IDisposable", "System.IDisposable")
    iface("ICloneable", "System.ICloneable")
    iface("IFormattable", "System.IFormattable")
    iface("IEnumerator", "System.Collections.IEnumerator")
    iface("IEnumerator_1", "System.Collections.Generic.IEnumerator`1")
    local ICollection = iface("ICollection", "System.Collections.ICollection", { IEnumerable })
    local IReadOnlyCollection = iface("IReadOnlyCollection_1", "System.Collections.Generic.IReadOnlyCollection`1", { IEnumerableT })
    local ICollectionT = iface("ICollection_1", "System.Collections.Generic.ICollection`1", { IEnumerableT })
    local IReadOnlyList = iface("IReadOnlyList_1", "System.Collections.Generic.IReadOnlyList`1", { IReadOnlyCollection })
    iface("IList", "System.Collections.IList", { ICollection })
    iface("IList_1", "System.Collections.Generic.IList`1", { ICollectionT, IReadOnlyList })
    iface("ISet_1", "System.Collections.Generic.ISet`1", { ICollectionT })
    iface("IReadOnlySet_1", "System.Collections.Generic.IReadOnlySet`1", { IReadOnlyCollection })
    iface("IDictionary", "System.Collections.IDictionary", { ICollection })
    iface("IDictionary_2", "System.Collections.Generic.IDictionary`2", { ICollectionT })
    iface("IReadOnlyDictionary_2", "System.Collections.Generic.IReadOnlyDictionary`2", { IReadOnlyCollection })
    iface("IComparer_1", "System.Collections.Generic.IComparer`1")
    iface("IEqualityComparer_1", "System.Collections.Generic.IEqualityComparer`1")
    iface("IGrouping_2", "System.Linq.IGrouping`2", { IEnumerableT })
    iface("IOrderedEnumerable_1", "System.Linq.IOrderedEnumerable`1", { IEnumerableT })
    iface("ILookup_2", "System.Linq.ILookup`2", { IEnumerableT })
    iface("ISerializable", "System.Runtime.Serialization.ISerializable")
end
CS.IEnumerable_ = CS.IEnumerable
for _, n in ipairs({ "IComparable", "IEquatable", "IDisposable", "ICloneable", "IFormattable", "IEnumerator",
    "ICollection", "IReadOnlyCollection", "IReadOnlyList", "IList", "ISet", "IReadOnlySet", "IDictionary",
    "IReadOnlyDictionary", "IComparer", "IEqualityComparer", "IGrouping", "IOrderedEnumerable", "ILookup", }) do
    if rawget(CS, n) == nil then
        rawset(CS, n, rawget(CS, n .. "_1") or rawget(CS, n .. "_2"))
    end
end

local ValueType = CS.class("System.ValueType")
CS.setup(ValueType, Object, {}, { kind = "class", full = "System.ValueType" })
CS.ValueType = ValueType

local EXIT = setmetatable({}, { __tostring = function() return "exit" end })
CS.EXIT = EXIT
CS.NOMATCH = {}

local chunk_source, file_path, fn_names = nil, "Program.cs", {}
function CS.fnames(file, names)
    fn_names = names
    local info = debug.getinfo(2, "S")
    if info then
        chunk_source = info.source
        local src = info.source
        if sub(src, 1, 1) == "@" or sub(src, 1, 1) == "=" then src = sub(src, 2) end
        file_path = src
    else
        file_path = file
    end
end

local function capture(start)
    local frames = {}
    if not chunk_source then return frames end
    local pending
    for level = start, 250 do
        local info = debug.getinfo(level, "Sl")
        if not info then break end
        if info.source == chunk_source then
            local name = fn_names[info.linedefined]
            if name == "" then
                if not pending then pending = info.currentline end
            elseif name ~= nil then
                frames[#frames + 1] = { info.linedefined, pending or info.currentline }
                pending = nil
            end
        end
    end
    return frames
end
CS.capture = capture

local Exception = CS.class("System.Exception")
CS.Exception = Exception

local function frame_line(f)
    return "   at " .. fn_names[f[1]] .. " in " .. file_path .. ":line " .. f[2]
end

local function trace_lines(e)
    local frames = rawget(e, "_trace")
    if not frames then return nil end
    local n = #frames
    local keep = rawget(e, "_keep")
    if keep and keep < n then n = keep end
    local lines = {}
    for i = 1, n do lines[i] = frame_line(frames[i]) end
    return lines
end
CS.traceLines = trace_lines

local function class_name(o)
    local mt = getmetatable(o)
    return mt and mt.__name or "System.Object"
end
CS.className = class_name

function Exception.init(this)
    return this
end
function Exception.initMsg(this, msg)
    this._message = msg
    return this
end
function Exception.initMsgInner(this, msg, inner)
    this._message = msg
    this._inner = inner
    return this
end
function Exception.get_Message(this)
    local m = this._message
    if m == nil then
        local mt = getmetatable(this)
        local c = mt
        while c and c ~= Exception do
            local d = rawget(c, "__defmsg")
            if d then return d end
            c = c.__super
        end
        return "Exception of type '" .. class_name(this) .. "' was thrown."
    end
    return m
end
function Exception.get_InnerException(this) return this._inner end
function Exception.get_StackTrace(this)
    local lines = trace_lines(this)
    if not lines then return nil end
    return concat(lines, "\n")
end
function Exception.get_Source(this) return this._source or (rawget(this, "_trace") and "Program" or nil) end
function Exception.set_Source(this, v) this._source = v end
function Exception.get_HelpLink(this) return this._help end
function Exception.set_HelpLink(this, v) this._help = v end
function Exception.get_HResult(this) return this._hresult or -2146233088 end
function Exception.set_HResult(this, v) this._hresult = v end
function Exception.get_Data(this)
    local d = this._data
    if not d then
        d = CS.Dictionary.init(CS.alloc(CS.Dictionary, "System.Collections.ListDictionaryInternal"))
        this._data = d
    end
    return d
end
function Exception.GetBaseException(this)
    local e = this
    while e._inner ~= nil do e = e._inner end
    return e
end
function Exception.ToString(this)
    local s = class_name(this)
    local msg = this:get_Message()
    if msg ~= nil and msg ~= "" then s = s .. ": " .. msg end
    local inner = this._inner
    if inner ~= nil then
        s = s .. "\n ---> " .. CS.ToString(inner) .. "\n   --- End of inner exception stack trace ---"
    end
    local lines = trace_lines(this)
    if lines and #lines > 0 then s = s .. "\n" .. concat(lines, "\n") end
    return s
end
function Exception.GetType(this) return CS.GetType(this) end

CS.setup(Exception, Object, { CS.ISerializable }, { kind = "class", full = "System.Exception" })

local function exception(full, parent, defmsg)
    local c = CS.class(full)
    CS.setup(c, parent, {}, { kind = "class", full = full })
    if defmsg then rawset(c, "__defmsg", defmsg) end
    local _, simple = split_name(full)
    CS[simple] = c
    return c
end

local SystemException = exception("System.SystemException", Exception, "System error.")
exception("System.ApplicationException", Exception, "Error in the application.")
local ArgumentException = exception("System.ArgumentException", SystemException, "Value does not fall within the expected range.")
local ArgumentNullException = exception("System.ArgumentNullException", ArgumentException, "Value cannot be null.")
local AOORE = exception("System.ArgumentOutOfRangeException", ArgumentException, "Specified argument was out of the range of valid values.")
local IOE = exception("System.InvalidOperationException", SystemException, "Operation is not valid due to the current state of the object.")
local ODE = exception("System.ObjectDisposedException", IOE, "Cannot access a disposed object.")
exception("System.NotImplementedException", SystemException, "The method or operation is not implemented.")
exception("System.NotSupportedException", SystemException, "Specified method is not supported.")
exception("System.NullReferenceException", SystemException, "Object reference not set to an instance of an object.")
exception("System.IndexOutOfRangeException", SystemException, "Index was outside the bounds of the array.")
local Arith = exception("System.ArithmeticException", SystemException, "Overflow or underflow in the arithmetic operation.")
exception("System.DivideByZeroException", Arith, "Attempted to divide by zero.")
exception("System.OverflowException", Arith, "Arithmetic operation resulted in an overflow.")
exception("System.FormatException", SystemException, "One of the identified items was in an invalid format.")
exception("System.InvalidCastException", SystemException, "Specified cast is not valid.")
exception("System.TimeoutException", SystemException, "The operation has timed out.")
exception("System.StackOverflowException", SystemException, "Operation caused a stack overflow.")
local OCE = exception("System.OperationCanceledException", SystemException, "The operation was canceled.")
exception("System.Threading.Tasks.TaskCanceledException", OCE, "A task was canceled.")
exception("System.AggregateException", Exception, "One or more errors occurred.")
exception("System.OutOfMemoryException", SystemException, "Insufficient memory to continue the execution of the program.")
exception("System.RankException", SystemException, "Attempted to operate on an array with the incorrect number of dimensions.")
exception("System.ArrayTypeMismatchException", SystemException, "Attempted to access an element as a type incompatible with the array.")
exception("System.Collections.Generic.KeyNotFoundException", SystemException, "The given key was not present in the dictionary.")
exception("System.Runtime.CompilerServices.SwitchExpressionException", IOE, "Non-exhaustive switch expression failed to match its input.")
local IOEx = exception("System.IO.IOException", SystemException, "I/O error occurred.")
exception("System.IO.FileNotFoundException", IOEx, "Unable to find the specified file.")
exception("System.IO.DirectoryNotFoundException", IOEx, "Attempted to access a path that is not on the disk.")
exception("System.IO.EndOfStreamException", IOEx, "Attempted to read past the end of the stream.")
exception("CC.LuaException", Exception)

function ArgumentException.initMsgParam(this, msg, param)
    this._message = msg
    this._param = param
    return this
end
function ArgumentException.get_ParamName(this) return this._param end
function ArgumentException.get_Message(this)
    local m = Exception.get_Message(this)
    if this._param ~= nil and this._param ~= "" then m = m .. " (Parameter '" .. this._param .. "')" end
    return m
end
function ArgumentNullException.initParam(this, param)
    this._param = param
    return this
end
function ArgumentNullException.initParamMsg(this, param, msg)
    this._param = param
    this._message = msg
    return this
end
AOORE.initParam = ArgumentNullException.initParam
AOORE.initParamMsg = ArgumentNullException.initParamMsg
function AOORE.initParamValueMsg(this, param, value, msg)
    this._param = param
    this._message = msg
    this._value = value
    this._hasValue = true
    return this
end
function AOORE.get_Message(this)
    local m = ArgumentException.get_Message(this)
    if this._hasValue then m = m .. "\nActual value was " .. CS.str(this._value) .. "." end
    return m
end
function AOORE.get_ActualValue(this) return this._value end
function ODE.initMsg(this, name)
    this._objname = name
    return this
end
function ODE.get_Message(this)
    local m = Exception.get_Message(this)
    if this._objname ~= nil and this._objname ~= "" then m = m .. "\nObject name: '" .. this._objname .. "'." end
    return m
end
for _, c in ipairs({ ArgumentNullException, AOORE }) do
    if rawget(c, "get_Message") == Exception.get_Message then rawset(c, "get_Message", nil) end
end
rawset(ArgumentNullException, "get_Message", ArgumentException.get_Message)
rawset(ArgumentNullException, "get_ParamName", ArgumentException.get_ParamName)
rawset(AOORE, "get_ParamName", ArgumentException.get_ParamName)
rawset(AOORE, "initMsgParam", ArgumentException.initMsgParam)
rawset(ArgumentNullException, "initMsgParam", ArgumentException.initMsgParam)

local function new_ex(c, msg)
    local e = setmetatable({}, c)
    e._message = msg
    return e
end
CS.newEx = new_ex

local function throw(e, level)
    if e == nil then e = new_ex(CS.NullReferenceException) end
    if type(e) == "table" and rawget(e, "_trace") == nil then
        rawset(e, "_trace", capture(level or 3))
    end
    if type(e) == "table" then rawset(e, "_keep", nil) end
    error(e, 0)
end
CS.throwAt = throw
function CS.throw(e)
    if e == nil then e = new_ex(CS.NullReferenceException) end
    if type(e) == "table" then
        rawset(e, "_trace", capture(3))
        rawset(e, "_keep", nil)
    end
    error(e, 0)
end
function CS.rethrow(e)
    if type(e) == "table" then rawset(e, "_keep", nil) end
    error(e, 0)
end
local function fail(c, msg)
    local e = new_ex(c, msg)
    rawset(e, "_trace", capture(3))
    error(e, 0)
end
CS.fail = fail
function CS.npe() fail(CS.NullReferenceException) end

function CS.throwNew(name, value)
    local c = CS[name]
    local e = new_ex(c)
    if name == "SwitchExpressionException" then
        e._message = "Non-exhaustive switch expression failed to match its input.\nUnmatched value was " .. CS.str(value) .. "."
    end
    rawset(e, "_trace", capture(3))
    error(e, 0)
end

local function is_exception(e)
    if type(e) ~= "table" then return false end
    local mt = getmetatable(e)
    local isa = mt and rawget(mt, "__isa")
    return isa ~= nil and isa[Exception] == true
end
CS.isException = is_exception

local function uncatchable(e)
    if e == EXIT then return true end
    if type(e) ~= "string" then return false end
    return e == "Terminated" or find(e, "Terminated$") ~= nil or find(e, "Too long without yielding", 1, true) ~= nil
end
CS.uncatchable = uncatchable

local function convert_error(e)
    if is_exception(e) or uncatchable(e) or e == CS.NOMATCH then return e end
    local msg = type(e) == "string" and e or tostring(e)
    local stripped = msg:gsub("^[^:\n]*:%d+: ", "")
    local c
    if find(stripped, "nil value", 1, true) or find(stripped, "attempt to index", 1, true) and find(stripped, "nil", 1, true)
        or find(stripped, "attempt to compare nil", 1, true) or find(stripped, "with nil", 1, true)
        or find(stripped, "attempt to concatenate", 1, true) and find(stripped, "nil", 1, true)
        or find(stripped, "got nil", 1, true) or find(stripped, "attempt to get length of a nil", 1, true) then
        c = CS.NullReferenceException
        stripped = nil
    elseif find(stripped, "stack overflow", 1, true) then
        c = CS.StackOverflowException
        stripped = nil
    else
        c = CS.LuaException
    end
    local ex = setmetatable({}, c)
    ex._message = stripped
    rawset(ex, "_trace", capture(3))
    return ex
end
CS.convertError = convert_error

local function frames_from(level)
    return #capture(level + 1)
end

function CS.try(body, catcher, fin)
    local ok, c, v = xpcall(body, convert_error)
    if not ok and catcher and is_exception(c) then
        local ex = c
        local trace = rawget(ex, "_trace")
        if trace then rawset(ex, "_keep", #trace - frames_from(2) + 1) end
        ok, c, v = xpcall(catcher, convert_error, ex)
        if ok and c == CS.NOMATCH then
            rawset(ex, "_keep", nil)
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

local function dispose(res)
    if res == nil then return end
    local f = type(res) == "table" and res.Dispose
    if f then f(res) end
end

function CS.using(res, body)
    local ok, c, v = xpcall(body, convert_error)
    if ok then
        dispose(res)
    elseif c ~= EXIT then
        dispose(res)
    end
    if not ok then error(c, 0) end
    return c, v
end

local function w(x)
    if x >= -P31 and x < P31 then return x end
    return (x + P31) % P32 - P31
end
CS.w = w

function CS.imul(a, b)
    local r = a * b
    if r > -P53 and r < P53 then return w(r) end
    local bl = b % 65536
    local bh = (b - bl) / 65536
    return w((a * bh % 65536) * 65536 + a * bl)
end

local function div_zero() fail(CS.DivideByZeroException) end
local function overflow() fail(CS.OverflowException) end
CS.overflow = overflow

function CS.idiv(a, b)
    if b == 0 then div_zero() end
    if b == -1 and a == -P31 then overflow() end
    local q = a / b
    if q >= 0 then return floor(q) end
    return -floor(-q)
end

function CS.imod(a, b)
    if b == 0 then div_zero() end
    if b == -1 then
        if a == -P31 then overflow() end
        return 0
    end
    return fmod(a, b) + 0
end

local function signed(x)
    if x >= P31 then return x - P32 end
    return x
end
CS.signed = signed

function CS.band(a, b) return signed(band(a % P32, b % P32)) end
function CS.bor(a, b) return signed(bor(a % P32, b % P32)) end
function CS.bxor(a, b) return signed(bxor(a % P32, b % P32)) end
function CS.bnot(a) return signed(bnot(a % P32)) end
function CS.shl(a, n) return signed(lshift(a % P32, n % 32)) end
function CS.shr(a, n) return signed(arshift(a % P32, n % 32)) end
function CS.ushr(a, n) return signed(rshift(a % P32, n % 32)) end

function CS.iaddChecked(a, b)
    local r = a + b
    if r < -P31 or r >= P31 then overflow() end
    return r
end
function CS.isubChecked(a, b)
    local r = a - b
    if r < -P31 or r >= P31 then overflow() end
    return r
end
function CS.imulChecked(a, b)
    local r = a * b
    if r < -P31 or r >= P31 then overflow() end
    return r + 0
end

local function u32(x) return x % P32 end
CS.u32 = u32
function CS.umul(a, b)
    local r = a * b
    if r < P53 then return r % P32 end
    local bl = b % 65536
    local bh = (b - bl) / 65536
    return ((a * bh % 65536) * 65536 + a * bl) % P32
end
function CS.udiv(a, b)
    if b == 0 then div_zero() end
    return floor(a / b)
end
function CS.umod(a, b)
    if b == 0 then div_zero() end
    return a % b
end
function CS.uaddChecked(a, b)
    local r = a + b
    if r >= P32 then overflow() end
    return r
end
function CS.usubChecked(a, b)
    local r = a - b
    if r < 0 then overflow() end
    return r
end
function CS.umulChecked(a, b)
    local r = a * b
    if r >= P32 then overflow() end
    return r
end

function CS.i2s(x)
    x = x % 65536
    if x >= 32768 then return x - 65536 end
    return x
end
function CS.i2c(x) return x % 65536 end
function CS.i2b(x)
    x = x % 256
    if x >= 128 then return x - 256 end
    return x
end
function CS.i2ub(x) return x % 256 end

local function d2i(d)
    if d ~= d or d >= P31 or d <= -P31 - 1 then return -P31 end
    if d >= 0 then return floor(d) end
    return -floor(-d)
end
CS.d2i = d2i

local l_min = int64.MIN

local function d2l(d)
    if d ~= d or d >= 9223372036854775807 or d < -9223372036854775808 then return l_min end
    return int64.fromdouble(d)
end
CS.d2l = d2l

function CS.d2u(d)
    return int64.toint(d2l(d)) % P32
end
function CS.d2ul(d)
    if d < 9223372036854775808 then return d2l(d) end
    local v = d2l(d - 9223372036854775808)
    return int64.add(v, l_min)
end
function CS.i2ul(x) return x end
function CS.l2i(x) return int64.toint(x) end
function CS.l2u(x) return int64.toint(x) % P32 end
CS.l2d = int64.todouble
CS.ul2d = int64.utodouble

local i64_add, i64_sub, i64_mul, i64_div, i64_mod, i64_cmp = int64.add, int64.sub, int64.mul, int64.div, int64.mod, int64.cmp
function CS.ladd(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a + b
        if r > -P53 and r < P53 then return r end
    end
    return i64_add(a, b)
end
function CS.lsub(a, b)
    if type(a) == "number" and type(b) == "number" then
        local r = a - b
        if r > -P53 and r < P53 then return r end
    end
    return i64_sub(a, b)
end
CS.lmul = i64_mul
CS.lneg = int64.neg
CS.land = int64.band
CS.lor = int64.bor
CS.lxor = int64.bxor
CS.lnot = int64.bnot
CS.lshl = int64.shl
CS.lshr = int64.shr
CS.lushr = int64.ushr
CS.lconst = int64.make
CS.lcompare = i64_cmp
CS.ulcompare = int64.ucmp
function CS.leq(a, b) return a == b end
function CS.ldiv(a, b)
    if b == 0 then div_zero() end
    if b == -1 and a == l_min then overflow() end
    return i64_div(a, b)
end
function CS.lmod(a, b)
    if b == 0 then div_zero() end
    if b == -1 then
        if a == l_min then overflow() end
        return 0
    end
    return i64_mod(a, b)
end
function CS.uldiv(a, b)
    if b == 0 then div_zero() end
    return int64.udiv(a, b)
end
function CS.ulmod(a, b)
    if b == 0 then div_zero() end
    return int64.umod(a, b)
end
local l_max = int64.MAX
function CS.laddChecked(a, b)
    local r = i64_add(a, b)
    local na, nb, nr = i64_cmp(a, 0) < 0, i64_cmp(b, 0) < 0, i64_cmp(r, 0) < 0
    if na == nb and nr ~= na then overflow() end
    return r
end
function CS.lsubChecked(a, b)
    local r = i64_sub(a, b)
    local na, nb, nr = i64_cmp(a, 0) < 0, i64_cmp(b, 0) < 0, i64_cmp(r, 0) < 0
    if na ~= nb and nr ~= na then overflow() end
    return r
end
function CS.lmulChecked(a, b)
    local r = i64_mul(a, b)
    if a ~= 0 and (i64_div(r, a) ~= b or (a == -1 and b == l_min) or (b == -1 and a == l_min)) then overflow() end
    return r
end
function CS.uladdChecked(a, b)
    local r = i64_add(a, b)
    if int64.ucmp(r, a) < 0 then overflow() end
    return r
end
function CS.ulsubChecked(a, b)
    if int64.ucmp(a, b) < 0 then overflow() end
    return i64_sub(a, b)
end
function CS.ulmulChecked(a, b)
    local r = i64_mul(a, b)
    if a ~= 0 and int64.udiv(r, a) ~= b then overflow() end
    return r
end
CS.int64.MAX = l_max
CS.int64.MIN = l_min

local ranges = {
    int = { -P31, P31 - 1 }, uint = { 0, P32 - 1 }, short = { -32768, 32767 }, ushort = { 0, 65535 },
    char = { 0, 65535 }, byte = { 0, 255 }, sbyte = { -128, 127 },
}
function CS.checkedCast(v, prim)
    if type(v) == "table" and getmetatable(v) == CS.Decimal then v = CS.Decimal.todouble(v) end
    if type(v) == "table" then v = int64.todouble(v) end
    if prim == "long" then
        if v ~= v or v >= 9223372036854775808 or v < -9223372036854775808 then overflow() end
        return int64.fromdouble(v)
    elseif prim == "ulong" then
        if v ~= v or v >= 18446744073709551616 or v <= -1 then overflow() end
        return int64.fromudouble(v)
    end
    local r = ranges[prim]
    if not r then return v end
    if v ~= v then overflow() end
    local t = v >= 0 and floor(v) or -floor(-v)
    if t < r[1] or t > r[2] then overflow() end
    return t
end

function CS.dmod(a, b)
    if b ~= b or a ~= a or a == huge or a == -huge then return 0 / 0 end
    if b == huge or b == -huge then return a end
    return fmod(a, b)
end
CS.fround = numfmt.fround

function CS.icompare(a, b)
    if a < b then return -1 elseif a > b then return 1 end
    return 0
end
function CS.dcompare(a, b)
    if a < b then return -1 elseif a > b then return 1 elseif a == b then return 0 end
    if a ~= a then return b ~= b and 0 or -1 end
    return 1
end
function CS.deq(a, b) return a == b or (a ~= a and b ~= b) end
function CS.imin(a, b) return a < b and a or b end
function CS.imax(a, b) return a > b and a or b end
function CS.lmin(a, b) return i64_cmp(a, b) <= 0 and a or b end
function CS.lmax(a, b) return i64_cmp(a, b) >= 0 and a or b end
function CS.dmin(a, b)
    if a ~= a then return a end
    if b ~= b then return b end
    if a == 0 and b == 0 then return (1 / a < 0) and a or b end
    return a < b and a or b
end
function CS.dmax(a, b)
    if a ~= a then return a end
    if b ~= b then return b end
    if a == 0 and b == 0 then return (1 / a > 0) and a or b end
    return a > b and a or b
end

function CS.itostr(i) return format("%d", i) end
CS.ltostr = int64.tostring
CS.ultostr = int64.tounsigned

local INF = "\226\136\158"
CS.INF = INF

local function shortest(d, single)
    if d ~= d then return "NaN" end
    if d == huge then return INF end
    if d == -huge then return "-" .. INF end
    if d == 0 then return (1 / d < 0) and "-0" or "0" end
    local neg = d < 0
    if neg then d = -d end
    local digits, exp = numfmt.shortest(d, single)
    local nd = #digits
    local scale = exp + 1
    local s
    if scale > (single and 9 or 17) or scale < -3 then
        s = sub(digits, 1, 1)
        if nd > 1 then s = s .. "." .. sub(digits, 2) end
        local x = scale - 1
        s = s .. (x < 0 and "E-" or "E+") .. format("%02d", abs(x))
    elseif scale <= 0 then
        s = "0." .. rep("0", -scale) .. digits
    elseif scale >= nd then
        s = digits .. rep("0", scale - nd)
    else
        s = sub(digits, 1, scale) .. "." .. sub(digits, scale + 1)
    end
    if neg then s = "-" .. s end
    return s
end
CS.shortest = shortest

function CS.dtostr(d)
    if d == floor(d) and d > -1e15 and d < 1e15 and (d ~= 0 or 1 / d > 0) then return format("%d", d) end
    return shortest(d, false)
end
function CS.ftostr(d)
    if d == floor(d) and d > -1e7 and d < 1e7 and (d ~= 0 or 1 / d > 0) then return format("%d", d) end
    return shortest(d, true)
end

local chr_cache = {}
for i = 0, 127 do chr_cache[i] = char(i) end
local function chr(c)
    local s = chr_cache[c]
    if s then return s end
    if c < 2048 then
        s = char(192 + floor(c / 64), 128 + c % 64)
    else
        s = char(224 + floor(c / 4096), 128 + floor(c / 64) % 64, 128 + c % 64)
    end
    chr_cache[c] = s
    return s
end
CS.chr = chr

local box_types = {
    c = { "System.Char", "char" }, f = { "System.Single", "float" }, d = { "System.Double", "double" },
    l = { "System.Int64", "long" }, U = { "System.UInt64", "ulong" }, u = { "System.UInt32", "uint" },
    s = { "System.Int16", "short" }, B = { "System.Byte", "byte" }, b = { "System.SByte", "sbyte" },
    S = { "System.UInt16", "ushort" },
}
local Box = {}
local box_tag = {}
for tag, info in pairs(box_types) do
    local mt = { __name = info[1], __boxtag = tag, __prim = info[2] }
    mt.__index = mt
    mt.__tostring = function(self) return CS.str(self) end
    mt.__eq = function(a, b) return a.v == b.v end
    Box[tag] = mt
    box_tag[info[2]] = tag
end
CS.Box = Box

function CS.box(v, tag)
    if v == nil then return nil end
    return setmetatable({ v = v }, Box[tag])
end

local function prim_name(o)
    local t = type(o)
    if t == "number" then return "int" end
    if t == "boolean" then return "bool" end
    if t == "string" then return "string" end
    if t == "table" then
        local mt = getmetatable(o)
        if mt then
            if mt.__prim then return mt.__prim end
            if mt == CS.Decimal then return "decimal" end
        end
    end
    return nil
end

local clr_prim = {
    int = "System.Int32", long = "System.Int64", double = "System.Double", float = "System.Single",
    bool = "System.Boolean", char = "System.Char", decimal = "System.Decimal", short = "System.Int16",
    byte = "System.Byte", sbyte = "System.SByte", uint = "System.UInt32", ulong = "System.UInt64",
    ushort = "System.UInt16", string = "System.String",
}
CS.clrPrim = clr_prim

local function type_name(o)
    local p = prim_name(o)
    if p then return clr_prim[p] end
    if type(o) == "function" then return "System.Delegate" end
    if type(o) == "table" then
        local mt = getmetatable(o)
        if mt and mt.__arr then return mt.__arr end
        local t = rawget(o, "_t")
        if t and mt and mt.__usesClr then return t end
        return mt and mt.__name or "System.Object"
    end
    return "System.Object"
end
CS.typeName = type_name

local function cast_fail(o, target)
    fail(CS.InvalidCastException, "Unable to cast object of type '" .. type_name(o) .. "' to type '" .. target .. "'.")
end
CS.castFail = cast_fail

function CS.unbox(o, prim)
    if o == nil then fail(CS.NullReferenceException) end
    local t = type(o)
    if prim == "int" then
        if t == "number" then return o end
    elseif prim == "bool" then
        if t == "boolean" then return o end
    elseif prim == "decimal" then
        if t == "table" and getmetatable(o) == CS.Decimal then return o end
    elseif t == "table" then
        local mt = getmetatable(o)
        if mt and mt.__prim == prim then return o.v end
        if mt and mt.__enumbox and prim == "int" then return o.v end
    end
    if t == "table" and getmetatable(o) and getmetatable(o).__enumbox and prim == "int" then return o.v end
    cast_fail(o, clr_prim[prim] or prim)
end

local enum_boxes = setmetatable({}, { __mode = "k" })
local function enum_box_mt(c)
    local mt = enum_boxes[c]
    if not mt then
        mt = { __name = c.__name, __enumbox = c, __eq = function(a, b) return a.v == b.v end }
        mt.__index = mt
        mt.__tostring = function(self) return CS.enumName(c, self.v) end
        enum_boxes[c] = mt
    end
    return mt
end
function CS.boxEnum(v, c)
    if v == nil then return nil end
    return setmetatable({ v = v }, enum_box_mt(c))
end
function CS.unboxEnum(o)
    if o == nil then fail(CS.NullReferenceException) end
    if type(o) == "number" then return o end
    if type(o) == "table" then
        local mt = getmetatable(o)
        if mt and (mt.__enumbox or mt.__prim) then return o.v end
    end
    cast_fail(o, "System.Enum")
end

function CS.enumName(c, v)
    if v == nil then return "" end
    if c.__ci == false and c.__clinit then c.__clinit() end
    local names, values = c.__names, c.__values
    if not names then return CS.str(v) end
    for i = 1, #values do
        if values[i] == v then return names[i] end
    end
    if c.__flags and type(v) == "number" and v > 0 then
        local parts, rest = {}, v
        for i = #values, 1, -1 do
            local f = values[i]
            if f ~= 0 and band(rest, f) == f then
                parts[#parts + 1] = i
                rest = rest - f
            end
        end
        if rest == 0 then
            local out = {}
            for i = #parts, 1, -1 do out[#out + 1] = names[parts[i]] end
            return concat(out, ", ")
        end
    end
    return CS.str(v)
end

local function lib_enum(key, full, names, values, flags)
    local c = CS.class(full)
    if not values then
        values = {}
        for i = 1, #names do values[i] = i - 1 end
    end
    CS.setup(c, nil, {}, { kind = "enum", full = full, enum = names, values = values, flags = flags })
    rawset(CS, key, c)
end
lib_enum("DayOfWeek", "System.DayOfWeek", { "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday" })
lib_enum("StringComparison", "System.StringComparison", { "CurrentCulture", "CurrentCultureIgnoreCase", "InvariantCulture",
    "InvariantCultureIgnoreCase", "Ordinal", "OrdinalIgnoreCase", })
lib_enum("StringSplitOptions", "System.StringSplitOptions", { "None", "RemoveEmptyEntries", "TrimEntries" }, { 0, 1, 2 }, true)
lib_enum("MidpointRounding", "System.MidpointRounding", { "ToEven", "AwayFromZero", "ToZero", "ToNegativeInfinity", "ToPositiveInfinity" })
lib_enum("ConsoleColor", "System.ConsoleColor", { "Black", "DarkBlue", "DarkGreen", "DarkCyan", "DarkRed", "DarkMagenta",
    "DarkYellow", "Gray", "DarkGray", "Blue", "Green", "Cyan", "Red", "Magenta", "Yellow", "White", })
do
    local names, values = { "Backspace", "Tab", "Enter", "Escape", "Spacebar", "LeftArrow", "UpArrow", "RightArrow", "DownArrow" },
        { 8, 9, 13, 27, 32, 37, 38, 39, 40 }
    for c = 65, 90 do
        names[#names + 1] = char(c)
        values[#values + 1] = c
    end
    lib_enum("ConsoleKey", "System.ConsoleKey", names, values)
end
lib_enum("RegexOptions", "System.Text.RegularExpressions.RegexOptions", { "None", "IgnoreCase", "Multiline",
    "ExplicitCapture", "Compiled", "Singleline", "IgnorePatternWhitespace", "RightToLeft", "ECMAScript", "CultureInvariant", },
    { 0, 1, 2, 4, 8, 16, 32, 64, 256, 512 }, true)
lib_enum("NumberStyles", "System.Globalization.NumberStyles", { "None", "Integer", "HexNumber", "Number", "Float", "Any",
    "AllowHexSpecifier", }, { 0, 7, 515, 111, 167, 511, 512 }, true)

local function isa(o, c)
    if o == nil then return false end
    local t = type(o)
    if t == "table" then
        local mt = getmetatable(o)
        if mt then
            local set = rawget(mt, "__isa")
            if set then return set[c] == true end
            if mt.__arr then return c == CS.Array or c == Object or c == CS.IEnumerable or c == CS.IEnumerable_1
                or c == CS.ICollection or c == CS.IList or c == CS.IList_1 or c == CS.ICollection_1
                or c == CS.IReadOnlyList_1 or c == CS.IReadOnlyCollection_1 or c == CS.ICloneable end
            if mt.__prim or mt.__enumbox then
                return c == Object or c == ValueType or c == CS.IComparable or c == CS.IComparable_1
                    or c == CS.IFormattable or c == CS.IEquatable_1 or (mt.__enumbox and c == CS.Enum)
            end
        end
        return c == Object
    end
    if t == "string" then
        return c == Object or c == CS.IComparable or c == CS.IComparable_1 or c == CS.IEnumerable or c == CS.IEnumerable_1
            or c == CS.IEquatable_1 or c == CS.ICloneable
    end
    if t == "number" or t == "boolean" then
        return c == Object or c == ValueType or c == CS.IComparable or c == CS.IComparable_1 or c == CS.IEquatable_1
            or c == CS.IFormattable
    end
    if t == "function" then return c == Object end
    return false
end
CS.isa = isa

function CS.isPrim(o, prim)
    if o == nil then return false end
    local t = type(o)
    if prim == "int" then return t == "number" end
    if prim == "bool" then return t == "boolean" end
    if prim == "decimal" then return t == "table" and getmetatable(o) == CS.Decimal end
    if t == "table" then
        local mt = getmetatable(o)
        return mt ~= nil and mt.__prim == prim
    end
    return false
end

function CS.isEnum(o, c)
    if type(o) ~= "table" then return false end
    local mt = getmetatable(o)
    return mt ~= nil and mt.__enumbox == c
end

function CS.isArray(o)
    if type(o) ~= "table" then return false end
    local mt = getmetatable(o)
    return mt ~= nil and mt.__arr ~= nil
end

function CS.cast(o, c)
    if o == nil or isa(o, c) then return o end
    cast_fail(o, c.__name)
end
function CS.castString(o)
    if o == nil or type(o) == "string" then return o end
    cast_fail(o, "System.String")
end
function CS.castArray(o)
    if o == nil or CS.isArray(o) then return o end
    cast_fail(o, "System.Array")
end

local function unboxed(o)
    if type(o) == "table" then
        local mt = getmetatable(o)
        if mt and (mt.__prim or mt.__enumbox) then return o.v end
    end
    return o
end
CS.unboxed = unboxed

function CS.matchConst(v, c, kind)
    if v == nil then return c == nil end
    local t = type(c)
    if t == "string" or t == "boolean" then return v == c end
    local p = prim_name(v)
    local want = kind == "" and "int" or (kind == "c" and "char" or kind == "f" and "float" or kind == "d" and "double"
        or kind == "m" and "decimal" or kind == "U" and "ulong" or "int")
    if type(kind) == "string" and sub(kind, 1, 2) == "e:" then
        return type(v) == "table" and getmetatable(v) and getmetatable(v).__enumbox ~= nil and v.v == c
    end
    if p ~= want then return false end
    if want == "decimal" then return CS.Decimal.Equals(v, c) end
    return unboxed(v) == c
end

function CS.matchRel(v, op, c)
    if v == nil then return false end
    local x = unboxed(v)
    if type(x) ~= "number" or type(c) ~= "number" then return false end
    if op == "<" then return x < c elseif op == ">" then return x > c elseif op == "<=" then return x <= c end
    return x >= c
end

local str

function CS.ToString(o)
    if o == nil then CS.npe() end
    return str(o)
end

str = function(o)
    local t = type(o)
    if t == "string" then return o end
    if t == "number" then
        if o == floor(o) and o > -P53 and o < P53 and (o ~= 0 or 1 / o > 0) then return format("%d", o) end
        return shortest(o, false)
    end
    if t == "boolean" then return o and "True" or "False" end
    if o == nil then return "" end
    if t == "table" then
        local mt = getmetatable(o)
        if mt == nil then return "System.Object" end
        local tag = mt.__boxtag
        if tag then
            local v = o.v
            if tag == "c" then return chr(v) end
            if tag == "f" then return CS.ftostr(v) end
            if tag == "d" then return CS.dtostr(v) end
            if tag == "U" then return int64.tounsigned(v) end
            if tag == "l" then return int64.tostring(v) end
            return format("%d", v)
        end
        if mt.__enumbox then return CS.enumName(mt.__enumbox, o.v) end
        local f = o.ToString
        if f then return f(o) end
        if mt.__name == "int64" then return int64.tostring(o) end
        if mt.__arr then return mt.__arr end
        return mt.__name or "System.Object"
    end
    if t == "function" then return "System.Action" end
    return tostring(o)
end
CS.str = str

function Object.ToString(this)
    local t = rawget(this, "_t")
    if t then return t end
    return getmetatable(this).__name
end

local function equals(a, b)
    if a == nil then CS.npe() end
    local t = type(a)
    if t ~= "table" then
        if t == "number" then
            if type(b) ~= "number" then return false end
            return a == b or (a ~= a and b ~= b)
        end
        return a == b
    end
    local mt = getmetatable(a)
    if mt and (mt.__boxtag or mt.__enumbox) then
        return type(b) == "table" and getmetatable(b) == mt and (a.v == b.v or (a.v ~= a.v and b.v ~= b.v))
    end
    local f = a.Equals
    if f then return f(a, b) end
    if mt and mt.__name == "int64" then return a == b end
    return rawequal(a, b)
end
CS.Equals = equals

function CS.Equals2(a, b)
    if rawequal(a, b) then return true end
    if a == nil or b == nil then return false end
    return equals(a, b)
end

function Object.Equals(this, other) return rawequal(this, other) end

local idhash = setmetatable({}, { __mode = "k" })
local hseed = 0x2d8f1a37
local function next_hash()
    hseed = bxor(hseed, lshift(hseed % 524288, 13))
    hseed = bxor(hseed, rshift(hseed, 17))
    hseed = bxor(hseed, lshift(hseed % 134217728, 5))
    return band(hseed, 0x7fffffff)
end
function CS.identityHash(o)
    local h = idhash[o]
    if not h then
        h = next_hash()
        idhash[o] = h
    end
    return h
end
function Object.GetHashCode(this) return CS.identityHash(this) end

function CS.GetHashCode(o)
    if o == nil then CS.npe() end
    return CS.hash(o)
end

function CS.MemberwiseClone(o)
    local c = {}
    for k, v in pairs(o) do c[k] = v end
    return setmetatable(c, getmetatable(o))
end

local function copy(v)
    if type(v) ~= "table" then return v end
    local mt = getmetatable(v)
    if not mt or not mt.__byvalue then return v end
    local c = {}
    for k, x in pairs(v) do
        if type(x) == "table" then
            local xm = getmetatable(x)
            if xm and xm.__byvalue then x = copy(x) end
        end
        c[k] = x
    end
    return setmetatable(c, mt)
end
CS.copy = copy

function CS.clone(v)
    if v == nil then CS.npe() end
    local mt = getmetatable(v)
    if mt and mt.__byvalue then return copy(v) end
    local c = {}
    for k, x in pairs(v) do c[k] = x end
    return setmetatable(c, mt)
end

function ValueType.Equals(a, b)
    if type(b) ~= "table" or getmetatable(b) ~= getmetatable(a) then return false end
    for k, v in pairs(a) do
        local x = rawget(b, k)
        if not CS.Equals2(v, x) then return false end
    end
    for k in pairs(b) do
        if rawget(a, k) == nil and rawget(b, k) ~= nil then return false end
    end
    return true
end
function ValueType.GetHashCode(a)
    local h = 0
    local fields = getmetatable(a).__fields
    local keys = {}
    for k in pairs(fields or a) do keys[#keys + 1] = k end
    table.sort(keys)
    for _, k in ipairs(keys) do
        local v = rawget(a, k)
        if v ~= nil then h = bxor(h * 31 % P32, CS.hash(v) % P32) end
    end
    return signed(h % P32)
end
function ValueType.ToString(a) return getmetatable(a).__name end

local function member_string(v, kind)
    if v == nil then return "" end
    if kind == "c" then return chr(v) end
    if kind == "f" then return CS.ftostr(v) end
    if kind == "d" then return CS.dtostr(v) end
    if kind == "U" then return int64.tounsigned(v) end
    if type(kind) == "table" then return CS.enumName(kind, v) end
    if type(v) == "string" then return v end
    return str(v)
end
CS.memberString = member_string

function CS.record(c, names, kinds, positional, displays)
    c.__recnames = names
    c.__kinds = kinds
    local function read(self, n)
        if sub(n, 1, 4) == "get:" then return self[sub(n, 5)](self) end
        return self[n]
    end
    if positional and #positional > 0 and rawget(c, "Deconstruct") == nil then
        rawset(c, "Deconstruct", function(self, ...)
            local outs = { ... }
            local vals = {}
            for i, n in ipairs(positional) do
                vals[i] = self[n]
                if outs[i] then outs[i].v = vals[i] end
            end
            return table.unpack(vals, 1, #positional)
        end)
    end
    local function members(self)
        local parts = {}
        for i, n in ipairs(names) do
            local k = kinds[i]
            local v = read(self, n)
            local s = member_string(v, k)
            local display = displays and displays[i] or n:gsub("^__p_", "")
            parts[#parts + 1] = display .. " = " .. s
        end
        return concat(parts, ", ")
    end
    if rawget(c, "PrintMembers") == nil then
        rawset(c, "PrintMembers", function(self, sb)
            sb:append(members(self))
            return #names > 0
        end)
    end
    if rawget(c, "ToString") == nil then
        rawset(c, "ToString", function(self)
            local mt = getmetatable(self)
            local body = members(self)
            if body == "" then return mt.__simple .. " { }" end
            return mt.__simple .. " { " .. body .. " }"
        end)
    end
    if rawget(c, "Equals") == nil then
        rawset(c, "Equals", function(self, other)
            if rawequal(self, other) then return true end
            if other == nil or getmetatable(other) ~= getmetatable(self) then return false end
            for _, n in ipairs(names) do
                if sub(n, 1, 4) ~= "get:" and not CS.Equals2(self[n], other[n]) then return false end
            end
            return true
        end)
    end
    if rawget(c, "GetHashCode") == nil then
        rawset(c, "GetHashCode", function(self)
            local h = 0
            for _, n in ipairs(names) do
                if sub(n, 1, 4) ~= "get:" then
                    local v = self[n]
                    h = bxor(h * 31 % P32, (v == nil and 0 or CS.hash(v)) % P32)
                end
            end
            return signed(h)
        end)
    end
end

function CS.recordEq(a, b)
    if rawequal(a, b) then return true end
    if a == nil or b == nil then return false end
    return a:Equals(b)
end

local Anon = CS.class("<>f__AnonymousType")
CS.setup(Anon, Object, {}, { kind = "class", full = "<>f__AnonymousType" })
CS.Anon = Anon
function Anon.ToString(self)
    local parts = {}
    for i, n in ipairs(self.__n) do parts[i] = self.__d[i] .. " = " .. member_string(self[n], self.__k[i]) end
    if #parts == 0 then return "{ }" end
    return "{ " .. concat(parts, ", ") .. " }"
end
function Anon.Equals(self, other)
    if type(other) ~= "table" or getmetatable(other) ~= Anon or #other.__n ~= #self.__n then return false end
    for i, n in ipairs(self.__n) do
        if other.__n[i] ~= n or not CS.Equals2(self[n], other[n]) then return false end
    end
    return true
end
function Anon.GetHashCode(self)
    local h = 0
    for _, n in ipairs(self.__n) do
        local v = self[n]
        h = bxor(h * 31 % P32, (v == nil and 0 or CS.hash(v)) % P32)
    end
    return signed(h)
end
Anon.__eqcustom = true
function CS.anon(fields, names, display, kinds)
    fields.__n, fields.__d, fields.__k = names, display, kinds
    return setmetatable(fields, Anon)
end

local ValueTuple = CS.class("System.ValueTuple")
CS.ValueTuple = ValueTuple
CS.setup(ValueTuple, ValueType, { CS.IComparable }, { kind = "struct", full = "System.ValueTuple", struct = true })
ValueTuple.__eqcustom = true
ValueTuple.__byvalue = true

function CS.tuple(...)
    return setmetatable({ n = select("#", ...), ... }, ValueTuple)
end
function CS.tupleK(kinds, ...)
    return setmetatable({ n = select("#", ...), k = kinds, ... }, ValueTuple)
end
function ValueTuple.ToString(t)
    local parts = {}
    local kinds = rawget(t, "k")
    for i = 1, t.n do parts[i] = member_string(t[i], kinds and kinds[i] or "") end
    return "(" .. concat(parts, ", ") .. ")"
end
function ValueTuple.Equals(a, b)
    if type(b) ~= "table" or getmetatable(b) ~= ValueTuple or a.n ~= b.n then return false end
    for i = 1, a.n do
        if not CS.Equals2(a[i], b[i]) then return false end
    end
    return true
end
function ValueTuple.GetHashCode(t)
    local h = 0
    for i = 1, t.n do
        local v = t[i]
        h = bxor(h * 31 % P32, (v == nil and 0 or CS.hash(v)) % P32)
    end
    return signed(h)
end
function ValueTuple.CompareTo(a, b)
    for i = 1, a.n do
        local c = CS.compare(a[i], b[i])
        if c ~= 0 then return c end
    end
    return 0
end
ValueTuple.__index = ValueTuple

function CS.nullableValue(v)
    if v == nil then fail(CS.InvalidOperationException, "Nullable object must have a value.") end
    return v
end
function CS.nullableOr(v, d)
    if v == nil then return d end
    return v
end
function CS.mapNullable(v, f)
    if v == nil then return nil end
    return f(v)
end
function CS.leqN(a, b) return a == b end

local Multicast = { __name = "System.MulticastDelegate" }
Multicast.__index = Multicast
Multicast.__call = function(self, ...)
    local n = #self
    for i = 1, n - 1 do self[i](...) end
    return self[n](...)
end
CS.Multicast = Multicast

local function targets(d, out)
    if d == nil then return end
    if type(d) == "table" and getmetatable(d) == Multicast then
        for i = 1, #d do out[#out + 1] = d[i] end
    else
        out[#out + 1] = d
    end
end

function CS.invocationList(d)
    if d == nil then CS.npe() end
    local list = {}
    targets(d, list)
    local arr = { n = #list }
    for i = 1, #list do arr[i - 1] = list[i] end
    return CS.arr(arr, arr.n, "System.Delegate[]")
end

function CS.delegateCombine(a, b)
    if a == nil then return b end
    if b == nil then return a end
    local list = {}
    targets(a, list)
    targets(b, list)
    return setmetatable(list, Multicast)
end

function CS.delegateRemove(a, b)
    if a == nil then return nil end
    if b == nil then return a end
    local list, rem = {}, {}
    targets(a, list)
    targets(b, rem)
    for i = #list - #rem + 1, 1, -1 do
        local match = true
        for j = 1, #rem do
            if list[i + j - 1] ~= rem[j] then
                match = false
                break
            end
        end
        if match then
            for _ = 1, #rem do table.remove(list, i) end
            if #list == 0 then return nil end
            if #list == 1 then return list[1] end
            return setmetatable(list, Multicast)
        end
    end
    return a
end

function CS.callDelegate(f, ...)
    if f == nil then CS.npe() end
    return f(...)
end

local array_mts = {}
local Array_base
local function array_mt(name)
    local mt = array_mts[name]
    if not mt then
        mt = { __arr = name, __name = name }
        mt.__index = function(_, k)
            if Array_base == nil then Array_base = CS.ArrayMethods end
            return Array_base[k]
        end
        mt.__tostring = function() return name end
        array_mts[name] = mt
    end
    return mt
end
CS.arrayMt = array_mt

function CS.arr(t, n, name)
    t.n = n
    return setmetatable(t, array_mt(name or "System.Object[]"))
end

local function fill(t, n, v, make)
    for s = 0, n - 1, 65536 do
        local e = s + 65535
        if e > n - 1 then e = n - 1 end
        if make then
            for i = s, e do t[i] = make() end
        else
            for i = s, e do t[i] = v end
        end
        if e < n - 1 then CS.breathe() end
    end
end

function CS.newArray(n, default, name)
    if n < 0 then fail(CS.OverflowException) end
    local t = { n = n }
    if default ~= nil then fill(t, n, default) end
    return setmetatable(t, array_mt(name or "System.Object[]"))
end

function CS.newStructArray(n, c)
    if n < 0 then fail(CS.OverflowException) end
    local t = { n = n }
    fill(t, n, nil, c.__default)
    return setmetatable(t, array_mt(c.__name .. "[]"))
end

local function oob() fail(CS.IndexOutOfRangeException) end
CS.oob = oob

function CS.aget(a, i)
    if a == nil then CS.npe() end
    if type(i) == "table" then i = i:GetOffset(a.n) end
    if i < 0 or i >= a.n then oob() end
    return a[i]
end
function CS.aset(a, i, v)
    if a == nil then CS.npe() end
    if type(i) == "table" then i = i:GetOffset(a.n) end
    if i < 0 or i >= a.n then oob() end
    a[i] = v
end

local function md_index(a, ...)
    local dims = a.dims
    local idx = 0
    for k = 1, select("#", ...) do
        local i = select(k, ...)
        local d = dims[k]
        if i < 0 or i >= d then oob() end
        idx = idx * d + i
    end
    return idx
end
function CS.newMd(default, ...)
    local dims = { ... }
    local total = 1
    for _, d in ipairs(dims) do
        if d < 0 then fail(CS.OverflowException) end
        total = total * d
    end
    local t = { n = total, dims = dims }
    if default ~= nil then
        local mt = type(default) == "table" and getmetatable(default)
        for i = 0, total - 1 do t[i] = (mt and mt.__byvalue) and copy(default) or default end
    end
    return setmetatable(t, array_mt("System.Object[" .. rep(",", #dims - 1) .. "]"))
end
function CS.mdGet(a, ...)
    if a == nil then CS.npe() end
    return a[md_index(a, ...)]
end
function CS.mdSet(a, v, ...)
    if a == nil then CS.npe() end
    a[md_index(a, ...)] = v
end
function CS.mdFromRows(rank, rows)
    local dims = { #rows }
    local flat = {}
    local function walk(r, depth)
        if depth == rank then
            flat[#flat + 1] = r
            return
        end
        if dims[depth + 1] == nil then dims[depth + 1] = r.dims and r.dims[1] or r.n end
        if r.dims then
            for i = 0, r.n - 1 do flat[#flat + 1] = r[i] end
        else
            for i = 0, r.n - 1 do walk(r[i], depth + 1) end
        end
    end
    if rank == 2 then
        dims[2] = #rows > 0 and rows[1].n or 0
        for _, r in ipairs(rows) do for i = 0, r.n - 1 do flat[#flat + 1] = r[i] end end
    else
        for _, r in ipairs(rows) do walk(r, 1) end
    end
    local t = { n = #flat, dims = dims }
    for i = 1, #flat do t[i - 1] = flat[i] end
    return setmetatable(t, array_mt("System.Object[" .. rep(",", rank - 1) .. "]"))
end

function CS.collection(kind, name, parts)
    local items = {}
    for _, p in ipairs(parts) do
        if p.spread ~= nil then
            for _, v in CS.iter(p.spread) do items[#items + 1] = v end
        else
            items[#items + 1] = p.v
        end
    end
    if kind == "array" then
        local t = { n = #items }
        for i = 1, #items do t[i - 1] = items[i] end
        return setmetatable(t, array_mt(name))
    end
    local c = kind == "set" and CS.HashSet or CS.List
    local o = c.init(CS.alloc(c, name))
    for _, v in ipairs(items) do
        if kind == "set" then o:AddSet(v) else o:Add(v) end
    end
    return o
end

local Index = { __name = "System.Index" }
Index.__index = Index
CS.IndexMt = Index
function Index.GetOffset(self, n)
    if self.e then return n - self.v end
    return self.v
end
function Index.ToString(self) return (self.e and "^" or "") .. format("%d", self.v) end
function Index.get_Value(self) return self.v end
function Index.get_IsFromEnd(self) return self.e end
function CS.fromEnd(i) return setmetatable({ v = i, e = true }, Index) end

local RangeMt = { __name = "System.Range" }
RangeMt.__index = RangeMt
function RangeMt.bounds(self, n)
    local a, b = self.a, self.b
    local s = a == nil and 0 or (type(a) == "table" and a:GetOffset(n) or a)
    local e = b == nil and n or (type(b) == "table" and b:GetOffset(n) or b)
    if s < 0 or e > n or s > e then fail(CS.ArgumentOutOfRangeException, nil) end
    return s, e
end
function RangeMt.ToString(self)
    local function one(x)
        if x == nil then return "0" end
        if type(x) == "table" then return x:ToString() end
        return format("%d", x)
    end
    return one(self.a) .. ".." .. (self.b == nil and "^0" or one(self.b))
end
function CS.range(a, b) return setmetatable({ a = a, b = b }, RangeMt) end
CS.RangeMt = RangeMt
function RangeMt.get_Start(self) return self.a == nil and CS.IndexMt.init(setmetatable({}, Index), 0, false) or self.a end
function RangeMt.get_End(self) return self.b == nil and CS.fromEnd(0) or self.b end

function CS.len(v)
    if type(v) == "string" then return #v end
    local n = rawget(v, "n")
    if n then return n end
    return CS.count(v)
end
function CS.at(v, i)
    if type(v) == "string" then return byte(v, i + 1) end
    if rawget(v, "n") and getmetatable(v) and getmetatable(v).__arr then return v[i] end
    return CS.listGet(v, i)
end
function CS.slice(v, a, b)
    if type(v) == "string" then return sub(v, a + 1, b) end
    local mt = getmetatable(v)
    local t = { n = b - a }
    for i = a, b - 1 do t[i - a] = CS.at(v, i) end
    if mt and mt.__arr then return setmetatable(t, mt) end
    local l = CS.List.init(CS.alloc(CS.List, rawget(v, "_t")))
    for i = 0, t.n - 1 do l:Add(t[i]) end
    return l
end

function CS.alloc(c, name)
    return setmetatable({ _t = name }, c)
end

function CS.withTypes(obj, factories)
    for k, f in pairs(factories) do obj[k] = f end
    return obj
end

function CS.defaultOf(c)
    local d = c.__default
    if d then return d() end
    return nil
end

local ITER = {}

function CS.iter(it)
    if it == nil then CS.npe() end
    local t = type(it)
    if t == "string" then
        local i = 0
        local n = #it
        return function()
            i = i + 1
            if i > n then return nil end
            return true, byte(it, i)
        end
    end
    local mt = getmetatable(it)
    if mt and mt.__arr then
        local i, n = -1, it.n
        return function()
            i = i + 1
            if i >= n then return nil end
            return true, it[i]
        end
    end
    local fast = it.__iter
    if fast then return fast(it) end
    local e = it:GetEnumerator()
    return function()
        if e:MoveNext() then return true, e:get_Current() end
        return nil
    end
end

local Enumerator = CS.class("<>d__Iterator")
CS.setup(Enumerator, Object, { CS.IEnumerator_1, CS.IDisposable }, { kind = "class", full = "<>d__Iterator" })
function Enumerator.MoveNext(self)
    local co = self.co
    if co == nil or self.done then return false end
    local args = { n = 0 }
    while true do
        local res = table.pack(co_resume(co, unpack(args, 1, args.n)))
        if not res[1] then
            self.done = true
            error(res[2], 0)
        end
        if co_status(co) == "dead" then
            self.done = true
            self.cur = nil
            return false
        end
        if res[2] == ITER then
            self.cur = res[3]
            return true
        end
        args = table.pack(co_yield(unpack(res, 2, res.n)))
    end
end
function Enumerator.get_Current(self) return self.cur end
function Enumerator.Dispose(self) self.done = true end
function Enumerator.Reset() fail(CS.NotSupportedException) end

local Iterable = CS.class("<>d__Enumerable")
CS.setup(Iterable, Object, { CS.IEnumerable_1, CS.IEnumerable }, { kind = "class", full = "<>d__Enumerable" })

local function yield_value(v) co_yield(ITER, v) end

function Iterable.GetEnumerator(self)
    local body = self.body
    local co = co_create(function() body(yield_value) end)
    return setmetatable({ co = co }, Enumerator)
end
function Iterable.__iter(self)
    local e = self:GetEnumerator()
    return function()
        if e:MoveNext() then return true, e.cur end
        return nil
    end
end

function CS.iterator(body)
    return setmetatable({ body = body }, Iterable)
end
function CS.iteratorE(body)
    local co = co_create(function() body(yield_value) end)
    return setmetatable({ co = co }, Enumerator)
end
CS.Iterable = Iterable
CS.Enumerator = Enumerator

function CS.async(body)
    local ok, v = xpcall(body, convert_error)
    if not ok then
        if not is_exception(v) then error(v, 0) end
        return CS.Task.fromException(v)
    end
    return CS.Task.FromResult(v)
end

function CS.await(t)
    if t == nil then CS.npe() end
    local mt = getmetatable(t)
    if mt and mt.__task then return t:awaitResult() end
    return t
end

local prim_methods = {}
CS.primMethods = prim_methods

function CS.vcall(name, recv, ...)
    if recv == nil then CS.npe() end
    local t = type(recv)
    if t == "table" then
        local mt = getmetatable(recv)
        if mt and not mt.__boxtag and not mt.__enumbox and mt.__name ~= "int64" then
            local f = recv[name]
            if f then return f(recv, ...) end
        end
    end
    local f = prim_methods[name]
    if f then return f(recv, ...) end
    if name == "ToString" then return str(recv) end
    if name == "Equals" then return equals(recv, ...) end
    if name == "GetHashCode" then return CS.hash(recv) end
    if name == "CompareTo" then return CS.compare(recv, ...) end
    if name == "GetType" then return CS.GetType(recv) end
    if t == "table" then
        local f2 = recv[name]
        if f2 then return f2(recv, ...) end
    end
    fail(CS.NotSupportedException, "Method '" .. name .. "' is not supported on " .. type_name(recv) .. ".")
end
prim_methods.ToString = function(v, fmt)
    if fmt ~= nil then return CS.fmtAny(v, fmt) end
    return str(v)
end
prim_methods.CompareTo = function(a, b) return CS.compare(a, b) end
prim_methods.Equals = function(a, b) return equals(a, b) end
prim_methods.GetHashCode = function(a) return CS.hash(a) end
prim_methods.Dispose = function() end

local Type = CS.class("System.Type")
CS.Type = Type
local type_cache = {}
local function make_type(key, full, cls, info)
    local t = type_cache[key]
    if t then return t end
    t = setmetatable({ full = full, cls = cls, info = info or {} }, Type)
    type_cache[key] = t
    return t
end
function CS.typeOf(c, full)
    return make_type(c, full or c.__name, c)
end
function CS.typeOfPrim(name)
    return make_type("prim:" .. name, clr_prim[name] or name, nil, { prim = name, value = name ~= "string" })
end
function CS.typeOfArray(elem, rank)
    local full = elem.full .. "[" .. rep(",", rank - 1) .. "]"
    return make_type("arr:" .. full, full, nil, { array = elem })
end
function CS.GetType(o)
    if o == nil then CS.npe() end
    local p = prim_name(o)
    if p then return CS.typeOfPrim(p) end
    if type(o) == "table" then
        local mt = getmetatable(o)
        if mt and mt.__arr then return make_type("arr:" .. mt.__arr, mt.__arr, nil, { arrayName = mt.__arr }) end
        if mt and mt.__enumbox then return CS.typeOf(mt.__enumbox) end
        local t = rawget(o, "_t")
        if t then return make_type("clr:" .. t, t, mt) end
        if mt then return CS.typeOf(mt) end
    end
    return CS.typeOf(Object)
end
function Type.get_FullName(self) return self.full end
function Type.get_Name(self)
    local base = self.full:gsub("%[.*%]$", function(s)
        if s:match("^%[[,]*%]$") then return s end
        return ""
    end)
    return base:match("([^.+]+)$") or base
end
function Type.get_Namespace(self)
    local ns = self.full:gsub("%[.*$", ""):match("^(.*)%.[^.]+$")
    return ns
end
function Type.ToString(self) return self.full end
function Type.get_IsValueType(self)
    if self.info.value then return true end
    return self.cls ~= nil and (self.cls.__struct or self.cls.__enum) == true
end
function Type.get_IsArray(self) return self.info.array ~= nil or self.info.arrayName ~= nil end
function Type.get_IsEnum(self) return self.cls ~= nil and self.cls.__enum == true end
function Type.get_IsClass(self) return not Type.get_IsValueType(self) and not (self.cls and self.cls.__kind == "interface") end
function Type.get_IsInterface(self) return self.cls ~= nil and self.cls.__kind == "interface" end
function Type.get_IsGenericType(self) return find(self.full, "`", 1, true) ~= nil end
function Type.get_BaseType(self)
    if self.cls and self.cls.__super then return CS.typeOf(self.cls.__super) end
    if self.info.prim then return CS.typeOf(ValueType) end
    if self.cls == Object then return nil end
    return CS.typeOf(Object)
end
function Type.IsAssignableFrom(self, other)
    if self == other then return true end
    if self.cls and other.cls then return other.cls.__isa and other.cls.__isa[self.cls] == true end
    return self.cls == Object
end
function Type.IsInstanceOfType(self, o)
    if o == nil then return false end
    if self.cls then return isa(o, self.cls) end
    if self.info.prim then return prim_name(o) == self.info.prim end
    return false
end
function Type.Equals(self, other) return rawequal(self, other) end
function Type.GetHashCode(self) return CS.identityHash(self) end
CS.setup(Type, Object, {}, { kind = "class", full = "System.RuntimeType" })

local Console = setmetatable({}, {
    __index = function(t, k)
        require "cc.internal.csharp.misc"
        return rawget(t, k)
    end,
})
CS.Console = Console
local err_buf = ""

function Console.WriteLineS(s) print(s or "") end
function Console.WriteS(s)
    if s ~= nil and s ~= "" then write(s) end
end
function Console.WriteLine0() print("") end

local function flush_err()
    if err_buf ~= "" then
        printError(err_buf)
        err_buf = ""
    end
end
CS.flushErr = flush_err
local function err_write(s)
    err_buf = err_buf .. s
    while true do
        local nl = find(err_buf, "\n", 1, true)
        if not nl then break end
        printError(sub(err_buf, 1, nl - 1))
        err_buf = sub(err_buf, nl + 1)
    end
end
CS.errWrite = err_write

local pending_input = nil
function Console.ReadLine()
    if pending_input then
        local s = pending_input
        pending_input = nil
        return s
    end
    return read()
end
function Console.Read()
    if pending_input == nil then
        local line = read()
        if line == nil then return -1 end
        pending_input = line .. "\n"
    end
    if pending_input == "" then
        pending_input = nil
        return Console.Read()
    end
    local c = byte(pending_input, 1)
    pending_input = sub(pending_input, 2)
    if pending_input == "" then pending_input = nil end
    return c
end
function Console.ReadToEnd()
    local parts = {}
    if pending_input then
        parts[1] = pending_input
        pending_input = nil
    end
    while true do
        local line = read()
        if line == nil then break end
        parts[#parts + 1] = line .. "\n"
    end
    return concat(parts)
end

CS.exitCode = 0
function CS.exit(code)
    CS.exitCode = code
    error(EXIT, 0)
end

local function report(err)
    flush_err()
    if is_exception(err) then
        local text = "Unhandled exception. " .. CS.ToString(err)
        for line in (text .. "\n"):gmatch("(.-)\n") do printError(line) end
        return false
    end
    error(err, 0)
end

function CS.main(cls, name, hasArgs, ...)
    local n = select("#", ...)
    local args = { n = n }
    for i = 1, n do args[i - 1] = tostring((select(i, ...))) end
    setmetatable(args, array_mt("System.String[]"))
    local result
    local ok, err = xpcall(function()
        if cls.__clinit and not cls.__ci then cls.__clinit() end
        local r
        if hasArgs then r = cls[name](args) else r = cls[name]() end
        if type(r) == "table" and getmetatable(r) and getmetatable(r).__task then r = r:awaitResult() end
        result = r
        if rawget(CS, "Thread") then CS.Thread.finish() end
    end, convert_error)
    flush_err()
    if ok then
        if type(result) == "number" then CS.exitCode = result end
        return CS.exitCode == 0
    end
    if err == EXIT then return CS.exitCode == 0 end
    return report(err)
end

return CS
