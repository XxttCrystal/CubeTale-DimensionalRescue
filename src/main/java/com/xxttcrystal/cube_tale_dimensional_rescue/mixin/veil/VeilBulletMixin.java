package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drop guidance only. Vanilla continues to integrate the bullet and handle impacts. */
@Mixin(ShulkerBullet.class)
abstract class VeilBulletMixin {
    @Shadow private Entity finalTarget;
    @Shadow private UUID targetId;

    @Inject(method = "tick", at = @At("HEAD"))
    private void rescue$loseGuidance(CallbackInfo ci) {
        var bullet = (ShulkerBullet)(Object)this;
        if (!(bullet.level() instanceof ServerLevel level) || !(bullet.getOwner() instanceof LivingEntity owner)) return;
        Entity target = finalTarget != null || targetId == null ? finalTarget : level.getEntity(targetId);
        if (target != null && !TargetSelector.canLock(owner, target)) {
            finalTarget = null;
            targetId = null;
        }
    }
}
