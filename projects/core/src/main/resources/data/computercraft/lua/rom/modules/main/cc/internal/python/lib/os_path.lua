-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's os.path module (posixpath), on the computer's file system.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local Exc, throw = py.Exc, py.throw
    local builtin = py.builtin
    local None = py.None
    local type, select = type, select
    local ssub, srep, sgsub = string.sub, string.rep, string.gsub
    local tconcat = table.concat
    local tuple_of = py.tuple_of

    local M = {}
    local function str(p, fname)
        if type(p) == "string" then return p end
        local fspath = type(p) == "table" and py.lookup(py.typeof(p), "__fspath__")
        if fspath then return fspath(p) end
        throw(Exc.TypeError, "%s() argument must be str, bytes, or os.PathLike object, not '%s'", fname, py.type_name(p))
    end
    local function rfind(s, ch)
        for i = #s, 1, -1 do if ssub(s, i, i) == ch then return i end end
        return 0
    end
    local function def(name, fn, meta) M[name] = builtin(name, fn, meta) end

    def("join", function(a, ...)
        local p = str(a, "join")
        for i = 1, select("#", ...) do
            local b = str(select(i, ...), "join")
            if ssub(b, 1, 1) == "/" then
                p = b
            elseif p == "" or ssub(p, -1) == "/" then
                p = p .. b
            else
                p = p .. "/" .. b
            end
        end
        return p
    end, { args = { "a" }, vararg = "p" })
    local function split(p)
        local i = rfind(p, "/")
        local head, tail = ssub(p, 1, i), ssub(p, i + 1)
        if head ~= "" and head ~= srep("/", #head) then head = sgsub(head, "/+$", "") end
        return head, tail
    end
    def("split", function(p)
        local head, tail = split(str(p, "split"))
        return tuple_of({ head, tail })
    end)
    def("splitext", function(p)
        p = str(p, "splitext")
        local sepIndex = rfind(p, "/")
        local dotIndex = rfind(p, ".")
        if dotIndex > sepIndex then
            local filenameIndex = sepIndex + 1
            while filenameIndex < dotIndex do
                if ssub(p, filenameIndex, filenameIndex) ~= "." then
                    return tuple_of({ ssub(p, 1, dotIndex - 1), ssub(p, dotIndex) })
                end
                filenameIndex = filenameIndex + 1
            end
        end
        return tuple_of({ p, "" })
    end)
    def("basename", function(p)
        p = str(p, "basename")
        return ssub(p, rfind(p, "/") + 1)
    end)
    def("dirname", function(p)
        p = str(p, "dirname")
        local i = rfind(p, "/")
        local head = ssub(p, 1, i)
        if head ~= "" and head ~= srep("/", #head) then head = sgsub(head, "/+$", "") end
        return head
    end)
    def("isabs", function(p) return ssub(str(p, "isabs"), 1, 1) == "/" end)
    local function normpath(p)
        if p == "" then return "." end
        local initial = 0
        if ssub(p, 1, 1) == "/" then
            initial = 1
            if ssub(p, 1, 2) == "//" and ssub(p, 1, 3) ~= "///" then initial = 2 end
        end
        local comps = {}
        for comp in (p .. "/"):gmatch("([^/]*)/") do
            if comp ~= "" and comp ~= "." then
                if comp ~= ".." or (initial == 0 and #comps == 0) or (#comps > 0 and comps[#comps] == "..") then
                    comps[#comps + 1] = comp
                elseif #comps > 0 then
                    comps[#comps] = nil
                end
            end
        end
        local out = srep("/", initial) .. tconcat(comps, "/")
        if out == "" then return "." end
        return out
    end
    def("normpath", function(p) return normpath(str(p, "normpath")) end)
    local function cwd()
        local dir = (shell and shell.dir and shell.dir()) or ""
        return "/" .. dir
    end
    local function abspath(p)
        if ssub(p, 1, 1) ~= "/" then
            local c = cwd()
            if c == "/" then p = "/" .. p else p = c .. "/" .. p end
        end
        return normpath(p)
    end
    def("abspath", function(p) return abspath(str(p, "abspath")) end)
    def("realpath", function(p) return abspath(str(p, "realpath")) end, { args = { "path" }, kwonly = { "strict" } })
    def("relpath", function(p, start)
        p = str(p, "relpath")
        if p == "" then throw(Exc.ValueError, "no path specified") end
        local s = (start == nil or start == None) and "." or str(start, "relpath")
        local function parts(x)
            local out = {}
            for c in abspath(x):gmatch("[^/]+") do out[#out + 1] = c end
            return out
        end
        local a, b = parts(s), parts(p)
        local i = 0
        while i < #a and i < #b and a[i + 1] == b[i + 1] do i = i + 1 end
        local rel = {}
        for _ = i + 1, #a do rel[#rel + 1] = ".." end
        for k = i + 1, #b do rel[#rel + 1] = b[k] end
        if #rel == 0 then return "." end
        return tconcat(rel, "/")
    end, { args = { "path", "start" }, ndefaults = 1 })
    def("expanduser", function(p)
        p = str(p, "expanduser")
        if ssub(p, 1, 1) == "~" and (#p == 1 or ssub(p, 2, 2) == "/") then return "/" .. ssub(p, 3) end
        return p
    end)
    def("expandvars", function(p) return str(p, "expandvars") end)
    def("normcase", function(p) return str(p, "normcase") end)
    def("commonprefix", function(m)
        local items = py.to_array(m)
        if #items == 0 then return "" end
        local s1, s2 = items[1], items[1]
        for i = 2, #items do
            if py.lt(items[i], s1) then s1 = items[i] end
            if py.lt(s2, items[i]) then s2 = items[i] end
        end
        if type(s1) ~= "string" then
            local out = {}
            for i = 1, math.min(#s1, #s2) do
                if not py.eq(s1[i], s2[i]) then break end
                out[i] = s1[i]
            end
            return py.list_of(out)
        end
        local n = 0
        while n < #s1 and n < #s2 and ssub(s1, n + 1, n + 1) == ssub(s2, n + 1, n + 1) do n = n + 1 end
        return ssub(s1, 1, n)
    end)
    def("commonpath", function(paths)
        local items = py.to_array(paths)
        if #items == 0 then throw(Exc.ValueError, "commonpath() arg is an empty sequence") end
        local isabs = ssub(items[1], 1, 1) == "/"
        local split_paths = {}
        for i = 1, #items do
            if (ssub(items[i], 1, 1) == "/") ~= isabs then throw(Exc.ValueError, "Can't mix absolute and relative paths") end
            local comps = {}
            for c in items[i]:gmatch("[^/]+") do if c ~= "." then comps[#comps + 1] = c end end
            split_paths[i] = comps
        end
        local common = {}
        local k = 1
        while true do
            local c = split_paths[1][k]
            if c == nil then break end
            local same = true
            for i = 2, #split_paths do if split_paths[i][k] ~= c then same = false break end end
            if not same then break end
            common[#common + 1] = c
            k = k + 1
        end
        return (isabs and "/" or "") .. tconcat(common, "/")
    end)

    local function fsp(p) return py.resolve_path(p) end
    def("exists", function(p)
        if not fs or type(p) ~= "string" then return false end
        return fs.exists(fsp(p))
    end)
    M.lexists = M.exists
    def("isfile", function(p)
        if not fs or type(p) ~= "string" then return false end
        local a = fsp(p)
        return fs.exists(a) and not fs.isDir(a)
    end)
    def("isdir", function(p)
        if not fs or type(p) ~= "string" then return false end
        return fs.isDir(fsp(p))
    end)
    def("islink", function() return false end)
    def("ismount", function(p) return str(p, "ismount") == "/" end)
    local function need(p, fname)
        p = str(p, fname)
        if not fs or not fs.exists(fsp(p)) then
            local e = py.new_exc(Exc.FileNotFoundError, "[Errno 2] No such file or directory: %s", py.repr(p))
            e.errno, e.strerror, e.filename = 2, "No such file or directory", p
            error(e, 0)
        end
        return fsp(p)
    end
    def("getsize", function(p)
        local a = need(p, "getsize")
        if fs.isDir(a) then return 0 end
        return fs.getSize(a)
    end)
    local function mtime(p, fname)
        local a = need(p, fname)
        local attr = fs.attributes and fs.attributes(a)
        return py.F(attr and (attr.modified or attr.modification or 0) / 1000 or 0)
    end
    def("getmtime", function(p) return mtime(p, "getmtime") end)
    def("getatime", function(p) return mtime(p, "getatime") end)
    def("getctime", function(p)
        local a = need(p, "getctime")
        local attr = fs.attributes and fs.attributes(a)
        return py.F(attr and (attr.created or 0) / 1000 or 0)
    end)
    def("samefile", function(a, b) return abspath(str(a, "samefile")) == abspath(str(b, "samefile")) end)

    M.sep, M.altsep, M.extsep, M.pathsep, M.curdir, M.pardir, M.defpath, M.devnull = "/", None, ".", ":", ".", "..", "/rom/programs", "/dev/null"
    M.supports_unicode_filenames = false
    return py.lua_module("posixpath", M)
end
