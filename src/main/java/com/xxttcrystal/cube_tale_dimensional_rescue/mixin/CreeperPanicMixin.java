package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.monster.MonsterVariants;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Creeper.class)
abstract class CreeperPanicMixin {
    @ModifyVariable(method = "setSwellDir", at = @At("HEAD"), argsOnly = true)
    private int rescue$stopAutomaticSwell(int direction) {
        return direction > 0 && MonsterVariants.blocksSwell((Creeper) (Object) this) ? -1 : direction;
    }
}
