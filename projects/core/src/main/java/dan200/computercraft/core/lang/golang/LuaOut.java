// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.Languages;

import java.util.ArrayList;
import java.util.List;

final class LuaOut {
    private final StringBuilder[] lines;
    private final int lineCount;
    private int cursor = 1;
    private final StringBuilder extra = new StringBuilder();
    private int extraLine;
    final List<String> extraFiles = new ArrayList<>();
    final List<Integer> extraLines = new ArrayList<>();
    private boolean inExtra;
    private String extraFile = "";
    private int extraGoLine;

    LuaOut(int lineCount) {
        this.lineCount = Math.max(1, lineCount);
        lines = new StringBuilder[this.lineCount + 1];
        for (var i = 1; i <= this.lineCount; i++) lines[i] = new StringBuilder();
    }

    int lineCount() {
        return lineCount;
    }

    void main() {
        inExtra = false;
    }

    void extra(String file) {
        inExtra = true;
        extraFile = file;
        extraGoLine = -1;
        newExtraLine(0);
    }

    private void newExtraLine(int goLine) {
        extra.append('\n');
        extraLine++;
        extraFiles.add(extraFile);
        extraLines.add(goLine);
        extraGoLine = goLine;
    }

    boolean inExtra() {
        return inExtra;
    }

    void at(int goLine) {
        if (inExtra) {
            if (goLine > extraGoLine && goLine > 0) newExtraLine(goLine);
            return;
        }
        if (goLine > cursor && goLine <= lineCount) cursor = goLine;
    }

    void w(String s) {
        Languages.checkCancelled();
        var start = 0;
        var n = s.length();
        while (start < n) {
            var m = s.indexOf(Gen.LINE, start);
            if (m < 0) {
                append(s, start, n);
                return;
            }
            append(s, start, m);
            var end = s.indexOf(Gen.LINE, m + 1);
            if (end < 0) return;
            at(Integer.parseInt(s, m + 1, end, 10));
            start = end + 1;
        }
    }

    private void append(String s, int from, int to) {
        if (from >= to) return;
        if (inExtra) {
            extra.append(s, from, to);
        } else {
            lines[cursor].append(s, from, to);
        }
    }

    void prologue(String s) {
        lines[1].insert(0, s);
    }

    int extraLineCount() {
        return extraLine;
    }

    String build() {
        var out = new StringBuilder();
        for (var i = 1; i <= lineCount; i++) {
            if (i > 1) out.append('\n');
            out.append(lines[i]);
        }
        out.append(extra);
        return out.toString();
    }
}
