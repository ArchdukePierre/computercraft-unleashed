// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Diags;
import dan200.computercraft.core.lang.managed.Names;
import dan200.computercraft.core.lang.managed.Sym;
import dan200.computercraft.core.lang.managed.Sym.ClassSym;
import dan200.computercraft.core.lang.managed.Sym.FieldSym;
import dan200.computercraft.core.lang.managed.Sym.MethodSym;
import dan200.computercraft.core.lang.managed.Type;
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

final class JavaAttr {
    final Diags diags;
    final JavaLib lib;
    final Types types;
    final List<ClassSym> classes = new ArrayList<>();
    final Map<String, ClassSym> topLevel = new LinkedHashMap<>();
    final Map<ClassSym, Ast.ClassDecl> decls = new IdentityHashMap<>();
    final Ast.CompilationUnit unit;
    final JavaExprs exprs;
    final JavaStmts stmts;

    final Map<String, ClassSym> singleImports = new HashMap<>();
    final List<String> wildcardImports = new ArrayList<>();
    final Map<String, List<ClassSym>> staticImports = new HashMap<>();
    final List<ClassSym> staticWildcards = new ArrayList<>();

    final ClassSym objectSym;
    final ClassSym stringSym;
    final ClassSym throwableSym;
    final ClassSym runtimeExSym;
    final ClassSym errorSym;
    final ClassSym exceptionSym;
    final ClassSym enumSym;
    final ClassSym recordSym;
    final ClassSym iterableSym;
    final ClassSym comparableSym;

    JavaAttr(Ast.CompilationUnit unit, Diags diags) {
        this.unit = unit;
        this.diags = diags;
        this.lib = JavaLib.get();
        this.types = lib.types;
        objectSym = lib.cls("java.lang.Object");
        stringSym = lib.cls("java.lang.String");
        throwableSym = lib.cls("java.lang.Throwable");
        runtimeExSym = lib.cls("java.lang.RuntimeException");
        errorSym = lib.cls("java.lang.Error");
        exceptionSym = lib.cls("java.lang.Exception");
        enumSym = lib.cls("java.lang.Enum");
        recordSym = lib.cls("java.lang.Record");
        iterableSym = lib.cls("java.lang.Iterable");
        comparableSym = lib.cls("java.lang.Comparable");
        exprs = new JavaExprs(this);
        stmts = new JavaStmts(this);
    }

    void error(Ast.Node at, String message) {
        var line = at.pline > 0 ? at.pline : at.line;
        var col = at.pline > 0 ? at.pcol : at.col;
        var endCol = at.endLine == line && at.endCol > col ? at.endCol : col + 1;
        diags.error(line, col, endCol, message);
    }

    void errorAtStart(Ast.Node at, String message) {
        var endCol = at.endLine == at.line && at.endCol > at.col ? at.endCol : at.col + 1;
        diags.error(at.line, at.col, endCol, message);
    }

    void errorAt(int line, int col, int endCol, String message) {
        diags.error(line, col, Math.max(endCol, col + 1), message);
    }

    static String show(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.ClassType ct) {
            var sb = new StringBuilder(ct.sym.name.isEmpty() ? "<anonymous " + (ct.sym.interfaces.isEmpty() ? show(ct.sym.superclass == null ? Type.UNKNOWN : ct.sym.superclass) : show(ct.sym.interfaces.get(0))) + ">" : ct.sym.name);
            if (!ct.args.isEmpty()) {
                sb.append('<');
                for (var i = 0; i < ct.args.size(); i++) {
                    if (i > 0) sb.append(',');
                    sb.append(show(ct.args.get(i)));
                }
                sb.append('>');
            }
            return sb.toString();
        }
        if (t instanceof Type.ArrayType at) return show(at.elem) + "[]";
        if (t instanceof Type.Wildcard w) return w.kind == 0 ? "?" : (w.kind == 1 ? "? extends " : "? super ") + show(w.bound);
        if (t instanceof Type.InferVar iv) return iv.of.name;
        if (t == Type.NULL) return "<null>";
        return t.toString();
    }

    static String showArgs(List<Type> args) {
        var sb = new StringBuilder();
        for (var i = 0; i < args.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(show(args.get(i)));
        }
        return sb.toString();
    }

    static String showSig(MethodSym m) {
        var name = m.isCtor ? m.owner.name : m.name;
        var params = new ArrayList<Type>(m.params);
        var s = showArgs(params);
        if (m.varargs && s.endsWith("[]")) s = s.substring(0, s.length() - 2) + "...";
        return name + "(" + s + ")";
    }

    static String kindName(ClassSym c) {
        return switch (c.kind) {
            case Ast.K_INTERFACE -> "interface";
            case Ast.K_ENUM -> "enum";
            case Ast.K_RECORD -> "record";
            default -> "class";
        };
    }

    void run() {
        imports();
        for (var cd : unit.types) enterClass(cd, null, null);
        for (var c : new ArrayList<>(classes)) header(c);
        for (var c : new ArrayList<>(classes)) members(c);
        for (var c : new ArrayList<>(classes)) checkClass(c);
        name(classes);
        for (var c : new ArrayList<>(classes)) {
            if (!c.isLocal && !c.isAnonymous) stmts.attribClassBody(c);
        }
    }

    private void imports() {
        for (var imp : unit.imports) {
            if (imp.isStatic) {
                if (imp.wildcard) {
                    var c = lib.find(imp.name);
                    if (c == null) {
                        importError(imp, imp.name);
                        continue;
                    }
                    staticWildcards.add(c);
                } else {
                    var dot = imp.name.lastIndexOf('.');
                    var c = dot < 0 ? null : lib.find(imp.name.substring(0, dot));
                    if (c == null) {
                        importError(imp, dot < 0 ? imp.name : imp.name.substring(0, dot));
                        continue;
                    }
                    var member = imp.name.substring(dot + 1);
                    if (!c.fields.containsKey(member) && c.methodsNamed(member).isEmpty() && !c.nested.containsKey(member)) {
                        error(imp, "cannot find symbol\n  symbol:   static " + member + "\n  location: " + kindName(c) + " " + c.name);
                        continue;
                    }
                    staticImports.computeIfAbsent(member, k -> new ArrayList<>()).add(c);
                }
            } else if (imp.wildcard) {
                if (!lib.byPackage.containsKey(imp.name) && lib.find(imp.name) == null) {
                    error(imp, "package " + imp.name + " does not exist");
                    continue;
                }
                wildcardImports.add(imp.name);
            } else {
                var c = lib.find(imp.name);
                if (c == null) {
                    importError(imp, imp.name);
                    continue;
                }
                singleImports.put(c.name, c);
            }
        }
    }

    private void importError(Ast.Import imp, String name) {
        var dot = name.lastIndexOf('.');
        var pkg = dot < 0 ? name : name.substring(0, dot);
        if (lib.byPackage.containsKey(pkg)) {
            error(imp, "cannot find symbol\n  symbol:   class " + name.substring(dot + 1) + "\n  location: package " + pkg);
        } else {
            error(imp, "package " + pkg + " does not exist");
        }
    }

    ClassSym enterClass(Ast.ClassDecl cd, @Nullable ClassSym outer, Ast.@Nullable FuncInfo ownerFunc) {
        String fullName;
        String binary;
        var isAnon = cd.name.isEmpty();
        var isLocal = ownerFunc != null && !isAnon;
        if (outer == null) {
            fullName = cd.name;
            binary = unit.pkg == null ? cd.name : unit.pkg + "." + cd.name;
        } else if (isAnon) {
            outer.anonCount++;
            var top = outer;
            fullName = outer.fullName + "$" + outer.anonCount;
            binary = top.binaryName + "$" + outer.anonCount;
        } else if (isLocal) {
            outer.localCount++;
            fullName = cd.name;
            binary = outer.binaryName + "$" + outer.localCount + cd.name;
        } else {
            fullName = outer.fullName + "." + cd.name;
            binary = outer.binaryName + "$" + cd.name;
        }
        var sym = new ClassSym(cd.name, fullName, cd.kind);
        sym.binaryName = binary;
        sym.flags = cd.mods.flags;
        sym.outer = outer;
        sym.decl = cd;
        sym.isAnonymous = isAnon;
        sym.isLocal = isLocal;
        sym.ownerMethod = ownerFunc;
        cd.sym = sym;
        if (cd.kind == Ast.K_INTERFACE || cd.kind == Ast.K_ANNOTATION) sym.flags |= Sym.ABSTRACT;
        if (cd.kind == Ast.K_ENUM) {
            sym.flags |= Sym.FINAL;
            for (var ec : cd.constants) {
                if (ec.body != null) {
                    sym.flags &= ~Sym.FINAL;
                    break;
                }
            }
        }
        if (cd.kind == Ast.K_RECORD) sym.flags |= Sym.FINAL;
        if (outer != null && !isAnon && !isLocal) {
            if (cd.kind != Ast.K_CLASS || outer.isInterface()) sym.flags |= Sym.STATIC;
            if (outer.nested.containsKey(cd.name)) {
                error(cd, kindName(sym) + " " + cd.name + " is already defined in " + kindName(outer) + " " + outer.name);
            }
            outer.nested.put(cd.name, sym);
        } else if (outer == null) {
            if (topLevel.containsKey(cd.name)) error(cd, "duplicate class: " + cd.name);
            topLevel.put(cd.name, sym);
        }
        if (isLocal && cd.kind != Ast.K_CLASS) sym.flags |= Sym.STATIC;
        if (outer != null && !sym.has(Sym.STATIC) && cd.kind == Ast.K_CLASS) {
            sym.hasOuterThis = (isAnon || isLocal) ? ownerFunc != null && !ownerFunc.isStatic : !outer.isInterface();
        }
        sym.depth = outer == null ? 0 : outer.depth + 1;
        sym.lua = "C_" + Names.lua(binary.replace('.', '_').replace('$', '_'));
        for (var tp : cd.typeParams) {
            var tv = new Type.TypeVar(tp.name);
            tv.owner = sym;
            tp.sym = tv;
            sym.typeParams.add(tv);
        }
        classes.add(sym);
        decls.put(sym, cd);
        for (var m : cd.members) {
            if (m instanceof Ast.ClassDecl nested) enterClass(nested, sym, null);
        }
        return sym;
    }

    static final class TypeCtx {
        final @Nullable ClassSym cls;
        final Map<String, Type.TypeVar> methodVars;
        final JavaStmts.@Nullable Scope scope;

        TypeCtx(@Nullable ClassSym cls, Map<String, Type.TypeVar> methodVars, JavaStmts.@Nullable Scope scope) {
            this.cls = cls;
            this.methodVars = methodVars;
            this.scope = scope;
        }
    }

    Type resolveType(Ast.TypeNode tn, TypeCtx ctx) {
        var t = resolveType0(tn, ctx, false);
        tn.resolved = t;
        return t;
    }

    Type resolveType0(Ast.TypeNode tn, TypeCtx ctx, boolean allowWildcard) {
        if (tn instanceof Ast.PrimTypeNode p) return JavaLib.prim(p.name);
        if (tn instanceof Ast.VarTypeNode) return Type.UNKNOWN;
        if (tn instanceof Ast.ArrayTypeNode a) {
            var e = resolveType0(a.elem, ctx, false);
            if (e.isVoid()) error(a, "'void' type not allowed here");
            return e.isUnknown() && !(a.elem instanceof Ast.VarTypeNode) ? Type.UNKNOWN : new Type.ArrayType(e);
        }
        if (tn instanceof Ast.WildcardNode w) {
            if (w.kind <= 0 || w.bound == null) return new Type.Wildcard(0, types.objectType());
            return new Type.Wildcard(w.kind, resolveType0(w.bound, ctx, false));
        }
        if (!(tn instanceof Ast.NamedType nt)) return Type.UNKNOWN;
        var names = nt.names;
        ClassSym sym = null;
        var consumed = 0;
        var first = names.get(0);
        var tv = findTypeVar(first, ctx);
        if (tv != null) {
            if (names.size() > 1) {
                error(nt, "cannot select from a type variable");
                return Type.UNKNOWN;
            }
            if (!nt.args.get(0).isEmpty()) {
                error(nt, "unexpected type\n  required: class\n  found:    type parameter " + first);
            }
            return tv;
        }
        sym = findClass(first, ctx);
        consumed = 1;
        if (sym == null) {
            for (var i = names.size(); i >= 2 && sym == null; i--) {
                var c = lib.find(String.join(".", names.subList(0, i)));
                if (c != null) {
                    sym = c;
                    consumed = i;
                }
            }
        }
        if (sym == null) {
            errorAt(nt.line, nt.col, nt.col + first.length(), "cannot find symbol\n  symbol:   class " + first + location(ctx));
            return Type.UNKNOWN;
        }
        Type outerType = null;
        var args = resolveArgs(nt.args.get(consumed - 1), ctx);
        for (var i = consumed; i < names.size(); i++) {
            var n = findMemberClass(sym, names.get(i));
            if (n == null) {
                errorAt(nt.line, nt.col, nt.col + 1, "cannot find symbol\n  symbol:   class " + names.get(i) + "\n  location: " + kindName(sym) + " " + sym.name);
                return Type.UNKNOWN;
            }
            outerType = new Type.ClassType(sym, args);
            sym = n;
            args = resolveArgs(nt.args.get(i), ctx);
        }
        if (JavaParser.isDiamond(nt.args.get(nt.args.size() - 1))) return new Type.ClassType(sym, List.of());
        if (!args.isEmpty() && args.size() != sym.typeParams.size()) {
            error(nt, sym.typeParams.isEmpty()
                ? "type " + sym.name + " does not take parameters"
                : "wrong number of type arguments; required " + sym.typeParams.size());
            return new Type.ClassType(sym, List.of());
        }
        for (var a : args) {
            if (a.isPrim()) {
                error(nt, "unexpected type\n  required: reference\n  found:    " + show(a));
                return new Type.ClassType(sym, List.of());
            }
        }
        if (outerType != null && args.isEmpty() && !sym.typeParams.isEmpty()) return new Type.ClassType(sym, List.of());
        return new Type.ClassType(sym, args);
    }

    private List<Type> resolveArgs(List<Ast.TypeNode> nodes, TypeCtx ctx) {
        if (nodes.isEmpty() || JavaParser.isDiamond(nodes)) return List.of();
        var out = new ArrayList<Type>(nodes.size());
        for (var n : nodes) {
            var t = resolveType0(n, ctx, true);
            n.resolved = t;
            out.add(t);
        }
        return out;
    }

    String location(TypeCtx ctx) {
        var c = ctx.cls;
        if (c == null) return "";
        while (c.isAnonymous && c.outer != null) c = c.outer;
        return "\n  location: " + kindName(c) + " " + c.name + typeParamSuffix(c);
    }

    static String typeParamSuffix(ClassSym c) {
        if (c.typeParams.isEmpty()) return "";
        var sb = new StringBuilder("<");
        for (var i = 0; i < c.typeParams.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(c.typeParams.get(i).name);
        }
        return sb.append('>').toString();
    }

    private Type.@Nullable TypeVar findTypeVar(String name, TypeCtx ctx) {
        var tv = ctx.methodVars.get(name);
        if (tv != null) return tv;
        for (var s = ctx.scope; s != null; s = s.parent) {
            var v = s.typeVars.get(name);
            if (v != null) return v;
        }
        for (var c = ctx.cls; c != null; c = c.outer) {
            for (var v : c.typeParams) {
                if (v.name.equals(name)) return v;
            }
            if (c.has(Sym.STATIC) && !c.isLocal && !c.isAnonymous) break;
        }
        return null;
    }

    @Nullable ClassSym findClass(String name, TypeCtx ctx) {
        for (var s = ctx.scope; s != null; s = s.parent) {
            var c = s.classes.get(name);
            if (c != null) return c;
        }
        for (var c = ctx.cls; c != null; c = c.outer) {
            if (c.name.equals(name) && !c.isAnonymous) return c;
            var m = findMemberClass(c, name);
            if (m != null) return m;
        }
        var top = topLevel.get(name);
        if (top != null) return top;
        var single = singleImports.get(name);
        if (single != null) return single;
        var lang = lib.find("java.lang." + name);
        if (lang != null) return lang;
        for (var pkg : wildcardImports) {
            var c = lib.find(pkg + "." + name);
            if (c != null) return c;
        }
        var st = staticImports.get(name);
        if (st != null) {
            for (var c : st) {
                var n = c.nested.get(name);
                if (n != null) return n;
            }
        }
        for (var c : staticWildcards) {
            var n = c.nested.get(name);
            if (n != null) return n;
        }
        return null;
    }

    @Nullable ClassSym findMemberClass(ClassSym c, String name) {
        var seen = new HashSet<ClassSym>();
        return findMemberClass(c, name, seen);
    }

    private @Nullable ClassSym findMemberClass(ClassSym c, String name, Set<ClassSym> seen) {
        if (!seen.add(c)) return null;
        var n = c.nested.get(name);
        if (n != null) return n;
        if (c.superclass instanceof Type.ClassType sc) {
            var r = findMemberClass(sc.sym, name, seen);
            if (r != null) return r;
        }
        for (var i : c.interfaces) {
            if (i instanceof Type.ClassType ic) {
                var r = findMemberClass(ic.sym, name, seen);
                if (r != null) return r;
            }
        }
        return null;
    }

    TypeCtx classCtx(ClassSym c) {
        var scope = c.decl != null && c.ownerMethod != null ? stmts.declScopes.get(c) : null;
        return new TypeCtx(c, Map.of(), scope);
    }

    void header(ClassSym c) {
        if (c.headerDone) return;
        c.headerDone = true;
        var cd = decls.get(c);
        if (cd == null) return;
        var ctx = classCtx(c);
        for (var i = 0; i < cd.typeParams.size(); i++) {
            var tv = c.typeParams.get(i);
            for (var b : cd.typeParams.get(i).bounds) tv.bounds.add(resolveType(b, ctx));
            if (tv.bounds.isEmpty()) tv.bounds.add(types.objectType());
        }
        if (c.isAnonymous) return;
        if (cd.kind == Ast.K_INTERFACE) {
            for (var i : cd.impls) {
                var t = resolveType(i, ctx);
                if (t instanceof Type.ClassType ct && !ct.sym.isInterface()) {
                    error(i, "interface expected here");
                    continue;
                }
                if (!t.isUnknown()) c.interfaces.add(t);
            }
        } else {
            if (cd.kind == Ast.K_ENUM) {
                c.superclass = new Type.ClassType(enumSym, List.of(new Type.ClassType(c, List.of())));
            } else if (cd.kind == Ast.K_RECORD) {
                c.superclass = new Type.ClassType(recordSym, List.of());
            } else if (cd.ext != null) {
                var t = resolveType(cd.ext, ctx);
                if (t instanceof Type.ClassType ct) {
                    header(ct.sym);
                    if (ct.sym.isInterface()) {
                        error(cd.ext, "no interface expected here");
                    } else if (ct.sym.has(Sym.FINAL) && !ct.sym.isEnum()) {
                        error(cd.ext, "cannot inherit from final " + ct.sym.name);
                    } else if (ct.sym.isEnum() || ct.sym == enumSym) {
                        error(cd.ext, "classes cannot directly extend java.lang.Enum");
                    } else {
                        c.superclass = t;
                    }
                } else if (t instanceof Type.TypeVar) {
                    error(cd.ext, "unexpected type\n  required: class\n  found:    type parameter " + show(t));
                }
            }
            if (c.superclass == null) c.superclass = types.objectType();
            for (var i : cd.impls) {
                var t = resolveType(i, ctx);
                if (t instanceof Type.ClassType ct && !ct.sym.isInterface()) {
                    error(i, "interface expected here");
                    continue;
                }
                if (!t.isUnknown()) c.interfaces.add(t);
            }
        }
        if (c.superclass instanceof Type.ClassType sc && types.isSubclass(sc.sym, c) && sc.sym != objectSym && sc.sym.decl != null) {
            error(cd, "cyclic inheritance involving " + c.name);
            c.superclass = types.objectType();
        }
    }

    void members(ClassSym c) {
        if (c.membersDone) return;
        c.membersDone = true;
        var cd = decls.get(c);
        if (cd == null) return;
        if (c.superclass instanceof Type.ClassType sc && !sc.sym.library) members(sc.sym);
        var ctx = classCtx(c);
        if (cd.kind == Ast.K_RECORD && cd.components != null) {
            for (var p : cd.components) {
                var t = p.typeNode == null ? Type.UNKNOWN : resolveType(p.typeNode, ctx);
                var f = new FieldSym(p.name, c, t);
                f.flags = Sym.PRIVATE | Sym.FINAL;
                f.lua = Names.lua(p.name);
                if (c.fields.containsKey(p.name)) error(p, "record component " + p.name + " is already defined in record " + c.name);
                c.fields.put(p.name, f);
                c.recordComponents.add(f);
            }
        }
        if (cd.kind == Ast.K_ENUM) {
            var self = new Type.ClassType(c, List.of());
            for (var ec : cd.constants) {
                var f = new FieldSym(ec.name, c, self);
                f.flags = Sym.PUBLIC | Sym.STATIC | Sym.FINAL;
                f.isEnumConstant = true;
                f.lua = Names.lua(ec.name);
                if (c.fields.containsKey(ec.name)) error(ec, "variable " + ec.name + " is already defined in enum " + c.name);
                c.fields.put(ec.name, f);
                c.enumConstants.add(ec.name);
            }
        }
        for (var m : cd.members) {
            if (m instanceof Ast.FieldDecl fd) {
                var base = resolveType(fd.typeNode, ctx);
                if (base.isVoid()) {
                    error(fd.typeNode, "'void' type not allowed here");
                    base = Type.UNKNOWN;
                }
                for (var d : fd.decls) {
                    var t = base;
                    for (var i = 0; i < d.dims; i++) t = new Type.ArrayType(t);
                    var f = new FieldSym(d.name, c, t);
                    f.flags = fd.mods.flags;
                    if (c.isInterface()) f.flags |= Sym.PUBLIC | Sym.STATIC | Sym.FINAL;
                    f.decl = d;
                    f.fieldDecl = fd;
                    f.lua = Names.lua(d.name);
                    d.field = f;
                    if (c.fields.containsKey(d.name)) {
                        errorAt(d.line, d.col, d.col + d.name.length(), "variable " + d.name + " is already defined in " + kindName(c) + " " + c.name);
                    }
                    c.fields.put(d.name, f);
                }
            } else if (m instanceof Ast.MethodDecl md) {
                enterMethod(c, md, ctx);
            }
        }
        if (cd.kind == Ast.K_RECORD && cd.components != null) {
            for (var comp : c.recordComponents) {
                var existing = c.methodsNamed(comp.name);
                var has = false;
                for (var m : existing) {
                    if (m.params.isEmpty()) has = true;
                }
                if (!has) {
                    var m = new MethodSym(comp.name, c);
                    m.flags = Sym.PUBLIC;
                    m.ret = comp.type;
                    c.addMethod(m);
                }
            }
            var canonical = false;
            for (var ctor : c.ctors) {
                if (ctor.params.size() == c.recordComponents.size()) {
                    var same = true;
                    for (var i = 0; i < ctor.params.size(); i++) {
                        if (!Type.same(types.erasure(ctor.params.get(i)), types.erasure(c.recordComponents.get(i).type))) same = false;
                    }
                    if (same) canonical = true;
                }
            }
            if (!canonical) {
                var ctor = new MethodSym("<init>", c);
                ctor.isCtor = true;
                ctor.flags = Sym.PUBLIC;
                for (var comp : c.recordComponents) {
                    ctor.params.add(comp.type);
                    ctor.paramNames.add(comp.name);
                }
                for (var m : cd.members) {
                    if (m instanceof Ast.MethodDecl md && md.kind == Ast.M_COMPACT_CTOR) {
                        ctor.decl = md;
                        md.sym = ctor;
                    }
                }
                c.ctors.add(ctor);
            }
        }
        if (cd.kind == Ast.K_ENUM) {
            var self = new Type.ClassType(c, List.of());
            var values = new MethodSym("values", c);
            values.flags = Sym.PUBLIC | Sym.STATIC;
            values.ret = new Type.ArrayType(self);
            values.template = "J.enumValues(" + c.lua + ")";
            c.addMethod(values);
            var valueOf = new MethodSym("valueOf", c);
            valueOf.flags = Sym.PUBLIC | Sym.STATIC;
            valueOf.params.add(types.stringType());
            valueOf.paramNames.add("name");
            valueOf.ret = self;
            valueOf.template = "J.enumValueOf(" + c.lua + ", $1)";
            c.addMethod(valueOf);
        }
        if (c.ctors.isEmpty() && !c.isInterface()) {
            var ctor = new MethodSym("<init>", c);
            ctor.isCtor = true;
            ctor.flags = c.isEnum() ? Sym.PRIVATE : c.flags & (Sym.PUBLIC | Sym.PROTECTED | Sym.PRIVATE);
            c.ctors.add(ctor);
        }
        for (var ctor : c.ctors) {
            if (c.isEnum()) ctor.flags = (ctor.flags & ~(Sym.PUBLIC | Sym.PROTECTED)) | Sym.PRIVATE;
        }
    }

    void enterMethod(ClassSym c, Ast.MethodDecl md, TypeCtx classCtx) {
        var isCtor = md.kind == Ast.M_CTOR;
        if (md.kind == Ast.M_COMPACT_CTOR) return;
        var m = new MethodSym(isCtor ? "<init>" : md.name, c);
        m.flags = md.mods.flags;
        m.isCtor = isCtor;
        m.decl = md;
        md.sym = m;
        if (c.isInterface()) {
            if (!m.has(Sym.STATIC) && !m.has(Sym.DEFAULT) && !m.has(Sym.PRIVATE)) {
                m.flags |= Sym.ABSTRACT;
                if (md.body != null) error(md, "interface abstract methods cannot have body");
            }
            if (!m.has(Sym.PRIVATE)) m.flags |= Sym.PUBLIC;
            if ((m.has(Sym.DEFAULT) || m.has(Sym.STATIC)) && md.body == null) {
                error(md, "missing method body, or declare abstract");
            }
        } else if (!isCtor && md.body == null && !m.has(Sym.ABSTRACT) && !m.has(Sym.NATIVE)) {
            error(md, "missing method body, or declare abstract");
        } else if (m.has(Sym.ABSTRACT) && md.body != null) {
            error(md, "abstract methods cannot have a body");
        } else if (m.has(Sym.ABSTRACT) && !c.has(Sym.ABSTRACT) && !c.isEnum()) {
            error(md, c.name + " is not abstract and does not override abstract method " + showSig(m) + " in " + c.name);
        }
        var vars = new HashMap<String, Type.TypeVar>();
        for (var tp : md.typeParams) {
            var tv = new Type.TypeVar(tp.name);
            tv.owner = m;
            tp.sym = tv;
            m.typeParams.add(tv);
            vars.put(tp.name, tv);
        }
        var ctx = new TypeCtx(c, vars, classCtx.scope);
        for (var i = 0; i < md.typeParams.size(); i++) {
            var tv = m.typeParams.get(i);
            for (var b : md.typeParams.get(i).bounds) tv.bounds.add(resolveType(b, ctx));
            if (tv.bounds.isEmpty()) tv.bounds.add(types.objectType());
        }
        var seen = new HashSet<String>();
        for (var p : md.params) {
            var t = p.typeNode == null ? Type.UNKNOWN : resolveType(p.typeNode, ctx);
            m.params.add(t);
            m.paramNames.add(p.name);
            if (p.varargs) m.varargs = true;
            if (!seen.add(p.name)) {
                errorAt(p.line, p.col, p.col + 1, "variable " + p.name + " is already defined in " + (isCtor ? "constructor " : "method ") + (isCtor ? c.name : md.name) + "(" + "..." + ")");
            }
        }
        m.ret = isCtor || md.ret == null ? Type.VOID : resolveType(md.ret, ctx);
        for (var t : md.throwsList) m.throwsList.add(resolveType(t, ctx));
        var existing = isCtor ? c.ctors : c.methodsNamed(md.name);
        for (var other : existing) {
            if (sameErasedParams(other, m)) {
                error(md, (isCtor ? "constructor " : "method ") + showSig(m) + " is already defined in " + kindName(c) + " " + c.name);
                break;
            }
        }
        if (isCtor) {
            c.ctors.add(m);
        } else {
            c.addMethod(m);
        }
    }

    boolean sameErasedParams(MethodSym a, MethodSym b) {
        if (a.params.size() != b.params.size()) return false;
        for (var i = 0; i < a.params.size(); i++) {
            if (!Type.same(types.erasure(a.params.get(i)), types.erasure(b.params.get(i)))) return false;
        }
        return true;
    }

    void checkClass(ClassSym c) {
        var cd = decls.get(c);
        if (cd == null) return;
        for (var list : c.methods.values()) {
            for (var m : list) {
                if (m.isStatic() || m.decl == null) continue;
                var overridden = findOverridden(c, m);
                m.overrides.addAll(overridden);
                var md = m.decl;
                if (md.mods.annotation("Override") != null && overridden.isEmpty() && !isObjectMethodOverride(m)) {
                    var a = md.mods.annotation("Override");
                    errorAt(a == null ? md.line : a.line, a == null ? md.col : a.col, (a == null ? md.col : a.col) + 9, "method does not override or implement a method from a supertype");
                }
                for (var o : overridden) {
                    if (o.has(Sym.FINAL)) {
                        error(md, showSig(m) + " in " + c.name + " cannot override " + showSig(o) + " in " + o.owner.name + "\n  overridden method is final");
                    }
                    if (accessRank(m) < accessRank(o)) {
                        error(md, showSig(m) + " in " + c.name + " cannot " + (o.owner.isInterface() && !c.isInterface() ? "implement " : "override ") + showSig(o) + " in " + o.owner.name
                            + "\n  attempting to assign weaker access privileges; was " + accessName(o));
                    }
                    var site = types.asSuper(new Type.ClassType(c, new ArrayList<>(c.typeParams)), o.owner);
                    var oret = site == null ? o.ret : Types.subst(o.ret, Types.siteBindings(site));
                    if (!m.ret.isUnknown() && !oret.isUnknown()) {
                        var ok = m.ret.isPrim() || oret.isPrim() || m.ret.isVoid() || oret.isVoid()
                            ? Type.same(m.ret, oret) : types.isSubtype(m.ret, types.erasure(oret)) || types.isSubtype(m.ret, oret);
                        if (!ok && !(oret instanceof Type.TypeVar)) {
                            errorAt(md.ret == null ? md.line : md.ret.line, md.ret == null ? md.col : md.ret.col, (md.ret == null ? md.col : md.ret.col) + 1,
                                showSig(m) + " in " + c.name + " cannot " + (o.owner.isInterface() && !c.isInterface() ? "implement " : "override ") + showSig(o) + " in " + o.owner.name + "\n  return type " + show(m.ret) + " is not compatible with " + show(oret));
                        }
                    }
                }
            }
        }
        var enumWithBodies = c.isEnum() && cd.constants.stream().anyMatch(ec -> ec.body != null);
        if (!c.has(Sym.ABSTRACT) && !c.isInterface() && !enumWithBodies) {
            var missing = findUnimplemented(c);
            if (missing != null) {
                var line = cd.pline > 0 ? cd.pline : cd.line;
                var col = cd.pline > 0 ? cd.pcol : cd.col;
                var what = c.isAnonymous ? "<anonymous " + c.binaryName.replace('$', '$') + ">" : c.name;
                if (c.isAnonymous) {
                    var sup = c.interfaces.isEmpty() ? c.superclass : c.interfaces.get(0);
                    what = "<anonymous " + (c.outer == null ? "" : c.outer.name) + "$" + c.binaryName.substring(c.binaryName.lastIndexOf('$') + 1) + ">";
                    if (sup != null) what = "<anonymous " + c.binaryName.substring(c.binaryName.lastIndexOf('.') + 1) + ">";
                }
                errorAt(line, col, col + 1, what + " is not abstract and does not override abstract method " + showSig(missing) + " in " + missing.owner.name);
            }
        }
    }

    private boolean isObjectMethodOverride(MethodSym m) {
        for (var o : objectSym.methodsNamed(m.name)) {
            if (o.params.size() == m.params.size()) return true;
        }
        return false;
    }

    static int accessRank(MethodSym m) {
        if (m.has(Sym.PUBLIC)) return 3;
        if (m.has(Sym.PROTECTED)) return 2;
        if (m.has(Sym.PRIVATE)) return 0;
        return 1;
    }

    static String accessName(MethodSym m) {
        if (m.has(Sym.PUBLIC)) return "public";
        if (m.has(Sym.PROTECTED)) return "protected";
        if (m.has(Sym.PRIVATE)) return "private";
        return "package";
    }

    List<MethodSym> findOverridden(ClassSym c, MethodSym m) {
        var out = new ArrayList<MethodSym>();
        var self = new Type.ClassType(c, new ArrayList<>(c.typeParams));
        var all = types.allSupertypes(self);
        for (var st : all) {
            if (st.sym == c) continue;
            var map = Types.siteBindings(st);
            for (var o : st.sym.methodsNamed(m.name)) {
                if (o.isStatic() || o.has(Sym.PRIVATE) || o.isCtor) continue;
                if (o.params.size() != m.params.size()) continue;
                var same = true;
                for (var i = 0; i < o.params.size() && same; i++) {
                    var op = Types.subst(o.params.get(i), map);
                    if (!Type.same(types.erasure(op), types.erasure(m.params.get(i)))
                        && !Type.same(types.erasure(o.params.get(i)), types.erasure(m.params.get(i)))) {
                        same = false;
                    }
                }
                if (same && !out.contains(o)) out.add(o);
            }
        }
        return out;
    }

    @Nullable MethodSym findUnimplemented(ClassSym c) {
        var self = new Type.ClassType(c, new ArrayList<>(c.typeParams));
        var all = types.allSupertypes(self);
        for (var st : all) {
            var map = Types.siteBindings(st);
            for (var list : st.sym.methods.values()) {
                for (var m : list) {
                    if (!m.isAbstract() || m.isStatic()) continue;
                    if (st.sym == objectSym) continue;
                    if (!isImplemented(c, m, map, all)) return m;
                }
            }
        }
        return null;
    }

    private boolean isImplemented(ClassSym c, MethodSym abs, Map<Type.TypeVar, Type> absMap, List<Type.ClassType> all) {
        for (var st : all) {
            var map = Types.siteBindings(st);
            for (var m : st.sym.methodsNamed(abs.name)) {
                if (m.isAbstract() || m.isStatic() || m.params.size() != abs.params.size()) continue;
                if (st.sym.isInterface() && !m.has(Sym.DEFAULT)) continue;
                var same = true;
                for (var i = 0; i < m.params.size() && same; i++) {
                    var a = types.erasure(Types.subst(abs.params.get(i), absMap));
                    var b = types.erasure(Types.subst(m.params.get(i), map));
                    if (!Type.same(a, b) && !Type.same(types.erasure(abs.params.get(i)), types.erasure(m.params.get(i)))) same = false;
                }
                if (same) return true;
            }
        }
        for (var m : objectSym.methodsNamed(abs.name)) {
            if (m.params.size() == abs.params.size()) return true;
        }
        return libraryImplements(abs, all);
    }

    private boolean libraryImplements(MethodSym abs, List<Type.ClassType> all) {
        for (var st : all) {
            if (st.sym.library && !st.sym.isInterface() && !st.sym.has(Sym.ABSTRACT) && st.sym != objectSym && types.asSuper(st, abs.owner) != null) return true;
        }
        if (abs.owner.library && !abs.owner.isInterface()) return false;
        for (var st : all) {
            if (!st.sym.library || st.sym.isInterface()) continue;
            for (var m : st.sym.methodsNamed(abs.name)) {
                if (m.isAbstract() && m.params.size() == abs.params.size()) return false;
            }
        }
        for (var st : all) {
            if (st.sym.library && !st.sym.isInterface() && st.sym != objectSym && types.asSuper(st, abs.owner) != null) return true;
        }
        return false;
    }

    void name(List<ClassSym> list) {
        var sigs = new HashMap<String, Set<String>>();
        for (var c : list) {
            for (var ms : c.methods.values()) {
                for (var m : ms) {
                    if (m.decl == null) continue;
                    sigs.computeIfAbsent(m.name, k -> new HashSet<>()).add(erasedSig(m));
                }
            }
        }
        var sorted = new ArrayList<>(list);
        sorted.sort((a, b) -> Integer.compare(hierarchyDepth(a), hierarchyDepth(b)));
        for (var c : sorted) nameClass(c, sigs);
    }

    private int hierarchyDepth(ClassSym c) {
        var d = 0;
        var t = c.superclass;
        while (t instanceof Type.ClassType ct && d < 64) {
            d++;
            t = ct.sym.superclass;
        }
        return d + (c.isInterface() ? 0 : 1);
    }

    String erasedSig(MethodSym m) {
        var sb = new StringBuilder();
        for (var p : m.params) {
            if (!sb.isEmpty()) sb.append('_');
            sb.append(sigName(types.erasure(p)));
        }
        return sb.toString();
    }

    private static String sigName(Type t) {
        if (t instanceof Type.ArrayType at) return sigName(at.elem) + "A";
        if (t instanceof Type.ClassType ct) return Names.lua(ct.sym.name);
        return t.toString();
    }

    private void nameClass(ClassSym c, Map<String, Set<String>> sigs) {
        var inherited = new HashSet<String>();
        var self = new Type.ClassType(c, List.of());
        for (var st : types.allSupertypes(self)) {
            if (st.sym == c) continue;
            for (var ms : st.sym.methods.values()) {
                for (var m : ms) inherited.add(m.lua);
            }
            for (var f : st.sym.fields.values()) {
                if (!f.isStatic()) inherited.add(f.lua);
            }
        }
        var used = new HashSet<String>(inherited);
        for (var ms : c.methods.values()) {
            for (var m : ms) {
                if (m.decl == null) {
                    used.add(m.lua);
                    continue;
                }
                if (!m.overrides.isEmpty()) {
                    MethodSym pick = null;
                    for (var o : m.overrides) {
                        if (!o.owner.isInterface()) {
                            pick = o;
                            break;
                        }
                    }
                    if (pick == null) pick = m.overrides.get(0);
                    m.lua = pick.lua;
                } else if (m.params.isEmpty() || sigs.getOrDefault(m.name, Set.of()).size() <= 1 && !inheritedName(inherited, Names.lua(m.name), m)) {
                    m.lua = Names.lua(m.name);
                    if (m.params.isEmpty() && inherited.contains(m.lua) && !m.isStatic()) {
                        m.lua = Names.lua(m.name) + "__m";
                    }
                } else {
                    m.lua = Names.lua(m.name) + "__" + erasedSig(m);
                }
                used.add(m.lua);
                m.traceName = m.name;
            }
        }
        for (var ctor : c.ctors) {
            ctor.traceName = "<init>";
        }
        var i = 0;
        for (var ctor : c.ctors) {
            ctor.lua = c.ctors.size() == 1 ? "__init" : "__init" + (++i);
        }
        for (var f : c.fields.values()) {
            var base = Names.lua(f.name);
            var n = base;
            if (used.contains(n) || n.equals("n")) n = base + "__f";
            var k = 2;
            while (used.contains(n)) n = base + "__f" + k++;
            f.lua = n;
            used.add(n);
        }
    }

    private boolean inheritedName(Set<String> inherited, String lua, MethodSym m) {
        return inherited.contains(lua);
    }
}
