// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import org.junit.jupiter.api.Test;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.compiler.CompileException;
import org.squiddev.cobalt.compiler.LoadState;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public class JavaFuzzTest {
    private static final String[] TOKENS = {
        "(", ")", "{", "}", "[", "]", ";", ",", ".", "int", "class", "\"", "'", "->", "::", "<", ">", "new", "return",
        "if", "else", "1e9", "0x", "@", "...", "?", ":", "switch", "case", "yield", "var", "this", "super", "null",
        "=", "+=", ">>>=", "instanceof", "record", "enum", "interface", "static", "\\u0041", "\"\"\"", "/*", "*/", "//",
        "x", "List<String>", "throws", "try", "catch", "finally", "default", "sealed", "permits", "9999999999", "'\\n'",
    };

    private static String mutate(String source, Random random) {
        var s = new StringBuilder(source);
        var edits = 1 + random.nextInt(4);
        for (var i = 0; i < edits && !s.isEmpty(); i++) {
            var at = random.nextInt(s.length());
            switch (random.nextInt(4)) {
                case 0 -> s.delete(at, Math.min(s.length(), at + 1 + random.nextInt(12)));
                case 1 -> s.insert(at, " " + TOKENS[random.nextInt(TOKENS.length)] + " ");
                case 2 -> {
                    var end = Math.min(s.length(), at + 1 + random.nextInt(40));
                    s.insert(random.nextInt(s.length()), s.substring(at, end));
                }
                default -> {
                    var end = Math.min(s.length(), at + 1 + random.nextInt(6));
                    s.replace(at, end, TOKENS[random.nextInt(TOKENS.length)]);
                }
            }
        }
        return s.toString();
    }

    private static void assertLoads(String lua, String what) {
        try {
            var state = LuaState.builder().build();
            LoadState.load(state, new ByteArrayInputStream(lua.getBytes(StandardCharsets.ISO_8859_1)), "@/Main.java", state.globals());
        } catch (CompileException | org.squiddev.cobalt.LuaError e) {
            fail("generated Lua does not load (" + what + "): " + e.getMessage() + "\n" + lua);
        }
    }

    @Test
    public void mutatedProgramsNeverCrashTheCompiler() {
        var sources = new ArrayList<String>();
        for (var p : JavaTestSupport.programs("programs")) sources.add(JavaTestSupport.read(p));
        var random = new Random(20261124);
        var compiler = new JavaCompiler();
        var compiled = 0;
        for (var i = 0; i < 600; i++) {
            var mutated = mutate(sources.get(random.nextInt(sources.size())), random);
            try {
                var result = compiler.compile(mutated, "@/Main.java");
                compiler.check(mutated);
                if (result.lua() != null) {
                    compiled++;
                    assertLoads(result.lua(), "mutation " + i);
                } else {
                    assertFalse(result.diagnostics().isEmpty(), "no Lua and no error for mutation " + i);
                }
            } catch (RuntimeException | StackOverflowError e) {
                throw new AssertionError("compiler threw on mutation " + i + ":\n" + mutated, e);
            }
        }
        assertTrue(compiled > 0, "some mutations should still compile");
    }

    @Test
    public void deepNestingIsAnErrorNotACrash() {
        var deep = "public class Main { public static void main(String[] a) { int x = " + "(".repeat(5000) + "1" + ")".repeat(5000) + "; } }";
        var result = new JavaCompiler().compile(deep, "@/Main.java");
        assertNull(result.lua());
        assertFalse(result.diagnostics().isEmpty());

        var blocks = "public class Main { public static void main(String[] a) { " + "{".repeat(3000) + "}".repeat(3000) + " } }";
        assertFalse(new JavaCompiler().compile(blocks, "@/Main.java").diagnostics().isEmpty());
    }

    @Test
    public void largeProgramsCompileQuickly() {
        var body = new StringBuilder();
        for (var i = 0; i < 4000; i++) body.append("        total += ").append(i).append(" * x;\n");
        var source = "public class Main {\n    public static void main(String[] args) {\n        int x = 2, total = 0;\n"
            + body + "        System.out.println(total);\n    }\n}\n";
        var start = System.nanoTime();
        var result = new JavaCompiler().compile(source, "@/Main.java");
        var ms = (System.nanoTime() - start) / 1_000_000;
        assertTrue(result.lua() != null, () -> result.diagnostics().toString());
        assertTrue(ms < 10_000, "compiling took " + ms + " ms");
        assertLoads(result.lua(), "large program");
    }

    @Test
    public void manyLocalsStayWithinLuaLimits() {
        var body = new StringBuilder();
        List<String> names = new ArrayList<>();
        for (var i = 0; i < 300; i++) {
            body.append("        int v").append(i).append(" = ").append(i).append(";\n");
            names.add("v" + i);
        }
        body.append("        Runnable r = () -> System.out.println(").append(String.join(" + ", names)).append(");\n        r.run();\n");
        var source = "public class Main {\n    public static void main(String[] args) {\n" + body + "    }\n}\n";
        var out = JavaTestSupport.run(source);
        assertTrue(out.startsWith("44850\n"), out);
    }
}
