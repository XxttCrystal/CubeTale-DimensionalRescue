package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
abstract class SelectionFoodMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void rescue$pauseHunger(Player player, CallbackInfo callback) {
        if (CharacterSelection.locked(player)) callback.cancel();
    }
}
