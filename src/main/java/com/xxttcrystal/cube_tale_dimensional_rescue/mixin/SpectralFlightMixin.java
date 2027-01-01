package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Player.tick resets noPhysics every tick. Apply only to a flying ghost on both logical sides. */
@Mixin(Player.class)
abstract class SpectralFlightMixin {
    @Inject(method="tick", at=@At(value="FIELD",target="Lnet/minecraft/world/entity/player/Player;noPhysics:Z",
            opcode=org.objectweb.asm.Opcodes.PUTFIELD,shift=At.Shift.AFTER,ordinal=0))
    private void rescue$phase(CallbackInfo ci) {
        Player p = (Player)(Object)this;
        if (Fun10156.phased(p)) {
            p.noPhysics = true;
            p.setOnGround(false);
        }
    }
}
