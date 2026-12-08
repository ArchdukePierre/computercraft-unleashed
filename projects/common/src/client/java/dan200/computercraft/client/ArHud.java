// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client;

import com.mojang.math.Axis;
import dan200.computercraft.shared.unleashed.ar.ArControllerBlockEntity;
import dan200.computercraft.shared.unleashed.ar.ArElement;
import dan200.computercraft.shared.unleashed.ar.ArLensItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ArHud {
    private static final Map<UUID, Overlay> overlays = new HashMap<>();

    private ArHud() {
    }

    public static void update(UUID controller, boolean visible, List<ArElement> elements) {
        if (!visible && elements.isEmpty()) {
            overlays.remove(controller);
        } else {
            overlays.put(controller, new Overlay(visible, elements));
        }
    }

    public static void reset() {
        overlays.clear();
    }

    public static void render(GuiGraphics graphics) {
        if (overlays.isEmpty()) return;
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.options.hideGui) return;

        var head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (!(head.getItem() instanceof ArLensItem)) return;
        var link = ArLensItem.getController(head);
        var overlay = link == null ? null : overlays.get(link);
        if (overlay == null || !overlay.visible()) return;

        float scale = Math.min(graphics.guiWidth() / (float) ArControllerBlockEntity.WIDTH, graphics.guiHeight() / (float) ArControllerBlockEntity.HEIGHT);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate((graphics.guiWidth() - ArControllerBlockEntity.WIDTH * scale) / 2, (graphics.guiHeight() - ArControllerBlockEntity.HEIGHT * scale) / 2, 0);
        pose.scale(scale, scale, 1);
        for (var element : overlay.elements()) draw(graphics, element);
        pose.popPose();
    }

    private static void draw(GuiGraphics graphics, ArElement e) {
        var pose = graphics.pose();
        var colour = 0xFF000000 | e.colour();
        switch (e.kind()) {
            case TEXT -> {
                pose.pushPose();
                pose.translate(e.x(), e.y(), 0);
                pose.scale(e.w(), e.w(), 1);
                graphics.drawString(Minecraft.getInstance().font, e.text(), 0, 0, colour, true);
                pose.popPose();
            }
            case RECT -> {
                var alpha = Math.round(e.alpha() * 255) << 24;
                fill(graphics, e.x(), e.y(), e.w(), e.h(), alpha | e.colour());
            }
            case LINE -> {
                var dx = e.w() - e.x();
                var dy = e.h() - e.y();
                var length = (float) Math.sqrt(dx * dx + dy * dy);
                if (length < 0.01f) return;
                pose.pushPose();
                pose.translate(e.x(), e.y(), 0);
                pose.mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
                fill(graphics, 0, -0.5f, length, 1, colour);
                pose.popPose();
            }
            case BAR -> {
                fill(graphics, e.x(), e.y(), e.w(), e.h(), 0xFF000000 | e.background());
                if (e.value() > 0) fill(graphics, e.x(), e.y(), e.w() * e.value(), e.h(), colour);
            }
        }
    }

    private static void fill(GuiGraphics graphics, float x, float y, float w, float h, int colour) {
        if (w <= 0 || h <= 0) return;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(w / 64, h / 64, 1);
        graphics.fill(0, 0, 64, 64, colour);
        pose.popPose();
    }

    private record Overlay(boolean visible, List<ArElement> elements) {
    }
}
