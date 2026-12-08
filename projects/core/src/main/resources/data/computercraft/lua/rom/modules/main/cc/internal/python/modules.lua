-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Modules for the Python runtime: module objects, globals and builtins,
imports (of the standard library, the computer's APIs and .py files), `sys`,
and the entry point of compiled chunks.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local K = py.K
    local FLAGS = K.FLAGS
    local type, getmetatable, setmetatable, rawget, rawset, error, pcall, xpcall, tostring, pairs = type, getmetatable, setmetatable, rawget, rawset, error, pcall, xpcall, tostring, pairs
    local sformat, ssub, sfind, sgsub, smatch = string.format, string.sub, string.find, string.gsub, string.match
    local Exc, throw = py.Exc, py.throw
    local None = py.None
    local def, builtin = py.def, py.builtin
    local ModuleType = py.module
    local B = py.builtins
    local list_of, tuple_of = py.list_of, py.tuple_of

    local BUILTINS = {}
    for k, v in pairs(B) do BUILTINS[k] = v end
    local function builtin_missing(_, k)
        local e = py.new_exc(Exc.NameError, "name '%s' is not defined", tostring(k))
        e.name = k
        error(e, 0)
    end
    setmetatable(BUILTINS, { __index = builtin_missing })
    py.BUILTINS = BUILTINS

    local GMETA = { __index = BUILTINS }
    py.GMETA = GMETA

    local function new_globals(name, file)
        local G = setmetatable({}, GMETA)
        rawset(G, "__name__", name)
        rawset(G, "__doc__", None)
        rawset(G, "__package__", None)
        rawset(G, "__loader__", None)
        rawset(G, "__spec__", None)
        if file then rawset(G, "__file__", file) end
        rawset(G, "__builtins__", py.builtins_module)
        return G
    end
    py.new_globals = new_globals

    P.DELG = function(G, name)
        if rawget(G, name) == nil then throw(Exc.NameError, "name '%s' is not defined", name) end
        rawset(G, name, nil)
    end

    local MODULES = {}
    py.MODULES = MODULES

    local function new_module(G)
        return setmetatable({ G }, ModuleType)
    end
    py.new_module = new_module

    local function lua_module(name, attrs)
        local G = setmetatable({}, GMETA)
        for k, v in pairs(attrs) do rawset(G, k, v) end
        rawset(G, "__name__", name)
        if rawget(G, "__doc__") == nil then rawset(G, "__doc__", None) end
        return new_module(G)
    end
    py.lua_module = lua_module

    local LAZY = {}
    py.MODULE_LAZY = LAZY
    local function lazy_attr(m, k)
        local lazy = rawget(m[1], LAZY)
        if lazy == nil or type(k) ~= "string" then return nil end
        local v = lazy(k)
        if v ~= nil then rawset(m[1], k, v) end
        return v
    end

    ModuleType[FLAGS].module = true
    function py.module_getattr(m, k)
        local v = rawget(m[1], k)
        if v ~= nil then return v end
        if k == "__dict__" then return py.module_dict(m) end
        v = lazy_attr(m, k)
        if v ~= nil then return v end
        local ga = rawget(m[1], "__getattr__")
        if ga then return ga(k) end
        py.attr_error(m, k)
    end
    function py.module_dict(m)
        local d = py.dict_new()
        for k, v in pairs(m[1]) do if type(k) == "string" then py.dict_set(d, k, v) end end
        return d
    end
    def(ModuleType, "__dict__", py.getset("__dict__", function(m) return py.module_dict(m) end))
    def(ModuleType, "__repr__", function(m)
        local G = m[1]
        local name = rawget(G, "__name__")
        local file = rawget(G, "__file__")
        if rawget(G, "__builtin__") then return sformat("<module '%s' (built-in)>", tostring(name)) end
        if file then return sformat("<module '%s' from '%s'>", tostring(name), tostring(file)) end
        return sformat("<module '%s'>", tostring(name))
    end)
    def(ModuleType, "__dir__", function(m)
        local names = {}
        for k in pairs(m[1]) do if type(k) == "string" then names[#names + 1] = k end end
        table.sort(names)
        return list_of(names)
    end)
    def(ModuleType, "__new__", function(_, name, doc)
        local G = new_globals(name)
        if doc ~= nil then rawset(G, "__doc__", doc) end
        return new_module(G)
    end, { args = { "cls", "name", "doc" }, ndefaults = 1, static = true })
    def(ModuleType, "__init__", function() return None end, { args = { "self" }, vararg = "args" })
    py.refresh(ModuleType)

    local old_setattr = py.setattr_slow
    py.setattr_slow = function(o, k, v)
        if type(o) == "table" and getmetatable(o) == ModuleType then
            rawset(o[1], k, v)
            return
        end
        return old_setattr(o, k, v)
    end
    local old_delattr = py.object_delattr
    py.object_delattr = function(o, k)
        if getmetatable(o) == ModuleType then
            if rawget(o[1], k) == nil then py.attr_error(o, k) end
            rawset(o[1], k, nil)
            return
        end
        return old_delattr(o, k)
    end

    py.builtins_module = new_module(BUILTINS)
    rawset(BUILTINS, "__name__", "builtins")
    rawset(BUILTINS, "__builtin__", true)
    MODULES.builtins = py.builtins_module

    P.chunk = function(body, chunkname, names, mode, G, ...)
        py.python_chunks[chunkname] = names
        py.module_bodies[body] = true
        if G ~= nil then return body(G, ...) end
        return py.run_standalone(body, chunkname)
    end

    function py.file_of(chunkname)
        local c = ssub(chunkname, 1, 1)
        if c == "@" or c == "=" then return ssub(chunkname, 2) end
        return chunkname
    end

    local function reset_state()
        py.R[1] = py.R.limit - 1
        py.R.exc = nil
        py.R.kw = nil
    end
    py.reset_state = reset_state

    local function run_atexit()
        local am = MODULES.atexit
        if not am then return end
        local run = rawget(am[1], "_run_exitfuncs")
        reset_state()
        local ok, e = xpcall(run, py.tryhandler)
        if not ok then
            py.write_err("Error in atexit._run_exitfuncs:\n" .. py.format_exception(e))
            py.flush_err()
        end
    end

    function py.run_main(body, G)
        reset_state()
        local ok, e = xpcall(body, py.tryhandler, G)
        if ok then
            run_atexit()
            py.flush_err()
            return true
        end
        local r1, r2, r3 = py.report(e)
        run_atexit()
        return r1, r2, r3
    end

    function py.report(e)
        if py.isinstance(e, Exc.SystemExit) then
            local code = rawget(e, "code")
            if code == nil or code == None or code == 0 or code == false then
                py.flush_err()
                return true, 0
            end
            if type(code) == "number" or code == true then
                py.flush_err()
                return false, code
            end
            py.write_err(py.str(code) .. "\n")
            py.flush_err()
            return false, 1
        end
        local lua_error = rawget(e, "lua_error")
        if lua_error and (lua_error == "Terminated" or rawget(e, "fatal")) then
            py.flush_err()
            return false, 1, lua_error
        end
        py.write_err(py.format_exception(e))
        py.flush_err()
        return false, 1
    end

    function py.run_standalone(body, chunkname)
        local file = py.file_of(chunkname)
        local G = new_globals("__main__", file)
        MODULES.__main__ = new_module(G)
        local ok, _, lua_error = py.run_main(body, G)
        if not ok then
            if lua_error then error(lua_error, 0) end
            error("Python program failed", 0)
        end
        return true
    end

    local STDLIB = {}
    for name in ("__future__ _collections _collections_abc _functools _json _pyinspect _sre abc atexit base64 binascii bisect "
        .. "calendar cmath collections collections.abc contextlib copy dataclasses datetime enum errno fnmatch fractions "
        .. "functools gc glob hashlib heapq inspect io itertools json keyword math numbers operator os os.path platform "
        .. "posixpath pprint queue random re reprlib secrets shlex shutil statistics string struct textwrap threading "
        .. "time traceback types typing uuid warnings weakref cc.devices"):gmatch("%S+") do
        STDLIB[name] = true
    end
    py.STDLIB = STDLIB

    local CC_APIS = {
        term = true, turtle = true, fs = true, peripheral = true, redstone = true, rs = true, rednet = true, colors = true,
        colours = true, keys = true, textutils = true, gps = true, settings = true, disk = true, parallel = true,
        paintutils = true, window = true, vector = true, pocket = true, commands = true, multishell = true, shell = true,
        http = true, help = true, io = false, bit32 = true,
    }
    py.CC_APIS = CC_APIS

    local CC_ONLY = { clipboard = true }
    local function cc_api_name(name)
        if not smatch(name, "^cc%.") then return false end
        local api = ssub(name, 4)
        return CC_APIS[api] or CC_ONLY[api] or false
    end

    local sys_path = list_of({})
    py.sys_path = sys_path

    py.read_file = function(path)
        if not fs then return nil end
        if ssub(path, 1, 1) ~= "/" then path = "/" .. path end
        if not fs.exists(path) or fs.isDir(path) then return nil end
        local h = fs.open(path, "r")
        if not h then return nil end
        local text = h.readAll()
        h.close()
        return text
    end
    py.is_dir = function(path)
        if not fs then return false end
        return fs.isDir(path)
    end

    local function join(dir, name)
        if dir == "" or dir == "." then return name end
        if ssub(dir, -1) == "/" then return dir .. name end
        return dir .. "/" .. name
    end

    local function find_source(name)
        local rel = sgsub(name, "%.", "/")
        for i = 1, #sys_path do
            local dir = sys_path[i]
            if type(dir) == "string" then
                local file = join(dir, rel .. ".py")
                local text = py.read_file(file)
                if text then return file, text, false end
                local init = join(dir, rel .. "/__init__.py")
                text = py.read_file(init)
                if text then return init, text, true end
            end
        end
        return nil
    end

    local function load_compiled(lua, chunkname)
        local fn, err = load(lua, chunkname, "t", _ENV)
        if fn then return fn end
        local message, limit = require("cc.internal.lang_load").explain(err)
        if limit then throw(Exc.SystemError, "%s", message) end
        throw(Exc.SystemError, "could not load compiled code: %s", tostring(err))
    end
    py.load_compiled = load_compiled

    function py.exec_module(name, file, text, ispackage)
        local lang = require "cc.internal.lang"
        local chunkname = "@" .. ((ssub(file, 1, 1) == "/" or ssub(file, 1, 1) == "<") and file or "/" .. file)
        local lua, problems = require("cc.internal.lang_breathe").compile(lang, "python", text, chunkname)
        if not lua then
            py.raise_syntax_error(problems, file, text)
        end
        py.sources[ssub(chunkname, 2)] = text
        local fn = load_compiled(lua, chunkname)
        local G = new_globals(name, ssub(chunkname, 2))
        if ispackage then
            rawset(G, "__path__", list_of({ smatch(file, "^(.*)/[^/]*$") or "" }))
            rawset(G, "__package__", name)
        else
            rawset(G, "__package__", smatch(name, "^(.*)%.[^.]*$") or "")
        end
        local module = new_module(G)
        MODULES[name] = module
        local ok, e = pcall(fn, G, name)
        if not ok then
            MODULES[name] = nil
            error(e, 0)
        end
        return module
    end

    function py.raise_syntax_error(problems, file, text, eval_eof)
        local p = problems and problems[1]
        local msg = p and p.message or "invalid syntax"
        local kind = smatch(msg, "^(%a+Error): ") or "SyntaxError"
        msg = sgsub(msg, "^%a+Error: ", "")
        local line = p and p.line or 1
        local col = p and p.column or 1
        local lines = {}
        for l in ((text or "") .. "\n"):gmatch("([^\n]*)\n") do lines[#lines + 1] = l end
        local cls = Exc[kind] or Exc.SyntaxError
        local endcol = p and p.end_column or col + 1
        if p and p.end_line and p.end_line ~= line then endcol = col + 1 end
        local source_line = (lines[line] or "") .. "\n"
        if col > #(lines[line] or "") then endcol = col end
        if sfind(msg, "was never closed$") then endcol = 0 end
        if eval_eof then
            source_line = lines[line] or ""
            if col > #source_line then col, endcol = 0, 0 end
        end
        local e = setmetatable({}, cls)
        e.args = tuple_of({ msg, tuple_of({ file, line, col, source_line, line, endcol }) })
        e.msg, e.filename, e.lineno, e.offset, e.text = msg, file, line, col, source_line
        e.end_lineno, e.end_offset = line, endcol
        e.print_file_and_line = None
        error(e, 0)
    end

    function py.python_source_module(name, source)
        local file = "<python>/" .. sgsub(name, "%.", "/") .. ".py"
        py.sources[file] = source
        local m = py.exec_module(name, file, source, false)
        rawset(m[1], "__file__", nil)
        return m
    end

    local function module_not_found(name)
        local e = py.new_exc(Exc.ModuleNotFoundError, "No module named '%s'", name)
        e.name = name
        e.path = None
        e.msg = "No module named '" .. name .. "'"
        error(e, 0)
    end

    local import_module
    local loading = {}

    import_module = function(name)
        local m = MODULES[name]
        if m then return m end
        local parent = smatch(name, "^(.*)%.[^.]+$")
        local parentModule
        if parent and not STDLIB[name] and not cc_api_name(name) then
            parentModule = import_module(parent)
            m = MODULES[name]
            if m then return m end
        end
        if STDLIB[name] then
            local libname = sgsub(name, "%.", "_")
            local ok, loader = pcall(require, "cc.internal.python.lib." .. libname)
            if not ok and (type(loader) ~= "string" or not sfind(loader, "not found", 1, true)) then error(loader, 0) end
            if ok and type(loader) == "function" then
                loading[name] = true
                local lok, lres = pcall(loader, py)
                loading[name] = nil
                if not lok then error(lres, 0) end
                m = lres
                MODULES[name] = m
                if parent and not loading[parent] then
                    local pm = import_module(parent)
                    rawset(pm[1], smatch(name, "[^.]+$"), m)
                end
                return m
            end
        end
        if name == "cc" or name == "lua" or CC_APIS[name] or cc_api_name(name) then
            m = py.cc_module(name)
            if m then
                MODULES[name] = m
                return m
            end
        end
        local file, text, ispackage = find_source(name)
        if file then
            m = py.exec_module(name, file, text, ispackage)
            if parentModule then rawset(parentModule[1], smatch(name, "[^.]+$"), m) end
            return m
        end
        module_not_found(name)
    end
    py.import_module = import_module

    local function resolve_name(G, name, level)
        if level == 0 then return name end
        local package = rawget(G, "__package__")
        if package == nil or package == None then
            local modname = rawget(G, "__name__") or "__main__"
            if rawget(G, "__path__") then package = modname else package = smatch(modname, "^(.*)%.[^.]*$") or "" end
        end
        if package == "" or package == None then
            throw(Exc.ImportError, "attempted relative import with no known parent package")
        end
        local base = package
        for _ = 2, level do
            base = smatch(base, "^(.*)%.[^.]*$")
            if not base then throw(Exc.ImportError, "attempted relative import beyond top-level package") end
        end
        if name == "" then return base end
        return base .. "." .. name
    end

    P.IMPORT = function(G, name, fromlist, level, want)
        local absname = resolve_name(G, name, level or 0)
        local m = import_module(absname)
        if fromlist then
            for i = 1, #fromlist do
                local item = fromlist[i]
                if item ~= "*" and rawget(m[1], item) == nil and rawget(m[1], "__path__") then
                    pcall(import_module, absname .. "." .. item)
                end
            end
            return m
        end
        if want then return m end
        local top = smatch(absname, "^[^.]+")
        return MODULES[top] or m
    end

    P.IMPORTFROM = function(m, name)
        local v
        if getmetatable(m) == ModuleType then
            v = rawget(m[1], name)
            if v == nil then v = lazy_attr(m, name) end
            if v == nil then
                local ga = rawget(m[1], "__getattr__")
                if ga then v = ga(name) end
            end
        else
            v = py.getattr_or_nil(m, name)
        end
        if v == nil then
            local modname = getmetatable(m) == ModuleType and rawget(m[1], "__name__") or "?"
            local file = getmetatable(m) == ModuleType and rawget(m[1], "__file__")
            local e
            if file then
                e = py.new_exc(Exc.ImportError, "cannot import name '%s' from '%s' (%s)", name, tostring(modname), tostring(file))
            else
                e = py.new_exc(Exc.ImportError, "cannot import name '%s' from '%s' (unknown location)", name, tostring(modname))
            end
            e.name = modname
            error(e, 0)
        end
        return v
    end

    P.IMPORTSTAR = function(G, m)
        local src = m[1]
        local all = rawget(src, "__all__")
        if all ~= nil then
            for _, name in py.iterate(all) do rawset(G, name, py.getattr(m, name)) end
            return
        end
        for k, v in pairs(src) do
            if type(k) == "string" and ssub(k, 1, 1) ~= "_" then rawset(G, k, v) end
        end
    end

    B.__import__ = builtin("__import__", function(name, globals, locals, fromlist, level)
        local G = (globals ~= nil and globals ~= None and getmetatable(globals) == py.dict) and {} or {}
        local list = nil
        if fromlist ~= nil and fromlist ~= None and py.truth(fromlist) then list = py.to_array(fromlist) end
        return P.IMPORT(G, name, list, level and py.intval(level) or 0, false)
    end, { args = { "name", "globals", "locals", "fromlist", "level" }, ndefaults = 4 })
    BUILTINS.__import__ = B.__import__

    P.DISPLAY = function(v)
        if v == None then return end
        py.write_out(py.repr(v) .. "\n")
        rawset(BUILTINS, "_", v)
    end

    function py.locals_dict(level)
        local d = py.dict_new()
        local i = 1
        while true do
            local name, value = debug.getlocal(level + 1, i)
            if name == nil then break end
            if ssub(name, 1, 1) ~= "(" and not smatch(name, "^_[tkvabdcnr]%d*$") and name ~= "_d" and name ~= "_kw" and name ~= "_r" and name ~= "_it" and name ~= "_res" and name ~= "_n" and value ~= nil then
                local pyname = smatch(name, "^v_(.*)$") or name
                pyname = sgsub(pyname, "_+$", function(s) return #s > 0 and "" or s end)
                if smatch(name, "^[%a_][%w_]*$") then py.dict_set(d, name, value) end
            end
            i = i + 1
        end
        return d
    end

    function py.current_globals()
        for level = 3, 50 do
            local info = debug.getinfo(level, "f")
            if not info then break end
            if py.module_bodies[info.func] then
                local _, G = debug.getlocal(level, 1)
                if type(G) == "table" then return G end
            end
        end
        return MODULES.__main__ and MODULES.__main__[1]
    end

    B.globals = builtin("globals", function()
        local G = py.current_globals()
        return py.globals_dict(G)
    end)

    local GlobalsDict = py.builtin_class("dict", { py.dict }, "dict")
    function py.globals_dict(G)
        local d = setmetatable({ {}, {}, {}, 0, 0 }, GlobalsDict)
        d.G = G
        for k, v in pairs(G) do if type(k) == "string" then py.dict_set(d, k, v) end end
        return d
    end
    def(GlobalsDict, "__setitem__", function(self, k, v)
        py.dict_set(self, k, v)
        if type(k) == "string" then rawset(self.G, k, v) end
    end)
    def(GlobalsDict, "__delitem__", function(self, k)
        if py.dict_del(self, k) == nil then py.key_error(k) end
        if type(k) == "string" then rawset(self.G, k, nil) end
    end)
    def(GlobalsDict, "update", function(self, other)
        py.dict_update(self, other)
        for k, v in py.dict_iter_kv(self) do if type(k) == "string" then rawset(self.G, k, v) end end
        return None
    end)
    def(GlobalsDict, "__repr__", py.dict[1].__repr__)
    py.refresh(GlobalsDict)

    B.locals = builtin("locals", function()
        local d = py.locals_dict(2)
        return d
    end)
    P.LOCALS = function(names, ...)
        local d = py.dict_new()
        for i = 1, #names do
            local v = select(i, ...)
            if v ~= nil then py.dict_set(d, names[i], v) end
        end
        return d
    end
    P.GLOBALS = function(G) return py.globals_dict(G) end
    P.DIRLOCALS = function(d)
        local names = {}
        for k in py.dict_iter_kv(d) do names[#names + 1] = k end
        table.sort(names)
        return list_of(names)
    end

    local function run_source(source, G, mode, filename, locals)
        local lang = require "cc.internal.lang"
        if getmetatable(source) == py.bytes then source = source.s end
        if type(source) ~= "string" then
            if type(source) == "table" and source.code_lua then
                local fn = source.code_fn
                return fn(G)
            end
            throw(Exc.TypeError, "%s() arg 1 must be a string, bytes or code object", mode == "eval" and "eval" or "exec")
        end
        local eval_eof = mode == "eval" and not sfind(source, "\n%s*$")
        if mode == "eval" then source = sgsub(sgsub(source, "^[ \t]+", ""), "%s+$", "") end
        local chunkname = "=" .. (filename or "<string>")
        local lua, problems = require("cc.internal.lang_breathe").compile(lang, "python", source, chunkname .. "|" .. mode)
        if not lua then py.raise_syntax_error(problems, filename or "<string>", source, eval_eof) end
        local fn = py.load_compiled(lua, chunkname)
        return fn(G)
    end
    py.run_source = run_source

    local function globals_of(g)
        if g == nil or g == None then return py.current_globals() end
        if getmetatable(g) == GlobalsDict then return g.G end
        if getmetatable(g) == py.dict then
            local G = setmetatable({}, GMETA)
            for k, v in py.dict_iter_kv(g) do if type(k) == "string" then rawset(G, k, v) end end
            if rawget(G, "__builtins__") == nil then rawset(G, "__builtins__", py.builtins_module) end
            return G, g
        end
        throw(Exc.TypeError, "globals must be a dict")
    end

    local function copy_back(G, d)
        if not d then return end
        for k, v in pairs(G) do if type(k) == "string" then py.dict_set(d, k, v) end end
    end

    B.eval = builtin("eval", function(source, globals, locals)
        local G, d = globals_of(globals)
        if (globals == nil or globals == None) and (locals == nil or locals == None) then
            local loc = py.locals_dict(2)
            if py.dict_len(loc) > 0 then
                local G2 = setmetatable({}, { __index = G, __newindex = G })
                for k, v in py.dict_iter_kv(loc) do rawset(G2, k, v) end
                G = G2
            end
        elseif locals ~= nil and locals ~= None then
            local G2 = setmetatable({}, { __index = G, __newindex = G })
            for _, k in py.iterate(locals) do rawset(G2, k, py.getitem(locals, k)) end
            G = G2
        end
        local r = run_source(source, G, "eval", nil, locals)
        copy_back(G, d)
        return r
    end, { args = { "source", "globals", "locals" }, ndefaults = 2 })
    B.exec = builtin("exec", function(source, globals, locals)
        local G, d = globals_of(globals)
        if locals ~= nil and locals ~= None then
            local G2 = setmetatable({}, { __index = G })
            for _, k in py.iterate(locals) do rawset(G2, k, py.getitem(locals, k)) end
            run_source(source, G2, "exec", nil, locals)
            for k, v in pairs(G2) do if type(k) == "string" then py.setitem(locals, k, v) end end
            return None
        end
        run_source(source, G, "exec", nil, locals)
        copy_back(G, d)
        return None
    end, { args = { "source", "globals", "locals" }, ndefaults = 2 })
    B.compile = builtin("compile", function(source, filename, mode)
        local lang = require "cc.internal.lang"
        if getmetatable(source) == py.bytes then source = source.s end
        local chunkname = "=" .. py.str(filename)
        local lua, problems = require("cc.internal.lang_breathe").compile(lang, "python", source, chunkname .. "|" .. py.str(mode))
        if not lua then py.raise_syntax_error(problems, py.str(filename), source, py.str(mode) == "eval" and not sfind(source, "\n%s*$")) end
        local fn = py.load_compiled(lua, chunkname)
        local CodeObj = py.code_type
        return setmetatable({ code_lua = lua, code_fn = fn, co_filename = filename, co_name = "<module>" }, CodeObj)
    end, { args = { "source", "filename", "mode", "flags", "dont_inherit", "optimize" }, ndefaults = 3 })
    py.code_type = py.builtin_class("code", nil, "object")
    for _, name in ipairs({ "__import__", "globals", "locals", "eval", "exec", "compile" }) do BUILTINS[name] = B[name] end

    local StdStream = py.builtin_class("TextIOWrapper", nil, "object")
    local function stream(name, writer)
        local s = setmetatable({ name = name, writer = writer }, StdStream)
        return s
    end
    def(StdStream, "write", function(self, text)
        if type(text) ~= "string" then
            throw(Exc.TypeError, "write() argument must be str, not %s", py.type_name(text))
        end
        self.writer(text)
        return #text
    end)
    def(StdStream, "writelines", function(self, lines)
        for _, l in py.iterate(lines) do self.writer(l) end
        return None
    end)
    def(StdStream, "flush", function() return None end)
    def(StdStream, "isatty", function() return true end)
    def(StdStream, "fileno", function(self) return self.name == "<stdin>" and 0 or (self.name == "<stdout>" and 1 or 2) end)
    def(StdStream, "readline", function()
        local line = py.read_line()
        if line == nil then return "" end
        return line .. "\n"
    end)
    def(StdStream, "read", function()
        local lines = {}
        while true do
            local line = py.read_line()
            if line == nil then break end
            lines[#lines + 1] = line .. "\n"
        end
        return table.concat(lines)
    end)
    def(StdStream, "__iter__", function(self)
        return py.make_iterator(function()
            local line = py.read_line()
            if line == nil then return nil end
            return line .. "\n"
        end, "stdin_iterator")
    end)
    def(StdStream, "__repr__", function(self) return sformat("<_io.TextIOWrapper name='%s' mode='%s' encoding='utf-8'>", self.name, self.name == "<stdin>" and "r" or "w") end)
    def(StdStream, "__enter__", function(self) return self end)
    def(StdStream, "__exit__", function() return None end)
    py.refresh(StdStream)
    py.stdout_obj = stream("<stdout>", function(t) py.write_out(t) end)
    py.stderr_obj = stream("<stderr>", function(t) py.write_err(t) end)
    py.stdin_obj = stream("<stdin>", function() throw(Exc.OSError, "not writable") end)

    local function make_sys()
        local sys = {}
        sys.argv = list_of({ "" })
        sys.path = sys_path
        sys.stdout = py.stdout_obj
        sys.stderr = py.stderr_obj
        sys.stdin = py.stdin_obj
        sys.__stdout__, sys.__stderr__, sys.__stdin__ = sys.stdout, sys.stderr, sys.stdin
        sys.exit = builtin("exit", py.sys_exit, { args = { "status" }, ndefaults = 1 })
        sys.maxsize = py.big.from_digits(false, "9223372036854775807", 10)
        sys.maxunicode = 1114111
        sys.version = "3.10.11 (CC: Tweaked)"
        sys.platform = "computercraft"
        sys.byteorder = "little"
        sys.executable = ""
        sys.copyright = ""
        sys.api_version = 1013
        sys.hexversion = 50989552
        sys.implementation = py.simple_namespace({ name = "cc-python", version = tuple_of({ 3, 10, 11, "final", 0 }) })
        local vi = tuple_of({ 3, 10, 11, "final", 0 })
        sys.version_info = py.named_tuple_value("sys.version_info", { "major", "minor", "micro", "releaselevel", "serial" }, vi)
        sys.modules = setmetatable({ py = py }, py.ModulesDictType)
        sys.setrecursionlimit = builtin("setrecursionlimit", function(n)
            local v = py.intval(n)
            if v == nil then throw(Exc.TypeError, "'%s' object cannot be interpreted as an integer", py.type_name(n)) end
            if v < 1 then throw(Exc.ValueError, "recursion limit must be greater or equal than 1") end
            if v > 20000 then v = 20000 end
            py.R[1] = py.R[1] + (v - py.R.limit)
            py.R.limit = v
            return None
        end)
        sys.getrecursionlimit = builtin("getrecursionlimit", function() return py.R.limit end)
        sys.exc_info = builtin("exc_info", function()
            local e = py.R.exc
            if e == nil or e == None then return tuple_of({ None, None, None }) end
            return tuple_of({ py.typeof(e), e, py.traceback_of(e) })
        end)
        sys.exception = builtin("exception", function()
            local e = py.R.exc
            if e == nil then return None end
            return e
        end)
        sys.getsizeof = builtin("getsizeof", function(o)
            local t = type(o)
            if t == "string" then return 49 + #o end
            if t == "number" then return 28 end
            return 56
        end)
        sys.intern = builtin("intern", function(s) return s end)
        sys.getdefaultencoding = builtin("getdefaultencoding", function() return "utf-8" end)
        sys.float_info = py.named_tuple_value("sys.float_info", { "max", "max_exp", "max_10_exp", "min", "min_exp", "min_10_exp", "dig", "mant_dig", "epsilon", "radix", "rounds" },
            tuple_of({ 1.7976931348623157e308, 1024, 308, 2.2250738585072014e-308, -1021, -307, 15, 53, 2.220446049250313e-16, 2, 1 }))
        sys.flags = py.simple_namespace({ optimize = 0, debug = 0, interactive = 0 })
        local hash_fields = { "width", "modulus", "inf", "nan", "imag", "algorithm", "hash_bits", "seed_bits", "cutoff" }
        sys.hash_info = py.named_tuple_value("sys.hash_info", hash_fields,
            tuple_of({ 64, py.parse_int("2305843009213693951", 10), 314159, 0, 1000003, "siphash24", 64, 128, 0 }))
        sys.int_info = py.named_tuple_value("sys.int_info", { "bits_per_digit", "sizeof_digit" }, tuple_of({ 30, 4 }))
        sys.dont_write_bytecode = true
        sys.warnoptions = list_of({})
        return lua_module("sys", sys)
    end
    py.make_sys = make_sys

    local ModulesDictType = py.builtin_class("dict", nil, "object")
    py.ModulesDictType = ModulesDictType
    def(ModulesDictType, "__getitem__", function(_, k)
        local m = MODULES[k]
        if m == nil then py.key_error(k) end
        return m
    end)
    def(ModulesDictType, "__setitem__", function(_, k, v) MODULES[k] = v end)
    def(ModulesDictType, "__delitem__", function(_, k) MODULES[k] = nil end)
    def(ModulesDictType, "__contains__", function(_, k) return MODULES[k] ~= nil end)
    def(ModulesDictType, "get", function(_, k, d)
        local m = MODULES[k]
        if m == nil then if d == nil then return None end return d end
        return m
    end, { args = { "self", "key", "default" }, ndefaults = 1 })
    def(ModulesDictType, "keys", function()
        local names = {}
        for k in pairs(MODULES) do names[#names + 1] = k end
        table.sort(names)
        return list_of(names)
    end)
    def(ModulesDictType, "__iter__", function()
        local names = {}
        for k in pairs(MODULES) do names[#names + 1] = k end
        table.sort(names)
        return py.getiter(list_of(names))
    end)
    def(ModulesDictType, "__len__", function()
        local n = 0
        for _ in pairs(MODULES) do n = n + 1 end
        return n
    end)
    def(ModulesDictType, "__repr__", function() return "{...}" end)
    py.refresh(ModulesDictType)

    local Namespace = py.builtin_class("SimpleNamespace", nil, "object")
    py.SimpleNamespace = Namespace
    function py.simple_namespace(fields)
        local o = setmetatable({}, Namespace)
        for k, v in pairs(fields) do rawset(o, k, v) end
        return o
    end
    def(Namespace, "__init__", function(self)
        local kw = py.take_kw()
        if kw then for i = 1, #kw[0] do rawset(self, kw[0][i], kw[kw[0][i]]) end end
        return None
    end, { args = { "self" }, kwarg = "kwargs" })
    def(Namespace, "__repr__", function(self)
        local keys = {}
        for k in pairs(self) do if type(k) == "string" then keys[#keys + 1] = k end end
        table.sort(keys)
        local parts = {}
        for i, k in ipairs(keys) do parts[i] = k .. "=" .. py.repr(self[k]) end
        return "namespace(" .. table.concat(parts, ", ") .. ")"
    end)
    def(Namespace, "__eq__", function(a, b)
        if getmetatable(b) ~= Namespace then return py.NotImplemented end
        for k, v in pairs(a) do if not P.BEQ(v, rawget(b, k)) then return false end end
        for k in pairs(b) do if rawget(a, k) == nil then return false end end
        return true
    end)
    py.refresh(Namespace)

    function py.named_tuple_value(name, fields, values)
        local T = py.builtin_class(name, { py.tuple }, "tuple")
        T[K.MOD] = "builtins"
        for i, f in ipairs(fields) do
            def(T, f, py.getset(f, function(t) return t[i] end))
        end
        def(T, "__repr__", function(t)
            local parts = {}
            for i, f in ipairs(fields) do parts[i] = f .. "=" .. py.repr(t[i]) end
            return name .. "(" .. table.concat(parts, ", ") .. ")"
        end)
        py.refresh(T)
        local copy = {}
        for i = 1, #values do copy[i] = values[i] end
        return setmetatable(copy, T)
    end

    MODULES.sys = make_sys()
    py.sys = MODULES.sys[1]

    py.refresh(py.object)
    py.refresh(py.type)

end
