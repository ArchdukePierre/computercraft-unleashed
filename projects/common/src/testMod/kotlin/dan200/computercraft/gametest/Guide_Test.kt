// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.gametest.api.ClientGameTest
import dan200.computercraft.gametest.api.Structures
import dan200.computercraft.gametest.api.Timeouts
import net.minecraft.gametest.framework.GameTestHelper

class Guide_Test {
    @ClientGameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.SECOND * 900, tag = "guide")
    fun Guide_scenes_render(helper: GameTestHelper) = GuideShots.photograph(helper)

    @ClientGameTest(template = Structures.DEFAULT)
    fun Every_block_has_a_guide(helper: GameTestHelper) = GuideShots.checkCoverage(helper)
}
