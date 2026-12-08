// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.LanguageCompiler;

import java.util.List;

public final class PythonCompiler implements LanguageCompiler {
    @Override
    public String id() {
        return "python";
    }

    @Override
    public String name() {
        return "Python";
    }

    @Override
    public List<String> extensions() {
        return List.of("py");
    }

    @Override
    public CompileResult compile(String source, String chunkName) {
        var mode = "exec";
        var name = chunkName;
        var bar = chunkName.lastIndexOf('|');
        if (bar >= 0) {
            var suffix = chunkName.substring(bar + 1);
            if (suffix.equals("eval") || suffix.equals("single") || suffix.equals("exec")) {
                mode = suffix;
                name = chunkName.substring(0, bar);
            }
        }
        try {
            var module = Parser.parse(source);
            if (mode.equals("eval") && !(module.body.size() == 1 && module.body.get(0) instanceof Node.ExprStmt)) {
                var first = module.body.isEmpty() ? null : module.body.get(0);
                return new CompileResult(null, List.of(Diagnostic.error(first == null ? 1 : first.line, first == null ? 1 : first.col,
                    first == null ? 2 : first.col + 1, "SyntaxError: invalid syntax")));
            }
            Symtable.build(module, mode.equals("single"));
            var lua = new CodeGen(name, mode).compile(module);
            return new CompileResult(lua, List.of());
        } catch (PySyntaxError e) {
            return new CompileResult(null, List.of(diagnostic(e, source)));
        } catch (StackOverflowError e) {
            return new CompileResult(null, List.of(Diagnostic.error(1, 1, 2, "SyntaxError: too deeply nested")));
        }
    }

    private static Diagnostic diagnostic(PySyntaxError e, String source) {
        var line = Math.max(1, e.line);
        var col = Math.max(1, e.col);
        var endLine = Math.max(line, e.endLine);
        var endCol = endLine == line ? Math.max(col + 1, e.endCol) : Math.max(1, e.endCol);
        return new Diagnostic(line, col, endLine, endCol, Diagnostic.Severity.ERROR, e.type + ": " + e.getMessage());
    }
}
