package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.MaofeiAsh;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class MaofeiHealthMixin {
    @Shadow @Final private static EntityDataAccessor<Float> DATA_HEALTH_ID;

    @Inject(method = "onSyncedDataUpdated", at = @At("TAIL"))
    private void rescue$redHealth(EntityDataAccessor<?> key, CallbackInfo ci) {
        if (key.equals(DATA_HEALTH_ID) && (Object)this instanceof ServerPlayer p) MaofeiAsh.changed(p);
    }
}
