// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Ast.Expr;
import dan200.computercraft.core.lang.managed.Ast.Stmt;
import dan200.computercraft.core.lang.managed.Names;
import dan200.computercraft.core.lang.managed.Sym;
import dan200.computercraft.core.lang.managed.Sym.ClassSym;
import dan200.computercraft.core.lang.managed.Sym.LocalSym;
import dan200.computercraft.core.lang.managed.Sym.MethodSym;
import dan200.computercraft.core.lang.managed.Type;
import dan200.computercraft.core.lang.managed.Type.ClassType;
import dan200.computercraft.core.lang.managed.Types;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class CsStmts {
    private final CsAttr a;

    static final ThreadLocal<List<Ast.FuncInfo>> ALL_INFOS = ThreadLocal.withInitial(ArrayList::new);

    CsStmts(CsAttr a) {
        this.a = a;
    }

    static final class Fn {
        final @Nullable Fn outer;
        final ClassSym cls;
        final boolean isStatic;
        final @Nullable MethodSym method;
        Type ret;
        final boolean isLambda;
        final Ast.FuncInfo info = new Ast.FuncInfo();
        boolean isIterator;
        boolean isAsync;
        boolean isCtor;
        Type yieldType = Type.UNKNOWN;
        @Nullable List<Type> returnTypes;
        boolean returnsValue;
        boolean returnsVoid;
        int loopDepth;
        int switchDepth;
        final ArrayList<ArrayList<Ast.Goto>> switchGotos = new ArrayList<>();
        final Set<String> labels = new HashSet<>();
        boolean isInitOnly;

        Fn(@Nullable Fn outer, ClassSym cls, boolean isStatic, @Nullable MethodSym method, Type ret, boolean isLambda) {
            this.outer = outer;
            this.cls = cls;
            this.isStatic = isStatic;
            this.method = method;
            this.ret = ret;
            this.isLambda = isLambda;
            info.owner = cls;
            info.isStatic = isStatic;
            info.returnType = ret;
            ALL_INFOS.get().add(info);
        }

        Fn methodFn() {
            var f = this;
            while (f.isLambda && f.outer != null) f = f.outer;
            return f;
        }
    }

    static final class Scope {
        final @Nullable Scope parent;
        final Fn fn;
        final Map<String, LocalSym> vars = new HashMap<>();
        final Map<String, MethodSym> functions = new HashMap<>();

        Scope(@Nullable Scope parent, Fn fn) {
            this.parent = parent;
            this.fn = fn;
        }

        @Nullable LocalSym find(String name) {
            for (var s = this; s != null; s = s.parent) {
                var v = s.vars.get(name);
                if (v != null) return v;
            }
            return null;
        }

        @Nullable MethodSym findFunction(String name) {
            for (var s = this; s != null; s = s.parent) {
                var v = s.functions.get(name);
                if (v != null) return v;
            }
            return null;
        }
    }

    final List<Fn> functions = new ArrayList<>();

    void checkClass(ClassSym c) {
        if (c.library || c.decl == null) return;
        var cd = c.decl;
        if (c.has(Sym.STATIC)) {
            for (var m : cd.members) {
                if (m instanceof Ast.FieldDecl fd && !fd.isConst && !fd.mods.has(Sym.STATIC)) {
                    a.error(fd.decls.get(0), "error CS0708: '" + fd.decls.get(0).name + "': cannot declare instance members in a static class");
                } else if (m instanceof Ast.MethodDecl md && !md.mods.has(Sym.STATIC) && md.kind == Ast.M_METHOD) {
                    a.errorAt(md.pline > 0 ? md.pline : md.line, md.pline > 0 ? md.pcol : md.col, md.col + 1, "error CS0708: '" + md.name + "': cannot declare instance members in a static class");
                }
            }
        }
        for (var list : c.methods.values()) {
            for (var m : list) {
                if (!m.has(Sym.OVERRIDE)) continue;
                var over = a.overridden(m);
                var md = m.decl;
                if (over == null && !overridesLibrary(c, m)) {
                    if (md != null) a.errorAt(md.pline, md.pcol, md.pcol + 1, "error CS0115: '" + CsAttr.methodDisplay(m) + "': no suitable method found to override");
                } else if (over != null && md != null && !over.owner.isInterface() && !over.has(Sym.VIRTUAL) && !over.has(Sym.ABSTRACT) && !over.has(Sym.OVERRIDE)) {
                    a.errorAt(md.pline, md.pcol, md.pcol + 1, "error CS0506: '" + CsAttr.methodDisplay(m) + "': cannot override inherited member '" + CsAttr.methodDisplay(over)
                        + "' because it is not marked virtual, abstract, or override");
                }
            }
        }
        if (c.valueType && !c.isEnum() && cd.components == null) {
            var initializers = false;
            var ctor = false;
            for (var m : cd.members) {
                if (m instanceof Ast.FieldDecl fd && !fd.mods.has(Sym.STATIC) && !fd.isConst && fd.decls.stream().anyMatch(d -> d.init != null)) initializers = true;
                if (m instanceof Ast.PropertyDecl pd && !pd.mods.has(Sym.STATIC) && pd.init != null) initializers = true;
                if (m instanceof Ast.MethodDecl md && md.kind == Ast.M_CTOR) ctor = true;
            }
            if (initializers && !ctor) {
                a.errorAt(cd.pline, cd.pcol, cd.pcol + 1, "error CS8983: A 'struct' with field initializers must include an explicitly declared constructor.");
            }
        }
        if (c.has(Sym.ABSTRACT) || c.isInterface()) return;
        var missing = unimplementedAbstract(c);
        if (missing != null) {
            a.errorAt(cd.pline, cd.pcol, cd.pcol + 1, "error CS0534: '" + CsAttr.qualifiedDisplay(c) + "' does not implement inherited abstract member '" + memberDisplay(missing) + "'");
        }
        for (var it : allInterfaces(c)) {
            var ic = it.classSym();
            if (ic == null) continue;
            a.members(ic);
            for (var list : ic.methods.values()) {
                for (var im : list) {
                    if (!im.isAbstract() || im.isStatic()) continue;
                    if (findImplementation(c, im, it) == null) {
                        a.errorAt(cd.impls.isEmpty() ? cd.pline : cd.impls.get(0).line, cd.impls.isEmpty() ? cd.pcol : cd.impls.get(0).col, cd.pcol + 1,
                            "error CS0535: '" + CsAttr.qualifiedDisplay(c) + "' does not implement interface member '" + memberDisplay(im) + "'");
                        return;
                    }
                }
            }
            for (var p : ic.props.values()) {
                var found = a.findProperty(new ClassType(c, List.of()), p.name);
                if (found == null || found.owner == ic) {
                    if (p.getter != null && p.getter.has(Sym.DEFAULT)) continue;
                    if (ic.library) continue;
                    a.errorAt(cd.impls.isEmpty() ? cd.pline : cd.impls.get(0).line, cd.impls.isEmpty() ? cd.pcol : cd.impls.get(0).col, cd.pcol + 1,
                        "error CS0535: '" + CsAttr.qualifiedDisplay(c) + "' does not implement interface member '" + CsAttr.qualifiedDisplay(ic) + "." + p.name + "'");
                    return;
                }
            }
        }
    }

    private boolean overridesLibrary(ClassSym c, MethodSym m) {
        for (var s = c.superclass == null ? null : c.superclass.classSym(); s != null; s = s.superclass == null ? null : s.superclass.classSym()) {
            for (var cand : s.methodsNamed(m.name)) {
                if (cand.params.size() == m.params.size()) return true;
            }
        }
        return m.name.equals("ToString") && m.params.isEmpty() || m.name.equals("Equals") && m.params.size() == 1 || m.name.equals("GetHashCode") && m.params.isEmpty();
    }

    static String memberDisplay(MethodSym m) {
        if (m.property != null) return CsAttr.qualifiedDisplay(m.owner) + "." + m.property.name + "." + (m.name.startsWith("get_") ? "get" : "set");
        return CsAttr.methodDisplay(m);
    }

    private List<Type> allInterfaces(ClassSym c) {
        var out = new ArrayList<Type>();
        var seen = new HashSet<ClassSym>();
        for (var k = c; k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
            for (var i : k.interfaces) collectInterfaces(i, out, seen);
        }
        return out;
    }

    private void collectInterfaces(Type t, List<Type> out, Set<ClassSym> seen) {
        var c = t.classSym();
        if (c == null || !seen.add(c)) return;
        out.add(t);
        a.members(c);
        var map = Types.siteBindings(t);
        for (var i : c.interfaces) collectInterfaces(Types.subst(i, map), out, seen);
    }

    @Nullable MethodSym findImplementation(ClassSym c, MethodSym im, Type iface) {
        var map = Types.siteBindings(iface);
        for (var k = c; k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
            a.members(k);
            for (var m : k.methodsNamed(im.name)) {
                if (m.isStatic() || m.params.size() != im.params.size()) continue;
                var ok = true;
                for (var i = 0; i < m.params.size(); i++) {
                    var want = Types.subst(im.params.get(i), map);
                    if (!Type.same(a.types.erasure(want), a.types.erasure(m.params.get(i))) && !(want instanceof Type.TypeVar) && !(m.params.get(i) instanceof Type.TypeVar)) ok = false;
                }
                if (ok) return m;
            }
            if (k.decl != null) {
                for (var mem : k.decl.members) {
                    if (mem instanceof Ast.MethodDecl md && md.explicitInterface != null && md.name.equals(im.name) && md.sym != null) return md.sym;
                }
            }
        }
        return im.has(Sym.DEFAULT) ? im : null;
    }

    private @Nullable MethodSym unimplementedAbstract(ClassSym c) {
        var chain = new ArrayList<ClassSym>();
        for (var k = c.superclass == null ? null : c.superclass.classSym(); k != null; k = k.superclass == null ? null : k.superclass.classSym()) chain.add(k);
        for (var base : chain) {
            if (base.library) continue;
            for (var list : base.methods.values()) {
                for (var m : list) {
                    if (!m.isAbstract()) continue;
                    if (!implementedBelow(c, base, m)) return m;
                }
            }
            for (var p : base.props.values()) {
                if (!p.has(Sym.ABSTRACT)) continue;
                var found = false;
                for (var k = c; k != base && k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
                    var q = k.props.get(p.name);
                    if (q != null && q.has(Sym.OVERRIDE)) found = true;
                }
                if (!found && p.getter != null) return p.getter;
            }
        }
        return null;
    }

    private boolean implementedBelow(ClassSym c, ClassSym base, MethodSym m) {
        for (var k = c; k != base && k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
            for (var cand : k.methodsNamed(m.name)) {
                if (cand.has(Sym.OVERRIDE) && a.sameParams(cand, m)) return true;
            }
        }
        return false;
    }

    MethodSym topLevel(ClassSym program, List<Stmt> stmts) {
        var main = new MethodSym("<Main>$", program);
        main.flags = Sym.STATIC | Sym.PRIVATE;
        var stringArr = new Type.ArrayType(new ClassType(a.stringSym, List.of()));
        main.params.add(stringArr);
        main.paramNames.add("args");
        main.refKinds.add(0);
        main.defaults.add(null);
        main.lua = "__Main";
        program.addMethod(main);
        var usesAwait = containsAwait(stmts);
        var fn = new Fn(null, program, true, main, Type.VOID, false);
        fn.isAsync = usesAwait;
        main.isAsync = usesAwait;
        topLevelFn = fn;
        var scope = new Scope(null, fn);
        var args = new LocalSym("args", stringArr);
        args.isParam = true;
        args.lua = "args";
        args.owner = fn.info;
        scope.vars.put("args", args);
        fn.info.locals.add(args);
        hoistFunctions(stmts, scope);
        topLevelScope = scope;
        stmtList(stmts, scope);
        if (fn.returnsValue) main.ret = Type.INT;
        functions.add(fn);
        topLevelInfo = fn.info;
        return main;
    }

    @Nullable Fn topLevelFn;
    @Nullable Scope topLevelScope;
    Ast.@Nullable FuncInfo topLevelInfo;

    private static boolean containsAwait(List<Stmt> stmts) {
        var found = new boolean[1];
        new CsWalk() {
            @Override
            boolean expr(Expr e) {
                if (e instanceof Ast.Await) found[0] = true;
                return !(e instanceof Ast.Lambda);
            }

            @Override
            boolean stmt(Stmt s) {
                if (s instanceof Ast.ForEach fe && fe.mods.has(Sym.ASYNC)) found[0] = true;
                return !(s instanceof Ast.LocalFunc);
            }
        }.stmts(stmts);
        return found[0];
    }

    void attribClass(ClassSym c) {
        if (c.library || c.decl == null) return;
        var cd = c.decl;
        for (var m : cd.members) {
            if (m instanceof Ast.FieldDecl fd) {
                for (var d : fd.decls) {
                    var f = d.field;
                    if (f == null || d.init == null) continue;
                    var fn = new Fn(null, c, f.isStatic(), null, Type.VOID, false);
                    var scope = new Scope(primaryScope(c, fn), fn);
                    if (d.init instanceof Ast.ArrayInit ai) {
                        a.exprs.arrayInit(ai, f.type, scope);
                    } else {
                        a.exprs.attribAs(d.init, f.type, scope);
                    }
                    if (f.has(Sym.CONST)) {
                        f.constValue = d.init.constant;
                        f.constResolved = true;
                        if (d.init.constant == null && !d.init.type.isUnknown()) a.error(d.init, "error CS0133: The expression being assigned to '" + c.name + "." + f.name + "' must be constant");
                    }
                    functions.add(fn);
                    initInfos.put(d, fn.info);
                }
            } else if (m instanceof Ast.PropertyDecl pd) {
                attribProperty(c, pd);
            } else if (m instanceof Ast.MethodDecl md) {
                attribMethod(c, md);
            }
        }
        if (cd.kind == Ast.K_ENUM) {
            for (var ec : cd.constants) {
                var f = c.fields.get(ec.name);
                if (f != null) a.enumValue(f);
            }
        }
        if (cd.baseArgs != null) {
            var fn = new Fn(null, c, false, null, Type.VOID, false);
            var scope = new Scope(primaryScope(c, fn), fn);
            baseArgsInfo.put(c, fn.info);
            a.exprs.baseArgs(c, cd.baseArgs, scope);
            functions.add(fn);
        }
    }

    final Map<Ast.Declarator, Ast.FuncInfo> initInfos = new HashMap<>();
    final Map<ClassSym, Ast.FuncInfo> baseArgsInfo = new HashMap<>();
    final Map<ClassSym, Map<String, LocalSym>> primaryParams = new HashMap<>();

    @Nullable Scope primaryScope(ClassSym c, Fn fn) {
        var cd = c.decl;
        if (cd == null || cd.components == null) return null;
        var params = primaryParams.computeIfAbsent(c, k -> {
            var m = new HashMap<String, LocalSym>();
            var ctor = c.ctors.isEmpty() ? null : c.ctors.get(0);
            var comps = cd.components == null ? List.<Ast.Param>of() : cd.components;
            for (var i = 0; i < comps.size(); i++) {
                var p = comps.get(i);
                var t = ctor != null && i < ctor.params.size() ? ctor.params.get(i) : Type.UNKNOWN;
                var local = new LocalSym(p.name, t);
                local.isParam = true;
                local.lua = "this.__p_" + Names.lua(p.name);
                m.put(p.name, local);
                p.sym = local;
            }
            return m;
        });
        var s = new Scope(null, fn);
        s.vars.putAll(params);
        if (fn.method != null || fn.isCtor) {
            for (var name : params.keySet()) {
                if (c.props.containsKey(name) || c.fields.containsKey(name) || !c.methodsNamed(name).isEmpty()) s.vars.remove(name);
            }
        }
        return s;
    }

    private void attribProperty(ClassSym c, Ast.PropertyDecl pd) {
        var p = pd.sym;
        if (p == null) return;
        if (pd.init != null) {
            var fn = new Fn(null, c, p.isStatic(), null, Type.VOID, false);
            var scope = new Scope(primaryScope(c, fn), fn);
            if (pd.init instanceof Ast.ArrayInit ai) a.exprs.arrayInit(ai, p.type, scope);
            else a.exprs.attribAs(pd.init, p.type, scope);
            functions.add(fn);
            pd.info = fn.info;
        }
        if (pd.exprBody != null && p.getter != null) {
            var fn = new Fn(null, c, p.isStatic(), p.getter, p.type, false);
            var scope = new Scope(primaryScope(c, fn), fn);
            addIndexerParams(pd, p.getter, scope);
            a.exprs.attribAs(pd.exprBody, p.type, scope);
            functions.add(fn);
            accessorInfos.put(p.getter, fn.info);
        }
        for (var acc : new Ast.Accessor[]{pd.getter, pd.setter}) {
            if (acc == null || acc.body == null && acc.exprBody == null) continue;
            var m = acc == pd.getter ? p.getter : p.setter;
            if (m == null) continue;
            var isGet = acc == pd.getter;
            var fn = new Fn(null, c, p.isStatic(), m, isGet ? p.type : Type.VOID, false);
            var scope = new Scope(primaryScope(c, fn), fn);
            addIndexerParams(pd, m, scope);
            if (!isGet) {
                var value = new LocalSym("value", p.type);
                value.isParam = true;
                value.lua = "value";
                value.owner = fn.info;
                scope.vars.put("value", value);
                fn.info.locals.add(value);
            }
            if (acc.exprBody != null) {
                if (isGet) a.exprs.attribAs(acc.exprBody, p.type, scope);
                else a.exprs.attribStatementExpr(acc.exprBody, scope);
            } else if (acc.body != null) {
                fn.isIterator = isGet && containsYield(acc.body);
                if (fn.isIterator) setupIterator(fn, p.type, acc);
                hoistFunctions(acc.body.stmts, scope);
                block(acc.body, new Scope(scope, fn));
                if (isGet && !fn.isIterator && canCompleteNormally(acc.body)) {
                    a.errorAt(acc.line, acc.col, acc.col + 3, "error CS0161: '" + CsAttr.qualifiedDisplay(c) + "." + (p.isIndexer ? "this[]" : p.name) + ".get': not all code paths return a value");
                }
            }
            acc.info = fn.info;
            accessorInfos.put(m, fn.info);
            functions.add(fn);
        }
    }

    final Map<MethodSym, Ast.FuncInfo> accessorInfos = new HashMap<>();

    private void addIndexerParams(Ast.PropertyDecl pd, MethodSym m, Scope scope) {
        for (var i = 0; i < pd.params.size(); i++) {
            var prm = pd.params.get(i);
            var local = new LocalSym(prm.name, i < m.params.size() ? m.params.get(i) : Type.UNKNOWN);
            local.isParam = true;
            local.lua = Names.lua(prm.name);
            local.owner = scope.fn.info;
            prm.sym = local;
            scope.vars.put(prm.name, local);
            scope.fn.info.locals.add(local);
        }
    }

    void attribMethod(ClassSym c, Ast.MethodDecl md) {
        var m = md.sym;
        if (m == null) return;
        var fn = new Fn(null, c, m.isStatic(), m, m.ret, false);
        fn.isCtor = m.isCtor;
        fn.isAsync = m.isAsync;
        var scope = new Scope(primaryScope(c, fn), fn);
        declareParams(md.params, m, scope);
        if (md.ctorInit != null) {
            a.exprs.ctorInit(c, md.ctorInit, scope);
        } else if (m.isCtor && !c.valueType && c.superclass != null) {
            implicitBaseCtor(c, md);
        }
        var body = md.body;
        if (md.exprBody != null) {
            var ret = asyncResult(m.ret, m.isAsync);
            if (ret.isVoid() || m.isCtor) a.exprs.attribStatementExpr(md.exprBody, scope);
            else a.exprs.attribAs(md.exprBody, ret, scope);
        } else if (body != null) {
            fn.isIterator = containsYield(body);
            if (fn.isIterator) setupIterator(fn, m.ret, md);
            if (m.isAsync) fn.ret = asyncResult(m.ret, true);
            hoistFunctions(body.stmts, scope);
            block(body, new Scope(scope, fn));
            if (!fn.ret.isVoid() && !fn.isIterator && !m.isCtor && canCompleteNormally(body) && !(m.isAsync && fn.ret.isVoid())) {
                a.errorAt(md.pline, md.pcol, md.pcol + md.name.length(), "error CS0161: '" + CsAttr.methodDisplay(m) + "': not all code paths return a value");
            }
        } else if (!m.isAbstract() && !c.isInterface() && !md.mods.has(Sym.EXTERN) && !md.mods.has(Sym.PARTIAL)) {
            a.errorAt(md.pline, md.pcol, md.pcol + 1, "error CS0501: '" + CsAttr.methodDisplay(m) + "' must declare a body because it is not marked abstract, extern, or partial");
        }
        if (body != null || md.exprBody != null) {
            if (m.isAbstract() && !c.isInterface()) {
                a.errorAt(md.pline, md.pcol, md.pcol + 1, "error CS0500: '" + CsAttr.methodDisplay(m) + "' cannot declare a body because it is marked abstract");
            }
        }
        md.info = fn.info;
        functions.add(fn);
    }

    private void implicitBaseCtor(ClassSym c, Ast.MethodDecl md) {
        var sc = c.superclass == null ? null : c.superclass.classSym();
        if (sc == null || sc.library) return;
        a.members(sc);
        var ok = sc.ctors.isEmpty();
        for (var ctor : sc.ctors) {
            if (ctor.params.isEmpty() || ctor.varargs && ctor.params.size() == 1) ok = true;
            var allDefault = true;
            for (var d : ctor.defaults) {
                if (d == null) allDefault = false;
            }
            if (allDefault) ok = true;
        }
        if (!ok) {
            var ctor = sc.ctors.get(0);
            a.errorAt(md.pline, md.pcol, md.pcol + 1, "error CS7036: There is no argument given that corresponds to the required parameter '" + ctor.paramNames.get(0) + "' of '" + CsAttr.methodDisplay(ctor) + "'");
        }
    }

    Type asyncResult(Type ret, boolean isAsync) {
        if (!isAsync) return ret;
        var r = Type.resolve(ret);
        if (r instanceof ClassType ct && (ct.sym.fullName.equals("System.Threading.Tasks.Task") || ct.sym.fullName.equals("System.Threading.Tasks.ValueTask"))) {
            return ct.args.isEmpty() ? Type.VOID : ct.args.get(0);
        }
        return r;
    }

    void declareParams(List<Ast.Param> params, MethodSym m, Scope scope) {
        for (var i = 0; i < params.size(); i++) {
            var p = params.get(i);
            var t = i < m.params.size() ? m.params.get(i) : Type.UNKNOWN;
            var local = declare(p.name, t, p, scope);
            local.isParam = true;
            local.refKind = p.refKind;
            p.sym = local;
            if (p.defaultValue != null) a.exprs.attribAs(p.defaultValue, t, scope);
        }
    }

    private void setupIterator(Fn fn, Type ret, Ast.Node at) {
        var r = Type.resolve(ret);
        var e = a.elementType(r);
        if (r instanceof ClassType ct && ct.sym.fullName.equals("System.Collections.Generic.IEnumerator") && ct.args.size() == 1) e = ct.args.get(0);
        if (e == null) {
            a.error(at, "error CS1624: The body of '" + (fn.method == null ? "" : CsAttr.methodDisplay(fn.method)) + "' cannot be an iterator block because '" + CsAttr.show(ret) + "' is not an iterator interface type");
            e = Type.UNKNOWN;
        }
        fn.yieldType = e;
        fn.info.isIterator = true;
        if (fn.method != null) fn.method.isIterator = true;
    }

    static boolean containsYield(Stmt body) {
        var found = new boolean[1];
        new CsWalk() {
            @Override
            boolean stmt(Stmt s) {
                if (s instanceof Ast.YieldReturn) found[0] = true;
                return !(s instanceof Ast.LocalFunc);
            }

            @Override
            boolean expr(Expr e) {
                return !(e instanceof Ast.Lambda);
            }
        }.visit(body);
        return found[0];
    }

    void hoistFunctions(List<Stmt> stmts, Scope scope) {
        for (var s : stmts) {
            if (s instanceof Ast.LocalFunc lf) localFunctionSym(lf.decl, scope);
        }
    }

    private void localFunctionSym(Ast.MethodDecl md, Scope scope) {
        var fn = scope.fn;
        var m = new MethodSym(md.name, fn.cls);
        m.decl = md;
        md.sym = m;
        m.flags = (fn.isStatic || md.mods.has(Sym.STATIC) ? Sym.STATIC : 0) | Sym.PRIVATE;
        m.isAsync = md.mods.has(Sym.ASYNC);
        var ctx = a.classCtx(fn.cls).withMethod(md);
        if (fn.method != null && fn.method.decl != null) ctx = ctx.withTypeVars(fn.method.typeParams);
        for (var tp : md.typeParams) {
            var tv = new Type.TypeVar(tp.name);
            tp.sym = tv;
            tv.owner = m;
            m.typeParams.add(tv);
        }
        ctx = ctx.withTypeVars(m.typeParams);
        m.ret = md.ret == null ? Type.VOID : a.resolveType(md.ret, ctx);
        for (var p : md.params) {
            m.params.add(a.resolveType(p.typeNode, ctx));
            m.paramNames.add(p.name);
            m.refKinds.add(p.refKind);
            m.defaults.add(p.defaultValue);
            if (p.varargs) m.varargs = true;
        }
        var holder = new LocalSym(md.name, Type.UNKNOWN);
        holder.lua = Names.lua(md.name);
        holder.owner = fn.info;
        holder.function = m;
        m.local = holder;
        m.lua = holder.lua;
        if (scope.functions.containsKey(md.name) || scope.vars.containsKey(md.name)) {
            a.errorAt(md.pline, md.pcol, md.pcol + md.name.length(), "error CS0128: A local variable or function named '" + md.name + "' is already defined in this scope");
        }
        scope.functions.put(md.name, m);
        fn.info.locals.add(holder);
    }

    private void localFunctionBody(Ast.MethodDecl md, Scope scope) {
        var m = md.sym;
        if (m == null) return;
        var outer = scope.fn;
        var fn = new Fn(outer, outer.cls, m.isStatic() && outer.isStatic, m, m.ret, true);
        fn.isAsync = m.isAsync;
        var inner = new Scope(scope, fn);
        declareParams(md.params, m, inner);
        if (md.exprBody != null) {
            var ret = asyncResult(m.ret, m.isAsync);
            if (ret.isVoid()) a.exprs.attribStatementExpr(md.exprBody, inner);
            else a.exprs.attribAs(md.exprBody, ret, inner);
        } else if (md.body != null) {
            fn.isIterator = containsYield(md.body);
            if (fn.isIterator) setupIterator(fn, m.ret, md);
            if (m.isAsync) fn.ret = asyncResult(m.ret, true);
            hoistFunctions(md.body.stmts, inner);
            block(md.body, new Scope(inner, fn));
            if (!fn.ret.isVoid() && !fn.isIterator && canCompleteNormally(md.body)) {
                a.errorAt(md.pline, md.pcol, md.pcol + md.name.length(), "error CS0161: '" + CsAttr.qualifiedDisplay(outer.cls) + "." + localFunctionName(md, outer) + "': not all code paths return a value");
            }
        }
        md.info = fn.info;
        functions.add(fn);
    }

    private static String localFunctionName(Ast.MethodDecl md, Fn outer) {
        var m = outer.methodFn().method;
        var owner = m == null ? "" : m.name.equals("<Main>$") ? "<Main>$" : m.name;
        return "<" + owner + ">g__" + md.name + "|0_0(" + ")";
    }

    LocalSym declare(String name, Type type, Ast.Node at, Scope scope) {
        if (name.equals("_")) {
            var discard = new LocalSym("_", type);
            discard.lua = "_";
            return discard;
        }
        if (scope.vars.containsKey(name) || scope.functions.containsKey(name)) {
            a.errorAt(at.line, at.col, at.col + name.length(), "error CS0128: A local variable or function named '" + name + "' is already defined in this scope");
        } else {
            for (var s = scope.parent; s != null; s = s.parent) {
                if (s.fn != scope.fn) break;
                if (s.vars.containsKey(name)) {
                    var existing = s.vars.get(name);
                    if (existing != null && existing.lua.startsWith("this.__p_")) break;
                    a.errorAt(at.line, at.col, at.col + name.length(), "error CS0136: A local or parameter named '" + name
                        + "' cannot be declared in this scope because that name is used in an enclosing local scope to define a local or parameter");
                    break;
                }
            }
        }
        var local = new LocalSym(name, type);
        local.lua = Names.lua(name);
        local.owner = scope.fn.info;
        local.line = at.line;
        local.col = at.col;
        scope.vars.put(name, local);
        scope.fn.info.locals.add(local);
        return local;
    }

    void block(Ast.Block b, Scope scope) {
        hoistFunctions(b.stmts, scope);
        stmtList(b.stmts, scope);
    }

    void stmtList(List<Stmt> list, Scope scope) {
        var reported = false;
        for (var i = 0; i < list.size(); i++) {
            var s = list.get(i);
            stmt(s, scope);
            if (!reported && i + 1 < list.size() && !canCompleteNormally(s) && !(list.get(i + 1) instanceof Ast.LocalFunc) && !(list.get(i + 1) instanceof Ast.Labeled)) {
                var nxt = list.get(i + 1);
                a.warning(nxt, "warning CS0162: Unreachable code detected");
                reported = true;
            }
        }
    }

    void stmt(Stmt s, Scope scope) {
        var fn = scope.fn;
        if (s instanceof Ast.Block b) {
            block(b, new Scope(scope, fn));
        } else if (s instanceof Ast.LocalVar lv) {
            localVar(lv, scope);
        } else if (s instanceof Ast.Deconstruct d) {
            a.exprs.deconstructDecl(d, scope);
        } else if (s instanceof Ast.LocalFunc lf) {
            if (lf.decl.sym == null) localFunctionSym(lf.decl, scope);
            localFunctionBody(lf.decl, scope);
        } else if (s instanceof Ast.ExprStmt es) {
            a.exprs.attribStatementExpr(es.expr, scope);
        } else if (s instanceof Ast.If ifs) {
            a.exprs.attribCond(ifs.cond, scope);
            var thenScope = new Scope(scope, fn);
            thenScope.vars.putAll(a.exprs.bindings(ifs.cond, true));
            embedded(ifs.then, thenScope);
            if (ifs.els != null) {
                var elseScope = new Scope(scope, fn);
                elseScope.vars.putAll(a.exprs.bindings(ifs.cond, false));
                embedded(ifs.els, elseScope);
            }
            if (ifs.els == null && !canCompleteNormally(ifs.then)) scope.vars.putAll(a.exprs.bindings(ifs.cond, false));
        } else if (s instanceof Ast.While w) {
            a.exprs.attribCond(w.cond, scope);
            var body = new Scope(scope, fn);
            body.vars.putAll(a.exprs.bindings(w.cond, true));
            loop(w.body, body);
        } else if (s instanceof Ast.DoWhile dw) {
            loop(dw.body, new Scope(scope, fn));
            a.exprs.attribCond(dw.cond, scope);
        } else if (s instanceof Ast.For f) {
            var inner = new Scope(scope, fn);
            for (var i : f.init) {
                stmt(i, inner);
                if (i instanceof Ast.LocalVar lv) {
                    for (var d : lv.decls) {
                        if (d.sym != null) d.sym.loopControl = true;
                    }
                }
            }
            if (f.cond != null) a.exprs.attribCond(f.cond, inner);
            var body = new Scope(inner, fn);
            if (f.cond != null) body.vars.putAll(a.exprs.bindings(f.cond, true));
            loop(f.body, body);
            for (var u : f.update) a.exprs.attribStatementExpr(u, body);
        } else if (s instanceof Ast.ForEach fe) {
            forEach(fe, scope);
        } else if (s instanceof Ast.Return r) {
            ret(r, scope);
        } else if (s instanceof Ast.Break br) {
            if (fn.loopDepth == 0 && fn.switchDepth == 0) a.error(br, "error CS0139: No enclosing loop out of which to break or continue");
        } else if (s instanceof Ast.Continue ct) {
            if (fn.loopDepth == 0) a.error(ct, "error CS0139: No enclosing loop out of which to break or continue");
        } else if (s instanceof Ast.Throw t) {
            if (t.value == null) {
                if (!inCatch(scope)) a.error(t, "error CS0156: A throw statement with no arguments is not allowed outside of a catch clause");
            } else {
                var tt = a.exprs.attrib(t.value, null, scope);
                if (!tt.isUnknown() && !isException(tt) && tt != Type.NULL) a.error(t.value, "error CS0155: The type caught or thrown must be derived from System.Exception");
            }
        } else if (s instanceof Ast.Try t) {
            tryStmt(t, scope);
        } else if (s instanceof Ast.Switch sw) {
            switchStmt(sw, scope);
        } else if (s instanceof Ast.Using u) {
            var inner = new Scope(scope, fn);
            if (u.decl != null) {
                localVar(u.decl, inner);
                for (var d : u.decl.decls) checkDisposable(d.sym == null ? Type.UNKNOWN : d.sym.type, d);
            } else if (u.expr != null) {
                checkDisposable(a.exprs.attrib(u.expr, null, inner), u.expr);
            }
            embedded(u.body, inner);
        } else if (s instanceof Ast.Sync sy) {
            var lt = a.exprs.attrib(sy.lock, null, scope);
            if (a.isValueType(lt) && !lt.isUnknown()) a.error(sy.lock, "error CS0185: '" + CsAttr.show(lt) + "' is not a reference type as required by the lock statement");
            block(sy.body, new Scope(scope, fn));
        } else if (s instanceof Ast.CheckedStmt cs) {
            var saveChecked = a.exprs.checkedDepth;
            var saveUnchecked = a.exprs.uncheckedDepth;
            if (cs.checked) {
                a.exprs.checkedDepth++;
                a.exprs.uncheckedDepth = 0;
            } else {
                a.exprs.checkedDepth = 0;
                a.exprs.uncheckedDepth++;
            }
            try {
                block(cs.body, new Scope(scope, fn));
            } finally {
                a.exprs.checkedDepth = saveChecked;
                a.exprs.uncheckedDepth = saveUnchecked;
            }
        } else if (s instanceof Ast.YieldReturn yr) {
            if (!fn.isIterator) {
                a.error(yr, "error CS1621: The yield statement cannot be used inside an anonymous method or lambda expression");
            } else if (yr.value != null) {
                a.exprs.attribAs(yr.value, fn.yieldType, scope);
            }
        } else if (s instanceof Ast.Goto g) {
            if (g.caseValue != null) a.exprs.attrib(g.caseValue, null, scope);
            if (g.caseValue != null || g.isDefault) {
                var gotos = scope.fn.switchGotos;
                if (gotos.isEmpty()) {
                    a.errorAt(g.line, g.col, g.col + 4, "error CS0153: A goto case is only valid inside a switch statement");
                } else {
                    gotos.get(gotos.size() - 1).add(g);
                }
            }
        } else if (s instanceof Ast.Labeled l) {
            fn.labels.add(l.label);
            stmt(l.body, scope);
        } else if (!(s instanceof Ast.Empty)) {
            a.error(s, "error CS1525: Invalid expression term");
        }
    }

    private void embedded(Stmt s, Scope scope) {
        if (s instanceof Ast.Block b) block(b, scope);
        else stmt(s, scope);
    }

    private void loop(Stmt body, Scope scope) {
        scope.fn.loopDepth++;
        try {
            embedded(body, scope);
        } finally {
            scope.fn.loopDepth--;
        }
    }

    private boolean inCatch(Scope scope) {
        for (var s = scope; s != null; s = s.parent) {
            if (s.vars.containsKey("<catch>")) return true;
        }
        return false;
    }

    boolean isException(Type t) {
        var ex = a.libClass("System.Exception", 0);
        return ex != null && a.types.isSubtype(t, new ClassType(ex, List.of()));
    }

    private void checkDisposable(Type t, Ast.Node at) {
        if (t.isUnknown()) return;
        var d = a.libClass("System.IDisposable", 0);
        if (d == null) return;
        if (a.types.isSubtype(t, new ClassType(d, List.of()))) return;
        var mc = a.memberClass(t);
        if (mc != null && !mc.methodsNamed("Dispose").isEmpty()) return;
        a.error(at, "error CS1674: '" + CsAttr.show(t) + "': type used in a using statement must be implicitly convertible to 'System.IDisposable'");
    }

    void localVar(Ast.LocalVar lv, Scope scope) {
        var isVar = lv.typeNode instanceof Ast.NamedType nt && nt.names.size() == 1 && nt.names.get(0).equals("var") && a.resolveType(lv.typeNode, typeCtx(scope)).isUnknown();
        var declared = isVar ? Type.UNKNOWN : a.resolveType(lv.typeNode, typeCtx(scope));
        for (var d : lv.decls) {
            Type t = declared;
            if (isVar) {
                if (lv.decls.size() > 1) a.error(lv, "error CS0819: Implicitly-typed variables cannot have multiple declarators");
                if (d.init == null) {
                    a.error(d, "error CS0818: Implicitly-typed variables must be initialized");
                    t = Type.UNKNOWN;
                } else if (d.init instanceof Ast.ArrayInit) {
                    a.error(d, "error CS0820: Cannot initialize an implicitly-typed variable with an array initializer");
                    t = Type.UNKNOWN;
                } else {
                    t = a.exprs.attribNatural(d.init, scope);
                    if (t == Type.NULL) {
                        a.error(d, "error CS0815: Cannot assign <null> to an implicitly-typed variable");
                        t = Type.UNKNOWN;
                    } else if (t.isVoid()) {
                        a.error(d, "error CS0815: Cannot assign void to an implicitly-typed variable");
                        t = Type.UNKNOWN;
                    }
                }
                var local = declare(d.name, t, d, scope);
                d.sym = local;
                local.assignments = 1;
                if (lv.isConst) local.isFinal = true;
                continue;
            }
            var local = declare(d.name, t, d, scope);
            d.sym = local;
            if (d.init != null) {
                if (d.init instanceof Ast.ArrayInit ai) {
                    if (t instanceof Type.ArrayType) {
                        a.exprs.arrayInit(ai, t, scope);
                    } else if (!t.isUnknown()) {
                        a.error(ai, "error CS0622: Can only use array initializer expressions to assign to array types. Try using a new expression instead.");
                    }
                } else {
                    a.exprs.attribAs(d.init, t, scope);
                }
                local.assignments = 1;
            }
            if (lv.isConst) {
                local.isFinal = true;
                if (d.init == null) {
                    a.error(d, "error CS0145: A const field requires a value to be provided");
                } else if (d.init.constant == null && !d.init.type.isUnknown()) {
                    a.error(d.init, "error CS0133: The expression being assigned to '" + d.name + "' must be constant");
                } else {
                    local.constValue = d.init.constant;
                }
            }
        }
    }

    CsAttr.TypeCtx typeCtx(Scope scope) {
        var ctx = a.classCtx(scope.fn.cls);
        var vars = new ArrayList<Type.TypeVar>();
        for (Fn f = scope.fn; f != null; f = f.outer) {
            if (f.method != null) vars.addAll(0, f.method.typeParams);
        }
        return vars.isEmpty() ? ctx : ctx.withTypeVars(vars);
    }

    private void forEach(Ast.ForEach fe, Scope scope) {
        var fn = scope.fn;
        var it = a.exprs.attrib(fe.iterable, null, scope);
        var elem = a.elementType(it);
        if (elem == null) {
            if (!it.isUnknown()) {
                a.error(fe.iterable, "error CS1579: foreach statement cannot operate on variables of type '" + CsAttr.show(it)
                    + "' because '" + CsAttr.show(it) + "' does not contain a public instance or extension definition for 'GetEnumerator'");
            }
            elem = Type.UNKNOWN;
        }
        fe.elemType = elem;
        var rit = Type.resolve(it);
        fe.iterKind = rit instanceof Type.ArrayType at && at.rank == 1 ? 0 : a.isString(rit) ? 2 : 1;
        var body = new Scope(scope, fn);
        if (fe.deconstruct != null) {
            a.exprs.deconstructPattern(fe.deconstruct, elem, body, fe);
        } else {
            var declared = fe.typeNode == null ? elem : a.resolveType(fe.typeNode, typeCtx(scope));
            var isVar = fe.typeNode instanceof Ast.NamedType nt && nt.names.size() == 1 && nt.names.get(0).equals("var") && declared.isUnknown();
            if (isVar) declared = elem;
            if (!isVar && !declared.isUnknown() && !elem.isUnknown() && !a.exprs.explicitConv(elem, declared)) {
                a.error(fe, "error CS0030: Cannot convert type '" + CsAttr.show(elem) + "' to '" + CsAttr.show(declared) + "'");
            }
            var local = declare(fe.name, declared, fe, body);
            local.assignments = 1;
            local.inLoop = true;
            fe.sym = local;
        }
        loop(fe.body, body);
    }

    private void ret(Ast.Return r, Scope scope) {
        var fn = scope.fn;
        if (fn.isIterator) {
            a.error(r, "error CS1622: Cannot return a value from an iterator. Use the yield return statement to return a value, or yield break to end the iteration.");
            return;
        }
        if (fn.returnTypes != null) {
            if (r.value == null) {
                fn.returnsVoid = true;
            } else {
                fn.returnsValue = true;
                fn.returnTypes.add(a.exprs.attribNatural(r.value, scope));
            }
            return;
        }
        if (r.value == null) {
            if (!fn.ret.isVoid() && !fn.ret.isUnknown()) {
                a.error(r, "error CS0126: An object of a type convertible to '" + CsAttr.show(fn.ret) + "' is required");
            }
            fn.returnsVoid = true;
            return;
        }
        fn.returnsValue = true;
        if (fn.ret.isVoid()) {
            a.exprs.attrib(r.value, null, scope);
            if (fn == topLevelFn) {
                return;
            }
            if (fn.isLambda) {
                var m = fn.method;
                a.error(r, "error CS8030: Anonymous function converted to a void returning delegate cannot return a value");
            } else {
                var m = fn.method;
                a.error(r, "error CS0127: Since '" + (m == null ? "" : CsAttr.methodDisplay(m)) + "' returns void, a return keyword must not be followed by an object expression");
            }
            return;
        }
        a.exprs.attribAs(r.value, fn.ret, scope);
    }

    private void tryStmt(Ast.Try t, Scope scope) {
        var fn = scope.fn;
        block(t.body, new Scope(scope, fn));
        var caught = new ArrayList<Type>();
        for (var c : t.catches) {
            var cs = new Scope(scope, fn);
            cs.vars.put("<catch>", new LocalSym("<catch>", Type.UNKNOWN));
            Type ct;
            if (c.types.isEmpty()) {
                ct = a.libType("System.Exception");
            } else {
                ct = a.resolveType(c.types.get(0), typeCtx(scope));
                if (!ct.isUnknown() && !isException(ct)) a.error(c.types.get(0), "error CS0155: The type caught or thrown must be derived from System.Exception");
            }
            for (var prev : caught) {
                if (!ct.isUnknown() && a.types.isSubtype(ct, prev) && c.when == null) {
                    a.error(c.types.isEmpty() ? c : c.types.get(0), "error CS0160: A previous catch clause already catches all exceptions of this or of a super type ('" + CsAttr.show(prev) + "')");
                }
            }
            if (c.when == null) caught.add(ct);
            if (c.name != null) {
                var local = declare(c.name, ct, c, cs);
                local.assignments = 1;
                c.sym = local;
            }
            if (c.when != null) a.exprs.attribCond(c.when, cs);
            block(c.body, new Scope(cs, fn));
        }
        if (t.fin != null) block(t.fin, new Scope(scope, fn));
    }

    private void switchStmt(Ast.Switch sw, Scope scope) {
        var fn = scope.fn;
        var st = a.exprs.attrib(sw.selector, null, scope);
        var shared = new Scope(scope, fn);
        var seen = new HashMap<Object, Boolean>();
        var hasDefault = false;
        fn.switchDepth++;
        fn.switchGotos.add(new ArrayList<>());
        try {
            for (var i = 0; i < sw.cases.size(); i++) {
                var c = sw.cases.get(i);
                var caseScope = new Scope(shared, fn);
                if (c.isDefault) {
                    if (hasDefault) a.error(c, "error CS0152: The switch statement contains multiple cases with the label value 'default'");
                    hasDefault = true;
                }
                for (var label : c.labels) {
                    if (label instanceof Ast.Pattern pat) {
                        var bindings = new HashMap<String, LocalSym>();
                        a.exprs.pattern(pat, st, caseScope, bindings);
                        caseScope.vars.putAll(bindings);
                        if (pat instanceof Ast.ConstPat cp && cp.value.constant != null) {
                            var key = constKey(cp.value.constant);
                            if (seen.put(key, Boolean.TRUE) != null) {
                                var at = label.pline > 0 ? label.pline : label.line;
                                var col = label.pline > 0 ? label.pcol : label.col;
                                a.errorAt(at, col, col + 4, "error CS0152: The switch statement contains multiple cases with the label value '" + constDisplay(cp.value.constant) + "'");
                            }
                        }
                    }
                }
                if (c.guard != null) {
                    a.exprs.attribCond(c.guard, caseScope);
                    caseScope.vars.putAll(a.exprs.bindings(c.guard, true));
                }
                hoistFunctions(c.body, caseScope);
                stmtList(c.body, caseScope);
                if (!c.body.isEmpty() && canCompleteNormallyList(c.body)) {
                    var first = c.labels.isEmpty() ? (Ast.Node) c : c.labels.get(0);
                    var shown = c.isDefault && c.labels.isEmpty() ? "default:" : "case " + labelText(c.labels.get(0)) + ":";
                    a.errorAt(c.line, c.col, c.col + 4, "error CS0163: Control cannot fall through from one case label ('" + shown + "') to another");
                } else if (c.body.isEmpty() && i == sw.cases.size() - 1) {
                    a.errorAt(c.line, c.col, c.col + 4, "error CS8070: Control cannot fall out of switch from final case label ('" + (c.isDefault ? "default:" : "case " + labelText(c.labels.get(0)) + ":") + "')");
                }
            }
        } finally {
            fn.switchDepth--;
        }
        for (var g : fn.switchGotos.remove(fn.switchGotos.size() - 1)) {
            if (g.isDefault) {
                if (!hasDefault) a.errorAt(g.line, g.col, g.col + 4, "error CS0159: No such label 'default:' within the scope of the goto statement");
            } else if (g.caseValue != null && g.caseValue.constant != null && !seen.containsKey(constKey(g.caseValue.constant))) {
                a.errorAt(g.line, g.col, g.col + 4, "error CS0159: No such label 'case " + constDisplay(g.caseValue.constant) + ":' within the scope of the goto statement");
            }
        }
    }

    private static String labelText(Ast.Node label) {
        if (label instanceof Ast.ConstPat cp) {
            if (cp.value.constant != null) return constDisplay(cp.value.constant);
            if (cp.value instanceof Ast.Name n) return n.name;
            if (cp.value instanceof Ast.Select s) return selectText(s);
        }
        return "...";
    }

    private static String selectText(Ast.Select s) {
        if (s.target instanceof Ast.Name n) return n.name + "." + s.name;
        if (s.target instanceof Ast.Select t) return selectText(t) + "." + s.name;
        return s.name;
    }

    static String constDisplay(Object v) {
        if (v instanceof String s) return "\"" + s + "\"";
        if (v instanceof Character c) return "'" + c + "'";
        if (v instanceof Boolean b) return b ? "true" : "false";
        return String.valueOf(v);
    }

    static Object constKey(Object v) {
        if (v instanceof Integer i) return (long) i;
        if (v instanceof Character c) return (long) c;
        if (v instanceof Short s) return (long) s;
        if (v instanceof Byte b) return (long) b;
        return v;
    }

    void finish() {
        new CsFlow(a).run(functions);
    }

    static boolean canCompleteNormallyList(List<Stmt> stmts) {
        for (var s : stmts) {
            if (!canCompleteNormally(s)) return false;
        }
        return true;
    }

    static boolean canCompleteNormally(Stmt s) {
        if (s instanceof Ast.Block b) return canCompleteNormallyList(b.stmts);
        if (s instanceof Ast.Return || s instanceof Ast.Throw || s instanceof Ast.Break || s instanceof Ast.Continue || s instanceof Ast.Goto) return false;
        if (s instanceof Ast.YieldReturn yr) return yr.value != null;
        if (s instanceof Ast.ExprStmt es) return !(es.expr instanceof Ast.ThrowExpr);
        if (s instanceof Ast.If ifs) {
            if (isConstTrue(ifs.cond)) return canCompleteNormally(ifs.then);
            if (ifs.els == null) return true;
            return canCompleteNormally(ifs.then) || canCompleteNormally(ifs.els);
        }
        if (s instanceof Ast.While w) return !isConstTrue(w.cond) || containsBreak(w.body);
        if (s instanceof Ast.DoWhile dw) return (canCompleteNormally(dw.body) || containsContinue(dw.body)) && !isConstTrue(dw.cond) || containsBreak(dw.body);
        if (s instanceof Ast.For f) return f.cond != null && !isConstTrue(f.cond) || containsBreak(f.body);
        if (s instanceof Ast.Labeled l) return canCompleteNormally(l.body) || containsBreak(l.body);
        if (s instanceof Ast.Try t) {
            if (t.fin != null && !canCompleteNormally(t.fin)) return false;
            if (canCompleteNormally(t.body)) return true;
            for (var c : t.catches) {
                if (canCompleteNormally(c.body)) return true;
            }
            return false;
        }
        if (s instanceof Ast.Switch sw) {
            var hasDefault = false;
            for (var c : sw.cases) {
                if (c.isDefault) hasDefault = true;
                for (var l : c.labels) {
                    if (l instanceof Ast.DiscardPat || l instanceof Ast.VarPat) hasDefault = true;
                }
                for (var st : c.body) {
                    if (containsBreak(st)) return true;
                }
            }
            return !hasDefault;
        }
        if (s instanceof Ast.Using u) return canCompleteNormally(u.body);
        if (s instanceof Ast.Sync sy) return canCompleteNormally(sy.body);
        if (s instanceof Ast.CheckedStmt cs) return canCompleteNormally(cs.body);
        return true;
    }

    static boolean isConstTrue(@Nullable Expr e) {
        return e != null && Boolean.TRUE.equals(e.constant) || e instanceof Ast.Literal lit && Boolean.TRUE.equals(lit.value);
    }

    static boolean containsBreak(Stmt s) {
        var found = new boolean[1];
        new CsWalk() {
            int depth;

            @Override
            boolean stmt(Stmt st) {
                if (st instanceof Ast.Break && depth == 0) found[0] = true;
                if (st instanceof Ast.While || st instanceof Ast.DoWhile || st instanceof Ast.For || st instanceof Ast.ForEach || st instanceof Ast.Switch) {
                    depth++;
                    childrenOf(st);
                    depth--;
                    return false;
                }
                return !(st instanceof Ast.LocalFunc);
            }

            @Override
            boolean expr(Expr e) {
                return false;
            }
        }.visit(s);
        return found[0];
    }

    static boolean containsContinue(Stmt s) {
        var found = new boolean[1];
        new CsWalk() {
            int depth;

            @Override
            boolean stmt(Stmt st) {
                if (st instanceof Ast.Continue && depth == 0) found[0] = true;
                if (st instanceof Ast.While || st instanceof Ast.DoWhile || st instanceof Ast.For || st instanceof Ast.ForEach) {
                    depth++;
                    childrenOf(st);
                    depth--;
                    return false;
                }
                return !(st instanceof Ast.LocalFunc);
            }

            @Override
            boolean expr(Expr e) {
                return false;
            }
        }.visit(s);
        return found[0];
    }
}
