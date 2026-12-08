// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.mixin.gametest.client;

import dan200.computercraft.gametest.core.TrailerDirector;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class TrailerMouseMixin {
    @Inject(method = "onMove", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("unused")
    private void onMove(long window, double x, double y, CallbackInfo ci) {
        if (TrailerDirector.blockRealInput()) ci.cancel();
    }

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("unused")
    private void onPress(long window, int button, int action, int modifiers, CallbackInfo ci) {
        if (TrailerDirector.blockRealInput()) ci.cancel();
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("unused")
    private void onScroll(long window, double x, double y, CallbackInfo ci) {
        if (TrailerDirector.blockRealInput()) ci.cancel();
    }
}
