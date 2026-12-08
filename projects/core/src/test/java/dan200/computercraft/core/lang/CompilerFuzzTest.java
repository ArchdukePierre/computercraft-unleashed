// SPDX-FileCopyrightText: 2026 Archduke
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.fail;

class CompilerFuzzTest {
    private static final int COUNT = Integer.getInteger("cctest.fuzz.count", 150);
    private static final long SEED = Long.getLong("cctest.fuzz.seed", 20261208L);
    private static final long LIMIT_MS = 6000;
    private static final long GRACE_MS = 3000;
    private static final Path SAVED = Path.of("build", "fuzz");
    private static final long OVER_BUDGET = Languages.MAX_ALLOCATION + 256L * 1024 * 1024;

    private static final String[] SNIPPETS = {
        "(", ")", "{", "}", "[", "]", "<", ">", ",", ";", ":", "\"", "'", "\n", "\t", "if ", "for ", "while ", "fn ",
        "def ", "class ", "template ", "*", "&", "..", "=>", "->", "\\", "`", "@", "$", "#", "0x", "1e999", "::", "?",
        "#define X X X\n", "/*", "*/", "//", "\"\"\"", "#include <", "impl<T> ", "func ", "struct ", "<T>", "...",
        "lambda ", "yield ", "async ", "await ", "match ", "case ", "switch ", "goto ", "new ", "operator", "~", "^",
    };

    record Run(@Nullable CompileResult result, long millis, long allocated, boolean stopped, boolean stuck,
               @Nullable Throwable error, String where) {
        boolean crashed() {
            return result != null && result.diagnostics().stream().anyMatch(d -> d.message().contains("ran into a problem of its own"));
        }
    }

    static Stream<LanguageCompiler> languages() {
        return Languages.all().stream();
    }

    static Run run(LanguageCompiler language, String source) {
        var result = new AtomicReference<@Nullable CompileResult>();
        var error = new AtomicReference<@Nullable Throwable>();
        var allocated = new AtomicLong();
        var thread = new Thread(null, () -> {
            var before = allocatedBytes();
            try {
                result.set(Languages.compile(language, source, "=fuzz"));
            } catch (Throwable e) {
                error.set(e);
            } finally {
                allocated.set(allocatedBytes() - before);
            }
        }, "Compiler fuzz", 64L * 1024 * 1024);
        thread.setDaemon(true);
        var start = System.nanoTime();
        thread.start();
        var stopped = false;
        try {
            thread.join(LIMIT_MS);
            if (thread.isAlive()) {
                stopped = true;
                thread.interrupt();
                thread.join(GRACE_MS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        var millis = (System.nanoTime() - start) / 1_000_000;
        var where = new StringBuilder();
        if (thread.isAlive()) {
            var frames = thread.getStackTrace();
            for (var i = 0; i < Math.min(14, frames.length); i++) where.append("\n        at ").append(frames[i]);
        }
        return new Run(result.get(), millis, allocated.get(), stopped, thread.isAlive(), error.get(), where.toString());
    }

    private static long allocatedBytes() {
        return ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean
            ? bean.getCurrentThreadAllocatedBytes() : 0;
    }

    private static List<String> corpus(LanguageCompiler language) {
        var dir = switch (language.id()) {
            case "go" -> "golang";
            default -> language.id();
        };
        var url = CompilerFuzzTest.class.getResource("/dan200/computercraft/core/lang/" + dir);
        var out = new ArrayList<String>();
        if (url == null) return out;
        try (var files = Files.walk(Path.of(url.toURI()))) {
            for (var file : files.filter(Files::isRegularFile).sorted().toList()) {
                var name = file.getFileName().toString();
                var dot = name.lastIndexOf('.');
                var ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
                if (language.extensions().contains(ext) || (language.id().equals("ruby") && ext.equals("txt"))) {
                    out.add(Files.readString(file, StandardCharsets.ISO_8859_1));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    static String mangle(String source, Random random) {
        var s = new StringBuilder(source);
        var ops = 1 + random.nextInt(4);
        for (var i = 0; i < ops && s.length() > 0; i++) {
            var at = random.nextInt(s.length());
            switch (random.nextInt(6)) {
                case 0 -> s.delete(at, Math.min(s.length(), at + 1 + random.nextInt(40)));
                case 1 -> {
                    var end = Math.min(s.length(), at + 1 + random.nextInt(80));
                    s.insert(end, s.substring(at, end));
                }
                case 2 -> s.insert(at, SNIPPETS[random.nextInt(SNIPPETS.length)]);
                case 3 -> s.setLength(at);
                case 4 -> s.insert(at, (char) random.nextInt(256));
                default -> {
                    var other = random.nextInt(s.length());
                    var a = Math.min(at, other);
                    var b = Math.max(at, other);
                    var piece = s.substring(a, Math.min(s.length(), a + 1 + random.nextInt(30)));
                    s.insert(b, piece);
                }
            }
        }
        return s.toString();
    }

    static List<String> bombs(LanguageCompiler language) {
        var out = new ArrayList<String>();
        out.add("(".repeat(60_000) + "1" + ")".repeat(60_000));
        out.add("[".repeat(60_000));
        out.add("{".repeat(60_000));
        out.add("a + ".repeat(200_000) + "a");
        out.add("x = 1\n".repeat(120_000));
        out.add("\"" + "\\".repeat(500_000));
        switch (language.id()) {
            case "c", "cpp" -> {
                var macro = new StringBuilder("#define A0 x\n");
                for (var i = 1; i <= 40; i++) macro.append("#define A").append(i).append(" A").append(i - 1).append(" A").append(i - 1).append('\n');
                out.add(macro + "int main(void) { A40; return 0; }\n");
                out.add("#define F(x) F(x) F(x)\nint main(void) { F(1); return 0; }\n");
                out.add("#include __FILE__\nint main(void) { return 0; }\n");
                if (language.id().equals("cpp")) {
                    out.add("template<int N> struct F { static constexpr int v = F<N - 1>::v + F<N - 2>::v; };\n"
                        + "template<> struct F<1> { static constexpr int v = 1; };\n"
                        + "template<> struct F<0> { static constexpr int v = 0; };\n"
                        + "int main() { return F<80>::v; }\n");
                    out.add("template<int N> struct G { static constexpr int v = G<N + 1>::v; };\nint main() { return G<0>::v; }\n");
                    out.add("template<class T> void f(T x) { f(&x); }\nint main() { f(1); }\n");
                }
            }
            case "rust" -> {
                out.add("fn f<T: Clone>(x: T) { f((x.clone(), x)); }\nfn main() { f(1); }\n");
                out.add("struct S<T>(T);\nfn g<T>(x: T) { g(S(x)); }\nfn main() { g(0u8); }\n");
                out.add("macro_rules! m { () => { m!(); m!(); } }\nfn main() { m!(); }\n");
            }
            case "go" -> {
                out.add("package main\nfunc f[T any](x T) { f[[]T](nil) }\nfunc main() { f[int](1) }\n");
                out.add("package main\ntype L[T any] struct { next *L[L[T]] }\nfunc main() { var x L[int]; _ = x }\n");
            }
            case "csharp" -> out.add("class C<T> { public void M() { new C<C<T>>().M(); } }\nclass P { static void Main() { new C<int>().M(); } }\n");
            case "java" -> out.add("class Main { static <T> void f(T x) { f(java.util.List.of(x)); } public static void main(String[] a) { f(1); } }\n");
            case "python" -> out.add("x = " + "[".repeat(40_000) + "]".repeat(40_000) + "\n");
            case "ruby" -> out.add("x = " + "[".repeat(40_000) + "]".repeat(40_000) + "\n");
            default -> {
            }
        }
        return out;
    }

    private static void save(LanguageCompiler language, String kind, int index, String source) {
        try {
            Files.createDirectories(SAVED);
            Files.writeString(SAVED.resolve(language.id() + "-" + kind + "-" + index + ".txt"), source, StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String describe(Run run) {
        if (run.stuck()) return "still running " + GRACE_MS + " ms after it was told to stop" + run.where();
        if (run.error() != null) return "threw " + run.error();
        var result = run.result();
        if (run.crashed() && result != null) return "crashed: " + result.diagnostics().get(0).message();
        return "took " + run.millis() + " ms, allocated " + run.allocated() / (1024 * 1024) + " MiB";
    }

    @ParameterizedTest
    @MethodSource("languages")
    void survivesMangledPrograms(LanguageCompiler language) {
        var programs = corpus(language);
        if (programs.isEmpty()) programs = List.of("x = 1\n");
        var random = new Random(SEED ^ language.id().hashCode());
        var problems = new ArrayList<String>();
        var worst = 0L;
        for (var i = 0; i < COUNT; i++) {
            var source = mangle(programs.get(random.nextInt(programs.size())), random);
            var run = run(language, source);
            worst = Math.max(worst, run.allocated());
            if (run.stuck() || run.error() != null || run.crashed() || run.stopped()) {
                save(language, "mangled", i, source);
                problems.add("#" + i + " " + describe(run));
            }
        }
        System.out.printf("%s: %d mangled programs, at most %d MiB allocated, %d problems%n",
            language.name(), COUNT, worst / (1024 * 1024), problems.size());
        if (!problems.isEmpty()) fail(language.name() + ": " + String.join("; ", problems));
    }

    @ParameterizedTest
    @MethodSource("languages")
    void stopsHostilePrograms(LanguageCompiler language) {
        var problems = new ArrayList<String>();
        var bombs = bombs(language);
        for (var i = 0; i < bombs.size(); i++) {
            var run = run(language, bombs.get(i));
            System.out.printf("%s bomb %d: %s%n", language.name(), i, describe(run));
            if (run.stuck() || run.error() != null || run.crashed() || run.allocated() > OVER_BUDGET) {
                save(language, "bomb", i, bombs.get(i));
                problems.add("bomb " + i + " " + describe(run));
            }
        }
        if (!problems.isEmpty()) fail(language.name() + ": " + String.join("; ", problems));
    }
}
