// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Sym {
    private Sym() {
    }

    public static final int PUBLIC = 1;
    public static final int PRIVATE = 1 << 1;
    public static final int PROTECTED = 1 << 2;
    public static final int STATIC = 1 << 3;
    public static final int FINAL = 1 << 4;
    public static final int ABSTRACT = 1 << 5;
    public static final int SYNCHRONIZED = 1 << 6;
    public static final int NATIVE = 1 << 7;
    public static final int TRANSIENT = 1 << 8;
    public static final int VOLATILE = 1 << 9;
    public static final int STRICTFP = 1 << 10;
    public static final int DEFAULT = 1 << 11;
    public static final int SEALED = 1 << 12;
    public static final int NON_SEALED = 1 << 13;
    public static final int INTERNAL = 1 << 14;
    public static final int VIRTUAL = 1 << 15;
    public static final int OVERRIDE = 1 << 16;
    public static final int NEW = 1 << 17;
    public static final int READONLY = 1 << 18;
    public static final int CONST = 1 << 19;
    public static final int EXTERN = 1 << 20;
    public static final int ASYNC = 1 << 21;
    public static final int PARTIAL = 1 << 22;
    public static final int REQUIRED = 1 << 23;
    public static final int UNSAFE = 1 << 24;
    public static final int IMPLICIT = 1 << 25;
    public static final int EXPLICIT = 1 << 26;
    public static final int FILE = 1 << 27;
    public static final int REF = 1 << 28;

    public static final class ClassSym {
        public final String name;
        public String fullName;
        public String binaryName;
        public final int kind;
        public int flags;
        public final List<Type.TypeVar> typeParams = new ArrayList<>();
        public @Nullable Type superclass;
        public final List<Type> interfaces = new ArrayList<>();
        public final Map<String, FieldSym> fields = new LinkedHashMap<>();
        public final Map<String, List<MethodSym>> methods = new LinkedHashMap<>();
        public final List<MethodSym> ctors = new ArrayList<>();
        public final Map<String, PropSym> props = new LinkedHashMap<>();
        public final List<PropSym> indexers = new ArrayList<>();
        public final Map<String, ClassSym> nested = new LinkedHashMap<>();
        public final List<MethodSym> operators = new ArrayList<>();
        public final List<String> enumConstants = new ArrayList<>();
        public final List<FieldSym> recordComponents = new ArrayList<>();
        public @Nullable ClassSym outer;
        public boolean hasOuterThis;
        public boolean isLocal;
        public boolean isAnonymous;
        public boolean library;
        public Ast.@Nullable ClassDecl decl;
        public String lua;
        public Type.@Nullable Prim primitive;
        public boolean valueType;
        public boolean headerDone;
        public boolean membersDone;
        public @Nullable MethodSym samCache;
        public boolean samComputed;
        public boolean hasExtensions;
        public @Nullable Object ownerMethod;
        public int anonCount;
        public int localCount;
        public final java.util.Set<String> luaNames = new java.util.HashSet<>();
        public boolean needsInit;
        public Ast.@Nullable FuncInfo staticInit;
        public Ast.@Nullable FuncInfo instanceInit;
        public boolean isRecord;
        public @Nullable List<String> namespaceParts;
        public int depth;

        public ClassSym(String name, String fullName, int kind) {
            this.name = name;
            this.fullName = fullName;
            this.binaryName = fullName;
            this.kind = kind;
            this.lua = name;
        }

        public boolean isInterface() {
            return kind == Ast.K_INTERFACE || kind == Ast.K_ANNOTATION;
        }

        public boolean isEnum() {
            return kind == Ast.K_ENUM;
        }

        public boolean isStruct() {
            return kind == Ast.K_STRUCT;
        }

        public boolean isDelegate() {
            return kind == Ast.K_DELEGATE;
        }

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }

        public void addMethod(MethodSym m) {
            methods.computeIfAbsent(m.name, k -> new ArrayList<>()).add(m);
        }

        public List<MethodSym> methodsNamed(String n) {
            var list = methods.get(n);
            return list == null ? List.of() : list;
        }

        @Override
        public String toString() {
            return fullName;
        }
    }

    public static final class MethodSym {
        public final String name;
        public final ClassSym owner;
        public int flags;
        public final List<Type.TypeVar> typeParams = new ArrayList<>();
        public final List<Type> params = new ArrayList<>();
        public final List<String> paramNames = new ArrayList<>();
        public final List<Integer> refKinds = new ArrayList<>();
        public final List<Ast.@Nullable Expr> defaults = new ArrayList<>();
        public Type ret = Type.VOID;
        public boolean varargs;
        public boolean isCtor;
        public boolean isExtension;
        public final List<Type> throwsList = new ArrayList<>();
        public String lua;
        public @Nullable String template;
        public Ast.@Nullable MethodDecl decl;
        public final List<MethodSym> overrides = new ArrayList<>();
        public @Nullable PropSym property;
        public boolean direct;
        public @Nullable LocalSym local;
        public String traceName = "";
        public boolean isIterator;
        public boolean isAsync;

        public MethodSym(String name, ClassSym owner) {
            this.name = name;
            this.owner = owner;
            this.lua = name;
        }

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }

        public boolean isStatic() {
            return has(STATIC);
        }

        public boolean isAbstract() {
            return has(ABSTRACT);
        }

        public int arity() {
            return params.size();
        }

        public int refKind(int i) {
            return i < refKinds.size() ? refKinds.get(i) : 0;
        }

        public boolean hasRefParams() {
            for (var r : refKinds) {
                if (r == 1 || r == 2) return true;
            }
            return false;
        }

        @Override
        public String toString() {
            return owner.name + "." + name + params;
        }
    }

    public static final class FieldSym {
        public final String name;
        public final ClassSym owner;
        public Type type;
        public int flags;
        public @Nullable Object constValue;
        public boolean constResolved;
        public String lua;
        public Ast.@Nullable Declarator decl;
        public Ast.@Nullable FieldDecl fieldDecl;
        public boolean isEnumConstant;
        public @Nullable String template;
        public boolean resolving;

        public FieldSym(String name, ClassSym owner, Type type) {
            this.name = name;
            this.owner = owner;
            this.type = type;
            this.lua = name;
        }

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }

        public boolean isStatic() {
            return has(STATIC) || has(CONST);
        }

        @Override
        public String toString() {
            return owner.name + "." + name;
        }
    }

    public static final class PropSym {
        public final String name;
        public final ClassSym owner;
        public Type type;
        public int flags;
        public @Nullable MethodSym getter;
        public @Nullable MethodSym setter;
        public @Nullable String field;
        public boolean isIndexer;
        public boolean isEvent;
        public final List<Type> params = new ArrayList<>();
        public Ast.@Nullable PropertyDecl decl;
        public boolean initOnly;
        public @Nullable String template;
        public @Nullable String setTemplate;
        public boolean viaAccessors;

        public PropSym(String name, ClassSym owner, Type type) {
            this.name = name;
            this.owner = owner;
            this.type = type;
        }

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }

        public boolean isStatic() {
            return has(STATIC);
        }

        @Override
        public String toString() {
            return owner.name + "." + name;
        }
    }

    public static final class LocalSym {
        public final String name;
        public Type type;
        public String lua;
        public boolean isFinal;
        public int assignments;
        public boolean isParam;
        public boolean captured;
        public int refKind;
        public int line;
        public int col;
        public Ast.@Nullable FuncInfo owner;
        public int slot = -1;
        public @Nullable Object constValue;
        public @Nullable MethodSym function;
        public boolean read;
        public int freshness;
        public boolean spilled;
        public boolean inLoop;
        public boolean loopControl;

        public LocalSym(String name, Type type) {
            this.name = name;
            this.type = type;
            this.lua = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
