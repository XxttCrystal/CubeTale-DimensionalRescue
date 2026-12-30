package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import com.mojang.serialization.Codec;
import com.xxttcrystal.cube_magic_content.dummy.TrainingDummy;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.*;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastMode;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.combat.CombatPipeline;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.util.List;
import java.util.function.Supplier;
import net.combat_roll.api.event.ServerSideRollEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class WhitePassives {
    private static final DeferredRegister<AttachmentType<?>> DATA =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    // Positive = last stand, negative = intermission. Count online ticks only, including while another role is active.
    private static final Supplier<AttachmentType<Integer>> LIFE = DATA.register("white_life", () ->
            AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath().build());
    private static final Supplier<AttachmentType<Boolean>> VEILED = DATA.register("white_veiled", () ->
            AttachmentType.builder(() -> false).sync(ByteBufCodecs.BOOL).build());
    private static final String ROLL = "cube_tale_dimensional_rescue.white_roll";
    private static final String DRAW = "cube_tale_dimensional_rescue.white_draw";

    private WhitePassives() {}

    static void register(IEventBus bus) {
        DATA.register(bus);
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() ->
                ServerSideRollEvents.PLAYER_START_ROLLING.register((player, velocity) -> rolled(player))));
        var events = NeoForge.EVENT_BUS;
        events.addListener(WhitePassives::tick);
        events.addListener(WhitePassives::endOfTick);
        events.addListener(WhitePassives::death);
        events.addListener(WhitePassives::start);
        events.addListener(WhitePassives::resolved);
        events.addListener(WhitePassives::hit);
        events.addListener(EventPriority.HIGHEST, WhitePassives::incoming);
        VeilTargets.register(bus);
        events.addListener(EventPriority.LOWEST, (AttackEntityEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) reveal(p);
        });
        events.addListener(EventPriority.LOWEST, WhitePassives::weaponLaunch);
    }

    // Observe actual releases so short draws, loaded arrows and delayed skill projectiles do not reveal.
    private static void weaponLaunch(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || e.loadedFromDisk() || !(e.getEntity() instanceof Projectile shot)
                || shot.tickCount != 0 || !(shot instanceof AbstractArrow || shot instanceof Snowball
                || shot instanceof ThrownEgg || shot instanceof FireworkRocketEntity rocket && rocket.isShotAtAngle()))
            return;
        if (shot.getOwner() instanceof ServerPlayer p && p.hasEffect(Echo.VEIL)) reveal(p);
    }

    static boolean veiled(Player p) {
        return Boolean.TRUE.equals(p.getExistingDataOrNull(VEILED));
    }

    public static boolean hidden(LivingEntity viewer, Entity target) {
        if (!(target instanceof Player p) || !veiled(p)) return false;
        // A team may opt other members in. The caster and unteamed spectators never bypass the veil.
        var team=p.getTeam();
        return viewer==null || viewer==p || team==null || viewer.getTeam()!=team || !team.canSeeFriendlyInvisibles();
    }

    private static int life(ServerPlayer p) {
        Integer state = p.getExistingDataOrNull(LIFE);
        return state == null ? 0 : state;
    }

    public static void revive(ServerPlayer p) {
        p.removeData(LIFE);
        p.removeEffect(Echo.LAST_STAND);
        p.removeEffect(Echo.BREAK);
    }

    public static boolean giveUp(ServerPlayer p) {
        if (!WhiteMage.owner(p) || life(p) != 0 || !PlayerRescue.downed(p)
                || PlayerRescue.downingSource(p).filter(DamageClassification::usesForcedDamageRules).isPresent()
                || !PlayerRescue.assist(p, 1) || PlayerRescue.downed(p)) return false;
        p.setHealth(p.getMaxHealth() * .8f);
        WhiteMage.clearWindows(p);
        SpellCaster.refresh(p, WhiteMage.ORDER.stream().map(Supplier::get).toList());
        p.setData(LIFE, 500);
        Echo.grant(p, Echo.LAST_STAND, 500);
        WhiteFx.stand(p);
        return true;
    }

    private static void intermission(ServerPlayer p, int ticks) {
        p.setData(LIFE, -ticks);
        p.removeEffect(Echo.LAST_STAND);
        if (p.isAlive()) Echo.grant(p, Echo.BREAK, ticks);
    }

    private static void death(LivingDeathConfirmedEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim instanceof ServerPlayer p) {
            if (life(p) > 0) intermission(p, 18000);
            Arsenal.clear(p);
            reveal(p);
        }
        if (e.source().getEntity() instanceof ServerPlayer killer && killer != victim && life(killer) > 0
                && !com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.sealed(killer)
                && !(victim instanceof TrainingDummy || victim instanceof ArmorStand))
            intermission(killer, 2400);
    }

    // Confirmed kills earlier this tick win the tie at 25 s. Commit the lockout before consulting other rescues.
    private static void endOfTick(ServerTickEvent.Post e) {
        for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
            if (com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.sealed(p)) continue;
            int state = life(p);
            if (state == 0 || !p.isAlive()) continue;
            if (state == 1) {
                intermission(p, 18000);
                Vitality.expireLife(p);
            } else if (state == -1) {
                p.removeData(LIFE);
                p.removeEffect(Echo.BREAK);
            } else {
                if (state > 0 && !p.hasEffect(Echo.LAST_STAND)) Echo.grant(p, Echo.LAST_STAND, state);
                if (state < 0 && !p.hasEffect(Echo.BREAK)) Echo.grant(p, Echo.BREAK, -state);
                p.setData(LIFE, state - Integer.signum(state));
            }
        }
    }

    private static void incoming(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var source = e.getSource();
        if (source.is(DamageTypes.FALL) && p.hasEffect(Echo.FALL)) {
            e.setCanceled(true);
            return;
        }
        if (!p.hasEffect(Echo.DUSK) || e.getAmount() <= 0 || !(source.getEntity() instanceof LivingEntity enemy)
                || enemy == p || SpellRelations.isAlly(p, enemy) || PeriodicDamage.isPeriodic(p, source)
                || source.is(DamageTypes.THORNS)) return;
        if (!CombatPipeline.isDirectAttack(p, source) && !source.is(DamageTypes.PLAYER_ATTACK)
                && !source.is(DamageTypes.MOB_ATTACK) && !source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)) return;
        if (Mana.get(p) < Mana.max(p)) Mana.set(p, Mana.get(p) + 20);
        WhiteFx.cue(p, WhiteFx.Kind.SIP);
    }

    private static void start(SpellEvent.Started e) {
        var ctx = e.context();
        if (!(ctx.caster() instanceof ServerPlayer p) || !WhiteMage.owner(p)) return;
        if (ctx.spell() == WhiteMage.NIGHT.get()) return;
        if (p.hasEffect(Echo.VEIL)) reveal(p);
        shift(p);
        if (ctx.properties().mode() != CastMode.INSTANT) Arsenal.releaseWaiting(p);
    }

    private static void resolved(SpellEvent.Resolved e) {
        var ctx = e.context();
        if (ctx.properties().mode() != CastMode.INSTANT || !(ctx.caster() instanceof ServerPlayer p) || !WhiteMage.owner(p)
                || WhiteMage.recalling(ctx) || ctx.spell() == WhiteMage.BLOOM.get()) return;
        Arsenal.releaseWaiting(p);
    }

    private static void shift(ServerPlayer p) {
        if (!p.removeEffect(Echo.DUSK)) return;
        Echo.grant(p, Echo.VEIL, 100);
        if (p.hasEffect(Echo.VEIL)) {
            beginVeil(p);
            WhiteFx.vanish(p);
        }
    }

    private static void beginVeil(ServerPlayer p) {
        p.setData(VEILED, true);
        VeilTargets.breakLocks(p);
    }

    private static void reveal(ServerPlayer p) {
        if (p.hasData(VEILED)) {
            p.removeData(VEILED);
            if (p.isAlive()) WhiteFx.cue(p, WhiteFx.Kind.REVEAL);
        }
        if (p.hasEffect(Echo.VEIL)) p.removeEffect(Echo.VEIL);
    }

    static void rolled(ServerPlayer p) {
        if (!WhiteMage.owner(p)) return;
        shift(p);
        p.getPersistentData().putInt(ROLL, -1);
        speed(p, -1);
    }

    static void arrowSpeed(ServerPlayer p) {
        p.getPersistentData().putInt(DRAW, 200);
        Echo.grant(p, Echo.SPEED, 200);
    }

    private static void hit(LivingDamageEvent.Post e) {
        if (DamageSettlement.of(e).total() <= 0) return;
        if (e.getSource() instanceof WhiteBlade.Impact impact) impact.settled = true;
        if (e.getSource().getEntity() instanceof ServerPlayer p && p != e.getEntity()
                && p.getPersistentData().getInt(ROLL) == -1 && p.hasEffect(Echo.SPEED)) {
            p.getPersistentData().putInt(ROLL, 40);
            speed(p, Math.max(40, p.getPersistentData().getInt(DRAW)));
        }
    }

    // Exactly one effect contributes attributes, even when the two clocks overlap.
    private static void speed(ServerPlayer p, int duration) {
        p.removeEffect(Echo.SPEED);
        Echo.grant(p, Echo.SPEED, duration);
    }

    private static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !WhiteMage.owner(p)) return;
        if (com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.sealed(p)) return;
        if (p.hasEffect(Echo.VEIL) != veiled(p)) {
            if (p.hasEffect(Echo.VEIL)) beginVeil(p);
            else p.removeData(VEILED);
        }
        var tag = p.getPersistentData();
        for (String key : List.of(ROLL, DRAW)) {
            int t = tag.getInt(key);
            if (t == 1 || !p.hasEffect(Echo.SPEED)) tag.remove(key);
            else if (t > 1) tag.putInt(key, t - 1);
        }
    }

    static void leave(ServerPlayer p) {
        reveal(p);
        p.getPersistentData().remove(ROLL);
        p.getPersistentData().remove(DRAW);
        for (var effect : List.of(Echo.SPEED, Echo.PIERCE, Echo.SHADOW, Echo.DUSK, Echo.FALL, Echo.SEAL))
            p.removeEffect(effect);
    }
}
