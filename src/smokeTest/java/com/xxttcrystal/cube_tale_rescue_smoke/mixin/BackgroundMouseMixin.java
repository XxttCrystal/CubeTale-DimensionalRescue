package com.xxttcrystal.cube_tale_rescue_smoke.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppress all cursor captures in the isolated ice test process. Never included in a game JAR. */
@Mixin(MouseHandler.class)
abstract class BackgroundMouseMixin {
    @Inject(method = {"grabMouse", "releaseMouse"}, at = @At("HEAD"), cancellable = true)
    private void smoke$leaveCursorAlone(CallbackInfo ci) {
        if (Boolean.getBoolean("cubetale.iceBackground")) ci.cancel();
    }
}
