// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Record {
    final String kind;
    final boolean isUnion;
    String name;
    String qualName;
    final @Nullable Token tok;
    final int id;
    boolean complete;
    boolean beingDefined;
    long size;
    int align = 1;
    int pack;
    final List<Field> fields = new ArrayList<>();

    final List<Base> bases = new ArrayList<>();
    final Map<String, List<Ir.Func>> methods = new LinkedHashMap<>();
    final List<Ir.Func> ctors = new ArrayList<>();
    Ir.@Nullable Func dtor;
    final List<Ir.Func> vtable = new ArrayList<>();
    boolean polymorphic;
    boolean isAbstract;
    boolean isFinal;
    final Map<String, Object> members = new LinkedHashMap<>();
    @Nullable Object scope;
    @Nullable Object template;
    @Nullable List<Object> targs;
    boolean userCtor;
    boolean userCopyCtor;
    boolean userMoveCtor;
    boolean userCopyAssign;
    boolean userMoveAssign;
    boolean userDtor;
    boolean hasDefaultMemberInits;
    boolean lambda;
    boolean trivialCopy = true;
    boolean trivialDtor = true;
    boolean trivialDefault = true;
    final List<Object> friends = new ArrayList<>();
    @Nullable Record outer;
    @Nullable Object namespace;
    int vtableId;
    int tparamIndex = -1;
    boolean tparamPack;
    boolean dependentId;
    final List<Object> vtables = new ArrayList<>();
    @Nullable Object lambdaInfo;
    boolean ownVptr;
    @Nullable Base primary;
    boolean empty;
    boolean vtableUsed;
    @Nullable Record inheritsCtors;
    final List<Ir.Func> conversions = new ArrayList<>();

    Record(String kind, String name, @Nullable Token tok, int id) {
        this.kind = kind;
        this.isUnion = kind.equals("union");
        this.name = name;
        this.qualName = name;
        this.tok = tok;
        this.id = id;
    }

    String displayName(boolean cpp) {
        if (name.isEmpty()) {
            return (cpp ? "" : kind + " ") + "(unnamed " + kind + (tok == null ? "" : " at line " + tok.lline) + ")";
        }
        return cpp ? qualName : kind + " " + name;
    }

    @Nullable List<Field> findField(String fieldName) {
        for (var f : fields) {
            if (f.name.equals(fieldName)) return new ArrayList<>(List.of(f));
            if (f.anonymous && f.type.rec != null) {
                var inner = f.type.rec.findField(fieldName);
                if (inner != null) {
                    inner.add(0, f);
                    return inner;
                }
            }
        }
        return null;
    }

    boolean isDerivedFrom(Record other) {
        for (var b : bases) {
            if (b.rec == other || b.rec.isDerivedFrom(other)) return true;
        }
        return false;
    }

    @Override
    public String toString() {
        return displayName(false);
    }

    static final class Field {
        final String name;
        CType type;
        long offset;
        int bitWidth = -1;
        int bitOffset;
        boolean anonymous;
        int access;
        boolean mutable;
        @Nullable Object defaultInit;
        final @Nullable Token tok;
        final Record owner;

        Field(String name, CType type, @Nullable Token tok, Record owner) {
            this.name = name;
            this.type = type;
            this.tok = tok;
            this.owner = owner;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    static final class Base {
        final Record rec;
        long offset;
        final boolean isVirtual;
        final int access;
        @Nullable Field field;

        Base(Record rec, boolean isVirtual, int access) {
            this.rec = rec;
            this.isVirtual = isVirtual;
            this.access = access;
        }
    }
}
