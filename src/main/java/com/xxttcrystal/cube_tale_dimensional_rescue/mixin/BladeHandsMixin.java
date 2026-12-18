package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.DragonPose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class BladeHandsMixin {
    @Inject(method="render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",at=@At("HEAD"),cancellable=true)
    private void rescue$hands(PoseStack pose,MultiBufferSource buffers,int light,LivingEntity entity,float walk,float amount,float partial,float age,float yaw,float pitch,CallbackInfo ci){
        if (DragonPose.hands(entity,pose,buffers,light,partial,yaw,pitch)
                || BladeScene.hands(entity,pose,buffers,light,partial)) ci.cancel();
    }
}
