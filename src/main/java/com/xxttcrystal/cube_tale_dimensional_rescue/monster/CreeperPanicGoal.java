package com.xxttcrystal.cube_tale_dimensional_rescue.monster;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

final class CreeperPanicGoal extends Goal {
    private static final AttributeModifier SPEED = new AttributeModifier(DimensionalRescue.id("creeper_panic"), 0.75,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private final Creeper creeper;
    private Path path;
    private long nextSearch;

    CreeperPanicGoal(Creeper creeper) {
        this.creeper = creeper;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static boolean lowHealth(Creeper creeper) {
        return Vitality.getLogicalHealth(creeper) <= creeper.getMaxHealth() * 0.5;
    }

    @Override public boolean canUse() { return MonsterVariants.blocksSwell(creeper); }
    @Override public boolean canContinueToUse() { return canUse(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        var speed = creeper.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && !speed.hasModifier(SPEED.id())) speed.addTransientModifier(SPEED);
        creeper.getNavigation().stop();
        nextSearch = 0;
        tick();
    }

    @Override public void stop() {
        var speed = creeper.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SPEED.id());
        if (path != null && creeper.getNavigation().getPath() == path) creeper.getNavigation().stop();
        path = null;
    }

    @Override public void tick() {
        creeper.setSwellDir(-1);
        long now = creeper.level().getGameTime();
        if (now < nextSearch) return;
        nextSearch = now + 10;
        var enemy = creeper.getLastHurtByMob();
        if (!valid(enemy)) enemy = creeper.getTarget();
        if (path != null && creeper.getNavigation().getPath() == path && !path.isDone()
                && (!valid(enemy) || path.getTarget().distToCenterSqr(enemy.getX(), enemy.getY(), enemy.getZ()) > creeper.distanceToSqr(enemy))) return;
        if (path != null && creeper.getNavigation().getPath() == path) creeper.getNavigation().stop();
        path = null;
        Vec3 away = valid(enemy) ? creeper.position().subtract(enemy.position()).multiply(1, 0, 1).normalize() : Vec3.ZERO;
        if (away.lengthSqr() < 0.01) away = Vec3.directionFromRotation(0, creeper.getRandom().nextFloat() * 360);
        for (int distance : new int[] {7, 4}) {
            for (int turn : new int[] {0, -40, 40, -75, 75}) {
                BlockPos anchor = BlockPos.containing(creeper.position().add(away.yRot((float) Math.toRadians(turn)).scale(distance)));
                for (int offset : new int[] {0, 1, -1}) {
                    var point = Vec3.atBottomCenterOf(anchor.above(offset));
                    if (!RescueTerrain.safe(creeper, point) || valid(enemy) && point.distanceToSqr(enemy.position()) <= creeper.distanceToSqr(enemy)) continue;
                    var candidate = creeper.getNavigation().createPath(BlockPos.containing(point), 0);
                    if (safePath(candidate) && creeper.getNavigation().moveTo(candidate, 1)) {
                        path = creeper.getNavigation().getPath();
                        return;
                    }
                }
            }
        }
    }

    private boolean safePath(Path candidate) {
        if (candidate == null || !candidate.canReach()) return false;
        for (int index = 0; index < candidate.getNodeCount(); index++) {
            if (!RescueTerrain.safe(creeper, Vec3.atBottomCenterOf(candidate.getNode(index).asBlockPos()))) return false;
        }
        return true;
    }

    private boolean valid(LivingEntity entity) {
        return entity != null && entity.isAlive() && entity.level() == creeper.level() && TargetSelector.canLock(creeper, entity);
    }
}
