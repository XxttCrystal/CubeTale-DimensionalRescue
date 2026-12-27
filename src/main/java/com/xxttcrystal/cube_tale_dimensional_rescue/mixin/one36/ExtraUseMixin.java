package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.one36.TenthSlot;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntity.class)
abstract class ExtraUseMixin {
    @WrapMethod(method = {"updatingUsingItem", "releaseUsingItem", "completeUsingItem", "stopUsingItem"})
    private void one36$scopedUse(Operation<Void> original) {
        if ((Object)this instanceof Player p && TenthSlot.using(p) && !TenthSlot.projected(p))
            TenthSlot.withHand(p, original::call);
        else original.call();
    }
}
