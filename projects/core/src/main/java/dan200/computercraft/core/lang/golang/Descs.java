// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.golang.Type.Basic;
import dan200.computercraft.core.lang.golang.Type.Named;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class Descs {
    private final Gen gen;
    private final Map<String, Integer> ids = new HashMap<>();
    private final List<Type> types = new ArrayList<>();
    private int emittedUpTo;
    private final IdentityHashMap<Type, String> cache = new IdentityHashMap<>();

    Descs(Gen gen) {
        this.gen = gen;
    }

    static String key(Type t) {
        var sb = new StringBuilder();
        key(t, sb, 0);
        return sb.toString();
    }

    private static void key(Type t, StringBuilder sb, int depth) {
        if (depth > 30) {
            sb.append('?');
            return;
        }
        if (t instanceof Basic b) {
            sb.append(b.kind.name());
        } else if (t instanceof Named n) {
            sb.append('N').append(System.identityHashCode(n.orig().obj)).append(n.obj.name);
            if (!n.typeArgs.isEmpty()) {
                sb.append('[');
                for (var a : n.typeArgs) {
                    key(a, sb, depth + 1);
                    sb.append(',');
                }
                sb.append(']');
            }
        } else if (t instanceof Type.Pointer p) {
            sb.append('*');
            key(p.elem, sb, depth + 1);
        } else if (t instanceof Type.Slice s) {
            sb.append("[]");
            key(s.elem, sb, depth + 1);
        } else if (t instanceof Type.Array a) {
            sb.append('[').append(a.len).append(']');
            key(a.elem, sb, depth + 1);
        } else if (t instanceof Type.MapT m) {
            sb.append("map[");
            key(m.key, sb, depth + 1);
            sb.append(']');
            key(m.elem, sb, depth + 1);
        } else if (t instanceof Type.Chan c) {
            sb.append("chan").append(c.dir).append(' ');
            key(c.elem, sb, depth + 1);
        } else if (t instanceof Type.Signature s) {
            sb.append("func(");
            for (var v : s.params.vars) {
                key(v.type(), sb, depth + 1);
                sb.append(',');
            }
            sb.append(s.variadic ? "...)" : ")");
            for (var v : s.results.vars) {
                key(v.type(), sb, depth + 1);
                sb.append(',');
            }
        } else if (t instanceof Type.Struct s) {
            sb.append("struct{");
            for (var i = 0; i < s.fields.size(); i++) {
                var f = s.fields.get(i);
                sb.append(f.embedded ? "~" : "").append(f.name).append(' ');
                key(f.type(), sb, depth + 1);
                var tag = s.tags.size() > i ? s.tags.get(i) : null;
                if (tag != null) sb.append('`').append(tag).append('`');
                sb.append(';');
            }
            sb.append('}');
        } else if (t instanceof Type.Interface i) {
            sb.append("iface{");
            var set = Predicates.typeSet(i);
            for (var m : set.methods) {
                sb.append(m.name);
                key(m.type(), sb, depth + 1);
                sb.append(';');
            }
            sb.append('}');
        } else if (t instanceof Type.TypeParam tp) {
            sb.append("P").append(tp.id);
        } else {
            sb.append('?').append(System.identityHashCode(t));
        }
    }

    String ref(Type t) {
        var cached = cache.get(t);
        if (cached != null) return cached;
        var builtin = builtin(t);
        if (builtin != null) {
            var r = gen.rt("T") + "." + builtin;
            cache.put(t, r);
            return r;
        }
        var k = key(t);
        var id = ids.get(k);
        if (id == null) {
            id = types.size() + 1;
            ids.put(k, id);
            types.add(t);
        }
        var r = "_T[" + id + "]";
        cache.put(t, r);
        return r;
    }

    private static @Nullable String builtin(Type t) {
        if (t instanceof Basic b) {
            return switch (b.kind) {
                case BOOL, UNTYPED_BOOL -> "bool";
                case INT, UNTYPED_INT -> "int";
                case INT8 -> "int8";
                case INT16 -> "int16";
                case INT32, UNTYPED_RUNE -> "int32";
                case INT64 -> "int64";
                case UINT -> "uint";
                case UINT8 -> "uint8";
                case UINT16 -> "uint16";
                case UINT32 -> "uint32";
                case UINT64 -> "uint64";
                case UINTPTR -> "uintptr";
                case FLOAT32 -> "float32";
                case FLOAT64, UNTYPED_FLOAT -> "float64";
                case COMPLEX64 -> "complex64";
                case COMPLEX128, UNTYPED_COMPLEX -> "complex128";
                case STRING, UNTYPED_STRING -> "string";
                default -> null;
            };
        }
        if (t instanceof Type.Interface i && Predicates.typeSet(i).isAll()) return "iface";
        if (t instanceof Type.Slice s) {
            if (s.elem instanceof Type.Interface i && Predicates.typeSet(i).isAll()) return "anyslice";
            if (s.elem == Universe.STRING) return "strslice";
            if (s.elem instanceof Basic b && b.kind == Type.Kind.UINT8) return "bytes";
            if (s.elem instanceof Basic b && b.kind == Type.Kind.INT) return "intslice";
            if (s.elem instanceof Basic b && b.kind == Type.Kind.FLOAT64) return "f64slice";
        }
        if (t instanceof Type.MapT m && m.key == Universe.STRING && m.elem instanceof Type.Interface i && Predicates.typeSet(i).isAll()) {
            return "anymap";
        }
        return null;
    }

    static String kind(Type t) {
        var u = t.under();
        if (u instanceof Basic b) {
            return switch (b.kind) {
                case BOOL, UNTYPED_BOOL -> "bool";
                case INT, UNTYPED_INT -> "int";
                case INT8 -> "int8";
                case INT16 -> "int16";
                case INT32, UNTYPED_RUNE -> "int32";
                case INT64 -> "int64";
                case UINT -> "uint";
                case UINT8 -> "uint8";
                case UINT16 -> "uint16";
                case UINT32 -> "uint32";
                case UINT64 -> "uint64";
                case UINTPTR -> "uintptr";
                case FLOAT32 -> "float32";
                case FLOAT64, UNTYPED_FLOAT -> "float64";
                case COMPLEX64 -> "complex64";
                case COMPLEX128, UNTYPED_COMPLEX -> "complex128";
                case STRING, UNTYPED_STRING -> "string";
                case UNSAFE_POINTER -> "unsafeptr";
                default -> "invalid";
            };
        }
        if (u instanceof Type.Pointer) return "ptr";
        if (u instanceof Type.Slice) return "slice";
        if (u instanceof Type.Array) return "array";
        if (u instanceof Type.MapT) return "map";
        if (u instanceof Type.Chan) return "chan";
        if (u instanceof Type.Signature) return "func";
        if (u instanceof Type.Struct) return "struct";
        if (u instanceof Type.Interface) return "iface";
        return "invalid";
    }

    static long size(Type t) {
        return size(t, 0);
    }

    private static long size(Type t, int depth) {
        if (depth > 30) return 8;
        var u = t.under();
        if (u instanceof Basic b) {
            return switch (b.kind) {
                case BOOL, INT8, UINT8 -> 1;
                case INT16, UINT16 -> 2;
                case INT32, UINT32, FLOAT32, UNTYPED_RUNE -> 4;
                case STRING, COMPLEX128, UNTYPED_STRING -> 16;
                default -> 8;
            };
        }
        if (u instanceof Type.Slice) return 24;
        if (u instanceof Type.Interface) return 16;
        if (u instanceof Type.Array a) return a.len * size(a.elem, depth + 1);
        if (u instanceof Type.Struct s) {
            long off = 0;
            long maxAlign = 1;
            for (var f : s.fields) {
                var fs = size(f.type(), depth + 1);
                var al = align(f.type(), depth + 1);
                maxAlign = Math.max(maxAlign, al);
                off = (off + al - 1) / al * al + fs;
            }
            if (!s.fields.isEmpty() && size(s.fields.get(s.fields.size() - 1).type(), depth + 1) == 0 && off > 0) off++;
            return (off + maxAlign - 1) / maxAlign * maxAlign;
        }
        return 8;
    }

    private static long align(Type t, int depth) {
        if (depth > 30) return 8;
        var u = t.under();
        if (u instanceof Basic b) {
            return switch (b.kind) {
                case BOOL, INT8, UINT8 -> 1;
                case INT16, UINT16 -> 2;
                case INT32, UINT32, FLOAT32, UNTYPED_RUNE -> 4;
                default -> 8;
            };
        }
        if (u instanceof Type.Array a) return align(a.elem, depth + 1);
        if (u instanceof Type.Struct s) {
            long m = 1;
            for (var f : s.fields) m = Math.max(m, align(f.type(), depth + 1));
            return m;
        }
        return 8;
    }

    void emitAll(StringBuilder sb) {
        var fills = new StringBuilder();
        var filled = emittedUpTo;
        var created = emittedUpTo;
        while (created < types.size()) {
            var end = types.size();
            for (var i = created; i < end; i++) {
                var t = types.get(i);
                sb.append("_T[").append(i + 1).append("] = {k = \"").append(kind(t)).append("\", n = ")
                    .append(Gen.luaString(TypeString.runtime(t))).append("};\n");
            }
            created = end;
            for (; filled < created; filled++) fill(fills, filled + 1, types.get(filled));
        }
        sb.append(fills);
        emittedUpTo = created;
    }

    private void fill(StringBuilder sb, int id, Type t) {
        var d = "_T[" + id + "]";
        var u = t.under();
        if (t instanceof Named n) {
            sb.append(d).append(".named = true; ").append(d).append(".pkg = ").append(Gen.luaString(n.obj.pkg == null ? "" : n.obj.pkg.name)).append(";\n");
        }
        sb.append(d).append(".size = ").append(size(t)).append("; ");
        sb.append(d).append(".cmp = ").append(Predicates.comparable(t)).append("; ");
        if (u instanceof Type.Pointer p) {
            sb.append(d).append(".e = ").append(ref(p.elem)).append("; ");
        } else if (u instanceof Type.Slice s) {
            sb.append(d).append(".e = ").append(ref(s.elem)).append("; ");
            sb.append(d).append(".z = ").append(gen.rt("NILS")).append("; ");
        } else if (u instanceof Type.Array a) {
            sb.append(d).append(".e = ").append(ref(a.elem)).append("; ").append(d).append(".len = ").append(a.len).append("; ");
        } else if (u instanceof Type.MapT m) {
            sb.append(d).append(".key = ").append(ref(m.key)).append("; ").append(d).append(".e = ").append(ref(m.elem)).append("; ");
            sb.append(d).append(".z = ").append(gen.rt("NILM")).append("; ");
            sb.append(d).append(".kk = ").append(Gen.luaString(FuncGen.keyKind(m.key))).append("; ");
        } else if (u instanceof Type.Chan c) {
            sb.append(d).append(".e = ").append(ref(c.elem)).append("; ").append(d).append(".dir = ").append(c.dir).append("; ");
        } else if (u instanceof Type.Signature s) {
            sb.append(d).append(".variadic = ").append(s.variadic).append("; ");
        } else if (u instanceof Type.Struct s) {
            sb.append(d).append(".f = {");
            for (var i = 0; i < s.fields.size(); i++) {
                var f = s.fields.get(i);
                if (i > 0) sb.append(", ");
                sb.append("{n = ").append(Gen.luaString(f.name)).append(", t = ").append(ref(f.type()));
                if (f.exported()) sb.append(", x = true");
                if (f.embedded) sb.append(", em = true");
                var tag = s.tags.size() > i ? s.tags.get(i) : null;
                if (tag != null) sb.append(", tag = ").append(Gen.luaString(tag));
                sb.append('}');
            }
            sb.append("}; ");
        } else if (u instanceof Type.Interface i && !(t instanceof Type.TypeParam)) {
            sb.append(d).append(".im = {");
            var first = true;
            for (var m : Predicates.typeSet(i).methods) {
                if (!first) sb.append(", ");
                first = false;
                sb.append('{').append(Gen.luaString(m.name)).append(", ").append(Gen.luaString(sigKey(m.sig()))).append('}');
            }
            sb.append("}; ");
            if (i.isEmpty() || Predicates.typeSet(i).methods.isEmpty()) sb.append(d).append(".empty = true; ");
        }
        if (Gen.isAggregate(t)) {
            sb.append(d).append(".zero = function() return ").append(FuncGen.zeroValue(gen, t, null)).append(" end; ");
            sb.append(d).append(".cp = function(v) return ").append(FuncGen.copyBody(gen, t, "v")).append(" end; ");
            sb.append(d).append(".eq = ").append(FuncGen.eqFunc(gen, t)).append("; ");
            sb.append(d).append(".cpin = ").append(FuncGen.cpinFunc(gen, t)).append("; ");
        } else {
            var z = FuncGen.zeroValue(gen, t, null);
            if (!z.equals("nil")) sb.append(d).append(".z = ").append(z).append("; ");
        }
        sb.append('\n');
        methods(sb, d, t);
    }

    static String sigKey(Type.Signature s) {
        var sb = new StringBuilder("(");
        for (var v : s.params.vars) {
            sb.append(key(v.type())).append(',');
        }
        sb.append(s.variadic ? "...)" : ")");
        for (var v : s.results.vars) sb.append(key(v.type())).append(',');
        return sb.toString();
    }

    @SuppressWarnings("ArrayRecordComponent")
    record MethodEntry(Obj.Func func, int[] path, boolean[] ptrs, Type recvType) {
    }

    static Map<String, MethodEntry> methodSet(Type t) {
        var result = new java.util.LinkedHashMap<String, MethodEntry>();
        var isPtr = false;
        var base = t;
        if (t instanceof Type.Pointer p) {
            base = p.elem;
            isPtr = true;
        }
        if (base.under() instanceof Type.Interface && !(base instanceof Type.TypeParam)) return result;
        @SuppressWarnings("ArrayRecordComponent")
        record Entry(Type type, int[] path, boolean[] ptrs, boolean ptr) {
        }
        var current = new ArrayList<Entry>();
        current.add(new Entry(base, new int[0], new boolean[0], isPtr));
        var seen = new IdentityHashMap<Type, Boolean>();
        var blocked = new java.util.HashSet<String>();
        for (var depth = 0; depth < 10 && !current.isEmpty(); depth++) {
            var level = new HashMap<String, MethodEntry>();
            var counts = new HashMap<String, Integer>();
            var next = new ArrayList<Entry>();
            for (var e : current) {
                var et = e.type;
                if (et instanceof Named n) {
                    if (seen.containsKey(n)) continue;
                    seen.put(n, true);
                    n.expand();
                    for (var m : n.methods) {
                        if (m.type == null) continue;
                        var needsPtr = Predicates.ptrRecv(m);
                        if (needsPtr && !e.ptr) continue;
                        counts.merge(m.name, 1, Integer::sum);
                        level.put(m.name, new MethodEntry(m, e.path, e.ptrs, et));
                    }
                }
                var u = et.under();
                if (depth > 0 && u instanceof Type.Interface iface && !(et instanceof Type.TypeParam)) {
                    for (var m : Predicates.typeSet(iface).methods) {
                        counts.merge(m.name, 1, Integer::sum);
                        level.put(m.name, new MethodEntry(m, e.path, e.ptrs, et));
                    }
                    continue;
                }
                if (u instanceof Type.Struct s) {
                    for (var i = 0; i < s.fields.size(); i++) {
                        var f = s.fields.get(i);
                        counts.merge(f.name, 1, Integer::sum);
                        if (!f.embedded) continue;
                        var ft = f.type();
                        var fptr = false;
                        if (ft instanceof Type.Pointer p) {
                            ft = p.elem;
                            fptr = true;
                        }
                        var path = java.util.Arrays.copyOf(e.path, e.path.length + 1);
                        path[e.path.length] = i;
                        var ptrs = java.util.Arrays.copyOf(e.ptrs, e.ptrs.length + 1);
                        ptrs[e.ptrs.length] = fptr;
                        next.add(new Entry(ft, path, ptrs, e.ptr || fptr));
                    }
                }
            }
            for (var entry : level.entrySet()) {
                var name = entry.getKey();
                if (result.containsKey(name) || blocked.contains(name)) continue;
                if (counts.getOrDefault(name, 0) > 1) {
                    blocked.add(name);
                    continue;
                }
                result.put(name, entry.getValue());
            }
            for (var name : counts.keySet()) {
                if (!result.containsKey(name)) blocked.add(name);
            }
            current = next;
        }
        return result;
    }

    private void methods(StringBuilder sb, String d, Type t) {
        var set = methodSet(t);
        if (set.isEmpty()) return;
        sb.append(d).append(".m = {");
        var first = true;
        var sigs = new StringBuilder();
        for (var entry : set.entrySet()) {
            var name = entry.getKey();
            var me = entry.getValue();
            if (!first) {
                sb.append(", ");
                sigs.append(", ");
            }
            first = false;
            sb.append('[').append(Gen.luaString(name)).append("] = ").append(methodFunc(t, me));
            sigs.append('[').append(Gen.luaString(name)).append("] = ").append(Gen.luaString(sigKey(methodSig(me))));
        }
        sb.append("}; ").append(d).append(".sig = {").append(sigs).append("};\n");
        if (set.containsKey("String")) {
            var me = set.get("String");
            var s = methodSig(me);
            if (s.params.size() == 0 && s.results.size() == 1 && Gen.isBasic(s.results.at(0), Type.Kind.STRING) && s.results.at(0) instanceof Basic) {
                sb.append(d).append(".str = true; ");
            }
        }
        if (set.containsKey("Error")) {
            var me = set.get("Error");
            var s = methodSig(me);
            if (s.params.size() == 0 && s.results.size() == 1 && s.results.at(0) == Universe.STRING) {
                sb.append(d).append(".err = true; ");
            }
        }
        if (set.containsKey("GoString")) sb.append(d).append(".gostr = true; ");
        if (set.containsKey("Format")) {
            var s = methodSig(set.get("Format"));
            if (s.params.size() == 2 && s.results.size() == 0 && s.params.at(0) instanceof Named n && n.obj.name.equals("State")
                && Gen.isBasic(s.params.at(1), Type.Kind.INT32)) {
                sb.append(d).append(".fmt = true; ");
            }
        }
        if (set.containsKey("MarshalJSON")) sb.append(d).append(".mj = true; ");
        if (set.containsKey("UnmarshalJSON")) sb.append(d).append(".uj = true; ");
        sb.append('\n');
    }

    private Type.Signature methodSig(MethodEntry me) {
        return me.func.sig();
    }

    private String methodFunc(Type t, MethodEntry me) {
        var f = me.func;
        var recvBase = t instanceof Type.Pointer p ? p.elem : t;
        String direct;
        if (f.interfaceMethod) {
            direct = null;
        } else {
            direct = methodRef(f, me.recvType);
        }
        var nonAggregate = !Gen.isAggregate(recvBase);
        if (me.path.length == 0) {
            if (direct == null) return "nil";
            if (t instanceof Type.Pointer && nonAggregate && !Predicates.ptrRecv(f)) {
                return "function(p, ...) return " + direct + "(p[1], ...) end";
            }
            return direct;
        }
        var sb = new StringBuilder("function(r, ...) local x = r");
        if (t instanceof Type.Pointer && nonAggregate) sb.append("[1]");
        sb.append("; ");
        var cur = recvBase;
        for (var i = 0; i < me.path.length; i++) {
            var idx = me.path[i];
            if (cur.under() instanceof Type.Struct st) {
                sb.append("x = x[").append(idx + 1).append("]; ");
                cur = st.fields.get(idx).type();
                if (cur instanceof Type.Pointer p) cur = p.elem;
            }
        }
        if (f.interfaceMethod) {
            sb.append("return x.d.m.").append(f.name).append("(x.v, ...) end");
            return sb.toString();
        }
        var embeddedPtr = me.ptrs.length > 0 && me.ptrs[me.ptrs.length - 1];
        if (Predicates.ptrRecv(f) && !Gen.isAggregate(cur) && !embeddedPtr) {
            sb.append("return ").append(direct).append("(").append(gen.rt("fieldref")).append("(r, ").append(pathList(me.path)).append("), ...) end");
            return sb.toString();
        }
        if (!Predicates.ptrRecv(f) && !Gen.isAggregate(cur) && embeddedPtr) {
            sb.append("return ").append(direct).append("(x[1], ...) end");
            return sb.toString();
        }
        sb.append("return ").append(direct).append("(x, ...) end");
        return sb.toString();
    }

    private static String pathList(int[] path) {
        var sb = new StringBuilder("{");
        for (var i = 0; i < path.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(path[i] + 1);
        }
        return sb.append('}').toString();
    }

    @Nullable String methodRef(Obj.Func f, Type recvType) {
        var named = recvType instanceof Named n ? n : null;
        if (named != null && !named.typeArgs.isEmpty()) return gen.instance(f.orig(), named.typeArgs);
        return gen.ref(f.orig());
    }
}
