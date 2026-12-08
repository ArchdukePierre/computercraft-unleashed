// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.csharp.CsStmts.Fn;
import dan200.computercraft.core.lang.csharp.CsStmts.Scope;
import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Ast.Expr;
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
import dan200.computercraft.core.lang.managed.Type.TypeVar;
import dan200.computercraft.core.lang.managed.Types;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class CsCalls {
    private final CsAttr a;
    private final CsExprs ex;

    CsCalls(CsAttr a, CsExprs ex) {
        this.a = a;
        this.ex = ex;
    }

    static final class Group {
        final List<MethodSym> methods;
        final Type site;
        final boolean isStatic;
        final @Nullable Expr receiver;

        Group(List<MethodSym> methods, Type site, boolean isStatic, @Nullable Expr receiver) {
            this.methods = methods;
            this.site = site;
            this.isStatic = isStatic;
            this.receiver = receiver;
        }
    }

    final Map<Expr, Group> groups = new IdentityHashMap<>();
    final Map<Expr, MethodSym> groupTargets = new IdentityHashMap<>();

    Type name(Ast.Name n, Scope scope, @Nullable Type expected) {
        var local = scope.find(n.name);
        if (local != null) {
            n.sym = local;
            local.read = true;
            if (local.owner != null && local.owner != scope.fn.info) markCaptured(local, scope);
            if (local.constValue != null) n.constant = local.constValue;
            if (local.lua.startsWith("this.")) ex.markThis(scope);
            return local.type;
        }
        var fnSym = scope.findFunction(n.name);
        if (fnSym != null) {
            var g = new Group(List.of(fnSym), Type.UNKNOWN, true, null);
            groups.put(n, g);
            n.sym = fnSym;
            return new Type.FuncType(List.of(), Type.UNKNOWN);
        }
        var fn = scope.fn;
        for (var c = fn.cls; c != null; c = c.outer) {
            var site = ex.thisType(c);
            var isOuter = c != fn.cls;
            var f = findField(site, n.name);
            if (f != null) {
                n.sym = f;
                if (!f.isStatic()) {
                    if (fn.isStatic || isOuter) {
                        a.error(n, "error CS0120: An object reference is required for the non-static field, method, or property '" + CsAttr.qualifiedDisplay(f.owner) + "." + f.name + "'");
                        return f.type;
                    }
                    ex.markThis(scope);
                }
                if (f.has(Sym.CONST) || f.isEnumConstant) n.constant = constValue(f);
                return Types.subst(f.type, Types.siteBindings(asSuperSite(site, f.owner)));
            }
            var p = a.findProperty(site, n.name);
            if (p != null) {
                n.sym = p;
                if (!p.isStatic()) {
                    if (fn.isStatic || isOuter) {
                        a.error(n, "error CS0120: An object reference is required for the non-static field, method, or property '" + CsAttr.qualifiedDisplay(p.owner) + "." + p.name + "'");
                        return p.type;
                    }
                    ex.markThis(scope);
                }
                return Types.subst(p.type, Types.siteBindings(asSuperSite(site, p.owner)));
            }
            var methods = findMethods(site, n.name);
            if (!methods.isEmpty()) {
                groups.put(n, new Group(methods, site, fn.isStatic || isOuter, null));
                n.sym = methods.get(0);
                if (!fn.isStatic && !isOuter) ex.markThis(scope);
                return new Type.FuncType(List.of(), Type.UNKNOWN);
            }
        }
        for (var imp : a.imports) {
            if (!imp.isStatic) continue;
            var holder = classByName(imp.name);
            if (holder == null) continue;
            var site = new ClassType(holder, List.of());
            var f = findField(site, n.name);
            if (f != null && f.isStatic()) {
                n.sym = f;
                if (f.has(Sym.CONST) || f.isEnumConstant) n.constant = constValue(f);
                return f.type;
            }
            var p = a.findProperty(site, n.name);
            if (p != null && p.isStatic()) {
                n.sym = p;
                return p.type;
            }
            var methods = findMethods(site, n.name);
            if (!methods.isEmpty()) {
                groups.put(n, new Group(methods, site, true, null));
                n.sym = methods.get(0);
                return new Type.FuncType(List.of(), Type.UNKNOWN);
            }
        }
        var ctx = a.stmts.typeCtx(scope);
        var cls = a.findClass(List.of(n.name), 0, ctx, false);
        if (cls != null) {
            n.sym = cls;
            return new Type.TypeName(cls.primitive != null && !cls.isEnum() ? cls.primitive : new ClassType(cls, List.of()));
        }
        var prim = a.predefined(n.name);
        if (!prim.isUnknown() && CsParser.PREDEFINED.contains(n.name)) {
            var pc = prim instanceof Type.Prim pp ? a.primClass(pp) : prim.classSym();
            n.sym = pc;
            return new Type.TypeName(prim);
        }
        for (var c = fn.cls; c != null; c = c.outer) {
            for (var tv : c.typeParams) {
                if (tv.name.equals(n.name)) return new Type.TypeName(tv);
            }
        }
        if (a.isNamespace(n.name)) {
            n.sym = "namespace";
            return new Type.PackageName(n.name);
        }
        a.errorAt(n.line, n.col, n.col + n.name.length(), "error CS0103: The name '" + n.name + "' does not exist in the current context");
        return Type.UNKNOWN;
    }

    private void markCaptured(LocalSym local, Scope scope) {
        local.captured = true;
    }

    private @Nullable ClassSym classByName(String full) {
        var c = a.byName.get(full);
        if (c == null && a.lib != null) c = a.lib.byName.get(full);
        return c;
    }

    @Nullable Object constValue(FieldSym f) {
        if (f.isEnumConstant) {
            var v = a.enumValue(f);
            return (int) v;
        }
        if (f.constResolved) return f.constValue;
        if (f.resolving) return null;
        if (f.owner.library) return libraryConst(f);
        var d = f.decl;
        if (d == null || d.init == null) return null;
        f.resolving = true;
        try {
            var fn = new Fn(null, f.owner, true, null, Type.VOID, false);
            var scope = new Scope(null, fn);
            ex.attribAs(d.init, f.type, scope);
            f.constValue = d.init.constant;
            f.constResolved = true;
            return f.constValue;
        } finally {
            f.resolving = false;
        }
    }

    private static @Nullable Object libraryConst(FieldSym f) {
        if (!f.has(Sym.CONST)) return null;
        var tmpl = f.template;
        if (tmpl == null) return null;
        var t = Type.resolve(f.type);
        try {
            switch (tmpl) {
                case "CS.int64.MAX" -> {
                    return Long.MAX_VALUE;
                }
                case "CS.int64.MIN" -> {
                    return Long.MIN_VALUE;
                }
                case "(0/0)" -> {
                    return t.isPrim(Type.T_FLOAT) ? (Object) Float.NaN : (Object) Double.NaN;
                }
                case "(1/0)" -> {
                    return t.isPrim(Type.T_FLOAT) ? (Object) Float.POSITIVE_INFINITY : (Object) Double.POSITIVE_INFINITY;
                }
                case "(-1/0)" -> {
                    return t.isPrim(Type.T_FLOAT) ? (Object) Float.NEGATIVE_INFINITY : (Object) Double.NEGATIVE_INFINITY;
                }
                default -> {
                }
            }
            if (!tmpl.matches("-?[0-9.eE+-]+")) return null;
            if (t.isPrim(Type.T_DOUBLE)) return Double.parseDouble(tmpl);
            if (t.isPrim(Type.T_FLOAT)) return (float) Double.parseDouble(tmpl);
            if (t.isPrim(Type.T_CHAR)) return (char) Integer.parseInt(tmpl);
            if (t.isPrim(Type.T_LONG) || t.isPrim(Type.T_UINT)) return Long.parseLong(tmpl);
            if (t.isPrim(Type.T_INT) || t.isPrim(Type.T_SHORT) || t.isPrim(Type.T_BYTE) || t.isPrim(Type.T_UBYTE) || t.isPrim(Type.T_USHORT)) {
                return Integer.parseInt(tmpl);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return null;
    }

    @Nullable Type typeOfName(Expr e, Scope scope) {
        if (e instanceof Ast.Name n) {
            if (scope.find(n.name) != null) return null;
            for (var c = scope.fn.cls; c != null; c = c.outer) {
                if (findField(ex.thisType(c), n.name) != null || a.findProperty(ex.thisType(c), n.name) != null) return null;
            }
            var cls = a.findClass(List.of(n.name), 0, a.stmts.typeCtx(scope), false);
            if (cls != null) return cls.primitive != null && !cls.isEnum() ? cls.primitive : new ClassType(cls, List.of());
            if (CsParser.PREDEFINED.contains(n.name)) return a.predefined(n.name);
            return null;
        }
        if (e instanceof Ast.Select s) {
            var errors = a.diags.mark();
            try {
                var tt = Type.resolve(select(s, scope));
                if (tt instanceof Type.TypeName tn) return tn.of;
                return null;
            } finally {
                a.diags.reset(errors);
            }
        }
        return null;
    }

    Type asSuperSite(Type site, ClassSym owner) {
        var s = a.asSuper(site, owner);
        return s == null ? site : s;
    }

    @Nullable FieldSym findField(Type site, String name) {
        var c = a.memberClass(site);
        for (var k = c; k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
            a.members(k);
            var f = k.fields.get(name);
            if (f != null) return f;
        }
        if (c != null && c.isInterface()) {
            for (var i : c.interfaces) {
                var f = findField(i, name);
                if (f != null) return f;
            }
        }
        return null;
    }

    List<MethodSym> findMethods(Type site, String name) {
        var out = new ArrayList<MethodSym>();
        var c = a.memberClass(Type.resolve(site) instanceof TypeVar tv && !tv.bounds.isEmpty() ? tv.bounds.get(0) : site);
        var seen = new HashSet<ClassSym>();
        var queue = new ArrayList<ClassSym>();
        if (c != null) queue.add(c);
        if (Type.resolve(site) instanceof TypeVar tv) {
            for (var b : tv.bounds) {
                var bc = a.memberClass(b);
                if (bc != null) queue.add(bc);
            }
        }
        while (!queue.isEmpty()) {
            var k = queue.remove(0);
            if (!seen.add(k)) continue;
            a.members(k);
            for (var m : k.methodsNamed(name)) {
                if (m.decl != null && m.decl.explicitInterface != null) continue;
                var hidden = false;
                for (var o : out) {
                    if (o.params.size() == m.params.size() && sameShape(o, m) && o.typeParams.size() == m.typeParams.size()) hidden = true;
                }
                if (!hidden) out.add(m);
            }
            if (k.superclass != null && k.superclass.classSym() != null) queue.add(k.superclass.classSym());
            for (var i : k.interfaces) {
                if (i.classSym() != null) queue.add(i.classSym());
            }
        }
        if (c != null && (c.isInterface() || Type.resolve(site) instanceof TypeVar) && !seen.contains(a.objectSym)) {
            a.members(a.objectSym);
            out.addAll(a.objectSym.methodsNamed(name));
        }
        if (Type.resolve(site) instanceof TypeVar tv2 && tv2.bounds.isEmpty()) {
            a.members(a.objectSym);
            out.addAll(a.objectSym.methodsNamed(name));
        }
        return out;
    }

    private boolean sameShape(MethodSym x, MethodSym y) {
        for (var i = 0; i < x.params.size(); i++) {
            var p = Type.resolve(x.params.get(i));
            var q = Type.resolve(y.params.get(i));
            if (p instanceof TypeVar || q instanceof TypeVar) {
                if (!(p instanceof TypeVar && q instanceof TypeVar)) return false;
                continue;
            }
            if (!Type.same(a.types.erasure(p), a.types.erasure(q))) return false;
        }
        return true;
    }

    Type select(Ast.Select s, Scope scope) {
        if (s.name.equals("<>")) {
            if (s.target instanceof Ast.Name n) {
                var ctx = a.stmts.typeCtx(scope);
                var cls = a.findClass(List.of(n.name), s.typeArgs.size(), ctx, false);
                if (cls != null) {
                    var args = new ArrayList<Type>();
                    for (var ta : s.typeArgs) args.add(a.resolveType(ta, ctx));
                    s.sym = cls;
                    return new Type.TypeName(new ClassType(cls, args));
                }
            }
            a.error(s, "error CS0103: The name does not exist in the current context");
            return Type.UNKNOWN;
        }
        var tt = targetType(s.target, scope);
        if (tt.isUnknown()) return Type.UNKNOWN;
        if (tt instanceof Type.PackageName pn) {
            var full = pn.name + "." + s.name;
            var cls = a.findClass(List.of(pn.name, s.name), s.typeArgs.size(), a.stmts.typeCtx(scope), false);
            if (cls != null) {
                s.sym = cls;
                var args = new ArrayList<Type>();
                for (var ta : s.typeArgs) args.add(a.resolveType(ta, a.stmts.typeCtx(scope)));
                return new Type.TypeName(cls.primitive != null && !cls.isEnum() ? cls.primitive : new ClassType(cls, args));
            }
            if (a.isNamespace(full)) {
                s.sym = "namespace";
                return new Type.PackageName(full);
            }
            a.error(s, "error CS0234: The type or namespace name '" + s.name + "' does not exist in the namespace '" + pn.name + "' (are you missing an assembly reference?)");
            return Type.UNKNOWN;
        }
        var isType = tt instanceof Type.TypeName;
        var site = isType ? ((Type.TypeName) tt).of : tt;
        site = Type.resolve(site);
        if (site == Type.NULL || site.isVoid()) {
            a.errorAt(s.pline, s.pcol, s.pcol + 1, "error CS0023: Operator '.' cannot be applied to operand of type '" + CsAttr.show(site) + "'");
            return Type.UNKNOWN;
        }
        var memberSite = s.nullCond && a.isNullable(site) ? a.nullableInner(site) : site;
        if (isType) {
            var mc = a.memberClass(site);
            if (mc != null) {
                var nested = a.findNested(mc, s.name, s.typeArgs.size());
                if (nested != null) {
                    s.sym = nested;
                    var args = new ArrayList<Type>();
                    if (site instanceof ClassType sct) args.addAll(sct.args);
                    for (var ta : s.typeArgs) args.add(a.resolveType(ta, a.stmts.typeCtx(scope)));
                    return new Type.TypeName(nested.typeParams.isEmpty() ? new ClassType(nested, List.of()) : new ClassType(nested, args));
                }
            }
        }
        var f = findField(memberSite, s.name);
        if (f == null && !isType && memberSite instanceof ClassType tct && a.isTuple(tct) && tct.names != null) {
            var idx = tct.names.indexOf(s.name);
            if (idx >= 0) f = findField(memberSite, "Item" + (idx + 1));
        }
        if (f != null) {
            s.sym = f;
            if (isType && !f.isStatic()) {
                a.error(s, "error CS0120: An object reference is required for the non-static field, method, or property '" + CsAttr.qualifiedDisplay(f.owner) + "." + f.name + "'");
            } else if (!isType && f.isStatic() && !(f.owner.library && f.template != null)) {
                a.error(s, "error CS0176: Member '" + CsAttr.qualifiedDisplay(f.owner) + "." + f.name + "' cannot be accessed with an instance reference; qualify it with a type name instead");
            }
            checkAccess(f.flags, f.owner, scope, s, f.name);
            if (f.has(Sym.CONST) || f.isEnumConstant) s.constant = constValue(f);
            var ft = Types.subst(f.type, Types.siteBindings(asSuperSite(memberSite, f.owner)));
            return s.nullCond ? liftNull(ft) : ft;
        }
        var p = a.findProperty(memberSite, s.name);
        if (p != null) {
            s.sym = p;
            if (isType && !p.isStatic()) {
                a.error(s, "error CS0120: An object reference is required for the non-static field, method, or property '" + CsAttr.qualifiedDisplay(p.owner) + "." + p.name + "'");
            } else if (!isType && p.isStatic()) {
                a.error(s, "error CS0176: Member '" + CsAttr.qualifiedDisplay(p.owner) + "." + p.name + "' cannot be accessed with an instance reference; qualify it with a type name instead");
            }
            checkAccess(p.flags, p.owner, scope, s, p.name);
            var pt = Types.subst(p.type, Types.siteBindings(asSuperSite(memberSite, p.owner)));
            return s.nullCond ? liftNull(pt) : pt;
        }
        var methods = findMethods(memberSite, s.name);
        if (!methods.isEmpty()) {
            groups.put(s, new Group(methods, memberSite, isType, isType ? null : s.target));
            s.sym = methods.get(0);
            return new Type.FuncType(List.of(), Type.UNKNOWN);
        }
        if (!isType && a.extensions.containsKey(s.name)) {
            groups.put(s, new Group(a.extensions.get(s.name), memberSite, false, s.target));
            s.sym = a.extensions.get(s.name).get(0);
            return new Type.FuncType(List.of(), Type.UNKNOWN);
        }
        notFound(s, memberSite, isType, s.name);
        return Type.UNKNOWN;
    }

    private Type liftNull(Type t) {
        if (a.isValueType(t) && !a.isNullable(t)) return a.nullableOf(t);
        return t;
    }

    private void notFound(Ast.Node at, Type site, boolean isType, String name) {
        var line = at.pline > 0 ? at.pline : at.line;
        var col = at.pline > 0 ? at.pcol : at.col;
        if (at instanceof Ast.Call c && c.nameLine > 0) {
            line = c.nameLine;
            col = c.nameCol;
        }
        if (isType) {
            a.errorAt(line, col, col + name.length(), "error CS0117: '" + CsAttr.show(site) + "' does not contain a definition for '" + name + "'");
        } else {
            a.errorAt(line, col, col + name.length(), "error CS1061: '" + CsAttr.show(site) + "' does not contain a definition for '" + name + "' and no accessible extension method '" + name
                + "' accepting a first argument of type '" + CsAttr.show(site) + "' could be found (are you missing a using directive or an assembly reference?)");
        }
    }

    private void checkAccess(int flags, ClassSym owner, Scope scope, Ast.Node at, String name) {
        if ((flags & Sym.PRIVATE) != 0 && !owner.library && outermost(owner) != outermost(scope.fn.cls)) {
            var line = at.pline > 0 ? at.pline : at.line;
            var col = at.pline > 0 ? at.pcol : at.col;
            a.errorAt(line, col, col + name.length(), "error CS0122: '" + CsAttr.qualifiedDisplay(owner) + "." + name + "' is inaccessible due to its protection level");
        } else if ((flags & Sym.PROTECTED) != 0 && !owner.library && !isSubclassOrNested(scope.fn.cls, owner)) {
            var line = at.pline > 0 ? at.pline : at.line;
            var col = at.pline > 0 ? at.pcol : at.col;
            a.errorAt(line, col, col + name.length(), "error CS0122: '" + CsAttr.qualifiedDisplay(owner) + "." + name + "' is inaccessible due to its protection level");
        }
    }

    private boolean isSubclassOrNested(ClassSym from, ClassSym owner) {
        for (var c = from; c != null; c = c.outer) {
            if (a.types.isSubclass(c, owner)) return true;
        }
        return false;
    }

    private static ClassSym outermost(ClassSym c) {
        while (c.outer != null) c = c.outer;
        return c;
    }

    private Type targetType(Expr target, Scope scope) {
        var t = ex.attrib(target, null, scope);
        if (t instanceof Type.FuncType) {
            a.error(target, "error CS0119: '" + (target instanceof Ast.Name n ? n.name : "method") + "' is a method, which is not valid in the given context");
            return Type.UNKNOWN;
        }
        return t;
    }

    @Nullable Object memberForPattern(Type t, String name, Ast.Node at) {
        var f = findField(t, name);
        if (f != null) return f;
        var p = a.findProperty(t, name);
        if (p != null) return p;
        if (Type.resolve(t) instanceof Type.ArrayType && name.equals("Length")) return "Length";
        if (a.isString(t) && name.equals("Length")) return "Length";
        if (!t.isUnknown()) notFound(at, t, false, name);
        return null;
    }

    boolean isEvent(Expr e) {
        var sym = e instanceof Ast.Name n ? n.sym : e instanceof Ast.Select s ? s.sym : null;
        return sym instanceof FieldSym f && f.has(Sym.VOLATILE) && a.isDelegate(f.type);
    }

    boolean isAssignable(Expr target, Scope scope, boolean compound) {
        if (target instanceof Ast.Name n) {
            if (n.sym instanceof LocalSym l) {
                if (l.isFinal && l.constValue != null) {
                    a.error(target, "error CS0131: The left-hand side of an assignment must be a variable, property or indexer");
                    return false;
                }
                return true;
            }
            if (n.sym instanceof FieldSym f) return fieldAssignable(f, target, scope);
            if (n.sym instanceof PropSym p) return propAssignable(p, target, scope);
            if (n.sym == null && target.type.isUnknown()) return true;
            a.error(target, "error CS0131: The left-hand side of an assignment must be a variable, property or indexer");
            return false;
        }
        if (target instanceof Ast.Select s) {
            if (s.sym instanceof FieldSym f) {
                return fieldAssignable(f, target, scope);
            }
            if (s.sym instanceof PropSym p) return propAssignable(p, target, scope);
            if (target.type.isUnknown()) return true;
            a.error(target, "error CS0131: The left-hand side of an assignment must be a variable, property or indexer");
            return false;
        }
        if (target instanceof Ast.Index ix) {
            if (ix.sym instanceof PropSym p && p.setter == null && p.setTemplate == null) {
                a.error(target, "error CS0200: Property or indexer '" + CsAttr.qualifiedDisplay(p.owner) + ".this[" + paramTypes(p) + "]' cannot be assigned to -- it is read only");
                return false;
            }
            if (a.isString(ix.target.type)) {
                a.error(target, "error CS0200: Property or indexer 'string.this[int]' cannot be assigned to -- it is read only");
                return false;
            }
            return true;
        }
        if (target.type.isUnknown()) return true;
        a.error(target, "error CS0131: The left-hand side of an assignment must be a variable, property or indexer");
        return false;
    }

    private static String paramTypes(PropSym p) {
        var sb = new StringBuilder();
        for (var i = 0; i < p.params.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(CsAttr.show(p.params.get(i)));
        }
        return sb.toString();
    }

    private boolean fieldAssignable(FieldSym f, Expr target, Scope scope) {
        if (f.has(Sym.CONST) || f.isEnumConstant) {
            a.error(target, "error CS0131: The left-hand side of an assignment must be a variable, property or indexer");
            return false;
        }
        if (f.has(Sym.READONLY)) {
            var fn = scope.fn.methodFn();
            var inCtor = fn.cls == f.owner && (fn.isCtor || fn.method == null || fn.method.name.equals(".cctor"));
            if (!inCtor) {
                a.error(target, f.isStatic() ? "error CS0198: A static readonly field cannot be assigned to (except in a static constructor or a variable initializer)"
                    : "error CS0191: A readonly field cannot be assigned to (except in a constructor or init-only setter of the type in which the field is defined or a variable initializer)");
                return false;
            }
        }
        return true;
    }

    private boolean propAssignable(PropSym p, Expr target, Scope scope) {
        if (p.setter == null && p.setTemplate == null) {
            var fn = scope.fn.methodFn();
            if (p.field != null && fn.cls == p.owner && (fn.isCtor || fn.method == null)) return true;
            var owner = target instanceof Ast.Select sel && !sel.target.type.isUnknown() && !(Type.resolve(sel.target.type) instanceof Type.TypeName)
                ? CsAttr.show(sel.target.type) : CsAttr.qualifiedDisplay(p.owner);
            a.error(target, "error CS0200: Property or indexer '" + owner + "." + p.name + "' cannot be assigned to -- it is read only");
            return false;
        }
        if (p.initOnly) {
            var fn = scope.fn.methodFn();
            if (!(fn.cls == p.owner && (fn.isCtor || fn.isInitOnly || fn.method == null)) && !initializing) {
                a.error(target, "error CS8852: Init-only property or indexer '" + CsAttr.qualifiedDisplay(p.owner) + "." + p.name + "' can only be assigned in an object initializer, or on 'this' or 'base' in an instance constructor or an 'init' accessor.");
                return false;
            }
        }
        if (p.setter != null && p.setter.has(Sym.PRIVATE) && !p.owner.library && outermost(p.owner) != outermost(scope.fn.cls)) {
            a.error(target, "error CS0272: The property or indexer '" + CsAttr.qualifiedDisplay(p.owner) + "." + p.name + "' cannot be used in this context because the set accessor is inaccessible");
            return false;
        }
        return true;
    }

    boolean initializing;

    static final class Arg {
        final Ast.Arg node;
        final Expr e;
        Type type = Type.UNKNOWN;
        boolean pending;

        Arg(Ast.Arg node) {
            this.node = node;
            this.e = node.expr;
        }
    }

    List<Arg> args(List<Ast.Arg> nodes, Scope scope) {
        var out = new ArrayList<Arg>();
        for (var n : nodes) {
            var arg = new Arg(n);
            var e = n.expr;
            if (e instanceof Ast.Lambda || e instanceof Ast.Default d && d.typeNode == null || e instanceof Ast.New nw && nw.typeNode instanceof Ast.VarTypeNode
                || e instanceof Ast.CollectionExpr || e instanceof Ast.Tuple t && t.elems.stream().anyMatch(x -> x instanceof Ast.Lambda)) {
                arg.pending = true;
            } else if (e instanceof Ast.DeclExpr de) {
                arg.pending = true;
            } else {
                arg.type = ex.attrib(e, null, scope);
                if (arg.type instanceof Type.FuncType) arg.pending = true;
            }
            out.add(arg);
        }
        return out;
    }

    static final class Resolved {
        final MethodSym method;
        final Map<TypeVar, Type> map;
        final List<@Nullable Expr> ordered;
        final boolean expanded;
        final List<Type> formals;

        Resolved(MethodSym method, Map<TypeVar, Type> map, List<@Nullable Expr> ordered, boolean expanded, List<Type> formals) {
            this.method = method;
            this.map = map;
            this.ordered = ordered;
            this.expanded = expanded;
            this.formals = formals;
        }
    }

    Type call(Ast.Call c, Scope scope, @Nullable Type expected) {
        var fn = scope.fn;
        var explicitArgs = new ArrayList<Type>();
        for (var ta : c.typeArgs) explicitArgs.add(a.resolveType(ta, a.stmts.typeCtx(scope)));
        List<MethodSym> cands;
        Type site;
        var isStatic = false;
        Expr receiver = null;
        var isBase = false;
        if (c.target == null) {
            var local = scope.find(c.name);
            if (local != null) {
                var name = new Ast.Name(c.name);
                name.line = c.line;
                name.col = c.col;
                var t = ex.attrib(name, null, scope);
                c.calleeSym = local;
                return invokeDelegate(c, t, c.args, scope);
            }
            var lf = scope.findFunction(c.name);
            if (lf != null) {
                cands = List.of(lf);
                site = Type.UNKNOWN;
                isStatic = true;
                if (lf.local != null && lf.local.owner != fn.info) lf.local.captured = true;
            } else {
                cands = new ArrayList<>();
                site = Type.UNKNOWN;
                for (var k = fn.cls; k != null && cands.isEmpty(); k = k.outer) {
                    var ksite = ex.thisType(k);
                    var f = findField(ksite, c.name);
                    var p = f == null ? a.findProperty(ksite, c.name) : null;
                    if (f != null || p != null) {
                        var name = new Ast.Name(c.name);
                        name.line = c.line;
                        name.col = c.col;
                        var t = ex.attrib(name, null, scope);
                        c.calleeSym = f != null ? f : p;
                        if (a.isDelegate(t)) return invokeDelegate(c, t, c.args, scope);
                        a.errorAt(c.nameLine, c.nameCol, c.nameCol + c.name.length(), "error CS1955: Non-invocable member '" + CsAttr.qualifiedDisplay(k) + "." + c.name + "' cannot be used like a method.");
                        return Type.UNKNOWN;
                    }
                    var ms = findMethods(ksite, c.name);
                    if (!ms.isEmpty()) {
                        cands.addAll(ms);
                        site = ksite;
                        isStatic = fn.isStatic || k != fn.cls;
                        c.outerLevels = k == fn.cls ? 0 : 1;
                    }
                }
                if (cands.isEmpty()) {
                    for (var imp : a.imports) {
                        if (!imp.isStatic) continue;
                        var holder = classByName(imp.name);
                        if (holder == null) continue;
                        var ms = findMethods(new ClassType(holder, List.of()), c.name);
                        if (!ms.isEmpty()) {
                            cands.addAll(ms);
                            site = new ClassType(holder, List.of());
                            isStatic = true;
                            break;
                        }
                    }
                }
                if (cands.isEmpty()) {
                    args(c.args, scope);
                    a.errorAt(c.nameLine, c.nameCol, c.nameCol + c.name.length(), "error CS0103: The name '" + c.name + "' does not exist in the current context");
                    return Type.UNKNOWN;
                }
            }
        } else if (c.target instanceof Ast.Super) {
            ex.attrib(c.target, null, scope);
            isBase = true;
            site = fn.cls.superclass == null ? a.types.objectType() : fn.cls.superclass;
            cands = findMethods(site, c.name);
            receiver = c.target;
        } else {
            var tt = targetType(c.target, scope);
            if (tt.isUnknown()) {
                args(c.args, scope);
                return Type.UNKNOWN;
            }
            if (tt instanceof Type.PackageName pn) {
                args(c.args, scope);
                a.error(c.target, "error CS0234: The type or namespace name '" + c.name + "' does not exist in the namespace '" + pn.name + "' (are you missing an assembly reference?)");
                return Type.UNKNOWN;
            }
            var isType = tt instanceof Type.TypeName;
            site = Type.resolve(isType ? ((Type.TypeName) tt).of : tt);
            if (site == Type.NULL || site.isVoid()) {
                args(c.args, scope);
                a.errorAt(c.nameLine, c.nameCol, c.nameCol + 1, "error CS0023: Operator '.' cannot be applied to operand of type '" + CsAttr.show(site) + "'");
                return Type.UNKNOWN;
            }
            if (c.nullCond && a.isNullable(site)) site = a.nullableInner(site);
            isStatic = isType;
            receiver = isType ? null : c.target;
            var f = findField(site, c.name);
            var p = f == null ? a.findProperty(site, c.name) : null;
            if ((f != null || p != null) && findMethods(site, c.name).isEmpty()) {
                var sel = new Ast.Select(c.target, c.name, c.nullCond);
                sel.line = c.line;
                sel.col = c.col;
                sel.pline = c.nameLine;
                sel.pcol = c.nameCol;
                var t = select(sel, scope);
                c.calleeSym = f != null ? f : p;
                if (a.isDelegate(t)) {
                    selectCallees.put(c, sel);
                    return invokeDelegate(c, t, c.args, scope);
                }
                c.calleeSym = null;
                if (isType || !a.extensions.containsKey(c.name)) {
                    a.errorAt(c.nameLine, c.nameCol, c.nameCol + c.name.length(), "error CS1955: Non-invocable member '" + CsAttr.show(site) + "." + c.name + "' cannot be used like a method.");
                    return Type.UNKNOWN;
                }
            }
            cands = findMethods(site, c.name);
            if (!cands.isEmpty()) {
                var anyOk = false;
                for (var m : cands) {
                    if (m.isStatic() == isType || m.template != null && isType == m.isStatic()) anyOk = true;
                }
                if (!anyOk && !isType && !extensionsFor(c.name, site).isEmpty()) {
                    cands = new ArrayList<>();
                } else if (!anyOk && !isType) {
                    var m = cands.get(0);
                    args(c.args, scope);
                    a.errorAt(c.nameLine, c.nameCol, c.nameCol + c.name.length(), "error CS0176: Member '" + CsAttr.methodDisplay(m) + "' cannot be accessed with an instance reference; qualify it with a type name instead");
                    return Type.UNKNOWN;
                } else if (!anyOk) {
                    var m = cands.get(0);
                    args(c.args, scope);
                    a.errorAt(c.nameLine, c.nameCol, c.nameCol + c.name.length(), "error CS0120: An object reference is required for the non-static field, method, or property '" + CsAttr.methodDisplay(m) + "'");
                    return Type.UNKNOWN;
                }
            }
        }
        var args = args(c.args, scope);
        if (!cands.isEmpty()) {
            var filtered = new ArrayList<MethodSym>();
            for (var m : cands) {
                if (c.target == null || isBase || m.isStatic() == isStatic) filtered.add(m);
            }
            if (filtered.isEmpty()) filtered.addAll(cands);
            var applicable = c.target != null && !isStatic && !isBase ? quietResolve(filtered, args, explicitArgs, site, scope) : null;
            if (applicable != null || c.target == null || isStatic || isBase || extensionsFor(c.name, site).isEmpty()) {
                var r = applicable != null ? applicable : resolve(filtered, args, explicitArgs, site, c, c.name, scope, false);
                if (r == null) return Type.UNKNOWN;
                return finishCall(c, r, args, site, scope, expected);
            }
        }
        if (c.target != null && !isStatic) {
            var ext = extensionsFor(c.name, site);
            if (!ext.isEmpty()) {
                var recvArg = new Ast.Arg(null, 0, c.target);
                var all = new ArrayList<Arg>();
                var ra = new Arg(recvArg);
                ra.type = c.target.type;
                all.add(ra);
                all.addAll(args);
                var r = resolve(ext, all, explicitArgs, Type.UNKNOWN, c, c.name, scope, true);
                if (r == null) return Type.UNKNOWN;
                c.extensionCall = true;
                return finishCall(c, r, all, Type.UNKNOWN, scope, expected);
            }
        }
        notFound(c, site, isStatic, c.name);
        return Type.UNKNOWN;
    }

    final Map<Ast.Call, Ast.Select> selectCallees = new IdentityHashMap<>();

    private List<MethodSym> extensionsFor(String name, Type site) {
        var list = a.extensions.get(name);
        if (list == null) return List.of();
        var out = new ArrayList<MethodSym>();
        for (var m : list) {
            if (m.params.isEmpty()) continue;
            var first = m.params.get(0);
            if (couldBind(site, first)) out.add(m);
        }
        return out;
    }

    private boolean couldBind(Type site, Type param) {
        param = Type.resolve(param);
        if (param instanceof TypeVar) return true;
        var pc = param.classSym();
        if (pc == null) return ex.implicitConv(site, param, null);
        if (a.asSuper(site, pc) != null) return true;
        return ex.implicitConv(site, param, null);
    }

    private Type finishCall(Ast.Call c, Resolved r, List<Arg> args, Type site, Scope scope, @Nullable Type expected) {
        c.method = r.method;
        c.ordered = r.ordered;
        c.varargsCall = r.expanded;
        var m = r.method;
        if (!m.typeParams.isEmpty()) {
            var targs = new ArrayList<Type>();
            for (var tv : m.typeParams) targs.add(r.map.getOrDefault(tv, Type.UNKNOWN));
            ex.typeArgs.put(c, targs);
        }
        if (c.target == null && !m.isStatic() && m.local == null && scope.fn.isStatic && c.outerLevels == 0) {
            a.errorAt(c.nameLine, c.nameCol, c.nameCol + c.name.length(), "error CS0120: An object reference is required for the non-static field, method, or property '" + CsAttr.methodDisplay(m) + "'");
        }
        if (c.target == null && !m.isStatic() && m.local == null) ex.markThis(scope);
        checkAccessMethod(m, scope, c);
        if (m.isAbstract() && c.target instanceof Ast.Super) {
            a.error(c, "error CS0205: Cannot call an abstract base member: '" + CsAttr.methodDisplay(m) + "'");
        }
        var siteMap = new HashMap<TypeVar, Type>(Types.siteBindings(asSuperSite(site, m.owner)));
        siteMap.putAll(r.map);
        var ret = Types.subst(m.ret, siteMap);
        if (m.isAsync && m.decl != null && ret.isVoid()) ret = Type.VOID;
        if (c.nullCond) ret = liftNull(ret);
        return ret;
    }

    private void checkAccessMethod(MethodSym m, Scope scope, Ast.Call c) {
        if (m.owner.library || m.local != null) return;
        if (m.has(Sym.PRIVATE) && outermost(m.owner) != outermost(scope.fn.cls)) {
            a.errorAt(c.nameLine, c.nameCol, c.nameCol + c.name.length(), "error CS0122: '" + CsAttr.methodDisplay(m) + "' is inaccessible due to its protection level");
        } else if (m.has(Sym.PROTECTED) && !isSubclassOrNested(scope.fn.cls, m.owner)) {
            a.errorAt(c.nameLine, c.nameCol, c.nameCol + c.name.length(), "error CS0122: '" + CsAttr.methodDisplay(m) + "' is inaccessible due to its protection level");
        }
    }

    private Type invokeDelegate(Ast.Call c, Type t, List<Ast.Arg> nodes, Scope scope) {
        var inv = a.delegateInvoke(t);
        if (inv == null) {
            args(nodes, scope);
            if (!t.isUnknown()) a.errorAt(c.nameLine, c.nameCol, c.nameCol + c.name.length(), "error CS1955: Non-invocable member '" + c.name + "' cannot be used like a method.");
            return Type.UNKNOWN;
        }
        var args = args(nodes, scope);
        var r = resolve(List.of(inv), args, List.of(), t, c, c.name, scope, false);
        if (r == null) return Type.UNKNOWN;
        c.method = inv;
        c.ordered = r.ordered;
        c.varargsCall = r.expanded;
        var ret = Types.subst(inv.ret, Types.siteBindings(t));
        return c.nullCond ? liftNull(ret) : ret;
    }

    Type invoke(Ast.Invoke iv, Scope scope) {
        var t = ex.attrib(iv.callee, null, scope);
        if (t instanceof Type.FuncType && groups.containsKey(iv.callee)) {
            var g = groups.get(iv.callee);
            var args = args(iv.args, scope);
            var r = resolve(g.methods, args, List.of(), g.site, iv, "Invoke", scope, false);
            if (r == null) return Type.UNKNOWN;
            iv.method = r.method;
            iv.ordered = r.ordered;
            return Types.subst(r.method.ret, r.map);
        }
        var inv = a.delegateInvoke(t);
        if (inv == null) {
            args(iv.args, scope);
            if (!t.isUnknown()) a.error(iv, "error CS0149: Method name expected");
            return Type.UNKNOWN;
        }
        var args = args(iv.args, scope);
        var r = resolve(List.of(inv), args, List.of(), t, iv, "Invoke", scope, false);
        if (r == null) return Type.UNKNOWN;
        iv.method = inv;
        iv.ordered = r.ordered;
        return Types.subst(inv.ret, Types.siteBindings(t));
    }

    private static final class Trial {
        final MethodSym m;
        boolean ok;
        boolean expanded;
        final int[] paramOf;
        final List<Type> formals = new ArrayList<>();
        Map<TypeVar, Type> map = new HashMap<>();
        int defaultsUsed;
        @Nullable String error;
        int badArg = -1;
        @Nullable Type badFrom;
        @Nullable Type badTo;
        boolean arityProblem;
        @Nullable String missingParam;
        @Nullable String badName;

        Trial(MethodSym m, int n) {
            this.m = m;
            this.paramOf = new int[n];
        }
    }

    private @Nullable Resolved quietResolve(List<MethodSym> cands, List<Arg> args, List<Type> explicit, Type site, Scope scope) {
        var mark = a.diags.mark();
        var best = pick(cands, args, explicit, site, scope);
        a.diags.reset(mark);
        if (best == null || best.size() != 1) return null;
        return finish(best.get(0), args, scope);
    }

    @Nullable Resolved resolve(List<MethodSym> cands, List<Arg> args, List<Type> explicit, Type site, Ast.Node at, String name, Scope scope, boolean extension) {
        for (var arg : args) {
            if (!arg.pending && arg.type.isUnknown()) {
                for (var x : args) {
                    if (x.pending) attribPendingAlone(x, scope);
                }
                return null;
            }
        }
        var mark = a.diags.mark();
        var best = pick(cands, args, explicit, site, scope);
        a.diags.reset(mark);
        if (best == null || best.isEmpty()) {
            reportFailure(cands, args, explicit, site, at, name, scope, extension);
            for (var x : args) {
                if (x.pending) attribPendingAlone(x, scope);
            }
            return null;
        }
        if (best.size() > 1) {
            var line = at instanceof Ast.Call c && c.nameLine > 0 ? c.nameLine : at.line;
            var col = at instanceof Ast.Call c2 && c2.nameLine > 0 ? c2.nameCol : at.col;
            a.errorAt(line, col, col + 1, "error CS0121: The call is ambiguous between the following methods or properties: '" + display(best.get(0).m) + "' and '" + display(best.get(1).m) + "'");
        }
        return finish(best.get(0), args, scope);
    }

    private static String display(MethodSym m) {
        return CsAttr.methodDisplay(m);
    }

    private void attribPendingAlone(Arg arg, Scope scope) {
        if (arg.e instanceof Ast.Lambda || arg.e instanceof Ast.DeclExpr) return;
        if (arg.type instanceof Type.FuncType) return;
        var mark = a.diags.mark();
        ex.attrib(arg.e, null, scope);
        a.diags.reset(mark);
    }

    private @Nullable List<Trial> pick(List<MethodSym> cands, List<Arg> args, List<Type> explicit, Type site, Scope scope) {
        var ok = new ArrayList<Trial>();
        for (var m : cands) {
            if (!explicit.isEmpty() && m.typeParams.size() != explicit.size()) continue;
            var tr = trial(m, args, explicit, site, scope, false);
            if (tr.ok) {
                ok.add(tr);
                continue;
            }
            if (m.varargs) {
                var tx = trial(m, args, explicit, site, scope, true);
                if (tx.ok) ok.add(tx);
            }
        }
        if (ok.isEmpty()) return null;
        var reduced = new ArrayList<Trial>();
        for (var t : ok) {
            var hidden = false;
            for (var o : ok) {
                if (o != t && !o.m.isExtension && !t.m.isExtension && o.m.owner != t.m.owner && a.types.isSubclass(o.m.owner, t.m.owner) && !o.m.owner.isInterface()) hidden = true;
            }
            if (!hidden) reduced.add(t);
        }
        if (reduced.isEmpty()) reduced = ok;
        var best = new ArrayList<Trial>();
        for (var t : reduced) {
            var dominated = false;
            for (var o : reduced) {
                if (o != t && better(o, t, args)) {
                    dominated = true;
                    break;
                }
            }
            if (!dominated) best.add(t);
        }
        if (best.size() > 1) {
            var first = best.get(0);
            var allSame = true;
            for (var t : best) {
                if (!sameFormals(t, first)) allSame = false;
            }
            if (allSame) return List.of(first);
        }
        return best;
    }

    private boolean sameFormals(Trial x, Trial y) {
        if (x.formals.size() != y.formals.size()) return false;
        for (var i = 0; i < x.formals.size(); i++) {
            if (!Type.same(x.formals.get(i), y.formals.get(i))) return false;
        }
        return true;
    }

    private boolean better(Trial x, Trial y, List<Arg> args) {
        var anyBetter = false;
        for (var i = 0; i < args.size(); i++) {
            var tx = x.formals.get(i);
            var ty = y.formals.get(i);
            if (Type.same(tx, ty)) continue;
            var cmp = betterConversion(args.get(i), tx, ty);
            if (cmp < 0) return false;
            if (cmp > 0) anyBetter = true;
        }
        if (anyBetter) return true;
        if (x.m.typeParams.isEmpty() && !y.m.typeParams.isEmpty()) return true;
        if (!x.expanded && y.expanded) return true;
        if (x.defaultsUsed < y.defaultsUsed && sameUpTo(x, y, args.size())) return true;
        if (moreSpecific(x.m, y.m)) return true;
        return false;
    }

    private boolean sameUpTo(Trial x, Trial y, int n) {
        for (var i = 0; i < n; i++) {
            if (!Type.same(x.formals.get(i), y.formals.get(i))) return false;
        }
        return true;
    }

    private boolean moreSpecific(MethodSym x, MethodSym y) {
        if (x.params.size() != y.params.size()) return false;
        var any = false;
        for (var i = 0; i < x.params.size(); i++) {
            var px = x.params.get(i);
            var py = y.params.get(i);
            if (py instanceof TypeVar && !(px instanceof TypeVar)) {
                any = true;
            } else if (px instanceof TypeVar && !(py instanceof TypeVar)) {
                return false;
            }
        }
        return any;
    }

    private int betterConversion(Arg arg, Type t1, Type t2) {
        var s = arg.pending ? null : Type.resolve(arg.type);
        if (s != null && !s.isUnknown()) {
            var e1 = Type.same(s, t1);
            var e2 = Type.same(s, t2);
            if (e1 && !e2) return 1;
            if (e2 && !e1) return -1;
        }
        if (arg.e instanceof Ast.Lambda) {
            var i1 = a.delegateInvoke(t1);
            var i2 = a.delegateInvoke(t2);
            if (i1 != null && i2 != null) {
                var r1 = Types.subst(i1.ret, Types.siteBindings(t1));
                var r2 = Types.subst(i2.ret, Types.siteBindings(t2));
                if (r1.isVoid() != r2.isVoid()) return 0;
                var inferred = lambdaReturns.get(arg.e);
                if (inferred != null && !inferred.isUnknown()) {
                    var e1 = Type.same(inferred, r1);
                    var e2 = Type.same(inferred, r2);
                    if (e1 && !e2) return 1;
                    if (e2 && !e1) return -1;
                }
                return betterTarget(r1, r2);
            }
        }
        return betterTarget(t1, t2);
    }

    private int betterTarget(Type t1, Type t2) {
        t1 = Type.resolve(t1);
        t2 = Type.resolve(t2);
        var c12 = ex.implicitConv(t1, t2, null);
        var c21 = ex.implicitConv(t2, t1, null);
        if (c12 && !c21) return 1;
        if (c21 && !c12) return -1;
        if (t1 instanceof Type.Prim p1 && t2 instanceof Type.Prim p2) {
            if (signedBetter(p1.tag, p2.tag)) return 1;
            if (signedBetter(p2.tag, p1.tag)) return -1;
        }
        return 0;
    }

    private static boolean signedBetter(int s, int u) {
        return switch (s) {
            case Type.T_BYTE -> u == Type.T_UBYTE || u == Type.T_USHORT || u == Type.T_UINT || u == Type.T_ULONG;
            case Type.T_SHORT -> u == Type.T_USHORT || u == Type.T_UINT || u == Type.T_ULONG;
            case Type.T_INT -> u == Type.T_UINT || u == Type.T_ULONG;
            case Type.T_LONG -> u == Type.T_ULONG;
            default -> false;
        };
    }

    private final Map<Expr, Type> lambdaReturns = new IdentityHashMap<>();

    private Trial trial(MethodSym m, List<Arg> args, List<Type> explicit, Type site, Scope scope, boolean expanded) {
        var n = m.params.size();
        var tr = new Trial(m, args.size());
        tr.expanded = expanded;
        var used = new boolean[n];
        var sawNamed = false;
        for (var i = 0; i < args.size(); i++) {
            var arg = args.get(i);
            var nm = arg.node.name;
            int pi;
            if (nm != null) {
                sawNamed = true;
                pi = m.paramNames.indexOf(nm);
                if (pi < 0) {
                    tr.error = "name";
                    tr.badName = nm;
                    return tr;
                }
            } else if (expanded && i >= n - 1) {
                pi = n - 1;
            } else {
                pi = i;
            }
            if (pi >= n) {
                tr.arityProblem = true;
                return tr;
            }
            if (used[pi] && !(expanded && pi == n - 1)) {
                tr.error = "duplicate";
                return tr;
            }
            used[pi] = true;
            tr.paramOf[i] = pi;
        }
        for (var pi = 0; pi < n; pi++) {
            if (used[pi]) continue;
            if (m.varargs && pi == n - 1) {
                if (!expanded && m.defaults.get(pi) == null) {
                    tr.arityProblem = true;
                    return tr;
                }
                continue;
            }
            if (pi < m.defaults.size() && m.defaults.get(pi) != null) {
                tr.defaultsUsed++;
                continue;
            }
            tr.arityProblem = true;
            tr.missingParam = m.paramNames.get(pi);
            return tr;
        }
        var map = new HashMap<TypeVar, Type>(Types.siteBindings(asSuperSite(site, m.owner)));
        if (!m.typeParams.isEmpty()) {
            if (!explicit.isEmpty()) {
                for (var i = 0; i < m.typeParams.size(); i++) map.put(m.typeParams.get(i), explicit.get(i));
            } else {
                var inferred = infer(m, args, tr, map, scope, expanded);
                if (inferred == null) {
                    tr.error = "infer";
                    return tr;
                }
                map.putAll(inferred);
            }
        }
        tr.map = map;
        for (var i = 0; i < args.size(); i++) {
            var arg = args.get(i);
            var pi = tr.paramOf[i];
            var pt = Types.subst(m.params.get(pi), map);
            if (expanded && pi == n - 1) pt = pt instanceof Type.ArrayType at ? at.elem : Type.UNKNOWN;
            tr.formals.add(pt);
            var rk = m.refKind(pi);
            if (rk != arg.node.refKind && !(rk == 3 && arg.node.refKind == 0)) {
                tr.error = "ref";
                tr.badArg = i;
                return tr;
            }
            if (rk == 1 || rk == 2) {
                if (arg.e instanceof Ast.DeclExpr de) {
                    if (!CsExprs.isVarType(de.declType)) {
                        var dt = a.resolveType(de.declType, a.stmts.typeCtx(scope));
                        if (!Type.same(dt, pt) && !pt.isUnknown() && !dt.isUnknown()) {
                            tr.badArg = i;
                            tr.badFrom = dt;
                            tr.badTo = pt;
                            return tr;
                        }
                    }
                    continue;
                }
                if (!arg.pending && !Type.same(arg.type, pt) && !arg.type.isUnknown() && !pt.isUnknown() && !(pt instanceof TypeVar)) {
                    tr.badArg = i;
                    tr.badFrom = arg.type;
                    tr.badTo = pt;
                    return tr;
                }
                continue;
            }
            if (!fits(arg, pt, scope)) {
                tr.badArg = i;
                tr.badFrom = arg.pending ? null : arg.type;
                tr.badTo = pt;
                return tr;
            }
        }
        if (sawNamed) tr.defaultsUsed += 0;
        tr.ok = true;
        return tr;
    }

    private boolean fits(Arg arg, Type pt, Scope scope) {
        pt = Type.resolve(pt);
        if (pt.isUnknown()) return true;
        var e = arg.e;
        if (e instanceof Ast.Lambda lam) return lambdaFits(lam, pt, scope);
        if (arg.type instanceof Type.FuncType) return groupFits(e, pt);
        if (e instanceof Ast.Default) return true;
        if (e instanceof Ast.New nw && nw.typeNode instanceof Ast.VarTypeNode) return pt.classSym() != null || pt instanceof Type.Prim;
        if (e instanceof Ast.CollectionExpr) return a.elementType(pt) != null;
        if (e instanceof Ast.Tuple) {
            var mark = a.diags.mark();
            var t = ex.attrib(e, pt, scope);
            var ok = a.diags.mark() == mark && ex.implicitConv(t, pt, e);
            a.diags.reset(mark);
            return ok;
        }
        if (arg.pending) return true;
        return ex.implicitConv(arg.type, pt, e);
    }

    private boolean lambdaFits(Ast.Lambda lam, Type pt, Scope scope) {
        var inv = a.delegateInvoke(pt);
        if (inv == null) return false;
        if (inv.params.size() != lam.params.size()) return false;
        var map = Types.siteBindings(pt);
        var ptypes = new ArrayList<Type>();
        for (var p : inv.params) ptypes.add(Types.subst(p, map));
        if (lam.explicitTypes) {
            for (var i = 0; i < lam.params.size(); i++) {
                var tn = lam.params.get(i).typeNode;
                if (tn == null) continue;
                var t = a.resolveType(tn, a.stmts.typeCtx(scope));
                if (!Type.same(t, ptypes.get(i)) && !ptypes.get(i).isUnknown()) return false;
            }
        }
        var ret = Types.subst(inv.ret, map);
        var mark = a.diags.mark();
        try {
            var inferred = lambdaBodyType(lam, ptypes, scope);
            lambdaReturns.put(lam, inferred.type);
            if (a.diags.mark() != mark && !inferred.bodyErrorsOnlyFromTarget) return false;
            if (ret.isVoid()) {
                if (lam.exprBody != null) return isStatementLike(lam.exprBody);
                return !inferred.returnsValue;
            }
            if (lam.exprBody == null && !inferred.returnsValue && !inferred.throwsOnly) return false;
            if (inferred.type.isVoid()) return false;
            if (inferred.type.isUnknown()) return true;
            return ex.implicitConv(inferred.type, ret, lam.exprBody) || inferred.anyLiteral && implicitAllReturns(lam, ret, ptypes, scope);
        } finally {
            a.diags.reset(mark);
        }
    }

    private boolean implicitAllReturns(Ast.Lambda lam, Type ret, List<Type> ptypes, Scope scope) {
        var mark = a.diags.mark();
        try {
            attribLambda(lam, ptypes, ret, scope);
            return a.diags.mark() == mark;
        } finally {
            a.diags.reset(mark);
        }
    }

    private static boolean isStatementLike(Expr e) {
        return e instanceof Ast.Assign || e instanceof Ast.Call || e instanceof Ast.Invoke || e instanceof Ast.IncDec || e instanceof Ast.New || e instanceof Ast.Await
            || e instanceof Ast.ThrowExpr;
    }

    private boolean groupFits(Expr e, Type pt) {
        var g = groups.get(e);
        if (g == null) return false;
        var inv = a.delegateInvoke(pt);
        if (inv == null) return false;
        return pickGroupMethod(g, pt) != null;
    }

    @Nullable MethodSym pickGroupMethod(Group g, Type delegateType) {
        var inv = a.delegateInvoke(delegateType);
        if (inv == null) return null;
        var map = Types.siteBindings(delegateType);
        var want = new ArrayList<Type>();
        for (var p : inv.params) want.add(Types.subst(p, map));
        var ret = Types.subst(inv.ret, map);
        for (var m : g.methods) {
            var offset = m.isExtension && g.receiver != null ? 1 : 0;
            if (m.params.size() - offset != want.size()) continue;
            var mm = new HashMap<TypeVar, Type>(Types.siteBindings(asSuperSite(g.site, m.owner)));
            if (!m.typeParams.isEmpty()) {
                for (var i = 0; i < want.size(); i++) unify(m.params.get(i + offset), want.get(i), mm, m.typeParams);
                if (offset == 1) unify(m.params.get(0), g.site, mm, m.typeParams);
            }
            var ok = true;
            for (var i = 0; i < want.size(); i++) {
                var pt = Types.subst(m.params.get(i + offset), mm);
                if (!ex.implicitConv(want.get(i), pt, null) || a.isValueType(want.get(i)) != a.isValueType(pt) && !Type.same(want.get(i), pt)) ok = false;
            }
            var mr = Types.subst(m.ret, mm);
            if (ok && (ret.isVoid() || ex.implicitConv(mr, ret, null) && !mr.isVoid())) return m;
        }
        return null;
    }

    private void unify(Type param, Type actual, Map<TypeVar, Type> map, List<TypeVar> vars) {
        param = Type.resolve(param);
        actual = Type.resolve(actual);
        if (param instanceof TypeVar tv && vars.contains(tv)) {
            if (!map.containsKey(tv) && !actual.isUnknown() && actual != Type.NULL) map.put(tv, actual);
            return;
        }
        if (param instanceof Type.ArrayType pa && actual instanceof Type.ArrayType aa) {
            unify(pa.elem, aa.elem, map, vars);
            return;
        }
        if (param instanceof ClassType pc && !pc.args.isEmpty()) {
            var sup = a.asSuper(actual, pc.sym);
            if (sup != null && sup.args.size() == pc.args.size()) {
                for (var i = 0; i < pc.args.size(); i++) unify(pc.args.get(i), sup.args.get(i), map, vars);
            } else if (a.isNullable(param) && !a.isNullable(actual)) {
                unify(pc.args.get(0), actual, map, vars);
            }
        }
    }

    private @Nullable Map<TypeVar, Type> infer(MethodSym m, List<Arg> args, Trial tr, Map<TypeVar, Type> siteMap, Scope scope, boolean expanded) {
        var vars = m.typeParams;
        var bounds = new LinkedHashMap<TypeVar, List<Type>>();
        var exact = new LinkedHashMap<TypeVar, Type>();
        for (var tv : vars) bounds.put(tv, new ArrayList<>());
        var n = m.params.size();
        for (var i = 0; i < args.size(); i++) {
            var arg = args.get(i);
            if (arg.pending) continue;
            var pi = tr.paramOf[i];
            var pt = Types.subst(m.params.get(pi), siteMap);
            if (expanded && pi == n - 1 && pt instanceof Type.ArrayType at) pt = at.elem;
            lowerBound(arg.type, pt, bounds, exact, vars);
        }
        var fixed = new HashMap<TypeVar, Type>();
        for (var round = 0; round < 8; round++) {
            var progress = false;
            for (var i = 0; i < args.size(); i++) {
                var arg = args.get(i);
                if (!arg.pending) continue;
                var pi = tr.paramOf[i];
                var pt = Types.subst(m.params.get(pi), siteMap);
                if (expanded && pi == n - 1 && pt instanceof Type.ArrayType at) pt = at.elem;
                var inv = a.delegateInvoke(pt);
                if (inv == null) continue;
                var dmap = Types.siteBindings(pt);
                var inputs = new ArrayList<Type>();
                var ready = true;
                for (var p : inv.params) {
                    var t = Types.subst(Types.subst(p, dmap), current(bounds, exact, fixed, vars));
                    if (containsVar(t, vars)) ready = false;
                    inputs.add(t);
                }
                if (!ready) continue;
                var retT = Types.subst(inv.ret, dmap);
                if (!containsVar(retT, vars)) continue;
                if (alreadyInferred(retT, bounds, exact, vars)) continue;
                Type out = null;
                if (arg.e instanceof Ast.Lambda lam) {
                    if (lam.params.size() != inputs.size()) return null;
                    var mark = a.diags.mark();
                    var inferred = lambdaBodyType(lam, inputs, scope);
                    a.diags.reset(mark);
                    out = inferred.type;
                } else if (arg.type instanceof Type.FuncType) {
                    var g = groups.get(arg.e);
                    if (g != null) {
                        for (var gm : g.methods) {
                            if (gm.params.size() == inputs.size()) {
                                out = Types.subst(gm.ret, Types.siteBindings(g.site));
                                break;
                            }
                        }
                    }
                }
                if (out != null && !out.isUnknown() && !out.isVoid()) {
                    lowerBound(out, retT, bounds, exact, vars);
                    progress = true;
                }
            }
            if (!progress) break;
        }
        var result = new HashMap<TypeVar, Type>();
        for (var tv : vars) {
            var e = exact.get(tv);
            if (e != null) {
                result.put(tv, e);
                continue;
            }
            var bs = bounds.getOrDefault(tv, List.of());
            Type best = null;
            for (var b : bs) {
                if (b == Type.NULL || b.isUnknown()) continue;
                var all = true;
                for (var o : bs) {
                    if (o == Type.NULL || o.isUnknown()) continue;
                    if (!ex.implicitConv(o, b, null)) all = false;
                }
                if (all) {
                    best = b;
                    break;
                }
            }
            if (best == null) {
                var onlyNull = !bs.isEmpty() && bs.stream().allMatch(x -> x == Type.NULL);
                if (onlyNull) return null;
                if (bs.stream().anyMatch(Type::isUnknown)) {
                    result.put(tv, Type.UNKNOWN);
                    continue;
                }
                return null;
            }
            result.put(tv, best);
        }
        return result;
    }

    private Map<TypeVar, Type> current(Map<TypeVar, List<Type>> bounds, Map<TypeVar, Type> exact, Map<TypeVar, Type> fixed, List<TypeVar> vars) {
        var m = new HashMap<TypeVar, Type>();
        for (var tv : vars) {
            var e = exact.get(tv);
            if (e != null) {
                m.put(tv, e);
                continue;
            }
            var bs = bounds.get(tv);
            if (bs == null || bs.isEmpty()) continue;
            Type best = null;
            for (var b : bs) {
                if (b == Type.NULL || b.isUnknown()) continue;
                var all = true;
                for (var o : bs) {
                    if (o != Type.NULL && !o.isUnknown() && !ex.implicitConv(o, b, null)) all = false;
                }
                if (all) {
                    best = b;
                    break;
                }
            }
            if (best != null) m.put(tv, best);
        }
        return m;
    }

    private boolean alreadyInferred(Type t, Map<TypeVar, List<Type>> bounds, Map<TypeVar, Type> exact, List<TypeVar> vars) {
        t = Type.resolve(t);
        if (t instanceof TypeVar tv && vars.contains(tv)) return exact.containsKey(tv) || !bounds.getOrDefault(tv, List.of()).isEmpty();
        return false;
    }

    private static boolean containsVar(Type t, List<TypeVar> vars) {
        t = Type.resolve(t);
        if (t instanceof TypeVar tv) return vars.contains(tv);
        if (t instanceof Type.ArrayType at) return containsVar(at.elem, vars);
        if (t instanceof ClassType ct) {
            for (var x : ct.args) {
                if (containsVar(x, vars)) return true;
            }
        }
        return false;
    }

    private void lowerBound(Type from, Type to, Map<TypeVar, List<Type>> bounds, Map<TypeVar, Type> exact, List<TypeVar> vars) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (from.isUnknown()) {
            if (to instanceof TypeVar tv && vars.contains(tv)) bounds.computeIfAbsent(tv, k -> new ArrayList<>()).add(Type.UNKNOWN);
            return;
        }
        if (to instanceof TypeVar tv && vars.contains(tv)) {
            bounds.computeIfAbsent(tv, k -> new ArrayList<>()).add(from);
            return;
        }
        if (!containsVar(to, vars)) return;
        if (to instanceof Type.ArrayType ta && from instanceof Type.ArrayType fa) {
            if (a.isValueType(fa.elem)) exactBound(fa.elem, ta.elem, bounds, exact, vars);
            else lowerBound(fa.elem, ta.elem, bounds, exact, vars);
            return;
        }
        if (to instanceof ClassType tc) {
            if (a.isNullable(to)) {
                lowerBound(a.isNullable(from) ? a.nullableInner(from) : from, tc.args.get(0), bounds, exact, vars);
                return;
            }
            var sup = a.asSuper(from, tc.sym);
            if (sup == null || sup.args.size() != tc.args.size()) return;
            for (var i = 0; i < tc.args.size(); i++) {
                var variance = i < tc.sym.typeParams.size() ? tc.sym.typeParams.get(i).owner : null;
                var fa = sup.args.get(i);
                if ("out".equals(variance) && !a.isValueType(fa)) lowerBound(fa, tc.args.get(i), bounds, exact, vars);
                else exactBound(fa, tc.args.get(i), bounds, exact, vars);
            }
        }
    }

    private void exactBound(Type from, Type to, Map<TypeVar, List<Type>> bounds, Map<TypeVar, Type> exact, List<TypeVar> vars) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (to instanceof TypeVar tv && vars.contains(tv)) {
            if (!from.isUnknown() && !exact.containsKey(tv)) exact.put(tv, from);
            return;
        }
        if (to instanceof Type.ArrayType ta && from instanceof Type.ArrayType fa) {
            exactBound(fa.elem, ta.elem, bounds, exact, vars);
            return;
        }
        if (to instanceof ClassType tc && from instanceof ClassType fc && fc.sym == tc.sym && fc.args.size() == tc.args.size()) {
            for (var i = 0; i < tc.args.size(); i++) exactBound(fc.args.get(i), tc.args.get(i), bounds, exact, vars);
        }
    }

    private Resolved finish(Trial tr, List<Arg> args, Scope scope) {
        var m = tr.m;
        var n = m.params.size();
        var ordered = new ArrayList<@Nullable Expr>();
        for (var i = 0; i < n; i++) ordered.add(null);
        var restArgs = new ArrayList<Expr>();
        for (var i = 0; i < args.size(); i++) {
            var arg = args.get(i);
            var pt = tr.formals.get(i);
            var pi = tr.paramOf[i];
            if (arg.e instanceof Ast.DeclExpr de) {
                var dt = CsExprs.isVarType(de.declType) ? pt : a.resolveType(de.declType, a.stmts.typeCtx(scope));
                if (!de.name.equals("_")) {
                    var local = a.stmts.declare(de.name, dt, de, scope);
                    local.assignments = 1;
                    de.sym = local;
                }
                de.type = dt;
            } else if (arg.e instanceof Ast.Lambda lam) {
                lambda(lam, pt, scope);
            } else if (arg.type instanceof Type.FuncType) {
                var g = groups.get(arg.e);
                if (g != null) {
                    var gm = pickGroupMethod(g, pt);
                    if (gm != null) groupTargets.put(arg.e, gm);
                }
                arg.e.type = pt;
            } else if (arg.pending) {
                ex.attribAs(arg.e, pt, scope);
            } else if (m.refKind(pi) == 0 || m.refKind(pi) == 3) {
                ex.checkConversion(arg.e, arg.type, pt);
            } else {
                ex.markAssigned(arg.e);
                if (arg.e instanceof Ast.Name nm && nm.sym instanceof LocalSym l && m.refKind(pi) == 1) l.read = true;
            }
            if (tr.expanded && pi == n - 1) restArgs.add(arg.e);
            else ordered.set(pi, arg.e);
        }
        if (tr.expanded) {
            var arr = new Ast.ArrayInit();
            arr.elems.addAll(restArgs);
            var pt = Types.subst(m.params.get(n - 1), tr.map);
            arr.type = pt;
            if (!restArgs.isEmpty()) {
                arr.line = restArgs.get(0).line;
                arr.col = restArgs.get(0).col;
            }
            ordered.set(n - 1, arr);
        }
        for (var i = 0; i < n; i++) {
            if (ordered.get(i) != null) continue;
            if (m.varargs && i == n - 1 && !tr.expanded) {
                var arr = new Ast.ArrayInit();
                arr.type = Types.subst(m.params.get(i), tr.map);
                ordered.set(i, arr);
                continue;
            }
            var d = i < m.defaults.size() ? m.defaults.get(i) : null;
            if (d != null) {
                var pt = Types.subst(m.params.get(i), tr.map);
                if (d.type.isUnknown() && d.constant == null) {
                    var fn = new Fn(null, m.owner, true, null, Type.VOID, false);
                    var mark = a.diags.mark();
                    ex.attribAs(d, pt, new Scope(null, fn));
                    a.diags.reset(mark);
                }
                ordered.set(i, d);
            }
        }
        return new Resolved(m, tr.map, ordered, tr.expanded, tr.formals);
    }

    private void reportFailure(List<MethodSym> cands, List<Arg> args, List<Type> explicit, Type site, Ast.Node at, String name, Scope scope, boolean extension) {
        var line = at instanceof Ast.Call c && c.nameLine > 0 ? c.nameLine : at.pline > 0 ? at.pline : at.line;
        var col = at instanceof Ast.Call c2 && c2.nameLine > 0 ? c2.nameCol : at.pline > 0 ? at.pcol : at.col;
        var shownName = at instanceof Ast.New nw ? CsAttr.show(nw.type) : name;
        var argc = extension ? args.size() - 1 : args.size();
        var mark = a.diags.mark();
        var trials = new ArrayList<Trial>();
        for (var m : cands) {
            var tr = trial(m, args, explicit, site, scope, false);
            if (!tr.ok && m.varargs) {
                var tx = trial(m, args, explicit, site, scope, true);
                if (tx.ok || tx.badArg >= 0 && tr.badArg < 0) tr = tx;
            }
            trials.add(tr);
        }
        a.diags.reset(mark);
        var withArity = new ArrayList<Trial>();
        for (var tr : trials) {
            if (!tr.arityProblem && tr.error == null || tr.badArg >= 0 || "infer".equals(tr.error)) withArity.add(tr);
        }
        if (withArity.isEmpty()) {
            for (var tr : trials) {
                if ("name".equals(tr.error)) {
                    a.errorAt(line, col, col + 1, "error CS1739: The best overload for '" + tr.m.name + "' does not have a parameter named '" + tr.badName + "'");
                    return;
                }
            }
            if (cands.size() == 1 && trials.get(0).missingParam != null) {
                var m = cands.get(0);
                if (at instanceof Ast.New) {
                    a.errorAt(at.line, at.col, at.col + 3, "error CS7036: There is no argument given that corresponds to the required parameter '" + trials.get(0).missingParam + "' of '" + display(m) + "'");
                } else {
                    a.errorAt(line, col, col + name.length(), "error CS7036: There is no argument given that corresponds to the required parameter '" + trials.get(0).missingParam + "' of '" + display(m) + "'");
                }
                return;
            }
            if (at instanceof Ast.New nw) {
                a.errorAt(at.pline > 0 ? at.pline : at.line, at.pline > 0 ? at.pcol : at.col, col + 1, "error CS1729: '" + CsAttr.show(nw.type) + "' does not contain a constructor that takes " + argc + " arguments");
                return;
            }
            if (cands.size() == 1 && cands.get(0).owner.isDelegate()) {
                a.errorAt(line, col, col + 1, "error CS1593: Delegate '" + CsAttr.show(site) + "' does not take " + argc + " arguments");
                return;
            }
            a.errorAt(line, col, col + name.length(), "error CS1501: No overload for method '" + name + "' takes " + argc + " arguments");
            return;
        }
        var tr = withArity.get(0);
        if ("infer".equals(tr.error)) {
            a.errorAt(line, col, col + name.length(), "error CS0411: The type arguments for method '" + display(tr.m) + "' cannot be inferred from the usage. Try specifying the type arguments explicitly.");
            return;
        }
        if (tr.badArg >= 0) {
            var arg = args.get(tr.badArg);
            var argNo = extension ? tr.badArg : tr.badArg + 1;
            if ("ref".equals(tr.error)) {
                var rk = tr.m.refKind(tr.paramOf[tr.badArg]);
                var kw = rk == 1 ? "ref" : rk == 2 ? "out" : "in";
                if (arg.node.refKind == 0) a.error(arg.e, "error CS1620: Argument " + argNo + " must be passed with the '" + kw + "' keyword");
                else a.error(arg.e, "error CS1615: Argument " + argNo + " may not be passed with the '" + (arg.node.refKind == 1 ? "ref" : arg.node.refKind == 2 ? "out" : "in") + "' keyword");
                return;
            }
            if (arg.e instanceof Ast.Lambda lam) {
                lambda(lam, tr.badTo == null ? Type.UNKNOWN : tr.badTo, scope);
                return;
            }
            if (arg.type instanceof Type.FuncType) {
                a.error(arg.e, "error CS1503: Argument " + argNo + ": cannot convert from 'method group' to '" + CsAttr.show(tr.badTo == null ? Type.UNKNOWN : tr.badTo) + "'");
                return;
            }
            var from = tr.badFrom == null ? arg.type : tr.badFrom;
            if (extension && tr.badArg == 0) {
                notFound(at, site.isUnknown() ? from : site, false, name);
                return;
            }
            a.error(arg.e, "error CS1503: Argument " + argNo + ": cannot convert from '" + CsAttr.show(from) + "' to '" + CsAttr.show(tr.badTo == null ? Type.UNKNOWN : tr.badTo) + "'");
            return;
        }
        a.errorAt(line, col, col + name.length(), "error CS1501: No overload for method '" + name + "' takes " + argc + " arguments");
    }

    static final class LambdaInfo {
        Type type = Type.UNKNOWN;
        boolean returnsValue;
        boolean throwsOnly;
        boolean anyLiteral;
        boolean bodyErrorsOnlyFromTarget;
    }

    LambdaInfo lambdaBodyType(Ast.Lambda lam, List<Type> ptypes, Scope scope) {
        var info = new LambdaInfo();
        var outer = scope.fn;
        var fn = new Fn(outer, outer.cls, outer.isStatic, null, Type.UNKNOWN, true);
        fn.returnTypes = new ArrayList<>();
        fn.isAsync = lam.isAsync;
        var ls = new Scope(scope, fn);
        declareLambdaParams(lam, ptypes, ls);
        if (lam.exprBody != null) {
            var t = ex.attribNatural(lam.exprBody, ls);
            info.type = lam.isAsync ? taskOf(t) : t;
            info.returnsValue = !t.isVoid();
            info.anyLiteral = lam.exprBody.constant != null;
            if (lam.exprBody instanceof Ast.ThrowExpr) {
                info.throwsOnly = true;
                info.type = Type.UNKNOWN;
            }
            return info;
        }
        var block = lam.blockBody;
        if (block == null) return info;
        a.stmts.block(block, ls);
        info.returnsValue = fn.returnsValue;
        var rts = fn.returnTypes;
        if (rts == null || rts.isEmpty()) {
            info.type = lam.isAsync ? a.libType("System.Threading.Tasks.Task") : Type.VOID;
            info.throwsOnly = !CsStmts.canCompleteNormally(block);
            if (info.throwsOnly && !lam.isAsync) info.type = Type.UNKNOWN;
            return info;
        }
        Type best = null;
        for (var t : rts) {
            if (t == Type.NULL || t.isUnknown()) continue;
            if (best == null || ex.implicitConv(best, t, null) && !ex.implicitConv(t, best, null)) best = t;
        }
        info.type = best == null ? Type.UNKNOWN : lam.isAsync ? taskOf(best) : best;
        return info;
    }

    private Type taskOf(Type t) {
        if (t.isVoid()) return a.libType("System.Threading.Tasks.Task");
        var c = a.libClass("System.Threading.Tasks.Task", 1);
        return c == null ? Type.UNKNOWN : new ClassType(c, List.of(t));
    }

    private void declareLambdaParams(Ast.Lambda lam, List<Type> ptypes, Scope ls) {
        for (var i = 0; i < lam.params.size(); i++) {
            var p = lam.params.get(i);
            var t = i < ptypes.size() ? ptypes.get(i) : Type.UNKNOWN;
            if (p.typeNode != null) t = a.resolveType(p.typeNode, a.stmts.typeCtx(ls));
            if (p.name.equals("_") && lam.params.size() > 1) {
                var d = new LocalSym("_", t);
                d.lua = "_";
                d.isParam = true;
                p.sym = d;
                continue;
            }
            var local = a.stmts.declare(p.name, t, p, ls);
            local.isParam = true;
            local.refKind = p.refKind;
            p.sym = local;
        }
    }

    Type lambda(Ast.Lambda lam, @Nullable Type expected, Scope scope) {
        if (expected == null || expected.isUnknown()) {
            if (expected == null) {
                return naturalLambdaType(lam, scope);
            }
            return Type.UNKNOWN;
        }
        var inv = a.delegateInvoke(expected);
        if (inv == null) {
            a.error(lam, "error CS1660: Cannot convert lambda expression to type '" + CsAttr.show(expected) + "' because it is not a delegate type");
            return Type.UNKNOWN;
        }
        var map = Types.siteBindings(expected);
        var ptypes = new ArrayList<Type>();
        for (var p : inv.params) ptypes.add(Types.subst(p, map));
        if (ptypes.size() != lam.params.size()) {
            a.error(lam, "error CS1593: Delegate '" + CsAttr.show(expected) + "' does not take " + lam.params.size() + " arguments");
            return expected;
        }
        var ret = Types.subst(inv.ret, map);
        lam.sam = inv;
        attribLambda(lam, ptypes, ret, scope);
        lam.type = expected;
        return expected;
    }

    private void attribLambda(Ast.Lambda lam, List<Type> ptypes, Type ret, Scope scope) {
        var outer = scope.fn;
        var bodyRet = lam.isAsync ? a.stmts.asyncResult(ret, true) : ret;
        var fn = new Fn(outer, outer.cls, outer.isStatic, null, bodyRet, true);
        fn.isAsync = lam.isAsync;
        lam.info = fn.info;
        lam.returnType = ret;
        var ls = new Scope(scope, fn);
        declareLambdaParams(lam, ptypes, ls);
        if (lam.exprBody != null) {
            if (bodyRet.isVoid()) {
                ex.attrib(lam.exprBody, null, ls);
                if (!isStatementLike(lam.exprBody)) {
                    a.error(lam.exprBody, "error CS0201: Only assignment, call, increment, decrement, await, and new object expressions can be used as a statement");
                }
            } else {
                var t = ex.attrib(lam.exprBody, bodyRet, ls);
                if (t.isVoid()) {
                    a.error(lam.exprBody, "error CS0029: Cannot implicitly convert type 'void' to '" + CsAttr.show(bodyRet) + "'");
                } else if (!(lam.exprBody instanceof Ast.ThrowExpr)) {
                    var mark = a.diags.mark();
                    ex.checkConversion(lam.exprBody, t, bodyRet);
                    if (a.diags.mark() != mark) {
                        a.diags.reset(mark);
                        if (ex.explicitConv(t, bodyRet)) {
                            a.error(lam.exprBody, "error CS0266: Cannot implicitly convert type '" + CsAttr.show(t) + "' to '" + CsAttr.show(bodyRet) + "'. An explicit conversion exists (are you missing a cast?)");
                        } else {
                            a.error(lam.exprBody, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(t) + "' to '" + CsAttr.show(bodyRet) + "'");
                        }
                        a.error(lam.exprBody, "error CS1662: Cannot convert lambda expression to intended delegate type because some of the return types in the block are not implicitly convertible to the delegate return type");
                    }
                }
            }
            return;
        }
        var block = lam.blockBody;
        if (block == null) return;
        fn.isIterator = CsStmts.containsYield(block);
        a.stmts.block(block, ls);
        if (!bodyRet.isVoid() && !bodyRet.isUnknown() && CsStmts.canCompleteNormally(block)) {
            a.error(lam, "error CS1643: Not all code paths return a value in lambda expression of type '" + CsAttr.show(lam.type.isUnknown() ? ret : lam.type) + "'");
        }
    }

    Type naturalLambdaType(Ast.Lambda lam, Scope scope) {
        if (!lam.explicitTypes && !lam.params.isEmpty()) {
            a.error(lam, "error CS8917: The delegate type could not be inferred.");
            return Type.UNKNOWN;
        }
        var ptypes = new ArrayList<Type>();
        for (var p : lam.params) ptypes.add(a.resolveType(p.typeNode, a.stmts.typeCtx(scope)));
        var mark = a.diags.mark();
        var info = lambdaBodyType(lam, ptypes, scope);
        a.diags.reset(mark);
        var ret = info.type;
        ClassSym d;
        List<Type> args = new ArrayList<>(ptypes);
        if (ret.isVoid() || ret.isUnknown() && !info.returnsValue) {
            d = a.libClass("System.Action", ptypes.size());
        } else {
            d = a.libClass("System.Func", ptypes.size() + 1);
            args.add(ret);
        }
        if (d == null) return Type.UNKNOWN;
        var t = args.isEmpty() ? new ClassType(d, List.of()) : new ClassType(d, args);
        return lambda(lam, t, scope);
    }

    Type index(Ast.Index ix, Scope scope) {
        var tt = ex.attrib(ix.target, null, scope);
        if (tt.isUnknown()) {
            for (var x : ix.args) ex.attrib(x, null, scope);
            return Type.UNKNOWN;
        }
        var site = ix.nullCond && a.isNullable(tt) ? a.nullableInner(tt) : tt;
        site = Type.resolve(site);
        if (site instanceof Type.ArrayType at) {
            if (ix.args.size() != at.rank) {
                a.error(ix, "error CS0022: Wrong number of indices inside []; expected " + at.rank);
            }
            if (ix.args.size() == 1 && ix.args.get(0) instanceof Ast.Range r) {
                ex.attrib(r, null, scope);
                return at;
            }
            for (var x : ix.args) {
                var t = ex.attrib(x, null, scope);
                if (x instanceof Ast.Unary u && u.op.equals("^")) continue;
                if (!t.isUnknown() && !ex.implicitConv(t, Type.INT, x) && !ex.implicitConv(t, Type.LONG, x)) {
                    a.error(x, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(t) + "' to 'int'");
                } else if (!t.isUnknown()) {
                    ex.checkConversion(x, t, ex.implicitConv(t, Type.INT, x) ? Type.INT : Type.LONG);
                }
            }
            return ix.nullCond ? liftNull(at.elem) : at.elem;
        }
        if (a.isString(site) && ix.args.size() == 1) {
            var x = ix.args.get(0);
            if (x instanceof Ast.Range r) {
                ex.attrib(r, null, scope);
                return site;
            }
            var t = ex.attrib(x, null, scope);
            if (!(x instanceof Ast.Unary u && u.op.equals("^"))) ex.checkConversion(x, t, Type.INT);
            if (ix.target.constant instanceof String s && x.constant instanceof Integer i && i >= 0 && i < s.length()) ix.constant = s.charAt(i);
            return ix.nullCond ? liftNull(Type.CHAR) : Type.CHAR;
        }
        var p = findIndexer(site);
        if (p == null) {
            for (var x : ix.args) ex.attrib(x, null, scope);
            a.error(ix, "error CS0021: Cannot apply indexing with [] to an expression of type '" + CsAttr.show(site) + "'");
            return Type.UNKNOWN;
        }
        ix.sym = p;
        var map = Types.siteBindings(asSuperSite(site, p.owner));
        if (ix.args.size() == 1 && ix.args.get(0) instanceof Ast.Range r && isListLike(site)) {
            ex.attrib(r, null, scope);
            return site;
        }
        var candidates = indexers(site);
        PropSym chosen = null;
        var argTypes = new ArrayList<Type>();
        for (var x : ix.args) argTypes.add(x instanceof Ast.Unary u && u.op.equals("^") ? Type.INT : ex.attrib(x, null, scope));
        for (var cand : candidates) {
            if (cand.params.size() != ix.args.size()) continue;
            var cmap = Types.siteBindings(asSuperSite(site, cand.owner));
            var ok = true;
            for (var i = 0; i < ix.args.size(); i++) {
                if (!ex.implicitConv(argTypes.get(i), Types.subst(cand.params.get(i), cmap), ix.args.get(i))) ok = false;
            }
            if (ok) {
                chosen = cand;
                break;
            }
        }
        if (chosen == null) {
            if (!ix.args.isEmpty() && !p.params.isEmpty()) {
                var want = Types.subst(p.params.get(0), map);
                a.error(ix.args.get(0), "error CS1503: Argument 1: cannot convert from '" + CsAttr.show(argTypes.get(0)) + "' to '" + CsAttr.show(want) + "'");
            }
            return Types.subst(p.type, map);
        }
        ix.sym = chosen;
        var cmap = Types.siteBindings(asSuperSite(site, chosen.owner));
        for (var i = 0; i < ix.args.size(); i++) {
            if (!(ix.args.get(i) instanceof Ast.Unary u && u.op.equals("^"))) ex.checkConversion(ix.args.get(i), argTypes.get(i), Types.subst(chosen.params.get(i), cmap));
        }
        var t = Types.subst(chosen.type, cmap);
        return ix.nullCond ? liftNull(t) : t;
    }

    private boolean isListLike(Type t) {
        var c = t.classSym();
        return c != null && (c.fullName.equals("System.Collections.Generic.List") || c.fullName.equals("System.String"));
    }

    @Nullable PropSym findIndexer(Type site) {
        var list = indexers(site);
        return list.isEmpty() ? null : list.get(0);
    }

    private List<PropSym> indexers(Type site) {
        var out = new ArrayList<PropSym>();
        var c = a.memberClass(site);
        var seen = new HashSet<ClassSym>();
        var queue = new ArrayList<ClassSym>();
        if (c != null) queue.add(c);
        while (!queue.isEmpty()) {
            var k = queue.remove(0);
            if (!seen.add(k)) continue;
            a.members(k);
            out.addAll(k.indexers);
            if (!out.isEmpty() && !k.isInterface()) break;
            if (k.superclass != null && k.superclass.classSym() != null) queue.add(k.superclass.classSym());
            for (var i : k.interfaces) {
                if (i.classSym() != null) queue.add(i.classSym());
            }
        }
        return out;
    }

    Type newObj(Ast.New n, @Nullable Type expected, Scope scope) {
        Type t;
        if (n.typeNode instanceof Ast.VarTypeNode) {
            if (expected == null || expected.isUnknown()) {
                args(n.args, scope);
                if (expected == null) a.error(n, "error CS8754: There is no target type for 'new()'");
                return Type.UNKNOWN;
            }
            t = a.isNullable(expected) ? a.nullableInner(expected) : expected;
        } else {
            t = a.resolveType(n.typeNode, a.stmts.typeCtx(scope));
        }
        n.type = t;
        if (t.isUnknown()) {
            args(n.args, scope);
            if (n.init != null) initializer(n.init, Type.UNKNOWN, scope, false);
            return Type.UNKNOWN;
        }
        var rt = Type.resolve(t);
        if (rt instanceof TypeVar tv) {
            if (!tv.newConstraint && !tv.structConstraint) a.error(n, "error CS0304: Cannot create an instance of the variable type '" + tv.name + "' because it does not have the new() constraint");
            if (n.init != null) initializer(n.init, t, scope, false);
            return t;
        }
        if (rt instanceof Type.Prim p) {
            n.constant = CsExprs.defaultConstant(p);
            if (!n.args.isEmpty()) a.error(n, "error CS1729: '" + CsAttr.show(p) + "' does not contain a constructor that takes " + n.args.size() + " arguments");
            return p;
        }
        var cls = rt.classSym();
        if (cls == null) return Type.UNKNOWN;
        a.members(cls);
        if (cls.isInterface() || cls.has(Sym.ABSTRACT) && !cls.valueType) {
            args(n.args, scope);
            a.error(n, "error CS0144: Cannot create an instance of the abstract type or interface '" + CsAttr.show(t) + "'");
            return t;
        }
        if (cls.has(Sym.STATIC) && !cls.valueType) {
            args(n.args, scope);
            a.error(n, "error CS0712: Cannot create an instance of the static class '" + CsAttr.show(t) + "'");
            return t;
        }
        if (cls.isDelegate()) {
            if (n.args.size() == 1) {
                ex.attribAs(n.args.get(0).expr, t, scope);
                var g = groups.get(n.args.get(0).expr);
                if (g != null) {
                    var gm = pickGroupMethod(g, t);
                    if (gm != null) groupTargets.put(n.args.get(0).expr, gm);
                }
            }
            return t;
        }
        if (!(cls.valueType && n.args.isEmpty())) {
            var r = resolveCtor(cls, t, n.args, n, scope, expected);
            if (r != null) {
                n.ctor = r.method;
                n.ordered = r.ordered;
                n.varargsCall = r.expanded;
                if (r.method.has(Sym.PRIVATE) && (cls.library || outermost(cls) != outermost(scope.fn.cls))) {
                    a.error(n, "error CS0122: '" + display(r.method) + "' is inaccessible due to its protection level");
                }
            }
        } else if (!cls.ctors.isEmpty()) {
            for (var ctor : cls.ctors) {
                if (ctor.params.isEmpty()) n.ctor = ctor;
            }
        }
        if (n.init != null) initializer(n.init, t, scope, false);
        return t;
    }

    @Nullable Resolved resolveCtor(ClassSym cls, Type site, List<Ast.Arg> argNodes, Ast.Node at, Scope scope, @Nullable Type expected) {
        var args = args(argNodes, scope);
        var cands = new ArrayList<MethodSym>(cls.ctors);
        if (cands.isEmpty()) {
            if (!args.isEmpty()) a.error(at, "error CS1729: '" + CsAttr.show(site) + "' does not contain a constructor that takes " + args.size() + " arguments");
            return null;
        }
        return resolve(cands, args, List.of(), site, at, cls.name, scope, false);
    }

    void initializer(Ast.ObjInit oi, Type t, Scope scope, boolean isWith) {
        var save = initializing;
        initializing = true;
        try {
            for (var item : oi.items) {
                if (item instanceof Ast.MemberInit mi) {
                    if (t.isUnknown()) {
                        ex.attrib(mi.value, null, scope);
                        continue;
                    }
                    var f = findField(t, mi.name);
                    var p = f == null ? a.findProperty(t, mi.name) : null;
                    if (f == null && p == null) {
                        ex.attrib(mi.value, null, scope);
                        a.errorAt(mi.line, mi.col, mi.col + mi.name.length(), "error CS0117: '" + CsAttr.show(t) + "' does not contain a definition for '" + mi.name + "'");
                        continue;
                    }
                    mi.sym = f != null ? f : p;
                    var memberType = f != null ? f.type : p != null ? p.type : Type.UNKNOWN;
                    var memberOwner = f != null ? f.owner : p != null ? p.owner : null;
                    var mt = memberOwner == null ? memberType : Types.subst(memberType, Types.siteBindings(asSuperSite(t, memberOwner)));
                    if (p != null && p.setter == null && p.setTemplate == null && !(mi.value instanceof Ast.ObjInit)) {
                        a.errorAt(mi.line, mi.col, mi.col + mi.name.length(), "error CS0200: Property or indexer '" + CsAttr.qualifiedDisplay(p.owner) + "." + p.name + "' cannot be assigned to -- it is read only");
                    }
                    if (f != null && f.has(Sym.READONLY) && !isWith) {
                        a.errorAt(mi.line, mi.col, mi.col + mi.name.length(), "error CS0191: A readonly field cannot be assigned to (except in a constructor or init-only setter of the type in which the field is defined or a variable initializer)");
                    }
                    if (mi.value instanceof Ast.ObjInit nested) {
                        initializer(nested, mt, scope, false);
                        nested.type = mt;
                    } else if (mi.value instanceof Ast.ArrayInit ai) {
                        ex.arrayInit(ai, mt, scope);
                    } else {
                        ex.attribAs(mi.value, mt, scope);
                    }
                } else if (item instanceof Ast.IndexInit ii) {
                    var p = findIndexer(t);
                    var argTypes = new ArrayList<Type>();
                    var siteMap = p == null ? null : Types.siteBindings(asSuperSite(t, p.owner));
                    for (var i = 0; i < ii.index.size(); i++) {
                        var want = p != null && siteMap != null && i < p.params.size() ? Types.subst(p.params.get(i), siteMap) : null;
                        argTypes.add(ex.attrib(ii.index.get(i), want, scope));
                    }
                    if (p == null) {
                        if (!t.isUnknown()) a.error(ii, "error CS0021: Cannot apply indexing with [] to an expression of type '" + CsAttr.show(t) + "'");
                        ex.attrib(ii.value, null, scope);
                        continue;
                    }
                    ii.sym = p;
                    var map = Types.siteBindings(asSuperSite(t, p.owner));
                    for (var i = 0; i < ii.index.size() && i < p.params.size(); i++) ex.checkConversion(ii.index.get(i), argTypes.get(i), Types.subst(p.params.get(i), map));
                    ex.attribAs(ii.value, Types.subst(p.type, map), scope);
                } else if (item instanceof Ast.ElemInit ei) {
                    var methods = t.isUnknown() ? List.<MethodSym>of() : findMethods(t, "Add");
                    var ext = methods.isEmpty() ? List.<MethodSym>of() : methods;
                    var argNodes = new ArrayList<Ast.Arg>();
                    for (var x : ei.args) {
                        var an = new Ast.Arg(null, 0, x);
                        an.line = x.line;
                        an.col = x.col;
                        argNodes.add(an);
                    }
                    if (methods.isEmpty()) {
                        for (var x : ei.args) ex.attrib(x, null, scope);
                        if (!t.isUnknown()) {
                            a.error(ei, "error CS1922: Cannot initialize type '" + CsAttr.show(t) + "' with a collection initializer because it does not implement 'System.Collections.IEnumerable'");
                        }
                        continue;
                    }
                    var args = args(argNodes, scope);
                    var fake = new Ast.Call(null, "Add", false);
                    fake.line = ei.line;
                    fake.col = ei.col;
                    fake.nameLine = ei.line;
                    fake.nameCol = ei.col;
                    var r = resolve(ext, args, List.of(), t, fake, "Add", scope, false);
                    if (r != null) {
                        ei.add = r.method;
                        elemOrdered.put(ei, r.ordered);
                    }
                }
            }
        } finally {
            initializing = save;
        }
    }

    final Map<Ast.ElemInit, List<@Nullable Expr>> elemOrdered = new IdentityHashMap<>();

    Type anonObj(Ast.AnonObj ao, Scope scope) {
        var types = new ArrayList<Type>();
        for (var v : ao.values) types.add(ex.attrib(v, null, scope));
        var key = new StringBuilder();
        for (var i = 0; i < ao.names.size(); i++) key.append(ao.names.get(i)).append(':').append(CsAttr.show(types.get(i))).append(';');
        var known = anonTypes.get(key.toString());
        if (known != null) {
            ao.cls = known;
            return new ClassType(known, List.of());
        }
        var c = new ClassSym("<>f__AnonymousType" + anonCount++, "<>f__AnonymousType" + (anonCount - 1), Ast.K_CLASS);
        anonTypes.put(key.toString(), c);
        c.lua = "CS.Anon";
        c.superclass = a.types.objectType();
        c.flags = Sym.SEALED;
        c.membersDone = true;
        c.headerDone = true;
        for (var i = 0; i < ao.names.size(); i++) {
            var t = types.get(i);
            if (t == Type.NULL || t.isVoid()) a.error(ao.values.get(i), "error CS0828: Cannot assign '" + CsAttr.show(t) + "' to anonymous type property");
            var p = new PropSym(ao.names.get(i), c, t);
            p.flags = Sym.PUBLIC;
            p.field = Names.lua(ao.names.get(i));
            var getter = new MethodSym("get_" + p.name, c);
            getter.ret = t;
            getter.property = p;
            p.getter = getter;
            c.props.put(p.name, p);
        }
        ao.cls = c;
        return new ClassType(c, List.of());
    }

    private int anonCount;
    private final Map<String, ClassSym> anonTypes = new HashMap<>();

    @Nullable MethodSym userOperator(String op, Type lt, Type rt, Expr le, Expr re) {
        var name = "op_" + op;
        MethodSym best = null;
        for (var t : new Type[]{lt, rt}) {
            if (t instanceof Type.Prim || t.isUnknown() || t == Type.NULL) continue;
            var c = a.memberClass(t);
            if (c == null) continue;
            for (var k = c; k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
                a.members(k);
                for (var m : k.operators) {
                    if (!m.name.equals(name) || m.params.size() != 2) continue;
                    var map = Types.siteBindings(asSuperSite(t, k));
                    var p0 = Types.subst(m.params.get(0), map);
                    var p1 = Types.subst(m.params.get(1), map);
                    if (ex.implicitConv(lt, p0, le) && ex.implicitConv(rt, p1, re)) {
                        if (best == null || Type.same(p0, lt) && Type.same(p1, rt)) best = m;
                    }
                }
            }
        }
        return best;
    }

    @Nullable MethodSym userUnary(String op, Type t) {
        if (t instanceof Type.Prim || t.isUnknown()) return null;
        var c = a.memberClass(t);
        if (c == null) return null;
        for (var k = c; k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
            a.members(k);
            for (var m : k.operators) {
                if (m.name.equals("op_" + op) && m.params.size() == 1) return m;
            }
        }
        return null;
    }

    @Nullable MethodSym findDeconstruct(Type t, int n) {
        for (var m : findMethods(t, "Deconstruct")) {
            if (m.params.size() == n) return m;
        }
        var ext = a.extensions.get("Deconstruct");
        if (ext != null) {
            for (var m : ext) {
                if (m.params.size() == n + 1 && couldBind(t, m.params.get(0))) return m;
            }
        }
        return null;
    }

    static boolean isLiteralNull(Expr e) {
        return e instanceof Ast.Literal lit && lit.kind == Ast.Literal.NULL;
    }

    static boolean isIntLiteral(Expr e) {
        return e instanceof Ast.Literal lit && lit.kind == Token.INT;
    }

    Set<String> unused() {
        return Set.of();
    }
}
