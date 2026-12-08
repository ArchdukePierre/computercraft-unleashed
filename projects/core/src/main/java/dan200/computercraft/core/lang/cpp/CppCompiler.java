// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cpp;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.LanguageCompiler;
import dan200.computercraft.core.lang.cfamily.CFamily;

import java.util.List;

public final class CppCompiler implements LanguageCompiler {
    @Override
    public String id() {
        return "cpp";
    }

    @Override
    public String name() {
        return "C++";
    }

    @Override
    public List<String> extensions() {
        return List.of("cpp", "cc", "cxx");
    }

    @Override
    public CompileResult compile(String source, String chunkName) {
        return CFamily.compile(source, chunkName, true, false);
    }

    @Override
    public List<Diagnostic> check(String source) {
        return CFamily.check(source, true);
    }
}
