// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.quantum.EntangledCrystalItem;
import dan200.computercraft.shared.unleashed.quantum.QuantumItemTeleporterBlock;
import dan200.computercraft.shared.unleashed.quantum.QuantumItemTeleporterBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public final class QuantumItemTeleporterRenderer implements BlockEntityRenderer<QuantumItemTeleporterBlockEntity> {
    private static @Nullable ItemStack crystal;

    public QuantumItemTeleporterRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static ItemStack crystal() {
        var stack = crystal;
        if (stack == null) {
            stack = crystal = new ItemStack(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get());
            EntangledCrystalItem.setPair(stack, new UUID(0, 0));
        }
        return stack;
    }

    @Override
    public void render(QuantumItemTeleporterBlockEntity gate, float partialTicks, PoseStack transform, MultiBufferSource buffers, int light, int overlay) {
        var level = gate.getLevel();
        if (level == null) return;
        var state = gate.getBlockState();
        var linked = state.hasProperty(QuantumItemTeleporterBlock.LINKED) && state.getValue(QuantumItemTeleporterBlock.LINKED);
        var flash = gate.flashProgress(partialTicks);
        if (!linked && flash < 0) return;

        var time = (level.getGameTime() % 24000L) + partialTicks;
        if (linked) {
            transform.pushPose();
            transform.translate(0.5, 1.25 + 0.06 * Mth.sin(time * 0.1f), 0.5);
            transform.mulPose(Axis.YP.rotationDegrees(time * 3));
            transform.scale(0.75f, 0.75f, 0.75f);
            Minecraft.getInstance().getItemRenderer().renderStatic(
                crystal(), ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, transform, buffers, level, 0
            );
            transform.popPose();
        }

        var buffer = buffers.getBuffer(RenderType.lightning());
        var matrix = transform.last().pose();
        if (linked) GlowShapes.band(buffer, matrix, 1.02f, 0.03f, 0.3f, time * 0.05f, 0x40, 0xE0, 0xD0, 120);
        if (flash >= 0) {
            var fade = 1 - flash;
            if (gate.isFlashReceive()) {
                GlowShapes.ring(buffer, matrix, 1.02f, 0.2f + 1.2f * flash, 0.12f * fade + 0.02f, 0x9A, 0x70, 0xFF, (int) (220 * fade));
            } else {
                GlowShapes.column(buffer, matrix, 1.0f, 1.0f + 2.5f + flash, 0.16f * fade + 0.03f, 0xC0, 0xF0, 0xFF, (int) (220 * fade));
            }
        }
    }

    @Override
    public boolean shouldRenderOffScreen(QuantumItemTeleporterBlockEntity gate) {
        return true;
    }
}
