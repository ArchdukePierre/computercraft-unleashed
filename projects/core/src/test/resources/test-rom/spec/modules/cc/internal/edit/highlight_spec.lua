-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

describe("cc.internal.edit.highlight", function()
    local highlight = require "cc.internal.edit.highlight"
    local K, S, C, N, B = highlight.KEYWORD, highlight.STRING, highlight.COMMENT, highlight.NUMBER, highlight.BRACKET

    local function lex(line, state)
        local out = {}
        local next_state, n = highlight.lex(line, state or 0, out)
        local tokens = {}
        for i = 1, n, 3 do tokens[#tokens + 1] = { line:sub(out[i], out[i + 1]), out[i + 2] } end
        return tokens, next_state
    end

    local function random(seed)
        return function(n)
            seed = seed * 16807 % 2147483647
            return seed % n + 1
        end
    end

    describe("lex", function()
        it("finds keywords, strings and comments", function()
            local tokens, state = lex([[local x = "a" .. 'b' -- if]])
            expect(tokens):same { { "local", K }, { [["a"]], S }, { "'b'", S }, { "-- if", C } }
            expect(state):eq(0)
        end)

        it("finds numbers", function()
            expect(lex("x = 0x1F + 1.5e-3 + .5 - 2")):same {
                { "0x1F", N }, { "1.5e-3", N }, { ".5", N }, { "2", N },
            }
        end)

        it("finds brackets outside strings", function()
            expect(lex([[f("(", {x})]])):same {
                { "(", B }, { [["("]], S }, { "{", B }, { "}", B }, { ")", B },
            }
        end)

        it("continues long strings onto the next line", function()
            local tokens, state = lex("x = [==[ abc")
            expect(tokens):same { { "[==[ abc", S } }
            expect(state):eq(5)

            tokens, state = lex("]] still ]==] if", state)
            expect(tokens):same { { "]] still ]==]", S }, { "if", K } }
            expect(state):eq(0)
        end)

        it("continues long comments onto the next line", function()
            local tokens, state = lex("--[[ start")
            expect(tokens):same { { "--[[ start", C } }
            expect(state):eq(2)

            tokens, state = lex("", state)
            expect(tokens):same {}
            expect(state):eq(2)

            tokens, state = lex("end ]] end", state)
            expect(tokens):same { { "end ]]", C }, { "end", K } }
            expect(state):eq(0)
        end)

        it("does not start comments or long strings inside strings", function()
            local tokens, state = lex([=[x = "--[[" .. '[[']=])
            expect(tokens):same { { [=["--[["]=], S }, { "'[['", S } }
            expect(state):eq(0)
        end)

        it("continues strings which end in a backslash", function()
            local _, state = lex([[x = "abc\]])
            expect(state):eq(-1)

            local tokens
            tokens, state = lex([[def" .. y]], state)
            expect(tokens):same { { [[def"]], S } }
            expect(state):eq(0)
        end)

        it("ends unfinished strings at the end of the line", function()
            local tokens, state = lex([[x = "abc]])
            expect(tokens):same { { [["abc]], S } }
            expect(state):eq(0)
        end)

        it("finds the same state with and without tokens", function()
            local rand = random(7)
            local pieces = {
                "1e", "0x1p", ".5e", "x.", "-", "--", "[", "[=", "[[", "]]", "]=]", "=", "~", "~=", "@", "!", ".",
                "..", "x", "_", "\"", "'", "\\", "\\z", " ", "\r", "end", "(", ")",
            }
            for _ = 1, 1000 do
                local parts = {}
                for i = 1, rand(8) do parts[i] = pieces[rand(#pieces)] end
                local line = table.concat(parts)
                for _, state in ipairs { 0, 1, 2, 3, 6, -1, -2, -3, -4 } do
                    local fast, full = highlight.lex(line, state), highlight.lex(line, state, {})
                    if fast ~= full then
                        fail(("%q from state %d: %d without tokens, but %d with"):format(line, state, fast, full))
                    end
                end
            end
        end)
    end)

    describe("matches the Lua lexer", function()
        local lexer = require "cc.internal.syntax.lexer"
        local syntax = require "cc.internal.syntax.parser".tokens
        local context = { line = function() end, report = function() end }

        local kinds = {
            [syntax.STRING] = S, [syntax.COMMENT] = C, [syntax.NUMBER] = N,
            [syntax.OPAREN] = B, [syntax.CPAREN] = B, [syntax.OSQUARE] = B, [syntax.CSQUARE] = B,
            [syntax.OBRACE] = B, [syntax.CBRACE] = B,
        }
        for _, name in ipairs {
            "AND", "BREAK", "DO", "ELSE", "ELSEIF", "END", "FALSE", "FOR", "FUNCTION", "GOTO", "IF", "IN",
            "LOCAL", "NIL", "NOT", "OR", "REPEAT", "RETURN", "THEN", "TRUE", "UNTIL", "WHILE",
        } do kinds[syntax[name]] = K end

        local function breathe(y)
            if y % 200 == 0 then
                os.queueEvent("highlight_spec_yield")
                os.pullEvent("highlight_spec_yield")
            end
        end

        local function expected(lines)
            local result, continuation = {}, nil
            for y, line in ipairs(lines) do
                breathe(y)
                local tokens = {}
                local token, start, finish
                if continuation then
                    local packed = table.pack(continuation[1](context, line, table.unpack(continuation, 2)))
                    token, finish, continuation = packed[1], packed[2], packed[4]
                    start = 1
                else
                    local packed = table.pack(lexer.lex_one(context, line, 1))
                    token, start, finish, continuation = packed[1], packed[2], packed[3], packed[5]
                end
                while token do
                    if kinds[token] and finish >= start then
                        tokens[#tokens + 1] = { line:sub(start, finish), kinds[token] }
                    end
                    if continuation then break end
                    local packed = table.pack(lexer.lex_one(context, line, finish + 1))
                    token, start, finish, continuation = packed[1], packed[2], packed[3], packed[5]
                end
                result[y] = tokens
            end
            return result
        end

        local function check(lines, name)
            local want = expected(lines)
            local state = 0
            for y, line in ipairs(lines) do
                breathe(y)
                local where = ("%s, line %d: %q"):format(name, y, line)
                local tokens, next_state = lex(line, state)
                expect(tokens):describe(where):same(want[y])
                expect(highlight.lex(line, state)):describe(where):eq(next_state)
                state = next_state
            end
        end

        it("on tricky lines", function()
            check({
                "local s = [[ multi", "line ]] .. x", "--[==[ a ]] b", "]==] y = 1",
                [[x = "a\]], [[b" .. 'c\z]], "   ", [[ d']], [[p = "\"" .. '\'' .. "\\"]],
                "q = [=x", "r = [= 'str'", "t = 1e--[[ no ]]", "u = 1e-5 - 0x1p-2", "v = ..5 .. ...",
                "w = a ~= b ~-- c", "z = @-- d", "y = !x && b || c != d", "--[ not long", "-- [[ not long",
                "f = .. -- end", "g = [[]] .. [[", "]]", "h = '[[' --[==[", "x ]=] ]==] k",
                "a\rb = 'c\rd' --[[\re]] f", "n = x..0x1p--[[ y", "]] m = .5e--[[ z", "]]",
            }, "samples")
        end)

        for _, path in ipairs { "rom/programs/edit.lua", "rom/modules/main/cc/pretty.lua" } do
            it("on " .. path, function()
                local handle = fs.open(path, "r")
                local contents = handle.readAll()
                handle.close()
                check(require "cc.internal.edit.buffer".from_string(contents), path)
            end)
        end
    end)

    describe("the state cache", function()
        local function states(lines)
            local result, state = {}, 0
            for y = 1, #lines do
                result[y] = state
                state = highlight.lex(lines[y], state)
            end
            return result
        end

        it("finds the state of each line", function()
            local lines = { "a", "--[[", "b", "]]", "x = [=[", "", "]=]" }
            local cache = highlight.new_cache(lines)
            expect(highlight.get_state(cache, 7)):eq(3)
            for y, state in ipairs(states(lines)) do expect(highlight.get_state(cache, y)):eq(state) end
        end)

        it("updates after an edit", function()
            local lines = { "a", "b", "c", "d" }
            local cache = highlight.new_cache(lines)
            expect(highlight.get_state(cache, 4)):eq(0)

            lines[1] = "--[["
            highlight.changed(cache, 1, 1, 0)
            expect(highlight.get_state(cache, 4)):eq(2)

            lines[3] = "]]"
            highlight.changed(cache, 3, 3, 0)
            expect(highlight.get_state(cache, 4)):eq(0)
        end)

        it("stays correct after random edits", function()
            local rand = random(42)
            local pieces = { "[[", "]]", "[=[", "]=]", "--", "--[[", "\"", "'", "\\", "x", " ", "end", "\"a\"", "=" }
            local function random_line()
                local parts = {}
                for i = 1, rand(5) - 1 do parts[i] = pieces[rand(#pieces)] end
                return table.concat(parts)
            end

            local lines = {}
            for i = 1, 40 do lines[i] = random_line() end
            local cache = highlight.new_cache(lines)

            for i = 1, 400 do
                local y1 = rand(#lines)
                local y2 = math.min(#lines, y1 + rand(3) - 1)
                local count = rand(3) - 1
                if #lines - (y2 - y1) + count < 1 then count = 1 end

                for _ = y1 + 1, y2 do table.remove(lines, y1 + 1) end
                lines[y1] = random_line()
                for j = 1, count do table.insert(lines, y1 + j, random_line()) end
                highlight.changed(cache, y1, y2, count)

                local want = states(lines)
                local y = rand(#lines)
                expect(highlight.get_state(cache, y)):describe("After edit " .. i):eq(want[y])
                if i % 50 == 0 then
                    for line = 1, #lines do
                        expect(highlight.get_state(cache, line)):describe("After edit " .. i):eq(want[line])
                    end
                end
            end
        end)
    end)

    describe("opens_block", function()
        for line, opens in pairs {
            ["if x then"] = true, ["if x then y() end"] = false, ["local t = {"] = true,
            ["f(function()"] = true, ["end)"] = false, ["else"] = true, ["elseif x then"] = true,
            ["repeat"] = true, ["until x"] = false, ["while true do"] = true, ["-- function"] = false,
            ["x = 'then'"] = false, ["local function f(a, b)"] = true, ["return { 1, 2 }"] = false,
        } do
            it(("%q %s a block"):format(line, opens and "opens" or "does not open"), function()
                expect(highlight.opens_block(line, 0)):eq(opens)
            end)
        end
    end)

    describe("find_match", function()
        it("matches brackets across lines, skipping strings", function()
            local cache = highlight.new_cache { "f(a, {", "  b }, ')')" }
            local token, other = highlight.find_match(cache, 1, 2)
            expect(token):same { 1, 2, 2 }
            expect(other):same { 2, 11, 11 }

            token, other = highlight.find_match(cache, 2, 12)
            expect(token):same { 2, 11, 11 }
            expect(other):same { 1, 2, 2 }
        end)

        it("ignores brackets in comments", function()
            local cache = highlight.new_cache { "x = ( -- )", ")" }
            local _, other = highlight.find_match(cache, 1, 5)
            expect(other):same { 2, 1, 1 }
        end)

        it("reports unmatched brackets", function()
            local cache = highlight.new_cache { "x = (" }
            local token, other, searched, is_bracket = highlight.find_match(cache, 1, 6)
            expect(token):same { 1, 5, 5 }
            expect(other):eq(nil)
            expect(searched):eq(true)
            expect(is_bracket):eq(true)
        end)

        it("matches blocks", function()
            local cache = highlight.new_cache {
                "function f()", "  while x do", "    if y then end", "  end", "end",
            }
            local token, other = highlight.find_match(cache, 1, 3)
            expect(token):same { 1, 1, 8 }
            expect(other):same { 5, 1, 3 }

            token, other = highlight.find_match(cache, 4, 6)
            expect(token):same { 4, 3, 5 }
            expect(other):same { 2, 3, 7 }

            token, other = highlight.find_match(cache, 5, 4)
            expect(other):same { 1, 1, 8 }
        end)

        it("returns nothing away from brackets and keywords", function()
            local cache = highlight.new_cache { "local x = 1" }
            expect(highlight.find_match(cache, 1, 9)):eq(nil)
        end)
    end)
end)
