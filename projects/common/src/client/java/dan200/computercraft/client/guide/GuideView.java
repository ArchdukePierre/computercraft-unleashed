// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dan200.computercraft.client.render.ModelRenderer;
import dan200.computercraft.shared.nextgen.holo.HoloprojectorBlock;
import dan200.computercraft.shared.peripheral.monitor.MonitorBlock;
import dan200.computercraft.shared.unleashed.generator.WindTurbineBlock;
import dan200.computercraft.shared.unleashed.generator.WindTurbineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

final class GuideView {
    private static final ResourceLocation WATER_STILL = new ResourceLocation("block/water_still");
    private static final ResourceLocation WATER_FLOW = new ResourceLocation("block/water_flow");
    private static final int LIGHT = LightTexture.FULL_BRIGHT;

    private static final Matrix4f FLIP_Y = new Matrix4f().scaling(1, -1, 1);

    private final Minecraft minecraft = Minecraft.getInstance();
    private final RandomSource random = RandomSource.create();
    private final Map<BlockPos, BlockEntity> entities = new HashMap<>();

    float yaw;
    float pitch;
    float zoom = 24;
    float centreX;
    float centreY;
    float centreZ;
    float screenX;
    float screenY;

    private final Matrix4f matrix = new Matrix4f();

    AABB bounds(GuideScene scene, GuideScene.Frame frame) {
        var box = new AABB(0, 0, 0, frame.width, 1, frame.depth);
        for (var entry : frame.blocks.entrySet()) {
            var pos = entry.getKey();
            box = box.minmax(new AABB(pos));
            var entity = entity(pos, entry.getValue());
            if (entity instanceof WindTurbineBlockEntity turbine) box = box.minmax(rotor(pos, turbine));
            if (projecting(entry.getValue().state)) box = box.minmax(hologram(pos, entry.getValue().state));
        }
        for (var overlay : frame.overlays) {
            if (overlay instanceof GuideScene.Highlight highlight) box = box.minmax(new AABB(highlight.from).minmax(new AABB(highlight.to)));
        }
        return box;
    }

    private static AABB rotor(BlockPos pos, WindTurbineBlockEntity turbine) {
        var scale = WindTurbineBlockEntity.nacelleScale(turbine.tower(), turbine.wide());
        var blade = WindTurbineBlockEntity.bladeLength(turbine.tower());
        var facing = turbine.facing();
        var forward = (0.5 + 1.5 / 16) * scale;
        var hubX = pos.getX() + 0.5 + facing.getStepX() * forward;
        var hubY = pos.getY() + 0.5 * scale;
        var hubZ = pos.getZ() + 0.5 + facing.getStepZ() * forward;
        var acrossX = facing.getAxis() == Direction.Axis.Z;
        var dx = acrossX ? blade : 0.3;
        var dz = acrossX ? 0.3 : blade;
        var half = 0.5 * scale;
        return new AABB(hubX - dx, hubY - blade, hubZ - dz, hubX + dx, hubY + blade, hubZ + dz)
            .minmax(new AABB(pos.getX() + 0.5 - half, pos.getY(), pos.getZ() + 0.5 - half, pos.getX() + 0.5 + half, pos.getY() + scale, pos.getZ() + 0.5 + half));
    }

    private static final float HOLO_WIDTH = 39 * 6 / 64f;
    private static final float HOLO_HEIGHT = 13 * 9 / 64f;
    private static final float HOLO_BOTTOM = 7 / 16f + 0.25f;

    private static boolean projecting(BlockState state) {
        return state.getBlock() instanceof HoloprojectorBlock && state.getValue(HoloprojectorBlock.ON);
    }

    private static AABB hologram(BlockPos pos, BlockState state) {
        var acrossX = state.getValue(HoloprojectorBlock.FACING).getAxis() == Direction.Axis.Z;
        var dx = acrossX ? HOLO_WIDTH / 2 : 0.05;
        var dz = acrossX ? 0.05 : HOLO_WIDTH / 2;
        return new AABB(
            pos.getX() + 0.5 - dx, pos.getY() + HOLO_BOTTOM, pos.getZ() + 0.5 - dz,
            pos.getX() + 0.5 + dx, pos.getY() + HOLO_BOTTOM + HOLO_HEIGHT, pos.getZ() + 0.5 + dz
        );
    }

    private static void drawHologram(PoseStack pose, MultiBufferSource buffers, BlockPos pos, BlockState state) {
        var acrossX = state.getValue(HoloprojectorBlock.FACING).getAxis() == Direction.Axis.Z;
        var buffer = buffers.getBuffer(RenderType.debugQuads());
        var matrix = pose.last().pose();
        var cx = pos.getX() + 0.5f;
        var cz = pos.getZ() + 0.5f;
        var y0 = pos.getY() + HOLO_BOTTOM;
        var y1 = y0 + HOLO_HEIGHT;
        var h = HOLO_WIDTH / 2;
        var e = 0.04f;
        panel(buffer, matrix, acrossX, cx, cz, -h, h, y0, y1, 0x6620707A);
        panel(buffer, matrix, acrossX, cx, cz, -h, h, y1 - e, y1, 0xD070E0F0);
        panel(buffer, matrix, acrossX, cx, cz, -h, h, y0, y0 + e, 0xD070E0F0);
        panel(buffer, matrix, acrossX, cx, cz, -h, -h + e, y0 + e, y1 - e, 0xD070E0F0);
        panel(buffer, matrix, acrossX, cx, cz, h - e, h, y0 + e, y1 - e, 0xD070E0F0);
    }

    private static void panel(VertexConsumer buffer, Matrix4f matrix, boolean acrossX, float cx, float cz, float a0, float a1, float y0, float y1, int argb) {
        float[][] corners = { { a0, y0 }, { a1, y0 }, { a1, y1 }, { a0, y1 } };
        for (var c : corners) {
            buffer.vertex(matrix, acrossX ? cx + c[0] : cx, c[1], acrossX ? cz : cz + c[0])
                .color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).endVertex();
        }
    }

    float[] fit(AABB box, float width, float height) {
        var rotation = rotation(yaw, pitch);
        var minX = Float.MAX_VALUE;
        var maxX = -Float.MAX_VALUE;
        var minY = Float.MAX_VALUE;
        var maxY = -Float.MAX_VALUE;
        var cx = (float) (box.minX + box.maxX) / 2;
        var cy = (float) (box.minY + box.maxY) / 2;
        var cz = (float) (box.minZ + box.maxZ) / 2;
        var v = new Vector3f();
        for (var i = 0; i < 8; i++) {
            v.set((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
            v.sub(cx, cy, cz);
            rotation.transformPosition(v);
            minX = Math.min(minX, v.x);
            maxX = Math.max(maxX, v.x);
            minY = Math.min(minY, v.y);
            maxY = Math.max(maxY, v.y);
        }
        var scale = Math.min(width / Math.max(1, maxX - minX), height / Math.max(1, maxY - minY));
        var shift = new Vector3f((minX + maxX) / 2, (minY + maxY) / 2, 0);
        rotation.invert().transformPosition(shift);
        return new float[]{ Math.min(scale, 60), cx + shift.x, cy + shift.y, cz + shift.z };
    }

    private static Matrix4f rotation(float yaw, float pitch) {
        return new Matrix4f().rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw));
    }

    private void updateMatrix() {
        matrix.identity()
            .translate(screenX, screenY, 0)
            .scale(zoom, -zoom, zoom)
            .mul(rotation(yaw, pitch))
            .translate(-centreX, -centreY, -centreZ);
    }

    Vector3f project(Vec3 point) {
        return matrix.transformPosition(new Vector3f((float) point.x, (float) point.y, (float) point.z));
    }

    @Nullable BlockPos pick(GuideScene scene, GuideScene.Frame frame, double mx, double my) {
        var inverse = new Matrix4f(matrix).invert();
        var near = inverse.transform(new Vector4f((float) mx, (float) my, 2000, 1));
        var far = inverse.transform(new Vector4f((float) mx, (float) my, -2000, 1));
        var from = new Vec3(near.x, near.y, near.z);
        var dir = new Vec3(far.x - near.x, far.y - near.y, far.z - near.z);
        BlockPos best = null;
        var bestT = Double.MAX_VALUE;
        for (var entry : frame.blocks.entrySet()) {
            var hit = new AABB(entry.getKey()).clip(from, from.add(dir));
            if (hit.isPresent()) {
                var t = hit.get().distanceToSqr(from);
                if (t < bestT) {
                    bestT = t;
                    best = entry.getKey();
                }
            }
        }
        return best;
    }

    void render(GuiGraphics graphics, GuideScene scene, GuideScene.Frame frame, float partial) {
        updateMatrix();

        var modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.mulPoseMatrix(FLIP_Y);
        RenderSystem.applyModelViewMatrix();

        var pose = graphics.pose();
        pose.pushPose();
        var last = pose.last();
        var drawing = new Matrix4f(FLIP_Y).mul(last.pose()).mul(matrix);
        last.pose().set(drawing);
        last.normal().set(new Matrix3f(new Matrix4f(drawing).normalize3x3()));

        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        Lighting.setupLevel(rotation(yaw, pitch));
        var lightTexture = minecraft.gameRenderer.lightTexture();
        lightTexture.turnOnLightLayer();
        var buffers = graphics.bufferSource();

        for (var x = 0; x < frame.width; x++) {
            for (var z = 0; z < frame.depth; z++) {
                pose.pushPose();
                pose.translate(x, 0, z);
                drawBlock(pose, buffers, scene.floor, -1);
                pose.popPose();
            }
        }
        graphics.flush();
        drawGrid(pose, buffers, frame.width, frame.depth);

        for (var entry : frame.blocks.entrySet()) {
            var pos = entry.getKey();
            var shown = entry.getValue();
            pose.pushPose();
            pose.translate(pos.getX(), pos.getY(), pos.getZ());
            animate(pose, shown);
            var state = shown.state;
            if (state.getRenderShape() == RenderShape.MODEL) drawBlock(pose, buffers, state, shown.tint);
            var entity = entity(pos, shown);
            if (entity != null) {
                drawEntity(pose, buffers, entity, shown, partial);
            } else if (state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED || state.getBlock() instanceof AbstractSkullBlock) {
                drawAsItem(pose, buffers, state);
            }
            pose.popPose();
        }

        for (var overlay : frame.overlays) {
            if (overlay instanceof GuideScene.Water water) drawWater(pose, buffers, water);
        }
        graphics.flush();

        for (var entry : frame.blocks.entrySet()) {
            if (projecting(entry.getValue().state)) drawHologram(pose, buffers, entry.getKey(), entry.getValue().state);
        }
        graphics.flush();

        for (var overlay : frame.overlays) {
            if (overlay instanceof GuideScene.Highlight highlight) drawHighlight(pose, buffers, highlight);
        }
        graphics.flush();
        RenderSystem.lineWidth(1.0f);

        lightTexture.turnOffLightLayer();
        Lighting.setupFor3DItems();
        pose.popPose();
        modelView.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    private static void animate(PoseStack pose, GuideScene.Shown shown) {
        var appear = GuideScene.ease(shown.appear);
        var vanish = Mth.clamp(shown.vanish, 0, 1);
        if (appear >= 1 && vanish <= 0) return;
        pose.translate(0.5, 0.5, 0.5);
        pose.translate(0, (1 - appear) * 1.4 + vanish * 0.6, 0);
        var scale = (0.7f + 0.3f * appear) * (1 - vanish);
        pose.scale(scale, scale, scale);
        pose.translate(-0.5, -0.5, -0.5);
    }

    private void drawBlock(PoseStack pose, MultiBufferSource buffers, BlockState state, int tint) {
        var model = minecraft.getBlockRenderer().getBlockModel(state);
        var buffer = buffers.getBuffer(ItemBlockRenderTypes.getRenderType(state, true));
        var colours = minecraft.getBlockColors();
        for (var side : Direction.values()) {
            random.setSeed(42);
            ModelRenderer.renderQuads(pose, buffer, model.getQuads(state, side, random), LIGHT, OverlayTexture.NO_OVERLAY,
                index -> tint >= 0 ? tint : colours.getColor(state, null, null, index));
        }
        random.setSeed(42);
        ModelRenderer.renderQuads(pose, buffer, model.getQuads(state, null, random), LIGHT, OverlayTexture.NO_OVERLAY,
            index -> tint >= 0 ? tint : colours.getColor(state, null, null, index));
        if (state.getBlock() instanceof MonitorBlock) drawBlankScreen(pose, buffers, state);
    }

    private static void drawBlankScreen(PoseStack pose, MultiBufferSource buffers, BlockState state) {
        var orientation = state.getValue(MonitorBlock.ORIENTATION);
        var facing = state.getValue(MonitorBlock.FACING);
        var front = orientation == Direction.NORTH ? facing : orientation;
        var edges = state.getValue(MonitorBlock.STATE).getSerializedName();
        var border = 2 / 16f;
        var left = edges.contains("l") ? 0 : border;
        var right = edges.contains("r") ? 0 : border;
        var down = edges.contains("d") ? 0 : border;
        var up = edges.contains("u") ? 0 : border;
        var depth = 0.5f + 0.001f;
        var centre = new Vector3f(0.5f + front.getStepX() * depth, 0.5f + front.getStepY() * depth, 0.5f + front.getStepZ() * depth);
        var r = facing.getCounterClockWise();
        var across = new Vector3f(r.getStepX() * 0.5f, 0, r.getStepZ() * 0.5f);
        var u = orientation == Direction.NORTH ? Direction.UP : orientation == Direction.DOWN ? facing : facing.getOpposite();
        var upward = new Vector3f(u.getStepX() * 0.5f, u.getStepY() * 0.5f, u.getStepZ() * 0.5f);
        var a0 = 2 * left - 1;
        var a1 = 1 - 2 * right;
        var b0 = 2 * down - 1;
        var b1 = 1 - 2 * up;
        var buffer = buffers.getBuffer(RenderType.debugQuads());
        var matrix = pose.last().pose();
        screenCorner(buffer, matrix, centre, across, upward, a0, b0);
        screenCorner(buffer, matrix, centre, across, upward, a1, b0);
        screenCorner(buffer, matrix, centre, across, upward, a1, b1);
        screenCorner(buffer, matrix, centre, across, upward, a0, b1);
    }

    private static void screenCorner(VertexConsumer buffer, Matrix4f matrix, Vector3f centre, Vector3f across, Vector3f up, float a, float b) {
        buffer.vertex(matrix, centre.x + a * across.x + b * up.x, centre.y + a * across.y + b * up.y, centre.z + a * across.z + b * up.z)
            .color(0x11, 0x11, 0x11, 0xFF).endVertex();
    }

    @SuppressWarnings("deprecation")
    private @Nullable BlockEntity entity(BlockPos pos, GuideScene.Shown shown) {
        if (!(shown.state.getBlock() instanceof WindTurbineBlock block)) return null;
        var entity = entities.get(pos);
        if (entity == null || entity.getBlockState().getBlock() != shown.state.getBlock()) {
            entity = block.newBlockEntity(pos, shown.state);
            if (entity == null) return null;
            entities.put(pos, entity);
        }
        entity.setBlockState(shown.state);
        if (shown.entity != null) entity.load(shown.entity);
        return entity;
    }

    private void drawEntity(PoseStack pose, MultiBufferSource buffers, BlockEntity entity, GuideScene.Shown shown, float partial) {
        if (entity instanceof WindTurbineBlockEntity turbine) {
            turbine.angle = (float) (shown.angle % 360);
            turbine.lastAngle = turbine.angle;
        }
        var renderer = minecraft.getBlockEntityRenderDispatcher().getRenderer(entity);
        if (renderer != null) renderer.render(entity, partial, pose, buffers, LIGHT, OverlayTexture.NO_OVERLAY);
    }

    private void drawAsItem(PoseStack pose, MultiBufferSource buffers, BlockState state) {
        var stack = new ItemStack(state.getBlock());
        if (stack.isEmpty()) return;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            pose.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot()));
        } else if (state.hasProperty(BlockStateProperties.ROTATION_16)) {
            pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(BlockStateProperties.ROTATION_16) * 22.5f));
        }
        minecraft.getItemRenderer().renderStatic(stack, ItemDisplayContext.NONE, LIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, null, 0);
        pose.popPose();
    }

    private void drawWater(PoseStack pose, MultiBufferSource buffers, GuideScene.Water water) {
        var atlas = minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var sprite = atlas.apply(water.flowing ? WATER_FLOW : WATER_STILL);
        var buffer = buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
        var x0 = Math.min(water.from.getX(), water.to.getX());
        var y0 = Math.min(water.from.getY(), water.to.getY());
        var z0 = Math.min(water.from.getZ(), water.to.getZ());
        var x1 = Math.max(water.from.getX(), water.to.getX()) + 1;
        var y1 = Math.max(water.from.getY(), water.to.getY()) + 14 / 16f;
        var z1 = Math.max(water.from.getZ(), water.to.getZ()) + 1;
        var matrix = pose.last().pose();
        var normal = pose.last().normal();
        float u0 = sprite.getU0();
        float u1 = sprite.getU(water.flowing ? 8 : 16);
        float v0 = sprite.getV0();
        float v1 = sprite.getV(water.flowing ? 8 : 16);
        int[] rgba = {0x3F, 0x76, 0xE4, 190};
        float[] uv = {u0, v0, u1, v1};
        quad(buffer, matrix, normal, rgba, uv, 0, 1, 0, new float[]{x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0});
        quad(buffer, matrix, normal, rgba, uv, 0, 0, -1, new float[]{x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0});
        quad(buffer, matrix, normal, rgba, uv, 0, 0, 1, new float[]{x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1});
        quad(buffer, matrix, normal, rgba, uv, -1, 0, 0, new float[]{x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0});
        quad(buffer, matrix, normal, rgba, uv, 1, 0, 0, new float[]{x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1});
    }

    private static void quad(VertexConsumer buffer, Matrix4f matrix, Matrix3f normal, int[] rgba, float[] uv, float nx, float ny, float nz, float[] c) {
        float[][] corners = {{c[0], c[1], c[2], uv[0], uv[3]}, {c[3], c[4], c[5], uv[2], uv[3]}, {c[6], c[7], c[8], uv[2], uv[1]}, {c[9], c[10], c[11], uv[0], uv[1]}};
        for (var v : corners) {
            buffer.vertex(matrix, v[0], v[1], v[2]).color(rgba[0], rgba[1], rgba[2], rgba[3]).uv(v[3], v[4])
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LIGHT).normal(normal, nx, ny, nz).endVertex();
        }
    }

    private void drawGrid(PoseStack pose, MultiBufferSource buffers, int width, int depth) {
        var buffer = buffers.getBuffer(RenderType.debugQuads());
        var matrix = pose.last().pose();
        var y = 1.0015f;
        var half = Math.min(0.04f, 0.5f / Math.max(zoom, 1));
        var colour = 0x38000000;
        for (var x = 0; x <= width; x++) flat(buffer, matrix, x - half, -half, x + half, depth + half, y, colour);
        for (var z = 0; z <= depth; z++) flat(buffer, matrix, -half, z - half, width + half, z + half, y, colour);
    }

    private static void flat(VertexConsumer buffer, Matrix4f matrix, float x0, float z0, float x1, float z1, float y, int colour) {
        int a = colour >>> 24;
        int r = colour >> 16 & 0xFF;
        int g = colour >> 8 & 0xFF;
        int b = colour & 0xFF;
        buffer.vertex(matrix, x0, y, z0).color(r, g, b, a).endVertex();
        buffer.vertex(matrix, x0, y, z1).color(r, g, b, a).endVertex();
        buffer.vertex(matrix, x1, y, z1).color(r, g, b, a).endVertex();
        buffer.vertex(matrix, x1, y, z0).color(r, g, b, a).endVertex();
    }

    private void drawHighlight(PoseStack pose, MultiBufferSource buffers, GuideScene.Highlight highlight) {
        var buffer = buffers.getBuffer(RenderType.lines());
        var matrix = pose.last().pose();
        var normal = pose.last().normal();
        var pulse = 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 160.0);
        var colour = (highlight.colour & 0xFFFFFF) | ((int) (255 * pulse) << 24);
        var g = 0.03f;
        var x0 = Math.min(highlight.from.getX(), highlight.to.getX()) - g;
        var y0 = Math.min(highlight.from.getY(), highlight.to.getY()) - g;
        var z0 = Math.min(highlight.from.getZ(), highlight.to.getZ()) - g;
        var x1 = Math.max(highlight.from.getX(), highlight.to.getX()) + 1 + g;
        var y1 = Math.max(highlight.from.getY(), highlight.to.getY()) + 1 + g;
        var z1 = Math.max(highlight.from.getZ(), highlight.to.getZ()) + 1 + g;
        float[][] edges = {
            {x0, y0, z0, x1, y0, z0}, {x0, y1, z0, x1, y1, z0}, {x0, y0, z1, x1, y0, z1}, {x0, y1, z1, x1, y1, z1},
            {x0, y0, z0, x0, y1, z0}, {x1, y0, z0, x1, y1, z0}, {x0, y0, z1, x0, y1, z1}, {x1, y0, z1, x1, y1, z1},
            {x0, y0, z0, x0, y0, z1}, {x1, y0, z0, x1, y0, z1}, {x0, y1, z0, x0, y1, z1}, {x1, y1, z0, x1, y1, z1},
        };
        RenderSystem.lineWidth(2.5f);
        for (var e : edges) line(buffer, matrix, normal, e[0], e[1], e[2], e[3], e[4], e[5], colour);
    }

    private static void line(VertexConsumer buffer, Matrix4f matrix, Matrix3f normal, float x0, float y0, float z0, float x1, float y1, float z1, int colour) {
        var nx = x1 - x0;
        var ny = y1 - y0;
        var nz = z1 - z0;
        var length = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        nx /= length;
        ny /= length;
        nz /= length;
        int a = colour >>> 24;
        int r = colour >> 16 & 0xFF;
        int g = colour >> 8 & 0xFF;
        int b = colour & 0xFF;
        buffer.vertex(matrix, x0, y0, z0).color(r, g, b, a).normal(normal, nx, ny, nz).endVertex();
        buffer.vertex(matrix, x1, y1, z1).color(r, g, b, a).normal(normal, nx, ny, nz).endVertex();
    }

    void reset() {
        entities.clear();
    }
}
