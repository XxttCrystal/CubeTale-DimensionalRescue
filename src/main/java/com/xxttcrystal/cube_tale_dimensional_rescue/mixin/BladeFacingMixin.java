package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
abstract class BladeFacingMixin {
    // Vanilla turns the body towards the walk direction. Compensate only
    // on this render stack, leaving movement, camera and network yaw alone.
    @Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("HEAD"))
    private void rescue$faceForward(AbstractClientPlayer player, PoseStack pose, float age,
                                    float bodyYaw, float partial, float scale, CallbackInfo ci) {
        if (BladeScene.dancing(player, partial)) {
            float forward = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot);
            pose.mulPose(Axis.YP.rotationDegrees(bodyYaw - forward));
        }
    }
}
