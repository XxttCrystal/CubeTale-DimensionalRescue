package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class FrostCommand extends IceSkills.Skill implements SpellIndicator.Layout {
    private static final int[] DISTANCES = {1, 2, 3, 5};
    private static final double MAX_STEP = 1;
    private static final double EPS = 1e-6;
    private static final double ROW_BEHIND = 1.65;
    FrostCommand() { super(SpellProperties.builder(CastMode.INSTANT).manaCost(10).cooldown(100)); }
    @Override public TargetRule targetRule() { return TargetRule.SELF; }
    @Override public double manaCost(LivingEntity caster, int level, int segment) { return caster.isShiftKeyDown() ? 10 : 45; }

    private static List<FrostGuard> guards(ServerPlayer p) {
        return IceEntities.state(p).guards.stream().filter(g -> g.isAlive() && g.level() == p.level()).toList();
    }

    // Summons materialize at the destination. Check the guard's footprint, never the route to it.
    @Nullable private static Vec3 summonSpot(LivingEntity p, Vec3 aim, boolean slam) {
        var size = IceEntities.GUARD.get().getDimensions();
        double r = size.width() * .5 - EPS;
        double range = slam ? FrostGuard.FALL : MAX_STEP;
        var query = new AABB(aim, aim).inflate(r, range + EPS, r);
        var supports = new ArrayList<AABB>();
        double highest = Double.NEGATIVE_INFINITY;
        for (var shape : p.level().getBlockCollisions(p, query)) {
            for (var box : shape.toAabbs()) {
                if (!box.intersects(query)) continue;
                supports.add(box);
                highest = Math.max(highest, box.maxY);
            }
        }
        if (slam) {
            // Ground snapping is optional for the slam, including over voids and under low ceilings.
            Vec3 landing = aim;
            double nearest = Double.POSITIVE_INFINITY;
            for (var box : supports) {
                double gap = Math.abs(box.maxY - aim.y);
                if (gap >= nearest) continue;
                var at = new Vec3(aim.x, box.maxY, aim.z);
                if (p.level().noBlockCollision(p, size.makeBoundingBox(at))) {
                    landing = at;
                    nearest = gap;
                }
            }
            return landing;
        }
        if (Math.abs(highest - aim.y) > MAX_STEP + EPS) return null;
        // Stand on the high side of a step. The center and corners may each be up to one block lower.
        double floor = Math.max(aim.y, highest) - MAX_STEP - EPS;
        if (!supported(supports, aim.x, aim.z, floor)) return null;
        for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2) {
            if (!supported(supports, aim.x + x * r, aim.z + z * r, floor)) return null;
        }
        return new Vec3(aim.x, highest, aim.z);
    }

    private static boolean supported(List<AABB> boxes, double x, double z, double floor) {
        for (var box : boxes) {
            if (box.maxY >= floor && x >= box.minX && x <= box.maxX && z >= box.minZ && z <= box.maxZ) return true;
        }
        return false;
    }

    @Nullable private static Vec3 formationSpot(LivingEntity p, Vec3 aim) {
        var at = SpellMovement.groundBelow(p, aim.add(0, 1.2, 0), 3.2);
        if (at == null) return null;
        var box = IceEntities.GUARD.get().getDimensions().makeBoundingBox(at);
        var path = at.subtract(p.position());
        if (SpellMovement.trace(p, path, path.length()).end().distanceToSqr(at) > .0025) return null;
        return box.maxY <= p.level().getMaxBuildHeight() && p.level().noBlockCollision(p, box)
                && p.level().getWorldBorder().isWithinBounds(box) && !p.level().containsAnyLiquid(box) ? at : null;
    }

    private static List<Vec3> plan(LivingEntity p, int count, boolean line) {
        Vec3 forward = IceCombat.facing(p);
        if (!line) {
            var at = summonSpot(p, p.position().add(forward.scale(DISTANCES[count])), count == 3);
            return at == null ? List.of() : List.of(at);
        }
        var row = new ArrayList<Vec3>();
        var center = p.position().subtract(forward.scale(ROW_BEHIND));
        var side = new Vec3(forward.z, 0, -forward.x);
        for (int i = 0; i < count; i++) {
            var at = formationSpot(p, center.add(side.scale((i - (count - 1) * .5) * 1.6)));
            if (at == null) return List.of();
            row.add(at);
        }
        return row;
    }

    @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
        var state = IceEntities.readiness(p);
        int count = state.count();
        boolean line = p.isShiftKeyDown();
        if (state.charging() || (line ? count == 0 : count >= DISTANCES.length)) return List.of();
        var spots = plan(p, count, line);
        var forward = IceCombat.facing(p);
        if (spots.isEmpty()) return List.of(IceSkills.blocked(line ? p.position()
                : p.position().add(forward.scale(DISTANCES[count]))));
        var areas = new ArrayList<SpellIndicator.Placed>();
        var size = IceEntities.GUARD.get().getDimensions();
        for (var at : spots) {
            areas.add(new SpellIndicator.Placed(SpellIndicator.ring(SpellIndicator.Anchor.TARGET,
                    size.width() * .5f, 0xDBFFD785), at));
            if (!line) {
                var arc = count < 2 ? SpellIndicator.cone(FrostGuard.REACH, 180, 0x3266DDFF)
                        : SpellIndicator.circle(SpellIndicator.Anchor.TARGET, FrostGuard.REACH, 0x3266DDFF);
                areas.add(new SpellIndicator.Placed(arc, at));
            } else {
                var path = SpellMovement.traceFrom(p, at, size, forward, FrostGuard.CHARGE_DISTANCE);
                float width = (float)(size.width() + 2 * FrostGuard.CHARGE_PADDING);
                areas.add(new SpellIndicator.Placed(SpellIndicator.line((float) path.distance(), width, 0x6261D9FF), at));
                areas.add(path.blocked() ? IceSkills.blocked(path.end()) :
                        new SpellIndicator.Placed(SpellIndicator.ring(SpellIndicator.Anchor.TARGET, .36f, 0xB68AF3FF), path.end()));
            }
        }
        return areas;
    }

    @Override CastResult prepare(ServerPlayer p, SpellCastContext ctx) {
        boolean line = sneaking(ctx);
        var current = guards(p);
        if (current.stream().anyMatch(FrostGuard::charging)) return reject(p, "charging");
        if (line && current.isEmpty()) return reject(p, "no_guards");
        if (!line && current.size() >= 4) return reject(p, "full_guards");
        if (plan(p, current.size(), line).isEmpty()) return reject(p, line ? "blocked" : "guard_ground");
        return CastResult.success();
    }

    @Override public void onResolve(SpellCastContext ctx) {
        var p = (ServerPlayer) ctx.caster();
        var current = guards(p);
        int count = current.size();
        boolean line = sneaking(ctx);
        var spots = plan(p, count, line);
        if (spots.isEmpty()) return;
        if (line) {
            var victims = new HashSet<UUID>();
            var direction = IceCombat.facing(p);
            IceFx.send(p, IceFx.Kind.LINE, p.position(), direction, null, count);
            for (int i = 0; i < count; i++) {
                var guard = current.get(i);
                guard.charge(p, spots.get(i), count, victims);
                int edges = (i == 0 ? 1 : 0) | (i == count - 1 ? 2 : 0);
                IceFx.send(guard, IceFx.Kind.RUSH, spots.get(i), direction, null, edges);
            }
        } else {
            FrostGuard guard = new FrostGuard(IceEntities.GUARD.get(), ctx.level());
            guard.summon(p, spots.getFirst(), count);
            if (ctx.level().addFreshEntity(guard)) {
                IceEntities.state(p).guards.add(guard);
                IceFx.send(p, IceFx.Kind.SUMMON, p.position(), spots.getFirst(), guard, count);
            }
        }
    }
}
