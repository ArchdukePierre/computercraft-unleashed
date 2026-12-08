// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.Diagnostic;

import java.util.Arrays;

final class LineMap {
    private final int[] starts;
    private final int count;
    private final int length;

    LineMap(String src) {
        var s = new int[16];
        var n = 0;
        s[n++] = 0;
        for (var i = 0; i < src.length(); i++) {
            if (src.charAt(i) == '\n') {
                if (n == s.length) s = Arrays.copyOf(s, n * 2);
                s[n++] = i + 1;
            }
        }
        starts = s;
        count = n;
        length = src.length();
    }

    int lineCount() {
        return count;
    }

    int line(int offset) {
        offset = Math.max(0, Math.min(offset, length));
        var lo = 0;
        var hi = count - 1;
        while (lo < hi) {
            var mid = (lo + hi + 1) >>> 1;
            if (starts[mid] <= offset) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo + 1;
    }

    int column(int offset) {
        offset = Math.max(0, Math.min(offset, length));
        return offset - starts[line(offset) - 1] + 1;
    }

    int lineStart(int line) {
        return starts[Math.max(0, Math.min(line, count) - 1)];
    }

    Diagnostic diagnostic(int start, int end, String message) {
        var line = line(start);
        var endLine = line(Math.max(start, end));
        var endColumn = column(Math.max(start, end));
        if (endLine != line) {
            endLine = line;
            var next = line < count ? starts[line] - 1 : length;
            endColumn = Math.max(column(start) + 1, next - starts[line - 1] + 1);
        }
        return new Diagnostic(line, column(start), endLine, endColumn, Diagnostic.Severity.ERROR, message);
    }
}
