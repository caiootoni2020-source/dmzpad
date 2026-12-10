package com.caio.dmzpad.mixin;

import com.caio.dmzpad.VirtualKeys;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InputConstants.class)
public class InputConstantsMixin {
    @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
    private static void dmzpad$isKeyDown(long window, int key, CallbackInfoReturnable<Boolean> cir) {
        if (VirtualKeys.isHeld(key)) {
            cir.setReturnValue(true);
        }
    }
}
