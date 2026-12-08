-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Methods of BasicObject, Object (Kernel), Module, Class, nil, true, false,
Exception and Comparable for the Ruby runtime.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, rawget, select, next = type, getmetatable, setmetatable, rawget, select, next
    local sbyte, sfind, smatch = string.byte, string.find, string.match
    local tconcat, tsort, tunpack = table.concat, table.sort, table.unpack

    local defm, defs, argn = R.defm, R.defsm, R.argn
    local find, ancestors, class_of, real_class, is_module, module_name = R.find, R.ancestors, R.class_of, R.real_class, R.is_module, R.module_name
    local send, send1, send_private, responds, truthy = R.send, R.send1, R.send_private, R.responds, R.truthy
    local fields, singleton_class, metaclass, instance_mt = R.fields, R.singleton_class, R.metaclass, R.instance_mt
    local BasicObject, Object, Module, Class, Kernel = R.BasicObject, R.Object, R.Module, R.Class, R.Kernel
    local NilClass, TrueClass, FalseClass, Comparable = R.NilClass, R.TrueClass, R.FalseClass, R.Comparable
    local Exception = R.Exception
    local M = R.M
    local send_private_n

    local function str(s) return R.str(s) end
    local function arr(list, n)
        list.n = n or #list
        return setmetatable(list, R.ArrayMT)
    end
    R.arr_of = arr

    local function kwsplit(n, ...)
        if n < 0 then
            n = -n
            return n - 1, (select(n, ...))
        end
        return n, nil
    end
    R.kwsplit = kwsplit

    local function sym_name(x)
        if type(x) == "string" then return x end
        if R.is_string(x) then return R.sv(x) end
        R.raise(R.TypeError, R.inspect(x) .. " is not a symbol nor a string")
    end
    R.sym_name = sym_name

    local ivar_order = {}
    local ivar_count = 0

    function R.ivars(names)
        for i = 1, #names do
            if not ivar_order[names[i]] then
                ivar_count = ivar_count + 1
                ivar_order[names[i]] = ivar_count
            end
        end
    end

    local function ivar_names(obj)
        local names = {}
        if type(obj) ~= "table" then return names end
        for k in next, fields(obj) do
            if type(k) == "string" and sbyte(k, 1) == 64 then names[#names + 1] = k end
        end
        tsort(names, function(a, b)
            local oa, ob = ivar_order[a], ivar_order[b]
            if oa and ob then return oa < ob end
            if oa then return true end
            if ob then return false end
            return a < b
        end)
        return names
    end
    R.ivar_names = ivar_names

    local inspecting = {}

    function R.default_inspect(obj)
        local cls = module_name(real_class(obj))
        local head = "#<" .. cls .. ":" .. R.address(obj)
        local names = ivar_names(obj)
        if #names == 0 then return head .. ">" end
        if inspecting[obj] then return head .. " ...>" end
        inspecting[obj] = true
        local parts = {}
        local f = fields(obj)
        for i = 1, #names do parts[i] = names[i] .. "=" .. R.inspect(f[names[i]]) end
        inspecting[obj] = nil
        return head .. " " .. tconcat(parts, ", ") .. ">"
    end

    function R.default_to_s(obj)
        return "#<" .. module_name(real_class(obj)) .. ":" .. R.address(obj) .. ">"
    end

    defm(BasicObject, "initialize", function() return nil end, "private")
    defm(BasicObject, "==", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return rawequal(self, other)
    end)
    defm(BasicObject, "equal?", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return rawequal(self, other)
    end)
    defm(BasicObject, "!", function(self) return not truthy(self) end)
    defm(BasicObject, "!=", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return not R.eq(self, other)
    end)
    defm(BasicObject, "__id__", function(self) return R.object_id(self) end)
    defm(BasicObject, "__send__", function(self, b, n, name, ...)
        if n < 0 then return send_private_n(self, sym_name(name), b, n + 1, ...) end
        return send_private_n(self, sym_name(name), b, n - 1, ...)
    end)
    defm(BasicObject, "method_missing", function(self, _, n, name)
        if n < 1 then n = argn(n, 1, -1) end
        R.raise_name(R.NoMethodError, "undefined method '" .. sym_name(name) .. "' for " .. R.describe(self), self, name)
    end, "private")
    defm(BasicObject, "singleton_method_added", function() return nil end, "private")
    defm(BasicObject, "instance_eval", function(self, b, n, ...)
        if b == nil then
            if n >= 1 then R.raise(R.NotImplementedError, "instance_eval with a string is not supported") end
            R.raise(R.ArgumentError, "wrong number of arguments (given 0, expected 1..3)")
        end
        return R.with_definee(self, function() return b(self, nil, 1, self) end)
    end)
    defm(BasicObject, "instance_exec", function(self, b, n, ...)
        if b == nil then R.raise(R.LocalJumpError, "no block given (yield)") end
        local args = table.pack(...)
        return R.with_definee(self, function() return b(self, nil, n, tunpack(args, 1, args.n)) end)
    end)

    send_private_n = function(self, name, b, n, ...)
        local f = (M[type(self)] or self)["#all"][name] or R.miss(self, name, 1)
        return f(self, b, n, ...)
    end
    R.send_private_n = send_private_n

    local function send_public_n(self, name, b, n, ...)
        local f = (M[type(self)] or self)[name] or R.miss(self, name)
        return f(self, b, n, ...)
    end
    R.send_public_n = send_public_n

    function R.with_definee(target, fn)
        return fn()
    end

    for name, fn in next, R.K do defm(Kernel, name, fn, "private") end
    defm(Kernel, "exit!", R.K["exit!"], "private")

    defm(Kernel, "class", function(self) return real_class(self) end)
    defm(Kernel, "singleton_class", function(self) return singleton_class(self) end)
    defm(Kernel, "frozen?", function(self) return R.is_frozen(self) end)
    defm(Kernel, "freeze", function(self) return R.freeze(self) end)
    defm(Kernel, "nil?", function() return false end)
    defm(Kernel, "===", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return rawequal(self, other) or R.eq(self, other)
    end)
    defm(Kernel, "=~", function() return nil end)
    defm(Kernel, "!~", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return not truthy(send1(self, "=~", other))
    end)
    defm(Kernel, "eql?", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return rawequal(self, other)
    end)
    defm(Kernel, "hash", function(self) return R.object_id(self) end)
    defm(Kernel, "object_id", function(self) return R.object_id(self) end)
    defm(Kernel, "<=>", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if rawequal(self, other) or R.eq(self, other) then return 0 end
        return nil
    end)
    defm(Kernel, "send", function(self, b, n, name, ...)
        if n < 0 then return send_private_n(self, sym_name(name), b, n + 1, ...) end
        if n == 0 then R.raise(R.ArgumentError, "no method name given") end
        return send_private_n(self, sym_name(name), b, n - 1, ...)
    end)
    defm(Kernel, "public_send", function(self, b, n, name, ...)
        if n < 0 then return send_public_n(self, sym_name(name), b, n + 1, ...) end
        if n == 0 then R.raise(R.ArgumentError, "no method name given") end
        return send_public_n(self, sym_name(name), b, n - 1, ...)
    end)
    defm(Kernel, "respond_to?", function(self, _, n, name, private)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        return responds(self, sym_name(name), truthy(private))
    end)
    defm(Kernel, "respond_to_missing?", function() return false end, "private")
    defm(Kernel, "instance_of?", function(self, _, n, cls)
        if n ~= 1 then n = argn(n, 1, 1) end
        if not is_module(cls) then R.raise(R.TypeError, "class or module required") end
        return real_class(self) == cls
    end)
    local function is_a_method(self, _, n, cls)
        if n ~= 1 then n = argn(n, 1, 1) end
        if not is_module(cls) then R.raise(R.TypeError, "class or module required") end
        return R.is_a(self, cls)
    end
    defm(Kernel, "is_a?", is_a_method)
    defm(Kernel, "kind_of?", is_a_method)
    defm(Kernel, "tap", function(self, b)
        if b == nil then R.raise(R.LocalJumpError, "no block given (yield)") end
        b(nil, nil, 1, self)
        return self
    end)
    local function then_method(self, b)
        if b == nil then return R.enum_for(self, "then", 0) end
        return b(nil, nil, 1, self)
    end
    defm(Kernel, "then", then_method)
    defm(Kernel, "yield_self", then_method)
    defm(Kernel, "itself", function(self) return self end)
    defm(Kernel, "to_s", function(self) return str(R.default_to_s(self)) end)
    defm(Kernel, "inspect", function(self) return str(R.default_inspect(self)) end)
    defm(Kernel, "display", function(self)
        R.out_write(R.tos(self))
        return nil
    end)
    defm(Kernel, "instance_variables", function(self)
        local names = ivar_names(self)
        return arr(names, #names)
    end)
    defm(Kernel, "instance_variable_get", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        if type(self) ~= "table" then return nil end
        return rawget(fields(self), sym_name(name))
    end)
    defm(Kernel, "instance_variable_set", function(self, _, n, name, value)
        if n ~= 2 then n = argn(n, 2, 2) end
        if type(self) ~= "table" or R.is_frozen(self) then
            R.raise(R.FrozenError, "can't modify frozen " .. module_name(real_class(self)) .. ": " .. R.inspect(self))
        end
        self[sym_name(name)] = value
        return value
    end)
    defm(Kernel, "instance_variable_defined?", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        return type(self) == "table" and rawget(fields(self), sym_name(name)) ~= nil
    end)
    defm(Kernel, "remove_instance_variable", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local key = sym_name(name)
        local value = rawget(fields(self), key)
        self[key] = nil
        return value
    end)
    defm(Kernel, "method", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local key = sym_name(name)
        local f, owner = find(class_of(self), key)
        if not f then
            if responds(self, key, true) then
                f = function(s, b, m, ...) return send_private_n(s, key, b, m, ...) end
                owner = real_class(self)
            else
                R.raise_name(R.NameError, "undefined method '" .. key .. "' for " .. R.describe(self), self, key)
            end
        end
        return R.make_method(self, key, f, owner)
    end)
    defm(Kernel, "public_method", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local key = sym_name(name)
        local f = (M[type(self)] or self)[key]
        if not f then R.raise_name(R.NameError, "undefined method '" .. key .. "' for " .. R.describe(self), self, key) end
        local _, owner = find(class_of(self), key)
        return R.make_method(self, key, f, owner)
    end)
    defm(Kernel, "singleton_method", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local key = sym_name(name)
        local sing = singleton_class(self)
        local f = sing["#m"][key]
        if not f then R.raise_name(R.NameError, "undefined singleton method '" .. key .. "' for " .. R.inspect(self), self, key) end
        return R.make_method(self, key, f, sing)
    end)

    local function method_list(cls, private_too, own_only, stop)
        local seen, out = {}, {}
        local anc = ancestors(cls)
        for i = 1, #anc do
            local mod = anc[i]
            if stop and mod == stop then break end
            for name, f in next, mod["#m"] do
                if not seen[name] then
                    seen[name] = true
                    local vis = mod["#vis"][name]
                    if f and (private_too == "all" or (private_too == "private" and vis == "private") or (not private_too and vis ~= "private")) then
                        out[#out + 1] = name
                    end
                end
            end
            if own_only then break end
        end
        tsort(out)
        return arr(out, #out)
    end
    R.method_list = method_list

    defm(Kernel, "methods", function(self)
        return method_list(class_of(self), false, false, nil)
    end)
    defm(Kernel, "public_methods", function(self)
        return method_list(class_of(self), false, false, nil)
    end)
    defm(Kernel, "private_methods", function(self)
        return method_list(class_of(self), "private", false, nil)
    end)
    defm(Kernel, "singleton_methods", function(self)
        local cls = class_of(self)
        local out = {}
        if cls["#sing"] then
            for name, f in next, cls["#m"] do
                if f then out[#out + 1] = name end
            end
        end
        if is_module(self) then
            local meta = rawget(self, "#meta")
            if meta and meta ~= cls then
                for name, f in next, meta["#m"] do
                    if f then out[#out + 1] = name end
                end
            end
        end
        tsort(out)
        return arr(out, #out)
    end)
    defm(Kernel, "define_singleton_method", function(self, b, n, name, body)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local fn = R.method_body(body, b)
        local key = sym_name(name)
        R.add_method(singleton_class(self), key, fn, nil)
        return key
    end)
    defm(Kernel, "extend", function(self, _, n, ...)
        if n < 1 then n = argn(n, 1, nil) end
        for i = n, 1, -1 do
            local mod = select(i, ...)
            if not is_module(mod) or mod["#isclass"] then
                R.raise(R.TypeError, "wrong argument type " .. module_name(real_class(mod)) .. " (expected Module)")
            end
            local sing = singleton_class(self)
            local inc = sing["#inc"]
            local present = false
            for j = 1, #inc do if inc[j] == mod then present = true end end
            if not present then inc[#inc + 1] = mod end
            R.invalidate_ancestors()
            local hook = find(class_of(mod), "extended")
            if hook and hook ~= R.default_hook_one then hook(mod, nil, 1, self) end
        end
        return self
    end)
    defm(Kernel, "dup", function(self) return R.dup(self, false) end)
    defm(Kernel, "clone", function(self, _, n, ...)
        local count, kw = kwsplit(n, ...)
        argn(count, 0, 0)
        local keep = true
        if kw ~= nil then
            local f = R.hash_get_none(kw, "freeze")
            if f ~= R.NONE and f ~= nil then keep = truthy(f) end
            if f == false then keep = false end
        end
        return R.dup(self, true, keep)
    end)
    defm(Kernel, "initialize_copy", function() return nil end, "private")
    defm(Kernel, "initialize_dup", function(self, _, _, other) return send_private(self, "initialize_copy", nil, other) end, "private")
    defm(Kernel, "initialize_clone", function(self, _, _, other) return send_private(self, "initialize_copy", nil, other) end, "private")
    defm(Kernel, "enum_for", function(self, b, n, name, ...)
        local meth = "each"
        local count = n < 0 and -n or n
        if count >= 1 then meth = sym_name(name) end
        return R.enum_for(self, meth, count > 0 and count - 1 or 0, ...)
    end)
    defm(Kernel, "to_enum", Kernel["#m"].enum_for)

    function R.dup(obj, clone, keep_frozen)
        if type(obj) ~= "table" then return obj end
        local mt = getmetatable(obj)
        if not mt or not mt.class then return obj end
        if is_module(obj) then return R.module_dup(obj) end
        local cls = mt.class
        if not clone then
            while cls["#sing"] do cls = cls["#super"] end
        end
        local copy = setmetatable({}, instance_mt(cls))
        local src = fields(obj)
        for k, v in next, src do copy[k] = v end
        if R.copy_fields then R.copy_fields(copy, obj) end
        if clone and mt.class["#sing"] and cls ~= mt.class then
            singleton_class(copy)
        end
        send_private(copy, clone and "initialize_clone" or "initialize_dup", nil, obj)
        if clone and keep_frozen ~= false and mt.frozen then R.freeze(copy) end
        return copy
    end

    defm(Module, "name", function(self)
        local name = rawget(self, "#name")
        return name and str(name) or nil
    end)
    defm(Module, "to_s", function(self) return str(module_name(self)) end)
    defm(Module, "inspect", function(self) return str(module_name(self)) end)
    defm(Module, "hash", function(self) return R.object_id(self) end)
    defm(Module, "===", function(self, _, n, x)
        if n ~= 1 then n = argn(n, 1, 1) end
        return R.is_a(x, self)
    end)
    defm(Module, "==", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return rawequal(self, other)
    end)
    local function module_lt(self, other)
        if not is_module(other) then R.raise(R.TypeError, "compared with non class/module") end
        if rawequal(self, other) then return false end
        local anc = ancestors(self)
        for i = 1, #anc do if anc[i] == other then return true end end
        local anc2 = ancestors(other)
        for i = 1, #anc2 do if anc2[i] == self then return false end end
        return nil
    end
    defm(Module, "<", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return module_lt(self, other)
    end)
    defm(Module, "<=", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if rawequal(self, other) then return true end
        return module_lt(self, other)
    end)
    defm(Module, ">", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        return module_lt(other, self)
    end)
    defm(Module, ">=", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if rawequal(self, other) then return true end
        return module_lt(other, self)
    end)
    defm(Module, "<=>", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if rawequal(self, other) then return 0 end
        if not is_module(other) then return nil end
        local lt = module_lt(self, other)
        if lt == true then return -1 end
        if lt == false then return 1 end
        return nil
    end)
    defm(Module, "ancestors", function(self)
        local anc = ancestors(self)
        local out = {}
        for i = 1, #anc do out[i] = anc[i] end
        return arr(out, #out)
    end)
    defm(Module, "included_modules", function(self)
        local anc = ancestors(self)
        local out = {}
        for i = 1, #anc do
            if not anc[i]["#isclass"] then out[#out + 1] = anc[i] end
        end
        return arr(out, #out)
    end)
    defm(Module, "include?", function(self, _, n, mod)
        if n ~= 1 then n = argn(n, 1, 1) end
        if rawequal(self, mod) then return false end
        local anc = ancestors(self)
        for i = 1, #anc do if anc[i] == mod and not mod["#isclass"] then return true end end
        return false
    end)

    local function add_module(self, mod, list_key, hook_name)
        if not is_module(mod) or mod["#isclass"] then
            R.raise(R.TypeError, "wrong argument type " .. module_name(real_class(mod)) .. " (expected Module)")
        end
        local anc = ancestors(self)
        for i = 1, #anc do
            if anc[i] == mod then return end
        end
        local list = self[list_key]
        list[#list + 1] = mod
        R.invalidate_ancestors()
        local hook = find(class_of(mod), hook_name)
        if hook and hook ~= R.default_hook_one then hook(mod, nil, 1, self) end
    end

    defm(Module, "include", function(self, _, n, ...)
        if n < 1 then n = argn(n, 1, nil) end
        for i = n, 1, -1 do add_module(self, select(i, ...), "#inc", "included") end
        return self
    end)
    defm(Module, "prepend", function(self, _, n, ...)
        if n < 1 then n = argn(n, 1, nil) end
        for i = n, 1, -1 do add_module(self, select(i, ...), "#pre", "prepended") end
        return self
    end)
    for _, hook in next, { "included", "extended", "prepended", "inherited", "method_added", "method_removed", "method_undefined" } do
        defm(Module, hook, function() return nil end, "private")
    end
    R.default_hook_one = Module["#m"].included
    for _, hook in next, { "extended", "prepended", "inherited" } do Module["#m"][hook] = R.default_hook_one end

    defm(Module, "instance_methods", function(self, _, n, inherited)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        return method_list(self, false, n == 1 and inherited == false, nil)
    end)
    defm(Module, "public_instance_methods", Module["#m"].instance_methods)
    defm(Module, "private_instance_methods", function(self, _, n, inherited)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        return method_list(self, "private", n == 1 and inherited == false, nil)
    end)
    local function method_defined(vis)
        return function(self, _, n, name)
            if n < 1 or n > 2 then n = argn(n, 1, 2) end
            local f, owner = find(self, sym_name(name))
            if not f then return false end
            local v = owner["#vis"][sym_name(name)] or "public"
            if vis == nil then return v ~= "private" end
            return v == vis
        end
    end
    defm(Module, "method_defined?", method_defined(nil))
    defm(Module, "public_method_defined?", method_defined("public"))
    defm(Module, "private_method_defined?", method_defined("private"))
    defm(Module, "protected_method_defined?", method_defined("protected"))
    defm(Module, "instance_method", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local key = sym_name(name)
        local f, owner = find(self, key)
        if not f then
            R.raise_name(R.NameError, "undefined method '" .. key .. "' for class '" .. module_name(self) .. "'", self, key)
        end
        return R.make_unbound(key, f, owner)
    end)

    function R.method_body(body, b)
        if body ~= nil then
            if R.is_proc(body) then
                local fn = body["#fn"]
                return function(self, blk, n, ...) return fn(self, blk, n, ...) end
            end
            if type(body) == "table" and body["#meth"] then
                local fn = body["#meth"]
                return function(self, blk, n, ...) return fn(self, blk, n, ...) end
            end
            R.raise(R.TypeError, "wrong argument type " .. module_name(real_class(body)) .. " (expected Proc/Method/UnboundMethod)")
        end
        if b == nil then R.raise(R.ArgumentError, "tried to create Proc object without a block") end
        return function(self, blk, n, ...) return b(self, blk, n, ...) end
    end

    defm(Module, "define_method", function(self, b, n, name, body)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local key = sym_name(name)
        local fn = R.method_body(body, b)
        R.fn_info[fn] = { name = key, owner = self, arity = body and R.proc_arity(body) or R.fn_arity(b) }
        local vis = rawget(self, "#defvis")
        if R.ALWAYS_PRIVATE[key] then vis = "private" end
        R.add_method(self, key, fn, vis)
        return key
    end)
    defm(Module, "alias_method", function(self, _, n, new, old)
        if n ~= 2 then n = argn(n, 2, 2) end
        R.alias(self, sym_name(new), sym_name(old))
        return sym_name(new)
    end)
    defm(Module, "remove_method", function(self, _, n, ...)
        for i = 1, n < 0 and -n or n do
            local key = sym_name((select(i, ...)))
            if self["#m"][key] == nil then
                R.raise_name(R.NameError, "method '" .. key .. "' not defined in " .. module_name(self), self, key)
            end
            self["#m"][key] = nil
            self["#vis"][key] = nil
        end
        R.invalidate()
        return self
    end)
    defm(Module, "undef_method", function(self, _, n, ...)
        for i = 1, n < 0 and -n or n do R.undef(self, sym_name((select(i, ...)))) end
        return self
    end)

    local function attr(self, n, reader, writer, ...)
        local out = {}
        for i = 1, n < 0 and -n or n do
            local name = sym_name((select(i, ...)))
            local ivar = "@" .. name
            if writer then R.ivars({ ivar }) end
            if reader then
                R.add_method(self, name, function(obj) return obj[ivar] end, rawget(self, "#defvis"))
                out[#out + 1] = name
            end
            if writer then
                R.add_method(self, name .. "=", function(obj, _, _, v)
                    obj[ivar] = v
                    return v
                end, rawget(self, "#defvis"))
                out[#out + 1] = name .. "="
            end
        end
        return arr(out, #out)
    end
    defm(Module, "attr_reader", function(self, _, n, ...) return attr(self, n, true, false, ...) end)
    defm(Module, "attr", function(self, _, n, ...) return attr(self, n, true, false, ...) end)
    defm(Module, "attr_writer", function(self, _, n, ...) return attr(self, n, false, true, ...) end)
    defm(Module, "attr_accessor", function(self, _, n, ...) return attr(self, n, true, true, ...) end)

    local function names_of(n, ...)
        local out = {}
        for i = 1, n < 0 and -n or n do
            local x = select(i, ...)
            if R.is_array(x) then
                for j = 1, x.n do out[#out + 1] = sym_name(x[j]) end
            else
                out[#out + 1] = sym_name(x)
            end
        end
        return out
    end

    local function set_visibility(self, vis, n, ...)
        if n == 0 then
            self["#defvis"] = vis
            if vis ~= "private" then self["#modfunc"] = nil end
            return nil
        end
        local names = names_of(n, ...)
        for i = 1, #names do
            local name = names[i]
            local f, owner = find(self, name)
            if not f then
                R.raise_name(R.NameError, "undefined method '" .. name .. "' for class '" .. module_name(self) .. "'", self, name)
            end
            if owner == self then
                self["#vis"][name] = vis ~= "public" and vis or nil
            else
                self["#m"][name] = f
                self["#vis"][name] = vis ~= "public" and vis or nil
            end
        end
        R.invalidate()
        if n == 1 then return (...) end
        return arr({ ... }, n < 0 and -n or n)
    end
    defm(Module, "private", function(self, _, n, ...) return set_visibility(self, "private", n, ...) end)
    defm(Module, "public", function(self, _, n, ...) return set_visibility(self, "public", n, ...) end)
    defm(Module, "protected", function(self, _, n, ...) return set_visibility(self, "protected", n, ...) end)
    defm(Module, "module_function", function(self, _, n, ...)
        if n == 0 then
            self["#modfunc"] = true
            self["#defvis"] = "private"
            return nil
        end
        local names = names_of(n, ...)
        local meta = metaclass(self)
        for i = 1, #names do
            local f = find(self, names[i])
            if not f then R.raise_name(R.NameError, "undefined method '" .. names[i] .. "' for module '" .. module_name(self) .. "'", self, names[i]) end
            meta["#m"][names[i]] = f
            self["#vis"][names[i]] = "private"
        end
        R.invalidate()
        return nil
    end)
    defm(Module, "private_class_method", function(self, _, n, ...)
        local names = names_of(n, ...)
        local meta = metaclass(self)
        for i = 1, #names do
            local f = find(meta, names[i])
            if f then
                meta["#m"][names[i]] = f
                meta["#vis"][names[i]] = "private"
            end
        end
        R.invalidate()
        return nil
    end)
    defm(Module, "public_class_method", function(self, _, n, ...)
        local names = names_of(n, ...)
        local meta = metaclass(self)
        for i = 1, #names do meta["#vis"][names[i]] = nil end
        R.invalidate()
        return nil
    end)
    defm(Module, "private_constant", function() return nil end)
    defm(Module, "public_constant", function() return nil end)
    defm(Module, "module_eval", function(self, b, n)
        if b == nil then
            if n >= 1 then R.raise(R.NotImplementedError, "class_eval with a string is not supported") end
            R.raise(R.ArgumentError, "wrong number of arguments (given 0, expected 1..3)")
        end
        local saved = rawget(self, "#defvis")
        self["#defvis"] = nil
        local result = R.with_class_definee(self, function() return b(self, nil, 1, self) end)
        self["#defvis"] = saved
        return result
    end)
    defm(Module, "class_eval", Module["#m"].module_eval)
    defm(Module, "class_exec", function(self, b, n, ...)
        if b == nil then R.raise(R.LocalJumpError, "no block given (yield)") end
        local args = table.pack(...)
        return R.with_class_definee(self, function() return b(self, nil, n, tunpack(args, 1, args.n)) end)
    end)
    defm(Module, "module_exec", Module["#m"].class_exec)

    local class_definee = {}
    function R.with_class_definee(cls, fn)
        class_definee[#class_definee + 1] = cls
        local results = table.pack(pcall(fn))
        class_definee[#class_definee] = nil
        if not results[1] then error(results[2], 0) end
        return tunpack(results, 2, results.n)
    end
    local base_definee = R.definee
    function R.definee(self)
        local top = class_definee[#class_definee]
        if top and (self == top or not is_module(self)) then return top end
        return base_definee(self)
    end

    defm(Module, "const_get", function(self, _, n, name, inherit)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local key = sym_name(name)
        local scope = self
        for part in key:gmatch("[^:]+") do
            if n == 2 and inherit == false then
                local v = scope["#k"][part]
                if v == nil then R.raise_name(R.NameError, "uninitialized constant " .. module_name(scope) .. "::" .. part, scope, part) end
                scope = v
            else
                scope = R.const_get_in(scope, part, false)
            end
        end
        return scope
    end)
    defm(Module, "const_set", function(self, _, n, name, value)
        if n ~= 2 then n = argn(n, 2, 2) end
        local key = sym_name(name)
        if not smatch(key, "^[A-Z]") then R.raise_name(R.NameError, "wrong constant name " .. key, self, key) end
        return R.set_const(self, key, value)
    end)
    defm(Module, "const_defined?", function(self, _, n, name)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local key = sym_name(name)
        local scope = self
        for part in key:gmatch("[^:]+") do
            if not is_module(scope) then return false end
            local v = R.const_get_in(scope, part, true)
            if v == nil then return false end
            scope = v
        end
        return true
    end)
    defm(Module, "constants", function(self)
        local out = {}
        local seen = {}
        local anc = ancestors(self)
        for i = 1, #anc do
            local mod = anc[i]
            if mod == Object and self ~= Object then break end
            local order = mod["#kord"]
            for j = 1, #order do
                if not seen[order[j]] and mod["#k"][order[j]] ~= nil then
                    seen[order[j]] = true
                    out[#out + 1] = order[j]
                end
            end
        end
        return arr(out, #out)
    end)
    defm(Module, "remove_const", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local key = sym_name(name)
        local v = self["#k"][key]
        self["#k"][key] = nil
        R.clear_const_caches()
        return v
    end, "private")
    defm(Module, "const_missing", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local key = sym_name(name)
        local full = self == Object and key or (module_name(self) .. "::" .. key)
        R.raise_name(R.NameError, "uninitialized constant " .. full, self, key)
    end)
    defm(Module, "class_variable_get", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        local key = sym_name(name)
        local cv = R.cvar_find(self, key)
        if not cv then R.raise_name(R.NameError, "uninitialized class variable " .. key .. " in " .. module_name(self), self, key) end
        return cv[key]
    end)
    defm(Module, "class_variable_set", function(self, _, n, name, value)
        if n ~= 2 then n = argn(n, 2, 2) end
        local key = sym_name(name)
        local cv = R.cvar_find(self, key) or self["#cv"]
        cv[key] = value
        return value
    end)
    defm(Module, "class_variable_defined?", function(self, _, n, name)
        if n ~= 1 then n = argn(n, 1, 1) end
        return R.cvar_find(self, sym_name(name)) ~= nil
    end)
    defm(Module, "class_variables", function(self)
        local out = {}
        local seen = {}
        local anc = ancestors(self)
        for i = 1, #anc do
            for k in next, anc[i]["#cv"] do
                if not seen[k] then
                    seen[k] = true
                    out[#out + 1] = k
                end
            end
        end
        tsort(out)
        return arr(out, #out)
    end)
    defm(Module, "freeze", function(self)
        self["#frozen"] = true
        return self
    end)
    defm(Module, "instance_variable_get", Kernel["#m"].instance_variable_get)
    defs(Module, "new", function(_, b)
        local mod = R.new_module(nil)
        if b then R.with_class_definee(mod, function() return b(mod, nil, 1, mod) end) end
        return mod
    end)

    function R.module_dup(mod)
        local copy
        if mod["#isclass"] then
            copy = R.new_class(mod["#super"], nil)
        else
            copy = R.new_module(nil)
        end
        for k, v in next, mod["#m"] do copy["#m"][k] = v end
        for k, v in next, mod["#vis"] do copy["#vis"][k] = v end
        for k, v in next, mod["#k"] do copy["#k"][k] = v end
        for i, v in next, mod["#kord"] do copy["#kord"][i] = v end
        for i, v in next, mod["#inc"] do copy["#inc"][i] = v end
        return copy
    end

    function R.allocator(cls, fn)
        cls["#alloc"] = fn
    end

    local function allocate(cls)
        if cls["#sing"] then R.raise(R.TypeError, "can't create instance of singleton class") end
        local alloc = cls["#alloc"]
        if alloc then return alloc(cls) end
        return setmetatable({}, instance_mt(cls))
    end
    R.allocate = allocate

    defm(Class, "allocate", function(self) return allocate(self) end)
    defm(Class, "new", function(self, b, n, ...)
        local obj = allocate(self)
        local init = instance_mt(self).__index["#all"].initialize
        if init then init(obj, b, n, ...) end
        return obj
    end)
    defm(Class, "superclass", function(self)
        local s = self["#super"]
        while s and s["#sing"] and not self["#sing"] do s = s["#super"] end
        return s
    end)
    defm(Class, "class", function(self) return real_class(self) end)
    defm(Class, "subclasses", function(self)
        local out = {}
        for mod in next, R.all_modules_list() do
            if mod["#isclass"] and not mod["#sing"] and mod["#super"] == self then out[#out + 1] = mod end
        end
        return arr(out, #out)
    end)
    defm(Class, "instance_methods", Module["#m"].instance_methods)
    defs(Class, "new", function(_, b, n, super)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if super ~= nil and not R.is_class(super) then
            R.raise(R.TypeError, "superclass must be an instance of Class (given " .. R.describe(super) .. ")")
        end
        local cls = R.new_class(super or Object, nil)
        local parent = super or Object
        local hook = find(class_of(parent), "inherited")
        if hook and hook ~= R.default_hook_one then hook(parent, nil, 1, cls) end
        if b then R.with_class_definee(cls, function() return b(cls, nil, 1, cls) end) end
        return cls
    end)

    defm(NilClass, "to_s", function() return str("") end)
    defm(NilClass, "to_a", function() return arr({}, 0) end)
    defm(NilClass, "to_h", function() return R.hash_new() end)
    defm(NilClass, "to_i", function() return 0 end)
    defm(NilClass, "to_f", function() return R.float(0) end)
    defm(NilClass, "inspect", function() return str("nil") end)
    defm(NilClass, "nil?", function() return true end)
    defm(NilClass, "&", function() return false end)
    defm(NilClass, "|", function(_, _, _, other) return truthy(other) end)
    defm(NilClass, "^", function(_, _, _, other) return truthy(other) end)
    defm(NilClass, "==", function(_, _, _, other) return other == nil end)
    defm(NilClass, "=~", function() return nil end)
    metaclass(NilClass)["#m"].new = false
    metaclass(TrueClass)["#m"].new = false
    metaclass(FalseClass)["#m"].new = false

    defm(TrueClass, "to_s", function() return str("true") end)
    defm(TrueClass, "inspect", function() return str("true") end)
    defm(TrueClass, "&", function(_, _, _, other) return truthy(other) end)
    defm(TrueClass, "|", function() return true end)
    defm(TrueClass, "^", function(_, _, _, other) return not truthy(other) end)
    defm(TrueClass, "!", function() return false end)
    defm(TrueClass, "==", function(_, _, _, other) return other == true end)
    defm(TrueClass, "===", function(_, _, _, other) return other == true end)
    defm(FalseClass, "to_s", function() return str("false") end)
    defm(FalseClass, "inspect", function() return str("false") end)
    defm(FalseClass, "&", function() return false end)
    defm(FalseClass, "|", function(_, _, _, other) return truthy(other) end)
    defm(FalseClass, "^", function(_, _, _, other) return truthy(other) end)
    defm(FalseClass, "!", function() return true end)
    defm(FalseClass, "==", function(_, _, _, other) return other == false end)
    defm(FalseClass, "===", function(_, _, _, other) return other == false end)

    defs(Exception, "exception", function(self, b, n, ...)
        return send(self, "new", ...)
    end)
    defm(Exception, "initialize", function(self, _, n, msg)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        fields(self)["#msg"] = msg
        return nil
    end, "private")
    defm(Exception, "exception", function(self, _, n, msg)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 0 or rawequal(msg, self) then return self end
        local copy = R.dup(self, true)
        fields(copy)["#msg"] = msg
        return copy
    end)
    defm(Exception, "to_s", function(self)
        local msg = rawget(fields(self), "#msg")
        if msg == nil then return str(module_name(real_class(self))) end
        return str(R.tos(msg))
    end)
    defm(Exception, "message", function(self) return str(R.tos(send(self, "to_s"))) end)
    defm(Exception, "detailed_message", function(self)
        return str(R.message_text(self) .. " (" .. module_name(real_class(self)) .. ")")
    end)
    defm(Exception, "full_message", function(self) return str(R.error_report(self)) end)
    defm(Exception, "inspect", function(self)
        local cls = module_name(real_class(self))
        local msg = R.tos(send(self, "to_s"))
        if msg == "" then return str(cls) end
        if msg == cls then return str(cls) end
        if sfind(msg, "\n", 1, true) then return str("#<" .. cls .. ": " .. R.inspect(R.str(msg)) .. ">") end
        return str("#<" .. cls .. ": " .. msg .. ">")
    end)
    defm(Exception, "backtrace", function(self)
        local bt = rawget(fields(self), "#bt")
        if bt == nil then return nil end
        if R.is_array(bt) then return bt end
        local out = {}
        for i = 1, #bt do out[i] = str(bt[i]) end
        return arr(out, #out)
    end)
    defm(Exception, "backtrace_locations", function() return nil end)
    defm(Exception, "set_backtrace", function(self, _, n, bt)
        if n ~= 1 then n = argn(n, 1, 1) end
        fields(self)["#bt"] = R.backtrace_from(bt)
        return bt
    end)
    defm(Exception, "cause", function(self)
        local c = rawget(fields(self), "#cause")
        if c == false then return nil end
        return c
    end)
    defm(Exception, "==", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if rawequal(self, other) then return true end
        if real_class(self) ~= real_class(other) then return false end
        return R.eq(send(self, "message"), send(other, "message"))
    end)

    function R.backtrace_from(bt)
        if bt == nil then return nil end
        if R.is_string(bt) then return { R.sv(bt) } end
        if R.is_array(bt) then
            local out = {}
            for i = 1, bt.n do out[i] = R.tos(bt[i]) end
            return out
        end
        R.raise(R.TypeError, "backtrace must be an Array of String")
    end

    function R.array_to_lua_strings(a)
        local out = {}
        for i = 1, a.n do out[i] = R.tos(a[i]) end
        return out
    end

    local function ivar_reader(cls, name, ivar)
        defm(cls, name, function(self) return rawget(fields(self), ivar) end)
    end
    ivar_reader(R.NameError, "name", "@name")
    ivar_reader(R.NameError, "receiver", "@receiver")
    ivar_reader(R.KeyError, "key", "@key")
    ivar_reader(R.KeyError, "receiver", "@receiver")
    ivar_reader(R.StopIteration, "result", "@result")
    ivar_reader(R.FrozenError, "receiver", "@receiver")
    ivar_reader(R.UncaughtThrowError, "tag", "@tag")
    ivar_reader(R.UncaughtThrowError, "value", "@value")
    ivar_reader(R.NoMatchingPatternKeyError, "key", "@key")
    defm(R.SystemExit, "status", function(self) return rawget(fields(self), "@status") or 0 end)
    defm(R.SystemExit, "success?", function(self) return (rawget(fields(self), "@status") or 0) == 0 end)
    defm(R.NameError, "initialize", function(self, _, n, ...)
        local count, kw = kwsplit(n, ...)
        local msg, name = ...
        fields(self)["#msg"] = count >= 1 and msg or nil
        if count >= 2 then fields(self)["@name"] = name end
        if kw ~= nil then
            local r = R.hash_get_none(kw, "receiver")
            if r ~= R.NONE then fields(self)["@receiver"] = r end
        end
        return nil
    end, "private")
    defm(R.KeyError, "initialize", function(self, _, n, ...)
        local count, kw = kwsplit(n, ...)
        local msg = ...
        fields(self)["#msg"] = count >= 1 and msg or nil
        if kw ~= nil then
            local k = R.hash_get_none(kw, "key")
            if k ~= R.NONE then fields(self)["@key"] = k end
            local r = R.hash_get_none(kw, "receiver")
            if r ~= R.NONE then fields(self)["@receiver"] = r end
        end
        return nil
    end, "private")
    defm(R.SystemExit, "initialize", function(self, _, n, a, b)
        if n < 0 or n > 2 then n = argn(n, 0, 2) end
        local status, msg = 0, nil
        if type(a) == "boolean" then
            status = a and 0 or 1
            msg = b
        elseif type(a) == "number" then
            status = a
            msg = b
        else
            msg = a
        end
        fields(self)["@status"] = status
        fields(self)["#msg"] = msg or str("exit")
        return nil
    end, "private")

    local function cmp(a, b)
        local c = send1(a, "<=>", b)
        if c == nil then
            R.cmp_fail(a, b)
        end
        return R.cmp_int(c)
    end
    R.cmp = cmp

    defm(Comparable, "==", function(self, _, n, other)
        if n ~= 1 then n = argn(n, 1, 1) end
        if rawequal(self, other) then return true end
        local c = send1(self, "<=>", other)
        if c == nil then return false end
        return R.cmp_int(c) == 0
    end)
    defm(Comparable, "<", function(self, _, _, other) return cmp(self, other) < 0 end)
    defm(Comparable, "<=", function(self, _, _, other) return cmp(self, other) <= 0 end)
    defm(Comparable, ">", function(self, _, _, other) return cmp(self, other) > 0 end)
    defm(Comparable, ">=", function(self, _, _, other) return cmp(self, other) >= 0 end)
    defm(Comparable, "between?", function(self, _, n, lo, hi)
        if n ~= 2 then n = argn(n, 2, 2) end
        return cmp(self, lo) >= 0 and cmp(self, hi) <= 0
    end)
    defm(Comparable, "clamp", function(self, _, n, lo, hi)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        if n == 1 then
            if not R.is_range(lo) then R.raise(R.TypeError, "wrong argument type " .. module_name(real_class(lo)) .. " (expected Range)") end
            lo, hi = R.range_bounds(lo)
        end
        if lo ~= nil and hi ~= nil and cmp(lo, hi) > 0 then R.raise(R.ArgumentError, "min argument must be less than or equal to max argument") end
        if lo ~= nil and cmp(self, lo) < 0 then return lo end
        if hi ~= nil and cmp(self, hi) > 0 then return hi end
        return self
    end)

    function R.all_modules_list()
        local list = {}
        local function walk(mod, seen)
            if seen[mod] then return end
            seen[mod] = true
            list[mod] = true
            for _, v in next, mod["#k"] do
                if is_module(v) then walk(v, seen) end
            end
        end
        walk(Object, {})
        return list
    end
end
