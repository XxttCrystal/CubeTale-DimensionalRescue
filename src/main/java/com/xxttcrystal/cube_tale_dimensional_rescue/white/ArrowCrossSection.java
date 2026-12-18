package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The projectile sweeps a disk perpendicular to its axis. Entity contacts use the continuous radius.
 * A wall must cover a strict majority of the disk at the same depth, even for oblique or very fast shots.
 */
final class ArrowCrossSection {
    static final double RADIUS = 1.3;
    private static final Vec3[] WALL_SAMPLES = wallSamples();
    private static final double EPSILON = 1e-10;
    private final Vec3 from, axis;
    private final double length;

    ArrowCrossSection(Vec3 from, Vec3 to) {
        this.from = from;
        this.length = from.distanceTo(to);
        this.axis = length > 0 ? to.subtract(from).scale(1 / length) : Vec3.ZERO;
    }

    // Opposite points split a central half-plane evenly. Give each pair a different direction and
    // equal-area annulus so no row of grid points jumps across the wall at once.
    private static Vec3[] wallSamples() {
        int pairs = 256;
        Vec3[] samples = new Vec3[pairs * 2];
        for (int i = 0; i < pairs; i++) {
            double theta = Math.PI * (i + .5) / pairs;
            int ring = (i * 159) % pairs; // Coprime stride distributes adjacent angles across the disk.
            double r = RADIUS * Math.sqrt((ring + .5) / pairs);
            Vec3 point = new Vec3(r * Math.cos(theta), r * Math.sin(theta), 0);
            samples[2 * i] = point;
            samples[2 * i + 1] = point.scale(-1);
        }
        return samples;
    }

    Vec3 wall(Entity arrow) {
        var boxes = new ArrayList<AABB>();
        var bounds = new AABB(from, from.add(axis.scale(length))).inflate(RADIUS);
        for (var shape : arrow.level().getBlockCollisions(arrow, bounds)) boxes.addAll(shape.toAabbs());
        double depth = stop(boxes);
        return Double.isFinite(depth) ? from.add(axis.scale(depth)) : null;
    }

    private record Span(double start, double end) {}
    private record Edge(double depth, int delta) {}

    double stop(List<AABB> boxes) {
        if (boxes.isEmpty() || length == 0) return Double.POSITIVE_INFINITY;
        Vec3 side = axis.cross(Math.abs(axis.y) > .95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(axis);
        var edges = new ArrayList<Edge>();
        var intervals = new ArrayList<Span>();
        for (Vec3 sample : WALL_SAMPLES) {
            Vec3 ray = from.add(side.scale(sample.x)).add(up.scale(sample.y));
            intervals.clear();
            for (AABB box : boxes) {
                Span span = through(ray, box);
                if (span != null) intervals.add(span);
            }
            intervals.sort(Comparator.comparingDouble(Span::start));
            double end = -1;
            for (Span span : intervals) {
                if (span.start > end) {
                    if (end >= 0) edges.add(new Edge(end, -1));
                    edges.add(new Edge(span.start, 1));
                }
                end = Math.max(end, span.end);
            }
            if (end >= 0) edges.add(new Edge(end, -1));
        }
        edges.sort(Comparator.comparingDouble(Edge::depth).thenComparingInt(Edge::delta));
        int cover = 0;
        for (Edge edge : edges) {
            cover += edge.delta;
            if (cover * 2 > WALL_SAMPLES.length) return edge.depth;
        }
        return Double.POSITIVE_INFINITY;
    }

    Vec3 contact(AABB box, Vec3 limit) {
        if (length == 0) return null;
        double end = Math.min(length, from.distanceTo(limit));
        AABB local = box.move(-from.x, -from.y, -from.z);
        // Project the infinite axis onto the box by clamping each coordinate. At any given axial
        // depth the resulting point is the closest to the axis in that slice of the box. The path
        // is piecewise linear, changing direction only at one of the six face planes.
        double[] cuts = new double[6];
        int count = 0;
        for (int i = 0; i < 3; i++) {
            double v = i == 0 ? axis.x : i == 1 ? axis.y : axis.z;
            if (Math.abs(v) < 1e-12) continue;
            cuts[count++] = (i == 0 ? local.minX : i == 1 ? local.minY : local.minZ) / v;
            cuts[count++] = (i == 0 ? local.maxX : i == 1 ? local.maxY : local.maxZ) / v;
        }
        Arrays.sort(cuts, 0, count);
        Vec3 prev = clamped(local, cuts[0]);
        for (int i = 1; i < count; i++) {
            Vec3 next = clamped(local, cuts[i]);
            double near = prev.dot(axis), far = next.dot(axis);
            if (near > end + EPSILON) break;
            if (far >= -EPSILON) {
                // The cross product removes the depth. Clip the remaining segment to the circle.
                Vec3 offset = prev.cross(axis), step = next.subtract(prev).cross(axis);
                double a = step.lengthSqr(), b = offset.dot(step), c = offset.lengthSqr() - RADIUS * RADIUS;
                double disc = b * b - a * c;
                if (a < 1e-20) {
                    if (c <= EPSILON) return from.add(axis.scale(Math.max(0, near)));
                } else if (disc >= -EPSILON * a) {
                    double root = Math.sqrt(Math.max(0, disc));
                    double enter = Math.max(0, (-b - root) / a), leave = Math.min(1, (-b + root) / a);
                    double first = Math.max(0, near + (far - near) * enter);
                    double last = Math.min(end, near + (far - near) * leave);
                    if (enter <= leave + EPSILON && first <= last + EPSILON) return from.add(axis.scale(first));
                }
            }
            prev = next;
        }
        return null;
    }

    private Vec3 clamped(AABB box, double t) {
        return new Vec3(Math.clamp(t * axis.x, box.minX, box.maxX), Math.clamp(t * axis.y, box.minY, box.maxY),
                Math.clamp(t * axis.z, box.minZ, box.maxZ));
    }

    // Slab intervals avoid tunneling through panes, thin slabs and partial collision shapes.
    private Span through(Vec3 start, AABB box) {
        double near = 0, far = length;
        for (int i = 0; i < 3; i++) {
            double a = i == 0 ? start.x : i == 1 ? start.y : start.z;
            double v = i == 0 ? axis.x : i == 1 ? axis.y : axis.z;
            double lo = i == 0 ? box.minX : i == 1 ? box.minY : box.minZ;
            double hi = i == 0 ? box.maxX : i == 1 ? box.maxY : box.maxZ;
            if (Math.abs(v) < 1e-10) {
                if (a < lo || a >= hi) return null;
            } else {
                double b = (lo - a) / v, c = (hi - a) / v;
                near = Math.max(near, Math.min(b, c));
                far = Math.min(far, Math.max(b, c));
                if (near >= far) return null;
            }
        }
        return new Span(near, far);
    }
}
