// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.golang.Type.Named;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Checker extends CheckStmt {
    static final class DeclInfo {
        final Ast.Decl decl;
        final Obj.Scope fileScope;
        List<Obj.Var> lhs = List.of();
        Ast.@Nullable Expr init;
        Ast.@Nullable Expr type;
        boolean inherited;
        Constant iota = Constant.ofInt(0);
        final Set<Obj> deps = new LinkedHashSet<>();

        DeclInfo(Ast.Decl decl, Obj.Scope fileScope) {
            this.decl = decl;
            this.fileScope = fileScope;
        }
    }

    private final Program program;
    final Map<Obj, DeclInfo> objMap = new LinkedHashMap<>();
    private final IdentityHashMap<Obj, Integer> color = new IdentityHashMap<>();
    private final List<Obj> path = new ArrayList<>();
    private final Map<String, List<Obj.Func>> methods = new HashMap<>();
    private final List<Obj.PkgName> imports = new ArrayList<>();
    private final IdentityHashMap<Obj, Obj.PkgName> dotImports = new IdentityHashMap<>();
    private @Nullable DeclInfo currentDecl;
    private final IdentityHashMap<Obj.Func, DeclInfo> funcDecls = new IdentityHashMap<>();

    Checker(Program program, Obj.Pkg pkg, String src, String fileName, boolean library) {
        super(program.info, pkg, src, program.errors, fileName, library, program.instances);
        this.program = program;
    }

    void checkFile(Ast.File file) {
        var fileScope = new Obj.Scope(pkg.scope, null, false);
        collectObjects(file, fileScope);
        packageObjects();
        processLater();
        if (!library) {
            initOrder();
            unusedImports();
        } else {
            initOrder();
        }
        finishUntyped();
    }

    private void collectObjects(Ast.File file, Obj.Scope fileScope) {
        scope = fileScope;
        var pkgName = file.pkgName;
        if (pkgName != null && !library && !pkgName.value.equals("main")) {
            error(pkgName.pos, pkgName.pos + pkgName.value.length(), "package " + pkgName.value + " is not a main package");
        }
        var first = -1;
        Ast.ConstDecl last = null;
        var decls = file.decls;
        for (var index = 0; index < decls.size(); index++) {
            var d = decls.get(index);
            if (!(d instanceof Ast.ConstDecl)) first = -1;
            if (d instanceof Ast.ImportDecl imp) {
                collectImport(imp, fileScope);
            } else if (d instanceof Ast.ConstDecl s) {
                if (first < 0 || s.group == null || !(decls.get(index - 1) instanceof Ast.ConstDecl prev) || prev.group != s.group) {
                    first = index;
                    last = null;
                }
                var iotaVal = Constant.ofInt(index - first);
                var inherited = true;
                if (s.type != null || !s.values.isEmpty()) {
                    last = s;
                    inherited = false;
                } else if (last == null) {
                    inherited = false;
                }
                var values = last != null ? last.values : List.<Ast.Expr>of();
                for (var i = 0; i < s.names.size(); i++) {
                    var name = s.names.get(i);
                    var obj = new Obj.Const(name.value, null, name.pos, pkg, iotaVal);
                    obj.packageLevel = true;
                    var di = new DeclInfo(s, fileScope);
                    di.type = last != null ? last.type : null;
                    di.init = i < values.size() ? values.get(i) : null;
                    di.inherited = inherited;
                    di.iota = iotaVal;
                    declarePkgObj(name, obj, di);
                }
                arity(s.pos, s.names, values, true, inherited);
            } else if (d instanceof Ast.VarDecl s) {
                var lhs = new ArrayList<Obj.Var>();
                for (var name : s.names) {
                    var v = new Obj.Var(name.value, null, name.pos, pkg);
                    v.packageLevel = true;
                    v.used = true;
                    lhs.add(v);
                }
                DeclInfo shared = null;
                if (s.values.size() == 1 && s.names.size() > 1) {
                    shared = new DeclInfo(s, fileScope);
                    shared.lhs = lhs;
                    shared.type = s.type;
                    shared.init = s.values.get(0);
                }
                for (var i = 0; i < s.names.size(); i++) {
                    DeclInfo di;
                    if (shared != null) {
                        di = shared;
                    } else {
                        di = new DeclInfo(s, fileScope);
                        di.type = s.type;
                        di.init = i < s.values.size() ? s.values.get(i) : null;
                    }
                    declarePkgObj(s.names.get(i), lhs.get(i), di);
                }
                if (s.type == null || !s.values.isEmpty()) arity(s.pos, s.names, s.values, false, false);
            } else if (d instanceof Ast.TypeDecl s) {
                var obj = new Obj.TypeName(s.name.value, null, s.name.pos, pkg);
                obj.packageLevel = true;
                declarePkgObj(s.name, obj, new DeclInfo(s, fileScope));
            } else if (d instanceof Ast.FuncDecl s) {
                var name = s.name.value;
                var obj = new Obj.Func(name, null, s.name.pos, pkg);
                obj.decl = s;
                obj.packageLevel = true;
                obj.external = s.body == null && library;
                var di = new DeclInfo(s, fileScope);
                var recv = s.recv;
                if (recv == null) {
                    if (name.equals("init") || (name.equals("main") && pkg.name.equals("main"))) {
                        if (!s.typeParams.isEmpty()) {
                            errorf(s.typeParams.get(0), "func " + name + " must have no type parameters");
                        }
                        if (!s.type.params.isEmpty() || !s.type.results.isEmpty()) {
                            error(s.name.pos, s.name.pos + name.length(), "func " + name + " must have no arguments and no return values");
                        }
                    }
                    if (name.equals("init")) {
                        recordDef(s.name, obj);
                        if (s.body == null) error(s.name.pos, s.name.pos + 4, "missing function body");
                    } else {
                        declarePkgObj(s.name, obj, null);
                    }
                } else {
                    obj.isMethod = true;
                    var base = recvBase(recv.type);
                    if (base != null && !name.equals("_")) {
                        obj.ptrRecv = base.ptr;
                        methods.computeIfAbsent(base.name, k -> new ArrayList<>()).add(obj);
                    }
                    recordDef(s.name, obj);
                }
                if (s.body == null && !library) {
                    error(s.name.pos, s.name.pos + name.length(), "missing function body");
                }
                objMap.put(obj, di);
                funcDecls.put(obj, di);
                info.funcs.add(obj);
            }
        }
        for (var obj : fileScope.elems.values()) {
            if (obj instanceof Obj.PkgName pn) {
                var alt = pkg.scope.lookupLocal(pn.name);
                if (alt != null) {
                    error(alt.pos, alt.pos + alt.name.length(), alt.name + " already declared through import of package " + pn.imported.name
                        + " (\"" + pn.imported.path + "\")\n\t" + where(pn.pos) + "other declaration of " + pn.name);
                }
            }
        }
    }

    private record RecvBase(String name, boolean ptr) {
    }

    private static @Nullable RecvBase recvBase(Ast.Expr t) {
        var ptr = false;
        while (true) {
            if (t instanceof Ast.ParenExpr p) {
                t = p.x;
            } else if (t instanceof Ast.Operation op && op.op == Ast.Op.MUL && op.y == null && !ptr) {
                ptr = true;
                t = op.x;
            } else if (t instanceof Ast.IndexExpr ix) {
                t = ix.x;
            } else {
                break;
            }
        }
        if (t instanceof Ast.Name n) return new RecvBase(n.value, ptr);
        return null;
    }

    private void declarePkgObj(Ast.Name id, Obj obj, @Nullable DeclInfo di) {
        if (obj.name.equals("init")) {
            error(id.pos, id.pos + 4, "cannot declare init - must be func");
            return;
        }
        if (obj.name.equals("main") && pkg.name.equals("main") && !(obj instanceof Obj.Func)) {
            error(id.pos, id.pos + 4, "cannot declare main - must be func");
            return;
        }
        declare(pkg.scope, id, obj);
        if (di != null) objMap.put(obj, di);
        pkg.objects.add(obj);
    }

    private void collectImport(Ast.ImportDecl imp, Obj.Scope fileScope) {
        var pathConst = Constant.fromLiteral(imp.path);
        if (pathConst.kind != Constant.Kind.STRING) {
            errorf(imp.path, "invalid import path: " + imp.path.value);
            return;
        }
        var path = pathConst.str;
        if (path.isEmpty()) {
            errorf(imp.path, "invalid import path (empty string)");
            return;
        }
        var imported = program.importPackage(path, this, imp);
        if (imported == null) return;
        var local = imp.localName;
        var name = local != null ? local.value : imported.name;
        if (name.equals("init")) {
            errorf(imp, "cannot import package as init - init must be a func");
            return;
        }
        var pn = new Obj.PkgName(name, imp.path.pos, pkg, imported, imp);
        if (local != null) recordDef(local, pn);
        if (name.equals(".")) {
            for (var obj : imported.scope.elems.values()) {
                if (obj.exported()) {
                    var alt = fileScope.insert(obj);
                    if (alt != null) {
                        errorf(imp, obj.name + " redeclared in this block");
                    } else {
                        dotImports.put(obj, pn);
                    }
                }
            }
            imports.add(pn);
            return;
        }
        if (name.equals("_")) return;
        var alt = fileScope.insert(pn);
        if (alt != null) {
            errorf(imp.path, name + " redeclared in this block\n\t" + where(alt.pos) + "other declaration of " + name);
            return;
        }
        imports.add(pn);
    }

    @Override
    void markDotImport(Obj obj) {
        var pn = dotImports.get(obj);
        if (pn != null) pn.used = true;
    }

    private void unusedImports() {
        for (var pn : imports) {
            if (!pn.used) {
                var decl = pn.decl;
                var at = decl == null ? pn.pos : decl.pos;
                var end = decl == null ? at + 1 : Ast.endPos(decl.path, src);
                var local = decl == null ? null : decl.localName;
                if (local != null && !local.value.equals(".") && !local.value.equals(pn.imported.name)) {
                    softError(at, end, "\"" + pn.imported.path + "\" imported as " + local.value + " and not used");
                } else {
                    softError(at, end, "\"" + pn.imported.path + "\" imported and not used");
                }
            }
        }
    }

    private void packageObjects() {
        var objs = new ArrayList<>(objMap.keySet());
        for (var obj : objs) {
            var di = objMap.get(obj);
            if (obj instanceof Obj.TypeName tn && !(di != null && di.decl instanceof Ast.TypeDecl td && td.alias)) objDecl(tn);
        }
        for (var obj : objs) {
            if (obj instanceof Obj.TypeName) objDecl(obj);
        }
        for (var obj : objs) {
            if (!(obj instanceof Obj.TypeName)) objDecl(obj);
        }
        for (var entry : methods.entrySet()) {
            for (var m : entry.getValue()) {
                if (m.type == null) objDecl(m);
            }
        }
    }

    @Override
    void objDecl(Obj obj) {
        var c = color.getOrDefault(obj, 0);
        if (c == 2) return;
        var di = objMap.get(obj);
        if (di == null) return;
        if (c == 1) {
            var start = path.indexOf(obj);
            if (obj instanceof Obj.TypeName tn) {
                if (tn.type instanceof Named) return;
                if (cycleIsValid(start)) return;
            } else if (obj instanceof Obj.Func) {
                return;
            } else if (cycleIsValid(start)) {
                return;
            }
            cycleError(start);
            if (obj.type == null) obj.type = Universe.INVALID;
            return;
        }
        color.put(obj, 1);
        path.add(obj);
        var savedScope = scope;
        var savedFn = fn;
        var savedIota = iota;
        var savedDecl = currentDecl;
        scope = di.fileScope;
        fn = null;
        iota = null;
        currentDecl = di;
        try {
            if (obj instanceof Obj.Const cst) {
                constDecl(cst, di.type, di.init, di.inherited, di.iota);
            } else if (obj instanceof Obj.Var v) {
                pkgVarDecl(v, di);
            } else if (obj instanceof Obj.TypeName tn) {
                typeDecl(tn, (Ast.TypeDecl) di.decl);
            } else if (obj instanceof Obj.Func f) {
                funcDecl(f, di);
            }
        } finally {
            scope = savedScope;
            fn = savedFn;
            iota = savedIota;
            currentDecl = savedDecl;
            path.remove(path.size() - 1);
            color.put(obj, 2);
        }
    }

    private boolean cycleIsValid(int start) {
        if (start < 0) return true;
        for (var i = start; i < path.size(); i++) {
            if (path.get(i) instanceof Obj.TypeName || path.get(i) instanceof Obj.Func) return true;
        }
        return false;
    }

    private void cycleError(int start) {
        if (start < 0) start = 0;
        var obj = path.get(start);
        var n = path.size() - start;
        if (n == 1) {
            if (obj instanceof Obj.TypeName) {
                error(obj.pos, obj.pos + obj.name.length(), "invalid recursive type: " + obj.name + " refers to itself");
            } else {
                error(obj.pos, obj.pos + obj.name.length(), "invalid cycle in declaration: " + obj.name + " refers to itself");
            }
            return;
        }
        var msg = new StringBuilder(obj instanceof Obj.TypeName ? "invalid recursive type " + obj.name : "invalid cycle in declaration of " + obj.name);
        for (var i = 0; i < n; i++) {
            var a = path.get(start + i);
            var b = path.get(start + (i + 1) % n);
            msg.append("\n\t").append(where(a.pos)).append(a.name).append(" refers to ").append(b.name);
        }
        error(obj.pos, obj.pos + obj.name.length(), msg.toString());
    }

    private void pkgVarDecl(Obj.Var v, DeclInfo di) {
        if (!di.lhs.isEmpty()) {
            var t = di.type;
            if (t != null) {
                var vt = varType(t);
                for (var o : di.lhs) o.type = vt;
            }
            var init = di.init;
            if (init != null) initVars(di.lhs, List.of(init), null);
            for (var o : di.lhs) {
                if (o.type == null) o.type = Universe.INVALID;
                color.put(o, 2);
            }
            return;
        }
        varDecl(v, di.type, di.init, true);
    }

    private void funcDecl(Obj.Func obj, DeclInfo di) {
        var fdecl = (Ast.FuncDecl) di.decl;
        var sig = funcType(fdecl.type, fdecl.recv, fdecl.typeParams, fdecl);
        obj.type = sig;
        if (obj.isMethod) {
            var recv = sig.recv;
            if (recv != null) {
                var rt = recv.type();
                if (rt instanceof Type.Pointer p) rt = p.elem;
                if (rt instanceof Named n) obj.recvNamed = n.orig();
                validateReceiver(recv, fdecl);
            }
        }
        if (!fdecl.typeParams.isEmpty() && fdecl.body == null && !library) {
            errorf(fdecl, "generic function is missing function body");
        }
        var body = fdecl.body;
        if (body != null) {
            later.add(() -> {
                var saved = currentDecl;
                currentDecl = di;
                try {
                    funcBody(fdecl, obj.name, sig, body);
                } finally {
                    currentDecl = saved;
                }
            });
        }
    }

    private void validateReceiver(Obj.Var recv, Ast.FuncDecl fdecl) {
        later.add(() -> {
            var rt = recv.type();
            var isPtr = false;
            if (rt instanceof Type.Pointer p) {
                rt = p.elem;
                isPtr = true;
            }
            if (rt == Universe.INVALID) return;
            var at = fdecl.recv == null ? fdecl.name : fdecl.recv.type;
            if (rt instanceof Named n) {
                if (n.obj.pkg != pkg) {
                    errorf(at, "cannot define new methods on non-local type " + typeString(rt));
                    return;
                }
                var u = n.under();
                if (u instanceof Type.Pointer || u instanceof Type.Interface) {
                    errorf(at, "invalid receiver type " + typeString(isPtr ? new Type.Pointer(rt) : rt) + " (pointer or interface type)");
                }
            } else if (rt instanceof Type.Basic) {
                errorf(at, "cannot define new methods on non-local type " + typeString(rt));
            } else {
                errorf(at, "invalid receiver type " + typeString(recv.type()));
            }
        });
    }

    @Override
    void collectMethods(Obj.TypeName obj, Named named) {
        var list = methods.remove(obj.name);
        if (list == null || obj.pkg != pkg || !obj.packageLevel) {
            if (list != null) methods.put(obj.name, list);
            return;
        }
        var seen = new HashMap<String, Obj.Func>();
        for (var m : list) {
            var alt = seen.get(m.name);
            if (alt != null) {
                error(m.pos, m.pos + m.name.length(), "method " + obj.name + "." + m.name + " already declared at " + where(alt.pos).replaceAll(": $", ""));
                continue;
            }
            seen.put(m.name, m);
            m.recvNamed = named;
            named.methods.add(m);
        }
        later.add(() -> {
            if (named.under() instanceof Type.Struct st) {
                for (var f : st.fields) {
                    var m = seen.get(f.name);
                    if (m != null && !f.name.equals("_")) {
                        error(m.pos, m.pos + m.name.length(), "field and method with the same name " + f.name + "\n\t" + where(f.pos) + "other declaration of " + f.name);
                    }
                }
            }
        });
    }

    @Override
    void noteVarUse(Obj.Var v) {
        super.noteVarUse(v);
        addDep(v);
    }

    void addDep(Obj obj) {
        var d = currentDecl;
        if (d != null && obj.isPackageLevel() && obj.pkg == pkg) d.deps.add(obj);
    }

    @Override
    void ident(Operand x, Ast.Name e, boolean wantType) {
        super.ident(x, e, wantType);
        var obj = info.uses.get(e);
        if (obj instanceof Obj.Func || obj instanceof Obj.Const) addDep(obj);
    }

    @Override
    void selector(Operand x, Ast.SelectorExpr e, boolean wantType) {
        super.selector(x, e, wantType);
        var sel = info.selections.get(e);
        if (sel != null && sel.obj() instanceof Obj.Func f) {
            addDep(f.orig());
        }
    }

    private void initOrder() {
        var varDecls = new ArrayList<DeclInfo>();
        var seenDecls = new IdentityHashMap<DeclInfo, Boolean>();
        for (var entry : objMap.entrySet()) {
            if (entry.getKey() instanceof Obj.Var && !seenDecls.containsKey(entry.getValue())) {
                seenDecls.put(entry.getValue(), true);
                varDecls.add(entry.getValue());
            }
        }
        var varOf = new IdentityHashMap<Obj, DeclInfo>();
        for (var entry : objMap.entrySet()) {
            if (entry.getKey() instanceof Obj.Var) varOf.put(entry.getKey(), entry.getValue());
        }
        var varDeps = new IdentityHashMap<DeclInfo, Set<DeclInfo>>();
        for (var d : varDecls) {
            var result = new LinkedHashSet<DeclInfo>();
            var visited = new IdentityHashMap<Obj, Boolean>();
            var work = new ArrayList<>(d.deps);
            while (!work.isEmpty()) {
                var o = work.remove(work.size() - 1);
                if (visited.containsKey(o)) continue;
                visited.put(o, true);
                if (o instanceof Obj.Var) {
                    var vd = varOf.get(o);
                    if (vd != null) result.add(vd);
                } else if (o instanceof Obj.Func f) {
                    var fd = funcDecls.get(f.orig());
                    if (fd != null) work.addAll(fd.deps);
                }
            }
            varDeps.put(d, result);
        }
        var done = new IdentityHashMap<DeclInfo, Boolean>();
        var order = new ArrayList<DeclInfo>();
        while (order.size() < varDecls.size()) {
            DeclInfo next = null;
            for (var d : varDecls) {
                if (done.containsKey(d)) continue;
                var ready = true;
                for (var dep : varDeps.getOrDefault(d, Set.of())) {
                    if (dep != d && !done.containsKey(dep)) {
                        ready = false;
                        break;
                    }
                }
                if (ready) {
                    next = d;
                    break;
                }
            }
            if (next == null) {
                for (var d : varDecls) {
                    if (done.containsKey(d)) continue;
                    var vd = (Ast.VarDecl) d.decl;
                    var name = vd.names.get(0);
                    error(name.pos, name.pos + name.value.length(), "initialization cycle for " + name.value);
                    done.put(d, true);
                    order.add(d);
                    break;
                }
                continue;
            }
            done.put(next, true);
            order.add(next);
        }
        program.varOrder.put(pkg, order);
    }
}
