// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.parallel.Isolated;

import java.nio.file.Files;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@Isolated
public class GoProgramsTest {
    @TestFactory
    public Stream<DynamicTest> programs() {
        return GoTestFiles.programs(GoTestFiles.folder("programs")).stream().map(file -> DynamicTest.dynamicTest(GoTestFiles.name(file), () -> {
            var source = GoTestFiles.read(file);
            var expected = GoTestFiles.read(GoTestFiles.sibling(file, ".out"));
            var inputFile = GoTestFiles.sibling(file, ".in");
            var input = Files.exists(inputFile) ? GoTestFiles.lines(GoTestFiles.read(inputFile)) : new String[0];
            var result = LuaHarness.compileAndRun("go", source, input);
            assertEquals(expected, result.all());
        }));
    }

    @TestFactory
    public Stream<DynamicTest> compileErrors() {
        return GoTestFiles.programs(GoTestFiles.folder("errors")).stream().map(file -> DynamicTest.dynamicTest(GoTestFiles.name(file), () -> {
            var source = GoTestFiles.read(file);
            var expected = GoTestFiles.read(GoTestFiles.sibling(file, ".err")).stripTrailing();
            var compiler = new GoCompiler();
            var result = compiler.compile(source, "@/main.go");
            assertNull(result.lua(), "A program with errors must not compile");
            assertEquals(expected, LuaHarness.describe(result.diagnostics()));
            assertEquals(expected, LuaHarness.describe(compiler.check(source)), "check() must agree with compile()");
        }));
    }
}
