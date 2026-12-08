// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Diags;
import dan200.computercraft.core.lang.managed.Lexer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class CsLib {
    private CsLib() {
    }

    private static volatile @Nullable CsAttr instance;
    static final List<String> problems = new ArrayList<>();

    static final String TUPLES = tuples();

    private static String tuples() {
        var sb = new StringBuilder("namespace System {\n");
        for (var n = 2; n <= 7; n++) {
            var tps = new StringBuilder();
            var params = new StringBuilder();
            var args = new StringBuilder();
            for (var i = 1; i <= n; i++) {
                if (i > 1) {
                    tps.append(", ");
                    params.append(", ");
                    args.append(", ");
                }
                tps.append("T").append(i);
                params.append("T").append(i).append(" item").append(i);
                args.append("$").append(i);
            }
            sb.append("    [R(\"CS.ValueTuple\")]\n");
            sb.append("    public struct ValueTuple<").append(tps).append("> : IComparable {\n");
            sb.append("        [L(\"CS.tuple(").append(args).append(")\")] public ValueTuple(").append(params).append(");\n");
            for (var i = 1; i <= n; i++) {
                sb.append("        [L(\"$0[").append(i).append("]\")] public T").append(i).append(" Item").append(i).append(";\n");
            }
            sb.append("        [L(\"CS.ValueTuple.ToString($0)\")] public override string ToString();\n");
            sb.append("        [L(\"CS.ValueTuple.Equals($0, $1)\")] public override bool Equals(object other);\n");
            sb.append("        [L(\"CS.ValueTuple.GetHashCode($0)\")] public override int GetHashCode();\n");
            sb.append("        [L(\"CS.ValueTuple.CompareTo($0, $1)\")] public int CompareTo(object other);\n");
            sb.append("    }\n");
        }
        sb.append("}\n");
        return sb.toString();
    }

    static CsAttr get() {
        var lib = instance;
        if (lib != null) return lib;
        synchronized (CsLib.class) {
            lib = instance;
            if (lib != null) return lib;
            var diags = new Diags();
            var merged = new Ast.CompilationUnit();
            for (var src : List.of(CsStubs.SYSTEM, TUPLES, CsStubsCollections.SOURCE, CsStubsMisc.SOURCE, CsStubsMisc.CC)) {
                var lexer = new Lexer(src, true, diags);
                var toks = lexer.tokenize();
                var unit = new CsParser(toks, lexer, diags, true).parseUnit();
                if (unit == null) continue;
                merged.types.addAll(unit.types);
                merged.namespaces.addAll(unit.namespaces);
            }
            lib = new CsAttr(merged, diags, null);
            lib.declare();
            for (var d : diags.sorted()) problems.add(d.line() + ":" + d.column() + ": " + d.message());
            instance = lib;
            return lib;
        }
    }
}
