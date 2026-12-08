// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.rust.Ast.*;
import dan200.computercraft.core.lang.rust.Checker.Adjust;
import dan200.computercraft.core.lang.rust.Checker.AdjustKind;
import dan200.computercraft.core.lang.rust.Checker.Body;
import dan200.computercraft.core.lang.rust.Checker.Callee;
import dan200.computercraft.core.lang.rust.Checker.CalleeKind;
import dan200.computercraft.core.lang.rust.Codegen.Inst;
import dan200.computercraft.core.lang.rust.Types.*;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class FnGen {
    final Codegen cg;
    final Checker ck;
    final Inst inst;
    final LuaWriter w;
    Body body = new Body();
    Map<TypeParam, Ty> subst = new HashMap<>();
    private final Map<Local, String> names = new IdentityHashMap<>();
    private final Set<Local> cells = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<LoopCtx> loops = new ArrayList<>();
    private int temps;
    private final Set<String> usedNames = new HashSet<>();

    private static final Set<String> LUA_RESERVED = Set.of(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil",
        "not", "or", "repeat", "return", "then", "true", "until", "while", "rt", "F", "C", "H", "self_", "_ENV"
    );

    private static final class LoopCtx {
        final @Nullable String label;
        final String breakLabel;
        final String continueLabel;
        final @Nullable String result;
        boolean usedBreakLabel;
        boolean usedContinue;
        final boolean isBlock;
        int frameDepth;

        LoopCtx(@Nullable String label, String breakLabel, String continueLabel, @Nullable String result, boolean isBlock) {
            this.label = label;
            this.breakLabel = breakLabel;
            this.continueLabel = continueLabel;
            this.result = result;
            this.isBlock = isBlock;
        }
    }

    private final Set<Local> droppable = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Local> tracked = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private final ArrayList<ArrayList<Local>> frames = new ArrayList<>();

    FnGen(Codegen cg, Inst inst) {
        this.cg = cg;
        this.ck = cg.ck;
        this.inst = inst;
        this.w = inst.writer();
    }

    void emit() {
        var fn = inst.fn();
        subst = Infer.mapOf(fn.generics, inst.args());
        var ctor = fn.ctor;
        if (ctor != null) {
            emitConstructor(ctor);
            return;
        }
        if (fn.intrinsic != null || fn.luaName != null) {
            emitIntrinsicFunction(fn);
            return;
        }
        var ast = fn.ast;
        if (ast == null || ast.body() == null) {
            w.line("F." + inst.name() + " = function() rt.panic(" + Intrinsics.luaString("function `" + fn.name + "` has no body") + ") end");
            return;
        }
        body = ck.ensureBody(fn);
        var block = ast.body();
        w.sourceLine = cg.diag.line(ast.start());
        if (fn.std) w.sourceLine = 0;
        findCells(block);
        if (!fn.std) findDroppable(block, null);
        var params = new ArrayList<String>();
        for (var local : body.params) params.add(declareName(local));
        w.line("F." + inst.name() + " = function(" + String.join(", ", params) + ")");
        w.indent();
        if (!fn.std) w.line("Y = Y + 1 if Y > 2048 then Y = 0 rt.yield() end");
        for (var local : body.params) {
            if (cells.contains(local)) w.line(names.get(local) + " = {" + names.get(local) + "}");
        }
        var paramIndex = ast.self() != null ? 1 : 0;
        for (var param : ast.params()) {
            var local = body.params.get(paramIndex++);
            if (!(param.pat() instanceof BindPat bp && body.bindings.get(bp) == local)) {
                bindPattern(param.pat(), readLocal(local), null);
            }
        }
        var retTy = mono(body.ret);
        frames.add(new ArrayList<>());
        for (var local : body.params) track(local);
        var value = blockValue(block, !isUnit(retTy));
        var paramFrame = frames.remove(frames.size() - 1);
        if (!paramFrame.isEmpty()) {
            if (value != null && !isUnit(retTy) && !simple(value)) value = spill(value);
            emitDrops(paramFrame);
        }
        if (value != null && !isUnit(retTy)) w.line("do return " + value + " end");
        w.dedent();
        w.line("end");
    }

    private void findDroppable(@Nullable Block block, @Nullable Expr closure) {
        var candidates = new ArrayList<Local>();
        for (var local : body.params) {
            if (cg.needsDrop(mono(local.type))) candidates.add(local);
        }
        for (var local : body.bindings.values()) {
            if (local != null && cg.needsDrop(mono(local.type))) candidates.add(local);
        }
        if (candidates.isEmpty()) return;
        var finder = new MoveFinder();
        if (block != null) finder.block(block, true);
        if (closure != null) finder.expr(closure, true);
        for (var local : candidates) {
            if (!finder.moved.contains(local)) droppable.add(local);
        }
    }

    private void track(Local local) {
        if (!droppable.contains(local) || frames.isEmpty()) return;
        frames.get(frames.size() - 1).add(local);
        tracked.add(local);
    }

    private boolean hasDrops(int depth) {
        for (var i = depth; i < frames.size(); i++) {
            if (!frames.get(i).isEmpty()) return true;
        }
        return false;
    }

    private void emitDrops(List<Local> frame) {
        for (var i = frame.size() - 1; i >= 0; i--) {
            var local = frame.get(i);
            w.line(cg.dropFn(mono(local.type)) + "(" + readLocal(local) + ")");
        }
    }

    private void emitDropsFrom(int depth) {
        for (var i = frames.size() - 1; i >= depth; i--) emitDrops(frames.get(i));
    }

    private final class MoveFinder {
        final Set<Local> moved = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        private int moveClosures;

        void block(Block b, boolean value) {
            for (var s : b.stmts()) {
                if (s instanceof LetStmt ls) {
                    expr(ls.init(), true);
                    var els = ls.els();
                    if (els != null) block(els, false);
                } else if (s instanceof ExprStmt es) {
                    expr(es.expr(), false);
                }
            }
            expr(b.tail(), value);
        }

        private boolean borrowed(Expr e) {
            var adj = body.adjust.get(e);
            if (adj == null) return false;
            for (var a : adj) {
                if (a.kind() == AdjustKind.BORROW || a.kind() == AdjustKind.BORROW_MUT) return true;
            }
            return false;
        }

        private boolean copy(Expr e) {
            return ck.isCopy(typeOf(e));
        }

        void expr(@Nullable Expr e, boolean value) {
            if (e == null) return;
            if (e instanceof ParenExpr pe) {
                expr(pe.expr(), value);
            } else if (e instanceof PathExpr pe) {
                if (body.res.get(pe) instanceof Local local && (moveClosures > 0 || (value && !copy(pe) && !borrowed(pe)))) moved.add(local);
            } else if (e instanceof RefExpr re) {
                expr(re.expr(), false);
            } else if (e instanceof FieldExpr fe) {
                expr(fe.expr(), value && !copy(fe) && !borrowed(fe));
            } else if (e instanceof IndexExpr ie) {
                expr(ie.expr(), false);
                expr(ie.index(), true);
            } else if (e instanceof MethodCallExpr mc) {
                expr(mc.receiver(), !borrowed(mc.receiver()));
                for (var a : mc.args()) expr(a, true);
            } else if (e instanceof CallExpr ce) {
                expr(ce.callee(), false);
                for (var a : ce.args()) expr(a, true);
            } else if (e instanceof FormatMacro fm) {
                expr(fm.target(), false);
                for (var a : fm.args()) expr(a, false);
            } else if (e instanceof AssertMacro am) {
                for (var a : am.operands()) expr(a, false);
                expr(am.message(), false);
            } else if (e instanceof MatchesMacro mm) {
                expr(mm.expr(), patternMoves(mm.pat()));
                expr(mm.guard(), false);
            } else if (e instanceof BinaryExpr be) {
                var compare = switch (be.op()) {
                    case EQ, NE, LT, LE, GT, GE -> true;
                    default -> false;
                };
                expr(be.left(), !compare);
                expr(be.right(), !compare);
            } else if (e instanceof UnaryExpr ue) {
                expr(ue.expr(), ue.op() != UnOp.DEREF || (value && typeOf(ue.expr()) instanceof AdtTy at && at.def().repr == Repr.BOX));
            } else if (e instanceof AssignExpr ae) {
                var target = ae.target();
                while (target instanceof ParenExpr pe) target = pe.expr();
                if (!(target instanceof PathExpr)) expr(target, false);
                expr(ae.value(), true);
            } else if (e instanceof CompoundAssignExpr ca) {
                expr(ca.target(), false);
                expr(ca.value(), true);
            } else if (e instanceof IfExpr ie) {
                expr(ie.cond(), true);
                block(ie.then(), value);
                expr(ie.els(), value);
            } else if (e instanceof LetExpr le) {
                expr(le.expr(), patternMoves(le.pat()));
            } else if (e instanceof MatchExpr me) {
                var moves = false;
                for (var arm : me.arms()) moves |= patternMoves(arm.pat());
                expr(me.scrutinee(), moves);
                for (var arm : me.arms()) {
                    expr(arm.guard(), false);
                    expr(arm.body(), value);
                }
            } else if (e instanceof WhileExpr we) {
                expr(we.cond(), true);
                block(we.body(), false);
            } else if (e instanceof LoopExpr le) {
                block(le.body(), false);
            } else if (e instanceof ForExpr fe) {
                expr(fe.iter(), true);
                block(fe.body(), false);
            } else if (e instanceof BlockExpr be) {
                block(be.block(), value);
            } else if (e instanceof ClosureExpr ce) {
                if (ce.move()) moveClosures++;
                expr(ce.body(), true);
                if (ce.move()) moveClosures--;
            } else {
                for (var child : children(e)) expr(child, true);
            }
        }

        private boolean patternMoves(@Nullable Pat p) {
            if (p == null) return false;
            if (p instanceof BindPat bp) {
                var local = body.bindings.get(bp);
                if (local != null && !bp.byRef()) {
                    var t = mono(local.type);
                    if (!(t instanceof RefTy) && !ck.isCopy(t)) return true;
                }
                return patternMoves(bp.sub());
            }
            if (p instanceof TuplePat tp) return tp.elems().stream().anyMatch(this::patternMoves);
            if (p instanceof TupleStructPat tp) return tp.elems().stream().anyMatch(this::patternMoves);
            if (p instanceof StructPat sp) return sp.fields().stream().anyMatch(f -> patternMoves(f.pat()));
            if (p instanceof SlicePat sp) return sp.elems().stream().anyMatch(this::patternMoves);
            if (p instanceof OrPat op) return op.alts().stream().anyMatch(this::patternMoves);
            if (p instanceof RefPat rp) return patternMoves(rp.inner());
            return false;
        }
    }

    String constExpr(Expr value, Body b, Map<TypeParam, Ty> map) {
        body = b;
        subst = map;
        findCellsIn(value);
        return expr(value);
    }

    private void emitConstructor(VariantDef v) {
        var params = new ArrayList<String>();
        for (var i = 0; i < v.fields.size(); i++) params.add("a" + i);
        var adtTy = new AdtTy(v.owner, inst.args());
        w.line("F." + inst.name() + " = function(" + String.join(", ", params) + ") return " + construct(v, adtTy, params) + " end");
    }

    private void emitIntrinsicFunction(FnDef fn) {
        var params = new ArrayList<String>();
        for (var i = 0; i < fn.params.size(); i++) params.add("a" + i);
        var argTypes = new ArrayList<Ty>();
        for (var p : fn.params) argTypes.add(mono(p));
        var callee = new Callee(fn, inst.args(), CalleeKind.FN);
        w.line("F." + inst.name() + " = function(" + String.join(", ", params) + ")");
        w.indent();
        var result = cg.intrinsics.call(this, callee, params, argTypes, mono(fn.ret), null);
        if (result != null && !isUnit(mono(fn.ret))) {
            w.line("do return " + result + " end");
        } else if (result != null && !result.equals("nil")) {
            w.line("local _ = " + result);
        }
        w.dedent();
        w.line("end");
    }

    Ty mono(Ty t) {
        return cg.mono(t, subst);
    }

    Ty typeOf(Expr e) {
        var t = body.types.get(e);
        return t == null ? Types.ERROR : mono(t);
    }

    String tmp() {
        return "t_" + (++temps);
    }

    private String declareName(Local local) {
        return declareName(local, false);
    }

    private String declareName(Local local, boolean fresh) {
        var base = local.name.startsWith("{") ? "p" : Codegen.sanitize(local.name);
        if (base.isEmpty() || Character.isDigit(base.charAt(0))) base = "v" + base;
        var name = LUA_RESERVED.contains(base) || base.matches("t_[0-9]+") ? base + "_" : base;
        if (fresh && usedNames.contains(name)) {
            var n = 2;
            while (usedNames.contains(name + "_" + n)) n++;
            name = name + "_" + n;
        }
        usedNames.add(name);
        names.put(local, name);
        return name;
    }

    private String stableValue(String v) {
        if (v.matches("t_[0-9]+")) return v;
        var t = tmp();
        w.line("local " + t + " = " + v);
        return t;
    }

    String nameOf(Local local) {
        var name = names.get(local);
        return name == null ? declareName(local) : name;
    }

    private String readLocal(Local local) {
        var name = nameOf(local);
        return cells.contains(local) ? name + "[1]" : name;
    }

    private void findCells(Block block) {
        new CellFinder().block(block);
    }

    private void findCellsIn(Expr e) {
        new CellFinder().expr(e);
    }

    private final class CellFinder {
        void block(Block b) {
            for (var s : b.stmts()) {
                if (s instanceof LetStmt ls) {
                    if (ls.init() != null) expr(ls.init());
                    if (ls.els() != null) block(ls.els());
                } else if (s instanceof ExprStmt es) {
                    expr(es.expr());
                }
            }
            if (b.tail() != null) expr(b.tail());
        }

        void expr(@Nullable Expr e) {
            if (e == null) return;
            if (e instanceof RefExpr re && re.mut()) mark(re.expr());
            if (e instanceof CompoundAssignExpr ca && !"builtin".equals(body.extra.get(ca)) && !inlinableOperator(ca)) mark(ca.target());
            if (e instanceof MethodCallExpr mc) {
                var adj = body.adjust.get(mc.receiver());
                if (adj != null && !adj.isEmpty() && adj.get(adj.size() - 1).kind() == AdjustKind.BORROW_MUT && !inlinableMutator(mc)) {
                    mark(mc.receiver());
                }
            }
            for (var child : children(e)) expr(child);
            if (e instanceof BlockExpr be) block(be.block());
            if (e instanceof IfExpr ie) {
                block(ie.then());
                expr(ie.els());
            }
            if (e instanceof MatchExpr me) {
                for (var arm : me.arms()) {
                    expr(arm.guard());
                    expr(arm.body());
                }
            }
            if (e instanceof WhileExpr we) block(we.body());
            if (e instanceof LoopExpr le) block(le.body());
            if (e instanceof ForExpr fe) block(fe.body());
            if (e instanceof ClosureExpr ce) expr(ce.body());
        }

        private void mark(Expr place) {
            var p = place;
            while (p instanceof ParenExpr pe) p = pe.expr();
            if (p instanceof PathExpr pe && body.res.get(pe) instanceof Local local && !cg.isTable(mono(local.type))) {
                cells.add(local);
            }
        }
    }

    private boolean inlinableOperator(CompoundAssignExpr ca) {
        var callee = body.callees.get(ca);
        if (callee == null) return true;
        var resolved = resolve(callee);
        var intrinsic = resolved == null ? null : resolved.fn().intrinsic;
        return "string_push_str".equals(intrinsic) || "string_push".equals(intrinsic);
    }

    private boolean inlinableMutator(MethodCallExpr mc) {
        var callee = body.callees.get(mc);
        if (callee == null) return false;
        var intrinsic = callee.fn().intrinsic;
        return intrinsic != null && Intrinsics.INLINE_MUTATORS.contains(intrinsic);
    }

    static List<Expr> children(Expr e) {
        var out = new ArrayList<Expr>();
        if (e instanceof UnaryExpr u) out.add(u.expr());
        if (e instanceof RefExpr r) out.add(r.expr());
        if (e instanceof BinaryExpr b) {
            out.add(b.left());
            out.add(b.right());
        }
        if (e instanceof AssignExpr a) {
            out.add(a.target());
            out.add(a.value());
        }
        if (e instanceof CompoundAssignExpr a) {
            out.add(a.target());
            out.add(a.value());
        }
        if (e instanceof CastExpr c) out.add(c.expr());
        if (e instanceof CallExpr c) {
            out.add(c.callee());
            out.addAll(c.args());
        }
        if (e instanceof MethodCallExpr m) {
            out.add(m.receiver());
            out.addAll(m.args());
        }
        if (e instanceof FieldExpr f) out.add(f.expr());
        if (e instanceof IndexExpr i) {
            out.add(i.expr());
            out.add(i.index());
        }
        if (e instanceof IfExpr i) out.add(i.cond());
        if (e instanceof LetExpr l) out.add(l.expr());
        if (e instanceof MatchExpr m) out.add(m.scrutinee());
        if (e instanceof WhileExpr wh) out.add(wh.cond());
        if (e instanceof ForExpr f) out.add(f.iter());
        if (e instanceof BreakExpr b && b.value() != null) out.add(b.value());
        if (e instanceof ReturnExpr r && r.value() != null) out.add(r.value());
        if (e instanceof TupleExpr t) out.addAll(t.elems());
        if (e instanceof ArrayExpr a) out.addAll(a.elems());
        if (e instanceof ArrayRepeatExpr a) {
            out.add(a.elem());
            out.add(a.count());
        }
        if (e instanceof StructExpr s) {
            for (var f : s.fields()) out.add(f.value());
            if (s.base() != null) out.add(s.base());
        }
        if (e instanceof RangeExpr r) {
            if (r.lo() != null) out.add(r.lo());
            if (r.hi() != null) out.add(r.hi());
        }
        if (e instanceof TryExpr t) out.add(t.expr());
        if (e instanceof ParenExpr p) out.add(p.expr());
        if (e instanceof FormatMacro f) {
            if (f.target() != null) out.add(f.target());
            out.addAll(f.args());
        }
        if (e instanceof VecMacro v) {
            out.addAll(v.elems());
            if (v.repeatElem() != null) out.add(v.repeatElem());
            if (v.repeatCount() != null) out.add(v.repeatCount());
        }
        if (e instanceof AssertMacro a) {
            out.addAll(a.operands());
            if (a.message() != null) out.add(a.message());
        }
        if (e instanceof MatchesMacro m) {
            out.add(m.expr());
            if (m.guard() != null) out.add(m.guard());
        }
        if (e instanceof DbgMacro d) out.addAll(d.args());
        return out;
    }

    private void at(Expr e) {
        if (!inst.fn().std) w.sourceLine = cg.diag.line(e.start());
    }

    private void atStmt(Stmt s) {
        if (!inst.fn().std) w.sourceLine = cg.diag.line(s.start());
    }

    static boolean isUnit(Ty t) {
        return t instanceof TupleTy tt && tt.elems().isEmpty();
    }

    static boolean isNever(Ty t) {
        return t instanceof Prim p && p.kind() == PrimKind.NEVER;
    }

    private static boolean simple(String e) {
        if (e.isEmpty()) return true;
        if (e.equals("nil") || e.equals("true") || e.equals("false")) return true;
        if (e.matches("-?[0-9.eE+]+")) return true;
        if (e.matches("[A-Za-z_][A-Za-z0-9_]*")) return true;
        return e.startsWith("\"") && e.endsWith("\"") && !e.substring(1, e.length() - 1).contains("\"");
    }

    String spill(String e) {
        if (simple(e)) return e;
        var t = tmp();
        w.line("local " + t + " = " + e);
        return t;
    }

    @Nullable String blockValue(Block b, boolean wantValue) {
        frames.add(new ArrayList<>());
        var value = blockValueInScope(b, wantValue);
        var frame = frames.remove(frames.size() - 1);
        if (!frame.isEmpty()) {
            if (value != null && !simple(value)) value = spill(value);
            emitDrops(frame);
        }
        return value;
    }

    private @Nullable String blockValueInScope(Block b, boolean wantValue) {
        for (var s : b.stmts()) stmt(s);
        var tail = b.tail();
        if (tail == null) return null;
        at(tail);
        if (!wantValue) {
            exprStmt(tail);
            return null;
        }
        var t = typeOf(tail);
        if (isUnit(t) || isNever(t)) {
            exprStmt(tail);
            return null;
        }
        return expr(tail);
    }

    private @Nullable String scopedBlock(Block b, Ty type) {
        var wantValue = !isUnit(type) && !isNever(type);
        String result = null;
        if (wantValue) {
            result = tmp();
            w.line("local " + result);
        }
        w.line("do");
        w.indent();
        var value = blockValue(b, wantValue);
        if (wantValue && value != null) w.line(result + " = " + value);
        w.dedent();
        w.line("end");
        return result;
    }

    private void stmt(Stmt s) {
        atStmt(s);
        if (s instanceof LetStmt ls) {
            letStmt(ls);
        } else if (s instanceof ExprStmt es) {
            var mark = w.mark();
            exprStmt(es.expr());
            if (w.declaredSince(mark)) w.wrapSince(mark);
        }
    }

    private void letStmt(LetStmt ls) {
        var init = ls.init();
        var pat = ls.pat();
        if (init == null) {
            declarePatternNames(pat);
            return;
        }
        var mark = w.mark();
        var value = exprMove(init);
        if (ls.els() == null && pat instanceof BindPat bp0 && bp0.sub() == null && body.bindings.get(bp0) != null && w.declaredSince(mark)) {
            var local = body.bindings.get(bp0);
            if (local != null) {
                var name = declareName(local, true);
                w.wrapSince(mark, "local " + name, name + " = " + (cells.contains(local) ? "{" + value + "}" : value));
                track(local);
                return;
            }
        }
        var els = ls.els();
        if (els != null) {
            var v = spill(value);
            var cond = patternTest(pat, v, typeOf(init));
            w.line("if not (" + cond + ") then");
            w.indent();
            blockValue(els, false);
            w.dedent();
            w.line("end");
            bindPattern(pat, v, null);
            return;
        }
        if (pat instanceof BindPat bp && bp.sub() == null && body.bindings.get(bp) != null) {
            var local = body.bindings.get(bp);
            if (local == null) return;
            var name = declareName(local);
            if (cells.contains(local)) {
                w.line("local " + name + " = {" + value + "}");
            } else {
                w.line("local " + name + " = " + value);
            }
            track(local);
            return;
        }
        if (pat instanceof WildPat) {
            if (!simple(value)) w.line("local _ = " + value);
            return;
        }
        var v = spill(value);
        bindPattern(pat, v, null);
    }

    private void declarePatternNames(Pat pat) {
        if (pat instanceof BindPat bp) {
            var local = body.bindings.get(bp);
            if (local != null) {
                var name = declareName(local);
                w.line(cells.contains(local) ? "local " + name + " = {}" : "local " + name);
            }
        } else if (pat instanceof TuplePat tp) {
            for (var e : tp.elems()) declarePatternNames(e);
        }
    }

    void exprStmt(Expr e) {
        at(e);
        var x = e;
        while (x instanceof ParenExpr p) x = p.expr();
        if (x instanceof IfExpr ie) {
            ifExpr(ie, false);
        } else if (x instanceof MatchExpr me) {
            match(me, false);
        } else if (x instanceof BlockExpr be && be.label() == null) {
            w.line("do");
            w.indent();
            blockValue(be.block(), false);
            w.dedent();
            w.line("end");
        } else if (x instanceof WhileExpr || x instanceof LoopExpr || x instanceof ForExpr || x instanceof AssignExpr
            || x instanceof CompoundAssignExpr || x instanceof BreakExpr || x instanceof ContinueExpr || x instanceof ReturnExpr
            || x instanceof LetExpr) {
            expr(x);
        } else {
            var v = expr(x);
            if (!simple(v) && (v.endsWith(")") || v.endsWith("]"))) {
                if (v.endsWith(")") && isCallExpr(v)) {
                    w.line(v);
                } else {
                    w.line("local _ = " + v);
                }
            }
        }
    }

    private static boolean isCallExpr(String v) {
        if (v.startsWith("(")) return false;
        var depth = 0;
        for (var i = v.length() - 1; i >= 0; i--) {
            var c = v.charAt(i);
            if (c == ')') depth++;
            if (c == '(') {
                depth--;
                if (depth == 0) {
                    var before = v.substring(0, i);
                    return before.matches("[A-Za-z_][A-Za-z0-9_.\\[\\]\"]*") || before.endsWith("]") || before.endsWith(")");
                }
            }
        }
        return false;
    }

    String exprMove(Expr e) {
        var v = expr(e);
        var t = typeOf(e);
        if (cg.isCopyTable(t) && isPlaceExpr(e) && !hasAdjust(e)) return cg.copyOf(t, v);
        return v;
    }

    private boolean hasAdjust(Expr e) {
        var adj = body.adjust.get(e);
        return adj != null && !adj.isEmpty();
    }

    private static boolean isPlaceExpr(Expr e) {
        var x = e;
        while (x instanceof ParenExpr p) x = p.expr();
        return x instanceof PathExpr || x instanceof FieldExpr || x instanceof IndexExpr || (x instanceof UnaryExpr u && u.op() == UnOp.DEREF);
    }

    String expr(Expr e) {
        dan200.computercraft.core.lang.Languages.checkCancelled();
        var adj = body.adjust.get(e);
        if (adj != null && !adj.isEmpty()) {
            var last = adj.get(adj.size() - 1);
            if (last.kind() == AdjustKind.BORROW_MUT) return mutRef(e, adj.subList(0, adj.size() - 1));
            var v = rawExpr(e);
            var t = typeOf(e);
            for (var a : adj) {
                v = a.kind() == AdjustKind.UNSIZE_DYN ? unsize(e, v, a) : applyAdjust(v, t, a);
                t = mono(a.target());
            }
            return v;
        }
        return rawExpr(e);
    }

    private String applyAdjust(String v, Ty from, Adjust a) {
        switch (a.kind()) {
            case DEREF:
                return deref(v, from);
            case OVERLOADED_DEREF: {
                var callee = a.callee();
                if (callee == null) return v;
                return callFn(callee, List.of(v), List.of(new RefTy(from, false)), mono(new RefTy(a.target(), false)), null);
            }
            case BORROW:
                return v;
            case UNSIZE_ARRAY:
                return "rt.view(" + v + ")";
            case UNSIZE_DYN:
                return v;
            case NEVER:
            case FN_TO_PTR:
            default:
                return v;
        }
    }

    String deref(String v, Ty type) {
        if (type instanceof RefTy rt) {
            if (rt.mut() && !cg.isTable(rt.inner())) return "rt.get(" + v + ")";
            return v;
        }
        return v;
    }

    private String mutRef(Expr e, List<Adjust> derefs) {
        var place = place(e);
        var t = typeOf(e);
        for (var a : derefs) {
            if (a.kind() == AdjustKind.DEREF) {
                place = derefPlace(place, t);
            } else if (a.kind() == AdjustKind.OVERLOADED_DEREF) {
                var callee = a.callee();
                var value = place.read();
                if (callee != null) {
                    var mutCallee = derefMut(callee, t);
                    value = callFn(mutCallee, List.of(cg.isTable(t) ? value : place.ref()), List.of(new RefTy(t, true)), new RefTy(mono(a.target()), true), null);
                }
                var target = mono(a.target());
                place = cg.isTable(target) ? Place.table(value) : Place.ref(value);
            } else if (a.kind() == AdjustKind.UNSIZE_ARRAY) {
                place = Place.table("rt.view(" + place.read() + ")");
            }
            t = mono(a.target());
        }
        return cg.isTable(t) ? place.read() : place.ref();
    }

    private Callee derefMut(Callee deref, Ty t) {
        var trait = ck.langTraitOrNull("deref_mut");
        if (trait == null) return deref;
        var method = trait.methods.get("deref_mut");
        return method == null ? deref : new Callee(method, List.of(t), CalleeKind.OPERATOR);
    }

    private String rawExpr(Expr e) {
        at(e);
        if (e instanceof LitExpr lit) return literal(lit);
        if (e instanceof ParenExpr p) return expr(p.expr());
        if (e instanceof PathExpr pe) return pathExpr(pe);
        if (e instanceof BlockExpr be) return blockExpr(be);
        if (e instanceof IfExpr ie) return orNil(ifExpr(ie, true));
        if (e instanceof MatchExpr me) return orNil(match(me, true));
        if (e instanceof BinaryExpr be) return binary(be);
        if (e instanceof UnaryExpr ue) return unary(ue);
        if (e instanceof RefExpr re) return refExpr(re);
        if (e instanceof CallExpr ce) return call(ce);
        if (e instanceof MethodCallExpr mc) return methodCall(mc);
        if (e instanceof FieldExpr fe) return place(fe).read();
        if (e instanceof IndexExpr ie) return index(ie);
        if (e instanceof AssignExpr ae) {
            assign(ae);
            return "nil";
        }
        if (e instanceof CompoundAssignExpr ca) {
            compoundAssign(ca);
            return "nil";
        }
        if (e instanceof TupleExpr te) return tuple(te);
        if (e instanceof ArrayExpr ae) return array(ae);
        if (e instanceof ArrayRepeatExpr ar) return arrayRepeat(ar);
        if (e instanceof StructExpr se) return structLit(se);
        if (e instanceof RangeExpr re) return range(re);
        if (e instanceof CastExpr ce) return cast(ce);
        if (e instanceof ClosureExpr ce) return closure(ce);
        if (e instanceof WhileExpr we) {
            whileLoop(we);
            return "nil";
        }
        if (e instanceof LoopExpr le) return orNil(loop(le));
        if (e instanceof ForExpr fe) {
            forLoop(fe);
            return "nil";
        }
        if (e instanceof BreakExpr be) {
            breakExpr(be);
            return "nil";
        }
        if (e instanceof ContinueExpr ce) {
            continueExpr(ce);
            return "nil";
        }
        if (e instanceof ReturnExpr re) {
            returnExpr(re);
            return "nil";
        }
        if (e instanceof TryExpr te) return tryExpr(te);
        if (e instanceof FormatMacro fm) return cg.intrinsics.formatMacro(this, fm);
        if (e instanceof VecMacro vm) return vecMacro(vm);
        if (e instanceof AssertMacro am) {
            cg.intrinsics.assertMacro(this, am);
            return "nil";
        }
        if (e instanceof MatchesMacro mm) return matchesMacro(mm);
        if (e instanceof DbgMacro dm) return cg.intrinsics.dbgMacro(this, dm);
        if (e instanceof LetExpr le) return letCondition(le);
        return "nil";
    }

    private static String orNil(@Nullable String v) {
        return v == null ? "nil" : v;
    }

    private String literal(LitExpr lit) {
        switch (lit.kind()) {
            case INT: {
                var value = lit.intVal();
                if (value.abs().bitLength() > 53) return "rt.bigint(\"" + value + "\")";
                return Intrinsics.number(value.doubleValue());
            }
            case FLOAT:
                if (typeOf(lit) instanceof Prim p && p.kind() == PrimKind.F32) return Intrinsics.number((double) (float) lit.floatVal());
                return Intrinsics.number(lit.floatVal());
            case STR:
                return Intrinsics.luaString(lit.strVal());
            case BYTE_STR: {
                var parts = new StringBuilder("{n = " + lit.strVal().length());
                for (var i = 0; i < lit.strVal().length(); i++) parts.append(", ").append((int) lit.strVal().charAt(i));
                return parts.append("}").toString();
            }
            case CHAR:
                return Intrinsics.luaString(lit.strVal());
            case BYTE:
                return lit.intVal().toString();
            case BOOL:
                return lit.boolVal() ? "true" : "false";
        }
        return "nil";
    }

    private String pathExpr(PathExpr pe) {
        var res = body.res.get(pe);
        if (res instanceof Local local) return readLocal(local);
        if (res instanceof ConstDef c) return cg.constant(c, List.of());
        if (res instanceof Solver.AssocConst ac) return assocConst(ac);
        if (res instanceof BodyChecker.TypedRes tr && tr.def() instanceof VariantDef v) {
            var args = new ArrayList<Ty>();
            for (var a : tr.args()) args.add(mono(a));
            var adtTy = new AdtTy(v.owner, args);
            if (v.kind == StructKind.TUPLE) return "F." + cg.instance(ck.res.ctorFor(v), args);
            return construct(v, adtTy, List.of());
        }
        if (res instanceof Callee callee) {
            return fnValue(callee);
        }
        return "nil";
    }

    private String assocConst(Solver.AssocConst ac) {
        var args = new ArrayList<Ty>();
        for (var a : ac.typeArgs()) args.add(mono(a));
        if (ac.trait() != null) {
            var self = args.get(0);
            var infer = new Infer();
            var traitArgs = args.subList(1, args.size());
            var r = cg.solver.solve(new TraitRef(ac.trait(), self, traitArgs), Checker.ParamEnv.EMPTY, infer, Solver.IGNORE);
            var source = r.source();
            if (source != null && source.impl() != null) {
                var konst = source.impl().consts.get(ac.def().name);
                if (konst != null) return cg.constant(konst, infer.resolveAll(source.implArgs()));
            }
            return cg.constant(ac.def(), args);
        }
        return cg.constant(ac.def(), args);
    }

    String fnValue(Callee callee) {
        var resolved = resolve(callee);
        if (resolved == null) return "nil";
        return "F." + cg.instance(resolved.fn(), resolved.typeArgs());
    }

    @Nullable Callee resolve(Callee callee) {
        var args = new ArrayList<Ty>();
        for (var a : callee.typeArgs()) args.add(mono(a));
        var fn = callee.fn();
        if (fn.trait != null && fn.kind == FnKind.TRAIT_METHOD) {
            var resolved = cg.solver.resolveTraitMethod(fn, args);
            if (resolved == null) return new Callee(fn, args, CalleeKind.FN);
            if (resolved.kind() == CalleeKind.DYN) return resolved;
            return resolved;
        }
        return new Callee(fn, args, callee.kind());
    }

    private String blockExpr(BlockExpr be) {
        var t = typeOf(be);
        if (be.label() != null) {
            var result = isUnit(t) || isNever(t) ? null : tmp();
            if (result != null) w.line("local " + result);
            var ctx = new LoopCtx(be.label(), "brk_" + (++temps), "cont_" + temps, result, true);
            ctx.frameDepth = frames.size();
            loops.add(ctx);
            w.line("do");
            w.indent();
            var value = blockValue(be.block(), result != null);
            if (result != null && value != null) w.line(result + " = " + value);
            w.dedent();
            w.line("end");
            loops.remove(loops.size() - 1);
            w.line("::" + ctx.breakLabel + "::");
            return orNil(result);
        }
        if (be.block().stmts().isEmpty() && be.block().tail() != null) {
            var tail = be.block().tail();
            if (tail != null) return expr(tail);
        }
        return orNil(scopedBlock(be.block(), t));
    }

    private @Nullable String ifExpr(IfExpr ie, boolean wantValue) {
        var t = typeOf(ie);
        var result = wantValue && !isUnit(t) && !isNever(t) ? tmp() : null;
        if (result != null) w.line("local " + result);
        ifChain(ie, result);
        return result;
    }

    private void ifChain(IfExpr ie, @Nullable String result) {
        var cond = ie.cond();
        if (containsLet(cond)) {
            w.line("do");
            w.indent();
            var test = condition(cond);
            w.line("if " + test + " then");
            w.indent();
            bindCondition(cond);
            var v = blockValue(ie.then(), result != null);
            if (result != null && v != null) w.line(result + " = " + v);
            w.dedent();
            var els = ie.els();
            if (els != null) {
                w.line("else");
                w.indent();
                elseBranch(els, result);
                w.dedent();
            }
            w.line("end");
            w.dedent();
            w.line("end");
            return;
        }
        var test = expr(cond);
        w.line("if " + test + " then");
        w.indent();
        var v = blockValue(ie.then(), result != null);
        if (result != null && v != null) w.line(result + " = " + v);
        w.dedent();
        var els = ie.els();
        if (els != null) {
            w.line("else");
            w.indent();
            elseBranch(els, result);
            w.dedent();
        }
        w.line("end");
    }

    private void elseBranch(Expr els, @Nullable String result) {
        if (els instanceof IfExpr nested) {
            ifChain(nested, result);
        } else if (els instanceof BlockExpr be) {
            var v = blockValue(be.block(), result != null);
            if (result != null && v != null) w.line(result + " = " + v);
        } else {
            var v = expr(els);
            if (result != null) w.line(result + " = " + v);
        }
    }

    static boolean containsLet(Expr e) {
        if (e instanceof LetExpr) return true;
        return e instanceof BinaryExpr be && be.op() == BinOp.AND && (containsLet(be.left()) || containsLet(be.right()));
    }

    private String condition(Expr cond) {
        if (cond instanceof LetExpr le) {
            var value = spill(exprMove(le.expr()));
            letValues.put(le, value);
            return patternTest(le.pat(), value, typeOf(le.expr()));
        }
        if (cond instanceof BinaryExpr be && be.op() == BinOp.AND && containsLet(be)) {
            var ok = tmp();
            w.line("local " + ok + " = false");
            conditionInto(be, ok);
            return ok;
        }
        return expr(cond);
    }

    private final Map<LetExpr, String> letValues = new IdentityHashMap<>();

    private void conditionInto(Expr cond, String ok) {
        var parts = new ArrayList<Expr>();
        flattenAnd(cond, parts);
        var depth = 0;
        for (var part : parts) {
            if (part instanceof LetExpr le) {
                var value = spill(exprMove(le.expr()));
                letValues.put(le, value);
                w.line("if " + patternTest(le.pat(), value, typeOf(le.expr())) + " then");
                w.indent();
                bindPattern(le.pat(), value, null);
            } else {
                w.line("if " + expr(part) + " then");
                w.indent();
            }
            depth++;
        }
        w.line(ok + " = true");
        for (var i = 0; i < depth; i++) {
            w.dedent();
            w.line("end");
        }
    }

    private static void flattenAnd(Expr e, List<Expr> out) {
        if (e instanceof BinaryExpr be && be.op() == BinOp.AND) {
            flattenAnd(be.left(), out);
            flattenAnd(be.right(), out);
        } else {
            out.add(e);
        }
    }

    private void bindCondition(Expr cond) {
        if (cond instanceof LetExpr le) {
            var value = letValues.get(le);
            if (value != null) bindPattern(le.pat(), value, null);
        } else if (cond instanceof BinaryExpr be && be.op() == BinOp.AND) {
            var parts = new ArrayList<Expr>();
            flattenAnd(be, parts);
            for (var part : parts) {
                if (part instanceof LetExpr le) {
                    var value = letValues.get(le);
                    if (value != null) bindPattern(le.pat(), value, null);
                }
            }
        }
    }

    private String letCondition(LetExpr le) {
        var value = spill(exprMove(le.expr()));
        letValues.put(le, value);
        return "(" + patternTest(le.pat(), value, typeOf(le.expr())) + ")";
    }

    private String binary(BinaryExpr be) {
        var op = be.op();
        if (op == BinOp.AND || op == BinOp.OR) {
            var left = expr(be.left());
            var mark = w.mark();
            var right = expr(be.right());
            if (w.grewSince(mark)) {
                var result = tmp();
                w.insert(mark, "local " + result + " = " + left);
                w.insert(mark + 1, "if " + (op == BinOp.AND ? result : "not " + result) + " then");
                w.line(result + " = " + right);
                w.line("end");
                return result;
            }
            return "(" + left + (op == BinOp.AND ? " and " : " or ") + right + ")";
        }
        var callee = body.callees.get(be);
        if ("builtin".equals(body.extra.get(be)) || callee == null) {
            var operands = operands(List.of(be.left(), be.right()));
            var lt = derefType(typeOf(be.left()));
            var rt = derefType(typeOf(be.right()));
            var l = derefValue(operands.get(0), typeOf(be.left()));
            var r = derefValue(operands.get(1), typeOf(be.right()));
            return cg.intrinsics.binary(op, l, r, lt, rt);
        }
        var operands = operands(List.of(be.left(), be.right()));
        if (op.isComparison()) {
            var lt = typeOf(be.left());
            var rt = typeOf(be.right());
            var l = operands.get(0);
            var r = operands.get(1);
            while (lt instanceof RefTy lref && rt instanceof RefTy rref) {
                l = deref(l, lt);
                r = deref(r, rt);
                lt = lref.inner();
                rt = rref.inner();
            }
            var eq = callFn(callee, List.of(l, r), List.of(new RefTy(lt, false), new RefTy(rt, false)), Types.BOOL, be);
            return op == BinOp.NE && !callee.fn().name.equals("ne") ? "not " + wrap(eq) : eq;
        }
        return callFn(callee, operands, List.of(typeOf(be.left()), typeOf(be.right())), typeOf(be), be);
    }

    static String wrap(String e) {
        return simple(e) || e.endsWith(")") && !e.startsWith("(") && isCallExpr(e) ? e : "(" + e + ")";
    }

    Ty derefType(Ty t) {
        var x = t;
        while (x instanceof RefTy rt) x = rt.inner();
        return x;
    }

    String derefValue(String v, Ty t) {
        var x = t;
        var out = v;
        while (x instanceof RefTy rt) {
            out = deref(out, x);
            x = rt.inner();
        }
        return out;
    }

    List<String> operands(List<Expr> es) {
        var out = new ArrayList<String>();
        for (var e : es) {
            var mark = w.mark();
            var v = exprMove(e);
            if (w.grewSince(mark)) {
                var insertAt = mark;
                for (var i = 0; i < out.size(); i++) {
                    var earlier = out.get(i);
                    if (!simple(earlier)) {
                        var t = tmp();
                        w.insert(insertAt++, "local " + t + " = " + earlier);
                        out.set(i, t);
                    }
                }
            }
            out.add(v);
        }
        return out;
    }

    private String unary(UnaryExpr ue) {
        var callee = body.callees.get(ue);
        if (ue.op() == UnOp.DEREF) {
            if (callee != null) {
                var t = typeOf(ue.expr());
                var v = expr(ue.expr());
                var r = callFn(callee, List.of(v), List.of(new RefTy(t, false)), new RefTy(typeOf(ue), false), ue);
                return deref(r, new RefTy(typeOf(ue), false));
            }
            return place(ue).read();
        }
        var t = typeOf(ue.expr());
        var v = derefValue(expr(ue.expr()), t);
        if (callee != null) return callFn(callee, List.of(v), List.of(derefType(t)), typeOf(ue), ue);
        return cg.intrinsics.unary(ue.op(), v, derefType(t));
    }

    private String refExpr(RefExpr re) {
        if (re.mut()) {
            var t = typeOf(re.expr());
            var place = place(re.expr());
            return cg.isTable(t) ? place.read() : place.ref();
        }
        var inner = re.expr();
        while (inner instanceof ParenExpr p) inner = p.expr();
        if (isPlaceExpr(inner)) return place(inner).read();
        return expr(re.expr());
    }

    private void assign(AssignExpr ae) {
        var extra = body.extra.get(ae);
        if ("discard".equals(extra)) {
            var v = expr(ae.value());
            if (!simple(v)) w.line("local _ = " + v);
            return;
        }
        if ("destructure".equals(extra) && ae.target() instanceof TupleExpr te) {
            var v = spill(exprMove(ae.value()));
            var targets = new ArrayList<String>();
            var values = new ArrayList<String>();
            for (var i = 0; i < te.elems().size(); i++) {
                var elem = te.elems().get(i);
                if (elem instanceof PathExpr pe && pe.path().isSingle() && pe.path().last().equals("_")) continue;
                values.add(v + "[" + (i + 1) + "]");
                targets.add(place(elem).write());
            }
            if (!targets.isEmpty()) w.line(String.join(", ", targets) + " = " + String.join(", ", values));
            return;
        }
        var target = ae.target();
        var t = typeOf(target);
        var value = exprMove(ae.value());
        var bare = target;
        while (bare instanceof ParenExpr pe) bare = pe.expr();
        if (bare instanceof PathExpr pe && body.res.get(pe) instanceof Local local && tracked.contains(local)) {
            value = spill(value);
            w.line(cg.dropFn(mono(local.type)) + "(" + readLocal(local) + ")");
        }
        var place = place(target);
        if (place.kind == Place.Kind.TABLE && cg.isTable(t)) {
            w.line("rt.replace(" + place.read() + ", " + value + ")");
            return;
        }
        w.line(place.write() + " = " + value);
    }

    private void compoundAssign(CompoundAssignExpr ca) {
        var callee = body.callees.get(ca);
        var target = ca.target();
        var t = typeOf(target);
        if ("builtin".equals(body.extra.get(ca)) || callee == null) {
            var place = place(target);
            var placeType = t;
            while (placeType instanceof RefTy rt) {
                place = derefPlace(place, placeType);
                placeType = rt.inner();
            }
            var stable = place.stable(this);
            var rhs = derefValue(exprMove(ca.value()), typeOf(ca.value()));
            var value = cg.intrinsics.binary(ca.op(), stable.read(), rhs, placeType, derefType(typeOf(ca.value())));
            w.line(stable.write() + " = " + value);
            return;
        }
        var resolvedOp = resolve(callee);
        var opIntrinsic = resolvedOp == null ? null : resolvedOp.fn().intrinsic;
        if ("string_push_str".equals(opIntrinsic) || "string_push".equals(opIntrinsic)) {
            var stable = place(target).stable(this);
            var placeType = t;
            while (placeType instanceof RefTy rt) {
                stable = derefPlace(stable, placeType).stable(this);
                placeType = rt.inner();
            }
            var rhs = derefValue(exprMove(ca.value()), typeOf(ca.value()));
            w.line(stable.write() + " = " + stable.read() + " .. " + rhs);
            return;
        }
        var place = place(target);
        var self = cg.isTable(t) ? place.read() : place.ref();
        var rhs = exprMove(ca.value());
        var call = callFn(callee, List.of(self, rhs), List.of(new RefTy(t, true), typeOf(ca.value())), Types.UNIT, ca);
        if (!call.equals("nil") && isCallExpr(call)) w.line(call);
    }

    private String cast(CastExpr ce) {
        if (hasAdjust(ce.expr()) && !(typeOf(ce) instanceof Prim)) return expr(ce.expr());
        var from = derefType(typeOf(ce.expr()));
        var to = typeOf(ce);
        var v = derefValue(expr(ce.expr()), typeOf(ce.expr()));
        return cg.intrinsics.cast(v, from, to);
    }

    static final class Place {
        enum Kind { LOCAL, CELL, FIELD, REF, TABLE, VALUE }

        final Kind kind;
        final String a;
        final String b;

        private Place(Kind kind, String a, String b) {
            this.kind = kind;
            this.a = a;
            this.b = b;
        }

        static Place local(String name) {
            return new Place(Kind.LOCAL, name, "");
        }

        static Place cell(String name) {
            return new Place(Kind.CELL, name, "");
        }

        static Place field(String table, String key) {
            return new Place(Kind.FIELD, table, key);
        }

        static Place ref(String ref) {
            return new Place(Kind.REF, ref, "");
        }

        static Place table(String value) {
            return new Place(Kind.TABLE, value, "");
        }

        static Place value(String value) {
            return new Place(Kind.VALUE, value, "");
        }

        String read() {
            return switch (kind) {
                case LOCAL, TABLE, VALUE -> a;
                case CELL -> a + "[1]";
                case FIELD -> index(a, b);
                case REF -> "rt.get(" + a + ")";
            };
        }

        String write() {
            return switch (kind) {
                case LOCAL -> a;
                case CELL -> a + "[1]";
                case FIELD -> index(a, b);
                case REF -> a + "[1][" + a + "[2]]";
                case TABLE, VALUE -> a;
            };
        }

        String ref() {
            return switch (kind) {
                case CELL -> "{" + a + ", 1}";
                case FIELD -> "{" + a + ", " + b + "}";
                case REF -> a;
                case LOCAL, TABLE, VALUE -> "{{" + a + "}, 1}";
            };
        }

        Place stable(FnGen gen) {
            if (kind == Kind.FIELD) return field(gen.spill(a), gen.spill(b));
            if (kind == Kind.REF) return ref(gen.spill(a));
            return this;
        }

        private static String index(String table, String key) {
            if (key.startsWith("\"") && key.endsWith("\"") && key.substring(1, key.length() - 1).matches("[A-Za-z_][A-Za-z0-9_]*")
                && !LUA_RESERVED.contains(key.substring(1, key.length() - 1))) {
                return table + "." + key.substring(1, key.length() - 1);
            }
            return table + "[" + key + "]";
        }
    }

    Place place(Expr e) {
        var x = e;
        while (x instanceof ParenExpr p) x = p.expr();
        at(x);
        var adj = body.adjust.get(x);
        if (x instanceof PathExpr pe && body.res.get(pe) instanceof Local local) {
            var base = cells.contains(local) ? Place.cell(nameOf(local)) : Place.local(nameOf(local));
            return adjustPlace(base, typeOf(x), adj);
        }
        if (x instanceof PathExpr pe && body.res.get(pe) instanceof ConstDef c && c.isStatic) {
            return Place.field("C", Intrinsics.luaString(cg.constant(c, List.of()).substring(2)));
        }
        if (x instanceof FieldExpr fe) {
            var baseTy = typeOf(fe.expr());
            var basePlace = place(fe.expr());
            var baseAdj = body.adjust.get(fe.expr());
            var t = baseTy;
            if (baseAdj != null) {
                for (var a : baseAdj) {
                    if (a.kind() == AdjustKind.DEREF) {
                        basePlace = derefPlace(basePlace, t);
                    } else if (a.kind() == AdjustKind.OVERLOADED_DEREF) {
                        var callee = a.callee();
                        var v = basePlace.read();
                        if (callee != null) v = callFn(callee, List.of(v), List.of(new RefTy(t, false)), new RefTy(mono(a.target()), false), null);
                        basePlace = Place.table(deref(v, new RefTy(mono(a.target()), false)));
                    }
                    t = mono(a.target());
                }
            }
            var field = body.fields.get(fe);
            var table = basePlace.read();
            String key;
            if (field instanceof Integer i) {
                key = Integer.toString(i + 1);
            } else if (field instanceof FieldDef f) {
                key = fieldKey(t, f.name);
            } else {
                key = "nil";
            }
            return adjustPlace(Place.field(table, key), typeOf(x), adj);
        }
        if (x instanceof IndexExpr ie && "builtin".equals(body.extra.get(ie))) {
            var baseTy = typeOf(ie.expr());
            var base = derefValue(place(ie.expr()).read(), baseTy);
            var t = derefType(baseTy);
            var index = expr(ie.index());
            if (t instanceof SliceTy) {
                var s = spill(base);
                return adjustPlace(Place.field(s + ".t", "rt.sidx(" + s + ", " + index + ")"), typeOf(x), adj);
            }
            var v = spill(base);
            return adjustPlace(Place.field(v, "rt.vidx(" + v + ", " + index + ")"), typeOf(x), adj);
        }
        if (x instanceof IndexExpr ie) {
            var callee = body.callees.get(ie);
            var resolvedIndex = callee == null ? null : resolve(callee);
            var indexIntrinsic = resolvedIndex == null ? null : resolvedIndex.fn().intrinsic;
            if ("slice_index".equals(indexIntrinsic) || "slice_index_mut".equals(indexIntrinsic)) {
                var baseTy = typeOf(ie.expr());
                var seqTy = derefType(baseTy);
                if (seqTy instanceof SliceTy || seqTy instanceof ArrayTy || seqTy instanceof AdtTy at && at.def().repr == Repr.VEC) {
                    var base = derefValue(place(ie.expr()).read(), baseTy);
                    var index = expr(ie.index());
                    var v = spill(base);
                    if (seqTy instanceof SliceTy) return Place.field(v + ".t", "rt.sidx(" + v + ", " + index + ")");
                    return Place.field(v, "rt.vidx(" + v + ", " + index + ")");
                }
            }
            if (callee != null) {
                var containerTy = typeOf(ie.expr());
                var baseAdj = body.adjust.get(ie.expr());
                var t = containerTy;
                if (baseAdj != null && !baseAdj.isEmpty()) t = mono(baseAdj.get(baseAdj.size() - 1).target());
                var outputTy = typeOf(ie);
                var mutTrait = ck.langTraitOrNull("index_mut");
                var mutMethod = mutTrait == null ? null : mutTrait.methods.get("index_mut");
                var calleeArgs = new ArrayList<Ty>();
                for (var a : callee.typeArgs()) calleeArgs.add(mono(a));
                var container = expr(ie.expr());
                var indexValue = exprMove(ie.index());
                if (mutMethod != null && hasMutImpl(mutTrait, t, calleeArgs.size() > 1 ? calleeArgs.get(1) : Types.ERROR)) {
                    var r = callFn(new Callee(mutMethod, calleeArgs, CalleeKind.OPERATOR), List.of(container, indexValue),
                        List.of(new RefTy(t, true), typeOf(ie.index())), new RefTy(outputTy, true), ie);
                    return adjustPlace(cg.isTable(outputTy) ? Place.table(r) : Place.ref(spill(r)), typeOf(x), adj);
                }
                var r = callFn(callee, List.of(container, indexValue), List.of(new RefTy(t, false), typeOf(ie.index())), new RefTy(outputTy, false), ie);
                return adjustPlace(Place.value(r), typeOf(x), adj);
            }
        }
        if (x instanceof UnaryExpr ue && ue.op() == UnOp.DEREF) {
            var callee = body.callees.get(ue);
            var innerTy = typeOf(ue.expr());
            if (callee != null) {
                var target = typeOf(ue);
                var inner = place(ue.expr());
                var mutCallee = derefMut(callee, innerTy);
                if (mutCallee != callee && hasDerefMut(innerTy)) {
                    var r = callFn(mutCallee, List.of(cg.isTable(innerTy) ? inner.read() : inner.ref()), List.of(new RefTy(innerTy, true)), new RefTy(target, true), ue);
                    return adjustPlace(cg.isTable(target) ? Place.table(r) : Place.ref(spill(r)), typeOf(x), adj);
                }
                var r = callFn(callee, List.of(inner.read()), List.of(new RefTy(innerTy, false)), new RefTy(target, false), ue);
                return adjustPlace(Place.value(deref(r, new RefTy(target, false))), typeOf(x), adj);
            }
            var inner = place(ue.expr());
            return adjustPlace(derefPlace(inner, innerTy), typeOf(x), adj);
        }
        return Place.value(rawExprNoAdjust(x));
    }

    private String rawExprNoAdjust(Expr e) {
        return rawExpr(e);
    }

    private boolean hasMutImpl(@Nullable TraitDef mutTrait, Ty self, Ty index) {
        if (mutTrait == null) return false;
        var infer = new Infer();
        var r = cg.solver.solve(new TraitRef(mutTrait, self, List.of(index)), Checker.ParamEnv.EMPTY, infer, Solver.IGNORE);
        return r.outcome() == Solver.Outcome.YES;
    }

    private boolean hasDerefMut(Ty t) {
        var trait = ck.langTraitOrNull("deref_mut");
        if (trait == null) return false;
        var r = cg.solver.solve(new TraitRef(trait, t, List.of()), Checker.ParamEnv.EMPTY, new Infer(), Solver.IGNORE);
        return r.outcome() == Solver.Outcome.YES;
    }

    private Place adjustPlace(Place place, Ty t, @Nullable List<Adjust> adj) {
        return place;
    }

    Place derefPlace(Place ref, Ty type) {
        if (type instanceof RefTy rt) {
            if (cg.isTable(rt.inner())) return Place.table(ref.read());
            if (rt.mut()) return Place.ref(ref.read());
            return Place.value(ref.read());
        }
        return ref;
    }

    String fieldKey(Ty owner, String name) {
        if (owner instanceof AdtTy at && !at.def().isEnum()) {
            var variant = at.def().struct();
            if (variant.kind == StructKind.TUPLE) {
                try {
                    return Integer.toString(Integer.parseInt(name) + 1);
                } catch (NumberFormatException e) {
                    return Intrinsics.luaString(name);
                }
            }
        }
        return Intrinsics.luaString(name);
    }

    private String index(IndexExpr ie) {
        if ("builtin".equals(body.extra.get(ie))) {
            var v = place(ie).read();
            var t = typeOf(ie);
            return cg.isCopyTable(t) ? cg.copyOf(t, v) : v;
        }
        var callee = body.callees.get(ie);
        if (callee == null) return "nil";
        var resolvedIndex = resolve(callee);
        var indexIntrinsic = resolvedIndex == null ? null : resolvedIndex.fn().intrinsic;
        var seqTy = derefType(typeOf(ie.expr()));
        if ("slice_index".equals(indexIntrinsic)
            && (seqTy instanceof SliceTy || seqTy instanceof ArrayTy || seqTy instanceof AdtTy at && at.def().repr == Repr.VEC)) {
            var v = place(ie).read();
            var t = typeOf(ie);
            return cg.isCopyTable(t) ? cg.copyOf(t, v) : v;
        }
        var containerTy = typeOf(ie.expr());
        var baseAdj = body.adjust.get(ie.expr());
        var t = containerTy;
        if (baseAdj != null && !baseAdj.isEmpty()) t = mono(baseAdj.get(baseAdj.size() - 1).target());
        var container = expr(ie.expr());
        var indexValue = exprMove(ie.index());
        var outputTy = typeOf(ie);
        var r = callFn(callee, List.of(container, indexValue), List.of(new RefTy(t, false), typeOf(ie.index())), new RefTy(outputTy, false), ie);
        return deref(r, new RefTy(outputTy, false));
    }

    private String call(CallExpr ce) {
        var callee = body.callees.get(ce);
        if (callee == null) return "nil";
        if (callee.kind() == CalleeKind.CTOR) {
            var args = operands(ce.args());
            var fn = callee.fn();
            var variant = fn.ctor;
            if (variant == null) return "nil";
            var typeArgs = new ArrayList<Ty>();
            for (var a : callee.typeArgs()) typeArgs.add(mono(a));
            return construct(variant, new AdtTy(variant.owner, typeArgs), coerceArgs(ce.args(), args));
        }
        if (callee.kind() == CalleeKind.FN_VALUE) {
            var f = expr(ce.callee());
            var calleeTy = typeOf(ce.callee());
            var fv = callable(f, calleeTy);
            var args = operands(ce.args());
            return wrapCallee(fv) + "(" + String.join(", ", coerceArgs(ce.args(), args)) + ")";
        }
        var args = operands(ce.args());
        var argTypes = new ArrayList<Ty>();
        for (var a : ce.args()) argTypes.add(typeOf(a));
        return callFn(callee, coerceArgs(ce.args(), args), argTypes, typeOf(ce), ce);
    }

    private String callable(String v, Ty t) {
        var x = t;
        var out = v;
        while (true) {
            if (x instanceof RefTy rt) {
                out = deref(out, x);
                x = rt.inner();
            } else if (x instanceof AdtTy at && at.def().repr == Repr.RC && !at.args().isEmpty()) {
                out = out + "[1]";
                x = at.args().get(0);
            } else if (x instanceof AdtTy at && at.def().repr == Repr.BOX && !at.args().isEmpty()) {
                x = at.args().get(0);
            } else {
                break;
            }
        }
        if (x instanceof DynTy) return out + ".d";
        return out;
    }

    private static String wrapCallee(String f) {
        return simple(f) || f.matches("[A-Za-z_][A-Za-z0-9_.\\[\\]]*") ? f : "(" + f + ")";
    }

    private List<String> coerceArgs(List<Expr> args, List<String> values) {
        return values;
    }

    private String unsize(Expr e, String v, Adjust a) {
        var c = body.unsizeSources.get(e);
        if (c == null) return v;
        var target = mono(a.target());
        var dyn = dynOf(target);
        if (dyn == null) return v;
        if (target instanceof AdtTy at && ck.isAdt(at, "rc")) return "rt.rc_dyn(" + v + ", " + vtable(mono(c), dyn) + ")";
        return "{d = " + v + ", vt = " + vtable(mono(c), dyn) + "}";
    }

    private @Nullable DynTy dynOf(Ty t) {
        if (t instanceof DynTy d) return d;
        if (t instanceof RefTy rt) return dynOf(rt.inner());
        if (t instanceof AdtTy at && !at.args().isEmpty()) return dynOf(at.args().get(0));
        return null;
    }

    String vtable(Ty concrete, DynTy dyn) {
        var key = "vt:" + Codegen.typeKey(List.of(concrete, dyn));
        return cg.helper(key, name -> {
            var entries = new StringBuilder("H." + name + " = {");
            var traits = new ArrayList<TraitRef>();
            collectTraits(new TraitRef(dyn.trait().def(), concrete, dyn.trait().args()), traits);
            var seen = new HashSet<String>();
            for (var trait : traits) {
                for (var method : trait.def().methods.values()) {
                    if (method.selfKind == null || !seen.add(vtKey(method))) continue;
                    var args = new ArrayList<Ty>();
                    args.add(concrete);
                    args.addAll(trait.args());
                    for (var i = method.parentGenerics; i < method.generics.size(); i++) args.add(Types.ERROR);
                    var resolved = cg.solver.resolveTraitMethod(method, args);
                    if (resolved == null || resolved.kind() == CalleeKind.DYN) continue;
                    if (method.generics.size() > method.parentGenerics) continue;
                    entries.append(vtKey(method)).append(" = ").append(cg.methodRef(resolved, concrete)).append(", ");
                }
            }
            for (var extra : List.of("debug", "display")) {
                var trait = ck.langTraitOrNull(extra);
                if (trait == null || seen.contains("__" + extra)) continue;
                var r = cg.solver.solve(new TraitRef(trait, concrete, List.of()), Checker.ParamEnv.EMPTY, new Infer(), Solver.IGNORE);
                if (r.outcome() == Solver.Outcome.YES) {
                    entries.append("__").append(extra).append(" = ").append(cg.intrinsics.formatterFn(this, concrete, extra)).append(", ");
                }
            }
            entries.append("}");
            return entries.toString();
        });
    }

    String vtKey(FnDef method) {
        var trait = method.trait;
        if (trait != null && trait == ck.langTraitOrNull("debug")) return "__debug";
        if (trait != null && trait == ck.langTraitOrNull("display")) return "__display";
        return Codegen.sanitize(method.name);
    }

    private void collectTraits(TraitRef ref, List<TraitRef> out) {
        for (var existing : out) {
            if (existing.def() == ref.def()) return;
        }
        out.add(ref);
        for (var sup : ck.supertraitsOf(ref)) collectTraits(sup, out);
    }

    private String methodCall(MethodCallExpr mc) {
        var callee = body.callees.get(mc);
        if (callee == null) return "nil";
        var method = callee.fn();
        var receiverAdj = body.adjust.get(mc.receiver());
        var receiverTy = typeOf(mc.receiver());
        var selfTy = receiverTy;
        if (receiverAdj != null && !receiverAdj.isEmpty()) selfTy = mono(receiverAdj.get(receiverAdj.size() - 1).target());

        var intrinsic = method.intrinsic;
        if (intrinsic != null && Intrinsics.INLINE_MUTATORS.contains(intrinsic)) {
            var inline = cg.intrinsics.inlineMutator(this, mc, intrinsic);
            if (inline != null) return inline;
        }

        var all = new ArrayList<Expr>();
        all.add(mc.receiver());
        all.addAll(mc.args());
        var values = operands(all);
        var receiver = values.get(0);
        var args = new ArrayList<String>();
        args.add(receiver);
        args.addAll(coerceArgs(mc.args(), values.subList(1, values.size())));
        var argTypes = new ArrayList<Ty>();
        argTypes.add(selfTy);
        for (var a : mc.args()) argTypes.add(typeOf(a));
        return callFn(callee, args, argTypes, typeOf(mc), mc);
    }

    String callFn(Callee callee, List<String> args, List<Ty> argTypes, Ty retType, @Nullable Expr site) {
        var resolved = resolve(callee);
        if (resolved == null) return "nil";
        if (resolved.kind() == CalleeKind.DYN) {
            var self = spill(args.get(0));
            var rest = new ArrayList<String>();
            rest.add(self + ".d");
            rest.addAll(args.subList(1, args.size()));
            return self + ".vt." + vtKey(resolved.fn()) + "(" + String.join(", ", rest) + ")";
        }
        var fn = resolved.fn();
        if (fn.intrinsic != null || fn.luaName != null) {
            var r = cg.intrinsics.call(this, resolved, args, argTypes, retType, site);
            if (r != null) return r;
        }
        if (fn.ctor != null) return construct(fn.ctor, retType, args);
        if (fn.kind == FnKind.TRAIT_METHOD && !fn.hasDefault && fn.intrinsic == null) {
            return cg.intrinsics.builtinTraitMethod(this, fn, resolved.typeArgs(), args, argTypes, retType);
        }
        if (!args.isEmpty() && !argTypes.isEmpty() && cg.takesSlice(fn) && derefType(argTypes.get(0)) instanceof ArrayTy) {
            var fixed = new ArrayList<>(args);
            fixed.set(0, "rt.view(" + derefValue(args.get(0), argTypes.get(0)) + ")");
            return "F." + cg.instance(fn, resolved.typeArgs()) + "(" + String.join(", ", fixed) + ")";
        }
        return "F." + cg.instance(fn, resolved.typeArgs()) + "(" + String.join(", ", args) + ")";
    }

    String construct(VariantDef v, Ty adtTy, List<String> fields) {
        var adt = v.owner;
        if (adt.repr == Repr.OPTION) {
            if (v.name.equals("None")) return "nil";
            var payload = adtTy instanceof AdtTy at && !at.args().isEmpty() ? at.args().get(0) : Types.ERROR;
            var value = fields.isEmpty() ? "nil" : fields.get(0);
            return cg.optionBoxed(payload) ? "{" + value + "}" : value;
        }
        if (adt.isEnum()) {
            if (adt.isCLike()) return Long.toString(v.discriminant);
            var out = new StringBuilder("{tag = " + v.index);
            for (var i = 0; i < fields.size() && i < v.fields.size(); i++) {
                var f = v.fields.get(i);
                out.append(", ");
                if (v.kind == StructKind.NAMED) out.append(Intrinsics.luaKey(f.name)).append(" = ");
                out.append(fields.get(i));
            }
            return out.append("}").toString();
        }
        if (v.kind == StructKind.UNIT) return "{}";
        var out = new StringBuilder("{");
        for (var i = 0; i < fields.size() && i < v.fields.size(); i++) {
            if (i > 0) out.append(", ");
            if (v.kind == StructKind.NAMED) out.append(Intrinsics.luaKey(v.fields.get(i).name)).append(" = ");
            out.append(fields.get(i));
        }
        return out.append("}").toString();
    }

    private String tuple(TupleExpr te) {
        if (te.elems().isEmpty()) return "nil";
        var values = operands(te.elems());
        values = coerceArgs(te.elems(), values);
        return "{" + String.join(", ", values) + "}";
    }

    private String array(ArrayExpr ae) {
        var values = coerceArgs(ae.elems(), operands(ae.elems()));
        return "{n = " + values.size() + (values.isEmpty() ? "" : ", " + String.join(", ", values)) + "}";
    }

    private String arrayRepeat(ArrayRepeatExpr ar) {
        var value = exprMove(ar.elem());
        var count = expr(ar.count());
        var t = typeOf(ar.elem());
        if (cg.isTable(t)) return "rt.vrepeat_clone(" + value + ", " + count + ", " + cg.copyFn(t) + ")";
        return "rt.vrepeat(" + value + ", " + count + ")";
    }

    private String vecMacro(VecMacro vm) {
        var repeatElem = vm.repeatElem();
        var repeatCount = vm.repeatCount();
        if (repeatElem != null && repeatCount != null) {
            var value = exprMove(repeatElem);
            var count = expr(repeatCount);
            var t = typeOf(repeatElem);
            if (cg.isTable(t) || isStringOrValueClone(t)) {
                if (cg.isTable(t)) return "rt.vrepeat_clone(" + value + ", " + count + ", " + cg.intrinsics.cloneFn(this, t) + ")";
            }
            return "rt.vrepeat(" + value + ", " + count + ")";
        }
        var values = coerceArgs(vm.elems(), operands(vm.elems()));
        return "{n = " + values.size() + (values.isEmpty() ? "" : ", " + String.join(", ", values)) + "}";
    }

    private boolean isStringOrValueClone(Ty t) {
        return !cg.isTable(t);
    }

    private String structLit(StructExpr se) {
        var res = body.res.get(se);
        if (!(res instanceof BodyChecker.TypedRes tr) || !(tr.def() instanceof VariantDef v)) return "nil";
        var args = new ArrayList<Ty>();
        for (var a : tr.args()) args.add(mono(a));
        var adtTy = new AdtTy(v.owner, args);
        var written = new ArrayList<Expr>();
        for (var f : se.fields()) written.add(f.value());
        var values = coerceArgs(written, operands(written));
        var byName = new HashMap<String, String>();
        for (var i = 0; i < se.fields().size(); i++) byName.put(se.fields().get(i).name(), values.get(i));
        var base = se.base();
        String baseValue = null;
        if (base != null) baseValue = spill(exprMove(base));
        var fields = new ArrayList<String>();
        for (var f : v.fields) {
            var value = byName.get(f.name);
            if (value == null && baseValue != null) {
                var key = fieldKey(adtTy, f.name);
                value = v.owner.isEnum() || v.kind != StructKind.NAMED ? baseValue + "[" + key + "]" : Place.field(baseValue, key).read();
                var fieldTy = mono(Infer.subst(f.type, Infer.mapOf(v.owner.generics, args)));
                if (cg.isCopyTable(fieldTy)) value = cg.copyOf(fieldTy, value);
            }
            fields.add(value == null ? "nil" : value);
        }
        return construct(v, adtTy, fields);
    }

    private String range(RangeExpr re) {
        var lo = re.lo();
        var hi = re.hi();
        var parts = new ArrayList<Expr>();
        if (lo != null) parts.add(lo);
        if (hi != null) parts.add(hi);
        var values = operands(parts);
        if (lo != null && hi != null) {
            return re.inclusive() ? "{start = " + values.get(0) + ", [\"end\"] = " + values.get(1) + ", exhausted = false}"
                : "{start = " + values.get(0) + ", [\"end\"] = " + values.get(1) + "}";
        }
        if (lo != null) return "{start = " + values.get(0) + "}";
        if (hi != null) return re.inclusive() ? "{[\"end\"] = " + values.get(0) + ", inclusive = true}" : "{[\"end\"] = " + values.get(0) + "}";
        return "{}";
    }

    private String closure(ClosureExpr ce) {
        var def = body.closures.get(ce);
        var params = new ArrayList<String>();
        var patterns = new HashMap<Integer, String>();
        var cellParams = new ArrayList<String>();
        for (var i = 0; i < ce.params().size(); i++) {
            var pat = ce.params().get(i).pat();
            if (pat instanceof BindPat bp && bp.sub() == null && body.bindings.get(bp) != null) {
                var local = body.bindings.get(bp);
                if (local != null) {
                    var name = declareName(local);
                    params.add(name);
                    if (cells.contains(local)) cellParams.add(name);
                    continue;
                }
            }
            var p = tmp();
            params.add(p);
            patterns.put(i, p);
        }
        var renamed = new IdentityHashMap<Local, String>();
        if (ce.move() && def != null) {
            for (var local : def.captures) {
                if (ck.isCopy(mono(local.type)) && !cells.contains(local)) {
                    var copy = tmp();
                    var value = readLocal(local);
                    w.line("local " + copy + " = " + (cg.isCopyTable(mono(local.type)) ? cg.copyOf(mono(local.type), value) : value));
                    renamed.put(local, nameOf(local));
                    names.put(local, copy);
                }
            }
        }
        var fn = tmp();
        w.line("local " + fn);
        w.line(fn + " = function(" + String.join(", ", params) + ")");
        w.indent();
        for (var name : cellParams) w.line(name + " = {" + name + "}");
        for (var entry : patterns.entrySet()) {
            bindPattern(ce.params().get(entry.getKey()).pat(), entry.getValue(), null);
        }
        var savedLoops = new ArrayList<>(loops);
        loops.clear();
        var savedFrames = new ArrayList<>(frames);
        frames.clear();
        frames.add(new ArrayList<>());
        for (var i = 0; i < ce.params().size(); i++) {
            if (ce.params().get(i).pat() instanceof BindPat bp && bp.sub() == null && body.bindings.get(bp) != null) {
                var local = body.bindings.get(bp);
                if (local != null) track(local);
            }
        }
        var retTy = def == null ? Types.UNIT : mono(def.ret);
        var bodyExpr = ce.body();
        String result = null;
        if (bodyExpr instanceof BlockExpr be && be.label() == null) {
            result = blockValue(be.block(), !isUnit(retTy) && !isNever(retTy));
        } else {
            if (isUnit(retTy) || isNever(retTy)) {
                exprStmt(bodyExpr);
            } else {
                result = exprMove(bodyExpr);
            }
        }
        var paramFrame = frames.remove(frames.size() - 1);
        if (!paramFrame.isEmpty()) {
            if (result != null && !simple(result)) result = spill(result);
            emitDrops(paramFrame);
        }
        if (result != null) w.line("do return " + result + " end");
        frames.clear();
        frames.addAll(savedFrames);
        loops.clear();
        loops.addAll(savedLoops);
        w.dedent();
        w.line("end");
        names.putAll(renamed);
        return fn;
    }

    private String matchesMacro(MatchesMacro mm) {
        var v = spill(exprMove(mm.expr()));
        var test = patternTest(mm.pat(), v, typeOf(mm.expr()));
        var guard = mm.guard();
        if (guard == null) return "(" + test + ")";
        var result = tmp();
        w.line("local " + result + " = false");
        w.line("if " + test + " then");
        w.indent();
        bindPattern(mm.pat(), v, null);
        w.line(result + " = " + expr(guard));
        w.dedent();
        w.line("end");
        return result;
    }

    private String tryExpr(TryExpr te) {
        var kind = body.extra.get(te);
        var t = typeOf(te.expr());
        var v = spill(exprMove(te.expr()));
        if ("option".equals(kind)) {
            var payload = t instanceof AdtTy at && !at.args().isEmpty() ? at.args().get(0) : Types.ERROR;
            if (hasDrops(0)) {
                w.line("if " + v + " == nil then");
                w.indent();
                emitDropsFrom(0);
                w.line("return nil");
                w.dedent();
                w.line("end");
            } else {
                w.line("if " + v + " == nil then return nil end");
            }
            return cg.optionBoxed(payload) ? v + "[1]" : v;
        }
        var callee = body.callees.get(te);
        var err = v + "[1]";
        if (callee != null) {
            var errTy = t instanceof AdtTy at && at.args().size() == 2 ? at.args().get(1) : Types.ERROR;
            Ty retErr = Types.ERROR;
            var fnRet = mono(body.ret);
            if (fnRet instanceof AdtTy rt && rt.args().size() == 2) retErr = rt.args().get(1);
            err = callFn(callee, List.of(err), List.of(errTy), retErr, te);
        }
        if (hasDrops(0)) {
            w.line("if " + v + ".tag == 1 then");
            w.indent();
            var failure = spill("{tag = 1, " + err + "}");
            emitDropsFrom(0);
            w.line("return " + failure);
            w.dedent();
            w.line("end");
        } else {
            w.line("if " + v + ".tag == 1 then return {tag = 1, " + err + "} end");
        }
        return v + "[1]";
    }

    private void whileLoop(WhileExpr we) {
        var ctx = pushLoop(we.label(), null);
        var cond = we.cond();
        w.line("while true do");
        w.line("Y = Y + 1 if Y > 2048 then Y = 0 rt.yield() end");
        w.indent();
        w.line("do");
        w.indent();
        if (containsLet(cond)) {
            var test = condition(cond);
            w.line("if not (" + test + ") then break end");
            bindCondition(cond);
        } else {
            var test = expr(cond);
            w.line("if not " + wrap(test) + " then break end");
        }
        blockValue(we.body(), false);
        w.dedent();
        w.line("end");
        closeLoop(ctx);
    }

    private @Nullable String loop(LoopExpr le) {
        var t = typeOf(le);
        var result = isUnit(t) || isNever(t) ? null : tmp();
        if (result != null) w.line("local " + result);
        var ctx = pushLoop(le.label(), result);
        w.line("while true do");
        w.line("Y = Y + 1 if Y > 2048 then Y = 0 rt.yield() end");
        w.indent();
        w.line("do");
        w.indent();
        blockValue(le.body(), false);
        w.dedent();
        w.line("end");
        closeLoop(ctx);
        return result;
    }

    private LoopCtx pushLoop(@Nullable String label, @Nullable String result) {
        var id = ++temps;
        var ctx = new LoopCtx(label, "brk_" + id, "cont_" + id, result, false);
        ctx.frameDepth = frames.size();
        loops.add(ctx);
        return ctx;
    }

    private void closeLoop(LoopCtx ctx) {
        if (ctx.usedContinue) w.line("::" + ctx.continueLabel + "::");
        w.dedent();
        w.line("end");
        if (ctx.usedBreakLabel) w.line("::" + ctx.breakLabel + "::");
        loops.remove(ctx);
    }

    private void breakExpr(BreakExpr be) {
        var ctx = findLoop(be.label());
        var value = be.value();
        if (ctx == null) {
            w.line("do break end");
            return;
        }
        if (value != null) {
            var v = exprMove(value);
            if (ctx.result != null) {
                w.line(ctx.result + " = " + v);
            } else if (!simple(v)) {
                w.line("local _ = " + v);
            }
        }
        emitDropsFrom(ctx.frameDepth);
        var innermost = loops.get(loops.size() - 1) == ctx && !ctx.isBlock;
        if (innermost) {
            w.line("do break end");
        } else {
            ctx.usedBreakLabel = true;
            w.line("goto " + ctx.breakLabel);
        }
    }

    private void continueExpr(ContinueExpr ce) {
        var ctx = findLoop(ce.label());
        if (ctx == null) return;
        ctx.usedContinue = true;
        emitDropsFrom(ctx.frameDepth);
        w.line("goto " + ctx.continueLabel);
    }

    private @Nullable LoopCtx findLoop(@Nullable String label) {
        for (var i = loops.size() - 1; i >= 0; i--) {
            var ctx = loops.get(i);
            if (label == null ? !ctx.isBlock : label.equals(ctx.label)) return ctx;
        }
        return null;
    }

    private void returnExpr(ReturnExpr re) {
        var value = re.value();
        if (value == null) {
            emitDropsFrom(0);
            w.line("do return end");
            return;
        }
        var v = exprMove(value);
        if (hasDrops(0)) {
            if (!simple(v)) v = spill(v);
            emitDropsFrom(0);
        }
        w.line("do return " + v + " end");
    }

    private void forLoop(ForExpr fe) {
        var iter = fe.iter();
        var iterTy = typeOf(iter);
        var ctx = pushLoop(fe.label(), null);
        if (fastFor(fe, iter, iterTy)) {
            closeLoop(ctx);
            return;
        }
        loops.remove(ctx);
        var into = body.callees.get(fe);
        var nextCallee = body.extra.get(fe) instanceof Callee c ? c : null;
        var value = exprMove(iter);
        String it;
        if (into != null) {
            it = spill(callFn(into, List.of(value), List.of(iterTy), Types.ERROR, fe));
        } else {
            it = spill(value);
        }
        Ty iterType = iterTy;
        if (into != null) {
            var resolvedInto = resolve(into);
            if (resolvedInto != null) iterType = mono(resolvedInto.fn().ret instanceof ParamTy ? iterTy : Infer.subst(resolvedInto.fn().ret, Infer.mapOf(resolvedInto.fn().generics, resolvedInto.typeArgs())));
        }
        loops.add(ctx);
        var itemTy = forItemType(fe);
        var boxed = cg.optionBoxed(itemTy);
        w.line("while true do");
        w.line("Y = Y + 1 if Y > 2048 then Y = 0 rt.yield() end");
        w.indent();
        var nx = tmp();
        Ty nextTy = new AdtTy(ck.langAdt("option"), List.of(itemTy));
        var next = nextCallee == null ? "nil" : callFn(nextCallee, List.of(cg.isTable(iterType) ? it : "{{" + it + "}, 1}"), List.of(new RefTy(iterType, true)), nextTy, fe);
        w.line("local " + nx + " = " + next);
        w.line("if " + nx + " == nil then break end");
        w.line("do");
        w.indent();
        bindPattern(fe.pat(), boxed ? nx + "[1]" : nx, null);
        blockValue(fe.body(), false);
        w.dedent();
        w.line("end");
        closeLoop(ctx);
    }

    private Ty forItemType(ForExpr fe) {
        var t = body.patTypes.get(fe.pat());
        return t == null ? Types.ERROR : mono(t);
    }

    private boolean fastFor(ForExpr fe, Expr iterExpr, Ty iterTy) {
        var iter = iterExpr;
        while (iter instanceof ParenExpr p) iter = p.expr();
        if (iter instanceof RangeExpr re && re.lo() != null && re.hi() != null && iterTy instanceof AdtTy at
            && !at.args().isEmpty() && at.args().get(0) instanceof Prim p && p.kind().integer) {
            var lo = re.lo();
            var hi = re.hi();
            if (lo == null || hi == null) return false;
            var bounds = operands(List.of(lo, hi));
            if (Intrinsics.isWide(at.args().get(0))) {
                bounds = List.of("rt.tofloat(" + bounds.get(0) + ")", "rt.tofloat(" + bounds.get(1) + ")");
            }
            var i = tmp();
            w.line("for " + i + " = " + bounds.get(0) + ", " + bounds.get(1) + (re.inclusive() ? "" : " - 1") + " do");
            w.line("Y = Y + 1 if Y > 2048 then Y = 0 rt.yield() end");
            w.indent();
            w.line("do");
            w.indent();
            bindPattern(fe.pat(), i, null);
            blockValue(fe.body(), false);
            w.dedent();
            w.line("end");
            return true;
        }
        if (iter instanceof MethodCallExpr mc && mc.name().equals("rev") && mc.args().isEmpty()) {
            var recv = mc.receiver();
            while (recv instanceof ParenExpr p) recv = p.expr();
            var recvTy = typeOf(mc.receiver());
            if (recv instanceof RangeExpr re && re.lo() != null && re.hi() != null && recvTy instanceof AdtTy at
                && !at.args().isEmpty() && at.args().get(0) instanceof Prim p && p.kind().integer) {
                var lo = re.lo();
                var hi = re.hi();
                if (lo == null || hi == null) return false;
                var bounds = operands(List.of(lo, hi));
                var i = tmp();
                w.line("for " + i + " = " + bounds.get(1) + (re.inclusive() ? "" : " - 1") + ", " + bounds.get(0) + ", -1 do");
                w.line("Y = Y + 1 if Y > 2048 then Y = 0 rt.yield() end");
                w.indent();
                w.line("do");
                w.indent();
                bindPattern(fe.pat(), i, null);
                blockValue(fe.body(), false);
                w.dedent();
                w.line("end");
                return true;
            }
        }
        Expr seq = null;
        var byRef = false;
        var mutRef = false;
        if (iter instanceof RefExpr re) {
            seq = re.expr();
            byRef = true;
            mutRef = re.mut();
        } else if (iter instanceof MethodCallExpr mc && (mc.name().equals("iter") || mc.name().equals("iter_mut")) && mc.args().isEmpty()) {
            var callee = body.callees.get(mc);
            if (callee != null && "slice_iter".equals(callee.fn().intrinsic) || callee != null && "slice_iter_mut".equals(callee.fn().intrinsic)) {
                seq = mc.receiver();
                byRef = true;
                mutRef = mc.name().equals("iter_mut");
            }
        } else if (iterTy instanceof AdtTy at && at.def().repr == Repr.VEC || iterTy instanceof ArrayTy) {
            seq = iter;
        }
        if (seq == null) return false;
        var rawTy = typeOf(seq);
        var seqTy = derefType(rawTy);
        Ty elem;
        if (seqTy instanceof AdtTy at && at.def().repr == Repr.VEC && !at.args().isEmpty()) {
            elem = at.args().get(0);
        } else if (seqTy instanceof ArrayTy arr) {
            elem = arr.elem();
        } else if (seqTy instanceof SliceTy sl) {
            elem = sl.elem();
        } else {
            return false;
        }
        var seqValue = spill(byRef ? derefValue(rawExpr(seq), rawTy) : exprMove(seq));
        var i = tmp();
        if (seqTy instanceof SliceTy) {
            w.line("for " + i + " = 1, " + seqValue + ".n do");
            w.line("Y = Y + 1 if Y > 2048 then Y = 0 rt.yield() end");
            w.indent();
            w.line("do");
            w.indent();
            var item = seqValue + ".t[" + seqValue + ".o + " + i + "]";
            if (mutRef && !cg.isTable(elem)) item = "{" + seqValue + ".t, " + seqValue + ".o + " + i + "}";
            bindPattern(fe.pat(), item, null);
        } else {
            w.line("for " + i + " = 1, " + seqValue + ".n do");
            w.line("Y = Y + 1 if Y > 2048 then Y = 0 rt.yield() end");
            w.indent();
            w.line("do");
            w.indent();
            var item = seqValue + "[" + i + "]";
            if (mutRef && !cg.isTable(elem)) item = "{" + seqValue + ", " + i + "}";
            bindPattern(fe.pat(), item, null);
        }
        blockValue(fe.body(), false);
        w.dedent();
        w.line("end");
        return true;
    }

    private @Nullable String match(MatchExpr me, boolean wantValue) {
        var t = typeOf(me);
        var scrutTy = typeOf(me.scrutinee());
        var value = spill(exprMove(me.scrutinee()));
        var result = wantValue && !isUnit(t) && !isNever(t) ? tmp() : null;
        if (result != null) w.line("local " + result);
        var hasGuard = false;
        for (var arm : me.arms()) {
            if (arm.guard() != null) hasGuard = true;
        }
        if (!hasGuard) {
            var first = true;
            var closed = false;
            for (var arm : me.arms()) {
                var test = patternTest(arm.pat(), value, scrutTy);
                if (test.equals("true")) {
                    w.line(first ? "do" : "else");
                    closed = true;
                } else {
                    w.line((first ? "if " : "elseif ") + test + " then");
                }
                w.indent();
                bindPattern(arm.pat(), value, null);
                armBody(arm.body(), result);
                w.dedent();
                first = false;
                if (closed) break;
            }
            if (first) {
                w.line("rt.panic(\"internal error: entered unreachable code\")");
            } else if (!closed) {
                w.line("else");
                w.indent();
                w.line("rt.panic(\"internal error: entered unreachable code\")");
                w.dedent();
                w.line("end");
            } else {
                w.line("end");
            }
            return result;
        }
        var done = "m_" + (++temps);
        w.line("do");
        w.indent();
        for (var arm : me.arms()) {
            var test = patternTest(arm.pat(), value, scrutTy);
            w.line("if " + test + " then");
            w.indent();
            bindPattern(arm.pat(), value, null);
            var guard = arm.guard();
            if (guard != null) {
                var g = containsLet(guard) ? condition(guard) : expr(guard);
                w.line("if " + g + " then");
                w.indent();
                if (containsLet(guard)) bindCondition(guard);
            }
            armBody(arm.body(), result);
            w.line("goto " + done);
            if (guard != null) {
                w.dedent();
                w.line("end");
            }
            w.dedent();
            w.line("end");
        }
        w.line("rt.panic(\"internal error: entered unreachable code\")");
        w.dedent();
        w.line("end");
        w.line("::" + done + "::");
        return result;
    }

    private void armBody(Expr bodyExpr, @Nullable String result) {
        var x = bodyExpr;
        if (x instanceof BlockExpr be && be.label() == null) {
            w.line("do");
            w.indent();
            var v = blockValue(be.block(), result != null);
            if (result != null && v != null) w.line(result + " = " + v);
            w.dedent();
            w.line("end");
            return;
        }
        if (result == null) {
            exprStmt(x);
        } else {
            var v = exprMove(x);
            w.line(result + " = " + v);
        }
    }

    String patternTest(Pat p, String v, Ty type) {
        if (p instanceof WildPat || p instanceof RestPat) return "true";
        var t0 = type;
        var value0 = v;
        if (!(p instanceof RefPat) && !(p instanceof BindPat bp0 && body.res.get(bp0) == null)) {
            while (t0 instanceof RefTy rt) {
                value0 = deref(value0, t0);
                t0 = rt.inner();
            }
        }
        final var t = t0;
        final var value = value0;
        if (p instanceof BindPat bp) {
            var target = body.res.get(bp);
            if (target instanceof VariantDef variant) return variantTest(variant, value, t);
            if (target instanceof ConstDef c) return value + " == " + cg.constant(c, List.of());
            var sub = bp.sub();
            return sub == null ? "true" : patternTest(sub, v, type);
        }
        if (p instanceof OrPat op) {
            var parts = new ArrayList<String>();
            for (var alt : op.alts()) parts.add("(" + patternTest(alt, v, type) + ")");
            return String.join(" or ", parts);
        }
        if (p instanceof RefPat rp) {
            if (t instanceof RefTy rt) return patternTest(rp.inner(), deref(value, t), rt.inner());
            return patternTest(rp.inner(), value, t);
        }
        if (p instanceof LitPat lp) {
            var lit = lp.lit();
            var litValue = expr(lit);
            return value + " == " + litValue;
        }
        if (p instanceof RangePat rp) {
            var parts = new ArrayList<String>();
            var lo = rp.lo();
            var hi = rp.hi();
            if (lo != null) parts.add(value + " >= " + expr(lo));
            if (hi != null) parts.add(value + (rp.inclusive() ? " <= " : " < ") + expr(hi));
            return parts.isEmpty() ? "true" : String.join(" and ", parts);
        }
        if (p instanceof TuplePat tp) {
            var elems = elemTypes(t);
            var parts = new ArrayList<String>();
            forEachTupleElem(tp.elems(), elems.size(), (pat, index) -> {
                var test = patternTest(pat, value + "[" + (index + 1) + "]", index < elems.size() ? elems.get(index) : Types.ERROR);
                if (!test.equals("true")) parts.add(test);
            });
            return parts.isEmpty() ? "true" : String.join(" and ", parts);
        }
        if (p instanceof PathPat pp) {
            var target = body.res.get(pp);
            if (target instanceof BodyChecker.TypedRes tr && tr.def() instanceof VariantDef variant) return variantTest(variant, value, t);
            if (target instanceof ConstDef c) return value + " == " + cg.constant(c, List.of());
            if (target instanceof Solver.AssocConst ac) return value + " == " + assocConst(ac);
            return "true";
        }
        if (p instanceof TupleStructPat tp) {
            var target = body.res.get(tp);
            if (!(target instanceof BodyChecker.TypedRes tr) || !(tr.def() instanceof VariantDef variant)) return "false";
            var parts = new ArrayList<String>();
            var head = variantTest(variant, value, t);
            if (!head.equals("true")) parts.add(head);
            var fieldTypes = fieldTypes(variant, t);
            forEachTupleElem(tp.elems(), variant.fields.size(), (pat, index) -> {
                var fieldValue = variantField(variant, value, t, index);
                var test = patternTest(pat, fieldValue, index < fieldTypes.size() ? fieldTypes.get(index) : Types.ERROR);
                if (!test.equals("true")) parts.add(test);
            });
            return parts.isEmpty() ? "true" : "(" + String.join(") and (", parts) + ")";
        }
        if (p instanceof StructPat sp) {
            var target = body.res.get(sp);
            if (!(target instanceof BodyChecker.TypedRes tr) || !(tr.def() instanceof VariantDef variant)) return "false";
            var parts = new ArrayList<String>();
            var head = variantTest(variant, value, t);
            if (!head.equals("true")) parts.add(head);
            var fieldTypes = fieldTypes(variant, t);
            for (var fp : sp.fields()) {
                var index = indexOfField(variant, fp.name());
                if (index < 0) continue;
                var test = patternTest(fp.pat(), variantField(variant, value, t, index), fieldTypes.get(index));
                if (!test.equals("true")) parts.add(test);
            }
            return parts.isEmpty() ? "true" : "(" + String.join(") and (", parts) + ")";
        }
        if (p instanceof SlicePat sp) return sliceTest(sp, value, t);
        return "true";
    }

    private interface ElemVisitor {
        void visit(Pat pat, int index);
    }

    private static void forEachTupleElem(List<Pat> elems, int n, ElemVisitor visitor) {
        var restIndex = -1;
        for (var i = 0; i < elems.size(); i++) {
            if (elems.get(i) instanceof RestPat) restIndex = i;
        }
        var after = restIndex < 0 ? 0 : elems.size() - restIndex - 1;
        for (var i = 0; i < elems.size(); i++) {
            if (i == restIndex) continue;
            var index = restIndex >= 0 && i > restIndex ? n - after + (i - restIndex - 1) : i;
            visitor.visit(elems.get(i), index);
        }
    }

    private List<Ty> elemTypes(Ty t) {
        if (t instanceof TupleTy tt) return tt.elems();
        return List.of();
    }

    private List<Ty> fieldTypes(VariantDef v, Ty t) {
        var out = new ArrayList<Ty>();
        var map = t instanceof AdtTy at ? Infer.mapOf(v.owner.generics, at.args()) : Map.<TypeParam, Ty>of();
        for (var f : v.fields) out.add(mono(Infer.subst(f.type, map)));
        return out;
    }

    private static int indexOfField(VariantDef v, String name) {
        for (var i = 0; i < v.fields.size(); i++) {
            if (v.fields.get(i).name.equals(name)) return i;
        }
        return -1;
    }

    String variantTest(VariantDef v, String value, Ty t) {
        var adt = v.owner;
        if (!adt.isEnum()) return "true";
        if (adt.repr == Repr.OPTION) return v.name.equals("None") ? value + " == nil" : value + " ~= nil";
        if (adt.isCLike()) return value + " == " + v.discriminant;
        if (adt.variants.size() == 1) return "true";
        return value + ".tag == " + v.index;
    }

    String variantField(VariantDef v, String value, Ty t, int index) {
        var adt = v.owner;
        if (adt.repr == Repr.OPTION) {
            var payload = t instanceof AdtTy at && !at.args().isEmpty() ? at.args().get(0) : Types.ERROR;
            return cg.optionBoxed(payload) ? value + "[1]" : value;
        }
        var f = v.fields.get(index);
        if (v.kind == StructKind.NAMED) return Place.field(value, Intrinsics.luaString(f.name)).read();
        return value + "[" + (index + 1) + "]";
    }

    private @Nullable Place variantFieldPlace(VariantDef v, String value, Ty t, int index) {
        var adt = v.owner;
        if (adt.repr == Repr.OPTION) {
            var payload = t instanceof AdtTy at && !at.args().isEmpty() ? at.args().get(0) : Types.ERROR;
            return cg.optionBoxed(payload) ? Place.field(value, "1") : null;
        }
        var f = v.fields.get(index);
        if (v.kind == StructKind.NAMED) return Place.field(value, Intrinsics.luaString(f.name));
        return Place.field(value, Integer.toString(index + 1));
    }

    private String sliceTest(SlicePat sp, String value, Ty t) {
        var elems = sp.elems();
        var restIndex = -1;
        for (var i = 0; i < elems.size(); i++) {
            var e = elems.get(i);
            if (e instanceof RestPat || (e instanceof BindPat bp && bp.sub() instanceof RestPat)) restIndex = i;
        }
        var view = t instanceof SliceTy;
        var len = view ? value + ".n" : value + ".n";
        var parts = new ArrayList<String>();
        var fixed = restIndex < 0 ? elems.size() : elems.size() - 1;
        parts.add(restIndex < 0 ? len + " == " + fixed : len + " >= " + fixed);
        var elem = t instanceof SliceTy st ? st.elem() : t instanceof ArrayTy at ? at.elem() : Types.ERROR;
        for (var i = 0; i < elems.size(); i++) {
            if (i == restIndex) continue;
            var index = restIndex >= 0 && i > restIndex ? len + " - " + (elems.size() - i - 1) : Integer.toString(i + 1);
            var item = view ? value + ".t[" + value + ".o + " + index + "]" : value + "[" + index + "]";
            var test = patternTest(elems.get(i), item, elem);
            if (!test.equals("true")) parts.add(test);
        }
        return "(" + String.join(") and (", parts) + ")";
    }

    void bindPattern(Pat p, String v, @Nullable Place place) {
        var type = body.patTypes.get(p);
        var t = type == null ? Types.ERROR : mono(type);
        bindPatternTyped(p, v, place, t, false);
    }

    private void bindPatternTyped(Pat p, String v, @Nullable Place place, Ty declared, boolean viaMutRef) {
        if (p instanceof WildPat || p instanceof RestPat || p instanceof LitPat || p instanceof RangePat || p instanceof PathPat) return;
        if (p instanceof BindPat bp) {
            if (body.res.get(bp) != null) return;
            var local = body.bindings.get(bp);
            if (local == null) return;
            var name = declareName(local);
            var lt = mono(local.type);
            String value;
            if ((bp.refMut() || local.byRefMut) && lt instanceof RefTy rt && rt.mut() && !cg.isTable(rt.inner())) {
                value = place != null ? place.ref() : "{{" + v + "}, 1}";
            } else if (cg.isCopyTable(lt) && !local.byRef && !bp.byRef()) {
                value = cg.copyOf(lt, v);
            } else {
                value = v;
            }
            w.line(cells.contains(local) ? "local " + name + " = {" + value + "}" : "local " + name + " = " + value);
            var sub = bp.sub();
            if (sub != null) bindPattern(sub, v, place);
            return;
        }
        if (p instanceof OrPat op) {
            var names = new ArrayList<String>();
            collectBindings(op.alts().get(0), names);
            if (names.isEmpty()) return;
            var declared2 = new ArrayList<String>();
            for (var name : names) declared2.add(name);
            w.line("local " + String.join(", ", declared2));
            var first = true;
            for (var alt : op.alts()) {
                var test = patternTest(alt, v, mono(body.patTypes.getOrDefault(op, Types.ERROR)));
                w.line((first ? "if " : "elseif ") + test + " then");
                w.indent();
                bindInto(alt, v, place);
                w.dedent();
                first = false;
            }
            w.line("end");
            return;
        }
        var t = declared;
        var value = v;
        var valuePlace = place;
        var throughMut = viaMutRef;
        if (!(p instanceof RefPat)) {
            var original = body.patTypes.get(p);
            var scrutTy = t;
            if (body.extra.get(p) instanceof BodyChecker.PatDerefs derefs) scrutTy = mono(derefs.from());
            while (scrutTy instanceof RefTy rt) {
                if (rt.mut()) throughMut = true;
                if (rt.mut() && !cg.isTable(rt.inner())) {
                    valuePlace = Place.ref(value);
                    value = "rt.get(" + value + ")";
                } else {
                    valuePlace = Place.table(value);
                }
                scrutTy = rt.inner();
            }
            t = scrutTy;
            if (original != null) t = mono(original);
        }
        if (p instanceof RefPat rp) {
            var inner = t instanceof RefTy rt ? rt.inner() : t;
            var innerValue = t instanceof RefTy ? deref(value, t) : value;
            bindPatternTyped(rp.inner(), innerValue, null, inner, false);
            return;
        }
        if (p instanceof TuplePat tp) {
            var elems = elemTypes(t);
            var tv = stableValue(value);
            var mut = throughMut;
            forEachTupleElem(tp.elems(), elems.size(), (pat, index) -> {
                var elemTy = index < elems.size() ? elems.get(index) : Types.ERROR;
                bindPatternTyped(pat, tv + "[" + (index + 1) + "]", Place.field(tv, Integer.toString(index + 1)), withRef(pat, elemTy), mut);
            });
            return;
        }
        if (p instanceof TupleStructPat tp) {
            var target = body.res.get(tp);
            if (!(target instanceof BodyChecker.TypedRes tr) || !(tr.def() instanceof VariantDef variant)) return;
            var types = fieldTypes(variant, t);
            var optionPlace = valuePlace;
            var tv = stableValue(value);
            var adtTy = t;
            var mut = throughMut;
            forEachTupleElem(tp.elems(), variant.fields.size(), (pat, index) -> {
                var fieldTy = index < types.size() ? types.get(index) : Types.ERROR;
                var fieldPlace = variantFieldPlace(variant, tv, adtTy, index);
                if (fieldPlace == null && variant.owner.repr == Repr.OPTION) fieldPlace = optionPlace;
                bindPatternTyped(pat, variantField(variant, tv, adtTy, index), fieldPlace, withRef(pat, fieldTy), mut);
            });
            return;
        }
        if (p instanceof StructPat sp) {
            var target = body.res.get(sp);
            if (!(target instanceof BodyChecker.TypedRes tr) || !(tr.def() instanceof VariantDef variant)) return;
            var types = fieldTypes(variant, t);
            var tv = stableValue(value);
            for (var fp : sp.fields()) {
                var index = indexOfField(variant, fp.name());
                if (index < 0) continue;
                bindPatternTyped(fp.pat(), variantField(variant, tv, t, index), variantFieldPlace(variant, tv, t, index), withRef(fp.pat(), types.get(index)), throughMut);
            }
            return;
        }
        if (p instanceof SlicePat sp) {
            var elems = sp.elems();
            var restIndex = -1;
            for (var i = 0; i < elems.size(); i++) {
                var e = elems.get(i);
                if (e instanceof RestPat || (e instanceof BindPat bp && bp.sub() instanceof RestPat)) restIndex = i;
            }
            var view = t instanceof SliceTy;
            var tv = stableValue(value);
            var elem = t instanceof SliceTy st ? st.elem() : t instanceof ArrayTy at ? at.elem() : Types.ERROR;
            for (var i = 0; i < elems.size(); i++) {
                var e = elems.get(i);
                if (i == restIndex) {
                    if (e instanceof BindPat bp) {
                        var local = body.bindings.get(bp);
                        if (local != null) {
                            var name = declareName(local);
                            var before = i;
                            var after = elems.size() - i - 1;
                            w.line("local " + name + " = rt.subslice(" + tv + ", " + before + ", " + after + ")");
                        }
                    }
                    continue;
                }
                var index = restIndex >= 0 && i > restIndex ? tv + ".n - " + (elems.size() - i - 1) : Integer.toString(i + 1);
                var item = view ? tv + ".t[" + tv + ".o + " + index + "]" : tv + "[" + index + "]";
                var itemPlace = view ? Place.field(tv + ".t", tv + ".o + " + index) : Place.field(tv, index);
                bindPatternTyped(e, item, itemPlace, withRef(e, elem), throughMut);
            }
        }
    }

    private Ty withRef(Pat p, Ty t) {
        return t;
    }

    private void collectBindings(Pat p, List<String> out) {
        if (p instanceof BindPat bp && body.res.get(bp) == null) {
            var local = body.bindings.get(bp);
            if (local != null) out.add(declareName(local));
            if (bp.sub() != null) collectBindings(bp.sub(), out);
        }
        if (p instanceof TuplePat tp) {
            for (var e : tp.elems()) collectBindings(e, out);
        }
        if (p instanceof TupleStructPat tp) {
            for (var e : tp.elems()) collectBindings(e, out);
        }
        if (p instanceof StructPat sp) {
            for (var f : sp.fields()) collectBindings(f.pat(), out);
        }
        if (p instanceof RefPat rp) collectBindings(rp.inner(), out);
        if (p instanceof SlicePat sp) {
            for (var e : sp.elems()) collectBindings(e, out);
        }
        if (p instanceof OrPat op && !op.alts().isEmpty()) collectBindings(op.alts().get(0), out);
    }

    private void bindInto(Pat p, String v, @Nullable Place place) {
        var mark = w.mark();
        bindPattern(p, v, place);
        w.convertLocalsSince(mark);
    }
}
