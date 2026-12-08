-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The computer's APIs for C and C++ programs (cc.h and &lt;cc&gt;).

Values crossing between C and Lua use a small tagged struct, cc_value: { int type; bool b; double n; char *s; int ref; }
(32 bytes). Lua tables and functions are kept here and handed to C as numbered references.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may be removed or changed at any time.

@local
]]

local type, select, pairs, tostring = type, select, pairs, tostring

local CC_NIL, CC_BOOL, CC_NUMBER, CC_STRING, CC_TABLE, CC_FUNCTION = 0, 1, 2, 3, 4, 5

local M = {}

function M.install(L)
    local M8, I32, U64, F64 = L.M8, L.I32, L.U64, L.F64
    local cstr = L.cstr

    local function api(name)
        local v = rawget(_ENV, name)
        if v == nil then v = _G and _G[name] end
        if v == nil then error(name .. " is not available on this computer", 0) end
        return v
    end

    local function opt_str(p)
        if p == 0 then return nil end
        return cstr(p)
    end

    local function new_cstring(s)
        local p = L.malloc(#s + 1)
        L.bytes(p, s)
        M8[p + #s] = 0
        return p
    end
    L.new_cstring = new_cstring

    local function copy_out(buf, size, s)
        if buf == 0 or size <= 0 then return end
        if #s > size - 1 then s = s:sub(1, size - 1) end
        L.bytes(buf, s)
        M8[buf + #s] = 0
    end

    local refs, next_ref = {}, 1
    local function ref_of(v)
        local r = next_ref
        next_ref = next_ref + 1
        refs[r] = v
        return r
    end

    local function store_value(p, v)
        L.zero(p, 32)
        local t = type(v)
        if t == "boolean" then
            I32[p] = CC_BOOL
            M8[p + 4] = v and 1 or 0
        elseif t == "number" then
            I32[p] = CC_NUMBER
            F64[p + 8] = v
        elseif t == "string" then
            I32[p] = CC_STRING
            U64[p + 16] = new_cstring(v)
        elseif t == "table" then
            I32[p] = CC_TABLE
            I32[p + 24] = ref_of(v)
        elseif t == "function" then
            I32[p] = CC_FUNCTION
            I32[p + 24] = ref_of(v)
        else
            I32[p] = CC_NIL
        end
    end
    L.store_value = store_value

    local function load_value(p)
        local t = I32[p]
        if t == CC_BOOL then return M8[p + 4] ~= 0
        elseif t == CC_NUMBER then return F64[p + 8]
        elseif t == CC_STRING then
            local s = U64[p + 16]
            if s == 0 then return nil end
            return cstr(s)
        elseif t == CC_TABLE or t == CC_FUNCTION then return refs[I32[p + 24]]
        end
        return nil
    end
    L.load_value = load_value

    local function load_args(argc, argv)
        local args = {}
        for i = 1, argc do args[i] = load_value(argv + (i - 1) * 32) end
        return args
    end

    local function store_results(results, max, ...)
        local n = select("#", ...)
        if results ~= 0 then
            for i = 1, math.min(n, max) do store_value(results + (i - 1) * 32, (select(i, ...))) end
        end
        return n
    end

    local function resolve(path)
        local v = _ENV
        for part in path:gmatch("[^%.]+") do
            if type(v) ~= "table" then return nil end
            v = v[part]
        end
        return v
    end

    function L.cc_nil(sret)
        store_value(sret, nil)
        return sret
    end

    function L.cc_bool(sret, b)
        store_value(sret, b and true or false)
        return sret
    end

    function L.cc_number(sret, n)
        store_value(sret, n)
        return sret
    end

    function L.cc_string(sret, s)
        L.zero(sret, 32)
        I32[sret] = CC_STRING
        U64[sret + 16] = s
        return sret
    end

    function L.cc_new_table(sret)
        store_value(sret, {})
        return sret
    end

    function L.cc_lua_call(fname, argc, argv, results, max)
        L.flush_out()
        local name = cstr(fname)
        local f = resolve(name)
        if type(f) ~= "function" and not (type(f) == "table" and getmetatable(f) and getmetatable(f).__call) then
            error("cc_lua_call: " .. name .. " is not a function", 0)
        end
        return store_results(results, max, f(table.unpack(load_args(argc, argv), 1, argc)))
    end

    function L.cc_method_call(obj, method, argc, argv, results, max)
        L.flush_out()
        local o = load_value(obj)
        local name = cstr(method)
        if type(o) ~= "table" then error("cc_method_call: not an object", 0) end
        local f = o[name]
        if type(f) ~= "function" then error("cc_method_call: no method " .. name, 0) end
        return store_results(results, max, f(table.unpack(load_args(argc, argv), 1, argc)))
    end

    function L.cc_call_value(fv, argc, argv, results, max)
        L.flush_out()
        local f = load_value(fv)
        return store_results(results, max, f(table.unpack(load_args(argc, argv), 1, argc)))
    end

    function L.cc_get_global(sret, name)
        store_value(sret, resolve(cstr(name)))
        return sret
    end

    function L.cc_get_field(sret, t, key)
        local tv = load_value(t)
        store_value(sret, type(tv) == "table" and tv[cstr(key)] or nil)
        return sret
    end

    function L.cc_get_index(sret, t, i)
        local tv = load_value(t)
        store_value(sret, type(tv) == "table" and tv[i] or nil)
        return sret
    end

    function L.cc_set_field(t, key, v)
        local tv = load_value(t)
        if type(tv) == "table" then tv[cstr(key)] = load_value(v) end
    end

    function L.cc_set_index(t, i, v)
        local tv = load_value(t)
        if type(tv) == "table" then tv[i] = load_value(v) end
    end

    function L.cc_len(t)
        local tv = load_value(t)
        if type(tv) == "table" then return #tv end
        if type(tv) == "string" then return #tv end
        return 0
    end

    local iter_state = {}
    function L.cc_next(t, keyp, valuep)
        local tv = load_value(t)
        if type(tv) ~= "table" then return 0 end
        local prev = I32[keyp] ~= CC_NIL and load_value(keyp) or nil
        local k, v = next(tv, prev)
        iter_state[tv] = k
        if k == nil then return 0 end
        store_value(keyp, k)
        store_value(valuep, v)
        return 1
    end

    function L.cc_release(v)
        local t = I32[v]
        if t == CC_STRING then
            local s = U64[v + 16]
            if s ~= 0 and L.alloc_size(s) then L.free(s) end
        elseif t == CC_TABLE or t == CC_FUNCTION then
            refs[I32[v + 24]] = nil
        end
    end

    function L.cc_lua_eval(code, results, max)
        L.flush_out()
        local f, err = load(cstr(code), "=cc_lua_eval", "t", _ENV)
        if not f then error(err, 0) end
        return store_results(results, max, f())
    end

    local function term() return api("term") end

    function L.term_write(s)
        L.flush_out()
        term().write(cstr(s))
    end
    function L.term_blit(s, fg, bg)
        L.flush_out()
        term().blit(cstr(s), cstr(fg), cstr(bg))
    end
    function L.term_clear() L.flush_out() term().clear() end
    function L.term_clear_line() L.flush_out() term().clearLine() end
    function L.term_set_cursor_pos(x, y) L.flush_out() term().setCursorPos(x, y) end
    function L.term_get_cursor_pos(xp, yp)
        L.flush_out()
        local x, y = term().getCursorPos()
        if xp ~= 0 then I32[xp] = x end
        if yp ~= 0 then I32[yp] = y end
    end
    function L.term_get_size(wp, hp)
        local w, h = term().getSize()
        if wp ~= 0 then I32[wp] = w end
        if hp ~= 0 then I32[hp] = h end
    end
    function L.term_set_cursor_blink(b) term().setCursorBlink(b) end
    function L.term_get_cursor_blink() return term().getCursorBlink() end
    function L.term_set_text_color(c) L.flush_out() term().setTextColour(c) end
    function L.term_set_background_color(c) L.flush_out() term().setBackgroundColour(c) end
    function L.term_get_text_color() return term().getTextColour() end
    function L.term_get_background_color() return term().getBackgroundColour() end
    function L.term_is_color() return term().isColour() end
    function L.term_scroll(n) L.flush_out() term().scroll(n) end
    function L.term_set_palette_color(c, r, g, b) term().setPaletteColour(c, r, g, b) end

    local function os_api() return api("os") end

    function L.os_get_computer_id() return os_api().getComputerID() end
    function L.os_get_computer_label(buf, size)
        local label = os_api().getComputerLabel()
        if label == nil then return false end
        copy_out(buf, size, label)
        return true
    end
    function L.os_set_computer_label(p) os_api().setComputerLabel(opt_str(p)) end
    function L.os_clock() return os_api().clock() end
    function L.os_time() return os_api().time() end
    function L.os_day() return os_api().day() end
    function L.os_epoch() return os_api().epoch("utc") end
    function L.os_sleep(t)
        L.flush_all()
        os_api().sleep(t)
    end
    function L.os_start_timer(t) return os_api().startTimer(t) end
    function L.os_cancel_timer(id) os_api().cancelTimer(id) end
    function L.os_set_alarm(t) return os_api().setAlarm(t) end
    function L.os_cancel_alarm(id) os_api().cancelAlarm(id) end
    function L.os_queue_event(name) os_api().queueEvent(cstr(name)) end
    function L.os_shutdown() L.flush_all() os_api().shutdown() end
    function L.os_reboot() L.flush_all() os_api().reboot() end
    local version_str
    function L.os_version()
        if not version_str then version_str = new_cstring(os_api().version and os_api().version() or "CraftOS") end
        return version_str
    end

    local last_event = { n = 0 }
    local event_strings = {}

    local function pull(raw, filter)
        L.flush_all()
        local o = os_api()
        local ev
        if raw then ev = table.pack(o.pullEventRaw(filter)) else ev = table.pack(o.pullEvent(filter)) end
        for _, p in pairs(event_strings) do L.free(p) end
        event_strings = {}
        last_event = ev
        return ev
    end

    local function event_result(ev, buf, size)
        copy_out(buf, size, tostring(ev[1] or ""))
        return ev.n - 1
    end

    function L.os_pull_event(buf, size) return event_result(pull(false, nil), buf, size) end
    function L.os_pull_event_filter(filter, buf, size) return event_result(pull(false, opt_str(filter)), buf, size) end
    function L.os_pull_event_raw(buf, size) return event_result(pull(true, nil), buf, size) end

    local EV_SIZE, EV_MESSAGE, EV_DISTANCE, EV_X, EV_Y, EV_KEY, EV_BUTTON, EV_DIRECTION, EV_ID, EV_SENDER =
        2424, 424, 456, 464, 468, 472, 476, 480, 484, 488
    local EV_CHANNEL, EV_REPLY, EV_HELD, EV_SUCCESS, EV_HAS_DISTANCE, EV_CH, EV_SIDE, EV_PROTOCOL, EV_TEXT =
        492, 496, 500, 501, 502, 503, 504, 568, 632
    local EV_RESULT, EV_FUEL, EV_REASON, EV_PLAYER, EV_WEARING = 1144, 2264, 2272, 2336, 2400
    local EV_DAMAGE, EV_MADE = 2408, 2416

    local function to_int(v)
        if type(v) ~= "number" then return 0 end
        return L.d2i32(v)
    end
    L.to_int = to_int

    local function copy_value(dst, src)
        I32[dst] = I32[src]
        M8[dst + 4] = M8[src + 4]
        F64[dst + 8] = F64[src + 8]
        U64[dst + 16] = U64[src + 16]
        I32[dst + 24] = I32[src + 24]
    end

    local function num(v) return type(v) == "number" and v or 0 end

    local COLLISION_SIZE = 1120
    local function store_collision(p, c)
        L.zero(p, COLLISION_SIZE)
        if type(c) ~= "table" then return end
        F64[p] = num(c.energy)
        M8[p + 12] = c.consumed == true and 1 or 0
        copy_out(p + 13, 16, tostring(c.kind or ""))
        if type(c.product) == "string" then copy_out(p + 29, 64, c.product) end
        local particles = type(c.particles) == "table" and c.particles or {}
        local n = math.min(#particles, 16)
        I32[p + 8] = n
        for i = 1, n do
            local q, part = p + 96 + (i - 1) * 64, particles[i]
            if type(part) == "table" then
                F64[q] = num(part.px)
                F64[q + 8] = num(part.py)
                F64[q + 16] = num(part.pz)
                F64[q + 24] = num(part.energy)
                copy_out(q + 32, 32, tostring(part.name or ""))
            end
        end
    end

    local typed_owned = {}

    local function fill_event(p, ev, owned)
        L.zero(p, EV_SIZE)
        local name = tostring(ev[1] or "")
        copy_out(p, 32, name)
        local argc = math.min(ev.n - 1, 12)
        I32[p + 32] = argc
        for i = 1, argc do
            local v, at = ev[i + 1], p + 40 + (i - 1) * 32
            store_value(at, v)
            if owned then
                if type(v) == "string" then owned[#owned + 1] = { s = U64[at + 16] }
                elseif type(v) == "table" or type(v) == "function" then owned[#owned + 1] = { r = I32[at + 24] } end
            end
        end
        local function int(i, at) I32[p + at] = to_int(ev[i + 1]) end
        local function str(i, at, size)
            local v = ev[i + 1]
            if type(v) == "string" or type(v) == "number" then copy_out(p + at, size, tostring(v)) end
        end
        local function flag(i, at) M8[p + at] = ev[i + 1] == true and 1 or 0 end
        local function message(i)
            if i <= argc then copy_value(p + EV_MESSAGE, p + 40 + (i - 1) * 32) end
        end
        if name == "char" then
            local c = ev[2]
            if type(c) == "string" and #c > 0 then M8[p + EV_CH] = c:byte(1) end
        elseif name == "key" then int(1, EV_KEY) flag(2, EV_HELD)
        elseif name == "key_up" then int(1, EV_KEY)
        elseif name == "paste" then str(1, EV_TEXT, 512)
        elseif name == "mouse_click" or name == "mouse_up" or name == "mouse_drag" then
            int(1, EV_BUTTON) int(2, EV_X) int(3, EV_Y)
        elseif name == "mouse_scroll" then int(1, EV_DIRECTION) int(2, EV_X) int(3, EV_Y)
        elseif name == "monitor_touch" then str(1, EV_SIDE, 64) int(2, EV_X) int(3, EV_Y)
        elseif name == "monitor_resize" or name == "peripheral" or name == "peripheral_detach" or name == "disk"
            or name == "disk_eject" or name == "speaker_audio_empty" or name == "fusion_ignited"
            or name == "centrifuge_crash" then
            str(1, EV_SIDE, 64)
        elseif name == "fusion_quench" or name == "field_failed" or name == "turbine_trip" or name == "reactor_alarm"
            or name == "reactor_scram" then
            str(1, EV_SIDE, 64) str(2, EV_REASON, 64)
        elseif name == "turbine_damaged" then
            str(1, EV_SIDE, 64)
            F64[p + EV_DAMAGE] = num(ev[3])
        elseif name == "machine_done" then str(1, EV_SIDE, 64) int(2, EV_MADE) str(3, EV_REASON, 64)
        elseif name == "fusion_low_fuel" then
            str(1, EV_SIDE, 64)
            L.I64[p + EV_FUEL] = math.floor(num(ev[3]))
        elseif name == "quantum_message" then str(1, EV_SIDE, 64) message(2)
        elseif name == "collision" then
            str(1, EV_SIDE, 64)
            store_collision(p + EV_RESULT, ev[3])
        elseif name == "ar_viewer" then str(1, EV_SIDE, 64) str(2, EV_PLAYER, 64) flag(3, EV_WEARING)
        elseif name == "timer" or name == "alarm" then int(1, EV_ID)
        elseif name == "rednet_message" then int(1, EV_SENDER) message(2) str(3, EV_PROTOCOL, 64)
        elseif name == "modem_message" then
            str(1, EV_SIDE, 64) int(2, EV_CHANNEL) int(3, EV_REPLY) message(4)
            if type(ev[6]) == "number" then
                F64[p + EV_DISTANCE] = ev[6]
                M8[p + EV_HAS_DISTANCE] = 1
            end
        elseif name == "task_complete" then int(1, EV_ID) flag(2, EV_SUCCESS)
        end
    end

    function L.os_wait_event(sret, filter)
        fill_event(sret, pull(false, opt_str(filter)))
        return sret
    end

    function L.os_wait_event_raw(sret, filter)
        fill_event(sret, pull(true, opt_str(filter)))
        return sret
    end

    local function typed_pull(p, raw, filter)
        local ev = pull(raw, filter)
        for _, o in ipairs(typed_owned) do
            if o.s then
                if o.s ~= 0 and L.alloc_size(o.s) then L.free(o.s) end
            else
                refs[o.r] = nil
            end
        end
        typed_owned = {}
        fill_event(p, ev, typed_owned)
    end

    function L.os_pull_event_typed(p) typed_pull(p, false, nil) end
    function L.os_pull_event_typed_filter(p, filter) typed_pull(p, false, opt_str(filter)) end
    function L.os_pull_event_typed_raw(p) typed_pull(p, true, nil) end

    function L.cc_event_count() return (last_event.n or 1) - 1 end
    function L.cc_event_type(i)
        local v = last_event[i + 1]
        local t = type(v)
        if t == "boolean" then return CC_BOOL elseif t == "number" then return CC_NUMBER
        elseif t == "string" then return CC_STRING elseif t == "table" then return CC_TABLE
        elseif t == "function" then return CC_FUNCTION end
        return CC_NIL
    end
    function L.cc_event_number(i)
        local v = last_event[i + 1]
        return type(v) == "number" and v or 0
    end
    function L.cc_event_int(i)
        local v = last_event[i + 1]
        if type(v) ~= "number" then return 0 end
        return L.d2i32(v)
    end
    function L.cc_event_bool(i) return last_event[i + 1] == true end
    function L.cc_event_string(i)
        local v = last_event[i + 1]
        if v == nil then return 0 end
        local p = event_strings[i]
        if not p then
            p = new_cstring(tostring(v))
            event_strings[i] = p
        end
        return p
    end

    local key_names = {}
    function L.keys_get_name(code)
        local name = api("keys").getName(code)
        if not name then return 0 end
        local p = key_names[name]
        if not p then
            p = new_cstring(name)
            key_names[name] = p
        end
        return p
    end

    local function rs() return rawget(_ENV, "redstone") or rawget(_ENV, "rs") or api("redstone") end
    function L.redstone_set_output(side, on) rs().setOutput(cstr(side), on) end
    function L.redstone_get_output(side) return rs().getOutput(cstr(side)) end
    function L.redstone_get_input(side) return rs().getInput(cstr(side)) end
    function L.redstone_set_analog_output(side, v) rs().setAnalogOutput(cstr(side), v) end
    function L.redstone_get_analog_output(side) return rs().getAnalogOutput(cstr(side)) end
    function L.redstone_get_analog_input(side) return rs().getAnalogInput(cstr(side)) end
    function L.redstone_set_bundled_output(side, v) rs().setBundledOutput(cstr(side), v) end
    function L.redstone_get_bundled_output(side) return rs().getBundledOutput(cstr(side)) end
    function L.redstone_get_bundled_input(side) return rs().getBundledInput(cstr(side)) end
    function L.redstone_test_bundled_input(side, c) return rs().testBundledInput(cstr(side), c) end

    local function per() return api("peripheral") end
    function L.peripheral_is_present(side) return per().isPresent(cstr(side)) end
    function L.peripheral_get_type(side, buf, size)
        local t = per().getType(cstr(side))
        if not t then return false end
        copy_out(buf, size, t)
        return true
    end
    function L.peripheral_wrap(sret, side)
        store_value(sret, per().wrap(cstr(side)))
        return sret
    end
    function L.peripheral_find(sret, kind)
        store_value(sret, (per().find(cstr(kind))))
        return sret
    end
    function L.peripheral_get_names(names, max)
        local list = per().getNames()
        for i = 1, math.min(#list, max) do copy_out(names + (i - 1) * 32, 32, list[i]) end
        return #list
    end

    local function rednet() return api("rednet") end
    function L.rednet_open(side) rednet().open(cstr(side)) end
    function L.rednet_close(side) rednet().close(opt_str(side)) end
    function L.rednet_is_open(side) return rednet().isOpen(opt_str(side)) end
    function L.rednet_send(id, msg, proto) return rednet().send(id, cstr(msg), opt_str(proto)) end
    function L.rednet_broadcast(msg, proto) rednet().broadcast(cstr(msg), opt_str(proto)) end
    function L.rednet_receive(proto, timeout, buf, size)
        L.flush_all()
        local id, msg = rednet().receive(opt_str(proto), timeout > 0 and timeout or nil)
        if not id then return -1 end
        copy_out(buf, size, type(msg) == "string" and msg or textutils and textutils.serialize(msg) or tostring(msg))
        return id
    end
    function L.rednet_host(proto, host) rednet().host(cstr(proto), cstr(host)) end
    function L.rednet_lookup(proto, host)
        local id = rednet().lookup(cstr(proto), opt_str(host))
        return id or -1
    end

    local function turtle() return api("turtle") end
    local function t0(name)
        return function()
            L.flush_all()
            return turtle()[name]() and true or false
        end
    end
    local function t1(name)
        return function(n)
            L.flush_all()
            return turtle()[name](n) and true or false
        end
    end
    for cname, lname in pairs {
        forward = "forward", back = "back", up = "up", down = "down", turn_left = "turnLeft", turn_right = "turnRight",
        dig = "dig", dig_up = "digUp", dig_down = "digDown", place = "place", place_up = "placeUp",
        place_down = "placeDown", detect = "detect", detect_up = "detectUp", detect_down = "detectDown",
        compare = "compare", compare_up = "compareUp", compare_down = "compareDown", attack = "attack",
        attack_up = "attackUp", attack_down = "attackDown", equip_left = "equipLeft", equip_right = "equipRight",
    } do
        L["turtle_" .. cname] = t0(lname)
    end
    for cname, lname in pairs {
        drop = "drop", drop_up = "dropUp", drop_down = "dropDown", suck = "suck", suck_up = "suckUp",
        suck_down = "suckDown", refuel = "refuel", craft = "craft",
    } do
        L["turtle_" .. cname] = t1(lname)
    end
    function L.turtle_select(slot) return turtle().select(slot) and true or false end
    function L.turtle_get_selected_slot() return turtle().getSelectedSlot() end
    function L.turtle_get_item_count(slot) return turtle().getItemCount(slot) end
    function L.turtle_get_item_space(slot) return turtle().getItemSpace(slot) end
    function L.turtle_get_item_name(slot, buf, size)
        local d = turtle().getItemDetail(slot)
        if not d then return false end
        copy_out(buf, size, d.name)
        return true
    end
    function L.turtle_transfer_to(slot, n) return turtle().transferTo(slot, n) and true or false end
    function L.turtle_get_fuel_level()
        local f = turtle().getFuelLevel()
        if f == "unlimited" then return -1 end
        return f
    end
    function L.turtle_get_fuel_limit()
        local f = turtle().getFuelLimit()
        if f == "unlimited" then return -1 end
        return f
    end
    local function inspect(name)
        return function(buf, size)
            L.flush_all()
            local ok, d = turtle()[name]()
            if not ok then return false end
            copy_out(buf, size, type(d) == "table" and d.name or "")
            return true
        end
    end
    L.turtle_inspect = inspect("inspect")
    L.turtle_inspect_up = inspect("inspectUp")
    L.turtle_inspect_down = inspect("inspectDown")

    local function fsys() return api("fs") end
    local function path(p)
        local s = cstr(p)
        local sh = rawget(_ENV, "shell")
        if sh and sh.resolve and s:sub(1, 1) ~= "/" then s = sh.resolve(s) end
        return s
    end
    function L.fs_exists(p) return fsys().exists(path(p)) end
    function L.fs_is_dir(p) return fsys().isDir(path(p)) end
    function L.fs_is_read_only(p) return fsys().isReadOnly(path(p)) end
    function L.fs_make_dir(p) return (pcall(fsys().makeDir, path(p))) end
    function L.fs_delete(p) return (pcall(fsys().delete, path(p))) end
    function L.fs_copy(a, b) return (pcall(fsys().copy, path(a), path(b))) end
    function L.fs_move(a, b) return (pcall(fsys().move, path(a), path(b))) end
    function L.fs_get_size(p)
        local ok, n = pcall(fsys().getSize, path(p))
        return ok and n or -1
    end
    function L.fs_get_free_space(p)
        local n = fsys().getFreeSpace(path(p))
        if n == "unlimited" then return -1 end
        return n
    end
    function L.fs_list(p, names, max)
        local ok, list = pcall(fsys().list, path(p))
        if not ok then return -1 end
        for i = 1, math.min(#list, max) do copy_out(names + (i - 1) * 64, 64, list[i]) end
        return #list
    end

    function L.gps_locate(timeout, xp, yp, zp)
        L.flush_all()
        local x, y, z = api("gps").locate(timeout > 0 and timeout or nil)
        if not x then return false end
        if xp ~= 0 then F64[xp] = x end
        if yp ~= 0 then F64[yp] = y end
        if zp ~= 0 then F64[zp] = z end
        return true
    end

    function L.shell_run(cmd)
        L.flush_all()
        return api("shell").run(cstr(cmd)) and true or false
    end
    local shell_dir_str
    function L.shell_dir()
        if shell_dir_str then L.free(shell_dir_str) end
        shell_dir_str = new_cstring(api("shell").dir())
        return shell_dir_str
    end

    local function has(name, kind) return kind ~= nil and per().hasType(name, kind) == true end

    local function has_any(name, kinds)
        for _, kind in ipairs(kinds) do
            if has(name, kind) then return true end
        end
        return false
    end

    local function names_of(kinds)
        local out = {}
        for _, name in ipairs(per().getNames()) do
            if has_any(name, kinds) then out[#out + 1] = name end
        end
        return out
    end

    local function dev(d, method, ...)
        L.flush_out()
        return per().call(cstr(d), method, ...)
    end

    local function str_out(buf, size, v)
        if type(v) ~= "string" then return false end
        copy_out(buf, size, v)
        return true
    end

    local function put2(ap, bp, a, b)
        if ap ~= 0 then I32[ap] = to_int(a) end
        if bp ~= 0 then I32[bp] = to_int(b) end
    end

    local function list_out(arr, max, list)
        if type(list) ~= "table" then return -1 end
        for i = 1, math.min(#list, max) do copy_out(arr + (i - 1) * 64, 64, tostring(list[i])) end
        return #list
    end

    local function opt_num(n) if n <= 0 then return nil end return n end

    for prefix, kinds in pairs {
        monitor = { "monitor" }, holoprojector = { "holoprojector" }, printer = { "printer" },
        speaker = { "speaker" }, drive = { "drive" }, modem = { "modem" }, redstone_relay = { "redstone_relay" },
        computer = { "computer", "turtle" }, command_block = { "command" }, quantum_relay = { "quantum_relay" },
        workbench = { "workbench" }, inventory = { "inventory" }, fluid_storage = { "fluid_storage" },
        energy_storage = { "energy_storage" }, solar_panel = { "solar_panel" }, capacitor = { "capacitor" },
        fusion_reactor = { "fusion_reactor" }, quantum_processor = { "quantum_processor" },
        quantum_link = { "quantum_link" }, particle_collider = { "particle_collider" },
        field_generator = { "field_generator" }, ar_controller = { "ar_controller" },
        boiler = { "boiler" }, steam_turbine = { "steam_turbine" }, wind_turbine = { "wind_turbine" },
        hydro_turbine = { "hydro_turbine" }, fission_reactor = { "fission_reactor" }, rtg = { "rtg" },
        battery_bank = { "battery_bank" }, grid_interface = { "grid_interface" }, lamp = { "lamp" },
        machine = { "machine", "electric_furnace", "crusher", "arc_furnace" }, centrifuge = { "centrifuge" },
    } do
        L[prefix .. "_find"] = function(out)
            local found = names_of(kinds)[1]
            if not found then return false end
            copy_out(out, 64, found)
            return true
        end
        L[prefix .. "_find_all"] = function(out, max)
            local found = names_of(kinds)
            for i = 1, math.min(#found, max) do copy_out(out + (i - 1) * 64, 64, found[i]) end
            return #found
        end
        L[prefix .. "_wrap"] = function(out, name)
            local n = cstr(name)
            if not has_any(n, kinds) then return false end
            copy_out(out, 64, n)
            return true
        end
        L[prefix .. "_name"] = function(d) return d end
        L[prefix .. "_call"] = function(d, method, argc, argv, results, max)
            return store_results(results, max, dev(d, cstr(method), table.unpack(load_args(argc, argv), 1, argc)))
        end
    end

    local function rgb(r, g, b)
        local function byte(v) return math.floor(num(v) * 255 + 0.5) % 256 end
        return byte(r) * 65536 + byte(g) * 256 + byte(b)
    end

    for _, P in ipairs { "monitor", "holoprojector" } do
        L[P .. "_write"] = function(d, s) dev(d, "write", cstr(s)) end
        L[P .. "_blit"] = function(d, s, fg, bg) dev(d, "blit", cstr(s), cstr(fg), cstr(bg)) end
        L[P .. "_clear"] = function(d) dev(d, "clear") end
        L[P .. "_clear_line"] = function(d) dev(d, "clearLine") end
        L[P .. "_scroll"] = function(d, n) dev(d, "scroll", n) end
        L[P .. "_set_cursor_pos"] = function(d, x, y) dev(d, "setCursorPos", x, y) end
        L[P .. "_get_cursor_pos"] = function(d, xp, yp) put2(xp, yp, dev(d, "getCursorPos")) end
        L[P .. "_set_cursor_blink"] = function(d, on) dev(d, "setCursorBlink", on) end
        L[P .. "_get_cursor_blink"] = function(d) return dev(d, "getCursorBlink") == true end
        L[P .. "_get_size"] = function(d, wp, hp) put2(wp, hp, dev(d, "getSize")) end
        L[P .. "_set_text_color"] = function(d, c) dev(d, "setTextColour", c) end
        L[P .. "_get_text_color"] = function(d) return to_int((dev(d, "getTextColour"))) end
        L[P .. "_set_background_color"] = function(d, c) dev(d, "setBackgroundColour", c) end
        L[P .. "_get_background_color"] = function(d) return to_int((dev(d, "getBackgroundColour"))) end
        L[P .. "_is_color"] = function(d) return dev(d, "isColour") == true end
        L[P .. "_set_palette_color"] = function(d, c, value) dev(d, "setPaletteColour", c, value) end
        L[P .. "_get_palette_color"] = function(d, c) return rgb(dev(d, "getPaletteColour", c)) end
        L[P .. "_write_at"] = function(d, x, y, s, fg, bg)
            dev(d, "setCursorPos", x, y)
            if fg ~= 0 then dev(d, "setTextColour", fg) end
            if bg ~= 0 then dev(d, "setBackgroundColour", bg) end
            dev(d, "write", cstr(s))
        end
    end

    function L.monitor_set_text_scale(d, s) dev(d, "setTextScale", s) end
    function L.monitor_get_text_scale(d) return num((dev(d, "getTextScale"))) end
    function L.holoprojector_set_size(d, w, h) dev(d, "setSize", w, h) end
    function L.holoprojector_set_scale(d, s) dev(d, "setScale", s) end
    function L.holoprojector_get_scale(d) return num((dev(d, "getScale"))) end
    function L.holoprojector_set_opacity(d, o) dev(d, "setOpacity", o) end
    function L.holoprojector_get_opacity(d) return num((dev(d, "getOpacity"))) end

    function L.printer_new_page(d) return dev(d, "newPage") == true end
    function L.printer_end_page(d) return dev(d, "endPage") == true end
    function L.printer_write(d, s) dev(d, "write", cstr(s)) end
    function L.printer_set_cursor_pos(d, x, y) dev(d, "setCursorPos", x, y) end
    function L.printer_get_cursor_pos(d, xp, yp) put2(xp, yp, dev(d, "getCursorPos")) end
    function L.printer_get_page_size(d, wp, hp) put2(wp, hp, dev(d, "getPageSize")) end
    function L.printer_set_page_title(d, t) dev(d, "setPageTitle", opt_str(t)) end
    function L.printer_get_ink_level(d) return to_int((dev(d, "getInkLevel"))) end
    function L.printer_get_paper_level(d) return to_int((dev(d, "getPaperLevel"))) end

    function L.speaker_play_note(d, inst, volume, pitch) return dev(d, "playNote", cstr(inst), volume, pitch) == true end
    function L.speaker_play_sound(d, name, volume, pitch) return dev(d, "playSound", cstr(name), volume, pitch) == true end
    function L.speaker_play_audio(d, samples, count, volume)
        local t = {}
        for i = 1, count do t[i] = I32[samples + (i - 1) * 4] end
        return dev(d, "playAudio", t, volume) == true
    end
    function L.speaker_stop(d) dev(d, "stop") end

    function L.drive_is_disk_present(d) return dev(d, "isDiskPresent") == true end
    function L.drive_get_disk_label(d, buf, size) return str_out(buf, size, (dev(d, "getDiskLabel"))) end
    function L.drive_set_disk_label(d, label) dev(d, "setDiskLabel", opt_str(label)) end
    function L.drive_has_data(d) return dev(d, "hasData") == true end
    function L.drive_get_mount_path(d, buf, size) return str_out(buf, size, (dev(d, "getMountPath"))) end
    function L.drive_has_audio(d) return dev(d, "hasAudio") == true end
    function L.drive_get_audio_title(d, buf, size) return str_out(buf, size, (dev(d, "getAudioTitle"))) end
    function L.drive_play_audio(d) dev(d, "playAudio") end
    function L.drive_stop_audio(d) dev(d, "stopAudio") end
    function L.drive_eject_disk(d) dev(d, "ejectDisk") end
    function L.drive_get_disk_id(d)
        local id = dev(d, "getDiskID")
        if type(id) ~= "number" then return -1 end
        return to_int(id)
    end

    function L.modem_open(d, ch) dev(d, "open", ch) end
    function L.modem_is_open(d, ch) return dev(d, "isOpen", ch) == true end
    function L.modem_close(d, ch) dev(d, "close", ch) end
    function L.modem_close_all(d) dev(d, "closeAll") end
    function L.modem_transmit(d, ch, reply, msg) dev(d, "transmit", ch, reply, cstr(msg)) end
    function L.modem_transmit_value(d, ch, reply, msg) dev(d, "transmit", ch, reply, load_value(msg)) end
    function L.modem_is_wireless(d) return dev(d, "isWireless") == true end
    function L.modem_get_names_remote(d, arr, max) return math.max(list_out(arr, max, (dev(d, "getNamesRemote"))), 0) end
    function L.modem_is_present_remote(d, name) return dev(d, "isPresentRemote", cstr(name)) == true end
    function L.modem_get_type_remote(d, name, buf, size)
        return str_out(buf, size, (dev(d, "getTypeRemote", cstr(name))))
    end
    function L.modem_has_type_remote(d, name, kind) return dev(d, "hasTypeRemote", cstr(name), cstr(kind)) == true end
    function L.modem_get_methods_remote(d, name, arr, max)
        return list_out(arr, max, (dev(d, "getMethodsRemote", cstr(name))))
    end
    function L.modem_call_remote(d, name, method, argc, argv, results, max)
        return store_results(results, max,
            dev(d, "callRemote", cstr(name), cstr(method), table.unpack(load_args(argc, argv), 1, argc)))
    end
    function L.modem_get_name_local(d, buf, size) return str_out(buf, size, (dev(d, "getNameLocal"))) end

    function L.redstone_relay_set_output(d, side, on) dev(d, "setOutput", cstr(side), on) end
    function L.redstone_relay_get_output(d, side) return dev(d, "getOutput", cstr(side)) == true end
    function L.redstone_relay_get_input(d, side) return dev(d, "getInput", cstr(side)) == true end
    function L.redstone_relay_set_analog_output(d, side, v) dev(d, "setAnalogOutput", cstr(side), v) end
    function L.redstone_relay_get_analog_output(d, side) return to_int((dev(d, "getAnalogOutput", cstr(side)))) end
    function L.redstone_relay_get_analog_input(d, side) return to_int((dev(d, "getAnalogInput", cstr(side)))) end
    function L.redstone_relay_set_bundled_output(d, side, v) dev(d, "setBundledOutput", cstr(side), v) end
    function L.redstone_relay_get_bundled_output(d, side) return to_int((dev(d, "getBundledOutput", cstr(side)))) end
    function L.redstone_relay_get_bundled_input(d, side) return to_int((dev(d, "getBundledInput", cstr(side)))) end
    function L.redstone_relay_test_bundled_input(d, side, c)
        return dev(d, "testBundledInput", cstr(side), c) == true
    end

    function L.computer_turn_on(d) dev(d, "turnOn") end
    function L.computer_shutdown(d) dev(d, "shutdown") end
    function L.computer_reboot(d) dev(d, "reboot") end
    function L.computer_get_id(d) return to_int((dev(d, "getID"))) end
    function L.computer_is_on(d) return dev(d, "isOn") == true end
    function L.computer_get_label(d, buf, size) return str_out(buf, size, (dev(d, "getLabel"))) end

    local function ok_error(buf, size, ok, err)
        if buf ~= 0 then copy_out(buf, size, ok and "" or tostring(err or "")) end
        return ok == true
    end

    function L.command_block_get_command(d, buf, size) return str_out(buf, size, (dev(d, "getCommand"))) end
    function L.command_block_set_command(d, cmd) dev(d, "setCommand", cstr(cmd)) end
    function L.command_block_run_command(d, buf, size) return ok_error(buf, size, dev(d, "runCommand")) end

    function L.quantum_relay_is_enabled(d) return dev(d, "isEnabled") == true end
    function L.quantum_relay_set_enabled(d, on) dev(d, "setEnabled", on) end
    function L.quantum_relay_get_stats(sret, d)
        store_value(sret, (dev(d, "getStats")))
        return sret
    end

    function L.workbench_craft(d, count, buf, size)
        L.flush_all()
        return ok_error(buf, size, dev(d, "craft", opt_num(count)))
    end

    local function store_item(p, slot, item)
        L.zero(p, 104)
        I32[p] = slot
        I32[p + 4] = to_int(item.count)
        copy_out(p + 8, 64, tostring(item.name or ""))
        store_value(p + 72, item)
    end

    function L.inventory_size(d) return to_int((dev(d, "size"))) end
    function L.inventory_list(d, items, max)
        local list = dev(d, "list")
        if type(list) ~= "table" then return 0 end
        local slots = {}
        for slot, item in pairs(list) do
            if type(slot) == "number" and type(item) == "table" then slots[#slots + 1] = slot end
        end
        table.sort(slots)
        for i = 1, math.min(#slots, max) do store_item(items + (i - 1) * 104, slots[i], list[slots[i]]) end
        return #slots
    end
    function L.inventory_get_item_detail(d, slot, p)
        local item = dev(d, "getItemDetail", slot)
        if type(item) ~= "table" then return false end
        if p ~= 0 then store_item(p, slot, item) end
        return true
    end
    function L.inventory_get_item_limit(d, slot) return to_int((dev(d, "getItemLimit", slot))) end
    function L.inventory_push_items(d, to, slot, limit, to_slot)
        return to_int((dev(d, "pushItems", cstr(to), slot, opt_num(limit), opt_num(to_slot))))
    end
    function L.inventory_pull_items(d, from, slot, limit, to_slot)
        return to_int((dev(d, "pullItems", cstr(from), slot, opt_num(limit), opt_num(to_slot))))
    end

    function L.fluid_storage_tanks(d, out, max)
        local tanks = dev(d, "tanks")
        if type(tanks) ~= "table" then return 0 end
        for i = 1, math.min(#tanks, max) do
            local p, t = out + (i - 1) * 68, tanks[i]
            L.zero(p, 68)
            copy_out(p, 64, tostring(t.name or ""))
            I32[p + 64] = to_int(t.amount)
        end
        return #tanks
    end
    function L.fluid_storage_push_fluid(d, to, limit, fluid)
        return to_int((dev(d, "pushFluid", cstr(to), opt_num(limit), opt_str(fluid))))
    end
    function L.fluid_storage_pull_fluid(d, from, limit, fluid)
        return to_int((dev(d, "pullFluid", cstr(from), opt_num(limit), opt_str(fluid))))
    end

    function L.energy_storage_get_energy(d) return math.floor(num((dev(d, "getEnergy")))) end
    function L.energy_storage_get_energy_capacity(d) return math.floor(num((dev(d, "getEnergyCapacity")))) end

    local function energy_of(d, method) return math.floor(num((dev(d, method)))) end
    for _, prefix in ipairs {
        "solar_panel", "capacitor", "fusion_reactor", "quantum_processor", "quantum_link", "particle_collider",
        "field_generator", "steam_turbine", "wind_turbine", "hydro_turbine", "rtg", "battery_bank", "machine",
        "centrifuge",
    } do
        L[prefix .. "_get_energy"] = function(d) return energy_of(d, "getEnergy") end
        L[prefix .. "_get_energy_capacity"] = function(d) return energy_of(d, "getEnergyCapacity") end
    end

    local function opt_neg(n) if n < 0 then return nil end return n end

    function L.solar_panel_get_output(d) return to_int((dev(d, "getOutput"))) end
    function L.solar_panel_get_light(d) return to_int((dev(d, "getLight"))) end
    function L.solar_panel_can_see_sky(d) return dev(d, "canSeeSky") == true end

    function L.capacitor_get_fill(d) return num((dev(d, "getFill"))) end
    function L.capacitor_get_input_rate(d) return energy_of(d, "getInputRate") end
    function L.capacitor_get_output_rate(d) return energy_of(d, "getOutputRate") end
    function L.capacitor_set_output(d, side, on) dev(d, "setOutput", cstr(side), on) end
    function L.capacitor_get_output(d, side) return dev(d, "getOutput", cstr(side)) == true end
    function L.capacitor_get_outputs(d, p)
        local outputs = dev(d, "getOutputs")
        if type(outputs) ~= "table" then outputs = {} end
        for i, side in ipairs { "north", "south", "east", "west", "up", "down" } do
            M8[p + i - 1] = outputs[side] == true and 1 or 0
        end
    end

    function L.fusion_reactor_ignite(d, buf, size) return ok_error(buf, size, dev(d, "ignite")) end
    function L.fusion_reactor_scram(d) dev(d, "scram") end
    function L.fusion_reactor_is_ignited(d) return dev(d, "isIgnited") == true end
    for cname, lname in pairs {
        temperature = "getTemperature", density = "getDensity", field_strength = "getFieldStrength",
        field_target = "getFieldTarget", required_field = "getRequiredField", stability = "getStability",
        heating = "getHeating", injection_rate = "getInjectionRate", reaction_rate = "getReactionRate",
        power_output = "getPowerOutput", net_output = "getNetOutput",
    } do
        L["fusion_reactor_get_" .. cname] = function(d) return num((dev(d, lname))) end
    end
    function L.fusion_reactor_set_field_strength(d, v) dev(d, "setFieldStrength", v) end
    function L.fusion_reactor_set_heating(d, v) dev(d, "setHeating", v) end
    function L.fusion_reactor_set_injection_rate(d, v) dev(d, "setInjectionRate", v) end
    function L.fusion_reactor_get_fuel(d) return energy_of(d, "getFuel") end
    function L.fusion_reactor_get_coils(d) return to_int((dev(d, "getCoils"))) end

    function L.quantum_processor_reset(d, n) dev(d, "reset", n) end
    function L.quantum_processor_get_qubits(d) return to_int((dev(d, "getQubits"))) end
    for _, gate in ipairs { "h", "x", "y", "z", "s", "t" } do
        L["quantum_processor_" .. gate] = function(d, q) dev(d, gate, q) end
    end
    for _, gate in ipairs { "rx", "ry", "rz" } do
        L["quantum_processor_" .. gate] = function(d, q, angle) dev(d, gate, q, angle) end
    end
    for _, gate in ipairs { "cnot", "cz", "swap" } do
        L["quantum_processor_" .. gate] = function(d, a, b) dev(d, gate, a, b) end
    end
    function L.quantum_processor_toffoli(d, a, b, target) dev(d, "toffoli", a, b, target) end
    function L.quantum_processor_measure(d, q) return to_int((dev(d, "measure", q))) end
    function L.quantum_processor_measure_all(d, buf, size) return str_out(buf, size, (dev(d, "measureAll"))) end
    function L.quantum_processor_get_probability(d, q) return num((dev(d, "getProbability", q))) end
    function L.quantum_processor_get_probabilities(d, out, max)
        local list = dev(d, "getProbabilities")
        if type(list) ~= "table" then return 0 end
        for i = 1, math.min(#list, max) do F64[out + (i - 1) * 8] = num(list[i]) end
        return #list
    end
    function L.quantum_processor_get_amplitudes(d, out, max)
        local list = dev(d, "getAmplitudes")
        if type(list) ~= "table" then return 0 end
        for i = 1, math.min(#list, max) do
            local a = type(list[i]) == "table" and list[i] or {}
            F64[out + (i - 1) * 16] = num(a.re)
            F64[out + (i - 1) * 16 + 8] = num(a.im)
        end
        return #list
    end
    function L.quantum_processor_run(d, circuit, p)
        local r = dev(d, "run", cstr(circuit))
        if type(r) ~= "table" then r = {} end
        L.zero(p, 1032)
        I32[p] = to_int(r.gates)
        local list = type(r.measurements) == "table" and r.measurements or {}
        I32[p + 4] = #list
        for i = 1, math.min(#list, 64) do
            local m = list[i]
            if type(m) == "number" then m = m == 1 and "1" or "0" end
            copy_out(p + 8 + (i - 1) * 16, 16, tostring(m))
        end
    end
    function L.quantum_processor_random(d, bits) return to_int((dev(d, "random", bits))) end

    function L.quantum_link_is_linked(d) return dev(d, "isLinked") == true end
    function L.quantum_link_get_partner(d, p)
        local partner = dev(d, "getPartner")
        if type(partner) ~= "table" then return false end
        if p ~= 0 then
            L.zero(p, 76)
            I32[p] = to_int(partner.x)
            I32[p + 4] = to_int(partner.y)
            I32[p + 8] = to_int(partner.z)
            copy_out(p + 12, 64, tostring(partner.dimension or ""))
        end
        return true
    end
    function L.quantum_link_send(d, msg) return dev(d, "send", cstr(msg)) == true end
    function L.quantum_link_send_value(d, msg) return dev(d, "send", load_value(msg)) == true end
    function L.quantum_link_transfer_items(d, limit, buf, size)
        local moved, why = dev(d, "transferItems", opt_num(limit))
        if buf ~= 0 then copy_out(buf, size, why and tostring(why) or "") end
        return to_int(moved)
    end
    function L.quantum_link_transfer_energy(d, amount)
        return math.floor(num((dev(d, "transferEnergy", L.tonum64(amount)))))
    end
    function L.quantum_link_get_items(d, items, max)
        local list = dev(d, "getItems")
        if type(list) ~= "table" then return 0 end
        for i = 1, math.min(#list, max) do
            local item = type(list[i]) == "table" and list[i] or {}
            store_item(items + (i - 1) * 104, to_int(item.slot), item)
        end
        return #list
    end

    function L.particle_collider_is_ring_complete(d, buf, size) return ok_error(buf, size, dev(d, "isRingComplete")) end
    function L.particle_collider_get_ring_length(d) return to_int((dev(d, "getRingLength"))) end
    function L.particle_collider_get_max_energy(d) return num((dev(d, "getMaxEnergy"))) end
    function L.particle_collider_get_beam_energy(d) return num((dev(d, "getBeamEnergy"))) end
    function L.particle_collider_set_beam_energy(d, tev) dev(d, "setBeamEnergy", tev) end
    function L.particle_collider_get_collision_cost(d) return energy_of(d, "getCollisionCost") end
    function L.particle_collider_is_busy(d) return dev(d, "isBusy") == true end
    function L.particle_collider_collide(d, buf, size) return ok_error(buf, size, dev(d, "collide")) end
    function L.particle_collider_get_last_collision(d, p)
        local c = dev(d, "getLastCollision")
        if type(c) ~= "table" then return false end
        if p ~= 0 then store_collision(p, c) end
        return true
    end

    function L.field_generator_set_mode(d, mode) dev(d, "setMode", cstr(mode)) end
    function L.field_generator_get_mode(d, buf, size) return str_out(buf, size, (dev(d, "getMode"))) end
    function L.field_generator_set_radius(d, r) dev(d, "setRadius", r) end
    function L.field_generator_get_radius(d) return to_int((dev(d, "getRadius"))) end
    function L.field_generator_set_strength(d, v) dev(d, "setStrength", v) end
    function L.field_generator_get_strength(d) return num((dev(d, "getStrength"))) end
    function L.field_generator_set_targets(d, items, mobs, players) dev(d, "setTargets", items, mobs, players) end
    function L.field_generator_get_targets(d, ip, mp, pp)
        local t = dev(d, "getTargets")
        if type(t) ~= "table" then t = {} end
        if ip ~= 0 then M8[ip] = t.items == true and 1 or 0 end
        if mp ~= 0 then M8[mp] = t.mobs == true and 1 or 0 end
        if pp ~= 0 then M8[pp] = t.players == true and 1 or 0 end
    end
    function L.field_generator_is_active(d) return dev(d, "isActive") == true end
    function L.field_generator_get_cost(d) return energy_of(d, "getCost") end
    function L.field_generator_get_entities(d, out, max)
        local list = dev(d, "getEntities")
        if type(list) ~= "table" then return 0 end
        for i = 1, math.min(#list, max) do
            local p, e = out + (i - 1) * 160, type(list[i]) == "table" and list[i] or {}
            L.zero(p, 160)
            F64[p] = num(e.x)
            F64[p + 8] = num(e.y)
            F64[p + 16] = num(e.z)
            F64[p + 24] = num(e.distance)
            copy_out(p + 32, 64, tostring(e.name or ""))
            copy_out(p + 96, 64, tostring(e.type or ""))
        end
        return #list
    end

    function L.ar_controller_clear(d) dev(d, "clear") end
    function L.ar_controller_add_text(d, x, y, text, colour, scale)
        return to_int((dev(d, "addText", x, y, cstr(text), opt_neg(colour), opt_neg(scale))))
    end
    function L.ar_controller_add_rect(d, x, y, w, h, colour, alpha)
        return to_int((dev(d, "addRect", x, y, w, h, opt_neg(colour), opt_neg(alpha))))
    end
    function L.ar_controller_add_line(d, x1, y1, x2, y2, colour)
        return to_int((dev(d, "addLine", x1, y1, x2, y2, opt_neg(colour))))
    end
    function L.ar_controller_add_bar(d, x, y, w, h, value, colour, background)
        return to_int((dev(d, "addBar", x, y, w, h, value, opt_neg(colour), opt_neg(background))))
    end
    function L.ar_controller_set_text(d, id, text) dev(d, "setText", id, cstr(text)) end
    function L.ar_controller_set_value(d, id, v) dev(d, "setValue", id, v) end
    function L.ar_controller_set_colour(d, id, c) dev(d, "setColour", id, c) end
    function L.ar_controller_move(d, id, x, y) dev(d, "move", id, x, y) end
    function L.ar_controller_remove(d, id) return dev(d, "remove", id) == true end
    function L.ar_controller_set_visible(d, on) dev(d, "setVisible", on) end
    function L.ar_controller_is_visible(d) return dev(d, "isVisible") == true end
    function L.ar_controller_get_players(d, arr, max) return math.max(list_out(arr, max, (dev(d, "getPlayers"))), 0) end
    function L.ar_controller_get_size(d, wp, hp) put2(wp, hp, dev(d, "getSize")) end
    function L.ar_controller_get_element_count(d) return to_int((dev(d, "getElementCount"))) end

    function L.boiler_get_temperature(d) return num((dev(d, "getTemperature"))) end
    function L.boiler_get_steam_rate(d) return to_int((dev(d, "getSteamRate"))) end
    function L.boiler_get_burn_rate(d) return num((dev(d, "getBurnRate"))) end
    function L.boiler_set_burn_rate(d, rate) dev(d, "setBurnRate", rate) end
    function L.boiler_get_water_sources(d) return to_int((dev(d, "getWaterSources"))) end
    function L.boiler_get_lava_sources(d) return to_int((dev(d, "getLavaSources"))) end
    function L.boiler_get_fuel(d, p)
        local fuel = dev(d, "getFuel")
        if type(fuel) ~= "table" then return false end
        if p ~= 0 then store_item(p, 0, fuel) end
        return true
    end
    function L.boiler_get_burn_time(d) return to_int((dev(d, "getBurnTime"))) end

    function L.steam_turbine_get_rotor_speed(d) return num((dev(d, "getRotorSpeed"))) end
    function L.steam_turbine_get_steam_rate(d) return to_int((dev(d, "getSteamRate"))) end
    function L.steam_turbine_get_valve(d) return num((dev(d, "getValve"))) end
    function L.steam_turbine_set_valve(d, v) dev(d, "setValve", v) end
    function L.steam_turbine_get_load(d) return num((dev(d, "getLoad"))) end
    function L.steam_turbine_set_load(d, v) dev(d, "setLoad", v) end
    function L.steam_turbine_get_efficiency(d) return num((dev(d, "getEfficiency"))) end
    function L.steam_turbine_get_output(d) return energy_of(d, "getOutput") end
    function L.steam_turbine_is_tripped(d) return dev(d, "isTripped") == true end
    function L.steam_turbine_reset(d) return dev(d, "reset") == true end

    function L.wind_turbine_get_wind_speed(d) return num((dev(d, "getWindSpeed"))) end
    function L.wind_turbine_get_rotor_speed(d) return num((dev(d, "getRotorSpeed"))) end
    function L.wind_turbine_get_pitch(d) return num((dev(d, "getPitch"))) end
    function L.wind_turbine_set_pitch(d, degrees) dev(d, "setPitch", degrees) end
    function L.wind_turbine_get_brake(d) return dev(d, "getBrake") == true end
    function L.wind_turbine_set_brake(d, on) dev(d, "setBrake", on) end
    function L.wind_turbine_get_output(d) return energy_of(d, "getOutput") end
    function L.wind_turbine_get_damage(d) return num((dev(d, "getDamage"))) end
    function L.wind_turbine_is_broken(d) return dev(d, "isBroken") == true end
    function L.wind_turbine_get_obstruction(d) return num((dev(d, "getObstruction"))) end
    function L.wind_turbine_get_blade_length(d) return num((dev(d, "getBladeLength"))) end
    function L.wind_turbine_get_rated_speed(d) return num((dev(d, "getRatedSpeed"))) end
    function L.wind_turbine_get_rated_power(d) return energy_of(d, "getRatedPower") end

    function L.hydro_turbine_get_flow(d) return to_int((dev(d, "getFlow"))) end
    function L.hydro_turbine_get_gate(d) return num((dev(d, "getGate"))) end
    function L.hydro_turbine_set_gate(d, v) dev(d, "setGate", v) end
    function L.hydro_turbine_get_output(d) return energy_of(d, "getOutput") end

    function L.fission_reactor_get_control_rods(d) return num((dev(d, "getControlRods"))) end
    function L.fission_reactor_set_control_rods(d, v) dev(d, "setControlRods", v) end
    function L.fission_reactor_scram(d) dev(d, "scram") end
    for cname, lname in pairs {
        power = "getPower", reactivity = "getReactivity", temperature = "getTemperature",
        max_temperature = "getMaxTemperature", xenon = "getXenon", shielding = "getShielding",
        radiation = "getRadiation",
    } do
        L["fission_reactor_get_" .. cname] = function(d) return num((dev(d, lname))) end
    end
    for cname, lname in pairs {
        steam_rate = "getSteamRate", fuel_rods = "getFuelRods", coolant = "getCoolant", moderators = "getModerators",
    } do
        L["fission_reactor_get_" .. cname] = function(d) return to_int((dev(d, lname))) end
    end
    function L.fission_reactor_get_fuel(d, out, max)
        local list = dev(d, "getFuel")
        if type(list) ~= "table" then return 0 end
        for i = 1, math.min(#list, max) do
            local p, rod = out + (i - 1) * 16, type(list[i]) == "table" and list[i] or {}
            L.zero(p, 16)
            I32[p] = to_int(rod.slot)
            F64[p + 8] = num(rod.burnup)
        end
        return #list
    end

    function L.rtg_get_output(d) return energy_of(d, "getOutput") end
    function L.rtg_get_fuel_rods(d) return to_int((dev(d, "getFuelRods"))) end
    function L.rtg_get_fuel_left(d) return num((dev(d, "getFuelLeft"))) end

    function L.battery_bank_get_fill(d) return num((dev(d, "getFill"))) end
    function L.battery_bank_get_input_rate(d) return energy_of(d, "getInputRate") end
    function L.battery_bank_get_output_rate(d) return energy_of(d, "getOutputRate") end
    function L.battery_bank_get_mode(d, buf, size) return str_out(buf, size, (dev(d, "getMode"))) end
    function L.battery_bank_set_mode(d, mode) dev(d, "setMode", cstr(mode)) end

    function L.grid_interface_get_devices(d, out, max)
        local list = dev(d, "getDevices")
        if type(list) ~= "table" then return 0 end
        for i = 1, math.min(#list, max) do
            local p, device = out + (i - 1) * 128, type(list[i]) == "table" and list[i] or {}
            L.zero(p, 128)
            copy_out(p, 64, tostring(device.name or ""))
            copy_out(p + 64, 64, tostring(device.type or ""))
        end
        return #list
    end
    for cname, lname in pairs {
        supply = "getSupply", demand = "getDemand", transfer = "getTransfer", stored = "getStored",
        storage_capacity = "getStorageCapacity", limit = "getLimit",
    } do
        L["grid_interface_get_" .. cname] = function(d) return energy_of(d, lname) end
    end
    function L.grid_interface_is_powered(d) return dev(d, "isPowered") == true end
    function L.grid_interface_get_cable_count(d) return to_int((dev(d, "getCableCount"))) end

    function L.lamp_set_on(d, on) dev(d, "setOn", on) end
    function L.lamp_is_on(d) return dev(d, "isOn") == true end
    function L.lamp_set_brightness(d, level) dev(d, "setBrightness", level) end
    function L.lamp_get_brightness(d) return to_int((dev(d, "getBrightness"))) end
    function L.lamp_set_colour(d, rgb) dev(d, "setColour", rgb) end
    function L.lamp_get_colour(d) return to_int((dev(d, "getColour"))) end
    function L.lamp_is_powered(d) return dev(d, "isPowered") == true end
    function L.lamp_is_lit(d) return dev(d, "isLit") == true end
    function L.lamp_get_kind(d, buf, size) return str_out(buf, size, (dev(d, "getKind"))) end
    function L.lamp_get_power_use(d) return energy_of(d, "getPowerUse") end

    local function store_recipe(p, r)
        L.zero(p, 952)
        L.I64[p] = math.floor(num(r.energy))
        I32[p + 8] = to_int(r.time)
        if type(r.output) == "table" then store_item(p + 16, to_int(r.output.slot), r.output) end
        local inputs = type(r.inputs) == "table" and r.inputs or {}
        local n = math.min(#inputs, 8)
        I32[p + 12] = n
        for i = 1, n do
            local input = type(inputs[i]) == "table" and inputs[i] or {}
            store_item(p + 120 + (i - 1) * 104, to_int(input.slot), input)
        end
    end

    for _, P in ipairs { "machine", "centrifuge" } do
        L[P .. "_start"] = function(d, count, buf, size) return ok_error(buf, size, dev(d, "start", opt_num(count))) end
        L[P .. "_stop"] = function(d) dev(d, "stop") end
        L[P .. "_is_running"] = function(d) return dev(d, "isRunning") == true end
        L[P .. "_get_remaining"] = function(d)
            local n = dev(d, "getRemaining")
            if type(n) ~= "number" then return -1 end
            return to_int(n)
        end
        L[P .. "_get_progress"] = function(d) return num((dev(d, "getProgress"))) end
        L[P .. "_get_recipe"] = function(d, p)
            local r = dev(d, "getRecipe")
            if type(r) ~= "table" then return false end
            if p ~= 0 then store_recipe(p, r) end
            return true
        end
        L[P .. "_get_items"] = function(d, items, max)
            local list = dev(d, "getItems")
            if type(list) ~= "table" then return 0 end
            for i = 1, math.min(#list, max) do
                local item = type(list[i]) == "table" and list[i] or {}
                store_item(items + (i - 1) * 104, to_int(item.slot), item)
            end
            return #list
        end
        L[P .. "_get_made"] = function(d) return to_int((dev(d, "getMade"))) end
        L[P .. "_get_energy_use"] = function(d) return energy_of(d, "getEnergyUse") end
    end

    function L.centrifuge_set_speed(d, rpm) dev(d, "setSpeed", rpm) end
    function L.centrifuge_get_speed(d) return num((dev(d, "getSpeed"))) end
    function L.centrifuge_get_target_speed(d) return num((dev(d, "getTargetSpeed"))) end
    function L.centrifuge_get_vibration(d) return num((dev(d, "getVibration"))) end
    function L.centrifuge_is_crashed(d) return dev(d, "isCrashed") == true end
    function L.centrifuge_repair(d, buf, size) return ok_error(buf, size, dev(d, "repair")) end

    function L.commands_exec(cmd, buf, size)
        L.flush_all()
        local ok, lines = api("commands").exec(cstr(cmd))
        if buf ~= 0 then copy_out(buf, size, type(lines) == "table" and table.concat(lines, "\n") or "") end
        return ok == true
    end
    function L.commands_exec_async(cmd) return to_int((api("commands").execAsync(cstr(cmd)))) end
    function L.commands_list(arr, max) return math.max(list_out(arr, max, (api("commands").list())), 0) end
    function L.commands_get_block_position(xp, yp, zp)
        local x, y, z = api("commands").getBlockPosition()
        put2(xp, yp, x, y)
        if zp ~= 0 then I32[zp] = to_int(z) end
    end
    function L.commands_get_block_info(sret, x, y, z)
        store_value(sret, (api("commands").getBlockInfo(x, y, z)))
        return sret
    end
    function L.commands_get_block_infos(sret, x1, y1, z1, x2, y2, z2)
        store_value(sret, (api("commands").getBlockInfos(x1, y1, z1, x2, y2, z2)))
        return sret
    end

    function L.pocket_equip_back(buf, size)
        L.flush_all()
        return ok_error(buf, size, api("pocket").equipBack())
    end
    function L.pocket_unequip_back(buf, size)
        L.flush_all()
        return ok_error(buf, size, api("pocket").unequipBack())
    end

    function L.clipboard_set(text)
        local clip = rawget(_ENV, "clipboard") or _G and _G.clipboard
        if type(clip) ~= "table" then return false end
        return clip.set(cstr(text)) == true
    end

    local function disk() return api("disk") end
    function L.disk_is_present(n) return disk().isPresent(cstr(n)) == true end
    function L.disk_get_label(n, buf, size) return str_out(buf, size, (disk().getLabel(cstr(n)))) end
    function L.disk_set_label(n, label) disk().setLabel(cstr(n), opt_str(label)) end
    function L.disk_has_data(n) return disk().hasData(cstr(n)) == true end
    function L.disk_get_mount_path(n, buf, size) return str_out(buf, size, (disk().getMountPath(cstr(n)))) end
    function L.disk_has_audio(n) return disk().hasAudio(cstr(n)) == true end
    function L.disk_get_audio_title(n, buf, size) return str_out(buf, size, (disk().getAudioTitle(cstr(n)))) end
    function L.disk_play_audio(n) disk().playAudio(cstr(n)) end
    function L.disk_stop_audio(n) disk().stopAudio(cstr(n)) end
    function L.disk_eject(n) disk().eject(cstr(n)) end
    function L.disk_get_id(n)
        local id = disk().getID(cstr(n))
        if type(id) ~= "number" then return -1 end
        return to_int(id)
    end
end

return M
