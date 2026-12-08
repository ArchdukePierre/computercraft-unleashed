-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local ok_lang, lang = pcall(require, "cc.internal.lang")
local breathe = require "cc.internal.lang_breathe"
local RUNTIME = "cc.internal.ruby.runtime"
local args = table.pack(...)

local function colour_print(colour, text)
    if term.isColour() then term.setTextColour(colour) end
    print(text)
    term.setTextColour(colours.white)
end

local function usage()
    print("Usage: ruby [options] [file] [arguments]")
    print("  ruby hello.rb    run a program")
    print("  ruby -e \"code\"   run some code")
    print("  ruby             type Ruby and see the result")
    print("Options: -c checks a program without running it, -w shows warnings, -v shows the version.")
end

if not ok_lang then
    printError("Ruby needs the language compiler, which this computer does not have.")
    return
end

local function to_string(value)
    if type(value) == "string" then return value end
    return tostring(value)
end

local function source_line(source, number)
    local n = 1
    for line in (source .. "\n"):gmatch("([^\n]*)\n") do
        if n == number then return line end
        n = n + 1
    end
    return nil
end

local function show_problem(name, source, problem)
    local is_error = problem.severity == "error"
    local head = name .. ":" .. problem.line .. ": " .. (is_error and "" or "warning: ") .. problem.message
    local text = source_line(source, problem.line)
    local caret
    if text then
        text = text:gsub("\t", " ")
        local column = math.max(1, math.min(problem.column or 1, #text + 1))
        local width = term.getSize() - 1
        if #text > width and width > 10 then
            local start = math.max(1, math.min(column - math.floor(width / 2), #text - width + 1))
            text = text:sub(start, start + width - 1)
            column = column - start + 1
        end
        caret = (" "):rep(column - 1) .. "^"
    end
    if is_error then
        printError(head)
        if text then
            printError(text)
            printError(caret)
        end
    else
        colour_print(colours.yellow, head)
    end
end

local function compile(source, chunk, name, warnings)
    local lua, problems = breathe.compile(lang, "ruby", source, chunk)
    problems = problems or {}
    local shown = false
    for i = 1, #problems do
        local problem = problems[i]
        if problem.severity == "error" then
            if not shown then show_problem(name, source, problem) end
            shown = true
        elseif warnings then
            show_problem(name, source, problem)
        end
    end
    if lua == nil then return nil end
    return to_string(lua)
end

local function run(lua, chunk, ...)
    local fn, err = require "cc.internal.lang_load".load(lua, chunk, _ENV)
    if not fn then
        printError(err)
        return false
    end
    return fn(...) ~= false
end

local function read_file(path)
    local handle = fs.open(path, "r")
    if not handle then return nil end
    local contents = handle.readAll() or ""
    handle.close()
    return contents
end

local KEYWORDS = {
    "alias", "and", "begin", "break", "case", "class", "def", "defined?", "do", "else", "elsif", "end", "ensure",
    "false", "for", "if", "in", "module", "next", "nil", "not", "or", "redo", "rescue", "retry", "return", "self",
    "super", "then", "true", "undef", "unless", "until", "when", "while", "yield", "puts", "print", "p", "pp", "gets",
    "require", "require_relative", "raise", "loop", "lambda", "proc", "sleep", "rand", "format", "exit", "attr_accessor",
    "attr_reader", "attr_writer", "include", "extend", "Term", "Turtle", "Fs", "Os", "Peripheral", "Redstone", "Rednet",
    "Colors", "Keys", "Textutils", "Http", "Gps", "Parallel", "Settings", "Shell", "Lua", "Array", "Hash", "String",
    "Integer", "Float", "Struct", "Comparable", "Enumerable", "Kernel", "Math", "Time", "Set", "JSON",
}

local function repl()
    local R = require(RUNTIME)
    local history = {}
    local lines = {}

    local function complete(line)
        local start = line:find("[%w_?!]+$")
        if not start then return nil end
        local word = line:sub(start)
        local seen, out = {}, {}
        local function try(name)
            if not seen[name] and #name > #word and name:sub(1, #word) == word then
                seen[name] = true
                out[#out + 1] = name:sub(#word + 1)
            end
        end
        for name in pairs(R.irbnames) do try(name) end
        for i = 1, #KEYWORDS do try(KEYWORDS[i]) end
        table.sort(out)
        return out
    end

    colour_print(colours.yellow, "Interactive Ruby. Type exit to leave.")
    while true do
        if term.isColour() then term.setTextColour(colours.yellow) end
        write(#lines == 0 and ">> " or "?> ")
        term.setTextColour(colours.white)
        local ok, line = pcall(read, nil, history, complete)
        if not ok then
            print()
            return true
        end
        if line == nil then return true end

        local trimmed = line:match("^%s*(.-)%s*$")
        if #lines == 0 and (trimmed == "exit" or trimmed == "quit") then return true end
        if trimmed ~= "" and history[#history] ~= line then history[#history + 1] = line end

        lines[#lines + 1] = line
        local source = table.concat(lines, "\n")
        local names = {}
        for name in pairs(R.irbnames) do names[#names + 1] = name end
        table.sort(names)
        local lua, problems = breathe.compile(lang, "ruby", source .. "\n#\0irb: " .. table.concat(names, " "), "=(irb)")
        if lua == nil then
            local first
            for i = 1, #(problems or {}) do
                if problems[i].severity == "error" then
                    first = problems[i]
                    break
                end
            end
            local message = first and first.message or ""
            local unfinished = message:find("end-of-input", 1, true) or message:find("end of file", 1, true)
                or message:find("before EOF", 1, true)
            if not unfinished then
                if first then show_problem("(irb)", source, first) end
                lines = {}
            end
        else
            lines = {}
            local fn, err = load(to_string(lua), "=(irb)", "t", _ENV)
            if not fn then
                printError(err)
            else
                local ran, result = pcall(fn)
                if ran then
                    print("=> " .. to_string(R.inspect(result)))
                else
                    local e = R.exc(result)
                    if e ~= nil and R.is_a(e, R.SystemExit) then
                        return true
                    elseif e ~= nil and R.is_a(e, R.SignalException) and rawget(R.fields(e), "#lua") ~= nil then
                        printError(R.message_text(e))
                        return true
                    elseif e ~= nil then
                        printError(R.error_report(e))
                    else
                        printError(tostring(result))
                    end
                end
            end
        end
    end
end

local code_parts, check_only, warnings = {}, false, false
local i = 1
while i <= args.n do
    local arg = args[i]
    if arg == "-e" then
        if i == args.n then
            printError("ruby: no code specified for -e")
            return
        end
        code_parts[#code_parts + 1] = args[i + 1]
        i = i + 2
    elseif arg == "-c" then
        check_only = true
        i = i + 1
    elseif arg == "-w" or arg == "-W" then
        warnings = true
        i = i + 1
    elseif arg == "-v" or arg == "--version" then
        local R = require(RUNTIME)
        print("ruby " .. to_string(R.sv(R.const_in(R.Object, "RUBY_VERSION"))) .. " (compiled to Lua for CC: Tweaked)")
        if i == args.n and #code_parts == 0 then return end
        i = i + 1
    elseif arg == "-h" or arg == "--help" then
        usage()
        return
    elseif arg == "--" then
        i = i + 1
        break
    else
        break
    end
end

local rest = table.pack(table.unpack(args, i, args.n))
local status

local function main()
    if #code_parts > 0 then
        local source = table.concat(code_parts, "\n")
        local lua = compile(source, "=-e", "-e", warnings)
        if lua == nil then
            status = false
        elseif check_only then
            print("Syntax OK")
            status = true
        else
            status = run(lua, "=-e", table.unpack(rest, 1, rest.n))
        end
    elseif rest.n == 0 then
        if check_only then
            usage()
            status = true
            return
        end
        status = repl()
    else
        local given = rest[1]
        local path = shell.resolve(given)
        if not fs.exists(path) and not given:find("%.rb$") and fs.exists(path .. ".rb") then path = path .. ".rb" end
        if not fs.exists(path) or fs.isDir(path) then
            printError("ruby: No such file or directory -- " .. given .. " (LoadError)")
            status = false
        else
            local source = read_file(path)
            local chunk = "@/" .. fs.combine(path)
            local lua = source and compile(source, chunk, "/" .. fs.combine(path), warnings)
            if lua == nil then
                status = false
            elseif check_only then
                print("Syntax OK")
                status = true
            else
                status = run(lua, chunk, table.unpack(rest, 2, rest.n))
            end
        end
    end
end
breathe.run(main)

if not status then error("", 0) end
