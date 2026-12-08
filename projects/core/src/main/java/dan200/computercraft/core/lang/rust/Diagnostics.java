// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.Diagnostic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Diagnostics {
    private static final int MAX = 100;

    private final String src;
    private final int[] lineStarts;
    private final List<Diagnostic> list = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();
    private boolean errors;
    private int errorCount;
    private boolean muted;

    Diagnostics(String src) {
        this.src = src;
        var starts = new ArrayList<Integer>();
        starts.add(0);
        for (var i = 0; i < src.length(); i++) {
            if (src.charAt(i) == '\n') starts.add(i + 1);
        }
        lineStarts = starts.stream().mapToInt(Integer::intValue).toArray();
    }

    String source() {
        return src;
    }

    void setMuted(boolean muted) {
        this.muted = muted;
    }

    boolean muted() {
        return muted;
    }

    void error(int start, int end, String message) {
        add(start, end, Diagnostic.Severity.ERROR, message);
    }

    void warning(int start, int end, String message) {
        add(start, end, Diagnostic.Severity.WARNING, message);
    }

    final List<String> mutedErrors = new ArrayList<>();

    private void add(int start, int end, Diagnostic.Severity severity, String message) {
        if (muted) {
            if (severity == Diagnostic.Severity.ERROR && mutedErrors.size() < 50) mutedErrors.add("std:" + start + ": " + message);
            return;
        }
        if (severity == Diagnostic.Severity.ERROR) {
            errors = true;
            errorCount++;
        }
        if (message.contains("{missing}")) return;
        if (list.size() >= MAX) return;
        var s = Math.max(0, Math.min(start, src.length()));
        var e = Math.max(s, Math.min(end, src.length()));
        if (!seen.add(s + ":" + message)) return;
        var line = line(s);
        var endLine = line(Math.max(s, e - 1));
        var column = s - lineStarts[line - 1] + 1;
        var endColumn = e - lineStarts[endLine - 1] + 1;
        if (e <= s) endColumn = column + 1;
        list.add(new Diagnostic(line, column, endLine, endColumn, severity, message));
    }

    boolean hasErrors() {
        return errors;
    }

    int errorCount() {
        return errorCount;
    }

    int size() {
        return list.size();
    }

    void dropWarningsFrom(int from) {
        for (var i = list.size() - 1; i >= from; i--) {
            if (!list.get(i).isError()) list.remove(i);
        }
    }

    List<Diagnostic> sorted() {
        var out = new ArrayList<>(list);
        out.sort(Comparator.comparingInt(Diagnostic::line).thenComparingInt(Diagnostic::column));
        return out;
    }

    int line(int offset) {
        var lo = 0;
        var hi = lineStarts.length - 1;
        while (lo < hi) {
            var mid = (lo + hi + 1) >>> 1;
            if (lineStarts[mid] <= offset) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo + 1;
    }

    int column(int offset) {
        return offset - lineStarts[line(offset) - 1] + 1;
    }
}
