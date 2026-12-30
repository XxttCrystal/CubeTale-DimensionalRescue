package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.mojang.serialization.Codec;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.*;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.form.*;
import net.minecraft.world.damagesource.DamageTypes;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.mixin.combat.LivingDamageFramesAccess;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.registries.*;

import static com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

public final class Maofei {
    private Maofei() {}

    public static final ResourceLocation WICK = id("maofei_wick"), EMBERS = id("maofei_embers");
    private static final ResourceLocation WARD = id("maofei_ward"), BLADE = id("maofei_blade");
    private static final DeferredRegister<FormDefinition> FORMS = DeferredRegister.create(PlayerForms.KEY, DimensionalRescue.MOD_ID);
    static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, DimensionalRescue.MOD_ID);
    static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<Long>> READY = TYPES.register("maofei_ready",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).copyOnDeath().build());
    private static final Supplier<AttachmentType<Long>> NEXT_MARK = TYPES.register("maofei_next_mark",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).build());
    private static final Supplier<AttachmentType<UUID>> SOURCE = TYPES.register("legacy_source",
            () -> AttachmentType.builder(() -> new UUID(0,0)).serialize(UUIDUtil.CODEC).build());
    private static final Supplier<AttachmentType<MobEffectInstance>> REGEN = TYPES.register("wick_regeneration",
            () -> AttachmentType.builder(() -> new MobEffectInstance(MobEffects.REGENERATION)).build());
    private static final Supplier<AttachmentType<Boolean>> EXTRA = TYPES.register("legacy_hit",
            () -> AttachmentType.builder(() -> false).build());

    public static final DeferredHolder<MobEffect, MobEffect> CANDLE = EFFECTS.register("candlelight", () ->
            new MobEffect(MobEffectCategory.BENEFICIAL, 0xFFB344) {}
                    .addAttributeModifier(ModAttributes.get("final_damage_multiplier"), id("candlelight"), .04, ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> ENERGY = EFFECTS.register("invigorated", () ->
            new MobEffect(MobEffectCategory.BENEFICIAL, 0xFFE499) {}
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE, id("invigorated"), .008, ADD_MULTIPLIED_BASE)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("invigorated"), .006, ADD_MULTIPLIED_BASE)
                    .addAttributeModifier(ModAttributes.get("fire_power"), id("invigorated"), .05, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("crit_damage_multiplier"), id("invigorated"), .01, ADD_VALUE)
                    .addAttributeModifier(ModAttributes.get("cooldown_multiplier"), id("invigorated"), -.003, ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> LEGACY = EFFECTS.register("legacy",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0xBE4021) {});

    public static List<Entry> modifiers() {
        return List.of(new Entry(ModAttributes.get("max_mana"), 75, ADD_VALUE),
                new Entry(ModAttributes.get("fire_damage_resistance"), .65, ADD_VALUE),
                new Entry(Attributes.ATTACK_DAMAGE, .20, ADD_MULTIPLIED_BASE),
                new Entry(Attributes.MAX_HEALTH, .15, ADD_MULTIPLIED_BASE));
    }

    public static void register(IEventBus bus) {
        MaofeiSkills.register(bus);
        FORMS.register(WICK.getPath(), () -> form(WICK, "hud/heart/absorbing_full", new FormPassive() {
            @Override public void onTick(ServerPlayer p) {
                if (!active(p)) return;
                // Refresh after the 50-tick regeneration pulse, never reset its countdown mid-cycle.
                var regen = p.getEffect(MobEffects.REGENERATION);
                if (regen == null || !regen.isInfiniteDuration() && regen.getAmplifier() == 0 && regen.getDuration() <= 1) {
                    if (p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 51, 0, true, false, true), p))
                        p.setData(REGEN, p.getEffect(MobEffects.REGENERATION));
                }
                if (p.tickCount % 5 == 0) radiate(p);
            }
            @Override public void onRemove(ServerPlayer p, Removal reason) {
                MaofeiSkills.stop(p, WICK);
                var regen = p.getEffect(MobEffects.REGENERATION);
                var own = p.getExistingDataOrNull(REGEN);
                p.removeData(REGEN);
                if (regen != null && regen == own && regen.isAmbient() && !regen.isVisible() && regen.getAmplifier() == 0
                        && !regen.isInfiniteDuration() && regen.getDuration() <= 51) p.removeEffect(MobEffects.REGENERATION);
            }
        }, List.of(new Entry(ModAttributes.get("healing_efficiency"), .20, ADD_VALUE))));
        FORMS.register(EMBERS.getPath(), () -> form(EMBERS, "container/furnace/lit_progress", new FormPassive() {
            @Override public void onRemove(ServerPlayer p, Removal reason) {
                blade(p, false);
                MaofeiSkills.stop(p, EMBERS);
            }
            @Override public void onActivate(ServerPlayer p, Activation reason) {
                blade(p, true);
                if (reason == Activation.ENTER || !p.hasData(NEXT_MARK)) p.setData(NEXT_MARK, now(p) + 300);
            }
            @Override public void onTick(ServerPlayer p) {
                blade(p, true);
                if (active(p) && now(p) >= p.getData(NEXT_MARK)) {
                    p.setData(NEXT_MARK, now(p) + 300);
                    mark(p);
                }
            }
        }, List.of(new Entry(Attributes.MAX_HEALTH, -.35, ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("crit_chance"), .35, ADD_VALUE),
                new Entry(Attributes.ATTACK_DAMAGE, .35, ADD_MULTIPLIED_TOTAL))));
        FORMS.register(bus);
        EFFECTS.register(bus);
        TYPES.register(bus);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.MobEffectEvent.Added event) -> {
            var next = event.getEffectInstance();
            if (event.getEntity() instanceof ServerPlayer p && p.hasData(REGEN) && next.is(MobEffects.REGENERATION)) {
                var old = event.getOldEffectInstance();
                if (old == null || next.getAmplifier() > old.getAmplifier()
                        || next.isInfiniteDuration() || next.getDuration() > old.getDuration()) p.removeData(REGEN);
            }
        });

        NeoForge.EVENT_BUS.addListener(Maofei::fireHit);
    }

    private static FormDefinition form(ResourceLocation key, String icon, FormPassive passive, List<Entry> modifiers) {
        String prefix = "form." + key.toLanguageKey();
        return new FormDefinition(Component.translatable(prefix + ".name"), Component.translatable(prefix + ".description"),
                ResourceLocation.withDefaultNamespace(icon), List.of(passive), modifiers, List.of());
    }

    public static boolean owner(Player p) { return Characters.selectedId(p).filter(Characters.MAOFEI::equals).isPresent(); }
    private static boolean active(ServerPlayer p) {
        return owner(p) && p.isAlive() && !p.isSpectator() && !CharacterSelection.locked(p) && !PlayerRescue.downed(p);
    }
    private static long now(ServerPlayer p) { return p.server.overworld().getGameTime(); }
    public static int remaining(ServerPlayer p) { return (int)Math.clamp(p.getData(READY) - now(p), 0L, 3600L); }

    private static void blade(ServerPlayer p, boolean embers) {
        boolean held = embers && p.getMainHandItem().is(RescueItems.MAOFEI_BLADE.get());
        var attack = p.getAttribute(Attributes.ATTACK_DAMAGE);
        var speed = p.getAttribute(Attributes.ATTACK_SPEED);
        if (!held) {
            attack.removeModifier(BLADE);
            speed.removeModifier(BLADE);
        } else {
            if (!attack.hasModifier(BLADE)) attack.addTransientModifier(new AttributeModifier(BLADE, 3, ADD_VALUE));
            if (!speed.hasModifier(BLADE)) speed.addTransientModifier(new AttributeModifier(BLADE, -.2, ADD_VALUE));
        }
    }

    static void lockPowers(ServerPlayer p) {
        for (var stat : List.of(Attributes.MAX_HEALTH, ModAttributes.get("healing_efficiency")))
            p.getAttribute(stat).addOrUpdateTransientModifier(new AttributeModifier(WARD, 0, ADD_VALUE));
        for (var power : List.of("water_power", "dark_power", "wood_power"))
            p.getAttribute(ModAttributes.get(power)).addOrUpdateTransientModifier(new AttributeModifier(id("maofei_zero"), -1, ADD_MULTIPLIED_TOTAL));
    }

    static void enter(ServerPlayer p) {
        if (!p.getInventory().contains(stack -> stack.is(RescueItems.MAOFEI_BLADE.get())))
            CharacterSelection.grantStacks(p, List.of(RescueItems.MAOFEI_BLADE.toStack()));
        PlayerForms.set(p, WICK);
        restore(p);
    }

    static void restore(ServerPlayer p) {
        lockPowers(p);
        if (PlayerForms.currentId(p).isEmpty()) PlayerForms.set(p, WICK);
        int ticks = remaining(p);
        if (ticks > 0) p.getCooldowns().addCooldown(RescueItems.MAOFEI_BLADE.get(), ticks);
    }

    static void leave(ServerPlayer p) {
        if (PlayerForms.currentId(p).filter(key -> key.equals(WICK) || key.equals(EMBERS)).isPresent()) PlayerForms.clear(p);
        for (var power : List.of("water_power", "dark_power", "wood_power")) p.getAttribute(ModAttributes.get(power)).removeModifier(id("maofei_zero"));
        p.getAttribute(Attributes.MAX_HEALTH).removeModifier(WARD);
        p.getAttribute(ModAttributes.get("healing_efficiency")).removeModifier(WARD);
        blade(p, false);
        MaofeiSkills.leave(p);
        p.removeEffect(CANDLE);
        p.removeData(NEXT_MARK);
        p.getCooldowns().removeCooldown(RescueItems.MAOFEI_BLADE.get());
    }

    public static void refresh(ServerPlayer p) {
        MaofeiSkills.refresh(p);
        p.removeData(READY);
        p.getCooldowns().removeCooldown(RescueItems.MAOFEI_BLADE.get());
        if (PlayerForms.currentId(p).filter(EMBERS::equals).isPresent()) p.setData(NEXT_MARK, now(p));
    }

    public static boolean toggle(ServerPlayer p) {
        return active(p) && !MaofeiSkills.switchLocked(p) && p.getMainHandItem().is(RescueItems.MAOFEI_BLADE.get()) && change(p, false);
    }

    public static boolean rescue(ServerPlayer p) {
        if (!owner(p) || remaining(p) > 0 || CharacterSelection.locked(p) || p.isSpectator()) return false;
        // PlayerForms requires a living player. Revive at the totem hook, then use the new form's maximum.
        return MaofeiAsh.withoutStrike(() -> {
            float before = p.getHealth();
            if (before <= 0) p.setHealth(1);
            if (!change(p, true)) {
                p.setHealth(before);
                return false;
            }
            p.setHealth(p.getMaxHealth() * .5f);
            return true;
        });
    }

    private static boolean change(ServerPlayer p, boolean fatal) {
        if (remaining(p) > 0) return false;
        boolean toEmbers = PlayerForms.currentId(p).filter(WICK::equals).isPresent();
        float before = p.getHealth();
        boolean full = before >= p.getMaxHealth();
        if (!PlayerForms.set(p, toEmbers ? EMBERS : WICK)) return false;
        int layers = 0;
        if (toEmbers) {
            float cap = p.getMaxHealth() * .65f;
            layers = (int)Math.floor(Math.max(0, before - cap));
            if (!fatal && before > cap) p.setHealth(cap);
            if (layers > 0) p.addEffect(new MobEffectInstance(CANDLE, 240, layers - 1, false, false, true), p);
        } else if (full && !fatal) p.setHealth(p.getMaxHealth());
        MaofeiParticles.send(p, p.position(), toEmbers ? MaofeiParticles.Kind.TO_EMBERS : MaofeiParticles.Kind.TO_WICK,
                p.getRandom().nextInt(1 << 24));
        int ticks = fatal ? 3600 : layers > 7 ? 0 : 200;
        if (ticks > 0) {
            p.setData(READY, now(p) + ticks);
            p.getCooldowns().addCooldown(RescueItems.MAOFEI_BLADE.get(), ticks);
        }
        return true;
    }

    static boolean inside(ServerPlayer p, LivingEntity target, double half) {
        return Math.abs(target.getX() - p.getX()) <= half && Math.abs(target.getZ() - p.getZ()) <= half;
    }

    private static void radiate(ServerPlayer p) {
        for (var ally : p.serverLevel().players()) {
            if (!inside(p, ally, 7) || !IceCombat.ally(p, ally)) continue;
            inspire(p, ally, 10);
        }
    }

    static void inspire(ServerPlayer p, ServerPlayer ally, int ticks) {
        int levels = (int)Math.floor(p.getHealth());
        ally.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, ticks, 0, true, false, true), p);
        if (levels > 0) ally.addEffect(new MobEffectInstance(ENERGY, ticks, levels - 1, true, false, true), p);
    }

    private static void mark(ServerPlayer p) {
        var level = p.serverLevel();
        var area = p.getBoundingBox().inflate(5, level.getHeight(), 5);
        var targets = level.getEntitiesOfClass(LivingEntity.class, area, q -> inside(p, q, 5) && IceCombat.enemy(p, q));
        for (int count = 0; count < 3 && !targets.isEmpty(); count++) {
            var target = targets.remove(p.getRandom().nextInt(targets.size()));
            var frames = target.invulnerableTime;
            target.invulnerableTime = 0;
            if (!target.hurt(DamageHelper.source(level, ModDamageTypes.FIRE, null, p, p, null),
                    AttributeMath.amount(1.2 * p.getAttributeValue(Attributes.ATTACK_DAMAGE)))) target.invulnerableTime = frames;
            if (!target.isAlive()) continue;
            target.setRemainingFireTicks(Math.max(target.getRemainingFireTicks(), 100));
            mark(p, target, 400);
        }
    }

    static void mark(ServerPlayer p, LivingEntity target, int ticks) {
        if (target.addEffect(new MobEffectInstance(LEGACY, ticks, 0, false, false, true), p)
                || target.hasEffect(LEGACY) && target.getEffect(LEGACY).getDuration() == ticks)
            target.setData(SOURCE, p.getUUID());
    }

    static double fireAttack(ServerPlayer p) {
        double factor = ModAttributes.value(p, "spell_power") * ModAttributes.value(p, "fire_power");
        return p.getAttributeValue(Attributes.ATTACK_DAMAGE) * factor;
    }

    private static void fireHit(LivingDamageEvent.Post event) {
        var target = event.getEntity();
        if (target.level().isClientSide || DamageSettlement.of(event).total() <= 0) return;
        var sourceEntity = event.getSource().getEntity();
        if (sourceEntity instanceof ServerPlayer attacker && owner(attacker) && IceCombat.hostileHit(attacker, target)) {
            MaofeiAsh.combat(attacker);
            if (event.getSource().is(DamageTypes.PLAYER_ATTACK) && event.getSource().getDirectEntity() == attacker
                    && target.isAlive()) bonus(attacker, target, attacker.getMaxHealth() * .10f);
        }
        if (target instanceof ServerPlayer victim && owner(victim) && sourceEntity instanceof LivingEntity attacker
                && IceCombat.hostileHit(victim, attacker)) MaofeiAsh.combat(victim);
        if (!target.hasEffect(LEGACY) || target.hasData(EXTRA)
                || !DamageClassification.isInBranch(event.getSource(), DamageBranches.FIRE.getKey())
                || !target.isAlive()) return;
        UUID source = target.getExistingDataOrNull(SOURCE);
        if (source == null || !(target.level().getPlayerByUUID(source) instanceof ServerPlayer p)
                || !owner(p) || !IceCombat.enemy(p, target)) return;
        target.setData(EXTRA, true);
        try { bonus(p, target, AttributeMath.amount(fireAttack(p) * .3)); }
        finally { target.removeData(EXTRA); }
    }

    private static void bonus(ServerPlayer p, LivingEntity target, float amount) {
        if (amount <= 0) return;
        // No direct-attack opt-in: the bonus must not roll another critical or life steal.
        var frames = (LivingDamageFramesAccess) target;
        float threshold = frames.cubeMagic$getLastHurt();
        int previous = target.invulnerableTime;
        try {
            target.invulnerableTime = 0;
            target.hurt(DamageHelper.source(p.level(), ModDamageTypes.FIRE, null, p, p, null), amount);
        } finally {
            frames.cubeMagic$setLastHurt(threshold);
            target.invulnerableTime = previous;
        }
    }
}
