package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IceCounters;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AttributeInstance.class)
abstract class IceMultiplierMixin {
    @WrapOperation(method = "calculateValue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/attributes/AttributeModifier;amount()D", ordinal = 2))
    private double rescue$zeroFactor(AttributeModifier modifier, Operation<Double> original) {
        double amount = original.call(modifier);
        if (amount != -1) return amount;
        var counter = ((AttributeInstance)(Object)this).getModifier(IceCounters.id(modifier.id()));
        return counter != null && counter.operation() == modifier.operation() && counter.amount() == 0 ? 0 : amount;
    }
}
