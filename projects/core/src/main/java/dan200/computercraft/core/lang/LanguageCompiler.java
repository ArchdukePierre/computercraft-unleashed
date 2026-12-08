// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang;

import java.util.List;

public interface LanguageCompiler {
    String id();

    String name();

    List<String> extensions();

    CompileResult compile(String source, String chunkName);

    default List<Diagnostic> check(String source) {
        return compile(source, "=check").diagnostics();
    }
}
