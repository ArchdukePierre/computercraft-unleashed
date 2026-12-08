// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.rust.Checker.Adjust;
import dan200.computercraft.core.lang.rust.Checker.AdjustKind;
import dan200.computercraft.core.lang.rust.Checker.Callee;
import dan200.computercraft.core.lang.rust.Checker.CalleeKind;
import dan200.computercraft.core.lang.rust.Checker.ImplSource;
import dan200.computercraft.core.lang.rust.Checker.ParamEnv;
import dan200.computercraft.core.lang.rust.Checker.SourceKind;
import dan200.computercraft.core.lang.rust.Types.*;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Solver {
    enum Outcome { YES, NO, AMBIG }

    record Result(Outcome outcome, @Nullable ImplSource source) {
        static final Result NO = new Result(Outcome.NO, null);
        static final Result AMBIG = new Result(Outcome.AMBIG, null);

        boolean holds() {
            return outcome != Outcome.NO;
        }
    }

    interface Pending {
        void add(TraitRef goal);
    }

    static final Pending IGNORE = goal -> {
    };

    private static final int MAX_DEPTH = 24;

    final Checker ck;

    Solver(Checker ck) {
        this.ck = ck;
    }

    Result solve(TraitRef goal, ParamEnv env, Infer infer, Pending pending) {
        return solve(goal, env, infer, pending, 0);
    }

    Result solve(TraitRef goalIn, ParamEnv env, Infer infer, Pending pending, int depth) {
        dan200.computercraft.core.lang.Languages.checkCancelled();
        if (depth > MAX_DEPTH) return Result.AMBIG;
        var args = goalIn.args();
        if (!args.isEmpty()) {
            var normalized = new ArrayList<Ty>(args.size());
            for (var a : args) normalized.add(normalizeIn(a, env, infer, 0));
            args = normalized;
        }
        var goal = new TraitRef(goalIn.def(), normalizeShallow(infer.shallow(goalIn.self()), env, infer), args);
        var self = goal.self();
        var def = goal.def();

        if (self instanceof ErrorTy) return new Result(Outcome.YES, new ImplSource(SourceKind.BUILTIN, null, List.of()));
        if (self instanceof InferTy it) {
            if (it.var().kind == TyVar.Kind.GENERAL) return Result.AMBIG;
            return anyNumberImpl(goal, env, infer, it.var().kind == TyVar.Kind.INT) ? Result.AMBIG : Result.NO;
        }
        if (self.equals(Types.NEVER)) return new Result(Outcome.YES, new ImplSource(SourceKind.BUILTIN, null, List.of()));

        var builtin = def.builtin;
        if (builtin != null) {
            switch (builtin) {
                case "sized", "auto":
                    return new Result(Outcome.YES, new ImplSource(SourceKind.BUILTIN, null, List.of()));
                case "copy":
                    if (isBuiltinCopy(self)) return new Result(Outcome.YES, new ImplSource(SourceKind.BUILTIN, null, List.of()));
                    break;
                case "fn", "fn_mut", "fn_once":
                    return solveFn(goal, env, infer, pending, depth);
                default:
                    break;
            }
        }

        if (self instanceof ParamTy || self instanceof ProjTy || (!env.preds().isEmpty() && mentionsParam(self))) {
            var fromEnv = solveFromEnv(goal, env, infer);
            if (fromEnv != null) return fromEnv;
        }
        if (self instanceof DynTy dyn) {
            var found = matchDyn(goal, dyn, infer);
            if (found) return new Result(Outcome.YES, new ImplSource(SourceKind.DYN, null, List.of()));
        }
        if (self instanceof ParamTy pt && ck.opaqueParams.containsKey(pt.param())) {
            var fn = ck.opaqueParams.get(pt.param());
            var bounds = fn == null ? null : ck.opaqueBounds.get(fn);
            if (bounds != null) {
                for (var bound : bounds) {
                    if (traitImplies(bound, goal, infer)) return new Result(Outcome.YES, new ImplSource(SourceKind.PARAM, null, List.of()));
                }
            }
        }

        var result = solveFromImpls(goal, env, infer, pending, depth);
        if (result.outcome() != Outcome.NO) return result;

        if (self instanceof ArrayTy at && !"copy".equals(builtin)) {
            var slice = solveFromImpls(new TraitRef(def, new SliceTy(at.elem()), goal.args()), env, infer, pending, depth);
            if (slice.outcome() != Outcome.NO) return slice;
        }
        return Result.NO;
    }

    private static boolean mentionsParam(Ty t) {
        if (t instanceof ParamTy) return true;
        for (var child : Infer.children(t)) {
            if (mentionsParam(child)) return true;
        }
        return false;
    }

    private boolean anyNumberImpl(TraitRef goal, ParamEnv env, Infer infer, boolean integer) {
        for (var kind : PrimKind.values()) {
            if (integer ? !kind.integer : !kind.isFloat()) continue;
            var snap = infer.snapshot();
            var r = solveFromImpls(new TraitRef(goal.def(), Types.prim(kind), goal.args()), env, infer, IGNORE, MAX_DEPTH - 4);
            infer.rollback(snap);
            if (r.outcome() != Outcome.NO) return true;
            if (goal.def().builtin != null) return true;
        }
        return false;
    }

    boolean isBuiltinCopy(Ty ty) {
        if (ty instanceof Prim p) return p.kind() != PrimKind.STR;
        if (ty instanceof RefTy rt) return !rt.mut();
        if (ty instanceof FnPtrTy || ty instanceof FnDefTy) return true;
        if (ty instanceof TupleTy tt) {
            for (var e : tt.elems()) {
                if (!isBuiltinCopy(e) && !(e instanceof AdtTy at && ck.isCopy(at))) return false;
            }
            return true;
        }
        if (ty instanceof ArrayTy at) return isBuiltinCopy(at.elem()) || ck.isCopy(at.elem());
        return false;
    }

    boolean traitImplies(TraitRef known, TraitRef goal, Infer infer) {
        return traitImplies(known, goal, infer, 0);
    }

    private boolean traitImplies(TraitRef known, TraitRef goal, Infer infer, int depth) {
        if (depth > 8) return false;
        if (known.def() == goal.def()) {
            var snap = infer.snapshot();
            if (infer.unify(known.self(), goal.self()) && infer.unifyAll(known.args(), goal.args())) return true;
            infer.rollback(snap);
        }
        for (var sup : ck.supertraitsOf(known)) {
            if (traitImplies(sup, goal, infer, depth + 1)) return true;
        }
        var builtin = known.def().builtin;
        var goalBuiltin = goal.def().builtin;
        if (builtin != null && goalBuiltin != null && builtin.startsWith("fn") && goalBuiltin.startsWith("fn")) {
            var rank = rank(builtin);
            if (rank >= rank(goalBuiltin)) {
                var snap = infer.snapshot();
                if (infer.unify(known.self(), goal.self()) && infer.unifyAll(known.args(), goal.args())) return true;
                infer.rollback(snap);
            }
        }
        return false;
    }

    private static int rank(String fnTrait) {
        return switch (fnTrait) {
            case "fn" -> 3;
            case "fn_mut" -> 2;
            default -> 1;
        };
    }

    private @Nullable Result solveFromEnv(TraitRef goal, ParamEnv env, Infer infer) {
        for (var pred : env.preds()) {
            if (traitImplies(pred, goal, infer)) return new Result(Outcome.YES, new ImplSource(SourceKind.PARAM, null, List.of()));
        }
        if (goal.self() instanceof ProjTy proj) {
            var assoc = proj.trait().def().types.get(proj.name());
            if (assoc != null) {
                var map = traitMap(proj.trait());
                for (var bound : assoc.bounds) {
                    if (traitImplies(Infer.substRef(bound, map), goal, infer)) return new Result(Outcome.YES, new ImplSource(SourceKind.PARAM, null, List.of()));
                }
            }
        }
        if (goal.self() instanceof ParamTy pt) {
            for (var bound : pt.param().bounds) {
                if (traitImplies(bound, goal, infer)) return new Result(Outcome.YES, new ImplSource(SourceKind.PARAM, null, List.of()));
            }
        }
        return null;
    }

    Map<TypeParam, Ty> traitMap(TraitRef ref) {
        var map = new HashMap<TypeParam, Ty>();
        map.put(ref.def().self, ref.self());
        for (var i = 0; i < ref.def().generics.size() && i < ref.args().size(); i++) map.put(ref.def().generics.get(i), ref.args().get(i));
        return map;
    }

    private boolean matchDyn(TraitRef goal, DynTy dyn, Infer infer) {
        var principal = new TraitRef(dyn.trait().def(), dyn, dyn.trait().args());
        return traitImplies(principal, goal, infer);
    }

    private Result solveFn(TraitRef goal, ParamEnv env, Infer infer, Pending pending, int depth) {
        var self = infer.shallow(goal.self());
        var argsTuple = goal.args().isEmpty() ? null : goal.args().get(0);
        List<Ty> params = null;
        if (self instanceof ClosureTy ct) {
            params = ct.params();
        } else if (self instanceof FnPtrTy ft) {
            params = ft.params();
        } else if (self instanceof FnDefTy fd) {
            params = instantiateSig(fd).params();
        } else if (self instanceof RefTy rt) {
            return solve(new TraitRef(goal.def(), rt.inner(), goal.args()), env, infer, pending, depth + 1);
        } else if (self instanceof ParamTy || self instanceof ProjTy) {
            var fromEnv = solveFromEnv(goal, env, infer);
            return fromEnv == null ? Result.NO : fromEnv;
        } else if (self instanceof DynTy dyn) {
            return matchDyn(goal, dyn, infer) ? new Result(Outcome.YES, new ImplSource(SourceKind.DYN, null, List.of())) : Result.NO;
        } else if (self instanceof AdtTy at && ck.isAdt(at, "box") && !at.args().isEmpty()) {
            return solve(new TraitRef(goal.def(), at.args().get(0), goal.args()), env, infer, pending, depth + 1);
        } else if (self instanceof AdtTy at && ck.isAdt(at, "rc") && !at.args().isEmpty()) {
            return solve(new TraitRef(goal.def(), at.args().get(0), goal.args()), env, infer, pending, depth + 1);
        }
        if (params == null) return Result.NO;
        if (argsTuple != null) {
            var snap = infer.snapshot();
            if (!infer.unify(argsTuple, new TupleTy(params))) {
                infer.rollback(snap);
                return Result.NO;
            }
        }
        return new Result(Outcome.YES, new ImplSource(SourceKind.BUILTIN, null, List.of()));
    }

    FnPtrTy instantiateSig(FnDefTy fd) {
        var map = Infer.mapOf(fd.def().generics, fd.args());
        return new FnPtrTy(Infer.substAll(fd.def().params, map), Infer.subst(fd.def().ret, map));
    }

    private Result solveFromImpls(TraitRef goal, ParamEnv env, Infer infer, Pending pending, int depth) {
        var impls = ck.traitImpls.get(goal.def());
        if (impls == null) return Result.NO;
        ImplDef found = null;
        var count = 0;
        var anyAmbiguous = false;
        for (var impl : impls) {
            if (!headCompatible(impl.self, goal.self(), infer)) continue;
            var snap = infer.snapshot();
            var match = matchImpl(impl, goal, env, infer, IGNORE, depth);
            infer.rollback(snap);
            if (match == null) continue;
            if (match.ambiguous) anyAmbiguous = true;
            count++;
            if (found == null) found = impl;
            if (count > 1 && !infer.hasVars(goal.self()) && !anyHasVars(goal.args(), infer)) break;
        }
        if (found == null) return Result.NO;
        if (count > 1 && (infer.hasVars(goal.self()) || anyHasVars(goal.args(), infer))) return Result.AMBIG;
        var match = matchImpl(found, goal, env, infer, pending, depth);
        if (match == null) return Result.NO;
        return new Result(Outcome.YES, new ImplSource(SourceKind.IMPL, found, match.args));
    }

    private static boolean hasOpenProjection(Ty t) {
        if (t instanceof ProjTy pt) return !(pt.trait().self() instanceof ParamTy);
        for (var child : Infer.children(t)) {
            if (hasOpenProjection(child)) return true;
        }
        return false;
    }

    private static boolean anyHasVars(List<Ty> types, Infer infer) {
        for (var t : types) {
            if (infer.hasVars(t)) return true;
        }
        return false;
    }

    private boolean headCompatible(Ty implSelf, Ty self, Infer infer) {
        if (implSelf instanceof ParamTy) return true;
        var s = infer.shallow(self);
        if (s instanceof InferTy || s instanceof ErrorTy) return true;
        if (implSelf instanceof AdtTy a) return s instanceof AdtTy b && a.def() == b.def();
        if (implSelf instanceof Prim a) return s instanceof Prim b && a.kind() == b.kind();
        if (implSelf instanceof RefTy) return s instanceof RefTy;
        if (implSelf instanceof TupleTy a) return s instanceof TupleTy b && a.elems().size() == b.elems().size();
        if (implSelf instanceof SliceTy) return s instanceof SliceTy;
        if (implSelf instanceof ArrayTy) return s instanceof ArrayTy;
        if (implSelf instanceof DynTy a) return s instanceof DynTy b && a.trait().def() == b.trait().def();
        return true;
    }

    private record Match(List<Ty> args, boolean ambiguous) {
    }

    private @Nullable Match matchImpl(ImplDef impl, TraitRef goal, ParamEnv env, Infer infer, Pending pending, int depth) {
        var trait = impl.trait;
        if (trait == null) return null;
        var fresh = new ArrayList<Ty>();
        for (var tp : impl.generics) fresh.add(infer.fresh(-1));
        var map = Infer.mapOf(impl.generics, fresh);
        if (!infer.unify(Infer.subst(impl.self, map), goal.self())) return null;
        var implArgs = Infer.substAll(trait.args(), map);
        if (!infer.unifyAll(implArgs, goal.args())) return null;
        var ambiguous = false;
        for (var pred : impl.predicates) {
            var sub = Infer.substRef(pred, map);
            var r = solve(sub, env, infer, pending, depth + 1);
            if (r.outcome() == Outcome.NO) return null;
            if (r.outcome() == Outcome.AMBIG) {
                ambiguous = true;
                pending.add(sub);
            }
        }
        var projs = ck.implProjs.get(impl);
        if (projs != null) {
            for (var proj : projs) {
                var value = normalize(new ProjTy(Infer.substRef(proj.trait(), map), proj.name()), env, infer);
                if (value == null) continue;
                var lhs = normalizeIn(value, env, infer, 0);
                var rhs = normalizeIn(Infer.subst(proj.value(), map), env, infer, 0);
                if (hasOpenProjection(lhs) || hasOpenProjection(rhs)) {
                    ambiguous = true;
                    continue;
                }
                if (!infer.unify(lhs, rhs)) return null;
            }
        }
        return new Match(fresh, ambiguous);
    }

    @Nullable Ty normalize(ProjTy proj, ParamEnv env, Infer infer) {
        var trait = proj.trait();
        var self = normalizeShallow(infer.shallow(trait.self()), env, infer);
        var ref = new TraitRef(trait.def(), self, trait.args());
        if (self instanceof InferTy it && it.var().kind == TyVar.Kind.GENERAL) return null;

        for (var pp : env.projs()) {
            if (!pp.name().equals(proj.name()) || pp.trait().def() != trait.def()) continue;
            var snap = infer.snapshot();
            if (infer.unify(pp.trait().self(), self) && infer.unifyAll(pp.trait().args(), ref.args())) return pp.value();
            infer.rollback(snap);
        }
        if (self instanceof DynTy dyn) {
            var bound = dyn.assoc().get(proj.name());
            if (bound != null) return bound;
        }
        if (self instanceof ProjTy inner) {
            var assoc = inner.trait().def().types.get(inner.name());
            if (assoc != null && !assoc.projs.isEmpty()) {
                var map = traitMap(inner.trait());
                for (var pp : assoc.projs) {
                    if (!pp.name().equals(proj.name()) || pp.trait().def() != trait.def()) continue;
                    var snap = infer.snapshot();
                    var ppTrait = Infer.substRef(pp.trait(), map);
                    if (infer.unify(ppTrait.self(), self) && infer.unifyAll(ppTrait.args(), ref.args())) return Infer.subst(pp.value(), map);
                    infer.rollback(snap);
                }
            }
        }
        if (trait.def().builtin != null && proj.name().equals("Output")) {
            var fnSelf = self;
            while (fnSelf instanceof RefTy rt) fnSelf = infer.shallow(rt.inner());
            if (fnSelf instanceof AdtTy at && (ck.isAdt(at, "box") || ck.isAdt(at, "rc")) && !at.args().isEmpty()) {
                fnSelf = infer.shallow(at.args().get(0));
            }
            if (fnSelf instanceof ClosureTy ct) return ct.ret();
            if (fnSelf instanceof FnPtrTy ft) return ft.ret();
            if (fnSelf instanceof FnDefTy fd) return instantiateSig(fd).ret();
            if (fnSelf instanceof DynTy dyn) {
                var bound = dyn.assoc().get("Output");
                if (bound != null) return bound;
            }
        }
        if (self instanceof ParamTy pt) {
            var opaque = ck.opaqueParams.get(pt.param());
            if (opaque != null) {
                var projs = ck.fnProjs.get(opaque);
                if (projs != null) {
                    for (var pp : projs) {
                        if (pp.name().equals(proj.name()) && pp.trait().def() == trait.def()) return pp.value();
                    }
                }
            }
        }
        var result = solve(ref, env, infer, IGNORE);
        if (self instanceof ParamTy || self instanceof ProjTy) {
            var source = result.source();
            if (result.outcome() != Outcome.YES || source == null || source.kind() != SourceKind.IMPL) return new ProjTy(ref, proj.name());
        }
        var source = result.source();
        if (result.outcome() == Outcome.YES && source != null && source.kind() == SourceKind.IMPL) {
            var impl = source.impl();
            if (impl == null) return null;
            var map = Infer.mapOf(impl.generics, source.implArgs());
            var value = impl.types.get(proj.name());
            if (value != null) return Infer.subst(value, map);
            var assoc = trait.def().types.get(proj.name());
            if (assoc != null && assoc.deflt != null) return Infer.subst(assoc.deflt, traitMap(ref));
        }
        return null;
    }

    Ty normalizeIn(Ty ty, ParamEnv env, Infer infer, int depth) {
        Languages.checkCancelled();
        var t = infer.shallow(ty);
        if (depth > 16) return t;
        if (t instanceof ProjTy) {
            var n = normalizeShallow(t, env, infer);
            return n instanceof ProjTy ? n : normalizeIn(n, env, infer, depth + 1);
        }
        if (t instanceof TupleTy tt && !tt.elems().isEmpty()) {
            var out = new ArrayList<Ty>();
            for (var e : tt.elems()) out.add(normalizeIn(e, env, infer, depth + 1));
            return new TupleTy(out);
        }
        if (t instanceof RefTy rt) return new RefTy(normalizeIn(rt.inner(), env, infer, depth + 1), rt.mut());
        if (t instanceof AdtTy at && !at.args().isEmpty()) {
            var out = new ArrayList<Ty>();
            for (var e : at.args()) out.add(normalizeIn(e, env, infer, depth + 1));
            return new AdtTy(at.def(), out);
        }
        if (t instanceof SliceTy st) return new SliceTy(normalizeIn(st.elem(), env, infer, depth + 1));
        if (t instanceof ArrayTy at) return new ArrayTy(normalizeIn(at.elem(), env, infer, depth + 1), at.len());
        return t;
    }

    Ty normalizeShallow(Ty ty, ParamEnv env, Infer infer) {
        var t = ty;
        for (var i = 0; i < 8 && t instanceof ProjTy proj; i++) {
            var value = normalize(proj, env, infer);
            if (value == null || value.equals(proj)) return t;
            t = infer.shallow(value);
        }
        return t;
    }

    record Pick(Callee callee, List<Adjust> adjust, Ty selfType) {
    }

    record Step(Ty type, List<Adjust> adjust) {
    }

    List<Step> autoderef(Ty start, ParamEnv env, Infer infer) {
        var steps = new ArrayList<Step>();
        var current = normalizeShallow(infer.shallow(start), env, infer);
        var adjust = new ArrayList<Adjust>();
        for (var i = 0; i < 10; i++) {
            steps.add(new Step(current, List.copyOf(adjust)));
            Ty next = null;
            if (current instanceof RefTy rt) {
                next = rt.inner();
                adjust.add(new Adjust(AdjustKind.DEREF, next, null));
            } else if (current instanceof AdtTy) {
                var target = derefTarget(current, env, infer);
                if (target != null) {
                    next = target.ret();
                    adjust.add(new Adjust(AdjustKind.OVERLOADED_DEREF, next, target.callee()));
                }
            } else if (current instanceof ArrayTy at) {
                next = new SliceTy(at.elem());
                adjust.add(new Adjust(AdjustKind.UNSIZE_ARRAY, next, null));
            }
            if (next == null) break;
            current = normalizeShallow(infer.shallow(next), env, infer);
            if (current instanceof InferTy) {
                steps.add(new Step(current, List.copyOf(adjust)));
                break;
            }
        }
        return steps;
    }

    record DerefTarget(Ty ret, Callee callee) {
    }

    @Nullable DerefTarget derefTarget(Ty ty, ParamEnv env, Infer infer) {
        var deref = ck.langTraitOrNull("deref");
        if (deref == null) return null;
        var snap = infer.snapshot();
        var r = solve(new TraitRef(deref, ty, List.of()), env, infer, IGNORE);
        var source = r.source();
        if (r.outcome() != Outcome.YES || source == null) {
            infer.rollback(snap);
            return null;
        }
        var target = normalize(new ProjTy(new TraitRef(deref, ty, List.of()), "Target"), env, infer);
        var method = deref.methods.get("deref");
        if (target == null || method == null) {
            infer.rollback(snap);
            return null;
        }
        return new DerefTarget(target, new Callee(method, List.of(ty), CalleeKind.OPERATOR));
    }

    @Nullable Pick probe(Ty recv, String name, ParamEnv env, Infer infer) {
        return probe(recv, name, env, infer, null);
    }

    @Nullable Pick probe(Ty recv, String name, ParamEnv env, Infer infer, java.util.function.@Nullable Predicate<TraitDef> visible) {
        var steps = autoderef(recv, env, infer);
        for (var step : steps) {
            var t = step.type();
            if (t instanceof InferTy it && it.var().kind == TyVar.Kind.GENERAL) break;
            for (var ref = 0; ref < 3; ref++) {
                var receiver = ref == 0 ? t : new RefTy(t, ref == 2);
                var pick = probeAt(t, receiver, name, env, infer, visible);
                if (pick != null) {
                    var adjust = new ArrayList<>(step.adjust());
                    if (ref == 1) adjust.add(new Adjust(AdjustKind.BORROW, receiver, null));
                    if (ref == 2) adjust.add(new Adjust(AdjustKind.BORROW_MUT, receiver, null));
                    return new Pick(pick.callee(), adjust, pick.selfType());
                }
            }
        }
        return null;
    }

    private @Nullable Pick probeAt(Ty stepType, Ty receiver, String name, ParamEnv env, Infer infer, java.util.function.@Nullable Predicate<TraitDef> visible) {
        var selfCandidates = new ArrayList<Ty>();
        selfCandidates.add(receiver);
        if (receiver instanceof RefTy rt) selfCandidates.add(rt.inner());

        for (var self : selfCandidates) {
            var s = infer.shallow(self);
            var key = Checker.headKey(s);
            if (s instanceof InferTy it && it.var().kind == TyVar.Kind.INT) key = PrimKind.I32;
            if (s instanceof InferTy it && it.var().kind == TyVar.Kind.FLOAT) key = PrimKind.F64;
            if (s instanceof ParamTy) key = null;
            if (key == null) continue;
            var impls = ck.inherentImpls.get(key);
            if (impls == null) continue;
            for (var impl : impls) {
                var method = impl.methods.get(name);
                if (method == null || method.selfKind == null) continue;
                var snap = infer.snapshot();
                var fresh = new ArrayList<Ty>();
                for (var tp : impl.generics) fresh.add(infer.fresh(-1));
                var map = Infer.mapOf(impl.generics, fresh);
                var implSelf = Infer.subst(impl.self, map);
                var selfTy = Infer.subst(method.params.get(0), map);
                var concrete = s instanceof InferTy it && it.var().kind != TyVar.Kind.GENERAL ? s : self;
                if (infer.unify(implSelf, concrete) && infer.unify(selfTy, receiver) && predicatesHold(impl.predicates, map, env, infer)) {
                    return new Pick(new Callee(method, fresh, CalleeKind.METHOD), List.of(), selfTy);
                }
                infer.rollback(snap);
            }
        }

        var traits = ck.traitsByMethod.get(name);
        if (traits == null) return null;
        for (var self : selfCandidates) {
            var s = infer.shallow(self);
            for (var trait : traits) {
                var method = trait.methods.get(name);
                if (method == null || method.selfKind == null) continue;
                if (visible != null && !(s instanceof DynTy || s instanceof ParamTy || s instanceof ProjTy) && !visible.test(trait)) continue;
                var snap = infer.snapshot();
                var traitArgs = new ArrayList<Ty>();
                for (var tp : trait.generics) traitArgs.add(infer.fresh(-1));
                var map = new HashMap<TypeParam, Ty>();
                map.put(trait.self, s);
                for (var i = 0; i < trait.generics.size(); i++) map.put(trait.generics.get(i), traitArgs.get(i));
                var selfTy = Infer.subst(method.params.get(0), map);
                if (!infer.unify(selfTy, receiver)) {
                    infer.rollback(snap);
                    continue;
                }
                var goal = new TraitRef(trait, s, traitArgs);
                var r = solve(goal, env, infer, IGNORE);
                if (r.outcome() == Outcome.NO) {
                    infer.rollback(snap);
                    continue;
                }
                var args = new ArrayList<Ty>();
                args.add(s);
                args.addAll(traitArgs);
                return new Pick(new Callee(method, args, CalleeKind.METHOD), List.of(), selfTy);
            }
        }
        return null;
    }

    private boolean predicatesHold(List<TraitRef> preds, Map<TypeParam, Ty> map, ParamEnv env, Infer infer) {
        for (var pred : preds) {
            var sub = Infer.substRef(pred, map);
            if (solve(sub, env, infer, IGNORE).outcome() == Outcome.NO) return false;
        }
        return true;
    }

    @Nullable Object assocItem(Ty self, String name, ParamEnv env, Infer infer) {
        var s = infer.shallow(self);
        var key = Checker.headKey(s);
        if (key != null && !(s instanceof ParamTy)) {
            var impls = ck.inherentImpls.get(key);
            if (impls != null) {
                for (var impl : impls) {
                    var method = impl.methods.get(name);
                    var konst = impl.consts.get(name);
                    if (method == null && konst == null) continue;
                    var snap = infer.snapshot();
                    var fresh = new ArrayList<Ty>();
                    for (var tp : impl.generics) fresh.add(infer.fresh(-1));
                    var map = Infer.mapOf(impl.generics, fresh);
                    if (infer.unify(Infer.subst(impl.self, map), s)) {
                        if (method != null) return new Callee(method, fresh, CalleeKind.FN);
                        if (konst != null) return new AssocConst(konst, fresh, null);
                    }
                    infer.rollback(snap);
                }
            }
        }
        var traits = ck.traitsByMethod.get(name);
        if (traits != null) {
            for (var trait : traits) {
                var method = trait.methods.get(name);
                if (method == null) continue;
                var snap = infer.snapshot();
                var traitArgs = new ArrayList<Ty>();
                for (var tp : trait.generics) traitArgs.add(infer.fresh(-1));
                var r = solve(new TraitRef(trait, s, traitArgs), env, infer, IGNORE);
                if (r.outcome() == Outcome.NO) {
                    infer.rollback(snap);
                    continue;
                }
                var args = new ArrayList<Ty>();
                args.add(s);
                args.addAll(traitArgs);
                return new Callee(method, args, CalleeKind.FN);
            }
        }
        for (var trait : ck.res.traits) {
            var konst = trait.consts.get(name);
            if (konst == null) continue;
            var snap = infer.snapshot();
            var traitArgs = new ArrayList<Ty>();
            for (var tp : trait.generics) traitArgs.add(infer.fresh(-1));
            var r = solve(new TraitRef(trait, s, traitArgs), env, infer, IGNORE);
            if (r.outcome() == Outcome.NO) {
                infer.rollback(snap);
                continue;
            }
            var args = new ArrayList<Ty>();
            args.add(s);
            args.addAll(traitArgs);
            return new AssocConst(konst, args, trait);
        }
        return null;
    }

    record AssocConst(ConstDef def, List<Ty> typeArgs, @Nullable TraitDef trait) {
    }

    @Nullable Callee resolveTraitMethod(FnDef traitMethod, List<Ty> args) {
        var trait = traitMethod.trait;
        if (trait == null) return new Callee(traitMethod, args, CalleeKind.FN);
        var infer = new Infer();
        var self = args.get(0);
        var traitArgs = args.subList(1, 1 + trait.generics.size());
        var methodArgs = args.subList(1 + trait.generics.size(), args.size());
        var r = solve(new TraitRef(trait, self, traitArgs), ParamEnv.EMPTY, infer, IGNORE);
        var source = r.source();
        if (r.outcome() != Outcome.YES || source == null) return null;
        if (source.kind() == SourceKind.IMPL) {
            var impl = source.impl();
            if (impl == null) return null;
            var implArgs = infer.resolveAll(source.implArgs());
            var method = impl.methods.get(traitMethod.name);
            if (method != null) {
                var all = new ArrayList<>(implArgs);
                all.addAll(methodArgs);
                return new Callee(method, all, CalleeKind.FN);
            }
            return new Callee(traitMethod, args, CalleeKind.FN);
        }
        if (source.kind() == SourceKind.DYN) return new Callee(traitMethod, args, CalleeKind.DYN);
        return new Callee(traitMethod, args, CalleeKind.FN);
    }

    @Nullable Ty resolveAssocType(TraitDef trait, Ty self, List<Ty> args, String name) {
        var infer = new Infer();
        var value = normalize(new ProjTy(new TraitRef(trait, self, args), name), ParamEnv.EMPTY, infer);
        return value == null ? null : infer.resolve(value);
    }

    Ty normalizeConcrete(Ty ty) {
        if (ty instanceof ProjTy proj) {
            var inner = new TraitRef(proj.trait().def(), normalizeConcrete(proj.trait().self()), normalizeAll(proj.trait().args()));
            var value = resolveAssocType(inner.def(), inner.self(), inner.args(), proj.name());
            return value == null || value.equals(ty) ? new ProjTy(inner, proj.name()) : normalizeConcrete(value);
        }
        if (ty instanceof TupleTy tt) return tt.elems().isEmpty() ? ty : new TupleTy(normalizeAll(tt.elems()));
        if (ty instanceof ArrayTy at) return new ArrayTy(normalizeConcrete(at.elem()), at.len());
        if (ty instanceof SliceTy st) return new SliceTy(normalizeConcrete(st.elem()));
        if (ty instanceof RefTy rt) return new RefTy(normalizeConcrete(rt.inner()), rt.mut());
        if (ty instanceof AdtTy at) return at.args().isEmpty() ? ty : new AdtTy(at.def(), normalizeAll(at.args()));
        if (ty instanceof FnPtrTy ft) return new FnPtrTy(normalizeAll(ft.params()), normalizeConcrete(ft.ret()));
        if (ty instanceof FnDefTy ft) return ft.args().isEmpty() ? ty : new FnDefTy(ft.def(), normalizeAll(ft.args()));
        if (ty instanceof ClosureTy ct) return ct.args().isEmpty() ? ty : new ClosureTy(ct.def(), normalizeAll(ct.args()));
        if (ty instanceof DynTy dt) {
            var assoc = new LinkedHashMap<String, Ty>();
            for (var e : dt.assoc().entrySet()) assoc.put(e.getKey(), normalizeConcrete(e.getValue()));
            return new DynTy(new TraitRef(dt.trait().def(), dt.trait().self(), normalizeAll(dt.trait().args())), assoc);
        }
        return ty;
    }

    private List<Ty> normalizeAll(List<Ty> types) {
        var out = new ArrayList<Ty>(types.size());
        for (var t : types) out.add(normalizeConcrete(t));
        return out;
    }
}
