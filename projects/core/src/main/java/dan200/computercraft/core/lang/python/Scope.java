// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Scope {
    enum Kind {
        MODULE, FUNCTION, CLASS, COMPREHENSION,
    }

    enum NameKind {
        LOCAL,
        GLOBAL,
        FREE,
        CLASS,
    }

    final Kind kind;
    final @Nullable Scope parent;
    final String name;
    final Node node;
    final List<Scope> children = new ArrayList<>();

    final Set<String> assigned = new LinkedHashSet<>();
    final Set<String> parameters = new LinkedHashSet<>();
    final Set<String> globals = new LinkedHashSet<>();
    final Set<String> nonlocals = new LinkedHashSet<>();
    final Set<String> used = new LinkedHashSet<>();
    final Set<String> deleted = new LinkedHashSet<>();
    final Map<String, NameKind> resolved = new HashMap<>();
    final Map<String, Scope> owners = new HashMap<>();

    boolean isGenerator;
    boolean usesClassCell;
    boolean needsClassCell;
    boolean usesLocalsDict;
    String qualname = "";

    Scope(Kind kind, @Nullable Scope parent, String name, Node node) {
        this.kind = kind;
        this.parent = parent;
        this.name = name;
        this.node = node;
        if (parent != null) parent.children.add(this);
    }

    NameKind lookup(String name) {
        var kind = resolved.get(name);
        if (kind != null) return kind;
        return this.kind == Kind.CLASS ? NameKind.CLASS : this.kind == Kind.MODULE ? NameKind.GLOBAL : resolveLate(name);
    }

    private NameKind resolveLate(String name) {
        for (var s = parent; s != null; s = s.parent) {
            if (s.kind == Kind.CLASS) continue;
            if (s.kind == Kind.MODULE) return NameKind.GLOBAL;
            var k = s.resolved.get(name);
            if (k == NameKind.LOCAL || k == NameKind.FREE) {
                owners.put(name, k == NameKind.LOCAL ? s : s.owners.getOrDefault(name, s));
                resolved.put(name, NameKind.FREE);
                return NameKind.FREE;
            }
        }
        return NameKind.GLOBAL;
    }

    @Nullable Scope owner(String name) {
        return owners.get(name);
    }

    boolean isFunctionLike() {
        return kind == Kind.FUNCTION || kind == Kind.COMPREHENSION;
    }

    void resolve() {
        for (var name : used) resolveName(name);
        for (var name : assigned) resolveName(name);
        for (var name : nonlocals) resolveName(name);
        for (var name : globals) resolveName(name);
        for (var child : children) child.resolve();
    }

    private void resolveName(String name) {
        if (resolved.containsKey(name)) return;
        switch (kind) {
            case MODULE -> resolved.put(name, NameKind.GLOBAL);
            case CLASS -> {
                if (globals.contains(name)) {
                    resolved.put(name, NameKind.GLOBAL);
                } else if (nonlocals.contains(name)) {
                    resolved.put(name, NameKind.FREE);
                    owners.put(name, findEnclosing(name));
                } else if (assigned.contains(name)) {
                    resolved.put(name, NameKind.CLASS);
                } else {
                    var owner = findEnclosingOrNull(name);
                    if (owner != null) {
                        resolved.put(name, NameKind.FREE);
                        owners.put(name, owner);
                    } else {
                        resolved.put(name, NameKind.CLASS);
                    }
                }
            }
            default -> {
                if (globals.contains(name)) {
                    resolved.put(name, NameKind.GLOBAL);
                } else if (nonlocals.contains(name)) {
                    resolved.put(name, NameKind.FREE);
                    owners.put(name, findEnclosing(name));
                } else if (assigned.contains(name) || parameters.contains(name)) {
                    resolved.put(name, NameKind.LOCAL);
                } else {
                    var owner = findEnclosingOrNull(name);
                    if (owner != null) {
                        resolved.put(name, NameKind.FREE);
                        owners.put(name, owner);
                    } else {
                        resolved.put(name, NameKind.GLOBAL);
                    }
                }
            }
        }
    }

    private Scope findEnclosing(String name) {
        var owner = findEnclosingOrNull(name);
        if (owner == null) throw new IllegalStateException("No binding for nonlocal " + name);
        return owner;
    }

    @Nullable Scope findEnclosingOrNull(String name) {
        for (var s = parent; s != null; s = s.parent) {
            if (s.kind == Kind.CLASS) continue;
            if (s.kind == Kind.MODULE) return null;
            if (s.globals.contains(name)) return null;
            if (s.nonlocals.contains(name)) {
                var owner = s.findEnclosingOrNull(name);
                return owner;
            }
            if (s.assigned.contains(name) || s.parameters.contains(name)) return s;
        }
        return null;
    }
}
