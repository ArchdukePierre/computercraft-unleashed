// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public class CSharpCorpusTest {
    @TestFactory
    public Stream<DynamicTest> programs() {
        return CSharpTestSupport.programs("programs").stream().map(p -> DynamicTest.dynamicTest(name(p), () -> check(p)));
    }

    @TestFactory
    public Stream<DynamicTest> compileErrors() {
        return CSharpTestSupport.programs("errors").stream().map(p -> DynamicTest.dynamicTest(name(p), () -> check(p)));
    }

    private static String name(Path p) {
        return p.getFileName().toString();
    }

    static void check(Path program) {
        var expectedFile = CSharpTestSupport.sibling(program, ".expected");
        if (!Files.exists(expectedFile)) return;
        var expected = CSharpTestSupport.read(expectedFile);
        var source = CSharpTestSupport.read(program);
        if (expected.startsWith("COMPILE ERROR")) {
            var result = CSharpTestSupport.compile(source);
            assertNull(result.lua(), "the C# compiler rejects this program, so must we");
            var want = CSharpTestSupport.firstCscError(expected);
            assertNotNull(want);
            assertEquals(want, CSharpTestSupport.firstError(result), "the first error, like the C# compiler's");
            return;
        }
        assertEquals(expected, CSharpTestSupport.run(source, CSharpTestSupport.input(program)));
    }
}
