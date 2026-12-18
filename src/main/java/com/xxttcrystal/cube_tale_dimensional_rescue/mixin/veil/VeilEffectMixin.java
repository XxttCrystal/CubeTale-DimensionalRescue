package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.VeilParticles;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(LivingEntity.class)
abstract class VeilEffectMixin {
    // Server-emitted effect particles include paralysis, bleeding and extreme slowness.
    @WrapMethod(method="tickEffects")
    private void rescue$effects(Operation<Void> original) {
        if ((Object)this instanceof Player p) VeilParticles.from(p,original::call);
        else original.call();
    }

    @WrapMethod(method="checkFallDamage")
    private void rescue$landing(double distance,boolean grounded,BlockState state,BlockPos pos,Operation<Void> original) {
        if (grounded && distance>0 && (Object)this instanceof Player p)
            VeilParticles.from(p,()->original.call(distance,true,state,pos));
        else original.call(distance,grounded,state,pos);
    }
}
