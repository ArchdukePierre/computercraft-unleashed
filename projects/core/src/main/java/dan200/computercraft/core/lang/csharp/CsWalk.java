// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Ast.Expr;
import dan200.computercraft.core.lang.managed.Ast.Stmt;

import java.util.List;

class CsWalk {
    boolean stmt(Stmt s) {
        return true;
    }

    boolean expr(Expr e) {
        return true;
    }

    final void stmts(List<Stmt> list) {
        for (var s : list) visit(s);
    }

    final void visit(Stmt s) {
        if (stmt(s)) childrenOf(s);
    }

    final void childrenOf(Stmt s) {
        if (s instanceof Ast.Block b) {
            stmts(b.stmts);
        } else if (s instanceof Ast.LocalVar lv) {
            for (var d : lv.decls) {
                if (d.init != null) visit(d.init);
            }
        } else if (s instanceof Ast.Deconstruct d) {
            visit(d.init);
        } else if (s instanceof Ast.LocalFunc lf) {
            if (lf.decl.body != null) visit(lf.decl.body);
            if (lf.decl.exprBody != null) visit(lf.decl.exprBody);
        } else if (s instanceof Ast.ExprStmt es) {
            visit(es.expr);
        } else if (s instanceof Ast.If i) {
            visit(i.cond);
            visit(i.then);
            if (i.els != null) visit(i.els);
        } else if (s instanceof Ast.While w) {
            visit(w.cond);
            visit(w.body);
        } else if (s instanceof Ast.DoWhile dw) {
            visit(dw.body);
            visit(dw.cond);
        } else if (s instanceof Ast.For f) {
            stmts(f.init);
            if (f.cond != null) visit(f.cond);
            for (var u : f.update) visit(u);
            visit(f.body);
        } else if (s instanceof Ast.ForEach fe) {
            visit(fe.iterable);
            visit(fe.body);
        } else if (s instanceof Ast.Return r) {
            if (r.value != null) visit(r.value);
        } else if (s instanceof Ast.Throw t) {
            if (t.value != null) visit(t.value);
        } else if (s instanceof Ast.Try t) {
            stmts(t.resources);
            visit(t.body);
            for (var c : t.catches) {
                if (c.when != null) visit(c.when);
                visit(c.body);
            }
            if (t.fin != null) visit(t.fin);
        } else if (s instanceof Ast.Switch sw) {
            visit(sw.selector);
            for (var c : sw.cases) {
                if (c.guard != null) visit(c.guard);
                stmts(c.body);
            }
        } else if (s instanceof Ast.Labeled l) {
            visit(l.body);
        } else if (s instanceof Ast.YieldReturn yr) {
            if (yr.value != null) visit(yr.value);
        } else if (s instanceof Ast.Sync sy) {
            visit(sy.lock);
            visit(sy.body);
        } else if (s instanceof Ast.Using u) {
            if (u.decl != null) visit(u.decl);
            if (u.expr != null) visit(u.expr);
            visit(u.body);
        } else if (s instanceof Ast.CheckedStmt cs) {
            visit(cs.body);
        } else if (s instanceof Ast.Goto g) {
            if (g.caseValue != null) visit(g.caseValue);
        }
    }

    final void visit(Expr e) {
        if (!expr(e)) return;
        if (e instanceof Ast.Select s) {
            visit(s.target);
        } else if (e instanceof Ast.Call c) {
            if (c.target != null) visit(c.target);
            for (var a : c.args) visit(a.expr);
        } else if (e instanceof Ast.Invoke iv) {
            visit(iv.callee);
            for (var a : iv.args) visit(a.expr);
        } else if (e instanceof Ast.New n) {
            for (var a : n.args) visit(a.expr);
            if (n.init != null) visit(n.init);
        } else if (e instanceof Ast.ObjInit oi) {
            for (var item : oi.items) {
                if (item instanceof Ast.MemberInit mi) {
                    visit(mi.value);
                } else if (item instanceof Ast.ElemInit ei) {
                    for (var x : ei.args) visit(x);
                } else if (item instanceof Ast.IndexInit ii) {
                    for (var x : ii.index) visit(x);
                    visit(ii.value);
                }
            }
        } else if (e instanceof Ast.NewArray na) {
            for (var d : na.dims) visit(d);
            if (na.init != null) visit(na.init);
        } else if (e instanceof Ast.ArrayInit ai) {
            for (var x : ai.elems) visit(x);
        } else if (e instanceof Ast.CollectionExpr ce) {
            for (var x : ce.elems) visit(x);
        } else if (e instanceof Ast.Index ix) {
            visit(ix.target);
            for (var x : ix.args) visit(x);
        } else if (e instanceof Ast.Unary u) {
            visit(u.operand);
        } else if (e instanceof Ast.IncDec id) {
            visit(id.target);
        } else if (e instanceof Ast.Binary b) {
            visit(b.left);
            visit(b.right);
        } else if (e instanceof Ast.Assign as) {
            visit(as.targetExpr);
            visit(as.value);
        } else if (e instanceof Ast.Cond c) {
            visit(c.cond);
            visit(c.a);
            visit(c.b);
        } else if (e instanceof Ast.Cast c) {
            visit(c.expr);
        } else if (e instanceof Ast.As as) {
            visit(as.expr);
        } else if (e instanceof Ast.IsPattern ip) {
            visit(ip.expr);
        } else if (e instanceof Ast.Lambda l) {
            if (l.exprBody != null) visit(l.exprBody);
            if (l.blockBody != null) visit(l.blockBody);
        } else if (e instanceof Ast.SwitchExpr se) {
            visit(se.selector);
            for (var c : se.cases) {
                if (c.guard != null) visit(c.guard);
                if (c.arrow instanceof Expr ae) visit(ae);
            }
        } else if (e instanceof Ast.Interp in) {
            for (var p : in.parts) {
                if (p instanceof Ast.InterpHole h) {
                    visit(h.expr);
                    if (h.alignment != null) visit(h.alignment);
                }
            }
        } else if (e instanceof Ast.Tuple t) {
            for (var x : t.elems) visit(x);
        } else if (e instanceof Ast.Await aw) {
            visit(aw.expr);
        } else if (e instanceof Ast.ThrowExpr te) {
            visit(te.expr);
        } else if (e instanceof Ast.With w) {
            visit(w.expr);
            visit(w.init);
        } else if (e instanceof Ast.Range r) {
            if (r.from != null) visit(r.from);
            if (r.to != null) visit(r.to);
        } else if (e instanceof Ast.CheckedExpr ce) {
            visit(ce.expr);
        } else if (e instanceof Ast.AnonObj ao) {
            for (var v : ao.values) visit(v);
        }
    }
}
