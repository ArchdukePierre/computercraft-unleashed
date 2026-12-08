// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class CxxSyms {
    private CxxSyms() {
    }

    static final class Namespace {
        final String name;
        final String qualName;
        final Scope scope;
        final @Nullable Namespace parent;

        Namespace(String name, String qualName, Scope scope, @Nullable Namespace parent) {
            this.name = name;
            this.qualName = qualName;
            this.scope = scope;
            this.parent = parent;
            scope.owner = this;
            scope.name = name;
        }

        @Override
        public String toString() {
            return qualName;
        }
    }

    static final class Overload {
        final String name;
        final List<Object> fns = new ArrayList<>();
        final @Nullable Record owner;
        @Nullable List<Object> targs;
        boolean qualified;

        Overload(String name, @Nullable Record owner) {
            this.name = name;
            this.owner = owner;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    static final class ConstVal {
        final CType type;
        final long value;

        ConstVal(CType type, long value) {
            this.type = type;
            this.value = value;
        }
    }

    static final class Pack {
        final List<Object> items;

        Pack(List<Object> items) {
            this.items = items;
        }
    }

    static final class ParamPack {
        final List<Ir.Var> vars;
        final List<CType> types;

        ParamPack(List<Ir.Var> vars, List<CType> types) {
            this.vars = vars;
            this.types = types;
        }
    }

    static final class Template {
        final String name;
        List<Ast.TemplateParam> params;
        Ast.Decl decl;
        final Scope scope;
        final char kind;
        @Nullable Record owner;
        String prefix = "";
        final Map<String, Object> instances = new HashMap<>();
        final List<Template> partials = new ArrayList<>();
        final List<Template> guides = new ArrayList<>();
        @Nullable List<Ast.TArg> pattern;
        final Map<String, Ast.Decl> explicit = new HashMap<>();
        final Map<String, Scope> explicitScopes = new HashMap<>();
        final List<Ast.FuncDef> memberDefs = new ArrayList<>();
        final List<Scope> memberDefScopes = new ArrayList<>();
        final List<List<Ast.TemplateParam>> memberDefParams = new ArrayList<>();
        final List<Ast.SimpleDecl> staticDefs = new ArrayList<>();
        @Nullable Scope bindings;
        Ast.@Nullable Lambda lambda;
        boolean defined;

        Template(String name, List<Ast.TemplateParam> params, Ast.Decl decl, Scope scope, char kind) {
            this.name = name;
            this.params = params;
            this.decl = decl;
            this.scope = scope;
            this.kind = kind;
        }

        boolean isClass() {
            return kind == 'c';
        }

        boolean isFunc() {
            return kind == 'f';
        }

        @Override
        public String toString() {
            return name;
        }
    }

    static final class LambdaInfo {
        final Record rec;
        final Map<String, Capture> byName = new HashMap<>();
        Record.@Nullable Field thisField;
        boolean thisByCopy;
        @Nullable Record thisClass;
        @Nullable Object call;
        Ir.@Nullable Func encloser;

        LambdaInfo(Record rec) {
            this.rec = rec;
        }
    }

    static final class Capture {
        final Record.Field field;
        final boolean byRef;
        final CType type;
        final Record closure;

        Capture(Record.Field field, boolean byRef, CType type, Record closure) {
            this.field = field;
            this.byRef = byRef;
            this.type = type;
            this.closure = closure;
        }
    }

    static final class Found {
        final Object entity;
        final List<Record.Base> path;
        final Record owner;

        Found(Object entity, List<Record.Base> path, Record owner) {
            this.entity = entity;
            this.path = path;
            this.owner = owner;
        }
    }

    static final class CleanupScope {
        static final int BLOCK = 0;
        static final int LOOP = 1;
        static final int SWITCH = 2;
        static final int FUNC = 3;
        final int kind;
        final List<Ir.E> items = new ArrayList<>();

        CleanupScope(int kind) {
            this.kind = kind;
        }
    }

    static final class Vtable {
        final Record cls;
        final long offset;
        final int id;
        final Record sub;
        final List<Ir.@Nullable Func> entries = new ArrayList<>();
        final List<Long> adjust = new ArrayList<>();

        Vtable(Record cls, long offset, int id, Record sub) {
            this.cls = cls;
            this.offset = offset;
            this.id = id;
            this.sub = sub;
        }
    }

    static final class TypeInfo {
        final CType type;
        final int id;
        final String name;
        final String display;
        Ir.@Nullable Var object;

        TypeInfo(CType type, int id, String name, String display) {
            this.type = type;
            this.id = id;
            this.name = name;
            this.display = display;
        }
    }
}
