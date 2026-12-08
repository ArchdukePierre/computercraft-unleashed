// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.LuaHarness;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class JavaTestSupport {
    static final String CHUNK = "@/Main.java";
    private static final Pattern JAVAC_ERROR = Pattern.compile("^.*?:(\\d+): error: (.*)$");

    private JavaTestSupport() {
    }

    static Path resources(String name) {
        var url = JavaTestSupport.class.getResource("/dan200/computercraft/core/lang/java/" + name);
        if (url == null) throw new IllegalStateException("Missing test resources " + name);
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<Path> programs(String name) {
        try (Stream<Path> files = Files.list(resources(name))) {
            return files.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Path sibling(Path program, String extension) {
        var name = program.getFileName().toString();
        return program.resolveSibling(name.substring(0, name.length() - ".java".length()) + extension);
    }

    static String[] input(Path program) {
        var file = sibling(program, ".in");
        if (!Files.exists(file)) return new String[0];
        var text = read(file);
        if (text.isEmpty()) return new String[0];
        if (text.endsWith("\n")) text = text.substring(0, text.length() - 1);
        return text.split("\n", -1);
    }

    static CompileResult compile(String source) {
        return new JavaCompiler().compile(source, CHUNK);
    }

    static String run(String source, String... input) {
        var result = compile(source);
        var lua = result.lua();
        if (lua == null) return "COMPILE ERROR\n" + LuaHarness.describe(result.diagnostics());
        var run = LuaHarness.run(lua, CHUNK, input);
        return run.output() + "--- stderr ---\n" + run.errors() + (run.error() == null ? "" : "LUA ERROR: " + run.error() + "\n");
    }

    static @Nullable String firstJavacError(String javac) {
        var lines = javac.split("\n");
        for (var i = 0; i < lines.length; i++) {
            var m = JAVAC_ERROR.matcher(lines[i]);
            if (!m.matches()) continue;
            var col = i + 2 < lines.length ? lines[i + 2].indexOf('^') + 1 : 0;
            var out = new StringBuilder().append(m.group(1)).append(':').append(col).append(": ").append(m.group(2));
            for (var j = i + 3; j < lines.length; j++) {
                if (lines[j].matches("^.*?:\\d+: (error|warning): .*") || lines[j].matches("^\\d+ errors?$") || lines[j].startsWith("Note: ")) break;
                out.append('\n').append(lines[j]);
            }
            return out.toString();
        }
        return null;
    }

    static @Nullable String firstError(CompileResult result) {
        for (var d : result.diagnostics()) {
            if (d.isError()) return d.line() + ":" + d.column() + ": " + d.message();
        }
        return null;
    }

    static List<String> lines(String text) {
        return new ArrayList<>(Arrays.asList(text.split("\n", -1)));
    }
}
