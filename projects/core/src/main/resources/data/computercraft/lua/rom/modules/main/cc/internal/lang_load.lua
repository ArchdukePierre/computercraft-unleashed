-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Loading programs compiled from the computer's other languages (`rust`, `python`...).

Lua's compiler has limits which a program in another language can pass without doing anything wrong: 200 levels of
nesting, 200 local variables in one function. A program which passes one gets a plain message, with its file and
line, instead of Lua's own. Only a program which fails to load pays for this.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may be removed or changed at any time.

@local
]]

local NESTED = "This is nested too deeply to run on a computer. Move some of the inner parts into their own variables or functions."
local LOCALS = "This function has too many variables to run on a computer (the limit is 200 at once). Split it into smaller functions."
local UPVALUES = "This function uses too many variables from around it to run on a computer. Split it into smaller functions."
local TOO_BIG = "This part of the program is too big to run on a computer. Split it into smaller functions."

local LIMITS = {
    { "syntax levels", NESTED },
    { "C levels", NESTED },
    { "too complex", NESTED },
    { "local variables", LOCALS },
    { "upvalues", UPVALUES },
    { "control structure too long", TOO_BIG },
    { "overflow", TOO_BIG },
}

local function explain(err)
    local text = tostring(err)
    local where, message = text:match("^(.-:%d+): (.*)$")
    for _, limit in ipairs(LIMITS) do
        if (message or text):find(limit[1], 1, true) then
            return (where and where .. ": " or "") .. limit[2], true
        end
    end
    return text, false
end

local function load_program(lua, chunk, env)
    local fn, err = load(lua, chunk, "t", env)
    if fn then return fn end
    local message, limit = explain(err)
    return nil, message, limit
end

return { explain = explain, load = load_program }
