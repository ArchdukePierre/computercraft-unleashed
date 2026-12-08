// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.rust.Ast.*;
import dan200.computercraft.core.lang.rust.Types.*;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Resolver {
    enum Ns { TYPE, VALUE }

    record Import(List<String> path, ModuleDef from, int start, int end, boolean isStd) {
    }

    static final class Scope {
        ModuleDef module;
        final Map<String, TypeParam> params = new LinkedHashMap<>();
        @Nullable Ty self;
        @Nullable TraitDef selfTrait;
        final @Nullable Scope parent;
        @Nullable Infer infer;

        Scope(ModuleDef module, @Nullable Scope parent) {
            this.module = module;
            this.parent = parent;
            if (parent != null) {
                self = parent.self;
                selfTrait = parent.selfTrait;
                infer = parent.infer;
            }
        }

        @Nullable TypeParam param(String name) {
            for (var s = this; s != null; s = s.parent) {
                var p = s.params.get(name);
                if (p != null) return p;
            }
            return null;
        }

        List<TypeParam> allParams() {
            var out = new ArrayList<TypeParam>();
            for (var s = this; s != null; s = s.parent) out.addAll(0, s.params.values());
            return out;
        }
    }

    final Diagnostics diagnostics;
    final ModuleDef stdRoot = new ModuleDef("std", null, true);
    final ModuleDef userRoot = new ModuleDef("crate", null, false);
    final Map<String, ModuleDef> crates = new LinkedHashMap<>();
    final Map<String, Object> lang = new HashMap<>();
    final List<ImplDef> impls = new ArrayList<>();
    final List<TraitDef> traits = new ArrayList<>();
    final List<FnDef> fns = new ArrayList<>();
    final List<AdtDef> adts = new ArrayList<>();
    final List<ConstDef> consts = new ArrayList<>();
    final List<TypeAliasDef> aliases = new ArrayList<>();
    final Map<ModuleDef, Map<String, Import>> imports = new IdentityHashMap<>();
    final Map<ModuleDef, List<Import>> globImports = new IdentityHashMap<>();
    private final Map<Import, Object[]> importCache = new IdentityHashMap<>();
    private final Set<Import> importsResolving = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    final Map<Object, List<ImplDef>> inherent = new HashMap<>();
    final Map<Object, ModuleDef> itemModule = new IdentityHashMap<>();
    final Map<String, Object> preludeTypes = new LinkedHashMap<>();
    final Map<String, Object> preludeValues = new LinkedHashMap<>();
    final Map<Block, ModuleDef> blockModules = new IdentityHashMap<>();

    Resolver(Diagnostics diagnostics) {
        this.diagnostics = diagnostics;
        crates.put("std", stdRoot);
        crates.put("core", stdRoot);
        crates.put("alloc", stdRoot);
    }

    void collectCrate(Crate crate, ModuleDef root) {
        collectItems(crate.items(), root);
    }

    void collectItems(List<Item> items, ModuleDef module) {
        for (var item : items) collectItem(item, module);
    }

    private void declare(ModuleDef module, Ns ns, String name, Object def, int start, int end) {
        var map = ns == Ns.TYPE ? module.types : module.values;
        if (map.containsKey(name) && !module.std) {
            diagnostics.error(start, end, "the name `" + name + "` is defined multiple times");
            return;
        }
        map.put(name, def);
    }

    private void collectItem(Item item, ModuleDef module) {
        var std = module.std;
        if (item instanceof FnDecl fn) {
            var def = new FnDef(fn.name(), FnKind.FREE, fn, module, std);
            applyFnAttrs(def, fn.attrs());
            fns.add(def);
            itemModule.put(def, module);
            declare(module, Ns.VALUE, fn.name(), def, fn.nameStart(), fn.nameEnd());
        } else if (item instanceof StructDecl s) {
            var def = new AdtDef(s.name(), AdtKind.STRUCT, module, std, s);
            def.nameStart = s.nameStart();
            def.nameEnd = s.nameEnd();
            applyAdtAttrs(def, s.attrs());
            var variant = new VariantDef(s.name(), 0, s.kind(), def);
            for (var field : s.fields()) variant.fields.add(new FieldDef(field.name(), field.pub(), field.start(), field.end()));
            def.variants.add(variant);
            adts.add(def);
            itemModule.put(def, module);
            declare(module, Ns.TYPE, s.name(), def, s.nameStart(), s.nameEnd());
            if (s.kind() == StructKind.TUPLE) {
                var ctor = new FnDef(s.name(), FnKind.CONSTRUCTOR, null, module, std);
                ctor.ctor = variant;
                module.values.put(s.name(), ctor);
            } else if (s.kind() == StructKind.UNIT) {
                module.values.put(s.name(), variant);
            }
        } else if (item instanceof EnumDecl e) {
            var def = new AdtDef(e.name(), AdtKind.ENUM, module, std, e);
            def.nameStart = e.nameStart();
            def.nameEnd = e.nameEnd();
            applyAdtAttrs(def, e.attrs());
            var index = 0;
            for (var v : e.variants()) {
                var variant = new VariantDef(v.name(), index++, v.kind(), def);
                for (var field : v.fields()) variant.fields.add(new FieldDef(field.name(), true, field.start(), field.end()));
                def.variants.add(variant);
            }
            adts.add(def);
            itemModule.put(def, module);
            declare(module, Ns.TYPE, e.name(), def, e.nameStart(), e.nameEnd());
        } else if (item instanceof TraitDecl t) {
            var def = new TraitDef(t.name(), module, std, t);
            for (var attr : t.attrs()) {
                if (attr.name().equals("lang") && !attr.args().isEmpty()) lang.put(attr.args().get(0), def);
                if (attr.name().equals("builtin") && !attr.args().isEmpty()) def.builtin = attr.args().get(0);
            }
            traits.add(def);
            itemModule.put(def, module);
            declare(module, Ns.TYPE, t.name(), def, t.nameStart(), t.nameEnd());
        } else if (item instanceof ImplDecl i) {
            var def = new ImplDef(module, std, i);
            impls.add(def);
            itemModule.put(def, module);
        } else if (item instanceof ModDecl m) {
            var child = new ModuleDef(m.name(), module, std);
            declare(module, Ns.TYPE, m.name(), child, m.start(), m.end());
            if (m.items() == null) {
                diagnostics.error(m.start(), m.end(), "modules in other files are not supported yet: put `mod " + m.name() + " { ... }` in this file");
            } else {
                collectItems(m.items(), child);
            }
        } else if (item instanceof UseDecl u) {
            module.uses.add(u);
            collectUse(u.tree(), module, u.pub(), std);
        } else if (item instanceof ConstDecl c) {
            var def = new ConstDef(c.name(), c.value(), c.isStatic(), c.mut(), module, std, c.nameStart(), c.nameEnd());
            def.typeAst = c.type();
            consts.add(def);
            itemModule.put(def, module);
            if (!c.name().equals("_")) declare(module, Ns.VALUE, c.name(), def, c.nameStart(), c.nameEnd());
        } else if (item instanceof TypeAliasDecl t) {
            var def = new TypeAliasDef(t.name(), t, module);
            aliases.add(def);
            itemModule.put(def, module);
            declare(module, Ns.TYPE, t.name(), def, t.start(), t.end());
        }
    }

    private void applyFnAttrs(FnDef def, List<Attr> attrs) {
        for (var attr : attrs) {
            if (attr.name().equals("intrinsic") && !attr.args().isEmpty()) def.intrinsic = attr.args().get(0);
            if (attr.name().equals("lua") && !attr.args().isEmpty()) def.luaName = attr.args().get(0);
            if (attr.name().equals("lang") && !attr.args().isEmpty()) lang.put(attr.args().get(0), def);
        }
    }

    private void applyAdtAttrs(AdtDef def, List<Attr> attrs) {
        for (var attr : attrs) {
            if (attr.name().equals("derive")) def.derives.addAll(attr.args());
            if (attr.name().equals("lang") && !attr.args().isEmpty()) lang.put(attr.args().get(0), def);
            if (attr.name().equals("repr_kind") && !attr.args().isEmpty()) {
                try {
                    def.repr = Repr.valueOf(attr.args().get(0).toUpperCase(java.util.Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    diagnostics.error(0, 0, "bad repr_kind " + attr.args().get(0));
                }
            }
        }
    }

    private void collectUse(UseTree tree, ModuleDef module, boolean pub, boolean std) {
        switch (tree.kind()) {
            case GLOB -> globImports.computeIfAbsent(module, m -> new ArrayList<>())
                .add(new Import(tree.path(), module, tree.start(), tree.end(), std));
            case GROUP -> {
                for (var child : tree.children()) collectUse(child, module, pub, std);
            }
            case SIMPLE -> {
                var path = tree.path();
                if (path.isEmpty()) return;
                var last = path.get(path.size() - 1);
                var importPath = path;
                var name = tree.rename() != null ? tree.rename() : last;
                if (last.equals("self")) {
                    importPath = path.subList(0, path.size() - 1);
                    if (importPath.isEmpty()) return;
                    if (tree.rename() == null) name = importPath.get(importPath.size() - 1);
                }
                if (name.equals("_")) return;
                imports.computeIfAbsent(module, m -> new LinkedHashMap<>())
                    .put(name, new Import(importPath, module, tree.start(), tree.end(), std));
            }
        }
    }

    @Nullable Object lookup(ModuleDef module, String name, Ns ns, boolean usePrelude) {
        var own = (ns == Ns.TYPE ? module.types : module.values).get(name);
        if (own != null) return own;

        var moduleImports = imports.get(module);
        if (moduleImports != null) {
            var imp = moduleImports.get(name);
            if (imp != null) {
                var target = resolveImport(imp, ns);
                if (target != null) return target;
            }
        }

        var globs = globImports.get(module);
        if (globs != null) {
            for (var glob : globs) {
                var target = resolveGlob(glob);
                if (target instanceof ModuleDef m && m != module) {
                    var found = lookup(m, name, ns, false);
                    if (found != null) return found;
                } else if (target instanceof AdtDef adt && adt.isEnum() && ns == Ns.VALUE) {
                    var variant = adt.variant(name);
                    if (variant != null) return variantValue(variant);
                } else if (target instanceof AdtDef adt && adt.isEnum() && ns == Ns.TYPE) {
                    var variant = adt.variant(name);
                    if (variant != null) return variant;
                }
            }
        }

        if (!usePrelude) return null;
        if (ns == Ns.TYPE) {
            var crate = crates.get(name);
            if (crate != null) return crate;
            if (name.equals("crate")) return module.root;
            var p = preludeTypes.get(name);
            if (p != null) return p;
        } else {
            var p = preludeValues.get(name);
            if (p != null) return p;
        }
        return null;
    }

    Object variantValue(VariantDef variant) {
        if (variant.kind == StructKind.TUPLE) return ctorFor(variant);
        return variant;
    }

    private final Map<VariantDef, FnDef> ctors = new IdentityHashMap<>();

    FnDef ctorFor(VariantDef variant) {
        return ctors.computeIfAbsent(variant, v -> {
            var fn = new FnDef(v.name, FnKind.CONSTRUCTOR, null, v.owner.module, v.owner.std);
            fn.ctor = v;
            return fn;
        });
    }

    private static final Object NONE = new Object();

    @Nullable Object resolveImport(Import imp, Ns ns) {
        var both = importCache.computeIfAbsent(imp, i -> new Object[2]);
        var cached = both[ns.ordinal()];
        if (cached != null) return cached == NONE ? null : cached;
        if (!importsResolving.add(imp)) return null;
        try {
            var target = resolveModulePath(imp.path(), imp.from(), ns, true);
            both[ns.ordinal()] = target == null ? NONE : target;
            return target;
        } finally {
            importsResolving.remove(imp);
        }
    }

    private final Map<Import, Object> globCache = new IdentityHashMap<>();

    private @Nullable Object resolveGlob(Import glob) {
        var cached = globCache.get(glob);
        if (cached != null) return cached;
        if (!importsResolving.add(glob)) return null;
        try {
            var target = resolveModulePath(glob.path(), glob.from(), Ns.TYPE, true);
            if (target != null) globCache.put(glob, target);
            return target;
        } finally {
            importsResolving.remove(glob);
        }
    }

    @Nullable Object resolveModulePath(List<String> path, ModuleDef from, Ns ns, boolean isUse) {
        if (path.isEmpty()) return null;
        Object current = null;
        for (var i = 0; i < path.size(); i++) {
            var name = path.get(i);
            var last = i == path.size() - 1;
            var segNs = last ? ns : Ns.TYPE;
            if (i == 0) {
                switch (name) {
                    case "crate" -> current = from.root;
                    case "self" -> current = from;
                    case "super" -> current = from.parent == null ? from : from.parent;
                    default -> current = lookup(from, name, segNs, true);
                }
                if (current == null && last && ns == Ns.VALUE) current = null;
            } else if (current instanceof ModuleDef m) {
                if (name.equals("super")) {
                    current = m.parent == null ? m : m.parent;
                } else if (name.equals("self")) {
                    current = m;
                } else {
                    current = lookup(m, name, segNs, false);
                }
            } else if (current instanceof AdtDef adt && adt.isEnum()) {
                var variant = adt.variant(name);
                if (variant == null) return null;
                current = segNs == Ns.VALUE ? variantValue(variant) : variant;
            } else {
                return null;
            }
            if (current == null) return null;
        }
        return current;
    }

    void buildPrelude() {
        var prelude = resolveModulePath(List.of("std", "prelude"), stdRoot, Ns.TYPE, true);
        if (!(prelude instanceof ModuleDef module)) throw new IllegalStateException("std has no prelude");
        for (var name : module.types.keySet()) preludeTypes.put(name, module.types.get(name));
        for (var name : module.values.keySet()) preludeValues.put(name, module.values.get(name));
        var moduleImports = imports.get(module);
        if (moduleImports != null) {
            for (var entry : moduleImports.entrySet()) {
                var t = resolveImport(entry.getValue(), Ns.TYPE);
                if (t != null) preludeTypes.put(entry.getKey(), t);
                var v = resolveImport(entry.getValue(), Ns.VALUE);
                if (v != null) preludeValues.put(entry.getKey(), v);
            }
        }
    }

    void checkImports() {
        for (var entry : imports.entrySet()) {
            if (entry.getKey().std) continue;
            for (var imp : entry.getValue().values()) {
                if (resolveImport(imp, Ns.TYPE) == null && resolveImport(imp, Ns.VALUE) == null) {
                    reportUnresolved(imp);
                }
            }
        }
        for (var entry : globImports.entrySet()) {
            if (entry.getKey().std) continue;
            for (var glob : entry.getValue()) {
                if (resolveGlob(glob) == null) reportUnresolved(glob);
            }
        }
    }

    private void reportUnresolved(Import imp) {
        var path = imp.path();
        Object current = null;
        for (var i = 0; i < path.size(); i++) {
            var sub = path.subList(0, i + 1);
            var found = resolveModulePath(sub, imp.from(), Ns.TYPE, true);
            if (found == null) found = resolveModulePath(sub, imp.from(), Ns.VALUE, true);
            if (found == null) {
                if (i == 0) {
                    diagnostics.error(imp.start(), imp.end(), "unresolved import `" + path.get(0) + "`: use of unresolved module or unlinked crate `" + path.get(0) + "`");
                } else {
                    var where = current instanceof ModuleDef m ? m.name : String.join("::", path.subList(0, i));
                    diagnostics.error(imp.start(), imp.end(), "unresolved import `" + String.join("::", path) + "`: no `" + path.get(i) + "` in `" + where + "`");
                }
                return;
            }
            current = found;
        }
    }
}
