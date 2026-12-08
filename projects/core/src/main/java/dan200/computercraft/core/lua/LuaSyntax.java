// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lua;

import org.jspecify.annotations.Nullable;
import org.squiddev.cobalt.Constants;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.compiler.CompileException;
import org.squiddev.cobalt.compiler.LoadState;

import java.io.ByteArrayInputStream;
import java.util.regex.Pattern;

public final class LuaSyntax {
    private static final Pattern MESSAGE = Pattern.compile("^[^:]*:(\\d+): (.*)$", Pattern.DOTALL);

    public record Problem(int line, String message) {
    }

    private LuaSyntax() {
    }

    public static @Nullable Problem check(byte[] source) {
        try {
            LoadState.load(new LuaState(), new ByteArrayInputStream(source), "@code", Constants.NIL);
            return null;
        } catch (CompileException | LuaError e) {
            return parse(String.valueOf(e.getMessage()));
        } catch (RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    static Problem parse(String message) {
        var matcher = MESSAGE.matcher(message.strip());
        var lineText = matcher.matches() ? matcher.group(1) : null;
        var text = matcher.matches() ? matcher.group(2) : null;
        if (lineText == null || text == null) return new Problem(1, message.strip());
        int line;
        try {
            line = Integer.parseInt(lineText);
        } catch (NumberFormatException e) {
            line = 1;
        }
        return new Problem(Math.max(1, line), text.strip());
    }
}
