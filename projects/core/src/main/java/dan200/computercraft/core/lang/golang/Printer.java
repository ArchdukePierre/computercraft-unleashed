// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.golang.Ast.*;
import org.jspecify.annotations.Nullable;

import java.util.List;

final class Printer {
    static final String ELLIPSIS = "\342\200\246";

    private final StringBuilder out = new StringBuilder();
    private int depth;

    private Printer() {
    }

    static String expr(Node e) {
        var p = new Printer();
        p.print(e);
        return p.out.toString();
    }

    static String exprList(List<Expr> list) {
        var p = new Printer();
        p.list(list);
        return p.out.toString();
    }

    static String emphasize(List<Expr> list) {
        var s = exprList(list);
        if (list.size() == 1 && list.get(0) instanceof Operation op && op.y != null) return "(" + s + ")";
        return s;
    }

    static String stmt(Stmt s) {
        var p = new Printer();
        p.printStmt(s);
        return p.out.toString();
    }

    private void list(List<? extends Node> list) {
        for (var i = 0; i < list.size(); i++) {
            if (i > 0) out.append(", ");
            print(list.get(i));
        }
    }

    private void printStmt(Stmt s) {
        if (s instanceof AssignStmt a) {
            list(a.lhs);
            if (a.incDec) {
                out.append(a.op == Op.ADD ? "++" : "--");
            } else {
                var op = a.op;
                out.append(' ').append(op == null ? "=" : op == Op.DEF ? ":=" : op.text + "=").append(' ');
                list(a.rhs);
            }
        } else if (s instanceof ExprStmt e) {
            print(e.x);
        } else if (s instanceof SendStmt send) {
            print(send.chan);
            out.append(" <- ");
            print(send.value);
        } else if (s instanceof RangeClause r) {
            if (!r.lhs.isEmpty()) {
                list(r.lhs);
                out.append(r.def ? " := " : " = ");
            }
            out.append("range ");
            print(r.x);
        } else {
            out.append("statement");
        }
    }

    private void print(@Nullable Node n) {
        if (n == null) return;
        if (++depth > 100) {
            out.append(ELLIPSIS);
            depth--;
            return;
        }
        try {
            printNode(n);
        } finally {
            depth--;
        }
    }

    private void printNode(Node n) {
        if (n instanceof BadExpr) {
            out.append("<bad expr>");
        } else if (n instanceof Name name) {
            out.append(name.value);
        } else if (n instanceof BasicLit lit) {
            out.append(lit.value);
        } else if (n instanceof FuncLit lit) {
            print(lit.type);
            out.append(" {");
            if (!lit.body.list.isEmpty()) out.append(ELLIPSIS);
            out.append('}');
        } else if (n instanceof CompositeLit lit) {
            print(lit.type);
            out.append('{');
            if (!lit.elems.isEmpty()) out.append(ELLIPSIS);
            out.append('}');
        } else if (n instanceof ParenExpr p) {
            out.append('(');
            print(p.x);
            out.append(')');
        } else if (n instanceof SelectorExpr sel) {
            print(sel.x);
            out.append('.');
            print(sel.sel);
        } else if (n instanceof IndexExpr ix) {
            print(ix.x);
            out.append('[');
            list(ix.index);
            out.append(']');
        } else if (n instanceof SliceExpr s) {
            print(s.x);
            out.append('[');
            print(s.lo);
            out.append(':');
            print(s.hi);
            if (s.max != null) {
                out.append(':');
                print(s.max);
            }
            out.append(']');
        } else if (n instanceof AssertExpr as) {
            print(as.x);
            out.append(".(");
            print(as.type);
            out.append(')');
        } else if (n instanceof TypeSwitchGuard g) {
            if (g.lhs != null) {
                print(g.lhs);
                out.append(" := ");
            }
            print(g.x);
            out.append(".(type)");
        } else if (n instanceof CallExpr call) {
            print(call.fun);
            out.append('(');
            list(call.args);
            if (call.hasDots) out.append("...");
            out.append(')');
        } else if (n instanceof Operation op) {
            if (op.y == null) {
                out.append(op.op == Op.RECV ? "<-" : op.op.text);
                print(op.x);
            } else {
                print(op.x);
                out.append(' ').append(op.op.text).append(' ');
                print(op.y);
            }
        } else if (n instanceof KeyValueExpr kv) {
            print(kv.key);
            out.append(": ");
            print(kv.value);
        } else if (n instanceof ListExpr l) {
            list(l.list);
        } else if (n instanceof ArrayType at) {
            out.append('[');
            if (at.len instanceof DotsType || at.len == null) {
                out.append("...");
            } else {
                print(at.len);
            }
            out.append(']');
            print(at.elem);
        } else if (n instanceof SliceType st) {
            out.append("[]");
            print(st.elem);
        } else if (n instanceof DotsType dt) {
            out.append("...");
            print(dt.elem);
        } else if (n instanceof StructType st) {
            out.append("struct{");
            fields(st.fields, "; ");
            out.append('}');
        } else if (n instanceof FuncType ft) {
            out.append("func");
            signature(ft);
        } else if (n instanceof InterfaceType it) {
            out.append("interface{");
            for (var i = 0; i < it.methods.size(); i++) {
                if (i > 0) out.append("; ");
                var m = it.methods.get(i);
                if (m.name != null) {
                    out.append(m.name.value);
                    if (m.type instanceof FuncType ft) signature(ft);
                } else {
                    print(m.type);
                }
            }
            out.append('}');
        } else if (n instanceof MapType mt) {
            out.append("map[");
            print(mt.key);
            out.append(']');
            print(mt.value);
        } else if (n instanceof ChanType ct) {
            if (ct.dir == Ast.CHAN_RECV) out.append("<-");
            out.append("chan");
            if (ct.dir == Ast.CHAN_SEND) out.append("<-");
            out.append(' ');
            if (ct.dir == Ast.CHAN_BOTH && ct.elem instanceof ChanType inner && inner.dir == Ast.CHAN_RECV) {
                out.append('(');
                print(ct.elem);
                out.append(')');
            } else {
                print(ct.elem);
            }
        } else {
            out.append("?");
        }
    }

    private void signature(FuncType ft) {
        out.append('(');
        fields(ft.params, ", ");
        out.append(')');
        if (ft.results.isEmpty()) return;
        out.append(' ');
        if (ft.results.size() == 1 && ft.results.get(0).name == null) {
            print(ft.results.get(0).type);
        } else {
            out.append('(');
            fields(ft.results, ", ");
            out.append(')');
        }
    }

    private void fields(List<Field> fields, String sep) {
        for (var i = 0; i < fields.size(); i++) {
            var f = fields.get(i);
            if (i > 0) out.append(sep);
            if (f.name != null) {
                out.append(f.name.value);
                if (i + 1 < fields.size() && fields.get(i + 1).type == f.type && fields.get(i + 1).name != null) {
                    continue;
                }
                out.append(' ');
            }
            print(f.type);
        }
    }
}
