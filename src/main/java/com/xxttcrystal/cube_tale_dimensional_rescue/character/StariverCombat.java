package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent;
import com.xxttcrystal.cube_tale_magic_lib.combat.CombatPipeline;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class StariverCombat {
    private StariverCombat() {}

    public static void melee(DamageTransformEvent event) {
        var source = event.getOriginalSource();
        if (!(source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)) || !(event.getAmount() > 0)
                || !(source.getDirectEntity() instanceof LivingEntity attacker) || source.getEntity() != attacker
                || !CombatPipeline.isDirectAttack(event.getEntity(), source)) return;
        var weapon = attacker.getMainHandItem();
        boolean spear = weapon.is(RescueItems.STORM_SPEAR), sword = weapon.is(RescueItems.GALE_SWORD), axe = weapon.is(RescueItems.EARTH_AXE);
        if (sword || axe) event.setDamage(DamageHelper.retype(event.getEntity(), event.getSource(), ModDamageTypes.PHYSICAL,
                DamageBranches.PHYSICAL.getKey()), event.getAmount());
        var weaponType = spear ? ModDamageTypes.LIGHTNING : sword ? ModDamageTypes.WIND : ModDamageTypes.EARTH;
        var weaponBranch = spear ? DamageBranches.LIGHTNING : sword ? DamageBranches.WIND : DamageBranches.EARTH;
        float fixed = spear ? 2 : sword ? 2.5F : axe ? 3 : 0;
        if (fixed > 0) event.addMeleeDamage(DamageHelper.retype(event.getEntity(), source, weaponType, weaponBranch.getKey()), fixed);

        // The weapon owns its element. Stariver adds a separate non-elemental melee component.
        if (!(attacker instanceof ServerPlayer player) || !StariverPassives.isStariver(player)) return;
        float amount = AttributeMath.amount(player.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.15 * ModAttributes.value(player, "spell_power"));
        if (amount == 0) return;
        event.addMeleeDamage(DamageHelper.retype(event.getEntity(), source, ModDamageTypes.MAGIC,
                DamageBranches.MAGIC.getKey()), amount);
    }
}
