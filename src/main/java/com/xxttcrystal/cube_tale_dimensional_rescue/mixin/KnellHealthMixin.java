package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.fun.DeathKnell;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the committed health field, including direct health loss. Heals and absorption are not echoes. */
@Mixin(LivingEntity.class)
abstract class KnellHealthMixin {
    @Shadow @Final private static EntityDataAccessor<Float> DATA_HEALTH_ID;
    @Unique private float rescue$lastHealth;

    @Inject(method="onSyncedDataUpdated", at=@At("HEAD"))
    private void rescue$healthLoss(EntityDataAccessor<?> key, CallbackInfo ci) {
        if (!DATA_HEALTH_ID.equals(key)) return;
        LivingEntity entity = (LivingEntity)(Object)this;
        float before = rescue$lastHealth;
        rescue$lastHealth = entity.getHealth();
        if (rescue$lastHealth < before && entity.level() instanceof net.minecraft.server.level.ServerLevel level
                && level.getEntity(entity.getId())==entity)
            DeathKnell.track(entity,before - rescue$lastHealth);
    }
}
