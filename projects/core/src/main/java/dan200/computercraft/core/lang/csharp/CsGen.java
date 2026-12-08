// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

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
import dan200.computercraft.core.lang.managed.Sym.PropSym;
import dan200.computercraft.core.lang.managed.Token;
import dan200.computercraft.core.lang.managed.Type;
import dan200.computercraft.core.lang.managed.Type.ClassType;
import dan200.computercraft.core.lang.managed.Types;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

final class CsGen {
    private final CsAttr a;
    private final CsExprs ex;
    private final CsCalls calls;
    private final LuaOut out = new LuaOut();
    private final String fileName;
    private final Map<Integer, String> fnames = new TreeMap<>();
    private List<String> pre = new ArrayList<>();
    private int temps;
    private int labels;
    private Ctx ctx;
    private final Map<Object, Integer> memberOrdinals = new HashMap<>();
    private String hostName = "Main";
    private int hostOrdinal;
    private int closureCount;
    private final Set<LocalSym> boxed = new HashSet<>();
    private List<String> hoisted = new ArrayList<>();

    private static final class Ctx {
        final @Nullable Ctx parent;
        final ClassSym cls;
        final boolean isStatic;
        final boolean tryClosure;
        final List<Target> targets = new ArrayList<>();
        final Set<Target> escapes = new HashSet<>();
        boolean returned;
        Type ret = Type.VOID;
        boolean isIterator;
        boolean isCtor;
        String name = "";

        Ctx(@Nullable Ctx parent, ClassSym cls, boolean isStatic, boolean tryClosure) {
            this.parent = parent;
            this.cls = cls;
            this.isStatic = isStatic;
            this.tryClosure = tryClosure;
        }
    }

    private static final class Target {
        final boolean isLoop;
        final String brk;
        final String cont;
        final int id;
        boolean broke;
        boolean continued;

        Target(boolean isLoop, String brk, String cont, int id) {
            this.isLoop = isLoop;
            this.brk = brk;
            this.cont = cont;
            this.id = id;
        }
    }

    CsGen(CsAttr a, String chunkName) {
        this.a = a;
        this.ex = a.exprs;
        this.calls = ex.calls;
        var name = chunkName.startsWith("@") || chunkName.startsWith("=") ? chunkName.substring(1) : chunkName;
        var slash = name.lastIndexOf('/');
        fileName = slash >= 0 ? name.substring(slash + 1) : name;
        ctx = new Ctx(null, a.objectSym, true, false);
    }

    private String tmp() {
        return "__t" + (++temps);
    }

    static final String STEP = "__Y = __Y + 1 if __Y > 2048 then __Y = 0 CS.breathe() end ";
    static final String LOOP_STEP = "__y = __y + 1 if __y > 2048 then __y = 0 CS.breathe() end ";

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

    String generate() {
        var header = new StringBuilder("local CS = require(\"cc.internal.csharp.rt\") local __Y = 0 ");
        var classes = new ArrayList<ClassSym>();
        for (var c : a.classes) {
            if (c.decl == null && c != a.programClass) continue;
            if (c.isDelegate()) continue;
            classes.add(c);
        }
        if (!classes.isEmpty()) {
            header.append("local ");
            for (var i = 0; i < classes.size(); i++) header.append(i > 0 ? ", " : "").append(classes.get(i).lua);
            header.append(" = ");
            for (var i = 0; i < classes.size(); i++) header.append(i > 0 ? ", " : "").append("CS.class(").append(Names.quote(classes.get(i).binaryName)).append(')');
            header.append(' ');
        }
        out.write(header.toString());
        prescan(classes);
        if (a.programClass != null && !a.unit.topLevel.isEmpty()) topLevel(a.programClass);
        for (var c : classes) {
            if (c.decl != null && c.outer == null) genClass(c, c.decl);
        }
        var tail = new StringBuilder("\n");
        for (var c : setupOrder(classes)) tail.append(setup(c)).append('\n');
        tail.append("CS.fnames(").append(Names.quote(fileName)).append(", {");
        var first = true;
        for (var e : fnames.entrySet()) {
            if (!first) tail.append(", ");
            first = false;
            tail.append('[').append(e.getKey()).append("] = ").append(Names.quote(e.getValue()));
        }
        tail.append("})\n");
        var main = a.mainMethod;
        var mainCls = main == null ? a.programClass : main.owner;
        var hasArgs = main != null && !main.params.isEmpty();
        tail.append("return CS.main(").append(mainCls == null ? "nil" : mainCls.lua).append(", ").append(Names.quote(main == null ? "Main" : main.lua))
            .append(", ").append(hasArgs).append(", ...)\n");
        out.write(tail.toString());
        return localizeHelpers(out.toString(), classes.size());
    }

    private static final Set<String> HOT_HELPERS = Set.of(
        "w", "imul", "idiv", "imod", "band", "bor", "bxor", "bnot", "shl", "shr", "ushr", "itostr", "ltostr", "dtostr", "ftostr",
        "ladd", "lsub", "lmul", "ldiv", "lmod", "lneg", "l2i", "l2d", "d2i", "chr", "str", "icompare", "copy", "iter", "isa", "cast",
        "aget", "aset", "box", "unbox", "lcompare", "leq", "callDelegate", "Equals", "npe"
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
                if (c == 'C' && lua.startsWith("CS.", i) && (i == 0 || !isIdentChar(lua.charAt(i - 1)))) {
                    var j = i + 3;
                    while (j < lua.length() && isIdentChar(lua.charAt(j))) j++;
                    if (j < lua.length() && lua.charAt(j) == '(') {
                        var name = lua.substring(i + 3, j);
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
                if (c == 'C' && lua.startsWith("CS.", i) && (i == 0 || !isIdentChar(lua.charAt(i - 1)))) {
                    var j = i + 3;
                    while (j < lua.length() && isIdentChar(lua.charAt(j))) j++;
                    var name = lua.substring(i + 3, j);
                    if (j < lua.length() && lua.charAt(j) == '(' && chosen.contains(name)) {
                        sb.append("__C").append(name);
                        i = j - 1;
                        continue;
                    }
                }
                sb.append(c);
            }
        }
        var decl = new StringBuilder("local ");
        for (var i = 0; i < chosen.size(); i++) decl.append(i > 0 ? ", " : "").append("__C").append(chosen.get(i));
        decl.append(" = ");
        for (var i = 0; i < chosen.size(); i++) decl.append(i > 0 ? ", " : "").append("CS.").append(chosen.get(i));
        decl.append(' ');
        var marker = "local CS = require(\"cc.internal.csharp.rt\") ";
        var at = sb.indexOf(marker);
        if (at < 0) return lua;
        sb.insert(at + marker.length(), decl);
        return sb.toString();
    }

    private static boolean isIdentChar(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_';
    }

    private void prescan(List<ClassSym> classes) {
        var w = new CsWalk() {
            @Override
            boolean expr(Expr e) {
                if (e instanceof Ast.Call c && c.method != null && c.ordered != null) mark(c.method, c.ordered);
                if (e instanceof Ast.New n && n.ctor != null && n.ordered != null) mark(n.ctor, n.ordered);
                if (e instanceof Ast.Invoke iv && iv.method != null && iv.ordered != null) mark(iv.method, iv.ordered);
                return true;
            }
        };
        for (var c : classes) {
            var cd = c.decl;
            if (cd == null) continue;
            for (var m : cd.members) {
                if (m instanceof Ast.MethodDecl md) {
                    if (md.body != null) w.visit(md.body);
                    if (md.exprBody != null) w.visit(md.exprBody);
                } else if (m instanceof Ast.PropertyDecl pd) {
                    if (pd.exprBody != null) w.visit(pd.exprBody);
                    for (var acc : new Ast.Accessor[]{ pd.getter, pd.setter }) {
                        if (acc == null) continue;
                        if (acc.body != null) w.visit(acc.body);
                        if (acc.exprBody != null) w.visit(acc.exprBody);
                    }
                    if (pd.init != null) w.visit(pd.init);
                } else if (m instanceof Ast.FieldDecl fd) {
                    for (var d : fd.decls) {
                        if (d.init != null) w.visit(d.init);
                    }
                }
            }
        }
        w.stmts(a.unit.topLevel);
    }

    private void mark(MethodSym m, List<@Nullable Expr> args) {
        for (var i = 0; i < args.size(); i++) {
            var rk = m.refKind(i);
            if (rk != 1 && rk != 2) continue;
            var e = args.get(i);
            if (e instanceof Ast.DeclExpr de && de.sym != null) {
                boxed.add(de.sym);
            } else if (e instanceof Ast.Name n && n.sym instanceof LocalSym l && l.refKind != 1 && l.refKind != 2) {
                boxed.add(l);
            }
        }
    }

    private boolean isBoxed(LocalSym l) {
        return l.refKind == 1 || l.refKind == 2 || boxed.contains(l);
    }

    private void hoist(String decl) {
        hoisted.add(decl);
    }

    private List<ClassSym> setupOrder(List<ClassSym> list) {
        var done = new HashSet<ClassSym>();
        var order = new ArrayList<ClassSym>();
        for (var c : list) order(c, list, done, order, 0);
        return order;
    }

    private void order(ClassSym c, List<ClassSym> all, Set<ClassSym> done, List<ClassSym> order, int depth) {
        if (done.contains(c) || depth > 64) return;
        done.add(c);
        var sc = c.superclass == null ? null : c.superclass.classSym();
        if (sc != null && all.contains(sc)) order(sc, all, done, order, depth + 1);
        for (var i : c.interfaces) {
            var ic = i.classSym();
            if (ic != null && all.contains(ic)) order(ic, all, done, order, depth + 1);
        }
        order.add(c);
    }

    private void fname(int line, String name) {
        fnames.putIfAbsent(line, name);
    }

    private void genClass(ClassSym c, Ast.ClassDecl cd) {
        var ord = 0;
        for (var m : cd.members) {
            if (m instanceof Ast.FieldDecl fd) {
                ord += Math.max(1, fd.decls.size());
            } else if (m instanceof Ast.PropertyDecl pd) {
                var auto = pd.exprBody == null && (pd.getter == null || pd.getter.body == null && pd.getter.exprBody == null)
                    && (pd.setter == null || pd.setter.body == null && pd.setter.exprBody == null) && !pd.isIndexer && !c.isInterface()
                    && !pd.mods.has(Sym.ABSTRACT);
                if (auto) ord++;
                memberOrdinals.put(pd, ord);
                ord++;
                if (pd.getter != null || pd.exprBody != null) memberOrdinals.put(pd.getter != null ? pd.getter : pd, ord++);
                if (pd.setter != null) memberOrdinals.put(pd.setter, ord++);
            } else if (m instanceof Ast.MethodDecl md) {
                memberOrdinals.put(md, ord++);
            } else {
                ord++;
            }
        }
        var save = ctx;
        for (var m : cd.members) {
            if (m instanceof Ast.FieldDecl fd) {
                for (var d : fd.decls) {
                    var f = d.field;
                    if (f == null || d.init == null || f.has(Sym.CONST)) continue;
                    initializer(c, f.isStatic(), d.line, (f.isStatic() ? c.lua : "this") + "." + f.lua, d.init, f.type, a.stmts.initInfos.get(d));
                }
            } else if (m instanceof Ast.PropertyDecl pd && pd.init != null && pd.sym != null && pd.sym.field != null) {
                initializer(c, pd.sym.isStatic(), pd.line, (pd.sym.isStatic() ? c.lua : "this") + "." + pd.sym.field, pd.init, pd.sym.type, pd.info);
            }
        }
        for (var m : cd.members) {
            if (m instanceof Ast.MethodDecl md) {
                out.stmt(method(c, md));
            } else if (m instanceof Ast.PropertyDecl pd) {
                out.stmt(property(c, pd));
            } else if (m instanceof Ast.ClassDecl nested && nested.sym != null) {
                if (!nested.sym.isDelegate()) genClass(nested.sym, nested);
            }
        }
        if (cd.components != null) out.stmt(primaryCtor(c, cd));
        out.stmt(implicitMembers(c, cd));
        ctx = save;
    }

    private void initializer(ClassSym c, boolean isStatic, int line, String target, Expr init, Type type, Ast.@Nullable FuncInfo info) {
        var save = ctx;
        ctx = new Ctx(save, c, isStatic, false);
        ctx.name = c.binaryName + (isStatic ? "..cctor" : "..ctor");
        var savePre = pre;
        var saveHoisted = hoisted;
        pre = new ArrayList<>();
        hoisted = new ArrayList<>();
        var value = init instanceof Ast.ArrayInit ai ? arrayInit(ai, type) : copyValue(init, conv(init), type);
        var body = String.join(" ", hoisted) + " " + String.join(" ", pre) + " " + target + " = " + value;
        pre = savePre;
        hoisted = saveHoisted;
        ctx = save;
        fname(line, isStatic ? c.binaryName + "..cctor" : "");
        out.stmt(LuaOut.at(line) + (isStatic ? "CS.sinit(" + c.lua + ", function() " + body + " end)" : "CS.iinit(" + c.lua + ", function(this) " + body + " end)"));
    }

    private String method(ClassSym c, Ast.MethodDecl md) {
        var m = md.sym;
        if (m == null || md.body == null && md.exprBody == null) return "";
        var save = ctx;
        ctx = new Ctx(save, c, m.isStatic(), false);
        ctx.ret = m.isAsync ? a.stmts.asyncResult(m.ret, true) : m.ret;
        ctx.isCtor = m.isCtor;
        ctx.name = c.binaryName + "." + (m.isCtor ? ".ctor" : md.kind == Ast.M_STATIC_CTOR ? ".cctor" : m.name);
        fname(md.line, clrSig(m, c));
        hostName = m.isCtor ? ".ctor" : md.kind == Ast.M_STATIC_CTOR ? ".cctor" : m.name;
        hostOrdinal = memberOrdinals.getOrDefault(md, 0);
        closureCount = 0;
        var params = new ArrayList<String>();
        if (!m.isStatic() || m.isCtor && !c.valueType) {
            params.add("this");
        } else if (m.isCtor) {
            params.add("this");
        }
        for (var p : md.params) params.add(p.sym == null ? Names.lua(p.name) : p.sym.lua);
        for (var tv : m.typeParams) {
            if (tv.newConstraint) params.add("__tp_" + Names.lua(tv.name));
        }
        var sb = new StringBuilder();
        if (md.kind == Ast.M_STATIC_CTOR) {
            sb.append(LuaOut.at(md.line)).append("CS.sinit(").append(c.lua).append(", function() ");
            sb.append(body(md.body, md.exprBody, md.info, false));
            sb.append(LuaOut.at(md.body == null ? md.line : md.body.endLine)).append(" end)");
            ctx = save;
            return sb.toString();
        }
        sb.append(LuaOut.at(md.line)).append(c.lua).append('.').append(m.lua).append(" = function(").append(String.join(", ", params)).append(") ");
        sb.append(refPrologue(md.params));
        if (m.isCtor) {
            var init = md.ctorInit;
            if (init != null) {
                for (var arg : init.args) {
                    if (!isLeaf(null, arg.expr)) {
                        sb.append(STEP);
                        break;
                    }
                }
            }
            sb.append(ctorPrologue(c, md));
            sb.append(body(md.body, md.exprBody, md.info, false));
            sb.append(LuaOut.at(md.body == null ? md.line : md.body.endLine)).append(" return this end");
        } else if (m.isIterator) {
            sb.append("return ").append(iteratorFn(m.ret)).append("(function(__yield) ").append(body(md.body, null, md.info, false)).append(" end)");
            sb.append(LuaOut.at(md.body == null ? md.line : md.body.endLine)).append(" end");
        } else if (m.isAsync) {
            sb.append("return CS.async(function() ").append(body(md.body, md.exprBody, md.info, true)).append(" end)");
            sb.append(LuaOut.at(md.body == null ? md.line : md.body.endLine)).append(" end");
        } else {
            sb.append(body(md.body, md.exprBody, md.info, !m.ret.isVoid()));
            sb.append(LuaOut.at(md.body == null ? md.line : md.body.endLine)).append(" end");
        }
        ctx = save;
        return sb.toString();
    }

    private String refPrologue(List<Ast.Param> params) {
        var sb = new StringBuilder();
        for (var p : params) {
            var l = p.sym;
            if (l != null && l.refKind != 1 && l.refKind != 2 && boxed.contains(l)) sb.append(l.lua).append(" = { v = ").append(l.lua).append(" }; ");
        }
        return sb.toString();
    }

    private String ctorPrologue(ClassSym c, Ast.MethodDecl md) {
        var sb = new StringBuilder();
        var cc = md.ctorInit;
        if (cc != null && !cc.isSuper) {
            sb.append(ctorCall(c, cc, false)).append(' ');
            return sb.toString();
        }
        sb.append(c.lua).append(".__iinit(this) ");
        var sc = c.superclass == null ? null : c.superclass.classSym();
        if (cc != null) {
            sb.append(ctorCall(c, cc, true)).append(' ');
        } else if (sc != null && !sc.library && !c.valueType) {
            var r = ex.baseCtors.get(c);
            if (r != null) {
                sb.append(classRef(sc)).append('.').append(r.method.lua).append("(this").append(argList(r.method, r.ordered, r.expanded, true)).append(") ");
            } else {
                MethodSym zero = null;
                for (var k : sc.ctors) {
                    if (k.params.isEmpty() || allDefaults(k)) zero = k;
                }
                if (zero != null) sb.append(classRef(sc)).append('.').append(zero.lua).append("(this").append(defaultsArgs(zero)).append(") ");
            }
        } else if (sc != null && sc.library && isException(sc)) {
            sb.append("CS.Exception.init(this) ");
        }
        return sb.toString();
    }

    private boolean isException(ClassSym c) {
        for (var k = c; k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
            if (k.fullName.equals("System.Exception")) return true;
        }
        return false;
    }

    private static boolean allDefaults(MethodSym m) {
        for (var d : m.defaults) {
            if (d == null) return false;
        }
        return !m.params.isEmpty();
    }

    private String defaultsArgs(MethodSym m) {
        var sb = new StringBuilder();
        for (var d : m.defaults) {
            if (d != null) sb.append(", ").append(conv(d));
        }
        return sb.toString();
    }

    private String ctorCall(ClassSym c, Ast.CtorCall cc, boolean isBase) {
        var m = cc.ctor;
        if (m == null) return "";
        var savePre = pre;
        pre = new ArrayList<>();
        var args = argList(m, cc.ordered == null ? List.of() : cc.ordered, cc.varargsCall, true);
        String call;
        if (m.owner.library) {
            call = m.owner.lua + "." + m.lua + "(this" + args + ")";
        } else {
            call = classRef(m.owner) + "." + m.lua + "(this" + args + ")";
        }
        var code = LuaOut.at(cc.line) + String.join(" ", pre) + " " + call + ";";
        pre = savePre;
        return code;
    }

    private String primaryCtor(ClassSym c, Ast.ClassDecl cd) {
        var comps = cd.components;
        if (comps == null || c.ctors.isEmpty()) return "";
        var ctor = c.ctors.get(0);
        var save = ctx;
        ctx = new Ctx(save, c, false, false);
        ctx.isCtor = true;
        fname(cd.line, clrSig(ctor, c));
        hostName = ".ctor";
        hostOrdinal = 0;
        closureCount = 0;
        var params = new ArrayList<String>();
        params.add("this");
        for (var p : comps) params.add(Names.lua(p.name));
        var sb = new StringBuilder(LuaOut.at(cd.line)).append(c.lua).append('.').append(ctor.lua).append(" = function(").append(String.join(", ", params)).append(") ");
        for (var p : comps) {
            var prop = c.props.get(p.name);
            if (c.isRecord && prop != null && prop.field != null && prop.owner == c) {
                sb.append("this.").append(prop.field).append(" = ").append(copyIfStruct(Names.lua(p.name), prop.type)).append("; ");
            }
            sb.append("this.__p_").append(Names.lua(p.name)).append(" = ").append(Names.lua(p.name)).append("; ");
        }
        sb.append(c.lua).append(".__iinit(this) ");
        var sc = c.superclass == null ? null : c.superclass.classSym();
        var r = ex.baseCtors.get(c);
        if (sc != null && r != null && !sc.library) {
            var savePre = pre;
            pre = new ArrayList<>();
            var args = argList(r.method, r.ordered, r.expanded, true);
            sb.append(String.join(" ", pre)).append(' ').append(classRef(sc)).append('.').append(r.method.lua).append("(this").append(args).append(") ");
            pre = savePre;
        } else if (sc != null && r != null && sc.library) {
            var savePre = pre;
            pre = new ArrayList<>();
            var args = argList(r.method, r.ordered, r.expanded, true);
            sb.append(String.join(" ", pre)).append(' ').append(sc.lua).append('.').append(r.method.lua).append("(this").append(args).append(") ");
            pre = savePre;
        } else if (sc != null && sc.library && isException(sc)) {
            sb.append("CS.Exception.init(this) ");
        }
        sb.append("return this end");
        ctx = save;
        return sb.toString();
    }

    private String property(ClassSym c, Ast.PropertyDecl pd) {
        var p = pd.sym;
        if (p == null) return "";
        var sb = new StringBuilder();
        var self = p.isStatic() ? "" : "this";
        var indexParams = new ArrayList<String>();
        for (var prm : pd.params) indexParams.add(prm.sym == null ? Names.lua(prm.name) : prm.sym.lua);
        var getParams = new ArrayList<String>();
        if (!p.isStatic()) getParams.add("this");
        getParams.addAll(indexParams);
        var holder = p.isStatic() ? classRef(c) : "this";
        if (p.getter != null) {
            var save = ctx;
            ctx = new Ctx(save, c, p.isStatic(), false);
            ctx.ret = p.type;
            ctx.name = c.binaryName + ".get_" + p.name;
            fname(pd.getter != null ? pd.getter.line : pd.line, clrSig(p.getter, c));
            hostName = p.getter.name;
            hostOrdinal = memberOrdinals.getOrDefault(pd.getter != null ? pd.getter : pd, 0);
            closureCount = 0;
            sb.append(LuaOut.at(pd.getter != null ? pd.getter.line : pd.line)).append(c.lua).append('.').append(p.getter.lua).append(" = function(").append(String.join(", ", getParams)).append(") ");
            if (p.field != null) {
                sb.append("return ").append(holder).append('.').append(p.field).append(" end ");
            } else if (pd.exprBody != null) {
                sb.append(body(null, pd.exprBody, a.stmts.accessorInfos.get(p.getter), true)).append(" end ");
            } else if (pd.getter != null) {
                var acc = pd.getter;
                if (acc.body != null && CsStmts.containsYield(acc.body)) {
                    ctx.isIterator = true;
                    sb.append("return ").append(iteratorFn(p.type)).append("(function(__yield) ").append(body(acc.body, null, acc.info, false)).append(" end)");
                } else {
                    sb.append(body(acc.body, acc.exprBody, acc.info, true));
                }
                sb.append(LuaOut.at(acc.body == null ? acc.line : acc.body.endLine)).append(" end ");
            } else {
                sb.append("end ");
            }
            ctx = save;
        }
        if (p.setter != null) {
            var save = ctx;
            ctx = new Ctx(save, c, p.isStatic(), false);
            ctx.name = c.binaryName + ".set_" + p.name;
            var setParams = new ArrayList<>(getParams);
            setParams.add("value");
            var acc = pd.setter;
            fname(acc != null ? acc.line : pd.line, clrSig(p.setter, c));
            hostName = p.setter.name;
            hostOrdinal = memberOrdinals.getOrDefault(acc != null ? acc : pd, 0);
            closureCount = 0;
            sb.append(LuaOut.at(acc != null ? acc.line : pd.line)).append(c.lua).append('.').append(p.setter.lua).append(" = function(").append(String.join(", ", setParams)).append(") ");
            if (p.field != null) {
                sb.append(holder).append('.').append(p.field).append(" = value end ");
            } else if (acc != null) {
                sb.append(body(acc.body, acc.exprBody, acc.info, false));
                sb.append(LuaOut.at(acc.body == null ? acc.line : acc.body.endLine)).append(" end ");
            } else {
                sb.append("end ");
            }
            ctx = save;
        }
        return sb.toString();
    }

    private String implicitMembers(ClassSym c, Ast.ClassDecl cd) {
        var sb = new StringBuilder();
        for (var ctor : c.ctors) {
            if (ctor.decl != null || cd.components != null && ctor == c.ctors.get(0)) continue;
            sb.append(c.lua).append('.').append(ctor.lua).append(" = function(this) ").append(c.lua).append(".__iinit(this) ");
            var sc = c.superclass == null ? null : c.superclass.classSym();
            if (sc != null && !sc.library && !c.valueType) {
                MethodSym zero = null;
                for (var k : sc.ctors) {
                    if (k.params.isEmpty() || allDefaults(k)) zero = k;
                }
                if (zero != null) sb.append(classRef(sc)).append('.').append(zero.lua).append("(this").append(defaultsArgs(zero)).append(") ");
            } else if (sc != null && isException(sc)) {
                sb.append("CS.Exception.init(this) ");
            }
            sb.append("return this end; ");
        }
        if (c.isRecord) {
            var names = new ArrayList<String>();
            var kinds = new ArrayList<String>();
            var displays = new ArrayList<String>();
            for (var k = c; k != null && k.isRecord && !k.library; k = k.superclass == null ? null : k.superclass.classSym()) {
                var list = new ArrayList<String>();
                var klist = new ArrayList<String>();
                var dlist = new ArrayList<String>();
                for (var m : recordMembers(k)) {
                    list.add(Names.quote(m[0]));
                    klist.add(kindCode(m[1]));
                    dlist.add(Names.quote(m[2]));
                }
                names.addAll(0, list);
                kinds.addAll(0, klist);
                displays.addAll(0, dlist);
            }
            var positional = new ArrayList<String>();
            for (var comp : c.recordComponents) {
                var prop = a.findProperty(new ClassType(c, List.of()), comp.name);
                positional.add(Names.quote(prop != null && prop.field != null ? prop.field : Names.lua(comp.name)));
            }
            sb.append("CS.record(").append(c.lua).append(", {").append(String.join(", ", names)).append("}, {").append(String.join(", ", kinds))
                .append("}, {").append(String.join(", ", positional)).append("}, {").append(String.join(", ", displays)).append("}); ");
        }
        return sb.toString();
    }

    private List<String[]> recordMembers(ClassSym c) {
        var out = new ArrayList<String[]>();
        var done = new HashSet<String>();
        for (var comp : c.recordComponents) {
            var p = c.props.get(comp.name);
            if (p == null || p.owner != c || !done.add(p.name)) continue;
            out.add(new String[]{ p.field != null ? p.field : "get:" + (p.getter == null ? "" : p.getter.lua), kind(p.type), p.name });
        }
        var cd = c.decl;
        if (cd == null) return out;
        for (var m : cd.members) {
            if (m instanceof Ast.PropertyDecl pd && pd.sym != null) {
                var p = pd.sym;
                if (p.isStatic() || !p.has(Sym.PUBLIC) || p.isIndexer || p.getter == null || p.has(Sym.OVERRIDE) || pd.explicitInterface != null) continue;
                if (!done.add(p.name)) continue;
                var key = p.field != null && !p.viaAccessors ? p.field : "get:" + p.getter.lua;
                out.add(new String[]{ key, kind(p.type), p.name });
            } else if (m instanceof Ast.FieldDecl fd) {
                for (var d : fd.decls) {
                    var f = d.field;
                    if (f == null || f.isStatic() || !f.has(Sym.PUBLIC) || !done.add(f.name)) continue;
                    out.add(new String[]{ f.lua, kind(f.type), f.name });
                }
            }
        }
        return out;
    }

    private String kindOfMember(ClassSym c, String lua) {
        for (var p : c.props.values()) {
            if (lua.equals(p.field)) return kind(p.type);
        }
        for (var f : c.fields.values()) {
            if (lua.equals(f.lua)) return kind(f.type);
        }
        return "";
    }

    private static String kindCode(String kind) {
        if (kind.startsWith("e:")) return kind.substring(2);
        return Names.quote(kind);
    }

    private String kind(Type t) {
        t = Type.resolve(t);
        if (a.isNullable(t)) t = a.nullableInner(t);
        if (t instanceof Type.Prim p) {
            return switch (p.tag) {
                case Type.T_CHAR -> "c";
                case Type.T_FLOAT -> "f";
                case Type.T_DOUBLE -> "d";
                case Type.T_BOOLEAN -> "b";
                case Type.T_DECIMAL -> "m";
                case Type.T_ULONG -> "U";
                default -> "";
            };
        }
        if (a.isEnum(t)) return "e:" + classRef(t.classSym());
        return "";
    }

    private String topLevel(ClassSym program) {
        var main = a.mainMethod;
        if (main == null) return "";
        var save = ctx;
        ctx = new Ctx(save, program, true, false);
        ctx.name = "Program.<Main>$";
        ctx.ret = main.ret;
        var stmts = a.unit.topLevel;
        var first = stmts.get(0);
        fname(first.line, clrClass(program) + ".<Main>$(String[] args)");
        hostName = "<Main>$";
        hostOrdinal = 0;
        closureCount = 0;
        var sb = new StringBuilder(LuaOut.at(first.line)).append(program.lua).append(".__Main = function(args) ");
        var info = a.stmts.topLevelInfo;
        sb.append(spillTable(info));
        var savePre = pre;
        pre = new ArrayList<>();
        if (main.isAsync) sb.append("return CS.async(function() ");
        sb.append(stmtList(stmts));
        if (main.isAsync) sb.append(" end)");
        pre = savePre;
        sb.append(" end");
        out.stmt(sb.toString());
        ctx = save;
        return "";
    }

    private static String spillTable(Ast.@Nullable FuncInfo info) {
        return info != null && info.spilled > 0 ? "local __L = {}; " : "";
    }

    private String clrShort(Type t, int refKind) {
        t = Type.resolve(t);
        String s;
        if (t instanceof Type.Prim p) {
            var pc = a.primClass(p);
            s = pc == null ? p.name : pc.name;
        } else if (t instanceof Type.ArrayType at) {
            s = clrShort(at.elem, 0) + "[" + ",".repeat(at.rank - 1) + "]";
        } else if (t instanceof Type.TypeVar tv) {
            s = tv.name;
        } else if (t instanceof ClassType ct) {
            s = ct.sym.name + (ct.sym.typeParams.isEmpty() ? "" : "`" + ct.sym.typeParams.size());
        } else {
            s = "Object";
        }
        return refKind == 1 || refKind == 2 ? s + "&" : s;
    }

    private String clrParams(MethodSym m) {
        var parts = new ArrayList<String>();
        for (var i = 0; i < m.params.size(); i++) {
            var name = i < m.paramNames.size() ? m.paramNames.get(i) : "";
            parts.add(clrShort(m.params.get(i), m.refKind(i)) + (name.isEmpty() ? "" : " " + name));
        }
        return String.join(", ", parts);
    }

    private String lambdaParams(Ast.Lambda lam, MethodSym sam) {
        var parts = new ArrayList<String>();
        for (var i = 0; i < sam.params.size(); i++) {
            var name = i < lam.params.size() ? lam.params.get(i).name : "";
            var ps = i < lam.params.size() ? lam.params.get(i).sym : null;
            var t = ps != null ? ps.type : sam.params.get(i);
            parts.add(clrShort(t, sam.refKind(i)) + (name.isEmpty() ? "" : " " + name));
        }
        return String.join(", ", parts);
    }

    private static String clrClass(ClassSym c) {
        return c.binaryName.replace('+', '.');
    }

    private String clrSig(MethodSym m, ClassSym owner) {
        var sb = new StringBuilder(clrClass(owner)).append('.');
        if (m.isCtor) {
            sb.append(".ctor");
        } else {
            sb.append(m.name.equals(".cctor") ? ".cctor" : m.name);
        }
        if (!m.typeParams.isEmpty()) {
            sb.append('[');
            for (var i = 0; i < m.typeParams.size(); i++) sb.append(i > 0 ? "," : "").append(m.typeParams.get(i).name);
            sb.append(']');
        }
        return sb.append('(').append(clrParams(m)).append(')').toString();
    }

    private static boolean capturesLocals(Ast.Lambda lam) {
        var found = new boolean[1];
        var own = new HashSet<LocalSym>();
        for (var p : lam.params) {
            if (p.sym != null) own.add(p.sym);
        }
        var w = new CsWalk() {
            @Override
            boolean stmt(Stmt s) {
                if (s instanceof Ast.LocalVar lv) {
                    for (var d : lv.decls) {
                        if (d.sym != null) own.add(d.sym);
                    }
                }
                return true;
            }

            @Override
            boolean expr(Expr e) {
                if (e instanceof Ast.Lambda inner) {
                    for (var p : inner.params) {
                        if (p.sym != null) own.add(p.sym);
                    }
                }
                if (e instanceof Ast.DeclExpr de && de.sym != null) own.add(de.sym);
                if (e instanceof Ast.Name n && n.sym instanceof LocalSym l && l.function == null && !own.contains(l) && (lam.info == null || l.owner != lam.info)) found[0] = true;
                return true;
            }
        };
        if (lam.exprBody != null) w.visit(lam.exprBody);
        if (lam.blockBody != null) w.visit(lam.blockBody);
        return found[0];
    }

    private static boolean usesThis(Ast.Lambda lam) {
        var found = new boolean[1];
        var w = new CsWalk() {
            @Override
            boolean expr(Expr e) {
                if (e instanceof Ast.This || e instanceof Ast.Super) found[0] = true;
                if (e instanceof Ast.Name n && (n.sym instanceof FieldSym f && !f.isStatic() || n.sym instanceof PropSym p && !p.isStatic())) found[0] = true;
                if (e instanceof Ast.Call c && c.target == null && c.method != null && !c.method.isStatic() && c.method.local == null) found[0] = true;
                return true;
            }
        };
        if (lam.exprBody != null) w.visit(lam.exprBody);
        if (lam.blockBody != null) w.visit(lam.blockBody);
        return found[0];
    }

    private static String iteratorFn(Type ret) {
        var c = Type.resolve(ret).classSym();
        if (c != null && (c.fullName.equals("System.Collections.Generic.IEnumerator") || c.fullName.equals("System.Collections.IEnumerator"))) return "CS.iteratorE";
        return "CS.iterator";
    }

    private String traceName(MethodSym m) {
        var owner = m.owner.binaryName;
        if (m.isCtor) return owner + "..ctor";
        return owner + "." + m.name;
    }

    private String body(Ast.@Nullable Block block, @Nullable Expr exprBody, Ast.@Nullable FuncInfo info, boolean returnValue) {
        var savePre = pre;
        var saveHoisted = hoisted;
        pre = new ArrayList<>();
        hoisted = new ArrayList<>();
        var sb = new StringBuilder(spillTable(info)).append(isLeaf(block, exprBody) ? "" : STEP);
        if (block != null) {
            sb.append(stmtList(block.stmts));
        } else if (exprBody != null) {
            if (returnValue) {
                var v = copyValue(exprBody, convTo(exprBody, ctx.ret), ctx.ret);
                sb.append(String.join(" ", hoisted)).append(' ').append(String.join(" ", pre)).append(" do return (").append(v).append(") end");
            } else {
                var code = exprStmt(exprBody);
                sb.append(String.join(" ", hoisted)).append(' ').append(String.join(" ", pre)).append(' ').append(code);
            }
        }
        pre = savePre;
        hoisted = saveHoisted;
        return sb.toString();
    }

    private String setup(ClassSym c) {
        var sc = c.superclass == null ? null : c.superclass.classSym();
        var sb = new StringBuilder("CS.setup(").append(c.lua).append(", ");
        sb.append(sc == null ? "nil" : classRef(sc)).append(", {");
        var first = true;
        for (var i : c.interfaces) {
            var ic = i.classSym();
            if (ic == null) continue;
            if (!first) sb.append(", ");
            first = false;
            sb.append(classRef(ic));
        }
        sb.append("}, {kind = ").append(Names.quote(kindName(c))).append(", name = ").append(Names.quote(c.name));
        sb.append(", full = ").append(Names.quote(c.binaryName.replace('+', '.').equals(c.binaryName) ? c.binaryName : c.binaryName));
        var fields = new ArrayList<String>();
        for (var f : c.fields.values()) {
            if (f.isStatic()) continue;
            var dv = fieldDefault(f.type);
            if (!dv.equals("nil")) fields.add(f.lua + " = " + dv);
        }
        for (var p : c.props.values()) {
            if (p.isStatic() || p.field == null) continue;
            var dv = fieldDefault(p.type);
            if (!dv.equals("nil")) fields.add(p.field + " = " + dv);
        }
        if (!fields.isEmpty()) sb.append(", fields = {").append(String.join(", ", fields)).append('}');
        var statics = new ArrayList<String>();
        for (var f : c.fields.values()) {
            if (!f.isStatic() || f.isEnumConstant) continue;
            if (f.has(Sym.CONST)) {
                var v = f.constValue;
                if (v != null) statics.add(f.lua + " = " + constant(v, f.type));
                continue;
            }
            var dv = defaultValue(f.type);
            if (!dv.equals("nil")) statics.add(f.lua + " = " + dv);
        }
        for (var p : c.props.values()) {
            if (!p.isStatic() || p.field == null) continue;
            var dv = defaultValue(p.type);
            if (!dv.equals("nil")) statics.add(p.field + " = " + dv);
        }
        if (!statics.isEmpty()) sb.append(", statics = {").append(String.join(", ", statics)).append('}');
        if (c.valueType) sb.append(", struct = true");
        if (c.has(Sym.ABSTRACT)) sb.append(", abstract = true");
        var aliases = aliases(c);
        if (!aliases.isEmpty()) sb.append(", aliases = {").append(String.join(", ", aliases)).append('}');
        if (c.isEnum()) {
            var names = new ArrayList<String>();
            var values = new ArrayList<String>();
            for (var n : c.enumConstants) {
                var f = c.fields.get(n);
                names.add(Names.quote(n));
                values.add(f == null ? "0" : Long.toString(a.enumValue(f)));
            }
            var cd = c.decl;
            var flags = cd != null && cd.mods.annotation("Flags") != null;
            sb.append(", enum = {").append(String.join(", ", names)).append("}, values = {").append(String.join(", ", values)).append("}");
            if (flags) sb.append(", flags = true");
        }
        if (c.isRecord) sb.append(", record = true");
        sb.append("})");
        return sb.toString();
    }

    private static String kindName(ClassSym c) {
        if (c.isInterface()) return "interface";
        if (c.isEnum()) return "enum";
        if (c.valueType) return "struct";
        return "class";
    }

    private List<String> aliases(ClassSym c) {
        var out = new ArrayList<String>();
        var seen = new HashSet<String>();
        for (var it : allInterfaces(c)) {
            var ic = it.classSym();
            if (ic == null) continue;
            for (var list : ic.methods.values()) {
                for (var im : list) {
                    if (im.isStatic()) continue;
                    var impl = a.stmts.findImplementation(c, im, it);
                    if (impl == null || impl == im) continue;
                    if (!impl.lua.equals(im.lua) && seen.add(im.lua)) out.add("[" + Names.quote(im.lua) + "] = " + Names.quote(impl.lua));
                }
            }
            for (var ip : ic.props.values()) {
                var cp = a.findProperty(new ClassType(c, List.of()), ip.name);
                if (cp == null || cp.owner.isInterface()) continue;
                if (ip.getter != null && cp.getter != null && !cp.getter.lua.equals(ip.getter.lua) && seen.add(ip.getter.lua)) {
                    out.add("[" + Names.quote(ip.getter.lua) + "] = " + Names.quote(cp.getter.lua));
                }
            }
        }
        var cd = c.decl;
        if (cd != null) {
            for (var m : cd.members) {
                if (m instanceof Ast.MethodDecl md && md.explicitInterface != null && md.sym != null) {
                    var name = md.name;
                    if (seen.add(name)) out.add("[" + Names.quote(name) + "] = " + Names.quote(md.sym.lua));
                }
            }
        }
        return out;
    }

    private List<Type> allInterfaces(ClassSym c) {
        var out = new ArrayList<Type>();
        var seen = new HashSet<ClassSym>();
        for (var i : c.interfaces) collect(i, out, seen);
        return out;
    }

    private void collect(Type t, List<Type> out, Set<ClassSym> seen) {
        var c = t.classSym();
        if (c == null || !seen.add(c)) return;
        out.add(t);
        for (var i : c.interfaces) collect(Types.subst(i, Types.siteBindings(t)), out, seen);
    }

    String defaultValue(Type t) {
        t = Type.resolve(t);
        if (a.isNullable(t)) return "nil";
        if (t instanceof Type.Prim p) {
            if (p.tag == Type.T_BOOLEAN) return "false";
            if (p.tag == Type.T_DECIMAL) return "CS.Decimal.Zero";
            return "0";
        }
        if (a.isEnum(t)) return "0";
        if (a.isStructTable(t)) {
            var c = t.classSym();
            if (c != null && !c.library) return classRef(c) + ".__default()";
            if (c != null && c.fullName.equals("System.ValueTuple") && t instanceof ClassType ct) {
                var parts = new ArrayList<String>();
                for (var arg : ct.args) parts.add(defaultValue(arg));
                return "CS.tuple(" + String.join(", ", parts) + ")";
            }
            if (c != null) return "CS.defaultOf(" + c.lua + ")";
        }
        return "nil";
    }

    private String fieldDefault(Type t) {
        t = Type.resolve(t);
        if (!a.isNullable(t) && a.isStructTable(t) && t.classSym() != null) {
            var c = t.classSym();
            if (!c.library) return "CS.lazyStruct(" + classRef(c) + ")";
            if (c.fullName.equals("System.ValueTuple")) return "CS.lazyStruct(function() return " + defaultValue(t) + " end)";
        }
        return defaultValue(t);
    }

    private String classRef(@Nullable ClassSym c) {
        if (c == null) return "nil";
        return c.lua;
    }

    private String stmtList(List<Stmt> stmts) {
        var sb = new StringBuilder();
        var funcs = new ArrayList<String>();
        var lastFunc = -1;
        var firstOther = -1;
        for (var i = 0; i < stmts.size(); i++) {
            var s = stmts.get(i);
            if (s instanceof Ast.LocalFunc lf && lf.decl.sym != null && lf.decl.sym.local != null) {
                funcs.add(lf.decl.sym.local.lua);
                lastFunc = i;
            } else if (firstOther < 0) {
                firstOther = i;
            }
        }
        if (firstOther >= 0 && firstOther < lastFunc && !usingBefore(stmts, lastFunc)) return stmtListHoisted(stmts, funcs, lastFunc);
        if (!funcs.isEmpty()) sb.append("local ").append(String.join(", ", funcs)).append("; ");
        for (var i = 0; i < stmts.size(); i++) {
            var s = stmts.get(i);
            var code = stmt(s);
            if (s instanceof Ast.LocalVar lv && lv.isUsing) {
                code = code + " " + usingRest(lv, stmts.subList(i + 1, stmts.size()));
                if (sb.length() > 0) sb.append(' ');
                sb.append(code);
                break;
            }
            if (code.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(code);
        }
        return sb.toString();
    }

    private static boolean usingBefore(List<Stmt> stmts, int end) {
        for (var i = 0; i < end; i++) {
            if (stmts.get(i) instanceof Ast.LocalVar lv && lv.isUsing) return true;
        }
        return false;
    }

    private int hoistCount = 0;

    private String stmtListHoisted(List<Stmt> stmts, List<String> funcs, int lastFunc) {
        var id = ++hoistCount;
        var flag = "__lfi" + id;
        var names = new java.util.LinkedHashSet<>(funcs);
        var body = new StringBuilder();
        var funcIndex = 0;
        for (var i = 0; i < stmts.size(); i++) {
            var s = stmts.get(i);
            var code = stmt(s);
            if (s instanceof Ast.LocalVar lv && lv.isUsing) {
                body.append(' ').append(code).append(' ').append(usingRest(lv, stmts.subList(i + 1, stmts.size())));
                break;
            }
            if (code.isEmpty()) continue;
            if (s instanceof Ast.LocalFunc lf && lf.decl.sym != null && lf.decl.sym.local != null) {
                funcIndex++;
                var next = funcIndex < funcs.size() ? "goto __lfd" + id + "_" + (funcIndex + 1) : flag + " = false goto __lfs" + id;
                code = "::__lfd" + id + "_" + funcIndex + ":: if " + flag + " then " + code + " " + next + " end";
            } else if (i < lastFunc) {
                code = predeclareLocals(code, names);
            }
            body.append(' ').append(code);
        }
        return "local " + String.join(", ", names) + "; local " + flag + " = true goto __lfd" + id + "_1 ::__lfs" + id + "::" + body;
    }

    static String predeclareLocals(String code, java.util.Set<String> names) {
        var out = new StringBuilder(code.length());
        var depth = 0;
        var heads = new java.util.ArrayDeque<Integer>();
        var n = code.length();
        var i = 0;
        while (i < n) {
            var c = code.charAt(i);
            if (c == '"' || c == '\'') {
                var j = i + 1;
                while (j < n && code.charAt(j) != c) j += code.charAt(j) == '\\' ? 2 : 1;
                j = Math.min(n, j + 1);
                out.append(code, i, j);
                i = j;
                continue;
            }
            if (c == '[' && i + 1 < n && (code.charAt(i + 1) == '[' || code.charAt(i + 1) == '=')) {
                var j = i + 1;
                while (j < n && code.charAt(j) == '=') j++;
                if (j < n && code.charAt(j) == '[') {
                    var close = "]" + "=".repeat(j - i - 1) + "]";
                    var e = code.indexOf(close, j + 1);
                    e = e < 0 ? n : e + close.length();
                    out.append(code, i, e);
                    i = e;
                    continue;
                }
            }
            if (c == '-' && i + 1 < n && code.charAt(i + 1) == '-') {
                var e = code.indexOf('\n', i);
                e = e < 0 ? n : e;
                out.append(code, i, e);
                i = e;
                continue;
            }
            if (!Character.isLetter(c) && c != '_') {
                out.append(c);
                i++;
                continue;
            }
            var j = i;
            while (j < n && (Character.isLetterOrDigit(code.charAt(j)) || code.charAt(j) == '_')) j++;
            var word = code.substring(i, j);
            switch (word) {
                case "function", "if", "repeat" -> depth++;
                case "while", "for" -> {
                    heads.push(depth);
                    depth++;
                }
                case "do" -> {
                    var head = heads.peek();
                    if (head != null && head == depth - 1) {
                        heads.pop();
                    } else {
                        depth++;
                    }
                }
                case "end", "until" -> depth--;
                default -> {
                }
            }
            if (word.equals("local") && depth == 0) {
                var k = j;
                var declared = new ArrayList<String>();
                while (true) {
                    while (k < n && (Character.isWhitespace(code.charAt(k)) || code.charAt(k) < ' ')) k = skipMark(code, k);
                    var s = k;
                    while (k < n && (Character.isLetterOrDigit(code.charAt(k)) || code.charAt(k) == '_')) k++;
                    if (s == k) break;
                    declared.add(code.substring(s, k));
                    var save = k;
                    while (k < n && (Character.isWhitespace(code.charAt(k)) || code.charAt(k) < ' ')) k = skipMark(code, k);
                    if (k < n && code.charAt(k) == ',') {
                        k++;
                        continue;
                    }
                    k = save;
                    break;
                }
                if (declared.isEmpty() || declared.get(0).equals("function")) {
                    out.append(word);
                    i = j;
                    continue;
                }
                names.addAll(declared);
                var after = k;
                while (after < n && (Character.isWhitespace(code.charAt(after)) || code.charAt(after) < ' ')) after = skipMark(code, after);
                if (after < n && code.charAt(after) == '=' && (after + 1 >= n || code.charAt(after + 1) != '=')) {
                    i = j;
                    while (i < n && Character.isWhitespace(code.charAt(i))) i++;
                } else {
                    var m = j;
                    while (m < k) {
                        var e = skipMark(code, m);
                        if (code.charAt(m) == '\u0001') out.append(code, m, e);
                        m = e;
                    }
                    i = k;
                }
                continue;
            }
            out.append(word);
            i = j;
        }
        return out.toString();
    }

    private static int skipMark(String code, int k) {
        if (code.charAt(k) == '\u0001') {
            var e = code.indexOf('\u0002', k);
            return e < 0 ? code.length() : e + 1;
        }
        return k + 1;
    }

    private String stmt(Stmt s) {
        var savePre = pre;
        var saveHoisted = hoisted;
        pre = new ArrayList<>();
        hoisted = new ArrayList<>();
        var code = stmt0(s);
        var prelude = pre;
        var h = hoisted.isEmpty() ? "" : String.join(" ", hoisted) + " ";
        pre = savePre;
        hoisted = saveHoisted;
        if (prelude.isEmpty()) return LuaOut.at(s.line) + h + code;
        if (s instanceof Ast.LocalVar || s instanceof Ast.Deconstruct) return LuaOut.at(s.line) + h + String.join(" ", prelude) + " " + code;
        return LuaOut.at(s.line) + h + "do " + String.join(" ", prelude) + " " + code + " end";
    }

    private String stmt0(Stmt s) {
        if (s instanceof Ast.Block b) return "do " + stmtList(b.stmts) + LuaOut.at(b.endLine) + " end";
        if (s instanceof Ast.LocalVar lv) return localVar(lv);
        if (s instanceof Ast.Deconstruct d) return deconstruct(d.pattern, d.init, true);
        if (s instanceof Ast.LocalFunc lf) return localFunc(lf.decl);
        if (s instanceof Ast.ExprStmt es) return exprStmt(es.expr);
        if (s instanceof Ast.If ifs) return ifStmt(ifs);
        if (s instanceof Ast.While w) return whileStmt(w);
        if (s instanceof Ast.DoWhile dw) return doWhile(dw);
        if (s instanceof Ast.For f) return forStmt(f);
        if (s instanceof Ast.ForEach fe) return forEach(fe);
        if (s instanceof Ast.Return r) return returnStmt(r);
        if (s instanceof Ast.Break) return breakStmt();
        if (s instanceof Ast.Continue) return continueStmt();
        if (s instanceof Ast.Throw t) {
            if (t.value == null) return "CS.rethrow(__e)";
            return "CS.throw(" + conv(t.value) + ")";
        }
        if (s instanceof Ast.Try t) return tryStmt(t);
        if (s instanceof Ast.Switch sw) return switchStmt(sw);
        if (s instanceof Ast.Using u) return usingStmt(u);
        if (s instanceof Ast.Sync sy) return "do " + expr(sy.lock) + " " + stmtList(sy.body.stmts) + " end";
        if (s instanceof Ast.CheckedStmt cs) return "do " + stmtList(cs.body.stmts) + " end";
        if (s instanceof Ast.YieldReturn yr) {
            if (yr.value == null) return "do return end";
            return "__yield(" + convTo(yr.value, yr.value.target != null ? yr.value.target : yr.value.type) + ")";
        }
        if (s instanceof Ast.Labeled l) return "::" + Names.lua(l.label) + ":: " + stmt(l.body);
        if (s instanceof Ast.Goto g) {
            if (g.label != null) return STEP + "goto " + Names.lua(g.label);
            return caseJump(g);
        }
        return "";
    }

    private String localVar(Ast.LocalVar lv) {
        var sb = new StringBuilder();
        for (var d : lv.decls) {
            var local = d.sym;
            if (local == null) continue;
            if (lv.isConst && local.constValue != null) continue;
            if (sb.length() > 0) sb.append(' ');
            if (d.init == null) {
                var dv = local.type.isPrim() || a.isStructTable(local.type) ? defaultValue(local.type) : null;
                if (boxed.contains(local)) dv = boxInit(local.type, dv == null ? "nil" : dv);
                sb.append(declare(local.lua, dv));
                continue;
            }
            var mark = pre.size();
            String value = d.init instanceof Ast.ArrayInit ai ? arrayInit(ai, local.type) : convTo(d.init, local.type);
            value = copyValue(d.init, value, local.type);
            if (boxed.contains(local)) value = boxInit(local.type, value);
            if (pre.size() > mark) {
                var stmts = new ArrayList<>(pre.subList(mark, pre.size()));
                while (pre.size() > mark) pre.remove(pre.size() - 1);
                sb.append(declare(local.lua, null)).append(" do ").append(String.join(" ", stmts)).append(' ').append(local.lua).append(" = ").append(value).append(" end");
            } else {
                sb.append(declare(local.lua, value));
            }
            if (lv.isUsing) usingLocals.add(local.lua);
        }
        return sb.toString();
    }

    private final List<String> usingLocals = new ArrayList<>();

    private static String declare(String lua, @Nullable String value) {
        var spilled = lua.startsWith("__L[");
        if (value == null) return spilled ? "" : "local " + lua + ";";
        return (spilled ? "" : "local ") + lua + " = " + value + ";";
    }

    private String localFunc(Ast.MethodDecl md) {
        var m = md.sym;
        if (m == null || m.local == null) return "";
        var save = ctx;
        ctx = new Ctx(save, save.cls, save.isStatic, false);
        ctx.ret = m.isAsync ? a.stmts.asyncResult(m.ret, true) : m.ret;
        var traceName = save.name.isEmpty() ? m.name : save.name.replaceAll("^.*\\.", "");
        ctx.name = m.name;
        var localOrdinal = closureCount++;
        fname(md.line, clrClass(save.cls) + ".<" + hostName + ">g__" + m.name + "|" + hostOrdinal + "_" + localOrdinal + "(" + clrParams(m) + ")");
        var params = new ArrayList<String>();
        for (var p : md.params) params.add(p.sym == null ? Names.lua(p.name) : p.sym.lua);
        for (var tv : m.typeParams) {
            if (tv.newConstraint) params.add("__tp_" + Names.lua(tv.name));
        }
        var sb = new StringBuilder(m.local.lua).append(" = function(").append(String.join(", ", params)).append(") ").append(refPrologue(md.params));
        if (m.isIterator || md.body != null && CsStmts.containsYield(md.body)) {
            sb.append("return ").append(iteratorFn(m.ret)).append("(function(__yield) ").append(body(md.body, null, md.info, false)).append(" end) end");
        } else if (m.isAsync) {
            sb.append("return CS.async(function() ").append(body(md.body, md.exprBody, md.info, true)).append(" end) end");
        } else {
            sb.append(body(md.body, md.exprBody, md.info, !m.ret.isVoid()));
            sb.append(LuaOut.at(md.body == null ? md.line : md.body.endLine)).append(" end");
        }
        ctx = save;
        return sb.toString();
    }

    private String exprStmt(Expr e) {
        if (e instanceof Ast.Assign as) return assign(as, true);
        if (e instanceof Ast.IncDec id) return incDec(id, true);
        var code = e instanceof Ast.Call c && e.constant == null ? call(c) : expr(e);
        if (isCall(code)) return code;
        return "local _ = " + code;
    }

    private static boolean isCall(String code) {
        var s = LuaOut.strip(code).trim();
        if (!s.endsWith(")")) return false;
        if (s.startsWith("(")) return false;
        var depth = 0;
        {
            var i = 0;
            for (; i < s.length(); i++) {
                var c = s.charAt(i);
                if (c == '"') {
                    i++;
                    while (i < s.length() && s.charAt(i) != '"') {
                        if (s.charAt(i) == '\\') i++;
                        i++;
                    }
                    continue;
                }
                if (c == '(') depth++;
                if (c == ')') depth--;
                if (depth == 0 && (c == ' ' || c == '+' || c == '-' || c == '*' || c == '/' || c == '=' || c == '<' || c == '>' || c == '~') && i < s.length() - 1) return false;
            }
        }
        return true;
    }

    private String ifStmt(Ast.If ifs) {
        var sb = new StringBuilder();
        var cur = ifs;
        var first = true;
        while (true) {
            var savePre = pre;
            pre = new ArrayList<>();
            var c = cond(cur.cond);
            var condPre = pre;
            pre = savePre;
            if (!condPre.isEmpty()) {
                if (first) {
                    pre.addAll(condPre);
                } else {
                    sb.append("else ").append(String.join(" ", condPre)).append(" if ").append(c).append(" then ").append(branch(cur.then));
                    if (cur.els != null) sb.append(" else ").append(branch(cur.els));
                    sb.append(" end end");
                    return sb.toString();
                }
            }
            sb.append(first ? "if " : "elseif ").append(c).append(" then ").append(branch(cur.then));
            first = false;
            if (cur.els instanceof Ast.If next) {
                sb.append(' ');
                cur = next;
                continue;
            }
            if (cur.els != null) sb.append(" else ").append(branch(cur.els));
            sb.append(LuaOut.at(cur.endLine)).append(" end");
            return sb.toString();
        }
    }

    private String branch(Stmt s) {
        if (s instanceof Ast.Block b) return stmtList(b.stmts) + LuaOut.at(b.endLine);
        return stmt(s);
    }

    private Target pushLoop(boolean isLoop) {
        var id = ++labels;
        var t = new Target(isLoop, "__brk" + id, "__cont" + id, id);
        ctx.targets.add(t);
        return t;
    }

    private void popLoop() {
        ctx.targets.remove(ctx.targets.size() - 1);
    }

    private String whileStmt(Ast.While w) {
        var t = pushLoop(true);
        var savePre = pre;
        pre = new ArrayList<>();
        var c = cond(w.cond);
        var condPre = pre;
        pre = savePre;
        var body = branch(w.body);
        popLoop();
        var sb = new StringBuilder();
        if (condPre.isEmpty()) {
            sb.append("while ").append(c).append(" do ");
        } else {
            sb.append("while true do ").append(String.join(" ", condPre)).append(" if not ").append(c).append(" then break end ");
        }
        sb.append(LOOP_STEP).append("do ").append(body).append(" end");
        if (t.continued) sb.append(" ::").append(t.cont).append("::");
        sb.append(" end");
        if (t.broke) sb.append(" ::").append(t.brk).append("::");
        return countedLoop(sb.toString());
    }

    private String doWhile(Ast.DoWhile dw) {
        var t = pushLoop(true);
        var body = branch(dw.body);
        var savePre = pre;
        pre = new ArrayList<>();
        var c = cond(dw.cond);
        var condPre = pre;
        pre = savePre;
        popLoop();
        var sb = new StringBuilder("repeat ").append(LOOP_STEP).append("do ").append(body).append(" end");
        if (t.continued) sb.append(" ::").append(t.cont).append("::");
        sb.append(' ').append(String.join(" ", condPre)).append(" local __c").append(t.id).append(" = ").append(c).append(" until not __c").append(t.id);
        if (t.broke) sb.append(" ::").append(t.brk).append("::");
        return countedLoop(sb.toString());
    }

    private String forStmt(Ast.For f) {
        var numeric = numericFor(f);
        if (numeric != null) return countedLoop(numeric);
        var sb = new StringBuilder("do ");
        for (var i : f.init) sb.append(stmt(i)).append(' ');
        var t = pushLoop(true);
        if (f.cond == null) {
            sb.append("while true do ");
        } else {
            var savePre = pre;
            pre = new ArrayList<>();
            var c = cond(f.cond);
            if (pre.isEmpty()) sb.append("while ").append(c).append(" do ");
            else sb.append("while true do ").append(String.join(" ", pre)).append(" if not ").append(c).append(" then break end ");
            pre = savePre;
        }
        sb.append(LOOP_STEP).append("do ").append(branch(f.body)).append(" end");
        if (t.continued) sb.append(" ::").append(t.cont).append("::");
        for (var u : f.update) sb.append(' ').append(LuaOut.at(u.line)).append(stmtOf(u));
        popLoop();
        sb.append(" end");
        if (t.broke) sb.append(" ::").append(t.brk).append("::");
        sb.append(" end");
        return countedLoop(sb.toString());
    }

    private @Nullable String numericFor(Ast.For f) {
        if (f.init.size() != 1 || !(f.init.get(0) instanceof Ast.LocalVar lv) || lv.decls.size() != 1 || f.update.size() != 1) return null;
        var d = lv.decls.get(0);
        var v = d.sym;
        var init = d.init;
        if (v == null || init == null || init instanceof Ast.ArrayInit || !Type.resolve(v.type).isPrim(Type.T_INT)) return null;
        if (v.captured || boxed.contains(v) || v.lua.startsWith("__L[")) return null;
        if (!(f.cond instanceof Ast.Binary b) || b.operator != null || !(b.left instanceof Ast.Name ln && ln.sym == v)) return null;
        var op = b.op;
        if (!(op.equals("<") || op.equals("<=") || op.equals(">") || op.equals(">="))) return null;
        var bound = b.right;
        if (!Type.resolve(b.opType).isPrim(Type.T_INT) || !Type.resolve(bound.type).isPrim(Type.T_INT)) return null;
        var u = f.update.get(0);
        long step;
        if (u instanceof Ast.IncDec id && id.operator == null && id.target instanceof Ast.Name un && un.sym == v) {
            step = id.inc ? 1 : -1;
        } else if (u instanceof Ast.Assign as && as.operator == null && as.targetExpr instanceof Ast.Name an && an.sym == v
            && (as.op.equals("+=") || as.op.equals("-=")) && as.value.constant instanceof Integer k && k > 0) {
            step = as.op.equals("+=") ? k : -k;
        } else {
            return null;
        }
        if (step > 0 && (op.equals(">") || op.equals(">="))) return null;
        if (step < 0 && (op.equals("<") || op.equals("<="))) return null;
        if (bound.constant instanceof Integer k && (op.equals("<=") && k == Integer.MAX_VALUE || op.equals(">=") && k == Integer.MIN_VALUE)) return null;
        if (!stableBound(bound, f.body) || assigns(f.body, v)) return null;
        var savePre = pre;
        pre = new ArrayList<>();
        var start = convTo(init, v.type);
        var limit = convTo(bound, b.opType);
        var startPre = pre;
        pre = savePre;
        var last = switch (op) {
            case "<" -> "(" + limit + ") - 1";
            case ">" -> "(" + limit + ") + 1";
            default -> limit;
        };
        var t = pushLoop(true);
        var body = branch(f.body);
        popLoop();
        var inner = "do " + body + " end" + (t.continued ? " ::" + t.cont + "::" : "");
        return String.join(" ", startPre) + " " + chunkedFor(v.lua, start, last, step, inner, t.id, "CS") + (t.broke ? " ::" + t.brk + "::" : "");
    }

    private boolean stableBound(Expr e, Stmt body) {
        if (e.constant != null) return true;
        if (e instanceof Ast.Name n && n.sym instanceof LocalSym ls) return !ls.captured && !boxed.contains(ls) && !assigns(body, ls);
        if (e instanceof Ast.Select s && !s.nullCond && s.name.equals("Length") && Type.resolve(s.target.type) instanceof Type.ArrayType
            && s.target instanceof Ast.Name n && n.sym instanceof LocalSym ls) {
            return !ls.captured && !boxed.contains(ls) && !assigns(body, ls);
        }
        if (e instanceof Ast.Binary b && b.operator == null && (b.op.equals("+") || b.op.equals("-") || b.op.equals("*") || b.op.equals("/"))) {
            return stableBound(b.left, body) && stableBound(b.right, body);
        }
        return false;
    }

    private static boolean assigns(Stmt s, LocalSym v) {
        var found = new boolean[1];
        new CsWalk() {
            @Override
            boolean expr(Expr e) {
                if (e instanceof Ast.Assign as && assignsTo(as.targetExpr, v)) found[0] = true;
                if (e instanceof Ast.IncDec id && id.target instanceof Ast.Name n && n.sym == v) found[0] = true;
                return !found[0];
            }
        }.visit(s);
        return found[0];
    }

    private static boolean assignsTo(Expr target, LocalSym v) {
        if (target instanceof Ast.Name n) return n.sym == v;
        if (target instanceof Ast.Tuple t) {
            for (var x : t.elems) {
                if (assignsTo(x, v)) return true;
            }
        }
        return false;
    }

    private boolean isLeaf(@Nullable Stmt block, @Nullable Expr exprBody) {
        var bad = new boolean[1];
        var w = new CsWalk() {
            @Override
            boolean stmt(Stmt s) {
                if (bad[0]) return false;
                if (!leafStmt(s)) bad[0] = true;
                return !bad[0];
            }

            @Override
            boolean expr(Expr e) {
                if (bad[0] || e instanceof Ast.Lambda) return false;
                if (!leafExpr(e)) bad[0] = true;
                return !bad[0];
            }
        };
        if (block != null) w.visit(block);
        if (exprBody != null) w.visit(exprBody);
        return !bad[0];
    }

    private boolean leafStmt(Stmt s) {
        if (s instanceof Ast.ForEach fe) return (fe.iterKind == 0 || fe.iterKind == 2) && fe.deconstruct == null;
        if (s instanceof Ast.Switch sw) {
            for (var c : sw.cases) {
                for (var l : c.labels) {
                    if (l instanceof Ast.Pattern p && !simplePattern(p)) return false;
                }
            }
            return true;
        }
        if (s instanceof Ast.LocalVar lv) return !lv.isUsing;
        return s instanceof Ast.Block || s instanceof Ast.ExprStmt || s instanceof Ast.If
            || s instanceof Ast.While || s instanceof Ast.DoWhile || s instanceof Ast.For || s instanceof Ast.Return
            || s instanceof Ast.Break || s instanceof Ast.Continue || s instanceof Ast.Empty || s instanceof Ast.Labeled
            || s instanceof Ast.Goto || s instanceof Ast.CheckedStmt || s instanceof Ast.Throw || s instanceof Ast.Try;
    }

    private static boolean simplePattern(Ast.Pattern p) {
        if (p instanceof Ast.BinPat bp) return simplePattern(bp.left) && simplePattern(bp.right);
        if (p instanceof Ast.NotPat np) return simplePattern(np.inner);
        return p instanceof Ast.TypePat || p instanceof Ast.ConstPat || p instanceof Ast.RelPat || p instanceof Ast.VarPat
            || p instanceof Ast.DiscardPat;
    }

    private boolean plainType(Type t) {
        t = Type.resolve(t);
        return t instanceof Type.Prim || a.isString(t) || a.isEnum(t);
    }

    private static boolean isNullLiteral(Expr e) {
        return e instanceof Ast.Literal lit && lit.kind == Ast.Literal.NULL;
    }

    private boolean leafMember(@Nullable Object sym) {
        if (sym == null || sym instanceof LocalSym || sym instanceof FieldSym || sym instanceof ClassSym) return true;
        if (sym instanceof PropSym p) {
            if (p.field != null && !p.viaAccessors) return true;
            return p.owner.library && !p.owner.isInterface() && !p.owner.name.equals("Lazy") && !p.owner.name.equals("Task");
        }
        return false;
    }

    private boolean leafExpr(Expr e) {
        if (e instanceof Ast.Literal || e instanceof Ast.This || e instanceof Ast.Default || e instanceof Ast.Tuple || e instanceof Ast.Cond
            || e instanceof Ast.NewArray || e instanceof Ast.ArrayInit || e instanceof Ast.CheckedExpr || e instanceof Ast.SizeOf
            || e instanceof Ast.MethodRef || e instanceof Ast.DeclExpr || e instanceof Ast.As || e instanceof Ast.AnonObj
            || e instanceof Ast.Range) {
            return true;
        }
        if (e instanceof Ast.Name n) return leafMember(n.sym);
        if (e instanceof Ast.Select s) return leafMember(s.sym);
        if (e instanceof Ast.Index ix) {
            var tt = Type.resolve(ix.target.type);
            if (tt instanceof Type.ArrayType || a.isString(tt)) return true;
            if (!(ix.sym instanceof PropSym p) || !p.owner.library || p.owner.isInterface()) return false;
            for (var x : ix.args) {
                if (!plainType(x.type)) return false;
            }
            return true;
        }
        if (e instanceof Ast.Unary u) return u.operator == null || u.operator.owner.library;
        if (e instanceof Ast.IncDec id) return id.operator == null || id.operator.owner.library;
        if (e instanceof Ast.Cast c) return c.operator == null || c.operator.owner.library;
        if (e instanceof Ast.Binary b) {
            if (b.operator != null && !b.operator.owner.library) return false;
            if (b.op.equals("+") && a.isString(b.opType)) return plainType(b.left.type) && plainType(b.right.type);
            if ((b.op.equals("==") || b.op.equals("!=")) && !isNullLiteral(b.left) && !isNullLiteral(b.right)) {
                return plainType(b.left.type) && plainType(b.right.type);
            }
            return true;
        }
        if (e instanceof Ast.Assign as) {
            if (as.operator != null && !as.operator.owner.library) return false;
            if (as.op.equals("+=") && a.isString(as.opType)) return plainType(as.value.type);
            return true;
        }
        if (e instanceof Ast.IsPattern ip) return simplePattern(ip.pattern);
        if (e instanceof Ast.SwitchExpr sw) {
            for (var c : sw.cases) {
                for (var l : c.labels) {
                    if (l instanceof Ast.Pattern p && !simplePattern(p)) return false;
                }
            }
            return true;
        }
        if (e instanceof Ast.Interp in) {
            for (var p : in.parts) {
                if (p instanceof Ast.InterpHole h && !plainType(h.expr.type)) return false;
            }
            return true;
        }
        if (e instanceof Ast.Call c) {
            var m = c.method;
            if (m == null || !m.owner.library || c.extensionCall || m.owner.isInterface()) return false;
            if (!m.isStatic()) {
                var target = c.target;
                if (target == null || !plainType(target.type)) return false;
            }
            for (var arg : c.args) {
                if (!plainType(arg.expr.type)) return false;
            }
            return true;
        }
        if (e instanceof Ast.New n) {
            var k = n.ctor;
            if (k == null || !k.owner.library || n.init != null || n.anon != null) return false;
            for (var arg : n.args) {
                if (!plainType(arg.expr.type)) return false;
            }
            return true;
        }
        return false;
    }

    private String stmtOf(Expr e) {
        var savePre = pre;
        pre = new ArrayList<>();
        var code = exprStmt(e);
        var p = pre;
        pre = savePre;
        if (p.isEmpty()) return code + ";";
        return "do " + String.join(" ", p) + " " + code + " end";
    }

    private String forEach(Ast.ForEach fe) {
        var it = expr(fe.iterable);
        var t = pushLoop(true);
        var elem = fe.elemType;
        var bind = new StringBuilder();
        String var;
        if (fe.deconstruct != null) {
            var = "__v" + t.id;
            bind.append(deconstructValue(fe.deconstruct, var, elem, true));
        } else {
            var local = fe.sym;
            var = "__v" + t.id;
            if (local != null) {
                var value = local.type.isUnknown() || Type.same(local.type, elem) ? var : convert(var, elem, local.type, true);
                value = a.isStructTable(elem) ? "CS.copy(" + value + ")" : value;
                bind.append(declare(local.lua, value)).append(' ');
            }
        }
        var body = branch(fe.body);
        popLoop();
        if (fe.iterKind == 0 || fe.iterKind == 2) {
            var array = fe.iterKind == 0;
            var src = (array ? "__a" : "__s") + t.id;
            var idx = "__i" + t.id;
            var inner = "local " + var + " = " + (array ? src + "[" + idx + "]" : "string.byte(" + src + ", " + idx + ")") + " " + bind
                + "do " + body + " end" + (t.continued ? " ::" + t.cont + "::" : "");
            return countedLoop("local " + src + " = " + it + "; if " + src + " == nil then CS.npe() end "
                + chunkedFor(idx, array ? "0" : "1", array ? src + ".n - 1" : "#" + src, 1, inner, t.id, "CS") + (t.broke ? " ::" + t.brk + "::" : ""));
        }
        var sb = new StringBuilder();
        switch (fe.iterKind) {
            case 0 -> {
                var arr = "__a" + t.id;
                sb.append("local ").append(arr).append(" = ").append(it).append("; if ").append(arr).append(" == nil then CS.npe() end for __i").append(t.id)
                    .append(" = 0, ").append(arr).append(".n - 1 do local ").append(var).append(" = ").append(arr).append("[__i").append(t.id).append("] ");
            }
            case 2 -> {
                var str = "__s" + t.id;
                sb.append("local ").append(str).append(" = ").append(it).append("; if ").append(str).append(" == nil then CS.npe() end for __i").append(t.id)
                    .append(" = 1, #").append(str).append(" do local ").append(var).append(" = string.byte(").append(str).append(", __i").append(t.id).append(") ");
            }
            default -> sb.append("for _, ").append(var).append(" in CS.iter(").append(it).append(") do ");
        }
        sb.append(bind).append(LOOP_STEP).append("do ").append(body).append(" end");
        if (t.continued) sb.append(" ::").append(t.cont).append("::");
        sb.append(" end");
        if (t.broke) sb.append(" ::").append(t.brk).append("::");
        return countedLoop(sb.toString());
    }

    private String returnStmt(Ast.Return r) {
        var keep = keepCount();
        if (ctx.isIterator) return keep + "do return end";
        var value = r.value == null ? null : copyValue(r.value, convTo(r.value, ctx.ret.isVoid() ? r.value.type : ctx.ret), ctx.ret);
        if (ctx.tryClosure) {
            markReturn();
            return keep + (value == null ? "do return 1 end" : "do return 1, " + value + " end");
        }
        if (value == null) return keep + (ctx.isCtor ? "do return this end" : "do return end");
        return keep + "do return (" + value + ") end";
    }

    private void markReturn() {
        for (var c = ctx; c != null && c.tryClosure; c = c.parent) c.returned = true;
        if (ctx.parent != null) ctx.parent.returned = ctx.parent.returned || ctx.tryClosure && ctx.parent.tryClosure;
    }

    private String breakStmt() {
        var t = innermost(false);
        if (t == null) return "do break end";
        var local = ctx.targets.contains(t);
        if (!local) {
            ctx.escapes.add(t);
            return "do return 2, " + t.id + " end";
        }
        t.broke = true;
        return "goto " + t.brk;
    }

    private String continueStmt() {
        var t = innermost(true);
        if (t == null) return "";
        var local = ctx.targets.contains(t);
        if (!local) {
            ctx.escapes.add(t);
            return "do return 3, " + t.id + " end";
        }
        t.continued = true;
        return "goto " + t.cont;
    }

    private @Nullable Target innermost(boolean loopOnly) {
        for (var c = ctx; c != null; c = c.parent) {
            for (var i = c.targets.size() - 1; i >= 0; i--) {
                var t = c.targets.get(i);
                if (!loopOnly || t.isLoop) return t;
            }
            if (!c.tryClosure) break;
        }
        return null;
    }

    private String tryStmt(Ast.Try t) {
        var save = ctx;
        ctx = new Ctx(save, save.cls, save.isStatic, true);
        ctx.ret = save.ret;
        ctx.name = save.name;
        ctx.isIterator = save.isIterator;
        var body = stmtList(t.body.stmts) + LuaOut.at(t.body.endLine);
        var bodyCtx = ctx;
        String catcher = "nil";
        Ctx catchCtx = null;
        if (!t.catches.isEmpty()) {
            ctx = new Ctx(save, save.cls, save.isStatic, true);
            ctx.ret = save.ret;
            ctx.name = save.name;
            ctx.isIterator = save.isIterator;
            var sb = new StringBuilder(LuaOut.at(t.catches.get(0).line)).append("function(__e) ");
            fname(t.catches.get(0).line, "");
            for (var c : t.catches) {
                var test = c.types.isEmpty() ? "true" : isaTest("__e", c.types.get(0).resolved);
                if (c.when != null) {
                    var savePre = pre;
                    pre = new ArrayList<>();
                    var bindName = c.sym == null ? "" : declare(c.sym.lua, "__e") + " ";
                    var w = cond(c.when);
                    var wp = pre;
                    pre = savePre;
                    sb.append(LuaOut.at(c.line)).append("if ").append(test).append(" and (function() ").append(bindName).append(String.join(" ", wp)).append(" return ").append(w).append(" end)() then ");
                } else {
                    sb.append(LuaOut.at(c.line)).append("if ").append(test).append(" then ");
                }
                if (c.sym != null) sb.append(declare(c.sym.lua, "__e")).append(' ');
                sb.append(stmtList(c.body.stmts)).append(LuaOut.at(c.body.endLine)).append(" return end ");
            }
            sb.append("return CS.NOMATCH end");
            catcher = sb.toString();
            catchCtx = ctx;
        }
        String fin = "nil";
        Ctx finCtx = null;
        if (t.fin != null) {
            ctx = new Ctx(save, save.cls, save.isStatic, true);
            ctx.ret = save.ret;
            ctx.name = save.name;
            fname(t.fin.line, "");
            fin = LuaOut.at(t.fin.line) + "function() " + stmtList(t.fin.stmts) + LuaOut.at(t.fin.endLine) + " end";
            finCtx = ctx;
        }
        ctx = save;
        fname(t.line, "");
        var call = LuaOut.at(t.line) + "CS.try(function() " + body + " end, " + catcher + ", " + fin + ")";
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
        return dispatch(call, returned, escapes);
    }

    private String dispatch(String call, boolean returned, Set<Target> escapes) {
        if (!returned && escapes.isEmpty()) return call;
        var sb = new StringBuilder("local __c, __v = ").append(call).append("; ");
        if (returned) {
            if (ctx.tryClosure) {
                markReturn();
                sb.append("if __c == 1 then return 1, __v end ");
            } else if (ctx.isCtor) {
                sb.append("if __c == 1 then return this end ");
            } else {
                sb.append("if __c == 1 then return __v end ");
            }
        }
        for (var target : escapes) {
            var local = ctx.targets.contains(target);
            if (local) {
                target.broke = true;
                target.continued = true;
                sb.append("if __c == 2 and __v == ").append(target.id).append(" then goto ").append(target.brk).append(" end ");
                sb.append("if __c == 3 and __v == ").append(target.id).append(" then goto ").append(target.cont).append(" end ");
            } else {
                ctx.escapes.add(target);
                sb.append("if __c == 2 or __c == 3 then return __c, __v end ");
            }
        }
        return "do " + sb + "end";
    }

    private String usingStmt(Ast.Using u) {
        var sb = new StringBuilder();
        String res;
        if (u.decl != null) {
            sb.append(localVar(u.decl)).append(' ');
            var d = u.decl.decls.get(0);
            res = d.sym == null ? "nil" : d.sym.lua;
        } else if (u.expr != null) {
            res = tmp();
            sb.append("local ").append(res).append(" = ").append(expr(u.expr)).append("; ");
        } else {
            res = "nil";
        }
        var save = ctx;
        ctx = closureCtx(save);
        var body = branch(u.body);
        var inner = ctx;
        ctx = save;
        sb.append(dispatch("CS.using(" + res + ", function() " + body + " end)", inner.returned, inner.escapes));
        return "do " + sb + " end";
    }

    private Ctx closureCtx(Ctx save) {
        var c = new Ctx(save, save.cls, save.isStatic, true);
        c.ret = save.ret;
        c.name = save.name;
        c.isIterator = save.isIterator;
        return c;
    }

    private String usingRest(Ast.LocalVar lv, List<Stmt> rest) {
        var names = new ArrayList<String>();
        for (var d : lv.decls) {
            if (d.sym != null) names.add(isBoxed(d.sym) ? d.sym.lua + ".v" : d.sym.lua);
        }
        var save = ctx;
        ctx = closureCtx(save);
        var body = "function() " + stmtList(rest) + " end";
        var inner = ctx;
        ctx = save;
        for (var k = names.size() - 1; k >= 1; k--) body = "function() return CS.using(" + names.get(k) + ", " + body + ") end";
        var first = names.isEmpty() ? "nil" : names.get(0);
        return dispatch("CS.using(" + first + ", " + body + ")", inner.returned, inner.escapes);
    }

    private String switchStmt(Ast.Switch sw) {
        if (hasCaseJumps(sw)) return switchWithJumps(sw);
        var saveEnds = nestedEnds;
        nestedEnds = 0;
        var sel = tmp();
        var t = pushLoop(false);
        var sb = new StringBuilder("local ").append(sel).append(" = ").append(expr(sw.selector)).append("; ");
        var first = true;
        Ast.Case defaultCase = null;
        var st = Type.resolve(sw.selector.type);
        for (var c : sw.cases) {
            if (c.isDefault && c.labels.isEmpty()) {
                defaultCase = c;
                continue;
            }
            var savePre = pre;
            pre = new ArrayList<>();
            var tests = new ArrayList<String>();
            var binds = new StringBuilder();
            for (var label : c.labels) {
                if (label instanceof Ast.Pattern p) tests.add(patternTest(sel, p, st, binds));
            }
            var test = tests.isEmpty() ? "false" : String.join(" or ", tests);
            var condPre = pre;
            pre = savePre;
            var body = new StringBuilder(binds);
            if (c.guard != null) {
                var savePre2 = pre;
                pre = new ArrayList<>();
                var g = cond(c.guard);
                var gp = pre;
                pre = savePre2;
                test = "(function() " + String.join(" ", condPre) + " if not " + test + " then return false end " + binds + String.join(" ", gp) + " return " + g + " end)()";
                condPre = List.of();
            }
            body.append(stmtList(c.body));
            if (!condPre.isEmpty()) {
                sb.append(first ? "" : "else ").append(String.join(" ", condPre)).append(" if ").append(test).append(" then ").append(body).append(' ');
                nestedEnds++;
            } else {
                sb.append(first ? "if " : "elseif ").append(test).append(" then ").append(body).append(' ');
            }
            if (c.isDefault) defaultCase = c;
            first = false;
        }
        if (defaultCase != null && defaultCase.labels.isEmpty()) {
            if (first) sb.append("do ").append(stmtList(defaultCase.body)).append(" end ");
            else sb.append("else ").append(stmtList(defaultCase.body)).append(' ');
        }
        if (!first) sb.append("end ");
        while (nestedEnds > 0) {
            sb.append("end ");
            nestedEnds--;
        }
        nestedEnds = saveEnds;
        popLoop();
        var code = "do " + sb + "end";
        if (t.broke) code = code + " ::" + t.brk + "::";
        return "do " + code + " end";
    }

    private int nestedEnds;

    private record JumpFrame(Target target, String var, Map<Object, Integer> cases, int defaultIndex) {
    }

    private final ArrayList<JumpFrame> jumpFrames = new ArrayList<>();

    private static boolean hasCaseJumps(Ast.Switch sw) {
        var found = new boolean[1];
        var w = new CsWalk() {
            @Override
            boolean stmt(Stmt s) {
                if (s instanceof Ast.Goto g && (g.caseValue != null || g.isDefault)) found[0] = true;
                return !found[0] && !(s instanceof Ast.Switch) && !(s instanceof Ast.LocalFunc);
            }

            @Override
            boolean expr(Expr e) {
                return !found[0] && !(e instanceof Ast.Lambda);
            }
        };
        for (var c : sw.cases) w.stmts(c.body);
        return found[0];
    }

    private String switchWithJumps(Ast.Switch sw) {
        var sel = tmp();
        var selector = expr(sw.selector);
        var t = pushLoop(false);
        var jump = "__g" + t.id;
        var pick = "__k" + t.id;
        var cases = new HashMap<Object, Integer>();
        var defaultIndex = 0;
        for (var i = 0; i < sw.cases.size(); i++) {
            var c = sw.cases.get(i);
            if (c.isDefault) defaultIndex = i + 1;
            for (var label : c.labels) {
                if (label instanceof Ast.ConstPat cp && cp.value.constant != null) cases.putIfAbsent(CsStmts.constKey(cp.value.constant), i + 1);
            }
        }
        jumpFrames.add(new JumpFrame(t, jump, cases, defaultIndex));
        var st = Type.resolve(sw.selector.type);
        var dispatch = new StringBuilder();
        var bodies = new StringBuilder();
        var ends = 0;
        var first = true;
        for (var i = 0; i < sw.cases.size(); i++) {
            var c = sw.cases.get(i);
            var binds = new StringBuilder();
            if (!c.labels.isEmpty()) {
                var savePre = pre;
                pre = new ArrayList<>();
                var tests = new ArrayList<String>();
                for (var label : c.labels) {
                    if (label instanceof Ast.Pattern p) tests.add(patternTest(sel, p, st, binds));
                }
                var test = tests.isEmpty() ? "false" : String.join(" or ", tests);
                List<String> condPre = pre;
                pre = savePre;
                if (c.guard != null) {
                    var savePre2 = pre;
                    pre = new ArrayList<>();
                    var g = cond(c.guard);
                    var gp = pre;
                    pre = savePre2;
                    test = "(function() " + String.join(" ", condPre) + " if not " + test + " then return false end " + binds + String.join(" ", gp) + " return " + g + " end)()";
                    condPre = List.of();
                }
                if (!condPre.isEmpty()) {
                    dispatch.append(first ? "" : "else ").append(String.join(" ", condPre)).append(" if ").append(test).append(" then ");
                    ends++;
                } else {
                    dispatch.append(first ? "if " : "elseif ").append(test).append(" then ");
                }
                dispatch.append(jump).append(" = ").append(i + 1).append(' ');
                first = false;
            }
            bodies.append(i == 0 ? "if " : "elseif ").append(pick).append(" == ").append(i + 1).append(" then ").append(binds).append(stmtList(c.body)).append(' ');
        }
        jumpFrames.remove(jumpFrames.size() - 1);
        popLoop();
        if (first) {
            dispatch.append(jump).append(" = ").append(defaultIndex).append(' ');
        } else {
            dispatch.append("else ").append(jump).append(" = ").append(defaultIndex).append(" end ");
        }
        for (; ends > 0; ends--) dispatch.append("end ");
        if (!sw.cases.isEmpty()) bodies.append("end ");
        var sb = new StringBuilder("local ").append(sel).append(" = ").append(selector).append("; local ").append(jump).append(", ").append(pick)
            .append(" repeat if ").append(jump).append(" == nil then ").append(dispatch).append("end ").append(pick).append(" = ").append(jump)
            .append("; ").append(jump).append(" = nil ").append(bodies).append("::").append(t.cont).append(":: until ").append(jump).append(" == nil");
        var code = "do " + sb + " end";
        if (t.broke) code = code + " ::" + t.brk + "::";
        return "do " + code + " end";
    }

    private String caseJump(Ast.Goto g) {
        if (jumpFrames.isEmpty()) return "";
        var f = jumpFrames.get(jumpFrames.size() - 1);
        Integer index;
        if (g.isDefault) {
            index = f.defaultIndex() > 0 ? f.defaultIndex() : null;
        } else {
            var v = g.caseValue == null ? null : g.caseValue.constant;
            index = v == null ? null : f.cases().get(CsStmts.constKey(v));
        }
        if (index == null) return "";
        var t = f.target();
        var set = STEP + f.var() + " = " + index + " ";
        if (!ctx.targets.contains(t)) {
            ctx.escapes.add(t);
            return set + "do return 3, " + t.id + " end";
        }
        t.continued = true;
        return set + "goto " + t.cont;
    }

    private String patternTest(String v, Ast.Pattern p, Type matched, StringBuilder binds) {
        if (p instanceof Ast.DiscardPat) return "true";
        if (p instanceof Ast.VarPat vp) {
            if (vp.sym != null) binds.append(declare(vp.sym.lua, v)).append(' ');
            return "true";
        }
        if (p instanceof Ast.TypePat tp) {
            var test = isaTest(v, tp.type);
            if (tp.sym != null) binds.append(declare(tp.sym.lua, convert(v, matched, tp.type, true))).append(' ');
            return test;
        }
        if (p instanceof Ast.ConstPat cp) {
            var asType = ex.constTypes.get(cp);
            if (asType != null) return isaTest(v, asType);
            if (cp.value instanceof Ast.Literal lit && lit.kind == Ast.Literal.NULL) return "(" + v + " == nil)";
            var c = cp.value.constant;
            if (c == null) return "false";
            var target = Type.resolve(matched);
            if (a.isObject(target) || target instanceof ClassType ct && ct.sym.isInterface() || target instanceof Type.TypeVar) {
                return "CS.matchConst(" + v + ", " + constant(c, cp.value.type) + ", " + Names.quote(kind(cp.value.type)) + ")";
            }
            if (target.isPrim(Type.T_DECIMAL)) return "CS.Decimal.Equals(" + v + ", " + constant(c, Type.DECIMAL) + ")";
            if (a.isNullable(target) && a.nullableInner(target).isPrim(Type.T_DECIMAL)) return "CS.Decimal.Equals(" + v + ", " + constant(c, Type.DECIMAL) + ")";
            var t = a.isNullable(target) ? a.nullableInner(target) : target;
            if (t.isPrim(Type.T_LONG) || t.isPrim(Type.T_ULONG)) return "CS.leq(" + v + ", " + constant(c, t) + ")";
            return "(" + v + " == " + constant(c, cp.value.target != null ? cp.value.target : cp.value.type) + ")";
        }
        if (p instanceof Ast.RelPat rp) {
            var c = rp.value.constant;
            if (c == null) return "false";
            var t = Type.resolve(matched);
            if (a.isNullable(t)) t = a.nullableInner(t);
            var k = constant(c, rp.value.target != null ? rp.value.target : rp.value.type);
            if (a.isObject(t)) return "CS.matchRel(" + v + ", " + Names.quote(rp.op) + ", " + k + ")";
            if (t.isPrim(Type.T_LONG)) return "(" + v + " ~= nil and CS.lcompare(" + v + ", " + k + ") " + rp.op + " 0)";
            if (t.isPrim(Type.T_DECIMAL)) return "(" + v + " ~= nil and CS.Decimal.CompareTo(" + v + ", " + k + ") " + rp.op + " 0)";
            return "(" + v + " ~= nil and " + v + " " + rp.op + " " + k + ")";
        }
        if (p instanceof Ast.BinPat bp) {
            if (bp.and) {
                var narrowed = bp.left instanceof Ast.TypePat ltp && !ltp.type.isUnknown() ? ltp.type : matched;
                return "(" + patternTest(v, bp.left, matched, binds) + " and " + patternTestLater(v, bp.right, narrowed, binds) + ")";
            }
            var ignore = new StringBuilder();
            return "(" + patternTest(v, bp.left, matched, ignore) + " or " + patternTest(v, bp.right, matched, ignore) + ")";
        }
        if (p instanceof Ast.NotPat np) {
            var inner = new StringBuilder();
            var test = patternTest(v, np.inner, matched, inner);
            if (inner.length() > 0) binds.append(inner);
            return "not " + test;
        }
        if (p instanceof Ast.RecordPat rp) {
            var tests = new ArrayList<String>();
            var t = Type.resolve(rp.type);
            if (rp.typeNode != null) tests.add(isaTest(v, t));
            else tests.add("(" + v + " ~= nil)");
            var parts = new ArrayList<String>();
            if (a.isTuple(t)) {
                for (var i = 0; i < rp.subs.size(); i++) parts.add(v + "[" + (i + 1) + "]");
            } else if (rp.deconstruct != null) {
                var tmps = new ArrayList<String>();
                for (var i = 0; i < rp.subs.size(); i++) tmps.add(tmp());
                binds.append(deconstructCall(rp.deconstruct, v, tmps));
                parts.addAll(tmps);
            }
            var subTypes = recordPartTypes(rp, t);
            var inner = new StringBuilder();
            for (var i = 0; i < rp.subs.size(); i++) {
                var part = i < parts.size() ? parts.get(i) : "nil";
                var sub = rp.subs.get(i);
                var pv = tmp();
                inner.append("local ").append(pv).append(" = ").append(part).append("; ");
                var st = patternTest(pv, sub, i < subTypes.size() ? subTypes.get(i) : Type.UNKNOWN, inner);
                tests.add("(function() " + binds + inner + " return " + st + " end)()");
            }
            if (rp.sym != null) binds.append(declare(rp.sym.lua, v)).append(' ');
            return recordPatternFunction(v, rp, t, binds);
        }
        if (p instanceof Ast.PropPat pp) return propPatternFunction(v, pp, binds);
        if (p instanceof Ast.ListPat lp) return listPatternFunction(v, lp, matched, binds);
        return "false";
    }

    private String patternTestLater(String v, Ast.Pattern p, Type matched, StringBuilder binds) {
        return patternTest(v, p, matched, binds);
    }

    private List<Type> recordPartTypes(Ast.RecordPat rp, Type t) {
        var out = new ArrayList<Type>();
        if (a.isTuple(t)) return ((ClassType) t).args;
        if (rp.deconstruct != null) {
            var map = Types.siteBindings(t);
            for (var p : rp.deconstruct.params) out.add(Types.subst(p, map));
        }
        return out;
    }

    private String recordPatternFunction(String v, Ast.RecordPat rp, Type t, StringBuilder binds) {
        var names = new ArrayList<String>();
        collectBindings(rp, names);
        var sb = new StringBuilder("(function(__pv) ");
        var test = new StringBuilder();
        sb.append(recordBody("__pv", rp, t));
        sb.append(" end)(").append(v).append(")");
        declareBindings(names);
        return sb.toString();
    }

    private String recordBody(String v, Ast.RecordPat rp, Type t) {
        var sb = new StringBuilder();
        if (rp.typeNode != null) sb.append("if not ").append(isaTest(v, t)).append(" then return false end ");
        else sb.append("if ").append(v).append(" == nil then return false end ");
        var subTypes = recordPartTypes(rp, t);
        var parts = new ArrayList<String>();
        if (a.isTuple(t)) {
            for (var i = 0; i < rp.subs.size(); i++) parts.add(v + "[" + (i + 1) + "]");
        } else if (rp.deconstruct != null) {
            var tmps = new ArrayList<String>();
            for (var i = 0; i < rp.subs.size(); i++) tmps.add(tmp());
            sb.append(deconstructCall(rp.deconstruct, v, tmps));
            parts.addAll(tmps);
        }
        for (var i = 0; i < rp.subs.size(); i++) {
            var part = i < parts.size() ? parts.get(i) : "nil";
            var binds = new StringBuilder();
            var test = patternTestAssign(part, rp.subs.get(i), i < subTypes.size() ? subTypes.get(i) : Type.UNKNOWN);
            sb.append("if not ").append(test).append(" then return false end ");
        }
        if (rp.sym != null) sb.append(rp.sym.lua).append(" = ").append(v).append("; ");
        sb.append("return true");
        return sb.toString();
    }

    private String patternTestAssign(String v, Ast.Pattern p, Type matched) {
        var binds = new StringBuilder();
        var test = patternTest(v, p, matched, binds);
        if (binds.length() == 0) return test;
        var assigns = binds.toString().replace("local ", "");
        return "(function() if " + test + " then " + assigns + " return true end return false end)()";
    }

    private void declareBindings(List<String> names) {
        var locals = new ArrayList<String>();
        for (var n : names) {
            if (!n.startsWith("__L[")) locals.add(n);
        }
        if (!locals.isEmpty()) hoist("local " + String.join(", ", locals) + ";");
    }

    private void collectBindings(Ast.Pattern p, List<String> names) {
        if (p instanceof Ast.TypePat tp && tp.sym != null) {
            names.add(tp.sym.lua);
        } else if (p instanceof Ast.VarPat vp && vp.sym != null) {
            names.add(vp.sym.lua);
        } else if (p instanceof Ast.RecordPat rp) {
            for (var s : rp.subs) collectBindings(s, names);
            if (rp.sym != null) names.add(rp.sym.lua);
        } else if (p instanceof Ast.PropPat pp) {
            for (var s : pp.subs) collectBindings(s, names);
            if (pp.sym != null) names.add(pp.sym.lua);
        } else if (p instanceof Ast.ListPat lp) {
            for (var s : lp.elems) collectBindings(s, names);
            if (lp.sym != null) names.add(lp.sym.lua);
        } else if (p instanceof Ast.SlicePat sp && sp.inner != null) {
            collectBindings(sp.inner, names);
        } else if (p instanceof Ast.BinPat bp) {
            collectBindings(bp.left, names);
            collectBindings(bp.right, names);
        } else if (p instanceof Ast.NotPat np) {
            collectBindings(np.inner, names);
        }
    }

    private String propPatternFunction(String v, Ast.PropPat pp, StringBuilder binds) {
        var names = new ArrayList<String>();
        collectBindings(pp, names);
        declareBindings(names);
        var sb = new StringBuilder("(function(__pv) ");
        var t = Type.resolve(pp.type);
        if (pp.typeNode != null) sb.append("if not ").append(isaTest("__pv", t)).append(" then return false end ");
        else sb.append("if __pv == nil then return false end ");
        for (var i = 0; i < pp.paths.size(); i++) {
            var members = i < pp.members.size() ? pp.members.get(i) : List.<Object>of();
            var cur = "__pv";
            var curType = t;
            var access = new StringBuilder();
            for (var m : members) {
                var nxt = tmp();
                String read;
                if (m instanceof PropSym ps) {
                    read = propRead(cur, ps, curType);
                    curType = Types.subst(ps.type, Types.siteBindings(curType));
                } else if (m instanceof FieldSym fs) {
                    read = fs.template != null ? template(fs.template, cur, List.of(), null) : cur + "." + fs.lua;
                    curType = Types.subst(fs.type, Types.siteBindings(curType));
                } else {
                    read = "CS.len(" + cur + ")";
                    curType = Type.INT;
                }
                access.append("local ").append(nxt).append(" = ").append(cur).append(" ~= nil and ").append(read).append(" or nil; ");
                cur = nxt;
            }
            sb.append(access);
            sb.append("if not ").append(patternTestAssign(cur, pp.subs.get(i), curType)).append(" then return false end ");
        }
        if (pp.sym != null) sb.append(pp.sym.lua).append(" = __pv; ");
        sb.append("return true end)(").append(v).append(")");
        return sb.toString();
    }

    private String listPatternFunction(String v, Ast.ListPat lp, Type matched, StringBuilder binds) {
        var names = new ArrayList<String>();
        collectBindings(lp, names);
        declareBindings(names);
        var sb = new StringBuilder("(function(__pv) if __pv == nil then return false end local __n = CS.len(__pv) ");
        var slice = -1;
        for (var i = 0; i < lp.elems.size(); i++) {
            if (lp.elems.get(i) instanceof Ast.SlicePat) slice = i;
        }
        var n = lp.elems.size();
        if (slice < 0) sb.append("if __n ~= ").append(n).append(" then return false end ");
        else sb.append("if __n < ").append(n - 1).append(" then return false end ");
        for (var i = 0; i < n; i++) {
            var el = lp.elems.get(i);
            if (el instanceof Ast.SlicePat sp) {
                if (sp.inner != null) {
                    var sv = tmp();
                    sb.append("local ").append(sv).append(" = CS.slice(__pv, ").append(i).append(", __n - ").append(n - 1 - i).append(") ");
                    sb.append("if not ").append(patternTestAssign(sv, sp.inner, matched)).append(" then return false end ");
                }
                continue;
            }
            var idx = slice >= 0 && i > slice ? "__n - " + (n - i) : Integer.toString(i);
            var ev = tmp();
            sb.append("local ").append(ev).append(" = CS.at(__pv, ").append(idx).append(") ");
            sb.append("if not ").append(patternTestAssign(ev, el, lp.elemType)).append(" then return false end ");
        }
        if (lp.sym != null) sb.append(lp.sym.lua).append(" = __pv; ");
        sb.append("return true end)(").append(v).append(")");
        return sb.toString();
    }

    private String isaTest(String v, Type t) {
        t = Type.resolve(t);
        if (t.isUnknown()) return "true";
        if (a.isNullable(t)) t = a.nullableInner(t);
        if (t instanceof Type.Prim p) return "CS.isPrim(" + v + ", " + Names.quote(primName(p)) + ")";
        if (a.isString(t)) return "(type(" + v + ") == \"string\")";
        if (a.isObject(t)) return "(" + v + " ~= nil)";
        if (t instanceof Type.ArrayType) return "CS.isArray(" + v + ")";
        if (t instanceof Type.TypeVar) return "(" + v + " ~= nil)";
        var c = t.classSym();
        if (c == null) return "true";
        if (c.isEnum()) return "CS.isEnum(" + v + ", " + classRef(c) + ")";
        return "CS.isa(" + v + ", " + classRef(c) + ")";
    }

    static String primName(Type.Prim p) {
        return switch (p.tag) {
            case Type.T_INT -> "int";
            case Type.T_LONG -> "long";
            case Type.T_DOUBLE -> "double";
            case Type.T_FLOAT -> "float";
            case Type.T_BOOLEAN -> "bool";
            case Type.T_CHAR -> "char";
            case Type.T_DECIMAL -> "decimal";
            case Type.T_SHORT -> "short";
            case Type.T_UBYTE -> "byte";
            case Type.T_BYTE -> "sbyte";
            case Type.T_UINT -> "uint";
            case Type.T_ULONG -> "ulong";
            case Type.T_USHORT -> "ushort";
            default -> "int";
        };
    }

    private String conv(Expr e) {
        var code = expr(e);
        var target = e.target;
        if (target == null) return code;
        var uc = ex.userConversions.get(e);
        if (uc != null) return userConv(uc, code);
        return convert(code, e.type, target, false);
    }

    private String convTo(Expr e, Type to) {
        var code = expr(e);
        var uc = ex.userConversions.get(e);
        if (uc != null) return userConv(uc, code);
        if (e.target != null) return convert(code, e.type, e.target, false);
        if (to.isUnknown() || to.isVoid()) return code;
        return convert(code, e.type, to, false);
    }

    private String userConv(MethodSym op, String code) {
        if (op.template != null) return template(op.template, "nil", List.of(code), null);
        if (op.owner.library) return op.owner.lua + "." + op.lua + "(" + code + ")";
        return classRef(op.owner) + "." + op.lua + "(" + code + ")";
    }

    String convert(String code, Type from, Type to, boolean explicit) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (from.isUnknown() || to.isUnknown() || Type.same(from, to) || from == Type.NULL) return code;
        if (a.isNullable(to) && !a.isNullable(from)) return convert(code, from, a.nullableInner(to), explicit);
        if (a.isNullable(from) && !a.isNullable(to)) {
            if (to instanceof Type.Prim || a.isEnum(to)) return convert("CS.nullableValue(" + code + ")", a.nullableInner(from), to, explicit);
            if (a.isObject(to) || to.classSym() != null) return convert(code, a.nullableInner(from), to, explicit);
            return code;
        }
        if (a.isNullable(from) && a.isNullable(to)) {
            var inner = convert("__nv", a.nullableInner(from), a.nullableInner(to), explicit);
            if (inner.equals("__nv")) return code;
            return "CS.mapNullable(" + code + ", function(__nv) return " + inner + " end)";
        }
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp) return numeric(code, fp.tag, tp.tag);
        if (a.isEnum(from) && to instanceof Type.Prim tp2) {
            var fromClass = a.memberClass(from);
            var under = fromClass == null ? null : fromClass.primitive;
            return numeric(code, under == null ? Type.T_INT : under.tag, tp2.tag);
        }
        if (a.isEnum(to) && from instanceof Type.Prim fp2) {
            var toClass = a.memberClass(to);
            var under = toClass == null ? null : toClass.primitive;
            return numeric(code, fp2.tag, under == null ? Type.T_INT : under.tag);
        }
        if (a.isEnum(from) && a.isEnum(to)) return code;
        if (from instanceof Type.Prim fp3 && !(to instanceof Type.Prim)) return box(code, fp3);
        if (a.isEnum(from) && !a.isEnum(to)) return "CS.boxEnum(" + code + ", " + classRef(from.classSym()) + ")";
        if (a.isStructTable(from) && !a.isValueType(to)) return "CS.copy(" + code + ")";
        if (to instanceof Type.Prim tp3 && !(from instanceof Type.Prim)) return "CS.unbox(" + code + ", " + Names.quote(primName(tp3)) + ")";
        if (a.isEnum(to) && !a.isEnum(from)) return "CS.unboxEnum(" + code + ")";
        if (explicit) {
            if (a.isString(to)) return "CS.castString(" + code + ")";
            var tc = to.classSym();
            if (tc != null && !a.types.isSubtype(from, to) && !(to instanceof Type.TypeVar)) return "CS.cast(" + code + ", " + classRef(tc) + ")";
            if (to instanceof Type.ArrayType && !(from instanceof Type.ArrayType)) return "CS.castArray(" + code + ")";
        }
        return code;
    }

    private String box(String code, Type.Prim p) {
        return switch (p.tag) {
            case Type.T_CHAR -> "CS.box(" + code + ", \"c\")";
            case Type.T_FLOAT -> "CS.box(" + code + ", \"f\")";
            case Type.T_DOUBLE -> "CS.box(" + code + ", \"d\")";
            case Type.T_LONG -> "CS.box(" + code + ", \"l\")";
            case Type.T_ULONG -> "CS.box(" + code + ", \"U\")";
            case Type.T_UINT -> "CS.box(" + code + ", \"u\")";
            case Type.T_SHORT -> "CS.box(" + code + ", \"s\")";
            case Type.T_UBYTE -> "CS.box(" + code + ", \"B\")";
            case Type.T_BYTE -> "CS.box(" + code + ", \"b\")";
            case Type.T_USHORT -> "CS.box(" + code + ", \"S\")";
            default -> code;
        };
    }

    private String numeric(String code, int from, int to) {
        if (from == to) return code;
        var isIntFrom = from != Type.T_FLOAT && from != Type.T_DOUBLE && from != Type.T_DECIMAL && from != Type.T_LONG && from != Type.T_ULONG;
        switch (to) {
            case Type.T_DOUBLE:
                if (from == Type.T_LONG) return "CS.l2d(" + code + ")";
                if (from == Type.T_ULONG) return "CS.ul2d(" + code + ")";
                if (from == Type.T_DECIMAL) return "CS.Decimal.todouble(" + code + ")";
                return code;
            case Type.T_FLOAT:
                if (from == Type.T_LONG) return "CS.fround(CS.l2d(" + code + "))";
                if (from == Type.T_ULONG) return "CS.fround(CS.ul2d(" + code + "))";
                if (from == Type.T_DECIMAL) return "CS.fround(CS.Decimal.todouble(" + code + "))";
                return "CS.fround(" + code + ")";
            case Type.T_DECIMAL:
                if (from == Type.T_DOUBLE || from == Type.T_FLOAT) return "CS.Decimal.fromdouble(" + code + ")";
                if (from == Type.T_LONG) return "CS.Decimal.fromlong(" + code + ")";
                if (from == Type.T_ULONG) return "CS.Decimal.fromulong(" + code + ")";
                return "CS.Decimal.fromint(" + code + ")";
            case Type.T_LONG:
                if (isIntFrom) return code;
                if (from == Type.T_ULONG) return code;
                if (from == Type.T_DECIMAL) return "CS.Decimal.tolong(" + code + ")";
                return "CS.d2l(" + code + ")";
            case Type.T_ULONG:
                if (from == Type.T_LONG) return code;
                if (isIntFrom) return from == Type.T_INT || from == Type.T_SHORT || from == Type.T_BYTE ? "CS.i2ul(" + code + ")" : code;
                if (from == Type.T_DECIMAL) return "CS.Decimal.toulong(" + code + ")";
                return "CS.d2ul(" + code + ")";
            default:
                break;
        }
        String src;
        if (from == Type.T_LONG || from == Type.T_ULONG) {
            src = "CS.l2i(" + code + ")";
        } else if (from == Type.T_DOUBLE || from == Type.T_FLOAT) {
            src = "CS.d2i(" + code + ")";
        } else if (from == Type.T_DECIMAL) {
            src = "CS.Decimal.toint(" + code + ")";
        } else {
            src = code;
        }
        return switch (to) {
            case Type.T_INT -> from == Type.T_UINT ? "CS.w(" + src + ")" : (isIntFrom && from != Type.T_UINT ? src : (from == Type.T_DOUBLE || from == Type.T_FLOAT || from == Type.T_DECIMAL || from == Type.T_LONG || from == Type.T_ULONG ? src : "CS.w(" + src + ")"));
            case Type.T_UINT -> wrapsTo(from, to) ? src : (from == Type.T_DOUBLE || from == Type.T_FLOAT ? "CS.d2u(" + code + ")" : from == Type.T_LONG || from == Type.T_ULONG ? "CS.l2u(" + code + ")" : "CS.u32(" + src + ")");
            case Type.T_SHORT -> wrapsTo(from, to) ? src : "CS.i2s(" + src + ")";
            case Type.T_USHORT, Type.T_CHAR -> wrapsTo(from, to) ? src : "CS.i2c(" + src + ")";
            case Type.T_BYTE -> wrapsTo(from, to) ? src : "CS.i2b(" + src + ")";
            case Type.T_UBYTE -> wrapsTo(from, to) ? src : "CS.i2ub(" + src + ")";
            default -> src;
        };
    }

    private static boolean wrapsTo(int from, int to) {
        return CsExprs.numericWidens(from, to) && from != Type.T_FLOAT && from != Type.T_DOUBLE;
    }

    String constant(Object v, Type t) {
        t = Type.resolve(t);
        if (v instanceof String s) return quote(s);
        if (v instanceof Boolean b) return b ? "true" : "false";
        if (v instanceof Character c) return Integer.toString(c);
        if (v instanceof BigDecimal bd) return "CS.Decimal.parse(" + Names.quote(bd.toPlainString()) + ", " + bd.scale() + ")";
        if (t.isPrim(Type.T_DECIMAL) && v instanceof Number n) return "CS.Decimal.parse(" + Names.quote(new BigDecimal(n.toString()).toPlainString()) + ", 0)";
        if (v instanceof Long l) {
            if (t.isPrim(Type.T_ULONG) && l < 0 || Math.abs(l) > (1L << 53)) return "CS.lconst(" + (int) (l >>> 32) + ", " + (l & 0xFFFFFFFFL) + ")";
            return l < 0 ? "(" + l + ")" : Long.toString(l);
        }
        if (v instanceof Integer i) return i < 0 ? "(" + i + ")" : Integer.toString(i);
        if (v instanceof Float f) return num((double) f);
        if (v instanceof Double d) return num(d);
        if (v instanceof Number n) return num(n.doubleValue());
        return "nil";
    }

    private static String num(double d) {
        if (d == 0) return Double.doubleToRawLongBits(d) < 0 ? "CS.NEGZ" : "0";
        return Names.number(d);
    }

    static String quote(String s) {
        var needs = false;
        for (var i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0xff) needs = true;
        }
        if (!needs) return Names.quote(s);
        var sb = new StringBuilder();
        for (var b : s.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            sb.append((char) (b & 0xff));
        }
        var mixed = new StringBuilder();
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i);
            if (c > 0xff) {
                for (var b : String.valueOf(c).getBytes(java.nio.charset.StandardCharsets.UTF_8)) mixed.append((char) (b & 0xff));
            } else {
                mixed.append(c);
            }
        }
        return Names.quote(mixed.toString());
    }

    String expr(Expr e) {
        if (e.constant != null && !(e instanceof Ast.Assign) && !(e instanceof Ast.Call) && !(e instanceof Ast.IncDec)) {
            var t = Type.resolve(e.type);
            if (!a.isEnum(t) || e instanceof Ast.Literal) return constant(e.constant, t);
            return constant(e.constant, Type.INT);
        }
        if (e instanceof Ast.Literal lit) return literal(lit);
        if (e instanceof Ast.Name n) return name(n);
        if (e instanceof Ast.Select s) return defaultIfNil(s, s.sym, select(s));
        if (e instanceof Ast.Call c) return defaultIfNil(c, c.method, call(c));
        if (e instanceof Ast.Invoke iv) return invoke(iv);
        if (e instanceof Ast.Binary b) return binary(b);
        if (e instanceof Ast.Unary u) return unary(u);
        if (e instanceof Ast.Assign as) return assign(as, false);
        if (e instanceof Ast.IncDec id) return incDec(id, false);
        if (e instanceof Ast.Cond c) return condExpr(c);
        if (e instanceof Ast.Cast c) return cast(c);
        if (e instanceof Ast.As as) return asExpr(as);
        if (e instanceof Ast.IsPattern ip) return isPattern(ip);
        if (e instanceof Ast.Lambda lam) return lambda(lam);
        if (e instanceof Ast.New n) return newObj(n);
        if (e instanceof Ast.NewArray na) return newArray(na);
        if (e instanceof Ast.ArrayInit ai) return arrayInit(ai, ai.type);
        if (e instanceof Ast.CollectionExpr ce) return collectionExpr(ce);
        if (e instanceof Ast.Index ix) return defaultIfNil(ix, ix.sym, index(ix));
        if (e instanceof Ast.This) return "this";
        if (e instanceof Ast.Super) return "this";
        if (e instanceof Ast.ClassLit cl) return typeOf(cl.typeNode.resolved);
        if (e instanceof Ast.Default d) return defaultValue(e.type);
        if (e instanceof Ast.Interp in) return interpolation(in);
        if (e instanceof Ast.Tuple t) return tuple(t);
        if (e instanceof Ast.SwitchExpr se) return switchExpr(se);
        if (e instanceof Ast.ThrowExpr te) return "CS.throw(" + conv(te.expr) + ")";
        if (e instanceof Ast.Await aw) return "CS.await(" + expr(aw.expr) + ")";
        if (e instanceof Ast.With w) return withExpr(w);
        if (e instanceof Ast.Range r) return "CS.range(" + (r.from == null ? "nil" : indexValue(r.from)) + ", " + (r.to == null ? "nil" : indexValue(r.to)) + ")";
        if (e instanceof Ast.CheckedExpr ce) return conv(ce.expr);
        if (e instanceof Ast.AnonObj ao) return anonObj(ao);
        if (e instanceof Ast.DeclExpr de) return de.sym == null ? "nil" : de.sym.lua;
        return "nil";
    }

    private String defaultIfNil(Expr e, @Nullable Object sym, String code) {
        Type declared = null;
        if (sym instanceof Sym.MethodSym m) {
            declared = m.ret;
        } else if (sym instanceof Sym.FieldSym f) {
            declared = f.type;
        } else if (sym instanceof Sym.PropSym p) {
            declared = p.type;
        }
        if (!(declared instanceof Type.TypeVar)) return code;
        var t = Type.resolve(e.type);
        if (t instanceof Type.TypeVar || t.isUnknown() || a.isNullable(t)) return code;
        var dv = defaultValue(t);
        if (dv.equals("nil")) return code;
        return "(" + code + " or " + dv + ")";
    }

    private String indexValue(Expr e) {
        if (e instanceof Ast.Unary u && u.op.equals("^")) return "CS.fromEnd(" + conv(u.operand) + ")";
        return conv(e);
    }

    private String literal(Ast.Literal lit) {
        if (lit.kind == Ast.Literal.NULL) return "nil";
        if (lit.value instanceof Boolean b) return b ? "true" : "false";
        if (lit.kind == Token.STRING && lit.value instanceof String s) return quote(s);
        if (lit.value instanceof Number || lit.value instanceof Character) return constant(lit.value, lit.type);
        return "nil";
    }

    private String typeOf(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim p) return "CS.typeOfPrim(" + Names.quote(primName(p)) + ")";
        if (a.isString(t)) return "CS.typeOfPrim(\"string\")";
        if (t instanceof Type.ArrayType at) return "CS.typeOfArray(" + typeOf(at.elem) + ", " + at.rank + ")";
        var c = t.classSym();
        if (c == null) return "nil";
        var full = c.library ? c.fullName : c.binaryName;
        return "CS.typeOf(" + classRef(c) + ", " + Names.quote(full) + ")";
    }

    private String name(Ast.Name n) {
        var sym = n.sym;
        if (sym instanceof LocalSym l) {
            if (l.function != null) return l.lua;
            if (isBoxed(l)) return l.lua + ".v";
            return l.lua;
        }
        if (sym instanceof FieldSym f) {
            if (f.template != null) return template(f.template, "nil", List.of(), null);
            if (f.isStatic()) return staticTable(f.owner) + "." + f.lua;
            return "this." + f.lua;
        }
        if (sym instanceof PropSym p) {
            if (p.isStatic()) return propRead(staticTable(p.owner), p, Type.UNKNOWN);
            return propRead("this", p, Type.UNKNOWN);
        }
        if (sym instanceof MethodSym m) return methodGroup(n, null);
        if (sym instanceof ClassSym c) return classRef(c);
        return "nil";
    }

    private String staticTable(ClassSym c) {
        if (c.library) return c.lua;
        if (!needsInit(c) || ctx.cls == c) return c.lua;
        return "(" + c.lua + ".__ci and " + c.lua + " or " + c.lua + ".__clinit())";
    }

    private boolean needsInit(ClassSym c) {
        for (var k = c; k != null && !k.library; k = k.superclass == null ? null : k.superclass.classSym()) {
            var cd = k.decl;
            if (cd == null) continue;
            for (var m : cd.members) {
                if (m instanceof Ast.MethodDecl md && md.kind == Ast.M_STATIC_CTOR) return true;
                if (m instanceof Ast.FieldDecl fd && fd.mods.has(Sym.STATIC) && !fd.isConst) {
                    for (var d : fd.decls) {
                        if (d.init != null) return true;
                    }
                }
                if (m instanceof Ast.PropertyDecl pd && pd.mods.has(Sym.STATIC) && pd.init != null) return true;
            }
        }
        return false;
    }

    private String propRead(String recv, PropSym p, Type site) {
        if (p.template != null) return template(p.template, recv, List.of(), null);
        if (p.field != null && !p.viaAccessors) return recv + "." + p.field;
        if (p.getter == null) return "nil";
        if (p.isStatic()) return recv + "." + p.getter.lua + "()";
        return recvCall(recv, p.getter.lua, List.of());
    }

    private String propWrite(String recv, PropSym p, String value) {
        if (p.setTemplate != null) return template(p.setTemplate, recv, List.of(value), null);
        if (p.field != null && (!p.viaAccessors || p.setter == null)) return recv + "." + p.field + " = " + value;
        if (p.setter == null) return recv + "." + (p.field == null ? Names.lua(p.name) : p.field) + " = " + value;
        if (p.isStatic()) return recv + "." + p.setter.lua + "(" + value + ")";
        return recvCall(recv, p.setter.lua, List.of(value));
    }

    private static String recvCall(String recv, String method, List<String> args) {
        var r = isSimple(recv) ? recv : "(" + recv + ")";
        return r + ":" + method + "(" + String.join(", ", args) + ")";
    }

    private static boolean isSimple(String r) {
        var s = LuaOut.strip(r);
        if (s.isEmpty() || s.startsWith("(") || s.startsWith("\"")) return false;
        var depth = 0;
        for (var i = 0; i < s.length(); i++) {
            var ch = s.charAt(i);
            if (ch == '(' || ch == '[') depth++;
            if (ch == ')' || ch == ']') depth--;
            if (depth == 0 && !(Character.isLetterOrDigit(ch) || ch == '_' || ch == '.' || ch == ':' || ch == ')' || ch == ']')) return false;
        }
        return true;
    }

    private String select(Ast.Select s) {
        var sym = s.sym;
        if (sym instanceof ClassSym c) return classRef(c);
        if ("namespace".equals(sym)) return "nil";
        if (sym instanceof MethodSym) return methodGroup(s, s.target);
        if (s.nullCond) {
            var t = tmp();
            pre.add("local " + t + " = " + expr(s.target) + ";");
            var read = memberRead(t, s, sym);
            var r = tmp();
            pre.add("local " + r + "; if " + t + " ~= nil then " + r + " = " + read + " end");
            return r;
        }
        if (sym instanceof FieldSym f && f.isStatic()) {
            if (f.template != null) return template(f.template, "nil", List.of(), null);
            if (!isTypeName(s.target)) {
                var t = expr(s.target);
                if (!t.equals("nil")) pre.add("local _ = " + t + ";");
            }
            return staticTable(f.owner) + "." + f.lua;
        }
        if (sym instanceof PropSym p && p.isStatic()) {
            if (p.template != null) return template(p.template, "nil", List.of(), null);
            return propRead(staticTable(p.owner), p, Type.UNKNOWN);
        }
        var recv = expr(s.target);
        return memberRead(recv, s, sym);
    }

    private boolean isTypeName(Expr e) {
        return e instanceof Ast.Name n && n.sym instanceof ClassSym || e instanceof Ast.Select s && s.sym instanceof ClassSym || Type.resolve(e.type) instanceof Type.TypeName;
    }

    private String memberRead(String recv, Ast.Select s, @Nullable Object sym) {
        if (sym instanceof FieldSym f) {
            if (f.template != null) return template(f.template, recv, List.of(), null);
            return guard(recv) + "." + f.lua;
        }
        if (sym instanceof PropSym p) return propRead(guardRecv(recv, p), p, s.target.type);
        return "nil";
    }

    private String guard(String recv) {
        return isSimple(recv) ? recv : "(" + recv + ")";
    }

    private String guardRecv(String recv, PropSym p) {
        return recv;
    }

    private String methodGroup(Expr e, @Nullable Expr target) {
        var m = calls.groupTargets.get(e);
        var g = calls.groups.get(e);
        if (m == null && g != null && !g.methods.isEmpty()) {
            var dt = e.target != null ? e.target : e.type;
            m = calls.pickGroupMethod(g, dt);
            if (m == null) m = g.methods.get(0);
        }
        if (m == null) return "nil";
        if (m.local != null) return m.local.lua;
        var n = m.params.size() - (m.isExtension && target != null ? 1 : 0);
        var params = new ArrayList<String>();
        for (var i = 0; i < n; i++) params.add("__a" + i);
        var plist = String.join(", ", params);
        if (m.isStatic() && !m.isExtension) {
            var call = invokeMethod(m, null, params, false, null);
            return "function(" + plist + ") return " + call + " end";
        }
        String recv;
        if (target == null) {
            recv = "this";
        } else {
            recv = tmp();
            pre.add("local " + recv + " = " + expr(target) + ";");
        }
        if (m.isExtension) {
            var all = new ArrayList<String>();
            all.add(recv);
            all.addAll(params);
            return "function(" + plist + ") return " + invokeMethod(m, null, all, false, null) + " end";
        }
        return "function(" + plist + ") return " + invokeMethod(m, recv, params, false, null) + " end";
    }

    private String call(Ast.Call c) {
        var outMark = pendingOut.size();
        return afterCall(call0(c), outMark);
    }

    private String call0(Ast.Call c) {
        var m = c.method;
        if (m == null) return "nil";
        if (c.calleeSym != null && m.owner.isDelegate()) {
            String fnCode;
            var sel = calls.selectCallees.get(c);
            if (sel != null) {
                fnCode = select(sel);
            } else if (c.calleeSym instanceof LocalSym l) {
                fnCode = isBoxed(l) ? l.lua + ".v" : l.lua;
            } else if (c.calleeSym instanceof FieldSym f) {
                fnCode = f.isStatic() ? staticTable(f.owner) + "." + f.lua : "this." + f.lua;
            } else if (c.calleeSym instanceof PropSym p) {
                fnCode = propRead(p.isStatic() ? staticTable(p.owner) : "this", p, Type.UNKNOWN);
            } else {
                fnCode = "nil";
            }
            var args = argList(m, c.ordered == null ? List.of() : c.ordered, c.varargsCall, false);
            var f = tmp();
            pre.add("local " + f + " = " + fnCode + ";");
            if (c.nullCond) {
                var r = tmp();
                pre.add("local " + r + "; if " + f + " ~= nil then " + r + " = " + f + "(" + args + ") end");
                return r;
            }
            return "CS.callDelegate(" + f + (args.isEmpty() ? "" : ", " + args) + ")";
        }
        if (c.extensionCall) {
            List<@Nullable Expr> ordered = c.ordered == null ? List.of() : c.ordered;
            var args = argCodes(m, ordered, c.varargsCall);
            if (c.nullCond && !args.isEmpty()) {
                var recvTmp = tmp();
                pre.add("local " + recvTmp + " = " + args.get(0) + ";");
                args.set(0, recvTmp);
                var r = tmp();
                pre.add("local " + r + "; if " + recvTmp + " ~= nil then " + r + " = " + invokeMethod(m, null, args, false, c) + " end");
                return r;
            }
            return invokeMethod(m, null, args, false, c);
        }
        String recv = null;
        var isBase = c.target instanceof Ast.Super;
        if (!m.isStatic()) {
            if (c.target == null) {
                recv = "this";
            } else if (isBase) {
                recv = "this";
            } else {
                recv = expr(c.target);
            }
        } else if (c.target != null && !isTypeName(c.target) && !(c.target instanceof Ast.Name n && n.sym instanceof ClassSym)) {
            var t = expr(c.target);
            if (!t.equals("nil")) pre.add("local _ = " + t + ";");
        }
        if (c.nullCond && recv != null) {
            var rt = tmp();
            pre.add("local " + rt + " = " + recv + ";");
            var savePre = pre;
            pre = new ArrayList<>();
            var args = argCodes(m, c.ordered == null ? List.of() : c.ordered, c.varargsCall);
            var argPre = pre;
            pre = savePre;
            var r = tmp();
            pre.add("local " + r + "; if " + rt + " ~= nil then " + String.join(" ", argPre) + " " + r + " = " + invokeMethod(m, rt, args, false, c) + " end");
            return r;
        }
        var mark = pre.size();
        var args = argCodes(m, c.ordered == null ? List.of() : c.ordered, c.varargsCall);
        if (recv != null && pre.size() > mark && !isPure(recv)) {
            var t = tmp();
            pre.add(mark, "local " + t + " = " + recv + ";");
            recv = t;
        }
        if (m.template == null) args.addAll(typeFactories(m, c));
        return invokeMethod(m, recv, args, isBase, c);
    }

    private static boolean isPure(String code) {
        var s = LuaOut.strip(code);
        return s.equals("this") || s.matches("[A-Za-z_][A-Za-z0-9_]*") || s.matches("-?[0-9.]+") || s.startsWith("\"") && s.endsWith("\"") && !s.substring(1, s.length() - 1).contains("\"");
    }

    private String invokeMethod(MethodSym m, @Nullable String recv, List<String> args, boolean isBase, @Nullable Expr site) {
        if (m.template != null) return template(m.template, recv == null ? "nil" : recv, args, site);
        if (m.local != null) return m.local.lua + "(" + String.join(", ", args) + ")";
        var owner = m.owner;
        if (m.isStatic()) {
            var table = owner.library ? owner.lua : staticTable(owner);
            return table + "." + m.lua + "(" + String.join(", ", args) + ")";
        }
        if (recv == null) recv = "this";
        if (owner.isDelegate()) return "CS.callDelegate(" + recv + (args.isEmpty() ? "" : ", " + String.join(", ", args)) + ")";
        if (isBase || owner.library && m.direct) {
            var all = new ArrayList<String>();
            all.add(recv);
            all.addAll(args);
            return (owner.library ? owner.lua : classRef(owner)) + "." + m.lua + "(" + String.join(", ", all) + ")";
        }
        if (!owner.library && !owner.isInterface() && !m.has(Sym.VIRTUAL) && !m.has(Sym.ABSTRACT) && !m.has(Sym.OVERRIDE) && !owner.valueType && recv.equals("this")) {
            var all = new ArrayList<String>();
            all.add(recv);
            all.addAll(args);
            return classRef(owner) + "." + m.lua + "(" + String.join(", ", all) + ")";
        }
        var rt = site instanceof Ast.Call c && c.target != null ? Type.resolve(c.target.type) : Type.UNKNOWN;
        if (rt instanceof Type.TypeVar || a.isObject(rt) || rt.classSym() != null && rt.classSym().isInterface() && mayBePrimitive(rt)) {
            var all = new ArrayList<String>();
            all.add(Names.quote(m.lua));
            all.add(recv);
            all.addAll(args);
            return "CS.vcall(" + String.join(", ", all) + ")";
        }
        return recvCall(recv, m.lua, args);
    }

    private boolean mayBePrimitive(Type t) {
        var c = t.classSym();
        if (c == null) return false;
        var n = c.fullName;
        return n.equals("System.IComparable") || n.equals("System.IEquatable") || n.equals("System.IFormattable") || n.equals("System.Collections.Generic.IEnumerable")
            || n.equals("System.Collections.IEnumerable") || n.equals("System.IConvertible");
    }

    private String template(String tmpl, String recv, List<String> args, @Nullable Expr site) {
        var sb = new StringBuilder();
        var uses = new int[args.size() + 1];
        for (var i = 0; i < tmpl.length(); i++) {
            if (tmpl.charAt(i) == '$' && i + 1 < tmpl.length() && Character.isDigit(tmpl.charAt(i + 1))) {
                var k = tmpl.charAt(i + 1) - '0';
                if (k <= args.size()) uses[k]++;
            }
        }
        var argv = new ArrayList<>(args);
        for (var k = 1; k <= args.size(); k++) {
            if (uses[k] > 1 && !isPure(argv.get(k - 1))) {
                var t = tmp();
                pre.add("local " + t + " = " + argv.get(k - 1) + ";");
                argv.set(k - 1, t);
            }
        }
        var r = recv;
        if (uses[0] > 1 && !isPure(r)) {
            var t = tmp();
            pre.add("local " + t + " = " + r + ";");
            r = t;
        }
        {
            var i = 0;
            for (; i < tmpl.length(); i++) {
                var ch = tmpl.charAt(i);
                if (ch == '$' && i + 1 < tmpl.length()) {
                    var n = tmpl.charAt(i + 1);
                    if (Character.isDigit(n)) {
                        var k = n - '0';
                        if (k == 0) sb.append(isSimple(r) ? r : "(" + r + ")");
                        else sb.append(k <= argv.size() ? argv.get(k - 1) : "nil");
                        i++;
                        continue;
                    }
                    if (n == 'D') {
                        sb.append(site == null ? "nil" : defaultValue(site.type));
                        i++;
                        continue;
                    }
                    if (n == 'E') {
                        var rt = site instanceof Ast.Call c && c.target != null ? Type.resolve(c.target.type) : Type.UNKNOWN;
                        sb.append(a.isEnum(rt) ? classRef(rt.classSym()) : "nil");
                        i++;
                        continue;
                    }
                    if (n == 'K' && i + 2 < tmpl.length()) {
                        var k = tmpl.charAt(i + 2) - '1';
                        var targs = site == null ? null : ex.typeArgs.get(site);
                        sb.append(Names.quote(targs != null && k < targs.size() ? kind(targs.get(k)) : ""));
                        i += 2;
                        continue;
                    }
                    if (n == '*') {
                        sb.append(String.join(", ", argv));
                        i++;
                        continue;
                    }
                }
                if (ch == 't' && tmpl.startsWith("typeof(", i)) {
                    var close = tmpl.indexOf(')', i);
                    var tvName = tmpl.substring(i + 7, close);
                    var targs = site == null ? null : ex.typeArgs.get(site);
                    Type tt = Type.UNKNOWN;
                    if (targs != null && site instanceof Ast.Call c && c.method != null) {
                        for (var j = 0; j < c.method.typeParams.size(); j++) {
                            if (c.method.typeParams.get(j).name.equals(tvName) && j < targs.size()) tt = targs.get(j);
                        }
                    }
                    sb.append(typeOf(tt));
                    i = close;
                    continue;
                }
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private List<String> argCodes(MethodSym m, List<@Nullable Expr> ordered, boolean expanded) {
        var codes = new ArrayList<String>();
        var n = ordered.size();
        for (var i = 0; i < n; i++) {
            var e = ordered.get(i);
            if (e == null) {
                codes.add("nil");
                continue;
            }
            var pt = i < m.params.size() ? m.params.get(i) : Type.UNKNOWN;
            var rk = m.refKind(i);
            if (rk == 1 || rk == 2) {
                codes.add(refArg(e));
                continue;
            }
            var mark = pre.size();
            String code;
            if (e instanceof Ast.ArrayInit ai && (expanded && i == n - 1 || ai.elems.isEmpty() && m.varargs && i == n - 1)) {
                code = arrayInit(ai, ai.type);
            } else {
                code = copyValue(e, conv(e), e.target != null ? e.target : pt);
            }
            if (pre.size() > mark) {
                for (var j = 0; j < codes.size(); j++) {
                    if (!isPure(codes.get(j))) {
                        var t = tmp();
                        pre.add(mark, "local " + t + " = " + codes.get(j) + ";");
                        mark++;
                        codes.set(j, t);
                    }
                }
            }
            codes.add(code);
        }
        return codes;
    }

    private String argList(MethodSym m, List<@Nullable Expr> ordered, boolean expanded, boolean leadingComma) {
        var codes = argCodes(m, ordered, expanded);
        if (codes.isEmpty()) return "";
        return (leadingComma ? ", " : "") + String.join(", ", codes);
    }

    private String refArg(Expr e) {
        if (e instanceof Ast.DeclExpr de) {
            if (de.sym == null) return "{}";
            var box = boxInit(de.sym.type, null);
            if (de.sym.lua.startsWith("__L[")) {
                pre.add(de.sym.lua + " = " + box + ";");
            } else {
                hoist("local " + de.sym.lua + " = " + box + ";");
            }
            return de.sym.lua;
        }
        if (e instanceof Ast.Name n && n.sym instanceof LocalSym l && isBoxed(l)) return l.lua;
        if (e instanceof Ast.Name n && "_".equals(n.sym)) return "{}";
        var store = lvalue(e);
        var box = tmp();
        pre.add("local " + box + " = { v = " + store.read() + " };");
        pendingOut.add(store.write(box + ".v") + ";");
        return box;
    }

    private String boxInit(Type t, @Nullable String value) {
        var d = defaultValue(t);
        var sb = new StringBuilder("{ ");
        if (value != null) sb.append("v = ").append(value);
        if (!d.equals("nil") && Type.resolve(t) instanceof Type.Prim) {
            if (value != null) sb.append(", ");
            sb.append("d = ").append(d);
        }
        return sb.append(" }").toString();
    }

    private final List<String> pendingOut = new ArrayList<>();

    private String afterCall(String call, int outMark) {
        if (pendingOut.size() <= outMark) return call;
        var r = tmp();
        var sb = new StringBuilder("local ").append(r).append(" = ").append(call).append("; ");
        while (pendingOut.size() > outMark) sb.append(pendingOut.remove(outMark)).append(' ');
        pre.add(sb.toString());
        return r;
    }

    private String invoke(Ast.Invoke iv) {
        var outMark = pendingOut.size();
        return afterCall(invoke0(iv), outMark);
    }

    private String invoke0(Ast.Invoke iv) {
        var m = iv.method;
        if (m == null) return "nil";
        var f = expr(iv.callee);
        var args = argList(m, iv.ordered == null ? List.of() : iv.ordered, false, false);
        return "CS.callDelegate(" + f + (args.isEmpty() ? "" : ", " + args) + ")";
    }

    private String binary(Ast.Binary b) {
        var op = b.op;
        if (op.equals("&&") || op.equals("||")) return logical(b);
        if (op.equals("??")) return coalesce(b);
        if (b.operator != null) {
            var l = conv(b.left);
            var r = conv(b.right);
            return invokeMethod(b.operator, null, List.of(l, r), false, null);
        }
        var t = Type.resolve(b.opType);
        if (op.equals("+") && a.isString(t)) return concat(b);
        var lt = Type.resolve(b.left.type);
        var rt = Type.resolve(b.right.type);
        if (op.equals("==") || op.equals("!=")) return equality(b, t, lt, rt);
        if (b.lifted) return lifted(b, t);
        var lr = ordered(b.left, b.right);
        var l = operandCode(lr[0], b.left, t);
        var r = operandCode(lr[1], b.right, t);
        if ((op.equals("+") || op.equals("-")) && a.isDelegate(t)) return "CS.delegate" + (op.equals("+") ? "Combine" : "Remove") + "(" + l + ", " + r + ")";
        return arith(op, t, l, r, ex.checkedOps.containsKey(b));
    }

    private String[] ordered(Expr le, Expr re) {
        var l = expr(le);
        var mark = pre.size();
        var r = expr(re);
        if (pre.size() > mark && !isPure(l) && le.constant == null) {
            var t = tmp();
            pre.add(mark, "local " + t + " = " + l + ";");
            l = t;
        }
        return new String[]{l, r};
    }

    private String operand(Expr e, Type t) {
        return operandCode(expr(e), e, t);
    }

    private String operandCode(String code, Expr e, Type t) {
        var from = Type.resolve(e.type);
        if (a.isEnum(from)) return code;
        if (t instanceof Type.Prim && !(from instanceof Type.Prim) && !a.isNullable(from)) return code;
        if (a.isNullable(from)) from = a.nullableInner(from);
        if (from instanceof Type.Prim && t instanceof Type.Prim) return numeric(code, from.tag(), t.tag());
        return code;
    }

    String arith(String op, Type t, String l, String r, boolean checked) {
        var tag = t.tag();
        switch (op) {
            case "<", ">", "<=", ">=" -> {
                if (tag == Type.T_LONG) return "(CS.lcompare(" + l + ", " + r + ") " + op + " 0)";
                if (tag == Type.T_ULONG) return "(CS.ulcompare(" + l + ", " + r + ") " + op + " 0)";
                if (tag == Type.T_DECIMAL) return "(CS.Decimal.CompareTo(" + l + ", " + r + ") " + op + " 0)";
                return "(" + l + " " + op + " " + r + ")";
            }
            default -> {
            }
        }
        if (tag == Type.T_DECIMAL) {
            var fn = switch (op) {
                case "+" -> "add";
                case "-" -> "sub";
                case "*" -> "mul";
                case "/" -> "div";
                case "%" -> "mod";
                default -> "add";
            };
            return "CS.Decimal." + fn + "(" + l + ", " + r + ")";
        }
        if (tag == Type.T_DOUBLE) {
            return switch (op) {
                case "%" -> "CS.dmod(" + l + ", " + r + ")";
                default -> "(" + l + " " + op + " " + r + ")";
            };
        }
        if (tag == Type.T_FLOAT) {
            return switch (op) {
                case "%" -> "CS.fround(CS.dmod(" + l + ", " + r + "))";
                default -> "CS.fround(" + l + " " + op + " " + r + ")";
            };
        }
        if (tag == Type.T_LONG || tag == Type.T_ULONG) {
            var u = tag == Type.T_ULONG;
            return switch (op) {
                case "+" -> (checked ? (u ? "CS.uladdChecked(" : "CS.laddChecked(") : "CS.ladd(") + l + ", " + r + ")";
                case "-" -> (checked ? (u ? "CS.ulsubChecked(" : "CS.lsubChecked(") : "CS.lsub(") + l + ", " + r + ")";
                case "*" -> (checked ? (u ? "CS.ulmulChecked(" : "CS.lmulChecked(") : "CS.lmul(") + l + ", " + r + ")";
                case "/" -> (u ? "CS.uldiv(" : "CS.ldiv(") + l + ", " + r + ")";
                case "%" -> (u ? "CS.ulmod(" : "CS.lmod(") + l + ", " + r + ")";
                case "&" -> "CS.land(" + l + ", " + r + ")";
                case "|" -> "CS.lor(" + l + ", " + r + ")";
                case "^" -> "CS.lxor(" + l + ", " + r + ")";
                case "<<" -> "CS.lshl(" + l + ", " + r + ")";
                case ">>" -> (u ? "CS.lushr(" : "CS.lshr(") + l + ", " + r + ")";
                case ">>>" -> "CS.lushr(" + l + ", " + r + ")";
                default -> "nil";
            };
        }
        if (tag == Type.T_UINT) {
            return switch (op) {
                case "+" -> checked ? "CS.uaddChecked(" + l + ", " + r + ")" : "CS.u32(" + l + " + " + r + ")";
                case "-" -> checked ? "CS.usubChecked(" + l + ", " + r + ")" : "CS.u32(" + l + " - " + r + ")";
                case "*" -> checked ? "CS.umulChecked(" + l + ", " + r + ")" : "CS.umul(" + l + ", " + r + ")";
                case "/" -> "CS.udiv(" + l + ", " + r + ")";
                case "%" -> "CS.umod(" + l + ", " + r + ")";
                case "&" -> "bit32.band(" + l + ", " + r + ")";
                case "|" -> "bit32.bor(" + l + ", " + r + ")";
                case "^" -> "bit32.bxor(" + l + ", " + r + ")";
                case "<<" -> "bit32.lshift(" + l + ", " + r + " % 32)";
                case ">>", ">>>" -> "bit32.rshift(" + l + ", " + r + " % 32)";
                default -> "nil";
            };
        }
        return switch (op) {
            case "+" -> checked ? "CS.iaddChecked(" + l + ", " + r + ")" : "CS.w(" + l + " + " + r + ")";
            case "-" -> checked ? "CS.isubChecked(" + l + ", " + r + ")" : "CS.w(" + l + " - " + r + ")";
            case "*" -> checked ? "CS.imulChecked(" + l + ", " + r + ")" : "CS.imul(" + l + ", " + r + ")";
            case "/" -> "CS.idiv(" + l + ", " + r + ")";
            case "%" -> "CS.imod(" + l + ", " + r + ")";
            case "&" -> "CS.band(" + l + ", " + r + ")";
            case "|" -> "CS.bor(" + l + ", " + r + ")";
            case "^" -> "CS.bxor(" + l + ", " + r + ")";
            case "<<" -> "CS.shl(" + l + ", " + r + ")";
            case ">>" -> "CS.shr(" + l + ", " + r + ")";
            case ">>>" -> "CS.ushr(" + l + ", " + r + ")";
            default -> "nil";
        };
    }

    private String lifted(Ast.Binary b, Type t) {
        var l = tmp();
        var r = tmp();
        pre.add("local " + l + " = " + expr(b.left) + ";");
        pre.add("local " + r + " = " + expr(b.right) + ";");
        var lt = Type.resolve(b.left.type);
        var rt = Type.resolve(b.right.type);
        var lv = a.isNullable(lt) ? numericOrSame(l, a.nullableInner(lt), t) : numericOrSame(l, lt, t);
        var rv = a.isNullable(rt) ? numericOrSame(r, a.nullableInner(rt), t) : numericOrSame(r, rt, t);
        var op = b.op;
        var inner = t.isPrim(Type.T_BOOLEAN) && (op.equals("&") || op.equals("|") || op.equals("^"))
            ? (op.equals("&") ? "(" + lv + " and " + rv + ")" : op.equals("|") ? "(" + lv + " or " + rv + ")" : "(" + lv + " ~= " + rv + ")")
            : arith(op, t, lv, rv, false);
        if (op.equals("<") || op.equals(">") || op.equals("<=") || op.equals(">=")) {
            return "(" + l + " ~= nil and " + r + " ~= nil and " + inner + ")";
        }
        var res = tmp();
        pre.add("local " + res + "; if " + l + " ~= nil and " + r + " ~= nil then " + res + " = " + inner + " end");
        return res;
    }

    private String numericOrSame(String code, Type from, Type to) {
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp) return numeric(code, fp.tag, tp.tag);
        return code;
    }

    private String equality(Ast.Binary b, Type t, Type lt, Type rt) {
        var neg = b.op.equals("!=");
        if (a.isNullable(lt) || a.isNullable(rt)) {
            var inner = a.isNullable(lt) ? a.nullableInner(lt) : a.isNullable(rt) ? a.nullableInner(rt) : lt;
            if (inner.isPrim(Type.T_DECIMAL)) {
                var c = "CS.Decimal.EqualsN(" + expr(b.left) + ", " + expr(b.right) + ")";
                return neg ? "not " + c : c;
            }
            if (inner.isPrim(Type.T_LONG) || inner.isPrim(Type.T_ULONG)) {
                var c = "CS.leqN(" + expr(b.left) + ", " + expr(b.right) + ")";
                return neg ? "not " + c : c;
            }
        }
        var lr = ordered(b.left, b.right);
        var l = lr[0];
        var r = lr[1];
        var tt = Type.resolve(t);
        if (tt instanceof Type.Prim p) {
            var lc = a.isNullable(lt) || CsCalls.isLiteralNull(b.left) ? l : operandCode(l, b.left, tt);
            var rc = a.isNullable(rt) || CsCalls.isLiteralNull(b.right) ? r : operandCode(r, b.right, tt);
            if (p.tag == Type.T_LONG || p.tag == Type.T_ULONG) return (neg ? "not " : "") + "CS.leq(" + lc + ", " + rc + ")";
            if (p.tag == Type.T_DECIMAL) return (neg ? "not " : "") + "CS.Decimal.Equals(" + lc + ", " + rc + ")";
            return "(" + lc + (neg ? " ~= " : " == ") + rc + ")";
        }
        if (a.isTuple(lt) && a.isTuple(rt)) return (neg ? "not " : "") + "CS.ValueTuple.Equals(" + l + ", " + r + ")";
        if (a.isString(lt) || a.isString(rt) || a.isEnum(lt) || a.isEnum(rt) || lt.isPrim() || rt.isPrim()) return "(" + l + (neg ? " ~= " : " == ") + r + ")";
        var lc = lt.classSym();
        if (lc != null && lc.isRecord) return (neg ? "not " : "") + "CS.recordEq(" + l + ", " + r + ")";
        return (neg ? "not " : "") + "rawequal(" + l + ", " + r + ")";
    }

    private String logical(Ast.Binary b) {
        var l = cond(b.left);
        var savePre = pre;
        pre = new ArrayList<>();
        var r = cond(b.right);
        var rightPre = pre;
        pre = savePre;
        var and = b.op.equals("&&");
        if (rightPre.isEmpty()) return "(" + l + (and ? " and " : " or ") + r + ")";
        var t = tmp();
        pre.add("local " + t + " = " + l + "; if " + (and ? "" : "not ") + t + " then " + String.join(" ", rightPre) + " " + t + " = " + r + " end");
        return t;
    }

    private String cond(Expr e) {
        var code = conv(e);
        var uc = ex.userConversions.get(e);
        return code;
    }

    private String coalesce(Ast.Binary b) {
        var l = expr(b.left);
        var t = tmp();
        pre.add("local " + t + " = " + l + ";");
        var savePre = pre;
        pre = new ArrayList<>();
        var r = conv(b.right);
        var rightPre = pre;
        pre = savePre;
        var leftConv = b.left.target != null ? convert(t, a.isNullable(b.left.type) ? a.nullableInner(b.left.type) : b.left.type, b.left.target, false) : t;
        if (rightPre.isEmpty() && !(b.right instanceof Ast.ThrowExpr)) {
            if (isPure(r) || r.equals("nil") || isConstant(b.right)) {
                if (!leftConv.equals(t)) {
                    var res = tmp();
                    pre.add("local " + res + "; if " + t + " ~= nil then " + res + " = " + leftConv + " else " + res + " = " + r + " end");
                    return res;
                }
                return "(" + t + " == nil and " + r + " or " + t + ")";
            }
        }
        var res = tmp();
        pre.add("local " + res + "; if " + t + " ~= nil then " + res + " = " + leftConv + " else " + String.join(" ", rightPre) + " " + res + " = " + r + " end");
        return res;
    }

    private static boolean isConstant(Expr e) {
        return e.constant != null && !(e.constant instanceof Boolean b && !b);
    }

    private String unary(Ast.Unary u) {
        if (u.operator != null) return invokeMethod(u.operator, null, List.of(conv(u.operand)), false, null);
        var t = Type.resolve(u.type);
        var lifted = a.isNullable(t);
        var t0 = lifted ? a.nullableInner(t) : t;
        var v = expr(u.operand);
        var from = Type.resolve(u.operand.type);
        if (a.isNullable(from)) from = a.nullableInner(from);
        if (from instanceof Type.Prim fp && t0 instanceof Type.Prim tp && !lifted) v = numeric(v, fp.tag, tp.tag);
        String res;
        switch (u.op) {
            case "!" -> res = "not " + paren(v);
            case "-" -> {
                if (t0.isPrim(Type.T_LONG)) {
                    res = "CS.lneg(" + v + ")";
                } else if (t0.isPrim(Type.T_DECIMAL)) {
                    res = "CS.Decimal.neg(" + v + ")";
                } else if (t0.isPrim(Type.T_INT)) {
                    res = ex.checkedOps.containsKey(u) ? "CS.isubChecked(0, " + v + ")" : "CS.w(-" + paren(v) + ")";
                } else {
                    res = "(-" + paren(v) + ")";
                }
            }
            case "+" -> res = v;
            case "~" -> {
                if (a.isEnum(t0)) {
                    res = "CS.bnot(" + v + ")";
                } else if (t0.isPrim(Type.T_LONG) || t0.isPrim(Type.T_ULONG)) {
                    res = "CS.lnot(" + v + ")";
                } else if (t0.isPrim(Type.T_UINT)) {
                    res = "bit32.bnot(" + v + ")";
                } else {
                    res = "CS.bnot(" + v + ")";
                }
            }
            default -> res = v;
        }
        if (lifted) {
            var tmpv = tmp();
            pre.add("local " + tmpv + " = " + v + ";");
            return "(" + tmpv + " ~= nil and " + res.replace(v, tmpv) + " or nil)";
        }
        return res;
    }

    private static String paren(String code) {
        return isSimple(code) ? code : "(" + code + ")";
    }

    private interface Store {
        String read();

        String write(String value);
    }

    private Store lvalue(Expr target) {
        return lvalue(target, false);
    }

    private boolean mayChange(Expr e) {
        var found = new boolean[1];
        new CsWalk() {
            @Override
            boolean expr(Expr x) {
                if (found[0] || x instanceof Ast.Lambda) return false;
                if (x instanceof Ast.Assign || x instanceof Ast.IncDec || x instanceof Ast.Call || x instanceof Ast.New
                    || x instanceof Ast.Invoke || x instanceof Ast.Await || x instanceof Ast.ObjInit || x instanceof Ast.With
                    || x instanceof Ast.Name n && !leafMember(n.sym) || x instanceof Ast.Select s && !leafMember(s.sym)) {
                    found[0] = true;
                    return false;
                }
                return true;
            }
        }.visit(e);
        return found[0];
    }

    private Store keptCurrent(Store s, boolean keep) {
        if (!keep) return s;
        var t = tmp();
        pre.add("local " + t + " = " + s.read() + ";");
        return new Store() {
            @Override
            public String read() {
                return t;
            }

            @Override
            public String write(String v) {
                return s.write(v);
            }
        };
    }

    private static boolean isConstantCode(String code) {
        var c = LuaOut.strip(code).trim();
        if (c.startsWith("\"") || c.equals("nil") || c.equals("true") || c.equals("false")) return true;
        try {
            Double.parseDouble(c);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private Store lvalue(Expr target, boolean keep) {
        if (target instanceof Ast.Name n) {
            var sym = n.sym;
            if (sym instanceof LocalSym l) {
                var ref = isBoxed(l) ? l.lua + ".v" : l.lua;
                return new Store() {
                    @Override
                    public String read() {
                        return ref;
                    }

                    @Override

                    public String write(String v) {
                        return ref + " = " + v;
                    }
                };
            }
            if (sym instanceof FieldSym f) {
                var ref = f.isStatic() ? staticTable(f.owner) + "." + f.lua : "this." + f.lua;
                return new Store() {
                    @Override
                    public String read() {
                        return ref;
                    }

                    @Override

                    public String write(String v) {
                        return ref + " = " + v;
                    }
                };
            }
            if (sym instanceof PropSym p) {
                var holder = p.isStatic() ? staticTable(p.owner) : "this";
                return new Store() {
                    @Override
                    public String read() {
                        return propRead(holder, p, Type.UNKNOWN);
                    }

                    @Override

                    public String write(String v) {
                        return propWrite(holder, p, v);
                    }
                };
            }
            if ("_".equals(sym)) {
                return new Store() {
                    @Override
                    public String read() {
                        return "nil";
                    }

                    @Override

                    public String write(String v) {
                        return "local _ = " + v;
                    }
                };
            }
        }
        if (target instanceof Ast.Select s) {
            var sym = s.sym;
            if (sym instanceof FieldSym f && f.isStatic()) {
                var ref = staticTable(f.owner) + "." + f.lua;
                return new Store() {
                    @Override
                    public String read() {
                        return ref;
                    }

                    @Override

                    public String write(String v) {
                        return ref + " = " + v;
                    }
                };
            }
            if (sym instanceof PropSym p && p.isStatic()) {
                var holder = staticTable(p.owner);
                return new Store() {
                    @Override
                    public String read() {
                        return propRead(holder, p, Type.UNKNOWN);
                    }

                    @Override

                    public String write(String v) {
                        return propWrite(holder, p, v);
                    }
                };
            }
            var recv = expr(s.target);
            if (keep && !recv.equals("this") || !isPure(recv)) {
                var t = tmp();
                pre.add("local " + t + " = " + recv + ";");
                recv = t;
            }
            final var r = recv;
            if (sym instanceof FieldSym f) {
                var tm = f.template;
                if (tm != null && tm.startsWith("$0[")) {
                    var idx = tm.substring(3, tm.length() - 1);
                    return new Store() {
                        @Override
                        public String read() {
                            return r + "[" + idx + "]";
                        }

                        @Override

                        public String write(String v) {
                            return r + "[" + idx + "] = " + v;
                        }
                    };
                }
                return new Store() {
                    @Override
                    public String read() {
                        return r + "." + f.lua;
                    }

                    @Override

                    public String write(String v) {
                        return r + "." + f.lua + " = " + v;
                    }
                };
            }
            if (sym instanceof PropSym p) {
                return new Store() {
                    @Override
                    public String read() {
                        return propRead(r, p, s.target.type);
                    }

                    @Override

                    public String write(String v) {
                        return propWrite(r, p, v);
                    }
                };
            }
        }
        if (target instanceof Ast.Index ix) {
            var recv = expr(ix.target);
            if (keep && !recv.equals("this") || !isPure(recv)) {
                var t = tmp();
                pre.add("local " + t + " = " + recv + ";");
                recv = t;
            }
            var idx = new ArrayList<String>();
            for (var x : ix.args) {
                var code = indexArg(x);
                if (keep && !isConstantCode(code) || !isPure(code)) {
                    var t = tmp();
                    pre.add("local " + t + " = " + code + ";");
                    code = t;
                }
                idx.add(code);
            }
            final var r = recv;
            var tt = Type.resolve(ix.target.type);
            if (ix.sym instanceof PropSym p) {
                return new Store() {
                    @Override
                    public String read() {
                        return indexerRead(r, p, idx);
                    }

                    @Override

                    public String write(String v) {
                        var all = new ArrayList<>(idx);
                        all.add(v);
                        if (p.setTemplate != null) return template(p.setTemplate, r, all, null);
                        if (p.setter == null) return "nil";
                        return recvCall(r, p.setter.lua, all);
                    }
                };
            }
            if (tt instanceof Type.ArrayType at && at.rank > 1) {
                return new Store() {
                    @Override
                    public String read() {
                        return "CS.mdGet(" + r + ", " + String.join(", ", idx) + ")";
                    }

                    @Override

                    public String write(String v) {
                        return "CS.mdSet(" + r + ", " + v + ", " + String.join(", ", idx) + ")";
                    }
                };
            }
            final var i0 = idx.isEmpty() ? "0" : idx.get(0);
            return new Store() {
                @Override
                public String read() {
                    return "CS.aget(" + r + ", " + i0 + ")";
                }

                @Override

                public String write(String v) {
                    return "CS.aset(" + r + ", " + i0 + ", " + v + ")";
                }
            };
        }
        var code = expr(target);
        return new Store() {
            @Override
            public String read() {
                return code;
            }

            @Override

            public String write(String v) {
                return "local _ = " + v;
            }
        };
    }

    private String indexArg(Expr x) {
        if (x instanceof Ast.Unary u && u.op.equals("^")) return "CS.fromEnd(" + conv(u.operand) + ")";
        return conv(x);
    }

    private String indexerRead(String recv, PropSym p, List<String> idx) {
        if (p.template != null) return template(p.template, recv, idx, null);
        if (p.getter == null) return "nil";
        return recvCall(recv, p.getter.lua, idx);
    }

    private String assign(Ast.Assign as, boolean statement) {
        var op = as.op;
        if (op.equals("=") && as.targetExpr instanceof Ast.Tuple tt) return deconstructAssign(tt, as.value, statement);
        var tt = Type.resolve(as.targetExpr.type);
        var keep = mayChange(as.value);
        var store = lvalue(as.targetExpr, keep && !(op.equals("=") && as.targetExpr instanceof Ast.Name));
        if (!op.equals("=") && !op.equals("??=")) store = keptCurrent(store, keep);
        if (op.equals("=")) {
            var v = as.value instanceof Ast.ArrayInit ai ? arrayInit(ai, tt) : copyValue(as.value, convTo(as.value, tt), tt);
            if (statement) return store.write(v);
            var t = tmp();
            pre.add("local " + t + " = " + v + "; " + store.write(t) + ";");
            return t;
        }
        if (op.equals("??=")) {
            var cur = tmp();
            pre.add("local " + cur + " = " + store.read() + ";");
            var savePre = pre;
            pre = new ArrayList<>();
            var v = convTo(as.value, a.isNullable(tt) ? a.nullableInner(tt) : tt);
            var vp = pre;
            pre = savePre;
            pre.add("if " + cur + " == nil then " + String.join(" ", vp) + " " + cur + " = " + v + "; " + store.write(cur) + " end");
            return statement ? "" : cur;
        }
        var bop = op.substring(0, op.length() - 1);
        String result;
        if ((bop.equals("+") || bop.equals("-")) && (a.isDelegate(tt) || calls.isEvent(as.targetExpr))) {
            result = "CS.delegate" + (bop.equals("+") ? "Combine" : "Remove") + "(" + store.read() + ", " + conv(as.value) + ")";
        } else if (as.operator != null) {
            result = invokeMethod(as.operator, null, List.of(store.read(), conv(as.value)), false, null);
            result = convert(result, as.operator.ret, tt, true);
        } else if (bop.equals("+") && a.isString(tt)) {
            result = "(" + toStr(store.read(), tt) + " .. " + toStr(expr(as.value), as.value.type) + ")";
        } else {
            var p = Type.resolve(as.opType);
            var cur = store.read();
            var t0 = a.isNullable(tt) ? a.nullableInner(tt) : tt;
            var curP = t0 instanceof Type.Prim tp0 && p instanceof Type.Prim pp ? numeric(cur, tp0.tag, pp.tag) : cur;
            var vt = Type.resolve(as.value.type);
            if (a.isNullable(vt)) vt = a.nullableInner(vt);
            var val = expr(as.value);
            var valP = vt instanceof Type.Prim vp && p instanceof Type.Prim pp2 ? numeric(val, vp.tag, pp2.tag) : val;
            if (p.isPrim(Type.T_BOOLEAN)) {
                result = bop.equals("&") ? "(" + curP + " and " + valP + ")" : bop.equals("|") ? "(" + curP + " or " + valP + ")" : "(" + curP + " ~= " + valP + ")";
            } else {
                result = arith(bop, p, curP, valP, ex.checkedOps.containsKey(as));
            }
            if (t0 instanceof Type.Prim tp1 && p instanceof Type.Prim pp3) result = numeric(result, pp3.tag, tp1.tag);
        }
        if (statement) return store.write(result);
        var t = tmp();
        pre.add("local " + t + " = " + result + "; " + store.write(t) + ";");
        return t;
    }

    private String incDec(Ast.IncDec id, boolean statement) {
        var t = Type.resolve(id.target.type);
        var store = lvalue(id.target);
        var cur = store.read();
        String next;
        if (id.operator != null) {
            next = invokeMethod(id.operator, null, List.of(cur), false, null);
        } else {
            var t0 = a.isNullable(t) ? a.nullableInner(t) : t;
            var step = id.inc ? "+" : "-";
            if (a.isEnum(t0)) {
                next = "(" + cur + " " + step + " 1)";
            } else {
                var p = t0.tag() == Type.T_INT || t0.tag() == Type.T_LONG || t0.tag() == Type.T_ULONG || t0.tag() == Type.T_UINT || t0.tag() == Type.T_DOUBLE
                    || t0.tag() == Type.T_FLOAT || t0.tag() == Type.T_DECIMAL ? t0 : Type.INT;
                var one = p.isPrim(Type.T_DECIMAL) ? "CS.Decimal.One" : "1";
                next = arith(step, p, cur, one, ex.checkedOps.containsKey(id));
                if (t0 instanceof Type.Prim tp && p instanceof Type.Prim pp && tp.tag != pp.tag) next = numeric(next, pp.tag, tp.tag);
            }
            if (a.isNullable(t)) {
                var v = tmp();
                pre.add("local " + v + " = " + cur + ";");
                next = "(" + v + " ~= nil and " + next.replace(cur, v) + " or nil)";
                cur = v;
            }
        }
        if (statement) return store.write(next);
        var old = tmp();
        if (id.prefix) {
            pre.add("local " + old + " = " + next + "; " + store.write(old) + ";");
            return old;
        }
        pre.add("local " + old + " = " + cur + "; " + store.write(next.replace(cur, old)) + ";");
        return old;
    }

    private String deconstructAssign(Ast.Tuple target, Expr value, boolean statement) {
        var v = tmp();
        pre.add("local " + v + " = " + expr(value) + ";");
        var vt = Type.resolve(value.type);
        var parts = new ArrayList<String>();
        if (a.isTuple(vt)) {
            for (var i = 0; i < target.elems.size(); i++) parts.add(v + "[" + (i + 1) + "]");
        } else {
            var m = calls.findDeconstruct(vt, target.elems.size());
            var tmps = new ArrayList<String>();
            for (var i = 0; i < target.elems.size(); i++) tmps.add(tmp());
            if (m != null) pre.add(deconstructCall(m, v, tmps));
            parts.addAll(tmps);
        }
        var vals = new ArrayList<String>();
        for (var i = 0; i < parts.size(); i++) {
            var t = tmp();
            pre.add("local " + t + " = " + parts.get(i) + ";");
            vals.add(t);
        }
        var sb = new StringBuilder();
        for (var i = 0; i < target.elems.size(); i++) {
            var el = target.elems.get(i);
            if (el instanceof Ast.DeclExpr de) {
                if (de.sym != null) pre.add(declare(de.sym.lua, vals.get(i)));
                continue;
            }
            if (el instanceof Ast.Name n && "_".equals(n.sym)) continue;
            if (el instanceof Ast.Tuple inner) {
                var savePre = pre;
                pre = new ArrayList<>();
                var fakeValue = new Ast.Name("__x");
                var code = deconstructInto(inner, vals.get(i), el.type);
                savePre.addAll(pre);
                pre = savePre;
                sb.append(code).append(' ');
                continue;
            }
            var store = lvalue(el);
            sb.append(store.write(convert(vals.get(i), i < parts.size() ? partType(vt, i) : Type.UNKNOWN, el.type, false))).append("; ");
        }
        pre.add(sb.toString());
        return statement ? "" : v;
    }

    private String deconstructInto(Ast.Tuple target, String v, Type vt) {
        var sb = new StringBuilder();
        for (var i = 0; i < target.elems.size(); i++) {
            var el = target.elems.get(i);
            var part = v + "[" + (i + 1) + "]";
            if (el instanceof Ast.DeclExpr de) {
                if (de.sym != null) sb.append(declare(de.sym.lua, part)).append(' ');
                continue;
            }
            var store = lvalue(el);
            sb.append(store.write(part)).append("; ");
        }
        return sb.toString();
    }

    private String deconstructCall(MethodSym m, String v, List<String> outs) {
        var boxes = new ArrayList<String>();
        for (var i = 0; i < outs.size(); i++) boxes.add("{}");
        var sb = new StringBuilder();
        var names = new ArrayList<String>();
        for (var i = 0; i < outs.size(); i++) names.add(outs.get(i) + "b");
        sb.append("local ").append(String.join(", ", names)).append(" = ").append(String.join(", ", boxes)).append("; ");
        String call;
        if (m.template != null) {
            call = template(m.template, v, names, null);
        } else if (m.isExtension) {
            var all = new ArrayList<String>();
            all.add(v);
            all.addAll(names);
            call = classRef(m.owner) + "." + m.lua + "(" + String.join(", ", all) + ")";
        } else {
            call = recvCall(v, m.lua, names);
        }
        sb.append("local _ = ").append(call).append("; local ").append(String.join(", ", outs)).append(" = ");
        for (var i = 0; i < names.size(); i++) sb.append(i > 0 ? ", " : "").append(names.get(i)).append(".v");
        sb.append("; ");
        return sb.toString();
    }

    private Type partType(Type t, int i) {
        t = Type.resolve(t);
        if (a.isTuple(t)) return ((ClassType) t).args.get(i);
        return Type.UNKNOWN;
    }

    private String deconstruct(Ast.Pattern pat, Expr init, boolean declare) {
        var v = tmp();
        pre.add("local " + v + " = " + expr(init) + ";");
        return deconstructValue(pat, v, init.type, declare);
    }

    private String deconstructValue(Ast.Pattern pat, String v, Type vt, boolean declare) {
        vt = Type.resolve(vt);
        if (pat instanceof Ast.VarPat vp) return vp.sym == null ? "" : declare(vp.sym.lua, copyIfStruct(v, vt));
        if (pat instanceof Ast.TypePat tp) return tp.sym == null ? "" : declare(tp.sym.lua, convert(v, vt, tp.type, false));
        if (pat instanceof Ast.DiscardPat) return "";
        if (!(pat instanceof Ast.RecordPat rp)) return "";
        var sb = new StringBuilder();
        var parts = new ArrayList<String>();
        var partTypes = new ArrayList<Type>();
        if (a.isTuple(vt)) {
            for (var i = 0; i < rp.subs.size(); i++) {
                parts.add(v + "[" + (i + 1) + "]");
                partTypes.add(((ClassType) vt).args.get(i));
            }
        } else {
            var m = rp.deconstruct != null ? rp.deconstruct : calls.findDeconstruct(vt, rp.subs.size());
            var tmps = new ArrayList<String>();
            for (var i = 0; i < rp.subs.size(); i++) tmps.add(tmp());
            if (m != null) {
                sb.append(deconstructCall(m, v, tmps));
                var map = Types.siteBindings(vt);
                for (var p : m.params) partTypes.add(Types.subst(p, map));
            }
            parts.addAll(tmps);
        }
        for (var i = 0; i < rp.subs.size(); i++) {
            var sub = rp.subs.get(i);
            var pt = i < partTypes.size() ? partTypes.get(i) : Type.UNKNOWN;
            if (sub instanceof Ast.RecordPat) {
                var t = tmp();
                sb.append("local ").append(t).append(" = ").append(parts.get(i)).append("; ");
                sb.append(deconstructValue(sub, t, pt, declare)).append(' ');
            } else {
                sb.append(deconstructValue(sub, i < parts.size() ? parts.get(i) : "nil", pt, declare)).append(' ');
            }
        }
        return sb.toString();
    }

    private String condExpr(Ast.Cond c) {
        var cnd = cond(c.cond);
        var savePre = pre;
        pre = new ArrayList<>();
        var x = convTo(c.a, c.type);
        var xp = pre;
        pre = new ArrayList<>();
        var y = convTo(c.b, c.type);
        var yp = pre;
        pre = savePre;
        if (xp.isEmpty() && yp.isEmpty() && neverFalsy(c.a, x, c.type)) return "(" + cnd + " and " + x + " or " + y + ")";
        var t = tmp();
        pre.add("local " + t + "; if " + cnd + " then " + String.join(" ", xp) + " " + t + " = " + x + " else " + String.join(" ", yp) + " " + t + " = " + y + " end");
        return t;
    }

    private boolean neverFalsy(Expr e, String code, Type t) {
        t = Type.resolve(t);
        if (a.isNullable(t)) return false;
        if (t instanceof Type.Prim p) return p.tag != Type.T_BOOLEAN;
        if (a.isEnum(t) || a.isStructTable(t)) return true;
        var s = LuaOut.strip(code);
        return e.constant instanceof String && s.startsWith("\"");
    }

    private String cast(Ast.Cast c) {
        var t = Type.resolve(c.type);
        if (c.operator != null) {
            var v = conv(c.expr);
            var r = invokeMethod(c.operator, null, List.of(v), false, null);
            return convert(r, c.operator.ret, t, true);
        }
        var code = expr(c.expr);
        var from = Type.resolve(c.expr.type);
        if (a.isNullable(t) && !a.isNullable(from) && from == Type.NULL) return "nil";
        var converted = convert(code, from, t, true);
        if (ex.checkedOps.containsKey(c) && from instanceof Type.Prim fp && t instanceof Type.Prim tp && CsExprs.isIntegral(tp)) {
            return "CS.checkedCast(" + code + ", " + Names.quote(primName(tp)) + ")";
        }
        return converted;
    }

    private String asExpr(Ast.As as) {
        var v = expr(as.expr);
        var t = Type.resolve(as.type);
        var tmpv = tmp();
        pre.add("local " + tmpv + " = " + v + ";");
        var inner = a.isNullable(t) ? a.nullableInner(t) : t;
        return "(" + isaTest(tmpv, inner) + " and " + convert(tmpv, as.expr.type, inner, false) + " or nil)";
    }

    private String isPattern(Ast.IsPattern ip) {
        var v = expr(ip.expr);
        if (!isPure(v)) {
            var t = tmp();
            pre.add("local " + t + " = " + v + ";");
            v = t;
        }
        var binds = new StringBuilder();
        var test = patternTest(v, ip.pattern, ip.expr.type, binds);
        if (binds.length() == 0) return test;
        var names = new ArrayList<String>();
        collectBindings(ip.pattern, names);
        declareBindings(names);
        var m = tmp();
        pre.add("local " + m + " = " + test + "; if " + m + " then " + binds.toString().replace("local ", "") + " end");
        return m;
    }

    private String lambda(Ast.Lambda lam) {
        var ordinal = closureCount++;
        var cls = clrClass(ctx.cls);
        var sam = lam.sam;
        var sig = sam == null ? "" : lambdaParams(lam, sam);
        String lname;
        if (capturesLocals(lam)) {
            lname = cls + ".<>c__DisplayClass" + hostOrdinal + "_0.<" + hostName + ">b__" + ordinal + "(" + sig + ")";
        } else if (usesThis(lam)) {
            lname = cls + ".<" + hostName + ">b__" + hostOrdinal + "_" + ordinal + "(" + sig + ")";
        } else {
            lname = cls + ".<>c.<" + hostName + ">b__" + hostOrdinal + "_" + ordinal + "(" + sig + ")";
        }
        fname(lam.line, lname);
        var save = ctx;
        ctx = new Ctx(save, save.cls, save.isStatic, false);
        var inv = lam.sam;
        var ret = lam.returnType;
        ctx.ret = lam.isAsync ? a.stmts.asyncResult(ret, true) : ret;
        ctx.name = save.name;
        var params = new ArrayList<String>();
        for (var p : lam.params) params.add(p.sym == null ? "_" : p.sym.lua);
        var savePre = pre;
        var saveHoisted = hoisted;
        pre = new ArrayList<>();
        hoisted = new ArrayList<>();
        String body;
        if (lam.exprBody != null) {
            if (ctx.ret.isVoid()) {
                body = exprStmt(lam.exprBody);
                body = String.join(" ", hoisted) + " " + String.join(" ", pre) + " " + body;
            } else {
                var v = copyValue(lam.exprBody, convTo(lam.exprBody, ctx.ret), ctx.ret);
                body = String.join(" ", hoisted) + " " + String.join(" ", pre) + " do return (" + v + ") end";
            }
        } else if (lam.blockBody != null) {
            if (CsStmts.containsYield(lam.blockBody)) {
                ctx.isIterator = true;
                body = "return CS.iterator(function(__yield) " + stmtList(lam.blockBody.stmts) + " end)";
            } else {
                body = stmtList(lam.blockBody.stmts) + LuaOut.at(lam.blockBody.endLine);
            }
        } else {
            body = "";
        }
        pre = savePre;
        hoisted = saveHoisted;
        ctx = save;
        if (lam.isAsync) body = "return CS.async(function() " + body + " end)";
        var step = isLeaf(lam.blockBody, lam.exprBody) ? "" : STEP;
        return "function(" + String.join(", ", params) + ") " + spillTable(lam.info) + refPrologue(lam.params) + step + body + " end";
    }

    private String newObj(Ast.New n) {
        var outMark = pendingOut.size();
        return afterCall(newObj0(n), outMark);
    }

    private String newObj0(Ast.New n) {
        var t = Type.resolve(n.type);
        if (n.constant != null) return constant(n.constant, t);
        if (t instanceof Type.Prim p) return defaultValue(p);
        if (t instanceof Type.TypeVar tv) {
            var made = "(" + factoryRef(tv) + ")()";
            if (n.init == null) return made;
            var o = tmp();
            pre.add("local " + o + " = " + made + ";");
            initItems(o, n.init, t);
            return o;
        }
        var c = t.classSym();
        if (c == null) return "nil";
        if (c.isDelegate()) return n.args.isEmpty() ? "nil" : conv(n.args.get(0).expr);
        String obj;
        var m = n.ctor;
        if (c.valueType && (m == null || m.params.isEmpty()) && !c.library) {
            obj = classRef(c) + ".__default()";
            if (m != null && m.decl != null) obj = classRef(c) + "." + m.lua + "(" + classRef(c) + ".__alloc())";
        } else if (m != null && m.template != null) {
            obj = template(m.template, "nil", argCodes(m, n.ordered == null ? List.of() : n.ordered, n.varargsCall), n);
        } else if (m != null) {
            var args = argList(m, n.ordered == null ? List.of() : n.ordered, n.varargsCall, true);
            if (c.library) {
                obj = c.lua + "." + m.lua + "(CS.alloc(" + c.lua + (t instanceof ClassType ct && !ct.args.isEmpty() ? ", " + Names.quote(clrName(t)) : "") + ")" + args + ")";
            } else {
                obj = staticTable(c) + "." + m.lua + "(" + withTypes(classRef(c) + ".__alloc()", c, t) + args + ")";
            }
        } else {
            obj = "CS.alloc(" + classRef(c) + ")";
        }
        if (n.init == null) return obj;
        var o = tmp();
        pre.add("local " + o + " = " + obj + ";");
        initItems(o, n.init, t);
        return o;
    }

    private String factoryRef(Type.TypeVar tv) {
        if (tv.owner instanceof MethodSym) return "__tp_" + Names.lua(tv.name);
        return "this.__tp_" + Names.lua(tv.name);
    }

    private String factory(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.TypeVar tv) return factoryRef(tv);
        if (t instanceof Type.Prim || a.isEnum(t)) return "function() return " + defaultValue(t) + " end";
        var c = t.classSym();
        if (c == null) return "function() return nil end";
        if (c.valueType && !c.library) return "function() return " + classRef(c) + ".__default() end";
        MethodSym zero = null;
        for (var k : c.ctors) {
            if (k.params.isEmpty()) zero = k;
        }
        if (zero == null) return "function() return " + (c.valueType ? defaultValue(t) : "nil") + " end";
        if (c.library) {
            if (zero.template != null) return "function() return " + template(zero.template, "nil", List.of(), null) + " end";
            return "function() return " + c.lua + "." + zero.lua + "(CS.alloc(" + c.lua + ", " + Names.quote(clrName(t)) + ")) end";
        }
        return "function() return " + classRef(c) + "." + zero.lua + "(" + withTypes(classRef(c) + ".__alloc()", c, t) + ") end";
    }

    private List<String> typeFactories(MethodSym m, Expr site) {
        var out = new ArrayList<String>();
        if (m.typeParams.isEmpty()) return out;
        var targs = ex.typeArgs.get(site);
        for (var i = 0; i < m.typeParams.size(); i++) {
            if (!m.typeParams.get(i).newConstraint) continue;
            out.add(targs != null && i < targs.size() ? factory(targs.get(i)) : "function() return nil end");
        }
        return out;
    }

    private String withTypes(String alloc, ClassSym c, Type t) {
        if (c.typeParams.isEmpty() || !(t instanceof ClassType ct)) return alloc;
        var parts = new ArrayList<String>();
        for (var i = 0; i < c.typeParams.size() && i < ct.args.size(); i++) {
            var tv = c.typeParams.get(i);
            if (tv.newConstraint) parts.add("__tp_" + Names.lua(tv.name) + " = " + factory(ct.args.get(i)));
        }
        if (parts.isEmpty()) return alloc;
        return "CS.withTypes(" + alloc + ", {" + String.join(", ", parts) + "})";
    }

    String clrName(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim p) {
            var pc = a.primClass(p);
            return pc == null ? "System.Object" : pc.fullName;
        }
        if (t instanceof Type.ArrayType at) return clrName(at.elem) + "[" + ",".repeat(at.rank - 1) + "]";
        if (a.isNullable(t)) return "System.Nullable`1[" + clrName(a.nullableInner(t)) + "]";
        if (t instanceof ClassType ct) {
            var base = ct.sym.library ? ct.sym.fullName + (ct.sym.typeParams.isEmpty() ? "" : "`" + ct.sym.typeParams.size()) : ct.sym.binaryName;
            if (ct.args.isEmpty()) return base;
            var sb = new StringBuilder(base).append('[');
            for (var i = 0; i < ct.args.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(clrName(ct.args.get(i)));
            }
            return sb.append(']').toString();
        }
        return "System.Object";
    }

    private void initItems(String o, Ast.ObjInit init, Type t) {
        for (var item : init.items) {
            if (item instanceof Ast.MemberInit mi) {
                if (mi.value instanceof Ast.ObjInit nested) {
                    var inner = tmp();
                    var read = mi.sym instanceof PropSym p ? propRead(o, p, t) : mi.sym instanceof FieldSym f ? o + "." + f.lua : "nil";
                    pre.add("local " + inner + " = " + read + ";");
                    initItems(inner, nested, nested.type);
                    continue;
                }
                var mt = mi.sym instanceof PropSym p ? Types.subst(p.type, Types.siteBindings(t)) : mi.sym instanceof FieldSym f ? Types.subst(f.type, Types.siteBindings(t)) : Type.UNKNOWN;
                var v = mi.value instanceof Ast.ArrayInit ai ? arrayInit(ai, mt) : copyValue(mi.value, convTo(mi.value, mt), mt);
                if (mi.sym instanceof PropSym p) pre.add(propWrite(o, p, v) + ";");
                else if (mi.sym instanceof FieldSym f) {
                    var tm = f.template;
                    if (tm != null && tm.startsWith("$0[")) pre.add(o + "[" + tm.substring(3, tm.length() - 1) + "] = " + v + ";");
                    else pre.add(o + "." + f.lua + " = " + v + ";");
                }
            } else if (item instanceof Ast.IndexInit ii && ii.sym instanceof PropSym p) {
                var args = new ArrayList<String>();
                var map = Types.siteBindings(t);
                for (var i = 0; i < ii.index.size(); i++) args.add(convTo(ii.index.get(i), i < p.params.size() ? Types.subst(p.params.get(i), map) : Type.UNKNOWN));
                args.add(convTo(ii.value, Types.subst(p.type, map)));
                if (p.setTemplate != null) {
                    pre.add(template(p.setTemplate, o, args, null) + ";");
                } else if (p.setter != null) {
                    pre.add(recvCall(o, p.setter.lua, args) + ";");
                }
            } else if (item instanceof Ast.ElemInit ei && ei.add != null) {
                var ordered = calls.elemOrdered.get(ei);
                var args = argCodes(ei.add, ordered == null ? new ArrayList<>(ei.args) : ordered, false);
                pre.add(invokeMethod(ei.add, o, args, false, null) + ";");
            }
        }
    }

    private String newArray(Ast.NewArray na) {
        var t = Type.resolve(na.type);
        if (na.init != null) return arrayInit(na.init, t);
        if (!(t instanceof Type.ArrayType at)) return "nil";
        var dims = new ArrayList<String>();
        for (var d : na.dims) dims.add(conv(d));
        if (at.rank > 1) return "CS.newMd(" + defaultValue(at.elem) + ", " + String.join(", ", dims) + ")";
        var elem = at.elem;
        var dv = defaultValue(elem);
        if (a.isStructTable(elem) && elem.classSym() != null && !elem.classSym().library) {
            return "CS.newStructArray(" + dims.get(0) + ", " + classRef(elem.classSym()) + ")";
        }
        return "CS.newArray(" + dims.get(0) + ", " + dv + ", " + Names.quote(clrName(t)) + ")";
    }

    String arrayInit(Ast.ArrayInit ai, Type t) {
        t = Type.resolve(t);
        if (!(t instanceof Type.ArrayType at)) return "nil";
        if (at.rank > 1) {
            var rows = new ArrayList<String>();
            for (var el : ai.elems) {
                if (el instanceof Ast.ArrayInit sub) {
                    var inner = at.rank == 2 ? new Type.ArrayType(at.elem, 1) : new Type.ArrayType(at.elem, at.rank - 1);
                    rows.add(arrayInit(sub, inner));
                }
            }
            return "CS.mdFromRows(" + at.rank + ", {" + String.join(", ", rows) + "})";
        }
        var elems = new ArrayList<String>();
        for (var el : ai.elems) {
            String code;
            if (el instanceof Ast.ArrayInit sub) code = arrayInit(sub, at.elem);
            else code = copyValue(el, convTo(el, at.elem), at.elem);
            elems.add(code);
        }
        var sb = new StringBuilder("CS.arr({");
        for (var i = 0; i < elems.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append('[').append(i).append("] = ").append(elems.get(i));
        }
        sb.append("}, ").append(elems.size()).append(", ").append(Names.quote(clrName(t))).append(')');
        return sb.toString();
    }

    private String collectionExpr(Ast.CollectionExpr ce) {
        var t = Type.resolve(ce.type);
        var elem = a.elementType(t);
        var parts = new ArrayList<String>();
        for (var i = 0; i < ce.elems.size(); i++) {
            var el = ce.elems.get(i);
            if (ce.spread.get(i)) parts.add("{spread = " + expr(el) + "}");
            else parts.add("{v = " + convTo(el, elem == null ? Type.UNKNOWN : elem) + "}");
        }
        var kind = t instanceof Type.ArrayType ? "array" : t.classSym() != null && t.classSym().fullName.equals("System.Collections.Generic.HashSet") ? "set" : "list";
        return "CS.collection(" + Names.quote(kind) + ", " + Names.quote(clrName(t)) + ", {" + String.join(", ", parts) + "})";
    }

    private String index(Ast.Index ix) {
        var tt = Type.resolve(ix.target.type);
        if (ix.nullCond) {
            var t = tmp();
            pre.add("local " + t + " = " + expr(ix.target) + ";");
            var savePre = pre;
            pre = new ArrayList<>();
            var read = indexRead(t, ix, tt);
            var rp = pre;
            pre = savePre;
            var r = tmp();
            pre.add("local " + r + "; if " + t + " ~= nil then " + String.join(" ", rp) + " " + r + " = " + read + " end");
            return r;
        }
        var recv = expr(ix.target);
        return indexRead(recv, ix, tt);
    }

    private String indexRead(String recv, Ast.Index ix, Type tt) {
        if (a.isNullable(tt)) tt = a.nullableInner(tt);
        if (ix.args.size() == 1 && ix.args.get(0) instanceof Ast.Range r) {
            if (a.isString(tt)) return "CS.String.range(" + recv + ", " + expr(r) + ")";
            if (tt instanceof Type.ArrayType) return "CS.Array.range(" + recv + ", " + expr(r) + ")";
            return recvCall(recv, "GetRangeR", List.of(expr(r)));
        }
        if (ix.sym instanceof PropSym p) {
            var idx = new ArrayList<String>();
            for (var x : ix.args) idx.add(indexArg(x));
            return indexerRead(recv, p, idx);
        }
        if (a.isString(tt)) return "CS.String.charAt(" + recv + ", " + indexArg(ix.args.get(0)) + ")";
        if (tt instanceof Type.ArrayType at && at.rank > 1) {
            var idx = new ArrayList<String>();
            for (var x : ix.args) idx.add(conv(x));
            return "CS.mdGet(" + recv + ", " + String.join(", ", idx) + ")";
        }
        var i = indexArg(ix.args.get(0));
        return "CS.aget(" + recv + ", " + i + ")";
    }

    private String interpolation(Ast.Interp in) {
        if (in.constant instanceof String s) return quote(s);
        var parts = new ArrayList<String>();
        for (var p : in.parts) {
            if (p instanceof String s) {
                parts.add(quote(s));
                continue;
            }
            if (p instanceof Ast.InterpHole h) {
                var t = Type.resolve(h.expr.type);
                var v = expr(h.expr);
                if (h.format != null || h.alignment != null) {
                    var align = h.alignment == null ? "nil" : conv(h.alignment);
                    parts.add("CS.fmtValue(" + boxForFormat(v, t) + ", " + (h.format == null ? "nil" : Names.quote(h.format)) + ", " + align + ")");
                } else {
                    parts.add(toStr(v, t));
                }
            }
        }
        if (parts.isEmpty()) return "\"\"";
        if (parts.size() > 60) return "table.concat({" + String.join(", ", parts) + "})";
        return "(" + String.join(" .. ", parts) + ")";
    }

    private String boxForFormat(String v, Type t) {
        t = Type.resolve(t);
        if (a.isNullable(t)) t = a.nullableInner(t);
        if (t instanceof Type.Prim p) return box(v, p);
        if (a.isEnum(t)) return "CS.boxEnum(" + v + ", " + classRef(t.classSym()) + ")";
        return v;
    }

    String toStr(String code, Type t) {
        t = Type.resolve(t);
        if (a.isNullable(t)) {
            var inner = a.nullableInner(t);
            var v = tmp();
            pre.add("local " + v + " = " + code + ";");
            return "(" + v + " == nil and \"\" or " + toStr(v, inner) + ")";
        }
        if (t instanceof Type.Prim p) {
            return switch (p.tag) {
                case Type.T_INT, Type.T_SHORT, Type.T_UBYTE, Type.T_BYTE, Type.T_USHORT, Type.T_UINT -> "CS.itostr(" + code + ")";
                case Type.T_LONG -> "CS.ltostr(" + code + ")";
                case Type.T_ULONG -> "CS.ultostr(" + code + ")";
                case Type.T_DOUBLE -> "CS.dtostr(" + code + ")";
                case Type.T_FLOAT -> "CS.ftostr(" + code + ")";
                case Type.T_CHAR -> "CS.chr(" + code + ")";
                case Type.T_BOOLEAN -> "(" + code + " and \"True\" or \"False\")";
                case Type.T_DECIMAL -> "CS.Decimal.tostr(" + code + ")";
                default -> "CS.str(" + code + ")";
            };
        }
        if (a.isString(t)) return isSimple(code) || LuaOut.strip(code).startsWith("\"") ? "(" + code + " or \"\")" : "(" + code + " or \"\")";
        if (a.isEnum(t)) return "CS.enumName(" + classRef(t.classSym()) + ", " + code + ")";
        if (t == Type.NULL) return "\"\"";
        return "CS.str(" + code + ")";
    }

    private String concat(Ast.Binary b) {
        var parts = new ArrayList<Expr>();
        flatten(b, parts);
        var codes = new ArrayList<String>();
        for (var p : parts) {
            var mark = pre.size();
            var code = p.constant instanceof String s ? quote(s) : p.constant != null && !a.isEnum(p.type) ? quote(CsExprs.constString(p.constant)) : toStr(expr(p), p.type);
            if (pre.size() > mark) {
                for (var j = 0; j < codes.size(); j++) {
                    if (!isPure(codes.get(j)) && !LuaOut.strip(codes.get(j)).startsWith("\"")) {
                        var t = tmp();
                        pre.add(mark, "local " + t + " = " + codes.get(j) + ";");
                        mark++;
                        codes.set(j, t);
                    }
                }
            }
            codes.add(code);
        }
        if (codes.size() > 60) return "table.concat({" + String.join(", ", codes) + "})";
        return "(" + String.join(" .. ", codes) + ")";
    }

    private void flatten(Expr e, List<Expr> parts) {
        if (e instanceof Ast.Binary b && b.op.equals("+") && b.operator == null && a.isString(b.opType) && e.constant == null) {
            flatten(b.left, parts);
            parts.add(b.right);
            return;
        }
        parts.add(e);
    }

    private String tuple(Ast.Tuple t) {
        var tt = Type.resolve(t.target != null ? t.target : t.type);
        var types = tt instanceof ClassType ct ? ct.args : List.<Type>of();
        var codes = new ArrayList<String>();
        var kinds = new ArrayList<String>();
        for (var i = 0; i < t.elems.size(); i++) {
            var el = t.elems.get(i);
            var et = i < types.size() ? types.get(i) : el.type;
            codes.add(copyValue(el, convTo(el, et), et));
            kinds.add(kindCode(kind(et)));
        }
        return "CS.tupleK({" + String.join(", ", kinds) + "}, " + String.join(", ", codes) + ")";
    }

    private String switchExpr(Ast.SwitchExpr se) {
        var sel = tmp();
        pre.add("local " + sel + " = " + expr(se.selector) + ";");
        var res = tmp();
        var st = Type.resolve(se.selector.type);
        var sb = new StringBuilder("local ").append(res).append("; repeat ");
        for (var c : se.cases) {
            var savePre = pre;
            pre = new ArrayList<>();
            var binds = new StringBuilder();
            var test = c.labels.isEmpty() ? "true" : patternTest(sel, (Ast.Pattern) c.labels.get(0), st, binds);
            var testPre = pre;
            pre = new ArrayList<>();
            String guard = null;
            List<String> guardPre = List.of();
            if (c.guard != null) {
                guard = cond(c.guard);
                guardPre = pre;
                pre = new ArrayList<>();
            }
            var value = c.arrow instanceof Expr ae ? (ae instanceof Ast.ThrowExpr ? expr(ae) : copyValue(ae, convTo(ae, se.type), se.type)) : "nil";
            var valuePre = pre;
            pre = savePre;
            sb.append("do ").append(String.join(" ", testPre)).append(" if ").append(test).append(" then ").append(binds);
            if (guard != null) sb.append(String.join(" ", guardPre)).append(" if ").append(guard).append(" then ");
            sb.append(String.join(" ", valuePre)).append(' ').append(res).append(" = ").append(value).append("; break ");
            if (guard != null) sb.append("end ");
            sb.append("end end ");
        }
        sb.append("CS.throwNew(\"SwitchExpressionException\", ").append(sel).append(") until true");
        pre.add(sb.toString());
        return res;
    }

    private String withExpr(Ast.With w) {
        var t = Type.resolve(w.type);
        var o = tmp();
        pre.add("local " + o + " = CS.clone(" + expr(w.expr) + ");");
        initItems(o, w.init, t);
        return o;
    }

    private String anonObj(Ast.AnonObj ao) {
        var parts = new ArrayList<String>();
        var names = new ArrayList<String>();
        var kinds = new ArrayList<String>();
        for (var i = 0; i < ao.names.size(); i++) {
            var name = ao.names.get(i);
            var e = ao.values.get(i);
            parts.add(Names.lua(name) + " = " + copyValue(e, conv(e), e.type));
            names.add(Names.quote(Names.lua(name)));
            kinds.add(kindCode(kind(e.type)));
        }
        var displayNames = new ArrayList<String>();
        for (var n : ao.names) displayNames.add(Names.quote(n));
        return "CS.anon({" + String.join(", ", parts) + "}, {" + String.join(", ", names) + "}, {" + String.join(", ", displayNames) + "}, {" + String.join(", ", kinds) + "})";
    }

    private String copyValue(Expr e, String code, Type t) {
        if (!a.isStructTable(t)) return code;
        if (e instanceof Ast.New || e instanceof Ast.Call || e instanceof Ast.Tuple || e instanceof Ast.Default || e instanceof Ast.With || e instanceof Ast.Invoke
            || e instanceof Ast.Cond || e instanceof Ast.SwitchExpr || e instanceof Ast.Binary) {
            return code;
        }
        return "CS.copy(" + code + ")";
    }

    private String copyIfStruct(String code, Type t) {
        return a.isStructTable(t) ? "CS.copy(" + code + ")" : code;
    }
}
