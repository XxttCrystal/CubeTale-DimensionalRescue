package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class SealedEffectsMixin {
    @Inject(method="tickEffects",at=@At("HEAD"),cancellable=true)
    private void rescue$suspendEffects(CallbackInfo ci) {
        if((Object)this instanceof ServerPlayer p && Rebirth.sealed(p)) ci.cancel();
    }
}
