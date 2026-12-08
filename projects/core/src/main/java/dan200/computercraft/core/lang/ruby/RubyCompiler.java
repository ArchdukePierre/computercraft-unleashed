// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.LanguageCompiler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class RubyCompiler implements LanguageCompiler {
    static final String IRB_CHUNK = "=(irb";

    static final String IRB_LOCALS = "#\u0000irb:";

    @Override
    public String id() {
        return "ruby";
    }

    @Override
    public String name() {
        return "Ruby";
    }

    @Override
    public List<String> extensions() {
        return List.of("rb");
    }

    @Override
    public CompileResult compile(String source, String chunkName) {
        return run(source, chunkName, true);
    }

    @Override
    public List<Diagnostic> check(String source) {
        return run(source, "=check", false).diagnostics();
    }

    private static CompileResult run(String source, String chunkName, boolean generate) {
        boolean irb = chunkName.startsWith(IRB_CHUNK);
        var irbLocals = new ArrayList<String>();
        if (irb) {
            int marker = source.lastIndexOf(IRB_LOCALS);
            if (marker >= 0 && (marker == 0 || source.charAt(marker - 1) == '\n')) {
                int end = source.indexOf('\n', marker);
                var names = source.substring(marker + IRB_LOCALS.length(), end < 0 ? source.length() : end).trim();
                for (var name : names.split(" ", -1)) {
                    if (!name.isEmpty()) irbLocals.add(name);
                }
            }
        }

        Parser parser;
        try {
            parser = new Parser(source, irb, irbLocals);
        } catch (CompileError e) {
            var lines = Parser.lineStarts(source);
            return new CompileResult(null, List.of(diagnostic(e, lines)));
        } catch (RuntimeException | StackOverflowError e) {
            return CompileResult.failure(1, "The Ruby compiler ran into a problem of its own (" + e + "). Please report this.");
        }
        try {
            var program = parser.parseProgram();
            var diagnostics = new ArrayList<Diagnostic>();
            if (!irb) warnings(parser, diagnostics);
            String lua = null;
            if (generate) lua = new LuaGen(parser, source, chunkName, irb).generate(program);
            diagnostics.sort(Comparator.comparingInt(Diagnostic::line).thenComparingInt(Diagnostic::column));
            return new CompileResult(lua, diagnostics);
        } catch (CompileError e) {
            var lines = Parser.lineStarts(source);
            return new CompileResult(null, List.of(diagnostic(e, lines)));
        } catch (StackOverflowError e) {
            return CompileResult.failure(1, "too deeply nested");
        } catch (RuntimeException e) {
            return CompileResult.failure(1, "The Ruby compiler ran into a problem of its own (" + e + "). Please report this.");
        }
    }

    private static Diagnostic diagnostic(CompileError e, int[] lines) {
        var message = e.getMessage() == null ? "syntax error" : e.getMessage();
        if (e.start < 0) return Diagnostic.error(Math.max(1, e.line), 1, 2, message);
        int line = lineOf(lines, e.start);
        int column = e.start - lines[line - 1] + 1;
        int endLine = lineOf(lines, Math.max(e.start, e.end - 1));
        int endColumn = endLine == line ? column + Math.max(1, e.end - e.start) : column + 1;
        return new Diagnostic(line, column, line, endColumn, Diagnostic.Severity.ERROR, message);
    }

    private static int lineOf(int[] lines, int pos) {
        int lo = 0;
        int hi = lines.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (lines[mid] <= pos) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo + 1;
    }

    private static void warnings(Parser parser, List<Diagnostic> out) {
        var seen = new java.util.HashSet<LocalVar>();
        collectUnused(parser.allScopes(), seen, parser, out);
    }

    private static void collectUnused(List<Scope> scopes, java.util.Set<LocalVar> seen, Parser parser, List<Diagnostic> out) {
        for (var scope : scopes) {
            for (var local : scope.locals) {
                if (!seen.add(local)) continue;
                if (local.read || local.param || local.hidden || local.name.startsWith("_")) continue;
                if (local.start <= 0 && local.end <= 0) continue;
                int line = parser.lineOf(local.start);
                int column = parser.columnOf(local.start);
                out.add(Diagnostic.warning(line, column, column + local.name.length(), "assigned but unused variable - " + local.name));
            }
        }
    }
}
