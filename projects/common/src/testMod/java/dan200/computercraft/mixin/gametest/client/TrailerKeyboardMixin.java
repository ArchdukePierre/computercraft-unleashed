// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.mixin.gametest.client;

import dan200.computercraft.gametest.core.TrailerDirector;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class TrailerKeyboardMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("unused")
    private void keyPress(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
        if (TrailerDirector.blockRealInput()) ci.cancel();
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("unused")
    private void charTyped(long window, int codepoint, int modifiers, CallbackInfo ci) {
        if (TrailerDirector.blockRealInput()) ci.cancel();
    }
}
