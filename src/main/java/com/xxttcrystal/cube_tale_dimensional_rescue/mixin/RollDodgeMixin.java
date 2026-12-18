package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xxttcrystal.cube_tale_dimensional_rescue.roll.RollCost;
import com.xxttcrystal.cube_tale_dimensional_rescue.roll.RollDodge;
import com.xxttcrystal.cube_tale_magic_lib.combat.CombatRollProtection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Combat Roll 2.0.6 cancels LivingEntity.hurt at HEAD before NeoForge's incoming-damage event.
// ServerPlayer and Player have already checked spawn protection, creative immunity and PvP.
@Mixin(value = LivingEntity.class, priority = 900)
abstract class RollDodgeMixin {
    @Dynamic("Combat Roll's LivingEntityInvulnerable")
    @Accessor(value = "invulnerableTicks", remap = false) protected abstract int rescue$rollTicks();

    @WrapMethod(method = "hurt")
    private boolean rescue$onDodge(DamageSource source, float amount, Operation<Boolean> hurt) {
        boolean protectedByRoll = amount > 0 && rescue$rollTicks() > 0;
        boolean hit = hurt.call(source, amount);
        if (!hit && protectedByRoll && (Object) this instanceof ServerPlayer player
                && CombatRollProtection.remaining(player) > 0) {
            ((RollCost) player.getFoodData()).rescue$refundRoll();
            RollDodge.send(player);
        }
        return hit;
    }
}
