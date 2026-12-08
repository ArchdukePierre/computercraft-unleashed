// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import org.jspecify.annotations.Nullable;

import java.util.List;

public final class Token {
    public static final int EOF = 0;
    public static final int IDENT = 1;
    public static final int INT = 2;
    public static final int LONG = 3;
    public static final int FLOAT = 4;
    public static final int DOUBLE = 5;
    public static final int CHAR = 6;
    public static final int STRING = 7;
    public static final int OP = 8;
    public static final int INTERP = 9;
    public static final int DECIMAL = 10;
    public static final int UINT = 11;
    public static final int ULONG = 12;

    public final int kind;
    public final String text;
    public final @Nullable Object value;
    public final int pos;
    public final int end;
    public final int line;
    public final int col;
    public final boolean keyword;
    public final boolean spaceBefore;
    public final @Nullable List<InterpPart> parts;

    public Token(int kind, String text, @Nullable Object value, int pos, int end, int line, int col, boolean keyword, boolean spaceBefore, @Nullable List<InterpPart> parts) {
        this.kind = kind;
        this.text = text;
        this.value = value;
        this.pos = pos;
        this.end = end;
        this.line = line;
        this.col = col;
        this.keyword = keyword;
        this.spaceBefore = spaceBefore;
        this.parts = parts;
    }

    public boolean is(String s) {
        return (kind == OP || kind == IDENT) && text.equals(s);
    }

    public boolean isOp(String s) {
        return kind == OP && text.equals(s);
    }

    public boolean isIdent() {
        return kind == IDENT && !keyword;
    }

    public boolean isKeyword(String s) {
        return kind == IDENT && keyword && text.equals(s);
    }

    @Override
    public String toString() {
        return text;
    }

    public record InterpPart(String text, boolean hole, int pos, @Nullable String alignment, @Nullable String format) {
    }
}
