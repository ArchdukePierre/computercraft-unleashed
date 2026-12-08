-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The regular expression engine behind Python's re module: a parser for
Python's pattern syntax and a backtracking matcher with an explicit stack
(no Lua recursion per character, so long subjects do not overflow).

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    local breathe = py.breathe
    local Exc, throw = py.Exc, py.throw
    local def, builtin = py.def, py.builtin
    local None = py.None
    local type, select, setmetatable, getmetatable, tostring = type, select, setmetatable, getmetatable, tostring
    local sbyte, ssub, schar, sfind, sformat = string.byte, string.sub, string.char, string.find, string.format
    local tconcat = table.concat
    local list_of, tuple_of = py.list_of, py.tuple_of
    local intval = py.intval

    local FLAG_TEMPLATE, FLAG_IGNORECASE, FLAG_LOCALE, FLAG_MULTILINE = 1, 2, 4, 8
    local FLAG_DOTALL, FLAG_UNICODE, FLAG_VERBOSE, FLAG_DEBUG, FLAG_ASCII = 16, 32, 64, 128, 256
    local function has(flags, f) return flags % (f * 2) >= f end

    local error_class = nil
    local function rerror(msg, pattern, pos)
        if error_class then
            if pattern == nil then error(error_class(msg), 0) end
            error(error_class(msg, pattern, pos), 0)
        end
        if pattern == nil then throw(Exc.ValueError, "%s", msg) end
        throw(Exc.ValueError, "%s at position %d", msg, pos)
    end

    local LOWER, UPPER = {}, {}
    for c = 0, 255 do LOWER[c], UPPER[c] = c, c end
    for c = 65, 90 do LOWER[c], UPPER[c + 32] = c + 32, c end
    for c = 0xC0, 0xDE do
        if c ~= 0xD7 then LOWER[c], UPPER[c + 32] = c + 32, c end
    end
    local function is_word(c, ascii)
        if (c >= 48 and c <= 57) or (c >= 65 and c <= 90) or (c >= 97 and c <= 122) or c == 95 then return true end
        if ascii or c < 0xAA then return false end
        return c == 0xAA or c == 0xB2 or c == 0xB3 or c == 0xB5 or c == 0xB9 or c == 0xBA or (c >= 0xBC and c <= 0xBE)
            or (c >= 0xC0 and c ~= 0xD7 and c ~= 0xF7)
    end
    local function is_digit(c) return c >= 48 and c <= 57 end
    local function is_space(c, ascii)
        if c == 32 or (c >= 9 and c <= 13) then return true end
        if ascii then return false end
        return (c >= 0x1C and c <= 0x1F) or c == 0x85 or c == 0xA0
    end

    local function class_set(kind, ascii)
        local set = {}
        for c = 0, 255 do
            local v
            if kind == "d" or kind == "D" then v = is_digit(c)
            elseif kind == "w" or kind == "W" then v = is_word(c, ascii)
            else v = is_space(c, ascii) end
            if kind == "D" or kind == "W" or kind == "S" then v = not v end
            if v then set[c] = true end
        end
        return set
    end

    local SPECIAL_ESC = {
        a = 7, b = 8, f = 12, n = 10, r = 13, t = 9, v = 11, ["\\"] = 92,
    }

    local Parser = {}
    Parser.__index = Parser

    local function new_parser(pattern, flags)
        return setmetatable({
            s = pattern, i = 1, n = #pattern, flags = flags, ngroups = 0, names = {}, opened = {},
            globalflags = 0, closed = {}, groupnames = {},
        }, Parser)
    end

    function Parser:peek(k) return ssub(self.s, self.i + (k or 0), self.i + (k or 0)) end
    function Parser:eof() return self.i > self.n end
    function Parser:pos() return self.i - 1 end
    function Parser:err(msg, pos) rerror(msg, self.s, pos or self:pos()) end

    function Parser:skip_verbose(flags)
        if not has(flags, FLAG_VERBOSE) then return end
        while self.i <= self.n do
            local c = self:peek()
            if c == " " or c == "\t" or c == "\n" or c == "\r" or c == "\v" or c == "\f" then
                self.i = self.i + 1
            elseif c == "#" then
                while self.i <= self.n and self:peek() ~= "\n" do self.i = self.i + 1 end
            else
                break
            end
        end
    end

    function Parser:escape(flags, inclass)
        local start = self:pos()
        self.i = self.i + 1
        if self:eof() then self:err("bad escape (end of pattern)", start) end
        local c = self:peek()
        self.i = self.i + 1
        local ascii = has(flags, FLAG_ASCII)
        if c == "d" or c == "D" or c == "w" or c == "W" or c == "s" or c == "S" then return nil, class_set(c, ascii) end
        if c == "x" then
            local hex = ssub(self.s, self.i, self.i + 1)
            if not hex:match("^%x%x$") then self:err("incomplete escape \\x" .. hex:match("^%x*"), start) end
            self.i = self.i + 2
            return tonumber(hex, 16)
        end
        if c == "u" or c == "U" then
            local n = c == "u" and 4 or 8
            local hex = ssub(self.s, self.i, self.i + n - 1)
            if #hex < n or not hex:match("^%x+$") then self:err("incomplete escape \\" .. c .. hex:match("^%x*"), start) end
            self.i = self.i + n
            local v = tonumber(hex, 16)
            if v > 255 then return 0xFFFD end
            return v
        end
        if c == "0" then
            local digits = ssub(self.s, self.i, self.i + 1):match("^[0-7]*")
            self.i = self.i + #digits
            return tonumber("0" .. digits, 8)
        end
        if c:match("%d") then
            if not inclass then
                local three = ssub(self.s, self.i - 1, self.i + 1)
                if three:match("^[0-7][0-7][0-7]$") then
                    self.i = self.i + 2
                    local v = tonumber(three, 8)
                    if v > 255 then self:err("octal escape value \\" .. three .. " outside of range 0-0o377", start) end
                    return v
                end
                local num = c
                if self:peek():match("%d") then
                    num = num .. self:peek()
                    self.i = self.i + 1
                end
                local g = tonumber(num)
                if g > self.ngroups or not self.closed[g] then
                    if g > self.ngroups then self:err("invalid group reference " .. g, start + 1) end
                    self:err("cannot refer to an open group", start)
                end
                return nil, nil, { t = "backref", idx = g, ci = has(flags, FLAG_IGNORECASE) }
            end
            local digits = (c .. ssub(self.s, self.i, self.i + 1)):match("^[0-7]+")
            if digits and #digits >= 1 and c:match("[0-7]") then
                self.i = self.i - 1 + #digits
                local v = tonumber(digits, 8)
                if v > 255 then self:err("octal escape value \\" .. digits .. " outside of range 0-0o377", start) end
                return v
            end
            self:err("bad escape \\" .. c, start)
        end
        if not inclass then
            if c == "A" then return nil, nil, { t = "bos" } end
            if c == "Z" then return nil, nil, { t = "eos" } end
            if c == "b" then return nil, nil, { t = "wordb", ascii = ascii } end
            if c == "B" then return nil, nil, { t = "nwordb", ascii = ascii } end
        elseif c == "b" then
            return 8
        end
        local special = SPECIAL_ESC[c]
        if special then return special end
        if c:match("%a") then self:err("bad escape \\" .. c, start) end
        return sbyte(c)
    end

    local function add_char(set, c, ci)
        set[c] = true
        if ci then
            set[LOWER[c]] = true
            set[UPPER[c]] = true
        end
    end

    function Parser:parse_class(flags)
        local start = self:pos()
        self.i = self.i + 1
        local set = {}
        local neg = false
        local ci = has(flags, FLAG_IGNORECASE)
        if self:peek() == "^" then
            neg = true
            self.i = self.i + 1
        end
        local first = true
        while true do
            if self:eof() then self:err("unterminated character set", start) end
            local c = self:peek()
            if c == "]" and not first then
                self.i = self.i + 1
                break
            end
            first = false
            local lo, loset
            local itemstart = self:pos()
            if c == "\\" then
                lo, loset = self:escape(flags, true)
            else
                lo = sbyte(c)
                self.i = self.i + 1
            end
            if loset then
                for k in pairs(loset) do set[k] = true end
            elseif self:peek() == "-" and self:peek(1) ~= "]" and self.i + 1 <= self.n then
                self.i = self.i + 1
                local hi, hiset
                if self:peek() == "\\" then
                    hi, hiset = self:escape(flags, true)
                else
                    hi = sbyte(self:peek())
                    self.i = self.i + 1
                end
                if hiset then
                    self:err("bad character range " .. ssub(self.s, itemstart + 1, self.i - 1), itemstart)
                end
                if hi < lo then
                    self:err("bad character range " .. ssub(self.s, itemstart + 1, self.i - 1), itemstart)
                end
                for k = lo, hi do add_char(set, k, ci) end
            else
                add_char(set, lo, ci)
            end
        end
        if neg then
            local inv = {}
            for k = 0, 255 do if not set[k] then inv[k] = true end end
            set = inv
        end
        return { t = "set", set = set }
    end

    function Parser:parse_flags_group(flags, start)
        local add, sub = 0, 0
        local map = {
            i = FLAG_IGNORECASE, L = FLAG_LOCALE, m = FLAG_MULTILINE, s = FLAG_DOTALL, u = FLAG_UNICODE,
            x = FLAG_VERBOSE, a = FLAG_ASCII,
        }
        local negating = false
        while true do
            local c = self:peek()
            if c == "" then self:err("missing -, : or )", self:pos()) end
            if map[c] then
                if negating then
                    if c == "u" or c == "a" or c == "L" then self:err("bad inline flags: cannot turn off flags 'a', 'u' and 'L'", self:pos()) end
                    if sub % (map[c] * 2) < map[c] then sub = sub + map[c] end
                elseif add % (map[c] * 2) < map[c] then
                    add = add + map[c]
                end
                self.i = self.i + 1
            elseif c == "-" then
                if negating then self:err("bad inline flags: flag turned on and off", self:pos()) end
                negating = true
                self.i = self.i + 1
                if not map[self:peek()] then
                    self:err("missing flag", self:pos())
                end
            elseif c == ")" then
                if negating then self:err("missing :", self:pos()) end
                self.i = self.i + 1
                return add, nil
            elseif c == ":" then
                self.i = self.i + 1
                local f = flags
                for _, bit in pairs(map) do
                    if add % (bit * 2) >= bit and f % (bit * 2) < bit then f = f + bit end
                    if sub % (bit * 2) >= bit and f % (bit * 2) >= bit then f = f - bit end
                end
                return nil, f
            else
                if c:match("%a") then self:err("unknown flag", self:pos()) end
                self:err("missing -, : or )", self:pos())
            end
        end
    end

    function Parser:parse_alt(flags, depth)
        local items = { self:parse_seq(flags, depth) }
        while self:peek() == "|" do
            self.i = self.i + 1
            items[#items + 1] = self:parse_seq(flags, depth)
        end
        if #items == 1 then return items[1] end
        return { t = "alt", items = items }
    end

    function Parser:parse_seq(flags, depth)
        local items = {}
        while true do
            self:skip_verbose(flags)
            if self:eof() then break end
            local c = self:peek()
            if c == "|" then break end
            if c == ")" then
                if depth == 0 then self:err("unbalanced parenthesis") end
                break
            end
            local atomstart = self:pos()
            local node
            if c == "(" then
                node = self:parse_group(flags, depth)
            elseif c == "[" then
                node = self:parse_class(flags)
            elseif c == "." then
                self.i = self.i + 1
                node = { t = "any", dotall = has(flags, FLAG_DOTALL) }
            elseif c == "^" then
                self.i = self.i + 1
                node = { t = "bol", multi = has(flags, FLAG_MULTILINE) }
            elseif c == "$" then
                self.i = self.i + 1
                node = { t = "eol", multi = has(flags, FLAG_MULTILINE) }
            elseif c == "\\" then
                local b, set, special = self:escape(flags, false)
                if special then
                    node = special
                elseif set then
                    node = { t = "set", set = set }
                else
                    node = { t = "char", c = b, ci = has(flags, FLAG_IGNORECASE) }
                end
            elseif c == "*" or c == "+" or c == "?" then
                self:err("nothing to repeat")
            elseif c == "{" and self:repeat_ahead() then
                self:err("nothing to repeat")
            else
                self.i = self.i + 1
                node = { t = "char", c = sbyte(c), ci = has(flags, FLAG_IGNORECASE) }
            end
            self:skip_verbose(flags)
            local q = self:peek()
            if node.t ~= "flags" and (q == "*" or q == "+" or q == "?" or (q == "{" and self:repeat_ahead())) then
                local qstart = self:pos()
                local min, max
                if q == "*" then min, max = 0, -1 self.i = self.i + 1
                elseif q == "+" then min, max = 1, -1 self.i = self.i + 1
                elseif q == "?" then min, max = 0, 1 self.i = self.i + 1
                else min, max = self:parse_repeat() end
                if node.t == "bos" or node.t == "eos" or node.t == "bol" or node.t == "eol" or node.t == "wordb"
                    or node.t == "nwordb" or node.t == "look" then
                    if node.t ~= "look" then self:err("nothing to repeat", atomstart) end
                end
                local greedy = true
                if self:peek() == "?" then
                    greedy = false
                    self.i = self.i + 1
                end
                self:skip_verbose(flags)
                local nq = self:peek()
                if nq == "*" or nq == "+" or nq == "?" or (nq == "{" and self:repeat_ahead()) then
                    self:err("multiple repeat", self:pos())
                end
                if max ~= -1 and max < min then self:err("min repeat greater than max repeat", qstart + 1) end
                node = { t = "rep", body = node, min = min, max = max, greedy = greedy }
            end
            if node.t ~= "flags" then items[#items + 1] = node end
        end
        if #items == 1 then return items[1] end
        if #items == 0 then return { t = "empty" } end
        return { t = "cat", items = items }
    end

    function Parser:repeat_ahead()
        local rest = ssub(self.s, self.i)
        return rest:match("^{%d*,?%d*}") ~= nil and ssub(rest, 1, 2) ~= "{}"
    end

    function Parser:parse_repeat()
        local body = ssub(self.s, self.i):match("^{([%d,]*)}")
        local qstart = self:pos()
        self.i = self.i + #body + 2
        local a, b = body:match("^(%d*),(%d*)$")
        local min, max
        if a then
            min = a == "" and 0 or tonumber(a)
            max = b == "" and -1 or tonumber(b)
        else
            min = tonumber(body)
            max = min
        end
        if min >= 4294967295 or (max ~= -1 and max >= 4294967295) then self:err("the repetition number is too large", qstart + 1) end
        return min, max
    end

    function Parser:group_name(term)
        local start = self:pos()
        local j = sfind(self.s, term, self.i, true)
        if not j then self:err("missing " .. term .. ", unterminated name", start) end
        local name = ssub(self.s, self.i, j - 1)
        if name == "" then self:err("missing group name", start) end
        self.i = j + 1
        return name, start
    end

    function Parser:parse_group(flags, depth)
        local start = self:pos()
        self.i = self.i + 1
        local idx, name
        local kind = "capture"
        local look = nil
        local subflags = flags
        if self:peek() == "?" then
            self.i = self.i + 1
            local c = self:peek()
            if c == ":" then
                kind = "plain"
                self.i = self.i + 1
            elseif c == "P" then
                self.i = self.i + 1
                local d = self:peek()
                if d == "<" then
                    self.i = self.i + 1
                    local nstart
                    name, nstart = self:group_name(">")
                    if not name:match("^[%a_][%w_]*$") then
                        self:err("bad character in group name '" .. name .. "'", nstart)
                    end
                elseif d == "=" then
                    self.i = self.i + 1
                    local ref, nstart = self:group_name(")")
                    if not ref:match("^[%a_][%w_]*$") then self:err("bad character in group name '" .. ref .. "'", nstart) end
                    local g = self.names[ref]
                    if not g then self:err("unknown group name '" .. ref .. "'", nstart) end
                    if not self.closed[g] then self:err("cannot refer to an open group", start) end
                    return { t = "backref", idx = g, ci = has(flags, FLAG_IGNORECASE) }
                else
                    if d == "" then self:err("unexpected end of pattern", self:pos()) end
                    self:err("unknown extension ?P" .. d, start + 1)
                end
            elseif c == "=" or c == "!" then
                self.i = self.i + 1
                kind = "look"
                look = { ahead = true, neg = c == "!" }
            elseif c == "<" then
                self.i = self.i + 1
                local d = self:peek()
                if d == "=" or d == "!" then
                    self.i = self.i + 1
                    kind = "look"
                    look = { ahead = false, neg = d == "!" }
                else
                    if d == "" then self:err("unexpected end of pattern", self:pos()) end
                    self:err("unknown extension ?<" .. d, start + 1)
                end
            elseif c == "#" then
                local j = sfind(self.s, ")", self.i, true)
                if not j then self:err("missing ), unterminated comment", start) end
                self.i = j + 1
                return { t = "flags" }
            elseif c == "(" then
                self.i = self.i + 1
                local ref, nstart = self:group_name(")")
                local g
                if ref:match("^%d+$") then
                    g = tonumber(ref)
                    if g == 0 then self:err("bad group number", nstart) end
                    if g > self.ngroups then self:err("invalid group reference " .. g, nstart) end
                else
                    if not ref:match("^[%a_][%w_]*$") then self:err("bad character in group name '" .. ref .. "'", nstart) end
                    g = self.names[ref]
                    if not g then self:err("unknown group name '" .. ref .. "'", nstart) end
                end
                local yes = self:parse_seq(flags, depth + 1)
                local no = { t = "empty" }
                if self:peek() == "|" then
                    self.i = self.i + 1
                    no = self:parse_seq(flags, depth + 1)
                    if self:peek() == "|" then self:err("conditional backref with more than two branches") end
                end
                if self:peek() ~= ")" then self:err("missing ), unterminated subpattern", start) end
                self.i = self.i + 1
                return { t = "cond", idx = g, yes = yes, no = no }
            elseif c == "" then
                self:err("unexpected end of pattern", self:pos())
            elseif c:match("[aiLmsux%-]") then
                local add, scoped = self:parse_flags_group(flags, start)
                if add then
                    if add % (FLAG_VERBOSE * 2) >= FLAG_VERBOSE and not has(self.flags, FLAG_VERBOSE) then
                        self.restart = true
                    end
                    self.globalflags = self.globalflags + 0
                    for _, bit in ipairs({ FLAG_IGNORECASE, FLAG_LOCALE, FLAG_MULTILINE, FLAG_DOTALL, FLAG_UNICODE, FLAG_VERBOSE, FLAG_ASCII }) do
                        if add % (bit * 2) >= bit and self.globalflags % (bit * 2) < bit then self.globalflags = self.globalflags + bit end
                    end
                    return { t = "flags" }
                end
                kind = "plain"
                subflags = scoped
            else
                self:err("unknown extension ?" .. c, start + 1)
            end
        end
        if kind == "capture" then
            self.ngroups = self.ngroups + 1
            idx = self.ngroups
            if name then
                if self.names[name] then
                    self:err(sformat("redefinition of group name '%s' as group %d; was group %d", name, idx, self.names[name]), start + 4)
                end
                self.names[name] = idx
                self.groupnames[idx] = name
            end
        end
        local body = self:parse_alt(subflags, depth + 1)
        if self:peek() ~= ")" then self:err("missing ), unterminated subpattern", start) end
        self.i = self.i + 1
        if idx then self.closed[idx] = true end
        if kind == "look" then
            local node = { t = "look", ahead = look.ahead, neg = look.neg, body = body }
            if not look.ahead then
                local w = nil
                local ok = pcall(function() w = py.sre_width(body) end)
                if not ok or w == nil then rerror("look-behind requires fixed-width pattern") end
                node.width = w
            end
            return node
        end
        if kind == "plain" then return body end
        return { t = "group", idx = idx, body = body }
    end

    local function width(node)
        local t = node.t
        if t == "char" or t == "any" or t == "set" then return 1 end
        if t == "empty" or t == "bol" or t == "eol" or t == "bos" or t == "eos" or t == "wordb" or t == "nwordb" or t == "look"
            or t == "flags" then
            return 0
        end
        if t == "group" then return width(node.body) end
        if t == "cat" then
            local w = 0
            for i = 1, #node.items do
                local x = width(node.items[i])
                if x == nil then return nil end
                w = w + x
            end
            return w
        end
        if t == "alt" then
            local w = width(node.items[1])
            for i = 2, #node.items do if width(node.items[i]) ~= w then return nil end end
            return w
        end
        if t == "rep" then
            if node.min ~= node.max then return nil end
            local x = width(node.body)
            return x and x * node.min
        end
        return nil
    end
    py.sre_width = width

    local function parse(pattern, flags)
        local p = new_parser(pattern, flags)
        local ast = p:parse_alt(flags, 0)
        if not p:eof() then
            if p:peek() == ")" then p:err("unbalanced parenthesis") end
            p:err("unexpected end of pattern")
        end
        if p.globalflags ~= 0 then
            local merged = flags
            for _, bit in ipairs({ FLAG_IGNORECASE, FLAG_LOCALE, FLAG_MULTILINE, FLAG_DOTALL, FLAG_UNICODE, FLAG_VERBOSE, FLAG_ASCII }) do
                if p.globalflags % (bit * 2) >= bit and merged % (bit * 2) < bit then merged = merged + bit end
            end
            if merged ~= flags then
                p = new_parser(pattern, merged)
                ast = p:parse_alt(merged, 0)
                flags = merged
            end
        end
        return ast, p.ngroups, p.names, p.groupnames, flags
    end

    local CHAR, CHARCI, ANY, ANYALL, SET, BOL, EOL, BOS, EOS, WORDB, NWORDB = 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11
    local SAVE, SPLIT, JMP, MATCH, BACKREF, LOOK, MARK, PROGRESS, RINIT, RLOOP, RINC, COND = 12, 13, 14, 15, 16, 17, 18, 19,
        20, 21, 22, 23

    local function compile(ast, ngroups)
        local op, a1, a2, a3, a4 = {}, {}, {}, {}, {}
        local n = 0
        local nregs = 0
        local function emit(o, x, y, z, w)
            n = n + 1
            op[n], a1[n], a2[n], a3[n], a4[n] = o, x, y, z, w
            return n
        end
        local gen
        gen = function(node)
            local t = node.t
            if t == "empty" or t == "flags" then return end
            if t == "char" then
                if node.ci then emit(CHARCI, LOWER[node.c]) else emit(CHAR, node.c) end
            elseif t == "any" then
                emit(node.dotall and ANYALL or ANY)
            elseif t == "set" then
                emit(SET, node.set)
            elseif t == "bol" then
                emit(BOL, node.multi)
            elseif t == "eol" then
                emit(EOL, node.multi)
            elseif t == "bos" then
                emit(BOS)
            elseif t == "eos" then
                emit(EOS)
            elseif t == "wordb" then
                emit(WORDB, node.ascii)
            elseif t == "nwordb" then
                emit(NWORDB, node.ascii)
            elseif t == "group" then
                emit(SAVE, node.idx * 2)
                gen(node.body)
                emit(SAVE, node.idx * 2 + 1)
            elseif t == "backref" then
                emit(BACKREF, node.idx, node.ci)
            elseif t == "cat" then
                for i = 1, #node.items do gen(node.items[i]) end
            elseif t == "alt" then
                local jumps = {}
                for i = 1, #node.items - 1 do
                    local split = emit(SPLIT, 0, 0)
                    a1[split] = split + 1
                    gen(node.items[i])
                    jumps[#jumps + 1] = emit(JMP, 0)
                    a2[split] = n + 1
                end
                gen(node.items[#node.items])
                for i = 1, #jumps do a1[jumps[i]] = n + 1 end
            elseif t == "look" then
                local look = emit(LOOK, 0, node.ahead, node.neg, node.width or 0)
                local skip = emit(JMP, 0)
                a1[look] = n + 1
                gen(node.body)
                emit(MATCH)
                a1[skip] = n + 1
            elseif t == "cond" then
                local c = emit(COND, node.idx, 0)
                gen(node.yes)
                local j = emit(JMP, 0)
                a2[c] = n + 1
                gen(node.no)
                a1[j] = n + 1
            elseif t == "rep" then
                local min, max, greedy, body = node.min, node.max, node.greedy, node.body
                if min == 1 and max == 1 then
                    gen(body)
                elseif min == 0 and max == 1 then
                    local split = emit(SPLIT, 0, 0)
                    local start = n + 1
                    gen(body)
                    if greedy then a1[split], a2[split] = start, n + 1 else a1[split], a2[split] = n + 1, start end
                elseif (min == 0 or min == 1) and max == -1 then
                    if min == 1 then gen(body) end
                    nregs = nregs + 1
                    local reg = nregs
                    local loop = emit(SPLIT, 0, 0)
                    local start = emit(MARK, reg)
                    gen(body)
                    local prog = emit(PROGRESS, reg, 0)
                    emit(JMP, loop)
                    local exit = n + 1
                    if greedy then a1[loop], a2[loop] = start, exit else a1[loop], a2[loop] = exit, start end
                    a2[prog] = exit
                else
                    nregs = nregs + 2
                    local counter, mark = nregs - 1, nregs
                    emit(RINIT, counter)
                    local loop = emit(RLOOP, counter, min, max, greedy)
                    local start = emit(MARK, mark)
                    gen(body)
                    emit(RINC, counter)
                    local prog = emit(PROGRESS, mark, 0, counter, min)
                    emit(JMP, loop)
                    local exit = n + 1
                    a4[loop] = { start, exit, greedy }
                    a2[prog] = exit
                end
            else
                error("unknown node " .. tostring(t))
            end
        end
        gen(ast)
        emit(MATCH)
        return { op = op, a1 = a1, a2 = a2, a3 = a3, a4 = a4, n = n, nregs = nregs, ngroups = ngroups }
    end

    local steps = 0
    local run
    run = function(prog, s, pos, endpos, caps, regs, pc, noempty)
        local op, a1, a2, a3, a4 = prog.op, prog.a1, prog.a2, prog.a3, prog.a4
        local stack, sp = {}, 0
        while true do
            local o = op[pc]
            local ok = true
            if o == CHAR then
                if pos < endpos and sbyte(s, pos + 1) == a1[pc] then pos = pos + 1 pc = pc + 1 else ok = false end
            elseif o == CHARCI then
                if pos < endpos and LOWER[sbyte(s, pos + 1)] == a1[pc] then pos = pos + 1 pc = pc + 1 else ok = false end
            elseif o == SET then
                if pos < endpos and a1[pc][sbyte(s, pos + 1)] then pos = pos + 1 pc = pc + 1 else ok = false end
            elseif o == ANY then
                if pos < endpos and sbyte(s, pos + 1) ~= 10 then pos = pos + 1 pc = pc + 1 else ok = false end
            elseif o == ANYALL then
                if pos < endpos then pos = pos + 1 pc = pc + 1 else ok = false end
            elseif o == SPLIT then
                stack[sp + 1], stack[sp + 2], stack[sp + 3] = 1, a2[pc], pos
                sp = sp + 3
                pc = a1[pc]
            elseif o == JMP then
                pc = a1[pc]
            elseif o == SAVE then
                local slot = a1[pc]
                stack[sp + 1], stack[sp + 2], stack[sp + 3] = 2, slot, caps[slot]
                sp = sp + 3
                caps[slot] = pos
                pc = pc + 1
            elseif o == MARK then
                local r = a1[pc]
                stack[sp + 1], stack[sp + 2], stack[sp + 3] = 3, r, regs[r]
                sp = sp + 3
                regs[r] = pos
                pc = pc + 1
            elseif o == PROGRESS then
                local counter = a3[pc]
                if regs[a1[pc]] == pos and (counter == nil or regs[counter] > a4[pc]) then
                    pc = a2[pc]
                else
                    pc = pc + 1
                end
            elseif o == RINIT then
                local r = a1[pc]
                stack[sp + 1], stack[sp + 2], stack[sp + 3] = 3, r, regs[r]
                sp = sp + 3
                regs[r] = 0
                pc = pc + 1
            elseif o == RINC then
                local r = a1[pc]
                stack[sp + 1], stack[sp + 2], stack[sp + 3] = 3, r, regs[r]
                sp = sp + 3
                regs[r] = regs[r] + 1
                pc = pc + 1
            elseif o == RLOOP then
                local count, min, max = regs[a1[pc]], a2[pc], a3[pc]
                local targets = a4[pc]
                if count < min then
                    pc = targets[1]
                elseif max ~= -1 and count >= max then
                    pc = targets[2]
                else
                    if targets[3] then
                        stack[sp + 1], stack[sp + 2], stack[sp + 3] = 1, targets[2], pos
                        sp = sp + 3
                        pc = targets[1]
                    else
                        stack[sp + 1], stack[sp + 2], stack[sp + 3] = 1, targets[1], pos
                        sp = sp + 3
                        pc = targets[2]
                    end
                end
            elseif o == MATCH then
                if noempty == nil or pos ~= noempty then return pos end
                ok = false
            elseif o == BOL then
                if pos == 0 or (a1[pc] and sbyte(s, pos) == 10) then pc = pc + 1 else ok = false end
            elseif o == EOL then
                if pos == endpos or (pos == endpos - 1 and sbyte(s, pos + 1) == 10) or (a1[pc] and sbyte(s, pos + 1) == 10) then
                    pc = pc + 1
                else
                    ok = false
                end
            elseif o == BOS then
                if pos == 0 then pc = pc + 1 else ok = false end
            elseif o == EOS then
                if pos == endpos then pc = pc + 1 else ok = false end
            elseif o == WORDB or o == NWORDB then
                local ascii = a1[pc]
                local before = pos > 0 and is_word(sbyte(s, pos), ascii)
                local after = pos < endpos and is_word(sbyte(s, pos + 1), ascii)
                local at = (before and not after) or (after and not before)
                if (o == WORDB) == (at and true or false) then pc = pc + 1 else ok = false end
            elseif o == BACKREF then
                local g = a1[pc]
                local st, en = caps[g * 2], caps[g * 2 + 1]
                if st == -1 or en == -1 then
                    ok = false
                else
                    local len = en - st
                    if pos + len > endpos then
                        ok = false
                    elseif a2[pc] then
                        for k = 1, len do
                            if LOWER[sbyte(s, st + k)] ~= LOWER[sbyte(s, pos + k)] then ok = false break end
                        end
                    elseif ssub(s, st + 1, en) ~= ssub(s, pos + 1, pos + len) then
                        ok = false
                    end
                    if ok then
                        pos = pos + len
                        pc = pc + 1
                    end
                end
            elseif o == LOOK then
                local ahead, neg, w = a2[pc], a3[pc], a4[pc]
                local saved = {}
                for k = 0, #caps do saved[k] = caps[k] end
                local matched
                if ahead then
                    matched = run(prog, s, pos, endpos, caps, regs, a1[pc]) ~= nil
                else
                    if pos - w < 0 then
                        matched = false
                    else
                        local e = run(prog, s, pos - w, pos, caps, regs, a1[pc])
                        matched = e == pos
                    end
                end
                if matched ~= neg then
                    if neg then for k = 0, #saved do caps[k] = saved[k] end end
                    if not neg then
                        for k = 0, #saved do
                            if caps[k] ~= saved[k] then
                                stack[sp + 1], stack[sp + 2], stack[sp + 3] = 2, k, saved[k]
                                sp = sp + 3
                            end
                        end
                    end
                    pc = pc + 1
                else
                    for k = 0, #saved do caps[k] = saved[k] end
                    ok = false
                end
            elseif o == COND then
                local g = a1[pc]
                if caps[g * 2] ~= -1 and caps[g * 2 + 1] ~= -1 then pc = pc + 1 else pc = a2[pc] end
            else
                error("bad regex instruction")
            end
            if not ok then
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
            steps = steps + 1
            if steps > 2048 then
                steps = 0
                breathe()
            end
        end
    end

    local PatternType = py.builtin_class("Pattern", nil, "object")
    PatternType[py.K.MOD] = "re"
    local MatchType = py.builtin_class("Match", nil, "object")
    MatchType[py.K.MOD] = "re"
    py.no_dict(PatternType)
    py.no_dict(MatchType)

    local function new_pattern(pattern, flags)
        local isbytes = getmetatable(pattern) == py.bytes
        local s = isbytes and pattern.s or py.strval(pattern)
        if not isbytes then
            if has(flags, FLAG_LOCALE) then rerror("cannot use LOCALE flag with a str pattern", s, 0) end
            if has(flags, FLAG_ASCII) and has(flags, FLAG_UNICODE) then
                throw(Exc.ValueError, "ASCII and UNICODE flags are incompatible")
            end
            if not has(flags, FLAG_ASCII) and not has(flags, FLAG_UNICODE) then flags = flags + FLAG_UNICODE end
        elseif has(flags, FLAG_UNICODE) then
            throw(Exc.ValueError, "cannot use UNICODE flag with a bytes pattern")
        end
        local ast, ngroups, names, groupnames, finalflags = parse(s, isbytes and (flags + (has(flags, FLAG_ASCII) and 0 or FLAG_ASCII)) or flags)
        if isbytes and not has(flags, FLAG_ASCII) then finalflags = finalflags - FLAG_ASCII end
        local prog = compile(ast, ngroups)
        local obj = setmetatable({
            pattern = pattern, s = s, flags = finalflags, prog = prog, ngroups = ngroups,
            names = names, groupnames = groupnames, isbytes = isbytes,
        }, PatternType)
        return obj
    end

    local function make_match(pat, s, caps, pos, endpos, subject)
        local m = setmetatable({ pat = pat, s = s, caps = caps, pos = pos, endpos = endpos, subject = subject }, MatchType)
        return m
    end

    local function match_at(pat, s, start, endpos, mustAdvance)
        local prog = pat.prog
        local caps = {}
        for k = 0, pat.ngroups * 2 + 1 do caps[k] = -1 end
        local regs = {}
        for k = 1, prog.nregs do regs[k] = -1 end
        local e = run(prog, s, start, endpos, caps, regs, 1, mustAdvance and start or nil)
        if e == nil then return nil end
        caps[0], caps[1] = start, e
        return caps
    end

    local function search(pat, s, pos, endpos, mustAdvance)
        for start = pos, endpos do
            local caps = match_at(pat, s, start, endpos, mustAdvance and start == pos)
            if caps then return caps end
        end
        return nil
    end
    local function search_advance(pat, s, pos, endpos, mustAdvance)
        if not mustAdvance then return search(pat, s, pos, endpos, false) end
        local caps = match_at(pat, s, pos, endpos, true)
        if caps then return caps end
        return search(pat, s, pos + 1, endpos, false)
    end

    local function subject_of(pat, string)
        if pat.isbytes then
            if getmetatable(string) ~= py.bytes then
                throw(Exc.TypeError, "cannot use a bytes pattern on a string-like object")
            end
            return string.s
        end
        if type(string) ~= "string" then
            if getmetatable(string) == py.bytes then throw(Exc.TypeError, "cannot use a string pattern on a bytes-like object") end
            if py.isinstance(string, py.StrType) then return py.strval(string) end
            throw(Exc.TypeError, "expected string or bytes-like object")
        end
        return string
    end

    local function bounds(s, pos, endpos)
        local n = #s
        local p = (pos == nil or pos == None) and 0 or intval(pos)
        local e = (endpos == nil or endpos == None) and n or intval(endpos)
        if p < 0 then p = 0 end
        if p > n then p = n end
        if e < 0 then e = 0 end
        if e > n then e = n end
        return p, e
    end

    local function wrap_str(pat, str)
        if pat.isbytes then return py.bytes_of(str) end
        return str
    end

    local function do_match(self, string, pos, endpos, mode)
        local s = subject_of(self, string)
        local p, e = bounds(s, pos, endpos)
        local caps
        if mode == "search" then
            caps = search(self, s, p, e, false)
        else
            caps = match_at(self, s, p, e, false)
            if caps and mode == "full" and caps[1] ~= e then
                caps = nil
                local prog = self.fullprog
                if not prog then
                    local ast = parse(self.s, self.flags)
                    prog = compile({ t = "cat", items = { ast, { t = "eos" } } }, self.ngroups)
                    self.fullprog = prog
                end
                local c = {}
                for k = 0, self.ngroups * 2 + 1 do c[k] = -1 end
                local regs = {}
                for k = 1, prog.nregs do regs[k] = -1 end
                local en = run(prog, s, p, e, c, regs, 1)
                if en then
                    c[0], c[1] = p, en
                    caps = c
                end
            end
        end
        if not caps then return None end
        return make_match(self, s, caps, p, e, string)
    end

    local meta3 = { args = { "self", "string", "pos", "endpos" }, ndefaults = 2 }
    def(PatternType, "match", function(self, string, pos, endpos) return do_match(self, string, pos, endpos, "match") end, meta3)
    def(PatternType, "fullmatch", function(self, string, pos, endpos) return do_match(self, string, pos, endpos, "full") end, meta3)
    def(PatternType, "search", function(self, string, pos, endpos) return do_match(self, string, pos, endpos, "search") end, meta3)

    local function group_str(m, g)
        local st, en = m.caps[g * 2], m.caps[g * 2 + 1]
        if st == -1 or en == -1 or st == nil then return nil end
        return wrap_str(m.pat, ssub(m.s, st + 1, en))
    end

    local function each_match(pat, s, p, e, limit, f)
        local pos = p
        local mustAdvance = false
        local count = 0
        while pos <= e do
            if limit and limit > 0 and count >= limit then break end
            local caps = search_advance(pat, s, pos, e, mustAdvance)
            if not caps then break end
            count = count + 1
            if f(caps) == false then break end
            mustAdvance = caps[1] == caps[0]
            pos = caps[1]
        end
    end
    py.sre_each_match = each_match

    def(PatternType, "findall", function(self, string, pos, endpos)
        local s = subject_of(self, string)
        local p, e = bounds(s, pos, endpos)
        local out = {}
        each_match(self, s, p, e, nil, function(caps)
            local m = { caps = caps, s = s, pat = self }
            if self.ngroups == 0 then
                out[#out + 1] = wrap_str(self, ssub(s, caps[0] + 1, caps[1]))
            elseif self.ngroups == 1 then
                out[#out + 1] = group_str(m, 1) or wrap_str(self, "")
            else
                local t = {}
                for g = 1, self.ngroups do t[g] = group_str(m, g) or wrap_str(self, "") end
                out[#out + 1] = tuple_of(t)
            end
        end)
        return list_of(out)
    end, meta3)

    def(PatternType, "finditer", function(self, string, pos, endpos)
        local s = subject_of(self, string)
        local p, e = bounds(s, pos, endpos)
        local matches = {}
        each_match(self, s, p, e, nil, function(caps) matches[#matches + 1] = make_match(self, s, caps, p, e, string) end)
        local i = 0
        return py.make_iterator(function()
            i = i + 1
            return matches[i]
        end, "callable_iterator")
    end, meta3)

    local function parse_template(pat, repl)
        local items = {}
        local lit = {}
        local i, n = 1, #repl
        local function flush()
            if #lit > 0 then
                items[#items + 1] = tconcat(lit)
                lit = {}
            end
        end
        while i <= n do
            local c = ssub(repl, i, i)
            if c ~= "\\" then
                local j = sfind(repl, "\\", i, true) or n + 1
                lit[#lit + 1] = ssub(repl, i, j - 1)
                i = j
            else
                local start = i - 1
                local d = ssub(repl, i + 1, i + 1)
                if d == "" then rerror("bad escape (end of pattern)", repl, start) end
                if d == "g" then
                    if ssub(repl, i + 2, i + 2) ~= "<" then rerror("missing <", repl, i + 1) end
                    local close = sfind(repl, ">", i + 3, true)
                    if not close then rerror("missing >, unterminated name", repl, i + 2) end
                    local name = ssub(repl, i + 3, close - 1)
                    if name == "" then rerror("missing group name", repl, i + 2) end
                    local g
                    if name:match("^%d+$") then
                        g = tonumber(name)
                        if g > pat.ngroups then rerror("invalid group reference " .. g, repl, i + 2) end
                    else
                        if not name:match("^[%a_][%w_]*$") then rerror("bad character in group name '" .. name .. "'", repl, i + 2) end
                        g = pat.names[name]
                        if not g then throw(Exc.IndexError, "unknown group name '%s'", name) end
                    end
                    flush()
                    items[#items + 1] = g
                    i = close + 1
                elseif d == "0" then
                    local digits = ssub(repl, i + 1, i + 3):match("^[0-7]+")
                    lit[#lit + 1] = schar(tonumber(digits, 8) % 256)
                    i = i + 1 + #digits
                elseif d:match("%d") then
                    local three = ssub(repl, i + 1, i + 3)
                    if three:match("^[0-7][0-7][0-7]$") then
                        local v = tonumber(three, 8)
                        if v > 255 then rerror("octal escape value \\" .. three .. " outside of range 0-0o377", repl, start) end
                        lit[#lit + 1] = schar(v)
                        i = i + 4
                    else
                        local num = d
                        local d2 = ssub(repl, i + 2, i + 2)
                        if d2:match("%d") then num = num .. d2 end
                        local g = tonumber(num)
                        if g > pat.ngroups then rerror("invalid group reference " .. g, repl, start + 1) end
                        flush()
                        items[#items + 1] = g
                        i = i + 1 + #num
                    end
                else
                    local special = SPECIAL_ESC[d]
                    if d == "b" then special = 8 end
                    if special then
                        lit[#lit + 1] = schar(special)
                    elseif d:match("%a") then
                        rerror("bad escape \\" .. d, repl, start)
                    else
                        lit[#lit + 1] = "\\" .. d
                    end
                    i = i + 2
                end
            end
        end
        flush()
        return items
    end

    local function expand(pat, items, s, caps)
        local out = {}
        for i = 1, #items do
            local it = items[i]
            if type(it) == "string" then
                out[#out + 1] = it
            else
                local st, en = caps[it * 2], caps[it * 2 + 1]
                if st ~= -1 and en ~= -1 then out[#out + 1] = ssub(s, st + 1, en) end
            end
        end
        return tconcat(out)
    end

    local function subn(self, repl, string, count)
        local s = subject_of(self, string)
        local limit = (count == nil or count == None) and 0 or intval(count)
        local items, fn
        if type(repl) == "string" or getmetatable(repl) == py.bytes then
            local r = type(repl) == "string" and repl or repl.s
            if sfind(r, "\\", 1, true) then items = parse_template(self, r) else items = { r } end
        else
            fn = repl
        end
        local out = {}
        local last = 0
        local n = 0
        each_match(self, s, 0, #s, limit, function(caps)
            out[#out + 1] = ssub(s, last + 1, caps[0])
            if fn then
                local r = fn(make_match(self, s, caps, 0, #s, string))
                if self.isbytes then
                    if getmetatable(r) ~= py.bytes then throw(Exc.TypeError, "expected a bytes-like object, %s found", py.type_name(r)) end
                    out[#out + 1] = r.s
                else
                    if type(r) ~= "string" then throw(Exc.TypeError, "expected str instance, %s found", py.type_name(r)) end
                    out[#out + 1] = r
                end
            else
                out[#out + 1] = expand(self, items, s, caps)
            end
            last = caps[1]
            n = n + 1
        end)
        out[#out + 1] = ssub(s, last + 1)
        return wrap_str(self, tconcat(out)), n
    end

    def(PatternType, "sub", function(self, repl, string, count)
        local r = subn(self, repl, string, count)
        return r
    end, { args = { "self", "repl", "string", "count" }, ndefaults = 1 })
    def(PatternType, "subn", function(self, repl, string, count)
        local r, n = subn(self, repl, string, count)
        return tuple_of({ r, n })
    end, { args = { "self", "repl", "string", "count" }, ndefaults = 1 })

    def(PatternType, "split", function(self, string, maxsplit)
        local s = subject_of(self, string)
        local limit = (maxsplit == nil or maxsplit == None) and 0 or intval(maxsplit)
        local out = {}
        local last = 0
        if limit < 0 then return list_of({ wrap_str(self, s) }) end
        each_match(self, s, 0, #s, limit, function(caps)
            out[#out + 1] = wrap_str(self, ssub(s, last + 1, caps[0]))
            local m = { caps = caps, s = s, pat = self }
            for g = 1, self.ngroups do
                local v = group_str(m, g)
                out[#out + 1] = v == nil and None or v
            end
            last = caps[1]
        end)
        out[#out + 1] = wrap_str(self, ssub(s, last + 1))
        return list_of(out)
    end, { args = { "self", "string", "maxsplit" }, ndefaults = 1 })

    def(PatternType, "pattern", py.getset("pattern", function(self) return self.pattern end))
    def(PatternType, "flags", py.getset("flags", function(self) return self.flags end))
    def(PatternType, "groups", py.getset("groups", function(self) return self.ngroups end))
    def(PatternType, "groupindex", py.getset("groupindex", function(self)
        local d = py.dict_new()
        local names = {}
        for name, idx in pairs(self.names) do names[#names + 1] = { name, idx } end
        table.sort(names, function(a, b) return a[2] < b[2] end)
        for i = 1, #names do py.dict_set(d, names[i][1], names[i][2]) end
        return d
    end))
    local FLAG_NAMES = {
        { FLAG_TEMPLATE, "TEMPLATE" }, { FLAG_IGNORECASE, "IGNORECASE" }, { FLAG_LOCALE, "LOCALE" },
        { FLAG_MULTILINE, "MULTILINE" }, { FLAG_DOTALL, "DOTALL" }, { FLAG_UNICODE, "UNICODE" }, { FLAG_VERBOSE, "VERBOSE" },
        { FLAG_DEBUG, "DEBUG" }, { FLAG_ASCII, "ASCII" },
    }
    def(PatternType, "__repr__", function(self)
        local r = py.repr(self.pattern)
        if #r > 200 then r = ssub(r, 1, 200) end
        local flags = self.flags
        if not self.isbytes and has(flags, FLAG_UNICODE) then flags = flags - FLAG_UNICODE end
        if flags == 0 then return "re.compile(" .. r .. ")" end
        local parts = {}
        for _, f in ipairs(FLAG_NAMES) do
            if has(flags, f[1]) then
                parts[#parts + 1] = "re." .. f[2]
                flags = flags - f[1]
            end
        end
        if flags ~= 0 then parts[#parts + 1] = sformat("0x%x", flags) end
        return "re.compile(" .. r .. ", " .. tconcat(parts, "|") .. ")"
    end)
    def(PatternType, "__eq__", function(self, other)
        if getmetatable(other) ~= PatternType then return py.NotImplemented end
        return self.flags == other.flags and py.eq(self.pattern, other.pattern)
    end)
    def(PatternType, "__hash__", function(self) return py.hash(self.pattern) end)
    def(PatternType, "__copy__", function(self) return self end)
    def(PatternType, "__deepcopy__", function(self) return self end)
    def(PatternType, "__class_getitem__", py.class_getitem)
    py.refresh(PatternType)

    local function group_index(m, g)
        if type(g) == "string" then
            local idx = m.pat.names[g]
            if idx == nil then throw(Exc.IndexError, "no such group") end
            return idx
        end
        local idx = intval(g)
        if idx == nil or type(idx) ~= "number" or idx < 0 or idx > m.pat.ngroups then throw(Exc.IndexError, "no such group") end
        return idx
    end

    local function group_value(m, g, default)
        local v = group_str(m, group_index(m, g))
        if v == nil then return default end
        return v
    end

    def(MatchType, "group", function(self, ...)
        local n = select("#", ...)
        if n == 0 then return group_value(self, 0, None) end
        if n == 1 then return group_value(self, ..., None) end
        local out = {}
        for i = 1, n do out[i] = group_value(self, select(i, ...), None) end
        return tuple_of(out)
    end, { args = { "self" }, vararg = "groups" })
    def(MatchType, "__getitem__", function(self, g) return group_value(self, g, None) end)
    def(MatchType, "groups", function(self, default)
        local out = {}
        for g = 1, self.pat.ngroups do out[g] = group_value(self, g, default == nil and None or default) end
        return tuple_of(out)
    end, { args = { "self", "default" }, ndefaults = 1 })
    def(MatchType, "groupdict", function(self, default)
        local d = py.dict_new()
        local names = {}
        for name, idx in pairs(self.pat.names) do names[#names + 1] = { name, idx } end
        table.sort(names, function(a, b) return a[2] < b[2] end)
        for i = 1, #names do py.dict_set(d, names[i][1], group_value(self, names[i][2], default == nil and None or default)) end
        return d
    end, { args = { "self", "default" }, ndefaults = 1 })
    local function span_of(self, g)
        local idx = group_index(self, g == nil and 0 or g)
        local st, en = self.caps[idx * 2], self.caps[idx * 2 + 1]
        if st == -1 or en == -1 then return -1, -1 end
        return st, en
    end
    def(MatchType, "start", function(self, g) local st = span_of(self, g) return st end, { args = { "self", "group" }, ndefaults = 1 })
    def(MatchType, "end", function(self, g) local _, en = span_of(self, g) return en end, { args = { "self", "group" }, ndefaults = 1 })
    def(MatchType, "span", function(self, g)
        local st, en = span_of(self, g)
        return tuple_of({ st, en })
    end, { args = { "self", "group" }, ndefaults = 1 })
    def(MatchType, "expand", function(self, template)
        local t = type(template) == "string" and template or template.s
        return wrap_str(self.pat, expand(self.pat, parse_template(self.pat, t), self.s, self.caps))
    end)
    def(MatchType, "string", py.getset("string", function(self) return self.subject end))
    def(MatchType, "re", py.getset("re", function(self) return self.pat end))
    def(MatchType, "pos", py.getset("pos", function(self) return self.pos end))
    def(MatchType, "endpos", py.getset("endpos", function(self) return self.endpos end))
    def(MatchType, "lastindex", py.getset("lastindex", function(self)
        local best, bestEnd = nil, -1
        for g = 1, self.pat.ngroups do
            local en = self.caps[g * 2 + 1]
            if self.caps[g * 2] ~= -1 and en ~= -1 and en >= bestEnd then
                if en > bestEnd or best == nil then best, bestEnd = g, en end
            end
        end
        if best == nil then return None end
        return best
    end))
    def(MatchType, "lastgroup", py.getset("lastgroup", function(self)
        local li = MatchType[py.K.DICT].lastindex.get(self)
        if li == None then return None end
        return self.pat.groupnames[li] or None
    end))
    def(MatchType, "regs", py.getset("regs", function(self)
        local out = {}
        for g = 0, self.pat.ngroups do
            local st, en = self.caps[g * 2], self.caps[g * 2 + 1]
            if st == -1 or en == -1 then st, en = -1, -1 end
            out[g + 1] = tuple_of({ st, en })
        end
        return tuple_of(out)
    end))
    def(MatchType, "__repr__", function(self)
        return sformat("<re.Match object; span=(%d, %d), match=%s>", self.caps[0], self.caps[1],
            py.repr(wrap_str(self.pat, ssub(self.s, self.caps[0] + 1, self.caps[1]))))
    end)
    def(MatchType, "__bool__", function() return true end)
    def(MatchType, "__copy__", function(self) return self end)
    def(MatchType, "__deepcopy__", function(self) return self end)
    def(MatchType, "__class_getitem__", py.class_getitem)
    py.refresh(MatchType)

    local cache = {}
    local cache_count = 0
    local function compile_cached(pattern, flags)
        if getmetatable(pattern) == PatternType then
            if flags ~= 0 then throw(Exc.ValueError, "cannot process flags argument with a compiled pattern") end
            return pattern
        end
        if type(pattern) ~= "string" and getmetatable(pattern) ~= py.bytes then
            throw(Exc.TypeError, "first argument must be string or compiled pattern")
        end
        local key = (type(pattern) == "string" and "s" or "b") .. flags .. ":" .. (type(pattern) == "string" and pattern or pattern.s)
        local p = cache[key]
        if p then return p end
        p = new_pattern(pattern, flags)
        if cache_count >= 512 then
            cache = {}
            cache_count = 0
        end
        cache[key] = p
        cache_count = cache_count + 1
        return p
    end

    local function flagval(f)
        if f == nil or f == None then return 0 end
        local v = intval(f)
        if v == nil then throw(Exc.TypeError, "flags must be an integer") end
        return v
    end

    local M = {}
    M.Pattern, M.Match = PatternType, MatchType
    M.set_error = builtin("set_error", function(cls) error_class = cls return None end)
    M.compile = builtin("compile", function(pattern, flags) return compile_cached(pattern, flagval(flags)) end,
        { args = { "pattern", "flags" }, ndefaults = 1 })
    M.purge = builtin("purge", function()
        cache = {}
        cache_count = 0
        return None
    end)
    M.FLAG_TEMPLATE, M.FLAG_IGNORECASE, M.FLAG_LOCALE, M.FLAG_MULTILINE = FLAG_TEMPLATE, FLAG_IGNORECASE, FLAG_LOCALE, FLAG_MULTILINE
    M.FLAG_DOTALL, M.FLAG_UNICODE, M.FLAG_VERBOSE, M.FLAG_DEBUG, M.FLAG_ASCII = FLAG_DOTALL, FLAG_UNICODE, FLAG_VERBOSE, FLAG_DEBUG, FLAG_ASCII
    return py.lua_module("_sre", M)
end
