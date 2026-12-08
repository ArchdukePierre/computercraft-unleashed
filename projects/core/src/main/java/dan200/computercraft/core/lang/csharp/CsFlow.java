// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Ast.Expr;
import dan200.computercraft.core.lang.managed.Ast.Stmt;
import dan200.computercraft.core.lang.managed.Sym.LocalSym;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class CsFlow {
    private final CsAttr a;
    private final Map<LocalSym, Integer> index = new IdentityHashMap<>();
    private final Set<LocalSym> reported = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<@Nullable State> breaks = new ArrayList<>();
    private final List<Integer> breakMarks = new ArrayList<>();

    CsFlow(CsAttr a) {
        this.a = a;
    }

    static final class State {
        final java.util.BitSet bits;

        State(java.util.BitSet bits) {
            this.bits = bits;
        }

        State copy() {
            return new State((java.util.BitSet) bits.clone());
        }
    }

    private static @Nullable State copy(@Nullable State s) {
        return s == null ? null : s.copy();
    }

    private static @Nullable State meet(@Nullable State x, @Nullable State y) {
        if (x == null) return copy(y);
        if (y == null) return x.copy();
        var b = (java.util.BitSet) x.bits.clone();
        b.and(y.bits);
        return new State(b);
    }

    private int idx(LocalSym l) {
        return index.computeIfAbsent(l, k -> index.size());
    }

    private static void assign(@Nullable State s, LocalSym l, CsFlow f) {
        if (s != null) s.bits.set(f.idx(l));
    }

    private boolean assigned(@Nullable State s, LocalSym l) {
        return s == null || s.bits.get(idx(l));
    }

    void run(List<CsStmts.Fn> functions) {
        for (var c : a.classes) {
            var cd = c.decl;
            if (cd == null) continue;
            for (var m : cd.members) {
                if (m instanceof Ast.MethodDecl md) {
                    methodAt = md;
                    method(md.params, md.body, md.exprBody);
                    methodAt = null;
                } else if (m instanceof Ast.PropertyDecl pd) {
                    if (pd.exprBody != null) expr(pd.exprBody, fresh());
                    for (var acc : new Ast.Accessor[]{pd.getter, pd.setter}) {
                        if (acc == null) continue;
                        if (acc.body != null) block(acc.body.stmts, fresh());
                        if (acc.exprBody != null) expr(acc.exprBody, fresh());
                    }
                }
            }
        }
        if (!a.unit.topLevel.isEmpty()) block(a.unit.topLevel, fresh());
    }

    private State fresh() {
        return new State(new java.util.BitSet());
    }

    private void method(List<Ast.Param> params, Ast.@Nullable Block body, @Nullable Expr exprBody) {
        var s = fresh();
        var outs = new ArrayList<LocalSym>();
        for (var p : params) {
            if (p.sym == null) continue;
            if (p.refKind == 2) outs.add(p.sym);
            else assign(s, p.sym, this);
        }
        outParams = outs;
        if (exprBody != null) {
            expr(exprBody, s);
            checkOuts(s, exprBody);
        }
        if (body != null) {
            var end = block(body.stmts, s);
            if (end != null) {
                var md = methodAt;
                if (md != null) {
                    var name = new Ast.Name(md.name);
                    name.line = md.pline > 0 ? md.pline : md.line;
                    name.col = md.pline > 0 ? md.pcol : md.col;
                    name.endLine = name.line;
                    name.endCol = name.col + md.name.length();
                    checkOuts(end, name);
                } else {
                    checkOuts(end, body);
                }
            }
        }
        outParams = List.of();
    }

    private List<LocalSym> outParams = List.of();
    private Ast.@Nullable MethodDecl methodAt;

    private void checkOuts(@Nullable State s, Ast.Node at) {
        for (var o : outParams) {
            if (!assigned(s, o) && reported.add(o)) {
                a.error(at, "error CS0177: The out parameter '" + o.name + "' must be assigned to before control leaves the current method");
            }
        }
    }

    private @Nullable State block(List<Stmt> stmts, @Nullable State s) {
        for (var st : stmts) s = stmt(st, s);
        return s;
    }

    private @Nullable State stmt(Stmt st, @Nullable State s) {
        if (st instanceof Ast.Block b) return block(b.stmts, s);
        if (st instanceof Ast.LocalVar lv) {
            for (var d : lv.decls) {
                if (d.init != null) {
                    s = expr(d.init, s);
                    if (d.sym != null) assign(s, d.sym, this);
                }
            }
            return s;
        }
        if (st instanceof Ast.Deconstruct d) {
            s = expr(d.init, s);
            patternAssign(d.pattern, s);
            return s;
        }
        if (st instanceof Ast.LocalFunc lf) {
            var md = lf.decl;
            var saveOuts = outParams;
            var saveReported = reported.size();
            var inner = everythingAssigned();
            for (var p : md.params) {
                if (p.sym != null && p.refKind != 2) assign(inner, p.sym, this);
            }
            if (md.body != null) block(md.body.stmts, inner);
            if (md.exprBody != null) expr(md.exprBody, inner);
            outParams = saveOuts;
            return s;
        }
        if (st instanceof Ast.ExprStmt es) return expr(es.expr, s);
        if (st instanceof Ast.If ifs) {
            var c = cond(ifs.cond, s);
            var t = stmt(ifs.then, c[0]);
            var f = ifs.els == null ? c[1] : stmt(ifs.els, c[1]);
            return meet(t, f);
        }
        if (st instanceof Ast.While w) {
            var c = cond(w.cond, s);
            pushBreaks();
            stmt(w.body, c[0]);
            var brk = popBreaks();
            var exit = CsStmts.isConstTrue(w.cond) ? null : c[1];
            return meetAll(exit, brk);
        }
        if (st instanceof Ast.DoWhile dw) {
            pushBreaks();
            var after = stmt(dw.body, s);
            var brk = popBreaks();
            var c = cond(dw.cond, after == null ? s : after);
            return meetAll(CsStmts.isConstTrue(dw.cond) ? null : c[1], brk);
        }
        if (st instanceof Ast.For f) {
            for (var i : f.init) s = stmt(i, s);
            var c = f.cond == null ? new State[]{copy(s), null} : cond(f.cond, s);
            pushBreaks();
            var body = stmt(f.body, c[0]);
            for (var u : f.update) body = expr(u, body);
            var brk = popBreaks();
            return meetAll(f.cond == null || CsStmts.isConstTrue(f.cond) ? null : c[1], brk);
        }
        if (st instanceof Ast.ForEach fe) {
            s = expr(fe.iterable, s);
            pushBreaks();
            var body = copy(s);
            if (fe.sym != null) assign(body, fe.sym, this);
            if (fe.deconstruct != null) patternAssign(fe.deconstruct, body);
            stmt(fe.body, body);
            popBreaks();
            return s;
        }
        if (st instanceof Ast.Return r) {
            if (r.value != null) s = expr(r.value, s);
            if (s != null) checkOuts(s, r);
            return null;
        }
        if (st instanceof Ast.Throw t) {
            if (t.value != null) expr(t.value, s);
            return null;
        }
        if (st instanceof Ast.Break) {
            if (!breaks.isEmpty()) breaks.add(copy(s));
            return null;
        }
        if (st instanceof Ast.Continue || st instanceof Ast.Goto) return null;
        if (st instanceof Ast.YieldReturn yr) {
            if (yr.value == null) return null;
            return expr(yr.value, s);
        }
        if (st instanceof Ast.Try t) {
            var afterBody = block(t.body.stmts, copy(s));
            var out = afterBody;
            for (var c : t.catches) {
                var cs = copy(s);
                if (c.sym != null) assign(cs, c.sym, this);
                if (c.when != null) cs = expr(c.when, cs);
                out = meet(out, block(c.body.stmts, cs));
            }
            if (t.fin != null) {
                var fin = block(t.fin.stmts, copy(s));
                if (fin == null) return null;
                if (out != null) out.bits.or(fin.bits);
            }
            return out;
        }
        if (st instanceof Ast.Switch sw) {
            s = expr(sw.selector, s);
            pushBreaks();
            var hasDefault = false;
            for (var c : sw.cases) {
                if (c.isDefault) hasDefault = true;
                var cs = copy(s);
                for (var l : c.labels) {
                    if (l instanceof Ast.Pattern p) {
                        patternAssign(p, cs);
                        if (p instanceof Ast.DiscardPat || p instanceof Ast.VarPat) hasDefault = true;
                    }
                }
                if (c.guard != null) cs = cond(c.guard, cs)[0];
                block(c.body, cs);
            }
            var brk = popBreaks();
            return meetAll(hasDefault ? null : s, brk);
        }
        if (st instanceof Ast.Labeled l) return stmt(l.body, s);
        if (st instanceof Ast.Using u) {
            if (u.decl != null) s = stmt(u.decl, s);
            if (u.expr != null) s = expr(u.expr, s);
            return stmt(u.body, s);
        }
        if (st instanceof Ast.Sync sy) {
            s = expr(sy.lock, s);
            return block(sy.body.stmts, s);
        }
        if (st instanceof Ast.CheckedStmt cs) return block(cs.body.stmts, s);
        return s;
    }

    private State everythingAssigned() {
        var b = new java.util.BitSet();
        b.set(0, Math.max(64, index.size() + 1024));
        return new State(b);
    }

    private void pushBreaks() {
        breakMarks.add(breaks.size());
    }

    private List<@Nullable State> popBreaks() {
        var mark = breakMarks.remove(breakMarks.size() - 1);
        var out = new ArrayList<@Nullable State>(breaks.subList(mark, breaks.size()));
        while (breaks.size() > mark) breaks.remove(breaks.size() - 1);
        return out;
    }

    private static @Nullable State meetAll(@Nullable State exit, List<@Nullable State> brk) {
        var out = exit;
        var first = exit == null;
        for (var b : brk) {
            if (b == null) continue;
            if (first) {
                out = b.copy();
                first = false;
            } else {
                out = meet(out, b);
            }
        }
        return out;
    }

    private void patternAssign(Ast.Pattern p, @Nullable State s) {
        if (p instanceof Ast.TypePat tp && tp.sym != null) {
            assign(s, tp.sym, this);
        } else if (p instanceof Ast.VarPat vp && vp.sym != null) {
            assign(s, vp.sym, this);
        } else if (p instanceof Ast.RecordPat rp) {
            for (var sub : rp.subs) patternAssign(sub, s);
            if (rp.sym != null) assign(s, rp.sym, this);
        } else if (p instanceof Ast.PropPat pp) {
            for (var sub : pp.subs) patternAssign(sub, s);
            if (pp.sym != null) assign(s, pp.sym, this);
        } else if (p instanceof Ast.ListPat lp) {
            for (var sub : lp.elems) patternAssign(sub, s);
            if (lp.sym != null) assign(s, lp.sym, this);
        } else if (p instanceof Ast.SlicePat sp && sp.inner != null) {
            patternAssign(sp.inner, s);
        } else if (p instanceof Ast.BinPat bp && bp.and) {
            patternAssign(bp.left, s);
            patternAssign(bp.right, s);
        }
    }

    private @Nullable State[] cond(Expr e, @Nullable State s) {
        if (e instanceof Ast.Binary b && b.op.equals("&&")) {
            var l = cond(b.left, s);
            var r = cond(b.right, l[0]);
            return new State[]{r[0], meet(l[1], r[1])};
        }
        if (e instanceof Ast.Binary b && b.op.equals("||")) {
            var l = cond(b.left, s);
            var r = cond(b.right, l[1]);
            return new State[]{meet(l[0], r[0]), r[1]};
        }
        if (e instanceof Ast.Unary u && u.op.equals("!")) {
            var inner = cond(u.operand, s);
            return new State[]{inner[1], inner[0]};
        }
        if (e instanceof Ast.IsPattern ip) {
            var after = expr(ip.expr, s);
            var t = copy(after);
            patternAssign(ip.pattern, t);
            if (ip.pattern instanceof Ast.NotPat np) {
                var f = copy(after);
                patternAssign(np.inner, f);
                return new State[]{copy(after), f};
            }
            return new State[]{t, copy(after)};
        }
        if (CsStmts.isConstTrue(e)) {
            var after = expr(e, s);
            return new State[]{after, null};
        }
        if (Boolean.FALSE.equals(e.constant)) {
            var after = expr(e, s);
            return new State[]{null, after};
        }
        var after = expr(e, s);
        return new State[]{copy(after), copy(after)};
    }

    private @Nullable State expr(@Nullable Expr e, @Nullable State s) {
        if (e == null) return s;
        if (e instanceof Ast.Name n) {
            if (n.sym instanceof LocalSym l && l.function == null) read(l, n, s);
            return s;
        }
        if (e instanceof Ast.Assign as) {
            if (as.op.equals("=") && as.targetExpr instanceof Ast.Name n && n.sym instanceof LocalSym l) {
                s = expr(as.value, s);
                assign(s, l, this);
                return s;
            }
            if (as.op.equals("=") && as.targetExpr instanceof Ast.Tuple t) {
                s = expr(as.value, s);
                for (var x : t.elems) {
                    if (x instanceof Ast.Name n && n.sym instanceof LocalSym l) {
                        assign(s, l, this);
                    } else if (x instanceof Ast.DeclExpr de && de.sym != null) {
                        assign(s, de.sym, this);
                    } else {
                        s = lvalue(x, s);
                    }
                }
                return s;
            }
            if (as.op.equals("??=") && as.targetExpr instanceof Ast.Name n && n.sym instanceof LocalSym l) {
                read(l, n, s);
                s = expr(as.value, s);
                return s;
            }
            if (as.op.equals("=")) {
                s = lvalue(as.targetExpr, s);
                return expr(as.value, s);
            }
            s = expr(as.targetExpr, s);
            return expr(as.value, s);
        }
        if (e instanceof Ast.Binary b) {
            if (b.op.equals("&&") || b.op.equals("||")) {
                var c = cond(e, s);
                return meet(c[0], c[1]);
            }
            if (b.op.equals("??")) {
                s = expr(b.left, s);
                var r = expr(b.right, copy(s));
                return meet(s, r) == null ? s : s;
            }
            s = expr(b.left, s);
            return expr(b.right, s);
        }
        if (e instanceof Ast.Cond c) {
            var cc = cond(c.cond, s);
            var x = expr(c.a, cc[0]);
            var y = expr(c.b, cc[1]);
            return meet(x, y);
        }
        if (e instanceof Ast.Call c) {
            if (c.target != null) s = expr(c.target, s);
            return args(c.args, s);
        }
        if (e instanceof Ast.Invoke iv) {
            s = expr(iv.callee, s);
            return args(iv.args, s);
        }
        if (e instanceof Ast.New n) {
            s = args(n.args, s);
            if (n.init != null) s = expr(n.init, s);
            return s;
        }
        if (e instanceof Ast.Lambda l) {
            var inner = copy(s);
            for (var p : l.params) {
                if (p.sym != null) assign(inner, p.sym, this);
            }
            if (l.exprBody != null) expr(l.exprBody, inner);
            if (l.blockBody != null) block(l.blockBody.stmts, inner);
            return s;
        }
        if (e instanceof Ast.IsPattern ip) {
            var c = cond(e, s);
            return meet(c[0], c[1]) == null ? expr(ip.expr, s) : meet(c[0], c[1]);
        }
        if (e instanceof Ast.SwitchExpr se) {
            s = expr(se.selector, s);
            State out = null;
            var first = true;
            for (var c : se.cases) {
                var cs = copy(s);
                for (var l : c.labels) {
                    if (l instanceof Ast.Pattern p) patternAssign(p, cs);
                }
                if (c.guard != null) cs = cond(c.guard, cs)[0];
                var r = c.arrow instanceof Expr ae ? expr(ae, cs) : cs;
                out = first ? copy(r) : meet(out, r);
                first = false;
            }
            return first ? s : out;
        }
        if (e instanceof Ast.DeclExpr de) {
            return s;
        }
        final @Nullable State[] cur = {s};
        new CsWalk() {
            boolean top = true;

            @Override
            boolean expr(Expr x) {
                if (top) {
                    top = false;
                    return true;
                }
                cur[0] = CsFlow.this.expr(x, cur[0]);
                return false;
            }
        }.visit(e);
        return cur[0];
    }

    private @Nullable State lvalue(Expr target, @Nullable State s) {
        if (target instanceof Ast.Select sel) return expr(sel.target, s);
        if (target instanceof Ast.Index ix) {
            s = expr(ix.target, s);
            for (var x : ix.args) s = expr(x, s);
            return s;
        }
        return s;
    }

    private @Nullable State args(List<Ast.Arg> args, @Nullable State s) {
        for (var arg : args) {
            if (arg.refKind == 2) continue;
            s = expr(arg.expr, s);
        }
        for (var arg : args) {
            if (arg.refKind != 2) continue;
            if (arg.expr instanceof Ast.Name n && n.sym instanceof LocalSym l) {
                assign(s, l, this);
            } else if (arg.expr instanceof Ast.DeclExpr de && de.sym != null) {
                assign(s, de.sym, this);
            } else {
                s = lvalue(arg.expr, s);
            }
        }
        return s;
    }

    private void read(LocalSym l, Ast.Node at, @Nullable State s) {
        if (l.isParam && l.refKind != 2) return;
        if (l.lua.startsWith("this.")) return;
        if (assigned(s, l)) return;
        if (!index.containsKey(l) && l.assignments > 0 && !l.isParam) {
            return;
        }
        if (reported.add(l)) {
            a.errorAt(at.line, at.col, at.col + l.name.length(), l.refKind == 2
                ? "error CS0269: Use of unassigned out parameter '" + l.name + "'"
                : "error CS0165: Use of unassigned local variable '" + l.name + "'");
        }
    }
}
