// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class Ir {
    private Ir() {
    }

    enum Op {
        ICONST,
        FCONST,
        STR,
        VAR,
        FUNC,
        DEREF,
        ADDR,
        MEMBER,
        ADD, SUB, MUL, DIV, MOD, SHL, SHR, AND, OR, XOR, NEG, BNOT, NOT,
        EQ, NE, LT, LE, GT, GE, LAND, LOR,
        PADD,
        PSUB,
        PDIFF,
        ASSIGN,
        CASSIGN,
        PREINC, PREDEC, POSTINC, POSTDEC,
        COND,
        COMMA,
        CAST,
        CALL,
        COMPLIT,
        VA_START, VA_ARG, VA_END, VA_COPY,
        BUILTIN,
        STMTEXPR,
        SIZEOF_VLA,
        THIS,
        TEMP,
        CTOR,
        DTOR,
        NEW,
        DELETE,
        THROW,
        VCALL,
        DYNCAST,
        TYPEID,
        COPY,
        ZERO,
        INITAT,
        SEQ,
        CLEANUP,
        MEMPTR,
        LUA,
        UPCAST,
        DOWNCAST,
    }

    static final E[] NONE = new E[0];

    static final class E {
        final Op op;
        CType type;
        boolean lvalue;
        final Token tok;
        @Nullable E a;
        @Nullable E b;
        @Nullable E c;
        E[] args = NONE;
        long i;
        double f;
        @Nullable Object ref;
        @Nullable String s;
        @Nullable CType t2;
        @Nullable Object s2;
        boolean implicit;
        boolean xvalue;

        E(Op op, CType type, Token tok) {
            this.op = op;
            this.type = type;
            this.tok = tok;
        }

        boolean isConst() {
            return op == Op.ICONST || op == Op.FCONST;
        }

        @Override
        public String toString() {
            return op + ":" + type;
        }
    }

    enum SOp {
        BLOCK, EXPR, DECL, IF, WHILE, DO, FOR, SWITCH, CASE, DEFAULT, BREAK, CONTINUE, RETURN, GOTO, LABEL, NOP,
        TRY,
        CLEANUP,
        THROW_RETHROW,
    }

    static final class S {
        final SOp op;
        final Token tok;
        @Nullable E e;
        @Nullable E e2;
        @Nullable E e3;
        final List<S> body = new ArrayList<>();
        @Nullable S s1;
        @Nullable S s2;
        @Nullable S s3;
        @Nullable Var var;
        @Nullable String label;
        long lo;
        long hi;
        @Nullable List<Var> vars;
        final List<Handler> handlers = new ArrayList<>();
        @Nullable List<S> cases;
        @Nullable List<S> cleanups;

        S(SOp op, Token tok) {
            this.op = op;
            this.tok = tok;
        }
    }

    static final class Handler {
        final Token tok;
        final @Nullable CType type;
        final @Nullable Var var;
        final S body;

        Handler(Token tok, @Nullable CType type, @Nullable Var var, S body) {
            this.tok = tok;
            this.type = type;
            this.var = var;
            this.body = body;
        }
    }

    static final class Init {
        @Nullable E expr;
        final List<Elem> elems = new ArrayList<>();
        boolean zero;
        @Nullable E ctor;
        @Nullable List<E> after;

        boolean isEmpty() {
            return expr == null && elems.isEmpty() && ctor == null;
        }
    }

    static final class Elem {
        final long offset;
        final CType type;
        final @Nullable E value;
        final long @Nullable [] units;
        int bitWidth = -1;
        int bitOffset;

        Elem(long offset, CType type, @Nullable E value, long @Nullable [] units) {
            this.offset = offset;
            this.type = type;
            this.value = value;
            this.units = units;
        }
    }

    static final class StrLit {
        final long[] units;
        final int elemSize;
        long addr;
        final int id;

        StrLit(long[] units, int elemSize, int id) {
            this.units = units;
            this.elemSize = elemSize;
            this.id = id;
        }
    }

    static final class Var {
        static final int GLOBAL = 0;
        static final int STATIC_LOCAL = 1;
        static final int LOCAL = 2;
        static final int PARAM = 3;
        static final int TEMP = 4;

        final String name;
        CType type;
        final Token tok;
        int kind;
        boolean isExtern;
        boolean internal;
        boolean defined;
        boolean addrTaken;
        boolean memResident;
        long addr;
        @Nullable Func owner;
        @Nullable Init init;
        String lua = "";
        boolean isConst;
        @Nullable Long constValue;
        @Nullable Double constFloat;
        @Nullable String runtime;
        int uses;
        boolean assigned;
        boolean isRefVar;
        @Nullable Func dtor;
        @Nullable Var vlaLen;
        boolean placed;
        boolean luaLocal;
        int index = -1;
        @Nullable Var aliasOf;
        boolean isThreadLocal;
        boolean used;
        @Nullable E bindingExpr;
        boolean nrvo;
        boolean byAddr;

        Var(String name, CType type, Token tok, int kind) {
            this.name = name;
            this.type = type;
            this.tok = tok;
            this.kind = kind;
        }

        boolean isStatic() {
            return kind == GLOBAL || kind == STATIC_LOCAL;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    static final class Label {
        final String name;
        final Token tok;
        boolean defined;
        boolean used;
        String lua = "";

        Label(String name, Token tok) {
            this.name = name;
            this.tok = tok;
        }
    }

    static final class Func {
        final String name;
        CType type;
        final Token tok;
        final List<Var> params = new ArrayList<>();
        @Nullable S body;
        boolean defined;
        boolean internal;
        boolean inline;
        @Nullable String runtime;
        String lua = "";
        long addr;
        boolean addrTaken;
        boolean recursive;
        boolean used;
        final List<Var> locals = new ArrayList<>();
        long frameSize;
        int frameAlign = 8;
        boolean hasVla;
        final List<Label> labels = new ArrayList<>();
        boolean usesGoto;
        boolean flat;
        boolean usesVarargs;
        boolean noreturn;
        boolean hasIndirectCall;
        final List<Func> calls = new ArrayList<>();
        int index = -1;
        boolean system;
        String key = "";

        @Nullable Record owner;
        boolean isVirtual;
        boolean isStaticMember;
        boolean isCtor;
        boolean isDtor;
        boolean isConst;
        boolean isPure;
        boolean isOverride;
        @Nullable Token overrideTok;
        boolean isFinal;
        boolean isDefaulted;
        boolean isDeleted;
        boolean isExplicit;
        boolean isConversion;
        boolean isLambdaCall;
        int vslot = -1;
        int access;
        final List<E> memInits = new ArrayList<>();
        Ast.@Nullable FuncDef syntax;
        @Nullable Object templateInfo;
        @Nullable List<Object> targs;
        final List<@Nullable Object> defaults = new ArrayList<>();
        boolean bodyAnalysed;
        boolean noexcept;
        boolean hasTry;
        String display = "";

        Func(String name, CType type, Token tok) {
            this.name = name;
            this.type = type;
            this.tok = tok;
            this.display = name;
        }

        CType ret() {
            return type.elem();
        }

        @Override
        public String toString() {
            return display;
        }
    }
}
