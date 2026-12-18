package com.xxttcrystal.cube_tale_rescue_smoke.mixin;

import com.xxttcrystal.cube_tale_rescue_smoke.CoffinSmoke;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class IceAudioProbe {
    @Inject(method = "playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V", at = @At("HEAD"))
    private void smoke$iceSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume,
                                float pitch, boolean delayed, CallbackInfo ci) {
        if (Boolean.getBoolean("cubetale.iceCoffinOnly")) CoffinSmoke.sound(sound);
    }
}
