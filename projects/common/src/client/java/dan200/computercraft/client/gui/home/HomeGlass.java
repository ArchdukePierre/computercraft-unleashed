// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.home;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

final class HomeGlass {
    static final int[] TILE = { 5, 3, 2, 1, 1 };
    static final int[] PANEL = { 6, 4, 3, 2, 1, 1 };
    static final int[] PILL = { 3, 1, 1 };
    static final int[] SMALL = { 2, 1 };
    static final int[] SQUARE = {};

    record Style(int tint, float rim, boolean shadow, boolean glint) {
        Style withTint(int tint) {
            return new Style(tint, rim, shadow, glint);
        }

        Style withRim(float rim) {
            return new Style(tint, rim, shadow, glint);
        }
    }

    private final IntArrayList blurQuads = new IntArrayList();
    private final IntArrayList colourQuads = new IntArrayList();

    void panel(int x, int y, int w, int h, int[] insets, Style style) {
        if (w <= 0 || h <= 0) return;

        if (style.shadow()) {
            var bottom = inset(h - 1, h, insets);
            rect(x + bottom + 1, y + h, x + w - bottom - 1, y + h + 1, 0x2E000000);
        }

        var row = 0;
        while (row < h) {
            var inset = inset(row, h, insets);
            var end = row + 1;
            while (end < h && inset(end, h, insets) == inset) end++;
            blurQuads.add(x + inset);
            blurQuads.add(y + row);
            blurQuads.add(x + w - inset);
            blurQuads.add(y + end);
            rect(x + inset, y + row, x + w - inset, y + end, style.tint());
            row = end;
        }

        var rim = style.rim();
        rim(x, y, w, h, insets, alpha(0.62f * rim), alpha(0.3f * rim), alpha(0.42f * rim), alpha(0.14f * rim));

        if (h > 4) {
            var inset = inset(1, h, insets);
            rect(x + inset + 1, y + 1, x + w - inset - 1, y + 2, alpha(0.14f * rim));
        }

        if (style.glint() && w >= 40 && h >= 20) {
            for (var k = 0; k < 4; k++) rect(x + 5 + k, y + 7 - k, x + 6 + k, y + 8 - k, 0x73FFFFFF);
            for (var k = 0; k < 2; k++) rect(x + 5 + k, y + 10 - k, x + 6 + k, y + 11 - k, 0x59FFFFFF);
        }
    }

    void outline(int x, int y, int w, int h, int[] insets, int colour) {
        rim(x, y, w, h, insets, colour, colour, colour, colour);
    }

    private void rim(int x, int y, int w, int h, int[] insets, int top, int bottom, int sideTop, int sideBottom) {
        var n = Math.min(insets.length, h / 2);
        var topRows = Math.max(n, 1);
        var bottomStart = h - Math.max(n, 1);

        var r = 0;
        while (r < h) {
            var inset = inset(r, h, insets);
            var left = x + inset;
            var right = x + w - inset;
            if (r < topRows) {
                var above = r == 0 ? -1 : inset(r - 1, h, insets);
                if (r == 0) {
                    rect(left, y, right, y + 1, top);
                } else if (above > inset) {
                    rect(left, y + r, x + above, y + r + 1, top);
                    rect(x + w - above, y + r, right, y + r + 1, top);
                } else {
                    side(left, right, y + r, sideTop);
                }
            } else if (r >= bottomStart) {
                var below = r == h - 1 ? -1 : inset(r + 1, h, insets);
                if (r == h - 1) {
                    rect(left, y + r, right, y + r + 1, bottom);
                } else if (below > inset) {
                    rect(left, y + r, x + below, y + r + 1, bottom);
                    rect(x + w - below, y + r, right, y + r + 1, bottom);
                } else {
                    side(left, right, y + r, sideBottom);
                }
            } else {
                gradient(left, y + r, left + 1, y + bottomStart, sideTop, sideBottom);
                gradient(right - 1, y + r, right, y + bottomStart, sideTop, sideBottom);
                r = bottomStart;
                continue;
            }
            r++;
        }
    }

    void shape(int x, int y, int w, int h, int[] insets, int colour) {
        var row = 0;
        while (row < h) {
            var inset = inset(row, h, insets);
            var end = row + 1;
            while (end < h && inset(end, h, insets) == inset) end++;
            rect(x + inset, y + row, x + w - inset, y + end, colour);
            row = end;
        }
    }

    void rect(int x0, int y0, int x1, int y1, int colour) {
        gradient(x0, y0, x1, y1, colour, colour);
    }

    private void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
        if (x1 <= x0 || y1 <= y0 || ((top | bottom) >>> 24) == 0) return;
        colourQuads.add(x0);
        colourQuads.add(y0);
        colourQuads.add(x1);
        colourQuads.add(y1);
        colourQuads.add(top);
        colourQuads.add(bottom);
    }

    private void side(int left, int right, int y, int colour) {
        rect(left, y, left + 1, y + 1, colour);
        rect(right - 1, y, right, y + 1, colour);
    }

    private static int inset(int row, int height, int[] insets) {
        if (row < insets.length && row < height - row) return insets[row];
        var fromBottom = height - 1 - row;
        if (fromBottom < insets.length && fromBottom < row) return insets[fromBottom];
        if (row < insets.length) return insets[row];
        return 0;
    }

    private static int alpha(float a) {
        return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | 0xFFFFFF;
    }

    void flush(GuiGraphics graphics, ResourceLocation blur, int originX, int originY, int texW, int texH) {
        var matrix = graphics.pose().last().pose();
        var builder = Tesselator.getInstance().getBuilder();

        if (!blurQuads.isEmpty()) {
            RenderSystem.setShaderTexture(0, blur);
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            for (var i = 0; i < blurQuads.size(); i += 4) {
                float x0 = blurQuads.getInt(i), y0 = blurQuads.getInt(i + 1), x1 = blurQuads.getInt(i + 2), y1 = blurQuads.getInt(i + 3);
                float u0 = (x0 - originX) / texW, v0 = (y0 - originY) / texH, u1 = (x1 - originX) / texW, v1 = (y1 - originY) / texH;
                builder.vertex(matrix, x0, y0, 0).uv(u0, v0).endVertex();
                builder.vertex(matrix, x0, y1, 0).uv(u0, v1).endVertex();
                builder.vertex(matrix, x1, y1, 0).uv(u1, v1).endVertex();
                builder.vertex(matrix, x1, y0, 0).uv(u1, v0).endVertex();
            }
            BufferUploader.drawWithShader(builder.end());
        }

        if (!colourQuads.isEmpty()) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (var i = 0; i < colourQuads.size(); i += 6) {
                float x0 = colourQuads.getInt(i), y0 = colourQuads.getInt(i + 1), x1 = colourQuads.getInt(i + 2), y1 = colourQuads.getInt(i + 3);
                var top = colourQuads.getInt(i + 4);
                var bottom = colourQuads.getInt(i + 5);
                vertex(builder, matrix, x0, y0, top);
                vertex(builder, matrix, x0, y1, bottom);
                vertex(builder, matrix, x1, y1, bottom);
                vertex(builder, matrix, x1, y0, top);
            }
            BufferUploader.drawWithShader(builder.end());
            RenderSystem.disableBlend();
        }

        blurQuads.clear();
        colourQuads.clear();
    }

    private static void vertex(BufferBuilder builder, Matrix4f matrix, float x, float y, int colour) {
        builder.vertex(matrix, x, y, 0)
            .color((colour >> 16) & 0xFF, (colour >> 8) & 0xFF, colour & 0xFF, (colour >>> 24) & 0xFF)
            .endVertex();
    }
}
