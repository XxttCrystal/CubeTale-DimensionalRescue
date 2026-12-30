package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IcePassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Maofei;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.MaofeiAsh;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageClassification;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = LivingEntity.class, priority = 1100)
abstract class IceTotemMixin {
    @WrapMethod(method = "checkTotemDeathProtection")
    private boolean rescue$frostTotem(DamageSource source, Operation<Boolean> vanilla) {
        // Let the vanilla survival study observe only a real vanilla totem.
        if (vanilla.call(source)) return true;
        if (!((Object)this instanceof ServerPlayer player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || DamageClassification.usesForcedDamageRules(source) || PlayerRescue.downed(player)) return false;
        // Vitality also probes vanilla totems before entering critical health.
        boolean lethal = player.getHealth() <= 0 || Vitality.getCriticalCapacity(player) <= 0;
        return lethal && Maofei.rescue(player) || IcePassives.protectWithTotem(player, source)
                || lethal && MaofeiAsh.rescue(player);
    }
}
