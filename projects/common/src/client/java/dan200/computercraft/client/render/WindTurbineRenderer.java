// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.client.platform.ClientPlatformHelper;
import dan200.computercraft.shared.unleashed.generator.WindTurbineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

public final class WindTurbineRenderer implements BlockEntityRenderer<WindTurbineBlockEntity> {
    public static final ResourceLocation NACELLE = new ResourceLocation(ComputerCraftAPI.MOD_ID, "block/wind_turbine");
    public static final ResourceLocation HUB = new ResourceLocation(ComputerCraftAPI.MOD_ID, "block/wind_turbine_hub");
    public static final ResourceLocation BLADE = new ResourceLocation(ComputerCraftAPI.MOD_ID, "block/wind_turbine_blade");

    private static final double MODEL_BLADE = 1.5;
    private static final double MODEL_CHORD = 3 / 16.0;

    public WindTurbineRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(WindTurbineBlockEntity turbine, float partialTicks, PoseStack transform, MultiBufferSource buffers, int light, int overlay) {
        var modelManager = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getModelManager();
        var platform = ClientPlatformHelper.get();
        var nacelle = platform.getModel(modelManager, NACELLE);
        var hub = platform.getModel(modelManager, HUB);
        var blade = platform.getModel(modelManager, BLADE);

        var tower = turbine.tower();
        var scale = (float) WindTurbineBlockEntity.nacelleScale(tower, turbine.wide());
        var length = WindTurbineBlockEntity.bladeLength(tower);
        var span = (float) (length / MODEL_BLADE);
        var chord = (float) Math.max(Math.min(scale, span), 0.075 * length / MODEL_CHORD);

        var last = turbine.lastAngle;
        var now = turbine.angle;
        if (now < last) now += 360;
        var angle = last + (now - last) * partialTicks;

        transform.pushPose();
        transform.translate(0.5, 0.5, 0.5);
        transform.mulPose(Axis.YP.rotationDegrees(-(turbine.facing().toYRot() + 180)));
        transform.translate(-0.5, -0.5, -0.5);

        transform.translate(0.5, 0, 0.5);
        transform.scale(scale, scale, scale);
        transform.translate(-0.5, 0, -0.5);
        platform.renderBakedModel(transform, buffers, nacelle, light, overlay, null);

        transform.translate(0.5, 0.5, 0);
        transform.mulPose(Axis.ZP.rotationDegrees(angle));
        transform.translate(-0.5, -0.5, 0);
        platform.renderBakedModel(transform, buffers, hub, light, overlay, null);

        for (var i = 0; i < 3; i++) {
            transform.pushPose();
            transform.translate(0.5, 0.5, 0);
            transform.mulPose(Axis.ZP.rotationDegrees(i * 120));
            transform.scale(chord / scale, span / scale, 1);
            transform.translate(-0.5, -0.5, 0);
            platform.renderBakedModel(transform, buffers, blade, light, overlay, null);
            transform.popPose();
        }
        transform.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(WindTurbineBlockEntity turbine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }
}
