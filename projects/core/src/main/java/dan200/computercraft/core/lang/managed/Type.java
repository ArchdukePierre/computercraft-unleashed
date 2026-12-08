// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public abstract class Type {
    public static final int T_BOOLEAN = 1;
    public static final int T_BYTE = 2;
    public static final int T_SHORT = 3;
    public static final int T_CHAR = 4;
    public static final int T_INT = 5;
    public static final int T_LONG = 6;
    public static final int T_FLOAT = 7;
    public static final int T_DOUBLE = 8;
    public static final int T_UBYTE = 9;
    public static final int T_USHORT = 10;
    public static final int T_UINT = 11;
    public static final int T_ULONG = 12;
    public static final int T_DECIMAL = 13;

    public static final Special UNKNOWN = new Special("<any>");
    public static final Special NULL = new Special("<null>");
    public static final Special VOID = new Special("void");
    public static final Prim BOOLEAN = new Prim(T_BOOLEAN, "boolean");
    public static final Prim BYTE = new Prim(T_BYTE, "byte");
    public static final Prim SHORT = new Prim(T_SHORT, "short");
    public static final Prim CHAR = new Prim(T_CHAR, "char");
    public static final Prim INT = new Prim(T_INT, "int");
    public static final Prim LONG = new Prim(T_LONG, "long");
    public static final Prim FLOAT = new Prim(T_FLOAT, "float");
    public static final Prim DOUBLE = new Prim(T_DOUBLE, "double");
    public static final Prim UBYTE = new Prim(T_UBYTE, "byte");
    public static final Prim USHORT = new Prim(T_USHORT, "ushort");
    public static final Prim UINT = new Prim(T_UINT, "uint");
    public static final Prim ULONG = new Prim(T_ULONG, "ulong");
    public static final Prim DECIMAL = new Prim(T_DECIMAL, "decimal");

    public boolean isPrim() {
        return this instanceof Prim;
    }

    public boolean isPrim(int tag) {
        return this instanceof Prim p && p.tag == tag;
    }

    public int tag() {
        return this instanceof Prim p ? p.tag : 0;
    }

    public boolean isNumeric() {
        return this instanceof Prim p && p.tag != T_BOOLEAN;
    }

    public boolean isIntegral() {
        return this instanceof Prim p && p.tag != T_BOOLEAN && p.tag != T_FLOAT && p.tag != T_DOUBLE && p.tag != T_DECIMAL;
    }

    public boolean isFloating() {
        return this instanceof Prim p && (p.tag == T_FLOAT || p.tag == T_DOUBLE);
    }

    public boolean isUnknown() {
        return this == UNKNOWN;
    }

    public boolean isVoid() {
        return this == VOID;
    }

    public boolean isNull() {
        return this == NULL;
    }

    public boolean isReference() {
        return this instanceof ClassType || this instanceof ArrayType || this instanceof TypeVar || this == NULL || this instanceof Wildcard;
    }

    public Sym.@Nullable ClassSym classSym() {
        return this instanceof ClassType c ? c.sym : null;
    }

    public boolean isClass(Sym.ClassSym sym) {
        return this instanceof ClassType c && c.sym == sym;
    }

    public static final class Special extends Type {
        public final String name;

        Special(String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static final class Prim extends Type {
        public final int tag;
        public final String name;

        Prim(int tag, String name) {
            this.tag = tag;
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static final class ClassType extends Type {
        public final Sym.ClassSym sym;
        public final List<Type> args;
        public @Nullable List<@Nullable String> names;

        public ClassType(Sym.ClassSym sym, List<Type> args) {
            this.sym = sym;
            this.args = args;
        }

        public boolean isRaw() {
            return args.isEmpty() && !sym.typeParams.isEmpty();
        }

        @Override
        public String toString() {
            if (args.isEmpty()) return sym.name;
            var sb = new StringBuilder(sym.name).append('<');
            for (var i = 0; i < args.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(args.get(i));
            }
            return sb.append('>').toString();
        }
    }

    public static final class ArrayType extends Type {
        public final Type elem;
        public final int rank;

        public ArrayType(Type elem) {
            this(elem, 1);
        }

        public ArrayType(Type elem, int rank) {
            this.elem = elem;
            this.rank = rank;
        }

        @Override
        public String toString() {
            return elem + "[" + ",".repeat(rank - 1) + "]";
        }
    }

    public static final class TypeVar extends Type {
        public final String name;
        public final List<Type> bounds = new ArrayList<>();
        public @Nullable Object owner;
        public boolean classConstraint;
        public boolean structConstraint;
        public boolean newConstraint;
        public boolean intersection;

        public TypeVar(String name) {
            this.name = name;
        }

        public Type upper() {
            return bounds.isEmpty() ? UNKNOWN : bounds.get(0);
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static final class Wildcard extends Type {
        public final int kind;
        public final Type bound;

        public Wildcard(int kind, Type bound) {
            this.kind = kind;
            this.bound = bound;
        }

        @Override
        public String toString() {
            return kind == 0 ? "?" : kind == 1 ? "? extends " + bound : "? super " + bound;
        }
    }

    public static final class InferVar extends Type {
        public final TypeVar of;
        public final List<Type> eq = new ArrayList<>();
        public final List<Type> lower = new ArrayList<>();
        public final List<Type> upper = new ArrayList<>();
        public @Nullable Type solved;

        public InferVar(TypeVar of) {
            this.of = of;
        }

        @Override
        public String toString() {
            return solved != null ? solved.toString() : "?" + of.name;
        }
    }

    public static final class FuncType extends Type {
        public final List<Type> params;
        public final Type ret;

        public FuncType(List<Type> params, Type ret) {
            this.params = params;
            this.ret = ret;
        }

        @Override
        public String toString() {
            return "fn" + params + "->" + ret;
        }
    }

    public static final class TypeName extends Type {
        public final Type of;

        public TypeName(Type of) {
            this.of = of;
        }

        @Override
        public String toString() {
            return "type " + of;
        }
    }

    public static final class PackageName extends Type {
        public final String name;

        public PackageName(String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return "package " + name;
        }
    }

    public static boolean same(@Nullable Type a, @Nullable Type b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (a instanceof InferVar ia && ia.solved != null) return same(ia.solved, b);
        if (b instanceof InferVar ib && ib.solved != null) return same(a, ib.solved);
        if (a instanceof ClassType ca && b instanceof ClassType cb) {
            if (ca.sym != cb.sym) return false;
            if (ca.args.isEmpty() || cb.args.isEmpty()) return ca.args.isEmpty() && cb.args.isEmpty();
            if (ca.args.size() != cb.args.size()) return false;
            for (var i = 0; i < ca.args.size(); i++) {
                if (!same(ca.args.get(i), cb.args.get(i))) return false;
            }
            return true;
        }
        if (a instanceof ArrayType aa && b instanceof ArrayType ab) return aa.rank == ab.rank && same(aa.elem, ab.elem);
        if (a instanceof Wildcard wa && b instanceof Wildcard wb) return wa.kind == wb.kind && same(wa.bound, wb.bound);
        return false;
    }

    public static Type resolve(Type t) {
        while (t instanceof InferVar iv && iv.solved != null) t = iv.solved;
        return t;
    }
}
