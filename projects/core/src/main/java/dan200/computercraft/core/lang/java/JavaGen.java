// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Ast.Expr;
import dan200.computercraft.core.lang.managed.Ast.Stmt;
import dan200.computercraft.core.lang.managed.LuaOut;
import dan200.computercraft.core.lang.managed.Names;
import dan200.computercraft.core.lang.managed.Sym;
import dan200.computercraft.core.lang.managed.Sym.ClassSym;
import dan200.computercraft.core.lang.managed.Sym.FieldSym;
import dan200.computercraft.core.lang.managed.Sym.LocalSym;
import dan200.computercraft.core.lang.managed.Sym.MethodSym;
import dan200.computercraft.core.lang.managed.Type;
import dan200.computercraft.core.lang.managed.Types;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

final class JavaGen {
    private final JavaAttr a;
    private final JavaExprs ex;
    private final Types types;
    private final LuaOut out = new LuaOut();
    private final Map<Integer, List<String>> fnames = new TreeMap<>();
    private final String fileName;

    private Ctx ctx;
    private List<String> pre = new ArrayList<>();
    private int labelCounter;
    private int tempCounter;
    private final Set<ClassSym> declaredClasses = new HashSet<>();

    private static final class Ctx {
        final @Nullable Ctx parent;
        final boolean tryClosure;
        final List<Target> targets = new ArrayList<>();
        final ClassSym cls;
        final boolean isCtor;
        final boolean isStatic;
        final Set<Target> escapes = new HashSet<>();
        boolean returned;
        final String javaName;
        int lambdaIndex;
        @Nullable Type lambdaRet;

        Ctx(@Nullable Ctx parent, boolean tryClosure, ClassSym cls, boolean isCtor, boolean isStatic, String javaName) {
            this.parent = parent;
            this.tryClosure = tryClosure;
            this.cls = cls;
            this.isCtor = isCtor;
            this.isStatic = isStatic;
            this.javaName = javaName;
        }
    }

    private static final class Target {
        final @Nullable String label;
        final boolean isLoop;
        final boolean isSwitch;
        final String brk;
        final String cont;
        final int id;
        @Nullable String result;

        Target(@Nullable String label, boolean isLoop, boolean isSwitch, String brk, String cont, int id) {
            this.label = label;
            this.isLoop = isLoop;
            this.isSwitch = isSwitch;
            this.brk = brk;
            this.cont = cont;
            this.id = id;
        }
    }

    JavaGen(JavaAttr a, String chunkName) {
        this.a = a;
        this.ex = a.exprs;
        this.types = a.types;
        var name = chunkName.startsWith("@") || chunkName.startsWith("=") ? chunkName.substring(1) : chunkName;
        var slash = name.lastIndexOf('/');
        fileName = slash >= 0 ? name.substring(slash + 1) : name;
        ctx = new Ctx(null, false, a.objectSym, false, true, "");
    }

    static final String STEP = "__Y = __Y + 1 if __Y > 2048 then __Y = 0 J.breathe() end ";
    static final String LOOP_STEP = "__y = __y + 1 if __y > 2048 then __y = 0 J.breathe() end ";

    private static String countedLoop(String loop) {
        return "do local __y = __Y " + loop + " __Y = __y end";
    }

    private static String chunkedFor(String var, String start, String last, long step, String body, int id, String rt) {
        var s = "__ks" + id;
        var l = "__kl" + id;
        var o = "__ko" + id;
        var e = "__ke" + id;
        return "local " + s + " = " + start + " local " + l + " = " + last + " for " + o + " = " + s + ", " + l + ", " + 2048 * step
            + " do local " + e + " = " + o + " + " + 2047 * step + " if " + e + (step > 0 ? " > " : " < ") + l + " then " + e + " = " + l + " end"
            + " __y = __y + " + (step > 0 ? e + " - " + o : o + " - " + e) + " + 1 if __y > 2048 then __y = 0 " + rt + ".breathe() end"
            + " for " + var + " = " + o + ", " + e + (step == 1 ? "" : ", " + step) + " do " + body + " end end";
    }

    private String keepCount() {
        for (var c = ctx; c != null; c = c.parent) {
            for (var t : c.targets) {
                if (t.isLoop) return "__Y = __y ";
            }
            if (!c.tryClosure) break;
        }
        return "";
    }

    String generate(ClassSym mainClass, MethodSym mainMethod) {
        var header = new StringBuilder("local J = require(\"cc.internal.java.rt\") local __Y = 0 ");
        var member = new ArrayList<ClassSym>();
        for (var c : a.classes) {
            if (!c.isLocal && !c.isAnonymous && !isInsideLocal(c)) member.add(c);
        }
        if (!member.isEmpty()) {
            header.append("local ");
            for (var i = 0; i < member.size(); i++) {
                if (i > 0) header.append(", ");
                header.append(member.get(i).lua);
            }
            header.append(" = ");
            for (var i = 0; i < member.size(); i++) {
                if (i > 0) header.append(", ");
                header.append("J.class(").append(Names.quote(member.get(i).binaryName)).append(')');
                declaredClasses.add(member.get(i));
            }
            header.append(' ');
        }
        out.write(header.toString());
        for (var cd : a.unit.types) {
            if (cd.sym != null) genClass(cd.sym, cd);
        }
        var tail = new StringBuilder("\n");
        for (var c : setupOrder(member)) tail.append(setup(c)).append('\n');
        tail.append("J.fnames(").append(Names.quote(fileName)).append(", {");
        var first = true;
        for (var e : fnames.entrySet()) {
            if (!first) tail.append(", ");
            first = false;
            var name = "";
            for (var n : e.getValue()) {
                if (!n.isEmpty()) {
                    name = n;
                    break;
                }
            }
            tail.append('[').append(e.getKey()).append("] = ").append(Names.quote(name));
        }
        tail.append("})\n");
        tail.append("return J.main(").append(mainClass.lua).append(", ").append(Names.quote(mainMethod.lua)).append(", ...)\n");
        out.write(tail.toString());
        return localizeHelpers(out.toString(), member.size());
    }

    private static final List<String> HOT_HELPERS = List.of(
        "w", "imul", "idiv", "imod", "band", "bor", "bxor", "bnot", "shl", "shr", "ushr", "i2b", "i2s", "i2c", "d2i",
        "fround", "dmod", "ladd", "lsub", "lmul", "ldiv", "lmod", "lneg", "l2i", "l2d", "d2l", "chr", "dtostr", "ftostr",
        "ltostr", "tostr", "ni", "nb", "box_double", "box_long", "iter", "equals", "hashCode", "isa", "cast", "aset",
        "newarr", "arr", "toString", "boxeq", "compareTo"
    );

    private static String localizeHelpers(String lua, int classLocals) {
        var counts = new LinkedHashMap<String, Integer>();
        var inString = false;
        {
            var i = 0;
            for (; i < lua.length(); i++) {
                var c = lua.charAt(i);
                if (inString) {
                    if (c == '\\') {
                        i++;
                    } else if (c == '"') {
                        inString = false;
                    }
                    continue;
                }
                if (c == '"') {
                    inString = true;
                    continue;
                }
                if (c == 'J' && lua.startsWith("J.", i) && (i == 0 || !isIdentChar(lua.charAt(i - 1)))) {
                    var j = i + 2;
                    while (j < lua.length() && isIdentChar(lua.charAt(j))) j++;
                    if (j < lua.length() && lua.charAt(j) == '(') {
                        var name = lua.substring(i + 2, j);
                        if (HOT_HELPERS.contains(name)) counts.merge(name, 1, Integer::sum);
                    }
                    i = j - 1;
                }
            }
        }
        var chosen = new ArrayList<String>();
        for (var e : counts.entrySet()) {
            if (e.getValue() >= 2 && chosen.size() < 40 && classLocals + chosen.size() < 170) chosen.add(e.getKey());
        }
        if (chosen.isEmpty()) return lua;
        var sb = new StringBuilder(lua.length());
        inString = false;
        {
            var i = 0;
            for (; i < lua.length(); i++) {
                var c = lua.charAt(i);
                if (inString) {
                    sb.append(c);
                    if (c == '\\' && i + 1 < lua.length()) {
                        sb.append(lua.charAt(++i));
                    } else if (c == '"') {
                        inString = false;
                    }
                    continue;
                }
                if (c == '"') {
                    inString = true;
                    sb.append(c);
                    continue;
                }
                if (c == 'J' && lua.startsWith("J.", i) && (i == 0 || !isIdentChar(lua.charAt(i - 1)))) {
                    var j = i + 2;
                    while (j < lua.length() && isIdentChar(lua.charAt(j))) j++;
                    var name = lua.substring(i + 2, j);
                    if (j < lua.length() && lua.charAt(j) == '(' && chosen.contains(name)) {
                        sb.append("__J").append(name);
                        i = j - 1;
                        continue;
                    }
                }
                sb.append(c);
            }
        }
        var decl = new StringBuilder("local ");
        for (var i = 0; i < chosen.size(); i++) decl.append(i > 0 ? ", " : "").append("__J").append(chosen.get(i));
        decl.append(" = ");
        for (var i = 0; i < chosen.size(); i++) decl.append(i > 0 ? ", " : "").append("J.").append(chosen.get(i));
        decl.append(' ');
        var marker = "local J = require(\"cc.internal.java.rt\") ";
        var at = sb.indexOf(marker);
        if (at < 0) return lua;
        sb.insert(at + marker.length(), decl);
        return sb.toString();
    }

    private static boolean isIdentChar(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_';
    }

    private boolean isInsideLocal(ClassSym c) {
        for (var o = c.outer; o != null; o = o.outer) {
            if (o.isLocal || o.isAnonymous) return true;
        }
        return false;
    }

    private List<ClassSym> setupOrder(List<ClassSym> list) {
        var done = new HashSet<ClassSym>();
        var outList = new ArrayList<ClassSym>();
        for (var c : list) order(c, list, done, outList, 0);
        return outList;
    }

    private void order(ClassSym c, List<ClassSym> all, Set<ClassSym> done, List<ClassSym> outList, int depth) {
        if (done.contains(c) || depth > 64) return;
        done.add(c);
        if (c.superclass != null && c.superclass.classSym() != null && all.contains(c.superclass.classSym())) {
            order(c.superclass.classSym(), all, done, outList, depth + 1);
        }
        for (var i : c.interfaces) {
            var ic = i.classSym();
            if (ic != null && all.contains(ic)) order(ic, all, done, outList, depth + 1);
        }
        outList.add(c);
    }

    private void fname(int line, String name) {
        fnames.computeIfAbsent(line, k -> new ArrayList<>()).add(name);
    }

    private void genClass(ClassSym c, Ast.ClassDecl cd) {
        var saveCtx = ctx;
        for (var m : cd.members) {
            if (m instanceof Ast.FieldDecl fd) {
                genFieldInits(c, fd);
            } else if (m instanceof Ast.InitBlock ib) {
                genInitBlock(c, ib);
            } else if (m instanceof Ast.MethodDecl md) {
                genMethod(c, md);
            } else if (m instanceof Ast.ClassDecl nested && nested.sym != null) {
                genClass(nested.sym, nested);
            }
        }
        if (c.isEnum()) genEnumConstants(c, cd);
        ctx = saveCtx;
    }

    private void genFieldInits(ClassSym c, Ast.FieldDecl fd) {
        for (var d : fd.decls) {
            var f = d.field;
            if (f == null || d.init == null) continue;
            if (f.isStatic() && f.has(Sym.FINAL) && f.constValue != null) continue;
            var isStatic = f.isStatic();
            var save = ctx;
            ctx = new Ctx(save, false, c, false, isStatic, c.binaryName + (isStatic ? ".<clinit>" : ".<init>"));
            fname(d.line, isStatic ? ctx.javaName : "");
            var savePre = pre;
            pre = new ArrayList<>();
            String value;
            if (d.init instanceof Ast.ArrayInit ai) {
                value = arrayInit(ai, f.type);
            } else {
                value = conv(d.init);
            }
            var target = isStatic ? c.lua + "." + f.lua : "this." + f.lua;
            var body = String.join(" ", pre) + " " + target + " = " + value;
            pre = savePre;
            ctx = save;
            var fn = isStatic ? "J.sinit(" + c.lua + ", function() " + body + " end)" : "J.iinit(" + c.lua + ", function(this) " + body + " end)";
            out.stmt(LuaOut.at(d.line) + fn);
        }
    }

    private void genInitBlock(ClassSym c, Ast.InitBlock ib) {
        var save = ctx;
        ctx = new Ctx(save, false, c, false, ib.isStatic, c.binaryName + (ib.isStatic ? ".<clinit>" : ".<init>"));
        fname(ib.line, ib.isStatic ? ctx.javaName : "");
        var body = block(ib.body);
        ctx = save;
        var fn = ib.isStatic ? "J.sinit(" + c.lua + ", function() " + body + " end)" : "J.iinit(" + c.lua + ", function(this) " + body + " end)";
        out.stmt(LuaOut.at(ib.line) + fn);
    }

    private void genEnumConstants(ClassSym c, Ast.ClassDecl cd) {
        var i = 0;
        for (var ec : cd.constants) {
            var f = c.fields.get(ec.name);
            if (f == null) continue;
            var save = ctx;
            ctx = new Ctx(save, false, c, false, true, c.binaryName + ".<clinit>");
            var savePre = pre;
            pre = new ArrayList<>();
            var args = new ArrayList<String>();
            args.add(Names.quote(ec.name));
            args.add(Integer.toString(i));
            if (ec.ctor != null && ec.ordered != null) args.addAll(callArgs(ec.ctor, ec.ordered, ec.varargsCall, Map.of()));
            var setup = "";
            var allocClass = c;
            if (ec.body != null && ec.body.sym != null) {
                var sub = ec.body.sym;
                setup = localClassDef(sub, ec.body) + " ";
                allocClass = sub;
            }
            var ctor = ec.ctor == null ? "__init" : ec.ctor.lua;
            var value = c.lua + "." + ctor + "(" + alloc(allocClass, null) + (args.isEmpty() ? "" : ", " + String.join(", ", args)) + ")";
            if (allocClass != c) value = allocClass.lua + ".__iinit(" + value + ")";
            var body = String.join(" ", pre) + " " + setup + c.lua + "." + f.lua + " = " + value;
            pre = savePre;
            ctx = save;
            out.stmt(LuaOut.at(ec.line) + "J.einit(" + c.lua + ", function() " + body + " end)");
            i++;
        }
    }

    private String alloc(ClassSym c, @Nullable String outer) {
        return staticTable(c) + ".__alloc(" + (outer == null ? "" : outer) + ")";
    }

    private String localClassDef(ClassSym c, Ast.ClassDecl cd) {
        var all = new ArrayList<ClassSym>();
        collect(c, all);
        var sb = new StringBuilder();
        sb.append("local ");
        for (var i = 0; i < all.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(all.get(i).lua);
        }
        sb.append(" = ");
        for (var i = 0; i < all.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append("J.class(").append(Names.quote(all.get(i).binaryName)).append(')');
            declaredClasses.add(all.get(i));
        }
        sb.append("; ");
        var saveCtx = ctx;
        var savePre = pre;
        pre = new ArrayList<>();
        var inner = new StringBuilder();
        collectClassCode(c, cd, inner);
        pre = savePre;
        ctx = saveCtx;
        sb.append(inner);
        for (var x : setupOrder(all)) sb.append(setup(x)).append(' ');
        return sb.toString();
    }

    private void collect(ClassSym c, List<ClassSym> out) {
        out.add(c);
        for (var n : c.nested.values()) collect(n, out);
    }

    private void collectClassCode(ClassSym c, Ast.ClassDecl cd, StringBuilder sb) {
        var saveOut = new StringBuilder();
        for (var m : cd.members) {
            if (m instanceof Ast.FieldDecl fd) {
                for (var d : fd.decls) {
                    var f = d.field;
                    if (f == null || d.init == null) continue;
                    if (f.isStatic() && f.has(Sym.FINAL) && f.constValue != null) continue;
                    var isStatic = f.isStatic();
                    var save = ctx;
                    ctx = new Ctx(save, false, c, false, isStatic, c.binaryName + (isStatic ? ".<clinit>" : ".<init>"));
                    var savePre = pre;
                    pre = new ArrayList<>();
                    var value = d.init instanceof Ast.ArrayInit ai ? arrayInit(ai, f.type) : conv(d.init);
                    var target = isStatic ? c.lua + "." + f.lua : "this." + f.lua;
                    var body = String.join(" ", pre) + " " + target + " = " + value;
                    pre = savePre;
                    ctx = save;
                    sb.append(LuaOut.at(d.line)).append(isStatic ? "J.sinit(" + c.lua + ", function() " + body + " end); " : "J.iinit(" + c.lua + ", function(this) " + body + " end); ");
                }
            } else if (m instanceof Ast.InitBlock ib) {
                var save = ctx;
                ctx = new Ctx(save, false, c, false, ib.isStatic, c.binaryName + (ib.isStatic ? ".<clinit>" : ".<init>"));
                var body = block(ib.body);
                ctx = save;
                sb.append(LuaOut.at(ib.line)).append(ib.isStatic ? "J.sinit(" + c.lua + ", function() " + body + " end); " : "J.iinit(" + c.lua + ", function(this) " + body + " end); ");
            } else if (m instanceof Ast.MethodDecl md) {
                sb.append(methodCode(c, md)).append(' ');
            } else if (m instanceof Ast.ClassDecl nested && nested.sym != null) {
                collectClassCode(nested.sym, nested, sb);
            }
        }
        if (saveOut.length() > 0) sb.append(saveOut);
    }

    private String setup(ClassSym c) {
        var sb = new StringBuilder("J.setup(").append(c.lua).append(", ");
        var sup = c.superclass == null ? null : c.superclass.classSym();
        sb.append(sup == null || c.isInterface() ? "nil" : classRef(sup)).append(", {");
        var first = true;
        for (var i : c.interfaces) {
            var ic = i.classSym();
            if (ic == null) continue;
            if (!first) sb.append(", ");
            first = false;
            sb.append(classRef(ic));
        }
        sb.append("}, {");
        sb.append("kind = ").append(Names.quote(JavaAttr.kindName(c)));
        if (c.has(Sym.ABSTRACT)) sb.append(", abstract = true");
        var sam = samName(c);
        if (sam != null) sb.append(", sam = ").append(Names.quote(sam));
        if (c.hasOuterThis) sb.append(", outer = true");
        sb.append(", name = ").append(Names.quote(c.isAnonymous ? "" : c.name));
        var defaults = new LinkedHashMap<String, String>();
        collectDefaults(c, defaults, 0);
        sb.append(", fields = {");
        first = true;
        for (var e : defaults.entrySet()) {
            if (!first) sb.append(", ");
            first = false;
            sb.append(e.getKey()).append(" = ").append(e.getValue());
        }
        sb.append('}');
        var consts = new StringBuilder();
        for (var f : c.fields.values()) {
            if (f.isStatic() && f.has(Sym.FINAL) && f.constValue != null) {
                if (consts.length() > 0) consts.append(", ");
                consts.append(f.lua).append(" = ").append(constant(f.constValue, f.type));
            }
        }
        if (consts.length() > 0) sb.append(", consts = {").append(consts).append('}');
        var statics = new StringBuilder();
        for (var f : c.fields.values()) {
            if (f.isStatic() && !(f.has(Sym.FINAL) && f.constValue != null) && !f.isEnumConstant) {
                var dv = defaultValue(f.type);
                if (!dv.equals("nil")) {
                    if (statics.length() > 0) statics.append(", ");
                    statics.append(f.lua).append(" = ").append(dv);
                }
            }
        }
        if (statics.length() > 0) sb.append(", statics = {").append(statics).append('}');
        if (c.isEnum()) {
            sb.append(", enum = {");
            for (var i = 0; i < c.enumConstants.size(); i++) {
                if (i > 0) sb.append(", ");
                var f = c.fields.get(c.enumConstants.get(i));
                sb.append(Names.quote(f == null ? c.enumConstants.get(i) : f.lua));
            }
            sb.append('}');
        }
        if (c.kind == Ast.K_RECORD) {
            sb.append(", record = {");
            for (var i = 0; i < c.recordComponents.size(); i++) {
                var f = c.recordComponents.get(i);
                if (i > 0) sb.append(", ");
                sb.append("{").append(Names.quote(f.name)).append(", ").append(Names.quote(f.lua)).append(", ").append(Names.quote(typeTag(f.type))).append('}');
            }
            sb.append('}');
        }
        var aliases = new StringBuilder();
        for (var list : c.methods.values()) {
            for (var m : list) {
                if (m.decl == null) continue;
                for (var o : m.overrides) {
                    if (!o.lua.equals(m.lua)) {
                        if (aliases.length() > 0) aliases.append(", ");
                        aliases.append(o.lua).append(" = ").append(Names.quote(m.lua));
                    }
                }
            }
        }
        if (aliases.length() > 0) sb.append(", aliases = {").append(aliases).append('}');
        sb.append("})");
        var extra = implicitMembers(c);
        if (!extra.isEmpty()) sb.insert(0, extra + " ");
        return sb.toString();
    }

    private void collectDefaults(ClassSym c, Map<String, String> outMap, int depth) {
        if (depth > 64) return;
        if (c.superclass != null && c.superclass.classSym() != null && !c.superclass.classSym().library) {
            collectDefaults(c.superclass.classSym(), outMap, depth + 1);
        }
        for (var f : c.fields.values()) {
            if (f.isStatic()) continue;
            var dv = defaultValue(f.type);
            if (!dv.equals("nil")) outMap.put(f.lua, dv);
        }
    }

    static String defaultValue(Type t) {
        t = Type.resolve(t);
        if (t.isPrim(Type.T_BOOLEAN)) return "false";
        if (t instanceof Type.Prim) return "0";
        return "nil";
    }

    private @Nullable String samName(ClassSym c) {
        for (var st : types.allSupertypes(new Type.ClassType(c, List.of()))) {
            if (!st.sym.isInterface()) continue;
            var n = st.sym.fullName;
            if (n.equals("java.lang.Comparable") || n.equals("java.lang.Iterable") || n.equals("java.lang.AutoCloseable") || n.equals("java.io.Closeable")) continue;
            var sam = types.findSam(st.sym);
            if (sam != null) return sam.lua;
        }
        return null;
    }

    private String implicitMembers(ClassSym c) {
        var sb = new StringBuilder();
        var cd = c.decl;
        for (var ctor : c.ctors) {
            if (ctor.decl == null) {
                var params = new ArrayList<String>();
                params.add("this");
                if (c.isEnum()) {
                    params.add("__name");
                    params.add("__ordinal");
                }
                for (var i = 0; i < ctor.params.size(); i++) params.add(Names.lua(ctor.paramNames.get(i)));
                sb.append(c.lua).append('.').append(ctor.lua).append(" = function(").append(String.join(", ", params)).append(") ");
                if (c.isEnum()) sb.append("this.__name = __name; this.__ordinal = __ordinal; ");
                sb.append(superInit(c, List.of()));
                sb.append(" ").append(c.lua).append(".__iinit(this)");
                if (c.kind == Ast.K_RECORD) {
                    for (var i = 0; i < c.recordComponents.size(); i++) {
                        var f = c.recordComponents.get(i);
                        sb.append(" this.").append(f.lua).append(" = ").append(Names.lua(ctor.paramNames.get(i)));
                    }
                }
                sb.append(" return this end;");
            }
        }
        if (c.kind == Ast.K_RECORD) {
            for (var f : c.recordComponents) {
                for (var m : c.methodsNamed(f.name)) {
                    if (m.params.isEmpty() && m.decl == null) {
                        sb.append(' ').append(c.lua).append('.').append(m.lua).append(" = function(this) return this.").append(f.lua).append(" end;");
                    }
                }
            }
        }
        if (cd == null) return sb.toString();
        return sb.toString();
    }

    private String superInit(ClassSym c, List<String> args) {
        if (c.isEnum() || c.isInterface()) return "";
        var sup = c.superclass == null ? null : c.superclass.classSym();
        if (sup == null || sup == a.objectSym || sup == a.recordSym) return "";
        MethodSym ctor = null;
        for (var x : sup.ctors) {
            if (x.params.isEmpty()) ctor = x;
        }
        if (ctor == null) {
            for (var x : sup.ctors) {
                if (x.varargs && x.params.size() == 1) ctor = x;
            }
        }
        if (ctor == null) return "";
        var extra = ctor.varargs ? ", J.arr(" + Names.quote(arrayTag(ctor.params.get(0))) + ", {}, 0)" : "";
        return classRef(sup) + "." + ctor.lua + "(this" + extra + ")";
    }

    String classRef(ClassSym c) {
        if (c.library) return c.lua;
        return c.lua;
    }

    private void genMethod(ClassSym c, Ast.MethodDecl md) {
        out.stmt(methodCode(c, md));
    }

    private String methodCode(ClassSym c, Ast.MethodDecl md) {
        var m = md.sym;
        if (m == null || md.body == null) return "";
        var isCtor = m.isCtor;
        var save = ctx;
        var javaName = c.binaryName + "." + (isCtor ? "<init>" : m.name);
        ctx = new Ctx(save, false, c, isCtor, m.isStatic(), javaName);
        fname(md.line, javaName);
        var params = new ArrayList<String>();
        if (!m.isStatic()) params.add("this");
        var enumPrologue = "";
        if (isCtor && c.isEnum()) {
            params.add("__name");
            params.add("__ordinal");
            enumPrologue = "this.__name = __name; this.__ordinal = __ordinal; ";
        }
        if (md.kind == Ast.M_COMPACT_CTOR) {
            for (var n : m.paramNames) params.add(Names.lua(n));
        } else {
            for (var p : md.params) params.add(p.sym == null ? Names.lua(p.name) : p.sym.lua);
        }
        var sb = new StringBuilder();
        sb.append(LuaOut.at(md.line)).append(c.lua).append('.').append(isCtor ? m.lua : m.lua).append(" = function(").append(String.join(", ", params)).append(") ");
        var body = md.body;
        sb.append(spillTable(md.info));
        if (!isLeaf(md.body, null) || isCtor && !ctorArgsLeaf(md.body)) sb.append(STEP);
        sb.append(enumPrologue);
        if (isCtor) {
            var stmts = body.stmts;
            var first = stmts.isEmpty() ? null : stmts.get(0);
            var rest = stmts;
            if (first instanceof Ast.CtorCall cc) {
                var savePre = pre;
                pre = new ArrayList<>();
                var call = ctorCall(c, cc);
                sb.append(LuaOut.at(cc.line)).append(String.join(" ", pre)).append(' ').append(call).append(';');
                pre = savePre;
                if (!cc.isSuper) {
                    rest = stmts.subList(1, stmts.size());
                    sb.append(' ').append(stmtList(rest));
                    sb.append(LuaOut.at(body.endLine)).append(" return this end");
                    ctx = save;
                    return sb.toString();
                }
                rest = stmts.subList(1, stmts.size());
            } else if (md.kind != Ast.M_COMPACT_CTOR) {
                sb.append(superInit(c, List.of())).append(' ');
            }
            sb.append(c.lua).append(".__iinit(this) ");
            sb.append(stmtList(rest));
            if (md.kind == Ast.M_COMPACT_CTOR) {
                for (var i = 0; i < c.recordComponents.size(); i++) {
                    var f = c.recordComponents.get(i);
                    sb.append(" this.").append(f.lua).append(" = ").append(Names.lua(m.paramNames.get(i)));
                }
            }
            sb.append(LuaOut.at(body.endLine)).append(" return this end");
        } else {
            sb.append(stmtList(body.stmts));
            sb.append(LuaOut.at(body.endLine)).append(" end");
        }
        ctx = save;
        return sb.toString();
    }

    private String ctorCall(ClassSym c, Ast.CtorCall cc) {
        var ctor = cc.ctor;
        if (ctor == null) return "";
        var args = new ArrayList<String>();
        args.add("this");
        if (c.isEnum() && !cc.isSuper) {
            args.add("__name");
            args.add("__ordinal");
        }
        if (cc.ordered != null) args.addAll(callArgs(ctor, cc.ordered, cc.varargsCall, Map.of()));
        var owner = ctor.owner;
        return classRef(owner) + "." + ctor.lua + "(" + String.join(", ", args) + ")";
    }

    private String block(Ast.Block b) {
        return stmtList(b.stmts);
    }

    private String stmtList(List<Stmt> list) {
        var sb = new StringBuilder();
        for (var s : list) {
            var code = stmt(s);
            if (code.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(code);
            if (!code.endsWith(";") && !code.endsWith("end")) sb.append(';');
        }
        return sb.toString();
    }

    private String stmt(Stmt s) {
        var savePre = pre;
        pre = new ArrayList<>();
        try {
            var bindings = patternLocals(s);
            var code = stmt0(s);
            var at = LuaOut.at(s.line);
            if (pre.isEmpty()) return at + bindings + code;
            return at + bindings + "do " + String.join(" ", pre) + " " + code + " end";
        } finally {
            pre = savePre;
        }
    }

    private String patternLocals(Stmt s) {
        var names = new ArrayList<String>();
        Expr cond = null;
        if (s instanceof Ast.If ifs) {
            cond = ifs.cond;
        } else if (s instanceof Ast.While w) {
            cond = w.cond;
        } else if (s instanceof Ast.ExprStmt es) {
            cond = es.expr;
        } else if (s instanceof Ast.Return r) {
            cond = r.value;
        } else if (s instanceof Ast.LocalVar lv) {
            for (var d : lv.decls) {
                if (d.init != null) collectPatternLocals(d.init, names);
            }
        } else if (s instanceof Ast.DoWhile dw) {
            cond = dw.cond;
        }
        if (cond != null) collectPatternLocals(cond, names);
        var declared = unspilled(names);
        if (declared.isEmpty()) return "";
        return "local " + String.join(", ", declared) + "; ";
    }

    private void collectPatternLocals(Expr e, List<String> names) {
        if (e instanceof Ast.IsPattern ip) {
            patternNames(ip.pattern, names);
            collectPatternLocals(ip.expr, names);
        } else if (e instanceof Ast.Binary b) {
            collectPatternLocals(b.left, names);
            collectPatternLocals(b.right, names);
        } else if (e instanceof Ast.Unary u) {
            collectPatternLocals(u.operand, names);
        } else if (e instanceof Ast.Cond c) {
            collectPatternLocals(c.cond, names);
            collectPatternLocals(c.a, names);
            collectPatternLocals(c.b, names);
        } else if (e instanceof Ast.Assign as) {
            collectPatternLocals(as.value, names);
        }
    }

    private void patternNames(Ast.Pattern p, List<String> names) {
        if (p instanceof Ast.TypePat tp && tp.sym != null) names.add(tp.sym.lua);
        if (p instanceof Ast.RecordPat rp) {
            for (var sub : rp.subs) patternNames(sub, names);
            if (rp.sym != null) names.add(rp.sym.lua);
        }
    }

    private String stmt0(Stmt s) {
        if (s instanceof Ast.Block b) return "do " + block(b) + LuaOut.at(b.endLine) + " end";
        if (s instanceof Ast.LocalVar lv) return localVar(lv);
        if (s instanceof Ast.ExprStmt es) return exprStmt(es.expr);
        if (s instanceof Ast.If ifs) return ifStmt(ifs);
        if (s instanceof Ast.While w) return countedLoop(whileStmt(w, null));
        if (s instanceof Ast.DoWhile dw) return countedLoop(doWhile(dw, null));
        if (s instanceof Ast.For f) return countedLoop(forStmt(f, null));
        if (s instanceof Ast.ForEach fe) return countedLoop(forEach(fe, null));
        if (s instanceof Ast.Labeled l) return labeled(l);
        if (s instanceof Ast.Return r) return returnStmt(r);
        if (s instanceof Ast.Break b) return breakStmt(b.label);
        if (s instanceof Ast.Continue c) return continueStmt(c.label);
        if (s instanceof Ast.Throw t) return t.value == null ? "" : "J.throw(" + expr(t.value) + ")";
        if (s instanceof Ast.Try t) return tryStmt(t);
        if (s instanceof Ast.Switch sw) return switchStmt(sw, null);
        if (s instanceof Ast.Yield y) return yieldStmt(y);
        if (s instanceof Ast.Sync sy) return "local _ = " + expr(sy.lock) + "; " + block(sy.body);
        if (s instanceof Ast.Assert) return "";
        if (s instanceof Ast.LocalClass lc) return lc.decl.sym == null ? "" : localClassDef(lc.decl.sym, lc.decl);
        if (s instanceof Ast.Empty) return "";
        if (s instanceof Ast.CtorCall) return "";
        return "";
    }

    private static boolean isSpilled(String lua) {
        return lua.startsWith("__L[");
    }

    private static String declare(String lua) {
        return isSpilled(lua) ? "" : "local " + lua + ";";
    }

    private static String declare(String lua, String value) {
        return (isSpilled(lua) ? "" : "local ") + lua + " = " + value + ";";
    }

    private static ArrayList<String> unspilled(List<String> names) {
        var out = new ArrayList<String>();
        for (var n : names) {
            if (!isSpilled(n)) out.add(n);
        }
        return out;
    }

    private static String spillTable(Ast.@Nullable FuncInfo info) {
        return info != null && info.spilled > 0 ? "local __L = {}; " : "";
    }

    private String localVar(Ast.LocalVar lv) {
        var sb = new StringBuilder();
        for (var d : lv.decls) {
            var local = d.sym;
            if (local == null) continue;
            if (sb.length() > 0) sb.append(' ');
            if (d.init == null) {
                sb.append(declare(local.lua));
                continue;
            }
            var mark = pre.size();
            String value = d.init instanceof Ast.ArrayInit ai ? arrayInit(ai, local.type) : conv(d.init);
            if (pre.size() > mark) {
                var stmts = new ArrayList<>(pre.subList(mark, pre.size()));
                while (pre.size() > mark) pre.remove(pre.size() - 1);
                sb.append(declare(local.lua)).append(" do ").append(String.join(" ", stmts)).append(' ').append(local.lua).append(" = ").append(value).append(" end");
            } else {
                sb.append(declare(local.lua, value));
            }
        }
        return sb.toString();
    }

    private String exprStmt(Expr e) {
        if (e instanceof Ast.Assign as) return assignStmt(as);
        if (e instanceof Ast.IncDec id) return incDecStmt(id);
        if (e instanceof Ast.Call || e instanceof Ast.New) {
            var code = expr(e);
            if (isCallText(code)) return code;
            return "local _ = " + code;
        }
        return "local _ = " + expr(e);
    }

    private static boolean isCallText(String code) {
        var c = LuaOut.strip(code).trim();
        if (!c.endsWith(")")) return false;
        if (c.startsWith("(")) return false;
        var depth = 0;
        {
            var i = 0;
            for (; i < c.length(); i++) {
                var ch = c.charAt(i);
                if (ch == '"' || ch == '\'') {
                    var q = ch;
                    i++;
                    while (i < c.length() && c.charAt(i) != q) {
                        if (c.charAt(i) == '\\') i++;
                        i++;
                    }
                    continue;
                }
                if (ch == '(' || ch == '{' || ch == '[') depth++;
                if (ch == ')' || ch == '}' || ch == ']') depth--;
                if (depth == 0 && (ch == ' ' || ch == '+' || ch == '-' || ch == '*' || ch == '/' || ch == '=' || ch == '<' || ch == '>' || ch == '~')) {
                    if (ch == ' ') return false;
                    return false;
                }
            }
        }
        return true;
    }

    private String ifStmt(Ast.If ifs) {
        var sb = new StringBuilder();
        sb.append("if ").append(cond(ifs.cond)).append(" then ");
        sb.append(branch(ifs.then));
        var els = ifs.els;
        while (els instanceof Ast.If elif && !needsPrelude(elif.cond) && patternLocalsEmpty(elif)) {
            sb.append(LuaOut.at(elif.line)).append(" elseif ").append(cond(elif.cond)).append(" then ").append(branch(elif.then));
            els = elif.els;
        }
        if (els != null) sb.append(" else ").append(branch(els));
        sb.append(" end");
        return sb.toString();
    }

    private boolean patternLocalsEmpty(Ast.If ifs) {
        var names = new ArrayList<String>();
        collectPatternLocals(ifs.cond, names);
        return names.isEmpty();
    }

    private String branch(Stmt s) {
        if (s instanceof Ast.Block b) return block(b) + LuaOut.at(b.endLine);
        return stmt(s);
    }

    private String cond(Expr e) {
        return conv(e);
    }

    private Target pushLoop(@Nullable String label, boolean isLoop, boolean isSwitch) {
        var id = ++labelCounter;
        var t = new Target(label, isLoop, isSwitch, "b" + id, "c" + id, id);
        ctx.targets.add(t);
        return t;
    }

    private void popLoop() {
        ctx.targets.remove(ctx.targets.size() - 1);
    }

    private String whileStmt(Ast.While w, @Nullable String label) {
        var t = pushLoop(label, true, false);
        var mark = pre.size();
        var c = cond(w.cond);
        String head;
        if (pre.size() > mark) {
            var condPre = new ArrayList<>(pre.subList(mark, pre.size()));
            while (pre.size() > mark) pre.remove(pre.size() - 1);
            head = "while true do " + String.join(" ", condPre) + " if not " + c + " then break end ";
        } else {
            head = "while " + c + " do ";
        }
        var body = loopBody(w.body);
        popLoop();
        return head + "do " + body + " end ::" + t.cont + ":: end ::" + t.brk + "::";
    }

    private String loopBody(Stmt body) {
        return LOOP_STEP + plainLoopBody(body);
    }

    private String plainLoopBody(Stmt body) {
        if (body instanceof Ast.Block b) return block(b) + LuaOut.at(b.endLine);
        return stmt(body);
    }

    private String doWhile(Ast.DoWhile dw, @Nullable String label) {
        var t = pushLoop(label, true, false);
        var body = loopBody(dw.body);
        var savePre = pre;
        pre = new ArrayList<>();
        var c = cond(dw.cond);
        var condPre = pre;
        pre = savePre;
        popLoop();
        var at = LuaOut.at(dw.cond.line);
        if (condPre.isEmpty()) {
            return "repeat do " + body + " end ::" + t.cont + ":: " + at + "until not " + c + " ::" + t.brk + "::";
        }
        return "repeat do " + body + " end ::" + t.cont + ":: " + at + "local __dc; do " + String.join(" ", condPre) + " __dc = " + c + " end until not __dc ::" + t.brk + "::";
    }

    private String forStmt(Ast.For f, @Nullable String label) {
        var numeric = numericFor(f, label);
        if (numeric != null) return numeric;
        var sb = new StringBuilder("do ");
        for (var i : f.init) sb.append(stmt(i)).append(' ');
        var t = pushLoop(label, true, false);
        var cnd = f.cond;
        if (cnd == null) {
            sb.append("while true do ");
        } else {
            var savePre = pre;
            pre = new ArrayList<>();
            var c = cond(cnd);
            if (pre.isEmpty()) {
                sb.append("while ").append(c).append(" do ");
            } else {
                sb.append("while true do ").append(String.join(" ", pre)).append(" if not ").append(c).append(" then break end ");
            }
            pre = savePre;
        }
        sb.append("do ").append(loopBody(f.body)).append(" end ::").append(t.cont).append(":: ");
        for (var u : f.update) {
            sb.append(LuaOut.at(u.line));
            var savePre = pre;
            pre = new ArrayList<>();
            var code = exprStmt(u);
            if (pre.isEmpty()) {
                sb.append(code).append("; ");
            } else {
                sb.append("do ").append(String.join(" ", pre)).append(' ').append(code).append(" end ");
            }
            pre = savePre;
        }
        popLoop();
        sb.append("end ::").append(t.brk).append(":: end");
        return sb.toString();
    }

    private @Nullable String numericFor(Ast.For f, @Nullable String label) {
        if (f.init.size() != 1 || !(f.init.get(0) instanceof Ast.LocalVar lv) || lv.decls.size() != 1) return null;
        var d = lv.decls.get(0);
        var v = d.sym;
        if (v == null || d.init == null || !Type.resolve(v.type).isPrim(Type.T_INT)) return null;
        if (v.captured) return null;
        var cnd = f.cond;
        if (!(cnd instanceof Ast.Binary b) || f.update.size() != 1) return null;
        if (!(b.left instanceof Ast.Name ln && ln.sym == v)) return null;
        var op = b.op;
        if (!(op.equals("<") || op.equals("<=") || op.equals(">") || op.equals(">="))) return null;
        if (!b.opType.isPrim(Type.T_INT)) return null;
        var u = f.update.get(0);
        int step;
        if (u instanceof Ast.IncDec id && id.target instanceof Ast.Name un && un.sym == v) {
            step = id.inc ? 1 : -1;
        } else if (u instanceof Ast.Assign as && as.targetExpr instanceof Ast.Name an && an.sym == v
            && (as.op.equals("+=") || as.op.equals("-=")) && as.value.constant instanceof Integer k && k > 0) {
            step = as.op.equals("+=") ? k : -k;
        } else {
            return null;
        }
        if (step > 0 && (op.equals(">") || op.equals(">="))) return null;
        if (step < 0 && (op.equals("<") || op.equals("<="))) return null;
        var bound = b.right;
        if (!stableBound(bound, f.body)) return null;
        if (assigns(f.body, v)) return null;
        var start = conv(d.init);
        if (!pre.isEmpty()) return null;
        var limit = intExpr(bound);
        String last;
        if (op.equals("<")) {
            last = "(" + limit + ") - 1";
        } else if (op.equals(">")) {
            last = "(" + limit + ") + 1";
        } else {
            last = limit;
        }
        var t = pushLoop(label, true, false);
        var body = plainLoopBody(f.body);
        popLoop();
        return chunkedFor(v.lua, start, last, step, "do " + body + " end ::" + t.cont + "::", t.id, "J") + " ::" + t.brk + "::";
    }

    private boolean stableBound(Expr e, Stmt body) {
        if (e.constant != null) return true;
        if (e instanceof Ast.Name n && n.sym instanceof LocalSym ls) return !assigns(body, ls) && !ls.captured;
        if (e instanceof Ast.Name n && n.sym instanceof FieldSym fs) return fs.has(Sym.FINAL);
        if (e instanceof Ast.Select s && "length".equals(s.sym) && s.target instanceof Ast.Name n && n.sym instanceof LocalSym ls) return !assigns(body, ls);
        if (e instanceof Ast.Select s && "length".equals(s.sym) && s.target instanceof Ast.Name n && n.sym instanceof FieldSym fs) return fs.has(Sym.FINAL);
        if (e instanceof Ast.Binary b && (b.op.equals("+") || b.op.equals("-") || b.op.equals("*") || b.op.equals("/"))) {
            return stableBound(b.left, body) && stableBound(b.right, body);
        }
        return false;
    }

    private static boolean assigns(Stmt s, LocalSym v) {
        var found = new boolean[1];
        new AstWalk() {
            @Override
            void expr(Expr e) {
                if (e instanceof Ast.Assign as && as.targetExpr instanceof Ast.Name n && n.sym == v) found[0] = true;
                if (e instanceof Ast.IncDec id && id.target instanceof Ast.Name n && n.sym == v) found[0] = true;
                super.expr(e);
            }
        }.stmt(s);
        return found[0];
    }

    private String forEach(Ast.ForEach fe, @Nullable String label) {
        var v = fe.sym;
        if (v == null) return "";
        var it = expr(fe.iterable);
        var t = pushLoop(label, true, false);
        var elemType = fe.elemType;
        var body = fe.iterKind == 0 ? plainLoopBody(fe.body) : loopBody(fe.body);
        popLoop();
        var item = convert("__x", elemType, v.type);
        if (fe.iterKind == 0) {
            var arr = tmp();
            return "local " + arr + " = " + it + "; " + chunkedFor("__i", "0", arr + ".n - 1", 1, declare(v.lua, convert(arr + "[__i]", elemType, v.type))
                + " do " + body + " end ::" + t.cont + "::", t.id, "J") + " ::" + t.brk + "::";
        }
        return "for _, __x in J.iter(" + it + ") do " + declare(v.lua, item) + " do " + body + " end ::" + t.cont + ":: end ::" + t.brk + "::";
    }

    private String labeled(Ast.Labeled l) {
        var body = l.body;
        if (body instanceof Ast.While w) return countedLoop(whileStmt(w, l.label));
        if (body instanceof Ast.DoWhile dw) return countedLoop(doWhile(dw, l.label));
        if (body instanceof Ast.For f) return countedLoop(forStmt(f, l.label));
        if (body instanceof Ast.ForEach fe) return countedLoop(forEach(fe, l.label));
        if (body instanceof Ast.Switch sw) return switchStmt(sw, l.label);
        var t = pushLoop(l.label, false, false);
        var code = stmt(body);
        popLoop();
        return "do " + code + " end ::" + t.brk + "::";
    }

    private @Nullable Target findTarget(@Nullable String label, boolean isContinue, Ctx[] where) {
        for (var c = ctx; c != null; c = c.parent) {
            for (var i = c.targets.size() - 1; i >= 0; i--) {
                var t = c.targets.get(i);
                if (label != null ? label.equals(t.label) : isContinue ? t.isLoop : t.isLoop || t.isSwitch) {
                    where[0] = c;
                    return t;
                }
            }
            if (!c.tryClosure) break;
        }
        return null;
    }

    private String breakStmt(@Nullable String label) {
        var where = new Ctx[1];
        var t = findTarget(label, false, where);
        if (t == null) return "do return end";
        if (where[0] != ctx) {
            markEscape(t, where[0]);
            return "do return 2, " + t.id + " end";
        }
        return (label != null ? keepCount() : "") + "goto " + t.brk;
    }

    private String continueStmt(@Nullable String label) {
        var where = new Ctx[1];
        var t = findTarget(label, true, where);
        if (t == null) return "do return end";
        if (where[0] != ctx) {
            markEscape(t, where[0]);
            return "do return 3, " + t.id + " end";
        }
        return (label != null ? keepCount() : "") + "goto " + t.cont;
    }

    private void markEscape(Target t, Ctx owner) {
        for (var c = ctx; c != null && c != owner; c = c.parent) c.escapes.add(t);
    }

    private String returnStmt(Ast.Return r) {
        var value = r.value == null ? null : conv(r.value);
        var fnCtx = ctx;
        while (fnCtx.tryClosure && fnCtx.parent != null) fnCtx = fnCtx.parent;
        if (value != null && fnCtx.lambdaRet != null && r.value != null) {
            value = convert(value, r.value.target != null ? r.value.target : r.value.type, fnCtx.lambdaRet);
        }
        var keep = keepCount();
        if (ctx.tryClosure) {
            for (var c = ctx; c != null && c.tryClosure; c = c.parent) c.returned = true;
            return keep + "do return 1" + (value == null ? (inCtor() ? ", this" : "") : ", " + value) + " end";
        }
        if (inCtor()) return keep + "do return this end";
        return keep + (value == null ? "do return end" : "do return (" + value + ") end");
    }

    private boolean inCtor() {
        for (var c = ctx; c != null; c = c.parent) {
            if (!c.tryClosure) return c.isCtor;
        }
        return false;
    }

    private String tryStmt(Ast.Try t) {
        var saveCtx = ctx;
        ctx = new Ctx(saveCtx, true, saveCtx.cls, saveCtx.isCtor, saveCtx.isStatic, saveCtx.javaName);
        var body = tryBody(t, 0);
        var bodyCtx = ctx;
        String catcher = "nil";
        Ctx catchCtx = null;
        if (!t.catches.isEmpty()) {
            ctx = new Ctx(saveCtx, true, saveCtx.cls, saveCtx.isCtor, saveCtx.isStatic, saveCtx.javaName);
            var catchLine = t.catches.get(0).line;
            fname(catchLine, "");
            var sb = new StringBuilder(LuaOut.at(catchLine) + "function(__e) ");
            for (var c : t.catches) {
                var tests = new ArrayList<String>();
                for (var tn : c.types) tests.add(isaTest("__e", tn.resolved));
                sb.append(LuaOut.at(c.line)).append("if ").append(String.join(" or ", tests)).append(" then ");
                if (c.sym != null) sb.append(declare(c.sym.lua, "__e")).append(' ');
                sb.append(block(c.body)).append(LuaOut.at(c.body.endLine)).append(" return end ");
            }
            sb.append("return J.NOMATCH end");
            catcher = sb.toString();
            catchCtx = ctx;
        }
        String fin = "nil";
        Ctx finCtx = null;
        if (t.fin != null) {
            ctx = new Ctx(saveCtx, true, saveCtx.cls, saveCtx.isCtor, saveCtx.isStatic, saveCtx.javaName);
            fname(t.fin.line, "");
            fin = LuaOut.at(t.fin.line) + "function() " + block(t.fin) + LuaOut.at(t.fin.endLine) + " end";
            finCtx = ctx;
        }
        ctx = saveCtx;
        fname(t.line, "");
        var call = LuaOut.at(t.line) + "J.try(function() " + body + " end, " + catcher + ", " + fin + ")";
        var escapes = new HashSet<Target>(bodyCtx.escapes);
        var returned = bodyCtx.returned;
        if (catchCtx != null) {
            escapes.addAll(catchCtx.escapes);
            returned |= catchCtx.returned;
        }
        if (finCtx != null) {
            escapes.addAll(finCtx.escapes);
            returned |= finCtx.returned;
        }
        if (escapes.isEmpty() && !returned) return call;
        var sb = new StringBuilder("local __c, __v = ").append(call).append("; if __c then ");
        if (returned) {
            if (ctx.tryClosure) {
                sb.append("if __c == 1 then return 1, __v end ");
                for (var c = ctx; c != null && c.tryClosure; c = c.parent) c.returned = true;
            } else {
                sb.append("if __c == 1 then return __v end ");
            }
        }
        for (var target : escapes) {
            var local = false;
            for (var tt : ctx.targets) {
                if (tt == target) local = true;
            }
            if (local) {
                sb.append("if __c == 2 and __v == ").append(target.id).append(" then goto ").append(target.brk).append(" end ");
                if (target.isLoop) sb.append("if __c == 3 and __v == ").append(target.id).append(" then goto ").append(target.cont).append(" end ");
            } else {
                sb.append("if __v == ").append(target.id).append(" then return __c, __v end ");
                ctx.escapes.add(target);
            }
        }
        sb.append("end");
        return sb.toString();
    }

    private String tryBody(Ast.Try t, int index) {
        if (index >= t.resources.size()) return block(t.body) + LuaOut.at(t.body.endLine);
        var r = t.resources.get(index);
        String decl;
        String name;
        if (r instanceof Ast.LocalVar lv && !lv.decls.isEmpty() && lv.decls.get(0).sym != null) {
            var d = lv.decls.get(0);
            var local = d.sym;
            name = local == null ? "_" : local.lua;
            decl = stmt(lv);
        } else if (r instanceof Ast.ExprStmt es) {
            name = tmp();
            decl = "local " + name + " = " + expr(es.expr) + ";";
        } else {
            return tryBody(t, index + 1);
        }
        var saveCtx = ctx;
        ctx = new Ctx(saveCtx, true, saveCtx.cls, saveCtx.isCtor, saveCtx.isStatic, saveCtx.javaName);
        var inner = tryBody(t, index + 1);
        var innerCtx = ctx;
        ctx = saveCtx;
        ctx.escapes.addAll(innerCtx.escapes);
        if (innerCtx.returned) ctx.returned = true;
        fname(r.line, "");
        return decl + " return J.withres(" + name + ", " + LuaOut.at(r.line) + "function() " + inner + " end)";
    }

    private String switchStmt(Ast.Switch sw, @Nullable String label) {
        var t = pushLoop(label, false, true);
        var sel = tmp();
        var sb = new StringBuilder("repeat local ").append(sel).append(" = ").append(conv(sw.selector)).append("; ");
        var st = Type.resolve(sw.selector.type);
        if (sw.arrow || hasPatterns(sw.cases)) {
            sb.append(switchArrow(sw.cases, sel, st, false, null, t));
        } else {
            sb.append(switchClassic(sw.cases, sel, st, t));
        }
        popLoop();
        sb.append(" until true ::").append(t.brk).append("::");
        return sb.toString();
    }

    private static boolean hasPatterns(List<Ast.Case> cases) {
        for (var c : cases) {
            for (var l : c.labels) {
                if (l instanceof Ast.Pattern) return true;
            }
            if (c.guard != null) return true;
        }
        return false;
    }

    // case X: with fall through, using goto.
    private String switchClassic(List<Ast.Case> cases, String sel, Type st, Target t) {
        var sb = new StringBuilder();
        var hoisted = new ArrayList<String>();
        for (var c : cases) {
            for (var s : c.body) {
                if (s instanceof Ast.LocalVar lv) {
                    for (var d : lv.decls) {
                        if (d.sym != null) hoisted.add(d.sym.lua);
                    }
                }
            }
        }
        hoisted = unspilled(hoisted);
        if (!hoisted.isEmpty()) sb.append("local ").append(String.join(", ", hoisted)).append("; ");
        var labels = new ArrayList<String>();
        var dispatch = new StringBuilder();
        String defaultLabel = null;
        for (var i = 0; i < cases.size(); i++) {
            var c = cases.get(i);
            var lab = "s" + t.id + "_" + i;
            labels.add(lab);
            var tests = new ArrayList<String>();
            for (var l : c.labels) {
                if (l instanceof Expr e) tests.add(caseTest(sel, e, st));
            }
            if (c.isDefault) defaultLabel = lab;
            if (!tests.isEmpty()) {
                dispatch.append(dispatch.length() == 0 ? "if " : " elseif ").append(String.join(" or ", tests)).append(" then goto ").append(lab);
            }
        }
        if (dispatch.length() > 0) {
            dispatch.append(" else goto ").append(defaultLabel != null ? defaultLabel : t.brk).append(" end ");
        } else {
            dispatch.append("goto ").append(defaultLabel != null ? defaultLabel : t.brk).append(' ');
        }
        sb.append(dispatch);
        for (var i = 0; i < cases.size(); i++) {
            var c = cases.get(i);
            sb.append(LuaOut.at(c.line)).append("::").append(labels.get(i)).append(":: ");
            for (var s : c.body) {
                if (s instanceof Ast.LocalVar lv) {
                    sb.append(hoistedAssign(lv)).append(' ');
                } else {
                    var code = stmt(s);
                    if (code.isEmpty()) continue;
                    sb.append("do ").append(code).append(" end ");
                }
            }
        }
        return sb.toString();
    }

    private String hoistedAssign(Ast.LocalVar lv) {
        var sb = new StringBuilder();
        var savePre = pre;
        pre = new ArrayList<>();
        for (var d : lv.decls) {
            if (d.sym == null || d.init == null) continue;
            var value = d.init instanceof Ast.ArrayInit ai ? arrayInit(ai, d.sym.type) : conv(d.init);
            sb.append(LuaOut.at(d.line)).append(d.sym.lua).append(" = ").append(value).append("; ");
        }
        var code = pre.isEmpty() ? sb.toString() : "do " + String.join(" ", pre) + " " + sb + " end";
        pre = savePre;
        return code;
    }

    private String caseTest(String sel, Expr label, Type st) {
        if (label instanceof Ast.Name n && n.sym instanceof FieldSym f && f.isEnumConstant) {
            return sel + " == " + f.owner.lua + "." + f.lua;
        }
        if (label instanceof Ast.Select s && s.sym instanceof FieldSym f && f.isEnumConstant) {
            return sel + " == " + f.owner.lua + "." + f.lua;
        }
        if (label instanceof Ast.Literal lit && lit.kind == Ast.Literal.NULL) return sel + " == nil";
        var c = label.constant;
        if (c != null) {
            var t = Type.resolve(st);
            if (c instanceof Character ch && !(t.isPrim())) return sel + " ~= nil and " + sel + ".v == " + (int) ch;
            if (c instanceof Character ch) return sel + " == " + (int) ch;
            return sel + " == " + constant(c, label.target != null ? label.target : label.type);
        }
        return sel + " == " + expr(label);
    }

    private String switchArrow(List<Ast.Case> cases, String sel, Type st, boolean isExpr, @Nullable String result, Target t) {
        var sb = new StringBuilder();
        Ast.Case defaultCase = null;
        var hasNullCase = false;
        for (var c : cases) {
            for (var l : c.labels) {
                if (l instanceof Ast.Literal lit && lit.kind == Ast.Literal.NULL) hasNullCase = true;
            }
        }
        if (!hasNullCase && !st.isPrim() && !(st.isUnknown())) {
            sb.append("if ").append(sel).append(" == nil then J.throw(J.npe()) end ");
        }
        for (var c : cases) {
            if (c.isDefault && c.labels.isEmpty()) {
                defaultCase = c;
                continue;
            }
            var tests = new ArrayList<String>();
            var binds = new StringBuilder();
            for (var l : c.labels) {
                if (l instanceof Ast.Pattern p) {
                    var test = patternTest(sel, p, binds);
                    tests.add(test);
                } else if (l instanceof Expr e) {
                    tests.add(caseTest(sel, e, st));
                }
            }
            if (c.isDefault) tests.add("true");
            sb.append(LuaOut.at(c.line)).append("if ").append(tests.isEmpty() ? "true" : String.join(" or ", tests)).append(" then ");
            sb.append(binds);
            var body = caseBody(c, isExpr, result, t);
            if (c.guard != null) {
                var savePre = pre;
                pre = new ArrayList<>();
                var g = conv(c.guard);
                var gpre = pre;
                pre = savePre;
                sb.append(String.join(" ", gpre)).append(" if ").append(g).append(" then ").append(body).append(" end ");
            } else {
                sb.append(body).append(' ');
            }
            sb.append("end ");
        }
        if (defaultCase != null) {
            sb.append(LuaOut.at(defaultCase.line)).append(caseBody(defaultCase, isExpr, result, t)).append(' ');
        } else if (isExpr || hasPatterns(cases)) {
            sb.append("J.throw(J.matchException(").append(sel).append(")) ");
        }
        return sb.toString();
    }

    private String caseBody(Ast.Case c, boolean isExpr, @Nullable String result, Target t) {
        var sb = new StringBuilder();
        if (c.isArrow) {
            var arrow = c.arrow;
            if (arrow instanceof Expr e) {
                if (isExpr && result != null) {
                    var savePre = pre;
                    pre = new ArrayList<>();
                    var v = conv(e);
                    sb.append(String.join(" ", pre)).append(' ').append(result).append(" = ").append(v).append("; goto ").append(t.brk);
                    pre = savePre;
                } else {
                    sb.append(stmt(exprStmtAt(e))).append("; goto ").append(t.brk);
                }
            } else if (arrow instanceof Ast.Block b) {
                sb.append("do ").append(block(b)).append(LuaOut.at(b.endLine)).append(" end goto ").append(t.brk);
            } else if (arrow instanceof Stmt st) {
                sb.append(stmt(st)).append(' ');
                if (!(st instanceof Ast.Throw)) sb.append("goto ").append(t.brk);
            }
        } else {
            sb.append(stmtList(c.body));
        }
        return sb.toString();
    }

    private String patternTest(String value, Ast.Pattern p, StringBuilder binds) {
        if (p instanceof Ast.TypePat tp) {
            if (tp.sym != null) binds.append(declare(tp.sym.lua, convert(value, tp.sym.type, tp.sym.type))).append(' ');
            if (tp.typeNode instanceof Ast.VarTypeNode) return "true";
            var t = tp.type;
            if (t.isPrim()) return "true";
            return isaTest(value, t);
        }
        if (p instanceof Ast.RecordPat rp) {
            var tests = new ArrayList<String>();
            tests.add(isaTest(value, rp.type));
            var inner = new StringBuilder();
            for (var i = 0; i < rp.subs.size(); i++) {
                var sub = rp.subs.get(i);
                var acc = i < rp.accessors.size() ? rp.accessors.get(i) : null;
                if (!(acc instanceof FieldSym f)) continue;
                var access = value + "." + f.lua;
                if (sub instanceof Ast.TypePat stp && (stp.typeNode instanceof Ast.VarTypeNode || stp.type.isPrim() || types.isSubtype(f.type, stp.type) && !f.type.isUnknown())) {
                    if (stp.sym != null) binds.append(declare(stp.sym.lua, access)).append(' ');
                    continue;
                }
                tests.add(patternTestNested(access, sub, binds));
            }
            if (rp.sym != null) binds.append(declare(rp.sym.lua, value)).append(' ');
            binds.append(inner);
            return "(" + String.join(" and ", tests) + ")";
        }
        return "false";
    }

    private String patternTestNested(String value, Ast.Pattern p, StringBuilder binds) {
        return patternTest(value, p, binds);
    }

    private String yieldStmt(Ast.Yield y) {
        var where = new Ctx[1];
        Target t = null;
        for (var c = ctx; c != null; c = c.parent) {
            for (var i = c.targets.size() - 1; i >= 0; i--) {
                if (c.targets.get(i).result != null) {
                    t = c.targets.get(i);
                    where[0] = c;
                    break;
                }
            }
            if (t != null || !c.tryClosure) break;
        }
        var v = conv(y.value);
        if (t == null || t.result == null) return "";
        if (where[0] != ctx) {
            markEscape(t, where[0]);
            return t.result + " = " + v + "; do return 2, " + t.id + " end";
        }
        return t.result + " = " + v + "; goto " + t.brk;
    }

    private String tmp() {
        return "__t" + (++tempCounter);
    }

    private static Ast.ExprStmt exprStmtAt(Expr e) {
        var s = new Ast.ExprStmt(e);
        s.line = e.line;
        s.col = e.col;
        return s;
    }

    String conv(Expr e) {
        var code = expr(e);
        var target = e.target;
        if (target == null) return code;
        return convert(code, e.type, target);
    }

    private boolean needsPrelude(Expr e) {
        var found = new boolean[1];
        new AstWalk() {
            @Override
            void expr(Expr x) {
                if (found[0]) return;
                if (x instanceof Ast.Assign || x instanceof Ast.IncDec || x instanceof Ast.SwitchExpr || x instanceof Ast.IsPattern) {
                    found[0] = true;
                    return;
                }
                if (x instanceof Ast.Cond c && !inlineCond(c)) {
                    found[0] = true;
                    return;
                }
                if (x instanceof Ast.New n && n.anon != null) {
                    found[0] = true;
                    return;
                }
                if (x instanceof Ast.Lambda || x instanceof Ast.MethodRef) return;
                super.expr(x);
            }
        }.expr(e);
        return found[0];
    }

    private boolean inlineCond(Ast.Cond c) {
        var t = Type.resolve(c.target != null ? c.target : c.type);
        if (t.isNumeric() && !needsPrelude(c.a) && !needsPrelude(c.b) && !needsPrelude(c.cond)) return true;
        if (c.a.constant != null && !(c.a.constant instanceof Boolean b && !b) && !needsPrelude(c.b) && !needsPrelude(c.cond)) return true;
        return false;
    }

    private List<String> operands(List<? extends @Nullable Expr> list, @Nullable List<@Nullable Type> targets) {
        var codes = new ArrayList<String>();
        for (var i = 0; i < list.size(); i++) {
            var e = list.get(i);
            if (e == null) {
                codes.add("nil");
                continue;
            }
            var mark = pre.size();
            var target = targets != null && i < targets.size() ? targets.get(i) : null;
            var code = target != null ? convert(expr(e), e.type, target) : conv(e);
            if (pre.size() > mark) {
                var spills = new ArrayList<String>();
                for (var j = 0; j < codes.size(); j++) {
                    if (!isPureCode(codes.get(j))) {
                        var t = tmp();
                        spills.add("local " + t + " = " + codes.get(j) + ";");
                        codes.set(j, t);
                    }
                }
                pre.addAll(mark, spills);
            }
            codes.add(code);
        }
        return codes;
    }

    private static boolean isPureCode(String code) {
        var c = LuaOut.strip(code).trim();
        if (c.isEmpty()) return true;
        if (c.equals("nil") || c.equals("true") || c.equals("false")) return true;
        if (c.startsWith("\"") && c.endsWith("\"") && c.indexOf('"', 1) == c.length() - 1) return true;
        if (c.startsWith("__t")) return true;
        try {
            Double.parseDouble(c);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    String expr(Expr e) {
        var code = expr0(e);
        if (LuaOut.hasMarker(code) || e.line <= 0) return code;
        return code;
    }

    private String expr0(Expr e) {
        if (e.constant != null && !(e instanceof Ast.Assign) && !(e instanceof Ast.IncDec)) {
            if (!(e instanceof Ast.Call) && !(e instanceof Ast.New)) return constant(e.constant, e.type);
        }
        if (e instanceof Ast.Literal lit) return literal(lit);
        if (e instanceof Ast.Name n) return name(n);
        if (e instanceof Ast.Select s) return select(s);
        if (e instanceof Ast.Call c) return call(c);
        if (e instanceof Ast.Binary b) return binary(b);
        if (e instanceof Ast.Unary u) return unary(u);
        if (e instanceof Ast.Assign as) return assignExpr(as);
        if (e instanceof Ast.IncDec id) return incDecExpr(id);
        if (e instanceof Ast.Cond c) return condExpr(c);
        if (e instanceof Ast.New n) return newObj(n);
        if (e instanceof Ast.NewArray na) return newArray(na);
        if (e instanceof Ast.ArrayInit ai) return arrayInit(ai, ai.type);
        if (e instanceof Ast.Index ix) return expr(ix.target) + "[" + conv(ix.args.get(0)) + "]";
        if (e instanceof Ast.Cast c) return cast(c);
        if (e instanceof Ast.IsPattern ip) return instanceOf(ip);
        if (e instanceof Ast.Lambda lam) return lambda(lam);
        if (e instanceof Ast.MethodRef mr) return methodRef(mr);
        if (e instanceof Ast.This t) return thisRef(t.outerLevels);
        if (e instanceof Ast.ClassLit cl) return classLit(cl.typeNode.resolved);
        if (e instanceof Ast.SwitchExpr sw) return switchExpr(sw);
        return "nil";
    }

    private String thisRef(int levels) {
        var sb = new StringBuilder("this");
        for (var i = 0; i < levels; i++) sb.append(".__outer");
        return sb.toString();
    }

    String constant(Object c, Type t) {
        t = Type.resolve(t);
        if (c instanceof String s) return Names.quote(s);
        if (c instanceof Boolean b) return b ? "true" : "false";
        if (c instanceof Character ch) {
            if (!t.isPrim() && !t.isUnknown()) return "J.box_char(" + (int) ch + ")";
            return Integer.toString(ch);
        }
        if (c instanceof Long l) {
            if (Math.abs(l) > (1L << 53)) return "J.lconst(" + (l >>> 32) + ", " + (l & 0xFFFFFFFFL) + ")";
            return l < 0 ? "(" + l + ")" : Long.toString(l);
        }
        if (c instanceof Float f) return Names.number((double) f);
        if (c instanceof Double d) return Names.number(d);
        if (c instanceof Number n) {
            var v = n.longValue();
            return v < 0 ? "(" + v + ")" : Long.toString(v);
        }
        return "nil";
    }

    private String literal(Ast.Literal lit) {
        if (lit.kind == Ast.Literal.NULL) return "nil";
        if (lit.constant != null) return constant(lit.constant, lit.type);
        return "nil";
    }

    private String name(Ast.Name n) {
        if (n.sym instanceof LocalSym ls) return ls.lua;
        if (n.sym instanceof FieldSym f) return fieldRef(f, null, n.outerLevels);
        if (n.sym instanceof ClassSym c) return classRef(c);
        return "nil";
    }

    private String fieldRef(FieldSym f, @Nullable String recv, int outerLevels) {
        if (f.template != null) return template(f.template, recv == null ? "nil" : recv, List.of());
        if (f.isStatic()) return staticTable(f.owner) + "." + f.lua;
        return (recv != null ? recv : thisRef(outerLevels)) + "." + f.lua;
    }

    private String staticTable(ClassSym c) {
        if (c.library) return c.lua;
        if (!needsInit(c) || isWithin(c)) return c.lua;
        return "(" + c.lua + ".__ci and " + c.lua + " or " + c.lua + ".__clinit())";
    }

    private boolean isWithin(ClassSym c) {
        return ctx.cls == c;
    }

    private boolean needsInit(ClassSym c) {
        for (var k = c; k != null && !k.library; k = k.superclass == null ? null : k.superclass.classSym()) {
            if (needsOwnInit(k)) return true;
        }
        return false;
    }

    private boolean needsOwnInit(ClassSym c) {
        var cd = c.decl;
        if (cd == null) return false;
        if (c.isEnum()) return true;
        for (var m : cd.members) {
            if (m instanceof Ast.InitBlock ib && ib.isStatic) return true;
            if (m instanceof Ast.FieldDecl fd) {
                for (var d : fd.decls) {
                    var f = d.field;
                    if (f != null && f.isStatic() && d.init != null && !(f.has(Sym.FINAL) && f.constValue != null)) return true;
                }
            }
        }
        return false;
    }

    private String select(Ast.Select s) {
        if ("length".equals(s.sym)) return expr(s.target) + ".n";
        if (s.sym instanceof FieldSym f) {
            if (f.template != null) return template(f.template, "nil", List.of());
            if (f.isStatic()) return staticTable(f.owner) + "." + f.lua;
            if (s.target instanceof Ast.Super) return "this." + f.lua;
            return expr(s.target) + "." + f.lua;
        }
        if (s.sym instanceof ClassSym c) return classRef(c);
        return "nil";
    }

    private String call(Ast.Call c) {
        var m = c.method;
        if (m == null) return "nil";
        var ordered = c.ordered == null ? List.<Expr>of() : c.ordered;
        var target = c.target;
        if (m.decl == null && !m.owner.library && m.owner.kind == Ast.K_RECORD && m.params.isEmpty()) {
            var f = m.owner.fields.get(m.name);
            if (f != null) {
                var recv = target == null ? thisRef(c.outerLevels) : expr(target);
                return recv + "." + f.lua;
            }
        }
        String recv = null;
        var isStatic = m.isStatic();
        var isSuper = target instanceof Ast.Super;
        if (!isStatic) {
            if (target == null) {
                recv = thisRef(c.outerLevels);
            } else if (isSuper) {
                recv = "this";
            } else {
                recv = expr(target);
            }
        } else if (target != null && !(target instanceof Ast.Name n && n.sym instanceof ClassSym) && !(target instanceof Ast.Select s && s.sym instanceof ClassSym)) {
            var t = expr(target);
            if (!isPureCode(t)) pre.add("local _ = " + t + ";");
        }
        var mark = pre.size();
        var args = callArgs(m, ordered, c.varargsCall, Map.of());
        if (recv != null && pre.size() > mark && !isPureCode(recv) && !recv.equals("this")) {
            var t = tmp();
            pre.add(mark, "local " + t + " = " + recv + ";");
            recv = t;
        }
        return invoke(m, recv, args, isSuper, target);
    }

    private String invoke(MethodSym m, @Nullable String recv, List<String> args, boolean isSuper, @Nullable Expr target) {
        return invoke(m, recv, args, isSuper, target, null);
    }

    private String invoke(MethodSym m, @Nullable String recv, List<String> args, boolean isSuper, @Nullable Expr target, @Nullable Type via0) {
        if (m.template != null) return template(m.template, recv == null ? "nil" : recv, args);
        if (m.decl == null && !m.owner.library && m.owner.kind == Ast.K_RECORD && m.params.isEmpty()) {
            var f = m.owner.fields.get(m.name);
            if (f != null && !f.isStatic()) return (recv == null ? "this" : recv) + "." + f.lua;
        }
        var owner = m.owner;
        if (m.isStatic()) {
            var table = owner.library ? owner.lua : staticTable(owner);
            return table + "." + m.lua + "(" + String.join(", ", args) + ")";
        }
        if (recv == null) recv = "this";
        var via = via0 != null ? samInterface(via0) : samReceiver(target);
        if (via != null && types.findSam(via) == m) {
            if (isObjectish(m.owner) || ambiguousSams().contains(via)) {
                var all = new ArrayList<String>();
                all.add(recv);
                all.add(Names.quote(m.lua));
                all.addAll(args);
                return "J.scall(" + String.join(", ", all) + ")";
            }
            return callFn(recv, args);
        }
        if (isSuper) {
            var all = new ArrayList<String>();
            all.add("this");
            all.addAll(args);
            var sup = target == null ? null : Type.resolve(target.type).classSym();
            if (sup != null && sup.library && !sup.isInterface() && (owner.isInterface() || m.isAbstract())) owner = sup;
            return classRef(owner) + "." + m.lua + "(" + String.join(", ", all) + ")";
        }
        if (owner.library && m.direct) {
            var all = new ArrayList<String>();
            all.add(recv);
            all.addAll(args);
            return owner.lua + "." + m.lua + "(" + String.join(", ", all) + ")";
        }
        if (owner.isInterface() && !owner.library && m.has(Sym.DEFAULT) && isLambdaTarget(owner)) {
            var all = new ArrayList<String>();
            all.add(recv);
            all.addAll(args);
            return "J.dcall(" + owner.lua + ", " + Names.quote(m.lua) + ", " + String.join(", ", all) + ")";
        }
        if (!owner.library && recv.equals("this") && (m.has(Sym.PRIVATE) || !isOverridden(m))) {
            var all = new ArrayList<String>();
            all.add(recv);
            all.addAll(args);
            return owner.lua + "." + m.lua + "(" + String.join(", ", all) + ")";
        }
        var r = recv;
        if (!isSimpleRecv(r)) r = "(" + r + ")";
        return r + ":" + m.lua + "(" + String.join(", ", args) + ")";
    }

    private static boolean isSimpleRecv(String r) {
        var s = LuaOut.strip(r);
        for (var i = 0; i < s.length(); i++) {
            var ch = s.charAt(i);
            if (!(Character.isLetterOrDigit(ch) || ch == '_' || ch == '.' || ch == '[' || ch == ']' || ch == '(' || ch == ')' || ch == ':' || ch == ',' || ch == '"')) return false;
        }
        return !s.isEmpty() && !s.startsWith("(") && !s.startsWith("\"");
    }

    private String callFn(String recv, List<String> args) {
        var r = isSimpleRecv(recv) ? recv : "(" + recv + ")";
        return r + "(" + String.join(", ", args) + ")";
    }

    private boolean isLambdaTarget(ClassSym iface) {
        return types.findSam(iface) != null;
    }

    private @Nullable ClassSym samReceiver(@Nullable Expr target) {
        if (target == null) return samInterface(new Type.ClassType(ctx.cls, List.of()));
        return samInterface(target.type);
    }

    private @Nullable ClassSym samInterface(Type t) {
        var r = Type.resolve(t);
        if (r instanceof Type.TypeName tn) r = tn.of;
        var c = types.erasure(r).classSym();
        if (c == null || !c.isInterface() || types.findSam(c) == null) return null;
        return c;
    }

    private static boolean isObjectish(ClassSym iface) {
        return switch (iface.fullName) {
            case "java.lang.Iterable", "java.lang.AutoCloseable", "java.io.Closeable", "java.io.Flushable",
                 "java.lang.Readable", "java.lang.Comparable" -> true;
            default -> false;
        };
    }

    private @Nullable Set<ClassSym> ambiguous;

    private Set<ClassSym> ambiguousSams() {
        if (ambiguous != null) return ambiguous;
        var result = new HashSet<ClassSym>();
        for (var c : a.classes) {
            if (c.isInterface()) continue;
            var found = new ArrayList<ClassSym>();
            var methods = new HashSet<String>();
            for (var st : types.allSupertypes(new Type.ClassType(c, List.of()))) {
                if (!st.sym.isInterface()) continue;
                var sam = types.findSam(st.sym);
                if (sam == null || isObjectish(sam.owner)) continue;
                found.add(st.sym);
                methods.add(sam.lua);
            }
            if (methods.size() > 1) result.addAll(found);
        }
        ambiguous = result;
        return result;
    }

    private final Map<MethodSym, Boolean> overriddenCache = new java.util.IdentityHashMap<>();

    private boolean isOverridden(MethodSym m) {
        var cached = overriddenCache.get(m);
        if (cached != null) return cached;
        var r = isOverridden0(m);
        overriddenCache.put(m, r);
        return r;
    }

    private boolean isOverridden0(MethodSym m) {
        if (m.has(Sym.FINAL) || m.owner.has(Sym.FINAL)) return false;
        if (m.isAbstract()) return true;
        for (var c : a.classes) {
            if (c == m.owner) continue;
            if (!types.isSubclass(c, m.owner)) continue;
            for (var o : c.methodsNamed(m.name)) {
                if (o.overrides.contains(m)) return true;
            }
        }
        return false;
    }

    private List<String> callArgs(MethodSym m, List<? extends @Nullable Expr> ordered, boolean varargs, Map<Type.TypeVar, Type> map) {
        var n = m.params.size();
        if (!varargs) return operands(ordered, null);
        var fixed = ordered.subList(0, Math.min(n - 1, ordered.size()));
        var rest = ordered.subList(Math.min(n - 1, ordered.size()), ordered.size());
        var all = new ArrayList<@Nullable Expr>(fixed);
        all.addAll(rest);
        var codes = operands(all, null);
        var out = new ArrayList<>(codes.subList(0, fixed.size()));
        var restCodes = codes.subList(fixed.size(), codes.size());
        var at = Type.resolve(m.params.get(n - 1));
        out.add(arrayLiteral(arrayTag(at), restCodes));
        return out;
    }

    private String arrayLiteral(String tag, List<String> elems) {
        var sb = new StringBuilder("J.arr(").append(Names.quote(tag)).append(", {");
        for (var i = 0; i < elems.size(); i++) {
            if (i == 0) sb.append("[0] = ");
            if (i > 0) sb.append(", ");
            sb.append(elems.get(i));
        }
        sb.append("}, ").append(elems.size()).append(')');
        return sb.toString();
    }

    String arrayTag(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.ArrayType at) return "[" + elemTag(at.elem);
        return "[Ljava.lang.Object;";
    }

    private String elemTag(Type t) {
        t = types.erasure(Type.resolve(t));
        if (t instanceof Type.ArrayType at) return "[" + elemTag(at.elem);
        if (t instanceof Type.Prim p) {
            return switch (p.tag) {
                case Type.T_INT -> "I";
                case Type.T_LONG -> "J";
                case Type.T_DOUBLE -> "D";
                case Type.T_FLOAT -> "F";
                case Type.T_SHORT -> "S";
                case Type.T_BYTE -> "B";
                case Type.T_CHAR -> "C";
                default -> "Z";
            };
        }
        if (t instanceof Type.ClassType ct) return "L" + ct.sym.binaryName + ";";
        return "Ljava.lang.Object;";
    }

    String typeTag(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim) return elemTag(t);
        if (t instanceof Type.ArrayType) return "[";
        return "L";
    }

    private String template(String tpl, String recv, List<String> args) {
        var counts = new int[args.size() + 1];
        {
            var i = 0;
            for (; i < tpl.length(); i++) {
                if (tpl.charAt(i) == '$' && i + 1 < tpl.length() && Character.isDigit(tpl.charAt(i + 1))) {
                    var j = i + 1;
                    while (j < tpl.length() && Character.isDigit(tpl.charAt(j))) j++;
                    var k = Integer.parseInt(tpl.substring(i + 1, j));
                    if (k <= args.size()) counts[k]++;
                    i = j - 1;
                }
            }
        }
        var values = new ArrayList<String>();
        values.add(recv);
        values.addAll(args);
        for (var k = 0; k < values.size(); k++) {
            var v = values.get(k);
            var used = k < counts.length ? counts[k] : 0;
            if (k == 0) {
                var uses = 0;
                for (var i = 0; i + 1 < tpl.length(); i++) {
                    if (tpl.charAt(i) == '$' && tpl.charAt(i + 1) == '0' && (i + 2 >= tpl.length() || !Character.isDigit(tpl.charAt(i + 2)))) uses++;
                }
                used = uses;
            }
            if (used > 1 && !isPureCode(v) && !isLocalName(v)) {
                var t = tmp();
                pre.add("local " + t + " = " + v + ";");
                values.set(k, t);
            } else if (used == 0 && !isPureCode(v) && k > 0 || used == 0 && k == 0 && !v.equals("nil") && !isPureCode(v) && !isLocalName(v)) {
                pre.add("local _ = " + v + ";");
            }
        }
        var sb = new StringBuilder();
        {
            var i = 0;
            for (; i < tpl.length(); i++) {
                var ch = tpl.charAt(i);
                if (ch == '$' && i + 1 < tpl.length() && Character.isDigit(tpl.charAt(i + 1))) {
                    var j = i + 1;
                    while (j < tpl.length() && Character.isDigit(tpl.charAt(j))) j++;
                    var k = Integer.parseInt(tpl.substring(i + 1, j));
                    sb.append(k < values.size() ? values.get(k) : "nil");
                    i = j - 1;
                    continue;
                }
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private static boolean isLocalName(String v) {
        var s = LuaOut.strip(v);
        if (s.isEmpty() || !(Character.isLetter(s.charAt(0)) || s.charAt(0) == '_')) return false;
        for (var i = 0; i < s.length(); i++) {
            var ch = s.charAt(i);
            if (!Character.isLetterOrDigit(ch) && ch != '_') return false;
        }
        return true;
    }

    private String newObj(Ast.New n) {
        var ctor = n.ctor;
        var t = Type.resolve(n.type);
        var cls = t.classSym();
        if (cls == null) return "nil";
        var ordered = n.ordered == null ? List.<Expr>of() : n.ordered;
        if (n.anon != null) {
            var setup = localClassDef(cls, n.anon);
            pre.add(setup);
            var args = new ArrayList<String>();
            if (ctor != null) args.addAll(callArgs(ctor, ordered, n.varargsCall, Map.of()));
            var outer = cls.hasOuterThis ? "this" : null;
            var obj = alloc(cls, outer);
            var sup = cls.superclass == null ? null : cls.superclass.classSym();
            if (sup != null && !sup.isInterface() && sup != a.objectSym && ctor != null) {
                var tv = tmp();
                pre.add("local " + tv + " = " + obj + "; " + classRef(sup) + "." + ctor.lua + "(" + tv + (args.isEmpty() ? "" : ", " + String.join(", ", args)) + "); " + cls.lua + ".__iinit(" + tv + ");");
                return tv;
            }
            return cls.lua + ".__iinit(" + obj + ")";
        }
        if (ctor == null) return "nil";
        var args = callArgs(ctor, ordered, n.varargsCall, Map.of());
        if (ctor.template != null) return template(ctor.template, "nil", args);
        if (cls.library) {
            return cls.lua + "." + ctor.lua + "(setmetatable({}, " + cls.lua + ")" + (args.isEmpty() ? "" : ", " + String.join(", ", args)) + ")";
        }
        String outer = null;
        if (cls.hasOuterThis) {
            if (n.outer != null) {
                outer = expr(n.outer);
            } else {
                outer = outerFor(cls);
            }
        }
        var table = staticTable(cls);
        var obj = (table.equals(cls.lua) ? cls.lua : table) + ".__alloc(" + (outer == null ? "" : outer) + ")";
        return cls.lua + "." + ctor.lua + "(" + obj + (args.isEmpty() ? "" : ", " + String.join(", ", args)) + ")";
    }

    private String outerFor(ClassSym inner) {
        var target = inner.outer;
        if (inner.isLocal || inner.isAnonymous) return "this";
        var levels = 0;
        for (var c = ctx.cls; c != null; c = c.outer) {
            if (target != null && types.isSubclass(c, target)) return thisRef(levels);
            levels++;
        }
        return "this";
    }

    private String newArray(Ast.NewArray na) {
        var t = Type.resolve(na.type);
        if (na.init != null) return arrayInit(na.init, t);
        var dims = new ArrayList<Expr>(na.dims);
        var codes = operands(dims, null);
        var elem = t;
        for (var i = 0; i < na.dims.size(); i++) elem = elem instanceof Type.ArrayType at ? at.elem : elem;
        var dv = defaultValue(elem);
        if (codes.size() == 1) return "J.newarr(" + Names.quote(arrayTag(t)) + ", " + codes.get(0) + ", " + dv + ")";
        return "J.newarrN(" + Names.quote(arrayTag(t)) + ", {" + String.join(", ", codes) + "}, " + dv + ")";
    }

    private String arrayInit(Ast.ArrayInit ai, Type t) {
        t = Type.resolve(t);
        var elem = t instanceof Type.ArrayType at ? at.elem : Type.UNKNOWN;
        var codes = new ArrayList<String>();
        var exprs = new ArrayList<@Nullable Expr>();
        for (var e : ai.elems) exprs.add(e);
        var mark = pre.size();
        for (var i = 0; i < exprs.size(); i++) {
            var e = exprs.get(i);
            if (e == null) continue;
            var m2 = pre.size();
            var code = e instanceof Ast.ArrayInit inner ? arrayInit(inner, elem) : conv(e);
            if (pre.size() > m2) {
                for (var j = 0; j < codes.size(); j++) {
                    if (!isPureCode(codes.get(j))) {
                        var tv = tmp();
                        pre.add(m2, "local " + tv + " = " + codes.get(j) + ";");
                        codes.set(j, tv);
                    }
                }
            }
            codes.add(code);
        }
        if (mark < 0) return "nil";
        return arrayLiteral(arrayTag(t), codes);
    }

    private String binary(Ast.Binary b) {
        var op = b.op;
        if (op.equals("&&") || op.equals("||")) return logical(b);
        var opType = Type.resolve(b.opType);
        if (op.equals("+") && ex.isString(opType)) return concat(b);
        if (opType.isUnknown()) return dynamicBinary(b);
        if (op.equals("==") || op.equals("!=")) return equality(b, opType);
        var ops = operands(List.of(b.left, b.right), null);
        var l = ops.get(0);
        var r = ops.get(1);
        if (opType.isPrim(Type.T_BOOLEAN)) {
            return switch (op) {
                case "&" -> "(" + l + " and " + r + ")";
                case "|" -> "(" + l + " or " + r + ")";
                case "^" -> "(" + l + " ~= " + r + ")";
                default -> "nil";
            };
        }
        var tag = opType.tag();
        switch (op) {
            case "<", ">", "<=", ">=":
                return "(" + intWrap(b.left, l) + " " + op + " " + intWrap(b.right, r) + ")";
            default:
                break;
        }
        if (tag == Type.T_INT) return intBinary(b, op, l, r);
        if (tag == Type.T_LONG) return longBinary(op, l, r);
        var floatOp = tag == Type.T_FLOAT;
        String res = switch (op) {
            case "+" -> "(" + l + " + " + r + ")";
            case "-" -> "(" + l + " - " + r + ")";
            case "*" -> "(" + l + " * " + r + ")";
            case "/" -> "(" + l + " / " + r + ")";
            case "%" -> "J.dmod(" + l + ", " + r + ")";
            default -> "nil";
        };
        return floatOp ? "J.fround(" + res + ")" : res;
    }

    private String intBinary(Ast.Binary b, String op, String l, String r) {
        return switch (op) {
            case "+" -> "J.w(" + sumOperand(b.left, l) + " + " + r + ")";
            case "-" -> "J.w(" + sumOperand(b.left, l) + " - " + r + ")";
            case "*" -> smallConst(b.left) || smallConst(b.right) ? "J.w(" + l + " * " + r + ")" : "J.imul(" + l + ", " + r + ")";
            case "/" -> "J.idiv(" + l + ", " + r + ")";
            case "%" -> "J.imod(" + l + ", " + r + ")";
            case "&" -> "J.band(" + l + ", " + r + ")";
            case "|" -> "J.bor(" + l + ", " + r + ")";
            case "^" -> "J.bxor(" + l + ", " + r + ")";
            case "<<" -> "J.shl(" + l + ", " + r + ")";
            case ">>" -> "J.shr(" + l + ", " + r + ")";
            case ">>>" -> "J.ushr(" + l + ", " + r + ")";
            default -> "nil";
        };
    }

    private static String sumOperand(Expr left, String code) {
        if (!(left instanceof Ast.Binary lb) || !(lb.op.equals("+") || lb.op.equals("-")) || left.target != null) return code;
        if (!Type.resolve(lb.opType).isPrim(Type.T_INT) || !code.startsWith("J.w(") || !code.endsWith(")")) return code;
        var depth = 0;
        for (var i = 3; i < code.length(); i++) {
            var ch = code.charAt(i);
            if (ch == '"' || ch == '\'') return code;
            if (ch == '(') depth++;
            if (ch == ')' && --depth == 0 && i != code.length() - 1) return code;
        }
        return code.substring(4, code.length() - 1);
    }

    private static boolean smallConst(Expr e) {
        return e.constant instanceof Integer i && Math.abs((long) i) <= (1 << 21) || e.constant instanceof Character;
    }

    private String intWrap(Expr e, String code) {
        return code;
    }

    String intExpr(Expr e) {
        return conv(e);
    }

    private String longBinary(String op, String l, String r) {
        return switch (op) {
            case "+" -> "J.ladd(" + l + ", " + r + ")";
            case "-" -> "J.lsub(" + l + ", " + r + ")";
            case "*" -> "J.lmul(" + l + ", " + r + ")";
            case "/" -> "J.ldiv(" + l + ", " + r + ")";
            case "%" -> "J.lmod(" + l + ", " + r + ")";
            case "&" -> "J.land(" + l + ", " + r + ")";
            case "|" -> "J.lor(" + l + ", " + r + ")";
            case "^" -> "J.lxor(" + l + ", " + r + ")";
            case "<<" -> "J.lshl(" + l + ", " + r + ")";
            case ">>" -> "J.lshr(" + l + ", " + r + ")";
            case ">>>" -> "J.lushr(" + l + ", " + r + ")";
            default -> "nil";
        };
    }

    private String dynamicBinary(Ast.Binary b) {
        var ops = operands(List.of(b.left, b.right), null);
        return switch (b.op) {
            case "==" -> "(" + ops.get(0) + " == " + ops.get(1) + ")";
            case "!=" -> "(" + ops.get(0) + " ~= " + ops.get(1) + ")";
            default -> "J.dyn(" + Names.quote(b.op) + ", " + ops.get(0) + ", " + ops.get(1) + ")";
        };
    }

    private String equality(Ast.Binary b, Type opType) {
        var ops = operands(List.of(b.left, b.right), null);
        var l = ops.get(0);
        var r = ops.get(1);
        var eq = b.op.equals("==");
        if (opType.isPrim()) return "(" + l + (eq ? " == " : " ~= ") + r + ")";
        var lt = Type.resolve(b.left.type);
        var rt = Type.resolve(b.right.type);
        if (ex.isString(lt) && ex.isString(rt) && ex.stringsDiffer(b.left, b.right)) {
            var code = eq ? "false" : "true";
            if (!isPureCode(l) && !isLocalName(l)) pre.add("local _ = " + l + ";");
            if (!isPureCode(r) && !isLocalName(r)) pre.add("local _ = " + r + ";");
            return code;
        }
        if (isBoxedNumeric(lt) && isBoxedNumeric(rt)) return (eq ? "" : "not ") + "J.boxeq(" + l + ", " + r + ")";
        return "(" + l + (eq ? " == " : " ~= ") + r + ")";
    }

    private boolean isBoxedNumeric(Type t) {
        var c = Type.resolve(t).classSym();
        if (c == null) return false;
        var n = c.fullName;
        return n.equals("java.lang.Integer") || n.equals("java.lang.Long") || n.equals("java.lang.Short") || n.equals("java.lang.Byte") || n.equals("java.lang.Character");
    }

    private String logical(Ast.Binary b) {
        var and = b.op.equals("&&");
        var l = conv(b.left);
        var mark = pre.size();
        var r = conv(b.right);
        if (pre.size() == mark) return "(" + l + (and ? " and " : " or ") + r + ")";
        var rightPre = new ArrayList<>(pre.subList(mark, pre.size()));
        while (pre.size() > mark) pre.remove(pre.size() - 1);
        var t = tmp();
        pre.add("local " + t + " = " + l + "; if " + (and ? "" : "not ") + t + " then " + String.join(" ", rightPre) + " " + t + " = " + r + " end");
        return t;
    }

    private String concat(Ast.Binary b) {
        var parts = new ArrayList<Expr>();
        flattenConcat(b, parts);
        var codes = operands(parts, null);
        var many = parts.size() > 60;
        var sb = new StringBuilder(many ? "table.concat({" : "(");
        for (var i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(many ? ", " : " .. ");
            sb.append(toStr(codes.get(i), parts.get(i)));
        }
        return sb.append(many ? "})" : ")").toString();
    }

    private void flattenConcat(Expr e, List<Expr> parts) {
        if (e instanceof Ast.Binary b && b.op.equals("+") && ex.isString(Type.resolve(b.opType)) && e.constant == null && !e.parens) {
            flattenConcat(b.left, parts);
            parts.add(b.right);
            return;
        }
        if (e instanceof Ast.Binary b && b.op.equals("+") && ex.isString(Type.resolve(b.opType)) && e.constant == null) {
            flattenConcat(b.left, parts);
            parts.add(b.right);
            return;
        }
        parts.add(e);
    }

    private String toStr(String code, Expr e) {
        var t = Type.resolve(e.type);
        if (e.constant instanceof String s) return Names.quote(s);
        if (e.constant != null) return Names.quote(JavaExprs.constString(e.constant instanceof Character ch ? String.valueOf(ch) : e.constant));
        return toStr(code, t);
    }

    String toStr(String code, Type t) {
        if (t instanceof Type.Prim p) {
            return switch (p.tag) {
                case Type.T_INT, Type.T_SHORT, Type.T_BYTE -> code;
                case Type.T_LONG -> "J.ltostr(" + code + ")";
                case Type.T_DOUBLE -> "J.dtostr(" + code + ")";
                case Type.T_FLOAT -> "J.ftostr(" + code + ")";
                case Type.T_CHAR -> "J.chr(" + code + ")";
                case Type.T_BOOLEAN -> "tostring(" + code + ")";
                default -> "tostring(" + code + ")";
            };
        }
        if (t == Type.NULL) return "\"null\"";
        if (ex.isString(t)) return isPureCode(code) && !code.equals("nil") ? code : "(" + code + " or \"null\")";
        return "J.tostr(" + code + ")";
    }

    private String unary(Ast.Unary u) {
        var v = conv(u.operand);
        var t = Type.resolve(u.type);
        switch (u.op) {
            case "!":
                return "not " + paren(v);
            case "~":
                return t.isPrim(Type.T_LONG) ? "J.lnot(" + v + ")" : "J.bnot(" + v + ")";
            case "+":
                return v;
            default:
                if (t.isPrim(Type.T_INT)) return "J.w(0 - " + v + ")";
                if (t.isPrim(Type.T_LONG)) return "J.lneg(" + v + ")";
                return "(-" + paren(v) + ")";
        }
    }

    private static String paren(String s) {
        return "(" + s + ")";
    }

    private final class LValue {
        String read = "nil";
        String write = "";
        Type type = Type.UNKNOWN;

        String set(String value) {
            return write.replace("\u0003", value);
        }
    }

    private LValue lvalue(Expr target, boolean needRead) {
        return lvalue(target, needRead, false);
    }

    private static boolean mayChange(Expr e) {
        var found = new boolean[1];
        new AstWalk() {
            @Override
            void expr(Expr x) {
                if (found[0] || x instanceof Ast.Lambda) return;
                if (x instanceof Ast.Assign || x instanceof Ast.IncDec || x instanceof Ast.Call || x instanceof Ast.New) {
                    found[0] = true;
                    return;
                }
                super.expr(x);
            }
        }.expr(e);
        return found[0];
    }

    private LValue lvalue(Expr target, boolean needRead, boolean keep) {
        var lv = new LValue();
        lv.type = Type.resolve(target.type);
        if (target instanceof Ast.Name n) {
            var code = name(n);
            lv.read = code;
            lv.write = code + " = \u0003";
            if (n.sym instanceof FieldSym f && f.isStatic() && !f.owner.library && needsInit(f.owner) && !isWithin(f.owner)) {
                var t = tmp();
                pre.add("local " + t + " = " + staticTable(f.owner) + ";");
                lv.read = t + "." + f.lua;
                lv.write = t + "." + f.lua + " = \u0003";
            } else if (n.sym instanceof FieldSym f && !f.isStatic() && needRead) {
                lv.read = code;
            }
            return lv;
        }
        if (target instanceof Ast.Select s && s.sym instanceof FieldSym f) {
            if (f.isStatic()) {
                var table = staticTable(f.owner);
                if (!table.equals(f.owner.lua)) {
                    var t = tmp();
                    pre.add("local " + t + " = " + table + ";");
                    table = t;
                }
                lv.read = table + "." + f.lua;
                lv.write = table + "." + f.lua + " = \u0003";
                return lv;
            }
            var obj = s.target instanceof Ast.Super ? "this" : expr(s.target);
            if ((keep || !isLocalName(obj)) && !obj.equals("this")) {
                var t = tmp();
                pre.add("local " + t + " = " + obj + ";");
                obj = t;
            }
            lv.read = obj + "." + f.lua;
            lv.write = obj + "." + f.lua + " = \u0003";
            return lv;
        }
        if (target instanceof Ast.Index ix) {
            var arr = expr(ix.target);
            var idx = conv(ix.args.get(0));
            if (keep || !isLocalName(arr)) {
                var t = tmp();
                pre.add("local " + t + " = " + arr + ";");
                arr = t;
            }
            if (keep && !isNumberLiteral(idx) || !isPureCode(idx) && !isLocalName(idx)) {
                var t = tmp();
                pre.add("local " + t + " = " + idx + ";");
                idx = t;
            }
            lv.read = arr + "[" + idx + "]";
            lv.write = arr + "[" + idx + "] = \u0003";
            return lv;
        }
        return lv;
    }

    private String assignStmt(Ast.Assign as) {
        var keep = mayChange(as.value);
        if (as.op.equals("=")) {
            var lv = lvalue(as.targetExpr, false, keep && !(as.targetExpr instanceof Ast.Name));
            var value = conv(as.value);
            return lv.set(value);
        }
        var lv = keptCurrent(lvalue(as.targetExpr, true, keep), keep);
        var value = compound(as, lv);
        return lv.set(value);
    }

    private LValue keptCurrent(LValue lv, boolean keep) {
        if (!keep) return lv;
        var t = tmp();
        pre.add("local " + t + " = " + lv.read + ";");
        return lvWith(lv, t);
    }

    private static boolean isNumberLiteral(String code) {
        var c = LuaOut.strip(code).trim();
        try {
            Double.parseDouble(c);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String compound(Ast.Assign as, LValue lv) {
        var op = as.op.substring(0, as.op.length() - 1);
        var tt = lv.type;
        var opType = Type.resolve(as.opType);
        var cur = lv.read;
        if (ex.isString(opType)) {
            var v = expr(as.value);
            return "(" + toStr(cur, tt) + " .. " + toStr(v, as.value) + ")";
        }
        var curV = convert(cur, tt, opType);
        var v = conv(as.value);
        String res;
        if (opType.isPrim(Type.T_BOOLEAN)) {
            res = switch (op) {
                case "&" -> "(" + curV + " and " + v + ")";
                case "|" -> "(" + curV + " or " + v + ")";
                default -> "(" + curV + " ~= " + v + ")";
            };
        } else if (opType.isPrim(Type.T_INT)) {
            res = intBinary(fakeBinary(as), op, curV, v);
        } else if (opType.isPrim(Type.T_LONG)) {
            res = longBinary(op, curV, v);
        } else {
            res = switch (op) {
                case "+" -> "(" + curV + " + " + v + ")";
                case "-" -> "(" + curV + " - " + v + ")";
                case "*" -> "(" + curV + " * " + v + ")";
                case "/" -> "(" + curV + " / " + v + ")";
                case "%" -> "J.dmod(" + curV + ", " + v + ")";
                default -> "nil";
            };
            if (opType.isPrim(Type.T_FLOAT)) res = "J.fround(" + res + ")";
        }
        return convert(res, opType, tt);
    }

    private Ast.Binary fakeBinary(Ast.Assign as) {
        var b = new Ast.Binary(as.op.substring(0, as.op.length() - 1), as.targetExpr, as.value);
        b.opType = as.opType;
        return b;
    }

    private String assignExpr(Ast.Assign as) {
        var keep = mayChange(as.value);
        var lv = lvalue(as.targetExpr, true, keep && !(as.op.equals("=") && as.targetExpr instanceof Ast.Name));
        if (!as.op.equals("=")) lv = keptCurrent(lv, keep);
        String value = as.op.equals("=") ? conv(as.value) : compound(as, lv);
        var t = tmp();
        pre.add("local " + t + " = " + value + "; " + lv.set(t) + ";");
        return t;
    }

    private String incDecStmt(Ast.IncDec id) {
        var lv = lvalue(id.target, true);
        return lv.set(stepped(lv, id.inc));
    }

    private String stepped(LValue lv, boolean inc) {
        var t = lv.type;
        var p = ex.primOf(t);
        if (p == null) return lv.read;
        var cur = convert(lv.read, t, p);
        String res = switch (p.tag) {
            case Type.T_INT -> "J.w(" + cur + (inc ? " + 1)" : " - 1)");
            case Type.T_LONG -> (inc ? "J.ladd(" : "J.lsub(") + cur + ", 1)";
            case Type.T_SHORT -> "J.i2s(" + cur + (inc ? " + 1)" : " - 1)");
            case Type.T_BYTE -> "J.i2b(" + cur + (inc ? " + 1)" : " - 1)");
            case Type.T_CHAR -> "J.i2c(" + cur + (inc ? " + 1)" : " - 1)");
            case Type.T_FLOAT -> "J.fround(" + cur + (inc ? " + 1)" : " - 1)");
            default -> "(" + cur + (inc ? " + 1)" : " - 1)");
        };
        return convert(res, p, t);
    }

    private String incDecExpr(Ast.IncDec id) {
        var lv = lvalue(id.target, true);
        var t = tmp();
        if (id.prefix) {
            pre.add("local " + t + " = " + stepped(lv, id.inc) + "; " + lv.set(t) + ";");
        } else {
            pre.add("local " + t + " = " + lv.read + "; " + lv.set(stepped(lvWith(lv, t), id.inc)) + ";");
        }
        return t;
    }

    private LValue lvWith(LValue lv, String read) {
        var n = new LValue();
        n.read = read;
        n.write = lv.write;
        n.type = lv.type;
        return n;
    }

    private String condExpr(Ast.Cond c) {
        if (inlineCond(c)) {
            var ops = operands(List.of(c.cond, c.a, c.b), null);
            return "(" + ops.get(0) + " and " + ops.get(1) + " or " + ops.get(2) + ")";
        }
        var cnd = conv(c.cond);
        var t = tmp();
        var savePre = pre;
        pre = new ArrayList<>();
        var x = conv(c.a);
        var xp = pre;
        pre = new ArrayList<>();
        var y = conv(c.b);
        var yp = pre;
        pre = savePre;
        pre.add("local " + t + "; if " + cnd + " then " + String.join(" ", xp) + " " + t + " = " + x + " else " + String.join(" ", yp) + " " + t + " = " + y + " end");
        return t;
    }

    private String switchExpr(Ast.SwitchExpr sw) {
        var result = tmp();
        var t = pushLoop(null, false, false);
        t.result = result;
        var sel = tmp();
        var savePre = pre;
        pre = new ArrayList<>();
        var s = conv(sw.selector);
        var selPre = pre;
        pre = new ArrayList<>();
        var st = Type.resolve(sw.selector.type);
        var body = switchArrow(sw.cases, sel, st, true, result, t);
        var bodyPre = pre;
        pre = savePre;
        popLoop();
        pre.add("local " + result + "; " + String.join(" ", selPre) + " repeat local " + sel + " = " + s + "; " + String.join(" ", bodyPre) + " " + body + " until true ::" + t.brk + "::");
        return result;
    }

    private String cast(Ast.Cast c) {
        var to = Type.resolve(c.type);
        var from = Type.resolve(c.expr.type);
        var v = expr(c.expr);
        if (c.expr instanceof Ast.Lambda || c.expr instanceof Ast.MethodRef) return v;
        if (to.isPrim() || from.isPrim()) return convert(v, from, to);
        if (from == Type.NULL || types.isSubtype(from, to) && !from.isUnknown()) return v;
        var erased = types.erasure(to);
        if (to instanceof Type.TypeVar) return v;
        if (erased instanceof Type.ArrayType) return "J.castarr(" + v + ", " + Names.quote(arrayTag(erased)) + ")";
        var cls = erased.classSym();
        if (cls == null) return v;
        return "J.cast(" + v + ", " + classRef(cls) + ")";
    }

    private String isaTest(String v, Type t) {
        t = types.erasure(Type.resolve(t));
        if (t instanceof Type.ArrayType) return "J.isarr(" + v + ", " + Names.quote(arrayTag(t)) + ")";
        var cls = t.classSym();
        if (cls == null) return "true";
        return "J.isa(" + v + ", " + classRef(cls) + ")";
    }

    private String instanceOf(Ast.IsPattern ip) {
        var v = expr(ip.expr);
        var pat = ip.pattern;
        if (pat instanceof Ast.TypePat tp && tp.sym == null) return isaTest(v, tp.type);
        var t = tmp();
        var m = tmp();
        var binds = new StringBuilder();
        var test = patternTest(t, pat, binds);
        var assigns = binds.toString().replace("local ", "");
        pre.add("local " + t + " = " + v + "; local " + m + " = " + test + "; if " + m + " then " + assigns + " end");
        return m;
    }

    private String classLit(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim p) return "J.primClass(" + Names.quote(p.name) + ")";
        if (t instanceof Type.ArrayType) return "J.arrClass(" + Names.quote(arrayTag(t)) + ")";
        var c = t.classSym();
        if (c == null) return "nil";
        if (c.library) return "J.classOf(" + classRef(c) + ", " + Names.quote(c.fullName) + ")";
        return "J.classOf(" + classRef(c) + ")";
    }

    String convert(String code, Type from, Type to) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (Type.same(from, to) || to.isUnknown() || from.isUnknown() || to.isVoid()) return code;
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp) return primConvert(code, fp, tp);
        if (from instanceof Type.Prim fp) {
            var target = ex.unboxed(to);
            var boxAs = target != null ? target : fp;
            var v = target != null && target != fp ? primConvert(code, fp, target) : code;
            return box(v, boxAs);
        }
        if (to instanceof Type.Prim tp) {
            var u = ex.unboxed(from);
            if (u == null) return unboxDynamic(code, tp);
            return primConvert(unbox(code, u), u, tp);
        }
        return code;
    }

    private String box(String code, Type.Prim p) {
        return switch (p.tag) {
            case Type.T_INT, Type.T_BOOLEAN -> code;
            case Type.T_LONG -> "J.box_long(" + code + ")";
            case Type.T_DOUBLE -> "J.box_double(" + code + ")";
            case Type.T_FLOAT -> "J.box_float(" + code + ")";
            case Type.T_SHORT -> "J.box_short(" + code + ")";
            case Type.T_BYTE -> "J.box_byte(" + code + ")";
            case Type.T_CHAR -> "J.box_char(" + code + ")";
            default -> code;
        };
    }

    private String unbox(String code, Type.Prim p) {
        return switch (p.tag) {
            case Type.T_INT -> "J.ni(" + code + ")";
            case Type.T_BOOLEAN -> "J.nb(" + code + ")";
            default -> (isSimpleRecv(code) ? code : "(" + code + ")") + ".v";
        };
    }

    private String unboxDynamic(String code, Type.Prim p) {
        return "J.unbox(" + code + ", " + Names.quote(p.name) + ")";
    }

    private String primConvert(String code, Type.Prim from, Type.Prim to) {
        if (from == to) return code;
        var f = from.tag;
        var t = to.tag;
        switch (t) {
            case Type.T_DOUBLE:
                return f == Type.T_LONG ? "J.l2d(" + code + ")" : code;
            case Type.T_FLOAT:
                if (f == Type.T_LONG) return "J.fround(J.l2d(" + code + "))";
                if (f == Type.T_DOUBLE || f == Type.T_INT) return "J.fround(" + code + ")";
                return code;
            case Type.T_LONG:
                if (f == Type.T_DOUBLE || f == Type.T_FLOAT) return "J.d2l(" + code + ")";
                return code;
            case Type.T_INT:
                if (f == Type.T_LONG) return "J.l2i(" + code + ")";
                if (f == Type.T_DOUBLE || f == Type.T_FLOAT) return "J.d2i(" + code + ")";
                return code;
            case Type.T_SHORT:
                if (f == Type.T_BYTE) return code;
                return "J.i2s(" + toInt(code, f) + ")";
            case Type.T_BYTE:
                return "J.i2b(" + toInt(code, f) + ")";
            case Type.T_CHAR:
                return "J.i2c(" + toInt(code, f) + ")";
            default:
                return code;
        }
    }

    private static String toInt(String code, int fromTag) {
        if (fromTag == Type.T_LONG) return "J.l2i(" + code + ")";
        if (fromTag == Type.T_DOUBLE || fromTag == Type.T_FLOAT) return "J.d2i(" + code + ")";
        return code;
    }

    private String lambda(Ast.Lambda lam) {
        var sam = lam.sam;
        var save = ctx;
        var javaName = lambdaName(save);
        ctx = new Ctx(save, false, save.cls, false, save.isStatic, javaName);
        fname(lam.line, javaName);
        var params = new ArrayList<String>();
        var prologue = new StringBuilder();
        for (var i = 0; i < lam.params.size(); i++) {
            var p = lam.params.get(i);
            var local = p.sym;
            var name = local == null ? Names.lua(p.name) : local.lua;
            params.add(name);
            if (local != null && sam != null && i < sam.params.size()) {
                var erased = types.erasure(sam.params.get(i));
                var conv = convert(name, erased, local.type);
                if (!conv.equals(name)) prologue.append(name).append(" = ").append(conv).append("; ");
            }
        }
        var savePre = pre;
        pre = new ArrayList<>();
        String body;
        var ret = sam == null ? Type.UNKNOWN : types.erasure(sam.ret);
        if (lam.exprBody != null) {
            var e = lam.exprBody;
            if (sam != null && sam.ret.isVoid()) {
                body = stmt(exprStmtAt(e));
            } else {
                var v = conv(e);
                var r = convert(v, e.target != null ? e.target : e.type, ret);
                body = String.join(" ", pre) + " return (" + r + ")";
            }
        } else if (lam.blockBody != null) {
            ctx.lambdaRet = ret;
            body = block(lam.blockBody) + LuaOut.at(lam.blockBody.endLine);
        } else {
            body = "";
        }
        pre = savePre;
        ctx = save;
        var step = isLeaf(lam.blockBody, lam.exprBody) ? "" : STEP;
        return "function(" + String.join(", ", params) + ") " + spillTable(lam.info) + step + prologue + body + " end";
    }

    private boolean isLeaf(@Nullable Stmt block, @Nullable Expr exprBody) {
        var bad = new boolean[1];
        var w = new AstWalk() {
            @Override
            void stmt(Stmt s) {
                if (bad[0]) return;
                if (!leafStmt(s)) {
                    bad[0] = true;
                    return;
                }
                super.stmt(s);
            }

            @Override
            void expr(Expr e) {
                if (bad[0] || e instanceof Ast.Lambda) return;
                if (!leafExpr(e)) {
                    bad[0] = true;
                    return;
                }
                super.expr(e);
            }

            @Override
            void caseNode(Ast.Case c) {
                for (var l : c.labels) {
                    if (l instanceof Ast.RecordPat) bad[0] = true;
                }
                super.caseNode(c);
            }
        };
        if (block != null) w.stmt(block);
        if (exprBody != null) w.expr(exprBody);
        return !bad[0];
    }

    private boolean ctorArgsLeaf(Ast.@Nullable Block body) {
        if (body == null || body.stmts.isEmpty() || !(body.stmts.get(0) instanceof Ast.CtorCall cc)) return true;
        for (var arg : cc.args) {
            if (!isLeaf(null, arg.expr)) return false;
        }
        return true;
    }

    private static boolean leafStmt(Stmt s) {
        if (s instanceof Ast.ForEach fe) return fe.iterKind == 0;
        if (s instanceof Ast.Try t) return t.resources.isEmpty();
        return s instanceof Ast.Block || s instanceof Ast.LocalVar || s instanceof Ast.ExprStmt || s instanceof Ast.If
            || s instanceof Ast.While || s instanceof Ast.DoWhile || s instanceof Ast.For || s instanceof Ast.Return
            || s instanceof Ast.Break || s instanceof Ast.Continue || s instanceof Ast.Empty || s instanceof Ast.Labeled
            || s instanceof Ast.Throw || s instanceof Ast.Switch || s instanceof Ast.Yield || s instanceof Ast.CtorCall;
    }

    private static final Set<String> PLAIN_CLASSES = Set.of(
        "java.lang.String", "java.lang.Integer", "java.lang.Long", "java.lang.Short", "java.lang.Byte", "java.lang.Character",
        "java.lang.Boolean", "java.lang.Double", "java.lang.Float", "java.lang.Math", "java.lang.StringBuilder", "java.io.PrintStream"
    );

    private static boolean plainType(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim) return true;
        return t instanceof Type.ClassType ct && PLAIN_CLASSES.contains(ct.sym.binaryName) && !ct.sym.binaryName.endsWith("Builder")
            && !ct.sym.binaryName.endsWith("PrintStream");
    }

    private static boolean plainReceiver(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim) return true;
        return t instanceof Type.ClassType ct && PLAIN_CLASSES.contains(ct.sym.binaryName);
    }

    private static boolean leafExpr(Expr e) {
        if (e instanceof Ast.Literal || e instanceof Ast.This || e instanceof Ast.Cond || e instanceof Ast.NewArray
            || e instanceof Ast.ArrayInit || e instanceof Ast.Index || e instanceof Ast.Cast || e instanceof Ast.Unary
            || e instanceof Ast.IncDec || e instanceof Ast.ClassLit || e instanceof Ast.MethodRef || e instanceof Ast.Name
            || e instanceof Ast.Select) {
            return true;
        }
        if (e instanceof Ast.Binary b) {
            if (b.op.equals("+") && !(Type.resolve(b.opType) instanceof Type.Prim)) return plainType(b.left.type) && plainType(b.right.type);
            return true;
        }
        if (e instanceof Ast.Assign as) {
            if (as.op.equals("+=") && !(Type.resolve(as.opType) instanceof Type.Prim)) return plainType(as.value.type);
            return true;
        }
        if (e instanceof Ast.IsPattern ip) return !(ip.pattern instanceof Ast.RecordPat);
        if (e instanceof Ast.SwitchExpr) return true;
        if (e instanceof Ast.Call c) {
            var m = c.method;
            if (m == null || !m.owner.library || m.owner.isInterface()) return false;
            if (!m.isStatic()) {
                var target = c.target;
                if (target == null || target instanceof Ast.Super || !plainReceiver(target.type)) return false;
            }
            for (var arg : c.args) {
                if (!plainType(arg.expr.type)) return false;
            }
            return true;
        }
        if (e instanceof Ast.New n) {
            var k = n.ctor;
            if (k == null || !k.owner.library || n.anon != null) return false;
            for (var arg : n.args) {
                if (!plainType(arg.expr.type)) return false;
            }
            return true;
        }
        return false;
    }

    private String lambdaName(Ctx c) {
        var name = c.javaName;
        var dot = name.lastIndexOf('.');
        var method = dot >= 0 ? name.substring(dot + 1) : name;
        var cls = dot >= 0 ? name.substring(0, dot) : name;
        if (method.startsWith("lambda$")) {
            var parts = method.split("\\$");
            method = parts.length > 1 ? parts[1] : method;
        }
        if (method.equals("<init>")) method = "new";
        if (method.equals("<clinit>")) method = "static";
        return cls + ".lambda$" + method + "$" + (lambdaCounter++);
    }

    private int lambdaCounter;

    private String methodRef(Ast.MethodRef mr) {
        var sam = mr.sam;
        var m = mr.method;
        if (sam == null) return "nil";
        var n = sam.params.size();
        var params = new ArrayList<String>();
        for (var i = 0; i < n; i++) params.add("__p" + i);
        var ft = types.samType(Type.resolve(mr.type));
        var samParams = new ArrayList<Type>();
        for (var i = 0; i < n; i++) samParams.add(types.erasure(sam.params.get(i)));
        var retType = types.erasure(sam.ret);
        String call;
        if (mr.refKind == 4) {
            var at = Type.resolve(mr.typeTarget == null ? Type.UNKNOWN : mr.typeTarget.resolved);
            var elem = at instanceof Type.ArrayType arr ? arr.elem : Type.UNKNOWN;
            call = "J.newarr(" + Names.quote(arrayTag(at)) + ", " + convert("__p0", samParams.get(0), Type.INT) + ", " + defaultValue(elem) + ")";
            return "function(" + String.join(", ", params) + ") return " + call + " end";
        }
        if (m == null) return "nil";
        var argCodes = new ArrayList<String>();
        var first = 0;
        String recv = null;
        var setup = "";
        if (mr.refKind == 2) {
            recv = convert("__p0", samParams.get(0), m.owner == a.objectSym ? types.objectType() : new Type.ClassType(m.owner, List.of()));
            first = 1;
        } else if (mr.refKind == 1) {
            var target = mr.targetExpr;
            if (target instanceof Ast.Super) {
                recv = "this";
            } else if (target != null) {
                var r = expr(target);
                if (isLocalName(r) || r.equals("this")) {
                    recv = r;
                } else {
                    var t = tmp();
                    pre.add("local " + t + " = " + r + ";");
                    recv = t;
                }
            }
        }
        var mparams = m.params;
        var varargs = mr.varargsCall;
        var count = n - first;
        for (var i = 0; i < count; i++) {
            var pi = i + first;
            Type want;
            if (varargs && i >= mparams.size() - 1) {
                var last = Type.resolve(mparams.get(mparams.size() - 1));
                want = last instanceof Type.ArrayType arr ? arr.elem : Type.UNKNOWN;
            } else {
                want = i < mparams.size() ? mparams.get(i) : Type.UNKNOWN;
            }
            argCodes.add(convert("__p" + pi, samParams.get(pi), types.erasure(want)));
        }
        if (varargs) {
            var fixed = new ArrayList<>(argCodes.subList(0, Math.min(mparams.size() - 1, argCodes.size())));
            var rest = argCodes.subList(Math.min(mparams.size() - 1, argCodes.size()), argCodes.size());
            fixed.add(arrayLiteral(arrayTag(mparams.get(mparams.size() - 1)), rest));
            argCodes = fixed;
        }
        if (mr.refKind == 3) {
            var cls = m.owner;
            if (m.template != null) {
                call = template(m.template, "nil", argCodes);
            } else if (cls.library) {
                call = cls.lua + "." + m.lua + "(setmetatable({}, " + cls.lua + ")" + (argCodes.isEmpty() ? "" : ", " + String.join(", ", argCodes)) + ")";
            } else {
                var outer = cls.hasOuterThis ? outerFor(cls) : null;
                call = cls.lua + "." + m.lua + "(" + cls.lua + ".__alloc(" + (outer == null ? "" : outer) + ")" + (argCodes.isEmpty() ? "" : ", " + String.join(", ", argCodes)) + ")";
            }
        } else {
            var savePre = pre;
            pre = new ArrayList<>();
            Type via = null;
            if (mr.refKind == 2) {
                via = mr.typeTarget != null ? mr.typeTarget.resolved : mr.targetExpr != null ? mr.targetExpr.type : null;
            } else if (mr.refKind == 1 && mr.targetExpr != null && !(mr.targetExpr instanceof Ast.Super)) {
                via = mr.targetExpr.type;
            }
            call = invoke(m, recv, argCodes, mr.targetExpr instanceof Ast.Super, null, via);
            if (!pre.isEmpty()) call = "(function() " + String.join(" ", pre) + " return " + call + " end)()";
            pre = savePre;
        }
        var mret = m.isCtor ? new Type.ClassType(m.owner, List.of()) : m.ret;
        if (sam.ret.isVoid()) return "function(" + String.join(", ", params) + ") " + (isCallText(call) ? call : "local _ = " + call) + " end";
        var r = convert(call, mret, retType);
        if (ft != null && ft.ret.isPrim() && !mret.isPrim()) r = convert(call, mret, ft.ret);
        return "function(" + String.join(", ", params) + ") return " + r + " end";
    }

    abstract static class AstWalk {
        void stmt(Stmt s) {
            if (s instanceof Ast.Block b) {
                for (var x : b.stmts) stmt(x);
            } else if (s instanceof Ast.LocalVar lv) {
                for (var d : lv.decls) {
                    if (d.init != null) expr(d.init);
                }
            } else if (s instanceof Ast.ExprStmt es) {
                expr(es.expr);
            } else if (s instanceof Ast.If ifs) {
                expr(ifs.cond);
                stmt(ifs.then);
                if (ifs.els != null) stmt(ifs.els);
            } else if (s instanceof Ast.While w) {
                expr(w.cond);
                stmt(w.body);
            } else if (s instanceof Ast.DoWhile dw) {
                stmt(dw.body);
                expr(dw.cond);
            } else if (s instanceof Ast.For f) {
                for (var i : f.init) stmt(i);
                if (f.cond != null) expr(f.cond);
                for (var u : f.update) expr(u);
                stmt(f.body);
            } else if (s instanceof Ast.ForEach fe) {
                expr(fe.iterable);
                stmt(fe.body);
            } else if (s instanceof Ast.Labeled l) {
                stmt(l.body);
            } else if (s instanceof Ast.Return r) {
                if (r.value != null) expr(r.value);
            } else if (s instanceof Ast.Throw t) {
                if (t.value != null) expr(t.value);
            } else if (s instanceof Ast.Try t) {
                for (var r : t.resources) stmt(r);
                stmt(t.body);
                for (var c : t.catches) stmt(c.body);
                if (t.fin != null) stmt(t.fin);
            } else if (s instanceof Ast.Switch sw) {
                expr(sw.selector);
                for (var c : sw.cases) caseNode(c);
            } else if (s instanceof Ast.Yield y) {
                expr(y.value);
            } else if (s instanceof Ast.Sync sy) {
                expr(sy.lock);
                stmt(sy.body);
            }
        }

        void caseNode(Ast.Case c) {
            if (c.guard != null) expr(c.guard);
            for (var s : c.body) stmt(s);
            if (c.arrow instanceof Expr e) expr(e);
            if (c.arrow instanceof Stmt st) stmt(st);
        }

        void expr(Expr e) {
            if (e instanceof Ast.Binary b) {
                expr(b.left);
                expr(b.right);
            } else if (e instanceof Ast.Unary u) {
                expr(u.operand);
            } else if (e instanceof Ast.Assign as) {
                expr(as.targetExpr);
                expr(as.value);
            } else if (e instanceof Ast.IncDec id) {
                expr(id.target);
            } else if (e instanceof Ast.Cond c) {
                expr(c.cond);
                expr(c.a);
                expr(c.b);
            } else if (e instanceof Ast.Call c) {
                if (c.target != null) expr(c.target);
                for (var arg : c.args) expr(arg.expr);
            } else if (e instanceof Ast.New n) {
                if (n.outer != null) expr(n.outer);
                for (var arg : n.args) expr(arg.expr);
            } else if (e instanceof Ast.NewArray na) {
                for (var d : na.dims) expr(d);
                if (na.init != null) expr(na.init);
            } else if (e instanceof Ast.ArrayInit ai) {
                for (var x : ai.elems) expr(x);
            } else if (e instanceof Ast.Index ix) {
                expr(ix.target);
                for (var x : ix.args) expr(x);
            } else if (e instanceof Ast.Select s) {
                expr(s.target);
            } else if (e instanceof Ast.Cast c) {
                expr(c.expr);
            } else if (e instanceof Ast.IsPattern ip) {
                expr(ip.expr);
            } else if (e instanceof Ast.Lambda lam) {
                if (lam.exprBody != null) expr(lam.exprBody);
                if (lam.blockBody != null) stmt(lam.blockBody);
            } else if (e instanceof Ast.SwitchExpr sw) {
                expr(sw.selector);
                for (var c : sw.cases) caseNode(c);
            } else if (e instanceof Ast.MethodRef mr) {
                if (mr.targetExpr != null) expr(mr.targetExpr);
            }
        }
    }
}
