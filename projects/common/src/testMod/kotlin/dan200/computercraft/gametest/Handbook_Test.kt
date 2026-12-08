// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.gametest.api.ClientGameTest
import dan200.computercraft.gametest.api.Structures
import dan200.computercraft.gametest.api.Timeouts
import net.minecraft.gametest.framework.GameTestHelper

class Handbook_Test {
    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 120)
    fun Handbook_opens(helper: GameTestHelper) = HandbookShots.check(helper)

    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 300, tag = "handbook")
    fun Handbook_pages_render(helper: GameTestHelper) = HandbookShots.photograph(helper)
}
