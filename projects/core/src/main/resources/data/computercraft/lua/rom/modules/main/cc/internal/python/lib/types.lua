-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's types module.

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
    local setmetatable = setmetatable

    local M = {}
    M.FunctionType = py.function_type
    M.LambdaType = py.function_type
    M.BuiltinFunctionType = py.builtin_type
    M.BuiltinMethodType = py.builtin_type
    M.MethodType = py.method
    M.ModuleType = py.module
    M.GeneratorType = py.generator
    M.SimpleNamespace = py.SimpleNamespace
    M.NoneType = py.NoneType
    M.NotImplementedType = py.typeof(py.NotImplemented)
    M.EllipsisType = py.typeof(py.Ellipsis)
    M.GenericAlias = py.GenericAlias
    M.UnionType = py.UnionType
    M.CodeType = py.code_type
    M.TracebackType = py.TracebackType
    M.MethodWrapperType = py.builtin_type
    M.WrapperDescriptorType = py.builtin_type
    M.MethodDescriptorType = py.builtin_type
    M.ClassMethodDescriptorType = py.builtin_type
    M.GetSetDescriptorType = py.typeof(py.getset("x", function() end))
    M.MemberDescriptorType = M.GetSetDescriptorType
    M.CellType = py.cell_type or py.object

    local Proxy = py.builtin_class("mappingproxy", nil, "object")
    def(Proxy, "__new__", function(_, mapping)
        if not py.lookup(py.typeof(mapping), "__getitem__") or not py.lookup(py.typeof(mapping), "keys") then
            throw(Exc.TypeError, "mappingproxy() argument must be a mapping, not %s", py.type_name(mapping))
        end
        return setmetatable({ m = mapping }, Proxy)
    end, { args = { "cls", "mapping" }, static = true })
    def(Proxy, "__getitem__", function(self, k) return py.getitem(self.m, k) end)
    def(Proxy, "__contains__", function(self, k) return py.contains(self.m, k) end)
    def(Proxy, "__iter__", function(self) return py.getiter(self.m) end)
    def(Proxy, "__len__", function(self) return py.builtins.len(self.m) end)
    def(Proxy, "__repr__", function(self) return "mappingproxy(" .. py.repr(self.m) .. ")" end)
    def(Proxy, "__str__", function(self) return py.str(self.m) end)
    def(Proxy, "__eq__", function(self, other) return py.eq(self.m, other) end)
    for _, name in ipairs({ "keys", "values", "items", "copy" }) do
        def(Proxy, name, function(self) return py.callmethod(self.m, name) end)
    end
    def(Proxy, "get", function(self, k, d) return py.callmethod(self.m, "get", k, d == nil and None or d) end,
        { args = { "self", "key", "default" }, ndefaults = 1 })
    def(Proxy, "__setitem__", function() throw(Exc.TypeError, "'mappingproxy' object does not support item assignment") end)
    py.refresh(Proxy)
    M.MappingProxyType = Proxy

    M.new_class = builtin("new_class", function(name, bases, kwds, exec_body)
        local b = (bases == nil or bases == None) and py.empty_tuple or bases
        local meta = py.type
        local kw = py.dict_new()
        if kwds ~= nil and kwds ~= None then
            for k, v in py.dict_iter_kv(kwds) do
                if k == "metaclass" then meta = v else py.dict_set(kw, k, v) end
            end
        end
        local ns = py.dict_new()
        if exec_body ~= nil and exec_body ~= None then exec_body(ns) end
        if py.dict_len(kw) > 0 then return py.callx(meta, py.list_of({ name, b, ns }), kw) end
        return meta(name, b, ns)
    end, { args = { "name", "bases", "kwds", "exec_body" }, ndefaults = 3 })
    M.resolve_bases = builtin("resolve_bases", function(bases) return bases end)
    M.prepare_class = builtin("prepare_class", function(name, bases, kwds)
        return py.tuple_of({ py.type, py.dict_new(), py.dict_new() })
    end, { args = { "name", "bases", "kwds" }, ndefaults = 2 })
    M.DynamicClassAttribute = py.property
    M.coroutine = builtin("coroutine", function(f) return f end)
    return py.lua_module("types", M)
end
