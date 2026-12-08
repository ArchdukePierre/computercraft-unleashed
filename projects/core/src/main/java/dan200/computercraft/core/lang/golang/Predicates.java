// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.golang.Type.Basic;
import dan200.computercraft.core.lang.golang.Type.Interface;
import dan200.computercraft.core.lang.golang.Type.Named;
import dan200.computercraft.core.lang.golang.Type.Term;
import dan200.computercraft.core.lang.golang.Type.TypeParam;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

final class Predicates {
    private Predicates() {
    }

    static boolean isBasic(Type t, int flags) {
        return t.under() instanceof Basic b && b.is(flags);
    }

    static boolean allUnder(Type t, Predicate<Type> test) {
        if (t instanceof TypeParam tp) {
            var terms = typeSet(tp.iface()).terms;
            if (terms == null || terms.isEmpty()) return false;
            for (var term : terms) {
                if (!allUnder(term.type(), test)) return false;
            }
            return true;
        }
        return test.test(t.under());
    }

    static boolean allBasic(Type t, int flags) {
        return allUnder(t, u -> u instanceof Basic b && b.is(flags));
    }

    static boolean isInteger(Type t) {
        return allBasic(t, Type.IS_INTEGER);
    }

    static boolean isUnsigned(Type t) {
        return allBasic(t, Type.IS_UNSIGNED);
    }

    static boolean isFloat(Type t) {
        return allBasic(t, Type.IS_FLOAT);
    }

    static boolean isComplex(Type t) {
        return allBasic(t, Type.IS_COMPLEX);
    }

    static boolean isNumeric(Type t) {
        return allBasic(t, Type.IS_NUMERIC);
    }

    static boolean isString(Type t) {
        return allBasic(t, Type.IS_STRING);
    }

    static boolean isBoolean(Type t) {
        return allBasic(t, Type.IS_BOOLEAN);
    }

    static boolean isOrdered(Type t) {
        return allBasic(t, Type.IS_ORDERED);
    }

    static boolean isConstType(Type t) {
        return t.under() instanceof Basic b && b.is(Type.IS_CONST_TYPE) && !(t instanceof TypeParam);
    }

    static boolean isTyped(Type t) {
        return !(t instanceof Basic b && b.is(Type.IS_UNTYPED));
    }

    static boolean isUntyped(Type t) {
        return !isTyped(t);
    }

    static boolean isInterface(Type t) {
        return !(t instanceof TypeParam) && t.under() instanceof Interface;
    }

    static boolean isTypeParam(Type t) {
        return t instanceof TypeParam;
    }

    static boolean isValid(Type t) {
        return t != Universe.INVALID;
    }

    static boolean hasNil(Type t) {
        if (t instanceof TypeParam tp) {
            var terms = typeSet(tp.iface()).terms;
            if (terms == null || terms.isEmpty()) return false;
            for (var term : terms) {
                if (!hasNil(term.type())) return false;
            }
            return true;
        }
        var u = t.under();
        return u instanceof Type.Pointer || u instanceof Type.Slice || u instanceof Type.MapT || u instanceof Type.Chan
            || u instanceof Type.Signature || u instanceof Interface
            || (u instanceof Basic b && (b.kind == Type.Kind.UNSAFE_POINTER || b.kind == Type.Kind.UNTYPED_NIL));
    }

    static boolean comparable(Type t) {
        return comparable(t, new IdentityHashMap<>(), null);
    }

    static boolean comparable(Type t, Map<Type, Boolean> seen, @Nullable StringBuilder reason) {
        if (seen.containsKey(t)) return true;
        seen.put(t, true);
        if (t instanceof TypeParam tp) {
            var set = typeSet(tp.iface());
            if (set.comparable) return true;
            var terms = set.terms;
            if (terms == null || terms.isEmpty()) return false;
            for (var term : terms) {
                if (!comparable(term.type(), seen, null)) return false;
            }
            return true;
        }
        var u = t.under();
        if (u instanceof Basic b) return b.kind != Type.Kind.UNTYPED_NIL;
        if (u instanceof Type.Pointer || u instanceof Type.Chan || u instanceof Interface) return true;
        if (u instanceof Type.Struct s) {
            for (var f : s.fields) {
                if (!comparable(f.type(), seen, null)) {
                    if (reason != null) reason.append("struct containing ").append(f.type()).append(" cannot be compared");
                    return false;
                }
            }
            return true;
        }
        if (u instanceof Type.Array a) {
            if (!comparable(a.elem, seen, null)) {
                if (reason != null) reason.append(t).append(" cannot be compared");
                return false;
            }
            return true;
        }
        return false;
    }

    static boolean isMapKeyOk(Type t) {
        if (t instanceof TypeParam) return true;
        return comparable(t);
    }

    static @Nullable Type coreType(Type t) {
        if (t instanceof TypeParam tp) {
            var terms = typeSet(tp.iface()).terms;
            if (terms == null || terms.isEmpty()) return null;
            Type u = null;
            for (var term : terms) {
                var tu = term.type().under();
                if (u == null) {
                    u = tu;
                } else if (!identical(u, tu)) {
                    if (u instanceof Type.Chan uc && tu instanceof Type.Chan tc && identical(uc.elem, tc.elem)) {
                        if (uc.dir != tc.dir) {
                            if (uc.dir == Type.SEND_RECV) {
                                u = tu;
                            } else if (tc.dir != Type.SEND_RECV) {
                                return null;
                            }
                        }
                        continue;
                    }
                    return null;
                }
            }
            return u;
        }
        var u = t.under();
        if (u instanceof Interface i && !(t instanceof TypeParam)) {
            var terms = typeSet(i).terms;
            if (terms != null && terms.size() == 1) return terms.get(0).type().under();
        }
        return u;
    }

    static @Nullable Type coreString(Type t) {
        if (t instanceof TypeParam tp) {
            var terms = typeSet(tp.iface()).terms;
            if (terms == null || terms.isEmpty()) return null;
            Type u = null;
            var hasString = false;
            for (var term : terms) {
                var tu = term.type().under();
                if (isBasic(tu, Type.IS_STRING)) {
                    tu = Universe.STRING;
                    hasString = true;
                }
                if (u == null) {
                    u = tu;
                } else if (!identical(u, tu)) {
                    if (hasString && (isByteSlice(tu) || isByteSlice(u))) {
                        u = Universe.STRING;
                        continue;
                    }
                    return null;
                }
            }
            return u;
        }
        return coreType(t);
    }

    static boolean isByteSlice(Type t) {
        return t.under() instanceof Type.Slice s && s.elem.under() instanceof Basic b && b.kind == Type.Kind.UINT8;
    }

    static boolean isRuneSlice(Type t) {
        return t.under() instanceof Type.Slice s && s.elem.under() instanceof Basic b && b.kind == Type.Kind.INT32;
    }

    static boolean identical(Type x, Type y) {
        return identical(x, y, null, 0);
    }

    private record Pair(Type x, Type y) {
    }

    private static boolean identical(Type x, Type y, @Nullable List<Pair> seen, int depth) {
        if (x == y) return true;
        if (depth > 100) return true;
        if (x instanceof Basic bx) {
            if (y instanceof Basic by) return bx.kind == by.kind;
            return false;
        }
        if (x instanceof Named nx) {
            if (!(y instanceof Named ny)) return false;
            if (nx.orig() != ny.orig()) return false;
            if (nx.typeArgs.size() != ny.typeArgs.size()) return false;
            if (nx.typeArgs.isEmpty()) return nx == ny || nx.obj == ny.obj;
            for (var i = 0; i < nx.typeArgs.size(); i++) {
                if (!identical(nx.typeArgs.get(i), ny.typeArgs.get(i), seen, depth + 1)) return false;
            }
            return true;
        }
        if (x instanceof TypeParam || y instanceof TypeParam) return false;
        if (x instanceof Type.Pointer px) return y instanceof Type.Pointer py && identical(px.elem, py.elem, seen, depth + 1);
        if (x instanceof Type.Slice sx) return y instanceof Type.Slice sy && identical(sx.elem, sy.elem, seen, depth + 1);
        if (x instanceof Type.Array ax) {
            return y instanceof Type.Array ay && ax.len == ay.len && identical(ax.elem, ay.elem, seen, depth + 1);
        }
        if (x instanceof Type.MapT mx) {
            return y instanceof Type.MapT my && identical(mx.key, my.key, seen, depth + 1) && identical(mx.elem, my.elem, seen, depth + 1);
        }
        if (x instanceof Type.Chan cx) {
            return y instanceof Type.Chan cy && cx.dir == cy.dir && identical(cx.elem, cy.elem, seen, depth + 1);
        }
        if (x instanceof Type.Struct sx) {
            if (!(y instanceof Type.Struct sy) || sx.fields.size() != sy.fields.size()) return false;
            for (var i = 0; i < sx.fields.size(); i++) {
                var fx = sx.fields.get(i);
                var fy = sy.fields.get(i);
                if (fx.embedded != fy.embedded || !fx.name.equals(fy.name)) return false;
                if (!fx.exported() && fx.pkg != fy.pkg) return false;
                var tx = sx.tags.get(i);
                var ty = sy.tags.get(i);
                if (!(tx == null ? ty == null || ty.isEmpty() : tx.equals(ty == null ? "" : ty))) return false;
                if (!identical(fx.type(), fy.type(), seen, depth + 1)) return false;
            }
            return true;
        }
        if (x instanceof Type.Tuple tx) {
            if (!(y instanceof Type.Tuple ty) || tx.size() != ty.size()) return false;
            for (var i = 0; i < tx.size(); i++) {
                if (!identical(tx.at(i), ty.at(i), seen, depth + 1)) return false;
            }
            return true;
        }
        if (x instanceof Type.Signature sx) {
            if (!(y instanceof Type.Signature sy)) return false;
            if (sx.variadic != sy.variadic || sx.typeParams.size() != sy.typeParams.size()) return false;
            return identical(sx.params, sy.params, seen, depth + 1) && identical(sx.results, sy.results, seen, depth + 1);
        }
        if (x instanceof Type.Union ux) {
            if (!(y instanceof Type.Union uy) || ux.terms.size() != uy.terms.size()) return false;
            for (var i = 0; i < ux.terms.size(); i++) {
                if (ux.terms.get(i).tilde() != uy.terms.get(i).tilde()) return false;
                if (!identical(ux.terms.get(i).type(), uy.terms.get(i).type(), seen, depth + 1)) return false;
            }
            return true;
        }
        if (x instanceof Interface ix) {
            if (!(y instanceof Interface iy)) return false;
            if (seen != null) {
                for (var p : seen) {
                    if ((p.x == x && p.y == y) || (p.x == y && p.y == x)) return true;
                }
            }
            var sx = typeSet(ix);
            var sy = typeSet(iy);
            if (sx.comparable != sy.comparable) return false;
            if (!sameTerms(sx.terms, sy.terms)) return false;
            var mx = sx.methods;
            var my = sy.methods;
            if (mx.size() != my.size()) return false;
            var nextSeen = seen == null ? new ArrayList<Pair>() : seen;
            nextSeen.add(new Pair(x, y));
            for (var m : mx) {
                Obj.Func other = null;
                for (var n : my) {
                    if (n.name.equals(m.name)) {
                        other = n;
                        break;
                    }
                }
                if (other == null || !identical(m.type(), other.type(), nextSeen, depth + 1)) return false;
            }
            return true;
        }
        return false;
    }

    private static boolean sameTerms(@Nullable List<Term> a, @Nullable List<Term> b) {
        if (a == null || b == null) return a == b;
        if (a.size() != b.size()) return false;
        for (var t : a) {
            var found = false;
            for (var u : b) {
                if (t.tilde() == u.tilde() && identical(t.type(), u.type())) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    static final class TypeSet {
        final List<Obj.Func> methods;
        final @Nullable List<Term> terms;
        final boolean comparable;

        TypeSet(List<Obj.Func> methods, @Nullable List<Term> terms, boolean comparable) {
            this.methods = methods;
            this.terms = terms;
            this.comparable = comparable;
        }

        boolean isEmpty() {
            return terms != null && terms.isEmpty();
        }

        boolean isAll() {
            return terms == null && methods.isEmpty() && !comparable;
        }
    }

    static TypeSet typeSet(Interface i) {
        if (i.allMethods == null) computeTypeSet(i, 0);
        var methods = i.allMethods;
        return new TypeSet(methods == null ? List.of() : methods, i.terms, i.comparable);
    }

    static void computeTypeSet(Interface i, int depth) {
        if (i.allMethods != null) return;
        if (i.computing || depth > 50) {
            i.allMethods = new ArrayList<>(i.methods);
            return;
        }
        i.computing = true;
        var methods = new ArrayList<>(i.methods);
        List<Term> terms = null;
        var comparable = false;
        for (var e : i.embeddeds) {
            List<Term> eterms;
            if (e instanceof Type.Union u) {
                eterms = new ArrayList<>();
                for (var t : u.terms) {
                    var tt = t.type();
                    if (!t.tilde() && tt.under() instanceof Interface ei && !(tt instanceof TypeParam)) {
                        computeTypeSet(ei, depth + 1);
                        var et = ei.terms;
                        if (et == null) {
                            eterms = null;
                            break;
                        }
                        eterms.addAll(et);
                    } else {
                        eterms.add(t);
                    }
                }
            } else if (e.under() instanceof Interface ei && !(e instanceof TypeParam)) {
                computeTypeSet(ei, depth + 1);
                var em = ei.allMethods;
                if (em != null) {
                    for (var m : em) {
                        var dup = false;
                        for (var o : methods) {
                            if (o.name.equals(m.name)) {
                                dup = true;
                                break;
                            }
                        }
                        if (!dup) methods.add(m);
                    }
                }
                comparable |= ei.comparable;
                eterms = ei.terms;
            } else {
                eterms = new ArrayList<>();
                eterms.add(new Term(false, e));
            }
            if (eterms != null) terms = terms == null ? new ArrayList<>(eterms) : intersect(terms, eterms);
        }
        i.terms = terms == null ? null : normalize(terms);
        i.comparable = comparable;
        i.allMethods = methods;
        i.computing = false;
    }

    private static List<Term> normalize(List<Term> terms) {
        var out = new ArrayList<Term>();
        outer:
        for (var t : terms) {
            for (var j = 0; j < out.size(); j++) {
                var o = out.get(j);
                if (termSubset(t, o)) continue outer;
                if (termSubset(o, t)) {
                    out.set(j, t);
                    continue outer;
                }
            }
            out.add(t);
        }
        return out;
    }

    static boolean termSubset(Term a, Term b) {
        if (b.tilde()) return identical(a.type().under(), b.type().under()) || identical(a.type().under(), b.type());
        if (a.tilde()) return false;
        return identical(a.type(), b.type());
    }

    private static List<Term> intersect(List<Term> xs, List<Term> ys) {
        var out = new ArrayList<Term>();
        for (var x : xs) {
            for (var y : ys) {
                if (termSubset(x, y)) {
                    out.add(x);
                } else if (termSubset(y, x)) {
                    out.add(y);
                }
            }
        }
        return normalize(out);
    }

    static boolean termIncludes(Term t, Type type) {
        if (t.tilde()) return identical(type.under(), t.type().under());
        return identical(type, t.type());
    }

    static final class Lookup {
        @Nullable Obj obj;
        int[] index = new int[0];
        boolean indirect;
        boolean ambiguous;
    }

    @SuppressWarnings("ArrayRecordComponent")
    private record Embedded(Type type, int[] index, boolean indirect, boolean multiples) {
    }

    private static int[] concat(int[] a, int i) {
        var r = java.util.Arrays.copyOf(a, a.length + 1);
        r[a.length] = i;
        return r;
    }

    static Lookup lookup(Type t, Obj.@Nullable Pkg pkg, String name, boolean foldCase) {
        var result = new Lookup();
        if (name.equals("_")) return result;
        var typ = t;
        var isPtr = false;
        if (typ instanceof Type.Pointer p && !(p.elem instanceof TypeParam)) {
            if (p.elem.under() instanceof Interface) return result;
            typ = p.elem;
            isPtr = true;
        } else if (typ instanceof Type.Pointer p && p.elem instanceof TypeParam) {
            typ = p.elem;
            isPtr = true;
        }
        if (typ instanceof TypeParam tp) {
            var set = typeSet(tp.iface());
            for (var m : set.methods) {
                if (sameName(m.name, name, foldCase)) {
                    result.obj = m;
                    result.indirect = isPtr;
                    return result;
                }
            }
            return result;
        }
        List<Embedded> current = new ArrayList<>();
        current.add(new Embedded(typ, new int[0], isPtr, false));
        var seen = new IdentityHashMap<Type, Boolean>();
        while (!current.isEmpty()) {
            var next = new ArrayList<Embedded>();
            Obj found = null;
            int[] foundIndex = new int[0];
            var foundIndirect = false;
            var count = 0;
            for (var e : current) {
                var et = e.type;
                if (et instanceof Named n) {
                    n.expand();
                    if (seen.containsKey(n)) continue;
                    seen.put(n, true);
                    for (var i = 0; i < n.methods.size(); i++) {
                        var m = n.methods.get(i);
                        if (sameName(m.name, name, foldCase) && (foldCase || m.exported() || m.pkg == pkg || pkg == null)) {
                            count++;
                            if (count > 1 || e.multiples) {
                                result.ambiguous = true;
                                result.index = e.index;
                                return result;
                            }
                            found = m;
                            foundIndex = concat(e.index, i);
                            foundIndirect = e.indirect;
                        }
                    }
                }
                var u = et.under();
                if (u instanceof Type.Struct s) {
                    for (var i = 0; i < s.fields.size(); i++) {
                        var f = s.fields.get(i);
                        if (sameName(f.name, name, foldCase) && (foldCase || f.exported() || f.pkg == pkg || pkg == null)) {
                            count++;
                            if (count > 1 || e.multiples) {
                                result.ambiguous = true;
                                result.index = e.index;
                                return result;
                            }
                            found = f;
                            foundIndex = concat(e.index, i);
                            foundIndirect = e.indirect;
                            continue;
                        }
                        if (found == null && f.embedded) {
                            var ft = f.type();
                            var ptr = false;
                            if (ft instanceof Type.Pointer p) {
                                ft = p.elem;
                                ptr = true;
                            }
                            next.add(new Embedded(ft, concat(e.index, i), e.indirect || ptr, e.multiples));
                        }
                    }
                } else if (u instanceof Interface iface) {
                    var set = typeSet(iface);
                    for (var i = 0; i < set.methods.size(); i++) {
                        var m = set.methods.get(i);
                        if (sameName(m.name, name, foldCase)) {
                            count++;
                            if (count > 1 || e.multiples) {
                                result.ambiguous = true;
                                result.index = e.index;
                                return result;
                            }
                            found = m;
                            foundIndex = concat(e.index, i);
                            foundIndirect = e.indirect;
                        }
                    }
                }
            }
            if (found != null) {
                result.obj = found;
                result.index = foundIndex;
                result.indirect = foundIndirect;
                return result;
            }
            current = consolidate(next);
        }
        return result;
    }

    private static boolean sameName(String a, String b, boolean foldCase) {
        return foldCase ? a.equalsIgnoreCase(b) : a.equals(b);
    }

    private static List<Embedded> consolidate(List<Embedded> list) {
        var out = new ArrayList<Embedded>();
        for (var e : list) {
            var dup = -1;
            for (var j = 0; j < out.size(); j++) {
                if (identical(out.get(j).type, e.type)) {
                    dup = j;
                    break;
                }
            }
            if (dup >= 0) {
                var o = out.get(dup);
                out.set(dup, new Embedded(o.type, o.index, o.indirect, true));
            } else {
                out.add(e);
            }
        }
        return out;
    }

    static boolean ptrRecv(Obj.Func m) {
        if (m.interfaceMethod) return false;
        if (m.origin != null) return ptrRecv(m.origin);
        return m.ptrRecv;
    }

    static final class Subst {
        final IdentityHashMap<TypeParam, Type> map = new IdentityHashMap<>();
        final @Nullable Instantiator inst;

        Subst(@Nullable Instantiator inst) {
            this.inst = inst;
        }

        boolean isEmpty() {
            return map.isEmpty();
        }
    }

    interface Instantiator {
        Type instantiate(Named generic, List<Type> args);
    }

    static Type subst(Type t, Subst s) {
        if (s.isEmpty()) return t;
        return subst(t, s, 0);
    }

    static Type subst(Type t, Subst s, int depth) {
        if (depth > 60) return t;
        if (t instanceof TypeParam tp) {
            var r = s.map.get(tp);
            return r != null ? r : t;
        }
        if (t instanceof Basic) return t;
        if (t instanceof Named n) {
            if (n.typeArgs.isEmpty()) return t;
            var args = new ArrayList<Type>();
            var changed = false;
            for (var a : n.typeArgs) {
                var na = subst(a, s, depth + 1);
                if (na != a) changed = true;
                args.add(na);
            }
            if (!changed) return t;
            var inst = s.inst;
            if (inst == null) return t;
            return inst.instantiate(n.orig(), args);
        }
        if (t instanceof Type.Pointer p) {
            var e = subst(p.elem, s, depth + 1);
            return e == p.elem ? t : new Type.Pointer(e);
        }
        if (t instanceof Type.Slice sl) {
            var e = subst(sl.elem, s, depth + 1);
            return e == sl.elem ? t : new Type.Slice(e);
        }
        if (t instanceof Type.Array a) {
            var e = subst(a.elem, s, depth + 1);
            return e == a.elem ? t : new Type.Array(a.len, e);
        }
        if (t instanceof Type.MapT m) {
            var k = subst(m.key, s, depth + 1);
            var e = subst(m.elem, s, depth + 1);
            return k == m.key && e == m.elem ? t : new Type.MapT(k, e);
        }
        if (t instanceof Type.Chan c) {
            var e = subst(c.elem, s, depth + 1);
            return e == c.elem ? t : new Type.Chan(c.dir, e);
        }
        if (t instanceof Type.Struct st) {
            var changed = false;
            var fields = new ArrayList<Obj.Var>();
            for (var f : st.fields) {
                var ft = subst(f.type(), s, depth + 1);
                if (ft != f.type()) {
                    changed = true;
                    var nf = new Obj.Var(f.name, ft, f.pos, f.pkg);
                    nf.isField = true;
                    nf.embedded = f.embedded;
                    nf.index = f.index;
                    fields.add(nf);
                } else {
                    fields.add(f);
                }
            }
            return changed ? new Type.Struct(fields, st.tags) : t;
        }
        if (t instanceof Type.Tuple tu) {
            var changed = false;
            var vars = new ArrayList<Obj.Var>();
            for (var v : tu.vars) {
                var vt = subst(v.type(), s, depth + 1);
                if (vt != v.type()) {
                    changed = true;
                    var nv = new Obj.Var(v.name, vt, v.pos, v.pkg);
                    nv.isParam = v.isParam;
                    vars.add(nv);
                } else {
                    vars.add(v);
                }
            }
            return changed ? new Type.Tuple(vars) : t;
        }
        if (t instanceof Type.Signature sig) {
            var params = (Type.Tuple) subst(sig.params, s, depth + 1);
            var results = (Type.Tuple) subst(sig.results, s, depth + 1);
            if (params == sig.params && results == sig.results) return t;
            var ns = new Type.Signature(params, results, sig.variadic);
            ns.recv = sig.recv;
            return ns;
        }
        if (t instanceof Type.Union u) {
            var terms = new ArrayList<Term>();
            var changed = false;
            for (var term : u.terms) {
                var tt = subst(term.type(), s, depth + 1);
                if (tt != term.type()) changed = true;
                terms.add(new Term(term.tilde(), tt));
            }
            return changed ? new Type.Union(terms) : t;
        }
        if (t instanceof Interface i) {
            var changed = false;
            var ni = new Interface();
            for (var m : i.methods) {
                var mt = subst(m.type(), s, depth + 1);
                if (mt != m.type()) changed = true;
                var nm = new Obj.Func(m.name, mt, m.pos, m.pkg);
                nm.isMethod = true;
                nm.interfaceMethod = true;
                ni.methods.add(nm);
            }
            for (var e : i.embeddeds) {
                var ne = subst(e, s, depth + 1);
                if (ne != e) changed = true;
                ni.embeddeds.add(ne);
            }
            ni.implicit = i.implicit;
            return changed ? ni : t;
        }
        return t;
    }

    static boolean hasTypeParam(Type t) {
        return hasTypeParam(t, 0);
    }

    private static boolean hasTypeParam(Type t, int depth) {
        if (depth > 40) return false;
        if (t instanceof TypeParam) return true;
        if (t instanceof Named n) {
            for (var a : n.typeArgs) {
                if (hasTypeParam(a, depth + 1)) return true;
            }
            return false;
        }
        if (t instanceof Type.Pointer p) return hasTypeParam(p.elem, depth + 1);
        if (t instanceof Type.Slice s) return hasTypeParam(s.elem, depth + 1);
        if (t instanceof Type.Array a) return hasTypeParam(a.elem, depth + 1);
        if (t instanceof Type.MapT m) return hasTypeParam(m.key, depth + 1) || hasTypeParam(m.elem, depth + 1);
        if (t instanceof Type.Chan c) return hasTypeParam(c.elem, depth + 1);
        if (t instanceof Type.Struct s) {
            for (var f : s.fields) {
                if (hasTypeParam(f.type(), depth + 1)) return true;
            }
            return false;
        }
        if (t instanceof Type.Tuple tu) {
            for (var v : tu.vars) {
                if (hasTypeParam(v.type(), depth + 1)) return true;
            }
            return false;
        }
        if (t instanceof Type.Signature sig) return hasTypeParam(sig.params, depth + 1) || hasTypeParam(sig.results, depth + 1);
        if (t instanceof Interface i) {
            for (var m : i.methods) {
                if (hasTypeParam(m.type(), depth + 1)) return true;
            }
            for (var e : i.embeddeds) {
                if (hasTypeParam(e, depth + 1)) return true;
            }
            return false;
        }
        if (t instanceof Type.Union u) {
            for (var term : u.terms) {
                if (hasTypeParam(term.type(), depth + 1)) return true;
            }
        }
        return false;
    }
}
