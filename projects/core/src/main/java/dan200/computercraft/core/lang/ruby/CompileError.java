// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import java.io.Serial;

final class CompileError extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    final int start;
    final int end;
    final int line;

    CompileError(int start, int end, String message) {
        super(message, null, false, false);
        this.start = start;
        this.end = end;
        this.line = 0;
    }

    private CompileError(int line, String message) {
        super(message, null, false, false);
        this.start = -1;
        this.end = -1;
        this.line = line;
    }

    static CompileError atLine(int line, String message) {
        return new CompileError(line, message);
    }
}
