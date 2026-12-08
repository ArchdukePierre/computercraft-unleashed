// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.Diagnostic;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Diags {
    static final class Fatal extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Fatal() {
            super(null, null, false, false);
        }
    }

    private static final int MAX_ERRORS = 50;

    private final List<Diagnostic> list = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();
    private int errors;
    int muted;
    int mutedErrors;
    boolean lenient;

    boolean hasErrors() {
        return errors > 0;
    }

    int errorCount() {
        return errors;
    }

    void warn(int line, int col, int endCol, String message) {
        add(line, col, endCol, Diagnostic.Severity.WARNING, message);
    }

    void error(int line, int col, int endCol, String message) {
        add(line, col, endCol, Diagnostic.Severity.ERROR, message);
    }

    void error(@Nullable Token tok, String message) {
        if (tok == null) {
            error(1, 1, 2, message);
        } else {
            error(tok.line, tok.col, tok.endCol(), message);
        }
    }

    void note(@Nullable Token tok, String message) {
    }

    java.util.Set<Integer> quietFiles = java.util.Set.of();

    void warning(@Nullable Token tok, String message) {
        if (tok == null || quietFiles.contains(tok.file)) return;
        add(tok.line, tok.col, tok.endCol(), Diagnostic.Severity.WARNING, message);
    }

    void fatal(@Nullable Token tok, String message) {
        error(tok, message);
        throw new Fatal();
    }

    private void add(int line, int col, int endCol, Diagnostic.Severity severity, String message) {
        if (muted > 0) {
            if (severity == Diagnostic.Severity.ERROR) mutedErrors++;
            return;
        }
        var key = line + ":" + col + ":" + severity + ":" + message;
        if (!seen.add(key)) return;
        list.add(new Diagnostic(line, col, line, Math.max(endCol, col + 1), severity, message));
        if (severity == Diagnostic.Severity.ERROR) {
            errors++;
            if (errors >= MAX_ERRORS) throw new Fatal();
        }
    }

    List<Diagnostic> sorted() {
        var out = new ArrayList<>(list);
        out.sort(Comparator.comparingInt(Diagnostic::line).thenComparingInt(Diagnostic::column));
        return out;
    }
}
