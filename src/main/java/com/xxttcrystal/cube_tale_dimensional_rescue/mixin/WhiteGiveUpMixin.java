package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leave bleed-out, assisted revival and the ordinary death event untouched. */
@Pseudo
@Mixin(targets = "team.creative.playerrevive.packet.GiveUpPacket", remap = false)
abstract class WhiteGiveUpMixin {
    @Inject(method = "executeServer", at = @At(value = "INVOKE",
            target = "Lteam/creative/playerrevive/server/PlayerReviveServer;kill(Lnet/minecraft/world/entity/player/Player;)V"),
            cancellable = true)
    private void whiteMage$giveUp(ServerPlayer player, CallbackInfo ci) {
        if (WhitePassives.giveUp(player)) ci.cancel();
    }
}
