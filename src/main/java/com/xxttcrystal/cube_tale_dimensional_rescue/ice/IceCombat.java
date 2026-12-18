package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class IceCombat {
    private IceCombat() {}

    public static double factor(LivingEntity owner) {
        return Math.max(0, ModAttributes.value(owner, "spell_power") * 1.5 * ModAttributes.value(owner, "water_power") - .5);
    }

    public static boolean ally(LivingEntity caster, Entity other) {
        return other instanceof Player member && caster != member && member.level() == caster.level()
                && member.isAlive() && !member.isSpectator() && SpellRelations.isAlly(caster, member)
                && !CharacterSelection.locked(member);
    }

    public static boolean enemy(LivingEntity caster, Entity other) {
        return other instanceof LivingEntity target && target.isAlive() && hostileHit(caster, target);
    }

    // A settled killing blow can still advance the pact. It cannot add further damage to the victim.
    public static boolean hostileHit(LivingEntity caster, LivingEntity target) {
        if (target == caster
                || !target.isAttackable() || target.isSpectator() || target.isInvulnerable()
                || target instanceof ArmorStand || target instanceof IceStatue
                || (target instanceof Player p && (p.isCreative() || CharacterSelection.locked(p)))) return false;
        if (target instanceof FrostGuard guard && guard.getOwner() instanceof Player owner
                && SpellRelations.isAlly(caster, owner)) return false;
        return !SpellRelations.isAlly(caster, target) && SpellRelations.canDamage(caster, target);
    }

    /** Damage spells may shatter a friendly coffin without classifying it as a combat enemy. */
    public static boolean damageTarget(LivingEntity caster, Entity other) {
        return other instanceof IceStatue statue ? statue.canShatter(caster) : enemy(caster, other);
    }

    public static Vec3 facing(LivingEntity player) {
        return Vec3.directionFromRotation(0, player.getYRot());
    }

    static void hit(LivingEntity dealer, LivingEntity target, ResourceKey<DamageType> type, double amount, boolean normal) {
        if (!target.isAlive() || !(amount > 0) || dealer.level() != target.level()) return;
        var source = type == DamageTypes.MOB_ATTACK ? dealer.damageSources().mobAttack(dealer)
                : DamageHelper.source(dealer.level(), type, null, dealer, dealer, null);
        SpellDamage.hurt(target, source, AttributeMath.amount(amount),
                normal ? SpellDamage.Invulnerability.RESPECT : SpellDamage.Invulnerability.IGNORE_AND_GRANT);
    }

    static boolean chilled(LivingEntity target) {
        return target.hasEffect(ColdEffects.CHILL) || target.hasEffect(ColdEffects.FROZEN);
    }

    static void chill(ServerPlayer player, LivingEntity victim, int duration, int freeze, boolean alreadyCold) {
        if (!victim.isAlive()) return;
        victim.addEffect(new MobEffectInstance(ColdEffects.CHILL, duration), player);
        if (alreadyCold) victim.addEffect(new MobEffectInstance(ColdEffects.FROZEN, freeze), player);
    }

    public static void absorb(LivingEntity target, double amount) {
        Vitality.grantAbsorption(target, amount, target.getAbsorptionAmount() + amount);
    }

    static double attack(LivingEntity player) { return player.getAttributeValue(Attributes.ATTACK_DAMAGE); }

    // Solve for the nearest separation of the two axis-aligned boxes, including diagonal facings.
    static double offset(Vec3 forward, double halfWidths, double gap) {
        double lo = 0, hi = halfWidths * 2 + gap + 1;
        for (int i = 0; i < 28; i++) {
            double d = (lo + hi) * .5;
            double x = Math.max(0, Math.abs(forward.x * d) - halfWidths);
            double z = Math.max(0, Math.abs(forward.z * d) - halfWidths);
            if (x*x + z*z < gap*gap) lo = d;
            else hi = d;
        }
        return hi;
    }

    static void move(LivingEntity target, Vec3 feet) {
        target.stopRiding();
        if (target instanceof net.minecraft.world.entity.Mob mob) mob.getNavigation().stop();
        if (target instanceof ServerPlayer p) p.connection.teleport(feet.x, feet.y, feet.z, p.getYRot(), p.getXRot());
        else target.teleportTo(feet.x, feet.y, feet.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0;
        target.hurtMarked = true;
    }

    static boolean inArc(LivingEntity origin, LivingEntity target, Vec3 forward, double radius, boolean fullCircle) {
        AABB box = target.getBoundingBox();
        Vec3 center = origin.getBoundingBox().getCenter();
        if (box.distanceToSqr(center) > radius * radius) return false;
        return (fullCircle || box.getCenter().subtract(center).dot(forward) >= -1e-6)
                && origin.hasLineOfSight(target);
    }
}
