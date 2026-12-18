package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import java.util.List;
import java.util.Random;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Offline regression checks against the actual swept disk. Does not start Minecraft. */
public final class ArrowCrossSectionCheck {
    private static int checks;

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError("Case " + checks + " failed: " + label);
        checks++;
    }

    public static void main(String[] args) {
        Vec3 end = new Vec3(0, 0, 64);
        var disk = new ArrowCrossSection(Vec3.ZERO, end);
        var left = new AABB(-3, -3, 8, 0, 3, 9);
        var right = new AABB(0, -3, 8, 3, 3, 9);
        check(disk.stop(List.of(left, right)) == 8, "two halves at same depth");
        check(Double.isInfinite(disk.stop(List.of(left, right.move(0, 0, 1)))), "disjoint depths");
        check(Double.isInfinite(disk.stop(List.of(left, left, left))), "overlapping components counted once");
        check(disk.stop(List.of(left, right.move(0, 0, .98))) == 8.98, "overlap 0.02");
        check(disk.stop(List.of(new AABB(-3, -3, 31.4, 3, 3, 31.401))) == 31.4, "thin wall");
        check(disk.stop(List.of(new AABB(-3, -3, 8, .01, 3, 9))) == 8, "half plus 0.01");
        check(disk.contact(new AABB(1.299, -.25, 4, 1.8, .25, 5), end) != null, "grazing radius 1.299");
        check(disk.contact(new AABB(1.301, -.25, 4, 1.8, .25, 5), end) == null, "outside radius");
        check(disk.contact(new AABB(-.5, -.5, 9, .5, .5, 10), new Vec3(0, 0, 8.999)) == null, "wall limit");
        check(disk.contact(new AABB(1.02, 1.02, 2, 2, 2, 3), end) == null, "outside disk but inside square");
        check(disk.contact(new AABB(0, 0, -1, 1, 1, -.001), end) == null, "behind launch");
        check(Vec3.ZERO.equals(disk.contact(new AABB(-1, -1, -1, 1, 1, 1), end)), "start within box");
        Vec3 diagonal = new Vec3(6, 0, 8);
        var oblique = new ArrowCrossSection(Vec3.ZERO, diagonal);
        var edge = new AABB(4, -.5, 1, 5, .5, 5);
        Vec3 hit = oblique.contact(edge, diagonal);
        // First contact is on the x=4 face where 0.8x - 0.6z = 1.3.
        check(hit != null && Math.abs(hit.length() - (2.4 + .8 * 1.9 / .6)) < 1e-8, "oblique edge");
        for (int degree = 0; degree < 360; degree += 5) {
            double a = Math.toRadians(degree);
            Vec3 v = new Vec3(0, Math.sin(a), Math.cos(a));
            var section = new ArrowCrossSection(v.scale(-6), v.scale(6));
            check(Double.isInfinite(section.stop(List.of(new AABB(-.5, -.5, -.5, .5, .5, .5)))), "cube " + degree);
            check(Double.isInfinite(section.stop(List.of(new AABB(-2, -2, -2, 0, 2, 2)))), "half " + degree);
            check(Double.isFinite(section.stop(List.of(new AABB(-2, -2, -2, .01, 2, 2)))), "majority " + degree);
        }
        Random random = new Random(5083);
        for (int i = 0; i < 1000; i++) {
            Vec3 v = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
            Vec3 side = v.cross(Math.abs(v.y) < .95 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize();
            Vec3 target = v.scale(32), point = v.scale(16);
            var sweep = new ArrowCrossSection(Vec3.ZERO, target);
            var small = AABB.ofSize(point, .2, .2, .2);
            Vec3 contact = sweep.contact(small, target);
            double first = 16 - .1 * (Math.abs(v.x) + Math.abs(v.y) + Math.abs(v.z));
            check(contact != null && Math.abs(contact.length() - first) < 1e-8, "near corner " + i);
            check(sweep.contact(AABB.ofSize(point.add(side.scale(1.299)), .001, .001, .001), target) != null,
                    "grazing " + i);
            check(sweep.contact(AABB.ofSize(point.add(side.scale(1.301)), .001, .001, .001), target) == null,
                    "miss " + i);
        }
        System.out.println("White arrow geometry passed: " + checks + " checks");
    }
}
