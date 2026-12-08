-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Standard input and output for C and C++ programs: the terminal, files, printf and scanf, and program start-up.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may be removed or changed at any time.

@local
]]

local fmt = require "cc.internal.cfamily.fmt"
local rtmod = require "cc.internal.cfamily.rt"

local floor = math.floor
local sbyte, schar, ssub, sfind, srep = string.byte, string.char, string.sub, string.find, string.rep
local concat = table.concat
local type, select, tostring, getmetatable = type, select, tostring, getmetatable

local RT_DATA = 983040
local EOF = -1

local M = {}

function M.install(L)
    local M8, U64, I32 = L.M8, L.U64, L.I32
    local cstr, segv = L.cstr, L.segv

    L.addr_stdin = RT_DATA
    L.addr_stdout = RT_DATA + 8
    L.addr_stderr = RT_DATA + 16
    L.addr_errno = RT_DATA + 24
    L.addr_optind = RT_DATA + 32
    L.addr_optarg = RT_DATA + 40
    L.addr_opterr = RT_DATA + 48
    L.addr_signgam = RT_DATA + 56
    local FILE_BASE = RT_DATA + 4096
    local STDIN, STDOUT, STDERR = FILE_BASE, FILE_BASE + 16, FILE_BASE + 32

    local files = {}
    local next_file = FILE_BASE + 48

    local function set_errno(e) I32[L.addr_errno] = e end
    L.set_errno = set_errno

    local obuf, on = {}, 0
    local err_pending = ""

    local function term_red(s)
        local t = rawget(_ENV, "term") or term
        if t and t.isColour and t.isColour() then
            local old = t.getTextColour()
            t.setTextColour(colors and colors.red or 16384)
            write(s)
            t.setTextColour(old)
        else
            write(s)
        end
    end

    local function flush_err()
        if err_pending ~= "" then
            local s = err_pending
            err_pending = ""
            if rawget(_ENV, "term") or term then term_red(s) else printError(s) end
        end
    end

    local function flush_out()
        if on == 0 then return end
        local s = concat(obuf, "", 1, on)
        obuf, on = {}, 0
        write(s)
    end
    L.flush_out = flush_out

    local function out(s)
        if err_pending ~= "" then flush_err() end
        on = on + 1
        obuf[on] = s
        if on > 512 or sfind(s, "\n", 1, true) then flush_out() end
    end
    L.out = out

    local function err(s)
        flush_out()
        s = err_pending .. s
        err_pending = ""
        while true do
            local nl = sfind(s, "\n", 1, true)
            if not nl then break end
            printError(ssub(s, 1, nl - 1))
            s = ssub(s, nl + 1)
        end
        err_pending = s
    end
    L.err = err

    function L.stderr_line(msg)
        err(msg .. "\n")
    end

    function L.flush_all()
        flush_out()
        flush_err()
        for _, f in pairs(files) do
            if f.dirty and f.path then L.file_sync(f) end
        end
    end

    local ibuf, ipos = "", 1
    local in_eof = false

    local function fill_stdin()
        if in_eof then return false end
        flush_out()
        flush_err()
        local line = read()
        if line == nil then
            in_eof = true
            return false
        end
        ibuf = line .. "\n"
        ipos = 1
        return true
    end

    local function stdin_getc()
        if ipos > #ibuf then
            if not fill_stdin() then return EOF end
        end
        local c = sbyte(ibuf, ipos)
        ipos = ipos + 1
        return c
    end

    local function stdin_ungetc(c)
        if c == EOF then return end
        if ipos > 1 and sbyte(ibuf, ipos - 1) == c then
            ipos = ipos - 1
        else
            ibuf = schar(c) .. ssub(ibuf, ipos)
            ipos = 1
        end
    end

    local function new_file(kind)
        local addr = next_file
        next_file = next_file + 16
        local f = { kind = kind, data = "", pos = 0, eof = false, error = false, readable = false, writable = false, addr = addr }
        files[addr] = f
        return f
    end

    files[STDIN] = { kind = "stdin", eof = false, error = false, readable = true, addr = STDIN }
    files[STDOUT] = { kind = "stdout", eof = false, error = false, writable = true, addr = STDOUT }
    files[STDERR] = { kind = "stderr", eof = false, error = false, writable = true, addr = STDERR }
    U64[L.addr_stdin] = STDIN
    U64[L.addr_stdout] = STDOUT
    U64[L.addr_stderr] = STDERR
    I32[L.addr_optind] = 1
    I32[L.addr_opterr] = 1

    local function file_of(addr)
        local f = files[addr]
        if not f then segv() end
        return f
    end
    L.file_of = file_of

    function L.file_sync(f)
        if not f.path or not f.dirty then return true end
        local fsys = rawget(_ENV, "fs") or fs
        if not fsys then return false end
        local h = fsys.open(f.path, "wb")
        if not h then
            f.error = true
            return false
        end
        h.write(f.data)
        h.close()
        f.dirty = false
        return true
    end

    function L.fopen(pathAddr, modeAddr)
        local path = cstr(pathAddr)
        local mode = cstr(modeAddr)
        local fsys = rawget(_ENV, "fs") or fs
        if not fsys then
            set_errno(2)
            return 0
        end
        local base = ssub(mode, 1, 1)
        local plus = sfind(mode, "+", 1, true) ~= nil
        local exclusive = sfind(mode, "x", 1, true) ~= nil
        if base ~= "r" and base ~= "w" and base ~= "a" then
            set_errno(22)
            return 0
        end
        if shell and shell.resolve and ssub(path, 1, 1) ~= "/" then path = shell.resolve(path) end
        if fsys.isDir(path) then
            set_errno(21)
            return 0
        end
        local exists = fsys.exists(path)
        if base == "r" and not exists then
            set_errno(2)
            return 0
        end
        if exclusive and exists then
            set_errno(17)
            return 0
        end
        if (base == "w" or base == "a") and fsys.isReadOnly(path) then
            set_errno(13)
            return 0
        end
        local f = new_file("file")
        f.path = path
        f.readable = base == "r" or plus
        f.writable = base ~= "r" or plus
        f.append = base == "a"
        if exists and base ~= "w" then
            local h = fsys.open(path, "rb")
            if not h then
                files[f.addr] = nil
                set_errno(13)
                return 0
            end
            f.data = h.readAll() or ""
            h.close()
        end
        if base == "w" then
            f.data = ""
            f.dirty = true
            L.file_sync(f)
        elseif base == "a" and not exists then
            f.dirty = true
            L.file_sync(f)
        end
        f.pos = f.append and #f.data or 0
        return f.addr
    end

    function L.fclose(addr)
        local f = file_of(addr)
        if f.kind == "stdout" then
            flush_out()
            return 0
        elseif f.kind == "stderr" then
            flush_err()
            return 0
        elseif f.kind == "stdin" then
            return 0
        end
        local ok = L.file_sync(f)
        files[addr] = nil
        return ok and 0 or EOF
    end

    function L.fflush(addr)
        if addr == 0 then
            L.flush_all()
            return 0
        end
        local f = file_of(addr)
        if f.kind == "stdout" then flush_out() elseif f.kind == "stderr" then flush_err() end
        if f.kind == "file" then return L.file_sync(f) and 0 or EOF end
        return 0
    end

    local function fwrite_str(f, s)
        if f.kind == "stdout" then
            out(s)
            return true
        elseif f.kind == "stderr" then
            err(s)
            return true
        elseif f.kind == "file" then
            if not f.writable then
                f.error = true
                return false
            end
            if f.append then f.pos = #f.data end
            local data = f.data
            if f.pos > #data then data = data .. srep("\0", f.pos - #data) end
            f.data = ssub(data, 1, f.pos) .. s .. ssub(data, f.pos + #s + 1)
            f.pos = f.pos + #s
            f.dirty = true
            return true
        end
        f.error = true
        return false
    end
    L.fwrite_str = fwrite_str

    local function fgetc_file(f)
        if f.kind == "stdin" then
            local c = stdin_getc()
            if c == EOF then f.eof = true end
            return c
        end
        if f.kind ~= "file" or not f.readable then
            f.error = true
            return EOF
        end
        if f.ungot then
            local c = f.ungot
            f.ungot = nil
            return c
        end
        if f.pos >= #f.data then
            f.eof = true
            return EOF
        end
        f.pos = f.pos + 1
        return sbyte(f.data, f.pos)
    end

    local function ungetc_file(f, c)
        if c == EOF then return end
        if f.kind == "stdin" then
            stdin_ungetc(c)
        elseif f.pos > 0 and sbyte(f.data, f.pos) == c then
            f.pos = f.pos - 1
        else
            f.ungot = c
        end
        f.eof = false
    end

    function L.fgetc(addr) return fgetc_file(file_of(addr)) end
    L.getc = L.fgetc
    function L.getchar() return fgetc_file(files[STDIN]) end

    function L.ungetc(c, addr)
        if c == EOF then return EOF end
        ungetc_file(file_of(addr), c % 256)
        return c % 256
    end

    function L.fputc(c, addr)
        local ch = c % 256
        if fwrite_str(file_of(addr), schar(ch)) then return ch end
        return EOF
    end
    L.putc = L.fputc

    function L.putchar(c)
        local ch = c % 256
        out(schar(ch))
        return ch
    end

    function L.puts(s)
        out(cstr(s) .. "\n")
        return 1
    end

    function L.fputs(s, addr)
        if fwrite_str(file_of(addr), cstr(s)) then return 1 end
        return EOF
    end

    function L.fgets(buf, n, addr)
        local f = file_of(addr)
        if n <= 0 then return 0 end
        local i = 0
        while i < n - 1 do
            local c = fgetc_file(f)
            if c == EOF then break end
            M8[buf + i] = c >= 128 and c - 256 or c
            i = i + 1
            if c == 10 then break end
        end
        if i == 0 then return 0 end
        M8[buf + i] = 0
        return buf
    end

    function L.gets(buf)
        local i = 0
        while true do
            local c = stdin_getc()
            if c == EOF then
                if i == 0 then return 0 end
                break
            end
            if c == 10 then break end
            M8[buf + i] = c >= 128 and c - 256 or c
            i = i + 1
        end
        M8[buf + i] = 0
        return buf
    end

    function L.getline(lineptr, nptr, addr)
        local f = file_of(addr)
        local parts = {}
        while true do
            local c = fgetc_file(f)
            if c == EOF then break end
            parts[#parts + 1] = schar(c)
            if c == 10 then break end
        end
        if #parts == 0 then return -1 end
        local s = concat(parts)
        local buf = U64[lineptr]
        local cap = U64[nptr]
        if buf == 0 or cap < #s + 1 then
            buf = L.realloc(buf, #s + 1)
            U64[lineptr] = buf
            U64[nptr] = #s + 1
        end
        L.bytes(buf, s)
        M8[buf + #s] = 0
        return #s
    end

    function L.fread(ptr, size, count, addr)
        local f = file_of(addr)
        local total = size * count
        if total <= 0 then return 0 end
        local got = 0
        if f.kind == "file" then
            if not f.readable then
                f.error = true
                return 0
            end
            local avail = #f.data - f.pos
            got = math.min(avail, total)
            if got > 0 then L.bytes(ptr, ssub(f.data, f.pos + 1, f.pos + got)) end
            f.pos = f.pos + got
            if got < total then f.eof = true end
        else
            while got < total do
                local c = fgetc_file(f)
                if c == EOF then break end
                M8[ptr + got] = c >= 128 and c - 256 or c
                got = got + 1
            end
        end
        return floor(got / size)
    end

    function L.fwrite(ptr, size, count, addr)
        local total = size * count
        if total <= 0 then return 0 end
        local s = L.lstr(ptr, total)
        if fwrite_str(file_of(addr), s) then return count end
        return 0
    end

    function L.feof(addr) return file_of(addr).eof and 1 or 0 end
    function L.ferror(addr) return file_of(addr).error and 1 or 0 end
    function L.clearerr(addr)
        local f = file_of(addr)
        f.eof = false
        f.error = false
    end

    function L.fseek(addr, offset, whence)
        local f = file_of(addr)
        if f.kind ~= "file" then return -1 end
        offset = L.tonum64(offset)
        local base = whence == 0 and 0 or whence == 1 and f.pos or #f.data
        local np = base + offset
        if np < 0 then
            set_errno(22)
            return -1
        end
        f.pos = np
        f.eof = false
        f.ungot = nil
        return 0
    end

    function L.ftell(addr)
        local f = file_of(addr)
        if f.kind ~= "file" then return -1 end
        return f.pos
    end

    function L.rewind(addr)
        local f = file_of(addr)
        f.pos = 0
        f.eof = false
        f.error = false
        f.ungot = nil
    end

    function L.fgetpos(addr, pos)
        U64[pos] = L.ftell(addr)
        return 0
    end

    function L.fsetpos(addr, pos)
        return L.fseek(addr, U64[pos], 0)
    end

    function L.remove(pathAddr)
        local fsys = rawget(_ENV, "fs") or fs
        local path = cstr(pathAddr)
        if shell and shell.resolve and ssub(path, 1, 1) ~= "/" then path = shell.resolve(path) end
        if not fsys or not fsys.exists(path) then
            set_errno(2)
            return -1
        end
        local ok = pcall(fsys.delete, path)
        return ok and 0 or -1
    end

    function L.rename(fromAddr, toAddr)
        local fsys = rawget(_ENV, "fs") or fs
        local from, to = cstr(fromAddr), cstr(toAddr)
        if shell and shell.resolve then
            if ssub(from, 1, 1) ~= "/" then from = shell.resolve(from) end
            if ssub(to, 1, 1) ~= "/" then to = shell.resolve(to) end
        end
        if not fsys or not fsys.exists(from) then
            set_errno(2)
            return -1
        end
        if fsys.exists(to) then pcall(fsys.delete, to) end
        local ok = pcall(fsys.move, from, to)
        return ok and 0 or -1
    end

    function L.tmpfile()
        local f = new_file("file")
        f.readable = true
        f.writable = true
        return f.addr
    end

    function L.setvbuf() return 0 end
    function L.setbuf() end
    function L.fileno(addr)
        if addr == STDIN then return 0 elseif addr == STDOUT then return 1 elseif addr == STDERR then return 2 end
        return 3
    end

    local VA = {}
    local next_va = 1

    function L.va_start(args)
        local h = next_va
        next_va = next_va + 1
        VA[h] = { args = args, i = 0 }
        return h
    end

    function L.va_copy(h)
        local src = VA[h]
        local n = next_va
        next_va = next_va + 1
        VA[n] = { args = src and src.args or { n = 0 }, i = src and src.i or 0 }
        return n
    end

    function L.va_end(h)
        VA[h] = nil
    end

    local function wrap(v, bits, unsigned)
        if type(v) == "boolean" then v = v and 1 or 0 end
        if bits >= 64 then
            if unsigned then return L.tou64(v) end
            return L.tos64(v)
        end
        local _, lo = rtmod.halves(v)
        local x = lo % 2 ^ bits
        if not unsigned and x >= 2 ^ (bits - 1) then x = x - 2 ^ bits end
        return x
    end

    function L.va_arg(h, kind)
        local st = VA[h]
        if not st then return 0 end
        st.i = st.i + 1
        local v = st.args[st.i]
        if v == nil then return 0 end
        if kind == nil then return v end
        if kind == "d" then return type(v) == "table" and L.tonum64(v) or v end
        if kind == "p" then return type(v) == "number" and v or 0 end
        if kind == "b" then return v ~= 0 and v ~= false end
        local unsigned = ssub(kind, 1, 1) == "u"
        local bits = tonumber(ssub(kind, 2))
        return wrap(v, bits, unsigned)
    end

    local function args_from(packed, start)
        local i = start - 1
        return function()
            i = i + 1
            return packed[i]
        end
    end

    local function args_from_va(h)
        local st = VA[h]
        return function()
            if not st then return nil end
            st.i = st.i + 1
            return st.args[st.i]
        end
    end
    L.args_from_va = args_from_va

    local fmt_int, fmt_float, pad = fmt.int, fmt.float, fmt.pad

    local function cformat(f, next_arg)
        local parts, n = {}, 0
        local i, len = 1, #f
        local written = 0
        while i <= len do
            local p = sfind(f, "%", i, true)
            if not p then
                n = n + 1
                parts[n] = ssub(f, i)
                written = written + (len - i + 1)
                break
            end
            if p > i then
                n = n + 1
                parts[n] = ssub(f, i, p - 1)
                written = written + (p - i)
            end
            i = p + 1
            local fs, fe = sfind(f, "^[%-%+ #0']*", i)
            local flags = ssub(f, fs, fe)
            i = fe + 1
            local width
            if ssub(f, i, i) == "*" then
                local w = next_arg() or 0
                if type(w) == "table" then w = rtmod.box_tonumber(w) end
                w = rtmod.halves(w) and select(2, rtmod.halves(w)) or 0
                if w >= 2147483648 then w = w - 4294967296 end
                if w < 0 then
                    flags = flags .. "-"
                    w = -w
                end
                width = w
                i = i + 1
            else
                local ws, we = sfind(f, "^%d+", i)
                if ws then
                    width = tonumber(ssub(f, ws, we))
                    i = we + 1
                end
            end
            local prec
            if ssub(f, i, i) == "." then
                i = i + 1
                if ssub(f, i, i) == "*" then
                    local pv = next_arg() or 0
                    local _, lo = rtmod.halves(pv)
                    if lo >= 2147483648 then lo = lo - 4294967296 end
                    prec = lo >= 0 and lo or nil
                    i = i + 1
                else
                    local ps, pe = sfind(f, "^%d+", i)
                    if ps then
                        prec = tonumber(ssub(f, ps, pe))
                        i = pe + 1
                    else
                        prec = 0
                    end
                end
            end
            local ls, le = sfind(f, "^[hljztLq]+", i)
            local length = ""
            if ls then
                length = ssub(f, ls, le)
                i = le + 1
            end
            if length == "q" then length = "ll" end
            if length == "j" or length == "z" or length == "t" then length = "l" end
            local conv = ssub(f, i, i)
            i = i + 1
            local piece
            if conv == "d" or conv == "i" or conv == "u" or conv == "x" or conv == "X" or conv == "o" then
                local v = next_arg()
                if v == nil then v = 0 end
                if type(v) == "number" and v ~= floor(v) then v = L.d2i64(v) end
                piece = fmt_int(v, conv, flags, width, prec, length)
            elseif conv == "f" or conv == "F" or conv == "e" or conv == "E" or conv == "g" or conv == "G" or conv == "a" or conv == "A" then
                local v = next_arg()
                if v == nil then v = 0 end
                if type(v) == "table" then v = rtmod.box_tonumber(v) end
                if type(v) == "boolean" then v = v and 1 or 0 end
                piece = fmt_float(v, conv, flags, width, prec)
            elseif conv == "c" then
                local v = next_arg() or 0
                local _, lo = rtmod.halves(type(v) == "boolean" and (v and 1 or 0) or v)
                piece = pad(schar(lo % 256), width, sfind(flags, "-", 1, true), false)
            elseif conv == "s" then
                local v = next_arg()
                local s
                if v == 0 or v == nil then
                    s = "(null)"
                    if prec and prec < 6 then s = "" end
                elseif type(v) == "string" then
                    s = v
                    if prec then s = ssub(s, 1, prec) end
                else
                    s = cstr(v, prec)
                end
                piece = pad(s, width, sfind(flags, "-", 1, true), false)
            elseif conv == "p" then
                local v = next_arg() or 0
                if v == 0 then
                    piece = pad("(nil)", width, sfind(flags, "-", 1, true), false)
                else
                    piece = pad("0x" .. string.format("%x", v), width, sfind(flags, "-", 1, true), false)
                end
            elseif conv == "n" then
                local p2 = next_arg()
                if p2 and p2 ~= 0 then
                    if length == "l" or length == "ll" then L.I64[p2] = written
                    elseif length == "h" then L.M16[p2] = written
                    elseif length == "hh" then M8[p2] = written
                    else I32[p2] = written end
                end
                piece = ""
            elseif conv == "%" then
                piece = "%"
            elseif conv == "m" then
                piece = L.strerror_text(I32[L.addr_errno])
            else
                piece = "%" .. flags .. (width or "") .. (prec and "." .. prec or "") .. length .. conv
            end
            n = n + 1
            parts[n] = piece
            written = written + #piece
        end
        return concat(parts, "", 1, n)
    end
    L.cformat = cformat

    function L.printf(f, ...)
        local s = cformat(cstr(f), args_from(table.pack(...), 1))
        out(s)
        return #s
    end

    function L.fprintf(addr, f, ...)
        local s = cformat(cstr(f), args_from(table.pack(...), 1))
        if not fwrite_str(file_of(addr), s) then return -1 end
        return #s
    end

    function L.dprintf(fd, f, ...)
        local s = cformat(cstr(f), args_from(table.pack(...), 1))
        if fd == 2 then err(s) else out(s) end
        return #s
    end

    local function store_string(buf, s, limit)
        if limit then
            if limit <= 0 then return end
            if #s > limit - 1 then s = ssub(s, 1, limit - 1) end
        end
        L.bytes(buf, s)
        M8[buf + #s] = 0
    end

    function L.sprintf(buf, f, ...)
        local s = cformat(cstr(f), args_from(table.pack(...), 1))
        store_string(buf, s, nil)
        return #s
    end

    function L.snprintf(buf, size, f, ...)
        local s = cformat(cstr(f), args_from(table.pack(...), 1))
        if size > 0 then store_string(buf, s, size) end
        return #s
    end

    function L.vprintf(f, ap)
        local s = cformat(cstr(f), args_from_va(ap))
        out(s)
        return #s
    end

    function L.vfprintf(addr, f, ap)
        local s = cformat(cstr(f), args_from_va(ap))
        fwrite_str(file_of(addr), s)
        return #s
    end

    function L.vsprintf(buf, f, ap)
        local s = cformat(cstr(f), args_from_va(ap))
        store_string(buf, s, nil)
        return #s
    end

    function L.vsnprintf(buf, size, f, ap)
        local s = cformat(cstr(f), args_from_va(ap))
        if size > 0 then store_string(buf, s, size) end
        return #s
    end

    function L.asprintf(strp, f, ...)
        local s = cformat(cstr(f), args_from(table.pack(...), 1))
        local buf = L.malloc(#s + 1)
        store_string(buf, s, nil)
        U64[strp] = buf
        return #s
    end

    function L.perror(s)
        local msg = L.strerror_text(I32[L.addr_errno])
        if s ~= 0 then
            local p = cstr(s)
            if p ~= "" then msg = p .. ": " .. msg end
        end
        err(msg .. "\n")
    end

    local function source_string(s)
        local pos = 1
        return {
            getc = function()
                if pos > #s then return EOF end
                local c = sbyte(s, pos)
                pos = pos + 1
                return c
            end,
            ungetc = function(c)
                if c ~= EOF then pos = pos - 1 end
            end,
        }
    end

    local function source_file(f)
        return {
            getc = function() return fgetc_file(f) end,
            ungetc = function(c) ungetc_file(f, c) end,
        }
    end

    local function is_space(c)
        return c == 32 or c >= 9 and c <= 13
    end

    local function store_int(ptr, v, length, unsigned)
        if ptr == 0 or ptr == nil then return end
        if length == "hh" then M8[ptr] = (v + 128) % 256 - 128
        elseif length == "h" then L.M16[ptr] = (v + 32768) % 65536 - 32768
        elseif length == "l" or length == "ll" or length == "j" or length == "z" or length == "t" or length == "q" then
            if unsigned then L.U64[ptr] = v else L.I64[ptr] = v end
        else
            if unsigned then L.U32[ptr] = v % 4294967296 else I32[ptr] = (v + 2147483648) % 4294967296 - 2147483648 end
        end
    end

    local function scan_int(src, base, width, unsigned)
        local digits = {}
        local count = 0
        local function getc()
            if width and count >= width then return EOF end
            local c = src.getc()
            if c ~= EOF then count = count + 1 end
            return c
        end
        local c = getc()
        local neg = false
        if c == 45 or c == 43 then
            neg = c == 45
            c = getc()
        end
        if base == 0 or base == 16 then
            if c == 48 then
                digits[#digits + 1] = 0
                local c2 = getc()
                if c2 == 120 or c2 == 88 then
                    local c3 = getc()
                    local d3 = c3 ~= EOF and tonumber(schar(c3), 16)
                    if d3 then
                        base = 16
                        digits = {}
                        c = c3
                    else
                        src.ungetc(c3)
                        if c2 ~= EOF then src.ungetc(c2) end
                        return neg and 0 or 0, true
                    end
                else
                    if base == 0 then base = 8 end
                    c = c2
                end
            elseif base == 0 then
                base = 10
            end
        end
        while c ~= EOF do
            local d = tonumber(schar(c), 36)
            if not d or d >= base then break end
            digits[#digits + 1] = d
            c = getc()
        end
        if c ~= EOF then src.ungetc(c) end
        if #digits == 0 then return nil end
        local v = 0
        for _, d in ipairs(digits) do
            v = L.add64u(L.mul64u(v, base), d)
        end
        if neg then v = L.neg64u(v) end
        if not unsigned then v = L.tos64(v) end
        return v
    end

    local function scan_float(src, width)
        local buf = {}
        local count = 0
        local function getc()
            if width and count >= width then return EOF end
            local c = src.getc()
            if c ~= EOF then count = count + 1 end
            return c
        end
        local c = getc()
        if c == 45 or c == 43 then
            buf[#buf + 1] = schar(c)
            c = getc()
        end
        if c == 105 or c == 73 or c == 110 or c == 78 then
            local word = {}
            while c ~= EOF and (c >= 65 and c <= 90 or c >= 97 and c <= 122) and #word < 8 do
                word[#word + 1] = schar(c)
                c = getc()
            end
            if c ~= EOF then src.ungetc(c) end
            local w = concat(word):lower()
            local sign = buf[1] == "-" and -1 or 1
            if w == "inf" or w == "infinity" then return sign * math.huge end
            if w == "nan" then return 0 / 0 end
            return nil
        end
        local any = false
        local hex = false
        if c == 48 then
            buf[#buf + 1] = "0"
            any = true
            c = getc()
            if c == 120 or c == 88 then
                hex = true
                buf[#buf + 1] = "x"
                c = getc()
            end
        end
        local isDigit = hex and function(x) return x and tonumber(schar(x), 16) ~= nil end
            or function(x) return x and x >= 48 and x <= 57 end
        while c ~= EOF and isDigit(c) do
            buf[#buf + 1] = schar(c)
            any = true
            c = getc()
        end
        if c == 46 then
            buf[#buf + 1] = "."
            c = getc()
            while c ~= EOF and isDigit(c) do
                buf[#buf + 1] = schar(c)
                any = true
                c = getc()
            end
        end
        if not any then
            if c ~= EOF then src.ungetc(c) end
            return nil
        end
        if (not hex and (c == 101 or c == 69)) or (hex and (c == 112 or c == 80)) then
            local save = #buf
            buf[#buf + 1] = "e"
            local c2 = getc()
            if c2 == 45 or c2 == 43 then
                buf[#buf + 1] = schar(c2)
                c2 = getc()
            end
            local expDigits = false
            while c2 ~= EOF and c2 >= 48 and c2 <= 57 do
                buf[#buf + 1] = schar(c2)
                expDigits = true
                c2 = getc()
            end
            if not expDigits then
                for k = #buf, save + 1, -1 do buf[k] = nil end
            end
            c = c2
        end
        if c ~= EOF then src.ungetc(c) end
        local text = concat(buf)
        if hex then
            text = text:gsub("e", "p")
            return L.parse_hex_float(text)
        end
        return tonumber(text)
    end

    local function cscan(src, f, next_arg)
        local assigned = 0
        local consumed = 0
        local i, len = 1, #f
        local any_input = false
        local function getc()
            local c = src.getc()
            if c ~= EOF then
                consumed = consumed + 1
                any_input = true
            end
            return c
        end
        local function ungetc(c)
            if c ~= EOF then
                consumed = consumed - 1
                src.ungetc(c)
            end
        end
        local counted = { getc = getc, ungetc = ungetc }
        while i <= len do
            local fc = sbyte(f, i)
            if is_space(fc) then
                while i <= len and is_space(sbyte(f, i)) do i = i + 1 end
                local c = getc()
                while c ~= EOF and is_space(c) do c = getc() end
                ungetc(c)
            elseif fc ~= 37 then
                local c = getc()
                if c ~= fc then
                    ungetc(c)
                    if c == EOF and assigned == 0 and not any_input then return EOF end
                    return assigned
                end
                i = i + 1
            else
                i = i + 1
                local suppress = false
                if ssub(f, i, i) == "*" then
                    suppress = true
                    i = i + 1
                end
                local ws, we = sfind(f, "^%d+", i)
                local width
                if ws then
                    width = tonumber(ssub(f, ws, we))
                    i = we + 1
                end
                local ls, le = sfind(f, "^[hljztLq]+", i)
                local length = ""
                if ls then
                    length = ssub(f, ls, le)
                    i = le + 1
                end
                local conv = ssub(f, i, i)
                i = i + 1
                if conv == "%" then
                    local c = getc()
                    while c ~= EOF and is_space(c) do c = getc() end
                    if c ~= 37 then
                        ungetc(c)
                        return assigned
                    end
                elseif conv == "n" then
                    local p = next_arg()
                    if not suppress then store_int(p, consumed, length, false) end
                else
                    if conv ~= "c" and conv ~= "[" then
                        local c = getc()
                        while c ~= EOF and is_space(c) do c = getc() end
                        if c == EOF then
                            if assigned == 0 then return EOF end
                            return assigned
                        end
                        ungetc(c)
                    end
                    if conv == "d" or conv == "i" or conv == "u" or conv == "x" or conv == "X" or conv == "o" then
                        local base = conv == "d" and 10 or conv == "u" and 10 or conv == "i" and 0 or conv == "o" and 8 or 16
                        local v = scan_int(counted, base, width, conv ~= "d" and conv ~= "i")
                        if v == nil then return assigned end
                        if not suppress then
                            store_int(next_arg(), v, length, conv ~= "d" and conv ~= "i")
                            assigned = assigned + 1
                        end
                    elseif conv == "f" or conv == "e" or conv == "g" or conv == "E" or conv == "G" or conv == "a" or conv == "F" then
                        local v = scan_float(counted, width)
                        if v == nil then return assigned end
                        if not suppress then
                            local p = next_arg()
                            if length == "l" or length == "L" then L.F64[p] = v else L.F32[p] = L.fround(v) end
                            assigned = assigned + 1
                        end
                    elseif conv == "s" then
                        local p = not suppress and next_arg() or nil
                        local k = 0
                        local c = getc()
                        while c ~= EOF and not is_space(c) and (not width or k < width) do
                            if p then M8[p + k] = c >= 128 and c - 256 or c end
                            k = k + 1
                            c = getc()
                        end
                        ungetc(c)
                        if k == 0 then return assigned end
                        if p then
                            M8[p + k] = 0
                            assigned = assigned + 1
                        end
                    elseif conv == "c" then
                        local p = not suppress and next_arg() or nil
                        local w = width or 1
                        for k = 0, w - 1 do
                            local c = getc()
                            if c == EOF then
                                if k == 0 then
                                    if assigned == 0 then return EOF end
                                    return assigned
                                end
                                break
                            end
                            if p then M8[p + k] = c >= 128 and c - 256 or c end
                        end
                        if p then assigned = assigned + 1 end
                    elseif conv == "[" then
                        local negate = false
                        if ssub(f, i, i) == "^" then
                            negate = true
                            i = i + 1
                        end
                        local set = {}
                        local first = true
                        while i <= len do
                            local ch = ssub(f, i, i)
                            if ch == "]" and not first then break end
                            first = false
                            if ssub(f, i + 1, i + 1) == "-" and ssub(f, i + 2, i + 2) ~= "]" and i + 2 <= len then
                                for x = sbyte(ch), sbyte(f, i + 2) do set[x] = true end
                                i = i + 3
                            else
                                set[sbyte(ch)] = true
                                i = i + 1
                            end
                        end
                        i = i + 1
                        local p = not suppress and next_arg() or nil
                        local k = 0
                        local c = getc()
                        while c ~= EOF and (set[c] == true) ~= negate and (not width or k < width) do
                            if p then M8[p + k] = c >= 128 and c - 256 or c end
                            k = k + 1
                            c = getc()
                        end
                        ungetc(c)
                        if k == 0 then
                            if c == EOF and assigned == 0 then return EOF end
                            return assigned
                        end
                        if p then
                            M8[p + k] = 0
                            assigned = assigned + 1
                        end
                    elseif conv == "p" then
                        local v = scan_int(counted, 16, width, true)
                        if v == nil then return assigned end
                        if not suppress then
                            U64[next_arg()] = v
                            assigned = assigned + 1
                        end
                    else
                        return assigned
                    end
                end
            end
        end
        return assigned
    end

    function L.scanf(f, ...)
        return cscan(source_file(files[STDIN]), cstr(f), args_from(table.pack(...), 1))
    end

    function L.fscanf(addr, f, ...)
        return cscan(source_file(file_of(addr)), cstr(f), args_from(table.pack(...), 1))
    end

    function L.sscanf(s, f, ...)
        return cscan(source_string(cstr(s)), cstr(f), args_from(table.pack(...), 1))
    end

    function L.vscanf(f, ap)
        return cscan(source_file(files[STDIN]), cstr(f), args_from_va(ap))
    end

    function L.vfscanf(addr, f, ap)
        return cscan(source_file(file_of(addr)), cstr(f), args_from_va(ap))
    end

    function L.vsscanf(s, f, ap)
        return cscan(source_string(cstr(s)), cstr(f), args_from_va(ap))
    end

    L.stdin_getc = stdin_getc
    L.stdin_ungetc = stdin_ungetc
    L.fgetc_file = fgetc_file
    L.ungetc_file = ungetc_file
    L.files = files
    L.STDIN, L.STDOUT, L.STDERR = STDIN, STDOUT, STDERR

    local function program_position(linemap, names, line)
        local best
        for entry in linemap:gmatch("[^;]+") do
            local l, f, cl = entry:match("^(%d+),(%d+),(%d+)$")
            l = tonumber(l)
            if l and l <= line then best = { tonumber(f), tonumber(cl) } elseif l and l > line then break end
        end
        if not best then return nil end
        return (names[best[1] + 1] or "?") .. ":" .. best[2]
    end

    local function where(chunk_source, linemap, names)
        for level = 2, 40 do
            local info = debug.getinfo(level, "Sl")
            if not info then break end
            if info.source == chunk_source and info.currentline and info.currentline > 0 then
                return program_position(linemap, names, info.currentline)
            end
        end
        return nil
    end

    function L.run(main, init, nparams, linemap, names, ...)
        local args = table.pack(...)
        local chunk_source = debug.getinfo(2, "S").source
        local status
        local location
        L.locate = function() return where(chunk_source, linemap, names) end
        local ok, e = xpcall(function()
            init()
            local argc = args.n + 1
            local progname = names[1] or "a.out"
            progname = progname:gsub("^.*/", ""):gsub("%.[^.]*$", "")
            L.progname = progname
            local argv = L.malloc((argc + 1) * 8)
            for k = 0, argc - 1 do
                local s = k == 0 and (L.argv0 or progname) or tostring(args[k])
                local p = L.malloc(#s + 1)
                L.bytes(p, s)
                M8[p + #s] = 0
                U64[argv + k * 8] = p
            end
            U64[argv + argc * 8] = 0
            local r
            if nparams >= 2 then r = main(argc, argv) else r = main() end
            return r
        end, function(err)
            if type(err) == "string" then
                if err == "Terminated" or sfind(err, "Too long without yielding", 1, true)
                    or sfind(err, "test time limit", 1, true) then
                    return err
                end
                location = where(chunk_source, linemap, names)
            elseif getmetatable(err) == rtmod.SIGNAL and err.signal then
                location = err.location or where(chunk_source, linemap, names)
            end
            return err
        end)
        if ok then
            status = e or 0
        elseif getmetatable(e) == rtmod.SIGNAL then
            if e.exit ~= nil then
                status = e.exit
            else
                L.flush_all()
                printError(e.signal)
                if location and e.signal ~= "Aborted" then printError("  at " .. location) end
                return e.status
            end
        elseif type(e) == "table" and L.uncaught then
            local st = L.uncaught(e)
            return st
        elseif type(e) == "string" and (e == "Terminated" or sfind(e, "Too long without yielding", 1, true)
            or sfind(e, "test time limit", 1, true)) then
            if L.cxx_unwind and L.CS and L.CS.n > 0 and not sfind(e, "test time limit", 1, true) then
                pcall(L.cxx_unwind, 0)
            end
            L.flush_all()
            error(e, 0)
        elseif type(e) == "string" and sfind(e, "stack overflow", 1, true) then
            L.flush_all()
            printError("Segmentation fault")
            if location then printError("  at " .. location) end
            return 139
        else
            L.flush_all()
            local msg = tostring(e)
            msg = msg:gsub("^[^:]+:%d+: ", "")
            printError((location and location .. ": " or "") .. "internal error: " .. msg)
            return 1
        end
        local ok2, e2 = pcall(function()
            local list = L.atexit_list
            for k = #list, 1, -1 do
                local fnAddr = list[k]
                list[k] = nil
                if type(fnAddr) == "function" then fnAddr() else L.FN[fnAddr]() end
            end
            if L.run_static_destructors then L.run_static_destructors() end
        end)
        L.flush_all()
        if not ok2 then
            if getmetatable(e2) == rtmod.SIGNAL and e2.exit ~= nil then return e2.exit end
            if type(e2) == "string" and (e2 == "Terminated" or sfind(e2, "Too long without yielding", 1, true)) then error(e2, 0) end
        end
        if type(status) == "table" then status = status[2] end
        return status
    end
end

return M
