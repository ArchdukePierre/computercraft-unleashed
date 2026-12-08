// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import dan200.computercraft.core.lang.LuaHarness;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class PyHarness {
    static final String RESOURCES = "/dan200/computercraft/core/lang/python/";

    private PyHarness() {
    }

    record Program(String name, String source) {
    }

    record Output(String output, String errors) {
    }

    static String luaQuote(String s) {
        var sb = new StringBuilder("\"");
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i);
            if (c == '\\') {
                sb.append("\\\\");
            } else if (c == '"') {
                sb.append("\\\"");
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\r') {
                sb.append("\\r");
            } else if (c < 32 || c > 126) {
                sb.append('\\').append(String.format("%03d", (int) c & 0xFF));
            } else {
                sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    private static String filesTable(Map<String, String> files) {
        var sb = new StringBuilder("{ ");
        for (var e : files.entrySet()) sb.append('[').append(luaQuote(e.getKey())).append("] = ").append(luaQuote(e.getValue())).append(", ");
        return sb.append('}').toString();
    }

    private static String prologue(Map<String, String> files) {
        return "local runner = require 'cc.internal.python.runner'\n"
            + "local internal = require('cc.internal.python.core').py_internal()\n"
            + "local files = " + filesTable(files) + "\n"
            + "internal.read_file = function(path)\n"
            + "  if path:sub(1, 1) ~= '/' then path = '/' .. path end\n"
            + "  return files[path]\n"
            + "end\n";
    }

    static LuaHarness.Result run(String path, Map<String, String> files, List<String> args, String driver, String... input) {
        var argList = new StringBuilder("{ ");
        for (var a : args) argList.append(luaQuote(a)).append(", ");
        argList.append('}');
        var lua = prologue(files) + driver + "\n"
            + "local ok, err = runner.run_source(files[" + luaQuote(path) + "], " + luaQuote(path) + ", " + argList + ")\n"
            + "if err then error(err, 0) end\n";
        return LuaHarness.run(lua, "=python-test", input);
    }

    static LuaHarness.Result runBreathing(String source, String event) {
        var lua = "local clock = 0\n"
            + "os.epoch = function() clock = clock + 600 return clock end\n"
            + "local queued = {}\n"
            + "os.queueEvent = function(...) queued[#queued + 1] = table.pack(...) end\n"
            + prologue(Map.of("/test.py", source))
            + "local co = coroutine.create(function() return runner.run_source(files['/test.py'], '/test.py', {}) end)\n"
            + "local breaths = 0\n"
            + "local result = table.pack(coroutine.resume(co))\n"
            + "while coroutine.status(co) ~= 'dead' do\n"
            + "  breaths = breaths + 1\n"
            + "  if breaths == 1 then result = table.pack(coroutine.resume(co, 'probe', 42)) end\n"
            + "  if coroutine.status(co) ~= 'dead' then\n"
            + "    local answer = table.pack(" + luaQuote(event) + ")\n"
            + "    if answer[1] == 'lang_breathe' then\n"
            + "      for i = #queued, 1, -1 do if queued[i][1] == 'lang_breathe' then answer = queued[i] break end end\n"
            + "    end\n"
            + "    result = table.pack(coroutine.resume(co, table.unpack(answer, 1, answer.n)))\n"
            + "  end\n"
            + "end\n"
            + "local names = {}\n"
            + "for i = 1, #queued do names[i] = tostring(queued[i][1]) end\n"
            + "printError('\\1breaths ' .. breaths .. ' ' .. table.concat(names, ','))\n"
            + "if not result[1] then error(result[2], 0) end\n"
            + "if result[3] then error(result[3], 0) end\n";
        return LuaHarness.run(lua, "=python-breathe");
    }

    static LuaHarness.Result run(String source, String... input) {
        return run("/test.py", Map.of("/test.py", source), List.of(), "", input);
    }

    static Map<String, Output> runBatch(String file, List<Program> programs, String input) {
        var sb = new StringBuilder(prologue(Map.of()));
        sb.append("local progs = {\n");
        for (var p : programs) sb.append("  { ").append(luaQuote(p.name())).append(", ").append(luaQuote(p.source())).append(" },\n");
        sb.append("}\n");
        sb.append("for _, p in ipairs(progs) do\n")
            .append("  write('\\1' .. p[1] .. '\\n')\n")
            .append("  printError('\\1' .. p[1])\n")
            .append("  read = function() return ").append(luaQuote(input)).append(" end\n")
            .append("  local ok, err = runner.run_source(p[2], ").append(luaQuote("/" + file)).append(", {})\n")
            .append("  if err then printError('LUA ERROR: ' .. tostring(err)) end\n")
            .append("end\n");
        var result = LuaHarness.run(sb.toString(), "=python-batch");
        if (result.error() != null) throw new IllegalStateException("Batch failed: " + result.error());
        var outputs = split(result.output());
        var errors = split(result.errors());
        var out = new LinkedHashMap<String, Output>();
        for (var p : programs) {
            out.put(p.name(), new Output(outputs.getOrDefault(p.name(), ""), errors.getOrDefault(p.name(), "")));
        }
        return out;
    }

    private static Map<String, String> split(String text) {
        var map = new LinkedHashMap<String, String>();
        var parts = text.split("\u0001", -1);
        for (var i = 1; i < parts.length; i++) {
            var part = parts[i];
            var nl = part.indexOf('\n');
            map.put(part.substring(0, nl), part.substring(nl + 1));
        }
        return map;
    }

    static @Nullable String resource(String path) {
        try (var stream = PyHarness.class.getResourceAsStream(RESOURCES + path)) {
            if (stream == null) return null;
            return new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
