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
public class CppProgramsTest {
    @TestFactory
    public Stream<DynamicTest> programs() {
        return CFamilyTesting.programs("cpp", "cpp/programs", ".cpp");
    }
}
