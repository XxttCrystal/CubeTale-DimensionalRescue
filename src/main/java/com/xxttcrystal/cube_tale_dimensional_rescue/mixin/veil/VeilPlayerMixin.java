package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.VeilParticles;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Player.class)
abstract class VeilPlayerMixin {
    @WrapMethod(method="tick")
    private void rescue$playerParticles(Operation<Void> original) {
        // Client player ticks include effects, sprint dust, bubbles and item use.
        Player p=(Player)(Object)this;
        if (p.level().isClientSide()) VeilParticles.from(p,original::call);
        else original.call();
    }

    @WrapMethod(method="handleEntityEvent")
    private void rescue$eventParticles(byte event,Operation<Void> original) {
        VeilParticles.from((Player)(Object)this,()->original.call(event));
    }
}
