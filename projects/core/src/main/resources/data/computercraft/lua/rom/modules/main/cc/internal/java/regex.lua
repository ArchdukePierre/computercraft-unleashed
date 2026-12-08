-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- java.util.regex for the Java runtime: Pattern and Matcher, on the shared
regular expression engine.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local J = require "cc.internal.java.rt"
local engine = require "cc.internal.managed.regex"
engine.fail = J.patternFail

local setmetatable, error = setmetatable, error
local sub, find, concat = string.sub, string.find, table.concat
local band = bit32.band

local function throw(c, msg) error(J.newEx(c, msg), 0) end

local CASE_INSENSITIVE, COMMENTS, MULTILINE, LITERAL, DOTALL = 2, 4, 8, 16, 32

local Pattern = J.class("java.util.regex.Pattern")
J.Pattern = Pattern

local function strip_comments(p)
    local out, i, n, in_class = {}, 1, #p, false
    while i <= n do
        local c = sub(p, i, i)
        if c == "\\" then
            out[#out + 1] = sub(p, i, i + 1)
            i = i + 2
        elseif in_class then
            if c == "]" then in_class = false end
            out[#out + 1] = c
            i = i + 1
        elseif c == "[" then
            in_class = true
            out[#out + 1] = c
            i = i + 1
        elseif c == "#" then
            local nl = find(p, "\n", i, true)
            i = nl and nl + 1 or n + 1
        elseif c == " " or c == "\t" or c == "\n" or c == "\r" or c == "\f" or c == "\v" then
            i = i + 1
        else
            out[#out + 1] = c
            i = i + 1
        end
    end
    return concat(out)
end

function Pattern.quote(s)
    if not find(s, "\\E", 1, true) then return "\\Q" .. s .. "\\E" end
    local out, current = { "\\Q" }, 1
    while true do
        local i = find(s, "\\E", current, true)
        if not i then break end
        out[#out + 1] = sub(s, current, i - 1)
        out[#out + 1] = "\\E\\\\E\\Q"
        current = i + 2
    end
    out[#out + 1] = sub(s, current)
    out[#out + 1] = "\\E"
    return concat(out)
end

function Pattern.quoteReplacement(s)
    if not find(s, "[\\$]") then return s end
    return (s:gsub("[\\$]", "\\%0"))
end

function Pattern.compile(regex, flags)
    if regex == nil then error(J.npe(), 0) end
    local source = regex
    if band(flags, LITERAL) ~= 0 then
        source = Pattern.quote(regex)
    elseif band(flags, COMMENTS) ~= 0 then
        source = strip_comments(regex)
    end
    local opts
    if band(flags, CASE_INSENSITIVE + MULTILINE + DOTALL) ~= 0 then
        opts = {
            icase = band(flags, CASE_INSENSITIVE) ~= 0,
            multiline = band(flags, MULTILINE) ~= 0,
            dotall = band(flags, DOTALL) ~= 0,
        }
    end
    local re = engine.compile(source, opts)
    return setmetatable({ src = regex, fl = flags, re = re, opts = opts, source = source }, Pattern)
end

function Pattern.matchesStatic(regex, input)
    return J.Matcher.matches(J.Matcher.new(Pattern.compile(regex, 0), input))
end
function Pattern.pattern(p) return p.src end
function Pattern.toString(p) return p.src end
function Pattern.flags(p) return p.fl end

local function to_array(list)
    local t = {}
    for i = 1, #list do t[i - 1] = list[i] end
    return J.arr("[Ljava.lang.String;", t, #list)
end

function Pattern.split(p, input, limit) return to_array(engine.split(input, p.source, limit, p.opts)) end
function Pattern.splitAsStream(p, input) return J.Stream.of(to_array(engine.split(input, p.source, 0, p.opts))) end
function Pattern.asPredicate(p)
    return function(s) return J.Matcher.find(J.Matcher.new(p, s)) end
end
function Pattern.asMatchPredicate(p)
    return function(s) return J.Matcher.matches(J.Matcher.new(p, s)) end
end

J.setup(Pattern, nil, { J.Serializable }, { kind = "class", name = "Pattern" })

local Matcher = J.class("java.util.regex.Matcher")
J.Matcher = Matcher

function Matcher.reset(m)
    m.first, m.last, m.append, m.caps = -1, 0, 0, nil
    m.from, m.to, m.rtext = 0, #m.text, m.text
    return m
end
function Matcher.new(p, input)
    if input == nil then error(J.npe(), 0) end
    return Matcher.reset(setmetatable({ pat = p, text = input }, Matcher))
end
function Matcher.resetInput(m, input)
    if input == nil then error(J.npe(), 0) end
    m.text = input
    return Matcher.reset(m)
end
function Matcher.pattern(m) return m.pat end

local function no_match(m)
    m.first, m.caps = -1, nil
    return false
end

local function search(m, start)
    local ms, me, caps = engine.exec(m.pat.re, m.rtext, start - m.from + 1)
    if not ms then return no_match(m) end
    m.first, m.last, m.caps = ms - 1 + m.from, me - 1 + m.from, caps
    return true
end

function Matcher.find(m)
    local index = m.last
    if index == m.first then index = index + 1 end
    if index < m.from then index = m.from end
    if index > m.to then return no_match(m) end
    return search(m, index)
end
function Matcher.findFrom(m, start)
    if start < 0 or start > #m.text then throw(J.IndexOutOfBoundsException, "Illegal start index") end
    Matcher.reset(m)
    return search(m, start)
end

local function anchored(m, whole)
    local e, caps = engine.match_at(m.pat.re, m.rtext, 1, whole)
    if not e then return no_match(m) end
    m.first, m.last, m.caps = m.from, e - 1 + m.from, caps
    return true
end
function Matcher.matches(m) return anchored(m, true) end
function Matcher.lookingAt(m) return anchored(m, false) end

local function check_group(m, g)
    if g < 0 or g > m.pat.re.ngroups then throw(J.IndexOutOfBoundsException, "No group " .. g) end
end
local function named(m, name)
    local g = m.pat.re.names[name]
    if not g then throw(J.IllegalArgumentException, "No group with name <" .. name .. ">") end
    return g
end

function Matcher.group(m)
    if m.first < 0 then throw(J.IllegalStateException, "No match found") end
    return sub(m.text, m.first + 1, m.last)
end
function Matcher.groupAt(m, g)
    if m.first < 0 then throw(J.IllegalStateException, "No match found") end
    check_group(m, g)
    if g == 0 then return sub(m.text, m.first + 1, m.last) end
    local cs, ce = m.caps[2 * g - 1], m.caps[2 * g]
    if not cs then return nil end
    return sub(m.rtext, cs, ce - 1)
end
function Matcher.groupNamed(m, name)
    if m.first < 0 then throw(J.IllegalStateException, "No match found") end
    return Matcher.groupAt(m, named(m, name))
end
function Matcher.groupCount(m) return m.pat.re.ngroups end

function Matcher.start(m)
    if m.first < 0 then throw(J.IllegalStateException, "No match available") end
    return m.first
end
function Matcher.startGroup(m, g)
    if m.first < 0 then throw(J.IllegalStateException, "No match available") end
    check_group(m, g)
    if g == 0 then return m.first end
    local cs = m.caps[2 * g - 1]
    return cs and cs - 1 + m.from or -1
end
function Matcher.startNamed(m, name) return Matcher.startGroup(m, named(m, name)) end
function Matcher.end_(m)
    if m.first < 0 then throw(J.IllegalStateException, "No match available") end
    return m.last
end
function Matcher.endGroup(m, g)
    if m.first < 0 then throw(J.IllegalStateException, "No match available") end
    check_group(m, g)
    if g == 0 then return m.last end
    local ce = m.caps[2 * g]
    return ce and ce - 1 + m.from or -1
end
function Matcher.endNamed(m, name) return Matcher.endGroup(m, named(m, name)) end

function Matcher.appendReplacement(m, sb, repl)
    if m.first < 0 then throw(J.IllegalStateException, "No match available") end
    if repl == nil then error(J.npe(), 0) end
    local text = engine.expand(repl, m.rtext, m.first - m.from + 1, m.last - m.from + 1, m.caps, m.pat.re, "java")
    sb:append(sub(m.text, m.append + 1, m.first))
    sb:append(text)
    m.append = m.last
    return m
end
function Matcher.appendTail(m, sb)
    sb:append(sub(m.text, m.append + 1))
    return sb
end

local function replace(m, f, first_only)
    Matcher.reset(m)
    if not Matcher.find(m) then return m.text end
    local sb = J.StringBuilder.new()
    repeat
        Matcher.appendReplacement(m, sb, f(m))
    until first_only or not Matcher.find(m)
    Matcher.appendTail(m, sb)
    return sb:toString()
end
function Matcher.replaceAll(m, repl)
    if repl == nil then error(J.npe(), 0) end
    return replace(m, function() return repl end, false)
end
function Matcher.replaceAllFn(m, f) return replace(m, f, false) end
function Matcher.replaceFirst(m, repl)
    if repl == nil then error(J.npe(), 0) end
    return replace(m, function() return repl end, true)
end
function Matcher.replaceFirstFn(m, f) return replace(m, f, true) end

local MatchResultImpl = J.class("java.util.regex.Matcher$ImmutableMatchResult")
J.MatchResultImpl = MatchResultImpl
for _, name in ipairs({ "group", "groupAt", "groupNamed", "groupCount", "start", "startGroup", "startNamed", "end_",
    "endGroup", "endNamed", }) do
    MatchResultImpl[name] = Matcher[name]
end

function Matcher.toMatchResult(m)
    local caps
    if m.caps then
        caps = {}
        for k, v in pairs(m.caps) do caps[k] = v end
    end
    return setmetatable({ pat = m.pat, text = m.text, rtext = m.rtext, from = m.from, first = m.first, last = m.last, caps = caps },
        MatchResultImpl)
end
function Matcher.results(m)
    local list = {}
    while Matcher.find(m) do list[#list + 1] = Matcher.toMatchResult(m) end
    local t = {}
    for i = 1, #list do t[i - 1] = list[i] end
    return J.Stream.of(J.arr("[Ljava.util.regex.MatchResult;", t, #list))
end
function Matcher.hitEnd(m) return m.first < 0 or m.last >= m.to end
function Matcher.usePattern(m, p)
    if p == nil then throw(J.IllegalArgumentException, "Pattern cannot be null") end
    m.pat = p
    if m.first >= 0 then m.caps = {} end
    return m
end
function Matcher.region(m, s, e)
    if s < 0 or s > #m.text then throw(J.IndexOutOfBoundsException, "start") end
    if e < 0 or e > #m.text then throw(J.IndexOutOfBoundsException, "end") end
    if s > e then throw(J.IndexOutOfBoundsException, "start > end") end
    Matcher.reset(m)
    m.from, m.to, m.rtext = s, e, sub(m.text, s + 1, e)
    return m
end
function Matcher.regionStart(m) return m.from end
function Matcher.regionEnd(m) return m.to end
function Matcher.toString(m)
    return "java.util.regex.Matcher[pattern=" .. m.pat.src .. " region=" .. m.from .. "," .. m.to .. " lastmatch="
        .. (m.first >= 0 and Matcher.group(m) or "") .. "]"
end

J.setup(Matcher, nil, { J.MatchResult }, { kind = "class", name = "Matcher" })
J.setup(MatchResultImpl, nil, { J.MatchResult }, { kind = "class", name = "ImmutableMatchResult" })

return J
