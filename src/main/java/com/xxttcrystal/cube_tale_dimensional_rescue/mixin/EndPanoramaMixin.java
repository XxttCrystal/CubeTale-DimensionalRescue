package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.EndMargin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PanoramaRenderer.class)
abstract class EndPanoramaMixin {
    @Unique private double rescue$portalTicks;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void rescue$renderPortal(GuiGraphics gui, int width, int height, float opacity, float partialTick, CallbackInfo callback) {
        var client = Minecraft.getInstance();
        if (partialTick != 0 && client.options.screenEffectScale().get() > 0) {
            rescue$portalTicks = (rescue$portalTicks + client.getTimer().getRealtimeDeltaTicks() * client.options.panoramaSpeed().get()) % 24000;
        }
        EndMargin.paintPortal(gui, width, height, (long)(rescue$portalTicks * 50));
        int darkness = Math.round(255 * (1 - Mth.clamp(opacity, 0, 1)));
        if (darkness != 0) {
            gui.fill(0, 0, width, height, -89, darkness << 24);
            gui.flush();
        }
        RenderSystem.disableDepthTest();
        callback.cancel();
    }
}
