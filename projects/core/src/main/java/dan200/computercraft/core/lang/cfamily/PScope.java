// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class PScope {
    static final int TYPE = 1;
    static final int CLASS_TEMPLATE = 2;
    static final int NAMESPACE = 3;
    static final int VALUE = 4;
    static final int FUNC_TEMPLATE = 5;
    static final int VAR_TEMPLATE = 6;
    static final int CONCEPT = 7;
    static final int DEPENDENT_TYPE = 8;
    static final int TEMPLATE_TEMPLATE_PARAM = 9;

    final @Nullable PScope parent;
    final String name;
    final boolean isClass;
    final boolean isNamespace;
    final Map<String, Integer> names = new HashMap<>();
    final Map<String, PScope> members = new HashMap<>();
    final List<PScope> usings = new ArrayList<>();
    final List<PScope> bases = new ArrayList<>();
    boolean dependent;
    boolean templateParams;
    boolean templateClass;

    PScope(@Nullable PScope parent, String name, boolean isClass, boolean isNamespace) {
        this.parent = parent;
        this.name = name;
        this.isClass = isClass;
        this.isNamespace = isNamespace;
    }

    void declare(String id, int kind) {
        var old = names.get(id);
        if (old != null && old == NAMESPACE && kind != NAMESPACE) return;
        if (old != null && (old == CLASS_TEMPLATE || old == FUNC_TEMPLATE) && kind == VALUE) return;
        if (old != null && old == CLASS_TEMPLATE && kind == FUNC_TEMPLATE) return;
        if (old != null && old == FUNC_TEMPLATE && kind == CLASS_TEMPLATE) {
            names.put(id, CLASS_TEMPLATE);
            return;
        }
        names.put(id, kind);
    }

    int lookupHere(String id, int depth) {
        var k = names.get(id);
        if (k != null) return k;
        if (depth > 16) return 0;
        for (var b : bases) {
            var r = b.lookupHere(id, depth + 1);
            if (r != 0) return r;
        }
        for (var u : usings) {
            var r = u.lookupHere(id, depth + 1);
            if (r != 0) return r;
        }
        return 0;
    }

    @Nullable PScope memberScope(String id, int depth) {
        var s = members.get(id);
        if (s != null) return s;
        if (isClass && name.equals(id)) return this;
        if (depth > 16) return null;
        for (var b : bases) {
            var r = b.memberScope(id, depth + 1);
            if (r != null) return r;
        }
        for (var u : usings) {
            var r = u.memberScope(id, depth + 1);
            if (r != null) return r;
        }
        return null;
    }

    int lookup(String id) {
        for (var s = this; s != null; s = s.parent) {
            var r = s.lookupHere(id, 0);
            if (r != 0) return r;
        }
        return 0;
    }

    @Nullable PScope findScope(String id) {
        for (var s = this; s != null; s = s.parent) {
            var k = s.lookupHere(id, 0);
            if (k != 0) {
                if (k == NAMESPACE || k == TYPE || k == CLASS_TEMPLATE || k == DEPENDENT_TYPE) {
                    return s.memberScope(id, 0);
                }
                return null;
            }
        }
        return null;
    }

    boolean inDependentContext() {
        for (var s = this; s != null; s = s.parent) {
            if (s.dependent) return true;
        }
        return false;
    }
}
