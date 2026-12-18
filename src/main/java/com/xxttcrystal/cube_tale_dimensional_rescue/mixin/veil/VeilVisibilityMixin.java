package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Visual visibility follows team settings. Server lock eligibility is handled separately by VeilTargets. */
@Mixin(Entity.class)
abstract class VeilVisibilityMixin {
    @Inject(method="isInvisible",at=@At("HEAD"),cancellable=true)
    private void rescue$localVisibility(CallbackInfoReturnable<Boolean> ci) {
        if ((Object)this instanceof Player p && p.level().isClientSide()
                && WhitePassives.hidden(Minecraft.getInstance().player,p)) ci.setReturnValue(true);
    }

    @Inject(method="isInvisibleTo",at=@At("HEAD"),cancellable=true)
    private void rescue$visibleTo(Player viewer,CallbackInfoReturnable<Boolean> ci) {
        if ((Object)this instanceof Player p && p.level().isClientSide()
                && WhitePassives.hidden(viewer,p)) ci.setReturnValue(true);
    }
}
