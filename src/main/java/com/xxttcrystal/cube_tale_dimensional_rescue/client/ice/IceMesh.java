package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** One batched, depth-tested mesh. Coordinates are local to the model or relative to the camera. */
final class IceMesh {
    static final RenderType ARMOR = RenderType.create("rescue_ice_armor",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 32768, false, false,
            RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setCullState(RenderStateShard.NO_CULL).createCompositeState(false));
    static final RenderType MIST = RenderType.create("rescue_ice_crystal",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, true,
            RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    static final int WHITE = 0xffedffff, PALE = 0xff9df3ff, CYAN = 0xff39dbff, BLUE = 0xff468bfa,
            DARK = 0xff1e3464, INK = 0xff101d3c, STEEL = 0xff4672a0, GOLD = 0xffffd478;
    static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0);
    private final VertexConsumer output;
    private final Matrix4f pose;
    private final Vec3 origin;

    IceMesh(VertexConsumer output, Matrix4f pose) { this(output, pose, Vec3.ZERO); }
    IceMesh(VertexConsumer output, Matrix4f pose, Vec3 origin) {
        this.output = output;
        this.pose = pose;
        this.origin = origin;
    }

    boolean nearEye(Vec3 point) { return point.distanceToSqr(origin) < 1.21; }

    static int fade(int color, double amount) {
        return ((int) ((color >>> 24) * Math.clamp(amount, 0, 1)) << 24) | (color & 0xffffff);
    }

    static int shade(int color, double f) {
        return (color & 0xff000000) | ((int) ((color >> 16 & 255) * f) << 16)
                | ((int) ((color >> 8 & 255) * f) << 8) | (int) ((color & 255) * f);
    }

    static Vec3 radial(double angle) { return new Vec3(Math.sin(angle), 0, Math.cos(angle)); }
    static double ease(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    private void vertex(Vec3 p, int color) {
        output.addVertex(pose, (float) (p.x - origin.x), (float) (p.y - origin.y), (float) (p.z - origin.z)).setColor(color);
    }

    void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        vertex(a, color);
        vertex(b, color);
        vertex(c, color);
        vertex(d, color);
    }

    void ribbon(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int first, int last) {
        vertex(a, first);
        vertex(b, first);
        vertex(c, last);
        vertex(d, last);
    }

    void box(Vec3 center, double width, double height, double depth, int color) {
        Vec3 bottom = center.add(0, -height / 2, 0);
        prism(bottom, bottom.add(0, height, 0), EAST.scale(width / 2), new Vec3(0, 0, depth / 2), color);
    }

    void rod(Vec3 a, Vec3 b, double width, int color) {
        Vec3 axis = b.subtract(a).normalize();
        Vec3 u = axis.cross(Math.abs(axis.y) > .94 ? EAST : UP).normalize().scale(width * .5);
        prism(a, b, u, axis.cross(u), color);
    }

    void prism(Vec3 a, Vec3 b, Vec3 u, Vec3 v, int color) {
        Vec3 u0 = u.add(v), u1 = u.subtract(v);
        Vec3 p0 = a.add(u0), p1 = a.subtract(u1), p2 = a.subtract(u0), p3 = a.add(u1);
        Vec3 q0 = b.add(u0), q1 = b.subtract(u1), q2 = b.subtract(u0), q3 = b.add(u1);
        quad(p0, q0, q1, p1, shade(color, .91));
        quad(p1, q1, q2, p2, shade(color, .7));
        quad(p2, q2, q3, p3, shade(color, .84));
        quad(p3, q3, q0, p0, shade(color, .77));
        quad(p0, p1, p2, p3, shade(color, .58));
        quad(q0, q1, q2, q3, color);
    }

    void crystal(Vec3 center, Vec3 axis, double radius, int color) {
        Vec3 normal = axis.normalize();
        Vec3 u = normal.cross(Math.abs(normal.y) > .95 ? EAST : UP).normalize().scale(radius);
        Vec3 v = normal.cross(u);
        Vec3 tip = center.add(axis), base = center.subtract(axis);
        for (int i = 0; i < 4; i++) {
            Vec3 p = center.add(u), q = center.add(v);
            quad(tip, p, q, tip, shade(color, 1 - i * .084));
            quad(base, p, q, base, shade(color, .55 + i * .1));
            var next = u.reverse();
            u = v;
            v = next;
        }
    }

    void ring(Vec3 center, double radius, double width, int sides, double phase, double span, int color) {
        double inner = Math.max(0, radius - width);
        Vec3 dir = radial(phase);
        for (int i = 1; i <= sides; i++) {
            Vec3 next = radial(phase + span * i / sides);
            quad(center.add(dir.scale(radius)), center.add(next.scale(radius)),
                    center.add(next.scale(inner)), center.add(dir.scale(inner)), color);
            dir = next;
        }
    }
}
