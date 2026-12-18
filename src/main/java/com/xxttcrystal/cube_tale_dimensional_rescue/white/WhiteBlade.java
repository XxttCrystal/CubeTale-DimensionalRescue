package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceStatue;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshotSource;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.ProjectileCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.ClassifiedDamageSource;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** One real projectile per visible weapon. Server sweeps the complete segment before publishing movement. */
public final class WhiteBlade extends Projectile {
    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<WhiteBlade>> TYPE = TYPES.register("white_blade",
            () -> EntityType.Builder.<WhiteBlade>of(WhiteBlade::new, MobCategory.MISC).sized(.16f, .16f)
                    .clientTrackingRange(8).updateInterval(1).noSave().noSummon()
                    .build(DimensionalRescue.id("white_blade").toString()));
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(WhiteBlade.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SLOT = SynchedEntityData.defineId(WhiteBlade.class, EntityDataSerializers.BYTE);
    public enum Phase { HOVER, SUSPEND, STORM, PETAL, STUCK, RETURN, SEEK, ARROW, SWORD }
    private static final Phase[] PHASES = Phase.values();
    private final Set<UUID> touched = new HashSet<>();
    private Arsenal.Shot shot;
    private Arsenal.Hits pending;
    private Vec3 aim;
    private Vec3[] wake;
    private boolean knockDown, full;
    private double coefficient, range;
    long expires;

    static void register(IEventBus bus) { TYPES.register(bus); }

    private WhiteBlade(EntityType<? extends WhiteBlade> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    WhiteBlade(ServerPlayer p, Vec3 pos) {
        this(TYPE.get(), p.level());
        setOwner(p);
        setPos(pos);
        expires = level().getGameTime() + 200;
        // This projectile can launch more than once. Initialize vanilla tracking at rest, then each leg uses
        // exactly one explicit speed multiplier from that leg's offensive snapshot.
        ProjectileCombat.launch(this);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(PHASE, (byte)0);
        data.define(SLOT, (byte)0);
    }

    @Override public boolean isNoGravity() { return true; }
    @Override public boolean isOnFire() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 96 * 96; }
    @Override public AABB getBoundingBoxForCulling() {
        // The giant projectile extends well outside the tiny network entity near the edge of the view.
        return getBoundingBox().inflate(phase() == Phase.ARROW ? 9 : 1);
    }
    public Phase phase() { return PHASES[entityData.get(PHASE)]; }
    public int formationSlot() { return entityData.get(SLOT); }
    private void phase(Phase phase) { entityData.set(PHASE, (byte)phase.ordinal()); }
    boolean hovering() { return phase() == Phase.HOVER; }
    boolean knife() { return phase() != Phase.SWORD && phase() != Phase.ARROW; }

    private void publish() {
        if (!isAddedToLevel() && !level().addFreshEntity(this)) discard();
    }

    private void fly(Phase phase, Arsenal.Shot attack, Vec3 direction, double speed, double distance, double factor) {
        this.shot = attack;
        this.coefficient = factor;
        this.range = distance;
        expires = level().getGameTime() + 200;
        touched.clear();
        phase(phase);
        moveAlong(direction.normalize().scale(speed * attack.velocity()));
        publish();
    }

    private void moveAlong(Vec3 velocity) {
        setDeltaMovement(velocity);
        ProjectileCombat.enforceVelocityLimit(this);
        if (velocity.lengthSqr() > 1e-10) {
            // AbstractArrow's convention. ProjectileUtil uses opposite pitch and yaw for mob projectiles.
            setYRot((float)Math.toDegrees(Math.atan2(velocity.x, velocity.z)));
            setXRot((float)Math.toDegrees(Math.atan2(velocity.y, velocity.horizontalDistance())));
        }
        hasImpulse = true;
    }

    /** Small formation tag shared with the client, never used to decide hits. */
    WhiteBlade slot(int slot) {
        entityData.set(SLOT, (byte)slot);
        return this;
    }

    void throwKnife(Arsenal.Shot shot, Vec3 direction, boolean high) {
        knockDown = high;
        fly(Phase.STORM, shot, direction, 1.45, high ? direction.length() : 32, high ? 4 : 6);
    }

    void suspend(Vec3 direction, Arsenal.Hits hits) {
        pending = hits;
        aim = direction;
        phase(Phase.SUSPEND);
        setYRot((float)Math.toDegrees(Math.atan2(direction.x, direction.z)));
        setXRot(-55);
        publish();
    }

    static Vec3 shoulder(ServerPlayer p, int slot) {
        Vec3 front = IceCombat.facing(p);
        return p.getEyePosition().subtract(front.scale(.55))
                .add(front.cross(new Vec3(0, 1, 0)).scale(slot * .57)).add(0, .88 - .2 * slot * slot, 0);
    }

    void hover(int slot) {
        entityData.set(SLOT, (byte)slot);
        setXRot(65);
        publish();
    }

    static Vec3 crosshair(ServerPlayer p) {
        Vec3 target = p.getEyePosition().add(p.getLookAngle().scale(24));
        var block = p.level().clip(new ClipContext(p.getEyePosition(), target, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        Vec3 aimPoint = block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, p.getEyePosition(), aimPoint,
                p.getBoundingBox().expandTowards(p.getLookAngle().scale(24)).inflate(1),
                e -> TargetSelector.canLock(p, e) && IceCombat.damageTarget(p, e),
                p.getEyePosition().distanceToSqr(aimPoint));
        return hit != null ? hit.getLocation() : aimPoint;
    }

    void release(Vec3 aimPoint, Arsenal.Shot shot) {
        fly(Phase.PETAL, shot, aimPoint.subtract(position()), 1.6, 24, 3);
    }

    void recall(Arsenal.Shot shot, Vec3 origin) {
        aim = origin;
        pending = null;
        fly(Phase.RETURN, shot, origin.subtract(position()), .8, Double.POSITIVE_INFINITY, 2);
    }

    void shootArrow(Arsenal.Shot shot, Vec3 direction, int power) {
        full = power >= 50;
        fly(Phase.ARROW, shot, direction, 3, 64, 30 * (1 + power / 50.0));
    }

    void sword(Arsenal.Shot shot, Vec3 direction) {
        fly(Phase.SWORD, shot, direction, 1.5, 32, 1);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (phase() == Phase.RETURN || phase() == Phase.SEEK) {
                if (wake == null) wake = new Vec3[4];
                System.arraycopy(wake, 0, wake, 1, wake.length - 1);
                wake[0] = getDeltaMovement();
            }
            if (phase() != Phase.HOVER && phase() != Phase.STUCK && phase() != Phase.SUSPEND)
                setPos(position().add(getDeltaMovement()));
            return;
        }
        if (!(getOwner() instanceof ServerPlayer p) || !p.isAlive() || p.level() != level()
                || !WhiteMage.owner(p) || level().getGameTime() >= expires) {
            discard();
            return;
        }
        switch (phase()) {
            case HOVER -> {
                setPos(shoulder(p, formationSlot()));
                setYRot(-p.getYRot());
                return;
            }
            case SUSPEND -> {
                if (tickCount < 6) return;
                throwKnife(Arsenal.Shot.capture(p, pending), aim, false);
                pending = null;
            }
            case STUCK -> { return; }
            case SEEK -> moveAlong(steer(getDeltaMovement(), p.getBoundingBox().getCenter().subtract(position())));
            default -> {}
        }
        Vec3 from = position();
        Vec3 motion = getDeltaMovement();
        if (motion.lengthSqr() < 1e-12) {
            if (phase() == Phase.RETURN && p.getBoundingBox().contains(from)) discard();
            return;
        }
        Vec3 to = from.add(motion.length() > range ? motion.normalize().scale(range) : motion);
        boolean returning = phase() == Phase.RETURN || phase() == Phase.SEEK;
        boolean crossed = phase() == Phase.RETURN && from.distanceToSqr(aim) <= motion.lengthSqr() + 1e-8;
        boolean blocked = false;
        ArrowCrossSection disk = null;
        boolean collect = false;
        if (returning) {
            AABB owner = p.getBoundingBox();
            Optional<Vec3> meet = owner.contains(from) ? Optional.of(from) : owner.clip(from, to);
            if (meet.isPresent()) { to = meet.get(); collect = true; }
        } else if (phase() == Phase.ARROW) {
            disk = new ArrowCrossSection(from, to);
            Vec3 wall = disk.wall(this);
            if (wall != null) { to = wall; blocked = true; }
        } else {
            var wall = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            to = wall.getLocation();
            blocked = wall.getType() == HitResult.Type.BLOCK;
        }
        if (strike(p, from, to, disk) || isRemoved()) return;
        setPos(to);
        if (collect) { discard(); return; }
        if (crossed) {
            // Preserve the full vector and the portion of this tick beyond the frozen cast point.
            phase(Phase.SEEK);
            // Steering starts next tick. The expiry check runs before movement.
            expires = Math.min(expires, level().getGameTime() + 1 + 100);
        }
        range -= from.distanceTo(to);
        if (blocked) {
            if (knife()) embed(to);
            else {
                if (phase() == Phase.ARROW) WhiteFx.wall(this, to, full);
                discard();
            }
        } else if (range <= 1e-6) {
            if (phase() == Phase.PETAL || phase() == Phase.STORM) {
                BlockHitResult ground = level().clip(new ClipContext(to, to.add(0, -24, 0),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                if (ground.getType() == HitResult.Type.BLOCK) { embed(ground.getLocation()); return; }
            }
            discard();
        }
    }

    /** Only client-side recall vectors, newest first. History never affects the server sweep. */
    public Vec3 wakeMotion(int i, float partial) {
        if (wake == null || wake[i] == null) return Vec3.ZERO;
        return wake[i + 1] == null ? wake[i] : wake[i + 1].lerp(wake[i], partial);
    }

    private void embed(Vec3 at) {
        setPos(at.subtract(getDeltaMovement().normalize().scale(.16)));
        moveAlong(Vec3.ZERO);
        shot = null;
        phase(Phase.STUCK);
        expires = level().getGameTime() + 400;
    }

    /** Rodrigues rotation on a unit sphere. Pick a stable perpendicular for the exactly reversed case. */
    static Vec3 steer(Vec3 velocity, Vec3 target) {
        double speed = velocity.length();
        if (speed < 1e-8 || target.lengthSqr() < 1e-10) return velocity;
        Vec3 forward = velocity.scale(1 / speed), desired = target.normalize();
        double cos = Math.clamp(forward.dot(desired), -1, 1);
        double limit = Math.toRadians(16);
        Vec3 result = desired;
        if (cos < Math.cos(limit)) {
            Vec3 lateral = desired.subtract(forward.scale(cos));
            if (lateral.lengthSqr() < 1e-12)
                lateral = forward.cross(Math.abs(forward.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0));
            result = forward.scale(Math.cos(limit)).add(lateral.normalize().scale(Math.sin(limit)));
        }
        return result.scale(Math.max(speed, Math.min(1.2, speed + .025)));
    }

    private record Contact(LivingEntity target, Vec3 at) {}

    private boolean strike(ServerPlayer p, Vec3 from, Vec3 to, ArrowCrossSection disk) {
        double size = disk != null ? ArrowCrossSection.RADIUS : .13;
        List<Contact> contacts = new ArrayList<>();
        for (LivingEntity enemy : level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(size),
                t -> !touched.contains(t.getUUID()) && IceCombat.damageTarget(p, t))) {
            AABB box = enemy.getBoundingBox().inflate(size);
            Vec3 hit = disk != null ? disk.contact(enemy.getBoundingBox(), to)
                    : box.contains(from) ? from : box.clip(from, to).orElse(null);
            if (hit != null) contacts.add(new Contact(enemy, hit));
        }
        contacts.sort(Comparator.comparingDouble(c -> from.distanceToSqr(c.at())));
        for (Contact contact : contacts) {
            LivingEntity target = contact.target();
            if (!touched.add(target.getUUID())) continue;
            if (net.neoforged.neoforge.event.EventHooks.onProjectileImpact(this,
                    new EntityHitResult(target, contact.at()))) continue;
            boolean sword = phase() == Phase.SWORD;
            boolean unguarded = sword && !target.hasEffect(ContentEffects.STUN);
            float amount = AttributeMath.amount(coefficient * shot.constant() * shot.hits().factor(target.getUUID()));
            Impact source = new Impact(this, p, from);
            if (amount > 0 && unguarded) {
                var bonus = DamageHelper.source(level(), ModDamageTypes.TRUE, DamageBranches.TRUE.getKey(),
                        this, p, from, new OffensiveSnapshot(p.getUUID(), Map.of()));
                // A shield may stop the physical blade without blocking its true component.
                // Only the primary Impact can advance the falloff counter below.
                SpellDamage.hurt(target, source, amount, bonus, 1f);
            } else if (amount > 0) SpellDamage.hurt(target, source, amount);
            if (source.settled) {
                shot.hits().record(target.getUUID());
                if (sword && target.isAlive()) Arsenal.stun(p, target, 4, false);
                if (phase() == Phase.STORM && !knockDown && target.isAlive()) Arsenal.stun(p, target, 10, false);
                boolean fall = phase() == Phase.STORM && knockDown && !target.onGround() && !(target instanceof IceStatue);
                if (fall) {
                    Vec3 v = target.getDeltaMovement();
                    target.setDeltaMovement(v.x, Math.min(-1, v.y), v.z);
                    target.hurtMarked = true;
                }
                boolean arrow = phase() == Phase.ARROW;
                if ((fall || sword || arrow) && shot.hits().accent(level().getGameTime(),
                        arrow ? 3 : 20, arrow || sword ? 4 : 1)) WhiteFx.impact(this, contact.at(), full, fall);
            }
            // Only Dragonpiercer pierces entities. Dodging or blocking still consumes a knife.
            if (phase() != Phase.ARROW) {
                setPos(contact.at());
                discard();
                return true;
            }
        }
        return false;
    }

    public static boolean piercesGuard(DamageSource source) {
        return source instanceof Impact impact && impact.full;
    }

    static final class Impact extends ClassifiedDamageSource implements OffensiveSnapshotSource {
        private final OffensiveSnapshot offense;
        private final boolean arrow, full;
        boolean settled;

        Impact(WhiteBlade blade, ServerPlayer p, Vec3 origin) {
            super(p.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(
                    blade.phase() == Phase.ARROW ? DamageTypes.ARROW : DamageTypes.THROWN),
                    blade, p, origin, DamageBranches.PHYSICAL.getKey());
            offense = blade.shot.stats();
            arrow = blade.phase() == Phase.ARROW;
            full = blade.full;
        }

        @Override public boolean bypassesDodge() { return arrow; }
        @Override public boolean is(TagKey<DamageType> tag) {
            return full && tag.equals(DamageTypeTags.BYPASSES_SHIELD) || super.is(tag);
        }
        @Override public OffensiveSnapshot offensiveSnapshot() { return offense; }
    }
}
