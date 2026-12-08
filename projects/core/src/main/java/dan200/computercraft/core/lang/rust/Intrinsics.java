// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.rust.Ast.*;
import dan200.computercraft.core.lang.rust.Checker.Callee;
import dan200.computercraft.core.lang.rust.Checker.CalleeKind;
import dan200.computercraft.core.lang.rust.Types.*;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class Intrinsics {
    static final Set<String> INLINE_MUTATORS = Set.of("string_push_str", "string_push", "string_clear", "string_truncate", "string_pop", "string_insert", "string_insert_str", "string_remove");

    private final Codegen cg;

    Intrinsics(Codegen cg) {
        this.cg = cg;
    }

    static String luaString(String s) {
        var out = new StringBuilder("\"");
        var i = 0;
        while (i < s.length()) {
            var c = s.charAt(i);
            var step = 1;
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\0' -> out.append("\\0");
                default -> {
                    if (c < 32 || c == 127) {
                        out.append(String.format("\\%03d", (int) c));
                    } else if (c < 128) {
                        out.append(c);
                    } else {
                        var cp = Character.codePointAt(s, i);
                        step = Character.charCount(cp);
                        for (var b : new String(Character.toChars(cp)).getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
                            out.append(String.format("\\%03d", b & 0xFF));
                        }
                    }
                }
            }
            i += step;
        }
        return out.append('"').toString();
    }

    static String luaKey(String name) {
        if (name.matches("[A-Za-z_][A-Za-z0-9_]*") && !Set.of("and", "break", "do", "else", "elseif", "end", "false", "for",
            "function", "goto", "if", "in", "local", "nil", "not", "or", "repeat", "return", "then", "true", "until", "while").contains(name)) {
            return name;
        }
        return "[" + luaString(name) + "]";
    }

    static String number(double d) {
        if (Double.isNaN(d)) return "(0/0)";
        if (Double.isInfinite(d)) return d > 0 ? "math.huge" : "-math.huge";
        if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
        return Double.toString(d).replace("E", "e");
    }

    static String kindName(Ty t) {
        if (t instanceof Prim p) return p.kind().name;
        if (t instanceof AdtTy at && at.def().isCLike()) return "i64";
        return "f64";
    }

    private static boolean isInt(Ty t) {
        return t instanceof Prim p && p.kind().integer;
    }

    static boolean isWide(Ty t) {
        if (!(t instanceof Prim p)) return false;
        return switch (p.kind()) {
            case I64, U64, ISIZE, USIZE, I128, U128 -> true;
            default -> false;
        };
    }

    private static boolean isFloat(Ty t) {
        return t instanceof Prim p && p.kind().isFloat();
    }

    private static boolean isF32(Ty t) {
        return t instanceof Prim p && p.kind() == PrimKind.F32;
    }

    private static String checked(String v, Ty t, String op) {
        if (!isInt(t)) return v;
        var kind = ((Prim) t).kind();
        if (kind == PrimKind.I128 || kind == PrimKind.U128 || kind == PrimKind.I64 || kind == PrimKind.ISIZE) {
            return "rt.ck64(" + v + ", \"" + op + "\")";
        }
        if (kind == PrimKind.U64 || kind == PrimKind.USIZE) return "rt.cku(" + v + ", \"" + op + "\")";
        return "rt.ck(" + v + ", " + (long) kind.min() + ", " + (long) kind.max() + ", \"" + op + "\")";
    }

    String binary(BinOp op, String l, String r, Ty lt, Ty rt) {
        if (op.isComparison()) {
            if (lt.equals(Types.BOOL) && (op == BinOp.LT || op == BinOp.LE || op == BinOp.GT || op == BinOp.GE)) {
                return "rt.bool_cmp(" + l + ", " + r + ", \"" + op.symbol + "\")";
            }
            var sym = op == BinOp.NE ? "~=" : op.symbol;
            return "(" + l + " " + sym + " " + r + ")";
        }
        if (lt.equals(Types.BOOL)) {
            return switch (op) {
                case BIT_AND -> "(" + l + " and " + r + ")";
                case BIT_OR -> "(" + l + " or " + r + ")";
                case BIT_XOR -> "(" + l + " ~= " + r + ")";
                default -> "nil";
            };
        }
        if (isFloat(lt)) {
            var v = switch (op) {
                case ADD -> "(" + l + " + " + r + ")";
                case SUB -> "(" + l + " - " + r + ")";
                case MUL -> "(" + l + " * " + r + ")";
                case DIV -> "(" + l + " / " + r + ")";
                case REM -> "math.fmod(" + l + ", " + r + ")";
                default -> "nil";
            };
            return isF32(lt) ? "rt.f32(" + v + ")" : v;
        }
        var kind = kindName(lt);
        var constant = r.matches("[0-9]+") && !r.equals("0") ? r : null;
        var prim = lt instanceof Prim p ? p.kind() : null;
        var fastKind = prim != null && (!isWide(lt) || prim == PrimKind.USIZE);
        if (constant != null && prim != null && fastKind) {
            if (op == BinOp.REM) return prim.signed ? "fmod(" + l + ", " + constant + ")" : "(" + l + " % " + constant + ")";
            if (op == BinOp.DIV && !prim.signed) return "floor(" + l + " / " + constant + ")";
        }
        if (prim == PrimKind.USIZE && (op == BinOp.ADD || op == BinOp.MUL)) return "(" + l + (op == BinOp.ADD ? " + " : " * ") + r + ")";
        if (prim == PrimKind.USIZE && op == BinOp.SUB) return "rt.cku((" + l + " - " + r + "), \"subtract\")";
        if (isWide(lt)) {
            switch (op) {
                case ADD:
                    return "rt.iadd(" + l + ", " + r + ", \"" + kind + "\")";
                case SUB:
                    return "rt.isub(" + l + ", " + r + ", \"" + kind + "\")";
                case MUL:
                    return "rt.imul(" + l + ", " + r + ", \"" + kind + "\")";
                default:
                    break;
            }
        }
        return switch (op) {
            case ADD -> checked("(" + l + " + " + r + ")", lt, "add");
            case SUB -> checked("(" + l + " - " + r + ")", lt, "subtract");
            case MUL -> checked("(" + l + " * " + r + ")", lt, "multiply");
            case DIV -> "rt.idiv(" + l + ", " + r + ", \"" + kind + "\")";
            case REM -> "rt.irem(" + l + ", " + r + ", \"" + kind + "\")";
            case BIT_AND -> "rt.band(" + l + ", " + r + ", \"" + kind + "\")";
            case BIT_OR -> "rt.bor(" + l + ", " + r + ", \"" + kind + "\")";
            case BIT_XOR -> "rt.bxor(" + l + ", " + r + ", \"" + kind + "\")";
            case SHL -> "rt.shl(" + l + ", " + r + ", \"" + kind + "\")";
            case SHR -> "rt.shr(" + l + ", " + r + ", \"" + kind + "\")";
            default -> "nil";
        };
    }

    String unary(UnOp op, String v, Ty t) {
        if (op == UnOp.NOT) {
            if (t.equals(Types.BOOL)) return "not " + FnGen.wrap(v);
            return "rt.bnot(" + v + ", \"" + kindName(t) + "\")";
        }
        if (isFloat(t)) return "(-" + FnGen.wrap(v) + ")";
        if (isWide(t)) return "rt.ineg(" + v + ", \"" + kindName(t) + "\")";
        return checked("(-" + FnGen.wrap(v) + ")", t, "negate");
    }

    String cast(String v, Ty from, Ty to) {
        if (from.equals(to)) return v;
        if (from instanceof Prim fp && to instanceof Prim tp) {
            var f = fp.kind();
            var t = tp.kind();
            if (f == PrimKind.CHAR && t.integer) {
                if (t.max() >= 0x10FFFF) return "rt.ord(" + v + ")";
                return "rt.cast_int(rt.ord(" + v + "), \"" + t.name + "\")";
            }
            if (f == PrimKind.U8 && t == PrimKind.CHAR) return "rt.chr(" + v + ")";
            if (f == PrimKind.BOOL && t.integer) return "(" + v + " and 1 or 0)";
            if (f.integer && t.integer && t.min() <= f.min() && t.max() >= f.max()) return v;
            if (f.integer && t.integer) return "rt.cast_int(" + v + ", \"" + t.name + "\")";
            if (f.isFloat() && t.integer) return "rt.f2i(" + v + ", \"" + t.name + "\")";
            var asFloat = isWide(from) ? "rt.tofloat(" + v + ")" : v;
            if (t == PrimKind.F32) return "rt.f32(" + asFloat + ")";
            if (t == PrimKind.F64) return asFloat;
            return v;
        }
        if (from instanceof AdtTy at && at.def().isCLike() && to instanceof Prim tp) return "rt.cast_int(" + v + ", \"" + tp.kind().name + "\")";
        return v;
    }

    @Nullable String call(FnGen g, Callee callee, List<String> a, List<Ty> argTypes, Ty ret, @Nullable Expr site) {
        var fn = callee.fn();
        var luaName = fn.luaName;
        if (luaName != null) return luaCall(g, luaName, a, argTypes, ret);
        var name = fn.intrinsic;
        if (name == null) return null;
        var targs = callee.typeArgs();
        Ty self = argTypes.isEmpty() ? Types.ERROR : g.derefType(argTypes.get(0));
        var arg0 = a.isEmpty() ? "nil" : a.get(0);
        var arg1 = a.size() > 1 ? a.get(1) : "nil";
        var arg2 = a.size() > 2 ? a.get(2) : "nil";
        Ty t0 = targs.isEmpty() ? Types.ERROR : targs.get(0);

        if (name.startsWith("derive_")) return derive(g, name, fn, targs, a, argTypes, ret);

        switch (name) {
            case "mem_drop": {
                var t = argTypes.isEmpty() ? Types.ERROR : argTypes.get(0);
                if (!cg.needsDrop(t)) return "nil";
                return cg.dropFn(t) + "(" + arg0 + ")";
            }
            case "identity":
            case "copy":
            case "string_identity":
                return identity(g, arg0, argTypes, ret);
            case "eq":
                return "(" + derefArg(g, arg0, argTypes, 0) + " == " + derefArg(g, arg1, argTypes, 1) + ")";
            case "ne":
                return "(" + derefArg(g, arg0, argTypes, 0) + " ~= " + derefArg(g, arg1, argTypes, 1) + ")";
            case "lt":
            case "le":
            case "gt":
            case "ge": {
                var sym = switch (name) {
                    case "lt" -> "<";
                    case "le" -> "<=";
                    case "gt" -> ">";
                    default -> ">=";
                };
                if (self.equals(Types.BOOL)) return "rt.bool_cmp(" + derefArg(g, arg0, argTypes, 0) + ", " + derefArg(g, arg1, argTypes, 1) + ", \"" + sym + "\")";
                return "(" + derefArg(g, arg0, argTypes, 0) + " " + sym + " " + derefArg(g, arg1, argTypes, 1) + ")";
            }
            case "partial_cmp":
                return "rt.partial_cmp(" + derefArg(g, arg0, argTypes, 0) + ", " + derefArg(g, arg1, argTypes, 1) + ")";
            case "cmp":
                return "rt.cmp(" + derefArg(g, arg0, argTypes, 0) + ", " + derefArg(g, arg1, argTypes, 1) + ")";
            case "num_max":
                return "rt.max(" + arg0 + ", " + arg1 + ")";
            case "num_min":
                return "rt.min(" + arg0 + ", " + arg1 + ")";
            case "num_clamp":
                return "rt.clamp(" + arg0 + ", " + arg1 + ", " + arg2 + ")";
            case "add":
            case "sub":
            case "mul":
            case "div":
            case "rem":
            case "bitand":
            case "bitor":
            case "bitxor":
            case "shl":
            case "shr":
                return binary(binOp(name), arg0, arg1, self, argTypes.size() > 1 ? g.derefType(argTypes.get(1)) : self);
            case "add_assign":
            case "sub_assign":
            case "mul_assign":
            case "div_assign":
            case "rem_assign":
            case "bitand_assign":
            case "bitor_assign":
            case "bitxor_assign": {
                var op = binOp(name.substring(0, name.length() - 7));
                var place = FnGen.Place.ref(g.spill(arg0));
                g.w.line(place.write() + " = " + binary(op, place.read(), arg1, self, self));
                return "nil";
            }
            case "neg":
                return unary(UnOp.NEG, arg0, self);
            case "not":
                return unary(UnOp.NOT, arg0, self);
            case "num_cast":
                return cast(arg0, g.derefType(argTypes.get(0)), ret);
            case "int_try_from":
                return "rt.int_try_from(" + arg0 + ", \"" + kindName(ret instanceof AdtTy at && !at.args().isEmpty() ? at.args().get(0) : Types.ERROR) + "\")";
            case "panic_str":
                return "rt.panic(" + derefArg(g, arg0, argTypes, 0) + ")";
            case "mem_swap":
                return memSwap(g, a, t0);
            case "mem_replace":
                return memReplace(g, a, t0);
            case "size_of":
                return "8";
            case "format_args":
                return arg0;
            case "box_dyn_error": {
                var concrete = g.derefType(argTypes.get(0));
                var dyn = errorDyn(ret);
                if (dyn == null) return arg0;
                return "{d = " + arg0 + ", vt = " + g.vtable(concrete, dyn) + "}";
            }
            case "box_dyn_error_str": {
                var dyn = errorDyn(ret);
                if (dyn == null) return arg0;
                var errorModule = cg.ck.res.resolveModulePath(List.of("error"), cg.ck.res.stdRoot, Resolver.Ns.TYPE, true);
                if (errorModule instanceof ModuleDef m && m.types.get("StringError") instanceof AdtDef se) {
                    return "{d = {" + derefArg(g, arg0, argTypes, 0) + "}, vt = " + g.vtable(new AdtTy(se, List.of()), dyn) + "}";
                }
                return arg0;
            }
            default:
                break;
        }

        if (name.startsWith("fmt_")) return fmtIntrinsic(g, name, a, argTypes, self);
        if (name.startsWith("int_")) return intIntrinsic(name, a, self, ret);
        if (name.startsWith("float_")) return floatIntrinsic(name, a, self);
        if (name.startsWith("map_") || name.startsWith("set_")) return mapIntrinsic(g, name, a, argTypes, targs, ret);
        if (name.startsWith("cell_") || name.startsWith("rc_") || name.startsWith("weak_") || name.equals("ref_mut_deref")) {
            return cellIntrinsic(g, name, a, argTypes, targs, ret);
        }
        if (name.startsWith("string_")) return stringIntrinsic(g, name, a, argTypes, ret);
        if (name.equals("vec_pop") || name.equals("deque_pop_back") || name.equals("deque_pop_front") || name.equals("heap_pop")
            || name.equals("veciter_next") || name.equals("veciter_next_back") || name.equals("slice_iter_next") || name.equals("slice_iter_next_back")
            || name.equals("deque_get") || name.equals("heap_peek")) {
            return "rt." + name + "(" + String.join(", ", a) + extra(optionFlag(ret)) + ")";
        }
        if (name.equals("slice_iter_mut_next") || name.equals("slice_iter_mut_next_back") || name.equals("deque_get_mut")) {
            var elem = optionPayloadRef(ret);
            return "rt." + name + "(" + String.join(", ", a) + ", " + (elem == null || cg.isTable(elem) ? "true" : "false") + extra(optionFlag(ret)) + ")";
        }
        if (name.equals("slice_index_mut") || name.equals("deque_index_mut")) {
            var elem = ret instanceof RefTy rt ? rt.inner() : Types.ERROR;
            return "rt." + name + "(" + String.join(", ", a) + ", " + (cg.isTable(elem) ? "true" : "false") + ")";
        }
        if (name.equals("slice_fill")) return "rt.slice_fill(" + arg0 + ", " + arg1 + ", " + cloneFn(g, t0) + ")";
        if (name.equals("deque_remove")) return "rt.deque_remove(" + arg0 + ", " + arg1 + extra(optionFlag(ret)) + ")";
        if (name.equals("parse_float")) return "rt.parse_float(" + derefArg(g, arg0, argTypes, 0) + ", " + isF32(resultOk(ret)) + ")";
        if (name.equals("vec_dedup_by") || name.equals("vec_retain_mut") || name.equals("slice_chunks") || name.equals("map_iter_mut")) {
            var elem = t0;
            return "rt." + name + "(" + String.join(", ", a) + ", " + (cg.isTable(elem) ? "true" : "false") + ")";
        }
        if (name.equals("array_clone")) return "rt.vclone(" + derefArg(g, arg0, argTypes, 0) + ", " + cloneFn(g, t0) + ")";
        if (name.equals("array_default")) {
            var len = ret instanceof ArrayTy at ? at.len() : 0;
            return "rt.vfill_with(" + len + ", function() return " + defaultValue(g, t0) + " end)";
        }
        if (name.equals("heap_push") || name.equals("heap_new") || name.equals("heap_into_vec") || name.equals("heap_iter") || name.equals("heap_drain")
            || name.equals("heap_into_iter") || name.equals("heap_len") || name.equals("heap_clear")) {
            var all = new ArrayList<>(a);
            all.add(cmpFn(g, t0));
            return "rt." + name + "(" + String.join(", ", all) + ")";
        }
        if (name.startsWith("matcher_")) return "rt." + name + "(" + derefArg(g, arg0, argTypes, 0) + ")";
        if (name.equals("parse_int")) return "rt.parse_int(" + derefArg(g, arg0, argTypes, 0) + ", \"" + kindName(resultOk(ret)) + "\")";
        if (name.equals("parse_float")) return "rt.parse_float(" + derefArg(g, arg0, argTypes, 0) + ")";
        if (name.equals("step_forward") || name.equals("step_backward")) {
            if (isWide(self)) return "rt." + (name.equals("step_forward") ? "iadd" : "isub") + "(" + arg0 + ", " + arg1 + ", \"" + kindName(self) + "\")";
            return "rt.ck(" + arg0 + (name.equals("step_forward") ? " + " : " - ") + arg1 + ", " + (long) kindMin(self) + ", " + (long) kindMax(self) + ", \"add\")";
        }
        if (name.equals("step_between")) return "(" + derefArg(g, arg1, argTypes, 1) + " - " + derefArg(g, arg0, argTypes, 0) + ")";
        if (name.equals("range_bounds")) return "rt.range_bounds(" + derefArg(g, arg0, argTypes, 0) + ", " + arg1 + ")";
        if (name.equals("slice_sort_by")) return "rt.slice_sort_by(" + String.join(", ", a) + ")";
        if (name.equals("env_args")) return "rt.env_args()";
        if (name.equals("thread_sleep")) return "rt.sleep(" + arg0 + ")";
        if (name.equals("veciter_next") || name.equals("vec_into_iter")) return "rt." + name + "(" + String.join(", ", a) + ")";
        var args = new ArrayList<String>();
        for (var i = 0; i < a.size(); i++) args.add(name.startsWith("str_") || name.startsWith("char_") ? derefArg(g, a.get(i), argTypes, i) : a.get(i));
        return "rt." + name + "(" + String.join(", ", args) + ")";
    }

    private static double kindMin(Ty t) {
        return t instanceof Prim p ? Math.max(p.kind().min(), -9.007199254740992E15) : 0;
    }

    private static double kindMax(Ty t) {
        return t instanceof Prim p ? Math.min(p.kind().max(), 9.007199254740992E15) : 0;
    }

    private @Nullable DynTy errorDyn(Ty ret) {
        if (ret instanceof AdtTy at && !at.args().isEmpty() && at.args().get(0) instanceof DynTy d) return d;
        return null;
    }

    private Ty resultOk(Ty t) {
        return t instanceof AdtTy at && !at.args().isEmpty() ? at.args().get(0) : Types.ERROR;
    }

    private static String extra(@Nullable String flag) {
        return flag == null ? "" : ", " + flag;
    }

    private @Nullable String optionFlag(Ty ret) {
        if (ret instanceof AdtTy at && at.def().repr == Repr.OPTION && !at.args().isEmpty() && cg.optionBoxed(at.args().get(0))) return "true";
        return null;
    }

    private @Nullable Ty optionPayloadRef(Ty ret) {
        if (ret instanceof AdtTy at && at.def().repr == Repr.OPTION && !at.args().isEmpty() && at.args().get(0) instanceof RefTy rt) return rt.inner();
        return null;
    }

    private static BinOp binOp(String method) {
        return switch (method) {
            case "add" -> BinOp.ADD;
            case "sub" -> BinOp.SUB;
            case "mul" -> BinOp.MUL;
            case "div" -> BinOp.DIV;
            case "rem" -> BinOp.REM;
            case "bitand" -> BinOp.BIT_AND;
            case "bitor" -> BinOp.BIT_OR;
            case "bitxor" -> BinOp.BIT_XOR;
            case "shl" -> BinOp.SHL;
            default -> BinOp.SHR;
        };
    }

    private String identity(FnGen g, String arg0, List<Ty> argTypes, Ty ret) {
        if (argTypes.isEmpty()) return arg0;
        var argTy = argTypes.get(0);
        if (ret instanceof RefTy rr && rr.mut() && !cg.isTable(rr.inner())) {
            if (argTy instanceof RefTy ar && ar.mut()) {
                if (ar.inner() instanceof AdtTy at && at.def().repr == Repr.REF_MUT) return "rt.get(" + arg0 + ")";
                return arg0;
            }
            if (!(argTy instanceof RefTy)) return "{{" + arg0 + "}, 1}";
        }
        return derefArg(g, arg0, argTypes, 0);
    }

    private String derefArg(FnGen g, String v, List<Ty> types, int i) {
        if (i >= types.size()) return v;
        return g.derefValue(v, types.get(i));
    }

    private String memSwap(FnGen g, List<String> a, Ty t) {
        if (cg.isTable(t)) return "rt.swap_tables(" + a.get(0) + ", " + a.get(1) + ")";
        return "rt.swap_refs(" + a.get(0) + ", " + a.get(1) + ")";
    }

    private String memReplace(FnGen g, List<String> a, Ty t) {
        if (cg.isTable(t)) return "rt.replace_table(" + a.get(0) + ", " + a.get(1) + ")";
        return "rt.replace_ref(" + a.get(0) + ", " + a.get(1) + ")";
    }

    private String intIntrinsic(String name, List<String> a, Ty self, Ty ret) {
        var kind = "\"" + kindName(self) + "\"";
        var args = String.join(", ", a);
        return switch (name) {
            case "int_checked_add", "int_checked_sub", "int_checked_mul", "int_checked_div", "int_checked_rem", "int_checked_pow",
                 "int_wrapping_add", "int_wrapping_sub", "int_wrapping_mul", "int_wrapping_div", "int_wrapping_rem", "int_wrapping_pow",
                 "int_saturating_add", "int_saturating_sub", "int_saturating_mul", "int_saturating_pow",
                 "int_overflowing_add", "int_overflowing_sub", "int_overflowing_mul", "int_pow", "int_rem_euclid", "int_div_euclid",
                 "int_abs_diff", "int_count_ones", "int_count_zeros", "int_leading_zeros", "int_trailing_zeros", "int_rotate_left",
                 "int_rotate_right", "int_isqrt", "int_ilog", "int_ilog2", "int_ilog10", "int_is_power_of_two", "int_next_power_of_two",
                 "int_midpoint", "int_to_le_bytes", "int_abs", "int_unsigned_abs", "int_signum", "int_checked_neg", "int_checked_abs",
                 "int_wrapping_neg" ->
                "rt." + name + "(" + args + ", " + kind + ")";
            case "int_from_str_radix" -> "rt.int_from_str_radix(" + args + ", \"" + kindName(resultOk(ret)) + "\")";
            default -> "rt." + name + "(" + args + ")";
        };
    }

    private String floatIntrinsic(String name, List<String> a, Ty self) {
        var args = String.join(", ", a);
        var v = "rt." + name + "(" + args + ")";
        return isF32(self) && !name.startsWith("float_is") && !name.equals("float_total_cmp") && !name.equals("float_to_bits") ? "rt.f32(" + v + ")" : v;
    }

    private String stringIntrinsic(FnGen g, String name, List<String> a, List<Ty> argTypes, Ty ret) {
        switch (name) {
            case "string_new":
                return "\"\"";
            case "string_concat":
                return "(" + a.get(0) + " .. " + derefArg(g, a.get(1), argTypes, 1) + ")";
            case "string_push_str":
                return "rt.string_push_str(" + a.get(0) + ", " + derefArg(g, a.get(1), argTypes, 1) + ")";
            case "string_capacity":
                return "#" + derefArg(g, a.get(0), argTypes, 0);
            default: {
                var args = new ArrayList<String>();
                for (var i = 0; i < a.size(); i++) {
                    var isMutSelf = i == 0 && !argTypes.isEmpty() && argTypes.get(0) instanceof RefTy rt && rt.mut();
                    args.add(isMutSelf ? a.get(i) : derefArg(g, a.get(i), argTypes, i));
                }
                return "rt." + name + "(" + String.join(", ", args) + ")";
            }
        }
    }

    @Nullable String inlineMutator(FnGen g, MethodCallExpr mc, String intrinsic) {
        var recv = mc.receiver();
        while (recv instanceof ParenExpr p) recv = p.expr();
        if (!(recv instanceof PathExpr pe) || !(g.body.res.get(pe) instanceof Local local)) return null;
        var recvTy = g.typeOf(recv);
        if (recvTy instanceof RefTy) return null;
        var place = g.place(recv);
        if (place.kind != FnGen.Place.Kind.LOCAL && place.kind != FnGen.Place.Kind.CELL) return null;
        var target = place.write();
        var args = new ArrayList<String>();
        for (var arg : mc.args()) args.add(g.derefValue(g.exprMove(arg), g.typeOf(arg)));
        switch (intrinsic) {
            case "string_push_str":
                g.w.line(target + " = " + target + " .. " + args.get(0));
                return "nil";
            case "string_push":
                g.w.line(target + " = " + target + " .. " + args.get(0));
                return "nil";
            case "string_clear":
                g.w.line(target + " = \"\"");
                return "nil";
            case "string_truncate":
                g.w.line(target + " = rt.str_truncate(" + target + ", " + args.get(0) + ")");
                return "nil";
            case "string_pop": {
                var r = g.tmp();
                g.w.line("local " + r);
                g.w.line(target + ", " + r + " = rt.str_pop(" + target + ")");
                return r;
            }
            case "string_insert":
            case "string_insert_str":
                g.w.line(target + " = rt.str_insert(" + target + ", " + args.get(0) + ", " + args.get(1) + ")");
                return "nil";
            case "string_remove": {
                var r = g.tmp();
                g.w.line("local " + r);
                g.w.line(target + ", " + r + " = rt.str_remove(" + target + ", " + args.get(0) + ")");
                return r;
            }
            default:
                return null;
        }
    }

    private String mapIntrinsic(FnGen g, String name, List<String> a, List<Ty> argTypes, List<Ty> targs, Ty ret) {
        var mapTy = argTypes.isEmpty() ? Types.ERROR : g.derefType(argTypes.get(0));
        if (name.equals("map_new") || name.equals("set_new")) mapTy = ret;
        Ty key = Types.ERROR;
        Ty value = Types.UNIT;
        var ordered = false;
        if (mapTy instanceof AdtTy at && !at.args().isEmpty()) {
            key = at.args().get(0);
            if (at.args().size() > 1) value = at.args().get(1);
            ordered = at.def().repr == Repr.BTREEMAP || at.def().repr == Repr.BTREESET;
        }
        var keyFn = keyFn(g, key);
        var cmp = ordered ? cmpFn(g, key) : "nil";
        if (name.equals("map_new") || name.equals("set_new")) return "rt." + name + "(" + keyFn + ", " + cmp + ")";
        var args = new ArrayList<String>();
        for (var i = 0; i < a.size(); i++) {
            args.add(i == 0 ? a.get(i) : derefArg(g, a.get(i), argTypes, i));
        }
        var flags = new ArrayList<String>();
        if (name.equals("map_get_mut") || name.equals("map_values_mut") || name.equals("map_iter_mut") || name.equals("map_insert_get_mut") || name.equals("map_retain")) {
            flags.add(cg.isTable(value) ? "true" : "false");
        }
        var opt = optionFlag(ret);
        if (opt != null) {
            if (flags.isEmpty() && (name.equals("map_get_mut") || name.equals("map_values_mut"))) flags.add("false");
            flags.add("true");
        }
        var all = new ArrayList<>(args);
        all.addAll(flags);
        return "rt." + name + "(" + String.join(", ", all) + ")";
    }

    private String cellIntrinsic(FnGen g, String name, List<String> a, List<Ty> argTypes, List<Ty> targs, Ty ret) {
        var arg0 = a.isEmpty() ? "nil" : a.get(0);
        var inner = targs.isEmpty() ? Types.ERROR : targs.get(0);
        switch (name) {
            case "cell_new":
                return "{" + arg0 + "}";
            case "cell_borrow":
                return g.derefValue(arg0, argTypes.get(0)) + "[1]";
            case "cell_get": {
                var v = g.derefValue(arg0, argTypes.get(0)) + "[1]";
                return cg.isCopyTable(inner) ? cg.copyOf(inner, v) : v;
            }
            case "cell_borrow_mut": {
                var cell = g.derefValue(arg0, argTypes.get(0));
                return cg.isTable(inner) ? cell + "[1]" : "{" + cell + ", 1}";
            }
            case "cell_set": {
                var cell = g.spill(g.derefValue(arg0, argTypes.get(0)));
                g.w.line(cell + "[1] = " + a.get(1));
                return "nil";
            }
            case "cell_replace": {
                var cell = g.spill(g.derefValue(arg0, argTypes.get(0)));
                var old = g.tmp();
                g.w.line("local " + old + " = " + cell + "[1]");
                g.w.line(cell + "[1] = " + a.get(1));
                return old;
            }
            case "cell_into_inner":
                return arg0 + "[1]";
            case "ref_mut_deref":
                return cg.isTable(inner) ? g.derefValue(arg0, argTypes.get(0)) : "rt.get(" + g.derefValue(arg0, argTypes.get(0)) + ")";
            case "rc_new":
                return "{" + arg0 + ", 1, 0}";
            case "rc_clone": {
                var rc = g.spill(g.derefValue(arg0, argTypes.get(0)));
                g.w.line(rc + "[2] = " + rc + "[2] + 1");
                return rc;
            }
            case "rc_deref":
                return g.derefValue(arg0, argTypes.get(0)) + "[1]";
            case "rc_strong_count":
                return g.derefValue(arg0, argTypes.get(0)) + "[2]";
            case "weak_strong_count":
                return "rt.weak_strong_count(" + g.derefValue(arg0, argTypes.get(0)) + ")";
            case "rc_get_mut":
                return "rt.rc_get_mut(" + g.derefValue(arg0, argTypes.get(0)) + ", " + cg.isTable(inner) + ")";
            case "rc_make_mut":
                return "rt.rc_make_mut(" + arg0 + ", " + cloneFn(g, inner) + ", " + cg.isTable(inner) + ")";
            default:
                return "rt." + name + "(" + String.join(", ", a) + ")";
        }
    }

    private String fmtIntrinsic(FnGen g, String name, List<String> a, List<Ty> argTypes, Ty self) {
        var value = derefArg(g, a.get(0), argTypes, 0);
        var f = a.size() > 1 ? a.get(1) : "nil";
        switch (name) {
            case "fmt_display_int":
                return "rt.fwrite(" + f + ", rt.fmt_int(" + value + ", " + f + ".spec))";
            case "fmt_display_float":
                return "rt.fwrite(" + f + ", rt.fmt_float(" + value + ", " + f + ".spec, false, " + isF32(self) + "))";
            case "fmt_debug_float":
                return "rt.fwrite(" + f + ", rt.fmt_float(" + value + ", " + f + ".spec, true, " + isF32(self) + "))";
            case "fmt_display_str":
                return "rt.fwrite(" + f + ", rt.fmt_str(" + value + ", " + f + ".spec))";
            case "fmt_debug_str":
                return "rt.fwrite(" + f + ", rt.fmt_str(rt.debug_str(" + value + "), " + f + ".spec))";
            case "fmt_debug_char":
                return "rt.fwrite(" + f + ", rt.fmt_str(rt.debug_char(" + value + "), " + f + ".spec))";
            case "fmt_display_bool":
                return "rt.fwrite(" + f + ", rt.fmt_str(tostring(" + value + "), " + f + ".spec))";
            case "fmt_radix":
                return "rt.fwrite(" + f + ", rt.fmt_radix(" + value + ", " + f + ".spec, \"" + kindName(self) + "\"))";
            case "fmt_exp":
                return "rt.fwrite(" + f + ", rt.fmt_exp(" + value + ", " + f + ".spec))";
            case "fmt_write_str":
                return "rt.fwrite(" + a.get(0) + ", " + derefArg(g, a.get(1), argTypes, 1) + ")";
            case "fmt_pad":
                return "rt.fwrite(" + a.get(0) + ", rt.fmt_str(" + derefArg(g, a.get(1), argTypes, 1) + ", " + a.get(0) + ".spec))";
            case "fmt_alternate":
                return "(" + a.get(0) + ".spec.alt == true)";
            case "fmt_width":
                return a.get(0) + ".spec.width";
            case "fmt_precision":
                return a.get(0) + ".spec.prec";
            case "fmt_fill":
                return "(" + a.get(0) + ".spec.fill or \" \")";
            case "fmt_sign_plus":
                return "(" + a.get(0) + ".spec.plus == true)";
            default:
                return "rt." + name + "(" + String.join(", ", a) + ")";
        }
    }

    private String luaCall(FnGen g, String luaName, List<String> a, List<Ty> argTypes, Ty ret) {
        var args = new ArrayList<String>();
        for (var i = 0; i < a.size(); i++) args.add(toLua(g, g.derefValue(a.get(i), argTypes.get(i)), g.derefType(argTypes.get(i))));
        var call = "rt.lua_call(" + luaString(luaName) + (args.isEmpty() ? "" : ", " + String.join(", ", args)) + ")";
        return fromLua(g, call, ret);
    }

    private String toLua(FnGen g, String v, Ty t) {
        if (t instanceof AdtTy at && at.def().repr == Repr.OPTION) return v;
        if (t instanceof AdtTy at && at.def().repr == Repr.VEC) return "rt.to_lua_list(" + v + ")";
        if (t instanceof SliceTy) return "rt.to_lua_list(rt.view_to_vec(" + v + "))";
        if (t instanceof AdtTy at && at.def().name.equals("Value")) return "rt.from_value(" + v + ")";
        return v;
    }

    private String fromLua(FnGen g, String call, Ty ret) {
        if (FnGen.isUnit(ret)) return call;
        if (ret instanceof TupleTy tt) return "rt.pack(" + tt.elems().size() + ", " + call + ")";
        if (ret instanceof AdtTy at && at.def().repr == Repr.VEC) return "rt.from_lua_list(" + call + ")";
        if (ret instanceof AdtTy at && at.def().name.equals("Value")) return "rt.to_value(" + call + ")";
        if (ret instanceof AdtTy at && at.def().repr == Repr.OPTION && !at.args().isEmpty()) {
            var inner = at.args().get(0);
            if (inner instanceof AdtTy it && it.def().name.equals("Value")) return "rt.to_value(" + call + ")";
            if (inner instanceof AdtTy it && it.def().repr == Repr.VEC) return "rt.from_lua_list_opt(" + call + ")";
            return call;
        }
        return "(" + call + ")";
    }

    private String derive(FnGen g, String name, FnDef fn, List<Ty> targs, List<String> a, List<Ty> argTypes, Ty ret) {
        var self = argTypes.isEmpty() ? ret : g.derefType(argTypes.get(0));
        if (!(self instanceof AdtTy adt)) return "nil";
        var def = adt.def();
        if (def.repr == Repr.STRING) {
            var x = a.isEmpty() ? "nil" : g.derefValue(a.get(0), argTypes.get(0));
            var y = a.size() < 2 ? "nil" : g.derefValue(a.get(1), argTypes.get(1));
            return switch (name) {
                case "derive_clone_clone" -> x;
                case "derive_partialeq_eq" -> "(" + x + " == " + y + ")";
                case "derive_partialord_partial_cmp", "derive_ord_cmp" -> "rt.cmp(" + x + ", " + y + ")";
                case "derive_default_default" -> "\"\"";
                case "derive_debug_fmt" -> "rt.fwrite(" + y + ", rt.fmt_str(rt.debug_str(" + x + "), " + y + ".spec))";
                default -> "nil";
            };
        }
        var key = name + ":" + Codegen.typeKey(List.of(self));
        var helper = cg.helper(key, h -> deriveHelper(g, name, adt, h));
        var args = new ArrayList<String>();
        for (var i = 0; i < a.size(); i++) args.add(g.derefValue(a.get(i), argTypes.get(i)));
        if (def.isCLike() && name.equals("derive_clone_clone")) return args.get(0);
        return helper + "(" + String.join(", ", args) + ")";
    }

    private String deriveHelper(FnGen g, String name, AdtTy adt, String h) {
        var def = adt.def();
        var out = new StringBuilder("H." + h + " = ");
        switch (name) {
            case "derive_clone_clone": {
                out.append("function(v)\n");
                if (def.isCLike()) {
                    out.append("  return v\n");
                } else if (def.repr == Repr.OPTION) {
                    var payload = adt.args().get(0);
                    if (cg.optionBoxed(payload)) {
                        out.append("  if v == nil then return nil end return {").append(cloneValue(g, payload, "v[1]")).append("}\n");
                    } else {
                        out.append("  if v == nil then return nil end return ").append(cloneValue(g, payload, "v")).append("\n");
                    }
                } else {
                    out.append("  local r = {}\n");
                    if (def.isEnum()) out.append("  r.tag = v.tag\n");
                    for (var variant : def.variants) {
                        if (def.isEnum()) out.append("  if v.tag == ").append(variant.index).append(" then\n");
                        for (var i = 0; i < variant.fields.size(); i++) {
                            var f = variant.fields.get(i);
                            var ft = fieldType(g, adt, f);
                            var k = fieldIndex(variant, i);
                            out.append("    r").append(k).append(" = ").append(cloneValue(g, ft, "v" + k)).append("\n");
                        }
                        if (def.isEnum()) out.append("  end\n");
                    }
                    out.append("  return r\n");
                }
                out.append("end");
                return out.toString();
            }
            case "derive_partialeq_eq": {
                out.append("function(a, b)\n");
                if (def.isCLike()) {
                    out.append("  return a == b\n");
                } else if (def.repr == Repr.OPTION) {
                    var payload = adt.args().get(0);
                    var boxed = cg.optionBoxed(payload);
                    out.append("  if a == nil or b == nil then return a == b end\n");
                    out.append("  return ").append(eqValue(g, payload, boxed ? "a[1]" : "a", boxed ? "b[1]" : "b")).append("\n");
                } else {
                    if (def.isEnum()) out.append("  if a.tag ~= b.tag then return false end\n");
                    for (var variant : def.variants) {
                        if (def.isEnum()) out.append("  if a.tag == ").append(variant.index).append(" then\n");
                        for (var i = 0; i < variant.fields.size(); i++) {
                            var f = variant.fields.get(i);
                            var ft = fieldType(g, adt, f);
                            var k = fieldIndex(variant, i);
                            out.append("    if not (").append(eqValue(g, ft, "a" + k, "b" + k)).append(") then return false end\n");
                        }
                        if (def.isEnum()) out.append("  end\n");
                    }
                    out.append("  return true\n");
                }
                out.append("end");
                return out.toString();
            }
            case "derive_partialord_partial_cmp":
            case "derive_ord_cmp": {
                var partial = name.startsWith("derive_partialord");
                out.append("function(a, b)\n");
                if (def.isCLike()) {
                    out.append("  return rt.").append(partial ? "partial_cmp" : "cmp").append("(a, b)\n");
                } else if (def.repr == Repr.OPTION) {
                    var payload = adt.args().get(0);
                    var boxed = cg.optionBoxed(payload);
                    out.append("  if a == nil then return b == nil and 0 or -1 end\n");
                    out.append("  if b == nil then return 1 end\n");
                    out.append("  return ").append(cmpValue(g, payload, boxed ? "a[1]" : "a", boxed ? "b[1]" : "b", partial)).append("\n");
                } else {
                    if (def.isEnum()) out.append("  if a.tag ~= b.tag then return a.tag < b.tag and -1 or 1 end\n");
                    for (var variant : def.variants) {
                        if (def.isEnum()) out.append("  if a.tag == ").append(variant.index).append(" then\n");
                        for (var i = 0; i < variant.fields.size(); i++) {
                            var f = variant.fields.get(i);
                            var ft = fieldType(g, adt, f);
                            var k = fieldIndex(variant, i);
                            out.append("    do local c = ").append(cmpValue(g, ft, "a" + k, "b" + k, partial)).append(" if c ~= 0 then return c end end\n");
                        }
                        if (def.isEnum()) out.append("  end\n");
                    }
                    out.append("  return 0\n");
                }
                out.append("end");
                return out.toString();
            }
            case "derive_hash_hash":
                return out.append("function() end").toString();
            case "derive_default_default": {
                out.append("function()\n  return ");
                if (def.isEnum()) {
                    VariantDef first = def.variants.isEmpty() ? null : def.variants.get(0);
                    out.append(first == null ? "nil" : g.construct(first, adt, List.of()));
                } else {
                    var variant = def.struct();
                    var fields = new ArrayList<String>();
                    for (var f : variant.fields) fields.add(defaultValue(g, fieldType(g, adt, f)));
                    out.append(g.construct(variant, adt, fields));
                }
                out.append("\nend");
                return out.toString();
            }
            case "derive_debug_fmt": {
                out.append("function(v, f)\n");
                if (def.repr == Repr.OPTION) {
                    var payload = adt.args().get(0);
                    var boxed = cg.optionBoxed(payload);
                    out.append("  if v == nil then return rt.fwrite(f, rt.fmt_str(\"None\", f.spec)) end\n");
                    out.append("  return rt.debug_tuple(f, \"Some\", {").append(boxed ? "v[1]" : "v").append("}, {").append(formatterFn(g, payload, "debug")).append("})\n");
                } else if (def.isCLike()) {
                    out.append("  local names = {");
                    for (var variant : def.variants) out.append("[").append(variant.discriminant).append("] = ").append(luaString(variant.name)).append(", ");
                    out.append("}\n  return rt.fwrite(f, rt.fmt_str(names[v], f.spec))\n");
                } else {
                    for (var variant : def.variants) {
                        if (def.isEnum()) out.append("  if v.tag == ").append(variant.index).append(" then\n");
                        var values = new ArrayList<String>();
                        var fmts = new ArrayList<String>();
                        var names = new ArrayList<String>();
                        for (var i = 0; i < variant.fields.size(); i++) {
                            var f = variant.fields.get(i);
                            values.add("v" + fieldIndex(variant, i));
                            fmts.add(formatterFn(g, fieldType(g, adt, f), "debug"));
                            names.add(luaString(f.name));
                        }
                        switch (variant.kind) {
                            case UNIT -> out.append("    do return rt.fwrite(f, rt.fmt_str(").append(luaString(variant.name)).append(", f.spec)) end\n");
                            case TUPLE -> out.append("    do return rt.debug_tuple(f, ").append(luaString(variant.name)).append(", {").append(String.join(", ", values))
                                .append("}, {").append(String.join(", ", fmts)).append("}) end\n");
                            case NAMED -> out.append("    do return rt.debug_struct(f, ").append(luaString(variant.name)).append(", {").append(String.join(", ", names))
                                .append("}, {").append(String.join(", ", values)).append("}, {").append(String.join(", ", fmts)).append("}) end\n");
                        }
                        if (def.isEnum()) out.append("  end\n");
                    }
                }
                out.append("end");
                return out.toString();
            }
            default:
                return out.append("function() end").toString();
        }
    }

    private Ty fieldType(FnGen g, AdtTy adt, FieldDef f) {
        return cg.mono(Infer.subst(f.type, Infer.mapOf(adt.def().generics, adt.args())), java.util.Map.of());
    }

    private static final java.util.Set<String> LUA_KEYWORDS = java.util.Set.of(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil",
        "not", "or", "repeat", "return", "then", "true", "until", "while"
    );

    private static String fieldIndex(VariantDef v, int i) {
        if (v.kind == StructKind.NAMED) {
            var name = v.fields.get(i).name;
            return name.matches("[A-Za-z_][A-Za-z0-9_]*") && !LUA_KEYWORDS.contains(name) ? "." + name : "[" + luaString(name) + "]";
        }
        return "[" + (i + 1) + "]";
    }

    String cloneValue(FnGen g, Ty t, String v) {
        if (!cg.isTable(t) && !(t instanceof AdtTy at && (at.def().repr == Repr.RC || at.def().repr == Repr.OPTION || at.def().repr == Repr.BOX))) return v;
        return cloneFn(g, t) + "(" + v + ")";
    }

    String cloneFn(FnGen g, Ty t) {
        if (!cg.isTable(t) && !(t instanceof AdtTy at && (at.def().repr == Repr.RC || at.def().repr == Repr.OPTION || at.def().repr == Repr.BOX))) {
            return "rt.identity";
        }
        var trait = cg.ck.langTraitOrNull("clone");
        if (trait == null) return "rt.copy";
        var method = trait.methods.get("clone");
        if (method == null) return "rt.copy";
        var callee = cg.solver.resolveTraitMethod(method, List.of(t));
        if (callee == null) return "rt.copy";
        if (callee.fn().intrinsic != null && callee.fn().intrinsic.equals("copy")) return "rt.identity";
        return "F." + cg.instance(callee.fn(), callee.typeArgs());
    }

    private String eqValue(FnGen g, Ty t, String a, String b) {
        if (!cg.isTable(t) && !(t instanceof AdtTy at && (at.def().repr == Repr.OPTION || at.def().repr == Repr.RC || at.def().repr == Repr.BOX))) return a + " == " + b;
        var trait = cg.ck.langTraitOrNull("eq");
        var method = trait == null ? null : trait.methods.get("eq");
        if (method == null) return "rt.deep_eq(" + a + ", " + b + ")";
        var callee = cg.solver.resolveTraitMethod(method, List.of(t, t));
        if (callee == null) return "rt.deep_eq(" + a + ", " + b + ")";
        return "F." + cg.instance(callee.fn(), callee.typeArgs()) + "(" + a + ", " + b + ")";
    }

    private String cmpValue(FnGen g, Ty t, String a, String b, boolean partial) {
        if (t instanceof Prim || t instanceof AdtTy at && (at.def().isCLike() || at.def().repr == Repr.STRING)) return "rt.cmp(" + a + ", " + b + ")";
        return cmpFn(g, t) + "(" + a + ", " + b + ")";
    }

    String cmpFn(FnGen g, Ty t) {
        if (t instanceof Prim || t instanceof AdtTy at && (at.def().isCLike() || at.def().repr == Repr.STRING)) return "rt.cmp";
        if (t instanceof RefTy rt) return cmpFn(g, rt.inner());
        var trait = cg.ck.langTraitOrNull("ord");
        var method = trait == null ? null : trait.methods.get("cmp");
        if (method == null) return "rt.cmp";
        var callee = cg.solver.resolveTraitMethod(method, List.of(t));
        if (callee == null) {
            var partial = cg.ck.langTraitOrNull("partial_ord");
            var pm = partial == null ? null : partial.methods.get("partial_cmp");
            if (pm == null) return "rt.cmp";
            var pc = cg.solver.resolveTraitMethod(pm, List.of(t, t));
            if (pc == null) return "rt.cmp";
            return "F." + cg.instance(pc.fn(), pc.typeArgs());
        }
        return "F." + cg.instance(callee.fn(), callee.typeArgs());
    }

    String keyFn(FnGen g, Ty t) {
        var x = t;
        while (x instanceof RefTy rt) x = rt.inner();
        if (isWide(x)) return "rt.key_int";
        if (x instanceof Prim || x instanceof AdtTy at && (at.def().repr == Repr.STRING || at.def().isCLike())) return "nil";
        return "rt.serialize_key";
    }

    String defaultValue(FnGen g, Ty t) {
        var trait = cg.ck.langTraitOrNull("default");
        var method = trait == null ? null : trait.methods.get("default");
        if (method == null) return "nil";
        var callee = cg.solver.resolveTraitMethod(method, List.of(t));
        if (callee == null) return "nil";
        return g.callFn(new Callee(method, List.of(t), CalleeKind.FN), List.of(), List.of(), t, null);
    }

    String formatterFn(FnGen g, Ty t, String trait) {
        var x = t;
        while (x instanceof RefTy rt) x = rt.inner();
        if (x instanceof ArrayTy at) {
            var inner = formatterFn(g, new SliceTy(at.elem()), trait);
            return cg.helper("arrayfmt:" + inner, h -> "H." + h + " = function(v, f) return " + inner + "(rt.view(v), f) end");
        }
        if (x instanceof Prim p) {
            var kind = p.kind();
            if (kind.integer) return "rt.f_int";
            if (kind.isFloat()) return trait.equals("debug") ? (kind == PrimKind.F32 ? "rt.f_float_debug32" : "rt.f_float_debug") : (kind == PrimKind.F32 ? "rt.f_float32" : "rt.f_float");
            if (kind == PrimKind.STR) return trait.equals("debug") ? "rt.f_str_debug" : "rt.f_str";
            if (kind == PrimKind.CHAR) return trait.equals("debug") ? "rt.f_char_debug" : "rt.f_str";
            if (kind == PrimKind.BOOL) return "rt.f_bool";
        }
        if (x instanceof AdtTy at && at.def().repr == Repr.STRING) return trait.equals("debug") ? "rt.f_str_debug" : "rt.f_str";
        if (x instanceof DynTy) return "rt.f_dyn_" + trait;
        var traitDef = cg.ck.langTraitOrNull(trait);
        var method = traitDef == null ? null : traitDef.methods.get("fmt");
        if (method == null) return "rt.f_unknown";
        var callee = cg.solver.resolveTraitMethod(method, List.of(x));
        if (callee == null) return "rt.f_unknown";
        var fn = callee.fn();
        var intrinsic = fn.intrinsic;
        if (intrinsic != null && intrinsic.startsWith("derive_")) {
            final var adt = (AdtTy) x;
            return cg.helper("derive_debug_fmt:" + Codegen.typeKey(List.of(adt)), h -> deriveHelper(g, "derive_debug_fmt", adt, h));
        }
        return "F." + cg.instance(fn, callee.typeArgs());
    }

    private String spec(FormatString.Spec spec, List<String> widthPrec) {
        var parts = new ArrayList<String>();
        if (spec.fill() != ' ') parts.add("fill = " + luaString(String.valueOf(spec.fill())));
        if (spec.align() != 0) parts.add("align = \"" + spec.align() + "\"");
        if (spec.plus()) parts.add("plus = true");
        if (spec.alternate()) parts.add("alt = true");
        if (spec.zero()) parts.add("zero = true");
        if (spec.width() >= 0) parts.add("width = " + spec.width());
        if (spec.precision() >= 0) parts.add("prec = " + spec.precision());
        parts.addAll(widthPrec);
        var ty = spec.type().replace("?", "");
        if (!ty.isEmpty()) parts.add("ty = " + luaString(ty));
        if (spec.type().contains("?")) parts.add("debug = true");
        return parts.isEmpty() ? "rt.nospec" : "{" + String.join(", ", parts) + "}";
    }

    private String formatString(FnGen g, BodyChecker.FormatInfo info, List<String> values) {
        var parts = new ArrayList<String>();
        var argIndex = 0;
        for (var piece : info.pieces()) {
            var text = piece.text();
            if (text != null) {
                parts.add(luaString(text));
                continue;
            }
            var spec = piece.spec();
            if (spec == null) continue;
            var valueExpr = info.args().get(argIndex);
            var value = values.get(argIndex);
            argIndex++;
            var widthPrec = new ArrayList<String>();
            if (spec.widthArg() != null) widthPrec.add("width = " + values.get(argIndex++));
            if (spec.precArg() != null) widthPrec.add("prec = " + values.get(argIndex++));
            var t = g.typeOf(valueExpr);
            var v = g.derefValue(value, t);
            var base = g.derefType(t);
            var specLua = spec(spec, widthPrec);
            var type = spec.type();
            parts.add(formatValue(g, v, base, type, specLua));
        }
        if (parts.isEmpty()) return "\"\"";
        return String.join(" .. ", parts);
    }

    private String formatValue(FnGen g, String v, Ty t, String type, String spec) {
        switch (type) {
            case "x", "X", "o", "b" -> {
                return "rt.fmt_radix(" + v + ", " + spec + ", \"" + kindName(t) + "\", \"" + type + "\")";
            }
            case "e", "E" -> {
                return "rt.fmt_exp(" + v + ", " + spec + ", \"" + type + "\")";
            }
            default -> {
            }
        }
        var debug = type.startsWith("?") || type.endsWith("?");
        if (t instanceof Prim p) {
            var kind = p.kind();
            if (kind.integer) return "rt.fmt_int(" + v + ", " + spec + ")";
            if (kind.isFloat()) return "rt.fmt_float(" + v + ", " + spec + ", " + debug + ", " + (kind == PrimKind.F32) + ")";
            if (kind == PrimKind.STR) return debug ? "rt.fmt_str(rt.debug_str(" + v + "), " + spec + ")" : "rt.fmt_str(" + v + ", " + spec + ")";
            if (kind == PrimKind.CHAR) return debug ? "rt.fmt_str(rt.debug_char(" + v + "), " + spec + ")" : "rt.fmt_str(" + v + ", " + spec + ")";
            if (kind == PrimKind.BOOL) return "rt.fmt_str(tostring(" + v + "), " + spec + ")";
        }
        if (t instanceof AdtTy at && at.def().repr == Repr.STRING) {
            return debug ? "rt.fmt_str(rt.debug_str(" + v + "), " + spec + ")" : "rt.fmt_str(" + v + ", " + spec + ")";
        }
        return "rt.fmt_with(" + formatterFn(g, t, debug ? "debug" : "display") + ", " + v + ", " + spec + ")";
    }

    String formatMacro(FnGen g, FormatMacro fm) {
        var info = g.body.extra.get(fm) instanceof BodyChecker.FormatInfo fi ? fi : null;
        String target = null;
        Ty targetTy = Types.ERROR;
        var targetExpr = fm.target();
        FnGen.Place stringPlace = null;
        if (targetExpr != null) {
            targetTy = g.typeOf(targetExpr);
            if (targetTy instanceof AdtTy at && at.def().repr == Repr.STRING) {
                stringPlace = g.place(targetExpr).stable(g);
            } else {
                target = g.spill(g.expr(targetExpr));
            }
        }
        String text;
        if (info == null) {
            text = "\"\"";
        } else {
            text = formatString(g, info, formatValues(g, fm, info));
        }
        var loc = g.inst.fn().std ? "nil" : "\"" + cg.diag.line(fm.start()) + ":" + cg.diag.column(fm.start()) + "\"";
        switch (fm.kind()) {
            case PRINTLN:
                g.w.line("rt.println(" + text + ")");
                return "nil";
            case PRINT:
                g.w.line("rt.print(" + text + ")");
                return "nil";
            case EPRINTLN:
                g.w.line("rt.eprintln(" + text + ")");
                return "nil";
            case EPRINT:
                g.w.line("rt.eprint(" + text + ")");
                return "nil";
            case FORMAT:
            case FORMAT_ARGS:
                return "(" + text + ")";
            case PANIC:
                g.w.line("rt.panic(" + (fm.format() == null ? "\"explicit panic\"" : text) + ", " + loc + ")");
                return "nil";
            case UNREACHABLE:
                g.w.line("rt.panic(\"internal error: entered unreachable code\" .. " + (fm.format() == null ? "\"\"" : "\": \" .. " + text) + ", " + loc + ")");
                return "nil";
            case TODO:
                g.w.line("rt.panic(\"not yet implemented\" .. " + (fm.format() == null ? "\"\"" : "\": \" .. " + text) + ", " + loc + ")");
                return "nil";
            case UNIMPLEMENTED:
                g.w.line("rt.panic(\"not implemented\" .. " + (fm.format() == null ? "\"\"" : "\": \" .. " + text) + ", " + loc + ")");
                return "nil";
            case WRITE:
            case WRITELN: {
                if (fm.kind() == FormatKind.WRITELN) text = text.equals("\"\"") ? "\"\\n\"" : text + " .. \"\\n\"";
                if (stringPlace != null) {
                    g.w.line(stringPlace.write() + " = " + stringPlace.read() + " .. " + text);
                    return "rt.ok_unit()";
                }
                return writeTo(g, target == null ? "nil" : target, targetTy, text);
            }
        }
        return "nil";
    }

    private List<String> formatValues(FnGen g, FormatMacro fm, BodyChecker.FormatInfo info) {
        var distinct = new ArrayList<Expr>();
        var uses = new java.util.IdentityHashMap<Expr, Integer>();
        for (var a : info.args()) uses.merge(a, 1, Integer::sum);
        for (var a : fm.args()) {
            if (uses.containsKey(a) && !distinct.contains(a)) distinct.add(a);
        }
        for (var a : info.args()) {
            var known = false;
            for (var d : distinct) known |= d == a;
            if (!known) distinct.add(a);
        }
        var values = g.operands(distinct);
        var byExpr = new java.util.IdentityHashMap<Expr, String>();
        for (var i = 0; i < distinct.size(); i++) {
            var v = values.get(i);
            var count = uses.get(distinct.get(i));
            byExpr.put(distinct.get(i), count != null && count > 1 ? g.spill(v) : v);
        }
        var out = new ArrayList<String>();
        for (var a : info.args()) {
            var v = byExpr.get(a);
            out.add(v == null ? "nil" : v);
        }
        return out;
    }

    private String writeTo(FnGen g, String target, Ty targetTy, String text) {
        var t = targetTy;
        var v = target;
        while (t instanceof RefTy rt && rt.inner() instanceof RefTy) {
            v = g.deref(v, t);
            t = rt.inner();
        }
        var base = g.derefType(t);
        if (base instanceof AdtTy at && at.def().repr == Repr.FORMATTER) {
            return "rt.fwrite(" + g.derefValue(v, t) + ", " + text + ")";
        }
        if (base instanceof AdtTy at && at.def().repr == Repr.STRING) {
            if (t instanceof RefTy) return "rt.string_write(" + v + ", " + text + ")";
            return "rt.string_write({{" + v + "}, 1}, " + text + ")";
        }
        var trait = cg.ck.langTraitOrNull("fmt_write");
        var method = trait == null ? null : trait.methods.get("write_str");
        if (method == null) return "rt.ok_unit()";
        var self = cg.isTable(base) ? g.derefValue(v, t) : v;
        return g.callFn(new Callee(method, List.of(base), CalleeKind.METHOD), List.of(self, text), List.of(new RefTy(base, true), new RefTy(Types.STR, false)), Types.ERROR, null);
    }

    void assertMacro(FnGen g, AssertMacro am) {
        var loc = "\"" + cg.diag.line(am.start()) + ":" + cg.diag.column(am.start()) + "\"";
        var message = am.message();
        var ops = am.operands();
        if (am.kind() == AssertKind.ASSERT) {
            if (ops.isEmpty()) return;
            var cond = g.expr(ops.get(0));
            g.w.line("if not " + FnGen.wrap(cond) + " then");
            g.w.indent();
            var text = message == null ? luaString("assertion failed: " + sourceText(ops.get(0))) : formatMacro(g, message);
            g.w.line("rt.panic(" + text + ", " + loc + ")");
            g.w.dedent();
            g.w.line("end");
            return;
        }
        if (ops.size() < 2) return;
        var values = g.operands(ops);
        var lt = g.typeOf(ops.get(0));
        var rt = g.typeOf(ops.get(1));
        var l = g.spill(values.get(0));
        var r = g.spill(values.get(1));
        String eq;
        var lb = g.derefType(lt);
        var rb = g.derefType(rt);
        if (lb instanceof Prim || lb instanceof AdtTy at && (at.def().repr == Repr.STRING || at.def().isCLike())) {
            eq = g.derefValue(l, lt) + " == " + g.derefValue(r, rt);
        } else {
            var trait = cg.ck.langTraitOrNull("eq");
            var method = trait == null ? null : trait.methods.get("eq");
            eq = method == null ? "rt.deep_eq(" + l + ", " + r + ")"
                : g.callFn(new Callee(method, List.of(lb, rb), CalleeKind.OPERATOR), List.of(g.derefValue(l, lt), g.derefValue(r, rt)), List.of(new RefTy(lb, false), new RefTy(rb, false)), Types.BOOL, null);
        }
        var negate = am.kind() == AssertKind.ASSERT_EQ;
        g.w.line("if " + (negate ? "not (" + eq + ")" : eq) + " then");
        g.w.indent();
        var kind = negate ? "==" : "!=";
        var left = "rt.fmt_with(" + formatterFn(g, lb, "debug") + ", " + g.derefValue(l, lt) + ", rt.nospec)";
        var right = "rt.fmt_with(" + formatterFn(g, rb, "debug") + ", " + g.derefValue(r, rt) + ", rt.nospec)";
        var text = "\"assertion `left " + kind + " right` failed" + (message == null ? "" : ": \" .. " + formatMacro(g, message) + " .. \"") + "\\n  left: \" .. " + left + " .. \"\\n right: \" .. " + right;
        g.w.line("rt.panic(" + text + ", " + loc + ")");
        g.w.dedent();
        g.w.line("end");
    }

    private String sourceText(Expr e) {
        var src = cg.diag.source();
        return src.substring(Math.max(0, e.start()), Math.min(src.length(), e.end()));
    }

    String dbgMacro(FnGen g, DbgMacro dm) {
        var loc = "[" + "src/main.rs:" + cg.diag.line(dm.start()) + ":" + cg.diag.column(dm.start()) + "]";
        var values = g.operands(dm.args());
        var results = new ArrayList<String>();
        for (var i = 0; i < dm.args().size(); i++) {
            var arg = dm.args().get(i);
            var v = g.spill(values.get(i));
            var t = g.typeOf(arg);
            g.w.line("rt.eprintln(" + luaString(loc + " " + sourceText(arg) + " = ") + " .. rt.fmt_with(" + formatterFn(g, g.derefType(t), "debug") + ", "
                + g.derefValue(v, t) + ", {alt = true}))");
            results.add(v);
        }
        if (results.isEmpty()) {
            g.w.line("rt.eprintln(" + luaString(loc) + ")");
            return "nil";
        }
        if (results.size() == 1) return results.get(0);
        return "{" + String.join(", ", results) + "}";
    }

    String builtinTraitMethod(FnGen g, FnDef fn, List<Ty> typeArgs, List<String> args, List<Ty> argTypes, Ty ret) {
        if (fn.name.equals("clone") && !args.isEmpty()) {
            var t = g.derefType(argTypes.get(0));
            return cg.isTable(t) ? "rt.copy(" + g.derefValue(args.get(0), argTypes.get(0)) + ")" : g.derefValue(args.get(0), argTypes.get(0));
        }
        var types = new ArrayList<String>();
        for (var t : typeArgs) types.add(Infer.display(t));
        return "rt.panic(" + luaString("internal error: no implementation of `" + fn.qualifiedName() + "` for <" + String.join(", ", types) + ">") + ")";
    }
}
