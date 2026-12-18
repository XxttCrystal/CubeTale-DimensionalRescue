package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.monster.PearlAttack;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownEnderpearl.class)
abstract class PursuitPearlMixin {
    @Inject(method = "onHit", at = @At("HEAD"), cancellable = true)
    private void rescue$safePursuitLanding(HitResult hit, CallbackInfo callback) {
        ThrownEnderpearl pearl = (ThrownEnderpearl) (Object) this;
        if (PearlAttack.handles(pearl)) {
            PearlAttack.impact(pearl, hit);
            callback.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void rescue$expirePursuitPearl(CallbackInfo callback) {
        ThrownEnderpearl pearl = (ThrownEnderpearl) (Object) this;
        PearlAttack.expire(pearl);
        if (pearl.isRemoved()) callback.cancel();
    }
}
