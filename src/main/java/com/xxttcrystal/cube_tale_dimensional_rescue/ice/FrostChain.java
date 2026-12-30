package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IcePassives;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class FrostChain extends IceSkills.Skill implements SpellIndicator.Layout {
    private static final int ALLY_RANGE = 42, ENEMY_RANGE = 64;
    private static final TargetingSpec ENEMY = TargetingSpec.entity(ENEMY_RANGE).filtered(IceCombat::damageTarget);
    private static final TargetRule RULE = TargetRule.of(TargetingSpec.entity(ENEMY_RANGE).filtered((p, other) ->
            p.isShiftKeyDown() ? IceCombat.damageTarget(p, other) : IceCombat.ally(p, other)),
            SpellIndicator.tether(0xDA5ABFFF)).withSelector(ctx -> select(ctx.caster()));

    FrostChain() { super(SpellProperties.builder(CastMode.INSTANT).manaCost(55).cooldown(300).charges(2, 40)); }
    @Override public TargetRule targetRule() { return RULE; }

    public static SpellTarget select(LivingEntity caster) {
        if (caster.isShiftKeyDown()) return TargetSelector.acquire(caster, ENEMY);
        Vec3 eye = caster.getEyePosition(), look = caster.getLookAngle();
        return caster.level().players().stream().filter(p -> IceCombat.ally(caster, p)
                        && p.distanceToSqr(caster) <= ALLY_RANGE * ALLY_RANGE
                        && p.getEyePosition().subtract(eye).normalize().dot(look) >= Math.sqrt(.5)
                        && caster.hasLineOfSight(p))
                .min(Comparator.<Player,Boolean>comparing(p -> !PlayerRescue.downed(p))
                        .thenComparingDouble(p -> p.distanceToSqr(caster)).thenComparing(Player::getUUID))
                .<SpellTarget>map(SpellTarget.EntityTarget::of).orElse(SpellTarget.NONE);
    }

    @Override public SpellTarget previewTarget(LivingEntity caster, int level, int segment) { return select(caster); }

    @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
        boolean hostile = p.isShiftKeyDown();
        var areas = new ArrayList<SpellIndicator.Placed>(2);
        var reach = hostile ? SpellIndicator.ring(SpellIndicator.Anchor.CASTER, ENEMY_RANGE, 0x9657B8FF)
                : SpellIndicator.cone(ALLY_RANGE, 90, 0x3657B8FF);
        areas.add(new SpellIndicator.Placed(reach, p.position()));
        if (target instanceof SpellTarget.EntityTarget lock && lock.resolve(p.level()) instanceof LivingEntity subject) {
            var end = hostile && ActionRestrictions.controlImmune(subject) ? null : destination(p, subject, hostile);
            areas.add(end == null ? IceSkills.blocked(subject.position())
                    : new SpellIndicator.Placed(SpellIndicator.circle(SpellIndicator.Anchor.TARGET,
                            Math.max(.36f, subject.getBbWidth() * .5f), hostile ? 0x6D57DEFF : 0x65FFD982), end));
        }
        return areas;
    }

    @Nullable private static Vec3 destination(LivingEntity p, LivingEntity target, boolean hostile) {
        if (hostile && target instanceof IceStatue) return target.position();
        Vec3 dir = IceCombat.facing(p);
        double offset = IceCombat.offset(dir, (p.getBbWidth() + target.getBbWidth()) / 2.0, hostile ? 5 : .75);
        Vec3 desired = p.position().add(dir.scale(offset));
        // Prefer the caster's floor. On a cliff the same X/Z may instead be on the target's level.
        Vec3 end = SpellMovement.groundBelow(target, desired.add(0, 1.25, 0), 3.5);
        if (end != null && canPull(target, end)) return end;
        double top = Math.max(desired.y + 1.25, target.getY() + .05);
        double bottom = Math.min(desired.y - 2.25, target.getY());
        if (top == desired.y + 1.25 && bottom == desired.y - 2.25) return null;
        Vec3 other = SpellMovement.groundBelow(target, new Vec3(desired.x, top, desired.z), top - bottom + .05);
        return other != null && !other.equals(end) && canPull(target, other) ? other : null;
    }

    /** Shared by the indicator, pre-cast check and delayed pull. Never move the entity during prediction. */
    private static boolean canPull(LivingEntity target, Vec3 end) {
        Vec3 start = target.position();
        Vec3 delta = end.subtract(start);
        if (delta.lengthSqr() > 70 * 70 || !SpellMovement.canStandAt(target, end)) return false;
        var body = target.getDimensions(Pose.STANDING).makeBoundingBox(end);
        if (target.level().containsAnyLiquid(body) || !target.level().noCollision(target, body)) return false;
        if (!SpellMovement.trace(target, delta, delta.length()).blocked()) return true;
        if (Math.abs(delta.y) < 1e-6) return false;

        // A downward diagonal immediately intersects the source ledge. An upward one hits the
        // destination lip. Sweep the full body over the higher floor, never above both endpoints.
        Vec3 corner = delta.y > 0 ? new Vec3(start.x, end.y, start.z) : new Vec3(end.x, start.y, end.z);
        Vec3 first = corner.subtract(start), last = end.subtract(corner);
        return !SpellMovement.trace(target, first, first.length()).blocked()
                && !SpellMovement.traceFrom(target, corner, target.getDimensions(target.getPose()),
                        last, last.length()).blocked();
    }

    @Override CastResult prepare(ServerPlayer player, SpellCastContext ctx) {
        if (!(ctx.targetEntity() instanceof LivingEntity target)
                || !(select(player) instanceof SpellTarget.EntityTarget picked) || !picked.uuid().equals(target.getUUID()))
            return CastResult.fail(CastFailure.NO_TARGET);
        if (sneaking(ctx) && ActionRestrictions.controlImmune(target)) return reject(player, "immune");
        var end = destination(player, target, sneaking(ctx));
        if (end == null) return reject(player, "blocked");
        ctx.data().putDouble("x", end.x);
        ctx.data().putDouble("y", end.y);
        ctx.data().putDouble("z", end.z);
        return CastResult.success();
    }

    @Override public void onResolve(SpellCastContext ctx) {
        var caster = (ServerPlayer) ctx.caster();
        var target = (LivingEntity) ctx.targetEntity();
        Vec3 end = new Vec3(ctx.data().getDouble("x"), ctx.data().getDouble("y"), ctx.data().getDouble("z"));
        boolean hostile = sneaking(ctx);
        IceFx.send(caster, hostile ? IceFx.Kind.HOOK : IceFx.Kind.LINK, target.getBoundingBox().getCenter(),
                end.add(0, target.getBbHeight() * .5, 0), target, 1);
        IceEntities.state(caster).pulls.add(new Pull(target.getUUID(), end, hostile, ctx.level().getGameTime(),
                IceCombat.attack(caster) * .8));
    }

    static final class Pull {
        private final UUID target;
        private final Vec3 end;
        private final boolean hostile;
        private final long start;
        private final double damage;
        private boolean alreadyCold;

        Pull(UUID target, Vec3 end, boolean hostile, long start, double damage) {
            this.target = target;
            this.end = end;
            this.hostile = hostile;
            this.start = start;
            this.damage = damage;
        }

        boolean finished(ServerPlayer p) {
            long age = p.level().getGameTime() - start;
            if (age > 9 || !(p.serverLevel().getEntity(target) instanceof LivingEntity victim)
                    || (hostile && !TargetSelector.canLock(p, victim))) return true;
            if (age < 5) return false;
            if (hostile ? !IceCombat.damageTarget(p, victim) : !IceCombat.ally(p, victim)) return true;
            if (age == 5 && !(victim instanceof IceStatue)) {
                if ((hostile && ActionRestrictions.controlImmune(victim)) || !canPull(victim, end)) return true;
                IceCombat.move(victim, end);
                if (!hostile) {
                    rescue(p, (ServerPlayer) victim);
                    return true;
                }
                alreadyCold = victim.hasEffect(ColdEffects.CHILL);
            }
            if (hostile && (age & 1) == 1) {
                IceCombat.hit(p, victim, ModDamageTypes.WATER, damage, false);
                if (age == 9 && !(victim instanceof IceStatue)) IceCombat.chill(p, victim, 120, 40, alreadyCold);
            }
            return age >= 9;
        }
    }

    private static void rescue(ServerPlayer caster, ServerPlayer ally) {
        IcePassives.grantShield(ally);
        IceCombat.absorb(ally, caster.getMaxHealth() * .35);
        if (PlayerRescue.downed(ally)) {
            PlayerRescue.assist(ally, .5);
        } else if (normalEnergy(caster) && normalEnergy(ally)) {
            double half = (Mana.get(caster) + Mana.get(ally)) * .5;
            Mana.setWithOverflow(caster, half);
            Mana.setWithOverflow(ally, half);
        }
    }

    private static boolean normalEnergy(ServerPlayer p) {
        return Mana.isEnabled(p) && !BlackDragonBoss.isBlackDragon(p)
                && !com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao.owner(p)
                && !p.getTags().contains("cube_tale_special_energy");
    }
}
