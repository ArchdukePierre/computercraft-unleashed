-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- A backtracking regular expression engine with Java and .NET syntax (the
common parts): classes, groups, alternation, greedy and lazy quantifiers,
anchors, word boundaries, back references and lookahead.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local byte, sub, lower, upper, concat = string.byte, string.sub, string.lower, string.upper, table.concat

local M = {}

local breathe = require("cc.internal.lang_breathe").breathe
local steps = 0

M.fail = function(msg) error(msg, 0) end

local function class_test(name)
    if name == "d" then return function(c) return c >= 48 and c <= 57 end end
    if name == "w" then return function(c) return c >= 48 and c <= 57 or c >= 65 and c <= 90 or c >= 97 and c <= 122 or c == 95 end end
    if name == "s" then return function(c) return c == 32 or c >= 9 and c <= 13 end end
    if name == "D" then return function(c) return not (c >= 48 and c <= 57) end end
    if name == "W" then return function(c) return not (c >= 48 and c <= 57 or c >= 65 and c <= 90 or c >= 97 and c <= 122 or c == 95) end end
    if name == "S" then return function(c) return not (c == 32 or c >= 9 and c <= 13) end end
    return nil
end

local posix = {
    Lower = function(c) return c >= 97 and c <= 122 end,
    Upper = function(c) return c >= 65 and c <= 90 end,
    Alpha = function(c) return c >= 65 and c <= 90 or c >= 97 and c <= 122 end,
    Digit = function(c) return c >= 48 and c <= 57 end,
    Alnum = function(c) return c >= 48 and c <= 57 or c >= 65 and c <= 90 or c >= 97 and c <= 122 end,
    Punct = function(c) return c >= 33 and c <= 47 or c >= 58 and c <= 64 or c >= 91 and c <= 96 or c >= 123 and c <= 126 end,
    Space = function(c) return c == 32 or c >= 9 and c <= 13 end,
    Blank = function(c) return c == 32 or c == 9 end,
    XDigit = function(c) return c >= 48 and c <= 57 or c >= 65 and c <= 70 or c >= 97 and c <= 102 end,
    Cntrl = function(c) return c < 32 or c == 127 end,
    Print = function(c) return c >= 32 and c <= 126 end,
    Graph = function(c) return c >= 33 and c <= 126 end,
    ASCII = function(c) return c < 128 end,
}
posix.L = function(c) return c >= 65 and c <= 90 or c >= 97 and c <= 122 or c >= 0xC0 and c ~= 0xD7 and c ~= 0xF7 end
posix.IsAlphabetic = posix.L
posix.IsLetter = posix.L
posix.Lu = posix.Upper
posix.Ll = posix.Lower
posix.N = posix.Digit
posix.Nd = posix.Digit
posix.IsDigit = posix.Digit
posix.P = posix.Punct
posix.Z = posix.Space

local Parser = {}
Parser.__index = Parser

local function parse(pattern, flags)
    local p = setmetatable({
        s = pattern, i = 1, ngroups = 0, icase = flags and flags.icase or false, names = {},
        multiline = flags and flags.multiline or false, dotall = flags and flags.dotall or false,
        net = flags and flags.net or false,
    }, Parser)
    local node = p:alt()
    if p.i <= #pattern then
        M.fail("Unmatched closing ')' near index " .. (p.i - 1))
    end
    return node, p.ngroups, p.names
end

function Parser:peek() return sub(self.s, self.i, self.i) end
function Parser:next()
    local c = sub(self.s, self.i, self.i)
    self.i = self.i + 1
    return c
end

function Parser:alt()
    local alts = { self:seq() }
    while self:peek() == "|" do
        self.i = self.i + 1
        alts[#alts + 1] = self:seq()
    end
    if #alts == 1 then return alts[1] end
    return { t = "alt", alts = alts }
end

function Parser:seq()
    local items = {}
    while self.i <= #self.s do
        local c = self:peek()
        if c == "|" or c == ")" then break end
        local atom = self:atom()
        if atom then
            atom = self:quantify(atom)
            items[#items + 1] = atom
        end
    end
    return { t = "seq", items = items }
end

function Parser:quantify(atom)
    local c = self:peek()
    local min, max
    if c == "*" then
        min, max = 0, math.huge
    elseif c == "+" then
        min, max = 1, math.huge
    elseif c == "?" then
        min, max = 0, 1
    elseif c == "{" then
        local s, e, a, comma, b = self.s:find("^{(%d*)(,?)(%d*)}", self.i)
        if not s or a == "" then return atom end
        min = tonumber(a)
        max = comma == "" and min or (b == "" and math.huge or tonumber(b))
        self.i = e
    else
        return atom
    end
    self.i = self.i + 1
    local lazy = false
    if self:peek() == "?" then
        lazy = true
        self.i = self.i + 1
    elseif self:peek() == "+" then
        self.i = self.i + 1
    end
    if atom.t == "start" or atom.t == "end" then return atom end
    return self:quantify({ t = "rep", node = atom, min = min, max = max, lazy = lazy })
end

function Parser:char_node(code)
    if self.icase then
        local lc, uc = byte(lower(string.char(code))), byte(upper(string.char(code)))
        if lc ~= uc then return { t = "set", test = function(c) return c == lc or c == uc end } end
    end
    return { t = "char", c = code }
end

function Parser:escape_char(c)
    local map = { t = 9, n = 10, r = 13, f = 12, a = 7, e = 27, ["0"] = 0 }
    if map[c] then return map[c] end
    return byte(c)
end

function Parser:atom()
    local c = self:next()
    if c == "." then
        if self.dotall then return { t = "set", test = function() return true end } end
        if self.net then return { t = "set", test = function(x) return x ~= 10 end } end
        return { t = "set", test = function(x) return x ~= 10 and x ~= 13 and x ~= 133 end }
    elseif c == "^" then
        return { t = "start", ml = self.multiline }
    elseif c == "$" then
        return { t = "end", ml = self.multiline }
    elseif c == "(" then
        local capture, name, look = true, nil, nil
        if self:peek() == "?" then
            self.i = self.i + 1
            local k = self:next()
            if k == ":" then
                capture = false
            elseif k == "=" or k == "!" then
                look = k
                capture = false
            elseif k == "<" and (self:peek() == "=" or self:peek() == "!") then
                look = "<" .. self:next()
                capture = false
            elseif k == "<" or k == "P" or k == "'" then
                if k == "P" then self.i = self.i + 1 end
                local s, e, n = self.s:find("^([%w_]+)[>']", self.i)
                if not s then M.fail("named capturing group is missing trailing '>'") end
                name = n
                self.i = e + 1
            elseif k == "i" or k == "-" or k == "s" or k == "m" or k == "x" or k == "u" then
                self.i = self.i - 1
                local s, e, fl = self.s:find("^([imsxu%-]+)%)", self.i)
                if s then
                    local on = fl:match("^[^%-]*")
                    if on:find("i") then self.icase = true end
                    if on:find("m") then self.multiline = true end
                    if on:find("s") then self.dotall = true end
                    self.i = e + 1
                    return nil
                end
                local s2, e2, fl2 = self.s:find("^([imsxu%-]+):", self.i)
                if s2 then
                    local on = fl2:match("^[^%-]*")
                    if on:find("i") then self.icase = true end
                    if on:find("m") then self.multiline = true end
                    if on:find("s") then self.dotall = true end
                    self.i = e2 + 1
                    capture = false
                else
                    M.fail("Unknown inline modifier")
                end
            else
                M.fail("Unknown group type")
            end
        end
        local idx
        if capture then
            self.ngroups = self.ngroups + 1
            idx = self.ngroups
            if name then self.names[name] = idx end
        end
        local inner = self:alt()
        if self:next() ~= ")" then M.fail("Unclosed group near index " .. (#self.s)) end
        if look then return { t = "look", node = inner, neg = look:sub(-1) == "!", behind = look:sub(1, 1) == "<" } end
        return { t = "group", idx = idx, node = inner }
    elseif c == "[" then
        return self:set()
    elseif c == "\\" then
        local e = self:next()
        if e == "" then M.fail("Unexpected internal error") end
        local test = class_test(e)
        if test then return { t = "set", test = test } end
        if e == "b" then return { t = "wordb", neg = false } end
        if e == "B" then return { t = "wordb", neg = true } end
        if e == "A" then return { t = "start", abs = true } end
        if e == "z" or e == "Z" then return { t = "end", abs = true } end
        if e == "G" then return { t = "start" } end
        if e:match("%d") and e ~= "0" then
            local n = e
            while self:peek():match("^%d$") and tonumber(n .. self:peek()) <= self.ngroups do n = n .. self:next() end
            return { t = "backref", n = tonumber(n) }
        end
        if e == "k" then
            local s, en, name = self.s:find("^<([%w_]+)>", self.i)
            if s then
                self.i = en + 1
                return { t = "backref", name = name }
            end
        end
        if e == "p" or e == "P" then
            local name
            if self:peek() == "{" then
                local s, en, n = self.s:find("^{(%w+)}", self.i)
                if not s then M.fail("Unclosed character family") end
                name = n:gsub("^Is", "Is")
                self.i = en + 1
            else
                name = self:next()
            end
            local f = posix[name] or posix[name:gsub("^Is", "")] or posix.L
            if e == "P" then return { t = "set", test = function(x) return not f(x) end } end
            return { t = "set", test = f }
        end
        if e == "x" then
            local hex = self.s:match("^%x%x", self.i)
            if hex then
                self.i = self.i + 2
                return self:char_node(tonumber(hex, 16))
            end
        end
        if e == "u" then
            local hex = self.s:match("^%x%x%x%x", self.i)
            if hex then
                self.i = self.i + 4
                return self:char_node(tonumber(hex, 16) % 256)
            end
        end
        if e == "Q" then
            local close = self.s:find("\\E", self.i, true)
            local lit = sub(self.s, self.i, (close or #self.s + 1) - 1)
            self.i = close and close + 2 or #self.s + 1
            local items = {}
            for k = 1, #lit do items[k] = self:char_node(byte(lit, k)) end
            return { t = "seq", items = items }
        end
        return self:char_node(self:escape_char(e))
    elseif c == "*" or c == "+" or c == "?" then
        M.fail("Dangling meta character '" .. c .. "' near index " .. (self.i - 2))
    elseif c == "{" and self.s:find("^%d", self.i) then
        M.fail("Illegal repetition near index " .. (self.i - 2))
    end
    return self:char_node(byte(c))
end

function Parser:set()
    local neg = false
    if self:peek() == "^" then
        neg = true
        self.i = self.i + 1
    end
    local tests = {}
    local first = true
    while true do
        local c = self:next()
        if c == "" then M.fail("Unclosed character class near index " .. (#self.s - 1)) end
        if c == "]" and not first then break end
        first = false
        local lo
        if c == "[" then
            local inner = self:set()
            tests[#tests + 1] = function(x) return inner.test(x) end
        elseif c == "&" and self:peek() == "&" then
            self.i = self.i + 1
            local rest = self:set_rest()
            local prev = tests
            tests = {
                function(x)
                    local any = false
                    for _, t in ipairs(prev) do
                        if t(x) then
                            any = true
                            break
                        end
                    end
                    return any and rest(x)
                end,
            }
            break
        elseif c == "\\" then
            local e = self:next()
            local test = class_test(e)
            if test then
                tests[#tests + 1] = test
            elseif e == "p" or e == "P" then
                local name
                if self:peek() == "{" then
                    local s, en, n = self.s:find("^{(%w+)}", self.i)
                    if not s then M.fail("Unclosed character family") end
                    name = n
                    self.i = en + 1
                else
                    name = self:next()
                end
                local f = posix[name] or posix[name:gsub("^Is", "")] or posix.L
                if e == "P" then tests[#tests + 1] = function(x) return not f(x) end else tests[#tests + 1] = f end
            else
                lo = self:escape_char(e)
            end
        else
            lo = byte(c)
        end
        if lo then
            if self:peek() == "-" and sub(self.s, self.i + 1, self.i + 1) ~= "]" and sub(self.s, self.i + 1, self.i + 1) ~= "" then
                self.i = self.i + 1
                local hc = self:next()
                local hi
                if hc == "\\" then hi = self:escape_char(self:next()) else hi = byte(hc) end
                if hi < lo then M.fail("Illegal character range near index " .. (self.i - 2)) end
                local a, b = lo, hi
                if self.icase then
                    tests[#tests + 1] = function(x)
                        local l, u = byte(lower(string.char(x))), byte(upper(string.char(x)))
                        return l >= a and l <= b or u >= a and u <= b
                    end
                else
                    tests[#tests + 1] = function(x) return x >= a and x <= b end
                end
            else
                local v = lo
                if self.icase then
                    local l, u = byte(lower(string.char(v))), byte(upper(string.char(v)))
                    tests[#tests + 1] = function(x) return x == l or x == u end
                else
                    tests[#tests + 1] = function(x) return x == v end
                end
            end
        end
    end
    local n = #tests
    local test = function(x)
        for k = 1, n do
            if tests[k](x) then return not neg end
        end
        return neg
    end
    return { t = "set", test = test }
end

function Parser:set_rest()
    self.i = self.i - 0
    local save = self.i
    local inner
    if self:peek() == "[" then
        self.i = self.i + 1
        inner = self:set()
        if self:peek() == "]" then self.i = self.i + 1 end
    else
        self.i = save - 1
        self.s = sub(self.s, 1, save - 1) .. "[" .. sub(self.s, save)
        self.i = save + 1
        inner = self:set()
        if self:peek() == "]" then self.i = self.i + 1 end
    end
    return inner.test
end

local function is_word(c) return c and (c >= 48 and c <= 57 or c >= 65 and c <= 90 or c >= 97 and c <= 122 or c == 95) end

local match

local function match_seq(items, idx, s, pos, caps, k)
    if idx > #items then return k(pos) end
    return match(items[idx], s, pos, caps, function(p) return match_seq(items, idx + 1, s, p, caps, k) end)
end

local function single(node, s, pos)
    local c = byte(s, pos)
    if not c then return false end
    if node.t == "char" then return c == node.c end
    return node.test(c)
end

match = function(node, s, pos, caps, k)
    steps = steps + 1
    if steps > 2048 then
        steps = 0
        breathe()
    end
    local t = node.t
    if t == "char" or t == "set" then
        if single(node, s, pos) then return k(pos + 1) end
        return false
    elseif t == "seq" then
        return match_seq(node.items, 1, s, pos, caps, k)
    elseif t == "alt" then
        for _, a in ipairs(node.alts) do
            local r = match(a, s, pos, caps, k)
            if r then return r end
        end
        return false
    elseif t == "group" then
        local idx = node.idx
        if not idx then return match(node.node, s, pos, caps, k) end
        local old_s, old_e = caps[2 * idx - 1], caps[2 * idx]
        local r = match(node.node, s, pos, caps, function(p)
            local ps, pe = caps[2 * idx - 1], caps[2 * idx]
            caps[2 * idx - 1], caps[2 * idx] = pos, p
            local r2 = k(p)
            if not r2 then caps[2 * idx - 1], caps[2 * idx] = ps, pe end
            return r2
        end)
        if not r then caps[2 * idx - 1], caps[2 * idx] = old_s, old_e end
        return r
    elseif t == "rep" then
        local inner, min, max = node.node, node.min, node.max
        if inner.t == "char" or inner.t == "set" then
            local n = 0
            while n < max and single(inner, s, pos + n) do n = n + 1 end
            if n < min then return false end
            if node.lazy then
                for m = min, n do
                    local r = k(pos + m)
                    if r then return r end
                end
            else
                for m = n, min, -1 do
                    local r = k(pos + m)
                    if r then return r end
                end
            end
            return false
        end
        local function try(count, p)
            if node.lazy then
                if count >= min then
                    local r = k(p)
                    if r then return r end
                end
                if count < max then
                    return match(inner, s, p, caps, function(np)
                        if np == p and count >= min then return false end
                        return try(count + 1, np)
                    end)
                end
                return false
            end
            if count < max then
                local r = match(inner, s, p, caps, function(np)
                    if np == p then return false end
                    return try(count + 1, np)
                end)
                if r then return r end
            end
            if count >= min then return k(p) end
            return false
        end
        return try(0, pos)
    elseif t == "start" then
        if pos == 1 then return k(pos) end
        if node.ml and pos <= #s then
            local p = byte(s, pos - 1)
            if p == 10 or p == 133 or p == 13 and byte(s, pos) ~= 10 then return k(pos) end
        end
        return false
    elseif t == "end" then
        if pos == #s + 1 or not node.abs and pos == #s and byte(s, pos) == 10 then return k(pos) end
        if node.ml then
            local c = byte(s, pos)
            if c == 13 or c == 133 or c == 10 and byte(s, pos - 1) ~= 13 then return k(pos) end
        end
        return false
    elseif t == "wordb" then
        local a, b = is_word(byte(s, pos - 1)), is_word(byte(s, pos))
        local at = (a and not b) or (b and not a)
        if node.neg then at = not at end
        if at then return k(pos) end
        return false
    elseif t == "backref" then
        local idx = node.n or caps.names and caps.names[node.name]
        local cs, ce = caps[2 * idx - 1], caps[2 * idx]
        if not cs then return false end
        local text = sub(s, cs, ce - 1)
        if sub(s, pos, pos + #text - 1) == text then return k(pos + #text) end
        return false
    elseif t == "look" then
        local ok
        if node.behind then
            ok = false
            for start = pos, 1, -1 do
                if match(node.node, s, start, caps, function(p) return p == pos end) then
                    ok = true
                    break
                end
            end
        else
            ok = match(node.node, s, pos, caps, function() return true end) and true or false
        end
        if node.neg then ok = not ok end
        if ok then return k(pos) end
        return false
    end
    return false
end

local cache, cache_count = {}, 0

function M.compile(pattern, flags)
    local key = pattern
    if flags then
        key = key .. "\0" .. (flags.icase and "i" or "") .. (flags.multiline and "m" or "") .. (flags.dotall and "s" or "")
            .. (flags.net and "n" or "")
    end
    local c = cache[key]
    if c then return c end
    M.current = pattern
    local node, ngroups, names = parse(pattern, flags)
    c = { node = node, ngroups = ngroups, names = names, pattern = pattern }
    if cache_count > 64 then
        cache, cache_count = {}, 0
    end
    cache[key] = c
    cache_count = cache_count + 1
    return c
end

function M.exec(re, s, init)
    for pos = init, #s + 1 do
        local caps = { names = re.names }
        local e = match(re.node, s, pos, caps, function(p) return p end)
        if e then return pos, e, caps end
    end
    return nil
end

function M.match_at(re, s, pos, whole)
    local caps = { names = re.names }
    local e = match(re.node, s, pos, caps, function(p)
        if whole and p ~= #s + 1 then return false end
        return p
    end)
    if e then return e, caps end
    return nil
end

function M.fullmatch(re, s)
    local caps = { names = re.names }
    local e = match(re.node, s, 1, caps, function(p) if p == #s + 1 then return p end return false end)
    if e then return caps end
    return nil
end

function M.matches(s, pattern) return M.fullmatch(M.compile(pattern), s) ~= nil end

local function expand(repl, s, ms, me, caps, re, dialect)
    local out = {}
    local i = 1
    local n = #repl
    while i <= n do
        local c = sub(repl, i, i)
        if c == "\\" and dialect == "java" then
            out[#out + 1] = sub(repl, i + 1, i + 1)
            i = i + 2
        elseif c == "$" then
            local nxt = sub(repl, i + 1, i + 1)
            if nxt == "{" then
                local close = repl:find("}", i, true)
                local name = sub(repl, i + 2, (close or n + 1) - 1)
                local idx = tonumber(name) or re.names[name]
                if not idx then M.fail("No group with name {" .. name .. "}") end
                local cs, ce = caps[2 * idx - 1], caps[2 * idx]
                if cs then out[#out + 1] = sub(s, cs, ce - 1) end
                i = (close or n) + 1
            elseif nxt:match("%d") then
                local j = i + 1
                local num = tonumber(nxt)
                while j + 1 <= n and sub(repl, j + 1, j + 1):match("%d") and tonumber(sub(repl, i + 1, j + 1)) <= re.ngroups do
                    j = j + 1
                    num = tonumber(sub(repl, i + 1, j))
                end
                if num == 0 then
                    out[#out + 1] = sub(s, ms, me - 1)
                elseif num > re.ngroups then
                    if dialect == "java" then M.fail("No group " .. num) end
                    out[#out + 1] = sub(repl, i, j)
                else
                    local cs, ce = caps[2 * num - 1], caps[2 * num]
                    if cs then out[#out + 1] = sub(s, cs, ce - 1) end
                end
                i = j + 1
            elseif nxt == "$" and dialect ~= "java" then
                out[#out + 1] = "$"
                i = i + 2
            elseif dialect == "java" then
                M.fail("Illegal group reference")
            else
                out[#out + 1] = "$"
                i = i + 1
            end
        else
            out[#out + 1] = c
            i = i + 1
        end
    end
    return concat(out)
end

M.expand = expand

function M.replace(s, pattern, repl, first_only, dialect, flags)
    local re = M.compile(pattern, flags)
    local out = {}
    local pos = 1
    local init = 1
    local count = 0
    while init <= #s + 1 do
        local ms, me, caps = M.exec(re, s, init)
        if not ms then break end
        out[#out + 1] = sub(s, pos, ms - 1)
        if type(repl) == "function" then
            out[#out + 1] = repl(ms, me, caps)
        else
            out[#out + 1] = expand(repl, s, ms, me, caps, re, dialect)
        end
        pos = me
        count = count + 1
        if me == ms then
            if ms <= #s then out[#out + 1] = sub(s, ms, ms) end
            pos = ms + 1
            init = ms + 1
        else
            init = me
        end
        if first_only then break end
    end
    out[#out + 1] = sub(s, pos)
    return concat(out), count
end

local special = {}
for ch in ("\\.[]{}()<>*+-=!?^$|"):gmatch(".") do special[ch] = true end

function M.split(s, pattern, limit, flags)
    local list = {}
    local literal
    if flags then
        literal = nil
    elseif #pattern == 1 and not special[pattern] then
        literal = pattern
    elseif #pattern == 2 and sub(pattern, 1, 1) == "\\" and not sub(pattern, 2, 2):match("[%w]") then
        literal = sub(pattern, 2, 2)
    end
    local re = not literal and M.compile(pattern, flags) or nil
    local index = 1
    local init = 1
    while init <= #s + 1 do
        local ms, me
        if literal then
            ms = s:find(literal, init, true)
            if ms then me = ms + 1 end
        else
            ms, me = M.exec(re, s, init)
        end
        if not ms then break end
        if limit <= 0 or #list < limit - 1 then
            if not (index == 1 and ms == 1 and me == 1) then
                list[#list + 1] = sub(s, index, ms - 1)
                index = me
            end
        else
            break
        end
        if me == ms then init = ms + 1 else init = me end
    end
    if index == 1 then return { s } end
    list[#list + 1] = sub(s, index)
    if limit == 0 then
        while #list > 0 and list[#list] == "" do list[#list] = nil end
    end
    return list
end

return M
