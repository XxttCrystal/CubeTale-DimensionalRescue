package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.MenuTheme;
import net.minecraft.client.gui.GuiSpriteManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GuiSpriteManager.class)
abstract class MenuButtonSpriteMixin {
    @ModifyVariable(method = "getSprite", at = @At("HEAD"), argsOnly = true)
    private ResourceLocation rescue$menuButtonSkin(ResourceLocation sprite) {
        return MenuTheme.sprite(sprite);
    }
}
