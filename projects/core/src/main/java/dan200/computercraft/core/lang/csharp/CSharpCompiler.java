// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.LanguageCompiler;
import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Diags;
import dan200.computercraft.core.lang.managed.Lexer;

import java.util.ArrayList;
import java.util.List;

public final class CSharpCompiler implements LanguageCompiler {
    @Override
    public String id() {
        return "csharp";
    }

    @Override
    public String name() {
        return "C#";
    }

    @Override
    public List<String> extensions() {
        return List.of("cs");
    }

    @Override
    public CompileResult compile(String source, String chunkName) {
        return run(source, chunkName, true);
    }

    @Override
    public List<Diagnostic> check(String source) {
        return run(source, "=check", false).diagnostics();
    }

    private static final int SPILL_LIMIT = 120;

    private CompileResult run(String source, String chunkName, boolean generate) {
        var diags = new Diags();
        CsStmts.ALL_INFOS.get().clear();
        try {
            var lexer = new Lexer(source, true, diags);
            var toks = lexer.tokenize();
            if (diags.hasErrors()) return new CompileResult(null, sorted(diags));
            var unit = new CsParser(toks, lexer, diags, false).parseUnit();
            if (unit == null || diags.hasErrors()) return new CompileResult(null, sorted(diags));
            var lib = CsLib.get();
            var attr = new CsAttr(unit, diags, lib);
            attr.declare();
            attr.check();
            spillLocals(CsStmts.ALL_INFOS.get());
            if (diags.hasErrors() || !generate) return new CompileResult(null, sorted(diags));
            if (attr.mainMethod == null) {
                diags.error(1, 1, 2, "error CS5001: Program does not contain a static 'Main' method suitable for an entry point");
                return new CompileResult(null, sorted(diags));
            }
            var lua = new CsGen(attr, chunkName).generate();
            return new CompileResult(lua, sorted(diags));
        } catch (StackOverflowError e) {
            diags.error(1, 1, 2, "error CS8078: An expression is too long or complex to compile");
            return new CompileResult(null, sorted(diags));
        } finally {
            CsStmts.ALL_INFOS.remove();
        }
    }

    private static void spillLocals(List<Ast.FuncInfo> infos) {
        for (var info : infos) {
            if (info.locals.size() <= SPILL_LIMIT) continue;
            for (var local : info.locals) {
                if (local.isParam || local.loopControl || local.captured && local.inLoop || local.function != null) continue;
                local.spilled = true;
                local.lua = "__L[" + (++info.spilled) + "]";
            }
        }
    }

    private static List<Diagnostic> sorted(Diags diags) {
        var out = new ArrayList<Diagnostic>(diags.sorted());
        return out;
    }
}
