package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IcePassives;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class IceMiningMixin {
    // Vanilla applies mining fatigue directly, separate from its attack speed modifier.
    @WrapOperation(method = "getDigSpeed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean rescue$fatigue(Player player, Holder<MobEffect> effect, Operation<Boolean> original) {
        return original.call(player, effect) && !(effect.is(MobEffects.DIG_SLOWDOWN) && IcePassives.active(player));
    }
}
