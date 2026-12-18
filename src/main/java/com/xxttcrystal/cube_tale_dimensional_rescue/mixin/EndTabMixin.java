package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.MenuTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.TabButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TabButton.class)
abstract class EndTabMixin {
    @Inject(method = "renderMenuBackground", at = @At("HEAD"), cancellable = true)
    private void rescue$keepSelectedSkin(GuiGraphics gui, int left, int top, int right, int bottom, CallbackInfo ci) {
        if (MenuTheme.enabled()) ci.cancel();
    }
}
