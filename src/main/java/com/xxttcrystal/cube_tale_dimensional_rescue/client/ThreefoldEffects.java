package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldCue;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PixelLightning;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.BladeTrailRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.EntityAfterimageModel;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.PixelLightningRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.GroundFractureRenderer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class ThreefoldEffects {
    private static final int RIFT_TICKS = 18;
    private record Stroke(ThreefoldCue cue, long start, EntityAfterimageModel.Snapshot model) {
        int lifetime() { return cue.fracture() == null ? 7 : RIFT_TICKS; }
        int seed() { return Long.hashCode(cue.castTick()) * 31 + cue.caster(); }
    }
    private record TrailKey(int caster, long castTick) {}
    private static final ArrayDeque<Stroke> STROKES = new ArrayDeque<>();
    private static ClientLevel scene;
    private static final PixelLightning BOLT = new PixelLightning(List.of(new PixelLightning.Layer(0xE3FCFF,.94f,0), new PixelLightning.Layer(0x568EF7,.45f,0)));
    private ThreefoldEffects() {}

    public static void accept(ThreefoldCue cue) {
        var level = Minecraft.getInstance().level;
        if (scene != level) { STROKES.clear(); scene = level; }
        if (level == null) return;
        if (STROKES.size() >= 96) STROKES.removeFirst();
        var model = cue.style() == ThreefoldCue.Style.LUNGE && level.getEntity(cue.caster()) instanceof LivingEntity caster
                ? EntityAfterimageModel.capture(caster, 1).orElse(null) : null;
        STROKES.addLast(new Stroke(cue, level.getGameTime(), model));
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (scene != mc.level) { STROKES.clear(); scene = mc.level; }
        if (scene == null || mc.isPaused()) return;
        long now = scene.getGameTime();
        STROKES.removeIf(stroke -> now - stroke.start() >= stroke.lifetime());
        for (var stroke : STROKES) if (stroke.cue().fracture() != null)
            GroundFractureRenderer.particles(scene, stroke.cue().fracture(), stroke.seed(), (int)(now - stroke.start()));
    }
    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || STROKES.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != scene) { STROKES.clear(); scene = null; return; }
        var matrix = event.getPoseStack().last().pose();
        var camera = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        long now = scene.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var trails = new LinkedHashMap<TrailKey, List<Stroke>>();
        for (var stroke : STROKES) {
            var cue = stroke.cue();
            float age = now - stroke.start() + partial;
            if (cue.fracture() != null) GroundFractureRenderer.draw(event.getPoseStack(), camera, scene, cue.fracture(), stroke.seed(), age, RIFT_TICKS-age);
            if (age >= 7) continue;
            float alpha = Math.clamp(1-age/7, 0, 1);
            if (cue.style() == ThreefoldCue.Style.LUNGE) {
                trails.computeIfAbsent(new TrailKey(cue.caster(), cue.castTick()), ignored -> new ArrayList<>()).add(stroke);
                var direction = cue.end().subtract(cue.origin());
                var side = new Vec3(direction.z,0,-direction.x).normalize();
                var start = cue.origin().add(0,.8,0); var end = cue.end().add(0,.8,0);
                var points = List.of(start, start.lerp(end,.24).add(side.scale(.22)).add(0,.16,0),start.lerp(end,.49).add(side.scale(-.2)),start.lerp(end,.73).add(0,.12,0),end);
                PixelLightningRenderer.draw(buffers.getBuffer(PixelLightningRenderer.renderType()),matrix,camera,points,BOLT,alpha);
            } else {
                Vec3 origin = cue.origin().subtract(camera), direction = cue.end().subtract(cue.origin()).normalize();
                var sections = new ArrayList<BladeTrailRenderer.Section>();
                boolean axe = cue.style() == ThreefoldCue.Style.CLEAVE;
                if (!axe) {
                    var caster = scene.getEntity(cue.caster());
                    if (!(caster instanceof LivingEntity living) || !living.isAlive()) continue;
                    origin = living.getPosition(partial).subtract(camera).add(0, 1, 0);
                    direction = Vec3.directionFromRotation(0, Mth.rotLerp(partial, living.yRotO, living.getYRot()));
                }
                double head = Math.clamp((age+.65)/2.5, 0, 1);
                double tailPhase = axe ? 0 : Math.clamp((age-1.6)/3.8, 0, head);
                for (int sample=0; sample<=20; sample++) {
                    float tail=sample/20f; double phase=Mth.lerp(tail, head, tailPhase);
                    if (axe) {
                        double theta=phase*Math.PI*.54;
                        Vec3 tip=origin.add(direction.scale(1.2+3.65*Math.sin(theta))).add(0,.36+2.45*Math.cos(theta),0);
                        sections.add(new BladeTrailRenderer.Section(origin.lerp(tip,.49).add(0,.5,0),tip,tail));
                    } else {
                        double angle=Math.toRadians((phase*150-75)*(cue.style()==ThreefoldCue.Style.BACKHAND ? -1 : 1));
                        Vec3 ray=direction.yRot((float) angle);
                        double rise = (phase-.5)*(cue.style()==ThreefoldCue.Style.BACKHAND ? -.75 : .75);
                        sections.add(new BladeTrailRenderer.Section(origin.add(ray.scale(1.15)).add(0,rise*.4,0),origin.add(ray.scale(4.85)).add(0,rise,0),tail));
                    }
                }
                BladeTrailRenderer.draw(buffers.getBuffer(BladeTrailRenderer.renderType()),matrix,sections,axe?0x9A71371F:0x9861BCA6,axe?0xFFE0A15E:0xFFBEFFDE,alpha);
            }
        }
        buffers.endBatch(BladeTrailRenderer.renderType());
        buffers.endBatch(PixelLightningRenderer.renderType());
        for (var trail : trails.values()) drawGhosts(mc, buffers, matrix, camera, trail, now, partial);
    }

    private static void drawGhosts(Minecraft mc, MultiBufferSource.BufferSource buffers, Matrix4f matrix, Vec3 camera,
                                   List<Stroke> trail, long now, float partial) {
        int segment = trail.size()-1;
        var newest = trail.get(segment);
        boolean firstPerson = mc.player != null && mc.player.getId() == newest.cue().caster() && mc.options.getCameraType().isFirstPerson();
        float fade = Math.clamp(1-(now-newest.start()+partial)/7f, 0, 1);
        double endDistance = 0;
        for (int index = 0; index < 12; index++) {
            double behind = .2 + .22*index + .065*index*index;
            while (segment >= 0) {
                var stroke = trail.get(segment);
                var cue = stroke.cue();
                double length = cue.end().distanceTo(cue.origin());
                if (behind <= endDistance + length) {
                    Vec3 point = cue.end().lerp(cue.origin(), (behind-endDistance)/length);
                    var model = stroke.model();
                    if (model != null && (!firstPerson || point.add(0, 1.4, 0).distanceToSqr(camera) > .95)) {
                        model.draw(buffers.getBuffer(model.renderType()), matrix, point.subtract(camera), 0xABDAFF, fade*(.43f-.025f*index));
                    }
                    break;
                }
                endDistance += length;
                segment--;
            }
            if (segment < 0) break;
        }
        for (var stroke : trail) if (stroke.model() != null) buffers.endBatch(stroke.model().renderType());
    }
}
