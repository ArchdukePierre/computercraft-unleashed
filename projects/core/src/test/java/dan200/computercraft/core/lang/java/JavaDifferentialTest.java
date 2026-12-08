// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class JavaDifferentialTest {
    private static final Pattern FIRST_CLASS = Pattern.compile("(?m)^(?:public\\s+|final\\s+|abstract\\s+|sealed\\s+|non-sealed\\s+)*(?:class|interface|enum|record)\\s+(\\w+)");

    @Test
    public void matchesTheRealJdk() throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var javaExe = Path.of(System.getProperty("java.home"), "bin", File.separatorChar == '\\' ? "java.exe" : "java");
        Assumptions.assumeTrue(compiler != null && Files.isExecutable(javaExe), "no JDK on this machine");

        var programs = JavaTestSupport.programs("programs");
        var pool = Executors.newFixedThreadPool(4);
        var jobs = new ArrayList<Future<String>>();
        var work = Files.createTempDirectory("javadiff");
        try {
            for (var program : programs) {
                var source = JavaTestSupport.read(program);
                var dir = Files.createDirectories(work.resolve(program.getFileName().toString().replace(".java", "")));
                var file = dir.resolve("Main.java");
                Files.writeString(file, source, StandardCharsets.ISO_8859_1);
                var errors = new StringWriter();
                try (var fm = compiler.getStandardFileManager(null, null, StandardCharsets.ISO_8859_1)) {
                    var ok = compiler.getTask(errors, fm, null,
                        List.of("-d", dir.toString(), "-encoding", "ISO-8859-1", "-nowarn", "-g:source,lines"), null,
                        fm.getJavaFileObjects(file.toFile())).call();
                    if (!ok) {
                        jobs.add(pool.submit(() -> "COMPILE ERROR"));
                        continue;
                    }
                }
                var m = FIRST_CLASS.matcher(source);
                var mainClass = m.find() ? m.group(1) : "Main";
                var inFile = JavaTestSupport.sibling(program, ".in");
                jobs.add(pool.submit(() -> runReal(javaExe, dir, mainClass, inFile)));
            }

            var failures = new ArrayList<String>();
            for (var i = 0; i < programs.size(); i++) {
                var program = programs.get(i);
                var real = jobs.get(i).get();
                if (real.equals("COMPILE ERROR")) continue;
                var ours = JavaTestSupport.run(JavaTestSupport.read(program), JavaTestSupport.input(program));
                if (!real.equals(ours)) failures.add(program.getFileName() + "\n--- real ---\n" + real + "--- ours ---\n" + ours);
            }
            assertEquals(List.of(), failures);
        } finally {
            pool.shutdownNow();
            deleteAll(work);
        }
    }

    private static void deleteAll(Path root) throws IOException {
        try (var files = Files.walk(root)) {
            for (var p : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }

    private static String runReal(Path javaExe, Path dir, String mainClass, Path inFile) throws IOException, InterruptedException {
        var pb = new ProcessBuilder(javaExe.toString(), "-Xshare:auto", "-XX:TieredStopAtLevel=1", "-Dstdout.encoding=ISO-8859-1",
            "-Dstderr.encoding=ISO-8859-1", "-cp", dir.toString(), mainClass);
        var out = dir.resolve("stdout.txt");
        var err = dir.resolve("stderr.txt");
        pb.redirectOutput(out.toFile());
        pb.redirectError(err.toFile());
        pb.redirectInput(Files.exists(inFile) ? ProcessBuilder.Redirect.from(inFile.toFile()) : ProcessBuilder.Redirect.from(emptyFile(dir).toFile()));
        var process = pb.start();
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return "TIMEOUT";
        }
        return Files.readString(out, StandardCharsets.ISO_8859_1).replace("\r\n", "\n") + "--- stderr ---\n"
            + Files.readString(err, StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
    }

    private static Path emptyFile(Path dir) throws IOException {
        var empty = dir.resolve("empty.txt");
        if (!Files.exists(empty)) Files.writeString(empty, "");
        return empty;
    }
}
