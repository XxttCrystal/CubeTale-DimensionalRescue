package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Combat searches have a minimum detection radius even at zero visibility. Skip before ranking. */
@Mixin(TargetingConditions.class)
abstract class VeilTargetingMixin {
    @Shadow @Final private boolean isCombat;

    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void rescue$combatSearch(LivingEntity observer, LivingEntity candidate, CallbackInfoReturnable<Boolean> ci) {
        if (isCombat && observer instanceof Mob && candidate instanceof Player && !TargetSelector.canLock(observer, candidate))
            ci.setReturnValue(false);
    }
}
