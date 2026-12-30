package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static java.lang.Math.*;

/** Colour-only ribbons, in world space, with depth testing and no depth writes. */
final class ScorePen {
    static final int PAPER = 0xFFF8DA, GOLD = 0xFFCE74, PEARL = 0xF8FCFF, INK = 0x100D21;
    static final RenderType FX = RenderType.create("lanmao_music", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 262144, false, false, RenderType.CompositeState.builder()
            .setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setCullState(RenderStateShard.NO_CULL)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).createCompositeState(false));

    final VertexConsumer out;
    final Matrix4f pose;
    final Vec3 origin, eye, right, up;
    ScorePen(VertexConsumer out, Matrix4f pose, Vec3 origin, Vec3 eye, Vec3 right, Vec3 up) {
        this.out = out;
        this.pose = pose;
        this.origin = origin;
        this.eye = eye;
        this.right = right;
        this.up = up;
    }
    static int tone(boolean red, boolean dark) { return red ? (dark ? 0xF42C5F : 0xFF566C) : dark ? 0x5962FF : 0x569AFF; }
    static int gleam(boolean red) { return red ? 0xFFB3A3 : 0xA4EBFF; }
    static int outline(boolean dark) { return dark ? INK : PEARL; }
    static Vec3 radial(double angle) { return new Vec3(cos(angle), 0, sin(angle)); }
    private void vertex(Vec3 p, int rgb, double alpha) {
        out.addVertex(pose, (float)(p.x - origin.x), (float)(p.y - origin.y), (float)(p.z - origin.z))
                .setColor((int)(255 * clamp(alpha, 0, 1)) << 24 | rgb);
    }
    void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, double alpha) {
        vertex(a, rgb, alpha); vertex(b, rgb, alpha); vertex(c, rgb, alpha); vertex(d, rgb, alpha);
    }
    void line(Vec3 a, Vec3 b, double width, int rgb, double alpha) {
        if (width <= 0 || alpha <= .002) return;
        Vec3 edge = a.subtract(eye).cross(b.subtract(eye)).normalize().scale(width * .5);
        quad(a.add(edge), a.subtract(edge), b.subtract(edge), b.add(edge), rgb, alpha);
    }
    void gleaming(Vec3 a, Vec3 b, double width, int color, double alpha) {
        line(a, b, width * 3.5, color, alpha * .15);
        line(a, b, width, color, alpha);
    }
    private void rect(Vec3 center, Vec3 x, Vec3 y, double x0, double y0, double x1, double y1, int rgb, double alpha) {
        Vec3 a = center.add(x.scale(x0)).add(y.scale(y0)), dx = x.scale(x1 - x0), dy = y.scale(y1 - y0);
        quad(a, a.add(dx), a.add(dx).add(dy), a.add(dy), rgb, alpha);
    }
    void sparkle(Vec3 at, double size, int rgb, double alpha) {
        var x = right.scale(size);
        var y = up.scale(size);
        quad(at.add(x), at.add(y.scale(.13)), at.subtract(x), at.subtract(y.scale(.13)), rgb, alpha);
        quad(at.add(y.scale(1.5)), at.add(x.scale(.12)), at.subtract(y.scale(1.5)), at.subtract(x.scale(.12)), rgb, alpha);
        rect(at, x, y, -.16, -.16, .16, .16, PEARL, alpha);
    }
    // Filled disc with softly feathered edge, rendered as a fan of quads. No textures are stretched in perspective.
    void disc(Vec3 at, double radius, int color, double inside, double outside, int steps) {
        Vec3 a = at.add(right.scale(radius));
        for (int i = 1; i <= steps; i++) {
            double t = i * TAU / steps;
            Vec3 b = at.add(right.scale(radius * cos(t))).add(up.scale(radius * sin(t)));
            vertex(at, color, inside); vertex(a, color, outside); vertex(b, color, outside); vertex(at, color, inside);
            a = b;
        }
    }
    void orb(Vec3 at, double r, double age, boolean red, boolean dark, double alpha) {
        int color = tone(red, dark), edge = outline(dark);
        disc(at, r * 1.75, color, .47 * alpha, 0, 20);
        disc(at, r, color, .10 * alpha, .37 * alpha, 24);
        Vec3 a = at.add(right.scale(r));
        for (int i = 1; i <= 32; i++) {
            double t = TAU * i / 32;
            Vec3 b = at.add(right.scale(r * cos(t))).add(up.scale(r * sin(t)));
            double hot = pow(.5 + .5 * sin(t * 3 - age * .35), 4);
            line(a, b, r * (.052 + .055 * hot), gleam(red), alpha * (.43 + .35 * hot));
            if (hot > .47) line(a, b, r * .052, PEARL, alpha * hot);
            a = b;
        }
        double glint = age * .067 + .63;
        sparkle(at.add(right.scale(r * cos(glint))).add(up.scale(r * sin(glint))), r * .29, PEARL, alpha);
        sparkle(at.add(right.scale(-r * .58)).add(up.scale(r * .62)), r * .14, gleam(red), alpha * .9);
        note(at, r, .08 * sin(age * .21) - .11, color, edge, gleam(red), alpha);
    }
    // A sloping notehead and single stem. The one-pixel rim carries polarity independently of the orb colour.
    void note(Vec3 at, double r, double tilt, int color, int edge, int light, double alpha) {
        var x = right.scale(cos(tilt)).add(up.scale(sin(tilt))).scale(r / 10);
        var y = up.scale(cos(tilt)).subtract(right.scale(sin(tilt))).scale(r / 10);
        rect(at, x, y, .2, -3, 3.3, 7.5, edge, alpha);
        rect(at, x, y, -4.6, -6.1, 1.9, -1.6, edge, alpha);
        rect(at, x, y, -3.3, -7.1, 1, -1, edge, alpha);
        rect(at, x, y, -.9, -5, 3.3, -1.1, edge, alpha);
        rect(at, x, y, 1.14, -3, 2.4, 6.6, color, alpha);
        rect(at, x, y, -3.6, -5.2, 1.3, -2.6, color, alpha);
        rect(at, x, y, -2.5, -6.15, .15, -2, color, alpha);
        rect(at, x, y, -.9, -4.2, 2.4, -1.85, color, alpha);
        rect(at, x, y, 1.1, -1, 1.72, 6.6, light, alpha);
        rect(at, x, y, -2.6, -4.1, .2, -2.8, light, alpha);
        rect(at, x, y, -.65, -3.1, 1.7, -2.25, PEARL, alpha * .92);
    }
}
