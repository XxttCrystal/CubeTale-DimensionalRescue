package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface EquipmentRefreshAccess {
    @Invoker("detectEquipmentUpdates") void rescue$refreshEquipment();
}
