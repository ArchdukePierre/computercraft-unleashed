// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.rust.Ast.*;
import dan200.computercraft.core.lang.rust.Resolver.Ns;
import dan200.computercraft.core.lang.rust.Resolver.Scope;
import dan200.computercraft.core.lang.rust.Types.*;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Checker {
    static final class Body {
        final Map<Expr, Ty> types = new IdentityHashMap<>();
        final Map<Pat, Ty> patTypes = new IdentityHashMap<>();
        final Map<Object, Object> res = new IdentityHashMap<>();
        final Map<Object, Callee> callees = new IdentityHashMap<>();
        final Map<Expr, List<Adjust>> adjust = new IdentityHashMap<>();
        final Map<BindPat, Local> bindings = new IdentityHashMap<>();
        final List<Local> params = new ArrayList<>();
        final Map<ClosureExpr, ClosureDef> closures = new IdentityHashMap<>();
        final List<Local> locals = new ArrayList<>();
        final Map<FieldExpr, Object> fields = new IdentityHashMap<>();
        final Map<Object, Object> extra = new IdentityHashMap<>();
        final Map<Expr, Ty> unsizeSources = new IdentityHashMap<>();
        @Nullable Ty selfType;
        Ty ret = Types.UNIT;
    }

    enum CalleeKind { FN, METHOD, OPERATOR, CTOR, DYN, FN_VALUE }

    record Callee(FnDef fn, List<Ty> typeArgs, CalleeKind kind) {
    }

    enum AdjustKind { DEREF, OVERLOADED_DEREF, BORROW, BORROW_MUT, UNSIZE_ARRAY, UNSIZE_DYN, NEVER, FN_TO_PTR }

    record Adjust(AdjustKind kind, Ty target, @Nullable Callee callee) {
    }

    record ProjPred(TraitRef trait, String name, Ty value) {
    }

    record ParamEnv(List<TraitRef> preds, List<ProjPred> projs) {
        static final ParamEnv EMPTY = new ParamEnv(List.of(), List.of());
    }

    enum SourceKind { IMPL, PARAM, BUILTIN, DYN }

    record ImplSource(SourceKind kind, @Nullable ImplDef impl, List<Ty> implArgs) {
    }

    final Resolver res;
    final Diagnostics userDiag;
    final Diagnostics stdDiag;
    final Map<String, Object> lang;
    final Map<FnDef, Scope> fnScopes = new IdentityHashMap<>();
    final Map<ConstDef, Scope> constScopes = new IdentityHashMap<>();
    final Map<ImplDef, Scope> implScopes = new IdentityHashMap<>();
    final Map<TraitDef, List<ImplDef>> traitImpls = new IdentityHashMap<>();
    final Map<Object, List<ImplDef>> inherentImpls = new HashMap<>();
    final Map<String, List<TraitDef>> traitsByMethod = new HashMap<>();
    private final Map<AdtDef, Boolean> lowered = new IdentityHashMap<>();
    int closureIds;

    Checker(Resolver res, Diagnostics userDiag, Diagnostics stdDiag) {
        this.res = res;
        this.userDiag = userDiag;
        this.stdDiag = stdDiag;
        this.lang = res.lang;
    }

    Diagnostics diag(boolean std) {
        return std ? stdDiag : userDiag;
    }

    AdtDef langAdt(String name) {
        if (lang.get(name) instanceof AdtDef def) return def;
        throw new IllegalStateException("No lang item " + name);
    }

    TraitDef langTrait(String name) {
        if (lang.get(name) instanceof TraitDef def) return def;
        throw new IllegalStateException("No lang item " + name);
    }

    @Nullable TraitDef langTraitOrNull(String name) {
        return lang.get(name) instanceof TraitDef def ? def : null;
    }

    Ty option(Ty t) {
        return new AdtTy(langAdt("option"), List.of(t));
    }

    Ty string() {
        return new AdtTy(langAdt("string"), List.of());
    }

    Ty vec(Ty t) {
        return new AdtTy(langAdt("vec"), List.of(t));
    }

    boolean isAdt(Ty t, String langName) {
        return t instanceof AdtTy at && lang.get(langName) == at.def();
    }

    static Ty strRef() {
        return new RefTy(Types.STR, false);
    }

    void lowerSignatures() {
        for (var adt : res.adts) declareAdt(adt);
        for (var trait : res.traits) lowerTraitHeader(trait);
        for (var trait : res.traits) lowerTraitDefaults(trait);
        for (var trait : res.traits) lowerSupertraits(trait);
        for (var adt : res.adts) lowerAdt(adt);
        for (var impl : res.impls) lowerImplHeader(impl);
        for (var trait : res.traits) lowerTraitItems(trait);
        for (var impl : res.impls) lowerImplItems(impl);
        for (var fn : res.fns) {
            if (fn.ast != null) lowerFreeFn(fn);
        }
        for (var c : res.consts) lowerConst(c);
        for (var adt : res.adts) addDerives(adt);
    }

    Scope moduleScope(ModuleDef module) {
        return new Scope(module, null);
    }

    private void lowerTraitHeader(TraitDef trait) {
        var ast = trait.ast;
        if (ast == null) return;
        var scope = moduleScope(trait.module);
        scope.params.put("Self", trait.self);
        scope.self = new ParamTy(trait.self);
        scope.selfTrait = trait;
        var index = 1;
        for (var gp : ast.generics().params()) {
            var tp = new TypeParam(gp.name(), index++, false);
            if (gp.constType() != null) tp.constType = Types.USIZE;
            trait.generics.add(tp);
            scope.params.put(gp.name(), tp);
        }
        for (var t : ast.types()) trait.types.put(t.name(), new AssocTypeDef(t.name()));
        traitScopes.put(trait, scope);
    }

    final Map<TraitDef, Scope> traitScopes = new IdentityHashMap<>();

    private void lowerTraitDefaults(TraitDef trait) {
        var ast = trait.ast;
        var scope = traitScopes.get(trait);
        if (ast == null || scope == null) return;
        var diag = diag(trait.std);
        for (var i = 0; i < ast.generics().params().size(); i++) {
            var gp = ast.generics().params().get(i);
            var tp = trait.generics.get(i);
            var deflt = gp.deflt();
            if (deflt != null) tp.deflt = lowerType(deflt, scope, diag);
        }
    }

    private void lowerSupertraits(TraitDef trait) {
        var ast = trait.ast;
        var scope = traitScopes.get(trait);
        if (ast == null || scope == null) return;
        var diag = diag(trait.std);
        var selfTy = new ParamTy(trait.self);
        for (var bound : ast.supertraits()) {
            var ref = lowerBound(bound, selfTy, scope, diag, null);
            if (ref != null) trait.supertraits.add(ref);
        }
        for (var pred : ast.generics().where()) {
            var ty = lowerType(pred.type(), scope, diag);
            for (var bound : pred.bounds()) {
                var ref = lowerBound(bound, ty, scope, diag, null);
                if (ref != null && ty instanceof ParamTy pt && pt.param() == trait.self) trait.supertraits.add(ref);
            }
        }
    }

    private void lowerTraitItems(TraitDef trait) {
        var ast = trait.ast;
        var scope = traitScopes.get(trait);
        if (ast == null || scope == null) return;
        var diag = diag(trait.std);
        var selfTy = new ParamTy(trait.self);
        for (var t : ast.types()) {
            var def = trait.types.get(t.name());
            if (def == null) continue;
            var projSelf = new ProjTy(new TraitRef(trait, selfTy, paramTys(trait.generics)), t.name());
            for (var bound : t.bounds()) {
                var ref = lowerBound(bound, projSelf, scope, diag, def.projs);
                if (ref != null) def.bounds.add(ref);
            }
            var value = t.value();
            if (value != null) def.deflt = lowerType(value, scope, diag);
        }
        for (var c : ast.consts()) {
            var def = new ConstDef(c.name(), c.value(), false, false, trait.module, trait.std, c.nameStart(), c.nameEnd());
            def.trait = trait;
            var type = c.type();
            def.type = type == null ? Types.ERROR : lowerType(type, scope, diag);
            trait.consts.put(c.name(), def);
            constScopes.put(def, scope);
        }
        for (var fnAst : ast.fns()) {
            var fn = new FnDef(fnAst.name(), FnKind.TRAIT_METHOD, fnAst, trait.module, trait.std);
            fn.trait = trait;
            fn.hasDefault = fnAst.body() != null;
            fn.generics.add(trait.self);
            fn.generics.addAll(trait.generics);
            fn.parentGenerics = fn.generics.size();
            for (var attr : fnAst.attrs()) {
                if (attr.name().equals("intrinsic") && !attr.args().isEmpty()) fn.intrinsic = attr.args().get(0);
            }
            var fnScope = new Scope(trait.module, scope);
            fn.predicates.add(new TraitRef(trait, selfTy, paramTys(trait.generics)));
            lowerFnSig(fn, fnAst, fnScope, diag);
            trait.methods.put(fn.name, fn);
            traitsByMethod.computeIfAbsent(fn.name, k -> new ArrayList<>()).add(trait);
        }
    }

    static List<Ty> paramTys(List<TypeParam> params) {
        var out = new ArrayList<Ty>(params.size());
        for (var p : params) out.add(new ParamTy(p));
        return out;
    }

    void declareAdt(AdtDef adt) {
        var ast = adt.ast;
        if (ast == null || !adt.generics.isEmpty()) return;
        var generics = ast instanceof StructDecl s ? s.generics() : ((EnumDecl) ast).generics();
        var index = 0;
        for (var gp : generics.params()) {
            var tp = new TypeParam(gp.name(), index++, false);
            if (gp.constType() != null) tp.constType = Types.USIZE;
            adt.generics.add(tp);
        }
    }

    void lowerAdt(AdtDef adt) {
        if (lowered.put(adt, true) != null) return;
        var ast = adt.ast;
        if (ast == null) return;
        declareAdt(adt);
        var diag = diag(adt.std);
        var scope = moduleScope(adt.module);
        var generics = ast instanceof StructDecl s ? s.generics() : ((EnumDecl) ast).generics();
        for (var tp : adt.generics) scope.params.put(tp.name, tp);
        scope.self = new AdtTy(adt, paramTys(adt.generics));
        lowerPredicates(generics, scope, adt.generics, new ArrayList<>(), new ArrayList<>(), diag);
        if (ast instanceof StructDecl s) {
            var variant = adt.struct();
            for (var i = 0; i < s.fields().size(); i++) variant.fields.get(i).type = lowerType(s.fields().get(i).type(), scope, diag);
        } else if (ast instanceof EnumDecl e) {
            long next = 0;
            for (var i = 0; i < e.variants().size(); i++) {
                var vAst = e.variants().get(i);
                var variant = adt.variants.get(i);
                for (var j = 0; j < vAst.fields().size(); j++) variant.fields.get(j).type = lowerType(vAst.fields().get(j).type(), scope, diag);
                var disc = vAst.discriminant();
                if (disc != null) {
                    var value = constInt(disc);
                    if (value == null) {
                        diag.error(disc.start(), disc.end(), "discriminant values must be integer literals here");
                    } else {
                        next = value.longValue();
                    }
                }
                variant.discriminant = next;
                next++;
            }
        }
    }

    static @Nullable BigInteger constInt(Expr e) {
        if (e instanceof LitExpr lit && lit.kind() == LitKind.INT) return lit.intVal();
        if (e instanceof UnaryExpr u && u.op() == UnOp.NEG) {
            var inner = constInt(u.expr());
            return inner == null ? null : inner.negate();
        }
        if (e instanceof ParenExpr p) return constInt(p.expr());
        if (e instanceof BinaryExpr b) {
            var l = constInt(b.left());
            var r = constInt(b.right());
            if (l == null || r == null) return null;
            return switch (b.op()) {
                case ADD -> l.add(r);
                case SUB -> l.subtract(r);
                case MUL -> l.multiply(r);
                case DIV -> r.signum() == 0 ? null : l.divide(r);
                case SHL -> l.shiftLeft(r.intValue());
                default -> null;
            };
        }
        return null;
    }

    private void lowerImplHeader(ImplDef impl) {
        var ast = impl.ast;
        if (ast == null) return;
        var diag = diag(impl.std);
        var scope = moduleScope(impl.module);
        var index = 0;
        for (var gp : ast.generics().params()) {
            var tp = new TypeParam(gp.name(), index++, false);
            if (gp.constType() != null) tp.constType = Types.USIZE;
            impl.generics.add(tp);
            scope.params.put(gp.name(), tp);
        }
        impl.self = lowerType(ast.selfType(), scope, diag);
        scope.self = impl.self;
        implScopes.put(impl, scope);
        lowerPredicates(ast.generics(), scope, impl.generics, impl.predicates, implProjs.computeIfAbsent(impl, k -> new ArrayList<>()), diag);

        var traitPath = ast.trait();
        if (traitPath != null) {
            var target = resolveTypePath(traitPath, scope, diag, true);
            if (target instanceof TraitDef trait) {
                var args = lowerTraitArgs(trait, traitPath, impl.self, scope, diag, null);
                impl.trait = new TraitRef(trait, impl.self, args);
                trait.impls.add(impl);
                traitImpls.computeIfAbsent(trait, k -> new ArrayList<>()).add(impl);
            } else if (target != null) {
                diag.error(traitPath.start(), traitPath.end(), "expected trait, found " + describeDef(target) + " `" + traitPath.text() + "`");
            }
        } else {
            var key = headKey(impl.self);
            if (key == null) {
                diag.error(ast.selfType().start(), ast.selfType().end(), "cannot define inherent `impl` for this type");
            } else {
                inherentImpls.computeIfAbsent(key, k -> new ArrayList<>()).add(impl);
            }
        }
    }

    final Map<ImplDef, List<ProjPred>> implProjs = new IdentityHashMap<>();

    static @Nullable Object headKey(Ty ty) {
        if (ty instanceof AdtTy at) return at.def();
        if (ty instanceof Prim p) return p.kind();
        if (ty instanceof SliceTy) return "slice";
        if (ty instanceof ArrayTy) return "array";
        if (ty instanceof DynTy dt) return dt.trait().def();
        return null;
    }

    private void lowerImplItems(ImplDef impl) {
        var ast = impl.ast;
        var scope = implScopes.get(impl);
        if (ast == null || scope == null) return;
        var diag = diag(impl.std);
        for (var t : ast.types()) {
            var value = t.value();
            if (value != null) impl.types.put(t.name(), lowerType(value, scope, diag));
        }
        var trait = impl.trait;
        for (var c : ast.consts()) {
            var def = new ConstDef(c.name(), c.value(), false, false, impl.module, impl.std, c.nameStart(), c.nameEnd());
            def.impl = impl;
            var type = c.type();
            def.type = type == null ? Types.ERROR : lowerType(type, scope, diag);
            impl.consts.put(c.name(), def);
            constScopes.put(def, scope);
        }
        for (var fnAst : ast.fns()) {
            var fn = new FnDef(fnAst.name(), trait == null ? FnKind.INHERENT : FnKind.IMPL_METHOD, fnAst, impl.module, impl.std);
            fn.impl = impl;
            fn.generics.addAll(impl.generics);
            fn.parentGenerics = fn.generics.size();
            fn.predicates.addAll(impl.predicates);
            for (var attr : fnAst.attrs()) {
                if (attr.name().equals("intrinsic") && !attr.args().isEmpty()) fn.intrinsic = attr.args().get(0);
                if (attr.name().equals("lua") && !attr.args().isEmpty()) fn.luaName = attr.args().get(0);
            }
            var fnScope = new Scope(impl.module, scope);
            lowerFnSig(fn, fnAst, fnScope, diag);
            if (!impl.std && fnAst.body() == null) diag.error(fnAst.nameStart(), fnAst.nameEnd(), "associated function in `impl` without body");
            if (impl.methods.put(fn.name, fn) != null && !impl.std) {
                diag.error(fnAst.nameStart(), fnAst.nameEnd(), "duplicate definitions with name `" + fn.name + "`");
            }
            if (trait != null && !trait.def().methods.containsKey(fn.name) && !impl.std) {
                diag.error(fnAst.nameStart(), fnAst.nameEnd(), "method `" + fn.name + "` is not a member of trait `" + trait.def().name + "`");
            }
        }
        if (trait != null && !impl.std) {
            var missing = new ArrayList<String>();
            for (var method : trait.def().methods.values()) {
                if (!method.hasDefault && !impl.methods.containsKey(method.name)) missing.add("`" + method.name + "`");
            }
            for (var type : trait.def().types.values()) {
                if (type.deflt == null && !impl.types.containsKey(type.name)) missing.add("`" + type.name + "`");
            }
            if (!missing.isEmpty()) {
                diag.error(ast.start(), ast.start() + 4, "not all trait items implemented, missing: " + String.join(", ", missing));
            }
        }
    }

    private void lowerFreeFn(FnDef fn) {
        var ast = fn.ast;
        if (ast == null) return;
        var scope = moduleScope(fn.module);
        lowerFnSig(fn, ast, scope, diag(fn.std));
        if (!fn.std && ast.body() == null) userDiag.error(ast.nameStart(), ast.nameEnd(), "free function without a body");
    }

    void lowerFnSig(FnDef fn, FnDecl ast, Scope scope, Diagnostics diag) {
        fnScopes.put(fn, scope);
        var index = fn.generics.size();
        for (var gp : ast.generics().params()) {
            var tp = new TypeParam(gp.name(), index++, false);
            if (gp.constType() != null) tp.constType = Types.USIZE;
            fn.generics.add(tp);
            scope.params.put(gp.name(), tp);
        }
        var projs = fnProjs.computeIfAbsent(fn, k -> new ArrayList<>());
        lowerPredicates(ast.generics(), scope, fn.generics.subList(fn.parentGenerics, fn.generics.size()), fn.predicates, projs, diag);
        var self = ast.self();
        if (self != null) {
            fn.selfKind = self.kind();
            var selfTy = scope.self == null ? Types.ERROR : scope.self;
            var explicit = self.explicitType();
            if (explicit != null) {
                fn.params.add(lowerType(explicit, scope, diag));
                var lowered = fn.params.get(0);
                fn.selfKind = lowered instanceof RefTy rt ? (rt.mut() ? SelfKind.REF_MUT : SelfKind.REF) : SelfKind.VALUE;
            } else {
                fn.params.add(switch (self.kind()) {
                    case VALUE -> selfTy;
                    case REF -> new RefTy(selfTy, false);
                    case REF_MUT -> new RefTy(selfTy, true);
                });
            }
        }
        for (var param : ast.params()) {
            fn.params.add(lowerTypeWithImplTrait(param.type(), scope, diag, fn));
        }
        var ret = ast.ret();
        fn.ret = ret == null ? Types.UNIT : lowerReturnType(ret, scope, diag, fn);
    }

    final Map<FnDef, List<ProjPred>> fnProjs = new IdentityHashMap<>();
    final Map<FnDef, List<TraitRef>> opaqueBounds = new IdentityHashMap<>();

    private Ty lowerTypeWithImplTrait(TypeExpr type, Scope scope, Diagnostics diag, FnDef fn) {
        if (type instanceof ImplTraitType it) {
            var tp = new TypeParam("impl " + (it.bounds().isEmpty() ? "_" : it.bounds().get(0).trait().last()), fn.generics.size(), false);
            fn.generics.add(tp);
            var ty = new ParamTy(tp);
            for (var bound : it.bounds()) {
                var ref = lowerBound(bound, ty, scope, diag, fnProjs.get(fn));
                if (ref != null) {
                    tp.bounds.add(ref);
                    fn.predicates.add(ref);
                }
            }
            return ty;
        }
        if (type instanceof RefType rt && rt.inner() instanceof ImplTraitType) {
            return new RefTy(lowerTypeWithImplTrait(rt.inner(), scope, diag, fn), rt.mut());
        }
        return lowerType(type, scope, diag);
    }

    private Ty lowerReturnType(TypeExpr type, Scope scope, Diagnostics diag, FnDef fn) {
        if (type instanceof ImplTraitType it) {
            var tp = new TypeParam("impl " + (it.bounds().isEmpty() ? "_" : it.bounds().get(0).trait().last()), -1, false);
            var ty = new ParamTy(tp);
            var bounds = new ArrayList<TraitRef>();
            for (var bound : it.bounds()) {
                var ref = lowerBound(bound, ty, scope, diag, fnProjs.get(fn));
                if (ref != null) bounds.add(ref);
            }
            opaqueBounds.put(fn, bounds);
            opaqueParams.put(tp, fn);
            return ty;
        }
        return lowerType(type, scope, diag);
    }

    final Map<TypeParam, FnDef> opaqueParams = new IdentityHashMap<>();

    void lowerPredicates(Generics generics, Scope scope, List<TypeParam> params, List<TraitRef> preds, List<ProjPred> projs, Diagnostics diag) {
        var named = new HashMap<String, TypeParam>();
        for (var p : params) named.put(p.name, p);
        for (var gp : generics.params()) {
            var tp = named.get(gp.name());
            if (tp == null) continue;
            var ty = new ParamTy(tp);
            for (var bound : gp.bounds()) {
                var ref = lowerBound(bound, ty, scope, diag, projs);
                if (ref != null) {
                    preds.add(ref);
                    tp.bounds.add(ref);
                }
            }
            var deflt = gp.deflt();
            if (deflt != null) tp.deflt = lowerType(deflt, scope, diag);
        }
        for (var pred : generics.where()) {
            var ty = lowerType(pred.type(), scope, diag);
            for (var bound : pred.bounds()) {
                var ref = lowerBound(bound, ty, scope, diag, projs);
                if (ref != null) {
                    preds.add(ref);
                    if (ty instanceof ParamTy pt) pt.param().bounds.add(ref);
                }
            }
        }
    }

    @Nullable TraitRef lowerBound(Bound bound, Ty self, Scope scope, Diagnostics diag, @Nullable List<ProjPred> projs) {
        if (bound.maybe()) return null;
        var target = resolveTypePath(bound.trait(), scope, diag, true);
        if (target == null) return null;
        if (!(target instanceof TraitDef trait)) {
            diag.error(bound.trait().start(), bound.trait().end(), "expected trait, found " + describeDef(target) + " `" + bound.trait().text() + "`");
            return null;
        }
        var assoc = new LinkedHashMap<String, Ty>();
        var args = lowerTraitArgs(trait, bound.trait(), self, scope, diag, assoc);
        var ref = new TraitRef(trait, self, args);
        if (projs != null) {
            for (var entry : assoc.entrySet()) {
                var owner = traitWithAssoc(ref, entry.getKey());
                projs.add(new ProjPred(owner == null ? ref : owner, entry.getKey(), entry.getValue()));
            }
        }
        return ref;
    }

    @Nullable TraitRef traitWithAssoc(TraitRef ref, String name) {
        if (ref.def().types.containsKey(name)) return ref;
        if (ref.def().builtin != null && name.equals("Output")) {
            var fnOnce = langTraitOrNull("fn_once");
            if (fnOnce != null) return new TraitRef(fnOnce, ref.self(), ref.args());
        }
        for (var sup : supertraitsOf(ref)) {
            var found = traitWithAssoc(sup, name);
            if (found != null) return found;
        }
        return null;
    }

    List<TraitRef> supertraitsOf(TraitRef ref) {
        var def = ref.def();
        if (def.supertraits.isEmpty()) return List.of();
        var map = new HashMap<TypeParam, Ty>();
        map.put(def.self, ref.self());
        for (var i = 0; i < def.generics.size() && i < ref.args().size(); i++) map.put(def.generics.get(i), ref.args().get(i));
        var out = new ArrayList<TraitRef>();
        for (var sup : def.supertraits) out.add(Infer.substRef(sup, map));
        return out;
    }

    private List<Ty> lowerTraitArgs(TraitDef trait, Path path, Ty self, Scope scope, Diagnostics diag, @Nullable Map<String, Ty> assoc) {
        var seg = path.segs().get(path.segs().size() - 1);
        var args = new ArrayList<Ty>();
        var written = seg.args();
        if (written != null) {
            for (var arg : written) {
                if (arg instanceof TypeArg ta) {
                    args.add(lowerType(ta.type(), scope, diag));
                } else if (arg instanceof AssocArg aa && assoc != null) {
                    assoc.put(aa.name(), lowerType(aa.type(), scope, diag));
                }
            }
        }
        while (args.size() < trait.generics.size()) {
            var deflt = trait.generics.get(args.size()).deflt;
            if (deflt == null) {
                if (trait.builtin != null) {
                    args.add(Types.UNIT);
                    continue;
                }
                diag.error(path.start(), path.end(), "missing generics for trait `" + trait.name + "`");
                args.add(Types.ERROR);
                continue;
            }
            var map = new HashMap<TypeParam, Ty>();
            map.put(trait.self, self);
            args.add(Infer.subst(deflt, map));
        }
        if (args.size() > trait.generics.size()) {
            diag.error(path.start(), path.end(), "trait takes " + trait.generics.size() + " generic arguments but " + args.size() + " generic arguments were supplied");
            return new ArrayList<>(args.subList(0, trait.generics.size()));
        }
        return args;
    }

    private void lowerConst(ConstDef c) {
        if (c.trait != null || c.impl != null) return;
        var scope = moduleScope(c.module);
        constScopes.put(c, scope);
        var typeAst = c.typeAst;
        if (typeAst != null) {
            c.type = lowerType(typeAst, scope, diag(c.std));
        } else {
            diag(c.std).error(c.start, c.end, "missing type for `" + (c.isStatic ? "static" : "const") + "` item");
        }
    }

    private void addDerives(AdtDef adt) {
        for (var derive : adt.derives) {
            var name = switch (derive) {
                case "Clone" -> "clone";
                case "Copy" -> "copy";
                case "PartialEq" -> "eq";
                case "Eq" -> "total_eq";
                case "PartialOrd" -> "partial_ord";
                case "Ord" -> "ord";
                case "Hash" -> "hash";
                case "Debug" -> "debug";
                case "Default" -> "default";
                default -> null;
            };
            if (name == null) {
                if (!adt.std) userDiag.error(adt.nameStart, adt.nameEnd, "cannot find derive macro `" + derive + "` in this scope");
                continue;
            }
            var trait = langTraitOrNull(name);
            if (trait == null) continue;
            var impl = new ImplDef(adt.module, adt.std, null);
            impl.derived = derive;
            for (var tp : adt.generics) {
                var copy = new TypeParam(tp.name, tp.index, false);
                impl.generics.add(copy);
            }
            var args = paramTys(impl.generics);
            impl.self = new AdtTy(adt, args);
            var traitArgs = new ArrayList<Ty>();
            for (var tp : trait.generics) traitArgs.add(impl.self);
            impl.trait = new TraitRef(trait, impl.self, traitArgs);
            for (var tp : impl.generics) {
                var bound = new TraitRef(trait, new ParamTy(tp), traitArgs.isEmpty() ? List.of() : List.of(new ParamTy(tp)));
                impl.predicates.add(bound);
                tp.bounds.add(bound);
            }
            for (var method : trait.methods.values()) {
                if (method.hasDefault && !method.name.equals("clone")) continue;
                var fn = new FnDef(method.name, FnKind.IMPL_METHOD, null, adt.module, adt.std);
                fn.impl = impl;
                fn.generics.addAll(impl.generics);
                fn.parentGenerics = fn.generics.size();
                fn.predicates.addAll(impl.predicates);
                fn.intrinsic = "derive_" + derive.toLowerCase(java.util.Locale.ROOT) + "_" + method.name;
                fn.selfKind = method.selfKind;
                var map = new HashMap<TypeParam, Ty>();
                map.put(trait.self, impl.self);
                for (var i = 0; i < trait.generics.size(); i++) map.put(trait.generics.get(i), traitArgs.get(i));
                for (var i = method.parentGenerics; i < method.generics.size(); i++) {
                    var tp = new TypeParam(method.generics.get(i).name, fn.generics.size(), false);
                    fn.generics.add(tp);
                    map.put(method.generics.get(i), new ParamTy(tp));
                }
                for (var p : method.params) fn.params.add(Infer.subst(p, map));
                fn.ret = Infer.subst(method.ret, map);
                impl.methods.put(fn.name, fn);
            }
            trait.impls.add(impl);
            traitImpls.computeIfAbsent(trait, k -> new ArrayList<>()).add(impl);
            res.impls.add(impl);
        }
    }

    static String describeDef(Object def) {
        if (def instanceof ModuleDef) return "module";
        if (def instanceof AdtDef adt) return adt.isEnum() ? "enum" : "struct";
        if (def instanceof TraitDef) return "trait";
        if (def instanceof TypeAliasDef) return "type alias";
        if (def instanceof FnDef) return "function";
        if (def instanceof ConstDef c) return c.isStatic ? "static" : "constant";
        if (def instanceof VariantDef) return "variant";
        if (def instanceof TypeParam) return "type parameter";
        return "item";
    }

    @Nullable Object resolveTypePath(Path path, Scope scope, Diagnostics diag, boolean reportError) {
        var segs = path.segs();
        var first = segs.get(0).name();
        Object current;
        var startIndex = 1;
        if (!path.global() && segs.size() == 1) {
            var param = scope.param(first);
            if (param != null) return param;
            if (first.equals("Self")) {
                if (scope.self != null) return scope.self;
                if (reportError) diag.error(path.start(), path.end(), "cannot find type `Self` in this scope");
                return null;
            }
        }
        if (path.global()) {
            current = res.crates.get(first);
        } else if (first.equals("Self")) {
            return null;
        } else if (first.equals("crate")) {
            current = scope.module.root;
        } else if (first.equals("self")) {
            current = scope.module;
        } else if (first.equals("super")) {
            current = scope.module.parent == null ? scope.module : scope.module.parent;
        } else {
            if (scope.param(first) != null) return null;
            current = lookupType(scope.module, first);
            if (current == null && segs.size() == 1) {
                var prim = PrimKind.byName(first);
                if (prim != null) return prim;
            }
        }
        if (current == null) {
            if (reportError) {
                diag.error(segs.get(0).start(), segs.get(0).end(), segs.size() == 1
                    ? "cannot find type `" + first + "` in this scope"
                    : "failed to resolve: use of unresolved module or unlinked crate `" + first + "`");
            }
            return null;
        }
        for (var i = startIndex; i < segs.size(); i++) {
            var seg = segs.get(i);
            if (current instanceof ModuleDef m) {
                Object next;
                if (seg.name().equals("super")) {
                    next = m.parent == null ? m : m.parent;
                } else if (seg.name().equals("self")) {
                    next = m;
                } else {
                    next = res.lookup(m, seg.name(), Ns.TYPE, false);
                }
                if (next == null) {
                    if (reportError) diag.error(seg.start(), seg.end(), "cannot find type `" + seg.name() + "` in module `" + m.name + "`");
                    return null;
                }
                current = next;
            } else {
                return null;
            }
        }
        return current;
    }

    @Nullable Object lookupType(ModuleDef module, String name) {
        for (var m = module; m != null; m = m.parent) {
            var found = res.lookup(m, name, Ns.TYPE, true);
            if (found != null) return found;
            if (!m.name.equals("{block}")) break;
        }
        return null;
    }

    @Nullable Object lookupValue(ModuleDef module, String name) {
        for (var m = module; m != null; m = m.parent) {
            var found = res.lookup(m, name, Ns.VALUE, true);
            if (found != null) return found;
            if (!m.name.equals("{block}")) break;
        }
        return null;
    }

    Ty lowerType(TypeExpr type, Scope scope, Diagnostics diag) {
        if (type instanceof RefType rt) return new RefTy(lowerType(rt.inner(), scope, diag), rt.mut());
        if (type instanceof TupleType tt) {
            var elems = new ArrayList<Ty>();
            for (var e : tt.elems()) elems.add(lowerType(e, scope, diag));
            return elems.isEmpty() ? Types.UNIT : new TupleTy(elems);
        }
        if (type instanceof SliceType st) return new SliceTy(lowerType(st.elem(), scope, diag));
        if (type instanceof ArrayType at) {
            var elem = lowerType(at.elem(), scope, diag);
            var len = evalConstUsize(at.len(), scope);
            if (len == -2) return new ArrayTy(elem, -1);
            if (len < 0) {
                diag.error(at.len().start(), at.len().end(), "array lengths must be a constant integer here");
                len = 0;
            }
            return new ArrayTy(elem, len);
        }
        if (type instanceof NeverType) return Types.NEVER;
        if (type instanceof InferType it) {
            var infer = scope.infer;
            if (infer == null) {
                diag.error(it.start(), it.end(), "the placeholder `_` is not allowed within types on item signatures");
                return Types.ERROR;
            }
            return infer.fresh(it.start());
        }
        if (type instanceof FnPtrType ft) {
            var params = new ArrayList<Ty>();
            for (var p : ft.params()) params.add(lowerType(p, scope, diag));
            var ret = ft.ret();
            return new FnPtrTy(params, ret == null ? Types.UNIT : lowerType(ret, scope, diag));
        }
        if (type instanceof DynTraitType dt) {
            return lowerDyn(dt.bounds(), scope, diag, dt.start(), dt.end());
        }
        if (type instanceof ImplTraitType it) {
            diag.error(it.start(), it.end(), "`impl Trait` is only allowed in function parameters and return types");
            return Types.ERROR;
        }
        if (type instanceof PtrType) return Types.ERROR;
        if (type instanceof PathType pt) return lowerPathType(pt, scope, diag);
        return Types.ERROR;
    }

    Ty lowerDyn(List<Bound> bounds, Scope scope, Diagnostics diag, int start, int end) {
        TraitRef principal = null;
        var assoc = new LinkedHashMap<String, Ty>();
        for (var bound : bounds) {
            if (bound.maybe()) continue;
            var target = resolveTypePath(bound.trait(), scope, diag, true);
            if (!(target instanceof TraitDef trait)) continue;
            if (trait.builtin != null && trait.builtin.equals("auto")) continue;
            if (principal != null) {
                diag.error(start, end, "only auto traits can be used as additional traits in a trait object");
                continue;
            }
            var args = lowerTraitArgs(trait, bound.trait(), Types.ERROR, scope, diag, assoc);
            principal = new TraitRef(trait, Types.ERROR, args);
        }
        if (principal == null) {
            diag.error(start, end, "at least one trait is required for an object type");
            return Types.ERROR;
        }
        return new DynTy(principal, assoc);
    }

    private long evalConstUsize(Expr e, Scope scope) {
        var value = constInt(e);
        if (value != null) return value.longValue();
        if (e instanceof PathExpr pe && pe.path().isSingle()) {
            var found = lookupValue(scope.module, pe.path().last());
            if (found instanceof ConstDef c && c.value != null) {
                var inner = constInt(c.value);
                if (inner != null) return inner.longValue();
            }
            var param = scope.param(pe.path().last());
            if (param != null && param.constType != null) return -2;
        }
        if (e instanceof BlockExpr be && be.block().tail() != null && be.block().stmts().isEmpty()) {
            var tail = be.block().tail();
            return tail == null ? -1 : evalConstUsize(tail, scope);
        }
        return -1;
    }

    private Ty lowerPathType(PathType pt, Scope scope, Diagnostics diag) {
        var path = pt.path();
        var qself = pt.qself();
        if (qself != null) {
            var self = lowerType(qself.self(), scope, diag);
            var traitPath = qself.trait();
            if (traitPath == null || path.segs().isEmpty()) {
                diag.error(pt.start(), pt.end(), "ambiguous associated type");
                return Types.ERROR;
            }
            var trait = resolveTypePath(traitPath, scope, diag, true);
            if (!(trait instanceof TraitDef td)) return Types.ERROR;
            var args = lowerTraitArgs(td, traitPath, self, scope, diag, null);
            var name = path.segs().get(path.segs().size() - 1).name();
            var ref = traitWithAssoc(new TraitRef(td, self, args), name);
            if (ref == null) {
                diag.error(pt.start(), pt.end(), "cannot find associated type `" + name + "` in trait `" + td.name + "`");
                return Types.ERROR;
            }
            return new ProjTy(ref, name);
        }

        var segs = path.segs();
        Object def = null;
        var used = 0;
        for (var n = segs.size(); n >= 1; n--) {
            var prefix = new Path(path.global(), segs.subList(0, n), path.start(), segs.get(n - 1).end());
            def = resolveTypePath(prefix, scope, diag, false);
            if (def != null) {
                used = n;
                break;
            }
        }
        if (def == null) {
            resolveTypePath(path, scope, diag, true);
            return Types.ERROR;
        }
        var lastUsed = segs.get(used - 1);
        Ty base;
        if (def instanceof Ty t) {
            base = t;
        } else if (def instanceof TypeParam tp) {
            base = new ParamTy(tp);
        } else if (def instanceof PrimKind kind) {
            base = Types.prim(kind);
        } else if (def instanceof AdtDef adt) {
            base = new AdtTy(adt, lowerGenericArgs(adt.generics, lastUsed, scope, diag, pt.start(), pt.end(), adt.name, true));
        } else if (def instanceof TypeAliasDef alias) {
            base = expandAlias(alias, lastUsed, scope, diag, pt);
        } else if (def instanceof VariantDef) {
            diag.error(pt.start(), pt.end(), "expected type, found variant `" + path.text() + "`");
            return Types.ERROR;
        } else if (def instanceof TraitDef td) {
            if (used == segs.size()) {
                diag.error(pt.start(), pt.end(), "expected a type, found a trait: add `dyn` (`dyn " + td.name + "`)");
                return Types.ERROR;
            }
            diag.error(pt.start(), pt.end(), "ambiguous associated type: use `<Type as " + td.name + ">::" + segs.get(used).name() + "`");
            return Types.ERROR;
        } else {
            diag.error(pt.start(), pt.end(), "expected type, found " + describeDef(def) + " `" + path.text() + "`");
            return Types.ERROR;
        }
        for (var i = used; i < segs.size(); i++) {
            var name = segs.get(i).name();
            var proj = assocTypeOf(base, name, scope);
            if (proj == null) {
                diag.error(segs.get(i).start(), segs.get(i).end(), "associated type `" + name + "` not found for `" + Infer.display(base) + "`");
                return Types.ERROR;
            }
            base = proj;
        }
        return base;
    }

    private @Nullable Ty assocTypeOf(Ty base, String name, Scope scope) {
        if (base instanceof ParamTy pt) {
            var param = pt.param();
            if (param.isSelf && scope.selfTrait != null) {
                var ref = traitWithAssoc(new TraitRef(scope.selfTrait, base, paramTys(scope.selfTrait.generics)), name);
                if (ref != null) return new ProjTy(ref, name);
            }
            for (var bound : param.bounds) {
                var ref = traitWithAssoc(bound, name);
                if (ref != null) return new ProjTy(ref, name);
            }
            return null;
        }
        for (var s = scope; s != null; s = s.parent) {
            for (var entry : implScopes.entrySet()) {
                if (entry.getValue() == s) {
                    var impl = entry.getKey();
                    var value = impl.types.get(name);
                    if (value != null) return value;
                    var trait = impl.trait;
                    if (trait != null) {
                        var ref = traitWithAssoc(trait, name);
                        if (ref != null) return new ProjTy(ref, name);
                    }
                }
            }
        }
        return null;
    }

    private Ty expandAlias(TypeAliasDef alias, PathSeg seg, Scope scope, Diagnostics diag, PathType pt) {
        if (!alias.resolved) {
            if (alias.resolving) {
                diag.error(pt.start(), pt.end(), "cycle detected when expanding type alias `" + alias.name + "`");
                return Types.ERROR;
            }
            alias.resolving = true;
            var ast = alias.ast;
            var aliasScope = moduleScope(alias.module);
            if (ast != null) {
                var index = 0;
                for (var gp : ast.generics().params()) {
                    var tp = new TypeParam(gp.name(), index++, false);
                    alias.generics.add(tp);
                    aliasScope.params.put(gp.name(), tp);
                }
                var type = ast.type();
                alias.type = type == null ? Types.ERROR : lowerType(type, aliasScope, diag(alias.module.std));
            }
            alias.resolving = false;
            alias.resolved = true;
        }
        var args = lowerGenericArgs(alias.generics, seg, scope, diag, pt.start(), pt.end(), alias.name, true);
        return Infer.subst(alias.type, Infer.mapOf(alias.generics, args));
    }

    List<Ty> lowerGenericArgs(List<TypeParam> params, PathSeg seg, Scope scope, Diagnostics diag, int start, int end, String name, boolean typeContext) {
        var out = new ArrayList<Ty>();
        var written = seg.args();
        if (written != null) {
            for (var arg : written) {
                if (arg instanceof TypeArg ta) {
                    out.add(lowerType(ta.type(), scope, diag));
                } else if (arg instanceof ConstArg) {
                    out.add(Types.USIZE);
                }
            }
        }
        if (out.size() > params.size()) {
            diag.error(start, end, "struct takes " + params.size() + " generic argument" + (params.size() == 1 ? "" : "s") + " but " + out.size() + " generic argument" + (out.size() == 1 ? " was" : "s were") + " supplied");
            return new ArrayList<>(out.subList(0, params.size()));
        }
        var infer = scope.infer;
        while (out.size() < params.size()) {
            var param = params.get(out.size());
            var deflt = param.deflt;
            if (deflt != null && (written != null || infer == null)) {
                out.add(Infer.subst(deflt, Infer.mapOf(params, out)));
            } else if (infer != null) {
                out.add(infer.fresh(start));
            } else {
                if (typeContext) diag.error(start, end, "missing generics for `" + name + "`");
                out.add(Types.ERROR);
            }
        }
        return out;
    }

    Body ensureBody(FnDef fn) {
        var body = fn.body;
        if (body != null) return body;
        if (fn.checking) {
            var empty = new Body();
            empty.ret = fn.ret;
            return empty;
        }
        fn.checking = true;
        try {
            body = BodyChecker.checkFn(this, fn);
        } finally {
            fn.checking = false;
        }
        fn.body = body;
        return body;
    }

    Body ensureConstBody(ConstDef c) {
        var body = c.body;
        if (body != null) return body;
        if (c.checking) {
            var empty = new Body();
            empty.ret = c.type;
            return empty;
        }
        c.checking = true;
        try {
            body = BodyChecker.checkConst(this, c);
        } finally {
            c.checking = false;
        }
        c.body = body;
        return body;
    }

    @Nullable Ty ensureOpaque(FnDef fn) {
        if (fn.checking) return null;
        var body = ensureBody(fn);
        var hidden = body.extra.get("opaque");
        return hidden instanceof Ty t ? t : null;
    }

    private final Map<Block, ModuleDef> blockModules = new IdentityHashMap<>();

    ModuleDef blockModule(Block block, List<Item> items, ModuleDef parent) {
        var existing = blockModules.get(block);
        if (existing != null) return existing;
        var module = new ModuleDef("{block}", parent, parent.std);
        blockModules.put(block, module);
        var adts = res.adts.size();
        var traits = res.traits.size();
        var impls = res.impls.size();
        var fns = res.fns.size();
        var consts = res.consts.size();
        res.collectItems(items, module);
        for (var i = adts; i < res.adts.size(); i++) declareAdt(res.adts.get(i));
        for (var i = traits; i < res.traits.size(); i++) lowerTraitHeader(res.traits.get(i));
        for (var i = traits; i < res.traits.size(); i++) lowerTraitDefaults(res.traits.get(i));
        for (var i = traits; i < res.traits.size(); i++) lowerSupertraits(res.traits.get(i));
        for (var i = adts; i < res.adts.size(); i++) lowerAdt(res.adts.get(i));
        for (var i = impls; i < res.impls.size(); i++) lowerImplHeader(res.impls.get(i));
        for (var i = traits; i < res.traits.size(); i++) lowerTraitItems(res.traits.get(i));
        var implCount = res.impls.size();
        for (var i = impls; i < implCount; i++) lowerImplItems(res.impls.get(i));
        for (var i = fns; i < res.fns.size(); i++) {
            if (res.fns.get(i).ast != null) lowerFreeFn(res.fns.get(i));
        }
        for (var i = consts; i < res.consts.size(); i++) lowerConst(res.consts.get(i));
        for (var i = adts; i < res.adts.size(); i++) addDerives(res.adts.get(i));
        return module;
    }

    void checkUserBodies() {
        for (var i = 0; i < res.fns.size(); i++) {
            var fn = res.fns.get(i);
            if (!fn.std && fn.ast != null) ensureBody(fn);
        }
        for (var i = 0; i < res.impls.size(); i++) {
            var impl = res.impls.get(i);
            if (impl.std) continue;
            for (var fn : impl.methods.values()) {
                if (fn.ast != null) ensureBody(fn);
            }
            for (var c : impl.consts.values()) ensureConstBody(c);
        }
        for (var i = 0; i < res.traits.size(); i++) {
            var trait = res.traits.get(i);
            if (trait.std) continue;
            for (var fn : trait.methods.values()) {
                if (fn.ast != null && fn.ast.body() != null) ensureBody(fn);
            }
        }
        for (var i = 0; i < res.consts.size(); i++) {
            var c = res.consts.get(i);
            if (!c.std) ensureConstBody(c);
        }
    }

    boolean isCopy(Ty ty) {
        if (ty instanceof Prim p) return p.kind() != PrimKind.STR;
        if (ty instanceof RefTy rt) return !rt.mut();
        if (ty instanceof TupleTy tt) {
            for (var e : tt.elems()) {
                if (!isCopy(e)) return false;
            }
            return true;
        }
        if (ty instanceof ArrayTy at) return isCopy(at.elem());
        if (ty instanceof FnPtrTy || ty instanceof FnDefTy) return true;
        if (ty instanceof ClosureTy) return false;
        if (ty instanceof AdtTy at) {
            if (!at.def().derives.contains("Copy")) {
                var copy = langTraitOrNull("copy");
                if (copy == null) return false;
                for (var impl : copy.impls) {
                    if (impl.self instanceof AdtTy self && self.def() == at.def()) return true;
                }
                return false;
            }
            for (var arg : at.args()) {
                if (!isCopy(arg)) return false;
            }
            return true;
        }
        if (ty instanceof ParamTy pt) {
            var copy = langTraitOrNull("copy");
            for (var bound : pt.param().bounds) {
                if (bound.def() == copy) return true;
            }
            return false;
        }
        return false;
    }
}
