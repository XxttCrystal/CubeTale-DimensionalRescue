package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.VeilParticles;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import net.combat_roll.client.RollEffect;
import net.minecraft.world.phys.Vec3;

@Mixin(value=RollEffect.class,remap=false)
abstract class VeilRollMixin {
    @WrapMethod(method="playVisuals")
    private static void rescue$roll(RollEffect.Visuals fx,Player p,Vec3 motion,Operation<Void> original) {
        VeilParticles.from(p,()->original.call(fx,p,motion));
    }
}
