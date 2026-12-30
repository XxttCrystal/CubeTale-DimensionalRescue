package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import net.combat_roll.internals.RollManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value=RollManager.class,remap=false)
public interface RollStockAccess {
    @Accessor("maxRolls") int rescue$max();
    @Accessor("availableRolls") void rescue$available(int value);
    @Accessor("currentCooldownProgress") void rescue$progress(float value);
}
