// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.mixin.gametest.client;

import dan200.computercraft.gametest.core.TrailerDirector;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class TrailerGameRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    @SuppressWarnings("unused")
    private void onRender(float partialTicks, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        TrailerDirector.onFrame();
    }
}
