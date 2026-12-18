package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.RescueTitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpriteIconButton.CenteredIcon.class)
abstract class TitleIconFadeMixin {
    @WrapOperation(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void rescue$fadeGlyph(GuiGraphics gui, ResourceLocation sprite, int left, int top, int width, int height, Operation<Void> original) {
        if (!(Minecraft.getInstance().screen instanceof RescueTitleScreen title) || title.menuOpacity() == 1) {
            original.call(gui, sprite, left, top, width, height); return;
        }
        var prior = RenderSystem.getShaderColor().clone();
        try {
            gui.setColor(prior[0], prior[1], prior[2], prior[3] * title.menuOpacity());
            original.call(gui, sprite, left, top, width, height);
        } finally { gui.setColor(prior[0], prior[1], prior[2], prior[3]); }
    }
}
