// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.LanguageCompiler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class GoCompiler implements LanguageCompiler {
    @Override
    public String id() {
        return "go";
    }

    @Override
    public String name() {
        return "Go";
    }

    @Override
    public List<String> extensions() {
        return List.of("go");
    }

    @Override
    public CompileResult compile(String source, String chunkName) {
        return compile(source, chunkName, true);
    }

    @Override
    public List<Diagnostic> check(String source) {
        return compile(source, "=check", false).diagnostics();
    }

    private static String fileName(String chunkName) {
        if (chunkName.startsWith("@")) {
            var path = chunkName.substring(1);
            var base = path.substring(path.lastIndexOf('/') + 1);
            if (!base.isEmpty()) return "./" + base;
        }
        return "./main.go";
    }

    private CompileResult compile(String source, String chunkName, boolean generate) {
        var userFile = fileName(chunkName);
        var lines = new LineMap(source);
        var diagnostics = new ArrayList<Diagnostic>();
        Ast.File file;
        try {
            file = new Parser(source).file();
        } catch (Lexer.SyntaxFailure e) {
            diagnostics.add(lines.diagnostic(e.pos, e.end, String.valueOf(e.getMessage())));
            return new CompileResult(null, diagnostics);
        }

        var program = new Program();
        var pkg = new Obj.Pkg("main", "main", false);
        var checker = new Checker(program, pkg, source, userFile, false);
        program.checkers.put(pkg, checker);
        checker.checkFile(file);
        program.info.packages.add(pkg);
        if (pkg.scope.lookupLocal("main") == null && file.pkgName != null && file.pkgName.value.equals("main")) {
            checker.error(0, 1, "function main is undeclared in the main package");
        }

        var errs = new ArrayList<CheckBase.Err>();
        for (var e : program.errors) {
            if (e.file().equals(userFile)) {
                errs.add(e);
            } else {
                errs.add(new CheckBase.Err(0, 1, "internal error in " + e.file() + ": " + e.msg(), false, userFile));
            }
        }
        if (!program.failedImports.isEmpty()) errs.removeIf(e -> !program.failedImports.contains(e.pos()));
        errs.sort(Comparator.comparingInt(CheckBase.Err::pos));
        var seen = new java.util.HashSet<String>();
        for (var e : errs) {
            var key = lines.line(e.pos()) + ":" + e.msg();
            if (!seen.add(key)) continue;
            diagnostics.add(lines.diagnostic(e.pos(), e.end(), e.msg()));
        }
        if (!diagnostics.isEmpty() || !generate) return new CompileResult(null, diagnostics);
        var lua = new Gen(program, pkg, source, chunkName).generate();
        return new CompileResult(lua, diagnostics);
    }
}
