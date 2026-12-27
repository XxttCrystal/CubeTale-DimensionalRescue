package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.one36.TenthSlot;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.syncher.EntityDataAccessor;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LocalPlayer.class)
abstract class ExtraLocalUseMixin {
    @WrapMethod(method = "onSyncedDataUpdated")
    private void one36$start(EntityDataAccessor<?> key, Operation<Void> original) {
        LocalPlayer p = (LocalPlayer)(Object)this;
        if (TenthSlot.using(p)) TenthSlot.withHand(p, () -> original.call(key));
        else original.call(key);
    }
}
