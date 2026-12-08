// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.LuaHarness;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class CSharpTestSupport {
    static final String CHUNK = "@/Program.cs";
    private static final Pattern CSC_ERROR = Pattern.compile("^.*?\\((\\d+),(\\d+)\\): error (CS\\d+): (.*?)( \\[.*\\])?$");

    private CSharpTestSupport() {
    }

    static Path resources(String name) {
        var url = CSharpTestSupport.class.getResource("/dan200/computercraft/core/lang/csharp/" + name);
        if (url == null) throw new IllegalStateException("Missing test resources " + name);
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<Path> programs(String name) {
        try (Stream<Path> files = Files.list(resources(name))) {
            return files.filter(p -> p.toString().endsWith(".cs")).sorted().toList();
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
        return program.resolveSibling(name.substring(0, name.length() - ".cs".length()) + extension);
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
        return new CSharpCompiler().compile(source, CHUNK);
    }

    static String run(String source, String... input) {
        var result = compile(source);
        var lua = result.lua();
        if (lua == null) return "COMPILE ERROR\n" + LuaHarness.describe(result.diagnostics());
        var run = LuaHarness.run(lua, CHUNK, input);
        return run.output() + "--- stderr ---\n" + run.errors() + (run.error() == null ? "" : "LUA ERROR: " + run.error() + "\n");
    }

    static @Nullable String firstCscError(String csc) {
        for (var line : csc.split("\n")) {
            var m = CSC_ERROR.matcher(line);
            if (m.matches()) return m.group(1) + ":" + m.group(2) + ": error " + m.group(3) + ": " + m.group(4);
        }
        return null;
    }

    static @Nullable String firstError(CompileResult result) {
        for (var d : result.diagnostics()) {
            if (d.isError()) return d.line() + ":" + d.column() + ": " + d.message();
        }
        return null;
    }
}
