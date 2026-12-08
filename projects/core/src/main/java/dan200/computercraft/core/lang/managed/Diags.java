// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import dan200.computercraft.core.lang.Diagnostic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class Diags {
    private static final int LIMIT = 100;
    private final List<Diagnostic> list = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();
    private int errors;

    public void error(int line, int col, int endCol, String message) {
        add(new Diagnostic(line, col, line, endCol, Diagnostic.Severity.ERROR, message));
    }

    public void error(int line, int col, int endLine, int endCol, String message) {
        add(new Diagnostic(line, col, endLine, endCol, Diagnostic.Severity.ERROR, message));
    }

    public void warning(int line, int col, int endCol, String message) {
        add(new Diagnostic(line, col, line, endCol, Diagnostic.Severity.WARNING, message));
    }

    private void add(Diagnostic d) {
        if (list.size() >= LIMIT) return;
        if (!seen.add(d.line() + ":" + d.column() + ":" + d.message())) return;
        if (d.isError()) errors++;
        list.add(d);
    }

    public int mark() {
        return list.size();
    }

    public void reset(int mark) {
        while (list.size() > mark) {
            var d = list.remove(list.size() - 1);
            seen.remove(d.line() + ":" + d.column() + ":" + d.message());
            if (d.isError()) errors--;
        }
    }

    public boolean hasErrors() {
        return errors > 0;
    }

    public int errorCount() {
        return errors;
    }

    public List<Diagnostic> sorted() {
        var out = new ArrayList<>(list);
        out.sort(Comparator.comparingInt(Diagnostic::line).thenComparingInt(Diagnostic::column));
        return out;
    }
}
