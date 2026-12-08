-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The C standard library (stdlib.h, string.h, ctype.h, math.h, time.h, errno.h) for C and C++ programs.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may be removed or changed at any time.

@local
]]

local rtmod = require "cc.internal.cfamily.rt"

local floor, abs, huge = math.floor, math.abs, math.huge
local schar, ssub, sfind, slower = string.char, string.sub, string.find, string.lower

local TWO32, TWO31 = 4294967296, 2147483648

local ERRORS = {
    [0] = "Success", [1] = "Operation not permitted", [2] = "No such file or directory", [3] = "No such process",
    [4] = "Interrupted system call", [5] = "Input/output error", [9] = "Bad file descriptor",
    [11] = "Resource temporarily unavailable", [12] = "Cannot allocate memory", [13] = "Permission denied",
    [17] = "File exists", [20] = "Not a directory", [21] = "Is a directory", [22] = "Invalid argument",
    [24] = "Too many open files", [28] = "No space left on device", [33] = "Numerical argument out of domain",
    [34] = "Numerical result out of range",
}

local M = {}

function M.install(L)
    local M8, I32, U64, F64 = L.M8, L.I32, L.U64, L.F64
    local cstr, segv = L.cstr, L.segv
    local set_errno = L.set_errno

    function L.strerror_text(e)
        return ERRORS[e] or ("Unknown error " .. tostring(e))
    end

    local strerror_bufs = {}
    function L.strerror(e)
        local p = strerror_bufs[e]
        if not p then
            local s = L.strerror_text(e)
            p = L.malloc(#s + 1)
            L.bytes(p, s)
            M8[p + #s] = 0
            strerror_bufs[e] = p
        end
        return p
    end

    function L.atexit(f)
        L.atexit_list[#L.atexit_list + 1] = f
        return 0
    end

    function L.at_quick_exit(f) return L.atexit(f) end
    function L.quick_exit(status) L.exit(status) end
    function L._Exit(status) L.flush_all() L.exit(status) end
    L._exit = L._Exit

    function L.getenv() return 0 end
    function L.secure_getenv() return 0 end
    function L.setenv() return -1 end
    function L.unsetenv() return 0 end
    function L.system(cmd)
        if cmd == 0 then return 0 end
        return -1
    end

    local function is_space(c) return c == 32 or c >= 9 and c <= 13 end

    local function strto_int(p, base, unsigned, bits)
        local i = 0
        local c = M8[p] % 256
        while is_space(c) do
            i = i + 1
            c = M8[p + i] % 256
        end
        local neg = false
        if c == 45 or c == 43 then
            neg = c == 45
            i = i + 1
            c = M8[p + i] % 256
        end
        if (base == 0 or base == 16) and c == 48 then
            local x = M8[p + i + 1] % 256
            if x == 120 or x == 88 then
                local d = tonumber(schar(M8[p + i + 2] % 256), 16)
                if d then
                    base = 16
                    i = i + 2
                    c = M8[p + i] % 256
                end
            end
        end
        if base == 0 then base = c == 48 and 8 or 10 end
        local start = i
        local hi, lo = 0, 0
        local overflow = false
        while true do
            local d = c >= 48 and c <= 57 and c - 48 or c >= 97 and c <= 122 and c - 87 or c >= 65 and c <= 90 and c - 55 or 99
            if d >= base then break end
            local nlo = lo * base + d
            local carry = floor(nlo / TWO32)
            nlo = nlo - carry * TWO32
            local nhi = hi * base + carry
            if nhi >= TWO32 then overflow = true end
            hi, lo = nhi % TWO32, nlo
            i = i + 1
            c = M8[p + i] % 256
        end
        if i == start then return 0, 0 end
        local v
        if unsigned then
            if overflow then
                set_errno(34)
                v = rtmod.canon_u(TWO32 - 1, TWO32 - 1)
            else
                if neg then
                    local h, l = rtmod.halves(L.neg64u(rtmod.canon_u(hi, lo)))
                    hi, lo = h, l
                end
                v = rtmod.canon_u(hi, lo)
                if bits == 32 then
                    v = v
                end
            end
            return v, i
        end
        local limitHi = TWO31
        if overflow or hi > limitHi or hi == limitHi and lo > 0 and not neg or hi == limitHi and not neg then
            if overflow or hi > limitHi or hi == limitHi and (lo > 0 or not neg) then
                set_errno(34)
                v = neg and rtmod.canon_s(TWO31, 0) or rtmod.canon_s(TWO31 - 1, TWO32 - 1)
                return v, i
            end
        end
        v = rtmod.canon_s(hi, lo)
        if neg then v = L.neg64s(v) end
        if bits == 32 then
            local _, l = rtmod.halves(v)
            v = l >= TWO31 and l - TWO32 or l
        end
        return v, i
    end

    function L.strtol(p, endp, base)
        local v, n = strto_int(p, base, false, 64)
        if endp ~= 0 then U64[endp] = p + n end
        return v
    end
    L.strtoll = L.strtol
    L.strtoimax = L.strtol

    function L.strtoul(p, endp, base)
        local v, n = strto_int(p, base, true, 64)
        if endp ~= 0 then U64[endp] = p + n end
        return v
    end
    L.strtoull = L.strtoul
    L.strtoumax = L.strtoul

    function L.atoi(p)
        local v = strto_int(p, 10, false, 32)
        return v
    end

    function L.atol(p)
        local v = strto_int(p, 10, false, 64)
        return v
    end
    L.atoll = L.atol

    function L.parse_hex_float(text)
        local neg = false
        local s = text
        if ssub(s, 1, 1) == "-" then
            neg = true
            s = ssub(s, 2)
        elseif ssub(s, 1, 1) == "+" then
            s = ssub(s, 2)
        end
        s = s:gsub("^0[xX]", "")
        local mant, exp = s:match("^([%x%.]*)[pP]([%+%-]?%d+)$")
        if not mant then
            mant = s
            exp = "0"
        end
        local int, frac = mant:match("^(%x*)%.?(%x*)$")
        local v = 0
        for k = 1, #int do v = v * 16 + tonumber(ssub(int, k, k), 16) end
        local scale = 1 / 16
        for k = 1, #frac do
            v = v + tonumber(ssub(frac, k, k), 16) * scale
            scale = scale / 16
        end
        v = v * 2 ^ tonumber(exp)
        return neg and -v or v
    end

    local function strto_d(p)
        local i = 0
        local c = M8[p] % 256
        while is_space(c) do
            i = i + 1
            c = M8[p + i] % 256
        end
        local start = i
        local buf = {}
        if c == 45 or c == 43 then
            buf[#buf + 1] = schar(c)
            i = i + 1
            c = M8[p + i] % 256
        end
        local word = {}
        for k = 0, 7 do
            local x = M8[p + i + k] % 256
            if not (x >= 65 and x <= 90 or x >= 97 and x <= 122) then break end
            word[#word + 1] = schar(x)
        end
        local w = slower(table.concat(word))
        local sign = buf[1] == "-" and -1 or 1
        if ssub(w, 1, 8) == "infinity" then return sign * huge, i + 8 end
        if ssub(w, 1, 3) == "inf" then return sign * huge, i + 3 end
        if ssub(w, 1, 3) == "nan" then return 0 / 0, i + 3 end
        local hex = false
        if c == 48 and (M8[p + i + 1] % 256 == 120 or M8[p + i + 1] % 256 == 88) then
            hex = true
            buf[#buf + 1] = "0x"
            i = i + 2
            c = M8[p + i] % 256
        end
        local function digit(x)
            if hex then return x >= 48 and x <= 57 or x >= 97 and x <= 102 or x >= 65 and x <= 70 end
            return x >= 48 and x <= 57
        end
        local any = false
        while digit(c) do
            buf[#buf + 1] = schar(c)
            any = true
            i = i + 1
            c = M8[p + i] % 256
        end
        if c == 46 then
            local save = i
            buf[#buf + 1] = "."
            i = i + 1
            c = M8[p + i] % 256
            local fracDigits = false
            while digit(c) do
                buf[#buf + 1] = schar(c)
                fracDigits = true
                any = true
                i = i + 1
                c = M8[p + i] % 256
            end
            if not fracDigits and not any then i = save end
        end
        if not any then return 0, 0 end
        if not hex and (c == 101 or c == 69) or hex and (c == 112 or c == 80) then
            local j = i + 1
            local e = M8[p + j] % 256
            local ebuf = { hex and "p" or "e" }
            if e == 45 or e == 43 then
                ebuf[#ebuf + 1] = schar(e)
                j = j + 1
                e = M8[p + j] % 256
            end
            if e >= 48 and e <= 57 then
                while e >= 48 and e <= 57 do
                    ebuf[#ebuf + 1] = schar(e)
                    j = j + 1
                    e = M8[p + j] % 256
                end
                for _, x in ipairs(ebuf) do buf[#buf + 1] = x end
                i = j
            end
        end
        local text = table.concat(buf)
        local v
        if hex then v = L.parse_hex_float(text) else v = tonumber(text) end
        if v == nil then return 0, start end
        if v == huge or v == -huge then set_errno(34) end
        return v, i
    end

    function L.strtod(p, endp)
        local v, n = strto_d(p)
        if endp ~= 0 then U64[endp] = p + n end
        return v
    end
    L.strtold = L.strtod

    function L.strtof(p, endp)
        local v, n = strto_d(p)
        if endp ~= 0 then U64[endp] = p + n end
        return L.fround(v)
    end

    function L.atof(p)
        local v = strto_d(p)
        return v
    end

    function L.abs(x)
        if x < 0 then
            if x == -TWO31 then return x end
            return -x
        end
        return x
    end

    function L.labs(x)
        if x < 0 then return L.neg64s(x) end
        return x
    end
    L.llabs = L.labs
    L.imaxabs = L.labs

    function L.div(r, a, b)
        I32[r] = L.div32(a, b)
        I32[r + 4] = L.mod32(a, b)
        return r
    end

    function L.ldiv(r, a, b)
        L.I64[r] = L.div64s(a, b)
        L.I64[r + 8] = L.mod64s(a, b)
        return r
    end
    L.lldiv = L.ldiv
    L.imaxdiv = L.ldiv

    local rstate = {}
    local rindex = 0

    local function srand(seed)
        seed = seed % TWO32
        if seed == 0 then seed = 1 end
        local r = {}
        r[0] = seed
        for i = 1, 30 do
            local hi = floor(r[i - 1] / 127773)
            local lo = r[i - 1] % 127773
            local word = 16807 * lo - 2836 * hi
            if word < 0 then word = word + 2147483647 end
            r[i] = word
        end
        for i = 31, 33 do r[i] = r[i - 31] end
        rstate = r
        rindex = 34
        for _ = 34, 343 do
            local v = (rstate[rindex - 31] + rstate[rindex - 3]) % TWO32
            rstate[rindex] = v
            rstate[rindex - 34] = nil
            rindex = rindex + 1
        end
    end

    local function rand()
        local v = (rstate[rindex - 31] + rstate[rindex - 3]) % TWO32
        rstate[rindex] = v
        rstate[rindex - 34] = nil
        rindex = rindex + 1
        return floor(v / 2)
    end

    srand(1)
    function L.srand(seed)
        local _, lo = rtmod.halves(seed)
        srand(lo)
    end
    L.rand = rand
    function L.random() return rand() end
    function L.srandom(seed) L.srand(seed) end
    function L.rand_r(p)
        local s = L.U32[p]
        s = (L.umul32(s, 1103515245) + 12345) % TWO32
        L.U32[p] = s
        return floor(s / 65536) % 32768
    end
    function L.drand48() return rand() / TWO31 end

    function L.qsort(base, n, size, cmpAddr)
        if n <= 1 then return end
        local cmp = L.FN[cmpAddr]
        local idx = {}
        for i = 1, n do idx[i] = i - 1 end
        local tmp = {}
        local function less(x, y)
            return cmp(base + x * size, base + y * size) < 0
        end
        local function merge(lo, mid, hi)
            local i, j, k = lo, mid + 1, lo
            while i <= mid and j <= hi do
                if less(idx[j], idx[i]) then
                    tmp[k] = idx[j]
                    j = j + 1
                else
                    tmp[k] = idx[i]
                    i = i + 1
                end
                k = k + 1
            end
            while i <= mid do
                tmp[k] = idx[i]
                i = i + 1
                k = k + 1
            end
            while j <= hi do
                tmp[k] = idx[j]
                j = j + 1
                k = k + 1
            end
            for x = lo, hi do idx[x] = tmp[x] end
        end
        local breathe = L.breathe
        for lo = 1, n, 8 do
            if lo % 2048 == 1 then breathe() end
            local hi = math.min(lo + 7, n)
            for i = lo + 1, hi do
                local v = idx[i]
                local j = i - 1
                while j >= lo and less(v, idx[j]) do
                    idx[j + 1] = idx[j]
                    j = j - 1
                end
                idx[j + 1] = v
            end
        end
        local width = 8
        while width < n do
            for lo = 1, n, width * 2 do
                local mid = lo + width - 1
                local hi = math.min(lo + width * 2 - 1, n)
                if mid < hi then merge(lo, mid, hi) end
                if lo % 4096 < width * 2 then breathe() end
            end
            width = width * 2
        end
        local total = n * size
        local scratch = L.malloc(total)
        L.memcpy(scratch, base, total)
        for i = 1, n do
            if i % 4096 == 0 then breathe() end
            local from = idx[i]
            if from ~= i - 1 then L.memcpy(base + (i - 1) * size, scratch + from * size, size) end
        end
        L.free(scratch)
    end

    function L.bsearch(key, base, n, size, cmpAddr)
        local cmp = L.FN[cmpAddr]
        local lo, hi = 0, n - 1
        while lo <= hi do
            local mid = floor((lo + hi) / 2)
            local p = base + mid * size
            local c = cmp(key, p)
            if c == 0 then return p end
            if c < 0 then hi = mid - 1 else lo = mid + 1 end
        end
        return 0
    end

    L.strlen = L.strlen

    function L.strnlen(p, n)
        local i = 0
        while i < n and M8[p + i] ~= 0 do i = i + 1 end
        return i
    end

    function L.strcpy(d, s)
        if d == 0 or s == 0 then segv() end
        local i = 0
        while true do
            local c = M8[s + i]
            M8[d + i] = c
            if c == 0 then break end
            i = i + 1
        end
        return d
    end

    function L.strncpy(d, s, n)
        local i = 0
        while i < n do
            local c = M8[s + i]
            if c == 0 then break end
            M8[d + i] = c
            i = i + 1
        end
        while i < n do
            M8[d + i] = 0
            i = i + 1
        end
        return d
    end

    function L.stpcpy(d, s)
        local i = 0
        while true do
            local c = M8[s + i]
            M8[d + i] = c
            if c == 0 then return d + i end
            i = i + 1
        end
    end

    function L.strcat(d, s)
        local n = L.strlen(d)
        L.strcpy(d + n, s)
        return d
    end

    function L.strncat(d, s, n)
        local dl = L.strlen(d)
        local i = 0
        while i < n do
            local c = M8[s + i]
            if c == 0 then break end
            M8[d + dl + i] = c
            i = i + 1
        end
        M8[d + dl + i] = 0
        return d
    end

    function L.strcmp(a, b)
        if a == 0 or b == 0 then segv() end
        local i = 0
        while true do
            local x, y = M8[a + i] % 256, M8[b + i] % 256
            if x ~= y then return x - y end
            if x == 0 then return 0 end
            i = i + 1
        end
    end

    function L.strncmp(a, b, n)
        local i = 0
        while i < n do
            local x, y = M8[a + i] % 256, M8[b + i] % 256
            if x ~= y then return x - y end
            if x == 0 then return 0 end
            i = i + 1
        end
        return 0
    end

    L.strcoll = L.strcmp

    local function lower(c)
        if c >= 65 and c <= 90 then return c + 32 end
        return c
    end

    function L.strcasecmp(a, b)
        local i = 0
        while true do
            local x, y = lower(M8[a + i] % 256), lower(M8[b + i] % 256)
            if x ~= y then return x - y end
            if x == 0 then return 0 end
            i = i + 1
        end
    end

    function L.strncasecmp(a, b, n)
        local i = 0
        while i < n do
            local x, y = lower(M8[a + i] % 256), lower(M8[b + i] % 256)
            if x ~= y then return x - y end
            if x == 0 then return 0 end
            i = i + 1
        end
        return 0
    end

    function L.strchr(p, c)
        c = c % 256
        local i = 0
        while true do
            local x = M8[p + i] % 256
            if x == c then return p + i end
            if x == 0 then return 0 end
            i = i + 1
        end
    end

    function L.strrchr(p, c)
        c = c % 256
        local i = 0
        local found = 0
        while true do
            local x = M8[p + i] % 256
            if x == c then found = p + i end
            if x == 0 then return found end
            i = i + 1
        end
    end

    function L.strstr(h, n)
        local hs = cstr(h)
        local ns = cstr(n)
        local at = sfind(hs, ns, 1, true)
        if not at then return 0 end
        return h + at - 1
    end

    function L.strcasestr(h, n)
        local hs = slower(cstr(h))
        local ns = slower(cstr(n))
        local at = sfind(hs, ns, 1, true)
        if not at then return 0 end
        return h + at - 1
    end

    local function set_of(p)
        local set = {}
        local i = 0
        while true do
            local c = M8[p + i] % 256
            if c == 0 then break end
            set[c] = true
            i = i + 1
        end
        return set
    end

    function L.strspn(p, accept)
        local set = set_of(accept)
        local i = 0
        while true do
            local c = M8[p + i] % 256
            if c == 0 or not set[c] then return i end
            i = i + 1
        end
    end

    function L.strcspn(p, reject)
        local set = set_of(reject)
        local i = 0
        while true do
            local c = M8[p + i] % 256
            if c == 0 or set[c] then return i end
            i = i + 1
        end
    end

    function L.strpbrk(p, accept)
        local set = set_of(accept)
        local i = 0
        while true do
            local c = M8[p + i] % 256
            if c == 0 then return 0 end
            if set[c] then return p + i end
            i = i + 1
        end
    end

    local strtok_save = 0
    local function strtok_r(p, delim, savep)
        if p == 0 then p = savep end
        if p == 0 then return 0, 0 end
        local set = set_of(delim)
        while true do
            local c = M8[p] % 256
            if c == 0 then return 0, 0 end
            if not set[c] then break end
            p = p + 1
        end
        local start = p
        while true do
            local c = M8[p] % 256
            if c == 0 then return start, 0 end
            if set[c] then
                M8[p] = 0
                return start, p + 1
            end
            p = p + 1
        end
    end

    function L.strtok(p, delim)
        local tok, rest = strtok_r(p, delim, strtok_save)
        strtok_save = rest
        return tok
    end

    function L.strtok_r(p, delim, savepp)
        local tok, rest = strtok_r(p, delim, U64[savepp])
        U64[savepp] = rest
        return tok
    end

    function L.strsep(strpp, delim)
        local p = U64[strpp]
        if p == 0 then return 0 end
        local set = set_of(delim)
        local i = p
        while true do
            local c = M8[i] % 256
            if c == 0 then
                U64[strpp] = 0
                return p
            end
            if set[c] then
                M8[i] = 0
                U64[strpp] = i + 1
                return p
            end
            i = i + 1
        end
    end

    function L.strdup(s)
        local n = L.strlen(s)
        local p = L.malloc(n + 1)
        if p == 0 then return 0 end
        L.memcpy(p, s, n + 1)
        return p
    end

    function L.strndup(s, max)
        local n = L.strnlen(s, max)
        local p = L.malloc(n + 1)
        L.memcpy(p, s, n)
        M8[p + n] = 0
        return p
    end

    function L.strrev(p)
        local n = L.strlen(p)
        for i = 0, floor(n / 2) - 1 do
            local a, b = M8[p + i], M8[p + n - 1 - i]
            M8[p + i], M8[p + n - 1 - i] = b, a
        end
        return p
    end

    function L.memcmp(a, b, n)
        for i = 0, n - 1 do
            local x, y = L.read_byte(a + i), L.read_byte(b + i)
            if x ~= y then return x - y end
        end
        return 0
    end

    function L.memchr(p, c, n)
        c = c % 256
        for i = 0, n - 1 do
            if L.read_byte(p + i) == c then return p + i end
        end
        return 0
    end

    function L.memrchr(p, c, n)
        c = c % 256
        for i = n - 1, 0, -1 do
            if L.read_byte(p + i) == c then return p + i end
        end
        return 0
    end

    local raw_memcpy, raw_memmove, raw_memset = L.memcpy, L.memmove, L.memset
    function L.memcpy(d, s, n)
        raw_memcpy(d, s, n)
        return d
    end
    function L.memmove(d, s, n)
        raw_memmove(d, s, n)
        return d
    end
    function L.memset(d, c, n)
        raw_memset(d, c, n)
        return d
    end
    L.raw_memcpy = raw_memcpy

    function L.mempcpy(d, s, n)
        raw_memcpy(d, s, n)
        return d + n
    end

    function L.bzero(d, n) L.zero(d, n) end
    function L.explicit_bzero(d, n) L.zero(d, n) end

    function L.strxfrm(d, s, n)
        local len = L.strlen(s)
        if n > 0 then L.strncpy(d, s, n) end
        return len
    end

    local function c8(c)
        if c == -1 then return -1 end
        return c % 256
    end

    function L.isalpha(c) c = c8(c) return (c >= 65 and c <= 90 or c >= 97 and c <= 122) and 1024 or 0 end
    function L.isdigit(c) c = c8(c) return (c >= 48 and c <= 57) and 2048 or 0 end
    function L.isalnum(c) c = c8(c) return (c >= 48 and c <= 57 or c >= 65 and c <= 90 or c >= 97 and c <= 122) and 8 or 0 end
    function L.isupper(c) c = c8(c) return (c >= 65 and c <= 90) and 256 or 0 end
    function L.islower(c) c = c8(c) return (c >= 97 and c <= 122) and 512 or 0 end
    function L.isspace(c) c = c8(c) return (c == 32 or c >= 9 and c <= 13) and 8192 or 0 end
    function L.isblank(c) c = c8(c) return (c == 32 or c == 9) and 1 or 0 end
    function L.isxdigit(c) c = c8(c) return (c >= 48 and c <= 57 or c >= 65 and c <= 70 or c >= 97 and c <= 102) and 4096 or 0 end
    function L.ispunct(c) c = c8(c) return (c >= 33 and c <= 47 or c >= 58 and c <= 64 or c >= 91 and c <= 96 or c >= 123 and c <= 126) and 4 or 0 end
    function L.isprint(c) c = c8(c) return (c >= 32 and c <= 126) and 16384 or 0 end
    function L.isgraph(c) c = c8(c) return (c >= 33 and c <= 126) and 32768 or 0 end
    function L.iscntrl(c) c = c8(c) return (c >= 0 and c < 32 or c == 127) and 2 or 0 end
    function L.isascii(c) return (c >= 0 and c < 128) and 1 or 0 end
    function L.toupper(c)
        if c >= 97 and c <= 122 then return c - 32 end
        return c
    end
    function L.tolower(c)
        if c >= 65 and c <= 90 then return c + 32 end
        return c
    end
    function L.toascii(c) return c % 128 end

    local function round_half_away(x)
        if x ~= x or x == huge or x == -huge then return x end
        local a = abs(x)
        local i = floor(a)
        if a - i >= 0.5 then i = i + 1 end
        return x < 0 and -i or i
    end

    local function rint(x)
        if x ~= x or x == huge or x == -huge then return x end
        local i = floor(x)
        local f = x - i
        if f > 0.5 or f == 0.5 and i % 2 ~= 0 then i = i + 1 end
        return i
    end

    function L.round(x)
        local r = round_half_away(x)
        if r == 0 and (x < 0 or 1 / x < 0) then return -0.0 end
        return r
    end
    L.roundf = function(x) return L.fround(L.round(x)) end
    L.roundl = L.round
    function L.lround(x) return L.d2i64(round_half_away(x)) end
    L.llround = L.lround
    L.rint = rint
    L.nearbyint = rint
    function L.lrint(x) return L.d2i64(rint(x)) end
    L.llrint = L.lrint
    function L.trunc(x)
        if x ~= x or x == huge or x == -huge then return x end
        local r = x >= 0 and floor(x) or -floor(-x)
        if r == 0 and (x < 0 or 1 / x < 0) then return -0.0 end
        return r
    end
    L.truncf = L.trunc
    function L.floor(x)
        local r = floor(x)
        if r == 0 and (1 / x < 0) then return -0.0 end
        return r
    end
    function L.ceil(x)
        local r = math.ceil(x)
        if r == 0 and (x < 0 or 1 / x < 0) then return -0.0 end
        return r
    end
    L.floorf, L.ceilf = L.floor, L.ceil
    L.floorl, L.ceill = L.floor, L.ceil
    function L.fabs(x) return abs(x) end
    L.fabsf, L.fabsl = L.fabs, L.fabs
    function L.sqrt(x) return math.sqrt(x) end
    function L.sqrtf(x) return L.fround(math.sqrt(x)) end
    L.sqrtl = L.sqrt
    function L.cbrt(x)
        if x < 0 then return -((-x) ^ (1 / 3)) end
        local r = x ^ (1 / 3)
        local rr = floor(r + 0.5)
        if rr * rr * rr == x then return rr end
        return r
    end
    function L.pow(x, y)
        if x == 1 or y == 0 then return 1 end
        return x ^ y
    end
    function L.powf(x, y) return L.fround(L.pow(x, y)) end
    L.powl = L.pow
    function L.exp(x) return math.exp(x) end
    function L.exp2(x) return 2 ^ x end
    function L.expm1(x)
        if abs(x) < 1e-5 then return x + x * x / 2 + x * x * x / 6 end
        return math.exp(x) - 1
    end
    function L.log(x)
        if x < 0 then return 0 / 0 end
        if x == 0 then return -huge end
        return math.log(x)
    end
    function L.log10(x)
        if x < 0 then return 0 / 0 end
        if x == 0 then return -huge end
        local r = math.log(x, 10)
        local rr = floor(r + 0.5)
        if 10 ^ rr == x then return rr end
        return r
    end
    function L.log2(x)
        if x < 0 then return 0 / 0 end
        if x == 0 then return -huge end
        local m, e = math.frexp(x)
        if m == 0.5 then return e - 1 end
        return math.log(x) / math.log(2)
    end
    function L.log1p(x)
        if abs(x) < 1e-5 then return x - x * x / 2 + x * x * x / 3 end
        return math.log(1 + x)
    end
    function L.logb(x)
        if x == 0 then return -huge end
        local _, e = math.frexp(x)
        return e - 1
    end
    function L.ilogb(x)
        if x == 0 then return -2147483648 end
        local _, e = math.frexp(x)
        return e - 1
    end
    function L.sin(x) return math.sin(x) end
    function L.cos(x) return math.cos(x) end
    function L.tan(x) return math.tan(x) end
    function L.asin(x) return math.asin(x) end
    function L.acos(x) return math.acos(x) end
    function L.atan(x) return math.atan(x) end
    function L.atan2(y, x) return math.atan2(y, x) end
    function L.sinh(x) return (math.exp(x) - math.exp(-x)) / 2 end
    function L.cosh(x) return (math.exp(x) + math.exp(-x)) / 2 end
    function L.tanh(x)
        if x > 20 then return 1 elseif x < -20 then return -1 end
        local a, b = math.exp(x), math.exp(-x)
        return (a - b) / (a + b)
    end
    function L.asinh(x) return math.log(x + math.sqrt(x * x + 1)) end
    function L.acosh(x) return math.log(x + math.sqrt(x * x - 1)) end
    function L.atanh(x) return 0.5 * math.log((1 + x) / (1 - x)) end
    function L.hypot(x, y)
        x, y = abs(x), abs(y)
        if x == huge or y == huge then return huge end
        if x < y then x, y = y, x end
        if x == 0 then return 0 end
        local r = y / x
        return x * math.sqrt(1 + r * r)
    end
    function L.fmod(x, y)
        if y == 0 then return 0 / 0 end
        return math.fmod(x, y)
    end
    L.fmodf = L.fmod
    L.fmodl = L.fmod
    function L.remainder(x, y)
        local n = rint(x / y)
        return x - n * y
    end
    function L.fmax(x, y)
        if x ~= x then return y end
        if y ~= y then return x end
        return x > y and x or y
    end
    function L.fmin(x, y)
        if x ~= x then return y end
        if y ~= y then return x end
        return x < y and x or y
    end
    L.fmaxf, L.fminf = L.fmax, L.fmin
    function L.fdim(x, y) return x > y and x - y or 0 end
    function L.fma(x, y, z) return x * y + z end
    function L.copysign(x, y)
        local neg = y < 0 or y == 0 and 1 / y < 0
        x = abs(x)
        return neg and -x or x
    end
    function L.signbit(x) return (x < 0 or x == 0 and 1 / x < 0) and 1 or 0 end
    function L.frexp(x, ep)
        local m, e = math.frexp(x)
        I32[ep] = e
        return m
    end
    function L.ldexp(x, e) return math.ldexp(x, e) end
    L.scalbn = L.ldexp
    L.scalbln = L.ldexp
    function L.modf(x, ip)
        local i = x >= 0 and floor(x) or -floor(-x)
        if x == huge or x == -huge then
            F64[ip] = x
            return x > 0 and 0.0 or -0.0
        end
        F64[ip] = i
        return x - i
    end
    function L.modff(x, ip)
        local i = x >= 0 and floor(x) or -floor(-x)
        L.F32[ip] = i
        return x - i
    end
    function L.nan() return 0 / 0 end
    function L.isnan(x) return x ~= x and 1 or 0 end
    function L.isinf(x)
        if x == huge then return 1 elseif x == -huge then return -1 end
        return 0
    end
    function L.isfinite(x) return (x == x and x ~= huge and x ~= -huge) and 1 or 0 end
    function L.isnormal(x)
        if x ~= x or x == huge or x == -huge or x == 0 then return 0 end
        return abs(x) >= 2.2250738585072014e-308 and 1 or 0
    end
    function L.fpclassify(x)
        if x ~= x then return 0 end
        if x == huge or x == -huge then return 1 end
        if x == 0 then return 2 end
        if abs(x) < 2.2250738585072014e-308 then return 3 end
        return 4
    end
    function L.nextafter(x, y)
        if x ~= x or y ~= y then return x + y end
        if x == y then return y end
        if x == 0 then return y > 0 and 4.9406564584124654e-324 or -4.9406564584124654e-324 end
        local b = string.pack("<d", x)
        local lo, hi = string.unpack("<I4I4", b)
        local up = (y > x) == (x > 0)
        if up then
            lo = lo + 1
            if lo == TWO32 then
                lo = 0
                hi = hi + 1
            end
        else
            if lo == 0 then
                lo = TWO32 - 1
                hi = hi - 1
            else
                lo = lo - 1
            end
        end
        return (string.unpack("<d", string.pack("<I4I4", lo, hi)))
    end
    L.nexttoward = L.nextafter
    function L.erf(x)
        local sign = x < 0 and -1 or 1
        x = abs(x)
        if x < 2 then
            local sum, term, n = x, x, 0
            repeat
                n = n + 1
                term = -term * x * x / n
                local add = term / (2 * n + 1)
                sum = sum + add
            until abs(add) < 1e-17 * abs(sum) or n > 200
            return sign * 2 / math.sqrt(math.pi) * sum
        end
        local t = 1 / (1 + 0.5 * x)
        local y = t * math.exp(-x * x - 1.26551223 + t * (1.00002368 + t * (0.37409196 + t * (0.09678418 + t * (-0.18628806
            + t * (0.27886807 + t * (-1.13520398 + t * (1.48851587 + t * (-0.82215223 + t * 0.17087277)))))))))
        return sign * (1 - y)
    end
    function L.erfc(x) return 1 - L.erf(x) end
    function L.tgamma(x)
        if x == floor(x) and x > 0 and x < 171 then
            local r = 1
            for i = 2, x - 1 do r = r * i end
            return r
        end
        if x < 0.5 then return math.pi / (math.sin(math.pi * x) * L.tgamma(1 - x)) end
        x = x - 1
        local g = 7
        local c = { 0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
            -176.61502916214059, 12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6, 1.5056327351493116e-7, }
        local a = c[1]
        local t = x + g + 0.5
        for i = 1, 8 do a = a + c[i + 1] / (x + i) end
        return math.sqrt(2 * math.pi) * t ^ (x + 0.5) * math.exp(-t) * a
    end
    function L.lgamma(x) return math.log(abs(L.tgamma(x))) end

    for _, name in ipairs { "sin", "cos", "tan", "asin", "acos", "atan", "exp", "log", "log10", "log2", "cbrt",
        "sinh", "cosh", "tanh", "exp2", "expm1", "log1p", "erf", "erfc", "tgamma", "lgamma", "asinh", "acosh", "atanh",
    } do
        local f = L[name]
        L[name .. "f"] = function(x) return L.fround(f(x)) end
        L[name .. "l"] = f
    end
    function L.atan2f(y, x) return L.fround(math.atan2(y, x)) end
    L.atan2l = L.atan2
    function L.hypotf(x, y) return L.fround(L.hypot(x, y)) end
    L.hypotl = L.hypot
    L.ldexpf, L.ldexpl, L.frexpf, L.frexpl = L.ldexp, L.ldexp, L.frexp, L.frexp
    L.copysignf, L.copysignl = L.copysign, L.copysign
    L.nanf, L.nanl = L.nan, L.nan
    L.rintf, L.lrintf, L.llrintf, L.lroundf, L.llroundf = rint, L.lrint, L.llrint, L.lround, L.llround

    local function epoch_ms()
        local o = rawget(_ENV, "os") or os
        if o and o.epoch then return o.epoch("utc") end
        return 0
    end

    local function cpu_clock()
        local o = rawget(_ENV, "os") or os
        if o and o.clock then return o.clock() end
        return 0
    end
    local clock_start = cpu_clock()

    function L.time(p)
        local t = floor(epoch_ms() / 1000)
        if p ~= 0 then L.I64[p] = t end
        return t
    end

    function L.clock()
        return floor((cpu_clock() - clock_start) * 1000000)
    end

    function L.difftime(a, b)
        return L.tonum64(a) - L.tonum64(b)
    end

    local tm_buf
    local function days_to_civil(z)
        z = z + 719468
        local era = floor(z / 146097)
        local doe = z - era * 146097
        local yoe = floor((doe - floor(doe / 1460) + floor(doe / 36524) - floor(doe / 146096)) / 365)
        local y = yoe + era * 400
        local doy = doe - (365 * yoe + floor(yoe / 4) - floor(yoe / 100))
        local mp = floor((5 * doy + 2) / 153)
        local d = doy - floor((153 * mp + 2) / 5) + 1
        local m = mp < 10 and mp + 3 or mp - 9
        if m <= 2 then y = y + 1 end
        return y, m, d
    end

    local function is_leap(y) return y % 4 == 0 and (y % 100 ~= 0 or y % 400 == 0) end

    local function fill_tm(p, t)
        local days = floor(t / 86400)
        local secs = t - days * 86400
        local y, m, d = days_to_civil(days)
        local cum = { 0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334 }
        local yday = cum[m] + d - 1
        if m > 2 and is_leap(y) then yday = yday + 1 end
        I32[p] = secs % 60
        I32[p + 4] = floor(secs / 60) % 60
        I32[p + 8] = floor(secs / 3600)
        I32[p + 12] = d
        I32[p + 16] = m - 1
        I32[p + 20] = y - 1900
        I32[p + 24] = (days + 4) % 7
        I32[p + 28] = yday
        I32[p + 32] = 0
        L.I64[p + 40] = 0
        U64[p + 48] = 0
        return p
    end

    function L.gmtime(tp)
        tm_buf = tm_buf or L.malloc(56)
        return fill_tm(tm_buf, L.tonum64(L.I64[tp]))
    end
    L.localtime = L.gmtime
    function L.gmtime_r(tp, out) return fill_tm(out, L.tonum64(L.I64[tp])) end
    L.localtime_r = L.gmtime_r

    function L.mktime(p)
        local y = I32[p + 20] + 1900
        local m = I32[p + 16] + 1
        local d = I32[p + 12]
        y = y + floor((m - 1) / 12)
        m = (m - 1) % 12 + 1
        local yy = m <= 2 and y - 1 or y
        local era = floor(yy / 400)
        local yoe = yy - era * 400
        local mp = m > 2 and m - 3 or m + 9
        local doy = floor((153 * mp + 2) / 5) + d - 1
        local doe = yoe * 365 + floor(yoe / 4) - floor(yoe / 100) + doy
        local days = era * 146097 + doe - 719468
        local t = days * 86400 + I32[p + 8] * 3600 + I32[p + 4] * 60 + I32[p]
        fill_tm(p, t)
        return t
    end

    local DAYS = { "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday" }
    local MONTHS = { "January", "February", "March", "April", "May", "June", "July", "August", "September", "October",
        "November", "December",
    }

    local function strftime_text(f, p)
        local sec, min, hour = I32[p], I32[p + 4], I32[p + 8]
        local mday, mon, year = I32[p + 12], I32[p + 16], I32[p + 20] + 1900
        local wday, yday = I32[p + 24], I32[p + 28]
        local function two(n) return string.format("%02d", n) end
        local out = f:gsub("%%(.)", function(c)
            if c == "Y" then return tostring(year)
            elseif c == "y" then return two(year % 100)
            elseif c == "m" then return two(mon + 1)
            elseif c == "d" then return two(mday)
            elseif c == "e" then return string.format("%2d", mday)
            elseif c == "H" then return two(hour)
            elseif c == "I" then return two((hour + 11) % 12 + 1)
            elseif c == "M" then return two(min)
            elseif c == "S" then return two(sec)
            elseif c == "p" then return hour < 12 and "AM" or "PM"
            elseif c == "A" then return DAYS[wday + 1] or "?"
            elseif c == "a" then return ssub(DAYS[wday + 1] or "?", 1, 3)
            elseif c == "B" then return MONTHS[mon + 1] or "?"
            elseif c == "b" or c == "h" then return ssub(MONTHS[mon + 1] or "?", 1, 3)
            elseif c == "j" then return string.format("%03d", yday + 1)
            elseif c == "w" then return tostring(wday)
            elseif c == "u" then return tostring(wday == 0 and 7 or wday)
            elseif c == "n" then return "\n"
            elseif c == "t" then return "\t"
            elseif c == "%" then return "%"
            elseif c == "D" then return two(mon + 1) .. "/" .. two(mday) .. "/" .. two(year % 100)
            elseif c == "F" then return year .. "-" .. two(mon + 1) .. "-" .. two(mday)
            elseif c == "T" then return two(hour) .. ":" .. two(min) .. ":" .. two(sec)
            elseif c == "R" then return two(hour) .. ":" .. two(min)
            elseif c == "c" then
                return ssub(DAYS[wday + 1] or "?", 1, 3) .. " " .. ssub(MONTHS[mon + 1] or "?", 1, 3) .. " "
                    .. string.format("%2d", mday) .. " " .. two(hour) .. ":" .. two(min) .. ":" .. two(sec) .. " " .. year
            elseif c == "x" then return two(mon + 1) .. "/" .. two(mday) .. "/" .. two(year % 100)
            elseif c == "X" then return two(hour) .. ":" .. two(min) .. ":" .. two(sec)
            elseif c == "Z" then return "UTC"
            elseif c == "z" then return "+0000"
            elseif c == "s" then return tostring(L.tonum64(L.mktime(p)))
            end
            return "%" .. c
        end)
        return out
    end

    function L.strftime(buf, max, f, p)
        local s = strftime_text(cstr(f), p)
        if #s + 1 > max then return 0 end
        L.bytes(buf, s)
        M8[buf + #s] = 0
        return #s
    end

    local asctime_buf
    function L.asctime(p)
        local s = strftime_text("%a %b %e %H:%M:%S %Y\n", p)
        asctime_buf = asctime_buf or L.malloc(32)
        L.bytes(asctime_buf, s)
        M8[asctime_buf + #s] = 0
        return asctime_buf
    end

    function L.ctime(tp) return L.asctime(L.localtime(tp)) end

    function L.timespec_get(ts, base)
        local ms = epoch_ms()
        L.I64[ts] = floor(ms / 1000)
        L.I64[ts + 8] = (ms % 1000) * 1000000
        return base
    end

    function L.clock_gettime(_, ts)
        local ms = epoch_ms()
        L.I64[ts] = floor(ms / 1000)
        L.I64[ts + 8] = (ms % 1000) * 1000000
        return 0
    end

    function L.gettimeofday(tv)
        local ms = epoch_ms()
        L.I64[tv] = floor(ms / 1000)
        L.I64[tv + 8] = (ms % 1000) * 1000
        return 0
    end

    function L.sleep(seconds)
        L.flush_all()
        os.sleep(L.tonum64(seconds))
        return 0
    end

    function L.usleep(us)
        L.flush_all()
        os.sleep(L.tonum64(us) / 1000000)
        return 0
    end

    function L.nanosleep(req)
        L.flush_all()
        os.sleep(L.tonum64(L.I64[req]) + L.tonum64(L.I64[req + 8]) / 1e9)
        return 0
    end

    function L.__assert_fail(expr, file, line, func)
        local msg = (L.progname or "a.out") .. ": " .. cstr(file) .. ":" .. line .. ": " .. cstr(func) .. ": Assertion '"
            .. cstr(expr) .. "' failed."
        L.fatal_message(msg)
        L.abort()
    end

    function L.getpid() return 1 end
    function L.isatty() return 1 end
    function L.signal() return 0 end
    function L.raise(sig)
        if sig == 6 then L.abort() end
        if sig == 11 then segv() end
        if sig == 8 then L.fpe() end
        return 0
    end
    function L.setlocale() return 0 end

    local function popcount32(x)
        x = x % TWO32
        local n = 0
        while x > 0 do
            n = n + x % 2
            x = floor(x / 2)
        end
        return n
    end
    L.__builtin_popcount = popcount32
    function L.__builtin_popcountl(x)
        local hi, lo = rtmod.halves(x)
        return popcount32(hi) + popcount32(lo)
    end
    L.__builtin_popcountll = L.__builtin_popcountl

    local function clz32(x)
        x = x % TWO32
        if x == 0 then return 32 end
        local n = 0
        while x < TWO31 do
            x = x * 2
            n = n + 1
        end
        return n
    end
    local function ctz32(x)
        x = x % TWO32
        if x == 0 then return 32 end
        local n = 0
        while x % 2 == 0 do
            x = x / 2
            n = n + 1
        end
        return n
    end
    L.__builtin_clz = clz32
    L.__builtin_ctz = ctz32
    function L.__builtin_clzl(x)
        local hi, lo = rtmod.halves(x)
        if hi ~= 0 then return clz32(hi) end
        return 32 + clz32(lo)
    end
    L.__builtin_clzll = L.__builtin_clzl
    function L.__builtin_ctzl(x)
        local hi, lo = rtmod.halves(x)
        if lo ~= 0 then return ctz32(lo) end
        return 32 + ctz32(hi)
    end
    L.__builtin_ctzll = L.__builtin_ctzl
    function L.__builtin_ffs(x)
        if x == 0 then return 0 end
        return ctz32(x) + 1
    end
    function L.__builtin_ffsl(x)
        if x == 0 then return 0 end
        return L.__builtin_ctzl(x) + 1
    end
    L.__builtin_ffsll = L.__builtin_ffsl
    function L.__builtin_parity(x) return popcount32(x) % 2 end
    function L.__builtin_parityl(x) return L.__builtin_popcountl(x) % 2 end
    L.__builtin_parityll = L.__builtin_parityl
    function L.__builtin_clrsb(x)
        if x < 0 then x = -1 - x end
        return clz32(x) - 1
    end
    function L.__builtin_bswap16(x) return (x % 256) * 256 + floor(x / 256) % 256 end
    function L.__builtin_bswap32(x)
        x = x % TWO32
        local b0, b1, b2, b3 = x % 256, floor(x / 256) % 256, floor(x / 65536) % 256, floor(x / 16777216)
        return ((b0 * 256 + b1) * 256 + b2) * 256 + b3
    end
    function L.__builtin_bswap64(x)
        local hi, lo = rtmod.halves(x)
        return rtmod.canon_u(L.__builtin_bswap32(lo), L.__builtin_bswap32(hi))
    end
    function L.__builtin_trap() L.raise_trap() end
    function L.raise_trap()
        L.flush_all()
        error(setmetatable({ signal = "Illegal instruction", status = 132 }, rtmod.SIGNAL), 0)
    end
    L.__builtin_abort = L.abort
    L.__builtin_abs = L.abs
    L.__builtin_labs = L.labs
    L.__builtin_llabs = L.labs
    function L.__builtin_nan() return 0 / 0 end
    L.__builtin_nanf = L.__builtin_nan
    function L.__builtin_isnan(x) return x ~= x and 1 or 0 end
    L.__builtin_isinf = L.isinf
    L.__builtin_isfinite = L.isfinite
    L.__builtin_signbit = L.signbit
    L.__builtin_floor = L.floor
    L.__builtin_ceil = L.ceil
    L.__builtin_copysign = L.copysign
    function L.__builtin_powi(x, n) return x ^ n end
    L.__builtin_memcpy = L.memcpy
    L.__builtin_memset = L.memset
    L.__builtin_memmove = L.memmove
    L.__builtin_memcmp = L.memcmp
    L.__builtin_strlen = L.strlen
    L.__builtin_strcmp = L.strcmp
    L.__builtin_alloca = L.malloc
    function L.__builtin_frame_address() return 0 end
    L.__builtin_return_address = L.__builtin_frame_address
    function L.__builtin_FILE() return 0 end
    function L.__builtin_FUNCTION() return 0 end

    local function overflow_op(op)
        return function(a, b, p)
            return op(a, b, p)
        end
    end
    L.overflow_op = overflow_op
end

return M
