package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IcePassives;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = LivingEntity.class, priority = 900)
abstract class IceTotemMixin {
    @WrapMethod(method = "checkTotemDeathProtection")
    private boolean rescue$frostTotem(DamageSource source, Operation<Boolean> vanilla) {
        if ((Object)this instanceof ServerPlayer player && IcePassives.protectWithTotem(player, source)) return true;
        return vanilla.call(source);
    }
}
