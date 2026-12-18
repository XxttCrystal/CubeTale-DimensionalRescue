package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.styx;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.Styx;

@Mixin(value=AbstractArrow.class, remap=false)
abstract class FlightParticles {
    // Only the vanilla critical-hit sprites emitted in flight. Never alter the critical flag.
    @WrapWithCondition(method="tick", at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean styx$skipCrit(Level level,ParticleOptions type,double x,double y,double z,double dx,double dy,double dz){
        return type!=ParticleTypes.CRIT || !level.isClientSide() || !Styx.classify((AbstractArrow)(Object)this);
    }
}
