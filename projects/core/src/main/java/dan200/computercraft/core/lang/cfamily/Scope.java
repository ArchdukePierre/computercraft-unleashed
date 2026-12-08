// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Scope {
    static final int FILE = 0;
    static final int FUNC = 1;
    static final int BLOCK = 2;
    static final int PROTO = 3;
    static final int CLASS = 4;
    static final int NAMESPACE = 5;
    static final int TEMPLATE = 6;

    final @Nullable Scope parent;
    final int kind;
    final Map<String, Object> names = new HashMap<>();
    final Map<String, Object> tags = new HashMap<>();
    final List<Scope> usings = new ArrayList<>();
    @Nullable Object owner;
    String name = "";

    Scope(@Nullable Scope parent, int kind) {
        this.parent = parent;
        this.kind = kind;
    }

    @Nullable Object lookupLocal(String id) {
        return names.get(id);
    }

    static final class Typedef {
        final String name;
        final CType type;
        final @Nullable Token tok;

        Typedef(String name, CType type, @Nullable Token tok) {
            this.name = name;
            this.type = type;
            this.tok = tok;
        }
    }
}
