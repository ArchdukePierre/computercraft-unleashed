// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

final class PySyntaxError extends RuntimeException {
    private static final long serialVersionUID = 1L;

    final String type;
    final int line;
    final int col;
    final int endLine;
    final int endCol;

    PySyntaxError(String type, String message, int line, int col, int endLine, int endCol) {
        super(message, null, false, false);
        this.type = type;
        this.line = line;
        this.col = col;
        this.endLine = endLine;
        this.endCol = endCol;
    }

    PySyntaxError(String message, int line, int col, int endLine, int endCol) {
        this("SyntaxError", message, line, col, endLine, endCol);
    }

    PySyntaxError(String message, int line, int col) {
        this("SyntaxError", message, line, col, line, col + 1);
    }

    static PySyntaxError at(String message, Token token) {
        return new PySyntaxError("SyntaxError", message, token.line, token.col, token.endLine, token.endCol);
    }

    static PySyntaxError at(String message, Node node) {
        return new PySyntaxError("SyntaxError", message, node.line, node.col, node.endLine, node.endCol);
    }
}
