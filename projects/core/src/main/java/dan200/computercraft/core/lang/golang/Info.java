// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class Info {
    enum Mode { INVALID, NOVALUE, BUILTIN, TYPEXPR, CONSTANT, VARIABLE, MAPINDEX, VALUE, NILVALUE, COMMAOK }

    record TV(Mode mode, Type type, @Nullable Constant value) {
    }

    enum SelKind { FIELD, METHOD_VAL, METHOD_EXPR }

    @SuppressWarnings("ArrayRecordComponent")
    record Selection(SelKind kind, Type recv, Obj obj, int[] index, boolean indirect) {
    }

    record Instance(List<Type> typeArgs, Type type) {
    }

    final IdentityHashMap<Ast.Expr, TV> types = new IdentityHashMap<>();
    final IdentityHashMap<Ast.Name, Obj> defs = new IdentityHashMap<>();
    final IdentityHashMap<Ast.Name, Obj> uses = new IdentityHashMap<>();
    final IdentityHashMap<Ast.SelectorExpr, Selection> selections = new IdentityHashMap<>();
    final IdentityHashMap<Ast.Expr, Instance> instances = new IdentityHashMap<>();
    final IdentityHashMap<Ast.CaseClause, Obj.Var> caseVars = new IdentityHashMap<>();
    final IdentityHashMap<Object, List<Obj.Var>> results = new IdentityHashMap<>();
    final List<Ast.Decl> initOrder = new ArrayList<>();
    final IdentityHashMap<Object, Boolean> hasDefer = new IdentityHashMap<>();
    final IdentityHashMap<Object, Boolean> mayRunLong = new IdentityHashMap<>();
    final IdentityHashMap<Object, Boolean> hasRecover = new IdentityHashMap<>();
    final IdentityHashMap<Ast.Stmt, String> labels = new IdentityHashMap<>();
    final IdentityHashMap<Ast.BranchStmt, Ast.Stmt> branchTargets = new IdentityHashMap<>();
    final List<Obj.Func> funcs = new ArrayList<>();
    final IdentityHashMap<Obj.Func, List<List<Type>>> funcInstances = new IdentityHashMap<>();
    final List<Obj.Pkg> packages = new ArrayList<>();
    final Map<String, Ast.File> libFiles = new java.util.HashMap<>();

    @Nullable TV tv(Ast.Expr e) {
        return types.get(e);
    }

    Type typeOf(Ast.Expr e) {
        var tv = types.get(e);
        if (tv != null) return tv.type();
        if (e instanceof Ast.Name n) {
            var obj = uses.get(n);
            if (obj == null) obj = defs.get(n);
            if (obj != null) return obj.type();
        }
        return Universe.INVALID;
    }

    @Nullable Obj objOf(Ast.Name n) {
        var obj = uses.get(n);
        return obj != null ? obj : defs.get(n);
    }
}
