package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class EclipseSweepMixin {
    @WrapMethod(method="attack")
    private void rescue$oneSwing(Entity target, Operation<Void> original) {
        if ((Object)this instanceof ServerPlayer p) Fun10156.action(p,() -> original.call(target));
        else original.call(target);
    }

    // In 1.21.1 this method only emits SWEEP_ATTACK. Damage and sound live in Player.attack.
    @Inject(method="sweepAttack",at=@At("HEAD"),cancellable=true)
    private void rescue$eclipseEdge(CallbackInfo callback) {
        if (((Player)(Object)this).getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE)) callback.cancel();
    }
}
