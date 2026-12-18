package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.xxttcrystal.cube_tale_dimensional_rescue.white.VeilParticles;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
abstract class VeilPacketMixin {
    @Inject(method="sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z",
            at=@At("HEAD"),cancellable=true)
    private void rescue$recipient(ServerPlayer viewer,boolean force,double x,double y,double z,
                                  Packet<?> packet,CallbackInfoReturnable<Boolean> ci) {
        if (WhitePassives.hidden(viewer,VeilParticles.source())) ci.setReturnValue(false);
    }
}
