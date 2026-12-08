// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cpp;

import dan200.computercraft.core.lang.cfamily.CFamilyTesting;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.util.stream.Stream;

@ResourceLock(CFamilyTesting.LOCK)
public class CppErrorsTest {
    @TestFactory
    public Stream<DynamicTest> errors() {
        return CFamilyTesting.errors("cpp", "cpp/errors", ".cpp");
    }
}
