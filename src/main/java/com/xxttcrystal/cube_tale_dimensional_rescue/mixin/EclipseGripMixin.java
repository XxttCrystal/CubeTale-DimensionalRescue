package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.EclipseRenderer;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.EclipseSwing;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Move the sleeve with the hand so the shaft clears the player's shoulder. */
@Mixin(PlayerModel.class)
abstract class EclipseGripMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("RETURN"))
    private void rescue$eclipseGrip(LivingEntity entity, float step, float amplitude, float age, float head,
                                     float pitch, CallbackInfo ci) {
        if (!(entity instanceof Player p)) return;
        var model = (PlayerModel<?>)(Object)this;
        float right = EclipseRenderer.armAngle(p, HumanoidArm.RIGHT);
        float left = EclipseRenderer.armAngle(p, HumanoidArm.LEFT);
        model.rightArm.zRot += right;
        model.rightSleeve.zRot += right;
        model.leftArm.zRot -= left;
        model.leftSleeve.zRot -= left;
        EclipseSwing.pose(p,model,age);
    }
}
