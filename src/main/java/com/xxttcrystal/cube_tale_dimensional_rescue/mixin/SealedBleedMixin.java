package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="team.creative.playerrevive.cap.Bleeding",remap=false)
abstract class SealedBleedMixin {
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void rescue$suspendBleeding(Player player,CallbackInfo ci) {
        if(player instanceof ServerPlayer p && Rebirth.sealed(p)) ci.cancel();
    }
}
