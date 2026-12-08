// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.Languages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.compiler.LoadState;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class PythonCompilerTest {
    private static final PythonCompiler COMPILER = new PythonCompiler();

    private static CompileResult compile(String source) {
        return Languages.compile(COMPILER, source, "@/test.py");
    }

    @Test
    void registered() {
        var language = Objects.requireNonNull(Languages.byId("python"));
        assertEquals("Python", language.name());
        assertEquals(List.of("py"), language.extensions());
        assertEquals(language, Languages.forFile("hello.py"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        x = = 1                       | 1 | 5  | SyntaxError: invalid syntax
        print('a'                     | 1 | 6  | SyntaxError: '(' was never closed
        def f(:\\n    pass            | 1 | 7  | SyntaxError: invalid syntax
        if x\\n    pass               | 1 | 5  | SyntaxError: expected ':'
        x = 1 +                       | 1 | 8  | SyntaxError: invalid syntax
        for i in range(3)\\n    i     | 1 | 18 | SyntaxError: expected ':'
        class A\\n    pass            | 1 | 8  | SyntaxError: expected ':'
        return 1                      | 1 | 1  | SyntaxError: 'return' outside function
        x = [1, 2\\ny = 3             | 1 | 5  | SyntaxError: '[' was never closed
        f(a=1, a=2)                   | 1 | 8  | SyntaxError: keyword argument repeated: a
        1 = x                         | 1 | 1  | SyntaxError: cannot assign to literal here. Maybe you meant '==' instead of '='?
        print 'x'                     | 1 | 1  | SyntaxError: Missing parentheses in call to 'print'. Did you mean print(...)?
        def f():\\npass               | 2 | 1  | IndentationError: expected an indented block after function definition on line 1
        a = 'unterminated             | 1 | 5  | SyntaxError: unterminated string literal (detected at line 1)
        x = (1, 2]                    | 1 | 10 | SyntaxError: closing parenthesis ']' does not match opening parenthesis '('
        def f(a, a): pass             | 1 | 10 | SyntaxError: duplicate argument 'a' in function definition
        nonlocal x                    | 1 | 1  | SyntaxError: nonlocal declaration not allowed at module level
        x = 1 if 2                    | 1 | 5  | SyntaxError: expected 'else' after 'if' expression
        import os\\nfrom __future__ import annotations | 2 | 1 | SyntaxError: from __future__ imports must occur at the beginning of the file
        from __future__ import braces | 1 | 1  | SyntaxError: not a chance
        break                         | 1 | 1  | SyntaxError: 'break' outside loop
        async def f(): pass           | 1 | 1  | SyntaxError: async and await are not supported
        def f():\\n    def g():\\n        nonlocal x\\n    return g | 3 | 9 | SyntaxError: no binding for nonlocal 'x' found
        def f():\\n    nonlocal y     | 2 | 5  | SyntaxError: no binding for nonlocal 'y' found
        """)
    void errorPositions(String source, int line, int column, String message) {
        var program = source.trim().replace("\\n", "\n") + "\n";
        var diagnostics = COMPILER.check(program);
        assertFalse(diagnostics.isEmpty(), "Expected an error for " + program);
        var d = diagnostics.get(0);
        assertEquals(message, d.message(), program);
        assertEquals(line, d.line(), "line of " + program);
        assertEquals(column, d.column(), "column of " + program);
        assertTrue(d.isError());
        assertTrue(d.endLine() > d.line() || d.endColumn() > d.column(), "end of " + program);
    }

    @Test
    void validProgramsHaveNoDiagnostics() {
        var programs = List.of(
            "x = 1\n", "def f(*args, **kw):\n    return args, kw\n", "class A:\n    pass\n", "match x:\n    case [1, *rest]:\n        pass\n",
            "lambda: (yield)\n", "print(f'{x!r:>{w}}')\n", "a = b = c = 1\n", "with open('f') as f, open('g') as g:\n    pass\n",
            "try:\n    pass\nexcept* ValueError:\n    pass\n".replace("except*", "except"), "x = [i for i in range(3) if i]\n",
            "@decorator\nclass C(Base, metaclass=M):\n    x: int = 1\n", "global q\nq = 1\n", "assert x, 'msg'\n", "del a[0], b.c\n"
        );
        for (var program : programs) assertEquals(List.of(), COMPILER.check(program), program);
    }

    @Test
    void bigDisplaysCallsAndFStringsRun() {
        var dict = new StringBuilder("d = {");
        var args = new StringBuilder("print(len([");
        var call = new StringBuilder("def f(*a, **k):\n    return len(a), len(k)\nprint(f(");
        var keywords = new StringBuilder();
        var fstr = new StringBuilder("x = 7\ns = f\"");
        for (var i = 0; i < 300; i++) {
            dict.append(i == 0 ? "" : ", ").append("'k").append(i).append("': ").append(i);
            args.append(i == 0 ? "" : ", ").append(i);
            call.append(i).append(", ");
            keywords.append(i == 0 ? "" : ", ").append("k").append(i).append("=").append(i);
            fstr.append("{x}");
        }
        var program = dict + "}\nprint(len(d), d['k299'], list(d)[:2])\n"
            + "e = {**d, " + dict.substring(5) + ", 'z': 0}\nprint(len(e))\n"
            + args + "]), {" + args.substring(11) + "} == set(range(300)))\n"
            + call + keywords + "))\n"
            + fstr + "\"\nprint(len(s), s[:5])\n";
        var result = PyHarness.run(program);
        assertNull(result.error(), result.errors());
        assertEquals("300 299 ['k0', 'k1']\n301\n300 True\n(300, 300)\n300 77777\n", result.output());
    }

    @Test
    void deepNestingIsAnError() {
        var program = "x = " + "(".repeat(5000) + "1" + ")".repeat(5000) + "\n";
        var result = compile(program);
        assertNull(result.lua());
        assertTrue(result.diagnostics().get(0).message().contains("nested"), result.diagnostics().toString());

        var blocks = new StringBuilder();
        for (var i = 0; i < 300; i++) blocks.append(" ".repeat(i)).append("if x:\n");
        blocks.append(" ".repeat(300)).append("pass\n");
        assertNotNull(COMPILER.check(blocks.toString()));
    }

    @Test
    void largeProgramsCompileQuickly() {
        var program = new StringBuilder();
        for (var i = 0; i < 5000; i++) {
            program.append("def f").append(i).append("(a, b=").append(i).append("):\n")
                .append("    return [x * a + b for x in range(").append(i % 10).append(")]\n");
        }
        compile(program.toString());
        var start = System.nanoTime();
        var result = compile(program.toString());
        var ms = (System.nanoTime() - start) / 1_000_000;
        assertNotNull(result.lua(), result.diagnostics().toString());
        assertTrue(ms < 3000, "10,000 lines took " + ms + " ms");
        assertTrue(Objects.requireNonNull(result.lua()).length() < program.length() * 16, "Output stays proportional");
    }

    @Test
    void outputKeepsLineNumbers() {
        var lua = Objects.requireNonNull(compile("x = 1\n\n\ny = 2\nprint(x)\n").lua());
        var lines = lua.split("\n", -1);
        assertTrue(lines[3].contains("y"), lua);
        assertTrue(lines[4].contains("print") || lines[4].contains("PRINT"), lua);
    }

    @Test
    void fuzz() throws Exception {
        var seeds = new ArrayList<String>();
        seeds.add(Objects.requireNonNull(PyHarness.resource("corpus/basics_classes.py")));
        seeds.add(Objects.requireNonNull(PyHarness.resource("corpus/core_generators.py")));
        seeds.add(Objects.requireNonNull(PyHarness.resource("corpus/core_match.py")));
        seeds.add(Objects.requireNonNull(PyHarness.resource("corpus/basics_strings.py")));
        var random = new Random(1234);
        var state = LuaState.builder().build();
        var alphabet = "()[]{}:;,.=+-*/%<>!&|^~@'\"\\\n\t #abcxyz019_ifdefclassreturnyieldlambda";
        for (var i = 0; i < 1500; i++) {
            var seed = seeds.get(random.nextInt(seeds.size()));
            String program;
            switch (i % 4) {
                case 0 -> program = seed.substring(0, random.nextInt(seed.length()));
                case 1 -> {
                    var chars = seed.toCharArray();
                    for (var j = 0; j < 5; j++) chars[random.nextInt(chars.length)] = alphabet.charAt(random.nextInt(alphabet.length()));
                    program = new String(chars);
                }
                case 2 -> {
                    var sb = new StringBuilder();
                    for (var j = 0; j < 200; j++) sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
                    program = sb.toString();
                }
                default -> {
                    var sb = new StringBuilder();
                    for (var j = 0; j < 300; j++) sb.append((char) random.nextInt(256));
                    program = sb.toString();
                }
            }
            CompileResult result;
            try {
                result = COMPILER.compile(program, "@/fuzz.py");
            } catch (RuntimeException | StackOverflowError e) {
                fail("Compiler threw on input " + i + ": " + e);
                return;
            }
            var lua = result.lua();
            if (lua == null) {
                assertFalse(result.diagnostics().isEmpty());
                for (Diagnostic d : result.diagnostics()) assertTrue(d.line() >= 1 && d.column() >= 1, d.toString());
                continue;
            }
            try {
                LoadState.load(state, new ByteArrayInputStream(lua.getBytes(StandardCharsets.ISO_8859_1)), "@/fuzz.py", state.globals());
            } catch (Exception e) {
                fail("Output of input " + i + " does not load: " + e + "\n" + program);
            }
        }
    }
}
