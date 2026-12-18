package com.xxttcrystal.cube_tale_dimensional_rescue.monster;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.ai.MobAmmo;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.ai.SpellAiAction;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.ai.SpellAiActions;
import com.xxttcrystal.cube_tale_magic_lib.spell.ai.MobRangedItems;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class PearlAttack implements MobRangedItems.Handler {
    static final ResourceLocation ID = DimensionalRescue.id("ender_pearl");
    private static final int COOLDOWN = 100;
    private static final int FLIGHT_LIMIT = 80;
    private static final double DRAG = (double) 0.99F;
    private static final double GRAVITY = 0.03;
    private static final String PENDING = "pendingPearl";
    private static final String DEADLINE = "pearlDeadline";
    private static final String READY_AT = "pearlReadyAt";
    private static final String PURSUIT = "pursuitPearl";
    private static final Map<Zombie, Chase> CHASES = new WeakHashMap<>();

    private record Chase(UUID target, Vec3 position, long lastProgress) {}
    private record Throw(Vec3 destination, Vec3 velocity) {}

    private PearlAttack() {}

    static void register() { MobRangedItems.register(ID, new PearlAttack()); }

    static void track(Zombie zombie, ServerLevel level) {
        var target = zombie.getTarget();
        if (!MobRangedItems.valid(zombie, target)) {
            CHASES.remove(zombie);
            return;
        }
        var previous = CHASES.get(zombie);
        if (previous == null || !previous.target().equals(target.getUUID()) || previous.position().distanceToSqr(zombie.position()) >= 1) {
            CHASES.put(zombie, new Chase(target.getUUID(), zombie.position(), level.getGameTime()));
        }
    }

    @Override public SpellAiAction.Check check(SpellAiAction.Context context, SpellAiActions.Item action) {
        if (!(context.caster() instanceof Zombie zombie) || !zombie.isBaby() || zombie.isPassenger() || zombie.isInWaterOrBubble()
                || !zombie.getOffhandItem().is(Items.ENDER_PEARL) || !MobRangedItems.valid(zombie, context.target())) {
            return SpellAiAction.Check.reject("no pursuit pearl or target");
        }
        var data = MonsterVariants.read(zombie);
        long now = zombie.level().getGameTime();
        if (now < data.getLong(READY_AT) || data.hasUUID(PENDING) && now < data.getLong(DEADLINE)) {
            return SpellAiAction.Check.reject("pearl cooling down");
        }
        var chase = CHASES.get(zombie);
        boolean stuck = chase != null && chase.target().equals(context.target().getUUID()) && now - chase.lastProgress() >= 40
                && !zombie.isWithinMeleeAttackRange(context.target());
        double range = zombie.distanceToSqr(context.target());
        return (range > 64 || stuck) && range <= 576 ? SpellAiAction.Check.READY : SpellAiAction.Check.reject("no need to teleport");
    }

    @Override public @Nullable SpellAiAction.Session start(SpellAiAction.Context context, SpellAiActions.Item action) {
        if (check(context, action).state() != SpellAiAction.Check.State.READY || !(context.caster() instanceof Zombie zombie)
                || !(zombie.level() instanceof ServerLevel level)) return null;
        var pearl = new ThrownEnderpearl(level, zombie);
        var plan = chooseThrow(level, zombie, context.target(), pearl.position());
        if (plan == null) {
            MonsterVariants.data(zombie).putLong(READY_AT, level.getGameTime() + 20);
            return null;
        }
        var source = MobAmmo.inHand(zombie, InteractionHand.OFF_HAND);
        var used = source.extract(zombie.getOffhandItem().copy(), 1);
        if (used.isEmpty()) return null;
        pearl.setItem(used);
        pearl.setDeltaMovement(plan.velocity());
        var data = MonsterVariants.data(pearl);
        data.putBoolean(PURSUIT, true);
        data.putDouble("landingX", plan.destination().x);
        data.putDouble("landingY", plan.destination().y);
        data.putDouble("landingZ", plan.destination().z);
        data.putLong(DEADLINE, level.getGameTime() + FLIGHT_LIMIT);
        if (!level.addFreshEntity(pearl)) {
            var remaining = source.restore(used);
            if (!remaining.isEmpty()) zombie.spawnAtLocation(remaining);
            return null;
        }
        var owner = MonsterVariants.data(zombie);
        owner.putUUID(PENDING, pearl.getUUID());
        owner.putLong(DEADLINE, data.getLong(DEADLINE));
        owner.putLong(READY_AT, level.getGameTime() + COOLDOWN);
        zombie.swing(InteractionHand.OFF_HAND);
        zombie.playSound(SoundEvents.ENDER_PEARL_THROW, 0.5F, 1);
        return () -> SpellAiAction.Session.Step.COMPLETE;
    }

    private static @Nullable Throw chooseThrow(ServerLevel level, Zombie zombie, LivingEntity target, Vec3 origin) {
        Vec3 near = zombie.position().subtract(target.position()).multiply(1, 0, 1).normalize();
        var anchor = target.position();
        for (int angle : new int[] {0, -70, 70, 180}) {
            var base = BlockPos.containing(anchor.add(near.yRot((float) Math.toRadians(angle)).scale(2.5)));
            for (int height : new int[] {0, 1, -1, 2, -2}) {
                var destination = Vec3.atBottomCenterOf(base.above(height));
                if (!RescueTerrain.safe(zombie, destination) || destination.distanceToSqr(zombie.position()) < 4
                        || destination.distanceToSqr(anchor) >= zombie.distanceToSqr(target)) continue;
                for (int extraTime : new int[] {0, 9}) {
                    int ticks = Math.max(5, (int) Math.ceil(origin.distanceTo(destination) / 1.3)) + extraTime;
                    var velocity = trajectory(origin, destination.add(0, -0.12, 0), ticks);
                    if (clearArc(level, zombie, origin, velocity, destination, ticks)) return new Throw(destination, velocity);
                }
            }
        }
        return null;
    }

    private static Vec3 trajectory(Vec3 origin, Vec3 end, int ticks) {
        double dragSum = (1 - Math.pow(DRAG, ticks)) / (1 - DRAG);
        double fall = GRAVITY * (ticks - dragSum) / (1 - DRAG);
        return end.subtract(origin).add(0, fall, 0).scale(1 / dragSum);
    }

    private static boolean clearArc(ServerLevel level, Zombie zombie, Vec3 origin, Vec3 velocity, Vec3 destination, int ticks) {
        if (velocity.lengthSqr() > 3.24) return false;
        Vec3 point = origin;
        for (int elapsed = 0; elapsed < ticks; elapsed++) {
            Vec3 next = point.add(velocity);
            if (!level.hasChunksAt(BlockPos.containing(point), BlockPos.containing(next))
                    || !level.getWorldBorder().isWithinBounds(BlockPos.containing(next))) return false;
            var hit = level.clip(new ClipContext(point, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, zombie));
            if (hit.getType() != HitResult.Type.MISS) {
                return hit.getDirection() == Direction.UP && hit.getLocation().distanceToSqr(destination) < 0.56;
            }
            point = next;
            velocity = velocity.scale(DRAG).add(0, -GRAVITY, 0);
        }
        return false;
    }

    public static boolean handles(ThrownEnderpearl pearl) {
        return pearl.level() instanceof ServerLevel && MonsterVariants.read(pearl).getBoolean(PURSUIT);
    }

    public static void expire(ThrownEnderpearl pearl) {
        if (handles(pearl) && pearl.level().getGameTime() >= MonsterVariants.read(pearl).getLong(DEADLINE)) pearl.discard();
    }

    public static void impact(ThrownEnderpearl pearl, HitResult hit) {
        var level = (ServerLevel) pearl.level();
        var data = MonsterVariants.read(pearl);
        if (pearl.getOwner() instanceof Zombie zombie && zombie.isAlive() && !zombie.isPassenger() && zombie.level() == level) {
            var owner = MonsterVariants.data(zombie);
            if (owner.hasUUID(PENDING) && owner.getUUID(PENDING).equals(pearl.getUUID()) && level.getGameTime() < data.getLong(DEADLINE)) {
                owner.remove(PENDING);
                var landing = new Vec3(data.getDouble("landingX"), data.getDouble("landingY"), data.getDouble("landingZ"));
                if (hit instanceof BlockHitResult block && block.getDirection() == Direction.UP
                        && hit.getLocation().distanceToSqr(landing) < 0.56 && RescueTerrain.safe(zombie, landing)) {
                    zombie.getNavigation().stop();
                    zombie.teleportTo(landing.x, landing.y, landing.z);
                    zombie.setDeltaMovement(Vec3.ZERO);
                    zombie.resetFallDistance();
                    zombie.playSound(SoundEvents.ENDERMAN_TELEPORT, 1, 1);
                }
            }
        }
        var point = hit.getLocation();
        level.sendParticles(ParticleTypes.PORTAL, point.x, point.y, point.z, 24, 0.25, 0.25, 0.25, 0.2);
        pearl.discard();
    }
}
