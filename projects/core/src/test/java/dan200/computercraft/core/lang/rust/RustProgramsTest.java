// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RustProgramsTest {
    @TestFactory
    public List<DynamicTest> programs() throws IOException, URISyntaxException {
        var url = Objects.requireNonNull(RustProgramsTest.class.getResource("/dan200/computercraft/core/lang/rust/programs"));
        var dir = Path.of(url.toURI());
        var tests = new ArrayList<DynamicTest>();
        try (var files = Files.list(dir)) {
            for (var file : files.filter(p -> p.toString().endsWith(".rs")).sorted().toList()) {
                var name = file.getFileName().toString().replace(".rs", "");
                tests.add(DynamicTest.dynamicTest(name, () -> check(dir, name)));
            }
        }
        return tests;
    }

    private static void check(Path dir, String name) throws IOException {
        var source = Files.readString(dir.resolve(name + ".rs"), StandardCharsets.UTF_8);
        var expected = Files.readString(dir.resolve(name + ".expected"), StandardCharsets.UTF_8).replace("\r\n", "\n");
        var inputFile = dir.resolve(name + ".in");
        var input = Files.exists(inputFile) ? Files.readAllLines(inputFile, StandardCharsets.UTF_8).toArray(new String[0]) : new String[0];
        var result = LuaHarness.compileAndRun("rust", source, input);
        assertNull(result.error(), () -> "Program stopped with an error. Output so far:\n" + utf8(result.output()) + utf8(result.errors()));
        assertEquals(expected, utf8(result.output()), "Standard output differs from rustc's");
        var panicFile = dir.resolve(name + ".panic");
        if (Files.exists(panicFile)) {
            var panic = Files.readString(panicFile, StandardCharsets.UTF_8).replace("\r\n", "\n").trim();
            var errors = utf8(result.errors());
            assertTrue(errors.contains("panicked at") && errors.contains(panic), () -> "Expected the panic\n" + panic + "\nbut the errors were\n" + errors);
        } else {
            assertTrue(!utf8(result.errors()).contains("panicked at"), () -> "Unexpected panic:\n" + utf8(result.errors()));
        }
    }

    private static String utf8(String bytes) {
        return new String(bytes.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
    }
}
