// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dan200.computercraft.client.render.text.FixedWidthFontRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;

import java.util.Arrays;

public final class QuillCanvas {
    static final int CHAR_W = FixedWidthFontRenderer.FONT_WIDTH;
    static final int CHAR_H = FixedWidthFontRenderer.FONT_HEIGHT;
    private static final float ATLAS = 256.0f;

    private float[] glyphs = new float[7 * 1024];
    private int count;

    public void glyph(float x, float y, int c, int colour) {
        if (c == ' ' || c == 0) return;
        if (c > 255 || c < 0) c = '?';
        if ((count + 1) * 7 > glyphs.length) glyphs = Arrays.copyOf(glyphs, glyphs.length * 2);
        var column = c % 16;
        var row = c / 16;
        var u = 1 + column * (CHAR_W + 2);
        var v = 1 + row * (CHAR_H + 2);
        var i = count * 7;
        glyphs[i] = x;
        glyphs[i + 1] = y;
        glyphs[i + 2] = u / ATLAS;
        glyphs[i + 3] = v / ATLAS;
        glyphs[i + 4] = (u + CHAR_W) / ATLAS;
        glyphs[i + 5] = (v + CHAR_H) / ATLAS;
        glyphs[i + 6] = Float.intBitsToFloat(colour);
        count++;
    }

    public void text(float x, float y, String text, int colour) {
        for (var i = 0; i < text.length(); i++) glyph(x + i * CHAR_W, y, text.charAt(i), colour);
    }

    public void flush(GuiGraphics graphics) {
        if (count == 0) return;
        graphics.flush();
        var matrix = graphics.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        RenderSystem.setShaderTexture(0, FixedWidthFontRenderer.FONT);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        var builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        for (var n = 0; n < count; n++) {
            var i = n * 7;
            float x = glyphs[i], y = glyphs[i + 1], u0 = glyphs[i + 2], v0 = glyphs[i + 3], u1 = glyphs[i + 4], v1 = glyphs[i + 5];
            var colour = Float.floatToRawIntBits(glyphs[i + 6]);
            int r = (colour >> 16) & 0xFF, g = (colour >> 8) & 0xFF, b = colour & 0xFF, a = (colour >>> 24) & 0xFF;
            builder.vertex(matrix, x, y, 0).color(r, g, b, a).uv(u0, v0).endVertex();
            builder.vertex(matrix, x, y + CHAR_H, 0).color(r, g, b, a).uv(u0, v1).endVertex();
            builder.vertex(matrix, x + CHAR_W, y + CHAR_H, 0).color(r, g, b, a).uv(u1, v1).endVertex();
            builder.vertex(matrix, x + CHAR_W, y, 0).color(r, g, b, a).uv(u1, v0).endVertex();
        }
        BufferUploader.drawWithShader(builder.end());
        RenderSystem.disableBlend();
        count = 0;
    }

    static void scissor(GuiGraphics graphics, int zoom, int windowH, int x, int y, int w, int h) {
        graphics.flush();
        RenderSystem.enableScissor(x * zoom, windowH - (y + h) * zoom, Math.max(0, w * zoom), Math.max(0, h * zoom));
    }

    static void endScissor(GuiGraphics graphics) {
        graphics.flush();
        RenderSystem.disableScissor();
    }

    static void icon(GuiGraphics graphics, String[] rows, int x, int y, int colour) {
        for (var row = 0; row < rows.length; row++) {
            var line = rows[row];
            var start = -1;
            for (var col = 0; col <= line.length(); col++) {
                var lit = col < line.length() && line.charAt(col) == '#';
                if (lit && start < 0) start = col;
                if (!lit && start >= 0) {
                    graphics.fill(x + start, y + row, x + col, y + row + 1, colour);
                    start = -1;
                }
            }
        }
    }

    static void outline(GuiGraphics graphics, int x, int y, int w, int h, int colour) {
        graphics.fill(x, y, x + w, y + 1, colour);
        graphics.fill(x, y + h - 1, x + w, y + h, colour);
        graphics.fill(x, y + 1, x + 1, y + h - 1, colour);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, colour);
    }

    static final String[] ICON_FILE = {
        "#####....",
        "#...##...",
        "#...#.#..",
        "#...####.",
        "#......#.",
        "#......#.",
        "#......#.",
        "#......#.",
        "########.",
    };
    static final String[] ICON_FOLDER = {
        ".........",
        "####.....",
        "#...#####",
        "#.......#",
        "#.......#",
        "#.......#",
        "#.......#",
        "#########",
        ".........",
    };
    static final String[] ICON_NEW_FILE = {
        "####.....",
        "#..##....",
        "#...#..#.",
        "#...#..#.",
        "#....#####",
        "#......#.",
        "#......#.",
        "#.......",
        "######...",
    };
    static final String[] ICON_NEW_FOLDER = {
        ".........",
        "###......",
        "#..####..",
        "#.....#..",
        "#....#####",
        "#......#.",
        "#......#.",
        "#........",
        "#######..",
    };
    static final String[] ICON_REFRESH = {
        "..####.#.",
        ".#....##.",
        "#....###.",
        "#........",
        "#.......#",
        "........#",
        ".###....#",
        ".##....#.",
        ".#.####..",
    };
    static final String[] ICON_COLLAPSE = {
        ".........",
        "#########",
        "#.......#",
        "#.......#",
        "#.#####.#",
        "#.......#",
        "#.......#",
        "#########",
        ".........",
    };
    static final String[] ICON_CLOSE = {
        "#.....#",
        ".#...#.",
        "..#.#..",
        "...#...",
        "..#.#..",
        ".#...#.",
        "#.....#",
    };
    static final String[] ICON_DOT = {
        ".###.",
        "#####",
        "#####",
        "#####",
        ".###.",
    };
    static final String[] ICON_RUN = {
        "#......",
        "###....",
        "#####..",
        "#######",
        "#####..",
        "###....",
        "#......",
    };
    static final String[] ICON_STOP = {
        "#######",
        "#######",
        "#######",
        "#######",
        "#######",
        "#######",
        "#######",
    };
    static final String[] ICON_ARROW_RIGHT = {
        "#...",
        "##..",
        "###.",
        "##..",
        "#...",
    };
    static final String[] ICON_ARROW_DOWN = {
        "#####",
        ".###.",
        "..#..",
    };
    static final String[] ICON_UP = {
        "...#...",
        "..###..",
        ".#.#.#.",
        "#..#..#",
        "...#...",
        "...#...",
        "...#...",
    };
    static final String[] ICON_DOWN = {
        "...#...",
        "...#...",
        "...#...",
        "#..#..#",
        ".#.#.#.",
        "..###..",
        "...#...",
    };
}
