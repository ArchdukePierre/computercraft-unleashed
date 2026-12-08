-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Input for the Java runtime: System.in, Scanner and BufferedReader, which
read lines with the computer's read(); and in-memory writers.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local J = require "cc.internal.java.rt"
local int64 = J.int64

local setmetatable, tonumber, type = setmetatable, tonumber, type
local sub, find, byte, lower, match = string.sub, string.find, string.byte, string.lower, string.match

local function throw(c, msg) error(J.newEx(c, msg), 0) end

local Input = {}
Input.__index = Input

local function new_input(text)
    local eof = text ~= nil
    return setmetatable({ buf = text or "", pos = 1, eof = eof }, Input)
end

function Input:more()
    if self.pos <= #self.buf then return true end
    if self.eof then return false end
    local line = read()
    if line == nil then
        self.eof = true
        return false
    end
    self.buf = sub(self.buf, self.pos) .. line .. "\n"
    self.pos = 1
    return true
end

function Input:line()
    while true do
        local nl = find(self.buf, "\n", self.pos, true)
        if nl then
            local s = sub(self.buf, self.pos, nl - 1)
            self.pos = nl + 1
            if sub(s, -1) == "\r" then s = sub(s, 1, -2) end
            return s
        end
        if self.eof or not self:more_line() then
            if self.pos <= #self.buf then
                local s = sub(self.buf, self.pos)
                self.pos = #self.buf + 1
                return s
            end
            return nil
        end
    end
end

function Input:more_line()
    if self.eof then return false end
    local line = read()
    if line == nil then
        self.eof = true
        return false
    end
    self.buf = sub(self.buf, self.pos) .. line .. "\n"
    self.pos = 1
    return true
end

local function is_ws(c) return c == 32 or c >= 9 and c <= 13 end

function Input:skip_ws()
    while true do
        local buf, pos = self.buf, self.pos
        while pos <= #buf and is_ws(byte(buf, pos)) do pos = pos + 1 end
        self.pos = pos
        if pos <= #buf then return true end
        if not self:more_line() then return false end
    end
end

function Input:peek_token()
    if not self:skip_ws() then return nil end
    local s, e = find(self.buf, "^[^%s]+", self.pos)
    if not s then return nil end
    return sub(self.buf, s, e), e
end

function Input:token()
    local tok, e = self:peek_token()
    if tok then self.pos = e + 1 end
    return tok
end

local stdin = new_input(nil)
J.stdinBuffer = stdin

function J.stdinRead()
    if not stdin:more() then return -1 end
    local c = byte(stdin.buf, stdin.pos)
    stdin.pos = stdin.pos + 1
    return c
end
J.stdin = setmetatable({}, { __index = function() return nil end })

local Scanner = J.class("java.util.Scanner")
J.Scanner = Scanner

function Scanner.init(self)
    self.input = stdin
    return self
end
function Scanner.initString(self, s)
    self.input = new_input(s)
    return self
end
local function check_open(self)
    if self.closed then throw(J.IllegalStateException, "Scanner closed") end
end
local function next_token(self)
    check_open(self)
    local tok = self.input:token()
    if tok == nil then throw(J.NoSuchElementException, nil) end
    return tok
end
local function peek(self)
    check_open(self)
    return self.input:peek_token()
end

local function parse_int(tok, min, max)
    if not match(tok, "^[+-]?%d+$") then return nil, false end
    local v = int64.parse(tok, 10)
    if v == nil or type(v) ~= "number" or v < min or v > max then return nil, true end
    return v, true
end

local function int_of(self, min, max)
    check_open(self)
    local tok = peek(self)
    if tok == nil then throw(J.NoSuchElementException, nil) end
    local v, shape = parse_int(tok, min, max)
    if v == nil then
        if shape then throw(J.InputMismatchException, "For input string: \"" .. tok .. "\"") end
        throw(J.InputMismatchException, nil)
    end
    self.input:token()
    return v
end

function Scanner.nextInt(self) return int_of(self, -2147483648, 2147483647) end
function Scanner.nextShort(self) return int_of(self, -32768, 32767) end
function Scanner.nextByte(self) return int_of(self, -128, 127) end
function Scanner.nextLong(self)
    check_open(self)
    local tok = peek(self)
    if tok == nil then throw(J.NoSuchElementException, nil) end
    if not match(tok, "^[+-]?%d+$") then throw(J.InputMismatchException, nil) end
    local v = int64.parse(tok, 10)
    if v == nil then throw(J.InputMismatchException, "For input string: \"" .. tok .. "\"") end
    self.input:token()
    return v
end
local function parse_double(tok)
    if match(tok, "^[+-]?%d[%d,]*%.?%d*$") or match(tok, "^[+-]?%.%d+$") or match(tok, "^[+-]?%d+%.?%d*[eE][+-]?%d+$") then
        return tonumber((tok:gsub(",", "")))
    end
    if tok == "NaN" then return 0 / 0 end
    if tok == "Infinity" or tok == "+Infinity" then return math.huge end
    if tok == "-Infinity" then return -math.huge end
    return nil
end
function Scanner.nextDouble(self)
    check_open(self)
    local tok = peek(self)
    if tok == nil then throw(J.NoSuchElementException, nil) end
    local v = parse_double(tok)
    if v == nil then throw(J.InputMismatchException, nil) end
    self.input:token()
    return v
end
function Scanner.nextFloat(self) return J.fround(Scanner.nextDouble(self)) end
function Scanner.nextBoolean(self)
    check_open(self)
    local tok = peek(self)
    if tok == nil then throw(J.NoSuchElementException, nil) end
    local l = lower(tok)
    if l ~= "true" and l ~= "false" then throw(J.InputMismatchException, nil) end
    self.input:token()
    return l == "true"
end
function Scanner.next(self) return next_token(self) end
function Scanner.nextLine(self)
    check_open(self)
    local line = self.input:line()
    if line == nil then throw(J.NoSuchElementException, "No line found") end
    return line
end
function Scanner.hasNext(self) return peek(self) ~= nil end
function Scanner.hasNextInt(self)
    local tok = peek(self)
    return tok ~= nil and parse_int(tok, -2147483648, 2147483647) ~= nil
end
function Scanner.hasNextLong(self)
    local tok = peek(self)
    return tok ~= nil and match(tok, "^[+-]?%d+$") ~= nil and int64.parse(tok, 10) ~= nil
end
function Scanner.hasNextDouble(self)
    local tok = peek(self)
    return tok ~= nil and parse_double(tok) ~= nil
end
function Scanner.hasNextBoolean(self)
    local tok = peek(self)
    return tok ~= nil and (lower(tok) == "true" or lower(tok) == "false")
end
function Scanner.hasNextLine(self)
    check_open(self)
    local input = self.input
    if input.pos <= #input.buf then return true end
    return input:more_line()
end
function Scanner.close(self) self.closed = true end
function Scanner.useDelimiter(self) return self end
function Scanner.nextBigInteger(self) return J.BigInteger.parse(next_token(self), 10) end
function Scanner.remove() throw(J.UnsupportedOperationException, nil) end
J.setup(Scanner, J.Object, { J.Closeable, J.Iterator }, { kind = "class", name = "Scanner" })

local BufferedReader = J.class("java.io.BufferedReader")
J.BufferedReader = BufferedReader
J.InputStreamReader, J.Reader, J.InputStream = BufferedReader, BufferedReader, BufferedReader
function BufferedReader.new() return setmetatable({}, BufferedReader) end
function BufferedReader.readLine() return stdin:line() end
function BufferedReader.read() return J.stdinRead() end
function BufferedReader.ready() return stdin.pos <= #stdin.buf end
function BufferedReader.close() end
function BufferedReader.lines()
    local t, n = {}, 0
    while true do
        local line = stdin:line()
        if line == nil then break end
        t[n] = line
        n = n + 1
    end
    t.n = n
    return J.Stream.of(t)
end
J.setup(BufferedReader, J.Object, { J.Closeable }, { kind = "class", name = "BufferedReader" })

local StringWriter = J.class("java.io.StringWriter")
J.StringWriter = StringWriter
function StringWriter.new() return setmetatable({ parts = {} }, StringWriter) end
function StringWriter.print_s(self, s) self.parts[#self.parts + 1] = s end
function StringWriter.println_s(self, s) self.parts[#self.parts + 1] = s .. "\n" end
function StringWriter.printf(self, fmt, args)
    self:print_s(J.format(fmt, args))
    return self
end
function StringWriter.toString(self) return table.concat(self.parts) end
J.setup(StringWriter, J.Object, { J.Appendable }, { kind = "class", name = "StringWriter" })

J.Writer, J.OutputStreamWriter, J.BufferedWriter, J.PrintWriter, J.OutputStream = J.PrintStream, J.PrintStream, J.PrintStream, J.PrintStream, J.PrintStream

return J
