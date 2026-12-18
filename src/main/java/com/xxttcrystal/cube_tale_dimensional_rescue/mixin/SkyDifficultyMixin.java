package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class SkyDifficultyMixin {
    @Inject(method="getCurrentDifficultyAt",at=@At("HEAD"),cancellable=true)
    private void rescue$maxLocal(BlockPos pos, CallbackInfoReturnable<DifficultyInstance> cir) {
        Level level = (Level)(Object)this;
        if (SkyWorld.active(level) && SkyLayout.outer(SkyLayout.at(pos)))
            cir.setReturnValue(new DifficultyInstance(level.getDifficulty(),1512000L,3600000L,1f));
    }
}
