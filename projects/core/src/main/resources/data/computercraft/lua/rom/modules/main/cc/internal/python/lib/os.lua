-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's os module, on the computer's file system and shell. Relative
paths are relative to the shell's current directory.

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
    local type, getmetatable = type, getmetatable
    local ssub = string.sub
    local list_of, tuple_of = py.list_of, py.tuple_of
    local path = py.import_module("os.path")
    local P = path[1]

    local M = {}

    local function oserror(cls, errno, msg, filename, filename2)
        local text = "[Errno " .. errno .. "] " .. msg .. ": " .. py.repr(filename)
        if filename2 ~= nil then text = text .. " -> " .. py.repr(filename2) end
        local e = py.new_exc(cls, "%s", text)
        e.errno = errno
        e.strerror = msg
        e.filename = filename
        e.filename2 = filename2 == nil and None or filename2
        e.args = tuple_of({ errno, msg })
        error(e, 0)
    end
    py.oserror = oserror

    local function need_fs()
        if not fs then throw(Exc.OSError, "this computer has no file system") end
    end
    local function strpath(p, fname)
        if type(p) == "string" then return p end
        if getmetatable(p) == py.bytes then return p.s end
        local fspath = py.lookup(py.typeof(p), "__fspath__")
        if fspath then return fspath(p) end
        throw(Exc.TypeError, "%s: path should be string, bytes or os.PathLike, not %s", fname, py.type_name(p))
    end
    local function abs(p)
        return py.resolve_path(p)
    end
    py.import_module("io")

    M.name = "posix"
    M.sep = "/"
    M.altsep = None
    M.extsep = "."
    M.pathsep = ":"
    M.linesep = "\n"
    M.curdir = "."
    M.pardir = ".."
    M.devnull = "/dev/null"
    M.path = path
    M.SEEK_SET, M.SEEK_CUR, M.SEEK_END = 0, 1, 2
    M.F_OK, M.R_OK, M.W_OK, M.X_OK = 0, 4, 2, 1

    M.environ = py.dict_new()
    M.getenv = builtin("getenv", function(key, default)
        local v = py.dict_get(M.environ, key)
        if v == nil then
            if default == nil then return None end
            return default
        end
        return v
    end, { args = { "key", "default" }, ndefaults = 1 })
    M.putenv = builtin("putenv", function(k, v) py.dict_set(M.environ, k, v) return None end)

    M.getcwd = builtin("getcwd", function()
        local dir = (shell and shell.dir and shell.dir()) or ""
        return "/" .. dir
    end)
    M.chdir = builtin("chdir", function(p)
        need_fs()
        p = strpath(p, "chdir")
        local a = abs(p)
        if not fs.exists(a) then oserror(Exc.FileNotFoundError, 2, "No such file or directory", p) end
        if not fs.isDir(a) then oserror(Exc.NotADirectoryError, 20, "Not a directory", p) end
        if shell and shell.setDir then shell.setDir(ssub(fs.combine(a, ""), 1)) end
        return None
    end)
    M.listdir = builtin("listdir", function(p)
        need_fs()
        p = (p == nil or p == None) and "." or strpath(p, "listdir")
        local a = abs(p)
        if not fs.exists(a) then oserror(Exc.FileNotFoundError, 2, "No such file or directory", p) end
        if not fs.isDir(a) then oserror(Exc.NotADirectoryError, 20, "Not a directory", p) end
        return list_of(fs.list(a))
    end, { args = { "path" }, ndefaults = 1 })
    M.mkdir = builtin("mkdir", function(p)
        need_fs()
        p = strpath(p, "mkdir")
        local a = abs(p)
        if fs.exists(a) then oserror(Exc.FileExistsError, 17, "File exists", p) end
        local parent = fs.getDir(a)
        if parent ~= "" and not fs.exists(parent) then oserror(Exc.FileNotFoundError, 2, "No such file or directory", p) end
        fs.makeDir(a)
        return None
    end, { args = { "path", "mode" }, ndefaults = 1 })
    M.makedirs = builtin("makedirs", function(p, mode, exist_ok)
        need_fs()
        local kw = py.take_kw()
        if kw and kw.exist_ok ~= nil then exist_ok = kw.exist_ok end
        p = strpath(p, "makedirs")
        local a = abs(p)
        if fs.exists(a) then
            if not py.truth(exist_ok or false) or not fs.isDir(a) then oserror(Exc.FileExistsError, 17, "File exists", p) end
            return None
        end
        fs.makeDir(a)
        return None
    end, { args = { "name", "mode", "exist_ok" }, ndefaults = 2 })
    local function remove(p, fname)
        need_fs()
        p = strpath(p, fname)
        local a = abs(p)
        if not fs.exists(a) then oserror(Exc.FileNotFoundError, 2, "No such file or directory", p) end
        if fs.isDir(a) then oserror(Exc.IsADirectoryError, 21, "Is a directory", p) end
        if fs.isReadOnly(a) then oserror(Exc.PermissionError, 13, "Permission denied", p) end
        fs.delete(a)
        return None
    end
    M.remove = builtin("remove", function(p) return remove(p, "remove") end)
    M.unlink = builtin("unlink", function(p) return remove(p, "unlink") end)
    M.rmdir = builtin("rmdir", function(p)
        need_fs()
        p = strpath(p, "rmdir")
        local a = abs(p)
        if not fs.exists(a) then oserror(Exc.FileNotFoundError, 2, "No such file or directory", p) end
        if not fs.isDir(a) then oserror(Exc.NotADirectoryError, 20, "Not a directory", p) end
        if #fs.list(a) > 0 then oserror(Exc.OSError, 39, "Directory not empty", p) end
        fs.delete(a)
        return None
    end)
    M.removedirs = M.rmdir
    local function rename(src, dst, replace)
        need_fs()
        src, dst = strpath(src, "rename"), strpath(dst, "rename")
        local a, b = abs(src), abs(dst)
        if not fs.exists(a) then oserror(Exc.FileNotFoundError, 2, "No such file or directory", src, dst) end
        if fs.exists(b) then
            if not replace and fs.isDir(b) then oserror(Exc.IsADirectoryError, 21, "Is a directory", src, dst) end
            fs.delete(b)
        end
        fs.move(a, b)
        return None
    end
    M.rename = builtin("rename", function(src, dst) return rename(src, dst, false) end)
    M.replace = builtin("replace", function(src, dst) return rename(src, dst, true) end)

    local fields = { "st_mode", "st_ino", "st_dev", "st_nlink", "st_uid", "st_gid", "st_size", "st_atime", "st_mtime", "st_ctime" }
    M.stat = builtin("stat", function(p)
        need_fs()
        p = strpath(p, "stat")
        local a = abs(p)
        if not fs.exists(a) then oserror(Exc.FileNotFoundError, 2, "No such file or directory", p) end
        local attr = fs.attributes and fs.attributes(a) or { size = fs.getSize(a), isDir = fs.isDir(a), modified = 0, created = 0 }
        local mode = attr.isDir and 16877 or 33188
        local mtime = (attr.modified or attr.modification or 0) / 1000
        local ctime = (attr.created or 0) / 1000
        local values = { mode, 0, 0, 1, 0, 0, attr.size or 0, py.F(mtime), py.F(mtime), py.F(ctime) }
        return py.named_tuple_value("os.stat_result", fields, tuple_of(values))
    end)
    M.lstat = M.stat

    M.walk = builtin("walk", function(top, topdown)
        need_fs()
        top = strpath(top, "walk")
        local down = topdown == nil or py.truth(topdown)
        local results = {}
        local function visit(dir)
            local a = abs(dir)
            if not fs.isDir(a) then return end
            local dirs, files = {}, {}
            for _, name in ipairs(fs.list(a)) do
                if fs.isDir(fs.combine(a, name)) then dirs[#dirs + 1] = name else files[#files + 1] = name end
            end
            local entry = tuple_of({ dir, list_of(dirs), list_of(files) })
            if down then results[#results + 1] = entry end
            for _, d in ipairs(dirs) do
                visit(rawget(P, "join")(dir, d))
            end
            if not down then results[#results + 1] = entry end
        end
        visit(top)
        local i = 0
        return py.make_iterator(function()
            i = i + 1
            return results[i]
        end, "generator")
    end, { args = { "top", "topdown", "onerror", "followlinks" }, ndefaults = 3 })

    M.scandir = builtin("scandir", function(p)
        need_fs()
        p = (p == nil or p == None) and "." or strpath(p, "scandir")
        local a = abs(p)
        local entries = {}
        for _, name in ipairs(fs.list(a)) do
            local full = fs.combine(a, name)
            local isdir = fs.isDir(full)
            entries[#entries + 1] = py.simple_namespace({
                name = name, path = rawget(P, "join")(p, name),
                is_dir = builtin("is_dir", function() return isdir end),
                is_file = builtin("is_file", function() return not isdir end),
            })
        end
        local i = 0
        return py.make_iterator(function()
            i = i + 1
            return entries[i]
        end, "ScandirIterator")
    end, { args = { "path" }, ndefaults = 1 })

    M.urandom = builtin("urandom", function(n)
        local out = {}
        for i = 1, py.intval(n) do out[i] = string.char(math.random(0, 255)) end
        return py.bytes_of(table.concat(out))
    end)
    M.cpu_count = builtin("cpu_count", function() return 1 end)
    M.getpid = builtin("getpid", function() return os.getComputerID and os.getComputerID() or 0 end)
    M.getlogin = builtin("getlogin", function() return "computer" end)
    M.system = builtin("system", function(cmd)
        if shell and shell.run then
            local ok = shell.run(py.strval(cmd))
            return ok and 0 or 1
        end
        return 127
    end)
    M.fspath = builtin("fspath", function(p) return strpath(p, "fspath") end)
    M.get_terminal_size = builtin("get_terminal_size", function()
        local w, h = 51, 19
        if term and term.getSize then w, h = term.getSize() end
        return py.named_tuple_value("os.terminal_size", { "columns", "lines" }, tuple_of({ w, h }))
    end)
    M.access = builtin("access", function(p, mode)
        need_fs()
        local a = abs(strpath(p, "access"))
        if not fs.exists(a) then return false end
        local m = py.intval(mode)
        if m % 4 >= 2 and fs.isReadOnly(a) then return false end
        return true
    end)
    M.error = Exc.OSError
    return py.lua_module("os", M)
end
