// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public class JavaCorpusTest {
    @TestFactory
    public Stream<DynamicTest> programs() {
        return JavaTestSupport.programs("programs").stream().map(p -> DynamicTest.dynamicTest(name(p), () -> check(p)));
    }

    @TestFactory
    public Stream<DynamicTest> compileErrors() {
        return JavaTestSupport.programs("errors").stream().map(p -> DynamicTest.dynamicTest(name(p), () -> check(p)));
    }

    private static String name(Path p) {
        return p.getFileName().toString();
    }

    static void check(Path program) {
        var expectedFile = JavaTestSupport.sibling(program, ".expected");
        if (!Files.exists(expectedFile)) return;
        var expected = JavaTestSupport.read(expectedFile);
        var source = JavaTestSupport.read(program);
        if (expected.startsWith("COMPILE ERROR")) {
            var result = JavaTestSupport.compile(source);
            assertNull(result.lua(), "javac rejects this program, so must we");
            var want = JavaTestSupport.firstJavacError(expected);
            assertNotNull(want);
            assertEquals(want, JavaTestSupport.firstError(result), "the first error, like javac's");
            return;
        }
        assertEquals(expected, JavaTestSupport.run(source, JavaTestSupport.input(program)));
    }
}
