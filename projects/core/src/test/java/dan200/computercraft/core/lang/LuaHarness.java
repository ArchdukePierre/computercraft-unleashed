// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang;

import org.jspecify.annotations.Nullable;
import org.squiddev.cobalt.Constants;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.LuaTable;
import org.squiddev.cobalt.LuaThread;
import org.squiddev.cobalt.ValueFactory;
import org.squiddev.cobalt.Varargs;
import org.squiddev.cobalt.compiler.CompileException;
import org.squiddev.cobalt.compiler.LoadState;
import org.squiddev.cobalt.function.LibFunction;
import org.squiddev.cobalt.interrupt.InterruptAction;
import org.squiddev.cobalt.lib.Bit32Lib;
import org.squiddev.cobalt.lib.CoreLibraries;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LuaHarness {
    private static final String MODULES = "/data/computercraft/lua/rom/modules/main/";
    private static final long TIME_LIMIT_MS = 60_000;

    private static final String PRELUDE = """
        local out, err_out, read_line, read_module = ...
        function write(s) out(tostring(s)) return 1 end
        function print(...)
            local n, parts = select("#", ...), {}
            for i = 1, n do parts[i] = tostring((select(i, ...))) end
            out(table.concat(parts, "\\t") .. "\\n")
            return 1
        end
        function printError(...)
            local n, parts = select("#", ...), {}
            for i = 1, n do parts[i] = tostring((select(i, ...))) end
            err_out(table.concat(parts, "\\t") .. "\\n")
        end
        function read() return read_line() end
        function sleep() end
        os = os or {}
        os.sleep = sleep
        os.pullEvent = os.pullEvent or function() return "harness_event" end
        os.epoch = os.epoch or function() return math.floor(os.clock() * 1000) end
        local loaded = { ["cc.internal.lang"] = __harness_lang }
        __harness_lang = nil
        package = { loaded = loaded, path = "" }
        function require(name)
            local value = loaded[name]
            if value ~= nil then return value end
            local path = name:gsub("%.", "/")
            local source = read_module(path)
            if not source then error("module '" .. name .. "' not found", 2) end
            local fn, err = load(source, "@/rom/modules/main/" .. path .. ".lua", "t", _ENV)
            if not fn then error(err, 0) end
            value = fn(name)
            if value == nil then value = true end
            loaded[name] = value
            return value
        end
        """;

    private LuaHarness() {
    }

    public record Result(String output, String errors, @Nullable String error) {
        public String all() {
            var error = error();
            return output + errors + (error == null ? "" : "ERROR: " + error);
        }
    }

    public static Result run(String lua, String chunkName, String... input) {
        var out = new StringBuilder();
        var errors = new StringBuilder();
        var lines = new ArrayDeque<>(List.of(input));
        var timedOut = new AtomicBoolean();

        LuaState state;
        try {
            state = LuaState.builder().interruptHandler(() -> {
                if (timedOut.get()) throw new LuaError("Too long without finishing (test time limit)");
                return InterruptAction.CONTINUE;
            }).build();
            CoreLibraries.debugGlobals(state);
            Bit32Lib.add(state);
            state.globals().rawset("__harness_lang", langModule());
        } catch (LuaError e) {
            throw new IllegalStateException(e);
        }

        var watchdog = new Thread(() -> {
            try {
                Thread.sleep(TIME_LIMIT_MS);
                timedOut.set(true);
                state.interrupt();
            } catch (InterruptedException ignored) {
            }
        }, "Lua harness watchdog");
        watchdog.setDaemon(true);
        watchdog.start();

        try {
            var prelude = LoadState.load(state, stream(PRELUDE), "=prelude", state.globals());
            LuaThread.runMain(state, prelude, ValueFactory.varargsOf(
                LibFunction.create((s, arg) -> {
                    out.append(arg.checkString());
                    return Constants.NIL;
                }),
                LibFunction.create((s, arg) -> {
                    errors.append(arg.checkString());
                    return Constants.NIL;
                }),
                LibFunction.create(s -> {
                    var line = lines.poll();
                    return line == null ? Constants.NIL : ValueFactory.valueOf(line);
                }),
                LibFunction.create((s, arg) -> {
                    var text = readModule(arg.checkString());
                    return text == null ? Constants.NIL : ValueFactory.valueOf(text.getBytes(StandardCharsets.ISO_8859_1));
                })
            ));

            var main = LoadState.load(state, stream(lua), chunkName, state.globals());
            LuaThread.runMain(state, main);
            return new Result(out.toString(), errors.toString(), null);
        } catch (LuaError e) {
            return new Result(out.toString(), errors.toString(), String.valueOf(e.getMessage()));
        } catch (CompileException e) {
            return new Result(out.toString(), errors.toString(), "Lua compile error: " + e.getMessage());
        } finally {
            watchdog.interrupt();
        }
    }

    public static Result compileAndRun(String language, String source, String... input) {
        var compiler = Languages.byId(language);
        if (compiler == null) throw new IllegalArgumentException(language);
        var extension = compiler.extensions().get(0);
        var result = Languages.compile(compiler, source, "@/test." + extension);
        var lua = result.lua();
        if (lua == null) return new Result("", "", "compile error: " + describe(result.diagnostics()));
        return run(lua, "@/test." + extension, input);
    }

    public static String describe(List<Diagnostic> diagnostics) {
        var out = new StringBuilder();
        for (var diagnostic : diagnostics) {
            if (!out.isEmpty()) out.append('\n');
            out.append(diagnostic.line()).append(':').append(diagnostic.column()).append(": ")
                .append(diagnostic.isError() ? "" : "warning: ").append(diagnostic.message());
        }
        return out.toString();
    }

    private static @Nullable String readModule(String path) {
        if (path.contains("..")) return null;
        try (var stream = LuaHarness.class.getResourceAsStream(MODULES + path + ".lua")) {
            if (stream == null) return null;
            return new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            return null;
        }
    }

    private static LuaTable langModule() throws LuaError {
        var table = new LuaTable();
        table.rawset("compile", LibFunction.createV((state, args) -> compile(args)));
        return table;
    }

    private static Varargs compile(Varargs args) throws LuaError {
        var language = Languages.byId(args.arg(1).checkString());
        if (language == null) throw new LuaError("Unknown language");
        var source = new String(args.arg(2).checkString().getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.ISO_8859_1);
        var chunk = args.arg(3).isNil() ? "=" + language.id() : args.arg(3).checkString();
        var result = Languages.compile(language, source, chunk);
        var problems = new LuaTable();
        var i = 1;
        for (var diagnostic : result.diagnostics()) {
            var problem = new LuaTable();
            problem.rawset("line", ValueFactory.valueOf(diagnostic.line()));
            problem.rawset("column", ValueFactory.valueOf(diagnostic.column()));
            problem.rawset("end_line", ValueFactory.valueOf(diagnostic.endLine()));
            problem.rawset("end_column", ValueFactory.valueOf(diagnostic.endColumn()));
            problem.rawset("severity", ValueFactory.valueOf(diagnostic.isError() ? "error" : "warning"));
            problem.rawset("message", ValueFactory.valueOf(diagnostic.message()));
            problems.rawset(i++, problem);
        }
        var lua = result.lua();
        return ValueFactory.varargsOf(lua == null ? Constants.NIL : ValueFactory.valueOf(lua.getBytes(StandardCharsets.ISO_8859_1)), problems);
    }

    private static ByteArrayInputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.ISO_8859_1));
    }
}
