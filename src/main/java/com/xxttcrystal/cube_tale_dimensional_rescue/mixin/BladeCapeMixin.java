package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CapeLayer.class)
abstract class BladeCapeMixin {
    // CapeLayer only pushes when a visible cape is actually being drawn.
    // Move its hinge into the animated jacket's frame before vanilla applies
    // the back offset, cloth swing and chest equipment adjustment.
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void rescue$attachCape(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                   float walk, float amount, float partial, float age, float yaw, float pitch, CallbackInfo ci) {
        if (BladeScene.posing(player)) {
            ((CapeLayer)(Object)this).getParentModel().body.translateAndRotate(pose);
        }
    }
}
