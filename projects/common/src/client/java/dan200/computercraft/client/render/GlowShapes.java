// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

final class GlowShapes {
    private static final float TAU = (float) (Math.PI * 2);
    private static final int SEGMENTS = 40;

    private GlowShapes() {
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, float x, float y, float z, int r, int g, int b, int a) {
        buffer.vertex(matrix, x, y, z).color(r, g, b, Mth.clamp(a, 0, 255)).endVertex();
    }

    private static void quad(
        VertexConsumer buffer, Matrix4f matrix,
        float x0, float y0, float z0, int a0, float x1, float y1, float z1, int a1,
        float x2, float y2, float z2, int a2, float x3, float y3, float z3, int a3,
        int r, int g, int b
    ) {
        vertex(buffer, matrix, x0, y0, z0, r, g, b, a0);
        vertex(buffer, matrix, x1, y1, z1, r, g, b, a1);
        vertex(buffer, matrix, x2, y2, z2, r, g, b, a2);
        vertex(buffer, matrix, x3, y3, z3, r, g, b, a3);
        vertex(buffer, matrix, x3, y3, z3, r, g, b, a3);
        vertex(buffer, matrix, x2, y2, z2, r, g, b, a2);
        vertex(buffer, matrix, x1, y1, z1, r, g, b, a1);
        vertex(buffer, matrix, x0, y0, z0, r, g, b, a0);
    }

    static void band(VertexConsumer buffer, Matrix4f matrix, float y, float height, float radius, float angle, int r, int g, int b, int a) {
        if (a <= 0) return;
        for (var i = 0; i < SEGMENTS; i++) {
            if (i % 5 == 4) continue;
            var a0 = angle + i * TAU / SEGMENTS;
            var a1 = angle + (i + 1) * TAU / SEGMENTS;
            var x0 = 0.5f + Mth.cos(a0) * radius;
            var z0 = 0.5f + Mth.sin(a0) * radius;
            var x1 = 0.5f + Mth.cos(a1) * radius;
            var z1 = 0.5f + Mth.sin(a1) * radius;
            quad(buffer, matrix, x0, y, z0, a, x1, y, z1, a, x1, y + height, z1, a, x0, y + height, z0, a, r, g, b);
        }
    }

    static void column(VertexConsumer buffer, Matrix4f matrix, float bottom, float top, float radius, int r, int g, int b, int a) {
        if (a <= 0 || radius <= 0) return;
        var segments = SEGMENTS / 2;
        for (var i = 0; i < segments; i++) {
            var a0 = i * TAU / segments;
            var a1 = (i + 1) * TAU / segments;
            var x0 = 0.5f + Mth.cos(a0) * radius;
            var z0 = 0.5f + Mth.sin(a0) * radius;
            var x1 = 0.5f + Mth.cos(a1) * radius;
            var z1 = 0.5f + Mth.sin(a1) * radius;
            quad(buffer, matrix, x0, bottom, z0, a, x1, bottom, z1, a, x1, top, z1, 0, x0, top, z0, 0, r, g, b);
        }
    }

    static void ring(VertexConsumer buffer, Matrix4f matrix, float y, float radius, float width, int r, int g, int b, int a) {
        if (a <= 0) return;
        var inner = Math.max(0, radius - width);
        for (var i = 0; i < SEGMENTS; i++) {
            var a0 = i * TAU / SEGMENTS;
            var a1 = (i + 1) * TAU / SEGMENTS;
            quad(buffer, matrix,
                0.5f + Mth.cos(a0) * inner, y, 0.5f + Mth.sin(a0) * inner, 0,
                0.5f + Mth.cos(a0) * radius, y, 0.5f + Mth.sin(a0) * radius, a,
                0.5f + Mth.cos(a1) * radius, y, 0.5f + Mth.sin(a1) * radius, a,
                0.5f + Mth.cos(a1) * inner, y, 0.5f + Mth.sin(a1) * inner, 0,
                r, g, b);
        }
    }
}
