// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.Diagnostic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.compiler.LoadState;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@Isolated
public class GoFuzzTest {
    private static final String FRAGMENTS = "{}()[];,.:=+-*/%&|^<>!~\"'`\\\n\t 0123456789abcxyz_ func var type if for go chan map struct interface ... <- := ";

    private static List<String> seeds() {
        var out = new ArrayList<String>();
        for (var folder : List.of("programs", "errors")) {
            for (var file : GoTestFiles.programs(GoTestFiles.folder(folder))) out.add(GoTestFiles.read(file));
        }
        return out;
    }

    private static String mutate(String s, Random random) {
        if (s.isEmpty()) return "x";
        var a = random.nextInt(s.length());
        var b = Math.min(s.length(), a + 1 + random.nextInt(40));
        return switch (random.nextInt(7)) {
            case 0 -> s.substring(0, a);
            case 1 -> s.substring(0, a) + s.substring(b);
            case 2 -> s.substring(0, a) + s.substring(a, b) + s.substring(a);
            case 3 -> {
                var sb = new StringBuilder(s);
                for (var i = 0; i < 1 + random.nextInt(4); i++) {
                    var at = random.nextInt(sb.length() + 1);
                    var len = 1 + random.nextInt(6);
                    var start = random.nextInt(FRAGMENTS.length() - len);
                    sb.insert(at, FRAGMENTS, start, start + len);
                }
                yield sb.toString();
            }
            case 4 -> {
                var chars = s.toCharArray();
                for (var i = 0; i < 1 + random.nextInt(5); i++) {
                    chars[random.nextInt(chars.length)] = FRAGMENTS.charAt(random.nextInt(FRAGMENTS.length()));
                }
                yield new String(chars);
            }
            case 5 -> {
                var lines = new ArrayList<>(List.of(s.split("\n", -1)));
                if (lines.size() > 2) {
                    var i = random.nextInt(lines.size());
                    var j = random.nextInt(lines.size());
                    var t = lines.get(i);
                    lines.set(i, lines.get(j));
                    lines.set(j, t);
                }
                yield String.join("\n", lines);
            }
            default -> {
                var sb = new StringBuilder();
                for (var i = 0; i < random.nextInt(200); i++) sb.append((char) random.nextInt(256));
                yield s.substring(0, a) + sb + s.substring(a);
            }
        };
    }

    private static void compiles(String source) {
        var compiler = new GoCompiler();
        try {
            var result = compiler.compile(source, "@/fuzz.go");
            compiler.check(source);
            for (var d : result.diagnostics()) {
                assertFalse(d.message().startsWith("internal error"), () -> "Internal error " + d.message() + " for:\n" + source);
            }
            var lua = result.lua();
            if (lua != null) {
                var state = LuaState.builder().build();
                LoadState.load(state, new ByteArrayInputStream(lua.getBytes(StandardCharsets.ISO_8859_1)), "@/fuzz.go", state.globals());
            }
        } catch (Throwable e) {
            fail("Compiler failed on:\n" + source, e);
        }
    }

    @Test
    public void mutatedPrograms() {
        var random = new Random(20261124);
        var seeds = seeds();
        for (var i = 0; i < 600; i++) {
            var source = seeds.get(random.nextInt(seeds.size()));
            for (var j = 0; j <= random.nextInt(3); j++) source = mutate(source, random);
            compiles(source);
        }
    }

    @Test
    public void garbage() {
        var random = new Random(7);
        for (var i = 0; i < 200; i++) {
            var sb = new StringBuilder();
            for (var j = 0; j < random.nextInt(400); j++) {
                sb.append(random.nextBoolean() ? (char) random.nextInt(256) : FRAGMENTS.charAt(random.nextInt(FRAGMENTS.length())));
            }
            compiles(sb.toString());
            compiles("package main\n" + sb);
            compiles("package main\nfunc main() {\n" + sb + "\n}\n");
        }
    }

    private static List<Diagnostic> problems(String source) {
        return new GoCompiler().compile(source, "@/deep.go").diagnostics();
    }

    @Test
    public void deepNestingIsAnError() {
        var depth = 20000;
        var cases = List.of(
            "package main\nvar x = " + "(".repeat(depth) + "1" + ")".repeat(depth) + "\nfunc main() {}\n",
            "package main\nfunc main() {\n" + "{".repeat(depth) + "}".repeat(depth) + "\n}\n",
            "package main\nvar x " + "[]".repeat(depth) + "int\nfunc main() {}\n",
            "package main\nfunc main() {\n" + "if true {\n".repeat(depth) + "}\n".repeat(depth) + "}\n",
            "package main\nvar x = " + "^".repeat(depth) + "1\nfunc main() {}\n",
            "package main\nvar f = " + "func() {".repeat(depth) + "}".repeat(depth) + "\nfunc main() {}\n"
        );
        for (var source : cases) {
            var found = problems(source);
            assertFalse(found.isEmpty());
            assertTrue(found.get(0).message().contains("too deeply nested"), found.get(0).message());
        }
    }

    @Test
    public void bigProgramCompilesQuickly() {
        var sb = new StringBuilder("package main\n\nimport \"fmt\"\n\n");
        for (var i = 0; i < 1000; i++) {
            sb.append("func f").append(i).append("(x int) int {\n\ty := x * 2\n\tif y > 10 {\n\t\treturn y - ").append(i).append("\n\t}\n\treturn y\n}\n\n");
        }
        sb.append("func main() {\n\ttotal := 0\n");
        for (var i = 0; i < 1000; i++) sb.append("\ttotal += f").append(i).append("(").append(i).append(")\n");
        sb.append("\tfmt.Println(total)\n}\n");
        var source = sb.toString();
        assertTrue(source.split("\n").length > 5000);
        var compiler = new GoCompiler();
        compiler.compile(source, "@/big.go");
        var start = System.nanoTime();
        var result = compiler.compile(source, "@/big.go");
        var ms = (System.nanoTime() - start) / 1_000_000;
        assertEquals(List.of(), result.diagnostics());
        assertTrue(ms < 3000, "Took " + ms + " ms");
        var lua = result.lua();
        assertTrue(lua != null && lua.length() < source.length() * 20, "Output too large");
    }
}
