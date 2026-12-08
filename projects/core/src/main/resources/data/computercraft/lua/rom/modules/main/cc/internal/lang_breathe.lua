-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Keeps long-running programs written in the computer's other languages (`rust`, `python`...) alive.

A computer stops a program which runs for about seven seconds without yielding. The compilers make loops and
functions count their steps, and call [`breathe`] every few thousand steps. About once a second it yields, and the
program still sees every event which arrived in the meantime, in order.

The time is real time ([`os.epoch`]), not [`os.clock`]. The clock counts game ticks, which stop while a single-player
game is paused or fall behind on a busy server, but the limit on computers counts real time.

A program started with [`run`] keeps the events which arrive while it breathes to itself, and gets them before any
newer one. Without it, [`breathe`] queues them again, so programs running next to it (in [`parallel`] or
[`multishell`]) see them a second time.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may be removed or changed at any time.

@local
]]

local epoch, clock = os.epoch, os.clock
local queue_event = os.queueEvent
local is_yieldable = coroutine.isyieldable
local create, resume, status = coroutine.create, coroutine.resume, coroutine.status
local yield, pack, unpack = coroutine.yield, table.pack, table.unpack

local INTERVAL = 1000
local MARKER = "lang_breathe"
local MAX_QUEUE = 256

local INPUT = { char = true, key = true, key_up = true, paste = true }

local now
if type(epoch) == "function" and pcall(epoch, "utc") then
    now = function() return epoch("utc") end
elseif type(clock) == "function" and pcall(clock) then
    now = function() return clock() * 1000 end
else
    now = function() return 0 end
end

local last = now()

local prefix = (tostring({}):match("%x+$") or tostring(math.random(1, 2 ^ 30))) .. ":"
local count = 0
local pending, npending = {}, 0
local stale = {}

local driver

local function number_of(marker)
    if type(marker) ~= "string" or marker:sub(1, #prefix) ~= prefix then return nil end
    return tonumber(marker:sub(#prefix + 1))
end

local function keep_event(state, event)
    if state.last - state.first + 1 >= MAX_QUEUE then return end
    state.last = state.last + 1
    state.held[state.last] = event
end

local function end_breath(marker)
    for i = npending, 1, -1 do
        if pending[i] == marker then
            table.remove(pending, i)
            npending = npending - 1
            return
        end
    end
end

local function breathe()
    local time = now()
    if time >= last and time - last < INTERVAL then return end
    last = time
    if type(queue_event) ~= "function" or is_yieldable and not is_yieldable() then return end

    count = count + 1
    local marker = prefix .. count
    queue_event(MARKER, marker)
    npending = npending + 1
    pending[npending] = marker

    local state = driver
    local held, n = {}, 0
    local function put_back()
        for i = 1, n do
            if state then keep_event(state, held[i]) else queue_event(unpack(held[i], 1, held[i].n)) end
        end
    end

    local pulled = 0
    while true do
        local event = pack(yield())
        local name = event[1]
        if name == MARKER and event[2] == marker then break end
        if name == "terminate" then
            end_breath(marker)
            stale[marker] = true
            put_back()
            error("Terminated", 0)
        end
        if not (name == MARKER and (state or stale[event[2]])) then
            n = n + 1
            held[n] = event
        end
        pulled = pulled + 1
        if not state and pulled > MAX_QUEUE then
            stale[marker] = true
            break
        end
    end
    end_breath(marker)
    put_back()
    last = now()
end

local function keep(events)
    local state = driver
    for i = 1, #events do
        local event = events[i]
        if state then
            keep_event(state, event)
        elseif type(queue_event) == "function" then
            queue_event(unpack(event, 1, event.n or #event))
        end
    end
end

local function driven()
    return driver ~= nil
end

local function compile(lang, language, source, chunk)
    if not driver then return lang.compile(language, source, chunk) end
    local lua, problems, events = lang.compile(language, source, chunk, true)
    if type(events) == "table" then keep(events) end
    return lua, problems
end

local function take_marker(state, marker)
    for i = state.first, state.last do
        local e = state.held[i]
        if e and e[1] == MARKER and e[2] == marker then
            state.held[i] = false
            return e
        end
    end
    local number = number_of(marker)
    if number and number < state.newest then return pack(MARKER, marker) end

    for _ = 1, MAX_QUEUE + 1 do
        local e = pack(yield())
        local name = e[1]
        if name == "terminate" then return e end
        if name == MARKER then
            local n = number_of(e[2])
            if n and n > state.newest then state.newest = n end
            if e[2] == marker then return e end
            if not stale[e[2]] then keep_event(state, e) end
        else
            keep_event(state, e)
        end
    end
    return pack(MARKER, marker)
end

local function run(fn, ...)
    local state = { held = {}, first = 1, last = 0, delivered = {}, newest = 0 }
    local outer = driver
    local co = create(fn)
    local event = pack(...)

    local function finish()
        driver = outer
        for i = state.first, state.last do
            local e = state.held[i]
            if e and INPUT[e[1]] and type(queue_event) == "function" then queue_event(unpack(e, 1, e.n)) end
        end
    end

    while true do
        driver = state
        local result = pack(resume(co, unpack(event, 1, event.n)))
        driver = outer
        if not result[1] then
            finish()
            error(result[2], 0)
        elseif status(co) == "dead" then
            finish()
            return unpack(result, 2, result.n)
        end

        local filter = result[2]
        event = nil
        while npending > 0 and state.delivered[pending[npending]] do
            pending[npending] = nil
            npending = npending - 1
        end

        if npending > 0 and filter == nil then
            event = take_marker(state, pending[npending])
            if event[1] == MARKER then state.delivered[event[2]] = true end
        else
            while state.first <= state.last and not event do
                local e = state.held[state.first]
                state.held[state.first] = nil
                state.first = state.first + 1
                if e and (filter == nil or e[1] == filter or e[1] == "terminate") then event = e end
            end
            while not event do
                local e = pack(yield(filter))
                local ours = e[1] == MARKER and number_of(e[2])
                if not ours then
                    event = e
                elseif not stale[e[2]] and npending > 0 then
                    keep_event(state, e)
                elseif not stale[e[2]] then
                    event = e
                end
            end
        end
    end
end

return { breathe = breathe, run = run, keep = keep, driven = driven, compile = compile }
