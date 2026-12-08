// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.LanguageCompiler;
import dan200.computercraft.core.lang.managed.Diags;
import dan200.computercraft.core.lang.managed.Lexer;
import dan200.computercraft.core.lang.managed.Sym;
import dan200.computercraft.core.lang.managed.Type;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class JavaCompiler implements LanguageCompiler {
    @Override
    public String id() {
        return "java";
    }

    @Override
    public String name() {
        return "Java";
    }

    @Override
    public List<String> extensions() {
        return List.of("java");
    }

    @Override
    public CompileResult compile(String source, String chunkName) {
        return run(source, chunkName, true);
    }

    @Override
    public List<Diagnostic> check(String source) {
        return run(source, "=check", false).diagnostics();
    }

    private CompileResult run(String source, String chunkName, boolean generate) {
        var diags = new Diags();
        try {
            var lexer = new Lexer(source, false, diags);
            var toks = lexer.tokenize();
            if (diags.hasErrors()) return new CompileResult(null, diags.sorted());
            var unit = new JavaParser(toks, diags, false).parseUnit();
            if (unit == null || diags.hasErrors()) return new CompileResult(null, diags.sorted());
            JavaStmts.ALL_INFOS.get().clear();
            var attr = new JavaAttr(unit, diags);
            attr.run();
            checkCaptures(attr);
            spillLocals(JavaStmts.ALL_INFOS.get());
            JavaStmts.ALL_INFOS.remove();
            if (diags.hasErrors() || !generate) return new CompileResult(null, javacPhases(diags.sorted()));
            var main = findMain(attr);
            if (main == null) {
                var name = unit.types.isEmpty() ? "Main" : unit.types.get(0).name;
                diags.error(1, 1, 2, "can't find main(String[]) method in class: " + name);
                return new CompileResult(null, diags.sorted());
            }
            var lua = new JavaGen(attr, chunkName).generate(main.owner, main);
            return new CompileResult(lua, diags.sorted());
        } catch (StackOverflowError e) {
            diags.error(1, 1, 2, "this program is too deeply nested to compile");
            return new CompileResult(null, diags.sorted());
        }
    }

    private static List<Diagnostic> javacPhases(List<Diagnostic> all) {
        var attribution = false;
        for (var d : all) {
            if (d.isError() && !isFlowError(d.message())) attribution = true;
        }
        if (!attribution) return all;
        var out = new ArrayList<Diagnostic>();
        for (var d : all) {
            if (!d.isError() || !isFlowError(d.message())) out.add(d);
        }
        return out;
    }

    private static boolean isFlowError(String m) {
        return m.equals("missing return statement") || m.equals("unreachable statement")
            || m.contains(" might not have been initialized") || m.contains(" might already have been assigned")
            || m.contains(" might be assigned in loop") || m.startsWith("unreported exception ")
            || m.contains(" is never thrown in body of corresponding try statement") || m.contains(" has already been caught")
            || m.startsWith("local variables referenced from ") || m.startsWith("the switch expression does not cover")
            || m.startsWith("the switch statement does not cover") || m.equals("initializer must be able to complete normally")
            || m.contains(" not initialized in the default constructor");
    }

    private static final int SPILL_LIMIT = 120;

    private static void spillLocals(List<dan200.computercraft.core.lang.managed.Ast.FuncInfo> infos) {
        for (var info : infos) {
            if (info.locals.size() <= SPILL_LIMIT) continue;
            for (var local : info.locals) {
                if (local.isParam || local.loopControl || local.captured && local.inLoop) continue;
                local.spilled = true;
                local.lua = "__L[" + (++info.spilled) + "]";
            }
        }
    }

    private static void checkCaptures(JavaAttr attr) {
        for (var e : attr.exprs.captureSites.entrySet()) {
            var name = e.getKey();
            if (!(name.sym instanceof Sym.LocalSym local)) continue;
            var limit = local.isParam ? 0 : 1;
            if (local.assignments > limit && !local.isFinal) {
                attr.errorAt(name.line, name.col, name.col + name.name.length(), "local variables referenced from "
                    + (e.getValue().isLambda ? "a lambda expression" : "an inner class") + " must be final or effectively final");
            }
        }
    }

    private static Sym.@Nullable MethodSym findMain(JavaAttr attr) {
        for (var cd : attr.unit.types) {
            var c = cd.sym;
            if (c == null) continue;
            var m = mainOf(c);
            if (m != null) return m;
        }
        for (var c : attr.classes) {
            var m = mainOf(c);
            if (m != null) return m;
        }
        return null;
    }

    private static Sym.@Nullable MethodSym mainOf(Sym.ClassSym c) {
        for (var m : c.methodsNamed("main")) {
            if (!m.isStatic() || m.params.size() != 1) continue;
            if (m.params.get(0) instanceof Type.ArrayType at && at.elem instanceof Type.ClassType ct && ct.sym.fullName.equals("java.lang.String")) {
                return m;
            }
        }
        return null;
    }
}
