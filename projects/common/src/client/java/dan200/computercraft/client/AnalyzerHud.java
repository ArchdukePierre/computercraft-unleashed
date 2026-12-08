// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client;

import dan200.computercraft.shared.nextgen.analyzer.LogicAnalyzerItem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public final class AnalyzerHud {
    private static final int MAX_LINES = 12;
    private static final long FADE_MILLIS = 20_000;
    private static final Component TITLE = Component.translatable("item.computercraft.logic_analyzer.hud");

    private static final Deque<Line> lines = new ArrayDeque<>();
    private static int dropped;
    private static boolean active;

    private AnalyzerHud() {
    }

    public static void add(List<String> newLines, int newlyDropped, boolean stopped) {
        if (stopped) {
            active = false;
            lines.clear();
            dropped = 0;
            return;
        }

        active = true;
        var now = Util.getMillis();
        for (var line : newLines) {
            lines.addFirst(new Line(line, now));
            while (lines.size() > MAX_LINES) lines.removeLast();
        }
        dropped += newlyDropped;
    }

    public static void reset() {
        active = false;
        lines.clear();
        dropped = 0;
    }

    public static void render(GuiGraphics graphics) {
        if (!active) return;

        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.options.hideGui) return;
        if (!(player.getItemInHand(InteractionHand.MAIN_HAND).getItem() instanceof LogicAnalyzerItem)
            && !(player.getItemInHand(InteractionHand.OFF_HAND).getItem() instanceof LogicAnalyzerItem)) {
            return;
        }

        var font = minecraft.font;
        var now = Util.getMillis();
        var x = 4;
        var y = 4;
        var width = 200;
        for (var line : lines) width = Math.max(width, font.width(line.text()) + 8);
        width = Math.min(width, graphics.guiWidth() / 2);

        var height = 12 + Math.max(1, lines.size()) * 10 + (dropped > 0 ? 10 : 0);
        graphics.fill(x - 2, y - 2, x + width, y + height, 0xA0000000);
        graphics.drawString(font, TITLE, x, y, 0x55FFFF);
        y += 12;

        if (lines.isEmpty()) {
            graphics.drawString(font, Component.translatable("item.computercraft.logic_analyzer.hud.waiting"), x, y, 0xA0A0A0);
            return;
        }

        for (var line : lines) {
            var age = now - line.time();
            var colour = age > FADE_MILLIS ? 0x808080 : 0xFFFFFF;
            graphics.drawString(font, font.plainSubstrByWidth(line.text(), width - 6), x, y, colour);
            y += 10;
        }

        if (dropped > 0) {
            graphics.drawString(font, Component.translatable("item.computercraft.logic_analyzer.hud.dropped", dropped), x, y, 0xFF8080);
        }
    }

    private record Line(String text, long time) {
    }
}
