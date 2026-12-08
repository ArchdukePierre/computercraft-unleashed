// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PythonProgramsTest {
    static Path resourceDir(String name) {
        var url = Objects.requireNonNull(PythonProgramsTest.class.getResource(PyHarness.RESOURCES + name), name);
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<String> corpusNames() throws IOException {
        var names = new ArrayList<String>();
        try (var files = Files.list(resourceDir("corpus"))) {
            files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".py") && !n.startsWith("_")).sorted().forEach(names::add);
        }
        return names;
    }

    @TestFactory
    List<DynamicTest> corpus() throws IOException {
        var tests = new ArrayList<DynamicTest>();
        for (var name : corpusNames()) {
            tests.add(DynamicTest.dynamicTest(name, () -> {
                var source = Objects.requireNonNull(PyHarness.resource("corpus/" + name));
                var expectedOut = Objects.requireNonNull(PyHarness.resource("corpus/expected/" + name + ".out"));
                var expectedErr = Objects.requireNonNull(PyHarness.resource("corpus/expected/" + name + ".err"));
                var inputText = PyHarness.resource("corpus/" + name.replace(".py", ".in"));
                var input = inputText == null ? new String[0] : inputText.split("\n");
                var path = "/" + name;
                var result = PyHarness.run(path, Map.of(path, source), List.of(), "", input);
                assertEquals(expectedOut, result.output(), "output of " + name);
                assertEquals(expectedErr, result.errors(), "errors of " + name);
            }));
        }
        return tests;
    }

    private static final Pattern SNIPPET = Pattern.compile("^### ", Pattern.MULTILINE);

    static List<PyHarness.Program> snippets(String category) {
        var text = Objects.requireNonNull(PyHarness.resource("snippets/" + category + ".snip"));
        var out = new ArrayList<PyHarness.Program>();
        var blocks = SNIPPET.split(text);
        for (var i = 1; i < blocks.length; i++) {
            var block = blocks[i];
            var nl = block.indexOf('\n');
            out.add(new PyHarness.Program(block.substring(0, nl).trim(), block.substring(nl + 1)));
        }
        return out;
    }

    static Map<String, PyHarness.Output> expected(String category) {
        var text = Objects.requireNonNull(PyHarness.resource("snippets/" + category + ".expected"));
        var map = new java.util.LinkedHashMap<String, PyHarness.Output>();
        var i = 0;
        while (i < text.length()) {
            var nl = text.indexOf('\n', i);
            var name = text.substring(i + 4, nl);
            var nl2 = text.indexOf('\n', nl + 1);
            var lengths = text.substring(nl + 1, nl2).split(" ");
            var outLength = Integer.parseInt(lengths[0]);
            var errLength = Integer.parseInt(lengths[1]);
            var start = nl2 + 1;
            map.put(name, new PyHarness.Output(text.substring(start, start + outLength),
                text.substring(start + outLength, start + outLength + errLength)));
            i = start + outLength + errLength;
        }
        return map;
    }

    @TestFactory
    List<DynamicTest> snippets() {
        var tests = new ArrayList<DynamicTest>();
        for (var category : List.of("numbers", "strings", "collections", "formats", "statements", "errors")) {
            var programs = snippets(category);
            var expected = expected(category);
            var actual = PyHarness.runBatch("snippet.py", programs, "Ada");
            for (var program : programs) {
                tests.add(DynamicTest.dynamicTest(category + "/" + program.name(), () -> {
                    var want = Objects.requireNonNull(expected.get(program.name()), program.name());
                    var got = Objects.requireNonNull(actual.get(program.name()));
                    assertEquals(want.output(), got.output(), "output of\n" + program.source());
                    assertEquals(want.errors(), got.errors(), "errors of\n" + program.source());
                }));
            }
        }
        return tests;
    }
}
