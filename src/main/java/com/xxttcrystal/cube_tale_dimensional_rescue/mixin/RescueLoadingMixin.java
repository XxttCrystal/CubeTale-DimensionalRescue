package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.EndMargin;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.RescueLoading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = NeoForgeLoadingOverlay.class, remap = false)
abstract class RescueLoadingMixin {
    @Shadow private float currentProgress;

    @Inject(method = "render", at = @At("RETURN"))
    private void rescue$drawStartup(GuiGraphics gui, int mouseX, int mouseY, float tick, CallbackInfo ci) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.getOverlay() != (Object)this || minecraft.level != null || !EndMargin.ready()) return;
        var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting = RenderSystem.getVertexSorting();
        gui.pose().pushPose();
        try {
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, gui.guiWidth(), gui.guiHeight(), 0, -1000, 1000), VertexSorting.ORTHOGRAPHIC_Z);
            gui.pose().translate(0, 0, 200);
            RescueLoading.render(gui, currentProgress);
        } finally {
            gui.pose().popPose();
            RenderSystem.setProjectionMatrix(projection, sorting);
        }
    }
}
