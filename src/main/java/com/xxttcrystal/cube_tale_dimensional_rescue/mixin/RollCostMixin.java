package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xxttcrystal.cube_tale_dimensional_rescue.roll.RollCost;
import net.combat_roll.network.ServerNetwork;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ServerNetwork.class, remap = false)
abstract class RollCostMixin {
    // Only the accepted server roll pays this cost. Measure the actual delta, including vanilla's cap.
    @WrapOperation(method = "lambda$handleRollPublish$3", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V"))
    private static void rescue$charge(ServerPlayer player, float cost, Operation<Void> charge) {
        var food = player.getFoodData();
        float before = food.getExhaustionLevel();
        charge.call(player, cost);
        ((RollCost) food).rescue$recordRoll(Math.max(0, food.getExhaustionLevel() - before));
    }
}
