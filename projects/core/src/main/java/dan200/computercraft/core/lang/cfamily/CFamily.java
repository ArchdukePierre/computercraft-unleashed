// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.Languages;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

public final class CFamily {
    private CFamily() {
    }

    static String mainFileName(String chunkName, boolean cpp) {
        var name = chunkName;
        if (name.startsWith("@") || name.startsWith("=")) name = name.substring(1);
        while (name.startsWith("/")) name = name.substring(1);
        if (name.isEmpty() || name.equals("check") || name.equals("c") || name.equals("cpp")) name = cpp ? "main.cpp" : "main.c";
        return name;
    }

    public static CompileResult compile(String source, String chunkName, boolean cpp, boolean check) {
        var result = new AtomicReference<@Nullable CompileResult>();
        var failure = new AtomicReference<@Nullable Throwable>();
        var thread = new Thread(null, () -> {
            try {
                result.set(Languages.withBudget(() -> compileHere(source, chunkName, cpp, check)));
            } catch (StackOverflowError e) {
                result.set(new CompileResult(null, List.of(Diagnostic.error(1, 1, 2, "too deeply nested"))));
            } catch (RuntimeException | Error e) {
                failure.set(e);
            }
        }, cpp ? "C++ compiler" : "C compiler", STACK_SIZE);
        thread.setDaemon(true);
        thread.start();
        try {
            thread.join();
        } catch (InterruptedException e) {
            thread.interrupt();
            Thread.currentThread().interrupt();
            return CompileResult.failure(1, "The compiler was interrupted.");
        }
        var problem = failure.get();
        if (problem instanceof RuntimeException e) throw e;
        if (problem instanceof Error e) throw e;
        return Objects.requireNonNull(result.get());
    }

    private static final long STACK_SIZE = 256L << 20;

    private static CompileResult compileHere(String source, String chunkName, boolean cpp, boolean check) {
        var diags = new Diags();
        var mainFile = mainFileName(chunkName, cpp);
        try {
            var pp = new Preprocessor(diags, cpp, check, mainFile);
            var toks = pp.run(source);
            var parser = new Parser(toks, diags, cpp);
            var unit = parser.parseUnit();
            var system = new HashSet<Integer>();
            for (var i = 0; i < pp.fileNames.size(); i++) {
                if (pp.isSystemFile(i)) system.add(i);
            }
            var sema = new Sema(diags, cpp, system, pp.fileNames);
            sema.checkOnly = check;
            if (cpp) sema.cxx = new Cxx(sema);
            sema.run(unit);
            if (diags.hasErrors() || check) return new CompileResult(null, diags.sorted());
            var gen = new LuaGen(sema);
            if (cpp) gen.cxxGen = new CxxGen(gen);
            var lua = gen.generate(mainFile);
            if (diags.hasErrors()) return new CompileResult(null, diags.sorted());
            return new CompileResult(lua, diags.sorted());
        } catch (Diags.Fatal | Parser.SyntaxError e) {
            return new CompileResult(null, diags.sorted());
        }
    }

    public static List<Diagnostic> check(String source, boolean cpp) {
        return compile(source, cpp ? "=main.cpp" : "=main.c", cpp, true).diagnostics();
    }
}
