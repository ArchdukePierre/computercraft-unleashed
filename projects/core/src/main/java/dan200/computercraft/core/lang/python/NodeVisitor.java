// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import org.jspecify.annotations.Nullable;

import java.util.List;

abstract class NodeVisitor {
    abstract void visitNode(Node node);

    final void visitAll(List<? extends @Nullable Node> nodes) {
        for (var node : nodes) {
            if (node != null) visit(node);
        }
    }

    final void visitOpt(@Nullable Node node) {
        if (node != null) visit(node);
    }

    void visit(Node n) {
        visitNode(n);
        visitChildren(n);
    }

    final void visitChildren(Node n) {
        if (n instanceof Node.Module m) {
            visitAll(m.body);
        } else if (n instanceof Node.JoinedStr j) {
            visitAll(j.values);
        } else if (n instanceof Node.FormattedValue f) {
            visit(f.value);
            visitOpt(f.formatSpec);
        } else if (n instanceof Node.BinOp b) {
            visit(b.left);
            visit(b.right);
        } else if (n instanceof Node.UnaryOp u) {
            visit(u.operand);
        } else if (n instanceof Node.BoolOp b) {
            visitAll(b.values);
        } else if (n instanceof Node.Compare c) {
            visit(c.left);
            visitAll(c.comparators);
        } else if (n instanceof Node.IfExp i) {
            visit(i.test);
            visit(i.body);
            visit(i.orelse);
        } else if (n instanceof Node.Lambda l) {
            visitArguments(l.args);
            visit(l.body);
        } else if (n instanceof Node.NamedExpr ne) {
            visit(ne.target);
            visit(ne.value);
        } else if (n instanceof Node.Keyword k) {
            visit(k.value);
        } else if (n instanceof Node.Call c) {
            visit(c.func);
            visitAll(c.args);
            visitAll(c.keywords);
        } else if (n instanceof Node.Attribute a) {
            visit(a.value);
        } else if (n instanceof Node.Subscript s) {
            visit(s.value);
            visit(s.slice);
        } else if (n instanceof Node.Slice s) {
            visitOpt(s.lower);
            visitOpt(s.upper);
            visitOpt(s.step);
        } else if (n instanceof Node.Starred s) {
            visit(s.value);
        } else if (n instanceof Node.ListExpr l) {
            visitAll(l.elts);
        } else if (n instanceof Node.TupleExpr t) {
            visitAll(t.elts);
        } else if (n instanceof Node.SetExpr s) {
            visitAll(s.elts);
        } else if (n instanceof Node.DictExpr d) {
            visitAll(d.keys);
            visitAll(d.values);
        } else if (n instanceof Node.Comprehension c) {
            visit(c.target);
            visit(c.iter);
            visitAll(c.ifs);
        } else if (n instanceof Node.Comp c) {
            visit(c.elt);
            visitOpt(c.value);
            visitAll(c.generators);
        } else if (n instanceof Node.Await a) {
            visit(a.value);
        } else if (n instanceof Node.Yield y) {
            visitOpt(y.value);
        } else if (n instanceof Node.YieldFrom y) {
            visit(y.value);
        } else if (n instanceof Node.ExprStmt e) {
            visit(e.value);
        } else if (n instanceof Node.Assign a) {
            visitAll(a.targets);
            visit(a.value);
        } else if (n instanceof Node.AugAssign a) {
            visit(a.target);
            visit(a.value);
        } else if (n instanceof Node.AnnAssign a) {
            visit(a.target);
            visit(a.annotation);
            visitOpt(a.value);
        } else if (n instanceof Node.Delete d) {
            visitAll(d.targets);
        } else if (n instanceof Node.Return r) {
            visitOpt(r.value);
        } else if (n instanceof Node.Raise r) {
            visitOpt(r.exc);
            visitOpt(r.cause);
        } else if (n instanceof Node.If i) {
            visit(i.test);
            visitAll(i.body);
            visitAll(i.orelse);
        } else if (n instanceof Node.While w) {
            visit(w.test);
            visitAll(w.body);
            visitAll(w.orelse);
        } else if (n instanceof Node.For f) {
            visit(f.target);
            visit(f.iter);
            visitAll(f.body);
            visitAll(f.orelse);
        } else if (n instanceof Node.ExceptHandler h) {
            visitOpt(h.type);
            visitAll(h.body);
        } else if (n instanceof Node.Try t) {
            visitAll(t.body);
            visitAll(t.handlers);
            visitAll(t.orelse);
            visitAll(t.finalbody);
        } else if (n instanceof Node.WithItem w) {
            visit(w.contextExpr);
            visitOpt(w.optionalVars);
        } else if (n instanceof Node.With w) {
            visitAll(w.items);
            visitAll(w.body);
        } else if (n instanceof Node.Arg a) {
            visitOpt(a.annotation);
        } else if (n instanceof Node.Arguments a) {
            visitArguments(a);
        } else if (n instanceof Node.FunctionDef f) {
            visitAll(f.decorators);
            visitArguments(f.args);
            visitOpt(f.returns);
            visitAll(f.body);
        } else if (n instanceof Node.ClassDef c) {
            visitAll(c.decorators);
            visitAll(c.bases);
            visitAll(c.keywords);
            visitAll(c.body);
        } else if (n instanceof Node.Assert a) {
            visit(a.test);
            visitOpt(a.msg);
        } else if (n instanceof Node.Match m) {
            visit(m.subject);
            visitAll(m.cases);
        } else if (n instanceof Node.MatchCase c) {
            visit(c.pattern);
            visitOpt(c.guard);
            visitAll(c.body);
        } else if (n instanceof Node.MatchValue v) {
            visit(v.value);
        } else if (n instanceof Node.MatchSingleton v) {
            visit(v.value);
        } else if (n instanceof Node.MatchSequence s) {
            visitAll(s.patterns);
        } else if (n instanceof Node.MatchMapping m) {
            visitAll(m.keys);
            visitAll(m.patterns);
        } else if (n instanceof Node.MatchClass c) {
            visit(c.cls);
            visitAll(c.patterns);
            visitAll(c.kwdPatterns);
        } else if (n instanceof Node.MatchAs a) {
            visitOpt(a.pattern);
        } else if (n instanceof Node.MatchOr o) {
            visitAll(o.patterns);
        }
    }

    private void visitArguments(Node.Arguments a) {
        visitAll(a.defaults);
        visitAll(a.kwDefaults);
        visitAll(a.posonly);
        visitAll(a.args);
        visitOpt(a.vararg);
        visitAll(a.kwonly);
        visitOpt(a.kwarg);
    }
}
