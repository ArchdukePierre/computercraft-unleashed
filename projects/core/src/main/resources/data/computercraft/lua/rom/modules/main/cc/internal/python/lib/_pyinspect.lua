-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Function signatures for Python's inspect module, from the compiler's metadata.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local builtin = py.builtin

    local M = {}
    M.signature = builtin("signature", function(obj, Signature, Parameter, empty)
        local skip = 0
        local f = obj
        if py.isclass(obj) then
            f = py.lookup(obj, "__init__")
            skip = 1
        elseif type(obj) == "table" and getmetatable(obj) == py.method then
            f = obj[1]
            skip = 1
        end
        local m = type(f) == "function" and py.fmeta(f)
        if not m or m.builtin or not m.args then throw(Exc.ValueError, "no signature found for %s", py.repr(obj)) end
        local fa = py.func_attrs[f] or {}
        local defaults = fa.__defaults__ and py.to_array(fa.__defaults__) or {}
        local kwdefaults = fa.__kwdefaults__
        local ann = fa.__annotations__
        local function annotation(name)
            if not ann then return empty end
            local v = py.dict_get(ann, name)
            if v == nil then return empty end
            return v
        end
        local params = {}
        local nargs = #m.args
        local firstDefault = nargs - #defaults + 1
        local function add(name, kind, default)
            params[#params + 1] = py.call_kw(Parameter, { "default", "annotation" }, name, kind, default, annotation(name))
        end
        for i = skip + 1, nargs do
            local kind = i <= (m.posonly or 0) and 0 or 1
            add(m.args[i], kind, i >= firstDefault and defaults[i - firstDefault + 1] or empty)
        end
        if m.vararg then add(m.vararg, 2, empty) end
        for _, name in ipairs(m.kwonly or {}) do
            local d = kwdefaults and py.dict_get(kwdefaults, name)
            add(name, 3, d == nil and empty or d)
        end
        if m.kwarg then add(m.kwarg, 4, empty) end
        local ret = annotation("return")
        return py.call_kw(Signature, { "return_annotation" }, py.list_of(params), ret)
    end)
    return py.lua_module("_pyinspect", M)
end
