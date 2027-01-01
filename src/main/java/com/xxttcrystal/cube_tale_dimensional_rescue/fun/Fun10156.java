package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.mojang.serialization.Codec;
import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.*;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.*;
import java.util.function.Supplier;
import net.combat_roll.api.CombatRoll;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.*;

import static com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

/** Server-owned resources. Spirit is integral, ghost energy is kept in twentieths to drain exactly 3/s. */
public final class Fun10156 {
    private Fun10156() {}
    static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<Integer>> SPIRIT = TYPES.register("fun_spirit", () ->
            AttachmentType.builder(() -> 0).serialize(Codec.intRange(0,100))
                    .sync((h,v) -> h == v, ByteBufCodecs.VAR_INT).build());
    // Render-only presence bit for trackers, including those arriving mid-flight. Energy stays private.
    private static final Supplier<AttachmentType<Boolean>> APPARITION = TYPES.register("fun_apparition", () ->
            AttachmentType.builder(() -> false).sync((holder,viewer) -> holder != viewer, ByteBufCodecs.BOOL).build());
    private static final Supplier<AttachmentType<Integer>> ENERGY = TYPES.register("fun_energy", () ->
            AttachmentType.builder(() -> 0).sync((h,v) -> h == v, ByteBufCodecs.VAR_INT).build());
    private static final Supplier<AttachmentType<Long>> REPRIEVE = TYPES.register("fun_reprieve", () ->
            AttachmentType.builder(() -> 0L).serialize(Codec.LONG).copyOnDeath()
                    .sync((h,v) -> h == v, ByteBufCodecs.VAR_LONG).build());
    private static final Supplier<AttachmentType<Long>> SHOCK = TYPES.register("fun_shock", () ->
            AttachmentType.builder(() -> 0L).serialize(Codec.LONG).sync(ByteBufCodecs.VAR_LONG).build());
    static final Supplier<AttachmentType<Life>> LIVE = TYPES.register("fun_runtime", () -> AttachmentType.builder(Life::new).build());
    private static final String GHOST_SHOT = id("ghost_shot").toString();
    private static final ResourceLocation BUFF = id("spirit_buff"), FLIGHT = id("ghost_flight");
    // An attack can visit several victims, even on different ticks for a piercing wave.
    static final class Rewards {
        boolean hit, kill, sounded;
    }
    public static void action(ServerPlayer p, Runnable body) {
        if (!owner(p)) { body.run(); return; }
        action(p,new Rewards(),body);
    }
    static void action(ServerPlayer p, Rewards rewards, Runnable body) {
        Life life=p.getData(LIVE);
        Rewards previous=life.action;
        life.action=rewards;
        try { body.run(); }
        finally { life.action=previous; }
    }
    static void reward(ServerPlayer p, boolean kill) {
        if (ghost(p)) return;
        var action=p.getData(LIVE).action;
        if (action!=null) {
            if (kill ? action.kill : action.hit) return;
            if (kill) action.kill=true;
            else action.hit=true;
        }
        change(p,kill ? 10 : 2);
    }
    static final class Life {
        Rewards action;
        int regen, last = -1;
        long lastDrain;
        boolean flying, freeGhost;
        float speed;
        Shade body;
        SoulLink link;
        Crossing crossing;
        Reflection mirror;
        DeathKnell bell, field;
    }

    // Combat Roll accumulates RECHARGE / 20 per tick. A duration multiplier needs its reciprocal.
    public static final int ROLL_COOLDOWN_PERCENT = 15;
    public static List<Entry> modifiers() {
        var entries = new ArrayList<>(List.of(
                new Entry(ModAttributes.get("armor_penetration_ratio"), .50, ADD_VALUE),
                new Entry(Attributes.ATTACK_DAMAGE, -.2, ADD_MULTIPLIED_BASE),
                new Entry(ModAttributes.get("max_mana"), 100, ADD_VALUE),
                new Entry(Attributes.MOVEMENT_SPEED, .15, ADD_MULTIPLIED_BASE),
                new Entry(ModAttributes.get("dodge_chance"), .13, ADD_VALUE),
                new Entry(CombatRoll.Attributes.RECHARGE.entry, 100d / (100 + ROLL_COOLDOWN_PERCENT) - 1, ADD_MULTIPLIED_TOTAL),
                new Entry(CombatRoll.Attributes.COUNT.entry, 2, ADD_VALUE),
                new Entry(ModAttributes.get("magic_damage_resistance"), .3, ADD_VALUE),
                new Entry(ModAttributes.get("crit_chance"), -1, ADD_MULTIPLIED_TOTAL)));
        for (String element : List.of("metal","wood","water","fire","earth","wind","lightning","light"))
            entries.add(new Entry(ModAttributes.get(element + "_power"), -1, ADD_MULTIPLIED_TOTAL));
        return List.copyOf(entries);
    }

    public static boolean owner(Player p) { return Characters.selectedId(p).filter(Characters.FUN::equals).isPresent(); }
    static long now(Player p) { return p.level().getGameTime(); }
    public static int spirit(Player p) { return Objects.requireNonNullElse(p.getExistingDataOrNull(SPIRIT), 0); }
    public static int energy(Player p) { return Objects.requireNonNullElse(p.getExistingDataOrNull(ENERGY), 0); }
    public static boolean ghost(Player p) { return energy(p) > 0; }
    public static boolean apparition(Player p) { return ghost(p) || Boolean.TRUE.equals(p.getExistingDataOrNull(APPARITION)); }
    public static boolean phased(Player p) { return p.getAbilities().flying && ghost(p); }
    public static long reprieve(Player p) { return Math.max(0L,Objects.requireNonNullElse(p.getExistingDataOrNull(REPRIEVE),0L) - now(p)); }
    private static boolean shocked(LivingEntity e) {
        return e instanceof Player p && Objects.requireNonNullElse(p.getExistingDataOrNull(SHOCK), 0L) > now(p);
    }

    static boolean canPay(ServerPlayer p,int cost) {
        return p.isCreative() || spirit(p)>=cost;
    }
    static void spendSpirit(ServerPlayer p,int cost) {
        if (!p.isCreative()) change(p,-cost);
    }

    static void change(ServerPlayer p, int delta) {
        if (!owner(p) || ghost(p)) return;
        int next = Math.clamp(spirit(p) + delta, 0, 100);
        if (next != spirit(p)) p.setData(SPIRIT, next);
        updateStats(p,p.getData(LIVE));
    }

    private static List<Entry> buffs(int value, int remaining) {
        return List.of(new Entry(ModAttributes.get("healing_efficiency"), value * .002, ADD_VALUE),
                new Entry(Attributes.ATTACK_SPEED, value * .002, ADD_MULTIPLIED_BASE),
                new Entry(Attributes.MOVEMENT_SPEED, value * .002, ADD_MULTIPLIED_BASE),
                new Entry(ModAttributes.get("dodge_chance"), remaining * .01, ADD_VALUE));
    }
    private static final List<Entry> AIR = List.of(new Entry(ModAttributes.get("creative_flight"),1,ADD_VALUE),
            new Entry(ModAttributes.get("dark_damage_penetration"),.40,ADD_VALUE));

    static void updateStats(ServerPlayer p, Life life) {
        int remaining = (energy(p) + 19) / 20;
        int value = remaining > 0 ? 100 : spirit(p);
        if (life.last == value + remaining * 101) return;
        life.last = value + remaining * 101;
        PlayerAttributeModifiers.apply(p,BUFF,buffs(value,remaining));
        if (remaining > 0) {
            p.getAbilities().setFlyingSpeed(life.speed * (1 + remaining * .01f));
            p.onUpdateAbilities();
        }
    }

    private static boolean immune(LivingEntity entity, MobEffectInstance effect) {
        return entity instanceof Player p && owner(p)
                && (effect.getEffect().is(ContentEffects.BLEEDING) || effect.getEffect().is(ColdEffects.FROZEN));
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        ReaperSkills.register(bus);
        bus.addListener(ReaperCue::register);
        Shade.register(bus);
        ScytheWave.register(bus);
        DeathKnell.register();
        var events = NeoForge.EVENT_BUS;
        events.addListener(EventPriority.LOWEST, ReaperCue::melee);
        ActionRestrictions.registerControlImmunity(e -> e instanceof Player p && owner(p) && !shocked(p));
        ActionRestrictions.register(Fun10156::shocked, e -> shocked(e) ? 0 : 1);
        ForcedEffects.registerImmunity(Fun10156::immune);
        events.addListener(EventPriority.LOWEST, (MobEffectEvent.Applicable e) -> {
            if (immune(e.getEntity(), e.getEffectInstance())) e.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        });
        events.addListener(EventPriority.HIGHEST, (LivingIncomingDamageEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && owner(p) && (e.getSource().is(DamageTypeTags.IS_FREEZING)
                    || phased(p) && e.getSource().is(DamageTypes.IN_WALL))) e.setCanceled(true);
        });
        events.addListener((SpellEvent.PreCast e) -> {
            if (e.context().caster() instanceof ServerPlayer p && ghost(p) && e.context().spell() != ReaperSkills.GHOST.get())
                e.setCanceled(true);
        });
        events.addListener(Fun10156::tick);
        events.addListener(Fun10156::transform);
        // Arrows and thrown tridents keep their launch state, just like Eclipse's three wave modes.
        events.addListener(EventPriority.LOWEST,(EntityJoinLevelEvent e) -> {
            if (!e.getLevel().isClientSide() && !e.loadedFromDisk() && e.getEntity() instanceof AbstractArrow shot
                    && shot.tickCount==0 && shot.getOwner() instanceof ServerPlayer p && ghost(p) && owner(p))
                shot.getPersistentData().putUUID(GHOST_SHOT,p.getUUID());
        });
        events.addListener(EventPriority.LOWEST, Fun10156::save);
        events.addListener((LivingDeathConfirmedEvent e) -> {
            if (e.source().getEntity() instanceof ServerPlayer p && owner(p) && IceCombat.hostileHit(p,e.getEntity())
                    && !(e.getEntity() instanceof Shade)) reward(p,true);
            if (e.getEntity() instanceof ServerPlayer p) cleanup(p);
        });
        events.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) cleanup(p);
        });
        events.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) cleanup(p);
        });
    }

    private static void transform(DamageTransformEvent e) {
        if (e.getEntity().level().isClientSide) return;
        var source = e.getSource();
        if (source.getEntity() instanceof ServerPlayer p && owner(p)) {
            boolean melee = source.getDirectEntity() == p && source.is(DamageTypes.PLAYER_ATTACK);
            boolean ranged = source.getDirectEntity() instanceof AbstractArrow shot
                    && shot.getPersistentData().hasUUID(GHOST_SHOT)
                    && p.getUUID().equals(shot.getPersistentData().getUUID(GHOST_SHOT))
                    && DamageClassification.isPhysicalDamage(source);
            if (melee || ranged) {
                var target=e.getEntity();
                int frames=target.invulnerableTime;
                boolean earn=melee && !ghost(p) && IceCombat.enemy(p,target);
                target.invulnerableTime=0;
                e.afterDamage(hit -> {
                    if (!hit) target.invulnerableTime=frames;
                    else {
                        if (earn) reward(p,false);
                        ReaperFx.contact(p,target,0);
                    }
                });
            }
            if (melee && ghost(p) || ranged)
                e.setDamage(DamageHelper.retype(e.getEntity(),source,ModDamageTypes.DARK,null),e.getAmount());
        }
        SoulLink.transform(e);
    }

    private static void save(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !owner(p) || spirit(p) == 0 || reprieve(p) > 0
                || DamageClassification.usesForcedDamageRules(e.getSource())) return;
        int stored = spirit(p);
        p.setData(REPRIEVE,now(p) + 12000);
        change(p,-stored);
        p.setHealth(p.getMaxHealth() * stored / 100f);
        e.setCanceled(true);
        ReaperFx.bloom(p,ReaperCue.Kind.SAVE,p.position());
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.isAlive()) return;
        if (!owner(p) || !p.isAlive() || p.isSpectator()) return;
        Life life = p.getData(LIVE);
        p.setTicksFrozen(0);
        if (life.last == -1 || p.tickCount % 10 == 0) {
            ContentEffects.clearControls(p);
            p.removeEffect(ColdEffects.FROZEN);
            p.removeEffect(ContentEffects.BLEEDING);
            var night = p.getEffect(MobEffects.NIGHT_VISION);
            if (night == null || !night.isInfiniteDuration() && night.getDuration() < 260)
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 320, 0, true, false, false));
        }
        if (life.body != null) tickGhost(p,life);
        else if (++life.regen >= 20) { life.regen = 0; change(p,1); }
        updateStats(p,life);
        if (life.link != null && !life.link.tick(p)) life.link = null;
        if (life.mirror != null) action(p,() -> life.mirror.tick(p));
        if (life.bell != null) action(p,() -> life.bell.tick(p));
        if (life.bell == null && life.field != null) action(p,() -> life.field.tick(p));
    }

    static void start(ServerPlayer p, Life life) {
        life.body = Shade.spawn(p, Shade.BODY, p.position(), 350);
        life.speed = p.getAbilities().getFlyingSpeed();
        life.flying = p.getAbilities().flying;
        life.lastDrain = now(p);
        life.regen = 0;
        // Remember the entry mode so a mid-flight mode switch cannot mint a refund.
        life.freeGhost=p.isCreative();
        p.setData(ENERGY,life.freeGhost ? 2000 : spirit(p)*20);
        p.setData(APPARITION,true);
        if (!life.freeGhost) p.setData(SPIRIT,0);
        PlayerAttributeModifiers.apply(p,FLIGHT,AIR);
        p.getAbilities().mayfly = true;
        updateStats(p,life);
        ReaperFx.bloom(p,ReaperCue.Kind.RELEASE,p.position());
    }

    static void spendWave(ServerPlayer p) {
        p.setData(ENERGY,energy(p)-60);
        tickGhost(p,p.getData(LIVE));
        updateStats(p,p.getData(LIVE));
    }

    private static void tickGhost(ServerPlayer p, Life life) {
        var body = life.body;
        boolean broken = !body.isAlive() || body.level() != p.level();
        int next = energy(p) - (int)Math.clamp((now(p) - life.lastDrain) * 3,0L,2000L);
        life.lastDrain = now(p);
        if (broken || next <= 0) {
            finish(p,false,true);
            if (broken) {
                p.setData(SHOCK,now(p)+100);
                ActionRestrictions.interrupt(p);
            }
            SpellPipeline.cancelCharacterChain(p,ReaperSkills.RECALL,CastEndReason.INTERRUPTED_CONDITION);
            return;
        }
        if (energy(p) != next) p.setData(ENERGY,next);
        var delta = p.position().subtract(body.position());
        if (delta.lengthSqr() > 48*48) {
            ReaperFx.move(p,body.position().add(delta.normalize().scale(47.9)));
            p.setDeltaMovement(0,0,0);
        }
        if (p.tickCount % 5 == 0) ReaperCue.send(p,ReaperCue.Kind.GHOST,body.position(),p.position(),body.getId());
    }

    static void finish(ServerPlayer p, boolean refund, boolean returnHome) {
        Life life = p.getExistingDataOrNull(LIVE);
        if (life == null || life.body == null) return;
        int left = energy(p);
        Shade body = life.body;
        life.body = null;
        p.setData(ENERGY,0);
        p.removeData(APPARITION);
        p.noPhysics = p.isSpectator();
        if (returnHome && body.level() == p.level() && p.isAlive()) {
            ReaperCue.send(p,ReaperCue.Kind.RECALL,p.position(),body.position(),0);
            ReaperFx.sound(p,body.position(),net.minecraft.sounds.SoundEvents.SOUL_ESCAPE.value(),1.17f);
            ReaperFx.move(p,body.position());
        }
        PlayerAttributeModifiers.remove(p,FLIGHT,AIR);
        var abilities = p.getAbilities();
        abilities.mayfly = p.isCreative() || p.isSpectator() || ModAttributes.value(p,"creative_flight") > 0;
        abilities.flying = abilities.mayfly && (life.flying || p.isSpectator());
        abilities.setFlyingSpeed(life.speed);
        p.onUpdateAbilities();
        p.fallDistance = 0;
        if (refund && !life.freeGhost && body.isAlive()) change(p,left/40);
        body.discard();
        updateStats(p,life);
    }

    private static void cleanup(ServerPlayer p) {
        Life life = p.getExistingDataOrNull(LIVE);
        if (life == null) return;
        finish(p,false,true);
        if (life.link != null) life.link.close();
        if (life.mirror != null) life.mirror.close();
        if (life.bell != null) life.bell.end(p);
        if (life.field != null) life.field.clearField(p);
        PlayerAttributeModifiers.remove(p,BUFF,buffs(0,0));
        p.removeData(LIVE);
    }

    public static void refresh(ServerPlayer p) {
        p.removeData(SHOCK);
        p.removeData(REPRIEVE);
        change(p,100);
    }

    public static void leave(ServerPlayer p) {
        cleanup(p);
        p.removeData(SPIRIT);
        p.removeData(SHOCK);
        var night = p.getEffect(MobEffects.NIGHT_VISION);
        if (night != null && night.isAmbient() && !night.isVisible() && !night.showIcon() && night.getDuration() <= 320)
            p.removeEffect(MobEffects.NIGHT_VISION);
    }
}
