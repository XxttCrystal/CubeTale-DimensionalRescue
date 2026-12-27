package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.one36.TenthSlot;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ExtraCreativePacketMixin {
    @ModifyConstant(method = "handleSetCreativeModeSlot", constant = @Constant(intValue = 45))
    private int one36$extraSlot(int vanillaMax) {
        var player = ((ServerGamePacketListenerImpl)(Object)this).getPlayer();
        var slots = player.inventoryMenu.slots;
        int index = vanillaMax + 1;
        return index < slots.size() && slots.get(index) instanceof TenthSlot.Extra slot && slot.mayPickup(player)
                ? index : vanillaMax;
    }
}
