package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellMovement;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A temporary pawn. Only the server owns navigation, attack frames and the shared formation hit set. */
public final class FrostGuard extends PathfinderMob implements OwnableEntity {
    public enum Motion { CHOP, LIFT, SWEEP, SLAM, IDLE, THRUST, CHARGE, RETIRE }
    static final double FALL = 3;
    static final float REACH = 4.5f;
    static final int CHARGE_DISTANCE = 12;
    static final double CHARGE_PADDING = .82;
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(FrostGuard.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(FrostGuard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(FrostGuard.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> WATER = SynchedEntityData.defineId(FrostGuard.class, EntityDataSerializers.BOOLEAN);
    private double factor;
    private long expires, nextAttack, turnAfter;
    private Vec3 direction = Vec3.ZERO, landing = Vec3.ZERO;
    private Set<UUID> victims;
    private int formation;

    public FrostGuard(EntityType<? extends FrostGuard> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCanPickUpLoot(false);
    }

    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, .325).add(Attributes.ATTACK_DAMAGE, 12)
                .add(Attributes.MAX_HEALTH, 50).add(Attributes.ARMOR, 10).add(Attributes.ARMOR_TOUGHNESS, 6);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(ACTION, Motion.IDLE.ordinal());
        builder.define(SINCE, 0L);
        builder.define(WATER, false);
    }

    public Motion motion() { return Motion.values()[entityData.get(ACTION)]; }
    public long age() { return level().getGameTime() - entityData.get(SINCE); }
    public boolean waterBlade() { return entityData.get(WATER); }
    @Nullable @Override public UUID getOwnerUUID() { return entityData.get(OWNER).orElse(null); }
    @Override public boolean canFreeze() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPushable() { return motion() == Motion.IDLE; }
    @Override public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, source.getEntity() instanceof Player ? amount * 1.5f : amount);
    }

    private void animate(Motion action) {
        entityData.set(ACTION, action.ordinal());
        entityData.set(SINCE, level().getGameTime());
    }

    private void place(ServerPlayer p, Vec3 at) {
        getNavigation().stop();
        moveTo(at.x, at.y, at.z, p.getYRot(), 0);
        setYHeadRot(getYRot());
        setYBodyRot(getYRot());
        setDeltaMovement(Vec3.ZERO);
        direction = IceCombat.facing(p);
        landing = at;
    }

    void summon(ServerPlayer p, Vec3 at, int index) {
        entityData.set(OWNER, Optional.of(p.getUUID()));
        factor = IceCombat.factor(p);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(1, 50 * factor));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(12 * factor);
        getAttribute(Attributes.ARMOR).setBaseValue(10 * factor);
        getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(6 * factor);
        setHealth(getMaxHealth());
        expires = level().getGameTime() + 40 * 20;
        place(p, at);
        if (index == 3) {
            setNoGravity(true);
            setPos(at.add(0, FALL, 0));
        }
        animate(Motion.values()[index]);
    }

    boolean charging() { return motion() == Motion.CHARGE || motion() == Motion.RETIRE; }

    void charge(ServerPlayer p, Vec3 at, int count, Set<UUID> hit) {
        place(p, at);
        setNoGravity(true);
        setTarget(null);
        formation = count;
        victims = hit;
        animate(Motion.CHARGE);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide || !isAlive()) return;
        if (!(getOwner() instanceof ServerPlayer p) || !p.isAlive() || !IceSkills.owner(p)
                || level().getGameTime() >= expires) {
            retire();
            return;
        }
        int frame = (int) age();
        switch (motion()) {
            case CHOP -> {
                if (frame == 8) strikeArc(p, 20, false, false);
                if (frame >= 14) animate(Motion.IDLE);
            }
            case LIFT -> {
                if (frame == 8) strikeArc(p, 16, false, true);
                if (frame >= 16) animate(Motion.IDLE);
            }
            case SWEEP -> {
                if (frame == 5 || frame == 11) strikeArc(p, 8, true, false);
                if (frame >= 17) animate(Motion.IDLE);
            }
            case SLAM -> {
                if (frame <= 11) {
                    double f = Math.clamp((frame - 4) / 7.0, 0, 1);
                    setPos(landing.add(0, FALL * (1 - f*f), 0));
                    setDeltaMovement(Vec3.ZERO);
                }
                if (frame == 11) {
                    setNoGravity(false);
                    fallDistance = 0;
                    strikeArc(p, 25, true, false);
                }
                if (frame >= 19) animate(Motion.IDLE);
            }
            case THRUST -> {
                var target = getTarget();
                if (frame == 6 && valid(p, target) && inReach(target) && hasLineOfSight(target))
                    strike(target, IceCombat.attack(this), true);
                if (frame >= 13) animate(Motion.IDLE);
            }
            case CHARGE -> {
                if (frame >= 8 && frame < 8 + CHARGE_DISTANCE) advance(p);
                if (frame >= 8 + CHARGE_DISTANCE) animate(Motion.RETIRE);
            }
            case RETIRE -> { if (frame >= 5) retire(); }
            case IDLE -> {}
        }
    }

    private void retire() {
        IceFx.at(this, IceFx.Kind.SHATTER);
        discard();
    }

    private void advance(ServerPlayer caster) {
        var path = SpellMovement.trace(this, direction, 1);
        var delta = path.end().subtract(position());
        var area = getBoundingBox().expandTowards(delta).inflate(CHARGE_PADDING, .2, CHARGE_PADDING);
        for (var e : level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != this && IceCombat.damageTarget(caster, e) && hasLineOfSight(e))) {
            if (victims.add(e.getUUID())) strike(e, 25 * factor * (1 + .5 * formation), false);
        }
        setPos(path.end());
        setDeltaMovement(Vec3.ZERO);
        if (path.blocked()) animate(Motion.RETIRE);
    }

    private void strikeArc(ServerPlayer p, double base, boolean circle, boolean pull) {
        IceFx.send(this, IceFx.Kind.IMPACT, position(), direction, null, motion().ordinal());
        for (var e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(REACH),
                e -> e != this && IceCombat.damageTarget(p, e) && IceCombat.inArc(this, e, direction, REACH, circle))) {
            strike(e, base * factor, false);
            if (!pull || e instanceof IceStatue || !e.isAlive() || ActionRestrictions.controlImmune(e)) continue;
            Vec3 toward = position().subtract(e.position());
            var path = SpellMovement.trace(e, toward, Math.max(0, toward.length() - (getBbWidth()+e.getBbWidth()) * .5 - .2));
            if (path.distance() > .05) IceCombat.move(e, path.end());
        }
    }

    private void strike(LivingEntity e, double raw, boolean normal) {
        boolean water = IceCombat.chilled(e);
        entityData.set(WATER, water);
        IceCombat.hit(this, e, water ? ModDamageTypes.WATER : DamageTypes.MOB_ATTACK, raw * (e instanceof Player ? .5 : 1), normal);
    }

    private boolean inReach(LivingEntity target) {
        var own = getBoundingBox();
        return target.getBoundingBox().inflate(own.getXsize() * .5, own.getYsize() * .5, own.getZsize() * .5)
                .distanceToSqr(own.getCenter()) <= REACH * REACH;
    }

    private boolean valid(ServerPlayer owner, @Nullable LivingEntity entity) {
        return entity != null && entity != this && entity.level() == level() && distanceToSqr(entity) <= 32 * 32
                && TargetSelector.canLock(owner, entity) && IceCombat.enemy(owner, entity);
    }

    private LivingEntity choose(ServerPlayer owner) {
        var state = IceEntities.state(owner);
        if (state.focus != null && state.focusUntil > level().getGameTime() && valid(owner, state.focus)) return state.focus;
        if (valid(owner, owner.getLastHurtMob()) && owner.tickCount - owner.getLastHurtMobTimestamp() < 120)
            return owner.getLastHurtMob();
        if (valid(owner, owner.getLastHurtByMob())) return owner.getLastHurtByMob();
        if (valid(owner, getTarget())) return getTarget();
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(16),
                e -> e instanceof Enemy && valid(owner, e) && hasLineOfSight(e)).stream()
                .min(Comparator.comparingDouble(e -> distanceToSqr(e))).orElse(null);
    }

    @Override protected void customServerAiStep() {
        if (motion() != Motion.IDLE || !(getOwner() instanceof ServerPlayer p)) return;
        long now = level().getGameTime();
        if (now >= turnAfter || (getTarget() != null && !valid(p, getTarget()))) {
            setTarget(choose(p));
            turnAfter = now + (getTarget() == null ? 6 : 30);
        }
        LivingEntity enemy = getTarget();
        if (enemy == null) {
            if (distanceToSqr(p) > 36 && tickCount % 10 == 0) getNavigation().moveTo(p, 1);
            else if (distanceToSqr(p) < 9) getNavigation().stop();
            return;
        }
        getLookControl().setLookAt(enemy, 40, 30);
        if (inReach(enemy) && hasLineOfSight(enemy)) {
            getNavigation().stop();
            if (now >= nextAttack) {
                nextAttack = now + 20;
                lookAt(enemy, 180, 60);
                setYBodyRot(getYHeadRot());
                entityData.set(WATER, IceCombat.chilled(enemy));
                animate(Motion.THRUST);
            }
        } else if (tickCount % 5 == 0 || getNavigation().isDone()) {
            getNavigation().moveTo(enemy, 1);
        }
    }
}
