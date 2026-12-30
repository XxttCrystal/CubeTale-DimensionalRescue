package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.*;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.combat.CombatPipeline;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import com.xxttcrystal.cube_tale_magic_lib.mixin.combat.LivingDamageFramesAccess;
import com.xxttcrystal.cube_tale_magic_lib.mixin.effect.MobEffectDurationAccess;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.WeakHashMap;
import net.combat_roll.api.CombatRoll;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

public final class IcePassives {
    // Vanilla uses the same player_attack source for the sweep. Only the selected target can spend this hit.
    private record Primary(int target, long tick) {}
    private static final WeakHashMap<ServerPlayer, Primary> SILVER = new WeakHashMap<>();
    private static final String TIMER = DimensionalRescue.id("shield_ticks").toString();
    private static final String DEBT = DimensionalRescue.id("totem_frozen_until").toString();
    private static final ThreadLocal<MobEffectInstance> SELF_FREEZE = new ThreadLocal<>();
    private static final TagKey<MobEffect> IMMUNE = TagKey.create(Registries.MOB_EFFECT, DimensionalRescue.id("ice_effects"));
    private IcePassives() {}

    public static List<Entry> modifiers() {
        var list = new ArrayList<Entry>();
        list.add(new Entry(ModAttributes.get("max_mana"), 1, ADD_MULTIPLIED_TOTAL));
        list.add(new Entry(Attributes.ATTACK_DAMAGE, .2, ADD_MULTIPLIED_TOTAL));
        list.add(new Entry(CombatRoll.Attributes.RECHARGE.entry, .15, ADD_MULTIPLIED_BASE));
        list.add(new Entry(ModAttributes.get("physical_damage_penetration"), .15, ADD_VALUE));
        list.add(new Entry(ModAttributes.get("water_damage_penetration"), .20, ADD_VALUE));
        list.add(new Entry(ModAttributes.get("water_damage_resistance"), .65, ADD_VALUE));
        list.add(new Entry(ModAttributes.get("fire_damage_resistance"), .40, ADD_VALUE));
        list.add(new Entry(ModAttributes.get("effect_resistance"), .5, ADD_VALUE));
        for (String s : List.of("metal","fire","earth","lightning","dark"))
            list.add(new Entry(ModAttributes.get(s+"_power"), -1, ADD_MULTIPLIED_TOTAL));
        list.add(new Entry(ModAttributes.get("mana_regen"), -.65, ADD_MULTIPLIED_TOTAL));
        list.add(new Entry(ModAttributes.get("dodge_chance"), -1, ADD_MULTIPLIED_TOTAL));
        list.add(new Entry(Attributes.ATTACK_SPEED, -.15, ADD_MULTIPLIED_TOTAL));
        list.add(new Entry(Attributes.BLOCK_BREAK_SPEED, -.30, ADD_MULTIPLIED_TOTAL));
        list.add(new Entry(Attributes.MOVEMENT_SPEED, -.10, ADD_MULTIPLIED_TOTAL));
        list.add(new Entry(ModAttributes.get("crit_chance"), -1, ADD_MULTIPLIED_TOTAL));
        return List.copyOf(list);
    }

    public static void register(IEventBus bus) {
        IceEffects.register(bus);
        ForcedEffects.registerImmunity(IcePassives::immune);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (MobEffectEvent.Applicable event) -> {
            if (immune(event.getEntity(), event.getEffectInstance()))
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        });
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Added event) -> {
            var instance = event.getEffectInstance();
            if (instance.getEffect().is(IceEffects.SHIELD) && event.getEntity() instanceof ServerPlayer player) {
                var root = player.getPersistentData();
                if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new net.minecraft.nbt.CompoundTag());
                root.getCompound(Player.PERSISTED_NBT_TAG).putBoolean(RECEIVED, true);
            }
            if (instance.getEffect().is(IceEffects.SHIELD) && event.getEntity() instanceof Player p
                    && instance.getAmplifier() >= limit(p))
                ((MobEffectDurationAccess)(Object)instance).cubeMagic$setAmplifier(limit(p)-1);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (LivingIncomingDamageEvent event) -> {
            if ((event.getEntity() instanceof FrostGuard || event.getEntity() instanceof Player p && active(p))
                    && event.getSource().is(DamageTypeTags.IS_FREEZING))
                event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(IcePassives::tick);
        NeoForge.EVENT_BUS.addListener(IcePassives::guard);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (AttackEntityEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            if (p.getMainHandItem().is(RescueItems.SILVER_ASH))
                SILVER.put(p, new Primary(e.getTarget().getId(), p.level().getGameTime()));
            else SILVER.remove(p);
        });
        NeoForge.EVENT_BUS.addListener(IcePassives::strike);
    }

    static boolean owner(Player p) { return Characters.selectedId(p).filter(Characters.ICE::equals).isPresent(); }
    public static boolean active(Player p) { return owner(p) || p.hasEffect(IceEffects.PACT); }
    private static int limit(Player p) { return owner(p) ? 3 : 2; }

    private static boolean immune(LivingEntity target, MobEffectInstance instance) {
        if (!(target instanceof FrostGuard) && (!(target instanceof Player p) || !active(p))) return false;
        var effect = instance.getEffect();
        if (effect.is(ColdEffects.FROZEN) && (SELF_FREEZE.get() == instance
                || target.getEffect(ColdEffects.FROZEN) == instance && target.getPersistentData().getLong(DEBT) > target.level().getGameTime()))
            return false;
        return effect.is(IMMUNE) || effect.is(ColdEffects.CHILL) || effect.is(ColdEffects.FROZEN)
                || effect.is(IceEffects.BITE) || effect.is(IceEffects.DEVOUR);
    }

    static void leave(ServerPlayer p) {
        p.getPersistentData().remove(TIMER);
        p.removeEffect(IceEffects.SHIELD);
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.getPersistentData().contains(DEBT) && !p.hasEffect(ColdEffects.FROZEN)) p.getPersistentData().remove(DEBT);
        if (!active(p)) {
            if (p.getPersistentData().contains(TIMER)) p.getPersistentData().remove(TIMER);
            return;
        }
        if (!p.isAlive() || p.isSpectator()) return;
        if (p.getTicksFrozen() > 0) p.setTicksFrozen(0);
        // Only dedicated ice immunity clears effects already present when the passive was granted.
        for (var effect : List.copyOf(p.getActiveEffects()))
            if (immune(p, effect)) p.removeEffect(effect.getEffect());
        int ticks = p.getPersistentData().getInt(TIMER) + 1;
        if (ticks >= 320) {
            grantShield(p);
            ticks = 0;
        }
        p.getPersistentData().putInt(TIMER, ticks);
    }

    public static int layers(Player p) {
        var shield = p.getEffect(IceEffects.SHIELD);
        return shield == null ? 0 : Math.min(limit(p), shield.getAmplifier()+1);
    }

    private static final String RECEIVED = "cube_tale_dimensional_rescue.shield_history";

    public static boolean shieldEligible(ServerPlayer p) {
        return owner(p) || layers(p)>0 || p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(RECEIVED);
    }

    public static void refill(ServerPlayer p) {
        if (!shieldEligible(p)) return;
        for (int i=0; i<limit(p) && layers(p)<limit(p); i++) grantShield(p);
        p.getPersistentData().putInt(TIMER,0);
    }

    public static void grantShield(ServerPlayer p) {
        int layers = layers(p);
        if (layers < limit(p) && p.addEffect(new MobEffectInstance(IceEffects.SHIELD, -1, layers, false, false, true)))
            IceFx.at(p, IceFx.Kind.SHIELD);
    }

    private static void guard(BeforeAbsorptionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || DamageClassification.usesForcedDamageRules(event.source())
                || DamageClassification.usesTrueDamageRules(event.source())) return;
        int layers = layers(p);
        if (layers == 0) return;
        event.reduce(layers);
        if (com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteBlade.piercesGuard(event.source())) return;
        double loss = Math.max(0, event.amount() - p.getAbsorptionAmount());
        boolean lethal = loss >= Vitality.getLogicalHealth(p) + Vitality.getCriticalCapacity(p);
        if (loss <= 0 || (loss <= 8 && !lethal)) return;
        event.reduce(event.amount());
        var old = p.getEffect(IceEffects.SHIELD);
        if (layers == 1) p.removeEffect(IceEffects.SHIELD);
        else p.forceAddEffect(new MobEffectInstance(IceEffects.SHIELD, old.getDuration(), layers-2, false, false, true), p);
        p.addEffect(new MobEffectInstance(Invulnerability.EFFECT, 4, 0, false, false));
        IceFx.at(p, IceFx.Kind.BREAK);
        retaliate(p, event.source().getEntity());
    }

    /** Called at the same lethal gate as the vanilla totem, after shields and character health replacements. */
    public static boolean protectWithTotem(ServerPlayer p, net.minecraft.world.damagesource.DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || DamageClassification.usesForcedDamageRules(source)
                || com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue.downed(p)) return false;
        var inventory = p.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (!inventory.getItem(i).is(RescueItems.FROST_TOTEM.get())) continue;
            inventory.removeItem(i, 1);
            inventory.setChanged();
            p.setHealth(p.getMaxHealth() * .35f);
            IceCombat.absorb(p, 12);
            var frozen = new MobEffectInstance(ColdEffects.FROZEN, 60);
            SELF_FREEZE.set(frozen);
            try {
                if (ForcedEffects.apply(p, frozen, p)) p.getPersistentData().putLong(DEBT, p.level().getGameTime() + 60);
            } finally {
                SELF_FREEZE.remove();
            }
            IceFx.at(p, IceFx.Kind.TRIGGER);
            retaliate(p, source.getEntity());
            return true;
        }
        return false;
    }

    private static void retaliate(ServerPlayer p, net.minecraft.world.entity.Entity origin) {
        var level = p.serverLevel();
        var targets = new LinkedHashSet<>(level.getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(7), e -> e.distanceToSqr(p) <= 49));
        if (origin instanceof LivingEntity attacker && attacker.level() == level) targets.add(attacker);
        for (LivingEntity target : targets) {
            if (!IceCombat.enemy(p,target)) continue;
            reaction(p,target,ModDamageTypes.WATER, AttributeMath.amount(p.getAttributeValue(Attributes.ATTACK_DAMAGE)));
            if (target.isAlive()) target.addEffect(new MobEffectInstance(ColdEffects.FROZEN,20),p);
        }
    }

    private static void strike(LivingDamageEvent.Post event) {
        var target = event.getEntity();
        var source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer p) || !CombatPipeline.isDirectAttack(target,source)
                || PeriodicDamage.isPeriodic(target,source) || DamageSettlement.of(event).total() <= 0) return;
        if (source.is(DamageTypes.PLAYER_ATTACK) && source.getDirectEntity() == p
                && CombatPipeline.attackWeapon(target, source).is(RescueItems.SILVER_ASH)
                && SILVER.remove(p, new Primary(target.getId(), p.level().getGameTime())) && target.isAlive()) {
            reaction(p, target, DamageTypes.FREEZE, 4);
        }
        if (!active(p) || !IceCombat.hostileHit(p, target)) return;
        var iceSource = IcePacts.onStrike(p);
        if (!target.isAlive()) return;
        if (p.hasEffect(IceEffects.EDGE) && target.addEffect(new MobEffectInstance(IceEffects.DEVOUR, 160),p))
            IceFx.at(target, IceFx.Kind.BITE);
        int hits = 1 + (target.hasEffect(ColdEffects.CHILL) ? 1 : 0) + (target.hasEffect(ColdEffects.FROZEN) ? 2 : 0);
        double factor = IceCombat.factor(iceSource);
        float amount = AttributeMath.amount(p.getAttributeValue(Attributes.ATTACK_DAMAGE) * .2 * factor);
        if (target.canFreeze()) target.addEffect(new MobEffectInstance(IceEffects.BITE,100),p);
        for (int i = 0; i < hits && target.isAlive() && amount > 0; i++) reaction(p,target,DamageTypes.FREEZE,amount);
    }

    private static void reaction(ServerPlayer p, LivingEntity target, ResourceKey<DamageType> type, float amount) {
        if (amount <= 0) return;
        var source = DamageHelper.source(p.level(),type,null,p,p,null);
        int frames = target.invulnerableTime;
        var access = (LivingDamageFramesAccess)(Object)target;
        float threshold = access.cubeMagic$getLastHurt();
        try (var ignored = CombatPipeline.reactionDamage(target,source)) {
            target.invulnerableTime = 0;
            target.hurt(source,amount);
        } finally {
            target.invulnerableTime = frames;
            access.cubeMagic$setLastHurt(threshold);
        }
    }
}
