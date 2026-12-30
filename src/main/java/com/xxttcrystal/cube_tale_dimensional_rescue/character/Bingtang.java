package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageClassification;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.AttributedHealEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.PlayerHealthChangeEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.combat_roll.api.CombatRoll;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

public final class Bingtang {
    private Bingtang() {}

    public static List<Entry> modifiers() {
        return List.of(new Entry(ModAttributes.get("healing_efficiency"), .15, ADD_VALUE),
                new Entry(ModAttributes.get("max_mana"), 60, ADD_VALUE),
                new Entry(Attributes.MAX_HEALTH, .10, ADD_MULTIPLIED_BASE),
                new Entry(ModAttributes.get("magic_damage_resistance"), .15, ADD_VALUE),
                new Entry(CombatRoll.Attributes.COUNT.entry, 1, ADD_VALUE),
                new Entry(ModAttributes.get("light_power"), .2, ADD_VALUE),
                new Entry(ModAttributes.get("armor_penetration"), 5, ADD_VALUE),
                new Entry(ModAttributes.get("dark_power"), -1, ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("fire_power"), -1, ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("earth_power"), -1, ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("water_power"), -1, ADD_MULTIPLIED_TOTAL));
    }

    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<MobEffect, MobEffect> FIRST_AID = EFFECTS.register("first_aid", () ->
            new MobEffect(MobEffectCategory.BENEFICIAL, 0x58DDB6) {}
                    .addAttributeModifier(ModAttributes.get("healing_efficiency"), DimensionalRescue.id("first_aid"), ADD_VALUE, a -> .2)
                    .addAttributeModifier(ModAttributes.get("final_damage_resistance"), DimensionalRescue.id("first_aid"), ADD_VALUE, a -> .2));
    public static final DeferredHolder<MobEffect, MobEffect> EXHAUSTION = EFFECTS.register("exhaustion", () ->
            new MobEffect(MobEffectCategory.HARMFUL, 0xC83442) {}
                    .addAttributeModifier(Attributes.MAX_HEALTH, DimensionalRescue.id("exhaustion"),
                            ADD_MULTIPLIED_TOTAL, a -> -.15 * Math.min(3, a + 1)));

    // Absolute server ticks. A second discharge never restarts the running recharge.
    private record State(int charges, long next, long protectedUntil, List<Long> expiries) {
        static final State FULL = new State(3, 0, 0, List.of());
        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 3).fieldOf("charges").forGetter(State::charges),
                Codec.LONG.fieldOf("next").forGetter(State::next),
                Codec.LONG.fieldOf("protected_until").forGetter(State::protectedUntil),
                Codec.LONG.listOf(0, 3).fieldOf("expiries").forGetter(State::expiries)
        ).apply(i, State::new));
    }

    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<State>> STATE = TYPES.register("defibrillator",
            () -> AttachmentType.builder(() -> State.FULL).serialize(State.CODEC).copyOnDeath().build());

    public static void register(IEventBus bus) {
        EFFECTS.register(bus);
        TYPES.register(bus);
        NeoForge.EVENT_BUS.addListener(Bingtang::tick);
        NeoForge.EVENT_BUS.addListener(Bingtang::beforeWrite);
        NeoForge.EVENT_BUS.addListener(Bingtang::healed);
        NeoForge.EVENT_BUS.addListener(Bingtang::trackRegeneration);
        NeoForge.EVENT_BUS.addListener(Bingtang::trackHealthBoost);
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Remove event) -> {
            if (event.getEffect().is(EXHAUSTION.getKey()) && event.getEntity() instanceof ServerPlayer p
                    && !p.getData(STATE).expiries.isEmpty()) event.setCanceled(true);
        });
    }

    private static boolean active(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !CharacterSelection.locked(p)
                && Characters.selectedId(p).filter(Characters.BINGTANG::equals).isPresent() && !PlayerRescue.downed(p);
    }

    public static int charges(ServerPlayer p) { return p.getData(STATE).charges; }

    /** High-priority refresh restores charges independently of cleansing the selected player. */
    public static void refill(ServerPlayer p) {
        State s = p.getData(STATE);
        p.setData(STATE, new State(3, 0, s.protectedUntil, s.expiries));
    }

    public static void clearExhaustion(ServerPlayer p) {
        releaseExhaustion(p);
        p.removeEffect(EXHAUSTION);
    }

    /** Permit the following vanilla command to remove the effect and count the affected player. */
    public static void releaseExhaustion(ServerPlayer p) {
        State s = p.getExistingDataOrNull(STATE);
        if (s != null && !s.expiries.isEmpty())
            p.setData(STATE, new State(s.charges, s.next, s.protectedUntil, List.of()));
    }

    private static int interval(ServerPlayer p) {
        return SpellPipeline.scaledTicks(6000, SpellPipeline.multiplier(p, "cooldown_multiplier"));
    }

    private static void show(ServerPlayer p, int charges) {
        p.displayClientMessage(Component.translatable("character.cube_tale_dimensional_rescue.bingtang.charges", charges), true);
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.isAlive()) return;
        if (com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.sealed(p)) return;
        if (p.hasData(PENDING_AID)) {
            p.removeData(PENDING_AID);
            aid(p);
        }
        if (p.hasData(PREVENTION)) normalizeBoost(p);
        long now = p.level().getGameTime();
        State s = p.getExistingDataOrNull(STATE);
        if (s != null) {
            if (s.charges < 3 && now >= s.next) {
                int count = s.charges;
                long next = s.next;
                do {
                    next = ++count == 3 ? 0 : next + interval(p);
                } while (count < 3 && now >= next);
                s = new State(count, next, s.protectedUntil, s.expiries);
                p.setData(STATE, s);
                if (active(p)) show(p, count);
            }
            if (!s.expiries.isEmpty()) {
                if (now >= s.expiries.getFirst()) {
                    s = new State(s.charges, s.next, s.protectedUntil, s.expiries.stream().filter(t -> t > now).toList());
                    p.setData(STATE, s);
                    project(p, s, now);
                } else if (!p.hasEffect(EXHAUSTION)) project(p, s, now);
            }
        }
        if (low(p, Vitality.getLogicalHealth(p)) && discharge(p)) p.setHealth(p.getMaxHealth());
    }

    // Compare against the float threshold used by vanilla health writes (including exactly 20%).
    private static boolean low(ServerPlayer p, double hp) { return hp < p.getMaxHealth() / 5f; }

    private static void beforeWrite(PlayerHealthChangeEvent event) {
        ServerPlayer p = event.player();
        if (!low(p, event.proposedHealth()) || event.proposedHealth() >= Vitality.getLogicalHealth(p)
                || event.source() != null && DamageClassification.usesForcedDamageRules(event.source())) return;
        if (discharge(p)) event.replaceWith(p.getMaxHealth());
    }

    private static boolean discharge(ServerPlayer p) {
        if (!active(p)) return false;
        long now = p.level().getGameTime();
        State s = p.getData(STATE);
        if (s.charges == 0 || now < s.protectedUntil) return false;
        var expiries = new ArrayList<>(s.expiries);
        expiries.removeIf(t -> t <= now);
        if (expiries.size() == 3) expiries.removeFirst();
        expiries.add(now + 12000);
        State next = new State(s.charges - 1, s.charges == 3 ? now + interval(p) : s.next, now + 60, List.copyOf(expiries));
        p.setData(STATE, next);
        Mana.consume(p, Math.min(Mana.get(p), 100 * SpellPipeline.multiplier(p, "mana_cost_multiplier")));
        project(p, next, now);
        p.addEffect(new MobEffectInstance(Invulnerability.EFFECT, 60));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 500, 1));
        com.xxttcrystal.cube_tale_dimensional_rescue.medical.MedicalFx.defib(p);
        show(p, next.charges);
        return true;
    }

    // Replace the projection instead of creating vanilla hidden effects for lower layers.
    private static void project(ServerPlayer p, State s, long now) {
        if (s.expiries.isEmpty()) {
            p.removeEffect(EXHAUSTION);
            return;
        }
        var effect = new MobEffectInstance(EXHAUSTION, (int) (s.expiries.getFirst() - now), s.expiries.size() - 1);
        effect.getCures().clear();
        p.forceAddEffect(effect, p);
        if (p.hasData(PREVENTION)) normalizeBoost(p);
    }

    private static void aid(ServerPlayer target) {
        target.addEffect(new MobEffectInstance(FIRST_AID, 160, 0, false, false, true));
    }

    private static void healed(AttributedHealEvent event) {
        if (!(event.healer instanceof ServerPlayer caster) || !active(caster)
                || !(event.target instanceof ServerPlayer target) || target != caster && !IceCombat.ally(caster, target)) return;
        if (event.before >= event.maximum) {
            var current = target.getEffect(MobEffects.HEALTH_BOOST);
            if (current != null && (current.getAmplifier() > 1 || current.getAmplifier() == 1
                    && (current.isInfiniteDuration() || current.getDuration() > 400))) return;
            target.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 400, 1, false, false, true), caster);
            target.setData(PREVENTION, true);
            normalizeBoost(target);
        } else if (event.before < event.maximum * .5 && event.after > event.before) {
            // Do not mutate the effect map inside its own regeneration iteration.
            if (target.hasData(PULSING)) target.setData(PENDING_AID, true);
            else aid(target);
        }
    }

    private static final Supplier<AttachmentType<Boolean>> PREVENTION = TYPES.register("preventive_care",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    private static final ResourceLocation BOOST = ResourceLocation.withDefaultNamespace("effect.health_boost");

    private static void trackHealthBoost(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.hasData(PREVENTION)
                || !event.getEffectInstance().is(MobEffects.HEALTH_BOOST)) return;
        var next = event.getEffectInstance();
        var old = event.getOldEffectInstance();
        if (old == null || next.getAmplifier() > 1 || next.getAmplifier() == 1
                && (next.isInfiniteDuration() || next.getDuration() > old.getDuration())) p.removeData(PREVENTION);
    }

    // Vanilla adds 8 before both multipliers. For this source only, keep the final increase
    // at eight and reuse the vanilla modifier ID so expiry/cleansing removes it atomically.
    private static void normalizeBoost(ServerPlayer p) {
        var effect = p.getEffect(MobEffects.HEALTH_BOOST);
        var hp = p.getAttribute(Attributes.MAX_HEALTH);
        if (effect == null || effect.getAmplifier() != 1 || hp == null || hp.getModifier(BOOST) == null) {
            p.removeData(PREVENTION);
            return;
        }
        double base = 1, total = 1;
        for (var mod : hp.getModifiers()) {
            if (mod.operation() == ADD_MULTIPLIED_BASE) base += mod.amount();
            if (mod.operation() == ADD_MULTIPLIED_TOTAL) total *= 1 + mod.amount();
        }
        double scale = base * total;
        if (scale > 0 && Double.isFinite(8 / scale) && hp.getModifier(BOOST).amount() != 8 / scale)
            hp.addOrUpdateTransientModifier(new AttributeModifier(BOOST, 8 / scale, ADD_VALUE));
    }

    private record Origin(MobEffectInstance instance, int amplifier, UUID caster) {}
    private static final Supplier<AttachmentType<Origin>> REGEN = TYPES.register("regeneration_origin",
            () -> AttachmentType.builder(() -> new Origin(null, 0, null)).build());
    private static final Supplier<AttachmentType<Boolean>> PULSING = TYPES.register("regeneration_pulse",
            () -> AttachmentType.builder(() -> false).build());
    private static final Supplier<AttachmentType<Boolean>> PENDING_AID = TYPES.register("pending_aid",
            () -> AttachmentType.builder(() -> false).build());

    private static void trackRegeneration(MobEffectEvent.Added event) {
        var next = event.getEffectInstance();
        if (!next.is(MobEffects.REGENERATION) || !(event.getEntity() instanceof ServerPlayer target)) return;
        var old = event.getOldEffectInstance();
        if (old != null && (next.getAmplifier() < old.getAmplifier() || next.getAmplifier() == old.getAmplifier()
                && (old.isInfiniteDuration() || !next.isInfiniteDuration() && next.getDuration() <= old.getDuration()))) return;
        if (event.getEffectSource() instanceof ServerPlayer caster && active(caster))
            target.setData(REGEN, new Origin(old == null ? next : old, next.getAmplifier(), caster.getUUID()));
        else target.removeData(REGEN);
    }

    public static void regeneration(LivingEntity target, float amount) {
        var origin = target.getExistingDataOrNull(REGEN);
        if (origin != null && target.getEffect(MobEffects.REGENERATION) == origin.instance
                && origin.instance.getAmplifier() == origin.amplifier
                && target.level().getPlayerByUUID(origin.caster) instanceof ServerPlayer caster) {
            target.setData(PULSING, true);
            try { Vitality.healFrom(caster, target, amount); }
            finally { target.removeData(PULSING); }
        } else target.heal(amount);
    }
}
