// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.mixin.gametest.client;

import dan200.computercraft.gametest.core.TrailerDirector;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class TrailerGuiMixin {
    @Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("unused")
    private void hotbar(float partialTick, GuiGraphics graphics, CallbackInfo ci) {
        if (TrailerDirector.getHideHudBits()) ci.cancel();
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("unused")
    private void crosshair(GuiGraphics graphics, CallbackInfo ci) {
        if (TrailerDirector.getHideHudBits()) ci.cancel();
    }
}
