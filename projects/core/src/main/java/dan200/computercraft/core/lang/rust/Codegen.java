// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.rust.Ast.*;
import dan200.computercraft.core.lang.rust.Checker.CalleeKind;
import dan200.computercraft.core.lang.rust.Types.*;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Codegen {
    final Checker ck;
    final Solver solver;
    final Diagnostics diag;
    private final String chunkName;
    final Intrinsics intrinsics;
    private final Map<String, Inst> instances = new LinkedHashMap<>();
    private final ArrayDeque<Inst> work = new ArrayDeque<>();
    private final List<String> constInits = new ArrayList<>();
    private final Map<String, String> constNames = new HashMap<>();
    private final Map<String, String> helpers = new LinkedHashMap<>();
    private int counter;

    record Inst(FnDef fn, List<Ty> args, String name, LuaWriter writer) {
    }

    Codegen(Checker ck, Diagnostics diag, String chunkName) {
        this.ck = ck;
        this.solver = new Solver(ck);
        this.diag = diag;
        this.chunkName = chunkName;
        this.intrinsics = new Intrinsics(this);
    }

    String generate(FnDef main) {
        var mainName = instance(main, List.of());
        for (var inst = work.poll(); inst != null; inst = work.poll()) new FnGen(this, inst).emit();
        var out = new StringBuilder();
        var lineMap = new ArrayList<Integer>();
        out.append("local rt = require \"cc.internal.rust.rt\" local F, C, H, Y = {}, {}, {}, 0 local fmod, floor = math.fmod, math.floor ");
        out.append("setmetatable(C, { __index = function(t, k) local f = rawget(t, '_init_' .. k) if f then rawset(t, '_init_' .. k, nil) local v = f() rawset(t, k, v) return v end end })\n");
        lineMap.add(0);
        for (var helper : helpers.entrySet()) {
            if (!helper.getKey().startsWith("vt:")) appendUnmapped(out, lineMap, helper.getValue());
        }
        for (var inst : instances.values()) {
            inst.writer().appendTo(out, lineMap, 0);
        }
        for (var helper : helpers.entrySet()) {
            if (helper.getKey().startsWith("vt:")) appendUnmapped(out, lineMap, helper.getValue());
        }
        for (var init : constInits) appendUnmapped(out, lineMap, init);
        var map = new StringBuilder();
        for (var i = 0; i < lineMap.size(); i++) {
            if (i > 0) map.append(',');
            map.append(lineMap.get(i));
        }
        var file = chunkName.startsWith("@") || chunkName.startsWith("=") ? chunkName.substring(1) : chunkName;
        var slash = Math.max(file.lastIndexOf('/'), file.lastIndexOf('\\'));
        if (slash >= 0) file = file.substring(slash + 1);
        out.append("return rt.run(F.").append(mainName).append(", \"").append(map).append("\", ")
            .append(Intrinsics.luaString(file)).append(", ...)\n");
        return out.toString();
    }

    private static void appendUnmapped(StringBuilder out, List<Integer> lineMap, String code) {
        out.append(code).append('\n');
        lineMap.add(0);
        for (var i = 0; i < code.length(); i++) {
            if (code.charAt(i) == '\n') lineMap.add(0);
        }
    }

    String instance(FnDef fn, List<Ty> args) {
        var key = System.identityHashCode(fn) + ":" + fn.name + "<" + typeKey(args) + ">";
        var existing = instances.get(key);
        if (existing != null) return existing.name();
        var name = sanitize(fn.name) + "_" + (++counter);
        var inst = new Inst(fn, args, name, new LuaWriter());
        instances.put(key, inst);
        work.add(inst);
        return name;
    }

    String helper(String key, java.util.function.Function<String, String> make) {
        var existing = helperNames.get(key);
        if (existing != null) return "H." + existing;
        var name = "h" + (++counter);
        helperNames.put(key, name);
        helpers.put(key, "");
        helpers.put(key, make.apply(name));
        return "H." + name;
    }

    private final Map<String, String> helperNames = new HashMap<>();

    String constant(ConstDef c, List<Ty> typeArgs) {
        var key = System.identityHashCode(c) + ":" + c.name + "<" + typeKey(typeArgs) + ">";
        var existing = constNames.get(key);
        if (existing != null) return "C." + existing;
        var name = sanitize(c.name) + "_" + (++counter);
        constNames.put(key, name);
        var body = ck.ensureConstBody(c);
        var value = c.value;
        if (value == null) {
            constInits.add("C." + name + " = nil");
            return "C." + name;
        }
        var getter = new FnDef(c.name, FnKind.FREE, null, c.module, c.std);
        var params = c.impl != null ? c.impl.generics : List.<TypeParam>of();
        var w = new LuaWriter();
        var gen = new FnGen(this, new Inst(getter, typeArgs, name, w));
        var expr = gen.constExpr(value, body, Infer.mapOf(params, typeArgs));
        var code = new StringBuilder();
        var dummy = new ArrayList<Integer>();
        w.appendTo(code, dummy, 1);
        constInits.add("C._init_" + name + " = function()\n" + code + "  return " + expr + "\nend");
        return "C." + name;
    }

    static String typeKey(List<Ty> types) {
        var out = new StringBuilder();
        for (var i = 0; i < types.size(); i++) {
            if (i > 0) out.append(',');
            out.append(Infer.display(types.get(i)));
            appendIdentity(out, types.get(i));
        }
        return out.toString();
    }

    private static void appendIdentity(StringBuilder out, Ty t) {
        if (t instanceof AdtTy at) out.append('#').append(System.identityHashCode(at.def()));
        if (t instanceof ClosureTy ct) out.append('#').append(ct.def().id);
        if (t instanceof FnDefTy fd) out.append('#').append(System.identityHashCode(fd.def()));
        for (var child : Infer.children(t)) appendIdentity(out, child);
    }

    static String sanitize(String name) {
        var out = new StringBuilder();
        for (var i = 0; i < name.length(); i++) {
            var c = name.charAt(i);
            if (c < 128 && (Character.isLetterOrDigit(c) || c == '_')) {
                out.append(c);
            } else {
                out.append("_x").append(Integer.toHexString(c));
            }
        }
        return out.toString();
    }

    Ty mono(Ty t, Map<TypeParam, Ty> subst) {
        var s = Infer.subst(t, subst);
        return solver.normalizeConcrete(s);
    }

    boolean isTable(Ty t) {
        if (t instanceof TupleTy tt) return !tt.elems().isEmpty();
        if (t instanceof ArrayTy || t instanceof SliceTy) return true;
        if (t instanceof DynTy) return true;
        if (t instanceof AdtTy at) {
            var def = at.def();
            return switch (def.repr) {
                case PLAIN -> !def.isCLike() && !(def.variants.isEmpty());
                case VEC, HASHMAP, HASHSET, BTREEMAP, BTREESET, VECDEQUE, BINARYHEAP, REFCELL, CELL, FORMATTER -> true;
                case BOX -> !at.args().isEmpty() && isTable(at.args().get(0));
                default -> false;
            };
        }
        return false;
    }

    boolean canBeNil(Ty t) {
        if (t instanceof RefTy rt) return !rt.mut() && canBeNil(rt.inner());
        if (t instanceof TupleTy tt) return tt.elems().isEmpty();
        if (t instanceof Prim p) return p.kind() == PrimKind.NEVER;
        if (t instanceof AdtTy at) {
            if (at.def().repr == Repr.OPTION) return true;
            if (at.def().repr == Repr.BOX && !at.args().isEmpty()) return canBeNil(at.args().get(0));
        }
        return t instanceof ErrorTy || t instanceof ParamTy;
    }

    boolean isOption(Ty t) {
        return t instanceof AdtTy at && at.def().repr == Repr.OPTION;
    }

    boolean optionBoxed(Ty payload) {
        return canBeNil(payload);
    }

    boolean takesSlice(FnDef fn) {
        if (fn.params.isEmpty() || fn.selfKind == null) return false;
        var self = fn.params.get(0);
        return self instanceof RefTy rt && rt.inner() instanceof SliceTy || self instanceof SliceTy;
    }

    String methodRef(Checker.Callee resolved, Ty self) {
        var name = "F." + instance(resolved.fn(), resolved.typeArgs());
        var base = self;
        while (base instanceof RefTy rt) base = rt.inner();
        if (base instanceof ArrayTy && takesSlice(resolved.fn())) {
            return helper("arrayview:" + name, h -> "H." + h + " = function(a, ...) return " + name + "(rt.view(a), ...) end");
        }
        return name;
    }

    private final Map<String, Boolean> needsDropMemo = new HashMap<>();
    private final Set<String> needsDropBusy = new java.util.HashSet<>();
    private boolean needsDropCycle;

    boolean needsDrop(Ty t) {
        var key = typeKey(List.of(t));
        var memo = needsDropMemo.get(key);
        if (memo != null) return memo;
        if (!needsDropBusy.add(key)) {
            needsDropCycle = true;
            return false;
        }
        var outerCycle = needsDropCycle;
        needsDropCycle = false;
        var result = computeNeedsDrop(t);
        needsDropBusy.remove(key);
        if (result || !needsDropCycle) needsDropMemo.put(key, result);
        needsDropCycle = outerCycle || needsDropCycle;
        return result;
    }

    private boolean computeNeedsDrop(Ty t) {
        if (t instanceof TupleTy tt) {
            for (var e : tt.elems()) {
                if (needsDrop(e)) return true;
            }
            return false;
        }
        if (t instanceof ArrayTy at) return needsDrop(at.elem());
        if (!(t instanceof AdtTy adt)) return false;
        if (userDrop(t) != null) return true;
        var def = adt.def();
        var args = adt.args();
        return switch (def.repr) {
            case RC, WEAK -> true;
            case BOX, OPTION, VEC, VECDEQUE, BINARYHEAP, REFCELL, CELL, HASHSET, BTREESET -> !args.isEmpty() && needsDrop(args.get(0));
            case HASHMAP, BTREEMAP -> args.size() == 2 && (needsDrop(args.get(0)) || needsDrop(args.get(1)));
            case PLAIN -> {
                if (def.isCLike()) yield false;
                var map = Infer.mapOf(def.generics, args);
                for (var variant : def.variants) {
                    for (var f : variant.fields) {
                        if (needsDrop(mono(Infer.subst(f.type, map), Map.of()))) yield true;
                    }
                }
                yield false;
            }
            default -> false;
        };
    }

    Checker.@Nullable Callee userDrop(Ty t) {
        var trait = ck.langTraitOrNull("drop");
        if (trait == null) return null;
        var method = trait.methods.get("drop");
        if (method == null) return null;
        var resolved = solver.resolveTraitMethod(method, List.of(t));
        if (resolved == null || resolved.kind() == CalleeKind.DYN || resolved.fn().std || resolved.fn().ast == null) return null;
        return resolved;
    }

    String dropFn(Ty t) {
        return helper("drop:" + typeKey(List.of(t)), name -> {
            var out = new StringBuilder("H." + name + " = function(v)\n  if v == nil then return end\n");
            var own = userDrop(t);
            if (own != null) out.append("  ").append(methodRef(own, t)).append("(").append(isTable(t) ? "v" : "{{v}, 1}").append(")\n");
            if (t instanceof TupleTy tt) {
                for (var i = 0; i < tt.elems().size(); i++) dropPart(out, tt.elems().get(i), "v[" + (i + 1) + "]");
            } else if (t instanceof ArrayTy at && needsDrop(at.elem())) {
                out.append("  for i = 1, v.n do ").append(dropFn(at.elem())).append("(v[i]) end\n");
            } else if (t instanceof AdtTy adt) {
                var args = adt.args();
                var def = adt.def();
                switch (def.repr) {
                    case RC -> {
                        out.append("  if v[2] then\n    v[2] = v[2] - 1\n");
                        if (!args.isEmpty() && needsDrop(args.get(0))) out.append("    if v[2] <= 0 then ").append(dropFn(args.get(0))).append("(v[1]) end\n");
                        out.append("  end\n");
                    }
                    case WEAK -> out.append("  if v[1] and v[1][3] then v[1][3] = v[1][3] - 1 end\n");
                    case BOX -> dropPart(out, args.get(0), "v");
                    case OPTION -> dropPart(out, args.get(0), optionBoxed(args.get(0)) ? "v[1]" : "v");
                    case VEC, BINARYHEAP -> {
                        if (needsDrop(args.get(0))) out.append("  for i = 1, v.n do ").append(dropFn(args.get(0))).append("(v[i]) end\n");
                    }
                    case VECDEQUE -> {
                        if (needsDrop(args.get(0))) out.append("  for i = v.h, v.h + v.n - 1 do ").append(dropFn(args.get(0))).append("(v[i]) end\n");
                    }
                    case REFCELL, CELL -> dropPart(out, args.get(0), "v[1]");
                    case HASHMAP, BTREEMAP, HASHSET, BTREESET -> {
                        var key = args.get(0);
                        var value = args.size() > 1 ? args.get(1) : Types.UNIT;
                        var dropKey = needsDrop(key);
                        var dropValue = needsDrop(value);
                        if (dropKey || dropValue) {
                            out.append("  local list = v.list\n  for i = 1, #list do\n    local e = list[i]\n    if not e.dead then\n");
                            if (dropKey) out.append("      ").append(dropFn(key)).append("(e[1])\n");
                            if (dropValue) out.append("      ").append(dropFn(value)).append("(e[2])\n");
                            out.append("    end\n  end\n");
                        }
                    }
                    case PLAIN -> {
                        var map = Infer.mapOf(def.generics, args);
                        for (var variant : def.variants) {
                            var parts = new StringBuilder();
                            for (var i = 0; i < variant.fields.size(); i++) {
                                var f = variant.fields.get(i);
                                var ft = mono(Infer.subst(f.type, map), Map.of());
                                var access = variant.kind == StructKind.NAMED ? "v[" + Intrinsics.luaString(f.name) + "]" : "v[" + (i + 1) + "]";
                                dropPart(parts, ft, access);
                            }
                            if (parts.isEmpty()) continue;
                            if (def.isEnum()) {
                                out.append("  if v.tag == ").append(variant.index).append(" then\n").append(parts).append("  end\n");
                            } else {
                                out.append(parts);
                            }
                        }
                    }
                    default -> {
                    }
                }
            }
            return out.append("end").toString();
        });
    }

    private void dropPart(StringBuilder out, Ty t, String value) {
        if (needsDrop(t)) out.append("  ").append(dropFn(t)).append("(").append(value).append(")\n");
    }

    boolean isCopyTable(Ty t) {
        return isTable(t) && ck.isCopy(t);
    }

    String copyOf(Ty t, String v) {
        return copyFn(t) + "(" + v + ")";
    }

    String copyFn(Ty t) {
        var nested = new ArrayList<String>();
        if (t instanceof TupleTy tt) {
            for (var i = 0; i < tt.elems().size(); i++) {
                if (isTable(tt.elems().get(i))) nested.add("[" + (i + 1) + "]|" + i);
            }
            if (nested.isEmpty()) return "rt.copy";
            return helper("copy:" + typeKey(List.of(t)), name -> {
                var out = new StringBuilder("H." + name + " = function(v) return {");
                for (var i = 0; i < tt.elems().size(); i++) {
                    if (i > 0) out.append(", ");
                    var e = tt.elems().get(i);
                    out.append(isTable(e) ? copyFn(e) + "(v[" + (i + 1) + "])" : "v[" + (i + 1) + "]");
                }
                return out.append("} end").toString();
            });
        }
        if (t instanceof ArrayTy at) {
            if (!isTable(at.elem())) return "rt.copy";
            var inner = copyFn(at.elem());
            return helper("copy:" + typeKey(List.of(t)), name -> "H." + name + " = function(v) local r = {n = v.n} for i = 1, v.n do r[i] = " + inner + "(v[i]) end return r end");
        }
        if (t instanceof AdtTy adt && adt.def().repr == Repr.PLAIN && !adt.def().isCLike()) {
            var def = adt.def();
            var any = false;
            for (var variant : def.variants) {
                for (var f : variant.fields) {
                    if (isTable(mono(Infer.subst(f.type, Infer.mapOf(def.generics, adt.args())), Map.of()))) any = true;
                }
            }
            if (!any) return "rt.copy";
            return helper("copy:" + typeKey(List.of(t)), name -> {
                var out = new StringBuilder("H." + name + " = function(v) local r = {}\n");
                if (def.isEnum()) out.append("  r.tag = v.tag\n");
                for (var variant : def.variants) {
                    if (def.isEnum()) out.append("  if v.tag == ").append(variant.index).append(" then\n");
                    for (var i = 0; i < variant.fields.size(); i++) {
                        var f = variant.fields.get(i);
                        var ft = mono(Infer.subst(f.type, Infer.mapOf(def.generics, adt.args())), Map.of());
                        var key = variant.kind == StructKind.NAMED ? "[" + Intrinsics.luaString(f.name) + "]" : "[" + (i + 1) + "]";
                        out.append("    r").append(key).append(" = ").append(isTable(ft) ? copyFn(ft) + "(v" + key + ")" : "v" + key).append("\n");
                    }
                    if (def.isEnum()) out.append("  end\n");
                }
                return out.append("  return r\nend").toString();
            });
        }
        return "rt.copy";
    }
}
