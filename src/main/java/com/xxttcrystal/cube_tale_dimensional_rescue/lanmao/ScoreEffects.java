package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.Comparator;
import java.util.HashMap;
import net.combat_roll.api.CombatRoll;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import static com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

public final class ScoreEffects {
    private ScoreEffects() {}
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<MobEffect, MobEffect> STASIS = EFFECTS.register("stasis", () ->
            new MobEffect(MobEffectCategory.HARMFUL, 0x695397) {}
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("stasis"), -.08, ADD_MULTIPLIED_BASE)
                    .addAttributeModifier(CombatRoll.Attributes.DISTANCE.entry, id("stasis"), -.08, ADD_MULTIPLIED_BASE)
                    .addAttributeModifier(Attributes.ATTACK_SPEED, id("stasis"), -.05, ADD_MULTIPLIED_BASE));
    public static final DeferredHolder<MobEffect, MobEffect> CONCERTO = EFFECTS.register("concerto", () ->
            new MobEffect(MobEffectCategory.BENEFICIAL, 0xFAD06F) {}
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE, id("concerto"), 1, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("physical_damage_resistance"), id("concerto"), .05, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("final_damage_multiplier"), id("concerto"), .05, ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> DISSONANCE = EFFECTS.register("dissonance", () ->
            new MobEffect(MobEffectCategory.HARMFUL, 0xCC5279) {}
                    .addAttributeModifier(ModAttributes.get("final_damage_resistance"), id("dissonance"), -.15, ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> NOCTURNE = EFFECTS.register("nocturne", () ->
            new MobEffect(MobEffectCategory.HARMFUL, 0x563885) {}
                    .addAttributeModifier(ModAttributes.get("light_damage_resistance"), id("nocturne"), -.15, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("dark_damage_resistance"), id("nocturne"), -.15, ADD_VALUE));

    static void register(IEventBus bus) { EFFECTS.register(bus); }

    static void stasis(ServerPlayer p, LivingEntity enemy, int extra) {
        if (!enemy.isAlive()) return;
        var old = enemy.getEffect(STASIS);
        int time = Math.min(240, (old == null ? 0 : old.getDuration()) + 100 * extra);
        int layers = Math.min(4, (old == null ? 0 : old.getAmplifier() + 1) + extra);
        enemy.addEffect(new MobEffectInstance(STASIS, time, layers - 1, false, false, true), p);
    }

    static void concert(ServerPlayer p, LivingEntity ally, int level, int ticks) {
        ally.addEffect(new MobEffectInstance(CONCERTO, ticks, level - 1, false, false, true), p);
    }

    static void heal(ServerPlayer p, LivingEntity ally, double amount, boolean dark) {
        Vitality.healFrom(p, ally, AttributeMath.amount(amount * (dark ? 1 : 1.5)));
    }

    /** The light performance and the light half of a duet are always light, including a dark soloist's echo. */
    static void boon(ServerPlayer p, LivingEntity ally, boolean performance, boolean dark) {
        heal(p, ally, performance ? 8 : 5, !performance && dark);
        if (performance) {
            ally.getActiveEffects().stream()
                    .filter(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                    .max(Comparator.comparingInt(MobEffectInstance::getAmplifier)
                            .thenComparingInt(MobEffectInstance::getDuration))
                    .ifPresent(e -> ally.removeEffect(e.getEffect()));
        }
        Vitality.grantAbsorption(ally, 6, 6);
        concert(p, ally, 3, 100);
    }

    static void nocturne(ServerPlayer p, LivingEntity enemy) {
        if (strike(p, enemy, true, 20) && enemy.isAlive()) {
            stasis(p, enemy, 2);
            enemy.addEffect(new MobEffectInstance(NOCTURNE, 100, 0, false, false, true), p);
        }
    }

    static void chord(ServerPlayer p, LivingEntity enemy) {
        strike(p, enemy, false, 8);
        strike(p, enemy, true, 8);
        var stacks = enemy.getEffect(STASIS);
        if (enemy.isAlive() && stacks != null && stacks.getAmplifier() >= 3) {
            enemy.removeEffect(STASIS);
            ForcedEffects.apply(enemy, new MobEffectInstance(ContentEffects.STUN, 30, 0, false, false, true), p);
            enemy.addEffect(new MobEffectInstance(DISSONANCE, 100, 0, false, false, true), p);
        }
    }

    // Keep the original source snapshot, element, armour and resistance chain for secondary effects.
    // SpellDamage also opts into direct bonuses, so the separate contact ticks and chord receive none.
    static OffensiveSnapshot secondary(OffensiveSnapshot source) {
        var values = new HashMap<>(source.values());
        values.put("crit_chance", 0d);
        values.put("life_steal", 0d);
        values.put("projectile_damage_bonus", 1d);
        return new OffensiveSnapshot(source.owner(), values);
    }

    static boolean strike(ServerPlayer p, LivingEntity target, boolean dark, double base) {
        if (!target.isAlive()) return false;
        var source = DamageHelper.source(p.level(), dark ? ModDamageTypes.DARK : ModDamageTypes.LIGHT, null,
                p, p, null, secondary(OffensiveSnapshot.capture(p)));
        return SpellDamage.hurt(target, source, AttributeMath.amount(base * Lanmao.factor(p, dark)));
    }
}
