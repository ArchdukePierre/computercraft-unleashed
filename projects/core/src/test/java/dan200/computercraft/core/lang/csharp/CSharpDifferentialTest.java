// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CSharpDifferentialTest {
    private static final String USINGS = """
        global using global::System;
        global using global::System.Collections.Generic;
        global using global::System.IO;
        global using global::System.Linq;
        global using global::System.Net.Http;
        global using global::System.Threading;
        global using global::System.Threading.Tasks;
        """;
    private static final String HARNESS = """
        static class __HarnessInit
        {
            [System.Runtime.CompilerServices.ModuleInitializer]
            internal static void Init() { System.Console.OutputEncoding = new System.Text.UTF8Encoding(false); }
        }
        """;
    private static final String RUNTIME_CONFIG = "{\"runtimeOptions\":{\"tfm\":\"net8.0\",\"framework\":{\"name\":\"Microsoft.NETCore.App\",\"version\":\"8.0.0\"}}}";

    private record Sdk(Path dotnet, Path csc, List<Path> refs) {
    }

    private static @Nullable Path newest(Path dir, String prefix) throws IOException {
        if (!Files.isDirectory(dir)) return null;
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().startsWith(prefix)).max(Comparator.comparing(p -> p.getFileName().toString())).orElse(null);
        }
    }

    private static @Nullable Sdk findSdk() throws IOException {
        var root = System.getenv("DOTNET_ROOT");
        var base = Path.of(root != null ? root : File.separatorChar == '\\' ? "C:\\Program Files\\dotnet" : "/usr/share/dotnet");
        var dotnet = base.resolve(File.separatorChar == '\\' ? "dotnet.exe" : "dotnet");
        if (!Files.isExecutable(dotnet)) return null;
        var sdk = newest(base.resolve("sdk"), "8.");
        var pack = newest(base.resolve("packs").resolve("Microsoft.NETCore.App.Ref"), "8.");
        if (sdk == null || pack == null) return null;
        var csc = sdk.resolve("Roslyn").resolve("bincore").resolve("csc.dll");
        var refDir = pack.resolve("ref").resolve("net8.0");
        if (!Files.exists(csc) || !Files.isDirectory(refDir)) return null;
        try (Stream<Path> s = Files.list(refDir)) {
            return new Sdk(dotnet, csc, s.filter(p -> p.toString().endsWith(".dll")).sorted().toList());
        }
    }

    @Test
    public void matchesTheRealDotnet() throws Exception {
        var sdk = findSdk();
        Assumptions.assumeTrue(sdk != null, "no .NET 8 SDK on this machine");

        var programs = CSharpTestSupport.programs("programs");
        var pool = Executors.newFixedThreadPool(4);
        var work = Files.createTempDirectory("csdiff");
        try {
            var rsp = new StringBuilder("-nologo\n-nostdlib\n-target:exe\n-langversion:12\n-nullable:enable\n-debug:portable\n-checked-\n");
            for (var r : sdk.refs()) rsp.append("-r:\"").append(r).append("\"\n");
            var rspFile = work.resolve("refs.rsp");
            Files.writeString(rspFile, rsp.toString());
            var jobs = new ArrayList<Future<String>>();
            for (var program : programs) {
                var dir = Files.createDirectories(work.resolve(program.getFileName().toString().replace(".cs", "")));
                Callable<String> job = () -> runReal(sdk, rspFile, dir, program);
                jobs.add(pool.submit(job));
            }
            var failures = new ArrayList<String>();
            for (var i = 0; i < programs.size(); i++) {
                var program = programs.get(i);
                var real = jobs.get(i).get();
                if (real.equals("COMPILE ERROR")) continue;
                var ours = CSharpTestSupport.run(CSharpTestSupport.read(program), CSharpTestSupport.input(program));
                if (!real.equals(ours)) failures.add(program.getFileName() + "\n--- real ---\n" + real + "--- ours ---\n" + ours);
            }
            assertEquals(List.of(), failures);
        } finally {
            pool.shutdownNow();
            try (var files = Files.walk(work)) {
                for (var p : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }

    private static String runReal(Sdk sdk, Path rsp, Path dir, Path program) throws IOException, InterruptedException {
        var prog = dir.resolve("Program.cs");
        Files.write(prog, Files.readAllBytes(program));
        Files.writeString(dir.resolve("usings.cs"), USINGS);
        Files.writeString(dir.resolve("harness.cs"), HARNESS);
        Files.writeString(dir.resolve("p.runtimeconfig.json"), RUNTIME_CONFIG);
        var compile = new ProcessBuilder(sdk.dotnet().toString(), sdk.csc().toString(), "@" + rsp, "-out:p.dll", "Program.cs", "usings.cs", "harness.cs")
            .directory(dir.toFile()).redirectErrorStream(true).start();
        compile.getInputStream().readAllBytes();
        if (!compile.waitFor(120, TimeUnit.SECONDS) || compile.exitValue() != 0) return "COMPILE ERROR";

        var out = dir.resolve("stdout.txt");
        var err = dir.resolve("stderr.txt");
        var inFile = CSharpTestSupport.sibling(program, ".in");
        var empty = dir.resolve("empty.txt");
        Files.writeString(empty, "");
        var run = new ProcessBuilder(sdk.dotnet().toString(), "exec", "--runtimeconfig", "p.runtimeconfig.json", "p.dll").directory(dir.toFile());
        run.redirectOutput(out.toFile());
        run.redirectError(err.toFile());
        run.redirectInput(Files.exists(inFile) ? inFile.toFile() : empty.toFile());
        var process = run.start();
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return "TIMEOUT";
        }
        var stdout = Files.readString(out, StandardCharsets.ISO_8859_1).replace("\r\n", "\n").replace(prog.toString(), "/Program.cs");
        var stderr = new StringBuilder();
        for (var line : Files.readString(err, StandardCharsets.ISO_8859_1).replace("\r\n", "\n").split("\n", -1)) {
            if (line.startsWith("   at System.") || line.startsWith("   at Microsoft.")) continue;
            stderr.append(line.replace(prog.toString(), "/Program.cs")).append('\n');
        }
        var errText = stderr.toString();
        if (errText.endsWith("\n\n")) errText = errText.substring(0, errText.length() - 1);
        if (errText.equals("\n")) errText = "";
        return stdout + "--- stderr ---\n" + errText;
    }
}
