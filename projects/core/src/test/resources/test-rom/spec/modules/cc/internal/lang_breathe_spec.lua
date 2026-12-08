-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

describe("cc.internal.lang_breathe", function()
    local breathe = require "cc.internal.lang_breathe".breathe

    it("yields during a long run and keeps the events which came meanwhile", function()
        os.queueEvent("breathe_probe", 1)
        os.queueEvent("breathe_probe", 2)

        local breaths = 0
        parallel.waitForAny(function()
            local start = os.epoch("utc")
            while os.epoch("utc") - start < 2500 do breathe() end
        end, function()
            while true do
                os.pullEvent("lang_breathe")
                breaths = breaths + 1
            end
        end)
        expect(breaths >= 1):eq(true)

        local _, first = os.pullEvent("breathe_probe")
        local _, second = os.pullEvent("breathe_probe")
        expect(first):eq(1)
        expect(second):eq(2)
    end)

    it("ends the program on Ctrl+T", function()
        os.queueEvent("terminate")
        local ok, err = pcall(function()
            local start = os.epoch("utc")
            while os.epoch("utc") - start < 3000 do breathe() end
        end)
        expect(ok):eq(false)
        expect(err):eq("Terminated")
    end)

    describe("run", function()
        local run = require "cc.internal.lang_breathe".run

        local function busy(ms)
            local start = os.epoch("utc")
            while os.epoch("utc") - start < ms do breathe() end
        end

        it("keeps the events to the program: a program next to it sees each one once", function()
            os.queueEvent("breathe_message", "one")
            local seen, got, done = 0, nil, false
            parallel.waitForAll(function()
                run(function()
                    busy(2500)
                    got = select(2, os.pullEvent("breathe_message"))
                end)
                done = true
                os.queueEvent("breathe_done")
            end, function()
                while not done do
                    if os.pullEvent() == "breathe_message" then seen = seen + 1 end
                end
            end)
            expect(got):eq("one")
            expect(seen):eq(1)
        end)

        it("gives the program the events in the order they came", function()
            os.queueEvent("breathe_order", 1)
            local got = run(function()
                os.queueEvent("breathe_order", 2)
                busy(1500)
                os.queueEvent("breathe_order", 3)
                local out = {}
                for i = 1, 3 do out[i] = select(2, os.pullEvent("breathe_order")) end
                return out
            end)
            expect(got):same { 1, 2, 3 }
        end)

        it("ends the program on Ctrl+T while it breathes", function()
            os.queueEvent("terminate")
            local ok, err = pcall(run, function() busy(3000) end)
            expect(ok):eq(false)
            expect(err):eq("Terminated")
        end)

        it("queues typed text again when the program ends without reading it", function()
            os.queueEvent("char", "q")
            run(function() busy(1500) end)
            os.queueEvent("breathe_after")
            local name, value = os.pullEvent()
            expect({ name, value }):same { "char", "q" }
        end)

        it("passes on errors and results", function()
            expect({ run(function(a, b) return a + b, "x" end, 2, 3) }):same { 5, "x" }
            expect.error(run, function() error("broken", 0) end):eq("broken")
        end)
    end)
end)
