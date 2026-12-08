// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import dan200.computercraft.core.lang.LuaHarness;
import org.jspecify.annotations.Nullable;

import java.util.regex.Pattern;

public final class BreatheHarness {
    private static final Pattern COUNTS = Pattern.compile("\\[yields (\\d+), queued (\\d+)]\n");

    private static final String DRIVER = """
        local program, chunk, resume_with = ...
        local now = 0
        os.epoch = function() now = now + 600 return now end
        local queued, marker = 0, nil
        os.queueEvent = function(name, id)
            if name == "lang_breathe" then queued = queued + 1 marker = id end
        end
        local fn = assert(load(program, chunk))
        local co = coroutine.create(fn)
        local yields = 0
        local ok, err = coroutine.resume(co)
        while coroutine.status(co) ~= "dead" do
            yields = yields + 1
            -- A breath waits for the marker it queued, which carries its id.
            if resume_with == "lang_breathe" then
                ok, err = coroutine.resume(co, resume_with, marker)
            else
                ok, err = coroutine.resume(co, resume_with)
            end
        end
        print("[yields " .. yields .. ", queued " .. queued .. "]")
        if not ok then error(err, 0) end
        """;

    private BreatheHarness() {
    }

    public record Result(String output, String errors, @Nullable String error, int yields, int queued) {
    }

    public static Result run(String lua, String chunk, String resumeWith) {
        var level = 1;
        while (lua.contains("]" + "=".repeat(level) + "]")) level++;
        var eq = "=".repeat(level);
        var driver = "return (function(...) " + DRIVER + " end)([" + eq + "[\n" + lua + "]" + eq + "], " + quote(chunk) + ", " + quote(resumeWith) + ")";
        var run = LuaHarness.run(driver, "=breathe");
        var out = run.output();
        var m = COUNTS.matcher(out);
        var yields = -1;
        var queued = -1;
        if (m.find()) {
            yields = Integer.parseInt(m.group(1));
            queued = Integer.parseInt(m.group(2));
            out = out.substring(0, m.start()) + out.substring(m.end());
        }
        var error = run.error();
        if (error != null) {
            var trace = error.indexOf("\nstack traceback:");
            if (trace >= 0) error = error.substring(0, trace);
        }
        return new Result(out, run.errors(), error, yields, queued);
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
