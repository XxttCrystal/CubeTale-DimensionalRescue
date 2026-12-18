package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.VeilParticles;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import net.minecraft.client.particle.TrackingEmitter;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(TrackingEmitter.class)
abstract class VeilEmitterMixin {
    @Shadow @Final private Entity entity;
    @WrapMethod(method="tick")
    private void rescue$emitter(Operation<Void> original) {
        if (entity instanceof Player p) VeilParticles.from(p,original::call);
        else original.call();
    }
}
