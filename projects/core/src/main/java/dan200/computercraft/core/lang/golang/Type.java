// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

abstract class Type {
    Type under() {
        return this;
    }

    @Override
    public String toString() {
        return TypeString.of(this, null);
    }

    enum Kind {
        INVALID, BOOL, INT, INT8, INT16, INT32, INT64, UINT, UINT8, UINT16, UINT32, UINT64, UINTPTR, FLOAT32, FLOAT64,
        COMPLEX64, COMPLEX128, STRING, UNSAFE_POINTER,
        UNTYPED_BOOL, UNTYPED_INT, UNTYPED_RUNE, UNTYPED_FLOAT, UNTYPED_COMPLEX, UNTYPED_STRING, UNTYPED_NIL
    }

    static final int IS_BOOLEAN = 1;
    static final int IS_INTEGER = 2;
    static final int IS_UNSIGNED = 4;
    static final int IS_FLOAT = 8;
    static final int IS_COMPLEX = 16;
    static final int IS_STRING = 32;
    static final int IS_UNTYPED = 64;
    static final int IS_ORDERED = IS_INTEGER | IS_FLOAT | IS_STRING;
    static final int IS_NUMERIC = IS_INTEGER | IS_FLOAT | IS_COMPLEX;
    static final int IS_CONST_TYPE = IS_BOOLEAN | IS_NUMERIC | IS_STRING;

    static final class Basic extends Type {
        final Kind kind;
        final int info;
        final String name;

        Basic(Kind kind, int info, String name) {
            this.kind = kind;
            this.info = info;
            this.name = name;
        }

        boolean is(int flags) {
            return (info & flags) != 0;
        }

        int bits() {
            return switch (kind) {
                case INT8, UINT8 -> 8;
                case INT16, UINT16 -> 16;
                case INT32, UINT32, FLOAT32 -> 32;
                case COMPLEX128 -> 128;
                default -> 64;
            };
        }
    }

    static final class Pointer extends Type {
        final Type elem;

        Pointer(Type elem) {
            this.elem = elem;
        }
    }

    static final class Slice extends Type {
        final Type elem;

        Slice(Type elem) {
            this.elem = elem;
        }
    }

    static final class Array extends Type {
        final long len;
        final Type elem;

        Array(long len, Type elem) {
            this.len = len;
            this.elem = elem;
        }
    }

    static final class MapT extends Type {
        final Type key;
        final Type elem;

        MapT(Type key, Type elem) {
            this.key = key;
            this.elem = elem;
        }
    }

    static final int SEND_RECV = 0;
    static final int SEND_ONLY = 1;
    static final int RECV_ONLY = 2;

    static final class Chan extends Type {
        final int dir;
        final Type elem;

        Chan(int dir, Type elem) {
            this.dir = dir;
            this.elem = elem;
        }
    }

    static final class Struct extends Type {
        final List<Obj.Var> fields;
        final List<@Nullable String> tags;

        Struct(List<Obj.Var> fields, List<@Nullable String> tags) {
            this.fields = fields;
            this.tags = tags;
        }

        int indexOf(String name) {
            for (var i = 0; i < fields.size(); i++) {
                if (fields.get(i).name.equals(name)) return i;
            }
            return -1;
        }
    }

    static final class Tuple extends Type {
        static final Tuple EMPTY = new Tuple(List.of());
        final List<Obj.Var> vars;

        Tuple(List<Obj.Var> vars) {
            this.vars = vars;
        }

        int size() {
            return vars.size();
        }

        Type at(int i) {
            return vars.get(i).type();
        }
    }

    static final class Signature extends Type {
        Obj.@Nullable Var recv;
        List<TypeParam> typeParams = new ArrayList<>();
        List<TypeParam> recvTypeParams = new ArrayList<>();
        Tuple params;
        Tuple results;
        boolean variadic;

        Signature(Tuple params, Tuple results, boolean variadic) {
            this.params = params;
            this.results = results;
            this.variadic = variadic;
        }
    }

    record Term(boolean tilde, Type type) {
    }

    static final class Union extends Type {
        final List<Term> terms;

        Union(List<Term> terms) {
            this.terms = terms;
        }
    }

    static final class Interface extends Type {
        final List<Obj.Func> methods = new ArrayList<>();
        final List<Type> embeddeds = new ArrayList<>();
        boolean implicit;
        @Nullable List<Obj.Func> allMethods;
        @Nullable List<Term> terms;
        boolean comparable;
        boolean computing;

        boolean isEmpty() {
            return allMethods != null && allMethods.isEmpty() && terms == null && !comparable;
        }

        boolean isMethodSet() {
            return terms == null && !comparable;
        }
    }

    static final class Named extends Type {
        final Obj.TypeName obj;
        @Nullable Type underlying;
        final List<Obj.Func> methods = new ArrayList<>();
        List<TypeParam> typeParams = new ArrayList<>();
        @Nullable Named origin;
        List<Type> typeArgs = new ArrayList<>();
        boolean resolving;
        @Nullable Runnable resolver;
        @Nullable Runnable expander;

        Named(Obj.TypeName obj, @Nullable Type underlying) {
            this.obj = obj;
            this.underlying = underlying;
        }

        void expand() {
            var x = expander;
            if (x != null) {
                expander = null;
                x.run();
            }
        }

        @Override
        Type under() {
            if (underlying == null) {
                var r = resolver;
                if (r != null) {
                    resolver = null;
                    r.run();
                }
            }
            var u = underlying;
            for (var i = 0; i < 100 && u instanceof Named n; i++) {
                n.under();
                u = n.underlying;
            }
            return u == null || u instanceof Named ? Universe.INVALID : u;
        }

        Named orig() {
            return origin != null ? origin : this;
        }
    }

    static final class TypeParam extends Type {
        final Obj.TypeName obj;
        final int index;
        Type constraint;
        final int id;
        private static final java.util.concurrent.atomic.AtomicInteger NEXT_ID = new java.util.concurrent.atomic.AtomicInteger();

        TypeParam(Obj.TypeName obj, int index, Type constraint) {
            this.obj = obj;
            this.index = index;
            this.constraint = constraint;
            id = NEXT_ID.incrementAndGet();
        }

        @Override
        Type under() {
            return constraint.under();
        }

        Interface iface() {
            var u = constraint.under();
            if (u instanceof Interface i) return i;
            return Universe.EMPTY_INTERFACE;
        }
    }
}
