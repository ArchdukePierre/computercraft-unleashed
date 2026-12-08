// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Names;
import dan200.computercraft.core.lang.managed.Sym;
import dan200.computercraft.core.lang.managed.Sym.ClassSym;
import dan200.computercraft.core.lang.managed.Sym.LocalSym;
import dan200.computercraft.core.lang.managed.Sym.MethodSym;
import dan200.computercraft.core.lang.managed.Type;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class JavaStmts {
    private final JavaAttr a;
    final Map<ClassSym, Scope> declScopes = new IdentityHashMap<>();

    JavaStmts(JavaAttr a) {
        this.a = a;
    }

    static final class Scope {
        final @Nullable Scope parent;
        final Map<String, LocalSym> vars = new HashMap<>();
        final Map<String, ClassSym> classes = new HashMap<>();
        final Map<String, Type.TypeVar> typeVars = new HashMap<>();
        final Fn fn;

        Scope(@Nullable Scope parent, Fn fn) {
            this.parent = parent;
            this.fn = fn;
        }
    }

    static final class Fn {
        final @Nullable Fn outer;
        final ClassSym cls;
        final boolean isStatic;
        final @Nullable MethodSym method;
        final Ast.FuncInfo info;
        Type ret;
        final boolean isLambda;
        final List<Type> returnTypes = new ArrayList<>();
        boolean isCtor;
        boolean isInit;
        @Nullable List<Type> allowedThrows;
        final List<Handler> handlers = new ArrayList<>();
        final List<Target> targets = new ArrayList<>();
        boolean returnsValue;
        boolean returnsVoid;
        int lambdaCount;

        Fn(@Nullable Fn outer, ClassSym cls, boolean isStatic, @Nullable MethodSym method, Type ret, boolean isLambda) {
            this.outer = outer;
            this.cls = cls;
            this.isStatic = isStatic;
            this.method = method;
            this.ret = ret;
            this.isLambda = isLambda;
            this.info = new Ast.FuncInfo();
            ALL_INFOS.get().add(info);
            info.owner = cls;
            info.isStatic = isStatic;
            info.returnType = ret;
        }
    }

    static final ThreadLocal<List<Ast.FuncInfo>> ALL_INFOS = ThreadLocal.withInitial(ArrayList::new);

    static final class Handler {
        final List<Type> caught = new ArrayList<>();
        final List<Type> thrownInBody = new ArrayList<>();
        boolean catchesAll;
    }

    static final class Target {
        final @Nullable String label;
        final boolean isLoop;
        final boolean isSwitch;
        final Ast.Stmt stmt;
        boolean broken;
        boolean continued;

        Target(@Nullable String label, boolean isLoop, boolean isSwitch, Ast.Stmt stmt) {
            this.label = label;
            this.isLoop = isLoop;
            this.isSwitch = isSwitch;
            this.stmt = stmt;
        }
    }

    void attribClassBody(ClassSym c) {
        var cd = a.decls.get(c);
        if (cd == null) return;
        var declScope = declScopes.get(c);
        var staticFn = new Fn(null, c, true, null, Type.VOID, false);
        staticFn.isInit = true;
        staticFn.allowedThrows = List.of();
        staticFn.info.javaName = c.binaryName + ".<clinit>";
        c.staticInit = staticFn.info;
        var instFn = new Fn(null, c, false, null, Type.VOID, false);
        instFn.isInit = true;
        instFn.info.javaName = c.binaryName + ".<init>";
        c.instanceInit = instFn.info;
        instFn.allowedThrows = ctorCommonThrows(c);
        var staticScope = new Scope(declScope, staticFn);
        var instScope = new Scope(declScope, instFn);
        if (c.isEnum()) {
            for (var ec : cd.constants) {
                a.exprs.attribEnumConstant(c, ec, staticScope);
            }
        }
        for (var m : cd.members) {
            if (m instanceof Ast.FieldDecl fd) {
                for (var d : fd.decls) {
                    var f = d.field;
                    if (f == null || d.init == null) continue;
                    var isStatic = f.isStatic();
                    var scope = isStatic ? staticScope : instScope;
                    var expected = f.type;
                    a.exprs.attribInit(d.init, expected, scope, d.name);
                    if (f.has(Sym.FINAL)) {
                        f.constValue = JavaExprs.constantFor(d.init, f.type);
                        f.constResolved = true;
                    }
                }
            } else if (m instanceof Ast.InitBlock ib) {
                var scope = new Scope(ib.isStatic ? staticScope : instScope, ib.isStatic ? staticFn : instFn);
                ib.info = ib.isStatic ? staticFn.info : instFn.info;
                block(ib.body, scope);
            } else if (m instanceof Ast.MethodDecl md) {
                if (md.sym != null) attribMethod(c, md.sym, md, declScope);
            }
        }
        if (instFn.info.hasTry) c.instanceInit = instFn.info;
    }

    private @Nullable List<Type> ctorCommonThrows(ClassSym c) {
        List<Type> common = null;
        for (var ctor : c.ctors) {
            if (ctor.decl == null) return List.of();
            if (common == null) {
                common = new ArrayList<>(ctor.throwsList);
            } else {
                common.removeIf(t -> !ctor.throwsList.contains(t));
            }
        }
        return common == null ? List.of() : common;
    }

    void attribMethod(ClassSym c, MethodSym m, Ast.MethodDecl md, @Nullable Scope declScope) {
        var fn = new Fn(null, c, m.isStatic(), m, m.ret, false);
        fn.isCtor = m.isCtor;
        fn.allowedThrows = new ArrayList<>(m.throwsList);
        fn.info.javaName = c.binaryName + "." + (m.isCtor ? "<init>" : m.name);
        md.info = fn.info;
        var scope = new Scope(declScope, fn);
        for (var tv : m.typeParams) scope.typeVars.put(tv.name, tv);
        if (md.kind == Ast.M_COMPACT_CTOR) {
            for (var i = 0; i < m.params.size(); i++) {
                var local = new LocalSym(m.paramNames.get(i), m.params.get(i));
                local.isParam = true;
                local.lua = Names.lua(local.name);
                local.owner = fn.info;
                scope.vars.put(local.name, local);
                fn.info.locals.add(local);
            }
        } else {
            for (var i = 0; i < md.params.size(); i++) {
                var p = md.params.get(i);
                var local = new LocalSym(p.name, i < m.params.size() ? m.params.get(i) : Type.UNKNOWN);
                local.isParam = true;
                local.isFinal = p.mods.has(Sym.FINAL);
                local.lua = Names.lua(p.name);
                local.owner = fn.info;
                local.line = p.line;
                local.col = p.col;
                p.sym = local;
                scope.vars.put(p.name, local);
                fn.info.locals.add(local);
            }
        }
        var body = md.body;
        if (body == null) return;
        if (m.isCtor) {
            var first = body.stmts.isEmpty() ? null : body.stmts.get(0);
            var anyCall = first instanceof Ast.CtorCall;
            for (var i = 1; i < body.stmts.size(); i++) {
                if (body.stmts.get(i) instanceof Ast.CtorCall cc) {
                    a.error(cc, "call to " + (cc.isSuper ? "super" : "this") + " must be first statement in constructor");
                    anyCall = true;
                }
            }
            if (!anyCall && md.kind != Ast.M_COMPACT_CTOR) {
                implicitSuper(c, md, scope);
            }
        }
        block(body, new Scope(scope, fn));
        if (md.kind == Ast.M_COMPACT_CTOR) {
            fn.info.usesThis = true;
        }
        new JavaFlow(a).checkMethod(md, m, fn);
    }

    private void implicitSuper(ClassSym c, Ast.MethodDecl md, Scope scope) {
        if (c.isEnum() || c.superclass == null || !(c.superclass instanceof Type.ClassType sc)) return;
        if (sc.sym == a.objectSym || sc.sym == a.recordSym) return;
        var ok = false;
        for (var ctor : sc.sym.ctors) {
            if (ctor.params.isEmpty() || ctor.varargs && ctor.params.size() == 1) ok = true;
        }
        if (!ok && !sc.sym.ctors.isEmpty()) {
            var ctor = sc.sym.ctors.get(0);
            a.errorAt(md.body == null ? md.line : md.body.line, md.body == null ? md.col : md.body.col, (md.body == null ? md.col : md.body.col) + 1,
                "constructor " + sc.sym.name + " in class " + sc.sym.name + " cannot be applied to given types;\n  required: " + required(ctor) + "\n  found:    no arguments\n  reason: actual and formal argument lists differ in length");
        }
    }

    static String required(MethodSym m) {
        if (m.params.isEmpty()) return "no arguments";
        var s = JavaAttr.showArgs(m.params);
        if (m.varargs && s.endsWith("[]")) s = s.substring(0, s.length() - 2) + "...";
        return s;
    }

    void block(Ast.Block b, Scope scope) {
        stmtList(b.stmts, scope);
    }

    void stmtList(List<Ast.Stmt> list, Scope scope) {
        for (var s : list) {
            stmt(s, scope);
            if (s instanceof Ast.If ifs && ifs.els == null && !JavaFlow.canCompleteNormally(ifs.then)) {
                for (var e : a.exprs.bindings(ifs.cond, false).entrySet()) scope.vars.put(e.getKey(), e.getValue());
            } else if (s instanceof Ast.While w && !JavaExprs.isConstTrue(w.cond) && !hasBreak(w)) {
                for (var e : a.exprs.bindings(w.cond, false).entrySet()) scope.vars.put(e.getKey(), e.getValue());
            }
        }
    }

    private boolean hasBreak(Ast.While w) {
        return JavaFlow.containsBreakTo(w.body, w, null);
    }

    void stmt(Ast.Stmt s, Scope scope) {
        var fn = scope.fn;
        if (s instanceof Ast.Block b) {
            block(b, new Scope(scope, fn));
        } else if (s instanceof Ast.LocalVar lv) {
            localVar(lv, scope);
        } else if (s instanceof Ast.LocalClass lc) {
            localClass(lc.decl, scope);
        } else if (s instanceof Ast.ExprStmt es) {
            a.exprs.attribStatementExpr(es.expr, scope);
        } else if (s instanceof Ast.If ifs) {
            a.exprs.attribCond(ifs.cond, scope);
            var thenScope = new Scope(scope, fn);
            thenScope.vars.putAll(a.exprs.bindings(ifs.cond, true));
            stmt(ifs.then, thenScope);
            if (ifs.els != null) {
                var elseScope = new Scope(scope, fn);
                elseScope.vars.putAll(a.exprs.bindings(ifs.cond, false));
                stmt(ifs.els, elseScope);
            }
        } else if (s instanceof Ast.While w) {
            a.exprs.attribCond(w.cond, scope);
            var body = new Scope(scope, fn);
            body.vars.putAll(a.exprs.bindings(w.cond, true));
            loop(s, w.body, body, null);
        } else if (s instanceof Ast.DoWhile dw) {
            loop(s, dw.body, new Scope(scope, fn), null);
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
            var bodyScope = new Scope(inner, fn);
            if (f.cond != null) bodyScope.vars.putAll(a.exprs.bindings(f.cond, true));
            loop(s, f.body, bodyScope, null);
            for (var u : f.update) a.exprs.attribStatementExpr(u, bodyScope);
        } else if (s instanceof Ast.ForEach fe) {
            forEach(fe, scope);
        } else if (s instanceof Ast.Labeled l) {
            labeled(l, scope);
        } else if (s instanceof Ast.Return r) {
            ret(r, scope);
        } else if (s instanceof Ast.Break b) {
            breakStmt(b, fn);
        } else if (s instanceof Ast.Continue c) {
            continueStmt(c, fn);
        } else if (s instanceof Ast.Throw t) {
            throwStmt(t, scope);
        } else if (s instanceof Ast.Try t) {
            tryStmt(t, scope);
        } else if (s instanceof Ast.Switch sw) {
            switchStmt(sw, scope);
        } else if (s instanceof Ast.Yield y) {
            a.exprs.attribYield(y, scope);
        } else if (s instanceof Ast.Sync sy) {
            var t = a.exprs.attrib(sy.lock, null, scope);
            if (t.isPrim()) a.error(sy.lock, "unexpected type\n  required: reference\n  found:    " + JavaAttr.show(t));
            block(sy.body, new Scope(scope, fn));
        } else if (s instanceof Ast.Assert as) {
            a.exprs.attribCond(as.cond, scope);
            if (as.message != null) {
                var t = a.exprs.attrib(as.message, null, scope);
                if (t.isVoid()) a.error(as.message, "'void' type not allowed here");
            }
        } else if (s instanceof Ast.CtorCall cc) {
            if (!fn.isCtor) {
                a.error(cc, "call to " + (cc.isSuper ? "super" : "this") + " must be first statement in constructor");
                return;
            }
            a.exprs.attribCtorCall(cc, scope);
        } else if (s instanceof Ast.Empty) {
            return;
        } else {
            a.error(s, "this statement is not supported");
        }
    }

    private void loop(Ast.Stmt loopStmt, Ast.Stmt body, Scope scope, @Nullable String label) {
        var fn = scope.fn;
        var target = new Target(label, true, false, loopStmt);
        fn.targets.add(target);
        stmt(body, scope);
        fn.targets.remove(fn.targets.size() - 1);
    }

    private void labeled(Ast.Labeled l, Scope scope) {
        var fn = scope.fn;
        for (var t : fn.targets) {
            if (l.label.equals(t.label)) a.error(l, "label " + l.label + " already in use");
        }
        var body = l.body;
        if (body instanceof Ast.While || body instanceof Ast.DoWhile || body instanceof Ast.For || body instanceof Ast.ForEach) {
            var target = new Target(l.label, true, false, body);
            fn.targets.add(target);
            loopBody(body, scope);
            fn.targets.remove(fn.targets.size() - 1);
            return;
        }
        var target = new Target(l.label, false, false, body);
        fn.targets.add(target);
        stmt(body, scope);
        fn.targets.remove(fn.targets.size() - 1);
    }

    private void loopBody(Ast.Stmt s, Scope scope) {
        var fn = scope.fn;
        if (s instanceof Ast.While w) {
            a.exprs.attribCond(w.cond, scope);
            var body = new Scope(scope, fn);
            body.vars.putAll(a.exprs.bindings(w.cond, true));
            stmt(w.body, body);
        } else if (s instanceof Ast.DoWhile dw) {
            stmt(dw.body, new Scope(scope, fn));
            a.exprs.attribCond(dw.cond, scope);
        } else if (s instanceof Ast.For f) {
            var inner = new Scope(scope, fn);
            for (var i : f.init) stmt(i, inner);
            if (f.cond != null) a.exprs.attribCond(f.cond, inner);
            var bodyScope = new Scope(inner, fn);
            if (f.cond != null) bodyScope.vars.putAll(a.exprs.bindings(f.cond, true));
            stmt(f.body, bodyScope);
            for (var u : f.update) a.exprs.attribStatementExpr(u, bodyScope);
        } else if (s instanceof Ast.ForEach fe) {
            forEachInner(fe, scope);
        }
    }

    private void breakStmt(Ast.Break b, Fn fn) {
        if (b.label != null) {
            for (var i = fn.targets.size() - 1; i >= 0; i--) {
                var t = fn.targets.get(i);
                if (b.label.equals(t.label)) {
                    t.broken = true;
                    return;
                }
            }
            a.error(b, "undefined label: " + b.label);
            return;
        }
        for (var i = fn.targets.size() - 1; i >= 0; i--) {
            var t = fn.targets.get(i);
            if (t.isLoop || t.isSwitch) {
                t.broken = true;
                return;
            }
        }
        a.error(b, "break outside switch or loop");
    }

    private void continueStmt(Ast.Continue c, Fn fn) {
        for (var i = fn.targets.size() - 1; i >= 0; i--) {
            var t = fn.targets.get(i);
            if (c.label != null ? c.label.equals(t.label) : t.isLoop) {
                if (!t.isLoop) {
                    a.error(c, "not a loop label: " + c.label);
                    return;
                }
                t.continued = true;
                return;
            }
        }
        a.error(c, c.label != null ? "undefined label: " + c.label : "continue outside of loop");
    }

    LocalSym declareLocal(String name, Type type, Ast.Node at, Scope scope) {
        var fn = scope.fn;
        for (var s = scope; s != null; s = s.parent) {
            var existing = s.vars.get(name);
            if (existing != null) {
                a.errorAt(at.line, at.col, at.col + name.length(), "variable " + name + " is already defined in " + where(fn));
                break;
            }
            if (s.parent != null && s.parent.fn != s.fn && !s.fn.isLambda) break;
            if (s.parent != null && s.parent.fn != s.fn && s.fn.isLambda) continue;
        }
        var local = new LocalSym(name, type);
        local.lua = Names.lua(name);
        local.owner = fn.info;
        for (var t : fn.targets) {
            if (t.isLoop) local.inLoop = true;
        }
        local.line = at.line;
        local.col = at.col;
        scope.vars.put(name, local);
        fn.info.locals.add(local);
        return local;
    }

    static String where(Fn fn) {
        var f = fn;
        while (f.isLambda && f.outer != null) f = f.outer;
        var m = f.method;
        if (m == null) return f.isInit ? "class " + f.cls.name : "class " + f.cls.name;
        if (m.isCtor) return "constructor " + JavaAttr.showSig(m);
        return "method " + JavaAttr.showSig(m);
    }

    private void localVar(Ast.LocalVar lv, Scope scope) {
        var isVar = lv.typeNode instanceof Ast.VarTypeNode;
        Type base = Type.UNKNOWN;
        if (!isVar) {
            base = a.resolveType(lv.typeNode, typeCtx(scope));
            if (base.isVoid()) {
                a.error(lv.typeNode, "'void' type not allowed here");
                base = Type.UNKNOWN;
            }
        } else if (lv.decls.size() > 1) {
            a.error(lv, "'var' is not allowed in a compound declaration");
        }
        for (var d : lv.decls) {
            var t = base;
            for (var i = 0; i < d.dims; i++) t = new Type.ArrayType(t);
            if (isVar) {
                if (d.dims > 0) a.error(d, "'var' is not allowed as an element type of an array");
                if (d.init == null) {
                    a.errorAt(d.line, d.col, d.col + d.name.length(), "cannot infer type for local variable " + d.name + "\n  (cannot use 'var' on variable without initializer)");
                    t = Type.UNKNOWN;
                } else if (d.init instanceof Ast.Lambda) {
                    a.errorAt(d.line, d.col, d.col + d.name.length(), "cannot infer type for local variable " + d.name + "\n  (lambda expression needs an explicit target-type)");
                    t = Type.UNKNOWN;
                } else if (d.init instanceof Ast.MethodRef) {
                    a.errorAt(d.line, d.col, d.col + d.name.length(), "cannot infer type for local variable " + d.name + "\n  (method reference needs an explicit target-type)");
                    t = Type.UNKNOWN;
                } else if (d.init instanceof Ast.ArrayInit) {
                    a.errorAt(d.line, d.col, d.col + d.name.length(), "cannot infer type for local variable " + d.name + "\n  (array initializer needs an explicit target-type)");
                    t = Type.UNKNOWN;
                } else {
                    t = a.exprs.attribInitVar(d.init, scope);
                    if (t == Type.NULL) {
                        a.errorAt(d.line, d.col, d.col + d.name.length(), "cannot infer type for local variable " + d.name + "\n  (variable initializer is 'null')");
                        t = Type.UNKNOWN;
                    } else if (t.isVoid()) {
                        a.errorAt(d.line, d.col, d.col + d.name.length(), "cannot infer type for local variable " + d.name + "\n  (variable initializer is 'void')");
                        t = Type.UNKNOWN;
                    }
                    t = a.exprs.upward(t);
                }
                var local = declareLocal(d.name, t, d, scope);
                local.isFinal = lv.mods.has(Sym.FINAL);
                d.sym = local;
                if (d.init != null) {
                    local.freshness |= a.exprs.freshness(d.init);
                    noteAssigned(local);
                }
                continue;
            }
            var local = declareLocal(d.name, t, d, scope);
            local.isFinal = lv.mods.has(Sym.FINAL);
            d.sym = local;
            if (d.init != null) {
                a.exprs.attribInit(d.init, t, scope, d.name);
                local.freshness |= a.exprs.freshness(d.init);
                if (local.isFinal) local.constValue = JavaExprs.constantFor(d.init, t);
                noteAssigned(local);
            }
        }
    }

    private void noteAssigned(LocalSym local) {
        local.assignments++;
    }

    JavaAttr.TypeCtx typeCtx(Scope scope) {
        var vars = new HashMap<String, Type.TypeVar>();
        for (var s = scope; s != null; s = s.parent) {
            for (var e : s.typeVars.entrySet()) vars.putIfAbsent(e.getKey(), e.getValue());
        }
        return new JavaAttr.TypeCtx(scope.fn.cls, vars, scope);
    }

    void localClass(Ast.ClassDecl cd, Scope scope) {
        var fn = scope.fn;
        if (scope.classes.containsKey(cd.name)) {
            a.error(cd, "duplicate class: " + cd.name);
        }
        var sym = a.enterClass(cd, fn.cls, fn.info);
        if (cd.kind != Ast.K_CLASS) sym.flags |= Sym.STATIC;
        sym.hasOuterThis = cd.kind == Ast.K_CLASS && !fn.isStatic;
        scope.classes.put(cd.name, sym);
        declScopes.put(sym, scope);
        for (var c : collect(sym)) declScopes.putIfAbsent(c, scope);
        finishLocalClass(sym);
    }

    private List<ClassSym> collect(ClassSym c) {
        var out = new ArrayList<ClassSym>();
        out.add(c);
        for (var n : c.nested.values()) out.addAll(collect(n));
        return out;
    }

    void finishLocalClass(ClassSym sym) {
        var all = collect(sym);
        for (var c : all) a.header(c);
        for (var c : all) a.members(c);
        for (var c : all) a.checkClass(c);
        a.name(all);
        for (var c : all) attribClassBody(c);
    }

    private void forEach(Ast.ForEach fe, Scope scope) {
        var fn = scope.fn;
        var target = new Target(null, true, false, fe);
        fn.targets.add(target);
        forEachInner(fe, scope);
        fn.targets.remove(fn.targets.size() - 1);
    }

    private void forEachInner(Ast.ForEach fe, Scope scope) {
        var fn = scope.fn;
        var it = a.types.upperBound(Type.resolve(a.exprs.attrib(fe.iterable, null, scope)));
        Type elem = Type.UNKNOWN;
        if (it instanceof Type.ArrayType at) {
            elem = at.elem;
            fe.iterKind = 0;
        } else if (!it.isUnknown()) {
            var sup = a.types.asSuper(it, a.iterableSym);
            if (sup == null) {
                a.error(fe.iterable, "for-each not applicable to expression type\n  required: array or java.lang.Iterable\n  found:    " + JavaAttr.show(it));
            } else {
                elem = sup.args.isEmpty() ? a.types.objectType() : a.types.upperBound(sup.args.get(0));
                fe.iterKind = 1;
            }
        }
        fe.elemType = elem;
        Type declared;
        if (fe.typeNode == null || fe.typeNode instanceof Ast.VarTypeNode) {
            declared = elem;
        } else {
            declared = a.resolveType(fe.typeNode, typeCtx(scope));
            if (!elem.isUnknown() && !declared.isUnknown() && !a.exprs.assignable(elem, declared, null)) {
                a.error(fe.iterable, "incompatible types: " + a.exprs.incompatible(elem, declared));
            }
        }
        var body = new Scope(scope, fn);
        var local = declareLocal(fe.name, declared, fe, body);
        local.inLoop = true;
        local.isFinal = fe.mods.has(Sym.FINAL);
        local.assignments = 1;
        fe.sym = local;
        stmt(fe.body, body);
    }

    private void ret(Ast.Return r, Scope scope) {
        var fn = scope.fn;
        if (fn.isInit) {
            a.error(r, "return outside method");
            return;
        }
        if (fn.isLambda) {
            if (r.value == null) {
                fn.returnsVoid = true;
                if (!fn.ret.isUnknown() && !fn.ret.isVoid()) {
                    a.error(r, "incompatible types: bad return type in lambda expression\n    missing return value");
                }
                return;
            }
            fn.returnsValue = true;
            if (fn.ret.isVoid()) {
                a.exprs.attrib(r.value, null, scope);
                a.error(r.value, "incompatible types: bad return type in lambda expression\n    unexpected return value");
                return;
            }
            var t = a.exprs.attribInLambdaReturn(r.value, fn.ret, scope);
            fn.returnTypes.add(t);
            return;
        }
        if (r.value == null) {
            if (!fn.ret.isVoid() && !fn.ret.isUnknown()) a.error(r, "incompatible types: missing return value");
            return;
        }
        if (fn.ret.isVoid()) {
            a.exprs.attrib(r.value, null, scope);
            a.error(r.value, "incompatible types: unexpected return value");
            return;
        }
        a.exprs.attribInit(r.value, fn.ret, scope, null);
    }

    private void throwStmt(Ast.Throw t, Scope scope) {
        if (t.value == null) return;
        var type = a.exprs.attrib(t.value, null, scope);
        if (type.isUnknown()) return;
        if (!a.types.isSubtype(type, new Type.ClassType(a.throwableSym, List.of()))) {
            a.error(t.value, "incompatible types: " + JavaAttr.show(type) + " cannot be converted to Throwable");
            return;
        }
        if (t.value instanceof Ast.Name n && n.sym instanceof LocalSym ls && ls.refKind == -1) {
            var precise = preciseRethrow.get(ls);
            if (precise != null) {
                for (var p : precise) thrown(p, t, scope.fn);
                return;
            }
        }
        thrown(type, t, scope.fn);
    }

    final Map<LocalSym, List<Type>> preciseRethrow = new IdentityHashMap<>();

    boolean isChecked(Type t) {
        t = Type.resolve(t);
        if (!(t instanceof Type.ClassType ct)) return false;
        var rt = new Type.ClassType(a.runtimeExSym, List.of());
        var er = new Type.ClassType(a.errorSym, List.of());
        return a.types.isSubtype(ct, new Type.ClassType(a.throwableSym, List.of())) && !a.types.isSubtype(ct, rt) && !a.types.isSubtype(ct, er);
    }

    void thrown(Type t, Ast.Node at, Fn fn) {
        if (!isChecked(t)) {
            for (var i = fn.handlers.size() - 1; i >= 0; i--) fn.handlers.get(i).thrownInBody.add(t);
            return;
        }
        for (var i = fn.handlers.size() - 1; i >= 0; i--) {
            var h = fn.handlers.get(i);
            h.thrownInBody.add(t);
            if (h.catchesAll) return;
            for (var c : h.caught) {
                if (a.types.isSubtype(t, c)) return;
            }
        }
        var allowed = fn.allowedThrows;
        if (allowed == null) return;
        for (var c : allowed) {
            if (a.types.isSubtype(t, c)) return;
        }
        if (fn.isLambda) {
            a.error(at, "unreported exception " + JavaAttr.show(t) + "; must be caught or declared to be thrown");
            return;
        }
        if (fn.isInit && !fn.isStatic && fn.method == null) {
            a.error(at, "unreported exception " + JavaAttr.show(t) + "; must be caught or declared to be thrown");
            return;
        }
        a.error(at, "unreported exception " + JavaAttr.show(t) + "; must be caught or declared to be thrown");
    }

    private void tryStmt(Ast.Try t, Scope scope) {
        var fn = scope.fn;
        fn.info.hasTry = true;
        var handler = new Handler();
        for (var c : t.catches) {
            for (var tn : c.types) {
                var ct = a.resolveType(tn, typeCtx(scope));
                if (!ct.isUnknown()) handler.caught.add(ct);
            }
        }
        if (t.fin != null && !JavaFlow.canCompleteNormally(t.fin)) handler.catchesAll = true;
        fn.handlers.add(handler);
        var resScope = new Scope(scope, fn);
        var autoCloseable = a.lib.cls("java.lang.AutoCloseable");
        for (var r : t.resources) {
            if (r instanceof Ast.LocalVar lv) {
                localVar(lv, resScope);
                for (var d : lv.decls) {
                    if (d.sym != null) {
                        d.sym.isFinal = true;
                        checkResource(d.sym.type, d, autoCloseable, fn);
                    }
                }
            } else if (r instanceof Ast.ExprStmt es) {
                var rt = a.exprs.attrib(es.expr, null, resScope);
                checkResource(rt, es, autoCloseable, fn);
            }
        }
        block(t.body, new Scope(resScope, fn));
        fn.handlers.remove(fn.handlers.size() - 1);
        var seen = new ArrayList<Type>();
        for (var c : t.catches) {
            var cs = new Scope(scope, fn);
            var alts = new ArrayList<Type>();
            for (var tn : c.types) {
                var ct = tn.resolved;
                if (ct.isUnknown()) continue;
                if (!a.types.isSubtype(ct, new Type.ClassType(a.throwableSym, List.of()))) {
                    a.error(tn, "incompatible types: " + JavaAttr.show(ct) + " cannot be converted to Throwable");
                    continue;
                }
                for (var prev : seen) {
                    if (a.types.isSubtype(ct, prev)) {
                        a.error(c.types.size() > 1 ? tn : c, "exception " + JavaAttr.show(ct) + " has already been caught");
                    }
                }
                for (var other : alts) {
                    if (a.types.isSubtype(ct, other) || a.types.isSubtype(other, ct)) {
                        a.error(tn, "Alternatives in a multi-catch statement cannot be related by subclassing\n  Alternative " + JavaAttr.show(a.types.isSubtype(ct, other) ? ct : other) + " is a subclass of alternative " + JavaAttr.show(a.types.isSubtype(ct, other) ? other : ct));
                    }
                }
                if (isChecked(ct) && !isBroadException(ct)) {
                    var possible = false;
                    for (var th : handler.thrownInBody) {
                        if (a.types.isSubtype(th, ct) || a.types.isSubtype(ct, th)) possible = true;
                    }
                    if (!possible) a.error(c.types.size() > 1 ? tn : c, "exception " + JavaAttr.show(ct) + " is never thrown in body of corresponding try statement");
                }
                alts.add(ct);
            }
            seen.addAll(alts);
            Type paramType = alts.size() == 1 ? alts.get(0) : alts.isEmpty() ? Type.UNKNOWN : lubAll(alts);
            var name = c.name == null ? "_" : c.name;
            var local = declareLocal(name, paramType, c, cs);
            local.assignments = 1;
            local.isFinal = c.types.size() > 1;
            local.refKind = -1;
            c.sym = local;
            var precise = new ArrayList<Type>();
            for (var th : handler.thrownInBody) {
                if (!isChecked(th)) continue;
                for (var alt : alts) {
                    if (a.types.isSubtype(th, alt)) {
                        precise.add(th);
                    } else if (a.types.isSubtype(alt, th)) {
                        precise.add(alt);
                    }
                }
            }
            preciseRethrow.put(local, precise);
            block(c.body, cs);
            if (local.assignments > 1) preciseRethrow.remove(local);
        }
        for (var th : handler.thrownInBody) {
            var caught = false;
            for (var c : handler.caught) {
                if (a.types.isSubtype(th, c)) caught = true;
            }
            if (!caught && !handler.catchesAll) {
                if (isChecked(th)) {
                    for (var i = fn.handlers.size() - 1; i >= 0; i--) fn.handlers.get(i).thrownInBody.add(th);
                }
            }
        }
        if (t.fin != null) block(t.fin, new Scope(scope, fn));
    }

    private boolean isBroadException(Type t) {
        return t instanceof Type.ClassType ct && (ct.sym == a.exceptionSym || ct.sym == a.throwableSym);
    }

    private Type lubAll(List<Type> list) {
        var t = list.get(0);
        for (var i = 1; i < list.size(); i++) t = a.types.lub(t, list.get(i));
        return t;
    }

    private void checkResource(Type t, Ast.Node at, ClassSym autoCloseable, Fn fn) {
        t = Type.resolve(t);
        if (t.isUnknown()) return;
        if (!a.types.isSubtype(t, new Type.ClassType(autoCloseable, List.of()))) {
            a.error(at, "incompatible types: try-with-resources not applicable to variable type\n    (" + JavaAttr.show(t) + " cannot be converted to AutoCloseable)");
            return;
        }
        for (var m : a.exprs.findMethods(t, "close")) {
            if (m.m.params.isEmpty()) {
                for (var th : m.m.throwsList) thrown(th, at, fn);
                break;
            }
        }
    }

    private void switchStmt(Ast.Switch sw, Scope scope) {
        var fn = scope.fn;
        var target = new Target(null, false, true, sw);
        fn.targets.add(target);
        a.exprs.attribSwitch(sw.selector, sw.cases, false, null, scope, sw);
        fn.targets.remove(fn.targets.size() - 1);
    }

    void caseBody(Ast.Case c, Scope caseScope) {
        if (c.isArrow) {
            var arrow = c.arrow;
            if (arrow instanceof Ast.Block b) {
                block(b, new Scope(caseScope, caseScope.fn));
            } else if (arrow instanceof Ast.Stmt st) {
                stmt(st, caseScope);
            }
        } else {
            stmtList(c.body, caseScope);
        }
    }
}
