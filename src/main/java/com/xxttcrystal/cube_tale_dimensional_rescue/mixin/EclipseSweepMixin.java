package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class EclipseSweepMixin {
    // In 1.21.1 this method only emits SWEEP_ATTACK. Damage and sound live in Player.attack.
    @Inject(method="sweepAttack",at=@At("HEAD"),cancellable=true)
    private void rescue$eclipseEdge(CallbackInfo callback) {
        if (((Player)(Object)this).getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE)) callback.cancel();
    }
}
