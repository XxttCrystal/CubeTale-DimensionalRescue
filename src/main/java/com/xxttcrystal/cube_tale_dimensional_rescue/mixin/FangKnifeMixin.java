package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.FangKnife;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
abstract class FangKnifeMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void rescue$fangKnife(ItemStack item, ItemDisplayContext view, boolean left, PoseStack pose,
                                   MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (FangKnife.render(item, view, left, pose, buffers, light, overlay)) ci.cancel();
    }
}
