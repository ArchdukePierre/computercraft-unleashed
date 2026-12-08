-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Classes for the Python runtime: creating classes, instances, descriptors,
`super`, and the methods of `object` and `type`.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local P = py.P
    local K = py.K
    local DICT, ORDER, NAME, QUAL, MOD, BASES, MRO, FLAGS, CACHE, SUBS, MROSET =
        K.DICT, K.ORDER, K.NAME, K.QUAL, K.MOD, K.BASES, K.MRO, K.FLAGS, K.CACHE, K.SUBS, K.MROSET
    local type, getmetatable, setmetatable, rawget, rawset, select, error, pcall = type, getmetatable, setmetatable, rawget, rawset, select, error, pcall
    local sformat, tunpack = string.format, table.unpack
    local TypeType, ObjectType = py.type, py.object
    local Exc, throw = py.Exc, py.throw
    local lookup, typeof, type_name = py.lookup, py.typeof, py.type_name
    local None = py.None
    local builtin = py.builtin

    local LUA_META = {
        __call = true, __newindex = true, __index = true, __name = true, __tostring = true, __mode = true, __gc = true,
        __len = true, __eq = true, __lt = true, __le = true, __add = true, __sub = true, __mul = true, __div = true,
        __mod = true, __pow = true, __unm = true, __concat = true, __metatable = true, __pairs = true, __ipairs = true,
    }

    local NotImplementedType = py.builtin_class("NotImplementedType", nil, "object")
    local NotImplemented = setmetatable({}, NotImplementedType)
    py.NotImplemented = NotImplemented
    local EllipsisType = py.builtin_class("ellipsis", nil, "object")
    local Ellipsis = setmetatable({}, EllipsisType)
    py.Ellipsis = Ellipsis
    P.Ellipsis = Ellipsis

    local DescriptorTypes = {}
    local TYPE_PRIORITY

    local not_callable = function(o) throw(Exc.TypeError, "'%s' object is not callable", type_name(o)) end
    local instance_call = function(o, ...)
        local c = getmetatable(o)
        local m = lookup(c, "__call__")
        if m == nil then not_callable(o) end
        return m(o, ...)
    end

    local refresh

    refresh = function(T)
        local f = T[FLAGS]
        T[CACHE] = {}
        local mro = T[MRO]
        local resolved = {}
        for i = #mro, 1, -1 do
            local d = mro[i][DICT]
            for k, v in pairs(d) do resolved[k] = v end
        end
        for k, v in pairs(T) do
            if type(k) == "string" and not LUA_META[k] and type(v) == "function" then rawset(T, k, nil) end
        end
        local datanames = {}
        local anyData = false
        local managed = f.managed_base or false
        local getattribute = resolved.__getattribute__
        if getattribute == py.object_getattribute then getattribute = nil end
        local setattr = resolved.__setattr__
        if setattr == py.object_setattr_method then setattr = nil end
        local delattr = resolved.__delattr__
        if delattr == py.object_delattr_method then delattr = nil end
        if getattribute or setattr then managed = true end
        for k, v in pairs(resolved) do
            if type(v) == "table" then
                local vc = getmetatable(v)
                if vc and rawget(vc, FLAGS) and vc[FLAGS].datadesc then
                    datanames[k] = true
                    if not rawget(v, "object_attr") then anyData = true end
                end
            end
        end
        if not managed and not f.meta then
            for k, v in pairs(resolved) do
                if type(k) == "string" and not LUA_META[k] and type(v) == "function" then rawset(T, k, v) end
            end
        end
        f.datanames = datanames
        f.managed = managed
        f.getattribute = getattribute
        f.getattr = resolved.__getattr__
        f.setattr = setattr
        f.delattr = delattr
        f.special = getattribute ~= nil or f.meta == true or f.module == true
        f.plainset = not anyData and not setattr and not f.nodict and not f.slots and not f.meta and not managed and not f.module
        local get = resolved.__get__
        local set = resolved.__set__
        local delete = resolved.__delete__
        if not f.builtin_descriptor then
            if get ~= nil then
                f.get = function(d, o, c) return get(d, o == nil and None or o, c or None) end
            else
                f.get = nil
            end
            if set ~= nil or delete ~= nil then
                f.datadesc = true
                f.set = set and function(d, o, v) return set(d, o, v) end
                f.delete = delete and function(d, o) return delete(d, o) end
            else
                f.datadesc = nil
                f.set, f.delete = nil, nil
            end
        end
        if (anyData or setattr or f.slots) and not f.meta and not f.builtin then
            rawset(T, "__newindex", py.instance_newindex)
        else
            rawset(T, "__newindex", nil)
        end
        if f.meta then rawset(T, "__newindex", py.class_newindex) end
        if resolved.__call__ ~= nil and not f.meta then
            rawset(T, "__call", instance_call)
        elseif not f.meta and not f.keepcall then
            rawset(T, "__call", not_callable)
        end
        if f.meta and T ~= TypeType and rawget(TypeType, "__call") then
            local c = resolved.__call__
            if c ~= nil and c ~= TypeType[DICT].__call__ then
                f.metacall = c
                rawset(T, "__call", function(cls, ...) return c(cls, ...) end)
            else
                f.metacall = nil
                rawset(T, "__call", rawget(TypeType, "__call"))
            end
        end
        if not f.builtin_truth then f.truth = nil end
        f.unhashable = resolved.__hash__ == None
        for i = 1, #T[SUBS] do refresh(T[SUBS][i]) end
    end
    py.refresh = refresh

    function py.class_newindex(T, k, v)
        if type(k) ~= "string" or LUA_META[k] or not rawget(T, MRO) then return rawset(T, k, v) end
        local setattr = getmetatable(T)[FLAGS].setattr
        if setattr then return setattr(T, k, v) end
        return py.type_setattr(T, k, v)
    end

    py.instance_newindex = function(o, k, v)
        if type(k) ~= "string" then return rawset(o, k, v) end
        return py.setattr_slow(o, k, v)
    end

    local function def(T, name, value, meta)
        if type(value) == "function" and meta ~= false then builtin(name, value, meta) end
        T[DICT][name] = value
        local order = T[ORDER]
        order[#order + 1] = name
    end
    py.def = def

    local PropertyType = py.builtin_class("property", nil, "object")
    local StaticMethodType = py.builtin_class("staticmethod", nil, "object")
    local ClassMethodType = py.builtin_class("classmethod", nil, "object")
    py.property, py.staticmethod, py.classmethod = PropertyType, StaticMethodType, ClassMethodType
    PropertyType[FLAGS].builtin_descriptor = true
    PropertyType[FLAGS].datadesc = true
    PropertyType[FLAGS].get = function(d, o)
        if o == nil or o == None then return d end
        local fget = d.fget
        if fget == None then throw(Exc.AttributeError, "unreadable attribute") end
        return fget(o)
    end
    PropertyType[FLAGS].set = function(d, o, v)
        local fset = d.fset
        if fset == None then throw(Exc.AttributeError, "can't set attribute") end
        fset(o, v)
    end
    PropertyType[FLAGS].delete = function(d, o)
        local fdel = d.fdel
        if fdel == None then throw(Exc.AttributeError, "can't delete attribute") end
        fdel(o)
    end
    StaticMethodType[FLAGS].builtin_descriptor = true
    StaticMethodType[FLAGS].get = function(d) return d.__func__ end
    ClassMethodType[FLAGS].builtin_descriptor = true
    ClassMethodType[FLAGS].get = function(d, o, c)
        if c == nil or c == None then c = typeof(o) end
        return py.bound_method(d.__func__, c)
    end
    DescriptorTypes[PropertyType] = true

    local function new_property(fget, fset, fdel, doc)
        local p = setmetatable({ fget = fget or None, fset = fset or None, fdel = fdel or None }, PropertyType)
        if doc == nil or doc == None then
            doc = None
            if fget and fget ~= None then
                local m = py.fmeta(fget)
                if type(fget) == "function" and m and m.doc then doc = m.doc end
            end
        end
        rawset(p, "__doc__", doc)
        return p
    end
    def(PropertyType, "__new__", function(_, fget, fset, fdel, doc) return new_property(fget, fset, fdel, doc) end,
        { args = { "cls", "fget", "fset", "fdel", "doc" }, ndefaults = 4, static = true })
    def(PropertyType, "__init__", function() end, { args = { "self" }, vararg = "args", kwarg = "kw" })
    def(PropertyType, "getter", function(self, f) return new_property(f, self.fset, self.fdel, self.__doc__) end)
    def(PropertyType, "setter", function(self, f) return new_property(self.fget, f, self.fdel, self.__doc__) end)
    def(PropertyType, "deleter", function(self, f) return new_property(self.fget, self.fset, f, self.__doc__) end)
    def(PropertyType, "__get__", function(self, o) return PropertyType[FLAGS].get(self, o) end)
    def(PropertyType, "__set__", function(self, o, v) return PropertyType[FLAGS].set(self, o, v) end)
    def(PropertyType, "__delete__", function(self, o) return PropertyType[FLAGS].delete(self, o) end)

    def(StaticMethodType, "__new__", function(_, f) return setmetatable({ __func__ = f, __wrapped__ = f }, StaticMethodType) end,
        { args = { "cls", "f" }, static = true })
    def(StaticMethodType, "__init__", function() end, { args = { "self" }, vararg = "args" })
    def(StaticMethodType, "__get__", function(self) return self.__func__ end)
    def(ClassMethodType, "__new__", function(_, f) return setmetatable({ __func__ = f, __wrapped__ = f }, ClassMethodType) end,
        { args = { "cls", "f" }, static = true })
    def(ClassMethodType, "__init__", function() end, { args = { "self" }, vararg = "args" })
    def(ClassMethodType, "__get__", function(self, o, c)
        if c == nil or c == None then c = typeof(o) end
        return py.bound_method(self.__func__, c)
    end, { args = { "self", "obj", "type" }, ndefaults = 1 })

    local function staticmethod(f) return setmetatable({ __func__ = f, __wrapped__ = f }, StaticMethodType) end
    local function classmethod(f) return setmetatable({ __func__ = f, __wrapped__ = f }, ClassMethodType) end
    py.make_staticmethod, py.make_classmethod = staticmethod, classmethod

    local object_new, object_init

    local function type_call(cls, ...)
        if cls == TypeType then
            local n = select("#", ...)
            if n == 1 then return typeof((...)) end
            if n == 3 then return py.type_new(TypeType, ...) end
            throw(Exc.TypeError, "type() takes 1 or 3 arguments")
        end
        local f = cls[FLAGS]
        local ctor = f.ctor
        if ctor then return ctor(...) end
        local new = f.new
        if new == nil then new = lookup(cls, "__new__") f.new = new end
        local obj
        if new == object_new then
            if f.abstract and next(f.abstract) then py.abstract_error(cls) end
            obj = setmetatable({}, cls)
            local init = lookup(cls, "__init__")
            if init == object_init then
                if select("#", ...) > 0 then
                    throw(Exc.TypeError, "%s() takes no arguments", cls[NAME])
                end
                return obj
            end
            local r = init(obj, ...)
            if r ~= None and r ~= nil then throw(Exc.TypeError, "__init__() should return None, not '%s'", type_name(r)) end
            return obj
        end
        if type(new) == "table" and getmetatable(new) == StaticMethodType then new = new.__func__ end
        obj = new(cls, ...)
        if py.isinstance(obj, cls) then
            local init = lookup(cls, "__init__")
            if init ~= object_init and init ~= nil then
                local r = init(obj, ...)
                if r ~= None and r ~= nil then throw(Exc.TypeError, "__init__() should return None, not '%s'", type_name(r)) end
            end
        end
        return obj
    end
    py.type_call = type_call
    TypeType.__call = type_call

    function py.type_call_kw(cls, args, npos, kw)
        if cls == TypeType then return type_call(cls, tunpack(args, 1, npos)) end
        local new = lookup(cls, "__new__")
        if type(new) == "table" and getmetatable(new) == StaticMethodType then new = new.__func__ end
        local obj
        local f = cls[FLAGS]
        if new == object_new then
            if f.abstract and next(f.abstract) then py.abstract_error(cls) end
            obj = setmetatable({}, cls)
        else
            local a = { cls }
            for i = 1, npos do a[i + 1] = args[i] end
            obj = py.call_dict(new, a, npos + 1, py.copy_kw(kw))
        end
        if py.isinstance(obj, cls) then
            local init = lookup(cls, "__init__")
            if init == object_init then
                if new == object_new and (npos > 0 or next(kw[0])) then
                    throw(Exc.TypeError, "%s() takes no arguments", cls[NAME])
                end
            elseif init ~= nil then
                local a = { obj }
                for i = 1, npos do a[i + 1] = args[i] end
                py.call_dict(init, a, npos + 1, kw)
            end
        end
        return obj
    end

    function py.copy_kw(kw)
        local c = { [0] = {} }
        for i = 1, #kw[0] do
            local k = kw[0][i]
            c[k] = kw[k]
            c[0][i] = k
        end
        return c
    end

    function py.abstract_error(cls)
        local names = {}
        for k in pairs(cls[FLAGS].abstract) do names[#names + 1] = k end
        table.sort(names)
        local list = table.concat(names, ", ")
        throw(Exc.TypeError, "Can't instantiate abstract class %s with abstract method%s %s", cls[NAME], #names == 1 and "" or "s", list)
    end

    object_new = function(cls)
        if not py.isclass(cls) then throw(Exc.TypeError, "object.__new__(X): X is not a type object (%s)", type_name(cls)) end
        local f = cls[FLAGS]
        if f.abstract and next(f.abstract) then py.abstract_error(cls) end
        local base = f.base
        if base ~= "object" and base ~= "exception" then
            return py.layout_new(cls)
        end
        return setmetatable({}, cls)
    end
    object_init = function() return None end
    py.object_new, py.object_init = object_new, object_init
    def(ObjectType, "__new__", object_new, { args = { "cls" }, vararg = "args", kwarg = "kwargs", static = true })
    def(ObjectType, "__init__", object_init, { args = { "self" }, vararg = "args", kwarg = "kwargs" })

    local ids = setmetatable({}, { __mode = "k" })
    local next_id = 140000000000000
    local function id(x)
        local t = type(x)
        if t == "table" or t == "function" or t == "thread" then
            local v = ids[x]
            if not v then
                next_id = next_id + 16 * 3
                v = next_id
                ids[x] = v
            end
            return v
        end
        if t == "number" then return x % 1 == 0 and 94000000000000 + x * 32 or 139000000000000 end
        if t == "string" then
            local h = 0
            for i = 1, #x do h = (h * 31 + x:byte(i)) % 4294967296 end
            return 138000000000000 + h * 16
        end
        if t == "boolean" then return x and 9437952 or 9437920 end
        return 0
    end
    py.id = id

    local function default_repr(o)
        local c = getmetatable(o)
        local mod = c[MOD]
        local qual = c[QUAL]
        if mod and mod ~= "builtins" then qual = mod .. "." .. qual end
        return sformat("<%s object at 0x%x>", qual, id(o))
    end
    py.default_repr = default_repr

    def(ObjectType, "__repr__", default_repr)
    def(ObjectType, "__str__", function(o) return py.repr(o) end)
    def(ObjectType, "__eq__", function(a, b) if a == b then return true end return NotImplemented end)
    def(ObjectType, "__ne__", function(a, b)
        local c = typeof(a)
        local eq = lookup(c, "__eq__")
        local r = eq(a, b)
        if r == NotImplemented then return NotImplemented end
        return not py.truth(r)
    end)
    def(ObjectType, "__hash__", function(o) return id(o) / 16 end)
    def(ObjectType, "__format__", function(o, spec)
        if spec ~= "" then
            throw(Exc.TypeError, "unsupported format string passed to %s.__format__", type_name(o))
        end
        return py.str(o)
    end)
    def(ObjectType, "__init_subclass__", classmethod(builtin("__init_subclass__", function() return None end,
        { args = { "cls" }, kwarg = "kwargs" })))
    def(ObjectType, "__subclasshook__", classmethod(builtin("__subclasshook__", function() return NotImplemented end)))
    def(ObjectType, "__dir__", function(o) return py.dir(o) end)
    def(ObjectType, "__reduce_ex__", function(o) return py.tuple_of({ typeof(o), py.empty_tuple }) end)
    def(ObjectType, "__reduce__", function(o) return py.tuple_of({ typeof(o), py.empty_tuple }) end)
    for _, name in ipairs({ "__lt__", "__le__", "__gt__", "__ge__" }) do
        def(ObjectType, name, function() return NotImplemented end)
    end
    def(ObjectType, "__sizeof__", function() return 32 end)

    py.object_getattribute = function(o, k) return py.getattr_plain(o, k) end
    py.object_setattr_method = function(o, k, v) py.object_setattr(o, k, v) return None end
    py.object_delattr_method = function(o, k) py.object_delattr(o, k) return None end
    def(ObjectType, "__getattribute__", py.object_getattribute)
    def(ObjectType, "__setattr__", py.object_setattr_method)
    def(ObjectType, "__delattr__", py.object_delattr_method)

    function py.getattr_plain(o, k)
        local c = typeof(o)
        local f = c[FLAGS]
        if f.meta then return py.type_getattr(o, k) end
        local d = lookup(c, k)
        if d ~= nil and type(d) == "table" then
            local dc = getmetatable(d)
            if dc and rawget(dc, FLAGS) and dc[FLAGS].datadesc then return py.bind(d, o, c) end
        end
        if type(o) == "table" then
            local dict = f.managed and rawget(o, 0) or o
            if dict then
                local v = rawget(dict, k)
                if v ~= nil then return v end
            end
        end
        if d ~= nil then return py.bind(d, o, c) end
        return py.attr_error(o, k)
    end

    local ClassAttr = py.builtin_class("getset_descriptor", nil, "object")
    ClassAttr[FLAGS].builtin_descriptor = true
    ClassAttr[FLAGS].datadesc = true
    ClassAttr[FLAGS].get = function(d, o, c)
        if o == nil or o == None then
            if d.cls_get then return d.cls_get(c) end
            return d
        end
        return d.get(o)
    end
    ClassAttr[FLAGS].set = function(d, o, v)
        if not d.set then throw(Exc.AttributeError, "attribute '%s' of '%s' objects is not writable", d.name, type_name(o)) end
        d.set(o, v)
    end
    local function getset(name, get, set)
        return setmetatable({ name = name, get = get, set = set }, ClassAttr)
    end
    py.getset = getset
    def(ClassAttr, "__repr__", function(d)
        return sformat("<%s '%s' of '%s' objects>", d.member and "member" or "attribute", d.name, d.owner or "object")
    end)

    function py.weakref_ok(T)
        local layout = T[FLAGS].base
        if layout == "int" or layout == "tuple" or layout == "set" or layout == "frozenset" then return false end
        if layout == "bytes" then return py.bytearray ~= nil and T[MROSET][py.bytearray] ~= nil end
        return true
    end

    local function introduces_dict(T)
        if T[FLAGS].builtin or T == ObjectType or rawget(T[DICT], "__slots__") ~= nil then return false end
        local mro = T[MRO]
        for i = 2, #mro do
            local C = mro[i]
            if C ~= ObjectType and not C[FLAGS].builtin and rawget(C[DICT], "__slots__") == nil then return false end
        end
        return true
    end
    py.introduces_dict = introduces_dict

    local class_attr = getset("__class__", function(o) return typeof(o) end, function(o, cls)
        if type(o) ~= "table" or not py.isclass(cls) then throw(Exc.TypeError, "__class__ assignment only supported for heap types") end
        setmetatable(o, cls)
    end)
    rawset(class_attr, "object_attr", true)
    def(ObjectType, "__class__", class_attr)
    local dict_attr = getset("__dict__", function(o) return py.instance_dict_view(o) end, nil)
    rawset(dict_attr, "object_attr", true)
    def(ObjectType, "__dict__", dict_attr)
    ObjectType[DICT].__doc__ = "The base class of the class hierarchy."

    local function check_bases(bases)
        for i = 1, #bases do
            local b = bases[i]
            if not py.isclass(b) then
                throw(Exc.TypeError, "bases must be types")
            end
            if b[FLAGS].final then
                throw(Exc.TypeError, "type '%s' is not an acceptable base type", b[NAME])
            end
        end
    end

    local function layout_of(bases)
        local layout = "object"
        local layoutBase
        for i = 1, #bases do
            local b = bases[i][FLAGS].base or "object"
            if b ~= "object" then
                if layout ~= "object" and b ~= layout and not (layout == "exception" and b == "exception") then
                    throw(Exc.TypeError, "multiple bases have instance lay-out conflict")
                end
                layout = b
                layoutBase = bases[i]
            end
        end
        return layout, layoutBase
    end

    local function create_class(meta, name, bases, ns, kw)
        if #bases == 0 then bases = { ObjectType } end
        check_bases(bases)
        local T = {
            [DICT] = {}, [ORDER] = {}, [NAME] = name, [QUAL] = name, [MOD] = "__main__", [BASES] = bases, [MRO] = {},
            [FLAGS] = { datanames = {} }, [CACHE] = {}, [SUBS] = {}, [MROSET] = {},
        }
        T.__name = name
        local f = T[FLAGS]
        local layout, layoutBase = layout_of(bases)
        f.base = layout
        f.layout_base = layoutBase
        if meta ~= TypeType or meta[MROSET][TypeType] and meta ~= TypeType then
            f.meta = meta[MROSET][TypeType] == true and false or nil
        end
        local dict, order = T[DICT], T[ORDER]
        for k, v in py.dict_iter_kv(ns) do
            if type(k) == "string" then
                if dict[k] == nil then order[#order + 1] = k end
                dict[k] = v
            end
        end
        if dict.__qualname__ then
            T[QUAL] = dict.__qualname__
            dict.__qualname__ = nil
        end
        if dict.__module__ then T[MOD] = dict.__module__ end
        if dict.__doc__ == nil then
            dict.__doc__ = None
            order[#order + 1] = "__doc__"
        end
        if dict.__eq__ ~= nil and dict.__hash__ == nil then
            dict.__hash__ = None
            order[#order + 1] = "__hash__"
        end
        if type(dict.__new__) == "function" then dict.__new__ = staticmethod(dict.__new__) end
        if type(dict.__init_subclass__) == "function" then dict.__init_subclass__ = classmethod(dict.__init_subclass__) end
        if type(dict.__class_getitem__) == "function" then dict.__class_getitem__ = classmethod(dict.__class_getitem__) end
        local slots = dict.__slots__
        if slots ~= nil then
            local names = {}
            if type(slots) == "string" then
                names[slots] = true
            else
                for _, v in py.iterate(slots) do names[v] = true end
            end
            if not names.__dict__ then
                local inherited = {}
                local hasDict = false
                for i = 1, #bases do
                    local bf = bases[i][FLAGS]
                    if bases[i] ~= ObjectType and not bf.slots and bf.base == "object" then hasDict = true end
                    if bf.slots then for k in pairs(bf.slots) do inherited[k] = true end end
                end
                if not hasDict then
                    for k in pairs(inherited) do names[k] = true end
                    f.slots = names
                end
            end
            for k in pairs(names) do
                if k ~= "__dict__" and k ~= "__weakref__" then
                    if dict[k] ~= nil then
                        throw(Exc.ValueError, "'%s' in __slots__ conflicts with class variable", k)
                    end
                end
            end
        else
            for i = 1, #bases do
                local bf = bases[i][FLAGS]
                if bf.slots and #bases == 1 then
                    f.slots = nil
                end
            end
        end
        if meta ~= TypeType then
            f.meta = meta[FLAGS].metameta or nil
        end
        setmetatable(T, meta)
        if not py.set_bases(T, bases) then
            throw(Exc.TypeError, "Cannot create a consistent method resolution order (MRO) for bases %s",
                table.concat((function()
                    local n = {}
                    for i = 1, #bases do n[i] = bases[i][NAME] end
                    return n
                end)(), ", "))
        end
        if T[MROSET][TypeType] then
            f.meta = true
            T.__call = TypeType.__call
        end
        for i = #T[MRO], 2, -1 do
            local bf = T[MRO][i][FLAGS]
            if bf.managed_base then f.managed_base = true end
            if bf.truth_from then f.truth = bf.truth_from end
            if bf.kwcall then f.kwcall = bf.kwcall end
        end
        local abstract = {}
        local anyAbstract = false
        local abcmeta = py.ABCMeta
        local enforce = abcmeta ~= nil and getmetatable(T)[MROSET][abcmeta] == true
        for k, v in pairs(enforce and dict or {}) do
            if py.is_abstract(v) then abstract[k] = true anyAbstract = true end
        end
        for i = 1, enforce and #bases or 0 do
            local ba = bases[i][FLAGS].abstract
            if ba then
                for k in pairs(ba) do
                    local v = nil
                    for j = 1, #T[MRO] do
                        v = T[MRO][j][DICT][k]
                        if v ~= nil then break end
                    end
                    if py.is_abstract(v) then abstract[k] = true anyAbstract = true end
                end
            end
        end
        if anyAbstract then f.abstract = abstract end
        refresh(T)
        for i = 1, #order do
            local k = order[i]
            local v = dict[k]
            if type(v) == "table" then
                local vc = getmetatable(v)
                if vc and rawget(vc, FLAGS) then
                    local sn = lookup(vc, "__set_name__")
                    if sn then sn(v, T, k) end
                end
            end
        end
        local parent = T[MRO][2]
        if parent then
            local isc = nil
            for j = 2, #T[MRO] do
                isc = T[MRO][j][DICT].__init_subclass__
                if isc ~= nil then break end
            end
            if isc and getmetatable(isc) == ClassMethodType then
                local fn = isc.__func__
                if kw and next(kw[0]) then
                    local args = { T }
                    py.call_dict(fn, args, 1, kw)
                else
                    fn(T)
                end
            end
        end
        return T
    end
    py.create_class = create_class

    function py.is_abstract(v)
        if type(v) == "function" then
            local fa = py.func_attrs[v]
            return fa ~= nil and fa.__isabstractmethod__ == true
        end
        if type(v) == "table" then
            local c = getmetatable(v)
            if c == StaticMethodType or c == ClassMethodType then return py.is_abstract(v.__func__) end
            if c == PropertyType then return py.is_abstract(v.fget) end
            if rawget(v, "__isabstractmethod__") == true then return true end
            if c ~= nil and rawget(c, FLAGS) and not c[FLAGS].builtin then
                local ok, r = pcall(py.getattr_or_nil, v, "__isabstractmethod__")
                return ok and r ~= nil and py.truth(r)
            end
        end
        return false
    end

    function py.type_new(meta, name, bases, ns, kw)
        if type(name) ~= "string" then throw(Exc.TypeError, "type.__new__() argument 1 must be str, not %s", type_name(name)) end
        local list = {}
        for _, v in py.iterate(bases) do list[#list + 1] = v end
        if not py.isinstance(ns, py.dict) then throw(Exc.TypeError, "type.__new__() argument 3 must be dict, not %s", type_name(ns)) end
        return create_class(meta, name, list, ns, kw)
    end

    local function mro_names(T)
        local out = {}
        for i = 1, #T[MRO] do out[i] = T[MRO][i] end
        return py.tuple_of(out)
    end
    def(TypeType, "__new__", function(meta, name, bases, ns, ...)
        if bases == nil then return typeof(name) end
        return py.type_new(meta, name, bases, ns)
    end, { args = { "cls", "name", "bases", "dict" }, ndefaults = 2, static = true, kwarg = "kw" })
    def(TypeType, "__init__", function() return None end, { args = { "cls" }, vararg = "args", kwarg = "kw" })
    def(TypeType, "__repr__", function(T)
        local mod = T[MOD]
        if mod == "builtins" then return sformat("<class '%s'>", T[QUAL]) end
        return sformat("<class '%s.%s'>", mod, T[QUAL])
    end)
    def(TypeType, "__call__", function(T, ...)
        local kw = py.take_kw()
        if kw and next(kw[0]) then return py.type_call_kw(T, { ... }, select("#", ...), kw) end
        return type_call(T, ...)
    end, { args = { "self" }, vararg = "args", kwarg = "kwargs" })
    def(TypeType, "mro", function(T)
        local out = {}
        for i = 1, #T[MRO] do out[i] = T[MRO][i] end
        return py.list_of(out)
    end)
    def(TypeType, "__subclasses__", function(T)
        local out = {}
        for i = 1, #T[SUBS] do out[i] = T[SUBS][i] end
        return py.list_of(out)
    end)
    def(TypeType, "__instancecheck__", function(T, x) return py.isinstance(x, T) end)
    def(TypeType, "__subclasscheck__", function(T, C) return py.isclass(C) and C[MROSET][T] == true end)
    def(TypeType, "__prepare__", classmethod(builtin("__prepare__", function() return py.dict_new() end,
        { args = { "cls", "name", "bases" }, kwarg = "kw" })))
    def(TypeType, "__or__", function(a, b) return py.union_type(a, b) end)
    def(TypeType, "__ror__", function(a, b) return py.union_type(b, a) end)
    TypeType[FLAGS].meta = true
    TypeType[FLAGS].metameta = true

    local type_attrs = {
        __name__ = function(T) return T[NAME] end,
        __qualname__ = function(T) return T[QUAL] end,
        __module__ = function(T) return T[DICT].__module__ or T[MOD] end,
        __mro__ = mro_names,
        __bases__ = function(T)
            local out = {}
            for i = 1, #T[BASES] do out[i] = T[BASES][i] end
            return py.tuple_of(out)
        end,
        __base__ = function(T) return T[BASES][1] or None end,
        __dict__ = function(T)
            local d = py.dict_new()
            local doc_last = false
            for i = 1, #T[ORDER] do
                local k = T[ORDER][i]
                local v = T[DICT][k]
                if v ~= nil then
                    if k == "__doc__" and v == None then doc_last = true else py.dict_set(d, k, v) end
                end
            end
            local slots = rawget(T[DICT], "__slots__")
            if slots ~= nil and not T[FLAGS].builtin then
                local names = type(slots) == "string" and { slots } or py.to_array(slots)
                for i = 1, #names do
                    local s = names[i]
                    if type(s) == "string" and s ~= "__dict__" and s ~= "__weakref__" then
                        local member = getset(s, function(o) return py.getattr(o, s) end, nil)
                        member.owner, member.member = T[NAME], true
                        py.dict_set(d, s, member)
                    end
                end
            end
            if introduces_dict(T) then
                local name = T[NAME]
                local dict_attr = getset("__dict__", function(o) return py.instance_dict_view(o) end, nil)
                dict_attr.owner = name
                py.dict_set(d, "__dict__", dict_attr)
                if py.weakref_ok(T) then
                    local weak_attr = getset("__weakref__", function() return None end, nil)
                    weak_attr.owner = name
                    py.dict_set(d, "__weakref__", weak_attr)
                end
            end
            if doc_last then py.dict_set(d, "__doc__", None) end
            return d
        end,
        __doc__ = function(T)
            local d = T[DICT].__doc__
            if d == nil then return None end
            return d
        end,
        __abstractmethods__ = function(T)
            local s = py.set_new()
            if T[FLAGS].abstract then for k in pairs(T[FLAGS].abstract) do py.set_add(s, k) end end
            return py.frozenset_of(s)
        end,
        __annotations__ = function(T)
            local a = T[DICT].__annotations__
            if a == nil then
                a = py.dict_new()
                T[DICT].__annotations__ = a
            end
            return a
        end,
    }
    py.type_attrs = type_attrs
    TYPE_PRIORITY = {
        __name__ = true, __qualname__ = true, __mro__ = true, __bases__ = true, __base__ = true, __dict__ = true,
        __abstractmethods__ = true,
    }

    function py.type_getattr(T, k)
        if not rawget(T, MRO) then
            return py.getattr_plain(T, k)
        end
        local priority = TYPE_PRIORITY[k]
        if priority then return type_attrs[k](T) end
        local meta = getmetatable(T)
        local mattr = lookup(meta, k)
        if mattr ~= nil and type(mattr) == "table" then
            local mc = getmetatable(mattr)
            if mc and rawget(mc, FLAGS) and mc[FLAGS].datadesc and mattr ~= nil then
                return py.bind(mattr, T, meta)
            end
        end
        local v = lookup(T, k)
        if v ~= nil then
            if type(v) == "table" then
                local vc = getmetatable(v)
                if vc and rawget(vc, FLAGS) then
                    local get = vc[FLAGS].get
                    if get then return get(v, None, T) end
                end
            end
            return v
        end
        local special = type_attrs[k]
        if special then return special(T) end
        if mattr ~= nil then return py.bind(mattr, T, meta) end
        local ga = lookup(meta, "__getattr__")
        if ga then return ga(T, k) end
        return py.attr_error(T, k)
    end

    function py.type_setattr(T, k, v)
        if T[FLAGS].immutable then
            throw(Exc.TypeError, "cannot set '%s' attribute of immutable type '%s'", k, T[NAME])
        end
        if k == "__name__" then T[NAME] = v return end
        if k == "__qualname__" then T[QUAL] = v return end
        if k == "__module__" then T[MOD] = v T[DICT][k] = v return end
        local meta = getmetatable(T)
        local mattr = lookup(meta, k)
        if mattr ~= nil and type(mattr) == "table" then
            local mc = getmetatable(mattr)
            if mc and rawget(mc, FLAGS) and mc[FLAGS].set then return mc[FLAGS].set(mattr, T, v) end
        end
        if T[DICT][k] == nil then T[ORDER][#T[ORDER] + 1] = k end
        T[DICT][k] = v
        if k == "__abstractmethods__" then
            local abstract = {}
            for _, name in py.iterate(v) do abstract[name] = true end
            T[FLAGS].abstract = abstract
        end
        refresh(T)
    end

    function py.type_delattr(T, k)
        if T[DICT][k] == nil then py.attr_error(T, k) end
        T[DICT][k] = nil
        refresh(T)
    end

    local function find_meta(bases, explicit)
        local meta = explicit or TypeType
        for i = 1, #bases do
            local bm = getmetatable(bases[i])
            if bm ~= meta then
                if bm[MROSET][meta] then
                    meta = bm
                elseif not meta[MROSET][bm] then
                    throw(Exc.TypeError, "metaclass conflict: the metaclass of a derived class must be a (non-strict) subclass of the metaclasses of all its bases")
                end
            end
        end
        return meta
    end

    P.CLASS = function(body, name, qualname, bases, kwds, G, attrs)
        local resolved = {}
        local changed = false
        local originalBases = { tunpack(bases) }
        for i = 1, #bases do
            local b = bases[i]
            if not py.isclass(b) then
                local me = py.getattr_or_nil(b, "__mro_entries__")
                if me then
                    local entries = me(py.tuple_of({ tunpack(bases) }))
                    for _, e in py.iterate(entries) do resolved[#resolved + 1] = e end
                    changed = true
                else
                    throw(Exc.TypeError, "bases must be types")
                end
            else
                resolved[#resolved + 1] = b
            end
        end
        if changed then bases = resolved end
        local explicit = nil
        local kw = nil
        if kwds then
            kw = { [0] = {} }
            for k, v in py.dict_iter_kv(kwds) do
                if k == "metaclass" then
                    explicit = v
                else
                    kw[k] = v
                    kw[0][#kw[0] + 1] = k
                end
            end
        end
        local meta = explicit
        if meta == nil or py.isclass(meta) then meta = find_meta(bases, meta) end
        local ns
        local prepare = py.isclass(meta) and lookup(meta, "__prepare__")
        if prepare and prepare ~= TypeType[DICT].__prepare__ then
            local fn = prepare
            if type(fn) == "table" and getmetatable(fn) == ClassMethodType then
                ns = fn.__func__(meta, name, py.tuple_of({ tunpack(bases) }))
            else
                ns = fn(name, py.tuple_of({ tunpack(bases) }))
            end
        else
            ns = py.dict_new()
        end
        local modname = G and rawget(G, "__name__") or "__main__"
        py.ns_set(ns, "__module__", modname)
        py.ns_set(ns, "__qualname__", qualname)
        if changed then py.ns_set(ns, "__orig_bases__", py.tuple_of(originalBases)) end
        local setter = body(ns)
        local cls
        local basesTuple = py.tuple_of({ tunpack(bases) })
        if meta == TypeType then
            cls = create_class(TypeType, name, bases, ns, kw)
        elseif py.isclass(meta) then
            if kw and next(kw[0]) then
                cls = py.call_dict(meta, { name, basesTuple, ns }, 3, kw)
            else
                cls = meta(name, basesTuple, ns)
            end
        else
            cls = meta(name, basesTuple, ns)
        end
        if py.isclass(cls) then
            cls[MOD] = modname
            if attrs then cls[FLAGS].attrorder = attrs end
        end
        if setter then setter(cls) end
        return cls
    end

    local function take_kw()
        local kw = py.R.kw
        py.R.kw = nil
        return kw
    end

    TypeType[DICT].__new__ = staticmethod(builtin("__new__", function(meta, name, bases, ns, ...)
        if bases == nil then return typeof(name) end
        local list = {}
        for _, v in py.iterate(bases) do list[#list + 1] = v end
        local kw = take_kw()
        return create_class(meta, name, list, ns, kw)
    end, { args = { "cls", "name", "bases", "dict" }, ndefaults = 2, kwarg = "kwargs" }))

    function py.ns_set(ns, k, v)
        if getmetatable(ns) == py.dict then return py.dict_set(ns, k, v) end
        return py.setitem(ns, k, v)
    end
    local function ns_get(ns, k)
        if getmetatable(ns) == py.dict then return py.dict_get(ns, k) end
        local ok, v = pcall(py.getitem, ns, k)
        if ok then return v end
        if py.isinstance(v, Exc.KeyError) then return nil end
        error(v, 0)
    end
    P.NSSET = py.ns_set
    P.NSGET = function(ns, k, G)
        local v = ns_get(ns, k)
        if v ~= nil then return v end
        return G[k]
    end
    P.NSGETF = function(ns, k, cell)
        local v = ns_get(ns, k)
        if v ~= nil then return v end
        if cell == nil then throw(Exc.NameError, "free variable '%s' referenced before assignment in enclosing scope", k) end
        return cell
    end
    P.NSDEL = function(ns, k, quiet)
        if getmetatable(ns) == py.dict then
            if py.dict_get(ns, k) == nil then
                if quiet then return end
                throw(Exc.NameError, "name '%s' is not defined", k)
            end
            return py.dict_del(ns, k)
        end
        return py.delitem(ns, k)
    end
    P.FDEF = function(f, defaults, kwdefaults)
        local fa = py.func_attrs[f]
        if not fa then fa = {} py.func_attrs[f] = fa end
        if #defaults > 0 then fa.__defaults__ = py.tuple_of(defaults) end
        if #kwdefaults > 0 then
            local d = py.dict_new()
            for i = 1, #kwdefaults, 2 do py.dict_set(d, kwdefaults[i], kwdefaults[i + 1]) end
            fa.__kwdefaults__ = d
        end
        return f
    end

    P.FANNOT = function(f, ...)
        local d = py.dict_new()
        local n = select("#", ...)
        local args = { ... }
        for i = 1, n, 2 do py.dict_set(d, args[i], args[i + 1]) end
        local fa = py.func_attrs[f]
        if not fa then fa = {} py.func_attrs[f] = fa end
        fa.__annotations__ = d
        return f
    end

    P.ANNOT = function(ns, k, v)
        if ns == nil then return end
        local ann
        if getmetatable(ns) == py.dict or type(rawget(ns, 1)) == "table" and getmetatable(ns) ~= nil then
            ann = ns_get(ns, "__annotations__")
            if ann == nil then
                ann = py.dict_new()
                py.ns_set(ns, "__annotations__", ann)
            end
        else
            ann = rawget(ns, "__annotations__")
            if ann == nil then
                ann = py.dict_new()
                rawset(ns, "__annotations__", ann)
            end
        end
        py.setitem(ann, k, v)
    end

    local SuperType = py.builtin_class("super", nil, "object")
    py.super = SuperType

    local function super_lookup(s, k)
        local start, obj = s.thisclass, s.obj
        local objtype = s.objtype
        local mro = objtype[MRO]
        local found = false
        for i = 1, #mro do
            local c = mro[i]
            if found then
                local v = c[DICT][k]
                if v ~= nil then
                    if type(v) == "function" then
                        if obj == objtype and s.isclass then return v end
                        return py.bound_method(v, obj)
                    end
                    if type(v) == "table" then
                        local vc = getmetatable(v)
                        if vc and rawget(vc, FLAGS) and vc[FLAGS].get then
                            if s.isclass then return vc[FLAGS].get(v, None, obj) end
                            return vc[FLAGS].get(v, obj, objtype)
                        end
                    end
                    return v
                end
            elseif c == start then
                found = true
            end
        end
        if k == "__class__" then return SuperType end
        throw(Exc.AttributeError, "'super' object has no attribute '%s'", k)
    end
    SuperType[FLAGS].getattr_special = super_lookup

    local function make_super(cls, obj)
        if cls == nil then throw(Exc.RuntimeError, "super(): no arguments") end
        local isclass = py.isclass(obj) and obj[MROSET][cls]
        local objtype
        if isclass then
            objtype = obj
        else
            objtype = typeof(obj)
            if not objtype[MROSET][cls] then
                throw(Exc.TypeError, "super(type, obj): obj must be an instance or subtype of type")
            end
        end
        return setmetatable({ thisclass = cls, obj = obj, objtype = objtype, isclass = isclass and true or false }, SuperType)
    end
    P.SUPER = make_super
    def(SuperType, "__new__", function(_, cls, obj)
        if cls == nil then throw(Exc.RuntimeError, "super(): no arguments") end
        if obj == nil then throw(Exc.TypeError, "super() without an object is not supported") end
        return make_super(cls, obj)
    end, { args = { "cls", "type", "obj" }, ndefaults = 2, static = true })
    def(SuperType, "__init__", function() return None end, { args = { "self" }, vararg = "args" })
    def(SuperType, "__repr__", function(s)
        return sformat("<super: <class '%s'>, <%s object>>", s.thisclass[NAME], s.objtype[NAME])
    end)
    def(SuperType, "__getattribute__", function(s, k) return super_lookup(s, k) end)
    refresh(SuperType)

    py.refresh_all = function()
        refresh(ObjectType)
    end

    function py.no_dict(T)
        T[FLAGS].nodict = true
    end
    for _, T in ipairs({
        py.int, py.bool, py.float, py.StrType, py.NoneType, py.list, py.tuple, py.dict, py.set, py.frozenset,
        py.range, py.slice, py.bytes, PropertyType, StaticMethodType, ClassMethodType, NotImplementedType, EllipsisType,
        SuperType, ClassAttr, py.method, py.builtin_type,
    }) do
        py.no_dict(T)
    end
    for _, T in ipairs({
        py.int, py.bool, py.float, py.StrType, py.NoneType, py.list, py.tuple, py.dict, py.set, py.frozenset,
        py.range, py.slice, py.bytes, py.method, py.builtin_type, py.function_type, py.module, NotImplementedType,
        EllipsisType, py.generator,
    }) do
        T[FLAGS].immutable = true
    end
    py.bool[FLAGS].final = true
    py.NoneType[FLAGS].final = true
    py.range[FLAGS].final = true
    py.slice[FLAGS].final = true
    py.function_type[FLAGS].final = true
    py.builtin_type[FLAGS].final = true
    py.method[FLAGS].final = true
    py.generator[FLAGS].final = true
    NotImplementedType[FLAGS].final = true
    EllipsisType[FLAGS].final = true

    def(NotImplementedType, "__repr__", function() return "NotImplemented" end)
    def(EllipsisType, "__repr__", function() return "Ellipsis" end)
    def(py.NoneType, "__repr__", function() return "None" end)
    def(py.NoneType, "__bool__", function() return false end)
    def(py.NoneType, "__hash__", function() return 7568448 end)
    def(py.NoneType, "__eq__", function(a, b) if a == b then return true end return NotImplemented end)
    py.NoneType.__call = function() throw(Exc.TypeError, "'NoneType' object is not callable") end
    py.NoneType[FLAGS].keepcall = true
    py.method[FLAGS].keepcall = true

    local MethodType = py.method
    def(MethodType, "__repr__", function(m)
        local f, self = m[1], m[2]
        local name = "?"
        if type(f) == "function" then
            local meta = py.fmeta(f)
            name = meta and (meta.qualname or meta.name) or "?"
            local fa = py.func_attrs[f]
            if fa and fa.__qualname__ then name = fa.__qualname__ end
        end
        if py.isclass(self) and type(f) == "function" and not (py.fmeta(f) or {}).qualname then
            return sformat("<bound method %s of %s>", name, py.repr(self))
        end
        return sformat("<bound method %s of %s>", name, py.repr(self))
    end)
    def(MethodType, "__eq__", function(a, b)
        if getmetatable(b) ~= MethodType then return NotImplemented end
        return a[1] == b[1] and a[2] == b[2]
    end)
    def(MethodType, "__hash__", function(m) return py.hash(m[2]) + id(m[1]) end)
    def(MethodType, "__func__", getset("__func__", function(m) return m[1] end))
    def(MethodType, "__self__", getset("__self__", function(m) return m[2] end))
    def(MethodType, "__name__", getset("__name__", function(m) return py.getattr(m[1], "__name__") end))
    def(MethodType, "__qualname__", getset("__qualname__", function(m) return py.getattr(m[1], "__qualname__") end))
    def(MethodType, "__doc__", getset("__doc__", function(m) return py.getattr(m[1], "__doc__") end))
    def(MethodType, "__call__", function(m, ...) return m[1](m[2], ...) end)
    def(MethodType, "__getattr__", function(m, k) return py.getattr(m[1], k) end)
    MethodType[FLAGS].kwcall = function(m, args, npos, kw)
        local a = { m[2] }
        for i = 1, npos do a[i + 1] = args[i] end
        return py.call_dict(m[1], a, npos + 1, kw)
    end

    py.LUA_META = LUA_META
    py.DescriptorTypes = DescriptorTypes
end
