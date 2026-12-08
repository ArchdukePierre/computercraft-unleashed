// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.client.guide.GuideIndexScreen
import dan200.computercraft.client.guide.GuideScreen
import dan200.computercraft.client.guide.Guides
import dan200.computercraft.gametest.api.*
import dan200.computercraft.shared.ModRegistry
import dan200.computercraft.shared.unleashed.UnleashedRegistry
import dan200.computercraft.shared.unleashed.material.MaterialRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.MouseHandler
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.BlockItem
import org.lwjgl.glfw.GLFW
import java.util.concurrent.atomic.AtomicBoolean

internal object GuideShots {
    fun photograph(helper: GameTestHelper) = helper.sequence {
        val only = System.getProperty("cctest.guide")?.split(',')?.toSet()
        thenOnClient { GLFW.glfwSetWindowSize(minecraft.window.window, 1600, 900) }
        thenIdle(20)
        for (scene in Guides.all()) {
            if (only != null && scene.id() !in only) continue
            val screen = GuideScreen(listOf(scene), 0, null)
            val starts = screen.stepStarts()
            for ((i, start) in starts.withIndex()) {
                val end = if (i + 1 < starts.size) starts[i + 1] - 2 else scene.length() - 2
                val name = "guide-" + scene.id().replace('/', '-') + "-" + (i + 1)
                thenOnClient {
                    minecraft.setScreen(screen)
                    screen.seek(maxOf(start.toFloat(), end.toFloat()), true)
                    parkMouse()
                }
                thenIdle(3)
                val done = AtomicBoolean()
                thenOnClient { screenshot("$name.png") { done.set(true) } }
                thenWaitUntil { if (!done.get()) throw net.minecraft.gametest.framework.GameTestAssertException("No screenshot yet") }
            }
        }
        thenOnClient {
            minecraft.setScreen(GuideIndexScreen(null))
            parkMouse()
        }
        thenIdle(3)
        val indexDone = AtomicBoolean()
        thenOnClient { screenshot("guide-index.png") { indexDone.set(true) } }
        thenWaitUntil { if (!indexDone.get()) throw net.minecraft.gametest.framework.GameTestAssertException("No screenshot yet") }
        thenOnClient {
            minecraft.setScreen(null)
            GLFW.glfwSetWindowSize(minecraft.window.window, 854, 480)
        }
        thenIdle(10)
    }

    private fun parkMouse() {
        val window = Minecraft.getInstance().window.window
        GLFW.glfwSetCursorPos(window, 2.0, 2.0)
        MouseHandler::class.java.getDeclaredMethod("onMove", Long::class.javaPrimitiveType, Double::class.javaPrimitiveType, Double::class.javaPrimitiveType)
            .also { it.isAccessible = true }
            .invoke(Minecraft.getInstance().mouseHandler, window, 2.0, 2.0)
    }

    fun checkCoverage(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val extra = setOf(
                ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(),
                ModRegistry.Items.DISK.get(), ModRegistry.Items.CODE_TABLET.get(), ModRegistry.Items.LOGIC_ANALYZER.get(),
                UnleashedRegistry.Items.AR_LENS.get(), UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get(), UnleashedRegistry.Items.VAULT_LINK.get(),
                UnleashedRegistry.Items.EXOTIC_MATTER.get(), UnleashedRegistry.Items.DEUTERIUM_CELL.get(),
                MaterialRegistry.Items.DT_FUEL_CELL.get(), MaterialRegistry.Items.FUEL_ROD.get(),
                MaterialRegistry.Items.DEPLETED_FUEL_ROD.get(), MaterialRegistry.Items.ENRICHED_URANIUM.get(),
                MaterialRegistry.Items.RAW_TIN.get(), MaterialRegistry.Items.RAW_LEAD.get(), MaterialRegistry.Items.RAW_TUNGSTEN.get(),
                MaterialRegistry.Items.RAW_LITHIUM.get(), MaterialRegistry.Items.RAW_URANIUM.get(),
                MaterialRegistry.Items.BASIC_CASING.get(), MaterialRegistry.Items.ADVANCED_CASING.get(),
                MaterialRegistry.Items.REINFORCED_CASING.get(),
            )
            val required = BuiltInRegistries.ITEM.entrySet()
                .filter { it.key.location().namespace == "computercraft" }
                .map { it.value }
                .filter { it is BlockItem || it in extra }
            val missing = required.filter { !Guides.has(it) }.map { BuiltInRegistries.ITEM.getKey(it).path }.sorted()
            if (missing.isNotEmpty()) helper.fail("No guide for ${missing.size}: ${missing.joinToString()}")
        }
    }
}
