package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.Maofei;
import com.xxttcrystal.cube_tale_magic_lib.effect.BleedingEffect;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Keep the library bleed state, snapshot and pulse timing. Only Vigil uses a hidden self-bleed.
@Mixin(value = BleedingEffect.class, remap = false)
abstract class MaofeiBleedingMixin {
    @Redirect(method = "apply", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean rescue$vigilBleed(LivingEntity target, MobEffectInstance effect, Entity owner) {
        if (target == owner && target instanceof ServerPlayer p && Maofei.owner(p))
            effect = new MobEffectInstance(effect.getEffect(), effect.getDuration(), 0, false, false, true);
        return target.addEffect(effect, owner);
    }

    @Redirect(method = "applyEffectTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
    private int rescue$vigilPulse(ServerLevel level, ParticleOptions particle, double x, double y, double z, int count,
                                  double dx, double dy, double dz, double speed, LivingEntity target, int amplifier) {
        var bleed = target.getEffect(BleedingEffect.EFFECT);
        if (bleed != null && !bleed.isVisible() && target instanceof ServerPlayer p && Maofei.owner(p))
            particle = ParticleTypes.SMALL_FLAME;
        return level.sendParticles(particle, x, y, z, count, dx, dy, dz, speed);
    }
}
