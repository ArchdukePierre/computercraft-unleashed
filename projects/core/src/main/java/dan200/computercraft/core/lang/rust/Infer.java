// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.rust.Types.*;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Infer {
    private record TrailEntry(TyVar var, @Nullable Ty binding, TyVar.Kind kind) {
    }

    private final List<TyVar> vars = new ArrayList<>();
    private final List<TrailEntry> trail = new ArrayList<>();

    Ty fresh(int origin) {
        return newVar(TyVar.Kind.GENERAL, origin);
    }

    Ty freshInt(int origin) {
        return newVar(TyVar.Kind.INT, origin);
    }

    Ty freshFloat(int origin) {
        return newVar(TyVar.Kind.FLOAT, origin);
    }

    private Ty newVar(TyVar.Kind kind, int origin) {
        var var = new TyVar(vars.size(), kind, origin);
        vars.add(var);
        return new InferTy(var);
    }

    List<TyVar> vars() {
        return vars;
    }

    int snapshot() {
        return trail.size();
    }

    void rollback(int snapshot) {
        while (trail.size() > snapshot) {
            var entry = trail.remove(trail.size() - 1);
            entry.var.binding = entry.binding;
            entry.var.kind = entry.kind;
        }
    }

    private void bind(TyVar var, Ty to) {
        trail.add(new TrailEntry(var, var.binding, var.kind));
        var.binding = to;
    }

    Ty shallow(Ty ty) {
        var t = ty;
        while (t instanceof InferTy it && it.var().binding != null) t = it.var().binding;
        return t;
    }

    Ty resolve(Ty ty) {
        Languages.checkCancelled();
        var t = shallow(ty);
        if (t instanceof TupleTy tt) return tt.elems().isEmpty() ? t : new TupleTy(resolveAll(tt.elems()));
        if (t instanceof ArrayTy at) return new ArrayTy(resolve(at.elem()), at.len());
        if (t instanceof SliceTy st) return new SliceTy(resolve(st.elem()));
        if (t instanceof RefTy rt) return new RefTy(resolve(rt.inner()), rt.mut());
        if (t instanceof AdtTy at) return at.args().isEmpty() ? t : new AdtTy(at.def(), resolveAll(at.args()));
        if (t instanceof FnPtrTy ft) return new FnPtrTy(resolveAll(ft.params()), resolve(ft.ret()));
        if (t instanceof FnDefTy ft) return ft.args().isEmpty() ? t : new FnDefTy(ft.def(), resolveAll(ft.args()));
        if (t instanceof DynTy dt) return new DynTy(resolveRef(dt.trait()), resolveMap(dt.assoc()));
        if (t instanceof ProjTy pt) return new ProjTy(resolveRef(pt.trait()), pt.name());
        if (t instanceof ClosureTy ct) return ct.args().isEmpty() ? t : new ClosureTy(ct.def(), resolveAll(ct.args()));
        return t;
    }

    TraitRef resolveRef(TraitRef ref) {
        return new TraitRef(ref.def(), resolve(ref.self()), resolveAll(ref.args()));
    }

    List<Ty> resolveAll(List<Ty> types) {
        var out = new ArrayList<Ty>(types.size());
        for (var t : types) out.add(resolve(t));
        return out;
    }

    private Map<String, Ty> resolveMap(Map<String, Ty> map) {
        if (map.isEmpty()) return map;
        var out = new LinkedHashMap<String, Ty>();
        for (var entry : map.entrySet()) out.put(entry.getKey(), resolve(entry.getValue()));
        return out;
    }

    boolean unify(Ty a, Ty b) {
        var x = shallow(a);
        var y = shallow(b);
        if (x == y) return true;
        if (x instanceof ErrorTy || y instanceof ErrorTy) return true;

        if (x instanceof InferTy ix) {
            if (y instanceof InferTy iy) return unifyVars(ix.var(), iy.var());
            return bindVar(ix.var(), y);
        }
        if (y instanceof InferTy iy) return bindVar(iy.var(), x);

        if (x instanceof Prim px) return y instanceof Prim py && px.kind() == py.kind();
        if (x instanceof TupleTy tx) return y instanceof TupleTy ty && unifyAll(tx.elems(), ty.elems());
        if (x instanceof ArrayTy ax) {
            return y instanceof ArrayTy ay && (ax.len() < 0 || ay.len() < 0 || ax.len() == ay.len()) && unify(ax.elem(), ay.elem());
        }
        if (x instanceof SliceTy sx) return y instanceof SliceTy sy && unify(sx.elem(), sy.elem());
        if (x instanceof RefTy rx) return y instanceof RefTy ry && rx.mut() == ry.mut() && unify(rx.inner(), ry.inner());
        if (x instanceof AdtTy ax) return y instanceof AdtTy ay && ax.def() == ay.def() && unifyAll(ax.args(), ay.args());
        if (x instanceof FnPtrTy fx) return y instanceof FnPtrTy fy && unifyAll(fx.params(), fy.params()) && unify(fx.ret(), fy.ret());
        if (x instanceof FnDefTy fx) return y instanceof FnDefTy fy && fx.def() == fy.def() && unifyAll(fx.args(), fy.args());
        if (x instanceof ClosureTy cx) return y instanceof ClosureTy cy && cx.def() == cy.def() && unifyAll(cx.args(), cy.args());
        if (x instanceof ParamTy px) return y instanceof ParamTy py && px.param() == py.param();
        if (x instanceof DynTy dx) {
            return y instanceof DynTy dy && dx.trait().def() == dy.trait().def() && unifyAll(dx.trait().args(), dy.trait().args())
                && unifyMaps(dx.assoc(), dy.assoc());
        }
        if (x instanceof ProjTy px) {
            return y instanceof ProjTy py && px.name().equals(py.name()) && px.trait().def() == py.trait().def()
                && unify(px.trait().self(), py.trait().self()) && unifyAll(px.trait().args(), py.trait().args());
        }
        return false;
    }

    private boolean unifyMaps(Map<String, Ty> a, Map<String, Ty> b) {
        for (var entry : a.entrySet()) {
            var other = b.get(entry.getKey());
            if (other != null && !unify(entry.getValue(), other)) return false;
        }
        return true;
    }

    boolean unifyAll(List<Ty> a, List<Ty> b) {
        if (a.size() != b.size()) return false;
        for (var i = 0; i < a.size(); i++) {
            if (!unify(a.get(i), b.get(i))) return false;
        }
        return true;
    }

    private boolean unifyVars(TyVar a, TyVar b) {
        if (a == b) return true;
        if (a.kind == TyVar.Kind.GENERAL) {
            bind(a, new InferTy(b));
            return true;
        }
        if (b.kind == TyVar.Kind.GENERAL) {
            bind(b, new InferTy(a));
            return true;
        }
        if (a.kind != b.kind) return false;
        bind(a, new InferTy(b));
        return true;
    }

    private boolean bindVar(TyVar var, Ty to) {
        switch (var.kind) {
            case INT:
                if (!(to instanceof Prim p && p.kind().integer)) return false;
                break;
            case FLOAT:
                if (!(to instanceof Prim p && p.kind().isFloat())) return false;
                break;
            case GENERAL:
                if (occurs(var, to)) return false;
                break;
        }
        bind(var, to);
        return true;
    }

    private boolean occurs(TyVar var, Ty ty) {
        var t = shallow(ty);
        if (t instanceof InferTy it) return it.var() == var;
        for (var child : children(t)) {
            if (occurs(var, child)) return true;
        }
        return false;
    }

    static List<Ty> children(Ty t) {
        if (t instanceof TupleTy tt) return tt.elems();
        if (t instanceof ArrayTy at) return List.of(at.elem());
        if (t instanceof SliceTy st) return List.of(st.elem());
        if (t instanceof RefTy rt) return List.of(rt.inner());
        if (t instanceof AdtTy at) return at.args();
        if (t instanceof FnDefTy ft) return ft.args();
        if (t instanceof ClosureTy ct) return ct.args();
        if (t instanceof FnPtrTy ft) {
            var out = new ArrayList<>(ft.params());
            out.add(ft.ret());
            return out;
        }
        if (t instanceof DynTy dt) {
            var out = new ArrayList<>(dt.trait().args());
            out.addAll(dt.assoc().values());
            return out;
        }
        if (t instanceof ProjTy pt) {
            var out = new ArrayList<Ty>();
            out.add(pt.trait().self());
            out.addAll(pt.trait().args());
            return out;
        }
        return List.of();
    }

    boolean hasVars(Ty ty) {
        var t = shallow(ty);
        if (t instanceof InferTy) return true;
        for (var child : children(t)) {
            if (hasVars(child)) return true;
        }
        return false;
    }

    void applyDefaults() {
        for (var var : vars) {
            if (var.binding != null) continue;
            if (var.kind == TyVar.Kind.INT) {
                bind(var, Types.I32);
            } else if (var.kind == TyVar.Kind.FLOAT) {
                bind(var, Types.F64);
            }
        }
    }

    static Ty subst(Ty ty, Map<TypeParam, Ty> map) {
        Languages.checkCancelled();
        if (map.isEmpty()) return ty;
        if (ty instanceof ParamTy pt) {
            var to = map.get(pt.param());
            return to == null ? ty : to;
        }
        if (ty instanceof TupleTy tt) return tt.elems().isEmpty() ? ty : new TupleTy(substAll(tt.elems(), map));
        if (ty instanceof ArrayTy at) return new ArrayTy(subst(at.elem(), map), at.len());
        if (ty instanceof SliceTy st) return new SliceTy(subst(st.elem(), map));
        if (ty instanceof RefTy rt) return new RefTy(subst(rt.inner(), map), rt.mut());
        if (ty instanceof AdtTy at) return at.args().isEmpty() ? ty : new AdtTy(at.def(), substAll(at.args(), map));
        if (ty instanceof FnPtrTy ft) return new FnPtrTy(substAll(ft.params(), map), subst(ft.ret(), map));
        if (ty instanceof FnDefTy ft) return ft.args().isEmpty() ? ty : new FnDefTy(ft.def(), substAll(ft.args(), map));
        if (ty instanceof DynTy dt) return new DynTy(substRef(dt.trait(), map), substMap(dt.assoc(), map));
        if (ty instanceof ProjTy pt) return new ProjTy(substRef(pt.trait(), map), pt.name());
        if (ty instanceof ClosureTy ct) return ct.args().isEmpty() ? ty : new ClosureTy(ct.def(), substAll(ct.args(), map));
        return ty;
    }

    static TraitRef substRef(TraitRef ref, Map<TypeParam, Ty> map) {
        return new TraitRef(ref.def(), subst(ref.self(), map), substAll(ref.args(), map));
    }

    static List<Ty> substAll(List<Ty> types, Map<TypeParam, Ty> map) {
        var out = new ArrayList<Ty>(types.size());
        for (var t : types) out.add(subst(t, map));
        return out;
    }

    private static Map<String, Ty> substMap(Map<String, Ty> assoc, Map<TypeParam, Ty> map) {
        if (assoc.isEmpty()) return assoc;
        var out = new LinkedHashMap<String, Ty>();
        for (var entry : assoc.entrySet()) out.put(entry.getKey(), subst(entry.getValue(), map));
        return out;
    }

    static Map<TypeParam, Ty> mapOf(List<TypeParam> params, List<Ty> args) {
        var map = new LinkedHashMap<TypeParam, Ty>();
        for (var i = 0; i < params.size() && i < args.size(); i++) map.put(params.get(i), args.get(i));
        return map;
    }

    static boolean containsParam(Ty ty) {
        if (ty instanceof ParamTy || ty instanceof ProjTy) return true;
        for (var child : children(ty)) {
            if (containsParam(child)) return true;
        }
        return false;
    }

    String show(Ty ty) {
        return display(resolve(ty));
    }

    static String display(Ty ty) {
        if (ty instanceof Prim p) return p.kind().name;
        if (ty instanceof ErrorTy) return "{unknown}";
        if (ty instanceof InferTy it) {
            var var = it.var();
            if (var.binding != null) return display(var.binding);
            return var.kind == TyVar.Kind.INT ? "{integer}" : var.kind == TyVar.Kind.FLOAT ? "{float}" : "_";
        }
        if (ty instanceof TupleTy tt) return tt.elems().size() == 1 ? "(" + display(tt.elems().get(0)) + ",)" : "(" + join(tt.elems()) + ")";
        if (ty instanceof ArrayTy at) return "[" + display(at.elem()) + "; " + (at.len() < 0 ? "_" : Long.toString(at.len())) + "]";
        if (ty instanceof SliceTy st) return "[" + display(st.elem()) + "]";
        if (ty instanceof RefTy rt) return (rt.mut() ? "&mut " : "&") + display(rt.inner());
        if (ty instanceof AdtTy at) return at.def().name + (at.args().isEmpty() ? "" : "<" + join(at.args()) + ">");
        if (ty instanceof FnPtrTy ft) return "fn(" + join(ft.params()) + ")" + (isUnit(ft.ret()) ? "" : " -> " + display(ft.ret()));
        if (ty instanceof FnDefTy ft) return "fn item {" + ft.def().qualifiedName() + "}";
        if (ty instanceof ClosureTy) return "{closure}";
        if (ty instanceof ParamTy pt) return pt.param().name;
        if (ty instanceof DynTy dt) {
            var name = dt.trait().def().name;
            var targs = dt.trait().args();
            if ((name.equals("Fn") || name.equals("FnMut") || name.equals("FnOnce")) && targs.size() == 1 && targs.get(0) instanceof TupleTy params
                && dt.assoc().keySet().stream().allMatch(k -> k.equals("Output"))) {
                var out = dt.assoc().get("Output");
                return "dyn " + name + "(" + join(params.elems()) + ")" + (out == null || isUnit(out) ? "" : " -> " + display(out));
            }
            var args = joinArgs(dt.trait().args(), dt.assoc());
            return "dyn " + dt.trait().def().name + (args.isEmpty() ? "" : "<" + args + ">");
        }
        if (ty instanceof ProjTy pt) {
            var args = pt.trait().args();
            var argText = args.isEmpty() ? "" : "<" + String.join(", ", args.stream().map(Infer::display).toList()) + ">";
            return "<" + display(pt.trait().self()) + " as " + pt.trait().def().name + argText + ">::" + pt.name();
        }
        return "?";
    }

    static boolean isUnit(Ty ty) {
        return ty instanceof TupleTy tt && tt.elems().isEmpty();
    }

    private static String join(List<Ty> types) {
        var out = new StringBuilder();
        for (var i = 0; i < types.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(display(types.get(i)));
        }
        return out.toString();
    }

    private static String joinArgs(List<Ty> args, Map<String, Ty> assoc) {
        var out = new StringBuilder(join(args));
        for (var entry : assoc.entrySet()) {
            if (!out.isEmpty()) out.append(", ");
            out.append(entry.getKey()).append(" = ").append(display(entry.getValue()));
        }
        return out.toString();
    }
}
