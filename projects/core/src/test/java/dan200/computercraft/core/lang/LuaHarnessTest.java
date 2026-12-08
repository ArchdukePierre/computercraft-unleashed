// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class LuaHarnessTest {
    @Test
    public void printsAndReads() {
        var result = LuaHarness.run("print('hi', 1) write('a') write(read()) print() print(read())", "=test", "typed");
        assertNull(result.error());
        assertEquals("hi\t1\natyped\nnil\n", result.output());
    }

    @Test
    public void requiresRomModules() {
        var result = LuaHarness.run("local expect = require('cc.expect') print(type(expect.expect))", "=test");
        assertEquals("function\n", result.all());
    }

    @Test
    public void reportsErrorsWithLines() {
        var result = LuaHarness.run("\n\nerror('boom')", "@/test.lua");
        var error = String.valueOf(result.error());
        assertTrue(error.contains("test.lua:3: boom"), error);
    }

    @Test
    public void stopsRunawayPrograms() {
        var result = LuaHarness.run("while true do end", "=test");
        assertNotNull(result.error());
    }

    @Test
    public void knowsLanguagesByExtension() {
        assertEquals("ruby", nonNull(Languages.forFile("/programs/hello.rb")).id());
        assertEquals("rust", nonNull(Languages.forFile("main.RS")).id());
        assertNull(Languages.forFile("startup"));
        assertNull(Languages.forFile(".rb"));
    }

    private static LanguageCompiler nonNull(@Nullable LanguageCompiler compiler) {
        if (compiler == null) throw new AssertionError("No language");
        return compiler;
    }
}
