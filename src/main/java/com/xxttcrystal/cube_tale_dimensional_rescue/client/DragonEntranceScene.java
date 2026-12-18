package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.DragonEntrance;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.CameraShake;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PixelLightning;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellVolume;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.PixelLightningRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.RuneScriptRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

public final class DragonEntranceScene {
    private static final double TAU = Math.PI * 2;
    public static final CameraShake SUMMON_SHAKE = new CameraShake(2.35, 1.15f, 1.46f, 0.48f, List.of(
            new CameraShake.Key(0, 0.16f), new CameraShake.Key(17, 0.25f), new CameraShake.Key(40, 0.47f),
            new CameraShake.Key(46, 0.59f), new CameraShake.Key(49, 1), new CameraShake.Key(54, 0.53f),
            new CameraShake.Key(65, 0.12f), new CameraShake.Key(72, 0)));
    private static final double CROWN_HEIGHT = 4.8;
    private static final SpellVolume SCRIPT_RING = SpellVolume.cylinder(3.48, 0.1);
    private static final RenderType PORTAL_VEIL = RenderType.create("rescue_dragon_entrance_vortex",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 32768, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new RenderStateShard.TextureStateShard(
                            ResourceLocation.withDefaultNamespace("textures/entity/end_portal.png"), false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final PixelLightning RUNE = light(0xBB75FF, 0x6219C0, 2);
    private static final PixelLightning SEAL = light(0xE5B9FF, 0x9B37F7, 3);
    private static final PixelLightning BEAM = light(0xFBBAFF, 0xAA29ED, 4);
    private static final PixelLightning LANCE = light(0xFFDCFF, 0xAB34FF, 8);
    private final float frame;

    private DragonEntranceScene(float frame) { this.frame = frame; }

    public static void draw(RenderLevelStageEvent event, Vec3 origin, float scale, float age, List<Vec3> crystalTips, boolean restoring) {
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        pose.pushPose();
        try {
            pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
            pose.scale(scale, scale, scale);
            var sources = crystalTips.stream().map(tip -> tip.subtract(origin).scale(1d / scale)).toList();
            var scene = new DragonEntranceScene(age);
            if (restoring) scene.restoreLocal(event, sources); else scene.renderLocal(event, sources);
        } finally { pose.popPose(); }
    }

    private void restoreLocal(RenderLevelStageEvent event, List<Vec3> sources) {
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var brush = new Brush(buffers.getBuffer(PixelLightningRenderer.renderType()), event.getPoseStack().last().pose(), Vec3.ZERO);
        for (int index = 0; index < sources.size(); index++) {
            float age = frame - index * DragonEntrance.STEP;
            if (age < 0 || age > DragonEntrance.STEP + 15) continue;
            Vec3 top = sources.get(index);
            float rise = ramp(age, 0, DragonEntrance.STEP), fade = 1 - ramp(age, DragonEntrance.STEP, DragonEntrance.STEP + 15);
            Vec3 focus = new Vec3(0, 1.2, 0);
            brush.line(BEAM, fade, focus, focus.lerp(top, rise));
            double radius = .12 + .28 * (1 - fade);
            List<Vec3> halo = new ArrayList<>(25);
            for (int vertex = 0; vertex <= 24; vertex++) {
                double angle = vertex * TAU / 24;
                halo.add(top.add(radius * Math.cos(angle), .12 * (1 - fade), radius * Math.sin(angle)));
            }
            PixelLightningRenderer.draw(brush.out, brush.matrix, Vec3.ZERO, halo, SEAL, rise * fade);
        }
        buffers.endBatch(PixelLightningRenderer.renderType());
    }

    private static PixelLightning light(int core, int halo, int layers) {
        List<PixelLightning.Layer> profile = new ArrayList<>();
        profile.add(new PixelLightning.Layer(core, 1, 0));
        for (int layer = 1; layer < layers; layer++) profile.add(new PixelLightning.Layer(halo, 0.40f / layer, 0));
        return new PixelLightning(profile);
    }

    private static float ramp(double value, double start, double end) {
        float fraction = (float) Math.clamp((value - start) / (end - start), 0, 1);
        return fraction * fraction * (3 - 2 * fraction);
    }

    private static Vec3 point(double radius, double angle, double height) {
        return Vec3.ZERO.add(radius * Math.cos(angle), height, radius * Math.sin(angle));
    }

    private record Brush(VertexConsumer out, Matrix4f matrix, Vec3 camera) {
        void line(PixelLightning style, float strength, Vec3... points) {
            if (strength > 0.012f) PixelLightningRenderer.draw(out, matrix, camera, List.of(points), style, strength);
        }

        void arc(double radius, double start, double span, double height, PixelLightning style, float strength) {
            if (strength <= 0.012f || span < 0.01) return;
            int count = Math.max(2, (int) Math.ceil(span * radius * 3));
            List<Vec3> points = new ArrayList<>(count + 1);
            for (int index = 0; index <= count; index++) points.add(point(radius, start + span * index / count, height));
            PixelLightningRenderer.draw(out, matrix, camera, points, style, strength);
        }
    }

    private static Vec3 vortexPoint(double radius, double angle, boolean crown) {
        return point(radius, angle, crown ? CROWN_HEIGHT - 0.55 * radius * Math.cos(angle - 1.02) : 0.10);
    }

    private void veilVertex(VertexConsumer out, Matrix4f matrix, Vec3 camera, double radius,
                                   double along, double angle, boolean crown, float strength) {
        Vec3 relative = vortexPoint(radius * along, angle, crown).subtract(camera);
        double rotation = angle + (crown ? -1 : 1) * (frame * 0.055 + 4.3 * (1 - along) * (1 - along));
        double stars = 0.32 + 0.68 * Math.pow(0.5 + 0.5 * Math.cos(rotation * 3), 2);
        int alpha = (int) (225 * strength * stars * (1 - ramp(along, 0.85, 1)));
        out.addVertex(matrix, (float) relative.x, (float) relative.y, (float) relative.z)
                .setUv((float) (0.5 + 0.48 * along * Math.cos(rotation)), (float) (0.5 + 0.48 * along * Math.sin(rotation)))
                .setColor(186, crown ? 100 : 164, 255, alpha);
    }

    private void veil(VertexConsumer out, Matrix4f matrix, Vec3 camera, boolean crown, float strength) {
        if (strength < 0.025f) return;
        double radius = crown ? 1.54 : 2.5;
        for (int band = 0; band < 8; band++) {
            for (int wedge = 0; wedge < 40; wedge++) {
                double start = TAU * wedge / 40, end = TAU * (wedge + 1) / 40;
                double inner = band / 8.0, outer = (band + 1) / 8.0;
                veilVertex(out, matrix, camera, radius, inner, start, crown, strength);
                veilVertex(out, matrix, camera, radius, outer, start, crown, strength);
                veilVertex(out, matrix, camera, radius, outer, end, crown, strength);
                veilVertex(out, matrix, camera, radius, inner, end, crown, strength);
            }
        }
    }

    private void endRing(Brush brush, boolean crown, float strength) {
        if (strength < 0.025f) return;
        double radius = crown ? 1.52 : 2.44;
        double spin = frame * (crown ? -0.077 : 0.054);
        for (int arm = 0; arm < 3; arm++) {
            double start = spin + arm * TAU / 3;
            List<Vec3> spiral = new ArrayList<>(23);
            List<Vec3> rim = new ArrayList<>(23);
            for (int section = 0; section <= 22; section++) {
                double travel = section / 22.0;
                spiral.add(vortexPoint(radius * (1 - 0.86 * travel), start + (crown ? -1 : 1) * travel * 2.8, crown));
                rim.add(vortexPoint(radius * 1.09, start + 1.87 * travel, crown));
            }
            PixelLightningRenderer.draw(brush.out, brush.matrix, brush.camera, spiral, RUNE, strength * 0.61f);
            PixelLightningRenderer.draw(brush.out, brush.matrix, brush.camera, rim, SEAL, strength * 0.77f);
        }
    }

    private void renderLocal(RenderLevelStageEvent event, List<Vec3> sources) {
        var game = Minecraft.getInstance();
        var buffers = game.renderBuffers().bufferSource();
        var pose = event.getPoseStack();
        Vec3 camera = Vec3.ZERO;
        float mouth = ramp(frame, 9, 27) * (1 - ramp(frame, 55, 76));
        float crown = ramp(frame, 23, 39) * (1 - ramp(frame, 50, 63));
        VertexConsumer portal = buffers.getBuffer(PORTAL_VEIL);
        veil(portal, pose.last().pose(), camera, false, mouth);
        veil(portal, pose.last().pose(), camera, true, crown);
        buffers.endBatch(PORTAL_VEIL);
        var brush = new Brush(buffers.getBuffer(PixelLightningRenderer.renderType()), pose.last().pose(), camera);
        float remaining = 1 - ramp(frame, 58, 84);
        double rotation = 0.40 * ramp(frame, 4, 38);
        for (int seal = 0; seal < 12; seal++) {
            double angle = seal * TAU / 12 + rotation;
            float reveal = ramp(frame, 2 + seal * 0.8, 11 + seal * 0.8);
            brush.arc(4.09, angle, 0.47 * reveal, 0.08, RUNE, remaining * reveal);
            brush.arc(2.81, angle - 2 * rotation, 0.42 * reveal, 0.11, SEAL, remaining * reveal);
        }
        endRing(brush, false, mouth);
        endRing(brush, true, crown);
        float convergence = ramp(frame, 17, 40);
        for (Vec3 source : sources) {
            Vec3 focus = Vec3.ZERO.add(0, 1.1 + 0.5 * convergence, 0);
            brush.line(BEAM, convergence * (1 - ramp(frame, 45, 55)), source, source.lerp(focus, convergence));
        }
        float descent = ramp(frame, 43, 49);
        float pillar = descent * (1 - ramp(frame, 52, 61));
        double bottom = CROWN_HEIGHT - descent * (CROWN_HEIGHT + 0.75);
        brush.line(LANCE, pillar, Vec3.ZERO.add(0, CROWN_HEIGHT, 0), Vec3.ZERO.add(0, bottom, 0));
        for (int strand = 0; strand < 3 && pillar > 0.01f; strand++) {
            List<Vec3> thread = new ArrayList<>(21);
            for (int section = 0; section <= 20; section++) {
                double along = section / 20.0;
                double radius = 0.22 + 0.24 * Math.sin(along * Math.PI);
                thread.add(point(radius, frame * 0.12 + strand * TAU / 3 - along * 5.5,
                        CROWN_HEIGHT * (1 - along) + bottom * along));
            }
            PixelLightningRenderer.draw(brush.out, brush.matrix, camera, thread, SEAL, 0.77f * pillar);
        }
        float impact = ramp(frame, 49, 62);
        brush.arc(0.45 + impact * 3.6, 0, TAU, 0.17, SEAL, ramp(frame, 48, 51) * (1 - impact));
        for (int mote = 0; mote < 48; mote++) {
            double along = (mote * 0.61803399 + frame * 0.018) % 1;
            boolean overhead = mote % 3 == 0;
            double angle = mote * 2.39996 + (overhead ? -1 : 1) * (frame * 0.052 + along * 2);
            Vec3 motePosition = vortexPoint((overhead ? 2.18 : 3.21) * (1 - 0.82 * along), angle, overhead)
                    .add(0, (overhead ? -0.26 : 0.35) * Math.sin(along * Math.PI), 0);
            brush.line(RUNE, (overhead ? crown : mouth) * (float) Math.sin(along * Math.PI), motePosition,
                    motePosition.add(-0.09 * Math.sin(angle), overhead ? -0.035 : 0.035, 0.09 * Math.cos(angle)));
        }
        for (int spark = 0; spark < 24; spark++) {
            float lift = ramp(frame, 50 + spark % 7, 75 + spark % 8);
            double angle = spark * 2.39996 + lift * 0.70;
            double radius = (0.55 + spark % 5 * 0.29) * (1 + 0.35 * lift);
            Vec3 ember = point(radius, angle, 0.12 + lift * (1.5 + spark % 4 * 0.43));
            brush.line(RUNE, 0.75f * (float) Math.sin(lift * Math.PI), ember, ember.add(0, 0.09 + lift * 0.09, 0));
        }
        buffers.endBatch(PixelLightningRenderer.renderType());
        int ink = Math.round(247 * ramp(frame, 3, 17) * remaining);
        if (ink > 7) {
            pose.pushPose();
            pose.translate(0, 0.16, 0);
            RuneScriptRenderer.drawBoundary(pose, buffers, game.font, SCRIPT_RING, 19427, 0, rotation * 3.48,
                    0.12f, ink << 24 | 0xDFADFF);
            pose.popPose();
            RuneScriptRenderer.endBoundaryBatch(buffers);
        }
    }
}
