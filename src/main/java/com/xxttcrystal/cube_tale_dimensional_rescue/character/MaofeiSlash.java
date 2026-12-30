package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class MaofeiSlash {
    static final int RADIUS = 3, ANGLE = 120;
    private MaofeiSlash() {}

    // Use the player's full collision box. Stop on the first blocked axis instead of sliding along a wall.
    static Vec3 destination(LivingEntity p) {
        Vec3 step = Vec3.directionFromRotation(0, p.getYRot()).scale(.1);
        var box = p.getBoundingBox();
        for (int i = 0; i < 15; i++) {
            var delta = Entity.collideBoundingBox(p, step, box, p.level(), List.of());
            if (delta.distanceToSqr(step) > 1e-9) return p.position().add(step.scale(i));
            box = box.move(step);
        }
        return p.position().add(step.scale(15));
    }

    static void cast(ServerPlayer p) {
        float before = p.getHealth();
        p.setHealth(Math.max(Float.MIN_VALUE, before - Math.min(before * .1f, 10)));
        double spent = Math.clamp(before - p.getHealth(), 0f, 10f);
        var end = destination(p);
        p.connection.teleport(end.x, end.y, end.z, p.getYRot(), p.getXRot());
        var level = p.serverLevel();
        var forward = Vec3.directionFromRotation(0, p.getYRot());
        var snapshot = OffensiveSnapshot.capture(p);
        float damage = AttributeMath.amount(1.5 * Maofei.fireAttack(p) * (1 + spent * .1));
        for (var q : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(end, 6, 3, 6), q -> IceCombat.enemy(p, q))) {
            var delta = q.position().subtract(end).multiply(1, 0, 1);
            if (delta.horizontalDistanceSqr() > RADIUS * RADIUS || Math.abs(q.getY() - end.y) > 1.5
                    || forward.dot(delta) < Math.cos(Math.toRadians(ANGLE * .5)) * delta.length() || !p.hasLineOfSight(q)) continue;
            SpellDamage.hurt(q, DamageHelper.source(level, ModDamageTypes.FIRE, null, p, p, null, snapshot), damage);
        }
        for (int i = -18; i <= 18; i++) {
            var at = end.add(forward.yRot((float)Math.toRadians(i * ANGLE / 36.0)).scale(RADIUS)).add(0, .95 + .02 * i, 0);
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 2, .04, .04, .04, .01);
        }
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, .9f, 1.1f);
    }
}
