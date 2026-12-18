package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.Set;
import net.combat_roll.api.CombatRoll;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

public final class Echo {
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, DimensionalRescue.MOD_ID);

    public static final DeferredHolder<MobEffect, MobEffect> SPEED = EFFECTS.register("echo_speed", () ->
            boon(0xE2D2A8)
                    .addAttributeModifier(ModAttributes.get("crit_chance"), DimensionalRescue.id("echo_speed"), .45, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("crit_damage_multiplier"), DimensionalRescue.id("echo_speed"), .35, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("armor_penetration"), DimensionalRescue.id("echo_speed"), 4, ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> PIERCE = EFFECTS.register("echo_pierce", () ->
            boon(0xB6E2E4)
                    .addAttributeModifier(CombatRoll.Attributes.RECHARGE.entry, DimensionalRescue.id("echo_pierce"), .30, ADD_MULTIPLIED_BASE)
                    .addAttributeModifier(ModAttributes.get("charge_speed"), DimensionalRescue.id("echo_pierce"), .50, ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> SHADOW = EFFECTS.register("echo_shadow", () ->
            boon(0x98ACD2)
                    .addAttributeModifier(CombatRoll.Attributes.DISTANCE.entry, DimensionalRescue.id("echo_shadow"), .30, ADD_MULTIPLIED_BASE)
                    .addAttributeModifier(ModAttributes.get("crit_damage_multiplier"), DimensionalRescue.id("echo_shadow"), .35, ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> DUSK = EFFECTS.register("echo_dusk", () ->
            boon(0x817A9C)
                    .addAttributeModifier(ModAttributes.get("dodge_chance"), DimensionalRescue.id("echo_dusk"), 1, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("mana_regen"), DimensionalRescue.id("echo_dusk"), 2, ADD_MULTIPLIED_TOTAL));
    public static final DeferredHolder<MobEffect, MobEffect> SEAL = EFFECTS.register("echo_seal", () ->
            boon(0xE8D1AD)
                    .addAttributeModifier(ModAttributes.get("crit_damage_multiplier"), DimensionalRescue.id("echo_seal"), .01, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("dodge_chance"), DimensionalRescue.id("echo_seal"), .01, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("armor_penetration_ratio"), DimensionalRescue.id("echo_seal"), .01, ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> VEIL = EFFECTS.register("night_veil", () -> boon(0x72788C));
    public static final DeferredHolder<MobEffect, MobEffect> FALL = EFFECTS.register("feather_landing", () -> boon(0xDEEAEF));
    public static final DeferredHolder<MobEffect, MobEffect> LAST_STAND = EFFECTS.register("last_stand", () ->
            new Bound(0xBB7161)
                    .addAttributeModifier(ModAttributes.get("healing_efficiency"), DimensionalRescue.id("last_stand"), -1, ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(ModAttributes.get("mana_regen"), DimensionalRescue.id("last_stand"), -1, ADD_MULTIPLIED_TOTAL));
    public static final DeferredHolder<MobEffect, MobEffect> BREAK = EFFECTS.register("intermission", () -> new Bound(0x7C818D));

    private Echo() {}

    private static MobEffect boon(int color) { return new MobEffect(MobEffectCategory.BENEFICIAL, color) {}; }

    private static final class Bound extends MobEffect {
        Bound(int color) { super(MobEffectCategory.NEUTRAL, color); }

        @Override public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance effect) {}
    }

    static void register(IEventBus bus) { EFFECTS.register(bus); }

    static void grant(ServerPlayer player, Holder<MobEffect> effect, int duration) {
        var old = player.getEffect(effect);
        if (old == null || (!old.isInfiniteDuration() && (duration < 0 || old.getDuration() < duration)))
            player.addEffect(new MobEffectInstance(effect, duration, 0, false, false, true));
    }

    static void seal(ServerPlayer p, int levels) {
        var old = p.getEffect(SEAL);
        if (old != null) {
            var modifier = p.getAttribute(ModAttributes.get("crit_damage_multiplier"))
                    .getModifier(DimensionalRescue.id("echo_seal"));
            long carried = modifier == null ? old.getAmplifier() + 1L : Math.round(modifier.amount() * 100);
            levels = (int)Math.min(Integer.MAX_VALUE, levels + carried);
        }
        p.removeEffect(SEAL);
        if (!p.addEffect(new MobEffectInstance(SEAL, 700, levels - 1, false, false, true))) return;
        // Vanilla caps the displayed amplifier at 255. Preserve the real amount using the effect's
        // own modifier IDs so normal saves, dispels and expiry still own all three modifiers.
        if (levels - 1 > MobEffectInstance.MAX_AMPLIFIER) {
            SEAL.value().createModifiers(levels - 1, (key, modifier) -> {
                var instance = p.getAttribute(key);
                if (instance != null) instance.addOrReplacePermanentModifier(modifier);
            });
        }
    }
}
