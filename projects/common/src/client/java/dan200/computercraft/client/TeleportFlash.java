// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client;

import dan200.computercraft.shared.unleashed.quantum.QuantumTeleporterBlockEntity;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public final class TeleportFlash {
    private static final long LENGTH_MS = 800;
    private static long startedAt = -1;

    private TeleportFlash() {
    }

    public static void onArrival(QuantumTeleporterBlockEntity pad) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.level() != pad.getLevel()) return;
        var pos = pad.getBlockPos();
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) > 2.5 * 2.5) return;
        startedAt = Util.getMillis();
    }

    public static void render(GuiGraphics graphics) {
        if (startedAt < 0) return;
        var t = (Util.getMillis() - startedAt) / (float) LENGTH_MS;
        if (t >= 1) {
            startedAt = -1;
            return;
        }
        var fade = (1 - t) * (1 - t);
        var width = graphics.guiWidth();
        var height = graphics.guiHeight();
        var red = (int) (0xE8 - 0x50 * t);
        graphics.fill(0, 0, width, height, ((int) (fade * 235) << 24) | (red << 16) | 0xF6FF);
        var rim = Math.max(4, height / 12);
        var rimColour = ((int) (fade * 120) << 24) | 0x9AF0FF;
        graphics.fill(0, 0, width, rim, rimColour);
        graphics.fill(0, height - rim, width, height, rimColour);
        graphics.fill(0, rim, rim, height - rim, rimColour);
        graphics.fill(width - rim, rim, width, height - rim, rimColour);
    }

    public static void reset() {
        startedAt = -1;
    }
}
