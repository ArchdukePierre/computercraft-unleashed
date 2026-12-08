// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.Languages;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class LuaOut {
    static final class Piece {
        final String code;
        final int file;
        final int line;

        Piece(String code, int file, int line) {
            this.code = code;
            this.file = file;
            this.line = line;
        }
    }

    final List<Piece> pieces = new ArrayList<>();

    void add(String code, @Nullable Token pos) {
        if (pos == null) {
            pieces.add(new Piece(code, -1, 0));
        } else {
            pieces.add(new Piece(code, pos.file, pos.lline));
        }
    }

    void add(String code, int file, int line) {
        Languages.checkCancelled();
        pieces.add(new Piece(code, file, line));
    }

    int mark() {
        return pieces.size();
    }

    void insert(int at, String code, @Nullable Token pos) {
        pieces.add(at, pos == null ? new Piece(code, -1, 0) : new Piece(code, pos.file, pos.lline));
    }

    void addAll(LuaOut other) {
        pieces.addAll(other.pieces);
    }

    boolean isEmpty() {
        return pieces.isEmpty();
    }

    static String assemble(String header, List<Piece> pieces, List<int[]> lineMap) {
        var sb = new StringBuilder(header.length() + pieces.size() * 24);
        sb.append(header);
        var luaLine = 1;
        var lastFile = -2;
        var lastLine = -2;
        var lineStartLen = 0;
        for (var p : pieces) {
            if (p.file == 0 && p.line > luaLine) {
                while (luaLine < p.line) {
                    sb.append('\n');
                    luaLine++;
                }
                lineStartLen = sb.length();
            } else if (sb.length() - lineStartLen > 2000) {
                sb.append('\n');
                luaLine++;
                lineStartLen = sb.length();
            } else {
                sb.append(' ');
            }
            if (p.file >= 0 && (p.file != lastFile || p.line != lastLine)) {
                lineMap.add(new int[]{ luaLine, p.file, p.line });
                lastFile = p.file;
                lastLine = p.line;
            }
            var code = p.code;
            sb.append(code);
            for (var i = 0; i < code.length(); i++) {
                if (code.charAt(i) == '\n') {
                    luaLine++;
                    lineStartLen = sb.length() - (code.length() - i - 1);
                }
            }
        }
        return sb.toString();
    }
}
