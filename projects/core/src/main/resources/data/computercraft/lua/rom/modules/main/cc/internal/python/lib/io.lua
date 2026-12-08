-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's io module and the open() builtin, on the computer's file system.

Files are read whole when opened (computer files are small) and written through
the fs API. Text mode turns "\r\n" into "\n" when reading, like CPython's
universal newlines.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local def, builtin = py.def, py.builtin
    local None = py.None
    local type, getmetatable, setmetatable = type, getmetatable, setmetatable
    local ssub, sfind, sgsub = string.sub, string.find, string.gsub
    local intval = py.intval
    local list_of = py.list_of

    local M = {}

    local IOBase = py.builtin_class("_IOBase", nil, "object")
    IOBase[py.K.MOD] = "_io"
    local UnsupportedOperation = py.create_class(py.type, "UnsupportedOperation", { Exc.OSError, Exc.ValueError }, py.dict_new())
    UnsupportedOperation[py.K.MOD] = "io"

    local function oserror(cls, errno, msg, filename)
        local e = py.new_exc(cls, "[Errno %d] %s: %s", errno, msg, py.repr(filename))
        e.errno = errno
        e.strerror = msg
        e.filename = filename
        e.args = py.tuple_of({ errno, msg })
        error(e, 0)
    end

    local function check_open(self)
        if self.closed then
            if self.memory then throw(Exc.ValueError, "I/O operation on closed file") end
            throw(Exc.ValueError, "I/O operation on closed file.")
        end
    end
    local function check_readable(self)
        check_open(self)
        if not self.readable then error(py.new_exc(UnsupportedOperation, "not readable"), 0) end
    end
    local function check_writable(self)
        check_open(self)
        if not self.writable then error(py.new_exc(UnsupportedOperation, "not writable"), 0) end
    end

    local function out(self, s)
        if self.binary then return py.bytes_of(s) end
        return s
    end
    local function arg_text(self, s)
        if self.binary then
            if getmetatable(s) == py.bytes then return s.s end
            if getmetatable(s) == py.bytearray then return py.bytes_value and py.bytes_value(s) or s.s end
            throw(Exc.TypeError, "a bytes-like object is required, not '%s'", py.type_name(s))
        end
        if type(s) ~= "string" then
            throw(Exc.TypeError, "write() argument must be str, not %s", py.type_name(s))
        end
        return s
    end

    local function flush_backing(self)
        if self.path and self.dirty and fs then
            local h = fs.open(self.path, "wb")
            if h then
                h.write(self.s)
                h.close()
            end
            self.dirty = false
        end
    end

    local function make_class(name, mod)
        local T = py.builtin_class(name, { IOBase }, "object")
        T[py.K.MOD] = mod
        return T
    end
    local TextIOWrapper = make_class("TextIOWrapper", "_io")
    local BufferedReader = make_class("BufferedReader", "_io")
    local BufferedWriter = make_class("BufferedWriter", "_io")
    local BufferedRandom = make_class("BufferedRandom", "_io")
    local StringIO = make_class("StringIO", "_io")
    local BytesIO = make_class("BytesIO", "_io")

    local function new_stream(cls, fields)
        fields.s = fields.s or ""
        fields.pos = fields.pos or 0
        fields.closed = false
        return setmetatable(fields, cls)
    end

    local function do_write(self, s)
        if self.handle then
            self.handle.write(s)
            self.written = (self.written or 0) + #s
            return
        end
        local before = ssub(self.s, 1, self.pos)
        if #before < self.pos then before = before .. string.rep("\0", self.pos - #before) end
        self.s = before .. s .. ssub(self.s, self.pos + #s + 1)
        self.pos = self.pos + #s
        self.dirty = true
    end

    def(IOBase, "read", function(self, size)
        check_readable(self)
        local n = (size == nil or size == None) and -1 or intval(size)
        local s
        if n < 0 then
            s = ssub(self.s, self.pos + 1)
            self.pos = #self.s
        else
            s = ssub(self.s, self.pos + 1, self.pos + n)
            self.pos = self.pos + #s
        end
        return out(self, s)
    end, { args = { "self", "size" }, ndefaults = 1 })
    def(IOBase, "readline", function(self, size)
        check_readable(self)
        local n = (size == nil or size == None) and -1 or intval(size)
        local nl = sfind(self.s, "\n", self.pos + 1, true)
        local stop = nl or #self.s
        if n >= 0 and self.pos + n < stop then stop = self.pos + n end
        local s = ssub(self.s, self.pos + 1, stop)
        self.pos = stop
        return out(self, s)
    end, { args = { "self", "size" }, ndefaults = 1 })
    def(IOBase, "readlines", function(self, hint)
        check_readable(self)
        local lines = {}
        local total = 0
        local limit = (hint == nil or hint == None) and -1 or intval(hint)
        while self.pos < #self.s do
            local nl = sfind(self.s, "\n", self.pos + 1, true) or #self.s
            local line = ssub(self.s, self.pos + 1, nl)
            self.pos = nl
            lines[#lines + 1] = out(self, line)
            total = total + #line
            if limit > 0 and total >= limit then break end
        end
        return list_of(lines)
    end, { args = { "self", "hint" }, ndefaults = 1 })
    def(IOBase, "write", function(self, s)
        check_writable(self)
        local text = arg_text(self, s)
        do_write(self, text)
        return #text
    end)
    def(IOBase, "writelines", function(self, lines)
        check_writable(self)
        for _, line in py.iterate(lines) do do_write(self, arg_text(self, line)) end
        return None
    end)
    def(IOBase, "seek", function(self, offset, whence)
        check_open(self)
        local o = intval(offset)
        local w = (whence == nil) and 0 or intval(whence)
        if self.handle then error(py.new_exc(UnsupportedOperation, "seek on a write-only file"), 0) end
        if w == 0 then
            if o < 0 then throw(Exc.ValueError, "negative seek position %d", o) end
            self.pos = o
        elseif w == 1 then
            self.pos = math.max(0, self.pos + o)
        elseif w == 2 then
            self.pos = math.max(0, #self.s + o)
        else
            throw(Exc.ValueError, "invalid whence (%d, should be 0, 1 or 2)", w)
        end
        return self.pos
    end, { args = { "self", "offset", "whence" }, ndefaults = 1 })
    def(IOBase, "tell", function(self)
        check_open(self)
        if self.handle then return self.written or 0 end
        return self.pos
    end)
    def(IOBase, "truncate", function(self, size)
        check_writable(self)
        local n = (size == nil or size == None) and self.pos or intval(size)
        self.s = ssub(self.s, 1, n)
        self.dirty = true
        return n
    end, { args = { "self", "size" }, ndefaults = 1 })
    def(IOBase, "flush", function(self)
        check_open(self)
        if self.handle and self.handle.flush then self.handle.flush() end
        flush_backing(self)
        return None
    end)
    def(IOBase, "close", function(self)
        if self.closed then return None end
        if self.handle then
            self.handle.close()
            self.handle = nil
        end
        flush_backing(self)
        self.closed = true
        return None
    end)
    def(IOBase, "closed", py.getset("closed", function(self) return self.closed end))
    def(IOBase, "readable", function(self) check_open(self) return self.readable == true end)
    def(IOBase, "writable", function(self) check_open(self) return self.writable == true end)
    def(IOBase, "seekable", function(self) check_open(self) return self.handle == nil end)
    def(IOBase, "isatty", function(self) check_open(self) return false end)
    def(IOBase, "fileno", function() error(py.new_exc(UnsupportedOperation, "fileno"), 0) end)
    def(IOBase, "__enter__", function(self) check_open(self) return self end)
    def(IOBase, "__exit__", function(self)
        py.callmethod(self, "close")
        return None
    end, { args = { "self" }, vararg = "args" })
    def(IOBase, "__iter__", function(self) check_open(self) return self end)
    def(IOBase, "__next__", function(self)
        check_readable(self)
        if self.pos >= #self.s then throw(Exc.StopIteration) end
        return py.callmethod(self, "readline")
    end)
    def(IOBase, "name", py.getset("name", function(self) return self.name or None end))
    def(IOBase, "mode", py.getset("mode", function(self) return self.mode or None end))
    def(IOBase, "encoding", py.getset("encoding", function(self) return self.binary and None or "UTF-8" end))
    def(IOBase, "newlines", py.getset("newlines", function() return None end))
    py.refresh(IOBase)

    def(TextIOWrapper, "__repr__", function(self)
        return "<_io.TextIOWrapper name=" .. py.repr(self.name) .. " mode=" .. py.repr(self.mode) .. " encoding='UTF-8'>"
    end)
    for _, T in ipairs({ BufferedReader, BufferedWriter, BufferedRandom }) do
        def(T, "__repr__", function(self) return "<_io." .. T[py.K.NAME] .. " name=" .. py.repr(self.name) .. ">" end)
    end
    def(StringIO, "getvalue", function(self) check_open(self) return self.s end)
    def(BytesIO, "getvalue", function(self) check_open(self) return py.bytes_of(self.s) end)
    def(StringIO, "__new__", function(cls) return new_stream(cls, { readable = true, writable = true, memory = true }) end,
        { args = { "cls" }, vararg = "args", kwarg = "kwargs", static = true })
    def(StringIO, "__init__", function(self, initial, newline)
        local kw = py.take_kw()
        if kw and kw.initial_value ~= nil then initial = kw.initial_value end
        if initial ~= nil and initial ~= None then
            if type(initial) ~= "string" then
                throw(Exc.TypeError, "initial_value must be str or None, not %s", py.type_name(initial))
            end
            self.s = initial
        else
            self.s = ""
        end
        self.pos = 0
        return None
    end, { args = { "self", "initial_value", "newline" }, ndefaults = 2 })
    def(StringIO, "__repr__", function(self) return py.default_repr(self) end)
    def(BytesIO, "__new__", function(cls) return new_stream(cls, { readable = true, writable = true, binary = true, memory = true }) end,
        { args = { "cls" }, vararg = "args", kwarg = "kwargs", static = true })
    def(BytesIO, "__init__", function(self, initial)
        local kw = py.take_kw()
        if kw and kw.initial_bytes ~= nil then initial = kw.initial_bytes end
        if initial ~= nil and initial ~= None then
            if getmetatable(initial) ~= py.bytes then
                throw(Exc.TypeError, "a bytes-like object is required, not '%s'", py.type_name(initial))
            end
            self.s = initial.s
        else
            self.s = ""
        end
        self.pos = 0
        return None
    end, { args = { "self", "initial_bytes" }, ndefaults = 1 })
    for _, T in ipairs({ TextIOWrapper, BufferedReader, BufferedWriter, BufferedRandom, StringIO, BytesIO }) do py.refresh(T) end

    local function resolve(path)
        if ssub(path, 1, 1) == "/" then return path end
        local dir = (shell and shell.dir and shell.dir()) or ""
        if dir == "" then return "/" .. path end
        return "/" .. dir .. "/" .. path
    end
    py.resolve_path = resolve

    local function open(file, mode, buffering, encoding, errors, newline, closefd, opener)
        if type(file) ~= "string" then
            if getmetatable(file) == py.bytes then file = file.s
            else throw(Exc.TypeError, "expected str, bytes or os.PathLike object, not %s", py.type_name(file)) end
        end
        mode = (mode == nil or mode == None) and "r" or mode
        if type(mode) ~= "string" then throw(Exc.TypeError, "open() argument 'mode' must be str, not %s", py.type_name(mode)) end
        local kind = nil
        local binary, text, plus = false, false, false
        for c in mode:gmatch(".") do
            if c == "r" or c == "w" or c == "a" or c == "x" then
                if kind then throw(Exc.ValueError, "must have exactly one of create/read/write/append mode") end
                kind = c
            elseif c == "b" then binary = true
            elseif c == "t" then text = true
            elseif c == "+" then plus = true
            else throw(Exc.ValueError, "invalid mode: '%s'", mode) end
        end
        if not kind then throw(Exc.ValueError, "Must have exactly one of create/read/write/append mode and at most one plus") end
        if binary and text then throw(Exc.ValueError, "can't have text and binary mode at once") end
        if binary and encoding ~= nil and encoding ~= None then throw(Exc.ValueError, "binary mode doesn't take an encoding argument") end
        if not fs then throw(Exc.OSError, "this computer has no file system") end
        local path = resolve(file)
        local exists = fs.exists(path)
        if exists and fs.isDir(path) then oserror(Exc.IsADirectoryError, 21, "Is a directory", file) end
        local cls = binary and (plus and BufferedRandom or (kind == "r" and BufferedReader or BufferedWriter)) or TextIOWrapper
        local stream = new_stream(cls, {
            name = file, mode = mode, binary = binary, readable = kind == "r" or plus, writable = kind ~= "r" or plus,
        })
        local translate = not binary and (newline == nil or newline == None)
        if kind == "r" or plus and kind ~= "w" then
            if not exists then
                if kind == "r" or kind == "a" and false then oserror(Exc.FileNotFoundError, 2, "No such file or directory", file) end
            end
            if exists then
                local h = fs.open(path, "rb")
                if not h then oserror(Exc.PermissionError, 13, "Permission denied", file) end
                local data = h.readAll() or ""
                h.close()
                if translate then data = sgsub(data, "\r\n?", "\n") end
                stream.s = data
            end
        end
        if kind == "x" and exists then oserror(Exc.FileExistsError, 17, "File exists", file) end
        if kind ~= "r" then
            if fs.isReadOnly(path) then oserror(Exc.PermissionError, 13, "Permission denied", file) end
            local parent = fs.getDir(path)
            if parent ~= "" and not fs.exists(parent) then oserror(Exc.FileNotFoundError, 2, "No such file or directory", file) end
            if plus then
                stream.path = path
                if kind == "w" or kind == "x" then
                    stream.s = ""
                    stream.dirty = true
                end
                if kind == "a" then stream.pos = #stream.s end
                flush_backing(stream)
            else
                local h = fs.open(path, kind == "a" and "ab" or "wb")
                if not h then oserror(Exc.PermissionError, 13, "Permission denied", file) end
                stream.handle = h
            end
        end
        return stream
    end
    M.open = builtin("open", open, {
        args = { "file", "mode", "buffering", "encoding", "errors", "newline", "closefd", "opener" }, ndefaults = 7,
    })
    py.open = M.open

    M.IOBase, M.RawIOBase, M.BufferedIOBase, M.TextIOBase = IOBase, IOBase, IOBase, IOBase
    M.TextIOWrapper, M.BufferedReader, M.BufferedWriter, M.BufferedRandom = TextIOWrapper, BufferedReader, BufferedWriter, BufferedRandom
    M.StringIO, M.BytesIO, M.FileIO = StringIO, BytesIO, BufferedRandom
    M.UnsupportedOperation = UnsupportedOperation
    M.SEEK_SET, M.SEEK_CUR, M.SEEK_END = 0, 1, 2
    M.DEFAULT_BUFFER_SIZE = 8192
    return py.lua_module("io", M)
end
