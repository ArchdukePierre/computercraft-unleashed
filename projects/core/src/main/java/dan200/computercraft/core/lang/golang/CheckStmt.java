// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.golang.Ast.Op;
import dan200.computercraft.core.lang.golang.Info.Mode;
import dan200.computercraft.core.lang.golang.Type.Named;
import dan200.computercraft.core.lang.golang.Type.TypeParam;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

abstract class CheckStmt extends CheckExpr {
    private static final int BREAK_OK = 1;
    private static final int CONTINUE_OK = 2;
    private static final int FALLTHROUGH_OK = 4;
    private static final int FINAL_SWITCH_CASE = 8;
    private static final int IN_TYPE_SWITCH = 16;

    private List<Obj.Var> locals = new ArrayList<>();
    private final List<Ast.Stmt> breakTargets = new ArrayList<>();
    private final List<Ast.Stmt> continueTargets = new ArrayList<>();
    private boolean hasLabel;

    CheckStmt(Info info, Obj.Pkg pkg, String src, List<Err> errors, String fileName, boolean library, Map<Named, List<Named>> instances) {
        super(info, pkg, src, errors, fileName, library, instances);
    }

    @Override
    void funcBody(Object node, String name, Type.Signature sig, Ast.BlockStmt body) {
        var savedScope = scope;
        var savedFn = fn;
        var savedLocals = locals;
        var savedIota = iota;
        var savedBreaks = new ArrayList<>(breakTargets);
        var savedConts = new ArrayList<>(continueTargets);
        var savedHasLabel = hasLabel;
        var fscope = funcScopes.get(node);
        if (fscope == null) fscope = new Obj.Scope(scope, node, true);
        scope = fscope;
        var ctx = new FuncCtx(node, sig, savedFn);
        fn = ctx;
        locals = new ArrayList<>();
        iota = null;
        breakTargets.clear();
        continueTargets.clear();
        hasLabel = false;
        for (var v : sig.params.vars) {
            v.used = true;
        }
        var recv = sig.recv;
        if (recv != null) recv.used = true;
        for (var v : sig.results.vars) {
            v.used = true;
            ctx.results.add(v);
        }
        ctx.namedResults = !sig.results.vars.isEmpty() && !sig.results.vars.get(0).name.isEmpty();
        info.results.put(node, ctx.results);
        try {
            stmtList(0, body.list);
            if (hasLabel) labels(body);
            if (sig.results.size() > 0 && !isTerminating(body, "")) {
                error(body.rbrace, body.rbrace + 1, "missing return");
            }
            usage();
        } finally {
            scope = savedScope;
            fn = savedFn;
            locals = savedLocals;
            iota = savedIota;
            breakTargets.clear();
            breakTargets.addAll(savedBreaks);
            continueTargets.clear();
            continueTargets.addAll(savedConts);
            hasLabel = savedHasLabel;
        }
    }

    private void usage() {
        var unused = new ArrayList<Obj.Var>();
        for (var v : locals) {
            if (!v.used && !v.name.equals("_")) unused.add(v);
        }
        unused.sort(Comparator.comparingInt(v -> v.pos));
        for (var v : unused) softError(v.pos, v.pos + v.name.length(), "declared and not used: " + v.name);
    }

    Obj.Var newLocal(String name, @Nullable Type type, int pos) {
        var v = new Obj.Var(name, type, pos, pkg);
        var f = fn;
        v.owner = f == null ? null : f.node;
        locals.add(v);
        return v;
    }

    private void stmtList(int ctxt, List<Ast.Stmt> list) {
        var ok = (ctxt & FALLTHROUGH_OK) != 0;
        var inner = ctxt & ~(FALLTHROUGH_OK | FINAL_SWITCH_CASE);
        var end = list.size();
        while (end > 0 && list.get(end - 1) instanceof Ast.EmptyStmt) end--;
        for (var i = 0; i < list.size(); i++) {
            var c = inner;
            if (ok && i + 1 == end) c |= FALLTHROUGH_OK;
            if ((ctxt & FINAL_SWITCH_CASE) != 0 && i + 1 == end) c |= FINAL_SWITCH_CASE;
            stmt(c, list.get(i));
        }
    }

    private void simpleStmt(Ast.@Nullable Stmt s) {
        if (s != null) stmt(0, s);
    }

    private void stmt(int ctxt, Ast.Stmt s) {
        if (++depth > 400) {
            depth--;
            error(s.pos, s.pos + 1, "statement too deeply nested");
            return;
        }
        try {
            stmt0(ctxt, s);
        } finally {
            depth--;
        }
    }

    private void stmt0(int ctxt, Ast.Stmt s0) {
        var inner = ctxt & ~(FALLTHROUGH_OK | FINAL_SWITCH_CASE | IN_TYPE_SWITCH);
        if (s0 instanceof Ast.EmptyStmt) {
            return;
        } else if (s0 instanceof Ast.DeclStmt s) {
            declStmt(s.decls);
        } else if (s0 instanceof Ast.LabeledStmt s) {
            hasLabel = true;
            stmt(ctxt, s.stmt);
        } else if (s0 instanceof Ast.ExprStmt s) {
            var x = new Operand();
            hasCallOrRecv = false;
            rawExpr(x, s.x, null, false);
            var kind = exprKind(s.x);
            String msg;
            switch (x.mode) {
                case BUILTIN -> msg = "must be called";
                case TYPEXPR -> msg = "is not an expression";
                case INVALID -> {
                    return;
                }
                default -> {
                    if (kind == 2) return;
                    msg = "is not used";
                }
            }
            errorf(x, operandString(x) + " " + msg);
        } else if (s0 instanceof Ast.SendStmt s) {
            var ch = new Operand();
            var val = new Operand();
            expr(ch, s.chan);
            expr(val, s.value);
            if (ch.mode == Mode.INVALID || val.mode == Mode.INVALID) return;
            var u = Predicates.coreType(ch.type);
            if (u == null) {
                errorf(s.chan, INVALID_OP + "cannot send to " + operandString(ch) + ": no core type");
                return;
            }
            if (!(u instanceof Type.Chan c)) {
                errorf(s.chan, INVALID_OP + "cannot send to non-channel " + operandString(ch));
                return;
            }
            if (c.dir == Type.RECV_ONLY) {
                errorf(s.chan, INVALID_OP + "cannot send to receive-only channel " + operandString(ch));
                return;
            }
            assignment(val, c.elem, "send");
        } else if (s0 instanceof Ast.AssignStmt s) {
            assignStmt(s);
        } else if (s0 instanceof Ast.CallStmt s) {
            suspendedCall(s.tok == Tok.GO ? "go" : "defer", s.call);
            if (s.tok == Tok.DEFER) {
                var f = fn;
                if (f != null) info.hasDefer.put(f.node, true);
            }
        } else if (s0 instanceof Ast.ReturnStmt s) {
            returnStmt(s);
        } else if (s0 instanceof Ast.BranchStmt s) {
            branchStmt(ctxt, s);
        } else if (s0 instanceof Ast.BlockStmt s) {
            openScope(null);
            try {
                stmtList(inner, s.list);
            } finally {
                closeScope();
            }
        } else if (s0 instanceof Ast.IfStmt s) {
            openScope(null);
            try {
                simpleStmt(s.init);
                var x = new Operand();
                var cond = s.cond;
                if (cond != null) {
                    expr(x, cond);
                    if (x.mode != Mode.INVALID && !Predicates.isBoolean(x.type)) {
                        errorf(cond, "non-boolean condition in if statement");
                    }
                }
                stmt(inner, s.then);
                var e = s.elseStmt;
                if (e != null) stmt(inner, e);
            } finally {
                closeScope();
            }
        } else if (s0 instanceof Ast.SwitchStmt s) {
            inner |= BREAK_OK;
            breakTargets.add(s);
            try {
                openScope(null);
                try {
                    simpleStmt(s.init);
                    if (s.tag instanceof Ast.TypeSwitchGuard g) {
                        typeSwitchStmt(inner | IN_TYPE_SWITCH, s, g);
                    } else {
                        switchStmt(inner, s);
                    }
                } finally {
                    closeScope();
                }
            } finally {
                breakTargets.remove(breakTargets.size() - 1);
            }
        } else if (s0 instanceof Ast.SelectStmt s) {
            inner |= BREAK_OK;
            breakTargets.add(s);
            try {
                selectStmt(inner, s);
            } finally {
                breakTargets.remove(breakTargets.size() - 1);
            }
        } else if (s0 instanceof Ast.ForStmt s) {
            markMayRunLong();
            inner |= BREAK_OK | CONTINUE_OK;
            breakTargets.add(s);
            continueTargets.add(s);
            try {
                if (s.init instanceof Ast.RangeClause rc) {
                    rangeStmt(inner, s, rc);
                    return;
                }
                openScope(null);
                try {
                    simpleStmt(s.init);
                    var cond = s.cond;
                    if (cond != null) {
                        var x = new Operand();
                        expr(x, cond);
                        if (x.mode != Mode.INVALID && !Predicates.isBoolean(x.type)) {
                            errorf(cond, "non-boolean condition in for statement");
                        }
                    }
                    simpleStmt(s.post);
                    stmt(inner, s.body);
                } finally {
                    closeScope();
                }
            } finally {
                breakTargets.remove(breakTargets.size() - 1);
                continueTargets.remove(continueTargets.size() - 1);
            }
        } else if (s0 instanceof Ast.RangeClause s) {
            errorf(s.x, "range clause not in for statement");
        } else {
            error(s0.pos, s0.pos + 1, "invalid statement");
        }
    }

    private int exprKind(Ast.Expr e) {
        while (e instanceof Ast.ParenExpr p) e = p.x;
        if (e instanceof Ast.CallExpr call) {
            var tv = info.types.get(call.fun);
            var fun = call.fun;
            while (fun instanceof Ast.ParenExpr p) fun = p.x;
            if (tv != null && tv.mode() == Mode.TYPEXPR) return 1;
            if (fun instanceof Ast.Name n && info.objOf(n) instanceof Obj.Builtin b) {
                return switch (b.which) {
                    case CLEAR, CLOSE, COPY, DELETE, PANIC, PRINT, PRINTLN, RECOVER -> 2;
                    default -> 0;
                };
            }
            if (tv != null && tv.mode() == Mode.BUILTIN) return 0;
            return 2;
        }
        if (e instanceof Ast.Operation op && op.op == Op.RECV && op.y == null) return 2;
        return 0;
    }

    private void suspendedCall(String keyword, Ast.Expr call) {
        if (!(call instanceof Ast.CallExpr)) {
            errorf(call, "expression in " + keyword + " must be function call");
            use(call);
            return;
        }
        var x = new Operand();
        rawExpr(x, call, null, false);
        if (x.mode == Mode.INVALID) return;
        var kind = exprKind(call);
        if (kind == 2) return;
        var msg = kind == 1 ? "requires function call, not conversion" : "discards result of";
        errorf(x, keyword + " " + msg + " " + operandString(x));
    }

    private void assignStmt(Ast.AssignStmt s) {
        if (s.incDec) {
            var lhs = s.lhs.get(0);
            var x = new Operand();
            expr(x, lhs);
            if (x.mode == Mode.INVALID) return;
            if (!Predicates.isNumeric(x.type)) {
                var opText = s.op == Op.ADD ? "++" : "--";
                errorf(lhs, INVALID_OP + expr(lhs) + opText + " (non-numeric type " + typeString(x.type) + ")");
                return;
            }
            assignVar(lhs, null, x, "assignment");
            return;
        }
        var op = s.op;
        if (op == null) {
            assignVars(s.lhs, s.rhs);
            return;
        }
        if (op == Op.DEF) {
            shortVarDecl(s.pos, s.lhs, s.rhs);
            return;
        }
        if (s.lhs.size() != 1 || s.rhs.size() != 1) {
            error(s.pos, s.pos + 2, "assignment operation " + op.text + "= requires single-valued expressions");
            return;
        }
        var x = new Operand();
        binary(x, null, s.lhs.get(0), s.rhs.get(0), op);
        assignVar(s.lhs.get(0), null, x, "assignment operation");
    }

    private static String measure(int n, String unit) {
        return n + " " + unit + (n == 1 ? "" : "s");
    }

    private void assignError(List<Ast.Expr> rhs, int l, int r) {
        var vars = measure(l, "variable");
        var vals = measure(r, "value");
        var rhs0 = rhs.get(0);
        if (rhs.size() == 1) {
            var e = rhs0;
            while (e instanceof Ast.ParenExpr p) e = p.x;
            if (e instanceof Ast.CallExpr call) {
                errorf(rhs0, "assignment mismatch: " + vars + " but " + expr(call.fun) + " returns " + vals);
                return;
            }
        }
        errorf(rhs0, "assignment mismatch: " + vars + " but " + vals);
    }

    private void returnError(Ast.Node at, List<Obj.Var> lhs, List<Operand> rhs) {
        var l = lhs.size();
        var r = rhs.size();
        var qualifier = "not enough";
        if (r > l) {
            var e = rhs.get(l).expr;
            if (e != null) at = e;
            qualifier = "too many";
        } else if (r > 0) {
            var e = rhs.get(r - 1).expr;
            if (e != null) at = e;
        }
        var have = new StringBuilder("(");
        for (var i = 0; i < rhs.size(); i++) {
            if (i > 0) have.append(", ");
            var t = rhs.get(i).type;
            if (Predicates.isUntyped(t)) {
                have.append(Predicates.isNumeric(t) ? "number" : ((Type.Basic) t).name.replace("untyped ", ""));
            } else {
                have.append(typeString(t));
            }
        }
        have.append(')');
        var want = new StringBuilder("(");
        for (var i = 0; i < lhs.size(); i++) {
            if (i > 0) want.append(", ");
            want.append(typeString(lhs.get(i).type()));
        }
        want.append(')');
        errorf(at, qualifier + " return values\n\thave " + have + "\n\twant " + want);
    }

    void initVars(List<Obj.Var> lhs, List<Ast.Expr> origRhs, Ast.@Nullable Stmt returnStmt) {
        var context = returnStmt != null ? "return statement" : "assignment";
        var l = lhs.size();
        var r = origRhs.size();
        var isCall = false;
        if (r == 1) {
            var e = origRhs.get(0);
            while (e instanceof Ast.ParenExpr p) e = p.x;
            isCall = e instanceof Ast.CallExpr;
        }
        if (l == r && !isCall) {
            for (var i = 0; i < l; i++) {
                var x = new Operand();
                exprWithHint(x, origRhs.get(i), lhs.get(i).type);
                initVar(lhs.get(i), x, context);
            }
            return;
        }
        if (r != 1) {
            var okRhs = true;
            var rhsOps = new ArrayList<Operand>();
            for (var e : origRhs) {
                var x = new Operand();
                var before = errors.size();
                rawExpr(x, e, null, false);
                if (errors.size() > before || x.mode == Mode.INVALID) okRhs = false;
                rhsOps.add(x);
            }
            if (okRhs) {
                if (returnStmt != null) {
                    returnError(returnStmt, lhs, rhsOps);
                } else {
                    assignError(origRhs, l, r);
                }
            }
            for (var v : lhs) {
                if (v.type == null) v.type = Universe.INVALID;
            }
            return;
        }
        var rhs = multiExpr(origRhs.get(0), l == 2 && returnStmt == null);
        r = rhs.size();
        if (l == r) {
            for (var i = 0; i < l; i++) initVar(lhs.get(i), rhs.get(i), context);
            return;
        }
        if (rhs.get(0).mode != Mode.INVALID) {
            if (returnStmt != null) {
                returnError(returnStmt, lhs, rhs);
            } else {
                assignError(origRhs, l, r);
            }
        }
        for (var v : lhs) {
            if (v.type == null) v.type = Universe.INVALID;
        }
    }

    void initVar(Obj.Var lhs, Operand x, String context) {
        if (x.mode == Mode.INVALID || x.type == Universe.INVALID || (lhs.type != null && lhs.type == Universe.INVALID)) {
            if (lhs.type == null) lhs.type = Universe.INVALID;
            x.mode = Mode.INVALID;
            return;
        }
        if (lhs.type == null) {
            var t = x.type;
            if (Predicates.isUntyped(t)) {
                if (t == Universe.UNTYPED_NIL) {
                    errorf(x, "use of untyped nil in " + context);
                    lhs.type = Universe.INVALID;
                    x.mode = Mode.INVALID;
                    return;
                }
                t = Universe.defaultType(t);
            }
            lhs.type = t;
        }
        assignment(x, lhs.type, context);
    }

    private void assignVars(List<Ast.Expr> lhs, List<Ast.Expr> origRhs) {
        var l = lhs.size();
        var r = origRhs.size();
        var isCall = false;
        if (r == 1) {
            var e = origRhs.get(0);
            while (e instanceof Ast.ParenExpr p) e = p.x;
            isCall = e instanceof Ast.CallExpr;
        }
        if (l == r && !isCall) {
            for (var i = 0; i < l; i++) assignVar(lhs.get(i), origRhs.get(i), null, "assignment");
            return;
        }
        if (r != 1) {
            var ok = true;
            for (var e : lhs) {
                if (lhsVar(e) == Universe.INVALID) ok = false;
            }
            for (var e : origRhs) {
                var x = new Operand();
                var before = errors.size();
                rawExpr(x, e, null, false);
                if (errors.size() > before || x.mode == Mode.INVALID) ok = false;
            }
            if (ok) assignError(origRhs, l, r);
            return;
        }
        var rhs = multiExpr(origRhs.get(0), l == 2);
        r = rhs.size();
        if (l == r) {
            for (var i = 0; i < l; i++) assignVar(lhs.get(i), null, rhs.get(i), "assignment");
            return;
        }
        if (rhs.get(0).mode != Mode.INVALID) assignError(origRhs, l, r);
        for (var e : lhs) lhsVar(e);
    }

    private void assignVar(Ast.Expr lhs, Ast.@Nullable Expr rhs, @Nullable Operand x, String context) {
        var t = lhsVar(lhs);
        if (t == Universe.INVALID) {
            if (x != null) {
                x.mode = Mode.INVALID;
            } else if (rhs != null) {
                use(rhs);
            }
            return;
        }
        if (x == null) {
            x = new Operand();
            if (rhs != null) exprWithHint(x, rhs, t);
        }
        if (t == null && context.equals("assignment")) context = "assignment to _ identifier";
        assignment(x, t, context);
    }

    private @Nullable Type lhsVar(Ast.Expr lhs) {
        var e = lhs;
        while (e instanceof Ast.ParenExpr p) e = p.x;
        if (e instanceof Ast.Name ident && ident.value.equals("_")) {
            info.defs.put(ident, Universe.NIL);
            return null;
        }
        Obj.Var v = null;
        var vUsed = false;
        if (e instanceof Ast.Name ident) {
            var obj = lookup(ident.value);
            if (obj instanceof Obj.Var w && w.pkg == pkg) {
                v = w;
                vUsed = w.used;
            }
        }
        var x = new Operand();
        expr(x, lhs);
        if (v != null) {
            v.used = vUsed;
            v.reassigned = true;
            var f = fn;
            if (f != null && v.owner != null && v.owner != f.node) v.assignedInClosure = true;
        }
        if (x.mode == Mode.INVALID) return Universe.INVALID;
        switch (x.mode) {
            case VARIABLE, MAPINDEX -> {
                return x.type;
            }
            default -> {
                var xe = x.expr;
                if (xe instanceof Ast.SelectorExpr sel) {
                    var tv = info.types.get(sel.x);
                    if (tv != null && tv.mode() == Mode.MAPINDEX) {
                        errorf(x, "cannot assign to struct field " + expr(xe) + " in map");
                        return Universe.INVALID;
                    }
                }
                errorf(x, "cannot assign to " + (xe == null ? "" : expr(xe)) + " (neither addressable nor a map index expression)");
                return Universe.INVALID;
            }
        }
    }

    private void shortVarDecl(int pos, List<Ast.Expr> lhs, List<Ast.Expr> rhs) {
        var seen = new HashMap<String, Boolean>();
        var lhsVars = new ArrayList<Obj.@Nullable Var>();
        var newVars = new ArrayList<Obj.Var>();
        var hasErr = false;
        for (var e : lhs) {
            if (!(e instanceof Ast.Name ident)) {
                use(e);
                errorf(e, "non-name " + expr(e) + " on left side of :=");
                hasErr = true;
                lhsVars.add(null);
                continue;
            }
            var name = ident.value;
            if (!name.equals("_")) {
                if (seen.containsKey(name)) {
                    errorf(e, name + " repeated on left side of :=");
                    hasErr = true;
                    lhsVars.add(null);
                    continue;
                }
                seen.put(name, true);
            }
            var alt = scope.lookupLocal(name);
            if (alt != null) {
                recordUse(ident, alt);
                if (alt instanceof Obj.Var av) {
                    lhsVars.add(av);
                    av.reassigned = true;
                } else {
                    errorf(e, "cannot assign to " + expr(e));
                    hasErr = true;
                    lhsVars.add(null);
                }
                continue;
            }
            var obj = newLocal(name, null, ident.pos);
            lhsVars.add(obj);
            if (!name.equals("_")) {
                newVars.add(obj);
            }
            recordDef(ident, obj);
        }
        var vars = new ArrayList<Obj.Var>();
        for (var i = 0; i < lhsVars.size(); i++) {
            var v = lhsVars.get(i);
            vars.add(v != null ? v : newLocal("_", null, lhs.get(i).pos));
        }
        initVars(vars, rhs, null);
        if (newVars.isEmpty() && !hasErr) {
            softError(pos, pos + 2, "no new variables on left side of :=");
            return;
        }
        for (var obj : newVars) scope.insert(obj);
    }

    private void declStmt(List<Ast.Decl> list) {
        var first = -1;
        Ast.ConstDecl last = null;
        for (var index = 0; index < list.size(); index++) {
            var decl = list.get(index);
            if (!(decl instanceof Ast.ConstDecl)) first = -1;
            if (decl instanceof Ast.ConstDecl s) {
                if (first < 0 || s.group == null || !(list.get(index - 1) instanceof Ast.ConstDecl prev) || prev.group != s.group) {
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
                var ltype = last != null ? last.type : null;
                var consts = new ArrayList<Obj.Const>();
                for (var i = 0; i < s.names.size(); i++) {
                    var name = s.names.get(i);
                    var c = new Obj.Const(name.value, null, name.pos, pkg, iotaVal);
                    consts.add(c);
                    constDecl(c, ltype, i < values.size() ? values.get(i) : null, inherited, iotaVal);
                }
                arity(s.pos, s.names, values, true, inherited);
                for (var i = 0; i < s.names.size(); i++) declare(scope, s.names.get(i), consts.get(i));
            } else if (decl instanceof Ast.VarDecl s) {
                var lhs0 = new ArrayList<Obj.Var>();
                for (var name : s.names) lhs0.add(newLocal(name.value, null, name.pos));
                var values = s.values;
                if (values.size() == 1 && s.names.size() > 1) {
                    var t = s.type;
                    if (t != null) {
                        var vt = varType(t);
                        for (var v : lhs0) v.type = vt;
                    }
                    initVars(lhs0, values, null);
                } else {
                    for (var i = 0; i < lhs0.size(); i++) {
                        varDecl(lhs0.get(i), s.type, i < values.size() ? values.get(i) : null, i == 0);
                    }
                    if (s.type == null || !values.isEmpty()) arity(s.pos, s.names, values, false, false);
                }
                for (var i = 0; i < s.names.size(); i++) declare(scope, s.names.get(i), lhs0.get(i));
            } else if (decl instanceof Ast.TypeDecl s) {
                var obj = new Obj.TypeName(s.name.value, null, s.name.pos, pkg);
                declare(scope, s.name, obj);
                typeDecl(obj, s);
            }
        }
    }

    private @Nullable Type lastVarType;
    private Ast.@Nullable Expr lastVarTypeExpr;

    void varDecl(Obj.Var obj, Ast.@Nullable Expr typ, Ast.@Nullable Expr init, boolean firstOfDecl) {
        if (typ != null) {
            if (firstOfDecl || lastVarTypeExpr != typ) {
                lastVarType = varType(typ);
                lastVarTypeExpr = typ;
            }
            obj.type = lastVarType;
        }
        if (init == null) {
            if (typ == null) obj.type = Universe.INVALID;
            return;
        }
        var x = new Operand();
        exprWithHint(x, init, obj.type);
        initVar(obj, x, "variable declaration");
    }

    void arity(int pos, List<Ast.Name> names, List<Ast.Expr> inits, boolean constDecl, boolean inherited) {
        var l = names.size();
        var r = inits.size();
        if (l < r) {
            var n = inits.get(l);
            if (inherited) {
                error(pos, pos + 1, "extra init expr at " + where(n.pos).replaceAll(": $", ""));
            } else {
                errorf(n, "extra init expr");
            }
        } else if (l > r && (constDecl || r != 1)) {
            var n = names.get(r);
            errorf(n, "missing init expr for " + n.value);
        }
    }

    int errPos = -1;

    @Override
    void error(int pos, int end, String msg) {
        if (errPos >= 0) {
            super.error(errPos, errPos + 1, msg);
            return;
        }
        super.error(pos, end, msg);
    }

    void constDecl(Obj.Const obj, Ast.@Nullable Expr typ, Ast.@Nullable Expr init, boolean inherited, Constant iotaVal) {
        var savedIota = iota;
        var savedErrPos = errPos;
        iota = iotaVal;
        errPos = -1;
        try {
            obj.value = Constant.UNKNOWN;
            if (typ != null) {
                var t = typExpr(typ);
                if (!Predicates.isConstType(t)) {
                    if (t.under() != Universe.INVALID) errorf(typ, "invalid constant type " + typeString(t));
                    obj.type = Universe.INVALID;
                    return;
                }
                obj.type = t;
            }
            var x = new Operand();
            if (init != null) {
                if (inherited) errPos = obj.pos;
                expr(x, init);
            }
            initConst(obj, x);
        } finally {
            iota = savedIota;
            errPos = savedErrPos;
        }
    }

    private void initConst(Obj.Const lhs, Operand x) {
        if (x.mode == Mode.INVALID || x.type == Universe.INVALID || lhs.type == Universe.INVALID) {
            if (lhs.type == null) lhs.type = Universe.INVALID;
            return;
        }
        if (x.mode != Mode.CONSTANT) {
            errorf(x, operandString(x) + " is not constant");
            if (lhs.type == null) lhs.type = Universe.INVALID;
            return;
        }
        if (lhs.type == null) lhs.type = x.type;
        assignment(x, lhs.type, "constant declaration");
        if (x.mode == Mode.INVALID) return;
        lhs.value = x.val;
    }

    void typeDecl(Obj.TypeName obj, Ast.TypeDecl tdecl) {
        if (tdecl.alias) {
            if (!tdecl.typeParams.isEmpty()) {
                errorf(tdecl, "generic type alias requires GODEBUG=gotypesalias=1 or unset");
            }
            obj.alias = true;
            obj.type = Universe.INVALID;
            var t = typExpr(tdecl.type);
            obj.type = t;
            return;
        }
        var named = new Named(obj, null);
        obj.type = named;
        collectMethods(obj, named);
        if (!tdecl.typeParams.isEmpty()) {
            openScope(null);
            try {
                named.typeParams = collectTypeParams(tdecl.typeParams);
                defineType(named, tdecl);
            } finally {
                closeScope();
            }
        } else {
            defineType(named, tdecl);
        }
    }

    private void defineType(Named named, Ast.TypeDecl tdecl) {
        var rhs = definedType(tdecl.type, named);
        if (named.underlying == null) named.underlying = Universe.INVALID;
        if (rhs instanceof TypeParam) {
            errorf(tdecl.type, "cannot use a type parameter as RHS in type declaration");
            named.underlying = Universe.INVALID;
        }
        later.add(() -> validType(named, tdecl));
    }

    void collectMethods(Obj.TypeName obj, Named named) {
    }

    private void validType(Named t, Ast.TypeDecl decl) {
        var path = new ArrayList<Named>();
        if (!validType0(t, path, 0)) {
            if (path.size() <= 1) {
                errorf(decl.name, "invalid recursive type: " + t.obj.name + " refers to itself");
            } else {
                var msg = new StringBuilder("invalid recursive type " + path.get(0).obj.name);
                for (var i = 0; i < path.size(); i++) {
                    var a = path.get(i);
                    var b = path.get((i + 1) % path.size());
                    msg.append("\n\t").append(where(a.obj.pos)).append(a.obj.name).append(" refers to ").append(b.obj.name);
                }
                errorf(decl.name, msg.toString());
            }
            t.underlying = Universe.INVALID;
        }
    }

    private boolean validType0(Type t, List<Named> path, int depth) {
        if (depth > 100) return true;
        if (t instanceof Named n) {
            if (n.obj.pkg != pkg) return true;
            for (var i = 0; i < path.size(); i++) {
                if (Predicates.identical(path.get(i), n)) {
                    var cycle = new ArrayList<>(path.subList(i, path.size()));
                    path.clear();
                    path.addAll(cycle);
                    return false;
                }
            }
            path.add(n);
            var u = n.underlying;
            var ok = u == null || validType0(n.under(), path, depth + 1);
            if (ok) path.remove(path.size() - 1);
            return ok;
        }
        if (t instanceof Type.Array a) return validType0(a.elem, path, depth + 1);
        if (t instanceof Type.Struct s) {
            for (var f : s.fields) {
                if (!validType0(f.type(), path, depth + 1)) return false;
            }
        }
        return true;
    }

    private void returnStmt(Ast.ReturnStmt s) {
        var f = fn;
        if (f == null) return;
        var res = f.sig.results;
        var results = s.results;
        if (results.isEmpty() && res.size() > 0 && !res.vars.get(0).name.isEmpty()) {
            for (var obj : res.vars) {
                var alt = lookup(obj.name);
                if (alt != null && alt != obj) {
                    error(s.pos, s.pos + 6, "result parameter " + obj.name + " not in scope at return\n\t" + where(alt.pos) + "inner declaration of " + obj.name);
                }
            }
        } else if (!results.isEmpty() || res.size() > 0) {
            var vars = new ArrayList<>(res.vars);
            var copies = new ArrayList<Obj.Var>();
            for (var v : vars) {
                var c = new Obj.Var(v.name.isEmpty() ? "" : v.name, v.type, v.pos, pkg);
                copies.add(c);
            }
            initVars(copies, results, s);
        }
    }

    private void branchStmt(int ctxt, Ast.BranchStmt s) {
        if (s.tok == Tok.GOTO) markMayRunLong();
        if (s.label != null) {
            hasLabel = true;
            return;
        }
        switch (s.tok) {
            case BREAK -> {
                if ((ctxt & BREAK_OK) == 0) {
                    error(s.pos, s.pos + 5, "break is not in a loop, switch, or select");
                } else if (!breakTargets.isEmpty()) {
                    info.branchTargets.put(s, breakTargets.get(breakTargets.size() - 1));
                }
            }
            case CONTINUE -> {
                if ((ctxt & CONTINUE_OK) == 0) {
                    error(s.pos, s.pos + 8, "continue is not in a loop");
                } else if (!continueTargets.isEmpty()) {
                    info.branchTargets.put(s, continueTargets.get(continueTargets.size() - 1));
                }
            }
            case FALLTHROUGH -> {
                if ((ctxt & FALLTHROUGH_OK) == 0) {
                    String msg;
                    if ((ctxt & FINAL_SWITCH_CASE) != 0) {
                        msg = "cannot fallthrough final case in switch";
                    } else if ((ctxt & IN_TYPE_SWITCH) != 0) {
                        msg = "cannot fallthrough in type switch";
                    } else {
                        msg = "fallthrough statement out of place";
                    }
                    error(s.pos, s.pos + 11, msg);
                }
            }
            default -> error(s.pos, s.pos + 1, "invalid branch statement");
        }
    }

    private void labels(Ast.BlockStmt body) {
        var all = new HashMap<String, Obj.Label>();
        var labelStmts = new HashMap<String, Ast.LabeledStmt>();
        labelBlocks.clear();
        for (var st : body.list) collectLabels(st, all, labelStmts, 0, body.pos);
        checkBranches(body.list, new ArrayList<>(), all, labelStmts, new ArrayList<>());
        var unused = new ArrayList<Obj.Label>();
        for (var l : all.values()) {
            if (!l.used) unused.add(l);
        }
        unused.sort(Comparator.comparingInt(l -> l.pos));
        for (var l : unused) softError(l.pos, l.pos + l.name.length(), "label " + l.name + " defined and not used");
    }

    private final java.util.IdentityHashMap<Ast.LabeledStmt, Integer> labelBlocks = new java.util.IdentityHashMap<>();

    private void collectLabels(Ast.Stmt s, Map<String, Obj.Label> all, Map<String, Ast.LabeledStmt> stmts, int d, int block) {
        if (d > 300) return;
        if (s instanceof Ast.LabeledStmt ls) {
            var name = ls.label.value;
            if (!name.equals("_")) {
                var alt = all.get(name);
                if (alt != null) {
                    error(ls.label.pos, ls.label.pos + name.length(), "label " + name + " already declared\n\t" + where(alt.pos) + "other declaration of " + name);
                } else {
                    var l = new Obj.Label(name, ls.label.pos);
                    all.put(name, l);
                    stmts.put(name, ls);
                    labelBlocks.put(ls, block);
                    info.defs.put(ls.label, l);
                }
            }
            collectLabels(ls.stmt, all, stmts, d + 1, block);
        } else if (s instanceof Ast.BlockStmt b) {
            for (var x : b.list) collectLabels(x, all, stmts, d + 1, b.pos);
        } else if (s instanceof Ast.IfStmt i) {
            collectLabels(i.then, all, stmts, d + 1, block);
            var e = i.elseStmt;
            if (e != null) collectLabels(e, all, stmts, d + 1, block);
        } else if (s instanceof Ast.ForStmt f) {
            collectLabels(f.body, all, stmts, d + 1, block);
        } else if (s instanceof Ast.SwitchStmt sw) {
            for (var c : sw.body) {
                for (var x : c.body) collectLabels(x, all, stmts, d + 1, c.pos);
            }
        } else if (s instanceof Ast.SelectStmt sel) {
            for (var c : sel.body) {
                for (var x : c.body) collectLabels(x, all, stmts, d + 1, c.pos);
            }
        }
    }

    private void checkBranches(List<Ast.Stmt> list, List<Ast.LabeledStmt> enclosing, Map<String, Obj.Label> all,
                               Map<String, Ast.LabeledStmt> stmts, List<List<Ast.Stmt>> blocks) {
        blocks.add(list);
        try {
            for (var s : list) checkBranch(s, enclosing, all, stmts, blocks, list, 0);
        } finally {
            blocks.remove(blocks.size() - 1);
        }
    }

    private void checkBranch(Ast.Stmt s, List<Ast.LabeledStmt> enclosing, Map<String, Obj.Label> all,
                             Map<String, Ast.LabeledStmt> stmts, List<List<Ast.Stmt>> blocks, List<Ast.Stmt> current, int d) {
        if (d > 300) return;
        if (s instanceof Ast.LabeledStmt ls) {
            enclosing.add(ls);
            try {
                checkBranch(ls.stmt, enclosing, all, stmts, blocks, current, d + 1);
            } finally {
                enclosing.remove(enclosing.size() - 1);
            }
        } else if (s instanceof Ast.BranchStmt b && b.label != null) {
            var name = b.label.value;
            var lbl = all.get(name);
            if (lbl == null) {
                error(b.label.pos, b.label.pos + name.length(), "label " + name + " not defined");
                return;
            }
            lbl.used = true;
            info.uses.put(b.label, lbl);
            var target = stmts.get(name);
            switch (b.tok) {
                case BREAK -> {
                    var valid = target != null && enclosing.contains(target)
                        && (target.stmt instanceof Ast.ForStmt || target.stmt instanceof Ast.SwitchStmt || target.stmt instanceof Ast.SelectStmt);
                    if (!valid) {
                        error(b.label.pos, b.label.pos + name.length(), "invalid break label " + name);
                        return;
                    }
                    if (target == null) return;
                    info.branchTargets.put(b, target.stmt);
                    info.labels.put(target.stmt, name);
                }
                case CONTINUE -> {
                    var valid = target != null && enclosing.contains(target) && target.stmt instanceof Ast.ForStmt;
                    if (!valid) {
                        error(b.label.pos, b.label.pos + name.length(), "invalid continue label " + name);
                        return;
                    }
                    if (target == null) return;
                    info.branchTargets.put(b, target.stmt);
                    info.labels.put(target.stmt, name);
                }
                case GOTO -> {
                    var reachable = false;
                    for (var blk : blocks) {
                        if (target != null && blk.contains(target)) reachable = true;
                    }
                    if (!reachable) {
                        var start = target == null ? null : labelBlocks.get(target);
                        error(b.label.pos, b.label.pos + name.length(), "goto " + name + " jumps into block"
                            + (start == null ? "" : " starting at " + where(start).replaceAll(": $", "")));
                        return;
                    }
                    if (target != null && current.contains(target)) {
                        var from = indexOfContaining(current, b);
                        var to = current.indexOf(target);
                        if (from >= 0 && to > from) {
                            for (var i = from + 1; i < to; i++) {
                                var st = current.get(i);
                                if (declaresVar(st)) {
                                    error(b.label.pos, b.label.pos + name.length(), "goto " + name + " jumps over variable declaration at line " + lines.line(st.pos));
                                    break;
                                }
                            }
                        }
                    }
                }
                default -> {
                }
            }
        } else if (s instanceof Ast.BlockStmt blk) {
            checkBranches(blk.list, enclosing, all, stmts, blocks);
        } else if (s instanceof Ast.IfStmt i) {
            checkBranches(i.then.list, enclosing, all, stmts, blocks);
            var e = i.elseStmt;
            if (e != null) checkBranch(e, enclosing, all, stmts, blocks, current, d + 1);
        } else if (s instanceof Ast.ForStmt f) {
            checkBranches(f.body.list, enclosing, all, stmts, blocks);
        } else if (s instanceof Ast.SwitchStmt sw) {
            for (var c : sw.body) checkBranches(c.body, enclosing, all, stmts, blocks);
        } else if (s instanceof Ast.SelectStmt sel) {
            for (var c : sel.body) checkBranches(c.body, enclosing, all, stmts, blocks);
        }
    }

    private static int indexOfContaining(List<Ast.Stmt> list, Ast.Stmt s) {
        for (var i = 0; i < list.size(); i++) {
            if (contains(list.get(i), s, 0)) return i;
        }
        return -1;
    }

    private static boolean contains(Ast.Stmt outer, Ast.Stmt s, int d) {
        if (outer == s) return true;
        if (d > 300) return false;
        if (outer instanceof Ast.LabeledStmt ls) return contains(ls.stmt, s, d + 1);
        if (outer instanceof Ast.BlockStmt b) {
            for (var x : b.list) {
                if (contains(x, s, d + 1)) return true;
            }
        }
        if (outer instanceof Ast.IfStmt i) {
            if (contains(i.then, s, d + 1)) return true;
            var e = i.elseStmt;
            return e != null && contains(e, s, d + 1);
        }
        if (outer instanceof Ast.ForStmt f) return contains(f.body, s, d + 1);
        if (outer instanceof Ast.SwitchStmt sw) {
            for (var c : sw.body) {
                for (var x : c.body) {
                    if (contains(x, s, d + 1)) return true;
                }
            }
        }
        if (outer instanceof Ast.SelectStmt sel) {
            for (var c : sel.body) {
                for (var x : c.body) {
                    if (contains(x, s, d + 1)) return true;
                }
            }
        }
        return false;
    }

    private static boolean declaresVar(Ast.Stmt s) {
        if (s instanceof Ast.LabeledStmt ls) return declaresVar(ls.stmt);
        if (s instanceof Ast.AssignStmt a) return a.op == Op.DEF;
        if (s instanceof Ast.DeclStmt d) {
            for (var decl : d.decls) {
                if (decl instanceof Ast.VarDecl) return true;
            }
        }
        return false;
    }

    boolean isTerminating(Ast.Stmt s, String label) {
        return isTerminating(s, label, 0);
    }

    private boolean isTerminating(Ast.Stmt s, String label, int d) {
        if (d > 300) return true;
        if (s instanceof Ast.LabeledStmt ls) return isTerminating(ls.stmt, ls.label.value, d + 1);
        if (s instanceof Ast.ExprStmt es) {
            var e = es.x;
            while (e instanceof Ast.ParenExpr p) e = p.x;
            return e instanceof Ast.CallExpr call && isPanic.containsKey(call);
        }
        if (s instanceof Ast.ReturnStmt) return true;
        if (s instanceof Ast.BranchStmt b) return b.tok == Tok.GOTO || b.tok == Tok.FALLTHROUGH;
        if (s instanceof Ast.BlockStmt b) return isTerminatingList(b.list, "", d + 1);
        if (s instanceof Ast.IfStmt i) {
            var e = i.elseStmt;
            return e != null && isTerminating(i.then, "", d + 1) && isTerminating(e, "", d + 1);
        }
        if (s instanceof Ast.SwitchStmt sw) {
            var hasDefault = false;
            for (var cc : sw.body) {
                if (cc.cases == null) hasDefault = true;
                if (!isTerminatingList(cc.body, "", d + 1) || hasBreakList(cc.body, label, true, d + 1)) return false;
            }
            return hasDefault;
        }
        if (s instanceof Ast.SelectStmt sel) {
            for (var cc : sel.body) {
                if (!isTerminatingList(cc.body, "", d + 1) || hasBreakList(cc.body, label, true, d + 1)) return false;
            }
            return true;
        }
        if (s instanceof Ast.ForStmt f) {
            if (f.init instanceof Ast.RangeClause) return false;
            return f.cond == null && !hasBreak(f.body, label, true, d + 1);
        }
        return false;
    }

    private boolean isTerminatingList(List<Ast.Stmt> list, String label, int d) {
        for (var i = list.size() - 1; i >= 0; i--) {
            if (!(list.get(i) instanceof Ast.EmptyStmt)) return isTerminating(list.get(i), label, d);
        }
        return false;
    }

    private static boolean hasBreakList(List<Ast.Stmt> list, String label, boolean implicit, int d) {
        for (var s : list) {
            if (hasBreak(s, label, implicit, d)) return true;
        }
        return false;
    }

    private static boolean hasBreak(Ast.Stmt s, String label, boolean implicit, int d) {
        if (d > 300) return false;
        if (s instanceof Ast.LabeledStmt ls) return hasBreak(ls.stmt, label, implicit, d + 1);
        if (s instanceof Ast.BranchStmt b && b.tok == Tok.BREAK) {
            if (b.label == null) return implicit;
            return b.label.value.equals(label);
        }
        if (s instanceof Ast.BlockStmt b) return hasBreakList(b.list, label, implicit, d + 1);
        if (s instanceof Ast.IfStmt i) {
            var e = i.elseStmt;
            return hasBreak(i.then, label, implicit, d + 1) || (e != null && hasBreak(e, label, implicit, d + 1));
        }
        if (s instanceof Ast.SwitchStmt sw && !label.isEmpty()) {
            for (var c : sw.body) {
                if (hasBreakList(c.body, label, false, d + 1)) return true;
            }
        }
        if (s instanceof Ast.SelectStmt sel && !label.isEmpty()) {
            for (var c : sel.body) {
                if (hasBreakList(c.body, label, false, d + 1)) return true;
            }
        }
        if (s instanceof Ast.ForStmt f && !label.isEmpty()) return hasBreak(f.body, label, false, d + 1);
        return false;
    }

    private void multipleDefaults(List<Ast.CaseClause> list) {
        Ast.CaseClause first = null;
        for (var c : list) {
            if (c.cases == null) {
                if (first != null) {
                    error(c.pos, c.pos + 7, "multiple defaults (first at " + where(first.pos).replaceAll(": $", "") + ")");
                } else {
                    first = c;
                }
            }
        }
    }

    private static List<Ast.Expr> unpack(Ast.@Nullable Expr e) {
        if (e == null) return List.of();
        if (e instanceof Ast.ListExpr l) return l.list;
        return List.of(e);
    }

    private void switchStmt(int inner, Ast.SwitchStmt s) {
        var x = new Operand();
        var tag = s.tag;
        if (tag != null) {
            expr(x, tag);
            assignment(x, null, "switch expression");
            if (x.mode != Mode.INVALID && !Predicates.comparable(x.type) && !Predicates.hasNil(x.type)) {
                errorf(x, "cannot switch on " + operandString(x) + " (" + typeString(x.type) + " is not comparable)");
                x.mode = Mode.INVALID;
            }
        } else {
            x.mode = Mode.CONSTANT;
            x.type = Universe.BOOL;
            x.val = Constant.TRUE;
            var at = s.body.isEmpty() ? s.rbrace : s.body.get(0).pos;
            x.expr = new Ast.Name(at, "true");
        }
        multipleDefaults(s.body);
        var seen = new HashMap<String, List<Type>>();
        var seenAt = new HashMap<String, List<Integer>>();
        for (var i = 0; i < s.body.size(); i++) {
            var clause = s.body.get(i);
            var in = inner;
            if (i + 1 < s.body.size()) {
                in |= FALLTHROUGH_OK;
            } else {
                in |= FINAL_SWITCH_CASE;
            }
            caseValues(x, unpack(clause.cases), seen, seenAt);
            openScope(null);
            try {
                stmtList(in, clause.body);
            } finally {
                closeScope();
            }
        }
    }

    private void caseValues(Operand x, List<Ast.Expr> values, Map<String, List<Type>> seen, Map<String, List<Integer>> seenAt) {
        for (var e : values) {
            var v = new Operand();
            expr(v, e);
            if (x.mode == Mode.INVALID || v.mode == Mode.INVALID) continue;
            convertUntyped(v, x.type);
            if (v.mode == Mode.INVALID) continue;
            var res = v.copy();
            comparison(res, x, Op.EQL, true);
            if (res.mode == Mode.INVALID) continue;
            if (v.mode != Mode.CONSTANT) continue;
            var key = v.val.kind + ":" + v.val;
            var prev = seen.computeIfAbsent(key, k -> new ArrayList<>());
            var prevPos = seenAt.computeIfAbsent(key, k -> new ArrayList<>());
            var dup = -1;
            for (var i = 0; i < prev.size(); i++) {
                if (Predicates.identical(prev.get(i), v.type)) dup = i;
            }
            if (dup >= 0) {
                errorf(v, "duplicate case " + operandString(v) + " in expression switch\n\t" + where(prevPos.get(dup)) + "previous case");
                continue;
            }
            prev.add(v.type);
            prevPos.add(Ast.startPos(e));
        }
    }

    private void typeSwitchStmt(int inner, Ast.SwitchStmt s, Ast.TypeSwitchGuard guard) {
        var lhs = guard.lhs;
        if (lhs != null && lhs.value.equals("_")) {
            softError(lhs.pos, lhs.pos + 1, "no new variable on left side of :=");
            lhs = null;
        }
        Operand sx = null;
        var x = new Operand();
        expr(x, guard.x);
        if (x.mode != Mode.INVALID) {
            if (x.type instanceof TypeParam) {
                errorf(x, "cannot use type switch on type parameter value " + operandString(x));
            } else if (Predicates.isInterface(x.type)) {
                sx = x;
            } else {
                errorf(x, operandString(x) + " is not an interface");
            }
        }
        info.types.put(guard, new Info.TV(Mode.VALUE, x.type, null));
        multipleDefaults(s.body);
        var lhsVars = new ArrayList<Obj.Var>();
        var seen = new ArrayList<@Nullable Type>();
        var seenAt = new ArrayList<Ast.Expr>();
        for (var clause : s.body) {
            var cases = unpack(clause.cases);
            var t = caseTypes(sx, cases, seen, seenAt);
            openScope(null);
            try {
                if (lhs != null) {
                    Type vt;
                    if (cases.size() != 1 || t == null) {
                        vt = sx != null ? sx.type : Universe.INVALID;
                    } else {
                        vt = t;
                    }
                    var obj = new Obj.Var(lhs.value, vt, lhs.pos, pkg);
                    var f = fn;
                    obj.owner = f == null ? null : f.node;
                    scope.insert(obj);
                    info.caseVars.put(clause, obj);
                    lhsVars.add(obj);
                }
                stmtList(inner, clause.body);
            } finally {
                closeScope();
            }
        }
        if (lhs != null) {
            var used = false;
            for (var v : lhsVars) {
                if (v.used) used = true;
                v.used = true;
            }
            if (!used) softError(lhs.pos, lhs.pos + lhs.value.length(), "declared and not used: " + lhs.value);
            var captured = false;
            var addressed = false;
            for (var v : lhsVars) {
                captured |= v.captured;
                addressed |= v.addressed;
            }
            for (var v : lhsVars) {
                v.captured |= captured;
                v.addressed |= addressed;
            }
        }
    }

    private @Nullable Type caseTypes(@Nullable Operand x, List<Ast.Expr> types, List<@Nullable Type> seen, List<Ast.Expr> seenAt) {
        Type t = null;
        outer:
        for (var e : types) {
            var inner = e;
            while (inner instanceof Ast.ParenExpr p) inner = p.x;
            if (inner instanceof Ast.Name n && n.value.equals("nil") && lookup("nil") == Universe.NIL) {
                t = null;
                var dummy = new Operand();
                expr(dummy, e);
            } else {
                t = varType(e);
                if (t == Universe.INVALID) continue;
            }
            for (var i = 0; i < seen.size(); i++) {
                var other = seen.get(i);
                if ((t == null && other == null) || (t != null && other != null && Predicates.identical(t, other))) {
                    var ts = t == null ? "nil" : typeString(t);
                    errorf(e, "duplicate case " + ts + " in type switch\n\t" + where(Ast.startPos(seenAt.get(i))) + "previous case");
                    continue outer;
                }
            }
            seen.add(t);
            seenAt.add(e);
            if (x != null && t != null) typeAssertion(e, x, t, true);
        }
        return t;
    }

    private void selectStmt(int inner, Ast.SelectStmt s) {
        Ast.CommClause first = null;
        for (var c : s.body) {
            if (c.comm == null) {
                if (first != null) {
                    error(c.pos, c.pos + 7, "multiple defaults in select (first at " + where(first.pos).replaceAll(": $", "") + ")");
                } else {
                    first = c;
                }
            }
        }
        for (var clause : s.body) {
            var valid = false;
            Ast.Expr rhs = null;
            var comm = clause.comm;
            if (comm == null || comm instanceof Ast.SendStmt) {
                valid = true;
            } else if (comm instanceof Ast.AssignStmt a && a.rhs.size() == 1) {
                rhs = a.rhs.get(0);
            } else if (comm instanceof Ast.ExprStmt es) {
                rhs = es.x;
            }
            if (rhs != null) {
                var r = rhs;
                while (r instanceof Ast.ParenExpr p) r = p.x;
                if (r instanceof Ast.Operation op && op.y == null && op.op == Op.RECV) valid = true;
            }
            if (!valid && comm != null) {
                error(comm.pos, comm.pos + 1, "select case must be receive, send or assign recv");
                continue;
            }
            openScope(null);
            try {
                if (comm != null) stmt(inner, comm);
                stmtList(inner, clause.body);
            } finally {
                closeScope();
            }
        }
    }

    private void rangeStmt(int inner, Ast.ForStmt s, Ast.RangeClause rc) {
        Ast.Expr sKey = rc.lhs.isEmpty() ? null : rc.lhs.get(0);
        Ast.Expr sValue = rc.lhs.size() > 1 ? rc.lhs.get(1) : null;
        Ast.Expr sExtra = rc.lhs.size() > 2 ? rc.lhs.get(2) : null;
        var isDef = rc.def;
        var x = new Operand();
        expr(x, rc.x);
        Type key = null;
        Type val = null;
        if (x.mode != Mode.INVALID) {
            var ct = Predicates.coreType(x.type);
            if (ct instanceof Type.Pointer p && p.elem.under() instanceof Type.Array a) ct = a;
            var ok = true;
            String cause = null;
            if (ct == null) {
                ok = false;
                cause = "no core type";
            } else if (ct instanceof Type.Basic b && b.is(Type.IS_STRING)) {
                key = Universe.INT;
                val = Universe.RUNE;
            } else if (ct instanceof Type.Basic b && b.is(Type.IS_INTEGER)) {
                key = x.type;
            } else if (ct instanceof Type.Array a) {
                key = Universe.INT;
                val = a.elem;
            } else if (ct instanceof Type.Slice sl) {
                key = Universe.INT;
                val = sl.elem;
            } else if (ct instanceof Type.MapT m) {
                key = m.key;
                val = m.elem;
            } else if (ct instanceof Type.Chan c) {
                if (c.dir == Type.SEND_ONLY) {
                    ok = false;
                    cause = "receive from send-only channel";
                } else {
                    key = c.elem;
                }
            } else if (ct instanceof Type.Signature) {
                ok = false;
                cause = "requires go1.23 or later";
            } else {
                ok = false;
            }
            if (!ok) {
                if (cause != null) {
                    softError(Ast.startPos(rc.x), Ast.endPos(rc.x, src), "cannot range over " + operandString(x) + ": " + cause);
                } else {
                    softError(Ast.startPos(rc.x), Ast.endPos(rc.x, src), "cannot range over " + operandString(x));
                }
                key = Universe.INVALID;
                val = Universe.INVALID;
            } else if (sValue != null && val == null) {
                errorf(sValue, "range over " + operandString(x) + " permits only one iteration variable");
            } else if (sExtra != null) {
                errorf(sExtra, "range clause permits at most two iteration variables");
            }
        }
        var rangeOverInt = x.mode != Mode.INVALID && Predicates.isInteger(x.type);
        openScope(null);
        try {
            Ast.Expr[] lhs = { sKey, sValue };
            Type[] rhs = { key, val };
            if (isDef) {
                var vars = new ArrayList<Obj.Var>();
                for (var i = 0; i < 2; i++) {
                    var l = lhs[i];
                    if (l == null) continue;
                    Obj.Var obj;
                    if (l instanceof Ast.Name ident) {
                        obj = newLocal(ident.value, null, ident.pos);
                        recordDef(ident, obj);
                        if (!ident.value.equals("_")) vars.add(obj);
                    } else {
                        errorf(l, "cannot declare " + expr(l));
                        obj = newLocal("_", null, l.pos);
                    }
                    var typ = rhs[i];
                    if (typ == null || typ == Universe.INVALID) {
                        obj.type = Universe.INVALID;
                        obj.used = true;
                        continue;
                    }
                    if (rangeOverInt) {
                        initVar(obj, x, "range clause");
                    } else {
                        var y = new Operand();
                        y.mode = Mode.VALUE;
                        y.expr = l;
                        y.type = typ;
                        initVar(obj, y, "assignment");
                    }
                }
                if (!vars.isEmpty()) {
                    for (var obj : vars) scope.insert(obj);
                } else {
                    error(s.pos, s.pos + 3, "no new variables on left side of :=");
                }
            } else if (sKey != null) {
                for (var i = 0; i < 2; i++) {
                    var l = lhs[i];
                    if (l == null) continue;
                    var typ = rhs[i];
                    if (typ == null || typ == Universe.INVALID) continue;
                    if (rangeOverInt) {
                        assignVar(l, null, x, "range clause");
                        if (x.mode != Mode.INVALID && !Predicates.isInteger(x.type)) {
                            errorf(l, "cannot use iteration variable of type " + typeString(x.type));
                        }
                    } else {
                        var y = new Operand();
                        y.mode = Mode.VALUE;
                        y.expr = l;
                        y.type = typ;
                        assignVar(l, null, y, "assignment");
                    }
                }
            } else if (rangeOverInt) {
                assignment(x, null, "range clause");
            }
            stmt(inner, s.body);
        } finally {
            closeScope();
        }
    }
}
