package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.RescueLoading;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
abstract class VanillaStartupMixin {
    @Shadow private float currentProgress;
    @Shadow @org.spongepowered.asm.mixin.Final private boolean fadeIn;

    @Inject(method = "drawProgressBar", at = @At("HEAD"), cancellable = true)
    private void rescue$startup(GuiGraphics gui, int left, int top, int right, int bottom, float alpha, CallbackInfo ci) {
        if (!fadeIn) { RescueLoading.render(gui, currentProgress); ci.cancel(); }
    }
}
