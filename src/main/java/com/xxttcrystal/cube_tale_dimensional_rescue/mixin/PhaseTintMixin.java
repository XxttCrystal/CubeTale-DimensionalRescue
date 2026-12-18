package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.PhaseSky;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
abstract class PhaseTintMixin {
    @Inject(method="calculateBlockTint",at=@At("HEAD"),cancellable=true)
    private void rescue$plants(BlockPos pos, ColorResolver resolver, CallbackInfoReturnable<Integer> ci) {
        if (resolver!=BiomeColors.GRASS_COLOR_RESOLVER && resolver!=BiomeColors.FOLIAGE_COLOR_RESOLVER) return;
        if (!PhaseSky.active()) return;
        switch (SkyLayout.at(pos)) {
            case ICE -> ci.setReturnValue(0x69caff);
            case FIRE -> ci.setReturnValue(0xff5935);
            default -> {}
        }
    }
}
