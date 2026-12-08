// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang;

public record Diagnostic(int line, int column, int endLine, int endColumn, Severity severity, String message) {
    public enum Severity {
        ERROR,
        WARNING,
    }

    public Diagnostic {
        line = Math.max(1, line);
        column = Math.max(1, column);
        if (endLine < line || (endLine == line && endColumn <= column)) {
            endLine = line;
            endColumn = column + 1;
        }
    }

    public static Diagnostic error(int line, int column, int endColumn, String message) {
        return new Diagnostic(line, column, line, endColumn, Severity.ERROR, message);
    }

    public static Diagnostic warning(int line, int column, int endColumn, String message) {
        return new Diagnostic(line, column, line, endColumn, Severity.WARNING, message);
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }
}
