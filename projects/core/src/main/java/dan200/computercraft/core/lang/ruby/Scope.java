// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Scope {
    enum Kind { MAIN, DEF, CLASS, BLOCK, LAMBDA }

    final Kind kind;
    final @Nullable Scope parent;
    private final Map<String, LocalVar> byName = new HashMap<>();
    final List<LocalVar> locals = new ArrayList<>();
    final @Nullable String method;
    int numbered;
    boolean usesIt;
    boolean explicitParams;

    Scope(Kind kind, @Nullable Scope parent, @Nullable String method) {
        this.kind = kind;
        this.parent = parent;
        this.method = method;
    }

    boolean isBlock() {
        return kind == Kind.BLOCK || kind == Kind.LAMBDA;
    }

    @Nullable
    LocalVar lookup(String name) {
        for (var scope = this; scope != null; scope = scope.parent) {
            var local = scope.byName.get(name);
            if (local != null) return local;
            if (!scope.isBlock()) return null;
        }
        return null;
    }

    @Nullable
    LocalVar own(String name) {
        return byName.get(name);
    }

    LocalVar declare(String name, int start, int end) {
        var existing = byName.get(name);
        if (existing != null) return existing;
        var local = new LocalVar(name, this, start, end);
        byName.put(name, local);
        locals.add(local);
        return local;
    }

    Scope hard() {
        var scope = this;
        while (scope.isBlock() && scope.parent != null) scope = scope.parent;
        return scope;
    }
}
