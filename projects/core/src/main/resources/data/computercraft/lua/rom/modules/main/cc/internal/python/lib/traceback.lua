-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's traceback module: exceptions printed exactly like uncaught ones.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local builtin = py.builtin
    local None = py.None
    local ssub = string.sub
    local list_of, tuple_of = py.list_of, py.tuple_of

    local M = {}

    local function chunks(text)
        local lines = {}
        for line in text:gmatch("[^\n]*\n") do lines[#lines + 1] = line end
        local out = {}
        local i = 1
        while i <= #lines do
            local line = lines[i]
            if ssub(line, 1, 7) == "  File " then
                local chunk = line
                while lines[i + 1] and ssub(lines[i + 1], 1, 4) == "    " do
                    i = i + 1
                    chunk = chunk .. lines[i]
                end
                out[#out + 1] = chunk
            else
                out[#out + 1] = line
            end
            i = i + 1
        end
        return out
    end

    local function exc_from(exc, value)
        if value ~= nil and value ~= py.sentinel_missing then
            if value == None then return nil end
            return value
        end
        if exc == None or exc == nil then return nil end
        if py.isclass(exc) then return nil end
        return exc
    end

    local function report(e, chain)
        if e == nil then return "NoneType: None\n" end
        if chain == false then
            local saved_cause, saved_context = rawget(e, "__cause__"), rawget(e, "__context__")
            rawset(e, "__cause__", nil)
            rawset(e, "__context__", nil)
            local ok, text = pcall(py.format_exception, e)
            rawset(e, "__cause__", saved_cause)
            rawset(e, "__context__", saved_context)
            if not ok then error(text, 0) end
            return text
        end
        return py.format_exception(e)
    end

    local function write(file, text)
        if file == nil or file == None then
            local err = py.sys and rawget(py.sys, "stderr")
            if err == nil or err == py.stderr_obj then
                py.write_err(text)
                return
            end
            file = err
        end
        py.callmethod(file, "write", text)
    end

    local function current() return py.R.exc end

    M.format_exc = builtin("format_exc", function(limit, chain)
        return report(current(), chain == nil or py.truth(chain))
    end, { args = { "limit", "chain" }, ndefaults = 2 })
    M.print_exc = builtin("print_exc", function(limit, file, chain)
        write(file, report(current(), chain == nil or py.truth(chain)))
        return None
    end, { args = { "limit", "file", "chain" }, ndefaults = 3 })
    M.format_exception = builtin("format_exception", function(exc, value, tb, limit, chain)
        return list_of(chunks(report(exc_from(exc, value), chain == nil or py.truth(chain))))
    end, { args = { "exc", "value", "tb", "limit", "chain" }, ndefaults = 4, posonly = 1 })
    M.print_exception = builtin("print_exception", function(exc, value, tb, limit, file, chain)
        write(file, report(exc_from(exc, value), chain == nil or py.truth(chain)))
        return None
    end, { args = { "exc", "value", "tb", "limit", "file", "chain" }, ndefaults = 5, posonly = 1 })
    M.format_exception_only = builtin("format_exception_only", function(exc, value)
        local e = exc_from(exc, value)
        if e == nil then return list_of({ "NoneType: None\n" }) end
        local saved = rawget(e, 1)
        rawset(e, 1, nil)
        local ok, text = pcall(report, e, false)
        rawset(e, 1, saved)
        if not ok then error(text, 0) end
        return list_of(chunks(text))
    end, { args = { "exc", "value" }, ndefaults = 1, posonly = 1 })

    local FrameSummary = py.builtin_class("FrameSummary", nil, "object")
    FrameSummary[py.K.MOD] = "traceback"
    py.def(FrameSummary, "__repr__", function(self)
        return "<FrameSummary file " .. self.filename .. ", line " .. self.lineno .. " in " .. self.name .. ">"
    end)
    py.def(FrameSummary, "__iter__", function(self)
        return py.getiter(tuple_of({ self.filename, self.lineno, self.name, self.line }))
    end)
    py.refresh(FrameSummary)
    local function extract(tb)
        local out = {}
        while tb ~= nil and tb ~= None do
            local code = tb.tb_frame.f_code
            local text = py.source_line(code.co_filename, tb.tb_lineno)
            text = text and text:gsub("^%s+", ""):gsub("%s+$", "") or ""
            out[#out + 1] = setmetatable({ filename = code.co_filename, lineno = tb.tb_lineno, name = code.co_name, line = text },
                FrameSummary)
            tb = tb.tb_next
        end
        return out
    end
    M.extract_tb = builtin("extract_tb", function(tb) return list_of(extract(tb)) end, { args = { "tb", "limit" }, ndefaults = 1 })
    M.format_tb = builtin("format_tb", function(tb)
        local out = {}
        for i, f in ipairs(extract(tb)) do
            local s = '  File "' .. f.filename .. '", line ' .. f.lineno .. ", in " .. f.name .. "\n"
            if f.line ~= "" then s = s .. "    " .. f.line .. "\n" end
            out[i] = s
        end
        return list_of(out)
    end, { args = { "tb", "limit" }, ndefaults = 1 })
    M.print_tb = builtin("print_tb", function(tb, limit, file)
        local parts = {}
        for _, s in ipairs(py.to_array(M.format_tb(tb))) do parts[#parts + 1] = s end
        write(file, table.concat(parts))
        return None
    end, { args = { "tb", "limit", "file" }, ndefaults = 2 })
    M.format_list = builtin("format_list", function(lst)
        local out = {}
        for _, f in py.iterate(lst) do
            local s = '  File "' .. f.filename .. '", line ' .. f.lineno .. ", in " .. f.name .. "\n"
            if f.line and f.line ~= "" then s = s .. "    " .. f.line .. "\n" end
            out[#out + 1] = s
        end
        return list_of(out)
    end)
    M.extract_stack = builtin("extract_stack", function() return list_of({}) end, { args = { "f", "limit" }, ndefaults = 2 })
    M.format_stack = builtin("format_stack", function() return list_of({}) end, { args = { "f", "limit" }, ndefaults = 2 })
    M.print_stack = builtin("print_stack", function() return None end, { args = { "f", "limit", "file" }, ndefaults = 3 })
    M.FrameSummary = FrameSummary
    return py.lua_module("traceback", M)
end
