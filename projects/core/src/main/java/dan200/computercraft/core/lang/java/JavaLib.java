// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Diags;
import dan200.computercraft.core.lang.managed.Sym;
import dan200.computercraft.core.lang.managed.Type;
import dan200.computercraft.core.lang.managed.Types;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class JavaLib {
    private static final java.util.Set<String> LUA_KEYWORDS = java.util.Set.of("and", "or", "not", "end", "repeat", "until",
        "then", "in", "nil", "local", "function", "goto", "elseif", "true", "false");

    private static volatile @Nullable JavaLib instance;

    final Map<String, Sym.ClassSym> byName = new LinkedHashMap<>();
    final Map<String, List<Sym.ClassSym>> byPackage = new HashMap<>();
    final Types types;
    final Sym.ClassSym object;
    final Sym.ClassSym string;
    final List<String> problems = new ArrayList<>();

    private final Map<Sym.ClassSym, Ast.ClassDecl> decls = new HashMap<>();
    private final Map<Sym.ClassSym, String> packages = new HashMap<>();

    static JavaLib get() {
        var lib = instance;
        if (lib != null) return lib;
        synchronized (JavaLib.class) {
            lib = instance;
            if (lib == null) {
                lib = new JavaLib();
                instance = lib;
            }
            return lib;
        }
    }

    private JavaLib() {
        var units = new ArrayList<Ast.CompilationUnit>();
        for (var src : List.of(JavaStubsLang.SOURCE, JavaStubsUtil.SOURCE, JavaStubsFunction.SOURCE, JavaStubsFunction.COMPARATOR,
            JavaStubsStream.SOURCE, JavaStubsStream.STATS, JavaStubsMisc.SOURCE, JavaStubsMisc.MATH, JavaStubsMisc.CONCURRENT,
            JavaStubsMisc.ATOMIC, JavaStubsMisc.LOCKS, JavaStubsMisc.TEXT, JavaStubsMisc.TIME, JavaStubsMisc.REGEX, JavaStubsCC.SOURCE)) {
            var diags = new Diags();
            var lexer = JavaParser.lexer(src, diags);
            var toks = lexer.tokenize();
            var unit = new JavaParser(toks, diags, true).parseUnit();
            if (unit == null || diags.hasErrors()) {
                for (var d : diags.sorted()) {
                    problems.add("stub " + d.line() + ":" + d.column() + ": " + d.message() + " [" + lexer.lineText(d.line()).trim() + "]");
                }
                continue;
            }
            units.add(unit);
        }
        for (var unit : units) {
            var pkg = unit.pkg == null ? "" : unit.pkg;
            for (var cd : unit.types) enter(cd, pkg, null);
        }
        var obj = byName.get("java.lang.Object");
        var str = byName.get("java.lang.String");
        if (obj == null || str == null) throw new IllegalStateException("Java stubs are missing Object or String: " + problems);
        object = obj;
        string = str;
        types = new Types(object, string);
        for (var sym : decls.keySet()) header(sym);
        for (var sym : new ArrayList<>(decls.keySet())) members(sym);
    }

    private void enter(Ast.ClassDecl cd, String pkg, Sym.@Nullable ClassSym outer) {
        var full = outer == null ? (pkg.isEmpty() ? cd.name : pkg + "." + cd.name) : outer.fullName + "." + cd.name;
        var sym = new Sym.ClassSym(cd.name, full, cd.kind);
        sym.binaryName = outer == null ? full : outer.binaryName + "$" + cd.name;
        sym.flags = cd.mods.flags;
        sym.library = true;
        sym.outer = outer;
        sym.decl = cd;
        var r = annotationString(cd.mods, "R");
        sym.lua = r != null ? r : "J." + (outer == null ? cd.name : outer.lua.substring(2) + "_" + cd.name);
        if (cd.kind == Ast.K_INTERFACE) sym.flags |= Sym.ABSTRACT;
        if (outer != null) {
            outer.nested.put(cd.name, sym);
            if (cd.kind != Ast.K_CLASS || outer.isInterface()) sym.flags |= Sym.STATIC;
        }
        if (cd.kind == Ast.K_ENUM || cd.kind == Ast.K_RECORD) sym.flags |= Sym.STATIC | Sym.FINAL;
        byName.put(full, sym);
        byPackage.computeIfAbsent(pkg, k -> new ArrayList<>()).add(sym);
        decls.put(sym, cd);
        packages.put(sym, pkg);
        for (var tp : cd.typeParams) {
            var tv = new Type.TypeVar(tp.name);
            tp.sym = tv;
            sym.typeParams.add(tv);
        }
        for (var m : cd.members) {
            if (m instanceof Ast.ClassDecl nested) enter(nested, pkg, sym);
        }
    }

    static @Nullable String annotationString(Ast.Modifiers mods, String name) {
        var a = mods.annotation(name);
        if (a == null || a.args.isEmpty()) return null;
        if (a.args.get(0) instanceof Ast.Literal lit && lit.value instanceof String s) return s;
        return null;
    }

    private void header(Sym.ClassSym sym) {
        var cd = decls.get(sym);
        if (cd == null) return;
        var scope = new StubScope(sym, null);
        for (var i = 0; i < cd.typeParams.size(); i++) {
            var tv = sym.typeParams.get(i);
            for (var b : cd.typeParams.get(i).bounds) tv.bounds.add(resolve(b, scope));
            if (tv.bounds.isEmpty()) tv.bounds.add(new Type.ClassType(object(), List.of()));
        }
        if (cd.kind == Ast.K_INTERFACE) {
            for (var i : cd.impls) sym.interfaces.add(resolve(i, scope));
        } else {
            if (cd.ext != null) sym.superclass = resolve(cd.ext, scope);
            for (var i : cd.impls) sym.interfaces.add(resolve(i, scope));
            if (cd.kind == Ast.K_ENUM) {
                var en = byName.get("java.lang.Enum");
                if (en != null) sym.superclass = new Type.ClassType(en, List.of(new Type.ClassType(sym, List.of())));
            }
            if (sym.superclass == null && !sym.fullName.equals("java.lang.Object")) {
                sym.superclass = new Type.ClassType(object(), List.of());
            }
        }
        sym.headerDone = true;
    }

    private Sym.ClassSym object() {
        var o = byName.get("java.lang.Object");
        if (o == null) throw new IllegalStateException("no Object");
        return o;
    }

    private void members(Sym.ClassSym sym) {
        var cd = decls.get(sym);
        if (cd == null) return;
        var direct = cd.mods.annotation("D") != null;
        var scope = new StubScope(sym, null);
        for (var m : cd.members) {
            if (m instanceof Ast.FieldDecl fd) {
                var type = resolve(fd.typeNode, scope);
                for (var d : fd.decls) {
                    var f = new Sym.FieldSym(d.name, sym, type);
                    f.flags = fd.mods.flags;
                    if (sym.isInterface()) f.flags |= Sym.STATIC | Sym.FINAL | Sym.PUBLIC;
                    f.template = annotationString(fd.mods, "L");
                    f.lua = d.name;
                    sym.fields.put(d.name, f);
                }
            } else if (m instanceof Ast.MethodDecl md) {
                var ms = new Sym.MethodSym(md.kind == Ast.M_CTOR ? "<init>" : md.name, sym);
                ms.flags = md.mods.flags;
                ms.isCtor = md.kind == Ast.M_CTOR;
                if (sym.isInterface() && !ms.has(Sym.STATIC) && !ms.has(Sym.DEFAULT) && !ms.has(Sym.PRIVATE)) ms.flags |= Sym.ABSTRACT;
                if (sym.isInterface()) ms.flags |= Sym.PUBLIC;
                var mscope = new StubScope(sym, scope);
                for (var tp : md.typeParams) {
                    var tv = new Type.TypeVar(tp.name);
                    tv.owner = ms;
                    tp.sym = tv;
                    ms.typeParams.add(tv);
                    mscope.vars.put(tp.name, tv);
                }
                for (var i = 0; i < md.typeParams.size(); i++) {
                    var tv = ms.typeParams.get(i);
                    for (var b : md.typeParams.get(i).bounds) tv.bounds.add(resolve(b, mscope));
                    if (tv.bounds.isEmpty()) tv.bounds.add(new Type.ClassType(object(), List.of()));
                }
                for (var p : md.params) {
                    var pt = p.typeNode == null ? Type.UNKNOWN : resolve(p.typeNode, mscope);
                    ms.params.add(pt);
                    ms.paramNames.add(p.name);
                    if (p.varargs) ms.varargs = true;
                }
                ms.ret = md.ret == null ? Type.VOID : resolve(md.ret, mscope);
                for (var t : md.throwsList) ms.throwsList.add(resolve(t, mscope));
                ms.template = annotationString(md.mods, "L");
                var n = annotationString(md.mods, "N");
                ms.lua = n != null ? n : ms.isCtor ? "init" : LUA_KEYWORDS.contains(md.name) ? md.name + "_" : md.name;
                ms.direct = direct || ms.isStatic();
                ms.decl = md;
                if (ms.isCtor) {
                    sym.ctors.add(ms);
                } else {
                    sym.addMethod(ms);
                }
            }
        }
        if (sym.ctors.isEmpty() && !sym.isInterface() && cd.kind != Ast.K_ENUM) {
            var ms = new Sym.MethodSym("<init>", sym);
            ms.isCtor = true;
            ms.flags = sym.has(Sym.FINAL) ? Sym.PRIVATE : Sym.PUBLIC;
            ms.lua = "init";
            sym.ctors.add(ms);
        }
        if (cd.kind == Ast.K_ENUM) {
            for (var c : cd.constants) {
                var f = new Sym.FieldSym(c.name, sym, new Type.ClassType(sym, List.of()));
                f.flags = Sym.PUBLIC | Sym.STATIC | Sym.FINAL;
                f.isEnumConstant = true;
                f.lua = c.name;
                sym.fields.put(c.name, f);
                sym.enumConstants.add(c.name);
            }
        }
        sym.membersDone = true;
    }

    private static final class StubScope {
        final Sym.ClassSym cls;
        final @Nullable StubScope parent;
        final Map<String, Type.TypeVar> vars = new HashMap<>();

        StubScope(Sym.ClassSym cls, @Nullable StubScope parent) {
            this.cls = cls;
            this.parent = parent;
        }
    }

    private Type resolve(Ast.TypeNode tn, StubScope scope) {
        if (tn instanceof Ast.PrimTypeNode p) return prim(p.name);
        if (tn instanceof Ast.ArrayTypeNode a) return new Type.ArrayType(resolve(a.elem, scope));
        if (tn instanceof Ast.WildcardNode w) {
            if (w.kind <= 0 || w.bound == null) return new Type.Wildcard(0, new Type.ClassType(object(), List.of()));
            return new Type.Wildcard(w.kind, resolve(w.bound, scope));
        }
        if (tn instanceof Ast.NamedType nt) {
            var first = nt.names.get(0);
            if (nt.names.size() == 1) {
                for (var s = scope; s != null; s = s.parent) {
                    var tv = s.vars.get(first);
                    if (tv != null) return tv;
                }
                for (var c = scope.cls; c != null; c = c.outer) {
                    for (var tv : c.typeParams) {
                        if (tv.name.equals(first)) return tv;
                    }
                }
            }
            Sym.ClassSym sym = findClass(nt.names, scope.cls);
            if (sym == null) {
                problems.add("stub: unknown type " + nt.dotted() + " in " + scope.cls.fullName);
                return Type.UNKNOWN;
            }
            var argNodes = nt.args.get(nt.args.size() - 1);
            var args = new ArrayList<Type>();
            for (var a : argNodes) args.add(resolve(a, scope));
            return new Type.ClassType(sym, args);
        }
        return Type.UNKNOWN;
    }

    private Sym.@Nullable ClassSym findClass(List<String> names, Sym.ClassSym context) {
        var joined = String.join(".", names);
        var direct = byName.get(joined);
        if (direct != null) return direct;
        var first = names.get(0);
        Sym.ClassSym sym = null;
        for (var c = context; c != null && sym == null; c = c.outer) sym = c.nested.get(first);
        if (sym == null) {
            var pkg = packages.get(context);
            if (pkg != null) sym = byName.get(pkg + "." + first);
        }
        if (sym == null) sym = byName.get("java.lang." + first);
        if (sym == null) {
            for (var entry : byName.values()) {
                if (entry.outer == null && entry.name.equals(first)) {
                    sym = entry;
                    break;
                }
            }
        }
        if (sym == null) return null;
        for (var i = 1; i < names.size() && sym != null; i++) sym = sym.nested.get(names.get(i));
        return sym;
    }

    static Type prim(String name) {
        return switch (name) {
            case "int" -> Type.INT;
            case "long" -> Type.LONG;
            case "short" -> Type.SHORT;
            case "byte" -> Type.BYTE;
            case "char" -> Type.CHAR;
            case "boolean" -> Type.BOOLEAN;
            case "float" -> Type.FLOAT;
            case "double" -> Type.DOUBLE;
            case "void" -> Type.VOID;
            default -> Type.UNKNOWN;
        };
    }

    Sym.ClassSym cls(String fullName) {
        var c = byName.get(fullName);
        if (c == null) throw new IllegalStateException("Missing library class " + fullName);
        return c;
    }

    Sym.@Nullable ClassSym find(String fullName) {
        return byName.get(fullName);
    }
}
