-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Exceptions for the Python runtime: raising and catching, tracebacks in
CPython's format, `with` statements and generators.

A Python exception is raised with `error(exception, 0)`. `TRY` runs a block
with `xpcall`; the message handler records the traceback while the stack is
still there, from the raising frame up to the `try`. Lua errors (from Lua code
or the computer) become Python exceptions, except "Terminated" (which only an
explicit `except KeyboardInterrupt` catches) and "Too long without yielding"
(never caught): `finally` blocks still run for both.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local K = py.K
    local NAME, QUAL, MOD, FLAGS, MROSET = K.NAME, K.QUAL, K.MOD, K.FLAGS, K.MROSET
    local type, getmetatable, setmetatable, rawget, rawset, select, error, pcall, xpcall, tostring = type, getmetatable, setmetatable, rawget, rawset, select, error, pcall, xpcall, tostring
    local sformat, ssub, sfind, smatch, sgsub = string.format, string.sub, string.find, string.match, string.gsub
    local tconcat, tunpack, tpack = table.concat, table.unpack, table.pack
    local co_create, co_resume, co_yield, co_status = coroutine.create, coroutine.resume, coroutine.yield, coroutine.status
    local getinfo = debug.getinfo
    local Exc, throw = py.Exc, py.throw
    local lookup, typeof, type_name = py.lookup, py.typeof, py.type_name
    local None = py.None
    local def = py.def
    local R = py.R
    local list_of, tuple_of = py.list_of, py.tuple_of
    local BaseException = Exc.BaseException
    local GeneratorType = py.generator
    local EMPTY_TUPLE = py.empty_tuple
    local python_chunks = py.python_chunks

    local TB, SKIP = 1, 2

    local Timeout = py.builtin_class("_Timeout", { BaseException })
    local KeyboardInterrupt = Exc.KeyboardInterrupt

    local module_bodies = setmetatable({}, { __mode = "k" })
    py.module_bodies = module_bodies

    local function lua_type_word(word)
        if word == "number" then return "int" end
        if word == "string" then return "str" end
        if word == "boolean" then return "bool" end
        if word == "nil" then return "NoneType" end
        if word == "table" then return "LuaTable" end
        return word
    end

    local function to_exception(err)
        if type(err) == "table" then
            local c = getmetatable(err)
            if c and rawget(c, MROSET) and c[MROSET][BaseException] then return err end
            local msg = rawget(err, "message")
            if type(msg) == "string" then return to_exception(msg) end
            local e = py.new_exc(Exc.LuaError, tostring(err))
            e.lua_value = err
            return e
        end
        if type(err) ~= "string" then
            local e = py.new_exc(Exc.LuaError, tostring(err))
            e.lua_value = err
            return e
        end
        if err == "Terminated" then
            local e = py.new_exc(KeyboardInterrupt)
            e.lua_error = err
            return e
        end
        if sfind(err, "Too long without yielding", 1, true) or sfind(err, "Too long without finishing", 1, true) then
            local e = py.new_exc(Timeout, err)
            e.lua_error = err
            e.fatal = true
            return e
        end
        local msg = sgsub(err, "^[^:]*:%d+: ", "")
        if sfind(msg, "stack overflow", 1, true) then
            R[1] = R.limit
            return py.new_exc(Exc.RecursionError, "maximum recursion depth exceeded")
        end
        local what = smatch(msg, "^attempt to call [^(]*%(a (%a+) value%)") or smatch(msg, "^attempt to call a (%a+) value")
        if what then
            return py.new_exc(Exc.TypeError, "'%s' object is not callable", lua_type_word(what))
        end
        what = smatch(msg, "^attempt to index [^(]*%(a (%a+) value%)") or smatch(msg, "^attempt to index a (%a+) value")
        if what then
            return py.new_exc(Exc.AttributeError, "'%s' object has no attribute", lua_type_word(what))
        end
        if sfind(msg, "^not enough memory") or sfind(msg, "out of memory", 1, true) then
            return py.new_exc(Exc.MemoryError)
        end
        local e = py.new_exc(Exc.LuaError, msg)
        e.lua_error = err
        return e
    end
    py.to_exception = to_exception

    local function frame_name(names, info, isbase)
        local entry = names[info.linedefined]
        local want
        if info.isvararg then
            want = "f"
        elseif isbase then
            want = "g"
        elseif info.nparams == 1 then
            want = "c"
        elseif info.nparams == 2 then
            want = "k"
        else
            return nil
        end
        if entry == nil then return "?" end
        if type(entry) == "string" then return ssub(entry, 3) end
        for i = 1, #entry do
            local tag = ssub(entry[i], 1, 1)
            if tag == want or (want == "f" and tag == "g") or (want == "g" and tag == "f") then return ssub(entry[i], 3) end
        end
        return ssub(entry[1], 3)
    end

    local function classify(info, isbase)
        local names = python_chunks[info.source]
        if not names then return nil end
        if module_bodies[info.func] then return "py", "<module>" end
        local name = frame_name(names, info, isbase)
        if name == nil then return "cont" end
        return "py", name
    end

    local function file_of(source)
        if ssub(source, 1, 1) == "@" or ssub(source, 1, 1) == "=" then return ssub(source, 2) end
        return source
    end

    local function add_entry(e, file, line, name)
        local skip = e[SKIP] or 0
        if skip > 0 then
            e[SKIP] = skip - 1
            return
        end
        local tb = e[TB]
        if not tb then tb = {} e[TB] = tb end
        tb[#tb + 1] = { file, line, name }
    end

    local function peek_owner(thread, level)
        for _ = 1, 64 do
            local info
            if thread then info = getinfo(thread, level, "Slfu") else info = getinfo(level, "Slfu") end
            if not info then return "?" end
            local kind, name = classify(info, false)
            if kind == "py" then return name end
            level = level + 1
        end
        return "?"
    end

    local function capture(e, level, thread)
        local pending_file, pending_line = nil, nil
        local count = 0
        while true do
            local info
            if thread then info = getinfo(thread, level, "Slfu") else info = getinfo(level, "Slfu") end
            if not info then break end
            local f = info.func
            if f == xpcall or f == pcall then
                if pending_file then
                    add_entry(e, pending_file, pending_line, peek_owner(thread, level + 1))
                    pending_file = nil
                end
                return
            end
            local isbase = false
            if thread then
                local nextinfo = getinfo(thread, level + 1, "S")
                isbase = nextinfo == nil
            end
            local kind, name = classify(info, isbase)
            if kind == "cont" then
                if not pending_file then
                    pending_file, pending_line = file_of(info.source), info.currentline
                end
            elseif kind == "py" then
                if pending_file then
                    add_entry(e, pending_file, pending_line, name)
                    pending_file = nil
                else
                    add_entry(e, file_of(info.source), info.currentline, name)
                end
            end
            level = level + 1
            count = count + 1
            if count > 100000 then break end
        end
        if pending_file then add_entry(e, pending_file, pending_line, "?") end
    end
    py.capture_tb = capture

    local function handler(err)
        local e = to_exception(err)
        local ok = pcall(capture, e, 3)
        if not ok then e[SKIP] = 0 end
        local current = R.exc
        if current ~= nil and current ~= e and rawget(e, "__context__") == nil then
            local c = current
            local cyclic = false
            for _ = 1, 100 do
                if c == nil or c == None then break end
                if c == e then cyclic = true break end
                c = rawget(c, "__context__")
            end
            if not cyclic then rawset(e, "__context__", current) end
        end
        return e
    end
    py.tryhandler = handler

    local depth = 0

    local function run_in_coroutine(fn)
        local co = co_create(function() return xpcall(fn, handler) end)
        local result = tpack(co_resume(co))
        while true do
            if not result[1] then
                return false, to_exception(result[2])
            end
            if co_status(co) == "dead" then return tunpack(result, 2, result.n) end
            local event = tpack(co_yield(tunpack(result, 2, result.n)))
            result = tpack(co_resume(co, tunpack(event, 1, event.n)))
        end
    end

    local function TRY(fn)
        local saved_depth = R[1]
        local saved_exc = R.exc
        depth = depth + 1
        local ok, st, rv
        if depth > 60 then
            local saved = depth
            depth = 0
            ok, st, rv = run_in_coroutine(fn)
            depth = saved
        else
            ok, st, rv = xpcall(fn, handler)
        end
        depth = depth - 1
        if ok then return true, st, rv end
        R[1] = saved_depth
        R.exc = saved_exc
        return false, st
    end
    P.TRY = TRY
    py.try = TRY

    local function EXCM(e, T)
        local fatal = rawget(e, "fatal")
        if fatal then return false end
        local lua_error = rawget(e, "lua_error")
        if T == nil then
            if lua_error == "Terminated" then return false end
            return true
        end
        local c = getmetatable(T)
        if c == py.tuple then
            for i = 1, #T do if EXCM(e, T[i]) then return true end end
            return false
        end
        if not py.isclass(T) or not T[MROSET][BaseException] then
            throw(Exc.TypeError, "catching classes that do not inherit from BaseException is not allowed")
        end
        if lua_error == "Terminated" then return T == KeyboardInterrupt end
        return py.isinstance(e, T)
    end
    P.EXCM = EXCM

    P.EXCPUSH = function(e)
        local saved = R.exc
        R.exc = e
        if saved == nil then return None end
        return saved
    end
    P.EXCPOP = function(saved)
        if saved == false then return end
        if saved == None then R.exc = nil else R.exc = saved end
    end

    local function RERAISE(e)
        e[SKIP] = 1
        error(e, 0)
    end
    P.RERAISE = RERAISE
    P.EXCRETHROW = false

    local function make_instance(x, what)
        if py.isclass(x) then
            if not x[MROSET][BaseException] then
                throw(Exc.TypeError, "exceptions must derive from BaseException")
            end
            local e = x()
            if not py.isinstance(e, BaseException) then
                throw(Exc.TypeError, "calling %s should have returned an instance of BaseException, not %s", py.repr(x), type_name(e))
            end
            return e
        end
        local c = getmetatable(x)
        if type(x) == "table" and c and rawget(c, MROSET) and c[MROSET][BaseException] then return x end
        if what == "cause" then throw(Exc.TypeError, "exception causes must derive from BaseException") end
        throw(Exc.TypeError, "exceptions must derive from BaseException")
    end

    P.RAISE = function(x, cause, hasCause)
        if x == nil then
            local e = R.exc
            if e == nil or e == None then throw(Exc.RuntimeError, "No active exception to reraise") end
            e[SKIP] = 1
            error(e, 0)
        end
        local e = make_instance(x)
        if hasCause then
            if cause == None then
                rawset(e, "__cause__", None)
            else
                rawset(e, "__cause__", make_instance(cause, "cause"))
            end
            rawset(e, "__suppress_context__", true)
        end
        e[SKIP] = 0
        error(e, 0)
    end
    py.raise = P.RAISE

    P.ASSERTF = function(msg)
        if msg == nil then throw(Exc.AssertionError) end
        error(setmetatable({ args = tuple_of({ msg }) }, Exc.AssertionError), 0)
    end

    P.WENTER = function(mgr)
        local T = typeof(mgr)
        local enter = lookup(T, "__enter__")
        if enter == nil then throw(Exc.AttributeError, "__enter__") end
        local exit = lookup(T, "__exit__")
        if exit == nil then throw(Exc.AttributeError, "__exit__") end
        return exit, enter(mgr)
    end

    P.WEXIT = function(mgr, exit, ok, st)
        if ok then
            exit(mgr, None, None, None)
            return true, st
        end
        local e = st
        local saved = R.exc
        R.exc = e
        local r = exit(mgr, typeof(e), e, py.traceback_of(e))
        R.exc = saved
        if not rawget(e, "lua_error") and py.truth(r) then return true, nil end
        RERAISE(e)
    end

    def(BaseException, "__new__", function(cls, ...)
        local e = setmetatable({}, cls)
        if select("#", ...) == 0 then e.args = EMPTY_TUPLE else e.args = tuple_of({ ... }) end
        return e
    end, { args = { "cls" }, vararg = "args", kwarg = "kwargs", static = true })
    def(BaseException, "__init__", function(self, ...)
        if select("#", ...) == 0 then self.args = EMPTY_TUPLE else self.args = tuple_of({ ... }) end
        local kw = R.kw
        R.kw = nil
        if kw and kw[0][1] then
            throw(Exc.TypeError, "%s() takes no keyword arguments", typeof(self)[NAME])
        end
        return None
    end, { args = { "self" }, vararg = "args", kwarg = "kwargs" })
    local function exc_args(e)
        local a = rawget(e, "args")
        if a == nil then return EMPTY_TUPLE end
        return a
    end
    py.exc_args = exc_args
    def(BaseException, "__str__", function(e)
        local args = exc_args(e)
        local n = #args
        if n == 0 then return "" end
        if n == 1 then return py.str(args[1]) end
        return py.repr(args)
    end)
    def(BaseException, "__repr__", function(e)
        local args = exc_args(e)
        local name = typeof(e)[NAME]
        if #args == 1 then return name .. "(" .. py.repr(args[1]) .. ")" end
        return name .. py.repr(args)
    end)
    def(BaseException, "with_traceback", function(e, tb)
        rawset(e, "__traceback__", tb)
        return e
    end)
    def(BaseException, "add_note", function(e, note)
        local notes = rawget(e, "__notes__")
        if not notes then notes = list_of({}) rawset(e, "__notes__", notes) end
        notes[#notes + 1] = note
        return None
    end)
    BaseException[FLAGS].managed_base = false
    def(Exc.KeyError, "__str__", function(e)
        local args = exc_args(e)
        if #args == 1 then return py.repr(args[1]) end
        return BaseException[1].__str__(e)
    end)
    def(Exc.StopIteration, "__init__", function(self, ...)
        self.args = select("#", ...) == 0 and EMPTY_TUPLE or tuple_of({ ... })
        local v = ...
        if v == nil then v = None end
        self.value = v
        return None
    end, { args = { "self" }, vararg = "args" })
    def(Exc.SystemExit, "__init__", function(self, ...)
        self.args = select("#", ...) == 0 and EMPTY_TUPLE or tuple_of({ ... })
        local n = select("#", ...)
        if n == 0 then self.code = None elseif n == 1 then self.code = ... else self.code = self.args end
        return None
    end, { args = { "self" }, vararg = "args" })
    def(Exc.OSError, "__init__", function(self, ...)
        local n = select("#", ...)
        self.args = n == 0 and EMPTY_TUPLE or tuple_of({ ... })
        self.errno, self.strerror, self.filename = None, None, None
        if n >= 2 then
            self.errno, self.strerror = ...
            if n >= 3 then self.filename = select(3, ...) end
            self.args = tuple_of({ self.errno, self.strerror })
        end
        return None
    end, { args = { "self" }, vararg = "args" })
    local ERRNO_CLASSES = {
        [1] = "PermissionError", [2] = "FileNotFoundError", [3] = "ProcessLookupError", [4] = "InterruptedError",
        [10] = "ChildProcessError", [11] = "BlockingIOError", [13] = "PermissionError", [17] = "FileExistsError",
        [20] = "NotADirectoryError", [21] = "IsADirectoryError", [32] = "BrokenPipeError", [103] = "ConnectionAbortedError",
        [104] = "ConnectionResetError", [108] = "BrokenPipeError", [110] = "TimeoutError", [111] = "ConnectionRefusedError",
        [114] = "BlockingIOError", [115] = "BlockingIOError",
    }
    local exception_new = BaseException[1].__new__
    def(Exc.OSError, "__new__", function(cls, ...)
        if cls == Exc.OSError and select("#", ...) >= 2 then
            local code = ...
            local name = type(code) == "number" and ERRNO_CLASSES[code]
            if name then cls = Exc[name] end
        end
        return exception_new(cls, ...)
    end, { args = { "cls" }, vararg = "args", kwarg = "kwargs", static = true })
    def(Exc.OSError, "__str__", function(e)
        if e.errno ~= None and e.errno ~= nil and e.strerror ~= None and e.strerror ~= nil then
            if e.filename ~= None and e.filename ~= nil then
                return sformat("[Errno %s] %s: %s", py.str(e.errno), py.str(e.strerror), py.repr(e.filename))
            end
            return sformat("[Errno %s] %s", py.str(e.errno), py.str(e.strerror))
        end
        return BaseException[1].__str__(e)
    end)
    def(Exc.SyntaxError, "__init__", function(self, ...)
        local n = select("#", ...)
        self.args = n == 0 and EMPTY_TUPLE or tuple_of({ ... })
        self.msg = n > 0 and ... or None
        self.filename, self.lineno, self.offset, self.text = None, None, None, None
        self.end_lineno, self.end_offset = None, None
        if n >= 2 then
            local details = select(2, ...)
            if getmetatable(details) == py.tuple then
                self.filename, self.lineno, self.offset, self.text = details[1], details[2], details[3], details[4]
                self.end_lineno, self.end_offset = details[5] or None, details[6] or None
            end
        end
        self.print_file_and_line = None
        return None
    end, { args = { "self" }, vararg = "args" })
    def(Exc.SyntaxError, "__str__", function(e)
        local msg = e.msg
        if msg == None or msg == nil then return BaseException[1].__str__(e) end
        msg = py.str(msg)
        local fname = e.filename
        local line = e.lineno
        local has_file = fname ~= None and fname ~= nil
        local has_line = line ~= None and line ~= nil
        if has_file and has_line then return sformat("%s (%s, line %s)", msg, smatch(py.str(fname), "[^/]*$"), py.str(line)) end
        if has_file then return sformat("%s (%s)", msg, smatch(py.str(fname), "[^/]*$")) end
        if has_line then return sformat("%s (line %s)", msg, py.str(line)) end
        return msg
    end)
    for _, name in ipairs({ "NameError", "AttributeError" }) do
        local T = Exc[name]
        def(T, "__init__", function(self, ...)
            self.args = select("#", ...) == 0 and EMPTY_TUPLE or tuple_of({ ... })
            local kw = R.kw
            R.kw = nil
            self.name = kw and kw.name or None
            if name == "AttributeError" then self.obj = kw and kw.obj or None end
            return None
        end, { args = { "self" }, vararg = "args", kwonly = { "name", "obj" } })
    end
    def(Exc.ImportError, "__init__", function(self, ...)
        self.args = select("#", ...) == 0 and EMPTY_TUPLE or tuple_of({ ... })
        local kw = R.kw
        R.kw = nil
        self.name = kw and kw.name or None
        self.path = kw and kw.path or None
        self.msg = select("#", ...) > 0 and ... or None
        return None
    end, { args = { "self" }, vararg = "args", kwonly = { "name", "path" } })

    def(BaseException, "__traceback__", py.getset("__traceback__", function(e) return py.traceback_of(e) end,
        function(e, v) rawset(e, "__traceback_obj", v) end))
    def(BaseException, "__cause__", py.getset("__cause__", function(e)
        local v = rawget(e, "__cause__")
        if v == nil then return None end
        return v
    end, function(e, v)
        rawset(e, "__cause__", v)
        rawset(e, "__suppress_context__", true)
    end))
    def(BaseException, "__context__", py.getset("__context__", function(e)
        local v = rawget(e, "__context__")
        if v == nil then return None end
        return v
    end, function(e, v) rawset(e, "__context__", v) end))
    def(BaseException, "__suppress_context__", py.getset("__suppress_context__", function(e)
        return rawget(e, "__suppress_context__") == true
    end, function(e, v) rawset(e, "__suppress_context__", py.truth(v)) end))
    def(BaseException, "args", py.getset("args", function(e) return exc_args(e) end,
        function(e, v) rawset(e, "args", py.tuple_of((py.to_array(v)))) end))

    local TracebackType = py.builtin_class("traceback", nil, "object")
    py.TracebackType = TracebackType
    local FrameType = py.builtin_class("frame", nil, "object")
    local CodeType = py.builtin_class("code", nil, "object")
    def(FrameType, "__repr__", function(f) return sformat("<frame at 0x%x, file '%s', line %d, code %s>", py.id(f), f.f_code.co_filename, f.f_lineno, f.f_code.co_name) end)
    def(CodeType, "__repr__", function(c) return sformat("<code object %s at 0x%x, file \"%s\", line %d>", c.co_name, py.id(c), c.co_filename, c.co_firstlineno) end)
    def(TracebackType, "__repr__", function(t) return sformat("<traceback object at 0x%x>", py.id(t)) end)

    function py.traceback_of(e)
        local obj = rawget(e, "__traceback_obj")
        if obj ~= nil then return obj end
        local tb = rawget(e, TB)
        if not tb or #tb == 0 then return None end
        local nextobj = None
        for i = 1, #tb do
            local entry = tb[i]
            local code = setmetatable({ co_filename = entry[1], co_name = entry[3], co_firstlineno = entry[2] }, CodeType)
            local frame = setmetatable({ f_code = code, f_lineno = entry[2], f_globals = None, f_locals = None, f_back = None }, FrameType)
            nextobj = setmetatable({ tb_frame = frame, tb_lineno = entry[2], tb_next = nextobj, tb_lasti = 0 }, TracebackType)
        end
        return nextobj
    end

    local source_cache = {}
    py.sources = source_cache

    local function latin1(s)
        if not sfind(s, "[\194\195]") then return s end
        return (sgsub(s, "([\194\195])([\128-\191])", function(a, b)
            return string.char((string.byte(a) - 192) * 64 + string.byte(b) - 128)
        end))
    end
    py.latin1 = latin1

    function py.source_line(file, line)
        local text = source_cache[file]
        if text == nil then
            text = false
            if py.read_file then
                local ok, contents = pcall(py.read_file, file)
                if ok and contents then text = contents end
            end
            source_cache[file] = text
        end
        if not text then return nil end
        local cached = py.source_lines_cache and py.source_lines_cache[file]
        local lines = cached and cached.text == text and cached.lines
        if not lines then
            lines = {}
            local n = 0
            for l in (text .. "\n"):gmatch("([^\n]*)\n") do
                n = n + 1
                lines[n] = latin1(sgsub(l, "\r$", ""))
            end
            py.source_lines_cache = py.source_lines_cache or {}
            py.source_lines_cache[file] = { text = text, lines = lines }
        end
        return lines[line]
    end

    local function strip(s) return (sgsub(sgsub(s, "^%s+", ""), "%s+$", "")) end

    local function format_tb(tb, out)
        out[#out + 1] = "Traceback (most recent call last):\n"
        local last_file, last_line, last_name = nil, nil, nil
        local count = 0
        local function flush_repeat()
            if count > 3 then
                local extra = count - 3
                out[#out + 1] = sformat("  [Previous line repeated %d more time%s]\n", extra, extra > 1 and "s" or "")
            end
        end
        for i = #tb, 1, -1 do
            local entry = tb[i]
            local file, line, name = entry[1], entry[2], entry[3]
            if ssub(file, 1, 9) ~= "<python>/" then
                if file == last_file and line == last_line and name == last_name then
                    count = count + 1
                else
                    flush_repeat()
                    last_file, last_line, last_name = file, line, name
                    count = 1
                end
                if count <= 3 then
                    out[#out + 1] = sformat('  File "%s", line %d, in %s\n', file, line, name)
                    local text = py.source_line(file, line)
                    if text and strip(text) ~= "" then out[#out + 1] = "    " .. strip(text) .. "\n" end
                end
            end
        end
        flush_repeat()
    end

    local function exc_type_name(e)
        local T = typeof(e)
        local mod = T[MOD]
        local dictmod = T[1].__module__
        if type(dictmod) == "string" then mod = dictmod end
        local qual = T[QUAL]
        if mod == nil or mod == "builtins" then return qual end
        return mod .. "." .. qual
    end
    py.exc_type_name = exc_type_name

    local function format_one(e, out)
        local tb = rawget(e, TB)
        if tb and #tb > 0 then format_tb(tb, out) end
        local name = exc_type_name(e)
        if py.isinstance(e, Exc.SyntaxError) and rawget(e, "filename") ~= nil and rawget(e, "filename") ~= None then
            local file = py.str(e.filename)
            local line = e.lineno
            out[#out + 1] = sformat('  File "%s", line %s\n', file, py.str(line))
            local text = e.text
            if text ~= nil and text ~= None then
                text = py.str(text)
                local stripped = sgsub(sgsub(text, "\n$", ""), "^%s+", "")
                local removed = #sgsub(text, "\n$", "") - #stripped
                out[#out + 1] = "    " .. stripped .. "\n"
                local offset = e.offset
                if offset ~= nil and offset ~= None then
                    local col = py.intval(offset) - removed
                    local endcol = e.end_offset
                    local width = 1
                    if endcol ~= nil and endcol ~= None and e.end_lineno == e.lineno then
                        width = py.intval(endcol) - py.intval(offset)
                        if width < 1 then width = 1 end
                    end
                    if col < 1 then col = 1 end
                    out[#out + 1] = "    " .. string.rep(" ", col - 1) .. string.rep("^", width) .. "\n"
                end
            end
            local msg = e.msg
            out[#out + 1] = name .. ": " .. py.str(msg) .. "\n"
            return
        end
        local ok, msg = pcall(py.str, e)
        if not ok then msg = "<exception str() failed>" end
        local sok, suggestion = pcall(py.suggestion, e)
        if sok and suggestion then msg = msg .. ". Did you mean: '" .. suggestion .. "'?" end
        if msg == "" then
            out[#out + 1] = name .. "\n"
        else
            out[#out + 1] = name .. ": " .. msg .. "\n"
        end
        local notes = rawget(e, "__notes__")
        if notes then for i = 1, #notes do out[#out + 1] = py.str(notes[i]) .. "\n" end end
    end

    local MOVE_COST, CASE_COST = 2, 1
    local function substitution_cost(a, b)
        if a % 32 ~= b % 32 then return MOVE_COST end
        if a == b then return 0 end
        if a >= 65 and a <= 90 then a = a + 32 end
        if b >= 65 and b <= 90 then b = b + 32 end
        if a == b then return CASE_COST end
        return MOVE_COST
    end
    local function levenshtein(a, b, max_cost)
        if a == b then return 0 end
        local pre = 0
        while pre < #a and pre < #b and a:byte(pre + 1) == b:byte(pre + 1) do pre = pre + 1 end
        a, b = a:sub(pre + 1), b:sub(pre + 1)
        local post = 0
        while post < #a and post < #b and a:byte(#a - post) == b:byte(#b - post) do post = post + 1 end
        a, b = a:sub(1, #a - post), b:sub(1, #b - post)
        if #a == 0 or #b == 0 then return (#a + #b) * MOVE_COST end
        if #a > 40 or #b > 40 then return max_cost + 1 end
        if #b < #a then a, b = b, a end
        if (#b - #a) * MOVE_COST > max_cost then return max_cost + 1 end
        local buffer = {}
        for i = 1, #a do buffer[i] = i * MOVE_COST end
        local result = 0
        for bi = 1, #b do
            local code = b:byte(bi)
            local distance = (bi - 1) * MOVE_COST
            result = distance
            local minimum = math.huge
            for i = 1, #a do
                local substitute = distance + substitution_cost(code, a:byte(i))
                distance = buffer[i]
                local insert_delete = math.min(result, distance) + MOVE_COST
                result = math.min(insert_delete, substitute)
                buffer[i] = result
                if result < minimum then minimum = result end
            end
            if minimum > max_cost then return max_cost + 1 end
        end
        return result
    end
    local function best_match(candidates, name)
        if #candidates >= 750 then return nil end
        local best, best_distance = nil, math.huge
        for _, item in ipairs(candidates) do
            if type(item) == "string" and item ~= name then
                local max_distance = math.floor((#name + #item + 3) * MOVE_COST / 6)
                max_distance = math.min(max_distance, best_distance - 1)
                local d = levenshtein(name, item, max_distance)
                if d <= max_distance and (best == nil or d < best_distance) then
                    best, best_distance = item, d
                end
            end
        end
        return best
    end
    py.best_match = best_match
    local function keys_of(t)
        local out = {}
        for k in pairs(t) do if type(k) == "string" then out[#out + 1] = k end end
        table.sort(out)
        return out
    end
    function py.suggestion(e)
        local name = rawget(e, "name")
        if type(name) ~= "string" then return nil end
        local T = typeof(e)
        if T == Exc.AttributeError or (T[MROSET][Exc.AttributeError] and T ~= Exc.AttributeError) then
            local obj = rawget(e, "obj")
            if obj == nil then return nil end
            local names = py.to_array(py.builtins.dir(obj))
            return best_match(names, name)
        end
        if T == Exc.NameError then
            local tb = rawget(e, TB)
            local file = tb and tb[1] and tb[1][1]
            local G
            for _, m in pairs(py.MODULES) do
                if type(m) == "table" and type(m[1]) == "table" and rawget(m[1], "__file__") == file then G = m[1] end
            end
            if not G and py.MODULES.__main__ then G = py.MODULES.__main__[1] end
            if G then
                local s = best_match(keys_of(G), name)
                if s then return s end
            end
            local bnames = {}
            for k in pairs(py.builtins) do if type(k) == "string" then bnames[#bnames + 1] = k end end
            table.sort(bnames)
            return best_match(bnames, name)
        end
        return nil
    end

    function py.format_exception(e)
        local chain = {}
        local seen = {}
        local cur = e
        while cur ~= nil and cur ~= None and not seen[cur] do
            seen[cur] = true
            local cause = rawget(cur, "__cause__")
            local context = rawget(cur, "__context__")
            local suppress = rawget(cur, "__suppress_context__")
            chain[#chain + 1] = cur
            if cause ~= nil and cause ~= None then
                chain[#chain + 1] = "\nThe above exception was the direct cause of the following exception:\n\n"
                cur = cause
            elseif context ~= nil and context ~= None and not suppress then
                chain[#chain + 1] = "\nDuring handling of the above exception, another exception occurred:\n\n"
                cur = context
            else
                cur = nil
            end
        end
        local out = {}
        for i = #chain, 1, -1 do
            local item = chain[i]
            if type(item) == "string" then
                out[#out + 1] = item
            else
                format_one(item, out)
            end
        end
        return tconcat(out)
    end

    local GENMARK = {}
    local THROW = {}
    py.GENMARK = GENMARK

    local function gen_name(g)
        local m = g.meta
        if m then return m.name, m.qualname or m.name end
        return g.name or "<genexpr>", g.name or "<genexpr>"
    end

    local made = 0

    P.GEN = function(body, meta, first, name)
        made = made + 1
        local g = setmetatable({ body = body, meta = meta, arg = first, name = name, state = "created", serial = made }, GeneratorType)
        return g
    end
    py.make_generator = P.GEN

    P.GENMARK = function() return made end

    P.GENCLOSE = function(it, mark)
        if getmetatable(it) ~= GeneratorType or it.serial <= mark then return end
        local state = it.state
        if state == "created" or state == "done" or state == "running" then return end
        local ok, err = pcall(py.callmethod, it, "close")
        if not ok and type(err) == "string" then error(err, 0) end
    end

    local function gen_resume(g, mode, value)
        local state = g.state
        if state == "running" then throw(Exc.ValueError, "generator already executing") end
        if state == "done" then
            if mode == THROW then error(value, 0) end
            return false, None
        end
        local co = g.co
        if state == "created" then
            if mode == nil and value ~= nil and value ~= None then
                throw(Exc.TypeError, "can't send non-None value to a just-started generator")
            end
            co = co_create(g.body)
            g.co = co
            if mode == THROW then
                g.state = "done"
                g.co = nil
                error(value, 0)
            end
            mode, value = g.arg, nil
        end
        g.state = "running"
        local saved_depth = R[1]
        local saved_exc = R.exc
        R[1] = saved_depth - 1
        if R[1] < 0 then
            R[1] = saved_depth
            g.state = state == "created" and "created" or "suspended"
            throw(Exc.RecursionError, "maximum recursion depth exceeded")
        end
        local r = tpack(co_resume(co, mode, value))
        while true do
            if not r[1] then
                R[1] = saved_depth
                R.exc = saved_exc
                g.state = "done"
                g.co = nil
                local e = to_exception(r[2])
                pcall(capture, e, 0, co)
                e[SKIP] = 0
                if saved_exc ~= nil and rawget(e, "__context__") == nil and saved_exc ~= e then rawset(e, "__context__", saved_exc) end
                if py.isinstance(e, Exc.StopIteration) and not rawget(e, "lua_error") then
                    local re = py.new_exc(Exc.RuntimeError, "generator raised StopIteration")
                    rawset(re, "__cause__", e)
                    rawset(re, "__suppress_context__", true)
                    error(re, 0)
                end
                error(e, 0)
            end
            if co_status(co) == "dead" then
                R[1] = saved_depth
                R.exc = saved_exc
                g.state = "done"
                g.co = nil
                local rv = r[2]
                if rv == nil then rv = None end
                return false, rv
            end
            if r[2] == GENMARK then
                R[1] = saved_depth
                R.exc = saved_exc
                g.state = "suspended"
                return true, r[3]
            end
            R[1] = saved_depth
            local event = tpack(co_yield(tunpack(r, 2, r.n)))
            R[1] = saved_depth - 1
            r = tpack(co_resume(co, tunpack(event, 1, event.n)))
        end
    end
    py.gen_resume = gen_resume

    P.YIELD = function(v)
        local mode, value = co_yield(GENMARK, v)
        if mode == THROW then error(value, 0) end
        if value == nil then return None end
        return value
    end

    P.YIELDFROM = function(it)
        if getmetatable(it) == GeneratorType then
            local mode, value = nil, None
            while true do
                local yielded, v = gen_resume(it, mode, value)
                if not yielded then return v end
                mode, value = co_yield(GENMARK, v)
                if mode ~= THROW then
                    mode = nil
                    if value == nil then value = None end
                end
            end
        end
        local iterator = py.getiter(it)
        local T = typeof(iterator)
        local nextm = lookup(T, "__next__")
        local send = lookup(T, "send")
        local throwm = lookup(T, "throw")
        local value = None
        local mode = nil
        while true do
            local ok, v
            if mode == THROW then
                if throwm then
                    ok, v = pcall(throwm, iterator, value)
                else
                    error(value, 0)
                end
            elseif value ~= None and send then
                ok, v = pcall(send, iterator, value)
            else
                ok, v = pcall(nextm, iterator)
            end
            if not ok then
                if py.isinstance(v, Exc.StopIteration) then
                    local rv = rawget(v, "value")
                    if rv == nil then rv = None end
                    return rv
                end
                error(v, 0)
            end
            mode, value = co_yield(GENMARK, v)
            if mode ~= THROW then
                mode = nil
                if value == nil then value = None end
            end
        end
    end

    function py.gen_next(g)
        local yielded, v = gen_resume(g, nil, None)
        if yielded then return v end
        return nil
    end
    function py.gen_next_func(g)
        return function()
            local yielded, v = gen_resume(g, nil, None)
            if yielded then return v end
            return nil
        end
    end

    def(GeneratorType, "__iter__", function(g) return g end)
    def(GeneratorType, "__next__", function(g)
        local yielded, v = gen_resume(g, nil, None)
        if yielded then return v end
        local e = py.new_exc(Exc.StopIteration)
        if v ~= None then
            e.args = tuple_of({ v })
        end
        e.value = v
        error(e, 0)
    end)
    def(GeneratorType, "send", function(g, value)
        local yielded, v = gen_resume(g, nil, value)
        if yielded then return v end
        local e = py.new_exc(Exc.StopIteration)
        if v ~= None then e.args = tuple_of({ v }) end
        e.value = v
        error(e, 0)
    end)
    def(GeneratorType, "throw", function(g, typ, val)
        local e
        if py.isclass(typ) then
            if val == nil or val == None then e = typ() elseif py.isinstance(val, typ) then e = val else e = typ(val) end
        else
            e = typ
        end
        local yielded, v = gen_resume(g, THROW, e)
        if yielded then return v end
        local stop = py.new_exc(Exc.StopIteration)
        stop.value = v
        error(stop, 0)
    end, { args = { "self", "typ", "val", "tb" }, ndefaults = 2 })
    def(GeneratorType, "close", function(g)
        if g.state == "created" or g.state == "done" then
            g.state = "done"
            return None
        end
        local ok, err = pcall(gen_resume, g, THROW, py.new_exc(Exc.GeneratorExit))
        if ok then
            local yielded = err
            if yielded then throw(Exc.RuntimeError, "generator ignored GeneratorExit") end
            return None
        end
        if py.isinstance(err, Exc.GeneratorExit) or py.isinstance(err, Exc.StopIteration) then return None end
        error(err, 0)
    end)
    def(GeneratorType, "__repr__", function(g)
        local _, qual = gen_name(g)
        return sformat("<generator object %s at 0x%x>", qual, py.id(g))
    end)
    def(GeneratorType, "__name__", py.getset("__name__", function(g) local n = gen_name(g) return n end))
    def(GeneratorType, "__qualname__", py.getset("__qualname__", function(g) local _, q = gen_name(g) return q end))
    def(GeneratorType, "gi_running", py.getset("gi_running", function(g) return g.state == "running" end))
    def(GeneratorType, "gi_frame", py.getset("gi_frame", function() return None end))
    py.refresh(GeneratorType)

    P.ITEROBJ = function(x) return py.getiter(x) end

end
