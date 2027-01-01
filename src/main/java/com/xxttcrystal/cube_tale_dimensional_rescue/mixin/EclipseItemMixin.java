package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.EclipseRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
abstract class EclipseItemMixin {
    // Only the third-person view needs the holder's own animation clock.
    @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
            at = @At("HEAD"), cancellable = true)
    private void rescue$eclipseHand(LivingEntity wearer, ItemStack item, ItemDisplayContext view, boolean left,
                                    PoseStack stack, MultiBufferSource buffers, Level level, int light, int overlay,
                                    int seed, CallbackInfo ci) {
        if (wearer != null && (view == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || view == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                && EclipseRenderer.render(item, view, left, stack, buffers, light, overlay, wearer)) ci.cancel();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void rescue$eclipseRender(ItemStack item, ItemDisplayContext view, boolean left, PoseStack stack,
                                      MultiBufferSource buffers, int light, int overlay, BakedModel original, CallbackInfo ci) {
        if (EclipseRenderer.render(item, view, left, stack, buffers, light, overlay, null)) ci.cancel();
    }
}
