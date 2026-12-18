package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IceCounters;
import com.xxttcrystal.cube_tale_magic_lib.effect.ExtremeSlowness;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Core excludes Extreme Slowness from FOV. Exclude its paired inverse from that same calculation. */
@Mixin(value = AbstractClientPlayer.class, priority = 1100)
abstract class IceFovMixin {
    @ModifyExpressionValue(method = "getFieldOfViewModifier", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double rescue$counterFov(double speed) {
        var movement = ((AbstractClientPlayer)(Object)this).getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement == null || !movement.hasModifier(ExtremeSlowness.ID)) return speed;
        var pair = movement.getModifier(IceCounters.id(ExtremeSlowness.ID));
        return pair == null ? speed : speed / (1 + pair.amount());
    }
}
