// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dan200.computercraft.client.render.text.FixedWidthFontRenderer;
import dan200.computercraft.shared.computer.terminal.TerminalState;
import dan200.computercraft.shared.nextgen.holo.HoloprojectorBlock;
import dan200.computercraft.shared.nextgen.holo.HoloprojectorBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

import static dan200.computercraft.client.render.text.FixedWidthFontRenderer.FONT_HEIGHT;
import static dan200.computercraft.client.render.text.FixedWidthFontRenderer.FONT_WIDTH;

public class HoloprojectorRenderer implements BlockEntityRenderer<HoloprojectorBlockEntity> {
    private static final float PIXEL = 1.0f / 64.0f;

    private static final float LIFT = 0.25f;

    private static final Map<BlockPos, Pending> pending = new LinkedHashMap<>();
    private static final int MAX_PENDING = 64;

    public HoloprojectorRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static void holdUntilLoaded(BlockPos pos, @Nullable TerminalState state, float scale, float opacity) {
        if (!pending.containsKey(pos) && pending.size() >= MAX_PENDING) {
            var oldest = pending.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
        pending.put(pos, new Pending(state, scale, opacity));
    }

    public static void forget(BlockPos pos) {
        pending.remove(pos);
    }

    public static void clearPending() {
        pending.clear();
    }

    @Override
    public void render(HoloprojectorBlockEntity projector, float partialTicks, PoseStack transform, MultiBufferSource buffers, int light, int overlay) {
        var terminal = projector.getClientTerminal();
        if (terminal == null && !pending.isEmpty()) {
            var held = pending.remove(projector.getBlockPos());
            if (held != null) {
                projector.readClient(held.state(), held.scale(), held.opacity());
                terminal = projector.getClientTerminal();
            }
        }
        if (terminal == null) return;

        var pixel = PIXEL * projector.getClientScale();
        var width = terminal.getWidth() * FONT_WIDTH;
        var height = terminal.getHeight() * FONT_HEIGHT;
        var facing = projector.getBlockState().getValue(HoloprojectorBlock.FACING);

        transform.pushPose();
        transform.translate(0.5, 7.0 / 16.0 + LIFT + height * pixel / 2, 0.5);
        transform.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        transform.scale(pixel, -pixel, pixel);
        transform.translate(-width / 2.0f, -height / 2.0f, 0);

        var alpha = projector.getClientOpacity();
        var consumer = new AlphaConsumer(buffers.getBuffer(RenderTypes.TERMINAL), alpha);
        var emitter = FixedWidthFontRenderer.toVertexConsumer(transform, consumer);
        FixedWidthFontRenderer.drawTerminal(emitter, 0, 0, terminal, 0, 0, 0, 0);

        transform.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(HoloprojectorBlockEntity projector) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    private record Pending(@Nullable TerminalState state, float scale, float opacity) {
    }

    private record AlphaConsumer(VertexConsumer delegate, float alpha) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            delegate.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            delegate.color(red, green, blue, Math.round(alpha * this.alpha));
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            delegate.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            delegate.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            delegate.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            delegate.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            delegate.endVertex();
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
            delegate.defaultColor(red, green, blue, Math.round(alpha * this.alpha));
        }

        @Override
        public void unsetDefaultColor() {
            delegate.unsetDefaultColor();
        }
    }
}
