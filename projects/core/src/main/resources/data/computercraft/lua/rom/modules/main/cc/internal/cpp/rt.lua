-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The C++ run-time support: exceptions, vtables, run-time type information, new and delete.

Compiled C++ programs call these through the run-time library made by cc.internal.cfamily.rt.

@local
]]

local M = {}

function M.install(L)
    local U64 = L.U64
    local VT, TI = {}, {}
    local CS = { n = 0, f = {}, a = {} }
    L.VT, L.TI, L.CS = VT, TI, CS

    local function call_what(obj, slot) return VT[U64[obj]][slot](obj) end

    local EXC = { __tostring = function(e) return "C++ exception of type " .. tostring(e.ti and e.ti.disp) end }
    L.EXC = EXC
    local handled = {}

    function L.cxx_new(size)
        return L.malloc(size)
    end

    function L.cxx_delete(p)
        L.free(p)
    end

    function L.cxx_alloc(size)
        return L.malloc(size)
    end

    function L.cxx_throw(addr, ti, dtor)
        error(setmetatable({ cxx = true, addr = addr, ti = ti, dtor = dtor }, EXC), 0)
    end

    function L.cxx_catch(err)
        if getmetatable(err) ~= EXC then error(err, 0) end
        return err
    end

    local function base_offset(ti, target, off)
        if ti == target then return off end
        local bases = ti.bases
        if bases then
            for i = 1, #bases do
                local b = bases[i]
                if b[3] then
                    local r = base_offset(b[1], target, off + b[2])
                    if r then return r end
                end
            end
        end
        return nil
    end
    L.cxx_base_offset = base_offset

    function L.cxx_match(ex, ti)
        if ti == nil then return true end
        local t = ex.ti
        if t == ti then return true end
        if base_offset(t, ti, 0) then return true end
        if t.isptr and ti.isptr and t.ptr and ti.ptr then
            if ti.ptr.name == "v" or ti.ptr.name == "Kv" then return true end
            if base_offset(t.ptr, ti.ptr, 0) then return true end
            if ti.name == "PK" .. t.name:sub(2) then return true end
        end
        if ti.name == "K" .. t.name then return true end
        return false
    end

    function L.cxx_adjust(ex, ti)
        if ti == nil then return ex.addr end
        local off = base_offset(ex.ti, ti, 0)
        if off then return ex.addr + off end
        if ex.ti.isptr and ti.ptr and ex.ti.ptr then
            local o = base_offset(ex.ti.ptr, ti.ptr, 0)
            if o and o ~= 0 then
                local p = U64[ex.addr]
                local cell = L.malloc(8)
                U64[cell] = p ~= 0 and p + o or 0
                return cell
            end
        end
        return ex.addr
    end

    function L.cxx_begin(ex)
        for i = #handled, 1, -1 do
            if handled[i] == ex then table.remove(handled, i) end
        end
        ex.rethrown = false
        handled[#handled + 1] = ex
    end

    function L.cxx_end()
        local ex = handled[#handled]
        if not ex then return end
        handled[#handled] = nil
        if ex.rethrown then return end
        if ex.dtor then ex.dtor(ex.addr) end
        L.free(ex.addr)
    end

    function L.cxx_rethrow()
        local ex = handled[#handled]
        if not ex then
            L.flush_all()
            printError("terminate called without an active exception")
            L.abort()
        end
        ex.rethrown = true
        handled[#handled] = nil
        error(ex, 0)
    end

    function L.cxx_unwind(depth)
        while CS.n > depth do
            local n = CS.n
            local f, a = CS.f[n], CS.a[n]
            CS.n = n - 1
            CS.f[n], CS.a[n] = nil, nil
            f(a)
        end
    end

    function L.cxx_pure()
        L.flush_all()
        printError("pure virtual method called")
        printError("terminate called without an active exception")
        L.abort()
    end

    function L.cxx_dyncast(p, target)
        if p == 0 then return 0 end
        local vt = VT[U64[p]]
        if not vt then return 0 end
        local top = p - vt.top
        if target == nil then return top end
        local off = base_offset(vt.ti, target, 0)
        if off == nil then return 0 end
        return top + off
    end

    function L.cxx_typeid(p)
        local vt = p ~= 0 and VT[U64[p]]
        if not vt then L.segv() end
        return vt.tio or 0
    end

    function L.cxx_bad_cast()
        L.flush_all()
        printError("terminate called after throwing an instance of 'std::bad_cast'")
        printError("  what():  std::bad_cast")
        L.abort()
    end

    function L.cxx_terminate()
        local ex = handled[#handled]
        L.flush_all()
        if ex and getmetatable(ex) == EXC then
            printError("terminate called after throwing an instance of '" .. tostring(ex.ti.disp) .. "'")
            if ex.ti.exc and ex.ti.what then
                local obj = ex.addr + ex.ti.exc
                local ok, w = pcall(call_what, obj, ex.ti.what)
                if ok and type(w) == "number" then printError("  what():  " .. L.cstr(w)) end
            end
        else
            printError("terminate called without an active exception")
        end
        L.abort()
    end

    function L.cxx_uncaught()
        return 0
    end

    function L.cxx_opnew(size)
        return L.malloc(size == 0 and 1 or size)
    end

    function L.cxx_opdelete(p)
        if p ~= 0 then L.free(p) end
    end

    function L.cxx_sleep(ms)
        L.flush_all()
        if ms > 0 and sleep then sleep(ms / 1000) end
    end

    function L.cxx_random_device()
        return math.random(0, 65535) * 65536 + math.random(0, 65535)
    end

    function L.cxx_system_now()
        local ok, ms = pcall(os.epoch or error, "utc")
        return ok and type(ms) == "number" and ms * 1000000 or 0
    end

    function L.cxx_steady_now()
        local seconds = os.clock and os.clock() or 0
        return math.floor(seconds * 1000000000 + 0.5)
    end

    function L.uncaught(e)
        L.flush_all()
        if getmetatable(e) ~= EXC then
            printError("internal error: " .. tostring(e))
            return 1
        end
        printError("terminate called after throwing an instance of '" .. tostring(e.ti.disp) .. "'")
        if e.ti.exc and e.ti.what then
            local obj = e.addr + e.ti.exc
            local ok, w = pcall(call_what, obj, e.ti.what)
            if ok and type(w) == "number" then printError("  what():  " .. L.cstr(w)) end
        end
        printError("Aborted")
        return 134
    end
end

return M
