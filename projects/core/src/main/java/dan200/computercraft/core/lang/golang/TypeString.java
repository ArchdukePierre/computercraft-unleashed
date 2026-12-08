// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;

final class TypeString {
    private final StringBuilder out = new StringBuilder();
    private final Obj.@Nullable Pkg local;
    private final boolean runtime;
    private final IdentityHashMap<Type, Boolean> seen = new IdentityHashMap<>();
    private int depth;

    private TypeString(Obj.@Nullable Pkg local, boolean runtime) {
        this.local = local;
        this.runtime = runtime;
    }

    static String of(Type t, Obj.@Nullable Pkg local) {
        var p = new TypeString(local, false);
        p.type(t);
        return p.out.toString();
    }

    static String runtime(Type t) {
        var p = new TypeString(null, true);
        p.type(t);
        return p.out.toString();
    }

    static String tuple(Type.Tuple t, boolean variadic, Obj.@Nullable Pkg local) {
        var p = new TypeString(local, false);
        p.params(t, variadic);
        return p.out.toString();
    }

    static String signature(Type.Signature s, Obj.@Nullable Pkg local) {
        var p = new TypeString(local, false);
        p.signature(s);
        return p.out.toString();
    }

    private void type(Type t) {
        if (++depth > 50) {
            out.append("...");
            depth--;
            return;
        }
        try {
            print(t);
        } finally {
            depth--;
        }
    }

    private void print(Type t) {
        if (t instanceof Type.Basic b) {
            if (runtime) {
                out.append(switch (b.kind) {
                    case UINT8 -> "uint8";
                    case INT32 -> "int32";
                    default -> b.name;
                });
            } else {
                out.append(b.name);
            }
        } else if (t instanceof Type.Named n) {
            named(n);
        } else if (t instanceof Type.TypeParam tp) {
            out.append(tp.obj.name);
        } else if (t instanceof Type.Pointer p) {
            out.append('*');
            type(p.elem);
        } else if (t instanceof Type.Slice s) {
            out.append("[]");
            type(s.elem);
        } else if (t instanceof Type.Array a) {
            out.append('[').append(a.len).append(']');
            type(a.elem);
        } else if (t instanceof Type.MapT m) {
            out.append("map[");
            type(m.key);
            out.append(']');
            type(m.elem);
        } else if (t instanceof Type.Chan c) {
            if (c.dir == Type.RECV_ONLY) out.append("<-");
            out.append("chan");
            if (c.dir == Type.SEND_ONLY) out.append("<-");
            out.append(' ');
            if (c.dir == Type.SEND_RECV && c.elem instanceof Type.Chan inner && inner.dir == Type.RECV_ONLY) {
                out.append('(');
                type(c.elem);
                out.append(')');
            } else {
                type(c.elem);
            }
        } else if (t instanceof Type.Signature s) {
            out.append("func");
            signature(s);
        } else if (t instanceof Type.Tuple tuple) {
            params(tuple, false);
        } else if (t instanceof Type.Struct s) {
            struct(s);
        } else if (t instanceof Type.Interface i) {
            iface(i);
        } else if (t instanceof Type.Union u) {
            terms(u.terms);
        } else {
            out.append("?");
        }
    }

    private void named(Type.Named n) {
        var obj = n.obj;
        var pkg = obj.pkg;
        if (pkg != null && (runtime || pkg != local)) {
            out.append(pkg.name).append('.');
        }
        out.append(obj.name);
        if (!n.typeArgs.isEmpty()) {
            out.append('[');
            for (var i = 0; i < n.typeArgs.size(); i++) {
                if (i > 0) out.append(runtime ? "," : ", ");
                type(n.typeArgs.get(i));
            }
            out.append(']');
        } else if (!runtime && !n.typeParams.isEmpty() && n.orig() == n) {
            out.append('[');
            Type prev = null;
            for (var i = 0; i < n.typeParams.size(); i++) {
                var tp = n.typeParams.get(i);
                if (i > 0) {
                    if (tp.constraint != prev) {
                        out.append(' ');
                        type(java.util.Objects.requireNonNull(prev));
                    }
                    out.append(',');
                }
                prev = tp.constraint;
                out.append(tp.obj.name);
            }
            if (prev != null) {
                out.append(' ');
                type(prev);
            }
            out.append(']');
        }
    }

    private void struct(Type.Struct s) {
        if (seen.containsKey(s)) {
            out.append("struct{...}");
            return;
        }
        seen.put(s, true);
        out.append(runtime ? "struct {" : "struct{");
        for (var i = 0; i < s.fields.size(); i++) {
            var f = s.fields.get(i);
            if (i > 0) out.append(';');
            if (i > 0 || runtime) out.append(' ');
            if (!f.embedded) out.append(f.name).append(' ');
            type(f.type());
            var tag = s.tags.size() > i ? s.tags.get(i) : null;
            if (tag != null) out.append(' ').append(Constant.quote(tag));
        }
        if (runtime && !s.fields.isEmpty()) out.append(' ');
        out.append('}');
        seen.remove(s);
    }

    private void iface(Type.Interface i) {
        if (i == Universe.EMPTY_INTERFACE && !runtime) {
            out.append("any");
            return;
        }
        if (i.implicit && i.methods.isEmpty() && i.embeddeds.size() == 1) {
            type(i.embeddeds.get(0));
            return;
        }
        if (seen.containsKey(i)) {
            out.append("interface{...}");
            return;
        }
        seen.put(i, true);
        out.append(runtime ? "interface {" : "interface{");
        var first = true;
        var methods = runtime && i.allMethods != null ? i.allMethods : i.methods;
        for (var m : methods) {
            if (!first) out.append(';');
            if (!first || runtime) out.append(' ');
            first = false;
            out.append(m.name);
            signature(m.sig());
        }
        if (!runtime || i.allMethods == null) {
            for (var e : i.embeddeds) {
                if (!first) out.append("; ");
                first = false;
                type(e);
            }
        }
        if (runtime && !first) out.append(' ');
        out.append('}');
        seen.remove(i);
    }

    private void terms(List<Type.Term> terms) {
        for (var i = 0; i < terms.size(); i++) {
            if (i > 0) out.append(" | ");
            var term = terms.get(i);
            if (term.tilde()) out.append('~');
            type(term.type());
        }
    }

    private void signature(Type.Signature s) {
        params(s.params, s.variadic);
        var n = s.results.size();
        if (n == 0) return;
        out.append(' ');
        if (n == 1 && (runtime || s.results.vars.get(0).name.isEmpty())) {
            type(s.results.at(0));
            return;
        }
        params(s.results, false);
    }

    private void params(Type.Tuple t, boolean variadic) {
        out.append('(');
        for (var i = 0; i < t.size(); i++) {
            var v = t.vars.get(i);
            if (i > 0) out.append(", ");
            if (!runtime && !v.name.isEmpty()) out.append(v.name).append(' ');
            if (variadic && i == t.size() - 1) {
                out.append("...");
                var vt = v.type();
                if (vt instanceof Type.Slice sl) {
                    type(sl.elem);
                } else {
                    type(vt);
                }
            } else {
                type(v.type());
            }
        }
        out.append(')');
    }
}
