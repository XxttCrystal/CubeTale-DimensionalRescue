package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.item.SpellText;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SpellText.class, remap = false)
abstract class PoltergeistTextMixin {
    @Inject(method = "mana(Lcom/xxttcrystal/cube_tale_magic_lib/api/spell/Spell;Lcom/xxttcrystal/cube_tale_magic_lib/item/SpellText$Scale;I)Lnet/minecraft/network/chat/MutableComponent;",
            at = @At("HEAD"), cancellable = true)
    private static void one36$perSecond(Spell spell, SpellText.Scale scale, int level, CallbackInfoReturnable<MutableComponent> result) {
        if (spell instanceof com.xxttcrystal.cube_tale_dimensional_rescue.one36.Poltergeist)
            result.setReturnValue(Component.translatable("one36.cube_tale_dimensional_rescue.per_second",
                    SpellText.number(spell.properties().manaCost() * scale.mana())));
    }
}
