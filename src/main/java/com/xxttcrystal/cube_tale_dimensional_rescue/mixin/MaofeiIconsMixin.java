package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellIcons;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SpellIcons.class, remap = false)
abstract class MaofeiIconsMixin {
    @Inject(method = "resolve", at = @At("HEAD"), cancellable = true)
    private static void rescue$vanillaItem(Spell spell, CallbackInfoReturnable<ResourceLocation> result) {
        var id = spell.id();
        if (id == null || !DimensionalRescue.MOD_ID.equals(id.getNamespace())) return;
        String item = switch (id.getPath()) {
            case "candle_vigil" -> "lantern";
            case "share_candle" -> "candle";
            case "flying_flame" -> "fire_charge";
            case "pass_lantern" -> "glowstone_dust";
            case "flame_slash" -> "golden_sword";
            case "fire_rain" -> "blaze_powder";
            case "return_to_ash" -> "magma_cream";
            default -> null;
        };
        if (item != null) result.setReturnValue(ResourceLocation.withDefaultNamespace("textures/item/" + item + ".png"));
    }
}
