// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.golang.Info.Mode;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

abstract class CheckBase {
    record Err(int pos, int end, String msg, boolean soft, String file) {
    }

    static final class Operand {
        Mode mode = Mode.INVALID;
        Ast.@Nullable Expr expr;
        Type type = Universe.INVALID;
        Constant val = Constant.UNKNOWN;
        Obj.@Nullable BuiltinId id;

        void invalidate() {
            mode = Mode.INVALID;
        }

        boolean invalid() {
            return mode == Mode.INVALID;
        }

        void set(Operand o) {
            mode = o.mode;
            expr = o.expr;
            type = o.type;
            val = o.val;
            id = o.id;
        }

        Operand copy() {
            var o = new Operand();
            o.set(this);
            return o;
        }

        boolean isNil() {
            return mode == Mode.NILVALUE || (mode == Mode.VALUE && type == Universe.UNTYPED_NIL);
        }

        boolean assignableMode() {
            return mode != Mode.INVALID && mode != Mode.NOVALUE && mode != Mode.BUILTIN && mode != Mode.TYPEXPR;
        }
    }

    static final class FuncCtx {
        final Object node;
        final Type.Signature sig;
        final @Nullable FuncCtx outer;
        final Map<String, Obj.Label> labels = new java.util.HashMap<>();
        final List<Obj.Var> results = new ArrayList<>();
        boolean namedResults;

        FuncCtx(Object node, Type.Signature sig, @Nullable FuncCtx outer) {
            this.node = node;
            this.sig = sig;
            this.outer = outer;
        }
    }

    static final class Untyped {
        Mode mode;
        Type type;
        Constant val;
        final boolean lhs;

        Untyped(Mode mode, Type type, Constant val, boolean lhs) {
            this.mode = mode;
            this.type = type;
            this.val = val;
            this.lhs = lhs;
        }
    }

    final Info info;
    final Obj.Pkg pkg;
    final String src;
    final LineMap lines;
    final List<Err> errors;
    final String fileName;
    Obj.Scope scope;
    @Nullable FuncCtx fn;

    void markMayRunLong() {
        var f = fn;
        if (f != null) info.mayRunLong.put(f.node, true);
    }
    @Nullable Constant iota;
    final IdentityHashMap<Ast.Expr, Untyped> untyped = new IdentityHashMap<>();
    final boolean library;
    int depth;

    CheckBase(Info info, Obj.Pkg pkg, String src, List<Err> errors, String fileName, boolean library) {
        this.info = info;
        this.pkg = pkg;
        this.src = src;
        this.lines = new LineMap(src);
        this.errors = errors;
        this.fileName = fileName;
        this.scope = pkg.scope;
        this.library = library;
    }

    void error(int pos, int end, String msg) {
        errors.add(new Err(pos, Math.max(end, pos + 1), msg, false, fileName));
    }

    void softError(int pos, int end, String msg) {
        errors.add(new Err(pos, Math.max(end, pos + 1), msg, true, fileName));
    }

    void errorf(Ast.Node at, String msg) {
        error(Ast.startPos(at), Ast.endPos(at, src), msg);
    }

    void errorf(Operand x, String msg) {
        var e = x.expr;
        if (e != null) {
            errorf(e, msg);
        } else {
            error(0, 1, msg);
        }
    }

    boolean hasErrors() {
        for (var e : errors) {
            if (e.file.equals(fileName)) return true;
        }
        return false;
    }

    String typeString(Type t) {
        return TypeString.of(t, pkg);
    }

    String expr(Ast.Node e) {
        return Printer.expr(e);
    }

    String operandString(Operand x) {
        if (x.mode == Mode.NILVALUE || (x.type == Universe.UNTYPED_NIL && x.mode == Mode.VALUE)) {
            if (x.type == Universe.UNTYPED_NIL || x.type == Universe.INVALID) return "nil";
            return "nil (of type " + typeString(x.type) + ")";
        }
        var buf = new StringBuilder();
        String exprText = "";
        var e = x.expr;
        if (e != null) {
            exprText = expr(e);
        } else if (x.mode == Mode.TYPEXPR) {
            exprText = typeString(x.type);
        } else if (x.mode == Mode.CONSTANT) {
            exprText = x.val.toString();
        }
        if (!exprText.isEmpty()) buf.append(exprText).append(" (");
        var hasType = false;
        switch (x.mode) {
            case INVALID, NOVALUE, BUILTIN, TYPEXPR -> {
            }
            default -> {
                if (Predicates.isUntyped(x.type)) {
                    buf.append(((Type.Basic) x.type).name).append(' ');
                } else {
                    hasType = true;
                }
            }
        }
        buf.append(switch (x.mode) {
            case INVALID -> "invalid operand";
            case NOVALUE -> "no value";
            case BUILTIN -> "built-in";
            case TYPEXPR -> "type";
            case CONSTANT -> "constant";
            case VARIABLE -> "variable";
            case MAPINDEX -> "map index expression";
            case VALUE -> "value";
            case NILVALUE -> "nil";
            case COMMAOK -> "comma, ok expression";
        });
        if (x.mode == Mode.CONSTANT) {
            var s = x.val.toString();
            if (!s.equals(exprText)) buf.append(' ').append(s);
        }
        if (hasType) {
            if (x.type != Universe.INVALID) {
                buf.append(isGeneric(x.type) ? " of generic type " : " of type ").append(typeString(x.type));
                if (x.type instanceof Type.TypeParam tp) {
                    buf.append(" constrained by ").append(typeString(tp.constraint));
                }
            } else {
                buf.append(" with invalid type");
            }
        }
        if (!exprText.isEmpty()) buf.append(')');
        return buf.toString();
    }

    static boolean isGeneric(Type t) {
        return (t instanceof Type.Named n && !n.typeParams.isEmpty() && n.typeArgs.isEmpty())
            || (t instanceof Type.Signature s && !s.typeParams.isEmpty());
    }

    void record(Operand x) {
        var e = x.expr;
        if (e == null) return;
        if (x.mode == Mode.INVALID) return;
        if (Predicates.isUntyped(x.type)) {
            if (!untyped.containsKey(e)) untyped.put(e, new Untyped(x.mode, x.type, x.val, false));
            info.types.put(e, new Info.TV(x.mode, x.type, x.mode == Mode.CONSTANT ? x.val : null));
            return;
        }
        info.types.put(e, new Info.TV(x.mode, x.type, x.mode == Mode.CONSTANT ? x.val : null));
    }

    void recordType(Ast.Expr e, Type t) {
        info.types.put(e, new Info.TV(Mode.TYPEXPR, t, null));
    }

    void recordUse(Ast.Name n, Obj obj) {
        info.uses.put(n, obj);
    }

    void recordDef(Ast.Name n, Obj obj) {
        info.defs.put(n, obj);
    }

    void finishUntyped() {
        for (var entry : new ArrayList<>(untyped.entrySet())) {
            var u = entry.getValue();
            var t = u.type;
            if (t == Universe.UNTYPED_NIL) continue;
            info.types.put(entry.getKey(), new Info.TV(u.mode, Universe.defaultType(t), u.mode == Mode.CONSTANT ? u.val : null));
        }
        untyped.clear();
    }

    void openScope(@Nullable Object func) {
        scope = new Obj.Scope(scope, func, true);
    }

    void closeScope() {
        var p = scope.parent;
        if (p != null) scope = p;
    }

    @Nullable Obj lookup(String name) {
        for (var s = scope; s != null; s = s.parent) {
            var obj = s.lookupLocal(name);
            if (obj != null) return obj;
        }
        return null;
    }

    Obj.@Nullable Scope scopeOf(String name) {
        for (var s = scope; s != null; s = s.parent) {
            if (s.lookupLocal(name) != null) return s;
        }
        return null;
    }

    void declare(Obj.Scope s, Ast.@Nullable Name id, Obj obj) {
        if (obj.name.equals("_")) {
            if (id != null) recordDef(id, obj);
            return;
        }
        var alt = s.insert(obj);
        if (alt != null) {
            var at = id != null ? id.pos : obj.pos;
            error(at, at + obj.name.length(), obj.name + " redeclared in this block\n\t" + where(alt.pos) + "other declaration of " + obj.name);
            return;
        }
        if (id != null) recordDef(id, obj);
    }

    String where(int pos) {
        if (pos < 0) return "";
        return fileName + ":" + lines.line(pos) + ":" + lines.column(pos) + ": ";
    }

    abstract void funcBody(Object node, String name, Type.Signature sig, Ast.BlockStmt body);

    abstract Type typExpr(Ast.Expr e);

    abstract void expr(Operand x, Ast.Expr e);

    abstract void objDecl(Obj obj);

    abstract void updateExprType(Ast.Expr e, Type t, boolean fin);
}
