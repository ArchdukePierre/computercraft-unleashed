// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

final class Token {
    enum Kind {
        IDENT, NUMBER, CHAR, STRING, PUNCT, OTHER, NEWLINE, EOF,
        PLACEMARKER,
    }

    final Kind kind;
    final String text;
    int line;
    int col;
    int file;
    int lline;
    boolean spaceBefore;
    boolean lineStart;
    @Nullable HideSet hide;
    @Nullable String fromMacro;
    boolean noExpand;
    int id = -1;

    Token(Kind kind, String text, int line, int col, int file, int lline) {
        this.kind = kind;
        this.text = text;
        this.line = line;
        this.col = col;
        this.file = file;
        this.lline = lline;
    }

    Token copy() {
        var t = new Token(kind, text, line, col, file, lline);
        t.spaceBefore = spaceBefore;
        t.lineStart = lineStart;
        t.hide = hide;
        t.fromMacro = fromMacro;
        t.noExpand = noExpand;
        t.id = id;
        return t;
    }

    Token withText(Kind newKind, String newText) {
        var t = new Token(newKind, newText, line, col, file, lline);
        t.spaceBefore = spaceBefore;
        t.lineStart = lineStart;
        t.hide = hide;
        t.fromMacro = fromMacro;
        return t;
    }

    boolean is(String s) {
        return (kind == Kind.PUNCT || kind == Kind.IDENT) && text.equals(s);
    }

    boolean isIdent() {
        return kind == Kind.IDENT;
    }

    int endCol() {
        return col + Math.max(1, text.length());
    }

    @Override
    public String toString() {
        return text;
    }

    static final class HideSet {
        final String name;
        final @Nullable HideSet next;

        HideSet(String name, @Nullable HideSet next) {
            this.name = name;
            this.next = next;
        }

        static boolean contains(@Nullable HideSet set, String name) {
            for (var s = set; s != null; s = s.next) {
                if (s.name.equals(name)) return true;
            }
            return false;
        }

        static @Nullable HideSet union(@Nullable HideSet a, @Nullable HideSet b) {
            if (a == null) return b;
            if (b == null) return a;
            var out = b;
            for (var s = a; s != null; s = s.next) {
                if (!contains(out, s.name)) out = new HideSet(s.name, out);
            }
            return out;
        }

        static @Nullable HideSet intersect(@Nullable HideSet a, @Nullable HideSet b) {
            HideSet out = null;
            for (var s = a; s != null; s = s.next) {
                if (contains(b, s.name)) out = new HideSet(s.name, out);
            }
            return out;
        }

        static HideSet add(@Nullable HideSet set, String name) {
            if (set != null && contains(set, name)) return set;
            return new HideSet(name, set);
        }
    }
}
