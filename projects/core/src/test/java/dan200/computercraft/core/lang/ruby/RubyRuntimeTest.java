// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RubyRuntimeTest {
    private static final Logger LOG = LoggerFactory.getLogger(RubyRuntimeTest.class);

    static LuaHarness.Result runWithEvents(String ruby, String... events) {
        var compiled = new RubyCompiler().compile(ruby, "@/test.rb");
        var lua = compiled.lua();
        assertNotNull(lua, () -> LuaHarness.describe(compiled.diagnostics()));
        var level = "=".repeat(8);
        var list = new StringBuilder();
        for (var event : events) list.append('"').append(event).append("\", ");
        var driver = "local code = [" + level + "[" + lua + "]" + level + "]\n"
            + """
            local fn = assert(load(code, "@/test.rb"))
            function os.pullEventRaw(filter) return coroutine.yield(filter) end
            function os.pullEvent(filter)
                local event = os.pullEventRaw(filter)
                if event == "terminate" then error("Terminated", 0) end
                return event
            end
            local events = { %s }
            local co = coroutine.create(fn)
            local ok, err = coroutine.resume(co)
            local i = 0
            while ok and coroutine.status(co) ~= "dead" do
                i = i + 1
                ok, err = coroutine.resume(co, events[i] or "terminate")
            end
            if not ok then error(err, 0) end
            print("status " .. tostring(err))
            """.formatted(list);
        return LuaHarness.run(driver, "=driver");
    }

    @Test
    public void eventsPassThroughBlocksRescueAndEnumerators() {
        var result = runWithEvents("""
            e = Enumerator.new do |y|
              y << Os.pull_event
              y << Os.pull_event
            end
            p e.next
            [1].each do
              begin
                p Os.pull_event
              ensure
                p :ensured
              end
            end
            p e.next
            def wait_in_method
              yield
            rescue ArgumentError
              :nope
            end
            p wait_in_method { Os.pull_event }
            p [1, 2].map { Os.pull_event }
            class Bag
              include Enumerable
              def each
                yield Os.pull_event
                yield Os.pull_event
              end
            end
            Bag.new.each { |x| p [x, Os.pull_event] }
            puts "done"
            """, "first", "second", "third", "fourth", "fifth", "sixth", "a", "b", "c", "d");
        assertEquals("""
            "first"
            "second"
            :ensured
            "third"
            "fourth"
            ["fifth", "sixth"]
            ["a", "b"]
            ["c", "d"]
            done
            status true
            """, result.all());
    }

    @Test
    public void terminateIsNotRescued() {
        var result = runWithEvents("""
            begin
              [1].each do
                begin
                  Os.pull_event
                rescue => e
                  puts "wrongly rescued #{e.class}"
                rescue StandardError
                  puts "wrongly rescued"
                ensure
                  puts "ensure"
                end
              end
            rescue
              puts "wrongly rescued outside"
            end
            puts "not reached"
            """);
        assertEquals("ensure\nstatus false\nTerminated\n", result.all());
    }

    @Test
    public void terminateInsideAnEnumerator() {
        var result = runWithEvents("""
            e = Enumerator.new { |y| loop { y << Os.pull_event } }
            p e.next
            begin
              e.next
            rescue StopIteration, StandardError
              puts "wrongly rescued"
            end
            """, "one");
        assertEquals("\"one\"\nstatus false\nTerminated\n", result.all());
    }

    @Test
    public void exitStatusIsReturned() {
        assertEquals("status true\n", runWithEvents("x = 1\n").all());
        assertEquals("status false\n", runWithEvents("exit 1\n").all());
        assertEquals("status true\n", runWithEvents("exit\n").all());
        var failed = runWithEvents("raise 'boom'\n");
        assertEquals("status false\n", failed.output());
        assertTrue(failed.errors().contains("/test.rb:1:in '<main>': boom (RuntimeError)"), failed.errors());
    }

    @Test
    public void performanceSmokeTests() {
        String[][] programs = {
            { "integer math", "i = 0\ns = 0\nwhile i < 100_000\n  s += i * 2 % 7\n  i += 1\nend\n$r = s", "299998" },
            { "method calls", "s = 0\n100_000.times { |i| s = add(s, i) }\n$r = s", "4999950000" },
            { "object methods", "c = C.new\n100_000.times { c.inc }\n$r = c.n", "100000" },
            { "array pushes", "a = []\n100_000.times { |i| a << i }\n$r = a.sum", "4999950000" },
            { "string building", "s = +\"\"\n100_000.times { s << \"x\" }\n$r = s.size", "100000" },
            { "interpolation", "n = 0\n100_000.times { |i| n += \"v#{i}\".length }\n$r = n", "588890" },
            { "hash inserts", "h = {}\n100_000.times { |i| h[i] = i * 2 }\n$r = h[500] + h.size", "101000" },
            { "map and select", "$r = (1..100_000).map { |x| x * 2 }.select { |x| x % 4 == 0 }.size", "50000" },
        };
        var prefix = """
            def add(a, b) = a + b
            class C
              attr_reader :n
              def initialize = @n = 0
              def inc = @n += 1
            end
            best = nil
            3.times do
              t = Process.clock_gettime(Process::CLOCK_MONOTONIC)
              begin
            """;
        var suffix = """

              end
              d = Process.clock_gettime(Process::CLOCK_MONOTONIC) - t
              best = d if best.nil? || d < best
            end
            puts (best * 1000).round(1), $r
            """;

        var report = new StringBuilder("Ruby benchmarks (100,000 steps each, best of 3):\n");
        for (var program : programs) {
            var lines = RubyBench.run(prefix + program[1] + suffix).split("\n", -1);
            assertTrue(lines.length >= 2, () -> program[0] + ": " + String.join("\n", lines));
            assertEquals(program[2], lines[1], program[0]);
            double ms = Double.parseDouble(lines[0]);
            assertTrue(ms < 20_000, program[0] + " took " + ms + " ms");
            report.append(String.format("  %-16s %7.1f ms%n", program[0], ms));
        }
        LOG.info("{}", report);
    }
}
