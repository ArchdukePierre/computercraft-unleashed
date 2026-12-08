-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's regexp package: RE2 syntax, matched by a Pike VM.

Matching takes time in proportion to the length of the text times the size of the expression, like Go's, and never
recurses, so no expression can make it slow or overflow the stack. Matches are leftmost-first, as in Go.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"
local U = require "cc.internal.golang.unicode"

local sbyte, ssub, schar, sfind = string.byte, string.sub, string.char, string.find
local concat = table.concat
local decode = R.decode

local M = {}

local MAXREP = 1000
local MAXDEPTH = 1000

local function fail(code, frag) error({ regexp = true, code = code, frag = frag }, 0) end

local perl = {
    d = { 48, 57 },
    s = { 9, 10, 12, 13, 32, 32 },
    w = { 48, 57, 65, 90, 95, 95, 97, 122 },
}

local posix = {
    alnum = { 48, 57, 65, 90, 97, 122 },
    alpha = { 65, 90, 97, 122 },
    ascii = { 0, 127 },
    blank = { 9, 9, 32, 32 },
    cntrl = { 0, 31, 127, 127 },
    digit = { 48, 57 },
    graph = { 33, 126 },
    lower = { 97, 122 },
    print = { 32, 126 },
    punct = { 33, 47, 58, 64, 91, 96, 123, 126 },
    space = { 9, 13, 32, 32 },
    upper = { 65, 90 },
    word = { 48, 57, 65, 90, 95, 95, 97, 122 },
    xdigit = { 48, 57, 65, 70, 97, 102 },
}

local unicodeNames = {
    L = true, Lu = true, Ll = true, Lt = true, Lm = true, Lo = true, M = true, Mn = true, Mc = true, Me = true,
    N = true, Nd = true, Nl = true, No = true, P = true, S = true, Z = true, Zs = true, Zl = true, Zp = true,
    Cc = true, Cf = true, Co = true, Cs = true, Han = true, Latin = true, Greek = true, Cyrillic = true,
}

local function negate(ranges)
    local out, lo = {}, 0
    for i = 1, #ranges, 2 do
        if ranges[i] > lo then
            out[#out + 1] = lo
            out[#out + 1] = ranges[i] - 1
        end
        lo = ranges[i + 1] + 1
    end
    if lo <= 0x10FFFF then
        out[#out + 1] = lo
        out[#out + 1] = 0x10FFFF
    end
    return out
end

local function normalise(ranges)
    local pairs_ = {}
    for i = 1, #ranges, 2 do pairs_[#pairs_ + 1] = { ranges[i], ranges[i + 1] } end
    table.sort(pairs_, function(a, b) return a[1] < b[1] end)
    local out = {}
    for _, p in ipairs(pairs_) do
        local n = #out
        if n > 0 and p[1] <= out[n] + 1 then
            if p[2] > out[n] then out[n] = p[2] end
        else
            out[n + 1] = p[1]
            out[n + 2] = p[2]
        end
    end
    return out
end

local function fold(ranges)
    local out = {}
    for i = 1, #ranges, 2 do
        local lo, hi = ranges[i], ranges[i + 1]
        out[#out + 1] = lo
        out[#out + 1] = hi
        if hi - lo <= 2000 then
            for r = lo, hi do
                local f = U.SimpleFold(r)
                while f ~= r do
                    out[#out + 1] = f
                    out[#out + 1] = f
                    f = U.SimpleFold(f)
                end
            end
        end
    end
    return normalise(out)
end

local Parser = {}
Parser.__index = Parser

local function newParser(expr)
    return setmetatable({ s = expr, i = 1, n = #expr, ncap = 1, names = { "" }, depth = 0 }, Parser)
end

function Parser:peek() return sbyte(self.s, self.i) end

function Parser:rune()
    local r, size = decode(self.s, self.i)
    return r, size
end

function Parser:more() return self.i <= self.n end

function Parser:escape(inClass)
    local start = self.i
    self.i = self.i + 1
    if not self:more() then fail("trailing backslash at end of expression", "") end
    local c = self:peek()
    local ch = schar(c)
    self.i = self.i + 1
    if c >= 49 and c <= 55 and not inClass then
        fail("invalid escape sequence", ssub(self.s, start, self.i - 1))
    end
    if c == 48 or (inClass and c >= 49 and c <= 55) then
        local v = c - 48
        for _ = 1, 2 do
            local d = self:peek()
            if d and d >= 48 and d <= 55 then
                v = v * 8 + d - 48
                self.i = self.i + 1
            else
                break
            end
        end
        return v
    end
    if ch == "x" then
        local d = self:peek()
        if d == 123 then
            local close = sfind(self.s, "}", self.i, true)
            if not close then fail("invalid escape sequence", ssub(self.s, start)) end
            local hex = ssub(self.s, self.i + 1, close - 1)
            local v = tonumber(hex, 16)
            if not v or hex == "" or not hex:match("^%x+$") or v > 0x10FFFF then fail("invalid escape sequence", ssub(self.s, start, close)) end
            self.i = close + 1
            return v
        end
        local hex = ssub(self.s, self.i, self.i + 1)
        if not hex:match("^%x%x$") then fail("invalid escape sequence", ssub(self.s, start, self.i + 1)) end
        self.i = self.i + 2
        return tonumber(hex, 16)
    end
    local simple = { a = 7, f = 12, t = 9, n = 10, r = 13, v = 11 }
    if simple[ch] then return simple[ch] end
    if perl[ch] then return { ranges = perl[ch] } end
    if ch == "D" or ch == "S" or ch == "W" then return { ranges = negate(perl[ch:lower()]) } end
    if ch == "p" or ch == "P" then
        local name
        if self:peek() == 123 then
            local close = sfind(self.s, "}", self.i, true)
            if not close then fail("invalid character class range", ssub(self.s, start)) end
            name = ssub(self.s, self.i + 1, close - 1)
            self.i = close + 1
        else
            if not self:more() then fail("invalid character class range", ssub(self.s, start)) end
            local _, size = self:rune()
            name = ssub(self.s, self.i, self.i + size - 1)
            self.i = self.i + size
        end
        local neg = ch == "P"
        if name:sub(1, 1) == "^" then
            neg = not neg
            name = name:sub(2)
        end
        if name ~= "Any" and not unicodeNames[name] then fail("invalid character class range", ssub(self.s, start, self.i - 1)) end
        return { table = name, neg = neg }
    end
    if c < 128 and not ch:match("[%w]") then return c end
    fail("invalid escape sequence", ssub(self.s, start, self.i - 1))
end

function Parser:classItem(c, ranges, tables)
    if c == 91 and ssub(self.s, self.i, self.i + 1) == "[:" then
        local close = sfind(self.s, ":]", self.i + 2, true)
        local name = close and ssub(self.s, self.i + 2, close - 1)
        local pneg = false
        if name and name:sub(1, 1) == "^" then
            pneg = true
            name = name:sub(2)
        end
        if name and posix[name] then
            local rs = posix[name]
            if pneg then rs = negate(rs) end
            for k = 1, #rs do ranges[#ranges + 1] = rs[k] end
            self.i = close + 2
            return
        elseif close then
            fail("invalid character class range", ssub(self.s, self.i, close + 1))
        end
    end
    local lo
    local itemStart = self.i
    if c == 92 then
        local e = self:escape(true)
        if type(e) == "table" then
            if e.ranges then
                for k = 1, #e.ranges do ranges[#ranges + 1] = e.ranges[k] end
            else
                tables[#tables + 1] = e
            end
            return
        end
        lo = e
    else
        local r, size = self:rune()
        lo = r
        self.i = self.i + size
    end
    local hi = lo
    if self:peek() == 45 and sbyte(self.s, self.i + 1) and sbyte(self.s, self.i + 1) ~= 93 then
        self.i = self.i + 1
        if self:peek() == 92 then
            local e = self:escape(true)
            if type(e) == "table" then fail("invalid character class range", ssub(self.s, itemStart, self.i - 1)) end
            hi = e
        else
            local r, size = self:rune()
            hi = r
            self.i = self.i + size
        end
        if hi < lo then fail("invalid character class range", ssub(self.s, itemStart, self.i - 1)) end
    end
    ranges[#ranges + 1] = lo
    ranges[#ranges + 1] = hi
end

function Parser:class(flags)
    local start = self.i
    self.i = self.i + 1
    local neg = false
    if self:peek() == 94 then
        neg = true
        self.i = self.i + 1
    end
    local ranges, tables = {}, {}
    local first = true
    while true do
        if not self:more() then fail("missing closing ]", ssub(self.s, start)) end
        local c = self:peek()
        if c == 93 and not first then
            self.i = self.i + 1
            break
        end
        first = false
        self:classItem(c, ranges, tables)
    end
    ranges = normalise(ranges)
    if flags.i then ranges = fold(ranges) end
    return { t = "class", ranges = ranges, tables = tables, neg = neg }
end

function Parser:repeatable(node, flags)
    while self:more() do
        local c = self:peek()
        local min, max
        local opStart = self.i
        if c == 42 then
            min, max = 0, -1
            self.i = self.i + 1
        elseif c == 43 then
            min, max = 1, -1
            self.i = self.i + 1
        elseif c == 63 then
            min, max = 0, 1
            self.i = self.i + 1
        elseif c == 123 then
            local close = sfind(self.s, "}", self.i, true)
            local body = close and ssub(self.s, self.i + 1, close - 1)
            local a, comma, b
            if body then a, comma, b = body:match("^(%d+)(,?)(%d*)$") end
            if not a then return node end
            min = tonumber(a)
            if comma == "" then max = min elseif b == "" then max = -1 else max = tonumber(b) end
            self.i = close + 1
            if min > MAXREP or max > MAXREP or (max >= 0 and max < min) then
                fail("invalid repeat count", ssub(self.s, opStart, self.i - 1))
            end
        else
            return node
        end
        local greedy = true
        if self:peek() == 63 then
            greedy = false
            self.i = self.i + 1
        end
        if flags.U then greedy = not greedy end
        if node == nil then fail("missing argument to repetition operator", ssub(self.s, opStart, self.i - 1)) end
        if node.t == "rep" and node.op then
            fail("invalid nested repetition operator", ssub(self.s, node.opStart, self.i - 1))
        end
        node = { t = "rep", min = min, max = max, greedy = greedy, sub = node, op = true, opStart = opStart }
    end
    return node
end

local function copyFlags(f) return { i = f.i, m = f.m, s = f.s, U = f.U } end

function Parser:group(flags)
    local start = self.i
    if ssub(self.s, self.i, self.i + 1) ~= "(?" then
        self.i = self.i + 1
        local idx = self.ncap
        self.ncap = self.ncap + 1
        self.names[idx + 1] = ""
        local sub = self:alternation(copyFlags(flags))
        if self:peek() ~= 41 then fail("missing closing )", ssub(self.s, start)) end
        self.i = self.i + 1
        return { t = "cap", idx = idx, sub = sub }
    end
    local rest = ssub(self.s, self.i + 2)
    local name = rest:match("^P<([^>]*)>") or rest:match("^<([^>]*)>")
    if name then
        local skip = rest:sub(1, 1) == "P" and #name + 4 or #name + 3
        if name == "" or not name:match("^[%w_]+$") then
            local close = sfind(self.s, ">", self.i, true)
            fail("invalid named capture", ssub(self.s, start, close))
        end
        for _, n in ipairs(self.names) do
            if n == name then fail("duplicate capture group name", ssub(self.s, start, self.i + skip + 1)) end
        end
        self.i = self.i + 2 + skip
        local idx = self.ncap
        self.ncap = self.ncap + 1
        self.names[idx + 1] = name
        local sub = self:alternation(copyFlags(flags))
        if self:peek() ~= 41 then fail("missing closing )", ssub(self.s, start)) end
        self.i = self.i + 1
        return { t = "cap", idx = idx, sub = sub }
    end
    local j = self.i + 2
    local nf = copyFlags(flags)
    local on = true
    local sawFlag = false
    while true do
        local ch = ssub(self.s, j, j)
        if ch == "" then fail("missing closing )", ssub(self.s, start)) end
        if ch == "i" or ch == "m" or ch == "s" or ch == "U" then
            nf[ch] = on
            sawFlag = true
        elseif ch == "-" then
            if not on then fail("invalid or unsupported Perl syntax", ssub(self.s, start, j)) end
            on = false
            sawFlag = false
        elseif ch == ")" then
            if not on and not sawFlag then fail("invalid or unsupported Perl syntax", ssub(self.s, start, j)) end
            for k, v in pairs(nf) do flags[k] = v end
            self.i = j + 1
            return nil
        elseif ch == ":" then
            self.i = j + 1
            local sub = self:alternation(nf)
            if self:peek() ~= 41 then fail("missing closing )", ssub(self.s, start)) end
            self.i = self.i + 1
            return sub
        else
            fail("invalid or unsupported Perl syntax", ssub(self.s, start, j))
        end
        j = j + 1
    end
end

function Parser:atomEscape(flags, items)
    local nxt = sbyte(self.s, self.i + 1)
    if nxt == 81 then
        local close = sfind(self.s, "\\E", self.i + 2, true)
        local lit = close and ssub(self.s, self.i + 2, close - 1) or ssub(self.s, self.i + 2)
        self.i = close and close + 2 or self.n + 1
        local k = 1
        while k <= #lit do
            local r, size = decode(lit, k)
            items[#items + 1] = { t = "lit", r = r, fold = flags.i }
            k = k + size
        end
        return nil
    elseif nxt == 98 or nxt == 66 or nxt == 65 or nxt == 122 then
        self.i = self.i + 2
        local kinds = { [98] = "wb", [66] = "nwb", [65] = "bot", [122] = "eot" }
        return { t = "assert", kind = kinds[nxt] }
    end
    local e = self:escape(false)
    if type(e) == "table" then
        if e.ranges then
            local rs = e.ranges
            if flags.i then rs = fold(rs) end
            return { t = "class", ranges = rs, tables = {}, neg = false }
        end
        return { t = "class", ranges = {}, tables = { e }, neg = false }
    end
    return { t = "lit", r = e, fold = flags.i }
end

function Parser:alternation(flags)
    self.depth = self.depth + 1
    if self.depth > MAXDEPTH then fail("expression nests too deeply", "") end
    local alts = {}
    local items = {}
    while self:more() and self:peek() ~= 41 do
        local c = self:peek()
        local node
        if c == 124 then
            alts[#alts + 1] = { t = "cat", list = items }
            items = {}
            self.i = self.i + 1
        else
            if c == 40 then
                node = self:group(flags)
            elseif c == 91 then
                node = self:class(flags)
            elseif c == 46 then
                self.i = self.i + 1
                node = { t = "any", nl = flags.s }
            elseif c == 94 then
                self.i = self.i + 1
                node = { t = "assert", kind = flags.m and "bol" or "bot" }
            elseif c == 36 then
                self.i = self.i + 1
                node = { t = "assert", kind = flags.m and "eol" or "eot" }
            elseif c == 42 or c == 43 or c == 63 then
                local opStart = self.i
                self.i = self.i + 1
                if self:peek() == 63 then self.i = self.i + 1 end
                local prev = items[#items]
                if prev == nil then fail("missing argument to repetition operator", ssub(self.s, opStart, self.i - 1)) end
                fail("invalid nested repetition operator", ssub(self.s, prev.opStart or opStart, self.i - 1))
            elseif c == 92 then
                node = self:atomEscape(flags, items)
            else
                local r, size = self:rune()
                self.i = self.i + size
                node = { t = "lit", r = r, fold = flags.i }
            end
            if node then items[#items + 1] = self:repeatable(node, flags) end
        end
    end
    alts[#alts + 1] = { t = "cat", list = items }
    self.depth = self.depth - 1
    if #alts == 1 then return alts[1] end
    return { t = "alt", list = alts }
end

local CHAR, CLASS, ANY, ANYNL, SPLIT, JMP, SAVE, MATCH, ASSERT = 1, 2, 3, 4, 5, 6, 7, 8, 9

local function compileNode(prog, node)
    local t = node.t
    local function emit(op, x, y, data)
        local n = #prog.op + 1
        prog.op[n], prog.x[n], prog.y[n], prog.data[n] = op, x or 0, y or 0, data
        return n
    end
    if t == "lit" then
        if node.fold then
            local f = U.SimpleFold(node.r)
            if f ~= node.r then
                emit(CLASS, 0, 0, { ranges = fold({ node.r, node.r }), tables = {}, neg = false })
                return
            end
        end
        emit(CHAR, node.r)
    elseif t == "class" then
        emit(CLASS, 0, 0, node)
    elseif t == "any" then
        emit(node.nl and ANYNL or ANY)
    elseif t == "assert" then
        emit(ASSERT, 0, 0, node.kind)
    elseif t == "cat" then
        for _, sub in ipairs(node.list) do compileNode(prog, sub) end
    elseif t == "alt" then
        local jumps = {}
        for k, sub in ipairs(node.list) do
            if k < #node.list then
                local split = emit(SPLIT)
                prog.x[split] = split + 1
                compileNode(prog, sub)
                jumps[#jumps + 1] = emit(JMP)
                prog.y[split] = #prog.op + 1
            else
                compileNode(prog, sub)
            end
        end
        for _, j in ipairs(jumps) do prog.x[j] = #prog.op + 1 end
    elseif t == "cap" then
        emit(SAVE, node.idx * 2)
        compileNode(prog, node.sub)
        emit(SAVE, node.idx * 2 + 1)
    elseif t == "rep" then
        local sub, min, max, greedy = node.sub, node.min, node.max, node.greedy
        for _ = 1, min do compileNode(prog, sub) end
        if max == -1 then
            local split = emit(SPLIT)
            compileNode(prog, sub)
            emit(JMP, split)
            local after = #prog.op + 1
            if greedy then prog.x[split], prog.y[split] = split + 1, after else prog.x[split], prog.y[split] = after, split + 1 end
        else
            local splits = {}
            for _ = min + 1, max do
                local split = emit(SPLIT)
                splits[#splits + 1] = split
                compileNode(prog, sub)
            end
            local after = #prog.op + 1
            for _, split in ipairs(splits) do
                if greedy then prog.x[split], prog.y[split] = split + 1, after else prog.x[split], prog.y[split] = after, split + 1 end
            end
        end
    end
end

local function size(node)
    local t = node.t
    if t == "cat" or t == "alt" then
        local n = 0
        for _, s in ipairs(node.list) do n = n + size(s) end
        return n + #node.list
    elseif t == "cap" then
        return size(node.sub) + 2
    elseif t == "rep" then
        local s = size(node.sub)
        local reps = node.max == -1 and node.min + 1 or node.max
        return s * math.max(reps, 1) + reps
    end
    return 1
end

function M.compile(expr)
    local p = newParser(expr)
    local ok, tree = pcall(function()
        local t = p:alternation({})
        if p:more() and p:peek() == 41 then fail("unexpected )", expr) end
        return t
    end)
    if not ok then
        if type(tree) == "table" and tree.regexp then
            local frag = tree.frag
            if tree.code == "missing closing )" or tree.code == "unexpected )" then frag = expr end
            return nil, 0, R.NILS, tree.code, frag
        end
        error(tree, 0)
    end
    if size(tree) > 100000 then return nil, 0, R.NILS, "expression too large", expr end
    local prog = { op = {}, x = {}, y = {}, data = {} }
    compileNode(prog, { t = "cap", idx = 0, sub = tree })
    prog.op[#prog.op + 1], prog.x[#prog.op + 1], prog.y[#prog.op + 1] = MATCH, 0, 0
    prog.x[#prog.op], prog.y[#prog.op] = 0, 0
    prog.ncap = p.ncap
    local names = {}
    for k = 1, p.ncap do names[k] = p.names[k] or "" end
    return R.opaque(prog), p.ncap, { names, 1, p.ncap, p.ncap }, "", ""
end

local function inRanges(ranges, r)
    local lo, hi = 1, #ranges / 2
    while lo <= hi do
        local mid = (lo + hi - (lo + hi) % 2) / 2
        local a, b = ranges[2 * mid - 1], ranges[2 * mid]
        if r < a then hi = mid - 1 elseif r > b then lo = mid + 1 else return true end
    end
    return false
end

local function classMatch(c, r)
    local hit = inRanges(c.ranges, r)
    if not hit then
        for _, t in ipairs(c.tables) do
            local h = t.table == "Any" or U.inTable(t.table, r)
            if t.neg then h = not h end
            if h then
                hit = true
                break
            end
        end
    end
    if c.neg then return not hit end
    return hit
end

local function isWord(c)
    return c and ((c >= 48 and c <= 57) or (c >= 65 and c <= 90) or (c >= 97 and c <= 122) or c == 95)
end

local function before(s, i)
    if i <= 1 then return nil end
    local c = sbyte(s, i - 1)
    if c < 0x80 then return c end
    local j = i - 1
    while j > 1 and j > i - 4 do
        local b = sbyte(s, j)
        if b < 0x80 or b >= 0xC0 then break end
        j = j - 1
    end
    local r, size = decode(s, j)
    if j + size ~= i then return 0xFFFD end
    return r
end

local function assertOk(kind, s, i, n)
    if kind == "bot" then return i == 1 end
    if kind == "eot" then return i == n + 1 end
    if kind == "bol" then return i == 1 or sbyte(s, i - 1) == 10 end
    if kind == "eol" then return i == n + 1 or sbyte(s, i) == 10 end
    local a = isWord(before(s, i) or -1)
    local b = isWord(i <= n and sbyte(s, i) or -1)
    if kind == "wb" then return a ~= b end
    return a == b
end

function M.match(handle, s, pos, ncap)
    local prog = R.unbox(handle)
    local op, X, Y, data = prog.op, prog.x, prog.y, prog.data
    local n = #s
    local nslots = 2 * prog.ncap
    local clist, nlist = { n = 0 }, { n = 0 }
    local onlist = {}
    local gen = 0
    local matched
    local stack = {}

    local function add(list, pc0, caps0, i, g)
        local sp = 1
        stack[1], stack[2] = pc0, caps0
        while sp > 0 do
            local pc, caps = stack[2 * sp - 1], stack[2 * sp]
            sp = sp - 1
            while true do
                if onlist[pc] == g then break end
                onlist[pc] = g
                local o = op[pc]
                if o == JMP then
                    pc = X[pc]
                elseif o == SPLIT then
                    sp = sp + 1
                    stack[2 * sp - 1], stack[2 * sp] = Y[pc], caps
                    pc = X[pc]
                elseif o == SAVE then
                    local slot = X[pc]
                    if slot < nslots then
                        local c = {}
                        for k = 1, nslots do c[k] = caps[k] end
                        c[slot + 1] = i - 1
                        caps = c
                    end
                    pc = pc + 1
                elseif o == ASSERT then
                    if not assertOk(data[pc], s, i, n) then break end
                    pc = pc + 1
                else
                    local k = list.n + 1
                    list.n = k
                    list[2 * k - 1], list[2 * k] = pc, caps
                    break
                end
            end
        end
    end

    local empty = {}
    for k = 1, nslots do empty[k] = -1 end
    local i = pos + 1
    gen = gen + 1
    add(clist, 1, empty, i, gen)
    local work = 0
    while clist.n > 0 or (not matched and i <= n) do
        work = work + clist.n + 1
        if work > 4096 then
            work = 0
            R.tick()
        end
        local r, size = -1, 1
        if i <= n then
            r = sbyte(s, i)
            if r >= 0x80 then r, size = decode(s, i) end
        end
        gen = gen + 1
        local g = gen
        nlist.n = 0
        for k = 1, clist.n do
            local pc, caps = clist[2 * k - 1], clist[2 * k]
            local o = op[pc]
            if o == MATCH then
                matched = caps
                break
            end
            if i <= n then
                local ok
                if o == CHAR then
                    ok = r == X[pc]
                elseif o == CLASS then
                    ok = classMatch(data[pc], r)
                elseif o == ANY then
                    ok = r ~= 10
                else
                    ok = o == ANYNL
                end
                if ok then add(nlist, pc + 1, caps, i + size, g) end
            end
        end
        if i > n then break end
        i = i + size
        if not matched then add(nlist, 1, empty, i, g) end
        clist, nlist = nlist, clist
    end
    if not matched then return R.NILS end
    local out = {}
    local want = 2 * ncap
    for k = 1, want do out[k] = matched[k] or -1 end
    return { out, 1, want, want }
end

function M.QuoteMeta(s)
    return (s:gsub("[\\%.%+%*%?%(%)|%[%]{}%^%$]", "\\%0"))
end

function M.decode(s, i) return decode(s, i + 1) end

function M.join(parts)
    local n = parts[3]
    if n == 0 then return "" end
    return concat(parts[1], "", parts[2], parts[2] + n - 1)
end

local function extract(str)
    if str == "" then return nil end
    local brace = false
    if sbyte(str, 1) == 123 then
        brace = true
        str = ssub(str, 2)
    end
    local i = 1
    while i <= #str do
        local r, size = decode(str, i)
        if not (U.IsLetter(r) or U.IsDigit(r) or r == 95) then break end
        i = i + size
    end
    if i == 1 then return nil end
    local name = ssub(str, 1, i - 1)
    if brace then
        if sbyte(str, i) ~= 125 then return nil end
        i = i + 1
    end
    local num = 0
    for k = 1, #name do
        local c = sbyte(name, k)
        if c < 48 or c > 57 or num >= 1e8 then
            num = -1
            break
        end
        num = num * 10 + c - 48
    end
    if sbyte(name, 1) == 48 and #name > 1 then num = -1 end
    return name, num, ssub(str, i)
end

function M.expand(template, s, m, names)
    local out = {}
    local arr, off, len = m[1], m[2], m[3]
    local narr, noff, nlen = names[1], names[2], names[3]
    local function group(k)
        if 2 * k + 1 < len and arr[off + 2 * k] >= 0 then
            out[#out + 1] = ssub(s, arr[off + 2 * k] + 1, arr[off + 2 * k + 1])
        end
    end
    while true do
        local d = sfind(template, "$", 1, true)
        if not d then break end
        out[#out + 1] = ssub(template, 1, d - 1)
        template = ssub(template, d + 1)
        if sbyte(template, 1) == 36 then
            out[#out + 1] = "$"
            template = ssub(template, 2)
        else
            local name, num, rest = extract(template)
            if not name then
                out[#out + 1] = "$"
            else
                template = rest
                if num >= 0 then
                    group(num)
                else
                    for k = 0, nlen - 1 do
                        if narr[noff + k] == name then
                            group(k)
                            break
                        end
                    end
                end
            end
        end
    end
    out[#out + 1] = template
    return concat(out)
end

return M
