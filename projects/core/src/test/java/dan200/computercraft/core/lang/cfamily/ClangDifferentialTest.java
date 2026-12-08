// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ResourceLock(CFamilyTesting.LOCK)
public class ClangDifferentialTest {
    private static boolean enabled() {
        return "1".equals(System.getenv("CFAMILY_CLANG")) || "true".equals(System.getProperty("cfamily.clang"));
    }

    private static Path withExtension(Path source, String ext) {
        var s = source.toString();
        return Path.of(s.substring(0, s.lastIndexOf('.')) + ext);
    }

    private static Path resourceDir(String dir) {
        var url = ClangDifferentialTest.class.getResource("/dan200/computercraft/core/lang/" + dir);
        if (url == null) throw new IllegalStateException("Missing test resources " + dir);
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> command(boolean cpp, Path source, Path exe) {
        var cmd = new ArrayList<String>();
        cmd.add(cpp ? "clang++" : "clang");
        cmd.add(cpp ? "-std=c++20" : "-std=c17");
        cmd.add("-w");
        cmd.add("-O1");
        cmd.add("-fno-strict-aliasing");
        if (System.getProperty("os.name", "").startsWith("Windows")) cmd.add("-Wl,/STACK:16777216");
        cmd.add(source.getFileName().toString());
        cmd.add("-o");
        cmd.add(exe.toString());
        return cmd;
    }

    private static String clangRun(boolean cpp, Path source, Path work) throws IOException, InterruptedException {
        var name = source.getFileName().toString();
        var exe = work.resolve(name.substring(0, name.lastIndexOf('.')) + ".exe");
        var build = new ProcessBuilder(command(cpp, source, exe)).directory(source.getParent().toFile()).redirectErrorStream(true).start();
        var log = new String(build.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
        if (!build.waitFor(120, TimeUnit.SECONDS) || build.exitValue() != 0) return "[clang compile error]\n" + log;
        var run = new ProcessBuilder(exe.toString()).directory(work.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
        var input = withExtension(source, ".in");
        if (Files.exists(input)) run.redirectInput(input.toFile());
        var p = run.start();
        var out = new String(p.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        if (!p.waitFor(60, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            return out + "[timeout]\n";
        }
        if (p.exitValue() != 0 && p.exitValue() < 256) out += "[exit " + p.exitValue() + "]\n";
        return out;
    }

    private static boolean clangWorks(Path work) {
        try {
            var hello = work.resolve("hello_probe.c");
            Files.writeString(hello, "#include <stdio.h>\nint main(void) { puts(\"ok\"); return 0; }\n");
            return "ok\n".equals(clangRun(false, hello, work));
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static Stream<DynamicTest> programs(String lang, String ext) throws IOException {
        Assumptions.assumeTrue(enabled(), "set CFAMILY_CLANG=1 to compare with clang");
        var work = Files.createTempDirectory("cfamily-clang");
        Assumptions.assumeTrue(clangWorks(work), "clang cannot build and run programs here");
        var dir = resourceDir(lang + "/programs");
        List<Path> files;
        try (var stream = Files.list(dir)) {
            files = stream.filter(p -> p.toString().endsWith(ext) && Files.exists(withExtension(p, ".expected"))
                && !Files.exists(withExtension(p, ".out"))).sorted().toList();
        }
        var pool = Executors.newFixedThreadPool(Math.max(2, Runtime.getRuntime().availableProcessors() / 2));
        Map<Path, Future<String>> results = new LinkedHashMap<>();
        for (var f : files) {
            var own = Files.createDirectories(work.resolve(f.getFileName().toString().replace('.', '_')));
            results.put(f, pool.submit(() -> clangRun(ext.equals(".cpp"), f, own)));
        }
        pool.shutdown();
        var tests = new ArrayList<DynamicTest>();
        for (var e : results.entrySet()) {
            var file = e.getKey();
            tests.add(DynamicTest.dynamicTest(file.getFileName().toString(), () -> {
                String actual;
                try {
                    actual = e.getValue().get();
                } catch (ExecutionException ex) {
                    throw new UncheckedIOException(new IOException(ex.getCause()));
                }
                var expected = Files.readString(withExtension(file, ".expected"), StandardCharsets.ISO_8859_1)
                    .replace("\r\n", "\n");
                assertEquals(expected, actual, "clang output of " + file.getFileName());
            }));
        }
        return tests.stream();
    }

    @TestFactory
    public Stream<DynamicTest> c() throws IOException {
        return programs("c", ".c");
    }

    @TestFactory
    public Stream<DynamicTest> cpp() throws IOException {
        return programs("cpp", ".cpp");
    }
}
