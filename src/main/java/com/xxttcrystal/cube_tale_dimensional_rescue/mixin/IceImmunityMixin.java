package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.IceCounters;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.FrostGuard;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IcePassives;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class IceImmunityMixin {
    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"))
    private void rescue$added(MobEffectInstance incoming, Entity source, CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof FrostGuard guard && !guard.level().isClientSide && guard.hasEffect(incoming.getEffect()))
            IceCounters.guardEffect(guard, guard.getEffect(incoming.getEffect()), true);
        if ((Object)this instanceof ServerPlayer player) {
            var current = player.getEffect(incoming.getEffect());
            if (current != null) IceCounters.applied(player, current);
        }
    }

    @Inject(method = "forceAddEffect", at = @At("RETURN"))
    private void rescue$replaced(MobEffectInstance incoming, Entity source, CallbackInfo ci) {
        if ((Object)this instanceof FrostGuard guard && !guard.level().isClientSide && guard.getEffect(incoming.getEffect()) == incoming)
            IceCounters.guardEffect(guard, incoming, true);
        if ((Object)this instanceof ServerPlayer player && player.getEffect(incoming.getEffect()) == incoming)
            IceCounters.applied(player, incoming);
    }

    @Inject(method = "onEffectRemoved", at = @At("TAIL"))
    private void rescue$removed(MobEffectInstance effect, CallbackInfo ci) {
        if ((Object)this instanceof FrostGuard guard && !guard.level().isClientSide) IceCounters.guardEffect(guard, effect, false);
        if ((Object)this instanceof ServerPlayer player) IceCounters.removed(player, effect);
    }

    @Inject(method = "tickEffects", at = @At("TAIL"))
    private void rescue$dynamicCounters(CallbackInfo ci) {
        if ((Object)this instanceof FrostGuard guard && !guard.level().isClientSide)
            for (var effect : guard.getActiveEffects()) IceCounters.guardEffect(guard, effect, true);
        if ((Object)this instanceof ServerPlayer player) IceCounters.tick(player);
    }

    @Inject(method = "canFreeze", at = @At("HEAD"), cancellable = true)
    private void rescue$iceImmunity(CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof Player player && IcePassives.active(player)) cir.setReturnValue(false);
    }
}
