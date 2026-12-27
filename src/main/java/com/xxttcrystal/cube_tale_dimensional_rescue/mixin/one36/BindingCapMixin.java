package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AttributeInstance.class)
abstract class BindingCapMixin {
    @Unique private static final ResourceLocation ONE36_CAP =
            ResourceLocation.fromNamespaceAndPath("cube_tale_dimensional_rescue", "binding_mana_cap");

    // Only the max_mana instance carries this transient marker. Equipment can change underneath it.
    @Inject(method = "calculateValue", at = @At("HEAD"), cancellable = true)
    private void one36$cap(CallbackInfoReturnable<Double> result) {
        if (((AttributeInstance)(Object)this).hasModifier(ONE36_CAP)) result.setReturnValue(1D);
    }
}
