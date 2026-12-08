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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class CsExprs {
    final CsAttr a;
    final CsCalls calls;

    final Map<Expr, MethodSym> userConversions = new IdentityHashMap<>();
    final Map<Ast.Node, List<Type>> typeArgs = new IdentityHashMap<>();
    final Map<Expr, Map<String, LocalSym>> trueBindings = new IdentityHashMap<>();
    final Map<Expr, Map<String, LocalSym>> falseBindings = new IdentityHashMap<>();
    final Map<Expr, Boolean> checkedOps = new IdentityHashMap<>();
    int checkedDepth;

    CsExprs(CsAttr a) {
        this.a = a;
        this.calls = new CsCalls(a, this);
    }

    Type attrib(Expr e, @Nullable Type expected, Scope scope) {
        var t = attrib0(e, expected, scope);
        e.type = t;
        if (checkedDepth > 0) checkedOps.put(e, Boolean.TRUE);
        return Type.resolve(t);
    }

    void attribAs(Expr e, Type target, Scope scope) {
        var t = attrib(e, target, scope);
        checkConversion(e, t, target);
    }

    Type attribNatural(Expr e, Scope scope) {
        if (e instanceof Ast.Lambda lam) {
            var t = calls.naturalLambdaType(lam, scope);
            e.type = t;
            return t;
        }
        return attrib(e, null, scope);
    }

    void attribCond(Expr e, Scope scope) {
        var t = attrib(e, Type.BOOLEAN, scope);
        if (t.isUnknown()) return;
        if (t.isPrim(Type.T_BOOLEAN)) return;
        if (a.isNullable(t) && a.nullableInner(t).isPrim(Type.T_BOOLEAN)) {
            a.error(e, "error CS0266: Cannot implicitly convert type 'bool?' to 'bool'. An explicit conversion exists (are you missing a cast?)");
            return;
        }
        var toBool = userConversion(t, Type.BOOLEAN, true);
        if (toBool != null) {
            userConversions.put(e, toBool);
            e.target = Type.BOOLEAN;
            return;
        }
        a.error(e, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(t) + "' to 'bool'");
    }

    void attribStatementExpr(Expr e, Scope scope) {
        attrib(e, null, scope);
    }

    void checkConversion(Expr e, Type from, Type to) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (from.isUnknown() || to.isUnknown()) {
            if (!to.isUnknown()) e.target = to;
            return;
        }
        if (from.isVoid()) {
            a.error(e, "error CS0029: Cannot implicitly convert type 'void' to '" + CsAttr.show(to) + "'");
            return;
        }
        if (implicitConv(from, to, e)) {
            if (!Type.same(from, to)) e.target = to;
            var uc = userConversionNeeded(from, to, e);
            if (uc != null) userConversions.put(e, uc);
            return;
        }
        if (e instanceof Ast.Lambda || e instanceof Ast.MethodRef) return;
        if (from == Type.NULL) {
            a.error(e, "error CS0037: Cannot convert null to '" + CsAttr.show(to) + "' because it is a non-nullable value type");
            return;
        }
        if (explicitConv(from, to)) {
            a.error(e, "error CS0266: Cannot implicitly convert type '" + CsAttr.show(from) + "' to '" + CsAttr.show(to) + "'. An explicit conversion exists (are you missing a cast?)");
            return;
        }
        if (e.constant != null && from instanceof Type.Prim && to instanceof Type.Prim && isIntegral(to)) {
            a.error(e, "error CS0031: Constant value '" + constDisplay(e.constant) + "' cannot be converted to a '" + CsAttr.show(to) + "'");
            return;
        }
        a.error(e, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(from) + "' to '" + CsAttr.show(to) + "'");
    }

    static String constDisplay(Object v) {
        if (v instanceof Double d) return CsFormat.doubleToString(d);
        return String.valueOf(v);
    }

    static int rank(Type t) {
        return t instanceof Type.Prim p ? p.tag : 0;
    }

    static boolean isIntegral(Type t) {
        return t instanceof Type.Prim p && switch (p.tag) {
            case Type.T_BYTE, Type.T_UBYTE, Type.T_SHORT, Type.T_USHORT, Type.T_INT, Type.T_UINT, Type.T_LONG, Type.T_ULONG, Type.T_CHAR -> true;
            default -> false;
        };
    }

    static boolean isNumeric(Type t) {
        return t instanceof Type.Prim p && p.tag != Type.T_BOOLEAN;
    }

    static boolean isUnsigned(Type t) {
        return t instanceof Type.Prim p && (p.tag == Type.T_UBYTE || p.tag == Type.T_USHORT || p.tag == Type.T_UINT || p.tag == Type.T_ULONG || p.tag == Type.T_CHAR);
    }

    static boolean numericWidens(int from, int to) {
        if (from == to) return true;
        return switch (from) {
            case Type.T_BYTE -> to == Type.T_SHORT || to == Type.T_INT || to == Type.T_LONG || to == Type.T_FLOAT || to == Type.T_DOUBLE || to == Type.T_DECIMAL;
            case Type.T_UBYTE -> to == Type.T_SHORT || to == Type.T_USHORT || to == Type.T_INT || to == Type.T_UINT || to == Type.T_LONG || to == Type.T_ULONG
                || to == Type.T_FLOAT || to == Type.T_DOUBLE || to == Type.T_DECIMAL;
            case Type.T_SHORT -> to == Type.T_INT || to == Type.T_LONG || to == Type.T_FLOAT || to == Type.T_DOUBLE || to == Type.T_DECIMAL;
            case Type.T_USHORT -> to == Type.T_INT || to == Type.T_UINT || to == Type.T_LONG || to == Type.T_ULONG || to == Type.T_FLOAT || to == Type.T_DOUBLE || to == Type.T_DECIMAL;
            case Type.T_INT -> to == Type.T_LONG || to == Type.T_FLOAT || to == Type.T_DOUBLE || to == Type.T_DECIMAL;
            case Type.T_UINT -> to == Type.T_LONG || to == Type.T_ULONG || to == Type.T_FLOAT || to == Type.T_DOUBLE || to == Type.T_DECIMAL;
            case Type.T_LONG, Type.T_ULONG -> to == Type.T_FLOAT || to == Type.T_DOUBLE || to == Type.T_DECIMAL;
            case Type.T_CHAR -> to == Type.T_USHORT || to == Type.T_INT || to == Type.T_UINT || to == Type.T_LONG || to == Type.T_ULONG || to == Type.T_FLOAT
                || to == Type.T_DOUBLE || to == Type.T_DECIMAL;
            case Type.T_FLOAT -> to == Type.T_DOUBLE;
            default -> false;
        };
    }

    static boolean constantFits(Object c, int tag) {
        long v;
        if (c instanceof Integer i) {
            v = i;
        } else if (c instanceof Long l) {
            v = l;
        } else if (c instanceof Character ch) {
            v = ch;
        } else {
            return false;
        }
        return switch (tag) {
            case Type.T_BYTE -> v >= -128 && v <= 127;
            case Type.T_UBYTE -> v >= 0 && v <= 255;
            case Type.T_SHORT -> v >= -32768 && v <= 32767;
            case Type.T_USHORT, Type.T_CHAR -> v >= 0 && v <= 65535;
            case Type.T_UINT -> v >= 0 && v <= 0xFFFFFFFFL;
            case Type.T_ULONG -> v >= 0;
            case Type.T_INT -> v >= Integer.MIN_VALUE && v <= Integer.MAX_VALUE;
            case Type.T_LONG -> true;
            default -> false;
        };
    }

    boolean implicitConv(Type from, Type to, @Nullable Expr e) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (from.isUnknown() || to.isUnknown()) return true;
        if (Type.same(from, to)) return true;
        if (from.isVoid() || to.isVoid()) return false;
        if (e instanceof Ast.Lambda || from instanceof Type.FuncType) return a.isDelegate(to) || isExpressionTree(to);
        if (from == Type.NULL) return !a.isValueType(to) || a.isNullable(to) || to instanceof TypeVar tv && !tv.structConstraint;
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp) {
            if (numericWidens(fp.tag, tp.tag)) return true;
            return e != null && e.constant != null && tp.tag != Type.T_CHAR && (fp.tag == Type.T_INT || fp.tag == Type.T_LONG && tp.tag == Type.T_ULONG)
                && constantFits(e.constant, tp.tag);
        }
        if (a.isNullable(to)) {
            var inner = a.nullableInner(to);
            if (a.isNullable(from)) return implicitConv(a.nullableInner(from), inner, null) && !Type.same(a.nullableInner(from), inner) || Type.same(from, to);
            return implicitConv(from, inner, e);
        }
        if (a.isNullable(from)) {
            return a.isObject(to) || to instanceof ClassType tc && tc.sym.isInterface() && implicitConv(a.nullableInner(from), to, null);
        }
        if (a.isEnum(to) && e != null && e.constant instanceof Integer i && i == 0 && from.isPrim()) return true;
        if (a.isTuple(from) && a.isTuple(to)) {
            var fa = ((ClassType) from).args;
            var ta = ((ClassType) to).args;
            if (fa.size() != ta.size()) return false;
            var elems = e instanceof Ast.Tuple t ? t.elems : null;
            for (var i = 0; i < fa.size(); i++) {
                if (!implicitConv(fa.get(i), ta.get(i), elems == null ? null : elems.get(i))) return false;
            }
            return true;
        }
        if (from instanceof Type.Prim fp) {
            var pc = a.primClass(fp);
            if (pc == null) return false;
            if (a.isObject(to)) return true;
            var tc = to.classSym();
            if (tc != null && (tc.fullName.equals("System.ValueType") || tc.isInterface())) return a.types.isSubtype(new ClassType(pc, List.of()), to) || isGenericInterfaceOf(pc, to);
            return userConversion(from, to, false) != null;
        }
        if (to instanceof Type.Prim) return userConversion(from, to, false) != null;
        if (from instanceof Type.ArrayType || to instanceof Type.ArrayType) {
            if (from instanceof Type.ArrayType fa && to instanceof Type.ArrayType ta) {
                if (fa.rank != ta.rank) return false;
                if (a.isValueType(fa.elem) || a.isValueType(ta.elem)) return Type.same(fa.elem, ta.elem);
                return implicitConv(fa.elem, ta.elem, null);
            }
            if (from instanceof Type.ArrayType) return a.asSuper(from, to.classSym() == null ? a.objectSym : to.classSym()) != null && arrayIfaceArgs(from, to);
            return false;
        }
        if (a.isString(from) && to instanceof ClassType tc2 && tc2.sym.fullName.equals("System.Collections.Generic.IEnumerable")) {
            return tc2.args.size() == 1 && Type.same(tc2.args.get(0), Type.CHAR);
        }
        if (from instanceof TypeVar ftv) {
            if (a.isObject(to)) return true;
            for (var b : ftv.bounds) {
                if (implicitConv(b, to, null)) return true;
            }
            return false;
        }
        if (to instanceof TypeVar) return false;
        if (a.types.isSubtype(from, to)) return true;
        return userConversion(from, to, false) != null;
    }

    private boolean isExpressionTree(Type t) {
        return false;
    }

    private boolean arrayIfaceArgs(Type from, Type to) {
        var toClass = to.classSym();
        if (toClass == null) return false;
        var sup = a.asSuper(from, toClass);
        if (sup == null) return false;
        if (!(to instanceof ClassType tc) || tc.args.isEmpty()) return true;
        if (sup.args.size() != tc.args.size()) return false;
        for (var i = 0; i < tc.args.size(); i++) {
            if (!Type.same(sup.args.get(i), tc.args.get(i)) && !(a.types.isSubtype(sup.args.get(i), tc.args.get(i)) && !a.isValueType(sup.args.get(i)))) return false;
        }
        return true;
    }

    private boolean isGenericInterfaceOf(ClassSym pc, Type to) {
        var toCls = to.classSym();
        if (toCls == null) return false;
        var sup = a.types.asSuper(new ClassType(pc, List.of()), toCls);
        return sup != null;
    }

    boolean explicitConv(Type from, Type to) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (from.isUnknown() || to.isUnknown()) return true;
        if (implicitConv(from, to, null)) return true;
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp) return fp.tag != Type.T_BOOLEAN && tp.tag != Type.T_BOOLEAN;
        if (a.isEnum(from) && (isNumeric(to) || a.isEnum(to))) return true;
        if (a.isEnum(to) && isNumeric(from)) return true;
        if (a.isNullable(from)) return explicitConv(a.nullableInner(from), a.isNullable(to) ? a.nullableInner(to) : to);
        if (a.isNullable(to)) return explicitConv(from, a.nullableInner(to));
        if (a.isValueType(to) && (a.isObject(from) || from instanceof ClassType fc && (fc.sym.isInterface() || fc.sym.fullName.equals("System.ValueType") || fc.sym.fullName.equals("System.Enum")))) return true;
        if (from instanceof TypeVar || to instanceof TypeVar) return true;
        if (a.isValueType(from) || a.isValueType(to)) return userConversion(from, to, true) != null;
        if (a.types.isSubtype(to, from)) return true;
        var fc = from.classSym();
        var tc = to.classSym();
        if (fc != null && tc != null) {
            if (fc.isInterface() && !tc.has(Sym.SEALED)) return true;
            if (tc.isInterface() && !fc.has(Sym.SEALED)) return true;
            if (fc.isInterface() && tc.isInterface()) return true;
        }
        if (from instanceof Type.ArrayType fa && to instanceof Type.ArrayType ta) return fa.rank == ta.rank && explicitConv(fa.elem, ta.elem);
        if (a.isObject(from) || from instanceof ClassType f2 && f2.sym.fullName.equals("System.Array")) return true;
        return userConversion(from, to, true) != null;
    }

    @Nullable MethodSym userConversion(Type from, Type to, boolean allowExplicit) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        MethodSym best = null;
        for (var t : new Type[]{from, to}) {
            var c = t instanceof Type.Prim ? null : a.memberClass(t);
            if (c == null) continue;
            for (var op : c.operators) {
                var kind = op.name;
                if (!kind.equals("op_implicit") && !(allowExplicit && kind.equals("op_explicit"))) continue;
                if (op.params.size() != 1) continue;
                var map = Types.siteBindings(t);
                var pt = Types.subst(op.params.get(0), map);
                var rt = Types.subst(op.ret, map);
                var inOk = Type.same(pt, from) || from == Type.NULL && !a.isValueType(pt) || isStandardImplicit(from, pt);
                var outOk = Type.same(rt, to) || isStandardImplicit(rt, to);
                if (inOk && outOk) {
                    if (best == null || kind.equals("op_implicit") && best.name.equals("op_explicit")) best = op;
                }
            }
        }
        return best;
    }

    private boolean isStandardImplicit(Type from, Type to) {
        if (Type.same(from, to)) return true;
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp) return numericWidens(fp.tag, tp.tag);
        if (a.isNullable(to)) return isStandardImplicit(from, a.nullableInner(to));
        if (from instanceof Type.Prim || to instanceof Type.Prim) return false;
        return a.types.isSubtype(from, to);
    }

    private @Nullable MethodSym userConversionNeeded(Type from, Type to, Expr e) {
        if (from == Type.NULL || Type.same(from, to)) return null;
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp && (numericWidens(fp.tag, tp.tag) || e.constant != null)) return null;
        if (a.isNullable(to) && implicitConvNoUser(from, a.nullableInner(to))) return null;
        if (implicitConvNoUser(from, to)) return null;
        return userConversion(from, to, false);
    }

    private boolean implicitConvNoUser(Type from, Type to) {
        from = Type.resolve(from);
        to = Type.resolve(to);
        if (Type.same(from, to)) return true;
        if (from instanceof Type.Prim fp && to instanceof Type.Prim tp) return numericWidens(fp.tag, tp.tag);
        if (from instanceof Type.Prim fp) {
            var pc = a.primClass(fp);
            return pc != null && (a.isObject(to) || a.types.isSubtype(new ClassType(pc, List.of()), to));
        }
        if (to instanceof Type.Prim) return false;
        if (a.isNullable(from)) return a.isObject(to);
        if (a.isTuple(from) && a.isTuple(to)) return true;
        return a.types.isSubtype(from, to) || from instanceof Type.ArrayType || a.isString(from) && to.classSym() != null;
    }

    private Type attrib0(Expr e, @Nullable Type expected, Scope scope) {
        if (e instanceof Ast.Literal lit) return literal(lit);
        if (e instanceof Ast.Name n) return calls.name(n, scope, expected);
        if (e instanceof Ast.Select s) return calls.select(s, scope);
        if (e instanceof Ast.Call c) return calls.call(c, scope, expected);
        if (e instanceof Ast.Invoke iv) return calls.invoke(iv, scope);
        if (e instanceof Ast.Binary b) return binary(b, scope, expected);
        if (e instanceof Ast.Unary u) return unary(u, scope);
        if (e instanceof Ast.Assign as) return assign(as, scope);
        if (e instanceof Ast.IncDec id) return incDec(id, scope);
        if (e instanceof Ast.Cond c) return cond(c, expected, scope);
        if (e instanceof Ast.Cast c) return cast(c, scope);
        if (e instanceof Ast.As as) return asExpr(as, scope);
        if (e instanceof Ast.IsPattern ip) return isPattern(ip, scope);
        if (e instanceof Ast.Lambda lam) return calls.lambda(lam, expected, scope);
        if (e instanceof Ast.New n) return calls.newObj(n, expected, scope);
        if (e instanceof Ast.NewArray na) return newArray(na, scope);
        if (e instanceof Ast.ArrayInit ai) {
            if (expected instanceof Type.ArrayType) return arrayInit(ai, expected, scope);
            a.error(e, "error CS0622: Can only use array initializer expressions to assign to array types. Try using a new expression instead.");
            return Type.UNKNOWN;
        }
        if (e instanceof Ast.CollectionExpr ce) return collectionExpr(ce, expected, scope);
        if (e instanceof Ast.Index ix) return calls.index(ix, scope);
        if (e instanceof Ast.This t) {
            if (scope.fn.isStatic) {
                a.error(e, "error CS0026: Keyword 'this' is not valid in a static property, static method, or static field initializer");
                return Type.UNKNOWN;
            }
            scope.fn.info.usesThis = true;
            markThis(scope);
            return thisType(scope.fn.cls);
        }
        if (e instanceof Ast.Super) {
            if (scope.fn.isStatic) {
                a.error(e, "error CS1511: Keyword 'base' is not available in a static method");
                return Type.UNKNOWN;
            }
            markThis(scope);
            var sc = scope.fn.cls.superclass;
            return sc == null ? a.types.objectType() : sc;
        }
        if (e instanceof Ast.ClassLit cl) {
            a.resolveType(cl.typeNode, a.stmts.typeCtx(scope));
            return a.libType("System.Type");
        }
        if (e instanceof Ast.SizeOf so) {
            var t = a.resolveType(so.typeNode, a.stmts.typeCtx(scope));
            e.constant = switch (t.tag()) {
                case Type.T_BYTE, Type.T_UBYTE, Type.T_BOOLEAN -> 1;
                case Type.T_SHORT, Type.T_USHORT, Type.T_CHAR -> 2;
                case Type.T_INT, Type.T_UINT, Type.T_FLOAT -> 4;
                case Type.T_LONG, Type.T_ULONG, Type.T_DOUBLE -> 8;
                case Type.T_DECIMAL -> 16;
                default -> 8;
            };
            return Type.INT;
        }
        if (e instanceof Ast.Default d) {
            if (d.typeNode != null) {
                var t = a.resolveType(d.typeNode, a.stmts.typeCtx(scope));
                e.constant = defaultConstant(t);
                return t;
            }
            if (expected != null) {
                e.constant = defaultConstant(expected);
                return expected;
            }
            a.error(e, "error CS8716: There is no target type for the default literal.");
            return Type.UNKNOWN;
        }
        if (e instanceof Ast.Interp in) return interpolation(in, scope);
        if (e instanceof Ast.Tuple t) return tuple(t, expected, scope);
        if (e instanceof Ast.SwitchExpr se) return switchExpr(se, expected, scope);
        if (e instanceof Ast.ThrowExpr te) {
            var tt = attrib(te.expr, null, scope);
            if (!tt.isUnknown() && !a.stmts.isException(tt)) a.error(te.expr, "error CS0155: The type caught or thrown must be derived from System.Exception");
            return expected == null ? Type.UNKNOWN : expected;
        }
        if (e instanceof Ast.Await aw) return await(aw, scope);
        if (e instanceof Ast.With w) return withExpr(w, scope);
        if (e instanceof Ast.Range r) {
            if (r.from != null) attribAs(r.from, indexType(r.from, scope), scope);
            if (r.to != null) attribAs(r.to, indexType(r.to, scope), scope);
            return a.libType("System.Range");
        }
        if (e instanceof Ast.CheckedExpr ce) {
            var saveChecked = checkedDepth;
            var saveUnchecked = uncheckedDepth;
            if (ce.checked) {
                checkedDepth++;
                uncheckedDepth = 0;
            } else {
                checkedDepth = 0;
                uncheckedDepth++;
            }
            try {
                var t = attrib(ce.expr, expected, scope);
                if (ce.expr.constant != null) e.constant = ce.expr.constant;
                return t;
            } finally {
                checkedDepth = saveChecked;
                uncheckedDepth = saveUnchecked;
            }
        }
        if (e instanceof Ast.AnonObj ao) return calls.anonObj(ao, scope);
        if (e instanceof Ast.ObjInit oi) {
            return expected == null ? Type.UNKNOWN : expected;
        }
        if (e instanceof Ast.DeclExpr de) {
            a.error(e, "error CS8185: A declaration is not allowed in this context.");
            return Type.UNKNOWN;
        }
        a.error(e, "error CS1525: Invalid expression term");
        return Type.UNKNOWN;
    }

    private Type indexType(Expr e, Scope scope) {
        return e instanceof Ast.Unary u && u.op.equals("^") ? a.libType("System.Index") : Type.INT;
    }

    void markThis(Scope scope) {
        for (Fn f = scope.fn; f != null; f = f.outer) f.info.usesThis = true;
    }

    Type thisType(ClassSym c) {
        if (c.primitive != null && !c.isEnum()) return c.primitive;
        return new ClassType(c, new ArrayList<>(c.typeParams));
    }

    static @Nullable Object defaultConstant(Type t) {
        t = Type.resolve(t);
        if (t instanceof Type.Prim p) {
            return switch (p.tag) {
                case Type.T_BOOLEAN -> Boolean.FALSE;
                case Type.T_CHAR -> (char) 0;
                case Type.T_LONG, Type.T_ULONG -> 0L;
                case Type.T_FLOAT -> 0f;
                case Type.T_DOUBLE -> 0.0;
                case Type.T_DECIMAL -> null;
                default -> 0;
            };
        }
        return null;
    }

    private Type literal(Ast.Literal lit) {
        switch (lit.kind) {
            case Ast.Literal.BOOL -> {
                lit.constant = lit.value;
                return Type.BOOLEAN;
            }
            case Ast.Literal.NULL -> {
                return Type.NULL;
            }
            case Token.INT -> {
                var v = lit.value instanceof Long l ? l : 0L;
                lit.constant = (int) (long) v;
                return Type.INT;
            }
            case Token.UINT -> {
                lit.constant = lit.value instanceof Long l ? l : 0L;
                return Type.UINT;
            }
            case Token.LONG -> {
                lit.constant = lit.value instanceof Long l ? l : 0L;
                return Type.LONG;
            }
            case Token.ULONG -> {
                lit.constant = lit.value instanceof Long l ? l : 0L;
                return Type.ULONG;
            }
            case Token.FLOAT -> {
                lit.constant = lit.value instanceof Double d ? (float) (double) d : 0f;
                return Type.FLOAT;
            }
            case Token.DOUBLE -> {
                lit.constant = lit.value;
                return Type.DOUBLE;
            }
            case Token.DECIMAL -> {
                lit.constant = lit.value;
                return Type.DECIMAL;
            }
            case Token.CHAR -> {
                var v = lit.value;
                lit.constant = v instanceof Character c ? c : v instanceof Integer i ? (char) (int) i : v instanceof Long l ? (char) (long) l : '\0';
                return Type.CHAR;
            }
            case Token.STRING -> {
                lit.constant = lit.value;
                return new ClassType(a.stringSym, List.of());
            }
            default -> {
                return Type.UNKNOWN;
            }
        }
    }

    @Nullable Type promote(Type l, Type r) {
        if (!(l instanceof Type.Prim lp) || !(r instanceof Type.Prim rp)) return null;
        if (lp.tag == Type.T_BOOLEAN || rp.tag == Type.T_BOOLEAN) return null;
        var x = lp.tag;
        var y = rp.tag;
        if (x == Type.T_DECIMAL || y == Type.T_DECIMAL) {
            if (x == Type.T_FLOAT || x == Type.T_DOUBLE || y == Type.T_FLOAT || y == Type.T_DOUBLE) return null;
            return Type.DECIMAL;
        }
        if (x == Type.T_DOUBLE || y == Type.T_DOUBLE) return Type.DOUBLE;
        if (x == Type.T_FLOAT || y == Type.T_FLOAT) return Type.FLOAT;
        if (x == Type.T_ULONG || y == Type.T_ULONG) {
            if (isSignedIntegral(x) || isSignedIntegral(y)) return null;
            return Type.ULONG;
        }
        if (x == Type.T_LONG || y == Type.T_LONG) return Type.LONG;
        if (x == Type.T_UINT && isSignedSmall(y) || y == Type.T_UINT && isSignedSmall(x)) return Type.LONG;
        if (x == Type.T_UINT || y == Type.T_UINT) return Type.UINT;
        return Type.INT;
    }

    private static boolean isSignedIntegral(int tag) {
        return tag == Type.T_BYTE || tag == Type.T_SHORT || tag == Type.T_INT || tag == Type.T_LONG;
    }

    private static boolean isSignedSmall(int tag) {
        return tag == Type.T_BYTE || tag == Type.T_SHORT || tag == Type.T_INT;
    }

    private Type promoteWithConstants(Type l, Type r, Expr le, Expr re) {
        var p = promote(l, r);
        if (p == null && (l.isPrim(Type.T_ULONG) || r.isPrim(Type.T_ULONG))) {
            var other = l.isPrim(Type.T_ULONG) ? re : le;
            if (other.constant != null && constantFits(other.constant, Type.T_ULONG)) return Type.ULONG;
        }
        if (p != null && p.isPrim(Type.T_LONG) && (l.isPrim(Type.T_UINT) || r.isPrim(Type.T_UINT))) {
            var other = l.isPrim(Type.T_UINT) ? re : le;
            if (other.constant != null && constantFits(other.constant, Type.T_UINT)) return Type.UINT;
        }
        return p == null ? Type.UNKNOWN : p;
    }

    private Type binary(Ast.Binary b, Scope scope, @Nullable Type expected) {
        var op = b.op;
        if (op.equals("&&") || op.equals("||")) {
            attribCond(b.left, scope);
            var rs = new Scope(scope, scope.fn);
            rs.vars.putAll(bindings(b.left, op.equals("&&")));
            attribCond(b.right, rs);
            b.opType = Type.BOOLEAN;
            if (b.left.constant instanceof Boolean x && b.right.constant instanceof Boolean y) b.constant = op.equals("&&") ? x && y : x || y;
            var tb = new LinkedHashMap<String, LocalSym>();
            if (op.equals("&&")) {
                tb.putAll(bindings(b.left, true));
                tb.putAll(bindings(b.right, true));
                trueBindings.put(b, tb);
            } else {
                var fb = new LinkedHashMap<String, LocalSym>();
                fb.putAll(bindings(b.left, false));
                fb.putAll(bindings(b.right, false));
                falseBindings.put(b, fb);
            }
            return Type.BOOLEAN;
        }
        if (op.equals("??")) return coalesce(b, scope, expected);
        var lt = attrib(b.left, null, scope);
        var rt = attrib(b.right, null, scope);
        if (lt.isUnknown() || rt.isUnknown()) return Type.UNKNOWN;
        var user = calls.userOperator(op, lt, rt, b.left, b.right);
        if (user != null) {
            b.operator = user;
            b.opType = user.ret;
            var map = Types.siteBindings(user.owner == null ? Type.UNKNOWN : lt);
            if (user.params.size() == 2) {
                checkConversion(b.left, lt, user.params.get(0));
                checkConversion(b.right, rt, user.params.get(1));
            }
            return user.ret;
        }
        if (op.equals("+") && (a.isString(lt) || a.isString(rt))) {
            if (lt.isVoid() || rt.isVoid()) return badOperands(b, lt, rt);
            b.opType = new ClassType(a.stringSym, List.of());
            if (b.left.constant != null && b.right.constant != null && !a.isEnum(lt) && !a.isEnum(rt)) {
                b.constant = constString(b.left.constant) + constString(b.right.constant);
            }
            return b.opType;
        }
        if ((op.equals("+") || op.equals("-")) && a.isDelegate(lt) && (Type.same(lt, rt) || rt == Type.NULL)) {
            b.opType = lt;
            return lt;
        }
        if (op.equals("==") || op.equals("!=")) return equality(b, lt, rt);
        var lifted = a.isNullable(lt) || a.isNullable(rt);
        var l0 = a.isNullable(lt) ? a.nullableInner(lt) : lt;
        var r0 = a.isNullable(rt) ? a.nullableInner(rt) : rt;
        if (lt == Type.NULL || rt == Type.NULL) return badOperands(b, lt, rt);
        b.lifted = lifted;
        if (a.isEnum(l0) || a.isEnum(r0)) return enumBinary(b, l0, r0, lifted);
        if (l0.isPrim(Type.T_BOOLEAN) && r0.isPrim(Type.T_BOOLEAN)) {
            if (op.equals("&") || op.equals("|") || op.equals("^")) {
                b.opType = Type.BOOLEAN;
                if (b.left.constant instanceof Boolean x && b.right.constant instanceof Boolean y) {
                    b.constant = switch (op) {
                        case "&" -> x & y;
                        case "|" -> x | y;
                        default -> x ^ y;
                    };
                }
                return lifted ? a.nullableOf(Type.BOOLEAN) : Type.BOOLEAN;
            }
            return badOperands(b, lt, rt);
        }
        if (op.equals("<<") || op.equals(">>") || op.equals(">>>")) {
            if (!isIntegral(l0) || !isIntegral(r0) || !implicitConv(r0, Type.INT, b.right)) return badOperands(b, lt, rt);
            var lp = l0.tag() == Type.T_INT || l0.tag() == Type.T_UINT || l0.tag() == Type.T_LONG || l0.tag() == Type.T_ULONG ? l0 : Type.INT;
            b.opType = lp;
            fold(b);
            return lifted ? a.nullableOf(lp) : lp;
        }
        if (!isNumeric(l0) || !isNumeric(r0)) return badOperands(b, lt, rt);
        var p = promoteWithConstants(l0, r0, b.left, b.right);
        if (p.isUnknown()) {
            if (l0.isPrim(Type.T_DECIMAL) || r0.isPrim(Type.T_DECIMAL)) return badOperands(b, lt, rt);
            if (l0.isPrim(Type.T_ULONG) || r0.isPrim(Type.T_ULONG)) {
                a.errorAt(b.pline > 0 ? b.pline : b.line, b.pline > 0 ? b.pcol : b.col, b.col + 1, "error CS0034: Operator '" + op + "' is ambiguous on operands of type '" + CsAttr.show(lt) + "' and '" + CsAttr.show(rt) + "'");
                return Type.UNKNOWN;
            }
            return badOperands(b, lt, rt);
        }
        if (op.equals("&") || op.equals("|") || op.equals("^")) {
            if (!isIntegral(p)) return badOperands(b, lt, rt);
        }
        b.opType = p;
        switch (op) {
            case "<", ">", "<=", ">=" -> {
                fold(b);
                return Type.BOOLEAN;
            }
            default -> {
            }
        }
        fold(b);
        return lifted ? a.nullableOf(p) : p;
    }

    private Type enumBinary(Ast.Binary b, Type l, Type r, boolean lifted) {
        var op = b.op;
        var enumT = a.isEnum(l) ? l : r;
        var enumClass = a.memberClass(enumT);
        Type under = enumClass == null || enumClass.primitive == null ? Type.INT : enumClass.primitive;
        switch (op) {
            case "&", "|", "^" -> {
                if (Type.same(l, r)) {
                    b.opType = under;
                    fold(b);
                    return lifted ? a.nullableOf(enumT) : enumT;
                }
            }
            case "<", ">", "<=", ">=" -> {
                if (Type.same(l, r)) {
                    b.opType = under;
                    return Type.BOOLEAN;
                }
            }
            case "+" -> {
                if (a.isEnum(l) && isIntegral(r) || a.isEnum(r) && isIntegral(l)) {
                    b.opType = under;
                    return enumT;
                }
            }
            case "-" -> {
                if (a.isEnum(l) && Type.same(l, r)) {
                    b.opType = under;
                    return under;
                }
                if (a.isEnum(l) && isIntegral(r)) {
                    b.opType = under;
                    return enumT;
                }
            }
            default -> {
            }
        }
        return badOperands(b, l, r);
    }

    private Type equality(Ast.Binary b, Type lt, Type rt) {
        b.opType = Type.BOOLEAN;
        var op = b.op;
        var l0 = a.isNullable(lt) ? a.nullableInner(lt) : lt;
        var r0 = a.isNullable(rt) ? a.nullableInner(rt) : rt;
        if (lt == Type.NULL && rt == Type.NULL) {
            b.constant = op.equals("==");
            b.opType = a.types.objectType();
            return Type.BOOLEAN;
        }
        if (lt == Type.NULL || rt == Type.NULL) {
            var other = lt == Type.NULL ? rt : lt;
            if (a.isValueType(other) && !a.isNullable(other) && !(other instanceof TypeVar)) {
                b.opType = other;
                return Type.BOOLEAN;
            }
            b.opType = a.types.objectType();
            return Type.BOOLEAN;
        }
        if (isNumeric(l0) && isNumeric(r0)) {
            var p = promoteWithConstants(l0, r0, b.left, b.right);
            if (p.isUnknown()) return badOperands(b, lt, rt);
            b.opType = p;
            b.lifted = a.isNullable(lt) || a.isNullable(rt);
            fold(b);
            return Type.BOOLEAN;
        }
        if (l0.isPrim(Type.T_BOOLEAN) && r0.isPrim(Type.T_BOOLEAN)) {
            b.opType = Type.BOOLEAN;
            fold(b);
            return Type.BOOLEAN;
        }
        if (a.isEnum(l0) && a.isEnum(r0) && Type.same(l0, r0)) {
            b.opType = l0;
            return Type.BOOLEAN;
        }
        if (a.isEnum(l0) && b.right.constant instanceof Integer i && i == 0 || a.isEnum(r0) && b.left.constant instanceof Integer j && j == 0) {
            b.opType = a.isEnum(l0) ? l0 : r0;
            return Type.BOOLEAN;
        }
        if (a.isString(lt) && a.isString(rt)) {
            b.opType = lt;
            fold(b);
            return Type.BOOLEAN;
        }
        if (a.isTuple(lt) && a.isTuple(rt)) {
            b.opType = lt;
            return Type.BOOLEAN;
        }
        if (a.isValueType(lt) && !a.isNullable(lt) || a.isValueType(rt) && !a.isNullable(rt)) {
            if (lt instanceof TypeVar || rt instanceof TypeVar) return badOperands(b, lt, rt);
            return badOperands(b, lt, rt);
        }
        if (!(lt instanceof TypeVar) && !(rt instanceof TypeVar) && !explicitConv(lt, rt) && !explicitConv(rt, lt)) return badOperands(b, lt, rt);
        b.opType = a.types.objectType();
        return Type.BOOLEAN;
    }

    Type badOperands(Ast.Binary b, Type lt, Type rt) {
        var line = b.pline > 0 ? b.pline : b.line;
        var col = b.pline > 0 ? b.pcol : b.col;
        a.errorAt(b.line, b.col, b.col + 1, "error CS0019: Operator '" + b.op + "' cannot be applied to operands of type '" + CsAttr.show(lt) + "' and '" + CsAttr.show(rt) + "'");
        return Type.UNKNOWN;
    }

    private Type coalesce(Ast.Binary b, Scope scope, @Nullable Type expected) {
        var lt = attrib(b.left, null, scope);
        var rt = attrib(b.right, expected != null && !expected.isUnknown() ? expected : a.isNullable(lt) ? a.nullableInner(lt) : lt, scope);
        if (lt.isUnknown()) return rt;
        if (a.isValueType(lt) && !a.isNullable(lt) && !(lt instanceof TypeVar)) {
            a.error(b.left, "error CS0019: Operator '??' cannot be applied to operands of type '" + CsAttr.show(lt) + "' and '" + CsAttr.show(rt) + "'");
            return Type.UNKNOWN;
        }
        b.opType = lt;
        var inner = a.isNullable(lt) ? a.nullableInner(lt) : lt;
        if (b.right instanceof Ast.ThrowExpr) return inner;
        if (rt.isUnknown()) return inner;
        if (implicitConv(rt, inner, b.right)) {
            checkConversion(b.right, rt, inner);
            return inner;
        }
        if (a.isNullable(lt) && implicitConv(rt, lt, b.right)) {
            checkConversion(b.right, rt, lt);
            return lt;
        }
        if (implicitConv(inner, rt, null)) {
            b.left.target = rt;
            return rt;
        }
        a.error(b, "error CS0019: Operator '??' cannot be applied to operands of type '" + CsAttr.show(lt) + "' and '" + CsAttr.show(rt) + "'");
        return Type.UNKNOWN;
    }

    private Type unary(Ast.Unary u, Scope scope) {
        var t = attrib(u.operand, null, scope);
        if (t.isUnknown()) return Type.UNKNOWN;
        var op = u.op;
        if (op.equals("^")) {
            checkConversion(u.operand, t, Type.INT);
            return a.libType("System.Index");
        }
        var user = calls.userUnary(op, t);
        if (user != null) {
            u.operator = user;
            return user.ret;
        }
        var lifted = a.isNullable(t);
        var t0 = lifted ? a.nullableInner(t) : t;
        switch (op) {
            case "!" -> {
                if (!t0.isPrim(Type.T_BOOLEAN)) return badUnary(u, t);
                if (u.operand.constant instanceof Boolean bv) u.constant = !bv;
                return t;
            }
            case "-", "+" -> {
                if (!isNumeric(t0)) return badUnary(u, t);
                if (op.equals("-") && t0.isPrim(Type.T_ULONG)) {
                    a.error(u, "error CS0023: Operator '-' cannot be applied to operand of type 'ulong'");
                    return Type.UNKNOWN;
                }
                var r = unaryPromote(t0, op.equals("-"));
                if (u.operand.constant != null) {
                    var c = u.operand.constant;
                    var min = r.isPrim(Type.T_INT) && c instanceof Number num && num.longValue() == Integer.MIN_VALUE
                        || r.isPrim(Type.T_LONG) && c instanceof Number num2 && num2.longValue() == Long.MIN_VALUE && !(c instanceof Double);
                    if (op.equals("-") && min && uncheckedDepth == 0) {
                        a.errorAt(u.line, u.col, u.col + 1, "error CS0220: The operation overflows at compile time in checked mode");
                    }
                    u.constant = foldUnary(op, c, r);
                }
                return lifted ? a.nullableOf(r) : r;
            }
            case "~" -> {
                if (a.isEnum(t0)) return t;
                if (!isIntegral(t0)) return badUnary(u, t);
                var r = unaryPromote(t0, false);
                if (u.operand.constant != null) u.constant = foldUnary(op, u.operand.constant, r);
                return lifted ? a.nullableOf(r) : r;
            }
            default -> {
                return badUnary(u, t);
            }
        }
    }

    private static Type unaryPromote(Type t, boolean negate) {
        return switch (t.tag()) {
            case Type.T_BYTE, Type.T_UBYTE, Type.T_SHORT, Type.T_USHORT, Type.T_CHAR -> Type.INT;
            case Type.T_UINT -> negate ? Type.LONG : Type.UINT;
            default -> t;
        };
    }

    private Type badUnary(Ast.Unary u, Type t) {
        a.error(u, "error CS0023: Operator '" + u.op + "' cannot be applied to operand of type '" + CsAttr.show(t) + "'");
        return Type.UNKNOWN;
    }

    private Type incDec(Ast.IncDec id, Scope scope) {
        var t = attrib(id.target, null, scope);
        if (t.isUnknown()) return Type.UNKNOWN;
        if (!calls.isAssignable(id.target, scope, true)) return t;
        var user = calls.userUnary(id.inc ? "++" : "--", t);
        if (user != null) {
            id.operator = user;
            return t;
        }
        var t0 = a.isNullable(t) ? a.nullableInner(t) : t;
        if (!isNumeric(t0) && !a.isEnum(t0)) {
            a.error(id, "error CS0023: Operator '" + (id.inc ? "++" : "--") + "' cannot be applied to operand of type '" + CsAttr.show(t) + "'");
            return Type.UNKNOWN;
        }
        markAssigned(id.target);
        return t;
    }

    void markAssigned(Expr target) {
        if (target instanceof Ast.Name n && n.sym instanceof LocalSym l) l.assignments++;
    }

    private Type assign(Ast.Assign as, Scope scope) {
        var op = as.op;
        if (op.equals("=") && as.targetExpr instanceof Ast.Tuple tt) return deconstructAssign(as, tt, scope);
        var tt = attrib(as.targetExpr, null, scope);
        if (op.equals("=")) {
            if (!calls.isAssignable(as.targetExpr, scope, false)) {
                attrib(as.value, tt, scope);
                return tt;
            }
            if (as.value instanceof Ast.ArrayInit ai) {
                if (tt instanceof Type.ArrayType) arrayInit(ai, tt, scope);
                return tt;
            }
            attribAs(as.value, tt, scope);
            markAssigned(as.targetExpr);
            return tt;
        }
        if (op.equals("??=")) {
            calls.isAssignable(as.targetExpr, scope, false);
            var inner = a.isNullable(tt) ? a.nullableInner(tt) : tt;
            var vt = attrib(as.value, inner, scope);
            if (a.isValueType(tt) && !a.isNullable(tt)) {
                a.error(as, "error CS0019: Operator '??=' cannot be applied to operands of type '" + CsAttr.show(tt) + "' and '" + CsAttr.show(vt) + "'");
                return tt;
            }
            checkConversion(as.value, vt, inner);
            markAssigned(as.targetExpr);
            return inner;
        }
        var bop = op.substring(0, op.length() - 1);
        if ((bop.equals("+") || bop.equals("-")) && (a.isDelegate(tt) || calls.isEvent(as.targetExpr))) {
            attribAs(as.value, tt, scope);
            as.opType = tt;
            return tt;
        }
        if (!calls.isAssignable(as.targetExpr, scope, true)) {
            attrib(as.value, null, scope);
            return tt;
        }
        var vt = attrib(as.value, null, scope);
        if (tt.isUnknown() || vt.isUnknown()) return tt;
        var fake = new Ast.Binary(bop, as.targetExpr, as.value);
        fake.line = as.line;
        fake.col = as.col;
        fake.pline = as.pline;
        fake.pcol = as.pcol;
        fake.endLine = as.endLine;
        fake.endCol = as.endCol;
        var user = calls.userOperator(bop, tt, vt, as.targetExpr, as.value);
        if (user != null) {
            as.operator = user;
            as.opType = user.ret;
            if (user.params.size() == 2) checkConversion(as.value, vt, user.params.get(1));
            markAssigned(as.targetExpr);
            return tt;
        }
        if (bop.equals("+") && a.isString(tt)) {
            as.opType = tt;
            markAssigned(as.targetExpr);
            return tt;
        }
        var t0 = a.isNullable(tt) ? a.nullableInner(tt) : tt;
        var v0 = a.isNullable(vt) ? a.nullableInner(vt) : vt;
        if (a.isEnum(t0)) {
            var enumClass = a.memberClass(t0);
            as.opType = enumClass == null || enumClass.primitive == null ? Type.INT : enumClass.primitive;
            markAssigned(as.targetExpr);
            return tt;
        }
        if (t0.isPrim(Type.T_BOOLEAN) && v0.isPrim(Type.T_BOOLEAN) && (bop.equals("&") || bop.equals("|") || bop.equals("^"))) {
            as.opType = Type.BOOLEAN;
            markAssigned(as.targetExpr);
            return tt;
        }
        if (bop.equals("<<") || bop.equals(">>") || bop.equals(">>>")) {
            if (!isIntegral(t0) || !isIntegral(v0)) {
                badOperands(fake, tt, vt);
                return tt;
            }
            as.opType = t0.tag() == Type.T_LONG || t0.tag() == Type.T_ULONG || t0.tag() == Type.T_UINT ? t0 : Type.INT;
            markAssigned(as.targetExpr);
            return tt;
        }
        if (!isNumeric(t0) || !isNumeric(v0)) {
            badOperands(fake, tt, vt);
            return tt;
        }
        var p = promoteWithConstants(t0, v0, as.targetExpr, as.value);
        if (p.isUnknown()) {
            badOperands(fake, tt, vt);
            return tt;
        }
        if (!numericWidens(p.tag(), t0.tag()) && !(implicitConv(v0, t0, as.value) || isIntegral(t0) && isIntegral(v0))) {
            if (explicitConv(p, t0)) {
                a.error(as, "error CS0266: Cannot implicitly convert type '" + CsAttr.show(p) + "' to '" + CsAttr.show(tt) + "'. An explicit conversion exists (are you missing a cast?)");
            } else {
                a.error(as, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(p) + "' to '" + CsAttr.show(tt) + "'");
            }
        }
        as.opType = p;
        markAssigned(as.targetExpr);
        return tt;
    }

    private Type deconstructAssign(Ast.Assign as, Ast.Tuple target, Scope scope) {
        var vt = attrib(as.value, null, scope);
        var parts = deconstructTypes(vt, target.elems.size(), as.value, scope);
        for (var i = 0; i < target.elems.size(); i++) {
            var el = target.elems.get(i);
            var pt = parts == null || i >= parts.size() ? Type.UNKNOWN : parts.get(i);
            if (el instanceof Ast.DeclExpr de) {
                var dt = isVarType(de.declType) ? pt : a.resolveType(de.declType, a.stmts.typeCtx(scope));
                var local = a.stmts.declare(de.name, dt, de, scope);
                local.assignments = 1;
                de.sym = local;
                de.type = dt;
                continue;
            }
            if (el instanceof Ast.Name n && n.name.equals("_") && scope.find("_") == null) {
                n.sym = "_";
                el.type = pt;
                continue;
            }
            if (el instanceof Ast.Tuple inner) {
                var fake = new Ast.Assign("=", inner, new Ast.Default(null));
                fake.line = el.line;
                fake.col = el.col;
                deconstructNested(inner, pt, scope);
                el.type = pt;
                continue;
            }
            var et = attrib(el, null, scope);
            calls.isAssignable(el, scope, false);
            if (!pt.isUnknown() && !et.isUnknown() && !implicitConv(pt, et, null)) {
                a.error(el, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(pt) + "' to '" + CsAttr.show(et) + "'");
            }
            markAssigned(el);
        }
        target.type = vt;
        return vt;
    }

    private void deconstructNested(Ast.Tuple target, Type vt, Scope scope) {
        var parts = deconstructTypes(vt, target.elems.size(), target, scope);
        for (var i = 0; i < target.elems.size(); i++) {
            var el = target.elems.get(i);
            var pt = parts == null || i >= parts.size() ? Type.UNKNOWN : parts.get(i);
            if (el instanceof Ast.DeclExpr de) {
                var dt = isVarType(de.declType) ? pt : a.resolveType(de.declType, a.stmts.typeCtx(scope));
                var local = a.stmts.declare(de.name, dt, de, scope);
                local.assignments = 1;
                de.sym = local;
                de.type = dt;
            } else {
                attrib(el, null, scope);
                markAssigned(el);
            }
        }
    }

    static boolean isVarType(Ast.TypeNode tn) {
        return tn instanceof Ast.NamedType nt && nt.names.size() == 1 && nt.names.get(0).equals("var");
    }

    @Nullable List<Type> deconstructTypes(Type t, int n, Ast.Node at, Scope scope) {
        t = Type.resolve(t);
        if (t.isUnknown()) return null;
        if (a.isTuple(t)) {
            var args = ((ClassType) t).args;
            if (args.size() != n) {
                a.error(at, "error CS8132: Cannot deconstruct a tuple of '" + args.size() + "' elements into '" + n + "' variables.");
                return null;
            }
            return args;
        }
        var m = calls.findDeconstruct(t, n);
        if (m == null) {
            a.error(at, "error CS1061: '" + CsAttr.show(t) + "' does not contain a definition for 'Deconstruct' and no accessible extension method 'Deconstruct' accepting a first argument of type '"
                + CsAttr.show(t) + "' could be found (are you missing a using directive or an assembly reference?)");
            return null;
        }
        var map = Types.siteBindings(t);
        var out = new ArrayList<Type>();
        for (var p : m.params) out.add(Types.subst(p, map));
        return out;
    }

    void deconstructDecl(Ast.Deconstruct d, Scope scope) {
        var vt = attrib(d.init, null, scope);
        deconstructPattern(d.pattern, vt, scope, d);
    }

    void deconstructPattern(Ast.Pattern pat, Type vt, Scope scope, Ast.Node at) {
        pat.type = vt;
        if (!(pat instanceof Ast.RecordPat rp)) {
            if (pat instanceof Ast.VarPat vp) {
                var local = a.stmts.declare(vp.name, vt, vp, scope);
                local.assignments = 1;
                vp.sym = local;
            } else if (pat instanceof Ast.TypePat tp && tp.name != null) {
                var t = a.resolveType(tp.typeNode, a.stmts.typeCtx(scope));
                tp.type = t;
                if (!vt.isUnknown() && !implicitConv(vt, t, null)) a.error(tp, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(vt) + "' to '" + CsAttr.show(t) + "'");
                var local = a.stmts.declare(tp.name, t, tp, scope);
                local.assignments = 1;
                tp.sym = local;
            }
            return;
        }
        var parts = deconstructTypes(vt, rp.subs.size(), at, scope);
        if (!a.isTuple(vt) && !vt.isUnknown()) rp.deconstruct = calls.findDeconstruct(vt, rp.subs.size());
        for (var i = 0; i < rp.subs.size(); i++) {
            var pt = parts == null || i >= parts.size() ? Type.UNKNOWN : parts.get(i);
            deconstructPattern(rp.subs.get(i), pt, scope, rp.subs.get(i));
        }
    }

    private Type cond(Ast.Cond c, @Nullable Type expected, Scope scope) {
        attribCond(c.cond, scope);
        var ts = new Scope(scope, scope.fn);
        ts.vars.putAll(bindings(c.cond, true));
        var fs = new Scope(scope, scope.fn);
        fs.vars.putAll(bindings(c.cond, false));
        var at = attrib(c.a, expected, ts);
        var bt = attrib(c.b, expected, fs);
        if (c.cond.constant instanceof Boolean cv && c.a.constant != null && c.b.constant != null && Type.same(at, bt)) c.constant = cv ? c.a.constant : c.b.constant;
        if (at.isUnknown() && !(c.a instanceof Ast.ThrowExpr)) return bt;
        if (bt.isUnknown() && !(c.b instanceof Ast.ThrowExpr)) return at;
        if (c.a instanceof Ast.ThrowExpr) return bt;
        if (c.b instanceof Ast.ThrowExpr) return at;
        if (Type.same(at, bt)) return at;
        if (implicitConv(at, bt, c.a) && !implicitConv(bt, at, c.b)) {
            checkConversion(c.a, at, bt);
            return bt;
        }
        if (implicitConv(bt, at, c.b) && !implicitConv(at, bt, c.a)) {
            checkConversion(c.b, bt, at);
            return at;
        }
        if (implicitConv(at, bt, c.a) && implicitConv(bt, at, c.b)) {
            var p = promote(at, bt);
            if (p != null) {
                checkConversion(c.a, at, p);
                checkConversion(c.b, bt, p);
                return p;
            }
            return at;
        }
        if (expected != null && !expected.isUnknown() && implicitConv(at, expected, c.a) && implicitConv(bt, expected, c.b)) {
            checkConversion(c.a, at, expected);
            checkConversion(c.b, bt, expected);
            return expected;
        }
        a.error(c, "error CS0173: Type of conditional expression cannot be determined because there is no implicit conversion between '" + CsAttr.show(at) + "' and '" + CsAttr.show(bt) + "'");
        return Type.UNKNOWN;
    }

    private Type cast(Ast.Cast c, Scope scope) {
        var t = a.resolveType(c.typeNode, a.stmts.typeCtx(scope));
        var et = attrib(c.expr, t, scope);
        if (t.isUnknown() || et.isUnknown()) return t;
        if (c.expr instanceof Ast.Lambda) return t;
        if (!explicitConv(et, t)) {
            a.error(c, "error CS0030: Cannot convert type '" + CsAttr.show(et) + "' to '" + CsAttr.show(t) + "'");
            return t;
        }
        var user = userConversionNeeded(et, t, c.expr);
        if (user == null && !implicitConv(et, t, null)) user = userConversion(et, t, true);
        if (user != null && !(et instanceof Type.Prim && t instanceof Type.Prim)) c.operator = user;
        if (c.expr.constant != null && (t instanceof Type.Prim || a.isString(t))) {
            var v = convertConstant(c.expr.constant, t);
            if (v != null && checkedDepth > 0 || v != null && c.expr.constant != null && !fitsWithoutLoss(c.expr.constant, t) && !inUnchecked(c)) {
                if (!fitsWithoutLoss(c.expr.constant, t) && isIntegral(t)) {
                    a.error(c, "error CS0221: Constant value '" + constDisplay(c.expr.constant) + "' cannot be converted to a '" + CsAttr.show(t) + "' (use 'unchecked' syntax to override)");
                }
            }
            c.constant = v;
        }
        return t;
    }

    private boolean inUnchecked(Ast.Cast c) {
        return uncheckedDepth > 0;
    }

    int uncheckedDepth;

    private boolean fitsWithoutLoss(Object v, Type t) {
        if (!isIntegral(t)) return true;
        if (v instanceof Double || v instanceof Float) {
            var d = ((Number) v).doubleValue();
            return !Double.isNaN(d) && !Double.isInfinite(d) && constantFits(Math.round(Math.floor(d)) == (long) d ? (Object) (long) d : (Object) (long) d, t.tag()) && d == Math.floor(d) || constantFits((long) d, t.tag());
        }
        if (v instanceof BigDecimal) return true;
        return constantFits(v instanceof Character ch ? (Object) (long) ch : v, t.tag());
    }

    private Type asExpr(Ast.As as, Scope scope) {
        var et = attrib(as.expr, null, scope);
        var t = a.resolveType(as.typeNode, a.stmts.typeCtx(scope));
        if (t.isUnknown() || et.isUnknown()) return t;
        if (a.isValueType(t) && !a.isNullable(t)) {
            a.error(as, "error CS0077: The as operator must be used with a reference type or nullable type ('" + CsAttr.show(t) + "' is a non-nullable value type)");
            return t;
        }
        if (!explicitConv(et, t)) {
            a.error(as, "error CS0039: Cannot convert type '" + CsAttr.show(et) + "' to '" + CsAttr.show(t) + "' via a reference conversion, boxing conversion, unboxing conversion, wrapping conversion, or null type conversion");
        }
        return t;
    }

    private Type isPattern(Ast.IsPattern ip, Scope scope) {
        var et = attrib(ip.expr, null, scope);
        var bindings = new LinkedHashMap<String, LocalSym>();
        pattern(ip.pattern, et, scope, bindings);
        if (ip.pattern instanceof Ast.NotPat) {
            falseBindings.put(ip, notBindings(ip.pattern, bindings));
        } else {
            trueBindings.put(ip, bindings);
        }
        return Type.BOOLEAN;
    }

    private Map<String, LocalSym> notBindings(Ast.Pattern p, Map<String, LocalSym> all) {
        return all;
    }

    Map<String, LocalSym> bindings(Expr e, boolean whenTrue) {
        if (e instanceof Ast.Unary u && u.op.equals("!")) return bindings(u.operand, !whenTrue);
        var m = whenTrue ? trueBindings.get(e) : falseBindings.get(e);
        return m == null ? Map.of() : m;
    }

    void pattern(Ast.Pattern pat, Type matched, Scope scope, Map<String, LocalSym> out) {
        matched = Type.resolve(matched);
        pat.type = matched;
        if (pat instanceof Ast.DiscardPat) return;
        if (pat instanceof Ast.VarPat vp) {
            var local = a.stmts.declare(vp.name, matched, vp, scope);
            local.assignments = 1;
            vp.sym = local;
            out.put(vp.name, local);
            return;
        }
        if (pat instanceof Ast.TypePat tp) {
            var t = a.resolveType(tp.typeNode, a.stmts.typeCtx(scope));
            tp.type = t;
            if (!t.isUnknown() && !matched.isUnknown() && !explicitConv(matched, t)) {
                a.error(tp, "error CS8121: An expression of type '" + CsAttr.show(matched) + "' cannot be handled by a pattern of type '" + CsAttr.show(t) + "'.");
            }
            if (tp.name != null) {
                var local = a.stmts.declare(tp.name, t, tp, scope);
                local.assignments = 1;
                tp.sym = local;
                out.put(tp.name, local);
            }
            return;
        }
        if (pat instanceof Ast.ConstPat cp) {
            var typeName = calls.typeOfName(cp.value, scope);
            if (typeName != null) {
                var tp = new Ast.TypePat(new Ast.VarTypeNode(), null);
                cp.value.type = typeName;
                cp.type = typeName;
                pat.type = typeName;
                constTypes.put(cp, typeName);
                return;
            }
            var vt = attrib(cp.value, matched.isUnknown() ? null : a.isNullable(matched) ? a.nullableInner(matched) : matched, scope);
            if (cp.value.constant == null && !(cp.value instanceof Ast.Literal lit && lit.kind == Ast.Literal.NULL) && !vt.isUnknown()) {
                a.error(cp.value, "error CS0150: A constant value is expected");
                return;
            }
            if (!matched.isUnknown() && !vt.isUnknown()) {
                var target = a.isNullable(matched) ? a.nullableInner(matched) : matched;
                if (vt == Type.NULL) {
                    if (a.isValueType(matched) && !a.isNullable(matched) && !(matched instanceof TypeVar)) a.error(cp.value, "error CS0037: Cannot convert null to '" + CsAttr.show(matched) + "' because it is a non-nullable value type");
                } else if (!(a.isObject(target) || target instanceof TypeVar || target instanceof ClassType ct && ct.sym.isInterface()) && !implicitConv(vt, target, cp.value)) {
                    a.error(cp.value, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(vt) + "' to '" + CsAttr.show(target) + "'");
                } else if (!(a.isObject(target) || target instanceof TypeVar || target instanceof ClassType cls && cls.sym.isInterface())) {
                    checkConversion(cp.value, vt, target);
                }
            }
            return;
        }
        if (pat instanceof Ast.RelPat rp) {
            var target = a.isNullable(matched) ? a.nullableInner(matched) : matched;
            var vt = attrib(rp.value, a.isObject(target) ? null : target, scope);
            if (rp.value.constant == null && !vt.isUnknown()) a.error(rp.value, "error CS0150: A constant value is expected");
            if (!target.isUnknown() && !vt.isUnknown() && !a.isObject(target) && !implicitConv(vt, target, rp.value)) {
                a.error(rp.value, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(vt) + "' to '" + CsAttr.show(target) + "'");
            } else if (!a.isObject(target)) {
                checkConversion(rp.value, vt, target);
            }
            return;
        }
        if (pat instanceof Ast.BinPat bp) {
            if (bp.and) {
                pattern(bp.left, matched, scope, out);
                var narrowed = bp.left instanceof Ast.TypePat ltp && !ltp.type.isUnknown() ? ltp.type : matched;
                pattern(bp.right, narrowed, scope, out);
            } else {
                var ignore = new LinkedHashMap<String, LocalSym>();
                pattern(bp.left, matched, scope, ignore);
                pattern(bp.right, matched, scope, ignore);
                if (!ignore.isEmpty()) a.error(bp, "error CS8780: A variable may not be declared within a 'not' or 'or' pattern.");
            }
            return;
        }
        if (pat instanceof Ast.NotPat np) {
            pattern(np.inner, matched, scope, out);
            return;
        }
        if (pat instanceof Ast.RecordPat rp) {
            var t = rp.typeNode == null ? matched : a.resolveType(rp.typeNode, a.stmts.typeCtx(scope));
            rp.type = t;
            List<Type> parts;
            if (a.isTuple(t) || t.isUnknown() || a.isObject(t) && rp.typeNode == null) {
                parts = a.isTuple(t) ? ((ClassType) Type.resolve(t)).args : null;
            } else {
                var m = calls.findDeconstruct(t, rp.subs.size());
                rp.deconstruct = m;
                if (m == null) {
                    a.error(rp, "error CS1061: '" + CsAttr.show(t) + "' does not contain a definition for 'Deconstruct' and no accessible extension method 'Deconstruct' accepting a first argument of type '"
                        + CsAttr.show(t) + "' could be found (are you missing a using directive or an assembly reference?)");
                    parts = null;
                } else {
                    var map = Types.siteBindings(t);
                    parts = new ArrayList<>();
                    for (var p : m.params) parts.add(Types.subst(p, map));
                }
            }
            for (var i = 0; i < rp.subs.size(); i++) {
                var pt = parts == null || i >= parts.size() ? Type.UNKNOWN : parts.get(i);
                pattern(rp.subs.get(i), pt, scope, out);
            }
            if (rp.name != null) {
                var local = a.stmts.declare(rp.name, t, rp, scope);
                local.assignments = 1;
                rp.sym = local;
                out.put(rp.name, local);
            }
            return;
        }
        if (pat instanceof Ast.PropPat pp) {
            var t = pp.typeNode == null ? matched : a.resolveType(pp.typeNode, a.stmts.typeCtx(scope));
            pp.type = t;
            for (var i = 0; i < pp.paths.size(); i++) {
                var path = pp.paths.get(i);
                var cur = t;
                var members = new ArrayList<Object>();
                for (var name : path) {
                    var m = calls.memberForPattern(cur, name, pp);
                    if (m == null) {
                        cur = Type.UNKNOWN;
                        break;
                    }
                    members.add(m);
                    cur = m instanceof PropSym ps ? Types.subst(ps.type, Types.siteBindings(cur)) : m instanceof FieldSym fs ? Types.subst(fs.type, Types.siteBindings(cur)) : Type.INT;
                }
                pp.members.add(members);
                pattern(pp.subs.get(i), cur, scope, out);
            }
            if (pp.name != null) {
                var local = a.stmts.declare(pp.name, t, pp, scope);
                local.assignments = 1;
                pp.sym = local;
                out.put(pp.name, local);
            }
            return;
        }
        if (pat instanceof Ast.ListPat lp) {
            var elem = a.elementType(matched);
            if (elem == null) {
                if (!matched.isUnknown()) a.error(lp, "error CS8985: List patterns may not be used for a value of type '" + CsAttr.show(matched) + "'. No suitable 'Length' or 'Count' property was found.");
                elem = Type.UNKNOWN;
            }
            lp.elemType = elem;
            for (var sub : lp.elems) {
                if (sub instanceof Ast.SlicePat sp) {
                    if (sp.inner != null) pattern(sp.inner, matched, scope, out);
                } else {
                    pattern(sub, elem, scope, out);
                }
            }
            if (lp.name != null) {
                var local = a.stmts.declare(lp.name, matched, lp, scope);
                local.assignments = 1;
                lp.sym = local;
                out.put(lp.name, local);
            }
            return;
        }
        if (pat instanceof Ast.SlicePat sp) {
            if (sp.inner != null) pattern(sp.inner, matched, scope, out);
        }
    }

    final Map<Ast.ConstPat, Type> constTypes = new IdentityHashMap<>();

    private Type newArray(Ast.NewArray na, Scope scope) {
        if (na.elem == null) {
            if (na.init == null) return Type.UNKNOWN;
            Type best = null;
            for (var el : na.init.elems) {
                var t = attrib(el, null, scope);
                if (t == Type.NULL || t.isUnknown()) continue;
                if (best == null || implicitConv(best, t, null) && !implicitConv(t, best, el)) best = t;
            }
            if (best == null) {
                a.error(na, "error CS0826: No best type found for implicitly-typed array");
                return Type.UNKNOWN;
            }
            var at = new Type.ArrayType(best, na.rank);
            for (var el : na.init.elems) checkConversion(el, el.type, best);
            na.init.type = at;
            return at;
        }
        var elem = a.resolveType(na.elem, a.stmts.typeCtx(scope));
        for (var d : na.dims) attribAs(d, Type.INT, scope);
        Type t = elem;
        for (var i = 0; i < na.extraDims; i++) t = new Type.ArrayType(t, 1);
        var at = new Type.ArrayType(t, na.rank);
        if (na.init != null) arrayInit(na.init, at, scope);
        return at;
    }

    Type arrayInit(Ast.ArrayInit ai, Type t, Scope scope) {
        ai.type = t;
        if (!(Type.resolve(t) instanceof Type.ArrayType at)) return t;
        if (at.rank > 1) {
            var inner = at.rank == 2 ? at.elem : new Type.ArrayType(at.elem, at.rank - 1);
            for (var el : ai.elems) {
                if (el instanceof Ast.ArrayInit sub) {
                    if (at.rank == 2) {
                        sub.type = new Type.ArrayType(at.elem, 1);
                        for (var x : sub.elems) attribAs(x, at.elem, scope);
                    } else {
                        arrayInit(sub, inner, scope);
                    }
                } else {
                    a.error(el, "error CS0846: A nested array initializer is expected");
                }
            }
            return t;
        }
        for (var el : ai.elems) {
            if (el instanceof Ast.ArrayInit sub) {
                if (at.elem instanceof Type.ArrayType) arrayInit(sub, at.elem, scope);
                else a.error(sub, "error CS0623: Array initializers can only be used in a variable or field initializer. Try using a new expression instead.");
            } else {
                attribAs(el, at.elem, scope);
            }
        }
        return t;
    }

    private Type collectionExpr(Ast.CollectionExpr ce, @Nullable Type expected, Scope scope) {
        if (expected == null || expected.isUnknown()) {
            for (var el : ce.elems) attrib(el, null, scope);
            if (expected == null) a.error(ce, "error CS9176: There is no target type for the collection expression.");
            return Type.UNKNOWN;
        }
        var elem = a.elementType(expected);
        if (elem == null) {
            a.error(ce, "error CS9174: Cannot initialize type '" + CsAttr.show(expected) + "' with a collection expression because the type is not constructible.");
            return Type.UNKNOWN;
        }
        for (var i = 0; i < ce.elems.size(); i++) {
            var el = ce.elems.get(i);
            if (ce.spread.get(i)) {
                var st = attrib(el, null, scope);
                var se = a.elementType(st);
                if (se != null && !implicitConv(se, elem, null)) a.error(el, "error CS0029: Cannot implicitly convert type '" + CsAttr.show(se) + "' to '" + CsAttr.show(elem) + "'");
            } else {
                attribAs(el, elem, scope);
            }
        }
        return expected;
    }

    private Type interpolation(Ast.Interp in, Scope scope) {
        for (var p : in.parts) {
            if (p instanceof Ast.InterpHole h) {
                var t = attrib(h.expr, null, scope);
                if (t.isVoid()) a.error(h.expr, "error CS0029: Cannot implicitly convert type 'void' to 'object'");
                if (h.alignment != null) {
                    attribAs(h.alignment, Type.INT, scope);
                    if (h.alignment.constant == null) a.error(h.alignment, "error CS0150: A constant value is expected");
                }
            }
        }
        var sb = new StringBuilder();
        var allConst = true;
        for (var p : in.parts) {
            if (p instanceof String s) {
                sb.append(s);
            } else if (p instanceof Ast.InterpHole h && h.expr.constant instanceof String cs && h.alignment == null && h.format == null) {
                sb.append(cs);
            } else {
                allConst = false;
            }
        }
        if (allConst) in.constant = sb.toString();
        return new ClassType(a.stringSym, List.of());
    }

    private Type tuple(Ast.Tuple t, @Nullable Type expected, Scope scope) {
        var elems = new ArrayList<Type>();
        List<Type> want = expected != null && a.isTuple(expected) ? ((ClassType) Type.resolve(expected)).args : null;
        for (var i = 0; i < t.elems.size(); i++) {
            var el = t.elems.get(i);
            if (el instanceof Ast.DeclExpr) {
                elems.add(Type.UNKNOWN);
                continue;
            }
            var et = attrib(el, want != null && i < want.size() ? want.get(i) : null, scope);
            if (et == Type.NULL && want != null && i < want.size()) et = want.get(i);
            elems.add(et);
        }
        var tt = a.tupleType(elems);
        if (tt instanceof ClassType ct) {
            var names = new ArrayList<@Nullable String>();
            var any = false;
            for (var i = 0; i < t.elems.size(); i++) {
                var n = i < t.names.size() ? t.names.get(i) : null;
                if (n == null && t.elems.get(i) instanceof Ast.Name nm) n = nm.name;
                if (n == null && t.elems.get(i) instanceof Ast.Select s) n = s.name;
                if (n != null) any = true;
                names.add(n);
            }
            if (any) ct.names = names;
        }
        return tt;
    }

    private Type switchExpr(Ast.SwitchExpr se, @Nullable Type expected, Scope scope) {
        var st = attrib(se.selector, null, scope);
        var results = new ArrayList<Expr>();
        for (var c : se.cases) {
            var cs = new Scope(scope, scope.fn);
            var bindings = new LinkedHashMap<String, LocalSym>();
            for (var l : c.labels) {
                if (l instanceof Ast.Pattern p) pattern(p, st, cs, bindings);
            }
            cs.vars.putAll(bindings);
            if (c.guard != null) {
                attribCond(c.guard, cs);
                cs.vars.putAll(bindings(c.guard, true));
            }
            if (c.arrow instanceof Expr ae) {
                attrib(ae, expected, cs);
                results.add(ae);
            }
        }
        se.exhaustive = switchExhaustive(se, st);
        if (!se.exhaustive && !st.isUnknown()) {
            a.warning(se.selector, "warning CS8509: The switch expression does not handle all possible values of its input type (it is not exhaustive).");
        }
        Type best = null;
        for (var r : results) {
            if (r instanceof Ast.ThrowExpr) continue;
            var t = Type.resolve(r.type);
            if (t.isUnknown() || t == Type.NULL) continue;
            if (best == null) {
                best = t;
            } else if (!Type.same(best, t)) {
                if (implicitConv(best, t, null) && !implicitConv(t, best, r)) {
                    best = t;
                } else if (!implicitConv(t, best, r)) {
                    best = null;
                }
                if (best == null) break;
            }
        }
        if (best == null || expected != null && !expected.isUnknown() && !allConvert(results, best)) {
            if (expected != null && !expected.isUnknown()) {
                for (var r : results) {
                    if (!(r instanceof Ast.ThrowExpr)) checkConversion(r, r.type, expected);
                }
                return expected;
            }
            if (best == null) {
                a.error(se, "error CS8506: No best type was found for the switch expression.");
                return Type.UNKNOWN;
            }
        }
        for (var r : results) {
            if (!(r instanceof Ast.ThrowExpr)) checkConversion(r, r.type, best);
        }
        return best;
    }

    private boolean allConvert(List<Expr> results, Type t) {
        for (var r : results) {
            if (r instanceof Ast.ThrowExpr) continue;
            if (!implicitConv(r.type, t, r)) return false;
        }
        return true;
    }

    private boolean switchExhaustive(Ast.SwitchExpr se, Type st) {
        for (var c : se.cases) {
            if (c.guard != null) continue;
            for (var l : c.labels) {
                if (l instanceof Ast.DiscardPat || l instanceof Ast.VarPat) return true;
                if (l instanceof Ast.TypePat tp && !tp.type.isUnknown() && implicitConv(st, tp.type, null) && !a.isNullable(st)) return true;
            }
        }
        var names = new java.util.HashSet<String>();
        var bools = new java.util.HashSet<Boolean>();
        for (var c : se.cases) {
            if (c.guard != null) continue;
            for (var l : c.labels) {
                if (l instanceof Ast.ConstPat cp && cp.value instanceof Ast.Select s) names.add(s.name);
                if (l instanceof Ast.ConstPat cp && cp.value.constant instanceof Boolean b) bools.add(b);
            }
        }
        if (st.isPrim(Type.T_BOOLEAN) && bools.size() == 2) return true;
        var c = st.classSym();
        if (c != null && c.isEnum()) return names.containsAll(c.enumConstants);
        return false;
    }

    private Type await(Ast.Await aw, Scope scope) {
        var t = attrib(aw.expr, null, scope);
        var fn = scope.fn;
        if (!fn.isAsync && fn != a.stmts.topLevelFn && !(fn.isLambda && isAsyncLambda(fn))) {
            a.error(aw, "error CS4032: The 'await' operator can only be used within an async method. Consider marking this method with the 'async' modifier and changing its return type to 'Task'.");
        }
        var r = Type.resolve(t);
        if (r instanceof ClassType ct && (ct.sym.fullName.equals("System.Threading.Tasks.Task") || ct.sym.fullName.equals("System.Threading.Tasks.ValueTask"))) {
            return ct.args.isEmpty() ? Type.VOID : ct.args.get(0);
        }
        if (r instanceof ClassType ct2 && ct2.sym.fullName.equals("System.Threading.Tasks.YieldAwaitable")) return Type.VOID;
        if (!r.isUnknown()) {
            a.error(aw, "error CS1061: '" + CsAttr.show(r) + "' does not contain a definition for 'GetAwaiter' and no accessible extension method 'GetAwaiter' accepting a first argument of type '"
                + CsAttr.show(r) + "' could be found (are you missing a using directive or an assembly reference?)");
        }
        return Type.UNKNOWN;
    }

    private boolean isAsyncLambda(Fn fn) {
        return fn.isAsync;
    }

    private Type withExpr(Ast.With w, Scope scope) {
        var t = attrib(w.expr, null, scope);
        var c = t.classSym();
        if (c != null && !c.isRecord && !c.valueType && !a.isTuple(t)) {
            a.error(w, "error CS8858: The receiver type '" + CsAttr.show(t) + "' is not a valid record type and is not a struct type.");
            return t;
        }
        calls.initializer(w.init, t, scope, true);
        return t;
    }

    static String constString(Object c) {
        if (c instanceof Boolean b) return b ? "True" : "False";
        if (c instanceof Character ch) return String.valueOf(ch);
        if (c instanceof Double d) return CsFormat.doubleToString(d);
        if (c instanceof Float f) return CsFormat.floatToString(f);
        if (c instanceof BigDecimal bd) return bd.toPlainString();
        return String.valueOf(c);
    }

    @Nullable Object constantOf(Expr e, ClassSym enumClass) {
        var fn = new Fn(null, enumClass, true, null, Type.VOID, false);
        var scope = new Scope(null, fn);
        attrib(e, null, scope);
        var v = e.constant;
        if (v instanceof Character ch) return (int) ch;
        return v;
    }

    @Nullable Object convertConstant(Object v, Type t) {
        t = Type.resolve(t);
        if (a.isString(t)) return v instanceof String ? v : null;
        if (!(t instanceof Type.Prim p)) return null;
        if (v instanceof Boolean) return p.tag == Type.T_BOOLEAN ? v : null;
        if (v instanceof String) return null;
        if (v instanceof BigDecimal bd) {
            return switch (p.tag) {
                case Type.T_DOUBLE -> bd.doubleValue();
                case Type.T_FLOAT -> bd.floatValue();
                case Type.T_DECIMAL -> bd;
                default -> null;
            };
        }
        double d;
        long l;
        if (v instanceof Character ch) {
            l = ch;
            d = ch;
        } else if (v instanceof Integer i) {
            l = i;
            d = i;
        } else if (v instanceof Long x) {
            l = x;
            d = x;
        } else if (v instanceof Float f) {
            d = f;
            l = (long) (float) f;
        } else if (v instanceof Double x) {
            d = x;
            l = (long) (double) x;
        } else {
            return null;
        }
        var floating = v instanceof Float || v instanceof Double;
        return switch (p.tag) {
            case Type.T_BYTE -> (int) (byte) (floating ? (long) d : l);
            case Type.T_UBYTE -> (int) ((floating ? (long) d : l) & 0xFF);
            case Type.T_SHORT -> (int) (short) (floating ? (long) d : l);
            case Type.T_USHORT -> (int) ((floating ? (long) d : l) & 0xFFFF);
            case Type.T_CHAR -> (char) (floating ? (long) d : l);
            case Type.T_INT -> (int) (floating ? (long) d : l);
            case Type.T_UINT -> (floating ? (long) d : l) & 0xFFFFFFFFL;
            case Type.T_LONG, Type.T_ULONG -> floating ? (long) d : l;
            case Type.T_FLOAT -> v instanceof Long && p.tag == Type.T_FLOAT ? (float) l : (float) d;
            case Type.T_DOUBLE -> v instanceof Long ? (double) l : d;
            case Type.T_DECIMAL -> floating ? new BigDecimal(String.valueOf(d)) : BigDecimal.valueOf(l);
            default -> null;
        };
    }

    private void fold(Ast.Binary b) {
        var l = b.left.constant;
        var r = b.right.constant;
        if (l == null || r == null) return;
        var t = Type.resolve(b.opType);
        var op = b.op;
        try {
            if (l instanceof String || r instanceof String) {
                if (op.equals("==")) b.constant = l.equals(r);
                if (op.equals("!=")) b.constant = !l.equals(r);
                return;
            }
            if (l instanceof Boolean x && r instanceof Boolean y) {
                b.constant = switch (op) {
                    case "==" -> x.booleanValue() == y.booleanValue();
                    case "!=" -> x.booleanValue() != y.booleanValue();
                    default -> null;
                };
                return;
            }
            if (!(t instanceof Type.Prim p) || p.tag == Type.T_DECIMAL) return;
            var lv = convertConstant(l, p);
            var rv = convertConstant(r, p);
            if (lv == null || rv == null) return;
            Object res;
            switch (p.tag) {
                case Type.T_INT -> {
                    int x = (Integer) lv, y = (Integer) rv;
                    res = switch (op) {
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
                    if (checkedDepth > 0 || isConstantOverflowCheck()) {
                        long exact = switch (op) {
                            case "+" -> (long) x + y;
                            case "-" -> (long) x - y;
                            case "*" -> (long) x * y;
                            default -> res instanceof Integer ri ? ri : 0;
                        };
                        if ((op.equals("+") || op.equals("-") || op.equals("*")) && exact != (int) exact && uncheckedDepth == 0) {
                            a.errorAt(b.line, b.col, b.col + 1, "error CS0220: The operation overflows at compile time in checked mode");
                        }
                    }
                }
                case Type.T_UINT -> {
                    long x = (Long) lv, y = (Long) rv;
                    res = switch (op) {
                        case "+" -> (x + y) & 0xFFFFFFFFL;
                        case "-" -> (x - y) & 0xFFFFFFFFL;
                        case "*" -> (x * y) & 0xFFFFFFFFL;
                        case "/" -> y == 0 ? null : x / y;
                        case "%" -> y == 0 ? null : x % y;
                        case "<" -> x < y;
                        case ">" -> x > y;
                        case "<=" -> x <= y;
                        case ">=" -> x >= y;
                        case "==" -> x == y;
                        case "!=" -> x != y;
                        default -> null;
                    };
                }
                case Type.T_LONG -> {
                    long x = (Long) lv, y = (Long) rv;
                    res = switch (op) {
                        case "+" -> x + y;
                        case "-" -> x - y;
                        case "*" -> x * y;
                        case "/" -> y == 0 ? null : x / y;
                        case "%" -> y == 0 ? null : x % y;
                        case "&" -> x & y;
                        case "|" -> x | y;
                        case "^" -> x ^ y;
                        case "<" -> x < y;
                        case ">" -> x > y;
                        case "<=" -> x <= y;
                        case ">=" -> x >= y;
                        case "==" -> x == y;
                        case "!=" -> x != y;
                        default -> null;
                    };
                }
                case Type.T_DOUBLE, Type.T_FLOAT -> {
                    double x = ((Number) lv).doubleValue(), y = ((Number) rv).doubleValue();
                    Object r2 = switch (op) {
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
                    if (r2 instanceof Double dd && p.tag == Type.T_FLOAT) r2 = (float) (double) dd;
                    res = r2;
                }
                case Type.T_BOOLEAN -> res = null;
                default -> res = null;
            }
            b.constant = res;
        } catch (ClassCastException | ArithmeticException e) {
            b.constant = null;
        }
    }

    private boolean isConstantOverflowCheck() {
        return uncheckedDepth == 0;
    }

    @Nullable Object foldUnary(String op, Object v, Type t) {
        var cv = convertConstant(v, t);
        if (cv == null) return null;
        if (cv instanceof Integer i) return op.equals("-") ? -i : op.equals("~") ? ~i : i;
        if (cv instanceof Long l) {
            if (t.isPrim(Type.T_UINT)) return op.equals("~") ? ~l & 0xFFFFFFFFL : l;
            return op.equals("-") ? -l : op.equals("~") ? ~l : l;
        }
        if (cv instanceof Double d) return op.equals("-") ? -d : d;
        if (cv instanceof Float f) return op.equals("-") ? -f : f;
        return null;
    }

    void ctorInit(ClassSym c, Ast.CtorCall cc, Scope scope) {
        var target = cc.isSuper ? c.superclass == null ? null : c.superclass.classSym() : c;
        if (target == null) return;
        a.members(target);
        var site = cc.isSuper ? c.superclass : new ClassType(c, new ArrayList<>(c.typeParams));
        var r = calls.resolveCtor(target, site == null ? Type.UNKNOWN : site, cc.args, cc, scope, null);
        if (r != null) {
            cc.ctor = r.method;
            cc.ordered = r.ordered;
            cc.varargsCall = r.expanded;
        }
    }

    void baseArgs(ClassSym c, List<Ast.Arg> args, Scope scope) {
        var target = c.superclass == null ? null : c.superclass.classSym();
        if (target == null) return;
        a.members(target);
        var cd = c.decl;
        var fake = new Ast.CtorCall(true, null);
        fake.args.addAll(args);
        if (cd != null) {
            fake.line = cd.line;
            fake.col = cd.col;
        }
        var superType = c.superclass;
        if (superType == null) return;
        var r = calls.resolveCtor(target, superType, args, fake, scope, null);
        if (r != null) {
            baseCtors.put(c, r);
        }
    }

    final Map<ClassSym, CsCalls.Resolved> baseCtors = new HashMap<>();

    static String luaName(String n) {
        return Names.lua(n);
    }
}
