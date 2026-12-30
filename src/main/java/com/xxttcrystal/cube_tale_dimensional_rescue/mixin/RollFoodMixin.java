package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.xxttcrystal.cube_tale_dimensional_rescue.roll.RollCost;
import com.xxttcrystal.cube_tale_magic_lib.combat.CombatRollProtection;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FoodData.class)
abstract class RollFoodMixin implements RollCost {
    @org.spongepowered.asm.mixin.injection.Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void rescue$pauseHunger(Player player, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (player instanceof net.minecraft.server.level.ServerPlayer p
                && com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.sealed(p)) ci.cancel();
    }

    @Shadow private float exhaustionLevel;
    @Unique private float rescue$rollPaid;

    @Override public void rescue$recordRoll(float paid) {
        rescue$rollPaid = paid;
    }

    @Override public void rescue$refundRoll() {
        if (rescue$rollPaid > 0) {
            exhaustionLevel = Math.max(0, exhaustionLevel - rescue$rollPaid);
            rescue$rollPaid = 0;
        }
    }

    // Only discount the refundable portion in the > 4 check. The subsequent subtraction
    // still reads the full balance, so unrelated hunger and regeneration proceed normally.
    @ModifyExpressionValue(method = "tick", at = @At(value = "FIELD", ordinal = 0,
            target = "Lnet/minecraft/world/food/FoodData;exhaustionLevel:F"))
    private float rescue$pendingExhaustion(float total, Player player) {
        if (rescue$rollPaid > 0 && CombatRollProtection.remaining(player) == 0) rescue$rollPaid = 0;
        return total - rescue$rollPaid;
    }
}
