// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.java.JavaStmts.Fn;
import dan200.computercraft.core.lang.java.JavaStmts.Scope;
import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Ast.Expr;
import dan200.computercraft.core.lang.managed.Names;
import dan200.computercraft.core.lang.managed.Sym;
import dan200.computercraft.core.lang.managed.Sym.ClassSym;
import dan200.computercraft.core.lang.managed.Sym.FieldSym;
import dan200.computercraft.core.lang.managed.Sym.LocalSym;
import dan200.computercraft.core.lang.managed.Sym.MethodSym;
import dan200.computercraft.core.lang.managed.Token;
import dan200.computercraft.core.lang.managed.Type;
import dan200.computercraft.core.lang.managed.Type.ClassType;
import dan200.computercraft.core.lang.managed.Type.InferVar;
import dan200.computercraft.core.lang.managed.Type.TypeVar;
import dan200.computercraft.core.lang.managed.Types;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class JavaExprs {
    private final JavaAttr a;
    private final Types types;
    private Session session = new Session(null);
    private final Map<Expr, Map<String, LocalSym>> trueBindings = new IdentityHashMap<>();
    private final Map<Expr, Map<String, LocalSym>> falseBindings = new IdentityHashMap<>();

    private final ClassSym boxInteger;
    private final ClassSym boxLong;
    private final ClassSym boxDouble;
    private final ClassSym boxFloat;
    private final ClassSym boxShort;
    private final ClassSym boxByte;
    private final ClassSym boxChar;
    private final ClassSym boxBoolean;

    JavaExprs(JavaAttr a) {
        this.a = a;
        this.types = a.types;
        boxInteger = a.lib.cls("java.lang.Integer");
        boxLong = a.lib.cls("java.lang.Long");
        boxDouble = a.lib.cls("java.lang.Double");
        boxFloat = a.lib.cls("java.lang.Float");
        boxShort = a.lib.cls("java.lang.Short");
        boxByte = a.lib.cls("java.lang.Byte");
        boxChar = a.lib.cls("java.lang.Character");
        boxBoolean = a.lib.cls("java.lang.Boolean");
    }

    static final class Session {
        final @Nullable Session parent;
        final List<InferVar> vars = new ArrayList<>();
        final List<Pending> pending = new ArrayList<>();

        Session(@Nullable Session parent) {
            this.parent = parent;
        }
    }

    static final class Pending {
        final Expr fn;
        final Type target;
        final Scope scope;
        boolean done;

        Pending(Expr fn, Type target, Scope scope) {
            this.fn = fn;
            this.target = target;
            this.scope = scope;
        }
    }

    private Session push() {
        var old = session;
        session = new Session(old);
        return old;
    }

    private void pop(Session old) {
        solveAll(session, true);
        session = old;
    }

    Type attrib(Expr e, @Nullable Type expected, Scope scope) {
        var t = attrib0(e, expected, scope);
        e.type = t;
        return Type.resolve(t);
    }

    void attribInit(Expr e, Type expected, Scope scope, @Nullable String varName) {
        attribInit(e, expected, scope, varName, null);
    }

    void attribInit(Expr e, Type expected, Scope scope, @Nullable String varName, @Nullable String context) {
        var old = push();
        try {
            if (e instanceof Ast.ArrayInit init) {
                if (expected instanceof Type.ArrayType at) {
                    arrayInit(init, at, scope);
                } else if (!expected.isUnknown()) {
                    a.error(e, "illegal initializer for " + JavaAttr.show(expected));
                }
                return;
            }
            var t = attrib(e, expected, scope);
            solveAll(session, true);
            t = Type.resolve(e.type);
            checkAssign(e, t, expected, context);
        } finally {
            pop(old);
        }
    }

    Type attribInitVar(Expr e, Scope scope) {
        var old = push();
        try {
            attrib(e, null, scope);
            solveAll(session, true);
            return deep(e.type);
        } finally {
            pop(old);
        }
    }

    Type attribInLambdaReturn(Expr e, Type expected, Scope scope) {
        if (expected.isUnknown() || containsOpen(expected)) {
            var old = push();
            try {
                var t = attrib(e, null, scope);
                solveAll(session, true);
                return deep(t);
            } finally {
                pop(old);
            }
        }
        attribInit(e, expected, scope, null, "bad return type in lambda expression");
        return deep(e.type);
    }

    void attribStatementExpr(Expr e, Scope scope) {
        var old = push();
        try {
            attrib(e, null, scope);
        } finally {
            pop(old);
        }
    }

    void attribCond(Expr e, Scope scope) {
        var old = push();
        try {
            var t = attrib(e, Type.BOOLEAN, scope);
            solveAll(session, true);
            t = Type.resolve(e.type);
            if (!t.isUnknown() && !t.isPrim(Type.T_BOOLEAN) && !t.isClass(boxBoolean)) {
                a.error(e, "incompatible types: " + JavaAttr.show(t) + " cannot be converted to boolean");
            } else if (t.isClass(boxBoolean)) {
                e.target = Type.BOOLEAN;
            }
        } finally {
            pop(old);
        }
    }

    Map<String, LocalSym> bindings(Expr cond, boolean whenTrue) {
        var m = (whenTrue ? trueBindings : falseBindings).get(cond);
        return m == null ? Map.of() : m;
    }

    private void bind(Expr e, boolean whenTrue, Map<String, LocalSym> vars) {
        if (vars.isEmpty()) return;
        (whenTrue ? trueBindings : falseBindings).computeIfAbsent(e, k -> new LinkedHashMap<>()).putAll(vars);
    }

    private Type attrib0(Expr e, @Nullable Type expected, Scope scope) {
        if (e instanceof Ast.Literal lit) return literal(lit);
        if (e instanceof Ast.Name n) return name(n, scope, expected);
        if (e instanceof Ast.Select s) return select(s, scope);
        if (e instanceof Ast.Call c) return call(c, expected, scope, false);
        if (e instanceof Ast.Binary b) return binary(b, scope);
        if (e instanceof Ast.Unary u) return unary(u, scope);
        if (e instanceof Ast.Assign as) return assign(as, scope);
        if (e instanceof Ast.IncDec id) return incDec(id, scope);
        if (e instanceof Ast.Cond c) return cond(c, expected, scope);
        if (e instanceof Ast.New n) return newObj(n, expected, scope, false);
        if (e instanceof Ast.NewArray na) return newArray(na, scope);
        if (e instanceof Ast.Index ix) return index(ix, scope);
        if (e instanceof Ast.Cast c) return cast(c, scope);
        if (e instanceof Ast.IsPattern ip) return instanceOf(ip, scope);
        if (e instanceof Ast.Lambda lam) return lambdaStandalone(lam, expected, scope);
        if (e instanceof Ast.MethodRef mr) return methodRefStandalone(mr, expected, scope);
        if (e instanceof Ast.This t) return thisExpr(t, scope);
        if (e instanceof Ast.ClassLit cl) return classLit(cl, scope);
        if (e instanceof Ast.SwitchExpr sw) return switchExpr(sw, expected, scope);
        if (e instanceof Ast.ArrayInit) {
            a.error(e, "illegal start of expression");
            return Type.UNKNOWN;
        }
        if (e instanceof Ast.Super) {
            a.error(e, "'.' expected");
            return Type.UNKNOWN;
        }
        a.error(e, "this expression is not supported");
        return Type.UNKNOWN;
    }

    private Type literal(Ast.Literal lit) {
        switch (lit.kind) {
            case Token.INT -> {
                var v = lit.value instanceof Long l ? l : 0L;
                lit.constant = (int) (long) v;
                return Type.INT;
            }
            case Token.LONG -> {
                lit.constant = lit.value instanceof Long l ? l : 0L;
                return Type.LONG;
            }
            case Token.FLOAT -> {
                lit.constant = (float) (lit.value instanceof Double d ? d : 0.0);
                return Type.FLOAT;
            }
            case Token.DOUBLE -> {
                lit.constant = lit.value instanceof Double d ? d : 0.0;
                return Type.DOUBLE;
            }
            case Token.CHAR -> {
                var v = lit.value instanceof Long l ? l : 0L;
                lit.constant = (char) (long) v;
                return Type.CHAR;
            }
            case Token.STRING -> {
                lit.constant = lit.value instanceof String s ? s : "";
                return types.stringType();
            }
            case Ast.Literal.BOOL -> {
                lit.constant = Boolean.TRUE.equals(lit.value);
                return Type.BOOLEAN;
            }
            default -> {
                return Type.NULL;
            }
        }
    }

    private @Nullable LocalSym findLocal(String name, Scope scope) {
        Fn fn = scope.fn;
        for (var s = scope; s != null; s = s.parent) {
            var v = s.vars.get(name);
            if (v != null) {
                if (v.owner != fn.info) {
                    v.captured = true;
                    captures.add(new Capture(v, fn, scope));
                }
                return v;
            }
        }
        return null;
    }

    record Capture(LocalSym local, Fn fn, Scope scope) {
    }

    final List<Capture> captures = new ArrayList<>();
    final Map<Ast.Name, Fn> captureSites = new IdentityHashMap<>();

    private Type name(Ast.Name n, Scope scope, @Nullable Type expected) {
        var local = findLocal(n.name, scope);
        if (local != null) {
            n.sym = local;
            local.read = true;
            if (local.owner != scope.fn.info) captureSites.put(n, scope.fn);
            if (local.constValue != null) n.constant = local.constValue;
            return local.type;
        }
        var fn = scope.fn;
        var levels = 0;
        var isStatic = fn.isStatic;
        for (var c = fn.cls; c != null; c = c.outer) {
            var f = findField(new ClassType(c, new ArrayList<>(c.typeParams)), n.name);
            if (f != null) {
                n.sym = f.f;
                n.outerLevels = levels;
                if (!f.f.isStatic() && isStatic) {
                    a.error(n, "non-static variable " + n.name + " cannot be referenced from a static context");
                    return f.type;
                }
                if (f.f.isStatic() && f.f.has(Sym.FINAL)) n.constant = fieldConstant(f.f);
                checkForwardRef(n, f.f, scope);
                return f.type;
            }
            if (c.has(Sym.STATIC) || c.isInterface()) isStatic = true;
            if (!c.hasOuterThis) isStatic = true;
            levels++;
        }
        var imported = staticImportField(n.name);
        if (imported != null) {
            n.sym = imported;
            if (imported.has(Sym.FINAL)) n.constant = fieldConstant(imported);
            return imported.type;
        }
        var cls = a.findClass(n.name, a.stmts.typeCtx(scope));
        if (cls != null) {
            n.sym = cls;
            return new Type.TypeName(new ClassType(cls, List.of()));
        }
        if (isPackage(n.name)) return new Type.PackageName(n.name);
        a.errorAt(n.line, n.col, n.col + n.name.length(), "cannot find symbol\n  symbol:   variable " + n.name + locationOf(scope));
        return Type.UNKNOWN;
    }

    private void checkForwardRef(Ast.Name n, FieldSym f, Scope scope) {
        var fn = scope.fn;
        if (!fn.isInit || f.owner != fn.cls || f.decl == null) return;
        if (f.decl.pos > n.pos && currentInit != null && currentInit.pos < f.decl.pos && currentInitField != null) {
            a.error(n, "illegal forward reference");
        }
    }

    private Ast.@Nullable Node currentInit;
    private @Nullable String currentInitField;

    String locationOf(Scope scope) {
        var c = scope.fn.cls;
        while (c.isAnonymous && c.outer != null) c = c.outer;
        return "\n  location: " + JavaAttr.kindName(c) + " " + c.name + JavaAttr.typeParamSuffix(c);
    }

    private boolean isPackage(String name) {
        for (var p : a.lib.byPackage.keySet()) {
            if (p.equals(name) || p.startsWith(name + ".")) return true;
        }
        return false;
    }

    private @Nullable FieldSym staticImportField(String name) {
        var list = a.staticImports.get(name);
        if (list != null) {
            for (var c : list) {
                var f = c.fields.get(name);
                if (f != null && f.isStatic()) return f;
            }
        }
        for (var c : a.staticWildcards) {
            var f = c.fields.get(name);
            if (f != null && f.isStatic()) return f;
        }
        return null;
    }

    record FieldAt(FieldSym f, Type type) {
    }

    @Nullable FieldAt findField(Type site, String name) {
        site = types.captureUpper(types.upperBound(Type.resolve(site)));
        if (site instanceof TypeVar tv) {
            for (var b : tv.bounds) {
                var r = findField(b, name);
                if (r != null) return r;
            }
            return null;
        }
        if (!(site instanceof ClassType ct)) return null;
        for (var st : types.allSupertypes(ct)) {
            var f = st.sym.fields.get(name);
            if (f != null) {
                var t = st.isRaw() ? types.erasure(f.type) : Types.subst(f.type, Types.siteBindings(st));
                return new FieldAt(f, t);
            }
        }
        return null;
    }

    @Nullable Object fieldConstant(FieldSym f) {
        if (f.constResolved) return f.constValue;
        if (f.decl == null || f.decl.init == null || !f.has(Sym.FINAL)) return null;
        if (f.resolving) return null;
        f.resolving = true;
        try {
            var v = fold(f.decl.init, f);
            if (v != null) v = convertConstant(v, f.type);
            return v;
        } finally {
            f.resolving = false;
        }
    }

    private @Nullable Object fold(Expr e, FieldSym context) {
        if (e.constant != null) return e.constant;
        if (e instanceof Ast.Literal lit) {
            literal(lit);
            return lit.constant;
        }
        if (e instanceof Ast.Name n) {
            var f = context.owner.fields.get(n.name);
            if (f == null) {
                for (var c = context.owner.outer; c != null && f == null; c = c.outer) f = c.fields.get(n.name);
            }
            if (f != null && f.isStatic() && f.has(Sym.FINAL)) return fieldConstant(f);
            return null;
        }
        if (e instanceof Ast.Select s && s.target instanceof Ast.Name tn) {
            var cls = a.findClass(tn.name, a.classCtx(context.owner));
            if (cls != null) {
                var f = cls.fields.get(s.name);
                if (f != null && f.isStatic() && f.has(Sym.FINAL)) return fieldConstant(f);
            }
            return null;
        }
        if (e instanceof Ast.Binary b) {
            var l = fold(b.left, context);
            var r = fold(b.right, context);
            if (l == null || r == null) return null;
            return foldBinary(b.op, l, r);
        }
        if (e instanceof Ast.Unary u) {
            var v = fold(u.operand, context);
            return v == null ? null : foldUnary(u.op, v);
        }
        if (e instanceof Ast.Cast c && c.typeNode instanceof Ast.PrimTypeNode p) {
            var v = fold(c.expr, context);
            return v == null ? null : convertConstant(v, JavaLib.prim(p.name));
        }
        return null;
    }

    private Type select(Ast.Select s, Scope scope) {
        if (s.target instanceof Ast.Super sup) {
            var fn = scope.fn;
            if (fn.isStatic) {
                a.error(sup, "non-static variable super cannot be referenced from a static context");
                return Type.UNKNOWN;
            }
            var sc = fn.cls.superclass;
            if (sc == null) return Type.UNKNOWN;
            var f = findField(sc, s.name);
            if (f == null) {
                a.error(s, "cannot find symbol\n  symbol: variable " + s.name);
                return Type.UNKNOWN;
            }
            s.sym = f.f;
            sup.type = sc;
            return f.type;
        }
        var tt = attrib(s.target, null, scope);
        if (tt instanceof Type.PackageName pkg) {
            var full = pkg.name + "." + s.name;
            var cls = a.lib.find(full);
            if (cls != null) {
                s.sym = cls;
                return new Type.TypeName(new ClassType(cls, List.of()));
            }
            if (isPackage(full)) return new Type.PackageName(full);
            a.error(s, "cannot find symbol\n  symbol:   class " + s.name + "\n  location: package " + pkg.name);
            return Type.UNKNOWN;
        }
        if (tt instanceof Type.TypeName tn) {
            var site = tn.of;
            var cls = site.classSym();
            if (cls != null) {
                var f = findField(site, s.name);
                if (f != null) {
                    s.sym = f.f;
                    if (!f.f.isStatic()) {
                        a.error(s, "non-static variable " + s.name + " cannot be referenced from a static context");
                    } else if (f.f.has(Sym.FINAL)) {
                        s.constant = fieldConstant(f.f);
                    }
                    checkAccess(f.f, s, scope);
                    return f.type;
                }
                var nested = a.findMemberClass(cls, s.name);
                if (nested != null) {
                    s.sym = nested;
                    return new Type.TypeName(new ClassType(nested, List.of()));
                }
                a.error(s, "cannot find symbol\n  symbol:   variable " + s.name + "\n  location: " + JavaAttr.kindName(cls) + " " + cls.name);
            }
            return Type.UNKNOWN;
        }
        if (tt.isUnknown()) return Type.UNKNOWN;
        if (tt instanceof Type.ArrayType && s.name.equals("length")) {
            s.sym = "length";
            return Type.INT;
        }
        if (tt.isPrim()) {
            a.error(s, JavaAttr.show(tt) + " cannot be dereferenced");
            return Type.UNKNOWN;
        }
        var f = findField(tt, s.name);
        if (f == null) {
            a.error(s, "cannot find symbol\n  symbol:   variable " + s.name + "\n  location: " + describeSite(s.target, tt));
            return Type.UNKNOWN;
        }
        s.sym = f.f;
        checkAccess(f.f, s, scope);
        if (f.f.isStatic() && f.f.has(Sym.FINAL)) s.constant = fieldConstant(f.f);
        return f.type;
    }

    private String describeSite(Expr target, Type t) {
        if (target instanceof Ast.Name n && n.sym instanceof LocalSym) return "variable " + n.name + " of type " + JavaAttr.show(t);
        if (target instanceof Ast.Name n && n.sym instanceof FieldSym) return "variable " + n.name + " of type " + JavaAttr.show(t);
        if (target instanceof Ast.Select s && s.sym instanceof FieldSym) return "variable " + s.name + " of type " + JavaAttr.show(t);
        var c = Type.resolve(t).classSym();
        if (c != null) return JavaAttr.kindName(c) + " " + JavaAttr.show(t);
        return "class " + JavaAttr.show(t);
    }

    private void checkAccess(FieldSym f, Ast.Node at, Scope scope) {
        if (f.has(Sym.PRIVATE) && !samePrivateScope(f.owner, scope.fn.cls)) {
            a.error(at, f.name + " has private access in " + f.owner.name);
        }
    }

    boolean samePrivateScope(ClassSym owner, ClassSym from) {
        if (owner.library) return false;
        return outermost(owner) == outermost(from);
    }

    private static ClassSym outermost(ClassSym c) {
        while (c.outer != null) c = c.outer;
        return c;
    }

    private Type thisExpr(Ast.This t, Scope scope) {
        var fn = scope.fn;
        if (t.qualifier == null) {
            if (fn.isStatic) {
                a.error(t, "non-static variable this cannot be referenced from a static context");
                return Type.UNKNOWN;
            }
            fn.info.usesThis = true;
            return new ClassType(fn.cls, new ArrayList<>(fn.cls.typeParams));
        }
        var levels = 0;
        var isStatic = fn.isStatic;
        for (var c = fn.cls; c != null; c = c.outer) {
            if (c.name.equals(t.qualifier) || c.fullName.equals(t.qualifier)) {
                if (isStatic) {
                    a.error(t, "non-static variable this cannot be referenced from a static context");
                    return Type.UNKNOWN;
                }
                t.outerLevels = levels;
                fn.info.usesThis = true;
                return new ClassType(c, new ArrayList<>(c.typeParams));
            }
            if (!c.hasOuterThis) isStatic = true;
            levels++;
        }
        a.error(t, "not an enclosing class: " + t.qualifier);
        return Type.UNKNOWN;
    }

    private Type classLit(Ast.ClassLit cl, Scope scope) {
        var t = a.resolveType(cl.typeNode, a.stmts.typeCtx(scope));
        var cls = a.lib.cls("java.lang.Class");
        return new ClassType(cls, List.of(t.isPrim() ? box(t) : t.isVoid() ? new ClassType(a.lib.cls("java.lang.Void"), List.of()) : types.erasure(t)));
    }

    ClassType box(Type t) {
        var c = switch (t.tag()) {
            case Type.T_INT -> boxInteger;
            case Type.T_LONG -> boxLong;
            case Type.T_DOUBLE -> boxDouble;
            case Type.T_FLOAT -> boxFloat;
            case Type.T_SHORT -> boxShort;
            case Type.T_BYTE -> boxByte;
            case Type.T_CHAR -> boxChar;
            default -> boxBoolean;
        };
        return new ClassType(c, List.of());
    }

    Type.@Nullable Prim unboxed(Type t) {
        t = types.upperBound(Type.resolve(t));
        if (t instanceof TypeVar tv && !tv.bounds.isEmpty()) return unboxed(tv.bounds.get(0));
        if (!(t instanceof ClassType ct)) return null;
        var c = ct.sym;
        if (c == boxInteger) return Type.INT;
        if (c == boxLong) return Type.LONG;
        if (c == boxDouble) return Type.DOUBLE;
        if (c == boxFloat) return Type.FLOAT;
        if (c == boxShort) return Type.SHORT;
        if (c == boxByte) return Type.BYTE;
        if (c == boxChar) return Type.CHAR;
        if (c == boxBoolean) return Type.BOOLEAN;
        return null;
    }

    Type.@Nullable Prim primOf(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim p) return p;
        return unboxed(t);
    }

    static int rank(int tag) {
        return switch (tag) {
            case Type.T_BYTE -> 1;
            case Type.T_SHORT, Type.T_CHAR -> 2;
            case Type.T_INT -> 3;
            case Type.T_LONG -> 4;
            case Type.T_FLOAT -> 5;
            case Type.T_DOUBLE -> 6;
            default -> 0;
        };
    }

    static boolean primWidens(Type.Prim from, Type.Prim to) {
        if (from == to) return true;
        if (from.tag == Type.T_BOOLEAN || to.tag == Type.T_BOOLEAN) return false;
        if (to.tag == Type.T_CHAR) return false;
        if (from.tag == Type.T_CHAR) return rank(to.tag) >= 3;
        if (from.tag == Type.T_SHORT && to.tag == Type.T_CHAR) return false;
        if (from.tag == Type.T_BYTE && to.tag == Type.T_CHAR) return false;
        return rank(from.tag) < rank(to.tag);
    }

    boolean assignable(Type from, Type to, @Nullable Expr e) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (from.isUnknown() || to.isUnknown()) return true;
        if (to instanceof InferVar || from instanceof InferVar) return types.isSubtype(box0(from), to);
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp) {
            if (primWidens(fp, tp)) return true;
            if (e != null && e.constant != null && isIntLike(fp) && (tp.tag == Type.T_BYTE || tp.tag == Type.T_SHORT || tp.tag == Type.T_CHAR)) {
                return fitsConstant(e.constant, tp);
            }
            return false;
        }
        if (from instanceof Type.Prim fp) {
            if (from.isVoid()) return false;
            if (types.isSubtype(box(fp), to)) return true;
            var tu = unboxed(to);
            if (tu != null && e != null && e.constant != null && isIntLike(fp) && (tu.tag == Type.T_BYTE || tu.tag == Type.T_SHORT || tu.tag == Type.T_CHAR)) {
                return fitsConstant(e.constant, tu);
            }
            return false;
        }
        if (to instanceof Type.Prim tp) {
            var u = unboxed(from);
            return u != null && primWidens(u, tp);
        }
        if (from.isVoid() || to.isVoid()) return false;
        return types.isSubtype(from, to) || isRawCompatible(from, to);
    }

    private Type box0(Type t) {
        return t instanceof Type.Prim p && !t.isVoid() ? box(p) : t;
    }

    private boolean isRawCompatible(Type from, Type to) {
        if (from instanceof ClassType fc && to instanceof ClassType tc && !tc.args.isEmpty()) {
            var sup = types.asSuper(fc, tc.sym);
            return sup != null && (sup.args.isEmpty() || fc.isRaw());
        }
        return false;
    }

    private static boolean isIntLike(Type.Prim p) {
        return p.tag == Type.T_INT || p.tag == Type.T_SHORT || p.tag == Type.T_CHAR || p.tag == Type.T_BYTE;
    }

    private static boolean fitsConstant(Object c, Type.Prim to) {
        long v;
        if (c instanceof Integer i) {
            v = i;
        } else if (c instanceof Character ch) {
            v = ch;
        } else if (c instanceof Short sh) {
            v = sh;
        } else if (c instanceof Byte b) {
            v = b;
        } else {
            return false;
        }
        return switch (to.tag) {
            case Type.T_BYTE -> v >= -128 && v <= 127;
            case Type.T_SHORT -> v >= -32768 && v <= 32767;
            case Type.T_CHAR -> v >= 0 && v <= 65535;
            default -> false;
        };
    }

    String incompatible(Type from, Type to) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp && fp.tag != Type.T_BOOLEAN && tp.tag != Type.T_BOOLEAN) {
            return "possible lossy conversion from " + JavaAttr.show(from) + " to " + JavaAttr.show(to);
        }
        return JavaAttr.show(from) + " cannot be converted to " + JavaAttr.show(to);
    }

    void checkAssign(Expr e, Type from, Type to) {
        checkAssign(e, from, to, null);
    }

    void checkAssign(Expr e, Type from, Type to, @Nullable String context) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (from.isUnknown() || to.isUnknown()) {
            e.target = to;
            return;
        }
        var prefix = context == null ? "incompatible types: " : "incompatible types: " + context + "\n    ";
        if (from.isVoid()) {
            a.error(e, prefix + "void cannot be converted to " + JavaAttr.show(to));
            return;
        }
        if (!assignable(from, to, e)) {
            a.error(e, prefix + incompatible(from, to));
            return;
        }
        e.target = to;
    }

    boolean castable(Type from, Type to) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (from.isUnknown() || to.isUnknown()) return true;
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp) {
            if (fp.tag == Type.T_BOOLEAN || tp.tag == Type.T_BOOLEAN) return fp == tp;
            return true;
        }
        if (from instanceof Type.Prim fp) {
            if (from.isVoid()) return false;
            return types.isSubtype(box(fp), to);
        }
        if (to instanceof Type.Prim tp) {
            var u = unboxed(from);
            if (u != null) return primWidens(u, tp);
            return from instanceof ClassType fc && (fc.sym == a.objectSym || fc.sym.fullName.equals("java.lang.Number")
                || fc.sym.fullName.equals("java.lang.Comparable") || fc.sym.fullName.equals("java.io.Serializable")) || from instanceof TypeVar;
        }
        if (from == Type.NULL) return true;
        if (types.isSubtype(from, to) || types.isSubtype(to, from)) return true;
        if (from instanceof TypeVar || to instanceof TypeVar) return true;
        var fc = from.classSym();
        var tc = to.classSym();
        if (fc != null && tc != null) {
            if (fc.isInterface() && !tc.has(Sym.FINAL)) return true;
            if (tc.isInterface() && !fc.has(Sym.FINAL)) return true;
            if (fc.isInterface() && tc.isInterface()) return true;
            if (types.isSubclass(fc, tc) || types.isSubclass(tc, fc)) return true;
            if (fc.isInterface() && tc.has(Sym.FINAL)) return types.isSubclass(tc, fc);
            if (tc.isInterface() && fc.has(Sym.FINAL)) return types.isSubclass(fc, tc);
            return false;
        }
        if (from instanceof Type.ArrayType fa && to instanceof Type.ArrayType ta) {
            if (fa.elem.isPrim() || ta.elem.isPrim()) return Type.same(fa.elem, ta.elem);
            return castable(fa.elem, ta.elem);
        }
        if (from instanceof Type.ArrayType) return tc != null && (tc == a.objectSym || tc.fullName.equals("java.lang.Cloneable") || tc.fullName.equals("java.io.Serializable"));
        if (to instanceof Type.ArrayType) return fc != null && (fc == a.objectSym || fc.fullName.equals("java.lang.Cloneable") || fc.fullName.equals("java.io.Serializable"));
        return true;
    }

    static Type.Prim promote(Type.Prim x, Type.Prim y) {
        if (x.tag == Type.T_DOUBLE || y.tag == Type.T_DOUBLE) return Type.DOUBLE;
        if (x.tag == Type.T_FLOAT || y.tag == Type.T_FLOAT) return Type.FLOAT;
        if (x.tag == Type.T_LONG || y.tag == Type.T_LONG) return Type.LONG;
        return Type.INT;
    }

    static Type.Prim unaryPromote(Type.Prim x) {
        return x.tag == Type.T_BYTE || x.tag == Type.T_SHORT || x.tag == Type.T_CHAR ? Type.INT : x;
    }

    boolean isString(Type t) {
        return Type.resolve(t) instanceof ClassType ct && ct.sym == a.stringSym;
    }

    private Type binary(Ast.Binary b, Scope scope) {
        var op = b.op;
        if (op.equals("&&") || op.equals("||")) {
            var lt = attrib(b.left, Type.BOOLEAN, scope);
            var rightScope = new Scope(scope, scope.fn);
            rightScope.vars.putAll(bindings(b.left, op.equals("&&")));
            var rt = attrib(b.right, Type.BOOLEAN, rightScope);
            if (!isBool(lt) || !isBool(rt)) {
                if (!lt.isUnknown() && !rt.isUnknown()) badOperands(b, lt, rt);
                return Type.BOOLEAN;
            }
            unboxTo(b.left, Type.BOOLEAN);
            unboxTo(b.right, Type.BOOLEAN);
            b.opType = Type.BOOLEAN;
            if (op.equals("&&")) {
                var m = new LinkedHashMap<String, LocalSym>(bindings(b.left, true));
                m.putAll(bindings(b.right, true));
                bind(b, true, m);
            } else {
                var m = new LinkedHashMap<String, LocalSym>(bindings(b.left, false));
                m.putAll(bindings(b.right, false));
                bind(b, false, m);
            }
            var lc = b.left.constant;
            var rc = b.right.constant;
            if (lc instanceof Boolean l && rc instanceof Boolean r) b.constant = op.equals("&&") ? l && r : l || r;
            return Type.BOOLEAN;
        }
        var lt = attrib(b.left, null, scope);
        var rt = attrib(b.right, null, scope);
        if (lt.isUnknown() || rt.isUnknown()) {
            if (op.equals("+") && (isString(lt) || isString(rt))) {
                b.opType = types.stringType();
                return types.stringType();
            }
            b.opType = Type.UNKNOWN;
            return switch (op) {
                case "==", "!=", "<", ">", "<=", ">=" -> Type.BOOLEAN;
                default -> Type.UNKNOWN;
            };
        }
        if (lt.isVoid() || rt.isVoid()) {
            a.error(lt.isVoid() ? b.left : b.right, "'void' type not allowed here");
            return Type.UNKNOWN;
        }
        var lp = primOf(lt);
        var rp = primOf(rt);
        switch (op) {
            case "+": {
                if (isString(lt) || isString(rt)) {
                    b.opType = types.stringType();
                    if (b.left.constant != null && b.right.constant != null) b.constant = constString(b.left.constant) + constString(b.right.constant);
                    return types.stringType();
                }
                return arith(b, lt, rt, lp, rp);
            }
            case "-", "*", "/", "%":
                return arith(b, lt, rt, lp, rp);
            case "<<", ">>", ">>>": {
                if (lp == null || rp == null || !lp.isIntegral() || !rp.isIntegral()) {
                    badOperands(b, lt, rt);
                    return Type.UNKNOWN;
                }
                var t = unaryPromote(lp);
                unboxTo(b.left, t);
                unboxTo(b.right, unaryPromote(rp));
                b.opType = t;
                foldInto(b);
                return t;
            }
            case "&", "|", "^": {
                if (lp != null && rp != null && lp.tag == Type.T_BOOLEAN && rp.tag == Type.T_BOOLEAN) {
                    unboxTo(b.left, Type.BOOLEAN);
                    unboxTo(b.right, Type.BOOLEAN);
                    b.opType = Type.BOOLEAN;
                    foldInto(b);
                    return Type.BOOLEAN;
                }
                if (lp == null || rp == null || !lp.isIntegral() || !rp.isIntegral()) {
                    badOperands(b, lt, rt);
                    return Type.UNKNOWN;
                }
                var t = promote(lp, rp);
                unboxTo(b.left, t);
                unboxTo(b.right, t);
                b.opType = t;
                foldInto(b);
                return t;
            }
            case "<", ">", "<=", ">=": {
                if (lp == null || rp == null || !lp.isNumeric() || !rp.isNumeric()) {
                    badOperands(b, lt, rt);
                    return Type.BOOLEAN;
                }
                var t = promote(lp, rp);
                unboxTo(b.left, t);
                unboxTo(b.right, t);
                b.opType = t;
                foldInto(b);
                return Type.BOOLEAN;
            }
            case "==", "!=": {
                if (lt.isPrim() || rt.isPrim()) {
                    if (lp != null && rp != null && lp.isNumeric() && rp.isNumeric()) {
                        var t = promote(lp, rp);
                        unboxTo(b.left, t);
                        unboxTo(b.right, t);
                        b.opType = t;
                        foldInto(b);
                        return Type.BOOLEAN;
                    }
                    if (lp != null && rp != null && lp.tag == Type.T_BOOLEAN && rp.tag == Type.T_BOOLEAN) {
                        unboxTo(b.left, Type.BOOLEAN);
                        unboxTo(b.right, Type.BOOLEAN);
                        b.opType = Type.BOOLEAN;
                        foldInto(b);
                        return Type.BOOLEAN;
                    }
                    badOperands(b, lt, rt);
                    return Type.BOOLEAN;
                }
                if (!castable(lt, rt) && !castable(rt, lt)) {
                    a.error(b, "incomparable types: " + JavaAttr.show(lt) + " and " + JavaAttr.show(rt));
                    return Type.BOOLEAN;
                }
                b.opType = types.objectType();
                if (b.left.constant instanceof String l && b.right.constant instanceof String r) b.constant = op.equals("==") == l.equals(r);
                return Type.BOOLEAN;
            }
            default:
                a.error(b, "unsupported operator " + op);
                return Type.UNKNOWN;
        }
    }

    private boolean isBool(Type t) {
        var p = primOf(t);
        return t.isUnknown() || p != null && p.tag == Type.T_BOOLEAN;
    }

    private Type arith(Ast.Binary b, Type lt, Type rt, Type.@Nullable Prim lp, Type.@Nullable Prim rp) {
        if (lp == null || rp == null || !lp.isNumeric() || !rp.isNumeric()) {
            badOperands(b, lt, rt);
            return Type.UNKNOWN;
        }
        var t = promote(lp, rp);
        unboxTo(b.left, t);
        unboxTo(b.right, t);
        b.opType = t;
        foldInto(b);
        return t;
    }

    private void badOperands(Ast.Binary b, Type lt, Type rt) {
        a.errorAt(opLine(b), opCol(b), opCol(b) + b.op.length(), "bad operand types for binary operator '" + b.op + "'\n  first type:  " + JavaAttr.show(lt) + "\n  second type: " + JavaAttr.show(rt));
    }

    private static int opCol(Ast.Binary b) {
        if (b.pline > 0) return b.pcol;
        if (b.left.endLine == b.line) return b.left.endCol + 1;
        return b.col;
    }

    private static int opLine(Ast.Binary b) {
        return b.pline > 0 ? b.pline : b.line;
    }

    void unboxTo(Expr e, Type t) {
        var et = Type.resolve(e.type);
        if (!Type.same(et, t)) e.target = t;
    }

    private void foldInto(Ast.Binary b) {
        if (b.left.constant != null && b.right.constant != null) {
            var l = convertConstant(b.left.constant, b.opType);
            var r = convertConstant(b.right.constant, b.opType);
            if (l != null && r != null) b.constant = foldBinary(b.op, l, r);
        }
    }

    static String constString(Object c) {
        if (c instanceof Double d) return JavaFormat.doubleToString(d);
        if (c instanceof Float f) return JavaFormat.floatToString(f);
        return String.valueOf(c);
    }

    private Type unary(Ast.Unary u, Scope scope) {
        var t = attrib(u.operand, null, scope);
        if (t.isUnknown()) return Type.UNKNOWN;
        var p = primOf(t);
        switch (u.op) {
            case "!" -> {
                if (p == null || p.tag != Type.T_BOOLEAN) {
                    a.error(u, "bad operand type " + JavaAttr.show(t) + " for unary operator '!'");
                    return Type.BOOLEAN;
                }
                unboxTo(u.operand, Type.BOOLEAN);
                bind(u, true, bindings(u.operand, false));
                bind(u, false, bindings(u.operand, true));
                if (u.operand.constant instanceof Boolean bv) u.constant = !bv;
                return Type.BOOLEAN;
            }
            case "~" -> {
                if (p == null || !p.isIntegral()) {
                    a.error(u, "bad operand type " + JavaAttr.show(t) + " for unary operator '~'");
                    return Type.UNKNOWN;
                }
                var r = unaryPromote(p);
                unboxTo(u.operand, r);
                if (u.operand.constant != null) u.constant = foldUnary("~", convertConstant(u.operand.constant, r));
                return r;
            }
            default -> {
                if (p == null || !p.isNumeric()) {
                    a.error(u, "bad operand type " + JavaAttr.show(t) + " for unary operator '" + u.op + "'");
                    return Type.UNKNOWN;
                }
                var r = unaryPromote(p);
                unboxTo(u.operand, r);
                if (u.operand.constant != null) u.constant = foldUnary(u.op, convertConstant(u.operand.constant, r));
                return r;
            }
        }
    }

    private boolean checkVariable(Expr target, Scope scope, boolean compound) {
        if (target instanceof Ast.Name n) {
            if (n.sym instanceof LocalSym ls) {
                if (ls.isFinal && (ls.assignments > 0 || ls.isParam || compound)) {
                    var kind = ls.isParam ? "parameter " : "variable ";
                    if (ls.refKind == -1 && ls.isFinal) kind = "multi-catch parameter ";
                    a.error(n, ls.refKind == -1 && ls.isFinal ? "multi-catch parameter " + ls.name + " may not be assigned" : "cannot assign a value to final " + "variable " + ls.name);
                    return false;
                }
                if (ls.owner != scope.fn.info) {
                    a.error(n, "local variables referenced from " + (scope.fn.isLambda ? "a lambda expression" : "an inner class") + " must be final or effectively final");
                    return false;
                }
                ls.assignments++;
                return true;
            }
            if (n.sym instanceof FieldSym f) return checkFinalField(f, n, scope);
            if (n.sym != null || n.type.isUnknown()) return true;
        }
        if (target instanceof Ast.Select s) {
            if (s.sym instanceof FieldSym f) return checkFinalField(f, s, scope);
            if ("length".equals(s.sym)) {
                a.error(s, "cannot assign a value to final variable length");
                return false;
            }
            return true;
        }
        if (target instanceof Ast.Index) return true;
        if (target.type.isUnknown()) return true;
        a.error(target, "unexpected type\n  required: variable\n  found:    value");
        return false;
    }

    private boolean checkFinalField(FieldSym f, Ast.Node at, Scope scope) {
        if (!f.has(Sym.FINAL)) return true;
        var fn = scope.fn;
        var inInit = (fn.isCtor || fn.isInit) && fn.cls == f.owner && f.isStatic() == fn.isStatic && (f.decl == null || f.decl.init == null);
        if (inInit && !f.owner.isRecord || inInit && fn.method != null && fn.method.decl != null && fn.method.decl.kind != Ast.M_COMPACT_CTOR) return true;
        if (f.owner.kind == Ast.K_RECORD && fn.isCtor && fn.cls == f.owner && fn.method != null && fn.method.decl != null && fn.method.decl.kind == Ast.M_CTOR) return true;
        a.error(at, "cannot assign a value to final variable " + f.name);
        return false;
    }

    private Type assign(Ast.Assign as, Scope scope) {
        var tt = attrib(as.targetExpr, null, scope);
        if (as.op.equals("=")) {
            checkVariable(as.targetExpr, scope, false);
            if (as.targetExpr instanceof Ast.Name n && n.sym instanceof LocalSym ls) ls.freshness |= 0;
            var vt = attrib(as.value, tt.isUnknown() ? null : tt, scope);
            solveAll(session, false);
            vt = Type.resolve(as.value.type);
            if (!tt.isUnknown()) checkAssign(as.value, vt, tt);
            if (as.targetExpr instanceof Ast.Name n && n.sym instanceof LocalSym ls) ls.freshness |= freshness(as.value);
            return tt;
        }
        checkVariable(as.targetExpr, scope, true);
        var vt = attrib(as.value, null, scope);
        if (tt.isUnknown() || vt.isUnknown()) return tt;
        var bop = as.op.substring(0, as.op.length() - 1);
        if (bop.equals("+") && isString(tt)) {
            as.opType = types.stringType();
            if (as.targetExpr instanceof Ast.Name n && n.sym instanceof LocalSym ls) ls.freshness |= 1;
            return tt;
        }
        var lp = primOf(tt);
        var rp = primOf(vt);
        if (lp == null || rp == null) {
            a.error(as, "bad operand types for binary operator '" + bop + "'\n  first type:  " + JavaAttr.show(tt) + "\n  second type: " + JavaAttr.show(vt));
            return tt;
        }
        Type.Prim opT;
        switch (bop) {
            case "<<", ">>", ">>>" -> {
                if (!lp.isIntegral() || !rp.isIntegral()) {
                    a.error(as, "bad operand types for binary operator '" + bop + "'\n  first type:  " + JavaAttr.show(tt) + "\n  second type: " + JavaAttr.show(vt));
                    return tt;
                }
                opT = unaryPromote(lp);
                unboxTo(as.value, unaryPromote(rp));
            }
            case "&", "|", "^" -> {
                if (lp.tag == Type.T_BOOLEAN && rp.tag == Type.T_BOOLEAN) {
                    opT = Type.BOOLEAN;
                } else if (!lp.isIntegral() || !rp.isIntegral()) {
                    a.error(as, "bad operand types for binary operator '" + bop + "'\n  first type:  " + JavaAttr.show(tt) + "\n  second type: " + JavaAttr.show(vt));
                    return tt;
                } else {
                    opT = promote(lp, rp);
                }
                unboxTo(as.value, opT);
            }
            default -> {
                if (!lp.isNumeric() || !rp.isNumeric()) {
                    a.error(as, "bad operand types for binary operator '" + bop + "'\n  first type:  " + JavaAttr.show(tt) + "\n  second type: " + JavaAttr.show(vt));
                    return tt;
                }
                opT = promote(lp, rp);
                unboxTo(as.value, opT);
            }
        }
        if (!tt.isPrim() && !Type.same(lp, opT) && !(opT == Type.INT && lp.tag == Type.T_INT)) {
            a.error(as, "incompatible types: " + incompatible(opT, tt));
        }
        as.opType = opT;
        return tt;
    }

    private Type incDec(Ast.IncDec id, Scope scope) {
        var t = attrib(id.target, null, scope);
        if (t.isUnknown()) return t;
        var p = primOf(t);
        if (p == null || !p.isNumeric()) {
            a.error(id, "bad operand type " + JavaAttr.show(t) + " for unary operator '" + (id.inc ? "++" : "--") + "'");
            return t;
        }
        checkVariable(id.target, scope, true);
        return t;
    }

    private Type cond(Ast.Cond c, @Nullable Type expected, Scope scope) {
        var ct = attrib(c.cond, Type.BOOLEAN, scope);
        if (!isBool(ct)) a.error(c.cond, "incompatible types: " + JavaAttr.show(ct) + " cannot be converted to boolean");
        unboxTo(c.cond, Type.BOOLEAN);
        var sa = new Scope(scope, scope.fn);
        sa.vars.putAll(bindings(c.cond, true));
        var sb = new Scope(scope, scope.fn);
        sb.vars.putAll(bindings(c.cond, false));
        var polyTarget = expected != null && !expected.isPrim() && !expected.isUnknown() ? expected : null;
        var at = attrib(c.a, polyTarget != null && isPolyCandidate(c.a) ? polyTarget : expected, sa);
        var bt = attrib(c.b, polyTarget != null && isPolyCandidate(c.b) ? polyTarget : expected, sb);
        if (c.cond.constant instanceof Boolean cv && c.a.constant != null && c.b.constant != null) {
            c.constant = cv ? c.a.constant : c.b.constant;
        }
        if (at.isUnknown() || bt.isUnknown()) return at.isUnknown() ? bt : at;
        var ap = primOf(at);
        var bp = primOf(bt);
        if (ap != null && bp != null && (at.isPrim() || bt.isPrim() || expected == null || expected.isPrim())) {
            if (ap.tag == Type.T_BOOLEAN && bp.tag == Type.T_BOOLEAN) {
                unboxTo(c.a, Type.BOOLEAN);
                unboxTo(c.b, Type.BOOLEAN);
                return Type.BOOLEAN;
            }
            if (ap.isNumeric() && bp.isNumeric()) {
                Type.Prim r;
                if (ap == bp) {
                    r = ap;
                } else if (isIntLike(ap) && isIntLike(bp) && c.b.constant != null && bp.tag == Type.T_INT && fitsConstant(c.b.constant, ap) && ap.tag != Type.T_INT) {
                    r = ap;
                } else if (isIntLike(ap) && isIntLike(bp) && c.a.constant != null && ap.tag == Type.T_INT && fitsConstant(c.a.constant, bp) && bp.tag != Type.T_INT) {
                    r = bp;
                } else if (ap.tag == Type.T_SHORT && bp.tag == Type.T_BYTE || ap.tag == Type.T_BYTE && bp.tag == Type.T_SHORT) {
                    r = Type.SHORT;
                } else {
                    r = promote(ap, bp);
                }
                unboxTo(c.a, r);
                unboxTo(c.b, r);
                if (c.constant != null) c.constant = convertConstant(c.constant, r);
                return r;
            }
        }
        c.constant = null;
        if (polyTarget != null) {
            checkAssign(c.a, at, polyTarget, "bad type in conditional expression");
            checkAssign(c.b, bt, polyTarget, "bad type in conditional expression");
            return polyTarget;
        }
        var ra = at.isPrim() ? box(at) : at;
        var rb = bt.isPrim() ? box(bt) : bt;
        if (at.isPrim()) c.a.target = ra;
        if (bt.isPrim()) c.b.target = rb;
        return types.lub(ra, rb);
    }

    private static boolean isPolyCandidate(Expr e) {
        return e instanceof Ast.Lambda || e instanceof Ast.MethodRef || e instanceof Ast.Call || e instanceof Ast.New
            || e instanceof Ast.Cond || e instanceof Ast.SwitchExpr;
    }

    private Type newArray(Ast.NewArray na, Scope scope) {
        var elemNode = na.elem;
        Type elem = elemNode == null ? Type.UNKNOWN : a.resolveType(elemNode, a.stmts.typeCtx(scope));
        if (elem instanceof ClassType ct && !ct.args.isEmpty()) {
            var allWild = true;
            for (var arg : ct.args) {
                if (!(Type.resolve(arg) instanceof Type.Wildcard w && w.kind == 0)) allWild = false;
            }
            if (!allWild) a.error(na, "generic array creation");
        }
        if (elem instanceof TypeVar) a.error(na, "generic array creation");
        for (var d : na.dims) {
            var t = attrib(d, Type.INT, scope);
            var p = primOf(t);
            if (!t.isUnknown() && (p == null || !isIntLike(p))) {
                a.error(d, "incompatible types: " + incompatible(t, Type.INT));
            }
            unboxTo(d, Type.INT);
        }
        Type t = elem;
        for (var i = 0; i < na.dims.size() + na.extraDims; i++) t = new Type.ArrayType(t);
        if (na.init != null) {
            if (t instanceof Type.ArrayType at) arrayInit(na.init, at, scope);
        }
        return t;
    }

    private void arrayInit(Ast.ArrayInit init, Type.ArrayType at, Scope scope) {
        init.type = at;
        for (var e : init.elems) {
            if (e instanceof Ast.ArrayInit inner) {
                if (at.elem instanceof Type.ArrayType innerT) {
                    arrayInit(inner, innerT, scope);
                } else {
                    a.error(e, "illegal initializer for " + JavaAttr.show(at.elem));
                }
                continue;
            }
            var t = attrib(e, at.elem, scope);
            solveAll(session, false);
            checkAssign(e, Type.resolve(e.type), at.elem);
        }
    }

    private Type index(Ast.Index ix, Scope scope) {
        var t = attrib(ix.target, null, scope);
        var it = attrib(ix.args.get(0), Type.INT, scope);
        var ip = primOf(it);
        if (!it.isUnknown() && (ip == null || !isIntLike(ip))) {
            a.error(ix.args.get(0), "incompatible types: " + incompatible(it, Type.INT));
        }
        unboxTo(ix.args.get(0), Type.INT);
        t = types.upperBound(Type.resolve(t));
        if (t.isUnknown()) return Type.UNKNOWN;
        if (!(t instanceof Type.ArrayType at)) {
            a.error(ix, "array required, but " + JavaAttr.show(t) + " found");
            return Type.UNKNOWN;
        }
        return at.elem;
    }

    private Type cast(Ast.Cast c, Scope scope) {
        var t = a.resolveType(c.typeNode, a.stmts.typeCtx(scope));
        var et = attrib(c.expr, t.isPrim() ? null : t, scope);
        solveAll(session, false);
        et = Type.resolve(c.expr.type);
        if (c.expr instanceof Ast.Lambda || c.expr instanceof Ast.MethodRef) return t;
        if (!castable(et, t)) {
            a.error(c.expr, "incompatible types: " + incompatible(et, t));
            return t;
        }
        if (c.expr.constant != null && (t.isPrim() || isString(t))) c.constant = convertConstant(c.expr.constant, t);
        return t;
    }

    private Type instanceOf(Ast.IsPattern ip, Scope scope) {
        var et = attrib(ip.expr, null, scope);
        if (Type.resolve(et).isPrim()) {
            a.error(ip.expr, "unexpected type\n  required: reference\n  found:    " + JavaAttr.show(et));
            et = Type.UNKNOWN;
        }
        var pat = ip.pattern;
        var bindings = new LinkedHashMap<String, LocalSym>();
        var outerExpr = instanceofExpr;
        instanceofExpr = ip.expr;
        try {
            pattern(pat, et, new JavaStmts.Scope(scope, scope.fn), bindings, true);
        } finally {
            instanceofExpr = outerExpr;
        }
        bind(ip, true, bindings);
        return Type.BOOLEAN;
    }

    private @Nullable Expr instanceofExpr;

    void pattern(Ast.Pattern pat, Type matched, Scope scope, Map<String, LocalSym> out, boolean isInstanceof) {
        pattern(pat, matched, scope, out, isInstanceof, false);
    }

    private void pattern(Ast.Pattern pat, Type matched, Scope scope, Map<String, LocalSym> out, boolean isInstanceof, boolean nested) {
        matched = Type.resolve(matched);
        if (pat instanceof Ast.TypePat tp) {
            var isVar = tp.typeNode instanceof Ast.VarTypeNode;
            var t = isVar ? matched : a.resolveType(tp.typeNode, a.stmts.typeCtx(scope));
            pat.type = t;
            if (!isVar && !nested && t.isPrim()) {
                a.error(tp, "unexpected type\n  required: class or array\n  found:    " + JavaAttr.show(t));
            } else if (!isVar && !matched.isUnknown() && !t.isUnknown()) {
                if (matched.isPrim() || t.isPrim()) {
                    if (!Type.same(matched, t)) {
                        a.error(tp, "incompatible types: " + (castable(matched, t)
                            ? "pattern of type " + JavaAttr.show(t) + " is not applicable at " + JavaAttr.show(matched)
                            : JavaAttr.show(matched) + " cannot be converted to " + JavaAttr.show(t)));
                    }
                } else if (!castable(matched, t)) {
                    a.error(isInstanceof && instanceofExpr != null ? instanceofExpr : tp, "incompatible types: " + JavaAttr.show(matched) + " cannot be converted to " + JavaAttr.show(t));
                }
            }
            if (tp.name != null) {
                var local = a.stmts.declareLocal(tp.name, t, tp, scope);
                local.assignments = 1;
                tp.sym = local;
                out.put(tp.name, local);
            }
            return;
        }
        if (pat instanceof Ast.RecordPat rp) {
            var t = rp.typeNode == null ? matched : a.resolveType(rp.typeNode, a.stmts.typeCtx(scope));
            if (t instanceof ClassType ct && ct.isRaw() && !matched.isUnknown()) {
                var sup = types.asSuper(matched, ct.sym);
                if (sup != null) t = sup;
            }
            pat.type = t;
            var cls = t.classSym();
            if (cls == null || cls.kind != Ast.K_RECORD) {
                if (!t.isUnknown()) a.error(rp, JavaAttr.show(t) + " is not a record class");
                return;
            }
            if (!matched.isUnknown() && !castable(matched, t)) {
                a.error(isInstanceof && instanceofExpr != null ? instanceofExpr : rp, "incompatible types: " + JavaAttr.show(matched) + " cannot be converted to " + JavaAttr.show(t));
            }
            if (rp.subs.size() != cls.recordComponents.size()) {
                a.error(rp, "incorrect number of nested patterns\n  required: " + JavaAttr.showArgs(componentTypes(cls)) + "\n  found:    " + rp.subs.size());
                return;
            }
            var map = Types.siteBindings(t);
            for (var i = 0; i < rp.subs.size(); i++) {
                var comp = cls.recordComponents.get(i);
                rp.accessors.add(comp);
                pattern(rp.subs.get(i), Types.subst(comp.type, map), scope, out, false, true);
            }
            if (rp.name != null) {
                var local = a.stmts.declareLocal(rp.name, t, rp, scope);
                local.assignments = 1;
                rp.sym = local;
                out.put(rp.name, local);
            }
            return;
        }
        a.error(pat, "this pattern is not supported");
    }

    private static List<Type> componentTypes(ClassSym c) {
        var out = new ArrayList<Type>();
        for (var f : c.recordComponents) out.add(f.type);
        return out;
    }

    private Type newObj(Ast.New n, @Nullable Type expected, Scope scope, boolean deferred) {
        var ctx = a.stmts.typeCtx(scope);
        Type t;
        ClassSym cls;
        if (n.outer != null) {
            var ot = attrib(n.outer, null, scope);
            var oc = Type.resolve(ot).classSym();
            if (oc == null || !(n.typeNode instanceof Ast.NamedType nt)) return Type.UNKNOWN;
            var inner = a.findMemberClass(oc, nt.simpleName());
            if (inner == null) {
                a.error(n.typeNode, "cannot find symbol\n  symbol:   class " + nt.simpleName() + "\n  location: class " + oc.name);
                return Type.UNKNOWN;
            }
            cls = inner;
            t = new ClassType(cls, List.of());
            n.typeNode.resolved = t;
        } else {
            t = a.resolveType(n.typeNode, ctx);
            cls = t.classSym();
        }
        if (cls == null) {
            if (t instanceof TypeVar) a.error(n.typeNode, "unexpected type\n  required: class\n  found:    type parameter " + JavaAttr.show(t));
            for (var arg : n.args) attrib(arg.expr, null, scope);
            return t.isUnknown() ? Type.UNKNOWN : t;
        }
        var isDiamond = n.typeNode instanceof Ast.NamedType nt && JavaParser.isDiamond(nt.args.get(nt.args.size() - 1));
        if (n.anon == null) {
            if (cls.has(Sym.ABSTRACT)) {
                a.error(n, cls.name + " is abstract; cannot be instantiated");
            }
            if (cls.isEnum()) a.error(n, "enum classes may not be instantiated");
        }
        if (cls.hasOuterThis && n.outer == null && !cls.isLocal && !cls.isAnonymous && cls.outer != null) {
            if (!hasEnclosingInstance(cls.outer, scope)) {
                a.error(n, "non-static variable this cannot be referenced from a static context");
            }
        }
        if (cls.isLocal && cls.hasOuterThis && scope.fn.isStatic) {
            cls.hasOuterThis = !scope.fn.isStatic;
        }
        if (n.anon != null) return anonymous(n, t, cls, expected, scope, isDiamond);
        var site = (ClassType) t;
        Map<TypeVar, Type> classMap;
        List<InferVar> classVars = List.of();
        if (isDiamond) {
            classMap = new HashMap<>();
            var vars = new ArrayList<InferVar>();
            for (var tv : cls.typeParams) {
                var iv = newVar(tv, classMap);
                classMap.put(tv, iv);
                vars.add(iv);
            }
            classVars = vars;
            site = new ClassType(cls, new ArrayList<>(vars));
        } else {
            classMap = Types.siteBindings(site);
        }
        var args = args(n.args, scope);
        var cands = new ArrayList<Cand>();
        for (var ctor : cls.ctors) cands.add(new Cand(ctor, site.isRaw() ? Map.of() : classMap, site.isRaw()));
        var r = resolve(cands, args, List.of(), n, cls.name, true, scope);
        if (r == null) return Type.UNKNOWN;
        n.ctor = r.m;
        n.varargsCall = r.varargs;
        if (r.m.has(Sym.PRIVATE) && !samePrivateScope(r.m.owner, scope.fn.cls)) {
            a.error(n, JavaAttr.showSig(r.m) + " has private access in " + cls.name);
        }
        if (isDiamond && expected != null && !expected.isUnknown()) {
            types.isSubtype(site, expected);
        }
        complete(r, args, scope);
        if (!deferred) solveAll(session, false);
        n.ordered = ordered(r, args);
        for (var th : r.m.throwsList) a.stmts.thrown(Types.subst(th, r.map), n, scope.fn);
        return site;
    }

    private boolean hasEnclosingInstance(ClassSym outer, Scope scope) {
        var fn = scope.fn;
        var isStatic = fn.isStatic;
        for (var c = fn.cls; c != null; c = c.outer) {
            if (types.isSubclass(c, outer)) return !isStatic;
            if (!c.hasOuterThis) isStatic = true;
        }
        return false;
    }

    private Type anonymous(Ast.New n, Type t, ClassSym base, @Nullable Type expected, Scope scope, boolean isDiamond) {
        var cd = n.anon;
        if (cd == null) return t;
        var fn = scope.fn;
        if (isDiamond && expected instanceof ClassType et && et.sym == base) {
            var args = new ArrayList<Type>();
            for (var arg : et.args) args.add(types.upperBound(arg) instanceof ClassType || types.upperBound(arg) instanceof TypeVar ? types.upperBound(arg) : types.objectType());
            t = new ClassType(base, args);
        } else if (isDiamond) {
            var args = new ArrayList<Type>();
            for (var ignored : base.typeParams) args.add(types.objectType());
            t = new ClassType(base, args);
        }
        var sym = a.enterClass(cd, fn.cls, fn.info);
        sym.hasOuterThis = !fn.isStatic;
        if (base.isInterface()) {
            sym.superclass = types.objectType();
            sym.interfaces.add(t);
        } else {
            sym.superclass = t;
        }
        a.stmts.declScopes.put(sym, scope);
        var args = args(n.args, scope);
        if (base.isInterface()) {
            if (!n.args.isEmpty()) a.error(n, "anonymous class implements interface; cannot have arguments");
        } else {
            var cands = new ArrayList<Cand>();
            var map = Types.siteBindings(t);
            for (var ctor : base.ctors) cands.add(new Cand(ctor, map, false));
            var r = resolve(cands, args, List.of(), n, base.name, true, scope);
            if (r != null) {
                n.ctor = r.m;
                n.varargsCall = r.varargs;
                complete(r, args, scope);
                n.ordered = ordered(r, args);
            }
        }
        sym.headerDone = true;
        a.stmts.finishLocalClass(sym);
        return new ClassType(sym, List.of());
    }

    void attribEnumConstant(ClassSym c, Ast.EnumConstant ec, Scope scope) {
        var args = args(ec.args, scope);
        var cands = new ArrayList<Cand>();
        for (var ctor : c.ctors) cands.add(new Cand(ctor, Map.of(), false));
        var old = push();
        try {
            var r = resolve(cands, args, List.of(), ec, c.name, true, scope);
            if (r != null) {
                ec.ctor = r.m;
                ec.varargsCall = r.varargs;
                complete(r, args, scope);
                ec.ordered = ordered(r, args);
            }
        } finally {
            pop(old);
        }
        if (ec.body != null) {
            var fn = scope.fn;
            var sym = a.enterClass(ec.body, c, fn.info);
            sym.superclass = new ClassType(c, List.of());
            sym.hasOuterThis = false;
            sym.flags |= Sym.STATIC;
            sym.binaryName = c.binaryName + "$" + c.anonCount;
            a.stmts.declScopes.put(sym, scope);
            sym.headerDone = true;
            a.stmts.finishLocalClass(sym);
        }
    }

    void attribCtorCall(Ast.CtorCall cc, Scope scope) {
        var fn = scope.fn;
        var c = fn.cls;
        var old = push();
        try {
            var args = args(cc.args, scope);
            ClassSym target;
            Map<TypeVar, Type> map;
            if (cc.isSuper) {
                if (c.isEnum()) {
                    a.error(cc, "call to super not allowed in enum constructor");
                    return;
                }
                var sc = c.superclass;
                if (!(sc instanceof ClassType sct)) return;
                target = sct.sym;
                map = Types.siteBindings(sct);
            } else {
                target = c;
                map = Map.of();
            }
            var cands = new ArrayList<Cand>();
            for (var ctor : target.ctors) cands.add(new Cand(ctor, map, false));
            var r = resolve(cands, args, List.of(), cc, target.name, true, scope);
            if (r == null) return;
            cc.ctor = r.m;
            cc.varargsCall = r.varargs;
            complete(r, args, scope);
            cc.ordered = ordered(r, args);
            for (var th : r.m.throwsList) a.stmts.thrown(Types.subst(th, r.map), cc, fn);
            if (!cc.isSuper && r.m == fn.method) a.error(cc, "recursive constructor invocation");
        } finally {
            pop(old);
        }
    }

    static final class Cand {
        final MethodSym m;
        final Map<TypeVar, Type> site;
        final boolean raw;

        Cand(MethodSym m, Map<TypeVar, Type> site, boolean raw) {
            this.m = m;
            this.site = site;
            this.raw = raw;
        }
    }

    List<Cand> findMethods(Type site, String name) {
        site = types.captureUpper(types.upperBound(Type.resolve(site)));
        var out = new ArrayList<Cand>();
        if (site instanceof TypeVar tv) {
            for (var b : tv.bounds) out.addAll(findMethods(b, name));
            if (tv.bounds.isEmpty()) out.addAll(findMethods(types.objectType(), name));
            return dedupe(out);
        }
        if (site instanceof Type.ArrayType) {
            for (var m : a.objectSym.methodsNamed(name)) out.add(new Cand(m, Map.of(), false));
            return out;
        }
        if (!(site instanceof ClassType ct)) return out;
        for (var st : types.allSupertypes(ct)) {
            for (var m : st.sym.methodsNamed(name)) {
                var raw = st.isRaw() && !m.isStatic();
                out.add(new Cand(m, raw || m.isStatic() ? Map.of() : Types.siteBindings(st), raw));
            }
        }
        if (ct.sym.isInterface()) {
            for (var m : a.objectSym.methodsNamed(name)) out.add(new Cand(m, Map.of(), false));
        }
        return dedupe(out);
    }

    private List<Cand> dedupe(List<Cand> list) {
        var out = new ArrayList<Cand>();
        for (var c : list) {
            var hidden = false;
            for (var o : out) {
                if (o.m == c.m) {
                    hidden = true;
                    break;
                }
                if (o.m.params.size() == c.m.params.size() && o.m.isStatic() == c.m.isStatic() && overrides(o, c)) {
                    if (o.m.isAbstract() && !c.m.isAbstract() && !c.m.owner.isInterface()) {
                        continue;
                    }
                    hidden = true;
                    break;
                }
            }
            if (!hidden) out.add(c);
        }
        return out;
    }

    private boolean overrides(Cand sub, Cand sup) {
        for (var i = 0; i < sub.m.params.size(); i++) {
            var x = types.erasure(Types.subst(sub.m.params.get(i), sub.site));
            var y = types.erasure(Types.subst(sup.m.params.get(i), sup.site));
            if (!Type.same(x, y)) return false;
        }
        return true;
    }

    static final class ArgInfo {
        final Expr e;
        Type type = Type.UNKNOWN;
        boolean pending;
        int arity = -1;
        boolean explicitParams;
        final List<Type> paramTypes = new ArrayList<>();
        boolean exprBody;
        boolean statementExpr;
        boolean voidCompatible;
        boolean valueCompatible;
        boolean methodRef;
        @Nullable Type bodyType;

        ArgInfo(Expr e) {
            this.e = e;
        }
    }

    List<ArgInfo> args(List<Ast.Arg> args, Scope scope) {
        var out = new ArrayList<ArgInfo>(args.size());
        for (var arg : args) {
            var info = new ArgInfo(arg.expr);
            argInfo(info, arg.expr, scope);
            out.add(info);
        }
        return out;
    }

    private void argInfo(ArgInfo info, Expr e, Scope scope) {
        if (e instanceof Ast.Lambda lam) {
            info.pending = true;
            info.arity = lam.params.size();
            info.explicitParams = lam.explicitTypes || lam.params.isEmpty();
            if (lam.explicitTypes) {
                for (var p : lam.params) {
                    info.paramTypes.add(p.typeNode == null ? Type.UNKNOWN : a.resolveType(p.typeNode, a.stmts.typeCtx(scope)));
                }
            }
            var body = lam.exprBody;
            if (body != null) {
                info.exprBody = true;
                info.statementExpr = body instanceof Ast.Assign || body instanceof Ast.IncDec || body instanceof Ast.Call || body instanceof Ast.New;
                info.voidCompatible = info.statementExpr && !body.parens;
                info.valueCompatible = true;
            } else if (lam.blockBody != null) {
                var hasValueReturn = JavaFlow.returnsValue(lam.blockBody);
                var hasVoidReturn = JavaFlow.returnsVoid(lam.blockBody);
                var completes = JavaFlow.canCompleteNormally(lam.blockBody);
                info.voidCompatible = !hasValueReturn;
                info.valueCompatible = !hasVoidReturn && !completes;
            }
            return;
        }
        if (e instanceof Ast.MethodRef mr) {
            info.pending = true;
            info.methodRef = true;
            refSite(mr, scope);
            return;
        }
        if (e instanceof Ast.Cond c && (isFn(c.a) || isFn(c.b))) {
            info.pending = true;
            info.arity = -2;
            return;
        }
        if (e instanceof Ast.Call || e instanceof Ast.New) {
            info.type = attribDeferred(e, scope);
            return;
        }
        info.type = attrib(e, null, scope);
    }

    private static boolean isFn(Expr e) {
        return e instanceof Ast.Lambda || e instanceof Ast.MethodRef;
    }

    private Type attribDeferred(Expr e, Scope scope) {
        Type t;
        if (e instanceof Ast.Call c) {
            t = call(c, null, scope, true);
        } else if (e instanceof Ast.New n) {
            t = newObj(n, null, scope, true);
        } else {
            t = attrib0(e, null, scope);
        }
        e.type = t;
        return t;
    }

    private final Map<Ast.MethodRef, Type> refSites = new IdentityHashMap<>();
    private final Map<Ast.MethodRef, Boolean> refIsType = new IdentityHashMap<>();

    private Type refSite(Ast.MethodRef mr, Scope scope) {
        var known = refSites.get(mr);
        if (known != null) return known;
        Type site;
        var isType = false;
        if (mr.typeTarget != null) {
            site = a.resolveType(mr.typeTarget, a.stmts.typeCtx(scope));
            isType = true;
        } else if (mr.targetExpr instanceof Ast.Super sup) {
            site = scope.fn.cls.superclass == null ? types.objectType() : scope.fn.cls.superclass;
            sup.type = site;
            scope.fn.info.usesThis = true;
        } else if (mr.targetExpr != null) {
            var tt = attrib(mr.targetExpr, null, scope);
            if (tt instanceof Type.TypeName tn) {
                site = tn.of;
                isType = true;
            } else {
                site = tt;
            }
        } else {
            site = Type.UNKNOWN;
        }
        refSites.put(mr, site);
        refIsType.put(mr, isType);
        return site;
    }

    private boolean refFitsArity(Ast.MethodRef mr, int n) {
        var site = refSites.get(mr);
        if (site == null || site.isUnknown()) return true;
        var isType = Boolean.TRUE.equals(refIsType.get(mr));
        if (mr.name.equals("new")) {
            if (site instanceof Type.ArrayType) return n == 1;
            var c = site.classSym();
            if (c == null) return true;
            for (var ctor : c.ctors) {
                if (ctor.params.size() == n || ctor.varargs && n >= ctor.params.size() - 1) return true;
            }
            return false;
        }
        for (var cand : findMethods(site, mr.name)) {
            var m = cand.m;
            var k = m.params.size();
            if (isType) {
                if (m.isStatic() && (k == n || m.varargs && n >= k - 1)) return true;
                if (!m.isStatic() && (k == n - 1 || m.varargs && n - 1 >= k - 1)) return true;
            } else if (k == n || m.varargs && n >= k - 1) {
                return true;
            }
        }
        return false;
    }

    static final class Resolved {
        final MethodSym m;
        final Map<TypeVar, Type> map;
        final List<Type> formals;
        final boolean varargs;
        final List<InferVar> vars;

        Resolved(MethodSym m, Map<TypeVar, Type> map, List<Type> formals, boolean varargs, List<InferVar> vars) {
            this.m = m;
            this.map = map;
            this.formals = formals;
            this.varargs = varargs;
            this.vars = vars;
        }
    }

    private Type call(Ast.Call c, @Nullable Type expected, Scope scope, boolean deferred) {
        var fn = scope.fn;
        var explicit = new ArrayList<Type>();
        for (var tn : c.typeArgs) explicit.add(a.resolveType(tn, a.stmts.typeCtx(scope)));
        List<Cand> cands;
        Type site = null;
        var isSuper = false;
        var isStaticSite = false;
        var target = c.target;
        String where;
        if (target == null) {
            cands = List.of();
            var levels = 0;
            var isStatic = fn.isStatic;
            ClassSym found = null;
            for (var cl = fn.cls; cl != null; cl = cl.outer) {
                var list = findMethods(new ClassType(cl, new ArrayList<>(cl.typeParams)), c.name);
                if (!list.isEmpty()) {
                    cands = list;
                    found = cl;
                    break;
                }
                if (!cl.hasOuterThis) isStatic = true;
                levels++;
            }
            if (found == null) {
                var imported = staticImportMethods(c.name);
                if (!imported.isEmpty()) {
                    cands = imported;
                    isStaticSite = true;
                } else {
                    var args = args(c.args, scope);
                    a.errorAt(c.line, c.col, c.col + c.name.length(), "cannot find symbol\n  symbol:   method " + c.name + "(" + showArgTypes(args) + ")" + locationOf(scope));
                    return Type.UNKNOWN;
                }
            }
            c.outerLevels = levels;
            where = found == null ? "" : JavaAttr.kindName(found) + " " + found.name;
            var args = args(c.args, scope);
            var r = resolve(cands, args, explicit, c, c.name, false, scope);
            if (r == null) return Type.UNKNOWN;
            if (!r.m.isStatic() && (isStatic || isStaticSite)) {
                a.errorAt(c.line, c.col, c.col + c.name.length(), "non-static method " + JavaAttr.showSig(r.m) + " cannot be referenced from a static context");
            }
            if (!r.m.isStatic()) fn.info.usesThis = true;
            return finishCall(c, r, args, expected, scope, deferred, null);
        }
        if (target instanceof Ast.Super sup) {
            if (fn.isStatic) {
                a.error(sup, "non-static variable super cannot be referenced from a static context");
                return Type.UNKNOWN;
            }
            isSuper = true;
            fn.info.usesThis = true;
            if (sup.qualifier != null) {
                var iface = a.findClass(sup.qualifier, a.stmts.typeCtx(scope));
                if (iface == null) {
                    a.error(sup, "cannot find symbol\n  symbol: class " + sup.qualifier);
                    return Type.UNKNOWN;
                }
                site = new ClassType(iface, List.of());
                for (var it : fn.cls.interfaces) {
                    if (it.classSym() == iface) site = it;
                }
            } else {
                site = fn.cls.superclass == null ? types.objectType() : fn.cls.superclass;
            }
            sup.type = site;
            cands = findMethods(site, c.name);
        } else {
            var tt = attrib(target, null, scope);
            if (tt instanceof Type.PackageName) {
                a.error(target, "cannot find symbol\n  symbol: class " + ((Type.PackageName) tt).name);
                return Type.UNKNOWN;
            }
            if (tt instanceof Type.TypeName tn) {
                site = tn.of;
                isStaticSite = true;
            } else {
                site = tt;
            }
            if (site.isUnknown()) {
                for (var arg : c.args) attrib(arg.expr, null, scope);
                return Type.UNKNOWN;
            }
            if (site.isPrim()) {
                a.errorAt(selectLine(c), selectCol(c), selectCol(c) + 1, JavaAttr.show(site) + " cannot be dereferenced");
                for (var arg : c.args) attrib(arg.expr, null, scope);
                return Type.UNKNOWN;
            }
            cands = findMethods(site, c.name);
        }
        var args = args(c.args, scope);
        if (cands.isEmpty()) {
            var loc = target instanceof Ast.Super ? "class " + JavaAttr.show(site) : isStaticSite ? kindOf(site) + " " + JavaAttr.show(site) : describeSite(target, site);
            a.errorAt(selectLine(c), selectCol(c), selectCol(c) + 1, "cannot find symbol\n  symbol:   method " + c.name + "(" + showArgTypes(args) + ")\n  location: " + loc);
            return Type.UNKNOWN;
        }
        var r = resolve(cands, args, explicit, c, c.name, false, scope);
        if (r == null) return Type.UNKNOWN;
        if (isStaticSite && !r.m.isStatic()) {
            a.errorAt(selectLine(c), selectCol(c), selectCol(c) + 1, "non-static method " + JavaAttr.showSig(r.m) + " cannot be referenced from a static context");
        }
        var superCls = isSuper ? Type.resolve(site).classSym() : null;
        if (isSuper && r.m.isAbstract() && !(superCls != null && superCls.library && !superCls.isInterface() && !superCls.has(Sym.ABSTRACT))) {
            a.error(c, "abstract method " + JavaAttr.showSig(r.m) + " in " + JavaAttr.kindName(r.m.owner) + " " + r.m.owner.name + " cannot be accessed directly");
        }
        if (r.m.has(Sym.PRIVATE) && !samePrivateScope(r.m.owner, fn.cls)) {
            a.errorAt(selectLine(c), selectCol(c), selectCol(c) + 1, c.name + "(" + JavaAttr.showArgs(r.m.params) + ") has private access in " + r.m.owner.name);
        }
        if (r.m.has(Sym.PROTECTED) && r.m.owner.library && !types.isSubclass(fn.cls, r.m.owner) && !(site instanceof Type.ArrayType)) {
            a.errorAt(selectLine(c), selectCol(c), selectCol(c) + 1, JavaAttr.showSig(r.m) + " has protected access in " + r.m.owner.name);
        }
        return finishCall(c, r, args, expected, scope, deferred, site);
    }

    private String kindOf(Type t) {
        var c = Type.resolve(t).classSym();
        return c == null ? "class" : JavaAttr.kindName(c);
    }

    private static int selectCol(Ast.Call c) {
        if (c.nameLine > 0) return c.nameCol;
        var t = c.target;
        if (t != null && t.endLine == c.line) return t.endCol;
        return c.col;
    }

    private static int selectLine(Ast.Call c) {
        if (c.nameLine > 0) return c.nameLine;
        var t = c.target;
        if (t != null) return t.endLine;
        return c.line;
    }

    private List<Cand> staticImportMethods(String name) {
        var out = new ArrayList<Cand>();
        var list = a.staticImports.get(name);
        if (list != null) {
            for (var c : list) {
                for (var m : c.methodsNamed(name)) {
                    if (m.isStatic()) out.add(new Cand(m, Map.of(), false));
                }
            }
        }
        if (out.isEmpty()) {
            for (var c : a.staticWildcards) {
                for (var m : c.methodsNamed(name)) {
                    if (m.isStatic()) out.add(new Cand(m, Map.of(), false));
                }
            }
        }
        return out;
    }

    private Type finishCall(Ast.Call c, Resolved r, List<ArgInfo> args, @Nullable Type expected, Scope scope, boolean deferred, @Nullable Type site) {
        c.method = r.m;
        c.varargsCall = r.varargs;
        var ret = Types.subst(r.m.ret, r.map);
        if (r.m.name.equals("getClass") && r.m.params.isEmpty() && r.m.owner == a.objectSym) {
            var recv = site == null ? new ClassType(scope.fn.cls, List.of()) : site;
            ret = new ClassType(a.lib.cls("java.lang.Class"), List.of(new Type.Wildcard(1, types.erasure(recv))));
        }
        if (r.m.ret instanceof Type.ArrayType && r.m.name.equals("clone") && site instanceof Type.ArrayType) ret = site;
        if (r.m.name.equals("clone") && r.m.owner == a.objectSym && site instanceof Type.ArrayType) ret = site;
        if (expected != null && !expected.isUnknown() && !r.vars.isEmpty()) {
            var rr = Type.resolve(ret);
            if (expected.isPrim()) {
                if (rr instanceof InferVar iv && iv.solved == null) iv.lower.add(box(expected));
            } else if (!rr.isPrim() && !rr.isVoid()) {
                types.isSubtype(rr, expected);
            }
        }
        complete(r, args, scope);
        if (!deferred) solveAll(session, false);
        c.ordered = ordered(r, args);
        var arrayClone = r.m.name.equals("clone") && r.m.owner == a.objectSym && site instanceof Type.ArrayType;
        if (!arrayClone) {
            for (var th : r.m.throwsList) a.stmts.thrown(Types.subst(th, r.map), c, scope.fn);
        }
        if (r.m.ret.isVoid()) return Type.VOID;
        var result = types.captureUpper(types.upperBound(Type.resolve(ret)));
        if (r.vars.isEmpty() && result instanceof ClassType ct && ct.args.isEmpty() && !ct.sym.typeParams.isEmpty() && !isRawSite(r)) return result;
        return deferred ? ret : result;
    }

    private static boolean isRawSite(Resolved r) {
        return false;
    }

    private String showArgTypes(List<ArgInfo> args) {
        var sb = new StringBuilder();
        for (var i = 0; i < args.size(); i++) {
            if (i > 0) sb.append(',');
            var arg = args.get(i);
            if (arg.pending) {
                sb.append(arg.methodRef ? "method reference" : "(" + ")->{ }");
                if (arg.e instanceof Ast.Lambda lam) {
                    sb.setLength(sb.length() - ("(" + ")->{ }").length());
                    sb.append(lambdaDesc(lam));
                }
            } else {
                sb.append(JavaAttr.show(deep(arg.type)));
            }
        }
        return sb.toString();
    }

    private static String lambdaDesc(Ast.Lambda lam) {
        var sb = new StringBuilder("(");
        for (var i = 0; i < lam.params.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(lam.params.get(i).name);
        }
        sb.append(")->");
        sb.append(lam.blockBody != null ? "{ }" : "...");
        return sb.toString();
    }

    private static final class Trial {
        final Cand cand;
        final Map<TypeVar, Type> map;
        final List<Type> formals;
        final List<InferVar> vars;
        boolean ok;
        @Nullable String reason;
        int badArg = -1;
        @Nullable String detail;

        Trial(Cand cand, Map<TypeVar, Type> map, List<Type> formals, List<InferVar> vars) {
            this.cand = cand;
            this.map = map;
            this.formals = formals;
            this.vars = vars;
        }
    }

    private @Nullable Resolved resolve(List<Cand> cands, List<ArgInfo> args, List<Type> explicit, Ast.Node at, String name, boolean isCtor, Scope scope) {
        for (var arg : args) {
            if (!arg.pending && Type.resolve(arg.type).isUnknown()) return null;
        }
        var snapshot = snapshot(args);
        Trial best = null;
        var bestPhase = 0;
        for (var phase = 1; phase <= 3 && best == null; phase++) {
            var ok = new ArrayList<Trial>();
            for (var cand : cands) {
                if (phase == 3 && !cand.m.varargs) continue;
                var tr = trial(cand, args, explicit, phase);
                restore(snapshot);
                if (tr.ok) ok.add(tr);
            }
            if (ok.isEmpty()) continue;
            best = mostSpecific(ok, args, phase);
            if (best == null) {
                var x = ok.get(0);
                var y = ok.get(1);
                a.errorAt(at.line, at.col, at.col + 1, "reference to " + name + " is ambiguous\n  both " + describe(x.cand.m) + " and " + describe(y.cand.m) + " match");
                best = x;
            }
            bestPhase = phase;
        }
        if (best == null) {
            reportInapplicable(cands, args, at, name, isCtor);
            return null;
        }
        var real = trial(best.cand, args, explicit, bestPhase);
        session.vars.addAll(real.vars);
        return new Resolved(real.cand.m, real.map, real.formals, bestPhase == 3, real.vars);
    }

    private String describe(MethodSym m) {
        if (m.isCtor) return "constructor " + JavaAttr.showSig(m) + " in " + m.owner.name;
        return "method " + JavaAttr.showSig(m) + " in " + m.owner.name;
    }

    private void reportInapplicable(List<Cand> cands, List<ArgInfo> args, Ast.Node at, String name, boolean isCtor) {
        var line = at.line;
        var col = at.col;
        if (at instanceof Ast.Call c && c.target != null) {
            line = selectLine(c);
            col = selectCol(c);
        }
        var found = args.isEmpty() ? "no arguments" : showArgTypes(args);
        var visible = new ArrayList<Cand>();
        for (var c : cands) {
            var tr = trial(c, args, List.of(), c.m.varargs ? 3 : 2);
            if (tr.reason == null || !tr.reason.equals("actual and formal argument lists differ in length")) visible.add(c);
        }
        if (visible.isEmpty()) visible.addAll(cands);
        if (visible.size() == 1) {
            var m = visible.get(0).m;
            var tr = trial(visible.get(0), args, List.of(), m.varargs ? 3 : 2);
            var reason = tr.reason == null ? "argument mismatch" : tr.reason;
            if (tr.badArg >= 0 && tr.detail != null && !(m.varargs && tr.badArg >= m.params.size() - 1)) {
                a.error(args.get(tr.badArg).e, "incompatible types: " + tr.detail);
                return;
            }
            var head = isCtor ? "constructor " + m.owner.name + " in " + JavaAttr.kindName(m.owner) + " " + m.owner.name
                : "method " + m.name + " in " + JavaAttr.kindName(m.owner) + " " + m.owner.name + JavaAttr.typeParamSuffix(m.owner);
            a.errorAt(line, col, col + 1, head + " cannot be applied to given types;\n  required: " + JavaStmts.required(m) + "\n  found:    " + found + "\n  reason: " + reason);
            return;
        }
        var sb = new StringBuilder("no suitable " + (isCtor ? "constructor" : "method") + " found for " + name + "(" + (args.isEmpty() ? "" : showArgTypes(args)) + ")");
        for (var c : visible) {
            var tr = trial(c, args, List.of(), c.m.varargs ? 3 : 2);
            sb.append("\n    ").append(isCtor ? "constructor " : "method ").append(c.m.owner.name).append('.').append(JavaAttr.showSig(c.m)).append(" is not applicable");
            sb.append("\n      (").append(tr.reason == null ? "argument mismatch" : tr.reason).append(')');
        }
        a.errorAt(line, col, col + 1, sb.toString());
    }

    private Trial trial(Cand cand, List<ArgInfo> args, List<Type> explicit, int phase) {
        var m = cand.m;
        var map = new HashMap<TypeVar, Type>(cand.site);
        var vars = new ArrayList<InferVar>();
        if (!m.typeParams.isEmpty()) {
            if (!explicit.isEmpty() && explicit.size() == m.typeParams.size()) {
                for (var i = 0; i < explicit.size(); i++) map.put(m.typeParams.get(i), explicit.get(i));
            } else if (!cand.raw) {
                for (var tv : m.typeParams) {
                    var iv = new InferVar(tv);
                    map.put(tv, iv);
                    vars.add(iv);
                }
                for (var iv : vars) {
                    for (var b : iv.of.bounds) {
                        var sb = Types.subst(b, map);
                        if (!(sb instanceof ClassType bc && bc.sym == a.objectSym)) iv.upper.add(sb);
                    }
                }
            }
        }
        var formals = new ArrayList<Type>();
        var n = m.params.size();
        for (var i = 0; i < n; i++) {
            var p = m.params.get(i);
            formals.add(cand.raw ? types.erasure(p) : Types.subst(p, map));
        }
        var tr = new Trial(cand, map, formals, vars);
        if (phase < 3 && args.size() != n || phase == 3 && args.size() < n - 1) {
            tr.reason = "actual and formal argument lists differ in length";
            return tr;
        }
        var expanded = new ArrayList<Type>();
        for (var i = 0; i < args.size(); i++) {
            Type f;
            if (phase == 3 && i >= n - 1) {
                var last = formals.get(n - 1);
                f = last instanceof Type.ArrayType at ? at.elem : Type.UNKNOWN;
            } else {
                f = formals.get(i);
            }
            expanded.add(f);
        }
        for (var i = 0; i < args.size(); i++) {
            var arg = args.get(i);
            var f = expanded.get(i);
            if (arg.pending) {
                var why = shapeMismatch(arg, f);
                if (why != null) {
                    tr.reason = why;
                    if (why.startsWith("argument mismatch; ") && !why.contains("\n")) {
                        tr.badArg = i;
                        tr.detail = why.substring("argument mismatch; ".length());
                    }
                    return tr;
                }
                continue;
            }
            var at = Type.resolve(arg.type);
            if (!compatible(at, f, phase, arg.e)) {
                tr.detail = incompatible(deep(at), deep(f));
                tr.badArg = i;
                tr.reason = (phase == 3 && i >= n - 1 ? "varargs mismatch; " : "argument mismatch; ") + tr.detail;
                return tr;
            }
        }
        tr.ok = true;
        if (phase == 3) {
            tr.formals.clear();
            tr.formals.addAll(expanded);
        }
        return tr;
    }

    private @Nullable String shapeMismatch(ArgInfo arg, Type f) {
        f = Type.resolve(f);
        if (f.isUnknown() || f instanceof InferVar) return null;
        if (f instanceof TypeVar) return null;
        var cls = types.upperBound(f).classSym();
        var sam = cls == null ? null : types.findSam(cls);
        if (sam == null) return "argument mismatch; " + JavaAttr.show(f) + " is not a functional interface";
        if (arg.methodRef) {
            if (arg.e instanceof Ast.MethodRef mr && !refFitsArity(mr, sam.params.size())) {
                return "argument mismatch; invalid method reference";
            }
            return null;
        }
        if (arg.arity == -2) return null;
        if (arg.arity != sam.params.size()) return "argument mismatch; incompatible parameter types in lambda expression";
        var ft = types.samType(f);
        if (ft == null) return null;
        if (arg.explicitParams && !arg.paramTypes.isEmpty()) {
            for (var i = 0; i < arg.paramTypes.size() && i < ft.params.size(); i++) {
                var pt = Type.resolve(ft.params.get(i));
                if (pt instanceof InferVar || containsOpen(pt)) continue;
                if (!Type.same(types.erasure(pt), types.erasure(arg.paramTypes.get(i))) && !arg.paramTypes.get(i).isUnknown()) {
                    return "argument mismatch; incompatible parameter types in lambda expression";
                }
            }
        }
        var ret = Type.resolve(ft.ret);
        if (ret.isVoid()) {
            if (!arg.voidCompatible) return "argument mismatch; bad return type in lambda expression\n          " + (arg.exprBody ? "missing return value" : "unexpected return value");
        } else if (!arg.valueCompatible) {
            return "argument mismatch; bad return type in lambda expression\n          missing return value";
        }
        return null;
    }

    private boolean compatible(Type at, Type f, int phase, Expr e) {
        f = Type.resolve(f);
        if (at.isUnknown() || f.isUnknown()) return true;
        if (at.isVoid()) return false;
        if (at instanceof Type.Prim ap) {
            if (f instanceof Type.Prim fp) return primWidens(ap, fp);
            if (phase == 1) return false;
            return types.isSubtype(box(ap), f);
        }
        if (f instanceof Type.Prim fp) {
            if (phase == 1) return false;
            var u = unboxed(at);
            return u != null && primWidens(u, fp);
        }
        return types.isSubtype(at, f) || isRawCompatible(at, f);
    }

    private @Nullable Trial mostSpecific(List<Trial> ok, List<ArgInfo> args, int phase) {
        if (ok.size() == 1) return ok.get(0);
        var max = new ArrayList<Trial>();
        for (var x : ok) {
            var isMax = true;
            for (var y : ok) {
                if (x == y) continue;
                if (!moreSpecific(x, y, args, phase)) {
                    isMax = false;
                    break;
                }
            }
            if (isMax) max.add(x);
        }
        if (max.size() == 1) return max.get(0);
        if (max.isEmpty()) {
            var concrete = new ArrayList<Trial>();
            for (var x : ok) {
                if (!x.cand.m.isAbstract()) concrete.add(x);
            }
            if (concrete.size() == 1) return concrete.get(0);
            var first = ok.get(0);
            var allSame = true;
            for (var x : ok) {
                if (!sameSig(x, first)) allSame = false;
            }
            if (allSame) return concrete.isEmpty() ? first : concrete.get(0);
            return null;
        }
        var first = max.get(0);
        for (var x : max) {
            if (!x.cand.m.isAbstract()) return x;
        }
        return first;
    }

    private boolean sameSig(Trial x, Trial y) {
        if (x.formals.size() != y.formals.size()) return false;
        for (var i = 0; i < x.formals.size(); i++) {
            if (!Type.same(types.erasure(x.formals.get(i)), types.erasure(y.formals.get(i)))) return false;
        }
        return true;
    }

    private boolean moreSpecific(Trial x, Trial y, List<ArgInfo> args, int phase) {
        var n = phase == 3 ? Math.max(args.size(), Math.max(x.formals.size(), y.formals.size())) : args.size();
        for (var i = 0; i < n; i++) {
            var fx = formalAt(x, i, phase);
            var fy = formalAt(y, i, phase);
            fx = solvedOrBound(fx);
            fy = solvedOrBound(fy);
            if (i < args.size() && args.get(i).pending) {
                if (!fnMoreSpecific(fx, fy, args.get(i))) return false;
                continue;
            }
            if (!subtypeForSpecificity(fx, fy)) return false;
        }
        if (phase == 3 && x.formals.size() != y.formals.size() && args.size() < Math.max(x.formals.size(), y.formals.size())) {
            return x.formals.size() >= y.formals.size();
        }
        return true;
    }

    private Type formalAt(Trial t, int i, int phase) {
        if (i < t.formals.size()) return t.formals.get(i);
        if (t.formals.isEmpty()) return Type.UNKNOWN;
        var last = t.formals.get(t.formals.size() - 1);
        return phase == 3 && last instanceof Type.ArrayType at && t.cand.m.varargs && t.formals.size() == t.cand.m.params.size() ? at.elem : last;
    }

    private Type solvedOrBound(Type t) {
        t = Type.resolve(t);
        if (t instanceof InferVar iv) return iv.of.bounds.isEmpty() ? types.objectType() : types.erasure(iv.of.bounds.get(0));
        return t;
    }

    private boolean subtypeForSpecificity(Type x, Type y) {
        if (x.isUnknown() || y.isUnknown()) return true;
        if (x instanceof Type.Prim px && y instanceof Type.Prim py) return primWidens(px, py);
        if (x.isPrim() != y.isPrim()) return false;
        return types.isSubtype(types.erasure(x), types.erasure(y));
    }

    private boolean fnMoreSpecific(Type fx, Type fy, ArgInfo arg) {
        if (fx.isUnknown() || fy.isUnknown()) return true;
        if (types.isSubtype(types.erasure(fx), types.erasure(fy))) return true;
        var sx = types.samType(fx);
        var sy = types.samType(fy);
        if (sx == null || sy == null) return false;
        var rx = Type.resolve(sx.ret);
        var ry = Type.resolve(sy.ret);
        if (ry.isVoid()) return true;
        if (rx.isVoid()) return false;
        if (rx.isPrim() && !ry.isPrim()) return true;
        if (!rx.isPrim() && ry.isPrim()) return false;
        return types.isSubtype(types.erasure(rx), types.erasure(ry));
    }

    private List<Object[]> snapshot(List<ArgInfo> args) {
        var out = new ArrayList<Object[]>();
        var seen = new IdentityHashMap<InferVar, Boolean>();
        for (var arg : args) collectVars(arg.type, seen);
        for (var iv : seen.keySet()) out.add(new Object[]{ iv, iv.eq.size(), iv.lower.size(), iv.upper.size() });
        return out;
    }

    private void restore(List<Object[]> snap) {
        for (var s : snap) {
            var iv = (InferVar) s[0];
            truncate(iv.eq, (Integer) s[1]);
            truncate(iv.lower, (Integer) s[2]);
            truncate(iv.upper, (Integer) s[3]);
        }
    }

    private static void truncate(List<Type> list, int size) {
        while (list.size() > size) list.remove(list.size() - 1);
    }

    private void collectVars(Type t, Map<InferVar, Boolean> out) {
        collectVars(t, out, 0);
    }

    private void collectVars(Type t, Map<InferVar, Boolean> out, int depth) {
        if (depth > 32) return;
        if (t instanceof InferVar iv) {
            if (iv.solved != null) {
                collectVars(iv.solved, out, depth + 1);
                return;
            }
            if (out.put(iv, Boolean.TRUE) != null) return;
            for (var b : iv.eq) collectVars(b, out, depth + 1);
            for (var b : iv.lower) collectVars(b, out, depth + 1);
            for (var b : iv.upper) collectVars(b, out, depth + 1);
            return;
        }
        if (t instanceof ClassType ct) {
            for (var x : ct.args) collectVars(x, out, depth + 1);
        } else if (t instanceof Type.ArrayType at) {
            collectVars(at.elem, out, depth + 1);
        } else if (t instanceof Type.Wildcard w) {
            collectVars(w.bound, out, depth + 1);
        }
    }

    private void complete(Resolved r, List<ArgInfo> args, Scope scope) {
        for (var i = 0; i < args.size(); i++) {
            var arg = args.get(i);
            var f = i < r.formals.size() ? r.formals.get(i) : Type.UNKNOWN;
            if (arg.pending) {
                session.pending.add(new Pending(arg.e, f, scope));
                continue;
            }
            var at = Type.resolve(arg.type);
            if (at instanceof Type.Prim ap && !(Type.resolve(f) instanceof Type.Prim)) {
                types.isSubtype(box(ap), f);
            } else if (at instanceof Type.Prim || !(Type.resolve(f) instanceof Type.Prim)) {
                types.isSubtype(at, f);
            }
            arg.e.target = f;
        }
        solveAll(session, false);
    }

    private List<@Nullable Expr> ordered(Resolved r, List<ArgInfo> args) {
        var out = new ArrayList<@Nullable Expr>();
        for (var arg : args) out.add(arg.e);
        return out;
    }

    InferVar newVar(TypeVar tv, Map<TypeVar, Type> map) {
        var iv = new InferVar(tv);
        session.vars.add(iv);
        return iv;
    }

    void solveAll(Session s, boolean force) {
        for (var round = 0; round < 64; round++) {
            var progress = false;
            for (var iv : new ArrayList<>(s.vars)) {
                if (iv.solved == null && trySolve(iv, false)) progress = true;
            }
            for (var p : new ArrayList<>(s.pending)) {
                if (p.done) continue;
                if (!containsOpenInParams(p.target)) {
                    p.done = true;
                    attribPending(p);
                    progress = true;
                }
            }
            if (progress) continue;
            if (exactRefConstraints(s)) continue;
            if (!force) return;
            var any = false;
            for (var iv : s.vars) {
                if (iv.solved == null) {
                    trySolve(iv, true);
                    any = true;
                    break;
                }
            }
            if (!any) {
                var left = false;
                for (var p : s.pending) {
                    if (!p.done) {
                        p.done = true;
                        attribPending(p);
                        left = true;
                    }
                }
                if (!left) return;
            }
        }
    }

    private boolean exactRefConstraints(Session s) {
        var progress = false;
        for (var p : s.pending) {
            if (p.done) continue;
            var target = deep(p.target);
            var ft = types.samType(target);
            if (ft == null) continue;
            if (p.fn instanceof Ast.Lambda lam && lam.explicitTypes) {
                for (var i = 0; i < lam.params.size() && i < ft.params.size(); i++) {
                    var tn = lam.params.get(i).typeNode;
                    if (tn == null) continue;
                    var pt = Type.resolve(ft.params.get(i));
                    if (pt instanceof InferVar iv && iv.solved == null) {
                        iv.eq.add(a.resolveType(tn, a.stmts.typeCtx(p.scope)));
                        progress = true;
                    }
                }
                continue;
            }
            if (!(p.fn instanceof Ast.MethodRef mr) || mr.name.equals("new")) continue;
            var site = refSites.get(mr);
            if (site == null || site.isUnknown()) continue;
            var cands = findMethods(site, mr.name);
            if (cands.size() != 1) continue;
            var m = cands.get(0).m;
            if (m.varargs || !m.typeParams.isEmpty()) continue;
            var isType = Boolean.TRUE.equals(refIsType.get(mr));
            var offset = isType && !m.isStatic() ? 1 : 0;
            if (ft.params.size() != m.params.size() + offset) continue;
            if (offset == 1) {
                var pt = Type.resolve(ft.params.get(0));
                if (pt instanceof InferVar iv && iv.solved == null) {
                    iv.eq.add(types.erasure(site) instanceof ClassType ? site : types.erasure(site));
                    progress = true;
                }
            }
            for (var i = 0; i < m.params.size(); i++) {
                var pt = Type.resolve(ft.params.get(i + offset));
                if (pt instanceof InferVar iv && iv.solved == null && !containsOpen(m.params.get(i))) {
                    var mp = Types.subst(m.params.get(i), cands.get(0).site);
                    if (!containsOpen(mp) && !(mp instanceof TypeVar)) {
                        iv.eq.add(mp.isPrim() ? box(mp) : mp);
                        progress = true;
                    }
                }
            }
        }
        return progress;
    }

    private boolean trySolve(InferVar iv, boolean force) {
        if (iv.solved != null) return true;
        for (var b : iv.eq) {
            var p = deep(b);
            if (isProper(p) && !p.isUnknown() && !(p instanceof Type.Wildcard)) {
                iv.solved = p.isPrim() ? box(p) : p;
                return true;
            }
        }
        Type low = null;
        for (var b : iv.lower) {
            var p = deep(b);
            if (!isProper(p) || p.isUnknown()) continue;
            if (p == Type.NULL) continue;
            if (p.isPrim()) p = box(p);
            low = low == null ? p : types.lub(low, p);
        }
        if (low != null) {
            iv.solved = low;
            return true;
        }
        if (!force) return false;
        for (var b : iv.upper) {
            var p = deep(b);
            if (isProper(p) && !p.isUnknown() && !(p instanceof ClassType ct && ct.sym == a.objectSym)) {
                iv.solved = p instanceof Type.Wildcard w ? w.bound : p;
                return true;
            }
        }
        var bound = iv.of.bounds.isEmpty() ? types.objectType() : types.erasure(iv.of.bounds.get(0));
        iv.solved = bound;
        return true;
    }

    Type deep(Type t) {
        return deep(t, 0);
    }

    private Type deep(Type t, int depth) {
        t = Type.resolve(t);
        if (depth > 32) return t;
        if (t instanceof ClassType ct && !ct.args.isEmpty()) {
            var args = new ArrayList<Type>(ct.args.size());
            var changed = false;
            for (var x : ct.args) {
                var d = deep(x, depth + 1);
                if (d != x) changed = true;
                args.add(d);
            }
            return changed ? new ClassType(ct.sym, args) : ct;
        }
        if (t instanceof Type.ArrayType at) {
            var e = deep(at.elem, depth + 1);
            return e == at.elem ? at : new Type.ArrayType(e, at.rank);
        }
        if (t instanceof Type.Wildcard w && w.kind != 0) {
            var b = deep(w.bound, depth + 1);
            return b == w.bound ? w : new Type.Wildcard(w.kind, b);
        }
        return t;
    }

    private static boolean isProper(Type t) {
        return !containsOpen(t);
    }

    static boolean containsOpen(Type t) {
        return containsOpen(t, 0);
    }

    private static boolean containsOpen(Type t, int depth) {
        t = Type.resolve(t);
        if (depth > 32) return false;
        if (t instanceof InferVar) return true;
        if (t instanceof ClassType ct) {
            for (var x : ct.args) {
                if (containsOpen(x, depth + 1)) return true;
            }
        } else if (t instanceof Type.ArrayType at) {
            return containsOpen(at.elem, depth + 1);
        } else if (t instanceof Type.Wildcard w) {
            return containsOpen(w.bound, depth + 1);
        }
        return false;
    }

    private boolean containsOpenInParams(Type target) {
        var t = Type.resolve(target);
        if (t instanceof InferVar) return true;
        var ft = types.samType(t);
        if (ft == null) return false;
        for (var p : ft.params) {
            if (containsOpen(p)) return true;
        }
        return false;
    }

    Type upward(Type t) {
        t = deep(t);
        return t;
    }

    private void attribPending(Pending p) {
        var target = deep(p.target);
        if (p.fn instanceof Ast.Lambda lam) {
            lambda(lam, target, p.scope);
        } else if (p.fn instanceof Ast.MethodRef mr) {
            methodRef(mr, target, p.scope);
        } else if (p.fn instanceof Ast.Cond c) {
            var ct = attrib(c.cond, Type.BOOLEAN, p.scope);
            if (!isBool(ct)) a.error(c.cond, "incompatible types: " + JavaAttr.show(ct) + " cannot be converted to boolean");
            for (var branch : List.of(c.a, c.b)) {
                if (branch instanceof Ast.Lambda lam) {
                    lambda(lam, target, p.scope);
                } else if (branch instanceof Ast.MethodRef mr) {
                    methodRef(mr, target, p.scope);
                } else {
                    var bt = attrib(branch, target, p.scope);
                    checkAssign(branch, bt, target);
                }
            }
            c.type = target;
        }
        p.fn.target = target;
    }

    private Type lambdaStandalone(Ast.Lambda lam, @Nullable Type expected, Scope scope) {
        if (expected == null || expected.isUnknown() || expected.isPrim()) {
            if (expected != null && expected.isPrim()) {
                a.error(lam, "incompatible types: " + JavaAttr.show(expected) + " is not a functional interface");
            } else if (expected == null) {
                a.error(lam, "lambda expression not expected here");
            }
            return Type.UNKNOWN;
        }
        if (containsOpen(expected)) {
            session.pending.add(new Pending(lam, expected, scope));
            return expected;
        }
        lambda(lam, expected, scope);
        return lam.type;
    }

    void lambda(Ast.Lambda lam, Type target, Scope scope) {
        target = deep(target);
        lam.type = target;
        var cls = types.upperBound(target).classSym();
        var sam = cls == null ? null : types.findSam(cls);
        if (sam == null) {
            if (!target.isUnknown() && !(target instanceof TypeVar)) a.error(lam, "incompatible types: " + JavaAttr.show(target) + " is not a functional interface");
            lam.type = Type.UNKNOWN;
            attribLambdaBody(lam, List.of(), Type.UNKNOWN, scope);
            return;
        }
        lam.sam = sam;
        var ft = types.samType(target);
        var params = ft == null ? List.<Type>of() : ft.params;
        var ret = ft == null ? Type.UNKNOWN : Type.resolve(ft.ret);
        if (params.size() != lam.params.size()) {
            a.error(lam, "incompatible types: incompatible parameter types in lambda expression");
            attribLambdaBody(lam, List.of(), Type.UNKNOWN, scope);
            return;
        }
        var ptypes = new ArrayList<Type>();
        for (var i = 0; i < lam.params.size(); i++) {
            var p = lam.params.get(i);
            if (p.typeNode != null) {
                var pt = a.resolveType(p.typeNode, a.stmts.typeCtx(scope));
                ptypes.add(pt);
            } else {
                var pt = deep(params.get(i));
                if (pt instanceof Type.Wildcard w) pt = w.kind == 1 ? w.bound : types.objectType();
                if (containsOpen(pt)) pt = Type.UNKNOWN;
                ptypes.add(pt);
            }
        }
        var bodyRet = attribLambdaBody(lam, ptypes, containsOpen(ret) ? Type.UNKNOWN : ret, scope);
        lam.returnType = ret;
        if (containsOpen(ret) && bodyRet != null && !bodyRet.isUnknown() && !bodyRet.isVoid()) {
            types.isSubtype(bodyRet.isPrim() ? box(bodyRet) : bodyRet, ret);
        }
    }

    private @Nullable Type attribLambdaBody(Ast.Lambda lam, List<Type> ptypes, Type ret, Scope scope) {
        var outerFn = scope.fn;
        var fn = new Fn(outerFn, outerFn.cls, outerFn.isStatic, outerFn.method, ret, true);
        fn.allowedThrows = lam.sam == null ? null : new ArrayList<>(lam.sam.throwsList);
        fn.info.javaName = outerFn.info.javaName;
        fn.targets.clear();
        lam.info = fn.info;
        var ls = new Scope(scope, fn);
        for (var i = 0; i < lam.params.size(); i++) {
            var p = lam.params.get(i);
            var t = i < ptypes.size() ? ptypes.get(i) : Type.UNKNOWN;
            var local = a.stmts.declareLocal(p.name, t, p, ls);
            local.isParam = true;
            local.isFinal = p.mods.has(Sym.FINAL);
            p.sym = local;
        }
        if (lam.exprBody != null) {
            var body = lam.exprBody;
            if (ret.isVoid()) {
                if (!(body instanceof Ast.Assign || body instanceof Ast.IncDec || body instanceof Ast.Call || body instanceof Ast.New) || body.parens) {
                    attribIsolated(body, null, ls);
                    a.error(body, "incompatible types: lambda body is not compatible with a void functional interface\n    (consider using a block lambda body, or use a statement expression instead)");
                    return null;
                }
                attribStatementExpr(body, ls);
                return Type.VOID;
            }
            if (ret.isUnknown()) {
                var bt = attribIsolated(body, null, ls);
                return deep(bt);
            }
            attribInit(body, ret, ls, null, "bad return type in lambda expression");
            return deep(body.type);
        }
        var block = lam.blockBody;
        if (block == null) return null;
        a.stmts.block(block, ls);
        if (!ret.isVoid() && !ret.isUnknown() && JavaFlow.canCompleteNormally(block)) {
            a.errorAt(lam.line, lam.col, lam.col + 1, "incompatible types: bad return type in lambda expression\n    missing return value");
        }
        if (fn.returnTypes.isEmpty()) return fn.returnsValue ? Type.UNKNOWN : Type.VOID;
        var t = fn.returnTypes.get(0);
        for (var i = 1; i < fn.returnTypes.size(); i++) {
            var x = fn.returnTypes.get(i);
            t = t.isPrim() && x.isPrim() && t.isNumeric() && x.isNumeric() ? promote((Type.Prim) t, (Type.Prim) x) : types.lub(t.isPrim() ? box(t) : t, x.isPrim() ? box(x) : x);
        }
        return t;
    }

    private Type attribIsolated(Expr e, @Nullable Type expected, Scope scope) {
        var old = push();
        try {
            attrib(e, expected, scope);
            solveAll(session, true);
            return Type.resolve(e.type);
        } finally {
            pop(old);
        }
    }

    private Type methodRefStandalone(Ast.MethodRef mr, @Nullable Type expected, Scope scope) {
        if (expected == null || expected.isUnknown() || expected.isPrim()) {
            if (expected == null) a.error(mr, "method reference not expected here");
            return Type.UNKNOWN;
        }
        if (containsOpen(expected)) {
            session.pending.add(new Pending(mr, expected, scope));
            return expected;
        }
        methodRef(mr, expected, scope);
        return mr.type;
    }

    void methodRef(Ast.MethodRef mr, Type target, Scope scope) {
        target = deep(target);
        mr.type = target;
        var cls = types.upperBound(target).classSym();
        var sam = cls == null ? null : types.findSam(cls);
        if (sam == null) {
            if (!target.isUnknown()) a.error(mr, "incompatible types: " + JavaAttr.show(target) + " is not a functional interface");
            mr.type = Type.UNKNOWN;
            return;
        }
        mr.sam = sam;
        var ft = types.samType(target);
        if (ft == null) return;
        var params = new ArrayList<Type>();
        for (var p : ft.params) {
            var d = deep(p);
            if (d instanceof Type.Wildcard w) d = w.kind == 1 ? w.bound : types.objectType();
            params.add(containsOpen(d) ? Type.UNKNOWN : d);
        }
        var ret = Type.resolve(ft.ret);
        if (mr.name.equals("new")) {
            Type t = refSite(mr, scope);
            if (t instanceof Type.ArrayType) {
                mr.refKind = 4;
                constrainRet(t, ret);
                return;
            }
            var c = t.classSym();
            if (c == null) return;
            if (c.has(Sym.ABSTRACT)) a.error(mr, c.name + " is abstract; cannot be instantiated");
            mr.refKind = 3;
            var site = (ClassType) t;
            Map<TypeVar, Type> map;
            if (site.args.isEmpty() && !c.typeParams.isEmpty()) {
                map = new HashMap<>();
                var vars = new ArrayList<Type>();
                for (var tv : c.typeParams) {
                    var iv = newVar(tv, map);
                    map.put(tv, iv);
                    vars.add(iv);
                }
                site = new ClassType(c, vars);
            } else {
                map = Types.siteBindings(site);
            }
            var cands = new ArrayList<Cand>();
            for (var ctor : c.ctors) cands.add(new Cand(ctor, map, false));
            var r = resolveRef(cands, params, mr, c.name);
            if (r != null) {
                mr.method = r.m;
                mr.varargsCall = r.varargs;
                session.vars.addAll(r.vars);
            }
            constrainRet(site, ret);
            solveAll(session, false);
            return;
        }
        var site = refSite(mr, scope);
        var isType = Boolean.TRUE.equals(refIsType.get(mr));
        if (site.isUnknown()) return;
        var all = findMethods(site, mr.name);
        if (all.isEmpty()) {
            a.error(mr, "invalid method reference\n  cannot find symbol\n    symbol:   method " + mr.name + "(" + JavaAttr.showArgs(params) + ")\n    location: " + kindOf(site) + " " + JavaAttr.show(site));
            return;
        }
        if (isType) {
            var statics = new ArrayList<Cand>();
            var instances = new ArrayList<Cand>();
            for (var c : all) {
                if (c.m.isStatic()) {
                    statics.add(c);
                } else {
                    instances.add(c);
                }
            }
            var rs = statics.isEmpty() ? null : resolveRefQuiet(statics, params);
            Resolved ri = null;
            var recvOk = !params.isEmpty() && (params.get(0).isUnknown() || !params.get(0).isPrim());
            if (recvOk && !instances.isEmpty()) {
                var rest = params.subList(1, params.size());
                var recv = params.get(0);
                if (!recv.isUnknown() && site instanceof ClassType sct && sct.isRaw()) {
                    var sup = types.asSuper(recv, sct.sym);
                    if (sup != null) instances = new ArrayList<>(findMethods(sup, mr.name));
                }
                ri = resolveRefQuiet(instances, rest);
            }
            if (rs != null && ri == null) {
                mr.refKind = 0;
                finishRef(mr, rs, ret);
            } else if (ri != null && rs == null) {
                mr.refKind = 2;
                finishRef(mr, ri, ret);
            } else if (ri != null) {
                a.error(mr, "incompatible types: invalid method reference\n    reference to " + mr.name + " is ambiguous");
                mr.refKind = 2;
                finishRef(mr, ri, ret);
            } else {
                a.error(mr, "incompatible types: invalid method reference\n    incompatible types: " + (params.isEmpty() ? "no arguments" : JavaAttr.showArgs(params)));
            }
            return;
        }
        mr.refKind = 1;
        var r = resolveRef(all, params, mr, mr.name);
        if (r != null) finishRef(mr, r, ret);
    }

    private void finishRef(Ast.MethodRef mr, Resolved r, Type ret) {
        mr.method = r.m;
        mr.varargsCall = r.varargs;
        session.vars.addAll(r.vars);
        if (!ret.isVoid()) constrainRet(Types.subst(r.m.ret, r.map), ret);
        solveAll(session, false);
    }

    private void constrainRet(Type actual, Type ret) {
        actual = Type.resolve(actual);
        if (ret.isVoid() || actual.isVoid()) return;
        types.isSubtype(actual.isPrim() ? box(actual) : actual, ret.isPrim() ? box(ret) : ret);
    }

    private @Nullable Resolved resolveRef(List<Cand> cands, List<Type> params, Ast.Node at, String name) {
        var r = resolveRefQuiet(cands, params);
        if (r == null) {
            a.error(at, "incompatible types: invalid method reference\n    incompatible types: " + (params.isEmpty() ? "no arguments" : JavaAttr.showArgs(params)));
        }
        return r;
    }

    private @Nullable Resolved resolveRefQuiet(List<Cand> cands, List<Type> params) {
        var args = new ArrayList<ArgInfo>();
        for (var p : params) {
            var info = new ArgInfo(new Ast.Literal(Ast.Literal.NULL, null));
            info.type = p;
            args.add(info);
        }
        for (var phase = 1; phase <= 3; phase++) {
            var ok = new ArrayList<Trial>();
            for (var cand : cands) {
                if (phase == 3 && !cand.m.varargs) continue;
                var tr = trial(cand, args, List.of(), phase);
                if (tr.ok) ok.add(tr);
            }
            if (ok.isEmpty()) continue;
            var best = mostSpecific(ok, args, phase);
            if (best == null) best = ok.get(0);
            return new Resolved(best.cand.m, best.map, best.formals, phase == 3, best.vars);
        }
        return null;
    }

    private Type switchExpr(Ast.SwitchExpr sw, @Nullable Type expected, Scope scope) {
        var fn = scope.fn;
        var target = new JavaStmts.Target(null, false, false, new Ast.Empty());
        fn.targets.add(target);
        var t = attribSwitch(sw.selector, sw.cases, true, expected, scope, sw);
        fn.targets.remove(fn.targets.size() - 1);
        return t;
    }

    private final List<List<Expr>> yieldStack = new ArrayList<>();
    private final List<@Nullable Type> yieldExpected = new ArrayList<>();

    void attribYield(Ast.Yield y, Scope scope) {
        if (yieldStack.isEmpty()) {
            a.error(y, "yield outside of switch expression");
            attrib(y.value, null, scope);
            return;
        }
        var exp = yieldExpected.get(yieldExpected.size() - 1);
        var old = push();
        try {
            attrib(y.value, exp, scope);
            solveAll(session, true);
        } finally {
            pop(old);
        }
        yieldStack.get(yieldStack.size() - 1).add(y.value);
    }

    Type attribSwitch(Expr selector, List<Ast.Case> cases, boolean isExpr, @Nullable Type expected, Scope scope, Ast.Node node) {
        var st = Type.resolve(attrib(selector, null, scope));
        var sp = primOf(st);
        var cls = st.classSym();
        var isEnum = cls != null && cls.isEnum() && !st.isPrim();
        var isString = isString(st);
        var isPrimSwitch = sp != null && isIntLike(sp);
        if (sp != null && !isIntLike(sp) && st.isPrim()) {
            a.error(selector, "constant label of type " + JavaAttr.show(st) + " is not compatible with switch selector");
        }
        if (sp != null && isIntLike(sp)) unboxTo(selector, Type.INT);
        var results = new ArrayList<Expr>();
        if (isExpr) {
            yieldStack.add(results);
            yieldExpected.add(expected != null && !expected.isUnknown() ? expected : null);
        }
        var seen = new HashMap<Object, Boolean>();
        var hasDefault = false;
        var hasPattern = false;
        var unconditional = false;
        var enumSeen = new java.util.HashSet<String>();
        var hasNull = false;
        var shared = new Scope(scope, scope.fn);
        for (var c : cases) {
            var caseScope = c.isArrow ? new Scope(scope, scope.fn) : shared;
            if (c.isDefault) {
                if (hasDefault) a.error(c, "duplicate default label");
                hasDefault = true;
            }
            var bindings = new LinkedHashMap<String, LocalSym>();
            for (var label : c.labels) {
                if (label instanceof Ast.Pattern pat) {
                    hasPattern = true;
                    pattern(pat, st, caseScope, bindings, false);
                    if (pat instanceof Ast.TypePat tp && c.guard == null && !st.isUnknown() && types.isSubtype(st, tp.type)) unconditional = true;
                    continue;
                }
                var le = (Expr) label;
                if (le instanceof Ast.Literal lit && lit.kind == Ast.Literal.NULL) {
                    hasNull = true;
                    if (st.isPrim()) a.error(le, "incompatible types: <null> cannot be converted to " + JavaAttr.show(st));
                    continue;
                }
                if (isEnum && cls != null && le instanceof Ast.Name n) {
                    var f = cls.fields.get(n.name);
                    if (f == null || !f.isEnumConstant) {
                        a.error(le, "an enum switch case label must be the unqualified name of an enumeration constant");
                        continue;
                    }
                    n.sym = f;
                    n.type = st;
                    if (!enumSeen.add(n.name)) a.error(c, "duplicate case label");
                    continue;
                }
                var lt = attrib(le, null, caseScope);
                if (isEnum && le instanceof Ast.Select s && s.sym instanceof FieldSym f && f.isEnumConstant) {
                    if (!enumSeen.add(f.name)) a.error(c, "duplicate case label");
                    continue;
                }
                if (le.constant == null && !lt.isUnknown()) {
                    a.error(le, isEnum ? "an enum switch case label must be the unqualified name of an enumeration constant" : "constant expression required");
                    continue;
                }
                if (isPrimSwitch && sp != null) {
                    if (!assignable(lt, sp, le)) {
                        a.error(le, "incompatible types: " + incompatible(lt, sp));
                        continue;
                    }
                    var key = constKey(le.constant);
                    if (seen.put(key, Boolean.TRUE) != null) a.error(c, "duplicate case label");
                    le.target = Type.INT;
                } else if (isString) {
                    if (!isString(lt)) {
                        a.error(le, "incompatible types: " + incompatible(lt, st));
                        continue;
                    }
                    if (le.constant != null && seen.put(le.constant, Boolean.TRUE) != null) a.error(c, "duplicate case label");
                } else if (!st.isUnknown() && !lt.isUnknown()) {
                    if (!castable(st, lt.isPrim() ? box(lt) : lt)) {
                        a.error(le, "incompatible types: " + incompatible(lt, st));
                    } else if (!(st instanceof ClassType sct && (sct.sym == boxInteger || sct.sym == boxChar || sct.sym == boxShort || sct.sym == boxByte))) {
                        a.error(le, "constant label of type " + JavaAttr.show(lt) + " is not compatible with switch selector type " + JavaAttr.show(st));
                    }
                }
            }
            if (c.guard != null) {
                var gs = new Scope(caseScope, scope.fn);
                gs.vars.putAll(bindings);
                attribCond(c.guard, gs);
                var gc = c.guard.constant;
                if (gc instanceof Boolean b && !b) a.error(c.guard, "this case label has a guard that is a constant expression with value 'false'");
                bindings.putAll(bindings(c.guard, true));
            }
            var bodyScope = new Scope(caseScope, scope.fn);
            bodyScope.vars.putAll(bindings);
            if (c.isArrow && c.arrow instanceof Expr e) {
                if (isExpr) {
                    var old = push();
                    try {
                        attrib(e, yieldExpected.get(yieldExpected.size() - 1), bodyScope);
                        solveAll(session, true);
                    } finally {
                        pop(old);
                    }
                    results.add(e);
                } else {
                    attribStatementExpr(e, bodyScope);
                }
            } else {
                a.stmts.caseBody(c, bodyScope);
                if (!c.isArrow) {
                    for (var name : bindings.keySet()) shared.vars.remove(name);
                }
            }
        }
        if (isExpr) {
            yieldStack.remove(yieldStack.size() - 1);
            yieldExpected.remove(yieldExpected.size() - 1);
        }
        var exhaustive = hasDefault || unconditional;
        if (!exhaustive && isEnum && cls != null) exhaustive = enumSeen.containsAll(cls.enumConstants);
        if (!exhaustive && cls != null && !isEnum && hasPattern) exhaustive = coversSealed(st, cases);
        if (node instanceof Ast.SwitchExpr swe) swe.exhaustive = exhaustive;
        if (isExpr && !exhaustive && !st.isUnknown()) {
            a.errorAt(node.line, node.col, node.col + 6, "the switch expression does not cover all possible input values");
        } else if (!isExpr && hasPattern && !exhaustive && !st.isUnknown()) {
            a.errorAt(node.line, node.col, node.col + 6, "the switch statement does not cover all possible input values");
        }
        if (!isExpr) return Type.VOID;
        if (results.isEmpty()) return expected == null ? Type.UNKNOWN : expected;
        if (expected != null && !expected.isUnknown() && !expected.isPrim()) {
            for (var r : results) checkAssign(r, Type.resolve(r.type), expected, "bad type in switch expression");
            return expected;
        }
        Type t = null;
        var allNumeric = true;
        var allBool = true;
        var allSame = true;
        for (var r : results) {
            var rt = Type.resolve(r.type);
            var p = primOf(rt);
            if (p == null || !p.isNumeric()) allNumeric = false;
            if (p == null || p.tag != Type.T_BOOLEAN) allBool = false;
            if (t != null && !Type.same(t, rt)) allSame = false;
            if (t == null) t = rt;
        }
        if (t == null) return Type.UNKNOWN;
        if (allSame) return t;
        if (allBool) {
            for (var r : results) unboxTo(r, Type.BOOLEAN);
            return Type.BOOLEAN;
        }
        if (allNumeric) {
            Type.Prim p = null;
            for (var r : results) {
                var rp = Objects.requireNonNull(primOf(r.type));
                p = p == null ? unaryPromoteKeep(rp) : promote(p, rp);
            }
            if (expected != null && expected.isPrim() && p != null) p = (Type.Prim) expected;
            for (var r : results) unboxTo(r, p == null ? Type.INT : p);
            return p == null ? Type.INT : p;
        }
        Type lub = null;
        for (var r : results) {
            var rt = Type.resolve(r.type);
            if (rt.isPrim()) {
                r.target = box(rt);
                rt = box(rt);
            }
            lub = lub == null ? rt : types.lub(lub, rt);
        }
        return lub == null ? Type.UNKNOWN : lub;
    }

    private static Type.Prim unaryPromoteKeep(Type.Prim p) {
        return p;
    }

    private static Object constKey(@Nullable Object c) {
        if (c instanceof Character ch) return (int) ch;
        if (c instanceof Short s) return (int) s;
        if (c instanceof Byte b) return (int) b;
        return c == null ? "" : c;
    }

    private boolean coversSealed(Type st, List<Ast.Case> cases) {
        var covered = new ArrayList<Type>();
        for (var c : cases) {
            if (c.guard != null) continue;
            for (var l : c.labels) {
                if (l instanceof Ast.TypePat tp) covered.add(tp.type);
                if (l instanceof Ast.RecordPat rp && allUnconditional(rp)) covered.add(rp.type);
            }
        }
        return covers(st, covered, 0);
    }

    private boolean allUnconditional(Ast.RecordPat rp) {
        for (var i = 0; i < rp.subs.size(); i++) {
            var sub = rp.subs.get(i);
            if (sub instanceof Ast.TypePat tp) {
                if (i < rp.accessors.size() && rp.accessors.get(i) instanceof FieldSym f && !(tp.typeNode instanceof Ast.VarTypeNode)) {
                    var ft = f.type;
                    if (!ft.isUnknown() && !types.isSubtype(ft.isPrim() ? ft : types.erasure(ft), tp.type.isPrim() ? tp.type : types.erasure(tp.type)) && !Type.same(ft, tp.type)) return false;
                }
                continue;
            }
            if (sub instanceof Ast.RecordPat inner && allUnconditional(inner)) continue;
            return false;
        }
        return true;
    }

    private boolean covers(Type t, List<Type> covered, int depth) {
        if (depth > 16) return true;
        for (var c : covered) {
            if (types.isSubtype(types.erasure(t), types.erasure(c))) return true;
        }
        var cls = Type.resolve(t).classSym();
        if (cls == null) return false;
        if (!cls.has(Sym.SEALED) && !(cls.has(Sym.ABSTRACT) && cls.isInterface() && cls.has(Sym.SEALED))) {
            if (cls.isEnum()) return false;
            return false;
        }
        var subs = new ArrayList<ClassSym>();
        for (var c : a.classes) {
            if (c.superclass != null && c.superclass.classSym() == cls) subs.add(c);
            for (var i : c.interfaces) {
                if (i.classSym() == cls) subs.add(c);
            }
        }
        if (subs.isEmpty()) return false;
        for (var s : subs) {
            if (!covers(new ClassType(s, List.of()), covered, depth + 1)) {
                return false;
            }
        }
        return true;
    }

    static @Nullable Object constantFor(Expr e, Type t) {
        var c = e.constant;
        if (c == null) return null;
        return convertConstant(c, t);
    }

    static @Nullable Object convertConstant(@Nullable Object c, Type t) {
        if (c == null) return null;
        t = Type.resolve(t);
        if (t instanceof ClassType ct && ct.sym.fullName.equals("java.lang.String")) return c instanceof String ? c : null;
        if (!(t instanceof Type.Prim p)) return null;
        if (c instanceof Boolean) return p.tag == Type.T_BOOLEAN ? c : null;
        if (c instanceof String) return null;
        double d;
        long l;
        if (c instanceof Character ch) {
            l = ch;
            d = ch;
        } else if (c instanceof Number n) {
            l = n.longValue();
            d = n.doubleValue();
            if (c instanceof Double || c instanceof Float) l = (long) d;
        } else {
            return null;
        }
        var isFloat = c instanceof Double || c instanceof Float;
        return switch (p.tag) {
            case Type.T_INT -> isFloat ? (int) d : (int) l;
            case Type.T_LONG -> isFloat ? (long) d : l;
            case Type.T_SHORT -> isFloat ? (short) (int) d : (short) l;
            case Type.T_BYTE -> isFloat ? (byte) (int) d : (byte) l;
            case Type.T_CHAR -> isFloat ? (char) (int) d : (char) l;
            case Type.T_FLOAT -> isFloat ? (float) d : (float) l;
            case Type.T_DOUBLE -> isFloat ? d : (double) l;
            default -> null;
        };
    }

    static @Nullable Object foldBinary(String op, Object l, Object r) {
        if (l instanceof String || r instanceof String) {
            if (op.equals("+")) return constString(l) + constString(r);
            return null;
        }
        if (l instanceof Boolean lb && r instanceof Boolean rb) {
            return switch (op) {
                case "&", "&&" -> lb && rb;
                case "|", "||" -> lb || rb;
                case "^", "!=" -> lb.booleanValue() != rb.booleanValue();
                case "==" -> lb.booleanValue() == rb.booleanValue();
                default -> null;
            };
        }
        if (l instanceof Double || r instanceof Double || l instanceof Float || r instanceof Float) {
            var isF = !(l instanceof Double || r instanceof Double);
            var x = toD(l);
            var y = toD(r);
            Object res = switch (op) {
                case "+" -> x + y;
                case "-" -> x - y;
                case "*" -> x * y;
                case "/" -> x / y;
                case "%" -> x % y;
                case "<" -> x < y;
                case ">" -> x > y;
                case "<=" -> x <= y;
                case ">=" -> x >= y;
                case "==" -> x == y;
                case "!=" -> x != y;
                default -> null;
            };
            if (res instanceof Double dv && isF) return (float) (double) dv;
            if (res instanceof Double dv && isF) return dv;
            if (isF && res instanceof Double dv2) return (float) (double) dv2;
            return res;
        }
        if (l instanceof Long || r instanceof Long) {
            var x = toL(l);
            var y = toL(r);
            return switch (op) {
                case "+" -> x + y;
                case "-" -> x - y;
                case "*" -> x * y;
                case "/" -> y == 0 ? null : x / y;
                case "%" -> y == 0 ? null : x % y;
                case "&" -> x & y;
                case "|" -> x | y;
                case "^" -> x ^ y;
                case "<<" -> l instanceof Long ? x << y : (Object) ((int) x << y);
                case ">>" -> l instanceof Long ? x >> y : (Object) ((int) x >> y);
                case ">>>" -> l instanceof Long ? x >>> y : (Object) ((int) x >>> y);
                case "<" -> x < y;
                case ">" -> x > y;
                case "<=" -> x <= y;
                case ">=" -> x >= y;
                case "==" -> x == y;
                case "!=" -> x != y;
                default -> null;
            };
        }
        var x = (int) toL(l);
        var y = (int) toL(r);
        return switch (op) {
            case "+" -> x + y;
            case "-" -> x - y;
            case "*" -> x * y;
            case "/" -> y == 0 ? null : x / y;
            case "%" -> y == 0 ? null : x % y;
            case "&" -> x & y;
            case "|" -> x | y;
            case "^" -> x ^ y;
            case "<<" -> x << y;
            case ">>" -> x >> y;
            case ">>>" -> x >>> y;
            case "<" -> x < y;
            case ">" -> x > y;
            case "<=" -> x <= y;
            case ">=" -> x >= y;
            case "==" -> x == y;
            case "!=" -> x != y;
            default -> null;
        };
    }

    static @Nullable Object foldUnary(String op, @Nullable Object v) {
        if (v == null) return null;
        if (v instanceof Boolean b) return op.equals("!") ? !b : null;
        if (v instanceof Double d) {
            if (op.equals("-")) return -d;
            return op.equals("+") ? d : null;
        }
        if (v instanceof Float f) {
            if (op.equals("-")) return -f;
            return op.equals("+") ? f : null;
        }
        if (v instanceof Long l) return op.equals("-") ? -l : op.equals("~") ? ~l : l;
        var i = (int) toL(v);
        return op.equals("-") ? -i : op.equals("~") ? ~i : i;
    }

    private static double toD(Object o) {
        if (o instanceof Character c) return c;
        return ((Number) o).doubleValue();
    }

    private static long toL(Object o) {
        if (o instanceof Character c) return c;
        return ((Number) o).longValue();
    }

    static boolean isConstTrue(Expr e) {
        return Boolean.TRUE.equals(e.constant);
    }

    static boolean isConstFalse(Expr e) {
        return Boolean.FALSE.equals(e.constant);
    }

    int freshness(Expr e) {
        if (!isString(Type.resolve(e.type))) return 4;
        if (e.constant instanceof String) return 2;
        if (e instanceof Ast.New) return 1;
        if (e instanceof Ast.Binary b && b.op.equals("+")) return 1;
        if (e instanceof Ast.Call c && c.method != null) {
            var owner = c.method.owner.fullName;
            var n = c.method.name;
            if (owner.equals("java.lang.String") && n.equals("intern")) return 2;
            if (owner.equals("java.lang.StringBuilder") && n.equals("toString")) return 1;
            if (owner.equals("java.util.Scanner") && (n.equals("nextLine") || n.equals("next"))) return 1;
            if (owner.equals("java.io.BufferedReader") && n.equals("readLine")) return 1;
            if (owner.equals("java.lang.String") && (n.equals("valueOf") || n.equals("concat") || n.equals("repeat") || n.equals("toUpperCase") || n.equals("toLowerCase"))) return 1;
            if (owner.equals("java.lang.String") && n.equals("substring")) return 1;
            if (owner.equals("java.lang.Integer") && n.equals("toString")) return 1;
            return 4;
        }
        if (e instanceof Ast.Name n && n.sym instanceof LocalSym ls) {
            var f = ls.freshness;
            if (f == 1) return 8;
            if (f == 2) return 2;
            return 4;
        }
        if (e instanceof Ast.Name n && n.sym instanceof FieldSym fs && fs.has(Sym.FINAL) && fs.isStatic() && n.constant instanceof String) return 2;
        return 4;
    }

    boolean stringsDiffer(Expr l, Expr r) {
        var fl = freshness(l);
        var fr = freshness(r);
        var lFresh = fl == 1 || fl == 8;
        var rFresh = fr == 1 || fr == 8;
        if (lFresh && fr == 2 || rFresh && fl == 2) return true;
        if (fl == 1 && rFresh || fr == 1 && lFresh) return true;
        if (fl == 8 && fr == 8 && l instanceof Ast.Name ln && r instanceof Ast.Name rn) return ln.sym != rn.sym;
        return false;
    }

    static String quote(String s) {
        return Names.quote(s);
    }
}
