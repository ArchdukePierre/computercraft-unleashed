// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import dan200.computercraft.core.lang.LuaHarness;
import org.jspecify.annotations.Nullable;
import org.squiddev.cobalt.Constants;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.LuaThread;
import org.squiddev.cobalt.ValueFactory;
import org.squiddev.cobalt.compiler.CompileException;
import org.squiddev.cobalt.compiler.LoadState;
import org.squiddev.cobalt.function.LibFunction;
import org.squiddev.cobalt.lib.Bit32Lib;
import org.squiddev.cobalt.lib.CoreLibraries;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class RubyBench {
    private static final String MODULES = "/data/computercraft/lua/rom/modules/main/";

    private static final String PRELUDE = """
        local out, read_module, now = ...
        function write(s) out(tostring(s)) return 1 end
        function print(...)
            local n, parts = select("#", ...), {}
            for i = 1, n do parts[i] = tostring((select(i, ...))) end
            out(table.concat(parts, "\\t") .. "\\n")
            return 1
        end
        function printError(...) print(...) end
        os = os or {}
        os.epoch = function() return now() end
        local loaded = {}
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

    private RubyBench() {
    }

    static String run(String ruby) {
        var compiled = new RubyCompiler().compile(ruby, "@/bench.rb");
        var lua = compiled.lua();
        if (lua == null) return "compile error: " + LuaHarness.describe(compiled.diagnostics());
        var out = new StringBuilder();
        try {
            var state = LuaState.builder().build();
            CoreLibraries.debugGlobals(state);
            Bit32Lib.add(state);
            var prelude = LoadState.load(state, stream(PRELUDE), "=prelude", state.globals());
            LuaThread.runMain(state, prelude, ValueFactory.varargsOf(
                LibFunction.create((s, arg) -> {
                    out.append(arg.checkString());
                    return Constants.NIL;
                }),
                LibFunction.create((s, arg) -> {
                    var text = readModule(arg.checkString());
                    return text == null ? Constants.NIL : ValueFactory.valueOf(text.getBytes(StandardCharsets.ISO_8859_1));
                }),
                LibFunction.create(s -> ValueFactory.valueOf(System.nanoTime() / 1e6))
            ));
            LuaThread.runMain(state, LoadState.load(state, stream(lua), "@/bench.rb", state.globals()));
        } catch (LuaError | CompileException e) {
            out.append("ERROR: ").append(e.getMessage());
        }
        return out.toString();
    }

    private static @Nullable String readModule(String path) {
        try (var stream = RubyBench.class.getResourceAsStream(MODULES + path + ".lua")) {
            if (stream == null) return null;
            return new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            return null;
        }
    }

    private static ByteArrayInputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.ISO_8859_1));
    }
}
