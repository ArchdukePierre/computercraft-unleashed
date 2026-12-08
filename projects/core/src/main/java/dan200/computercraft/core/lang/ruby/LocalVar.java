// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

final class LocalVar {
    final String name;
    final Scope owner;
    final int start;
    final int end;
    boolean read;
    boolean param;
    boolean hidden;
    String lua = "";

    LocalVar(String name, Scope owner, int start, int end) {
        this.name = name;
        this.owner = owner;
        this.start = start;
        this.end = end;
    }
}
