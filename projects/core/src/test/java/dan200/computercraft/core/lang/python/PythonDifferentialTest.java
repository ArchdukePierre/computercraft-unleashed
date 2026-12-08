// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PythonDifferentialTest {
    private static boolean hasCPython310() {
        try {
            var process = new ProcessBuilder("python", "--version").redirectErrorStream(true).start();
            var out = new String(process.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
            return process.waitFor(30, TimeUnit.SECONDS) && out.startsWith("Python 3.10");
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static final Pattern PATH = Pattern.compile("File \"[^\"\\n]*[\\\\/]([A-Za-z_]\\w*\\.py)\"");

    @TestFactory
    List<DynamicTest> corpusAgainstCPython() throws IOException {
        Assumptions.assumeTrue(hasCPython310(), "CPython 3.10 is not installed");
        var tests = new ArrayList<DynamicTest>();
        var dir = PythonProgramsTest.resourceDir("corpus");
        for (var name : PythonProgramsTest.corpusNames()) {
            tests.add(DynamicTest.dynamicTest(name, () -> {
                var outFile = Files.createTempFile("cpython", ".out");
                var errFile = Files.createTempFile("cpython", ".err");
                var builder = new ProcessBuilder("python", "-B", "-s", name).directory(dir.toFile())
                    .redirectOutput(outFile.toFile()).redirectError(errFile.toFile());
                builder.environment().put("PYTHONHASHSEED", "0");
                builder.environment().put("PYTHONIOENCODING", "latin-1");
                builder.environment().put("PYTHONUTF8", "0");
                var input = dir.resolve(name.replace(".py", ".in"));
                var inFile = Files.exists(input) ? input : Files.createTempFile("cpython", ".in");
                builder.redirectInput(inFile.toFile());
                var process = builder.start();
                if (!process.waitFor(120, TimeUnit.SECONDS)) process.destroyForcibly();
                var stdout = Files.readString(outFile, StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
                var stderr = Files.readString(errFile, StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
                Files.deleteIfExists(outFile);
                Files.deleteIfExists(errFile);
                if (!inFile.equals(input)) Files.deleteIfExists(inFile);
                stderr = stderr.replace("File \"" + name + "\"", "File \"/" + name + "\"");
                stderr = PATH.matcher(stderr).replaceAll("File \"/$1\"");

                var source = Objects.requireNonNull(PyHarness.resource("corpus/" + name));
                var inputText = PyHarness.resource("corpus/" + name.replace(".py", ".in"));
                var lines = inputText == null ? new String[0] : inputText.split("\n");
                var path = "/" + name;
                var ours = PyHarness.run(path, Map.of(path, source), List.of(), "", lines);
                assertEquals(stdout, ours.output(), "output of " + name);
                assertEquals(stderr, ours.errors(), "errors of " + name);
            }));
        }
        return tests;
    }
}
