package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.one36.TenthSlot;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(CreativeModeInventoryScreen.class)
abstract class ExtraCreativeScreenMixin {
    @ModifyArgs(method = "selectTab", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$SlotWrapper;<init>(Lnet/minecraft/world/inventory/Slot;III)V"))
    private void one36$move(Args args) {
        Slot slot = args.get(0);
        if (slot instanceof TenthSlot.Extra) {
            args.set(2, TenthSlot.CREATIVE_X);
            args.set(3, TenthSlot.CREATIVE_Y);
        }
    }
}
