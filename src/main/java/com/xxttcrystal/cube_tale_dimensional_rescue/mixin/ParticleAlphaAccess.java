package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Particle.class)
public interface ParticleAlphaAccess {
    @Invoker("setAlpha")
    void rescue$setAlpha(float alpha);
}
