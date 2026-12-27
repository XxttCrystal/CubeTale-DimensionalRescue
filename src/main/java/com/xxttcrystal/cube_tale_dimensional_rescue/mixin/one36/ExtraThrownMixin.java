package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.one36.TenthSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Inventory.class)
abstract class ExtraThrownMixin {
    // A thrown trident is removed by identity from the player's inventory, not via setItemInHand.
    @Inject(method = "removeItem(Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private void one36$remove(ItemStack item, CallbackInfo ci) {
        var player = ((Inventory)(Object)this).player;
        if (TenthSlot.projected(player) && TenthSlot.stack(player) == item) {
            TenthSlot.set(player, ItemStack.EMPTY);
            ci.cancel();
        }
    }
}
