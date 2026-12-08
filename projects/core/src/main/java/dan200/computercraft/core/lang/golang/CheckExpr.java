// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.golang.Ast.Op;
import dan200.computercraft.core.lang.golang.Info.Mode;
import dan200.computercraft.core.lang.golang.Type.Basic;
import dan200.computercraft.core.lang.golang.Type.Kind;
import dan200.computercraft.core.lang.golang.Type.Named;
import dan200.computercraft.core.lang.golang.Type.TypeParam;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

abstract class CheckExpr extends CheckTypes {
    static final String INVALID_OP = "invalid operation: ";
    static final String INVALID_ARG = "invalid argument: ";

    boolean hasCallOrRecv;
    private boolean lenHadCall;
    final IdentityHashMap<Ast.CallExpr, Boolean> isPanic = new IdentityHashMap<>();

    CheckExpr(Info info, Obj.Pkg pkg, String src, List<Err> errors, String fileName, boolean library, Map<Named, List<Named>> instances) {
        super(info, pkg, src, errors, fileName, library, instances);
    }

    @Override
    void expr(Operand x, Ast.Expr e) {
        rawExpr(x, e, null, false);
        exclude(x, true, true);
        singleValue(x);
    }

    void exprWithHint(Operand x, Ast.Expr e, @Nullable Type hint) {
        rawExpr(x, e, hint, false);
        exclude(x, true, true);
        singleValue(x);
    }

    void exprOrType(Operand x, Ast.Expr e, boolean allowGeneric) {
        rawExpr(x, e, null, allowGeneric);
        if (x.mode == Mode.NOVALUE) {
            errorf(x, operandString(x) + " used as value");
            x.mode = Mode.INVALID;
        }
        singleValue(x);
    }

    List<Operand> multiExpr(Ast.Expr e, boolean allowCommaOk) {
        var x = new Operand();
        rawExpr(x, e, null, false);
        exclude(x, true, true);
        var list = new ArrayList<Operand>();
        if (x.mode != Mode.INVALID && x.type instanceof Type.Tuple t) {
            for (var v : t.vars) {
                var o = new Operand();
                o.mode = Mode.VALUE;
                o.expr = e;
                o.type = v.type();
                list.add(o);
            }
            return list;
        }
        if (allowCommaOk && (x.mode == Mode.MAPINDEX || x.mode == Mode.COMMAOK)) {
            var ok = new Operand();
            ok.mode = Mode.VALUE;
            ok.expr = e;
            ok.type = Universe.UNTYPED_BOOL;
            list.add(x);
            list.add(ok);
            return list;
        }
        list.add(x);
        return list;
    }

    private void exclude(Operand x, boolean noValue, boolean type) {
        if (x.mode == Mode.NOVALUE && noValue) {
            errorf(x, operandString(x) + " used as value");
            x.mode = Mode.INVALID;
        } else if (x.mode == Mode.BUILTIN) {
            errorf(x, operandString(x) + " must be called");
            x.mode = Mode.INVALID;
        } else if (x.mode == Mode.TYPEXPR && type) {
            errorf(x, operandString(x) + " is not an expression");
            x.mode = Mode.INVALID;
        }
    }

    void singleValue(Operand x) {
        if (x.mode == Mode.VALUE && x.type instanceof Type.Tuple t) {
            var e = x.expr;
            errorf(x, "multiple-value " + (e == null ? "" : expr(e)) + " (value of type " + typeString(t) + ") in single-value context");
            x.mode = Mode.INVALID;
        }
    }

    void rawExpr(Operand x, Ast.Expr e, @Nullable Type hint, boolean allowGeneric) {
        if (++depth > 400) {
            depth--;
            errorf(e, "expression too deeply nested");
            x.mode = Mode.INVALID;
            x.expr = e;
            return;
        }
        try {
            exprInternal(x, e, hint);
            if (!allowGeneric) nonGeneric(x);
            record(x);
        } finally {
            depth--;
        }
    }

    void nonGeneric(Operand x) {
        if (x.mode == Mode.INVALID || x.mode == Mode.NOVALUE) return;
        String what = null;
        if (x.type instanceof Named n && !n.typeParams.isEmpty() && n.typeArgs.isEmpty()) {
            what = "type";
        } else if (x.type instanceof Type.Signature s && !s.typeParams.isEmpty()) {
            what = "function";
        }
        if (what != null) {
            var e = x.expr;
            errorf(x, "cannot use generic " + what + " " + (e == null ? "" : expr(e)) + " without instantiation");
            x.mode = Mode.INVALID;
            x.type = Universe.INVALID;
        }
    }

    private void exprInternal(Operand x, Ast.Expr e, @Nullable Type hint) {
        x.mode = Mode.INVALID;
        x.type = Universe.INVALID;
        x.expr = e;
        x.val = Constant.UNKNOWN;

        if (e instanceof Ast.BadExpr) {
            return;
        } else if (e instanceof Ast.Name n) {
            ident(x, n, false);
        } else if (e instanceof Ast.DotsType) {
            errorf(e, "invalid use of '...'");
        } else if (e instanceof Ast.BasicLit lit) {
            if (lit.bad) return;
            var val = Constant.fromLiteral(lit);
            if (val.isUnknown()) {
                errorf(e, "malformed constant: " + lit.value);
                return;
            }
            x.mode = Mode.CONSTANT;
            x.val = val;
            x.type = switch (lit.kind) {
                case INT -> Universe.UNTYPED_INT;
                case FLOAT -> Universe.UNTYPED_FLOAT;
                case IMAG -> Universe.UNTYPED_COMPLEX;
                case RUNE -> Universe.UNTYPED_RUNE;
                case STRING -> Universe.UNTYPED_STRING;
            };
            if (val.kind == Constant.Kind.INT && val.num.bitLength() > 512) {
                errorf(e, "constant overflow");
            }
        } else if (e instanceof Ast.FuncLit lit) {
            var sig = funcType(lit.type, null, List.of(), lit);
            var savedIota = iota;
            funcBody(lit, "<function literal>", sig, lit.body);
            iota = savedIota;
            x.mode = Mode.VALUE;
            x.type = sig;
        } else if (e instanceof Ast.CompositeLit lit) {
            compositeLit(x, lit, hint);
        } else if (e instanceof Ast.ParenExpr p) {
            rawExpr(x, p.x, null, false);
            x.expr = e;
            if (x.mode != Mode.INVALID && Predicates.isUntyped(x.type)) {
                var u = untyped.get(p.x);
                untyped.put(e, new Untyped(x.mode, x.type, x.val, u != null && u.lhs));
            }
        } else if (e instanceof Ast.SelectorExpr sel) {
            selector(x, sel, false);
        } else if (e instanceof Ast.IndexExpr ix) {
            if (indexExpr(x, ix)) {
                funcInst(x, ix);
            }
        } else if (e instanceof Ast.SliceExpr s) {
            sliceExpr(x, s);
        } else if (e instanceof Ast.AssertExpr as) {
            expr(x, as.x);
            if (x.mode == Mode.INVALID) return;
            if (x.type instanceof TypeParam) {
                errorf(x, INVALID_OP + "cannot use type assertion on type parameter value " + operandString(x));
                x.mode = Mode.INVALID;
                return;
            }
            if (!(x.type.under() instanceof Type.Interface)) {
                errorf(x, INVALID_OP + operandString(x) + " is not an interface");
                x.mode = Mode.INVALID;
                return;
            }
            var t = varType(as.type);
            if (t == Universe.INVALID) {
                x.mode = Mode.INVALID;
                return;
            }
            typeAssertion(as, x, t, false);
            x.mode = Mode.COMMAOK;
            x.type = t;
            x.expr = e;
        } else if (e instanceof Ast.TypeSwitchGuard g) {
            errorf(e, "use of .(type) outside type switch");
            expr(x, g.x);
            x.mode = Mode.INVALID;
        } else if (e instanceof Ast.CallExpr call) {
            callExpr(x, call);
        } else if (e instanceof Ast.ListExpr) {
            errorf(e, "unexpected list of expressions");
        } else if (e instanceof Ast.Operation op) {
            if (op.y == null) {
                if (op.op == Op.MUL) {
                    exprOrType(x, op.x, false);
                    switch (x.mode) {
                        case INVALID -> {
                            return;
                        }
                        case TYPEXPR -> {
                            x.type = new Type.Pointer(x.type);
                            x.expr = e;
                            return;
                        }
                        default -> {
                            var u = Predicates.coreType(x.type);
                            if (!(u instanceof Type.Pointer p)) {
                                if (x.isNil()) {
                                    errorf(x, INVALID_OP + "cannot indirect nil");
                                } else {
                                    errorf(x, INVALID_OP + "cannot indirect " + operandString(x));
                                }
                                x.mode = Mode.INVALID;
                                return;
                            }
                            x.mode = Mode.VARIABLE;
                            x.type = p.elem;
                        }
                    }
                } else {
                    unary(x, op);
                }
            } else {
                binary(x, op, op.x, op.y, op.op);
            }
            x.expr = e;
            return;
        } else if (e instanceof Ast.KeyValueExpr) {
            errorf(e, "no key:value expected");
        } else if (e instanceof Ast.ArrayType || e instanceof Ast.SliceType || e instanceof Ast.StructType || e instanceof Ast.FuncType
            || e instanceof Ast.InterfaceType || e instanceof Ast.MapType || e instanceof Ast.ChanType) {
            x.mode = Mode.TYPEXPR;
            x.type = typExpr(e);
        } else {
            errorf(e, "invalid expression");
        }
        x.expr = e;
    }

    private record Implicit(@Nullable Type type, @Nullable Constant val, int code) {
    }

    private static final int CODE_INVALID = 1;
    private static final int CODE_TRUNCATED = 2;
    private static final int CODE_OVERFLOW = 3;

    private Implicit implicitTypeAndValue(Operand x, Type target) {
        if (x.mode == Mode.INVALID || Predicates.isTyped(x.type) || target == Universe.INVALID) {
            return new Implicit(x.type, null, 0);
        }
        if (Predicates.isUntyped(target)) {
            var m = maxType(x.type, target);
            if (m != null) return new Implicit(m, null, 0);
            return new Implicit(null, null, CODE_INVALID);
        }
        if (x.isNil()) {
            if (Predicates.hasNil(target)) return new Implicit(target, null, 0);
            return new Implicit(null, null, CODE_INVALID);
        }
        var u = target.under();
        if (target instanceof TypeParam tp) {
            var terms = Predicates.typeSet(tp.iface()).terms;
            if (terms == null || terms.isEmpty()) return new Implicit(null, null, CODE_INVALID);
            for (var t : terms) {
                var r = implicitTypeAndValue(x, t.type());
                if (r.type == null) return new Implicit(null, null, CODE_INVALID);
            }
            return new Implicit(target, null, 0);
        }
        if (u instanceof Basic b) {
            if (x.mode == Mode.CONSTANT) {
                var r = representation(x, b);
                if (r.code != 0) return r;
                return new Implicit(target, r.val, 0);
            }
            var xk = ((Basic) x.type).kind;
            switch (xk) {
                case UNTYPED_BOOL -> {
                    if (!Predicates.isBoolean(target)) return new Implicit(null, null, CODE_INVALID);
                }
                case UNTYPED_INT, UNTYPED_RUNE, UNTYPED_FLOAT, UNTYPED_COMPLEX -> {
                    if (!Predicates.isNumeric(target)) return new Implicit(null, null, CODE_INVALID);
                }
                case UNTYPED_STRING -> {
                    if (!Predicates.isString(target)) return new Implicit(null, null, CODE_INVALID);
                }
                default -> {
                    return new Implicit(null, null, CODE_INVALID);
                }
            }
            return new Implicit(target, null, 0);
        }
        if (u instanceof Type.Interface i) {
            if (!Predicates.typeSet(i).isAll()) return new Implicit(null, null, CODE_INVALID);
            return new Implicit(Universe.defaultType(x.type), null, 0);
        }
        return new Implicit(null, null, CODE_INVALID);
    }

    private static @Nullable Type maxType(Type x, Type y) {
        if (Predicates.isNumeric(x) && Predicates.isNumeric(y)) {
            var xk = ((Basic) x).kind;
            var yk = ((Basic) y).kind;
            return xk.ordinal() >= yk.ordinal() ? x : y;
        }
        if (Predicates.identical(x, y)) return x;
        return null;
    }

    private Implicit representation(Operand x, Basic typ) {
        var v = representable(x.val, typ);
        if (v == null) {
            if (Predicates.isNumeric(x.type) && typ.is(Type.IS_NUMERIC)) {
                if (!Predicates.isInteger(x.type) && typ.is(Type.IS_INTEGER)) return new Implicit(null, null, CODE_TRUNCATED);
                return new Implicit(null, null, CODE_OVERFLOW);
            }
            return new Implicit(null, null, CODE_INVALID);
        }
        return new Implicit(typ, v, 0);
    }

    static @Nullable Constant representable(Constant val, Basic typ) {
        if (val.isUnknown()) return val;
        if (typ.is(Type.IS_INTEGER)) {
            var v = val.toInt();
            if (v.kind != Constant.Kind.INT) return null;
            if (typ.kind == Kind.UNTYPED_INT || typ.kind == Kind.UNTYPED_RUNE) return v;
            var n = v.num;
            var bits = typ.bits();
            if (typ.is(Type.IS_UNSIGNED)) {
                if (n.signum() < 0 || n.bitLength() > bits) return null;
            } else {
                if (n.bitLength() > bits - 1) return null;
            }
            return v;
        }
        if (typ.is(Type.IS_FLOAT)) {
            if (!val.isNumeric()) return null;
            var f = val.toFloat();
            if (f.isUnknown()) return null;
            if (typ.kind == Kind.UNTYPED_FLOAT) return f;
            var r = f.roundFloat(typ.kind == Kind.FLOAT32 ? 32 : 64);
            return r.isUnknown() ? null : r;
        }
        if (typ.is(Type.IS_COMPLEX)) {
            if (!val.isNumeric()) return null;
            var c = val.toComplex();
            if (typ.kind == Kind.UNTYPED_COMPLEX) return c;
            var bits = typ.kind == Kind.COMPLEX64 ? 32 : 64;
            var re = c.real().roundFloat(bits);
            var im = c.imag().roundFloat(bits);
            if (re.isUnknown() || im.isUnknown()) return null;
            return Constant.ofComplex(re, im);
        }
        if (typ.is(Type.IS_STRING)) return val.kind == Constant.Kind.STRING ? val : null;
        if (typ.is(Type.IS_BOOLEAN)) return val.kind == Constant.Kind.BOOL ? val : null;
        return null;
    }

    void convertUntyped(Operand x, Type target) {
        var r = implicitTypeAndValue(x, target);
        if (r.code != 0 || r.type == null) {
            var t = target instanceof TypeParam ? target : target.under();
            invalidConversion(r.code, x, t);
            x.mode = Mode.INVALID;
            return;
        }
        if (r.val != null) {
            x.val = r.val;
            updateExprVal(x, r.val);
        }
        if (r.type != x.type) {
            x.type = r.type;
            var e = x.expr;
            if (e != null) updateExprType(e, r.type, false);
        }
    }

    private void updateExprVal(Operand x, Constant v) {
        var e = x.expr;
        if (e == null) return;
        var u = untyped.get(e);
        if (u != null) u.val = v;
    }

    private void invalidConversion(int code, Operand x, Type target) {
        var msg = switch (code) {
            case CODE_TRUNCATED -> operandString(x) + " truncated to " + typeString(target);
            case CODE_OVERFLOW -> operandString(x) + " overflows " + typeString(target);
            default -> "cannot convert " + operandString(x) + " to type " + typeString(target);
        };
        errorf(x, msg);
    }

    void representable(Operand x, Basic typ) {
        var r = representation(x, typ);
        if (r.code != 0) {
            invalidConversion(r.code, x, typ);
            x.mode = Mode.INVALID;
            return;
        }
        if (r.val != null) x.val = r.val;
    }

    @Override
    void updateExprType(Ast.Expr e, Type t, boolean fin) {
        updateExprType0(e, t, fin, 0);
    }

    private void updateExprType0(Ast.Expr e, Type t, boolean fin, int d) {
        if (d > 500) return;
        var old = untyped.get(e);
        if (old == null) return;
        if (e instanceof Ast.ParenExpr p) {
            updateExprType0(p.x, t, fin, d + 1);
        } else if (e instanceof Ast.Operation op) {
            if (op.y == null) {
                if (op.op != Op.MUL && old.val.isUnknown() && old.mode != Mode.CONSTANT) updateExprType0(op.x, t, fin, d + 1);
            } else if (old.mode != Mode.CONSTANT) {
                if (op.op == Op.SHL || op.op == Op.SHR) {
                    updateExprType0(op.x, t, fin, d + 1);
                } else if (!op.op.isComparison()) {
                    updateExprType0(op.x, t, fin, d + 1);
                    updateExprType0(op.y, t, fin, d + 1);
                }
            }
        }
        if (!fin && Predicates.isUntyped(t)) {
            if (t.under() instanceof Basic b) old.type = b;
            info.types.put(e, new Info.TV(old.mode, old.type, old.mode == Mode.CONSTANT ? old.val : null));
            return;
        }
        untyped.remove(e);
        if (old.lhs) {
            if (!Predicates.isInteger(t)) {
                errorf(e, INVALID_OP + "shifted operand " + expr(e) + " (type " + typeString(t) + ") must be integer");
                return;
            }
        }
        if (old.mode == Mode.CONSTANT) {
            var c = new Operand();
            c.mode = old.mode;
            c.expr = e;
            c.type = old.type;
            c.val = old.val;
            convertUntyped(c, t);
            if (c.mode == Mode.INVALID) return;
            old.val = c.val;
        }
        info.types.put(e, new Info.TV(old.mode, t, old.mode == Mode.CONSTANT ? old.val : null));
    }

    private boolean opAllowed(Op op, Type t, boolean unary) {
        if (unary) {
            return switch (op) {
                case ADD, SUB -> Predicates.isNumeric(t);
                case XOR -> Predicates.isInteger(t);
                case NOT -> Predicates.isBoolean(t);
                default -> false;
            };
        }
        return switch (op) {
            case ADD -> Predicates.allUnder(t, u -> u instanceof Basic b && (b.is(Type.IS_NUMERIC) || b.is(Type.IS_STRING)));
            case SUB, MUL, DIV -> Predicates.isNumeric(t);
            case REM, AND, OR, XOR, ANDNOT -> Predicates.isInteger(t);
            case ANDAND, OROR -> Predicates.isBoolean(t);
            default -> false;
        };
    }

    private boolean checkOp(Operand x, Op op, boolean unary) {
        if (!opAllowed(op, x.type, unary)) {
            errorf(x, INVALID_OP + "operator " + op.text + " not defined on " + operandString(x));
            return false;
        }
        return true;
    }

    private void unary(Operand x, Ast.Operation e) {
        expr(x, e.x);
        if (x.mode == Mode.INVALID) return;
        var op = e.op;
        switch (op) {
            case AND -> {
                var inner = e.x;
                while (inner instanceof Ast.ParenExpr p) inner = p.x;
                if (!(inner instanceof Ast.CompositeLit) && x.mode != Mode.VARIABLE) {
                    errorf(x, INVALID_OP + "cannot take address of " + operandString(x));
                    x.mode = Mode.INVALID;
                    return;
                }
                markAddressed(e.x);
                x.mode = Mode.VALUE;
                x.type = new Type.Pointer(x.type);
                return;
            }
            case RECV -> {
                var u = Predicates.coreType(x.type);
                if (u == null) {
                    errorf(x, INVALID_OP + "cannot receive from " + operandString(x) + " (no core type)");
                    x.mode = Mode.INVALID;
                    return;
                }
                if (!(u instanceof Type.Chan ch)) {
                    errorf(x, INVALID_OP + "cannot receive from non-channel " + operandString(x));
                    x.mode = Mode.INVALID;
                    return;
                }
                if (ch.dir == Type.SEND_ONLY) {
                    errorf(x, INVALID_OP + "cannot receive from send-only channel " + operandString(x));
                    x.mode = Mode.INVALID;
                    return;
                }
                x.mode = Mode.COMMAOK;
                x.type = ch.elem;
                hasCallOrRecv = true;
                return;
            }
            case TILDE -> {
                if (!Predicates.isInteger(x.type)) {
                    errorf(e, "cannot use ~ outside of interface or type constraint");
                } else {
                    errorf(e, "cannot use ~ outside of interface or type constraint (use ^ for bitwise complement)");
                }
                x.mode = Mode.INVALID;
                return;
            }
            default -> {
            }
        }
        if (!checkOp(x, op, true)) {
            x.mode = Mode.INVALID;
            return;
        }
        if (x.mode == Mode.CONSTANT) {
            if (x.val.isUnknown()) return;
            var prec = 0;
            if (Predicates.isUnsigned(x.type) && x.type.under() instanceof Basic b) prec = b.bits();
            x.val = Constant.unary(op, x.val, prec);
            x.expr = e;
            overflow(x, e);
            return;
        }
        x.mode = Mode.VALUE;
    }

    void markAddressed(Ast.Expr e) {
        while (true) {
            if (e instanceof Ast.ParenExpr p) {
                e = p.x;
            } else if (e instanceof Ast.SelectorExpr sel) {
                var s = info.selections.get(sel);
                if (s != null && s.indirect()) return;
                if (s != null && s.recv() instanceof Type.Pointer) return;
                e = sel.x;
            } else if (e instanceof Ast.IndexExpr ix) {
                var t = info.typeOf(ix.x).under();
                if (!(t instanceof Type.Array)) return;
                e = ix.x;
            } else {
                break;
            }
        }
        if (e instanceof Ast.Name n && info.objOf(n) instanceof Obj.Var v) v.addressed = true;
    }

    private static boolean isShift(Op op) {
        return op == Op.SHL || op == Op.SHR;
    }

    void binary(Operand x, Ast.@Nullable Expr e, Ast.Expr lhs, Ast.Expr rhs, Op op) {
        var y = new Operand();
        expr(x, lhs);
        expr(y, rhs);
        if (x.mode == Mode.INVALID) return;
        if (y.mode == Mode.INVALID) {
            x.mode = Mode.INVALID;
            x.expr = y.expr;
            return;
        }
        if (isShift(op)) {
            shift(x, y, e, op);
            return;
        }
        matchTypes(x, y);
        if (x.mode == Mode.INVALID) return;
        if (op.isComparison()) {
            comparison(x, y, op, false);
            return;
        }
        if (!Predicates.identical(x.type, y.type)) {
            if (x.type != Universe.INVALID && y.type != Universe.INVALID) {
                if (e != null) {
                    errorf(x, INVALID_OP + expr(e) + " (mismatched types " + typeString(x.type) + " and " + typeString(y.type) + ")");
                } else {
                    errorf(x, INVALID_OP + expr(lhs) + " " + op.text + "= " + expr(rhs) + " (mismatched types " + typeString(x.type) + " and " + typeString(y.type) + ")");
                }
            }
            x.mode = Mode.INVALID;
            return;
        }
        if (!checkOp(x, op, false)) {
            x.mode = Mode.INVALID;
            return;
        }
        if (op == Op.DIV || op == Op.REM) {
            if ((x.mode == Mode.CONSTANT || Predicates.isInteger(x.type)) && y.mode == Mode.CONSTANT && y.val.sign() == 0) {
                errorf(y, INVALID_OP + "division by zero");
                x.mode = Mode.INVALID;
                return;
            }
        }
        if (x.mode == Mode.CONSTANT && y.mode == Mode.CONSTANT) {
            if (x.val.isUnknown() || y.val.isUnknown()) {
                x.val = Constant.UNKNOWN;
                return;
            }
            var intDiv = op == Op.DIV && Predicates.isInteger(x.type);
            var a = x.val;
            var b = y.val;
            if (!intDiv && op == Op.DIV && a.kind == Constant.Kind.INT && b.kind == Constant.Kind.INT) {
                a = a.toFloat();
            }
            x.val = Constant.binary(op, a, b, intDiv);
            x.expr = e;
            if (e != null) overflow(x, e);
            return;
        }
        x.mode = Mode.VALUE;
    }

    private void overflow(Operand x, Ast.Expr at) {
        if (x.val.isUnknown()) {
            errorf(at, "constant result is not representable");
            return;
        }
        if (Predicates.isTyped(x.type)) {
            if (x.type.under() instanceof Basic b) representable(x, b);
            return;
        }
        if (x.val.kind == Constant.Kind.INT && x.val.num.bitLength() > 512) {
            var opName = "";
            if (at instanceof Ast.Operation op) {
                opName = switch (op.op) {
                    case ADD -> "addition ";
                    case SUB -> "subtraction ";
                    case XOR -> op.y == null ? "bitwise complement " : "bitwise XOR ";
                    case MUL -> "multiplication ";
                    case SHL -> "shift ";
                    default -> "";
                };
            }
            error(at.pos, at.pos + 1, "constant " + opName + "overflow");
            x.val = Constant.UNKNOWN;
        }
    }

    void matchTypes(Operand x, Operand y) {
        if (mayConvert(x, y)) {
            convertUntyped(x, y.type);
            if (x.mode == Mode.INVALID) return;
            convertUntyped(y, x.type);
            if (y.mode == Mode.INVALID) x.mode = Mode.INVALID;
        }
    }

    private static boolean isNonTypeParamInterface(Type t) {
        return !(t instanceof TypeParam) && t.under() instanceof Type.Interface;
    }

    private boolean mayConvert(Operand x, Operand y) {
        if (Predicates.isTyped(x.type) && Predicates.isTyped(y.type)) return false;
        if (isNonTypeParamInterface(x.type) || isNonTypeParamInterface(y.type)) return true;
        if (Predicates.isBoolean(x.type) != Predicates.isBoolean(y.type)) return false;
        if (Predicates.isString(x.type) != Predicates.isString(y.type)) return false;
        if (x.isNil()) return Predicates.hasNil(y.type);
        if (y.isNil()) return Predicates.hasNil(x.type);
        if (x.type.under() instanceof Type.Pointer || y.type.under() instanceof Type.Pointer) return false;
        return true;
    }

    void comparison(Operand x, Operand y, Op op, boolean switchCase) {
        if (x.type == Universe.INVALID || y.type == Universe.INVALID) {
            x.mode = Mode.INVALID;
            return;
        }
        if (switchCase) op = Op.EQL;
        var errOp = x;
        var cause = "";
        var ok = assignableTo(x, y.type, null) || assignableTo(y, x.type, null);
        if (!ok) {
            errOp = y;
            cause = "mismatched types " + typeString(x.type) + " and " + typeString(y.type);
        } else if (op == Op.EQL || op == Op.NEQ) {
            if (x.isNil() || y.isNil()) {
                var t = x.isNil() ? y.type : x.type;
                if (!Predicates.hasNil(t)) {
                    errOp = y;
                    ok = false;
                }
            } else if (!Predicates.comparable(x.type)) {
                errOp = x;
                cause = incomparableCause(x.type);
                ok = false;
            } else if (!Predicates.comparable(y.type)) {
                errOp = y;
                cause = incomparableCause(y.type);
                ok = false;
            }
        } else {
            if (!Predicates.isOrdered(x.type)) {
                errOp = x;
                ok = false;
            } else if (!Predicates.isOrdered(y.type)) {
                errOp = y;
                ok = false;
            }
        }
        if (ok) {
            if (x.mode == Mode.CONSTANT && y.mode == Mode.CONSTANT) {
                x.val = Constant.ofBool(Constant.compare(op, x.val, y.val));
            } else {
                x.mode = Mode.VALUE;
                var xe = x.expr;
                var ye = y.expr;
                if (xe != null) updateExprType(xe, Universe.defaultType(x.type), true);
                if (ye != null) updateExprType(ye, Universe.defaultType(y.type), true);
            }
            x.type = Universe.UNTYPED_BOOL;
            return;
        }
        if (cause.isEmpty()) {
            if (x.type instanceof TypeParam || y.type instanceof TypeParam) {
                if (!(x.type instanceof TypeParam)) errOp = y;
                cause = "type parameter " + typeString(errOp.type) + " is not comparable with " + op.text;
            } else {
                cause = "operator " + op.text + " not defined on " + kindString(errOp.type);
            }
        }
        var xe = x.expr;
        var ye = y.expr;
        if (switchCase) {
            errorf(x, "invalid case " + (xe == null ? "" : expr(xe)) + " in switch on " + (ye == null ? "" : expr(ye)) + " (" + cause + ")");
        } else {
            errorf(errOp, INVALID_OP + (xe == null ? "" : expr(xe)) + " " + op.text + " " + (ye == null ? "" : expr(ye)) + " (" + cause + ")");
        }
        x.mode = Mode.INVALID;
    }

    private String incomparableCause(Type t) {
        var u = t.under();
        if (u instanceof Type.Slice || u instanceof Type.Signature || u instanceof Type.MapT) {
            return kindString(t) + " can only be compared to nil";
        }
        var sb = new StringBuilder();
        Predicates.comparable(t, new IdentityHashMap<>(), sb);
        return sb.toString();
    }

    String kindString(Type t) {
        var u = t.under();
        if (u instanceof Type.Array) return "array";
        if (u instanceof Type.Slice) return "slice";
        if (u instanceof Type.Struct) return "struct";
        if (u instanceof Type.Pointer) return "pointer";
        if (u instanceof Type.Signature) return "func";
        if (u instanceof Type.Interface) return t instanceof TypeParam ? "type parameter " + typeString(t) : "interface";
        if (u instanceof Type.MapT) return "map";
        if (u instanceof Type.Chan) return "chan";
        return typeString(t);
    }

    private void shift(Operand x, Operand y, Ast.@Nullable Expr e, Op op) {
        Constant xval = null;
        if (x.mode == Mode.CONSTANT) xval = x.val.toInt();
        if (!(Predicates.isInteger(x.type) || (Predicates.isUntyped(x.type) && xval != null && xval.kind == Constant.Kind.INT))) {
            errorf(x, INVALID_OP + "shifted operand " + operandString(x) + " must be integer");
            x.mode = Mode.INVALID;
            return;
        }
        Constant yval = null;
        if (y.mode == Mode.CONSTANT) {
            yval = y.val.toInt();
            if (yval.kind == Constant.Kind.INT && yval.sign() < 0) {
                errorf(y, INVALID_OP + "negative shift count " + operandString(y));
                x.mode = Mode.INVALID;
                return;
            }
            if (Predicates.isUntyped(y.type)) {
                representable(y, Universe.UINT);
                if (y.mode == Mode.INVALID) {
                    x.mode = Mode.INVALID;
                    return;
                }
            }
        } else {
            if (!Predicates.isInteger(y.type) && Predicates.isUntyped(y.type)) {
                convertUntyped(y, Universe.UINT);
                if (y.mode == Mode.INVALID) {
                    x.mode = Mode.INVALID;
                    return;
                }
            } else if (!Predicates.isInteger(y.type)) {
                errorf(y, INVALID_OP + "shift count " + operandString(y) + " must be integer");
                x.mode = Mode.INVALID;
                return;
            }
        }
        if (x.mode == Mode.CONSTANT) {
            if (y.mode == Mode.CONSTANT && yval != null && xval != null) {
                if (x.val.isUnknown() || y.val.isUnknown()) {
                    x.val = Constant.UNKNOWN;
                    if (!Predicates.isInteger(x.type)) x.type = Universe.UNTYPED_INT;
                    return;
                }
                if (yval.kind != Constant.Kind.INT || yval.num.bitLength() > 31 || yval.num.intValue() > 1023 - 1 + 52) {
                    errorf(y, INVALID_OP + "invalid shift count " + operandString(y));
                    x.mode = Mode.INVALID;
                    return;
                }
                if (!Predicates.isInteger(x.type)) x.type = Universe.UNTYPED_INT;
                x.val = Constant.shift(op, xval, yval.num.longValue());
                x.expr = e;
                if (e != null) overflow(x, e);
                return;
            }
            if (Predicates.isUntyped(x.type)) {
                var xe = x.expr;
                if (xe != null) {
                    var u = untyped.get(xe);
                    if (u != null) {
                        untyped.put(xe, new Untyped(u.mode, u.type, u.val, true));
                    } else {
                        untyped.put(xe, new Untyped(x.mode, x.type, x.val, true));
                    }
                }
                x.mode = Mode.VALUE;
                return;
            }
        }
        if (!Predicates.isInteger(x.type)) {
            errorf(x, INVALID_OP + "shifted operand " + operandString(x) + " must be integer");
            x.mode = Mode.INVALID;
            return;
        }
        x.mode = Mode.VALUE;
    }

    static boolean hasName(Type t) {
        return t instanceof Basic || t instanceof Named || t instanceof TypeParam;
    }

    boolean assignableTo(Operand x, Type t, @Nullable StringBuilder cause) {
        if (x.mode == Mode.INVALID || t == Universe.INVALID) return true;
        if (x.isNil()) {
            if (t instanceof TypeParam tp) {
                var terms = Predicates.typeSet(tp.iface()).terms;
                if (terms == null || terms.isEmpty()) return false;
                for (var term : terms) {
                    if (!Predicates.hasNil(term.type())) return false;
                }
                return true;
            }
            return Predicates.hasNil(t);
        }
        var v = x.type;
        if (Predicates.identical(v, t)) return true;
        var vu = v.under();
        var tu = t.under();
        var vp = v instanceof TypeParam p ? p : null;
        var tp = t instanceof TypeParam p ? p : null;
        if (Predicates.isUntyped(vu)) {
            if (tp != null) {
                var terms = Predicates.typeSet(tp.iface()).terms;
                if (terms == null || terms.isEmpty()) return false;
                for (var term : terms) {
                    if (implicitTypeAndValue(x, term.type()).type == null) return false;
                }
                return true;
            }
            return implicitTypeAndValue(x, t).type != null;
        }
        if (Predicates.identical(vu, tu) && (!hasName(v) || !hasName(t)) && vp == null && tp == null) return true;
        if ((tu instanceof Type.Interface && tp == null) || isInterfacePtr(tu)) {
            if (implementsType(v, t, false, cause)) return true;
            if (vp == null) return false;
            if (cause != null) cause.setLength(0);
        }
        if (vu instanceof Type.Interface && vp == null) {
            if (implementsType(t, v, false, null)) {
                if (cause != null) {
                    cause.setLength(0);
                    cause.append("need type assertion");
                }
                return false;
            }
        }
        if (vu instanceof Type.Chan vc && vc.dir == Type.SEND_RECV) {
            if (tu instanceof Type.Chan tc && Predicates.identical(vc.elem, tc.elem)) {
                return !hasName(v) || !hasName(t);
            }
        }
        if (vp == null && tp == null) return false;
        if (!hasName(v) && tp != null) {
            var terms = Predicates.typeSet(tp.iface()).terms;
            if (terms == null || terms.isEmpty()) return false;
            for (var term : terms) {
                var o = x.copy();
                if (!assignableTo(o, term.type(), cause)) return false;
            }
            return true;
        }
        if (vp != null && !hasName(t)) {
            var terms = Predicates.typeSet(vp.iface()).terms;
            if (terms == null || terms.isEmpty()) return false;
            for (var term : terms) {
                var o = x.copy();
                o.type = term.type();
                if (!assignableTo(o, t, cause)) return false;
            }
            return true;
        }
        return false;
    }

    static boolean isInterfacePtr(Type t) {
        return t.under() instanceof Type.Pointer p && p.elem.under() instanceof Type.Interface && !(p.elem instanceof TypeParam);
    }

    void assignment(Operand x, @Nullable Type t, String context) {
        singleValue(x);
        switch (x.mode) {
            case INVALID -> {
                return;
            }
            case NILVALUE, CONSTANT, VARIABLE, MAPINDEX, VALUE, COMMAOK -> {
            }
            default -> {
                errorf(x, "cannot assign " + operandString(x) + " to " + (t == null ? "_" : typeString(t)) + " in " + context);
                x.mode = Mode.INVALID;
                return;
            }
        }
        if (Predicates.isUntyped(x.type)) {
            var target = t;
            if (x.isNil()) {
                if (t == null) {
                    errorf(x, "use of untyped nil in " + context);
                    x.mode = Mode.INVALID;
                    return;
                }
            } else if (t == null || isNonTypeParamInterface(t)) {
                target = Universe.defaultType(x.type);
            }
            if (target == null) target = Universe.defaultType(x.type);
            var r = implicitTypeAndValue(x, target);
            if (r.code != 0 || r.type == null) {
                var msg = "cannot use " + operandString(x) + " as " + typeString(target) + " value in " + context;
                if (r.code == CODE_TRUNCATED) msg += " (truncated)";
                if (r.code == CODE_OVERFLOW) msg += " (overflows)";
                errorf(x, msg);
                x.mode = Mode.INVALID;
                return;
            }
            if (r.val != null) {
                x.val = r.val;
                updateExprVal(x, r.val);
            }
            if (r.type != x.type) {
                x.type = r.type;
                var e = x.expr;
                if (e != null) updateExprType(e, r.type, false);
            }
        }
        if (x.type.under() instanceof Type.Signature sig && !sig.typeParams.isEmpty()) {
            var e = x.expr;
            errorf(x, "cannot use generic function " + (e == null ? "" : expr(e)) + " without instantiation in " + context);
            x.mode = Mode.INVALID;
            return;
        }
        if (t == null) return;
        var cause = new StringBuilder();
        if (!assignableTo(x, t, cause)) {
            if (cause.length() > 0) {
                errorf(x, "cannot use " + operandString(x) + " as " + typeString(t) + " value in " + context + ": " + cause);
            } else {
                errorf(x, "cannot use " + operandString(x) + " as " + typeString(t) + " value in " + context);
            }
            x.mode = Mode.INVALID;
        }
    }

    String funcString(Obj.Func f) {
        return f.name + TypeString.signature(f.sig(), pkg);
    }

    @Override
    boolean implementsType(Type v, Type t, boolean constraint, @Nullable StringBuilder cause) {
        var vu = v.under();
        var tu = t.under();
        if (vu == Universe.INVALID || tu == Universe.INVALID) return true;
        var verb = constraint ? "satisfy" : "implement";
        if (!(tu instanceof Type.Interface ti) || (t instanceof TypeParam && !constraint)) {
            if (cause != null) {
                var detail = isInterfacePtr(tu) ? "type " + typeString(t) + " is pointer to interface, not interface" : typeString(t) + " is not an interface";
                cause.append(typeString(v)).append(" does not ").append(verb).append(' ').append(typeString(t)).append(" (").append(detail).append(')');
            }
            return false;
        }
        var tset = Predicates.typeSet(ti);
        if (tset.isAll()) return true;
        Type.Interface vi = vu instanceof Type.Interface ii ? ii : null;
        if (vi != null && Predicates.typeSet(vi).isEmpty()) return true;
        if (tset.isEmpty()) {
            if (cause != null) cause.append("cannot ").append(verb).append(' ').append(typeString(t)).append(" (empty type set)");
            return false;
        }
        var mcause = new StringBuilder();
        if (missingMethod(v, ti, t, true, mcause) != null) {
            if (cause != null) cause.append(typeString(v)).append(" does not ").append(verb).append(' ').append(typeString(t)).append(' ').append(mcause);
            return false;
        }
        var terms = tset.terms;
        if (terms == null) return checkComparable(v, tset, verb, cause);
        if (vi != null) {
            var vterms = Predicates.typeSet(vi).terms;
            var subset = vterms != null;
            if (vterms != null) {
                for (var vt : vterms) {
                    var in = false;
                    for (var tt : terms) {
                        if (Predicates.termSubset(vt, tt)) {
                            in = true;
                            break;
                        }
                    }
                    if (!in) subset = false;
                }
            }
            if (!subset) {
                if (cause != null) cause.append(typeString(v)).append(" does not ").append(verb).append(' ').append(typeString(t));
                return false;
            }
            return checkComparable(v, tset, verb, cause);
        }
        Type alt = null;
        var included = false;
        for (var term : terms) {
            if (Predicates.termIncludes(term, v)) {
                included = true;
                break;
            }
            if (alt == null && !term.tilde() && Predicates.identical(term.type(), term.type().under())
                && Predicates.termIncludes(new Type.Term(true, term.type()), v)) {
                alt = term.type();
            }
        }
        if (!included) {
            if (cause != null) {
                String detail;
                if (alt != null) {
                    detail = "possibly missing ~ for " + typeString(alt) + " in " + typeString(t);
                } else {
                    var ts = new StringBuilder();
                    for (var i = 0; i < terms.size(); i++) {
                        if (i > 0) ts.append(" | ");
                        if (terms.get(i).tilde()) ts.append('~');
                        ts.append(typeString(terms.get(i).type()));
                    }
                    detail = typeString(v) + " missing in " + ts;
                }
                cause.append(typeString(v)).append(" does not ").append(verb).append(' ').append(typeString(t)).append(" (").append(detail).append(')');
            }
            return false;
        }
        return checkComparable(v, tset, verb, cause);
    }

    private boolean checkComparable(Type v, Predicates.TypeSet tset, String verb, @Nullable StringBuilder cause) {
        if (!tset.comparable) return true;
        if (Predicates.comparable(v)) return true;
        if (cause != null) cause.append(typeString(v)).append(" does not ").append(verb).append(" comparable");
        return false;
    }

    Obj.@Nullable Func missingMethod(Type v, Type.Interface ti, Type t, boolean isStatic, @Nullable StringBuilder cause) {
        var methods = Predicates.typeSet(ti).methods;
        if (methods.isEmpty()) return null;
        var state = 0;
        Obj.Func m = null;
        Obj.Func f = null;
        if (v.under() instanceof Type.Interface vi && !(v instanceof TypeParam)) {
            var vset = Predicates.typeSet(vi);
            for (var mm : methods) {
                m = mm;
                f = null;
                for (var o : vset.methods) {
                    if (o.name.equals(mm.name)) f = o;
                }
                if (f == null) {
                    if (!isStatic) continue;
                    state = 1;
                    break;
                }
                if (!Predicates.identical(f.type(), mm.type())) {
                    state = 4;
                    break;
                }
            }
        } else {
            for (var mm : methods) {
                m = mm;
                f = null;
                var r = Predicates.lookup(v, mm.pkg, mm.name, false);
                var obj = r.obj;
                if (obj instanceof Obj.Func fn && Predicates.ptrRecv(fn) && !r.indirect && !(v instanceof Type.Pointer)
                    && !(v instanceof TypeParam)) {
                    obj = null;
                    r.indirect = true;
                }
                if (obj == null) {
                    if (r.ambiguous) {
                        state = 5;
                    } else if (r.indirect) {
                        state = 6;
                    } else {
                        state = 1;
                        var alt = Predicates.lookup(v, mm.pkg, mm.name, true).obj;
                        if (alt instanceof Obj.Func af) {
                            f = af;
                            state = af.name.equals(mm.name) ? 3 : 2;
                        }
                    }
                    break;
                }
                if (!(obj instanceof Obj.Func fn)) {
                    state = 7;
                    break;
                }
                f = fn;
                if (fn.type == null) objDecl(fn);
                var ft = fn.type();
                if (!Predicates.identical(stripRecv(ft), stripRecv(mm.type()))) {
                    state = 4;
                    break;
                }
            }
        }
        if (state == 0 || m == null) return null;
        if (cause != null) {
            switch (state) {
                case 1 -> {
                    if (isInterfacePtr(v)) {
                        cause.append("(type ").append(typeString(v)).append(" is pointer to interface, not interface)");
                    } else if (isInterfacePtr(t)) {
                        cause.append("(type ").append(typeString(t)).append(" is pointer to interface, not interface)");
                    } else {
                        cause.append("(missing method ").append(m.name).append(')');
                    }
                }
                case 2 -> cause.append("(missing method ").append(m.name).append(")\n\t\thave ").append(f == null ? "" : funcString(f))
                    .append("\n\t\twant ").append(funcString(m));
                case 3 -> cause.append("(unexported method ").append(m.name).append(')');
                case 4 -> {
                    var fs = f == null ? "" : funcString(f);
                    var ms = funcString(m);
                    if (fs.equals(ms)) {
                        cause.append("(wrong type for method ").append(m.name).append(')');
                    } else {
                        cause.append("(wrong type for method ").append(m.name).append(")\n\t\thave ").append(fs).append("\n\t\twant ").append(ms);
                    }
                }
                case 5 -> cause.append("(ambiguous selector ").append(typeString(v)).append('.').append(m.name).append(')');
                case 6 -> cause.append("(method ").append(m.name).append(" has pointer receiver)");
                default -> cause.append('(').append(typeString(v)).append('.').append(m.name).append(" is a field, not a method)");
            }
        }
        return m;
    }

    private static Type stripRecv(Type t) {
        if (t instanceof Type.Signature s && s.recv != null) {
            var n = new Type.Signature(s.params, s.results, s.variadic);
            n.typeParams = s.typeParams;
            return n;
        }
        return t;
    }

    void typeAssertion(Ast.Expr e, Operand x, Type t, boolean typeSwitch) {
        if (Predicates.isInterface(t)) return;
        var cause = new StringBuilder();
        if (x.type.under() instanceof Type.Interface xi && missingMethod(t, xi, x.type, false, cause) != null) {
            if (typeSwitch) {
                errorf(e, "impossible type switch case: " + expr(e) + "\n\t" + operandString(x) + " cannot have dynamic type " + typeString(t) + " " + cause);
            } else {
                errorf(e, "impossible type assertion: " + expr(e) + "\n\t" + typeString(t) + " does not implement " + typeString(x.type) + " " + cause);
            }
        }
    }

    void selector(Operand x, Ast.SelectorExpr e, boolean wantType) {
        var sel = e.sel.value;
        if (e.x instanceof Ast.Name ident) {
            var obj = lookup(ident.value);
            if (obj instanceof Obj.PkgName pname) {
                recordUse(ident, pname);
                pname.used = true;
                var p = pname.imported;
                var exp = p.scope.lookupLocal(sel);
                if (exp == null) {
                    error(e.sel.pos, e.sel.pos + sel.length(), "undefined: " + expr(e));
                    x.mode = Mode.INVALID;
                    x.expr = e;
                    return;
                }
                if (!exp.exported()) {
                    error(e.sel.pos, e.sel.pos + sel.length(), "name " + sel + " not exported by package " + p.name);
                }
                recordUse(e.sel, exp);
                if (exp.type == null) objDecl(exp);
                if (exp instanceof Obj.Const c) {
                    x.mode = Mode.CONSTANT;
                    x.type = c.type();
                    x.val = c.value;
                } else if (exp instanceof Obj.TypeName) {
                    x.mode = Mode.TYPEXPR;
                    x.type = exp.type();
                } else if (exp instanceof Obj.Var) {
                    x.mode = Mode.VARIABLE;
                    x.type = exp.type();
                } else if (exp instanceof Obj.Func) {
                    x.mode = Mode.VALUE;
                    x.type = exp.type();
                } else {
                    x.mode = Mode.INVALID;
                }
                x.expr = e;
                return;
            }
        }
        exprOrType(x, e.x, false);
        switch (x.mode) {
            case TYPEXPR -> {
            }
            case BUILTIN -> {
                error(e.pos, e.pos + 1, "invalid use of " + operandString(x) + " in selector expression");
                x.mode = Mode.INVALID;
                x.expr = e;
                return;
            }
            case INVALID -> {
                x.expr = e;
                return;
            }
            default -> {
            }
        }
        if (wantType) {
            errorf(e.sel, expr(e) + " is not a type");
            x.mode = Mode.INVALID;
            x.expr = e;
            return;
        }
        var xtype = x.type;
        var r = Predicates.lookup(xtype, pkg, sel, false);
        var obj = r.obj;
        if (obj instanceof Obj.Func f && Predicates.ptrRecv(f) && !r.indirect && x.mode != Mode.VARIABLE
            && !(xtype instanceof Type.Pointer) && !(xtype.under() instanceof Type.Interface)) {
            obj = null;
            r.indirect = true;
        }
        if (obj == null) {
            if (xtype.under() == Universe.INVALID) {
                x.mode = Mode.INVALID;
                x.expr = e;
                return;
            }
            var xe = x.expr;
            var xs = xe == null ? "" : expr(xe);
            if (r.ambiguous) {
                errorf(e.sel, "ambiguous selector " + xs + "." + sel);
            } else if (r.indirect) {
                if (x.mode == Mode.TYPEXPR) {
                    errorf(e.sel, "invalid method expression " + xs + "." + sel + " (needs pointer receiver (*" + typeString(xtype) + ")." + sel + ")");
                } else {
                    errorf(e.sel, "cannot call pointer method " + sel + " on " + typeString(xtype));
                }
            } else {
                String why;
                if (isInterfacePtr(xtype)) {
                    why = "type " + typeString(xtype) + " is pointer to interface, not interface";
                } else {
                    var alt = Predicates.lookup(xtype, pkg, sel, true).obj;
                    why = lookupError(xtype, sel, alt, false);
                }
                errorf(e.sel, xs + "." + sel + " undefined (" + why + ")");
            }
            x.mode = Mode.INVALID;
            x.expr = e;
            return;
        }
        if (obj instanceof Obj.Func m && m.type == null) objDecl(m);
        if (x.mode == Mode.TYPEXPR) {
            if (!(obj instanceof Obj.Func m)) {
                var xe = x.expr;
                errorf(e.sel, (xe == null ? "" : expr(xe)) + "." + sel + " undefined (type " + typeString(xtype) + " has no method " + sel + ")");
                x.mode = Mode.INVALID;
                x.expr = e;
                return;
            }
            info.selections.put(e, new Info.Selection(Info.SelKind.METHOD_EXPR, xtype, m, r.index, r.indirect));
            var sig = m.sig();
            var params = new ArrayList<Obj.Var>();
            var recv = sig.recv;
            var name = "";
            if (!sig.params.vars.isEmpty() && !sig.params.vars.get(0).name.isEmpty()) name = recv == null || recv.name.isEmpty() ? "_" : recv.name;
            params.add(new Obj.Var(name, xtype, e.pos, pkg));
            params.addAll(sig.params.vars);
            var ns = new Type.Signature(new Type.Tuple(params), sig.results, sig.variadic);
            ns.typeParams = sig.typeParams;
            x.mode = Mode.VALUE;
            x.type = ns;
        } else if (obj instanceof Obj.Var v) {
            info.selections.put(e, new Info.Selection(Info.SelKind.FIELD, xtype, v, r.index, r.indirect));
            x.mode = x.mode == Mode.VARIABLE || r.indirect ? Mode.VARIABLE : Mode.VALUE;
            x.type = v.type();
        } else if (obj instanceof Obj.Func m) {
            info.selections.put(e, new Info.Selection(Info.SelKind.METHOD_VAL, xtype, m, r.index, r.indirect));
            if (Predicates.ptrRecv(m) && !r.indirect && !(xtype instanceof Type.Pointer)) markAddressed(e.x);
            x.mode = Mode.VALUE;
            var sig = m.sig();
            var ns = new Type.Signature(sig.params, sig.results, sig.variadic);
            ns.typeParams = sig.typeParams;
            x.type = ns;
        }
        x.expr = e;
    }

    String lookupError(Type typ, String sel, @Nullable Obj obj, boolean structLit) {
        var e = 1;
        var alt = "";
        if (obj != null) {
            alt = obj.name;
            if (obj.pkg == pkg) {
                e = 2;
            } else if (Obj.isExported(sel)) {
                if (Obj.isExported(alt)) {
                    e = 2;
                } else if (sel.substring(1).equals(alt.substring(1))) {
                    e = 3;
                }
            } else if (Obj.isExported(alt)) {
                if (sel.substring(1).equals(alt.substring(1))) e = 2;
            } else if (sel.equals(alt)) {
                e = 4;
            }
        }
        var ts = typeString(typ);
        if (structLit) {
            return switch (e) {
                case 2 -> "unknown field " + sel + " in struct literal of type " + ts + ", but does have " + alt;
                case 3 -> "unknown field " + sel + " in struct literal of type " + ts + ", but does have unexported " + alt;
                case 4 -> "cannot refer to unexported field " + alt + " in struct literal of type " + ts;
                default -> "unknown field " + sel + " in struct literal of type " + ts;
            };
        }
        var what = obj instanceof Obj.Var ? "field" : obj instanceof Obj.Func ? "method" : "object";
        return switch (e) {
            case 2 -> "type " + ts + " has no field or method " + sel + ", but does have " + what + " " + alt;
            case 3 -> "type " + ts + " has no field or method " + sel + ", but does have unexported " + what + " " + alt;
            case 4 -> "cannot refer to unexported " + what + " " + alt;
            default -> "type " + ts + " has no field or method " + sel;
        };
    }

    boolean indexExpr(Operand x, Ast.IndexExpr e) {
        exprOrType(x, e.x, true);
        switch (x.mode) {
            case INVALID -> {
                for (var i : e.index) use(i);
                return false;
            }
            case TYPEXPR -> {
                x.mode = Mode.INVALID;
                x.type = varType(e);
                if (x.type != Universe.INVALID) x.mode = Mode.TYPEXPR;
                return false;
            }
            case VALUE -> {
                if (x.type.under() instanceof Type.Signature sig && !sig.typeParams.isEmpty()) return true;
            }
            default -> {
            }
        }
        nonGeneric(x);
        if (x.mode == Mode.INVALID) return false;
        var valid = false;
        long length = -1;
        var u = x.type.under();
        if (u instanceof Basic b && b.is(Type.IS_STRING)) {
            valid = true;
            if (x.mode == Mode.CONSTANT) length = x.val.str.length();
            x.mode = Mode.VALUE;
            x.type = Universe.BYTE;
        } else if (u instanceof Type.Array a && !(x.type instanceof TypeParam)) {
            valid = true;
            length = a.len;
            if (x.mode != Mode.VARIABLE) x.mode = Mode.VALUE;
            x.type = a.elem;
        } else if (u instanceof Type.Pointer p && p.elem.under() instanceof Type.Array a && !(x.type instanceof TypeParam)) {
            valid = true;
            length = a.len;
            x.mode = Mode.VARIABLE;
            x.type = a.elem;
        } else if (u instanceof Type.Slice s && !(x.type instanceof TypeParam)) {
            valid = true;
            x.mode = Mode.VARIABLE;
            x.type = s.elem;
        } else if (u instanceof Type.MapT m && !(x.type instanceof TypeParam)) {
            var index = singleIndex(e);
            if (index == null) {
                x.mode = Mode.INVALID;
                return false;
            }
            var key = new Operand();
            exprWithHint(key, index, m.key);
            assignment(key, m.key, "map index");
            x.mode = Mode.MAPINDEX;
            x.type = m.elem;
            x.expr = e;
            return false;
        } else if (x.type instanceof TypeParam tp) {
            var terms = Predicates.typeSet(tp.iface()).terms;
            Type key = null;
            Type elem = null;
            var mode = Mode.VARIABLE;
            var ok = terms != null && !terms.isEmpty();
            if (terms != null) {
                var first = true;
                for (var term : terms) {
                    var tu = term.type().under();
                    Type k = null;
                    Type el = null;
                    long l = -1;
                    if (tu instanceof Basic b && b.is(Type.IS_STRING)) {
                        el = Universe.BYTE;
                        mode = Mode.VALUE;
                    } else if (tu instanceof Type.Array a) {
                        el = a.elem;
                        l = a.len;
                        if (x.mode != Mode.VARIABLE) mode = Mode.VALUE;
                    } else if (tu instanceof Type.Pointer p && p.elem.under() instanceof Type.Array a) {
                        el = a.elem;
                        l = a.len;
                    } else if (tu instanceof Type.Slice s) {
                        el = s.elem;
                    } else if (tu instanceof Type.MapT m) {
                        k = m.key;
                        el = m.elem;
                    }
                    if (el == null) {
                        ok = false;
                        break;
                    }
                    if (first) {
                        key = k;
                        elem = el;
                        length = l;
                        first = false;
                        continue;
                    }
                    if ((key == null) != (k == null) || (key != null && !Predicates.identical(key, k)) || elem == null || !Predicates.identical(elem, el)) {
                        ok = false;
                        break;
                    }
                    if (l >= 0 && l < length) length = l;
                }
            }
            if (ok && elem != null) {
                if (key != null) {
                    var index = singleIndex(e);
                    if (index == null) {
                        x.mode = Mode.INVALID;
                        return false;
                    }
                    var k = new Operand();
                    expr(k, index);
                    assignment(k, key, "map index");
                    x.mode = Mode.MAPINDEX;
                    x.type = elem;
                    x.expr = e;
                    return false;
                }
                valid = true;
                x.mode = mode;
                x.type = elem;
            }
        }
        if (!valid) {
            error(e.pos, e.pos + 1, INVALID_OP + "cannot index " + operandString(x));
            for (var i : e.index) use(i);
            x.mode = Mode.INVALID;
            return false;
        }
        var index = singleIndex(e);
        if (index == null) {
            x.mode = Mode.INVALID;
            return false;
        }
        index(index, length);
        return false;
    }

    private Ast.@Nullable Expr singleIndex(Ast.IndexExpr e) {
        if (e.index.isEmpty()) {
            error(e.pos, e.pos + 1, "expected index expression");
            return null;
        }
        if (e.index.size() > 1) {
            errorf(e.index.get(1), INVALID_OP + "more than one index");
        }
        return e.index.get(0);
    }

    long index(Ast.Expr index, long max) {
        var x = new Operand();
        exprWithHint(x, index, null);
        if (!isValidIndex(x, "index", false)) return -2;
        if (x.mode != Mode.CONSTANT) return -1;
        if (x.val.isUnknown()) return -2;
        var v = x.val.toInt().num.longValue();
        if (max >= 0 && v >= max) {
            errorf(x, INVALID_ARG + "index " + x.val + " out of bounds [0:" + max + "]");
            return -2;
        }
        return v;
    }

    boolean isValidIndex(Operand x, String what, boolean allowNegative) {
        if (x.mode == Mode.INVALID) return false;
        convertUntyped(x, Universe.INT);
        if (x.mode == Mode.INVALID) return false;
        if (!Predicates.isInteger(x.type)) {
            errorf(x, INVALID_ARG + what + " " + operandString(x) + " must be integer");
            return false;
        }
        if (x.mode == Mode.CONSTANT) {
            if (!allowNegative && x.val.sign() < 0) {
                errorf(x, INVALID_ARG + what + " " + operandString(x) + " must not be negative");
                return false;
            }
            if (representable(x.val, Universe.INT) == null) {
                errorf(x, INVALID_ARG + what + " " + operandString(x) + " overflows int");
                return false;
            }
        }
        return true;
    }

    private void sliceExpr(Operand x, Ast.SliceExpr e) {
        expr(x, e.x);
        if (x.mode == Mode.INVALID) {
            use(e.lo);
            use(e.hi);
            use(e.max);
            return;
        }
        var valid = false;
        long length = -1;
        var u = Predicates.coreString(x.type);
        if (u == null) {
            errorf(x, INVALID_OP + "cannot slice " + operandString(x) + ": " + typeString(x.type) + " has no core type");
            x.mode = Mode.INVALID;
            return;
        }
        if (u instanceof Basic b && b.is(Type.IS_STRING)) {
            if (e.full) {
                var max = e.max;
                errorf(max != null ? max : e, INVALID_OP + "3-index slice of string");
                x.mode = Mode.INVALID;
                return;
            }
            valid = true;
            if (x.mode == Mode.CONSTANT) length = x.val.str.length();
            if (Predicates.isUntyped(x.type)) x.type = Universe.STRING;
        } else if (u instanceof Type.Array a) {
            valid = true;
            length = a.len;
            if (x.mode != Mode.VARIABLE) {
                errorf(x, INVALID_OP + "cannot slice " + operandString(x) + " (value not addressable)");
                x.mode = Mode.INVALID;
                return;
            }
            markAddressed(e.x);
            x.type = new Type.Slice(a.elem);
        } else if (u instanceof Type.Pointer p && p.elem.under() instanceof Type.Array a) {
            valid = true;
            length = a.len;
            x.type = new Type.Slice(a.elem);
        } else if (u instanceof Type.Slice) {
            valid = true;
        }
        if (!valid) {
            errorf(x, "cannot slice " + operandString(x));
            x.mode = Mode.INVALID;
            return;
        }
        x.mode = Mode.VALUE;
        if (e.full && (e.hi == null || e.max == null)) {
            errorf(e, "2nd and 3rd index required in 3-index slice");
            x.mode = Mode.INVALID;
            return;
        }
        var ind = new long[3];
        var exprs = new Ast.Expr[]{ e.lo, e.hi, e.max };
        for (var i = 0; i < 3; i++) {
            long v = -1;
            var ex = exprs[i];
            if (ex != null) {
                var max = length >= 0 ? length + 1 : -1;
                var r = index(ex, max);
                if (r >= 0) v = r;
            } else if (i == 0) {
                v = 0;
            } else if (length >= 0) {
                v = length;
            }
            ind[i] = v;
        }
        outer:
        for (var i = 0; i < 2; i++) {
            var xi = ind[i];
            if (xi > 0) {
                for (var j = i + 1; j < 3; j++) {
                    var y = ind[j];
                    var ex = exprs[j];
                    if (y >= 0 && y < xi && ex != null) {
                        errorf(ex, "invalid slice indices: " + y + " < " + xi);
                        break outer;
                    }
                }
            }
        }
    }

    void use(Ast.@Nullable Expr e) {
        if (e == null) return;
        var x = new Operand();
        var saved = errors.size();
        rawExpr(x, e, null, false);
        if (errors.size() > saved) return;
    }

    private void compositeLit(Operand x, Ast.CompositeLit e, @Nullable Type hint) {
        Type typ;
        Type base;
        var isElem = false;
        var et = e.type;
        if (et != null) {
            if (et instanceof Ast.ArrayType at && (at.len == null || at.len instanceof Ast.DotsType)) {
                var elem = varType(at.elem);
                var n = indexedElts(e.elems, elem, -1);
                typ = new Type.Array(n, elem);
                recordType(et, typ);
                x.mode = Mode.VALUE;
                x.type = typ;
                return;
            }
            typ = typExpr(et);
            base = typ;
        } else if (hint != null) {
            typ = hint;
            base = typ;
            var ct = Predicates.coreType(base);
            if (ct instanceof Type.Pointer p) base = p.elem;
            isElem = true;
        } else {
            errorf(e, "invalid composite literal type");
            x.mode = Mode.INVALID;
            return;
        }
        var utyp = Predicates.coreType(base);
        if (utyp instanceof Type.Struct st) {
            if (!e.elems.isEmpty()) {
                var fields = st.fields;
                if (e.elems.get(0) instanceof Ast.KeyValueExpr) {
                    var visited = new boolean[fields.size()];
                    for (var el : e.elems) {
                        if (!(el instanceof Ast.KeyValueExpr kv)) {
                            errorf(el, "mixture of field:value and value elements in struct literal");
                            continue;
                        }
                        if (!(kv.key instanceof Ast.Name key)) {
                            expr(x, kv.value);
                            errorf(kv, "invalid field name " + expr(kv.key) + " in struct literal");
                            continue;
                        }
                        var i = fieldIndex(fields, key.value, false);
                        if (i < 0) {
                            expr(x, kv.value);
                            var j = fieldIndex(fields, key.value, true);
                            var msg = lookupError(base, key.value, j >= 0 ? fields.get(j) : null, true);
                            errorf(kv.key, msg);
                            continue;
                        }
                        var fld = fields.get(i);
                        recordUse(key, fld);
                        exprWithHint(x, kv.value, fld.type());
                        assignment(x, fld.type(), "struct literal");
                        if (visited[i]) {
                            errorf(x, "duplicate field name " + key.value + " in struct literal");
                            continue;
                        }
                        visited[i] = true;
                    }
                } else {
                    for (var i = 0; i < e.elems.size(); i++) {
                        var el = e.elems.get(i);
                        if (el instanceof Ast.KeyValueExpr kv) {
                            errorf(kv, "mixture of field:value and value elements in struct literal");
                            continue;
                        }
                        exprWithHint(x, el, i < fields.size() ? fields.get(i).type() : null);
                        if (i >= fields.size()) {
                            errorf(x, "too many values in struct literal of type " + typeString(base));
                            break;
                        }
                        var fld = fields.get(i);
                        if (!fld.exported() && fld.pkg != pkg) {
                            errorf(x, "implicit assignment to unexported field " + fld.name + " in struct literal of type " + typeString(base));
                            continue;
                        }
                        assignment(x, fld.type(), "struct literal");
                    }
                    if (e.elems.size() < fields.size()) {
                        error(e.rbrace, e.rbrace + 1, "too few values in struct literal of type " + typeString(base));
                    }
                }
            }
        } else if (utyp instanceof Type.Array at) {
            indexedElts(e.elems, at.elem, at.len);
        } else if (utyp instanceof Type.Slice sl) {
            indexedElts(e.elems, sl.elem, -1);
        } else if (utyp instanceof Type.MapT mt) {
            var keyIsInterface = isNonTypeParamInterface(mt.key);
            var visited = new HashMap<String, List<Type>>();
            for (var el : e.elems) {
                if (!(el instanceof Ast.KeyValueExpr kv)) {
                    errorf(el, "missing key in map literal");
                    continue;
                }
                exprWithHint(x, kv.key, mt.key);
                assignment(x, mt.key, "map literal");
                if (x.mode == Mode.CONSTANT) {
                    var k = keyString(x.val);
                    var dup = false;
                    var prev = visited.computeIfAbsent(k, kk -> new ArrayList<>());
                    if (keyIsInterface) {
                        for (var vt : prev) {
                            if (Predicates.identical(vt, x.type)) dup = true;
                        }
                    } else {
                        dup = !prev.isEmpty();
                    }
                    prev.add(x.type);
                    if (dup) {
                        errorf(x, "duplicate key " + x.val + " in map literal");
                        continue;
                    }
                }
                exprWithHint(x, kv.value, mt.elem);
                assignment(x, mt.elem, "map literal");
            }
        } else {
            for (var el : e.elems) {
                use(el instanceof Ast.KeyValueExpr kv ? kv.value : el);
            }
            if (utyp == null || utyp != Universe.INVALID) {
                errorf(e, "invalid composite literal" + (isElem ? " element" : "") + " type " + typeString(typ) + (utyp == null ? " (no core type)" : ""));
                x.mode = Mode.INVALID;
                return;
            }
        }
        x.mode = Mode.VALUE;
        x.type = typ;
    }

    private static String keyString(Constant c) {
        return switch (c.kind) {
            case INT -> "n" + c.num;
            case FLOAT -> c.isIntegral() ? "n" + c.num : "f" + c.num + "/" + c.den;
            case STRING -> "s" + c.str;
            case BOOL -> "b" + c.bool;
            default -> "?" + c;
        };
    }

    static int fieldIndex(List<Obj.Var> fields, String name, boolean foldCase) {
        if (name.equals("_")) return -1;
        for (var i = 0; i < fields.size(); i++) {
            var f = fields.get(i);
            if (foldCase ? f.name.equalsIgnoreCase(name) : f.name.equals(name)) return i;
        }
        return -1;
    }

    private long indexedElts(List<Ast.Expr> elts, Type typ, long length) {
        var visited = new HashMap<Long, Boolean>();
        long index = 0;
        long max = 0;
        for (var e : elts) {
            var validIndex = false;
            var eval = e;
            if (e instanceof Ast.KeyValueExpr kv) {
                var i = index(kv.key, length);
                if (i >= 0) {
                    index = i;
                    validIndex = true;
                } else if (i == -1) {
                    errorf(e, "index " + expr(kv.key) + " must be integer constant");
                }
                eval = kv.value;
            } else if (length >= 0 && index >= length) {
                errorf(e, "index " + index + " is out of bounds (>= " + length + ")");
            } else {
                validIndex = true;
            }
            if (validIndex) {
                if (visited.containsKey(index)) errorf(e, "duplicate index " + index + " in array or slice literal");
                visited.put(index, true);
            }
            index++;
            if (index > max) max = index;
            var x = new Operand();
            exprWithHint(x, eval, typ);
            assignment(x, typ, "array or slice literal");
        }
        return max;
    }

    private void callExpr(Operand x, Ast.CallExpr call) {
        Ast.IndexExpr inst = null;
        if (call.fun instanceof Ast.IndexExpr ix) {
            if (indexExpr(x, ix)) inst = ix;
            x.expr = ix;
            record(x);
        } else {
            exprOrType(x, call.fun, true);
        }
        switch (x.mode) {
            case INVALID -> {
                for (var a : call.args) use(a);
                x.expr = call;
                return;
            }
            case TYPEXPR -> {
                nonGeneric(x);
                if (x.mode == Mode.INVALID) return;
                var t = x.type;
                x.mode = Mode.INVALID;
                switch (call.args.size()) {
                    case 0 -> error(call.rparen, call.rparen + 1, "missing argument in conversion to " + typeString(t));
                    case 1 -> {
                        exprWithHint(x, call.args.get(0), null);
                        if (x.mode != Mode.INVALID) {
                            if (t.under() instanceof Type.Interface ti && !(t instanceof TypeParam) && !Predicates.typeSet(ti).isAll()
                                && (Predicates.typeSet(ti).terms != null || Predicates.typeSet(ti).comparable)) {
                                errorf(call, "cannot use interface " + typeString(t) + " in conversion (contains specific type constraints or is comparable)");
                                x.mode = Mode.INVALID;
                            } else if (call.hasDots) {
                                errorf(call.args.get(0), "invalid use of ... in conversion to " + typeString(t));
                                x.mode = Mode.INVALID;
                            } else {
                                conversion(x, t);
                            }
                        }
                    }
                    default -> {
                        for (var a : call.args) use(a);
                        errorf(call.args.get(call.args.size() - 1), "too many arguments in conversion to " + typeString(t));
                    }
                }
                x.expr = call;
                return;
            }
            case BUILTIN -> {
                var id = x.id;
                if (id == null || !builtin(x, call, id)) x.mode = Mode.INVALID;
                x.expr = call;
                if (x.mode != Mode.INVALID && x.mode != Mode.CONSTANT) hasCallOrRecv = true;
                return;
            }
            default -> {
            }
        }
        markMayRunLong();
        var u = Predicates.coreType(x.type);
        if (!(u instanceof Type.Signature sig)) {
            if (x.type != Universe.INVALID) {
                errorf(x, INVALID_OP + "cannot call non-function " + operandString(x));
            }
            x.mode = Mode.INVALID;
            x.expr = call;
            return;
        }
        var wasGeneric = !sig.typeParams.isEmpty();
        List<Ast.Expr> xlist = new ArrayList<>();
        List<Type> targs = new ArrayList<>();
        if (inst != null) {
            xlist = inst.index;
            for (var a : xlist) {
                var t = varType(a);
                if (t == Universe.INVALID) {
                    for (var arg : call.args) use(arg);
                    x.mode = Mode.INVALID;
                    x.expr = call;
                    return;
                }
                targs.add(t);
            }
            var got = targs.size();
            var want = sig.typeParams.size();
            if (got > want) {
                errorf(xlist.get(want), "got " + got + " type arguments but " + expr(inst.x) + " has " + want + " type parameters");
                for (var arg : call.args) use(arg);
                x.mode = Mode.INVALID;
                x.expr = call;
                return;
            }
        }
        var args = new ArrayList<Operand>();
        if (call.args.size() == 1 && !call.hasDots) {
            args.addAll(multiExpr(call.args.get(0), false));
        } else {
            for (var a : call.args) {
                var o = new Operand();
                rawExpr(o, a, null, false);
                exclude(o, true, true);
                singleValue(o);
                args.add(o);
            }
        }
        var funExpr = inst != null ? inst.x : call.fun;
        var rsig = arguments(call, sig, targs, xlist, args, funExpr);
        if (wasGeneric && rsig.typeParams.isEmpty()) {
            info.types.put(call.fun, new Info.TV(Mode.VALUE, rsig, null));
        }
        switch (rsig.results.size()) {
            case 0 -> x.mode = Mode.NOVALUE;
            case 1 -> {
                x.mode = Mode.VALUE;
                x.type = rsig.results.at(0);
            }
            default -> {
                x.mode = Mode.VALUE;
                x.type = rsig.results;
            }
        }
        x.expr = call;
        hasCallOrRecv = true;
        if (x.mode == Mode.VALUE && !rsig.typeParams.isEmpty() && Predicates.hasTypeParam(x.type)) {
            x.mode = Mode.INVALID;
        }
    }

    private String typesSummary(List<Type> list, boolean variadic, boolean hasDots) {
        var out = new StringBuilder("(");
        for (var i = 0; i < list.size(); i++) {
            if (i > 0) out.append(", ");
            var t = list.get(i);
            String s;
            if (t == Universe.INVALID) {
                s = "unknown type";
            } else if (Predicates.isUntyped(t)) {
                s = Predicates.isNumeric(t) ? "number" : ((Basic) t).name.replace("untyped ", "");
            } else {
                s = typeString(t);
            }
            if (variadic && i == list.size() - 1 && s.startsWith("[]")) s = "..." + s.substring(2);
            if (hasDots && i == list.size() - 1) s += "...";
            out.append(s);
        }
        return out.append(')').toString();
    }

    private Type.Signature arguments(Ast.CallExpr call, Type.Signature sig, List<Type> targs, List<Ast.Expr> xlist, List<Operand> args, Ast.Expr fun) {
        var nargs = args.size();
        var npars = sig.params.size();
        var ddd = call.hasDots;
        var sigParams = sig.params;
        if (sig.variadic) {
            if (ddd) {
                if (call.args.size() == 1 && nargs > 1) {
                    errorf(call, "cannot use ... with " + nargs + "-valued " + expr(call.args.get(0)));
                    return sig;
                }
            } else {
                if (nargs >= npars - 1) {
                    var vars = new ArrayList<>(sig.params.vars.subList(0, npars - 1));
                    var last = sig.params.vars.get(npars - 1);
                    var lt = last.type();
                    var typ = lt instanceof Type.Slice s ? s.elem : Predicates.coreType(lt) instanceof Type.Slice s2 ? s2.elem : Universe.INVALID;
                    while (vars.size() < nargs) {
                        var v = new Obj.Var(last.name, typ, last.pos, last.pkg);
                        v.isParam = true;
                        vars.add(v);
                    }
                    sigParams = new Type.Tuple(vars);
                    npars = nargs;
                } else {
                    npars--;
                }
            }
        } else if (ddd) {
            errorf(call, "cannot use ... in call to non-variadic " + expr(call.fun));
            return sig;
        }
        if (nargs != npars) {
            Ast.Node at = call;
            var qualifier = "not enough";
            if (nargs > npars) {
                var e = args.get(npars).expr;
                if (e != null) at = e;
                qualifier = "too many";
            } else if (nargs > 0) {
                var e = args.get(nargs - 1).expr;
                if (e != null) at = e;
            }
            var have = new ArrayList<Type>();
            for (var a : args) have.add(a.type);
            var want = new ArrayList<Type>();
            for (var v : sig.params.vars) want.add(v.type());
            var at0 = nargs < npars && nargs == 0 ? call.rparen : Ast.startPos(at);
            error(at0, nargs < npars && nargs == 0 ? call.rparen + 1 : Ast.endPos(at, src),
                qualifier + " arguments in call to " + expr(call.fun) + "\n\thave " + typesSummary(have, false, ddd) + "\n\twant " + typesSummary(want, sig.variadic, false));
            return sig;
        }
        var rsig = sig;
        if (!sig.typeParams.isEmpty()) {
            var inferred = infer(call, sig.typeParams, targs, sigParams, args, fun);
            if (inferred == null) return sig;
            rsig = instantiateSignature(call, fun, sig, inferred, xlist);
            var subst = new Predicates.Subst(this::instantiate);
            for (var i = 0; i < sig.typeParams.size(); i++) subst.map.put(sig.typeParams.get(i), inferred.get(i));
            sigParams = (Type.Tuple) Predicates.subst(sigParams, subst);
        }
        if (!args.isEmpty()) {
            var context = "argument to " + expr(call.fun);
            for (var i = 0; i < args.size(); i++) assignment(args.get(i), sigParams.at(i), context);
        }
        return rsig;
    }

    Type.Signature instantiateSignature(Ast.Node at, Ast.Expr fun, Type.Signature sig, List<Type> targs, List<Ast.Expr> xlist) {
        Languages.checkCancelled();
        var subst = new Predicates.Subst(this::instantiate);
        for (var i = 0; i < sig.typeParams.size() && i < targs.size(); i++) subst.map.put(sig.typeParams.get(i), targs.get(i));
        var params = (Type.Tuple) Predicates.subst(sig.params, subst);
        var results = (Type.Tuple) Predicates.subst(sig.results, subst);
        var ns = new Type.Signature(params, results, sig.variadic);
        ns.recv = sig.recv;
        info.instances.put(fun, new Info.Instance(new ArrayList<>(targs), ns));
        recordFuncInstance(fun, targs);
        var tparams = sig.typeParams;
        later.add(() -> {
            var i = verify(tparams, targs);
            if (i >= 0) {
                if (i < xlist.size()) {
                    errorf(xlist.get(i), verifyCause);
                } else if (at instanceof Ast.CallExpr c) {
                    error(c.pos, Ast.endPos(c, src), verifyCause);
                } else {
                    errorf(at, verifyCause);
                }
            }
        });
        return ns;
    }

    void recordFuncInstance(Ast.Expr fun, List<Type> targs) {
        var e = fun;
        while (e instanceof Ast.ParenExpr p) e = p.x;
        Obj obj = null;
        if (e instanceof Ast.Name n) obj = info.objOf(n);
        if (e instanceof Ast.SelectorExpr s) obj = info.objOf(s.sel);
        if (obj instanceof Obj.Func f) {
            info.funcInstances.computeIfAbsent(f, k -> new ArrayList<>()).add(new ArrayList<>(targs));
        }
    }

    private void funcInst(Operand x, Ast.IndexExpr ix) {
        var sig = (Type.Signature) x.type.under();
        var targs = new ArrayList<Type>();
        for (var a : ix.index) {
            var t = varType(a);
            if (t == Universe.INVALID) {
                x.mode = Mode.INVALID;
                return;
            }
            targs.add(t);
        }
        if (targs.size() > sig.typeParams.size()) {
            errorf(ix.index.get(sig.typeParams.size()), "got " + targs.size() + " type arguments but " + expr(ix.x) + " has " + sig.typeParams.size() + " type parameters");
            x.mode = Mode.INVALID;
            return;
        }
        if (targs.size() < sig.typeParams.size()) {
            var missing = sig.typeParams.get(targs.size());
            errorf(ix, "in call to " + expr(ix.x) + ", cannot infer " + missing.obj.name + " (declared at " + where(missing.obj.pos).replaceAll(": $", "") + ")");
            x.mode = Mode.INVALID;
            return;
        }
        x.type = instantiateSignature(ix, ix.x, sig, targs, ix.index);
        x.mode = Mode.VALUE;
        x.expr = ix;
    }

    private @Nullable List<Type> infer(Ast.CallExpr call, List<TypeParam> tparams, List<Type> targs, Type.Tuple params, List<Operand> args, Ast.Expr fun) {
        var n = tparams.size();
        if (targs.size() == n && !targs.contains(null)) return new ArrayList<>(targs);
        var renamed = new ArrayList<TypeParam>();
        var ren = new Predicates.Subst(this::instantiate);
        for (var tp : tparams) {
            var ntp = new TypeParam(tp.obj, tp.index, tp.constraint);
            renamed.add(ntp);
            ren.map.put(tp, ntp);
        }
        for (var ntp : renamed) ntp.constraint = Predicates.subst(ntp.constraint, ren);
        params = (Type.Tuple) Predicates.subst(params, ren);
        tparams = renamed;
        var inferred = new ArrayList<@Nullable Type>();
        for (var i = 0; i < n; i++) inferred.add(i < targs.size() ? targs.get(i) : null);
        var u = new Unifier(tparams, inferred);
        for (var i = 0; i < args.size() && i < params.size(); i++) {
            var a = args.get(i);
            if (a.mode == Mode.INVALID) return null;
            var par = params.at(i);
            if (Predicates.hasTypeParam(par) && Predicates.isTyped(a.type)) {
                if (!u.unify(par, a.type, true)) {
                    var tp = u.firstParam(par);
                    var e = a.expr;
                    if (tp != null && u.get(tp) != null) {
                        errorf(a, "type " + typeString(a.type) + " of " + (e == null ? "" : expr(e)) + " does not match inferred type " + typeString(Predicates.subst(par, u.subst(this::instantiate))) + " for " + typeString(par));
                    } else {
                        errorf(a, "type " + typeString(a.type) + " of " + (e == null ? "" : expr(e)) + " does not match " + typeString(par));
                    }
                    return null;
                }
            }
        }
        for (var pass = 0; pass < 3; pass++) {
            for (var i = 0; i < n; i++) {
                var tp = tparams.get(i);
                var set = Predicates.typeSet(tp.iface());
                var terms = set.terms;
                if (terms != null && terms.size() == 1) {
                    var core = terms.get(0);
                    var cur = u.get(tp);
                    if (cur == null) {
                        if (!core.tilde() && !Predicates.hasTypeParam(core.type())) {
                            u.set(tp, core.type());
                        } else if (!core.tilde()) {
                            u.set(tp, Predicates.subst(core.type(), u.subst(this::instantiate)));
                        }
                    } else if (Predicates.hasTypeParam(core.type())) {
                        u.unify(core.type(), core.tilde() ? coreOf(cur) : cur, true);
                    }
                }
            }
        }
        var untypedArgs = new HashMap<TypeParam, Type>();
        for (var i = 0; i < args.size() && i < params.size(); i++) {
            var a = args.get(i);
            var par = params.at(i);
            if (par instanceof TypeParam tp && Predicates.isUntyped(a.type) && u.get(tp) == null && !a.isNil()) {
                var prev = untypedArgs.get(tp);
                if (prev == null) {
                    untypedArgs.put(tp, a.type);
                } else {
                    var m = maxType(prev, a.type);
                    if (m == null) {
                        errorf(a, "mismatched types " + typeString(prev) + " and " + typeString(a.type) + " (cannot infer " + tp.obj.name + ")");
                        return null;
                    }
                    untypedArgs.put(tp, m);
                }
            }
        }
        for (var entry : untypedArgs.entrySet()) {
            if (u.get(entry.getKey()) == null) u.set(entry.getKey(), Universe.defaultType(entry.getValue()));
        }
        for (var i = 0; i < n; i++) {
            var tp = tparams.get(i);
            var terms = Predicates.typeSet(tp.iface()).terms;
            var cur = u.get(tp);
            if (terms != null && terms.size() == 1 && cur != null && Predicates.hasTypeParam(terms.get(0).type())) {
                u.unify(terms.get(0).type(), terms.get(0).tilde() ? coreOf(cur) : cur, true);
            }
        }
        var result = new ArrayList<Type>();
        var s = u.subst(this::instantiate);
        for (var i = 0; i < n; i++) {
            var t = u.get(tparams.get(i));
            if (t == null) {
                var tp = tparams.get(i);
                error(call.pos, Ast.endPos(call, src), "in call to " + expr(fun) + ", cannot infer " + tp.obj.name + " (declared at " + where(tp.obj.pos).replaceAll(": $", "") + ")");
                return null;
            }
            result.add(t);
        }
        for (var k = 0; k < 4; k++) {
            for (var i = 0; i < n; i++) {
                var t = result.get(i);
                if (Predicates.hasTypeParam(t)) result.set(i, Predicates.subst(t, s));
            }
        }
        return result;
    }

    private static Type coreOf(Type t) {
        if (t instanceof TypeParam) {
            var c = Predicates.coreType(t);
            if (c != null) return c;
        }
        return t.under();
    }

    static final class Unifier {
        final List<TypeParam> tparams;
        final List<@Nullable Type> types;

        Unifier(List<TypeParam> tparams, List<@Nullable Type> types) {
            this.tparams = tparams;
            this.types = types;
        }

        int index(TypeParam tp) {
            for (var i = 0; i < tparams.size(); i++) {
                if (tparams.get(i) == tp) return i;
            }
            return -1;
        }

        @Nullable Type get(TypeParam tp) {
            var i = index(tp);
            return i < 0 ? null : types.get(i);
        }

        void set(TypeParam tp, Type t) {
            var i = index(tp);
            if (i >= 0) types.set(i, t);
        }

        @Nullable TypeParam firstParam(Type t) {
            if (t instanceof TypeParam tp && index(tp) >= 0) return tp;
            return null;
        }

        Predicates.Subst subst(Predicates.Instantiator inst) {
            var s = new Predicates.Subst(inst);
            for (var i = 0; i < tparams.size(); i++) {
                var t = types.get(i);
                if (t != null) s.map.put(tparams.get(i), t);
            }
            return s;
        }

        boolean unify(Type x, Type y, boolean inexact) {
            return unify(x, y, inexact, 0);
        }

        private boolean unify(Type x, Type y, boolean inexact, int depth) {
            if (depth > 40) return true;
            if (x == y) return true;
            if (x instanceof TypeParam tp && index(tp) >= 0) {
                var cur = get(tp);
                if (cur == null) {
                    set(tp, y);
                    return true;
                }
                if (Predicates.identical(cur, y)) return true;
                if (inexact && Predicates.identical(cur.under(), y.under())) {
                    if (!(cur instanceof Named) && y instanceof Named) set(tp, y);
                    return !(cur instanceof Named && y instanceof Named);
                }
                return unify(cur, y, inexact, depth + 1);
            }
            if (y instanceof TypeParam tp && index(tp) >= 0) return unify(y, x, inexact, depth + 1);
            if (inexact) {
                var xi = x instanceof TypeParam ? null : x.under() instanceof Type.Interface i1 ? i1 : null;
                var yi = y instanceof TypeParam ? null : y.under() instanceof Type.Interface i2 ? i2 : null;
                Type.Interface iface = null;
                var other = x;
                var side = x;
                if (xi != null && yi == null) {
                    iface = xi;
                    other = y;
                } else if (yi != null && xi == null) {
                    iface = yi;
                    side = y;
                }
                if (iface != null) {
                    var methods = Predicates.typeSet(iface).methods;
                    if (!methods.isEmpty() && Predicates.hasTypeParam(side)) {
                        for (var m : methods) {
                            var found = Predicates.lookup(other, m.pkg, m.name, false).obj;
                            if (!(found instanceof Obj.Func f) || f.type == null || m.type == null || !unify(m.type, f.type, false, depth + 1)) {
                                return false;
                            }
                        }
                        return true;
                    }
                }
            }
            if (inexact && (x instanceof Named) != (y instanceof Named)) {
                if (x instanceof Named && !Predicates.hasTypeParam(x)) {
                    x = x.under();
                } else if (y instanceof Named) {
                    y = y.under();
                }
            }
            if (x instanceof Named nx && y instanceof Named ny) {
                if (nx.orig() != ny.orig()) return false;
                if (nx.typeArgs.size() != ny.typeArgs.size()) return false;
                for (var i = 0; i < nx.typeArgs.size(); i++) {
                    if (!unify(nx.typeArgs.get(i), ny.typeArgs.get(i), false, depth + 1)) return false;
                }
                return nx.typeArgs.isEmpty() ? nx == ny : true;
            }
            if (x instanceof Type.Pointer px) return y instanceof Type.Pointer py && unify(px.elem, py.elem, false, depth + 1);
            if (x instanceof Type.Slice sx) return y instanceof Type.Slice sy && unify(sx.elem, sy.elem, false, depth + 1);
            if (x instanceof Type.Array ax) {
                return y instanceof Type.Array ay && ax.len == ay.len && unify(ax.elem, ay.elem, false, depth + 1);
            }
            if (x instanceof Type.MapT mx) {
                return y instanceof Type.MapT my && unify(mx.key, my.key, false, depth + 1) && unify(mx.elem, my.elem, false, depth + 1);
            }
            if (x instanceof Type.Chan cx) {
                return y instanceof Type.Chan cy && (cx.dir == cy.dir || inexact) && unify(cx.elem, cy.elem, false, depth + 1);
            }
            if (x instanceof Type.Signature sx) {
                if (!(y instanceof Type.Signature sy) || sx.params.size() != sy.params.size() || sx.results.size() != sy.results.size()
                    || sx.variadic != sy.variadic) {
                    return false;
                }
                for (var i = 0; i < sx.params.size(); i++) {
                    if (!unify(sx.params.at(i), sy.params.at(i), false, depth + 1)) return false;
                }
                for (var i = 0; i < sx.results.size(); i++) {
                    if (!unify(sx.results.at(i), sy.results.at(i), false, depth + 1)) return false;
                }
                return true;
            }
            if (x instanceof Type.Struct sx) {
                if (!(y instanceof Type.Struct sy) || sx.fields.size() != sy.fields.size()) return false;
                for (var i = 0; i < sx.fields.size(); i++) {
                    if (!sx.fields.get(i).name.equals(sy.fields.get(i).name)) return false;
                    if (!unify(sx.fields.get(i).type(), sy.fields.get(i).type(), false, depth + 1)) return false;
                }
                return true;
            }
            if (x instanceof Type.Interface && y instanceof Type.Interface) {
                return Predicates.identical(x, y) || Predicates.hasTypeParam(x);
            }
            if (!Predicates.hasTypeParam(x)) {
                return Predicates.identical(x, y) || (inexact && Predicates.identical(x.under(), y.under()));
            }
            return false;
        }
    }

    void conversion(Operand x, Type t) {
        var constArg = x.mode == Mode.CONSTANT;
        var ok = false;
        var cause = new StringBuilder();
        if (constArg && Predicates.isConstType(t)) {
            var tb = (Basic) t.under();
            var v = representable(x.val, tb);
            if (v != null) {
                x.val = v;
                ok = true;
            } else if (Predicates.isInteger(x.type) && tb.is(Type.IS_STRING)) {
                var i = x.val.toInt();
                long cp = 0xFFFD;
                if (i.kind == Constant.Kind.INT && i.num.signum() >= 0 && i.num.compareTo(BigInteger.valueOf(0x10FFFF)) <= 0) {
                    cp = i.num.longValue();
                }
                var sb = new StringBuilder();
                Utf8.encode(sb, cp);
                x.val = Constant.ofString(sb.toString());
                ok = true;
            }
            if (!ok && Predicates.isInteger(x.type) && Predicates.isInteger(t)) {
                errorf(x, "constant " + x.val + " overflows " + typeString(t));
                x.mode = Mode.INVALID;
                return;
            }
        } else if (constArg && t instanceof TypeParam tp) {
            var terms = Predicates.typeSet(tp.iface()).terms;
            ok = terms != null && !terms.isEmpty();
            if (terms != null) {
                for (var term : terms) {
                    var o = x.copy();
                    if (!convertibleTo(o, term.type(), null)) {
                        ok = false;
                        cause.append("cannot convert ").append(x.val).append(" to type ").append(typeString(term.type())).append(" (in ").append(typeString(t)).append(')');
                        break;
                    }
                    if (term.type().under() instanceof Basic bb && representable(x.val, bb) == null && !(Predicates.isInteger(x.type) && bb.is(Type.IS_STRING))) {
                        ok = false;
                        cause.append("cannot convert ").append(x.val).append(" to type ").append(typeString(term.type())).append(" (in ").append(typeString(t)).append(')');
                        break;
                    }
                }
            }
            x.mode = Mode.VALUE;
        } else if (convertibleTo(x, t, cause)) {
            ok = true;
            x.mode = Mode.VALUE;
        }
        if (!ok) {
            if (cause.length() > 0) {
                errorf(x, "cannot convert " + operandString(x) + " to type " + typeString(t) + ": " + cause);
            } else {
                errorf(x, "cannot convert " + operandString(x) + " to type " + typeString(t));
            }
            x.mode = Mode.INVALID;
            return;
        }
        if (Predicates.isUntyped(x.type)) {
            var fin = t;
            if (x.type != Universe.UNTYPED_NIL && (isNonTypeParamInterface(t) || (constArg && !Predicates.isConstType(t)))) {
                fin = Universe.defaultType(x.type);
            } else if (x.type != Universe.UNTYPED_NIL && x.mode == Mode.CONSTANT && Predicates.isInteger(x.type) && Predicates.isString(t)) {
                fin = x.type;
            }
            var e = x.expr;
            if (e != null) updateExprType(e, fin, true);
        }
        x.type = t;
    }

    boolean convertibleTo(Operand x, Type t, @Nullable StringBuilder cause) {
        if (assignableTo(x, t, cause)) return true;
        var v = x.type;
        var vu = v.under();
        var tu = t.under();
        var vp = v instanceof TypeParam p ? p : null;
        var tp = t instanceof TypeParam p ? p : null;
        if (identicalIgnoreTags(vu, tu) && vp == null && tp == null) return true;
        if (v instanceof Type.Pointer pv && t instanceof Type.Pointer pt) {
            if (identicalIgnoreTags(pv.elem.under(), pt.elem.under()) && !(pv.elem instanceof TypeParam) && !(pt.elem instanceof TypeParam)) return true;
        }
        if (vp == null && tp == null) {
            if (isIntOrFloat(vu) && isIntOrFloat(tu)) return true;
            if (Predicates.isBasic(vu, Type.IS_COMPLEX) && Predicates.isBasic(tu, Type.IS_COMPLEX)) return true;
            if ((Predicates.isBasic(vu, Type.IS_INTEGER) || Predicates.isByteSlice(vu) || Predicates.isRuneSlice(vu)) && Predicates.isBasic(tu, Type.IS_STRING)) {
                return true;
            }
            if (Predicates.isBasic(vu, Type.IS_STRING) && (Predicates.isByteSlice(tu) || Predicates.isRuneSlice(tu))) return true;
            if (vu instanceof Type.Slice s) {
                if (tu instanceof Type.Array a && Predicates.identical(s.elem, a.elem)) return true;
                if (tu instanceof Type.Pointer p && p.elem.under() instanceof Type.Array a && Predicates.identical(s.elem, a.elem)) return true;
            }
            return false;
        }
        if (cause != null) cause.setLength(0);
        if (vp != null && tp != null) {
            var vterms = Predicates.typeSet(vp.iface()).terms;
            var tterms = Predicates.typeSet(tp.iface()).terms;
            if (vterms == null || tterms == null || vterms.isEmpty() || tterms.isEmpty()) return false;
            for (var vt : vterms) {
                for (var tt : tterms) {
                    var o = x.copy();
                    o.type = vt.type();
                    if (!convertibleTo(o, tt.type(), null)) {
                        if (cause != null) {
                            cause.append("cannot convert ").append(typeString(vt.type())).append(" (in ").append(typeString(vp)).append(") to type ")
                                .append(typeString(tt.type())).append(" (in ").append(typeString(tp)).append(')');
                        }
                        return false;
                    }
                }
            }
            return true;
        }
        if (vp != null) {
            var vterms = Predicates.typeSet(vp.iface()).terms;
            if (vterms == null || vterms.isEmpty()) return false;
            for (var vt : vterms) {
                var o = x.copy();
                o.type = vt.type();
                if (!convertibleTo(o, t, null)) {
                    if (cause != null) cause.append("cannot convert ").append(typeString(vt.type())).append(" (in ").append(typeString(vp)).append(") to type ").append(typeString(t));
                    return false;
                }
            }
            return true;
        }
        if (tp == null) return false;
        var tterms = Predicates.typeSet(tp.iface()).terms;
        if (tterms == null || tterms.isEmpty()) return false;
        for (var tt : tterms) {
            if (!convertibleTo(x.copy(), tt.type(), null)) {
                if (cause != null) cause.append("cannot convert ").append(typeString(x.type)).append(" to type ").append(typeString(tt.type())).append(" (in ").append(typeString(tp)).append(')');
                return false;
            }
        }
        return true;
    }

    private static boolean isIntOrFloat(Type t) {
        return t instanceof Basic b && (b.is(Type.IS_INTEGER) || b.is(Type.IS_FLOAT));
    }

    private static boolean identicalIgnoreTags(Type a, Type b) {
        if (a instanceof Type.Struct sa && b instanceof Type.Struct sb) {
            if (sa.fields.size() != sb.fields.size()) return false;
            for (var i = 0; i < sa.fields.size(); i++) {
                var fa = sa.fields.get(i);
                var fb = sb.fields.get(i);
                if (!fa.name.equals(fb.name) || fa.embedded != fb.embedded || !Predicates.identical(fa.type(), fb.type())) return false;
            }
            return true;
        }
        return Predicates.identical(a, b);
    }

    private boolean builtin(Operand x, Ast.CallExpr call, Obj.BuiltinId id) {
        var argList = call.args;
        if (call.hasDots && id != Obj.BuiltinId.APPEND) {
            errorf(call, INVALID_OP + "invalid use of ... with built-in " + id.name().toLowerCase(java.util.Locale.ROOT));
            for (var a : argList) use(a);
            return false;
        }
        var name = id.name().toLowerCase(java.util.Locale.ROOT);
        List<Operand> args = new ArrayList<>();
        if (id != Obj.BuiltinId.MAKE && id != Obj.BuiltinId.NEW) {
            if (argList.size() == 1 && id != Obj.BuiltinId.LEN && id != Obj.BuiltinId.CAP) {
                args = multiExpr(argList.get(0), false);
            } else {
                for (var a : argList) {
                    var o = new Operand();
                    if (id == Obj.BuiltinId.LEN || id == Obj.BuiltinId.CAP) {
                        var saved = hasCallOrRecv;
                        hasCallOrRecv = false;
                        expr(o, a);
                        lenHadCall = hasCallOrRecv;
                        hasCallOrRecv = saved || hasCallOrRecv;
                    } else {
                        expr(o, a);
                    }
                    args.add(o);
                }
            }
            for (var a : args) {
                if (a.mode == Mode.INVALID) return false;
            }
        }
        var nargs = id == Obj.BuiltinId.MAKE || id == Obj.BuiltinId.NEW ? argList.size() : args.size();
        int min;
        var variadic = false;
        switch (id) {
            case APPEND -> {
                min = 1;
                variadic = true;
            }
            case CAP, CLEAR, CLOSE, IMAG, LEN, NEW, PANIC, REAL -> min = 1;
            case COMPLEX, COPY, DELETE -> min = 2;
            case MAKE -> {
                min = 1;
                variadic = true;
            }
            case MAX, MIN -> {
                min = 1;
                variadic = true;
            }
            case PRINT, PRINTLN -> {
                min = 0;
                variadic = true;
            }
            default -> min = 0;
        }
        String msg = null;
        if (nargs < min) {
            msg = "not enough";
        } else if (!variadic && nargs > min) {
            msg = "too many";
        }
        if (msg != null) {
            error(call.rparen, call.rparen + 1, INVALID_OP + msg + " arguments for " + expr(call) + " (expected " + min + ", found " + nargs + ")");
            return false;
        }
        var x0 = args.isEmpty() ? null : args.get(0);
        switch (id) {
            case APPEND -> {
                var xa = args.get(0);
                var s = xa.type;
                Type t;
                if (Predicates.coreType(s) instanceof Type.Slice sl) {
                    t = sl.elem;
                } else {
                    String cause;
                    if (xa.isNil()) {
                        cause = "have untyped nil";
                    } else if (s instanceof TypeParam) {
                        var cu = Predicates.coreType(s);
                        cause = cu != null ? operandString(xa) + " has core type " + typeString(cu) : operandString(xa) + " has no core type";
                    } else {
                        cause = "have " + operandString(xa);
                    }
                    errorf(xa, "first argument to append must be a slice; " + cause);
                    return false;
                }
                if (nargs == 2 && call.hasDots) {
                    var o = xa.copy();
                    if (assignableTo(o, new Type.Slice(Universe.BYTE), null)) {
                        var y = args.get(1);
                        var cs = Predicates.coreString(y.type);
                        if (cs != null && Predicates.isBasic(cs, Type.IS_STRING)) {
                            if (Predicates.isUntyped(y.type)) convertUntyped(y, Universe.STRING);
                            x.mode = Mode.VALUE;
                            x.type = s;
                            return true;
                        }
                    }
                }
                var sigParams = new ArrayList<Obj.Var>();
                sigParams.add(new Obj.Var("", s, -1, null));
                sigParams.add(new Obj.Var("", new Type.Slice(t), -1, null));
                var sig = new Type.Signature(new Type.Tuple(sigParams), new Type.Tuple(List.of(new Obj.Var("", s, -1, null))), true);
                arguments(call, sig, List.of(), List.of(), args, call.fun);
                x.mode = Mode.VALUE;
                x.type = s;
                return true;
            }
            case CAP, LEN -> {
                var xa = args.get(0);
                var hadCall = lenHadCall;
                var mode = Mode.INVALID;
                Constant val = Constant.UNKNOWN;
                var u = xa.type.under();
                if (u instanceof Type.Pointer p && p.elem.under() instanceof Type.Array a) u = a;
                if (u instanceof Basic b && b.is(Type.IS_STRING) && id == Obj.BuiltinId.LEN && !(xa.type instanceof TypeParam)) {
                    if (xa.mode == Mode.CONSTANT) {
                        mode = Mode.CONSTANT;
                        val = Constant.ofInt(xa.val.str.length());
                    } else {
                        mode = Mode.VALUE;
                    }
                } else if (u instanceof Type.Array a && !(xa.type instanceof TypeParam)) {
                    mode = Mode.VALUE;
                    if (!hadCall) {
                        mode = Mode.CONSTANT;
                        val = Constant.ofInt(a.len);
                    }
                } else if ((u instanceof Type.Slice || u instanceof Type.Chan) && !(xa.type instanceof TypeParam)) {
                    mode = Mode.VALUE;
                } else if (u instanceof Type.MapT && id == Obj.BuiltinId.LEN && !(xa.type instanceof TypeParam)) {
                    mode = Mode.VALUE;
                } else if (xa.type instanceof TypeParam) {
                    var isLen = id == Obj.BuiltinId.LEN;
                    if (Predicates.allUnder(xa.type, tu -> {
                        var tt = tu;
                        if (tt instanceof Type.Pointer p && p.elem.under() instanceof Type.Array a) tt = a;
                        if (tt instanceof Basic b && b.is(Type.IS_STRING)) return isLen;
                        if (tt instanceof Type.Array || tt instanceof Type.Slice || tt instanceof Type.Chan) return true;
                        return tt instanceof Type.MapT && isLen;
                    })) {
                        mode = Mode.VALUE;
                    }
                }
                if (mode == Mode.INVALID && xa.type.under() != Universe.INVALID) {
                    errorf(xa, INVALID_ARG + operandString(xa) + " for built-in " + name);
                    return false;
                }
                x.mode = mode;
                x.type = Universe.INT;
                x.val = val;
                return true;
            }
            case CLEAR -> {
                var xa = args.get(0);
                if (!Predicates.allUnder(xa.type, u -> u instanceof Type.MapT || u instanceof Type.Slice)) {
                    errorf(xa, INVALID_ARG + "cannot clear " + operandString(xa) + ": argument must be (or constrained by) map or slice");
                    return false;
                }
                x.mode = Mode.NOVALUE;
                return true;
            }
            case CLOSE -> {
                var xa = args.get(0);
                var u = Predicates.coreType(xa.type);
                if (!(u instanceof Type.Chan ch)) {
                    errorf(xa, INVALID_OP + "cannot close non-channel " + operandString(xa));
                    return false;
                }
                if (ch.dir == Type.RECV_ONLY) {
                    errorf(xa, INVALID_OP + "cannot close receive-only channel " + operandString(xa));
                    return false;
                }
                x.mode = Mode.NOVALUE;
                return true;
            }
            case COMPLEX -> {
                var xa = args.get(0);
                var y = args.get(1);
                matchTypes(xa, y);
                if (xa.mode == Mode.INVALID) return false;
                if (!Predicates.identical(xa.type, y.type)) {
                    errorf(xa, INVALID_OP + expr(call) + " (mismatched types " + typeString(xa.type) + " and " + typeString(y.type) + ")");
                    return false;
                }
                Type res;
                if (Predicates.isUntyped(xa.type)) {
                    res = Universe.UNTYPED_COMPLEX;
                } else if (Predicates.isBasic(xa.type, Type.IS_FLOAT)) {
                    res = ((Basic) xa.type.under()).kind == Kind.FLOAT32 ? Universe.COMPLEX64 : Universe.COMPLEX128;
                } else {
                    errorf(xa, INVALID_ARG + "arguments have type " + typeString(xa.type) + ", expected floating-point");
                    return false;
                }
                if (xa.mode == Mode.CONSTANT && y.mode == Mode.CONSTANT) {
                    x.mode = Mode.CONSTANT;
                    x.val = Constant.ofComplex(xa.val.toFloat(), y.val.toFloat());
                } else {
                    x.mode = Mode.VALUE;
                    if (Predicates.isUntyped(xa.type)) {
                        res = Universe.COMPLEX128;
                        convertUntyped(xa, Universe.FLOAT64);
                        convertUntyped(y, Universe.FLOAT64);
                    }
                }
                x.type = res;
                return true;
            }
            case REAL, IMAG -> {
                var xa = args.get(0);
                if (Predicates.isUntyped(xa.type) && xa.mode == Mode.CONSTANT) {
                    x.mode = Mode.CONSTANT;
                    x.val = id == Obj.BuiltinId.REAL ? xa.val.real() : xa.val.imag();
                    x.type = Universe.UNTYPED_FLOAT;
                    return true;
                }
                if (!Predicates.isBasic(xa.type, Type.IS_COMPLEX)) {
                    errorf(xa, INVALID_ARG + "argument has type " + typeString(xa.type) + ", expected complex type");
                    return false;
                }
                var k = ((Basic) xa.type.under()).kind;
                x.type = k == Kind.COMPLEX64 ? Universe.FLOAT32 : Universe.FLOAT64;
                if (xa.mode == Mode.CONSTANT) {
                    x.mode = Mode.CONSTANT;
                    x.val = id == Obj.BuiltinId.REAL ? xa.val.real() : xa.val.imag();
                } else {
                    x.mode = Mode.VALUE;
                }
                return true;
            }
            case COPY -> {
                var xa = args.get(0);
                var y = args.get(1);
                var dst = Predicates.coreType(xa.type) instanceof Type.Slice d ? d : null;
                var src0 = Predicates.coreString(y.type);
                if (src0 != null && Predicates.isBasic(src0, Type.IS_STRING)) src0 = new Type.Slice(Universe.BYTE);
                var srcs = src0 instanceof Type.Slice s ? s : null;
                if (dst == null || srcs == null) {
                    errorf(xa, INVALID_ARG + "copy expects slice arguments; found " + operandString(xa) + " and " + operandString(y));
                    return false;
                }
                if (!Predicates.identical(dst.elem, srcs.elem)) {
                    errorf(xa, INVALID_ARG + "arguments to copy " + operandString(xa) + " and " + operandString(y) + " have different element types "
                        + typeString(dst.elem) + " and " + typeString(srcs.elem));
                    return false;
                }
                if (Predicates.isUntyped(y.type)) convertUntyped(y, Universe.STRING);
                x.mode = Mode.VALUE;
                x.type = Universe.INT;
                return true;
            }
            case DELETE -> {
                var xa = args.get(0);
                var u = Predicates.coreType(xa.type);
                if (!(u instanceof Type.MapT m)) {
                    errorf(xa, INVALID_ARG + operandString(xa) + " is not a map");
                    return false;
                }
                var k = args.get(1);
                assignment(k, m.key, "argument to delete");
                if (k.mode == Mode.INVALID) return false;
                x.mode = Mode.NOVALUE;
                return true;
            }
            case MAKE -> {
                var arg0 = argList.get(0);
                var t = varType(arg0);
                if (t == Universe.INVALID) return false;
                var ct = Predicates.coreType(t);
                int mn;
                if (ct instanceof Type.Slice) {
                    mn = 2;
                } else if (ct instanceof Type.MapT || ct instanceof Type.Chan) {
                    mn = 1;
                } else if (ct == null) {
                    errorf(arg0, INVALID_ARG + "cannot make " + expr(arg0) + ": no core type");
                    return false;
                } else {
                    errorf(arg0, INVALID_ARG + "cannot make " + expr(arg0) + "; type must be slice, map, or channel");
                    return false;
                }
                if (nargs < mn || mn + 1 < nargs) {
                    errorf(call, INVALID_OP + expr(call) + " expects " + mn + " or " + (mn + 1) + " arguments; found " + nargs);
                    return false;
                }
                var sizes = new ArrayList<Long>();
                for (var arg : argList.subList(1, argList.size())) {
                    var v = index(arg, -1);
                    if (v >= 0) sizes.add(v);
                }
                if (sizes.size() == 2 && sizes.get(0) > sizes.get(1)) {
                    errorf(argList.get(1), INVALID_ARG + "length and capacity swapped");
                }
                x.mode = Mode.VALUE;
                x.type = t;
                return true;
            }
            case MAX, MIN -> {
                var greater = id == Obj.BuiltinId.MAX;
                for (var i = 0; i < args.size(); i++) {
                    var a = args.get(i);
                    if (!Predicates.isOrdered(a.type)) {
                        errorf(a, INVALID_ARG + operandString(a) + " cannot be ordered");
                        return false;
                    }
                    if (i == 0) {
                        x.set(a);
                        continue;
                    }
                    matchTypes(x, a);
                    if (x.mode == Mode.INVALID) return false;
                    if (!Predicates.identical(x.type, a.type)) {
                        var ae = a.expr;
                        errorf(a, INVALID_ARG + "mismatched types " + typeString(x.type) + " (previous argument) and " + typeString(a.type) + " (type of " + (ae == null ? "" : expr(ae)) + ")");
                        return false;
                    }
                    if (x.mode == Mode.CONSTANT && a.mode == Mode.CONSTANT) {
                        if (Constant.compare(greater ? Op.GTR : Op.LSS, a.val, x.val)) x.set(a);
                    } else {
                        x.mode = Mode.VALUE;
                    }
                }
                if (x.mode != Mode.CONSTANT) {
                    x.mode = Mode.VALUE;
                    assignment(x, Universe.EMPTY_INTERFACE, "argument to built-in " + name);
                    if (x.mode == Mode.INVALID) return false;
                }
                for (var a : args) {
                    var ae = a.expr;
                    if (ae != null) updateExprType(ae, x.type, true);
                }
                x.expr = call;
                return true;
            }
            case NEW -> {
                var t = varType(argList.get(0));
                if (t == Universe.INVALID) return false;
                x.mode = Mode.VALUE;
                x.type = new Type.Pointer(t);
                return true;
            }
            case PANIC -> {
                isPanic.put(call, true);
                if (x0 != null) assignment(x0, Universe.EMPTY_INTERFACE, "argument to panic");
                if (x0 != null && x0.mode == Mode.INVALID) return false;
                x.mode = Mode.NOVALUE;
                return true;
            }
            case PRINT, PRINTLN -> {
                for (var a : args) {
                    assignment(a, null, "argument to built-in " + name);
                    if (a.mode == Mode.INVALID) return false;
                }
                x.mode = Mode.NOVALUE;
                return true;
            }
            case RECOVER -> {
                var f = fn;
                if (f != null) info.hasRecover.put(f.node, true);
                x.mode = Mode.VALUE;
                x.type = Universe.EMPTY_INTERFACE;
                return true;
            }
            default -> {
                return false;
            }
        }
    }
}
