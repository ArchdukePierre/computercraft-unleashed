// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import dan200.computercraft.core.lang.managed.Type.ArrayType;
import dan200.computercraft.core.lang.managed.Type.ClassType;
import dan200.computercraft.core.lang.managed.Type.InferVar;
import dan200.computercraft.core.lang.managed.Type.TypeVar;
import dan200.computercraft.core.lang.managed.Type.Wildcard;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Types {
    public final Sym.ClassSym object;
    public final Sym.ClassSym string;
    private final Map<Sym.ClassSym, List<ClassType>> supertypeCache = new IdentityHashMap<>();

    public Types(Sym.ClassSym object, Sym.ClassSym string) {
        this.object = object;
        this.string = string;
    }

    public ClassType objectType() {
        return new ClassType(object, List.of());
    }

    public ClassType stringType() {
        return new ClassType(string, List.of());
    }

    public static Map<TypeVar, Type> bindings(Sym.ClassSym sym, List<Type> args) {
        var map = new HashMap<TypeVar, Type>();
        if (args.size() == sym.typeParams.size()) {
            for (var i = 0; i < args.size(); i++) map.put(sym.typeParams.get(i), args.get(i));
        }
        return map;
    }

    public static Type subst(Type t, Map<TypeVar, ? extends Type> map) {
        if (map.isEmpty()) return t;
        t = Type.resolve(t);
        if (t instanceof TypeVar tv) {
            var r = map.get(tv);
            return r != null ? r : t;
        }
        if (t instanceof ClassType ct) {
            if (ct.args.isEmpty()) return ct;
            var args = new ArrayList<Type>(ct.args.size());
            var changed = false;
            for (var a : ct.args) {
                var s = subst(a, map);
                if (s != a) changed = true;
                args.add(s);
            }
            if (!changed) return ct;
            var out = new ClassType(ct.sym, args);
            out.names = ct.names;
            return out;
        }
        if (t instanceof ArrayType at) {
            var e = subst(at.elem, map);
            return e == at.elem ? at : new ArrayType(e, at.rank);
        }
        if (t instanceof Wildcard w) {
            if (w.kind == 0) return w;
            var b = subst(w.bound, map);
            return b == w.bound ? w : new Wildcard(w.kind, b);
        }
        return t;
    }

    public static Map<TypeVar, Type> siteBindings(Type site) {
        site = Type.resolve(site);
        if (site instanceof ClassType ct && !ct.args.isEmpty()) return bindings(ct.sym, ct.args);
        return Map.of();
    }

    public List<ClassType> directSupertypes(ClassType ct) {
        var out = new ArrayList<ClassType>();
        var sym = ct.sym;
        var map = ct.args.isEmpty() ? Map.<TypeVar, Type>of() : bindings(sym, ct.args);
        var raw = ct.isRaw();
        if (sym.superclass instanceof ClassType sc) out.add((ClassType) (raw ? erasure(sc) : subst(sc, map)));
        for (var i : sym.interfaces) {
            if (i instanceof ClassType ic) out.add((ClassType) (raw ? erasure(ic) : subst(ic, map)));
        }
        if (sym.superclass == null && sym != object && !sym.isInterface()) out.add(objectType());
        if (sym.isInterface() && sym.interfaces.isEmpty()) out.add(objectType());
        return out;
    }

    public @Nullable ClassType asSuper(Type t, Sym.ClassSym target) {
        t = Type.resolve(t);
        if (t instanceof TypeVar tv) {
            for (var b : tv.bounds) {
                var r = asSuper(b, target);
                if (r != null) return r;
            }
            return target == object ? objectType() : null;
        }
        if (t instanceof Wildcard w) return w.kind == 1 ? asSuper(w.bound, target) : target == object ? objectType() : null;
        if (t instanceof ArrayType) return target == object ? objectType() : null;
        if (!(t instanceof ClassType ct)) return null;
        return asSuperRec(ct, target, new HashSet<>(), 0);
    }

    private @Nullable ClassType asSuperRec(ClassType ct, Sym.ClassSym target, Set<Sym.ClassSym> seen, int depth) {
        if (ct.sym == target) return ct;
        if (depth > 64 || !seen.add(ct.sym)) return null;
        for (var s : directSupertypes(ct)) {
            var r = asSuperRec(s, target, seen, depth + 1);
            if (r != null) return r;
        }
        return null;
    }

    public boolean isSubclass(Sym.ClassSym a, Sym.ClassSym b) {
        if (a == b || b == object) return true;
        return asSuper(new ClassType(a, List.of()), b) != null;
    }

    public List<ClassType> allSupertypes(ClassType ct) {
        var out = new ArrayList<ClassType>();
        var seen = new HashSet<Sym.ClassSym>();
        var queue = new ArrayList<ClassType>();
        queue.add(ct);
        var i = 0;
        while (i < queue.size() && i < 256) {
            var c = queue.get(i++);
            if (!seen.add(c.sym)) continue;
            out.add(c);
            queue.addAll(directSupertypes(c));
        }
        return out;
    }

    public Type erasure(Type t) {
        t = Type.resolve(t);
        if (t instanceof ClassType ct) return ct.args.isEmpty() ? ct : new ClassType(ct.sym, List.of());
        if (t instanceof ArrayType at) return new ArrayType(erasure(at.elem), at.rank);
        if (t instanceof TypeVar tv) return tv.bounds.isEmpty() ? objectType() : erasure(tv.bounds.get(0));
        if (t instanceof Wildcard w) return w.kind == 1 ? erasure(w.bound) : objectType();
        if (t instanceof InferVar) return objectType();
        return t;
    }

    public boolean isSubtype(Type a, Type b) {
        a = Type.resolve(a);
        b = Type.resolve(b);
        if (a == b) return true;
        if (a.isUnknown() || b.isUnknown()) return true;
        if (a instanceof InferVar ia) {
            ia.upper.add(b);
            if (b instanceof InferVar ib) ib.lower.add(a);
            return true;
        }
        if (b instanceof InferVar ib) {
            ib.lower.add(a);
            return true;
        }
        if (a == Type.NULL) return b.isReference() || b instanceof InferVar;
        if (b instanceof ClassType bc && bc.sym == object) return a.isReference();
        if (a instanceof TypeVar ta) {
            if (b instanceof TypeVar && a == b) return true;
            for (var bound : ta.bounds) {
                if (isSubtype(bound, b)) return true;
            }
            return ta.bounds.isEmpty() && b instanceof ClassType bc2 && bc2.sym == object;
        }
        if (b instanceof TypeVar tb && tb.intersection) {
            for (var bound : tb.bounds) {
                if (!isSubtype(a, bound)) return false;
            }
            return true;
        }
        if (b instanceof TypeVar) return false;
        if (a instanceof ArrayType aa) {
            if (b instanceof ArrayType ab) {
                if (aa.rank != ab.rank) return false;
                if (aa.elem.isPrim() || ab.elem.isPrim()) return Type.same(aa.elem, ab.elem);
                return isSubtype(aa.elem, ab.elem);
            }
            if (b instanceof ClassType bc) {
                var n = bc.sym.fullName;
                return n.equals("java.lang.Cloneable") || n.equals("java.io.Serializable") || n.equals("System.Array")
                    || n.equals("System.Collections.IEnumerable") || isArrayInterface(aa, bc);
            }
            return false;
        }
        if (a instanceof ClassType ac && b instanceof ClassType bc) {
            var sup = asSuper(ac, bc.sym);
            if (sup == null) return false;
            if (bc.args.isEmpty() || sup.args.isEmpty()) return true;
            if (sup.args.size() != bc.args.size()) return true;
            for (var i = 0; i < bc.args.size(); i++) {
                if (!containedBy(sup.args.get(i), bc.args.get(i), bc.sym, i)) return false;
            }
            return true;
        }
        if (b instanceof Wildcard wb) return wb.kind != 1 || isSubtype(a, wb.bound);
        return false;
    }

    private boolean isArrayInterface(ArrayType aa, ClassType bc) {
        var n = bc.sym.fullName;
        if (!(n.equals("System.Collections.Generic.IEnumerable") || n.equals("System.Collections.Generic.IList")
            || n.equals("System.Collections.Generic.ICollection") || n.equals("System.Collections.Generic.IReadOnlyList")
            || n.equals("System.Collections.Generic.IReadOnlyCollection"))) {
            return false;
        }
        if (bc.args.size() != 1) return true;
        var arg = Type.resolve(bc.args.get(0));
        if (arg instanceof InferVar iv) {
            iv.eq.add(aa.elem);
            return true;
        }
        return Type.same(arg, aa.elem) || !aa.elem.isPrim() && isSubtype(aa.elem, arg);
    }

    private boolean containedBy(Type a, Type b, Sym.ClassSym owner, int index) {
        a = Type.resolve(a);
        b = Type.resolve(b);
        if (b.isUnknown() || a.isUnknown()) return true;
        if (b instanceof InferVar ib) {
            if (a instanceof Wildcard wa) {
                if (wa.kind == 1) ib.upper.add(wa.bound);
                if (wa.kind == 2) ib.lower.add(wa.bound);
                return true;
            }
            ib.eq.add(a);
            if (a instanceof InferVar ia) ia.eq.add(b);
            return true;
        }
        if (b instanceof Wildcard wb) {
            if (wb.kind == 0) return true;
            if (a instanceof Wildcard wa) {
                if (wa.kind == wb.kind) return wb.kind == 1 ? isSubtype(wa.bound, wb.bound) : isSubtype(wb.bound, wa.bound);
                return wa.kind == 0 && wb.kind == 1 && wb.bound instanceof ClassType c && c.sym == object;
            }
            return wb.kind == 1 ? isSubtype(a, wb.bound) : isSubtype(wb.bound, a);
        }
        if (a instanceof InferVar ia) {
            ia.eq.add(b);
            return true;
        }
        if (Type.same(a, b)) return true;
        if (owner.typeParams.size() > index) {
            var tv = owner.typeParams.get(index);
            if (tv.owner instanceof String variance) {
                if (variance.equals("out")) return isSubtype(a, b);
                if (variance.equals("in")) return isSubtype(b, a);
            }
        }
        if (a instanceof Wildcard) return false;
        if (a instanceof ClassType ac && b instanceof ClassType bc && ac.sym == bc.sym && (ac.args.isEmpty() || bc.args.isEmpty())) return true;
        if (a instanceof TypeVar || b instanceof TypeVar) return false;
        if (a instanceof ClassType ac && b instanceof ClassType bc && ac.sym == bc.sym && ac.args.size() == bc.args.size()) {
            for (var i = 0; i < ac.args.size(); i++) {
                if (!containedBy(ac.args.get(i), bc.args.get(i), ac.sym, i)) return false;
            }
            return true;
        }
        if (a instanceof ArrayType aa && b instanceof ArrayType ab) return containedBy(aa.elem, ab.elem, owner, -1);
        return false;
    }

    public Type lub(Type a, Type b) {
        return lub(a, b, 0);
    }

    private int intersections;

    private Type lub(Type a, Type b, int depth) {
        a = Type.resolve(a);
        b = Type.resolve(b);
        if (a.isUnknown()) return b;
        if (b.isUnknown()) return a;
        if (a == Type.NULL) return b;
        if (b == Type.NULL) return a;
        if (isSubtype(a, b) && !(b instanceof InferVar)) return b;
        if (isSubtype(b, a) && !(a instanceof InferVar)) return a;
        if (a instanceof ArrayType aa && b instanceof ArrayType ab && aa.rank == ab.rank && !aa.elem.isPrim() && !ab.elem.isPrim()) {
            return new ArrayType(lub(aa.elem, ab.elem, depth), aa.rank);
        }
        if (a instanceof ArrayType || b instanceof ArrayType) return objectType();
        var supers = new ArrayList<ClassType>();
        if (a instanceof ClassType ca) {
            supers.addAll(allSupertypes(ca));
        } else if (a instanceof TypeVar ta) {
            for (var bound : ta.bounds) {
                if (bound instanceof ClassType bc) supers.addAll(allSupertypes(bc));
            }
        }
        var candidates = new ArrayList<Sym.ClassSym>();
        for (var st : supers) {
            if (st.sym == object || candidates.contains(st.sym)) continue;
            if (asSuper(b, st.sym) != null) candidates.add(st.sym);
        }
        var minimal = new ArrayList<Sym.ClassSym>();
        for (var c : candidates) {
            var isMinimal = true;
            for (var d : candidates) {
                if (d != c && isSubclass(d, c)) {
                    isMinimal = false;
                    break;
                }
            }
            if (isMinimal) minimal.add(c);
        }
        var results = new ArrayList<Type>();
        for (var c : minimal) {
            var sa = asSuper(a, c);
            var sb = asSuper(b, c);
            if (sa == null || sb == null) continue;
            if (sa.args.isEmpty() || sb.args.isEmpty() || Type.same(sa, sb)) {
                results.add(sa.args.isEmpty() || sb.args.isEmpty() ? new ClassType(c, List.of()) : sa);
                continue;
            }
            var args = new ArrayList<Type>();
            for (var i = 0; i < sa.args.size(); i++) {
                var x = sa.args.get(i);
                var y = i < sb.args.size() ? sb.args.get(i) : x;
                if (Type.same(x, y)) {
                    args.add(x);
                } else if (depth >= 2) {
                    args.add(new Wildcard(0, objectType()));
                } else {
                    args.add(new Wildcard(1, lub(boundOf(x), boundOf(y), depth + 1)));
                }
            }
            results.add(new ClassType(c, args));
        }
        if (results.isEmpty()) return objectType();
        if (results.size() == 1) return results.get(0);
        results.sort((x, y) -> Boolean.compare(x.classSym() != null && x.classSym().isInterface(), y.classSym() != null && y.classSym().isInterface()));
        var tv = new TypeVar("INT#" + ++intersections);
        tv.intersection = true;
        tv.bounds.addAll(results);
        return tv;
    }

    private Type boundOf(Type t) {
        return t instanceof Wildcard w && w.kind == 1 ? w.bound : t instanceof Wildcard ? objectType() : t;
    }

    public Type upperBound(Type t) {
        t = Type.resolve(t);
        if (t instanceof Wildcard w) return w.kind == 1 ? w.bound : objectType();
        return t;
    }

    public Type captureUpper(Type t) {
        t = Type.resolve(t);
        if (t instanceof ClassType ct && !ct.args.isEmpty()) {
            var changed = false;
            var args = new ArrayList<Type>(ct.args.size());
            for (var i = 0; i < ct.args.size(); i++) {
                var a = Type.resolve(ct.args.get(i));
                if (a instanceof Wildcard w) {
                    changed = true;
                    if (w.kind == 1) {
                        args.add(w.bound);
                    } else if (w.kind == 2) {
                        args.add(w.bound);
                    } else {
                        var tp = i < ct.sym.typeParams.size() ? ct.sym.typeParams.get(i) : null;
                        args.add(tp != null && !tp.bounds.isEmpty() && !(tp.bounds.get(0) instanceof ClassType c && c.args.contains(tp)) ? erasure(tp.bounds.get(0)) : objectType());
                    }
                } else {
                    args.add(a);
                }
            }
            if (changed) return new ClassType(ct.sym, args);
        }
        return t;
    }

    public Sym.@Nullable MethodSym findSam(Sym.ClassSym sym) {
        if (sym.samComputed) return sym.samCache;
        sym.samComputed = true;
        if (sym.isDelegate()) {
            var inv = sym.methodsNamed("Invoke");
            sym.samCache = inv.isEmpty() ? null : inv.get(0);
            return sym.samCache;
        }
        if (!sym.isInterface()) return null;
        Sym.MethodSym found = null;
        var all = allSupertypes(new ClassType(sym, List.of()));
        var concrete = new HashSet<String>();
        for (var st : all) {
            for (var list : st.sym.methods.values()) {
                for (var m : list) {
                    if (!m.isAbstract() && !m.isStatic()) concrete.add(m.name + "/" + m.params.size());
                }
            }
        }
        for (var st : all) {
            if (st.sym == object) continue;
            for (var list : st.sym.methods.values()) {
                for (var m : list) {
                    if (!m.isAbstract() || m.isStatic()) continue;
                    if (isObjectMethod(m)) continue;
                    if (concrete.contains(m.name + "/" + m.params.size())) continue;
                    if (found != null) {
                        if (found.name.equals(m.name) && found.params.size() == m.params.size()) continue;
                        sym.samCache = null;
                        return null;
                    }
                    found = m;
                }
            }
        }
        sym.samCache = found;
        return found;
    }

    private boolean isObjectMethod(Sym.MethodSym m) {
        for (var om : object.methodsNamed(m.name)) {
            if (om.params.size() == m.params.size()) return true;
        }
        return false;
    }

    public Type.@Nullable FuncType samType(Type t) {
        t = captureUpper(upperBound(Type.resolve(t)));
        if (!(t instanceof ClassType ct)) return null;
        var sam = findSam(ct.sym);
        if (sam == null) return null;
        var owner = asSuper(ct, sam.owner);
        if (owner != null) owner = (ClassType) captureUpper(owner);
        var map = owner == null ? Map.<TypeVar, Type>of() : siteBindings(owner);
        var params = new ArrayList<Type>();
        for (var p : sam.params) params.add(upperBound(subst(p, map)));
        return new Type.FuncType(params, subst(sam.ret, map));
    }
}
