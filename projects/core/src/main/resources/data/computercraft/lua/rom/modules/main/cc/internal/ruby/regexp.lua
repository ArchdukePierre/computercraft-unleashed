-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Regular expressions for the Ruby runtime: a parser, a compiler to a small
instruction set, and a backtracking matcher which keeps its own stack (so a
long subject or many choices can not overflow Lua's stack).

Also Regexp, MatchData and the String methods which use patterns.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@tparam table R The runtime, which this part adds to.
@local
]]

return function(R)
    local type, getmetatable, setmetatable, select, tostring, next = type, getmetatable, setmetatable, select, tostring, next
    local ssub, sbyte, schar, sfind, sfmt, slower, supper, srep = string.sub, string.byte, string.char, string.find, string.format, string.lower, string.upper, string.rep
    local tconcat, tunpack = table.concat, table.unpack

    local defm, defs, argn = R.defm, R.defsm, R.argn
    local String = R.String
    local str, sv, s_of, inspect = R.str, R.sv, R.s_of, R.inspect
    local arr = R.arr_of

    local Regexp = R.defclass("Regexp", R.Object)
    local MatchData = R.defclass("MatchData", R.Object)
    R.Regexp, R.MatchData = Regexp, MatchData
    R.set_const(Regexp, "IGNORECASE", 1)
    R.set_const(Regexp, "EXTENDED", 2)
    R.set_const(Regexp, "MULTILINE", 4)
    local RegexpMT = R.instance_mt(Regexp)

    local function rx_error(msg, src)
        R.raise(R.RegexpError, msg .. ": /" .. src .. "/")
    end

    local function new_set() return {} end
    local function add_range(set, a, b) for c = a, b do set[c] = true end end
    local function add_set(set, other, negate)
        for c = 0, 255 do
            local has = other[c] == true
            if negate then has = not has end
            if has then set[c] = true end
        end
    end
    local function make(fn)
        local set = new_set()
        for c = 0, 255 do if fn(c) then set[c] = true end end
        return set
    end
    local function is_digit(c) return c >= 48 and c <= 57 end
    local function is_upper(c) return c >= 65 and c <= 90 end
    local function is_lower(c) return c >= 97 and c <= 122 end
    local function is_alpha(c) return is_upper(c) or is_lower(c) end
    local function is_word(c) return is_alpha(c) or is_digit(c) or c == 95 or c >= 128 end
    local function is_space(c) return c == 32 or (c >= 9 and c <= 13) end
    local DIGIT = make(is_digit)
    local WORD = make(is_word)
    local SPACE = make(is_space)
    local HEX = make(function(c) return is_digit(c) or (c >= 65 and c <= 70) or (c >= 97 and c <= 102) end)
    local POSIX = {
        alpha = make(function(c) return is_alpha(c) or c >= 128 end),
        digit = DIGIT,
        alnum = make(function(c) return is_alpha(c) or is_digit(c) or c >= 128 end),
        upper = make(is_upper),
        lower = make(is_lower),
        space = SPACE,
        punct = make(function(c) return (c >= 33 and c <= 47) or (c >= 58 and c <= 64) or (c >= 91 and c <= 96) or (c >= 123 and c <= 126) end),
        xdigit = HEX,
        word = WORD,
        cntrl = make(function(c) return c < 32 or c == 127 end),
        print = make(function(c) return c >= 32 and c ~= 127 end),
        graph = make(function(c) return c > 32 and c ~= 127 end),
        blank = make(function(c) return c == 32 or c == 9 end),
        ascii = make(function(c) return c < 128 end),
    }
    local PROPS = {
        alpha = POSIX.alpha, l = POSIX.alpha, letter = POSIX.alpha, digit = DIGIT, nd = DIGIT, n = DIGIT, alnum = POSIX.alnum,
        upper = POSIX.upper, lu = POSIX.upper, lower = POSIX.lower, ll = POSIX.lower, space = SPACE, punct = POSIX.punct,
        p = POSIX.punct, word = WORD, xdigit = HEX, cntrl = POSIX.cntrl, print = POSIX.print, graph = POSIX.graph,
        blank = POSIX.blank, ascii = POSIX.ascii, any = make(function() return true end),
    }

    local function fold(set)
        local out = new_set()
        for c = 0, 255 do
            if set[c] then
                out[c] = true
                if is_upper(c) then out[c + 32] = true elseif is_lower(c) then out[c - 32] = true end
            end
        end
        return out
    end

    local function parse(src, icase, multiline, extended)
        local pos = 1
        local n = #src
        local ngroups = 0
        local names = {}
        local name_list = {}

        local function peek(k) return sbyte(src, pos + (k or 0)) end

        local function skip_extended(flags)
            if not flags.x then return end
            while pos <= n do
                local c = peek()
                if is_space(c) then
                    pos = pos + 1
                elseif c == 35 then
                    while pos <= n and peek() ~= 10 do pos = pos + 1 end
                else
                    break
                end
            end
        end

        local parse_alt

        local function parse_hex(maxlen)
            local start = pos
            local v = 0
            while pos <= n and pos - start < maxlen do
                local c = peek()
                local d
                if is_digit(c) then d = c - 48 elseif c >= 97 and c <= 102 then d = c - 87 elseif c >= 65 and c <= 70 then d = c - 55 end
                if not d then break end
                v = v * 16 + d
                pos = pos + 1
            end
            if pos == start then rx_error("invalid hex escape", src) end
            return v
        end

        local function utf8_bytes(cp)
            local b = {}
            if cp < 0x80 then
                b[1] = cp
            elseif cp < 0x800 then
                b[1], b[2] = 0xC0 + math.floor(cp / 64), 0x80 + cp % 64
            elseif cp < 0x10000 then
                b[1], b[2], b[3] = 0xE0 + math.floor(cp / 4096), 0x80 + math.floor(cp / 64) % 64, 0x80 + cp % 64
            else
                b[1], b[2], b[3], b[4] = 0xF0 + math.floor(cp / 262144), 0x80 + math.floor(cp / 4096) % 64, 0x80 + math.floor(cp / 64) % 64, 0x80 + cp % 64
            end
            return b
        end

        local function parse_escape(in_class)
            local c = peek()
            if c == nil then rx_error("too short escape sequence", src) end
            pos = pos + 1
            local ch = schar(c)
            if ch == "d" then return "set", DIGIT end
            if ch == "D" then
                local s = new_set()
                add_set(s, DIGIT, true)
                return "set", s
            end
            if ch == "w" then return "set", WORD end
            if ch == "W" then
                local s = new_set()
                add_set(s, WORD, true)
                return "set", s
            end
            if ch == "s" then return "set", SPACE end
            if ch == "S" then
                local s = new_set()
                add_set(s, SPACE, true)
                return "set", s
            end
            if ch == "h" then return "set", HEX end
            if ch == "H" then
                local s = new_set()
                add_set(s, HEX, true)
                return "set", s
            end
            if ch == "p" or ch == "P" then
                if peek() ~= 123 then rx_error("invalid character property name", src) end
                local close = sfind(src, "}", pos, true)
                if not close then rx_error("invalid character property name", src) end
                local name = slower(ssub(src, pos + 1, close - 1))
                pos = close + 1
                local negate = ch == "P"
                if ssub(name, 1, 1) == "^" then
                    negate = not negate
                    name = ssub(name, 2)
                end
                local base = PROPS[name]
                if not base then rx_error("invalid character property name {" .. name .. "}", src) end
                local s = new_set()
                add_set(s, base, negate)
                return "set", s
            end
            if not in_class then
                if ch == "A" then return "node", { "bos" } end
                if ch == "z" then return "node", { "eos" } end
                if ch == "Z" then return "node", { "eosnl" } end
                if ch == "b" then return "node", { "wordb" } end
                if ch == "B" then return "node", { "nwordb" } end
                if ch == "G" then return "node", { "gpos" } end
                if ch == "R" then
                    return "node", { "alt", { { "str", "\r\n" }, { "set", make(function(x) return x >= 10 and x <= 13 end) } } }
                end
                if ch == "k" and peek() == 60 then
                    local close = sfind(src, ">", pos, true)
                    if not close then rx_error("invalid backref", src) end
                    local name = ssub(src, pos + 1, close - 1)
                    pos = close + 1
                    if tonumber(name) then return "node", { "backref", tonumber(name) } end
                    return "node", { "named_backref", name }
                end
                if c >= 49 and c <= 57 then
                    local num = c - 48
                    while pos <= n and is_digit(peek()) and num * 10 + peek() - 48 <= ngroups do
                        num = num * 10 + peek() - 48
                        pos = pos + 1
                    end
                    return "node", { "backref", num }
                end
            end
            if ch == "n" then return "char", { 10 } end
            if ch == "t" then return "char", { 9 } end
            if ch == "r" then return "char", { 13 } end
            if ch == "f" then return "char", { 12 } end
            if ch == "v" then return "char", { 11 } end
            if ch == "a" then return "char", { 7 } end
            if ch == "e" then return "char", { 27 } end
            if in_class and ch == "b" then return "char", { 8 } end
            if ch == "0" then
                local v = 0
                local k = 0
                while k < 2 and pos <= n and peek() >= 48 and peek() <= 55 do
                    v = v * 8 + peek() - 48
                    pos = pos + 1
                    k = k + 1
                end
                return "char", { v }
            end
            if ch == "x" then return "char", { parse_hex(2) } end
            if ch == "u" then
                if peek() == 123 then
                    pos = pos + 1
                    local v = parse_hex(6)
                    if peek() ~= 125 then rx_error("invalid Unicode escape", src) end
                    pos = pos + 1
                    return "char", utf8_bytes(v)
                end
                return "char", utf8_bytes(parse_hex(4))
            end
            if ch == "c" then
                local d = peek()
                pos = pos + 1
                return "char", { d % 32 }
            end
            return "char", { c }
        end

        local function parse_class(flags)
            local set = new_set()
            local negate = false
            if peek() == 94 then
                negate = true
                pos = pos + 1
            end
            local first = true
            local intersect = nil
            local done = false
            while not done do
                repeat
                if pos > n then rx_error("premature end of char-class", src) end
                local c = peek()
                if c == 93 and not first then
                    pos = pos + 1
                    done = true
                    break
                end
                first = false
                if c == 91 and peek(1) == 58 then
                    local close = sfind(src, ":]", pos + 2, true)
                    if close then
                        local name = ssub(src, pos + 2, close - 1)
                        local neg = false
                        if ssub(name, 1, 1) == "^" then
                            neg = true
                            name = ssub(name, 2)
                        end
                        local base = POSIX[name]
                        if not base then rx_error("invalid POSIX bracket type", src) end
                        add_set(set, base, neg)
                        pos = close + 2
                        break
                    end
                end
                if c == 91 then
                    pos = pos + 1
                    local inner = parse_class(flags)
                    add_set(set, inner, false)
                    break
                end
                if c == 38 and peek(1) == 38 then
                    pos = pos + 2
                    local rest = new_set()
                    local saved = set
                    set = rest
                    intersect = intersect or {}
                    intersect[#intersect + 1] = saved
                    break
                end
                do
                    local lo
                    if c == 92 then
                        pos = pos + 1
                        local kind, value = parse_escape(true)
                        if kind == "set" then
                            add_set(set, value, false)
                            break
                        end
                        if #value > 1 then
                            for _, b in next, value do set[b] = true end
                            break
                        end
                        lo = value[1]
                    else
                        lo = c
                        pos = pos + 1
                    end
                    if peek() == 45 and peek(1) ~= 93 and peek(1) ~= nil then
                        pos = pos + 1
                        local hi
                        if peek() == 92 then
                            pos = pos + 1
                            local kind, value = parse_escape(true)
                            if kind == "set" then rx_error("char-class value at end of range", src) end
                            hi = value[1]
                        else
                            hi = peek()
                            pos = pos + 1
                        end
                        if hi < lo then rx_error("empty range in char class", src) end
                        add_range(set, lo, hi)
                    else
                        set[lo] = true
                    end
                end
                until true
            end
            if intersect then
                for _, other in next, intersect do
                    for k = 0, 255 do if not other[k] then set[k] = nil end end
                end
            end
            if flags.i then set = fold(set) end
            if negate then
                local out = new_set()
                add_set(out, set, true)
                return out, true
            end
            return set, false
        end

        local function char_node(bytes, flags)
            if #bytes == 1 then
                local c = bytes[1]
                if flags.i and is_alpha(c) then
                    local s = new_set()
                    s[c] = true
                    s[is_upper(c) and c + 32 or c - 32] = true
                    return { "set", s }
                end
                return { "char", c }
            end
            local parts = {}
            for i, b in next, bytes do parts[i] = schar(b) end
            return { "str", tconcat(parts), flags.i }
        end

        local function parse_atom(flags)
            local c = peek()
            if c == 40 then
                pos = pos + 1
                if peek() == 63 then
                    pos = pos + 1
                    local d = peek()
                    if d == 58 then
                        pos = pos + 1
                        local node = parse_alt(flags)
                        if peek() ~= 41 then rx_error("end pattern with unmatched parenthesis", src) end
                        pos = pos + 1
                        return node
                    elseif d == 61 or d == 33 then
                        pos = pos + 1
                        local node = parse_alt(flags)
                        if peek() ~= 41 then rx_error("end pattern with unmatched parenthesis", src) end
                        pos = pos + 1
                        return { "look", true, d == 33, node }
                    elseif d == 60 and (peek(1) == 61 or peek(1) == 33) then
                        local neg = peek(1) == 33
                        pos = pos + 2
                        local node = parse_alt(flags)
                        if peek() ~= 41 then rx_error("end pattern with unmatched parenthesis", src) end
                        pos = pos + 1
                        return { "look", false, neg, node }
                    elseif d == 62 then
                        pos = pos + 1
                        local node = parse_alt(flags)
                        if peek() ~= 41 then rx_error("end pattern with unmatched parenthesis", src) end
                        pos = pos + 1
                        return { "atomic", node }
                    elseif d == 35 then
                        local close = sfind(src, ")", pos, true)
                        if not close then rx_error("end pattern in group", src) end
                        pos = close + 1
                        return { "empty" }
                    elseif d == 60 or d == 39 then
                        local close_char = d == 60 and ">" or "'"
                        local close = sfind(src, close_char, pos + 1, true)
                        if not close then rx_error("invalid group name", src) end
                        local name = ssub(src, pos + 1, close - 1)
                        pos = close + 1
                        ngroups = ngroups + 1
                        local k = ngroups
                        names[name] = names[name] or {}
                        table.insert(names[name], k)
                        name_list[#name_list + 1] = name
                        local node = parse_alt(flags)
                        if peek() ~= 41 then rx_error("end pattern with unmatched parenthesis", src) end
                        pos = pos + 1
                        return { "group", k, node }
                    else
                        local on = true
                        local newflags = { i = flags.i, m = flags.m, x = flags.x }
                        while pos <= n do
                            local e = schar(peek())
                            if e == "-" then
                                on = false
                            elseif e == "i" or e == "m" or e == "x" then
                                newflags[e] = on
                            else
                                break
                            end
                            pos = pos + 1
                        end
                        if peek() == 41 then
                            pos = pos + 1
                            flags.i, flags.m, flags.x = newflags.i, newflags.m, newflags.x
                            return { "empty" }
                        end
                        if peek() == 58 then
                            pos = pos + 1
                            local node = parse_alt(newflags)
                            if peek() ~= 41 then rx_error("end pattern with unmatched parenthesis", src) end
                            pos = pos + 1
                            return node
                        end
                        rx_error("undefined group option", src)
                    end
                end
                ngroups = ngroups + 1
                local k = ngroups
                local node = parse_alt({ i = flags.i, m = flags.m, x = flags.x })
                if peek() ~= 41 then rx_error("end pattern with unmatched parenthesis", src) end
                pos = pos + 1
                return { "group", k, node }
            elseif c == 91 then
                pos = pos + 1
                local set, negated = parse_class(flags)
                return { "set", set, negated }
            elseif c == 46 then
                pos = pos + 1
                return { "any", flags.m }
            elseif c == 94 then
                pos = pos + 1
                return { "bol" }
            elseif c == 36 then
                pos = pos + 1
                return { "eol" }
            elseif c == 92 then
                pos = pos + 1
                local kind, value = parse_escape(false)
                if kind == "set" then
                    if flags.i then value = fold(value) end
                    return { "set", value, false }
                end
                if kind == "node" then return value end
                return char_node(value, flags)
            end
            pos = pos + 1
            if c >= 0xC2 then
                local len = R.utf8_len(src, pos - 1, n)
                if len then
                    local bytes = { c }
                    for k = 1, len - 1 do bytes[k + 1] = sbyte(src, pos + k - 1) end
                    pos = pos + len - 1
                    return { "str", schar(tunpack(bytes)), false }
                end
            end
            return char_node({ c }, flags)
        end

        local function parse_quant(flags)
            skip_extended(flags)
            local atom = parse_atom(flags)
            while true do
                skip_extended(flags)
                local c = peek()
                local min, max
                if c == 42 then
                    min, max = 0, -1
                    pos = pos + 1
                elseif c == 43 then
                    min, max = 1, -1
                    pos = pos + 1
                elseif c == 63 then
                    min, max = 0, 1
                    pos = pos + 1
                elseif c == 123 then
                    local close = sfind(src, "}", pos, true)
                    local body = close and ssub(src, pos + 1, close - 1)
                    local a, b
                    if body then a, b = body:match("^(%d*),(%d*)$") end
                    if body and body:match("^%d+$") then
                        min = tonumber(body)
                        max = min
                    elseif a and (a ~= "" or b ~= "") then
                        min = a == "" and 0 or tonumber(a)
                        max = b == "" and -1 or tonumber(b)
                    else
                        return atom
                    end
                    pos = close + 1
                else
                    return atom
                end
                local lazy, possessive = false, false
                if peek() == 63 then
                    lazy = true
                    pos = pos + 1
                elseif peek() == 43 then
                    possessive = true
                    pos = pos + 1
                end
                if max >= 0 and max < min then rx_error("upper bound must be greater than lower bound", src) end
                atom = { "rep", atom, min, max, lazy }
                if possessive then atom = { "atomic", atom } end
            end
        end

        local function parse_seq(flags)
            local items = {}
            while true do
                skip_extended(flags)
                local c = peek()
                if c == nil or c == 124 or c == 41 then break end
                local node = parse_quant(flags)
                if node[1] ~= "empty" then items[#items + 1] = node end
            end
            if #items == 1 then return items[1] end
            return { "cat", items }
        end

        parse_alt = function(flags)
            local alts = { parse_seq(flags) }
            while peek() == 124 do
                pos = pos + 1
                alts[#alts + 1] = parse_seq(flags)
            end
            if #alts == 1 then return alts[1] end
            return { "alt", alts }
        end

        local flags = { i = icase, m = multiline, x = extended }
        local tree = parse_alt(flags)
        if pos <= n then
            if peek() == 41 then rx_error("unmatched close parenthesis", src) end
            rx_error("invalid pattern", src)
        end
        return tree, ngroups, names, name_list
    end

    local CHAR, STR, ANY, ANYNL, SET, SPLIT, JMP, SAVE, BOL, EOL, BOS, EOS, EOSNL, WORDB, NWORDB =
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15
    local BACKREF, LOOK, ATOMIC, MARK, CHECK, MATCH, GPOS, STRI = 16, 17, 18, 19, 20, 21, 22, 23

    local function nullable(node)
        local k = node[1]
        if k == "char" or k == "str" or k == "any" or k == "set" then return false end
        if k == "cat" then
            for _, item in next, node[2] do if not nullable(item) then return false end end
            return true
        end
        if k == "alt" then
            for _, item in next, node[2] do if nullable(item) then return true end end
            return false
        end
        if k == "group" then return nullable(node[3]) end
        if k == "rep" then return node[3] == 0 or nullable(node[2]) end
        if k == "atomic" then return nullable(node[2]) end
        return true
    end

    local function fixed_length(node)
        local k = node[1]
        if k == "char" or k == "set" then return 1 end
        if k == "any" then return 1 end
        if k == "str" then return #node[2] end
        if k == "cat" then
            local total = 0
            for _, item in next, node[2] do
                local l = fixed_length(item)
                if not l then return nil end
                total = total + l
            end
            return total
        end
        if k == "alt" then
            local len = nil
            for _, item in next, node[2] do
                local l = fixed_length(item)
                if not l or (len and l ~= len) then return nil end
                len = l
            end
            return len
        end
        if k == "group" then return fixed_length(node[3]) end
        if k == "rep" and node[3] == node[4] then
            local l = fixed_length(node[2])
            return l and l * node[3]
        end
        if k == "bol" or k == "eol" or k == "bos" or k == "eos" or k == "eosnl" or k == "wordb" or k == "nwordb" or k == "look" or k == "empty" then
            return 0
        end
        return nil
    end

    local function compile(tree, ngroups, src, names)
        local nregs = 0
        local function new_prog() return { op = {}, a = {}, b = {}, n = 0 } end
        local emit_node

        local function emit(p, op, a, b)
            local k = p.n + 1
            p.n = k
            p.op[k], p.a[k], p.b[k] = op, a, b
            if k > 200000 then rx_error("regular expression is too big", src) end
            return k
        end

        emit_node = function(p, node)
            local k = node[1]
            if k == "char" then
                emit(p, CHAR, node[2])
            elseif k == "str" then
                if node[3] then emit(p, STRI, slower(node[2]), #node[2]) else emit(p, STR, node[2], #node[2]) end
            elseif k == "any" then
                emit(p, node[2] and ANYNL or ANY)
            elseif k == "set" then
                emit(p, SET, node[2], node[3])
            elseif k == "cat" then
                for _, item in next, node[2] do emit_node(p, item) end
            elseif k == "alt" then
                local alts = node[2]
                local jumps = {}
                for i = 1, #alts do
                    if i < #alts then
                        local split = emit(p, SPLIT, 0, 0)
                        p.a[split] = p.n + 1
                        emit_node(p, alts[i])
                        jumps[#jumps + 1] = emit(p, JMP, 0)
                        p.b[split] = p.n + 1
                    else
                        emit_node(p, alts[i])
                    end
                end
                for _, j in next, jumps do p.a[j] = p.n + 1 end
            elseif k == "group" then
                emit(p, SAVE, node[2] * 2 + 1)
                emit_node(p, node[3])
                emit(p, SAVE, node[2] * 2 + 2)
            elseif k == "rep" then
                local body, min, max, lazy = node[2], node[3], node[4], node[5]
                local total = max >= 0 and max or min
                if total > 1000 then rx_error("too big number for repeat range", src) end
                for _ = 1, min do emit_node(p, body) end
                local guard = nullable(body)
                if max < 0 then
                    local reg
                    if guard then
                        nregs = nregs + 1
                        reg = nregs
                    end
                    local top = emit(p, SPLIT, 0, 0)
                    local start = p.n + 1
                    if guard then emit(p, MARK, reg) end
                    emit_node(p, body)
                    if guard then emit(p, CHECK, reg) end
                    emit(p, JMP, top)
                    local after = p.n + 1
                    if lazy then
                        p.a[top], p.b[top] = after, start
                    else
                        p.a[top], p.b[top] = start, after
                    end
                else
                    local splits = {}
                    for _ = min + 1, max do
                        local s = emit(p, SPLIT, 0, 0)
                        splits[#splits + 1] = s
                        local start = p.n + 1
                        emit_node(p, body)
                        if lazy then p.b[s] = start else p.a[s] = start end
                    end
                    local after = p.n + 1
                    for _, s in next, splits do
                        if lazy then p.a[s] = after else p.b[s] = after end
                    end
                end
            elseif k == "bol" then
                emit(p, BOL)
            elseif k == "eol" then
                emit(p, EOL)
            elseif k == "bos" then
                emit(p, BOS)
            elseif k == "eos" then
                emit(p, EOS)
            elseif k == "eosnl" then
                emit(p, EOSNL)
            elseif k == "wordb" then
                emit(p, WORDB)
            elseif k == "nwordb" then
                emit(p, NWORDB)
            elseif k == "gpos" then
                emit(p, GPOS)
            elseif k == "backref" then
                if node[2] > ngroups then rx_error("invalid backref number/name", src) end
                emit(p, BACKREF, node[2], node[3])
            elseif k == "named_backref" then
                local list = names[node[2]]
                if not list then rx_error("undefined name <" .. node[2] .. "> reference", src) end
                emit(p, BACKREF, list[#list])
            elseif k == "look" then
                local sub = new_prog()
                emit_node(sub, node[4])
                emit(sub, MATCH)
                local len = nil
                if not node[2] then
                    len = fixed_length(node[4])
                end
                emit(p, LOOK, sub, { ahead = node[2], negate = node[3], len = len })
            elseif k == "atomic" then
                local sub = new_prog()
                emit_node(sub, node[2])
                emit(sub, MATCH)
                emit(p, ATOMIC, sub)
            elseif k == "empty" then
                return
            else
                rx_error("unsupported pattern", src)
            end
        end

        local prog = new_prog()
        emit_node(prog, tree)
        emit(prog, MATCH)
        prog.nregs = nregs
        return prog
    end

    local exec

    local function word_at(s, i, n)
        if i < 1 or i > n then return false end
        local c = sbyte(s, i)
        return is_word(c)
    end

    exec = function(prog, s, n, pos, caps, regs, gstart, icase_refs)
        local OP, A, B = prog.op, prog.a, prog.b
        local stack = {}
        local sp = 0
        local pc = 1
        while true do
            local op = OP[pc]
            local fail = false
            if op == CHAR then
                if sbyte(s, pos) == A[pc] then
                    pos = pos + 1
                    pc = pc + 1
                else
                    fail = true
                end
            elseif op == SET then
                local c = sbyte(s, pos)
                if c and A[pc][c] then
                    if B[pc] and c >= 0xC2 then
                        local len = R.utf8_len(s, pos, n)
                        pos = pos + (len or 1)
                    else
                        pos = pos + 1
                    end
                    pc = pc + 1
                else
                    fail = true
                end
            elseif op == SPLIT then
                stack[sp + 1], stack[sp + 2], stack[sp + 3] = 1, B[pc], pos
                sp = sp + 3
                pc = A[pc]
            elseif op == JMP then
                pc = A[pc]
            elseif op == STR then
                local len = B[pc]
                if ssub(s, pos, pos + len - 1) == A[pc] then
                    pos = pos + len
                    pc = pc + 1
                else
                    fail = true
                end
            elseif op == ANY or op == ANYNL then
                local c = sbyte(s, pos)
                if c == nil or (op == ANY and c == 10) then
                    fail = true
                else
                    if c >= 0xC2 then
                        local len = R.utf8_len(s, pos, n)
                        pos = pos + (len or 1)
                    else
                        pos = pos + 1
                    end
                    pc = pc + 1
                end
            elseif op == SAVE then
                local k = A[pc]
                stack[sp + 1], stack[sp + 2], stack[sp + 3] = 2, k, caps[k]
                sp = sp + 3
                caps[k] = pos
                pc = pc + 1
            elseif op == STRI then
                local len = B[pc]
                if slower(ssub(s, pos, pos + len - 1)) == A[pc] then
                    pos = pos + len
                    pc = pc + 1
                else
                    fail = true
                end
            elseif op == BOL then
                if pos == 1 or sbyte(s, pos - 1) == 10 then pc = pc + 1 else fail = true end
            elseif op == EOL then
                if pos > n or sbyte(s, pos) == 10 then pc = pc + 1 else fail = true end
            elseif op == BOS then
                if pos == 1 then pc = pc + 1 else fail = true end
            elseif op == EOS then
                if pos > n then pc = pc + 1 else fail = true end
            elseif op == EOSNL then
                if pos > n or (pos == n and sbyte(s, n) == 10) then pc = pc + 1 else fail = true end
            elseif op == WORDB or op == NWORDB then
                local at = word_at(s, pos - 1, n) ~= word_at(s, pos, n)
                if (op == WORDB) == at then pc = pc + 1 else fail = true end
            elseif op == GPOS then
                if pos == gstart then pc = pc + 1 else fail = true end
            elseif op == BACKREF then
                local k = A[pc]
                local a, b = caps[k * 2 + 1], caps[k * 2 + 2]
                if a == nil or b == nil then
                    fail = true
                else
                    local text = ssub(s, a, b - 1)
                    local len = b - a
                    local here = ssub(s, pos, pos + len - 1)
                    if here == text or (icase_refs and slower(here) == slower(text)) then
                        pos = pos + len
                        pc = pc + 1
                    else
                        fail = true
                    end
                end
            elseif op == MARK then
                local k = A[pc]
                stack[sp + 1], stack[sp + 2], stack[sp + 3] = 3, k, regs[k]
                sp = sp + 3
                regs[k] = pos
                pc = pc + 1
            elseif op == CHECK then
                if regs[A[pc]] == pos then fail = true else pc = pc + 1 end
            elseif op == LOOK then
                local sub, info = A[pc], B[pc]
                local matched
                if info.ahead then
                    matched = exec(sub, s, n, pos, caps, regs, gstart, icase_refs) ~= nil
                else
                    matched = false
                    if info.len then
                        local start = pos - info.len
                        if start >= 1 then
                            local e = exec(sub, s, n, start, caps, regs, gstart, icase_refs)
                            matched = e == pos
                        end
                    else
                        for start = pos, 1, -1 do
                            local e = exec(sub, s, n, start, caps, regs, gstart, icase_refs)
                            if e == pos then
                                matched = true
                                break
                            end
                        end
                    end
                end
                if matched ~= info.negate then pc = pc + 1 else fail = true end
            elseif op == ATOMIC then
                local e = exec(A[pc], s, n, pos, caps, regs, gstart, icase_refs)
                if e then
                    pos = e
                    pc = pc + 1
                else
                    fail = true
                end
            elseif op == MATCH then
                return pos
            end
            if fail then
                while true do
                    if sp == 0 then return nil end
                    local kind, x, y = stack[sp - 2], stack[sp - 1], stack[sp]
                    sp = sp - 3
                    if kind == 1 then
                        pc, pos = x, y
                        break
                    elseif kind == 2 then
                        caps[x] = y
                    else
                        regs[x] = y
                    end
                end
            end
        end
    end

    local cache = setmetatable({}, { __mode = "v" })

    local function compile_rx(src, opts)
        local key = opts .. "/" .. src
        local rx = cache[key]
        if rx then return rx end
        local icase = sfind(opts, "i", 1, true) ~= nil
        local multiline = sfind(opts, "m", 1, true) ~= nil
        local extended = sfind(opts, "x", 1, true) ~= nil
        local tree, ngroups, names, name_list = parse(src, icase, multiline, extended)
        local prog = compile(tree, ngroups, src, names)
        local first = nil
        local node = tree
        while node[1] == "cat" do node = node[2][1] end
        if node[1] == "group" then
            local inner = node[3]
            while inner[1] == "cat" do inner = inner[2][1] end
            node = inner
        end
        if node[1] == "char" then first = schar(node[2]) elseif node[1] == "str" and not node[3] then first = ssub(node[2], 1, 1) end
        local anchored = node[1] == "bos"
        rx = { src = src, opts = opts, prog = prog, ngroups = ngroups, names = names, name_list = name_list,
            icase = icase, first = first, anchored = anchored,
        }
        cache[key] = rx
        return rx
    end
    R.compile_rx = compile_rx

    local function match_at(rx, s, pos, gstart)
        local caps = {}
        local regs = {}
        local e = exec(rx.prog, s, #s, pos, caps, regs, gstart or pos, rx.icase)
        if not e then return nil end
        caps[1], caps[2] = pos, e
        return { caps = caps, start = pos, stop = e, subject = s, rx = rx }
    end

    local function search(rx, s, init)
        local n = #s
        local pos = init
        if rx.anchored then
            if pos ~= 1 then return nil end
            return match_at(rx, s, 1, init)
        end
        local first = rx.first
        while pos <= n + 1 do
            if first then
                local p = sfind(s, first, pos, true)
                if not p then return nil end
                pos = p
            end
            local m = match_at(rx, s, pos, init)
            if m then return m end
            pos = pos + 1
        end
        return nil
    end

    local function rx_of(x) return x["#rx"] end

    function R.is_regexp(x)
        if type(x) ~= "table" then return false end
        local mt = getmetatable(x)
        return mt == RegexpMT or (mt ~= nil and mt.class ~= nil and R.is_a(x, Regexp))
    end
    local is_regexp = R.is_regexp

    function R.rx_search(x, s, init) return search(rx_of(x), s, init) end
    function R.rx_match_at(x, s, pos) return match_at(rx_of(x), s, pos, pos) end

    local function new_regexp(src, opts)
        local rx = compile_rx(src, opts)
        return setmetatable({ ["#rx"] = rx }, RegexpMT)
    end
    R.new_regexp = new_regexp

    function R.rxc(store, index, src, opts)
        local re = R.freeze(new_regexp(src, opts))
        store[index] = re
        return re
    end

    local dyn_cache = setmetatable({}, { __mode = "v" })
    function R.regex(src, opts)
        local key = opts .. "/" .. src
        local re = dyn_cache[key]
        if re then return re end
        re = R.freeze(new_regexp(src, opts))
        dyn_cache[key] = re
        return re
    end

    local last_match = nil

    local function make_md(m)
        return setmetatable({ ["#m"] = nil, ["#md"] = m }, R.instance_mt(MatchData))
    end

    function R.set_last_match(m)
        if m == nil then
            last_match = nil
        else
            last_match = make_md(m)
        end
        return last_match
    end

    R.gspecial["$~"] = { get = function() return last_match end, set = function(v) last_match = v end }
    R.gspecial["$&"] = { get = function() return last_match and R.match_group(last_match["#md"], 0) end }

    local function group_bounds(m, k)
        local a, b = m.caps[k * 2 + 1], m.caps[k * 2 + 2]
        if a == nil or b == nil then return nil end
        return a, b
    end

    local function group_index(m, k)
        if type(k) == "number" then return k end
        if R.is_float(k) then return R.to_int(k) end
        local name = R.sym_name(k)
        local list = m.rx.names[name]
        if not list then R.raise(R.IndexError, "undefined group name reference: " .. name) end
        for i = #list, 1, -1 do
            if group_bounds(m, list[i]) then return list[i] end
        end
        return list[#list]
    end

    function R.match_group(m, k)
        local idx = group_index(m, k)
        if idx < 0 then idx = idx + m.rx.ngroups + 1 end
        if idx < 0 or idx > m.rx.ngroups then return nil end
        local a, b = group_bounds(m, idx)
        if not a then return nil end
        return str(ssub(m.subject, a, b - 1))
    end

    function R.nth(k)
        if not last_match then return nil end
        local m = last_match["#md"]
        if k > m.rx.ngroups then return nil end
        return R.match_group(m, k)
    end

    function R.backref(kind)
        if not last_match then return nil end
        local m = last_match["#md"]
        if kind == "&" then return R.match_group(m, 0) end
        if kind == "`" then return str(ssub(m.subject, 1, m.start - 1)) end
        if kind == "'" then return str(ssub(m.subject, m.stop)) end
        if kind == "+" then
            for k = m.rx.ngroups, 1, -1 do
                local g = R.match_group(m, k)
                if g then return g end
            end
            return nil
        end
        return nil
    end

    local function md(self) return self["#md"] end

    defm(MatchData, "[]", function(self, _, n, k, len)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local m = md(self)
        if n == 2 or R.is_range(k) then
            local list = MatchData["#m"].to_a(self)
            return R.send(list, "[]", k, len)
        end
        return R.match_group(m, k)
    end)
    defm(MatchData, "to_a", function(self)
        local m = md(self)
        local out = {}
        for k = 0, m.rx.ngroups do out[k + 1] = R.match_group(m, k) end
        return arr(out, m.rx.ngroups + 1)
    end)
    defm(MatchData, "captures", function(self)
        local m = md(self)
        local out = {}
        for k = 1, m.rx.ngroups do out[k] = R.match_group(m, k) end
        return arr(out, m.rx.ngroups)
    end)
    defm(MatchData, "named_captures", function(self)
        local m = md(self)
        local h = R.hash_new()
        for _, name in next, m.rx.name_list do
            if R.hash_get_none(h, R.str(name)) == R.NONE then R.hash_set(h, str(name), R.match_group(m, name)) end
        end
        return h
    end)
    defm(MatchData, "names", function(self)
        local out = {}
        local seen = {}
        for _, name in next, md(self).rx.name_list do
            if not seen[name] then
                seen[name] = true
                out[#out + 1] = str(name)
            end
        end
        return arr(out, #out)
    end)
    defm(MatchData, "pre_match", function(self)
        local m = md(self)
        return str(ssub(m.subject, 1, m.start - 1))
    end)
    defm(MatchData, "post_match", function(self)
        local m = md(self)
        return str(ssub(m.subject, m.stop))
    end)
    defm(MatchData, "begin", function(self, _, n, k)
        if n ~= 1 then n = argn(n, 1, 1) end
        local m = md(self)
        local a = group_bounds(m, group_index(m, k))
        return a and a - 1 or nil
    end)
    defm(MatchData, "end", function(self, _, n, k)
        if n ~= 1 then n = argn(n, 1, 1) end
        local m = md(self)
        local _, b = group_bounds(m, group_index(m, k))
        return b and b - 1 or nil
    end)
    defm(MatchData, "offset", function(self, _, n, k)
        if n ~= 1 then n = argn(n, 1, 1) end
        local m = md(self)
        local a, b = group_bounds(m, group_index(m, k))
        return arr({ a and a - 1, b and b - 1 }, 2)
    end)
    defm(MatchData, "size", function(self) return md(self).rx.ngroups + 1 end)
    defm(MatchData, "length", function(self) return md(self).rx.ngroups + 1 end)
    defm(MatchData, "to_s", function(self) return R.match_group(md(self), 0) end)
    defm(MatchData, "string", function(self) return R.freeze(str(md(self).subject)) end)
    defm(MatchData, "regexp", function(self) return new_regexp(md(self).rx.src, md(self).rx.opts) end)
    defm(MatchData, "values_at", function(self, _, n, ...)
        local m = md(self)
        local out = {}
        for i = 1, n < 0 and -n or n do out[i] = R.match_group(m, (select(i, ...))) end
        return arr(out, n < 0 and -n or n)
    end)
    defm(MatchData, "deconstruct", MatchData["#m"].captures)
    defm(MatchData, "deconstruct_keys", function(self)
        local h = R.hash_new()
        local m = md(self)
        for _, name in next, m.rx.name_list do R.hash_set(h, name, R.match_group(m, name)) end
        return h
    end)
    defm(MatchData, "inspect", function(self)
        local m = md(self)
        local parts = { "#<MatchData " .. inspect(R.match_group(m, 0)) }
        local names_by_index = {}
        for name, list in next, m.rx.names do
            for _, k in next, list do names_by_index[k] = name end
        end
        for k = 1, m.rx.ngroups do
            local g = R.match_group(m, k)
            parts[#parts + 1] = (names_by_index[k] or tostring(k)) .. ":" .. (g and inspect(g) or "nil")
        end
        return str(tconcat(parts, " ") .. ">")
    end)
    defm(MatchData, "==", function(self, _, _, other)
        return type(other) == "table" and other["#md"] ~= nil and md(other).subject == md(self).subject and md(other).start == md(self).start
            and md(other).rx.src == md(self).rx.src
    end)

    local function opts_of(x)
        if x == nil or x == false then return "" end
        if x == true then return "i" end
        if type(x) == "number" then
            local o = ""
            if x % 2 == 1 then o = o .. "i" end
            if math.floor(x / 2) % 2 == 1 then o = o .. "x" end
            if math.floor(x / 4) % 2 == 1 then o = o .. "m" end
            return o
        end
        if R.is_string(x) then return sv(x) end
        return "i"
    end

    defs(Regexp, "new", function(_, _, n, src, opts)
        if n < 1 or n > 3 then n = argn(n, 1, 3) end
        if is_regexp(src) then return new_regexp(rx_of(src).src, rx_of(src).opts) end
        return new_regexp(s_of(src), opts_of(opts))
    end)
    defs(Regexp, "compile", R.metaclass(Regexp)["#m"].new)
    local function escape(s)
        return (s:gsub("[%.%*%?%+%^%$%|%(%)%[%]%{%}\\/%-]", "\\%0"):gsub("\n", "\\n"):gsub("\t", "\\t"):gsub("\r", "\\r"):gsub(" ", "\\ "))
    end
    R.rx_escape = escape
    defs(Regexp, "escape", function(_, _, n, s)
        if n ~= 1 then n = argn(n, 1, 1) end
        return str(escape(type(s) == "string" and s or s_of(s)))
    end)
    defs(Regexp, "quote", R.metaclass(Regexp)["#m"].escape)
    defs(Regexp, "union", function(_, _, n, ...)
        local items = { ... }
        local count = n < 0 and -n or n
        if count == 1 and R.is_array(items[1]) then
            local a = items[1]
            items = {}
            for i = 1, a.n do items[i] = a[i] end
            count = a.n
        end
        local parts = {}
        for i = 1, count do
            local x = items[i]
            if is_regexp(x) then
                parts[i] = R.regexp_to_s(rx_of(x))
            else
                parts[i] = escape(type(x) == "string" and x or s_of(x))
            end
        end
        if count == 0 then return new_regexp("(?!)", "") end
        return new_regexp(tconcat(parts, "|"), "")
    end)
    defs(Regexp, "last_match", function(_, _, n, k)
        if n < 0 or n > 1 then n = argn(n, 0, 1) end
        if n == 1 and last_match then return R.match_group(last_match["#md"], k) end
        return last_match
    end)

    function R.regexp_to_s(rx)
        local on, off = "", ""
        for _, f in next, { "m", "i", "x" } do
            if sfind(rx.opts, f, 1, true) then on = on .. f else off = off .. f end
        end
        return "(?" .. on .. (off ~= "" and "-" .. off or "") .. ":" .. rx.src .. ")"
    end

    defm(Regexp, "source", function(self) return str(rx_of(self).src) end)
    defm(Regexp, "to_s", function(self) return str(R.regexp_to_s(rx_of(self))) end)
    defm(Regexp, "inspect", function(self)
        local rx = rx_of(self)
        local flags = ""
        for _, f in next, { "m", "i", "x" } do if sfind(rx.opts, f, 1, true) then flags = flags .. f end end
        return str("/" .. rx.src:gsub("/", "\\/") .. "/" .. flags)
    end)
    defm(Regexp, "options", function(self)
        local o = rx_of(self).opts
        local v = 0
        if sfind(o, "i", 1, true) then v = v + 1 end
        if sfind(o, "x", 1, true) then v = v + 2 end
        if sfind(o, "m", 1, true) then v = v + 4 end
        return v
    end)
    defm(Regexp, "casefold?", function(self) return rx_of(self).icase end)
    defm(Regexp, "names", function(self)
        local out = {}
        local seen = {}
        for _, name in next, rx_of(self).name_list do
            if not seen[name] then
                seen[name] = true
                out[#out + 1] = str(name)
            end
        end
        return arr(out, #out)
    end)
    defm(Regexp, "==", function(self, _, _, other)
        return is_regexp(other) and rx_of(other).src == rx_of(self).src and rx_of(other).opts == rx_of(self).opts
    end)
    defm(Regexp, "eql?", Regexp["#m"]["=="])
    defm(Regexp, "hash", function(self) return R.hash_of(str(rx_of(self).src)) end)
    defm(Regexp, "freeze", function(self) return R.freeze(self) end)

    local function subject_of(x)
        if x == nil then return nil end
        if type(x) == "string" then return x end
        return sv(R.to_str(x))
    end

    defm(Regexp, "match", function(self, blk, n, s, start)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local subject = subject_of(s)
        if subject == nil then
            last_match = nil
            return nil
        end
        local init = 1
        if n == 2 then
            init = R.to_int(start)
            if init < 0 then init = init + #subject end
            init = init + 1
        end
        local m = search(rx_of(self), subject, init)
        local result = R.set_last_match(m)
        if result and blk then return blk(nil, nil, 1, result) end
        return result
    end)
    defm(Regexp, "match?", function(self, _, n, s, start)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local subject = subject_of(s)
        if subject == nil then return false end
        local init = n == 2 and R.to_int(start) + 1 or 1
        return search(rx_of(self), subject, init) ~= nil
    end)
    defm(Regexp, "=~", function(self, _, n, s)
        if n ~= 1 then n = argn(n, 1, 1) end
        local subject = subject_of(s)
        if subject == nil then
            last_match = nil
            return nil
        end
        local m = search(rx_of(self), subject, 1)
        R.set_last_match(m)
        return m and m.start - 1 or nil
    end)
    defm(Regexp, "===", function(self, _, _, s)
        if not (type(s) == "string" or R.is_string(s)) then return false end
        local m = search(rx_of(self), subject_of(s), 1)
        R.set_last_match(m)
        return m ~= nil
    end)
    defm(Regexp, "~", function(self)
        local line = R.G["$_"]
        if line == nil then return nil end
        return Regexp["#m"]["=~"](self, nil, 1, line)
    end)

    function R.match_op(a, b)
        if is_regexp(a) then return Regexp["#m"]["=~"](a, nil, 1, b) end
        if R.is_string(a) and is_regexp(b) then return Regexp["#m"]["=~"](b, nil, 1, a) end
        if R.is_string(a) and R.is_string(b) then R.raise(R.TypeError, "wrong argument type String (expected Regexp)") end
        if a == nil then return nil end
        return R.send1(a, "=~", b)
    end

    local function find_pattern(pat, s, init)
        if is_regexp(pat) then return search(rx_of(pat), s, init) end
        local a, b = sfind(s, pat, init, true)
        if not a then return nil end
        return { caps = { a, b + 1 }, start = a, stop = b + 1, subject = s, rx = { ngroups = 0, names = {}, name_list = {} } }
    end
    R.find_pattern = find_pattern

    local function pattern_arg(x)
        if is_regexp(x) then return x end
        return s_of(x)
    end

    local function expand_replacement(rep, m)
        if not sfind(rep, "\\", 1, true) then return rep end
        local out = {}
        local i, n = 1, #rep
        while i <= n do
            local c = ssub(rep, i, i)
            if c == "\\" and i < n then
                local d = ssub(rep, i + 1, i + 1)
                if d:match("%d") then
                    out[#out + 1] = sv(R.match_group(m, tonumber(d)) or str(""))
                    i = i + 2
                elseif d == "&" then
                    out[#out + 1] = ssub(m.subject, m.start, m.stop - 1)
                    i = i + 2
                elseif d == "`" then
                    out[#out + 1] = ssub(m.subject, 1, m.start - 1)
                    i = i + 2
                elseif d == "'" then
                    out[#out + 1] = ssub(m.subject, m.stop)
                    i = i + 2
                elseif d == "\\" then
                    out[#out + 1] = "\\"
                    i = i + 2
                elseif d == "k" and ssub(rep, i + 2, i + 2) == "<" then
                    local close = sfind(rep, ">", i + 3, true)
                    if close then
                        local name = ssub(rep, i + 3, close - 1)
                        local g = R.match_group(m, tonumber(name) or name)
                        out[#out + 1] = g and sv(g) or ""
                        i = close + 1
                    else
                        out[#out + 1] = "\\k"
                        i = i + 2
                    end
                else
                    out[#out + 1] = "\\" .. d
                    i = i + 2
                end
            else
                out[#out + 1] = c
                i = i + 1
            end
        end
        return tconcat(out)
    end

    local function substitute(s, pat, rep, blk, global)
        local out = {}
        local pos = 1
        local n = #s
        local count = 0
        local hash = rep ~= nil and R.is_hash(rep) and rep or nil
        local rep_s = (rep ~= nil and not hash) and s_of(rep) or nil
        while pos <= n + 1 do
            local m = find_pattern(pat, s, pos)
            if not m then break end
            count = count + 1
            out[#out + 1] = ssub(s, pos, m.start - 1)
            local matched = ssub(s, m.start, m.stop - 1)
            local replacement
            if hash then
                replacement = R.tos(R.hash_get(hash, str(matched)))
            elseif rep_s then
                replacement = expand_replacement(rep_s, m)
            else
                if is_regexp(pat) then R.set_last_match(m) end
                replacement = R.tos(blk(nil, nil, 1, str(matched)))
            end
            out[#out + 1] = replacement
            if m.stop == m.start then
                if m.start <= n then out[#out + 1] = ssub(s, m.start, m.start) end
                pos = m.start + 1
            else
                pos = m.stop
            end
            if not global then break end
        end
        if count == 0 then return nil end
        if pos <= n then out[#out + 1] = ssub(s, pos) end
        return tconcat(out)
    end

    local function sub_method(global, bang)
        return function(self, blk, n, pat, rep)
            if n < 1 or n > 2 then n = argn(n, 1, 2) end
            if n == 1 and blk == nil then
                if global then return R.enum_for(self, global and "gsub" or "sub", 1, pat) end
                R.raise(R.ArgumentError, "wrong number of arguments (given 1, expected 2)")
            end
            local s = sv(self)
            local result = substitute(s, pattern_arg(pat), n == 2 and rep or nil, blk, global)
            if bang then
                if result == nil then return nil end
                R.str_set(self, result)
                return self
            end
            return str(result or s)
        end
    end
    defm(String, "sub", sub_method(false, false))
    defm(String, "gsub", sub_method(true, false))
    defm(String, "sub!", sub_method(false, true))
    defm(String, "gsub!", sub_method(true, true))

    defm(String, "scan", function(self, blk, n, pat)
        if n ~= 1 then n = argn(n, 1, 1) end
        local s = sv(self)
        local p = pattern_arg(pat)
        local out = {}
        local pos = 1
        local len = #s
        while pos <= len + 1 do
            local m = find_pattern(p, s, pos)
            if not m then break end
            local item
            if m.rx.ngroups > 0 then
                local groups = {}
                for k = 1, m.rx.ngroups do groups[k] = R.match_group(m, k) end
                item = arr(groups, m.rx.ngroups)
            else
                item = str(ssub(s, m.start, m.stop - 1))
            end
            if is_regexp(p) then R.set_last_match(m) end
            if blk then
                if m.rx.ngroups > 0 then blk(nil, nil, 1, item) else blk(nil, nil, 1, item) end
            else
                out[#out + 1] = item
            end
            if m.stop == m.start then pos = m.start + 1 else pos = m.stop end
        end
        if blk then return self end
        return arr(out, #out)
    end)
    defm(String, "=~", function(self, _, n, pat)
        if n ~= 1 then n = argn(n, 1, 1) end
        if R.is_string(pat) then R.raise(R.TypeError, "wrong argument type String (expected Regexp)") end
        if is_regexp(pat) then return Regexp["#m"]["=~"](pat, nil, 1, self) end
        return R.send1(pat, "=~", self)
    end)
    defm(String, "match", function(self, blk, n, pat, start)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        local re = is_regexp(pat) and pat or new_regexp(escape(s_of(pat)), "")
        if n == 2 then return Regexp["#m"].match(re, blk, 2, self, start) end
        return Regexp["#m"].match(re, blk, 1, self)
    end)
    defm(String, "match?", function(self, _, n, pat, start)
        if n < 1 or n > 2 then n = argn(n, 1, 2) end
        if not is_regexp(pat) then
            return sfind(sv(self), s_of(pat), n == 2 and R.to_int(start) + 1 or 1, true) ~= nil
        end
        if n == 2 then return Regexp["#m"]["match?"](pat, nil, 2, self, start) end
        return Regexp["#m"]["match?"](pat, nil, 1, self)
    end)

    function R.rx_split(pat, s, limit)
        local out = {}
        local pos = 1
        local n = #s
        if n == 0 then return out end
        local search_from = 1
        local done = false
        while not done do
            repeat
            if limit > 0 and #out == limit - 1 then
                done = true
                break
            end
            local m = search(rx_of(pat), s, search_from)
            if not m then
                done = true
                break
            end
            if m.stop == m.start then
                if m.start > n then
                    done = true
                    break
                end
                if m.start == 1 then
                    search_from = 2
                    break
                end
                out[#out + 1] = ssub(s, pos, m.start - 1)
                pos = m.start
                search_from = m.start + 1
            else
                out[#out + 1] = ssub(s, pos, m.start - 1)
                pos = m.stop
                search_from = m.stop
            end
            for k = 1, m.rx.ngroups do
                local g = R.match_group(m, k)
                if g then out[#out + 1] = sv(g) end
            end
            until true
        end
        out[#out + 1] = ssub(s, pos)
        return out
    end

    R.srep, R.supper, R.sfmt = srep, supper, sfmt
end
