package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.SilverRenderer;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/** BEWLR has no holder parameter. Keep vanilla transformations, including off-hand and other mods. */
@Mixin(ItemRenderer.class)
abstract class SilverHolderMixin {
    @WrapMethod(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V")
    private void rescue$withHolder(LivingEntity entity, ItemStack stack, ItemDisplayContext view, boolean left,
                                   PoseStack pose, MultiBufferSource buffers, Level level, int light, int overlay,
                                   int seed, Operation<Void> call) {
        if (!stack.is(RescueItems.SILVER_ASH)) {
            call.call(entity,stack,view,left,pose,buffers,level,light,overlay,seed);
            return;
        }
        var previous = SilverRenderer.swapHolder(entity);
        try {
            call.call(entity,stack,view,left,pose,buffers,level,light,overlay,seed);
        } finally {
            SilverRenderer.swapHolder(previous);
        }
    }
}
