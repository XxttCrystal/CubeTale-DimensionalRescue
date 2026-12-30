package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.styx;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.Styx;

@Mixin(value=ItemRenderer.class, remap=false)
abstract class ItemView {
    @Inject(method="renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",at=@At("HEAD"),cancellable=true)
    private void styx$hand(LivingEntity entity, ItemStack item, ItemDisplayContext view, boolean left, PoseStack stack, MultiBufferSource buffers, Level level, int light, int overlay, int seed, CallbackInfo ci) {
        if(com.xxttcrystal.cube_tale_dimensional_rescue.client.bingtang.MedicalRenderer.third(entity,item,view,left,stack,buffers,light)) { ci.cancel(); return; }
        if(Styx.renderHand(entity,item,view,left,stack,buffers,light))ci.cancel();
    }
}
