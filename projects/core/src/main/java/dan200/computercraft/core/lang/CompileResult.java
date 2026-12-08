// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang;

import org.jspecify.annotations.Nullable;

import java.util.List;

public record CompileResult(@Nullable String lua, List<Diagnostic> diagnostics) {
    public CompileResult {
        diagnostics = List.copyOf(diagnostics);
    }

    public static CompileResult failure(int line, String message) {
        return new CompileResult(null, List.of(Diagnostic.error(line, 1, 2, message)));
    }

    public boolean ok() {
        return lua != null;
    }
}
