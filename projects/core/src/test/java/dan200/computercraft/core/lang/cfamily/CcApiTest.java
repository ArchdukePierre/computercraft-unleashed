// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@ResourceLock(CFamilyTesting.LOCK)
public class CcApiTest {
    private static void check(String language, String file, String expected) {
        var r = CFamilyTesting.runWithPrelude(language, file, CFamilyTesting.resource("ccapi/" + file),
            CFamilyTesting.resource("ccapi/ccapi_fakes.lua"));
        assertNull(r.error(), "error");
        assertEquals(CFamilyTesting.resource("ccapi/" + expected), r.output());
    }

    @Test
    public void cApi() {
        check("c", "ccapi.c", "ccapi_c.out");
    }

    @Test
    public void cppApi() {
        check("cpp", "ccapi.cpp", "ccapi_cpp.out");
    }
}
