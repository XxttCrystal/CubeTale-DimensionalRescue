package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PixelLightning;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.PixelLightningRenderer;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class StariverHeldEffects {
    private static final float GRID = 32;
    private static final double TURN = Math.PI * 2;
    private static final PixelLightning BOLT = new PixelLightning(List.of(
            new PixelLightning.Layer(0xC2ECFA, 1, 0), new PixelLightning.Layer(0x579BD1, 0.33f, 0)));
    private static final PixelLightning WIND = new PixelLightning(List.of(new PixelLightning.Layer(0xA5E1D4, 0.78f, 0)));
    private static final RenderType PARTICLES = RenderType.text(TextureAtlas.LOCATION_PARTICLES);
    private static final ResourceLocation SPARK = ResourceLocation.withDefaultNamespace("glow");
    private static final List<ResourceLocation> RUNES = IntStream.range(0, 26)
            .mapToObj(index -> ResourceLocation.withDefaultNamespace("sga_" + (char) ('a' + index))).toList();

    private StariverHeldEffects() {}

    public static void draw(ItemStack stack, boolean leftHand, Matrix4f pose, MultiBufferSource buffers) {
        boolean spear = stack.is(RescueItems.STORM_SPEAR), sword = stack.is(RescueItems.GALE_SWORD);
        if (!spear && !sword && !stack.is(RescueItems.EARTH_AXE)) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !(client.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES) instanceof TextureAtlas atlas)) return;
        ParticleStatus density = client.options.particles().get();
        int count = density == ParticleStatus.ALL ? 4 : density == ParticleStatus.DECREASED ? 2 : 1;
        double time = client.level.getGameTime() + client.getTimer().getGameTimeDeltaPartialTick(false) + (leftHand ? 13 : 0);
        Matrix4f pixels = new Matrix4f(pose).scale(1 / GRID);
        if (spear) lightning(buffers, pixels, time);
        if (sword) wind(buffers, pixels, time, count > 1);
        sprites(buffers, pixels, atlas, time, count, spear, sword);
    }

    private static Vec3 orbit(double along, double radius, double angle) {
        double lateral = radius * Math.cos(angle) / Math.sqrt(2);
        return new Vec3(along + lateral, along - lateral, GRID / 2 + radius * Math.sin(angle));
    }

    private static void lightning(MultiBufferSource buffers, Matrix4f pixels, double time) {
        double age = time % 15;
        if (age >= 9) return;
        double angle = Math.floor(time / 15) * 2.39 + (age >= 5 ? 0.45 : 0);
        Vec3 start = orbit(24.5, 1.4, angle), knee = orbit(27.1, 3.9, angle + 0.6);
        Vec3 bend = orbit(27.8, 2.5, angle + 1.1), fork = orbit(29.4, 3.2, angle + 1.5);
        VertexConsumer out = buffers.getBuffer(PixelLightningRenderer.renderType());
        float opacity = (float) (1 - age / 13);
        line(out, pixels, List.of(start, knee, bend, fork, orbit(30.5, 0.8, angle)), BOLT, opacity);
        line(out, pixels, List.of(knee, orbit(27.7, 4.6, angle + 0.35), orbit(28.6, 4.8, angle + 0.55)), BOLT, opacity * 0.58f);
    }

    private static void wind(MultiBufferSource buffers, Matrix4f pixels, double time, boolean secondArc) {
        VertexConsumer out = buffers.getBuffer(PixelLightningRenderer.renderType());
        for (int strand = 0; strand < (secondArc ? 2 : 1); strand++) {
            double progress = (time / 38 + strand * 0.5) % 1;
            double base = 12 + progress * 12, angle = time * 0.11 + strand * Math.PI;
            List<Vec3> points = IntStream.rangeClosed(0, 8).mapToObj(step ->
                    orbit(base + step * 0.48, 2.8 + step * 0.10, angle + step * 0.48)).toList();
            line(out, pixels, points, WIND, (float) Math.sin(progress * Math.PI));
        }
    }

    private static void line(VertexConsumer out, Matrix4f pixels, List<Vec3> points, PixelLightning style, float opacity) {
        Matrix4f thin = new Matrix4f(pixels).scale(4);
        PixelLightningRenderer.draw(out, thin, Vec3.ZERO, points.stream().map(point -> point.scale(0.25)).toList(), style, opacity);
    }

    private static void sprites(MultiBufferSource buffers, Matrix4f pixels, TextureAtlas atlas, double time,
                                int count, boolean spear, boolean sword) {
        Matrix4f toView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pixels);
        float pixelSize = toView.transformDirection(new Vector3f(1, 0, 0)).length();
        if (!(pixelSize > 0) || Math.abs(toView.determinant3x3()) < 1.0e-12f) return;
        Matrix4f fromView = toView.invert();
        Vector3f right = fromView.transformDirection(new Vector3f(pixelSize, 0, 0));
        Vector3f up = fromView.transformDirection(new Vector3f(0, pixelSize, 0));
        VertexConsumer out = buffers.getBuffer(PARTICLES);
        for (int index = 0; index < count; index++) {
            double clock = time / (spear ? 14 : sword ? 43 : 54) + index * 0.37;
            long cycle = (long) Math.floor(clock);
            double age = clock - cycle, angle = cycle * 2.4 + index * 1.7 + age * (spear ? 0.6 : TURN);
            Vec3 center = spear ? orbit(25.3 + 4.6 * age, 1.5 + 3.5 * age, angle)
                    : sword ? orbit(12.5 + 14 * age, 4.2, angle) : orbit(19.3 + 3.3 * age, 4.8, angle);
            int tint = spear ? 0xA5DFFF : sword ? 0xA1DFCC : (index % 2 == 0 ? 0xDEC08A : 0xCA9968);
            int color = ((int) (235 * Math.sin(Math.PI * age)) << 24) | tint;
            ResourceLocation spriteId = spear ? SPARK : RUNES.get(Math.floorMod(cycle + index * 7, RUNES.size()));
            TextureAtlasSprite sprite = atlas.getSprite(spriteId);
            float half = spear ? 0.9f : 1.25f;
            corner(out, pixels, center, right, up, -half, -half, sprite.getU0(), sprite.getV1(), color);
            corner(out, pixels, center, right, up, half, -half, sprite.getU1(), sprite.getV1(), color);
            corner(out, pixels, center, right, up, half, half, sprite.getU1(), sprite.getV0(), color);
            corner(out, pixels, center, right, up, -half, half, sprite.getU0(), sprite.getV0(), color);
        }
    }

    private static void corner(VertexConsumer out, Matrix4f matrix, Vec3 center, Vector3f right, Vector3f up,
                               float horizontal, float vertical, float texU, float texV, int color) {
        out.addVertex(matrix, (float) center.x + right.x * horizontal + up.x * vertical,
                (float) center.y + right.y * horizontal + up.y * vertical,
                (float) center.z + right.z * horizontal + up.z * vertical)
                .setColor(color).setUv(texU, texV).setLight(LightTexture.FULL_BRIGHT);
    }
}
