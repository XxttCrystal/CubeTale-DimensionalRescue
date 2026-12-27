package com.xxttcrystal.cube_tale_dimensional_rescue.one36;

import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class Poltergeist extends One36.Skill {
    private static final Supplier<AttachmentType<Double>> DISTANCE = One36.TYPES.register("poltergeist_distance",
            () -> AttachmentType.builder(() -> 0D).sync((h, p) -> h == p, ByteBufCodecs.DOUBLE).build());
    private static final Supplier<AttachmentType<Hold>> HOLD = One36.TYPES.register("poltergeist_hold",
            () -> AttachmentType.builder(Hold::new).build());
    private static final TargetRule LOCK = TargetRule.of(TargetingSpec.entity(32).unlocked(),
            SpellIndicator.tether(0xE784EDFF));
    private static final double MAX_SPEED = 1.35;
    private static final int DURATION = 120;

    static final Supplier<Spell> FACTORY = Poltergeist::new;

    private Poltergeist() {
        super(SpellProperties.builder(CastMode.CONTINUOUS).manaCost(36).cooldown(320).chantTicks(DURATION)
                .resolveInterval(1).interrupt(SpellInterruptRules.NONE).channelInterrupt(SpellInterruptRules.NONE));
    }
    @Override public TargetRule targetRule() { return LOCK; }
    @Override public boolean fixedChannelTicks() { return true; }
    @Override public boolean resolveAtChannelStart() { return true; }
    @Override public double manaCost(int level, int segment) { return 36D / 20; }
    @Override public double manaCost(SpellCastContext ctx) {
        // [0,120) has 120 paid movement impulses. The pipeline also visits the closing boundary.
        return ctx.resolveCount() < DURATION ? super.manaCost(ctx) : 0;
    }

    public static double distance(Player p) {
        var result = p.getExistingDataOrNull(DISTANCE);
        return result == null ? 0 : result;
    }
    static void adjust(ServerPlayer p, int step) {
        if (distance(p) > 0) p.setData(DISTANCE, Math.clamp(distance(p) + step, 2, 32));
    }

    private static LivingEntity bottom(LivingEntity target) {
        while (target.getVehicle() instanceof LivingEntity mount) target = mount;
        return target;
    }

    static boolean fixed(LivingEntity target) {
        return ActionRestrictions.controlImmune(target) || !target.isPushable() || target.isPassenger();
    }

    @Override CastResult check(ServerPlayer p, SpellCastContext ctx) {
        if (!(ctx.targetEntity() instanceof LivingEntity target) || !One36.valid(target)
                || !One36.valid(bottom(target)) || bottom(target) == p || !TargetSelector.canLock(p, bottom(target)))
            return CastResult.fail(CastFailure.NO_TARGET);
        return CastResult.success();
    }

    private static final class Hold {
        LivingEntity selected, root, moving;
        Vec3 lastPosition, lastVelocity;
        boolean pullSelf;
        int castId;

        void start(ServerPlayer p, LivingEntity target, int id) {
            selected = target;
            root = bottom(target);
            pullSelf = fixed(root);
            moving = pullSelf ? p : root;
            castId = id;
            lastPosition = moving.position();
            lastVelocity = moving.getDeltaMovement();
            p.setData(DISTANCE, Math.clamp(p.getEyePosition().distanceTo(root.getBoundingBox().getCenter()), 2, 32));
            p.level().playSound(null, root.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, .5F, 1.6F);
            if (target instanceof ServerPlayer mate && SpellRelations.isAlly(p, mate))
                mate.displayClientMessage(One36.text("escape"), true);
        }
        boolean valid(ServerPlayer p) {
            return One36.valid(selected) && One36.valid(root) && bottom(selected) == root && root.level() == p.level()
                    && selected.level() == p.level() && TargetSelector.canLock(p, root)
                    && !(selected.isShiftKeyDown() && SpellRelations.isAlly(p, selected))
                    && !(root.isShiftKeyDown() && SpellRelations.isAlly(p, root));
        }

        private Vec3 goal(ServerPlayer p) {
            if (pullSelf) return root.getBoundingBox().getCenter();
            Vec3 eye = p.getEyePosition(), want = eye.add(p.getLookAngle().scale(distance(p)));
            var hit = p.level().clip(new ClipContext(eye, want, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() == HitResult.Type.MISS) return want;
            return hit.getLocation().relative(hit.getDirection(),
                    hit.getDirection().getAxis().isVertical() ? root.getBbHeight() / 2 + .02 : root.getBbWidth() / 2 + .02);
        }

        void step(ServerPlayer p) {
            Vec3 from = moving.getBoundingBox().getCenter();
            Vec3 desired = goal(p).subtract(from);
            double length = desired.length();
            double stop = pullSelf ? .1 + (root.getBbWidth() + p.getBbWidth()) * .5 : 0;
            Vec3 velocity = desired.normalize().scale(Math.min(MAX_SPEED, Math.max(0, length - stop) * .38));
            // Clip every passenger's swept box, including headroom. No moveTo or temporary noPhysics.
            velocity = clip(moving, velocity);
            if (moving.isVehicle()) for (var rider : moving.getIndirectPassengers()) velocity = clip(rider, velocity);
            lastPosition = moving.position();
            lastVelocity = velocity;
            moving.setDeltaMovement(velocity);
            // Mob.travel skips integration for NoAI entities. Use the vanilla collision mover once here,
            // leaving ordinary mob travel and player prediction in charge of their own physics.
            if (moving instanceof Mob mob && mob.isNoAi()) moving.move(MoverType.SELF, velocity);
            moving.hurtMarked = true;
            if (p.tickCount % 3 == 0) Scene.send(p.serverLevel(), p, 3, root.getBoundingBox().getCenter(), 0, root.getId(), 7);
        }
        private static Vec3 clip(Entity entity, Vec3 velocity) {
            return Entity.collideBoundingBox(entity, velocity, entity.getBoundingBox(), entity.level(), List.of());
        }

        void release(ServerPlayer p) {
            if (moving.isAlive() && moving.level() == p.level()) {
                Vec3 actual = moving.position().subtract(lastPosition);
                // A release request may precede the controlled entity's next movement tick.
                if (actual.lengthSqr() < 1e-8) actual = lastVelocity;
                if (actual.lengthSqr() > MAX_SPEED * MAX_SPEED) actual = actual.normalize().scale(MAX_SPEED);
                moving.setDeltaMovement(clip(moving, actual));
                moving.hurtMarked = true;
            }
            Scene.send(p.serverLevel(), p, 3, root.position(), 0, root.getId(), 0);
        }
    }

    @Override public boolean canContinue(SpellCastContext ctx) {
        if (!(ctx.caster() instanceof ServerPlayer p) || !One36.active(p)) return false;
        var hold = p.getExistingDataOrNull(HOLD);
        return hold != null && hold.castId == ctx.castId() && hold.valid(p);
    }

    @Override public void onResolve(SpellCastContext ctx) {
        if (ctx.resolveCount() > DURATION) return;
        var p = (ServerPlayer)ctx.caster();
        var hold = p.getData(HOLD);
        if (ctx.resolveCount() == 1) hold.start(p, (LivingEntity)ctx.targetEntity(), ctx.castId());
        hold.step(p);
    }

    @Override public void onComplete(SpellCastContext ctx, CastEndReason reason) {
        if (!(ctx.caster() instanceof ServerPlayer p)) return;
        var hold = p.getExistingDataOrNull(HOLD);
        if (hold != null && hold.castId == ctx.castId()) {
            hold.release(p);
            p.removeData(HOLD);
            p.removeData(DISTANCE);
        }
    }
}
