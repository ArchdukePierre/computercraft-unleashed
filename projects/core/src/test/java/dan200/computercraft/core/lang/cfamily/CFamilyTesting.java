// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.DynamicTest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

public final class CFamilyTesting {
    public static final String LOCK = "cfamily-compiler";

    private CFamilyTesting() {
    }

    public static final String FAKE_FS = """
        local files = {}
        fs = {}
        function fs.exists(p) return files[p] ~= nil end
        function fs.isDir(p) return false end
        function fs.isReadOnly(p) return false end
        function fs.delete(p) files[p] = nil end
        function fs.move(a, b) files[b] = files[a] files[a] = nil end
        function fs.open(p, mode)
            if mode:sub(1, 1) == "r" then
                local data = files[p]
                if not data then return nil end
                return { readAll = function() return data end, close = function() end }
            end
            local parts = {}
            if mode:sub(1, 1) == "a" then parts[1] = files[p] or "" end
            return {
                write = function(s) parts[#parts + 1] = s end,
                close = function() files[p] = table.concat(parts) end,
            }
        end
        """;

    public static LuaHarness.Result run(String language, String name, String source, String... input) {
        var compiler = Objects.requireNonNull(Languages.byId(language));
        var result = Languages.compile(compiler, source, "@/" + name);
        var lua = result.lua();
        if (lua == null) return new LuaHarness.Result("", "", "compile error: " + LuaHarness.describe(result.diagnostics()));
        var wrapped = FAKE_FS.replace('\n', ' ') + " local exit_status = (function(...) " + lua
            + "\nend)(...) if exit_status ~= 0 then print('[exit ' .. tostring(exit_status) .. ']') end";
        return LuaHarness.run(wrapped, "@/" + name, input);
    }

    public static LuaHarness.Result runYielding(String language, String name, String source, String resumeWith) {
        var compiler = Objects.requireNonNull(Languages.byId(language));
        var result = Languages.compile(compiler, source, "@/" + name);
        var lua = result.lua();
        if (lua == null) return new LuaHarness.Result("", "", "compile error: " + LuaHarness.describe(result.diagnostics()));
        var fakes = """
            local clock_ms = 0
            os.epoch = function() clock_ms = clock_ms + 600 return clock_ms end
            local queued, marker = {}, nil
            os.queueEvent = function(event, id) queued[#queued + 1] = event if event == "lang_breathe" then marker = id end end
            local program = function(...)
            """;
        var driver = """
            local co = coroutine.create(program)
            local yields = 0
            local r = table.pack(coroutine.resume(co, ...))
            while coroutine.status(co) ~= "dead" do
                yields = yields + 1
                if "%s" == "lang_breathe" then
                    r = table.pack(coroutine.resume(co, "lang_breathe", marker))
                else
                    r = table.pack(coroutine.resume(co, "%s"))
                end
            end
            if not r[1] then error(r[2], 0) end
            if r[2] ~= 0 then print("[exit " .. tostring(r[2]) .. "]") end
            print("[yields " .. yields .. " queued " .. #queued .. "]")
            """.formatted(resumeWith, resumeWith);
        var wrapped = FAKE_FS.replace('\n', ' ') + " " + fakes.replace('\n', ' ') + lua + "\nend\n" + driver;
        return LuaHarness.run(wrapped, "@/" + name);
    }

    public static LuaHarness.Result runWithPrelude(String language, String name, String source, String prelude) {
        var compiler = Objects.requireNonNull(Languages.byId(language));
        var result = Languages.compile(compiler, source, "@/" + name);
        var lua = result.lua();
        if (lua == null) return new LuaHarness.Result("", "", "compile error: " + LuaHarness.describe(result.diagnostics()));
        var quoted = "\"" + prelude.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "\\n") + "\"";
        var wrapped = "assert(load(" + quoted + ", \"@fakes\"))() local exit_status = (function(...) " + lua
            + "\nend)(...) if exit_status ~= 0 then print('[exit ' .. tostring(exit_status) .. ']') end";
        return LuaHarness.run(wrapped, "@/" + name);
    }

    public static String resource(String path) {
        var slash = path.lastIndexOf('/');
        return read(resourceDir(path.substring(0, slash)).resolve(path.substring(slash + 1)));
    }

    private static final Pattern YIELD_COUNTS = Pattern.compile("\\[yields (\\d+) queued (\\d+)]\\s*$");

    public static YieldCounts yieldCounts(String output) {
        var m = YIELD_COUNTS.matcher(output);
        if (!m.find()) throw new AssertionError("No yield counts in: " + output);
        return new YieldCounts(output.substring(0, m.start()), Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
    }

    public record YieldCounts(String output, int yields, int queued) {
    }

    private static Path resourceDir(String dir) {
        var url = CFamilyTesting.class.getResource("/dan200/computercraft/core/lang/" + dir);
        if (url == null) throw new IllegalStateException("Missing test resources " + dir);
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String read(Path p) {
        try {
            return Files.readString(p, StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Stream<DynamicTest> errors(String language, String dir, String extension) {
        var root = resourceDir(dir);
        List<Path> files;
        try (var stream = Files.list(root)) {
            files = stream.filter(p -> p.getFileName().toString().endsWith(extension)).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        var compiler = Objects.requireNonNull(Languages.byId(language));
        var tests = new ArrayList<DynamicTest>();
        for (var file : files) {
            var name = file.getFileName().toString();
            var base = name.substring(0, name.length() - extension.length());
            tests.add(DynamicTest.dynamicTest(name, () -> {
                var expected = read(root.resolve(base + ".diag")).trim();
                var source = read(file);
                var result = Languages.compile(compiler, source, "@/" + name);
                String first = "";
                for (var d : result.diagnostics()) {
                    if (!d.isError()) continue;
                    first = d.line() + ":" + d.column() + ": " + d.message();
                    break;
                }
                assertEquals(expected, first, "First error in " + name);
                var checked = Languages.check(compiler, source);
                if (!expected.isEmpty() && !expected.contains("undefined reference")) {
                    var found = checked.stream().anyMatch(d -> d.isError() && (d.line() + ":" + d.column() + ": " + d.message()).equals(expected));
                    org.junit.jupiter.api.Assertions.assertTrue(found, "check() should report " + expected + " in " + name);
                }
            }));
        }
        return tests.stream();
    }

    public static Stream<DynamicTest> programs(String language, String dir, String extension) {
        var root = resourceDir(dir);
        var tests = new ArrayList<DynamicTest>();
        List<Path> files;
        try (var stream = Files.list(root)) {
            files = stream.filter(p -> p.getFileName().toString().endsWith(extension)).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (var file : files) {
            var name = file.getFileName().toString();
            var base = name.substring(0, name.length() - extension.length());
            tests.add(DynamicTest.dynamicTest(name, () -> {
                var out = root.resolve(base + ".out");
                var expectedFile = Files.exists(out) ? out : root.resolve(base + ".expected");
                var expected = Files.exists(expectedFile) ? read(expectedFile) : "";
                var inFile = root.resolve(base + ".in");
                var input = Files.exists(inFile) ? read(inFile).split("\n", -1) : new String[0];
                if (input.length > 0 && input[input.length - 1].isEmpty()) {
                    var trimmed = new String[input.length - 1];
                    System.arraycopy(input, 0, trimmed, 0, trimmed.length);
                    input = trimmed;
                }
                var result = run(language, name, read(file), input);
                var errFile = root.resolve(base + ".err");
                var actual = result.output();
                if (result.error() != null) actual += "[error] " + result.error() + "\n";
                assertEquals(expected, actual, "Output of " + name);
                if (Files.exists(errFile)) assertEquals(read(errFile), result.errors(), "Error output of " + name);
            }));
        }
        return tests.stream();
    }
}
