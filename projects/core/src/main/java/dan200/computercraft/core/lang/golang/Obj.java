// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

abstract class Obj {
    final String name;
    @Nullable Type type;
    final int pos;
    final @Nullable Pkg pkg;
    int id;

    Obj(String name, @Nullable Type type, int pos, @Nullable Pkg pkg) {
        this.name = name;
        this.type = type;
        this.pos = pos;
        this.pkg = pkg;
    }

    Type type() {
        var t = type;
        return t == null ? Universe.INVALID : t;
    }

    boolean exported() {
        return isExported(name);
    }

    static boolean isExported(String name) {
        if (name.isEmpty()) return false;
        var c = name.charAt(0);
        if (c < 0x80) return c >= 'A' && c <= 'Z';
        var cp = Utf8.decode(name, 0, name.length());
        return cp >= 0 && Character.isUpperCase(cp);
    }

    boolean isPackageLevel() {
        return false;
    }

    static final class Var extends Obj {
        boolean isField;
        boolean embedded;
        boolean isParam;
        boolean used;
        boolean addressed;
        boolean captured;
        boolean reassigned;
        boolean assignedInClosure;
        boolean packageLevel;
        @Nullable Object owner;
        int index;

        Var(String name, @Nullable Type type, int pos, @Nullable Pkg pkg) {
            super(name, type, pos, pkg);
        }

        @Override
        boolean isPackageLevel() {
            return packageLevel;
        }
    }

    static final class Const extends Obj {
        Constant value;
        boolean packageLevel;

        Const(String name, @Nullable Type type, int pos, @Nullable Pkg pkg, Constant value) {
            super(name, type, pos, pkg);
            this.value = value;
        }

        @Override
        boolean isPackageLevel() {
            return packageLevel;
        }
    }

    static final class TypeName extends Obj {
        boolean alias;
        boolean packageLevel;
        boolean isTypeParam;

        TypeName(String name, @Nullable Type type, int pos, @Nullable Pkg pkg) {
            super(name, type, pos, pkg);
        }

        @Override
        boolean isPackageLevel() {
            return packageLevel;
        }
    }

    static final class Func extends Obj {
        Ast.@Nullable FuncDecl decl;
        boolean isMethod;
        boolean ptrRecv;
        @Nullable Func origin;
        Type.@Nullable Named recvNamed;
        boolean packageLevel;
        boolean external;
        boolean interfaceMethod;

        Func(String name, @Nullable Type type, int pos, @Nullable Pkg pkg) {
            super(name, type, pos, pkg);
        }

        Type.Signature sig() {
            return (Type.Signature) type();
        }

        @Override
        boolean isPackageLevel() {
            return packageLevel;
        }

        Func orig() {
            return origin != null ? origin : this;
        }
    }

    static final class PkgName extends Obj {
        final Pkg imported;
        boolean used;
        final Ast.@Nullable ImportDecl decl;

        PkgName(String name, int pos, @Nullable Pkg pkg, Pkg imported, Ast.@Nullable ImportDecl decl) {
            super(name, null, pos, pkg);
            this.imported = imported;
            this.decl = decl;
        }
    }

    enum BuiltinId {
        APPEND, CAP, CLEAR, CLOSE, COMPLEX, COPY, DELETE, IMAG, LEN, MAKE, MAX, MIN, NEW, PANIC, PRINT, PRINTLN, REAL,
        RECOVER
    }

    static final class Builtin extends Obj {
        final BuiltinId which;

        Builtin(String name, BuiltinId which) {
            super(name, Universe.INVALID, -1, null);
            this.which = which;
        }
    }

    static final class Nil extends Obj {
        Nil() {
            super("nil", Universe.UNTYPED_NIL, -1, null);
        }
    }

    static final class Label extends Obj {
        boolean used;

        Label(String name, int pos) {
            super(name, null, pos, null);
        }
    }

    static final class Scope {
        final @Nullable Scope parent;
        final Map<String, Obj> elems = new LinkedHashMap<>();
        final @Nullable Object func;
        final boolean local;

        Scope(@Nullable Scope parent, @Nullable Object func, boolean local) {
            this.parent = parent;
            this.func = func;
            this.local = local;
        }

        @Nullable Obj lookupLocal(String name) {
            return elems.get(name);
        }

        @Nullable Obj insert(Obj obj) {
            var old = elems.get(obj.name);
            if (old != null) return old;
            elems.put(obj.name, obj);
            return null;
        }
    }

    static final class Pkg {
        final String path;
        final String name;
        final Scope scope;
        final boolean std;
        final List<Func> funcs = new ArrayList<>();
        final List<Obj> objects = new ArrayList<>();
        final Map<String, Object> extra = new HashMap<>();
        final String luaModule;

        Pkg(String path, String name, boolean std) {
            this.path = path;
            this.name = name;
            this.scope = new Scope(Universe.SCOPE, null, false);
            this.std = std;
            this.luaModule = "cc.internal.golang." + path.replace('/', '_');
        }
    }
}
