// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lua;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class LuaSyntaxTest {
    private static LuaSyntax.Problem check(String code) {
        var problem = LuaSyntax.check(code.getBytes(StandardCharsets.ISO_8859_1));
        assertNotNull(problem, "Expected a syntax error");
        return problem;
    }

    @Test
    void validCodeHasNoProblem() {
        assertNull(LuaSyntax.check("local x = 1\nfor i = 1, 10 do print(i) end\nreturn x\n".getBytes(StandardCharsets.ISO_8859_1)));
    }

    @Test
    void reportsTheLineOfAnError() {
        var problem = check("local x = 1\nlocal y = = 2\n");
        assertEquals(2, problem.line());
        assertFalse(problem.message().isBlank());
        assertFalse(problem.message().contains("code:"), problem.message());
    }

    @Test
    void reportsAMissingEnd() {
        var problem = check("if x then\n  print(x)\n");
        assertTrue(problem.message().contains("end"), problem.message());
    }

    @Test
    void parsesMessagesWithoutALine() {
        assertEquals(new LuaSyntax.Problem(1, "odd"), LuaSyntax.parse("odd"));
        assertEquals(new LuaSyntax.Problem(7, "bad thing"), LuaSyntax.parse("code:7: bad thing"));
    }
}
