package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.LanmaoSkills;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Present the same gate in the wheel, toolbar and range previews. Server casts still validate the resource. */
@Mixin(value = ActiveSpellSlots.Entry.class, remap = false)
abstract class MelodySlotMixin {
    @Inject(method = "canCast", at = @At("RETURN"), cancellable = true)
    private void rescue$available(Player player, Spell spell, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() || !player.level().isClientSide() || !Lanmao.owner(player)) return;
        var slot = (ActiveSpellSlots.Entry)(Object)this;
        if (slot.characterSkill()) {
            boolean next = ClientSpellState.chainFor(spell.id()).filter(c -> c.id().equals(spell.id())).isPresent();
            if (!LanmaoSkills.affordable(player, spell, next)) result.setReturnValue(false);
        } else if (spell.manaCost(player, slot.level(player, spell), 0) > 0 || spell.spendRemainingMana()) {
            result.setReturnValue(false);
        }
    }
}
