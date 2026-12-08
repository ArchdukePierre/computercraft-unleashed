// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.LanguageCompiler;
import dan200.computercraft.core.lang.Languages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.compiler.LoadState;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@ResourceLock(CFamilyTesting.LOCK)
public class CFamilyFuzzTest {
    private static final String[] VOCAB = {
        "{", "}", "(", ")", "[", "]", ";", ",", "<", ">", "::", "*", "&", "&&", "=", "==", "+", "-", "->", ".", "...",
        "#", "##", "\"", "'", "/*", "*/", "//", "\\", "\n", "0x", "1e", "07", "'a'", "\"s\"", "int", "char", "struct",
        "union", "enum", "typedef", "static", "const", "return", "if", "else", "for", "while", "do", "switch", "case",
        "default", "break", "goto", "sizeof", "void", "unsigned", "long", "double", "template", "typename", "class",
        "public:", "virtual", "operator", "new", "delete", "try", "catch", "throw", "auto", "decltype", "using",
        "namespace", "constexpr", "[&]", "#define X", "#if", "#endif", "#include <", "__VA_ARGS__", "x", "main",
        "std::vector<int>", "std::string", "<<", ">>", "?", ":", "~", "!", "%", "^", "|", "co_await", "requires",
        "static_assert", "_Generic", "__attribute__", "asm", "this", "nullptr", "true", "1.5f", "1ull", "u8\"\"",
    };
    private static final Pattern TOKEN = Pattern.compile("\\w+|\\s+|.", Pattern.DOTALL);

    private static List<String> programs(String dir, String ext) {
        var url = CFamilyFuzzTest.class.getResource("/dan200/computercraft/core/lang/" + dir);
        assertTrue(url != null, dir);
        var out = new ArrayList<String>();
        try (var stream = Files.list(Path.of(url.toURI()))) {
            for (var p : stream.filter(p -> p.toString().endsWith(ext)).sorted().toList()) {
                out.add(Files.readString(p, StandardCharsets.ISO_8859_1));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    private static List<String> tokens(String s) {
        var out = new ArrayList<String>();
        var m = TOKEN.matcher(s);
        while (m.find()) out.add(m.group());
        return out;
    }

    private static String mutate(String src, Random rng) {
        switch (rng.nextInt(7)) {
            case 0: {
                return src.substring(0, rng.nextInt(src.length() + 1));
            }
            case 1: {
                var t = tokens(src);
                for (var n = 1 + rng.nextInt(4); n > 0 && !t.isEmpty(); n--) t.remove(rng.nextInt(t.size()));
                return String.join("", t);
            }
            case 2: {
                var t = tokens(src);
                for (var n = 1 + rng.nextInt(4); n > 0; n--) t.add(rng.nextInt(t.size() + 1), " " + VOCAB[rng.nextInt(VOCAB.length)] + " ");
                return String.join("", t);
            }
            case 3: {
                var t = tokens(src);
                if (t.size() < 2) return src;
                for (var n = 1 + rng.nextInt(3); n > 0; n--) {
                    var a = rng.nextInt(t.size());
                    var b = rng.nextInt(t.size());
                    var x = t.get(a);
                    t.set(a, t.get(b));
                    t.set(b, x);
                }
                return String.join("", t);
            }
            case 4: {
                var sb = new StringBuilder();
                for (var n = rng.nextInt(300); n > 0; n--) sb.append((char) rng.nextInt(256));
                return sb.toString();
            }
            case 5: {
                var sb = new StringBuilder();
                for (var n = rng.nextInt(200); n > 0; n--) sb.append(VOCAB[rng.nextInt(VOCAB.length)]).append(rng.nextBoolean() ? " " : "");
                return sb.toString();
            }
            default: {
                if (src.isEmpty()) return src;
                var a = rng.nextInt(src.length());
                var b = Math.min(src.length(), a + rng.nextInt(200));
                var at = rng.nextInt(src.length());
                return src.substring(0, at) + src.substring(a, b) + src.substring(at);
            }
        }
    }

    private static void compileAndLoad(LanguageCompiler compiler, String source, String what) {
        dan200.computercraft.core.lang.CompileResult result;
        try {
            result = compiler.compile(source, "@/fuzz");
            compiler.check(source);
        } catch (RuntimeException | StackOverflowError e) {
            throw new AssertionError(compiler.id() + " compiler threw on " + what + ":\n" + source, e);
        }
        var lines = source.split("\n", -1).length + 1;
        for (var d : result.diagnostics()) {
            if (d.line() < 1 || d.line() > lines || d.column() < 1) {
                fail("Bad position " + d + " for " + what + ":\n" + source);
            }
        }
        var lua = result.lua();
        if (lua == null) return;
        var state = LuaState.builder().build();
        try {
            LoadState.load(state, new ByteArrayInputStream(lua.getBytes(StandardCharsets.ISO_8859_1)), "@fuzz", state.globals());
        } catch (Exception e) {
            fail("Output of " + what + " does not load: " + e + "\n" + source);
        }
    }

    private static void fuzz(String language, String dir, String ext, int count, long seed) {
        var compiler = Objects.requireNonNull(Languages.byId(language));
        var sources = programs(dir, ext);
        var rng = new Random(seed);
        for (var i = 0; i < count; i++) {
            var src = sources.get(rng.nextInt(sources.size()));
            compileAndLoad(compiler, mutate(src, rng), language + " mutation " + i);
        }
    }

    @Test
    public void cMutations() {
        fuzz("c", "c/programs", ".c", 400, 1);
    }

    @Test
    public void cppMutations() {
        fuzz("cpp", "cpp/programs", ".cpp", 150, 2);
    }

    @Test
    public void deepNesting() {
        var cases = new String[]{
            "int main(void) { return " + "(".repeat(20000) + "1" + ")".repeat(20000) + "; }",
            "int main(void) { " + "{".repeat(20000) + "}".repeat(20000) + " return 0; }",
            "int main(void) { int x = 0; return " + "x+".repeat(50000) + "1; }",
            "int main(void) { int x = 1; " + "if (x) ".repeat(20000) + "x++; return x; }",
            "#define A(x) x\nint main(void) { return " + "A(".repeat(5000) + "1" + ")".repeat(5000) + "; }",
            "int main(void) { int a[1] = " + "{".repeat(20000) + "0" + "}".repeat(20000) + "; return 0; }",
            "int x = " + "-".repeat(50000) + "1;",
            "int " + "*".repeat(50000) + "p;",
            "int f" + "(void)".repeat(20000) + ";",
            "#if " + "(".repeat(20000) + "1" + ")".repeat(20000) + "\n#endif\n",
            "#define F(x) F2(x)\n#define F2(x) x\n" + "F(".repeat(3000) + "1" + ")".repeat(3000),
        };
        for (var language : new String[]{ "c", "cpp" }) {
            var compiler = Objects.requireNonNull(Languages.byId(language));
            for (var i = 0; i < cases.length; i++) compileAndLoad(compiler, cases[i], language + " deep case " + i);
        }
        var cpp = Objects.requireNonNull(Languages.byId("cpp"));
        var more = new String[]{
            "template <int N> struct F { static const int v = F<N - 1>::v + 1; };\nint main() { return F<5000>::v; }",
            "template <int N> int f() { return f<N - 1>() + 1; }\nint main() { return f<5000>(); }",
            "template <class T> struct W { W<W<T>>* p; };\nint main() { W<int> w; return 0; }",
            "int main() { auto f = " + "[]{ return ".repeat(2000) + "1" + "; }()".repeat(2000) + "; return f; }",
            "namespace a { " + "namespace b { ".repeat(5000) + "}".repeat(5001),
            "struct A" + " { struct B".repeat(5000) + " {}" + "; }".repeat(5000) + ";",
        };
        for (var i = 0; i < more.length; i++) compileAndLoad(cpp, more[i], "c++ deep case " + i);
        var r = cpp.compile(more[1], "@/deep.cpp");
        assertNull(r.lua());
        assertEquals("recursive template instantiation exceeded maximum depth of 1024", r.diagnostics().get(0).message());
    }
}
