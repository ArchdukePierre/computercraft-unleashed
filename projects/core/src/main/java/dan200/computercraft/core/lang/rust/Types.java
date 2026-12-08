// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Types {
    private Types() {
    }

    sealed interface Ty permits Prim, TupleTy, ArrayTy, SliceTy, RefTy, AdtTy, FnPtrTy, FnDefTy, ClosureTy, ParamTy, InferTy, DynTy, ProjTy, ErrorTy {
    }

    enum PrimKind {
        I8("i8", true, true, 8), I16("i16", true, true, 16), I32("i32", true, true, 32), I64("i64", true, true, 64),
        I128("i128", true, true, 128), ISIZE("isize", true, true, 64), U8("u8", true, false, 8),
        U16("u16", true, false, 16), U32("u32", true, false, 32), U64("u64", true, false, 64),
        U128("u128", true, false, 128), USIZE("usize", true, false, 64), F32("f32", false, true, 32),
        F64("f64", false, true, 64), BOOL("bool", false, false, 1), CHAR("char", false, false, 32),
        STR("str", false, false, 0), NEVER("!", false, false, 0);

        final String name;
        final boolean integer;
        final boolean signed;
        final int bits;

        PrimKind(String name, boolean integer, boolean signed, int bits) {
            this.name = name;
            this.integer = integer;
            this.signed = signed;
            this.bits = bits;
        }

        boolean isFloat() {
            return this == F32 || this == F64;
        }

        boolean isNumeric() {
            return integer || isFloat();
        }

        double min() {
            if (!integer) return Double.NEGATIVE_INFINITY;
            if (!signed) return 0;
            return -Math.pow(2, bits - 1);
        }

        double max() {
            if (!integer) return Double.POSITIVE_INFINITY;
            if (!signed) return Math.pow(2, bits) - 1;
            return Math.pow(2, bits - 1) - 1;
        }

        static @Nullable PrimKind byName(String name) {
            for (var kind : values()) {
                if (kind.name.equals(name) && kind != NEVER) return kind;
            }
            return null;
        }
    }

    record Prim(PrimKind kind) implements Ty {
        @Override
        public String toString() {
            return kind.name;
        }
    }

    static final Map<PrimKind, Prim> PRIMS = new HashMap<>();

    static {
        for (var kind : PrimKind.values()) PRIMS.put(kind, new Prim(kind));
    }

    static Prim prim(PrimKind kind) {
        var p = PRIMS.get(kind);
        if (p == null) throw new IllegalStateException();
        return p;
    }

    static final Prim BOOL = prim(PrimKind.BOOL);
    static final Prim CHAR = prim(PrimKind.CHAR);
    static final Prim STR = prim(PrimKind.STR);
    static final Prim I32 = prim(PrimKind.I32);
    static final Prim I64 = prim(PrimKind.I64);
    static final Prim U8 = prim(PrimKind.U8);
    static final Prim U32 = prim(PrimKind.U32);
    static final Prim USIZE = prim(PrimKind.USIZE);
    static final Prim F64 = prim(PrimKind.F64);
    static final Prim NEVER = prim(PrimKind.NEVER);
    static final TupleTy UNIT = new TupleTy(List.of());
    static final ErrorTy ERROR = new ErrorTy();

    record TupleTy(List<Ty> elems) implements Ty {
    }

    record ArrayTy(Ty elem, long len) implements Ty {
    }

    record SliceTy(Ty elem) implements Ty {
    }

    record RefTy(Ty inner, boolean mut) implements Ty {
    }

    record AdtTy(AdtDef def, List<Ty> args) implements Ty {
    }

    record FnPtrTy(List<Ty> params, Ty ret) implements Ty {
    }

    record FnDefTy(FnDef def, List<Ty> args) implements Ty {
    }

    record ClosureTy(ClosureDef def, List<Ty> args) implements Ty {
        List<Ty> params() {
            if (def.outer.isEmpty()) return def.params;
            var map = Infer.mapOf(def.outer, args);
            var out = new ArrayList<Ty>();
            for (var p : def.params) out.add(Infer.subst(p, map));
            return out;
        }

        Ty ret() {
            if (def.outer.isEmpty()) return def.ret;
            return Infer.subst(def.ret, Infer.mapOf(def.outer, args));
        }
    }

    record ParamTy(TypeParam param) implements Ty {
    }

    record InferTy(TyVar var) implements Ty {
    }

    record DynTy(TraitRef trait, Map<String, Ty> assoc) implements Ty {
    }

    record ProjTy(TraitRef trait, String name) implements Ty {
    }

    record ErrorTy() implements Ty {
    }

    record TraitRef(TraitDef def, Ty self, List<Ty> args) {
    }

    static final class TyVar {
        enum Kind { GENERAL, INT, FLOAT }

        final int id;
        Kind kind;
        @Nullable Ty binding;
        final int origin;

        TyVar(int id, Kind kind, int origin) {
            this.id = id;
            this.kind = kind;
            this.origin = origin;
        }
    }

    static final class TypeParam {
        final String name;
        final int index;
        final List<TraitRef> bounds = new ArrayList<>();
        @Nullable Ty deflt;
        final boolean isSelf;
        @Nullable Ty constType;

        TypeParam(String name, int index, boolean isSelf) {
            this.name = name;
            this.index = index;
            this.isSelf = isSelf;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    enum AdtKind { STRUCT, ENUM }

    enum Repr {
        PLAIN,
        STRING, VEC, BOX, RC, WEAK, REFCELL, CELL, REF, REF_MUT, HASHMAP, HASHSET, BTREEMAP, BTREESET, VECDEQUE,
        BINARYHEAP, OPTION, FORMATTER, OPAQUE
    }

    static final class FieldDef {
        final String name;
        Ty type = ERROR;
        final boolean pub;
        final int start;
        final int end;

        FieldDef(String name, boolean pub, int start, int end) {
            this.name = name;
            this.pub = pub;
            this.start = start;
            this.end = end;
        }
    }

    static final class VariantDef {
        final String name;
        final int index;
        final Ast.StructKind kind;
        final List<FieldDef> fields = new ArrayList<>();
        long discriminant;
        AdtDef owner;

        VariantDef(String name, int index, Ast.StructKind kind, AdtDef owner) {
            this.name = name;
            this.index = index;
            this.kind = kind;
            this.owner = owner;
        }

        @Nullable FieldDef field(String name) {
            for (var field : fields) {
                if (field.name.equals(name)) return field;
            }
            return null;
        }
    }

    static final class AdtDef {
        final String name;
        final AdtKind kind;
        final List<TypeParam> generics = new ArrayList<>();
        final List<VariantDef> variants = new ArrayList<>();
        final Set<String> derives = new HashSet<>();
        final ModuleDef module;
        Repr repr = Repr.PLAIN;
        final boolean std;
        final Ast.@Nullable Item ast;
        int nameStart;
        int nameEnd;

        AdtDef(String name, AdtKind kind, ModuleDef module, boolean std, Ast.@Nullable Item ast) {
            this.name = name;
            this.kind = kind;
            this.module = module;
            this.std = std;
            this.ast = ast;
        }

        VariantDef struct() {
            return variants.get(0);
        }

        boolean isEnum() {
            return kind == AdtKind.ENUM;
        }

        boolean isCLike() {
            if (kind != AdtKind.ENUM || variants.isEmpty()) return false;
            for (var variant : variants) {
                if (!variant.fields.isEmpty() || variant.kind != Ast.StructKind.UNIT) return false;
            }
            return true;
        }

        @Nullable VariantDef variant(String name) {
            for (var variant : variants) {
                if (variant.name.equals(name)) return variant;
            }
            return null;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    enum FnKind { FREE, INHERENT, TRAIT_METHOD, IMPL_METHOD, CONSTRUCTOR }

    static final class FnDef {
        final String name;
        final FnKind kind;
        final List<TypeParam> generics = new ArrayList<>();
        int parentGenerics;
        final List<Ty> params = new ArrayList<>();
        Ty ret = UNIT;
        Ast.@Nullable SelfKind selfKind;
        final Ast.@Nullable FnDecl ast;
        @Nullable ImplDef impl;
        @Nullable TraitDef trait;
        final ModuleDef module;
        @Nullable String intrinsic;
        @Nullable String luaName;
        final boolean std;
        final List<TraitRef> predicates = new ArrayList<>();
        Checker.@Nullable Body body;
        boolean checking;
        @Nullable VariantDef ctor;
        boolean hasDefault;

        FnDef(String name, FnKind kind, Ast.@Nullable FnDecl ast, ModuleDef module, boolean std) {
            this.name = name;
            this.kind = kind;
            this.ast = ast;
            this.module = module;
            this.std = std;
        }

        boolean isMethod() {
            return selfKind != null;
        }

        String qualifiedName() {
            if (impl != null) return Infer.display(impl.self) + "::" + name;
            if (trait != null) return trait.name + "::" + name;
            return name;
        }

        @Override
        public String toString() {
            return qualifiedName();
        }
    }

    static final class AssocTypeDef {
        final String name;
        final List<TraitRef> bounds = new ArrayList<>();
        final List<Checker.ProjPred> projs = new ArrayList<>();
        @Nullable Ty deflt;

        AssocTypeDef(String name) {
            this.name = name;
        }
    }

    static final class ConstDef {
        final String name;
        Ty type = ERROR;
        final Ast.@Nullable Expr value;
        final boolean isStatic;
        final boolean mut;
        final ModuleDef module;
        final boolean std;
        @Nullable ImplDef impl;
        @Nullable TraitDef trait;
        Checker.@Nullable Body body;
        boolean checking;
        final int start;
        final int end;
        Ast.@Nullable TypeExpr typeAst;

        ConstDef(String name, Ast.@Nullable Expr value, boolean isStatic, boolean mut, ModuleDef module, boolean std, int start, int end) {
            this.name = name;
            this.value = value;
            this.isStatic = isStatic;
            this.mut = mut;
            this.module = module;
            this.std = std;
            this.start = start;
            this.end = end;
        }
    }

    static final class TraitDef {
        final String name;
        final TypeParam self = new TypeParam("Self", 0, true);
        final List<TypeParam> generics = new ArrayList<>();
        final List<TraitRef> supertraits = new ArrayList<>();
        final Map<String, FnDef> methods = new LinkedHashMap<>();
        final Map<String, AssocTypeDef> types = new LinkedHashMap<>();
        final Map<String, ConstDef> consts = new LinkedHashMap<>();
        final List<ImplDef> impls = new ArrayList<>();
        final ModuleDef module;
        final boolean std;
        final Ast.@Nullable TraitDecl ast;
        @Nullable String builtin;

        TraitDef(String name, ModuleDef module, boolean std, Ast.@Nullable TraitDecl ast) {
            this.name = name;
            this.module = module;
            this.std = std;
            this.ast = ast;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    static final class ImplDef {
        final List<TypeParam> generics = new ArrayList<>();
        @Nullable TraitRef trait;
        Ty self = ERROR;
        final Map<String, FnDef> methods = new LinkedHashMap<>();
        final Map<String, Ty> types = new LinkedHashMap<>();
        final Map<String, ConstDef> consts = new LinkedHashMap<>();
        final List<TraitRef> predicates = new ArrayList<>();
        final ModuleDef module;
        final boolean std;
        final Ast.@Nullable ImplDecl ast;
        @Nullable String derived;

        ImplDef(ModuleDef module, boolean std, Ast.@Nullable ImplDecl ast) {
            this.module = module;
            this.std = std;
            this.ast = ast;
        }
    }

    static final class TypeAliasDef {
        final String name;
        final List<TypeParam> generics = new ArrayList<>();
        Ty type = ERROR;
        final Ast.@Nullable TypeAliasDecl ast;
        final ModuleDef module;
        boolean resolving;
        boolean resolved;

        TypeAliasDef(String name, Ast.@Nullable TypeAliasDecl ast, ModuleDef module) {
            this.name = name;
            this.ast = ast;
            this.module = module;
        }
    }

    static final class ModuleDef {
        final String name;
        final @Nullable ModuleDef parent;
        final Map<String, Object> types = new LinkedHashMap<>();
        final Map<String, Object> values = new LinkedHashMap<>();
        final List<Ast.UseDecl> uses = new ArrayList<>();
        final List<ModuleDef> globs = new ArrayList<>();
        final List<Object> globEnums = new ArrayList<>();
        final boolean std;
        ModuleDef root;

        ModuleDef(String name, @Nullable ModuleDef parent, boolean std) {
            this.name = name;
            this.parent = parent;
            this.std = std;
            this.root = parent == null ? this : parent.root;
        }

        String path() {
            if (parent == null) return name;
            return parent.path() + "::" + name;
        }

        @Override
        public String toString() {
            return path();
        }
    }

    static final class Local {
        final String name;
        Ty type;
        final boolean mut;
        final int id;
        final int start;
        final int end;
        boolean borrowedMut;
        boolean used;
        boolean assigned;
        boolean declaredWithoutInit;
        boolean byRef;
        boolean byRefMut;

        Local(String name, Ty type, boolean mut, int id, int start, int end) {
            this.name = name;
            this.type = type;
            this.mut = mut;
            this.id = id;
            this.start = start;
            this.end = end;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    static final class ClosureDef {
        final int id;
        final List<Ty> params = new ArrayList<>();
        Ty ret = ERROR;
        final Ast.ClosureExpr ast;
        final List<Local> captures = new ArrayList<>();
        final int start;
        List<TypeParam> outer = List.of();

        ClosureDef(int id, Ast.ClosureExpr ast) {
            this.id = id;
            this.ast = ast;
            this.start = ast.start();
        }
    }
}
