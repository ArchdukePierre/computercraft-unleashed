-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's warnings module, with CPython's default filters and message format.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local builtin, def = py.builtin, py.def
    local None = py.None
    local type, setmetatable = type, setmetatable
    local ssub, sformat = string.sub, string.format
    local list_of, tuple_of = py.list_of, py.tuple_of

    local M = {}
    local filters = {}
    local function default_filters()
        filters = {
            { "default", nil, Exc.DeprecationWarning, "__main__", 0 },
            { "ignore", nil, Exc.DeprecationWarning, nil, 0 },
            { "ignore", nil, Exc.PendingDeprecationWarning, nil, 0 },
            { "ignore", nil, Exc.ImportWarning, nil, 0 },
            { "ignore", nil, Exc.ResourceWarning, nil, 0 },
        }
    end
    default_filters()
    local onceregistry = {}
    local registry = {}
    local recording = nil

    local function filters_list()
        local out = {}
        for i, f in ipairs(filters) do
            out[i] = tuple_of({ f[1], f[2] and py.compile_re and f[2] or None, f[3], f[4] or None, f[5] })
        end
        return list_of(out)
    end

    local function caller(level)
        local found = 0
        for l = 3, 200 do
            local info = debug.getinfo(l, "Sl")
            if not info then break end
            if py.python_chunks[info.source] and info.currentline and info.currentline > 0 then
                local file = ssub(info.source, 1, 1) == "@" and ssub(info.source, 2) or info.source
                if ssub(file, 1, 9) ~= "<python>/" then
                    found = found + 1
                    if found >= level then return file, info.currentline end
                end
            end
        end
        return "sys", 1
    end

    local function module_of(file)
        local main = py.MODULES.__main__
        if main and rawget(main[1], "__file__") == file then return "__main__" end
        for name, m in pairs(py.MODULES) do
            if type(m) == "table" and m[1] and rawget(m[1], "__file__") == file then return name end
        end
        return "__main__"
    end

    local function formatwarning(message, category, filename, lineno, line)
        local s = sformat("%s:%s: %s: %s\n", py.str(filename), py.str(lineno), py.getattr(category, "__name__"), py.str(message))
        local text = line
        if text == nil or text == None then text = py.source_line(filename, lineno) end
        if text and text ~= None then
            text = text:gsub("^%s+", ""):gsub("%s+$", "")
            if text ~= "" then s = s .. "  " .. text .. "\n" end
        end
        return s
    end

    local function showwarning(message, category, filename, lineno, file, line)
        local text = formatwarning(message, category, filename, lineno, line)
        if file ~= nil and file ~= None then
            py.callmethod(file, "write", text)
            return
        end
        local err = py.sys and rawget(py.sys, "stderr")
        if err ~= nil and err ~= py.stderr_obj then
            py.callmethod(err, "write", text)
        else
            py.write_err(text)
        end
    end

    local WarningMessage = py.builtin_class("WarningMessage", nil, "object")
    WarningMessage[py.K.MOD] = "warnings"
    def(WarningMessage, "__str__", function(self)
        return sformat("{message : %s, category : %s, filename : %s, lineno : %s, line : %s}", py.repr(self.message),
            py.repr(py.getattr(self.category, "__name__")), py.repr(self.filename), py.repr(self.lineno), py.repr(self.line))
    end)
    py.refresh(WarningMessage)

    local function matches(f, text, category, module, lineno)
        if f[2] and not text:lower():find(f[2]) then return false end
        if not py.builtins.issubclass(category, f[3]) then return false end
        if f[4] and f[4] ~= module then return false end
        if f[5] ~= 0 and f[5] ~= lineno then return false end
        return true
    end

    local function warn_explicit(message, category, filename, lineno, module)
        local text
        if py.isinstance(message, Exc.Warning) then
            text = py.str(message)
            category = py.typeof(message)
        else
            text = py.str(message)
            message = category(message)
        end
        module = module or module_of(filename)
        local action = "default"
        for _, f in ipairs(filters) do
            if matches(f, text, category, module, lineno) then
                action = f[1]
                break
            end
        end
        if action == "ignore" then return end
        if action == "error" then error(message, 0) end
        local key = text .. "\0" .. tostring(category) .. "\0" .. tostring(lineno)
        if action == "once" then
            local okey = text .. "\0" .. tostring(category)
            if onceregistry[okey] then return end
            onceregistry[okey] = true
        elseif action == "module" then
            local mkey = module .. "\0" .. text .. "\0" .. tostring(category)
            if registry[mkey] then return end
            registry[mkey] = true
        elseif action == "default" then
            local dkey = filename .. "\0" .. key
            if registry[dkey] then return end
            registry[dkey] = true
        end
        if recording then
            recording[#recording + 1] = setmetatable({
                message = message, category = category, filename = filename, lineno = lineno,
                file = None, line = None, source = None,
            }, WarningMessage)
            return
        end
        local sw = rawget(M.module[1], "showwarning")
        if sw ~= M.showwarning then
            sw(message, category, filename, lineno)
        else
            showwarning(message, category, filename, lineno)
        end
    end

    M.warn = builtin("warn", function(message, category, stacklevel, source)
        if category == nil or category == None then category = Exc.UserWarning end
        if not py.isclass(category) or not py.builtins.issubclass(category, Exc.Warning) then
            throw(Exc.TypeError, "category must be a Warning subclass, not '%s'", py.type_name(category))
        end
        local level = (stacklevel == nil) and 1 or py.intval(stacklevel)
        local file, line = caller(level)
        warn_explicit(message, category, file, line, nil)
        return None
    end, { args = { "message", "category", "stacklevel", "source" }, ndefaults = 3 })
    M.warn_explicit = builtin("warn_explicit", function(message, category, filename, lineno, module)
        warn_explicit(message, category, filename, lineno, (module ~= nil and module ~= None) and module or nil)
        return None
    end, { args = { "message", "category", "filename", "lineno", "module", "registry", "module_globals", "source" }, ndefaults = 4 })
    M.formatwarning = builtin("formatwarning", formatwarning,
        { args = { "message", "category", "filename", "lineno", "line" }, ndefaults = 1 })
    M.showwarning = builtin("showwarning", function(message, category, filename, lineno, file, line)
        showwarning(message, category, filename, lineno, file, line)
        return None
    end, { args = { "message", "category", "filename", "lineno", "file", "line" }, ndefaults = 2 })

    local ACTIONS = { error = true, ignore = true, always = true, default = true, module = true, once = true }
    local function add_filter(action, msg, category, module, lineno, append)
        if not ACTIONS[action] then throw(Exc.ValueError, "invalid action: %s", py.repr(action)) end
        local f = {
            action, (msg ~= nil and msg ~= "" and msg ~= None) and msg:lower() or nil,
            (category == nil or category == None) and Exc.Warning or category,
            (module ~= nil and module ~= "" and module ~= None) and module or nil, lineno and py.intval(lineno) or 0,
        }
        for i = #filters, 1, -1 do
            local g = filters[i]
            if g[1] == f[1] and g[2] == f[2] and g[3] == f[3] and g[4] == f[4] and g[5] == f[5] then table.remove(filters, i) end
        end
        if append and py.truth(append) then filters[#filters + 1] = f else table.insert(filters, 1, f) end
        registry = {}
    end
    M.simplefilter = builtin("simplefilter", function(action, category, lineno, append)
        add_filter(action, nil, category, nil, lineno, append)
        return None
    end, { args = { "action", "category", "lineno", "append" }, ndefaults = 3 })
    M.filterwarnings = builtin("filterwarnings", function(action, message, category, module, lineno, append)
        add_filter(action, message, category, module, lineno, append)
        return None
    end, { args = { "action", "message", "category", "module", "lineno", "append" }, ndefaults = 5 })
    M.resetwarnings = builtin("resetwarnings", function()
        filters = {}
        registry = {}
        return None
    end)

    local CatchWarnings = py.builtin_class("catch_warnings", nil, "object")
    CatchWarnings[py.K.MOD] = "warnings"
    def(CatchWarnings, "__new__", function(cls) return setmetatable({}, cls) end,
        { args = { "cls" }, vararg = "args", kwarg = "kwargs", static = true })
    def(CatchWarnings, "__init__", function(self, record, module)
        local kw = py.take_kw()
        if kw and kw.record ~= nil then record = kw.record end
        self.record = record ~= nil and py.truth(record)
        return None
    end, { args = { "self" }, kwonly = { "record", "module" }, kwarg = "kw" })
    def(CatchWarnings, "__enter__", function(self)
        self.saved = { filters = {}, recording = recording, registry = registry }
        for i, f in ipairs(filters) do self.saved.filters[i] = f end
        registry = {}
        if self.record then
            recording = {}
            local list = list_of(recording)
            return list
        end
        return None
    end)
    def(CatchWarnings, "__exit__", function(self)
        filters = self.saved.filters
        recording = self.saved.recording
        registry = self.saved.registry
        return None
    end, { args = { "self" }, vararg = "exc" })
    py.refresh(CatchWarnings)
    M.catch_warnings = CatchWarnings
    M.WarningMessage = WarningMessage
    M.filters = filters_list()
    M.defaultaction = "default"
    M.onceregistry = py.dict_new()
    local mod = py.lua_module("warnings", M)
    M.module = mod
    return mod
end
