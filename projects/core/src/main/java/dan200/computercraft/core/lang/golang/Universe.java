// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.golang.Type.Basic;
import dan200.computercraft.core.lang.golang.Type.Kind;

import java.util.ArrayList;
import java.util.List;

final class Universe {
    private Universe() {
    }

    static final Basic INVALID = new Basic(Kind.INVALID, 0, "invalid type");
    static final Basic BOOL = new Basic(Kind.BOOL, Type.IS_BOOLEAN, "bool");
    static final Basic INT = new Basic(Kind.INT, Type.IS_INTEGER, "int");
    static final Basic INT8 = new Basic(Kind.INT8, Type.IS_INTEGER, "int8");
    static final Basic INT16 = new Basic(Kind.INT16, Type.IS_INTEGER, "int16");
    static final Basic INT32 = new Basic(Kind.INT32, Type.IS_INTEGER, "int32");
    static final Basic INT64 = new Basic(Kind.INT64, Type.IS_INTEGER, "int64");
    static final Basic UINT = new Basic(Kind.UINT, Type.IS_INTEGER | Type.IS_UNSIGNED, "uint");
    static final Basic UINT8 = new Basic(Kind.UINT8, Type.IS_INTEGER | Type.IS_UNSIGNED, "uint8");
    static final Basic UINT16 = new Basic(Kind.UINT16, Type.IS_INTEGER | Type.IS_UNSIGNED, "uint16");
    static final Basic UINT32 = new Basic(Kind.UINT32, Type.IS_INTEGER | Type.IS_UNSIGNED, "uint32");
    static final Basic UINT64 = new Basic(Kind.UINT64, Type.IS_INTEGER | Type.IS_UNSIGNED, "uint64");
    static final Basic UINTPTR = new Basic(Kind.UINTPTR, Type.IS_INTEGER | Type.IS_UNSIGNED, "uintptr");
    static final Basic FLOAT32 = new Basic(Kind.FLOAT32, Type.IS_FLOAT, "float32");
    static final Basic FLOAT64 = new Basic(Kind.FLOAT64, Type.IS_FLOAT, "float64");
    static final Basic COMPLEX64 = new Basic(Kind.COMPLEX64, Type.IS_COMPLEX, "complex64");
    static final Basic COMPLEX128 = new Basic(Kind.COMPLEX128, Type.IS_COMPLEX, "complex128");
    static final Basic STRING = new Basic(Kind.STRING, Type.IS_STRING, "string");
    static final Basic UNSAFE_POINTER = new Basic(Kind.UNSAFE_POINTER, 0, "unsafe.Pointer");
    static final Basic BYTE = new Basic(Kind.UINT8, Type.IS_INTEGER | Type.IS_UNSIGNED, "byte");
    static final Basic RUNE = new Basic(Kind.INT32, Type.IS_INTEGER, "rune");

    static final Basic UNTYPED_BOOL = new Basic(Kind.UNTYPED_BOOL, Type.IS_BOOLEAN | Type.IS_UNTYPED, "untyped bool");
    static final Basic UNTYPED_INT = new Basic(Kind.UNTYPED_INT, Type.IS_INTEGER | Type.IS_UNTYPED, "untyped int");
    static final Basic UNTYPED_RUNE = new Basic(Kind.UNTYPED_RUNE, Type.IS_INTEGER | Type.IS_UNTYPED, "untyped rune");
    static final Basic UNTYPED_FLOAT = new Basic(Kind.UNTYPED_FLOAT, Type.IS_FLOAT | Type.IS_UNTYPED, "untyped float");
    static final Basic UNTYPED_COMPLEX = new Basic(Kind.UNTYPED_COMPLEX, Type.IS_COMPLEX | Type.IS_UNTYPED, "untyped complex");
    static final Basic UNTYPED_STRING = new Basic(Kind.UNTYPED_STRING, Type.IS_STRING | Type.IS_UNTYPED, "untyped string");
    static final Basic UNTYPED_NIL = new Basic(Kind.UNTYPED_NIL, Type.IS_UNTYPED, "untyped nil");

    static final Type.Interface EMPTY_INTERFACE = new Type.Interface();
    static final Obj.TypeName ERROR_OBJ = new Obj.TypeName("error", null, -1, null);
    static final Type.Named ERROR;
    static final Obj.Func ERROR_METHOD;
    static final Obj.TypeName COMPARABLE_OBJ = new Obj.TypeName("comparable", null, -1, null);
    static final Type.Named COMPARABLE;
    static final Obj.Nil NIL = new Obj.Nil();
    static final Obj.Const IOTA = new Obj.Const("iota", UNTYPED_INT, -1, null, Constant.ofInt(0));

    static final Obj.Scope SCOPE = new Obj.Scope(null, null, false);

    static {
        EMPTY_INTERFACE.allMethods = List.of();
        EMPTY_INTERFACE.terms = null;

        var errIface = new Type.Interface();
        var sig = new Type.Signature(Type.Tuple.EMPTY, new Type.Tuple(List.of(new Obj.Var("", STRING, -1, null))), false);
        ERROR_METHOD = new Obj.Func("Error", sig, -1, null);
        ERROR_METHOD.isMethod = true;
        ERROR_METHOD.interfaceMethod = true;
        errIface.methods.add(ERROR_METHOD);
        errIface.allMethods = new ArrayList<>(errIface.methods);
        ERROR = new Type.Named(ERROR_OBJ, errIface);
        ERROR_OBJ.type = ERROR;
        sig.recv = new Obj.Var("", ERROR, -1, null);

        var cmpIface = new Type.Interface();
        cmpIface.allMethods = List.of();
        cmpIface.comparable = true;
        COMPARABLE = new Type.Named(COMPARABLE_OBJ, cmpIface);
        COMPARABLE_OBJ.type = COMPARABLE;

        for (var t : new Basic[]{ BOOL, INT, INT8, INT16, INT32, INT64, UINT, UINT8, UINT16, UINT32, UINT64, UINTPTR,
            FLOAT32, FLOAT64, COMPLEX64, COMPLEX128, STRING, BYTE, RUNE, }) {
            var obj = new Obj.TypeName(t.name, t, -1, null);
            SCOPE.insert(obj);
        }
        var any = new Obj.TypeName("any", EMPTY_INTERFACE, -1, null);
        any.alias = true;
        SCOPE.insert(any);
        SCOPE.insert(ERROR_OBJ);
        SCOPE.insert(COMPARABLE_OBJ);
        SCOPE.insert(new Obj.Const("true", UNTYPED_BOOL, -1, null, Constant.TRUE));
        SCOPE.insert(new Obj.Const("false", UNTYPED_BOOL, -1, null, Constant.FALSE));
        SCOPE.insert(IOTA);
        SCOPE.insert(NIL);
        for (var id : Obj.BuiltinId.values()) {
            SCOPE.insert(new Obj.Builtin(id.name().toLowerCase(java.util.Locale.ROOT), id));
        }
    }

    static Type defaultType(Type t) {
        if (t instanceof Basic b) {
            return switch (b.kind) {
                case UNTYPED_BOOL -> BOOL;
                case UNTYPED_INT -> INT;
                case UNTYPED_RUNE -> RUNE;
                case UNTYPED_FLOAT -> FLOAT64;
                case UNTYPED_COMPLEX -> COMPLEX128;
                case UNTYPED_STRING -> STRING;
                default -> t;
            };
        }
        return t;
    }

    static boolean isUntyped(Type t) {
        return t instanceof Basic b && b.is(Type.IS_UNTYPED);
    }
}
