// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

public class RubyCasesTest {
    static final List<String> FILES = List.of("basics.txt", "control.txt", "objects.txt", "errors.txt", "library.txt", "more.txt", "adversarial.txt");

    record Case(String name, String code, String expected, List<String> input, int line) {
    }

    @TestFactory
    public Stream<DynamicContainer> cases() {
        return FILES.stream().map(file -> DynamicContainer.dynamicContainer(file, parse(read(file)).stream().map(c ->
            DynamicTest.dynamicTest(c.name() + " (" + file + ":" + c.line() + ")", () -> check(c))
        )));
    }

    @TestFactory
    public Stream<DynamicTest> everyFileHasCases() {
        return FILES.stream().map(file -> DynamicTest.dynamicTest(file, () -> assertFalse(parse(read(file)).isEmpty(), file)));
    }

    private static void check(Case c) {
        var result = LuaHarness.compileAndRun("ruby", c.code(), c.input().toArray(new String[0]));
        var actual = result.all();
        if (!(actual + "\n").equals(c.expected())) assertEquals(c.expected(), actual, c.name());
    }

    static String read(String file) {
        try (var stream = RubyCasesTest.class.getResourceAsStream("cases/" + file)) {
            if (stream == null) throw new IllegalStateException("No case file " + file);
            return new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Case> parse(String text) {
        var cases = new ArrayList<Case>();
        var lines = text.split("\n", -1);
        String name = null;
        var code = new StringBuilder();
        var expected = new StringBuilder();
        List<String> input = new ArrayList<>();
        boolean inExpected = false;
        int start = 0;
        for (int i = 0; i <= lines.length; i++) {
            var line = i < lines.length ? lines[i] : null;
            if (line == null || line.startsWith("#=== ")) {
                if (name != null) cases.add(new Case(name, code.toString(), expected.toString(), input, start));
                if (line == null) break;
                name = line.substring(5).trim();
                code = new StringBuilder();
                expected = new StringBuilder();
                input = new ArrayList<>();
                inExpected = false;
                start = i + 1;
            } else if (name == null) {
                assertFalse(line.startsWith("#---"), "Expected output before any case");
            } else if (!inExpected && line.equals("#---")) {
                inExpected = true;
            } else if (!inExpected && line.startsWith("#<<< ")) {
                input.add(line.substring(5));
            } else if (inExpected) {
                expected.append(line).append('\n');
            } else {
                code.append(line).append('\n');
            }
        }
        return cases;
    }
}
