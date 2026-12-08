// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Ast.Expr;
import dan200.computercraft.core.lang.managed.Ast.Stmt;
import dan200.computercraft.core.lang.managed.Sym.LocalSym;
import dan200.computercraft.core.lang.managed.Sym.MethodSym;
import dan200.computercraft.core.lang.managed.Type;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class JavaFlow {
    private final JavaAttr a;
    private final Map<LocalSym, Integer> index = new IdentityHashMap<>();
    private final Map<Stmt, @Nullable BitSet> breaks = new IdentityHashMap<>();
    private final Map<Stmt, @Nullable BitSet> continues = new IdentityHashMap<>();
    private final Map<Stmt, Boolean> broken = new IdentityHashMap<>();
    private final List<Stmt> targets = new ArrayList<>();
    private final List<@Nullable String> labels = new ArrayList<>();
    private boolean reportedUnreachable;

    JavaFlow(JavaAttr a) {
        this.a = a;
    }

    void checkMethod(Ast.MethodDecl md, MethodSym m, JavaStmts.Fn fn) {
        var body = md.body;
        if (body == null) return;
        for (var p : md.params) {
            if (p.sym != null) index(p.sym);
        }
        var start = new BitSet();
        for (var p : md.params) {
            if (p.sym != null) start.set(index(p.sym));
        }
        var out = block(body, start);
        if (out != null && !m.ret.isVoid() && !m.ret.isUnknown() && !m.isCtor) {
            var col = Math.max(1, body.endCol - 1);
            a.errorAt(body.endLine, col, col + 1, "missing return statement");
        }
    }

    private int index(LocalSym l) {
        var i = index.get(l);
        if (i != null) return i;
        var n = index.size();
        index.put(l, n);
        return n;
    }

    private static @Nullable BitSet copy(@Nullable BitSet s) {
        return s == null ? null : (BitSet) s.clone();
    }

    private static @Nullable BitSet meet(@Nullable BitSet x, @Nullable BitSet y) {
        if (x == null) return copy(y);
        if (y == null) return copy(x);
        var r = (BitSet) x.clone();
        r.and(y);
        return r;
    }

    private @Nullable BitSet block(Ast.Block b, @Nullable BitSet in) {
        return stmts(b.stmts, in);
    }

    private @Nullable BitSet stmts(List<Stmt> list, @Nullable BitSet in) {
        var cur = in;
        var reported = false;
        for (var s : list) {
            if (cur == null && !reported && !(s instanceof Ast.Empty) && !(s instanceof Ast.LocalClass)) {
                if (!reportedUnreachable) a.error(s, "unreachable statement");
                reported = true;
                reportedUnreachable = true;
                cur = everything();
            }
            cur = stmt(s, cur);
        }
        return cur;
    }

    private BitSet everything() {
        var b = new BitSet();
        b.set(0, Math.max(1, index.size() + 64));
        return b;
    }

    private @Nullable BitSet stmt(Stmt s, @Nullable BitSet in) {
        if (in == null) in = everything();
        if (s instanceof Ast.Block b) return block(b, in);
        if (s instanceof Ast.LocalVar lv) {
            var cur = in;
            for (var d : lv.decls) {
                if (d.sym != null) index(d.sym);
                if (d.init != null) {
                    cur = expr(d.init, cur);
                    if (d.sym != null) cur.set(index(d.sym));
                }
            }
            return cur;
        }
        if (s instanceof Ast.ExprStmt es) return expr(es.expr, in);
        if (s instanceof Ast.If ifs) {
            var c = cond(ifs.cond, in);
            var t = stmt(ifs.then, c[0]);
            if (ifs.els == null) return meet(t, c[1]);
            var e = stmt(ifs.els, c[1]);
            return meet(t, e);
        }
        if (s instanceof Ast.While w) {
            var c = cond(w.cond, in);
            push(s, null);
            if (JavaExprs.isConstFalse(w.cond)) {
                if (!reportedUnreachable) a.error(w.body, "unreachable statement");
                reportedUnreachable = true;
            }
            stmt(w.body, c[0]);
            var br = pop(s);
            var after = isConstTrue(w.cond) ? br : meet(c[1], br);
            return isConstTrue(w.cond) && !Boolean.TRUE.equals(broken.get(s)) ? null : after;
        }
        if (s instanceof Ast.DoWhile dw) {
            push(s, null);
            var body = stmt(dw.body, in);
            var cont = continues.get(s);
            var beforeCond = meet(body, cont);
            if (body == null && cont == null && !continuedTo(s)) {
                var br = pop(s);
                return Boolean.TRUE.equals(broken.get(s)) ? br : null;
            }
            var c = cond(dw.cond, beforeCond == null ? everything() : beforeCond);
            var br = pop(s);
            if (isConstTrue(dw.cond)) return Boolean.TRUE.equals(broken.get(s)) ? br : null;
            return meet(c[1], br);
        }
        if (s instanceof Ast.For f) {
            var cur = in;
            for (var i : f.init) cur = stmt(i, cur);
            var cnd = f.cond;
            BitSet[] c = cnd == null ? new BitSet[]{ cur == null ? everything() : cur, null } : cond(cnd, cur == null ? everything() : cur);
            push(s, null);
            if (cnd != null && JavaExprs.isConstFalse(cnd)) {
                if (!reportedUnreachable) a.error(f.body, "unreachable statement");
                reportedUnreachable = true;
            }
            var body = stmt(f.body, c[0]);
            var afterBody = meet(body, continues.get(s));
            var u = afterBody == null ? everything() : afterBody;
            for (var up : f.update) u = expr(up, u);
            var br = pop(s);
            var infinite = cnd == null || isConstTrue(cnd);
            if (infinite) return Boolean.TRUE.equals(broken.get(s)) ? br : null;
            return meet(c[1], br);
        }
        if (s instanceof Ast.ForEach fe) {
            var cur = expr(fe.iterable, in);
            if (fe.sym != null) index(fe.sym);
            var bodyIn = copy(cur);
            if (bodyIn != null && fe.sym != null) bodyIn.set(index(fe.sym));
            push(s, null);
            stmt(fe.body, bodyIn);
            var br = pop(s);
            return meet(cur, br);
        }
        if (s instanceof Ast.Labeled l) {
            push(l.body, l.label);
            var out = stmt(l.body, in);
            var br = pop(l.body);
            return meet(out, br);
        }
        if (s instanceof Ast.Return r) {
            if (r.value != null) expr(r.value, in);
            return null;
        }
        if (s instanceof Ast.Throw t) {
            if (t.value != null) expr(t.value, in);
            return null;
        }
        if (s instanceof Ast.Yield y) {
            expr(y.value, in);
            return null;
        }
        if (s instanceof Ast.Break b) {
            var t = findTarget(b.label, false);
            if (t != null) {
                breaks.put(t, meet(breaks.containsKey(t) ? breaks.get(t) : null, in) == null ? in : breaks.containsKey(t) ? meet(breaks.get(t), in) : copy(in));
                broken.put(t, true);
            }
            return null;
        }
        if (s instanceof Ast.Continue c) {
            var t = findTarget(c.label, true);
            if (t != null) {
                continues.put(t, continues.containsKey(t) ? meet(continues.get(t), in) : copy(in));
                continuedSet.put(t, true);
            }
            return null;
        }
        if (s instanceof Ast.Try t) return tryStmt(t, in);
        if (s instanceof Ast.Switch sw) return switchStmt(sw, in);
        if (s instanceof Ast.Sync sy) {
            var cur = expr(sy.lock, in);
            return block(sy.body, cur);
        }
        if (s instanceof Ast.Assert as) {
            var c = cond(as.cond, in);
            if (as.message != null) expr(as.message, c[1]);
            return in;
        }
        if (s instanceof Ast.CtorCall cc) {
            var cur = in;
            for (var arg : cc.args) cur = expr(arg.expr, cur);
            return cur;
        }
        if (s instanceof Ast.LocalClass) return in;
        return in;
    }

    private final Map<Stmt, Boolean> continuedSet = new IdentityHashMap<>();

    private boolean continuedTo(Stmt s) {
        return Boolean.TRUE.equals(continuedSet.get(s));
    }

    private void push(Stmt s, @Nullable String label) {
        targets.add(s);
        labels.add(label);
    }

    private @Nullable BitSet pop(Stmt s) {
        targets.remove(targets.size() - 1);
        labels.remove(labels.size() - 1);
        var b = breaks.get(s);
        return Boolean.TRUE.equals(broken.get(s)) ? (b == null ? everything() : b) : null;
    }

    private @Nullable Stmt findTarget(@Nullable String label, boolean isContinue) {
        for (var i = targets.size() - 1; i >= 0; i--) {
            var t = targets.get(i);
            if (label != null) {
                if (label.equals(labels.get(i))) return t;
                continue;
            }
            if (t instanceof Ast.While || t instanceof Ast.DoWhile || t instanceof Ast.For || t instanceof Ast.ForEach) return t;
            if (!isContinue && t instanceof Ast.Switch) return t;
        }
        return null;
    }

    private @Nullable BitSet tryStmt(Ast.Try t, BitSet in) {
        var cur = in;
        for (var r : t.resources) cur = stmt(r, cur);
        var body = block(t.body, cur);
        var out = body;
        for (var c : t.catches) {
            var cin = copy(in);
            if (cin != null && c.sym != null) cin.set(index(c.sym));
            out = meet(out, block(c.body, cin));
        }
        if (t.fin != null) {
            var fin = block(t.fin, copy(in));
            if (fin == null) return null;
            if (out == null) return null;
            out.or(fin);
        }
        return out;
    }

    private @Nullable BitSet switchStmt(Ast.Switch sw, BitSet in) {
        var sel = expr(sw.selector, in);
        push(sw, null);
        BitSet out = null;
        var prevCompletes = false;
        BitSet prev = null;
        var anyCompletes = false;
        var hasDefault = false;
        for (var c : sw.cases) {
            if (c.isDefault) hasDefault = true;
            var cin = copy(sel);
            if (c.guard != null && cin != null) cin = cond(c.guard, cin)[0];
            if (c.isArrow) {
                var arrow = c.arrow;
                BitSet res;
                if (arrow instanceof Ast.Block b) {
                    res = block(b, cin);
                } else if (arrow instanceof Stmt st) {
                    res = stmt(st, cin);
                } else {
                    res = cin;
                }
                if (res != null) anyCompletes = true;
                out = res == null ? out : out == null ? res : meet(out, res);
            } else {
                var groupIn = prevCompletes ? meet(prev, cin) : cin;
                var res = stmts(c.body, groupIn);
                prev = res;
                prevCompletes = res != null;
            }
        }
        if (!sw.arrow) {
            if (prevCompletes || sw.cases.isEmpty()) out = prev == null ? copy(sel) : prev;
            anyCompletes = prevCompletes || sw.cases.isEmpty();
        }
        var br = pop(sw);
        var exhaustive = hasDefault || isExhaustiveEnum(sw) || hasUnconditional(sw);
        var result = meet(out, br);
        if (!exhaustive) result = meet(result, sel);
        if (!anyCompletes && br == null && exhaustive) return null;
        if (result == null && !anyCompletes && br == null && !exhaustive) return copy(sel);
        return result;
    }

    private boolean isExhaustiveEnum(Ast.Switch sw) {
        var t = Type.resolve(sw.selector.type);
        var cls = t.classSym();
        if (cls == null || !cls.isEnum()) return false;
        if (!sw.arrow) return false;
        return false;
    }

    private boolean hasUnconditional(Ast.Switch sw) {
        for (var c : sw.cases) {
            for (var l : c.labels) {
                if (l instanceof Ast.Pattern) return true;
            }
        }
        return false;
    }

    private BitSet expr(Expr e, BitSet in) {
        if (e instanceof Ast.Name n) {
            if (n.sym instanceof LocalSym ls) {
                var i = index.get(ls);
                if (i != null && !in.get(i) && !ls.isParam) {
                    a.errorAt(n.line, n.col, n.col + n.name.length(), "variable " + n.name + " might not have been initialized");
                    in = (BitSet) in.clone();
                    in.set(i);
                }
            }
            return in;
        }
        if (e instanceof Ast.Assign as) {
            if (as.targetExpr instanceof Ast.Name n && n.sym instanceof LocalSym ls) {
                var cur = as.op.equals("=") ? in : expr(as.targetExpr, in);
                cur = expr(as.value, cur);
                var out = (BitSet) cur.clone();
                out.set(index(ls));
                return out;
            }
            var cur = exprTarget(as.targetExpr, in);
            return expr(as.value, cur);
        }
        if (e instanceof Ast.Binary b && (b.op.equals("&&") || b.op.equals("||"))) {
            var c = cond(e, in);
            return meet(c[0], c[1]) == null ? in : meetNonNull(c[0], c[1], in);
        }
        if (e instanceof Ast.Binary b) return expr(b.right, expr(b.left, in));
        if (e instanceof Ast.Unary u) {
            if (u.op.equals("!")) {
                var c = cond(e, in);
                return meetNonNull(c[0], c[1], in);
            }
            return expr(u.operand, in);
        }
        if (e instanceof Ast.IncDec id) return expr(id.target, in);
        if (e instanceof Ast.Cond c) {
            var cc = cond(c.cond, in);
            var x = expr(c.a, cc[0]);
            var y = expr(c.b, cc[1]);
            return meetNonNull(x, y, in);
        }
        if (e instanceof Ast.Call c) {
            var cur = in;
            if (c.target != null) cur = expr(c.target, cur);
            for (var arg : c.args) cur = expr(arg.expr, cur);
            return cur;
        }
        if (e instanceof Ast.New n) {
            var cur = in;
            if (n.outer != null) cur = expr(n.outer, cur);
            for (var arg : n.args) cur = expr(arg.expr, cur);
            return cur;
        }
        if (e instanceof Ast.Select s) return expr(s.target, in);
        if (e instanceof Ast.Index ix) {
            var cur = expr(ix.target, in);
            for (var x : ix.args) cur = expr(x, cur);
            return cur;
        }
        if (e instanceof Ast.Cast c) return expr(c.expr, in);
        if (e instanceof Ast.IsPattern ip) {
            var cur = expr(ip.expr, in);
            return declarePatternVars(ip.pattern, cur);
        }
        if (e instanceof Ast.NewArray na) {
            var cur = in;
            for (var d : na.dims) cur = expr(d, cur);
            if (na.init != null) cur = expr(na.init, cur);
            return cur;
        }
        if (e instanceof Ast.ArrayInit ai) {
            var cur = in;
            for (var x : ai.elems) cur = expr(x, cur);
            return cur;
        }
        if (e instanceof Ast.Lambda lam) {
            var inner = (BitSet) in.clone();
            for (var p : lam.params) {
                if (p.sym != null) inner.set(index(p.sym));
            }
            if (lam.exprBody != null) {
                expr(lam.exprBody, inner);
            } else if (lam.blockBody != null) {
                var saveT = new ArrayList<>(targets);
                var saveL = new ArrayList<>(labels);
                targets.clear();
                labels.clear();
                block(lam.blockBody, inner);
                targets.addAll(saveT);
                labels.addAll(saveL);
            }
            return in;
        }
        if (e instanceof Ast.MethodRef mr) {
            if (mr.targetExpr != null) return expr(mr.targetExpr, in);
            return in;
        }
        if (e instanceof Ast.SwitchExpr sw) {
            var sel = expr(sw.selector, in);
            BitSet out = null;
            var any = false;
            for (var c : sw.cases) {
                var cin = (BitSet) sel.clone();
                if (c.guard != null) {
                    var g = cond(c.guard, cin)[0];
                    if (g != null) cin = g;
                }
                if (c.arrow instanceof Expr ae) {
                    var r = expr(ae, cin);
                    out = out == null ? r : meet(out, r);
                    any = true;
                } else if (c.arrow instanceof Ast.Block b) {
                    yieldStates.add(new ArrayList<>());
                    block(b, cin);
                    for (var y : yieldStates.remove(yieldStates.size() - 1)) {
                        out = out == null ? y : meet(out, y);
                        any = true;
                    }
                } else if (c.arrow instanceof Stmt st) {
                    stmt(st, cin);
                } else {
                    yieldStates.add(new ArrayList<>());
                    stmts(c.body, cin);
                    for (var y : yieldStates.remove(yieldStates.size() - 1)) {
                        out = out == null ? y : meet(out, y);
                        any = true;
                    }
                }
            }
            return any && out != null ? out : sel;
        }
        return in;
    }

    private final List<List<BitSet>> yieldStates = new ArrayList<>();

    private BitSet meetNonNull(@Nullable BitSet x, @Nullable BitSet y, BitSet fallback) {
        var m = meet(x, y);
        return m == null ? fallback : m;
    }

    private BitSet exprTarget(Expr target, BitSet in) {
        if (target instanceof Ast.Select s) return expr(s.target, in);
        if (target instanceof Ast.Index ix) {
            var cur = expr(ix.target, in);
            for (var x : ix.args) cur = expr(x, cur);
            return cur;
        }
        return in;
    }

    private BitSet declarePatternVars(Ast.Pattern p, BitSet in) {
        if (p instanceof Ast.TypePat tp && tp.sym != null) {
            var out = (BitSet) in.clone();
            out.set(index(tp.sym));
            return out;
        }
        if (p instanceof Ast.RecordPat rp) {
            var cur = in;
            for (var sub : rp.subs) cur = declarePatternVars(sub, cur);
            if (rp.sym != null) {
                cur = (BitSet) cur.clone();
                cur.set(index(rp.sym));
            }
            return cur;
        }
        return in;
    }

    private BitSet[] cond(Expr e, BitSet in) {
        if (Boolean.TRUE.equals(e.constant)) return new BitSet[]{ in, null };
        if (Boolean.FALSE.equals(e.constant)) return new BitSet[]{ null, in };
        if (e instanceof Ast.Binary b && b.op.equals("&&")) {
            var l = cond(b.left, in);
            var r = l[0] == null ? new BitSet[]{ null, null } : cond(b.right, l[0]);
            return new BitSet[]{ r[0], meet(l[1], r[1]) == null && l[1] == null && r[1] == null ? null : meetKeep(l[1], r[1]) };
        }
        if (e instanceof Ast.Binary b && b.op.equals("||")) {
            var l = cond(b.left, in);
            var r = l[1] == null ? new BitSet[]{ null, null } : cond(b.right, l[1]);
            return new BitSet[]{ meetKeep(l[0], r[0]), r[1] };
        }
        if (e instanceof Ast.Unary u && u.op.equals("!")) {
            var c = cond(u.operand, in);
            return new BitSet[]{ c[1], c[0] };
        }
        var out = expr(e, in);
        return new BitSet[]{ out, (BitSet) out.clone() };
    }

    private static @Nullable BitSet meetKeep(@Nullable BitSet x, @Nullable BitSet y) {
        if (x == null && y == null) return null;
        return meet(x, y);
    }

    private static boolean isConstTrue(Expr e) {
        return Boolean.TRUE.equals(e.constant);
    }

    static boolean canCompleteNormally(Stmt s) {
        return completes(s, new ArrayList<>());
    }

    private static boolean completes(Stmt s, List<Stmt> enclosing) {
        if (s instanceof Ast.Block b) {
            for (var x : b.stmts) {
                if (!completes(x, enclosing)) return false;
            }
            return true;
        }
        if (s instanceof Ast.Return || s instanceof Ast.Throw || s instanceof Ast.Break || s instanceof Ast.Continue || s instanceof Ast.Yield) {
            return false;
        }
        if (s instanceof Ast.If ifs) {
            if (ifs.els == null) return true;
            return completes(ifs.then, enclosing) || completes(ifs.els, enclosing);
        }
        if (s instanceof Ast.While w) {
            if (!Boolean.TRUE.equals(w.cond.constant) && !constTrueSyntax(w.cond)) return true;
            return containsBreakTo(w.body, w, null);
        }
        if (s instanceof Ast.DoWhile dw) {
            if (Boolean.TRUE.equals(dw.cond.constant) || constTrueSyntax(dw.cond)) return containsBreakTo(dw.body, dw, null);
            return completes(dw.body, enclosing) || containsContinueTo(dw.body, dw, null) || containsBreakTo(dw.body, dw, null);
        }
        if (s instanceof Ast.For f) {
            var cnd = f.cond;
            if (cnd != null && !Boolean.TRUE.equals(cnd.constant) && !constTrueSyntax(cnd)) return true;
            return containsBreakTo(f.body, f, null);
        }
        if (s instanceof Ast.Labeled l) {
            return completes(l.body, enclosing) || containsBreakTo(l.body, l.body, l.label);
        }
        if (s instanceof Ast.Try t) {
            var any = completes(t.body, enclosing);
            for (var c : t.catches) {
                if (completes(c.body, enclosing)) any = true;
            }
            if (t.fin != null && !completes(t.fin, enclosing)) return false;
            return any;
        }
        if (s instanceof Ast.Sync sy) return completes(sy.body, enclosing);
        if (s instanceof Ast.Switch sw) {
            if (sw.cases.isEmpty()) return true;
            var hasDefault = false;
            var hasPattern = false;
            for (var c : sw.cases) {
                if (c.isDefault) hasDefault = true;
                for (var l : c.labels) {
                    if (l instanceof Ast.Pattern) hasPattern = true;
                }
            }
            if (containsBreakTo(sw, sw, null)) return true;
            if (sw.arrow) {
                var enumComplete = isEnumComplete(sw);
                if (!hasDefault && !hasPattern && !enumComplete) return true;
                for (var c : sw.cases) {
                    var arrow = c.arrow;
                    if (arrow instanceof Ast.Block b) {
                        if (completes(b, enclosing)) return true;
                    } else if (arrow instanceof Ast.Throw) {
                        continue;
                    } else {
                        return true;
                    }
                }
                return false;
            }
            if (!hasDefault && !hasPattern) return true;
            var last = sw.cases.get(sw.cases.size() - 1);
            for (var x : last.body) {
                if (!completes(x, enclosing)) return false;
            }
            return true;
        }
        return true;
    }

    private static boolean isEnumComplete(Ast.Switch sw) {
        return false;
    }

    private static boolean constTrueSyntax(Expr e) {
        return e instanceof Ast.Literal lit && lit.kind == Ast.Literal.BOOL && Boolean.TRUE.equals(lit.value);
    }

    static boolean containsBreakTo(Stmt s, Stmt target, @Nullable String label) {
        return findJump(s, target, label, true, 0, s == target);
    }

    static boolean containsContinueTo(Stmt s, Stmt target, @Nullable String label) {
        return findJump(s, target, label, false, 0, false);
    }

    private static boolean findJump(Stmt s, Stmt target, @Nullable String label, boolean isBreak, int depth, boolean isTarget) {
        if (s instanceof Ast.Break b && isBreak) return label == null ? b.label == null && depth == 0 : label.equals(b.label);
        if (s instanceof Ast.Continue c && !isBreak) return label == null ? c.label == null && depth == 0 : label.equals(c.label);
        var isLoop = s instanceof Ast.While || s instanceof Ast.DoWhile || s instanceof Ast.For || s instanceof Ast.ForEach;
        var isSwitch = s instanceof Ast.Switch;
        var d = depth;
        if (!isTarget && (isLoop || isSwitch && isBreak)) d++;
        for (var child : children(s)) {
            if (findJump(child, target, label, isBreak, d, false)) return true;
        }
        return false;
    }

    private static List<Stmt> children(Stmt s) {
        var out = new ArrayList<Stmt>();
        if (s instanceof Ast.Block b) {
            out.addAll(b.stmts);
        } else if (s instanceof Ast.If ifs) {
            out.add(ifs.then);
            if (ifs.els != null) out.add(ifs.els);
        } else if (s instanceof Ast.While w) {
            out.add(w.body);
        } else if (s instanceof Ast.DoWhile dw) {
            out.add(dw.body);
        } else if (s instanceof Ast.For f) {
            out.add(f.body);
        } else if (s instanceof Ast.ForEach fe) {
            out.add(fe.body);
        } else if (s instanceof Ast.Labeled l) {
            out.add(l.body);
        } else if (s instanceof Ast.Try t) {
            out.add(t.body);
            for (var c : t.catches) out.add(c.body);
            if (t.fin != null) out.add(t.fin);
        } else if (s instanceof Ast.Sync sy) {
            out.add(sy.body);
        } else if (s instanceof Ast.Switch sw) {
            for (var c : sw.cases) {
                out.addAll(c.body);
                if (c.arrow instanceof Stmt st) out.add(st);
            }
        }
        return out;
    }

    static boolean returnsValue(Ast.Block b) {
        return findReturn(b, true);
    }

    static boolean returnsVoid(Ast.Block b) {
        return findReturn(b, false);
    }

    private static boolean findReturn(Stmt s, boolean withValue) {
        if (s instanceof Ast.Return r) return withValue == (r.value != null);
        for (var c : children(s)) {
            if (findReturn(c, withValue)) return true;
        }
        return false;
    }
}
