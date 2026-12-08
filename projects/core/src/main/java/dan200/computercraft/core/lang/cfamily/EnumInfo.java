// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class EnumInfo {
    final String name;
    String qualName;
    final @Nullable Token tok;
    CType underlying = CType.INT;
    boolean fixed;
    boolean scoped;
    boolean complete;
    final List<Const> items = new ArrayList<>();

    EnumInfo(String name, @Nullable Token tok) {
        this.name = name;
        this.qualName = name;
        this.tok = tok;
    }

    String displayName(boolean cpp) {
        if (name.isEmpty()) return (cpp ? "" : "enum ") + "(unnamed enum)";
        return cpp ? qualName : "enum " + name;
    }

    static final class Const {
        final String name;
        final long value;
        final EnumInfo owner;
        CType type;
        final @Nullable Token tok;

        Const(String name, long value, EnumInfo owner, CType type, @Nullable Token tok) {
            this.name = name;
            this.value = value;
            this.owner = owner;
            this.type = type;
            this.tok = tok;
        }
    }
}
