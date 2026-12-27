package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.one36.TenthSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryMenu.class)
abstract class ExtraMenuMixin extends AbstractContainerMenu {
    private ExtraMenuMixin() { super(null, 0); }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void one36$add(Inventory inventory, boolean active, Player owner, CallbackInfo ci) {
        // Stable menu indices on both sides, even before the character arrives from the server.
        addSlot(new TenthSlot.Extra(owner));
    }
}
