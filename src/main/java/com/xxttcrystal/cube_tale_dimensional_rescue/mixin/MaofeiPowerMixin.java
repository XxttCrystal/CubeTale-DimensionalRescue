package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.Collection;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A synced, transient marker keeps the original base and all equipment modifiers intact. */
@Mixin(AttributeInstance.class)
abstract class MaofeiPowerMixin {
    @Unique private static final ResourceLocation MAOFEI_LOCK =
            ResourceLocation.fromNamespaceAndPath("cube_tale_dimensional_rescue", "maofei_power_lock");

    @Unique private static final ResourceLocation MAOFEI_WARD =
            ResourceLocation.fromNamespaceAndPath("cube_tale_dimensional_rescue", "maofei_ward");
    // The first modifier of the Embers form is the deliberate maximum-health cost.
    @Unique private static final ResourceLocation EMBERS_COST =
            ResourceLocation.fromNamespaceAndPath("cube_tale_magic_lib", "player_form/0");

    @ModifyExpressionValue(method = "calculateValue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/attributes/AttributeInstance;getModifiersOrEmpty(Lnet/minecraft/world/entity/ai/attributes/AttributeModifier$Operation;)Ljava/util/Collection;"))
    private Collection<AttributeModifier> maofei$ward(Collection<AttributeModifier> values) {
        if (values.isEmpty() || !((AttributeInstance)(Object)this).hasModifier(MAOFEI_WARD)) return values;
        return values.stream().filter(m -> m.amount() >= 0 || m.id().equals(EMBERS_COST)).toList();
    }

    @Inject(method = "calculateValue", at = @At("HEAD"), cancellable = true)
    private void maofei$useDefault(CallbackInfoReturnable<Double> result) {
        var instance = (AttributeInstance)(Object)this;
        if (instance.hasModifier(MAOFEI_LOCK)) result.setReturnValue(instance.getAttribute().value().getDefaultValue());
    }
}
