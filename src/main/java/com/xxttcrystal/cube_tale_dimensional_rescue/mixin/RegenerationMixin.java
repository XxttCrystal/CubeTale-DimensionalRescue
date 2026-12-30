package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.Bingtang;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.world.effect.RegenerationMobEffect")
abstract class RegenerationMixin {
    @Redirect(method = "applyEffectTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V"))
    private void rescue$attributedPulse(LivingEntity target, float amount) {
        Bingtang.regeneration(target, amount);
    }
}
