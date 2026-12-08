// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dan200.computercraft.shared.unleashed.quantum.QuantumTeleporterBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumTeleporterBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

public final class QuantumTeleporterRenderer implements BlockEntityRenderer<QuantumTeleporterBlockEntity> {
    public QuantumTeleporterRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(QuantumTeleporterBlockEntity pad, float partialTicks, PoseStack transform, MultiBufferSource buffers, int light, int overlay) {
        var level = pad.getLevel();
        if (level == null) return;
        var state = pad.getBlockState();
        var linked = state.hasProperty(QuantumTeleporterBlock.LINKED) && state.getValue(QuantumTeleporterBlock.LINKED);
        var charge = pad.chargeProgress(partialTicks);
        var flash = pad.flashProgress(partialTicks);
        if (!linked && charge < 0 && flash < 0) return;

        var time = (level.getGameTime() % 24000L) + partialTicks;
        var buffer = buffers.getBuffer(RenderType.lightning());
        var matrix = transform.last().pose();

        if (charge < 0) {
            GlowShapes.band(buffer, matrix, 1.03f, 0.035f, 0.42f, time * 0.03f, 0x30, 0xE0, 0xD0, 110);
            GlowShapes.band(buffer, matrix, 1.2f + 0.04f * Mth.sin(time * 0.08f), 0.025f, 0.34f, -time * 0.045f, 0x9A, 0x70, 0xFF, 80);
            GlowShapes.column(buffer, matrix, 1.0f, 1.6f, 0.22f, 0x40, 0xE0, 0xD0, 28);
        } else {
            var spin = 0.03f + 0.35f * charge * charge;
            for (var i = 0; i < 4; i++) {
                var height = 1.02f + (i / 3f) * 1.9f * charge + 0.05f * Mth.sin(time * 0.3f + i);
                var radius = 0.55f - 0.08f * charge;
                var direction = i % 2 == 0 ? 1 : -1;
                GlowShapes.band(buffer, matrix, height, 0.04f + 0.02f * charge, radius, direction * time * spin + i,
                    lerp(charge, 0x30, 0xFF), lerp(charge, 0xE0, 0xF4), lerp(charge, 0xD0, 0xFF), (int) (120 + 135 * charge));
            }
            GlowShapes.column(buffer, matrix, 1.0f, 1.0f + 2.2f * charge, 0.12f + 0.3f * charge, 0xB0, 0x90, 0xFF, (int) (40 + 150 * charge));
        }

        if (flash >= 0) {
            var fade = 1 - flash;
            GlowShapes.ring(buffer, matrix, 1.03f, 0.3f + 2.6f * flash, 0.18f * fade + 0.02f, 0xC0, 0xF0, 0xFF, (int) (220 * fade));
            GlowShapes.column(buffer, matrix, 1.0f, 4.5f + 2f * flash, 0.45f * fade + 0.05f, 0xFF, 0xFF, 0xFF, (int) (230 * fade));
            GlowShapes.column(buffer, matrix, 1.0f, 3.5f, 0.75f * fade, pad.isFlashArrival() ? 0x9A : 0x40, 0xC0, 0xFF, (int) (120 * fade));
        }
    }

    private static int lerp(float t, int from, int to) {
        return (int) (from + (to - from) * t);
    }

    @Override
    public boolean shouldRenderOffScreen(QuantumTeleporterBlockEntity pad) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
