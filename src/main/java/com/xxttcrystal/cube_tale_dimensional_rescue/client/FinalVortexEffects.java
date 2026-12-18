package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellVolume;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.BladeTrailRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.RuneScriptRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellDomainRenderer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Client-only final vortex surfaces. DomainPresentation has no behavior ID, so the existing unique
 * visual texture identifies this domain (its zero alpha deliberately disables the generic wind).
 * No private domain cache, particles or gameplay timers: unwatch/pause/cancel removes the effect
 * with the shared snapshot, and age/remaining keep joining clients on the same visual timeline.
 */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class FinalVortexEffects {
    private static final ResourceLocation VORTEX_VISUAL = DimensionalRescue.id("textures/gui/spell/final_vortex.png");
    private static final double RADIUS = 6, RANGE_SQUARED = 80 * 80, TAU = Math.PI * 2;
    private static final int MAX_DOMAINS = 8, ARM_SAMPLES = 28, HELIX_SAMPLES = 32;
    private static final int PULSE_INTERVAL = 10;
    private static final float RUNE_SCALE = 0.046875f;
    private static final SpellVolume[] RUNE_PATHS = {
            SpellVolume.cylinder(5.72, 1), SpellVolume.cylinder(5.20, 1)
    };
    private static int renderedDomains, runeRings, runeGlyphs, renderedRibbons;
    private static float renderedAge;

    /** Last world pass, reset each frame; counts are actual submitted geometry, not domain ownership. */
    public record State(int domains, int runeRings, int runeGlyphs, int ribbons, float ageTicks,
                        int maxDomains, int maxRuneGlyphs) {}

    public static State state() {
        return new State(renderedDomains, runeRings, runeGlyphs, renderedRibbons, renderedAge,
                MAX_DOMAINS, MAX_DOMAINS * 2 * 192);
    }

    static void resetFrame() {
        renderedDomains = runeRings = runeGlyphs = renderedRibbons = 0;
        renderedAge = 0;
    }

    /** Strongest nearby field only: overlapping fields never stack discomfort or allocate extra targets. */
    record Influence(int domains, float strength, float age, float remaining, double distanceToRange) {}

    static Influence influence(float partial) {
        Minecraft minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) return new Influence(0, 0, 0, 0, 0);
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        long now = level.getGameTime();
        int count = 0;
        float strength = 0, age = 0, remaining = 0;
        double distance = 0;
        for (var view : SpellDomainRenderer.views()) {
            var snapshot = view.snapshot();
            if (!VORTEX_VISUAL.equals(snapshot.visual().texture())
                    || !level.dimension().location().equals(snapshot.dimension()) || now < view.receivedAt()) continue;
            Vec3 center = SpellDomainRenderer.renderAnchor(snapshot, partial).add(0, RADIUS, 0);
            if (!finite(center)) continue;
            float ticks = view.age(now, partial), left = view.remaining(now, partial);
            if (ticks < 0 || left <= 0) continue;
            double outside = Math.max(0, center.distanceTo(camera) - RADIUS);
            float value = smooth(ticks / 6) * smooth(left / 8) * (1 - smooth((float) (outside / 3)));
            if (value <= 0) continue;
            count++;
            if (value > strength) {
                strength = value;
                age = ticks;
                remaining = left;
                distance = outside;
            }
        }
        return new Influence(count, strength, age, remaining, distance);
    }

    private static final class Types {
        // Ordinary alpha blending is needed for a purple-black body; additive blades alone cannot darken it.
        static final RenderType BODY = RenderType.create("cube_tale_dimensional_rescue_final_vortex",
                DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    private record Vortex(Vec3 center, float age, float fade, double phase, double distance, int seed) {}
    private record Ribbon(List<BladeTrailRenderer.Section> sections, float opacity, boolean pulse) {}

    private FinalVortexEffects() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        resetFrame();
        Minecraft minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) return;
        long now = level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        List<Vortex> visible = new ArrayList<>();
        for (var view : SpellDomainRenderer.views()) {
            var snapshot = view.snapshot();
            if (!VORTEX_VISUAL.equals(snapshot.visual().texture())
                    || !level.dimension().location().equals(snapshot.dimension()) || now < view.receivedAt()) continue;
            float remaining = view.remaining(now, partial);
            float age = view.age(now, partial);
            if (remaining <= 0 || age < 0) continue;
            // FinalVortexSpell spawns a 12-high cylinder at center - (0,6,0).
            Vec3 center = SpellDomainRenderer.renderAnchor(snapshot, partial).add(0, RADIUS, 0);
            if (!finite(center)) continue;
            AABB bounds = new AABB(center, center).inflate(RADIUS + 0.25);
            if (bounds.distanceToSqr(camera) > RANGE_SQUARED || !event.getFrustum().isVisible(bounds)) continue;
            float fade = smooth(age / 6) * smooth(remaining / 8);
            // Fade at the distance limit too, instead of popping whole ribbons in and out.
            fade *= 1 - smooth((float) ((Math.sqrt(bounds.distanceToSqr(camera)) - 64) / 16));
            if (fade <= 0.001f) continue;
            double phase = Math.floorMod(snapshot.visual().seed(), 4096) * TAU / 4096;
            visible.add(new Vortex(center, age, fade, phase, center.distanceToSqr(camera), snapshot.visual().seed()));
            // Keep this content renderer's working set bounded even when the shared domain cache is full.
            visible.sort(Comparator.comparingDouble(Vortex::distance));
            if (visible.size() > MAX_DOMAINS) visible.removeLast();
        }
        if (visible.isEmpty()) return;
        // Alpha surfaces from far domains first. The render type also sorts their individual quads.
        visible.sort(Comparator.comparingDouble(Vortex::distance).reversed());
        List<Ribbon> ribbons = new ArrayList<>(visible.size() * 11);
        for (Vortex vortex : visible) buildRibbons(ribbons, vortex, camera);

        renderedDomains = visible.size();
        renderedRibbons = ribbons.size();
        renderedAge = visible.getLast().age;
        // Script lies below the translucent ribbons; draw it first so those surfaces blend over it.
        drawRunes(event, visible, camera);
        Matrix4f matrix = event.getPoseStack().last().pose();
        var buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer body = buffers.getBuffer(Types.BODY);
        for (Ribbon ribbon : ribbons) drawBody(body, matrix, ribbon);
        buffers.endBatch(Types.BODY);
        if (BladeTrailRenderer.ready()) {
            VertexConsumer blades = buffers.getBuffer(BladeTrailRenderer.renderType());
            for (Ribbon ribbon : ribbons) drawEdge(blades, matrix, ribbon);
            buffers.endBatch(BladeTrailRenderer.renderType());
        }
    }

    private static void drawRunes(RenderLevelStageEvent event, List<Vortex> visible, Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        var buffers = minecraft.renderBuffers().bufferSource();
        var pose = event.getPoseStack();
        for (Vortex vortex : visible) {
            int argb = color(0xB9C394F0, vortex.fade);
            // Font.adjustColor promotes alpha 0..3 to fully opaque. Never submit those tail frames.
            if ((argb >>> 24) < 4) continue;
            Vec3 from = vortex.center.add(0, 0.5, 0);
            var ground = minecraft.level.clip(new ClipContext(from, vortex.center.add(0, -RADIUS, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, minecraft.getCameraEntity()));
            if (ground.getType() != HitResult.Type.BLOCK || ground.getDirection() != net.minecraft.core.Direction.UP) continue;
            pose.pushPose();
            try {
                // A flat ritual plane at the actual collision top (including slabs); walls occlude it.
                // Do not use the domain bottom: that anchor is six blocks below the spell's centre.
                pose.translate(vortex.center.x - camera.x, ground.getLocation().y + 0.045 - camera.y,
                        vortex.center.z - camera.z);
                for (int ring = 0; ring < RUNE_PATHS.length; ring++) {
                    var path = RUNE_PATHS[ring];
                    RuneScriptRenderer.drawBoundary(pose, buffers, minecraft.font, path,
                            vortex.seed + ring * 31, vortex.age,
                            vortex.phase * path.radius() + vortex.age * (ring == 0 ? 0.045 : -0.035),
                            RUNE_SCALE, argb);
                    runeRings++;
                    runeGlyphs += Mth.clamp((int) Math.floor(path.perimeter() / (RUNE_SCALE * 8)), 4, 192);
                }
            } finally {
                pose.popPose();
            }
        }
        RuneScriptRenderer.endBoundaryBatch(buffers);
    }

    private static void buildRibbons(List<Ribbon> ribbons, Vortex vortex, Vec3 camera) {
        Vec3 center = vortex.center.subtract(camera);
        float pulse = pulse(vortex.age);
        double rotation = vortex.phase + vortex.age * 0.16;
        // Four low spiral arms: their rotation and negative radial twist carry the pattern inward.
        for (int arm = 0; arm < 4; arm++) {
            List<BladeTrailRenderer.Section> sections = new ArrayList<>(ARM_SAMPLES);
            for (int s = 0; s < ARM_SAMPLES; s++) {
                float u = s / (float) (ARM_SAMPLES - 1);
                double inward = 1 - u;
                double angle = rotation + arm * TAU / 4 - inward * TAU * 0.85;
                double radius = 0.38 + 5.32 * u;
                double height = 0.16 + 1.35 * inward * inward + 0.12 * Math.sin(angle * 2 - vortex.age * 0.1);
                Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                Vec3 point = center.add(radial.scale(radius)).add(0, height, 0);
                // Tilted surfaces remain legible both from above and at player eye height.
                Vec3 across = radial.scale(0.82).add(0, 0.57, 0);
                double width = (0.16 + 0.48 * Math.sin(Math.PI * u)) * (1 + pulse * 0.18);
                sections.add(new BladeTrailRenderer.Section(point.subtract(across.scale(width * 0.5)),
                        point.add(across.scale(width * 0.5)), u));
            }
            ribbons.add(new Ribbon(sections, vortex.fade * (0.72f + pulse * 0.16f), false));
        }
        // Three ascending, open helices give the vortex volume without enclosing it in an opaque shell.
        for (int arm = 0; arm < 3; arm++) {
            List<BladeTrailRenderer.Section> sections = new ArrayList<>(HELIX_SAMPLES);
            for (int s = 0; s < HELIX_SAMPLES; s++) {
                float u = s / (float) (HELIX_SAMPLES - 1);
                double height = 0.35 + (1 - u) * 4.35;
                // With this negative vertical twist, the rotating highlights travel upward.
                double angle = rotation * 1.2 + arm * TAU / 3 - height * 1.85;
                double radius = 0.75 + height * 0.27 + 0.10 * Math.sin(height * 2 - vortex.age * 0.12);
                Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                Vec3 point = center.add(radial.scale(radius)).add(0, height, 0);
                Vec3 across = radial.scale(0.42).add(0, 0.91, 0);
                double width = 0.24 + 0.20 * Math.sin(Math.PI * u);
                sections.add(new BladeTrailRenderer.Section(point.subtract(across.scale(width * 0.5)),
                        point.add(across.scale(width * 0.5)), u));
            }
            ribbons.add(new Ribbon(sections, vortex.fade * (0.62f + pulse * 0.22f), false));
        }
        if (pulse <= 0) return;
        // No pulse at spawn: damage starts at age 10, then every ten ticks. An inward contracting
        // ring lasts five ticks; deriving it from age prevents duplicates or queued bursts after lag.
        double phase = (vortex.age % PULSE_INTERVAL) / 5.0;
        double radius = RADIUS * (1 - phase) + 0.25 * phase;
        for (int arc = 0; arc < 4; arc++) {
            List<BladeTrailRenderer.Section> sections = new ArrayList<>(16);
            for (int s = 0; s < 16; s++) {
                float u = s / 15f;
                double angle = rotation + arc * TAU / 4 - u * TAU * 0.235;
                Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                Vec3 point = center.add(radial.scale(radius)).add(0, 0.32 + phase * 0.9, 0);
                sections.add(new BladeTrailRenderer.Section(point.subtract(radial.scale(0.18)).add(0, -0.035, 0),
                        point.add(0, 0.035, 0), u));
            }
            ribbons.add(new Ribbon(sections, vortex.fade * pulse, true));
        }
    }

    private static void drawBody(VertexConsumer consumer, Matrix4f matrix, Ribbon ribbon) {
        var sections = ribbon.sections;
        for (int i = 1; i < sections.size(); i++) {
            var a = sections.get(i - 1);
            var b = sections.get(i);
            Vec3 ar = a.tip().lerp(a.root(), BladeTrailRenderer.taper(a.age()));
            Vec3 br = b.tip().lerp(b.root(), BladeTrailRenderer.taper(b.age()));
            int aRoot = color(0xD0090315, ribbon.opacity * tailFade(a.age()));
            int bRoot = color(0xD0090315, ribbon.opacity * tailFade(b.age()));
            int aTip = color(0xAA552178, ribbon.opacity * tailFade(a.age()));
            int bTip = color(0xAA552178, ribbon.opacity * tailFade(b.age()));
            vertex(consumer, matrix, ar, aRoot);
            vertex(consumer, matrix, a.tip(), aTip);
            vertex(consumer, matrix, b.tip(), bTip);
            vertex(consumer, matrix, br, bRoot);
        }
    }

    private static void drawEdge(VertexConsumer consumer, Matrix4f matrix, Ribbon ribbon) {
        List<BladeTrailRenderer.Section> edge = new ArrayList<>(ribbon.sections.size());
        for (var section : ribbon.sections) {
            edge.add(new BladeTrailRenderer.Section(section.root().lerp(section.tip(), 0.80),
                    section.tip(), section.age()));
        }
        BladeTrailRenderer.draw(consumer, matrix, edge, 0x70532691,
                ribbon.pulse ? 0xFFF6DDFF : 0xDDBE83F5, ribbon.opacity);
    }

    private static float pulse(float age) {
        if (age < PULSE_INTERVAL) return 0;
        float phase = age % PULSE_INTERVAL;
        return phase >= 5 ? 0 : (1 - phase / 5) * (1 - phase / 5);
    }

    private static float tailFade(float age) { return (1 - age) * (1 - age * 0.4f); }

    private static float smooth(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static int color(int argb, float opacity) {
        return Mth.clamp(Math.round((argb >>> 24) * opacity), 0, 255) << 24 | argb & 0xFFFFFF;
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Vec3 point, int color) {
        consumer.addVertex(matrix, (float) point.x, (float) point.y, (float) point.z).setColor(color);
    }

    private static boolean finite(Vec3 point) {
        return Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z)
                && Math.abs(point.x) <= 30_000_064 && Math.abs(point.y) <= 30_000_064 && Math.abs(point.z) <= 30_000_064;
    }
}
