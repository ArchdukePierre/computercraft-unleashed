-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Running Python programs: files, `-c` code and the interactive prompt.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local P = require "cc.internal.python.core"

local M = {}

local function py()
    return P.py_internal()
end

local TOKENIZER_ERRORS = {
    "unterminated string literal", "unterminated triple%-quoted string literal", "unmatched '", "closing parenthesis",
    "was never closed", "too many nested parentheses", "invalid character", "invalid non%-printable character",
    "invalid decimal literal", "invalid hexadecimal literal",
    "invalid octal literal", "invalid binary literal", "invalid digit",
    "unindent does not match", "inconsistent use of tabs", "too many levels of indentation",
}
local function counts_characters(msg)
    for _, pattern in ipairs(TOKENIZER_ERRORS) do
        if msg:find(pattern) then return true end
    end
    return false
end

local function print_syntax_error(problem, file, source)
    local internal = py()
    local lines = {}
    for l in ((source or "") .. "\n"):gmatch("([^\n]*)\n") do lines[#lines + 1] = l:gsub("\r$", "") end
    local msg = problem.message or "SyntaxError: invalid syntax"
    local line = problem.line or 1
    local col = problem.column or 1
    local caret = msg:sub(1, 9) ~= "TabError:"
    local indent_block = msg:find("^IndentationError: expected an indented block") ~= nil
    if indent_block and (lines[line] == nil or not lines[line]:match("%S")) then
        while line > 1 and (lines[line] == nil or not lines[line]:match("%S")) do line = line - 1 end
        caret = false
    end
    local text = lines[line]
    if text and text:find("[\194\195]") and counts_characters(msg) then
        local before = internal.latin1(text:sub(1, col - 1))
        local width = problem.end_column and problem.end_line == line and internal.latin1(text:sub(col, problem.end_column - 1))
        col = #before + 1
        if width then problem = { message = problem.message, end_line = line, end_column = col + #width } end
    end
    local out = { ('  File "%s", line %d\n'):format(file, line) }
    if text and text:match("%S") then
        local stripped = text:gsub("^[ \t\f]+", "")
        local removed = #text - #stripped
        local trimmed = stripped:gsub("%s+$", "")
        out[#out + 1] = "    " .. internal.latin1(trimmed) .. "\n"
        local offset = col - removed
        if offset > #stripped + 1 then offset = #stripped + 1 end
        if offset >= 1 and caret then
            local width = 1
            if problem.end_line == line and problem.end_column and problem.end_column > col and not indent_block then
                width = problem.end_column - col
            end
            if offset - 1 + width > #trimmed + 1 then width = math.max(1, #trimmed + 1 - (offset - 1)) end
            out[#out + 1] = "    " .. (" "):rep(offset - 1) .. ("^"):rep(width) .. "\n"
        end
    end
    out[#out + 1] = msg .. "\n"
    internal.write_err(table.concat(out))
    internal.flush_err()
end
M.print_syntax_error = print_syntax_error

local function dir_of(path)
    local dir = path:match("^(.*)/[^/]*$") or ""
    if dir == "" and path:sub(1, 1) == "/" then return "/" end
    return dir
end

function M.run_source(source, path, args, env)
    local internal = py()
    local lang = require "cc.internal.lang"
    local chunkname = path:sub(1, 1) == "<" and "=" .. path or "@" .. path
    local lua, problems = require("cc.internal.lang_breathe").compile(lang, "python", source, chunkname)
    if not lua then
        print_syntax_error(problems[1] or {}, path, source)
        return false
    end
    internal.sources[path] = source
    local fn, err, limit = require("cc.internal.lang_load").load(lua, chunkname, env or _ENV)
    if not fn then
        internal.write_err((limit and err or "Internal error loading the compiled program: " .. err) .. "\n")
        internal.flush_err()
        return false
    end
    local G = internal.new_globals("__main__", path:sub(1, 1) ~= "<" and path or nil)
    internal.MODULES.__main__ = internal.new_module(G)
    local argv = { path:sub(1, 1) == "<" and (path == "<string>" and "-c" or "") or path }
    for i = 1, #(args or {}) do argv[#argv + 1] = args[i] end
    internal.sys.argv = internal.list_of(argv)
    if path:sub(1, 1) ~= "<" then
        internal.sys_path[1] = dir_of(path)
    else
        internal.sys_path[1] = (shell and shell.dir and shell.dir()) or ""
    end
    local ok, _, lua_error = internal.run_main(fn, G)
    return ok, lua_error
end

function M.run_file(path, args)
    local internal = py()
    local source = internal.read_file(path)
    if not source then
        internal.write_err(("python: can't open file '%s': [Errno 2] No such file or directory\n"):format(path))
        internal.flush_err()
        return false
    end
    return M.run_source(source, path, args)
end

local function incomplete(text)
    local depth = 0
    local i = 1
    local n = #text
    local in_string = nil
    while i <= n do
        local c = text:sub(i, i)
        if in_string then
            if c == "\\" then
                i = i + 1
            elseif text:sub(i, i + #in_string - 1) == in_string then
                i = i + #in_string - 1
                in_string = nil
            end
        elseif c == "#" then
            while i <= n and text:sub(i, i) ~= "\n" do i = i + 1 end
        elseif c == '"' or c == "'" then
            if text:sub(i, i + 2) == c:rep(3) then
                in_string = c:rep(3)
                i = i + 2
            else
                in_string = c
            end
        elseif c == "(" or c == "[" or c == "{" then
            depth = depth + 1
        elseif c == ")" or c == "]" or c == "}" then
            depth = depth - 1
        end
        i = i + 1
    end
    if in_string and #in_string == 3 then return true end
    if depth > 0 then return true end
    local last = text:match("([^\n]*)$") or ""
    if last:match("\\$") then return true end
    return false
end
M.incomplete = incomplete

function M.repl()
    local internal = py()
    local lang = require "cc.internal.lang"
    local G = internal.new_globals("__main__", nil)
    internal.MODULES.__main__ = internal.new_module(G)
    internal.sys.argv = internal.list_of({ "" })
    internal.sys_path[1] = (shell and shell.dir and shell.dir()) or ""
    local running = true
    rawset(G, "exit", internal.builtin("exit", function() running = false error(internal.new_exc(internal.Exc.SystemExit), 0) end,
        { args = { "code" }, ndefaults = 1 }))
    rawset(G, "quit", rawget(G, "exit"))
    if term and term.isColour and term.isColour() then term.setTextColour(colours.yellow) end
    print("Python 3.10 on CC: Tweaked")
    print("Call exit() to leave.")
    if term and term.setTextColour then term.setTextColour(colours.white) end
    local history = {}
    while running do
        write(">>> ")
        local line = read(nil, history)
        if line == nil then break end
        if line:match("%S") and history[#history] ~= line then history[#history + 1] = line end
        local text = line
        local block = line:match(":%s*$") or line:match(":%s*#.*$")
        while (block or incomplete(text)) and running do
            write("... ")
            local more = read(nil, history)
            if more == nil then break end
            if more:match("%S") and history[#history] ~= more then history[#history + 1] = more end
            if block and not more:match("%S") then break end
            text = text .. "\n" .. more
            if not block and not incomplete(text) then break end
        end
        if text:match("%S") then
            local lua, problems = require("cc.internal.lang_breathe").compile(lang, "python", text, "=<stdin>|single")
            if not lua then
                print_syntax_error(problems[1] or {}, "<stdin>", text)
            else
                local fn, err = load(lua, "=<stdin>", "t", _ENV)
                if not fn then
                    printError(err)
                else
                    internal.reset_state()
                    local ok, e = xpcall(fn, internal.tryhandler, G)
                    if not ok then
                        if internal.isinstance(e, internal.Exc.SystemExit) then
                            running = false
                        else
                            local lua_error = rawget(e, "lua_error")
                            if lua_error == "Terminated" then
                                internal.write_err("KeyboardInterrupt\n")
                            else
                                internal.write_err(internal.format_exception(e))
                            end
                        end
                    end
                    internal.flush_err()
                end
            end
        end
    end
end

return M
