// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

final class Token {
    enum Kind {
        NAME, NUMBER, STRING, OP, NEWLINE, INDENT, DEDENT, END,
    }

    final Kind kind;
    final String text;
    final int line;
    final int col;
    final int endLine;
    final int endCol;
    final int offset;

    Token(Kind kind, String text, int line, int col, int endLine, int endCol, int offset) {
        this.kind = kind;
        this.text = text;
        this.line = line;
        this.col = col;
        this.endLine = endLine;
        this.endCol = endCol;
        this.offset = offset;
    }

    boolean is(String op) {
        return (kind == Kind.OP || kind == Kind.NAME) && text.equals(op);
    }

    boolean isOp(String op) {
        return kind == Kind.OP && text.equals(op);
    }

    @Override
    public String toString() {
        return kind + "(" + text + ")@" + line + ":" + col;
    }
}
