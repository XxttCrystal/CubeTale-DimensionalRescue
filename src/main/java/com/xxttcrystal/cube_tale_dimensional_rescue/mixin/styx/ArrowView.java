package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.styx;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.Styx;

@Mixin(value=ArrowRenderer.class,remap=false)
abstract class ArrowView {
    @Inject(method="render(Lnet/minecraft/world/entity/projectile/AbstractArrow;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",at=@At("HEAD"),cancellable=true)
    private void styx$flight(AbstractArrow arrow, float yaw,float partial, PoseStack stack,MultiBufferSource buffers,int light,CallbackInfo ci){
        if(Styx.renderProjectile(arrow,partial,stack,buffers,light))ci.cancel();
    }
}
