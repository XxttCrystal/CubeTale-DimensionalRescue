package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class SunBurnMixin {
    @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
    private void rescue$preventSunBurn(CallbackInfoReturnable<Boolean> callback) {
        if ((Object) this instanceof Enemy) callback.setReturnValue(false);
    }
}
