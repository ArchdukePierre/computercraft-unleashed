// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.rust.Ast.*;
import dan200.computercraft.core.lang.rust.Checker.Adjust;
import dan200.computercraft.core.lang.rust.Checker.AdjustKind;
import dan200.computercraft.core.lang.rust.Checker.Body;
import dan200.computercraft.core.lang.rust.Checker.Callee;
import dan200.computercraft.core.lang.rust.Checker.CalleeKind;
import dan200.computercraft.core.lang.rust.Checker.ParamEnv;
import dan200.computercraft.core.lang.rust.Resolver.Scope;
import dan200.computercraft.core.lang.rust.Solver.Outcome;
import dan200.computercraft.core.lang.rust.Types.*;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class BodyChecker {
    private final Checker ck;
    private final Solver solver;
    private final Infer infer = new Infer();
    private final Diagnostics diag;
    private final Body body = new Body();
    private final ParamEnv env;
    private final Scope scope;
    private ModuleDef module;
    private final @Nullable FnDef fn;
    private final boolean std;
    private Ty ret;
    private @Nullable TypeParam opaque;
    private @Nullable Ty opaqueVar;

    private final List<Map<String, Local>> scopes = new ArrayList<>();
    private final List<Loop> loops = new ArrayList<>();
    private final List<ClosureCtx> closures = new ArrayList<>();
    private final List<TraitRef> pending = new ArrayList<>();
    private final List<int[]> pendingPos = new ArrayList<>();
    private final Map<Local, Integer> localDepth = new HashMap<>();
    private int localIds;

    private static final class Loop {
        final @Nullable String label;
        final boolean isLoop;
        @Nullable Ty breakTy;
        final int closureDepth;

        Loop(@Nullable String label, boolean isLoop, int closureDepth) {
            this.label = label;
            this.isLoop = isLoop;
            this.closureDepth = closureDepth;
        }
    }

    private static final class ClosureCtx {
        final ClosureDef def;
        final int scopeDepth;
        Ty ret;

        ClosureCtx(ClosureDef def, int scopeDepth, Ty ret) {
            this.def = def;
            this.scopeDepth = scopeDepth;
            this.ret = ret;
        }
    }

    private final int problemsBefore;
    private final int errorsBefore;

    BodyChecker(Checker ck, @Nullable FnDef fn, ParamEnv env, Scope parentScope, boolean std) {
        this.ck = ck;
        this.solver = new Solver(ck);
        this.fn = fn;
        this.env = env;
        this.std = std;
        this.diag = ck.diag(std);
        this.problemsBefore = diag.size();
        this.errorsBefore = diag.errorCount();
        this.scope = new Scope(parentScope.module, parentScope);
        this.scope.infer = infer;
        this.module = parentScope.module;
        this.ret = Types.UNIT;
    }

    static Body checkFn(Checker ck, FnDef fn) {
        var scope = ck.fnScopes.get(fn);
        var ast = fn.ast;
        if (scope == null || ast == null || ast.body() == null) {
            var empty = new Body();
            empty.ret = fn.ret;
            return empty;
        }
        var preds = new ArrayList<>(fn.predicates);
        var projs = new ArrayList<Checker.ProjPred>();
        var fnProjs = ck.fnProjs.get(fn);
        if (fnProjs != null) projs.addAll(fnProjs);
        if (fn.impl != null) {
            var implProjs = ck.implProjs.get(fn.impl);
            if (implProjs != null) projs.addAll(implProjs);
        }
        var bc = new BodyChecker(ck, fn, new ParamEnv(preds, projs), scope, fn.std);
        return bc.runFn(fn, ast);
    }

    static Body checkConst(Checker ck, ConstDef c) {
        var scope = ck.constScopes.get(c);
        if (scope == null) scope = ck.moduleScope(c.module);
        var bc = new BodyChecker(ck, null, ParamEnv.EMPTY, scope, c.std);
        return bc.runConst(c);
    }

    private Body runFn(FnDef fn, FnDecl ast) {
        var block = ast.body();
        if (block == null) return body;
        body.selfType = scope.self;
        ret = fn.ret;
        if (ret instanceof ParamTy pt && ck.opaqueParams.containsKey(pt.param())) {
            opaque = pt.param();
            var hidden = infer.fresh(ast.start());
            opaqueVar = hidden;
            ret = hidden;
            Map<TypeParam, Ty> map = Map.of(pt.param(), hidden);
            var bounds = ck.opaqueBounds.get(fn);
            if (bounds != null) {
                for (var bound : bounds) addPending(Infer.substRef(bound, map), ast.start(), ast.start() + 1);
            }
            var projs = ck.fnProjs.get(fn);
            if (projs != null) {
                for (var proj : projs) {
                    if (proj.trait().self() instanceof ParamTy self && self.param() == pt.param()) {
                        deferredProjs.add(new Object[]{ new ProjTy(Infer.substRef(proj.trait(), map), proj.name()), Infer.subst(proj.value(), map) });
                    }
                }
            }
        }
        body.ret = ret;
        pushScope();
        var paramIndex = 0;
        var self = ast.self();
        if (self != null) {
            var local = declare("self", fn.params.get(0), self.mut(), self.start(), self.end());
            local.used = true;
            body.params.add(local);
            paramIndex = 1;
        }
        for (var param : ast.params()) {
            var type = fn.params.get(paramIndex++);
            if (param.pat() instanceof BindPat bp && bp.sub() == null && !bp.byRef()) {
                var resolved = bindingTarget(bp);
                if (resolved == null) {
                    var local = declare(bp.name(), type, bp.mut(), bp.start(), bp.end());
                    body.bindings.put(bp, local);
                    body.patTypes.put(bp, type);
                    body.params.add(local);
                    continue;
                }
            }
            var hidden = declareHidden(type, param.start(), param.end());
            body.params.add(hidden);
            pattern(param.pat(), type, false);
            if (!irrefutable(param.pat())) diag.error(param.pat().start(), param.pat().end(), "refutable pattern in function argument");
        }
        var bodyTy = blockExpr(block, ret);
        coerceBlock(block, bodyTy, ret);
        popScope();
        finish();
        if (opaque != null && opaqueVar != null) {
            body.extra.put("opaque", infer.resolve(opaqueVar));
        }
        return body;
    }

    private Body runConst(ConstDef c) {
        var value = c.value;
        body.ret = c.type;
        ret = c.type;
        if (value != null) exprCoerce(value, c.type);
        finish();
        return body;
    }

    private record PendingMatch(MatchExpr match, Ty scrutinee) {
    }

    private final List<PendingMatch> pendingMatches = new ArrayList<>();

    private void finish() {
        selectWherePossible(false);
        infer.applyDefaults();
        selectWherePossible(true);
        for (var pending : pendingMatches) new Exhaustiveness(ck, infer, solver, env, diag).checkMatch(pending.match(), pending.scrutinee(), body);
        for (var entry : body.types.entrySet()) entry.setValue(infer.resolve(entry.getValue()));
        for (var entry : body.patTypes.entrySet()) entry.setValue(infer.resolve(entry.getValue()));
        for (var local : body.locals) local.type = infer.resolve(local.type);
        for (var cd : body.closures.values()) {
            cd.params.replaceAll(infer::resolve);
            cd.ret = infer.resolve(cd.ret);
        }
        for (var entry : body.callees.entrySet()) {
            var callee = entry.getValue();
            entry.setValue(new Callee(callee.fn(), infer.resolveAll(callee.typeArgs()), callee.kind()));
        }
        for (var entry : body.adjust.entrySet()) {
            var list = new ArrayList<Adjust>();
            for (var adj : entry.getValue()) {
                var callee = adj.callee();
                list.add(new Adjust(adj.kind(), infer.resolve(adj.target()), callee == null ? null
                    : new Callee(callee.fn(), infer.resolveAll(callee.typeArgs()), callee.kind())));
            }
            entry.setValue(list);
        }
        for (var entry : body.res.entrySet()) {
            if (entry.getValue() instanceof Solver.AssocConst ac) {
                entry.setValue(new Solver.AssocConst(ac.def(), infer.resolveAll(ac.typeArgs()), ac.trait()));
            } else if (entry.getValue() instanceof TypedRes tr) {
                entry.setValue(new TypedRes(tr.def(), infer.resolveAll(tr.args())));
            }
        }
        for (var entry : body.unsizeSources.entrySet()) entry.setValue(infer.resolve(entry.getValue()));
        for (var entry : body.extra.entrySet()) {
            var value = entry.getValue();
            if (value instanceof Ty t) {
                entry.setValue(infer.resolve(t));
            } else if (value instanceof Callee callee) {
                entry.setValue(new Callee(callee.fn(), infer.resolveAll(callee.typeArgs()), callee.kind()));
            } else if (value instanceof PatDerefs derefs) {
                entry.setValue(new PatDerefs(derefs.count(), infer.resolve(derefs.from())));
            }
        }
        body.ret = infer.resolve(body.ret);
        var reported = new HashSet<Integer>();
        for (var entry : body.types.entrySet()) {
            if (hasUnknown(entry.getValue()) && reported.add(entry.getKey().start()) && !diag.hasErrors()) {
                var e = entry.getKey();
                diag.error(e.start(), e.end(), "type annotations needed");
                break;
            }
        }
        if (diag.errorCount() > errorsBefore) {
            diag.dropWarningsFrom(problemsBefore);
        } else if (!std) {
            for (var local : body.locals) {
                if (local.name.startsWith("_") || local.name.equals("self") || local.name.startsWith("{")) continue;
                if (!local.used) {
                    diag.warning(local.start, local.end, "unused variable: `" + local.name + "`");
                } else if (local.mut && !local.assigned && !local.borrowedMut && !local.declaredWithoutInit) {
                    diag.warning(local.start, local.end, "variable does not need to be mutable");
                }
            }
        }
    }

    private boolean hasUnknown(Ty t) {
        if (t instanceof InferTy it) return it.var().binding == null;
        for (var child : Infer.children(t)) {
            if (hasUnknown(child)) return true;
        }
        return false;
    }

    private void pushScope() {
        scopes.add(new LinkedHashMap<>());
    }

    private void popScope() {
        scopes.remove(scopes.size() - 1);
    }

    private Local declare(String name, Ty type, boolean mut, int start, int end) {
        var local = new Local(name, type, mut, localIds++, start, end);
        scopes.get(scopes.size() - 1).put(name, local);
        body.locals.add(local);
        localDepth.put(local, closures.size());
        return local;
    }

    private Local declareHidden(Ty type, int start, int end) {
        var local = new Local("{param" + localIds + "}", type, false, localIds++, start, end);
        local.used = true;
        body.locals.add(local);
        localDepth.put(local, closures.size());
        return local;
    }

    private @Nullable Local lookupLocal(String name) {
        for (var i = scopes.size() - 1; i >= 0; i--) {
            var local = scopes.get(i).get(name);
            if (local != null) {
                var depth = localDepth.getOrDefault(local, 0);
                for (var c = depth; c < closures.size(); c++) {
                    var captures = closures.get(c).def.captures;
                    if (!captures.contains(local)) captures.add(local);
                }
                return local;
            }
        }
        return null;
    }

    private Ty shallow(Ty t) {
        return solver.normalizeShallow(infer.shallow(t), env, infer);
    }

    private String show(Ty t) {
        return infer.show(t);
    }

    private Ty lower(TypeExpr t) {
        var lowered = ck.lowerType(t, scope, diag);
        return normalizeDeep(lowered);
    }

    private Ty normalizeDeep(Ty t) {
        Languages.checkCancelled();
        if (t instanceof ProjTy proj) {
            var inner = new ProjTy(new TraitRef(proj.trait().def(), normalizeDeep(proj.trait().self()), normalizeAll(proj.trait().args())), proj.name());
            var value = solver.normalize(inner, env, infer);
            if (value == null) {
                var v = infer.fresh(-1);
                deferredProjs.add(new Object[]{ inner, v });
                return v;
            }
            return value.equals(inner) ? inner : normalizeDeep(value);
        }
        if (t instanceof TupleTy tt) return tt.elems().isEmpty() ? t : new TupleTy(normalizeAll(tt.elems()));
        if (t instanceof RefTy rt) return new RefTy(normalizeDeep(rt.inner()), rt.mut());
        if (t instanceof AdtTy at) return at.args().isEmpty() ? t : new AdtTy(at.def(), normalizeAll(at.args()));
        if (t instanceof ArrayTy at) return new ArrayTy(normalizeDeep(at.elem()), at.len());
        if (t instanceof SliceTy st) return new SliceTy(normalizeDeep(st.elem()));
        if (t instanceof FnPtrTy ft) return new FnPtrTy(normalizeAll(ft.params()), normalizeDeep(ft.ret()));
        return t;
    }

    private final List<Object[]> deferredProjs = new ArrayList<>();

    private List<Ty> normalizeAll(List<Ty> ts) {
        var out = new ArrayList<Ty>(ts.size());
        for (var t : ts) out.add(normalizeDeep(t));
        return out;
    }

    private Ty substNorm(Ty t, Map<TypeParam, Ty> map) {
        Languages.checkCancelled();
        return normalizeDeep(Infer.subst(t, map));
    }

    private void require(TraitRef goal, int start, int end) {
        var r = solver.solve(goal, env, infer, g -> addPending(g, start, end));
        if (r.outcome() == Outcome.AMBIG) {
            addPending(goal, start, end);
        } else if (r.outcome() == Outcome.NO) {
            reportUnsatisfied(goal, start, end);
        }
    }

    private void addPending(TraitRef goal, int start, int end) {
        pending.add(goal);
        pendingPos.add(new int[]{ start, end });
    }

    private void reportUnsatisfied(TraitRef goal, int start, int end) {
        var self = show(goal.self());
        var name = goal.def().name;
        if (name.equals("Display")) {
            diag.error(start, end, "`" + self + "` doesn't implement `std::fmt::Display`");
        } else if (name.equals("Debug")) {
            diag.error(start, end, "`" + self + "` doesn't implement `Debug`");
        } else {
            var args = goal.args().isEmpty() ? "" : "<" + String.join(", ", goal.args().stream().map(this::show).toList()) + ">";
            diag.error(start, end, "the trait bound `" + self + ": " + name + args + "` is not satisfied");
        }
    }

    private void selectWherePossible(boolean last) {
        var progress = true;
        for (var round = 0; progress && round < 8; round++) {
            progress = false;
            var next = 0;
            while (next < deferredProjs.size()) {
                var entry = deferredProjs.get(next);
                var proj = (ProjTy) entry[0];
                var value = solver.normalize(proj, env, infer);
                if (value != null) {
                    infer.unify((Ty) entry[1], normalizeDeep(value));
                    deferredProjs.remove(next);
                    progress = true;
                } else {
                    next++;
                }
            }
            var goals = new ArrayList<>(pending);
            var positions = new ArrayList<>(pendingPos);
            pending.clear();
            pendingPos.clear();
            for (var i = 0; i < goals.size(); i++) {
                var goal = goals.get(i);
                var pos = positions.get(i);
                var r = solver.solve(goal, env, infer, g -> addPending(g, pos[0], pos[1]));
                if (r.outcome() == Outcome.YES) {
                    progress = true;
                } else if (r.outcome() == Outcome.NO) {
                    reportUnsatisfied(goal, pos[0], pos[1]);
                    progress = true;
                } else {
                    addPending(goal, pos[0], pos[1]);
                }
            }
        }
    }

    private Ty exprCoerce(Expr e, Ty expected) {
        var actual = expr(e, expected);
        coerce(e, actual, expected);
        return expected;
    }

    private void coerceBlock(Block block, Ty actual, Ty expected) {
        var tail = block.tail();
        if (tail != null) return;
        if (diverges(actual)) return;
        var snap = infer.snapshot();
        if (infer.unify(actual, expected)) return;
        infer.rollback(snap);
        var at = block.stmts().isEmpty() ? block.end() - 1 : block.stmts().get(block.stmts().size() - 1).end() - 1;
        diag.error(Math.max(block.start(), at), Math.max(block.start(), at) + 1, "mismatched types: expected `" + show(expected) + "`, found `()`");
    }

    private boolean diverges(Ty t) {
        return shallow(t).equals(Types.NEVER);
    }

    private boolean coerce(Expr e, Ty actual, Ty expected) {
        return coerce(e, actual, expected, true);
    }

    private Ty operatorRhs(TraitDef trait, Ty lhs, Expr rhsExpr, Ty rhs) {
        var snap = infer.snapshot();
        var direct = solver.solve(new TraitRef(trait, lhs, List.of(rhs)), env, infer, Solver.IGNORE);
        infer.rollback(snap);
        if (direct.outcome() != Outcome.NO) return rhs;
        var v = infer.fresh(rhsExpr.start());
        var snap2 = infer.snapshot();
        var unique = solver.solve(new TraitRef(trait, lhs, List.of(v)), env, infer, Solver.IGNORE);
        var picked = infer.resolve(v);
        infer.rollback(snap2);
        if (unique.outcome() != Outcome.YES || infer.hasVars(picked)) return rhs;
        if (coerce(rhsExpr, rhs, picked, false)) return picked;
        return rhs;
    }

    private boolean coerce(Expr e, Ty actual, Ty expected, boolean report) {
        var a = shallow(actual);
        var x = shallow(expected);
        if (a.equals(Types.NEVER)) {
            if (!(x instanceof Prim p && p.kind() == PrimKind.NEVER)) addAdjust(e, new Adjust(AdjustKind.NEVER, x, null));
            return true;
        }
        var snap = infer.snapshot();
        if (infer.unify(a, x)) return true;
        infer.rollback(snap);

        if (a instanceof RefTy ar && x instanceof RefTy xr && (ar.mut() || !xr.mut())) {
            var steps = solver.autoderef(ar.inner(), env, infer);
            for (var step : steps) {
                var snap2 = infer.snapshot();
                if (infer.unify(step.type(), xr.inner())) {
                    var adjust = new ArrayList<Adjust>();
                    adjust.add(new Adjust(AdjustKind.DEREF, ar.inner(), null));
                    adjust.addAll(step.adjust());
                    adjust.add(new Adjust(xr.mut() ? AdjustKind.BORROW_MUT : AdjustKind.BORROW, x, null));
                    addAdjusts(e, adjust);
                    return true;
                }
                infer.rollback(snap2);
            }
            if (shallow(xr.inner()) instanceof DynTy dyn && unsizeToDyn(e, ar.inner(), dyn, x)) return true;
        }
        if (a instanceof AdtTy aa && x instanceof AdtTy xa && aa.def() == xa.def() && aa.args().size() == 1 && xa.args().size() == 1
            && (ck.isAdt(aa, "box") || ck.isAdt(aa, "rc"))) {
            var inner = shallow(xa.args().get(0));
            if (inner instanceof DynTy dyn && unsizeToDyn(e, aa.args().get(0), dyn, x)) return true;
        }
        if (x instanceof FnPtrTy xf && (a instanceof FnDefTy || a instanceof ClosureTy)) {
            var sig = a instanceof FnDefTy fd ? solver.instantiateSig(fd) : new FnPtrTy(((ClosureTy) a).params(), ((ClosureTy) a).ret());
            var snap2 = infer.snapshot();
            if (infer.unifyAll(sig.params(), xf.params()) && infer.unify(sig.ret(), xf.ret())) {
                addAdjust(e, new Adjust(AdjustKind.FN_TO_PTR, x, null));
                return true;
            }
            infer.rollback(snap2);
        }
        if (report) mismatch(e, x, a);
        return false;
    }

    private boolean unsizeToDyn(Expr e, Ty source, DynTy dyn, Ty target) {
        var src = shallow(source);
        if (src instanceof DynTy) return false;
        var goal = new TraitRef(dyn.trait().def(), src, dyn.trait().args());
        var r = solver.solve(goal, env, infer, Solver.IGNORE);
        if (r.outcome() == Outcome.NO) return false;
        for (var entry : dyn.assoc().entrySet()) {
            var owner = ck.traitWithAssoc(goal, entry.getKey());
            var value = solver.normalize(new ProjTy(owner == null ? goal : owner, entry.getKey()), env, infer);
            if (value != null) infer.unify(value, entry.getValue());
        }
        addAdjust(e, new Adjust(AdjustKind.UNSIZE_DYN, target, null));
        body.unsizeSources.put(e, src);
        return true;
    }

    private void addAdjust(Expr e, Adjust adjust) {
        body.adjust.computeIfAbsent(e, k -> new ArrayList<>()).add(adjust);
    }

    private void addAdjusts(Expr e, List<Adjust> adjust) {
        if (adjust.isEmpty()) return;
        body.adjust.computeIfAbsent(e, k -> new ArrayList<>()).addAll(adjust);
    }

    private void mismatch(Expr e, Ty expected, Ty found) {
        if (hasError(expected) || hasError(found)) return;
        var exp = show(expected);
        var fnd = show(found);
        var note = "";
        if (expected instanceof AdtTy at && ck.isAdt(at, "string") && fnd.equals("&str")) {
            note = " (try `.to_string()`)";
        } else if (exp.equals("&str") && found instanceof AdtTy ft && ck.isAdt(ft, "string")) {
            note = " (try borrowing with `&`)";
        }
        diag.error(e.start(), e.end(), "mismatched types: expected `" + exp + "`, found `" + fnd + "`" + note);
    }

    private boolean hasError(Ty t) {
        var s = infer.shallow(t);
        if (s instanceof ErrorTy) return true;
        for (var child : Infer.children(s)) {
            if (hasError(child)) return true;
        }
        return false;
    }

    private Ty record(Expr e, Ty t) {
        body.types.put(e, t);
        return t;
    }

    Ty expr(Expr e, @Nullable Ty expected) {
        dan200.computercraft.core.lang.Languages.checkCancelled();
        var t = exprInner(e, expected);
        return record(e, t);
    }

    private Ty exprInner(Expr e, @Nullable Ty expected) {
        if (e instanceof LitExpr lit) return literal(lit, expected);
        if (e instanceof PathExpr pe) return pathExpr(pe, expected);
        if (e instanceof ParenExpr pe) return expr(pe.expr(), expected);
        if (e instanceof BlockExpr be) return blockExprWithLabel(be, expected);
        if (e instanceof CallExpr ce) return call(ce, expected);
        if (e instanceof MethodCallExpr mc) return methodCall(mc, expected);
        if (e instanceof FieldExpr fe) return field(fe);
        if (e instanceof BinaryExpr be) return binary(be, expected);
        if (e instanceof UnaryExpr ue) return unary(ue, expected);
        if (e instanceof RefExpr re) return refExpr(re, expected);
        if (e instanceof AssignExpr ae) return assign(ae);
        if (e instanceof CompoundAssignExpr ca) return compoundAssign(ca);
        if (e instanceof IfExpr ie) return ifExpr(ie, expected);
        if (e instanceof MatchExpr me) return match(me, expected);
        if (e instanceof WhileExpr we) return whileExpr(we);
        if (e instanceof LoopExpr le) return loopExpr(le, expected);
        if (e instanceof ForExpr fe) return forExpr(fe);
        if (e instanceof BreakExpr be) return breakExpr(be);
        if (e instanceof ContinueExpr ce) return continueExpr(ce);
        if (e instanceof ReturnExpr re) return returnExpr(re);
        if (e instanceof IndexExpr ie) return index(ie);
        if (e instanceof TupleExpr te) return tuple(te, expected);
        if (e instanceof ArrayExpr ae) return array(ae, expected);
        if (e instanceof ArrayRepeatExpr ar) return arrayRepeat(ar, expected);
        if (e instanceof StructExpr se) return structLit(se, expected);
        if (e instanceof RangeExpr re) return range(re, expected);
        if (e instanceof CastExpr ce) return cast(ce);
        if (e instanceof ClosureExpr ce) return closure(ce, expected);
        if (e instanceof TryExpr te) return tryExpr(te);
        if (e instanceof FormatMacro fm) return formatMacro(fm);
        if (e instanceof VecMacro vm) return vecMacro(vm, expected);
        if (e instanceof AssertMacro am) return assertMacro(am);
        if (e instanceof MatchesMacro mm) return matchesMacro(mm);
        if (e instanceof DbgMacro dm) return dbgMacro(dm, expected);
        if (e instanceof LetExpr le) {
            diag.error(le.start(), le.end(), "expected expression, found `let` statement");
            return Types.BOOL;
        }
        return Types.ERROR;
    }

    private Ty literal(LitExpr lit, @Nullable Ty expected) {
        switch (lit.kind()) {
            case INT: {
                if (!lit.suffix().isEmpty()) {
                    var kind = PrimKind.byName(lit.suffix());
                    if (kind == null) return Types.ERROR;
                    checkIntRange(lit, kind);
                    return Types.prim(kind);
                }
                if (expected != null) {
                    var x = shallow(expected);
                    if (x instanceof Prim p && p.kind().integer) {
                        checkIntRange(lit, p.kind());
                        return x;
                    }
                    if (x instanceof Prim p && p.kind().isFloat()) {
                        diag.error(lit.start(), lit.end(), "mismatched types: expected `" + p.kind().name + "`, found integer (use `" + lit.intVal() + ".0`)");
                        return x;
                    }
                }
                var v = infer.freshInt(lit.start());
                intLits.put(lit, v);
                return v;
            }
            case FLOAT: {
                if (lit.suffix().equals("f32")) return Types.prim(PrimKind.F32);
                if (lit.suffix().equals("f64")) return Types.F64;
                if (expected != null && shallow(expected) instanceof Prim p && p.kind().isFloat()) return p;
                return infer.freshFloat(lit.start());
            }
            case STR:
                return Checker.strRef();
            case BYTE_STR:
                return new RefTy(new ArrayTy(Types.U8, lit.strVal().length()), false);
            case CHAR:
                return Types.CHAR;
            case BYTE:
                return Types.U8;
            case BOOL:
                return Types.BOOL;
        }
        return Types.ERROR;
    }

    private final Map<LitExpr, Ty> intLits = new HashMap<>();

    private final java.util.Set<LitExpr> negatedLits = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private static String rangeText(PrimKind kind) {
        var one = java.math.BigInteger.ONE;
        if (kind.signed) {
            var half = one.shiftLeft(kind.bits - 1);
            return half.negate() + "..=" + half.subtract(one);
        }
        return "0..=" + one.shiftLeft(kind.bits).subtract(one);
    }

    private void checkIntRange(LitExpr lit, PrimKind kind) {
        var one = java.math.BigInteger.ONE;
        var max = kind.signed ? one.shiftLeft(kind.bits - 1).subtract(one) : one.shiftLeft(kind.bits).subtract(one);
        if (negatedLits.contains(lit) && kind.signed) max = max.add(one);
        if (lit.intVal().compareTo(max) > 0) {
            diag.error(lit.start(), lit.end(), "literal out of range for `" + kind.name + "`: the literal `" + lit.intVal() + "` does not fit into the type `" + kind.name + "` whose range is `" + rangeText(kind) + "`");
        }
    }

    record TypedRes(Object def, List<Ty> args) {
    }

    private Ty pathExpr(PathExpr pe, @Nullable Ty expected) {
        var path = pe.path();
        var qself = pe.qself();
        if (qself == null && path.isSingle()) {
            var name = path.last();
            var local = lookupLocal(name);
            if (local != null) {
                local.used = true;
                body.res.put(pe, local);
                return local.type;
            }
        }
        var resolved = resolveValuePath(pe, expected);
        if (resolved == null) return Types.ERROR;
        return resolved;
    }

    private @Nullable Ty resolveValuePath(PathExpr pe, @Nullable Ty expected) {
        var path = pe.path();
        var segs = path.segs();
        var qself = pe.qself();

        if (qself != null) {
            var selfTy = lower(qself.self());
            var traitPath = qself.trait();
            var name = segs.get(segs.size() - 1).name();
            if (traitPath != null) {
                var trait = ck.resolveTypePath(traitPath, scope, diag, true);
                if (trait instanceof TraitDef td) {
                    var traitArgs = new ArrayList<Ty>();
                    var written = traitPath.segs().get(traitPath.segs().size() - 1).args();
                    if (written != null) {
                        for (var arg : written) {
                            if (arg instanceof TypeArg ta && traitArgs.size() < td.generics.size()) traitArgs.add(lower(ta.type()));
                        }
                    }
                    while (traitArgs.size() < td.generics.size()) traitArgs.add(infer.fresh(pe.start()));
                    var method = td.methods.get(name);
                    if (method != null) {
                        var args = new ArrayList<Ty>();
                        args.add(selfTy);
                        args.addAll(traitArgs);
                        require(new TraitRef(td, selfTy, traitArgs), pe.start(), pe.end());
                        return fnItem(pe, new Callee(method, args, CalleeKind.FN), segs.get(segs.size() - 1));
                    }
                    var konst = td.consts.get(name);
                    if (konst != null) {
                        var args = new ArrayList<Ty>();
                        args.add(selfTy);
                        args.addAll(traitArgs);
                        body.res.put(pe, new Solver.AssocConst(konst, args, td));
                        return substNorm(konst.type, Infer.mapOf(traitSelfAndGenerics(td), args));
                    }
                }
                diag.error(pe.start(), pe.end(), "cannot find `" + name + "` in trait");
                return null;
            }
            return assocValue(pe, selfTy, segs.get(segs.size() - 1));
        }

        if (segs.size() >= 2) {
            var prefix = new Path(path.global(), segs.subList(0, segs.size() - 1), path.start(), segs.get(segs.size() - 2).end());
            var last = segs.get(segs.size() - 1);
            var moduleTarget = ck.resolveTypePath(prefix, scope, diag, false);
            if (moduleTarget instanceof ModuleDef m) {
                var def = ck.res.lookup(m, last.name(), Resolver.Ns.VALUE, false);
                if (def == null) {
                    var typeDef = ck.res.lookup(m, last.name(), Resolver.Ns.TYPE, false);
                    if (typeDef != null) {
                        diag.error(pe.start(), pe.end(), "expected value, found " + Checker.describeDef(typeDef) + " `" + path.text() + "`");
                    } else {
                        diag.error(last.start(), last.end(), "cannot find function, tuple struct or tuple variant `" + last.name() + "` in module `" + m.name + "`");
                    }
                    return null;
                }
                return valueDef(pe, def, last, expected);
            }
            if (moduleTarget instanceof AdtDef adt && adt.isEnum()) {
                var variant = adt.variant(last.name());
                if (variant != null) {
                    var args = ck.lowerGenericArgs(adt.generics, segs.get(segs.size() - 2), scope, diag, pe.start(), pe.end(), adt.name, false);
                    return variantValue(pe, variant, args, expected);
                }
            }
            if (moduleTarget instanceof TraitDef td) {
                var method = td.methods.get(last.name());
                if (method != null) {
                    var args = new ArrayList<Ty>();
                    args.add(infer.fresh(pe.start()));
                    for (var tp : td.generics) args.add(infer.fresh(pe.start()));
                    addPending(new TraitRef(td, args.get(0), args.subList(1, args.size())), pe.start(), pe.end());
                    return fnItem(pe, new Callee(method, args, CalleeKind.FN), last);
                }
                diag.error(last.start(), last.end(), "cannot find method or associated constant `" + last.name() + "` in trait `" + td.name + "`");
                return null;
            }
            var typeExpr = new PathType(prefix, null, prefix.start(), prefix.end());
            var self = ck.resolveTypePath(prefix, scope, diag, false) == null && !isPrimName(prefix) ? null : lower(typeExpr);
            if (self == null) {
                ck.resolveTypePath(prefix, scope, diag, true);
                return null;
            }
            return assocValue(pe, self, last);
        }

        var seg = segs.get(0);
        if (seg.name().equals("self") || seg.name().equals("Self")) {
            if (seg.name().equals("Self") && scope.self != null) {
                var self = shallow(scope.self);
                if (self instanceof AdtTy at && !at.def().isEnum()) {
                    var variant = at.def().struct();
                    return variantValueWithArgs(pe, variant, at.args(), expected);
                }
            }
            diag.error(pe.start(), pe.end(), "cannot find value `" + seg.name() + "` in this scope");
            return null;
        }
        var def = ck.lookupValue(module, seg.name());
        if (def == null) {
            var typeDef = ck.lookupType(module, seg.name());
            if (typeDef instanceof AdtDef adt && !adt.isEnum() && adt.struct().kind == StructKind.NAMED) {
                diag.error(pe.start(), pe.end(), "expected value, found struct `" + seg.name() + "` (use `" + seg.name() + " { /* fields */ }`)");
            } else {
                diag.error(pe.start(), pe.end(), "cannot find " + (pe == calledPath ? "function" : "value") + " `" + seg.name() + "` in this scope");
            }
            return null;
        }
        return valueDef(pe, def, seg, expected);
    }

    private boolean isPrimName(Path path) {
        return path.segs().size() == 1 && PrimKind.byName(path.segs().get(0).name()) != null;
    }

    private static List<TypeParam> traitSelfAndGenerics(TraitDef td) {
        var out = new ArrayList<TypeParam>();
        out.add(td.self);
        out.addAll(td.generics);
        return out;
    }

    private @Nullable Ty valueDef(PathExpr pe, Object def, PathSeg seg, @Nullable Ty expected) {
        if (def instanceof FnDef f) {
            if (f.ctor != null) {
                var adt = f.ctor.owner;
                var args = ck.lowerGenericArgs(adt.generics, seg, scope, diag, pe.start(), pe.end(), adt.name, false);
                return variantValueWithArgs(pe, f.ctor, args, expected);
            }
            var args = new ArrayList<Ty>();
            var turbofish = seg.args();
            var own = f.generics.size() - f.parentGenerics;
            if (turbofish != null) {
                for (var arg : turbofish) {
                    if (arg instanceof TypeArg ta) args.add(lower(ta.type()));
                }
                if (args.size() > own) {
                    diag.error(pe.start(), pe.end(), "function takes " + own + " generic arguments but " + args.size() + " were supplied");
                    args.subList(own, args.size()).clear();
                }
            }
            while (args.size() < own) args.add(freshFor(f, f.parentGenerics + args.size(), pe.start()));
            return fnItem(pe, new Callee(f, args, CalleeKind.FN), seg);
        }
        if (def instanceof ConstDef c) {
            body.res.put(pe, c);
            return c.type;
        }
        if (def instanceof VariantDef v) {
            var adt = v.owner;
            var args = ck.lowerGenericArgs(adt.generics, seg, scope, diag, pe.start(), pe.end(), adt.name, false);
            return variantValueWithArgs(pe, v, args, expected);
        }
        diag.error(pe.start(), pe.end(), "expected value, found " + Checker.describeDef(def) + " `" + pe.path().text() + "`");
        return null;
    }

    private Ty freshFor(FnDef fn, int index, int pos) {
        var tp = index < fn.generics.size() ? fn.generics.get(index) : null;
        return tp != null && tp.constType != null ? Types.USIZE : infer.fresh(pos);
    }

    private Ty fnItem(PathExpr pe, Callee callee, PathSeg seg) {
        var fnDef = callee.fn();
        var args = new ArrayList<>(callee.typeArgs());
        var own = fnDef.generics.size() - args.size();
        var turbofish = seg.args();
        if (own > 0 && turbofish != null) {
            for (var arg : turbofish) {
                if (arg instanceof TypeArg ta && own > 0) {
                    args.add(lower(ta.type()));
                    own--;
                }
            }
        }
        for (var i = 0; i < own; i++) args.add(freshFor(fnDef, args.size(), pe.start()));
        var full = new Callee(fnDef, args, callee.kind());
        body.res.put(pe, full);
        var map = Infer.mapOf(fnDef.generics, args);
        for (var pred : fnDef.predicates) addPending(Infer.substRef(pred, map), pe.start(), pe.end());
        requireProjections(fnDef, map);
        return new FnDefTy(fnDef, args);
    }

    private void requireProjections(FnDef fnDef, Map<TypeParam, Ty> map) {
        var all = new ArrayList<Checker.ProjPred>();
        var own = ck.fnProjs.get(fnDef);
        if (own != null) all.addAll(own);
        var impl = fnDef.impl;
        if (impl != null) {
            var implProjs = ck.implProjs.get(impl);
            if (implProjs != null) all.addAll(implProjs);
        }
        for (var pred : all) {
            if (pred.trait().self() instanceof ParamTy self && ck.opaqueParams.containsKey(self.param())) continue;
            var proj = new ProjTy(Infer.substRef(pred.trait(), map), pred.name());
            var value = substNorm(pred.value(), map);
            var now = solver.normalize(proj, env, infer);
            if (now != null) {
                infer.unify(value, normalizeDeep(now));
            } else {
                deferredProjs.add(new Object[]{ proj, value });
            }
        }
    }

    private @Nullable Ty assocValue(PathExpr pe, Ty self, PathSeg last) {
        var s = shallow(self);
        if (s instanceof AdtTy at && at.def().isEnum()) {
            var variant = at.def().variant(last.name());
            if (variant != null) return variantValueWithArgs(pe, variant, at.args(), null);
        }
        var item = solver.assocItem(s, last.name(), env, infer);
        if (item instanceof Callee callee) return fnItem(pe, callee, last);
        if (item instanceof Solver.AssocConst ac) {
            body.res.put(pe, ac);
            var params = ac.trait() != null ? traitSelfAndGenerics(ac.trait()) : (ac.def().impl == null ? List.<TypeParam>of() : ac.def().impl.generics);
            return substNorm(ac.def().type, Infer.mapOf(params, ac.typeArgs()));
        }
        var what = s instanceof AdtTy at ? (at.def().isEnum() ? "enum" : "struct") : "type";
        diag.error(last.start(), last.end(), "no function or associated item named `" + last.name() + "` found for " + what + " `" + show(s) + "` in the current scope");
        return null;
    }

    private Ty variantValue(PathExpr pe, VariantDef variant, List<Ty> args, @Nullable Ty expected) {
        return variantValueWithArgs(pe, variant, args, expected);
    }

    private Ty variantValueWithArgs(PathExpr pe, VariantDef variant, List<Ty> args, @Nullable Ty expected) {
        var adt = variant.owner;
        var adtTy = new AdtTy(adt, args);
        if (variant.kind == StructKind.TUPLE) {
            var ctor = ck.res.ctorFor(variant);
            body.res.put(pe, new TypedRes(variant, args));
            var map = Infer.mapOf(adt.generics, args);
            var params = new ArrayList<Ty>();
            for (var field : variant.fields) params.add(substNorm(field.type, map));
            ctorSigs.put(pe, new FnPtrTy(params, adtTy));
            return new FnDefTy(ctor, args);
        }
        if (variant.kind == StructKind.NAMED) {
            diag.error(pe.start(), pe.end(), "expected value, found struct variant `" + pe.path().text() + "`");
            return Types.ERROR;
        }
        body.res.put(pe, new TypedRes(variant, args));
        return adtTy;
    }

    private final Map<Expr, FnPtrTy> ctorSigs = new HashMap<>();

    private @Nullable PathExpr calledPath;

    private Ty call(CallExpr ce, @Nullable Ty expected) {
        var callee = ce.callee();
        calledPath = callee instanceof PathExpr calleePathExpr ? calleePathExpr : null;
        var calleeTy = shallow(expr(callee, null));
        calledPath = null;
        if (callee instanceof PathExpr calleePath && body.res.get(calleePath) instanceof Local calleeLocal) calleeLocal.borrowedMut = true;
        var ctorSig = ctorSigs.get(callee);
        if (ctorSig != null && body.res.get(callee) instanceof TypedRes tr && tr.def() instanceof VariantDef variant && calleeTy instanceof FnDefTy fdt) {
            checkArgs(ce, ctorSig.params(), argHints(ctorSig.params(), ctorSig.ret(), expected), ce.args(), "this struct takes");
            body.callees.put(ce, new Callee(ck.res.ctorFor(variant), fdt.args(), CalleeKind.CTOR));
            return ctorSig.ret();
        }
        if (calleeTy instanceof FnDefTy fd) {
            var sig = solver.instantiateSig(fd);
            var params = normalizeAll(sig.params());
            var retTy = normalizeDeep(sig.ret());
            checkArgs(ce, params, argHints(params, retTy, expected), ce.args(), "this function takes");
            body.callees.put(ce, new Callee(fd.def(), fd.args(), CalleeKind.FN));
            return opaqueReturn(fd.def(), fd.args(), retTy);
        }
        if (calleeTy instanceof FnPtrTy fp) {
            checkArgs(ce, fp.params(), ce.args(), "this function takes");
            body.callees.put(ce, new Callee(fnValueMarker(), List.of(), CalleeKind.FN_VALUE));
            return fp.ret();
        }
        if (calleeTy instanceof ClosureTy ct) {
            checkArgs(ce, ct.params(), ce.args(), "this function takes");
            body.callees.put(ce, new Callee(fnValueMarker(), List.of(), CalleeKind.FN_VALUE));
            return ct.ret();
        }
        var sig = fnSignatureFromBounds(calleeTy, ce.args().size(), ce);
        if (sig != null) {
            checkArgs(ce, sig.params(), ce.args(), "this function takes");
            body.callees.put(ce, new Callee(fnValueMarker(), List.of(), CalleeKind.FN_VALUE));
            return sig.ret();
        }
        if (!(calleeTy instanceof ErrorTy)) {
            diag.error(callee.start(), callee.end(), "expected function, found `" + show(calleeTy) + "`");
        }
        for (var arg : ce.args()) expr(arg, null);
        return Types.ERROR;
    }

    private Ty opaqueReturn(FnDef callee, List<Ty> args, Ty retTy) {
        if (shallow(retTy) instanceof ParamTy pt && ck.opaqueParams.containsKey(pt.param())) {
            var hidden = ck.ensureOpaque(callee);
            if (hidden != null) return normalizeDeep(Infer.subst(hidden, Infer.mapOf(callee.generics, args)));
        }
        return retTy;
    }

    private final FnDef fnValue = new FnDef("{call}", FnKind.FREE, null, new ModuleDef("{call}", null, true), true);

    private FnDef fnValueMarker() {
        return fnValue;
    }

    private @Nullable FnPtrTy fnSignatureFromBounds(Ty ty, int arity, Expr at) {
        var t = shallow(ty);
        while (t instanceof RefTy rt) t = shallow(rt.inner());
        if (t instanceof AdtTy adt && (ck.isAdt(adt, "box") || ck.isAdt(adt, "rc")) && !adt.args().isEmpty()) t = shallow(adt.args().get(0));
        if (t instanceof ClosureTy ct) return new FnPtrTy(ct.params(), ct.ret());
        if (t instanceof FnPtrTy fp) return fp;
        if (t instanceof FnDefTy fd) return solver.instantiateSig(fd);
        var fnOnce = ck.langTraitOrNull("fn_once");
        if (fnOnce == null) return null;
        var params = new ArrayList<Ty>();
        for (var i = 0; i < arity; i++) params.add(infer.fresh(at.start()));
        var argsTuple = new TupleTy(params);
        for (var name : List.of("fn", "fn_mut", "fn_once")) {
            var trait = ck.langTraitOrNull(name);
            if (trait == null) continue;
            var snap = infer.snapshot();
            var r = solver.solve(new TraitRef(trait, t, List.of(argsTuple)), env, infer, Solver.IGNORE);
            if (r.outcome() == Outcome.YES) {
                var output = solver.normalize(new ProjTy(new TraitRef(fnOnce, t, List.of(argsTuple)), "Output"), env, infer);
                return new FnPtrTy(params, output == null ? Types.ERROR : output);
            }
            infer.rollback(snap);
        }
        return null;
    }

    private @Nullable List<Ty> argHints(List<Ty> params, Ty ret, @Nullable Ty expected) {
        if (expected == null) return null;
        var snap = infer.snapshot();
        List<Ty> hints = null;
        if (infer.unify(ret, expected)) hints = infer.resolveAll(params);
        infer.rollback(snap);
        return hints;
    }

    private void checkArgs(Expr call, List<Ty> params, List<Expr> args, String what) {
        checkArgs(call, params, null, args, what);
    }

    private void checkArgs(Expr call, List<Ty> params, @Nullable List<Ty> hints, List<Expr> args, String what) {
        if (params.size() != args.size()) {
            diag.error(call.start(), call.end(), what + " " + params.size() + " argument" + (params.size() == 1 ? "" : "s")
                + " but " + args.size() + " argument" + (args.size() == 1 ? " was" : "s were") + " supplied");
        }
        for (var pass = 0; pass < 2; pass++) {
            for (var i = 0; i < args.size(); i++) {
                var arg = args.get(i);
                var isClosure = arg instanceof ClosureExpr;
                if ((pass == 0) == isClosure) continue;
                if (i < params.size()) {
                    if (isClosure) selectWherePossible(false);
                    var param = params.get(i);
                    var hint = hints != null && i < hints.size() ? hints.get(i) : null;
                    if (hint != null && !isClosure) {
                        var actual = expr(arg, hint);
                        var h = shallow(hint);
                        var sizedHint = !(h instanceof DynTy || h instanceof SliceTy || h.equals(Types.STR) || h instanceof InferTy || h instanceof ParamTy);
                        var snap = infer.snapshot();
                        if (sizedHint && !infer.hasVars(h) && coerce(arg, actual, hint, false) && infer.unify(param, hint)) {
                            continue;
                        }
                        infer.rollback(snap);
                        coerce(arg, actual, param);
                    } else {
                        exprCoerce(arg, param);
                    }
                } else {
                    expr(arg, null);
                }
            }
        }
    }

    private Ty methodCall(MethodCallExpr mc, @Nullable Ty expected) {
        var recvTy = expr(mc.receiver(), null);
        var recv = shallow(recvTy);
        if (recv instanceof InferTy it && it.var().kind == TyVar.Kind.GENERAL) {
            selectWherePossible(false);
            recv = shallow(recvTy);
        }
        if (recv instanceof InferTy it && it.var().kind == TyVar.Kind.GENERAL) {
            diag.error(mc.receiver().start(), mc.receiver().end(), "type annotations needed");
            for (var arg : mc.args()) expr(arg, null);
            return Types.ERROR;
        }
        if (recv instanceof ErrorTy) {
            for (var arg : mc.args()) expr(arg, null);
            return Types.ERROR;
        }
        var pick = solver.probe(recv, mc.name(), env, infer, std ? null : this::traitVisible);
        if (pick == null) {
            reportNoMethod(mc, recv);
            for (var arg : mc.args()) expr(arg, null);
            return Types.ERROR;
        }
        var callee = pick.callee();
        var method = callee.fn();
        var args = new ArrayList<>(callee.typeArgs());
        var own = method.generics.size() - args.size();
        var turbofish = mc.turbofish();
        if (turbofish != null) {
            var given = 0;
            for (var arg : turbofish) {
                if (arg instanceof TypeArg ta && own > 0) {
                    args.add(lower(ta.type()));
                    own--;
                    given++;
                }
            }
            if (given < turbofish.size() && own == 0) {
                diag.error(mc.nameStart(), mc.nameEnd(), "method takes " + given + " generic arguments but " + turbofish.size() + " were supplied");
            }
        }
        for (var i = 0; i < own; i++) args.add(freshFor(method, args.size(), mc.start()));
        var full = new Callee(method, args, CalleeKind.METHOD);
        body.callees.put(mc, full);
        addAdjusts(mc.receiver(), pick.adjust());
        markReceiverUse(mc.receiver(), pick);

        var map = Infer.mapOf(method.generics, args);
        for (var pred : method.predicates) addPending(Infer.substRef(pred, map), mc.nameStart(), mc.nameEnd());
        requireProjections(method, map);
        var params = new ArrayList<Ty>();
        for (var i = 1; i < method.params.size(); i++) params.add(substNorm(method.params.get(i), map));
        var retTy = substNorm(method.ret, map);
        var hints = argHints(params, retTy, expected);
        if (params.size() != mc.args().size()) {
            diag.error(mc.nameStart(), mc.end(), "this method takes " + params.size() + " argument" + (params.size() == 1 ? "" : "s")
                + " but " + mc.args().size() + " argument" + (mc.args().size() == 1 ? " was" : "s were") + " supplied");
        }
        checkArgs(mc, params, hints, mc.args(), "this method takes");
        return opaqueReturn(method, args, retTy);
    }

    private boolean traitVisible(TraitDef trait) {
        if (!trait.std) return true;
        for (var s = scope; s != null; s = s.parent) {
            if (ck.res.lookup(s.module, trait.name, Resolver.Ns.TYPE, true) == trait) return true;
            var imports = ck.res.imports.get(s.module);
            if (imports != null) {
                for (var imp : imports.values()) {
                    if (ck.res.resolveImport(imp, Resolver.Ns.TYPE) == trait) return true;
                }
            }
        }
        return false;
    }

    private void reportNoMethod(MethodCallExpr mc, Ty recv) {
        var hidden = solver.probe(recv, mc.name(), env, infer, null);
        if (hidden != null && hidden.callee().fn().trait != null) {
            var trait = hidden.callee().fn().trait;
            if (trait != null) {
                var path = trait.module.path().replace("crate::", "std::") + "::" + trait.name;
                if (!path.startsWith("std")) path = "std::" + path;
                diag.error(mc.nameStart(), mc.nameEnd(), "no method named `" + mc.name() + "` found for `" + show(recv)
                    + "` in the current scope: it comes from the trait `" + trait.name + "`, which is not in scope (add `use " + path + ";`)");
                return;
            }
        }
        var t = shallow(recv);
        String what;
        if (t instanceof AdtTy at) {
            what = (at.def().isEnum() ? "enum" : "struct") + " `" + show(t) + "`";
        } else if (t instanceof ParamTy) {
            what = "type parameter `" + show(t) + "`";
        } else {
            what = "type `" + show(t) + "`";
        }
        var fieldNote = "";
        for (var step : solver.autoderef(t, env, infer)) {
            if (step.type() instanceof AdtTy at && !at.def().isEnum() && at.def().struct().field(mc.name()) != null) {
                fieldNote = " (to call the function stored in `" + mc.name() + "`, surround the field access with parentheses: `(x." + mc.name() + ")(...)`)";
            }
        }
        diag.error(mc.nameStart(), mc.nameEnd(), "no method named `" + mc.name() + "` found for " + what + " in the current scope" + fieldNote);
    }

    private void markReceiverUse(Expr receiver, Solver.Pick pick) {
        var adjust = pick.adjust();
        if (!adjust.isEmpty() && adjust.get(adjust.size() - 1).kind() == AdjustKind.BORROW_MUT) {
            checkMutable(receiver, true, "borrow", adjust.size() > 1);
        }
    }

    private void checkMutable(Expr place, boolean borrow, String verb, boolean derefed) {
        var p = unparen(place);
        if (p instanceof PathExpr pe && body.res.get(pe) instanceof Local local) {
            var type = shallow(local.type);
            if (derefed && type instanceof RefTy rt) {
                if (!rt.mut()) {
                    diag.error(place.start(), place.end(), "cannot " + verb + " `*" + local.name + "` as mutable, as it is behind a `&` reference");
                }
                return;
            }
            if (borrow) local.borrowedMut = true;
            if (!local.mut && !local.declaredWithoutInit) {
                if (local.byRefMut) return;
                if (local.name.equals("self")) {
                    diag.error(place.start(), place.end(), "cannot " + verb + " `self` as mutable, as it is not declared as mutable");
                } else {
                    diag.error(place.start(), place.end(), "cannot " + verb + " `" + local.name + "` as mutable, as it is not declared as mutable");
                }
            }
            return;
        }
        if (p instanceof FieldExpr fe) {
            var baseTy = shallow(body.types.getOrDefault(fe.expr(), Types.ERROR));
            if (baseTy instanceof RefTy rt) {
                if (!rt.mut()) {
                    diag.error(place.start(), place.end(), "cannot " + verb + " `" + describePlace(fe) + "`, which is behind a `&` reference");
                }
                return;
            }
            checkMutable(fe.expr(), borrow, verb, false);
            return;
        }
        if (p instanceof IndexExpr ie) {
            var baseTy = shallow(body.types.getOrDefault(ie.expr(), Types.ERROR));
            if (baseTy instanceof RefTy rt) {
                if (!rt.mut()) diag.error(place.start(), place.end(), "cannot " + verb + " data in a `&` reference as mutable");
                return;
            }
            checkMutable(ie.expr(), borrow, verb, false);
            return;
        }
        if (p instanceof UnaryExpr ue && ue.op() == UnOp.DEREF) {
            var innerTy = shallow(body.types.getOrDefault(ue.expr(), Types.ERROR));
            if (innerTy instanceof RefTy rt && !rt.mut()) {
                diag.error(place.start(), place.end(), "cannot " + verb + " `" + describePlace(p) + "`, which is behind a `&` reference");
            } else if (innerTy instanceof AdtTy at && ck.isAdt(at, "box")) {
                checkMutable(ue.expr(), borrow, verb, false);
            }
        }
    }

    private static Expr unparen(Expr e) {
        var x = e;
        while (x instanceof ParenExpr p) x = p.expr();
        return x;
    }

    private String describePlace(Expr e) {
        if (e instanceof PathExpr pe) return pe.path().text();
        if (e instanceof FieldExpr fe) return describePlace(fe.expr()) + "." + fe.name();
        if (e instanceof UnaryExpr ue && ue.op() == UnOp.DEREF) return "*" + describePlace(ue.expr());
        if (e instanceof IndexExpr ie) return describePlace(ie.expr()) + "[..]";
        return "value";
    }

    private Ty field(FieldExpr fe) {
        var baseTy = expr(fe.expr(), null);
        var steps = solver.autoderef(baseTy, env, infer);
        for (var step : steps) {
            var t = step.type();
            if (t instanceof AdtTy at && !at.def().isEnum()) {
                var variant = at.def().struct();
                var f = variant.field(fe.name());
                if (f != null) {
                    if (!f.pub && at.def().std && !std) break;
                    if (!f.pub && !at.def().std && !within(scope.module, at.def().module)) {
                        diag.error(fe.nameStart(), fe.nameEnd(), "field `" + f.name + "` of struct `" + at.def().name + "` is private");
                    }
                    body.fields.put(fe, f);
                    addAdjusts(fe.expr(), step.adjust());
                    return substNorm(f.type, Infer.mapOf(at.def().generics, at.args()));
                }
            }
            if (t instanceof TupleTy tt) {
                try {
                    var index = Integer.parseInt(fe.name());
                    if (index < tt.elems().size()) {
                        body.fields.put(fe, index);
                        addAdjusts(fe.expr(), step.adjust());
                        return tt.elems().get(index);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            if (t instanceof InferTy it && it.var().kind == TyVar.Kind.GENERAL) {
                diag.error(fe.expr().start(), fe.expr().end(), "type annotations needed");
                return Types.ERROR;
            }
        }
        var t = shallow(baseTy);
        if (!(t instanceof ErrorTy)) {
            var note = solver.probe(t, fe.name(), env, infer) != null ? " (it is a method: add `()` to call it)" : "";
            if (t instanceof Prim p && p.kind().isNumeric() || t instanceof InferTy) {
                diag.error(fe.nameStart(), fe.nameEnd(), "`" + show(t) + "` is a primitive type and therefore doesn't have fields");
            } else {
                diag.error(fe.nameStart(), fe.nameEnd(), "no field `" + fe.name() + "` on type `" + show(t) + "`" + note);
            }
        }
        return Types.ERROR;
    }

    private static boolean within(ModuleDef inner, ModuleDef outer) {
        for (var m = inner; m != null; m = m.parent) {
            if (m == outer) return true;
        }
        return false;
    }

    private Ty index(IndexExpr ie) {
        var baseTy = expr(ie.expr(), null);
        var indexTy = expr(ie.index(), null);
        var idx = shallow(indexTy);
        var steps = solver.autoderef(baseTy, env, infer);
        var indexTrait = ck.langTraitOrNull("index");
        for (var step : steps) {
            var t = step.type();
            if ((t instanceof SliceTy || t instanceof ArrayTy) && isUsizeLike(idx)) {
                infer.unify(indexTy, Types.USIZE);
                addAdjusts(ie.expr(), step.adjust());
                body.extra.put(ie, "builtin");
                return t instanceof SliceTy st ? st.elem() : ((ArrayTy) t).elem();
            }
            if (indexTrait == null) break;
            var output = infer.fresh(ie.start());
            var snap = infer.snapshot();
            var goal = new TraitRef(indexTrait, t, List.of(indexTy));
            var r = solver.solve(goal, env, infer, Solver.IGNORE);
            if (r.outcome() != Outcome.NO) {
                var value = solver.normalize(new ProjTy(goal, "Output"), env, infer);
                if (value != null) infer.unify(output, value);
                if (r.outcome() == Outcome.AMBIG) addPending(goal, ie.start(), ie.end());
                addAdjusts(ie.expr(), step.adjust());
                var method = indexTrait.methods.get("index");
                if (method != null) body.callees.put(ie, new Callee(method, List.of(t, indexTy), CalleeKind.OPERATOR));
                return output;
            }
            infer.rollback(snap);
        }
        if (!(shallow(baseTy) instanceof ErrorTy)) {
            diag.error(ie.start(), ie.end(), "cannot index into a value of type `" + show(baseTy) + "`");
        }
        return Types.ERROR;
    }

    private boolean isUsizeLike(Ty t) {
        if (t instanceof Prim p) return p.kind() == PrimKind.USIZE;
        return t instanceof InferTy it && it.var().kind == TyVar.Kind.INT;
    }

    private boolean isNumeric(Ty t) {
        if (t instanceof Prim p) return p.kind().isNumeric();
        return t instanceof InferTy it && it.var().kind != TyVar.Kind.GENERAL;
    }

    private Ty derefPrim(Ty t) {
        var x = shallow(t);
        while (x instanceof RefTy rt && (isNumeric(shallow(rt.inner())) || shallow(rt.inner()) instanceof RefTy
            || shallow(rt.inner()).equals(Types.BOOL) || shallow(rt.inner()).equals(Types.CHAR))) {
            x = shallow(rt.inner());
        }
        return x;
    }

    private Ty binary(BinaryExpr be, @Nullable Ty expected) {
        var op = be.op();
        if (op == BinOp.AND || op == BinOp.OR) {
            exprCoerce(be.left(), Types.BOOL);
            exprCoerce(be.right(), Types.BOOL);
            return Types.BOOL;
        }
        var lt = expr(be.left(), op.isComparison() ? null : expected);
        var l = derefPrim(lt);
        var rt = expr(be.right(), isNumeric(l) && op != BinOp.SHL && op != BinOp.SHR ? l : null);
        var r = derefPrim(rt);

        var builtin = builtinBinary(op, l, r, be);
        if (builtin != null) return builtin;

        if (op.isComparison()) {
            var ll = shallow(lt);
            var rr = shallow(rt);
            while (ll instanceof RefTy lref && rr instanceof RefTy rref) {
                ll = shallow(lref.inner());
                rr = shallow(rref.inner());
            }
            return overloadedComparison(be, ll, rr);
        }
        var traitName = op.method;
        var trait = ck.langTraitOrNull(traitName);
        if (trait == null) return Types.ERROR;
        var lhs = shallow(lt);
        rt = operatorRhs(trait, lhs, be.right(), rt);
        var goal = new TraitRef(trait, lhs, List.of(rt));
        var r2 = solver.solve(goal, env, infer, g -> addPending(g, be.start(), be.end()));
        if (r2.outcome() == Outcome.NO) {
            if (!hasError(lt) && !hasError(rt)) {
                diag.error(be.opStart(), be.opStart() + op.symbol.length(), "cannot " + verb(op) + " `" + show(rt) + "` " + prep(op) + " `" + show(lt) + "`"
                    + (op == BinOp.ADD && isStrRef(lhs) ? " (use `.to_string()` or `format!` to build a String)" : ""));
            }
            return Types.ERROR;
        }
        if (r2.outcome() == Outcome.AMBIG) addPending(goal, be.start(), be.end());
        var method = trait.methods.get(op.method);
        if (method != null) body.callees.put(be, new Callee(method, List.of(lhs, rt), CalleeKind.OPERATOR));
        var out = solver.normalize(new ProjTy(goal, "Output"), env, infer);
        if (out == null) {
            var v = infer.fresh(be.start());
            deferredProjs.add(new Object[]{ new ProjTy(goal, "Output"), v });
            return v;
        }
        return out;
    }

    private boolean isStrRef(Ty t) {
        return t instanceof RefTy rt && shallow(rt.inner()).equals(Types.STR);
    }

    private static String verb(BinOp op) {
        return switch (op) {
            case ADD -> "add";
            case SUB -> "subtract";
            case MUL -> "multiply";
            case DIV -> "divide";
            case REM -> "calculate the remainder of";
            default -> "apply `" + op.symbol + "` to";
        };
    }

    private static String prep(BinOp op) {
        return switch (op) {
            case ADD -> "to";
            case SUB -> "from";
            case MUL -> "by";
            case DIV -> "by";
            default -> "and";
        };
    }

    private @Nullable Ty builtinBinary(BinOp op, Ty l, Ty r, BinaryExpr be) {
        if (op.isComparison()) {
            if ((isNumeric(l) && isNumeric(r)) || (l.equals(Types.BOOL) && r.equals(Types.BOOL)) || (l.equals(Types.CHAR) && r.equals(Types.CHAR))) {
                if (!infer.unify(l, r)) diag.error(be.right().start(), be.right().end(), "mismatched types: expected `" + show(l) + "`, found `" + show(r) + "`");
                body.extra.put(be, "builtin");
                return Types.BOOL;
            }
            return null;
        }
        if (op == BinOp.SHL || op == BinOp.SHR) {
            if (isInteger(l) && isInteger(r)) {
                body.extra.put(be, "builtin");
                return l;
            }
            return null;
        }
        if (op.isBitwise()) {
            if ((isInteger(l) && isInteger(r)) || (l.equals(Types.BOOL) && r.equals(Types.BOOL))) {
                if (!infer.unify(l, r)) diag.error(be.right().start(), be.right().end(), "mismatched types: expected `" + show(l) + "`, found `" + show(r) + "`");
                body.extra.put(be, "builtin");
                return l;
            }
            return null;
        }
        if (isNumeric(l) && isNumeric(r)) {
            if (!infer.unify(l, r)) {
                diag.error(be.opStart(), be.opStart() + op.symbol.length(), "cannot " + verb(op) + " `" + show(r) + "` " + prep(op) + " `" + show(l) + "`");
                return Types.ERROR;
            }
            body.extra.put(be, "builtin");
            return l;
        }
        return null;
    }

    private boolean isInteger(Ty t) {
        if (t instanceof Prim p) return p.kind().integer;
        return t instanceof InferTy it && it.var().kind == TyVar.Kind.INT;
    }

    private Ty overloadedComparison(BinaryExpr be, Ty l, Ty r) {
        var op = be.op();
        var traitName = op == BinOp.EQ || op == BinOp.NE ? "eq" : "partial_ord";
        var trait = ck.langTraitOrNull(traitName);
        if (trait == null) return Types.BOOL;
        var goal = new TraitRef(trait, l, List.of(r));
        var res = solver.solve(goal, env, infer, g -> addPending(g, be.start(), be.end()));
        if (res.outcome() == Outcome.NO) {
            if (!hasError(l) && !hasError(r)) {
                diag.error(be.opStart(), be.opStart() + op.symbol.length(), (op == BinOp.EQ || op == BinOp.NE ? "can't compare `" : "can't compare `")
                    + show(l) + "` with `" + show(r) + "`");
            }
            return Types.BOOL;
        }
        if (res.outcome() == Outcome.AMBIG) addPending(goal, be.start(), be.end());
        var method = trait.methods.get(op.method);
        if (method != null) body.callees.put(be, new Callee(method, List.of(l, r), CalleeKind.OPERATOR));
        return Types.BOOL;
    }

    private Ty unary(UnaryExpr ue, @Nullable Ty expected) {
        if (ue.op() == UnOp.DEREF) {
            var t = shallow(expr(ue.expr(), null));
            if (t instanceof RefTy rt) return rt.inner();
            var target = solver.derefTarget(t, env, infer);
            if (target != null) {
                body.callees.put(ue, target.callee());
                return target.ret();
            }
            if (!(t instanceof ErrorTy)) diag.error(ue.start(), ue.end(), "type `" + show(t) + "` cannot be dereferenced");
            return Types.ERROR;
        }
        if (ue.op() == UnOp.NEG) {
            var operand = ue.expr();
            while (operand instanceof ParenExpr pe) operand = pe.expr();
            if (operand instanceof LitExpr lit && lit.kind() == LitKind.INT) negatedLits.add(lit);
        }
        var t = derefPrim(expr(ue.expr(), expected));
        if (ue.op() == UnOp.NEG) {
            if (isNumeric(t)) {
                if (t instanceof Prim p && p.kind().integer && !p.kind().signed) {
                    diag.error(ue.start(), ue.end(), "cannot apply unary operator `-` to type `" + p.kind().name + "` (unsigned values cannot be negated)");
                }
                return t;
            }
        } else if (isInteger(t) || t.equals(Types.BOOL)) {
            return t;
        }
        var trait = ck.langTraitOrNull(ue.op() == UnOp.NEG ? "neg" : "not");
        if (trait == null) return Types.ERROR;
        var goal = new TraitRef(trait, t, List.of());
        var r = solver.solve(goal, env, infer, g -> addPending(g, ue.start(), ue.end()));
        if (r.outcome() == Outcome.NO) {
            if (!hasError(t)) diag.error(ue.start(), ue.end(), "cannot apply unary operator `" + (ue.op() == UnOp.NEG ? "-" : "!") + "` to type `" + show(t) + "`");
            return Types.ERROR;
        }
        var method = trait.methods.get(ue.op() == UnOp.NEG ? "neg" : "not");
        if (method != null) body.callees.put(ue, new Callee(method, List.of(t), CalleeKind.OPERATOR));
        var out = solver.normalize(new ProjTy(goal, "Output"), env, infer);
        return out == null ? Types.ERROR : out;
    }

    private Ty refExpr(RefExpr re, @Nullable Ty expected) {
        Ty innerExpected = null;
        if (expected != null && shallow(expected) instanceof RefTy rt) {
            var inner = shallow(rt.inner());
            if (inner instanceof SliceTy) {
                if (re.expr() instanceof ArrayExpr) innerExpected = inner;
            } else if (!(inner instanceof DynTy) && !inner.equals(Types.STR)) {
                innerExpected = inner;
            }
        }
        var t = expr(re.expr(), innerExpected);
        if (re.mut()) checkMutable(re.expr(), true, "borrow", false);
        return new RefTy(t, re.mut());
    }

    private Ty assign(AssignExpr ae) {
        var target = ae.target();
        if (target instanceof TupleExpr te) {
            var valueTy = shallow(expr(ae.value(), null));
            if (valueTy instanceof TupleTy tt && tt.elems().size() == te.elems().size()) {
                for (var i = 0; i < te.elems().size(); i++) {
                    var elem = te.elems().get(i);
                    if (elem instanceof PathExpr pe && pe.path().isSingle() && pe.path().last().equals("_")) continue;
                    var et = expr(elem, null);
                    if (!infer.unify(et, tt.elems().get(i))) mismatch(elem, et, tt.elems().get(i));
                    markAssigned(elem);
                }
            } else {
                diag.error(ae.start(), ae.end(), "mismatched types in destructuring assignment");
            }
            body.extra.put(ae, "destructure");
            return Types.UNIT;
        }
        if (target instanceof PathExpr pe && pe.path().isSingle() && pe.path().last().equals("_")) {
            expr(ae.value(), null);
            body.extra.put(ae, "discard");
            return Types.UNIT;
        }
        var t = expr(target, null);
        exprCoerce(ae.value(), t);
        markAssigned(target);
        return Types.UNIT;
    }

    private void markAssigned(Expr target) {
        var p = unparen(target);
        if (p instanceof PathExpr pe && body.res.get(pe) instanceof Local local) {
            if (!local.mut && !local.declaredWithoutInit) {
                diag.error(target.start(), target.end(), "cannot assign twice to immutable variable `" + local.name + "`");
            }
            local.assigned = true;
            return;
        }
        checkMutable(target, false, "assign to", false);
        markBaseAssigned(p);
    }

    private void markBaseAssigned(Expr p) {
        var x = unparen(p);
        if (x instanceof PathExpr pe && body.res.get(pe) instanceof Local local) {
            local.assigned = true;
        } else if (x instanceof FieldExpr fe) {
            markBaseAssigned(fe.expr());
        } else if (x instanceof IndexExpr ie) {
            markBaseAssigned(ie.expr());
        }
    }

    private Ty compoundAssign(CompoundAssignExpr ca) {
        var lt = expr(ca.target(), null);
        var l = derefPrim(lt);
        var rt = expr(ca.value(), isNumeric(l) ? l : null);
        var r = derefPrim(rt);
        markAssigned(ca.target());
        var op = ca.op();
        if ((isNumeric(l) && isNumeric(r) && !op.isBitwise()) || (isInteger(l) && isInteger(r))
            || (op.isBitwise() && l.equals(Types.BOOL) && r.equals(Types.BOOL))) {
            if (op != BinOp.SHL && op != BinOp.SHR && !infer.unify(l, r)) {
                diag.error(ca.value().start(), ca.value().end(), "mismatched types: expected `" + show(l) + "`, found `" + show(r) + "`");
            }
            body.extra.put(ca, "builtin");
            return Types.UNIT;
        }
        var trait = ck.langTraitOrNull(op.method + "_assign");
        if (trait == null) return Types.UNIT;
        var lhs = shallow(lt);
        rt = operatorRhs(trait, lhs, ca.value(), rt);
        var goal = new TraitRef(trait, lhs, List.of(rt));
        var res = solver.solve(goal, env, infer, g -> addPending(g, ca.start(), ca.end()));
        if (res.outcome() == Outcome.NO) {
            if (!hasError(lt) && !hasError(rt)) diag.error(ca.start(), ca.end(), "binary assignment operation `" + op.symbol + "=` cannot be applied to type `" + show(lt) + "`");
            return Types.UNIT;
        }
        if (res.outcome() == Outcome.AMBIG) addPending(goal, ca.start(), ca.end());
        var method = trait.methods.get(op.method + "_assign");
        if (method != null) body.callees.put(ca, new Callee(method, List.of(lhs, rt), CalleeKind.OPERATOR));
        return Types.UNIT;
    }

    private Ty cast(CastExpr ce) {
        var target = lower(ce.type());
        var t = derefPrim(expr(ce.expr(), isNumeric(shallow(target)) ? null : null));
        var x = shallow(target);
        var s = shallow(t);
        if (s instanceof InferTy it && it.var().kind == TyVar.Kind.INT && x instanceof Prim xp && xp.kind().integer) {
            infer.unify(s, x);
            return x;
        }
        if (s instanceof InferTy it && it.var().kind != TyVar.Kind.GENERAL) {
            return x;
        }
        var ok = false;
        if (s instanceof Prim sp && x instanceof Prim xp) {
            var from = sp.kind();
            var to = xp.kind();
            ok = (from.isNumeric() && to.isNumeric()) || (from == PrimKind.BOOL && to.integer) || (from == PrimKind.CHAR && to.integer)
                || (from == PrimKind.U8 && to == PrimKind.CHAR) || from == to;
            if (from.integer && to == PrimKind.CHAR && from != PrimKind.U8) {
                diag.error(ce.start(), ce.end(), "only `u8` can be cast as `char`, not `" + from.name + "`");
                return x;
            }
        } else if (s instanceof AdtTy at && at.def().isCLike() && x instanceof Prim xp && xp.kind().integer) {
            ok = true;
        } else if (s instanceof ErrorTy || x instanceof ErrorTy) {
            ok = true;
        } else if (coerce(ce.expr(), t, x, false)) {
            ok = true;
        }
        if (!ok) diag.error(ce.start(), ce.end(), "non-primitive cast: `" + show(s) + "` as `" + show(x) + "`");
        return x;
    }

    private Ty blockExprWithLabel(BlockExpr be, @Nullable Ty expected) {
        if (be.label() != null) {
            var loop = new Loop(be.label(), true, closures.size());
            loop.breakTy = expected != null ? expected : infer.fresh(be.start());
            loops.add(loop);
            var t = blockExpr(be.block(), loop.breakTy);
            loops.remove(loops.size() - 1);
            if (!diverges(t) && loop.breakTy != null) infer.unify(t, loop.breakTy);
            return loop.breakTy;
        }
        return blockExpr(be.block(), expected);
    }

    private Ty blockExpr(Block block, @Nullable Ty expected) {
        pushScope();
        var oldModule = module;
        var items = new ArrayList<Item>();
        for (var stmt : block.stmts()) {
            if (stmt instanceof ItemStmt is) items.add(is.item());
        }
        var oldScopeModule = scope.module;
        if (!items.isEmpty()) {
            var blockModule = ck.blockModule(block, items, module);
            module = blockModule;
            scope.module = blockModule;
        }
        var diverged = false;
        for (var stmt : block.stmts()) {
            if (stmt(stmt)) diverged = true;
        }
        Ty result;
        var tail = block.tail();
        if (tail != null) {
            result = expected != null ? exprCoerce(tail, expected) : expr(tail, null);
            if (diverges(body.types.getOrDefault(tail, Types.ERROR))) diverged = true;
            if (diverged && expected == null) result = body.types.getOrDefault(tail, result);
        } else {
            result = diverged ? Types.NEVER : Types.UNIT;
        }
        module = oldModule;
        scope.module = oldScopeModule;
        popScope();
        return result;
    }

    private boolean stmt(Stmt stmt) {
        if (stmt instanceof LetStmt ls) {
            var typeAst = ls.type();
            var declared = typeAst == null ? null : lower(typeAst);
            Ty t;
            var init = ls.init();
            if (init != null) {
                if (declared != null) {
                    exprCoerce(init, declared);
                    t = declared;
                } else {
                    t = expr(init, null);
                }
            } else {
                t = declared != null ? declared : infer.fresh(ls.start());
            }
            var els = ls.els();
            if (els != null) {
                var elsTy = blockExpr(els, null);
                if (!diverges(elsTy)) diag.error(els.start(), els.end(), "`else` clause of `let...else` does not diverge");
                pattern(ls.pat(), t, false);
            } else {
                pattern(ls.pat(), t, false);
                if (!irrefutable(ls.pat())) {
                    diag.error(ls.pat().start(), ls.pat().end(), "refutable pattern in local binding (use `if let` or `let ... else`)");
                }
            }
            if (init == null && ls.pat() instanceof BindPat bp) {
                var local = body.bindings.get(bp);
                if (local != null) local.declaredWithoutInit = true;
            }
            return init != null && diverges(body.types.getOrDefault(init, Types.UNIT));
        }
        if (stmt instanceof ExprStmt es) {
            var e = es.expr();
            Ty t;
            if (!es.semi() && RustParser.isBlockLike(e)) {
                t = expr(e, Types.UNIT);
                var s = shallow(t);
                if (!s.equals(Types.UNIT) && !diverges(s) && !(s instanceof ErrorTy)) {
                    var snap = infer.snapshot();
                    if (!infer.unify(s, Types.UNIT)) {
                        infer.rollback(snap);
                        diag.error(e.start(), e.end(), "mismatched types: expected `()`, found `" + show(s) + "`");
                    }
                }
            } else {
                t = expr(e, null);
            }
            if (es.semi() && !std) warnUnusedResult(e, t);
            return diverges(t);
        }
        return false;
    }

    private void warnUnusedResult(Expr e, Ty t) {
        var s = shallow(t);
        if (s instanceof AdtTy at && ck.isAdt(at, "result") && !(e instanceof AssignExpr) && !(e instanceof CompoundAssignExpr)) {
            if (e instanceof FormatMacro fm && (fm.kind() == FormatKind.WRITE || fm.kind() == FormatKind.WRITELN)) return;
            diag.warning(e.start(), e.end(), "unused `Result` that must be used");
        }
    }

    private Ty ifExpr(IfExpr ie, @Nullable Ty expected) {
        pushScope();
        condition(ie.cond());
        var els = ie.els();
        Ty result;
        if (els == null) {
            var thenTy = blockExpr(ie.then(), Types.UNIT);
            popScope();
            if (!diverges(thenTy) && !infer.unify(thenTy, Types.UNIT) && ie.then().tail() != null) {
                var tail = ie.then().tail();
                diag.error(tail.start(), tail.end(), "`if` may be missing an `else` clause: expected `()`, found `" + show(thenTy) + "`");
            }
            return Types.UNIT;
        }
        var thenTy = blockExpr(ie.then(), expected);
        popScope();
        var target = expected != null ? expected : diverges(thenTy) ? infer.fresh(ie.start()) : thenTy;
        var elseTy = expr(els, target);
        if (diverges(thenTy)) {
            result = diverges(elseTy) ? Types.NEVER : elseTy;
        } else if (diverges(elseTy)) {
            result = thenTy;
        } else {
            var snap = infer.snapshot();
            if (!infer.unify(thenTy, elseTy)) {
                infer.rollback(snap);
                if (!coerce(els, elseTy, thenTy)) result = Types.ERROR;
            }
            result = thenTy;
        }
        if (expected != null && diverges(thenTy) && !diverges(elseTy)) coerce(els, elseTy, expected);
        return result;
    }

    private void condition(Expr cond) {
        if (cond instanceof LetExpr le) {
            var t = expr(le.expr(), null);
            pattern(le.pat(), t, false);
            record(cond, Types.BOOL);
            return;
        }
        if (cond instanceof BinaryExpr be && be.op() == BinOp.AND && containsLet(be)) {
            condition(be.left());
            condition(be.right());
            record(cond, Types.BOOL);
            return;
        }
        exprCoerce(cond, Types.BOOL);
    }

    private static boolean containsLet(Expr e) {
        if (e instanceof LetExpr) return true;
        return e instanceof BinaryExpr be && be.op() == BinOp.AND && (containsLet(be.left()) || containsLet(be.right()));
    }

    private Ty match(MatchExpr me, @Nullable Ty expected) {
        var scrutTy = expr(me.scrutinee(), null);
        Ty result = expected;
        Ty firstArm = null;
        var allDiverge = true;
        for (var arm : me.arms()) {
            pushScope();
            pattern(arm.pat(), scrutTy, false);
            var guard = arm.guard();
            if (guard != null) condition(guard);
            Ty armTy;
            if (result != null) {
                armTy = expr(arm.body(), result);
                if (!diverges(armTy)) {
                    coerce(arm.body(), armTy, result);
                }
            } else {
                armTy = expr(arm.body(), null);
                if (!diverges(armTy)) result = armTy;
            }
            if (!diverges(armTy)) {
                allDiverge = false;
                if (firstArm == null) firstArm = armTy;
            }
            popScope();
        }
        pendingMatches.add(new PendingMatch(me, scrutTy));
        if (me.arms().isEmpty() || allDiverge) return expected != null && !me.arms().isEmpty() ? Types.NEVER : Types.NEVER;
        return result == null ? Types.UNIT : result;
    }

    private Ty whileExpr(WhileExpr we) {
        pushScope();
        condition(we.cond());
        loops.add(new Loop(we.label(), false, closures.size()));
        var t = blockExpr(we.body(), Types.UNIT);
        loops.remove(loops.size() - 1);
        popScope();
        if (!diverges(t) && !infer.unify(t, Types.UNIT) && we.body().tail() != null) {
            var tail = we.body().tail();
            diag.error(tail.start(), tail.end(), "mismatched types: expected `()`, found `" + show(t) + "`");
        }
        return Types.UNIT;
    }

    private Ty loopExpr(LoopExpr le, @Nullable Ty expected) {
        var loop = new Loop(le.label(), true, closures.size());
        loops.add(loop);
        blockExpr(le.body(), Types.UNIT);
        loops.remove(loops.size() - 1);
        var breakTy = loop.breakTy;
        if (breakTy == null) return Types.NEVER;
        if (expected != null) {
            var snap = infer.snapshot();
            if (!infer.unify(breakTy, expected)) infer.rollback(snap);
        }
        return breakTy;
    }

    private Ty forExpr(ForExpr fe) {
        var iterTy = expr(fe.iter(), null);
        var intoIter = ck.langTraitOrNull("into_iterator");
        var iterTrait = ck.langTraitOrNull("iterator");
        Ty itemTy = Types.ERROR;
        if (intoIter != null && iterTrait != null) {
            var self = shallow(iterTy);
            var goal = new TraitRef(intoIter, self, List.of());
            var r = solver.solve(goal, env, infer, g -> addPending(g, fe.iter().start(), fe.iter().end()));
            if (r.outcome() == Outcome.NO) {
                if (!hasError(self)) diag.error(fe.iter().start(), fe.iter().end(), "`" + show(self) + "` is not an iterator");
            } else {
                var item = solver.normalize(new ProjTy(goal, "Item"), env, infer);
                var iter = solver.normalize(new ProjTy(goal, "IntoIter"), env, infer);
                if (item != null) item = normalizeDeep(item);
                if (iter != null) iter = normalizeDeep(iter);
                itemTy = item == null ? infer.fresh(fe.start()) : item;
                if (item == null) deferredProjs.add(new Object[]{ new ProjTy(goal, "Item"), itemTy });
                var intoMethod = intoIter.methods.get("into_iter");
                var nextMethod = iterTrait.methods.get("next");
                if (intoMethod != null) body.callees.put(fe, new Callee(intoMethod, List.of(self), CalleeKind.METHOD));
                if (nextMethod != null && iter != null) body.extra.put(fe, new Callee(nextMethod, List.of(iter), CalleeKind.METHOD));
                if (iter == null) {
                    var iterVar = infer.fresh(fe.start());
                    deferredProjs.add(new Object[]{ new ProjTy(goal, "IntoIter"), iterVar });
                    if (nextMethod != null) body.extra.put(fe, new Callee(nextMethod, List.of(iterVar), CalleeKind.METHOD));
                }
            }
        }
        pushScope();
        pattern(fe.pat(), itemTy, false);
        if (!irrefutable(fe.pat())) diag.error(fe.pat().start(), fe.pat().end(), "refutable pattern in `for` loop binding");
        loops.add(new Loop(fe.label(), false, closures.size()));
        var t = blockExpr(fe.body(), Types.UNIT);
        loops.remove(loops.size() - 1);
        popScope();
        if (!diverges(t) && !infer.unify(t, Types.UNIT) && fe.body().tail() != null) {
            var tail = fe.body().tail();
            diag.error(tail.start(), tail.end(), "mismatched types: expected `()`, found `" + show(t) + "`");
        }
        return Types.UNIT;
    }

    private @Nullable Loop findLoop(@Nullable String label, Expr at, String what) {
        for (var i = loops.size() - 1; i >= 0; i--) {
            var loop = loops.get(i);
            if (loop.closureDepth != closures.size()) break;
            if (label == null || label.equals(loop.label)) {
                return loop;
            }
        }
        if (label != null) {
            diag.error(at.start(), at.end(), "use of undeclared label `'" + label + "`");
        } else {
            diag.error(at.start(), at.end(), "`" + what + "` outside of a loop");
        }
        return null;
    }

    private Ty breakExpr(BreakExpr be) {
        var loop = findLoop(be.label(), be, "break");
        var value = be.value();
        if (loop == null) {
            if (value != null) expr(value, null);
            return Types.NEVER;
        }
        if (value != null) {
            if (!loop.isLoop) {
                diag.error(be.start(), be.end(), "`break` with value from a `while` or `for` loop");
                expr(value, null);
            } else if (loop.breakTy == null) {
                loop.breakTy = expr(value, null);
            } else {
                exprCoerce(value, loop.breakTy);
            }
        } else if (loop.isLoop) {
            if (loop.breakTy == null) {
                loop.breakTy = Types.UNIT;
            } else if (!infer.unify(loop.breakTy, Types.UNIT)) {
                diag.error(be.start(), be.end(), "mismatched types: expected `" + show(loop.breakTy) + "`, found `()`");
            }
        }
        return Types.NEVER;
    }

    private Ty continueExpr(ContinueExpr ce) {
        findLoop(ce.label(), ce, "continue");
        return Types.NEVER;
    }

    private Ty returnExpr(ReturnExpr re) {
        var target = closures.isEmpty() ? ret : closures.get(closures.size() - 1).ret;
        var value = re.value();
        if (value != null) {
            exprCoerce(value, target);
        } else if (!infer.unify(target, Types.UNIT)) {
            diag.error(re.start(), re.end(), "mismatched types: expected `" + show(target) + "`, found `()`");
        }
        return Types.NEVER;
    }

    private Ty tuple(TupleExpr te, @Nullable Ty expected) {
        List<Ty> exp = null;
        if (expected != null && shallow(expected) instanceof TupleTy tt && tt.elems().size() == te.elems().size()) exp = tt.elems();
        var elems = new ArrayList<Ty>();
        for (var i = 0; i < te.elems().size(); i++) {
            var e = te.elems().get(i);
            elems.add(exp != null ? exprCoerce(e, exp.get(i)) : expr(e, null));
        }
        return elems.isEmpty() ? Types.UNIT : new TupleTy(elems);
    }

    private Ty array(ArrayExpr ae, @Nullable Ty expected) {
        Ty elem = null;
        if (expected != null) {
            var x = shallow(expected);
            if (x instanceof ArrayTy at) elem = at.elem();
            if (x instanceof SliceTy st) elem = st.elem();
        }
        if (elem == null) elem = infer.fresh(ae.start());
        var first = true;
        for (var e : ae.elems()) {
            if (first && expected == null) {
                var t = expr(e, null);
                if (!diverges(t)) infer.unify(elem, t);
                first = false;
            } else {
                exprCoerce(e, elem);
            }
        }
        return new ArrayTy(elem, ae.elems().size());
    }

    private Ty arrayRepeat(ArrayRepeatExpr ar, @Nullable Ty expected) {
        Ty elem = null;
        if (expected != null && shallow(expected) instanceof ArrayTy at) elem = at.elem();
        var t = elem != null ? exprCoerce(ar.elem(), elem) : expr(ar.elem(), null);
        var countTy = expr(ar.count(), Types.USIZE);
        infer.unify(countTy, Types.USIZE);
        var len = Checker.constInt(ar.count());
        long n = len == null ? constValue(ar.count()) : len.longValue();
        return new ArrayTy(t, n);
    }

    private long constValue(Expr e) {
        if (e instanceof PathExpr pe && body.res.get(pe) instanceof ConstDef c && c.value != null) {
            var v = Checker.constInt(c.value);
            if (v != null) return v.longValue();
        }
        diag.error(e.start(), e.end(), "array lengths must be constants");
        return 0;
    }

    private Ty structLit(StructExpr se, @Nullable Ty expected) {
        var path = se.path();
        VariantDef variant = null;
        List<Ty> args = null;
        var segs = path.segs();
        if (path.isSingle() && path.last().equals("Self") && scope.self != null) {
            var self = shallow(scope.self);
            if (self instanceof AdtTy at && !at.def().isEnum()) {
                variant = at.def().struct();
                args = at.args();
            }
        } else if (segs.size() >= 2 && segs.get(0).name().equals("Self") && scope.self != null && shallow(scope.self) instanceof AdtTy at && at.def().isEnum()) {
            variant = at.def().variant(segs.get(segs.size() - 1).name());
            args = at.args();
        } else {
            var typeTarget = ck.resolveTypePath(path, scope, diag, false);
            if (typeTarget instanceof AdtDef adt && !adt.isEnum()) {
                variant = adt.struct();
                args = ck.lowerGenericArgs(adt.generics, segs.get(segs.size() - 1), scope, diag, se.start(), se.end(), adt.name, false);
            } else if (typeTarget instanceof VariantDef v) {
                variant = v;
                args = ck.lowerGenericArgs(v.owner.generics, segs.get(segs.size() - 1), scope, diag, se.start(), se.end(), v.owner.name, false);
            } else if (typeTarget instanceof TypeAliasDef) {
                var t = shallow(lower(new PathType(path, null, path.start(), path.end())));
                if (t instanceof AdtTy at && !at.def().isEnum()) {
                    variant = at.def().struct();
                    args = at.args();
                }
            } else if (segs.size() >= 2) {
                var prefix = new Path(path.global(), segs.subList(0, segs.size() - 1), path.start(), segs.get(segs.size() - 2).end());
                var enumTarget = ck.resolveTypePath(prefix, scope, diag, false);
                if (enumTarget instanceof AdtDef adt && adt.isEnum()) {
                    variant = adt.variant(segs.get(segs.size() - 1).name());
                    args = ck.lowerGenericArgs(adt.generics, segs.get(segs.size() - 2), scope, diag, se.start(), se.end(), adt.name, false);
                }
            }
        }
        if (variant == null || args == null) {
            diag.error(path.start(), path.end(), "cannot find struct, variant or union type `" + path.text() + "` in this scope");
            for (var f : se.fields()) expr(f.value(), null);
            var base = se.base();
            if (base != null) expr(base, null);
            return Types.ERROR;
        }
        var adtTy = new AdtTy(variant.owner, args);
        if (expected != null) {
            var snap = infer.snapshot();
            if (!infer.unify(adtTy, expected)) infer.rollback(snap);
        }
        body.res.put(se, new TypedRes(variant, args));
        var map = Infer.mapOf(variant.owner.generics, args);
        var seen = new HashSet<String>();
        for (var f : se.fields()) {
            var def = variant.field(f.name());
            if (def == null) {
                diag.error(f.start(), f.end(), (variant.owner.isEnum() ? "variant `" + variant.owner.name + "::" + variant.name + "`" : "struct `" + variant.owner.name + "`") + " has no field named `" + f.name() + "`");
                expr(f.value(), null);
                continue;
            }
            if (!seen.add(f.name())) diag.error(f.start(), f.end(), "field `" + f.name() + "` specified more than once");
            if (!def.pub && !variant.owner.isEnum() && !variant.owner.std && !within(scope.module, variant.owner.module)) {
                diag.error(f.start(), f.end(), "field `" + f.name() + "` of struct `" + variant.owner.name + "` is private");
            }
            exprCoerce(f.value(), substNorm(def.type, map));
        }
        var base = se.base();
        if (base != null) {
            exprCoerce(base, adtTy);
        } else if (variant.kind == StructKind.NAMED) {
            var missing = new ArrayList<String>();
            for (var def : variant.fields) {
                if (!seen.contains(def.name)) missing.add("`" + def.name + "`");
            }
            if (!missing.isEmpty()) {
                diag.error(path.start(), path.end(), "missing field" + (missing.size() == 1 ? " " : "s ") + String.join(", ", missing) + " in initializer of `" + variant.owner.name + (variant.owner.isEnum() ? "::" + variant.name : "") + "`");
            }
        }
        return adtTy;
    }

    private Ty range(RangeExpr re, @Nullable Ty expected) {
        var lo = re.lo();
        var hi = re.hi();
        Ty elem = null;
        if (expected != null && shallow(expected) instanceof AdtTy at && !at.args().isEmpty()) elem = at.args().get(0);
        if (lo != null) {
            var t = elem != null ? exprCoerce(lo, elem) : expr(lo, null);
            elem = elem == null ? t : elem;
        }
        if (hi != null) {
            if (elem == null) {
                elem = expr(hi, null);
            } else {
                exprCoerce(hi, elem);
            }
        }
        String name;
        if (lo != null && hi != null) {
            name = re.inclusive() ? "range_inclusive" : "range";
        } else if (lo != null) {
            name = "range_from";
        } else if (hi != null) {
            name = re.inclusive() ? "range_to_inclusive" : "range_to";
        } else {
            return new AdtTy(ck.langAdt("range_full"), List.of());
        }
        var def = ck.langAdt(name);
        return new AdtTy(def, List.of(elem == null ? infer.fresh(re.start()) : elem));
    }

    private Ty closure(ClosureExpr ce, @Nullable Ty expected) {
        var def = new ClosureDef(ck.closureIds++, ce);
        body.closures.put(ce, def);
        FnPtrTy sig = null;
        if (expected != null) {
            var x = shallow(expected);
            if (x instanceof FnPtrTy fp) {
                sig = fp;
            } else if (x instanceof InferTy) {
                sig = sigFromPending(x, ce.params().size());
            } else if (x instanceof ParamTy || x instanceof DynTy) {
                sig = fnSignatureFromBounds(x, ce.params().size(), ce);
            }
        }
        if (sig != null) sig = new FnPtrTy(normalizeAll(sig.params()), normalizeDeep(sig.ret()));
        pushScope();
        var ctx = new ClosureCtx(def, scopes.size(), Types.ERROR);
        closures.add(ctx);
        for (var i = 0; i < ce.params().size(); i++) {
            var param = ce.params().get(i);
            Ty t;
            var typeAst = param.type();
            if (typeAst != null) {
                t = lower(typeAst);
                if (sig != null && i < sig.params().size()) infer.unify(t, sig.params().get(i));
            } else if (sig != null && i < sig.params().size()) {
                t = sig.params().get(i);
            } else {
                t = infer.fresh(param.pat().start());
            }
            def.params.add(t);
            pattern(param.pat(), t, false);
        }
        var retAst = ce.ret();
        var retTy = retAst != null ? lower(retAst) : sig != null ? sig.ret() : infer.fresh(ce.start());
        def.ret = retTy;
        var outerFn = fn;
        if (outerFn != null && !outerFn.generics.isEmpty()) {
            def.outer = outerFn.generics;
        }
        var outerArgs = new ArrayList<Ty>();
        for (var p : def.outer) outerArgs.add(new ParamTy(p));
        var closureTy = new ClosureTy(def, outerArgs);
        if (expected != null) {
            var snap = infer.snapshot();
            if (!infer.unify(expected, closureTy)) infer.rollback(snap);
        }
        ctx.ret = retTy;
        var bodyTy = expr(ce.body(), retTy);
        if (!diverges(bodyTy)) coerce(ce.body(), bodyTy, retTy);
        closures.remove(closures.size() - 1);
        popScope();
        return closureTy;
    }

    private @Nullable FnPtrTy sigFromPending(Ty var, int arity) {
        var fnOnce = ck.langTraitOrNull("fn_once");
        for (var goal : pending) {
            var builtin = goal.def().builtin;
            if (builtin == null || !builtin.startsWith("fn")) continue;
            if (!shallow(goal.self()).equals(shallow(var))) continue;
            if (goal.args().isEmpty() || !(shallow(goal.args().get(0)) instanceof TupleTy tt) || tt.elems().size() != arity) continue;
            Ty output = null;
            if (fnOnce != null) {
                for (var entry : deferredProjs) {
                    var proj = (ProjTy) entry[0];
                    if (proj.name().equals("Output") && shallow(proj.trait().self()).equals(shallow(var))) output = (Ty) entry[1];
                }
            }
            if (output == null) output = outputFromPreds(var);
            return new FnPtrTy(tt.elems(), output == null ? infer.fresh(-1) : output);
        }
        return null;
    }

    private @Nullable Ty outputFromPreds(Ty var) {
        for (var entry : pendingOutputs) {
            if (shallow(entry.self).equals(shallow(var))) return entry.output;
        }
        return null;
    }

    private record PendingOutput(Ty self, Ty output) {
    }

    private final List<PendingOutput> pendingOutputs = new ArrayList<>();

    private Ty tryExpr(TryExpr te) {
        var t = shallow(expr(te.expr(), null));
        var target = closures.isEmpty() ? ret : closures.get(closures.size() - 1).ret;
        var r = shallow(target);
        if (t instanceof AdtTy at && ck.isAdt(at, "result") && at.args().size() == 2) {
            if (r instanceof AdtTy rt && ck.isAdt(rt, "result") && rt.args().size() == 2) {
                var from = ck.langTraitOrNull("from");
                var errFrom = at.args().get(1);
                var errTo = rt.args().get(1);
                if (from != null) {
                    var goal = new TraitRef(from, errTo, List.of(errFrom));
                    var res = solver.solve(goal, env, infer, g -> addPending(g, te.start(), te.end()));
                    if (res.outcome() == Outcome.NO) {
                        diag.error(te.end() - 1, te.end(), "`?` couldn't convert the error to `" + show(errTo) + "`: the trait `From<" + show(errFrom) + ">` is not implemented for `" + show(errTo) + "`");
                    } else {
                        var method = from.methods.get("from");
                        if (method != null) body.callees.put(te, new Callee(method, List.of(errTo, errFrom), CalleeKind.FN));
                    }
                } else if (!infer.unify(errFrom, errTo)) {
                    mismatch(te, errTo, errFrom);
                }
            } else if (r instanceof InferTy) {
                infer.unify(r, new AdtTy(at.def(), List.of(infer.fresh(te.start()), at.args().get(1))));
            } else {
                diag.error(te.end() - 1, te.end(), "the `?` operator can only be used in a function that returns `Result` or `Option`");
            }
            body.extra.put(te, "result");
            return at.args().get(0);
        }
        if (t instanceof AdtTy at && ck.isAdt(at, "option") && at.args().size() == 1) {
            if (!(r instanceof AdtTy rt && ck.isAdt(rt, "option"))) {
                if (r instanceof InferTy) {
                    infer.unify(r, new AdtTy(at.def(), List.of(infer.fresh(te.start()))));
                } else {
                    diag.error(te.end() - 1, te.end(), "the `?` operator can only be used on `Option`s in a function that returns `Option`");
                }
            }
            body.extra.put(te, "option");
            return at.args().get(0);
        }
        if (!(t instanceof ErrorTy)) diag.error(te.start(), te.end(), "the `?` operator can only be applied to values of type `Result` or `Option`, not `" + show(t) + "`");
        return Types.ERROR;
    }

    record FormatInfo(List<FormatString.Piece> pieces, List<Expr> args) {
    }

    private Ty formatMacro(FormatMacro fm) {
        var target = fm.target();
        Ty targetTy = null;
        if (target != null) targetTy = expr(target, null);
        var format = fm.format();
        var exprs = fm.args();
        for (var arg : exprs) expr(arg, null);
        if (format != null) {
            var parsed = FormatString.parse(format.strVal());
            var error = parsed.error();
            if (error != null) {
                diag.error(format.start(), format.end(), error);
            } else {
                resolveFormat(fm, format, parsed, exprs);
            }
        } else if (!exprs.isEmpty()) {
            diag.error(fm.start(), fm.end(), "format argument must be a string literal");
        }
        if (target != null && targetTy != null) {
            var t = shallow(targetTy);
            while (t instanceof RefTy rt) t = shallow(rt.inner());
            var writeTrait = ck.langTraitOrNull("fmt_write");
            if (writeTrait != null && !(t instanceof ErrorTy)) {
                var r = solver.solve(new TraitRef(writeTrait, t, List.of()), env, infer, Solver.IGNORE);
                if (r.outcome() == Outcome.NO && !isAdt(t, "formatter")) {
                    diag.error(target.start(), target.end(), "cannot write into `" + show(targetTy) + "`");
                }
            }
            return fmtResult();
        }
        return switch (fm.kind()) {
            case FORMAT -> ck.string();
            case PANIC, UNREACHABLE, TODO, UNIMPLEMENTED -> Types.NEVER;
            case FORMAT_ARGS -> ck.string();
            default -> Types.UNIT;
        };
    }

    private boolean isAdt(Ty t, String lang) {
        return t instanceof AdtTy at && ck.lang.get(lang) == at.def();
    }

    private Ty fmtResult() {
        var resultAdt = ck.langAdt("result");
        var fmtModule = ck.res.resolveModulePath(List.of("fmt"), ck.res.stdRoot, Resolver.Ns.TYPE, true);
        Ty error = Types.ERROR;
        if (fmtModule instanceof ModuleDef m && m.types.get("Error") instanceof AdtDef err) error = new AdtTy(err, List.of());
        return new AdtTy(resultAdt, List.of(Types.UNIT, error));
    }

    private void resolveFormat(FormatMacro fm, LitExpr format, FormatString.Parsed parsed, List<Expr> exprs) {
        var names = fm.names();
        var used = new boolean[exprs.size()];
        var resolvedArgs = new ArrayList<Expr>();
        var positional = 0;
        for (var i = 0; i < names.size(); i++) {
            if (names.get(i) == null) positional++;
        }
        var pieces = parsed.pieces();
        for (var piece : pieces) {
            var arg = piece.arg();
            var spec = piece.spec();
            if (arg == null || spec == null) continue;
            var valueExpr = argExpr(fm, format, arg, exprs, names, used, positional);
            if (valueExpr == null) return;
            resolvedArgs.add(valueExpr);
            var t = body.types.getOrDefault(valueExpr, Types.ERROR);
            var widthArg = spec.widthArg();
            if (widthArg != null) {
                var w = argExpr(fm, format, widthArg, exprs, names, used, positional);
                if (w == null) return;
                if (!infer.unify(body.types.getOrDefault(w, Types.ERROR), Types.USIZE)) mismatch(w, Types.USIZE, body.types.getOrDefault(w, Types.ERROR));
                resolvedArgs.add(w);
            }
            var precArg = spec.precArg();
            if (precArg != null) {
                var pr = argExpr(fm, format, precArg, exprs, names, used, positional);
                if (pr == null) return;
                if (!infer.unify(body.types.getOrDefault(pr, Types.ERROR), Types.USIZE)) mismatch(pr, Types.USIZE, body.types.getOrDefault(pr, Types.ERROR));
                resolvedArgs.add(pr);
            }
            var traitName = switch (spec.type()) {
                case "?", "x?", "X?" -> "debug";
                case "" -> "display";
                default -> null;
            };
            if (traitName != null) {
                var trait = ck.langTraitOrNull(traitName);
                if (trait != null) {
                    var self = shallow(t);
                    while (self instanceof RefTy rt) self = shallow(rt.inner());
                    require(new TraitRef(trait, self, List.of()), valueExpr.start(), valueExpr.end());
                }
            }
        }
        for (var i = 0; i < exprs.size(); i++) {
            if (!used[i]) {
                var e = exprs.get(i);
                diag.error(e.start(), e.end(), names.get(i) != null ? "named argument never used" : (exprs.size() - countUsed(used) > 1 ? "multiple unused formatting arguments" : "argument never used"));
                break;
            }
        }
        body.extra.put(fm, new FormatInfo(pieces, resolvedArgs));
    }

    private static int countUsed(boolean[] used) {
        var n = 0;
        for (var b : used) {
            if (b) n++;
        }
        return n;
    }

    private @Nullable Expr argExpr(FormatMacro fm, LitExpr format, FormatString.ArgRef arg, List<Expr> exprs, List<@Nullable String> names, boolean[] used, int positional) {
        if (arg.index() >= 0) {
            if (arg.index() >= positional) {
                diag.error(format.start(), format.end(), positional == 0
                    ? "1 positional argument in format string, but no arguments were given"
                    : "invalid reference to positional argument " + arg.index() + " (there " + (positional == 1 ? "is 1 argument" : "are " + positional + " arguments") + ")");
                return null;
            }
            var seen = 0;
            for (var i = 0; i < exprs.size(); i++) {
                if (names.get(i) != null) continue;
                if (seen++ == arg.index()) {
                    used[i] = true;
                    return exprs.get(i);
                }
            }
            return null;
        }
        var name = arg.name();
        for (var i = 0; i < exprs.size(); i++) {
            if (name != null && name.equals(names.get(i))) {
                used[i] = true;
                return exprs.get(i);
            }
        }
        if (name == null) return null;
        var path = new Path(false, List.of(new PathSeg(name, null, format.start(), format.end())), format.start(), format.end());
        var pe = new PathExpr(path, null, format.start(), format.end());
        var local = lookupLocal(name);
        if (local != null) {
            local.used = true;
            body.res.put(pe, local);
            record(pe, local.type);
            return pe;
        }
        var def = ck.lookupValue(module, name);
        if (def instanceof ConstDef c) {
            body.res.put(pe, c);
            record(pe, c.type);
            return pe;
        }
        diag.error(format.start(), format.end(), "cannot find value `" + name + "` in this scope");
        return null;
    }

    private Ty vecMacro(VecMacro vm, @Nullable Ty expected) {
        Ty elem = null;
        if (expected != null && shallow(expected) instanceof AdtTy at && ck.isAdt(at, "vec") && at.args().size() == 1) elem = at.args().get(0);
        var repeatElem = vm.repeatElem();
        var repeatCount = vm.repeatCount();
        if (repeatElem != null && repeatCount != null) {
            var t = elem != null ? exprCoerce(repeatElem, elem) : expr(repeatElem, null);
            exprCoerce(repeatCount, Types.USIZE);
            if (elem == null) elem = t;
            var clone = ck.langTraitOrNull("clone");
            if (clone != null) require(new TraitRef(clone, elem, List.of()), repeatElem.start(), repeatElem.end());
            return ck.vec(elem);
        }
        if (elem == null) elem = infer.fresh(vm.start());
        for (var e : vm.elems()) exprCoerce(e, elem);
        return ck.vec(elem);
    }

    private Ty assertMacro(AssertMacro am) {
        var ops = am.operands();
        if (am.kind() == AssertKind.ASSERT) {
            if (!ops.isEmpty()) exprCoerce(ops.get(0), Types.BOOL);
        } else if (ops.size() == 2) {
            var l = expr(ops.get(0), null);
            var r = expr(ops.get(1), null);
            var ll = shallow(l);
            var rr = shallow(r);
            var eq = ck.langTraitOrNull("eq");
            if (isNumeric(derefPrim(ll)) && isNumeric(derefPrim(rr))) {
                if (!infer.unify(derefPrim(ll), derefPrim(rr))) diag.error(ops.get(1).start(), ops.get(1).end(), "mismatched types: expected `" + show(l) + "`, found `" + show(r) + "`");
            } else if (eq != null) {
                require(new TraitRef(eq, ll, List.of(rr)), am.start(), am.end());
            }
            var debug = ck.langTraitOrNull("debug");
            if (debug != null) {
                require(new TraitRef(debug, ll, List.of()), ops.get(0).start(), ops.get(0).end());
                require(new TraitRef(debug, rr, List.of()), ops.get(1).start(), ops.get(1).end());
            }
        }
        var message = am.message();
        if (message != null) formatMacro(message);
        return Types.UNIT;
    }

    private Ty matchesMacro(MatchesMacro mm) {
        var t = expr(mm.expr(), null);
        pushScope();
        pattern(mm.pat(), t, false);
        var guard = mm.guard();
        if (guard != null) condition(guard);
        popScope();
        return Types.BOOL;
    }

    private Ty dbgMacro(DbgMacro dm, @Nullable Ty expected) {
        var types = new ArrayList<Ty>();
        for (var arg : dm.args()) {
            var t = expr(arg, dm.args().size() == 1 ? expected : null);
            types.add(t);
            var debug = ck.langTraitOrNull("debug");
            if (debug != null) require(new TraitRef(debug, shallow(t), List.of()), arg.start(), arg.end());
        }
        if (types.isEmpty()) return Types.UNIT;
        if (types.size() == 1) return types.get(0);
        return new TupleTy(types);
    }

    private @Nullable Object bindingTarget(BindPat bp) {
        if (!bp.isPlain()) return null;
        var def = ck.lookupValue(module, bp.name());
        if (def instanceof VariantDef v && v.kind == StructKind.UNIT) return v;
        if (def instanceof ConstDef c && !c.isStatic) return c;
        return null;
    }

    void pattern(Pat p, Ty expected, boolean byRef) {
        patternInner(p, expected, byRef, false);
    }

    private void patternInner(Pat p, Ty expectedIn, boolean byRefIn, boolean byRefMutIn) {
        body.patTypes.put(p, expectedIn);
        var expected = expectedIn;
        var byRef = byRefIn;
        var byRefMut = byRefMutIn;

        if (p instanceof WildPat || p instanceof RestPat) return;
        if (p instanceof BindPat bp) {
            var target = bindingTarget(bp);
            if (target != null) {
                body.res.put(bp, target);
                var derefed = derefForPattern(expected);
                if (derefed.derefs > 0) body.extra.put(bp, new PatDerefs(derefed.derefs, expected));
                if (target instanceof VariantDef v) {
                    var t = derefForPattern(expected);
                    var adt = v.owner;
                    var args = new ArrayList<Ty>();
                    for (var tp : adt.generics) args.add(infer.fresh(bp.start()));
                    if (!infer.unify(t.type, new AdtTy(adt, args))) mismatchPat(p, t.type, new AdtTy(adt, args));
                    body.patTypes.put(p, t.type);
                } else if (target instanceof ConstDef c) {
                    var t = derefForPattern(expected);
                    if (!infer.unify(t.type, c.type)) mismatchPat(p, t.type, c.type);
                }
                return;
            }
            Ty bindTy = expected;
            if (bp.byRef()) {
                bindTy = new RefTy(expected, bp.refMut());
            } else if (byRef) {
                bindTy = new RefTy(expected, byRefMut);
            }
            var local = declare(bp.name(), bindTy, bp.mut(), bp.start(), bp.end());
            if (byRef && !bp.byRef()) {
                local.byRef = true;
                local.byRefMut = byRefMut;
            }
            body.bindings.put(bp, local);
            body.patTypes.put(p, bindTy);
            var sub = bp.sub();
            if (sub != null) patternInner(sub, expected, byRef, byRefMut);
            return;
        }
        if (p instanceof OrPat op) {
            var before = new HashSet<>(scopes.get(scopes.size() - 1).keySet());
            patternInner(op.alts().get(0), expected, byRef, byRefMut);
            var bound = new LinkedHashMap<String, Local>();
            for (var entry : scopes.get(scopes.size() - 1).entrySet()) {
                if (!before.contains(entry.getKey())) bound.put(entry.getKey(), entry.getValue());
            }
            for (var i = 1; i < op.alts().size(); i++) {
                pushScope();
                patternInner(op.alts().get(i), expected, byRef, byRefMut);
                var altBound = scopes.get(scopes.size() - 1);
                for (var entry : altBound.entrySet()) {
                    var first = bound.get(entry.getKey());
                    if (first == null) {
                        diag.error(op.alts().get(i).start(), op.alts().get(i).end(), "variable `" + entry.getKey() + "` is not bound in all patterns");
                    } else {
                        infer.unify(first.type, entry.getValue().type);
                        aliasBindings(op.alts().get(i), entry.getKey(), first);
                    }
                }
                popScope();
                for (var name : bound.keySet()) {
                    if (!altBound.containsKey(name)) diag.error(op.alts().get(i).start(), op.alts().get(i).end(), "variable `" + name + "` is not bound in all patterns");
                }
            }
            return;
        }

        var d = derefForPattern(expected);
        if (!(p instanceof RefPat)) {
            if (d.derefs > 0) {
                body.extra.put(p, new PatDerefs(d.derefs, expectedIn));
                byRef = true;
                byRefMut = d.mut && (byRefMutIn || !byRefIn);
                if (!d.mut) byRefMut = false;
            }
            expected = d.type;
            body.patTypes.put(p, expected);
        }

        if (p instanceof LitPat lp) {
            var lit = lp.lit();
            var t = expr(lit, expected);
            var exp = shallow(expected);
            if (isStrRef(shallow(t)) && (exp.equals(Types.STR) || isStrRef(exp))) return;
            if (!infer.unify(t, expected)) mismatchPat(p, expected, t);
            return;
        }
        if (p instanceof RangePat rp) {
            var lo = rp.lo();
            var hi = rp.hi();
            if (lo != null) {
                var t = expr(lo, expected);
                if (!infer.unify(t, expected)) mismatchPat(p, expected, t);
            }
            if (hi != null) {
                var t = expr(hi, expected);
                if (!infer.unify(t, expected)) mismatchPat(p, expected, t);
            }
            var s = shallow(expected);
            if (!(isNumeric(s) || s.equals(Types.CHAR) || s instanceof ErrorTy)) {
                diag.error(p.start(), p.end(), "only `char` and numeric types are allowed in range patterns");
            }
            return;
        }
        if (p instanceof TuplePat tp) {
            var exp = shallow(expected);
            var elems = tp.elems();
            var restIndex = -1;
            for (var i = 0; i < elems.size(); i++) {
                if (elems.get(i) instanceof RestPat) restIndex = i;
            }
            if (exp instanceof TupleTy tt) {
                var n = tt.elems().size();
                if (restIndex < 0 && elems.size() != n) {
                    diag.error(p.start(), p.end(), "mismatched types: expected a tuple with " + n + " element" + (n == 1 ? "" : "s") + ", found one with " + elems.size() + " element" + (elems.size() == 1 ? "" : "s"));
                    return;
                }
                var after = restIndex < 0 ? 0 : elems.size() - restIndex - 1;
                for (var i = 0; i < elems.size(); i++) {
                    if (i == restIndex) continue;
                    var index = restIndex >= 0 && i > restIndex ? n - after + (i - restIndex - 1) : i;
                    if (index < n) patternInner(elems.get(i), tt.elems().get(index), byRef, byRefMut);
                }
                return;
            }
            if (exp instanceof InferTy it && it.var().kind == TyVar.Kind.GENERAL && restIndex < 0) {
                var types = new ArrayList<Ty>();
                for (var e : elems) types.add(infer.fresh(e.start()));
                infer.unify(exp, new TupleTy(types));
                for (var i = 0; i < elems.size(); i++) patternInner(elems.get(i), types.get(i), byRef, byRefMut);
                return;
            }
            if (!(exp instanceof ErrorTy)) mismatchPat(p, expected, null);
            return;
        }
        if (p instanceof RefPat rp) {
            var exp = shallow(expected);
            if (exp instanceof RefTy rt) {
                if (rp.mut() && !rt.mut()) diag.error(p.start(), p.end(), "mismatched types: expected `" + show(exp) + "`, found `&mut _`");
                patternInner(rp.inner(), rt.inner(), false, false);
                return;
            }
            if (exp instanceof InferTy) {
                var inner = infer.fresh(p.start());
                infer.unify(exp, new RefTy(inner, rp.mut()));
                patternInner(rp.inner(), inner, false, false);
                return;
            }
            if (!(exp instanceof ErrorTy)) diag.error(p.start(), p.end(), "mismatched types: expected `" + show(exp) + "`, found `&_`");
            return;
        }
        if (p instanceof SlicePat sp) {
            var exp = shallow(expected);
            Ty elem;
            long len = -1;
            if (exp instanceof ArrayTy at) {
                elem = at.elem();
                len = at.len();
            } else if (exp instanceof SliceTy st) {
                elem = st.elem();
            } else {
                if (!(exp instanceof ErrorTy)) diag.error(p.start(), p.end(), "expected an array or slice, found `" + show(exp) + "`");
                return;
            }
            var hasRest = false;
            for (var e : sp.elems()) {
                if (e instanceof RestPat || (e instanceof BindPat bp && bp.sub() instanceof RestPat)) {
                    hasRest = true;
                    var restTy = exp instanceof ArrayTy ? new ArrayTy(elem, len < 0 ? -1 : len - (sp.elems().size() - 1)) : new SliceTy(elem);
                    if (e instanceof BindPat bp) {
                        Ty bindTy = byRef ? new RefTy(restTy, byRefMut) : restTy;
                        var local = declare(bp.name(), bindTy, bp.mut(), bp.start(), bp.end());
                        body.bindings.put(bp, local);
                        body.patTypes.put(e, bindTy);
                    }
                } else {
                    patternInner(e, elem, byRef, byRefMut);
                }
            }
            if (len >= 0 && !hasRest && sp.elems().size() != len) {
                diag.error(p.start(), p.end(), "pattern requires " + sp.elems().size() + " element" + (sp.elems().size() == 1 ? "" : "s") + " but array has " + len);
            }
            return;
        }
        if (p instanceof PathPat pp) {
            var target = patternPath(pp.path(), p);
            if (target == null) return;
            if (target.def() instanceof VariantDef v) {
                if (v.kind != StructKind.UNIT) {
                    diag.error(p.start(), p.end(), "expected unit struct, unit variant or constant, found " + (v.kind == StructKind.TUPLE ? "tuple" : "struct") + " variant `" + pp.path().text() + "`");
                }
                var adtTy = new AdtTy(v.owner, target.args());
                if (!infer.unify(expected, adtTy)) mismatchPat(p, expected, adtTy);
                body.res.put(pp, target);
            } else if (target.def() instanceof ConstDef c) {
                if (!infer.unify(expected, c.type)) mismatchPat(p, expected, c.type);
                body.res.put(pp, c);
            } else if (target.def() instanceof Solver.AssocConst ac) {
                body.res.put(pp, ac);
            }
            return;
        }
        if (p instanceof TupleStructPat tp) {
            var target = patternPath(tp.path(), p);
            if (target == null) {
                for (var e : tp.elems()) patternInner(e, Types.ERROR, byRef, byRefMut);
                return;
            }
            if (!(target.def() instanceof VariantDef v) || v.kind != StructKind.TUPLE) {
                diag.error(p.start(), p.end(), "expected tuple struct or tuple variant, found `" + tp.path().text() + "`");
                return;
            }
            var adtTy = new AdtTy(v.owner, target.args());
            if (!infer.unify(expected, adtTy)) {
                mismatchPat(p, expected, adtTy);
                return;
            }
            body.res.put(tp, target);
            var map = Infer.mapOf(v.owner.generics, target.args());
            var elems = tp.elems();
            var restIndex = -1;
            for (var i = 0; i < elems.size(); i++) {
                if (elems.get(i) instanceof RestPat) restIndex = i;
            }
            var n = v.fields.size();
            if (restIndex < 0 && elems.size() != n) {
                diag.error(p.start(), p.end(), "this pattern has " + elems.size() + " field" + (elems.size() == 1 ? "" : "s") + ", but the corresponding tuple " + (v.owner.isEnum() ? "variant" : "struct") + " has " + n + " field" + (n == 1 ? "" : "s"));
                return;
            }
            var after = restIndex < 0 ? 0 : elems.size() - restIndex - 1;
            for (var i = 0; i < elems.size(); i++) {
                if (i == restIndex) continue;
                var index = restIndex >= 0 && i > restIndex ? n - after + (i - restIndex - 1) : i;
                if (index < n) patternInner(elems.get(i), substNorm(v.fields.get(index).type, map), byRef, byRefMut);
            }
            return;
        }
        if (p instanceof StructPat sp) {
            var target = patternPath(sp.path(), p);
            if (target == null) {
                for (var f : sp.fields()) patternInner(f.pat(), Types.ERROR, byRef, byRefMut);
                return;
            }
            if (!(target.def() instanceof VariantDef v)) {
                diag.error(p.start(), p.end(), "expected struct, variant or union type, found `" + sp.path().text() + "`");
                return;
            }
            var adtTy = new AdtTy(v.owner, target.args());
            if (!infer.unify(expected, adtTy)) {
                mismatchPat(p, expected, adtTy);
                return;
            }
            body.res.put(sp, target);
            var map = Infer.mapOf(v.owner.generics, target.args());
            var seen = new HashSet<String>();
            for (var f : sp.fields()) {
                var def = v.field(f.name());
                if (def == null) {
                    diag.error(f.start(), f.end(), (v.owner.isEnum() ? "variant `" + v.owner.name + "::" + v.name + "`" : "struct `" + v.owner.name + "`") + " does not have a field named `" + f.name() + "`");
                    continue;
                }
                seen.add(f.name());
                patternInner(f.pat(), substNorm(def.type, map), byRef, byRefMut);
            }
            if (!sp.rest()) {
                var missing = new ArrayList<String>();
                for (var def : v.fields) {
                    if (!seen.contains(def.name)) missing.add("`" + def.name + "`");
                }
                if (!missing.isEmpty()) {
                    diag.error(p.start(), p.end(), "pattern does not mention field" + (missing.size() == 1 ? " " : "s ") + String.join(", ", missing) + " (add `..` to ignore the rest)");
                }
            }
        }
    }

    private void aliasBindings(Pat p, String name, Local first) {
        if (p instanceof BindPat bp && bp.name().equals(name) && body.bindings.containsKey(bp)) {
            var old = body.bindings.get(bp);
            body.locals.remove(old);
            body.bindings.put(bp, first);
        }
        if (p instanceof TuplePat tp) {
            for (var e : tp.elems()) aliasBindings(e, name, first);
        }
        if (p instanceof TupleStructPat tp) {
            for (var e : tp.elems()) aliasBindings(e, name, first);
        }
        if (p instanceof StructPat sp) {
            for (var f : sp.fields()) aliasBindings(f.pat(), name, first);
        }
        if (p instanceof RefPat rp) aliasBindings(rp.inner(), name, first);
        if (p instanceof SlicePat sp) {
            for (var e : sp.elems()) aliasBindings(e, name, first);
        }
        if (p instanceof OrPat op) {
            for (var e : op.alts()) aliasBindings(e, name, first);
        }
        if (p instanceof BindPat bp && bp.sub() != null) aliasBindings(bp.sub(), name, first);
    }

    private record Derefed(Ty type, int derefs, boolean mut) {
    }

    record PatDerefs(int count, Ty from) {
    }

    private Derefed derefForPattern(Ty t) {
        var x = shallow(t);
        var n = 0;
        var mut = true;
        while (x instanceof RefTy rt) {
            if (!rt.mut()) mut = false;
            x = shallow(rt.inner());
            n++;
        }
        return new Derefed(x, n, mut);
    }

    private @Nullable TypedRes patternPath(Path path, Pat p) {
        var segs = path.segs();
        if (segs.size() == 1) {
            var name = segs.get(0).name();
            if (name.equals("Self") && scope.self != null && shallow(scope.self) instanceof AdtTy at && !at.def().isEnum()) {
                return new TypedRes(at.def().struct(), at.args());
            }
            var def = ck.lookupValue(module, name);
            if (def == null) def = ck.lookupType(module, name);
            if (def instanceof FnDef f && f.ctor != null) def = f.ctor;
            if (def instanceof VariantDef v) return new TypedRes(v, freshArgs(v.owner, p));
            if (def instanceof AdtDef adt && !adt.isEnum()) return new TypedRes(adt.struct(), freshArgs(adt, p));
            if (def instanceof ConstDef c) return new TypedRes(c, List.of());
            diag.error(p.start(), p.end(), "cannot find tuple struct or tuple variant `" + name + "` in this scope");
            return null;
        }
        var prefix = new Path(path.global(), segs.subList(0, segs.size() - 1), path.start(), segs.get(segs.size() - 2).end());
        var last = segs.get(segs.size() - 1).name();
        if (segs.get(0).name().equals("Self") && segs.size() == 2 && scope.self != null && shallow(scope.self) instanceof AdtTy at && at.def().isEnum()) {
            var v = at.def().variant(last);
            if (v != null) return new TypedRes(v, at.args());
        }
        var target = ck.resolveTypePath(prefix, scope, diag, false);
        if (target instanceof AdtDef adt && adt.isEnum()) {
            var v = adt.variant(last);
            if (v != null) {
                var args = ck.lowerGenericArgs(adt.generics, segs.get(segs.size() - 2), scope, diag, p.start(), p.end(), adt.name, false);
                return new TypedRes(v, args);
            }
            diag.error(p.start(), p.end(), "no variant named `" + last + "` found for enum `" + adt.name + "`");
            return null;
        }
        if (target instanceof ModuleDef m) {
            var def = ck.res.lookup(m, last, Resolver.Ns.VALUE, false);
            if (def == null) def = ck.res.lookup(m, last, Resolver.Ns.TYPE, false);
            if (def instanceof FnDef f && f.ctor != null) def = f.ctor;
            if (def instanceof VariantDef v) return new TypedRes(v, freshArgs(v.owner, p));
            if (def instanceof AdtDef adt && !adt.isEnum()) return new TypedRes(adt.struct(), freshArgs(adt, p));
            if (def instanceof ConstDef c) return new TypedRes(c, List.of());
        }
        if (target instanceof TypeAliasDef || target instanceof PrimKind || target instanceof AdtDef) {
            var self = lower(new PathType(prefix, null, prefix.start(), prefix.end()));
            if (shallow(self) instanceof AdtTy at && at.def().isEnum()) {
                var v = at.def().variant(last);
                if (v != null) return new TypedRes(v, at.args());
            }
            var item = solver.assocItem(self, last, env, infer);
            if (item instanceof Solver.AssocConst ac) return new TypedRes(ac, ac.typeArgs());
        }
        diag.error(p.start(), p.end(), "failed to resolve `" + path.text() + "` in a pattern");
        return null;
    }

    private List<Ty> freshArgs(AdtDef adt, Pat p) {
        var args = new ArrayList<Ty>();
        for (var tp : adt.generics) args.add(infer.fresh(p.start()));
        return args;
    }

    private void mismatchPat(Pat p, Ty expected, @Nullable Ty found) {
        if (hasError(expected) || (found != null && hasError(found))) return;
        diag.error(p.start(), p.end(), "mismatched types: expected `" + show(expected) + "`, found " + (found == null ? "a different pattern" : "`" + show(found) + "`"));
    }

    private boolean irrefutable(Pat p) {
        if (p instanceof WildPat || p instanceof RestPat) return true;
        if (p instanceof BindPat bp) {
            if (body.res.get(bp) != null) return false;
            var sub = bp.sub();
            return sub == null || irrefutable(sub);
        }
        if (p instanceof TuplePat tp) {
            for (var e : tp.elems()) {
                if (!irrefutable(e)) return false;
            }
            return true;
        }
        if (p instanceof RefPat rp) return irrefutable(rp.inner());
        if (p instanceof TupleStructPat tp) {
            var target = body.res.get(tp);
            if (target instanceof TypedRes tr && tr.def() instanceof VariantDef v && v.owner.isEnum() && v.owner.variants.size() > 1) return false;
            for (var e : tp.elems()) {
                if (!irrefutable(e)) return false;
            }
            return true;
        }
        if (p instanceof StructPat sp) {
            var target = body.res.get(sp);
            if (target instanceof TypedRes tr && tr.def() instanceof VariantDef v && v.owner.isEnum() && v.owner.variants.size() > 1) return false;
            for (var f : sp.fields()) {
                if (!irrefutable(f.pat())) return false;
            }
            return true;
        }
        if (p instanceof SlicePat sp) {
            var t = shallow(body.patTypes.getOrDefault(p, Types.ERROR));
            if (t instanceof ArrayTy) {
                for (var e : sp.elems()) {
                    if (!irrefutable(e)) return false;
                }
                return true;
            }
            return false;
        }
        if (p instanceof OrPat) return false;
        return false;
    }
}
