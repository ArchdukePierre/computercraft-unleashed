// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Ast.TypeNode;
import dan200.computercraft.core.lang.managed.Diags;
import dan200.computercraft.core.lang.managed.Names;
import dan200.computercraft.core.lang.managed.Sym;
import dan200.computercraft.core.lang.managed.Sym.ClassSym;
import dan200.computercraft.core.lang.managed.Sym.FieldSym;
import dan200.computercraft.core.lang.managed.Sym.MethodSym;
import dan200.computercraft.core.lang.managed.Sym.PropSym;
import dan200.computercraft.core.lang.managed.Type;
import dan200.computercraft.core.lang.managed.Type.ClassType;
import dan200.computercraft.core.lang.managed.Type.TypeVar;
import dan200.computercraft.core.lang.managed.Types;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class CsAttr {
    final Diags diags;
    final @Nullable CsAttr lib;
    final boolean library;
    Types types;
    final List<ClassSym> classes = new ArrayList<>();
    final Map<String, ClassSym> byName = new HashMap<>();
    final Map<String, Map<String, ClassSym>> namespaces = new HashMap<>();
    final Ast.CompilationUnit unit;
    final List<Ast.Import> imports = new ArrayList<>();
    final CsExprs exprs;
    final CsStmts stmts;
    ClassSym objectSym;
    ClassSym stringSym;
    @Nullable ClassSym programClass;
    @Nullable MethodSym mainMethod;
    final Map<String, List<MethodSym>> extensions = new HashMap<>();

    static final List<String> IMPLICIT_USINGS = List.of("System", "System.Collections.Generic", "System.IO", "System.Linq",
        "System.Net.Http", "System.Threading", "System.Threading.Tasks");

    CsAttr(Ast.CompilationUnit unit, Diags diags, @Nullable CsAttr lib) {
        this.unit = unit;
        this.diags = diags;
        this.lib = lib;
        this.library = lib == null;
        if (lib != null) {
            objectSym = lib.objectSym;
            stringSym = lib.stringSym;
            types = new Types(objectSym, stringSym);
        } else {
            objectSym = new ClassSym("Object", "System.Object", Ast.K_CLASS);
            stringSym = objectSym;
            types = new Types(objectSym, stringSym);
        }
        exprs = new CsExprs(this);
        stmts = new CsStmts(this);
    }

    void error(Ast.Node at, String message) {
        var endCol = at.endLine == at.line && at.endCol > at.col ? at.endCol : at.col + 1;
        diags.error(at.line, at.col, endCol, message);
    }

    void errorAt(int line, int col, int endCol, String message) {
        diags.error(line, col, Math.max(endCol, col + 1), message);
    }

    void warning(Ast.Node at, String message) {
        var endCol = at.endLine == at.line && at.endCol > at.col ? at.endCol : at.col + 1;
        diags.warning(at.line, at.col, endCol, message);
    }

    static String show(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim p) {
            return switch (p.tag) {
                case Type.T_BOOLEAN -> "bool";
                case Type.T_BYTE -> "sbyte";
                case Type.T_UBYTE -> "byte";
                case Type.T_SHORT -> "short";
                case Type.T_USHORT -> "ushort";
                case Type.T_CHAR -> "char";
                case Type.T_INT -> "int";
                case Type.T_UINT -> "uint";
                case Type.T_LONG -> "long";
                case Type.T_ULONG -> "ulong";
                case Type.T_FLOAT -> "float";
                case Type.T_DOUBLE -> "double";
                case Type.T_DECIMAL -> "decimal";
                default -> p.name;
            };
        }
        if (t == Type.NULL) return "<null>";
        if (t.isVoid()) return "void";
        if (t instanceof Type.ArrayType at) {
            var sb = new StringBuilder(show(at.elem)).append('[');
            sb.append(",".repeat(at.rank - 1));
            return sb.append(']').toString();
        }
        if (t instanceof ClassType ct) {
            var s = ct.sym;
            if (s.fullName.equals("System.Object")) return "object";
            if (s.fullName.equals("System.String")) return "string";
            if (s.fullName.equals("System.Nullable") && ct.args.size() == 1) return show(ct.args.get(0)) + "?";
            if (s.fullName.startsWith("System.ValueTuple") && !ct.args.isEmpty()) {
                var sb = new StringBuilder("(");
                for (var i = 0; i < ct.args.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(show(ct.args.get(i)));
                    var n = ct.names == null || i >= ct.names.size() ? null : ct.names.get(i);
                    if (n != null) sb.append(' ').append(n);
                }
                return sb.append(')').toString();
            }
            var name = qualifiedDisplay(s);
            if (ct.args.isEmpty()) return name;
            var sb = new StringBuilder(name).append('<');
            for (var i = 0; i < ct.args.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(show(ct.args.get(i)));
            }
            return sb.append('>').toString();
        }
        if (t instanceof TypeVar tv) return tv.name;
        if (t instanceof Type.FuncType) return "lambda expression";
        return t.toString();
    }

    static String qualifiedDisplay(ClassSym s) {
        if (s.library) return s.name;
        var sb = new StringBuilder(s.name);
        for (var o = s.outer; o != null; o = o.outer) sb.insert(0, o.name + ".");
        return sb.toString();
    }

    void declare() {
        for (var imp : unit.imports) imports.add(imp);
        for (var i = 0; i < unit.types.size(); i++) enterClass(unit.types.get(i), null, unit.namespaces.get(i));
        if (library) {
            objectSym = cls("System.Object", 0);
            stringSym = cls("System.String", 0);
            types = new Types(objectSym, stringSym);
        }
        if (!library && !unit.topLevel.isEmpty()) {
            var program = byName.get("Program");
            if (program == null) {
                program = newClass("Program", null, null, Ast.K_CLASS);
                program.flags |= Sym.STATIC | Sym.INTERNAL;
                program.headerDone = true;
            }
            programClass = program;
        }
        for (var c : new ArrayList<>(classes)) header(c);
        for (var c : new ArrayList<>(classes)) members(c);
        collectExtensions();
    }

    void check() {
        for (var c : new ArrayList<>(classes)) stmts.checkClass(c);
        if (programClass != null && !unit.topLevel.isEmpty()) mainMethod = stmts.topLevel(programClass, unit.topLevel);
        for (var c : new ArrayList<>(classes)) stmts.attribClass(c);
        stmts.finish();
        if (mainMethod == null) findMain();
    }

    private void findMain() {
        for (var c : classes) {
            for (var m : c.methodsNamed("Main")) {
                if (!m.isStatic()) continue;
                if (m.params.isEmpty() || m.params.size() == 1 && m.params.get(0) instanceof Type.ArrayType at && isString(at.elem)) {
                    mainMethod = m;
                    return;
                }
            }
        }
    }

    ClassSym newClass(String name, @Nullable ClassSym outer, @Nullable String ns, int kind) {
        return newClass(name, outer, ns, kind, 0);
    }

    ClassSym newClass(String name, @Nullable ClassSym outer, @Nullable String ns, int kind, int arity) {
        var full = outer != null ? outer.fullName + "." + name : ns == null ? name : ns + "." + name;
        var key = arity == 0 ? name : name + "`" + arity;
        var c = new ClassSym(name, full, kind);
        c.outer = outer;
        c.library = library;
        c.binaryName = (outer != null ? outer.binaryName + "+" + name : full) + (arity == 0 ? "" : "`" + arity);
        if (library) {
            c.lua = "CS." + Names.lua(name) + (arity > 0 && kind == Ast.K_INTERFACE ? "_" + arity : "");
        } else {
            var base = outer != null ? outer.lua.substring(2) + "_" + Names.lua(name) : Names.lua(full.replace('.', '_'));
            c.lua = "C_" + base + (arity == 0 ? "" : "_" + arity);
        }
        classes.add(c);
        if (outer != null) {
            outer.nested.put(key, c);
        } else {
            namespaces.computeIfAbsent(ns == null ? "" : ns, k -> new HashMap<>()).put(key, c);
        }
        byName.put(arity == 0 ? full : full + "`" + arity, c);
        return c;
    }

    private void enterClass(Ast.ClassDecl cd, @Nullable ClassSym outer, @Nullable String ns) {
        var arity = cd.typeParams.size();
        var name = cd.name;
        var c = newClass(name, outer, ns, cd.kind, arity);
        c.decl = cd;
        cd.sym = c;
        c.flags = cd.mods.flags;
        if (cd.kind == Ast.K_STRUCT || cd.kind == Ast.K_ENUM || cd.kind == Ast.K_RECORD && cd.isRecordStruct) c.valueType = true;
        if (cd.kind == Ast.K_RECORD) c.isRecord = true;
        if (library) {
            var r = annotationString(cd.mods, "R");
            if (r != null) c.lua = r;
            if (cd.mods.annotation("D") != null) c.flags |= Sym.FINAL;
        }
        if (c.isInterface()) c.flags |= Sym.ABSTRACT;
        for (var tp : cd.typeParams) {
            var tv = new TypeVar(tp.name);
            tp.sym = tv;
            if (!tp.bounds.isEmpty() && tp.bounds.get(0) instanceof Ast.NamedType nt && nt.names.get(0).startsWith("<")) {
                var v = nt.names.get(0);
                tv.owner = v.substring(1, v.length() - 1);
                tp.bounds.remove(0);
            }
            tv.classConstraint = tp.classConstraint;
            tv.structConstraint = tp.structConstraint;
            tv.newConstraint = tp.newConstraint;
            c.typeParams.add(tv);
        }
        for (var m : cd.members) {
            if (m instanceof Ast.ClassDecl nested) enterClass(nested, c, ns);
        }
    }

    static @Nullable String annotationString(Ast.Modifiers mods, String name) {
        var a = mods.annotation(name);
        if (a == null || a.args.isEmpty()) return null;
        return a.args.get(0) instanceof Ast.Literal lit && lit.value instanceof String s ? s : null;
    }

    void header(ClassSym c) {
        if (c.headerDone) return;
        c.headerDone = true;
        var cd = c.decl;
        if (cd == null) return;
        if (c.outer != null) header(c.outer);
        var ctx = classCtx(c);
        for (var tp : cd.typeParams) {
            var tv = tp.sym;
            if (tv == null) continue;
            for (var b : tp.bounds) tv.bounds.add(resolveType(b, ctx));
        }
        if (cd.kind == Ast.K_ENUM) {
            c.superclass = libType("System.Enum");
            c.interfaces.add(libType("System.IComparable"));
            return;
        }
        if (cd.kind == Ast.K_DELEGATE) return;
        var first = true;
        for (var tn : cd.impls) {
            var t = resolveType(tn, ctx);
            var s = t.classSym();
            if (s != null) header(s);
            if (first && s != null && !s.isInterface() && cd.kind == Ast.K_CLASS || first && s != null && !s.isInterface() && cd.kind == Ast.K_RECORD && !cd.isRecordStruct) {
                c.superclass = t;
                if (s.isStruct() || s.isEnum() || s.has(Sym.SEALED) && !library || s.has(Sym.STATIC)) {
                    if (!library) error(tn, "error CS0509: '" + c.name + "': cannot derive from sealed type '" + show(t) + "'");
                }
            } else if (s != null && !s.isInterface() && !t.isUnknown()) {
                if (!library) error(tn, "error CS0527: Type '" + show(t) + "' in interface list is not an interface");
            } else if (!t.isUnknown()) {
                c.interfaces.add(t);
            }
            first = false;
        }
        if (c.superclass == null && !c.isInterface() && c != objectSym && !(library && c.fullName.equals("System.Object"))) {
            c.superclass = c.valueType ? libType("System.ValueType") : libType("System.Object");
        }
        if (c.isRecord && !library) {
            var equatable = libClass("System.IEquatable", 1);
            if (equatable != null) c.interfaces.add(new ClassType(equatable, List.of(new ClassType(c, new ArrayList<>(c.typeParams)))));
        }
    }

    Type libType(String fullName) {
        var c = libClass(fullName, 0);
        return c == null ? Type.UNKNOWN : new ClassType(c, List.of());
    }

    @Nullable ClassSym libClass(String fullName, int arity) {
        var key = arity == 0 ? fullName : fullName + "`" + arity;
        var c = (lib != null ? lib : this).byName.get(key);
        return c;
    }

    ClassSym cls(String fullName, int arity) {
        var c = libClass(fullName, arity);
        if (c == null) throw new IllegalStateException("missing library class " + fullName);
        return c;
    }

    void members(ClassSym c) {
        if (c.membersDone) return;
        c.membersDone = true;
        var cd = c.decl;
        if (cd == null) return;
        if (c.superclass != null && c.superclass.classSym() != null) members(c.superclass.classSym());
        var ctx = classCtx(c);
        if (cd.kind == Ast.K_ENUM) {
            enumMembers(c, cd);
            return;
        }
        if (cd.kind == Ast.K_DELEGATE) {
            var invoke = new MethodSym("Invoke", c);
            invoke.flags = Sym.PUBLIC | Sym.ABSTRACT;
            invoke.ret = cd.delegateReturn == null ? Type.VOID : resolveType(cd.delegateReturn, ctx);
            for (var p : cd.delegateParams) {
                invoke.params.add(resolveType(p.typeNode, ctx));
                invoke.paramNames.add(p.name);
                invoke.refKinds.add(p.refKind);
                invoke.defaults.add(null);
            }
            invoke.lua = "Invoke";
            c.addMethod(invoke);
            var handlers = new MethodSym("GetInvocationList", c);
            handlers.flags = Sym.PUBLIC;
            handlers.ret = new Type.ArrayType(new ClassType(objectSym, List.of()));
            handlers.lua = "GetInvocationList";
            handlers.template = "CS.invocationList($0)";
            c.addMethod(handlers);
            return;
        }
        if (cd.components != null) primaryComponents(c, cd, ctx);
        for (var m : cd.members) {
            if (m instanceof Ast.FieldDecl fd) {
                fields(c, fd, ctx);
            } else if (m instanceof Ast.PropertyDecl pd) {
                property(c, pd, ctx);
            } else if (m instanceof Ast.MethodDecl md) {
                method(c, md, ctx);
            }
        }
        if (c.ctors.isEmpty() && !c.isInterface() && !(c.has(Sym.STATIC) && !c.valueType)) {
            var ctor = new MethodSym(".ctor", c);
            ctor.isCtor = true;
            ctor.flags = c.has(Sym.ABSTRACT) ? Sym.PROTECTED : Sym.PUBLIC;
            ctor.lua = library ? "init" : "__init";
            c.ctors.add(ctor);
        } else if (c.valueType && !c.isEnum()) {
            var has = false;
            for (var ctor : c.ctors) {
                if (ctor.params.isEmpty()) has = true;
            }
            if (!has) {
                var ctor = new MethodSym(".ctor", c);
                ctor.isCtor = true;
                ctor.flags = Sym.PUBLIC;
                ctor.lua = library ? "init" : "__init0";
                c.ctors.add(ctor);
            }
        }
        if (c.isRecord) recordMembers(c, cd);
        assignLuaNames(c);
    }

    private void enumMembers(ClassSym c, Ast.ClassDecl cd) {
        var under = cd.impls.isEmpty() ? Type.INT : resolveType(cd.impls.get(0), classCtx(c));
        c.primitive = under instanceof Type.Prim p ? p : Type.INT;
        var self = new ClassType(c, List.of());
        long next = 0;
        for (var ec : cd.constants) {
            var f = new FieldSym(ec.name, c, self);
            f.flags = Sym.PUBLIC | Sym.STATIC | Sym.CONST;
            f.isEnumConstant = true;
            f.lua = Names.lua(ec.name);
            if (ec.value == null) {
                f.constValue = (int) next;
                f.constResolved = true;
            } else {
                f.decl = new Ast.Declarator(ec.name);
                f.decl.init = ec.value;
            }
            c.fields.put(ec.name, f);
            c.enumConstants.add(ec.name);
            if (ec.value == null) next++;
            else next = -1;
        }
    }

    long enumValue(FieldSym f) {
        if (f.constResolved && f.constValue instanceof Number n) return n.longValue();
        if (f.resolving) return 0;
        f.resolving = true;
        try {
            var cd = f.owner.decl;
            if (cd == null) return 0;
            long next = 0;
            for (var ec : cd.constants) {
                var g = f.owner.fields.get(ec.name);
                if (g == null) continue;
                if (ec.value != null) {
                    if (!g.constResolved) {
                        var v = exprs.constantOf(ec.value, f.owner);
                        g.constValue = v instanceof Number num ? (Object) (int) num.longValue() : v instanceof Character ch ? (Object) (int) ch : 0;
                        if (v instanceof Long l && (l > Integer.MAX_VALUE || l < Integer.MIN_VALUE)) g.constValue = l;
                        g.constResolved = true;
                    }
                    next = g.constValue instanceof Number num ? num.longValue() + 1 : next + 1;
                } else {
                    if (!g.constResolved) {
                        g.constValue = (int) next;
                        g.constResolved = true;
                    }
                    next++;
                }
                if (g == f) break;
            }
            return f.constValue instanceof Number n ? n.longValue() : 0;
        } finally {
            f.resolving = false;
        }
    }

    private void primaryComponents(ClassSym c, Ast.ClassDecl cd, TypeCtx ctx) {
        var comps = cd.components;
        if (comps == null) return;
        var ctor = new MethodSym(".ctor", c);
        ctor.isCtor = true;
        ctor.flags = Sym.PUBLIC;
        for (var p : comps) {
            var t = resolveType(p.typeNode, ctx);
            ctor.params.add(t);
            ctor.paramNames.add(p.name);
            ctor.refKinds.add(p.refKind);
            ctor.defaults.add(p.defaultValue);
            if (c.isRecord) {
                var explicit = false;
                for (var m : cd.members) {
                    if (m instanceof Ast.PropertyDecl pd && pd.name.equals(p.name) || m instanceof Ast.FieldDecl fd && fd.decls.stream().anyMatch(d -> d.name.equals(p.name))) explicit = true;
                }
                if (!explicit && inheritsMember(c, p.name)) {
                    var comp = new FieldSym(p.name, c, t);
                    comp.lua = Names.lua(p.name);
                    c.recordComponents.add(comp);
                    explicit = true;
                }
                if (!explicit) {
                    var prop = new PropSym(p.name, c, t);
                    prop.flags = Sym.PUBLIC;
                    prop.field = Names.lua(p.name);
                    prop.initOnly = !cd.isRecordStruct;
                    var getter = new MethodSym("get_" + p.name, c);
                    getter.flags = Sym.PUBLIC;
                    getter.ret = t;
                    getter.property = prop;
                    prop.getter = getter;
                    var setter = new MethodSym("set_" + p.name, c);
                    setter.flags = Sym.PUBLIC;
                    setter.params.add(t);
                    setter.paramNames.add("value");
                    setter.refKinds.add(0);
                    setter.defaults.add(null);
                    setter.property = prop;
                    prop.setter = setter;
                    c.props.put(p.name, prop);
                    var comp = new FieldSym(p.name, c, t);
                    comp.lua = prop.field;
                    c.recordComponents.add(comp);
                }
            }
        }
        ctor.lua = "__init";
        c.ctors.add(ctor);
    }

    private boolean inheritsMember(ClassSym c, String name) {
        var depth = 0;
        for (var k = c.superclass == null ? null : c.superclass.classSym(); k != null && depth < 64; k = k.superclass == null ? null : k.superclass.classSym(), depth++) {
            if (k.props.containsKey(name) || k.fields.containsKey(name)) return true;
            var kd = k.decl;
            if (kd != null && kd.components != null) {
                for (var comp : kd.components) {
                    if (comp.name.equals(name)) return true;
                }
            }
        }
        return false;
    }

    private void fields(ClassSym c, Ast.FieldDecl fd, TypeCtx ctx) {
        var t = resolveType(fd.typeNode, ctx);
        for (var d : fd.decls) {
            if (c.fields.containsKey(d.name) || c.props.containsKey(d.name)) {
                error(d, "error CS0102: The type '" + c.name + "' already contains a definition for '" + d.name + "'");
                continue;
            }
            var f = new FieldSym(d.name, c, t);
            f.flags = fd.mods.flags;
            if (fd.isConst) f.flags |= Sym.CONST | Sym.STATIC;
            if (c.isInterface() && !f.has(Sym.CONST)) f.flags |= Sym.STATIC;
            if (!f.has(Sym.PRIVATE | Sym.PROTECTED | Sym.INTERNAL | Sym.PUBLIC)) f.flags |= c.isInterface() ? Sym.PUBLIC : Sym.PRIVATE;
            f.decl = d;
            f.fieldDecl = fd;
            d.field = f;
            f.lua = Names.lua(d.name);
            if (library) {
                var tmpl = annotationString(fd.mods, "L");
                if (tmpl != null) f.template = tmpl;
            }
            if (fd.isEvent) f.flags |= Sym.VOLATILE;
            c.fields.put(d.name, f);
        }
    }

    private void property(ClassSym c, Ast.PropertyDecl pd, TypeCtx ctx) {
        var t = resolveType(pd.typeNode, ctx);
        var name = pd.isIndexer ? "Item" : pd.name;
        var p = new PropSym(name, c, t);
        p.flags = pd.mods.flags;
        if (!p.has(Sym.PRIVATE | Sym.PROTECTED | Sym.INTERNAL | Sym.PUBLIC)) p.flags |= c.isInterface() ? Sym.PUBLIC : Sym.PRIVATE;
        p.decl = pd;
        pd.sym = p;
        p.isIndexer = pd.isIndexer;
        for (var prm : pd.params) p.params.add(resolveType(prm.typeNode, ctx));
        if (library) {
            p.template = annotationString(pd.mods, "L");
            if (pd.getter != null) {
                var gt = annotationString(pd.getter.mods, "L");
                if (gt != null) p.template = gt;
            }
            if (pd.setter != null) p.setTemplate = annotationString(pd.setter.mods, "L");
        }
        var auto = !c.isInterface() && pd.exprBody == null && (pd.getter == null || pd.getter.body == null && pd.getter.exprBody == null)
            && (pd.setter == null || pd.setter.body == null && pd.setter.exprBody == null) && !p.has(Sym.ABSTRACT) && !p.isIndexer && !library;
        if (auto) p.field = Names.lua(name);
        if (pd.exprBody != null || pd.getter != null) {
            var getter = new MethodSym(p.isIndexer ? "get_Item" : "get_" + name, c);
            getter.flags = p.flags | (pd.getter != null ? pd.getter.mods.flags : 0);
            getter.ret = t;
            getter.property = p;
            for (var i = 0; i < pd.params.size(); i++) {
                getter.params.add(p.params.get(i));
                getter.paramNames.add(pd.params.get(i).name);
                getter.refKinds.add(0);
                getter.defaults.add(null);
            }
            getter.lua = getter.name;
            if (library && pd.getter != null) {
                var n = annotationString(pd.getter.mods, "N");
                if (n != null) getter.lua = n;
            }
            p.getter = getter;
        }
        if (pd.setter != null) {
            var setter = new MethodSym(p.isIndexer ? "set_Item" : "set_" + name, c);
            setter.flags = p.flags | pd.setter.mods.flags;
            setter.ret = Type.VOID;
            setter.property = p;
            for (var i = 0; i < pd.params.size(); i++) {
                setter.params.add(p.params.get(i));
                setter.paramNames.add(pd.params.get(i).name);
                setter.refKinds.add(0);
                setter.defaults.add(null);
            }
            setter.params.add(t);
            setter.paramNames.add("value");
            setter.refKinds.add(0);
            setter.defaults.add(null);
            setter.lua = setter.name;
            if (library) {
                var n = annotationString(pd.setter.mods, "N");
                if (n != null) setter.lua = n;
            }
            p.setter = setter;
            if (pd.setter.kind.equals("init")) p.initOnly = true;
        }
        p.viaAccessors = p.field == null || p.has(Sym.VIRTUAL) || p.has(Sym.OVERRIDE) || p.has(Sym.ABSTRACT) || c.isInterface();
        if (pd.explicitInterface != null && !p.isIndexer) {
            var suffix = "__" + Names.lua(pd.explicitInterface.replaceAll("[^A-Za-z0-9_]", "_"));
            if (p.getter != null) p.getter.lua = p.getter.name + suffix;
            if (p.setter != null) p.setter.lua = p.setter.name + suffix;
            p.flags = (p.flags & ~Sym.PUBLIC) | Sym.PRIVATE;
            c.props.put(pd.explicitInterface + "." + name, p);
            return;
        }
        if (p.isIndexer) {
            c.indexers.add(p);
        } else {
            if (c.props.containsKey(name) || c.fields.containsKey(name)) {
                error(pd, "error CS0102: The type '" + c.name + "' already contains a definition for '" + name + "'");
            }
            c.props.put(name, p);
        }
    }

    private void method(ClassSym c, Ast.MethodDecl md, TypeCtx ctx) {
        var name = switch (md.kind) {
            case Ast.M_CTOR, Ast.M_STATIC_CTOR -> md.kind == Ast.M_CTOR ? ".ctor" : ".cctor";
            case Ast.M_OPERATOR -> "op_" + md.name;
            case Ast.M_CONVERSION -> "op_" + md.name;
            default -> md.name;
        };
        var m = new MethodSym(name, c);
        m.decl = md;
        md.sym = m;
        m.flags = md.mods.flags;
        if (md.kind == Ast.M_STATIC_CTOR) m.flags |= Sym.STATIC;
        if (!m.has(Sym.PRIVATE | Sym.PROTECTED | Sym.INTERNAL | Sym.PUBLIC)) m.flags |= c.isInterface() ? Sym.PUBLIC : Sym.PRIVATE;
        if (c.isInterface() && md.body == null && md.exprBody == null && !m.isStatic()) m.flags |= Sym.ABSTRACT;
        if (c.isInterface() && (md.body != null || md.exprBody != null) && !m.isStatic()) m.flags |= Sym.DEFAULT | Sym.VIRTUAL;
        for (var tp : md.typeParams) {
            var tv = new TypeVar(tp.name);
            tp.sym = tv;
            tv.owner = m;
            tv.newConstraint = tp.newConstraint;
            tv.classConstraint = tp.classConstraint;
            tv.structConstraint = tp.structConstraint;
            m.typeParams.add(tv);
        }
        var mctx = ctx.withMethod(md);
        for (var tp : md.typeParams) {
            var tv = tp.sym;
            if (tv == null) continue;
            for (var b : tp.bounds) tv.bounds.add(resolveType(b, mctx));
        }
        m.ret = md.ret == null ? Type.VOID : resolveType(md.ret, mctx);
        for (var i = 0; i < md.params.size(); i++) {
            var p = md.params.get(i);
            var pt = resolveType(p.typeNode, mctx);
            m.params.add(pt);
            m.paramNames.add(p.name);
            m.refKinds.add(p.refKind);
            m.defaults.add(p.defaultValue);
            if (p.varargs && i == md.params.size() - 1) m.varargs = true;
            if (p.isThis && i == 0) {
                m.isExtension = true;
                c.hasExtensions = true;
            }
        }
        if (md.mods.has(Sym.ASYNC)) m.isAsync = true;
        if (library) {
            var tmpl = annotationString(md.mods, "L");
            if (tmpl != null) m.template = tmpl;
            var n = annotationString(md.mods, "N");
            if (n != null) {
                m.lua = n;
            } else if (md.kind == Ast.M_CTOR) {
                m.lua = "init";
            } else if (md.kind == Ast.M_OPERATOR) {
                m.lua = operatorName(md.name, md.params.size());
            } else if (md.kind == Ast.M_CONVERSION) {
                m.lua = "op_" + (md.name.equals("implicit") ? "Implicit" : "Explicit") + "_" + typeWord(md.params.isEmpty() ? null : md.params.get(0).typeNode)
                    + "_" + typeWord(md.ret);
            } else {
                m.lua = luaKeywordSafe(md.name);
            }
            if (c.has(Sym.FINAL) && c.decl != null && c.decl.mods.annotation("D") != null) m.direct = true;
        }
        switch (md.kind) {
            case Ast.M_CTOR -> {
                m.isCtor = true;
                c.ctors.add(m);
            }
            case Ast.M_STATIC_CTOR -> c.addMethod(m);
            case Ast.M_OPERATOR, Ast.M_CONVERSION -> {
                c.operators.add(m);
                if (!m.isStatic() && !library) error(md, "error CS0558: User-defined operator '" + c.name + ".operator " + md.name + "(" + paramList(m) + ")' must be declared static and public");
            }
            default -> {
                if (md.explicitInterface != null) {
                    m.flags |= Sym.PRIVATE;
                }
                c.addMethod(m);
            }
        }
    }

    static String operatorName(String op, int params) {
        return switch (op) {
            case "+" -> params == 1 ? "op_UnaryPlus" : "op_Addition";
            case "-" -> params == 1 ? "op_UnaryNegation" : "op_Subtraction";
            case "*" -> "op_Multiply";
            case "/" -> "op_Division";
            case "%" -> "op_Modulus";
            case "&" -> "op_BitwiseAnd";
            case "|" -> "op_BitwiseOr";
            case "^" -> "op_ExclusiveOr";
            case "<<" -> "op_LeftShift";
            case ">>" -> "op_RightShift";
            case ">>>" -> "op_UnsignedRightShift";
            case "==" -> "op_Equality";
            case "!=" -> "op_Inequality";
            case "<" -> "op_LessThan";
            case ">" -> "op_GreaterThan";
            case "<=" -> "op_LessThanOrEqual";
            case ">=" -> "op_GreaterThanOrEqual";
            case "!" -> "op_LogicalNot";
            case "~" -> "op_OnesComplement";
            case "++" -> "op_Increment";
            case "--" -> "op_Decrement";
            case "op_true" -> "op_True";
            case "op_false" -> "op_False";
            default -> "op_" + op;
        };
    }

    private static String typeWord(Ast.@Nullable TypeNode tn) {
        if (tn == null) return "void";
        if (tn instanceof Ast.PrimTypeNode p) return p.name;
        if (tn instanceof Ast.NamedType nt) return nt.simpleName();
        if (tn instanceof Ast.ArrayTypeNode) return "Array";
        if (tn instanceof Ast.NullableTypeNode) return "Nullable";
        return "T";
    }

    private static final java.util.Set<String> LUA_KEYWORDS = java.util.Set.of("and", "or", "not", "end", "repeat", "until",
        "then", "in", "nil", "local", "function", "goto", "elseif", "true", "false", "break", "do", "else", "for", "if",
        "return", "while");

    static String luaKeywordSafe(String n) {
        return LUA_KEYWORDS.contains(n) ? n + "_" : n;
    }

    static String paramList(MethodSym m) {
        var sb = new StringBuilder();
        for (var i = 0; i < m.params.size(); i++) {
            if (i > 0) sb.append(", ");
            var rk = m.refKind(i);
            if (rk == 1) sb.append("ref ");
            if (rk == 2) sb.append("out ");
            if (rk == 3) sb.append("in ");
            if (m.varargs && i == m.params.size() - 1) sb.append("params ");
            sb.append(show(m.params.get(i)));
        }
        return sb.toString();
    }

    static String methodDisplay(MethodSym m) {
        var owner = qualifiedDisplay(m.owner);
        if (m.isCtor) return owner + "." + m.owner.name + "(" + paramList(m) + ")";
        var name = m.name;
        if (m.property != null) name = m.property.isIndexer ? "this[]" : m.property.name;
        if (!m.typeParams.isEmpty()) {
            var sb = new StringBuilder(name).append('<');
            for (var i = 0; i < m.typeParams.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(m.typeParams.get(i).name);
            }
            name = sb.append('>').toString();
        }
        return owner + "." + name + "(" + paramList(m) + ")";
    }

    private void recordMembers(ClassSym c, Ast.ClassDecl cd) {
        var self = new ClassType(c, new ArrayList<>(c.typeParams));
        var hasTypedEquals = false;
        for (var m : c.methodsNamed("Equals")) {
            if (m.params.size() == 1 && Type.same(m.params.get(0), self)) hasTypedEquals = true;
        }
        if (!hasTypedEquals) {
            var eq = new MethodSym("Equals", c);
            eq.flags = Sym.PUBLIC | Sym.VIRTUAL;
            eq.ret = Type.BOOLEAN;
            eq.params.add(self);
            eq.paramNames.add("other");
            eq.refKinds.add(0);
            eq.defaults.add(null);
            eq.template = "CS.recordEq($0, $1)";
            eq.lua = "Equals";
            c.addMethod(eq);
        }
        if (c.recordComponents.isEmpty() && cd.components == null) return;
        if (c.methodsNamed("Deconstruct").isEmpty() && !c.recordComponents.isEmpty()) {
            var m = new MethodSym("Deconstruct", c);
            m.flags = Sym.PUBLIC;
            m.ret = Type.VOID;
            for (var f : c.recordComponents) {
                m.params.add(f.type);
                m.paramNames.add(f.name);
                m.refKinds.add(2);
                m.defaults.add(null);
            }
            m.lua = "Deconstruct";
            c.addMethod(m);
        }
    }

    void assignLuaNames(ClassSym c) {
        if (library) return;
        for (var f : c.fields.values()) c.luaNames.add(f.lua);
        for (var p : c.props.values()) {
            if (p.field != null) c.luaNames.add(p.field);
        }
        for (var list : c.methods.values()) {
            for (var m : list) {
                if (m.decl != null && m.decl.explicitInterface != null) continue;
                var over = overridden(m);
                if (over != null) {
                    m.lua = over.lua;
                } else if (list.size() == 1 && !inheritsName(c, m.name)) {
                    m.lua = Names.lua(m.name);
                } else {
                    m.lua = Names.lua(m.name) + "__" + overloadSuffix(m);
                }
                if (c.luaNames.contains(m.lua) && over == null && c.fields.containsKey(m.lua)) m.lua = m.lua + "__m";
                c.luaNames.add(m.lua);
            }
        }
        for (var p : c.props.values()) {
            if (p.decl != null && p.decl.explicitInterface != null) continue;
            for (var acc : new MethodSym[]{p.getter, p.setter}) {
                if (acc == null) continue;
                var over = overriddenProperty(p, acc);
                acc.lua = over != null ? over.lua : acc.name;
            }
        }
        for (var p : c.indexers) {
            var suffix = c.indexers.size() > 1 ? "__" + c.indexers.indexOf(p) : "";
            if (p.getter != null) p.getter.lua = "get_Item" + suffix;
            if (p.setter != null) p.setter.lua = "set_Item" + suffix;
        }
        var i = 0;
        for (var ctor : c.ctors) {
            if (ctor.lua.equals(".ctor") || ctor.lua.equals("__init")) ctor.lua = c.ctors.size() == 1 || ctor.params.isEmpty() && i == 0 && c.ctors.size() == 1 ? "__init" : "__init" + (++i);
        }
        var j = 0;
        for (var op : c.operators) op.lua = "op__" + (++j);
    }

    private boolean inheritsName(ClassSym c, String name) {
        var s = c.superclass == null ? null : c.superclass.classSym();
        while (s != null) {
            if (!s.methodsNamed(name).isEmpty()) return true;
            s = s.superclass == null ? null : s.superclass.classSym();
        }
        return false;
    }

    private String overloadSuffix(MethodSym m) {
        var sb = new StringBuilder();
        for (var p : m.params) {
            var e = Type.resolve(types.erasure(p));
            var s = e instanceof Type.Prim pr ? show(pr) : e instanceof Type.ArrayType at ? show(types.erasure(at.elem)) + "Arr" : e.classSym() != null ? e.classSym().name : "T";
            sb.append(Names.lua(s.replace("[]", "Arr").replace("<", "_").replace(">", "_").replace(",", "_").replace(" ", "")));
        }
        if (m.params.isEmpty()) sb.append('0');
        return sb.toString();
    }

    @Nullable MethodSym overridden(MethodSym m) {
        if (!m.has(Sym.OVERRIDE) && !m.has(Sym.NEW)) {
            return null;
        }
        var s = m.owner.superclass == null ? null : m.owner.superclass.classSym();
        while (s != null) {
            members(s);
            for (var cand : s.methodsNamed(m.name)) {
                if (cand.params.size() == m.params.size() && sameParams(cand, m) && !cand.isStatic()) return m.has(Sym.NEW) ? null : cand;
            }
            s = s.superclass == null ? null : s.superclass.classSym();
        }
        return null;
    }

    private @Nullable MethodSym overriddenProperty(PropSym p, MethodSym acc) {
        if (!p.has(Sym.OVERRIDE)) return null;
        var s = p.owner.superclass == null ? null : p.owner.superclass.classSym();
        while (s != null) {
            members(s);
            var bp = s.props.get(p.name);
            if (bp != null) {
                var bacc = acc == p.getter ? bp.getter : bp.setter;
                if (bacc != null) return bacc;
            }
            s = s.superclass == null ? null : s.superclass.classSym();
        }
        return null;
    }

    boolean sameParams(MethodSym a, MethodSym b) {
        if (a.params.size() != b.params.size()) return false;
        for (var i = 0; i < a.params.size(); i++) {
            if (!Type.same(types.erasure(a.params.get(i)), types.erasure(b.params.get(i))) && !(a.params.get(i) instanceof TypeVar || b.params.get(i) instanceof TypeVar)) return false;
        }
        return true;
    }

    private void collectExtensions() {
        var visible = new ArrayList<ClassSym>();
        if (lib != null) {
            for (var c : lib.classes) {
                if (c.hasExtensions) visible.add(c);
            }
        }
        for (var c : classes) {
            if (c.hasExtensions) visible.add(c);
        }
        for (var c : visible) {
            for (var list : c.methods.values()) {
                for (var m : list) {
                    if (m.isExtension) extensions.computeIfAbsent(m.name, k -> new ArrayList<>()).add(m);
                }
            }
        }
    }

    static final class TypeCtx {
        final @Nullable ClassSym cls;
        final @Nullable String namespace;
        final List<TypeVar> methodTypeParams = new ArrayList<>();

        TypeCtx(@Nullable ClassSym cls, @Nullable String namespace) {
            this.cls = cls;
            this.namespace = namespace;
        }

        TypeCtx withMethod(Ast.MethodDecl md) {
            var c = new TypeCtx(cls, namespace);
            c.methodTypeParams.addAll(methodTypeParams);
            for (var tp : md.typeParams) {
                if (tp.sym != null) c.methodTypeParams.add(tp.sym);
            }
            return c;
        }

        TypeCtx withTypeVars(List<TypeVar> vars) {
            var c = new TypeCtx(cls, namespace);
            c.methodTypeParams.addAll(methodTypeParams);
            c.methodTypeParams.addAll(vars);
            return c;
        }
    }

    TypeCtx classCtx(ClassSym c) {
        var top = c;
        while (top.outer != null) top = top.outer;
        var ns = top.decl == null ? null : top.decl.namespace;
        return new TypeCtx(c, ns);
    }

    Type resolveType(@Nullable TypeNode tn, TypeCtx ctx) {
        if (tn == null) return Type.UNKNOWN;
        var t = resolveType0(tn, ctx);
        tn.resolved = t;
        return t;
    }

    private Type resolveType0(TypeNode tn, TypeCtx ctx) {
        if (tn instanceof Ast.PrimTypeNode p) return predefined(p.name);
        if (tn instanceof Ast.ArrayTypeNode at) {
            var e = resolveType(at.elem, ctx);
            return e.isUnknown() ? Type.UNKNOWN : new Type.ArrayType(e, at.rank);
        }
        if (tn instanceof Ast.NullableTypeNode nt) {
            var inner = resolveType(nt.inner, ctx);
            if (isValueType(inner) && !isNullable(inner)) return nullableOf(inner);
            return inner;
        }
        if (tn instanceof Ast.TupleTypeNode tt) {
            var elems = new ArrayList<Type>();
            for (var e : tt.elems) elems.add(resolveType(e, ctx));
            var t = tupleType(elems);
            if (t instanceof ClassType ct && tt.names.stream().anyMatch(n -> n != null)) ct.names = new ArrayList<>(tt.names);
            return t;
        }
        if (tn instanceof Ast.VarTypeNode) return Type.UNKNOWN;
        if (!(tn instanceof Ast.NamedType nt)) return Type.UNKNOWN;
        if (nt.names.size() == 1 && nt.names.get(0).equals("var") && nt.args.get(0).isEmpty() && findClass(List.of("var"), 0, ctx, false) == null) return Type.UNKNOWN;
        if (nt.names.size() == 1 && nt.args.get(0).isEmpty()) {
            var n = nt.names.get(0);
            for (var i = ctx.methodTypeParams.size() - 1; i >= 0; i--) {
                if (ctx.methodTypeParams.get(i).name.equals(n)) return ctx.methodTypeParams.get(i);
            }
            for (var c = ctx.cls; c != null; c = c.outer) {
                for (var tv : c.typeParams) {
                    if (tv.name.equals(n)) return tv;
                }
            }
            var alias = aliasFor(n);
            if (alias != null) return alias;
        }
        var names = nt.names;
        ClassSym found = null;
        var used = 0;
        for (var k = names.size(); k >= 1 && found == null; k--) {
            var arity = nt.args.get(k - 1).size();
            found = findClass(names.subList(0, k), arity, ctx, true);
            if (found != null) used = k;
        }
        if (found == null) {
            var shown = String.join(".", names);
            if (names.size() > 1 && isNamespace(String.join(".", names.subList(0, names.size() - 1)))) {
                error(tn, "error CS0234: The type or namespace name '" + names.get(names.size() - 1) + "' does not exist in the namespace '"
                    + String.join(".", names.subList(0, names.size() - 1)) + "' (are you missing an assembly reference?)");
            } else {
                ClassSym other = null;
                var given = nt.args.get(names.size() - 1).size();
                for (var arity = 0; arity <= 8 && other == null; arity++) {
                    if (arity != given) other = findClass(names, arity, ctx, false);
                }
                if (other != null && names.size() == 1) {
                    var generic = show(new ClassType(other, new ArrayList<>(other.typeParams)));
                    var kind = other.typeParams.isEmpty() ? "non-generic type '" + generic + "' cannot be used with type arguments" : null;
                    if (kind != null) {
                        error(tn, "error CS0308: The " + kind);
                    } else {
                        error(tn, "error CS0305: Using the generic type '" + generic + "' requires " + other.typeParams.size() + " type argument" + (other.typeParams.size() == 1 ? "" : "s"));
                    }
                } else {
                    error(tn, "error CS0246: The type or namespace name '" + (names.size() > 1 ? names.get(0) : shown) + "' could not be found (are you missing a using directive or an assembly reference?)");
                }
            }
            return Type.UNKNOWN;
        }
        var outerArgs = new ArrayList<Type>();
        for (var a : nt.args.get(used - 1)) outerArgs.add(resolveType(a, ctx));
        var cur = found;
        var args = outerArgs;
        for (var k = used; k < names.size(); k++) {
            var arity = nt.args.get(k).size();
            var nested = findNested(cur, names.get(k), arity);
            if (nested == null) {
                error(tn, "error CS0426: The type name '" + names.get(k) + "' does not exist in the type '" + show(new ClassType(cur, args)) + "'");
                return Type.UNKNOWN;
            }
            var nargs = new ArrayList<Type>(args);
            for (var a : nt.args.get(k)) nargs.add(resolveType(a, ctx));
            cur = nested;
            args = nested.typeParams.size() == nargs.size() ? nargs : new ArrayList<>(nargs.subList(Math.max(0, nargs.size() - nested.typeParams.size()), nargs.size()));
        }
        if (cur.primitive != null && args.isEmpty() && !cur.isEnum()) return cur.primitive;
        if (cur.fullName.equals("System.Object")) return new ClassType(cur, List.of());
        if (!args.isEmpty() && args.size() != cur.typeParams.size()) {
            error(tn, "error CS0305: Using the generic type '" + show(new ClassType(cur, new ArrayList<>(cur.typeParams))) + "' requires " + cur.typeParams.size() + " type arguments");
            return Type.UNKNOWN;
        }
        if (args.isEmpty() && !cur.typeParams.isEmpty()) {
            var inherited = new ArrayList<Type>();
            for (var c = ctx.cls; c != null; c = c.outer) {
                if (c == cur || c == cur.outer) {
                    inherited.addAll(cur.typeParams);
                    break;
                }
            }
            if (inherited.size() == cur.typeParams.size()) return new ClassType(cur, inherited);
            error(tn, "error CS0305: Using the generic type '" + show(new ClassType(cur, new ArrayList<>(cur.typeParams))) + "' requires " + cur.typeParams.size() + " type arguments");
            return Type.UNKNOWN;
        }
        if (cur.fullName.equals("System.Nullable") && args.size() == 1) return nullableOf(args.get(0));
        return new ClassType(cur, args);
    }

    private @Nullable Type aliasFor(String n) {
        for (var imp : imports) {
            if (imp.alias != null && imp.alias.equals(n)) {
                var c = findClassByFullName(imp.name);
                if (c != null) return c.primitive != null ? c.primitive : new ClassType(c, List.of());
            }
        }
        return null;
    }

    Type predefined(String name) {
        return switch (name) {
            case "int" -> Type.INT;
            case "long" -> Type.LONG;
            case "short" -> Type.SHORT;
            case "byte" -> Type.UBYTE;
            case "sbyte" -> Type.BYTE;
            case "ushort" -> Type.USHORT;
            case "uint" -> Type.UINT;
            case "ulong" -> Type.ULONG;
            case "char" -> Type.CHAR;
            case "bool" -> Type.BOOLEAN;
            case "float" -> Type.FLOAT;
            case "double" -> Type.DOUBLE;
            case "decimal" -> Type.DECIMAL;
            case "void" -> Type.VOID;
            case "nint" -> Type.LONG;
            case "nuint" -> Type.ULONG;
            case "string" -> new ClassType(stringSym(), List.of());
            case "object", "dynamic" -> new ClassType(objectSym, List.of());
            default -> Type.UNKNOWN;
        };
    }

    ClassSym stringSym() {
        if (library && (stringSym == objectSym || stringSym == null)) {
            var s = byName.get("System.String");
            if (s != null) stringSym = s;
        }
        return stringSym;
    }

    boolean isNamespace(String ns) {
        if (namespaces.containsKey(ns)) return true;
        if (lib != null && lib.namespaces.containsKey(ns)) return true;
        for (var k : namespaces.keySet()) {
            if (k.startsWith(ns + ".")) return true;
        }
        if (lib != null) {
            for (var k : lib.namespaces.keySet()) {
                if (k.startsWith(ns + ".")) return true;
            }
        }
        return false;
    }

    private @Nullable ClassSym findClassByFullName(String full) {
        var c = byName.get(full);
        if (c == null && lib != null) c = lib.byName.get(full);
        return c;
    }

    private @Nullable ClassSym inNamespace(String ns, String name, int arity) {
        var key = arity == 0 ? name : name + "`" + arity;
        var m = namespaces.get(ns);
        var c = m == null ? null : m.get(key);
        if (c == null && lib != null) {
            var lm = lib.namespaces.get(ns);
            c = lm == null ? null : lm.get(key);
        }
        return c;
    }

    @Nullable ClassSym findNested(ClassSym c, String name, int arity) {
        var key = arity == 0 ? name : name + "`" + arity;
        for (var k = c; k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
            var n = k.nested.get(key);
            if (n != null) return n;
        }
        return null;
    }

    @Nullable ClassSym findClass(List<String> names, int arity, TypeCtx ctx, boolean report) {
        if (names.size() == 1) {
            var n = names.get(0);
            for (var c = ctx.cls; c != null; c = c.outer) {
                var nested = findNested(c, n, arity);
                if (nested != null) return nested;
            }
            var ns = ctx.namespace;
            while (ns != null) {
                var c = inNamespace(ns, n, arity);
                if (c != null) return c;
                var dot = ns.lastIndexOf('.');
                ns = dot < 0 ? null : ns.substring(0, dot);
            }
            var c = inNamespace("", n, arity);
            if (c != null) return c;
            for (var imp : imports) {
                if (imp.alias != null && imp.alias.equals(n)) return findClassByFullName(imp.name);
                if (imp.wildcard) {
                    var x = inNamespace(imp.name, n, arity);
                    if (x != null) return x;
                }
                if (imp.isStatic) {
                    var holder = findClassByFullName(imp.name);
                    if (holder != null) {
                        var nested = findNested(holder, n, arity);
                        if (nested != null) return nested;
                    }
                }
            }
            if (!library) {
                for (var ns2 : IMPLICIT_USINGS) {
                    var x = inNamespace(ns2, n, arity);
                    if (x != null) return x;
                }
            } else {
                for (var ns2 : List.of("System", "System.Collections.Generic", "System.Collections", "System.Linq", "System.Threading.Tasks", "System.Text")) {
                    var x = inNamespace(ns2, n, arity);
                    if (x != null) return x;
                }
            }
            return null;
        }
        var ns = String.join(".", names.subList(0, names.size() - 1));
        var c = inNamespace(ns, names.get(names.size() - 1), arity);
        if (c != null) return c;
        if (ctx.namespace != null) {
            c = inNamespace(ctx.namespace + "." + ns, names.get(names.size() - 1), arity);
            if (c != null) return c;
        }
        return null;
    }

    boolean isString(Type t) {
        t = Type.resolve(t);
        return t instanceof ClassType ct && ct.sym.fullName.equals("System.String");
    }

    boolean isObject(Type t) {
        t = Type.resolve(t);
        return t instanceof ClassType ct && ct.sym.fullName.equals("System.Object");
    }

    boolean isNullable(Type t) {
        t = Type.resolve(t);
        return t instanceof ClassType ct && ct.sym.fullName.equals("System.Nullable") && ct.args.size() == 1;
    }

    Type nullableInner(Type t) {
        t = Type.resolve(t);
        return t instanceof ClassType ct && ct.args.size() == 1 ? ct.args.get(0) : t;
    }

    Type nullableOf(Type t) {
        var n = libClass("System.Nullable", 1);
        if (n == null) return t;
        return new ClassType(n, List.of(t));
    }

    boolean isValueType(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim) return true;
        if (t instanceof ClassType ct) return ct.sym.valueType;
        if (t instanceof TypeVar tv) return tv.structConstraint;
        return false;
    }

    boolean isStructTable(Type t) {
        t = Type.resolve(t);
        if (!(t instanceof ClassType ct) || !ct.sym.valueType || ct.sym.isEnum()) return false;
        if (ct.sym.primitive != null) return false;
        var n = ct.sym.fullName;
        if (n.equals("System.Nullable")) return isStructTable(ct.args.get(0));
        if (ct.sym.library && !n.startsWith("System.ValueTuple")) return false;
        return true;
    }

    boolean isEnum(Type t) {
        t = Type.resolve(t);
        return t instanceof ClassType ct && ct.sym.isEnum();
    }

    boolean isDelegate(Type t) {
        t = Type.resolve(t);
        return t instanceof ClassType ct && ct.sym.isDelegate();
    }

    @Nullable MethodSym delegateInvoke(Type t) {
        t = Type.resolve(t);
        if (!(t instanceof ClassType ct) || !ct.sym.isDelegate()) return null;
        members(ct.sym);
        var list = ct.sym.methodsNamed("Invoke");
        return list.isEmpty() ? null : list.get(0);
    }

    Type tupleType(List<Type> elems) {
        var n = elems.size();
        if (n < 2 || n > 7) {
            var c = libClass("System.ValueTuple", Math.min(Math.max(n, 2), 7));
            return c == null ? Type.UNKNOWN : new ClassType(c, elems.size() <= 7 ? elems : elems.subList(0, 7));
        }
        var c = libClass("System.ValueTuple", n);
        return c == null ? Type.UNKNOWN : new ClassType(c, new ArrayList<>(elems));
    }

    boolean isTuple(Type t) {
        t = Type.resolve(t);
        return t instanceof ClassType ct && ct.sym.fullName.equals("System.ValueTuple") && !ct.args.isEmpty();
    }

    @Nullable ClassSym memberClass(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim p) return primClass(p);
        if (t instanceof ClassType ct) {
            members(ct.sym);
            return ct.sym;
        }
        if (t instanceof Type.ArrayType) return libClass("System.Array", 0);
        return null;
    }

    @Nullable ClassSym primClass(Type.Prim p) {
        var name = switch (p.tag) {
            case Type.T_INT -> "System.Int32";
            case Type.T_LONG -> "System.Int64";
            case Type.T_SHORT -> "System.Int16";
            case Type.T_UBYTE -> "System.Byte";
            case Type.T_BYTE -> "System.SByte";
            case Type.T_USHORT -> "System.UInt16";
            case Type.T_UINT -> "System.UInt32";
            case Type.T_ULONG -> "System.UInt64";
            case Type.T_CHAR -> "System.Char";
            case Type.T_BOOLEAN -> "System.Boolean";
            case Type.T_FLOAT -> "System.Single";
            case Type.T_DOUBLE -> "System.Double";
            case Type.T_DECIMAL -> "System.Decimal";
            default -> null;
        };
        if (name == null) return null;
        var c = libClass(name, 0);
        if (c != null) members(c);
        return c;
    }

    @Nullable ClassType asSuper(Type t, ClassSym target) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim p) {
            var pc = primClass(p);
            if (pc == null) return null;
            if (pc == target) return new ClassType(pc, List.of());
            return types.asSuper(new ClassType(pc, List.of()), target);
        }
        if (t instanceof Type.ArrayType at) {
            var n = target.fullName;
            if (n.equals("System.Collections.Generic.IEnumerable") || n.equals("System.Collections.Generic.IList") || n.equals("System.Collections.Generic.ICollection")
                || n.equals("System.Collections.Generic.IReadOnlyList") || n.equals("System.Collections.Generic.IReadOnlyCollection")) {
                return new ClassType(target, List.of(at.elem));
            }
            if (n.equals("System.Array") || n.equals("System.Object") || n.equals("System.Collections.IEnumerable") || n.equals("System.ICloneable")) {
                return new ClassType(target, List.of());
            }
            return null;
        }
        if (isString(t) && target.fullName.equals("System.Collections.Generic.IEnumerable")) return new ClassType(target, List.of(Type.CHAR));
        return types.asSuper(t, target);
    }

    @Nullable Type elementType(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.ArrayType at) return at.elem;
        if (isString(t)) return Type.CHAR;
        var ie = libClass("System.Collections.Generic.IEnumerable", 1);
        if (ie != null) {
            var sup = asSuper(t, ie);
            if (sup != null && sup.args.size() == 1) return sup.args.get(0);
        }
        var mc = memberClass(t);
        if (mc != null) {
            for (var k = mc; k != null; k = k.superclass == null ? null : k.superclass.classSym()) {
                for (var m : k.methodsNamed("GetEnumerator")) {
                    if (!m.params.isEmpty()) continue;
                    var et = Types.subst(m.ret, Types.siteBindings(t));
                    var ec = memberClass(et);
                    if (ec != null) {
                        var cur = findProperty(et, "Current");
                        if (cur != null) return Types.subst(cur.type, Types.siteBindings(et));
                    }
                }
            }
        }
        if (isObject(t)) return null;
        var nonGeneric = libClass("System.Collections.IEnumerable", 0);
        if (nonGeneric != null && asSuper(t, nonGeneric) != null) return new ClassType(objectSym, List.of());
        return null;
    }

    @Nullable PropSym findProperty(Type t, String name) {
        var c = memberClass(t);
        var seen = new java.util.HashSet<ClassSym>();
        var queue = new ArrayList<ClassSym>();
        if (c != null) queue.add(c);
        if (Type.resolve(t) instanceof TypeVar tv) {
            for (var b : tv.bounds) {
                var bc = memberClass(b);
                if (bc != null) queue.add(bc);
            }
        }
        while (!queue.isEmpty()) {
            var k = queue.remove(0);
            if (!seen.add(k)) continue;
            members(k);
            var p = k.props.get(name);
            if (p != null) return p;
            if (k.superclass != null && k.superclass.classSym() != null) queue.add(k.superclass.classSym());
            for (var i : k.interfaces) {
                if (i.classSym() != null) queue.add(i.classSym());
            }
        }
        return null;
    }

    Map<String, ClassSym> allClasses() {
        var m = new LinkedHashMap<String, ClassSym>();
        for (var c : classes) m.put(c.fullName, c);
        return m;
    }
}
