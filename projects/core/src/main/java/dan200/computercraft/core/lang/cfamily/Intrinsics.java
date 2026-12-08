// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.cfamily.Ir.E;
import dan200.computercraft.core.lang.cfamily.LuaGen.Code;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

final class Intrinsics {
    private Intrinsics() {
    }

    private static String arg(LuaGen g, E e, int i) {
        var a = e.args[i];
        return g.value(a, a.type).s;
    }

    static @Nullable Code call(LuaGen g, Ir.Func f, E e) {
        var name = Objects.requireNonNull(f.runtime);
        var n = e.args.length;
        switch (name) {
            case "sqrt" -> {
                if (n == 1) return g.codeFor("math.sqrt(" + arg(g, e, 0) + ")", e.type);
            }
            case "fabs" -> {
                if (n == 1) return g.codeFor("math.abs(" + arg(g, e, 0) + ")", e.type);
            }
            case "floor" -> {
                if (n == 1) return g.codeFor("math.floor(" + arg(g, e, 0) + ")", e.type);
            }
            case "ceil" -> {
                if (n == 1) return g.codeFor("math.ceil(" + arg(g, e, 0) + ")", e.type);
            }
            case "sin", "cos", "tan", "asin", "acos", "exp" -> {
                if (n == 1) return g.codeFor("math." + name + "(" + arg(g, e, 0) + ")", e.type);
            }
            case "atan" -> {
                if (n == 1) return g.codeFor("math.atan(" + arg(g, e, 0) + ")", e.type);
            }
            case "atan2" -> {
                if (n == 2) {
                    var args = g.args(e.args, new CType[2], e.tok);
                    return g.codeFor("math.atan2(" + args.get(0) + ", " + args.get(1) + ")", e.type);
                }
            }
            default -> {
            }
        }
        return null;
    }

    static @Nullable Code builtin(LuaGen g, String name, E e) {
        switch (name) {
            case "__builtin_unreachable", "__builtin_assume", "__builtin_prefetch" -> {
                return g.codeFor("", CType.VOID);
            }
            case "__builtin_huge_val", "__builtin_inf", "__builtin_huge_valf", "__builtin_inff" -> {
                return new Code("(1/0)", LuaGen.P_ATOM, false, true);
            }
            case "__builtin_fabs", "__builtin_fabsf" -> {
                return g.codeFor("math.abs(" + arg(g, e, 0) + ")", e.type);
            }
            case "__builtin_sqrt" -> {
                return g.codeFor("math.sqrt(" + arg(g, e, 0) + ")", e.type);
            }
            default -> {
                return null;
            }
        }
    }
}
