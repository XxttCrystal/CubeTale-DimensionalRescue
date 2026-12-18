package com.xxttcrystal.cube_tale_dimensional_rescue.client.styx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** The local X axis follows the shaft. The same geometry, rotated upright, surrounds the archer's feet. */
final class RuneMesh {
    static final double TAU = 2 * Math.PI;
    static final int ICE = 0x9DEFFF, BLUE = 0x329CFE, WHITE = 0xE6FCFF, GOLD = 0xFFDB88;
    static final RenderType LIGHT = RenderType.entityTranslucentEmissive(Stage.GLOW, false);
    static final RenderType LETTERS = RenderType.entityTranslucentEmissive(TextureAtlas.LOCATION_PARTICLES, false);
    private static final ResourceLocation[] SIGNS = new ResourceLocation[26];
    static {
        for (int i = 0; i < SIGNS.length; i++) SIGNS[i] = ResourceLocation.withDefaultNamespace("sga_" + (char)('a' + i));
    }

    private final Matrix4f matrix;
    private final MultiBufferSource buffers;
    private VertexConsumer out;

    RuneMesh(Matrix4f matrix, MultiBufferSource buffers) {
        this.matrix = matrix;
        this.buffers = buffers;
        out = buffers.getBuffer(LIGHT);
    }

    static int ink(int rgb, double strength) {
        return (Mth.clamp((int)(strength * 255), 0, 255) << 24) | (rgb & 0xffffff);
    }

    private void vertex(double x, double y, double z, int color, float u, float v) {
        out.addVertex(matrix, (float)x, (float)y, (float)z).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0).setNormal(0, 1, 0);
    }

    void point(double x, double y, double z, int color) {
        vertex(x, y, z, color, .5f, .5f);
    }

    private void polar(double x, double rad, double angle, int color) {
        point(x, rad * Math.cos(angle), rad * Math.sin(angle), color);
    }

    void arc(double x, double radius, double width, double start, double angle, int color) {
        int steps = Math.max(2, (int)Math.ceil(64 * Math.abs(angle) / TAU));
        for (int i = 0; i < steps; i++) {
            double a = start + angle * i / steps, b = start + angle * (i + 1) / steps;
            polar(x, radius - width * .5, a, color);
            polar(x, radius + width * .5, a, color);
            polar(x, radius + width * .5, b, color);
            polar(x, radius - width * .5, b, color);
        }
    }

    // Integral of angular speed. Reaching maximum damage does not stop the rotation accelerating.
    static double turn(double age, boolean giant) {
        double t = Mth.clamp(age, 0, 100);
        return giant ? .021 * t + .00085 * t * t : age * .047;
    }

    /** Two separated counter-rotating wheels. Glyphs are actual vanilla enchantment sprites. */
    void seal(double x, double depth, double radius, double age, double opacity, boolean giant, boolean ground) {
        if (opacity < .03 || radius <= 0) return;
        double theta = turn(age, giant) * (ground ? -.8 : 1);
        boolean full = giant && age >= 50;
        int accent = full ? GOLD : ICE;
        for (int layer = 0; layer < 2; layer++) {
            double plane = x + layer * depth, r = radius * (layer == 0 ? 1 : .665);
            double a = layer == 0 ? theta : .4 - theta * 1.31;
            int n = layer == 0 ? 24 : 16;
            arc(plane, r, .066*r, a, TAU, ink(BLUE, .22*opacity));
            arc(plane, r, .014*r, a, TAU, ink(layer == 0 ? ICE : accent, .91*opacity));
            arc(plane, r*.78, .013*r, a, TAU, ink(BLUE, .9*opacity));
            for (int i = 0; i < n; i++) {
                double h = a + TAU*i/n;
                if (i % 4 == 0) {
                    arc(plane, r*1.045, .021*r, h+.035, TAU*3/n, ink(ICE, .66*opacity));
                    polar(plane, r*.96, h, ink(WHITE, opacity));
                    polar(plane, r*1.043, h-.041, ink(accent, opacity));
                    polar(plane, r*1.17, h, ink(WHITE, opacity));
                    polar(plane, r*1.043, h+.041, ink(accent, opacity));
                } else {
                    arc(plane, r*1.024, .047*r, h, .016, ink(ICE, .82*opacity));
                }
            }
        }
        if (!(Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES) instanceof TextureAtlas atlas)) return;
        out = buffers.getBuffer(LETTERS);
        for (int layer = 0; layer < 2; layer++) {
            int n = layer == 0 ? 24 : 16;
            double plane = x + layer * depth, r = radius * (layer == 0 ? 1 : .665);
            double a = layer == 0 ? theta : .4 - theta * 1.31;
            for (int i = 0; i < n; i++) {
                double h = a + TAU*(i+.5)/n;
                double c = Math.cos(h), s = Math.sin(h), w = r*.080;
                double y = c*r*.89, z = s*r*.89;
                int color = ink(i%6==0 ? accent : WHITE, opacity * (.91+.09*Math.cos(h*3 + age*.07)));
                var glyph = atlas.getSprite(SIGNS[(i*7+layer*11)%26]);
                vertex(plane, y+(c+s)*w,z+(s-c)*w,color,glyph.getU0(),glyph.getV0());
                vertex(plane, y+(c-s)*w,z+(s+c)*w,color,glyph.getU1(),glyph.getV0());
                vertex(plane, y-(c+s)*w,z-(s-c)*w,color,glyph.getU1(),glyph.getV1());
                vertex(plane, y-(c-s)*w,z-(s+c)*w,color,glyph.getU0(),glyph.getV1());
            }
        }
    }

    /** Tapered filaments around the actual arrow, from nock to tip, including the held pose. */
    void braid(double age, double alpha, boolean giant, double radius) {
        if (alpha <= .02) return;
        for (int j = 0; j < (giant ? 3 : 2); j++) {
            double phase = age*.22 + j*TAU/(giant ? 3 : 2);
            int tint = j == 2 ? GOLD : j == 0 ? ICE : BLUE;
            for (int i = 0; i < 52; i++) {
                double t = i / 52., u = (i+1) / 52.;
                double a = phase - t*TAU*1.8, b = phase - u*TAU*1.8;
                double r = radius * (.34+.66*Math.sin(t*Math.PI)), q = radius * (.34+.66*Math.sin(u*Math.PI));
                double w = radius*(j==2 ? .040 : .068);
                int v = ink(tint, alpha * Math.sin(Math.PI*t)), v2 = ink(tint, alpha * Math.sin(Math.PI*u));
                // A second face keeps a bright hairline when the broad face is viewed edge-on.
                double width=w/radius*.93;
                polar(t*37.7,r,a-width,v);
                polar(t*37.7,r,a+width,v);
                polar(u*37.7,q,b+width,v2);
                polar(u*37.7,q,b-width,v2);
                polar(t*37.7, r-w, a, v);
                polar(t*37.7, r+w, a, v);
                polar(u*37.7, q+w, b, v2);
                polar(u*37.7, q-w, b, v2);
            }
        }
    }
}
