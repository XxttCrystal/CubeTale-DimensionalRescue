package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.LanmaoSkills;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.item.SpellText;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SpellText.class, remap = false)
abstract class MelodyTextMixin {
    @Inject(method = "mana(Lcom/xxttcrystal/cube_tale_magic_lib/api/spell/Spell;Lcom/xxttcrystal/cube_tale_magic_lib/item/SpellText$Scale;I)Lnet/minecraft/network/chat/MutableComponent;",
            at = @At("HEAD"), cancellable = true)
    private static void rescue$melody(Spell spell, SpellText.Scale scale, int level, CallbackInfoReturnable<MutableComponent> result) {
        if (spell instanceof com.xxttcrystal.cube_tale_dimensional_rescue.one36.Poltergeist)
            result.setReturnValue(Component.translatable("one36.cube_tale_dimensional_rescue.per_second",
                    SpellText.number(spell.properties().manaCost() * scale.mana())));
        if (scale.viewer() instanceof Player p && Lanmao.owner(p) && LanmaoSkills.ORDER.stream().anyMatch(h -> h.get() == spell))
            result.setReturnValue(LanmaoSkills.cost(p, spell).copy());
    }

    @Inject(method = "element", at = @At("HEAD"), cancellable = true)
    private static void rescue$both(Spell spell, CallbackInfoReturnable<MutableComponent> result) {
        if (spell.characterSkill() && LanmaoSkills.ORDER.stream().anyMatch(h -> h.get() == spell))
            result.setReturnValue(Component.translatable("melody.cube_tale_dimensional_rescue.both"));
    }
}
