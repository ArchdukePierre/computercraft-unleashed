// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.client.handbook.HandbookScreen
import dan200.computercraft.gametest.api.*
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import org.lwjgl.glfw.GLFW
import java.util.concurrent.atomic.AtomicBoolean

internal object HandbookShots {
    fun check(helper: GameTestHelper) = helper.sequence {
        val screen = HandbookScreen(null)
        thenOnClient { minecraft.setScreen(screen) }
        thenIdle(2)
        thenOnClient {
            if (screen.chapterCount() < 30) throw GameTestAssertException("The handbook has ${screen.chapterCount()} chapters")
        }
        for (n in 1..screen.chapterCount()) {
            thenOnClient { screen.showChapter(n) }
            thenIdle(1)
            thenOnClient { screen.scrollBy(600.0) }
            thenIdle(1)
        }
        for (words in listOf("quantum teleporter", "auto sorter", "vault", "password")) {
            thenOnClient {
                screen.showSearch(words)
                if (screen.resultCount() == 0) throw GameTestAssertException("The handbook finds nothing for '$words'")
            }
            thenIdle(1)
        }
        thenOnClient {
            screen.showSearch("")
            minecraft.setScreen(null)
        }
    }

    fun photograph(helper: GameTestHelper) = helper.sequence {
        val screen = HandbookScreen(null)
        thenOnClient { GLFW.glfwSetWindowSize(minecraft.window.window, 1600, 900) }
        thenIdle(20)
        thenOnClient { minecraft.setScreen(screen) }
        thenIdle(3)
        val pages = listOf(
            1 to 0.0, 3 to 0.0, 3 to 520.0, 4 to 0.0, 4 to 330.0, 5 to 250.0, 7 to 0.0, 7 to 420.0, 12 to 0.0, 12 to 380.0, 12 to 900.0,
            14 to 0.0, 14 to 330.0, 19 to 150.0, 21 to 500.0, 28 to 0.0, 28 to 700.0, 31 to 300.0, 32 to 0.0,
        )
        for ((chapter, down) in pages) {
            thenOnClient {
                screen.showChapter(chapter)
                screen.scrollBy(down)
            }
            thenIdle(3)
            shot("handbook-$chapter-${down.toInt()}")
        }
        thenOnClient { screen.showSearch("teleporter") }
        thenIdle(3)
        shot("handbook-search")
        thenOnClient {
            screen.showSearch("")
            minecraft.setScreen(null)
            GLFW.glfwSetWindowSize(minecraft.window.window, 854, 480)
        }
        thenIdle(10)
    }

    private fun net.minecraft.gametest.framework.GameTestSequence.shot(name: String) {
        val done = AtomicBoolean()
        thenOnClient { screenshot("$name.png") { done.set(true) } }
        thenWaitUntil { if (!done.get()) throw GameTestAssertException("No screenshot yet") }
    }
}
