package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.medical.Medicine;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=Vitality.class,remap=false)
abstract class MedicalVitalityMixin {
    @Inject(method="setAbsorption",at=@At("HEAD"))
    private static void rescue$medicalShare(LivingEntity actor,float amount,CallbackInfo ci) {
        if(actor instanceof ServerPlayer p) Medicine.loss(p,p.getAbsorptionAmount()-amount);
    }
}
